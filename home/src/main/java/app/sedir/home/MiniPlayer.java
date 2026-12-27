package app.sedir.home;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.net.Uri;
import android.webkit.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.util.function.Consumer;
import app.sedir.home.VideoLibrary.Video;

/** Only the official iframe plays media. No native Javascript bridge. */
final class MiniPlayer {
    private final Activity host;
    private final FrameLayout surface;
    private final Consumer<String> status;
    private WebView web;
    private String last = "";
    private int awaiting;
    private int generation;
    /** Never show YouTube's own controls (the home screen's window draws its own). */
    boolean bare;
    /** How far the video is, 0..1, on every poll while it plays (null: not wanted). */
    java.util.function.DoubleConsumer progress;
    /** Seconds played and the video's length (0 until known). */
    private double time, length;
    /** Where the video is and how long it is, in ms (0 until the player has said). */
    long timeMs() { return (long) (time * 1000); }
    long lengthMs() { return (long) (length * 1000); }

    MiniPlayer(Activity host, FrameLayout surface, Consumer<String> status) {
        this.host = host;
        this.surface = surface;
        this.status = status;
    }

    void load(Video v) { load(v, false); }

    static boolean captionsOn(android.content.Context c) {
        android.view.accessibility.CaptioningManager cm = (android.view.accessibility.CaptioningManager) c.getSystemService(android.content.Context.CAPTIONING_SERVICE);
        return cm != null && cm.isEnabled();
    }

    /** The captions language the TV asks for, else the TV's own language: "tr", "en"… */
    static String captionLang(android.content.Context c) {
        android.view.accessibility.CaptioningManager cm = (android.view.accessibility.CaptioningManager) c.getSystemService(android.content.Context.CAPTIONING_SERVICE);
        java.util.Locale l = cm == null ? null : cm.getLocale();
        if (l == null) l = c.getResources().getConfiguration().getLocales().get(0);
        return l.getLanguage().replaceAll("[^a-z]", "");
    }

    /** Player options for captions in the bare window: on in the asked language, or kept off. */
    static String captionVars(boolean on, String lang) {
        return on ? "cc_load_policy:1,cc_lang_pref:'" + lang.replaceAll("[^a-z]", "") + "'," : "cc_load_policy:0,";
    }

    /** With captions off the caption modules are taken out once it plays (YouTube may show them anyway); on, left alone. */
    static String captionScript(boolean on) {
        return on ? "" : ";if(e.data==1&&p.unloadModule){p.unloadModule('captions');p.unloadModule('cc')}";
    }

