package app.sedir.home;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Duvar müzik çaları: YouTube Music şarkılarını Sedir Home'un içinde, uygulamayı açmadan çalar.
 * Arka planda (başka uygulama açıkken de) çalmaya devam eder; Android medya oturumu yayınlar, böylece duvar kartı,
 * kumandanın medya tuşları ve ses odağı (video açılınca duraklama) kendiliğinden çalışır.
 * Kuyruk bitmeye yakınken son şarkının radyosuyla uzar.
 */
public class MusicService extends Service {
    static final String A_QUERY = "q", A_REQUEST = "req", A_AUTO = "auto", A_TOGGLE = "toggle", A_NEXT = "next", A_PREV = "prev", A_FWD = "fwd", A_BACK = "back", A_QUEUE = "queue";

    static void send(Context c, String action, String arg) {
        Intent i = new Intent(c, MusicService.class).setAction(action);
        if (arg != null) i.putExtra("arg", arg);
        try { c.startForegroundService(i); } catch (Exception e) { android.util.Log.w("SedirHome", "müzik servisi", e); }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    /** Sıradaki şarkının ses adresini önceden çözen ayrı iş parçacığı (geçişte bekleme olmasın). */
    private final ExecutorService pre = Executors.newSingleThreadExecutor();
    /** şarkı sayfası → {ses adresi, çözüldüğü an}; YouTube adresleri birkaç saat geçerli, 2 saat sonra yenilenir. */
    private final java.util.Map<String, Object[]> ready = java.util.Collections.synchronizedMap(new java.util.HashMap<>());
    private final List<Yt.Track> queue = new ArrayList<>();
    private int index = -1, errors, loadSeq;
    private boolean extending;
    private ExoPlayer exo;
    private MediaSession session;
    private static volatile MediaSession.Token currentToken;
    static MediaSession.Token token() { return currentToken; }
    private Bitmap art;
    private String status = "";
    /** This song has played (a drop then retries it instead of skipping), and since when it has been failing. */
    private boolean songPlayed;
    private long failingSince;

    @Override
    @androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("music", L.t("Duvar müzik çaları", "Wall music player"), NotificationManager.IMPORTANCE_MIN));
        startForeground(8788, new Notification.Builder(this, "music").setSmallIcon(R.drawable.ic_volume)
                .setContentTitle(L.t("Müzik çalıyor", "Music playing")).setOngoing(true).build());
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory().setUserAgent(Yt.UA).setAllowCrossProtocolRedirects(true);
        exo = new ExoPlayer.Builder(this).setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
                .setHandleAudioBecomingNoisy(true)
                .build();
        exo.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int s) {
                if (s == Player.STATE_ENDED) skip(1);
                publish();
            }
            @Override public void onIsPlayingChanged(boolean p) {
                if (p) {
                    errors = 0;
                    songPlayed = true;
                    if (failingSince > 0) { failingSince = 0; status = ""; }
                }
                publish();
            }
            @Override public void onPlayerError(PlaybackException e) {
                android.util.Log.w("SedirHome", "müzik oynatma hatası", e);
                long now = System.currentTimeMillis();
                if (Reconnect.retry(e.errorCode, songPlayed, failingSince == 0 ? 0 : now - failingSince)) {
                    if (failingSince == 0) failingSince = now;
                    status = L.t("Bağlantı koptu · yeniden bağlanılıyor…", "Connection lost · reconnecting…");
                    publish();
                    final int seq = loadSeq;
                    ui.postDelayed(() -> { if (seq == loadSeq && exo.getPlayerError() != null) exo.prepare(); }, Reconnect.EVERY_MS);
                    return;
                }
                failingSince = 0;
                if (++errors <= 3) skip(1); else { status = L.t("Çalınamadı", "Couldn't play"); publish(); }
            }
        });
        session = new MediaSession(this, "SedirHomeMuzik");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { if (index < 0) auto(); else exo.play(); }
            @Override public void onPause() { exo.pause(); }
            @Override public void onSkipToNext() { skip(1); }
            @Override public void onSkipToPrevious() { if (exo.getCurrentPosition() > 5000) exo.seekTo(0); else skip(-1); }
            @Override public void onFastForward() { seekBy(15000); }   // kumandadaki ⏩ ⏪
            @Override public void onRewind() { seekBy(-15000); }
            @Override public void onSeekTo(long pos) { exo.seekTo(pos); publish(); }
            @Override public void onStop() { stopSelf(); }
        });
        session.setActive(true);
        currentToken = session.getSessionToken();
        publish();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        String arg = intent == null ? null : intent.getStringExtra("arg");
        if (A_QUERY.equals(a)) load(() -> Yt.search(arg), "“" + arg + "”");
        else if (A_REQUEST.equals(a)) request(arg);
        else if (A_QUEUE.equals(a)) queue(arg);
        else if (A_AUTO.equals(a)) { if (index >= 0 && !exo.isPlaying()) exo.play(); else if (index < 0) auto(); }
        else if (A_TOGGLE.equals(a)) { if (index < 0) auto(); else if (exo.isPlaying()) exo.pause(); else exo.play(); }
        else if (A_NEXT.equals(a)) skip(1);
        else if (A_PREV.equals(a)) skip(-1);
        else if (A_FWD.equals(a) || A_BACK.equals(a)) seekBy(A_FWD.equals(a) ? 15000 : -15000);
        return START_NOT_STICKY;
    }

    /** Telefondan gelen istek: çalma listesi bağlantısı, şarkı bağlantısı (radyosuyla) ya da arama metni. */
    /** Uzun listenin kalanı çalmaya başladıktan sonra arkada eklenir. */
    private String fullList;
    private final ExecutorService more = Executors.newSingleThreadExecutor();

    private void request(String q) {
        fullList = null;
        if (q == null || q.trim().isEmpty()) return;
        final String s = Yt.normalizeList(q.trim());
        getSharedPreferences("home", MODE_PRIVATE).edit().putString("music_last", s).apply();
        android.util.Log.i("SedirHome", "müzik isteği: " + s);
        if (s.startsWith("http") && s.contains("list=") && !s.contains("list=RD")) { fullList = s; load(() -> Yt.playlist(s, 0), listName(s)); }   // ilk 100 şarkıyla hemen başla
        else if (s.startsWith("http") && Yt.idOf(s) != null) load(() -> {   // a single song plays that song only
            String id = Yt.idOf(s);
            List<Yt.Track> r = Yt.radio(id), one = new java.util.ArrayList<>();
            for (Yt.Track t : r) if (id.equals(Yt.idOf(t.url))) { one.add(t); break; }
            if (one.isEmpty() && !r.isEmpty()) one.add(r.get(0));
            return one;
        }, L.t("Gönderdiğin şarkı", "The song you sent"));
        else load(() -> Yt.search(s), "“" + s + "”");
    }

    /**
     * Songs picked on the list page: first line the list's name, then one "id<TAB>title" per song, the picked one first.
     * They play here, on the home screen's music player, in that order.
     */
    static String queueArg(String name, List<String[]> idTitle) {
        StringBuilder b = new StringBuilder(name.replace('\n', ' '));
        for (String[] it : idTitle) b.append('\n').append(it[0]).append('\t').append(it[1].replace('\n', ' ').replace('\t', ' '));
        return b.toString();
    }

    static List<Yt.Track> parseQueue(String arg) {
        List<Yt.Track> l = new ArrayList<>();
        if (arg == null) return l;
        String[] lines = arg.split("\n");
        for (int i = 1; i < lines.length; i++) {
            int tab = lines[i].indexOf('\t');
            String id = tab < 0 ? lines[i] : lines[i].substring(0, tab);
            if (!id.matches("[A-Za-z0-9_-]{11}")) continue;
            Yt.Track t = new Yt.Track();
            t.url = "https://www.youtube.com/watch?v=" + id;
            t.title = tab < 0 ? "" : lines[i].substring(tab + 1);
            t.artist = lines[0];
            t.thumb = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
            l.add(t);
        }
        return l;
    }

    private void queue(String arg) {
        fullList = null;
        List<Yt.Track> l = parseQueue(arg);
        if (l.isEmpty()) return;
        getSharedPreferences("home", MODE_PRIVATE).edit().putString("music_last", l.get(0).url).apply();
        android.util.Log.i("SedirHome", "müzik kuyruğu: " + l.size() + " şarkı, ilk " + l.get(0).url);
        load(() -> l, l.get(0).artist);
    }

    /** Oynat'a basıldı, kuyruk yok: son dinlenen şarkının radyosu; hiç yoksa Türkçe popüler. */
    private void auto() {
        // Only what the user sent: the last link, else their first list. No suggestions of our own.
        String last = getSharedPreferences("home", MODE_PRIVATE).getString("music_last", "");
        if (!last.isEmpty()) { request(last); return; }
        java.util.List<MusicLists.Item> mine = MusicLists.all(this);
        if (!mine.isEmpty()) { request(mine.get(0).url); return; }
        android.widget.Toast.makeText(this, L.t("Önce ≡ ile bir liste seçin (Ayarlar › Müzik listeleri)", "Pick a list with ≡ first (Settings › Music lists)"), android.widget.Toast.LENGTH_LONG).show();
    }

    private String listName(String url) {
        for (MusicLists.Item it : MusicLists.all(this)) if (it.url.equals(url)) return it.title;
        return L.t("Çalma listesi", "Playlist");
    }

    interface Source { List<Yt.Track> get() throws Exception; }

    private int loadSeqList;

    private void load(Source src, String label) {
        final int seq = ++loadSeq;
        loadSeqList = seq;
        status = label + L.t(" hazırlanıyor…", " getting ready…");
        exo.stop();
        publishLoading(label);
        io.execute(() -> {
            List<Yt.Track> l;
            try { l = src.get(); } catch (Exception e) { android.util.Log.w("SedirHome", "müzik listesi: " + label, e); l = new ArrayList<>(); }
            android.util.Log.i("SedirHome", "müzik listesi " + label + ": " + l.size() + " şarkı");
            final List<Yt.Track> got = l;
            ui.post(() -> {
                if (seq != loadSeq) return;
                if (got.isEmpty()) { status = L.t("Şarkı bulunamadı", "No songs found"); publish(); return; }
                queue.clear();
                queue.addAll(got);
                errors = 0;
                playAt(0);
                final String fl = fullList;
                fullList = null;
                if (fl != null && got.size() >= 95) more.execute(() -> {
                    try {
                        List<Yt.Track> all = Yt.playlist(fl, 4);
                        ui.post(() -> {
                            if (seq != loadSeqList) return;
                            java.util.Set<String> have = new java.util.HashSet<>();
                            for (Yt.Track t : queue) have.add(t.url);
                            int n = 0;
                            for (Yt.Track t : all) if (have.add(t.url)) { queue.add(t); n++; }
                            android.util.Log.i("SedirHome", "müzik listesinin kalanı eklendi: " + n);
                        });
                    } catch (Exception e) { android.util.Log.w("SedirHome", "liste devamı", e); }
                });
            });
        });
    }

    private void seekBy(long d) {
        if (index < 0) return;
        long dur = exo.getDuration();
        long to = Math.max(0, exo.getCurrentPosition() + d);
        if (dur > 0) to = Math.min(dur - 1000, to);
        exo.seekTo(to);
        publish();
    }

    private void skip(int d) {
        if (queue.isEmpty()) return;
        int n = index + d;
        if (n < 0) n = 0;
        if (n >= queue.size()) { extend(true); return; }
        playAt(n);
    }

    /** Kuyruğu son şarkının radyosuyla uzatır. */
    private void extend(boolean thenNext) {
        if (extending || index < 0 || index >= queue.size()) return;
        extending = true;
        final String id = Yt.idOf(queue.get(index).url);
        io.execute(() -> {
            List<Yt.Track> more = new ArrayList<>();
            try { if (id != null) more = Yt.radio(id); } catch (Exception ignored) { }
            final List<Yt.Track> got = more;
            ui.post(() -> {
                extending = false;
                java.util.Set<String> have = new java.util.HashSet<>();
                for (Yt.Track t : queue) have.add(t.url);
                for (Yt.Track t : got) if (have.add(t.url)) queue.add(t);
                if (thenNext && index + 1 < queue.size()) playAt(index + 1);
            });
        });
    }

    private String cached(String page) {
        Object[] c = ready.get(page);
        return c != null && System.currentTimeMillis() - (Long) c[1] < 2 * 3600_000L ? (String) c[0] : null;
    }

    private String resolve(String page) throws Exception {
        String u = cached(page);
        if (u != null) return u;
        u = Yt.audioUrl(page);
        ready.put(page, new Object[]{u, System.currentTimeMillis()});
        return u;
    }

    /** Çalan şarkı başlayınca sıradakini hazırla. */
    private void prefetchNext() {
        if (index + 1 >= queue.size()) return;
        final String page = queue.get(index + 1).url;
        if (cached(page) != null) return;
        pre.execute(() -> { try { resolve(page); } catch (Exception ignored) { } });
    }

    private void playAt(int i) {
        index = i;
        songPlayed = false;
        failingSince = 0;
        final Yt.Track t = queue.get(i);
        final int seq = ++loadSeq;
        art = null;
        status = "";
        final String hot = cached(t.url);
        if (hot != null) {   // önceden hazırlandı: hemen çal
            start(hot);
            loadArt(t, seq);
            return;
        }
        exo.stop();
        publishLoading(null);
        io.execute(() -> {
            String url = null;
            try { url = resolve(t.url); } catch (Exception e) { android.util.Log.w("SedirHome", "ses akışı: " + t.title, e); }
            final String u = url;
            ui.post(() -> {
                if (seq != loadSeq) return;
                if (u == null) { if (++errors <= 3) skip(1); else { status = L.t("Çalınamadı", "Couldn't play"); publish(); } return; }
                start(u);
                loadArt(t, seq);
            });
        });
    }

    private void start(String audio) {
        exo.setMediaItem(MediaItem.fromUri(audio));
        exo.prepare();
        exo.play();
        publish();
        if (index >= queue.size() - 2) extend(false);
        prefetchNext();
    }

    /** Kapak çalmayı bekletmez: şarkı başladıktan sonra gelir. */
    private void loadArt(Yt.Track t, int seq) {
        pre.execute(() -> {
            Bitmap b = fetch(t.thumb);
            if (b == null) {   // YouTube Music kapağı gelmezse videonun küçük resmi
                String id = Yt.idOf(t.url);
                if (id != null) b = fetch("https://i.ytimg.com/vi/" + id + "/hqdefault.jpg");
            }
            final Bitmap fb = b;
            ui.post(() -> { if (seq == loadSeq && fb != null) { art = fb; publish(); } });
        });
    }

    private static Bitmap fetch(String url) {
        if (url == null) return null;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent", Yt.UA);
            Bitmap b = BitmapFactory.decodeStream(c.getInputStream());
            c.disconnect();
            if (b == null) { android.util.Log.w("SedirHome", "kapak çözülemedi: " + url); return null; }
            // YouTube kapakları 16:9 ve kenarları siyah: ortadaki kareyi al
            int s = Math.min(b.getWidth(), b.getHeight());
            if (b.getWidth() > b.getHeight() * 1.2f) {
                int h = b.getHeight(), w = b.getWidth();
                int sq = Math.min(w, Math.round(h * .75f));
                return Bitmap.createBitmap(b, (w - sq) / 2, (h - sq) / 2, sq, sq);
            }
            return Bitmap.createBitmap(b, (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s);
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "kapak: " + url + " " + e);
            return null;
        }
    }

    // ---------------------------------------------------------------- medya oturumu
    private void publishLoading(String label) {
        MediaMetadata.Builder m = new MediaMetadata.Builder();
        if (index >= 0 && index < queue.size() && label == null) {
            Yt.Track t = queue.get(index);
            m.putString(MediaMetadata.METADATA_KEY_TITLE, t.title).putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist);
        } else m.putString(MediaMetadata.METADATA_KEY_TITLE, label == null ? L.t("Yükleniyor…", "Loading…") : label).putString(MediaMetadata.METADATA_KEY_ARTIST, L.t("Hazırlanıyor…", "Getting ready…"));
        session.setMetadata(m.build());
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions())
                .setState(PlaybackState.STATE_BUFFERING, 0, 0, SystemClock.elapsedRealtime()).build());
    }

    private void publish() {
        if (session == null) return;
        if (index >= 0 && index < queue.size()) {
            Yt.Track t = queue.get(index);
            MediaMetadata.Builder m = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, TextUtils.isEmpty(status) ? t.artist : status);
            long d = exo.getDuration();
            m.putLong(MediaMetadata.METADATA_KEY_DURATION, d > 0 ? d : t.durationSec * 1000);
            if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
            session.setMetadata(m.build());
        } else if (!status.isEmpty()) {
            session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, status)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "YouTube Music").build());
        }
        int st = exo.getPlaybackState() == Player.STATE_BUFFERING ? PlaybackState.STATE_BUFFERING
                : exo.isPlaying() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions())
                .setState(st, exo.getCurrentPosition(), exo.isPlaying() ? 1f : 0f, SystemClock.elapsedRealtime()).build());
    }

    private static long actions() {
        return PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP
                | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND;
    }

    @Override
    public void onDestroy() {
        loadSeq++;
        io.shutdownNow();
        more.shutdownNow();
        pre.shutdownNow();
        if (session != null) { currentToken = null; session.setActive(false); session.release(); }
        if (exo != null) exo.release();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
