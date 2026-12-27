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

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every Sedir Launcher setting, on the TV with the remote: the Settings schema (look, sections, screen,
 * smart bulb), alarms, music lists. No phone app or web page needed.
 *
 * Remote: Up/Down move, OK changes (toggle / list / text), Left/Right step numbers, Menu or hold OK deletes.
 */
public class SettingsActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private ScrollView scroll, railScroll;
    private TextView pageTitle, keysHint;
    private final Map<Page, View> pageButtons = new EnumMap<>(Page.class);
    private final Map<View, Page> rowPages = new IdentityHashMap<>();
    private Page activePage = Page.LOOK;

    private static final int INK = 0xFFF5F3EF, MUTED = 0xFFBCC3CE, ACCENT = 0xFFFFCF99;
    private static final int ROW = 0xFF161A22, SELECTED = 0xFF262C37, FOCUS = 0xFF333B4A;

    private enum Page {
        LOOK("Görünüm", "Appearance", Heykel.THEME),
        HOME("Ana ekran ve kumanda", "Home & remote", Heykel.HOME),
        SCREEN("Ekran ve ışık", "Display & lighting", Heykel.BRIGHT),
        MEDIA("Medya", "Media", Heykel.SCREEN_PLAY),
        TIME("Alarm ve hatırlatıcılar", "Alarms & reminders", Heykel.ALARM),
        ACCESS("Erişilebilirlik", "Accessibility", Heykel.VOLUME),
        LOCK("Kilit ve güvenlik", "Lock & safety", Heykel.SHIELD),
        SYSTEM("Sistem ve bilgi", "System & about", Heykel.GEAR);

        final String tr, en;
        final int icon;

        Page(String tr, String en, int icon) {
            this.tr = tr;
            this.en = en;
            this.icon = icon;
        }

        String label() { return L.t(tr, en); }

        static Page forGroup(String group) {
            switch (group) {
                case "look": return LOOK;
                case "sections": return HOME;
                case "screen": case "saver": case "bulb": return SCREEN;
                case "media_server": return MEDIA;
                case "access": return ACCESS;
                case "lock": return LOCK;
                default: return SYSTEM;
            }
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Back.claim(this);   // Back reaches onBackPressed() on every Android version
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Ui.sans500 == null) {
            int w = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
            Ui.init(this, w);
        }
        if (state != null) activePage = Page.valueOf(state.getString("settingsPage", Page.LOOK.name()));
        createLayout();
        Access.attach(this);
        String focus = state == null ? getIntent().getStringExtra("focus") : state.getString("settingsFocus");
        String req = getIntent().getStringExtra("alarm");   // the home screen's alarm panel (and adb: --es alarm new|<id>|menu:<id>|clone:<id>)
        if (Lock.locked(this)) {   // child or business mode: settings are the parent's / the owner's
            pinWait = true;
            Lock.ask(this, L.t("Ayarlar kilitli.", "Settings are locked."), () -> {
                pinWait = false;
                if (req == null) build(focus); else openAlarmRequest(req);
            }, this::finish);
            return;
        }
        if (req == null) build(focus);   // e.g. the control centre's Accessibility: its first row
        else openAlarmRequest(req);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("settingsPage", activePage.name());
        View focus = getCurrentFocus();
        if (editing == null && focus != null && focus.getTag() instanceof String)
            state.putString("settingsFocus", (String) focus.getTag());
    }

    private void createLayout() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF151922, 0xFF0B0E13, 0xFF10141C}));
        LinearLayout frame = new LinearLayout(this);
        frame.setPadding(Ui.px(72), Ui.px(52), Ui.px(72), Ui.px(42));
        root.addView(frame, new FrameLayout.LayoutParams(-1, -1));

        railScroll = new ScrollView(this);
        railScroll.setVerticalScrollBarEnabled(false);
        railScroll.setFocusable(false);
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(Ui.px(22), Ui.px(22), Ui.px(22), Ui.px(22));
        rail.setBackground(Ui.rounded(28, 0xFF12161E, 0xFF242B36));
        railScroll.addView(rail);
        frame.addView(railScroll, new LinearLayout.LayoutParams(Ui.px(470), -1));

        TextView title = Ui.text(this, Ui.sans700, 49, INK);
        title.setText(L.t("Ayarlar", "Settings"));
        title.setPadding(Ui.px(22), 0, Ui.px(8), Ui.px(27));
        rail.addView(title);
        for (Page page : Page.values()) rail.addView(category(page));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(Ui.px(56), 0, 0, 0);
        frame.addView(panel, new LinearLayout.LayoutParams(0, -1, 1));
        pageTitle = Ui.text(this, Ui.sans700, 53, INK);
        pageTitle.setPadding(0, Ui.px(20), 0, Ui.px(25));
        panel.addView(pageTitle);

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, Ui.px(12), Ui.px(14));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        keysHint = Ui.text(this, Ui.sans500, 21, MUTED);
        keysHint.setPadding(Ui.px(4), Ui.px(14), 0, 0);
        panel.addView(keysHint);
        setContentView(root);
        showRail(false);
    }

    private View category(Page page) {
        LinearLayout button = new LinearLayout(this);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setFocusable(true);
        button.setClickable(true);
        button.setId(View.generateViewId());
        button.setTag(page);
        button.setMinimumHeight(Ui.px(76));
        button.setPadding(Ui.px(21), Ui.px(12), Ui.px(14), Ui.px(12));
        GradientDrawable bg = Ui.rounded(15, 0, 0);
        button.setBackground(bg);
        button.addView(new Heykel.Icon(this, page.icon, ACCENT),
                new LinearLayout.LayoutParams(Ui.px(33), Ui.px(33)));
        TextView label = Ui.text(this, Ui.sans600, 27, INK);
        label.setPadding(Ui.px(18), 0, 0, 0);
        label.setText(page.label());
        button.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = Ui.px(5);
        button.setLayoutParams(params);
        button.setOnFocusChangeListener((v, focused) -> {
            if (focused && page != activePage) showPage(page);
            styleCategory(v);
            updateKeysHint();
        });
        button.setOnClickListener(v -> {
            if (page != activePage) showPage(page);
            View first = firstRow(activePage);
            if (first != null) first.requestFocus();
        });
        pageButtons.put(page, button);
        return button;
    }

    private void styleCategory(View button) {
        boolean focused = button.hasFocus();
        boolean selected = button.getTag() == activePage;
        GradientDrawable bg = (GradientDrawable) button.getBackground();
        bg.setColor(focused ? FOCUS : selected ? SELECTED : 0);
        bg.setStroke(Ui.px(2), focused ? ACCENT : 0);
        button.setSelected(selected);
    }

    private void showRail(boolean show) {
        railScroll.setVisibility(show ? View.VISIBLE : View.GONE);
        pageTitle.setVisibility(show ? View.VISIBLE : View.GONE);
        keysHint.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void updateKeysHint() {
        keysHint.setText(railScroll.hasFocus()
                ? L.t("OK  Aç      Geri  Kapat", "OK  Open      Back  Close")
                : L.t("OK  Seç      Geri  Kategoriler", "OK  Select      Back  Categories"));
    }

    private void markRows(Page page, int start) {
        for (int i = start; i < list.getChildCount(); i++) rowPages.put(list.getChildAt(i), page);
    }

    private View firstRow(Page page) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            if (rowPages.get(v) == page && v.isFocusable()) return v;
        }
        return null;
    }

    private void showPage(Page page) {
        activePage = page;
        pageTitle.setText(page.label());
        View button = pageButtons.get(page);
        for (Map.Entry<View, Page> entry : rowPages.entrySet()) {
            View row = entry.getKey();
            boolean visible = entry.getValue() == page;
            row.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible && row.isFocusable()) row.setNextFocusLeftId(button.getId());
        }
        View first = firstRow(page);
        button.setNextFocusRightId(first == null ? View.NO_ID : first.getId());
        for (View category : pageButtons.values()) styleCategory(category);
        scroll.scrollTo(0, 0);
        updateKeysHint();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Access.resumed(this);
        if (editing != null || pinWait) return;   // the alarm editor keeps its own page; a locked screen waits for the PIN
        View f = getCurrentFocus();
        // if that row is gone when the list comes back (a permission granted), the focus goes to its neighbour
        java.util.List<String> tags = new java.util.ArrayList<>();
        int at = -1;
        for (int i = 0; i < list.getChildCount(); i++) {
            View c = list.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE || !c.isFocusable() || !(c.getTag() instanceof String)) continue;
            if (c == f) at = tags.size();
            tags.add((String) c.getTag());
        }
        neighbours = around(tags, at);
        build(f != null && f.getTag() instanceof String ? (String) f.getTag() : null);
    }

    private java.util.List<String> neighbours = java.util.Collections.emptyList();

    /** The rows to fall back on if row {@code at} of {@code tags} goes away: the next ones down, then the ones above. */
    static java.util.List<String> around(java.util.List<String> tags, int at) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (at < 0) return out;
        for (int i = at + 1; i < Math.min(tags.size(), at + 4); i++) out.add(tags.get(i));
        for (int i = at - 1; i >= Math.max(0, at - 3); i--) out.add(tags.get(i));
        return out;
    }

    // ------------------------------------------------------------------ screen
    private void build(String focusTag) {
        editing = null;
        list.removeAllViews();
        rowPages.clear();
        if (getIntent().getBooleanExtra("musicOnly", false)) {
            showRail(false);
            musicLists();
            View target = list.findViewWithTag(focusTag == null ? "list:new" : focusTag);
            if (target != null) target.requestFocus();
            return;
        }

        list.addView(homeKeyRow());
        list.addView(startupRow());
        list.addView(keysRow());
        markRows(Page.HOME, 0);
        int mediaStart = list.getChildCount();
        View media = row("media", "YouTube", L.t("Listelerini aç ve video izle.", "Open playlists and watch videos."), "›");
        media.setOnClickListener(v -> openHomeTool("media"));
        list.addView(media);
        if (YouTubeAccount.available()) list.addView(youtubeAccountRow());
        markRows(Page.MEDIA, mediaStart);

        try {
            JSONArray groups = Settings.schema(this, L.tr() ? "tr" : "en").getJSONArray("groups");
            for (int g = 0; g < groups.length(); g++) {
                JSONObject grp = groups.getJSONObject(g);
                String group = grp.optString("id");
                int start = list.getChildCount();
                if ("sections".equals(group)) heading(L.t("Ana ekranda göster", "Show on the home screen"));
                else if ("saver".equals(group) || "bulb".equals(group) || "media_server".equals(group))
                    heading(grp.optString("title"));
                JSONArray items = grp.getJSONArray("items");
                for (int i = 0; i < items.length(); i++) {
                    JSONObject entry = items.getJSONObject(i);
                    String key = entry.optString("key");
                    if ("wall".equals(key) || !shown(key)) continue;
                    if (MotionBudget.PREF_STILL.equals(key)) list.addView(item(entry), Math.min(start + 4, list.getChildCount()));
                    else list.addView(item(entry));
                    if (Access.SPEAK.equals(key)) list.addView(tutorRow());
                    if (Lock.BIZ.equals(key) && (prefB(Lock.KIDS) || prefB(Lock.BIZ))) list.addView(allowedAppsRow());
                    if ("theme".equals(key)) {
                        for (int a = 0; a < items.length(); a++) {
                            JSONObject other = items.getJSONObject(a);
                            if ("wall".equals(other.optString("key"))) list.addView(item(other));
                        }
                        View studio = row("studio", L.t("Sedir Stüdyo", "Sedir Studio"),
                                L.t("Ana ekranı kumandayla burada tasarla: saat, tarih, font, menü.", "Design the home screen here with the remote: clock, date, fonts, dock."), "›");
                        studio.setOnClickListener(v -> openHomeTool("studio"));
                        View gallery = row("gallery", L.t("Tema Galerisi", "Theme Gallery"),
                                L.t("Yeni temaları keşfet, yükle veya kendi temanı paylaş.", "Discover and install themes or share your own."), "›");
                        gallery.setOnClickListener(v -> startActivityForResult(new Intent(this, GalleryActivity.class), 732));
                        list.addView(gallery);
                        list.addView(studio);
                        View send = row("theme-drop", L.t("Telefondan tasarla", "Design from your phone"),
                                L.t("QR koduyla telefonda tasarla, fotoğraf ekle veya tema yükle.", "Scan to design on a phone, add a photo or import a theme."), "QR");
                        send.setOnClickListener(v -> startActivityForResult(new Intent(this, ThemeDropActivity.class), 731));
                        list.addView(send);
                        View setup = row("setup", L.t("Kurulum sihirbazı", "Setup wizard"),
                                L.t("Tema ve arka planı adım adım seç.", "Choose a theme and background step by step."), "›");
                        setup.setOnClickListener(v -> openHomeTool("setup"));
                        list.addView(setup);
                        heading(L.t("Ana ekran davranışı", "Home screen behaviour"));
                    }
                }
                markRows(Page.forGroup(group), start);
            }
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "settings schema", e);
        }
        int start = list.getChildCount();
        addControls();
        markRows(Page.HOME, start);

        start = list.getChildCount();
        alarms();
        reminders();
        markRows(Page.TIME, start);

        start = list.getChildCount();
        about();
        markRows(Page.SYSTEM, start);

        View f = focusTag == null ? null : list.findViewWithTag(focusTag);
        if (f == null) for (String t : neighbours) {   // the focused row went away while we were out: its neighbour, not the top
            f = list.findViewWithTag(t);
            if (f != null) { android.util.Log.i("SedirSettings", "focused row gone, focus on its neighbour " + t); break; }
        }
        neighbours = java.util.Collections.emptyList();
        Page target = f == null ? activePage : rowPages.get(f);
        showRail(true);
        showPage(target == null ? activePage : target);
        if (f != null) f.requestFocus();
        else pageButtons.get(activePage).requestFocus();
    }

    private boolean pinsChanged, pinWait;

    private boolean prefB(String key) { return getSharedPreferences("home", MODE_PRIVATE).getBoolean(key, false); }

    /** Rows that belong to a switch show only while it is on: who does not use a feature does not see it. */
    private boolean shown(String key) {
        if (Prayer.PREF_MUTE.equals(key)) return prefB(Prayer.PREF);
        if (Lock.LIMIT.equals(key) || Lock.BED.equals(key)) return prefB(Lock.KIDS);
        if (Lock.OPEN.equals(key) || Lock.CLOSE.equals(key)) return prefB(Lock.BIZ);
        return true;
    }

    /** Home key: is Sedir what Home opens, and how to fix it; always the way back to the TV's own home. */
    private View homeKeyRow() {
        HomeRole.State st = HomeRole.state(this);
        LinearLayout r = row("home-key", L.t("Home tuşu", "Home key"),
                st == HomeRole.State.DEFAULT ? L.t("Kumandadaki Home tuşu Sedir'i açıyor", "The remote's Home key opens Sedir")
                        : st == HomeRole.State.HELPER ? L.t("Home tuşu, yardımcı sayesinde Sedir'i açıyor", "The Home key opens Sedir through the helper")
                        : st == HomeRole.State.HELPER_STUCK ? L.t("Yardımcı açık görünüyor ama çalışmıyor; OK ile kapatıp yeniden açın", "The helper looks on but is not running; press OK, then turn it off and on")
                        : L.t("Bu TV kendi ana ekranını tutuyor; OK ile düzeltin", "This TV keeps its own home screen; press OK to fix it"),
                HomeRole.label(this));
        r.setOnClickListener(v -> {
            java.util.List<String> items = new java.util.ArrayList<>();
            java.util.List<Runnable> acts = new java.util.ArrayList<>();
            if (!HomeRole.homeKeyLocked(this)) {   // where the setting cannot move the Home key, it is not offered
                items.add(L.t("Ana ekran uygulamasını seç", "Choose the home app"));
                acts.add(() -> { if (!HomeRole.openHomeSettings(this)) HomeRole.disclose(this); });
            }
            items.add(HomeRole.helperOn(this) ? L.t("Home tuşu yardımcısı (açık)", "Home key helper (on)") : L.t("Home tuşu yardımcısını aç", "Turn on the Home key helper"));
            acts.add(() -> HomeRole.disclose(this));
            if (HomeRole.stockHome(this) != null) {
                items.add(L.t("TV'nin kendi ana ekranını aç", "Open the TV's own home screen"));
                acts.add(() -> HomeRole.openStockHome(this));
            }
            Access.dialog(new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Home tuşu", "Home key"))
                    .setItems(items.toArray(new String[0]), (d, which) -> acts.get(which).run())
                    .show());
        });
        return r;
    }

    /** YouTube account: who is signed in, and the way out; signing in happens on the YouTube page, where the lists are. */
    private View youtubeAccountRow() {
        boolean in = YouTubeAccount.signedIn(this);
        String who = YouTubeAccount.name(this);
        LinearLayout r = row("youtube-account", L.t("YouTube hesabı", "YouTube account"),
                in ? L.t("Kendi YouTube ve YouTube Music listelerin YouTube sayfasında. OK: çıkış", "Your own YouTube and YouTube Music playlists are on the YouTube page. OK: sign out")
                   : L.t("Giriş yapınca kendi listelerin YouTube sayfasında görünür. OK: giriş", "Sign in to see your own playlists on the YouTube page. OK: sign in"),
                in ? (who.isEmpty() ? L.t("Açık", "On") : who) : L.t("Giriş yok", "Not signed in"));
        r.setOnClickListener(v -> {
            if (!YouTubeAccount.signedIn(this)) { openHomeTool("media"); return; }
            Access.dialog(new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("YouTube hesabı", "YouTube account"))
                    .setMessage((who.isEmpty() ? "" : who + "\n\n") + L.t("Sedir yalnızca listelerini okuyabilir; hiçbir şeyi değiştiremez.", "Sedir can only read your playlists; it can't change anything."))
                    .setPositiveButton(L.t("Çıkış yap", "Sign out"), (d, i) -> new Thread(() -> {
                        YouTubeAccount.signOut(this);
                        YouTubeLists.forget();
                        runOnUiThread(this::recreate);
                    }).start())
                    .setNegativeButton(L.t("Kapat", "Close"), null).show())
                    .getButton(android.content.DialogInterface.BUTTON_NEGATIVE).requestFocus();   // a stray OK keeps the account
        });
        return r;
    }

    /** "Open at start-up": an app or a TV input that opens when the TV starts. */
    private View startupRow() {
        android.content.SharedPreferences p = getSharedPreferences("home", MODE_PRIVATE);
        String v = p.getString(Startup.PREF, ""), t = Startup.target(v), now;
        if (Startup.isApp(v)) {
            String name = t;
            try { name = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(t, 0))); } catch (Exception ignored) { }
            now = name;
        } else if (Startup.isInput(v)) {
            String name = TvInputs.label(this, t);
            now = name != null ? name : L.t("Giriş", "Input");
        } else now = L.t("Kapalı", "Off");
        LinearLayout r = row("startup", L.t("Açılışta aç", "Open at start-up"),
                L.t("TV açılınca doğrudan bir uygulama ya da giriş açılır; Home ile ana ekrana dönülür", "When the TV starts, an app or an input opens straight away; Home brings you back"), now);
        r.setOnClickListener(x -> {
            java.util.List<String> names = new java.util.ArrayList<>(), vals = new java.util.ArrayList<>();
            names.add(L.t("Kapalı", "Off")); vals.add("");
            for (TvInputs.In in : TvInputs.list(this)) { names.add(in.label + L.t(" (giriş)", " (input)")); vals.add("input:" + in.id); }
            android.content.pm.PackageManager pm = getPackageManager();
            java.util.List<String[]> apps = new java.util.ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
                for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                    String pk = ri.activityInfo.packageName;
                    if (pk.equals(getPackageName()) || !seen.add(pk)) continue;
                    apps.add(new String[]{String.valueOf(ri.loadLabel(pm)), pk});
                }
            final java.text.Collator col = java.text.Collator.getInstance(L.locale());
            apps.sort((a, b) -> col.compare(a[0], b[0]));
            for (String[] a : apps) { names.add(a[0]); vals.add("app:" + a[1]); }
            Access.dialog(new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Açılışta aç", "Open at start-up"))
                    .setItems(names.toArray(new String[0]), (d, which) -> {
                        int boot = android.provider.Settings.Global.getInt(getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, 0);
                        // from the next start on: choosing it now does not open it now
                        p.edit().putString(Startup.PREF, vals.get(which)).putInt(Startup.DONE, boot).apply();
                        build("startup");
                    })
                    .show());
        });
        return r;
    }

    /** Launchable apps as {label, package}, sorted by label: for the pickers. */
    private java.util.List<String[]> launchableApps() {
        android.content.pm.PackageManager pm = getPackageManager();
        java.util.List<String[]> apps = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
            for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String pk = ri.activityInfo.packageName;
                if (pk.equals(getPackageName()) || !seen.add(pk)) continue;
                apps.add(new String[]{String.valueOf(ri.loadLabel(pm)), pk});
            }
        final java.text.Collator col = java.text.Collator.getInstance(L.locale());
        apps.sort((a, b) -> col.compare(a[0], b[0]));
        return apps;
    }

    private String appLabel(String pkg) {
        try { return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Exception e) { return pkg; }
    }

    /** Learn the remote: each key named and explained, doing nothing else (KeyTutor). */
    private View tutorRow() {
        LinearLayout r = row("key_tutor", L.t("Kumanda tuşlarını tanı", "Learn the remote's keys"),
                L.t("Bastığınız her tuşun adını ve ne yaptığını büyük yazıyla ve sesli söyler; tuş başka bir şey yapmaz. Geri'ye iki kez basınca çıkar",
                        "Says each key's name and what it does, aloud and in large type; the key does nothing else. Back twice leaves"), "›");
        r.setOnClickListener(v -> startActivity(new Intent(this, KeyTutor.class)));
        return r;
    }

    /** Colour and number keys that open an app from the home screen. */
    private View keysRow() {
        int n = KeyShortcuts.count(this);
        LinearLayout r = row("keys", L.t("Tuş kısayolları", "Key shortcuts"),
                L.t("Kumandanın renkli tuşları ve 1–9 ana ekranda seçtiğiniz uygulamayı açar", "The remote's colour keys and 1–9 open the app you choose, from the home screen"),
                n == 0 ? L.t("Kapalı", "Off") : n + L.t(" tuş", " keys"));
        r.setOnClickListener(x -> pickKey());
        return r;
    }

    private void pickKey() {
        String[] names = new String[KeyShortcuts.KEYS.length];
        for (int i = 0; i < names.length; i++) {
            String app = KeyShortcuts.app(this, KeyShortcuts.KEYS[i]);
            names[i] = KeyShortcuts.name(KeyShortcuts.KEYS[i]) + ": " + (app == null ? L.t("boş", "free") : appLabel(app));
        }
        Access.dialog(new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Tuş kısayolları", "Key shortcuts"))
                .setItems(names, (d, which) -> pickKeyApp(KeyShortcuts.KEYS[which]))
                .show());
    }

    private void pickKeyApp(int key) {
        java.util.List<String[]> apps = launchableApps();
        java.util.List<String> names = new java.util.ArrayList<>(), vals = new java.util.ArrayList<>();
        names.add(L.t("Boş bırak", "Leave free")); vals.add("");
        for (String[] a : apps) { names.add(a[0]); vals.add(a[1]); }
        Access.dialog(new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(KeyShortcuts.name(key))
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    KeyShortcuts.set(this, key, vals.get(which));
                    android.util.Log.i("SedirHome", "key shortcut set " + KeyEvent.keyCodeToString(key) + " = " + vals.get(which));
                    build("keys");
                })
                .show());
    }

    /** The apps child and business mode open without the PIN. */
    /** Settings backup: write the settings to a file on the TV, or read them back. */
    private View backupRow() {
        java.io.File f = Backup.file(this);
        LinearLayout r = row("backup", L.t("Ayar yedeği", "Settings backup"),
                L.t("Ayarları TV'de bir dosyaya yazar ya da geri yükler; PIN ve anahtarlar yazılmaz", "Writes the settings to a file on the TV or reads them back; the PIN and keys are left out"),
                f.exists() ? new java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(f.lastModified())) : L.t("Yok", "None"));
        r.setOnClickListener(v -> Access.dialog(new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Ayar yedeği", "Settings backup"))
                .setItems(new String[]{L.t("Şimdi yedekle", "Back up now"), L.t("Yedekten geri yükle", "Restore from backup")}, (d, which) -> {
                    try {
                        if (which == 0) {
                            int n = Backup.export(this);
                            Access.toast(this, n + L.t(" ayar yedeklendi", " settings backed up"), android.widget.Toast.LENGTH_SHORT);
                        } else {
                            int n = Backup.restore(this);
                            Access.toast(this, n + L.t(" ayar geri yüklendi", " settings restored"), android.widget.Toast.LENGTH_SHORT);
                            MainActivity m = MainActivity.live();
                            if (m != null) m.recreate();   // the home screen takes the restored theme and keys
                        }
                        recreate();
                    } catch (Exception e) {
                        Access.toast(this, L.t("Yedek bulunamadı ya da okunamadı", "No backup, or it could not be read"), android.widget.Toast.LENGTH_SHORT);
                    }
                }).show()));
        return r;
    }

    private View allowedAppsRow() {
        List<String> on = Lock.apps(this);
        LinearLayout r = row("lock-apps", L.t("İzinli uygulamalar", "Allowed apps"),
                L.t("Kilit açıkken PIN'siz açılanlar", "Opened without the PIN while locked"), on.size() + L.t(" uygulama", " apps"));
        r.setOnClickListener(v -> {
            android.content.pm.PackageManager pm = getPackageManager();
            java.util.TreeMap<String, String> apps = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
                for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                    String pkg = ri.activityInfo.packageName;
                    if (!pkg.equals(getPackageName()) && !apps.containsValue(pkg)) apps.put(String.valueOf(ri.loadLabel(pm)) + "\u0000" + pkg, pkg);
                }
            final String[] pkgs = apps.values().toArray(new String[0]);
            final String[] names = new String[pkgs.length];
            final boolean[] picked = new boolean[pkgs.length];
            int k = 0;
            for (String key : apps.keySet()) { names[k] = key.substring(0, key.indexOf('\u0000')); picked[k] = Lock.apps(this).contains(pkgs[k]); k++; }
            Access.dialog(new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("İzinli uygulamalar", "Allowed apps"))
                    .setMultiChoiceItems(names, picked, (d, which, is) -> picked[which] = is)
                    .setPositiveButton(L.t("Kaydet", "Save"), (d, w) -> {
                        List<String> out = new java.util.ArrayList<>();
                        for (int i = 0; i < pkgs.length; i++) if (picked[i]) out.add(pkgs[i]);
                        Lock.setApps(this, out);
                        valueOf(r).setText(out.size() + L.t(" uygulama", " apps"));
                    })
                    .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                    .show());
        });
        return r;
    }

    private void openHomeTool(String id) {
        setResult(RESULT_OK, new Intent().putExtra("action", id).putExtra("pinsChanged", pinsChanged));
        finish();
    }

    private void addControls() {
        MainActivity home = MainActivity.live();
        if (home == null) return;
        heading(L.t("Kontrol merkezi   ·   Kısayol için OK tuşunu basılı tut", "Control centre   ·   Hold OK to pin or unpin"));
        android.content.SharedPreferences prefs = getSharedPreferences("home", MODE_PRIVATE);
        for (Features.F f : home.features()) {
            if ("settings".equals(f.id) || "wall".equals(f.id) || !f.available.getAsBoolean()) continue;
            LinearLayout entry = row("control:" + f.id, f.label(),
                    "",
                    Features.shortcutIds(prefs).contains(f.id) ? "★" : "›");
            entry.setOnClickListener(v -> openHomeTool(f.id));
            entry.setOnLongClickListener(v -> {
                boolean pinned = Features.toggleShortcut(prefs, f.id);
                valueOf(entry).setText(pinned ? "★" : "›");
                pinsChanged = true;
                setResult(RESULT_OK, new Intent().putExtra("pinsChanged", true));
                return true;
            });
            list.addView(entry);
        }
    }

    private void heading(String text) {
        TextView h = Ui.text(this, Ui.sans700, 25, ACCENT);
        h.setText(text);
        h.setPadding(Ui.px(7), Ui.px(31), 0, Ui.px(14));
        list.addView(h);
    }

    /** A focusable row: label and hint on the left, value on the right. */
    private LinearLayout row(String tag, String label, String hint, String value) {
        LinearLayout r = new LinearLayout(this);
        r.setTag(tag);
        r.setId(View.generateViewId());
        r.setMinimumHeight(Ui.px(85));
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setPadding(Ui.px(25), Ui.px(13), Ui.px(25), Ui.px(13));
        GradientDrawable bg = Ui.rounded(16, ROW, 0xFF242A33);
        r.setBackground(bg);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView l = Ui.text(this, Ui.sans600, 29, INK);
        l.setText(label);
        words.addView(l);
        TextView h = Ui.text(this, Ui.sans500, 22, MUTED);
        if (hint != null && !hint.isEmpty()) {
            h.setText(hint);
            h.setPadding(0, Ui.px(6), 0, 0);
            words.addView(h);
        }
        r.addView(words, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Ui.text(this, Ui.sans700, 25, ACCENT);
        v.setText(value == null ? "" : value);
        v.setPadding(Ui.px(24), 0, 0, 0);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setMaxWidth(Ui.px(330));
        r.addView(v);
        for (TextView text : new TextView[]{l,h,v}) text.setShadowLayer(0,0,0,0);
        r.setOnFocusChangeListener((x, has) -> {
            bg.setColor(has ? FOCUS : ROW);
            bg.setStroke(Ui.px(has ? 2 : 1), has ? ACCENT : 0xFF242A33);
            if (has) updateKeysHint();
            if (has) {
                if (x.isLaidOut()) scrollTo(x);
                else x.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override public void onLayoutChange(View view, int a, int b, int c, int d, int e, int f, int g, int h) {
                        view.removeOnLayoutChangeListener(this);
                        view.post(() -> { if (view.hasFocus() && view.isAttachedToWindow()) scrollTo(view); });
                    }
                });
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.px(8);
        r.setLayoutParams(lp);
        return r;
    }

    private void scrollTo(View v) {
        int top = scroll.getScrollY();
        int bottom = top + scroll.getHeight() - scroll.getPaddingBottom();
        if (v.getTop() < top || v.getHeight() > bottom - top) scroll.scrollTo(0, v.getTop());
        else if (v.getBottom() > bottom) scroll.scrollBy(0, v.getBottom() - bottom);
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
                    if (Settings.set(this, key, !on[0])) {
                        on[0] = !on[0];
                        valueOf(r).setText(onOff(on[0]));
                        if (Prayer.PREF.equals(key) || Lock.KIDS.equals(key) || Lock.BIZ.equals(key)) build(key);   // its own rows appear or go
                        if (on[0] && (Lock.KIDS.equals(key) || Lock.BIZ.equals(key)) && !Lock.hasPin(this))
                            toast(L.t("Kilit için önce bir PIN belirle", "Set a PIN first for the lock to work"));
                    }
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
                if ("theme".equals(key) || "wall".equals(key)) {
                    r.setOnClickListener(v -> openHomeTool(key));
                    return r;
                }
                if (Settings.SYS_A11Y.equals(key)) {   // a door to the TV's own settings, not a value
                    valueOf(r).setText("›");
                    r.setOnClickListener(v -> { if (!HomeRole.openAccessibilitySettings(this)) toast(L.t("Bu TV'de açılamadı", "Couldn't open on this TV")); });
                    return r;
                }
                final int fsel = sel;
                // through Access: the spoken guide, scanning, lens and colour filter work in the list too
                r.setOnClickListener(v -> Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(label)
                        .setSingleChoiceItems(names, fsel, (d, w) -> {
                            d.dismiss();
                            if (Settings.set(this, key, opts.optJSONObject(w).opt("value"))) valueOf(r).setText(names[w]);

                        }).show()));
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

    private static String fmt(int v, String unit) {
        if ("h0".equals(unit) && v == 0) return L.t("Yok", "None");
        if (unit.startsWith("h")) return String.format(java.util.Locale.ROOT, "%02d:00", v);   // an hour of the day
        if (unit.endsWith("0") && (unit.startsWith("dk") || unit.startsWith("min"))) {   // "dk0": 0 means off, not "no limit"
            return v == 0 ? L.t("Kapalı", "Off") : v + " " + unit.substring(0, unit.length() - 1);
        }
        if (v == 0 && ("dk".equals(unit) || "min".equals(unit))) return L.t("Sınırsız", "No limit");
        return "%".equals(unit) ? "%" + v : v + (unit.isEmpty() ? "" : " " + unit);
    }

    // ------------------------------------------------------------------ alarms
    private void alarms() {
        heading(L.t("Alarmlar", "Alarms"));
        if (android.os.Build.VERSION.SDK_INT >= 31 &&
                !getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms()) {
            View exact = row("exact-alarm", L.t("Tam saatinde çalma izni", "Exact alarm access"),
                    L.t("İzin yoksa Android alarmı geciktirebilir.", "Android may delay alarms without this access."), "›");
            exact.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            android.net.Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) {
                    toast(L.t("TV ayarlarında alarm izinlerini kontrol et.", "Check alarm access in TV settings."));
                }
            });
            list.addView(exact);
        }
        for (Alarms.Alarm a : Alarms.all(this)) {
            String rep = a.repeatText();
            LinearLayout r = row("alarm:" + a.id, a.time() + "   " + a.daysText(),
                    a.title + "  ·  %" + a.volume + (rep.isEmpty() ? "" : "  ·  " + rep), onOff(a.enabled));
            r.setOnClickListener(v -> actions(a));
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

    // ------------------------------------------------------------------ talking reminders
    private void reminders() {
        heading(L.t("Konuşan hatırlatıcılar", "Talking reminders"));
        if (android.os.Build.VERSION.SDK_INT >= 31 &&
                !getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms()) {
            View exact = row("rem-exact", L.t("Tam saatinde hatırlatma izni", "Exact reminder access"),
                    L.t("İzin yoksa Android hatırlatmayı birkaç dakika geciktirebilir.", "Without it Android may delay a reminder by a few minutes."), "›");
            exact.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) { toast(L.t("TV ayarlarında alarm izinlerini kontrol et.", "Check alarm access in TV settings.")); }
            });
            list.addView(exact);
        }
        for (Reminders.Item it : Reminders.all(this)) {
            LinearLayout r = row("rem:" + it.id, it.time() + "   " + it.daysText(), it.text, onOff(it.on));
            r.setOnClickListener(v -> Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(it.time() + "   ·   " + it.text)
                    .setItems(new String[]{it.on ? L.t("Kapat", "Turn off") : L.t("Aç", "Turn on"), L.t("Saatini ve günlerini değiştir", "Change time and days"),
                            L.t("Sözünü değiştir", "Change the words"), L.t("Şimdi dene", "Try it now"), L.t("Sil", "Delete")}, (d, w) -> {
                        if (w == 0) { Reminders.toggle(this, it.id, !it.on); build("rem:" + it.id); }
                        else if (w == 1) reminderTime(it.text, it);
                        else if (w == 2) reminderWords(it);
                        else if (w == 3) Reminders.show(this, it);
                        else confirm(L.t("Bu hatırlatıcı silinsin mi?", "Delete this reminder?"), () -> { Reminders.remove(this, it.id); build("rem:new"); });
                    }).show()));
            list.addView(r);
        }
        LinearLayout add = row("rem:new", L.t("+  Yeni hatırlatıcı", "+  New reminder"),
                L.t("Saatinde ekranda çok büyük yazar ve sesli söyler: ilaç, su, randevu", "At the set time it is shown very large and said aloud: medicine, water, an appointment"), "");
        add.setOnClickListener(v -> newReminder());
        list.addView(add);
    }

    private void newReminder() { reminderWords(null); }

    /** Picks the words: for a new reminder, then the time; for an existing one, just the words. */
    private void reminderWords(Reminders.Item edit) {
        final String[] words = {L.t("İlaç zamanı", "Time for your medicine"), L.t("Su içme zamanı", "Time to drink water"),
                L.t("Yemek zamanı", "Time to eat"), L.t("Randevu var", "You have an appointment"), L.t("Kendi sözlerim…", "My own words…")};
        Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Ne hatırlatılsın?", "What should it say?"))
                .setItems(words, (d, w) -> {
                    if (w < words.length - 1) { wordsChosen(words[w], edit); return; }
                    final android.widget.EditText in = new android.widget.EditText(this);
                    in.setSingleLine(true);
                    in.setHint(L.t("ör. Annemi ara", "e.g. Call mum"));
                    if (edit != null) { in.setText(edit.text); in.setSelection(edit.text.length()); }
                    Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle(L.t("Hatırlatma sözleri", "The reminder's words"))
                            .setView(ScanKeys.wrap(this, in, in, false))
                            .setPositiveButton(L.t("İleri", "Next"), (d2, w2) -> {
                                String t = in.getText().toString().trim();
                                if (!t.isEmpty()) wordsChosen(t, edit);
                                else { toast(L.t("Söz yazılmadı", "No words were typed")); Access.speak(this, L.t("Söz yazılmadı", "No words were typed"), true); }
                            })
                            .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
                }).show());
    }

    private void wordsChosen(String text, Reminders.Item edit) {
        if (edit == null) { reminderTime(text, null); return; }
        Reminders.update(this, edit.id, text, edit.hour, edit.minute, edit.days, false);
        said(L.t("Hatırlatıcı değişti: " + edit.time() + " · " + text, "Reminder changed: " + edit.time() + " · " + text));
        build("rem:" + edit.id);
    }

    /**
     * Time as two big lists (hour, then minute) instead of the clock-face picker: every line is read by the voice guide,
     * scanned like the rest of Sedir and moved through with ▲▼. Then the days.
     */
    private void reminderTime(String text, Reminders.Item edit) {
        java.util.Calendar k = java.util.Calendar.getInstance();
        int startH = edit != null ? edit.hour : (k.get(java.util.Calendar.HOUR_OF_DAY) + 1) % 24;
        final int[] minuteVals = Reminders.minuteChoices(edit != null ? edit.minute : -1);
        int m0 = 0;
        for (int i = 0; i < minuteVals.length; i++) if (edit != null && minuteVals[i] == edit.minute) m0 = i;
        final int startM = m0;
        String[] hours = new String[24];
        for (int i = 0; i < 24; i++) hours[i] = String.format(java.util.Locale.ROOT, L.t("Saat %02d", "%02d o'clock"), i);
        String[] mins = new String[minuteVals.length];
        for (int i = 0; i < mins.length; i++) mins[i] = String.format(java.util.Locale.ROOT, L.t("%02d geçe", "%02d past"), minuteVals[i])
                + (edit != null && minuteVals[i] == edit.minute && minuteVals[i] % 5 != 0 ? L.t(" (şimdiki)", " (current)") : "");
        Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Saat kaçta?", "At what hour?"))
                .setSingleChoiceItems(hours, startH, (d, h) -> {
                    d.dismiss();
                    Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle(String.format(java.util.Locale.ROOT, L.t("Saat %02d, kaç geçe?", "%02d, how many minutes past?"), h))
                            .setSingleChoiceItems(mins, startM, (d2, mi) -> { d2.dismiss(); reminderDays(text, edit, h, minuteVals[mi]); })
                            .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
    }

    /** Shown and, with the voice guide on, said: a toast alone isn't heard. */
    private void said(String msg) {
        toast(msg);
        if (Access.prefs(this).getBoolean(Access.SPEAK, false)) Access.speak(this, msg, true);
    }

    private void reminderDays(String text, Reminders.Item edit, int h, int m) {
        final int[] masks = {0x7F, 0x1F, 0x60, 0};
        String[] names = {L.t("Her gün", "Every day"), L.t("Hafta içi", "Weekdays"), L.t("Hafta sonu", "Weekends"), L.t("Bir kez", "Once")};
        int cur = 0;
        if (edit != null) for (int i = 0; i < masks.length; i++) if (masks[i] == edit.days) cur = i;
        Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Hangi günler?", "Which days?"))
                .setSingleChoiceItems(names, cur, (d, w) -> {
                    d.dismiss();
                    if (edit != null) {
                        Reminders.update(this, edit.id, text, h, m, masks[w], true);
                        said(L.t("Hatırlatıcı değişti: ", "Reminder changed: ") + String.format(java.util.Locale.ROOT, "%02d:%02d", h, m) + " · " + text);
                        build("rem:" + edit.id);
                        return;
                    }
                    Reminders.Item it = new Reminders.Item();
                    it.text = text; it.hour = h; it.minute = m; it.days = masks[w];
                    Reminders.add(this, it);
                    said(L.t("Hatırlatıcı kuruldu: " + it.time() + " · " + text, "Reminder set: " + it.time() + " · " + text));
                    build("rem:new");
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
    }

    /** Extra "alarm": new (the alarm panel's button), an alarm id (edit), menu:id or clone:id. adb also: "afocus" row tag. */
    private void openAlarmRequest(String req) {
        Alarms.Alarm a = null;
        String id = req.contains(":") ? req.substring(req.indexOf(':') + 1) : req;
        for (Alarms.Alarm x : Alarms.all(this)) if (String.valueOf(x.id).equals(id)) a = x;
        if ("new".equals(req)) {
            fromPanel = true;
            newAlarm();
            String f = getIntent().getStringExtra("afocus");
            if (f != null) showEditor(f);
            return;
        }
        if (a == null) { build(null); return; }
        if (req.startsWith("menu:")) { build("alarm:" + a.id); actions(a); }
        else if (req.startsWith("clone:")) { build("alarm:" + a.id); cloneAsk(a); }
        else { fromPanel = true; editor(a.copy(), false); }
    }

    /** OK on an alarm: a short list of what can be done with it. */
    private void actions(Alarms.Alarm a) {
        String[] items = {a.enabled ? L.t("Alarmı kapat", "Turn off") : L.t("Alarmı aç", "Turn on"),
                L.t("Düzenle", "Edit"), L.t("Klonla", "Clone"), L.t("Sil", "Delete")};
        Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(a.time() + "   ·   " + a.daysText())
                .setItems(items, (d, w) -> {
                    if (w == 0) { Alarms.toggle(this, a.id, !a.enabled); build("alarm:" + a.id); }
                    else if (w == 1) editor(a.copy(), false);
                    else if (w == 2) cloneAsk(a);
                    else confirm(L.t("Bu alarm silinsin mi?", "Delete this alarm?"), () -> { Alarms.remove(this, a.id); build("alarm:new"); });
                }).show());
    }

    // ------------------------------------------------------------------ clone
    private static String hm(int minutes) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", (minutes % 1440) / 60, minutes % 60);
    }

    /** Clone: until which time, then every how many minutes (each choice shows how many copies it makes). */
    private void cloneAsk(Alarms.Alarm a) {
        int start = a.hour * 60 + a.minute, def = (start + 30) % 1440;
        TimePickerDialog tp = new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                (v, h, m) -> cloneStep(a, h * 60 + m), def / 60, def % 60, true);
        tp.setTitle(L.t(a.time() + " alarmı hangi saate kadar klonlansın?", "Clone the " + a.time() + " alarm until?"));
        tp.show();
    }

    private void cloneStep(Alarms.Alarm a, int end) {
        if (end == a.hour * 60 + a.minute) { toast(L.t("Bitiş saati alarmla aynı", "The end is the alarm's own time")); return; }
        final int[] steps = {5, 10, 15};
        String[] names = new String[steps.length];
        for (int i = 0; i < steps.length; i++) {
            int n = Alarms.clonePreview(this, a, end, steps[i]);
            names[i] = L.t(steps[i] + " dakikada bir   ·   " + n + " kopya", "Every " + steps[i] + " min   ·   " + n + (n == 1 ? " copy" : " copies"));
        }
        Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t(a.time() + " – " + hm(end) + " arası, aynı ayarlarla", a.time() + " – " + hm(end) + ", same settings"))
                .setItems(names, (d, w) -> {
                    int n = Alarms.cloneRange(this, a.id, end, steps[w]);
                    int span = ((end - (a.hour * 60 + a.minute)) + 1440) % 1440;
                    toast(n == 0 ? (span < steps[w]
                                    ? L.t("Yeni kopya yok: aralık " + steps[w] + " dakikadan kısa", "No new copies: the range is shorter than " + steps[w] + " min")
                                    : L.t("Yeni kopya yok: bu saatlerde zaten alarm var", "No new copies: those times already have alarms"))
                            : L.t(n + " kopya eklendi", n + (n == 1 ? " copy added" : " copies added")));
                    build("alarm:" + a.id);
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
    }

    // ------------------------------------------------------------------ alarm editor
    /** Non-null while the alarm editor page is shown (a working copy; saved only with "Set alarm" / "Save"). */
    private Alarms.Alarm editing;
    private boolean editingNew, fromPanel;
    /** Where the wake-up sound comes from: 0 YouTube link, 1 YouTube Music link, 2 one of the saved music lists. */
    private int editSrc;
    private static final int[] EVERY = {5, 10, 15};

    private void newAlarm() {
        Alarms.Alarm x = new Alarms.Alarm();
        x.hour = 7;
        x.minute = 0;
        x.volume = 40;
        x.repeatEvery = 5;
        editor(x, true);
    }

    private void editor(Alarms.Alarm x, boolean isNew) {
        editing = x;
        editingNew = isNew;
        if (x.repeatEvery <= 0) x.repeatEvery = 5;
        editSrc = x.url.contains("music.youtube.com") ? 1 : 0;
        for (MusicLists.Item it : MusicLists.all(this)) if (it.url.equals(x.url)) editSrc = 2;
        showEditor("edit:time");
    }

    private void showEditor(String focusTag) {
        final Alarms.Alarm x = editing;
        showRail(false);
        list.removeAllViews();
        rowPages.clear();
        TextView title = Ui.text(this, Ui.sans700, 64, 0xFFF6F4EF);
        title.setText(editingNew ? L.t("Yeni alarm", "New alarm") : L.t("Alarmı düzenle", "Edit alarm"));
        list.addView(title);
        TextView sub = Ui.text(this, Ui.sans500, 22, 0xFFDEDEE2);
        sub.setText(L.t("OK: değiştir   ·   Sol / Sağ: ayarla   ·   Geri: vazgeç", "OK: change   ·   Left / Right: adjust   ·   Back: cancel"));
        sub.setPadding(0, Ui.px(12), 0, Ui.px(10));
        list.addView(sub);

        heading(L.t("Zaman", "Time"));
        LinearLayout time = row("edit:time", L.t("Saat", "Time"), L.t("OK: saat seç   ·   Sol / Sağ: 5 dakika", "OK: pick a time   ·   Left / Right: 5 minutes"), x.time());
        stepper(time, x.time(), d -> {
            int t = ((x.hour * 60 + x.minute + d * 5) % 1440 + 1440) % 1440;
            x.hour = t / 60;
            x.minute = t % 60;
        });
        time.setOnClickListener(v -> new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, (tp, h, m) -> {
            x.hour = h;
            x.minute = m;
            showEditor("edit:time");
        }, x.hour, x.minute, true).show());
        list.addView(time);

        LinearLayout days = row("edit:days", L.t("Günler", "Days"), L.t("Hiçbiri seçilmezse bir kez çalar", "With no day picked it rings once"), x.daysText());
        days.setOnClickListener(v -> {
            String[] names = {L.t("Pazartesi", "Monday"), L.t("Salı", "Tuesday"), L.t("Çarşamba", "Wednesday"), L.t("Perşembe", "Thursday"),
                    L.t("Cuma", "Friday"), L.t("Cumartesi", "Saturday"), L.t("Pazar", "Sunday")};
            boolean[] picked = new boolean[7];
            for (int i = 0; i < 7; i++) picked[i] = (x.days & (1 << i)) != 0;
            Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Hangi günler?", "Which days?"))
                    .setMultiChoiceItems(names, picked, (d, w, on) -> picked[w] = on)
                    .setPositiveButton(L.t("Tamam", "OK"), (d, w) -> {
                        x.days = 0;
                        for (int i = 0; i < 7; i++) if (picked[i]) x.days |= 1 << i;
                        showEditor("edit:days");
                    })
                    .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
        });
        list.addView(days);

        heading(L.t("Uyandıran ses", "Wake-up sound"));
        final List<MusicLists.Item> lists = MusicLists.all(this);
        final String[] srcNames = {"YouTube", "YouTube Music", L.t("Müzik listelerim", "My music lists")};
        LinearLayout src = row("edit:src", L.t("Kaynak", "Source"),
                editSrc == 1 ? (Alarms.installed(this, Alarms.YT_MUSIC) ? L.t("YouTube Music uygulamasında açılır", "Opens in the YouTube Music app")
                        : L.t("YouTube Music yüklü değil: şarkı YouTube'da açılır", "YouTube Music is not installed: the song opens in YouTube"))
                        : editSrc == 2 ? L.t("Kayıtlı listeden çalar, Sedir'in müzik çalarında", "Plays a saved list in Sedir's music player")
                        : L.t("Şarkı ya da canlı yayın YouTube'da açılır", "The song or live stream opens in YouTube"),
                srcNames[editSrc]);
        src.setOnClickListener(v -> {
            int n = lists.isEmpty() ? 2 : 3;
            String[] names = java.util.Arrays.copyOf(srcNames, n);
            Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Ne ile uyanmak istersiniz?", "Wake up to?"))
                    .setSingleChoiceItems(names, Math.min(editSrc, n - 1), (d, w) -> {
                        d.dismiss();
                        setSource(w, lists);
                        showEditor(w == 2 ? "edit:list" : "edit:search");
                    }).show());
        });
        list.addView(src);

        if (editSrc == 2) {
            String name = "";
            int cur = 0;
            for (int i = 0; i < lists.size(); i++) if (lists.get(i).url.equals(x.url)) { name = lists.get(i).title; cur = i; }
            LinearLayout pick = row("edit:list", L.t("Liste", "List"), L.t("Listeler Ayarlar › Müzik listeleri'nden eklenir", "Add lists under Settings › Music lists"),
                    name.isEmpty() ? L.t("Seçin", "Choose") : name);
            final int fcur = cur;
            pick.setOnClickListener(v -> {
                String[] names = new String[lists.size()];
                for (int i = 0; i < names.length; i++) names[i] = lists.get(i).title;
                Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(L.t("Hangi liste?", "Which list?"))
                        .setSingleChoiceItems(names, fcur, (d, w) -> {
                            d.dismiss();
                            x.url = lists.get(w).url;
                            x.title = lists.get(w).title;
                            showEditor("edit:list");
                        }).show());
            });
            list.addView(pick);
        } else {
            final boolean music = editSrc == 1;
            songControls(x);
            String hint = x.title.isEmpty() ? L.t("Şarkının ya da canlı yayının adresi", "Address of a song or live stream") : x.title;
            LinearLayout link = row("edit:url", music ? L.t("YouTube Music bağlantısı", "YouTube Music link") : L.t("YouTube bağlantısı", "YouTube link"),
                    hint, x.url.isEmpty() ? L.t("Boş", "Empty") : x.url.replaceFirst("^https?://(www\\.)?", ""));
            link.setOnClickListener(v -> ask(music ? L.t("YouTube Music bağlantısı", "YouTube Music link") : L.t("YouTube bağlantısı", "YouTube link"),
                    L.t("YouTube ya da YouTube Music'teki şarkının bağlantısı", "Link to the song on YouTube or YouTube Music"),
                    x.url.isEmpty() ? (music ? "https://music.youtube.com/watch?v=" : "https://youtu.be/") : x.url, false, url -> {
                        if (!url.startsWith("http") || url.endsWith("youtu.be/") || url.endsWith("v=")) { toast(L.t("Bağlantı geçersiz", "Invalid link")); return; }
                        x.url = music ? AlarmPlan.musicUrl(url) : AlarmPlan.youtubeUrl(url);
                        x.title = "";
                        showEditor("edit:url");
                        fetchTitle(x);
                    }));
            list.addView(link);
        }

        LinearLayout vol = row("edit:vol", L.t("Ses seviyesi", "Volume"), L.t("Sol / Sağ: %5", "Left / Right: 5%"), "%" + x.volume);
        stepper(vol, "%" + x.volume, d -> x.volume = Math.max(5, Math.min(100, x.volume + d * 5)));
        vol.setOnClickListener(v -> { x.volume = x.volume >= 100 ? 5 : x.volume + 5; showEditor("edit:vol"); });
        list.addView(vol);

        LinearLayout fade = row("edit:fade", L.t("Yavaşça yükselsin", "Rise gently"),
                x.brief ? L.t("Sabah özeti açıkken ses doğrudan seçilen seviyede başlar", "With the morning brief on, it starts at the chosen volume")
                        : L.t("Ses 1'den seçilen seviyeye yaklaşık 40 saniyede çıkar", "Volume climbs from 1 to the chosen level in about 40 seconds"),
                onOff(x.fade));
        fade.setOnClickListener(v -> { x.fade = !x.fade; showEditor("edit:fade"); });
        list.addView(fade);

        LinearLayout brief = row("edit:brief", L.t("Sabah özeti", "Morning brief"),
                L.t("Müzikten önce hava durumu ve günün kısa sesli özeti", "A short spoken summary of the weather and the day before the music"), onOff(x.brief));
        brief.setOnClickListener(v -> { x.brief = !x.brief; showEditor("edit:brief"); });
        list.addView(brief);

        heading(L.t("Tekrar", "Repeat"));
        LinearLayout rep = row("edit:rep", L.t("Susturulmazsa yeniden çal", "Ring again if not silenced"),
                L.t("Kumandaya dokunduğunuzda ya da Sedir'e döndüğünüzde tekrarlar durur", "Repeats stop once you press a key on the remote or go back to Sedir"),
                repText(x.repeatCount));
        stepper(rep, repText(x.repeatCount), d -> x.repeatCount = Math.max(0, Math.min(5, x.repeatCount + d)));
        rep.setOnClickListener(v -> { x.repeatCount = x.repeatCount >= 5 ? 0 : x.repeatCount + 1; showEditor("edit:rep"); });
        list.addView(rep);
        if (x.repeatCount > 0) {
            LinearLayout every = row("edit:every", L.t("Tekrar aralığı", "Repeat every"), L.t("5, 10 ya da 15 dakika", "5, 10 or 15 minutes"), L.t(x.repeatEvery + " dk", x.repeatEvery + " min"));
            stepper(every, L.t(x.repeatEvery + " dk", x.repeatEvery + " min"), d -> {
                int i = 0;
                for (int k = 0; k < EVERY.length; k++) if (EVERY[k] == x.repeatEvery) i = k;
                x.repeatEvery = EVERY[Math.max(0, Math.min(EVERY.length - 1, i + d))];
            });
            every.setOnClickListener(v -> {
                int i = 0;
                for (int k = 0; k < EVERY.length; k++) if (EVERY[k] == x.repeatEvery) i = k;
                x.repeatEvery = EVERY[(i + 1) % EVERY.length];
                showEditor("edit:every");
            });
            list.addView(every);
        }

        heading(" ");
        String summary = x.time() + "   ·   " + x.daysText() + (x.title.isEmpty() ? "" : "   ·   " + x.title)
                + (x.repeatText().isEmpty() ? "" : "   ·   " + x.repeatText());
        LinearLayout save = row("edit:save", editingNew ? L.t("Alarmı kur", "Set alarm") : L.t("Kaydet", "Save"), summary, "›");
        save.setOnClickListener(v -> saveEditor());
        list.addView(save);
        LinearLayout cancel = row("edit:cancel", L.t("Vazgeç", "Cancel"), L.t("Hiçbir şey değişmez", "Nothing changes"), "");
        cancel.setOnClickListener(v -> closeEditor());
        list.addView(cancel);

        View f = list.findViewWithTag(focusTag);
        if (f == null) f = time;
        f.requestFocus();
    }

    private static String repText(int n) { return n <= 0 ? L.t("Kapalı", "Off") : L.t(n + " kez", n + "×"); }

    private interface Step { void by(int d); }

    /** Left / Right on an editor row change its value; the arrows show while it is focused. */
    private void stepper(LinearLayout r, String value, Step step) {
        r.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            step.by(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            showEditor((String) r.getTag());
            return true;
        });
        r.setOnFocusChangeListener(chain(r.getOnFocusChangeListener(), has -> valueOf(r).setText(has ? "‹  " + value + "  ›" : value)));
    }

    private void setSource(int w, List<MusicLists.Item> lists) {
        Alarms.Alarm x = editing;
        if (w == editSrc) return;
        if (w == 2) {
            x.url = lists.get(0).url;
            x.title = lists.get(0).title;
        } else if (editSrc == 2) {   // a list is not a song: ask for a link
            x.url = "";
            x.title = "";
        } else if (!x.url.isEmpty()) {
            x.url = w == 1 ? AlarmPlan.musicUrl(x.url) : AlarmPlan.youtubeUrl(x.url);
        }
        editSrc = w;
    }

    private android.content.SharedPreferences audioPrefs() {
        return getSharedPreferences("alarmAudio", MODE_PRIVATE);
    }

    private AlertDialog.Builder audioDialog(String title) {
        return new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title);
    }

    private void audioRow(String key, String label, String help, Runnable run) {
        LinearLayout v = row("edit:" + key, label, help, "›");
        v.setOnClickListener(view -> run.run());
        list.addView(v);
    }

    private void songControls(Alarms.Alarm x) {
        String service = editSrc == 1 ? "YouTube Music" : "YouTube";
        audioRow("search", L.t(editSrc == 1 ? "YouTube Music’te ara" : "YouTube’da ara", "Search " + service),
                L.t("Şarkı, sanatçı veya canlı yayın", "Song, artist or live stream"), () -> queryBox(""));
        audioRow("voice", L.t("Sesli ara", "Voice search"),
                L.t("Kumanda veya telefon mikrofonuyla", "Use the remote or phone microphone"), this::voiceSearch);
        audioRow("favorites", L.t("Favorilerim", "Favorites"),
                L.t("Kayıtlı alarm sesleri", "Your saved alarm sounds"), this::favoriteList);
        if (Yt.idOf(x.url) == null) return;
        audioRow("preview", L.t("Önizle", "Preview"), x.title.isEmpty() ? service : x.title, () -> preview(x.url));
        boolean starred = favorites().has(x.url);
        audioRow("star", starred ? L.t("Favorilerden çıkar", "Remove from favorites") : L.t("Favorilere ekle", "Add to favorites"),
                x.title, () -> {
                    JSONObject items = favorites();
                    try {
                        if (items.has(x.url)) items.remove(x.url);
                        else items.put(x.url, x.title.isEmpty() ? x.url : x.title);
                        audioPrefs().edit().putString("stars", items.toString()).apply();
                        showEditor("edit:star");
                    } catch (Exception ignored) { toast(L.t("Kaydedilemedi", "Could not save")); }
                });
    }

    private JSONObject favorites() {
        try { return new JSONObject(audioPrefs().getString("stars", "{}")); }
        catch (Exception ignored) { return new JSONObject(); }
    }

    private void favoriteList() {
        JSONObject f = favorites();
        if (f.length() == 0) { toast(L.t("Bir şarkı seçip Favorilere ekle’ye basın", "Select a song and choose Add to favorites")); return; }
        JSONArray keys = f.names();
        String[] titles = new String[keys.length()];
        for (int i = 0; i < titles.length; i++) titles[i] = f.optString(keys.optString(i));
        Access.dialog(audioDialog(L.t("Favorilerim", "Favorites")).setItems(titles, (d,i) -> {
            String url = keys.optString(i);
            chooseSong(url, titles[i].equals(url) ? "" : titles[i], url.contains("music.youtube.com"));
        }).show());
    }

    private void chooseSong(String url, String title, boolean music) {
        String id = Yt.idOf(url);
        if (editing == null || id == null) return;
        editSrc = music ? 1 : 0;
        editing.url = (music ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=") + id;
        editing.title = title == null ? "" : title;
        showEditor("edit:preview");
        if (editing.title.isEmpty()) fetchTitle(editing);
    }

    private void preview(String url) {
        String id = Yt.idOf(url);
        if (id == null) return;
        boolean music = url.contains("music.youtube.com") && Alarms.installed(this, Alarms.YT_MUSIC);
        Intent play = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                (music ? "https://music.youtube.com/watch?v=" : "https://www.youtube.com/watch?v=") + id));
        try { startActivity(play.setPackage(music ? Alarms.YT_MUSIC : Alarms.YT)); }
        catch (RuntimeException ignored) { toast(L.t("YouTube açılamadı", "Could not open YouTube")); }
    }

    private void voiceSearch() {
        try {
            startActivityForResult(new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, L.t("Şarkı veya sanatçı", "Song or artist")), 9173);
        } catch (android.content.ActivityNotFoundException | SecurityException e) { queryBox(L.t(
                "Klavyenin mikrofonunu kullanın.",
                "Use the keyboard microphone.")); }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == 731 || code == 732) {
            if (result == RESULT_OK) finish();
            return;
        }
        if (code != 9173 || result != RESULT_OK || data == null || editing == null) return;
        List<String> words = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (words != null && !words.isEmpty()) searchSongs(words.get(0));
    }

    private void queryBox(String help) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(L.t("Şarkı veya sanatçı", "Song or artist"));
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        AlertDialog.Builder b = audioDialog(editSrc == 1 ? "YouTube Music" : "YouTube");
        if (!help.isEmpty()) b.setMessage(help);
        AlertDialog dialog = b.setView(ScanKeys.wrap(this, input, input, false)).setPositiveButton(L.t("Ara", "Search"), (d,w) -> searchSongs(input.getText().toString()))
                .setNegativeButton(android.R.string.cancel,null).create();
        input.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH && action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            dialog.dismiss();
            searchSongs(input.getText().toString());
            return true;
        });
        dialog.show(); Access.dialog(dialog);
        input.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }

    private void searchSongs(String text) {
        String q = text.trim();
        if (q.isEmpty()) { toast(L.t("Arama sözcüğü girin", "Enter a search term")); return; }
        final Alarms.Alarm draft = editing;
        final boolean music = editSrc == 1;
        AlertDialog progress = Access.dialog(audioDialog(L.t("Aranıyor…", "Searching…")).setMessage(q)
                .setNegativeButton(android.R.string.cancel,null).show());
        new Thread(() -> {
            java.util.ArrayList<Yt.Track> results = new java.util.ArrayList<>();
            boolean failed = false;
            try {
                for (Yt.Track t : music ? Yt.search(q) : Yt.videoSearch(q)) {
                    if (Yt.idOf(t.url) != null) results.add(t);
                    if (results.size() == 18) break;
                }
            } catch (Exception e) { failed = true; android.util.Log.w("AlarmSearch", e.getClass().getSimpleName()); }
            final boolean error = failed;
            main.post(() -> {
                if (isFinishing() || isDestroyed() || !progress.isShowing() || editing != draft) return;
                progress.dismiss();
                if (results.isEmpty()) {
                    Access.dialog(audioDialog(error ? L.t("Arama yapılamadı", "Search unavailable") : L.t("Sonuç yok", "No results"))
                        .setMessage(L.t("Başka bir arama deneyin.", "Try another search."))
                        .setPositiveButton(L.t("Tekrar ara", "Search again"), (d,i) -> queryBox(""))
                        .setNegativeButton(L.t("Kapat", "Close"), null).show());
                    return;
                }
                String[] options = new String[results.size()];
                for (int i=0; i<options.length; i++) {
                    Yt.Track t = results.get(i);
                    options[i] = t.title + (t.artist.isEmpty() ? "" : "  ·  " + t.artist);
                }
                Access.dialog(audioDialog(q).setItems(options, (d,i) -> {
                    Yt.Track t = results.get(i);
                    chooseSong(t.url, t.title, music);
                }).show());
            });
        }, "alarm-search").start();
    }

    private void fetchTitle(Alarms.Alarm x) {
        final String url = x.url;
        new Thread(() -> {
            String t = Alarms.titleOf(AlarmPlan.youtubeUrl(url));
            main.post(() -> {
                if (editing != x || !url.equals(x.url) || t == null || t.isEmpty()) return;
                x.title = t;
                View f = getCurrentFocus();
                showEditor(f == null ? "edit:url" : (String) f.getTag());
            });
        }, "alarm-title").start();
    }

    /** True from "Set alarm" until the save thread finishes: a second OK or Back must not save the alarm twice. */
    private boolean saving;

    private void saveEditor() {
        if (saving || editing == null) return;
        final Alarms.Alarm x = editing.copy();   // the save thread gets its own copy; the page cannot change it mid-save
        if (x.url.isEmpty()) {
            toast(editSrc == 2 ? L.t("Önce bir liste seçin", "Pick a list first") : L.t("Önce bir şarkı seçin", "Choose a song first"));
            View f = list.findViewWithTag(editSrc == 2 ? "edit:list" : "edit:search");
            if (f != null) f.requestFocus();
            return;
        }
        final boolean isNew = editingNew;
        final int src = editSrc;
        saving = true;
        if (x.title.isEmpty()) toast(L.t("Kaydediliyor…", "Saving…"));   // the title lookup can take a few seconds
        new Thread(() -> {
            if (x.title.isEmpty()) {
                String t = Alarms.titleOf(AlarmPlan.youtubeUrl(x.url));
                x.title = t == null || t.isEmpty() ? (src == 1 ? "YouTube Music" : "YouTube") : t;
            }
            x.enabled = true;
            if (isNew) Alarms.add(this, x);
            else Alarms.update(this, x);
            main.post(() -> {
                saving = false;
                editing = x;   // closeEditor returns focus to the saved alarm's row (it now has its id)
                toast(isNew ? L.t("Alarm kuruldu", "Alarm set") : L.t("Alarm kaydedildi", "Alarm saved"));
                closeEditor();
            });
        }, "alarm-save").start();
    }

    /** Leaves the editor: back to the alarm panel if it was opened from there, else to the alarm's row. */
    private void closeEditor() {
        Alarms.Alarm x = editing;
        editing = null;
        if (fromPanel) { finish(); return; }
        build(x == null || x.id <= 0 ? "alarm:new" : "alarm:" + x.id);
    }

    // ------------------------------------------------------------------ music lists
    private void musicLists() {
        heading(L.t("Müzik listeleri", "Music lists"));
        List<MusicLists.Item> l = MusicLists.all(this);
        for (int i = 0; i < l.size(); i++) {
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

    private void about() {
        LinearLayout sys = row("system", L.t("Android TV ayarları", "Android TV settings"), L.t("Ağ, ses, ekran, uygulamalar", "Network, sound, display, apps"), "›");
        sys.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
        });
        list.addView(sys);
        list.addView(backupRow());
        heading(L.t("Sedir hakkında", "About Sedir"));
        String ver = "";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        LinearLayout r = row("about", "Sedir Launcher " + ver, L.t("Beta · Lisans ve kaynak kodu (GPL-3.0) · github.com/egemenbaki1/sedir",
                "Beta · Licence and source (GPL-3.0) · github.com/egemenbaki1/sedir"), "");
        list.addView(r);
        list.addView(diagRow());
        document("privacy", L.t("Gizlilik", "Privacy"));
        document("terms", L.t("Kullanım koşulları", "Terms of use"));
        document("licenses", L.t("Lisanslar", "Licenses"));
    }

    /** Diagnostics for a problem report: the text and a QR code for the phone. Nothing is sent. */
    private View diagRow() {
        long at = Diag.lastCrashAt(this);
        LinearLayout r = row("diag", L.t("Tanılama bilgisi", "Diagnostics"),
                L.t("Sorun bildirmek için sürüm, cihaz, bellek ve son çökme; telefonla QR'ı tara. Hesap ve ağ bilgisi yazılmaz, hiçbir şey gönderilmez",
                        "For a problem report: version, device, memory and the last crash; scan the QR with a phone. No account or network details, nothing is sent"),
                at == 0 ? L.t("Çökme yok", "No crash") : new java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(at)));
        r.setOnClickListener(v -> {
            String text = Diag.report(this);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.HORIZONTAL);
            page.setPadding(Ui.px(36), Ui.px(18), Ui.px(36), Ui.px(24));
            android.widget.ImageView qr = new android.widget.ImageView(this);
            int side = Ui.px(380);
            try {
                java.util.Map<com.google.zxing.EncodeHintType, Object> hints = new java.util.EnumMap<>(com.google.zxing.EncodeHintType.class);
                hints.put(com.google.zxing.EncodeHintType.CHARACTER_SET, "UTF-8");
                hints.put(com.google.zxing.EncodeHintType.MARGIN, 2);   // a thin quiet zone: the code itself fills the square
                // one pixel per module, then scaled up unfiltered: whole-pixel scaling inside zxing would leave a wide white border
                com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter().encode(Diag.forQr(text), com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, hints);
                int n = m.getWidth();
                int[] px = new int[n * n];
                for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) px[y * n + x] = m.get(x, y) ? 0xff000000 : 0xffffffff;
                qr.setImageBitmap(android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888), side, side, false));
            } catch (Exception ex) {
                android.util.Log.w("SedirHome", "diagnostics QR", ex);
            }
            page.addView(qr, new LinearLayout.LayoutParams(side, side));
            TextView body = Ui.text(this, Ui.sans500, 17, 0xFFF9F9F9);
            body.setText(text);
            body.setTypeface(android.graphics.Typeface.MONOSPACE);
            body.setPadding(Ui.px(30), 0, 0, 0);
            android.widget.ScrollView scroll = new android.widget.ScrollView(this);
            scroll.addView(body);
            scroll.setFocusable(true);
            page.addView(scroll, new LinearLayout.LayoutParams(0, Ui.px(560), 1f));
            Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Tanılama bilgisi", "Diagnostics")).setView(page).setPositiveButton(L.t("Kapat", "Close"), null).show());
            scroll.requestFocus();
        });
        return r;
    }

    private void document(String id, String title) {
        View entry = row("legal:" + id, title, "", "›");
        entry.setOnClickListener(v -> {
            String file = id + ("licenses".equals(id) ? "" : L.tr() ? "_tr" : "_en") + ".html";
            try (java.io.BufferedReader in = new java.io.BufferedReader(
                    new java.io.InputStreamReader(getAssets().open(file), java.nio.charset.StandardCharsets.UTF_8))) {
                StringBuilder html = new StringBuilder();
                String line;
                while ((line = in.readLine()) != null) html.append(line).append('\n');
                TextView body = Ui.text(this, Ui.sans500, 24, 0xFFF9F9F9);
                body.setText(android.text.Html.fromHtml(html.toString(), android.text.Html.FROM_HTML_MODE_COMPACT));
                body.setPadding(Ui.px(36), Ui.px(18), Ui.px(36), Ui.px(36));
                android.widget.ScrollView page = new android.widget.ScrollView(this);
                page.addView(body);
                page.setFocusable(true);
                AlertDialog dlg = Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(title).setView(page).setPositiveButton(L.t("Kapat", "Close"), null).show());
                page.requestFocus();
            } catch (java.io.IOException ex) {
                android.util.Log.e("SedirHome", "Missing document " + file, ex);
            }
        });
        list.addView(entry);
    }

    // ------------------------------------------------------------------ dialogs
    private interface Got { void text(String s); }

    private void ask(String title, String hint, String value, boolean secret, Got got) {
        EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setHint(title);
        in.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (value != null) { in.setText(value); in.setSelection(value.length()); }
        FrameLayout box = new FrameLayout(this);
        box.setPadding(Ui.px(40), Ui.px(10), Ui.px(40), 0);
        box.addView(in);
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title).setView(ScanKeys.wrap(this, box, in, false))
                .setPositiveButton(L.t("Kaydet", "Save"), (d, w) -> got.text(in.getText().toString().trim()))
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null);
        if (hint != null && !hint.isEmpty()) b.setMessage(hint);
        Access.dialog(b.show());
    }

    private void confirm(String q, Runnable yes) {
        Access.dialog(new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setMessage(q)
                .setPositiveButton(L.t("Sil", "Delete"), (d, w) -> yes.run())
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null).show());
    }

    private void toast(String s) { Access.toast(this, s, Toast.LENGTH_SHORT); }

    @Override
    public void onBackPressed() {
        if (saving) return;   // let the save finish; it closes the editor itself
        if (editing != null) { closeEditor(); return; }
        if (railScroll.isShown() && !railScroll.hasFocus()) {
            pageButtons.get(activePage).requestFocus();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU) {
            View f = getCurrentFocus();
            if (f != null && f.isLongClickable()) return f.performLongClick();
        }
        return super.onKeyDown(code, e);
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (Access.key(this, e)) return true;
        return super.dispatchKeyEvent(e);
    }
}
