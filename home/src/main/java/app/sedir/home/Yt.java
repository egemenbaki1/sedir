package app.sedir.home;

import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.playlist.PlaylistInfo;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * YouTube Music'e uygulama açmadan erişim (NewPipeExtractor): şarkı arama, bir şarkıdan "radyo" (karışık liste),
 * paylaşılan çalma listeleri ve şarkının ses akışı adresi. Hesap gerekmez; kişisel kitaplık görülmez.
 * Tüm çağrılar ağ işidir; ana iş parçacığında çağrılmamalı.
 */
final class Yt {
    private Yt() { }

    static final class Track {
        String title, artist, url, thumb;
        long durationSec;
    }

    static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0";
    private static boolean ready;

    static synchronized void init() {
        if (ready) return;
        NewPipe.init(new Net(), new Localization("tr", "TR"), new ContentCountry("TR"));
        ready = true;
    }

    /** YouTube Music'te şarkı arar. */
    static List<Track> videoSearch(String q) throws Exception {
        init();
        SearchExtractor ex = ServiceList.YouTube.getSearchExtractor(q, Collections.emptyList(), "");
        ex.fetchPage();
        return tracks(ex.getInitialPage().getItems());
    }

    static List<Track> search(String q) throws Exception {
        init();
        SearchExtractor ex = ServiceList.YouTube.getSearchExtractor(q, Collections.singletonList("music_songs"), "");
        ex.fetchPage();
        return tracks(ex.getInitialPage().getItems());
    }

    /** Şarkıdan başlayan YouTube Music radyosu (benzer şarkılar). */
    static List<Track> radio(String videoId) throws Exception {
        init();
        PlaylistInfo p = PlaylistInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=" + videoId + "&list=RDAMVM" + videoId);
        return tracks(new ArrayList<>(p.getRelatedItems()));
    }

    /** Paylaşılan / herkese açık çalma listesi. */
    static List<Track> playlist(String url) throws Exception { return playlist(url, 4); }

    /** extraPages: ilk sayfadan (100 şarkı) sonra kaç sayfa daha. */
    static List<Track> playlist(String url, int extraPages) throws Exception {
        init();
        PlaylistInfo p = PlaylistInfo.getInfo(ServiceList.YouTube, www(url));
        List<InfoItem> all = new ArrayList<>(p.getRelatedItems());
        org.schabi.newpipe.extractor.Page next = p.getNextPage();
        for (int i = 0; i < extraPages && next != null; i++) {   // uzun listeler: 500 şarkıya kadar
            org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage<org.schabi.newpipe.extractor.stream.StreamInfoItem> more =
                    PlaylistInfo.getMoreItems(ServiceList.YouTube, www(url), next);
            all.addAll(more.getItems());
            next = more.getNextPage();
        }
        return tracks(all);
    }

