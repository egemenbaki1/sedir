package app.sedir.home;

import android.app.SearchManager;
import android.content.Intent;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Search from the home screen (Ara): type or say a name; the apps that fit open with OK, and the same words can be
 * searched in YouTube or played on the home screen's music player. Opened from the control centre or the remote's
 * search key.
 */
final class SearchPanel {
    static final int REQ_VOICE = 9311;
    private static final String YOUTUBE = "com.google.android.youtube.tv";
    private final MainActivity home;

    SearchPanel(MainActivity home) { this.home = home; }

    LinearLayout panel;
    private EditText field;
    private ScanKeys keys;   // Sedir's keyboard, while one-key scanning is on
    private LinearLayout results, actions;
    private TextView hint;
    private List<AppItem> apps = new ArrayList<>();

    /** What the line under the field says while nothing is typed. */
    private String emptyHint() {
        return keys != null ? L.t("Satırı OK ile aç, harfi OK ile yaz.", "OK opens a row, OK types a letter.") : L.t("Yaz ya da sesle söyle; OK ile aç.", "Type or speak; OK opens.");
    }

    void open() {
        if (panel != null) return;
        lastAnswer = null;
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(home, Ui.head, 24, Ui.INK);
        t.setText(L.t("Ara", "Search"));
        panel.addView(t);

        LinearLayout top = new LinearLayout(home);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setClipChildren(false);
        top.setClipToPadding(false);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = Ui.px(18);
        panel.addView(top, tl);
        field = new EditText(home);
        field.setSingleLine(true);
        field.setHint(L.t("Uygulama, video ya da şarkı", "App, video or song"));
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(24));
        field.setTextColor(Ui.INK);
        field.setHintTextColor(Ui.INK_DIM);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        final android.graphics.drawable.GradientDrawable fbg = Ui.rounded(14, Ui.CHIP, Ui.LINE);
        field.setBackground(fbg);
        field.setPadding(Ui.px(22), 0, Ui.px(22), 0);
        field.setOnFocusChangeListener((v, has) -> fbg.setStroke(Ui.px(has ? 3 : 1), has ? Ui.FOCUS : Ui.LINE));
        top.addView(field, new LinearLayout.LayoutParams(0, Ui.px(62), 1));
        if (voiceAvailable()) {
            View mic = chip(L.t("Sesle ara", "Speak"), this::listen);
            ((LinearLayout.LayoutParams) mic.getLayoutParams()).leftMargin = Ui.px(14);
            top.addView(mic);
        }

