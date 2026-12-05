package app.sedir.home;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Calendar;
import java.util.Locale;

/**
 * Sabah brifingi: alarm çalınca müzikten önce Türkçe sesli özet — tarih, hava, piyasalar, varsa yaklaşan resmi tatil.
 * Konuşma bitince (ya da en geç 45 sn sonra) {@code then} çalışır. Türkçe ses yoksa sessizce atlanır.
 */
final class Brief {
    private Brief() { }

    private static final String[] DAYS = {"Pazar", "Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi"}, EN_DAYS = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] MONTHS = {"Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"}, EN_MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
    private static TextToSpeech tts;

    /** Ağ işi: brifing metnini hazırlar. */
    static String text() {
        if (!L.tr()) return textEn();
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        StringBuilder sb = new StringBuilder(h < 12 ? "Günaydın. " : h < 18 ? "İyi günler. " : "İyi akşamlar. ");
        sb.append("Bugün ").append(c.get(Calendar.DAY_OF_MONTH)).append(' ').append(MONTHS[c.get(Calendar.MONTH)])
                .append(' ').append(DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]).append(". ");
        sb.append("Saat ").append(h).append(c.get(Calendar.MINUTE) == 0 ? "" : " " + c.get(Calendar.MINUTE)).append(". ");
        String wx = Weather.fetch();   // "12°  Parçalı bulutlu  ·  İzmir"
        if (wx != null) {
            String[] p = wx.split("·");
            String city = p.length > 1 ? p[1].trim().replace("Izmir", "İzmir").replace("Istanbul", "İstanbul") : "";
            String main = p[0].trim();
            int d = main.indexOf('°');
            if (d > 0) {
                sb.append(city.isEmpty() ? "Dışarıda" : city + "'de").append(" hava ").append(main.substring(0, d).trim()).append(" derece");
                String desc = main.substring(d + 1).trim().toLowerCase(new Locale("tr"));
                if (!desc.isEmpty()) sb.append(", ").append(desc);
                sb.append(". ");
            }
        }
        try {
            Today.load();
            StringBuilder r = new StringBuilder();
            for (Today.Rate x : Today.rates) {
                if (!x.name.equals("Dolar") && !x.name.equals("Euro") && !x.name.equals("Gram altın")) continue;
                String v = x.value.replace("₺", "").replace("$", "").trim();
                int comma = v.indexOf(',');
                String lira = comma > 0 ? v.substring(0, comma).replace(".", "") : v.replace(".", "");
                String kurus = comma > 0 && v.length() >= comma + 3 ? v.substring(comma + 1, comma + 3) : "";
                r.append(x.name).append(' ').append(lira).append(" lira");
                if (!kurus.isEmpty() && !kurus.equals("00") && !x.name.equals("Gram altın")) r.append(' ').append(Integer.parseInt(kurus)).append(" kuruş");
                r.append(", ");
            }
            if (r.length() > 0) sb.append("Piyasalarda ").append(r.substring(0, r.length() - 2)).append(". ");
            if (!Today.holidays.isEmpty()) {
                Today.Holiday hd = Today.holidays.get(0);
                long days = (Today.startOfDay(hd.time) - Today.startOfDay(System.currentTimeMillis())) / 86_400_000L;
                if (days == 0) sb.append("Bugün resmi tatil: ").append(hd.name).append(". ");
                else if (days <= 7) sb.append(days == 1 ? "Yarın " : days + " gün sonra ").append(hd.name).append(". ");
            }
        } catch (Exception ignored) { }
        sb.append("İyi bir gün dilerim.");
        return sb.toString();
    }

    /** English brief: date, time and weather (markets and holidays are Turkish data, so they are left out). */
    private static String textEn() {
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY), m = c.get(Calendar.MINUTE);
        StringBuilder sb = new StringBuilder(h < 12 ? "Good morning. " : h < 18 ? "Good afternoon. " : "Good evening. ");
        sb.append("Today is ").append(EN_DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]).append(", ")
                .append(EN_MONTHS[c.get(Calendar.MONTH)]).append(' ').append(c.get(Calendar.DAY_OF_MONTH)).append(". ");
        sb.append("It's ").append(h).append(m == 0 ? " o'clock" : String.format(Locale.ROOT, ":%02d", m)).append(". ");
        String wx = Weather.fetch();
        if (wx != null) {
            String[] p = wx.split("·");
            String city = p.length > 1 ? p[1].trim() : "";
            String main = p[0].trim();
            int d = main.indexOf('°');
            if (d > 0) {
                sb.append(city.isEmpty() ? "Outside" : "In " + city).append(" it's ").append(main.substring(0, d).trim()).append(" degrees");
                String desc = main.substring(d + 1).trim().toLowerCase(Locale.UK);
                if (!desc.isEmpty()) sb.append(", ").append(desc);
                sb.append(". ");
            }
        }
        sb.append("Have a good day.");
        return sb.toString();
    }

    /** Metni Türkçe okur; bitince then (ana iş parçacığında). */
    static void speak(Context c, String text, Runnable then) {
        final Handler ui = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};
        final Runnable finish = () -> {
            if (done[0]) return;
            done[0] = true;
            then.run();
        };
        ui.postDelayed(finish, 45_000);
        ui.post(() -> {
            if (tts != null) { try { tts.shutdown(); } catch (Exception ignored) { } }
            tts = new TextToSpeech(c.getApplicationContext(), status -> {
                if (status != TextToSpeech.SUCCESS) { ui.post(finish); return; }
                int r = tts.setLanguage(L.locale());
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    android.util.Log.w("SedirHome", "Türkçe ses yok");
                    ui.post(finish);
                    return;
                }
                tts.setSpeechRate(.95f);
                tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { }
                    @Override public void onDone(String id) { ui.postDelayed(finish, 600); }
                    @Override public void onError(String id) { ui.post(finish); }
                });
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), "brifing");
            }, "com.google.android.tts");
        });
    }
}
