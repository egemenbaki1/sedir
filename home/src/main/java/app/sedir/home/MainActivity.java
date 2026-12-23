package app.sedir.home;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String[] DAYS = L.tr() ? new String[]{"Pazar", "Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi"} : new String[]{"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] MONTHS = L.tr() ? new String[]{"Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"} : new String[]{"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    /** The home screen stayed up: earlier crashes no longer hand Home to the TV's own home screen. */
    private final Runnable stayedUp = () -> CrashLoop.clear(this);
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private int sleepSeq, castSeq, cleanSeq;

    private void runBg(Runnable r) {
        if (!bg.isShutdown()) {
            try { bg.execute(r); } catch (java.util.concurrent.RejectedExecutionException ignored) { }
        }
    }

    private void postUi(Runnable r) { ui.post(() -> { if (!isDestroyed()) r.run(); }); }

    /** adb test hooks that read files are honoured only in debuggable (agent / TV test) builds. */
    private boolean debugBuild() { return (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0; }

    /** {@code f} in canonical form if it lies inside the app's own files or external files folder, else null. */
    private java.io.File ownDir(java.io.File f) {
        try {
            java.io.File c = f.getCanonicalFile();
            for (java.io.File root : new java.io.File[]{getFilesDir(), getExternalFilesDir(null)}) {
                if (root == null) continue;
                String r = root.getCanonicalPath();
                if (c.getPath().equals(r) || c.getPath().startsWith(r + java.io.File.separator)) return c;
            }
        } catch (java.io.IOException ignored) { }
        return null;
    }

    private int screenW, screenH;
    private FrameLayout root, main;
    private ImageView wallA, wallB, wallFront;
    private VideoWall loopWall;
    private DecorLayerView decorLayer;
    private ParticleView particleView;
    private EffectsHost effectsHost;

    private Bitmap frontBitmap;
    private int shownWall = -1;
    private ValueAnimator drift;

    private TextView hours, date, wallName;
    private HorizontalScrollView shelfScroll;
    private LinearLayout shelf, dock;
    private Card lastCard;
    private View lastDock;
    private FrameLayout drawer;
    private GridLayout grid;

    private final List<AppItem> apps = new ArrayList<>();
    private String shelfSignature = "";

    // ------------------------------------------------------------------ yaşam döngüsü
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (debugBuild() && getIntent() != null && getIntent().getBooleanExtra("crashtest", false))   // adb: CrashLoop check
            throw new IllegalStateException("crashtest");
        Back.claim(this);   // Back reaches onBackPressed() on every Android version
        Weather.init(this);
        getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(this::barFocusLift);
        instance = new java.lang.ref.WeakReference<>(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        // The last home-screen button the user moved to. Every panel (sleep, dim, alarm, today, ...) gives the
        // focus back to it when it closes. Moves made while a panel is open, and the automatic jump when a
        // focused panel is removed (the old view is already detached), are not recorded.
        getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener((o, n) -> {
            if (effectsHost != null && n != null && n.isShown() && screenW > 0) {
                int[] p = new int[2];
                n.getLocationInWindow(p);
                effectsHost.setFocusNormX((p[0] + n.getWidth() * 0.5f) / (float) screenW);
            }
            if (n == null || o == null || !o.isAttachedToWindow() || panelOpen()) return;
            if (drawer != null && drawer.getVisibility() == View.VISIBLE) return;
            lastDock = n;
            int[] p = new int[2];
            n.getLocationInWindow(p);
            lastDockAt = new int[]{p[0] + n.getWidth() / 2, p[1] + n.getHeight() / 2};
        });
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
        screenH = Math.min(dm.widthPixels, dm.heightPixels);
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        // Ui.init creates theme_id. Record the migration decision before that first write.
        if (!prefs.contains(SetupDraft.DONE)) {
            boolean existing = prefs.contains("theme_id") || prefs.contains("theme") || prefs.contains("wall");
            prefs.edit().putBoolean(SetupDraft.DONE, existing).apply();
        }
        Ui.init(this, screenW);
        Walls.init(this);

        buildUi();
        setContentView(root);
        ui.postDelayed(this::focusMovedApp, 500);
        // "Navigation sound" (off by default): a quiet click on every focus move, like FLauncher's
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            if (was == null || now == null || was == now || !prefs.getBoolean(app.sedir.home.Settings.NAV_SOUND, false)) return;
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) am.playSoundEffect(android.media.AudioManager.FX_FOCUS_NAVIGATION_DOWN, 0.4f);
            if (debugBuild()) android.util.Log.d("SedirSound", "nav click");
        });   // after "Move left / right": the focus stays on the app that moved
        if (Dim.level(this) < 100) Dim.apply(this, Dim.level(this));
        NightReceiver.rearm(this);   // gece modu alarmları (cihaz yeniden başlayınca da)
        Alarms.rearm(this);          // YouTube alarmları
        RemoteService.start(this);   // background upkeep: the "still watching?" check

        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packageReceiver, pf);

        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm != null) cm.registerDefaultNetworkCallback(netCallback);

        loadApps();
        rebuildShelf(true);
        gridDirty = true;   // the all-apps grid is built when it is first opened
        Runnable overlaySync = () -> {
            if (effectsHost != null) effectsHost.setOverlayPaused(Asleep.isShowing() || Screensaver.isActive());
            syncSceneMotion();
        };
        Asleep.setStateListener(overlaySync);
        Screensaver.setStateListener(overlaySync);
        overlaySync.run();
        showWallpaper(false);
        // süreç yeniden başladıysa (ör. arka planda kapatıldıysa) açılış isteğindeki tema/panel seçimini de uygula
        if (!prefs.getBoolean(SetupDraft.DONE, false)) openSetup();
        Intent start = getIntent();
        if (debugBuild() && start != null && start.getExtras() != null) ui.post(() -> onNewIntent(start));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (dimPanel != null && Dim.allowed(this)) { Dim.apply(this, dimLevel); showDim(); }
        resumed = true;
        shown = true;
        startupOpen();
        String stopWhy = Lock.stopReason(this);   // time ran out while another app was in front
        if (stopWhy != null) ui.post(() -> lockStop(stopWhy));
        ui.removeCallbacks(stayedUp);
        ui.postDelayed(stayedUp, CrashLoop.STABLE_MS);
        if (tube != null) tube.backHome();
        if (placeOnResume) { placeOnResume = false; placeWaits = 0; main.post(this::placeTube); }
        if (czScene != null) { czScene.setActive(true); for (Caz.Candle cd : czCandles) cd.setActive(true); }
        tick();
        ui.removeCallbacks(meterRunnable);
        ui.post(meterRunnable);
        if (hub != null) hub.start();
        ui.postDelayed(() -> { if (resumed && setup == null && hasWindowFocus() && !isFinishing()) HomeReminder.maybeShow(this, prefs); }, 2500);
        if (heroTitle != null && !heroItems.isEmpty()) { ui.removeCallbacks(heroRunnable); ui.postDelayed(heroRunnable, 12000); }
        refreshLight();
        String pendingTheme = ThemeDropActivity.pendingThemeId;
        if (pendingTheme != null) switchToImportedTheme(pendingTheme);
        // Coming back home must be instant: no package scan on the main thread. Usage counts may have changed
        // (an app was just opened), so re-sort the list we have; rescan in the background only when packages
        // changed or the last scan is old.
        if (apps.isEmpty()) loadApps();   // released while away (low memory): the shelf needs them now
        else resortApps();
        rebuildShelf(false, true);
        refreshHomeContinue();
        if (appsDirty || android.os.SystemClock.elapsedRealtime() - appsScannedAt > 10 * 60_000L) reloadAppsAsync();
        showWallpaper(false);
        if (drift != null) drift.resume();
        if (loopWall != null) loopWall.resume();
        if (ufSky != null) { ufSky.setActive(true); ufUpdateSky(false); }
        if (dpScene != null) dpScene.setActive(true);
        if (adScene != null) { adScene.setActive(true); adUpdateTime(); }
        if (pkScene != null) pkScene.setActive(true);
        if (ksScene != null) { ksScene.setActive(true); ksScene.setNight(ksNight()); }
        if (lzScene != null) lzScene.setActive(true);
        if (dkScene != null) dkScene.setActive(true);
        if (modRack != null) modRack.setActive(true);
        if (modCable != null) modCable.setActive(true);
        if (flPoster != null) { flPoster.setActive(true); flRefreshPair(); flRefreshMusic(); }
        if (rkScene != null) rkScene.setActive(true);
        if (artScene != null) artScene.setActive(true);
        syncSceneMotion();   // the screensaver / "asleep" window can be up while the home stays resumed
        if (alarmList != null) { fillAlarms(); refreshAlarmLabel(); }   // back from the new-alarm page
        if (effectsHost != null) {
            effectsHost.setOverlayPaused(Asleep.isShowing() || Screensaver.isActive());
            effectsHost.setResumed(true);
        }
        if (restoreFocus()) return;
        if (drawer.getVisibility() != View.VISIBLE && getCurrentFocus() == null) focusFirstCard();
    }

    private boolean panelOpen() {
        return setup != null || picker != null || lightPanel != null || dimPanel != null || sleepPanel != null || todayPanel != null || tubePanel != null || zaplaPanel != null || powerPanel != null
                || maintPanel != null || alarmPanel != null || wallPanel != null;
    }

    /** Where the focus was when the screen was left (window coordinates & card pkg), so coming back lands on the same card. */
    private int[] lastFocusAt;
    private String lastFocusPkg;

    private void rememberFocus() {
        if (panelOpen()) return;   // a panel keeps its own focus; remember the home screen spot under it
        View f = getCurrentFocus();
        if (f == null || !f.isShown()) { lastFocusAt = null; lastFocusPkg = null; return; }
        int[] p = new int[2];
        f.getLocationInWindow(p);
        lastFocusAt = new int[]{p[0] + f.getWidth() / 2, p[1] + f.getHeight() / 2};
        lastFocusPkg = (f instanceof Card && ((Card) f).app != null) ? ((Card) f).app.pkg : null;
    }

    /**
     * Puts the focus back where it was before an app was opened. Matches the remembered card package
     * first (since usage reordering shifts shelf positions), then falls back to nearest coordinates.
     */
    private boolean restoreFocus() {
        if (panelOpen()) return false;
        if (lastFocusPkg != null && shelf != null && drawer.getVisibility() != View.VISIBLE) {
            for (int i = 0; i < shelf.getChildCount(); i++) {
                View v = shelf.getChildAt(i);
                if (v instanceof Card && ((Card) v).app != null && lastFocusPkg.equals(((Card) v).app.pkg)) {
                    if (v != getCurrentFocus()) v.requestFocus();
                    final int idx = i;
                    shelf.post(() -> scrollShelfTo(idx));
                    return true;
                }
            }
        }
        return focusNear(lastFocusAt);
    }

    /** Where {@link #lastDock} was, for when a rebuild (theme, shortcuts) replaced it. */
    private int[] lastDockAt;

    /** After a panel closes: back to the button that opened it, or to the same spot if the screen was rebuilt. */
    private void focusBack() {
        flushDeferredShelf();
        if (lastDock != null && lastDock.isAttachedToWindow()) { lastDock.requestFocus(); return; }
        if (lastDockAt == null) { focusFirstCard(); return; }
        // the screen was just rebuilt: wait for the new layout so positions are real
        final int[] at = lastDockAt;
        ui.postDelayed(() -> { if (!panelOpen() && !(tube != null && tube.isFull()) && !focusNear(at)) focusFirstCard(); }, 150);
    }

    private boolean focusNear(int[] at) {
        if (at == null) return false;
        ViewGroup scope = drawer.getVisibility() == View.VISIBLE ? drawer : (ViewGroup) getWindow().getDecorView();
        ArrayList<View> all = scope.getFocusables(View.FOCUS_FORWARD);
        View best = null;
        long bestD = Long.MAX_VALUE;
        int[] p = new int[2];
        for (View v : all) {
            if (!v.isShown() || v.getWidth() == 0) continue;
            v.getLocationInWindow(p);
            long dx = p[0] + v.getWidth() / 2 - at[0], dy = p[1] + v.getHeight() / 2 - at[1];
            long d = dx * dx + dy * dy;
            if (d < bestD) { bestD = d; best = v; }
        }
        if (best == null) return false;
        if (best != getCurrentFocus()) best.requestFocus();
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // Pencere hazır olduğunda hiçbir şey odakta değilse ilk karta odaklan
        if (hasFocus && drawer.getVisibility() != View.VISIBLE) {
            // Pencere hazır olduktan kısa süre sonra: kart ya da hızlı menü odakta değilse ilk karta odaklan
            ui.postDelayed(() -> {
                if (restoreFocus()) { lastFocusAt = null; lastFocusPkg = null; return; }   // back from an app: same spot as before
                View f = getCurrentFocus();
                boolean ok = panelOpen() || readerPanel != null || f instanceof Card || (f != null && f.getParent() == dock) || (f != null && hub.owns(f)) || (f != null && music != null && music.owns(f));
                if (!ok && drawer.getVisibility() != View.VISIBLE) focusBack();
            }, 250);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (widgetHost != null) try { widgetHost.stopListening(); } catch (Exception ignored) { }   // widgets update only while seen
        if (setup != null) setup.leftHome();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (widgetHost != null) try { widgetHost.startListening(); } catch (Exception ignored) { }
        if (setup != null) setup.cameBack();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        shown = false;
        ui.removeCallbacks(stayedUp);
        if (tube != null) tube.leaveHome();
        rememberFocus();
        ui.removeCallbacks(tickRunnable);
        ui.removeCallbacks(blinkRunnable);
        ui.removeCallbacks(meterRunnable);
        ui.removeCallbacks(heroRunnable);
        if (hub != null) hub.stop();
        if (drift != null) drift.pause();
        if (loopWall != null) loopWall.pause();
        if (ufSky != null) ufSky.setActive(false);
        if (effectsHost != null) effectsHost.setResumed(false);
        if (dpScene != null) dpScene.setActive(false);
        if (czScene != null) { czScene.setActive(false); for (Caz.Candle cd : czCandles) cd.setActive(false); }
        if (adScene != null) adScene.setActive(false);
        if (pkScene != null) pkScene.setActive(false);
        if (ksScene != null) ksScene.setActive(false);
        if (lzScene != null) lzScene.setActive(false);
        if (dkScene != null) dkScene.setActive(false);
        if (modRack != null) modRack.setActive(false);
        if (modCable != null) modCable.setActive(false);
        if (flPoster != null) flPoster.setActive(false);
        if (rkScene != null) rkScene.setActive(false);
        if (artScene != null) artScene.setActive(false);
    }

    /**
     * Theme scene loops run only while the home is resumed and no screensaver or "asleep" prompt covers it
     * (on Android 9 both open as windows and the activity stays resumed).
     */
    private void syncSceneMotion() {
        boolean on = resumed && !Asleep.isShowing() && !Screensaver.isActive();
        if (dpScene != null) dpScene.setActive(on);
        if (pkScene != null) pkScene.setActive(on);
        if (lzScene != null) lzScene.setActive(on);
        if (modRack != null) modRack.setActive(on);
        if (modCable != null) modCable.setActive(on);
        if (flPoster != null) flPoster.setActive(on);
        if (rkScene != null) rkScene.setActive(on);
        if (artScene != null) artScene.setActive(on);
    }

    private Hub hub;
    private MusicCard music;

    /** Duvardaki müzik çaları ekler (Ana ekranı düzenle → bölümlerden kapatılabilir). */
    private View playerTarget;

    /** Some scenes paint their own player on a canvas. Give its exact area a focus outline. */
    private void configurePlayer() {
        playerTarget = null;
        if (!prefs.getBoolean("show_music", true) || !Ui.pack.slot("music").show) return;
        for (int i = 0; i < main.getChildCount(); i++) {
            View v = main.getChildAt(i);
            if (v instanceof MusicCard) { music = (MusicCard) v; break; }
        }
        int[] bounds = null;
        switch (Ui.pack.skeleton) {
            case "pikap": bounds = new int[]{1150, 120, 650, 700}; break;
            case "kaset": bounds = new int[]{585, 115, 750, 310}; break;
            case "anadolu": playerTarget = adKapak; break;
            case "caz": bounds = new int[]{705, 204, 510, 251}; break;
            case "disko": playerTarget = dkMusicView; break;
            case "flyer": bounds = new int[]{1336, 407, 512, 181}; break;
            case "kokpit":
                TextView link = skText(21, Ui.ACCENT, Ui.sans600);
                link.setText("YouTube");
                link.setGravity(Gravity.CENTER);
                main.addView(link, box(255, 62, Gravity.TOP | Gravity.START, 1580, 52, 0, 0));
                playerTarget = link;
                break;
        }
        if (music == null && (bounds != null || playerTarget != null)) {
            music = new MusicCard(this, MusicCard.PIKAP);
            main.addView(music, box(1, 1, Gravity.TOP | Gravity.START, 0, 0, 0, 0));
        }
        if (bounds != null) {
            playerTarget = new View(this);
            main.addView(playerTarget, box(bounds[2], bounds[3], Gravity.TOP | Gravity.START, bounds[0], bounds[1], 0, 0));
        }
        if (playerTarget == null && music != null && music.textOnly()) playerTarget = music;
        if (playerTarget == null) return;
        playerTarget.setFocusable(true);
        playerTarget.setContentDescription(L.t("YouTube ve listeler", "YouTube and playlists"));
        playerTarget.setOnClickListener(v -> openMusicPanel());
        playerTarget.setOnFocusChangeListener((v, focused) -> {
            v.setForeground(focused ? Ui.rounded(14, 0x12000000 | (Ui.ACCENT & 0xffffff), Ui.FOCUS) : null);
            v.animate().scaleX(focused ? 1.03f : 1f).scaleY(focused ? 1.03f : 1f).setDuration(140).start();
        });
    }

    /** The YouTube mini screen: about a twelfth of the screen, in the emptiest corner unless the user chose one. */
    private HomeTube tube;

    /** The mini screen is on and placed by the theme (not in a corner the user chose). */
    private boolean tubeOn() {
        return prefs.getBoolean(HomeTube.SHOW, true) && prefs.getInt(HomeTube.CORNER, HomeTube.AUTO) == HomeTube.AUTO;
    }

    private void addTube() {
        tube = null;
        if (!prefs.getBoolean(HomeTube.SHOW, true) || Ui.pack.studio != null && !Ui.pack.studio.tubeShow) return;
        HomeTube t = new HomeTube(this);
        t.onLists = this::openMusicPanel;
        t.onPlaced = this::placeTube;
        t.onHidden = this::rebuildAll;
        t.onFull = on -> {   // "dim the light at full screen": cinema light in, the theme's light back out
            if (!prefs.getBoolean("light_full", false) || !Bulb.configured(this)) return;
            if (on) lightScene("white", 0, 0, 80);
            else { int[] th = themeLight(Ui.ACCENT); lightScene("colour", th[0], th[1], th[2]); }
        };
        t.setVisibility(View.INVISIBLE);   // shown once it has its corner
        main.addView(t, box(HomeTube.W, HomeTube.H, Gravity.TOP | Gravity.START, HomeTube.MX, HomeTube.MY, 0, 0));
        tube = t;
    }

    /**
     * The mini screen takes the place of the theme's own YouTube player (its music card, or the player a scene
     * paints), which steps aside; a theme without one (Studio) gets the emptiest corner. A corner the user chose wins.
     */
    private int placeWaits;
    private boolean placeOnResume;

    private void placeTube() {
        HomeTube t = tube;
        if (t == null || t.getParent() != main || main.getWidth() == 0) return;
        int sw = main.getWidth(), sh = main.getHeight();
        int w = Ui.px(HomeTube.W), h = Ui.px(HomeTube.H), mx = Ui.px(HomeTube.MX), my = Ui.px(HomeTube.MY);
        int corner = prefs.getInt(HomeTube.CORNER, HomeTube.AUTO);
        if (corner == HomeTube.AUTO && playerTarget == null && music != null && music.getVisibility() == View.VISIBLE
                && (music.getWidth() == 0 || !music.isShown())) {   // the music card is not laid out yet (a rebuild behind Settings): place once it is
            if (!resumed) { placeOnResume = true; return; }
            if (placeWaits++ < 20) { main.postDelayed(this::placeTube, 50); return; }
        }
        placeWaits = 0;
        View anchor = corner != HomeTube.AUTO ? null : playerTarget != null ? playerTarget
                : music != null && music.getWidth() > Ui.px(40) && music.isShown() ? music : null;
        ThemePack.Studio studio = Ui.pack.studio;
        int[] slot = corner != HomeTube.AUTO ? null : studio != null ? (studio.tubeX >= 0 ? new int[]{Math.round(studio.tubeX), Math.round(studio.tubeY), 0} : null)
                : Skeletons.tubeSlot(Ui.pack.skeleton);
        int[] b;
        String how;
        if (slot != null) {   // a scene that paints its own player, or has no room beside the card: a place drawn for it
            int x = Ui.px(slot[0]), y = Ui.px(slot[1]);
            b = new int[]{x, y, x + w, y + h};
            if (slot[2] == 1 && anchor != null) stepAside(anchor);
            how = "slot";
        } else if (anchor != null) {
            int[] o = new int[2], a = new int[2];
            main.getLocationOnScreen(o);
            anchor.getLocationOnScreen(a);
            b = HomeTube.over(new int[]{a[0] - o[0], a[1] - o[1], a[0] - o[0] + anchor.getWidth(), a[1] - o[1] + anchor.getHeight()}, sw, sh, w, h, mx, my);
            stepAside(anchor);
            how = "player";
            if (HomeTube.covered(b, textBoxes(t)) > 0) {   // a card smaller than the window (Sinema, Mürekkep): it would cover the clock or the date
                int[] fit = HomeTube.fit(sw, sh, w, h, mx, my, busyBoxes(t));
                w = fit[1];
                h = fit[2];
                b = HomeTube.box(fit[0], sw, sh, w, h, mx, my);
                how = "corner " + fit[0] + " " + w + "x" + h + " (the player would cover words)";
            }
        } else {
            if (corner == HomeTube.AUTO) {   // the emptiest corner; on a crowded screen a little smaller, so it covers nothing
                List<int[]> busy = busyBoxes(t);
                View hw = main.findViewWithTag("home_widget");   // a Studio widget is a box of its own: the window keeps clear of it
                if (hw != null && hw.getVisibility() == View.VISIBLE) {
                    FrameLayout.LayoutParams wl = (FrameLayout.LayoutParams) hw.getLayoutParams();
                    busy.add(new int[]{wl.leftMargin, wl.topMargin, wl.leftMargin + wl.width, wl.topMargin + wl.height});
                }
                int[] fit = HomeTube.fit(sw, sh, w, h, mx, my, busy);
                corner = fit[0];
                w = fit[1];
                h = fit[2];
            }
            b = HomeTube.box(corner, sw, sh, w, h, mx, my);
            how = "corner " + corner + " " + w + "x" + h + (music == null ? "" : " card=" + music.getWidth() + (music.isShown() ? "" : ",hidden"));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, Gravity.TOP | Gravity.START);
        lp.leftMargin = b[0];
        lp.topMargin = b[1];
        t.setLayoutParams(lp);
        t.setVisibility(View.VISIBLE);
        android.util.Log.i("SedirTube", Ui.pack.id + " " + how + " box=" + b[0] + "," + b[1]);
        main.post(() -> { if (tube == t) Skeletons.attach(t, skStops); });
        if (Ui.textScale > 1f) { final int[] box = b; main.post(() -> { if (tube == t) clearOfTube(t, box); }); }
    }

    /**
     * With the TV's large text on, a one-line text that now runs under the window (a long date beside it) is drawn
     * smaller until it ends before the window, never below its normal size. At normal text size the window was placed
     * clear of the words already, so this does nothing there.
     */
    private void clearOfTube(View t, int[] b) {
        int[] base = new int[2];
        main.getLocationOnScreen(base);
        int gap = Ui.px(16), n = 0;
        java.util.ArrayDeque<View> walk = new java.util.ArrayDeque<>();
        walk.add(main);
        while (!walk.isEmpty()) {
            View v = walk.poll();
            if (v == t || v.getVisibility() != View.VISIBLE) continue;
            if (v instanceof ViewGroup) { for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) walk.add(((ViewGroup) v).getChildAt(i)); continue; }
            if (!(v instanceof TextView) || v.getWidth() == 0) continue;
            TextView tv = (TextView) v;
            if (tv.getLineCount() > 1 || tv.getText().length() == 0) continue;
            int[] a = new int[2];
            tv.getLocationOnScreen(a);
            int l = a[0] - base[0], top = a[1] - base[1], r = l + tv.getWidth(), bot = top + tv.getHeight();
            if (bot <= b[1] || top >= b[3] || l >= b[0] || r <= b[0] - gap) continue;   // not running under the window's left edge
            int room = b[0] - gap - l - tv.getPaddingLeft() - tv.getPaddingRight();
            float size = tv.getTextSize(), floor = size / Ui.textScale;
            android.graphics.Paint p = new android.graphics.Paint(tv.getPaint());
            float need = p.measureText(String.valueOf(tv.getText()));
            if (room <= 0 || need <= room) continue;
            float want = Math.max(floor, size * room / need);
            if (want < size - .5f) { tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, want); n++; }
        }
        if (n > 0) android.util.Log.i("SedirTube", "large text: " + n + " text(s) drawn smaller to end before the window");
    }

    /** The theme's own player gives its place and its keys to the mini screen. */
    private void stepAside(View anchor) {
        List<View> gone = new ArrayList<>();
        gone.add(anchor);
        if (anchor == music) gone.addAll(music.allKeys());
        for (View v : gone) {
            if (v == null) continue;
            v.setFocusable(false);
            skStops.remove(v);
            if (skRows != null) for (List<View> row : skRows) row.remove(v);
        }
        if (skRows != null) skRows.removeIf(List::isEmpty);
        anchor.setVisibility(View.INVISIBLE);
        if (anchor == playerTarget) playerTarget = null;
        if (music != null && (anchor == music || music.getWidth() <= Ui.px(4))) music.setVisibility(View.INVISIBLE);
    }

    /**
     * What the home screen shows, as boxes in {@code main}: text by its letters, not its frame. A full-screen layer
     * (Studio's, a scene's) is looked into rather than counted; a full-screen picture is background.
     */
    private List<int[]> busyBoxes(View skip) {
        List<int[]> out = new ArrayList<>();
        int[] base = new int[2];
        main.getLocationOnScreen(base);
        long screen = (long) main.getWidth() * main.getHeight();
        for (int i = 0; i < main.getChildCount(); i++) collectBusy(main.getChildAt(i), skip, base, screen, out, 0);
        int[] origin = new int[2], at = new int[2];   // keys that live outside main (the bottom bar, the rail)
        main.getLocationOnScreen(origin);
        for (View v : skStops) {
            if (v == skip || !v.isAttachedToWindow() || !v.isShown() || v.getWidth() == 0) continue;
            v.getLocationOnScreen(at);
            int pad = Ui.px(24);   // and a little air around them
            out.add(new int[]{at[0] - origin[0] - pad, at[1] - origin[1] - pad, at[0] - origin[0] + v.getWidth() + pad, at[1] - origin[1] + v.getHeight() + pad});
        }
        return out;
    }

    /** Only the words on the home screen (clock, date, labels), as boxes in {@code main}. */
    private List<int[]> textBoxes(View skip) {
        List<int[]> all = new ArrayList<>();
        int[] base = new int[2];
        main.getLocationOnScreen(base);
        long screen = (long) main.getWidth() * main.getHeight();
        textOnly = true;
        try { for (int i = 0; i < main.getChildCount(); i++) collectBusy(main.getChildAt(i), skip, base, screen, all, 0); }
        finally { textOnly = false; }
        return all;
    }

    private boolean textOnly;

    private void collectBusy(View v, View skip, int[] base, long screen, List<int[]> out, int depth) {
        if (v == skip || v.getVisibility() != View.VISIBLE || v.getAlpha() < .05f || v.getWidth() == 0) return;
        if (!(v instanceof TextView) && (long) v.getWidth() * v.getHeight() > screen * 45 / 100) {   // a layer the size of the screen: what is in it (a big clock is still its letters)
            if (v instanceof ViewGroup && depth < 4)
                for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collectBusy(((ViewGroup) v).getChildAt(i), skip, base, screen, out, depth + 1);
            return;
        }
        if (textOnly && !(v instanceof TextView)) {
            if (v instanceof ViewGroup && depth < 6)
                for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collectBusy(((ViewGroup) v).getChildAt(i), skip, base, screen, out, depth + 1);
            return;
        }
        int[] at = new int[2];
        v.getLocationOnScreen(at);
        int l = at[0] - base[0], t = at[1] - base[1], r = l + v.getWidth(), b = t + v.getHeight();
        if (v instanceof TextView && ((TextView) v).getLayout() != null) {
            TextView tv = (TextView) v;
            android.text.Layout lay = tv.getLayout();
            if (lay.getLineCount() == 0 || tv.getText().length() == 0) return;
            float left = Float.MAX_VALUE, right = 0;
            for (int k = 0; k < lay.getLineCount(); k++) { left = Math.min(left, lay.getLineLeft(k)); right = Math.max(right, lay.getLineRight(k)); }
            int x0 = l + tv.getTotalPaddingLeft() - tv.getScrollX(), y0 = t + tv.getTotalPaddingTop();
            int r0 = x0 + (int) Math.ceil(right);
            l = x0 + (int) left;
            r = r0;
            t = y0;
            b = Math.min(b, y0 + lay.getHeight());
        }
        out.add(new int[]{l, t, r, b});
    }

    private void connectPlayer(List<List<View>> rows) {
        if (music == null || rows.size() < 2) return;
        List<View> controls = playerTarget == null ? music.keys() : java.util.Collections.singletonList(playerTarget);
        if (controls.isEmpty()) return;
        for (List<View> row : rows) if (row.contains(controls.get(0))) return;
        for (View key : controls) if (!skStops.contains(key)) skStops.add(key);
        int pos = "aurora".equals(Ui.pack.slot("scene").style) ? rows.size() - 1 : rows.size() - 2;
        rows.add(pos, new ArrayList<>(controls));
    }

    private void addMusic(int mode, FrameLayout.LayoutParams lp) {
        if (!prefs.getBoolean("show_music", true)) return;
        music = new MusicCard(this, mode);
        main.addView(music, lp);
    }

    private boolean resumed;

    private String dateText = "";
    private static final float[] SPEEDS = {9f, 5f, 0f};

    /** Ana ekranı düzenle: bölümleri aç/kapat ve haber akış hızını seç. Seçimler kalıcıdır. */
    private void customize() {
        String[] items = {L.t("Tema seç (canlı önizleme)  ·  şu an: ", "Choose a theme (live preview)  ·  now: ") + Ui.pack.name(), L.t("Bölümleri göster / gizle", "Show / hide sections"),
                L.t("Ev adı  ·  şu an: ", "Home name  ·  now: ") + (homeName().isEmpty() ? L.t("gizli", "hidden") : homeName())};
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Ana ekranı düzenle", "Customise the home screen"))
                .setItems(items, (d, which) -> {
                    if (which == 0) openPicker();
                    else if (which == 1) customizeSections();
                    else editHomeName();
                })
                .show();
    }

    /** The name in the corner of the home screen: whatever the user likes, empty hides it. */
    private void editHomeName() {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setText(homeName());
        in.setSelectAllOnFocus(true);
        in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(Ui.px(40), Ui.px(10), Ui.px(40), 0);
        wrap.addView(in);
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Ev adı", "Home name"))
                .setMessage(L.t("Ana ekranda görünür. Boş bırakırsan gizlenir.", "Shown on the home screen. Leave it empty to hide it."))
                .setView(wrap)
                .setPositiveButton(L.t("Kaydet", "Save"), (d, w) -> {
                    prefs.edit().putString("home_name", in.getText().toString().trim()).apply();
                    rebuildAll();
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show();
    }

    private void customizeSections() {
        final String[] keys = {"show_music", HomeTube.SHOW, "asleep_on", "show_welcome", "show_meters", "show_credit"};
        final String[] names = {L.t("YouTube ve müzik", "YouTube and music"), L.t("YouTube mini ekranı", "YouTube mini screen"), L.t("Gece \"Uyuyakaldınız mı?\" sorusu", "\"Still watching?\" at night"), L.t("Karşılama yazısı (Welcome to)", "Welcome text"), L.t("RAM · Disk · Wi‑Fi göstergeleri", "RAM · Disk · Wi‑Fi meters"), L.t("Fotoğraf bilgisi (altta)", "Photo credit (bottom)")};
        final boolean[] on = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) on[i] = prefs.getBoolean(keys[i], !"asleep_on".equals(keys[i]));
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Bölümleri göster / gizle", "Show / hide sections"))
                .setMultiChoiceItems(names, on, (d, which, checked) -> on[which] = checked)
                .setPositiveButton(L.t("Kaydet", "Save"), (d, w) -> {
                    android.content.SharedPreferences.Editor e = prefs.edit();
                    for (int i = 0; i < keys.length; i++) e.putBoolean(keys[i], on[i]);
                    e.apply();
                    recreate();
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show();
    }

    private void updateDate() {
        if (date == null) return;
        Calendar c = Calendar.getInstance();
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1, day = c.get(Calendar.DAY_OF_MONTH), mon = c.get(Calendar.MONTH);
        String w = weatherText;
        if (ufuk() || depo() || pkScene != null) { date.setText((DAYS[dow] + " · " + day + " " + MONTHS[mon]).toUpperCase(L.locale())); return; }
        if (Ui.pack != null) {   // v2: the date alone; the weather has its own card
            date.setText(DAYS[dow] + ", " + day + " " + MONTHS[mon]);
            return;
        }
        switch (Ui.theme.layout) {
            case Theme.MINIMAL: case Theme.SADE: case Theme.KILIT:
                date.setText((DAYS[dow] + "  ·  " + day + " " + MONTHS[mon] + (w.isEmpty() ? "" : "  ·  " + wxTemp())).toUpperCase(L.locale()));
                break;
            case Theme.NEON:
                date.setText(String.format(L.locale(), "%s %02d.%02d  ·  %s  ·  WI-FI ●", SHORT_DAYS[dow], day, mon + 1, w.isEmpty() ? "--°" : wxTemp()));
                break;
            case Theme.MAGAZINE:
                String desc = wxDesc().split("·")[0].trim().toLowerCase(L.locale());
                date.setText(dateText + " — saat " + clockText + (w.isEmpty() ? "." : L.t(", dışarıda ", ", outside ") + wxTemp() + " ve " + desc + "."));
                break;
            case Theme.HERO: case Theme.CAM:
                date.setText(w.isEmpty() ? dateText : wxTemp() + "  " + wxDesc());
                break;
            case Theme.KONSOL:
                date.setText(w.isEmpty() ? SHORT_DAYS[dow] : wxTemp());
                break;
            case Theme.NOKTA:
                date.setText(w.isEmpty() ? "" : w.toUpperCase(L.locale()));
                if (kokDay != null) kokDay.setText(dateText.replace(",", " ·").toUpperCase(L.locale()));
                break;
            case Theme.KOKPIT:
                date.setText(w.isEmpty() ? "" : wxTemp() + "  ·  " + wxDesc());
                if (kokDay != null) kokDay.setText(dateText);
                break;
            case Theme.CENTER:
                date.setText(w.isEmpty() ? dateText : dateText + "     " + w);
                break;
            case Theme.TERMINAL:
                date.setText(String.format(L.locale(), "%s%s   %02d.%02d.%02d %s", Weather.city.isEmpty() ? "" : Weather.city.toUpperCase(L.locale()) + " ", w.isEmpty() ? "--°" : wxTemp() + "C", day, mon + 1, c.get(Calendar.YEAR) % 100, SHORT_DAYS[dow]));
                break;
            case Theme.BRAUN:
                date.setText((DAYS[dow] + " " + day + " " + MONTHS[mon] + (w.isEmpty() ? "" : "  ·  " + (Weather.city.isEmpty() ? "" : Weather.city + " ") + wxTemp())).toUpperCase(L.locale()));
                break;
            default:
                date.setText(w.isEmpty() ? dateText : dateText + "  ·  " + wxTemp());
        }
    }

    /** Ekranı kapatır (uyku). Cihazın kendi ADB'si üzerinden; ilk seferde TV'de izin ister. */
    private void sleepScreen() {
        if (HomeKey.sleep()) return;   // the helper: at once, no prompt
        if (Boolean.FALSE.equals(AdbLocal.lastProbe())) { sleepHelp(); return; }
        // Usually the screen goes off at once; the hint shows only while the first-time prompt is waiting.
        final int seq = ++sleepSeq;
        final boolean[] done = {false};
        ui.postDelayed(() -> { if (seq == sleepSeq && !done[0]) say(sleepLabel, L.t("TV'deki izni onaylayın", "Accept the prompt on the TV")); }, 2500);
        runBg(() -> {
            String err = null;
            try { AdbLocal.shell(this, "input keyevent KEYCODE_SLEEP", 5555); }
            catch (AdbLocal.NeedsApproval e) { err = L.t("İzin onaylanmadı", "Permission not granted"); }
            catch (Exception e) { err = L.t("Ağ hata ayıklama kapalı", "Network debugging is off"); }
            final String fail = err;
            final boolean noAdb = Boolean.FALSE.equals(AdbLocal.lastProbe()) || (fail != null && !AdbLocal.probe());
            ui.post(() -> {
                if (isDestroyed() || seq != sleepSeq) return;
                done[0] = true;
                if (fail != null) say(sleepLabel, fail);
                if (noAdb || fail != null) sleepHelp();   // a refusal still leaves a way forward
                else if (sleepLabel != null) sleepLabel.setText(sleepText());
                if (fail != null) ui.postDelayed(() -> { if (seq == sleepSeq && sleepLabel != null) sleepLabel.setText(sleepText()); }, 4000);
            });
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (debugBuild() && intent != null && intent.getBooleanExtra("crashtest", false))   // adb: CrashLoop check, process up
            throw new IllegalStateException("crashtest");
        if (debugBuild() && intent != null && intent.getBooleanExtra("crashrecord", false)) {   // adb: a loop on record, helper alive
            for (int i = 0; i < CrashLoop.CRASHES; i++) CrashLoop.record(this);
            return;
        }
        if (setup != null) {
            if (intent != null && intent.hasCategory(Intent.CATEGORY_HOME)) setup.homePressed();
            return;
        }
        // Only local debug builds accept QA commands through the exported Home activity.
        handleHomeIntent(debugBuild() ? intent : null);
    }

    private void handleHomeIntent(Intent intent) {
        if (intent != null && intent.hasExtra("lang")) {
            String lg = intent.getStringExtra("lang");
            intent.removeExtra("lang");
            Locale.setDefault("en".equals(lg) ? Locale.UK : new Locale("tr", "TR"));
            if (!intent.hasExtra("theme") && !intent.hasExtra("themeid")) { recreate(); return; }
            ui.post(this::recreate);
        }
        // adb ile belirli bir arka planı göstermek için: am start ... --ei wall N  (-1 = otomatik)
        if (intent != null && intent.hasExtra("theme")) {
            commitTheme(intent.getIntExtra("theme", 0));
            final String fo = intent.getStringExtra("focus");
            if (fo != null) ui.postDelayed(() -> testFocus(fo), 700);
            return;
        }
        // adb (debug builds only): push a .sedirtema into the app's own external folder, then
        //   am start ... --es importtheme name.sedirtema
        // Only a plain file name inside getExternalFilesDir("temalar") is read. That folder is not private: adb and,
        // on older Android, apps holding the storage permission can write there, so release builds ignore this hook.
        if (intent != null && intent.hasExtra("importtheme")) {
            String name = intent.getStringExtra("importtheme");
            intent.removeExtra("importtheme");   // recreate() replays the launch intent: import once
            java.io.File base = debugBuild() ? getExternalFilesDir("temalar") : null;
            if (name != null && base != null && !name.contains("/") && !name.contains("..")) {
                java.io.File zf = new java.io.File(base, name);
                runBg(() -> {
                    try (java.io.InputStream in = new java.io.FileInputStream(zf)) {
                        ThemePack p = ThemePacks.importZip(this, in);
                        prefs.edit().putString("theme_id", p.id).putInt("wall", -1).apply();
                        ui.post(() -> applyImportedTheme(p.id));
                    } catch (Exception e) {
                        android.util.Log.w("SedirHome", "importtheme failed: " + name, e);
                    }
                });
            }
            return;
        }
        // adb (debug builds only): preview an unpacked v2 theme folder that lives under the app's own directories
        if (intent != null && intent.hasExtra("v2test")) {
            String dir = intent.getStringExtra("v2test");
            java.io.File d = debugBuild() && dir != null && !dir.isEmpty() ? ownDir(new java.io.File(dir)) : null;
            if (d != null) {
                runBg(() -> {
                    try {
                        ThemePack p = ThemePacks.loadStage1bPreview(d);
                        postUi(() -> {
                            Ui.applyPack(this, p);
                            previewWall = -1;
                            shownPackKey = "";
                            rebuildAll();
                        });
                    } catch (Exception e) {
                        android.util.Log.w("SedirHome", "v2test load failed: " + e.getMessage(), e);
                    }
                });
            } else if (dir != null) {
                android.util.Log.w("SedirHome", "v2test ignored: " + dir);
            }
            return;
        }
        if (intent != null && intent.hasExtra("galeri") && debugBuild()) {   // adb: the gallery from a local copy of the site
            String at = intent.getStringExtra("galeri");
            intent.removeExtra("galeri");
            startActivity(new Intent(this, GalleryActivity.class).putExtra("galeri", at));
            return;
        }
        if (intent != null && intent.hasExtra("themeid")) {
            String reqId = intent.getStringExtra("themeid");
            intent.removeExtra("themeid");   // recreate() replays the launch intent: switch once
            int idx = ThemePacks.findIndex(this, reqId);
            if (idx >= 0) commitTheme(idx);
            else {
                android.util.Log.w("SedirHome", "unknown themeid: " + reqId);
                Toast.makeText(this, L.t("Tema bulunamadı", "Theme not found"), Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (intent != null && debugBuild() && intent.getBooleanExtra("dumptext", false)) { intent.removeExtra("dumptext"); dumpText(); return; }   // adb: scripts/kontrast.py
        if (intent != null && debugBuild() && intent.getBooleanExtra("clipcheck", false)) { intent.removeExtra("clipcheck"); clipCheck(); return; }   // adb: scripts/kirpma.sh
        if (intent != null && debugBuild() && intent.hasExtra("fakeinputs")) {   // adb: made-up inputs, to see the menus on a box without any
            TvInputs.fake = intent.getBooleanExtra("fakeinputs", false);
            intent.removeExtra("fakeinputs");
            android.util.Log.i("SedirHome", "fake inputs " + TvInputs.fake);
            return;
        }
        if (intent != null && debugBuild() && intent.hasExtra("pattern")) {   // adb: --ei pattern n
            startActivity(new Intent(this, PatternActivity.class).putExtra("pattern", intent.getIntExtra("pattern", 0)));
            intent.removeExtra("pattern");
            return;
        }
        if (intent != null && debugBuild() && intent.hasExtra("plextv")) { Plex.tv = intent.getStringExtra("plextv"); intent.removeExtra("plextv"); }   // adb: a stand-in plex.tv
        if (intent != null && debugBuild() && intent.hasExtra("continue")) { intent.removeExtra("continue"); openZaplaPanel(); return; }   // adb
        if (intent != null && debugBuild() && intent.hasExtra("widgets")) { intent.removeExtra("widgets"); openWidgets(); return; }   // adb
        if (intent != null && debugBuild() && intent.hasExtra("notifs")) { intent.removeExtra("notifs"); openNotifs(); return; }   // adb
        if (intent != null && debugBuild() && intent.hasExtra("guest")) { intent.removeExtra("guest"); openGuest(); return; }   // adb
        if (intent != null && debugBuild() && intent.hasExtra("timedwatch")) { intent.removeExtra("timedwatch"); openTimedWatching(); return; }   // adb
        if (intent != null && debugBuild() && intent.hasExtra("timedsec")) {   // adb: timed watching that ends in N seconds
            getSharedPreferences("home", MODE_PRIVATE).edit().putLong(Lock.SESSION, System.currentTimeMillis() + intent.getIntExtra("timedsec", 60) * 1000L).apply();
            intent.removeExtra("timedsec");
            RemoteService.start(this);
            return;
        }
        if (intent != null && debugBuild() && intent.hasExtra("opensettings")) { intent.removeExtra("opensettings"); openSettings(); return; }   // adb: Sedir's settings
        if (intent != null && debugBuild() && intent.hasExtra("inputs")) { intent.removeExtra("inputs"); openInputs(); return; }   // adb
        if (intent != null && debugBuild() && intent.getBooleanExtra("holdcheck", false)) {   // adb: every app on the row has a long-press menu
            intent.removeExtra("holdcheck");
            int apps = 0, hold = 0;
            StringBuilder order = new StringBuilder();
            for (View v : skStops) {
                String p = v instanceof Heykel.Tile ? ((Heykel.Tile) v).pkg : (String) v.getTag(R.id.sedir_pkg);
                if (p == null) continue;
                apps++;
                if (v.isLongClickable()) hold++;
                order.append(p.substring(p.lastIndexOf('.') + 1)).append(',');
            }
            View fo = getCurrentFocus();
            String fp = fo == null ? null : fo instanceof Heykel.Tile ? ((Heykel.Tile) fo).pkg : (String) fo.getTag(R.id.sedir_pkg);
            android.util.Log.i("SedirHold", "apps " + apps + " hold " + hold + " order " + order + " focus " + fp);
            return;
        }
        if (intent != null && debugBuild() && intent.getBooleanExtra("textfit", false)) { intent.removeExtra("textfit"); ui.postDelayed(this::textFit, 600); return; }   // adb: scripts/buyuk-yazi.sh
        if (intent != null && intent.getBooleanExtra("navcheck", false)) { navWait = intent.getIntExtra("navwait", 160); intent.removeExtra("navcheck"); ui.postDelayed(this::navCheck, 1500); return; }   // adb: logs where each arrow key moves the focus (tag NAV)
        // adb maintenance: list every theme (tag SedirThemes), delete an imported one, set or clear the names
        if (intent != null && intent.getBooleanExtra("listthemes", false)) {
            intent.removeExtra("listthemes");
            for (ThemePack p : ThemePacks.all(this)) android.util.Log.i("SedirThemes", p.id + " | " + p.nameTr + " | " + p.nameEn + (p.builtIn ? " | built-in" : " | imported"));
            return;
        }
        if (intent != null && intent.hasExtra("deletetheme")) {
            String id = intent.getStringExtra("deletetheme");
            intent.removeExtra("deletetheme");
            boolean ok = id != null && ThemePacks.delete(this, id);
            android.util.Log.i("SedirThemes", "delete " + id + " -> " + ok);
            if (ok && Ui.pack != null && id.equals(Ui.pack.id)) { prefs.edit().remove("theme_id").apply(); recreate(); }
            return;
        }
        if (intent != null && intent.hasExtra("weathercity")) {   // adb: hava durumu konumunu ayarlar (boş: internetten tahmin)
            app.sedir.home.Settings.set(this, Weather.PREF, String.valueOf(intent.getStringExtra("weathercity")));
            intent.removeExtra("weathercity");
            recreate();
            return;
        }
        if (intent != null && (intent.hasExtra("homename") || intent.hasExtra("ownername"))) {
            SharedPreferences.Editor ed = prefs.edit();
            if (intent.hasExtra("homename")) ed.putString("home_name", String.valueOf(intent.getStringExtra("homename")).trim());
            if (intent.hasExtra("ownername")) ed.putString("owner_name", String.valueOf(intent.getStringExtra("ownername")).trim());
            ed.apply();
            intent.removeExtra("homename");
            intent.removeExtra("ownername");
            recreate();
            return;
        }
        if (intent != null && intent.hasExtra("cazdemo")) { czDemo(intent.getStringExtra("cazdemo")); return; }   // adb: ara | sahnede | sonset | off [,curtain]
        if (intent != null && intent.hasExtra("focus")) { testFocus(intent.getStringExtra("focus")); rememberFocus(); return; }   // onResume keeps it
        if (intent != null && intent.hasExtra("lockstop")) { lockStop(intent.getStringExtra("lockstop")); intent.removeExtra("lockstop"); return; }
        if (intent != null && intent.getBooleanExtra("picker", false)) { openPicker(); return; }
        if (intent != null && intent.hasExtra("tool") && (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {   // adb (QA builds): open a control-centre tool by id
            String id = intent.getStringExtra("tool");
            for (Features.F f : features()) if (f.id.equals(id)) { f.open.run(); break; }
            return;
        }   // adb ile seçiciyi açmak için
        if (intent != null && intent.hasExtra("dimpanel")) { if (intent.getBooleanExtra("dimpanel", false)) openDimPanel(); else closeDimPanel(); return; }
        if (intent != null && intent.getBooleanExtra("asleeptest", false)) { Asleep.show(this, true); return; }
        if (intent != null && debugBuild() && intent.hasExtra("shelf")) {   // adb: the YouTube window's music shelf
            intent.removeExtra("shelf");
            if (tubeShown() && tube.isAttachedToWindow()) TubeShelf.open(this, tube);
            return;
        }
        if (intent != null && debugBuild() && intent.hasExtra("ytmock")) {   // adb: the YouTube page against a stand-in Google server
            String m = intent.getStringExtra("ytmock");
            intent.removeExtra("ytmock");
            Intent page = new Intent(this, MediaActivity.class);
            if (!"real".equals(m)) page.putExtra("ytmock", m);   // "real": the page as shipped, against Google
            startActivity(page);
            return;
        }
        if (intent != null && debugBuild() && intent.hasExtra("allapps")) { intent.removeExtra("allapps"); ui.postDelayed(this::openDrawer, 600); return; }   // adb
        if (intent != null && debugBuild() && intent.hasExtra("asleepcheck")) { intent.removeExtra("asleepcheck"); Asleep.checkNow(this); return; }   // adb
        if (intent != null && intent.hasExtra("brieftest")) { runBg(() -> { String t = Brief.text(); android.util.Log.i("SedirHome", "brifing: " + t); if ("speak".equals(intent.getStringExtra("brieftest"))) postUi(() -> Brief.speak(this, t, () -> { })); }); return; }
        if (intent != null && intent.hasExtra("musicplay")) {   // adb ile çalma denemesi: "" → otomatik, metin → arama, "toggle/next/prev"
            String m = intent.getStringExtra("musicplay");

            if (m == null || m.isEmpty()) MusicService.send(this, MusicService.A_AUTO, null);
            else if (m.equals("toggle") || m.equals("next") || m.equals("prev") || m.equals("fwd") || m.equals("back")) MusicService.send(this, m, null);
            else if (m.equals("click") && music != null) { music.focusTarget().requestFocus(); music.focusTarget().performClick(); }   // kumandayla basma denemesi
            else if (m.equals("focus") && music != null) music.focusTarget().requestFocus();
            else if (m.equals("bar") && music != null) music.seekBar().requestFocus();
            else if (m.startsWith("add:")) {   // adb testi: bağlantıyı listelerime ekle
                final String u = m.substring(4);
                runBg(() -> android.util.Log.i("SedirHome", "liste ekleme testi: " + MusicLists.add(this, u) + " · " + MusicLists.json(this)));
            }
            else MusicService.send(this, MusicService.A_REQUEST, m);
            return;
        }
        if (intent != null && (intent.hasExtra("diskostate") || intent.hasExtra("diskovariant"))) {   // adb: --es diskostate play|night|idle|off, --ei diskovariant 0..3
            if (intent.hasExtra("diskovariant")) { prefs.edit().putInt("disko_variant", intent.getIntExtra("diskovariant", 0)).apply(); if (dkScene != null) dkScene.setVariant(intent.getIntExtra("diskovariant", 0)); }
            if (intent.hasExtra("diskostate") && dkScene != null) dkScene.setDemo(intent.getStringExtra("diskostate"));
            return;
        }
        if (intent != null && intent.hasExtra("wallpanel")) { if (intent.getBooleanExtra("wallpanel", false)) openWallPanel(); else closeWallPanel(); return; }
        if (intent != null && (intent.hasExtra("skymode") || intent.hasExtra("sunplace"))) {   // adb: --es skymode live|dawn|day|dusk|night, --es sunplace app|real
            SharedPreferences.Editor e = prefs.edit();
            if (intent.hasExtra("skymode")) e.putString("sky_mode", intent.getStringExtra("skymode"));
            if (intent.hasExtra("sunplace")) e.putString("sun_place", intent.getStringExtra("sunplace"));
            e.apply();
            if (ufSky != null) { ufSky.setOverApp(!"real".equals(prefs.getString("sun_place", "app"))); ufUpdateSky(true); }
            return;
        }
        if (intent != null && intent.hasExtra("musicpanel")) { if (intent.getBooleanExtra("musicpanel", false)) openMusicPanel(); return; }
        if (intent != null && intent.hasExtra("alarmtest")) {
            Alarms.Alarm a = new Alarms.Alarm();
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.add(java.util.Calendar.MINUTE, 1);
            a.hour = c.get(java.util.Calendar.HOUR_OF_DAY);
            a.minute = c.get(java.util.Calendar.MINUTE);
            a.volume = 25;
            a.url = intent.getStringExtra("alarmtest");
            a.title = "Deneme alarmı";
            Alarms.add(this, a);
            Toast.makeText(this, L.t("Deneme alarmı ", "Test alarm ") + a.time() + L.t(" için kuruldu", " is set"), Toast.LENGTH_LONG).show();
            return;
        }
        if (intent != null && intent.hasExtra("alarmset")) {   // adb: --es alarmset 07:15
            try {
                String[] hm = intent.getStringExtra("alarmset").split(":");
                Alarms.setTime(this, Integer.parseInt(hm[0].trim()), Integer.parseInt(hm[1].trim()));
                if (alarmLabel != null) alarmLabel.setText(alarmText());
                refreshDevices();
            } catch (Exception e) { android.util.Log.w("SedirHome", "alarmset", e); }
            return;
        }
        if (intent != null && intent.hasExtra("alarmedit")) {   // adb: --es alarmedit new|<id>|menu:<id>|clone:<id> (Settings is not exported)
            startActivity(new Intent(this, SettingsActivity.class).putExtra("alarm", intent.getStringExtra("alarmedit"))
                    .putExtra("afocus", intent.getStringExtra("afocus")));   // optional row tag, e.g. edit:rep
            return;
        }
        if (intent != null && intent.hasExtra("alarmpanel")) { if (intent.getBooleanExtra("alarmpanel", false)) openAlarmPanel(); else closeAlarmPanel(); return; }
        if (intent != null && intent.hasExtra("maintpanel")) { if (intent.getBooleanExtra("maintpanel", false)) openMaintPanel(); else closeMaintPanel(); return; }
        if (intent != null && intent.hasExtra("todaypanel")) { if (intent.getBooleanExtra("todaypanel", false)) openTodayPanel(); else closeTodayPanel(); return; }
        if (intent != null && intent.hasExtra("sleeppanel")) { if (intent.getBooleanExtra("sleeppanel", false)) openSleepPanel(); else closeSleepPanel(); return; }
        if (intent != null && intent.hasExtra("lightpanel")) {
            if (intent.getBooleanExtra("lightpanel", false)) {
                if (Bulb.configured(this)) openLightPanel();
                else android.util.Log.i("SedirHome", "lightpanel: bulb not configured");
            } else if (lightPanel != null) closeLightPanel();
            return;
        }
        if (intent != null && intent.hasExtra("wall")) {
            prefs.edit().putInt("wall", intent.getIntExtra("wall", -1)).apply();
            showWallpaper(true);
            return;
        }
        // Ana ekrandayken HOME tuşu: başa dön
        if (picker != null || studioEd != null) return;
        if (drawer.getVisibility() == View.VISIBLE) closeDrawer();
        if (shelfScroll != null) shelfScroll.smoothScrollTo(0, 0);
        focusFirstCard();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (effectsHost != null) effectsHost.release();
        PackIcons.clearCache();
        Asleep.setStateListener(null);
        Screensaver.setStateListener(null);
        if (loopWall != null) loopWall.stop();
        if (hub != null) hub.stop();
        ui.removeCallbacksAndMessages(null);
        try { unregisterReceiver(packageReceiver); } catch (Exception ignored) { }
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        try { if (cm != null) cm.unregisterNetworkCallback(netCallback); } catch (Exception ignored) { }
        bg.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (lockStopView != null) return;
        if (setup != null) { setup.back(); return; }
        if (tube != null && tube.isFull()) { tube.act(HomeTube.FULL); return; }   // full screen always leaves on Back
        if (readerPanel != null) { closeReader(); return; }

        if (wallPanel != null) { closeWallPanel(); return; }
        if (alarmPanel != null) { closeAlarmPanel(); return; }
        if (maintPanel != null) { closeMaintPanel(); return; }
        if (todayPanel != null) { closeTodayPanel(); return; }
        if (tubePanel != null) { closeTubePanel(); return; }
        if (zaplaPanel != null) { closeZaplaPanel(); return; }
        if (powerPanel != null) { closePowerPanel(); return; }
        if (sleepPanel != null) { closeSleepPanel(); return; }
        if (dimPanel != null) { closeDimPanel(); return; }
        if (lightPanel != null) { closeLightPanel(); return; }
        if (picker != null) { cancelPicker(savedThemeIndex()); return; }
        if (drawer.getVisibility() == View.VISIBLE && openFolder != null) { closeFolder(); return; }
        if (drawer.getVisibility() == View.VISIBLE) closeDrawer();
        // ana ekranda geri tuşu hiçbir şey yapmaz
    }

    // ------------------------------------------------------------------ arayüz
    private FrameLayout.LayoutParams at(int gravity, float l, float t, float r, float b) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, gravity);
        p.setMargins(Ui.px(l), Ui.px(t), Ui.px(r), Ui.px(b));
        return p;
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0A0D);

        // arka plan: iki katman, aralarında yumuşak geçiş
        int pad = Ui.px(40);
        wallA = new ImageView(this);
        wallB = new ImageView(this);
        for (ImageView w : new ImageView[]{wallA, wallB}) {
            w.setScaleType(ImageView.ScaleType.FIT_XY);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(screenW + 2 * pad, screenH + 2 * pad);
            lp.leftMargin = -pad;
            lp.topMargin = -pad;
            root.addView(w, lp);
        }
        wallB.setAlpha(0f);
        wallFront = wallA;
        // Not: Arka plan kayma animasyonu kaldırıldı (boşta sürekli kare çizip GPU'yu meşgul ediyordu).
        // Karartma da arka plan resmine bir kez işleniyor; ana ekran boştayken hiç kare çizilmiyor.

        loopWall = new VideoWall(this);   // hareketli arka plan (temanın döngü videosu)
        root.addView(loopWall, new FrameLayout.LayoutParams(-1, -1));

        decorLayer = new DecorLayerView(this);
        root.addView(decorLayer, new FrameLayout.LayoutParams(-1, -1));

        particleView = new ParticleView(this);
        root.addView(particleView, new FrameLayout.LayoutParams(-1, -1));

        effectsHost = new EffectsHost(this, decorLayer, particleView);

        main = new FrameLayout(this);
        main.setClipChildren(false);
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));

        buildMain();

        buildDrawer();
    }


    // ================================================================== temaya göre yerleşim
    private int cardStyle = Card.GLASS, cardWidth = 0, shelfMax = 12, shownTheme = -1, previewWall = -2;
    private boolean shelfVertical;
    private TextView greetBig, heroTitle, heroSrc, heroTag, wxBig, wxSmall, ratesBox;
    private View heroBlock;
    private final List<Hub.News> heroItems = new ArrayList<>();
    private final List<Integer> heroCats = new ArrayList<>();
    private int heroIdx;
    private LinearLayout actionRow;
    /** What the first tile of the apps row offers to continue (Watch Next), or null for no such tile. */
    private WatchNext.Item homeContinue;
    /** All apps: the folder open in it, or null. */
    private String openFolder;
    private TextView drawerT1, drawerT2, drawerSub;
    /** The home screen is in front: Android lets the lock watch bring it forward. */
    static volatile boolean shown;
    private static final String[] SHORT_DAYS = {L.t("PZR", "SUN"), L.t("PZT", "MON"), L.t("SAL", "TUE"), L.t("ÇAR", "WED"), L.t("PER", "THU"), L.t("CUM", "FRI"), L.t("CMT", "SAT")};

    private FrameLayout.LayoutParams box(float w, float h, int gravity, float l, float t, float r, float b) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w < 0 ? (int) w : Ui.px(w), h < 0 ? (int) h : Ui.px(h), gravity);
        p.setMargins(Ui.px(l), Ui.px(t), Ui.px(r), Ui.px(b));
        return p;
    }

    /** Seçili temanın yerleşimini (yeniden) kurar. Etkinlik kapanmaz; önizlemede de kullanılır. */
    private void buildMain() {
        Theme t = Ui.theme;
        shownTheme = ThemePacks.indexOf(this, Ui.pack.id);
        main.removeAllViews();
        sceneOption = null;
        czScene = null; czPoster = null; czWeather = null; czDim = null; czMusic = null; czCandles.clear(); czLastApp = czLastKey = null; czForeAt = 0; czDemoLate = false;
        if (hub != null) hub.stop();
        ui.removeCallbacks(heroRunnable);
        lastCard = null; lastDock = null; shelfScroll = null; actionRow = null; heroBlock = null; dock = null; skDockRow = null;
        ufSky = null; ufArc = null; ufTemp = ufDesc = null; ufFore = null; ufMusic = null; ufApps = null; ufInk.clear(); ufVeil.clear();
        dpScene = null; dpWeather = null; dpMusic = null; dpApps = null; dpLastApp = dpLastKey = null; dpForeAt = 0;
        adScene = null; adTeller = null; adIsik = null; adSaat = null; adHava = null; adKapak = null; adMusic = null; adLastApp = adLastKey = null; adViews.clear();
        pkScene = null; pkWeather = null; pkMusic = null; pkApps = null; pkSleeves.clear(); pkLastSleeve = null; pkLastPad = null; pkFocusIdx = 0; pkForeAt = 0;
        ksScene = null; ksMusic = null; ksLastCase = null; ksLastKey = null; ksFocusIdx = 0; ksForeAt = 0;
        lzScene = null; lzWx = null; lzLastNode = lzLastKey = null; lzForeAt = 0;
        dkScene = null; dkClock = null; dkWx = null; dkMusicView = null; dkMusic = null; dkLastApp = dkLastKey = null; dkForeAt = 0;
        modRack = null; modCable = null; modMusic = null; modMenu = null; modApps.clear(); modKeys.clear(); modLastApp = modLastKey = null; modForeAt = 0;
        flPoster = null; flMenu = null; flRooms.clear(); flKeys.clear(); flLastRoom = flLastKey = null;
        rkScene = null; rkWx = null; rkLastApp = rkLastKey = null; rkForeAt = 0;
        artScene = null; artWx = null; artLastApp = artLastKey = null; artForeAt = 0;
        greetBig = heroTitle = heroSrc = heroTag = wxBig = wxSmall = ratesBox = null;
        castLabel = cleanLabel = sleepLabel = lightLabel = alarmLabel = null;
        shelfSignature = "";
        int L = t.layout;
        hub = new Hub(this, L == Theme.SIDE || L == Theme.MAGAZINE || L == Theme.CAM || L == Theme.KOKPIT ? 2 : 4);
        hub.listener = w -> { weatherText = w.replace("  ", " "); updateDate(); updateWeatherTile(); updateBoard(); skWeatherFill(); flWeatherFill(); };
        hub.onExit = () -> { if (lastCard != null && lastCard.getParent() != null) lastCard.requestFocus(); else focusFirstCard(); };
        hub.onNews = this::onNews;
        hub.onRates = this::onRates;
        hub.speed = SPEEDS[Math.max(0, Math.min(2, prefs.getInt("news_speed", 0)))];
        boolean news = false;   // haber kutuları kaldırıldı (yerlerinde duvar müzik çaları)
        music = null;
        boolean rings = L == Theme.CAM || L == Theme.KONSOL || L == Theme.WIDGET || L == Theme.SALON || L == Theme.EVIM;
        ramMeter = new Meter("RAM", rings, 0xFF64D2FF);
        diskMeter = new Meter(app.sedir.home.L.t("DİSK", "DISK"), rings, 0xFFC792FF);
        netMeter = new Meter(rings ? app.sedir.home.L.t("AĞ", "NET") : "WI‑FI", rings, 0xFF4CE28A);
        camName = konName = konTitle = konSub = kokDay = kokStatus = heroSum = null;
        vitTitle = vitSub = null;
        boardClock = null; boardRows.clear();
        kokClock = null;
        kokFlow = null;
        monthView = null; devices.clear();
        statusLine = null; braunClock = null; termRates = null; termTicker = null;
        camNews = null; konCards = null; noktaNews = null; noktaClock = null; noktaStatus = null;
        dockTip = Ui.text(this, Ui.sans600, 18, Ui.INK);
        dockTip.setSingleLine(true);
        dockTip.setLetterSpacing(.04f);
        dockTip.setAlpha(0f);
        if (rings || L == Theme.AFIS) {   // Cam / Konsol / Afiş: beyaz hap etiket
            dockTip.setTextColor(0xFF111216);
            dockTip.setShadowLayer(0, 0, 0, 0);
            dockTip.setBackground(Ui.rounded(999, 0xFFFFFFFF, 0));
            dockTip.setPadding(Ui.px(16), Ui.px(6), Ui.px(16), Ui.px(7));
            dockTip.setElevation(Ui.px(6));
        }
        wallName = Ui.text(this, Ui.sans500, 15, 0x9EFFFFFF);   // 50% white measured 4.1:1 on Kokpit's sky; 62% clears 4.5
        wallName.setSingleLine(true);
        wallName.setLetterSpacing(.04f);
        switch (Ui.pack.skeleton) {
            case "pano": skPano(); break;
            case "sakin": skSakin(); break;
            case "kokpit": skKokpit(); break;
            case "ufuk": skUfuk(); break;
            case "depo": skDepo(); break;
            case "caz": skCaz(); break;
            case "pikap": skPikap(); break;
            case "kaset": skKaset(); break;
            case "lazer": skLazer(); break;
            case "disko": skDisko(); break;
            case "moduler": skModuler(); break;
            case "flyer": skFlyer(); break;
            case "anadolu": skAnadolu(); break;
            case "reaktor": skReaktor(); break;
            case "fragman": { Fragman.Scene s = new Fragman.Scene(this); skArt("fragman", s, Fragman.style(s)); break; }
            case "teras": { Teras.Scene s = new Teras.Scene(this); skArt("teras", s, Teras.style(s)); break; }
            case "moai": { Moai.Scene s = new Moai.Scene(this); skArt("moai", s, Moai.style(s)); break; }
            case "tekillik": { Tekillik.Scene s = new Tekillik.Scene(this); skArt("tekillik", s, Tekillik.style(s)); break; }
            default: if (Ui.pack.studio != null) skStudio(); else skVitrin();
        }
        if (prefs.getBoolean("show_theme_name", true)) {
            TextView tag = Ui.text(this, Ui.sans500, 18, 0xBFFFFFFF);
            tag.setText(Ui.pack.name());
            tag.setLetterSpacing(.05f);
            tag.setSingleLine(true);
            tag.setMaxWidth(Ui.px(325));
            tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tag.setShadowLayer(Ui.px(4), 0, 1, 0xFF000000);
            main.addView(tag, at(Gravity.BOTTOM | Gravity.START, 56, 0, 0, 24));
        }
        if (wallName.getParent() == null) main.addView(wallName, at(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 18));
        if (!prefs.getBoolean("show_credit", true)) wallName.setVisibility(View.GONE);
        if (hub.getParent() == null) hub.speed = 0;   // haber kutusu olmayan temalarda akış hiç çalışmasın
        else if (!news) hub.setVisibility(View.GONE);
        main.addView(dockTip, at(Gravity.TOP | Gravity.START, 0, 0, 0, 0));
        configurePlayer();
        addTube();
        addHomeWidget();
        if (music != null) {
            music.onLists = this::openMusicPanel;
            MusicCard card = music;
            card.onKeysChanged = () -> {
                if (music != card || playerTarget != null || skRows == null) return;
                for (List<View> row : skRows) {
                    int pos = -1;
                    for (View key : card.allKeys()) if (row.contains(key)) { pos = row.indexOf(key); break; }
                    if (pos < 0) continue;
                    row.removeAll(card.allKeys());
                    skStops.removeAll(card.allKeys());
                    List<View> keys = card.keys();
                    row.addAll(pos, keys);
                    skStops.addAll(keys);
                    Skeletons.link(skRows);
                    break;
                }
            };
        }
        showWallpaper(false);
        if (effectsHost != null) effectsHost.bindMicroTargets(hours, actionRow != null ? actionRow : ufApps, skDockRow != null ? skDockRow : dock);
        if (skRows != null) {
            final List<List<View>> rows = skRows;
            main.post(() -> { if (skRows == rows) { placeTube(); connectPlayer(rows); Skeletons.link(rows); linkStudio(rows); } });
        }
    }

    // ================================================================== v2 skeletons (theme packs)
    /** D-pad rows of the current skeleton, top to bottom; wired by Skeletons.link after layout. */
    private List<List<View>> skRows;
    private TextView hkTemp, hkDesc, hkCity;
    private Heykel.Icon hkWx;
    private LinearLayout hkFore, hkDetail;
    private long hkForeAt;
    /** Last focused stop, so coming back from a panel or app returns there. */
    private final List<View> skStops = new ArrayList<>();
    private int skLastStop = -1;
    private boolean skFocusHooked;

    private int savedThemeIndex() { return ThemePacks.indexOf(this, prefs.getString("theme_id", ThemePacks.DEFAULT_ID)); }

    private static String skeletonName(String s) {
        switch (s) {
            case "pano": return L.t("Pano: bilgi kutucukları", "Board: information tiles");
            case "sakin": return L.t("Sakin: büyük saat, sade ekran", "Calm: a big clock, a quiet screen");
            case "kokpit": return L.t("Kokpit: gösterge paneli, hava, uygulamalar", "Cockpit: an instrument panel, weather, apps");
            case "ufuk": return L.t("Ufuk: gerçek saatin gökyüzü, denizde ışık uygulamalar", "Horizon: the sky of the real hour, apps as lights on the sea");
            case "depo": return L.t("Depo: ham beton, tek ray, spot ışıklı uygulamalar", "Warehouse: raw concrete, one steel rail, spotlit apps");
            case "caz": return L.t("Caz Kulübü: kadife perde, pirinç kampanalar, piyano tuşları", "Jazz Club: velvet curtain, brass bells, piano keys");
            case "pikap": return L.t("Pikap: plak kasası, pikap gövdesi, cue pad'ler", "Turntable: record crate, deck, cue pads");
            case "kaset": return L.t("Kaset: teyp, mixtape rafı, piyano tuşları", "Mixtape: a boombox, a shelf of tapes, piano keys");
            case "lazer": return L.t("Lazer: sis içinde iki başlık, vektör saat, hüzme odağı", "Laser: two heads in haze, vector clock, beam lock");
            case "disko": return L.t("Disko: kadife perde, ayna küre, alttan yanan cam pist", "Disco: a velvet curtain, a mirror ball, a lit glass dance floor");
            case "moduler": return L.t("Modüler: üç sıralı modüler sentezör kasası", "Modular: a three-row modular synth chassis");
            case "flyer": return L.t("Flyer: gece ilanı, oda programı, riso baskı", "Flyer: a night flyer, room lineup, riso print");
            case "anadolu": return L.t("Anadolu: konser afişi, beş renkli tel, çini madalyonlar, kilim", "Anatolia: a concert poster, a five-coloured string, tile medallions, a kilim");
            case "reaktor": return L.t("Reaktör: hareketli sibernetik çekirdek ve lazer hüzmeleri", "Reactor: animated cybernetic core and laser flares");
            case "fragman": return L.t("Fragman: parçalanan bazalt heykel, devre izleri ve yüzen tozlar", "Fragment: fractured basalt sculpture, circuit traces and floating shards");
            case "teras": return L.t("Teras: alacakaranlıkta karlı çatı, titreyen lamba ve düşen kar", "Rooftop: snowy twilight rooftop, flickering lamp and falling snow");
            case "moai": return L.t("Moai: Samanyolu altında taş heykel, titreşen yıldızlar ve kayan meteor", "Moai: monolith under the Milky Way, twinkling stars and shooting stars");
            case "tekillik": return L.t("Tekillik: kara delik olay ufku, fizik denklemleri ve yörünge kıvılcımları", "Singularity: event horizon, physics equations and orbital infall sparks");
            default: return L.t("Vitrin: büyük sahne, uygulama sırası", "Showcase: a big stage, a row of apps");
        }
    }

    private void skBegin() {
        skRows = new ArrayList<>();
        skStops.clear();
        hkTemp = hkDesc = hkCity = null;
        hkWx = null;
        hkFore = hkDetail = null;
        hkForeAt = 0;
        shelf = new LinearLayout(this);   // v2 has no v1 shelf; apps live in actionRow
        shelfMax = 0;
        if (!skFocusHooked) {
            skFocusHooked = true;
            getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
                int i = now == null ? -1 : skStops.indexOf(now);
                if (i >= 0) skLastStop = i;
            });
        }
    }

    private List<View> skRow() { List<View> r = new ArrayList<>(); skRows.add(r); return r; }

    private void skStop(List<View> row, View v) { row.add(v); skStops.add(v); }

    private View skLine(int color) { View v = new View(this); v.setBackgroundColor(color); return v; }

    private TextView skText(float size, int color, android.graphics.Typeface tf) {
        TextView t = Ui.text(this, tf, size, color);
        t.setSingleLine(true);
        return t;
    }

    private FrameLayout.LayoutParams zoneBox(String slot, float w, float h) {
        int[] z = Skeletons.zone(Ui.pack.skeleton, Skeletons.zoneOf(Ui.pack, slot));
        if (z == null) z = new int[]{80, 150, -2, -2};
        return box(w, h, Gravity.TOP | Gravity.START, z[0], z[1], 0, 0);
    }

    /** User-set name shown on screen ("Sedir" by default, empty hides it). */
    private String homeName() { return prefs.getString("home_name", "Sedir").trim(); }

    /**
     * Top bar: the user's home name and ☰. No Home / Apps links: Home is where you already are, and the apps
     * row ends with All apps, so those were the same buttons twice.
     */
    private void skNav(List<View> row) {
        int TL = Gravity.TOP | Gravity.START;
        ThemePack.Slot bs = Ui.pack.slot("brand");
        String name = homeName();
        if (bs.show && !name.isEmpty() && bs.zone != null && Skeletons.zone(Ui.pack.skeleton, bs.zone) != null) {
            TextView b = skText("xl".equals(bs.size) ? 120 : 84, Ui.INK, Ui.sans800);
            b.setText(name);
            b.setLetterSpacing(-.02f);
            b.setEllipsize(android.text.TextUtils.TruncateAt.END);
            b.setMaxWidth(Ui.px(1100));
            int[] z = Skeletons.zone(Ui.pack.skeleton, bs.zone);
            main.addView(b, at(Gravity.TOP | Gravity.START, z[0], z[1], 0, 0));
        } else if (bs.show && !name.isEmpty()) {
            TextView b = skText(24, Ui.INK, Ui.sans600);
            b.setText(name);
            b.setEllipsize(android.text.TextUtils.TruncateAt.END);
            b.setMaxWidth(Ui.px(520));
            b.setGravity(Gravity.END);
            main.addView(b, box(-2, -2, Gravity.TOP | Gravity.END, 0, 64, 132, 0));
        }
    }

    /** Clock and date in the clock slot's zone. */
    private void skClock() {
        ThemePack.Slot s = Ui.pack.slot("clock");
        if (!s.show) return;
        int[] z = Skeletons.zone(Ui.pack.skeleton, Skeletons.zoneOf(Ui.pack, "clock"));
        float size = "s".equals(s.size) ? 72 : "m".equals(s.size) ? 110 : 158;
        TextView clk = makeClock(size, Ui.clockBold);
        clk.setLetterSpacing(.06f);
        clk.setTextColor(Ui.INK);
        // the date stays readable from the sofa even under a small clock
        TextView dt = makeDate(Math.max(size * .2f, 24), .01f);
        dt.setTypeface(Ui.sans300);
        dt.setTextColor(Ui.INK_DIM | 0xFF000000);
        float dateTop = z[1] + size * 1.14f + 10;
        if (Skeletons.zoneOf(Ui.pack, "clock").startsWith("right")) {
            // a right-hand zone: clock and date end on the zone's right edge, in line with the card below
            float right = 1920 - (z[0] + z[2]);
            main.addView(clk, at(Gravity.TOP | Gravity.END, 0, z[1] + 10, right - size * .09f, 0));
            main.addView(dt, at(Gravity.TOP | Gravity.END, 0, dateTop, right, 0));
        } else {
            main.addView(clk, at(Gravity.TOP | Gravity.START, z[0], z[1] + 10, 0, 0));
            main.addView(dt, at(Gravity.TOP | Gravity.START, z[0] + 18, dateTop, 0, 0));
        }
    }

    /** Weather: now, the next three days and a detail strip (Today hi/lo, feels like, humidity, wind, rain). */
    private void skWeather() {
        ThemePack.Slot s = Ui.pack.slot("weather");
        if (!s.show) return;
        int TL = Gravity.TOP | Gravity.START;
        int ink = Ui.INK, dim = Ui.INK_DIM;
        boolean under = "kokpit".equals(Ui.pack.skeleton) && tubeOn();   // Kokpit: a compact card below the mini screen
        boolean full = !under && !"compact".equals(s.style);
        int cw = full ? 503 : 300, ch = full ? 222 : 140;
        int[] wz = Skeletons.zone(Ui.pack.skeleton, Skeletons.zoneOf(Ui.pack, "weather"));
        // Vitrin's compact card hugs what it shows (now only) instead of filling the zone with empty panel
        boolean hug = !full && wz != null && "vitrin".equals(Ui.pack.skeleton);
        int pw = hug ? 280 : wz == null ? cw : Math.max(cw, wz[2]), ph = wz == null || hug ? ch : Math.max(ch, wz[3]);   // 280: even side margins
        if (under) { pw = 560; ph = 140; }
        Heykel.Panel wx = new Heykel.Panel(this, Math.round(Ui.RADIUS));
        if (!hug) wx.setPadding(Ui.px((pw - cw) / 2f), Ui.px((ph - ch) / 2f), 0, 0);
        hkWx = new Heykel.Icon(this, Heykel.MOONCLOUD, ink);
        wx.addView(hkWx, box(84, 74, TL, 26, 27, 0, 0));
        hkTemp = skText(37, ink, Ui.sans300);
        hkTemp.setText("--°C");
        wx.addView(hkTemp, box(-2, -2, TL, 134, 17, 0, 0));
        hkDesc = skText(17, dim, Ui.sans500);
        wx.addView(hkDesc, box(124, -2, TL, 134, 74, 0, 0));
        wx.addView(new Heykel.Icon(this, Heykel.PIN, dim), box(16, 16, TL, 134, 105, 0, 0));
        hkCity = skText(16, dim, Ui.sans500);
        if (hug) hkCity.setEllipsize(android.text.TextUtils.TruncateAt.END);   // long city names end in … inside the narrow card
        wx.addView(hkCity, box(hug ? 280 - 157 - 18 : -2, -2, TL, 157, 104, 0, 0));
        if (full) {
            wx.addView(skLine(0x38FFFFFF), box(1, 98, TL, 266, 23, 0, 0));
            hkFore = new LinearLayout(this);
            for (int i = 0; i < 3; i++) {
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                col.addView(new Heykel.Icon(this, Heykel.SUNNY, ink), new LinearLayout.LayoutParams(Ui.px(36), Ui.px(36)));
                TextView d = skText(16, dim, Ui.sans500);
                d.setText("--");
                d.setGravity(Gravity.CENTER_HORIZONTAL);
                Ui.shrinkToFit(d);   // "Tomorrow" in a 78 px column under large text
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
                dl.topMargin = Ui.px(8);
                col.addView(d, dl);
                TextView tv = skText(23, ink, Ui.sans500);
                tv.setText("--°");
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
                tl.topMargin = Ui.px(4);
                col.addView(tv, tl);
                TextView lo = skText(16, dim, Ui.sans500);
                lo.setText("--°");
                col.addView(lo, new LinearLayout.LayoutParams(-2, -2));
                hkFore.addView(col, new LinearLayout.LayoutParams(Ui.px(78), -2));
            }
            wx.addView(hkFore, box(-2, -2, TL, 279, 20, 0, 0));
            wx.addView(skLine(0x26FFFFFF), box(455, 1, TL, 26, 152, 0, 0));
            hkDetail = new LinearLayout(this);
            String[] dl = {L.t("Bugün", "Today"), L.t("Hissedilen", "Feels like"), L.t("Nem", "Humidity"), L.t("Rüzgâr", "Wind"), L.t("Yağış", "Rain")};
            for (int i = 0; i < dl.length; i++) {
                LinearLayout c = new LinearLayout(this);
                c.setOrientation(LinearLayout.VERTICAL);
                TextView k = skText(15, dim, Ui.sans500);
                k.setText(dl[i]);
                c.addView(k);
                TextView v = skText(17, ink, Ui.sans500);
                v.setText("--");
                c.addView(v);
                hkDetail.addView(c, new LinearLayout.LayoutParams(Ui.px(i == 0 ? 99 : 89), -2));
            }
            wx.addView(hkDetail, box(-2, -2, TL, 26, 166 - Math.round((Ui.textScale - 1f) * 14), 0, 0));   // large text: the two lines still end inside the card
        }
        wx.setFocusable(false);
        if (hug) {   // keep the zone's centre line; a right-hand zone keeps its right edge
            boolean right = Skeletons.zoneOf(Ui.pack, "weather").startsWith("right");
            main.addView(wx, box(pw, ph, Gravity.TOP | Gravity.START, right ? wz[0] + wz[2] - pw : wz[0], wz[1] + (wz[3] - ph) / 2f, 0, 0));
        } else if (under) main.addView(wx, box(pw, ph, TL, 1280, 470, 0, 0));
        else main.addView(wx, zoneBox("weather", pw, ph));
        if (!weatherText.isEmpty()) skWeatherFill();
    }

    /** Fills the weather card from the hub's text; every 30 minutes also the 3-day forecast. */
    private void skWeatherFill() {
        if (ufTemp != null) { ufWeatherFill(); return; }
        if (dpWeather != null) { dpWeatherFill(); return; }
        if (czWeather != null) { czWeatherFill(); return; }
        if (adHava != null) { adWeatherFill(); return; }
        if (pkWeather != null) { pkWeatherFill(); return; }
        if (ksScene != null) { ksWeatherFill(); return; }
        if (lzWx != null) { lzWeatherFill(); return; }
        if (dkWx != null) { dkWeatherFill(); return; }
        if (modRack != null) { modWeatherFill(); return; }
        if (rkWx != null) { rkWeatherFill(); return; }
        if (artWx != null) { artWeatherFill(); return; }
        if (hkTemp == null || weatherText.isEmpty()) return;
        hkTemp.setText(wxTemp() + "C");
        String[] parts = wxDesc().split("·");
        String desc = parts[0].trim();
        StringBuilder title = new StringBuilder();
        for (String w : desc.split(" ")) if (!w.isEmpty()) title.append(title.length() > 0 ? " " : "").append(w.substring(0, 1).toUpperCase(L.locale())).append(w.substring(1));
        hkDesc.setText(title);
        hkCity.setText(parts.length > 1 ? parts[1].trim() : Weather.city);
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        boolean night = h >= 19 || h < 7;
        String d = desc.toLowerCase(L.locale());
        int code = d.startsWith("açık") || d.startsWith("clear") ? 0 : d.startsWith("parçalı") || d.startsWith("partly") ? 2
                : d.startsWith("bulutlu") || d.startsWith("cloud") || d.startsWith("sis") || d.startsWith("fog") ? 3 : 61;
        hkWx.setKind(Heykel.iconFor(code, night));
        if (hkFore == null || System.currentTimeMillis() - hkForeAt < 1_800_000L) return;
        hkForeAt = System.currentTimeMillis();
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { hkForeAt = 0; return; }
            final int[] icons = new int[3];
            for (int i = 0; i < 3 && i + 1 < f.length; i++) {
                int c = 3;
                try { c = Integer.parseInt(f[i + 1][2]); } catch (Exception ignored) { }
                icons[i] = Heykel.iconFor(c, false);
            }
            postUi(() -> {
                if (hkFore == null) return;
                for (int i = 0; i < 3 && i < hkFore.getChildCount() && i + 1 < f.length; i++) {
                    LinearLayout col = (LinearLayout) hkFore.getChildAt(i);
                    String[] day = f[i + 1];
                    ((Heykel.Icon) col.getChildAt(0)).setKind(icons[i]);
                    ((TextView) col.getChildAt(1)).setText(day[0]);
                    ((TextView) col.getChildAt(2)).setText(day[1]);
                    ((TextView) col.getChildAt(3)).setText(day[3]);
                }
                if (hkDetail != null) {
                    String[] t = f[0];
                    String[] vals = {t[0] + " / " + t[1], t[2], t[3], t[4], t[5]};
                    for (int i = 0; i < vals.length && i < hkDetail.getChildCount(); i++)
                        ((TextView) ((LinearLayout) hkDetail.getChildAt(i)).getChildAt(1)).setText(vals[i].isEmpty() ? "--" : vals[i]);
                }
            });
        });
    }

    /** The user's shortcuts (hidden while none are picked). Returns the focusable cells. */
    private List<View> skShortcuts() {
        List<View> cells = new ArrayList<>();
        ThemePack.Slot s = Ui.pack.slot("shortcuts");
        if (!s.show) return cells;
        List<Features.F> picked = Features.resolve(features(), Features.shortcutIds(prefs));
        boolean tileGrid = "pano".equals(Ui.pack.skeleton);
        if (picked.isEmpty() && !tileGrid) return cells;
        int TL = Gravity.TOP | Gravity.START;
        int n = Math.min(4, picked.size());
        int[] sz = Skeletons.zone(Ui.pack.skeleton, Skeletons.zoneOf(Ui.pack, "shortcuts"));
        int pw = sz == null ? 503 : Math.max(503, sz[2]), ph = sz == null ? 200 : Math.max(200, sz[3]);
        Heykel.Panel p = new Heykel.Panel(this, Math.round(Ui.RADIUS));
        p.setPadding(Ui.px((pw - 503) / 2f), Ui.px((ph - 200) / 2f), 0, 0);
        if (picked.isEmpty()) {
            TextView t = skText(18, Ui.INK, Ui.sans500);
            t.setText(L.t("Kısayollar", "Shortcuts"));
            p.addView(t, box(-2, -2, TL, 30, 22, 0, 0));
            TextView h = Ui.text(this, Ui.sans300, 17, Ui.INK_DIM);
            h.setText(L.t("Sık kullandıklarını buraya koy: kontrol merkezinde OK'a basılı tut.", "Pin what you use most: hold OK on it in the control centre."));
            h.setMaxLines(2);
            p.addView(h, box(300, -2, TL, 166, 84, 0, 0));
            Heykel.Cell cell = new Heykel.Cell(this);
            cell.addView(new Heykel.Icon(this, Heykel.MENU, Ui.INK), box(40, 40, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));
            TextView l = skText(16, Ui.INK, Ui.sans500);
            l.setText(L.t("Tümü", "All"));
            cell.addView(l, box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 83, 0, 0));
            cell.setOnClickListener(v -> openSettings());
            p.addView(cell, box(120, 120, TL, 26, 62, 0, 0));
            cells.add(cell);
            skStops.add(cell);
            main.addView(p, zoneBox("shortcuts", pw, ph));
            return cells;
        }
        TextView t = skText(18, Ui.INK, Ui.sans500);
        t.setText(L.t("Kısayollar", "Shortcuts"));
        p.addView(t, box(-2, -2, TL, 30, 22, 0, 0));
        for (int i = 0; i < n; i++) {
            final Features.F f = picked.get(i);
            Heykel.Cell cell = new Heykel.Cell(this);
            cell.addView(PackIcons.dockIcon(this, Ui.pack, f.id, f.icon, Ui.INK), box(40, 40, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));
            TextView l = skText(16, Ui.INK, Ui.sans500);
            l.setText(f.label());
            l.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.addView(l, box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 83, 0, 0));
            cell.setOnClickListener(v -> f.open.run());
            p.addView(cell, box(106, 120, TL, 17 + i * 123, 62, 0, 0));
            cells.add(cell);
            skStops.add(cell);
        }
        main.addView(p, zoneBox("shortcuts", pw, ph));
        return cells;
    }

    /** The apps row: installed TV apps with their banners, then "All apps". */
    private List<View> skApps() {
        List<View> out = new ArrayList<>();
        ThemePack.Slot s = Ui.pack.slot("apps");
        actionRow = new LinearLayout(this);
        actionRow.setClipChildren(false);
        actionRow.setClipToPadding(false);
        int max = Ui.pack.studio != null ? 6 : s.max > 0 ? s.max : 6;
        final WatchNext.Item cont = homeContinue;
        List<Heykel.Tile> tiles = new ArrayList<>();
        for (String[] a : skAppList(cont != null ? Math.max(1, max - 1) : max)) tiles.add(Heykel.app(this, a[0], a[1]));
        tiles.add(Heykel.allApps(this));
        if (cont != null) tiles.add(0, null);   // its place; built below, once the size is known
        int[] az = Skeletons.zone(Ui.pack.skeleton, Skeletons.zoneOf(Ui.pack, "apps"));
        float zw = az == null ? 1760 : az[2];
        float tw = Math.min(232, (zw - 25 * (tiles.size() - 1)) / tiles.size()), th = tw * 128 / 232;
        boolean compact = Ui.pack.studio != null || "s".equals(s.size) || "ayaz".equals(Ui.pack.id);
        if (compact) th = tw = Math.min("ayaz".equals(Ui.pack.id) ? 132 : 120, tw);
        if (cont != null) tiles.set(0, continueTile(cont, Ui.px(tw), Ui.px(th)));
        for (int j = 0; j < tiles.size(); j++) {
            Heykel.Tile t = tiles.get(j);
            if (CONTINUE_TAG.equals(t.getTag())) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(tw), Ui.px(th));
                actionRow.addView(t, lp);
                out.add(t);
                skStops.add(t);
                continue;
            }
            if (compact) {
                for (int k = 0; k < t.getChildCount(); k++) {
                    View child = t.getChildAt(k);
                    FrameLayout.LayoutParams cell = (FrameLayout.LayoutParams) child.getLayoutParams();
                    if (child instanceof android.widget.TextView) {
                        android.widget.TextView label = (android.widget.TextView) child;
                        if (t.pkg == null) label.setText(L.t("Tümü", "All apps"));
                        else if ("com.google.android.youtube.tvmusic".equals(t.pkg)) label.setText("YT Music");
                        label.setSingleLine(true);
                        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        label.setMaxWidth(Ui.px(tw - 8));
                        label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.sized(16));
                        cell.bottomMargin = Ui.px(14);
                    } else {
                        cell.topMargin = Ui.px(t.pkg == null ? 26 : 20);
                    }
                }
            }
            if (t.pkg == null) t.setOnClickListener(v -> openDrawer());
            else { t.setOnClickListener(v -> launchPkg(t.pkg, t.label)); appHold(t, t.pkg, t.label); }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(tw), Ui.px(th));
            if (j > 0) lp.leftMargin = Ui.px(25);
            actionRow.addView(t, lp);
            out.add(t);
            skStops.add(t);
        }
        if (Ui.pack.studio!=null) {
            ThemePack.Studio st = Ui.pack.studio;
            float w = 8000;
            actionRow.setGravity("left".equals(st.appsAlign) ? Gravity.START : "right".equals(st.appsAlign) ? Gravity.END : Gravity.CENTER_HORIZONTAL);
            float left = "left".equals(st.appsAlign) ? st.appsX : "right".equals(st.appsAlign) ? st.appsX - w : st.appsX - w / 2;
            main.addView(actionRow, box(w, th, Gravity.TOP | Gravity.START, left, st.appsY, 0, 0));
        }
        else if ("sakin".equals(Ui.pack.skeleton)) main.addView(actionRow, box(-2, th, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 750, 0, 0));
        else if ("heykel".equals(Ui.pack.id)) main.addView(actionRow, box(-2, th, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 801, 0, 0));
        else if (compact || "sakin".equals(Ui.pack.skeleton) || "kokpit".equals(Ui.pack.skeleton)) main.addView(actionRow, box(-2, th, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, az[1], 0, 0));
        else main.addView(actionRow, zoneBox("apps", -2, th));
        return out;
    }

    private static final String CONTINUE_TAG = "continue";

    /**
     * The apps row's "Continue" tile: the show's picture, its name and a progress line, like Google TV's own top row.
     * OK opens it where it was left (child lock still asks first).
     */
    private Heykel.Tile continueTile(WatchNext.Item it, int w, int h) {
        String label = L.t("Devam et: ", "Continue: ") + it.title;
        Heykel.Tile t = new Heykel.Tile(this, it.pkg, label, (android.graphics.Bitmap) null, false);
        t.setTag(CONTINUE_TAG);
        String meta = WatchNext.meta(it);
        t.setContentDescription(meta == null || meta.isEmpty() ? label : label + ", " + meta);
        final int r = Ui.px(16), inset = Ui.px(2);
        FrameLayout pic = new FrameLayout(this);
        pic.setBackground(Ui.rounded(16, 0xFF24242A, 0));
        pic.setClipToOutline(true);
        pic.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
        });
        android.widget.ImageView img = new android.widget.ImageView(this);
        if (it.art != null) {
            img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            Thumbs.app = getApplicationContext();
            Thumbs.load(it.art, img, w);
            pic.addView(img, new FrameLayout.LayoutParams(-1, -1));
        } else {
            PackIcons.bindAppIcon(img, this, Ui.pack, it.pkg);
            int icon = Math.min(Ui.px(44), h / 3);   // below the "Continue" line, above the name
            FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(icon, icon, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
            il.topMargin = Math.max(Ui.px(32), (h - icon) / 2 - Ui.px(10));
            pic.addView(img, il);
        }
        View shade = new View(this);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0xD9000000}));
        pic.addView(shade, new FrameLayout.LayoutParams(-1, Math.max(h / 2, Ui.px(56)), Gravity.BOTTOM));
        TextView kicker = Ui.text(this, Ui.sans600, 13, Heykel.GOLD);
        kicker.setText(L.t("DEVAM ET", "CONTINUE"));
        kicker.setLetterSpacing(.12f);
        kicker.setShadowLayer(Ui.px(6), 0, 0, 0xCC000000);
        FrameLayout.LayoutParams kl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        kl.leftMargin = kl.topMargin = Ui.px(10);
        pic.addView(kicker, kl);
        TextView name = Ui.text(this, Ui.sans600, h < Ui.px(100) ? 14 : 17, Ui.INK);
        name.setText(it.episode != null && !it.episode.isEmpty() && h >= Ui.px(100) ? it.title + " · " + it.episode : it.title);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
        nl.leftMargin = nl.rightMargin = Ui.px(10);
        nl.bottomMargin = Ui.px(12);
        pic.addView(name, nl);
        float p = it.progress();
        if (p > 0f) {
            FrameLayout track = new FrameLayout(this);
            track.setBackgroundColor(0x40FFFFFF);
            View done = new View(this);
            done.setBackgroundColor(Heykel.GOLD);
            track.addView(done, new FrameLayout.LayoutParams(Math.max(Ui.px(6), Math.round((w - 2 * inset) * p)), -1));
            pic.addView(track, new FrameLayout.LayoutParams(-1, Ui.px(4), Gravity.BOTTOM));
        }
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-1, -1);
        pl.setMargins(inset, inset, inset, inset);
        t.addView(pic, pl);
        t.setOnClickListener(v -> openWatchNext(it));
        return t;
    }

    /** Back home: read Watch Next off the main thread and update the Continue tile in place (no rebuild). */
    private void refreshHomeContinue() {
        if (!WatchNext.allowed(this) || !WatchNext.available(this)) return;
        runBg(() -> {
            WatchNext.Item it = WatchNext.pickHome(WatchNext.read(this, 4));
            postUi(() -> applyHomeContinue(it));
        });
    }

    private void applyHomeContinue(WatchNext.Item it) {
        if (it != null && !Lock.shows(this, it.pkg)) it = null;   // guest mode: nothing from an app the guest can't use
        if (WatchNext.same(homeContinue, it)) return;
        homeContinue = it;
        LinearLayout row = actionRow;
        if (row == null || !row.isAttachedToWindow() || row.getChildCount() == 0) return;
        View first = row.getChildAt(0);
        boolean had = CONTINUE_TAG.equals(first.getTag());
        if (it == null) {
            if (!had) return;
            row.removeView(first);
            skStops.remove(first);
            if (row.getChildCount() > 0) ((LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams()).leftMargin = 0;
            row.requestLayout();
            return;
        }
        LinearLayout.LayoutParams ref = (LinearLayout.LayoutParams) row.getChildAt(row.getChildCount() - 1).getLayoutParams();
        Heykel.Tile nt = continueTile(it, ref.width, ref.height);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ref.width, ref.height);
        if (had) {
            boolean focused = first.hasFocus();
            row.removeView(first);
            skStops.remove(first);
            row.addView(nt, 0, lp);
            if (focused) nt.requestFocus();
        } else {
            if (row.getChildCount() >= 3) {   // keep the row's width: the last app gives its place (All apps stays)
                View last = row.getChildAt(row.getChildCount() - 2);
                if (last.hasFocus()) row.getChildAt(row.getChildCount() - 1).requestFocus();
                row.removeView(last);
                skStops.remove(last);
            }
            ((LinearLayout.LayoutParams) first.getLayoutParams()).leftMargin = ref.leftMargin;
            row.addView(nt, 0, lp);
        }
        skStops.add(nt);
    }

    /** The apps a row shows, {package, name}: the well-known TV apps first, then the rest (the player first, Play Store last). */
    private List<String[]> skAppList(int max) {
        List<String[]> tiles = new ArrayList<>();
        PackageManager pm = getPackageManager();
        String[][] known = {{"com.google.android.youtube.tv", "YouTube"}, {"com.netflix.ninja", "Netflix"}, {"com.amazon.amazonvideo.livingroom", "Prime Video"},
                {"com.disney.disneyplus", "Disney+"}, {"com.blutv.android", "BluTV"}, {"com.turktelekom.tvplus", "TV+"}};
        java.util.Set<String> skip = new java.util.HashSet<>(java.util.Arrays.asList(getPackageName(), "com.android.tv.settings", "com.android.settings"));
        skip.addAll(hidden());   // "Not on shelf" in All apps holds for every theme's app row too
        for (int i = 0; i < known.length && tiles.size() < max; i++)
            if (!skip.contains(known[i][0]) && (pm.getLeanbackLaunchIntentForPackage(known[i][0]) != null || pm.getLaunchIntentForPackage(known[i][0]) != null)) {
                tiles.add(known[i]);
                skip.add(known[i][0]);
            }
        List<String[]> more = new ArrayList<>();
        for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            String pk = ri.activityInfo.packageName;
            if (skip.add(pk)) more.add(new String[]{pk, String.valueOf(ri.loadLabel(pm))});
        }
        java.util.Collections.sort(more, (a, b) -> appRank(a[0]) - appRank(b[0]));
        tiles.addAll(more);
        // the user's order first: apps moved with "Move left / right" stay where they were put
        List<String> pinned = ShelfOrder.parse(prefs.getString(ShelfOrder.PREF, ""));
        java.util.Set<String> hid = hidden();
        List<String> have = new ArrayList<>();
        for (String[] t : tiles) have.add(t[0]);
        for (String p : pinned)   // a pinned app without a TV launcher entry (a phone app): it was added on purpose
            if (!have.contains(p) && !hid.contains(p) && !p.equals(getPackageName()) && pm.getLaunchIntentForPackage(p) != null) {
                try { tiles.add(new String[]{p, String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0)))}); have.add(p); }
                catch (Exception ignored) { }
            }
        Map<String, List<String>> folders = Folders.parse(prefs.getString(Folders.PREF, ""));
        for (String p : pinned)   // a folder put on the row: one tile, and its apps leave the row
            if (Folders.isRow(p) && folders.containsKey(p.substring(Folders.ROW.length())) && !have.contains(p)) {
                String fname = p.substring(Folders.ROW.length());
                tiles.add(new String[]{p, fname});
                have.add(p);
                have.removeAll(folders.get(fname));
            }
        List<String> order = ShelfOrder.merge(pinned, have);
        java.util.Map<String, String> names = AppNames.parse(prefs.getString(AppNames.PREF, ""));
        List<String[]> out = new ArrayList<>();
        for (String p : order) {
            if (out.size() >= max) break;
            if (!Lock.shows(this, p)) continue;   // guest mode: only the picked apps
            for (String[] t : tiles) if (t[0].equals(p)) { out.add(new String[]{t[0], AppNames.label(names, t[0], t[1])}); break; }
        }
        return out;
    }

    /** Long press on an app of a theme's row: open, move, take off the row, app info, uninstall. */
    private void appHold(View v, String pkg, String label) {
        if (v == null || pkg == null) return;
        v.setOnLongClickListener(x -> { rowMenu(pkg, label); return true; });
    }

    private void rowMenu(String pkg, String label) {
        List<String> row = new ArrayList<>();
        for (String[] t : skAppList(99)) row.add(t[0]);
        boolean[] room = ShelfOrder.room(row, pkg);
        List<String> items = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        items.add(L.t("Aç", "Open")); acts.add(() -> launchPkg(pkg, label));
        if (room[0]) {
            items.add(L.t("Sola taşı", "Move left")); acts.add(() -> moveOnRow(row, pkg, ShelfOrder.LEFT));
            items.add(L.t("En başa taşı", "Move to the start")); acts.add(() -> moveOnRow(row, pkg, ShelfOrder.FIRST));
        }
        if (room[1]) { items.add(L.t("Sağa taşı", "Move right")); acts.add(() -> moveOnRow(row, pkg, ShelfOrder.RIGHT)); }
        if (Folders.isRow(pkg)) {   // a folder: its apps come back to the row when it leaves
            items.add(L.t("Raftan kaldır (klasör kalır)", "Take off the row (the folder stays)")); acts.add(() -> {
                folderOffRow(label);
                recreate();
            });
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Klasör: ", "Folder: ") + label)
                    .setItems(items.toArray(new String[0]), (d, which) -> acts.get(which).run())
                    .show();
            return;
        }
        items.add(L.t("Raftan kaldır", "Remove from the row")); acts.add(() -> {
            Set<String> h = hidden();
            h.add(pkg);
            prefs.edit().putStringSet("hidden", h).apply();
            Toast.makeText(this, L.t("Tüm uygulamalar'dan geri ekleyebilirsiniz", "You can add it back from All apps"), Toast.LENGTH_SHORT).show();
            recreate();
        });
        items.add(L.t("Yeniden adlandır", "Rename")); acts.add(() -> renameApp(pkg, label));
        items.add(L.t("Simgeyi değiştir", "Change icon")); acts.add(() -> changeIcon(pkg, label));
        items.add(L.t("Uygulama bilgisi", "App info")); acts.add(() -> appInfo(pkg));
        if (canUninstall(pkg)) { items.add(L.t("Kaldır", "Uninstall")); acts.add(() -> uninstall(pkg)); }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(label)
                .setItems(items.toArray(new String[0]), (d, which) -> acts.get(which).run())
                .show();
    }

    /** Writes the whole row down in its new order, then rebuilds the home with the focus on the moved app. */
    private void moveOnRow(List<String> row, String pkg, int how) {
        List<String> next = ShelfOrder.move(row, pkg, how);
        prefs.edit().putString(ShelfOrder.PREF, String.join(",", next)).putString("focus_pkg", pkg).apply();
        android.util.Log.i("SedirHome", "row order: " + String.join(",", next.subList(0, Math.min(8, next.size()))));
        recreate();
    }

    /** After a move, the focus goes back to the app that moved. */
    private void focusMovedApp() {
        String pkg = prefs.getString("focus_pkg", null);
        if (pkg == null) return;
        prefs.edit().remove("focus_pkg").apply();
        for (View v : skStops) if (v instanceof Heykel.Tile && pkg.equals(((Heykel.Tile) v).pkg) || pkg.equals(v.getTag(R.id.sedir_pkg))) { v.requestFocus(); return; }
    }

    /** Timed watching: the parent gives the TV for N minutes with the PIN; then the screen says so and goes off. */
    private void openTimedWatching() {
        if (!HomeRole.helperOn(this) && !getIntent().getBooleanExtra("helperwarned", false)) {
            // without the helper, Android does not let Sedir come forward over another app when the time is up
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Süreli izleme", "Timed watching"))
                    .setMessage(L.t("Süre dolunca başka bir uygulamanın üstüne çıkıp ekranı kapatabilmek için Home tuşu yardımcısı gerekir.",
                            "To come up over another app and turn the screen off when the time is up, Sedir needs the Home key helper."))
                    .setPositiveButton(L.t("Yardımcıyı aç", "Turn on the helper"), (d, w) -> HomeRole.disclose(this))
                    .setNegativeButton(L.t("Yine de başlat", "Start anyway"), (d, w) -> { getIntent().putExtra("helperwarned", true); openTimedWatching(); })
                    .show();
            return;
        }
        if (!Lock.hasPin(this)) {
            Toast.makeText(this, L.t("Önce Ayarlar › Kilit'ten bir PIN belirleyin", "First set a PIN in Settings › Lock"), Toast.LENGTH_LONG).show();
            openSettings();
            return;
        }
        Lock.ask(this, L.t("Süreli izleme", "Timed watching"), () -> {
            final int[] mins = {15, 30, 45, 60, 90, 120};
            List<String> items = new ArrayList<>();
            for (int m : mins) items.add(m + L.t(" dakika", " minutes"));
            boolean on = Lock.sessionOn(this) && !Lock.sessionOver(Lock.sessionUntil(this), System.currentTimeMillis());
            if (on) items.add(L.t("Süreyi bitir", "End the timer"));
            String title = on ? L.t("Süre ", "Ends at ") + new java.text.SimpleDateFormat("HH:mm", L.locale()).format(new java.util.Date(Lock.sessionUntil(this))) + L.t("'de bitiyor", "")
                    : L.t("Ne kadar izlesin?", "How long?");
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(title)
                    .setItems(items.toArray(new String[0]), (d, which) -> {
                        if (which >= mins.length) { Lock.endSession(this); Toast.makeText(this, L.t("Süre bitirildi", "Timer ended"), Toast.LENGTH_SHORT).show(); return; }
                        Lock.startSession(this, mins[which]);
                        String end = new java.text.SimpleDateFormat("HH:mm", L.locale()).format(new java.util.Date(Lock.sessionUntil(this)));
                        android.util.Log.i("SedirHome", "timed watching: " + mins[which] + " min, until " + end);
                        Toast.makeText(this, mins[which] + L.t(" dakika; ekran ", " minutes; the screen turns off at ") + end + L.t("'de kapanır", ""), Toast.LENGTH_LONG).show();
                    })
                    .show();
        }, null);
    }

    /**
     * Guest mode: the owner picks the apps a guest may use; the home screen shows only those, settings and every
     * other app ask for the PIN, and leaving guest mode asks for it too. Nothing is removed or changed for the owner.
     */
    private void openGuest() {
        if (!Lock.hasPin(this)) {
            Toast.makeText(this, L.t("Önce Ayarlar › Kilit'ten bir PIN belirleyin", "First set a PIN in Settings › Lock"), Toast.LENGTH_LONG).show();
            openSettings();
            return;
        }
        if (Lock.guest(this)) {
            Lock.ask(this, L.t("Misafir modundan çıkılsın mı?", "Leave guest mode?"), () -> {
                prefs.edit().putBoolean(Lock.GUEST, false).apply();
                Lock.relock();
                android.util.Log.i("SedirHome", "guest mode: off");
                Toast.makeText(this, L.t("Misafir modu kapandı", "Guest mode is off"), Toast.LENGTH_SHORT).show();
                recreate();
            }, null);
            return;
        }
        Lock.ask(this, L.t("Misafir modu", "Guest mode"), () -> {
            PackageManager pm = getPackageManager();
            java.util.TreeMap<String, String> found = new java.util.TreeMap<>(java.text.Collator.getInstance(L.locale()));
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
                for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                    String p = ri.activityInfo.packageName;
                    if (p.equals(getPackageName()) || found.containsValue(p) || "com.android.tv.settings".equals(p) || "com.android.settings".equals(p)) continue;
                    found.put(appLabel(p) + "\u0000" + p, p);
                }
            final List<String> pkgs = new ArrayList<>(found.values());
            String[] names = new String[pkgs.size()];
            final boolean[] on = new boolean[pkgs.size()];
            List<String> was = Lock.guestApps(this);
            for (int i = 0; i < names.length; i++) { names[i] = appLabel(pkgs.get(i)); on[i] = was.contains(pkgs.get(i)); }
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Misafir hangi uygulamaları kullansın?", "Which apps may a guest use?"))
                    .setMultiChoiceItems(names, on, (d, which, checked) -> on[which] = checked)
                    .setPositiveButton(L.t("Başlat", "Start"), (d, w) -> {
                        List<String> pick = new ArrayList<>();
                        for (int i = 0; i < on.length; i++) if (on[i]) pick.add(pkgs.get(i));
                        if (pick.isEmpty()) { Toast.makeText(this, L.t("En az bir uygulama seçin", "Pick at least one app"), Toast.LENGTH_SHORT).show(); return; }
                        prefs.edit().putString(Lock.GUEST_APPS, String.join(",", pick)).putBoolean(Lock.GUEST, true).apply();
                        Lock.relock();   // the PIN just typed must not leave settings open for the guest
                        android.util.Log.i("SedirHome", "guest mode: on, " + String.join(",", pick));
                        Toast.makeText(this, L.t("Misafir modu açık. Çıkmak için: Misafir modu › PIN", "Guest mode is on. To leave: Guest mode › PIN"), Toast.LENGTH_LONG).show();
                        recreate();
                    })
                    .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                    .show();
        }, null);
    }

    /**
     * Notifications on the home screen (opt-in): other apps' current notifications, newest first; OK opens the one
     * picked, through the lock like any app. Read from the notification-access service only while this list is shown.
     */
    private void openNotifs() {
        if (!MediaListener.connected()) {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(L.t("Bildirimler", "Notifications"))
                    .setMessage(L.t("Bildirimleri burada görmek için Sedir'e bildirim erişimi verin: Ayarlar › Uygulamalar › Özel uygulama erişimi › Bildirim erişimi › Sedir. Bildirimler yalnızca bu ekranda gösterilir; saklanmaz ve TV'den dışarı gönderilmez.",
                            "To see notifications here, give Sedir notification access: Settings › Apps › Special app access › Notification access › Sedir. They are only shown on this screen; nothing is stored or sent off the TV."))
                    .setPositiveButton(L.t("Ayarları aç", "Open settings"), (d, w) -> {
                        try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                        catch (Exception e) { Toast.makeText(this, L.t("Bu TV'de o ekran yok: Ayarlar › Uygulamalar'a bakın", "This TV has no such screen: look in Settings › Apps"), Toast.LENGTH_LONG).show(); }
                    })
                    .setNegativeButton(L.t("Kapat", "Close"), null)
                    .show();
            return;
        }
        final List<MediaListener.Notif> list = new ArrayList<>();
        for (MediaListener.Notif n : MediaListener.active(this)) if (Lock.shows(this, n.pkg)) list.add(n);
        android.util.Log.i("SedirHome", "notifications: " + list.size());
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(list.isEmpty() ? L.t("Bildirim yok", "No notifications") : L.t("Bildirimler", "Notifications") + " · " + list.size())
                .setNegativeButton(L.t("Kapat", "Close"), null);
        if (list.isEmpty()) {
            b.setMessage(L.t("Yeni bir bildirim gelince burada görünür.", "New notifications show up here."));
        } else {
            boolean tr = L.tr();
            long now = System.currentTimeMillis();
            String[] items = new String[list.size()];
            for (int i = 0; i < items.length; i++) {
                MediaListener.Notif n = list.get(i);
                items[i] = appLabel(n.pkg) + "  ·  " + NotifRule.age(n.when, now, tr) + "\n" + n.title + (n.text.isEmpty() ? "" : " — " + n.text);
            }
            b.setItems(items, (d, which) -> openNotif(list.get(which)));
        }
        b.show();
    }

    private void openNotif(MediaListener.Notif n) {
        if (!Lock.allowed(this, n.pkg)) { Lock.ask(this, appLabel(n.pkg) + L.t(" kilitli.", " is locked."), () -> openNotif(n), null); return; }
        try {
            if (n.open != null) n.open.send();
            else launchPkg(n.pkg, appLabel(n.pkg));
        } catch (Exception e) {
            launchPkg(n.pkg, appLabel(n.pkg));
        }
    }

    /** Test patterns for setting the TV's picture by eye. */
    private void openPatterns() {
        try { startActivity(new Intent(this, PatternActivity.class)); }
        catch (Exception e) { android.util.Log.w("SedirHome", "patterns", e); }
    }

    /** The TV's inputs: one press to HDMI 1, the console, the set-top box. */
    private void openInputs() {
        List<TvInputs.In> ins = TvInputs.list(this);
        if (ins.isEmpty()) { Toast.makeText(this, L.t("Bu cihazda TV girişi yok", "This device has no TV inputs"), Toast.LENGTH_SHORT).show(); return; }
        String[] names = new String[ins.size()];
        for (int i = 0; i < names.length; i++) names[i] = ins.get(i).label;
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Girişler", "Inputs"))
                .setItems(names, (d, which) -> {
                    TvInputs.In in = ins.get(which);
                    android.util.Log.i("SedirHome", "input: " + in.id);
                    if (!Lock.allowed(this, "input:" + in.id)) { Lock.ask(this, in.label + L.t(" kilitli.", " is locked."), () -> TvInputs.open(this, in.id), null); return; }
                    if (!TvInputs.open(this, in.id)) Toast.makeText(this, L.t("Giriş açılamadı: ", "Couldn't open the input: ") + in.label, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    /** "Open at start-up": once per start of the device, the chosen app or input opens over the home screen. */
    private void startupOpen() {
        String v = prefs.getString(Startup.PREF, "");
        int boot = android.provider.Settings.Global.getInt(getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, 0);
        if (!Startup.due(v, boot, prefs.getInt(Startup.DONE, -1))) return;
        prefs.edit().putInt(Startup.DONE, boot).apply();   // once: Home after that is the home screen
        String t = Startup.target(v);
        android.util.Log.i("SedirHome", "start-up open: " + v + " (boot " + boot + ")");
        ui.postDelayed(() -> {
            if (Startup.isApp(v)) launchPkg(t, t);
            else if (!TvInputs.open(this, t)) Toast.makeText(this, L.t("Açılış girişi açılamadı", "Couldn't open the start-up input"), Toast.LENGTH_SHORT).show();
        }, 1200);
    }

    private void appInfo(String pkg) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) { openSettings(Settings.ACTION_SETTINGS); }
    }

    /** Only apps the user installed: system apps can't be removed, only turned off in their settings. */
    private boolean canUninstall(String pkg) {
        try {
            android.content.pm.ApplicationInfo ai = getPackageManager().getApplicationInfo(pkg, 0);
            return (ai.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0;
        } catch (Exception e) { return false; }
    }

    /** Android asks the user to confirm; Sedir removes nothing itself. */
    private void uninstall(String pkg) {
        try { startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { appInfo(pkg); }
    }

    /** Extra app order: the player first, Play Store last. */
    private static int appRank(String pkg) {
        if (pkg.equals("com.google.android.youtube.tvmusic")) return 1;
        if (pkg.equals("com.android.vending")) return 9;
        return 5;
    }

    /** Vitrin: a big stage (the theme's background), clock and music left, weather and shortcuts right, apps below. */
    private void skStudio() {
        skBegin();
        ThemePack.Studio s = Ui.pack.studio;
        TextView clock = makeClock(s.size, Ui.clockBold);
        clock.setTextColor(s.ink);
        clock.setPadding(0, 0, 0, 0);
        clock.setLetterSpacing(s.clockSpacing / 100f);
        studioShadow(clock, s.shadow, s.size);
        main.addView(clock, studioText(s.clockX, s.clockY, s.size * 1.3f, s.clockAlign, clock));
        TextView calendar = makeDate(s.dateSize, s.dateSpacing / 100f);
        calendar.setTypeface(Ui.packFace(this, Ui.pack, s.dateFont, s.dateWeight));
        calendar.setTextColor(s.dateInk);
        calendar.setAllCaps(s.dateCaps);
        studioShadow(calendar, s.shadow, s.dateSize);
        calendar.setVisibility(s.dateShow ? View.VISIBLE : View.GONE);
        main.addView(calendar, studioText(s.dateX, s.dateY, s.dateSize * 1.5f, s.dateAlign, calendar));
        List<View> apps = skApps();
        // no "YouTube" tile at the end of the apps: the dock's Player key opens the same panel
        if (!s.appsShow) {
            actionRow.setVisibility(View.GONE);
            for (View a : apps) { a.setFocusable(false); skStops.remove(a); }
            apps.clear();
        }
        List<View> bar = skDock();
        if (apps.isEmpty()) skRows.add(bar);
        else if ("top".equals(s.edge)) { skRows.add(bar); skRows.add(apps); }
        else { skRows.add(apps); skRows.add(bar); }
        List<View> first = apps.isEmpty() ? bar : apps;
        main.post(() -> { if (!first.isEmpty() && first.get(0).isAttachedToWindow() && !panelOpenForStudio()) first.get(0).requestFocus(); });
    }

    /**
     * A single-line text anchored at (x, y) in design pixels: x is the left edge, centre or right edge of the text
     * as {@code align} says, y its top. The box is far wider than the screen so the text never wraps or clips.
     */
    private FrameLayout.LayoutParams studioText(float x, float y, float h, String align, TextView v) {
        float w = 8000;
        v.setSingleLine(true);
        if (Ui.pack.studio.glyphTop) v.setTranslationY(-topGap(v));
        switch (align) {
            case "left": v.setGravity(Gravity.START | Gravity.TOP); return box(w, h, Gravity.TOP | Gravity.START, x, y, 0, 0);
            case "right": v.setGravity(Gravity.END | Gravity.TOP); return box(w, h, Gravity.TOP | Gravity.START, x - w, y, 0, 0);
            default: v.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP); return box(w, h, Gravity.TOP | Gravity.START, x - w / 2, y, 0, 0);
        }
    }

    /** Y is where the letters start, not the font's line box: Y 0 puts the top of the digits on the screen edge. */
    static float topGap(TextView v) {
        Paint p = v.getPaint();
        String sample = "0123456789";   // digits: the same line for the clock and the date, before their text is set
        android.graphics.Rect r = new android.graphics.Rect();
        p.getTextBounds(sample, 0, sample.length(), r);
        float pad = v.getIncludeFontPadding() ? p.getFontMetrics().top - p.getFontMetrics().ascent : 0;
        return Math.max(0, -p.getFontMetrics().ascent + r.top - pad);   // empty space above the digits, in screen px
    }

    private static void studioShadow(TextView v, int strength, float size) {
        if (strength <= 0) { v.setShadowLayer(0, 0, 0, 0); return; }
        float k = strength / 100f;
        v.setShadowLayer(Ui.px(Math.max(2, Math.min(40, size * .06f)) * k + 1), 0, Ui.px(2 * k), ((int) (0xdd * k) << 24));
    }

    private boolean panelOpenForStudio() {
        View v = getCurrentFocus();
        return v != null && !skStops.contains(v);
    }

    private void linkStudio(List<List<View>> rows) {
        ThemePack.Studio s = Ui.pack.studio;
        if (s==null || !s.side()) return;
        if (rows.size()==1) {   // apps hidden: the dock is the only row
            List<View> bar = rows.get(0);
            for (int i=0;i<bar.size();i++) {
                View key = bar.get(i);
                key.setNextFocusUpId(bar.get(Math.max(0,i-1)).getId());
                key.setNextFocusDownId(bar.get(Math.min(bar.size()-1,i+1)).getId());
                key.setNextFocusLeftId(key.getId());
                key.setNextFocusRightId(key.getId());
            }
            return;
        }
        if (rows.size()!=2) return;
        List<View> apps = rows.get(0), bar = rows.get(1);
        if (apps.isEmpty() || bar.isEmpty()) return;
        boolean left = "left".equals(s.edge);
        View entry = apps.get(left ? 0 : apps.size()-1);
        int target = bar.get(bar.size()/2).getId();
        if (left) entry.setNextFocusLeftId(target); else entry.setNextFocusRightId(target);
        for (View a : apps) a.setNextFocusDownId(target);
        for (int i=0;i<bar.size();i++) {
            View key = bar.get(i);
            key.setNextFocusUpId(bar.get(Math.max(0,i-1)).getId());
            key.setNextFocusDownId(bar.get(Math.min(bar.size()-1,i+1)).getId());
            key.setNextFocusLeftId(left?key.getId():entry.getId());
            key.setNextFocusRightId(left?entry.getId():key.getId());
        }
    }

    private void skVitrin() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skNav(skRow());
        skClock();
        List<View> mid = skRow();
        ThemePack.Slot ms = Ui.pack.slot("music");
        if (ms.show) addMusic(MusicCard.HEYKEL, zoneBox("music", 440, 176));
        skWeather();
        List<View> cuts = skShortcuts();
        List<View> apps = skApps();
        List<View> bar = skDock();
        if ("heykel".equals(Ui.pack.id)) {
            Heykel.Wave wave = new Heykel.Wave(this, 82);
            wave.playing = () -> music != null && music.playing();
            main.addView(wave, box(526, 82, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 700, 0, 0));
        }
        // rows: the music keys and the shortcut cells share the middle band
        main.post(() -> {
            if (music != null) for (View k : music.keys()) { mid.add(k); skStops.add(k); }
            mid.addAll(cuts);
            skRows.add(apps);
            skRows.add(bar);
            Skeletons.link(skRows);
            View cf = getCurrentFocus();
            if ((cf == null || !apps.contains(cf) && skRows.get(0).contains(cf)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /**
     * The theme's bottom bar, from its "bar" slot: "wave" (voice, the music's sound wave, volume, brightness,
     * full screen), "dock" (a row of labelled feature keys) or "none". Each skeleton has its own default, so a
     * theme never shows another theme's bar by accident.
     */
    private List<String> dockKeys() {
        List<String> out = new ArrayList<>();
        for (String key : Ui.pack.slot("bar").keys) {
            if ("music".equals(key) || "menu".equals(key) || "catalog".equals(key) || "theme".equals(key)) continue;
            String id = key;
            if ("|".equals(id) || !out.contains(id)) out.add(id);
        }
        if (out.isEmpty()) java.util.Collections.addAll(out, "dim", "sleep", "|", "alarm", "today", "tube", "|", "clean", "wall", "settings");
        else if (!out.contains("settings")) out.add("settings");
        if (!out.contains("tube")) {   // the YouTube window's remote, in every dock: beside Today, else before Settings
            int at = out.indexOf("today");
            out.add(at >= 0 ? at + 1 : out.indexOf("settings"), "tube");
        }
        if (!out.contains("zapla")) out.add(out.indexOf("tube") + 1, "zapla");   // continue watching, beside the Player
        if (!out.contains("power")) out.add(out.indexOf("settings") + 1, "power");   // the power menu, last, as on any system
        return out;
    }

    private List<View> skDock() {
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        row.setClipChildren(false);
        List<Features.F> keys = new ArrayList<>();
        List<String> want = dockKeys();
        if (!want.isEmpty()) {   // the theme's keys in its order; "|" starts a new group
            List<Features.F> all = features();
            for (String id : want) {
                if (id.equals("|")) { if (!keys.isEmpty() && keys.get(keys.size() - 1) != null) keys.add(null); continue; }
                keys.addAll(Features.resolve(all, java.util.Collections.singletonList(id)));
            }
            if (!keys.isEmpty() && keys.get(keys.size() - 1) == null) keys.remove(keys.size() - 1);
        } else for (Features.F f : features()) {
            if (!f.available.getAsBoolean()) continue;
            if (f.id.equals("cast") || f.id.equals("music")) continue;   // Chromecast is a toggle; music has its own card
            if (f.id.equals("apps")) continue;   // the apps row already ends with "All apps"
            keys.add(f);
        }
        ThemePack.Studio studio = Ui.pack.studio;
        if (studio != null) {
            if (studio.side()) row.setOrientation(LinearLayout.VERTICAL);
            keys.removeIf(f -> f==null);
            // Over nine keys: the least used go first (each is still in the control centre), then from the middle;
            // Settings and Power stay last
            for (String spare : new String[]{"clean", "dim", "wall", "alarm"})
                if (keys.size() > 9) keys.removeIf(f -> f.id.equals(spare));
            while (keys.size() > 9) keys.remove(keys.size() - 3);
        }
        for (Features.F f : keys) {
            if (f == null) {   // a thin divider between groups
                View d = skLine(0x33FFFFFF);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Math.max(1, Ui.px(1)), Ui.px(40));
                dl.leftMargin = dl.rightMargin = Ui.px(14);
                dl.topMargin = Ui.px(8);
                row.addView(d, dl);
                continue;
            }
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setClipChildren(false);
            View r;
            if (studio != null || (Ui.pack != null && Ui.pack.icons != null && Ui.pack.icons.dock.containsKey(f.id))) {
                android.widget.FrameLayout ringBox = new android.widget.FrameLayout(this);
                ringBox.setFocusable(true);
                ringBox.setClickable(true);
                boolean plain = studio!=null && "plain".equals(studio.shape);
                ringBox.setBackground(new Heykel.KeyPlate(plain ? 0 : studio != null ? 0xa616181e : 0x18FFFFFF,
                        plain ? 0 : 0x33FFFFFF, studio != null && "square".equals(studio.shape)));
                float ik = studio != null ? studio.dockScale / 100f : 1f;
                ringBox.addView(PackIcons.dockIcon(this, Ui.pack, f.id, f.icon, Ui.INK), new FrameLayout.LayoutParams(Ui.px(28 * ik), Ui.px(28 * ik), Gravity.CENTER));
                r = ringBox;
            } else {
                r = new Heykel.Round(this, f.icon, 24);
            }
            r.setContentDescription(f.label());
            r.setOnClickListener(v -> { keyPress(v); f.open.run(); });
            float k = studio != null ? studio.dockScale / 100f : 1f;
            cell.addView(r, new LinearLayout.LayoutParams(Ui.px(56 * k), Ui.px(56 * k)));
            TextView l = skText(18 * Math.max(.7f, k), 0xFFE5E5E5, Ui.sans600);
            if (studio != null && !studio.dockLabels) l.setVisibility(View.GONE);
            l.setText(f.label());
            l.setSingleLine(true);
            int sideAir = studio != null && studio.side() ? Ui.px(8) : 0;   // a flush side rail: the widest label clear of the screen edge
            l.setPadding(sideAir, Ui.px(8), sideAir, 0);
            l.setGravity(Gravity.CENTER_HORIZONTAL);
            if (studio == null) { l.setEllipsize(null); Ui.shrinkToFit(l); }   // the fixed 118 px cell: a long word is drawn smaller under large text
            cell.addView(l, new LinearLayout.LayoutParams(studio == null ? -1 : -2, -2));   // its own width: a side rail is as wide as its widest label
            r.setOnFocusChangeListener((v, has) -> {
                v.invalidate();
                l.setTextColor(has ? Ui.INK : 0xFFE5E5E5);
                if (v.getBackground() instanceof Heykel.KeyPlate) ((Heykel.KeyPlate) v.getBackground()).light(has);
            });
            LinearLayout.LayoutParams cl = studio == null ? new LinearLayout.LayoutParams(Ui.px(118), -2)
                    : studio.side() ? new LinearLayout.LayoutParams(-2, Ui.px(studio.dockGap)) : new LinearLayout.LayoutParams(Ui.px(studio.dockGap), -2);
            row.addView(cell, cl);
            skStop(bar, r);
        }
        skDockRow = row;
        // above the photo credit line (bottom 18), so the two never overlap
        if (studio != null) main.addView(row, studioDock(studio, row));
        else main.addView(row, at(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, 50));
        return bar;
    }

    private LinearLayout skDockRow;

    /** The Studio dock: flush to its edge at margin 0, placed at the start, centre or end of that edge, then shifted. */
    private FrameLayout.LayoutParams studioDock(ThemePack.Studio s, LinearLayout row) {
        boolean side = s.side();
        int along = "start".equals(s.dockAlong) ? (side ? Gravity.TOP : Gravity.START)
                : "end".equals(s.dockAlong) ? (side ? Gravity.BOTTOM : Gravity.END)
                : (side ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
        int across = "left".equals(s.edge) ? Gravity.START : "right".equals(s.edge) ? Gravity.END
                : "top".equals(s.edge) ? Gravity.TOP : Gravity.BOTTOM;
        float m = s.dockMargin, l = 0, t = 0, r = 0, b = 0;
        switch (s.edge) { case "left": l = m; break; case "right": r = m; break; case "top": t = m; break; default: b = m; }
        // Shift moves right (horizontal edges) or down (side edges), whatever the anchor.
        if (side) { if ("end".equals(s.dockAlong)) b -= s.dockShift; else t += s.dockShift; }
        else { if ("end".equals(s.dockAlong)) r -= s.dockShift; else l += s.dockShift; }
        if (side) row.setGravity(Gravity.CENTER_HORIZONTAL);
        return at(along | across, l, t, r, b);
    }

    private void presentPanel(View panel, FrameLayout.LayoutParams lp, ViewGroup staggerParent) {
        root.addView(panel, lp);
        main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        PanelTransitions.enter(panel, Ui.pack, effectsHost != null ? effectsHost.currentMode() : MotionBudget.Mode.FULL, staggerParent);
        if (ksScene != null) Kaset.unfold(panel);
    }

    /** Pano: six tiles (clock, weather, shortcuts / music, system, today) and the apps below. */
    private void skPano() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skNav(skRow());
        List<View> top = skRow(), low = skRow();
        // tile 1: the clock (a dial, or digits)
        ThemePack.Slot cs = Ui.pack.slot("clock");
        Heykel.Panel ct = skTile("clock");
        boolean dial = "dial".equals(cs.style);
        TextView clk = makeClock(dial ? 46 : 104, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        if (dial) {
            ct.addView(new PackDial(), box(236, 236, TL, 27, 27, 0, 0));
            TextView dt = makeDate(24, .01f);
            dt.setTypeface(Ui.sans600);
            dt.setSingleLine(false);
            dt.setMaxLines(2);
            ct.addView(dt, box(240, -2, TL, 296, 60, 0, 0));
            ct.addView(clk, box(-2, -2, TL, 286, 168, 0, 0));
        } else {
            ct.addView(clk, box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 40, 0, 0));
            TextView dt = makeDate(22, .01f);
            dt.setTextColor(Ui.INK_DIM | 0xFF000000);
            ct.addView(dt, box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 196, 0, 0));
        }
        // tile 2: weather, tile 3: shortcuts
        skWeather();
        List<View> cuts = skShortcuts();
        // tile 4: music
        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {   // the compact player on a tile
            skTile("music");
            int[] mz = Skeletons.zone("pano", Skeletons.zoneOf(Ui.pack, "music"));
            addMusic(MusicCard.HEYKEL, box(440, 176, Gravity.TOP | Gravity.START, mz[0] + (mz[2] - 440) / 2f + 20, mz[1] + (mz[3] - 176) / 2f, 0, 0));
        }
        // tile 5: the box's health
        if (Ui.pack.slot("system").show) {
            Heykel.Panel st = skTile("system");
            Gauge g1 = new Gauge("RAM", Ui.ACCENT), g2 = new Gauge(L.t("DİSK", "DISK"), Ui.INK);
            ramMeter.gauge = g1;
            diskMeter.gauge = g2;
            st.addView(g1, box(214, 214, TL, 50, 18, 0, 0));
            st.addView(g2, box(214, 214, TL, 296, 18, 0, 0));
            st.setFocusable(true);
            st.setOnClickListener(v -> openMaintPanel());
            skFocusRing(st);
            low.add(st);
            skStops.add(st);
        }
        // tile 6: today (sleep timer, alarm)
        if (Ui.pack.slot("today").show) {
            Heykel.Panel tt = skTile("today");
            TextView h = skText(18, Ui.INK, Ui.sans500);
            h.setText(L.t("Bugün", "Today"));
            tt.addView(h, box(-2, -2, TL, 30, 26, 0, 0));
            String[][] rows = {{String.valueOf(Heykel.MOON), sleepLine()}, {String.valueOf(Heykel.ALARM), alarmText()}};
            for (int i = 0; i < rows.length; i++) {
                tt.addView(new Heykel.Icon(this, Integer.parseInt(rows[i][0]), Ui.INK), box(30, 30, TL, 30, 80 + i * 66, 0, 0));
                TextView v = Ui.text(this, Ui.sans300, 19, Ui.INK);
                v.setText(rows[i][1]);
                v.setMaxLines(2);
                v.setEllipsize(TextUtils.TruncateAt.END);
                tt.addView(v, box(460, -2, TL, 76, 78 + i * 66, 0, 0));
            }
            tt.setFocusable(true);
            tt.setOnClickListener(v -> openTodayPanel());
            skFocusRing(tt);
            low.add(tt);
            skStops.add(tt);
        }
        List<View> apps = skApps();
        List<View> bar = skDock();
        updateMeters();
        main.post(() -> {
            top.addAll(cuts);
            if (music != null) { List<View> k = music.keys(); for (View v : k) skStops.add(v); low.addAll(0, k); }
            skRows.add(apps);
            skRows.add(bar);
            Skeletons.link(skRows);
            View cf = getCurrentFocus();
            if ((cf == null || !apps.contains(cf) && skRows.get(0).contains(cf)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /**
     * Kokpit: a car's instrument panel. RAM dial, the rolling clock with Wi‑Fi bars and data flow, disk dial;
     * the weather beside it; one row of apps; the theme's few keys. Nothing else, on purpose.
     */
    private void skKokpit() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        List<View> top = skRow();
        kokDay = skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans500);
        kokDay.setText(dateText);
        main.addView(kokDay, at(TL, 92, 64, 0, 0));
        // the instrument panel
        int[] dz = Skeletons.zone("kokpit", "dash");
        Heykel.Panel dash = new Heykel.Panel(this, Math.round(Ui.RADIUS));
        main.addView(dash, box(dz[2], dz[3], TL, dz[0], dz[1], 0, 0));
        Gauge g1 = new Gauge("RAM", Ui.ACCENT), g2 = new Gauge(L.t("DİSK", "DISK"), Ui.INK);
        ramMeter.gauge = g1;
        diskMeter.gauge = g2;
        dash.addView(g1, box(320, 320, Gravity.CENTER_VERTICAL | Gravity.START, 40, 0, 0, 0));
        dash.addView(g2, box(320, 320, Gravity.CENTER_VERTICAL | Gravity.END, 0, 0, 40, 0));
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView hidden = makeClock(132, Ui.clockBold);   // the text clock keeps time; the rolling one is shown
        kokClock = new RollClock(hidden.getTextSize());
        kokClock.set(clockText);
        mid.addView(kokClock, new LinearLayout.LayoutParams(-2, -2));
        Bars bars = new Bars();
        netMeter.bars = bars;
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.px(300), Ui.px(40));
        bl.topMargin = Ui.px(30);
        mid.addView(bars, bl);
        TextView wl = skCaps("WI‑FI", Ui.INK_DIM | 0xFF000000);
        netMeter.ext = wl;
        LinearLayout.LayoutParams wll = new LinearLayout.LayoutParams(-2, -2);
        wll.topMargin = Ui.px(12);
        mid.addView(wl, wll);
        kokFlow = skText(19, Ui.INK, Ui.sans500);
        kokFlow.setText(L.t("Veri akışı ölçülüyor", "Measuring data flow"));
        flowRx = -1;
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
        fl.topMargin = Ui.px(18);
        mid.addView(kokFlow, fl);
        dash.addView(mid, box(440, -2, Gravity.CENTER, 0, 0, 0, 0));
        // the weather, the apps, the keys
        skWeather();
        List<View> apps = skApps();
        List<View> bar = skDock();
        updateMeters();
        main.post(() -> {
            skRows.add(apps);
            skRows.add(bar);
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();   // start on the first app, not ☰
        });
    }

    private TextView skCaps(String t, int color) {
        TextView l = skText(14, color, Ui.sans600);
        l.setText(t);
        l.setLetterSpacing(.28f);
        return l;
    }

    // Kokpit data flow: bytes per second since the last meter tick
    private TextView kokFlow;
    private long flowRx = -1, flowTx, flowAt;

    private void updateFlow() {
        if (kokFlow == null) return;
        long rx = android.net.TrafficStats.getTotalRxBytes(), tx = android.net.TrafficStats.getTotalTxBytes();
        long now = android.os.SystemClock.elapsedRealtime();
        if (rx == android.net.TrafficStats.UNSUPPORTED) { kokFlow.setText(""); return; }
        if (flowRx >= 0 && now > flowAt) {
            float s = (now - flowAt) / 1000f;
            kokFlow.setText(L.t("İndirme ", "Down ") + rate((rx - flowRx) / s) + "     " + L.t("Yükleme ", "Up ") + rate((tx - flowTx) / s));
        }
        flowRx = rx; flowTx = tx; flowAt = now;
    }

    private static String rate(float bytesPerSec) {
        if (bytesPerSec < 0) bytesPerSec = 0;
        if (bytesPerSec < 1_000_000f) return Math.round(bytesPerSec / 1000f) + " KB/s";
        return String.format(L.locale(), "%.1f MB/s", bytesPerSec / 1_000_000f);
    }

    /** A tile-sized card in the slot's zone. */
    private Heykel.Panel skTile(String slot) {
        int[] z = Skeletons.zone(Ui.pack.skeleton, Skeletons.zoneOf(Ui.pack, slot));
        Heykel.Panel p = new Heykel.Panel(this, Math.round(Ui.RADIUS));
        main.addView(p, zoneBox(slot, z == null ? 560 : z[2], z == null ? 250 : z[3]));
        return p;
    }

    /** Focus look for a whole tile: the theme's focus colour as a thin ring, a slight lift. */
    private void skFocusRing(Heykel.Panel p) {
        p.setForeground(new android.graphics.drawable.Drawable() {
            final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas c) {
                if (!p.isFocused()) return;
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(Ui.px(2.4f));
                ring.setColor(Ui.FOCUS);
                android.graphics.RectF r = new android.graphics.RectF(getBounds());
                r.inset(Ui.px(1.5f), Ui.px(1.5f));
                c.drawRoundRect(r, Ui.px(Ui.RADIUS), Ui.px(Ui.RADIUS), ring);
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
        p.setOnFocusChangeListener((v, has) -> { v.animate().scaleX(has ? 1.03f : 1f).scaleY(has ? 1.03f : 1f).setDuration(160).start(); v.invalidate(); });
    }

    private String sleepLine() {
        int m = SleepReceiver.remaining(this);
        if (m < 0) return L.t("Uyku zamanlayıcısı kapalı", "Sleep timer off");
        return L.t("Ekran ", "Screen off in ") + (m >= 60 ? (m / 60) + L.t(" sa ", " h ") + (m % 60) + L.t(" dk", " min") : m + L.t(" dk", " min")) + L.t(" sonra kapanacak", "");
    }

    /** Analogue clock in the theme's colours: ticks, hour and minute hands, an accent second hand. */
    private final class PackDial extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        PackDial() { super(MainActivity.this); }
        @Override protected void onDraw(Canvas c) {
            float R = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Ui.px(1.4f));
            p.setColor((Ui.INK & 0x00FFFFFF) | 0x33000000);
            c.drawCircle(cx, cy, R - Ui.px(2), p);
            for (int i = 0; i < 60; i++) {
                boolean big = i % 5 == 0;
                double a = Math.toRadians(i * 6);
                float r1 = R - Ui.px(10), r2 = R - Ui.px(big ? 28 : 18);
                p.setStrokeWidth(Ui.px(big ? 4 : 1.5f));
                p.setColor(big ? Ui.INK : (Ui.INK & 0x00FFFFFF) | 0x66000000);
                c.drawLine(cx + (float) Math.sin(a) * r1, cy - (float) Math.cos(a) * r1, cx + (float) Math.sin(a) * r2, cy - (float) Math.cos(a) * r2, p);
            }
            Calendar k = Calendar.getInstance();
            float h = k.get(Calendar.HOUR) + k.get(Calendar.MINUTE) / 60f, m = k.get(Calendar.MINUTE) + k.get(Calendar.SECOND) / 60f, s = k.get(Calendar.SECOND);
            hand(c, cx, cy, h * 30, R * .52f, 0, Ui.px(9), Ui.INK);
            hand(c, cx, cy, m * 6, R * .78f, 0, Ui.px(6), Ui.INK);
            hand(c, cx, cy, s * 6, R * .84f, R * .16f, Ui.px(2.4f), Ui.ACCENT);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.ACCENT);
            c.drawCircle(cx, cy, Ui.px(7), p);
            postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000);
        }
        private void hand(Canvas c, float cx, float cy, float deg, float len, float tail, float w, int col) {
            double a = Math.toRadians(deg);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w);
            p.setColor(col);
            c.drawLine(cx - (float) Math.sin(a) * tail, cy + (float) Math.cos(a) * tail, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
        }
    }

    /** Sakin: the home name at the top, a big clock with the date and weather, music, one quiet row of apps. */
    private void skSakin() {
        String sc = Ui.pack.slot("scene").style;
        if ("editorial".equals(sc)) { skSakinEditorial(); return; }
        if ("hud".equals(sc)) { skSakinHud(); return; }
        if ("aurora".equals(sc)) { skSakinAurora(); return; }
        if ("pillar".equals(sc)) { skSakinPillar(); return; }
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        List<View> nav = skRow();
        ThemePack.Slot bs = Ui.pack.slot("brand");
        String name = homeName();
        if (bs.show && !name.isEmpty()) {
            TextView b = skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans600);
            b.setText(name.toUpperCase(L.locale()));
            b.setLetterSpacing(.42f);
            main.addView(b, at(Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 66, 0, 0));
        }
        // the clock, the date and one line of weather, centred
        int[] cz = Skeletons.zone("sakin", "center");
        ThemePack.Slot cs = Ui.pack.slot("clock");
        float size = "s".equals(cs.size) ? 120 : "m".equals(cs.size) ? 160 : 200;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        if (cs.show) {
            TextView clk = makeClock(size, Ui.clockBold);
            clk.setTextColor(Ui.INK);
            clk.setIncludeFontPadding(false);
            col.addView(clk, new LinearLayout.LayoutParams(-2, -2));
            TextView dt = makeDate(size * .13f, .06f);
            dt.setTypeface(Ui.sans300);
            dt.setTextColor(Ui.INK_DIM | 0xFF000000);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
            dlp.topMargin = Ui.px(4);
            col.addView(dt, dlp);
        }
        if (Ui.pack.slot("weather").show) {
            LinearLayout wl = new LinearLayout(this);
            wl.setGravity(Gravity.CENTER_VERTICAL);
            hkWx = new Heykel.Icon(this, Heykel.MOONCLOUD, Ui.INK);
            wl.addView(hkWx, new LinearLayout.LayoutParams(Ui.px(34), Ui.px(30)));
            hkTemp = skText(24, Ui.INK, Ui.sans500);
            hkTemp.setText("--°C");
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.leftMargin = Ui.px(12);
            wl.addView(hkTemp, tl);
            hkDesc = skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans300);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
            dl.leftMargin = Ui.px(16);
            wl.addView(hkDesc, dl);
            hkCity = skText(22, Ui.INK_DIM | 0xFF000000, Ui.sans300);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.leftMargin = Ui.px(16);
            wl.addView(hkCity, cl);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
            wlp.topMargin = Ui.px(18);
            col.addView(wl, wlp);
            if (!weatherText.isEmpty()) skWeatherFill();
        }
        main.addView(col, box(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, cz[1] - 122, 0, 0));
        List<View> mid = skRow();
        if (Ui.pack.slot("music").show) addMusic(MusicCard.SLIM, box(840, 162, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 540, 0, 0));
        List<View> apps = skApps();
        skRows.add(apps);
        skRows.add(skDock());
        main.post(() -> {
            if (music != null) for (View k : music.keys()) { mid.add(k); skStops.add(k); }
            Skeletons.link(skRows);
            // after a theme switch the old focused view is gone: start on the first app so the focus is never invisible
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Common header helper for bespoke Sakin art scenes (brand + menu). */
    private void skSceneHeader(int brandGravity, int brandLeftMargin, int brandTopMargin) {
        List<View> nav = skRow();
        ThemePack.Slot bs = Ui.pack.slot("brand");
        String name = homeName();
        if (bs.show && !name.isEmpty()) {
            TextView b = skText(20, Ui.INK_DIM | 0xFF000000, Ui.sans600);
            b.setText(name.toUpperCase(L.locale()));
            b.setLetterSpacing(.42f);
            main.addView(b, at(brandGravity, brandLeftMargin, brandTopMargin, 0, 0));
        }
    }

    /** Compact single-line weather widget for bespoke scenes. */
    private LinearLayout skCompactWeather() {
        LinearLayout wl = new LinearLayout(this);
        wl.setGravity(Gravity.CENTER_VERTICAL);
        hkWx = new Heykel.Icon(this, Heykel.MOONCLOUD, Ui.INK);
        wl.addView(hkWx, new LinearLayout.LayoutParams(Ui.px(32), Ui.px(28)));
        hkTemp = skText(24, Ui.INK, Ui.sans500);
        hkTemp.setText("--°C");
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.leftMargin = Ui.px(10);
        wl.addView(hkTemp, tl);
        hkDesc = skText(20, Ui.INK_DIM | 0xFF000000, Ui.sans300);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.leftMargin = Ui.px(14);
        wl.addView(hkDesc, dl);
        hkCity = skText(20, Ui.INK_DIM | 0xFF000000, Ui.sans300);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = Ui.px(14);
        wl.addView(hkCity, cl);
        if (!weatherText.isEmpty()) skWeatherFill();
        return wl;
    }

    /**
     * Renders custom borderless app controls ("medallion", "prism", or "row") so each
     * signature theme has distinct icon geometry instead of generic 232x128 boxes.
     */
    private List<View> skBespokeApps(String style, int max, int x, int y, int gravity) {
        List<View> out = new ArrayList<>();
        boolean vertical = "row".equals(style);
        actionRow = new LinearLayout(this);
        actionRow.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        actionRow.setClipChildren(false);
        actionRow.setClipToPadding(false);
        List<String[]> list = skAppList(max > 0 ? max : 5);
        list.add(new String[]{null, L.t("Tüm Uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            View item = buildBespokeAppItem(style, pkg, label);
            item.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(item, pkg, label);
            item.setTag(R.id.sedir_pkg, pkg);
            LinearLayout.LayoutParams lp = vertical
                    ? new LinearLayout.LayoutParams(Ui.px(428), Ui.px(64))
                    : new LinearLayout.LayoutParams(-2, -2);
            if (j > 0) {
                if (vertical) lp.topMargin = Ui.px(12);
                else lp.leftMargin = Ui.px("prism".equals(style) ? 26 : 34);
            }
            actionRow.addView(item, lp);
            out.add(item);
            skStops.add(item);
        }
        main.addView(actionRow, box(-2, -2, gravity, x, y, 0, 0));
        return out;
    }

    private View buildBespokeAppItem(String style, String pkg, String label) {
        if ("row".equals(style)) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setFocusable(true);
            row.setFocusableInTouchMode(true);
            row.setPadding(Ui.px(18), Ui.px(8), Ui.px(18), Ui.px(8));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(Ui.px(14));
            bg.setColor(0x38000000);
            bg.setStroke(Ui.px(1), 0x26FFFFFF);
            row.setBackground(bg);
            View ic;
            if (pkg == null) ic = PackIcons.dockIcon(this, Ui.pack, "apps", Heykel.GRID, Ui.INK);
            else {
                android.widget.ImageView iv = new android.widget.ImageView(this);
                PackIcons.bindAppIcon(iv, this, Ui.pack, pkg);
                ic = iv;
            }
            row.addView(ic, new LinearLayout.LayoutParams(Ui.px(36), Ui.px(36)));
            TextView tv = skText(19, Ui.INK, Ui.sans500);
            tv.setSingleLine(true);
            tv.setText(label);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.leftMargin = Ui.px(18);
            row.addView(tv, tlp);
            row.setOnFocusChangeListener((v, has) -> {
                bg.setColor(has ? 0x661C120E : 0x38000000);
                bg.setStroke(Ui.px(has ? 2 : 1), has ? Ui.FOCUS : 0x26FFFFFF);
                v.animate().scaleX(has ? 1.03f : 1f).scaleY(has ? 1.03f : 1f).setDuration(160).start();
            });
            return row;
        }
        if ("prism".equals(style)) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setFocusable(true);
            box.setFocusableInTouchMode(true);
            box.setPadding(Ui.px(14), Ui.px(12), Ui.px(14), Ui.px(8));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(Ui.px(10));
            bg.setColor(0x6608051A);
            bg.setStroke(Ui.px(1), 0x383CF2FF);
            box.setBackground(bg);
            View ic;
            if (pkg == null) ic = PackIcons.dockIcon(this, Ui.pack, "apps", Heykel.GRID, Ui.INK);
            else {
                android.widget.ImageView iv = new android.widget.ImageView(this);
                PackIcons.bindAppIcon(iv, this, Ui.pack, pkg);
                ic = iv;
            }
            box.addView(ic, new LinearLayout.LayoutParams(Ui.px(52), Ui.px(52)));
            TextView tv = skText(16, Ui.INK, Ui.sans500);
            tv.setSingleLine(true);
            tv.setText(label);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.topMargin = Ui.px(10);
            box.addView(tv, tlp);
            View bar = new View(this);
            bar.setBackgroundColor(Ui.FOCUS);
            bar.setAlpha(0f);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.px(64), Ui.px(3));
            blp.topMargin = Ui.px(8);
            box.addView(bar, blp);
            box.setOnFocusChangeListener((v, has) -> {
                bg.setColor(has ? 0x99120A2E : 0x6608051A);
                bg.setStroke(Ui.px(has ? 2 : 1), has ? Ui.FOCUS : 0x383CF2FF);
                bar.animate().alpha(has ? 1f : 0f).setDuration(140).start();
                v.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f).setDuration(160).start();
            });
            return box;
        }
        // "medallion": circular floating seal icon with label below
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setFocusable(true);
        col.setFocusableInTouchMode(true);
        col.setClipChildren(false);
        FrameLayout disc = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor((Ui.PANEL & 0x00FFFFFF) | 0x88000000);
        bg.setStroke(Ui.px(1), 0x44FFFFFF);
        disc.setBackground(bg);
        View ic;
        if (pkg == null) ic = PackIcons.dockIcon(this, Ui.pack, "apps", Heykel.GRID, Ui.INK);
        else {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            PackIcons.bindAppIcon(iv, this, Ui.pack, pkg);
            ic = iv;
        }
        disc.addView(ic, new FrameLayout.LayoutParams(Ui.px(50), Ui.px(50), Gravity.CENTER));
        col.addView(disc, new LinearLayout.LayoutParams(Ui.px(96), Ui.px(96)));
        TextView tv = skText(16, Ui.INK, Ui.sans500);
        tv.setSingleLine(true);
        tv.setText(label);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.topMargin = Ui.px(10);
        col.addView(tv, tlp);
        col.setOnFocusChangeListener((v, has) -> {
            bg.setStroke(Ui.px(has ? 3 : 1), has ? Ui.FOCUS : 0x44FFFFFF);
            v.animate().scaleX(has ? 1.09f : 1f).scaleY(has ? 1.09f : 1f).setDuration(160).start();
        });
        return col;
    }

    /** Hat ve Varak: asymmetric editorial gallery (left-third serif clock, vertical gold hairline, right medallions). */
    private void skSakinEditorial() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(TL, 140, 58);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView clk = makeClock(186, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        left.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = makeDate(24, .08f);
        dt.setTypeface(Ui.sans300);
        dt.setTextColor(Ui.INK_DIM | 0xFF000000);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(8);
        left.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(26);
        left.addView(wx, wlp);
        main.addView(left, box(-2, -2, TL, 140, 260, 0, 0));
        // Vertical gold architectural hairline divider
        main.addView(skLine((Ui.ACCENT & 0x00FFFFFF) | 0x66000000), box(1, 560, TL, 740, 230, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(this, MusicCard.UFUK);
            music = mc;
            main.addView(mc, box(580, -2, TL, 1220, 250, 0, 0));
        }
        List<View> apps = skBespokeApps("medallion", Ui.pack.slot("apps").max, 820, 740, TL);
        skRows.add(apps);
        skRows.add(skDock());
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Gece Otobani: widescreen synthwave HUD (top/bottom neon rails, corner tabular clock, open center sun/road, bottom prism badges). */
    private void skSakinHud() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 42);
        int railColor = (Ui.ACCENT & 0x00FFFFFF) | 0x4D000000;
        main.addView(skLine(railColor), box(1760, 1, TL, 80, 96, 0, 0));
        main.addView(skLine(railColor), box(1760, 1, TL, 80, 898, 0, 0));
        LinearLayout corner = new LinearLayout(this);
        corner.setOrientation(LinearLayout.VERTICAL);
        TextView clk = makeClock(112, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        corner.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = makeDate(19, .14f);
        dt.setTypeface(Ui.sans500);
        dt.setTextColor(Ui.ACCENT);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(4);
        corner.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(10);
        corner.addView(wx, wlp);
        main.addView(corner, box(-2, -2, TL, 96, 120, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(this, MusicCard.UFUK);
            music = mc;
            main.addView(mc, box(580, -2, TL, 1244, 132, 0, 0));
        }
        List<View> apps = skBespokeApps("prism", Ui.pack.slot("apps").max, 0, 722, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        skRows.add(apps);
        skRows.add(skDock());
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Kuzey Isiklari: Apple TV ambient layout (bottom-left bare clock, bottom-right music, top-center floating medallions, 75% open aurora sky). */
    private void skSakinAurora() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(TL, 96, 52);
        List<View> apps = skBespokeApps("medallion", Ui.pack.slot("apps").max, 0, 88, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        skRows.add(apps);
        skRows.add(skDock());
        LinearLayout bl = new LinearLayout(this);
        bl.setOrientation(LinearLayout.VERTICAL);
        TextView clk = makeClock(148, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        bl.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = makeDate(22, .10f);
        dt.setTypeface(Ui.sans300);
        dt.setTextColor(Ui.INK_DIM | 0xFF000000);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(4);
        bl.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(14);
        bl.addView(wx, wlp);
        main.addView(bl, box(-2, -2, TL, 96, 605, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(this, MusicCard.UFUK);
            music = mc;
            main.addView(mc, box(560, -2, TL, 1264, 770, 0, 0));
        }
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Kapadokya Sabahi: right-side frosted limestone glass pillar (clock + music + vertical app list) + 70% open left balloon valley. */
    private void skSakinPillar() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        skSceneHeader(TL, 96, 54);
        // Right architectural frosted stone pillar
        FrameLayout pillar = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable pbg = new android.graphics.drawable.GradientDrawable();
        pbg.setCornerRadius(Ui.px(22));
        pbg.setColor((Ui.PANEL & 0x00FFFFFF) | 0xB8000000);
        pbg.setStroke(Ui.px(1), (Ui.ACCENT & 0x00FFFFFF) | 0x44000000);
        pillar.setBackground(pbg);
        main.addView(pillar, box(488, 932, TL, 1348, 74, 0, 0));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        TextView clk = makeClock(116, Ui.clockBold);
        clk.setTextColor(Ui.INK);
        clk.setIncludeFontPadding(false);
        head.addView(clk, new LinearLayout.LayoutParams(-2, -2));
        TextView dt = makeDate(19, .08f);
        dt.setTypeface(Ui.sans300);
        dt.setTextColor(Ui.INK_DIM | 0xFF000000);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.topMargin = Ui.px(4);
        head.addView(dt, dlp);
        LinearLayout wx = skCompactWeather();
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-2, -2);
        wlp.topMargin = Ui.px(14);
        head.addView(wx, wlp);
        main.addView(head, box(-2, -2, TL, 1380, 128, 0, 0));
        if (Ui.pack.slot("music").show) {
            MusicCard mc = new MusicCard(this, MusicCard.UFUK);
            music = mc;
            main.addView(mc, box(428, -2, TL, 1380, 368, 0, 0));
        }
        List<View> apps = skBespokeApps("row", Ui.pack.slot("apps").max, 1378, 429, TL);
        skRows.add(apps);
        skRows.add(skDock());
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    // ================================================================== Pikap (Turntable): record crate, deck, cue pads
    private Pikap.Scene pkScene;
    private Pikap.Weather pkWeather;
    private MusicCard pkMusic;
    private LinearLayout pkApps;
    private final List<Pikap.Sleeve> pkSleeves = new ArrayList<>();
    private Pikap.Sleeve pkLastSleeve;
    private View pkLastPad;
    private int pkFocusIdx;
    private volatile long pkForeAt;

    private void skPikap() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        pkScene = new Pikap.Scene(this);
        pkScene.setLamp(prefs.getInt("pikap_lamp", 0));
        pkScene.setNight(Plak.night(prefs.getString("pikap_night", "auto"), Calendar.getInstance().get(Calendar.HOUR_OF_DAY)));
        pkScene.setActive(resumed);
        main.addView(pkScene, new FrameLayout.LayoutParams(-1, -1));

        List<View> nav = skRow();

        TextView clk = makeClock(150, Pikap.font(this, "spacegrotesk", 300));
        clk.setTextColor(Pikap.BONE);
        main.addView(clk, at(TL, 96, 68, 0, 0));

        TextView dt = makeDate(18, .28f);
        dt.setTypeface(Pikap.font(this, "jetbrainsmono", 400));
        dt.setTextColor(Pikap.MUTED);
        main.addView(dt, at(TL, 96, 228, 0, 0));

        pkWeather = new Pikap.Weather(this);
        main.addView(pkWeather, at(TR, 0, 54, 184, 0));
        pkForeAt = 0;
        if (!weatherText.isEmpty()) pkWeatherFill();

        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            pkMusic = new MusicCard(this, MusicCard.PIKAP);
            pkMusic.onState = () -> {
                if (pkScene != null && pkMusic != null) {
                    pkScene.setTrackState(pkMusic.playing(), pkMusic.trackTitle(), pkMusic.trackArtist(),
                            pkMusic.trackPositionMs(), pkMusic.trackDurationMs());
                }
            };
            pkMusic.onLists = this::openMusicPanel;
            main.addView(pkMusic, box(1, 1, TL, 0, 0, 0, 0));
            pkMusic.setAlpha(0f);
            pkMusic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            pkScene.isPlaying = pkMusic::playing;
            pkMusic.onState.run();
        }

        // 5 apps + All apps record sleeves in the walnut crate
        List<View> apps = new ArrayList<>();
        pkApps = new LinearLayout(this);
        pkApps.setClipChildren(false);
        pkApps.setClipToPadding(false);
        List<String[]> list = skAppList(5);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        String[] names = new String[list.size()];
        float[] centers = new float[list.size()];
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            names[j] = label;
            centers[j] = 96 + 113 + j * 190f;
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final Pikap.Sleeve s = new Pikap.Sleeve(this, idx, pkg, label, icon);
            s.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(s, pkg, label);
            s.setTag(R.id.sedir_pkg, pkg);
            s.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    pkLastSleeve = s;
                    pkFocusIdx = idx;
                    pkUpdateSleeves(true, true);
                }
            });
            s.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && pkLastPad != null && pkLastPad.isAttachedToWindow()) {
                    pkLastPad.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Pikap.Sleeve.W), Ui.px(Pikap.Sleeve.H));
            if (j > 0) lp.leftMargin = Ui.px(-36);
            pkApps.addView(s, lp);
            pkSleeves.add(s);
            apps.add(s);
            skStops.add(s);
        }
        pkScene.setCrateApps(names, centers);
        actionRow = pkApps;
        main.addView(pkApps, box(-2, Pikap.Sleeve.H, TL, 96, 408, 0, 0));

        // 9 cue pads: dim, sleep | alarm, today, music | clean, wall, theme, settings
        List<View> bar = pkDock();
        skRows.add(apps);
        skRows.add(bar);
        main.post(() -> {
            Skeletons.link(skRows);
            pkUpdateSleeves(true, false);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    private void pkUpdateSleeves(boolean inCrate, boolean animate) {
        if (pkScene != null) pkScene.setCrateFocus(pkFocusIdx, inCrate);
        for (Pikap.Sleeve s : pkSleeves) s.applyPose(pkFocusIdx, inCrate, animate);
    }

    private List<View> pkDock() {
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = features();
        int group = 0;
        boolean gap = false;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; group++; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            final int gCol = group == 0 ? Pikap.PAD_AMBER : group == 1 ? Pikap.PAD_CORAL : Pikap.PAD_SAND;
            Pikap.CuePad pad = new Pikap.CuePad(this, ft.id, ft.icon, ft.label(), gCol);
            if ("wall".equals(ft.id)) sceneOption = () -> {
                    int next = (Pikap.lampIdx + 1) % Plak.LAMPS.length;
                    prefs.edit().putInt("pikap_lamp", next).apply();
                    pkScene.setLamp(next);
                };
            pad.setOnClickListener(v -> ft.open.run());
            pad.setOnFocusChangeListener(chain(pad.getOnFocusChangeListener(), (v, has) -> {
                if (has) {
                    pkLastPad = v;
                    pkUpdateSleeves(false, true);
                }
            }));
            pad.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && pkLastSleeve != null && pkLastSleeve.isAttachedToWindow()) {
                    pkLastSleeve.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Pikap.CuePad.W), Ui.px(Pikap.CuePad.H));
            if (gap) { lp.leftMargin = Ui.px(28); gap = false; }
            else if (row.getChildCount() > 0) lp.leftMargin = Ui.px(12);
            row.addView(pad, lp);
            skStop(bar, pad);
        }
        dock = row;
        main.addView(row, box(-2, Pikap.CuePad.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 884, 0, 0));
        return bar;
    }

    private void pkWeatherFill() {
        if (pkWeather == null || weatherText.isEmpty()) return;
        pkWeather.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - pkForeAt < 1_800_000L) return;
        pkForeAt = System.currentTimeMillis();
        final Pikap.Weather wv = pkWeather;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { pkForeAt = 0; return; }
            postUi(() -> { if (pkWeather == wv) wv.setDays(f); });
        });
    }

    // ================================================================== Kaset (Mixtape): a boombox, a shelf of tapes, piano keys
    private Kaset.Scene ksScene;
    private MusicCard ksMusic;
    private View ksLastCase, ksLastKey;
    private int ksFocusIdx;
    private volatile long ksForeAt;

    private boolean ksNight() { return Plak.night(prefs.getString("kaset_night", "auto"), Calendar.getInstance().get(Calendar.HOUR_OF_DAY)); }

    /**
     * Kaset: a boombox crowns the screen (radio dial = weather, drum counter = clock, tape door + VU + VFD = music),
     * a shelf of mixtape cases (the selected one turns its front to you), piano-type deck keys. All drawing lives in
     * Kaset.java; this only wires real data, focus and the features.
     */
    private void skKaset() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        main.setClipChildren(false);
        ksScene = new Kaset.Scene(this);
        ksScene.setBody(prefs.getInt("kaset_body", 0));
        main.addView(ksScene, new FrameLayout.LayoutParams(-1, -1));
        ksScene.capL = new Kaset.Cap(this);
        ksScene.capR = new Kaset.Cap(this);
        main.addView(ksScene.capL, box(Kaset.Cap.W, Kaset.Cap.W, TL, 290 - Kaset.Cap.W / 2, 262 - Kaset.Cap.W / 2, 0, 0));
        main.addView(ksScene.capR, box(Kaset.Cap.W, Kaset.Cap.W, TL, 1630 - Kaset.Cap.W / 2, 262 - Kaset.Cap.W / 2, 0, 0));
        ksScene.counter = new Kaset.Counter(this);
        main.addView(ksScene.counter, box(Kaset.Counter.W, Kaset.Counter.H, TL, 500, 172, 0, 0));
        ksScene.door = new Kaset.Door(this);
        main.addView(ksScene.door, box(Kaset.Door.W, Kaset.Door.H, TL, 904, 172, 0, 0));
        ksScene.vu = new Kaset.Vu(this);
        main.addView(ksScene.vu, box(Kaset.Vu.W, Kaset.Vu.H, TL, 1224, 172, 0, 0));
        ksScene.vfd = new Kaset.Vfd(this);
        main.addView(ksScene.vfd, box(Kaset.Vfd.W, Kaset.Vfd.H, TL, 500, 418, 0, 0));

        List<View> nav = skRow();

        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            ksMusic = new MusicCard(this, MusicCard.PIKAP);   // headless tracker: the boombox draws the music
            ksMusic.onState = () -> {
                if (ksScene != null && ksMusic != null) ksScene.setTrack(ksMusic.playing(), ksMusic.trackTitle(), ksMusic.trackArtist(),
                        ksMusic.trackPositionMs(), ksMusic.trackDurationMs());
            };
            ksMusic.onLists = this::openMusicPanel;
            main.addView(ksMusic, box(1, 1, TL, 0, 0, 0, 0));
            ksMusic.setAlpha(0f);
            ksMusic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            ksMusic.onState.run();
        }

        // the shelf: 4 apps + All apps as mixtape cases
        List<View> apps = new ArrayList<>();
        LinearLayout shelfRow = new LinearLayout(this);
        shelfRow.setClipChildren(false);
        shelfRow.setClipToPadding(false);
        List<String[]> list = skAppList(Math.max(1, Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4)));
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        List<String> names = new ArrayList<>();
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            names.add(label);
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final Kaset.Case k = new Kaset.Case(this, idx, pkg, label, icon);
            k.edge = j == 0 ? -1 : j == list.size() - 1 ? 1 : 0;
            k.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(k, pkg, label);
            k.setTag(R.id.sedir_pkg, pkg);
            k.setOnFocusChangeListener((v, has) -> {
                if (!has) return;
                ksLastCase = k;
                ksFocusIdx = idx;
                ksUpdateShelf(true);
            });
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && ksLastKey != null && ksLastKey.isAttachedToWindow()) {
                    ksLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            shelfRow.addView(k, new LinearLayout.LayoutParams(Ui.px(Kaset.Case.W), Ui.px(Kaset.Case.H)));
            ksScene.cases.add(k);
            apps.add(k);
            skStops.add(k);
        }
        actionRow = shelfRow;
        int n = list.size();
        main.addView(shelfRow, box(-2, Kaset.Case.H, TL, 960 - n * Kaset.Case.W / 2f, 480, 0, 0));
        ksScene.tags = new Kaset.Tags(this, names);
        main.addView(ksScene.tags, box(Kaset.Tags.W, Kaset.Tags.H, TL, 104 + (5 - n) * 150, 800, 0, 0));

        List<View> bar = ksDock();
        skRows.add(apps);
        skRows.add(bar);
        ksScene.setNight(ksNight());
        ksScene.setActive(resumed);
        if (!weatherText.isEmpty()) ksWeatherFill();
        main.post(() -> {
            Skeletons.link(skRows);
            ksUpdateShelf(true);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    private void ksUpdateShelf(boolean onShelf) {
        if (ksScene == null) return;
        for (Kaset.Case k : ksScene.cases) k.applyPose(ksFocusIdx, onShelf, true);
        if (ksScene.tags != null) ksScene.tags.setFocus(onShelf ? ksFocusIdx : -1);
    }

    /** Nine piano-type deck keys in three groups: dim, sleep | alarm, today, music | clean, wall, theme, settings. */
    private List<View> ksDock() {
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = features();
        boolean gap = false;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            Kaset.Key key = new Kaset.Key(this, ft.id, ft.label());
            key.setOnClickListener(v -> ft.open.run());
            key.setOnFocusChangeListener(chain(key.getOnFocusChangeListener(), (v, has) -> {
                if (!has) return;
                ksLastKey = v;
                ksUpdateShelf(false);
            }));
            key.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && ksLastCase != null && ksLastCase.isAttachedToWindow()) {
                    ksLastCase.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Kaset.Key.W), Ui.px(Kaset.Key.H));
            if (gap) { lp.leftMargin = Ui.px(52); gap = false; }
            else if (row.getChildCount() > 0) lp.leftMargin = Ui.px(8);
            row.addView(key, lp);
            ksScene.keys.add(key);
            skStop(bar, key);
        }
        for (int i = 0; i < ksScene.keys.size(); i++) ksScene.keys.get(i).edge = i == 0 ? -1 : i == ksScene.keys.size() - 1 ? 1 : 0;
        dock = row;
        main.addView(row, box(-2, Kaset.Key.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 892, 0, 0));
        return bar;
    }

    private void ksWeatherFill() {
        if (ksScene == null || weatherText.isEmpty()) return;
        ksScene.setWeather(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - ksForeAt < 1_800_000L) return;
        ksForeAt = System.currentTimeMillis();
        final Kaset.Scene sc = ksScene;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { ksForeAt = 0; return; }
            postUi(() -> { if (ksScene == sc) sc.setDays(f); });
        });
    }

    // ================================================================== Ufuk (Şafak): a sky over a sea
    private Ufuk.Sky ufSky;
    private Ufuk.DayArc ufArc;
    private TextView ufTemp, ufDesc;
    /** Words written straight on Şafak's sky, with the canvas height they sit at: they turn to ink on a bright day. */
    private final List<Object[]> ufInk = new ArrayList<>();
    /** Blocks of small words on the sky ({view, canvas y}): a soft, edgeless veil behind them where the sky is mid-tone. */
    private final List<Object[]> ufVeil = new ArrayList<>();

    /** The words inside a frame that carries their veil, with room around them for it to fade out. */
    private View ufVeilAround(View words, float y, int padX, int padY, double target) {
        FrameLayout f = new FrameLayout(this);
        f.setPadding(Ui.px(padX), Ui.px(padY), Ui.px(padX), Ui.px(padY));
        f.addView(words, new FrameLayout.LayoutParams(-2, -2));
        ufVeil.add(new Object[]{f, y, target});
        return f;
    }

    private TextView ufInkAdd(TextView t, float y) {
        ufInk.add(new Object[]{t, y, t.getCurrentTextColor(), t.getShadowRadius(), t.getShadowDx(), t.getShadowDy(), t.getShadowColor()});
        return t;
    }

    /** Cream (with its glow) on a dark sky, ink (with a faint light halo) on a bright one; the alpha stays the theme's. */
    private void ufInkApply(int[] cols) {
        for (Object[] o : ufVeil) {
            View v = (View) o[0];
            int sky = Gunes.skyAt(cols, (Float) o[1]);
            boolean ink = Gunes.inkOn(sky);
            // aimed at 6:1 on the drawn sky (haze and clouds make the real one lighter), and the centre carries 1.4×
            // so the words near the edge of the glow still get enough
            float a = Math.min(.75f, Gunes.veil(sky, ink, (Double) o[2]) * 1.4f);
            if (a <= 0) { v.setBackground(null); continue; }
            int c = (Math.round(a * 255) << 24) | ((ink ? Gunes.VEIL_LIGHT : Gunes.VEIL_SHADE) & 0xFFFFFF);
            if (v.getBackground() instanceof Ufuk.Veil && ((Ufuk.Veil) v.getBackground()).color() == c) continue;   // every minute: only when it changes
            v.setBackground(new Ufuk.Veil(c));
        }
        for (Object[] o : ufInk) {
            TextView t = (TextView) o[0];
            int base = (Integer) o[2];
            int sky = Gunes.skyAt(cols, (Float) o[1]);
            if (Gunes.inkOn(sky)) {
                t.setTextColor(Math.max(0xD9, base >>> 24) << 24 | (Gunes.INK & 0xFFFFFF));
                t.setShadowLayer(Ui.px(10), 0, 0, 0x40FFFFFF);
            } else if (Gunes.contrast(Gunes.CREAM, sky) < 7) {   // any daylight blue (clouds and haze lighten it further): full cream and a soft shade
                t.setTextColor(0xFF000000 | (base & 0xFFFFFF));
                t.setShadowLayer(Ui.px(8), 0, Ui.px(1), 0x66101828);
            } else {
                t.setTextColor(base);
                t.setShadowLayer((Float) o[3], (Float) o[4], (Float) o[5], (Integer) o[6]);
            }
        }
    }
    private LinearLayout ufFore;
    private volatile long ufForeAt;
    private MusicCard ufMusic;
    private LinearLayout ufApps;
    private View ufLastBuoy, ufLastKey;
    private String ufPreviewMode;

    private boolean ufuk() { return Ui.pack != null && "ufuk".equals(Ui.pack.skeleton); }

    /**
     * Ufuk: the horizon on the golden ratio (y 667). Above it the sky of the real hour, the brand, the daylight arc,
     * the weather and the music written on the sky without cards, the thin clock resting on the horizon. Below it
     * the sea: apps float as lights, the sun comes over the selected one, and the dock lies on the water.
     */
    private void skUfuk() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        ufLastBuoy = ufLastKey = null;
        if (!"video".equals(Ui.pack.bg.type)) { // built-in Safak is "color"; only a video pack draws media behind the sea
            ufSky = new Ufuk.Sky(this);
            ufSky.setOverApp(!"real".equals(prefs.getString("sun_place", "app")));
            ufSky.setActive(resumed);
            main.addView(ufSky, new FrameLayout.LayoutParams(-1, -1));
        }
        // brand and ☰
        List<View> nav = skRow();
        String name = homeName();
        if (Ui.pack.slot("brand").show && !name.isEmpty()) {
            TextView b = skText(20, 0xBFF7F1E8, Ui.sans300);
            b.setText(name.toUpperCase(L.locale()));
            b.setLetterSpacing(.5f);
            b.setPadding(Ui.px(10), 0, 0, 0);   // the tracking after the last letter, mirrored: the word stays centred
            main.addView(ufVeilAround(ufInkAdd(b, 70), 70, 70, 12, 4.5), at(TC, 0, 58 - 12, 0, 0));
        }
        // the daylight arc
        ufArc = new Ufuk.DayArc(this);
        main.addView(ufArc, box(300, 150, TL, 110, 130, 0, 0));
        // the weather, no card
        LinearLayout wx = new LinearLayout(this);
        wx.setOrientation(LinearLayout.VERTICAL);
        wx.setGravity(Gravity.END);
        ufTemp = skText(64, Ufuk.CREAM, Ui.textWeight(this, 200));
        ufTemp.setText("--°");
        ufInkAdd(ufTemp, 250);   // the weather block decides as one
        wx.addView(ufTemp, new LinearLayout.LayoutParams(-2, -2));
        ufDesc = skText(20, 0xBFF7F1E8, Ui.sans500);
        ufDesc.setLetterSpacing(.2f);
        ufInkAdd(ufDesc, 240);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Ui.px(6);
        wx.addView(ufDesc, dl);
        ufFore = new LinearLayout(this);
        ufFore.setGravity(Gravity.END);
        for (int i = 0; i < 3; i++) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.END);
            TextView d = skText(18, 0xCCF7F1E8, Ui.sans500);
            d.setText("--");
            ufInkAdd(d, 250);
            col.addView(d, new LinearLayout.LayoutParams(-2, -2));   // its own width: "Tomorrow" was cut to the width of "16°"
            TextView v = skText(26, 0xCCF7F1E8, Ui.sans300);
            v.setText("--°");
            ufInkAdd(v, 250);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
            vl.topMargin = Ui.px(4);
            col.addView(v, vl);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) cl.leftMargin = Ui.px(34);
            ufFore.addView(col, cl);
        }
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
        fl.topMargin = Ui.px(18);
        wx.addView(ufFore, fl);
        wx.setPadding(Ui.px(90), Ui.px(30), Ui.px(90), Ui.px(30));   // room for the veil to fade out (60 left the last forecast at its edge)
        ufVeil.add(new Object[]{wx, 250f, 6.0});
        main.addView(wx, at(TR, 0, 150 - 12 - 30, 110 - 90, 0));
        ufForeAt = 0;
        if (!weatherText.isEmpty()) ufWeatherFill();
        // music, two quiet lines under the weather
        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            ufMusic = new MusicCard(this, MusicCard.UFUK);
            main.addView(ufMusic, box(560, -2, TL, 1920 - 110 - 560, 392, 0, 0));
            final MusicCard mc = ufMusic;
            if (ufSky != null) ufSky.playing = mc::playing;
        }
        // the clock rests on the horizon
        TextView clk = makeClock(210, Ui.clockBold);
        clk.setLetterSpacing(.06f);
        clk.setTextColor(Ufuk.CREAM);
        clk.setShadowLayer(Ui.px(40), 0, 0, 0x59FFBE82);
        main.addView(ufInkAdd(clk, 500), at(TC, 0, 372, 0, 0));
        TextView dt = makeDate(22, .38f);
        dt.setTypeface(Ui.sans500);   // 300 was too thin on the bright horizon of a morning sky
        dt.setTextColor(0xD9FFE2C2);
        dt.setShadowLayer(Ui.px(12), 0, Ui.px(1), 0xCC140A1E);
        dt.setPadding(Ui.px(8), 0, 0, 0);
        main.addView(ufVeilAround(ufInkAdd(dt, 625), 625, 80, 14, 6.0), at(TC, 0, 610 - 14, 0, 0));
        // the apps, floating on the sea
        List<View> apps = new ArrayList<>();
        ufApps = new LinearLayout(this);
        ufApps.setClipChildren(false);
        ufApps.setClipToPadding(false);
        int max = Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 5;
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final Ufuk.Buoy b = new Ufuk.Buoy(this, pkg, label, icon);
            b.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(b, pkg, label);
            b.setTag(R.id.sedir_pkg, pkg);
            b.onFocused = () -> { ufLastBuoy = b; ufSunTo(b); };
            b.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && ufLastKey != null && ufLastKey.isAttachedToWindow()) {
                    ufLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Ufuk.Buoy.W), Ui.px(Ufuk.Buoy.H));
            if (j > 0) lp.leftMargin = Ui.px(58);
            ufApps.addView(b, lp);
            apps.add(b);
            skStops.add(b);
        }
        actionRow = ufApps;   // focusFirstCard starts here
        main.addView(ufApps, box(-2, Ufuk.Buoy.H, TC, 0, 738, 0, 0));
        // the dock on the water
        List<View> bar = ufDock();
        skRows.add(apps);
        skRows.add(bar);
        ufUpdateSky(false);
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if (f instanceof Ufuk.Buoy) ufSunTo(f);
            else if (!apps.isEmpty()) ufSunTo(apps.get(0));
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** The sun comes over this app: its centre from the layout (not the animation), on the 1920 canvas. */
    private void ufSunTo(View b) {
        if (ufSky == null || ufApps == null || b.getWidth() == 0) return;
        ufSky.setApp((ufApps.getLeft() + b.getLeft() + b.getWidth() / 2f) / Ui.s);
    }

    /** The dock: thin-line keys with their names, no boxes; a faint light line above, dividers between groups. */
    private List<View> ufDock() {
        List<View> bar = new ArrayList<>();
        main.addView(Ufuk.dockLine(this), box(-1, 1, Gravity.TOP | Gravity.START, 200, 944, 200, 0));
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = features();
        boolean gap = false;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Ufuk.Key.W), Ui.px(Ufuk.Key.H));
            if (gap) {
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, Ui.px(1)), Ui.px(44));
                sl.leftMargin = sl.rightMargin = Ui.px(14);
                sl.topMargin = Ui.px(18);
                row.addView(Ufuk.divider(this), sl);
                gap = false;
            } else if (row.getChildCount() > 0) kl.leftMargin = Ui.px(6);
            Ufuk.Key k = new Ufuk.Key(this, ft.id, ft.icon, ft.label());
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) ufLastKey = v; }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && ufLastBuoy != null && ufLastBuoy.isAttachedToWindow()) {
                    ufLastBuoy.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(k, kl);
            skStop(bar, k);
        }
        dock = row;   // the adb hook "focus dock:N" counts its keys
        main.addView(row, box(-2, Ufuk.Key.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 952, 0, 0));
        return bar;
    }

    // ------------------------------------------------------------------ Lazer (skeleton "lazer")
    private Lazer.Scene lzScene;
    private Lazer.Weather lzWx;
    private View lzLastNode, lzLastKey;
    private long lzForeAt;

    private void skLazer() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        lzScene = new Lazer.Scene(this);
        lzScene.setVariant(prefs.getInt("lazer_variant", 0));
        lzScene.setActive(resumed);
        Calendar cal = Calendar.getInstance();
        String dtLine = (DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + ", " + cal.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[cal.get(Calendar.MONTH)]).toUpperCase(L.locale());
        lzScene.setClock(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), dtLine);
        main.addView(lzScene, new FrameLayout.LayoutParams(-1, -1));

        List<View> nav = skRow();

        lzWx = new Lazer.Weather(this);
        main.addView(lzWx, at(TR, 0, 118, 112, 0));
        if (!weatherText.isEmpty()) lzWeatherFill();

        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            MusicCard mc = new MusicCard(this, MusicCard.LAZER);
            main.addView(mc, box(440, -2, TL, 112, 236, 0, 0));
            lzScene.playing = mc::playing;
        }

        List<View> apps = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int max = Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 5;
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        int n = list.size();
        for (int j = 0; j < n; j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final float cx = Huzme.appX(j, n);
            final Lazer.Node node = new Lazer.Node(this, pkg, label, icon);
            node.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(node, pkg, label);
            node.setTag(R.id.sedir_pkg, pkg);
            node.onFocused = () -> { lzLastNode = node; lzScene.focusApp(cx); };
            node.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && lzLastKey != null && lzLastKey.isAttachedToWindow()) {
                    lzLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Lazer.Node.W), Ui.px(Lazer.Node.H));
            if (j > 0) lp.leftMargin = Ui.px(Huzme.APP_GAP - Lazer.Node.W);
            row.addView(node, lp);
            lzScene.lit.add(node);
            apps.add(node);
            skStops.add(node);
        }
        actionRow = row;
        main.addView(row, box(-2, Lazer.Node.H, TC, 0, 648, 0, 0));

        List<View> bar = new ArrayList<>();
        LinearLayout dockRow = new LinearLayout(this);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = features();
        boolean gap = false;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Lazer.Key.W), Ui.px(Lazer.Key.H));
            if (gap) {
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, Ui.px(1)), Ui.px(44));
                sl.leftMargin = sl.rightMargin = Ui.px(14);
                sl.topMargin = Ui.px(18);
                dockRow.addView(Lazer.divider(this), sl);
                gap = false;
            } else if (dockRow.getChildCount() > 0) kl.leftMargin = Ui.px(6);
            final Lazer.Key k = new Lazer.Key(this, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) sceneOption = () -> {
                    int next = (prefs.getInt("lazer_variant", 0) + 1) % Huzme.VARIANTS.length;
                    prefs.edit().putInt("lazer_variant", next).apply();
                    lzScene.setVariant(next);
                };
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(chain(k.getOnFocusChangeListener(), (v, has) -> {
                if (has) {
                    lzLastKey = v;
                    lzScene.focusKey((dockRow.getLeft() + k.getLeft() + k.getWidth() / 2f) / Ui.s);
                }
            }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && lzLastNode != null && lzLastNode.isAttachedToWindow()) {
                    lzLastNode.requestFocus();
                    return true;
                }
                return false;
            });
            dockRow.addView(k, kl);
            lzScene.lit.add(k);
            skStop(bar, k);
        }
        dock = dockRow;
        main.addView(dockRow, box(-2, Lazer.Key.H, TC, 0, 906, 0, 0));

        skRows.add(apps);
        skRows.add(bar);
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if (!apps.isEmpty()) {
                if (lzScene != null) lzScene.jumpTo(Huzme.appX(0, n));
                if (f == null || !skStops.contains(f)) apps.get(0).requestFocus();
            }
        });
    }

    private void lzWeatherFill() {
        if (lzWx == null || weatherText.isEmpty()) return;
        lzWx.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - lzForeAt < 1_800_000L) return;
        lzForeAt = System.currentTimeMillis();
        final Lazer.Weather wx = lzWx;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { lzForeAt = 0; return; }
            postUi(() -> { if (lzWx == wx) wx.setDays(f); });
        });
    }

    // ================================================================== Modüler: 3U modular synth chassis
    private ModulerScene.Rack modRack;
    private ModulerScene.CableLayer modCable;
    private MusicCard modMusic;
    private ModulerScene.MenuKey modMenu;
    private final List<ModulerScene.AppSlot> modApps = new ArrayList<>();
    private final List<ModulerScene.StepKey> modKeys = new ArrayList<>();
    private View modLastApp, modLastKey;
    private volatile long modForeAt;
    private int modFinish;

    private boolean moduler() { return Ui.pack != null && "moduler".equals(Ui.pack.skeleton); }

    private void skModuler() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        modFinish = prefs.getInt("moduler_finish", ModulerScene.FINISH_ALU);
        modRack = new ModulerScene.Rack(this);
        modRack.setFinish(modFinish);
        modRack.setBrand(homeName());
        modRack.setActive(resumed);
        main.addView(modRack, new FrameLayout.LayoutParams(-1, -1));

        modCable = new ModulerScene.CableLayer(this);
        modCable.setActive(resumed);

        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            modMusic = new MusicCard(this, MusicCard.MODULER);
            modMusic.tint(ModulerScene.ink(modFinish), ModulerScene.inkDim(modFinish));
            main.addView(modMusic, box(430, -2, TL, ModulerScene.SCOPE_X + 26, ModulerScene.ROW1_Y + 234, 0, 0));
            final MusicCard mc = modMusic;
            modRack.playing = mc::playing;
        }

        // Row 1: Control ☰ button
        List<View> nav = skRow();

        // Row 2: 5 app modules (4 apps + All apps)
        List<View> apps = new ArrayList<>();
        int max = Ui.pack.slot("apps").max > 0 ? Math.min(4, Ui.pack.slot("apps").max) : 4;
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        modRack.setAppCount(list.size());
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final ModulerScene.AppSlot slot = new ModulerScene.AppSlot(this, j, pkg, label, icon);
            slot.setFinish(modFinish);
            slot.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(slot, pkg, label);
            slot.setTag(R.id.sedir_pkg, pkg);
            slot.onFocused = () -> {
                modLastApp = slot;
                if (modCable != null) modCable.aim(ModulerScene.MASTER_JACK_X, ModulerScene.MASTER_JACK_Y,
                        slot.jackX(), slot.jackY(), 36, false);
            };
            slot.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN
                        && NAV_MEMORY && modLastKey != null && modLastKey.isAttachedToWindow()) {
                    modLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            main.addView(slot, box(ModulerScene.AppSlot.W, ModulerScene.AppSlot.H, TL,
                    ModulerScene.APP_X0 + j * (ModulerScene.APP_W + ModulerScene.APP_GAP), ModulerScene.ROW2_Y, 0, 0));
            modApps.add(slot);
            apps.add(slot);
            skStops.add(slot);
        }

        // Row 3: 3 command modules (GÖRÜNTÜ / GÜN / SİSTEM)
        List<View> bar = new ArrayList<>();
        List<Features.F> all = features();
        float gx = ModulerScene.POWER_X + ModulerScene.POWER_W + ModulerScene.CMD_GAP;
        float kx = gx + ModulerScene.CMD_PAD;
        for (String id : dockKeys()) {
            if (id.equals("|")) {
                kx += ModulerScene.CMD_PAD * 2 + ModulerScene.CMD_GAP;
                continue;
            }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if ("power".equals(ft.id)) {
                // The rack's own POWER module is the power key: a tenth step key would sit past the right edge
                ModulerScene.PowerSwitch ps = new ModulerScene.PowerSwitch(this, ft.label());
                ps.setOnClickListener(v -> ft.open.run());
                main.addView(ps, box(ModulerScene.PowerSwitch.W, ModulerScene.PowerSwitch.H, TL,
                        ModulerScene.PowerSwitch.X, ModulerScene.PowerSwitch.Y, 0, 0));
                bar.add(0, ps);
                skStops.add(ps);
                continue;
            }
            final float x = kx, y = ModulerScene.ROW3_Y + 32;
            ModulerScene.StepKey k = new ModulerScene.StepKey(this, ft.id, ft.label(), x, y);
            k.setFinish(modFinish);
            if ("wall".equals(ft.id)) sceneOption = () -> modCycleFinish();
            k.setOnClickListener(v -> ft.open.run());
            k.onFocused = () -> {
                modLastKey = k;
                if (modCable != null) modCable.aim(ModulerScene.POWER_JACK_X, ModulerScene.POWER_JACK_Y,
                        k.jackX(), k.jackY(), 32, false);
            };
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN
                        && NAV_MEMORY && modLastApp != null && modLastApp.isAttachedToWindow()) {
                    modLastApp.requestFocus();
                    return true;
                }
                return false;
            });
            main.addView(k, box(ModulerScene.StepKey.W, ModulerScene.StepKey.H, TL, x, y, 0, 0));
            modKeys.add(k);
            skStop(bar, k);
            kx += ModulerScene.StepKey.W;
        }

        // Cable overlay on top of all modules
        main.addView(modCable, new FrameLayout.LayoutParams(-1, -1));
        skRows.add(apps);
        skRows.add(bar);
        modUpdateClock();
        if (!weatherText.isEmpty()) modWeatherFill();

        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if (f instanceof ModulerScene.AppSlot) {
                ModulerScene.AppSlot s = (ModulerScene.AppSlot) f;
                modCable.aim(ModulerScene.MASTER_JACK_X, ModulerScene.MASTER_JACK_Y, s.jackX(), s.jackY(), 36, true);
            } else if (!modApps.isEmpty()) {
                ModulerScene.AppSlot s = modApps.get(0);
                modCable.aim(ModulerScene.MASTER_JACK_X, ModulerScene.MASTER_JACK_Y, s.jackX(), s.jackY(), 36, true);
            }
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    private void modCycleFinish() {
        modFinish = (modFinish + 1) % 3;
        prefs.edit().putInt("moduler_finish", modFinish).apply();
        if (modRack != null) modRack.setFinish(modFinish);
        if (modMenu != null) modMenu.setFinish(modFinish);
        for (ModulerScene.AppSlot s : modApps) s.setFinish(modFinish);
        for (ModulerScene.StepKey k : modKeys) k.setFinish(modFinish);
        if (modMusic != null) modMusic.tint(ModulerScene.ink(modFinish), ModulerScene.inkDim(modFinish));
        Toast.makeText(this, ModulerScene.finishName(modFinish), Toast.LENGTH_SHORT).show();
    }

    private void modUpdateClock() {
        if (modRack == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY), m = c.get(Calendar.MINUTE), s = c.get(Calendar.SECOND);
        modRack.setNight(h >= 19 || h < 7);
        modRack.setTime(h, m, s, dateText, colonDim);
    }

    private void modWeatherFill() {
        if (modRack == null || weatherText.isEmpty()) return;
        modRack.setWeather(wxTemp(), wxDesc().replace("  ", " "), null, null);
        if (System.currentTimeMillis() - modForeAt < 1_800_000L) return;
        modForeAt = System.currentTimeMillis();
        final ModulerScene.Rack rack = modRack;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { modForeAt = 0; return; }
            String[] names = new String[3], temps = new String[3];
            for (int i = 0; i < 3 && i + 1 < f.length; i++) {
                names[i] = f[i + 1][0];
                temps[i] = f[i + 1][1];
            }
            postUi(() -> {
                if (modRack == rack) rack.setWeather(null, null, names, temps);
            });
        });
    }

    private static View.OnFocusChangeListener chain(View.OnFocusChangeListener a, View.OnFocusChangeListener b) {
        return (v, has) -> { if (a != null) a.onFocusChange(v, has); b.onFocusChange(v, has); };
    }

    /** Today's sunrise and sunset {rise, set} in local hours, for where the TV is (or a fallback place). */
    private float[] ufSunHours() {
        double lat = Weather.lat, lon = Weather.lon;
        if (!Double.isNaN(lat)) prefs.edit().putFloat("sun_lat", (float) lat).putFloat("sun_lon", (float) lon).apply();
        else if (prefs.contains("sun_lat")) { lat = prefs.getFloat("sun_lat", 0); lon = prefs.getFloat("sun_lon", 0); }
        Calendar c = Calendar.getInstance();
        double tz = java.util.TimeZone.getDefault().getOffset(c.getTimeInMillis()) / 3_600_000.0;
        if (Double.isNaN(lat)) { double[] p = Gunes.fallbackPlace(tz); lat = p[0]; lon = p[1]; }
        double[] rs = Gunes.riseSet(c.get(Calendar.DAY_OF_YEAR), lat, lon, tz);
        return new float[]{(float) rs[0], (float) rs[1]};
    }

    private static float hourNow() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f + c.get(Calendar.SECOND) / 3600f;
    }

    /** Paints the sky for the chosen mode (live = the real hour) and moves the arc's sun to the real hour. */
    private void ufUpdateSky(boolean glide) {
        if (ufSky == null) return;
        float[] rs = ufSunHours();
        float now = hourNow();
        String mode = ufPreviewMode != null ? ufPreviewMode : prefs.getString("sky_mode", "live");
        float sh = Gunes.skyHour(mode, now, rs[0], rs[1]);
        ufSky.setHour(sh, rs[0], rs[1], glide);
        ufInkApply(Gunes.colours(sh, rs[0], rs[1]));
        if (ufArc != null) ufArc.set(rs[0], rs[1], now);
    }

    /** Weather written on the sky: the temperature, the state and the city, the next three days. */
    private void ufWeatherFill() {
        if (ufTemp == null || weatherText.isEmpty()) return;
        ufTemp.setText(wxTemp());
        ufDesc.setText(wxDesc().replace("  ", " ").toUpperCase(L.locale()));
        if (ufFore == null || System.currentTimeMillis() - ufForeAt < 1_800_000L) return;
        ufForeAt = System.currentTimeMillis();
        ufUpdateSky(true);   // the place may be known now: sunrise and sunset for it
        final LinearLayout fore = ufFore;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { ufForeAt = 0; return; }
            postUi(() -> {
                if (ufFore != fore) return;
                for (int i = 0; i < 3 && i < fore.getChildCount() && i + 1 < f.length; i++) {
                    LinearLayout col = (LinearLayout) fore.getChildAt(i);
                    ((TextView) col.getChildAt(0)).setText(f[i + 1][0]);
                    ((TextView) col.getChildAt(1)).setText(f[i + 1][1]);
                }
            });
        });
    }

    // ================================================================== Depo: concrete wall, steel rail, spotlights, fusebox
    private Depo.Scene dpScene;
    private Depo.Weather dpWeather;
    private MusicCard dpMusic;
    private LinearLayout dpApps;
    private View dpLastApp, dpLastKey;
    private long dpForeAt;

    private boolean depo() { return Ui.pack != null && "depo".equals(Ui.pack.skeleton); }

    private void skDepo() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL, TR = Gravity.TOP | Gravity.END;
        dpLastApp = dpLastKey = null;
        dpScene = new Depo.Scene(this);
        dpScene.setWall(prefs.getInt("depo_wall", Depo.WALL_BETON));
        dpScene.setActive(resumed);
        main.addView(dpScene, new FrameLayout.LayoutParams(-1, -1));

        // Top-left: stencil clock + date
        TextView clk = makeClock(262, Depo.font(this, "bigshoulders", 800));
        clk.setLetterSpacing(-.02f);
        clk.setTextColor(Depo.PAINT);
        clk.setIncludeFontPadding(false);
        main.addView(clk, at(TL, 104, 46, 0, 0));
        TextView dt = makeDate(34, .18f);
        dt.setTypeface(Depo.font(this, "bigshoulders", 700));
        dt.setTextColor(Depo.MUTED);
        main.addView(dt, at(TL, 108, 308, 0, 0));

        // Top-center: music readout under the red caged lamp
        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            dpMusic = new MusicCard(this, MusicCard.DEPO);
            main.addView(dpMusic, box(600, -2, TC, 0, 224, 0, 0));
            final MusicCard mc = dpMusic;
            dpScene.playing = mc::playing;
        }

        // Top-right: ☰ steel button + stencil weather
        List<View> nav = skRow();

        dpWeather = new Depo.Weather(this);
        main.addView(dpWeather, at(TR, 0, 108, 112, 0));
        dpForeAt = 0;
        if (!weatherText.isEmpty()) dpWeatherFill();

        // Stage: max 5 apps (4 + All apps) as cast-metal plates under hanging spotlights
        List<View> apps = new ArrayList<>();
        dpApps = new LinearLayout(this);
        dpApps.setClipChildren(false);
        dpApps.setClipToPadding(false);
        int max = Math.min(5, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final Depo.AppPlate plate = new Depo.AppPlate(this, pkg, label, icon);
            plate.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(plate, pkg, label);
            plate.setTag(R.id.sedir_pkg, pkg);
            // the plate's place now: the Continue card can arrive later at the front and shift the row
            plate.onFocused = () -> { dpLastApp = plate; if (dpScene != null) { dpPlaceSpots(); dpScene.setApp(dpApps.indexOfChild(plate)); } };
            plate.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && dpLastKey != null && dpLastKey.isAttachedToWindow()) {
                    dpLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Depo.AppPlate.W), Ui.px(Depo.AppPlate.H));
            if (j > 0) lp.leftMargin = Ui.px(32);
            dpApps.addView(plate, lp);
            apps.add(plate);
            skStops.add(plate);
        }
        actionRow = dpApps;
        main.addView(dpApps, box(-2, Depo.AppPlate.H, TC, 0, 560, 0, 0));

        // Fusebox dock: 9 breaker keys in 3 groups
        List<View> bar = dpDock();
        skRows.add(apps);
        skRows.add(bar);
        main.post(() -> {
            Skeletons.link(skRows);
            dpPlaceSpots();
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** The spotlights hang over the plates where they are now. */
    private void dpPlaceSpots() {
        if (dpScene == null || dpApps == null || dpApps.getChildCount() == 0) return;
        float[] xs = new float[dpApps.getChildCount()];
        for (int i = 0; i < xs.length; i++) {
            View ch = dpApps.getChildAt(i);
            xs[i] = (dpApps.getLeft() + ch.getLeft() + ch.getWidth() / 2f) / Ui.s;
        }
        dpScene.setAppXs(xs);
    }

    private List<View> dpDock() {
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = features();
        boolean gap = false;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Depo.BreakerKey.W), Ui.px(Depo.BreakerKey.H));
            if (gap) { kl.leftMargin = Ui.px(24); gap = false; }
            else if (row.getChildCount() > 0) kl.leftMargin = Ui.px(8);
            Depo.BreakerKey k = new Depo.BreakerKey(this, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) sceneOption = () -> dpCycleWall();
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(chain(k.getOnFocusChangeListener(), (v, has) -> {
                if (has) {
                    dpLastKey = v;
                    if (dpScene != null) dpScene.setZone(1);
                }
            }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && dpLastApp != null && dpLastApp.isAttachedToWindow()) {
                    dpLastApp.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(k, kl);
            skStop(bar, k);
        }
        dock = row;
        main.addView(row, box(-2, Depo.BreakerKey.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 910, 0, 0));
        return bar;
    }

    private void dpCycleWall() {
        int next = (prefs.getInt("depo_wall", Depo.WALL_BETON) + 1) % 3;
        prefs.edit().putInt("depo_wall", next).apply();
        if (dpScene != null) dpScene.setWall(next);
    }

    private void dpWeatherFill() {
        if (dpWeather == null || weatherText.isEmpty()) return;
        dpWeather.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - dpForeAt < 1_800_000L) return;
        dpForeAt = System.currentTimeMillis();
        final Depo.Weather wx = dpWeather;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { dpForeAt = 0; return; }
            postUi(() -> { if (dpWeather == wx) wx.setDays(f); });
        });
    }

    // ================================================================== Anadolu: poster contours, a five-coloured string, tile medallions, a kilim dock
    private Anadolu.Scene adScene;
    private Anadolu.Teller adTeller;
    private Anadolu.Isik adIsik;
    private Anadolu.Saat adSaat;
    private Anadolu.Hava adHava;
    private Anadolu.Kapak adKapak;
    private MusicCard adMusic;
    private final List<View> adViews = new ArrayList<>();
    private View adLastApp, adLastKey;
    private long adForeAt;
    private int adPreview = -1;

    private boolean anadolu() { return Ui.pack != null && "anadolu".equals(Ui.pack.skeleton); }

    private void skAnadolu() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START;
        adLastApp = adLastKey = null;
        adViews.clear();
        adForeAt = 0;
        Anadolu.Madalyon.clearCache();
        Anadolu.baski = Anadolu.clampBaski(prefs.getInt("anadolu_baski", 0));
        adScene = new Anadolu.Scene(this);
        adScene.setNight(prefs.getBoolean("night_on", false));
        adScene.setBaski(Anadolu.baski, false);
        main.addView(adScene, new FrameLayout.LayoutParams(-1, -1));

        adTeller = new Anadolu.Teller(this);
        adTeller.vibrate = adScene.fullMotion;
        main.addView(adTeller, box(1920, Anadolu.BAND_H, TL, 0, Anadolu.BAND_TOP, 0, 0));
        adScene.ride(adTeller);
        adIsik = new Anadolu.Isik(this);
        adIsik.setAlpha(0f);
        main.addView(adIsik, box(Anadolu.Isik.SIZE, Anadolu.Isik.SIZE, TL, 0, 0, 0, 0));

        adSaat = new Anadolu.Saat(this);
        main.addView(adSaat, box(Anadolu.Saat.W, Anadolu.Saat.H, TL, 58, 6, 0, 0));
        adHava = new Anadolu.Hava(this);
        adHava.narrow = tubeOn();   // the mini screen sits beside it
        main.addView(adHava, box(Anadolu.Hava.W, Anadolu.Hava.H, TL, 1010, 84, 0, 0));
        if (!weatherText.isEmpty()) adWeatherFill();

        adKapak = new Anadolu.Kapak(this);
        main.addView(adKapak, box(Anadolu.Kapak.W, Anadolu.Kapak.W, TL, 1484 - Anadolu.Kapak.PAD, 130 - Anadolu.Kapak.PAD, 0, 0));
        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            adMusic = new MusicCard(this, MusicCard.PIKAP);   // headless session tracker; the sleeve draws it
            adMusic.onState = () -> {
                if (adMusic == null) return;
                boolean pl = adMusic.playing();
                if (adKapak != null) adKapak.setTrack(pl, adMusic.trackTitle(), adMusic.trackArtist(), adMusic.trackPositionMs(), adMusic.trackDurationMs());
                if (adTeller != null) adTeller.setPlaying(pl);
                if (adScene != null) adScene.setPlaying(pl);
            };
            adMusic.onLists = this::openMusicPanel;
            main.addView(adMusic, box(1, 1, TL, 0, 0, 0, 0));
            adMusic.setAlpha(0f);
            adMusic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            adMusic.onState.run();
        }

        List<View> nav = skRow();


        // Medallions strung on the string (at most 4 apps + All apps), names on one baseline
        List<View> apps = new ArrayList<>();
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        int first = (Anadolu.NODE_X.length - list.size()) / 2;
        for (int j = 0; j < list.size(); j++) {
            final int node = first + j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            float top = Anadolu.NODE_Y[node] - Anadolu.Madalyon.CY;
            final Anadolu.Madalyon m = new Anadolu.Madalyon(this, pkg, label, icon, top);
            m.rotate = adScene.fullMotion;
            m.edgeL = j == 0;
            m.edgeR = j == list.size() - 1;
            m.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(m, pkg, label);
            m.setTag(R.id.sedir_pkg, pkg);
            m.onFocused = () -> { adLastApp = m; adGlow(node); };
            m.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && adLastKey != null && adLastKey.isAttachedToWindow()) {
                    adLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            main.addView(m, box(Anadolu.Madalyon.W, Anadolu.NAME_TOP + 44 - top, TL, Anadolu.NODE_X[node] - Anadolu.Madalyon.CX, top, 0, 0));
            adScene.ride(m);
            apps.add(m);
            skStops.add(m);
            adViews.add(m);
        }

        // Kilim dock: 9 keys in 3 groups, ram's-horn dividers between them
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        List<Features.F> all = features();
        boolean gap = false;
        List<Anadolu.Anahtar> keys = new ArrayList<>();
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if (gap) {
                row.addView(new Anadolu.Ayrac(this), new LinearLayout.LayoutParams(Ui.px(Anadolu.Ayrac.W), Ui.px(Anadolu.Ayrac.H)));
                gap = false;
            }
            Anadolu.Anahtar k = new Anadolu.Anahtar(this, ft.id, ft.label());
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) { adLastKey = v; adGlow(-1); } }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && adLastApp != null && adLastApp.isAttachedToWindow()) {
                    adLastApp.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(k, new LinearLayout.LayoutParams(Ui.px(Anadolu.Anahtar.W), Ui.px(Anadolu.Anahtar.H)));
            keys.add(k);
            skStop(bar, k);
            adViews.add(k);
        }
        if (!keys.isEmpty()) { keys.get(0).edgeL = true; keys.get(keys.size() - 1).edgeR = true; }
        dock = row;
        main.addView(row, box(-2, Anadolu.Anahtar.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 888, 0, 0));
        skRows.add(apps);
        skRows.add(bar);
        adUpdateTime();
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** The warm light slides behind the focused medallion (260 ms); it goes out off the string. */
    private void adGlow(int node) {
        if (adIsik == null) return;
        adIsik.animate().cancel();
        if (node < 0) { adIsik.animate().alpha(0f).setDuration(300).start(); return; }
        float tx = Ui.px(Anadolu.NODE_X[node] - Anadolu.Isik.SIZE / 2), ty = Ui.px(Anadolu.NODE_Y[node] - Anadolu.Isik.SIZE / 2);
        if (adIsik.getAlpha() < .05f) { adIsik.setTranslationX(tx); adIsik.setTranslationY(ty); }
        adIsik.animate().translationX(tx).translationY(ty).alpha(1f).setDuration(260).setInterpolator(new android.view.animation.PathInterpolator(.2f, .8f, .2f, 1f)).start();
    }

    /** Shows a print (preview or chosen); every view re-reads the palette. */
    private void adShowBaski(int v) {
        if (adScene == null) return;
        adScene.setBaski(v, true);
        Anadolu.Madalyon.clearCache();
        if (adSaat != null) adSaat.refresh();
        if (adIsik != null) adIsik.invalidate();
        if (adTeller != null) adTeller.invalidate();
        if (adHava != null) adHava.invalidate();
        if (adKapak != null) adKapak.invalidate();
        for (View x : adViews) x.invalidate();
        if (dock instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) dock).getChildCount(); i++) ((ViewGroup) dock).getChildAt(i).invalidate();
    }

    private void adUpdateTime() {
        if (adSaat == null) return;
        Calendar c = Calendar.getInstance();
        String hm = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        adSaat.set(hm, DAYS[c.get(Calendar.DAY_OF_WEEK) - 1], c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)]);
        if (adScene != null) adScene.setNight(prefs.getBoolean("night_on", false));
    }

    private void adWeatherFill() {
        if (adHava == null || weatherText.isEmpty()) return;
        adHava.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - adForeAt < 1_800_000L) return;
        adForeAt = System.currentTimeMillis();
        final Anadolu.Hava wx = adHava;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { adForeAt = 0; return; }
            postUi(() -> { if (adHava == wx) wx.setDays(f); });
        });
    }

    // ================================================================== Disko: a velvet curtain, a mirror ball, a lit glass dance floor, a lacquer step
    private Disko.Scene dkScene;
    private Disko.Clock dkClock;
    private Disko.Weather dkWx;
    private Disko.Music dkMusicView;
    private MusicCard dkMusic;
    private View dkLastApp, dkLastKey;
    private long dkForeAt;

    private boolean disko() { return Ui.pack != null && "disko".equals(Ui.pack.skeleton); }

    private void skDisko() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        dkLastApp = dkLastKey = null;
        dkForeAt = 0;
        dkScene = new Disko.Scene(this, prefs.getInt("disko_variant", 0));
        dkScene.setActive(resumed);
        main.addView(dkScene, new FrameLayout.LayoutParams(-1, -1));

        // chrome clock and date in the middle, weather on the right
        dkClock = new Disko.Clock(this);
        dkScene.addTint(dkClock);
        main.addView(dkClock, box(Disko.Clock.W, Disko.Clock.H, TL, Disko.Clock.X, Disko.Clock.Y, 0, 0));
        dkUpdateTime();
        dkWx = new Disko.Weather(this);
        dkScene.addTint(dkWx);
        main.addView(dkWx, box(Disko.Weather.W, Disko.Weather.H, TL, 1824 - Disko.Weather.W, 92, 0, 0));
        if (!weatherText.isEmpty()) dkWeatherFill();

        // music top left: the mini floor, the track; a headless card follows the media session
        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            dkMusicView = new Disko.Music(this, dkScene);
            dkScene.addTint(dkMusicView);
            main.addView(dkMusicView, box(Disko.Music.W, Disko.Music.H, TL, 96, 100, 0, 0));
            final MusicCard mc = new MusicCard(this, MusicCard.PIKAP);
            dkMusic = mc;
            mc.onLists = this::openMusicPanel;
            mc.onState = this::dkMusicFill;
            main.addView(mc, box(1, 1, TL, 0, 0, 0, 0));
            mc.setAlpha(0f);
            dkScene.playing = mc::playing;
            dkScene.onBeat = this::dkMusicFill;
        }

        // ☰ under the music: a chrome-ringed button
        List<View> nav = skRow();

        // apps: lenses on the front-row tiles (columns -2…2)
        List<View> apps = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        int n = Math.min(5, list.size());
        int[] cols = Disko.appCols(n);
        dkScene.setAppCount(n);
        float pitch = Disko.tileCx(0, 1) - Disko.tileCx(0, 0);
        for (int j = 0; j < n; j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final Disko.App a = new Disko.App(this, pkg, label, icon);
            a.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(a, pkg, label);
            a.setTag(R.id.sedir_pkg, pkg);
            a.onFocused = () -> { dkLastApp = a; if (dkScene != null) dkScene.focusApp(idx); };
            a.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && dkLastKey != null && dkLastKey.isAttachedToWindow()) {
                    dkLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Disko.App.W), Ui.px(Disko.App.H));
            if (j > 0) lp.leftMargin = Math.round((pitch - Disko.App.W) * Ui.s);
            row.addView(a, lp);
            apps.add(a);
            skStops.add(a);
        }
        actionRow = row;
        main.addView(row, box(-2, Disko.App.H, TL, Disko.tileCx(0, cols[0]) - Disko.App.W / 2f, Disko.APP_TOP - 40, 0, 0));

        // the dock: lacquer tiles sunk in the step, 2 · 3 · 4 with chrome separators
        List<View> bar = new ArrayList<>();
        final LinearLayout dockRow = new LinearLayout(this);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = features();
        boolean gap = false;
        int group = 0;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if (gap) {
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, Ui.px(2)), Ui.px(52));
                sl.leftMargin = sl.rightMargin = Ui.px(12);
                sl.topMargin = Ui.px(28);
                dockRow.addView(Disko.separator(this), sl);
                group++;
                gap = false;
            }
            final Disko.Key k = new Disko.Key(this, ft.id, ft.label(), group);
            dkScene.addTint(k);
            if ("wall".equals(ft.id)) sceneOption = () -> dkCycleVariant();
            k.setOnClickListener(v -> ft.open.run());
            k.onFocused = () -> {
                dkLastKey = k;
                if (dkScene != null) dkScene.focusKey((dockRow.getLeft() + k.getLeft() + k.getWidth() / 2f) / Ui.s);
            };
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && dkLastApp != null && dkLastApp.isAttachedToWindow()) {
                    dkLastApp.requestFocus();
                    return true;
                }
                return false;
            });
            dockRow.addView(k, new LinearLayout.LayoutParams(Ui.px(Disko.Key.W), Ui.px(Disko.Key.H)));
            skStop(bar, k);
        }
        dock = dockRow;
        main.addView(dockRow, box(-2, Disko.Key.H, TC, 0, 924, 0, 0));

        skRows.add(apps);
        skRows.add(bar);
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if (!apps.isEmpty() && (f == null || !skStops.contains(f))) apps.get(0).requestFocus();
        });
    }

    /** The Background key: the floor and velvet colours (Gün batımı, Gece mavisi, Altın çağ, Kadife), kept. */
    private void dkCycleVariant() {
        int next = (prefs.getInt("disko_variant", 0) + 1) % Disko.VARIANTS;
        prefs.edit().putInt("disko_variant", next).apply();
        if (dkScene != null) dkScene.setVariant(next);
    }

    private void dkUpdateTime() {
        if (dkClock == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        dkClock.set(h, c.get(Calendar.MINUTE), (DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " · " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)]).toUpperCase(L.locale()));
        if (dkScene != null) dkScene.setHour(h);
    }

    private void dkMusicFill() {
        if (dkMusicView == null || dkScene == null) return;
        boolean play = dkScene.isPlaying();
        if (play && dkMusic != null && dkMusic.playing()) dkMusicView.setTrack(true, dkMusic.trackTitle(), dkMusic.trackArtist());
        else if (play) dkMusicView.setTrack(true, "Kadife Gece", "Sedef Orkestrası");   // adb demo only (--es diskostate play): an invented track
        else dkMusicView.setTrack(false, "", "");
        dkMusicView.invalidate();
    }

    private void dkWeatherFill() {
        if (dkWx == null || weatherText.isEmpty()) return;
        dkWx.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - dkForeAt < 1_800_000L) return;
        dkForeAt = System.currentTimeMillis();
        final Disko.Weather wx = dkWx;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { dkForeAt = 0; return; }
            postUi(() -> { if (dkWx == wx) wx.setDays(f); });
        });
    }

    // ================================================================== Caz Kulübü: velvet curtain, brass bells, piano keys
    private Caz.Scene czScene;
    private Caz.Poster czPoster;
    private Caz.Weather czWeather;
    private Caz.Dim czDim;
    private MusicCard czMusic;
    private final List<Caz.Candle> czCandles = new ArrayList<>();
    private View czLastApp, czLastKey;
    private volatile long czForeAt;
    private boolean czDemoLate;

    private boolean caz() { return Ui.pack != null && "caz".equals(Ui.pack.skeleton); }

    private void skCaz() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        czLastApp = czLastKey = null;
        czForeAt = 0;
        czCandles.clear();
        int curtain = Caz.variant(prefs.getInt("caz_perde", 0));

        czScene = new Caz.Scene(this);
        czScene.setVariant(curtain);
        czScene.mode = () -> effectsHost != null ? effectsHost.currentMode() : MotionBudget.Mode.FULL;
        czScene.setActive(resumed);
        main.addView(czScene, new FrameLayout.LayoutParams(-1, -1));

        // the curtain follows the real player: a headless session tracker
        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            final MusicCard mc = new MusicCard(this, MusicCard.PIKAP);
            czMusic = mc;
            mc.onState = () -> {
                if (czScene != null && czMusic == mc)
                    czScene.setTrack(mc.playing(), mc.trackTitle(), mc.trackArtist(), mc.trackPositionMs(), mc.trackDurationMs());
            };
            mc.onLists = this::openMusicPanel;
            main.addView(mc, box(1, 1, TL, 0, 0, 0, 0));
            mc.setAlpha(0f);
            mc.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        // two table candles in the hall, out of focus
        for (int i = 0; i < 2; i++) {
            Caz.Candle cd = new Caz.Candle(this, i == 0 ? 0 : 1300);
            cd.setActive(resumed);
            czCandles.add(cd);
            main.addView(cd, box(Caz.Candle.SIZE, Caz.Candle.SIZE, TL, (i == 0 ? 96 : 1830) - 110, (i == 0 ? 1000 : 986) - 110, 0, 0));
        }

        // the programme poster on the wall carries the clock; the weather is set on the right curtain
        czPoster = new Caz.Poster(this);
        czPoster.setVariant(curtain);
        main.addView(czPoster, box(Caz.Poster.W, Caz.Poster.H, TL, Caz.Poster.X, Caz.Poster.Y, 0, 0));
        czWeather = new Caz.Weather(this);
        main.addView(czWeather, box(Caz.Weather.W, Caz.Weather.H, TL, 1920 - 96 - Caz.Weather.W, 150, 0, 0));
        if (!weatherText.isEmpty()) czWeatherFill();

        // ☰ brass cartouche on the valance
        List<View> nav = skRow();

        // the sets: up to 4 apps + All apps as brass bells, I.–V. SET
        List<View> apps = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final Caz.Bell bell = new Caz.Bell(this, j, pkg, label, icon);
            bell.first = j == 0;
            bell.last = j == list.size() - 1;
            bell.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(bell, pkg, label);
            bell.setTag(R.id.sedir_pkg, pkg);
            bell.onFocused = () -> czLastApp = bell;
            bell.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && czLastKey != null && czLastKey.isAttachedToWindow()) {
                    czLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(bell, new LinearLayout.LayoutParams(Ui.px(Caz.Bell.W), Ui.px(Caz.Bell.H)));
            apps.add(bell);
            skStops.add(bell);
        }
        actionRow = row;
        main.addView(row, box(-2, Caz.Bell.H, TC, 0, 646, 0, 0));

        List<View> bar = czDock();
        skRows.add(apps);
        skRows.add(bar);

        // after midnight: the last set, house lights down
        czDim = new Caz.Dim(this);
        main.addView(czDim, new FrameLayout.LayoutParams(-1, -1));
        czDim.set(czDemoLate || Caz.isLate(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)), false);
        czUpdateTime();
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    /** Piano dock: ivory keys from the theme's bar; a black key inside a group, none across a group's edge. */
    private List<View> czDock() {
        List<View> bar = new ArrayList<>();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        List<Features.F> all = features();
        List<Float> blacks = new ArrayList<>();
        boolean gap = false;
        float x = 14, prevX = -1;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = row.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Caz.Key.W), Ui.px(Caz.Key.H));
            if (row.getChildCount() > 0) {
                float m = gap ? 16 : 2;
                kl.leftMargin = Ui.px(m);
                x = prevX + Caz.Key.W + m;
                if (!gap) blacks.add(prevX + 121);
            }
            gap = false;
            prevX = x;
            Caz.Key k = new Caz.Key(this, ft.id, ft.label());
            if ("wall".equals(ft.id)) sceneOption = () -> czCycleCurtain();
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) czLastKey = v; }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && czLastApp != null && czLastApp.isAttachedToWindow()) {
                    czLastApp.requestFocus();
                    return true;
                }
                return false;
            });
            row.addView(k, kl);
            skStop(bar, k);
        }
        dock = row;
        main.addView(row, box(-2, Caz.Key.H, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 932, 0, 0));
        float feltW = prevX < 0 ? 0 : prevX + Caz.Key.W + 14;
        Caz.Keybed bed = new Caz.Keybed(this, Math.max(1, feltW));
        float[] xs = new float[blacks.size()];
        for (int i = 0; i < xs.length; i++) xs[i] = blacks.get(i);
        bed.setBlacks(xs);
        if (feltW > 0) main.addView(bed, box(feltW, Caz.Keybed.H, Gravity.TOP | Gravity.START, (1920 - feltW) / 2f, 920, 0, 0));
        return bar;
    }

    /** Background key: velvet and poster colours cycle Bordo → Gece mavisi → Zümrüt, kept across restarts. */
    private void czCycleCurtain() {
        int next = Caz.nextVariant(prefs.getInt("caz_perde", 0));
        prefs.edit().putInt("caz_perde", next).apply();
        if (czScene != null) czScene.setVariant(next);
        if (czPoster != null) czPoster.setVariant(next);
    }

    private void czUpdateTime() {
        if (czPoster == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        boolean late = czDemoLate || Caz.isLate(h);
        Calendar d = (Calendar) c.clone();
        if (h < 5) d.add(Calendar.DAY_OF_MONTH, -1);   // 01:30 is still Saturday night
        String dt = Caz.dateLine(DAYS[d.get(Calendar.DAY_OF_WEEK) - 1], d.get(Calendar.DAY_OF_MONTH), MONTHS[d.get(Calendar.MONTH)], Caz.isNight(h));
        czPoster.setTime(clockText, dt, late);
        if (czScene != null) czScene.setLate(late);
        if (czDim != null) czDim.set(late, true);
    }

    private void czWeatherFill() {
        if (czWeather == null || weatherText.isEmpty()) return;
        czWeather.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - czForeAt < 1_800_000L) return;
        czForeAt = System.currentTimeMillis();
        final Caz.Weather wx = czWeather;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { czForeAt = 0; return; }
            postUi(() -> { if (czWeather == wx) wx.setDays(f); });
        });
    }

    /** adb test hook for screenshots without playing music: ara | sahnede | sonset | off, optionally ",<curtain 0-2>". */
    private void czDemo(String arg) {
        if (czScene == null || arg == null) return;
        String[] a = arg.split(",");
        String st = a[0].trim();
        if (a.length > 1) try {
            int v = Caz.variant(Integer.parseInt(a[1].trim()));
            prefs.edit().putInt("caz_perde", v).apply();
            czScene.setVariant(v);
            if (czPoster != null) czPoster.setVariant(v);
        } catch (NumberFormatException ignored) { }
        czDemoLate = "sonset".equals(st);
        czScene.setDemo("off".equals(st) ? null : st);
        czUpdateTime();
        if ("off".equals(st) && czMusic != null && czMusic.onState != null) czMusic.onState.run();
    }

    // ================================================================== Flyer: photocopied 90s night flyer
    private FlyerScene.Poster flPoster;
    private FlyerScene.MenuStamp flMenu;
    private final List<FlyerScene.RoomCol> flRooms = new ArrayList<>();
    private final List<FlyerScene.BandKey> flKeys = new ArrayList<>();
    private View flLastRoom, flLastKey;
    private volatile long flForeAt;

    private boolean flyer() { return Ui.pack != null && "flyer".equals(Ui.pack.skeleton); }

    private void skFlyer() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        flLastRoom = flLastKey = null;
        flForeAt = 0;

        flPoster = new FlyerScene.Poster(this);
        flPoster.setActive(resumed);
        main.addView(flPoster, new FrameLayout.LayoutParams(-1, -1));

        // ☰ MENÜ stamp (top-right, tilted -4°)
        List<View> nav = skRow();

        // 5 room columns (ODA 1..4 + ARKA ODA)
        List<View> apps = new ArrayList<>();
        LinearLayout appRow = new LinearLayout(this);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        int max = Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4;
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        final float[] centers = new float[list.size()];
        for (int j = 0; j < list.size(); j++) {
            final int idx = j;
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final FlyerScene.RoomCol col = new FlyerScene.RoomCol(this, j, pkg, label, icon);
            col.setContentDescription(label);   // drawn text: TalkBack and voice control need the name
            col.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(col, pkg, label);
            col.setTag(R.id.sedir_pkg, pkg);
            col.onFocused = () -> {
                flLastRoom = col;
                if (flPoster != null) flPoster.setFocusedRoom(idx);
            };
            col.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && flLastKey != null && flLastKey.isAttachedToWindow()) {
                    flLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(FlyerScene.RoomCol.W), Ui.px(FlyerScene.RoomCol.H));
            if (j > 0) lp.leftMargin = Ui.px(12);
            appRow.addView(col, lp);
            flRooms.add(col);
            apps.add(col);
            skStops.add(col);
            centers[j] = 72 + j * (FlyerScene.RoomCol.W + 12) + FlyerScene.RoomCol.W * 0.5f;
        }
        flPoster.setRoomCenters(centers);
        actionRow = appRow;
        main.addView(appRow, box(-2, FlyerScene.RoomCol.H, TL, 72, 694, 0, 0));

        // 9 dock keys on the bottom info band
        List<View> bar = new ArrayList<>();
        LinearLayout dockRow = new LinearLayout(this);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = features();
        final List<Integer> dividerAfter = new ArrayList<>();
        boolean gap = false;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            if (gap) {
                dividerAfter.add(dockRow.getChildCount() - 1);
                gap = false;
            }
            final FlyerScene.BandKey k = new FlyerScene.BandKey(this, ft.id, ft.label());
            k.setContentDescription(ft.label());
            if ("wall".equals(ft.id)) sceneOption = () -> {
                    int next = (prefs.getInt("flyer_pair", 0) + 1) % Flyer.PAIRS.length;
                    prefs.edit().putInt("flyer_pair", next).apply();
                    flRefreshPair();
                };
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener(chain(k.getOnFocusChangeListener(), (v, has) -> { if (has) flLastKey = v; }));
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && flLastRoom != null && flLastRoom.isAttachedToWindow()) {
                    flLastRoom.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(k.desiredWidth()), Ui.px(FlyerScene.BandKey.H));
            if (dockRow.getChildCount() > 0) {
                kl.leftMargin = Ui.px(dividerAfter.contains(dockRow.getChildCount() - 1) ? 44 : 10);
            }
            dockRow.addView(k, kl);
            flKeys.add(k);
            skStop(bar, k);
        }
        dock = dockRow;
        main.addView(dockRow, box(-2, FlyerScene.BandKey.H, TC, 0, 968, 0, 0));

        skRows.add(apps);
        skRows.add(bar);

        flRefreshPair();
        flUpdateTime();
        if (!weatherText.isEmpty()) flWeatherFill();
        flRefreshMusic();

        main.post(() -> {
            Skeletons.link(skRows);
            if (flPoster != null && !dividerAfter.isEmpty()) {
                float[] xs = new float[dividerAfter.size()];
                for (int i = 0; i < dividerAfter.size(); i++) {
                    int idx = dividerAfter.get(i);
                    if (idx >= 0 && idx + 1 < dockRow.getChildCount()) {
                        View left = dockRow.getChildAt(idx);
                        View right = dockRow.getChildAt(idx + 1);
                        xs[i] = dockRow.getLeft() + (left.getRight() + right.getLeft()) * 0.5f;
                    }
                }
                flPoster.setBandDividers(xs);
            }
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    private void flRefreshPair() {
        if (flPoster == null) return;
        Calendar c = Calendar.getInstance();
        int minuteOfDay = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        boolean autoNight = prefs.getBoolean("flyer_auto_night", true);
        boolean nightMode = prefs.getBoolean("night_on", false);
        int chosen = prefs.getInt("flyer_pair", 0);
        int p = Flyer.shownPair(chosen, autoNight, nightMode, minuteOfDay);
        flPoster.setPair(p);
        if (flMenu != null) flMenu.setPair(p);
        for (FlyerScene.RoomCol r : flRooms) r.setPair(p);
        for (FlyerScene.BandKey k : flKeys) k.setPair(p);
    }

    private void flUpdateTime() {
        if (flPoster == null) return;
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1, day = c.get(Calendar.DAY_OF_MONTH), mon = c.get(Calendar.MONTH);
        String dt = (DAYS[dow] + " · " + day + " " + MONTHS[mon]).toUpperCase(L.locale());
        long now = System.currentTimeMillis();
        long at = prefs.getLong("alarm_next_at", 0);
        String alarmHm = Flyer.alarmSoon(at, now)
                ? new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date(at))
                : null;
        flPoster.setTime(clockText, dt, h, c.get(Calendar.DAY_OF_YEAR), alarmHm);
        flRefreshPair();
        flRefreshMusic();
    }

    private void flWeatherFill() {
        if (flPoster == null || weatherText.isEmpty()) return;
        flPoster.setWeather(wxTemp(), wxDesc().replace("  ", " "), null);
        if (System.currentTimeMillis() - flForeAt < 1_800_000L) return;
        flForeAt = System.currentTimeMillis();
        final FlyerScene.Poster poster = flPoster;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { flForeAt = 0; return; }
            postUi(() -> {
                if (flPoster == poster) poster.setWeather(wxTemp(), wxDesc().replace("  ", " "), f);
            });
        });
    }

    private void flRefreshMusic() {
        if (flPoster == null) return;
        boolean playing = false;
        String title = "", artist = "";
        try {
            android.media.session.MediaSessionManager msm = getSystemService(android.media.session.MediaSessionManager.class);
            if (msm != null) {
                java.util.List<android.media.session.MediaController> list = msm.getActiveSessions(new android.content.ComponentName(this, MediaListener.class));
                for (android.media.session.MediaController ctl : list) {
                    android.media.session.PlaybackState s = ctl.getPlaybackState();
                    if (s != null && s.getState() == android.media.session.PlaybackState.STATE_PLAYING) {
                        android.media.MediaMetadata md = ctl.getMetadata();
                        playing = true;
                        if (md != null) {
                            String t = md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
                            String a = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
                            if (t != null) title = t;
                            if (a != null) artist = a;
                        }
                        break;
                    }
                }
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) { }
        flPoster.setMusic(playing, title, artist);
    }

    // ================================================================== Reaktör: biomechanical cybernetic core
    private Reaktor.Scene rkScene;
    private Reaktor.Weather rkWx;
    private View rkLastApp, rkLastKey;
    private volatile long rkForeAt;

    private boolean reaktor() { return Ui.pack != null && "reaktor".equals(Ui.pack.skeleton); }

    private void skReaktor() {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        rkLastApp = rkLastKey = null;
        rkForeAt = 0;

        rkScene = new Reaktor.Scene(this);
        rkScene.setVariant(prefs.getInt("reaktor_variant", 0));
        rkScene.setActive(resumed);
        main.addView(rkScene, new FrameLayout.LayoutParams(-1, -1));

        // Top-right ☰
        List<View> nav = skRow();

        // Top-left: Clock + Date + Weather + Music
        TextView clk = makeClock(168, Reaktor.font(this, "spacegrotesk", 300));
        clk.setLetterSpacing(-.02f);
        clk.setTextColor(Reaktor.INK);
        clk.setIncludeFontPadding(false);
        main.addView(clk, at(TL, 96, 62, 0, 0));

        TextView dt = makeDate(22, .22f);
        dt.setTypeface(Reaktor.font(this, "jetbrainsmono", 400));
        dt.setTextColor(Reaktor.MUTED);
        main.addView(dt, at(TL, 100, 254, 0, 0));

        rkWx = new Reaktor.Weather(this);
        main.addView(rkWx, at(TL, 96, 314, 0, 0));
        if (!weatherText.isEmpty()) rkWeatherFill();

        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            MusicCard mc = new MusicCard(this, MusicCard.SLIM);
            music = mc;
            main.addView(mc, box(720, 152, TL, 96, 456, 0, 0));
            rkScene.playing = mc::playing;
        }

        // Apps row (5 cards: 4 apps + All apps)
        List<View> apps = new ArrayList<>();
        LinearLayout appRow = new LinearLayout(this);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final Reaktor.AppCard card = new Reaktor.AppCard(this, pkg, label, icon);
            card.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(card, pkg, label);
            card.setTag(R.id.sedir_pkg, pkg);
            card.onFocused = () -> rkLastApp = card;
            card.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && rkLastKey != null && rkLastKey.isAttachedToWindow()) {
                    rkLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(Reaktor.AppCard.W), Ui.px(Reaktor.AppCard.H));
            if (j > 0) lp.leftMargin = Ui.px(26);
            appRow.addView(card, lp);
            apps.add(card);
            skStops.add(card);
        }
        actionRow = appRow;
        main.addView(appRow, box(-2, Reaktor.AppCard.H, TL, 96, 668, 0, 0));

        // Bottom dock (9 keys in 3 groups)
        List<View> bar = new ArrayList<>();
        LinearLayout dockRow = new LinearLayout(this);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = features();
        boolean gap = false;
        for (String id : dockKeys()) {
            if (id.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(id));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(Reaktor.DockKey.W), Ui.px(Reaktor.DockKey.H));
            if (gap) { kl.leftMargin = Ui.px(28); gap = false; }
            else if (dockRow.getChildCount() > 0) kl.leftMargin = Ui.px(10);
            Reaktor.DockKey k = new Reaktor.DockKey(this, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) sceneOption = () -> {
                    int next = (prefs.getInt("reaktor_variant", 0) + 1) % Reaktor.VARIANTS.length;
                    prefs.edit().putInt("reaktor_variant", next).apply();
                    if (rkScene != null) rkScene.setVariant(next);
                };
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener((v, has) -> { if (has) rkLastKey = v; });
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && rkLastApp != null && rkLastApp.isAttachedToWindow()) {
                    rkLastApp.requestFocus();
                    return true;
                }
                return false;
            });
            dockRow.addView(k, kl);
            skStop(bar, k);
        }
        dock = dockRow;
        main.addView(dockRow, box(-2, Reaktor.DockKey.H, TC, 0, 916, 0, 0));

        skRows.add(apps);
        skRows.add(bar);
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    private void rkWeatherFill() {
        if (rkWx == null || weatherText.isEmpty()) return;
        rkWx.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - rkForeAt < 1_800_000L) return;
        rkForeAt = System.currentTimeMillis();
        final Reaktor.Weather wx = rkWx;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { rkForeAt = 0; return; }
            postUi(() -> { if (rkWx == wx) wx.setDays(f); });
        });
    }

    // ================================================================== Bespoke Animated Art Concepts (Fragman, Teras, Moai, Tekillik)
    private ArtHud.LiveScene artScene;
    private ArtHud.Weather artWx;
    private View artLastApp, artLastKey;
    private volatile long artForeAt;

    private boolean isArt() {
        if (Ui.pack == null || Ui.pack.skeleton == null) return false;
        String s = Ui.pack.skeleton;
        return "fragman".equals(s) || "teras".equals(s) || "moai".equals(s) || "tekillik".equals(s);
    }

    private void skArt(final String id, final ArtHud.LiveScene scene, final ArtHud.Style st) {
        skBegin();
        int TL = Gravity.TOP | Gravity.START, TC = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        artLastApp = artLastKey = null;
        artForeAt = 0;

        artScene = scene;
        final String prefKey = id + "_variant";
        artScene.setVariant(prefs.getInt(prefKey, 0));
        artScene.setActive(resumed);
        main.addView(artScene.view(), new FrameLayout.LayoutParams(-1, -1));

        // Top-right ☰
        List<View> nav = skRow();

        // Top-left: Clock + Date + Weather + Music
        TextView clk = makeClock(st.clockSize, ArtHud.font(this, st.clockFont, st.clockWeight));
        clk.setLetterSpacing(st.clockTracking);
        clk.setTextColor(st.ink);
        clk.setIncludeFontPadding(false);
        main.addView(clk, at(TL, 96, 62, 0, 0));

        TextView dt = makeDate(22, st.dateTracking);
        dt.setTypeface(ArtHud.font(this, st.dateFont, 400));
        dt.setTextColor(st.muted);
        main.addView(dt, at(TL, 100, st.dateY, 0, 0));

        artWx = new ArtHud.Weather(this, st);
        main.addView(artWx, at(TL, 96, st.weatherY, 0, 0));
        if (!weatherText.isEmpty()) artWeatherFill();

        if (Ui.pack.slot("music").show && prefs.getBoolean("show_music", true)) {
            MusicCard mc = new MusicCard(this, MusicCard.SLIM);
            music = mc;
            main.addView(mc, box(720, 152, TL, 96, 456, 0, 0));
            artScene.setPlaying(mc::playing);
        }

        // Apps row (5 cards: 4 apps + All apps)
        final List<View> apps = new ArrayList<>();
        LinearLayout appRow = new LinearLayout(this);
        appRow.setClipChildren(false);
        appRow.setClipToPadding(false);
        int max = Math.min(4, Ui.pack.slot("apps").max > 0 ? Ui.pack.slot("apps").max : 4);
        List<String[]> list = skAppList(max);
        list.add(new String[]{null, L.t("Tüm uygulamalar", "All apps")});
        for (int j = 0; j < list.size(); j++) {
            final String pkg = list.get(j)[0], label = list.get(j)[1];
            Drawable icon = null;
            if (pkg != null) icon = AppIcons.icon(this, pkg);   // the user's pick ("Change icon") or the app's own
            final ArtHud.AppCard card = new ArtHud.AppCard(this, st, pkg, label, icon);
            card.setOnClickListener(v -> { if (pkg == null) openDrawer(); else launchPkg(pkg, label); });
            appHold(card, pkg, label);
            card.setTag(R.id.sedir_pkg, pkg);
            card.onFocused = () -> artLastApp = card;
            card.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && artLastKey != null && artLastKey.isAttachedToWindow()) {
                    artLastKey.requestFocus();
                    return true;
                }
                return false;
            });
            float size = "teras".equals(Ui.pack.id) ? .85f : "moai".equals(Ui.pack.id) ? 1.12f : 1f;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(ArtHud.AppCard.W * size), Ui.px(ArtHud.AppCard.H * size));
            if (j > 0) lp.leftMargin = Ui.px(26);
            appRow.addView(card, lp);
            apps.add(card);
            skStops.add(card);
        }
        actionRow = appRow;
        main.addView(appRow, box(-2, -2, TL, 96, 668, 0, 0));

        // Bottom dock (9 keys in 3 groups)
        final List<View> bar = new ArrayList<>();
        LinearLayout dockRow = new LinearLayout(this);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        List<Features.F> all = features();
        boolean gap = false;
        for (String keyId : dockKeys()) {
            if (keyId.equals("|")) { gap = dockRow.getChildCount() > 0; continue; }
            List<Features.F> f = Features.resolve(all, java.util.Collections.singletonList(keyId));
            if (f.isEmpty()) continue;
            final Features.F ft = f.get(0);
            float scale = "tekillik".equals(Ui.pack.id) ? 1.15f : "teras".equals(Ui.pack.id) ? 1.08f : 1f;
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.px(ArtHud.DockKey.W * scale), Ui.px(ArtHud.DockKey.H * scale));
            if (gap) { kl.leftMargin = Ui.px(28); gap = false; }
            else if (dockRow.getChildCount() > 0) kl.leftMargin = Ui.px(10);
            ArtHud.DockKey k = new ArtHud.DockKey(this, st, ft.id, ft.icon, ft.label());
            if ("wall".equals(ft.id)) sceneOption = () -> {
                    int next = (prefs.getInt(prefKey, 0) + 1) % artScene.variantCount();
                    prefs.edit().putInt(prefKey, next).apply();
                    artScene.setVariant(next);
                    for (View av : apps) av.invalidate();
                    for (View bv : bar) bv.invalidate();

                };
            k.setOnClickListener(v -> ft.open.run());
            k.setOnFocusChangeListener((v, has) -> { if (has) artLastKey = v; });
            k.setOnKeyListener((v, code, e) -> {
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && NAV_MEMORY && artLastApp != null && artLastApp.isAttachedToWindow()) {
                    artLastApp.requestFocus();
                    return true;
                }
                return false;
            });
            dockRow.addView(k, kl);
            skStop(bar, k);
        }
        dock = dockRow;
        main.addView(dockRow, box(-2, -2, TC, 0, 916, 0, 0));

        skRows.add(apps);
        skRows.add(bar);
        main.post(() -> {
            Skeletons.link(skRows);
            View f = getCurrentFocus();
            if ((f == null || !skStops.contains(f)) && !apps.isEmpty()) apps.get(0).requestFocus();
        });
    }

    private void artWeatherFill() {
        if (artWx == null || weatherText.isEmpty()) return;
        artWx.setNow(wxTemp(), wxDesc().replace("  ", " "));
        if (System.currentTimeMillis() - artForeAt < 1_800_000L) return;
        artForeAt = System.currentTimeMillis();
        final ArtHud.Weather wx = artWx;
        runBg(() -> {
            String[][] f = Heykel.forecast();
            if (f == null) { artForeAt = 0; return; }
            postUi(() -> { if (artWx == wx) wx.setDays(f); });
        });
    }
    // ---------------------------------------------------------------- Background panel (every theme)
    private LinearLayout wallPanel;
    private final Runnable wallPreview = () -> { if (wallPanel != null) showWallpaper(true); };

    /**
     * Background: on Şafak the sky's mode (live, or a pinned moment of the day) and where the sun stands; on the
     * other themes the theme's own background or one of the built-in photos. Moving previews, OK keeps, Back closes.
     */
    private Runnable sceneOption;

    /** One entry point for the dock and Settings. Keep scene variations separate from photos. */
    private void openWallPanel() {
        if (wallPanel != null) return;
        final int saved = prefs.getInt("wall", -1);
        wallPanel = new LinearLayout(this);
        wallPanel.setOrientation(LinearLayout.VERTICAL);
        wallPanel.setBackground(Ui.rounded(22, 0xF7111318, 0x35FFFFFF));
        wallPanel.setPadding(Ui.px(26), Ui.px(24), Ui.px(26), Ui.px(24));
        TextView title = Ui.text(this, Ui.sans700, 30, 0xFFFFFFFF);
        title.setText(L.t("Arka plan", "Background"));
        wallPanel.addView(title);
        TextView tip = Ui.text(this, Ui.sans500, 20, 0xFFDDDFE5);
        tip.setText(L.t("▲▼ Önizle    OK Kaydet    Geri Vazgeç", "▲▼ Preview    OK Save    Back Cancel"));
        tip.setPadding(0, Ui.px(6), 0, Ui.px(16));
        wallPanel.addView(tip);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        wallPanel.addView(scroll, new LinearLayout.LayoutParams(-1, Ui.px(620)));
        View active = null;
        boolean options = sceneOption != null || ksScene != null || ufSky != null || adScene != null;
        List<Integer> choices = new ArrayList<>();
        choices.add(-1);
        if (options) choices.add(-3);
        if (hasCustom()) choices.add(CUSTOM_INDEX);
        for (int i = 0; i < Walls.COUNT; i++) choices.add(i);
        for (int w : choices) {
            boolean variant = w == -3;
            boolean selected = w == saved;
            String label = variant ? (sceneOption == null ? L.t("Sahne ayarları", "Scene settings") : L.t("Sonraki sahne görünümü", "Next scene variation"))
                    : w == -1 ? L.t("Temanın arka planı", "Theme background")
                    : w == CUSTOM_INDEX ? L.t("Kendi fotoğrafın", "Your photo") : Walls.NAMES[w];
            LinearLayout item = new LinearLayout(this);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setFocusable(true);
            item.setPadding(Ui.px(10), Ui.px(8), Ui.px(12), Ui.px(8));
            if (w >= 0 && w < Walls.COUNT) {
                ImageView thumb = new ImageView(this);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                item.addView(thumb, new LinearLayout.LayoutParams(Ui.px(110), Ui.px(62)));
                try (java.io.InputStream stream = getAssets().open("thumbs/" + Walls.FILES[w])) {
                    thumb.setImageBitmap(android.graphics.BitmapFactory.decodeStream(stream));
                } catch (java.io.IOException ignored) { /* Imported packs can omit thumbnails. */ }
            }
            TextView name = Ui.text(this, Ui.sans600, 23, 0xFFF4F3F0);
            name.setPadding(Ui.px(14), 0, 0, 0);
            name.setText((selected ? "✓  " : "") + label + (variant ? "  ›" : ""));
            item.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            item.setOnFocusChangeListener((v, focused) -> {
                item.setBackground(focused ? Ui.rounded(12, 0xFFF1D3A4, 0) : null);
                name.setTextColor(focused ? 0xFF16151B : 0xFFF4F3F0);
                name.setShadowLayer(0,0,0,0);
                if (!focused) return;
                previewWall = variant ? -1 : w;
                ui.removeCallbacks(wallPreview);
                ui.postDelayed(wallPreview, 170);
            });
            item.setOnClickListener(v -> {
                if (variant && sceneOption == null) {
                    // Opening the scene editor is only a preview. Back must keep a saved photo.
                    ui.removeCallbacks(wallPreview);
                    root.removeView(wallPanel);
                    wallPanel = null;
                    previewWall = -1;
                    showWallpaper(true);
                    openScenePanel();
                    return;
                }
                prefs.edit().putInt("wall", variant ? -1 : w).apply();
                closeWallPanel();
                if (variant) sceneOption.run();
            });
            item.setOnKeyListener((v, key, event) -> {
                if (key != KeyEvent.KEYCODE_BACK) return false;
                if (event.getAction() == KeyEvent.ACTION_UP) closeWallPanel();
                return true;
            });
            list.addView(item, new LinearLayout.LayoutParams(-1, Ui.px(84)));
            if (selected) active = item;
        }
        FrameLayout.LayoutParams box = new FrameLayout.LayoutParams(Ui.px(490), -2, Gravity.END | Gravity.CENTER_VERTICAL);
        box.rightMargin = Ui.px(26);
        presentPanel(wallPanel, box, list);
        (active != null ? active : list.getChildAt(0)).requestFocus();
    }

    private void openScenePanel() {
        if (wallPanel != null) return;
        wallPanel = new LinearLayout(this);
        wallPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(wallPanel);
        wallPanel.setPadding(Ui.px(48), Ui.px(36), Ui.px(48), Ui.px(40));
        TextView t = Ui.text(this, Ui.head, 30, Ui.INK);
        t.setText(L.t("Arka plan", "Background"));
        wallPanel.addView(t);
        TextView d = Ui.text(this, Ui.sans500, 17, Ui.INK_DIM);
        d.setText(L.t("Gezinince önizlenir   ·   OK: seç   ·   Geri: kapat", "Move to preview   ·   OK: choose   ·   Back: close"));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Ui.px(6);
        wallPanel.addView(d, dl);
        View first;
        if (ksScene != null) {   // Kaset: the boombox body colour and the night lamp
            final int saved = ksScene.body();
            String[] names = Kaset.bodyNames();
            List<View> bodies = new ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                final int v = i;
                bodies.add(wallChip(names[i], i == saved, has -> { if (has && ksScene != null) ksScene.setBody(v); },
                        () -> prefs.edit().putInt("kaset_body", v).apply()));
            }
            first = bodies.get(saved);
            wallPanel.addView(wallGroup(L.t("Teyp gövdesi", "Boombox body"), bodies, 3));
            String nm = prefs.getString("kaset_night", "auto");
            String[] modes = {"auto", "off", "on"};
            String[] mn = {L.t("Otomatik · 22:00–07:00", "Auto · 22:00–07:00"), L.t("Hep gündüz", "Always day"), L.t("Gece lambası", "Night lamp")};
            List<View> night = new ArrayList<>();
            for (int i = 0; i < modes.length; i++) {
                final String m = modes[i];
                night.add(wallChip(mn[i], m.equals(nm), has -> { if (has && ksScene != null) ksScene.setNight(Plak.night(m, Calendar.getInstance().get(Calendar.HOUR_OF_DAY))); },
                        () -> prefs.edit().putString("kaset_night", m).apply()));
            }
            wallPanel.addView(wallGroup(L.t("Oda ışığı", "Room light"), night, 3));
        } else if (ufuk()) {
            String mode = prefs.getString("sky_mode", "live");
            String[] modes = Gunes.MODES;
            String[] names = {L.t("Canlı · gerçek saat", "Live · real time"), L.t("Şafak", "Dawn"), L.t("Gündüz", "Day"), L.t("Gün batımı", "Sunset"), L.t("Gece", "Night")};
            List<View> sky = new ArrayList<>();
            for (int i = 0; i < modes.length; i++) {
                final String m = modes[i];
                sky.add(wallChip(names[i], m.equals(mode), has -> { if (has) { ufPreviewMode = m; ufUpdateSky(true); } }, () -> {
                    prefs.edit().putString("sky_mode", m).apply();
                    ufPreviewMode = null;
                }));
            }
            first = sky.get(Math.max(0, java.util.Arrays.asList(modes).indexOf(mode)));
            wallPanel.addView(wallGroup(L.t("Gökyüzü", "Sky"), sky, 5));
            boolean real = "real".equals(prefs.getString("sun_place", "app"));
            List<View> sun = new ArrayList<>();
            sun.add(wallChip(L.t("Seçili uygulamanın üstünde", "Over the selected app"), !real, has -> { if (has && ufSky != null) ufSky.setOverApp(true); },
                    () -> prefs.edit().putString("sun_place", "app").apply()));
            sun.add(wallChip(L.t("Gerçek yerinde", "At its real place"), real, has -> { if (has && ufSky != null) ufSky.setOverApp(false); },
                    () -> prefs.edit().putString("sun_place", "real").apply()));
            wallPanel.addView(wallGroup(L.t("Güneş", "Sun"), sun, 5));
        } else if (anadolu()) {   // Anadolu: three prints; moving previews, OK keeps
            int saved = Anadolu.clampBaski(prefs.getInt("anadolu_baski", 0));
            String[] names = Anadolu.baskiNames();
            List<View> prints = new ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                final int v = i;
                prints.add(wallChip(names[i], i == saved, has -> { if (has) { adPreview = v; adShowBaski(v); } }, () -> {
                    prefs.edit().putInt("anadolu_baski", v).apply();
                    adPreview = -1;
                }));
            }
            first = prints.get(saved);
            wallPanel.addView(wallGroup(L.t("Baskı", "Print"), prints, 3));
        } else {
            wallPanel = null;
            return;
        }
        presentPanel(wallPanel, new FrameLayout.LayoutParams(Ui.px(1240), -2, Gravity.CENTER), wallPanel);
        first.requestFocus();
    }

    /** A titled group of chips, {@code per} to a row. */
    private LinearLayout wallGroup(String title, List<View> chips, int per) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        TextView h = Ui.text(this, Ui.sans600, 18, Ui.INK_DIM);
        h.setText(title);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = Ui.px(26);
        g.addView(h, hl);
        LinearLayout row = null;
        for (int i = 0; i < chips.size(); i++) {
            if (i % per == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.topMargin = Ui.px(12);
                g.addView(row, rl);
            }
            row.addView(chips.get(i));
        }
        return g;
    }

    /** A pill: focused = the focus colour; the saved choice keeps a ring in it. Back closes the panel. */
    private View wallChip(String label, boolean selected, java.util.function.Consumer<Boolean> onFocus, Runnable choose) {
        TextView c = Ui.text(this, Ui.sans600, 19, Ui.INK);
        c.setText(label);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setFocusable(true);
        c.setClickable(true);
        final android.graphics.drawable.GradientDrawable bgd = Ui.rounded(999, Ui.CHIP, Ui.LINE);
        if (selected) bgd.setStroke(Math.max(2, Ui.px(2)), Ui.FOCUS);
        c.setBackground(bgd);
        c.setPadding(Ui.px(26), 0, Ui.px(26), 0);
        c.setOnFocusChangeListener((v, has) -> {
            bgd.setColor(has ? Ui.FOCUS : Ui.CHIP);
            c.setTextColor(has ? Ui.DARK : Ui.INK);
            onFocus.accept(has);
        });
        c.setOnClickListener(v -> {
            prefs.edit().putInt("wall", -1).apply();
            choose.run();
            // the ring moves to the chosen pill within its group
            ViewGroup group = (ViewGroup) v.getParent().getParent();
            for (int r = 0; r < group.getChildCount(); r++) {
                if (!(group.getChildAt(r) instanceof LinearLayout)) continue;
                LinearLayout row = (LinearLayout) group.getChildAt(r);
                for (int i = 0; i < row.getChildCount(); i++) {
                    View x = row.getChildAt(i);
                    boolean on = x == v;
                    ((android.graphics.drawable.GradientDrawable) x.getBackground()).setStroke(Math.max(on ? 2 : 1, Ui.px(on ? 2 : 1)), on ? Ui.FOCUS : Ui.LINE);
                }
            }
            Toast.makeText(this, L.t("Kaydedildi", "Saved"), Toast.LENGTH_SHORT).show();
        });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeWallPanel(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.px(56));
        lp.rightMargin = Ui.px(12);
        c.setLayoutParams(lp);
        return c;
    }

    private void closeWallPanel() {
        if (wallPanel == null) return;
        ui.removeCallbacks(wallPreview);
        root.removeView(wallPanel);
        wallPanel = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        // whatever was only previewed goes back to the saved choice
        ufPreviewMode = null;
        if (adPreview >= 0) { adPreview = -1; adShowBaski(prefs.getInt("anadolu_baski", 0)); }
        if (ksScene != null) { ksScene.setBody(prefs.getInt("kaset_body", 0)); ksScene.setNight(ksNight()); }
        if (ufSky != null) { ufSky.setOverApp(!"real".equals(prefs.getString("sun_place", "app"))); ufUpdateSky(true); }
        if (previewWall != -2) { previewWall = -2; showWallpaper(true); }
        focusBack();
    }

    /** Voice: Google Assistant, else voice search. */
    private void skVoice() {
        for (Intent i : new Intent[]{new Intent("android.intent.action.ASSIST"), new Intent("android.speech.action.WEB_SEARCH"),
                new Intent("android.intent.action.VOICE_ASSIST")}) {
            try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception ignored) { }
        }
        Toast.makeText(this, L.t("Sesli arama bulunamadı", "No voice search on this TV"), Toast.LENGTH_SHORT).show();
    }

    /** Full screen: the interface fades out and only the background stays; any key brings it back. */
    private void skZen(View back) {
        main.animate().alpha(0f).setDuration(400).start();
        View catcher = new View(this) {
            @Override public boolean onKeyDown(int code, KeyEvent e) {
                main.animate().alpha(1f).setDuration(300).start();
                root.removeView(this);
                back.requestFocus();
                return true;
            }
        };
        catcher.setFocusable(true);
        root.addView(catcher, new FrameLayout.LayoutParams(-1, -1));
        catcher.requestFocus();
    }

    // ---------------------------------------------------------------- features, control centre
    /** Everything besides apps. Unavailable ones (no bulb yet, no Chromecast) stay hidden. */
    List<Features.F> features() {
        List<Features.F> f = new ArrayList<>();
        f.add(new Features.F("light", Heykel.BULB, "Işık", "Light", () -> Bulb.configured(this), this::openLightPanel));
        f.add(new Features.F("dim", Heykel.BRIGHT, "Ekran", "Screen", () -> true, this::openDimPanel));
        f.add(new Features.F("sleep", Heykel.MOON, "Uyku", "Sleep", () -> true, this::openSleepPanel));
        f.add(new Features.F("alarm", Heykel.ALARM, "Alarm", "Alarm", () -> true, this::openAlarmPanel));
        f.add(new Features.F("today", Heykel.SUNCLOUD, "Bugün", "Today", () -> true, this::openTodayPanel));
        f.add(new Features.F("tube", Heykel.SCREEN_PLAY, "Oynatıcı", "Player", () -> true, this::openTubePanel));
        f.add(new Features.F("power", Heykel.POWER, "Güç", "Power", () -> true, this::openPowerPanel));
        f.add(new Features.F("zapla", Heykel.RESUME, "Devam et", "Continue", () -> CastLink.installed(this) || WatchNext.available(this), this::openZaplaPanel));
        f.add(new Features.F("timer_kids", Heykel.ALARM, "Süreli izleme", "Timed watching", () -> true, this::openTimedWatching));
        f.add(new Features.F("guest", Heykel.HOUSE, "Misafir modu", "Guest mode", () -> true, this::openGuest));
        f.add(new Features.F("notifs", Heykel.MENU, "Bildirimler", "Notifications", () -> prefs.getBoolean(app.sedir.home.Settings.NOTIF_HOME, false), this::openNotifs));
        f.add(new Features.F("widgets", Heykel.GRID, "Widget'lar", "Widgets", () -> true, this::openWidgets));
        f.add(new Features.F("patterns", Heykel.EQ, "Görüntü testi", "Picture test", () -> true, this::openPatterns));
        f.add(new Features.F("inputs", Heykel.FULL, "Girişler", "Inputs", () -> TvInputs.any(this), this::openInputs));
        f.add(new Features.F("cast", Heykel.CAST, "Chromecast", "Chromecast", this::castInstalled, this::toggleCast));
        f.add(new Features.F("clean", Heykel.CLEAN, "Bakım", "Upkeep", () -> true, this::openMaintPanel));
        f.add(new Features.F("wall", Heykel.WALL, "Arka plan", "Background", () -> true, this::openWallPanel));
        f.add(new Features.F("apps", Heykel.GRID, "Uygulamalar", "Apps", () -> true, this::openDrawer));
        f.add(new Features.F("settings", Heykel.GEAR, "Ayarlar", "Settings", () -> true, this::openSettings));
        return f;
    }

    private SetupWizard setup;

    private void openSetup() {
        if (panelOpen()) return;
        int saved = prefs.getInt("wall", -1);
        boolean personal = hasCustom();
        if (saved < -1 || (saved >= Walls.COUNT && !(saved == CUSTOM_INDEX && personal))) saved = -1;
        setup = new SetupWizard(this, new SetupDraft(savedThemeIndex(), saved), personal);
        main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        root.addView(setup, new FrameLayout.LayoutParams(-1, -1));
        setup.render();
        clearUnderSetup();
    }

    /**
     * Home-screen cards that would sit under the setup card (the weather card on the right) fade out while setup
     * is open, so two cards never overlap; full-screen layers such as the wallpaper stay, the preview needs them.
     */
    private final java.util.List<View> underSetup = new java.util.ArrayList<>();

    /** How much of a view (0..1) lies under the card. */
    private static float covered(android.graphics.Rect v, android.graphics.Rect card) {
        android.graphics.Rect x = new android.graphics.Rect();
        if (!x.setIntersect(v, card) || v.isEmpty()) return 0f;
        return (float) x.width() * x.height() / ((float) v.width() * v.height());
    }

    private void clearUnderSetup() {
        if (setup == null) return;
        setup.post(() -> {
            if (setup == null) return;
            View sheet = setup.sheet();
            android.graphics.Rect card = new android.graphics.Rect();
            sheet.getGlobalVisibleRect(card);
            if (card.isEmpty()) return;
            android.graphics.Rect r = new android.graphics.Rect();
            for (int i = 0; i < main.getChildCount(); i++) {
                View v = main.getChildAt(i);
                if (v.getVisibility() != View.VISIBLE) continue;
                if (v.getWidth() >= main.getWidth() * 0.9f || v.getHeight() >= main.getHeight() * 0.9f) continue;
                if (v.getAlpha() > 0f && v.getGlobalVisibleRect(r) && covered(r, card) >= 0.25f) {   // mostly under the card, not a wide row grazing it
                    v.setTag(R.id.sedir_under_setup, v.getAlpha());
                    underSetup.add(v);
                    v.animate().alpha(0f).setDuration(180).start();
                }
            }
        });
    }

    void setupPreview(int theme, int wall) {
        if (setup == null) return;
        previewWall = wall;
        if (theme != shownTheme) {
            Ui.applyPack(this, ThemePacks.all(this).get(theme));
            rebuildAll();
            setup.bringToFront();
            clearUnderSetup();
        } else showWallpaper(true);
    }

    void finishSetup(SetupDraft draft, boolean save) {
        if (setup == null) return;
        SharedPreferences.Editor edit = prefs.edit().putBoolean(SetupDraft.DONE, true).putLong(HomeReminder.AT, System.currentTimeMillis());
        if (save) {
            edit.putString("theme_id", ThemePacks.all(this).get(draft.theme).id);
            edit.putInt("wall", draft.wall);
        }
        edit.apply();
        root.removeView(setup);
        setup = null;
        for (View v : underSetup) {   // back as they were (a rebuilt screen has new views and needs nothing)
            Object a = v.getTag(R.id.sedir_under_setup);
            v.animate().alpha(a instanceof Float ? (Float) a : 1f).setDuration(180).start();
        }
        underSetup.clear();
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        previewWall = -2;
        int selected = savedThemeIndex();
        if (selected != shownTheme) {
            Ui.applyPack(this, ThemePacks.all(this).get(selected));
            rebuildAll();
        } else showWallpaper(true);
        focusBack();
    }

    private static final int SETTINGS_REQUEST = 460;
    private void openSettings() {
        startActivityForResult(new Intent(this, SettingsActivity.class), SETTINGS_REQUEST);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQ_WIDGET_BIND || request == REQ_WIDGET_CONF) { widgetResult(request, result); return; }
        if (request != SETTINGS_REQUEST || result != RESULT_OK || data == null) return;
        String action = data.getStringExtra("action");
        ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (data.getBooleanExtra("pinsChanged", false)) rebuildAll();
            if ("media".equals(action)) { openMusicPanel(); return; }
            if ("setup".equals(action)) { openSetup(); return; }
            if ("theme".equals(action)) { openPicker(); return; }
            if ("studio".equals(action)) { openStudioEditor(); return; }
            for (Features.F f : features()) {
                if (f.id.equals(action) && f.available.getAsBoolean()) { f.open.run(); break; }
            }
        });
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU && !panelOpen() && drawer.getVisibility() != View.VISIBLE) {
            openSettings();
            return true;
        }
        return super.onKeyUp(code, e);
    }

    // ---------------------------------------------------------------- the theme's own background
    private String shownPackKey = "";

    private void showPackWallpaper(boolean fade) {
        final ThemePack p = Ui.pack;
        if (effectsHost != null) effectsHost.bind(p, screenW, screenH, bg);
        final ThemePack.Background b = p.bg;
        String media = null;
        if (b.type.equals("video")) {
            media = b.poster;
            try {
                java.util.List<java.io.File> clips = new java.util.ArrayList<>();
                clips.add(ThemePacks.file(this, p, ThemePacks.bestVideo(this, p, b.file)));
                for (String extra : b.files) clips.add(ThemePacks.file(this, p, ThemePacks.bestVideo(this, p, extra)));
                loopWall.playPack(clips, b, screenW, screenH);
            }
            catch (Exception e) { android.util.Log.w("SedirHome", "theme video", e); loopWall.stop(); }
            wallName.setText("");
        } else {
            loopWall.stop();
            if (b.type.equals("photos")) {
                Calendar c = Calendar.getInstance();
                int slot = c.get(Calendar.DAY_OF_YEAR) * 5 + c.get(Calendar.HOUR_OF_DAY) / 2;
                media = b.files.get(slot % b.files.size());
            }
            wallName.setText(photoCredit(media));
        }
        final String m = media;
        final String key = p.id + "|" + m + "|" + b.focusX + b.focusY + b.scale + b.cropBottom + b.dim;
        if (key.equals(shownPackKey)) return;
        shownPackKey = key;
        shownWall = -3;
        final boolean animate = fade;
        final int w = screenW + 2 * Ui.px(40), h = screenH + 2 * Ui.px(40);
        runBg(() -> {
            final Bitmap bmp = renderPack(p, m, w, h);
            final Bitmap blurred = Glass.makeBlur(bmp);
            postUi(() -> {
                if (!key.equals(shownPackKey)) { bmp.recycle(); return; }
                Glass.setBlur(blurred, Ui.px(40), w);
                final ImageView back = wallFront == wallA ? wallB : wallA;
                final ImageView front = wallFront;
                final Bitmap old = frontBitmap;
                front.animate().cancel();
                back.animate().cancel();
                back.setImageBitmap(bmp);
                frontBitmap = bmp;
                wallFront = back;
                if (!animate) {
                    back.setAlpha(1f);
                    front.setAlpha(0f);
                    front.setImageDrawable(null);
                    if (old != null) old.recycle();
                    return;
                }
                back.animate().alpha(1f).setDuration(290).start();
                front.animate().alpha(0f).setDuration(290).withEndAction(() -> {
                    front.setImageDrawable(null);
                    if (old != null && old != frontBitmap) old.recycle();
                }).start();
            });
        });
    }

    /** Credit line for a shared wallpaper (media/walls/wNN.jpg); empty for a theme's own media. */
    private static String photoCredit(String media) {
        if (media == null || !media.startsWith("media/walls/w")) return "";
        String f = media.substring("media/walls/".length());
        for (int i = 0; i < Walls.COUNT; i++) if (f.equals(Walls.FILES[i])) return Walls.NAMES[i] + "   ·   " + Walls.CREDITS[i];
        return "";
    }

    /** The theme background as one bitmap: colour (or gradient), the media placed by focus/scale, cropBottom, dim. */
    private Bitmap renderPack(ThemePack p, String media, int w, int h) {
        ThemePack.Background b = p.bg;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        paint.setShader(new android.graphics.LinearGradient(0, 0, 0, h, b.colorA, b.colorB, android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        int pad = (w - screenW) / 2;
        if (media != null) {
            Bitmap src = null;
            try { src = decodeForScreen(p, media, w, h); }
            catch (Exception e) { android.util.Log.w("SedirHome", "theme image " + media, e); }
            if (src != null) {
                float[] r = Skeletons.place(screenW, screenH, src.getWidth(), src.getHeight(), b);
                c.drawBitmap(src, null, new android.graphics.RectF(r[0] + pad, r[1] + pad, r[0] + pad + r[2], r[1] + pad + r[3]), paint);
                if (b.cropBottom > 0) {
                    float cut = r[1] + pad + r[3] * (1 - b.cropBottom), edge = r[3] * .06f;
                    paint.setShader(new android.graphics.LinearGradient(0, cut - edge, 0, cut, b.colorA & 0x00FFFFFF, b.colorA, android.graphics.Shader.TileMode.CLAMP));
                    c.drawRect(0, cut - edge, w, cut, paint);
                    paint.setShader(null);
                    paint.setColor(b.colorA);
                    c.drawRect(0, cut, w, h, paint);
                }
                src.recycle();
            }
        }
        if (b.dim > 0) c.drawColor(Math.round(b.dim * 255) << 24);
        return out;
    }

    /**
     * A theme picture decoded for this screen: 4K art is halved while decoding (exactly 2:1, no blur) when the screen is
     * 1080p, so a 2 GB box never holds a 33 MB bitmap; the drawing pass then filters it down to the last pixel.
     */
    private Bitmap decodeForScreen(ThemePack p, String media, int w, int h) throws java.io.IOException {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (java.io.InputStream in = ThemePacks.open(this, p, media)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= w * .9f && o.outHeight / (o.inSampleSize * 2) >= h * .9f) o.inSampleSize *= 2;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (java.io.InputStream in = ThemePacks.open(this, p, media)) { return android.graphics.BitmapFactory.decodeStream(in, null, o); }
        catch (OutOfMemoryError e) {
            o.inSampleSize *= 2;
            try (java.io.InputStream in = ThemePacks.open(this, p, media)) { return android.graphics.BitmapFactory.decodeStream(in, null, o); }
        }
    }

    private void openMusicPanel() {
        startActivity(new Intent(this, MediaActivity.class));
    }

    /** Tema değişince her şeyi yeniden kur (etkinlik yeniden başlamaz). */
    private void rebuildAll() {
        buildMain();
        rebuildShelf(true);
        if (resumed) hub.start();
        tick();
        updateMeters();
        showWallpaper(true);
    }



    private TextView makeClock(float size, android.graphics.Typeface tf) {
        hours = Ui.text(this, tf, size, Ui.INK);
        hours.setSingleLine(true);
        hours.setLetterSpacing(-.03f);
        int pad = Ui.px(size * .06f);   // değişken yazı tipinde son rakam kırpılmasın
        hours.setPadding(pad, 0, pad, 0);
        return hours;
    }

    private TextView makeDate(float size, float spacing) {
        date = Ui.text(this, Ui.sans500, size, Ui.INK);
        date.setSingleLine(true);
        date.setLetterSpacing(spacing);
        return date;
    }


    private TextView caps(String text) {
        TextView l = Ui.text(this, Ui.head, 14, (Ui.ACCENT & 0x00FFFFFF) | 0xD9000000);   // bölüm etiketi: temanın vurgu rengi
        l.setText(text);
        l.setLetterSpacing(.2f);
        l.setSingleLine(true);
        return l;
    }





    // ================================================================== yeni yerleşimler (v17)
    private MonthView monthView;
    private final List<Object[]> devices = new ArrayList<>();   // {TextView durum, Supplier<String>}











    private void refreshDevices() {
        for (Object[] d : devices) {
            try {
                @SuppressWarnings("unchecked") java.util.function.Supplier<String> f = (java.util.function.Supplier<String>) d[1];
                ((TextView) d[0]).setText(f.get());
            } catch (Exception ignored) { }
        }
        if (monthView != null) monthView.refresh();
        updateBoard();
    }




    // ================================================================== v19: Afiş · Terminal · Braun
    private TextView statusLine;          // Terminal / Braun: odaklanan tuşun adı (ipucu yerine)
    private String statusPrefix = "";
    private BraunClock braunClock;
    private TextView[] termRates;
    private TextView termTicker;
    private int termKey, termGroup;

    private String alarmShort() {
        long at = prefs.getLong("alarm_next_at", 0);
        return at <= System.currentTimeMillis() ? L.t("Kurulu değil", "Not set") : new java.text.SimpleDateFormat("EEEE HH:mm", L.locale()).format(new java.util.Date(at));
    }

    /** adb testi (tuş göndermeden odak görüntüsü): --es focus dock:N | card:N | music | at:X,Y */
    private void testFocus(String f) {
        try {
            if (f.equals("music") && music != null) { music.focusTarget().requestFocus(); return; }
            if (f.startsWith("at:")) {   // at:X,Y = the focusable nearest to that screen point (any theme)
                String[] xy = f.substring(3).split(",");
                lastFocusAt = new int[]{Integer.parseInt(xy[0].trim()), Integer.parseInt(xy[1].trim())};
                lastFocusPkg = null;
                restoreFocus();
                return;
            }
            int n = Integer.parseInt(f.substring(f.indexOf(':') + 1));
            if (f.startsWith("card") && shelf != null && n < shelf.getChildCount()) shelf.getChildAt(n).requestFocus();
            if (f.startsWith("card") && !modApps.isEmpty() && n < modApps.size()) modApps.get(n).requestFocus();
            if (f.startsWith("dock") && !modKeys.isEmpty() && n < modKeys.size()) { modKeys.get(n).requestFocus(); return; }
            if (f.startsWith("dock") && dock != null) {
                int k = 0;
                for (int i = 0; i < dock.getChildCount(); i++) if (dock.getChildAt(i).isFocusable() && k++ == n) { dock.getChildAt(i).requestFocus(); return; }
                // Braun: düğmeler satırlara bölündü; ilk satırda yoksa sonraki satırlara bak
                ViewGroup p = (ViewGroup) dock.getParent();
                for (int r = 0; p != null && r < p.getChildCount(); r++) {
                    View row = p.getChildAt(r);
                    if (row == dock || !(row instanceof LinearLayout)) continue;
                    LinearLayout lr = (LinearLayout) row;
                    for (int i = 0; i < lr.getChildCount(); i++) if (lr.getChildAt(i).isFocusable() && k++ == n) { lr.getChildAt(i).requestFocus(); return; }
                }
            }
        } catch (Exception ignored) { }
    }


    private TextView vitTitle, vitSub;

    private void setStatus(String s) { if (statusLine != null) statusLine.setText(statusPrefix + (Ui.theme.layout == Theme.TERMINAL ? s.toUpperCase(L.locale()) : s)); }





    private static String asciiBar(float f, int n) {
        int k = Math.round(Math.max(0, Math.min(1, f)) * n);
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < n; i++) b.append(i < k ? '█' : '░');
        return b.append(']').toString();
    }






    /** Braun ibreli saat: 60 çentik, siyah akrep/yelkovan, sarı saniye ibresi. Saniyede bir çizilir. */
    private final class BraunClock extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        BraunClock() { super(MainActivity.this); }
        @Override protected void onDraw(Canvas c) {
            float R = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF171716);
            c.drawCircle(cx, cy, R, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.px(2));
            p.setColor(0xFF3A3A36);
            c.drawCircle(cx, cy, R - Ui.px(2), p);
            p.setColor(0xFFD8D5CE);
            p.setStrokeCap(Paint.Cap.BUTT);
            for (int i = 0; i < 60; i++) {
                double a = Math.toRadians(i * 6);
                boolean big = i % 5 == 0;
                float r1 = R - Ui.px(14), r2 = R - Ui.px(big ? 46 : 28);
                p.setStrokeWidth(Ui.px(big ? 6 : 2));
                c.drawLine(cx + (float) Math.sin(a) * r1, cy - (float) Math.cos(a) * r1, cx + (float) Math.sin(a) * r2, cy - (float) Math.cos(a) * r2, p);
            }
            Calendar k = Calendar.getInstance();
            float h = k.get(Calendar.HOUR) + k.get(Calendar.MINUTE) / 60f, m = k.get(Calendar.MINUTE) + k.get(Calendar.SECOND) / 60f, s = k.get(Calendar.SECOND);
            p.setStrokeCap(Paint.Cap.ROUND);
            hand(c, cx, cy, h * 30, R * .55f, 0, Ui.px(14), 0xFFEDEBE6);
            hand(c, cx, cy, m * 6, R * .82f, 0, Ui.px(9), 0xFFEDEBE6);
            hand(c, cx, cy, s * 6, R * .86f, R * .16f, Ui.px(3), 0xFFF2B705);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFF2B705);
            c.drawCircle(cx, cy, Ui.px(10), p);
        }
        private void hand(Canvas c, float cx, float cy, float deg, float len, float tail, float w, int col) {
            double a = Math.toRadians(deg);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w);
            p.setColor(col);
            c.drawLine(cx - (float) Math.sin(a) * tail, cy + (float) Math.cos(a) * tail, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
        }
    }

    /** Braun VU ölçeri: krem kadran, yay, çentikler (son ikisi turuncu), turuncu ibre, altta ad ve yüzde. */
    private final class Vu extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String name;
        private final boolean lowBad;
        private float v;
        Vu(String name, boolean lowBad) { super(MainActivity.this); this.name = name; this.lowBad = lowBad; }
        void set(float f) { if (Math.abs(f - v) > .004f) { v = f; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF171716);
            c.drawRoundRect(0, 0, w, h, Ui.px(16), Ui.px(16), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1, Ui.px(1)));
            p.setColor(0xFF34342F);
            c.drawRoundRect(0, 0, w, h, Ui.px(16), Ui.px(16), p);
            float cx = w / 2f, cy = h * 1.02f, R = Math.min(w * .42f, h * .78f);
            p.setColor(0xFFB8B5AE);
            p.setStrokeWidth(Ui.px(1.5f));
            c.drawArc(cx - R, cy - R, cx + R, cy + R, -140, 100, false, p);
            for (int i = 0; i <= 10; i++) {
                double a = Math.toRadians(-50 + 10 * i);
                boolean warn = lowBad ? i < 2 : i > 8;
                p.setColor(warn ? 0xFFFF6A13 : 0xFFB8B5AE);
                p.setStrokeWidth(Ui.px(i % 5 == 0 ? 3 : 2));
                float r2 = R - Ui.px(i % 5 == 0 ? 20 : 12);
                c.drawLine(cx + (float) Math.sin(a) * R, cy - (float) Math.cos(a) * R, cx + (float) Math.sin(a) * r2, cy - (float) Math.cos(a) * r2, p);
            }
            double a = Math.toRadians(-50 + 100 * Math.max(0, Math.min(1, v)));
            p.setColor(0xFFFF6A13);
            p.setStrokeWidth(Ui.px(3));
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(cx, cy, cx + (float) Math.sin(a) * (R + Ui.px(4)), cy - (float) Math.cos(a) * (R + Ui.px(4)), p);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Ui.sans600);
            p.setTextSize(Ui.px(14));
            p.setLetterSpacing(.2f);
            p.setColor(0xFF8F8B82);
            p.setTextAlign(Paint.Align.LEFT);
            c.drawText(name, Ui.px(18), h - Ui.px(18), p);
            p.setLetterSpacing(0f);
            p.setTypeface(Ui.head);
            p.setTextSize(Ui.px(22));
            p.setColor(0xFFEDEBE6);
            p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(Math.round(v * 100) + "%", w - Ui.px(18), h - Ui.px(16), p);
        }
    }











    // ---------------------------------------------------------------- Pano: karakter hücreli kalkış panosu
    private Flap boardClock;
    private final List<Flap> boardRows = new ArrayList<>();
    private double[] boardRates;

    private void updateBoard() {
        if (boardRows.size() < 6) return;
        String w = weatherText.isEmpty() ? "--" : (wxTemp() + " " + wxDesc().split("·")[0].trim());
        boardRows.get(0).set(w.toUpperCase(L.locale()));
        boardRows.get(1).set(boardRates != null ? String.format(L.locale(), "%.4f", boardRates[0]) : "...");
        boardRows.get(2).set(boardRates != null ? String.format(L.locale(), "%.4f", boardRates[1]) : "...");
        try {
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            getSystemService(android.app.ActivityManager.class).getMemoryInfo(mi);
            boardRows.get(3).set("%" + Math.round(100f * (mi.totalMem - mi.availMem) / mi.totalMem) + L.t(" DOLU", " FULL"));
            android.os.StatFs fs = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            boardRows.get(4).set("%" + Math.round(100f * (fs.getTotalBytes() - fs.getAvailableBytes()) / fs.getTotalBytes()) + L.t(" DOLU", " FULL"));
        } catch (Exception ignored) { }
        boardRows.get(5).set(alarmShort().toUpperCase(L.locale()));
    }

    /** Kalkış panosu satırı: her karakter kendi koyu hücresinde, ortasında ince ayırma çizgisi. */
    private final class Flap extends View {
        private final int n, cellH, color;
        private String text = "";
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG), mid = new Paint();
        Flap(int n, int cellH, int color) {
            super(MainActivity.this);
            this.n = n;
            this.cellH = cellH;
            this.color = color;
            bg.setColor(0xFF1B1A18);
            mid.setColor(0xFF050505);
            ink.setTypeface(Ui.clockBold);
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setTextSize(cellH * .66f);
            ink.setColor(color);
        }
        void set(String t) { if (!t.equals(text)) { text = t; invalidate(); } }
        @Override protected void onMeasure(int w, int h) {
            int cw = Math.round(cellH * .64f), gap = Math.max(2, cellH / 14);
            setMeasuredDimension(n * cw + (n - 1) * gap, cellH);
        }
        @Override protected void onDraw(Canvas c) {
            int cw = Math.round(cellH * .64f), gap = Math.max(2, cellH / 14);
            float r = cellH * .08f;
            Paint.FontMetrics fm = ink.getFontMetrics();
            float base = cellH / 2f - (fm.ascent + fm.descent) / 2f;
            for (int i = 0; i < n; i++) {
                float x = i * (cw + gap);
                c.drawRoundRect(x, 0, x + cw, cellH, r, r, bg);
                if (i < text.length()) c.drawText(String.valueOf(text.charAt(i)), x + cw / 2f, base, ink);
                c.drawRect(x, cellH / 2f - 1, x + cw, cellH / 2f + 1, mid);
            }
        }
    }


    // ---------------------------------------------------------------- tema verileri
    private String wxTemp() { int d = weatherText.indexOf('°'); return d > 0 ? weatherText.substring(0, d + 1).trim() : ""; }

    private String wxDesc() { int d = weatherText.indexOf('°'); return d > 0 ? weatherText.substring(d + 1).trim() : weatherText; }

    private void updateWeatherTile() {
        if (wxBig == null || weatherText.isEmpty()) return;
        wxBig.setText(wxTemp());
        wxSmall.setText(wxDesc().replace(" · ", "\n"));
    }

    private void onRates(double[] r) {
        if (r != null && r[0] > 0 && !boardRows.isEmpty()) { boardRates = r; updateBoard(); }
        if (termRates != null && r != null && r[0] > 0) {
            for (int i = 0; i < 3 && i < r.length; i++) termRates[i].setText(String.format(L.locale(), "%.4f", r[i]));
            termTicker.setText(String.format(L.locale(), "USD/TRY %.2f     EUR/TRY %.2f     GBP/TRY %.2f", r[0], r[1], r[2]));
        }
        if (ratesBox != null && r != null && r[0] > 0)
            ratesBox.setText(String.format(L.locale(), "USD   %.2f\nEUR   %.2f\nGBP   %.2f", r[0], r[1], r[2]));
    }


    // ---------------------------------------------------------------- 11 Cam (Apple TV tarzı)
    private TextView camName, konName, konTitle, konSub;





    // ---------------------------------------------------------------- haber görünümleri (Cam listesi, Konsol kartları, okuma paneli)
    private TextView heroSum;
    private CamNews camNews;
    private KonCards konCards;
    private LinearLayout readerPanel;

    private static String ago(Hub.News n) { return Hub.ago(System.currentTimeMillis() - n.time); }

    /** Küçük görsel: yuvarlatılmış köşe, gelene kadar kategori renginde koyu zemin. */
    private ImageView thumb(float radius, int cat) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        android.graphics.drawable.GradientDrawable ph = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{(Ui.CAT[cat] & 0x00FFFFFF) | 0x66000000, 0x660C0E16});
        ph.setCornerRadius(Ui.px(radius));
        iv.setBackground(ph);
        final int r = Ui.px(radius);
        iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
        });
        iv.setClipToOutline(true);
        return iv;
    }

    /** Cam: buzlu cam "Gündem" paneli — segmentli kategori seçici + görselli 4 haber. ◀▶ kategori, ▲▼ haber, OK oku. */
    private final class CamNews extends LinearLayout {
        private final TextView[] segs = new TextView[4];
        private final LinearLayout[] rows = new LinearLayout[4];
        private final ImageView[] thumbs = new ImageView[4];
        private final TextView[] titles = new TextView[4], metas = new TextView[4];
        private final View[] dots = new View[4];
        private List<List<Hub.News>> sets;
        private int cat, sel;
        private final android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        private final Runnable rotate = new Runnable() {
            @Override public void run() { if (!hasFocus() && sets != null) { cat = (cat + 1) % 4; fill(true); } postDelayed(this, 15000); }
        };

        CamNews() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            setPadding(Ui.px(26), Ui.px(24), Ui.px(26), Ui.px(20));
            setBackground(new Glass(this, Ui.px(36), 0x33FFFFFF, 0x0FFFFFFF, 0x59FFFFFF));
            ring.setCornerRadius(Ui.px(36));
            ring.setColor(0);
            setForeground(ring);
            setFocusable(true);
            LinearLayout head = new LinearLayout(MainActivity.this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView h = Ui.text(MainActivity.this, Ui.sans600, 24, Ui.INK);
            h.setText(L.t("Gündem", "News"));
            head.addView(h, new LayoutParams(0, -2, 1f));
            LinearLayout seg = new LinearLayout(MainActivity.this);
            seg.setPadding(Ui.px(4), Ui.px(4), Ui.px(4), Ui.px(4));
            seg.setBackground(Ui.rounded(999, 0x40000000, 0));
            String[] sn = {L.t("Genel", "Top"), L.t("İç", "Politics"), L.t("Dış", "World"), L.t("Teknoloji", "Tech")};
            for (int i = 0; i < 4; i++) {
                segs[i] = Ui.text(MainActivity.this, Ui.sans500, 16, Ui.INK);
                segs[i].setText(sn[i]);
                segs[i].setPadding(Ui.px(15), Ui.px(7), Ui.px(15), Ui.px(8));
                seg.addView(segs[i]);
            }
            head.addView(seg);
            addView(head);
            for (int i = 0; i < 4; i++) {
                LinearLayout r = new LinearLayout(MainActivity.this);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(Ui.px(12), Ui.px(10), Ui.px(12), Ui.px(10));
                thumbs[i] = thumb(16, 0);
                thumbs[i].setElevation(Ui.px(4));
                r.addView(thumbs[i], new LayoutParams(Ui.px(104), Ui.px(76)));
                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(VERTICAL);
                titles[i] = Ui.text(MainActivity.this, Ui.sans600, 19, Ui.INK);
                titles[i].setMaxLines(2);
                titles[i].setEllipsize(TextUtils.TruncateAt.END);
                titles[i].setLineSpacing(0, 1.05f);
                col.addView(titles[i]);
                LinearLayout meta = new LinearLayout(MainActivity.this);
                meta.setGravity(Gravity.CENTER_VERTICAL);
                dots[i] = new View(MainActivity.this);
                meta.addView(dots[i], new LayoutParams(Ui.px(14), Ui.px(14)));
                metas[i] = Ui.text(MainActivity.this, Ui.sans500, 15, 0xA6FFFFFF);
                metas[i].setSingleLine(true);
                LayoutParams mp = new LayoutParams(-2, -2);
                mp.leftMargin = Ui.px(8);
                meta.addView(metas[i], mp);
                LayoutParams mlp = new LayoutParams(-2, -2);
                mlp.topMargin = Ui.px(6);
                col.addView(meta, mlp);
                LayoutParams cp = new LayoutParams(0, -2, 1f);
                cp.leftMargin = Ui.px(18);
                r.addView(col, cp);
                rows[i] = r;
                LayoutParams rp = new LayoutParams(-1, 0, 1f);
                rp.topMargin = Ui.px(i == 0 ? 14 : 4);
                addView(r, rp);
            }
            Hub.News dummy = null;
            fill(false);
            setOnFocusChangeListener((v, has) -> { ring.setStroke(has ? Ui.px(3) : 0, 0xFFFFFFFF); highlight(); });
            setOnKeyListener((v, code, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
                switch (code) {
                    case KeyEvent.KEYCODE_DPAD_LEFT: if (cat == 0) return false; cat--; sel = 0; fill(true); return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: if (cat < 3) { cat++; sel = 0; fill(true); } return true;
                    case KeyEvent.KEYCODE_DPAD_UP: if (sel > 0) { sel--; highlight(); } return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        if (sel < 3) { sel++; highlight(); return true; }
                        if (lastCard != null && lastCard.getParent() != null) { lastCard.requestFocus(); return true; }
                        return false;
                    case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: {
                        List<Hub.News> l = sets == null ? null : sets.get(cat);
                        if (l != null && sel < l.size()) openReader(l.get(sel), cat);
                        return true;
                    }
                }
                return false;
            });
            postDelayed(rotate, 15000);
        }

        void setSets(List<List<Hub.News>> s) { sets = s; fill(false); }

        private void highlight() {
            boolean f = hasFocus() || isFocused();
            for (int i = 0; i < 4; i++) rows[i].setBackground(f && i == sel ? Ui.rounded(22, 0x29FFFFFF, 0) : null);
        }

        private void fill(boolean fade) {
            for (int i = 0; i < 4; i++) {
                boolean on = i == cat;
                segs[i].setBackground(on ? Ui.rounded(999, 0xF2FFFFFF, 0) : null);
                segs[i].setTextColor(on ? 0xFF111216 : 0xCCFFFFFF);
                segs[i].setShadowLayer(0, 0, 0, 0);
            }
            List<Hub.News> l = sets == null ? null : sets.get(cat);
            for (int i = 0; i < 4; i++) {
                Hub.News n = l != null && i < l.size() ? l.get(i) : null;
                rows[i].setVisibility(n == null && l != null ? INVISIBLE : VISIBLE);
                titles[i].setText(n == null ? (l == null ? L.t("Gündem yükleniyor…", "Loading the news…") : "") : n.title);
                metas[i].setText(n == null ? "" : n.source + "  ·  " + ago(n));
                dots[i].setBackground(Ui.rounded(4, Ui.CAT[cat], 0));
                ((android.graphics.drawable.GradientDrawable) thumbs[i].getBackground()).setColors(new int[]{(Ui.CAT[cat] & 0x00FFFFFF) | 0x66000000, 0x660C0E16});
                Thumbs.load(n, thumbs[i], Ui.px(208));
            }
            highlight();
            if (fade) { setAlpha(.6f); animate().alpha(1f).setDuration(260).start(); }
        }

        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(rotate); }
    }

    /** Konsol: görselli haber kartları (kategori başına bir kart, en önemli haber; 15 sn'de bir sıradakine geçer). */
    private final class KonCards extends LinearLayout {
        private final ImageView[] imgs = new ImageView[4];
        private final TextView[] metas = new TextView[4], titles = new TextView[4];
        private final int[] idx = new int[4];
        private List<List<Hub.News>> sets;
        private final String[] badge = {L.t("SON DAKİKA", "BREAKING"), L.t("İÇ POLİTİKA", "POLITICS"), L.t("DIŞ POLİTİKA", "WORLD"), L.t("TEKNOLOJİ · YZ", "TECH · AI")};
        private final Runnable rotate = new Runnable() {
            @Override public void run() {
                if (sets != null) for (int i = 0; i < 4; i++) if (!getChildAt(i).hasFocus() && !getChildAt(i).isFocused()) { idx[i]++; show(i, true); }
                postDelayed(this, 15000);
            }
        };

        KonCards() {
            super(MainActivity.this);
            setClipChildren(false);
            setClipToPadding(false);
            for (int i = 0; i < 4; i++) {
                final int k = i;
                FrameLayout card = new FrameLayout(MainActivity.this);
                card.setFocusable(true);
                card.setClickable(true);
                final int r = Ui.px(20);
                card.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
                });
                card.setClipToOutline(true);
                card.setElevation(Ui.px(10));
                imgs[i] = thumb(0, i);
                card.addView(imgs[i], new FrameLayout.LayoutParams(-1, -1));
                View shade = new View(MainActivity.this);
                shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[]{0xEB000000, 0x8C000000, 0x14000000}));
                card.addView(shade, new FrameLayout.LayoutParams(-1, -1));
                TextView b = Ui.text(MainActivity.this, Ui.sans800, 12, 0xFFFFFFFF);
                b.setShadowLayer(0, 0, 0, 0);
                b.setText(badge[i]);
                b.setLetterSpacing(.08f);
                b.setPadding(Ui.px(10), Ui.px(5), Ui.px(10), Ui.px(5));
                b.setBackground(Ui.rounded(8, new int[]{0xFFFF3B30, 0xFF2D5BFF, 0xFF0B3D91, 0xFF7C3AED}[i], 0));
                FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
                bl.leftMargin = bl.topMargin = Ui.px(14);
                card.addView(b, bl);
                LinearLayout tx = new LinearLayout(MainActivity.this);
                tx.setOrientation(VERTICAL);
                metas[i] = Ui.text(MainActivity.this, Ui.sans800, 13, 0xB3FFFFFF);
                metas[i].setLetterSpacing(.1f);
                metas[i].setSingleLine(true);
                tx.addView(metas[i]);
                titles[i] = Ui.text(MainActivity.this, Ui.sans700, 19, 0xFFFFFFFF);
                titles[i].setMaxLines(2);
                titles[i].setEllipsize(TextUtils.TruncateAt.END);
                titles[i].setLineSpacing(0, 1.05f);
                LayoutParams tl = new LayoutParams(-1, -2);
                tl.topMargin = Ui.px(4);
                tx.addView(titles[i], tl);
                FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
                xl.leftMargin = xl.rightMargin = Ui.px(18);
                xl.bottomMargin = Ui.px(14);
                card.addView(tx, xl);
                final android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
                ring.setCornerRadius(r);
                ring.setColor(0);
                card.setForeground(ring);
                card.setOnFocusChangeListener((v, has) -> {
                    ring.setStroke(has ? Ui.px(4) : 0, 0xFFFFFFFF);
                    v.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).translationZ(has ? Ui.px(24) : 0).setDuration(200).start();
                });
                card.setOnClickListener(v -> { Hub.News n = cur(k); if (n != null) openReader(n, k); });
                card.setOnKeyListener((v, code, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (code == KeyEvent.KEYCODE_DPAD_UP) { if (lastCard != null && lastCard.getParent() != null) lastCard.requestFocus(); else focusFirstCard(); return true; }
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                        View t = lastDock != null && lastDock.isAttachedToWindow() ? lastDock : (dock != null ? dock.getChildAt(0) : null);
                        if (t != null) t.requestFocus();
                        return true;
                    }
                    return false;
                });
                LayoutParams lp = new LayoutParams(Ui.px(340), Ui.px(164));
                if (i > 0) lp.leftMargin = Ui.px(20);
                addView(card, lp);
                show(i, false);
            }
            postDelayed(rotate, 15000);
        }

        private Hub.News cur(int i) {
            List<Hub.News> l = sets == null ? null : sets.get(i);
            if (l == null || l.isEmpty()) return null;
            return l.get(idx[i] % Math.min(l.size(), 5));
        }

        void setSets(List<List<Hub.News>> s) { sets = s; for (int i = 0; i < 4; i++) show(i, false); }

        private void show(int i, boolean fade) {
            Hub.News n = cur(i);
            metas[i].setText(n == null ? "" : (n.source + "  ·  " + ago(n)).toUpperCase(L.locale()));
            titles[i].setText(n == null ? L.t("Gündem yükleniyor…", "Loading the news…") : n.title);
            Thumbs.load(n, imgs[i], Ui.px(340));
            if (fade) { View c = getChildAt(i); c.setAlpha(.5f); c.animate().alpha(1f).setDuration(400).start(); }
        }

        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(rotate); }
    }

    /** Okuma paneli: başlık, özet, kaynak. Geri ile kapanır. */
    private void openReader(Hub.News n, int cat) {
        if (readerPanel != null) closeReader();
        readerPanel = new LinearLayout(this);
        readerPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(readerPanel);
        readerPanel.setPadding(Ui.px(56), Ui.px(44), Ui.px(56), Ui.px(40));
        readerPanel.setFocusable(true);
        TextView c = Ui.text(this, Ui.sans600, 16, Ui.CAT[cat]);
        c.setText(Hub.NAMES[cat]);
        c.setLetterSpacing(.2f);
        readerPanel.addView(c);
        if (n.img != null || n.link != null) {
            ImageView iv = thumb(22, cat);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-1, Ui.px(300));
            il.topMargin = Ui.px(20);
            readerPanel.addView(iv, il);
            Thumbs.load(n, iv, Ui.px(980));
        }
        TextView t = Ui.text(this, Ui.sans600, 40, Ui.INK);
        t.setText(n.title);
        t.setLineSpacing(0, 1.05f);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = Ui.px(22);
        readerPanel.addView(t, tl);
        TextView sm = Ui.text(this, Ui.sans500, 24, 0xD9FFFFFF);
        sm.setText(n.summary != null ? n.summary : L.t("Bu haber için kaynakta özet yok.", "The source has no summary for this story."));
        sm.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = Ui.px(16);
        readerPanel.addView(sm, sl);
        TextView src = Ui.text(this, Ui.sans500, 18, 0x99FFFFFF);
        src.setText(n.source + "  ·  " + ago(n) + L.t("        Geri ile kapat", "        Back to close"));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(26);
        readerPanel.addView(src, rl);
        presentPanel(readerPanel, new FrameLayout.LayoutParams(Ui.px(1100), -2, Gravity.CENTER), null);
        readerPanel.requestFocus();
    }

    private void closeReader() {
        if (readerPanel == null) return;
        root.removeView(readerPanel);
        readerPanel = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (lastCard != null && lastCard.getParent() != null) lastCard.requestFocus(); else focusFirstCard();
        flushDeferredShelf();
    }


    // ---------------------------------------------------------------- 14 Nokta (Nothing tarzı)
    private Dots noktaClock;
    private NoktaNews noktaNews;
    private TextView noktaStatus;

    private static final java.util.HashMap<Character, String[]> DOTFONT = new java.util.HashMap<>();
    static {
        String[][] g = {
                {"0", "01110", "10001", "10011", "10101", "11001", "10001", "01110"}, {"1", "00100", "01100", "00100", "00100", "00100", "00100", "01110"},
                {"2", "01110", "10001", "00001", "00010", "00100", "01000", "11111"}, {"3", "11110", "00001", "00001", "01110", "00001", "00001", "11110"},
                {"4", "00010", "00110", "01010", "10010", "11111", "00010", "00010"}, {"5", "11111", "10000", "11110", "00001", "00001", "10001", "01110"},
                {"6", "00110", "01000", "10000", "11110", "10001", "10001", "01110"}, {"7", "11111", "00001", "00010", "00100", "01000", "01000", "01000"},
                {"8", "01110", "10001", "10001", "01110", "10001", "10001", "01110"}, {"9", "01110", "10001", "10001", "01111", "00001", "00010", "01100"},
                {":", "0", "0", "1", "0", "1", "0", "0"}, {"%", "11001", "11010", "00010", "00100", "01000", "01011", "10011"}};
        for (String[] r : g) DOTFONT.put(r[0].charAt(0), java.util.Arrays.copyOfRange(r, 1, 8));
    }

    /** Nokta matris yazı (5x7): saat ve gösterge değerleri. İki nokta üst üste kırmızı ve yanıp söner. */
    private final class Dots extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), colon = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final float d, gap;
        private String text = "";
        private boolean dim;

        Dots(float dotPx, float gapPx) {
            super(MainActivity.this);
            d = dotPx;
            gap = gapPx;
            on.setColor(0xFFFFFFFF);
            off.setColor(0xFF171717);
            colon.setColor(0xFFD71921);
        }

        void set(String t, boolean dimColon) {
            if (t.equals(text) && dim == dimColon) return;
            boolean resize = t.length() != text.length();
            text = t;
            dim = dimColon;
            if (resize) requestLayout();
            invalidate();
        }

        private float widthFor(String t) {
            float p = d + gap, w = 0;
            for (int i = 0; i < t.length(); i++) { String[] g = DOTFONT.get(t.charAt(i)); w += ((g == null ? 2 : g[0].length()) + 1) * p; }
            return Math.max(0, w - p - gap + d);
        }

        @Override protected void onMeasure(int ws, int hs) {
            setMeasuredDimension(Math.round(widthFor(text)) + 2, Math.round(7 * (d + gap) - gap) + 2);
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float p = d + gap, x = 0, r = d / 2f;
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                String[] g = DOTFONT.get(ch);
                if (g == null) { x += 3 * p; continue; }
                int w = g[0].length();
                for (int row = 0; row < 7; row++)
                    for (int col = 0; col < w; col++) {
                        boolean lit = g[row].charAt(col) == '1';
                        if (!lit || (ch == ':' && dim)) continue;   // gerçek LED gibi: yanmayan nokta görünmez
                        android.graphics.Paint pt = ch == ':' ? colon : on;
                        c.drawCircle(x + col * p + r + 1, row * p + r + 1, r, pt);
                    }
                x += (w + 1) * p;
            }
        }
    }

    /** Nokta çubuk gösterge: iki sıra nokta, doluluk kadar beyaz. */
    private final class DotBar extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int n;
        private float f = -1;

        DotBar(int n) { super(MainActivity.this); this.n = n; on.setColor(0xFFFFFFFF); off.setColor(0xFF151515); }

        void set(float v) { if (Math.abs(v - f) < .01f) return; f = v; invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float p = getWidth() / (float) n, r = Math.min(p * .33f, getHeight() / 4.4f);
            int lit = Math.round(Math.max(0, f) * n);
            for (int row = 0; row < 2; row++)
                for (int i = 0; i < n; i++) c.drawCircle(i * p + p / 2f, getHeight() * (row == 0 ? .27f : .73f), r, i < lit ? on : off);
        }
    }

    /** Nokta Wi‑Fi çubukları: yükselen yuvarlak uçlu çubuklar. */
    private final class NBars extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1;

        NBars() { super(MainActivity.this); on.setColor(0xFFFFFFFF); off.setColor(0xFF151515); }

        void set(float v) { if (Math.abs(v - f) < .01f) return; f = v; invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            int n = 10;
            float p = getWidth() / (float) n, bw = p * .52f, H = getHeight();
            int lit = Math.round(Math.max(0, f) * n);
            for (int i = 0; i < n; i++) {
                float h = H * (.12f + .88f * i / (n - 1));
                rf.set(i * p, H - h, i * p + bw, H);
                c.drawRoundRect(rf, bw / 2, bw / 2, i < lit ? on : off);
            }
        }
    }



    /** Nokta: Gündem kutusu — siyah-beyaz manşet fotoğrafı + 3 haber; ◀▶ kategori, ▲▼ haber, OK oku. */
    private final class NoktaNews extends LinearLayout {
        private final TextView cats;
        private final ImageView photo;
        private final LinearLayout[] rows = new LinearLayout[3];
        private final TextView[] titles = new TextView[3], metas = new TextView[3];
        private final View[] bullets = new View[3];
        private List<List<Hub.News>> sets;
        private int cat, sel;
        private final android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        private final Runnable rotate = new Runnable() {
            @Override public void run() { if (!hasFocus() && !isFocused() && sets != null) { cat = (cat + 1) % 4; fill(); } postDelayed(this, 15000); }
        };

        NoktaNews() {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            setBackground(Ui.rounded(30, 0xFF0E0E0E, 0xFF232323));
            setPadding(Ui.px(28), Ui.px(26), Ui.px(28), Ui.px(18));
            ring.setCornerRadius(Ui.px(30));
            ring.setColor(0);
            setForeground(ring);
            setFocusable(true);
            LinearLayout h = new LinearLayout(MainActivity.this);
            h.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = Ui.text(MainActivity.this, Ui.head, 14, 0xFF8A8A8A);
            t.setShadowLayer(0, 0, 0, 0);
            t.setText(L.t("GÜNDEM", "NEWS"));
            t.setLetterSpacing(.16f);
            h.addView(t, new LayoutParams(0, -2, 1f));
            cats = Ui.text(MainActivity.this, Ui.head, 14, 0xFF8A8A8A);
            cats.setShadowLayer(0, 0, 0, 0);
            cats.setLetterSpacing(.16f);
            h.addView(cats);
            addView(h);
            FrameLayout ph = new FrameLayout(MainActivity.this);
            photo = thumb(20, 0);
            android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
            cm.setSaturation(0);
            android.graphics.ColorMatrix ct = new android.graphics.ColorMatrix(new float[]{1.15f, 0, 0, 0, -18, 0, 1.15f, 0, 0, -18, 0, 0, 1.15f, 0, -18, 0, 0, 0, 1, 0});
            cm.postConcat(ct);
            photo.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
            ((android.graphics.drawable.GradientDrawable) photo.getBackground()).setColors(new int[]{0xFF1A1A1A, 0xFF111111});
            ph.addView(photo, new FrameLayout.LayoutParams(-1, -1));
            TextView live = Ui.text(MainActivity.this, Ui.head, 12, 0xFFFFFFFF);
            live.setShadowLayer(0, 0, 0, 0);
            live.setText(L.t("SON DAKİKA", "BREAKING"));
            live.setLetterSpacing(.1f);
            live.setPadding(Ui.px(10), Ui.px(5), Ui.px(10), Ui.px(5));
            live.setBackground(Ui.rounded(999, 0xFFD71921, 0));
            FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            ll.leftMargin = ll.topMargin = Ui.px(16);
            ph.addView(live, ll);
            LayoutParams pl = new LayoutParams(-1, Ui.px(196));
            pl.topMargin = Ui.px(18);
            pl.bottomMargin = Ui.px(6);
            addView(ph, pl);
            for (int i = 0; i < 3; i++) {
                LinearLayout r = new LinearLayout(MainActivity.this);
                r.setPadding(Ui.px(8), Ui.px(11), Ui.px(8), Ui.px(9));
                bullets[i] = new View(MainActivity.this);
                bullets[i].setBackground(Ui.rounded(999, i == 0 ? 0xFFD71921 : 0xFFFFFFFF, 0));
                LayoutParams bl = new LayoutParams(Ui.px(10), Ui.px(10));
                bl.topMargin = Ui.px(9);
                r.addView(bullets[i], bl);
                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(VERTICAL);
                titles[i] = Ui.text(MainActivity.this, Ui.sans500, 19, 0xFFE8E8E8);
                titles[i].setShadowLayer(0, 0, 0, 0);
                titles[i].setMaxLines(1);
                titles[i].setEllipsize(TextUtils.TruncateAt.END);
                col.addView(titles[i]);
                metas[i] = Ui.text(MainActivity.this, Ui.head, 13, 0xFF6D6D6D);
                metas[i].setShadowLayer(0, 0, 0, 0);
                metas[i].setLetterSpacing(.12f);
                metas[i].setSingleLine(true);
                LayoutParams ml = new LayoutParams(-2, -2);
                ml.topMargin = Ui.px(5);
                col.addView(metas[i], ml);
                LayoutParams cl = new LayoutParams(0, -2, 1f);
                cl.leftMargin = Ui.px(16);
                r.addView(col, cl);
                rows[i] = r;
                addView(r, new LayoutParams(-1, -2));
            }
            fill();
            setOnFocusChangeListener((v, has) -> { ring.setStroke(has ? Ui.px(2) : 0, 0xFFFFFFFF); highlight(); });
            setOnKeyListener((v, code, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
                switch (code) {
                    case KeyEvent.KEYCODE_DPAD_LEFT: if (cat == 0) return false; cat--; sel = 0; fill(); return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: if (cat < 3) { cat++; sel = 0; fill(); } return true;
                    case KeyEvent.KEYCODE_DPAD_UP: if (sel > 0) { sel--; highlight(); } return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN: if (sel < 2) { sel++; highlight(); return true; } return false;
                    case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: {
                        List<Hub.News> l = sets == null ? null : sets.get(cat);
                        if (l != null && sel < l.size()) openReader(l.get(sel), cat);
                        return true;
                    }
                }
                return false;
            });
            postDelayed(rotate, 15000);
        }

        void setSets(List<List<Hub.News>> s) { sets = s; fill(); }

        private void highlight() {
            boolean f = hasFocus() || isFocused();
            for (int i = 0; i < 3; i++) rows[i].setBackground(f && i == sel ? Ui.rounded(16, 0xFF1C1C1C, 0) : null);
        }

        private void fill() {
            String[] n = {L.t("GENEL", "TOP"), L.t("İÇ", "POLITICS"), L.t("DIŞ", "WORLD"), L.t("TEKNO", "TECH")};
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            for (int i = 0; i < 4; i++) {
                if (i > 0) sb.append("  ·  ");
                int st = sb.length();
                sb.append(n[i]);
                if (i == cat) sb.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFFFFF), st, sb.length(), 0);
            }
            cats.setText(sb);
            List<Hub.News> l = sets == null ? null : sets.get(cat);
            Thumbs.load(l != null && !l.isEmpty() ? l.get(0) : null, photo, Ui.px(600));
            for (int i = 0; i < 3; i++) {
                Hub.News x = l != null && i < l.size() ? l.get(i) : null;
                titles[i].setText(x == null ? (l == null ? L.t("Gündem yükleniyor…", "Loading the news…") : "") : x.title);
                metas[i].setText(x == null ? "" : (x.source + "  ·  " + ago(x)).toUpperCase(L.locale()));
            }
            highlight();
        }

        @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(rotate); }
    }


    // ---------------------------------------------------------------- 13 Kokpit (lüks otomobil)
    private TextView kokDay, kokStatus;
    private RollClock kokClock;




    /** Odaklanan uygulama: Cam'de afişin altında adı, Konsol'da dev başlık ve açıklama. */
    private void cardFocused(Card card, AppItem a) {
        if (vitTitle != null && Ui.theme.layout == Theme.VITRIN && shelf != null) {   // cover-flow: kapaklar odak etrafında döner
            vitTitle.setText(a.label);
            vitSub.setText(a.subtitle);
            int idx = shelf.indexOfChild(card);
            for (int i = 0; i < shelf.getChildCount(); i++) {
                View c = shelf.getChildAt(i);
                int d = i - idx;
                c.setCameraDistance(Ui.px(4000));
                c.animate().rotationY(d < 0 ? 32f : d > 0 ? -32f : 0f).alpha(d == 0 ? 1f : Math.max(.35f, 1f - .22f * Math.abs(d)))
                        .setDuration(280).start();
            }
        }
        if (camName != null) {
            camName.setText(a.label);
            camName.post(() -> {
                int sx = shelfScroll != null ? shelfScroll.getScrollX() : 0;
                camName.setTranslationX(card.getLeft() - sx - Ui.px(96) + (Ui.px(300) - camName.getWidth()) / 2f);
            });
        }
        if (konTitle != null) {
            konName.setText(a.label);
            konTitle.setText(a.label.toUpperCase(L.locale()));
            konSub.setText(a.subtitle);
            konTitle.setAlpha(0f);
            konTitle.setTranslationX(-Ui.px(20));
            konTitle.animate().alpha(1f).translationX(0).setDuration(300).start();
        }
    }

    /** Kartlar teması: manşette önemli haberler sırayla (iç, dış, genel, teknoloji). */
    private void onNews(List<List<Hub.News>> sets) {
        if (camNews != null) camNews.setSets(sets);
        if (noktaNews != null) noktaNews.setSets(sets);
        if (konCards != null) konCards.setSets(sets);
        heroItems.clear();
        heroCats.clear();
        int[] order = {1, 2, 0, 3};
        for (int k = 0; k < 3; k++) for (int c : order) {
            List<Hub.News> l = sets.get(c);
            if (k < l.size()) { heroItems.add(l.get(k)); heroCats.add(c); }
        }
        heroIdx = 0;
        if (heroTitle != null && !heroItems.isEmpty()) {
            showHero(false);
            ui.removeCallbacks(heroRunnable);
            ui.postDelayed(heroRunnable, 12000);
        }
    }

    private final Runnable heroRunnable = new Runnable() {
        @Override public void run() {
            if (heroTitle == null || heroItems.isEmpty()) return;
            heroIdx = (heroIdx + 1) % heroItems.size();
            showHero(true);
            ui.postDelayed(this, 12000);
        }
    };

    private void showHero(boolean fade) {
        final Hub.News n = heroItems.get(heroIdx);
        final int c = heroCats.get(heroIdx);
        Runnable set = () -> {
            if (Ui.theme.layout != Theme.CAM) heroTag.setText(Hub.NAMES[c]);
            if (Ui.theme.layout == Theme.KOKPIT) heroTag.setTextColor(Ui.CAT[c]);
            else if (Ui.theme.layout == Theme.CAM) {
                android.text.SpannableString sp = new android.text.SpannableString("●  " + Hub.NAMES[c]);
                sp.setSpan(new android.text.style.ForegroundColorSpan(0xFFFF453A), 0, 1, 0);
                heroTag.setText(sp);
            } else heroTag.setBackground(Ui.rounded(999, Ui.CAT[c], 0));
            heroTitle.setText(n.title);
            heroSrc.setText(n.source + "  ·  " + Hub.ago(System.currentTimeMillis() - n.time));
            if (heroSum != null) heroSum.setText(n.summary != null ? n.summary : "");
        };
        if (!fade || heroBlock == null) { set.run(); return; }
        heroBlock.animate().alpha(0f).setDuration(400).withEndAction(() -> { set.run(); heroBlock.animate().alpha(1f).setDuration(500).start(); }).start();
    }

    private void updateGreet(int h) {
        if (greetBig == null) return;
        String a, b;
        boolean tr = L.tr();
        if (h < 6) { a = tr ? "İyi" : "Good"; b = tr ? "geceler." : "night."; }
        else if (h < 12) {
            String name = prefs.getString("owner_name", "").trim();
            a = tr ? "Günaydın," : "Good morning,"; b = name.isEmpty() ? (tr ? "hoş geldin." : "welcome.") : name + ".";
        }
        else if (h < 18) { a = tr ? "İyi" : "Good"; b = tr ? "günler." : "afternoon."; }
        else if (h < 22) { a = tr ? "İyi" : "Good"; b = tr ? "akşamlar." : "evening."; }
        else { a = tr ? "İyi" : "Good"; b = tr ? "geceler." : "night."; }
        android.text.SpannableString sp = new android.text.SpannableString(a + "\n" + b);
        sp.setSpan(new android.text.style.ForegroundColorSpan(Ui.ACCENT), a.length() + 1, sp.length(), 0);
        greetBig.setText(sp);
    }


    // ================================================================== ekranı kapatma zamanlayıcısı
    private LinearLayout sleepPanel;

    // ---------------------------------------------------------------- alarm paneli
    private LinearLayout alarmPanel, alarmList;

    private String alarmText() {
        long at = getSharedPreferences("home", MODE_PRIVATE).getLong("alarm_next_at", 0);
        if (at <= System.currentTimeMillis()) return L.t("Alarm · YouTube'da şarkı ya da canlı yayın", "Alarm · a song or live stream on YouTube");
        return "Alarm · " + new java.text.SimpleDateFormat("EEEE HH:mm", L.locale()).format(new java.util.Date(at));
    }

    private void openAlarmPanel() {
        if (alarmPanel != null) return;
        alarmPanel = new LinearLayout(this);
        alarmPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(alarmPanel);
        alarmPanel.setPadding(Ui.px(48), Ui.px(36), Ui.px(48), Ui.px(40));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, Ui.head, 32, Ui.INK);
        t.setText("Alarm");
        titles.addView(t);
        TextView d = Ui.text(this, Ui.sans500, 18, Ui.INK_DIM);
        d.setText(L.t("Saatinde TV açılır ve YouTube'da seçtiğiniz şarkı ya da canlı yayın başlar.", "At the set time the TV turns on and plays the song or live stream you chose on YouTube."));
        d.setLineSpacing(Ui.px(3), 1f);
        titles.addView(d);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        // the panel stays open under the new-alarm page; Back or saving returns here (onResume refreshes the list)
        View phone = alarmChip(L.t("Yeni alarm", "New alarm"), v -> startActivity(new Intent(this, SettingsActivity.class).putExtra("alarm", "new")));
        head.addView(phone);
        View close = alarmChip(L.t("Kapat", "Close"), v -> closeAlarmPanel());
        head.addView(close);
        alarmPanel.addView(head);
        alarmList = new LinearLayout(this);
        alarmList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
        ll.topMargin = Ui.px(20);
        alarmPanel.addView(alarmList, ll);
        fillAlarms();
        presentPanel(alarmPanel, new FrameLayout.LayoutParams(Ui.px(1300), -2, Gravity.CENTER), alarmList);
        (alarmList.getChildCount() > 0 && Alarms.all(this).size() > 0 ? alarmList : close).requestFocus();
    }

    private void fillAlarms() {
        alarmList.removeAllViews();
        List<Alarms.Alarm> list = Alarms.all(this);
        if (list.isEmpty()) { alarmList.addView(todayNote(L.t("Kurulu alarm yok.", "No alarms set."))); return; }
        for (Alarms.Alarm a : list) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.px(12), 0, Ui.px(12));
            row.setAlpha(a.enabled ? 1f : .45f);
            TextView tm = Ui.text(this, Ui.head, 46, Ui.INK);
            tm.setText(a.time());
            row.addView(tm, new LinearLayout.LayoutParams(Ui.px(170), -2));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView ti = Ui.text(this, Ui.sans600, 20, Ui.INK);
            ti.setText(a.title);
            ti.setSingleLine(true);
            ti.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(ti);
            TextView w = Ui.text(this, Ui.sans500, 16, Ui.INK_DIM);
            w.setText(a.daysText() + "   ·   " + L.t("ses", "volume") + " %" + a.volume + (a.fade ? L.t(" (yavaşça)", " (gently)") : "")
                    + (a.repeatText().isEmpty() ? "" : "   ·   " + a.repeatText()) + (a.enabled ? "" : L.t("   ·   kapalı", "   ·   off")));
            col.addView(w);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            final int id = a.id;
            final boolean on = a.enabled;
            row.addView(alarmChip(on ? L.t("Kapat", "Close") : L.t("Aç", "On"), v -> { Alarms.toggle(this, id, !on); fillAlarms(); refreshAlarmLabel(); }));
            row.addView(alarmChip(L.t("Şimdi dene", "Try now"), v -> { closeAlarmPanel(); Alarms.ring(this, a); }));
            row.addView(alarmChip(L.t("Sil", "Delete"), v -> { Alarms.remove(this, id); fillAlarms(); refreshAlarmLabel(); }));
            alarmList.addView(row);
        }
    }

    private TextView alarmLabel;

    private void refreshAlarmLabel() { if (alarmLabel != null) alarmLabel.setText(alarmText()); }

    private View alarmChip(String label, View.OnClickListener click) {
        View c = todayChip(label, click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeAlarmPanel(); return true; }
            return false;
        });
        ((LinearLayout.LayoutParams) c.getLayoutParams()).leftMargin = Ui.px(12);
        return c;
    }

    private void closeAlarmPanel() {
        if (alarmPanel == null) return;
        root.removeView(alarmPanel);
        alarmPanel = null;
        alarmList = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();
    }

    // ---------------------------------------------------------------- bakım paneli
    private LinearLayout maintPanel, maintApps;
    private TextView maintSpeed, maintWifi, maintRam, maintDisk;
    private View maintRamBar, maintDiskBar;

    private void openMaintPanel() {
        if (maintPanel != null) return;
        maintPanel = new LinearLayout(this);
        maintPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(maintPanel);
        maintPanel.setPadding(Ui.px(48), Ui.px(36), Ui.px(48), Ui.px(40));
        TextView t = Ui.text(this, Ui.head, 32, Ui.INK);
        t.setText(L.t("Bakım", "Maintenance"));
        maintPanel.addView(t);
        TextView sub = Ui.text(this, Ui.sans500, 18, Ui.INK_DIM);
        sub.setText(android.os.Build.MODEL + "   ·   Android " + android.os.Build.VERSION.RELEASE);
        maintPanel.addView(sub);

        LinearLayout cols = new LinearLayout(this);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.px(24);
        maintPanel.addView(cols, cl);

        LinearLayout left = todayCol(L.t("İNTERNET", "INTERNET"));
        maintSpeed = Ui.text(this, Ui.head, 40, Ui.INK);
        maintSpeed.setText("—");
        left.addView(maintSpeed);
        TextView sh = Ui.text(this, Ui.sans500, 16, Ui.INK_DIM);
        sh.setText(L.t("indirme hızı · \"Hız testi\" ile ölçülür", "download speed · measured with \"Speed test\""));
        left.addView(sh);
        TextView wh = caps("WI‑FI");
        wh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        left.addView(wh);
        maintWifi = Ui.text(this, Ui.sans600, 18, Ui.INK);
        maintWifi.setText(Maint.wifiText(this));
        left.addView(maintWifi);
        TextView rh = caps(L.t("BELLEK", "MEMORY"));
        rh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        left.addView(rh);
        maintRam = Ui.text(this, Ui.sans600, 18, Ui.INK);
        left.addView(maintRam);
        maintRamBar = maintBar(left);
        TextView dh = caps(L.t("DEPOLAMA", "STORAGE"));
        dh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        left.addView(dh);
        maintDisk = Ui.text(this, Ui.sans600, 18, Ui.INK);
        left.addView(maintDisk);
        maintDiskBar = maintBar(left);
        cols.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
        maintApps = null;
        if (AdbLocal.ON) {   // app sizes come from "dumpsys diskstats" over self-ADB, which the Play build leaves out
            cols.addView(todayGap());
            LinearLayout right = todayCol(L.t("EN ÇOK YER KAPLAYANLAR", "LARGEST APPS"));
            maintApps = new LinearLayout(this);
            maintApps.setOrientation(LinearLayout.VERTICAL);
            maintApps.addView(todayNote(L.t("Hesaplanıyor…", "Calculating…")));
            right.addView(maintApps);
            cols.addView(right, new LinearLayout.LayoutParams(0, -2, 1f));
        }

        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(28);
        maintPanel.addView(row, rl);
        View speed = maintChip(L.t("Hız testi", "Speed test"), v -> runSpeedTest());
        row.addView(speed);
        if (AdbLocal.ON) {   // both run shell commands through self-ADB, which the Play build leaves out
            row.addView(maintChip(L.t("Önbellekleri temizle", "Clear caches"), v -> trimCaches()));
            View ram = maintChip(cleaning ? L.t("Boşaltılıyor…", "Freeing…") : L.t("RAM boşalt", "Free up RAM"), v -> cleanRam());
            cleanLabel = (TextView) ram;   // cleanRam() reports progress and the result on this chip
            row.addView(ram);
        }
        row.addView(maintChip(L.t("Kapat", "Close"), v -> closeMaintPanel()));

        presentPanel(maintPanel, new FrameLayout.LayoutParams(Ui.px(AdbLocal.ON ? 1500 : 820), -2, Gravity.CENTER), null);
        speed.requestFocus();
        fillMaint();
    }

    private View maintBar(LinearLayout parent) {
        LinearLayout track = new LinearLayout(this);
        track.setBackground(Ui.rounded(4, 0x26FFFFFF, 0));
        View fill = new View(this);
        fill.setBackground(Ui.rounded(4, Ui.ACCENT, 0));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, 0f));
        track.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.px(8));
        lp.topMargin = Ui.px(10);
        lp.rightMargin = Ui.px(20);
        parent.addView(track, lp);
        return fill;
    }

    private static void setBar(View fill, float frac) {
        LinearLayout track = (LinearLayout) fill.getParent();
        ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = frac;
        ((LinearLayout.LayoutParams) track.getChildAt(1).getLayoutParams()).weight = 1f - frac;
        track.requestLayout();
    }

    private void fillMaint() {
        if (maintPanel == null) return;
        long[] r = Maint.ram(this), d = Maint.storage();
        maintRam.setText(Maint.size(r[0]) + " / " + Maint.size(r[1]) + L.t(" kullanılıyor   ·   ", " used   ·   ") + Maint.size(r[1] - r[0]) + L.t(" boş", " free"));
        setBar(maintRamBar, r[0] / (float) r[1]);
        maintDisk.setText(Maint.size(d[0]) + " / " + Maint.size(d[1]) + L.t(" dolu   ·   ", " used   ·   ") + Maint.size(d[1] - d[0]) + L.t(" boş", " free"));
        setBar(maintDiskBar, d[0] / (float) d[1]);
        maintWifi.setText(Maint.wifiText(this));
        if (maintApps != null) runBg(() -> {
            List<Maint.AppSize> list = Maint.apps(this, 7);
            postUi(() -> {
                if (maintPanel == null || maintApps == null) return;
                maintApps.removeAllViews();
                if (list.isEmpty()) maintApps.addView(todayNote(L.t("Uygulama boyutları okunamadı", "Couldn't read app sizes")));
                for (Maint.AppSize a : list) {
                    LinearLayout row = todayRow();
                    TextView n = Ui.text(this, Ui.sans600, 18, Ui.INK);
                    n.setText(a.label);
                    n.setSingleLine(true);
                    n.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
                    TextView c = Ui.text(this, Ui.sans500, 15, Ui.INK_DIM);
                    c.setText(a.cache > (5L << 20) ? L.t("önbellek ", "cache ") + Maint.size(a.cache) + "   " : "");
                    row.addView(c);
                    TextView s = Ui.text(this, Ui.sans700, 18, Ui.INK);
                    s.setText(Maint.size(a.total));
                    s.setGravity(Gravity.END);
                    row.addView(s, new LinearLayout.LayoutParams(Ui.px(110), -2));
                    maintApps.addView(row);
                }
            });
        });
    }

    private void runSpeedTest() {
        if (maintSpeed == null) return;
        maintSpeed.setText(L.t("Ölçülüyor…", "Measuring…"));
        runBg(() -> {
            double[] r = Maint.speedTest();
            postUi(() -> {
                if (maintSpeed == null) return;
                maintSpeed.setText(r == null ? L.t("Ölçülemedi", "Couldn't measure") : String.format(L.locale(), "%.0f Mbps  ·  %.0f ms", r[0], r[1]));
            });
        });
    }

    private void trimCaches() {
        Toast.makeText(this, L.t("Önbellekler temizleniyor…", "Clearing caches…"), Toast.LENGTH_SHORT).show();
        runBg(() -> {
            long freed = Maint.trimCaches(this);
            postUi(() -> {
                Toast.makeText(this, freed < 0 ? L.t("Temizlenemedi (TV'de hata ayıklama izni gerekebilir)", "Couldn't clear (the TV may need to allow debugging)") : Maint.size(freed) + L.t(" boşaldı", " freed"), Toast.LENGTH_LONG).show();
                fillMaint();
            });
        });
    }

    private View maintChip(String label, View.OnClickListener click) {
        View c = todayChip(label, click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeMaintPanel(); return true; }
            return false;
        });
        ((LinearLayout.LayoutParams) c.getLayoutParams()).rightMargin = Ui.px(12);
        c.setOnFocusChangeListener((v, has) -> {
            ((android.graphics.drawable.GradientDrawable) v.getBackground()).setColor(has ? Ui.FOCUS : Ui.CHIP);
            ((TextView) v).setTextColor(has ? Ui.DARK : Ui.INK);
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).setDuration(150).start();
        });
        return c;
    }

    private void closeMaintPanel() {
        if (maintPanel == null) return;
        root.removeView(maintPanel);
        maintPanel = null;
        maintSpeed = maintWifi = maintRam = maintDisk = null;
        cleanLabel = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();
    }

    // ---------------------------------------------------------------- "Bugün" paneli: piyasalar, Süper Lig, takvim
    // ================================================================== çocuk modu: süre doldu / yatma saati
    private View lockStopView;

    /** Says why the screen is going off, gives the parent a PIN key for thirty more minutes, then turns the screen off. */
    private void lockStop(String why) {
        if (Lock.stopReason(this) == null) return;
        if (lockStopView != null) { ui.removeCallbacks(lockSleep); ui.postDelayed(lockSleep, 20_000); return; }   // woken again: off again
        if (tube != null) tube.leaveHome();
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundColor(0xF2070708);
        v.setClickable(true);
        TextView t = Ui.text(this, Ui.head, 64, Ui.INK);
        t.setGravity(Gravity.CENTER);
        final boolean session = Lock.STOP_SESSION.equals(why);
        t.setText(session ? L.t("Süre doldu", "Time's up") : Lock.STOP_BED.equals(why) ? L.t("Uyku vakti", "Time for bed") : L.t("Bugünlük bu kadar", "That's all for today"));
        v.addView(t);
        TextView s = Ui.text(this, Ui.sans500, 26, Ui.INK_DIM);
        s.setGravity(Gravity.CENTER);
        s.setText(session ? L.t("Verilen izleme süresi bitti. Ekran birazdan kapanacak.", "The watching time you were given is over. The screen will turn off in a moment.")
                : Lock.STOP_BED.equals(why) ? L.t("Ekran birazdan kapanacak. İyi geceler!", "The screen will turn off in a moment. Good night!")
                : L.t("Bugünkü ekran süresi doldu. Ekran birazdan kapanacak.", "Today's screen time is up. The screen will turn off in a moment."));
        s.setPadding(0, Ui.px(18), 0, Ui.px(48));
        v.addView(s);
        View more = todayChip(session ? L.t("Ebeveyn: 15 dakika daha (PIN)", "Parent: 15 more minutes (PIN)") : L.t("Ebeveyn: 30 dakika daha (PIN)", "Parent: 30 more minutes (PIN)"),
                x -> Lock.ask(this, session ? L.t("15 dakika daha", "15 more minutes") : L.t("30 dakika daha", "30 more minutes"), () -> {
            if (session) Lock.extendSession(this, 15);
            else if (Lock.STOP_BED.equals(why)) Lock.passBedtime(this, 30); else Lock.addExtra(this, 30);
            closeLockStop();
        }, null));
        more.setOnKeyListener((x, code, e) -> code == KeyEvent.KEYCODE_BACK);   // Back does not dismiss it
        v.addView(more);
        if (session) {   // the parent takes the TV back: no more time limit
            View end = todayChip(L.t("Ebeveyn: süreyi bitir (PIN)", "Parent: end the timer (PIN)"), x -> Lock.ask(this, L.t("Süreyi bitir", "End the timer"), () -> {
                Lock.endSession(this);
                closeLockStop();
            }, null));
            end.setOnKeyListener((x, code, e) -> code == KeyEvent.KEYCODE_BACK);
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-2, -2);
            el.topMargin = Ui.px(16);
            v.addView(end, el);
        }
        lockStopView = v;
        root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);   // nothing behind it can be reached
        more.requestFocus();
        ui.postDelayed(lockSleep, 20_000);
    }

    private final Runnable lockSleep = () -> { if (lockStopView != null && Lock.stopReason(this) != null) Lock.sleep(this); };

    private void closeLockStop() {
        ui.removeCallbacks(lockSleep);
        if (lockStopView != null) root.removeView(lockStopView);
        lockStopView = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (tube != null) tube.backHome();
        focusBack();
    }

    // ================================================================== Güç menüsü
    private LinearLayout powerPanel;
    private boolean powerRestartArmed;

    /** The power menu: screen off, sleep timer, restart, and whether the box stays reachable while the TV is off. */
    private void openPowerPanel() {
        if (powerPanel != null) return;
        powerRestartArmed = false;
        powerPanel = new LinearLayout(this);
        powerPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(powerPanel);
        powerPanel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(this, Ui.head, 24, Ui.INK);
        t.setText(L.t("Güç", "Power"));
        powerPanel.addView(t);
        TextView sub = Ui.text(this, Ui.sans500, 17, Ui.INK_DIM);
        powerPanel.addView(sub);
        Runnable say = () -> sub.setText(Power.reachable(this)
                ? L.t("TV'yi kendi kumandasıyla kapatın: kutu uyanık ve ağda kalır. \"Ekranı kapat\" ikisini de uyutur.", "Switch the TV off with its own remote: the box stays awake and on the network. \"Screen off\" puts both to sleep.")
                : L.t("TV kapanınca kutu da uyur ve ağdan çıkar. Uzaktan erişim için aşağıdan açın.", "When the TV goes off the box sleeps too and leaves the network. Turn on remote access below."));
        say.run();
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(24);
        powerPanel.addView(row, rl);
        runBg(AdbLocal::probe);   // known by the time a chip is pressed
        View off = powerChip(row, L.t("Ekranı kapat", "Screen off"), v -> {
            if (!Power.canSleep()) { sleepHelp(); return; }
            closePowerPanel();
            ui.postDelayed(() -> Power.screenOff(this), 350);
        });
        powerChip(row, L.t("Uyku zamanlayıcı", "Sleep timer"), v -> { closePowerPanel(); openSleepPanel(); });
        if (AdbLocal.ON) powerChip(row, L.t("Yeniden başlat", "Restart"), v -> {
            if (Boolean.FALSE.equals(AdbLocal.lastProbe())) { adbHelp(); return; }
            TextView c = (TextView) v;
            if (!powerRestartArmed) { powerRestartArmed = true; c.setText(L.t("Emin misin? Yeniden bas", "Sure? Press again")); c.setTextColor(0xFFFF8A80); return; }
            c.setText(L.t("Yeniden başlıyor…", "Restarting…"));
            Power.restart(this);
        });
        if (AdbLocal.ON) powerChip(row, (Power.reachable(this) ? "✓  " : "") + L.t("Kapalıyken uzaktan erişim", "Remote access while off"), v -> {
            if (Boolean.FALSE.equals(AdbLocal.lastProbe())) { adbHelp(); return; }
            boolean on = !Power.reachable(this);
            prefs.edit().putBoolean(Power.PREF, on).apply();
            Power.apply(this);
            ((TextView) v).setText((on ? "✓  " : "") + L.t("Kapalıyken uzaktan erişim", "Remote access while off"));
            say.run();
        });
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pl.bottomMargin = Ui.px(190);
        presentPanel(powerPanel, pl, row);
        off.requestFocus();
    }

    /**
     * Screen off and the sleep timer need one of two things. The Home key helper is the plain one (two presses in
     * the TV's settings), so it comes first; network debugging is for those who already use it.
     */
    void sleepHelp() {
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Ekranı kapatmak için", "To turn the screen off"))
                .setMessage(android.os.Build.VERSION.SDK_INT >= 28
                        ? L.t("Sedir'in TV'yi uyutabilmesi için Home tuşu yardımcısını bir kez açın. Ekranı kapat, uyku zamanlayıcı ve çocuk kilidinin yatma saati bundan sonra hiçbir şey sormadan çalışır.",
                              "Turn on the Home key helper once, so Sedir can put the TV to sleep. Screen off, the sleep timer and the child lock's bedtime then work without asking anything.")
                        : AdbLocal.ON ? L.t("Bu TV'de ekranı kapatmak için kutunun ağ hata ayıklaması gerekiyor.", "On this TV, turning the screen off needs the box's network debugging.")
                        : L.t("Bu TV'nin Android sürümü ekranın uygulamadan kapatılmasına izin vermiyor. Kumandanın güç tuşunu kullanın.", "This TV's Android version doesn't let an app turn the screen off. Use the remote's power button."))
                .setPositiveButton(android.os.Build.VERSION.SDK_INT >= 28 ? L.t("Yardımcıyı aç", "Turn on the helper") : L.t("Tamam", "OK"), (d, w) -> {
                    if (android.os.Build.VERSION.SDK_INT >= 28) HomeRole.disclose(this);
                })
                .setNeutralButton(AdbLocal.ON ? L.t("Ağ hata ayıklama", "Network debugging") : null, AdbLocal.ON ? (d, w) -> adbHelp() : null)
                .show();
    }

    /** Advanced features only: ordinary use never needs this. */
    void adbHelp() {
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("İleri özellik", "Advanced feature"))
                .setMessage(L.t("Bu düğme kutunun ağ hata ayıklamasını kullanır. Sedir'in geri kalanı onsuz çalışır; açmanız gerekmez.\n\n"
                                + "Yine de açmak isterseniz: Ayarlar › Cihaz Tercihleri › Hakkında › Derleme'ye 7 kez basın. Sonra Geliştirici seçenekleri › USB hata ayıklama'yı açın. İlk kullanımda TV bir kez izin sorar; \"Her zaman izin ver\"i seçin.",
                        "This button uses the box's network debugging. The rest of Sedir works without it; you do not need to turn it on.\n\n"
                                + "If you still want it: Settings › Device Preferences › About › press Build 7 times. Then turn on Developer options › USB debugging. The first time, the TV asks once; choose \"Always allow\"."))
                .setPositiveButton(L.t("Tamam", "OK"), null)
                .show();
    }

    private View powerChip(LinearLayout row, String label, View.OnClickListener click) {
        TextView c = (TextView) todayChip(label, click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closePowerPanel(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
        if (row.getChildCount() > 0) lp.leftMargin = Ui.px(12);
        row.addView(c, lp);
        return c;
    }

    private void closePowerPanel() {
        if (powerPanel == null) return;
        root.removeView(powerPanel);
        powerPanel = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();
    }

    // ================================================================== Zapla: kaldığın yerden devam et
    private LinearLayout zaplaPanel;

    private static final int REQ_WATCH_NEXT = 41;

    /**
     * "Continue watching": half-watched shows and next episodes from every TV app that publishes them (Android's
     * Watch Next list, the one Google TV's own home shows) and from Zapla TV, newest first, as picture cards.
     * Reading other apps' list needs one permission; the shelf asks for it in place, with the reason.
     */
    private void openZaplaPanel() {
        if (zaplaPanel != null) return;
        zaplaPanel = new LinearLayout(this);
        zaplaPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(zaplaPanel);
        zaplaPanel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(this, Ui.head, 24, Ui.INK);
        t.setText(L.t("Kaldığın yerden devam et", "Continue watching"));
        zaplaPanel.addView(t);
        TextView sub = Ui.text(this, Ui.sans500, 17, Ui.INK_DIM);
        sub.setText(L.t("Uygulamalarda yarım kalanlar ve sıradaki bölümler", "Half-watched shows and next episodes from your apps"));
        zaplaPanel.addView(sub);
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(Ui.px(8), Ui.px(14), Ui.px(8), Ui.px(14));
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        scroll.addView(row);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Ui.px(1500), -2);
        sl.topMargin = Ui.px(12);
        zaplaPanel.addView(scroll, sl);
        LinearLayout foot = new LinearLayout(this);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2);
        fl.topMargin = Ui.px(10);
        zaplaPanel.addView(foot, fl);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pl.bottomMargin = Ui.px(150);
        presentPanel(zaplaPanel, pl, row);
        if (CastLink.installed(this) && Lock.shows(this, CastLink.PKG)) foot.addView(zaplaChip(L.t("Zapla TV'yi aç", "Open Zapla TV"), v -> { closeZaplaPanel(); launchPkg(CastLink.PKG, "Zapla TV"); }));
        View wait = shelfNote(L.t("Yükleniyor…", "Loading…"), null);
        row.addView(wait);
        wait.requestFocus();
        final boolean asked = WatchNext.allowed(this) || !WatchNext.available(this);
        runBg(() -> {
            List<WatchNext.Item> apps = WatchNext.read(this, 12);
            List<CastLink.Shelf> zapla = CastLink.installed(this) ? CastLink.shelf(this) : new ArrayList<>();
            List<Jellyfin.Item> jf = new ArrayList<>();
            String jfErr = null;
            if (Jellyfin.signedIn(this)) {
                try { jf = Jellyfin.resume(this, 12); }
                catch (SecurityException e) { jfErr = L.t("Jellyfin oturumu bitti; yeniden bağlanın", "Jellyfin signed you out; connect again"); }
                catch (Exception e) { jfErr = L.t("Jellyfin sunucusuna ulaşılamadı", "Couldn't reach the Jellyfin server"); }
                android.util.Log.i("SedirHome", "jellyfin resume: " + jf.size() + (jfErr != null ? " (" + jfErr + ")" : ""));
            }
            final List<Jellyfin.Item> jfItems = jf;
            final String jfNote = jfErr;
            List<Plex.Item> px = new ArrayList<>();
            String pxErr = null;
            if (Plex.on(this) && Plex.signedIn(this)) {
                try { px = Plex.onDeck(this, 12); }
                catch (SecurityException e) { pxErr = L.t("Plex oturumu bitti; yeniden bağlanın", "Plex signed you out; connect again"); }
                catch (Exception e) { pxErr = L.t("Plex sunucusuna ulaşılamadı", "Couldn't reach the Plex server"); }
                android.util.Log.i("SedirHome", "plex on deck: " + px.size() + (pxErr != null ? " (" + pxErr + ")" : ""));
            }
            List<Jellyfin.Item> em = new ArrayList<>();
            String emErr = null;
            if (Emby.signedIn(this)) {
                try { em = Emby.resume(this, 12); }
                catch (SecurityException e) { emErr = L.t("Emby oturumu bitti; yeniden bağlanın", "Emby signed you out; connect again"); }
                catch (Exception e) { emErr = L.t("Emby sunucusuna ulaşılamadı", "Couldn't reach the Emby server"); }
                android.util.Log.i("SedirHome", "emby resume: " + em.size() + (emErr != null ? " (" + emErr + ")" : ""));
            }
            final List<Jellyfin.Item> emItems = em;
            final String emNote = emErr;
            final List<Plex.Item> pxItems = px;
            final String pxNote = pxErr;
            postUi(() -> {
                if (zaplaPanel == null) return;
                row.removeAllViews();
                for (Jellyfin.Item j : jfItems) {
                    float p = j.progress();
                    row.addView(shelfCard(j.title, j.episode, Jellyfin.APP, j.art, null, p, p > 0 ? Jellyfin.left(j.pos, j.dur) : "Jellyfin", v -> openMediaApp(Jellyfin.APP, "Jellyfin")));
                }
                if (jfNote != null) row.addView(shelfNote(jfNote, null));
                for (Plex.Item x : pxItems) {
                    float p = x.progress();
                    row.addView(shelfCard(x.title, x.episode, Plex.APP, x.art, null, p, p > 0 ? Jellyfin.left(x.pos, x.dur) : "Plex", v -> openMediaApp(Plex.APP, "Plex")));
                }
                if (pxNote != null) row.addView(shelfNote(pxNote, null));
                for (Jellyfin.Item j : emItems) {
                    float p = j.progress();
                    row.addView(shelfCard(j.title, j.episode, Emby.APP, j.art, null, p, p > 0 ? Jellyfin.left(j.pos, j.dur) : "Emby", v -> openMediaApp(Emby.APP, "Emby")));
                }
                if (emNote != null) row.addView(shelfNote(emNote, null));
                if (Emby.server(this) != null && !Emby.signedIn(this))
                    row.addView(shelfNote(L.t("Emby'ye bağlan: Emby kullanıcı adınla bir kez giriş", "Connect to Emby: sign in once with your Emby user name"), v -> embyConnect()));
                if (Emby.signedIn(this) && foot.findViewWithTag("em_out") == null) {
                    View out = zaplaChip(L.t("Emby bağlantısını kes", "Disconnect Emby"), v -> { Emby.signOut(this); closeZaplaPanel(); openZaplaPanel(); });
                    out.setTag("em_out");
                    foot.addView(out);
                }
                if (Plex.on(this) && !Plex.signedIn(this))
                    row.addView(shelfNote(L.t("Plex'e bağlan: şifre yok, plex.tv/link'e TV'deki kodu girersin", "Connect to Plex: no password, you enter the TV's code at plex.tv/link"), v -> plexConnect()));
                if (Plex.signedIn(this) && Plex.on(this) && foot.findViewWithTag("px_out") == null) {
                    View out = zaplaChip(L.t("Plex bağlantısını kes", "Disconnect Plex"), v -> { Plex.signOut(this); closeZaplaPanel(); openZaplaPanel(); });
                    out.setTag("px_out");
                    foot.addView(out);
                }
                if (Jellyfin.server(this) != null && !Jellyfin.signedIn(this))
                    row.addView(shelfNote(L.t("Jellyfin'e bağlan: şifre yok, TV'de çıkan kodu onaylarsın", "Connect to Jellyfin: no password, you approve a code shown on the TV"), v -> jellyfinConnect()));
                if (Jellyfin.signedIn(this) && foot.findViewWithTag("jf_out") == null) {
                    View out = zaplaChip(L.t("Jellyfin bağlantısını kes", "Disconnect Jellyfin"), v -> { Jellyfin.signOut(this); closeZaplaPanel(); openZaplaPanel(); });
                    out.setTag("jf_out");
                    foot.addView(out);
                }
                if (!asked) row.addView(shelfNote(L.t("Diğer uygulamalarda yarım kalanları göster", "Show what's half-watched in your other apps"), v -> {
                    if (prefs.getBoolean("watch_next_asked", false) && !shouldShowRequestPermissionRationale(WatchNext.PERMISSION)) {
                        // Android stops asking after "Don't allow" twice: the switch is in Sedir's app settings
                        try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", getPackageName(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                        catch (Exception e) { say(null, L.t("Ayarlar › Uygulamalar › Sedir › İzinler", "Settings › Apps › Sedir › Permissions")); }
                        return;
                    }
                    prefs.edit().putBoolean("watch_next_asked", true).apply();
                    requestPermissions(new String[]{WatchNext.PERMISSION}, REQ_WATCH_NEXT);
                }));
                for (WatchNext.Item it : apps) {
                    if (!Lock.shows(this, it.pkg)) continue;   // guest mode: not even the titles of other apps
                    if (CastLink.PKG.equals(it.pkg) && !zapla.isEmpty()) continue;   // Zapla's own shelf below says more (exact position)
                    row.addView(shelfCard(it.title, it.episode, it.pkg, it.art, null, it.progress(), WatchNext.meta(it), v -> openWatchNext(it)));
                }
                for (int k = 0; k < Math.min(6, zapla.size()) && Lock.shows(this, CastLink.PKG); k++) {
                    CastLink.Shelf z = zapla.get(k);
                    float p = z.dur > 0 && z.pos > 0 ? Math.min(1f, (float) z.pos / z.dur) : -1f;
                    String meta = z.dur > 0 && z.pos > 0 ? L.t("kalan ", "") + CastLink.time(Math.max(0, z.dur - z.pos)) + L.t("", " left") : L.t("Sıradaki bölüm", "Next episode");
                    row.addView(shelfCard(z.show, z.episode, CastLink.PKG, null, z.art, p, meta, v -> { closeZaplaPanel(); CastLink.open(this, z.page, z.show); }));
                }
                if (row.getChildCount() == 0)
                    row.addView(shelfNote(L.t("Şimdilik yarım kalan bir şey yok. YouTube, Netflix gibi uygulamalarda izlediklerin burada çıkar.",
                            "Nothing half-watched yet. What you watch in apps such as YouTube and Netflix shows up here."), null));
                View first = row.getChildAt(0);
                if (first.isFocusable()) first.requestFocus(); else if (foot.getChildCount() > 0) foot.getChildAt(0).requestFocus(); else { first.setFocusable(true); first.requestFocus(); }
            });
        });
    }

    // ================================================================== Widget'lar
    private static final int WIDGET_HOST = 0x5ED1, REQ_WIDGET_BIND = 61, REQ_WIDGET_CONF = 62;
    private android.appwidget.AppWidgetHost widgetHost;
    private android.app.Dialog widgetDialog;
    private int widgetPending;

    /** A Studio theme's "Widget" layer: the first widget of the Widgets panel where the theme puts it. Not focusable. */
    private void addHomeWidget() {
        ThemePack.Studio s = Ui.pack.studio;
        if (s == null || !s.widgetShow) return;
        List<Integer> ids = WidgetIds.parse(prefs.getString(WidgetIds.PREF, ""));
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(this);
        android.appwidget.AppWidgetProviderInfo info = null;
        int id = 0;
        for (int i : ids) { info = mgr.getAppWidgetInfo(i); if (info != null) { id = i; break; } }
        View v;
        if (info == null) {   // nothing on the Widgets panel yet: a quiet frame that says where to add one
            TextView hint = Ui.text(this, Ui.sans500, 18, 0x99FFFFFF);
            hint.setText(L.t("Widget: kontrol merkezi › Widget'lar'dan ekleyin", "Widget: add one in the control centre › Widgets"));
            hint.setGravity(Gravity.CENTER);
            hint.setBackground(Ui.rounded(18, 0x22000000, 0x33FFFFFF));
            v = hint;
        } else {
            android.appwidget.AppWidgetHost host = widgetHost();
            host.startListening();
            android.appwidget.AppWidgetHostView hv = host.createView(getApplicationContext(), id, info);
            hv.setAppWidget(id, info);
            float dens = getResources().getDisplayMetrics().density;
            int wd = Math.round(Ui.px(s.widgetW) / dens), hd = Math.round(Ui.px(s.widgetH) / dens);
            hv.updateAppWidgetSize(null, wd, hd, wd, hd);
            hv.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            hv.setFocusable(false);
            v = hv;
        }
        v.setTag("home_widget");
        main.addView(v, box(s.widgetW, s.widgetH, Gravity.TOP | Gravity.START, Math.round(s.widgetX), Math.round(s.widgetY), 0, 0));
        android.util.Log.i("SedirHome", "home widget: " + (info == null ? "none yet" : id));
    }

    private android.appwidget.AppWidgetHost widgetHost() {
        if (widgetHost == null) widgetHost = new android.appwidget.AppWidgetHost(getApplicationContext(), WIDGET_HOST);
        return widgetHost;
    }

    /** Widgets from any installed app on a panel of their own: up to four, added and taken off with the remote. */
    private void openWidgets() {
        if (widgetDialog != null) widgetDialog.dismiss();
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(this);
        android.appwidget.AppWidgetHost host = widgetHost();
        host.startListening();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        panelBg(box);
        box.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(this, Ui.head, 24, Ui.INK);
        t.setText(L.t("Widget'lar", "Widgets"));
        box.addView(t);
        TextView sub = Ui.text(this, Ui.sans500, 17, Ui.INK_DIM);
        sub.setText(L.t("Uzun basınca kaldırırsın; Tamam widget'ın uygulamasını açar", "Long-press to take one off; OK opens the widget's app"));
        box.addView(sub);
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(20);
        box.addView(row, rl);
        List<Integer> ids = WidgetIds.parse(prefs.getString(WidgetIds.PREF, ""));
        int shown = 0;
        for (int id : ids) {
            android.appwidget.AppWidgetProviderInfo info = mgr.getAppWidgetInfo(id);
            if (info == null) { prefs.edit().putString(WidgetIds.PREF, WidgetIds.remove(prefs.getString(WidgetIds.PREF, ""), id)).apply(); continue; }   // its app was removed
            int w = ids.size() > 2 ? 400 : 560, h = 300;
            android.appwidget.AppWidgetHostView hv = host.createView(getApplicationContext(), id, info);
            hv.setAppWidget(id, info);
            float dens = getResources().getDisplayMetrics().density;
            int wd = Math.round(Ui.px(w) / dens), hd = Math.round(Ui.px(h) / dens);
            hv.updateAppWidgetSize(null, wd, hd, wd, hd);
            hv.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            FrameLayout frame = new FrameLayout(this);
            frame.setFocusable(true);
            frame.setClickable(true);
            frame.setPadding(Ui.px(6), Ui.px(6), Ui.px(6), Ui.px(6));
            frame.setBackground(Ui.rounded(18, 0x00000000, 0x00000000));
            frame.setOnFocusChangeListener((v, has) -> v.setBackground(Ui.rounded(18, 0x00000000, has ? 0xFFFFFFFF : 0x00000000)));
            frame.addView(hv, new FrameLayout.LayoutParams(-1, -1));
            final String pkg = info.provider.getPackageName();
            final String name = String.valueOf(info.loadLabel(getPackageManager()));
            frame.setContentDescription(name);
            frame.setOnClickListener(v -> {
                if (pkg.equals(getPackageName())) { widgetDialog.dismiss(); return; }
                widgetDialog.dismiss();
                launchPkg(pkg, appLabel(pkg));
            });
            frame.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(name)
                        .setItems(new String[]{L.t("Widget'ı kaldır", "Take the widget off")}, (d, which) -> {
                            host.deleteAppWidgetId(id);
                            prefs.edit().putString(WidgetIds.PREF, WidgetIds.remove(prefs.getString(WidgetIds.PREF, ""), id)).apply();
                            android.util.Log.i("SedirHome", "widget off: " + id);
                            openWidgets();
                        }).show();
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(w), Ui.px(h));
            if (row.getChildCount() > 0) lp.leftMargin = Ui.px(20);
            row.addView(frame, lp);
            shown++;
        }
        if (shown < WidgetIds.MAX) {
            TextView add = Ui.text(this, Ui.sans500, 20, Ui.INK);
            add.setText(shown == 0 ? L.t("+  Widget ekle\n\nSaat, hava, takvim gibi uygulamaların küçük pencereleri", "+  Add a widget\n\nSmall windows of apps such as a clock, weather or calendar") : L.t("+  Ekle", "+  Add"));
            add.setGravity(Gravity.CENTER);
            add.setFocusable(true);
            add.setClickable(true);
            add.setPadding(Ui.px(24), 0, Ui.px(24), 0);
            add.setBackground(Ui.rounded(18, 0x1FFFFFFF, 0x33FFFFFF));
            add.setOnFocusChangeListener((v, has) -> v.setBackground(Ui.rounded(18, has ? 0x40FFFFFF : 0x1FFFFFFF, has ? 0xFFFFFFFF : 0x33FFFFFF)));
            add.setOnClickListener(v -> pickWidget());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(shown == 0 ? 560 : 220), Ui.px(300));
            if (row.getChildCount() > 0) lp.leftMargin = Ui.px(20);
            row.addView(add, lp);
        }
        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        d.setContentView(wrap);
        d.setOnDismissListener(x -> {
            if (widgetDialog != d) return;
            widgetDialog = null;
            if (Ui.pack.studio != null && Ui.pack.studio.widgetShow) rebuildAll();   // the home screen's widget may have changed
        });
        widgetDialog = d;
        d.show();
        if (row.getChildCount() > 0) row.getChildAt(0).requestFocus();
        android.util.Log.i("SedirHome", "widgets: " + shown);
    }

    private void pickWidget() {
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(this);
        final List<android.appwidget.AppWidgetProviderInfo> all = new ArrayList<>();
        for (android.appwidget.AppWidgetProviderInfo i : mgr.getInstalledProviders())
            if (Lock.shows(this, i.provider.getPackageName())) all.add(i);
        if (all.isEmpty()) { say(null, L.t("Bu TV'de widget sunan bir uygulama yok", "No app on this TV offers a widget")); return; }
        java.text.Collator col = java.text.Collator.getInstance(L.locale());
        all.sort((a, b) -> col.compare(appLabel(a.provider.getPackageName()) + a.loadLabel(getPackageManager()), appLabel(b.provider.getPackageName()) + b.loadLabel(getPackageManager())));
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) {
            String app = appLabel(all.get(i).provider.getPackageName()), w = String.valueOf(all.get(i).loadLabel(getPackageManager()));
            names[i] = w.equals(app) ? app : app + " · " + w;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Hangi widget?", "Which widget?"))
                .setItems(names, (d, which) -> addWidget(all.get(which)))
                .show();
    }

    private void addWidget(android.appwidget.AppWidgetProviderInfo info) {
        int id = widgetHost().allocateAppWidgetId();
        widgetPending = id;
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(this);
        if (mgr.bindAppWidgetIdIfAllowed(id, info.provider)) { configureWidget(id); return; }
        // Android asks the user once whether Sedir may show this app's widgets; Google TV has no such screen
        Intent i = new Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
        if (getPackageManager().resolveActivity(i, 0) != null) {
            try { startActivityForResult(i, REQ_WIDGET_BIND); return; } catch (Exception ignored) { }
        }
        widgetHost().deleteAppWidgetId(id);   // only the id Sedir just took
        widgetPending = 0;
        widgetGrant(info);
    }

    /** No permission screen on this TV: the one-time grant goes through the TV's own debugging connection. */
    private void widgetGrant(android.appwidget.AppWidgetProviderInfo info) {
        final String cmd = "appwidget grantbind --package " + getPackageName();
        runBg(() -> {
            boolean adb = AdbLocal.probe();
            postUi(() -> {
                AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(L.t("Widget izni", "Widget permission"));
                if (adb) {
                    b.setMessage(L.t("Bu TV widget iznini kendisi sormuyor. Sedir izni TV'nin ağ hata ayıklama bağlantısıyla bir kez kendine verebilir; TV ekranında bir onay sorusu çıkabilir.",
                                    "This TV doesn't ask for the widget permission itself. Sedir can give it to itself once over the TV's network debugging; the TV may ask you to allow it."))
                            .setPositiveButton(L.t("İzni ver", "Grant it"), (d, w) -> runBg(() -> {
                                String err = null;
                                try { AdbLocal.shell(this, cmd, 5555); } catch (Exception e) { err = e.getMessage(); }
                                final String fail = err;
                                android.util.Log.i("SedirHome", "widget grant: " + (fail == null ? "ok" : fail));
                                postUi(() -> {
                                    if (fail != null) { say(null, fail); return; }
                                    addWidget(info);
                                });
                            }))
                            .setNegativeButton(L.t("Vazgeç", "Cancel"), null);
                } else {
                    b.setMessage(L.t("Bu TV widget iznini kendisi sormuyor. Bir kez, aynı ağdaki bir bilgisayardan şu komutu çalıştırın (TV'de Geliştirici seçenekleri › Ağ hata ayıklaması açık olmalı):\n\nadb shell ",
                                    "This TV doesn't ask for the widget permission itself. Run this once from a computer on the same network (Developer options › Network debugging on the TV):\n\nadb shell ") + cmd)
                            .setPositiveButton(L.t("Tamam", "OK"), null);
                }
                b.show();
            });
        });
    }

    private void configureWidget(int id) {
        android.appwidget.AppWidgetProviderInfo info = android.appwidget.AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
        if (info != null && info.configure != null) {
            try { widgetHost().startAppWidgetConfigureActivityForResult(this, id, 0, REQ_WIDGET_CONF, null); return; }
            catch (Exception e) { android.util.Log.i("SedirHome", "widget configure: " + e); }
        }
        widgetDone(id);
    }

    private void widgetDone(int id) {
        prefs.edit().putString(WidgetIds.PREF, WidgetIds.add(prefs.getString(WidgetIds.PREF, ""), id)).apply();
        widgetPending = 0;
        android.util.Log.i("SedirHome", "widget on: " + id);
        ui.post(this::openWidgets);
    }

    private void widgetResult(int request, int result) {
        int id = widgetPending;
        if (id == 0) return;
        if (result != RESULT_OK) { widgetHost().deleteAppWidgetId(id); widgetPending = 0; android.util.Log.i("SedirHome", "widget cancelled"); return; }   // only the id Sedir just took
        if (request == REQ_WIDGET_BIND) configureWidget(id); else widgetDone(id);
    }

    private void openMediaApp(String pkg, String name) {
        if (!Lock.allowed(this, pkg)) { Lock.ask(this, name + L.t(" kilitli.", " is locked."), () -> openMediaApp(pkg, name), null); return; }
        PackageManager pm = getPackageManager();
        if (pm.getLeanbackLaunchIntentForPackage(pkg) == null && pm.getLaunchIntentForPackage(pkg) == null) {
            say(null, L.t("Oynatmak için Play Store'dan " + name + " uygulamasını kurun", "Install the " + name + " app from the Play Store to play it"));
            return;
        }
        closeZaplaPanel();
        launchPkg(pkg, name);
    }

    /** Emby: user name and password once; the password goes to the server only and is not kept. */
    private void embyConnect() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.px(48), Ui.px(12), Ui.px(48), 0);
        final android.widget.EditText user = new android.widget.EditText(this);
        user.setSingleLine(true);
        user.setHint(L.t("Kullanıcı adı", "User name"));
        box.addView(user);
        final android.widget.EditText pass = new android.widget.EditText(this);
        pass.setSingleLine(true);
        pass.setHint(L.t("Şifre (boş olabilir)", "Password (may be empty)"));
        pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setTypeface(user.getTypeface());   // the password type would switch the hint to a monospace face
        user.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        pass.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        box.addView(pass);
        final AlertDialog[] dlg = new AlertDialog[1];
        pass.setOnEditorActionListener((v, action, e) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE || dlg[0] == null) return false;
            dlg[0].getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        dlg[0] = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Emby'ye bağlan", "Connect to Emby"))
                .setMessage(L.t("Şifre yalnızca Emby sunucunuza gider, Sedir saklamaz.", "The password goes only to your Emby server; Sedir doesn't keep it."))
                .setView(box)
                .setPositiveButton(L.t("Bağlan", "Connect"), (d, w) -> {
                    final String u = user.getText().toString().trim(), p = pass.getText().toString();
                    if (u.isEmpty()) return;
                    runBg(() -> {
                        String err = null;
                        try { Emby.signIn(this, u, p); }
                        catch (SecurityException e) { err = L.t("Kullanıcı adı ya da şifre yanlış", "Wrong user name or password"); }
                        catch (Exception e) { err = L.t("Emby sunucusuna ulaşılamadı", "Couldn't reach the Emby server"); }
                        final String fail = err;
                        android.util.Log.i("SedirHome", "emby sign-in: " + (fail == null ? "ok" : "failed"));
                        postUi(() -> {
                            if (fail != null) { say(null, fail); return; }
                            say(null, L.t("Emby bağlandı", "Emby connected"));
                            closeZaplaPanel();
                            openZaplaPanel();
                        });
                    });
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show();
        user.requestFocus();
    }

    /** plex.tv/link: the TV shows a short code, the user enters it where they are signed in to Plex. */
    private void plexConnect() {
        say(null, L.t("Plex'e bağlanılıyor…", "Connecting to Plex…"));
        runBg(() -> {
            Plex.Pin pin;
            try { pin = Plex.start(this); }
            catch (Exception e) {
                android.util.Log.i("SedirHome", "plex pin: " + e);
                postUi(() -> say(null, L.t("plex.tv'ye ulaşılamadı", "Couldn't reach plex.tv")));
                return;
            }
            final boolean[] open = {true};
            postUi(() -> {
                AlertDialog d = codeDialog(L.t("Plex'e bağlan", "Connect to Plex"),
                        L.t("Telefonda ya da bilgisayarda plex.tv/link adresini açın ve bu kodu girin", "Open plex.tv/link on a phone or computer and enter this code"),
                        pin.code, L.t("Onayı bekliyor… Kod yaklaşık 15 dakika geçerli.", "Waiting… The code lasts about 15 minutes."));
                d.setOnDismissListener(x -> open[0] = false);
                d.show();
                runBg(() -> {
                    String why = null;
                    for (int i = 0; i < 300 && open[0]; i++) {
                        try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
                        try {
                            if (Plex.finish(this, pin)) {
                                android.util.Log.i("SedirHome", "plex connected");
                                postUi(() -> { d.dismiss(); say(null, L.t("Plex bağlandı", "Plex connected")); closeZaplaPanel(); openZaplaPanel(); });
                                return;
                            }
                        } catch (IllegalStateException e) { why = L.t("Bu Plex hesabında bir sunucu bulunamadı", "No server found on this Plex account"); break; }
                        catch (Exception ignored) { }
                    }
                    final String w = why;
                    postUi(() -> { if (open[0]) { d.dismiss(); say(null, w != null ? w : L.t("Kodun süresi doldu", "The code ran out")); } });
                });
            });
        });
    }

    /** A sign-in code on the TV: one line of how, the code large, one line of what happens now. */
    private AlertDialog codeDialog(String title, String how, String code, String waiting) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.px(48), Ui.px(8), Ui.px(48), 0);
        TextView h = Ui.text(this, Ui.sans500, 20, 0xDDFFFFFF);
        h.setText(how);
        box.addView(h);
        TextView big = Ui.text(this, Ui.head, 64, 0xFFFFFFFF);
        big.setText(code.length() == 6 ? code.substring(0, 3) + " " + code.substring(3) : code);
        big.setLetterSpacing(0.12f);
        big.setContentDescription(code);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.topMargin = Ui.px(18);
        box.addView(big, bl);
        TextView w = Ui.text(this, Ui.sans500, 17, 0x99FFFFFF);
        w.setText(waiting);
        box.addView(w);
        return new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title).setView(box).setNegativeButton(L.t("Vazgeç", "Cancel"), null).create();
    }

    /** Quick Connect: show the server's code; the user approves it where they are signed in; no password on the TV. */
    private void jellyfinConnect() {
        say(null, L.t("Jellyfin'e bağlanılıyor…", "Connecting to Jellyfin…"));
        runBg(() -> {
            Jellyfin.Code code;
            try { code = Jellyfin.start(this); }
            catch (Exception e) {
                android.util.Log.i("SedirHome", "jellyfin quick connect: " + e);
                postUi(() -> new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("Jellyfin")
                        .setMessage(L.t("Sunucuya ulaşılamadı ya da Hızlı Bağlan kapalı. Adresi Ayarlar › Medya sunucusu'ndan kontrol edin; Hızlı Bağlan'ı Jellyfin'in Pano › Genel ayarlarından açabilirsiniz.",
                                "Couldn't reach the server, or Quick Connect is off. Check the address in Settings › Media server; Quick Connect is turned on in Jellyfin's Dashboard › General."))
                        .setPositiveButton(L.t("Tamam", "OK"), null).show());
                return;
            }
            final boolean[] open = {true};
            postUi(() -> {
                AlertDialog d = codeDialog(L.t("Jellyfin'e bağlan", "Connect to Jellyfin"),
                        L.t("Jellyfin'de oturumu açık bir telefon ya da bilgisayarda: Kullanıcı menüsü › Hızlı Bağlan › bu kodu girin",
                                "On a phone or computer signed in to Jellyfin: user menu › Quick Connect › enter this code"),
                        code.code, L.t("Onayı bekliyor… Kod yaklaşık 5 dakika geçerli.", "Waiting for approval… The code lasts about 5 minutes."));
                d.setOnDismissListener(x -> open[0] = false);
                d.show();
                runBg(() -> {
                    for (int i = 0; i < 100 && open[0]; i++) {   // the code lives about 5 minutes on the server
                        try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
                        try {
                            if (Jellyfin.finish(this, code)) {
                                android.util.Log.i("SedirHome", "jellyfin connected");
                                postUi(() -> { d.dismiss(); say(null, L.t("Jellyfin bağlandı", "Jellyfin connected")); closeZaplaPanel(); openZaplaPanel(); });
                                return;
                            }
                        } catch (Exception ignored) { }
                    }
                    postUi(() -> { if (open[0]) { d.dismiss(); say(null, L.t("Kodun süresi doldu", "The code ran out")); } });
                });
            });
        });
    }

    private void openWatchNext(WatchNext.Item it) {
        String label = appLabel(it.pkg);
        if (!Lock.allowed(this, it.pkg)) { Lock.ask(this, label + L.t(" kilitli.", " is locked."), () -> openWatchNext(it), null); return; }
        closeZaplaPanel();
        if (!WatchNext.open(this, it)) say(null, label + L.t(" açılamadı", " could not be opened"));
    }

    private String appLabel(String pkg) {
        return AppNames.label(AppNames.parse(prefs.getString(AppNames.PREF, "")), pkg, ownLabel(pkg));
    }

    /** The app's own label, whatever the user renamed it to. */
    private String ownLabel(String pkg) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return pkg; }
    }

    /** "Change icon": the app's banner, a letter badge in a colour, another app's icon, or back to its own. */
    private void changeIcon(String pkg, String shown) {
        final List<String> items = new ArrayList<>();
        final List<String> picks = new ArrayList<>();
        items.add(L.t("Kendi simgesi", "Its own icon")); picks.add(null);
        if (AppIcons.banner(this, pkg) != null) { items.add(L.t("Afişi (geniş görsel)", "Its banner (wide picture)")); picks.add(AppIcons.BANNER); }
        String[] colours = {L.t("Kırmızı", "Red"), L.t("Turuncu", "Orange"), L.t("Sarı", "Yellow"), L.t("Yeşil", "Green"), L.t("Mavi", "Blue"), L.t("Mor", "Purple"), L.t("Gri", "Grey")};
        String letter = AppIcons.letter(shown);
        for (int i = 0; i < colours.length; i++) { items.add(L.t("Harf rozeti \"", "Letter badge \"") + letter + "\" · " + colours[i]); picks.add(AppIcons.LETTER + i); }
        items.add(L.t("Başka bir uygulamanın simgesi…", "Another app's icon…")); picks.add("pick");
        String now = AppIcons.choice(this, pkg);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Simge: ", "Icon: ") + shown)
                .setSingleChoiceItems(items.toArray(new String[0]), Math.max(0, picks.indexOf(now)), (d, which) -> {
                    d.dismiss();
                    String p = picks.get(which);
                    if ("pick".equals(p)) pickIconApp(pkg, shown); else saveIcon(pkg, p);
                })
                .show();
    }

    private void pickIconApp(String pkg, String shown) {
        PackageManager pm = getPackageManager();
        java.util.TreeMap<String, String> found = new java.util.TreeMap<>(java.text.Collator.getInstance(L.locale()));
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String p = ri.activityInfo.packageName;
                if (p.equals(pkg) || found.containsValue(p)) continue;
                found.put(ownLabel(p) + "\u0000" + p, p);
            }
        final List<String> pkgs = new ArrayList<>(found.values());
        String[] names = new String[pkgs.size()];
        for (int i = 0; i < names.length; i++) names[i] = ownLabel(pkgs.get(i));
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Hangi uygulamanın simgesi?", "Which app's icon?"))
                .setItems(names, (d, which) -> saveIcon(pkg, AppIcons.APP + pkgs.get(which)))
                .show();
    }

    private void saveIcon(String pkg, String choice) {
        prefs.edit().putString(AppIcons.PREF, AppIcons.put(prefs.getString(AppIcons.PREF, ""), pkg, choice)).putString("focus_pkg", pkg).apply();
        android.util.Log.i("SedirHome", "icon " + pkg + ": " + (choice == null ? "(own)" : choice));
        if (drawer != null && drawer.getVisibility() == View.VISIBLE) { skAppsStale = true; loadApps(); rebuildShelf(true); rebuildGrid(); focusGridTag(pkg); } else recreate();
    }

    /** "Rename": the name every theme's row and All apps show; empty brings back the app's own name. */
    private void renameApp(String pkg, String shown) {
        final String own = ownLabel(pkg);
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setText(shown);
        in.setSelectAllOnFocus(true);
        in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(AppNames.MAX)});
        in.setHint(own);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(Ui.px(48), Ui.px(12), Ui.px(48), 0);
        box.addView(in);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Yeniden adlandır", "Rename"))
                .setMessage(L.t("Boş bırakılırsa uygulamanın kendi adı döner: ", "Leave it empty for the app's own name: ") + own)
                .setView(box)
                .setPositiveButton(L.t("Kaydet", "Save"), (d, w) -> {
                    String name = AppNames.clean(in.getText().toString(), own);
                    prefs.edit().putString(AppNames.PREF, AppNames.put(prefs.getString(AppNames.PREF, ""), pkg, name)).putString("focus_pkg", pkg).apply();
                    android.util.Log.i("SedirHome", "rename " + pkg + ": " + (name == null ? "(own name)" : name));
                    if (drawer != null && drawer.getVisibility() == View.VISIBLE) { skAppsStale = true; loadApps(); rebuildShelf(true); rebuildGrid(); } else recreate();
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show();
        in.requestFocus();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_WATCH_NEXT || zaplaPanel == null) return;
        closeZaplaPanel();
        openZaplaPanel();   // with the apps' rows now, or the plain empty state
    }

    private static final int CARD_W = 300, CARD_H = 169;

    /** A picture card: the still, the app's icon, a progress line, the title and one line below it. */
    private View shelfCard(String title, String episode, String pkg, String artUrl, android.graphics.Bitmap art, float progress, String meta, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setClipChildren(false);
        FrameLayout pic = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable plate = Ui.rounded(14, 0xFF24242A, 0x1FFFFFFF);   // opaque: the window behind must not show through
        pic.setBackground(plate);
        pic.setClipToOutline(true);
        pic.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.px(14)); }
        });
        TextView initial = Ui.text(this, Ui.head, 54, 0x55FFFFFF);   // shown until (or instead of) the picture
        initial.setText(title.isEmpty() ? "?" : title.substring(0, 1).toUpperCase(L.locale()));
        initial.setGravity(Gravity.CENTER);
        pic.addView(initial, new FrameLayout.LayoutParams(-1, -1));
        android.widget.ImageView img = new android.widget.ImageView(this);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        pic.addView(img, new FrameLayout.LayoutParams(-1, -1));
        if (art != null) img.setImageBitmap(art);
        else if (artUrl != null) { Thumbs.app = getApplicationContext(); Thumbs.load(artUrl, img, Ui.px(CARD_W)); }
        View shade = new View(this);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x99000000}));
        pic.addView(shade, new FrameLayout.LayoutParams(-1, Ui.px(56), Gravity.BOTTOM));
        android.widget.ImageView badge = new android.widget.ImageView(this);
        PackIcons.bindAppIcon(badge, this, Ui.pack, pkg);
        badge.setBackground(Ui.rounded(9, 0xCC111114, 0));
        badge.setPadding(Ui.px(4), Ui.px(4), Ui.px(4), Ui.px(4));
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Ui.px(38), Ui.px(38), Gravity.TOP | Gravity.START);
        bl.leftMargin = bl.topMargin = Ui.px(10);
        pic.addView(badge, bl);
        if (progress > 0f) {
            FrameLayout track = new FrameLayout(this);
            track.setBackgroundColor(0x40FFFFFF);
            View done = new View(this);
            done.setBackgroundColor(Ui.ACCENT);
            track.addView(done, new FrameLayout.LayoutParams(Math.max(Ui.px(6), Math.round(Ui.px(CARD_W) * progress)), -1));
            pic.addView(track, new FrameLayout.LayoutParams(-1, Ui.px(5), Gravity.BOTTOM));
        }
        card.addView(pic, new LinearLayout.LayoutParams(Ui.px(CARD_W), Ui.px(CARD_H)));
        TextView name = Ui.text(this, Ui.sans600, 19, Ui.INK);
        name.setText(title);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(Ui.px(CARD_W), -2);
        nl.topMargin = Ui.px(10);
        card.addView(name, nl);
        TextView line = Ui.text(this, Ui.sans500, 16, Ui.INK_DIM);
        line.setText(episode == null || episode.isEmpty() ? meta : episode + "  ·  " + meta);
        line.setSingleLine(true);
        line.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(line, new LinearLayout.LayoutParams(Ui.px(CARD_W), -2));
        card.setOnFocusChangeListener((v, has) -> {
            plate.setStroke(Ui.px(has ? 3 : 1), has ? Ui.INK : 0x1FFFFFFF);
            pic.setForeground(has ? Ui.rounded(14, 0, Ui.INK) : null);
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).translationZ(has ? Ui.px(12) : 0).setDuration(160).start();
            name.setSelected(has);
        });
        card.setOnClickListener(click);
        shelfKeys(card);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.rightMargin = Ui.px(22);
        card.setLayoutParams(cl);
        return card;
    }

    /** A card-sized note: the permission ask (focusable, with an action) or a plain message. */
    private View shelfNote(String text, View.OnClickListener click) {
        TextView n = Ui.text(this, Ui.sans600, 20, Ui.INK);
        n.setText(text);
        n.setGravity(Gravity.CENTER);
        n.setPadding(Ui.px(26), 0, Ui.px(26), 0);
        n.setLineSpacing(Ui.px(3), 1f);
        android.graphics.drawable.GradientDrawable bg = Ui.rounded(14, 0x1AFFFFFF, 0x33FFFFFF);
        n.setBackground(bg);
        if (click != null) {
            n.setFocusable(true);
            n.setClickable(true);
            n.setOnClickListener(click);
            n.setOnFocusChangeListener((v, has) -> {
                bg.setColor(has ? Ui.FOCUS : 0x1AFFFFFF);
                n.setTextColor(has ? Ui.DARK : Ui.INK);
            });
        }
        shelfKeys(n);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(click != null ? CARD_W : CARD_W * 2), Ui.px(CARD_H));
        lp.rightMargin = Ui.px(22);
        n.setLayoutParams(lp);
        return n;
    }

    private void shelfKeys(View v) {
        v.setOnKeyListener((x, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeZaplaPanel(); return true; }
            return false;
        });
    }

    private View zaplaChip(String label, View.OnClickListener click) {
        TextView c = (TextView) todayChip(label, click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeZaplaPanel(); return true; }
            return false;
        });
        c.setMaxWidth(Ui.px(560));
        c.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
        lp.rightMargin = Ui.px(12);
        return c;
    }

    private void closeZaplaPanel() {
        if (zaplaPanel == null) return;
        root.removeView(zaplaPanel);
        zaplaPanel = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();
    }

    // ================================================================== YouTube penceresi paneli (menü)
    private LinearLayout tubePanel;
    private TextView tubeState;
    private final List<Runnable> tubeRefresh = new ArrayList<>();

    private boolean tubeShown() { return tube != null && prefs.getBoolean(HomeTube.SHOW, true); }

    /** The window's remote: on/off, sound, play, previous/next, full screen, lists, the YouTube page and app, a link. */
    private void openTubePanel() {
        if (tubePanel != null) return;
        tubeRefresh.clear();
        tubePanel = new LinearLayout(this);
        tubePanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(tubePanel);
        tubePanel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(this, Ui.head, 24, Ui.INK);
        t.setText(L.t("Mini oynatıcı", "Mini player"));
        tubePanel.addView(t);
        tubeState = Ui.text(this, Ui.sans500, 17, Ui.INK_DIM);
        tubeState.setSingleLine(true);
        tubeState.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tubeState.setMaxWidth(Ui.px(1100));
        tubePanel.addView(tubeState);

        LinearLayout row1 = tubeRow(Ui.px(24));
        tubeChip(row1, () -> tubeShown() ? L.t("Pencereyi kapat", "Close the window") : L.t("Pencereyi aç", "Open the window"), false, () -> setTubeShown(!tubeShown(), null));
        tubeChip(row1, () -> tubeShown() && !tube.isMuted() ? L.t("Sesi kapat", "Mute") : L.t("Sesi aç", "Sound on"), true, () -> tube.act(HomeTube.SOUND));
        tubeChip(row1, () -> L.t("‹ Önceki", "‹ Previous"), true, () -> tube.act(HomeTube.PREV));
        tubeChip(row1, () -> tubeShown() && tube.isPlaying() ? L.t("Durdur", "Pause") : L.t("Oynat", "Play"), true, () -> tube.act(HomeTube.PLAY));
        tubeChip(row1, () -> L.t("Sonraki ›", "Next ›"), true, () -> tube.act(HomeTube.NEXT));
        tubeChip(row1, () -> L.t("Tam ekran", "Full screen"), true, () -> { closeTubePanel(); tube.act(HomeTube.FULL); });
        LinearLayout row2 = tubeRow(Ui.px(16));
        tubeChip(row2, () -> L.t("Listelerim", "My lists"), false, () -> {
            closeTubePanel();
            if (tubeShown() && tube.isAttachedToWindow()) TubeShelf.open(this, tube); else openMusicPanel();
        });
        tubeChip(row2, () -> L.t("YouTube sayfası", "YouTube page"), false, () -> { closeTubePanel(); openMusicPanel(); });
        tubeChip(row2, () -> L.t("YouTube uygulaması", "YouTube app"), false, () -> { closeTubePanel(); launchPkg("com.google.android.youtube.tv", "YouTube"); });
        tubeChip(row2, () -> L.t("Bağlantı aç", "Open a link"), false, this::askTubeLink);
        if (CastLink.installed(this))   // Zapla TV's half-watched videos and next episodes
            tubeChip(row2, () -> L.t("Devam et", "Continue"), false, () -> { closeTubePanel(); openZaplaPanel(); });
        refreshTubePanel();
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tl.bottomMargin = Ui.px(190);   // low, above the dock: the window above stays in view while its keys are pressed
        presentPanel(tubePanel, tl, row1);
        row1.getChildAt(tubeShown() ? 3 : 0).requestFocus();
    }

    private LinearLayout tubeRow(int top) {
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = top;
        tubePanel.addView(row, rl);
        return row;
    }

    /** A chip whose label follows the window; {@code needsWindow} chips are dimmed while it is closed. */
    private void tubeChip(LinearLayout row, java.util.function.Supplier<String> label, boolean needsWindow, Runnable run) {
        TextView c = (TextView) todayChip(label.get(), v -> {
            if (needsWindow && !tubeShown()) { Toast.makeText(this, L.t("Önce pencereyi aç", "Open the window first"), Toast.LENGTH_SHORT).show(); return; }
            run.run();
            ui.postDelayed(this::refreshTubePanel, 600);   // the player answers a moment later
        });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeTubePanel(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
        if (row.getChildCount() > 0) lp.leftMargin = Ui.px(12);
        row.addView(c, lp);
        tubeRefresh.add(() -> { c.setText(label.get()); c.setAlpha(needsWindow && !tubeShown() ? .45f : 1f); });
    }

    private void refreshTubePanel() {
        if (tubePanel == null) return;
        for (Runnable r : tubeRefresh) r.run();
        if (!tubeShown()) { tubeState.setText(L.t("Pencere kapalı. Açınca sessiz başlar.", "The window is closed. It starts muted.")); return; }
        String title = tube.nowTitle();
        tubeState.setText((tube.isMuted() ? L.t("Sessiz", "Muted") : L.t("Sesli", "Sound on")) + "   ·   "
                + (tube.isPlaying() ? L.t("Oynuyor", "Playing") : L.t("Durdu", "Paused")) + (title.isEmpty() ? "" : "   ·   " + title));
    }

    private void closeTubePanel() {
        if (tubePanel == null) return;
        root.removeView(tubePanel);
        tubePanel = null;
        tubeState = null;
        tubeRefresh.clear();
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();
    }

    /** Turns the window on or off from the menu (the same switch as Settings › Sections); {@code then} runs once it is placed. */
    private void setTubeShown(boolean on, Runnable then) {
        prefs.edit().putBoolean(HomeTube.SHOW, on).apply();
        rebuildAll();
        ui.postDelayed(() -> { refreshTubePanel(); if (then != null && tube != null) then.run(); }, 1200);
    }

    /** A YouTube link (video or list) typed or pasted with the remote's keyboard, played in the window. */
    private void askTubeLink() {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setHint("youtube.com/watch?v=…");
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(Ui.px(40), Ui.px(10), Ui.px(40), 0);
        wrap.addView(in);
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Bağlantı aç", "Open a link"))
                .setMessage(L.t("YouTube video ya da liste bağlantısı; pencerede çalar.", "A YouTube video or list link; it plays in the window."))
                .setView(wrap)
                .setPositiveButton(L.t("Oynat", "Play"), (d, w) -> {
                    VideoLibrary.Video v = VideoLibrary.parse(in.getText().toString().trim(), L.t("Bağlantı", "Link"));
                    if (v == null) { Toast.makeText(this, L.t("Bu bir YouTube bağlantısı değil", "That is not a YouTube link"), Toast.LENGTH_LONG).show(); return; }
                    VideoLibrary.Group g = new VideoLibrary.Group(L.t("Bağlantı", "Link"));
                    g.add(v);
                    if (tubeShown()) { tube.play(g, 0); ui.postDelayed(this::refreshTubePanel, 1500); }
                    else setTubeShown(true, () -> tube.play(g, 0));
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show();
    }

    private LinearLayout todayPanel, todayCols;

    private void openTodayPanel() {
        if (todayPanel != null) return;
        todayPanel = new LinearLayout(this);
        todayPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(todayPanel);
        todayPanel.setPadding(Ui.px(48), Ui.px(36), Ui.px(48), Ui.px(40));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, Ui.head, 32, Ui.INK);
        t.setText(L.t("Bugün", "Today"));
        titles.addView(t);
        TextView d = Ui.text(this, Ui.sans500, 19, Ui.INK_DIM);
        d.setText(Today.fmt("d MMMM yyyy, EEEE", System.currentTimeMillis()));
        titles.addView(d);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        View close = todayChip(L.t("Kapat", "Close"), v -> closeTodayPanel());
        head.addView(close);
        todayPanel.addView(head);
        todayCols = new LinearLayout(this);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.px(26);
        todayPanel.addView(todayCols, cl);
        fillToday();
        presentPanel(todayPanel, new FrameLayout.LayoutParams(Ui.px(Prayer.on(this) ? 1500 : 1180), -2, Gravity.CENTER), null);
        close.requestFocus();
        if (!Today.fresh()) runBg(() -> { Today.load(); postUi(() -> { if (todayPanel != null) fillToday(); }); });
    }

    private void fillToday() {
        todayCols.removeAllViews();
        long now = System.currentTimeMillis();
        boolean loading = Today.loadedAt == 0;

        // piyasalar
        LinearLayout c1 = todayCol(L.t("PİYASALAR", "MARKETS"));
        if (Today.rates.isEmpty()) c1.addView(todayNote(loading ? L.t("Yükleniyor…", "Loading…") : L.t("Piyasa bilgisine ulaşılamadı", "Couldn't reach market data")));
        for (Today.Rate r : Today.rates) {
            LinearLayout row = todayRow();
            TextView n = Ui.text(this, Ui.sans500, 19, Ui.INK_DIM);
            n.setText(r.name);
            row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView v = Ui.text(this, Ui.sans700, 23, Ui.INK);
            v.setText(r.value);
            row.addView(v);
            TextView ch = Ui.text(this, Ui.sans600, 16, r.up ? 0xFF2FD06B : 0xFFFF5A52);
            ch.setText((r.up ? "▲ " : "▼ ") + r.change.replace("-", ""));
            ch.setGravity(Gravity.END);
            row.addView(ch, new LinearLayout.LayoutParams(Ui.px(110), -2));
            c1.addView(row);
        }
        todayCols.addView(c1, new LinearLayout.LayoutParams(0, -2, 1f));
        todayCols.addView(todayGap());

        // takvim
        LinearLayout c3 = todayCol(L.t("TAKVİM", "CALENDAR"));
        TextView big = Ui.text(this, Ui.head, 54, Ui.INK);
        big.setText(Today.fmt("d", now));
        c3.addView(big);
        TextView mon = Ui.text(this, Ui.sans600, 21, Ui.INK);
        mon.setText(Today.fmt("MMMM · EEEE", now));
        c3.addView(mon);
        TextView hh = caps(L.t("YAKLAŞAN TATİLLER", "UPCOMING HOLIDAYS"));
        hh.setPadding(0, Ui.px(22), 0, Ui.px(6));
        c3.addView(hh);
        if (Today.holidays.isEmpty()) c3.addView(todayNote(loading ? L.t("Yükleniyor…", "Loading…") : L.t("Takvime ulaşılamadı", "Couldn't reach the calendar")));
        long day0 = Today.startOfDay(now);
        for (int i = 0; i < Math.min(5, Today.holidays.size()); i++) {
            Today.Holiday h = Today.holidays.get(i);
            long days = Math.round((h.time - day0) / 86_400_000.0);
            LinearLayout row = todayRow();
            LinearLayout tc = new LinearLayout(this);
            tc.setOrientation(LinearLayout.VERTICAL);
            TextView hn = Ui.text(this, Ui.sans600, 18, Ui.INK);
            hn.setText(h.name);
            tc.addView(hn);
            TextView hd = Ui.text(this, Ui.sans500, 15, Ui.INK_DIM);
            hd.setText(Today.fmt("d MMMM EEEE", h.time));
            tc.addView(hd);
            row.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView left = Ui.text(this, Ui.sans700, 17, days == 0 ? Ui.ACCENT : Ui.INK);
            left.setText(days == 0 ? L.t("Bugün", "Today") : days == 1 ? L.t("Yarın", "Tomorrow") : days + L.t(" gün", " days"));
            row.addView(left);
            c3.addView(row);
        }
        todayCols.addView(c3, new LinearLayout.LayoutParams(0, -2, 1f));

        if (Prayer.on(this)) {   // namaz vakitleri: the next one in the accent colour
            todayCols.addView(todayGap());
            LinearLayout c4 = todayCol(L.t("NAMAZ VAKİTLERİ", "PRAYER TIMES"));
            int[] pt = Prayer.today(this);
            if (pt == null) c4.addView(todayNote(L.t("Konum bekleniyor: Ayarlar › Hava durumu konumu", "Waiting for a place: Settings › Weather location")));
            else {
                Calendar cn = Calendar.getInstance();
                int nx = Prayer.next(pt, cn.get(Calendar.HOUR_OF_DAY) * 60 + cn.get(Calendar.MINUTE));
                for (int i = 0; i < 6; i++) {
                    LinearLayout row = todayRow();
                    TextView n = Ui.text(this, i == nx ? Ui.sans700 : Ui.sans500, 19, i == nx ? Ui.ACCENT : Ui.INK_DIM);
                    n.setText(Prayer.name(i));
                    row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
                    TextView v = Ui.text(this, Ui.sans700, 23, i == nx ? Ui.ACCENT : Ui.INK);
                    v.setText(Prayer.hhmm(pt[i]));
                    row.addView(v);
                    c4.addView(row);
                }
            }
            todayCols.addView(c4, new LinearLayout.LayoutParams(0, -2, 0.8f));
        }
    }


    private int prayerNoted = -1;

    /** At a prayer time: a short note, and the YouTube window is muted if it plays with sound. */
    private void prayerTick(int minute) {
        if (!Prayer.on(this) || prayerNoted == minute) return;
        int[] t = Prayer.today(this);
        if (t == null) return;
        for (int i = 0; i < 6; i++) {
            if (t[i] != minute || i == 1) continue;   // sunrise is not a prayer time
            prayerNoted = minute;
            boolean hushed = prefs.getBoolean(Prayer.PREF_MUTE, true) && tube != null && tube.quiet();
            if (resumed) Toast.makeText(this, L.t(Prayer.name(i) + " vakti · " + Prayer.hhmm(t[i]), Prayer.name(i) + " · " + Prayer.hhmm(t[i]))
                    + (hushed ? L.t("  ·  YouTube sessize alındı", "  ·  YouTube muted") : ""), Toast.LENGTH_LONG).show();
            android.util.Log.i("SedirHome", "prayer " + i + " " + Prayer.hhmm(t[i]) + (hushed ? " hushed" : ""));
        }
    }

    private LinearLayout todayCol(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView t = caps(title);
        t.setPadding(0, 0, 0, Ui.px(8));
        c.addView(t);
        return c;
    }

    private LinearLayout todayRow() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.px(8), 0, Ui.px(8));
        return r;
    }

    private View todayGap() {
        View g = new View(this);
        g.setBackgroundColor(0x1AFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, Ui.px(1)), -1);
        lp.leftMargin = lp.rightMargin = Ui.px(34);
        g.setLayoutParams(lp);
        return g;
    }

    private TextView todayNote(String text) {
        TextView t = Ui.text(this, Ui.sans500, 18, Ui.INK_DIM);
        t.setText(text);
        t.setPadding(0, Ui.px(8), 0, 0);
        return t;
    }

    private View todayChip(String label, View.OnClickListener click) {
        TextView c = Ui.text(this, Ui.sans600, 19, Ui.INK);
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
        });
        c.setOnClickListener(click);
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeTodayPanel(); return true; }
            return false;
        });
        c.setLayoutParams(new LinearLayout.LayoutParams(-2, Ui.px(54)));
        return c;
    }

    private void closeTodayPanel() {
        if (todayPanel == null) return;
        root.removeView(todayPanel);
        todayPanel = null;
        todayCols = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();
    }

    private TextView sleepState;

    private String sleepText() {
        int m = SleepReceiver.remaining(this);
        if (m < 0) return L.t("Ekranı kapat", "Turn off the screen");
        long at = System.currentTimeMillis() + m * 60_000L;
        String when = new java.text.SimpleDateFormat("HH:mm", L.locale()).format(new java.util.Date(at));
        return "TV " + when + "'de kapanacak · " + (m >= 60 ? (m / 60) + " sa " + (m % 60) + " dk" : m + " dk") + L.t(" kaldı", " left");
    }

    /** Şimdi ya da 15 dk – 2 saat sonra kapat; kurulu zamanlayıcıyı iptal et. */
    /** Panel zemini temaya göre: Cam'de koyu buzlu cam, Konsol'da derin mavi kart, diğerlerinde opak panel. */
    private void panelBg(View p) {
        int L = Ui.theme.layout;
        if (ksScene != null) {   // Kaset: an opening J-card leaf, the spine coloured by the panel
            p.setBackground(new Kaset.Leaf(Kaset.spineFor(p == todayPanel ? "today" : "menu")));
            p.setElevation(Ui.px(24));
        } else if (ufuk()) {   // Şafak: a deep night-blue glass with a warm hairline, like the sky above the horizon
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xF51A1838, 0xF70A0B1A});
            g.setCornerRadius(Ui.px(28));
            g.setStroke(Math.max(1, Ui.px(1.2f)), 0x59FFD699);
            p.setBackground(g);
            p.setElevation(Ui.px(24));
        } else if (anadolu()) {   // Anadolu: the print's paper with a vertical kilim edge
            p.setBackground(new Anadolu.PanelBg());
            p.setElevation(Ui.px(24));
        } else if (disko()) {   // Disko: deep velvet with a thin chrome edge, no blur
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFA1E1036, 0xFA0E0818});
            g.setCornerRadius(Ui.px(28));
            g.setStroke(Math.max(1, Ui.px(1.2f)), 0x66DECCEC);
            p.setBackground(g);
            p.setElevation(Ui.px(24));
        } else if (caz()) {   // Caz: dark lacquer card in a double brass frame
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFC1C1312, 0xFC120C0C});
            g.setCornerRadius(Ui.px(6));
            g.setStroke(Math.max(1, Ui.px(2)), 0xFFB88A40);
            p.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{g, Ui.rounded(4, 0x00000000, 0x80E7C47C)}));
            ((android.graphics.drawable.LayerDrawable) p.getBackground()).setLayerInset(1, Ui.px(9), Ui.px(9), Ui.px(9), Ui.px(9));
            p.setElevation(Ui.px(24));
        } else if (depo()) {   // Depo: bolted steel cover, sharp edges, no blur
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFA2A2D30, 0xFA1E2023});
            g.setCornerRadius(Ui.px(4));
            g.setStroke(Math.max(1, Ui.px(1)), 0xFF4A4E52);
            p.setBackground(g);
            p.setElevation(Ui.px(24));
        } else if (L == Theme.CAM) {
            p.setBackground(new Glass(p, Ui.px(40), 0xB30C0E16, 0xD90C0E16, 0x4DFFFFFF));
            p.setElevation(Ui.px(24));
        } else if (L == Theme.KONSOL) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFA2A3150, 0xFA161A2E});
            g.setCornerRadius(Ui.px(28));
            g.setStroke(Math.max(1, Ui.px(1)), 0x24FFFFFF);
            p.setBackground(g);
            p.setElevation(Ui.px(24));
        } else if (L == Theme.NOKTA) {
            p.setBackground(Ui.rounded(30, 0xFA0E0E0E, 0xFF2A2A2A));
            p.setElevation(Ui.px(24));
        } else if (L == Theme.AFIS) {
            p.setBackground(Ui.rounded(14, 0xF7181818, 0x1FFFFFFF));
            p.setElevation(Ui.px(24));
        } else if (L == Theme.TERMINAL) {
            p.setBackground(Ui.rounded(0, 0xFC050400, 0xFFFF8C00));
            p.setElevation(Ui.px(24));
        } else if (L == Theme.BRAUN) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFC292927, 0xFC1C1C1B});
            g.setCornerRadius(Ui.px(36));
            g.setStroke(Math.max(1, Ui.px(1)), 0xFF3A3A36);
            p.setBackground(g);
            p.setElevation(Ui.px(24));
        } else if (L == Theme.KOKPIT) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFA1E1F23, 0xFA0C0C0E});
            g.setCornerRadius(Ui.px(28));
            g.setStroke(Math.max(1, Ui.px(1.2f)), 0x66FF8A3D);
            p.setBackground(g);
            p.setElevation(Ui.px(24));
        } else p.setBackground(Ui.rounded(Math.max(18, Ui.RADIUS), (Ui.PANEL & 0x00FFFFFF) | 0xF5000000, Ui.LINE));
    }

    private void openSleepPanel() {
        if (sleepPanel != null) return;
        runBg(AdbLocal::probe);   // known by the time a timer is chosen
        sleepPanel = new LinearLayout(this);
        sleepPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(sleepPanel);
        sleepPanel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(this, Ui.head, 24, Ui.INK);
        t.setText(L.t("Ekranı kapat", "Turn off the screen"));
        sleepPanel.addView(t);
        sleepState = Ui.text(this, Ui.sans500, 17, Ui.INK_DIM);
        sleepState.setText(SleepReceiver.remaining(this) < 0 ? L.t("Seçtiğiniz süre dolunca TV kapanır. Şu an kurulu değil.", "The TV turns off when the time you choose is up. Not set right now.") : sleepText());
        sleepPanel.addView(sleepState);
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(24);
        sleepPanel.addView(row, rl);
        row.addView(sleepChip(L.t("Şimdi", "Now"), 0));
        int[] mins = {5, 15, 30, 60, 120};
        String[] names = {L.t("5 dk sonra", "In 5 min"), L.t("15 dk sonra", "In 15 min"), L.t("30 dk sonra", "In 30 min"),
                L.t("1 saat sonra", "In 1 hour"), L.t("2 saat sonra", "In 2 hours")};
        for (int k = 0; k < mins.length; k++) row.addView(sleepChip(names[k], mins[k]));
        row.addView(sleepChip(L.t("İptal", "Cancel"), -1));
        presentPanel(sleepPanel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER), row);
        row.getChildAt(SleepReceiver.remaining(this) < 0 ? 2 : row.getChildCount() - 1).requestFocus();
    }

    private View sleepChip(String label, int minutes) {
        TextView c = Ui.text(this, Ui.sans600, 19, Ui.INK);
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
            v.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(150).start();
        });
        c.setOnClickListener(v -> {
            if (minutes == 0) { closeSleepPanel(); sleepScreen(); return; }
            if (minutes > 0 && !Power.canSleep()) { sleepHelp(); return; }   // a timer that cannot fire is worse than none
            SleepReceiver.schedule(this, minutes);
            sleepState.setText(minutes < 0 ? L.t("Zamanlayıcı iptal edildi", "Timer cancelled") : sleepText());
            if (sleepLabel != null) sleepLabel.setText(sleepText());
            ui.postDelayed(this::closeSleepPanel, 900);
        });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeSleepPanel(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.px(56));
        lp.rightMargin = Ui.px(12);
        c.setLayoutParams(lp);
        return c;
    }

    private void closeSleepPanel() {
        if (sleepPanel == null) return;
        root.removeView(sleepPanel);
        sleepPanel = null;
        sleepState = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (sleepLabel != null) sleepLabel.setText(sleepText());
        focusBack();
    }

    // ================================================================== ekranı kısma (0–100)
    private LinearLayout dimPanel;
    private TextView dimValue;
    private View dimFill, dimRest;
    private int dimLevel;

    private String dimText() { int l = Dim.level(this); return l >= 100 ? L.t("Ekranı kıs", "Dim the screen") : L.t("Ekran · %", "Screen · %") + l; }

    /** Parlaklık göstergesi: ◀▶ 5'er, ▲▼ 10'ar; değişiklik anında uygulanır. OK/Geri kapatır. */
    private void openDimPanel() {
        if (dimPanel != null) return;
        dimLevel = Dim.level(this);
        dimPanel = new LinearLayout(this);
        dimPanel.setOrientation(LinearLayout.VERTICAL);
        dimPanel.setGravity(Gravity.CENTER_HORIZONTAL);
        dimPanel.setFocusable(true);
        panelBg(dimPanel);
        dimPanel.setPadding(Ui.px(48), Ui.px(30), Ui.px(48), Ui.px(30));
        TextView t = Ui.text(this, Ui.head, 22, Ui.INK);
        t.setText(L.t("Ekran parlaklığı", "Screen brightness"));
        dimPanel.addView(t);
        dimValue = Ui.text(this, Ui.clockBold, 88, Ui.INK);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
        vl.topMargin = Ui.px(8);
        dimPanel.addView(dimValue, vl);
        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(Ui.rounded(6, Ui.LINE, 0));
        dimFill = new View(this);
        dimFill.setBackground(Ui.rounded(6, Ui.ACCENT, 0));
        dimRest = new View(this);
        bar.addView(dimFill, new LinearLayout.LayoutParams(0, -1, 1f));
        bar.addView(dimRest, new LinearLayout.LayoutParams(0, -1, 0f));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.px(560), Ui.px(12));
        bl.topMargin = Ui.px(18);
        dimPanel.addView(bar, bl);
        TextView h = Ui.text(this, Ui.sans500, 16, Ui.INK_DIM);
        h.setText(L.t("◀ ▶  5'er   ·   ▲ ▼  10'ar   ·   OK / Geri  kapat", "◀ ▶  by 5   ·   ▲ ▼  by 10   ·   OK / Back  close"));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-2, -2);
        hl.topMargin = Ui.px(18);
        dimPanel.addView(h, hl);
        dimPanel.setOnKeyListener((v, code, e) -> {
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (down) setDim(dimLevel - 5); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) setDim(dimLevel + 5); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (down) setDim(dimLevel - 10); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (down) setDim(dimLevel + 10); return true;
                case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                    if (!down) closeDimPanel();
                    return true;
                default: return false;
            }
        });
        presentPanel(dimPanel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER), null);
        dimPanel.requestFocus();
        showDim();
        if (!Dim.allowed(this)) grantOverlay();
    }

    private void setDim(int l) {
        dimLevel = Math.max(0, Math.min(100, l));
        showDim();
        if (!Dim.apply(this, dimLevel)) { dimValue.setText(L.t("İzin bekleniyor", "Waiting for permission")); grantOverlay(); }
    }

    private void showDim() {
        if (dimValue == null) return;
        dimValue.setText("%" + dimLevel);
        ((LinearLayout.LayoutParams) dimFill.getLayoutParams()).weight = Math.max(.001f, dimLevel / 100f);
        ((LinearLayout.LayoutParams) dimRest.getLayoutParams()).weight = Math.max(.001f, 1f - dimLevel / 100f);
        dimFill.requestLayout();
    }

    private void grantOverlay() {
        if (Dim.allowed(this)) return;
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (android.content.ActivityNotFoundException unavailable) {
            Toast.makeText(this, L.t("Android ayarlarından diğer uygulamalar üzerinde gösterme iznini açın.",
                    "Allow display over other apps in Android settings."), Toast.LENGTH_LONG).show();
        }
    }

    private void closeDimPanel() {
        if (dimPanel != null) root.removeView(dimPanel);
        dimPanel = null;
        dimValue = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        rebuildDockLabels();
        focusBack();
    }

    /** Dock'taki "Ekranı kıs" düğmesinin ipucu yazısı güncel kalsın. */
    private void rebuildDockLabels() {
        if (dock == null) return;
        for (int i = 0; i < dock.getChildCount(); i++) {
            View ch = dock.getChildAt(i);
            if (ch instanceof LinearLayout && ((LinearLayout) ch).getChildCount() > 1 && ((LinearLayout) ch).getChildAt(1) instanceof TextView) {
                TextView tv = (TextView) ((LinearLayout) ch).getChildAt(1);
                String s = tv.getText().toString();
                if (s.startsWith(L.t("Ekranı kıs", "Dim the screen")) || s.startsWith(L.t("Ekran · %", "Screen · %"))) tv.setText(dimText());
            }
        }
    }

    // ================================================================== akıllı ampul (S-Link / Tuya, yerel ağ)
    private TextView lightLabel, lightState;
    private Boolean lightOn;
    private int lightBright = 1000, lightTemp = 0;
    private String lightMode = "white", lightColor = "";
    private LinearLayout lightPanel;
    private boolean lightBusy;

    private String lightText() {
        if (lightOn == null) return L.t("Işık", "Light");
        if (!lightOn) return L.t("Işık · Kapalı", "Light · Off");
        return L.t("Işık · Açık %", "Light · On %") + Math.max(1, Math.round(lightBright / 10f));
    }

    private void showLight(org.json.JSONObject dps) {
        if (dps != null) {
            if (dps.has("20")) lightOn = dps.optBoolean("20");
            lightMode = dps.optString("21", lightMode);
            lightBright = dps.optInt("22", lightBright);
            lightTemp = dps.optInt("23", lightTemp);
            lightColor = dps.optString("24", lightColor);
            if ("colour".equals(lightMode) && lightColor.length() == 12) {
                try { lightBright = Integer.parseInt(lightColor.substring(8, 12), 16); } catch (Exception ignored) { }
            }
        }
        if (lightLabel != null) lightLabel.setText(lightText());
        if (lightState != null) lightState.setText(lightText());
    }

    /** Ampulün durumunu arka planda okur (ana ekran her açıldığında). */
    private void refreshLight() {
        if (!Bulb.configured(this)) return;
        runBg(() -> {
            try { org.json.JSONObject d = Bulb.status(this); android.util.Log.i("SedirHome", "ampul durumu: " + d); postUi(() -> showLight(d)); }
            catch (Exception e) { android.util.Log.w("SedirHome", "ampul durumu", e); }
        });
    }

    /** DP gönder; bittiğinde durumu yeniden oku. */
    private void sendLight(org.json.JSONObject dps, String pending) {
        stopEffect();
        if (lightBusy) return;
        lightBusy = true;
        if (pending != null) { if (lightLabel != null) lightLabel.setText(pending); if (lightState != null) lightState.setText(pending); }
        runBg(() -> {
            String err = null;
            org.json.JSONObject now = null;
            try {
                Bulb.set(this, dps);
                now = Bulb.status(this);
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "ampul", e);
                err = L.t("Ampule ulaşılamadı", "Couldn't reach the bulb");
            }
            final String fail = err;
            final org.json.JSONObject st = now;
            postUi(() -> {
                lightBusy = false;
                if (fail != null) {
                    if (lightLabel != null) lightLabel.setText(fail);
                    if (lightState != null) lightState.setText(fail);
                    ui.postDelayed(() -> showLight(null), 3000);
                } else showLight(st != null ? st : dps);
            });
        });
    }


    private void lightPower(boolean on) {
        try { sendLight(new org.json.JSONObject().put("20", on), on ? L.t("Açılıyor…", "Turning on…") : L.t("Kapatılıyor…", "Turning off…")); } catch (Exception ignored) { }
    }

    private void lightBrightness(int v) {
        try {
            org.json.JSONObject d = new org.json.JSONObject().put("20", true);
            if ("colour".equals(lightMode) && lightColor.length() == 12) {
                int h = Integer.parseInt(lightColor.substring(0, 4), 16), sat = Integer.parseInt(lightColor.substring(4, 8), 16);
                d.put("24", Bulb.hsv(h, sat, v));
            } else d.put("22", Math.max(10, v));
            sendLight(d, null);
        } catch (Exception ignored) { }
    }

    private void lightWhite(int temp) {
        try {
            sendLight(new org.json.JSONObject().put("20", true).put("21", "white").put("23", temp).put("22", Math.max(10, lightBright)), null);
        } catch (Exception ignored) { }
    }

    private void lightHue(int hue) {
        try {
            sendLight(new org.json.JSONObject().put("20", true).put("21", "colour").put("24", Bulb.hsv(hue, 1000, Math.max(10, lightBright))), null);
        } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- senaryolar ve efektler
    private volatile int effect = 0;   // 0 yok; her yeni efekt numarası öncekini sonlandırır
    private int effectSeq = 0;
    private static final String[] EFFECTS = {L.t("Disko", "Disco"), "Strobe", L.t("Nefes", "Breathe"), L.t("Gökkuşağı", "Rainbow"), L.t("Mum alevi", "Candle")};

    private void stopEffect() { effect = 0; }

    /** Efekt: ampule art arda komut gönderen arka plan döngüsü (Durdur ya da başka bir ışık komutuyla biter). */
    private void startEffect(int kind) {
        final int my = ++effectSeq;
        effect = my;
        if (lightState != null) lightState.setText(L.t("Efekt · ", "Effect · ") + EFFECTS[kind]);
        if (lightLabel != null) lightLabel.setText(L.t("Efekt · ", "Effect · ") + EFFECTS[kind]);
        new Thread(() -> {
            java.util.Random rnd = new java.util.Random();
            int step = 0, hue = 0;
            try {
                if (kind == 1) Bulb.set(this, new org.json.JSONObject().put("20", true).put("21", "white").put("23", 1000));
                else if (kind == 4) Bulb.set(this, new org.json.JSONObject().put("20", true).put("21", "white").put("23", 0));
                else Bulb.set(this, new org.json.JSONObject().put("20", true).put("21", "colour"));
                while (effect == my) {
                    org.json.JSONObject d = new org.json.JSONObject();
                    long wait;
                    switch (kind) {
                        case 0:   // disko: rastgele canlı renkler
                            hue = (hue + 60 + rnd.nextInt(180)) % 360;
                            d.put("24", Bulb.hsv(hue, 1000, 1000));
                            wait = 320;
                            break;
                        case 1:   // strobe: tam parlak / kısık
                            d.put("22", step % 2 == 0 ? 1000 : 10);
                            wait = 180;
                            break;
                        case 2:   // nefes: yavaşça açılıp kısılan renk
                            int v = 100 + (int) (900 * (0.5 - 0.5 * Math.cos(step / 8.0 * Math.PI)));
                            d.put("24", Bulb.hsv(hue = (hue + 1) % 360, 900, v));
                            wait = 260;
                            break;
                        case 3:   // gökkuşağı: renk çemberinde yumuşak dönüş
                            hue = (hue + 10) % 360;
                            d.put("24", Bulb.hsv(hue, 1000, 1000));
                            wait = 300;
                            break;
                        default:  // mum alevi: sıcak ışıkta titreşim
                            d.put("22", 250 + rnd.nextInt(450));
                            wait = 150 + rnd.nextInt(200);
                    }
                    Bulb.set(this, d);
                    step++;
                    Thread.sleep(wait);
                }
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "efekt", e);
                if (effect == my) ui.post(() -> { effect = 0; showLight(null); if (lightState != null) lightState.setText(L.t("Ampule ulaşılamadı", "Couldn't reach the bulb")); });
            }
        }, "isik-efekti").start();
    }

    private String nightLabel() {
        return NightReceiver.enabled(this) ? L.t("Gece modu · Açık (22:30–07:00)", "Night mode · On (22:30–07:00)") : L.t("Gece modu · Kapalı", "Night mode · Off");
    }

    /** Film modu: ampul çok loş ve sıcak, ekran hafif kısık. Normal: ampul gün ışığı, ekran tam parlak. */
    private void filmMode(boolean on) {
        stopEffect();
        if (on) {
            lightScene("white", 0, 0, 80);
            if (!Dim.apply(this, 80)) grantOverlay();
            Toast.makeText(this, L.t("Film modu: ışık loş, ekran hafif kısık", "Movie mode: dim light, screen slightly dimmed"), Toast.LENGTH_SHORT).show();
        } else {
            lightScene("white", 500, 0, 1000);
            Dim.apply(this, 100);
            Toast.makeText(this, L.t("Normal: ışık ve ekran eski haline döndü", "Normal: light and screen are back as they were"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Hazır senaryo: tek komutta mod + renk/ton + parlaklık. */
    /** The theme's accent as a calm room light: its hue, a little less saturated, at 40 %. {hue, saturation, brightness} in Tuya units. */
    static int[] themeLight(int argb) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(argb | 0xff000000, hsv);
        return new int[]{Math.round(hsv[0]) % 360, Math.round(Math.min(1f, hsv[1]) * 850), 400};
    }

    private void lightScene(String mode, int a, int b, int bright) {
        try {
            org.json.JSONObject d = new org.json.JSONObject().put("20", true).put("21", mode);
            if ("white".equals(mode)) d.put("23", a).put("22", bright);
            else d.put("24", Bulb.hsv(a, b, bright));
            sendLight(d, null);
        } catch (Exception ignored) { }
    }

    /** Işık paneli: güç, parlaklık, beyaz tonları, renkler, senaryolar, efektler. Geri ile kapanır. */
    private void openLightPanel() {
        if (lightPanel != null) return;
        lightPanel = new LinearLayout(this);
        lightPanel.setOrientation(LinearLayout.VERTICAL);
        panelBg(lightPanel);
        lightPanel.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(36));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.ic_bulb);
        ic.setColorFilter(Ui.ACCENT);
        head.addView(ic, new LinearLayout.LayoutParams(Ui.px(32), Ui.px(32)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(Ui.px(16), 0, 0, 0);
        TextView t = Ui.text(this, Ui.sans700, 26, Ui.INK);
        t.setText(L.t("Salon ışığı", "Living room light"));
        titles.addView(t);
        lightState = Ui.text(this, Ui.sans500, 17, Ui.INK_DIM);
        lightState.setText(lightText());
        titles.addView(lightState);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView hint = Ui.text(this, Ui.sans500, 15, Ui.INK_DIM);
        hint.setText(L.t("Geri: kapat", "Back: close"));
        head.addView(hint);
        lightPanel.addView(head);

        LinearLayout r1 = lightRow(L.t("Güç", "Power"));
        r1.addView(lightChip(L.t("Aç", "On"), 0, v -> lightPower(true)));
        r1.addView(lightChip(L.t("Kapat", "Close"), 0, v -> lightPower(false)));
        LinearLayout r2 = lightRow(L.t("Parlaklık", "Brightness"));
        for (int pct : new int[]{10, 25, 50, 75, 100}) r2.addView(lightChip("%" + pct, 0, v -> lightBrightness(pct * 10)));
        LinearLayout r3 = lightRow(L.t("Beyaz ışık", "White light"));
        String[] wn = {L.t("Mum", "Candle"), L.t("Sıcak", "Warm"), L.t("Doğal", "Natural"), L.t("Gün ışığı", "Daylight"), L.t("Soğuk", "Cool")};
        int[] wt = {0, 250, 500, 750, 1000};
        int[] wc = {0xFFFFB46B, 0xFFFFCE95, 0xFFFFF0DC, 0xFFF4F6FF, 0xFFD6E6FF};
        for (int k = 0; k < wn.length; k++) { final int tt = wt[k]; r3.addView(lightChip(wn[k], wc[k], v -> lightWhite(tt))); }
        LinearLayout r4 = lightRow(L.t("Renk", "Colour"));
        int[] hues = {0, 15, 30, 45, 60, 90, 120, 160, 185, 205, 225, 255, 285, 320};
        for (int h : hues) r4.addView(lightChip("", android.graphics.Color.HSVToColor(new float[]{h, .78f, 1f}), v -> lightHue(h)));
        LinearLayout r0 = lightRow(L.t("Sahneler · ışık + ekran birlikte", "Scenes · light and screen together"));
        r0.addView(lightChip(L.t("Film modu", "Movie mode"), 0xFFFFB46B, v -> filmMode(true)));
        r0.addView(lightChip("Normal", 0, v -> filmMode(false)));
        final TextView[] nightChip = new TextView[1];
        nightChip[0] = (TextView) lightChip(nightLabel(), 0xFFFF9A3C, v -> {
            boolean on = !NightReceiver.enabled(this);
            NightReceiver.set(this, on);
            nightChip[0].setText(nightLabel());
            Toast.makeText(this, on ? L.t("Gece modu açık: her gece 22:30'da ekran kısılır, ışık sıcaklaşır; 07:00'de geri döner", "Night mode on: every night at 22:30 the screen dims and the light warms; back at 07:00")
                    : L.t("Gece modu kapandı", "Night mode off"), Toast.LENGTH_LONG).show();
        });
        r0.addView(nightChip[0]);
        LinearLayout r5 = lightRow(L.t("Senaryolar", "Scenes"));
        final int[] th = themeLight(Ui.ACCENT);
        r5.addView(lightChip(L.t("Temaya uy", "Match the theme"), Ui.ACCENT | 0xff000000, v -> lightScene("colour", th[0], th[1], th[2])));
        r5.addView(lightChip(L.t("Okuma", "Reading"), 0, v -> lightScene("white", 900, 0, 1000)));
        r5.addView(lightChip(L.t("Film", "Movie"), 0, v -> lightScene("white", 0, 0, 80)));
        r5.addView(lightChip(L.t("Romantik", "Romantic"), 0xFFFF7AB8, v -> lightScene("colour", 330, 750, 350)));
        r5.addView(lightChip(L.t("Odak", "Focus"), 0, v -> lightScene("white", 650, 0, 850)));
        r5.addView(lightChip(L.t("Gece", "Night"), 0xFFFF9A3C, v -> lightScene("colour", 28, 900, 60)));
        r5.addView(lightChip(L.t("Uyku", "Sleep"), 0xFFFF5A52, v -> lightScene("colour", 5, 1000, 20)));
        LinearLayout r6 = lightRow(L.t("Efektler", "Effects"));
        for (int k = 0; k < EFFECTS.length; k++) { final int kk = k; r6.addView(lightChip(EFFECTS[k], 0, v -> startEffect(kk))); }
        r6.addView(lightChip(L.t("Durdur", "Stop"), 0, v -> { stopEffect(); showLight(null); refreshLight(); }));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.px(1180), -2, Gravity.CENTER);
        presentPanel(lightPanel, lp, lightPanel);
        r1.getChildAt(lightOn != null && lightOn ? 1 : 0).requestFocus();
        refreshLight();
    }

    private LinearLayout lightRow(String title) {
        TextView t = caps(title.toUpperCase(L.locale()));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.px(22);
        tl.bottomMargin = Ui.px(10);
        lightPanel.addView(t, tl);
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        lightPanel.addView(row);
        return row;
    }

    /** Panel düğmesi: yazılı ya da (renk için) yalnızca renkli daire. */
    private View lightChip(String label, int swatch, View.OnClickListener click) {
        TextView c = Ui.text(this, Ui.sans600, 18, Ui.INK);
        c.setText(label);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setFocusable(true);
        c.setClickable(true);
        final boolean dot = label.isEmpty();
        final int idle = dot ? swatch : swatch != 0 ? (swatch & 0x00FFFFFF) | 0x38000000 : Ui.CHIP;
        final android.graphics.drawable.GradientDrawable bgd = Ui.rounded(999, idle, Ui.LINE);
        c.setBackground(bgd);
        if (!dot) c.setPadding(Ui.px(22), 0, Ui.px(22), 0);
        c.setOnClickListener(click);
        c.setOnFocusChangeListener((v, has) -> {
            if (dot) bgd.setStroke(has ? Ui.px(4) : Math.max(1, Ui.px(1)), has ? Ui.FOCUS : Ui.LINE);
            else { bgd.setColor(has ? Ui.FOCUS : idle); c.setTextColor(has ? Ui.DARK : Ui.INK); }
            v.animate().scaleX(has ? 1.1f : 1f).scaleY(has ? 1.1f : 1f).setDuration(150).start();
        });
        c.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) closeLightPanel(); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dot ? Ui.px(52) : -2, Ui.px(52));
        lp.rightMargin = Ui.px(dot ? 12 : 12);
        c.setLayoutParams(lp);
        return c;
    }

    private void closeLightPanel() {
        if (lightPanel != null) root.removeView(lightPanel);
        lightPanel = null;
        lightState = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();
    }

    // ================================================================== canlı önizlemeli tema seçici
    private LinearLayout picker;
    private TextView pickNote;
    private int pickIndex;
    private final Runnable previewRunnable = () -> { if (picker != null) previewTheme(pickIndex); };
    private final Runnable dimPicker = () -> { if (picker != null) picker.animate().alpha(.3f).setDuration(600).start(); };

    /**
     * Sağ kenarda küçük dikey tema listesi: ▲▼ ile gezdikçe ana ekran arkada o temaya dönüşür (önizlemeyi kapatmaz).
     * OK kaydeder, Geri eski temaya döner.
     */
    private void openPicker() {
        if (picker != null) return;
        final int saved = savedThemeIndex();
        picker = new LinearLayout(this);
        picker.setOrientation(LinearLayout.VERTICAL);
        picker.setBackground(Ui.rounded(20, 0xE60B0C10, 0x33FFFFFF));
        picker.setPadding(Ui.px(22), Ui.px(22), Ui.px(22), Ui.px(18));
        TextView t = Ui.text(this, Ui.sans700, 17, 0xFFFFFFFF);
        t.setText(L.t("TEMA", "THEME"));
        t.setLetterSpacing(.25f);
        picker.addView(t);
        pickNote = Ui.text(this, Ui.sans500, 18, 0xE0FFFFFF);
        pickNote.setMaxLines(2);
        pickNote.setMinLines(2);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = Ui.px(6);
        nl.bottomMargin = Ui.px(10);
        picker.addView(pickNote, nl);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.px(4), Ui.px(4), Ui.px(4), Ui.px(4));
        for (int i = 0; i < ThemePacks.all(this).size(); i++) col.addView(pickChip(i, saved));
        sv.addView(col);
        picker.addView(sv, new LinearLayout.LayoutParams(-1, Ui.px(560)));
        TextView keys = Ui.text(this, Ui.sans500, 18, 0xE0FFFFFF);
        keys.setText(L.t("▲▼ önizle   ·   OK kaydet   ·   Geri vazgeç", "▲▼ preview   ·   OK save   ·   Back cancel"));
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
        kl.topMargin = Ui.px(10);
        picker.addView(keys, kl);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(Ui.px(410), -2, Gravity.END | Gravity.CENTER_VERTICAL);
        pl.rightMargin = Ui.px(24);
        presentPanel(picker, pl, col);
        col.getChildAt(saved).requestFocus();
    }

    /**
     * For a theme whose name another theme also has: the day it was saved ("15 Ara"), or its number among
     * the namesakes when that day is shared or unknown. Null for a theme with a name of its own.
     */
    static String twinLabel(List<ThemePack> all, int i) {
        String name = all.get(i).name();
        int same = 0, rank = 0;
        for (int k = 0; k < all.size(); k++) if (all.get(k).name().equals(name)) { same++; if (k < i) rank++; }
        if (same < 2) return null;
        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("d MMM", L.tr() ? new Locale("tr") : Locale.ENGLISH);
        String mine = savedDay(all.get(i), day);
        boolean shared = mine == null;
        for (int k = 0; k < all.size() && !shared; k++)
            if (k != i && all.get(k).name().equals(name) && mine.equals(savedDay(all.get(k), day))) shared = true;
        return shared ? String.valueOf(rank + 1) : mine;
    }

    private static String savedDay(ThemePack p, java.text.SimpleDateFormat day) {
        if (p.root == null) return null;
        long t = new java.io.File(p.root, "theme.json").lastModified();
        return t > 0 ? day.format(new java.util.Date(t)) : null;
    }

    private View pickChip(final int i, final int saved) {
        final ThemePack th = ThemePacks.all(this).get(i);
        LinearLayout chip = new LinearLayout(this);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setFocusable(true);
        chip.setClickable(true);
        chip.setPadding(Ui.px(16), 0, Ui.px(14), 0);
        final android.graphics.drawable.GradientDrawable cb = Ui.rounded(12, 0x00000000, 0);
        chip.setBackground(cb);
        TextView n = Ui.text(this, Ui.sans600, 22, 0xFFFFFFFF);
        n.setText(th.name());
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        String twin = twinLabel(ThemePacks.all(this), i);
        if (twin != null) {   // two themes with one name (two saved Studio designs): the day each was saved tells them apart
            android.text.SpannableString ss = new android.text.SpannableString(th.name() + "  ·  " + twin);
            ss.setSpan(new android.text.style.CharacterStyle() {   // dimmer than the name in either state: white text unfocused, dark text on the white focus
                @Override public void updateDrawState(android.text.TextPaint tp) { tp.setAlpha(Math.round(tp.getAlpha() * .6f)); }
            }, th.name().length(), ss.length(), 0);
            n.setText(ss);
        }
        chip.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        for (int col : new int[]{th.accent, th.text, th.surface | 0xFF000000}) {
            View d = new View(this);
            d.setBackground(Ui.rounded(999, col, 0));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.px(11), Ui.px(11));
            dl.leftMargin = Ui.px(5);
            chip.addView(d, dl);
        }
        if (i == saved) {
            TextView cur = Ui.text(this, Ui.sans600, 17, 0xCCFFFFFF);
            cur.setText(L.t("  şu an", "  now"));
            chip.addView(cur);
            cur.setTag("selectedTheme");
        }
        chip.setOnFocusChangeListener((v, has) -> {
            cb.setColor(has ? 0xFFFFFFFF : 0x00000000);
            n.setTextColor(has ? 0xFF111216 : 0xFFFFFFFF);
            TextView marker = chip.findViewWithTag("selectedTheme");
            if (marker != null) marker.setTextColor(has ? 0xFF303239 : 0xFFDDDDDD);
            if (has && picker != null) {
                pickIndex = i;
                pickNote.setText(skeletonName(th.skeleton) + (th.author.isEmpty() || th.builtIn ? "" : "  ·  " + th.author));
                ui.removeCallbacks(previewRunnable);
                ui.postDelayed(previewRunnable, 450);
            }
        });
        chip.setOnClickListener(v -> commitTheme(i));
        chip.setOnKeyListener((v, code, e) -> {
            if (code == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) cancelPicker(saved); return true; }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.px(52));
        lp.bottomMargin = Ui.px(4);
        chip.setLayoutParams(lp);
        return chip;
    }

    private void previewTheme(int i) {
        if (i == shownTheme) return;
        Ui.applyPack(this, ThemePacks.all(this).get(i));
        // Returning to the saved theme must show the user's actual background.
        previewWall = i == savedThemeIndex() ? -2 : prefs.getInt(WALL_OF + ThemePacks.all(this).get(i).id, -1);
        rebuildAll();
        if (picker != null) picker.bringToFront();
    }

    /** Each theme keeps the background chosen with it: {@code wall_of_<theme id>}. */
    static final String WALL_OF = "wall_of_";

    /** Saves {@code id} as the theme; the background goes back to the one last used with it, or the theme's own. */
    private void saveThemeChoice(String id) {
        String old = prefs.getString("theme_id", "");
        android.content.SharedPreferences.Editor ed = prefs.edit();
        if (!old.isEmpty()) ed.putInt(WALL_OF + old, prefs.getInt("wall", -1));
        ed.putString("theme_id", id).putInt("wall", prefs.getInt(WALL_OF + id, -1)).apply();
    }

    /**
     * Logs every text the viewer can see now (tag SedirText: "left,top,right,bottom|text", screen pixels), then
     * "end". Faster and steadier than a uiautomator dump, which waits for an idle window that a moving scene never gives.
     */
    private void dumpText() {
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<>();
        q.add(getWindow().getDecorView());
        int[] at = new int[2];
        android.graphics.Rect vis = new android.graphics.Rect();
        while (!q.isEmpty()) {
            View v = q.poll();
            if (!v.isShown() || v.getAlpha() <= 0.02f) continue;
            if (v instanceof android.webkit.WebView) continue;   // the YouTube window draws its own
            if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) q.add(((ViewGroup) v).getChildAt(i));
            if (!(v instanceof TextView) || v instanceof android.widget.EditText) continue;
            CharSequence t = ((TextView) v).getText();
            if (t == null || t.toString().trim().isEmpty() || !v.getGlobalVisibleRect(vis)) continue;
            android.text.Layout l = ((TextView) v).getLayout();
            v.getLocationOnScreen(at);
            int left = at[0] + v.getPaddingLeft(), top = at[1] + v.getPaddingTop();
            int right = left + (l != null ? (int) Math.ceil(maxLine(l)) : v.getWidth() - v.getPaddingLeft() - v.getPaddingRight());
            int bottom = top + (l != null ? l.getHeight() : v.getHeight() - v.getPaddingTop() - v.getPaddingBottom());
            if (((TextView) v).getGravity() != 0 && l != null) {   // centred or right-aligned text: measure the drawn line, not the box
                int lineLeft = (int) l.getLineLeft(0);
                left += lineLeft; right += lineLeft;
            }
            android.util.Log.i("SedirText", left + "," + top + "," + right + "," + bottom + "|" + t.toString().replace('\n', ' '));
        }
        android.util.Log.i("SedirText", "end");
    }

    /**
     * Focuses every focusable on the home in turn and logs (tag SedirClip) each one whose focused look would be cut:
     * its scaled bounds plus a glow margin reaching past an ancestor that clips its children, or past the screen.
     * "clip <label> by <px> <side> (<ancestor>)" per cut, then "done <checked>". Puts the focus back at the end.
     */
    private void clipCheck() {
        final View back = getCurrentFocus();
        final java.util.ArrayList<View> all = getWindow().getDecorView().getFocusables(View.FOCUS_FORWARD);
        final int glow = Ui.px(18);   // the widest focus glow drawn outside a card, in design pixels
        final int[] i = {0}, cut = {0};
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (i[0] > 0) {   // measure the previous one, now that its focus animation has run
                View v = all.get(i[0] - 1);
                int[] at = new int[2];
                v.getLocationInWindow(at);   // includes the scale the focus put on it
                float l0 = at[0] - glow, t0 = at[1] - glow;
                float r0 = at[0] + v.getWidth() * v.getScaleX() + glow, b0 = at[1] + v.getHeight() * v.getScaleY() + glow;
                android.view.ViewParent p = v.getParent();
                while (p instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) p;
                    if (g.getClipChildren() || p.getParent() == null || !(p.getParent() instanceof ViewGroup)) {
                        int[] ga = new int[2];
                        g.getLocationInWindow(ga);
                        float l = ga[0] - l0, t = ga[1] - t0, rr = r0 - (ga[0] + g.getWidth()), bb = b0 - (ga[1] + g.getHeight());
                        float worst = Math.max(Math.max(l, t), Math.max(rr, bb));
                        if (worst > 2 && v.isShown()) {
                            String side = worst == l ? "left" : worst == t ? "top" : worst == rr ? "right" : "bottom";
                            CharSequence cd = v.getContentDescription();
                            if (cd == null && v instanceof TextView) cd = ((TextView) v).getText();
                            android.util.Log.i("SedirClip", "clip " + (cd != null ? cd : v.getClass().getSimpleName()) + " by " + Math.round(worst) + " " + side
                                    + " (" + g.getClass().getSimpleName() + " " + g.getWidth() + "x" + g.getHeight() + ")");
                            cut[0]++;
                            break;
                        }
                    }
                    p = g.getParent();
                }
            }
            if (i[0] >= all.size()) {
                android.util.Log.i("SedirClip", "done " + all.size() + " cut " + cut[0]);
                if (back != null) back.requestFocus();
                return;
            }
            View next = all.get(i[0]++);
            if (next.isShown()) next.requestFocus();
            ui.postDelayed(step[0], 420);
        };
        ui.post(step[0]);
    }

    /**
     * Logs (tag SedirFit) every shown text on the home that does not fit its box: cut at the bottom (its lines are
     * taller than the box), cut at the side (a line wider than the box, not ellipsized), or shortened with "…".
     * "fit <kind> <px> <text>" per text, then "done <checked> cut <n> short <n> scale <fontScale>". For big-text checks.
     */
    private void textFit() {
        java.util.ArrayList<View> stack = new java.util.ArrayList<>();
        stack.add(getWindow().getDecorView());
        int checked = 0, cut = 0, shortened = 0;
        while (!stack.isEmpty()) {
            View v = stack.remove(stack.size() - 1);
            if (!v.isShown()) continue;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int k = 0; k < g.getChildCount(); k++) stack.add(g.getChildAt(k));
                continue;
            }
            if (!(v instanceof TextView)) continue;
            TextView tv = (TextView) v;
            android.text.Layout l = tv.getLayout();
            CharSequence txt = tv.getText();
            if (l == null || txt == null || txt.toString().trim().isEmpty() || tv.getWidth() == 0) continue;
            checked++;
            String label = txt.toString().replace('\n', ' ');
            if (label.length() > 40) label = label.substring(0, 40);
            int availH = tv.getHeight() - tv.getCompoundPaddingTop() - tv.getCompoundPaddingBottom();
            int availW = tv.getWidth() - tv.getCompoundPaddingLeft() - tv.getCompoundPaddingRight();
            int lines = Math.min(l.getLineCount(), tv.getMaxLines());
            int needH = l.getLineBottom(Math.max(0, lines - 1)) - l.getLineTop(0);
            boolean ell = false;
            for (int k = 0; k < l.getLineCount(); k++) if (l.getEllipsisCount(k) > 0) ell = true;
            float needW = maxLine(l);
            if (needH - availH > 2) { cut++; android.util.Log.i("SedirFit", "fit bottom " + (needH - availH) + " " + label); }
            else if (!ell && needW - availW > 2 && tv.getEllipsize() == null && !tv.isHorizontalFadingEdgeEnabled()) { cut++; android.util.Log.i("SedirFit", "fit side " + Math.round(needW - availW) + " " + label + " (" + where(tv) + ")"); }
            else if (ell) { shortened++; android.util.Log.i("SedirFit", "fit short 0 " + label); }
        }
        android.util.Log.i("SedirFit", "done " + checked + " cut " + cut + " short " + shortened + " scale " + getResources().getConfiguration().fontScale);
    }

    /** Where a view is, for the checks' logs: its size and its parents' classes and sizes. */
    private static String where(View v) {
        StringBuilder b = new StringBuilder(v.getWidth() + "x" + v.getHeight());
        android.view.ViewParent p = v.getParent();
        for (int k = 0; k < 3 && p instanceof View; k++, p = p.getParent())
            b.append(" < ").append(p.getClass().getSimpleName()).append(' ').append(((View) p).getWidth()).append('x').append(((View) p).getHeight());
        return b.toString();
    }

    private static float maxLine(android.text.Layout l) {
        float w = 0;
        for (int i = 0; i < l.getLineCount(); i++) w = Math.max(w, l.getLineWidth(i));
        return w;
    }

    private void commitTheme(int i) {
        ThemePack p = ThemePacks.all(this).get(Math.max(0, Math.min(ThemePacks.all(this).size() - 1, i)));
        if (i != savedThemeIndex()) saveThemeChoice(p.id);
        closePicker();
        previewWall = -2;
        if (i != shownTheme) { Ui.applyPack(this, p); rebuildAll(); }
        else showWallpaper(true);
        focusBack();
        root.post(() -> android.util.Log.i("SedirHome", "theme: " + p.id + " shown"));   // after the next layout: scripts/kontrast.py waits for it
    }

    private void cancelPicker(int saved) {
        closePicker();
        previewWall = -2;
        if (saved != shownTheme) { Ui.applyPack(this, ThemePacks.all(this).get(saved)); rebuildAll(); }
        else showWallpaper(true);
        focusBack();
    }

    private void closePicker() {
        ui.removeCallbacks(previewRunnable);
        ui.removeCallbacks(dimPicker);
        if (picker != null) root.removeView(picker);
        picker = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        flushDeferredShelf();
    }

    /** Dock simgesi ve yuvarlak kutularda ad üstteki ipucunda görünür. */
    private boolean isTipOwner(View f) {
        return f != null && (f.getParent() == dock || (f instanceof Card && (((Card) f).style == Card.ROUND || ((Card) f).style == Card.DOCK)));
    }

    /**
     * Short feedback for an action: on its own button while that is on screen, otherwise as a toast.
     * The home screen no longer has a label for every action (Chromecast, sleep), so most land as toasts.
     */
    private void say(TextView label, String text) {
        if (label != null && label.isAttachedToWindow()) label.setText(text);
        else Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ Chromecast aç / kapat
    // Dahili Chromecast (telefondaki uygulamalardan "TV'ye yansıt") ~180 MB bellek tutuyor; istenince kapatılır.
    private static final String CAST_PKG = "com.google.android.apps.mediashell";
    private TextView castLabel;
    private boolean castBusy;

    private boolean castInstalled() {
        try { getPackageManager().getApplicationInfo(CAST_PKG, android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS); return true; }
        catch (Exception e) { return false; }
    }

    private boolean castOn() {
        try {
            int s = getPackageManager().getApplicationEnabledSetting(CAST_PKG);
            return s == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                    || s == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        } catch (Exception e) { return false; }
    }

    private String castText() { return "Chromecast · " + (castOn() ? L.t("Açık", "On") : L.t("Kapalı", "Off")); }

    private void toggleCast() {
        if (castBusy) return;
        castBusy = true;
        final int seq = ++castSeq;
        final boolean turnOff = castOn();
        say(castLabel, turnOff ? L.t("Chromecast kapatılıyor…", "Turning Chromecast off…") : L.t("Chromecast açılıyor…", "Turning Chromecast on…"));
        ui.postDelayed(() -> { if (seq == castSeq && castBusy) say(castLabel, L.t("TV'deki izni onaylayın", "Accept the prompt on the TV")); }, 2500);
        runBg(() -> {
            String err = null;
            try {
                AdbLocal.shell(this, (turnOff ? "pm disable-user --user 0 " : "pm enable ") + CAST_PKG, 5555);
            } catch (AdbLocal.NeedsApproval e) {
                err = L.t("İzin onaylanmadı", "Permission not granted");
            } catch (Exception e) {
                err = L.t("Ağ hata ayıklama kapalı", "Network debugging is off");
            }
            final String fail = err;
            ui.post(() -> {
                if (isDestroyed() || seq != castSeq) return;
                castBusy = false;
                say(castLabel, fail != null ? "Chromecast · " + fail : castText());
                if (fail != null) ui.postDelayed(() -> { if (seq == castSeq && castLabel != null) castLabel.setText(castText()); }, 4000);
            });
        });
    }

    // ------------------------------------------------------------------ bellek
    private TextView cleanLabel;
    private Meter ramMeter, diskMeter, netMeter;
    private TextView sleepLabel;
    private String weatherText = "";
    private boolean cleaning;

    /** Gösterge: üstte "ETİKET   değer", altında ince çubuk. */
    private final class Meter {
        final LinearLayout row = new LinearLayout(MainActivity.this);
        final View fill = new View(MainActivity.this), rest = new View(MainActivity.this);
        final TextView value;
        final Ring ring;
        Gauge gauge;
        Bars bars;
        Dots dots;
        DotBar dbar;
        NBars nbars;
        String ringName;
        TextView ext;
        Vu vu;                      // Braun: VU ölçeri
        TextView termVal, termBar;  // Terminal: değer + ASCII çubuk

        Meter(String name, boolean rings, int color) {
            if (rings) {
                int lay = Ui.theme.layout;
                boolean k = lay == Theme.KONSOL || lay == Theme.WIDGET || lay == Theme.SALON || lay == Theme.EVIM;
                ring = new Ring(color, Ui.px(k ? 6 : 5));
                row.setOrientation(k ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER);
                int rs = Ui.px(lay == Theme.KONSOL ? 50 : k ? 66 : 36);
                row.addView(ring, new LinearLayout.LayoutParams(rs, rs));
                LinearLayout txt = new LinearLayout(MainActivity.this);
                txt.setOrientation(k ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                txt.setGravity(Gravity.CENTER);
                TextView n = Ui.text(MainActivity.this, Ui.sans700, k ? 13 : 14, 0xD9FFFFFF);
                n.setText(name);
                n.setSingleLine(true);
                if (k) txt.addView(n); else ringName = name;
                value = Ui.text(MainActivity.this, Ui.sans700, k ? 13 : 15, Ui.INK);
                value.setSingleLine(k);
                value.setLineSpacing(0, .95f);
                LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
                if (k) vl.leftMargin = Ui.px(6);
                txt.addView(value, vl);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
                if (k) tl.topMargin = Ui.px(6); else tl.leftMargin = Ui.px(10);
                row.addView(txt, tl);
                return;
            }
            ring = null;
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = new LinearLayout(MainActivity.this);
            TextView n = Ui.text(MainActivity.this, Ui.sans600, 14, 0xB3FFFFFF);
            n.setText(name);
            n.setLetterSpacing(.14f);
            n.setSingleLine(true);
            top.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            value = Ui.text(MainActivity.this, Ui.sans600, 16, Ui.INK);
            top.addView(value);
            row.addView(top, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout bar = new LinearLayout(MainActivity.this);
            bar.setBackground(Ui.rounded(3, Ui.LINE, 0));
            fill.setBackground(Ui.rounded(3, Ui.INK, 0));
            bar.addView(fill, new LinearLayout.LayoutParams(0, -1, 0f));
            bar.addView(rest, new LinearLayout.LayoutParams(0, -1, 1f));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Ui.px(5));
            bp.topMargin = Ui.px(8);
            row.addView(bar, bp);
        }

        void frac(float f, String text, boolean warnHigh) {
            f = Math.max(0f, Math.min(1f, f));
            if (gauge != null) gauge.set(f, warnHigh ? f > .85f : f < .3f);
            if (dots != null) dots.set(Math.round(f * 100) + "%", false);
            if (dbar != null) dbar.set(f);
            if (nbars != null) nbars.set(f);
            if (bars != null) bars.set(f);
            if (ext != null) ext.setText(L.t("WI‑FI SİNYALİ  ·  %", "WI‑FI SIGNAL  ·  ") + Math.round(f * 100) + L.t("", "%"));
            if (vu != null) vu.set(f);
            if (termVal != null) termVal.setText(text.toUpperCase(L.locale()));
            if (termBar != null) {
                termBar.setText(asciiBar(f, 10) + String.format(L.locale(), " %3d%%", Math.round(f * 100)));
                boolean bad = warnHigh ? f > .85f : f < .3f;
                termBar.setTextColor(bad ? 0xFFFF4040 : 0xFF22D36A);
            }
            if (ring != null) {
                boolean bad = warnHigh ? f > .85f : f < .3f;
                ring.set(f, bad ? 0xFFFF7A6E : 0);
                value.setText(ringName != null ? ringName + System.lineSeparator() + Math.round(f * 100) + "%" : Math.round(f * 100) + "%");
                return;
            }
            ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = f;
            ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = 1f - f;
            fill.requestLayout();
            int col = warnHigh ? (f > .85f ? 0xFFFF9A8F : f > .7f ? 0xFFFFD49A : Ui.INK)
                    : (f < .3f ? 0xFFFF9A8F : f < .5f ? 0xFFFFD49A : Ui.INK);
            ((android.graphics.drawable.GradientDrawable) fill.getBackground()).setColor(col);
            value.setText(text);
        }

        void set(long used, long total) {
            frac(total > 0 ? used / (float) total : 0f, gb(used) + " / " + gb(total) + " GB", true);
        }
    }

    /** Kokpit kadranı: çentikler, ışıklı yay, ibre, ortada değer. Yalnız değer değişince çizilir. */
    private final class Gauge extends View {
        private final android.graphics.Paint face = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                tick = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                track = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                arc = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                halo = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                needle = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                big = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                small = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final String label;
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1;
        private boolean warn;
        // animasyon: gösterilen değer hedefe kayar; ilk açılışta otomobil gibi sona süpürüp değere iner
        private float aFrom, aTo, chainTo = -1;
        private long aStart, aDur;
        private final long born = android.os.SystemClock.uptimeMillis();
        private final android.graphics.Paint sheen = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        Gauge(String label, int color) {
            super(MainActivity.this);
            this.label = label;
            this.color = color;
            tick.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            for (android.graphics.Paint p : new android.graphics.Paint[]{track, arc, halo}) { p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeCap(android.graphics.Paint.Cap.ROUND); }
            track.setColor(0x12FFFFFF);
            needle.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            big.setTypeface(Ui.clockBold);
            big.setColor(0xFFFFFFFF);
            big.setTextAlign(android.graphics.Paint.Align.CENTER);
            small.setTypeface(Ui.sans500);
            small.setColor(0xFF8B8F99);
            small.setTextAlign(android.graphics.Paint.Align.CENTER);
            small.setLetterSpacing(.3f);
        }

        void set(float v, boolean w) {
            if (Math.abs(v - f) < .005f && w == warn) return;
            boolean first = f < 0;
            f = v;
            warn = w;
            if (!Motion.on()) { aFrom = aTo = v; aDur = 0; invalidate(); return; }
            long now = android.os.SystemClock.uptimeMillis();
            if (first) { aFrom = 0; aTo = 1; aStart = now + 250; aDur = 760; chainTo = v; }   // açılış süpürmesi
            else { aFrom = shown(now); aTo = v; aStart = now; aDur = 900; chainTo = -1; }
            invalidate();
        }

        /** Şu an gösterilen değer (titreşimsiz). */
        private float shown(long now) {
            if (aDur <= 0 || now >= aStart + aDur) {
                if (chainTo >= 0 && aDur > 0) { aFrom = aTo; aTo = chainTo; chainTo = -1; aStart = now + 120; aDur = 980; return aFrom; }
                return aTo;
            }
            if (now < aStart) return aFrom;
            return aFrom + (aTo - aFrom) * Motion.IN_OUT.getInterpolation((now - aStart) / (float) aDur);
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float W = getWidth(), cx = W / 2f, cy = getHeight() / 2f, R = Math.min(W, getHeight()) / 2f - Ui.px(4);
            if (face.getShader() == null)
                face.setShader(new android.graphics.RadialGradient(cx, cy * .8f, R, 0xFF1F2025, 0xFF0B0B0D, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, R, face);
            tick.setColor(0x4DFFFFFF);
            for (int i = 0; i <= 30; i++) {
                double a = Math.toRadians(135 + 270.0 * i / 30);
                boolean major = i % 5 == 0;
                float L = Ui.px(major ? 16 : 8), r0 = R - Ui.px(8);
                tick.setStrokeWidth(Ui.px(major ? 3 : 1.5f));
                c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                        cx + (float) Math.cos(a) * (r0 - L), cy + (float) Math.sin(a) * (r0 - L), tick);
            }
            float ar = R - Ui.px(34);
            rf.set(cx - ar, cy - ar, cx + ar, cy + ar);
            track.setStrokeWidth(Ui.px(6));
            c.drawArc(rf, 135, 270, false, track);
            int col = warn ? 0xFFFF6B5E : color;
            long now = android.os.SystemClock.uptimeMillis();
            float base = Math.max(0, shown(now));
            boolean moving = aDur > 0 && (now < aStart + aDur || chainTo >= 0);
            float v = base;
            if (!moving && base > 0 && Motion.on())   // canlı ibre: fark edilmeyecek kadar küçük titreşim
                v = Math.max(0, Math.min(1, base + .0028f * (float) (Math.sin((now - born) / 610.0) + .6 * Math.sin((now - born) / 270.0 + 1))));
            if (v > 0) {
                halo.setStrokeWidth(Ui.px(16));
                halo.setColor((col & 0x00FFFFFF) | 0x30000000);
                c.drawArc(rf, 135, 270 * v, false, halo);
                arc.setStrokeWidth(Ui.px(6));
                arc.setColor(col);
                c.drawArc(rf, 135, 270 * v, false, arc);
                if (!moving && Motion.on()) {   // ara ara dolu yay boyunca yavaş bir ışık geçer
                    long cyc = (now - born) % 6400;
                    if (cyc < 2600) {
                        float t = Motion.IN_OUT.getInterpolation(cyc / 2600f);
                        float ang = 135 + 270 * v * t, bell = (float) Math.sin(Math.PI * t);
                        sheen.setStyle(android.graphics.Paint.Style.STROKE);
                        sheen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                        sheen.setStrokeWidth(Ui.px(6));
                        sheen.setColor(android.graphics.Color.argb(Math.round(170 * bell), 255, 255, 255));
                        float span = Math.min(16, 270 * v * .5f);
                        if (ang - 135 > 1) c.drawArc(rf, Math.max(135, ang - span), Math.min(span, ang - 135), false, sheen);
                    }
                }
            }
            double na = Math.toRadians(135 + 270 * v);
            float nl = ar - Ui.px(8);
            needle.setColor((col & 0x00FFFFFF) | 0x40000000);
            needle.setStrokeWidth(Ui.px(10));
            c.drawLine(cx, cy, cx + (float) Math.cos(na) * nl, cy + (float) Math.sin(na) * nl, needle);
            needle.setColor(col);
            needle.setStrokeWidth(Ui.px(4));
            c.drawLine(cx, cy, cx + (float) Math.cos(na) * nl, cy + (float) Math.sin(na) * nl, needle);
            tick.setColor(0xFF1B1C20);
            c.drawCircle(cx, cy, Ui.px(15), tick);
            big.setTextSize(Ui.px(46));
            c.drawText(Math.round((moving ? base : Math.max(0, f)) * 100) + "%", cx, cy + Ui.px(70), big);
            small.setTextSize(Ui.px(14));
            c.drawText(label, cx, cy + Ui.px(98), small);
            if (Motion.on() && isShown() && hasWindowFocus()) {
                Pulse.want(this, moving);   // ortak saat: süpürmede hızlı, sonra sakin
            }
        }
    }

    /** Kokpit Wi‑Fi çubukları: ekolayzer gibi, doluluk kadar turuncu yanar. */
    private final class Bars extends View {
        private final android.graphics.Paint on = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                onGlow = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                off = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                lite = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1, from, shownF;
        private long at;
        private final long born = android.os.SystemClock.uptimeMillis();

        Bars() {
            super(MainActivity.this);
            on.setColor(0xFFFF8A3D);
            onGlow.setColor(0x33FF8A3D);
            off.setColor(0xFF2A2B30);
        }

        void set(float v) {
            if (Math.abs(v - f) < .01f) return;
            from = f < 0 ? 0 : shownF;
            f = v;
            at = android.os.SystemClock.uptimeMillis() + (from == 0 ? 400 : 0);
            invalidate();
        }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            int n = 24;
            float gap = Ui.px(6), bw = (getWidth() - gap * (n - 1)) / n, H = getHeight();
            long now = android.os.SystemClock.uptimeMillis();
            boolean anim = Motion.on();
            float target = Math.max(0, f);
            float k = !anim ? 1 : Math.max(0, Math.min(1, (now - at) / 900f));
            shownF = from + (target - from) * Motion.OUT.getInterpolation(k);
            float lit = shownF * n;
            float t = (now - born) / 1000f;
            float wave = ((now - born) % 3400) / 3400f * 1.6f - .3f;   // soldan sağa geçen ışık
            for (int i = 0; i < n; i++) {
                float h = H * (.42f + .58f * ((i * 7) % 22) / 21f);
                boolean isOn = i < lit;
                if (isOn && anim) h = Math.min(H, h * (1 + .07f * (float) Math.sin(t * 1.7 + i * .55)));   // nefes alan çubuklar
                float x = i * (bw + gap);
                rf.set(x, H - h, x + bw, H);
                c.drawRoundRect(rf, Ui.px(2), Ui.px(2), off);
                if (!isOn) continue;
                float part = Math.min(1, lit - i);   // dolarken son çubuk yavaşça yanar
                onGlow.setAlpha(Math.round(0x33 * part));
                on.setAlpha(Math.round(255 * part));
                rf.inset(-Ui.px(2), -Ui.px(2));
                c.drawRoundRect(rf, Ui.px(3), Ui.px(3), onGlow);
                rf.inset(Ui.px(2), Ui.px(2));
                c.drawRoundRect(rf, Ui.px(2), Ui.px(2), on);
                if (anim) {
                    float d = (i + .5f) / n - wave;
                    float gl = (float) Math.exp(-d * d / .006f);
                    if (gl > .02f) { lite.setColor(android.graphics.Color.argb(Math.round(120 * gl * part), 255, 236, 214)); c.drawRoundRect(rf, Ui.px(2), Ui.px(2), lite); }
                }
            }
            if (anim) Pulse.want(this, k < 1);
        }
    }

    /** Kokpit saati: değişen rakam kilometre sayacı gibi yukarı kayar, iki nokta yavaşça nefes alır. */
    private final class RollClock extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.SUBPIXEL_TEXT_FLAG);
        private String now = "", prev = "";
        private long changed;
        private float slot, colonW, asc, desc;
        private final long born = android.os.SystemClock.uptimeMillis();

        RollClock(float sizePx) {
            super(MainActivity.this);
            p.setTypeface(Ui.clockBold);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(sizePx);
            p.setTextAlign(android.graphics.Paint.Align.CENTER);
            for (char d = '0'; d <= '9'; d++) slot = Math.max(slot, p.measureText(String.valueOf(d)));
            colonW = p.measureText(":") * 1.1f;
            android.graphics.Paint.FontMetrics fm = p.getFontMetrics();
            asc = -fm.ascent * .76f;
            desc = fm.descent * .3f;
        }

        void set(String t) {
            if (t.equals(now)) return;
            prev = now.length() == t.length() ? now : t;
            now = t;
            changed = android.os.SystemClock.uptimeMillis();
            invalidate();
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(Math.round(slot * 4 + colonW + Ui.px(12)), Math.round(asc + desc + Ui.px(24)));
        }

        /** Rakamın gösterilen genişliği: doğal genişlik ("1" dar), harf aralığı biraz sıkı. */
        private float wOf(char ch) { return p.measureText(String.valueOf(ch)) * .97f; }

        @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            if (now.length() != 5) return;
            long t = android.os.SystemClock.uptimeMillis();
            boolean anim = Motion.on();
            float k = !anim ? 1 : Math.max(0, Math.min(1, (t - changed) / 520f));
            float e = Motion.OUT.getInterpolation(k);
            float base = Ui.px(12) + asc, travel = asc * .62f;
            float total = colonW;
            for (int i = 0; i < 5; i++) if (i != 2) total += wOf(now.charAt(i));
            float x = (getWidth() - total) / 2f;
            c.save();
            c.clipRect(0, Ui.px(4), getWidth(), getHeight() - Ui.px(2));   // sayaç penceresi
            for (int i = 0; i < 5; i++) {
                float w = i == 2 ? colonW : wOf(now.charAt(i)), cx = x + w / 2;
                x += w;
                char nc = now.charAt(i), oc = prev.length() == 5 ? prev.charAt(i) : nc;
                if (i == 2) {   // iki nokta: 2,4 sn'de bir yumuşak nefes
                    float br = anim ? .45f + .55f * (float) (.5 + .5 * Math.cos((t - born) / 2400.0 * 2 * Math.PI)) : 1f;
                    p.setAlpha(Math.round(220 * br));
                    c.drawText(":", cx, base - asc * .05f, p);
                    continue;
                }
                if (oc == nc || k >= 1) {
                    p.setAlpha(255);
                    c.drawText(String.valueOf(nc), cx, base, p);
                    continue;
                }
                p.setAlpha(Math.round(255 * (1 - e)));
                c.drawText(String.valueOf(oc), cx, base - travel * e, p);
                p.setAlpha(Math.round(255 * e));
                c.drawText(String.valueOf(nc), cx, base + travel * (1 - e), p);
            }
            c.restore();
            if (anim) Pulse.want(this, k < 1);
        }
    }

    /** Halka gösterge (Cam / Konsol): yalnız değer değişince çizilir. */
    private final class Ring extends View {
        private final android.graphics.Paint bgP = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
                fgP = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private final android.graphics.RectF rf = new android.graphics.RectF();
        private float f = -1;

        Ring(int color, int stroke) {
            super(MainActivity.this);
            this.color = color;
            for (android.graphics.Paint p : new android.graphics.Paint[]{bgP, fgP}) {
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(stroke);
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            }
            bgP.setColor(0x2EFFFFFF);
            fgP.setColor(color);
        }

        void set(float v, int warn) {
            int c = warn != 0 ? warn : color;
            if (Math.abs(v - f) < .005f && fgP.getColor() == c) return;
            f = v;
            fgP.setColor(c);
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float h = fgP.getStrokeWidth() / 2f + 1;
            rf.set(h, h, getWidth() - h, getHeight() - h);
            c.drawArc(rf, 0, 360, false, bgP);
            if (f > 0) c.drawArc(rf, -90, 360 * f, false, fgP);
        }
    }

    private static String gb(long bytes) {
        return String.format(L.locale(), "%.1f", bytes / 1073741824.0);
    }

    private long availRam() {
        android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
        getSystemService(android.app.ActivityManager.class).getMemoryInfo(mi);
        return mi.availMem;
    }

    private void updateMeters() {
        updateFlow();
        if (kokStatus != null) {
            int m = SleepReceiver.remaining(this);
            kokStatus.setVisibility(m < 0 ? View.GONE : View.VISIBLE);
            kokStatus.setText(m < 0 ? "" : L.t("Ekran ", "Screen ") + (m >= 60 ? (m / 60) + " sa " + (m % 60) + " dk" : m + " dk") + L.t(" sonra kapanacak", " until it turns off"));
        }
        try {
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            getSystemService(android.app.ActivityManager.class).getMemoryInfo(mi);
            ramMeter.set(mi.totalMem - mi.availMem, mi.totalMem);
            android.os.StatFs fs = new android.os.StatFs(android.os.Environment.getDataDirectory().getPath());
            long total = fs.getTotalBytes();
            diskMeter.set(total - fs.getAvailableBytes(), total);
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (nc == null) netMeter.frac(0, "yok", false);
            else if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) netMeter.frac(1, "kablo", false);
            else if (android.os.Build.VERSION.SDK_INT < 29) netMeter.frac(1, "Wi-Fi", false);
            else {
                int dbm = nc.getSignalStrength();   // genelde -30 (çok iyi) .. -90 (zayıf)
                float q = Maint.pct(dbm) / 100f;
                netMeter.frac(q, "%" + Math.round(q * 100), false);
            }
        } catch (Exception ignored) { }
    }

    private final Runnable meterRunnable = new Runnable() {
        @Override public void run() { updateMeters(); ui.postDelayed(this, 3000); }
    };

    /** Arka planda bekleyen uygulamaları kapatır; ekrandaki uygulamaya ve temel servislere dokunmaz. */
    private void cleanRam() {
        if (cleaning) return;
        cleaning = true;
        final int seq = ++cleanSeq;
        say(cleanLabel, L.t("Boşaltılıyor…", "Freeing…"));
        final long before = availRam();
        // Bu Android sürümü uygulamaların başka uygulamaları kapatmasına izin vermiyor; "am kill-all" yalnızca
        // kabuktan çalışıyor. Bu yüzden cihazın kendi ağ ADB'sine bağlanıp komutu orada çalıştırıyoruz.
        ui.postDelayed(() -> { if (seq == cleanSeq && cleaning) say(cleanLabel, L.t("TV'deki izni onaylayın", "Accept the prompt on the TV")); }, 2500);
        runBg(() -> {
            String err = null;
            try {
                AdbLocal.shell(this, "am kill-all", 5555);
            } catch (AdbLocal.NeedsApproval e) {
                err = L.t("İzin onaylanmadı", "Permission not granted");
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "RAM boşalt", e);
                err = L.t("Ağ hata ayıklama kapalı", "Network debugging is off");
            }
            System.gc();
            try { Thread.sleep(1500); } catch (InterruptedException ignored) { }
            final long freed = Math.max(0, availRam() - before);
            final String fail = err;
            ui.post(() -> {
                if (isDestroyed() || seq != cleanSeq) return;
                cleaning = false;
                updateMeters();
                fillMaint();
                say(cleanLabel, fail != null ? fail : freed >= 1048576 ? (freed / 1048576) + L.t(" MB boşaldı", " MB freed") : L.t("Zaten boş", "Already free"));
                ui.postDelayed(() -> { if (seq == cleanSeq && !cleaning && cleanLabel != null) cleanLabel.setText(L.t("RAM boşalt", "Free up RAM")); }, 4000);
            });
        });
    }


    private TextView dockTip;


    /** Etiketi düğmenin tam üstünde ortalar. */
    private void showTip(View chip, String text) {
        int TL = Ui.theme.layout;
        if (TL == Theme.NOKTA) return;
        if (TL == Theme.TERMINAL || TL == Theme.BRAUN) { setStatus(text); return; }
        dockTip.setText(text);
        if (TL == Theme.AFIS && chip.getParent() == dock) {   // dikey şerit: ad simgenin sağında
            dockTip.post(() -> {
                int[] a = new int[2], m = new int[2];
                chip.getLocationInWindow(a);
                main.getLocationInWindow(m);
                dockTip.setTranslationX(a[0] - m[0] + chip.getWidth() + Ui.px(18));
                dockTip.setTranslationY(a[1] - m[1] + (chip.getHeight() - dockTip.getHeight()) / 2f);
                dockTip.animate().alpha(1f).setDuration(150).start();
            });
            return;
        }
        dockTip.post(() -> {
            int[] a = new int[2], m = new int[2];
            chip.getLocationInWindow(a);
            main.getLocationInWindow(m);
            float cx = a[0] - m[0] + chip.getWidth() / 2f;
            float top = a[1] - m[1] - chip.getHeight() * Math.max(0f, chip.getScaleY() - 1f) / 2f;
            dockTip.setTranslationX(cx - dockTip.getWidth() / 2f);
            dockTip.setTranslationY(top - dockTip.getHeight() - Ui.px(14));
            dockTip.animate().alpha(1f).setDuration(150).start();
        });
    }

    // ------------------------------------------------------------------ uygulamalar
    /** Set when a package was added, removed or changed: the next resume rescans. */
    private boolean appsDirty;
    /** The grid of all apps is out of date: rebuilt when the drawer opens. */
    private boolean gridDirty = true;
    private long appsScannedAt;
    private int appsScanSeq;

    private void loadApps() {
        List<AppItem> list = scanApps();
        apps.clear();
        apps.addAll(list);
        resortApps();
        appsDirty = false;
        appsScannedAt = android.os.SystemClock.elapsedRealtime();
    }

    /** Scans in the background and swaps the list in on the main thread; a newer scan wins. */
    private void reloadAppsAsync() {
        final int seq = ++appsScanSeq;
        appsDirty = false;
        runBg(() -> {
            final List<AppItem> list = scanApps();
            postUi(() -> {
                if (seq != appsScanSeq) return;
                apps.clear();
                apps.addAll(list);
                resortApps();
                appsScannedAt = android.os.SystemClock.elapsedRealtime();
                rebuildShelf(false, true);
                gridDirty = true;
                if (drawer != null && drawer.getVisibility() == View.VISIBLE) { rebuildGrid(); focusFirstTile(); }
            });
        });
    }

    /** Most used first, then watching apps before tools, then by name. */
    private void resortApps() {
        final Collator col = Collator.getInstance(L.locale());
        final List<String> pinned = ShelfOrder.parse(prefs.getString(ShelfOrder.PREF, ""));
        apps.sort((a, b) -> {
            int pa = pinned.indexOf(a.pkg), pb = pinned.indexOf(b.pkg);   // the user's order first
            if (pa >= 0 || pb >= 0) return pa < 0 ? 1 : pb < 0 ? -1 : Integer.compare(pa, pb);
            int d = Integer.compare(count(b.pkg), count(a.pkg));
            if (d != 0) return d;
            d = Integer.compare(priority(a.pkg), priority(b.pkg));
            return d != 0 ? d : col.compare(a.label, b.label);
        });
    }

    /** Every launchable app with its label, icon and banner. Safe off the main thread. */
    private List<AppItem> scanApps() {
        PackageManager pm = getPackageManager();
        Map<String, ResolveInfo> found = new HashMap<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                String p = ri.activityInfo.packageName;
                if (p.equals(getPackageName()) || found.containsKey(p) || !Lock.shows(this, p)) continue;
                found.put(p, ri);
            }
        }
        List<AppItem> out = new ArrayList<>();
        java.util.Map<String, String> names = AppNames.parse(prefs.getString(AppNames.PREF, ""));
        for (ResolveInfo ri : found.values()) {
            String p = ri.activityInfo.packageName;
            CharSequence label = names.containsKey(p) ? names.get(p) : ri.loadLabel(pm);
            Drawable icon;
            icon = AppIcons.icon(this, p);
            if (icon == null) icon = ri.loadIcon(pm);
            AppItem item = new AppItem(p, label == null ? p : label.toString(), icon);
            try {
                Drawable banner = ri.activityInfo.loadBanner(pm);
                if (banner == null) banner = pm.getApplicationBanner(p);
                item.banner = banner;
            } catch (Exception ignored) { }
            item.system = (ri.activityInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
            out.add(item);
        }
        return out;
    }

    /** Hiç kullanım yokken başlangıç sırası: izleme uygulamaları önde, araçlar sonda. */
    private static int priority(String pkg) {
        switch (pkg) {
            case "com.google.android.youtube.tv": return 0;
            case "com.netflix.ninja": case "com.disney.disneyplus": case "com.amazon.amazonvideo.livingroom": return 1;
            case "com.android.vending": return 2;
            case "com.instantbits.cast.receiver": case "com.mitv.videoplayer": return 3;
            case "com.android.tv.settings": return 9;
            default: return 5;
        }
    }

    private int count(String pkg) { return prefs.getInt("cnt_" + pkg, 0); }

    private Set<String> hidden() { return new HashSet<>(prefs.getStringSet("hidden", new HashSet<>())); }

    private boolean shelfDeferred;

    private void flushDeferredShelf() {
        if (shelfDeferred && !panelOpen() && readerPanel == null && (drawer == null || drawer.getVisibility() != View.VISIBLE)) {
            shelfDeferred = false;
            rebuildShelf(false, true);
        }
    }

    private void rebuildShelf(boolean force) { rebuildShelf(force, false); }

    private void rebuildShelf(boolean force, boolean keepFocus) {
        if (shelf == null) return;
        if (keepFocus && (panelOpen() || readerPanel != null || (drawer != null && drawer.getVisibility() == View.VISIBLE))) {
            shelfDeferred = true;
            return;
        }
        Set<String> hid = hidden();
        StringBuilder sig = new StringBuilder();
        List<AppItem> list = new ArrayList<>();
        // rafta yalnızca kullanıcı uygulamaları ve izleme uygulamaları; sistem uygulamaları alt menüde / Tüm uygulamalar'da
        for (AppItem a : apps) if (!hid.contains(a.pkg) && (!a.system || a.isMedia()) && list.size() < shelfMax) { list.add(a); sig.append(a.pkg).append(','); }
        if (!force && sig.toString().equals(shelfSignature)) return;
        shelfDeferred = false;
        shelfSignature = sig.toString();

        View cur = getCurrentFocus();
        boolean inShelf = cur != null && cur.getParent() == shelf;
        String prevPkg = (inShelf && cur instanceof Card && ((Card) cur).app != null) ? ((Card) cur).app.pkg : null;
        int prevIdx = inShelf ? shelf.indexOfChild(cur) : -1;

        shelf.removeAllViews();
        lastCard = null;
        final int L = Ui.theme.layout;
        final boolean rowNav = !shelfVertical && L != Theme.DOCKBAR && L != Theme.GRID && L != Theme.BOARD;
        for (int i = 0; i < list.size(); i++) {
            final AppItem a = list.get(i);
            final Card card = new Card(this, a, cardStyle, cardWidth);
            final int index = i;
            card.setOnClickListener(v -> launch(a));
            card.setOnLongClickListener(v -> { appMenu(a, true); return true; });
            card.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    lastCard = card;
                    scrollShelfTo(index);
                    cardFocused(card, a);
                    if (L == Theme.TERMINAL) setStatus(app.sedir.home.L.t("ÇALIŞTIR ", "RUN ") + a.label.toUpperCase(app.sedir.home.L.locale()) + "  <GO>");
                    if (isTipOwner(card)) showTip(card, a.label);
                } else ui.postDelayed(() -> { if (!isTipOwner(getCurrentFocus())) dockTip.animate().alpha(0f).setDuration(150).start(); }, 30);
            });
            if (rowNav) card.setOnKeyListener((v, code, e) -> {
                if (L == Theme.KONSOL && code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN
                        && konCards != null && konCards.getChildCount() > 0) { konCards.getChildAt(0).requestFocus(); return true; }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && e.getAction() == KeyEvent.ACTION_DOWN && dock != null && dock.isAttachedToWindow() && dock.getOrientation() == LinearLayout.HORIZONTAL) {
                    View target = NAV_MEMORY && lastDock != null && lastDock.isAttachedToWindow() ? lastDock : nearestChild(dock, v);
                    if (target != null) { target.requestFocus(); return true; }
                }
                // yukarı: kartın üstündeki haber kutusu
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && L == Theme.KONSOL) return true;
                if (code == KeyEvent.KEYCODE_DPAD_UP && e.getAction() == KeyEvent.ACTION_DOWN && hub.getParent() != null) return hub.focusAbove(v);
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (shelfVertical) lp.bottomMargin = Ui.px(cardStyle == Card.TROW ? 0 : 8);
            else if (cardStyle == Card.POSTER) lp.leftMargin = lp.rightMargin = Ui.px(8);
            else if (cardStyle == Card.BKEY) lp.leftMargin = lp.rightMargin = Ui.px(10);
            else lp.leftMargin = lp.rightMargin = Ui.px(cardStyle == Card.DOCK || cardStyle == Card.KTILE ? 8 : cardStyle == Card.SQUARE ? 10 : cardStyle == Card.ART ? 15 : 13);
            shelf.addView(card, lp);
        }
        if (drawer != null && drawer.getVisibility() != View.VISIBLE && picker == null && !panelOpen() && readerPanel == null) {
            if (keepFocus) {
                if (inShelf && shelf.getChildCount() > 0) {
                    int target = Math.max(0, Math.min(prevIdx, list.size() - 1));
                    if (prevPkg != null) {
                        for (int i = 0; i < list.size(); i++) {
                            if (prevPkg.equals(list.get(i).pkg)) { target = i; break; }
                        }
                    }
                    final int t = target;
                    shelf.getChildAt(t).requestFocus();
                    shelf.post(() -> scrollShelfTo(t));
                } else if (inShelf) {
                    focusFirstCard();
                }
            } else {
                if (shelfScroll != null) shelfScroll.scrollTo(0, 0);
                focusBack();
            }
        }
    }

    private void focusFirstCard() {
        if (picker != null) return;
        if (shelf != null && shelf.getChildCount() > 0) shelf.getChildAt(0).requestFocus();
        else if (actionRow != null && actionRow.getChildCount() > 0) actionRow.getChildAt(0).requestFocus();
        else if (!modApps.isEmpty()) modApps.get(0).requestFocus();
        else if (dock != null && dock.isAttachedToWindow() && dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
    }

    /** Odaklanan kartın son konumunu (yalnız o geniş, diğerleri dar) hesaplayıp rafı kaydırır. */
    private void scrollShelfTo(int index) {
        View c = shelf.getChildAt(index);
        if (c == null || shelfScroll == null) return;
        int left = c.getLeft(), right = c.getRight();
        int view = shelfScroll.getWidth(), x = shelfScroll.getScrollX(), margin = Ui.px(89);
        if (right > x + view - margin) shelfScroll.smoothScrollTo(right - view + margin, 0);
        else if (left - margin < x) shelfScroll.smoothScrollTo(Math.max(0, left - margin), 0);
    }

    private void launchPkg(String pkg, String label) {
        if (Folders.isRow(pkg)) {   // a folder on a theme's row: All apps, inside that folder
            openDrawer();
            openFolder(pkg.substring(Folders.ROW.length()));
            return;
        }
        if (!Lock.allowed(this, pkg)) { Lock.ask(this, label + L.t(" kilitli.", " is locked."), () -> launchPkg(pkg, label), null); return; }
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null) { Toast.makeText(this, label + L.t(" bulunamadı", " not found"), Toast.LENGTH_SHORT).show(); return; }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) { Toast.makeText(this, L.t("Açılamadı: ", "Couldn't open: ") + label, Toast.LENGTH_SHORT).show(); }
    }


    private void launch(AppItem a) {
        if (!Lock.allowed(this, a.pkg)) {   // child or business mode: an app outside the list needs the PIN
            Lock.ask(this, a.label + L.t(" kilitli.", " is locked."), () -> launch(a), null);
            return;
        }
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(a.pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(a.pkg);
        if (i == null) { Toast.makeText(this, L.t("Açılamadı: ", "Couldn't open: ") + a.label, Toast.LENGTH_SHORT).show(); return; }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (a.pkg.startsWith("com.google.android.youtube")) {
            // YouTube eski görevi (ör. bir alarmın açtığı canlı yayın) geri getirmesin: temiz görev, ana sayfa
            i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/")).setPackage(a.pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            if (getPackageManager().resolveActivity(i, 0) == null) {
                Intent l = pm.getLeanbackLaunchIntentForPackage(a.pkg);
                if (l == null) l = pm.getLaunchIntentForPackage(a.pkg);
                i = l.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            }
        }
        try {
            startActivity(i);
            prefs.edit().putInt("cnt_" + a.pkg, count(a.pkg) + 1).apply();
        } catch (Exception e) {
            Toast.makeText(this, L.t("Açılamadı: ", "Couldn't open: ") + a.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void appMenu(AppItem a, boolean fromShelf) {
        final boolean isHidden = hidden().contains(a.pkg);
        String toggle = isHidden ? L.t("Rafa ekle", "Add to shelf") : L.t("Raftan kaldır", "Remove from shelf");
        boolean del = canUninstall(a.pkg);
        String folderItem = Folders.folderOf(Folders.parse(prefs.getString(Folders.PREF, "")), a.pkg) != null
                ? L.t("Klasörden çıkar", "Take out of the folder") : L.t("Klasöre koy…", "Put in a folder…");
        String[] items = del ? new String[]{L.t("Aç", "Open"), toggle, L.t("Uygulama bilgisi", "App info"), L.t("Rafın başına al", "Put first on the row"), L.t("Yeniden adlandır", "Rename"), folderItem, L.t("Simgeyi değiştir", "Change icon"), L.t("Kaldır", "Uninstall")}
                : new String[]{L.t("Aç", "Open"), toggle, L.t("Uygulama bilgisi", "App info"), L.t("Rafın başına al", "Put first on the row"), L.t("Yeniden adlandır", "Rename"), folderItem, L.t("Simgeyi değiştir", "Change icon")};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(a.label)
                .setItems(items, (d, which) -> {
                    if (which == 0) launch(a);
                    else if (which == 1) {
                        Set<String> h = hidden();
                        if (isHidden) h.remove(a.pkg); else h.add(a.pkg);
                        prefs.edit().putStringSet("hidden", h).apply();
                        rebuildShelf(true);
                        rebuildGrid();
                        if (!fromShelf) focusFirstTile();
                        // a theme's app row is built with the home screen: rebuild it once All apps closes
                        if (drawer != null && drawer.getVisibility() == View.VISIBLE) skAppsStale = true; else recreate();
                    } else if (which == 2) appInfo(a.pkg);
                    else if (which == 3) {
                        Set<String> h = hidden();
                        if (h.remove(a.pkg)) prefs.edit().putStringSet("hidden", h).apply();
                        List<String> row = new ArrayList<>();
                        for (String[] t : skAppList(99)) row.add(t[0]);
                        if (!row.contains(a.pkg)) row.add(a.pkg);
                        prefs.edit().putString(ShelfOrder.PREF, String.join(",", ShelfOrder.move(row, a.pkg, ShelfOrder.FIRST))).apply();
                        resortApps();
                        rebuildShelf(true);
                        if (drawer != null && drawer.getVisibility() == View.VISIBLE) skAppsStale = true; else recreate();
                        Toast.makeText(this, L.t("Rafın başında", "First on the row"), Toast.LENGTH_SHORT).show();
                    } else if (which == 4) renameApp(a.pkg, a.label);
                    else if (which == 5) folderMenu(a);
                    else if (which == 6) changeIcon(a.pkg, a.label);
                    else uninstall(a.pkg);
                })
                .show();
    }

    private void openSettings(String action) {
        try {
            startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception ignored) { Toast.makeText(this, L.t("Ayarlar açılamadı", "Couldn't open Settings"), Toast.LENGTH_SHORT).show(); }
        }
    }

    // ------------------------------------------------------------------ tüm uygulamalar
    private void buildDrawer() {
        drawer = new FrameLayout(this);
        drawer.setBackgroundColor(0xF50A090D);
        drawer.setVisibility(View.GONE);
        drawer.setAlpha(0f);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setPadding(Ui.px(120), Ui.px(100), Ui.px(120), Ui.px(80));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout title = new LinearLayout(this);
        TextView t1 = Ui.text(this, Ui.serifLight, 68, Ui.INK);
        t1.setText(L.t("Tüm ", "All "));
        TextView t2 = Ui.text(this, Ui.serifItalic, 68, Ui.ACCENT);
        t2.setText(L.t("uygulamalar", "apps"));
        drawerT1 = t1;
        drawerT2 = t2;
        title.addView(t1);
        title.addView(t2);
        col.addView(title);
        TextView sub = Ui.text(this, Ui.sans500, 19, Ui.INK_DIM);
        sub.setText(L.t("Basılı tutarak rafa ekleyebilir ya da raftan kaldırabilirsiniz   ·   Geri: kapat", "Press and hold to add to or remove from the shelf   ·   Back: close"));
        drawerSub = sub;
        sub.setPadding(0, Ui.px(14), 0, Ui.px(44));
        col.addView(sub);
        grid = new GridLayout(this);
        grid.setColumnCount(6);
        grid.setClipChildren(false);
        col.addView(grid);
        sv.addView(col);
        drawer.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
    }

    private void rebuildGrid() {
        gridDirty = false;
        grid.removeAllViews();
        Set<String> hid = hidden();
        int gap = Ui.px(26);
        int tileW = (screenW - Ui.px(240) - 5 * gap) / 6;
        List<AppItem> sorted = new ArrayList<>(apps);
        final Collator col = Collator.getInstance(L.locale());
        sorted.sort((a, b) -> col.compare(a.label, b.label));
        // folders: in All apps, a folder's apps sit behind its tile; inside a folder only its apps show
        final Map<String, List<String>> folders = Folders.parse(prefs.getString(Folders.PREF, ""));
        if (openFolder != null && !folders.containsKey(openFolder)) openFolder = null;
        int at = 0;
        if (openFolder != null) {
            drawerT1.setText(L.t("Klasör ", "Folder "));
            drawerT2.setText(openFolder);
            drawerSub.setText(L.t("Basılı tutunca: klasörden çıkar   ·   Geri: Tüm uygulamalar", "Press and hold: take out of the folder   ·   Back: All apps"));
            List<String> in = folders.get(openFolder);
            List<AppItem> keep = new ArrayList<>();
            for (AppItem a : sorted) if (in.contains(a.pkg)) keep.add(a);
            sorted = keep;
            grid.addView(folderTile(L.t("Geri", "Back"), L.t("Tüm uygulamalar", "All apps"), null, this::closeFolder, null), gridLp(at++, tileW, gap));
        } else {
            drawerT1.setText(L.t("Tüm ", "All "));
            drawerT2.setText(L.t("uygulamalar", "apps"));
            drawerSub.setText(L.t("Basılı tutarak rafa ekleyebilir, klasöre koyabilirsiniz   ·   Geri: kapat", "Press and hold to add to the shelf or put in a folder   ·   Back: close"));
            List<String> names = new ArrayList<>(folders.keySet());
            names.sort(col::compare);
            for (final String name : names) {
                List<AppItem> in = new ArrayList<>();
                for (AppItem a : sorted) if (folders.get(name).contains(a.pkg)) in.add(a);
                if (in.isEmpty()) continue;   // its apps were uninstalled
                grid.addView(folderTile(name, in.size() + L.t(" uygulama", in.size() == 1 ? " app" : " apps"), in,
                        () -> openFolder(name), () -> folderHold(name)), gridLp(at++, tileW, gap));
            }
            List<AppItem> loose = new ArrayList<>();
            for (AppItem a : sorted) if (Folders.folderOf(folders, a.pkg) == null) loose.add(a);
            sorted = loose;
        }
        for (int i = 0; i < sorted.size(); i++) {
            final AppItem a = sorted.get(i);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setFocusable(true);
            tile.setClickable(true);
            tile.setPadding(Ui.px(28), Ui.px(28), Ui.px(28), Ui.px(28));
            final android.graphics.drawable.GradientDrawable tbg = Ui.rounded(22, 0x0FFFFFFF, Ui.LINE);
            tile.setBackground(tbg);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            iv.setBackground(Ui.rounded(18, a.color, 0));
            iv.setClipToOutline(true);
            tile.addView(iv, new LinearLayout.LayoutParams(Ui.px(64), Ui.px(64)));
            TextView tv = Ui.text(this, Ui.sans600, 21, Ui.INK);
            tv.setText(a.label);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setPadding(0, Ui.px(20), 0, 0);
            tile.addView(tv);
            final TextView badge = Ui.text(this, Ui.sans500, 15, Ui.INK_DIM);
            badge.setText(hid.contains(a.pkg) ? L.t("Rafta değil", "Not on shelf") : L.t("Rafta", "On shelf"));
            badge.setPadding(0, Ui.px(6), 0, 0);
            tile.addView(badge);
            tile.setTag(R.id.sedir_pkg, a.pkg);
            tile.setOnClickListener(v -> launch(a));
            tile.setOnLongClickListener(v -> { appMenu(a, false); return true; });
            tile.setOnFocusChangeListener((v, has) -> {
                tbg.setColor(has ? Ui.INK : 0x0FFFFFFF);
                tv.setTextColor(has ? Ui.DARK : Ui.INK);
                badge.setTextColor(has ? 0x9914121A : Ui.INK_DIM);
                v.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(180).start();
            });
            grid.addView(tile, gridLp(at++, tileW, gap));
        }
    }

    private static GridLayout.LayoutParams gridLp(int i, int tileW, int gap) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = tileW;
        lp.setMargins(0, 0, (i % 6 == 5) ? 0 : gap, gap);
        return lp;
    }

    /** A folder tile (up to four of its apps' icons) or, with no apps, the "Back" tile inside a folder. */
    private View folderTile(String name, String badgeText, List<AppItem> in, Runnable click, Runnable hold) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setPadding(Ui.px(28), Ui.px(28), Ui.px(28), Ui.px(28));
        final android.graphics.drawable.GradientDrawable tbg = Ui.rounded(22, 0x1AFFFFFF, Ui.LINE);
        tile.setBackground(tbg);
        View icon;
        if (in != null) {
            GridLayout mini = new GridLayout(this);
            mini.setColumnCount(2);
            mini.setPadding(Ui.px(4), Ui.px(4), Ui.px(4), Ui.px(4));
            mini.setBackground(Ui.rounded(18, 0x26FFFFFF, 0));
            for (int k = 0; k < Math.min(4, in.size()); k++) {
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(in.get(k).icon);
                GridLayout.LayoutParams ml = new GridLayout.LayoutParams();
                ml.width = Ui.px(26);
                ml.height = Ui.px(26);
                ml.setMargins(Ui.px(1), Ui.px(1), Ui.px(1), Ui.px(1));
                mini.addView(iv, ml);
            }
            icon = mini;
        } else {
            TextView arrow = Ui.text(this, Ui.sans600, 40, Ui.INK);
            arrow.setText("‹");
            arrow.setGravity(Gravity.CENTER);
            arrow.setBackground(Ui.rounded(18, 0x26FFFFFF, 0));
            icon = arrow;
        }
        tile.addView(icon, new LinearLayout.LayoutParams(Ui.px(64), Ui.px(64)));
        TextView tv = Ui.text(this, Ui.sans600, 21, Ui.INK);
        tv.setText(name);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(0, Ui.px(20), 0, 0);
        tile.addView(tv);
        final TextView badge = Ui.text(this, Ui.sans500, 15, Ui.INK_DIM);
        badge.setText(badgeText);
        badge.setPadding(0, Ui.px(6), 0, 0);
        tile.addView(badge);
        tile.setContentDescription(in != null ? L.t("Klasör: ", "Folder: ") + name : name);
        tile.setTag(R.id.sedir_pkg, in != null ? "folder:" + name : "folder-back");
        tile.setOnClickListener(v -> click.run());
        if (hold != null) tile.setOnLongClickListener(v -> { hold.run(); return true; });
        final View iconView = icon;
        tile.setOnFocusChangeListener((v, has) -> {
            tbg.setColor(has ? Ui.INK : 0x1AFFFFFF);
            tv.setTextColor(has ? Ui.DARK : Ui.INK);
            iconView.setBackground(Ui.rounded(18, has ? 0x1F14121A : 0x26FFFFFF, 0));   // stays visible on the light focused tile
            if (iconView instanceof TextView) ((TextView) iconView).setTextColor(has ? Ui.DARK : Ui.INK);
            badge.setTextColor(has ? 0x9914121A : Ui.INK_DIM);
            v.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(180).start();
        });
        return tile;
    }

    private void openFolder(String name) {
        openFolder = name;
        android.util.Log.i("SedirHome", "folder open: " + name);
        rebuildGrid();
        focusFirstTile();
    }

    private void closeFolder() {
        String was = openFolder;
        openFolder = null;
        rebuildGrid();
        focusGridTag("folder:" + was);
    }

    private void focusGridTag(String tag) {
        for (int i = 0; i < grid.getChildCount(); i++)
            if (tag.equals(grid.getChildAt(i).getTag(R.id.sedir_pkg))) { grid.getChildAt(i).requestFocus(); return; }
        focusFirstTile();
    }

    private void saveFolders(String stored) {
        prefs.edit().putString(Folders.PREF, stored).apply();
        android.util.Log.i("SedirHome", "folders: " + stored.replace("\n", " | "));
    }

    /** "Put in a folder" / "Take out of the folder" from an app's menu in All apps. */
    private void folderMenu(AppItem a) {
        final String stored = prefs.getString(Folders.PREF, "");
        final Map<String, List<String>> folders = Folders.parse(stored);
        String now = Folders.folderOf(folders, a.pkg);
        if (now != null) {
            saveFolders(Folders.put(stored, a.pkg, null));
            rebuildGrid();
            if (openFolder != null) focusFirstTile(); else focusGridTag(a.pkg);
            Toast.makeText(this, L.t("Klasörden çıkarıldı", "Taken out of the folder"), Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> names = new ArrayList<>(folders.keySet());
        names.sort(Collator.getInstance(L.locale())::compare);
        List<String> items = new ArrayList<>(names);
        items.add(L.t("Yeni klasör…", "New folder…"));
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Klasöre koy: ", "Put in a folder: ") + a.label)
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    if (which < names.size()) putInFolder(a, names.get(which));
                    else askFolderName(L.t("Yeni klasör", "New folder"), "", name -> putInFolder(a, name));
                })
                .show();
    }

    private void putInFolder(AppItem a, String folder) {
        saveFolders(Folders.put(prefs.getString(Folders.PREF, ""), a.pkg, folder));
        rebuildGrid();
        focusGridTag("folder:" + folder);
        Toast.makeText(this, folder + L.t(" klasöründe", ": in the folder"), Toast.LENGTH_SHORT).show();
    }

    /** Long press on a folder: rename it or break it up (its apps go back to All apps). */
    private void folderHold(String name) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(name)
                .setItems(new String[]{L.t("Aç", "Open"), L.t("Yeniden adlandır", "Rename"), L.t("Klasörü dağıt (uygulamalar kalır)", "Break up the folder (the apps stay)"),
                        folderOnRow(name) ? L.t("Raftan kaldır", "Take off the row") : L.t("Rafa koy", "Put on the row")}, (d, which) -> {
                    if (which == 0) openFolder(name);
                    else if (which == 1) askFolderName(L.t("Klasörü yeniden adlandır", "Rename the folder"), name, to -> {
                        saveFolders(Folders.rename(prefs.getString(Folders.PREF, ""), name, to));
                        setRow(Folders.renameOnRow(ShelfOrder.parse(prefs.getString(ShelfOrder.PREF, "")), name, to));
                        rebuildGrid();
                        focusGridTag("folder:" + to);
                    });
                    else if (which == 2) {
                        saveFolders(Folders.dissolve(prefs.getString(Folders.PREF, ""), name));
                        setRow(Folders.renameOnRow(ShelfOrder.parse(prefs.getString(ShelfOrder.PREF, "")), name, null));
                        rebuildGrid();
                        focusFirstTile();
                    } else {
                        if (folderOnRow(name)) folderOffRow(name);
                        else {
                            List<String> row = new ArrayList<>();
                            for (String[] t : skAppList(99)) row.add(t[0]);
                            row.add(0, Folders.ROW + name);
                            setRow(row);
                            Toast.makeText(this, L.t("Rafın başında", "First on the row"), Toast.LENGTH_SHORT).show();
                        }
                        skAppsStale = true;   // the theme's row is rebuilt when All apps closes
                    }
                })
                .show();
    }

    private boolean folderOnRow(String name) { return ShelfOrder.parse(prefs.getString(ShelfOrder.PREF, "")).contains(Folders.ROW + name); }

    private void folderOffRow(String name) {
        setRow(Folders.renameOnRow(ShelfOrder.parse(prefs.getString(ShelfOrder.PREF, "")), name, null));
    }

    private void setRow(List<String> row) {
        prefs.edit().putString(ShelfOrder.PREF, String.join(",", row)).apply();
        android.util.Log.i("SedirHome", "row order: " + String.join(",", row.subList(0, Math.min(8, row.size()))));
    }

    private void askFolderName(String title, String now, java.util.function.Consumer<String> then) {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setText(now);
        in.setSelectAllOnFocus(true);
        in.setHint(L.t("Örneğin Oyunlar", "For example Games"));
        in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(Folders.MAX_NAME)});
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(Ui.px(48), Ui.px(12), Ui.px(48), 0);
        box.addView(in);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(L.t("Kaydet", "Save"), (d, w) -> {
                    String name = Folders.cleanName(in.getText().toString());
                    if (name != null) then.accept(name);
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show();
        in.requestFocus();
    }

    private void openDrawer() {
        main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        if (gridDirty) rebuildGrid();
        drawer.setVisibility(View.VISIBLE);
        drawer.animate().alpha(1f).setDuration(300).start();
        focusFirstTile();
    }

    private void focusFirstTile() {
        if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
    }

    /** An app was taken off or put back on the shelf while All apps was open. */
    private boolean skAppsStale;

    private void closeDrawer() {
        if (openFolder != null) { openFolder = null; gridDirty = true; }
        drawer.animate().alpha(0f).setDuration(250).withEndAction(() -> {
            drawer.setVisibility(View.GONE);
            flushDeferredShelf();
            if (skAppsStale) { skAppsStale = false; recreate(); }
        }).start();
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        focusBack();   // back to "All apps" (v2 themes have no v1 dock; this used to throw)
    }

    // ------------------------------------------------------------------ saat
    private final Runnable tickRunnable = this::tick;
    private boolean colonDim;
    private String clockText = "";

    private void setClock() {
        android.text.SpannableString sp = new android.text.SpannableString(clockText);
        if (clockText.length() == 5)
            sp.setSpan(new android.text.style.ForegroundColorSpan(ufuk() && hours != null ? (hours.getCurrentTextColor() & 0xFFFFFF) | (colonDim ? 0x40000000 : 0xCC000000) : Ui.theme.layout == Theme.TERMINAL ? (colonDim ? 0x40FFB000 : 0xFFFFB000) : Ui.pack != null && Ui.pack.studio != null ? (Ui.pack.studio.ink & 0xFFFFFF) | (colonDim ? 0x40000000 : 0xCC000000) : Ui.w(colonDim ? 0x40FFFFFF : 0xCCFFFFFF)), 2, 3, 0);
        if (hours != null) hours.setText(sp);
        if (kokClock != null) kokClock.set(clockText);
        if (noktaClock != null) noktaClock.set(clockText, colonDim);
        if (boardClock != null) boardClock.set(clockText);
        modUpdateClock();
    }
    private final Runnable blinkRunnable = new Runnable() {
        @Override public void run() {
            colonDim = !colonDim;
            setClock();   // animasyonsuz: saniyede tek kare
            if (braunClock != null) braunClock.invalidate();
            ui.postDelayed(this, 1000);
        }
    };

    private void tick() {
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY), m = c.get(Calendar.MINUTE);
        clockText = String.format(Locale.US, "%02d:%02d", h, m);
        setClock();
        dateText = DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)];
        if (kokFlow != null && kokDay != null) kokDay.setText(dateText);
        updateDate();
        updateGreet(h);
        refreshDevices();
        if (prefs.getInt("wall", -1) < 0) showWallpaper(false); // otomatik modda saate göre değişir
        ufUpdateSky(true);   // Şafak: the light of the new minute
        if (lzScene != null) lzScene.setClock(h, m, dateText.toUpperCase(L.locale()));
        flUpdateTime();
        czUpdateTime();
        dkUpdateTime();
        adUpdateTime();
        prayerTick(h * 60 + m);
        ui.removeCallbacks(tickRunnable);
        ui.postDelayed(tickRunnable, 60000 - (c.get(Calendar.SECOND) * 1000L + c.get(Calendar.MILLISECOND)) + 50);
        ui.removeCallbacks(blinkRunnable);
        ui.postDelayed(blinkRunnable, 1000);
    }

    // ------------------------------------------------------------------ arka plan
    static final String CUSTOM_WALL = "custom_wall.jpg";
    static final int CUSTOM_INDEX = 100;
    private static java.lang.ref.WeakReference<MainActivity> instance;

    /** Theme chosen on the settings screen. */
    static MainActivity live() { return instance == null ? null : instance.get(); }

    void phoneTheme(int i) { ui.post(() -> commitTheme(i)); }

    /** Applies a theme package received via {@link ThemeDropActivity} and redraws the home screen. */
    void applyImportedTheme(String id) { ui.post(() -> { if (!isFinishing() && !isDestroyed() && resumed) switchToImportedTheme(id); }); }

    private void switchToImportedTheme(String id) {
        ThemeDropActivity.pendingThemeId = null;
        ThemePacks.invalidate();
        ThemePack p = ThemePacks.get(this, id);
        if (!p.id.equals(prefs.getString("theme_id", ""))) saveThemeChoice(p.id);
        else prefs.edit().putInt("wall", -1).apply();
        closePicker();
        previewWall = -2;
        Ui.applyPack(this, p);
        rebuildAll();
        focusBack();
    }

    // ------------------------------------------------------------------ Sedir Studio on the TV

    private StudioEditor studioEd;
    /** The design's own folder; {@code studioExists} is false for a design that is not saved yet. */
    private java.io.File studioRoot;
    private boolean studioExists, studioPreviewPosted, studioPreviewBg;
    private org.json.JSONObject studioPending;

    /** Opens the remote-driven editor on the current Studio design, or on a new one when the theme is not a Studio design. */
    void openStudioEditor() {
        if (studioEd != null || setup != null || isFinishing()) return;
        if (picker != null) cancelPicker(savedThemeIndex());
        ThemePack cur = Ui.pack;
        // An older Studio pack measured Y from the font's line box: keep its clock and date where they are on screen.
        float k = screenW == 0 ? 1 : 1920f / screenW;
        float clockGap = cur.studio != null && !cur.studio.glyphTop && hours != null ? topGap(hours) * k : 0;
        float dateGap = cur.studio != null && !cur.studio.glyphTop && date != null ? topGap(date) * k : 0;
        runBg(() -> {
            try {
                String src = ThemePacks.studioSource(cur);
                org.json.JSONObject raw;
                java.io.File dir;
                boolean exists = src != null;
                if (exists) { raw = new org.json.JSONObject(src); dir = new java.io.File(cur.root); }
                else {
                    String id = "studio-tv-" + Long.toString(System.currentTimeMillis() / 1000, 36);
                    raw = StudioEditor.blank(id, L.t("Stüdyom", "My studio"));
                    dir = new java.io.File(new java.io.File(getFilesDir(), "themes"), id);
                }
                java.io.File folder = dir;
                ThemePack parsed = ThemePack.parse(raw.toString(), f -> new java.io.File(folder, f).isFile());
                org.json.JSONObject theme = StudioEditor.normalise(parsed, raw, clockGap, dateGap);
                org.json.JSONArray fonts;
                try (java.io.InputStream in = getAssets().open("fonts/catalog.json")) {
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
                    fonts = new org.json.JSONArray(b.toString("UTF-8"));
                }
                postUi(() -> showStudioEditor(theme, fonts, folder, exists));
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "studio editor failed to open", e);
                postUi(() -> Toast.makeText(this, L.t("Stüdyo açılamadı", "Studio could not open"), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void showStudioEditor(org.json.JSONObject theme, org.json.JSONArray fonts, java.io.File dir, boolean exists) {
        if (studioEd != null || !resumed) return;
        studioRoot = dir;
        studioExists = exists;
        studioEd = new StudioEditor(this, new StudioEditor.Host() {
            @Override public void preview(org.json.JSONObject t, boolean background) { studioPreview(t, background); }
            @Override public float textWidth(String layer) {
                if ("apps".equals(layer)) {   // the tiles inside the wide row box: first left edge to last right edge
                    if (actionRow == null || screenW == 0) return 0;
                    int l = Integer.MAX_VALUE, r = Integer.MIN_VALUE;
                    for (int i = 0; i < actionRow.getChildCount(); i++) {
                        View c = actionRow.getChildAt(i);
                        if (c.getVisibility() == View.GONE) continue;
                        l = Math.min(l, c.getLeft());
                        r = Math.max(r, c.getRight());
                    }
                    return r > l ? (r - l) * 1920f / screenW : 0;
                }
                TextView v = "date".equals(layer) ? date : hours;
                if (v == null || v.getLayout() == null || screenW == 0) return 0;
                return v.getLayout().getLineWidth(0) * 1920f / screenW;
            }
            @Override public int[] tubeAt() {
                if (tube == null || tube.getVisibility() != View.VISIBLE || screenW == 0) return null;
                return new int[]{Math.round(tube.getLeft() * 1920f / screenW), Math.round(tube.getTop() * 1920f / screenW)};
            }
            @Override public void save(org.json.JSONObject t) { saveStudioDesign(t, null); }
            @Override public void cancel() { cancelStudioEditor(); }
            @Override public void openPhoneStudio() {
                Runnable phone = () -> startActivity(new Intent(MainActivity.this, ThemeDropActivity.class));
                if (studioEd != null && studioEd.dirty()) saveStudioDesign(theme, phone);
                else { cancelStudioEditor(); phone.run(); }
            }
        }, theme, fonts);
        root.addView(studioEd, new FrameLayout.LayoutParams(-1, -1));
        main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        studioEd.requestFocus();
        if (!exists) studioPreview(theme, true);
    }

    /** Redraws the real home screen with the design being edited, at most every 80 ms while a key is held. */
    private void studioPreview(org.json.JSONObject t, boolean background) {
        studioPending = t;
        studioPreviewBg |= background;
        if (studioPreviewPosted) return;
        studioPreviewPosted = true;
        ui.postDelayed(() -> {
            studioPreviewPosted = false;
            if (studioEd == null || studioPending == null) return;
            boolean bg = studioPreviewBg;
            studioPreviewBg = false;
            long t0 = android.os.SystemClock.uptimeMillis();
            java.io.File folder = studioRoot;
            try {
                ThemePack p = ThemePack.parse(studioPending.toString(), f -> new java.io.File(folder, f).isFile());
                p.root = folder.getAbsolutePath();
                Ui.applyPack(this, p);
            } catch (ThemePack.ThemeError e) {
                android.util.Log.w("SedirHome", "studio preview: " + e.getMessage());
                return;
            }
            previewWall = -1;
            if (bg) shownPackKey = "";
            rebuildAll();
            main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            if (studioEd != null) { studioEd.bringToFront(); studioEd.requestFocus(); }
            if (debugBuild()) android.util.Log.d("SedirStudio", "preview " + (android.os.SystemClock.uptimeMillis() - t0) + " ms");
        }, 80);
    }

    private void closeStudioEditor() {
        if (studioEd != null) root.removeView(studioEd);
        studioEd = null;
        studioPending = null;
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
    }

    private void cancelStudioEditor() {
        boolean changed = studioEd != null && (studioEd.dirty() || !studioExists);
        closeStudioEditor();
        previewWall = -2;
        if (changed) { Ui.applyPack(this, ThemePacks.get(this, prefs.getString("theme_id", ThemePacks.DEFAULT_ID))); rebuildAll(); }
        else showWallpaper(true);
        focusBack();
    }

    private void saveStudioDesign(org.json.JSONObject t, Runnable then) {
        String json = t.toString();
        java.io.File dir = studioExists ? studioRoot : null;
        runBg(() -> {
            try {
                ThemePack p = ThemePacks.saveStudio(this, json, dir);
                postUi(() -> {
                    if (then != null || studioEd == null) {
                        closeStudioEditor();
                        switchToImportedTheme(p.id);
                        if (then != null) then.run();
                        return;
                    }
                    // Save keeps editing: the saved design becomes the current theme under the open panel.
                    ThemeDropActivity.pendingThemeId = null;
                    prefs.edit().putString("theme_id", p.id).putInt("wall", -1).apply();
                    studioRoot = new java.io.File(p.root);
                    studioExists = true;
                    studioEd.saved();
                    Toast.makeText(this, L.t("Tasarım kaydedildi", "Design saved"), Toast.LENGTH_SHORT).show();
                });
            } catch (ThemePack.ThemeError e) {
                android.util.Log.w("SedirHome", "studio save failed: " + e.getMessage());
                postUi(() -> Toast.makeText(this, L.t("Kaydedilemedi: ", "Not saved: ") + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    /** Settings › Wallpaper: -1 automatic, otherwise a built-in wallpaper. */
    void phoneWall(int w) { ui.post(() -> { prefs.edit().putInt("wall", w).apply(); previewWall = -2; showWallpaper(true); }); }

    /** A setting that shapes the screen changed: rebuild it in place. */
    void phoneReload() { ui.post(this::rebuildAll); }

    /** Telefondan yeni fotoğraf geldi: açık ana ekranı hemen güncelle. */
    static void refreshWallpaper() {
        MainActivity a = instance == null ? null : instance.get();
        if (a != null && !a.isFinishing()) { a.shownWall = -1; a.shownPackKey = ""; a.showWallpaper(true); }
    }

    private boolean hasCustom() { return new java.io.File(getFilesDir(), CUSTOM_WALL).exists(); }

    private int currentWallIndex() {
        if (previewWall == CUSTOM_INDEX && hasCustom()) return CUSTOM_INDEX;
        if (previewWall != -2) return previewWall >= 0 && Walls.COUNT > 0 ? previewWall % Walls.COUNT : themeAutoWall();
        int w = prefs.getInt("wall", -1);
        if (w == CUSTOM_INDEX && hasCustom()) return CUSTOM_INDEX;
        return w >= 0 && w < CUSTOM_INDEX ? w % Walls.COUNT : themeAutoWall();
    }

    /** Otomatik mod: temanın kendi seçkisinden, 2 saatte bir sıradaki (günden güne farklı başlar). */
    private int themeAutoWall() {
        int ti = Math.max(0, Math.min(Theme.WALLS.length - 1, shownTheme < 0 ? prefs.getInt("theme", 0) : shownTheme));
        int[] set = Theme.WALLS[ti];
        Calendar c = Calendar.getInstance();
        int slot = c.get(Calendar.DAY_OF_YEAR) * 5 + c.get(Calendar.HOUR_OF_DAY) / 2;
        int idx = set[slot % set.length];
        return idx < Walls.COUNT ? idx : Walls.autoIndex(c);
    }


    /** Kendi fotoğrafını ekranı dolduracak şekilde (ortadan kırparak) hazırlar. */
    private Bitmap renderCustom(int w, int h) {
        Bitmap src = android.graphics.BitmapFactory.decodeFile(new java.io.File(getFilesDir(), CUSTOM_WALL).getAbsolutePath());
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        if (src == null) return out;
        float s = Math.max((float) w / src.getWidth(), (float) h / src.getHeight());
        Canvas c = new Canvas(out);
        c.translate((w - src.getWidth() * s) / 2f, (h - src.getHeight() * s) / 2f);
        c.scale(s, s);
        c.drawBitmap(src, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG));
        src.recycle();
        return out;
    }


    /**
     * Başka bir uygulama (YouTube vb.) ekrandayken ana ekranın tuttuğu belleği bırak: arka plan resmi
     * (~10 MB), uygulama kartları ve simgeleri. Ana ekrana dönülünce onResume hepsini yeniden kurar.
     * 2 GB'lık bu kutuda her MB, oynatılan videonun takılmaması için önemli.
     */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        // Yeniden başlatma sırasında sistem bu sinyali ekrandaki yeni pencereye de gönderebiliyor:
        // ana ekran şu an görünüyorsa hiçbir şeyi bırakma (yoksa kartlar ve arka plan boş kalıyordu)
        if (level < TRIM_MEMORY_UI_HIDDEN || resumed) return;
        if (drift != null) drift.pause();
        if (effectsHost != null) effectsHost.release();
        for (ImageView w : new ImageView[]{wallA, wallB}) { w.animate().cancel(); w.setImageDrawable(null); }
        if (frontBitmap != null) { frontBitmap.recycle(); frontBitmap = null; }
        shownWall = -1;
        shownPackKey = "";
        wallFront = wallA;
        wallA.setAlpha(1f);
        wallB.setAlpha(0f);
        shelf.removeAllViews();
        grid.removeAllViews();
        lastCard = null;
        shelfSignature = "";
        apps.clear();
        appsDirty = true;
        gridDirty = true;
        System.gc();
    }

    private void showWallpaper(boolean fade) {
        boolean original = previewWall == -1 || (previewWall == -2 && prefs.getInt("wall", -1) < 0);
        // Scene renderers are opaque siblings above the two photo layers. Keep the HUD and controls.
        if (pkScene != null) pkScene.setPhotoBackground(!original);
        if (ksScene != null) ksScene.setPhotoBackground(!original);
        if (modRack != null) modRack.setPhotoBackground(!original);
        if (flPoster != null) flPoster.setPhotoBackground(!original);
        if (lzScene != null) lzScene.setPhotoBackground(!original);
        for (View layer : new View[]{ufSky, dpScene, czScene, czDim, adScene, dkScene,
                rkScene, artScene == null ? null : artScene.view()}) {
            if (layer != null) layer.setVisibility(original ? View.VISIBLE : View.INVISIBLE);
        }
        boolean sky = original && (ufuk() || depo() || caz() || anadolu() || disko() || moduler() || flyer() || reaktor() || isArt());
        boolean autoPhoto = !sky && Ui.pack != null && Ui.pack.bg.photoMotion &&
                (previewWall == -1 || (previewWall == -2 && prefs.getInt("wall", -1) < 0));
        if (effectsHost != null) effectsHost.setPhotoMotion(autoPhoto, wallA, wallB);
        for (ImageView w : new ImageView[]{wallA, wallB}) w.setVisibility(sky ? View.INVISIBLE : View.VISIBLE);
        if (sky) {   // Şafak / Depo / Modüler / Flyer draw their own full-screen canvas: no photo or video under them
            if (effectsHost != null) effectsHost.bind(Ui.pack, screenW, screenH, bg);
            if (loopWall != null) loopWall.stop();
            wallName.setText("");
            shownPackKey = "";
            shownWall = -1;
            return;
        }
        if (Ui.pack != null && (previewWall == -1 || (previewWall == -2 && prefs.getInt("wall", -1) < 0))) { showPackWallpaper(fade); return; }
        if (loopWall != null) loopWall.stop();
        shownPackKey = "";
        if (Walls.COUNT == 0 && !hasCustom()) return;
        final int idx = currentWallIndex();
        wallName.setText(idx == CUSTOM_INDEX ? L.t("Kendi fotoğrafınız", "Your own photo")
                : Walls.NAMES[idx] + "   ·   " + Walls.CREDITS[idx]);
        if (idx == shownWall) return;
        final boolean animate = fade || shownWall >= 0;
        shownWall = idx;
        final int w = screenW + 2 * Ui.px(40), h = screenH + 2 * Ui.px(40);
        runBg(() -> {
            final Bitmap bmp = idx == CUSTOM_INDEX ? renderCustom(w, h) : Walls.render(idx, w, h);
            Vignette.bake(bmp, Ui.px(40), screenW, screenH);
            final Bitmap blurred = Glass.makeBlur(bmp);
            postUi(() -> {
                if (shownWall != idx || !shownPackKey.isEmpty()) { bmp.recycle(); return; }
                Glass.setBlur(blurred, Ui.px(40), w);
                final ImageView back = wallFront == wallA ? wallB : wallA;
                final ImageView front = wallFront;
                final Bitmap old = frontBitmap;
                front.animate().cancel();
                back.animate().cancel();
                back.setImageBitmap(bmp);
                frontBitmap = bmp;
                wallFront = back;
                if (!animate) {
                    back.setAlpha(1f);
                    front.setAlpha(0f);
                    front.setImageDrawable(null);
                    if (old != null) old.recycle();
                    return;
                }
                back.animate().alpha(1f).setDuration(290).start();
                front.animate().alpha(0f).setDuration(290).withEndAction(() -> {
                    front.setImageDrawable(null);
                    if (old != null && old != frontBitmap) old.recycle();
                }).start();
            });
        });
    }


    // ------------------------------------------------------------------ ağ
    private final ConnectivityManager.NetworkCallback netCallback = new ConnectivityManager.NetworkCallback() {
        // ağ değişince Wi‑Fi göstergesini hemen güncelle
        @Override public void onAvailable(Network n) { ui.post(MainActivity.this::updateMeters); }
        @Override public void onLost(Network n) { ui.post(MainActivity.this::updateMeters); }
    };

    // ------------------------------------------------------------------ paket değişiklikleri
    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            appsDirty = true;
            reloadAppsAsync();
        }
    };

    /** Soldan ve alttan karartma: yazılar her arka planda okunur kalsın. */
    private static final class Vignette extends View {
        private final Paint left = new Paint(Paint.DITHER_FLAG), bottom = new Paint(Paint.DITHER_FLAG);

        Vignette(Context c) { super(c); }

        /** Karartmayı arka plan resminin içine bir kez işler (her karede ayrıca çizilmesin). */
        static void bake(Bitmap bmp, int pad, int w, int h) {
            Canvas c = new Canvas(bmp);
            c.translate(pad, pad);
            Paint l = new Paint(Paint.DITHER_FLAG), b = new Paint(Paint.DITHER_FLAG);
            l.setShader(new LinearGradient(0, 0, w, 0,
                    new int[]{0xBF000000, 0x40000000, 0x00000000}, new float[]{0, .55f, 1f}, Shader.TileMode.CLAMP));
            b.setShader(new LinearGradient(0, h, 0, 0,
                    new int[]{0xCC000000, 0x00000000}, new float[]{0, .45f}, Shader.TileMode.CLAMP));
            c.drawRect(-pad, -pad, w + pad, h + pad, l);
            c.drawRect(-pad, -pad, w + pad, h + pad, b);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            left.setShader(new LinearGradient(0, 0, w, 0,
                    new int[]{0xBF000000, 0x40000000, 0x00000000}, new float[]{0, .55f, 1f}, Shader.TileMode.CLAMP));
            bottom.setShader(new LinearGradient(0, h, 0, 0,
                    new int[]{0xCC000000, 0x00000000}, new float[]{0, .45f}, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            c.drawRect(0, 0, getWidth(), getHeight(), left);
            c.drawRect(0, 0, getWidth(), getHeight(), bottom);
        }
    }
    // ------------------------------------------------------------------ navcheck: a remote-free focus map
    /** For every focusable on screen: focus it, play each arrow key through the activity like the system would
     *  (key listeners first, then the default focus search) and log where the focus lands. No input is injected. */
    private int navWait = 160;

    private void navCheck() {
        final ArrayList<View> all = getWindow().getDecorView().getFocusables(View.FOCUS_FORWARD);
        final ArrayList<View> fs = new ArrayList<>();
        for (View v : all) if (v.isShown() && v.getWidth() > 0) fs.add(v);
        java.util.Collections.sort(fs, (x, y) -> {   // top row first: the first DOWN runs before any key was ever focused
            int[] p = new int[2], q = new int[2];
            x.getLocationInWindow(p); y.getLocationInWindow(q);
            int dy = (p[1] + x.getHeight() / 2) - (q[1] + y.getHeight() / 2);
            return Math.abs(dy) > 40 ? dy : p[0] - q[0];
        });
        final int[] codes = {KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};
        final int[] dirs = {View.FOCUS_DOWN, View.FOCUS_UP, View.FOCUS_LEFT, View.FOCUS_RIGHT};
        final String[] nm = {"D", "U", "L", "R"};
        final String id = Ui.pack != null ? Ui.pack.id : "?";
        StringBuilder head = new StringBuilder();
        for (int i = 0; i < fs.size(); i++) head.append(navName(fs, fs.get(i))).append(' ');
        android.util.Log.i("NAV", "BEGIN " + id + " n=" + fs.size() + " " + head);
        final int[] step = {0};
        final StringBuilder line = new StringBuilder();
        Runnable r = new Runnable() { @Override public void run() {
            int vi = step[0] / 4, k = step[0] % 4;
            if (vi >= fs.size()) { android.util.Log.i("NAV", "END " + id); if (!fs.isEmpty()) fs.get(0).requestFocus(); return; }
            View v = fs.get(vi);
            if (k == 0) line.setLength(0);
            String res;
            if (!v.isShown()) res = "gone";
            else {
                v.requestFocus();
                if (getCurrentFocus() != v) res = "nofocus";
                else {
                    boolean h = dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, codes[k]));
                    dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, codes[k]));
                    if (!h) {
                        View f = getCurrentFocus();
                        if (f != null) { View n = f.focusSearch(dirs[k]); if (n != null && n != f) n.requestFocus(dirs[k]); }
                    }
                    res = null;
                }
            }
            final String pre = res;
            ui.postDelayed(() -> {
                String out = pre;
                if (out == null) {
                    View c = getCurrentFocus();
                    out = panelOpen() ? "PANEL" : c == null ? "null" : c == v ? "-" : navName(fs, c);
                }
                if (panelOpen()) onBackPressed();
                line.append(nm[k]).append('=').append(out).append(' ');
                if (k == 3) android.util.Log.i("NAV", navName(fs, v) + " : " + line);
                step[0]++;
                ui.postDelayed(this, panelOpen() ? 400 : 60);
            }, navWait);
        }};
        ui.post(r);
    }

    private String navName(List<View> fs, View v) {
        int[] p = new int[2];
        v.getLocationInWindow(p);
        int i = fs.indexOf(v);
        return (i >= 0 ? "#" + i : "x") + "[" + v.getClass().getSimpleName() + "@" + (p[0] + v.getWidth() / 2) + "," + (p[1] + v.getHeight() / 2) + "]";
    }

    /** Logs every real arrow key with the focus before and after it (tag NAVKEY), to compare the remote with navcheck. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (studioEd != null && studioEd.onKey(e)) return true;
        if (tube != null && e.getAction() == KeyEvent.ACTION_DOWN) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)
                tube.keyPressed();
        }
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0)
            return super.dispatchKeyEvent(e);
        int c = e.getKeyCode();
        boolean arrow = c == KeyEvent.KEYCODE_DPAD_DOWN || c == KeyEvent.KEYCODE_DPAD_UP || c == KeyEvent.KEYCODE_DPAD_LEFT || c == KeyEvent.KEYCODE_DPAD_RIGHT || c == KeyEvent.KEYCODE_DPAD_CENTER;
        View before = arrow ? getCurrentFocus() : null;
        boolean r = super.dispatchKeyEvent(e);
        if (arrow) {
            android.util.Log.i("NAVKEY", (e.getAction() == KeyEvent.ACTION_DOWN ? "down " : "up ") + KeyEvent.keyCodeToString(c) + " rep=" + e.getRepeatCount()
                    + " src=0x" + Integer.toHexString(e.getSource()) + " handled=" + r + " from=" + navDesc(before) + " now=" + navDesc(getCurrentFocus()));
            if (e.getAction() == KeyEvent.ACTION_DOWN) ui.postDelayed(() -> android.util.Log.i("NAVKEY", "   +400ms " + navDesc(getCurrentFocus())), 400);
        }
        return r;
    }

    private static String navDesc(View v) {
        if (v == null) return "null";
        int[] p = new int[2];
        v.getLocationInWindow(p);
        return v.getClass().getSimpleName() + "@" + (p[0] + v.getWidth() / 2) + "," + (p[1] + v.getHeight() / 2) + " id=" + v.getId()
                + " nd=" + v.getNextFocusDownId();
    }

    /** Arrow keys between rows go to the nearest key straight above or below, not to the one last visited. */
    static final boolean NAV_MEMORY = false;

    private static View nearestChild(ViewGroup row, View from) {
        int[] p = new int[2];
        from.getLocationOnScreen(p);
        float x = p[0] + from.getWidth() / 2f, best = Float.MAX_VALUE;
        View pick = null;
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE || !c.isFocusable()) continue;
            c.getLocationOnScreen(p);
            float d = Math.abs(p[0] + c.getWidth() / 2f - x);
            if (d < best) { best = d; pick = c; }
        }
        return pick != null ? pick : row.getChildAt(0);
    }

    /** Every theme: the focused key of the bottom bar grows a little, so moving down is always visible. */
    private void barFocusLift(View old, View now) {
        if (skRows == null || skRows.isEmpty()) return;
        List<View> bar = skRows.get(skRows.size() - 1);
        if (old != null && bar.contains(old))
            old.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        if (now != null && bar.contains(now)) {   // a spring: the key lifts a little past its size and settles
            now.setPivotX(now.getWidth() / 2f);
            now.setPivotY(now.getHeight() / 2f);
            now.animate().scaleX(1.16f).scaleY(1.16f).setDuration(260).setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).start();
        }
    }

    /** OK on a dock key: it dips in, flashes and springs back, with the system click sound. */
    private void keyPress(View v) {
        v.playSoundEffect(android.view.SoundEffectConstants.CLICK);
        if (v.getBackground() instanceof Heykel.KeyPlate) ((Heykel.KeyPlate) v.getBackground()).flash();
        float back = v.isFocused() ? 1.16f : 1f;
        v.animate().cancel();
        v.animate().scaleX(.94f).scaleY(.94f).setDuration(70).setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(() -> v.animate().scaleX(back).scaleY(back).setDuration(300)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start()).start();
    }

}