        final boolean scanning = Access.on(home, Access.SCAN);
        if (scanning) {   // one-key scanning cannot reach the system keyboard's window: Sedir's own keyboard instead
            field.setShowSoftInputOnFocus(false);
            field.setFocusable(false);
            keys = new ScanKeys(home, field, () -> field.onEditorAction(EditorInfo.IME_ACTION_SEARCH));
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, -2);
            kl.topMargin = Ui.px(10);
            panel.addView(keys, kl);
        }
        hint = Ui.text(home, Ui.sans500, 17, Ui.INK_DIM);
        hint.setText(emptyHint());
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = Ui.px(14);
        panel.addView(hint, hl);
        results = new LinearLayout(home);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setClipChildren(false);
        results.setClipToPadding(false);
        panel.addView(results, new LinearLayout.LayoutParams(-1, -2));
        actions = new LinearLayout(home);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
        al.topMargin = Ui.px(18);
        panel.addView(actions, al);

        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { show(s.toString()); }
        });
        field.setOnEditorActionListener((v, id, e) -> {
            View first = results.getChildCount() > 0 ? results.getChildAt(0) : actions.getChildCount() > 0 ? actions.getChildAt(0) : null;
            if (first != null) first.requestFocus();
            return first != null;
        });
        field.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP) { close(); return true; }
            return code == KeyEvent.KEYCODE_BACK;
        });
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(Ui.px(1120), -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        pl.topMargin = Ui.px(48);   // the on-screen keyboard takes the lower half: the results stay above it
        home.presentPanel(panel, pl, null);
        if (keys != null) keys.toTop(); else field.requestFocus();
        home.runBg(() -> {
            List<AppItem> l = home.scanApps();
            home.ui.post(() -> { if (panel == null) return; apps = l; show(field.getText().toString()); });
        });
    }

    private boolean voiceAvailable() {
        return !home.getPackageManager().queryIntentActivities(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isEmpty();
    }

    private void listen() {
        try {
            home.startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, L.t("Ne arıyorsun?", "What are you looking for?")), REQ_VOICE);
        } catch (Exception e) { Access.toast(home, L.t("Sesli arama açılamadı", "Voice search is unavailable"), Toast.LENGTH_SHORT); }
    }

    /** Debug: put words in the field as if typed. */
    void typed(String q) { if (field != null) { field.setText(q); field.setSelection(field.length()); } }

    /** What the voice search heard. */
    void heard(Intent data) {
        if (panel == null || data == null) return;
        java.util.ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (words == null || words.isEmpty()) return;
        if (command(words.get(0))) return;
        field.setText(words.get(0));
        field.setSelection(field.length());
        View first = results.getChildCount() > 0 ? results.getChildAt(0) : actions.getChildCount() > 0 ? actions.getChildAt(0) : null;
        if (first != null) first.requestFocus();
    }

    /**
     * A spoken command instead of a search: the time, the weather, where am I, the guide on/off, or "… aç" for a
     * Sedir feature or an app. Every answer is both said and shown, for those who can't see and those who can't hear.
     */
    boolean command(String said) {
        if (VoiceReminder.asks(said)) { remind(said); return true; }
        VoiceCommand c = VoiceCommand.parse(said);
        android.util.Log.i("SedirHome", "voice: \"" + said + "\" -> " + c.kind + (c.arg.isEmpty() ? "" : " " + c.arg));
        switch (c.kind) {
            case VoiceCommand.TIME: {
                java.util.Calendar k = java.util.Calendar.getInstance();
                answer(String.format(L.locale(), L.t("Saat %02d:%02d", "It is %02d:%02d"), k.get(java.util.Calendar.HOUR_OF_DAY), k.get(java.util.Calendar.MINUTE))
                        + ", " + DayPart.local(DayPart.of(k.get(java.util.Calendar.HOUR_OF_DAY))));
                return true;
            }
            case VoiceCommand.WEATHER:
                answer(Access.weather.trim().isEmpty() || Access.weather.contains("--") ? L.t("Hava bilgisi şu an yok", "No weather right now")
                        : L.t("Hava: ", "Weather: ") + Access.weather.replace("°", L.t(" derece", " degrees")).replace("·", ","));
                return true;
            case VoiceCommand.WHERE:
                answer(Access.whereAmI(home, Access.weather));
                return true;
            case VoiceCommand.GUIDE_ON:
            case VoiceCommand.GUIDE_OFF: {
                boolean on = c.kind == VoiceCommand.GUIDE_ON;
                home.prefs.edit().putBoolean(Access.SPEAK, on).apply();
                answer(on ? L.t("Sesli rehber açık", "Spoken guide on") : L.t("Sesli rehber kapalı", "Spoken guide off"));
                return true;
            }
            case VoiceCommand.GUIDE_STATE:
                answer(Access.on(home, Access.SPEAK) ? L.t("Sesli rehber açık", "The spoken guide is on") : L.t("Sesli rehber kapalı", "The spoken guide is off"));
                return true;
            case VoiceCommand.OPEN: {
                List<Features.F> fs = new ArrayList<>();
                List<String> names = new ArrayList<>();
                for (Features.F x : home.features()) if (x.available.getAsBoolean()) { fs.add(x); names.add(x.tr); names.add(x.en); }
                List<Integer> hit = SearchMatch.rank(names, c.arg, 1);
                if (!hit.isEmpty() && SearchMatch.score(names.get(hit.get(0)), c.arg) >= 2) {
                    Features.F x = fs.get(hit.get(0) / 2);
                    close();
                    Access.speak(home, L.t(x.tr + " açılıyor", "Opening " + x.en), true);
                    x.open.run();
                    return true;
                }
                List<String> labels = new ArrayList<>();
                for (AppItem a : apps) labels.add(a.label);
                int pick = VoiceCommand.pickApp(labels, c.arg);
                if (pick >= 0) {   // one clear match opens; several or a loose one are shown as results to choose from
                    AppItem a = apps.get(pick);
                    close();
                    Access.speak(home, L.t(a.label + " açılıyor", "Opening " + a.label), true);
                    home.launchPkg(a.pkg, a.label);
                    return true;
                }
                return false;   // nothing by that name: an ordinary search for it
            }
            default:
                return false;
        }
    }

    /**
     * "Saat 9'da ilacımı hatırlat": a talking reminder from one sentence. It is said back in full, so a misheard time
     * is heard at once; changing or removing it is in Ayarlar › Konuşan hatırlatıcılar.
     */
    private void remind(String said) {
        java.util.Calendar k = java.util.Calendar.getInstance();
        VoiceReminder v = VoiceReminder.parse(said, k.get(java.util.Calendar.HOUR_OF_DAY), k.get(java.util.Calendar.MINUTE));
        android.util.Log.i("SedirHome", "voice reminder: \"" + said + "\" -> " + (v.problem != VoiceReminder.OK ? "problem " + v.problem : v.hour + ":" + v.minute + " " + v.days + " " + v.text));
        if (v.problem == VoiceReminder.OTHER_DAY) {
            answer(L.t("Başka bir gün için sesle kuramıyorum; bugün, her gün, hafta içi ya da hafta sonu diyebilirsiniz. Başka günler için Ayarlar, Konuşan hatırlatıcılar.",
                    "I can't set another day by voice; say today, every day, weekdays or weekends. For other days: Settings, Talking reminders."));
            return;
        }
        if (v.problem == VoiceReminder.UNSURE) {
            answer(L.t("Saati ya da günü kesin anlayamadım, kurmadım. Kısaca, yalnız saat ve ne yapılacağını söyleyin, örneğin: öğlen 2'de ilacımı hatırlat, ya da: saat 9 15'te hatırlat.",
                    "I couldn't be sure of the time, so nothing was set. Say one time, for example: remind me at 2 pm to take my medicine."));
            return;
        }
        if (v.problem != VoiceReminder.OK) {
            answer(L.t("Saati de söyleyin, örneğin: saat 9'da ilacımı hatırlat, ya da: 10 dakika sonra hatırlat.",
                    "Say the time too, for example: remind me at 9 to take my medicine, or: remind me in 10 minutes."));
            return;
        }
        for (Reminders.Item x : Reminders.all(home)) {   // said twice: one reminder, not two medicines at the same minute
            if (x.hour == v.hour && x.minute == v.minute && x.days == v.days && x.text.equals(v.text)) {
                if (!x.on) Reminders.toggle(home, x.id, true);
                answer(L.t("Bu hatırlatıcı zaten var: ", "This reminder is already set: ") + (x.days == 0 ? "" : x.daysText().toLowerCase(L.locale()) + " ")
                        + L.t("saat ", "at ") + x.time() + ", " + x.text);
                return;
            }
        }
        Reminders.Item it = new Reminders.Item();
        it.hour = v.hour; it.minute = v.minute; it.days = v.days; it.text = v.text;
        Reminders.add(home, it);
        String when = (v.days == 0 ? (v.hour * 60 + v.minute > k.get(java.util.Calendar.HOUR_OF_DAY) * 60 + k.get(java.util.Calendar.MINUTE) ? L.t("bugün", "today") : L.t("yarın", "tomorrow")) : it.daysText().toLowerCase(L.locale())) + L.t(" saat ", " at ") + it.time();
        answer(L.t("Hatırlatıcı kuruldu: ", "Reminder set: ") + when + ", " + v.text
                + (Reminders.exactAllowed(home) ? "" : L.t(". Tam saatinde çalması için Ayarlar, Konuşan hatırlatıcılar bölümünden izin verin.", ". For it to ring on time, allow it in Settings, Talking reminders.")));
    }

    private String lastAnswer;

    private void answer(String text) {
        lastAnswer = text;
        Access.speak(home, text, true);
        if (hint != null) {   // the same words on the screen, large: an answer is read, not glanced at
            hint.setText(text);
            hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(34));
            hint.setTextColor(Ui.INK);
        }
    }

    private void show(String q) {
        if (panel == null) return;
        results.removeAllViews();
        actions.removeAllViews();
        String query = q.trim();
        if (query.isEmpty()) {   // a spoken answer stays on screen until something is typed
            hint.setText(lastAnswer != null ? lastAnswer : emptyHint());
            return;
        }
        if (lastAnswer != null) {
            lastAnswer = null;
            hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(17));
            hint.setTextColor(Ui.INK_DIM);
        }
        List<String> names = new ArrayList<>();
        for (AppItem a : apps) names.add(a.label);
        List<Integer> hit = SearchMatch.rank(names, query, 5);
        for (int i : hit) results.addView(appRow(apps.get(i)));
        hint.setText(hit.isEmpty() ? L.t("Bu adda uygulama yok.", "No app by that name.") : L.t("Uygulamalar", "Apps"));
        if (installed(YOUTUBE)) actions.addView(chip(L.t("YouTube'da ara", "Search YouTube"), () -> youtube(query)));
        boolean window = home.tubeShown() && HomeTube.windowOn(home);
        actions.addView(chip(window ? L.t("Ana ekranda çal", "Play on the home screen") : L.t("Müzik çalarda çal", "Play on the music player"), () -> music(query)));
    }

    private View appRow(AppItem a) {
        LinearLayout r = new LinearLayout(home);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setContentDescription(a.label);
        final android.graphics.drawable.GradientDrawable bg = Ui.rounded(14, 0x00000000, 0x00000000);
        r.setBackground(bg);
        r.setPadding(Ui.px(14), 0, Ui.px(14), 0);
        ImageView iv = new ImageView(home);
        iv.setImageDrawable(a.icon);
        r.addView(iv, new LinearLayout.LayoutParams(Ui.px(44), Ui.px(44)));
        TextView l = Ui.text(home, Ui.sans600, 21, Ui.INK);
        l.setText(a.label);
        l.setSingleLine(true);
        l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.leftMargin = Ui.px(18);
        r.addView(l, ll);
        r.setOnFocusChangeListener((v, has) -> { bg.setColor(has ? Ui.FOCUS : 0x00000000); l.setTextColor(has ? Ui.DARK : Ui.INK); });
        r.setOnClickListener(v -> { close(); home.launchPkg(a.pkg, a.label); });
        r.setOnKeyListener(this::backKey);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.px(62));
        lp.topMargin = Ui.px(6);
        r.setLayoutParams(lp);
        return r;
    }

    private View chip(String label, Runnable run) {
        TextView c = Ui.text(home, Ui.sans600, 19, Ui.INK);
        c.setText(label);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setFocusable(true);
        c.setClickable(true);
        final android.graphics.drawable.GradientDrawable bgd = Ui.rounded(999, Ui.CHIP, Ui.LINE);
        c.setBackground(bgd);
        c.setPadding(Ui.px(26), 0, Ui.px(26), 0);
        c.setOnFocusChangeListener((v, has) -> {
            bgd.setColor(has ? Ui.FOCUS : Ui.CHIP);
            c.setTextColor(has ? Ui.DARK : Ui.INK);
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(150).start();
        });
        c.setOnClickListener(v -> run.run());
        c.setOnKeyListener(this::backKey);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.px(56));
        lp.rightMargin = Ui.px(12);
        c.setLayoutParams(lp);
        return c;
    }

    private boolean backKey(View v, int code, KeyEvent e) {
        if (code != KeyEvent.KEYCODE_BACK) return false;
        if (e.getAction() == KeyEvent.ACTION_UP) close();
        return true;
    }

    private boolean installed(String pkg) {
        try { home.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    private void youtube(String q) {
        close();
        try { home.startActivity(new Intent(Intent.ACTION_SEARCH).setPackage(YOUTUBE).putExtra(SearchManager.QUERY, q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
        catch (RuntimeException ignored) { }
        try { home.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))).setPackage(YOUTUBE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { Access.toast(home, L.t("YouTube açılamadı", "Couldn't open YouTube"), Toast.LENGTH_SHORT); }
    }

    private void music(String q) {
        close();
        if (home.tubeShown() && HomeTube.windowOn(home)) {   // one player: the home screen's window
            Access.toast(home, L.t("Aranıyor: ", "Finding: ") + q, Toast.LENGTH_SHORT);
            home.runBg(() -> {
                VideoLibrary.Group g = new VideoLibrary.Group("“" + q + "”");
                try { for (Yt.Track t : Yt.search(q)) { String id = Yt.idOf(t.url); if (id != null) try { g.add(new VideoLibrary.Video(id, t.title, false)); } catch (IllegalArgumentException ignored) { } } }
                catch (Exception e) { android.util.Log.w("SedirHome", "ara: YouTube araması", e); }
                home.ui.post(() -> {
                    if (g.items.isEmpty()) { Access.toast(home, L.t("Bulunamadı: ", "Not found: ") + q, Toast.LENGTH_SHORT); return; }
                    if (home.tube == null) return;
                    HomeTube.playWhenHome(g, 0);
                    home.tube.backHome();
                    android.util.Log.i("SedirHome", "ara: " + g.items.size() + " video ana ekrandaki pencerede");
                });
            });
            return;
        }
        MusicService.send(home, MusicService.A_REQUEST, q);
        android.util.Log.i("SedirHome", "ara: müzik çalara gönderildi");
        Access.toast(home, L.t("Müzik çalarda aranıyor: ", "Finding on the music player: ") + q, Toast.LENGTH_SHORT);
    }

    void close() {
        if (panel == null) return;
        android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) home.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (im != null && field != null) im.hideSoftInputFromWindow(field.getWindowToken(), 0);
        home.root.removeView(panel);
        panel = null;
        field = null;
        keys = null;
        results = actions = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }
}
