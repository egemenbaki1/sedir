package app.sedir.home;

import android.view.Gravity;
import android.view.View;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.Toast;

/**
 * The smart bulb panel (S-Link / Tuya, on the local network): power, brightness, white and colour, effects, the film mode and the theme's light. MainActivity opens it from the Light feature and the remote's colour keys.
 */
final class BulbPanel {
    private final MainActivity home;

    BulbPanel(MainActivity home) { this.home = home; }

    TextView label, lightState;
    Boolean lightOn;
    int lightBright = 1000, lightTemp = 0;
    String lightMode = "white", lightColor = "";
    LinearLayout panel;
    boolean lightBusy;

    String lightText() {
        if (lightOn == null) return L.t("Işık", "Light");
        if (!lightOn) return L.t("Işık · Kapalı", "Light · Off");
        return L.t("Işık · Açık %", "Light · On %") + Math.max(1, Math.round(lightBright / 10f));
    }

    void showLight(org.json.JSONObject dps) {
        if (dps != null) {
            if (dps.has("20")) lightOn = dps.optBoolean("20");
            lightMode = dps.optString("21", lightMode);
            lightBright = dps.optInt("22", lightBright);
            lightTemp = dps.optInt("23", lightTemp);
            lightColor = dps.optString("24", lightColor);
            if ("colour".equals(lightMode) && lightColor.length() == 12) {
                try { lightBright = Integer.parseInt(lightColor.substring(8, 12), 16); } catch (Exception ignored) { }
            }
        }
        if (label != null) label.setText(lightText());
        if (lightState != null) lightState.setText(lightText());
    }

    /** Ampulün durumunu arka planda okur (ana ekran her açıldığında). */
    void refresh() {
        if (!Bulb.configured(home)) return;
        home.runBg(() -> {
            try { org.json.JSONObject d = Bulb.status(home); android.util.Log.i("SedirHome", "ampul durumu: " + d); home.postUi(() -> showLight(d)); }
            catch (Exception e) { android.util.Log.w("SedirHome", "ampul durumu", e); }
        });
    }

