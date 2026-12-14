package app.sedir.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;

/**
 * Duvardaki müzik çalar: YouTube Music'te (ya da başka bir uygulamada) çalan şarkıyı Android'in medya oturumundan okur;
 * kapak, şarkı, sanatçı, ilerleme ve önceki / oynat-duraklat / sonraki tuşları. Kapak bulanıklaştırılıp kartın zeminine
 * serilir. Çalan bir şey yoksa son çalınan şarkı ve "YouTube Music'i aç" tuşu görünür.
 * Bilgiler TV'de kalır (bildirim dinleyicisi izni yalnızca medya oturumlarını görmek için).
 */
final class MusicCard extends FrameLayout {
    static final String YTM = "com.google.android.youtube.tvmusic";
    static final int WIDE = 0, TALL = 1, SLIM = 2, STAGE = 3, HEYKEL = 4, UFUK = 5, DEPO = 6, PIKAP = 7, MODULER = 8, LAZER = 9;   // DEPO: centered two lines under red lamp; PIKAP: headless session tracker; MODULER: printed on the scope module
    // açık temada (Braun) çalar koyu bir "ekran penceresi" olarak durur: zemin koyu, yazılar açık
    static int ink() { return Ui.LIGHT ? 0xFFF6F5F1 : Ui.INK; }
    static int inkDim() { return Ui.LIGHT ? 0xB3F6F5F1 : Ui.INK_DIM; }
    static int panel() { return Ui.pack == null ? Ui.PANEL : Ui.pack.surface; }

    private final int mode;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final ImageView art;
    private final TextView label, title, artist, time;
    private final Bar bar;
    private final Btn prev, play, next, lists;
    private Heykel.Icon eq;   // HEYKEL: kapak yerine ses çubukları
    /** ≡ tuşu: MainActivity müzik listeleri panelini açar. */
    Runnable onLists, onKeysChanged;

