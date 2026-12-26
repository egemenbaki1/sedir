package app.sedir.home;

import android.content.Context;
import android.net.Uri;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

/**
 * Hareketli arka plan: temanın döngü videosunu (assets/loops/<ad>.mp4) sessiz ve tekrar ederek oynatır.
 * SurfaceView kullanılır: kareler doğrudan donanım katmanına gider, uygulamanın çizim iş parçacığına yük binmez
 * (TextureView Mi Box'ta %140 işlemci yiyordu). Altında videonun ilk karesi duvar kâğıdı olarak durur,
 * böylece video başlarken görüntü sıçramaz; buzlu cam da o kareyi kullanır.
 */
final class VideoWall extends FrameLayout {
    private final SurfaceView surface;
    private ExoPlayer player;
    private String current = "";

    VideoWall(Context c) {
        super(c);
        surface = new SurfaceView(c);
        addView(surface, new LayoutParams(-1, -1));
        mask = new Mask(c);
        LayoutParams ml = new LayoutParams(-1, -1);   // as far over the edges as the video, so it can slide with it
        int o = over();
        ml.setMargins(-o, -o, -o, -o);
        addView(mask, ml);
        setVisibility(View.GONE);
    }

    /** Döngüyü başlatır; ad boşsa durdurur. Aynı döngü zaten çalıyorsa yalnızca sürdürür. */
    void play(String name) {
        if (name == null || name.isEmpty()) { stop(); return; }
        if (name.equals(current) && player != null) { player.play(); return; }
        stop();
        current = name;
        again = () -> play(name);
        setVisibility(View.VISIBLE);
        player = new ExoPlayer.Builder(getContext()).build();
        player.setVolume(0f);
        player.setRepeatMode(Player.REPEAT_MODE_ONE);
        player.setVideoSurfaceView(surface);
        player.setMediaItem(MediaItem.fromUri(Uri.parse("asset:///loops/" + name + ".mp4")));
        player.prepare();
        player.play();
    }

    /** A theme pack's video: placed by the theme's focus point and scale, bottom hidden by cropBottom, dimmed. */
    void playPack(java.util.List<java.io.File> clips, ThemePack.Background b, int screenW, int screenH) {
        String key = "pack:" + clips.toString() + "@" + b.focusX + "," + b.focusY + "," + b.scale + "," + b.cropBottom + "," + b.dim;
        if (key.equals(current) && player != null) { player.play(); return; }
        stop();
        current = key;
        again = () -> playPack(clips, b, screenW, screenH);
        bgSpec = b;
        applyShift();
        sw = screenW;
        sh = screenH;
        setVisibility(View.VISIBLE);
        surface.setVisibility(View.VISIBLE);   // MediaCodec needs a surface before reporting video size on Mi Box.
        player = new ExoPlayer.Builder(getContext()).build();
        player.setVolume(0f);
        player.setRepeatMode(Player.REPEAT_MODE_ONE);
        player.setVideoSurfaceView(surface);
        player.addListener(new Player.Listener() {
            @Override public void onVideoSizeChanged(androidx.media3.common.VideoSize v) {
                if (v.width <= 0 || v.height <= 0) return;
                float[] r = Skeletons.placeOver(sw, sh, v.width, v.height, bgSpec, over());
                LayoutParams lp = new LayoutParams(Math.round(r[2]), Math.round(r[3]));
                lp.leftMargin = Math.round(r[0]);
                lp.topMargin = Math.round(r[1]);
                surface.setLayoutParams(lp);
                mask.set(r, bgSpec);
                applyShift();
                surface.setVisibility(View.VISIBLE);
            }
            @Override public void onPlayerError(androidx.media3.common.PlaybackException e) {
                android.util.Log.w("SedirHome", "theme video can't play; showing the poster", e);
                stop();
            }
        });
        java.util.List<MediaItem> items = new java.util.ArrayList<>();
        for (java.io.File clip : clips) items.add(MediaItem.fromUri(Uri.fromFile(clip)));
        if (items.size() > 1) {
            player.setRepeatMode(Player.REPEAT_MODE_ALL);
            player.addListener(new Player.Listener() {
                @Override public void onMediaItemTransition(MediaItem item, int reason) {
                    if (player != null) android.util.Log.i("SedirPlaylist", "Clip " + (player.getCurrentMediaItemIndex()+1) + "/" + items.size());
                }
            });
        }
        player.setMediaItems(items);
        player.prepare();
        player.play();
    }

