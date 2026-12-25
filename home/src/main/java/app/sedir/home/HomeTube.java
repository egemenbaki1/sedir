package app.sedir.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The home screen's YouTube window: about a twelfth of the screen (560×315 of 1920×1080). Idle it is only the picture,
 * a small muted mark and a thin progress line. With focus a control deck rises over its lower part: sound, previous,
 * play, next, music (lists and songs, without leaving the home screen), full screen and close. It always starts
 * silent; nothing plays behind another app.
 */
final class HomeTube extends FrameLayout {
    /** Design size: 560 × 315 = 176 400 px², 1/11.8 of a 1920×1080 screen. YouTube asks for at least 200×200. */
    static final int W = 560, H = 315;
    /** Distance from the screen edges, in design px. */
    static final int MX = 56, MY = 52;
    static final String CORNER = "tube_corner", SHOW = "show_tube", AT = "video_home_at";
    static final int AUTO = -1, TOP_LEFT = 0, TOP_RIGHT = 1, BOTTOM_LEFT = 2, BOTTOM_RIGHT = 3;

    /** The deck's keys, in order. */
    static final int SOUND = 0, PREV = 1, PLAY = 2, NEXT = 3, MUSIC = 4, FULL = 5, CLOSE = 6;
    private static final int[] SPACE_AFTER = {NEXT};   // a gap splits playing from the window's own keys
    /** Seconds the deck stays up after the last key while a video plays. */
    private static final int DECK_MS = 5000;
    /** Seconds before the end at which the still covers YouTube's end screen. */
    private static final double ENDING_S = 20;
    /**
     * A silent window nobody has touched plays this long (loading included), then rests on its still. Its browser
     * takes more than a whole core and ~200 MB of a 2 GB Mi Box; left on all day it pushed YouTube into swap.
     */
    private static final int PREVIEW_MS = 40000;
    /**
     * The silent preview starts only once the remote has been quiet this long. Loading YouTube's page takes more than
     * a core of a Mi Box for its first seconds and doubles the time a frame takes (90th percentile 57-61 ms against
     * 28-32 ms), which is exactly when someone who has just pressed Home moves to an app.
     */
    private static final int QUIET_MS = 2500;

    private final Activity act;
    private final SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final FrameLayout screen;
    private final ImageView poster;
    private final MiniPlayer player;
    private final FrameLayout badge;
    private final ImageView badgeIcon;
    private final View track, bar;
    private final LinearLayout deck, row1, row2, keys;
    private final TextView title, count, sub, action;
    private final ImageView[] key = new ImageView[7];
    private final View[] gap = new View[7];
    private VideoLibrary.Group list;
    private String listKey = "";
    private int at, failures, posterToken, sel = PLAY;
    private boolean muted = true, front = true, full, deckAwake, longOk, revealed, started, ending, waiting;
    /** The viewer asked for it (a deck key, a media key, the music shelf): no preview limit until the home is left. */
    private boolean chosen;
    private float radius, k = 1f;
    private String state = "";
    private ViewGroup.LayoutParams boxParams;
    private float boxElevation;

    /** Opens the YouTube page (search, make lists). */
    Runnable onLists;
    /** The view focus came from (MainActivity keeps it): Down goes back there. */
    java.lang.ref.WeakReference<View> cameFrom;
    /** The window's video or its state changed (a scene that draws "now playing" shows the window's). */
    Runnable onNow;
    /** The corner changed: the home screen places it again. */
    Runnable onPlaced;
    /** Closed: the home screen is built again without it. */
    Runnable onHidden;
    /** Full screen on (true) or off (false): the room light can follow. */
    java.util.function.Consumer<Boolean> onFull;

