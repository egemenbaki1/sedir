package app.sedir.home;

import android.content.SharedPreferences;
import android.graphics.Rect;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Reads a theme video's brightness, frame by frame, for {@link FlashCheck}: a theme someone imports from their own
 * videos can flash (neon, strobes, a colour tunnel), and a flashing background can bring on a seizure.
 *
 * A theme's clips are read as they play: one after another, then the first second again, so the cut between clips
 * and the loop's seam are judged too. The scan runs once per set of files (the answer is kept, keyed by each file's
 * path, size and date), on a background thread, with the software decoder: the hardware one stays free for the video
 * itself and for the apps (on the Mi Box, Sedir holding a hardware decoder froze YouTube once). It reads only the luma
 * plane, all of it, within {@link #MAX_WORK_MS} of work. A scan that could not finish is not kept as a pass: it is
 * tried again on the next start, up to {@link #MAX_TRIES} starts.
 */
final class FlashScan {
    static final String PREF = "a11y_flash";
    static final long MAX_WORK_MS = 120_000;
    static final int MAX_TRIES = 3;
    /** Answers besides a change count: kept for good (no video track, no software decoder for it) … */
    static final int UNKNOWN = -1;
    /** … and not kept: try again on the next start (a decoder error, nothing decoded, out of time) or right away (cancelled). */
    static final int RETRY = -2, CANCELLED = -3;
    static final String KEY = "flash2:";
    private static final float WRAP_S = 1f;
    /** Samples per point each way. */
    static final int K = 5;

    private FlashScan() { }

    static String key(List<File> clips) {
        StringBuilder b = new StringBuilder(KEY);
        for (File f : clips) b.append(f.getPath()).append('|').append(f.length()).append('|').append(f.lastModified()).append(';');
        return b.toString();
    }

    /** The kept answer, or null when it was never scanned. */
    static Integer known(SharedPreferences p, String key) { return p.contains(key) ? p.getInt(key, UNKNOWN) : null; }

    /**
     * A scan that could not finish: counts the start, and after {@link #MAX_TRIES} keeps UNKNOWN (the video plays,
     * as one the software decoder can't read does) rather than spend the work again on every start.
     */
    static void failed(SharedPreferences p, String key, File first) {
        int tries = p.getInt(key + "#tries", 0) + 1;
        if (tries >= MAX_TRIES) {
            Log.w("SedirFlash", "gave up after " + tries + " tries, plays unchecked: " + first.getPath());
            keep(p, key, first, UNKNOWN);
        } else p.edit().putInt(key + "#tries", tries).apply();
    }

    /** Keeps the answer under the key taken before the scan, dropping older answers for the same first file. */
    static void keep(SharedPreferences p, String key, File first, int changes) {
        String same = KEY + first.getPath() + "|";
        SharedPreferences.Editor e = p.edit();
        for (String old : p.getAll().keySet()) if (old.startsWith(same) && !old.equals(key)) e.remove(old);
        e.putInt(key, changes).apply();
    }

    /** The most luminance changes in any one second (see {@link FlashCheck}), or UNKNOWN, RETRY or CANCELLED. */
    static int scan(List<File> clips, BooleanSupplier cancel) {
        long start = SystemClock.uptimeMillis();
        FlashCheck check = new FlashCheck(K);
        List<float[]> head = new ArrayList<>();
        List<Float> headAt = new ArrayList<>();
        float offset = 0;
        for (File f : clips) {
            float[] end = new float[2];   // the clip's last frame, on the theme's time line, and its frame interval
            int r = clip(f, check, offset, start, cancel, head, headAt, end);
            if (r != 0) return r;
            offset = end[0] + end[1];   // the next clip (or the loop) follows one frame later
        }
        if (check.frames() < 2) return RETRY;
        for (int i = 0; i < head.size(); i++) check.feed(offset + headAt.get(i), head.get(i));   // the loop's seam
        int worst = check.worstChanges();
        Log.i("SedirFlash", clips.get(0).getPath() + (clips.size() > 1 ? " +" + (clips.size() - 1) : "") + ": " + check.frames()
                + " frames, " + offset + " s, worst " + worst + " changes/s, " + (SystemClock.uptimeMillis() - start) + " ms");
        return worst;
    }

    /** Feeds one clip; 0 when it was read to its end, else the answer to give up with. */
    private static int clip(File f, FlashCheck check, float offset, long start, BooleanSupplier cancel,
                            List<float[]> head, List<Float> headAt, float[] end) {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            ex.setDataSource(f.getPath());
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat t = ex.getTrackFormat(i);
                String m = t.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("video/")) { track = i; fmt = t; break; }
            }
            if (track < 0) return UNKNOWN;
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            String name = softwareDecoder(mime);
            if (name == null) { Log.i("SedirFlash", "no software decoder for " + mime); return UNKNOWN; }
            ex.selectTrack(track);
            codec = MediaCodec.createByCodecName(name);
            fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            codec.configure(fmt, null, null, 0);
            codec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false;
            int frames = 0;
            float first = Float.NaN, last = 0;
            while (!outDone) {
                if (cancel.getAsBoolean()) { Log.i("SedirFlash", "cancelled: " + f.getPath()); return CANCELLED; }
                if (SystemClock.uptimeMillis() - start > MAX_WORK_MS) { Log.i("SedirFlash", "out of time: " + f.getPath()); return RETRY; }
                if (!inDone) {
                    int in = codec.dequeueInputBuffer(10_000);
                    if (in >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(in);
                        int size = buf == null ? -1 : ex.readSampleData(buf, 0);
                        long t = ex.getSampleTime();
                        if (size < 0) {
                            codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            codec.queueInputBuffer(in, 0, size, t, 0);
                            ex.advance();
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10_000);
                if (out >= 0) {
                    if (info.size > 0) {
                        Image img = codec.getOutputImage(out);
                        if (img != null) {
                            float t = info.presentationTimeUs / 1e6f;
                            if (Float.isNaN(first)) first = t;
                            float at = t - first;
                            float[] lum = points(img);
                            img.close();
                            if (offset == 0 && at < WRAP_S) { head.add(lum); headAt.add(at); }   // the first second, again after the end
                            check.feed(offset + at, lum);
                            last = at;
                            frames++;
                        }
                    }
                    codec.releaseOutputBuffer(out, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                }
            }
            if (frames == 0) return RETRY;
            end[0] = offset + last;
            end[1] = frames > 1 ? last / (frames - 1) : 1 / 30f;
            return 0;
        } catch (Exception | Error e) {
            Log.w("SedirFlash", "scan " + f.getPath(), e);
            return RETRY;
        } finally {
            if (codec != null) { try { codec.stop(); } catch (Exception ignored) { } codec.release(); }
            ex.release();
        }
    }

    /** Relative luminance at K × K samples inside each point's patch of the picture (inside its crop). */
    private static float[] points(Image img) {
        Image.Plane y = img.getPlanes()[0];
        ByteBuffer b = y.getBuffer();
        int row = y.getRowStride(), px = y.getPixelStride(), limit = b.limit();
        Rect c = img.getCropRect();
        if (c == null || c.isEmpty()) c = new Rect(0, 0, img.getWidth(), img.getHeight());
        int w = c.width(), h = c.height(), gx = FlashCheck.SX * K, gy = FlashCheck.SY * K;
        int[] xs = new int[gx];
        for (int i = 0; i < gx; i++) xs[i] = (c.left + (2 * i + 1) * w / (2 * gx)) * px;
        float[] out = new float[gx * gy];
        for (int j = 0; j < gy; j++) {
            int base = (c.top + (2 * j + 1) * h / (2 * gy)) * row, py = j / K, sy = j % K;
            for (int i = 0; i < gx; i++) {
                int p = base + xs[i];
                out[((py * FlashCheck.SX) + i / K) * K * K + sy * K + i % K] = p < limit ? FlashCheck.luminance(b.get(p)) : 0;
            }
        }
        return out;
    }

    /** A software decoder for the type (OMX.google.* on Android 9, c2.android.* later), or null. */
    private static String softwareDecoder(String mime) {
        for (MediaCodecInfo ci : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (ci.isEncoder()) continue;
            String n = ci.getName();
            boolean soft = android.os.Build.VERSION.SDK_INT >= 29 ? ci.isSoftwareOnly() : n.startsWith("OMX.google.") || n.startsWith("c2.android.");
            if (!soft) continue;
            for (String t : ci.getSupportedTypes()) if (t.equalsIgnoreCase(mime)) return n;
        }
        return null;
    }
}