    java.util.List<View> allKeys() {
        return java.util.Arrays.asList(prev, play, next, lists);
    }
    /** Pikap gibi kendi sahnesini çizen iskeletler için durum/konum değişimi bildirimi. */
    Runnable onState;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), shade = new Paint(Paint.ANTI_ALIAS_FLAG),
            edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path clip = new Path();
    private final float radius;
    private Bitmap blur;
    private String artKey = "";
    private boolean artSet;

    private MediaSessionManager msm;
    private MediaController ctl;
    private final MediaController.Callback cb = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { refresh(); }
        @Override public void onMetadataChanged(MediaMetadata m) { refresh(); }
        @Override public void onSessionDestroyed() { pick(null); }
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::pick;
    private boolean granted, asked;

    MusicCard(Context c, int mode) {
        super(c);
        this.mode = mode;
        prefs = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        radius = Ui.px(Math.max(18, Ui.RADIUS + 6));
        setWillNotDraw(false);
        setClipChildren(false);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(1, Ui.px(1.2f)));

        art = new ImageView(c);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.px(Math.max(10, Ui.RADIUS - 4))); }
        });
        art.setClipToOutline(true);
        art.setElevation(Ui.px(14));

        label = Ui.text(c, Ui.sans700, 14, Ui.ACCENT);
        label.setLetterSpacing(.22f);
        label.setSingleLine(true);
        title = Ui.text(c, mode == HEYKEL ? Ui.sans500 : Ui.head, mode == HEYKEL ? 23 : mode == STAGE ? 44 : mode == SLIM ? 24 : mode == TALL ? 28 : 32, ink());
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        artist = Ui.text(c, Ui.sans500, mode == HEYKEL ? 20 : mode == STAGE ? 26 : mode == SLIM ? 17 : 20, mode == HEYKEL ? Heykel.DIM : inkDim());
        artist.setSingleLine(true);
        artist.setEllipsize(TextUtils.TruncateAt.END);
        time = Ui.text(c, Ui.sans500, 14, inkDim());
        time.setSingleLine(true);
        bar = new Bar(c);
        bar.onSeek = this::seekBy;
        bar.setOnFocusChangeListener((v, has) -> { bar.invalidate(); tickNow(); });
        prev = new Btn(c, Btn.PREV, false);
        play = new Btn(c, Btn.PLAY, true);
        next = new Btn(c, Btn.NEXT, false);
        prev.setOnClickListener(v -> { if (ctl != null) ctl.getTransportControls().skipToPrevious(); });
        next.setOnClickListener(v -> { if (ctl != null) ctl.getTransportControls().skipToNext(); });
        play.setOnClickListener(v -> toggle());
        lists = new Btn(c, Btn.LIST, false);
        lists.setOnClickListener(v -> { if (onLists != null) onLists.run(); });

        LinearLayout btns = new LinearLayout(c);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        int sb = mode == SLIM ? 50 : mode == TALL ? 54 : 58, pb = mode == SLIM ? 60 : mode == TALL ? 66 : 72;
        btns.addView(prev, new LinearLayout.LayoutParams(Ui.px(sb), Ui.px(sb)));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(Ui.px(pb), Ui.px(pb));
        pl.leftMargin = pl.rightMargin = Ui.px(14);
        btns.addView(play, pl);
        btns.addView(next, new LinearLayout.LayoutParams(Ui.px(sb), Ui.px(sb)));
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(Ui.px(sb), Ui.px(sb));
        ll.leftMargin = Ui.px(14);
        btns.addView(lists, ll);

        LinearLayout info = new LinearLayout(c);
        info.setOrientation(LinearLayout.VERTICAL);
        info.addView(label);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = Ui.px(mode == SLIM ? 6 : mode == TALL ? 6 : 12);
        info.addView(title, tl);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = Ui.px(mode == TALL ? 2 : 6);
        info.addView(artist, al);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, Ui.px(22));   // çizgi 6 px; odakta kalınlaşır
        bl.topMargin = Ui.px(mode == SLIM || mode == TALL ? 4 : 12);
        info.addView(bar, bl);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2);
        ml.topMargin = Ui.px(0);
        info.addView(time, ml);

        int pad = Ui.px(mode == SLIM ? 18 : mode == TALL ? 22 : 26);
        if (mode == PIKAP) {
            setWillNotDraw(true);
            info.removeView(title);
            info.removeView(artist);
            LinearLayout col = new LinearLayout(c);
            info.addView(col);
            return;
        }
        if (mode == UFUK || mode == DEPO || mode == LAZER) {   // Şafak / Depo / Lazer: two lines, no keys; select the card to open the player
            boolean dp = mode == DEPO, lz = mode == LAZER;   // Lazer: left-aligned under its MÜZİK label, clear of the centred clock
            setWillNotDraw(true);
            info.removeView(title);
            info.removeView(artist);
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(dp ? Gravity.CENTER_HORIZONTAL : lz ? Gravity.START : Gravity.END);
            for (TextView t : new TextView[]{title, artist}) {
                t.setTypeface(dp ? Ui.sans600 : Ui.sans300);
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(dp ? 17 : 16));
                t.setLetterSpacing(dp ? .10f : .18f);
                t.setAllCaps(true);
                t.setGravity(dp ? Gravity.CENTER_HORIZONTAL : lz ? Gravity.START : Gravity.END);
                t.setSingleLine(lz);
                if (lz) t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setTextColor(ink());
            }
            if (dp) artist.setTypeface(Ui.sans500);
            if (lz) {   // lazer-konsept: title 28px regular, sub line 18px light
                title.setAllCaps(false);
                title.setLetterSpacing(0f);
                title.setTypeface(Ui.sans300);
                title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(28));
                title.setTextColor(ink());
                artist.setAllCaps(false);
                artist.setLetterSpacing(.08f);
                artist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(18));
                artist.setTextColor(inkDim());
            }
            artist.setTextColor(inkDim());
            col.addView(title, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams al2 = new LinearLayout.LayoutParams(-1, -2);
            al2.topMargin = Ui.px(dp ? 8 : lz ? 6 : 11);
            col.addView(artist, al2);
            addView(col, new LayoutParams(-1, -2));
        } else if (mode == MODULER) {   // Modüler: the track printed on the oscilloscope module; select the card to open the player
            setWillNotDraw(true);
            info.removeView(title);
            info.removeView(artist);
            info.removeView(time);
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            title.setTypeface(Ui.sans700);
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(26));
            for (TextView t : new TextView[]{artist, time}) {
                t.setTypeface(Ui.sans600);
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(19));
            }
            for (TextView t : new TextView[]{title, artist, time}) t.setIncludeFontPadding(false);
            col.addView(title, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout line = new LinearLayout(c);
            line.addView(artist, new LinearLayout.LayoutParams(-2, -2, 0));
            artist.setMaxWidth(Ui.px(250));
            LinearLayout.LayoutParams tl2 = new LinearLayout.LayoutParams(-2, -2);
            tl2.leftMargin = Ui.px(14);
            line.addView(time, tl2);
            LinearLayout.LayoutParams ll2 = new LinearLayout.LayoutParams(-1, -2);
            ll2.topMargin = Ui.px(13);
            col.addView(line, ll2);
            addView(col, new LayoutParams(-1, -2));
        } else if (mode == HEYKEL) {   // Heykel: solda ses çubukları, yanında ad ve sanatçı; altında üç yuvarlak tuş
            setWillNotDraw(true);
            info.removeView(title);   // ortak düzenden al: bu modda başka yerde duruyorlar
            info.removeView(artist);
            btns.removeAllViews();
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = new LinearLayout(c);
            top.setGravity(Gravity.CENTER_VERTICAL);
            eq = new Heykel.Icon(c, Heykel.EQ, Heykel.INK);
            top.addView(eq, new LinearLayout.LayoutParams(Ui.px(76), Ui.px(54)));
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(title);
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
            wl.topMargin = Ui.px(10);
            words.addView(artist, wl);
            LinearLayout.LayoutParams tw = new LinearLayout.LayoutParams(Ui.px(300), -2);
            tw.leftMargin = Ui.px(32);
            top.addView(words, tw);
            col.addView(top);
            LinearLayout keys = new LinearLayout(c);
            keys.setGravity(Gravity.CENTER_VERTICAL);
            keys.addView(prev, new LinearLayout.LayoutParams(Ui.px(52), Ui.px(52)));
            LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(Ui.px(56), Ui.px(56));
            kp.leftMargin = kp.rightMargin = Ui.px(27);
            keys.addView(play, kp);
            keys.addView(next, new LinearLayout.LayoutParams(Ui.px(52), Ui.px(52)));
            LinearLayout.LayoutParams queue = new LinearLayout.LayoutParams(Ui.px(52), Ui.px(52));
            queue.leftMargin = Ui.px(25);
            keys.addView(lists, queue);
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, -2);
            kl.topMargin = Ui.px(34);
            kl.leftMargin = Ui.px(80);
            col.addView(keys, kl);
            for (ViewGroup g : new ViewGroup[]{col, top, keys}) g.setClipChildren(false);
            for (Btn k : new Btn[]{prev, play, next}) k.setElevation(0);
            addView(col, new LayoutParams(-1, -1));
        } else if (mode == STAGE) {   // sahne: solda dev kapak, sağda büyük başlık, altında tuşlar
            title.setSingleLine(false);   // önce tek satırı kapat, sonra sınır koy (tersi sınırı sıfırlar)
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int sp = Ui.px(30);
            row.setPadding(sp, sp, sp, sp);
            row.addView(art, new LinearLayout.LayoutParams(Ui.px(420), Ui.px(420)));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(info, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams bt = new LinearLayout.LayoutParams(-2, -2);
            bt.topMargin = Ui.px(26);
            col.addView(btns, bt);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            cl.leftMargin = Ui.px(44);
            row.addView(col, cl);
            addView(row, new LayoutParams(-1, -1));
        } else if (mode == TALL) {
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            col.setPadding(pad, pad, pad, pad);
            col.addView(art, new LinearLayout.LayoutParams(Ui.px(236), Ui.px(236)));   // büyük albüm kapağı
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-1, -2);
            il.topMargin = Ui.px(16);
            col.addView(info, il);
            LinearLayout.LayoutParams bt = new LinearLayout.LayoutParams(-2, -2);
            bt.topMargin = Ui.px(6);
            col.addView(btns, bt);
            addView(col, new LayoutParams(-1, -1));
        } else {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int rp = mode == SLIM ? pad : Ui.px(22);
            row.setPadding(rp, rp, pad + Ui.px(6), rp);
            int a = mode == SLIM ? 124 : 204;
            row.addView(art, new LinearLayout.LayoutParams(Ui.px(a), Ui.px(a)));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, -2, 1f);
            il.leftMargin = Ui.px(mode == SLIM ? 20 : 30);
            il.rightMargin = Ui.px(24);
            row.addView(info, il);
            row.addView(btns);
            addView(row, new LayoutParams(-1, -1));
        }
        showIdle();
    }

    /** Modüler: the print colours follow the panel's finish (aluminium, black anodised, ivory). */
    void tint(int ink, int dim) {
        title.setTextColor(ink);
        artist.setTextColor(dim);
        time.setTextColor(dim);
    }

    /** Şu an çalıyor mu? (Heykel'in ses dalgası) */
    boolean playing() {
        try { PlaybackState s = ctl == null ? null : ctl.getPlaybackState(); return s != null && s.getState() == PlaybackState.STATE_PLAYING; }
        catch (Exception e) { return false; }
    }

    String trackTitle() {
        try {
            MediaMetadata md = ctl == null ? null : ctl.getMetadata();
            String t = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_TITLE);
            return TextUtils.isEmpty(t) ? prefs.getString("own_title", "") : t;
        } catch (Exception e) { return ""; }
    }

    String trackArtist() {
        try {
            MediaMetadata md = ctl == null ? null : ctl.getMetadata();
            if (md == null) return prefs.getString("own_artist", "");
            String a = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (TextUtils.isEmpty(a)) a = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            if (TextUtils.isEmpty(a)) a = md.getString(MediaMetadata.METADATA_KEY_ALBUM);
            return a == null ? "" : a;
        } catch (Exception e) { return ""; }
    }

    long trackDurationMs() {
        try { MediaMetadata md = ctl == null ? null : ctl.getMetadata(); return md == null ? 0 : md.getLong(MediaMetadata.METADATA_KEY_DURATION); }
        catch (Exception e) { return 0; }
    }

    long trackPositionMs() {
        try { return ctl == null ? 0 : Math.max(0, position()); }
        catch (Exception e) { return 0; }
    }

    /** Odak bu kartın içinde mi? */
    boolean owns(View v) {
        for (View p = v; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) if (p == this) return true;
        return false;
    }

    /** Karttaki oynat tuşu (yukarı/aşağı gezinme için). */
    View focusTarget() { return play; }

    /** The card's focusable keys, left to right (D-pad grid). */
    java.util.List<View> keys() {
        java.util.List<View> k = new java.util.ArrayList<>();
        for (View v : allKeys()) if (v != null && v.isAttachedToWindow() && v.getVisibility() == VISIBLE && v.isFocusable()) k.add(v);
        return k;
    }

    /** Sarma çubuğu (adb testi için). */
    View seekBar() { return bar; }

    // ---------------------------------------------------------------- oturumlar
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        connect();
        removeCallbacks(watch);
        postDelayed(watch, 1000);
    }

    /** Ekranda gösterilen durum; oturumdakiyle farklıysa kart yenilenir. */
    private String shownKey = "";
    private int watchN;

    /** Bekçi: saniyede bir oturuma kendisi bakar (geri çağrılar kaçsa / oturum yenilense de kart takılmaz). */
    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (!isAttachedToWindow()) return;
            try {
                if (ctl == null || ++watchN % 5 == 0) pick(null);   // oturum değiştiyse yeniden bağlan
                else {
                    String k = stateKey();
                    if (!k.equals(shownKey)) refresh();
                    else tickNow();
                }
            } catch (Exception e) {
                android.util.Log.w("SedirHome", "müzik kartı", e);
                ctl = null;
            }
            postDelayed(this, 1000);
        }
    };

    private String stateKey() {
        if (ctl == null) return "";
        MediaMetadata md = ctl.getMetadata();
        PlaybackState s = ctl.getPlaybackState();
        String t = md == null ? "" : md.getString(MediaMetadata.METADATA_KEY_TITLE) + "|" + md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                + "|" + (md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) != null);
        return t + "|" + (s == null ? -1 : s.getState());
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(watch);
        ui.removeCallbacksAndMessages(null);
        try { if (msm != null) msm.removeOnActiveSessionsChangedListener(sessions); } catch (Exception ignored) { }
        if (ctl != null) try { ctl.unregisterCallback(cb); } catch (Exception ignored) { }
        ctl = null;
    }

    private void connect() {
        msm = getContext().getSystemService(MediaSessionManager.class);
        ComponentName cn = new ComponentName(getContext(), MediaListener.class);
        try {
            msm.addOnActiveSessionsChangedListener(sessions, cn, ui);
            granted = true;
            pick(msm.getActiveSessions(cn));
        } catch (SecurityException e) {
            granted = false;
            showIdle();
            if (asked) return;
            asked = true;
            final Context app = getContext().getApplicationContext();
            new Thread(() -> {   // izin ilk kez: cihazın kendi ADB'siyle bildirim dinleyicisini aç
                try {
                    AdbLocal.shell(app, "cmd notification allow_listener " + app.getPackageName() + "/" + MediaListener.class.getName(), 5555);
                    ui.postDelayed(() -> { if (isAttachedToWindow()) connect(); }, 800);
                } catch (Exception ignored) { }
            }, "muzik-izin").start();
        }
    }

    /** En uygun oturumu seç: çalanı, öncelikle YouTube Music'i. */
    private void pick(List<MediaController> list) {
        if (list == null && msm != null && granted) {
            try { list = msm.getActiveSessions(new ComponentName(getContext(), MediaListener.class)); } catch (Exception ignored) { }
        }
        MediaController best = null;
        int bestScore = -1;
        if (list != null) for (MediaController m : list) {
            if (!getContext().getPackageName().equals(m.getPackageName())) continue;   // yalnız kendi çalarımız: YouTube'da izlenenler görünmez
            PlaybackState s = m.getPlaybackState();
            int score = (s != null && s.getState() == PlaybackState.STATE_PLAYING ? 4 : 0) + (YTM.equals(m.getPackageName()) ? 2 : 0)
                    + (m.getMetadata() != null ? 1 : 0);
            if (score > bestScore) { bestScore = score; best = m; }
        }
        if (ctl != null && (best == null || !ctl.getSessionToken().equals(best.getSessionToken()))) {
            try { ctl.unregisterCallback(cb); } catch (Exception ignored) { }
        }
        boolean changed = best == null || ctl == null || !ctl.getSessionToken().equals(best.getSessionToken());
        ctl = best;
        if (ctl != null && changed) ctl.registerCallback(cb, ui);
        refresh();
    }

    private long seekTo = -1, seekAt;

    /** Kumandayla sarma: ◀ ▶ (çubuk odaktayken). */
    private void seekBy(long d) {
        if (ctl == null) return;
        MediaMetadata md = ctl.getMetadata();
        long dur = md == null ? 0 : md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        long pos = position();
        long to = Math.max(0, pos + d);
        if (dur > 0) to = Math.min(dur - 1000, to);
        seekTo = to;
        seekAt = SystemClock.elapsedRealtime();
        ctl.getTransportControls().seekTo(to);
        tickNow();
    }

    /** Şu anki konum (art arda sarmada son hedefi esas alır). */
    private long position() {
        if (seekTo >= 0 && SystemClock.elapsedRealtime() - seekAt < 1500) return seekTo;
        seekTo = -1;
        PlaybackState s = ctl.getPlaybackState();
        long pos = s == null ? 0 : s.getPosition();
        if (s != null && s.getState() == PlaybackState.STATE_PLAYING && s.getLastPositionUpdateTime() > 0)
            pos += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed());
        return pos;
    }

    boolean textOnly() { return mode == UFUK || mode == MODULER || mode == LAZER || mode == DEPO; }

    void skip(boolean forward) {
        if (ctl == null) return;
        if (forward) ctl.getTransportControls().skipToNext();
        else ctl.getTransportControls().skipToPrevious();
    }

    void toggle() {
        if (ctl == null) { MusicService.send(getContext(), MusicService.A_AUTO, null); return; }   // uygulamayı açmadan, duvarda çal
        PlaybackState s = ctl.getPlaybackState();
        if (s != null && s.getState() == PlaybackState.STATE_PLAYING) ctl.getTransportControls().pause();
        else ctl.getTransportControls().play();
    }

    void openApp() {
        Context c = getContext();
        Intent i = c.getPackageManager().getLeanbackLaunchIntentForPackage(YTM);
        if (i == null) i = c.getPackageManager().getLaunchIntentForPackage(YTM);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + YTM));
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }

    // ---------------------------------------------------------------- görünüm
    private void refresh() {
        String k = stateKey();
        if (!k.equals(shownKey)) android.util.Log.i("SedirHome", "müzik kartı: " + k);
        shownKey = k;
        ui.removeCallbacks(ticker);
        MediaMetadata md = ctl == null ? null : ctl.getMetadata();
        if (md == null || TextUtils.isEmpty(md.getString(MediaMetadata.METADATA_KEY_TITLE))) { showIdle(); return; }
        PlaybackState s = ctl.getPlaybackState();
        boolean playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        String t = md.getString(MediaMetadata.METADATA_KEY_TITLE);
        String a = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (TextUtils.isEmpty(a)) a = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        if (TextUtils.isEmpty(a)) a = md.getString(MediaMetadata.METADATA_KEY_ALBUM);
        title.setText(t);
        artist.setText(a == null ? "" : a);
        boolean buffering = s != null && s.getState() == PlaybackState.STATE_BUFFERING;
        ui.removeCallbacks(recheck);
        if (buffering) ui.postDelayed(recheck, 1500);   // geri çağrı kaçarsa da "hazırlanıyor"da takılmasın
        label.setText((playing ? L.t("●  ŞİMDİ ÇALIYOR", "●  NOW PLAYING") : buffering ? L.t("◌  HAZIRLANIYOR", "◌  LOADING") : L.t("❚❚  DURAKLATILDI", "❚❚  PAUSED")) + "  ·  " + appName(ctl.getPackageName()));
        play.setKind(playing ? Btn.PAUSE : Btn.PLAY);
        boolean relink = !prev.isFocusable();
        prev.setEnabledLook(true);
        next.setEnabledLook(true);
        if (relink && onKeysChanged != null) onKeysChanged.run();
        bar.setVisibility(VISIBLE);
        Bitmap b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        String key = t + "|" + a;
        if (playing) prefs.edit().putString("own_title", t).putString("own_artist", a == null ? "" : a).apply();
        if (b != null && (!artSet || !key.equals(artKey))) {   // kapak sonradan gelebilir: aynı şarkıda da güncelle
            artKey = key;
            artSet = true;
            setArt(b, true);
        } else if (!key.equals(artKey)) {
            artKey = key;
            artSet = false;
            if (b != null) setArt(b, true);
            else {
                String uri = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
                if (TextUtils.isEmpty(uri)) uri = md.getString(MediaMetadata.METADATA_KEY_ART_URI);
                if (TextUtils.isEmpty(uri)) uri = md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);
                if (!buffering) setArt(null, false);   // yüklenirken önceki kapak kalır, kart sıçramaz
                if (!TextUtils.isEmpty(uri)) fetchArt(uri, key);
            }
        }
        tickNow();
    }

    private final Runnable ticker = this::tickNow;
    private final Runnable recheck = () -> { if (isAttachedToWindow()) refresh(); };

    private void tickNow() {
        if (ctl == null) return;
        PlaybackState s = ctl.getPlaybackState();
        MediaMetadata md = ctl.getMetadata();
        long dur = md == null ? 0 : md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        long pos = position();
        boolean playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        if (dur > 0) {
            pos = Math.max(0, Math.min(dur, pos));
            bar.set(pos / (float) dur);
            time.setText(mode == MODULER ? "·  " + fmt(pos) + " / " + fmt(dur) : fmt(pos) + "  /  " + fmt(dur) + (bar.isFocused() ? "      ◀ ▶  10 sn sar" : ""));
        } else {
            bar.set(-1);
            time.setText(playing ? L.t("Canlı", "Live") : "");
        }
        if ((playing || bar.isFocused()) && isShown()) ui.postDelayed(ticker, playing ? 500 : 1000);
        if (onState != null) onState.run();
    }

    private void showIdle() {
        ui.removeCallbacks(ticker);
        String t = prefs.getString("own_title", "");
        label.setText(granted || !asked ? L.t("♪  MÜZİK", "♪  MUSIC") : L.t("♪  MÜZİK  ·  İZİN BEKLENİYOR", "♪  MUSIC  ·  WAITING FOR PERMISSION"));
        boolean has = !prefs.getString("music_last", "").isEmpty() || !MusicLists.all(getContext()).isEmpty();
        if (mode == UFUK || mode == DEPO || mode == MODULER || mode == LAZER) {
            title.setText(L.t("Müzik çalmıyor", "No music playing"));
            artist.setText(t.isEmpty() || !has ? L.t("OK · Çalma listeleri", "OK · Playlists") : t);
        } else if (t.isEmpty() || !has) {
            title.setText(L.t("Müzik çalmıyor", "No music playing"));
            artist.setText(has ? L.t("≡ listelerin  ·  Oynat: son gönderdiğin", "≡ your lists  ·  Play: your last link") : L.t("≡  Çalma listeleri", "≡  Playlists"));
        } else {
            title.setText(t);
            artist.setText(prefs.getString("own_artist", "") + L.t("  ·  Oynat: kaldığın yerden", "  ·  Play: carry on"));
        }
        time.setText("");
        play.setKind(Btn.PLAY);
        boolean relink = prev.isFocusable();
        prev.setEnabledLook(false);   // tuş sırası hep aynı kalır; boştayken sönük
        next.setEnabledLook(false);
        if (relink && onKeysChanged != null) onKeysChanged.run();
        bar.setVisibility(INVISIBLE);
        artKey = "";
        artSet = false;
        Bitmap last = null;
        try { last = BitmapFactory.decodeFile(new File(getContext().getFilesDir(), "music_art.png").getPath()); } catch (Exception ignored) { }
        setArt(last, false);
        if (onState != null) onState.run();
    }

    private void setArt(Bitmap b, boolean save) {
        if (b == null) {
            art.setImageDrawable(new NoteArt());
            blur = null;
            invalidate();
            return;
        }
        art.setImageBitmap(b);
        int w = 14, h = Math.max(1, b.getHeight() * w / Math.max(1, b.getWidth()));
        Bitmap small = Bitmap.createScaledBitmap(b, w, h, true);
        blur = Bitmap.createScaledBitmap(small, 112, Math.max(1, h * 8), true);
        small.recycle();
        invalidate();
        if (save) {
            final Bitmap copy = b.copy(Bitmap.Config.ARGB_8888, false);
            final File f = new File(getContext().getFilesDir(), "music_art.png");
            new Thread(() -> {
                try (FileOutputStream o = new FileOutputStream(f)) {
                    Bitmap s = Bitmap.createScaledBitmap(copy, 320, Math.max(1, copy.getHeight() * 320 / Math.max(1, copy.getWidth())), true);
                    s.compress(Bitmap.CompressFormat.PNG, 100, o);
                } catch (Exception ignored) { }
            }, "muzik-kapak").start();
        }
    }

    private void fetchArt(String uri, String key) {
        if (!uri.startsWith("http")) {
            try (InputStream in = getContext().getContentResolver().openInputStream(android.net.Uri.parse(uri))) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b != null) setArt(b, true);
            } catch (Exception ignored) { }
            return;
        }
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(uri).openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(8000);
                Bitmap b = BitmapFactory.decodeStream(c.getInputStream());
                c.disconnect();
                if (b != null) ui.post(() -> { if (key.equals(artKey)) setArt(b, true); });
            } catch (Exception ignored) { }
        }, "muzik-kapak-indir").start();
    }

    private String appName(String pkg) {
        if (getContext().getPackageName().equals(pkg)) return L.t("MÜZİK", "MUSIC");
        try {
            return getContext().getPackageManager().getApplicationLabel(getContext().getPackageManager().getApplicationInfo(pkg, 0))
                    .toString().toUpperCase(new Locale("tr"));
        } catch (Exception e) { return L.t("MÜZİK", "MUSIC"); }
    }

    private static String fmt(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    // ---------------------------------------------------------------- zemin
    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        rf.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(rf, radius, radius, Path.Direction.CW);
        shade.setShader(new LinearGradient(0, 0, w, h, 0x8C000000 | (panel() & 0xFFFFFF), 0xD9000000 | (panel() & 0xFFFFFF), Shader.TileMode.CLAMP));
        edge.setShader(new LinearGradient(0, 0, 0, h, 0x59FFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        c.save();
        c.clipPath(clip);
        if (blur != null) {
            float s = Math.max(rf.width() / blur.getWidth(), rf.height() / blur.getHeight());
            c.save();
            c.translate((rf.width() - blur.getWidth() * s) / 2, (rf.height() - blur.getHeight() * s) / 2);
            c.scale(s, s);
            bgPaint.setAlpha(255);
            c.drawBitmap(blur, 0, 0, bgPaint);
            c.restore();
            c.drawRect(rf, shade);
        } else {
            c.drawColor(panel());
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setShader(new android.graphics.RadialGradient(rf.width() * .15f, rf.height() * .2f, Math.max(rf.width(), rf.height()) * .8f,
                    (Ui.ACCENT & 0xFFFFFF) | 0x33000000, 0, Shader.TileMode.CLAMP));
            c.drawRect(rf, glow);
        }
        c.restore();
        RectF e = new RectF(rf);
        e.inset(edge.getStrokeWidth() / 2, edge.getStrokeWidth() / 2);
        c.drawRoundRect(e, radius, radius, edge);
    }

    // ---------------------------------------------------------------- parçalar
    /** İnce ilerleme çubuğu (vurgu renginde, uçta parlak nokta). */
    private static final class Bar extends View {
        interface Seek { void by(long ms); }
        Seek onSeek;
        private float v = 0;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c) {
            super(c);
            setFocusable(true);
        }
        void set(float f) { v = f; invalidate(); }
        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (onSeek != null && v >= 0 && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                int rep = e.getRepeatCount();
                long step = rep > 12 ? 30000 : 10000;   // basılı tutunca hızlanır
                onSeek.by(code == KeyEvent.KEYCODE_DPAD_RIGHT ? step : -step);
                return true;
            }
            return super.onKeyDown(code, e);
        }
        @Override protected void onDraw(Canvas c) {
            boolean f = isFocused();
            float w = getWidth(), cy = getHeight() / 2f, h = Ui.px(f ? 10 : 6), r = h / 2;
            float pad = Ui.px(f ? 10 : 7), x0 = pad, x1 = w - pad, len = x1 - x0;
            p.setColor(f ? 0x4DFFFFFF : 0x33FFFFFF);
            c.drawRoundRect(x0, cy - r, x1, cy + r, r, r, p);
            if (v < 0) return;
            float x = x0 + len * Math.max(0, Math.min(1, v));
            p.setColor(Ui.ACCENT);
            c.drawRoundRect(x0, cy - r, Math.max(x0 + h, x), cy + r, r, r, p);
            if (f) {
                p.setColor((Ui.ACCENT & 0xFFFFFF) | 0x55000000);
                c.drawCircle(x, cy, Ui.px(11), p);
            }
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, cy, f ? Ui.px(8) : h * .9f, p);
        }
    }

    /** Yuvarlak oynatıcı tuşu; şekiller çizilir (yazı tipinden bağımsız). */
    private static final class Btn extends View {
        static final int PREV = 0, PLAY = 1, PAUSE = 2, NEXT = 3, LIST = 4;
        private int kind;
        private final boolean main;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Btn(Context c, int kind, boolean main) {
            super(c);
            this.kind = kind;
            this.main = main;
            setFocusable(true);
            setClickable(true);
            setOnFocusChangeListener((v, has) -> {
                animate().scaleX(has ? 1.12f : 1f).scaleY(has ? 1.12f : 1f).setDuration(140).start();
                invalidate();
            });
            setElevation(main ? Ui.px(8) : 0);
        }

        void setKind(int k) { if (k != kind) { kind = k; invalidate(); } }

        void setEnabledLook(boolean on) {
            setFocusable(on);
            animate().alpha(on ? 1f : .32f).setDuration(180).start();
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { performClick(); return true; }
            return super.onKeyDown(code, e);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2;
            boolean f = isFocused();
            if (Ui.pack != null && "vitrin".equals(Ui.pack.skeleton)) {   // ince halkalı cam düğme, ana tuş ve odak altın ışıklı
                float rr = Math.min(w, h) / 2 - Ui.px(3);
                fill.setStyle(Paint.Style.FILL);
                fill.setShadowLayer(0, 0, 0, 0);
                fill.setColor(f ? (0x40000000 | (Ui.ACCENT & 0xFFFFFF)) : 0x38101012);
                c.drawCircle(cx, cy, rr, fill);
                fill.setStyle(Paint.Style.STROKE);
                fill.setStrokeWidth(Ui.px(f ? 2.8f : main ? 2.2f : 1.5f));
                fill.setColor(f ? Heykel.focusEdge(Ui.FOCUS) : main ? Ui.ACCENT : 0x8CFFFFFF);
                if (f || main) fill.setShadowLayer(Ui.px(f ? 14 : 9), 0, 0, 0xE6000000 | (Ui.ACCENT & 0xFFFFFF));
                c.drawCircle(cx, cy, rr, fill);
                fill.setShadowLayer(0, 0, 0, 0);
                fill.setStyle(Paint.Style.FILL);
                ink.setColor(Heykel.INK);
                float s0 = Math.min(w, h) * .2f;
                path.reset();
                if (kind == PAUSE) {
                    c.drawRoundRect(cx - s0 * .75f, cy - s0, cx - s0 * .25f, cy + s0, s0 * .12f, s0 * .12f, ink);
                    c.drawRoundRect(cx + s0 * .25f, cy - s0, cx + s0 * .75f, cy + s0, s0 * .12f, s0 * .12f, ink);
                } else if (kind == PLAY) {
                    path.moveTo(cx - s0 * .6f, cy - s0); path.lineTo(cx + s0, cy); path.lineTo(cx - s0 * .6f, cy + s0); path.close();
                    c.drawPath(path, ink);
                } else if (kind == LIST) {
                    for (int line = -1; line <= 1; line++) {
                        float y = cy + line * s0 * .72f;
                        c.drawRoundRect(cx - s0, y - s0 * .11f, cx + s0, y + s0 * .11f, 1, 1, ink);
                    }
                } else if (kind == PREV || kind == NEXT) {
                    float d = kind == NEXT ? 1 : -1;
                    path.moveTo(cx - d * s0 * .7f, cy - s0 * .8f); path.lineTo(cx + d * s0 * .45f, cy); path.lineTo(cx - d * s0 * .7f, cy + s0 * .8f); path.close();
                    c.drawPath(path, ink);
                    float bx = cx + d * s0 * .55f;
                    c.drawRect(Math.min(bx, bx + d * s0 * .22f), cy - s0 * .8f, Math.max(bx, bx + d * s0 * .22f), cy + s0 * .8f, ink);
                }
                return;
            }
            fill.setColor(f ? Ui.FOCUS : main ? (Ui.ACCENT & 0xFFFFFF) | 0xF2000000 : 0x26FFFFFF);
            float rad = Math.min(w, h) / 2;
            c.drawCircle(cx, cy, f ? rad - Ui.px(3) : rad, fill);
            if (f) {   // odak halkası: vurgu rengi odak rengiyle aynı olsa da odak belli olsun
                fill.setStyle(Paint.Style.STROKE);
                fill.setStrokeWidth(Ui.px(2.5f));
                fill.setColor(0xFFFFFFFF);
                c.drawCircle(cx, cy, rad - Ui.px(1.25f), fill);
                fill.setStyle(Paint.Style.FILL);
            }
            ink.setColor(f || main ? Ui.DARK : ink());
            float s = Math.min(w, h) * (main ? .26f : .24f);
            path.reset();
            switch (kind) {
                case PLAY:
                    path.moveTo(cx - s * .7f, cy - s); path.lineTo(cx + s * 1.0f, cy); path.lineTo(cx - s * .7f, cy + s); path.close();
                    c.drawPath(path, ink);
                    break;
                case PAUSE:
                    c.drawRoundRect(cx - s * .8f, cy - s, cx - s * .2f, cy + s, s * .15f, s * .15f, ink);
                    c.drawRoundRect(cx + s * .2f, cy - s, cx + s * .8f, cy + s, s * .15f, s * .15f, ink);
                    break;
                case LIST:
                    for (int k = -1; k <= 1; k++) c.drawRoundRect(cx - s, cy + k * s * .62f - s * .1f, cx + s, cy + k * s * .62f + s * .1f, s * .1f, s * .1f, ink);
                    break;
                case PREV: case NEXT:
                    float d = kind == NEXT ? 1 : -1;
                    path.moveTo(cx - d * s * .8f, cy - s * .85f); path.lineTo(cx + d * s * .5f, cy); path.lineTo(cx - d * s * .8f, cy + s * .85f); path.close();
                    c.drawPath(path, ink);
                    float bx = cx + d * s * .62f;
                    c.drawRect(Math.min(bx, bx + d * s * .26f), cy - s * .85f, Math.max(bx, bx + d * s * .26f), cy + s * .85f, ink);
                    break;
            }
        }
    }

    /** Kapak yokken: vurgu renginde degrade üstünde nota. */
    private static final class NoteArt extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            p.setShader(new LinearGradient(0, 0, b.width(), b.height(), (Ui.ACCENT & 0xFFFFFF) | 0xFF000000,
                    Color.rgb(Color.red(Ui.ACCENT) / 4, Color.green(Ui.ACCENT) / 4, Color.blue(Ui.ACCENT) / 4 + 30), Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(null);
            p.setColor(0xE6FFFFFF);
            float u = b.width() / 10f, x = b.width() * .38f, y = b.height() * .66f;
            c.drawOval(x - u * 1.5f, y - u, x + u * .5f, y + u * .5f, p);
            c.drawOval(x + u * 2.5f, y - u * 1.6f, x + u * 4.5f, y - u * .1f, p);
            c.drawRect(x + u * .1f, b.height() * .26f, x + u * .5f, y - u * .2f, p);
            c.drawRect(x + u * 4.1f, b.height() * .2f, x + u * 4.5f, y - u * .8f, p);
            Path beam = new Path();
            beam.moveTo(x + u * .1f, b.height() * .26f); beam.lineTo(x + u * 4.5f, b.height() * .2f);
            beam.lineTo(x + u * 4.5f, b.height() * .2f + u * .9f); beam.lineTo(x + u * .1f, b.height() * .26f + u * .9f); beam.close();
            c.drawPath(beam, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
