package app.sedir.home;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import static app.sedir.home.L.t;
import static app.sedir.home.Ui.px;

/** Remote-first, in-place setup. The actual home screen behind the sheet is the preview. */
@android.annotation.SuppressLint("ViewConstructor") // Created only by MainActivity, never inflated from XML.
final class SetupWizard extends FrameLayout {
    private static final int GOLD = 0xFFF1D3A4, WHITE = 0xFFFAF7F1, MUTED = 0xFFCFCDD1;
    private final MainActivity home;
    private final SetupDraft draft;
    private final boolean personal;
    private final LinearLayout sheet;
    private final Runnable update = this::preview;
    private TextView choice;
    /** The last step, the Home key test: not yet pressed, Sedir opened, the TV's own home opened, or away to fix it. */
    private enum HomeTest { WAITING, OK, MISSED, FIXING }
    private HomeTest homeTest = HomeTest.WAITING;
    private boolean retry;   // back from fixing: ask for Home again
    /** With Sedir's Google client in the build, a "link your YouTube" step comes before the Home key test. */
    private final int YT_STEP = YouTubeAccount.available() ? 3 : -1, HOME_STEP = YT_STEP < 0 ? 3 : 4, STEPS = HOME_STEP + 1;

    SetupWizard(MainActivity home, SetupDraft draft, boolean personal) {
        super(home);
        this.home = home;
        this.draft = draft;
        this.personal = personal;
        setClickable(true);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x00000000, 0x13000000, 0x99000000}));
        sheet = new LinearLayout(home);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(px(42), px(40), px(42), px(34));
        sheet.setBackground(Ui.rounded(28, 0xF9121217, 0x38FFFFFF));
        LayoutParams box = new LayoutParams(px(552), -2, Gravity.END | Gravity.CENTER_VERTICAL);
        box.rightMargin = px(80);
        addView(sheet, box);
    }

    private LinearLayout.LayoutParams row(int height, int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, height < 0 ? -2 : px(height));
        lp.topMargin = px(gap);
        return lp;
    }

    private TextView text(String label, int size, int color, int gap) {
        TextView v = Ui.text(home, color == MUTED ? Ui.sans500 : Ui.sans700, size, color);
        v.setShadowLayer(0,0,0,0);
        v.setText(label);
        sheet.addView(v, row(-1, gap));
        return v;
    }

    private TextView button(String label, int gap, Runnable action) {
        TextView v = text(label, 27, WHITE, gap);
        v.setLayoutParams(row(76, gap));
        v.setFocusable(true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(Ui.rounded(14, 0x14FFFFFF, 0x32FFFFFF));
        v.setOnFocusChangeListener((view, focused) -> {
            v.setTextColor(focused ? 0xFF18151A : WHITE);
            v.setBackground(Ui.rounded(14, focused ? GOLD : 0x14FFFFFF, focused ? 0 : 0x32FFFFFF));
        });
        v.setOnClickListener(view -> action.run());
        return v;
    }

    /** The card, for keeping the home screen's own cards out from under it. */
    View sheet() { return sheet; }

    void render() {
        sheet.removeAllViews();
        choice = null;
        int step = draft.step;
        TextView brand = text(t("SEDİR", "SEDIR") + "     /     0" + (step + 1) + "   –   0" + STEPS, 21, GOLD, 0);
        brand.setLetterSpacing(.12f);
        LinearLayout track = new LinearLayout(home);
        sheet.addView(track, row(5, 20));
        for (int i = 0; i < STEPS; i++) {
            View bar = new View(home);
            bar.setBackground(Ui.rounded(3, i <= step ? GOLD : 0x38FFFFFF, 0));
            LinearLayout.LayoutParams seg = new LinearLayout.LayoutParams(0, -1, 1);
            if (i != 0) seg.leftMargin = px(9);
            track.addView(bar, seg);
        }
        if (step == 0 && accessOpen) { renderAccess(); return; }
        if (step == HOME_STEP) { renderHome(); return; }
        if (step == YT_STEP) { renderYouTube(); return; }
        String title = step == 0 ? t("Sedir’e hoş geldin", "Welcome to Sedir")
                : step == 1 ? t("Temanı seç", "Choose a theme") : t("Arka planını seç", "Choose a background");
        text(title, 50, WHITE, 32);
        String hint = step == 0
                ? t("Önce bir tema, sonra arka plan seç. Ana ekranda alt bara geçmek için kumandanda aşağı bas.",
                    "Pick a theme and a background. On the home screen, press Down to reach the bottom bar.")
                : step == 1
                ? t("Sol ve sağ tuşlarıyla temaları dene. Beğendiğin temada OK tuşuna bas.",
                    "Press Left or Right to preview themes. Press OK to keep your choice.")
                : t("Sol ve sağ tuşlarıyla fotoğrafları dene. Beğendiğinde Devam et’i seç.",
                    "Press Left or Right to browse photos. Select Continue when you like one.");
        TextView help = text(hint, 27, MUTED, 14);
        help.setLineSpacing(px(3), 1f);
        if (step > 0) {
            choice = button("", 34, this::next);
            choice.setMaxLines(2);
            choice.setPadding(px(10),0,px(10),0);
            choice.setOnKeyListener((v, key, e) -> {
                if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() % 3 == 0) {
                    int dir = key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                    if (draft.step == 1) draft.changeTheme(dir, ThemePacks.all(home).size());
                    else draft.changeWall(dir, Walls.COUNT, personal);
                    label();
                    removeCallbacks(update);
                    postDelayed(update, 180);
                }
                return true;
            });
            label();
        }
        TextView confirm = button(step == 0 ? t("Başla", "Get started")
                : t("Devam et", "Continue"),
                step == 0 ? 36 : 14, this::next);
        if (step == 0) {   // offered before anything else, so nobody needs a sighted helper to get going
            TextView acc = button("♿  " + t("Erişilebilirlik", "Accessibility") + (Access.anyOn(home) ? "  ✓" : ""), 12, () -> { accessOpen = true; render(); });
            acc.setContentDescription(t("Erişilebilirlik: sesli rehber, büyük odak, tek tuşla tarama, görsel alarm", "Accessibility: spoken guide, large focus, one-key scanning, visual alarm"));
            // Left on the first screen turns on the spoken guide at once: the welcome says so aloud
            confirm.setOnKeyListener((v, key, e) -> {
                if (key != KeyEvent.KEYCODE_DPAD_LEFT) return false;
                if (e.getAction() == KeyEvent.ACTION_UP) { Access.preset(home, Access.VISION, true); Access.speak(home, t("Sesli rehber açıldı. Aşağı ve yukarı tuşlarıyla gezinin, OK ile seçin.", "Spoken guide on. Move with Up and Down, choose with OK."), true); render(); }
                return true;
            });
            if (!welcomed && !Access.talkBack(home)) {   // TalkBack users hear the screen already
                welcomed = true;
                Access.speak(home, t("Sedir'e hoş geldiniz. Sesli rehberi açmak için sol tuşuna basın. Sonra her ekranda Geri tuşunu üç saniye basılı tutarak açıp kapatabilirsiniz.", "Welcome to Sedir. To turn on the spoken guide, press Left. Later, hold Back for three seconds on any screen to turn it on or off."), true);
            }
        }
        button(step == 0 ? t("Kurulumu atla", "Skip setup") : t("Geri", "Back"), 12, this::back);
        if (step == 2) choice.setOnClickListener(v -> confirm.requestFocus());
        (choice == null ? confirm : choice).requestFocus();
    }

    /**
     * The last step proves the one thing a launcher must do: the remote's Home key opens it. Google TV and many
     * Android TV 12+ builds keep their own home screen, and the user would otherwise find out only later.
     */
    private void renderHome() {
        boolean ok = homeTest == HomeTest.OK, missed = homeTest == HomeTest.MISSED;
        text(ok ? t("Home tuşu hazır", "The Home key works") : t("Home tuşunu dene", "Try the Home key"), 50, WHITE, 32);
        TextView help = text(ok ? t("Kumandadaki Home tuşu artık her zaman Sedir’i açacak.", "The Home key on your remote now always opens Sedir.")
                : missed ? t("Home tuşu TV’nin kendi ana ekranını açtı. Home tuşu yardımcısı bunu tek seferde düzeltir.",
                             "Home opened the TV’s own home screen. The Home key helper fixes this once and for all.")
                : retry ? t("Şimdi kumandanda Home tuşuna yeniden bas.", "Now press Home on your remote again.")
                : t("Kumandanda Home tuşuna bas. Sedir yeniden açılırsa her şey hazır.", "Press Home on your remote. If Sedir comes back, you are all set."),
                27, MUTED, 14);
        help.setLineSpacing(px(3), 1f);
        TextView state = text(ok ? "✓  " + t("Sedir açıldı", "Sedir opened")
                : missed ? "✕  " + t("TV’nin ana ekranı açıldı", "The TV’s home screen opened")
                : "⌂  " + t("Home tuşu bekleniyor…", "Waiting for Home…"), 30, ok ? 0xFF8FE3A8 : missed ? 0xFFFF9E8A : GOLD, 30);
        state.setGravity(Gravity.CENTER);
        if (!ok && !missed) state.animate().alpha(.45f).setDuration(900).withEndAction(new Runnable() {
            @Override public void run() {   // a slow breath while waiting
                if (!state.isAttachedToWindow() || homeTest == HomeTest.OK || homeTest == HomeTest.MISSED) { state.setAlpha(1f); return; }
                state.animate().alpha(state.getAlpha() < .7f ? 1f : .45f).setDuration(900).withEndAction(this).start();
            }
        }).start();
        TextView first;
        if (ok) first = button(t("Kaydet ve başla", "Save and start"), 34, this::next);
        else {
            boolean fixable = missed || retry;   // offered once Home is shown not to work
            first = fixable ? button(t("Home tuşunu düzelt", "Fix the Home key"), 34, () -> { homeTest = HomeTest.FIXING; HomeRole.fix(home); }) : null;
            TextView later = button(t("Şimdilik atla", "Skip for now"), fixable ? 12 : 34, () -> home.finishSetup(draft, true));
            if (first == null) first = later;
        }
        button(t("Geri", "Back"), 12, this::back);
        first.requestFocus();
    }

    /** Optional: link the YouTube account so its own lists show in the home screen's window. */
    private void renderYouTube() {
        boolean in = YouTubeAccount.signedIn(home);
        text(t("YouTube hesabını bağla", "Link your YouTube"), 50, WHITE, 32);
        TextView help = text(t("Kendi YouTube ve YouTube Music listelerin ana ekrandaki pencerede çıksın. Telefondan onaylarsın; Sedir yalnızca listeleri okur.",
                        "Your own YouTube and YouTube Music playlists in the home screen's window. You approve on your phone; Sedir only reads the lists."),
                27, MUTED, 14);
        help.setLineSpacing(px(3), 1f);
        if (in) {
            String who = YouTubeAccount.name(home);
            TextView state = text("✓  " + (who.isEmpty() ? t("Bağlandı", "Linked") : who), 30, 0xFF8FE3A8, 30);
            state.setGravity(Gravity.CENTER);
        }
        TextView first = in ? button(t("Devam", "Continue"), 34, this::next)
                : button(t("Bağla", "Link"), 34, () -> home.startActivity(new android.content.Intent(home, MediaActivity.class).putExtra("signin", true)));
        if (!in) button(t("Şimdi değil", "Not now"), 12, this::next);
        button(t("Geri", "Back"), 12, this::back);
        first.requestFocus();
    }

    private boolean accessOpen, welcomed;

    /** The first screen's accessibility choices: three kinds of help, each one press, each read aloud. */
    private void renderAccess() {
        text(t("Erişilebilirlik", "Accessibility"), 50, WHITE, 32);
        TextView help = text(t("İhtiyacınız olanı açın; hepsi sonra Ayarlar › Erişilebilirlik'te tek tek değişir.",
                "Turn on what you need; each can be changed later in Settings › Accessibility."), 27, MUTED, 14);
        help.setLineSpacing(px(3), 1f);
        TextView first = presetButton(Access.VISION, t("Görme", "Sight"), t("sesli rehber, odak büyüteci, kalın çerçeve", "spoken guide, focus lens, bold ring"), 30);
        presetButton(Access.MOTOR, t("Hareket", "Movement"), t("tek tuşla tarama, tuş yavaşlatma", "one-key scanning, key slowdown"), 12);
        presetButton(Access.HEARING, t("İşitme", "Hearing"), t("görsel alarm", "visual alarm"), 12);
        button(t("Tamam", "Done"), 24, () -> { accessOpen = false; render(); });
        first.requestFocus();
    }

    private TextView presetButton(int kind, String name, String what, int gap) {
        boolean on = Access.preset(home, kind);
        TextView b = button((on ? "✓  " : "") + name + "  ·  " + what, gap, () -> {
            boolean now = !Access.preset(home, kind);
            Access.preset(home, kind, now);
            Access.speak(home, name + ", " + (now ? t("açık", "on") : t("kapalı", "off")), true);
            render();
            View again = findViewWithTag("preset" + kind);
            if (again != null) again.requestFocus();
        });
        b.setTag("preset" + kind);
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px(24));
        b.setContentDescription(name + ", " + what + ", " + (on ? t("açık", "on") : t("kapalı", "off")));
        return b;
    }

    /** Home reached Sedir while the test was waiting. */
    void homePressed() {
        if (draft.step != HOME_STEP || homeTest == HomeTest.OK) return;
        homeTest = HomeTest.OK;
        render();
        postDelayed(() -> { if (isAttachedToWindow() && homeTest == HomeTest.OK && draft.step == HOME_STEP) next(); }, 2200);
    }

    /** Sedir left the front during the test: Home went to the TV's own home, unless the user went to fix it. */
    void leftHome() {
        if (draft.step == HOME_STEP && homeTest == HomeTest.WAITING) homeTest = HomeTest.MISSED;
    }

    /** Back in front: show what happened. */
    void cameBack() {
        if (draft.step == YT_STEP) { render(); return; }   // back from the sign-in card: show the account, or the choice again
        if (draft.step != HOME_STEP) return;
        if (homeTest == HomeTest.FIXING) { homeTest = HomeTest.WAITING; retry = true; }
        render();
    }

    private void label() {
        String name = draft.step == 1 ? ThemePacks.all(home).get(draft.theme).name()
                : draft.wall == -1 ? t("Temanın arka planı", "Theme background")
                : draft.wall == MainActivity.CUSTOM_INDEX ? t("Kendi fotoğrafın", "Your photo") : Walls.NAMES[draft.wall];
        choice.setText(String.format(L.locale(), "‹    %s    ›", name));
    }

    private void preview() { home.setupPreview(draft.theme, draft.wall); }

    private void next() {
        removeCallbacks(update);
        if (draft.step == HOME_STEP) {
            home.finishSetup(draft, true);
            return;
        }
        preview();
        draft.step++;
        if (draft.step == HOME_STEP) { homeTest = HomeTest.WAITING; retry = false; }
        render();
    }

    void back() {
        removeCallbacks(update);
        if (draft.step == 0 && accessOpen) { accessOpen = false; render(); return; }
        if (draft.step == 0) {
            home.finishSetup(draft, false);
            return;
        }
        draft.step--;
        if (draft.step == 0) home.setupPreview(draft.originalTheme, draft.originalWall);
        else preview();
        render();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(update);
        super.onDetachedFromWindow();
    }
}
