package app.sedir.home;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * "Kumanda tuşlarını tanı": every key pressed is named and explained, aloud and in very large type, and does nothing
 * else. For someone who cannot see the remote, or is new to it, to learn it without fear of opening something. Like
 * TalkBack's keyboard explorer, but about what each key does in Sedir. Back twice in a row leaves.
 */
public class KeyTutor extends Activity {
    private TextView keyName, keyWhat;
    private long lastBack, backKeyAt;
    private boolean okHeld;   // this OK press was already taken as Back (one-key scanning)
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    /** One-key scanning: OK held a full second is Back, by the clock, as everywhere else in Sedir (Access). */
    private final Runnable okHeldLong = () -> { okHeld = true; back(); };
    private FrameLayout root;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Back.claim(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Ui.sans500 == null) Ui.init(this, Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels));
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.px(120), 0, Ui.px(120), 0);
        TextView title = Ui.text(this, Ui.sans600, 30, 0xCCFFFFFF);
        title.setText(L.t("Kumanda tuşlarını tanı", "Learn the remote's keys"));
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        keyName = Ui.text(this, Ui.sans800 != null ? Ui.sans800 : Ui.sans700, 96, 0xFFFFE14D);
        keyName.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.topMargin = Ui.px(48);
        col.addView(keyName, nl);
        keyWhat = Ui.text(this, Ui.sans600, 38, Color.WHITE);
        keyWhat.setGravity(Gravity.CENTER);
        keyWhat.setLineSpacing(Ui.px(6), 1f);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
        wl.topMargin = Ui.px(28);
        col.addView(keyWhat, wl);
        root.addView(col, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        setContentView(root);
        ColorAid.cover(getWindow().getDecorView());
        root.requestFocus();
        show(L.t("Bir tuşa basın", "Press a key"), L.t("Her tuşun adını ve ne yaptığını söylerim; tuş başka bir şey yapmaz.\nÇıkmak için Geri'ye iki kez basın.",
                "I say each key's name and what it does; the key does nothing else.\nPress Back twice to leave.")
                + (Access.on(this, Access.SCAN) ? L.t(" Tarama açık: OK'a iki kez uzun basmak da çıkar.", " Scanning is on: a long OK twice also leaves.") : ""));
    }

    private void show(String name, String what) {
        keyName.setText(name);
        keyWhat.setText(what);
        String said = name + ". " + what.replace("\n", " ");
        android.util.Log.i(Access.TAG, "key tutor: " + said);
        // TalkBack: name and explanation together, on every press (a live region would drop a repeat of the same text)
        if (Access.talkBack(this)) root.announceForAccessibility(said);
        else Access.speak(this, said, true);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        // the sound keys keep working (and are named): a blind user must never lose the volume
        boolean volume = code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE;
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
        if (ok && Access.on(this, Access.SCAN)) {   // so a one-switch user can leave
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) { okHeld = false; h.removeCallbacks(okHeldLong); h.postDelayed(okHeldLong, LONG_OK_MS); }
            if (e.getAction() == KeyEvent.ACTION_UP) { h.removeCallbacks(okHeldLong); if (okHeld) { okHeld = false; return true; } }
        }
        if (e.getAction() == KeyEvent.ACTION_UP && (e.getRepeatCount() == 0 || ok)) {
            if (code == KeyEvent.KEYCODE_BACK) back();
            else {
                lastBack = 0;   // "Back twice in a row": another key in between starts again
                String app = KeyShortcuts.app(this, code);
                String[] d = describe(code, app == null ? null : label(app));
                show(d[0], d[1]);
            }
        }
        if (volume) return super.dispatchKeyEvent(e);
        return true;
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { back(); }   // Android 13+ sends Back here too, before or after the key

    private void back() {
        long now = SystemClock.uptimeMillis();
        if (now - backKeyAt < 250) return;   // the same press seen twice (as a key and as the system's Back)
        backKeyAt = now;
        if (now - lastBack < 3000) {
            if (!Access.talkBack(this)) Access.speak(this, L.t("Tuş tanıma kapandı", "Key learning closed"), true);
            finish();
            return;
        }
        lastBack = now;
        String[] d = describe(KeyEvent.KEYCODE_BACK, null);
        show(d[0], d[1] + L.t("\nÇıkmak için Geri'ye yeniden basın.", "\nPress Back again to leave."));
    }

    private String label(String pkg) {
        try { return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Exception e) { return pkg; }
    }

    static final long LONG_OK_MS = 1000;

    @Override protected void onDestroy() { h.removeCallbacks(okHeldLong); super.onDestroy(); }

    /** A key's name and what it does in Sedir. {@code app}: the app given to a shortcut key, or null. */
    static String[] describe(int code, String app) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return new String[]{L.t("Yukarı", "Up"), L.t("Odak bir üstteki öğeye ya da satıra gider.", "The focus moves to the item or row above.")};
            case KeyEvent.KEYCODE_DPAD_DOWN: return new String[]{L.t("Aşağı", "Down"), L.t("Odak bir alttaki öğeye ya da satıra gider.", "The focus moves to the item or row below.")};
            case KeyEvent.KEYCODE_DPAD_LEFT: return new String[]{L.t("Sol", "Left"), L.t("Odak soldaki öğeye gider.", "The focus moves to the item on the left.")};
            case KeyEvent.KEYCODE_DPAD_RIGHT: return new String[]{L.t("Sağ", "Right"), L.t("Odak sağdaki öğeye gider.", "The focus moves to the item on the right.")};
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return new String[]{L.t("Tamam", "OK"), L.t("Seçili öğeyi açar. Uzun basmak öğenin seçeneklerini açar.", "Opens the selected item. A long press opens its options.")};
            case KeyEvent.KEYCODE_BACK: return new String[]{L.t("Geri", "Back"), L.t("Bir önceki ekrana döner. Sesli rehber açıksa ana ekranda saati, tarihi ve havayı söyler. 3 saniye basılı tutmak sesli rehberi açar ya da kapatır.",
                    "Goes back one screen. With the spoken guide on, on the home screen it says the time, date and weather. Holding it 3 seconds turns the spoken guide on or off.")};
            case KeyEvent.KEYCODE_MENU: return new String[]{L.t("Menü", "Menu"), L.t("Ana ekranda Sedir'in ayarlarını açar; YouTube penceresindeyken onun seçeneklerini açar.", "On the home screen it opens Sedir's settings; in the YouTube window it opens its options.")};
            case KeyEvent.KEYCODE_INFO: case KeyEvent.KEYCODE_GUIDE: case KeyEvent.KEYCODE_CAPTIONS:
                return new String[]{L.t("Bilgi", "Info"), L.t("Nerede olduğunuzu, saati, tarihi, havayı ve seçili öğeyi söyler.", "Says where you are, the time, date, weather and the selected item.")};
            case KeyEvent.KEYCODE_SEARCH:
                return new String[]{L.t("Arama", "Search"), L.t("Sedir'in aramasını açar: uygulama, video ya da şarkı.", "Opens Sedir's search: apps, videos or songs.")};
            case KeyEvent.KEYCODE_VOICE_ASSIST: case KeyEvent.KEYCODE_ASSIST:
                return new String[]{L.t("Sesli asistan", "Voice assistant"), L.t("TV'nin sesli asistanını açar.", "Opens the TV's voice assistant.")};
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE:
                return new String[]{L.t("Oynat / duraklat", "Play / pause"), L.t("Çalan müziği ya da videoyu durdurur veya sürdürür.", "Pauses or resumes the music or video that is playing.")};
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                return new String[]{L.t("İleri", "Forward"), L.t("Sonraki şarkıya ya da videoya geçer.", "Goes to the next song or video.")};
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_MEDIA_REWIND:
                return new String[]{L.t("Geri sar", "Rewind"), L.t("Önceki şarkıya ya da videoya döner.", "Goes back to the previous song or video.")};
            case KeyEvent.KEYCODE_VOLUME_UP: return new String[]{L.t("Ses aç", "Volume up"), L.t("Sesi yükseltir.", "Turns the sound up.")};
            case KeyEvent.KEYCODE_VOLUME_DOWN: return new String[]{L.t("Ses kıs", "Volume down"), L.t("Sesi alçaltır.", "Turns the sound down.")};
            case KeyEvent.KEYCODE_VOLUME_MUTE: return new String[]{L.t("Sessiz", "Mute"), L.t("Sesi kapatır ya da geri açar.", "Turns the sound off or back on.")};
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: return new String[]{L.t("Kanal yukarı", "Channel up"), L.t("Sedir'de bir işi yok; açık uygulamaya gider.", "It does nothing in Sedir; it goes to the open app.")};
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: return new String[]{L.t("Kanal aşağı", "Channel down"), L.t("Sedir'de bir işi yok; açık uygulamaya gider.", "It does nothing in Sedir; it goes to the open app.")};
            case KeyEvent.KEYCODE_TV_INPUT: return new String[]{L.t("Giriş", "Input"), L.t("TV'nin girişlerini (HDMI) seçer.", "Chooses the TV's inputs (HDMI).")};
            case KeyEvent.KEYCODE_SETTINGS: return new String[]{L.t("Ayarlar", "Settings"), L.t("TV'nin kendi ayarlarını açar.", "Opens the TV's own settings.")};
            default:
                if (KeyShortcuts.pref(code) != null) {
                    String name = KeyShortcuts.name(code);
                    return new String[]{name, app != null ? L.t("Ana ekranda " + app + " uygulamasını açar.", "Opens " + app + " from the home screen.")
                            : L.t("Boş. Ayarlar › Tuş kısayolları'ndan bir uygulama verebilirsiniz.", "Free. You can give it an app in Settings › Key shortcuts.")};
                }
                if (code == KeyEvent.KEYCODE_0) return new String[]{L.t("Tuş 0", "Key 0"), L.t("Sedir'de bir işi yok.", "It does nothing in Sedir.")};
                String raw = KeyEvent.keyCodeToString(code);
                return new String[]{raw == null ? String.valueOf(code) : raw.replace("KEYCODE_", "").replace('_', ' '),
                        L.t("Sedir'de bir işi yok; açık uygulamaya gider.", "It does nothing in Sedir; it goes to the open app.")};
        }
    }
}
