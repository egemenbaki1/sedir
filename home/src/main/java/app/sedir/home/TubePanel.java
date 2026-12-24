package app.sedir.home;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * The Player panel (Oynatıcı): the YouTube mini screen's menu, showing or hiding it, its corner and size, the lists, a link to play, and full screen. MainActivity opens it from the Player feature.
 */
final class TubePanel {
    private final MainActivity home;

    TubePanel(MainActivity home) { this.home = home; }

    LinearLayout panel;
    TextView state;
    final List<Runnable> refreshers = new ArrayList<>();


    /** The window's remote: on/off, sound, play, previous/next, full screen, lists, the YouTube page and app, a link. */
    void open() {
        if (panel != null) return;
        refreshers.clear();
        panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(panel);
        panel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(home, Ui.head, 24, Ui.INK);
        t.setText(L.t("Mini oynatıcı", "Mini player"));
        panel.addView(t);
        state = Ui.text(home, Ui.sans500, 17, Ui.INK_DIM);
        state.setSingleLine(true);
        state.setEllipsize(android.text.TextUtils.TruncateAt.END);
        state.setMaxWidth(Ui.px(1100));
        panel.addView(state);

        LinearLayout row1 = row(Ui.px(24));
        chip(row1, () -> home.tubeShown() ? L.t("Pencereyi kapat", "Close the window") : L.t("Pencereyi aç", "Open the window"), false, () -> setShown(!home.tubeShown(), null));
        chip(row1, () -> home.tubeShown() && !home.tube.isMuted() ? L.t("Sesi kapat", "Mute") : L.t("Sesi aç", "Sound on"), true, () -> home.tube.act(HomeTube.SOUND));
        chip(row1, () -> L.t("‹ Önceki", "‹ Previous"), true, () -> home.tube.act(HomeTube.PREV));
        chip(row1, () -> home.tubeShown() && home.tube.isPlaying() ? L.t("Durdur", "Pause") : L.t("Oynat", "Play"), true, () -> home.tube.act(HomeTube.PLAY));
        chip(row1, () -> L.t("Sonraki ›", "Next ›"), true, () -> home.tube.act(HomeTube.NEXT));
        chip(row1, () -> L.t("Tam ekran", "Full screen"), true, () -> { close(); home.tube.act(HomeTube.FULL); });
        LinearLayout row2 = row(Ui.px(16));
        chip(row2, () -> L.t("Listelerim", "My lists"), false, () -> {
            close();
            if (home.tubeShown() && home.tube.isAttachedToWindow()) TubeShelf.open(home, home.tube); else home.openMusicPanel();
        });
        chip(row2, () -> L.t("YouTube sayfası", "YouTube page"), false, () -> { close(); home.openMusicPanel(); });
        chip(row2, () -> L.t("YouTube uygulaması", "YouTube app"), false, () -> { close(); home.launchPkg("com.google.android.youtube.tv", "YouTube"); });
        chip(row2, () -> L.t("Bağlantı aç", "Open a link"), false, this::askLink);
        if (CastLink.installed(home))   // Zapla TV's half-watched videos and next episodes
            chip(row2, () -> L.t("Devam et", "Continue"), false, () -> { close(); home.openZaplaPanel(); });
        refresh();
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tl.bottomMargin = Ui.px(190);   // low, above the dock: the window above stays in view while its keys are pressed
        home.presentPanel(panel, tl, row1);
        row1.getChildAt(home.tubeShown() ? 3 : 0).requestFocus();
    }

    LinearLayout row(int top) {
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = top;
        panel.addView(row, rl);
        return row;
    }

    /** A chip whose label follows the window; {@code needsWindow} chips are dimmed while it is closed. */
    void chip(LinearLayout row, java.util.function.Supplier<String> label, boolean needsWindow, Runnable run) {
        TextView c = (TextView) home.todayChip(label.get(), v -> {
            if (needsWindow && !home.tubeShown()) { Toast.makeText(home, L.t("Önce pencereyi aç", "Open the window first"), Toast.LENGTH_SHORT).show(); return; }
            run.run();
            home.ui.postDelayed(this::refresh, 600);   // the player answers a moment later
        });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
        if (row.getChildCount() > 0) lp.leftMargin = Ui.px(12);
        row.addView(c, lp);
        refreshers.add(() -> { c.setText(label.get()); c.setAlpha(needsWindow && !home.tubeShown() ? .45f : 1f); });
    }

    void refresh() {
        if (panel == null) return;
        for (Runnable r : refreshers) r.run();
        if (!home.tubeShown()) { state.setText(L.t("Pencere kapalı. Açınca sessiz başlar.", "The window is closed. It starts muted.")); return; }
        String title = home.tube.nowTitle();
        state.setText((home.tube.isMuted() ? L.t("Sessiz", "Muted") : L.t("Sesli", "Sound on")) + "   ·   "
                + (home.tube.isPlaying() ? L.t("Oynuyor", "Playing") : L.t("Durdu", "Paused")) + (title.isEmpty() ? "" : "   ·   " + title));
    }

    void close() {
        if (panel == null) return;
        home.root.removeView(panel);
        panel = null;
        state = null;
        refreshers.clear();
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        home.focusBack();
    }

    /** Turns the window on or off from the menu (the same switch as Settings › Sections); {@code then} runs once it is placed. */
    void setShown(boolean on, Runnable then) {
        home.prefs.edit().putBoolean(HomeTube.SHOW, on).apply();
        home.rebuildAll();
        home.ui.postDelayed(() -> { refresh(); if (then != null && home.tube != null) then.run(); }, 1200);
    }

    /** A YouTube link (video or list) typed or pasted with the remote's keyboard, played in the window. */
    void askLink() {
        final android.widget.EditText in = new android.widget.EditText(home);
        in.setSingleLine(true);
        in.setHint("youtube.com/watch?v=…");
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(home);
        wrap.setPadding(Ui.px(40), Ui.px(10), Ui.px(40), 0);
        wrap.addView(in);
        new android.app.AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Bağlantı aç", "Open a link"))
                .setMessage(L.t("YouTube video ya da liste bağlantısı; pencerede çalar.", "A YouTube video or list link; it plays in the window."))
                .setView(wrap)
                .setPositiveButton(L.t("Oynat", "Play"), (d, w) -> {
                    VideoLibrary.Video v = VideoLibrary.parse(in.getText().toString().trim(), L.t("Bağlantı", "Link"));
                    if (v == null) { Toast.makeText(home, L.t("Bu bir YouTube bağlantısı değil", "That is not a YouTube link"), Toast.LENGTH_LONG).show(); return; }
                    VideoLibrary.Group g = new VideoLibrary.Group(L.t("Bağlantı", "Link"));
                    g.add(v);
                    if (home.tubeShown()) { home.tube.play(g, 0); home.ui.postDelayed(this::refresh, 1500); }
                    else setShown(true, () -> home.tube.play(g, 0));
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show();
    }
}
