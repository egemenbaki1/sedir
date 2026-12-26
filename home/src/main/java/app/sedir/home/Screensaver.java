package app.sedir.home;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

/**
 * Ekran koruyucu: manzaralar arasında yavaşça geçiş + büyük saat ve tarih.
 * Ekran yanmasın diye saat bloğu her dakika küçük bir mesafe yer değiştirir.
 */
public class Screensaver extends DreamService {
    private static final String[] DAYS = L.tr() ? new String[]{"Pazar", "Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi"} : new String[]{"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] MONTHS = L.tr() ? new String[]{"Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"} : new String[]{"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private ImageView a, b, front;
    private View dim;
    private Bitmap frontBmp;
    private TextView clock, date, place;
    private LinearLayout block;
    private int index;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        active = true;
        notifyState();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        int w = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        Ui.init(this, w);
        Walls.init(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        a = new ImageView(this);
        b = new ImageView(this);
        for (ImageView v : new ImageView[]{a, b}) {
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        }
        b.setAlpha(0f);
        front = a;
        dim = new View(this);
        dim.setBackgroundColor(0x66000000);
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        clock = Ui.text(this, Ui.serifLight, 200, Ui.INK);
        clock.setFontFeatureSettings("'lnum'");
        // ":" işaretinden sonra satır kırılıp dakikanın kaybolmaması için tek satır
        clock.setSingleLine(true);
        clock.setMaxLines(1);
        clock.setEllipsize(null);
        clock.setHorizontallyScrolling(false);
        clock.setIncludeFontPadding(false);
        clock.setLetterSpacing(-.03f);
        date = Ui.text(this, Ui.sans300, 36, Ui.INK_DIM);
        place = Ui.text(this, Ui.sans500, 20, Ui.INK_DIM);
        block.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
        dl.topMargin = Ui.px(8);
        block.addView(date, dl);
        block.addView(place);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);   // tüm genişlik: saat sığsın
        bp.setMargins(Ui.px(110), 0, 0, Ui.px(110));
        root.addView(block, bp);
        setContentView(root);
        ColorAid.cover(root);   // the colour filter, as on the home screen

        album = Album.photos(this);
        art = album.isEmpty() && Art.on(this);
        if (art) {   // paintings are shown whole on black, under a lighter veil
            for (ImageView v : new ImageView[]{a, b}) v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            dim.setBackgroundColor(0x33000000);
        }
        index = art ? (int) (System.currentTimeMillis() / 86_400_000L % Art.WORKS.length) : album.isEmpty() ? Walls.autoIndex(Calendar.getInstance()) : 0;
        showWall(index, false);
        ui.post(tick);
        ui.postDelayed(rotate, 60_000);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Calendar c = Calendar.getInstance();
            clock.setText(String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)));
            String pray = Prayer.on(Screensaver.this) ? Prayer.nextLine(Screensaver.this) : null;
            date.setText(DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)]
                    + (pray == null ? "" : "   ·   " + pray));
            // ekran yanmasın: her dakika birkaç piksel kay
            int m = c.get(Calendar.MINUTE);
            block.setTranslationX(Ui.px((m % 5) * 14));
            block.setTranslationY(-Ui.px((m % 3) * 12));
            ui.postDelayed(this, 60_000 - (c.get(Calendar.SECOND) * 1000L) + 50);
        }
    };

    /** Her dakika bir sonraki manzaraya yumuşak geçiş. */
    private final Runnable rotate = new Runnable() {
        @Override public void run() {
            index = (index + 1) % (art ? Art.WORKS.length : album.isEmpty() ? Walls.COUNT : album.size());
            showWall(index, true);
            ui.postDelayed(this, art ? 90_000 : album.isEmpty() ? 60_000 : 30_000);   // albüm fotoğrafları daha sık değişir, tablolar daha yavaş
        }
    };

    private volatile boolean attached;
    private static volatile boolean active;
    private static volatile Runnable stateListener;

    static boolean isActive() { return active; }

    static void setStateListener(Runnable r) { stateListener = r; }

    private void notifyState() {
        Runnable r = stateListener;
        if (r != null) ui.post(r);
    }
    /** Telefondan gönderilen fotoğraflar (varsa manzaralar yerine bunlar döner). */
    private java.util.List<java.io.File> album = new java.util.ArrayList<>();
    private boolean art;

    private void showWall(int i, boolean fade) {
        boolean photos = !album.isEmpty();
        place.setText(art ? Art.caption(i) : photos ? L.t("Albüm   ·   ", "Album   ·   ") + (i + 1) + " / " + album.size() : Walls.NAMES[i] + "   ·   " + Walls.CREDITS[i]);
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        new Thread(() -> {
            Bitmap bmp = art ? Art.render(this, i, Math.max(w, h), Math.min(w, h))
                    : photos ? Album.render(album.get(i), Math.max(w, h), Math.min(w, h)) : Walls.render(i, Math.max(w, h), Math.min(w, h));
            if (bmp == null && art) { ui.post(() -> { if (attached) { index = (i + 1) % Art.WORKS.length; } }); return; }   // offline: the next one is tried at the next turn
            if (bmp == null) return;
            ui.post(() -> {
                if (!attached) { bmp.recycle(); return; }   // ekran koruyucu bu arada kapandı
                ImageView back = front == a ? b : a, old = front;
                Bitmap oldBmp = frontBmp;
                back.setImageBitmap(bmp);
                frontBmp = bmp;
                front = back;
                if (!fade) { back.setAlpha(1f); old.setAlpha(0f); if (oldBmp != null) oldBmp.recycle(); return; }
                back.animate().alpha(1f).setDuration(3000).start();
                old.animate().alpha(0f).setDuration(3000).withEndAction(() -> {
                    old.setImageDrawable(null);
                    if (oldBmp != null) oldBmp.recycle();
                }).start();
            });
        }).start();
    }

    @Override
    public void onDetachedFromWindow() {
        attached = false;
        active = false;
        ui.removeCallbacksAndMessages(null);
        // after clearing the queue, otherwise the 'dream ended' post is dropped and effects stay paused
        notifyState();
        // manzara resimlerini hemen bırak (her biri ~8 MB); aksi halde bellekte/takasta birikiyordu
        for (ImageView v : new ImageView[]{a, b}) { if (v != null) { v.animate().cancel(); v.setImageDrawable(null); } }
        if (frontBmp != null) { frontBmp.recycle(); frontBmp = null; }
        super.onDetachedFromWindow();
        System.gc();
    }
}