    private ThemePack.Background bgSpec;
    private int sw, sh;
    private final Mask mask;

    /**
     * How far a theme's video (and its poster, {@link Skeletons#placeOver}) reaches past each screen edge: room for
     * the focus parallax ({@link ArtHud.Depth#FAR}) plus a margin.
     */
    static int over() { return Ui.px(ArtHud.Depth.FAR + 4); }

    /**
     * Focus parallax for a theme's video (Heykel, Sinema): the video and its mask slide together, by translation
     * only. The SurfaceView's position follows the view tree's frame on Android 7 and later, so the picture is not
     * redrawn; the poster underneath (MainActivity.wallLook) moves the same way. A loop without a theme pack (no
     * placement over the edges) stays where it is.
     */
    void shift(float x, float y) {
        shiftX = x;
        shiftY = y;
        applyShift();
    }

    /** Where the poster is now; kept across pause/resume, so a loop that starts again starts over its poster. */
    private float shiftX, shiftY;

    private void applyShift() {
        float x = bgSpec == null ? 0 : shiftX, y = bgSpec == null ? 0 : shiftY;
        surface.setTranslationX(x);
        surface.setTranslationY(y);
        // an even dim looks the same wherever it is: the mask moves only when it hides the media's bottom (a crop
        // line must stay on the video), which no built-in theme does; one layer fewer moving with the video
        boolean crop = mask.cutY >= 0;
        mask.setTranslationX(crop ? x : 0);
        mask.setTranslationY(crop ? y : 0);
    }

    /** Hides the bottom of the media behind the background colour (soft edge) and dims the whole video. */
    static final class Mask extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint();
        float cutY = -1;
        private float edge;
        private int colour, dim;

        Mask(Context c) { super(c); }

        void set(float[] place, ThemePack.Background b) {
            // (the caller re-applies the shift after this: the crop decides whether the mask moves)
            colour = b.colorA;
            dim = Math.round(b.dim * 255) << 24;
            edge = place[3] * .06f;
            // the mask starts over() above the wall's top edge
            cutY = b.cropBottom > 0 ? place[1] + over() + place[3] * (1 - b.cropBottom) : -1;
            invalidate();
        }

        void clear() { cutY = -1; dim = 0; invalidate(); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            if (dim != 0) c.drawColor(dim);
            if (cutY < 0) return;
            int clear = colour & 0x00FFFFFF;
            paint.setShader(new android.graphics.LinearGradient(0, cutY - edge, 0, cutY, clear, colour, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, cutY - edge, getWidth(), cutY, paint);
            paint.setShader(null);
            paint.setColor(colour);
            c.drawRect(0, cutY, getWidth(), getHeight(), paint);
        }
    }

    /** The last play call, so {@link #resume()} can build the loop again after {@link #pause()} let it go. */
    private Runnable again;

    void stop() {
        current = "";
        again = null;
        if (player != null) { player.release(); player = null; }
        surface.setLayoutParams(new LayoutParams(-1, -1));
        bgSpec = null;
        applyShift();
        mask.clear();
        setVisibility(View.GONE);
    }

    /**
     * The home screen left the front: let go of the player, not just pause it. A paused ExoPlayer keeps its
     * hardware video decoder and ~50 MB of the Mi Box's video memory (CMA); YouTube started over Sedir then
     * froze its picture while the sound went on, or skipped and closed videos. The poster stays underneath.
     */
    void pause() {
        if (player == null) return;
        Runnable a = again;
        stop();
        again = a;
    }

    void resume() {
        if (player != null) { player.play(); return; }
        Runnable a = again;
        if (a != null) a.run();
    }
}
