package app.sedir.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * Every Sedir Launcher setting, on the TV with the remote: the Settings schema (look, sections, screen,
 * smart bulb), alarms, music lists and the link with Zapla. No phone app or web page needed.
 *
 * Remote: Up/Down move, OK changes (toggle / list / text), Left/Right step numbers, Menu or hold OK deletes.
 */
public class SettingsActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Ui.sans500 == null) {
            int w = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
            Ui.init(this, w);
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xF20A090D);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, Ui.px(90), 0, Ui.px(120));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new FrameLayout.LayoutParams(Ui.px(1240), -1, Gravity.CENTER_HORIZONTAL));
        setContentView(root);
        build(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        View f = getCurrentFocus();
        build(f == null ? null : (String) f.getTag());
    }

    // ------------------------------------------------------------------ screen
    private void build(String focusTag) {
        list.removeAllViews();
        TextView title = Ui.text(this, Ui.head != null ? Ui.head : Ui.sans700, 64, Ui.INK);
        title.setText(L.t("Ayarlar", "Settings"));
        list.addView(title);
        TextView sub = Ui.text(this, Ui.sans500, 20, Ui.INK_DIM);
        sub.setText(L.t("OK: değiştir   ·   Sol / Sağ: sayıyı ayarla   ·   Menü ya da OK'a basılı tut: sil   ·   Geri: kapat",
                "OK: change   ·   Left / Right: adjust numbers   ·   Menu or hold OK: delete   ·   Back: close"));
        sub.setPadding(0, Ui.px(12), 0, Ui.px(10));
        list.addView(sub);

        try {
            JSONArray groups = Settings.schema(this, L.tr() ? "tr" : "en").getJSONArray("groups");
            for (int g = 0; g < groups.length(); g++) {
                JSONObject grp = groups.getJSONObject(g);
                heading(grp.optString("title"));
                JSONArray items = grp.getJSONArray("items");
                for (int i = 0; i < items.length(); i++) list.addView(item(items.getJSONObject(i)));
            }
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "settings schema", e);
        }
        alarms();
        musicLists();
        zapla();
        about();

        View f = focusTag == null ? null : list.findViewWithTag(focusTag);
        if (f == null) for (int i = 0; i < list.getChildCount() && f == null; i++) if (list.getChildAt(i).isFocusable()) f = list.getChildAt(i);
        if (f != null) f.requestFocus();
    }

    private void heading(String text) {
        TextView h = Ui.text(this, Ui.sans700, 18, Ui.ACCENT);
        h.setText(text.toUpperCase(L.locale()));
        h.setLetterSpacing(.14f);
        h.setPadding(Ui.px(4), Ui.px(48), 0, Ui.px(12));
        list.addView(h);
    }

    /** A focusable row: label and hint on the left, value on the right. */
    private LinearLayout row(String tag, String label, String hint, String value) {
        LinearLayout r = new LinearLayout(this);
        r.setTag(tag);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setPadding(Ui.px(30), Ui.px(20), Ui.px(30), Ui.px(20));
        GradientDrawable bg = Ui.rounded(18, 0x0FFFFFFF, 0);
        r.setBackground(bg);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView l = Ui.text(this, Ui.sans600, 26, Ui.INK);
        l.setText(label);
        words.addView(l);
        TextView h = Ui.text(this, Ui.sans500, 18, Ui.INK_DIM);
        if (hint != null && !hint.isEmpty()) {
            h.setText(hint);
            h.setPadding(0, Ui.px(6), 0, 0);
            h.setMaxLines(2);
            h.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(h);
        }
        r.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Ui.text(this, Ui.sans700, 24, Ui.INK);
        v.setText(value == null ? "" : value);
        v.setPadding(Ui.px(24), 0, 0, 0);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setMaxWidth(Ui.px(460));
        r.addView(v);
        r.setOnFocusChangeListener((x, has) -> {
            bg.setColor(has ? Ui.FOCUS : 0x0FFFFFFF);
            l.setTextColor(has ? Ui.DARK : Ui.INK);
            h.setTextColor(has ? 0x9914121A : Ui.INK_DIM);
            v.setTextColor(has ? Ui.DARK : Ui.INK);
            if (has) scrollTo(x);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.px(8);
        r.setLayoutParams(lp);
        return r;
    }

    private void scrollTo(View v) {
        int y = v.getTop() - scroll.getHeight() / 3;
        scroll.smoothScrollTo(0, Math.max(0, y));
    }

    private static TextView valueOf(LinearLayout row) { return (TextView) row.getChildAt(row.getChildCount() - 1); }

    // ------------------------------------------------------------------ schema items
    private View item(JSONObject it) {
        String key = it.optString("key"), type = it.optString("type"), label = it.optString("label"), hint = it.optString("hint");
        switch (type) {
            case "bool": {
                final boolean[] on = {it.optBoolean("value")};
                LinearLayout r = row(key, label, hint, onOff(on[0]));
                r.setOnClickListener(v -> {
                    if (Settings.set(this, key, !on[0])) { on[0] = !on[0]; valueOf(r).setText(onOff(on[0])); }
                });
                return r;
            }
            case "int": {
                int min = it.optInt("min"), max = it.optInt("max"), step = Math.max(1, it.optInt("step", 1));
                String unit = it.optString("unit");
                final int[] val = {it.optInt("value")};
                LinearLayout r = row(key, label, hint, fmt(val[0], unit));
                Runnable commit = () -> { Settings.set(this, key, val[0]); valueOf(r).setText(fmt(val[0], unit)); };
                r.setOnKeyListener((v, code, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT) { val[0] = Math.max(min, val[0] - step); commit.run(); return true; }
                    if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { val[0] = Math.min(max, val[0] + step); commit.run(); return true; }
                    return false;
                });
                r.setOnClickListener(v -> { val[0] = val[0] + step > max ? min : val[0] + step; commit.run(); });
                valueOf(r).setText("‹  " + fmt(val[0], unit) + "  ›");
                r.setOnFocusChangeListener(chain(r.getOnFocusChangeListener(), has -> valueOf(r).setText(has ? "‹  " + fmt(val[0], unit) + "  ›" : fmt(val[0], unit))));
                return r;
            }
            case "choice": {
                JSONArray opts = it.optJSONArray("options");
                String cur = String.valueOf(it.opt("value"));
                String[] names = new String[opts == null ? 0 : opts.length()];
                int sel = -1;
                for (int i = 0; i < names.length; i++) {
                    JSONObject o = opts.optJSONObject(i);
                    names[i] = o.optString("label");
                    if (String.valueOf(o.opt("value")).equals(cur)) sel = i;
                }
                LinearLayout r = row(key, label, hint, sel >= 0 ? names[sel] : "");
                final int fsel = sel;
                r.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(label)
                        .setSingleChoiceItems(names, fsel, (d, w) -> {
                            d.dismiss();
                            if (Settings.set(this, key, opts.optJSONObject(w).opt("value"))) valueOf(r).setText(names[w]);
                            if ("theme".equals(key)) main.postDelayed(() -> build(key), 300);   // the wallpaper list follows the theme
                        }).show());
                return r;
            }
            default: {
                boolean secret = it.optBoolean("secret");
                String value = it.optString("value");
                LinearLayout r = row(key, label, hint, secret ? (value.isEmpty() ? L.t("Boş", "Empty") : "••••••") : (value.isEmpty() ? L.t("Boş", "Empty") : value));
                r.setOnClickListener(v -> ask(label, hint, secret ? "" : value, secret, s -> {
                    if (!Settings.set(this, key, s)) { toast(L.t("Bu değer kabul edilmedi", "This value was not accepted")); return; }
                    valueOf(r).setText(s.isEmpty() ? L.t("Boş", "Empty") : secret ? "••••••" : s);
                }));
                return r;
            }
        }
    }

    private interface Has { void on(boolean has); }

    private static View.OnFocusChangeListener chain(View.OnFocusChangeListener a, Has b) {
        return (v, has) -> { if (a != null) a.onFocusChange(v, has); b.on(has); };
    }

    private static String onOff(boolean on) { return on ? L.t("Açık", "On") : L.t("Kapalı", "Off"); }

    private static String fmt(int v, String unit) { return "%".equals(unit) ? "%" + v : v + (unit.isEmpty() ? "" : " " + unit); }

    // ------------------------------------------------------------------ alarms
    private void alarms() {
        heading(L.t("Alarmlar", "Alarms"));
        for (Alarms.Alarm a : Alarms.all(this)) {
            LinearLayout r = row("alarm:" + a.id, a.time() + "   " + a.daysText(), a.title + "  ·  %" + a.volume, onOff(a.enabled));
            r.setOnClickListener(v -> { Alarms.toggle(this, a.id, !a.enabled); build("alarm:" + a.id); });
            r.setOnLongClickListener(v -> {
                confirm(L.t("Bu alarm silinsin mi?", "Delete this alarm?"), () -> { Alarms.remove(this, a.id); build(null); });
                return true;
            });
            list.addView(r);
        }
        LinearLayout add = row("alarm:new", L.t("+  Yeni alarm", "+  New alarm"),
                L.t("Saatinde TV açılır ve YouTube'daki şarkı ya da canlı yayın başlar", "At the set time the TV turns on and plays a YouTube song or live stream"), "");
        add.setOnClickListener(v -> newAlarm());
        list.addView(add);
    }

    private void newAlarm() {
        Alarms.Alarm x = new Alarms.Alarm();
        x.hour = 7;
        x.minute = 30;
        x.volume = 40;
        new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, (tp, h, m) -> {
            x.hour = h;
            x.minute = m;
            String[] days = {L.t("Pazartesi", "Monday"), L.t("Salı", "Tuesday"), L.t("Çarşamba", "Wednesday"), L.t("Perşembe", "Thursday"),
                    L.t("Cuma", "Friday"), L.t("Cumartesi", "Saturday"), L.t("Pazar", "Sunday")};
            boolean[] picked = new boolean[7];
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Hangi günler? (hiçbiri: bir kez)", "Which days? (none: once)"))
                    .setMultiChoiceItems(days, picked, (d, w, on) -> picked[w] = on)
                    .setPositiveButton(L.t("Devam", "Next"), (d, w) -> {
                        for (int i = 0; i < 7; i++) if (picked[i]) x.days |= 1 << i;
                        ask(L.t("YouTube bağlantısı", "YouTube link"), L.t("Şarkı ya da canlı yayın adresi", "Address of a song or live stream"), "https://youtu.be/", false, url -> {
                            x.url = url.trim();
                            if (!x.url.startsWith("http") || x.url.equals("https://youtu.be/")) { toast(L.t("Bağlantı geçersiz", "Invalid link")); return; }
                            new Thread(() -> {
                                String t = Alarms.titleOf(x.url);
                                x.title = t == null || t.isEmpty() ? "YouTube" : t;
                                Alarms.add(this, x);
                                main.post(() -> { toast(L.t("Alarm kuruldu", "Alarm set")); build("alarm:new"); });
                            }, "alarm-add").start();
                        });
                    })
                    .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show();
        }, x.hour, x.minute, true).show();
    }

    // ------------------------------------------------------------------ music lists
    private void musicLists() {
        heading(L.t("Müzik listeleri", "Music lists"));
        List<MusicLists.Item> l = MusicLists.all(this);
        for (int i = 0; i < l.size(); i++) {
            final int k = i;
            MusicLists.Item it = l.get(i);
            LinearLayout r = row("list:" + it.url, it.title, it.count >= 0 ? L.t(it.count + " şarkı", it.count + " songs") : "", "");
            r.setOnClickListener(v -> toast(L.t("Silmek için OK'a basılı tutun", "Hold OK to delete")));
            r.setOnLongClickListener(v -> {
                confirm(L.t("\"" + it.title + "\" listeden çıkarılsın mı?", "Remove \"" + it.title + "\"?"), () -> { MusicLists.removeByUrl(this, it.url); build(null); });
                return true;
            });
            list.addView(r);
        }
        LinearLayout add = row("list:new", L.t("+  Liste ekle", "+  Add a list"),
                L.t("YouTube / YouTube Music çalma listesi ya da kanal bağlantısı", "A YouTube / YouTube Music playlist or channel link"), "");
        add.setOnClickListener(v -> ask(L.t("Liste bağlantısı", "List link"), null, "https://", false, url -> {
            toast(L.t("Liste okunuyor…", "Reading the list…"));
            new Thread(() -> {
                int n = MusicLists.add(this, url);
                main.post(() -> {
                    toast(n < 0 ? L.t("Bu bağlantı okunamadı", "Couldn't read this link") : n == 0 ? L.t("Yeni liste yok", "No new lists") : L.t(n + " liste eklendi", n + " lists added"));
                    build("list:new");
                });
            }, "music-list-add").start();
        }));
        list.addView(add);
    }

    // ------------------------------------------------------------------ Zapla
    private void zapla() {
        heading("Zapla");
        boolean has = CastLink.installed(this);
        LinearLayout r = row("zapla", has ? L.t("Zapla kataloğu", "Zapla catalog") : L.t("Zapla yüklü değil", "Zapla is not installed"),
                has ? L.t("Telefondan gönderdiğiniz diziler, filmler ve videolar", "Series, films and videos you sent from your phone")
                        : L.t("Telefondan TV'ye video göndermek ve katalog için ücretsiz Zapla: github.com/egemenbaki1/zapla",
                        "Free Zapla sends videos from your phone and keeps a catalog: github.com/egemenbaki1/zapla"),
                has ? "›" : "");
        r.setOnClickListener(v -> { if (has) CastLink.openCatalog(this, null); });
        list.addView(r);
    }

    private void about() {
        heading(L.t("Hakkında", "About"));
        String ver = "";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        LinearLayout r = row("about", "Sedir Launcher " + ver, L.t("Ücretsiz ve açık kaynak (GPL-3.0) · github.com/egemenbaki1/sedir",
                "Free and open source (GPL-3.0) · github.com/egemenbaki1/sedir"), "");
        list.addView(r);
        LinearLayout sys = row("system", L.t("Android TV ayarları", "Android TV settings"), L.t("Ağ, ses, ekran, uygulamalar", "Network, sound, display, apps"), "›");
        sys.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
        });
        list.addView(sys);
    }

    // ------------------------------------------------------------------ dialogs
    private interface Got { void text(String s); }

    private void ask(String title, String hint, String value, boolean secret, Got got) {
        EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (value != null) { in.setText(value); in.setSelection(value.length()); }
        FrameLayout box = new FrameLayout(this);
        box.setPadding(Ui.px(40), Ui.px(10), Ui.px(40), 0);
        box.addView(in);
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title).setView(box)
                .setPositiveButton(L.t("Kaydet", "Save"), (d, w) -> got.text(in.getText().toString().trim()))
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null);
        if (hint != null && !hint.isEmpty()) b.setMessage(hint);
        b.show();
    }

    private void confirm(String q, Runnable yes) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setMessage(q)
                .setPositiveButton(L.t("Sil", "Delete"), (d, w) -> yes.run())
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU) {
            View f = getCurrentFocus();
            if (f != null && f.isLongClickable()) return f.performLongClick();
        }
        return super.onKeyDown(code, e);
    }
}
