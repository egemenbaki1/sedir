package app.sedir.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;

import org.json.JSONObject;

/**
 * Ambilight: Zapla oynatırken videonun baskın rengini birkaç saniyede bir gönderir; açıksa akıllı ampul o renge geçer.
 * Ampul yerel ağda yavaş yanıt verdiği için yalnızca belirgin renk değişiminde ve en sık 1,5 sn'de bir komut gider.
 * Oynatma bitince ampul önceki durumuna döner.
 */
public class Ambi extends BroadcastReceiver {
    private static long lastSent;
    private static float[] lastHsv;
    private static JSONObject saved;
    private static final Object LOCK = new Object();

    static boolean enabled(Context c) { return prefs(c).getBoolean("ambilight", false); }

    static void set(Context c, boolean on) { prefs(c).edit().putBoolean("ambilight", on).apply(); }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        if (!enabled(app) || !Bulb.configured(app)) return;   // ampul kurulu değilse her renk için iş parçacığı açılmaz
        final boolean end = intent.getBooleanExtra("end", false);
        final int rgb = intent.getIntExtra("rgb", 0);
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                synchronized (LOCK) {
                    if (end) { restore(app); return; }
                    long now = System.currentTimeMillis();
                    float[] hsv = new float[3];
                    Color.colorToHSV(rgb, hsv);
                    if (lastHsv != null && now - lastSent < 1500) return;
                    if (lastHsv != null) {
                        float dh = Math.abs(hsv[0] - lastHsv[0]);
                        dh = Math.min(dh, 360 - dh);
                        if (dh < 14 && Math.abs(hsv[1] - lastHsv[1]) < .15f && Math.abs(hsv[2] - lastHsv[2]) < .15f) return;
                    }
                    if (saved == null) { try { saved = Bulb.status(app); } catch (Exception e) { saved = null; }
                        if (saved == null) saved = new JSONObject(); }
                    int s = Math.round(Math.min(1f, hsv[1] * 1.25f) * 1000);
                    int v = Math.max(60, Math.round(hsv[2] * 900));
                    JSONObject dps = new JSONObject().put("20", true);
                    if (s < 120) dps.put("21", "white").put("22", Math.max(10, v)).put("23", 300);   // gri sahne: sıcak beyaz
                    else dps.put("21", "colour").put("24", Bulb.hsv(Math.round(hsv[0]), s, v));
                    Bulb.set(app, dps);
                    lastHsv = hsv;
                    lastSent = now;
                }
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "ambilight", e);
            } finally {
                pr.finish();
            }
        }, "ambilight").start();
    }

    private static void restore(Context app) throws Exception {
        lastHsv = null;
        if (saved == null) return;
        JSONObject dps = new JSONObject();
        for (String k : new String[]{"20", "21", "22", "23", "24"}) if (saved.has(k)) dps.put(k, saved.get(k));
        saved = null;
        if (dps.length() > 0) Bulb.set(app, dps);
    }
}
