package app.sedir.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

/**
 * The home screen's YouTube window: about a twelfth of the screen (560×315 of 1920×1080), in a corner of its own.
 * It plays the list chosen on the YouTube page, or Sedir's picks, silently; OK turns the sound on, then pauses and
 * resumes; Menu or a long OK opens its options (next, previous, list, place, hide). Nothing plays behind another app.
 */
final class HomeTube extends FrameLayout {
    /** Design size: 560 × 315 = 176 400 px², 1/11.8 of a 1920×1080 screen. YouTube asks for at least 200×200. */
    static final int W = 560, H = 315;
    /** Distance from the screen edges, in design px. */
    static final int MX = 56, MY = 52;
    static final String CORNER = "tube_corner", SHOW = "show_tube", AT = "video_home_at";
    static final int AUTO = -1, TOP_LEFT = 0, TOP_RIGHT = 1, BOTTOM_LEFT = 2, BOTTOM_RIGHT = 3;

    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final FrameLayout screen;
    private final ImageView poster;
    private final MiniPlayer player;
    private final TextView chip, title, sub, hint;
    private final LinearLayout caption;
    private VideoLibrary.Group list;
    private String listKey = "";
    private int at, failures, posterToken;
    private boolean muted = true, front = true;
    private String state = "";

    /** Opens the YouTube page (choose a list). */
    Runnable onLists;
    /** The corner changed: the home screen places it again. */
    Runnable onPlaced;
    /** Hidden from its options: the home screen is built again without it. */
    Runnable onHidden;

