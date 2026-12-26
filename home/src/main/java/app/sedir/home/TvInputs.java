package app.sedir.home;

import android.content.Context;
import android.content.Intent;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;

import java.util.ArrayList;
import java.util.List;

/**
 * The TV's own inputs (HDMI 1, HDMI 2, AV…) on TVs with Android TV built in: one press from the home screen to the
 * game console or the set-top box. A box such as the Mi Box has none, and then nothing about inputs is shown.
 * Opening one hands it to the TV's own input app (Live TV), as the stock home does.
 */
final class TvInputs {
    private TvInputs() { }

    static final class In {
        final String id, label;
        In(String id, String label) { this.id = id; this.label = label; }
    }

    /** Debug only (adb: --ez fakeinputs true): two made-up inputs, to see the menus on a device that has none. */
    static boolean fake;

    static List<In> list(Context c) {
        List<In> out = new ArrayList<>();
        if (fake) { out.add(new In("fake/HDMI1", "HDMI 1")); out.add(new In("fake/HDMI2", "HDMI 2 · PlayStation")); return out; }
        try {
            TvInputManager m = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
            if (m == null) return out;
            for (TvInputInfo i : m.getTvInputList()) {
                if (!i.isPassthroughInput() || i.isHidden(c)) continue;   // tuners are channels, not inputs; hidden = the user hid it in TV settings
                CharSequence custom = i.loadCustomLabel(c), label = custom != null && custom.length() > 0 ? custom : i.loadLabel(c);
                out.add(new In(i.getId(), label == null ? i.getId() : label.toString()));
            }
        } catch (Exception ignored) { }   // a device without the TV input service
        return out;
    }

    static boolean any(Context c) { return !list(c).isEmpty(); }

    static String label(Context c, String id) {
        for (In i : list(c)) if (i.id.equals(id)) return i.label;
        return null;
    }

    /** Switches the TV to the input. False if no app takes it. */
    static boolean open(Context c, String id) {
        try {
            c.startActivity(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