    HomeTube(Activity a) {
        super(a);
        act = a;
        prefs = a.getSharedPreferences("home", Context.MODE_PRIVATE);
        setFocusable(true);
        setClipChildren(true);
        setContentDescription(L.t("YouTube penceresi", "YouTube window"));
        radius = Ui.px(16);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius); }
        });
        setClipToOutline(true);
        boxElevation = Ui.px(16);
        setElevation(boxElevation);
        setBackgroundColor(0xff050506);

        screen = new FrameLayout(a);
        addView(screen, new LayoutParams(-1, -1));
        player = new MiniPlayer(a, screen, this::onState);
        player.bare = true;

        // The still covers the player until the picture moves, and again when paused: YouTube's own pause
        // overlay (title bar, suggestions) never shows on the home screen.
        poster = new ImageView(a);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackgroundColor(0xff050506);
        addView(poster, new LayoutParams(-1, -1));

        track = new View(a);
        track.setBackgroundColor(0x2effffff);
        addView(track, new LayoutParams(-1, Ui.px(3), Gravity.BOTTOM));
        bar = new View(a);
        bar.setBackgroundColor(Ui.ACCENT | 0xff000000);
        bar.setPivotX(0);
        bar.setScaleX(0);
        addView(bar, new LayoutParams(-1, Ui.px(3), Gravity.BOTTOM));
        player.progress = f -> {
            boolean live = !list.items.isEmpty() && HomeVideo.isLive(video().id);   // a live radio has no end and no progress
            bar.setScaleX(live ? 0 : (float) f);
            // YouTube's end screen (suggested videos) fills a video's last seconds: the still covers it.
            boolean end = !live && player.remaining() < ENDING_S;
            if (end != ending) { ending = end; show(); }
            if (onNow != null) onNow.run();   // a scene's own "now playing" clock follows the window
        };

        badge = new FrameLayout(a);
        badge.setBackground(Ui.rounded(999, 0xb3000000, 0));
        badgeIcon = new ImageView(a);
        badgeIcon.setImageResource(R.drawable.t_mute);
        badge.addView(badgeIcon, new LayoutParams(-1, -1, Gravity.CENTER));
        addView(badge, new LayoutParams(Ui.px(40), Ui.px(40), Gravity.TOP | Gravity.END));

        deck = new LinearLayout(a);
        deck.setOrientation(LinearLayout.VERTICAL);
        deck.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xe6000000, 0x99000000, 0x00000000}));
        row1 = new LinearLayout(a);
        row1.setGravity(Gravity.BOTTOM);
        title = Ui.text(a, Ui.sans600, 26, 0xffffffff);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        count = Ui.text(a, Ui.sans500, 20, 0xccffffff);
        count.setFontFeatureSettings("'tnum'");
        action = Ui.text(a, Ui.sans600, 20, 0xffffffff);
        action.setSingleLine(true);
        row1.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        row1.addView(count, new LinearLayout.LayoutParams(-2, -2));
        row1.addView(action, new LinearLayout.LayoutParams(-2, -2));
        deck.addView(row1, new LinearLayout.LayoutParams(-1, -2));
        row2 = new LinearLayout(a);
        sub = Ui.text(a, Ui.sans600, 20, Ui.ACCENT | 0xff000000);   // only when a video cannot play
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        row2.addView(sub, new LinearLayout.LayoutParams(0, -2, 1));
        deck.addView(row2, new LinearLayout.LayoutParams(-1, -2));
        keys = new LinearLayout(a);
        keys.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < key.length; i++) {
            ImageView b = new ImageView(a);
            b.setScaleType(ImageView.ScaleType.CENTER);
            key[i] = b;
            keys.addView(b);
            for (int s : SPACE_AFTER) if (s == i) { gap[i] = new View(a); keys.addView(gap[i], new LinearLayout.LayoutParams(0, 1, 1)); }
        }
        deck.addView(keys, new LinearLayout.LayoutParams(-1, -2));
        addView(deck, new LayoutParams(-1, -2, Gravity.BOTTOM));

        setOnFocusChangeListener((v, f) -> {
            if (f) { sel = muted && player.active() ? SOUND : PLAY; wake(); }
            else if (!full) deckAwake = false;
            setForeground(full ? null : f ? ring() : edge());
            animate().scaleX(f && !full ? 1.03f : 1f).scaleY(f && !full ? 1.03f : 1f).setDuration(160).start();
            show();
        });
        setForeground(edge());
        sizes(1f);
        reload();
    }

    /** At rest a faint edge, like the launcher's own tiles; focus replaces it with the ring. */
    private static GradientDrawable edge() { return Ui.rounded(16, 0, 0x24ffffff); }

    private GradientDrawable ring() {
        GradientDrawable g = Ui.rounded(16, 0, 0);
        g.setStroke(Ui.px(3), Ui.FOCUS);
        return g;
    }

    /** A window narrower than the usual 560 (Kaset, Pikap) draws its deck smaller, so all seven keys fit. */
    private float windowScale(int width) { return width <= 0 ? 1f : Math.min(1f, width / (float) Ui.px(W)); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (!full && w != ow && Math.abs(windowScale(w) - k) > 0.01f) post(() -> { if (!full) sizes(windowScale(getWidth())); });
    }

    /** Lays the deck out at {@code s} times its window size (full screen draws it larger, for the couch). */
    private void sizes(float s) {
        k = s;
        int padX = Ui.px(20 * s);
        deck.setPadding(padX, Ui.px(32 * s), padX, Ui.px(14 * s));
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.sized(26 * s));
        count.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.sized(20 * s));
        sub.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.sized(20 * s));
        action.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.sized(20 * s));
        ((LinearLayout.LayoutParams) count.getLayoutParams()).leftMargin = Ui.px(14 * s);
        ((LinearLayout.LayoutParams) action.getLayoutParams()).leftMargin = Ui.px(14 * s);
        ((LinearLayout.LayoutParams) row2.getLayoutParams()).topMargin = Ui.px(4 * s);
        ((LinearLayout.LayoutParams) keys.getLayoutParams()).topMargin = Ui.px(10 * s);
        int b = Ui.px(52 * s), icon = Ui.px(13 * s);
        for (int i = 0; i < key.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(b, b);
            if (i > 0 && gap[i - 1] == null) lp.leftMargin = Ui.px(8 * s);
            key[i].setLayoutParams(lp);
            key[i].setPadding(icon, icon, icon, icon);
            key[i].setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        int bs = Ui.px(40 * s), m = Ui.px(14 * s), bp = Ui.px(9 * s);
        LayoutParams blp = (LayoutParams) badge.getLayoutParams();
        blp.width = blp.height = bs;
        blp.topMargin = blp.rightMargin = m;
        badge.setLayoutParams(blp);
        badgeIcon.setPadding(bp, bp, bp, bp);
        int line = Ui.px(3 * s);
        track.getLayoutParams().height = line;
        bar.getLayoutParams().height = line;
        requestLayout();
    }

    /** Re-reads the list (the YouTube page or the music shelf may have chosen another); a new list starts from its first video. */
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

    /**
     * One player on the home screen: while the window is on, it is the player, and what is picked elsewhere (the
     * YouTube page, search) plays here. The music card stands in only when the window is off.
     */
    static boolean windowOn(Context c) {
        return c.getSharedPreferences("home", Context.MODE_PRIVATE).getBoolean(SHOW, true)
                && !(Ui.pack != null && Ui.pack.studio != null && !Ui.pack.studio.tubeShow);
    }

    /** A pick made on another page, played with sound when the home screen is back in front. */
    private static volatile Object[] pending;   // {Group, index}

    static void playWhenHome(VideoLibrary.Group g, int index) { pending = new Object[]{g, index}; }

    /** Plays {@code g} from its {@code index}-th video, chosen on the music shelf; the choice is kept for next time. */
    void play(VideoLibrary.Group g, int index) {
        HomeVideo.choose(getContext(), HomeVideo.picks().name.equals(g.name) ? null : g);
        list = HomeVideo.forHome(getContext());
        listKey = HomeVideo.encode(list);
        at = Math.max(0, Math.min(list.items.size() - 1, index));
        prefs.edit().putInt(AT, at).apply();
        failures = 0;
        chosen = true;
        start();
    }

    /** For the menu's YouTube panel: the same actions as the deck's keys, and what the window is doing. */
    void act(int what) { run(what); }
    boolean isMuted() { return muted; }
    boolean isPlaying() { return playing(); }
    long timeMs() { return player.timeMs(); }
    long lengthMs() { return player.lengthMs(); }
    String nowTitle() { return list == null || list.items.isEmpty() ? "" : video().title; }

    VideoLibrary.Group list() { return list; }
    int index() { return at; }
    boolean isFull() { return full; }

    private VideoLibrary.Video video() { return list.items.get(at); }

    // ---------------------------------------------------------------- playing
    private void restart() {
        ui.removeCallbacks(autoStart);
        waiting = true;
        ui.postDelayed(autoStart, QUIET_MS);
    }

    /** A key on the home screen: a preview that has not started yet waits for the remote to be quiet again. */
    void keyPressed() {
        if (!waiting || hasFocus()) return;
        ui.removeCallbacks(autoStart);
        ui.postDelayed(autoStart, QUIET_MS);
    }

    private final Runnable autoStart = () -> {
        // Still screen (accessibility): no video starts by itself; the still and its title stay, OK plays it
        if (getContext().getSharedPreferences("home", android.content.Context.MODE_PRIVATE).getBoolean(MotionBudget.PREF_STILL, false)) {
            android.util.Log.i("SedirTube", "still screen: the preview does not start by itself");
            stop();
            return;
        }
        start();
    };

    private void start() {
        waiting = false;
        if (!front || !isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
        state = "loading";
        revealed = false;
        started = false;
        ending = false;
        ui.removeCallbacks(reveal);
        bar.setScaleX(0);
        player.load(video(), muted);
        ui.removeCallbacks(rest);
        if (!chosen) ui.postDelayed(rest, PREVIEW_MS);
        show();
    }

    /** The preview is over: let the browser go and keep the still with the title. OK, then Play, starts it again. */
    private final Runnable rest = () -> { if (!chosen && !full) stop(); };

    private void stop() {
        ui.removeCallbacks(autoStart);
        waiting = false;
        ui.removeCallbacks(rest);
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
        android.util.Log.d("SedirTube", "state " + s + (full ? " full" : ""));
        state = s;
        if ("1".equals(s)) { failures = 0; started = true; if (!revealed) { ui.removeCallbacks(reveal); ui.postDelayed(reveal, 3200); } }
        if ("0".equals(s)) { ui.postDelayed(() -> step(1), 400); return; }   // ended: the next one
        if (s.startsWith("error") || "timeout".equals(s)) {   // skip a video that cannot be embedded, never spin forever
            if (++failures < list.items.size()) ui.postDelayed(() -> step(1), 1500);
        }
        show();
        if (onNow != null) onNow.run();
    }

    /** YouTube lays its title card over the first seconds of a video; the still stays until it has gone. */
    private final Runnable reveal = () -> { revealed = true; show(); };

    /** Playing, or catching its breath (buffering) after it has played: the picture is still the picture. */
    /**
     * The screen stays on only while a video plays (or loads to play) full screen or with sound. Paused, ended or
     * a muted preview, the TV's screensaver and sleep timer work; before, a paused full-screen video kept it awake.
     */
    static boolean keepAwake(boolean playing, boolean full, boolean muted) { return playing && (full || !muted); }

    private boolean playing() { return "1".equals(state) || started && "3".equals(state); }
    private boolean failed() { return state.startsWith("error") || "timeout".equals(state); }

    private void sound() {
        if (!player.active()) { muted = false; start(); return; }
        muted = !muted;
        if (muted) player.mute(); else player.unmute();
        show();
    }

    /** Mutes a window that plays with sound (prayer time); returns true if it did. */
    boolean quiet() {
        if (muted || !player.active()) return false;
        muted = true;
        player.mute();
        show();
        return true;
    }

    private void playPause() {
        if (!player.active()) { start(); return; }
        player.toggle();
    }

    private void run(int what) {
        chosen = true;
        switch (what) {
            case SOUND: sound(); break;
            case PREV: step(-1); break;
            case PLAY: playPause(); break;
            case NEXT: step(1); break;
            case MUSIC: if (onLists != null) onLists.run(); else TubeShelf.open(act, this); break;   // the one music page: sign-in first if needed, then the user's own lists
            case FULL: if (full) shrink(); else grow(); break;
            case CLOSE: close(); break;
            default: break;
        }
        wake();
    }

    /** Closes the window for good (until it is turned on again under Settings › Sections › YouTube window). */
    private void close() {
        if (full) shrink();
        stop();
        prefs.edit().putBoolean(SHOW, false).apply();
        android.widget.Toast.makeText(getContext(), L.t("YouTube penceresi kapandı. Geri açmak için: menüde YouTube ya da Ayarlar › Bölümler",
                "YouTube window closed. To bring it back: YouTube in the menu, or Settings › Sections"), android.widget.Toast.LENGTH_LONG).show();
        if (onHidden != null) onHidden.run();
    }

    // ---------------------------------------------------------------- full screen
    /** Fills the home screen; Back, or the deck's key, brings it back to its place. */
    private void grow() {
        if (full || !(getParent() instanceof FrameLayout)) return;
        full = true;
        if (onFull != null) onFull.accept(true);
        boxParams = getLayoutParams();
        setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        // The player itself stays at 720p and is scaled up: at full size YouTube picks a quality a TV box's browser
        // cannot keep up with, and every stall brings YouTube's own bar over the picture.
        View parent = (View) getParent();
        float zoom = 1.5f;
        screen.setLayoutParams(new LayoutParams(Math.round(parent.getWidth() / zoom), Math.round(parent.getHeight() / zoom), Gravity.TOP | Gravity.START));
        screen.setPivotX(0);
        screen.setPivotY(0);
        screen.setScaleX(zoom);
        screen.setScaleY(zoom);
        bringToFront();
        setElevation(Ui.px(60));
        setScaleX(1f);
        setScaleY(1f);
        radius = 0;
        invalidateOutline();
        setForeground(null);
        sizes(1.4f);
        sel = FULL;
        hideChrome();
        show();
        requestFocus();   // opened from the Player menu, the focus was on the dock behind: Back and the keys belong here now
    }

    private void shrink() {
        if (!full) return;
        full = false;
        if (onFull != null) onFull.accept(false);
        if (boxParams != null) setLayoutParams(boxParams);
        screen.setLayoutParams(new LayoutParams(-1, -1));
        screen.setScaleX(1f);
        screen.setScaleY(1f);
        setElevation(boxElevation);
        radius = Ui.px(16);
        invalidateOutline();
        sizes(windowScale(getWidth()));
        hideChrome();
        setForeground(isFocused() ? ring() : edge());
        if (isFocused()) { setScaleX(1.03f); setScaleY(1.03f); }
        sel = FULL;
        show();
    }

    /** YouTube shows its own bar for a moment when the player changes size: the still covers it until it has gone. */
    private void hideChrome() {
        if (!playing()) return;
        revealed = false;
        poster.setAlpha(1f);
        ui.removeCallbacks(reveal);
        ui.postDelayed(reveal, 3200);
    }

    /** The home screen left the front (another app, the screen off): stop at once. */
    void leaveHome() { front = false; chosen = false; shrink(); stop(); }

    /** Back in front: start again, silent. */
    void backHome() {
        front = true;
        Object[] p = pending;
        pending = null;
        if (p != null && !((VideoLibrary.Group) p[0]).items.isEmpty()) {   // picked on the YouTube page or in search: it plays here, with sound
            VideoLibrary.Group g = (VideoLibrary.Group) p[0];
            HomeVideo.choose(getContext(), HomeVideo.picks().name.equals(g.name) ? null : g);
            list = HomeVideo.forHome(getContext());
            listKey = HomeVideo.encode(list);
            at = Math.max(0, Math.min(list.items.size() - 1, (Integer) p[1]));
            prefs.edit().putInt(AT, at).apply();
            failures = 0;
            chosen = true;
            muted = false;
            android.util.Log.i("SedirTube", "pick from another page: " + video().id + " with sound");
            ui.removeCallbacks(autoStart);
            waiting = false;
            ui.post(this::start);
            show();
            return;
        }
        reload();
        restart();
    }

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

    // ---------------------------------------------------------------- keys
    private final Runnable sleep = new Runnable() {
        @Override public void run() {
            if (!playing()) { ui.postDelayed(this, DECK_MS); return; }   // paused or loading: the deck waits for the picture
            deckAwake = false;
            show();
        }
    };

    /** Shows the deck; it hides again a few seconds after the last key while a video plays. */
    private void wake() {
        deckAwake = true;
        ui.removeCallbacks(sleep);
        ui.postDelayed(sleep, DECK_MS);
        show();
    }

    private boolean deckUp() { return (isFocused() || full) && deckAwake; }

    /** The keys the deck shows now: full screen has no Close (Back or Shrink leave it). */
    private boolean shown(int i) { return !(full && i == CLOSE); }

    private int move(int from, int d) {
        for (int i = from + d; i >= 0 && i < key.length; i += d) if (shown(i)) return i;
        return -1;
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: {
                if (!deckUp()) { wake(); return true; }
                int next = move(sel, code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                if (next < 0) {   // past the deck's end: out of the window (full screen keeps the focus)
                    if (full) { wake(); return true; }
                    return false;
                }
                sel = next;
                wake();
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (full) { wake(); return true; }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && cameFrom != null) {   // back to the tile Up came from, if it is below the window
                    View b = cameFrom.get();
                    if (b != null && b.isAttachedToWindow() && b.isShown()) {
                        int[] me = new int[2], it = new int[2];
                        getLocationOnScreen(me);
                        b.getLocationOnScreen(it);
                        if (it[1] >= me[1] + getHeight() / 2 && b.requestFocus()) return true;
                    }
                }
                return false;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (e.getRepeatCount() == 0) { e.startTracking(); longOk = false; }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (full) { e.startTracking(); return true; }
                return super.onKeyDown(code, e);
            case KeyEvent.KEYCODE_MENU: return true;   // opens on release, before the home screen takes it for Settings
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: chosen = true; step(1); wake(); return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_MEDIA_REWIND: chosen = true; step(-1); wake(); return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE: chosen = true; playPause(); wake(); return true;
            default: return super.onKeyDown(code, e);
        }
    }

    @Override public boolean onKeyLongPress(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            longOk = true;
            options();
            return true;
        }
        return super.onKeyLongPress(code, e);
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        switch (code) {
            case KeyEvent.KEYCODE_MENU: options(); return true;
            case KeyEvent.KEYCODE_BACK:
                if (full) { shrink(); return true; }
                return super.onKeyUp(code, e);
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (longOk || e.isCanceled()) { longOk = false; return true; }
                if (!deckUp()) { wake(); return true; }   // the first OK shows what it would do
                run(sel);
                return true;
            default: return super.onKeyUp(code, e);
        }
    }

    // ---------------------------------------------------------------- look
    private void show() {
        VideoLibrary.Video v = video();
        boolean playing = playing(), focused = isFocused() || full, up = deckUp();
        boolean loading = !playing && !failed() && !"2".equals(state) && player.active();
        title.setText(v.title);
        count.setText((at + 1) + " / " + list.items.size());
        // what a screen reader and the spoken guide say: the window, the video, sound or silence, playing or paused
        setContentDescription(L.t("YouTube penceresi", "YouTube window") + ", " + v.title + ", "
                + (muted ? L.t("sessiz", "muted") : L.t("sesli", "with sound")) + (playing ? "" : ", " + L.t("duraklatıldı", "paused")));
        sub.setText(L.t("Oynatılamadı, sıradakine geçiliyor", "Unavailable, moving on"));
        row2.setVisibility(failed() ? VISIBLE : GONE);
        action.setText(name(sel));
        action.setVisibility(up ? VISIBLE : GONE);   // with the deck up the selected key's name, else where the list is
        count.setVisibility(up ? GONE : VISIBLE);
        keys.setVisibility(up ? VISIBLE : GONE);
        float deckTo = up || !playing ? 1f : 0f;   // idle and playing: only the picture
        if (deck.getAlpha() != deckTo) deck.animate().alpha(deckTo).translationY(deckTo == 1f ? 0 : Ui.px(12)).setDuration(220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        boolean picture = playing && revealed && !ending;
        if (poster.getAlpha() != (picture ? 0f : 1f)) poster.animate().alpha(picture ? 0f : 1f).setDuration(picture ? 600 : 160).start();
        badge.setVisibility(muted && (playing || loading) && !up ? VISIBLE : GONE);   // with the deck up, its Sound key says it
        boolean progress = playing || "2".equals(state);
        track.setVisibility(progress ? VISIBLE : GONE);
        bar.setVisibility(progress ? VISIBLE : GONE);
        for (int i = 0; i < key.length; i++) {
            ImageView b = key[i];
            b.setVisibility(shown(i) ? VISIBLE : GONE);
            b.setImageResource(icon(i));
            boolean on = i == sel;
            b.setBackground(on ? Ui.rounded(999, Ui.FOCUS, 0) : null);
            b.setColorFilter(on ? Ui.DARK : 0xffffffff);
            b.setContentDescription(name(i));
        }
        setKeepScreenOn(keepAwake(playing, full, muted));
        loadPoster(v);
    }

    private int icon(int i) {
        switch (i) {
            case SOUND: return muted ? R.drawable.t_mute : R.drawable.t_sound;
            case PREV: return R.drawable.t_prev;
            case PLAY: return playing() ? R.drawable.t_pause : R.drawable.t_play;
            case NEXT: return R.drawable.t_next;
            case MUSIC: return R.drawable.t_music;
            case FULL: return full ? R.drawable.t_shrink : R.drawable.t_expand;
            default: return R.drawable.t_close;
        }
    }

    private String name(int i) {
        switch (i) {
            case SOUND: return muted ? L.t("Sesi aç", "Sound on") : L.t("Sessiz", "Mute");
            case PREV: return L.t("Önceki", "Previous");
            case PLAY: return playing() ? L.t("Duraklat", "Pause") : L.t("Oynat", "Play");
            case NEXT: return L.t("Sonraki", "Next");
            case MUSIC: return L.t("Müzik seç", "Choose music");
            case FULL: return full ? L.t("Küçült", "Back to the window") : L.t("Tam ekran", "Full screen");
            default: return L.t("Kapat", "Close");
        }
    }

    // ---------------------------------------------------------------- stills
    private String posterId = "";
    /** Stills already fetched: the home screen is rebuilt often (themes, Studio) and the shelf scrolls back and forth. */
    /** Made on first use, so the window's geometry can be tested without Android. */
    private static final class Stills {
        static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
            @Override protected int sizeOf(String key, Bitmap b) { return b.getByteCount(); }
        };
        static final ExecutorService FETCH = Executors.newFixedThreadPool(3);
        static final Handler MAIN = new Handler(Looper.getMainLooper());
    }

    /** The video's still while it loads or is stopped. */
    private void loadPoster(VideoLibrary.Video v) {
        if (v.id.equals(posterId)) return;
        posterId = v.id;
        final int token = ++posterToken;
        poster.setImageDrawable(null);
        still(v, true, b -> { if (token == posterToken) poster.setImageBitmap(b); });
    }

    /** A video's still, {@code large} for the window, small for the shelf's rows; playlists have none. */
    static void still(VideoLibrary.Video v, boolean large, java.util.function.Consumer<Bitmap> to) {
        if (v.playlist) return;
        String key = (large ? "sd:" : "mq:") + v.id;
        Bitmap cached = Stills.CACHE.get(key);
        if (cached != null) { to.accept(cached); return; }
        Stills.FETCH.execute(() -> {
            Bitmap b = null;
            for (String q : large ? new String[]{"maxresdefault", "sddefault", "hqdefault"} : new String[]{"mqdefault"}) {
                b = fetch("https://i.ytimg.com/vi/" + v.id + "/" + q + ".jpg");
                if (b != null && b.getWidth() > 120) break;
            }
            final Bitmap got = b;
            if (got == null) return;
            Stills.CACHE.put(key, got);
            Stills.MAIN.post(() -> to.accept(got));
        });
    }

    /** A cover from YouTube's own image hosts (list and video art the Data API names), cached with the stills. */
    static void picture(String url, java.util.function.Consumer<Bitmap> to) {
        if (!ytImage(url)) return;
        Bitmap cached = Stills.CACHE.get(url);
        if (cached != null) { to.accept(cached); return; }
        Stills.FETCH.execute(() -> {
            Bitmap b = fetch(url);
            if (b == null) return;
            Stills.CACHE.put(url, b);
            Stills.MAIN.post(() -> to.accept(b));
        });
    }

    static boolean ytImage(String url) {
        if (url == null || !url.startsWith("https://")) return false;
        String host = Uri.parse(url).getHost();
        return host != null && (host.equals("i.ytimg.com") || host.endsWith(".ytimg.com") || host.endsWith(".ggpht.com") || host.endsWith(".googleusercontent.com"));
    }

    private static Bitmap fetch(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(10000);
            c.setInstanceFollowRedirects(false);
            if (c.getResponseCode() != 200 || c.getContentLength() > 3_000_000) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;   // stills have no alpha; half the memory
            try (InputStream in = c.getInputStream()) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---------------------------------------------------------------- options (Menu, or a long OK)
    private void options() {
        String[] items = {L.t("Müzik seç", "Choose music"), L.t("YouTube sayfası (ara, liste yap)", "YouTube page (search, make lists)"),
                L.t("Yeri  ·  ", "Place  ·  ") + cornerName(prefs.getInt(CORNER, AUTO)), L.t("Pencereyi kapat", "Close the window")};
        Access.dialog(new AlertDialog.Builder(getContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("YouTube penceresi", "YouTube window"))
                .setItems(items, (d, w) -> {
                    if (w == 0) TubeShelf.open(act, this);
                    else if (w == 1) { if (onLists != null) onLists.run(); }
                    else if (w == 2) choosePlace();
                    else close();
                })
                .show());
    }

    private void choosePlace() {
        int now = prefs.getInt(CORNER, AUTO);
        String[] names = new String[5];
        for (int i = 0; i < 5; i++) names[i] = cornerName(i - 1);
        Access.dialog(new AlertDialog.Builder(getContext(), android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Pencerenin yeri", "Where the window sits"))
                .setSingleChoiceItems(names, now + 1, (d, w) -> {
                    prefs.edit().putInt(CORNER, w - 1).apply();
                    d.dismiss();
                    if (onPlaced != null) onPlaced.run();
                })
                .show());
    }

    static String cornerName(int c) {
        switch (c) {
            case TOP_LEFT: return L.t("Sol üst", "Top left");
            case TOP_RIGHT: return L.t("Sağ üst", "Top right");
            case BOTTOM_LEFT: return L.t("Sol alt", "Bottom left");
            case BOTTOM_RIGHT: return L.t("Sağ alt", "Bottom right");
            default: return L.t("Otomatik (temanın yeri)", "Automatic (the theme's place)");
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

    /** The smallest the window shrinks to on a crowded screen: 86 %, still about a sixteenth of the screen. */
    static final float MIN_FIT = .86f;

    /**
     * {corner, width, height}: the emptiest corner at full size if it covers nothing; else the largest size down to
     * {@link #MIN_FIT} at which some corner covers nothing; else full size in the corner that covers least.
     */
    static int[] fit(int sw, int sh, int w, int h, int mx, int my, List<int[]> busy) {
        for (float f = 1f; f >= MIN_FIT - 1e-3f; f -= .02f) {
            int fw = Math.round(w * f), fh = Math.round(h * f);
            int c = emptiest(sw, sh, fw, fh, mx, my, busy);
            if (covered(box(c, sw, sh, fw, fh, mx, my), busy) == 0) return new int[]{c, fw, fh};
        }
        return new int[]{emptiest(sw, sh, w, h, mx, my, busy), w, h};
    }

    static long covered(int[] b, List<int[]> busy) {
        long area = 0;
        for (int[] r : busy) {
            long iw = Math.min(b[2], r[2]) - Math.max(b[0], r[0]), ih = Math.min(b[3], r[3]) - Math.max(b[1], r[1]);
            if (iw > 0 && ih > 0) area += iw * ih;
        }
        return area;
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