    HomeTube(Activity a) {
        super(a);
        prefs = a.getSharedPreferences("home", Context.MODE_PRIVATE);
        setFocusable(true);
        setClipChildren(true);
        setContentDescription(L.t("YouTube mini ekranı", "YouTube mini screen"));
        final int r = Ui.px(18);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
        });
        setClipToOutline(true);
        setElevation(Ui.px(18));
        setBackgroundColor(0xff060708);

        screen = new FrameLayout(a);
        poster = new ImageView(a);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        screen.addView(poster, new LayoutParams(-1, -1));
        addView(screen, new LayoutParams(-1, -1));
        player = new MiniPlayer(a, screen, this::onState);

        chip = Ui.text(a, Ui.sans700, 15, 0xffffffff);
        chip.setShadowLayer(0, 0, 0, 0);
        chip.setLetterSpacing(.14f);
        chip.setSingleLine(true);
        chip.setPadding(Ui.px(12), Ui.px(6), Ui.px(12), Ui.px(7));
        chip.setBackground(Ui.rounded(999, 0xcc0b0c10, 0));
        LayoutParams cl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        cl.leftMargin = cl.topMargin = Ui.px(14);
        addView(chip, cl);

        caption = new LinearLayout(a);
        caption.setOrientation(LinearLayout.VERTICAL);
        caption.setPadding(Ui.px(22), Ui.px(40), Ui.px(22), Ui.px(18));
        caption.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xf0060708, 0xa0060708, 0x00060708}));
        title = Ui.text(a, Ui.sans600, 24, 0xffffffff);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        sub = Ui.text(a, Ui.sans500, 17, 0xc8ffffff);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        hint = Ui.text(a, Ui.sans600, 16, Ui.ACCENT);
        hint.setSingleLine(true);
        caption.addView(title);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = Ui.px(5);
        caption.addView(sub, sl);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Ui.px(10);
        caption.addView(hint, hl);
        addView(caption, new LayoutParams(-1, -2, Gravity.BOTTOM));

        setOnClickListener(v -> press());
        setOnLongClickListener(v -> { options(); return true; });
        setOnFocusChangeListener((v, f) -> {
            setForeground(f ? Ui.rounded(18, 0, Ui.FOCUS) : null);
            if (f && getForeground() instanceof GradientDrawable) ((GradientDrawable) getForeground()).setStroke(Ui.px(4), Ui.FOCUS);
            animate().scaleX(f ? 1.04f : 1f).scaleY(f ? 1.04f : 1f).setDuration(150).start();
            show();
        });
        reload();
    }

    /** Re-reads the list (the YouTube page may have chosen another); a new list starts from its first video. */
    void reload() {
        VideoLibrary.Group g = HomeVideo.forHome(getContext());
        String key = HomeVideo.encode(g);
        if (key.equals(listKey)) return;
        boolean first = listKey.isEmpty();
        listKey = key;
        list = g;
        at = first ? Math.max(0, Math.min(g.items.size() - 1, prefs.getInt(AT, 0))) : 0;
        if (!first) prefs.edit().putInt(AT, 0).apply();
        failures = 0;
        show();
        if (!first) restart();
    }

    private VideoLibrary.Video video() { return list.items.get(at); }

    // ---------------------------------------------------------------- playing
    private void restart() {
        ui.removeCallbacks(autoStart);
        ui.postDelayed(autoStart, 900);
    }

    private final Runnable autoStart = this::start;

    private void start() {
        if (!front || !isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
        state = "loading";
        player.load(video(), muted);
        show();
    }

    private void stop() {
        ui.removeCallbacks(autoStart);
        player.release();
        state = "";
        muted = true;
        show();
    }

    private void step(int d) {
        at = Math.floorMod(at + d, list.items.size());   // a list loops, like YouTube's own
        prefs.edit().putInt(AT, at).apply();
        failures = 0;
        start();
    }

    private void onState(String s) {
        state = s;
        if ("1".equals(s)) failures = 0;
        if ("0".equals(s)) { ui.postDelayed(() -> step(1), 400); return; }   // ended: the next one
        if (s.startsWith("error") || "timeout".equals(s)) {   // skip a video that cannot be embedded, never spin forever
            if (++failures < list.items.size()) ui.postDelayed(() -> step(1), 1500);
        }
        show();
    }

    /** OK: the first press turns the sound on, later presses pause and resume. */
    private void press() {
        if (!player.active()) { muted = false; start(); return; }
        if (muted) { muted = false; player.unmute(); show(); return; }
        player.toggle();
    }

    /** The home screen left the front (another app, the screen off): stop at once. */
    void leaveHome() { front = false; stop(); }

    /** Back in front: start again, silent. */
    void backHome() { front = true; reload(); restart(); }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); restart(); }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        ui.removeCallbacksAndMessages(null);
        player.release();
    }

    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (v == VISIBLE) restart(); else stop();
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        switch (code) {
            case KeyEvent.KEYCODE_MENU: return true;   // opens on release, before the home screen takes it for Settings
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: step(1); return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_MEDIA_REWIND: step(-1); return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE: press(); return true;
            default: return super.onKeyDown(code, e);
        }
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU) { options(); return true; }
        return super.onKeyUp(code, e);
    }

    // ---------------------------------------------------------------- look
    private void show() {
        VideoLibrary.Video v = video();
        boolean playing = "1".equals(state), paused = "2".equals(state), failed = state.startsWith("error") || "timeout".equals(state);
        boolean focused = isFocused();
        String c = failed ? L.t("OYNATILAMADI", "UNAVAILABLE") : paused ? L.t("❚❚  DURDU", "❚❚  PAUSED")
                : playing ? (muted ? L.t("SESSİZ", "MUTED") : L.t("●  SESLİ", "●  SOUND ON")) : L.t("YOUTUBE", "YOUTUBE");
        chip.setText(c);
        chip.setVisibility(focused || !playing || muted ? VISIBLE : GONE);
        title.setText(v.title);
        sub.setText(list.name + "  ·  " + (at + 1) + " / " + list.items.size());
        hint.setText(!playing && !paused ? L.t("OK  oynat   ·   ☰  seçenekler", "OK  play   ·   ☰  options")
                : muted ? L.t("OK  sesi aç   ·   ☰  seçenekler", "OK  sound on   ·   ☰  options")
                : paused ? L.t("OK  devam   ·   ☰  seçenekler", "OK  resume   ·   ☰  options")
                : L.t("OK  duraklat   ·   ☰  seçenekler", "OK  pause   ·   ☰  options"));
        boolean showCaption = focused || !playing;
        caption.animate().alpha(showCaption ? 1f : 0f).setDuration(180).start();
        hint.setVisibility(focused ? VISIBLE : GONE);
        loadPoster(v);
    }

    private String posterId = "";
    /** Stills already fetched: the home screen is rebuilt often (themes, Studio), the window should not wait each time. */
    private static final android.util.LruCache<String, Bitmap> POSTERS = new android.util.LruCache<>(12);

    /** The video's still while it loads or is stopped. */
    private void loadPoster(VideoLibrary.Video v) {
        if (v.playlist || v.id.equals(posterId)) return;
        posterId = v.id;
        Bitmap cached = POSTERS.get(v.id);
        poster.setImageBitmap(cached);
        if (cached != null) return;
        final int token = ++posterToken;
        final String id = v.id;
        new Thread(() -> {
            Bitmap b = null;
            for (String q : new String[]{"sddefault", "hqdefault"}) {
                b = fetch("https://i.ytimg.com/vi/" + id + "/" + q + ".jpg");
                if (b != null) break;
            }
            final Bitmap got = b;
            if (got == null) return;
            POSTERS.put(id, got);
            ui.post(() -> { if (token == posterToken) poster.setImageBitmap(got); });
        }, "sedir-tube-poster").start();
    }

    private static Bitmap fetch(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setInstanceFollowRedirects(false);
            if (c.getResponseCode() != 200 || c.getContentLength() > 2_000_000) return null;
            try (InputStream in = c.getInputStream()) { return BitmapFactory.decodeStream(in); }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---------------------------------------------------------------- options
    private void options() {
        String[] items = {L.t("Sonraki video", "Next video"), L.t("Önceki video", "Previous video"),
                L.t("Liste seç…", "Choose a list…"), L.t("Yeri  ·  ", "Place  ·  ") + cornerName(prefs.getInt(CORNER, AUTO)),
                L.t("Mini ekranı gizle", "Hide the mini screen")};
        new AlertDialog.Builder(getContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("YouTube mini ekranı", "YouTube mini screen"))
                .setItems(items, (d, w) -> {
                    if (w == 0) step(1);
                    else if (w == 1) step(-1);
                    else if (w == 2) { if (onLists != null) onLists.run(); }
                    else if (w == 3) choosePlace();
                    else {
                        prefs.edit().putBoolean(SHOW, false).apply();
                        android.widget.Toast.makeText(getContext(), L.t("Geri açmak için: Ana ekranı düzenle › Bölümler", "To bring it back: Customise › Sections"), android.widget.Toast.LENGTH_LONG).show();
                        if (onHidden != null) onHidden.run();
                    }
                })
                .show();
    }

    private void choosePlace() {
        int now = prefs.getInt(CORNER, AUTO);
        String[] names = new String[5];
        for (int i = 0; i < 5; i++) names[i] = cornerName(i - 1);
        new AlertDialog.Builder(getContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Mini ekranın yeri", "Where the mini screen sits"))
                .setSingleChoiceItems(names, now + 1, (d, w) -> {
                    prefs.edit().putInt(CORNER, w - 1).apply();
                    d.dismiss();
                    if (onPlaced != null) onPlaced.run();
                })
                .show();
    }

    static String cornerName(int c) {
        switch (c) {
            case TOP_LEFT: return L.t("Sol üst", "Top left");
            case TOP_RIGHT: return L.t("Sağ üst", "Top right");
            case BOTTOM_LEFT: return L.t("Sol alt", "Bottom left");
            case BOTTOM_RIGHT: return L.t("Sağ alt", "Bottom right");
            default: return L.t("Otomatik (en boş köşe)", "Automatic (the emptiest corner)");
        }
    }

    // ---------------------------------------------------------------- placing
    /** The window's box {left, top, right, bottom} for a corner on a {@code sw}×{@code sh} screen, {@code mx}/{@code my} from the edges. */
    static int[] box(int corner, int sw, int sh, int w, int h, int mx, int my) {
        boolean right = corner == TOP_RIGHT || corner == BOTTOM_RIGHT, bottom = corner == BOTTOM_LEFT || corner == BOTTOM_RIGHT;
        int x = right ? sw - mx - w : mx, y = bottom ? sh - my - h : my;
        return new int[]{x, y, x + w, y + h};
    }

    /**
     * The window over a player's box {left, top, right, bottom}: centred on a box larger than itself; otherwise it
     * keeps the box's nearest corner (left or right edge, top or bottom edge by which half of the screen the box is in),
     * always inside the screen's margins.
     */
    static int[] over(int[] p, int sw, int sh, int w, int h, int mx, int my) {
        int pw = p[2] - p[0], ph = p[3] - p[1], cx = (p[0] + p[2]) / 2, cy = (p[1] + p[3]) / 2;
        int x = pw >= w ? cx - w / 2 : cx < sw / 2 ? p[0] : p[2] - w;
        int y = ph >= h ? cy - h / 2 : cy < sh / 2 ? p[1] : p[3] - h;
        x = Math.max(mx, Math.min(sw - mx - w, x));
        y = Math.max(my, Math.min(sh - my - h, y));
        return new int[]{x, y, x + w, y + h};
    }

    /**
     * The corner that covers the least of what is on the screen ({@code busy}, boxes as {left, top, right, bottom});
     * on a tie the first of top right, top left, bottom right, bottom left.
     */
    static int emptiest(int sw, int sh, int w, int h, int mx, int my, List<int[]> busy) {
        int[] order = {TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT};
        int best = order[0];
        long bestArea = Long.MAX_VALUE;
        for (int c : order) {
            int[] b = box(c, sw, sh, w, h, mx, my);
            long area = 0;
            for (int[] r : busy) {
                long iw = Math.min(b[2], r[2]) - Math.max(b[0], r[0]), ih = Math.min(b[3], r[3]) - Math.max(b[1], r[1]);
                if (iw > 0 && ih > 0) area += iw * ih;
            }
            if (area < bestArea) { bestArea = area; best = c; }
        }
        return best;
    }
}
