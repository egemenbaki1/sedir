package app.sedir.home;

import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * The Modüler home (a three-row modular synth chassis): its views and what fills them. Built by MainActivity when the theme's skeleton is "moduler".
 */
final class ModulerHome {
    private final MainActivity home;

    ModulerHome(MainActivity home) { this.home = home; }

    ModulerScene.Rack scene;
    ModulerScene.CableLayer cable;
    MusicCard music;
    ModulerScene.MenuKey menuKey;
    final List<ModulerScene.AppSlot> appSlots = new ArrayList<>();
    final List<ModulerScene.StepKey> keys = new ArrayList<>();
    View lastApp, lastKey;
    volatile long foreAt;
    int finish;

    void build() {
        home.skBegin();
        int TL = Gravity.TOP | Gravity.START;
        finish = home.prefs.getInt("moduler_finish", ModulerScene.FINISH_ALU);
        scene = new ModulerScene.Rack(home);
        scene.setFinish(finish);
        scene.setBrand(home.homeName());
        scene.setActive(home.resumed);
        home.main.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        cable = new ModulerScene.CableLayer(home);
        cable.setActive(home.resumed);

        if (Ui.pack.slot("music").show && home.prefs.getBoolean("show_music", true)) {
            music = new MusicCard(home, MusicCard.MODULER);
            music.tint(ModulerScene.ink(finish), ModulerScene.inkDim(finish));
            home.main.addView(music, home.box(430, -2, TL, ModulerScene.SCOPE_X + 26, ModulerScene.ROW1_Y + 234, 0, 0));
            final MusicCard mc = music;
            scene.playing = mc::playing;
        }

        // Row 1: Control ☰ button
        List<View> nav = home.skRow();

        // Row 2: 5 app modules (4 apps + All apps)
        List<View> apps = new ArrayList<>();
        int max = Ui.pack.slot("apps").max > 0 ? Math.min(4, Ui.pack.slot("apps").max) : 4;
        List<String[]> list = home.skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        scene.setAppCount(list.size());
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(home, pkg);   // the user's pick ("Change icon") or the app's own
            final ModulerScene.AppSlot slot = new ModulerScene.AppSlot(home, j, pkg, label, icon);
            slot.setFinish(finish);
            slot.setOnClickListener(v -> { if (pkg == null) home.openDrawer(); else home.launchPkg(pkg, label); });
            home.appHold(slot, pkg, label);
            slot.setTag(R.id.sedir_pkg, pkg);
            slot.onFocused = () -> {
                lastApp = slot;
                if (cable != null) cable.aim(ModulerScene.MASTER_JACK_X, ModulerScene.MASTER_JACK_Y,
                        slot.jackX(), slot.jackY(), 36, false);
            };
            slot.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN
                        && MainActivity.NAV_MEMORY && lastKey != null && lastKey.isAttachedToWindow()) {
                    lastKey.requestFocus();
                    return true;
                }
                return false;
            });
            home.main.addView(slot, home.box(ModulerScene.AppSlot.W, ModulerScene.AppSlot.H, TL,
                    ModulerScene.APP_X0 + j * (ModulerScene.APP_W + ModulerScene.APP_GAP), ModulerScene.ROW2_Y, 0, 0));
            appSlots.add(slot);
            apps.add(slot);
            home.skStops.add(slot);
        }

        // Row 3: 3 command modules (GÖRÜNTÜ / GÜN / SİSTEM)
        List<View> bar = new ArrayList<>();
        List<Features.F> all = home.features();
        float gx = ModulerScene.POWER_X + ModulerScene.POWER_W + ModulerScene.CMD_GAP;
        float kx = gx + ModulerScene.CMD_PAD;
        for (String id : home.dockKeys()) {
            if (id.equals("|")) {
                kx += ModulerScene.CMD_PAD * 2 + ModulerScene.CMD_GAP;
                continue;
            }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if ("power".equals(ft.id)) {
                // The rack's own POWER module is the power key: a tenth step key would sit past the right edge
                ModulerScene.PowerSwitch ps = new ModulerScene.PowerSwitch(home, ft.label());
                ps.setOnClickListener(v -> ft.open.run());
                home.main.addView(ps, home.box(ModulerScene.PowerSwitch.W, ModulerScene.PowerSwitch.H, TL,
                        ModulerScene.PowerSwitch.X, ModulerScene.PowerSwitch.Y, 0, 0));
                bar.add(0, ps);
                home.skStops.add(ps);
                continue;
            }
            final float x = kx, y = ModulerScene.ROW3_Y + 32;
            ModulerScene.StepKey k = new ModulerScene.StepKey(home, ft.id, ft.label(), x, y);
            k.setFinish(finish);
            if ("wall".equals(ft.id)) home.sceneOption = () -> cycleFinish();
            k.setOnClickListener(v -> ft.open.run());
            k.onFocused = () -> {
                lastKey = k;
                if (cable != null) cable.aim(ModulerScene.POWER_JACK_X, ModulerScene.POWER_JACK_Y,
                        k.jackX(), k.jackY(), 32, false);
            };
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN
                        && MainActivity.NAV_MEMORY && lastApp != null && lastApp.isAttachedToWindow()) {
                    lastApp.requestFocus();
                    return true;
                }
                return false;
            });
            home.main.addView(k, home.box(ModulerScene.StepKey.W, ModulerScene.StepKey.H, TL, x, y, 0, 0));
            keys.add(k);
            home.skStop(bar, k);
            kx += ModulerScene.StepKey.W;
        }

        // Cable overlay on top of all modules
        home.main.addView(cable, new FrameLayout.LayoutParams(-1, -1));
        home.skRows.add(apps);
        home.skRows.add(bar);
        updateClock();
        if (!home.weatherText.isEmpty()) weatherFill();

        home.main.post(() -> {
            Skeletons.link(home.skRows);
            View f = home.getCurrentFocus();
            if (f instanceof ModulerScene.AppSlot) {
                ModulerScene.AppSlot s = (ModulerScene.AppSlot) f;
                cable.aim(ModulerScene.MASTER_JACK_X, ModulerScene.MASTER_JACK_Y, s.jackX(), s.jackY(), 36, true);
            } else if (!appSlots.isEmpty()) {
                ModulerScene.AppSlot s = appSlots.get(0);
                cable.aim(ModulerScene.MASTER_JACK_X, ModulerScene.MASTER_JACK_Y, s.jackX(), s.jackY(), 36, true);
            }
            if ((f == null || !home.skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    void cycleFinish() {
        finish = (finish + 1) % 3;
        home.prefs.edit().putInt("moduler_finish", finish).apply();
        if (scene != null) scene.setFinish(finish);
        if (menuKey != null) menuKey.setFinish(finish);
        for (ModulerScene.AppSlot s : appSlots) s.setFinish(finish);
        for (ModulerScene.StepKey k : keys) k.setFinish(finish);
        if (music != null) music.tint(ModulerScene.ink(finish), ModulerScene.inkDim(finish));
        Toast.makeText(home, ModulerScene.finishName(finish), Toast.LENGTH_SHORT).show();
    }

    void updateClock() {
        if (scene == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY), m = c.get(Calendar.MINUTE), s = c.get(Calendar.SECOND);
        scene.setNight(h >= 19 || h < 7);
        scene.setTime(h, m, s, home.dateText, home.colonDim);
    }

    void weatherFill() {
        if (scene == null || home.weatherText.isEmpty()) return;
        scene.setWeather(home.wxTemp(), home.wxDesc().replace("  ", " "), null, null);
        if (System.currentTimeMillis() - foreAt < 1_800_000L) return;
        foreAt = System.currentTimeMillis();
        final ModulerScene.Rack rack = scene;
        home.runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { foreAt = 0; return; }
            String[] names = new String[3], temps = new String[3];
            for (int i = 0; i < 3 && i + 1 < f.length; i++) {
                names[i] = f[i + 1][0];
                temps[i] = f[i + 1][1];
            }
            home.postUi(() -> {
                if (scene == rack) rack.setWeather(null, null, names, temps);
            });
        });
    }
}