    /** {@code muted}: the home screen's mini screen starts silent; {@link #unmute()} turns the sound on. */
    @SuppressLint("SetJavaScriptEnabled")
    void load(Video v, boolean muted) {
        release();
        time = length = 0;
        int token = generation;
        try {
            // Chromium keeps the screen on for any playing video by calling setKeepScreenOn(true) on the WebView, even
            // for the muted preview, so a TV left on the home screen never slept. HomeTube.keepAwake decides instead.
            WebView w = new WebView(host) {
                @Override public void setKeepScreenOn(boolean on) { super.setKeepScreenOn(false); }
            };
            web = w;
            w.setBackgroundColor(0xff060708);
            w.setFocusable(false);
            w.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);   // the window around it carries the name
            w.setClickable(false);   // no touch on a TV; the window around it takes the keys
            w.setFocusableInTouchMode(false);
            w.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            w.getSettings().setAllowFileAccess(false);
            w.getSettings().setAllowContentAccess(false);
            w.getSettings().setJavaScriptEnabled(true);
            w.getSettings().setMediaPlaybackRequiresUserGesture(false);
            w.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                    if (!req.isForMainFrame()) return false;
                    Uri u = req.getUrl();
                    if (req.hasGesture() && "https".equals(u.getScheme()) &&
                            ("www.youtube.com".equals(u.getHost()) || "youtube.com".equals(u.getHost()))) {
                        try { host.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,u)); }
                        catch (RuntimeException ignored) { }
                    }
                    return true;
                }
                @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    if (view==web) { release(); status.accept("error"); }
                    return true;
                }
            });
            surface.addView(w, new FrameLayout.LayoutParams(-1,-1));
            String origin = "https://" + host.getPackageName();
            String source = v.playlist ? "listType:'playlist',list:'"+v.id+"'" : "";
            String id = v.playlist ? "" : "videoId:'"+v.id+"',";
            // The TV's captions setting (Settings › Accessibility › Captions): someone who cannot hear reads the silent
            // preview too. Off, the preview stays clean as before.
            boolean cc = captionsOn(host);
            String ccLang = captionLang(host);
            if (cc) android.util.Log.i("SedirTube", "mini window with captions, " + ccLang);
            String doc = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<style>body,html,#player{margin:0;width:100%;height:100%;background:black;border:0}</style>"
                + "<div id=player></div><script>var state='loading',p;"
                + "function onYouTubeIframeAPIReady(){p=new YT.Player('player',{"+id
                + "playerVars:{autoplay:1,playsinline:1,fs:0,"+(muted?"mute:1,":"")+(muted||bare?"controls:0,disablekb:1,"+captionVars(cc,ccLang)+"iv_load_policy:3,rel:0,":"")+"origin:'"+origin+"',"+source+"},"
                + "events:{onReady:function(){p.playVideo()},onAutoplayBlocked:function(){state='blocked'},"
                + "onStateChange:function(e){state=String(e.data)"+(muted||bare?captionScript(cc):"")+"},onError:function(e){state='error'+e.data}}})}"
                + "</script><script src='https://www.youtube.com/iframe_api'></script>";
            w.loadDataWithBaseURL(origin+"/",doc,"text/html","UTF-8",null);
            last = "";
            awaiting = 0;
            poll(token);
        } catch (RuntimeException | LinkageError e) {
            release();
            status.accept("error");
        }
    }

    private void poll(int token) {
        if (token!=generation || web==null) return;
        web.evaluateJavascript("typeof state=='string'?state+'|'+(window.p&&p.getDuration?p.getCurrentTime()+'|'+p.getDuration():'0|0'):'loading'", s -> {
            if (token!=generation || web==null) return;
            String raw = s==null ? "loading" : s.replace("\"","");
            int bar = raw.indexOf('|');
            String next = bar<0 ? raw : raw.substring(0,bar);
            if (bar>=0 && progress!=null) {
                String[] tl = raw.substring(bar+1).split("\\|");
                try {
                    time = Double.parseDouble(tl[0]);
                    length = tl.length > 1 ? Double.parseDouble(tl[1]) : 0;
                    if (length > 0) progress.accept(Math.min(1, time / length));
                } catch (NumberFormatException ignored) { }
            }
            if ("1".equals(next) || "2".equals(next)) awaiting = 0;
            else if (++awaiting > 30) {
                release();
                status.accept("timeout");
                return;
            }
            if (!next.equals(last)) {
                last = next;
                status.accept(next);
            }
            if (web!=null && generation==token && !next.startsWith("error") && !next.equals("0"))
                web.postDelayed(() -> poll(token),500);
        });
    }
    boolean active() { return web!=null && !last.startsWith("error") && !last.equals("0"); }

    void unmute() {
        if (web!=null) web.evaluateJavascript("if(window.p&&p.unMute){p.unMute();p.setVolume(100);p.playVideo()}",null);
    }

    /** Seconds left, or a large number while the length is unknown. */
    double remaining() { return length > 0 ? Math.max(0, length - time) : Double.MAX_VALUE; }

    void mute() {
        if (web!=null) web.evaluateJavascript("if(window.p&&p.mute){p.mute()}",null);
    }

    boolean toggle() {
        if (web==null || last.startsWith("error") || last.equals("0")) return false;
        web.evaluateJavascript("if(window.p&&p.playVideo){if(p.getPlayerState()==1)p.pauseVideo();else p.playVideo()}",null);
        return true;
    }
    void release() {
        generation++;
        if (web==null) return;
        web.onPause();               // stop the sound at once, before the page is torn down
        web.loadUrl("about:blank");
        surface.removeView(web);
        web.destroy();
        web = null;
    }
}
