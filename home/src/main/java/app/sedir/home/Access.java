package app.sedir.home;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Sedir's own accessibility layer, the same in every screen of the app. Each activity calls {@link #attach} once and
 * passes its keys through {@link #key}; everything else is driven by the settings in the "Erişilebilirlik" group:
 * <ul>
 * <li><b>Spoken guide</b>: reads the focused item aloud in the TV's language, without TalkBack (and stays quiet
 *     when TalkBack runs, so nothing is read twice). Back on the home screen says where you are: time, date, weather.</li>
 * <li><b>Focus lens</b>: the focused item's name, very large and in high contrast, on the other half of the screen.</li>
 * <li><b>Bold focus ring</b>: a thick yellow ring with a black edge around whatever is selected, on any background.</li>
 * <li><b>One-key scanning</b>: the focus walks through the screen by itself; OK alone chooses (a single switch is enough).</li>
 * <li><b>Key slowdown</b>: a second press of the same key within the set time and held-key repeats are ignored (tremor).</li>
 * <li><b>Visual alarm</b>: an alarm flashes the screen with a large message, for those who can't hear it.</li>
 * </ul>
 */
final class Access {
    private Access() { }

    static final String SPEAK = "a11y_speak", LENS = "a11y_lens", RING = "a11y_ring", SCAN = "a11y_scan",
            SCAN_SEC = "a11y_scan_sec", SLOW = "a11y_slow", FLASH = "a11y_flash", CUE = "a11y_cue", RATE = "a11y_rate", TEXT = "a11y_text", ZOOM = "a11y_zoom";
    static final String TAG = "SedirAccess";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static boolean on(Context c, String key) { return prefs(c).getBoolean(key, false); }

    /** Any of Sedir's own helpers in use (the first-run offer and the settings summary use it). */
    static boolean anyOn(Context c) {
        SharedPreferences p = prefs(c);
        return p.getBoolean(SPEAK, false) || p.getBoolean(LENS, false) || p.getBoolean(RING, false) || p.getBoolean(SCAN, false)
                || p.getInt(SLOW, 0) > 0 || p.getBoolean(FLASH, false) || p.getBoolean(CUE, false);
    }

    static final int VISION = 0, MOTOR = 1, HEARING = 2;

    /** A kind of help as one switch (the first-run screen): on when all of its settings are on. */
    static boolean preset(Context c, int kind) {
        SharedPreferences p = prefs(c);
        switch (kind) {
            case VISION: return p.getBoolean(SPEAK, false) && p.getBoolean(LENS, false) && p.getBoolean(RING, false);
            case MOTOR: return p.getBoolean(SCAN, false) && p.getInt(SLOW, 0) > 0;
            default: return p.getBoolean(FLASH, false);
        }
    }

    static void preset(Context c, int kind, boolean on) {
        SharedPreferences.Editor e = prefs(c).edit();
        switch (kind) {
            case VISION: e.putBoolean(SPEAK, on).putBoolean(LENS, on).putBoolean(RING, on); break;
            case MOTOR: e.putBoolean(SCAN, on).putInt(SLOW, on ? 500 : 0); break;
            default: e.putBoolean(FLASH, on);
        }
        e.apply();
        Log.i(TAG, "preset " + kind + " " + on);
    }

