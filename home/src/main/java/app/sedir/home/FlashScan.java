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
    /** Bumped when how a scan reads changes, so older answers are read again (they stay out of backups: {@link #old}). */
    static final String KEY = "flash3:";

    /** A key of this scan's (an answer or a content summary), of this version or an older one. */
    static boolean old(String key) {
        int c = key.indexOf(':');
        return c > 0 && key.substring(0, c).matches("flash\\d*(sum)?");
    }
    private static final float WRAP_S = 1f;
    /** Samples per point each way. */
    static final int K = 5;

    private FlashScan() { }

    /** Prefix of the stored content summary of a set of files, keyed by their paths, sizes and dates. */
    static final String SUM = "flash3sum:";

    /** The quick key of a set of files (paths, sizes, dates): where its content summary is kept. */
    static String fileKey(List<File> clips) {
        StringBuilder b = new StringBuilder(SUM);
        for (File f : clips) b.append(f.getPath()).append('|').append(f.length()).append('|').append(f.lastModified()).append(';');
        return b.toString();
    }

    /** The answer's key, from the content summary already worked out for these files, or null. */
    static String contentKey(SharedPreferences p, String fileKey) {
        String sum = p.getString(fileKey, null);
        return sum == null ? null : KEY + sum;
    }

    /**
     * Works out the files' content summary (SHA-256 of every byte, in order) and keeps it under the quick key, so the
     * same video imported again, or under another name, is not scanned again. Off the main thread: a 15 MB clip
     * takes a moment on a TV box.
     */
    static String summarise(SharedPreferences p, String fileKey, List<File> clips) throws java.io.IOException {
        java.security.MessageDigest md;
        try { md = java.security.MessageDigest.getInstance("SHA-256"); } catch (java.security.NoSuchAlgorithmException e) { throw new java.io.IOException(e); }
        byte[] buf = new byte[1 << 16];
        for (File f : clips) {
            long n0 = f.length();   // each file's length first: where one clip ends is part of what was judged
            for (int i = 0; i < 8; i++) md.update((byte) (n0 >>> (8 * i)));
            try (java.io.InputStream in = new java.io.FileInputStream(f)) {
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte x : md.digest()) hex.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        String first = fileKey.substring(0, fileKey.indexOf('|') + 1);   // drop the summaries of older copies at that path
        SharedPreferences.Editor e = p.edit();
        for (String old : p.getAll().keySet())
            if (old.startsWith(first) && !old.equals(fileKey) || stale(old)) e.remove(old);
        e.putString(fileKey, hex.toString()).apply();
        return KEY + hex;
    }

    /** An answer kept by an older version (by file path, not content): no key of this version reaches it any more. */
    static boolean stale(String key) {
        return old(key) && !key.startsWith(SUM) && !(key.startsWith(KEY) && !key.startsWith(KEY + "/"));
    }

    /** The kept answer, or null when it was never scanned. */
    static Integer known(SharedPreferences p, String key) { return key != null && p.contains(key) ? p.getInt(key, UNKNOWN) : null; }

    /**
     * A scan that could not finish: counts the start, and after {@link #MAX_TRIES} keeps UNKNOWN (the video plays,
     * as one the software decoder can't read does) rather than spend the work again on every start.
     */
    static void failed(SharedPreferences p, String key, File first) {
        int tries = p.getInt(key + "#tries", 0) + 1;
        if (tries >= MAX_TRIES) {
            Log.w("SedirFlash", "gave up after " + tries + " tries, plays unchecked: " + first.getPath());
            p.edit().remove(key + "#tries").putInt(key, UNKNOWN).apply();
        } else p.edit().putInt(key + "#tries", tries).apply();
    }

    static void keep(SharedPreferences p, String key, int changes) { p.edit().remove(key + "#tries").putInt(key, changes).apply(); }

    /**
     * Feeds FlashCheck on its own thread, so reading a frame's brightness and judging the frame before it run at the
     * same time (on a TV box each takes about as long as the decoder: one after the other, they tripled the scan).
     */
    private static final class Feeder extends Thread {
        private static final Object[] END = new Object[0];
        final FlashCheck check;
        private final java.util.concurrent.ArrayBlockingQueue<Object[]> queue = new java.util.concurrent.ArrayBlockingQueue<>(8);
        volatile long busyMs;
        volatile Throwable failed;

        Feeder(FlashCheck check) { super("sedir-flash-feed"); this.check = check; setPriority(Thread.MIN_PRIORITY); }

        void put(float t, float[] lum) throws InterruptedException { offer(new Object[]{t, lum}); }

        /** Waits for every frame put so far to be judged. */
        void finish() throws InterruptedException { offer(END); join(); }

        /** Queues, but never waits on a judge that has died (its queue would stay full). */
        private void offer(Object[] f) throws InterruptedException {
            while (!queue.offer(f, 100, java.util.concurrent.TimeUnit.MILLISECONDS))
                if (failed != null || !isAlive()) break;
            if (failed != null) throw new IllegalStateException("feed", failed);
        }

        @Override public void run() {
            try {
                while (true) {
                    Object[] f = queue.take();
                    if (f == END) return;
                    long a = SystemClock.uptimeMillis();
                    check.feed((Float) f[0], (float[]) f[1]);
                    busyMs += SystemClock.uptimeMillis() - a;
                }
            } catch (InterruptedException ignored) {
            } catch (Throwable e) { failed = e; }
        }
    }

    /** Time spent, for the log: waiting on the decoder, reading frames. */
    private static final class Times { long decodeWaitMs, readMs, queueMs, imageMs, inputMs, setupMs; }

    /** The most luminance changes in any one second (see {@link FlashCheck}), or UNKNOWN, RETRY or CANCELLED. */
    static int scan(List<File> clips, BooleanSupplier cancel) {
        long start = SystemClock.uptimeMillis();
        Feeder feed = new Feeder(new FlashCheck(K));
        feed.start();
        Times times = new Times();
        try {
            List<float[]> head = new ArrayList<>();
            List<Float> headAt = new ArrayList<>();
            float offset = 0;
            for (File f : clips) {
                float[] end = new float[2];   // the clip's last frame, on the theme's time line, and its frame interval
                int r = clip(f, feed, offset, start, cancel, head, headAt, end, times);
                if (r != 0) return r;
                offset = end[0] + end[1];   // the next clip (or the loop) follows one frame later
            }
            for (int i = 0; i < head.size(); i++) feed.put(offset + headAt.get(i), head.get(i));   // the loop's seam
            feed.finish();
            if (feed.failed != null) { Log.w("SedirFlash", "feed", feed.failed); return RETRY; }
            FlashCheck check = feed.check;
            if (check.frames() < 2) return RETRY;
            int worst = check.worstChanges();
            Log.i("SedirFlash", clips.get(0).getPath() + (clips.size() > 1 ? " +" + (clips.size() - 1) : "") + ": " + check.frames()
                    + " frames, " + offset + " s, worst " + worst + " changes/s, " + (SystemClock.uptimeMillis() - start) + " ms (decoder wait "
                    + times.decodeWaitMs + ", image " + times.imageMs + ", read " + times.readMs + ", input " + times.inputMs + ", setup " + times.setupMs
                    + ", waiting for the judge " + times.queueMs + ", judge " + feed.busyMs + ")");
            return worst;
        } catch (InterruptedException e) {
            return CANCELLED;
        } finally {
            feed.interrupt();
        }
    }

    /** Feeds one clip; 0 when it was read to its end, else the answer to give up with. */
    private static int clip(File f, Feeder feed, float offset, long start, BooleanSupplier cancel,
                            List<float[]> head, List<Float> headAt, float[] end, Times times) {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            long s0 = SystemClock.uptimeMillis();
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
            fmt.setInteger(MediaFormat.KEY_PRIORITY, 1);   // not real time: a batch job, as fast as it goes
            codec.configure(fmt, null, null, 0);
            codec.start();
            times.setupMs += SystemClock.uptimeMillis() - s0;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false;
            int frames = 0;
            float first = Float.NaN, last = 0;
            byte[] rows = null;
            while (!outDone) {
                if (cancel.getAsBoolean()) { Log.i("SedirFlash", "cancelled: " + f.getPath()); return CANCELLED; }
                if (SystemClock.uptimeMillis() - start > MAX_WORK_MS) { Log.i("SedirFlash", "out of time: " + f.getPath()); return RETRY; }
                long in0 = SystemClock.uptimeMillis();
                while (!inDone) {   // keep the decoder's input full
                    int in = codec.dequeueInputBuffer(0);
                    if (in < 0) break;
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
                long w = SystemClock.uptimeMillis();
                times.inputMs += w - in0;
                int out = codec.dequeueOutputBuffer(info, 10_000);
                times.decodeWaitMs += SystemClock.uptimeMillis() - w;
                if (out >= 0) {
                    if (info.size > 0) {
                        long g = SystemClock.uptimeMillis();
                        Image img = codec.getOutputImage(out);
                        times.imageMs += SystemClock.uptimeMillis() - g;
                        if (img != null) {
                            long r = SystemClock.uptimeMillis();
                            float t = info.presentationTimeUs / 1e6f;
                            if (Float.isNaN(first)) first = t;
                            float at = t - first;
                            int stride = img.getPlanes()[0].getRowStride();
                            if (rows == null || rows.length < stride) rows = new byte[stride];   // a clip may grow mid-way
                            float[] lum = points(img, rows);
                            img.close();
                            times.readMs += SystemClock.uptimeMillis() - r;
                            if (offset == 0 && at < WRAP_S) { head.add(lum); headAt.add(at); }   // the first second, again after the end
                            long q = SystemClock.uptimeMillis();
                            feed.put(offset + at, lum);
                            times.queueMs += SystemClock.uptimeMillis() - q;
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
        } catch (InterruptedException e) {
            return CANCELLED;
        } catch (Exception | Error e) {
            Log.w("SedirFlash", "scan " + f.getPath(), e);
            return RETRY;
        } finally {
            if (codec != null) { try { codec.stop(); } catch (Exception ignored) { } codec.release(); }
            ex.release();
        }
    }

    private static final int GX = FlashCheck.SX * K, GY = FlashCheck.SY * K;
    /** Where sample column i and sample row j go in a frame's array (FlashCheck's layout), worked out once. */
    private static final int[] COL = new int[GX], ROW = new int[GY];
    static {
        for (int i = 0; i < GX; i++) COL[i] = (i / K) * K * K + i % K;
        for (int j = 0; j < GY; j++) ROW[j] = (j / K) * FlashCheck.SX * K * K + (j % K) * K;
    }

    /**
     * Relative luminance at K × K samples inside each point's patch of the picture (inside its crop). Each sampled row
     * is copied out in one go ({@code rows}, a row's size) and read from there: a byte at a time from the decoder's
     * buffer was most of the work.
     */
    private static float[] points(Image img, byte[] rows) {
        Image.Plane y = img.getPlanes()[0];
        ByteBuffer b = y.getBuffer();
        int row = y.getRowStride(), px = y.getPixelStride(), limit = b.limit();
        Rect c = img.getCropRect();
        if (c == null || c.isEmpty()) c = new Rect(0, 0, img.getWidth(), img.getHeight());
        int w = c.width(), h = c.height();
        int[] xs = new int[GX];
        for (int i = 0; i < GX; i++) xs[i] = (c.left + (2 * i + 1) * w / (2 * GX)) * px;
        int from = c.left * px, len = Math.min(rows.length, xs[GX - 1] + 1);
        float[] out = new float[GX * GY];
        for (int j = 0; j < GY; j++) {
            int base = (c.top + (2 * j + 1) * h / (2 * GY)) * row;
            int n = Math.min(len, limit - base);
            if (n <= from) continue;   // past the buffer (a cropped last row): stays 0
            b.position(base + from);
            b.get(rows, from, n - from);
            int o = ROW[j];
            for (int i = 0; i < GX; i++) {
                int x = xs[i];
                if (x < n) out[o + COL[i]] = FlashCheck.luminance(rows[x]);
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