    /** DP gönder; bittiğinde durumu yeniden oku. */
    void sendLight(org.json.JSONObject dps, String pending) {
        stopEffect();
        if (lightBusy) return;
        lightBusy = true;
        if (pending != null) { if (label != null) label.setText(pending); if (lightState != null) lightState.setText(pending); }
        home.runBg(() -> {
            String err = null;
            org.json.JSONObject now = null;
            try {
                Bulb.set(home, dps);
                now = Bulb.status(home);
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "ampul", e);
                err = L.t("Ampule ulaşılamadı", "Couldn't reach the bulb");
            }
            final String fail = err;
            final org.json.JSONObject st = now;
            home.postUi(() -> {
                lightBusy = false;
                if (fail != null) {
                    if (label != null) label.setText(fail);
                    if (lightState != null) lightState.setText(fail);
                    home.ui.postDelayed(() -> showLight(null), 3000);
                } else showLight(st != null ? st : dps);
            });
        });
    }


    void lightPower(boolean on) {
        try { sendLight(new org.json.JSONObject().put("20", on), on ? L.t("Açılıyor…", "Turning on…") : L.t("Kapatılıyor…", "Turning off…")); } catch (Exception ignored) { }
    }

    void lightBrightness(int v) {
        try {
            org.json.JSONObject d = new org.json.JSONObject().put("20", true);
            if ("colour".equals(lightMode) && lightColor.length() == 12) {
                int h = Integer.parseInt(lightColor.substring(0, 4), 16), sat = Integer.parseInt(lightColor.substring(4, 8), 16);
                d.put("24", Bulb.hsv(h, sat, v));
            } else d.put("22", Math.max(10, v));
            sendLight(d, null);
        } catch (Exception ignored) { }
    }

    void lightWhite(int temp) {
        try {
            sendLight(new org.json.JSONObject().put("20", true).put("21", "white").put("23", temp).put("22", Math.max(10, lightBright)), null);
        } catch (Exception ignored) { }
    }

    void lightHue(int hue) {
        try {
            sendLight(new org.json.JSONObject().put("20", true).put("21", "colour").put("24", Bulb.hsv(hue, 1000, Math.max(10, lightBright))), null);
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- senaryolar ve efektler
    volatile int effect = 0;   // 0 yok; her yeni efekt numarası öncekini sonlandırır
    int effectSeq = 0;
    static final String[] EFFECTS = {L.t("Disko", "Disco"), "Strobe", L.t("Nefes", "Breathe"), L.t("Gökkuşağı", "Rainbow"), L.t("Mum alevi", "Candle")};

    void stopEffect() { effect = 0; }

    /** Efekt: ampule art arda komut gönderen arka plan döngüsü (Durdur ya da başka bir ışık komutuyla biter). */
    void startEffect(int kind) {
        final int my = ++effectSeq;
        effect = my;
        if (lightState != null) lightState.setText(L.t("Efekt · ", "Effect · ") + EFFECTS[kind]);
        if (label != null) label.setText(L.t("Efekt · ", "Effect · ") + EFFECTS[kind]);
        new Thread(() -> {
            java.util.Random rnd = new java.util.Random();
            int step = 0, hue = 0;
            try {
                if (kind == 1) Bulb.set(home, new org.json.JSONObject().put("20", true).put("21", "white").put("23", 1000));
                else if (kind == 4) Bulb.set(home, new org.json.JSONObject().put("20", true).put("21", "white").put("23", 0));
                else Bulb.set(home, new org.json.JSONObject().put("20", true).put("21", "colour"));
                while (effect == my) {
                    org.json.JSONObject d = new org.json.JSONObject();
                    long wait;
                    switch (kind) {
                        case 0:   // disko: rastgele canlı renkler
                            hue = (hue + 60 + rnd.nextInt(180)) % 360;
                            d.put("24", Bulb.hsv(hue, 1000, 1000));
                            wait = 320;
                            break;
                        case 1:   // strobe: tam parlak / kısık
                            d.put("22", step % 2 == 0 ? 1000 : 10);
                            wait = 180;
                            break;
                        case 2:   // nefes: yavaşça açılıp kısılan renk
                            int v = 100 + (int) (900 * (0.5 - 0.5 * Math.cos(step / 8.0 * Math.PI)));
                            d.put("24", Bulb.hsv(hue = (hue + 1) % 360, 900, v));
                            wait = 260;
                            break;
                        case 3:   // gökkuşağı: renk çemberinde yumuşak dönüş
                            hue = (hue + 10) % 360;
                            d.put("24", Bulb.hsv(hue, 1000, 1000));
                            wait = 300;
                            break;
                        default:  // mum alevi: sıcak ışıkta titreşim
                            d.put("22", 250 + rnd.nextInt(450));
                            wait = 150 + rnd.nextInt(200);
                    }
                    Bulb.set(home, d);
                    step++;
                    Thread.sleep(wait);
                }
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "efekt", e);
                if (effect == my) home.ui.post(() -> { effect = 0; showLight(null); if (lightState != null) lightState.setText(L.t("Ampule ulaşılamadı", "Couldn't reach the bulb")); });
            }
        }, "isik-efekti").start();
    }

    String nightLabel() {
        return NightReceiver.enabled(home) ? L.t("Gece modu · Açık (22:30–07:00)", "Night mode · On (22:30–07:00)") : L.t("Gece modu · Kapalı", "Night mode · Off");
    }

    /** Film modu: ampul çok loş ve sıcak, ekran hafif kısık. Normal: ampul gün ışığı, ekran tam parlak. */
    void filmMode(boolean on) {
        stopEffect();
        if (on) {
            scene("white", 0, 0, 80);
            if (!Dim.apply(home, 80)) home.grantOverlay();
            Toast.makeText(home, L.t("Film modu: ışık loş, ekran hafif kısık", "Movie mode: dim light, screen slightly dimmed"), Toast.LENGTH_SHORT).show();
        } else {
            scene("white", 500, 0, 1000);
            Dim.apply(home, 100);
            Toast.makeText(home, L.t("Normal: ışık ve ekran eski haline döndü", "Normal: light and screen are back as they were"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Hazır senaryo: tek komutta mod + renk/ton + parlaklık. */
    /** The theme's accent as a calm room light: its hue, a little less saturated, at 40 %. {hue, saturation, brightness} in Tuya units. */
    static int[] themeLight(int argb) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(argb | 0xff000000, hsv);
        return new int[]{Math.round(hsv[0]) % 360, Math.round(Math.min(1f, hsv[1]) * 850), 400};
    }

    void scene(String mode, int a, int b, int bright) {
        try {
            org.json.JSONObject d = new org.json.JSONObject().put("20", true).put("21", mode);
            if ("white".equals(mode)) d.put("23", a).put("22", bright);
            else d.put("24", Bulb.hsv(a, b, bright));
            sendLight(d, null);
        } catch (Exception ignored) { }
    }

    /** Işık paneli: güç, parlaklık, beyaz tonları, renkler, senaryolar, efektler. Geri ile kapanır. */
    void open() {
        if (panel != null) return;
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(36));
        LinearLayout head = new LinearLayout(home);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(home);
        ic.setImageResource(R.drawable.ic_bulb);
        ic.setColorFilter(Ui.ACCENT);
        head.addView(ic, new LinearLayout.LayoutParams(Ui.px(32), Ui.px(32)));
        LinearLayout titles = new LinearLayout(home);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(Ui.px(16), 0, 0, 0);
        TextView t = Ui.text(home, Ui.sans700, 26, Ui.INK);
        t.setText(L.t("Salon ışığı", "Living room light"));
        titles.addView(t);
        lightState = Ui.text(home, Ui.sans500, 17, Ui.INK_DIM);
        lightState.setText(lightText());
        titles.addView(lightState);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView hint = Ui.text(home, Ui.sans500, 15, Ui.INK_DIM);
        hint.setText(L.t("Geri: kapat", "Back: close"));
        head.addView(hint);
        panel.addView(head);

        LinearLayout r1 = lightRow(L.t("Güç", "Power"));
        r1.addView(lightChip(L.t("Aç", "On"), 0, v -> lightPower(true)));
        r1.addView(lightChip(L.t("Kapat", "Close"), 0, v -> lightPower(false)));
        LinearLayout r2 = lightRow(L.t("Parlaklık", "Brightness"));
        for (int pct : new int[]{10, 25, 50, 75, 100}) r2.addView(lightChip("%" + pct, 0, v -> lightBrightness(pct * 10)));
        LinearLayout r3 = lightRow(L.t("Beyaz ışık", "White light"));
        String[] wn = {L.t("Mum", "Candle"), L.t("Sıcak", "Warm"), L.t("Doğal", "Natural"), L.t("Gün ışığı", "Daylight"), L.t("Soğuk", "Cool")};
        int[] wt = {0, 250, 500, 750, 1000};
        int[] wc = {0xFFFFB46B, 0xFFFFCE95, 0xFFFFF0DC, 0xFFF4F6FF, 0xFFD6E6FF};
        for (int k = 0; k < wn.length; k++) { final int tt = wt[k]; r3.addView(lightChip(wn[k], wc[k], v -> lightWhite(tt))); }
        LinearLayout r4 = lightRow(L.t("Renk", "Colour"));
        int[] hues = {0, 15, 30, 45, 60, 90, 120, 160, 185, 205, 225, 255, 285, 320};
        for (int h : hues) {   // colour dots have no words: a screen reader and the spoken guide say the colour's name
            View dot = lightChip("", android.graphics.Color.HSVToColor(new float[]{h, .78f, 1f}), v -> lightHue(h));
            dot.setContentDescription(hueName(h));
            r4.addView(dot);
        }
        LinearLayout r0 = lightRow(L.t("Sahneler · ışık + ekran birlikte", "Scenes · light and screen together"));
        r0.addView(lightChip(L.t("Film modu", "Movie mode"), 0xFFFFB46B, v -> filmMode(true)));
        r0.addView(lightChip("Normal", 0, v -> filmMode(false)));
        final TextView[] nightChip = new TextView[1];
        nightChip[0] = (TextView) lightChip(nightLabel(), 0xFFFF9A3C, v -> {
            boolean on = !NightReceiver.enabled(home);
            NightReceiver.set(home, on);
            nightChip[0].setText(nightLabel());
            Toast.makeText(home, on ? L.t("Gece modu açık: her gece 22:30'da ekran kısılır, ışık sıcaklaşır; 07:00'de geri döner", "Night mode on: every night at 22:30 the screen dims and the light warms; back at 07:00")
                    : L.t("Gece modu kapandı", "Night mode off"), Toast.LENGTH_LONG).show();
        });
        r0.addView(nightChip[0]);
        LinearLayout r5 = lightRow(L.t("Senaryolar", "Scenes"));
        final int[] th = themeLight(Ui.ACCENT);
        r5.addView(lightChip(L.t("Temaya uy", "Match the theme"), Ui.ACCENT | 0xff000000, v -> scene("colour", th[0], th[1], th[2])));
        r5.addView(lightChip(L.t("Okuma", "Reading"), 0, v -> scene("white", 900, 0, 1000)));
        r5.addView(lightChip(L.t("Film", "Movie"), 0, v -> scene("white", 0, 0, 80)));
        r5.addView(lightChip(L.t("Romantik", "Romantic"), 0xFFFF7AB8, v -> scene("colour", 330, 750, 350)));
        r5.addView(lightChip(L.t("Odak", "Focus"), 0, v -> scene("white", 650, 0, 850)));
        r5.addView(lightChip(L.t("Gece", "Night"), 0xFFFF9A3C, v -> scene("colour", 28, 900, 60)));
        r5.addView(lightChip(L.t("Uyku", "Sleep"), 0xFFFF5A52, v -> scene("colour", 5, 1000, 20)));
        LinearLayout r6 = lightRow(L.t("Efektler", "Effects"));
        for (int k = 0; k < EFFECTS.length; k++) { final int kk = k; r6.addView(lightChip(EFFECTS[k], 0, v -> startEffect(kk))); }
        r6.addView(lightChip(L.t("Durdur", "Stop"), 0, v -> { stopEffect(); showLight(null); refresh(); }));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.px(1180), -2, Gravity.CENTER);
        home.presentPanel(panel, lp, panel);
        r1.getChildAt(lightOn != null && lightOn ? 1 : 0).requestFocus();
        refresh();
    }

    LinearLayout lightRow(String title) {
        TextView t = home.caps(title.toUpperCase(L.locale()));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.px(22);
        tl.bottomMargin = Ui.px(10);
        panel.addView(t, tl);
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        panel.addView(row);
        return row;
    }

    /** Panel düğmesi: yazılı ya da (renk için) yalnızca renkli daire. */
    static String hueName(int h) {
        if (h < 8 || h >= 345) return L.t("Kırmızı", "Red");
        if (h < 22) return L.t("Kırmızı turuncu", "Red orange");
        if (h < 38) return L.t("Turuncu", "Orange");
        if (h < 52) return L.t("Kehribar", "Amber");
        if (h < 75) return L.t("Sarı", "Yellow");
        if (h < 105) return L.t("Sarı yeşil", "Yellow green");
        if (h < 140) return L.t("Yeşil", "Green");
        if (h < 172) return L.t("Deniz yeşili", "Sea green");
        if (h < 195) return L.t("Turkuaz", "Turquoise");
        if (h < 215) return L.t("Gök mavisi", "Sky blue");
        if (h < 240) return L.t("Mavi", "Blue");
        if (h < 270) return L.t("Lacivert mor", "Indigo");
        if (h < 300) return L.t("Mor", "Purple");
        return L.t("Pembe", "Pink");
    }

    View lightChip(String label, int swatch, View.OnClickListener click) {
        TextView c = Ui.text(home, Ui.sans600, 18, Ui.INK);
        c.setText(label);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setFocusable(true);
        c.setClickable(true);
        final boolean dot = label.isEmpty();
        final int idle = dot ? swatch : swatch != 0 ? (swatch & 0x00FFFFFF) | 0x38000000 : Ui.CHIP;
        final android.graphics.drawable.GradientDrawable bgd = Ui.rounded(999, idle, Ui.LINE);
        c.setBackground(bgd);
        if (!dot) c.setPadding(Ui.px(22), 0, Ui.px(22), 0);
        c.setOnClickListener(click);
        c.setOnFocusChangeListener((v, has) -> {
            if (dot) bgd.setStroke(has ? Ui.px(4) : Math.max(1, Ui.px(1)), has ? Ui.FOCUS : Ui.LINE);
            else { bgd.setColor(has ? Ui.FOCUS : idle); c.setTextColor(has ? Ui.DARK : Ui.INK); }
            v.animate().scaleX(has ? 1.1f : 1f).scaleY(has ? 1.1f : 1f).setDuration(150).start();
        });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dot ? Ui.px(52) : -2, Ui.px(52));
        lp.rightMargin = Ui.px(dot ? 12 : 12);
        c.setLayoutParams(lp);
        return c;
    }

    void close() {
        if (panel != null) home.root.removeView(panel);
        panel = null;
        lightState = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }
}