    /** TalkBack (or another spoken-feedback service) is running: it reads the screen, so our guide keeps quiet. */
    static boolean talkBack(Context c) {
        AccessibilityManager am = (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am == null || !am.isEnabled()) return false;
        if (am.isTouchExplorationEnabled()) return true;
        java.util.List<android.accessibilityservice.AccessibilityServiceInfo> l =
                am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN);
        return l != null && !l.isEmpty();
    }

    // ------------------------------------------------------------------ speech
    private static TextToSpeech tts;
    private static boolean ready;
    private static String pending;
    private static int said;

    /** Speaks {@code text} when the spoken guide is on (and TalkBack is not); {@code flush} cuts off what was being read. */
    static void say(Context c, String text, boolean flush) {
        if (!on(c, SPEAK) || talkBack(c) || TextUtils.isEmpty(text)) return;
        // a focus name never cuts off an announcement still being read ("Spoken guide on…", the time); only the
        // latest one waits for it, so a fast run of key presses doesn't pile up old names
        long left = announceUntil - SystemClock.uptimeMillis();
        final Context app = c.getApplicationContext();
        if (wait == null) wait = new Handler(Looper.getMainLooper());
        wait.removeCallbacksAndMessages(null);
        if (left > 0) { wait.postDelayed(() -> talk(app, text, false), left); return; }
        talk(c, text, flush);
    }

    /**
     * A short message on the screen ("Wrong PIN", "Couldn't open…"), also read to the end by the spoken guide: Android's
     * own toast is silent to it, so a guide user never heard these. With TalkBack on, TalkBack reads the toast itself.
     */
    static void toast(Context c, CharSequence text, int length) {
        android.widget.Toast.makeText(c, text, length).show();
        Log.i(TAG, "toast: " + text);
        announce(c, String.valueOf(text));
    }

    /** An announcement for guide users: read to the end, the focus names that follow wait for it. */
    static void announce(Context c, String text) {
        if (!on(c, SPEAK) || talkBack(c) || TextUtils.isEmpty(text)) return;
        speak(c, text, true);
    }

    private static long announceUntil;
    private static Handler wait;   // made on first use: unit tests have no main looper

    /** Large text in percent: the setting, or while it was never set, the TV's own text size (Android 12+ lets users scale it). */
    static int textPct(Context c) {
        return prefs(c).getInt(TEXT, 100);   // on top of the TV's own text size, which Ui.text already follows
    }

    /** The last weather line the home screen had, for the information key. */
    static String weather = "";

    /** Sedir's own voice is talking (it plays on the music stream, so it must not count as "something is playing"). */
    static boolean talking() {
        try { return tts != null && tts.isSpeaking(); } catch (Exception e) { return false; }
    }

    /** An announcement whatever the guide setting says (the "say the time" button, the first-run welcome). */
    static void speak(Context c, String text, boolean flush) {
        if (TextUtils.isEmpty(text)) return;
        announceUntil = SystemClock.uptimeMillis() + 600 + text.length() * 75L * 100 / Math.max(50, prefs(c).getInt(RATE, 100));   // about how long it takes to read
        talk(c, text, flush);
    }

    private static void talk(Context c, String text, boolean flush) {
        final Context app = c.getApplicationContext();
        String t = text.trim();
        if (t.isEmpty()) return;
        Log.i(TAG, "say: " + t);
        if (tts == null) {
            pending = t;
            tts = new TextToSpeech(app, status -> {
                if (status != TextToSpeech.SUCCESS) { Log.w(TAG, "tts: no engine (" + status + ")"); tts = null; return; }
                int lang = tts.setLanguage(L.locale());
                if (lang < 0) { Log.w(TAG, "tts: no voice for " + L.locale() + " (" + lang + "), using the default"); tts.setLanguage(Locale.getDefault()); }
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { Log.d(TAG, "tts: speaking " + id); }
                    @Override public void onDone(String id) { Log.d(TAG, "tts: done " + id); }
                    @Override public void onError(String id) { Log.w(TAG, "tts: error " + id); }
                });
                ready = true;
                if (pending != null) { String p = pending; pending = null; out(app, p, true); }
            });
            return;
        }
        if (!ready) { pending = t; return; }
        out(app, t, flush);
    }

    private static void out(Context app, String t, boolean flush) {
        if (tts == null) return;
        tts.setSpeechRate(Math.max(50, Math.min(200, prefs(app).getInt(RATE, 100))) / 100f);
        Bundle b = new Bundle();
        tts.speak(t, flush ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, b, "s" + (++said));
    }

    /** What a blind user wants to know on the home screen: where they are, the time, the date and the weather. */
    static String whereAmI(Context c, String weather) { return whereAmI(c, weather, java.util.Calendar.getInstance()); }

    static String whereAmI(Context c, String weather, java.util.Calendar k) {
        String time = String.format(L.locale(), "%02d:%02d", k.get(java.util.Calendar.HOUR_OF_DAY), k.get(java.util.Calendar.MINUTE));
        String date = new java.text.SimpleDateFormat("EEEE d MMMM", L.locale()).format(k.getTime());
        // the part of the day too: "12:19" alone does not say lunch time to someone who has lost track of the day
        StringBuilder s = new StringBuilder(L.t("Ana ekran. Saat ", "Home screen. It is ")).append(time).append(", ")
                .append(DayPart.local(DayPart.of(k.get(java.util.Calendar.HOUR_OF_DAY)))).append(". ").append(date).append('.');
        if (weather != null && !weather.trim().isEmpty()) s.append(' ').append(L.t("Hava: ", "Weather: ")).append(weather.replace("°", L.t(" derece", " degrees")).replace(" · ", ", ").replace("·", ",").trim()).append('.');
        return s.toString();
    }

    /**
     * The magnifier's pivot on one axis: the enlarged view shows size/k of the screen; that window is centred on the
     * item (or starts where a wider item starts), then kept inside the screen, so the picture always fills it and an item at the edge is still whole.
     */
    static float pivotFor(int from, int to, int size, float k) {
        float window = size / k;
        float left = to - from > window ? from   // wider than the window: its start, where reading begins
                : (from + to) / 2f - window / 2f;
        left = Math.max(0, Math.min(size - window, left));
        return left / (1f - 1f / k);   // the pivot that puts that window on the screen
    }

    // ------------------------------------------------------------------ names
    /** The words a screen reader would say for a view: its description, else the texts inside it, in reading order. */
    static String label(View v) {
        if (v == null) return "";
        if (v instanceof android.widget.AbsListView) {   // a list (a dialog's choices): the row it has selected
            View row = ((android.widget.AbsListView) v).getSelectedView();
            if (row != null) return label(row);
        }
        CharSequence d = v.getContentDescription();
        if (!TextUtils.isEmpty(d)) return d.toString().trim();
        StringBuilder sb = new StringBuilder();
        collect(v, sb, 0);
        return sb.toString().trim();
    }

    private static void collect(View v, StringBuilder sb, int depth) {
        if (sb.length() > 140 || depth > 8 || v.getVisibility() != View.VISIBLE || v.getAlpha() < .05f) return;
        if (depth > 0 && !TextUtils.isEmpty(v.getContentDescription())) { add(sb, v.getContentDescription()); return; }
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (TextUtils.isEmpty(t.getText()) && !TextUtils.isEmpty(t.getHint())) add(sb, t.getHint());   // an empty field says what it is for
            else add(sb, t.getText());
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb, depth + 1);
        }
    }

    private static void add(StringBuilder sb, CharSequence t) {
        if (TextUtils.isEmpty(t)) return;
        String s = t.toString().replace('\n', ' ').replace(" · ", ", ").replace("·", " ").replace("‹", "").replace("›", "").replaceAll("\\s+", " ").trim();
        if (s.isEmpty() || s.matches("[·•|\\-–—:]+")) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append(s);
    }

    // ------------------------------------------------------------------ per screen
    private static final class State {
        final Context a;
        final ViewGroup decor;
        final Runnable back;   // what the scan's Back key does: the activity's Back, or closing the dialog
        final Handler h = new Handler(Looper.getMainLooper());
        Ring ring;
        TextView lens;
        View focus;
        long lastAt;
        int lastCode = -1, eatUp = -1;
        int filterGen;   // the ColorAid.gen this window last drew with
        long scanPauseUntil, okDownAt;
        boolean okLong, okDown;
        final Runnable speakNow = this::speakFocus;
        final Runnable tick = this::tick;
        final android.view.Window win;
        boolean replay;   // a key Sedir sends itself (the scan's OK and Back): passed through untouched
        boolean viewsFirst = true;   // dialogs: Back is offered to the rows before the dialog closes
        long lastOkAt;
        final Runnable held = this::onHeld;
        boolean backToggled;
        Runnable dropCatch;   // takes the shortcut's one-shot Back catch away again
        final Runnable guideToggle = this::toggleGuide;

        /** The shortcut for someone who cannot see the settings: Back held 3 s. Said aloud either way. */
        void toggleGuide() {
            // a Back that closed this window (a panel, a dialog) never brings its release here: that is no hold, and
            // the guide must not switch by itself three seconds later
            if (!decor.isAttachedToWindow() || !decor.hasWindowFocus()) { Log.d(TAG, "guide shortcut: window gone, not a hold"); return; }
            backToggled = true;
            boolean on = !on(a, SPEAK);
            prefs(a).edit().putBoolean(SPEAK, on).apply();
            Log.i(TAG, "guide shortcut: " + (on ? "on" : "off"));
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                // Android 13+ hands Back to the screen as a callback, past the keys: one Back is caught here instead,
                // so the shortcut doesn't also close the screen
                final android.window.OnBackInvokedDispatcher d = win.getOnBackInvokedDispatcher();
                final android.window.OnBackInvokedCallback[] cb = new android.window.OnBackInvokedCallback[1];
                cb[0] = () -> { d.unregisterOnBackInvokedCallback(cb[0]); Log.d(TAG, "guide shortcut: its Back caught"); };
                d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, cb[0]);
                dropCatch = () -> { try { d.unregisterOnBackInvokedCallback(cb[0]); } catch (Exception ignored) { } };
                h.postDelayed(dropCatch, 60_000);   // never released
            }
            speak(a, on ? L.t("Sesli rehber açık", "Spoken guide on") : L.t("Sesli rehber kapalı", "Spoken guide off"), true);
        }

        void onHeld() {
            okLong = true;
            Log.i(TAG, "scan: OK held, Back");
            say(a, L.t("Geri", "Back"), true);
            back.run();
        }

        State(Context a, android.view.Window w, Runnable back) {
            this.a = a; this.win = w; this.decor = (ViewGroup) w.getDecorView();
            // In a dialog, Back goes first to its views as a Back key (a row that listens for it);
            // if none takes it, the dialog is cancelled. A screen runs its own Back. Sending Back through the window would be lost
            // on Android 13+, where Back is a system callback and not a key
            final Runnable own = back;
            this.back = () -> { if ((!viewsFirst || !sendToViews(KeyEvent.KEYCODE_BACK)) && own != null) own.run(); };
        }

        boolean sendToViews(int code) {
            long t = SystemClock.uptimeMillis();
            replay = true;
            try {
                boolean down = win.superDispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
                boolean up = win.superDispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0));
                return down || up;
            } finally { replay = false; }
        }

        void send(int code) {
            android.view.Window.Callback cb = win.getCallback();
            if (cb == null) return;
            long t = SystemClock.uptimeMillis();
            replay = true;
            try {
                boolean d = cb.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
                boolean u = cb.dispatchKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0));
                Log.d(TAG, "replay " + code + " down=" + d + " up=" + u + " on " + decor.findFocus());
            } finally { replay = false; }
        }
        TextView backKey;
        boolean scales;   // large text applies here (settings, pages, dialogs); the home screen has the Kolay theme
        boolean scaled;

        /** Large text: every word on this screen at the chosen size (125–200 %), and back to its own size at 100 %. */
        void scaleText() {
            if (!scales) return;
            int pct = Math.max(100, Math.min(200, textPct(a)));
            if (pct == 100 && !scaled) return;
            scaled = pct != 100;
            scale(decor, pct / 100f);
        }

        private void scale(View v, float k) {
            if (v == lens || v == backKey) return;
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                Object o = t.getTag(R_SIZE), last = t.getTag(R_SET);
                float now = t.getTextSize();
                // a size the screen set itself after ours (a focused row growing) becomes the new base
                boolean fresh = !(o instanceof Float) || !(last instanceof Float) || Math.abs(now - (Float) last) > .5f;
                float base = fresh ? now : (Float) o;
                if (fresh) t.setTag(R_SIZE, base);
                float want = base * k;
                if (Math.abs(now - want) > .5f) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, want);
                t.setTag(R_SET, t.getTextSize());
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) scale(g.getChildAt(i), k);
            }
        }

        void focusMoved(View now) {
            focus = now;
            boolean ringOn = on(a, RING) || (Ui.pack != null && "kolay".equals(Ui.pack.id)), lensOn = on(a, LENS);   // Kolay always shows the bold ring
            if (ringOn && ring == null) { ring = new Ring(a); decor.addView(ring, new FrameLayout.LayoutParams(-1, -1)); }
            if (ring != null) { ring.setVisibility(ringOn ? View.VISIBLE : View.GONE); ring.invalidate(); }
            if (lensOn) showLens(now); else if (lens != null) lens.setVisibility(View.GONE);
            zoom(now);
            if (now != null && on(a, CUE)) cueAt(now);
            h.removeCallbacks(speakNow);
            if (now != null) h.postDelayed(speakNow, 140);   // a fast run of key presses says only where it stops
        }

        private final int[] cueXY = new int[2];

        /** The tone for where the focus is now: its centre across the screen. */
        void cueAt(View v) {
            v.getLocationOnScreen(cueXY);
            int w = decor.getWidth(), hh = decor.getHeight();
            if (w <= 0 || hh <= 0) return;
            Cue.at((cueXY[0] + v.getWidth() / 2f) / w, (cueXY[1] + v.getHeight() / 2f) / hh);
        }

        String spoken = "";

        void speakFocus() {
            if (focus == null || !focus.isAttachedToWindow()) return;
            spoken = label(focus);
            say(a, spoken, true);
        }

        /** After OK: a switch or a value that changed is read again (only the new part when the item stayed). */
        void afterOk() {
            View f = decor.findFocus();
            if (f == null) return;
            zoom(f);   // the magnifier setting itself changes in place
            if (f != focus) { focusMoved(f); return; }
            String now = label(f);
            int arrow = f == arrowFrom ? lastArrow : -1;   // the focus still where the press began
            lastArrow = -1;
            arrowFrom = null;
            if (now.equals(spoken)) {
                // an arrow that moved nothing and changed nothing: the edge of the row or the screen, said so a blind
                // user knows the press was heard and where the items end (a silent press feels like a dead remote)
                String edge = edge(arrow);
                if (edge != null && on(a, SPEAK)) { Log.d(TAG, "edge: " + edge); say(a, edge, true); }
                if (edge != null && on(a, CUE)) Cue.edge();
                return;
            }
            String said = spoken;
            spoken = now;
            String[] o = said.split(", "), n = now.split(", ");
            StringBuilder diff = new StringBuilder();
            for (String part : n) if (!java.util.Arrays.asList(o).contains(part)) diff.append(diff.length() > 0 ? ", " : "").append(part);
            String out = diff.length() > 0 ? diff.toString() : now;
            if (!on(a, SPEAK) && SPEAK.equals(f.getTag())) speak(a, L.t("Sesli rehber kapalı", "Spoken guide off"), true);   // the last thing it says
            else say(a, out, true);
            if (on(a, LENS)) showLens(f);
        }
        final Runnable afterOk = this::afterOk;
        int lastArrow = -1;   // the arrow just released, for afterOk: -1 after OK and the scan's own moves
        View arrowFrom;   // what had the focus when that arrow went down

        /**
         * The screen magnifier: a screen's whole picture enlarged (125–250 %) around the focused item, so what has the
         * focus never leaves the screen and its neighbours come into view as the focus moves. Dialogs keep their size.
         */
        void zoom(View now) {
            if (viewsFirst) return;   // dialogs
            View content = decor.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return;
            float k = Math.max(100, Math.min(250, prefs(a).getInt(ZOOM, 100))) / 100f;
            if (k <= 1.001f) {
                if (content.getScaleX() != 1f) { content.setScaleX(1f); content.setScaleY(1f); }
                return;
            }
            if (now == null || now == backKey || !now.isAttachedToWindow() || !isInside(now, content)) return;
            int cw = content.getWidth(), ch = content.getHeight();
            if (cw == 0 || ch == 0) return;
            if (now.getWidth() > cw * .8f && now.getHeight() > ch * .8f) {   // a full-screen player: shown whole, not cropped
                if (content.getScaleX() != 1f) { content.setScaleX(1f); content.setScaleY(1f); }
                return;
            }
            android.graphics.Rect r = new android.graphics.Rect(0, 0, now.getWidth(), now.getHeight());
            try { ((ViewGroup) content).offsetDescendantRectToMyCoords(now, r); } catch (IllegalArgumentException e) { return; }
            // a wide row is enlarged only as far as it still fits whole, so its value at the right end stays in view
            k = Math.max(1f, Math.min(k, Math.min(cw / (float) Math.max(1, r.width()), ch / (float) Math.max(1, r.height()))));
            if (k <= 1.02f) {
                if (content.getScaleX() != 1f) { content.setScaleX(1f); content.setScaleY(1f); }
                return;
            }
            float px = pivotFor(r.left, r.right, cw, k), py = pivotFor(r.top, r.bottom, ch, k);
            if (content.getPivotX() != px) content.setPivotX(px);
            if (content.getPivotY() != py) content.setPivotY(py);
            if (content.getScaleX() != k) { content.setScaleX(k); content.setScaleY(k); }
        }

        private boolean isInside(View v, View root) {
            for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == root) return true;
            return false;
        }

        void showLens(View now) {
            String t = label(now);
            if (lens == null) {
                lens = new TextView(a);
                lens.setTextColor(0xFFFFE14D);
                lens.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                lens.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(54));
                lens.setGravity(Gravity.CENTER);
                lens.setMaxLines(2);
                lens.setEllipsize(TextUtils.TruncateAt.END);
                lens.setBackground(Ui.rounded(22, 0xF2000000, 0));
                lens.setPadding(Ui.px(40), Ui.px(18), Ui.px(40), Ui.px(20));
                lens.setFocusable(false);
                lens.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                decor.addView(lens, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP));
            }
            if (t.isEmpty() || now == null) { lens.setVisibility(View.GONE); return; }
            lens.setText(t);
            lens.setMaxWidth(decor.getWidth() > 0 ? decor.getWidth() * 8 / 10 : Ui.px(1500));
            // on the half of the screen the focus is not on, so it never covers what it names
            int[] p = new int[2];
            now.getLocationInWindow(p);
            boolean low = p[1] + now.getHeight() / 2 > decor.getHeight() / 2;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) lens.getLayoutParams();
            lp.gravity = Gravity.CENTER_HORIZONTAL | (low ? Gravity.TOP : Gravity.BOTTOM);
            lp.topMargin = lp.bottomMargin = Ui.px(36);
            lens.setLayoutParams(lp);
            lens.setVisibility(View.VISIBLE);
            lens.bringToFront();
        }

        /** One-key scanning: moves the focus to the next item on the screen, in reading order, and starts over at the end. */
        void tick() {
            h.removeCallbacks(tick);
            if (!decor.isAttachedToWindow()) return;
            boolean scan = on(a, SCAN);
            long wait = scan ? Math.max(1, Math.min(8, prefs(a).getInt(SCAN_SEC, 2))) * 1000L : 2000L;
            backKey(scan);
            if (scan && decor.hasWindowFocus() && SystemClock.uptimeMillis() >= scanPauseUntil) step();
            h.postDelayed(tick, wait);
        }

        /** While scanning, a "Back" key at the bottom right is part of the walk: one switch can always go back. */
        void backKey(boolean scan) {
            if (!scan) { if (backKey != null) { decor.removeView(backKey); backKey = null; } return; }
            if (backKey != null) return;
            backKey = new TextView(a);
            backKey.setText("◀  " + L.t("Geri", "Back"));
            backKey.setTextColor(0xFFFFFFFF);
            backKey.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            backKey.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(34));
            backKey.setPadding(Ui.px(30), Ui.px(14), Ui.px(34), Ui.px(16));
            backKey.setFocusable(true);
            backKey.setContentDescription(L.t("Geri", "Back"));
            backKey.setOnFocusChangeListener((v, has) -> {
                backKey.setBackground(Ui.rounded(18, has ? 0xFFFFE14D : 0xE6000000, has ? 0 : 0xFFFFFFFF));
                backKey.setTextColor(has ? 0xFF000000 : 0xFFFFFFFF);
            });
            backKey.setBackground(Ui.rounded(18, 0xE6000000, 0xFFFFFFFF));
            backKey.setOnClickListener(v -> back.run());
            // bottom right: the corner screens, panels and dialogs keep emptiest (titles are at the top, the music
            // drawer's own buttons and the theme's name at the bottom left)
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
            lp.rightMargin = lp.bottomMargin = Ui.px(28);
            decor.addView(backKey, lp);
        }

        void step() {
            List<View> all = targets(decor);
            if (all.isEmpty()) return;
            View cur = decor.findFocus();
            ScanKeys.Row row = ScanKeys.openRow(cur);
            if (row != null) all = row.keys();   // an open keyboard row: its keys only, until one is chosen
            if (cur instanceof android.widget.AbsListView) {   // a list's rows are walked one by one before moving on
                android.widget.AbsListView lv = (android.widget.AbsListView) cur;
                int p = lv.getSelectedItemPosition();
                if (p < lv.getCount() - 1) {
                    lv.setSelection(p + 1);
                    h.postDelayed(() -> { Log.d(TAG, "scan: " + label(lv)); afterOk(); }, 60);
                    return;
                }
            }
            int i = all.indexOf(cur);
            for (int k = 1; k <= all.size(); k++) {   // an item that refuses the focus is passed over, never stuck on
                View next = all.get((i + k) % all.size());
                if (next != cur && next.requestFocus()) {
                    if (next instanceof android.widget.AbsListView) {   // a list starts at its top
                        ((android.widget.AbsListView) next).setSelection(0);
                        h.postDelayed(() -> Log.d(TAG, "scan: " + label(next)), 60);
                    } else Log.d(TAG, "scan: " + label(next));
                    return;
                }
            }
        }
    }

    /** The items a scan visits: focusable and shown (also those scrolled out of sight); top to bottom in rows, then left to right. */
    static List<View> targets(ViewGroup root) {
        ArrayList<View> found = new ArrayList<>();
        root.addFocusables(found, View.FOCUS_FORWARD, View.FOCUSABLES_ALL);
        ArrayList<View> out = new ArrayList<>();
        final java.util.HashMap<View, int[]> at = new java.util.HashMap<>();
        for (View v : found) {
            if (!v.isShown() || v.getWidth() == 0 || v.getHeight() == 0) continue;
            int[] p = new int[2];
            v.getLocationInWindow(p);
            // items scrolled out of sight stay in, so requestFocus scrolls them into view. A RecyclerView lays out only
            // the rows near the screen: focusing the last one scrolls it on, and the next step finds the new rows
            at.put(v, new int[]{p[0] + v.getWidth() / 2, p[1] + v.getHeight() / 2});
            out.add(v);
        }
        final int row = Math.max(1, Ui.px(60));
        Collections.sort(out, (x, y) -> {
            int[] a = at.get(x), b = at.get(y);
            int ra = a[1] / row, rb = b[1] / row;
            return ra != rb ? Integer.compare(ra, rb) : Integer.compare(a[0], b[0]);
        });
        return out;
    }

    /** Hooks the screen of {@code a} up: focus speech, lens, ring and scanning. Call once, after setContentView. */
    static void attach(Activity a) {
        final State s = new State(a, a.getWindow(), a::onBackPressed);
        s.viewsFirst = false;   // a screen's own Back knows its panels (search included); a key could be taken by a tile
        s.scales = !(a instanceof MainActivity);
        hook(s);
    }

    /**
     * The same help in a dialog (Sedir's questions and choices): the guide reads its buttons, the lens and ring follow,
     * scanning walks through them with its own Back key, and the slowdown filters its keys. Returns the dialog.
     */
    static <D extends android.app.Dialog> D dialog(D d) {
        if (d == null || d.getWindow() == null) return d;
        final State s = new State(d.getContext(), d.getWindow(), d::cancel);
        s.scales = true;
        hook(s);
        d.setOnKeyListener((di, code, e) -> keyIn(s, e));
        s.h.post(() -> s.focusMoved(s.decor.findFocus()));
        return d;
    }

    private static void hook(State s) {
        s.decor.setTag(R_TAG, s);
        ViewTreeObserver vto = s.decor.getViewTreeObserver();
        vto.addOnGlobalFocusChangeListener((was, now) -> { if (was != now) s.focusMoved(now); });
        vto.addOnGlobalLayoutListener(s::scaleText);   // new rows (a rebuilt settings list) get the large text too
        s.filterGen = ColorAid.gen - 1;   // the first draw puts the colour filter on
        ColorAid.watch(s.decor);
        vto.addOnPreDrawListener(() -> {
            if (s.filterGen != ColorAid.gen) { s.filterGen = ColorAid.gen; ColorAid.put(s.decor, ColorAid.mode(s.a)); }
            s.zoom(s.focus);   // a list that scrolls after the focus moved: the magnifier follows it
            if (s.ring != null && s.ring.getVisibility() == View.VISIBLE) s.ring.track(s.focus);
            return true;
        });
        s.h.postDelayed(s.tick, 1500);
    }

    private static final int R_TAG = 0x5ED1A11, R_SIZE = 0x5ED1A12, R_SET = 0x5ED1A13;

    private static State state(Activity a) {
        Object o = a.getWindow().getDecorView().getTag(R_TAG);
        return o instanceof State ? (State) o : null;
    }

    /** The screen came to the front again: say where the focus is and pick up any change made in the settings. */
    static void resumed(Activity a) {
        State s = state(a);
        if (s == null) return;
        View f = s.decor.findFocus();
        s.focusMoved(f);
        s.h.removeCallbacks(s.tick);
        s.h.postDelayed(s.tick, 1500);
    }

    /**
     * Every key of an attached screen comes here first. Returns true when the key is used up: a press ignored by
     * the slowdown (and its release), or the first key that stops a flashing alarm.
     */
    static boolean key(Activity a, KeyEvent e) {
        State s = state(a);
        return s != null && keyIn(s, e);
    }

    private static boolean keyIn(State s, KeyEvent e) {
        if (s.replay) return false;
        Context a = s.a;
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_POWER || code == KeyEvent.KEYCODE_VOLUME_UP
                || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        if (code == KeyEvent.KEYCODE_INFO || code == KeyEvent.KEYCODE_GUIDE || code == KeyEvent.KEYCODE_CAPTIONS) {
            if (e.getAction() == KeyEvent.ACTION_UP) speak(a, whereAmI(a, weather) + " " + label(s.decor.findFocus()), true);
            return true;   // the information key: where am I, for everyone
        }
        boolean okKey = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
        if (okKey && on(a, SCAN)) {   // scanning: a long press on OK is Back, so a long list never traps a one-switch user
            long t = SystemClock.uptimeMillis();
            // the press is held back from the screen: a short one is sent on as one OK when it ends, a long one is
            // only Back. So an item's own long-press menu never opens at the same moment as Back
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                // the walk holds still while OK is down, so a slow press chooses the item it began on
                // a full second held is Back, by the clock, whether or not the remote sends repeats; a slow or shaky
                // half-second press is still OK
                if (e.getRepeatCount() == 0) {
                    s.okDownAt = t; s.okLong = false; s.okDown = true; s.scanPauseUntil = t + 60_000;
                    s.h.removeCallbacks(s.held);
                    s.h.postDelayed(s.held, 1000);
                }
                return true;
            }
            if (e.getAction() == KeyEvent.ACTION_UP) {
                s.scanPauseUntil = t + 2500;
                s.h.removeCallbacks(s.held);
                if (e.isCanceled()) { s.okDown = false; s.okLong = false; return true; }   // the window lost focus mid-press: no OK
                // a release whose press was on another screen (the one a held OK just closed) chooses nothing here
                if (!s.okDown) return true;
                s.okDown = false;
                if (s.okLong) { s.okLong = false; return true; }
                int slowMs = prefs(a).getInt(SLOW, 0);
                if (slowMs > 0 && t - s.lastOkAt < slowMs) { Log.d(TAG, "slow: OK ignored"); return true; }
                s.lastOkAt = t;
                s.lastArrow = -1;
                s.send(code);
                s.h.removeCallbacks(s.afterOk);
                s.h.postDelayed(s.afterOk, 450);
                return true;
            }
        }
        if (code == KeyEvent.KEYCODE_BACK) {   // Back held for 3 seconds turns the spoken guide on or off, on any screen
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                s.backToggled = false;
                s.h.removeCallbacks(s.guideToggle);
                s.h.postDelayed(s.guideToggle, 3000);
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                s.h.removeCallbacks(s.guideToggle);
                if (s.backToggled) {   // the shortcut, not a Back
                    s.backToggled = false;
                    if (s.dropCatch != null) {   // the release's own Back callback (if any) comes right after it; a later Back is a real one
                        s.h.removeCallbacks(s.dropCatch);
                        s.h.postDelayed(s.dropCatch, 400);
                    }
                    return true;
                }
            }
        }
        int slow = prefs(a).getInt(SLOW, 0);
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            long now = SystemClock.uptimeMillis();
            boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
            if (slow > 0 && ((e.getRepeatCount() > 0 && !ok) || (e.getRepeatCount() == 0 && code == s.lastCode && now - s.lastAt < slow))) {
                s.eatUp = code;
                Log.d(TAG, "slow: ignored " + KeyEvent.keyCodeToString(code) + (e.getRepeatCount() > 0 ? " (held)" : " after " + (now - s.lastAt) + " ms"));
                return true;
            }
            if (e.getRepeatCount() == 0) { s.lastCode = code; s.lastAt = now; s.arrowFrom = s.decor.findFocus(); }
            // scanning: OK chooses, and the next screen gets a moment before the walk goes on
            s.scanPauseUntil = now + (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER ? 2500 : 4000);
        } else if (e.getAction() == KeyEvent.ACTION_UP && s.eatUp == code) {
            s.eatUp = -1;
            return true;
        } else if (e.getAction() == KeyEvent.ACTION_UP && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {   // a list row or a value that changed in place
            s.lastArrow = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER ? -1 : code;
            s.h.removeCallbacks(s.afterOk);
            s.h.postDelayed(s.afterOk, 450);   // Left / Right change values in the settings
        }
        return false;
    }

    /** What the guide says when an arrow finds nothing more that way; null for OK and other keys. */
    static String edge(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return L.t("Solda başka öğe yok", "Nothing more to the left");
            case KeyEvent.KEYCODE_DPAD_RIGHT: return L.t("Sağda başka öğe yok", "Nothing more to the right");
            case KeyEvent.KEYCODE_DPAD_UP: return L.t("Yukarıda başka öğe yok", "Nothing more above");
            case KeyEvent.KEYCODE_DPAD_DOWN: return L.t("Aşağıda başka öğe yok", "Nothing more below");
            default: return null;
        }
    }

    // ------------------------------------------------------------------ bold focus ring
    private static final class Ring extends View {
        private final Paint black = new Paint(Paint.ANTI_ALIAS_FLAG), yellow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final int[] p = new int[2], me = new int[2];
        private boolean has;

        Ring(Context c) {
            super(c);
            setFocusable(false);
            setClickable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            black.setStyle(Paint.Style.STROKE);
            black.setStrokeWidth(Ui.px(14));
            black.setColor(0xFF000000);
            yellow.setStyle(Paint.Style.STROKE);
            yellow.setStrokeWidth(Ui.px(7));
            yellow.setColor(0xFFFFE14D);
        }

        void track(View v) {
            if (v instanceof android.widget.AbsListView) {   // a list: the ring goes round its selected row
                View row = ((android.widget.AbsListView) v).getSelectedView();
                if (row != null) v = row;
            }
            boolean had = has;
            RectF old = new RectF(r);
            has = v != null && v.isAttachedToWindow() && v.isShown();
            if (has) {
                v.getLocationInWindow(p);
                getLocationInWindow(me);
                float sx = v.getScaleX(), sy = v.getScaleY();
                for (android.view.ViewParent q = v.getParent(); q instanceof View; q = q.getParent()) { sx *= ((View) q).getScaleX(); sy *= ((View) q).getScaleY(); }   // the magnifier
                float w = v.getWidth() * sx, hh = v.getHeight() * sy;
                float m = Ui.px(10);
                r.set(p[0] - me[0] - m, p[1] - me[1] - m, p[0] - me[0] + w + m, p[1] - me[1] + hh + m);
            }
            if (had != has || !old.equals(r)) invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            if (!has) return;
            float rad = Ui.px(18);
            c.drawRoundRect(r, rad, rad, black);
            c.drawRoundRect(r, rad, rad, yellow);
        }
    }

    // ------------------------------------------------------------------ visual alarm
    /** A full screen that slowly flashes amber and black with a large message until any key is pressed (or 10 minutes). */
    public static final class FlashScreen extends Activity {
        private final Handler h = new Handler(Looper.getMainLooper());
        private int n;
        private FrameLayout box;
        private TextView msg;
        private final Runnable blink = new Runnable() {
            @Override public void run() {
                // amber and black, one change a second: well under the 3-flashes-a-second limit for photosensitive
                // viewers, no saturated red, and the words readable in both
                boolean lit = n++ % 2 == 0;
                box.setBackgroundColor(lit ? 0xFFFFC24D : 0xFF000000);
                msg.setTextColor(lit ? 0xFF000000 : 0xFFFFC24D);
                if (n < 600) h.postDelayed(this, 1000);
                else finish();
            }
        };

        @Override protected void onCreate(Bundle saved) {
            super.onCreate(saved);
            Back.claim(this);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
            box = new FrameLayout(this);
            msg = new TextView(this);
            String title = getIntent().getStringExtra("title");
            msg.setText((title == null || title.isEmpty() ? L.t("ALARM", "ALARM") : title) + "\n" + L.t("Uyarıyı kapatmak için bir tuşa basın", "Press any key to close this warning"));
            msg.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(96));
            msg.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            msg.setGravity(Gravity.CENTER);
            box.addView(msg, new FrameLayout.LayoutParams(-1, -1));
            box.setFocusable(true);
            setContentView(box);
            ColorAid.cover(getWindow().getDecorView());
            box.requestFocus();
            Log.i(TAG, "flash: alarm on screen");
            h.post(blink);
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            int c = e.getKeyCode();
            if (c == KeyEvent.KEYCODE_VOLUME_UP || c == KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(e);
            if (e.getAction() == KeyEvent.ACTION_UP) { Log.i(TAG, "flash: stopped by key"); finish(); }
            return true;
        }

        @SuppressWarnings("deprecation")
        @Override public void onBackPressed() { finish(); }

        @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy(); }
    }

    /** Shows the flashing alarm when the visual alarm is on. */
    static void flash(Context c, String title) {
        if (!on(c, FLASH)) return;
        try {
            c.startActivity(new android.content.Intent(c, FlashScreen.class).putExtra("title", title)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Exception e) { Log.w(TAG, "flash: " + e); }
    }
}
