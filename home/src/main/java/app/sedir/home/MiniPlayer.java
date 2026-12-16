package app.sedir.home;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.net.Uri;
import android.webkit.*;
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

    MiniPlayer(Activity host, FrameLayout surface, Consumer<String> status) {
        this.host = host;
        this.surface = surface;
        this.status = status;
    }

    void load(Video v) { load(v, false); }

    /** {@code muted}: the home screen's mini screen starts silent; {@link #unmute()} turns the sound on. */
    @SuppressLint("SetJavaScriptEnabled")
    void load(Video v, boolean muted) {
        release();
        int token = generation;
        try {
            WebView w = new WebView(host);
            web = w;
            w.setBackgroundColor(0xff060708);
            w.setFocusable(false);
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
            String doc = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<style>body,html,#player{margin:0;width:100%;height:100%;background:black;border:0}</style>"
                + "<div id=player></div><script>var state='loading',p;"
                + "function onYouTubeIframeAPIReady(){p=new YT.Player('player',{"+id
                + "playerVars:{autoplay:1,playsinline:1,fs:0,"+(muted?"mute:1,controls:0,disablekb:1,cc_load_policy:0,iv_load_policy:3,":"")+"origin:'"+origin+"',"+source+"},"
                + "events:{onReady:function(){p.playVideo()},onAutoplayBlocked:function(){state='blocked'},"
                + "onStateChange:function(e){state=String(e.data)"+(muted?";if(e.data==1&&p.unloadModule){p.unloadModule('captions');p.unloadModule('cc')}":"")+"},onError:function(e){state='error'+e.data}}})}"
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
        web.evaluateJavascript("typeof state=='string'?state:'loading'", s -> {
            if (token!=generation || web==null) return;
            String next = s==null ? "loading" : s.replace("\"","");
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
