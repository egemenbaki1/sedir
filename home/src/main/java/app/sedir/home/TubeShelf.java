package app.sedir.home;

import android.app.Activity;
import android.graphics.Outline;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The YouTube window's music shelf: a sheet on the side of the screen away from the window, so the window keeps playing
 * in view. Lists along the top (Sedir's picks, then the lists made on the YouTube page), their songs below; OK plays
 * one in the window. Back closes it. Nothing leaves the home screen except "YouTube page", which opens it.
 */
final class TubeShelf extends FrameLayout {
    private static final int SHEET_W = 720;
    private static final int PAPER = 0xff0e0f12, INK = 0xfff5f3ef, INK_DIM = 0xc2f5f3ef, TILE = 0xff1c1d22, EDGE = 0x1fffffff;

    private final Activity act;
    private final HomeTube tube;
    private final LinearLayout sheet, tabs, rows;
    private final ScrollView scroll;
    private final List<VideoLibrary.Group> shelves;
    private final List<TextView> tabViews = new ArrayList<>();
    private final HorizontalScrollView tabScroll;
    /** The account's own YouTube lists, filled when their tab is first shown: shelf → playlist id. */
    private final java.util.Map<VideoLibrary.Group, String> own = new java.util.HashMap<>();
    private final java.util.Set<VideoLibrary.Group> failed = new java.util.HashSet<>();
    private int shown = -1;
    private boolean closing;

    static void open(Activity a, HomeTube tube) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        for (int i = 0; i < content.getChildCount(); i++) if (content.getChildAt(i) instanceof TubeShelf) return;
        TubeShelf s = new TubeShelf(a, tube);
        content.addView(s, new LayoutParams(-1, -1));
        s.enter();
    }

    private TubeShelf(Activity a, HomeTube tube) {
        super(a);
        act = a;
        this.tube = tube;
        shelves = HomeVideo.shelves(a);
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);

        // The sheet sits on the half of the screen the window is not in.
        int[] at = new int[2];
        tube.getLocationOnScreen(at);
        int screenW = a.getResources().getDisplayMetrics().widthPixels;
        boolean right = tube.isFull() || at[0] + tube.getWidth() / 2 < screenW / 2;

        sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackgroundColor(PAPER);
        sheet.setPadding(Ui.px(64), Ui.px(72), Ui.px(64), Ui.px(48));
        sheet.setElevation(Ui.px(24));
        addView(sheet, new LayoutParams(Ui.px(SHEET_W), -1, right ? Gravity.END : Gravity.START));
        View edge = new View(a);   // a hairline on the inner edge, no shadow needed against the picture
        edge.setBackgroundColor(EDGE);
        edge.setElevation(Ui.px(25));
        LayoutParams el = new LayoutParams(Math.max(1, Ui.px(1)), -1, right ? Gravity.END : Gravity.START);
        if (right) el.rightMargin = Ui.px(SHEET_W); else el.leftMargin = Ui.px(SHEET_W);
        addView(edge, el);

        TextView head = Ui.text(a, Ui.sans700, 44, INK);
        head.setText(L.t("Müzik", "Music"));
        sheet.addView(head);
        TextView note = Ui.text(a, Ui.sans500, 22, INK_DIM);
        note.setText(L.t("Seçtiğin şarkı pencerede çalar.", "What you pick plays in the window."));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = Ui.px(12);
        sheet.addView(note, nl);

        tabScroll = new HorizontalScrollView(a);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setClipToPadding(false);
        tabs = new LinearLayout(a);
        tabs.setPadding(0, Ui.px(6), 0, Ui.px(6));
        tabScroll.addView(tabs);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = Ui.px(30);
        sheet.addView(tabScroll, tl);
        for (int i = 0; i < shelves.size(); i++) tabs.addView(tab(i));
        if (shelves.size() < 2) tabScroll.setVisibility(GONE);   // one list: no lone pill

        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);   // the last row fades into the footer instead of being sliced
        scroll.setFadingEdgeLength(Ui.px(48));
        scroll.setClipToPadding(false);
        scroll.setPadding(0, Ui.px(6), 0, Ui.px(6));
        rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 0, 1);
        sl.topMargin = Ui.px(30);
        sheet.addView(scroll, sl);

        TextView page = button(L.t("YouTube sayfası  ·  ara, liste yap", "YouTube page  ·  search, make lists"));
        page.setOnClickListener(v -> { close(); if (tube.onLists != null) tube.onLists.run(); });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, Ui.px(64));
        pl.topMargin = Ui.px(24);
        sheet.addView(page, pl);

        int now = 0;
        for (int i = 0; i < shelves.size(); i++) if (shelves.get(i).name.equals(tube.list().name)) now = i;
        showShelf(now);
        if (YouTubeAccount.available() && YouTubeAccount.signedIn(a)) addOwnLists();
        sheet.setAlpha(0f);
        sheet.setTranslationX(Ui.px(right ? 48 : -48));
    }

    private void enter() {
        sheet.animate().alpha(1f).translationX(0).setDuration(260).setInterpolator(new DecelerateInterpolator(2.2f))
                .withEndAction(() -> sheet.setAlpha(1f)).start();
        post(() -> {   // the song playing now, else the first
            View first = null;
            for (int i = 0; i < rows.getChildCount(); i++) {
                View r = rows.getChildAt(i);
                if (first == null) first = r;
                if (Boolean.TRUE.equals(r.getTag())) { first = r; break; }
            }
            if (first != null) first.requestFocus(); else tabViews.get(shown).requestFocus();
        });
    }

    private void close() {
        if (closing) return;
        closing = true;
        ViewGroup parent = (ViewGroup) getParent();
        sheet.animate().alpha(0f).setDuration(150).withEndAction(() -> { if (parent != null) parent.removeView(this); }).start();
        if (tube.isAttachedToWindow()) tube.requestFocus();
    }

    // ---------------------------------------------------------------- lists
    private TextView tab(int i) {
        TextView t = Ui.text(act, Ui.sans600, 21, INK);
        t.setShadowLayer(0, 0, 0, 0);
        t.setText(shelves.get(i).name);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.px(24), 0, Ui.px(24), 0);
        t.setFocusable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.px(52));
        if (i > 0) lp.leftMargin = Ui.px(10);
        t.setLayoutParams(lp);
        t.setOnFocusChangeListener((v, f) -> { if (f) showShelf(i); paintTabs(); });
        t.setOnClickListener(v -> { View r = rows.getChildAt(0); if (r != null) r.requestFocus(); });
        tabViews.add(t);
        return t;
    }

    private void paintTabs() {
        for (int i = 0; i < tabViews.size(); i++) {
            TextView t = tabViews.get(i);
            boolean f = t.isFocused(), on = i == shown;
            t.setBackground(f ? Ui.rounded(999, Ui.FOCUS, 0) : on ? Ui.rounded(999, 0x1affffff, 0x66ffffff) : Ui.rounded(999, 0x0dffffff, 0));
            t.setTextColor(f ? Ui.DARK : on ? INK : INK_DIM);
        }
    }

    private void showShelf(int i) {
        if (i == shown) return;
        shown = i;
        rows.removeAllViews();
        VideoLibrary.Group g = shelves.get(i);
        boolean same = g.name.equals(tube.list().name);
        if (own.containsKey(g) && g.items.isEmpty()) {
            if (failed.contains(g)) rows.addView(waitRow(L.t("Bu liste açılamadı ya da boş", "This list could not be opened, or it is empty")));
            else { rows.addView(waitRow(L.t("Şarkılar yükleniyor…", "Loading songs…"))); loadOwn(i, g); }
        }
        for (int n = 0; n < g.items.size(); n++) rows.addView(row(g, n, same && n == tube.index()));
        scroll.scrollTo(0, 0);
        paintTabs();
    }

    /** Signed in: the account's YouTube and YouTube Music lists join the tabs after Sedir's own. */
    private void addOwnLists() {
        new Thread(() -> {
            List<YouTubeLists.Entry> l;
            try { l = YouTubeLists.playlists(act, L.t("Beğendiklerim", "Liked videos")); }
            catch (Exception e) { return; }   // offline or signed out elsewhere: the shelf stays as it was
            act.runOnUiThread(() -> {
                if (closing) return;
                for (YouTubeLists.Entry e : l) {
                    if (e.count == 0) continue;
                    boolean listed = false;
                    for (VideoLibrary.Group g : shelves) listed |= g.name.equals(e.title);   // the list playing now is already here
                    if (listed) continue;
                    VideoLibrary.Group g = new VideoLibrary.Group(e.title);
                    own.put(g, e.id);
                    shelves.add(g);
                    tabs.addView(tab(shelves.size() - 1));
                }
                tabScroll.setVisibility(shelves.size() < 2 ? GONE : VISIBLE);
                paintTabs();
            });
        }, "shelf-yt").start();
    }

    private void loadOwn(int i, VideoLibrary.Group g) {
        String id = own.get(g);
        new Thread(() -> {
            List<YouTubeLists.Entry> l = null;
            try { l = YouTubeLists.videos(act, id); } catch (Exception ignored) { }
            final List<YouTubeLists.Entry> got = l;
            act.runOnUiThread(() -> {
                if (got == null) failed.add(g);
                else for (YouTubeLists.Entry e : got) { try { g.add(new VideoLibrary.Video(e.id, e.title, false)); } catch (IllegalArgumentException ignored) { } }
                if (got != null && g.items.isEmpty()) failed.add(g);
                if (shown == i && !closing) { boolean back = rows.hasFocus(); shown = -1; showShelf(i); if (back && rows.getChildCount() > 0) rows.getChildAt(0).requestFocus(); }
            });
        }, "shelf-yt-list").start();
    }

    private View waitRow(String text) {
        TextView w = Ui.text(act, Ui.sans500, 22, INK_DIM);
        w.setShadowLayer(0, 0, 0, 0);
        w.setText(text);
        w.setPadding(Ui.px(12), Ui.px(20), Ui.px(12), Ui.px(20));
        w.setFocusable(true);
        w.setOnFocusChangeListener((v, f) -> { w.setBackground(f ? Ui.rounded(14, Ui.FOCUS, 0) : null); w.setTextColor(f ? Ui.DARK : INK_DIM); });
        return w;
    }

    private View row(VideoLibrary.Group g, int n, boolean now) {
        VideoLibrary.Video v = g.items.get(n);
        LinearLayout r = new LinearLayout(act);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setTag(now);
        int pad = Ui.px(12);
        r.setPadding(pad, pad, Ui.px(20), pad);

        FrameLayout thumb = new FrameLayout(act);
        thumb.setBackgroundColor(TILE);
        final int rr = Ui.px(8);
        thumb.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) { o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), rr); }
        });
        thumb.setClipToOutline(true);
        ImageView pic = new ImageView(act);
        if (v.playlist) {
            pic.setScaleType(ImageView.ScaleType.CENTER);
            pic.setImageResource(R.drawable.t_music);
            pic.setColorFilter(INK_DIM);
        } else {
            pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            pic.setTag(v.id);
            HomeTube.still(v, false, b -> { if (v.id.equals(pic.getTag())) pic.setImageBitmap(b); });
        }
        thumb.addView(pic, new LayoutParams(-1, -1));
        r.addView(thumb, new LinearLayout.LayoutParams(Ui.px(160), Ui.px(90)));

        LinearLayout text = new LinearLayout(act);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(act, Ui.sans600, 22, INK);
        t.setShadowLayer(0, 0, 0, 0);
        t.setText(v.title);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setLineSpacing(0, 1.08f);
        text.addView(t);
        TextView s = Ui.text(act, Ui.sans600, 17, Ui.ACCENT | 0xff000000);
        s.setShadowLayer(0, 0, 0, 0);
        s.setText(now ? L.t("Şimdi pencerede", "In the window now") : v.playlist ? L.t("YouTube listesi", "YouTube playlist") : "");
        s.setVisibility(now || v.playlist ? VISIBLE : GONE);
        LinearLayout.LayoutParams ssl = new LinearLayout.LayoutParams(-2, -2);
        ssl.topMargin = Ui.px(6);
        text.addView(s, ssl);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1);
        tl.leftMargin = Ui.px(20);
        r.addView(text, tl);

        final int subInk = now ? Ui.ACCENT | 0xff000000 : INK_DIM;
        if (!now && v.playlist) s.setTextColor(subInk);
        r.setOnFocusChangeListener((x, f) -> {
            r.setBackground(f ? Ui.rounded(14, Ui.FOCUS, 0) : null);
            t.setTextColor(f ? Ui.DARK : INK);
            s.setTextColor(f ? (Ui.DARK & 0x00ffffff) | 0xb3000000 : subInk);
        });
        r.setOnClickListener(x -> { tube.play(g, n); close(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = n == 0 ? 0 : Ui.px(4);
        r.setLayoutParams(lp);
        return r;
    }

    private TextView button(String label) {
        TextView b = Ui.text(act, Ui.sans600, 20, INK);
        b.setShadowLayer(0, 0, 0, 0);
        b.setText(label);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(Ui.px(24), 0, Ui.px(24), 0);
        b.setFocusable(true);
        b.setBackground(Ui.rounded(14, 0, 0x33ffffff));
        b.setOnFocusChangeListener((v, f) -> {
            b.setBackground(f ? Ui.rounded(14, Ui.FOCUS, 0) : Ui.rounded(14, 0, 0x33ffffff));
            b.setTextColor(f ? Ui.DARK : INK);
        });
        return b;
    }

    // ---------------------------------------------------------------- keys
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int c = e.getKeyCode();
        if (c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_UP) close();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** The arrows never leave the sheet for the home screen behind it. */
    @Override public View focusSearch(View focused, int direction) {
        View next = super.focusSearch(focused, direction);
        for (View p = next; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) if (p == sheet) return next;
        return focused;
    }
}