    /** music.youtube.com/browse/VLPL… gibi bağlantıları …/playlist?list=PL… biçimine çevirir. */
    static String normalizeList(String url) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/browse/VL([A-Za-z0-9_-]+)").matcher(url);
        if (m.find()) return "https://www.youtube.com/playlist?list=" + m.group(1);
        return url;
    }

    private static String www(String url) { return url.replace("://music.youtube.com/", "://www.youtube.com/").replace("://m.youtube.com/", "://www.youtube.com/"); }

    /** Çalma listesinin adı, kalıcı adresi ve şarkı sayısı. */
    static String[] playlistMeta(String url) throws Exception {
        init();
        PlaylistInfo p = PlaylistInfo.getInfo(ServiceList.YouTube, www(url));
        return new String[]{p.getName(), p.getUrl(), String.valueOf(p.getStreamCount())};
    }

    /** Kanalın herkese açık çalma listeleri: {ad, adres, şarkı sayısı}. */
    static List<String[]> channelPlaylists(String url) throws Exception {
        init();
        List<String[]> out = new ArrayList<>();
        org.schabi.newpipe.extractor.channel.ChannelInfo ch = org.schabi.newpipe.extractor.channel.ChannelInfo.getInfo(ServiceList.YouTube, www(url));
        for (org.schabi.newpipe.extractor.linkhandler.ListLinkHandler tab : ch.getTabs()) {
            if (!tab.getContentFilters().contains(org.schabi.newpipe.extractor.channel.tabs.ChannelTabs.PLAYLISTS)) continue;
            org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo ti = org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo.getInfo(ServiceList.YouTube, tab);
            for (InfoItem it : ti.getRelatedItems()) {
                if (!(it instanceof org.schabi.newpipe.extractor.playlist.PlaylistInfoItem)) continue;
                org.schabi.newpipe.extractor.playlist.PlaylistInfoItem pl = (org.schabi.newpipe.extractor.playlist.PlaylistInfoItem) it;
                out.add(new String[]{pl.getName(), pl.getUrl(), String.valueOf(pl.getStreamCount())});
            }
        }
        return out;
    }

    /** En iyi yalnız-ses akışı (m4a tercih). */
    static String audioUrl(String pageUrl) throws Exception {
        init();
        String id = idOf(pageUrl);   // music.youtube.com adreslerini çıkarıcı kabul etmiyor
        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, id != null ? "https://www.youtube.com/watch?v=" + id : pageUrl);
        AudioStream best = null;
        for (AudioStream a : info.getAudioStreams()) {
            if (!a.isUrl()) continue;
            boolean m4a = a.getFormat() != null && "m4a".equals(a.getFormat().getSuffix());
            boolean bestM4a = best != null && best.getFormat() != null && "m4a".equals(best.getFormat().getSuffix());
            if (best == null || (m4a && !bestM4a) || (m4a == bestM4a && a.getAverageBitrate() > best.getAverageBitrate())) best = a;
        }
        if (best == null) throw new Exception(L.t("ses akışı yok", "no audio stream"));
        return best.getContent();
    }

    private static final Pattern ID = Pattern.compile("(?:v=|youtu\\.be/|/shorts/|/live/)([A-Za-z0-9_-]{11})");

    static String idOf(String url) {
        Matcher m = ID.matcher(url == null ? "" : url);
        return m.find() ? m.group(1) : null;
    }

    private static List<Track> tracks(List<? extends InfoItem> items) {
        List<Track> out = new ArrayList<>();
        for (InfoItem it : items) {
            if (!(it instanceof StreamInfoItem)) continue;
            StreamInfoItem s = (StreamInfoItem) it;
            Track t = new Track();
            t.title = s.getName();
            t.artist = s.getUploaderName() == null ? "" : s.getUploaderName().replace(" - Topic", "");
            t.url = s.getUrl();
            t.durationSec = s.getDuration();
            int bestH = -1;
            for (Image im : s.getThumbnails()) if (im.getHeight() > bestH) { bestH = im.getHeight(); t.thumb = im.getUrl(); }
            if (t.thumb == null && s.getThumbnails().size() > 0) t.thumb = s.getThumbnails().get(0).getUrl();
            out.add(t);
        }
        return out;
    }

    /** NewPipe'ın ağ katmanı: düz HttpURLConnection. */
    private static final class Net extends Downloader {
        @Override
        public Response execute(Request r) throws java.io.IOException {
            HttpURLConnection c = (HttpURLConnection) new URL(r.url()).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(20000);
            c.setRequestMethod(r.httpMethod());
            c.setRequestProperty("User-Agent", UA);
            for (Map.Entry<String, List<String>> h : r.headers().entrySet())
                for (String v : h.getValue()) c.addRequestProperty(h.getKey(), v);
            byte[] data = r.dataToSend();
            if (data != null) {
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) { o.write(data); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String body = null;
            if (in != null) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                in.close();
                body = b.toString("UTF-8");
            }
            String latest = c.getURL().toString();
            Map<String, List<String>> headers = c.getHeaderFields();
            String msg = c.getResponseMessage();
            c.disconnect();
            return new Response(code, msg, headers, body, latest);
        }
    }
}
