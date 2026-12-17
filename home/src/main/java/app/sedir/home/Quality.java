package app.sedir.home;

import android.content.Context;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.view.Display;
import android.view.WindowManager;

/**
 * Picks the sharpest media this TV can really show. A theme video "x.mp4" may come with "x-2160p.mp4" (HEVC Main10);
 * that one plays only when the screen has a 4K mode and the box has a hardware HEVC Main10 decoder for it,
 * because Android draws apps at 1080p and only the video plane reaches 4K.
 */
final class Quality {
    static final String UHD_SUFFIX = "-2160p";
    private static Boolean uhd;

    private Quality() { }

    static synchronized boolean uhdVideo(Context c) {
        if (uhd == null) uhd = screen4k(c) && hevc10Decoder();
        return uhd;
    }

    /** The 4K variant's name for a video, or null when the name is not a video. */
    static String uhdName(String media) {
        int dot = media == null ? -1 : media.lastIndexOf('.');
        if (dot <= 0 || !media.substring(dot).equalsIgnoreCase(".mp4") || media.endsWith(UHD_SUFFIX + ".mp4")) return null;
        return media.substring(0, dot) + UHD_SUFFIX + media.substring(dot);
    }

    private static boolean screen4k(Context c) {
        try {
            Display d = ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
            for (Display.Mode m : d.getSupportedModes())
                if (Math.max(m.getPhysicalWidth(), m.getPhysicalHeight()) >= 3840) return true;
        } catch (Exception ignored) { }
        return false;
    }

    private static boolean hevc10Decoder() {
        try {
            for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                if (info.isEncoder() || software(info)) continue;
                for (String type : info.getSupportedTypes()) {
                    if (!type.equalsIgnoreCase("video/hevc")) continue;
                    MediaCodecInfo.CodecCapabilities caps = info.getCapabilitiesForType(type);
                    MediaCodecInfo.VideoCapabilities v = caps.getVideoCapabilities();
                    if (v == null || !v.areSizeAndRateSupported(3840, 2160, 30)) continue;
                    for (MediaCodecInfo.CodecProfileLevel pl : caps.profileLevels)
                        if (pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10) return true;
                }
            }
        } catch (Exception ignored) { }
        return false;
    }

    private static boolean software(MediaCodecInfo info) {
        if (Build.VERSION.SDK_INT >= 29) return info.isSoftwareOnly();
        String n = info.getName().toLowerCase(java.util.Locale.ROOT);
        return n.startsWith("omx.google.") || n.startsWith("c2.android.") || n.contains(".sw.");
    }
}
