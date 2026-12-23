package app.sedir.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.SearchManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import app.sedir.home.VideoLibrary.Group;
import app.sedir.home.VideoLibrary.Video;
import static app.sedir.home.L.t;
import static app.sedir.home.Ui.px;

public final class MediaActivity extends Activity {
    private static final int WHITE=0xfffafafa, MUTED=0xffb4b9c5, LIME=0xffd9fa97, DARK=0xff101215;
    private static final String YOUTUBE="com.google.android.youtube.tv";
    private final Group picks = new Group(t("Seçkiler","Picks"));
    private VideoLibrary library;
    private SharedPreferences prefs;
    private Group page, queue;
    private Video current;
    private MiniPlayer player;
    private LinearLayout rows;
    private ScrollView scroll;
    private TextView title, note, placeholder, play, section, more;
    private boolean active;
    /** YouTube sign-in is offered (this build has Sedir's Google client) and the user is signed in. */
    private boolean yt, signed;
    private LinearLayout tabs;
    private TextView saveButton;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Ui.sans500==null) Ui.init(this,getResources().getDisplayMetrics().widthPixels);
        prefs = getSharedPreferences("home",MODE_PRIVATE);
        Intent in = getIntent();   // adb (debug builds only): a stand-in Google server on the computer for tests
        if (in!=null && in.hasExtra("ytmock") && (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0) {
            String base = in.getStringExtra("ytmock");
            YouTubeAccount.oauth = base;
            YouTubeLists.api = base+"/youtube/v3";
            YouTubeAccount.test = true;
        }
        only = in!=null && in.getBooleanExtra("signin",false);   // from the setup wizard: just the sign-in card, then back
        yt = YouTubeAccount.available();
        signed = yt && YouTubeAccount.signedIn(this);
        library = new VideoLibrary(prefs.getString("video_lists_v1","[]"));
        for (MusicLists.Item old : MusicLists.all(this)) {
            Video v = VideoLibrary.parse(old.url,old.title);
            if (v!=null) picks.add(v);
        }
        for (Video v : HomeVideo.picks().items) picks.add(v);
        queue = picks;
        current = picks.items.get(0);
        LinearLayout root = column();
        root.setBackgroundColor(DARK);
        root.setPadding(px(80),px(44),px(80),px(42));
        LinearLayout header = bar(root,88);
        TextView brand = label("Sedir   /   YouTube",40,WHITE);
        fill(header,brand);
        button(header,t("YouTube’da ara","Search YouTube"),()->input(t("YouTube’da ara","Search YouTube"),"",100,q->external(q,false)));
        if (yt) {
            String who = YouTubeAccount.name(this);
            button(header,signed?t("Hesap: ","Account: ")+(who.isEmpty()?"YouTube":who):t("YouTube hesabınla giriş yap","Sign in with YouTube"),
                ()->{ if (signed) account(); else signIn(); });
        } else button(header,t("Hesap ve giriş","Account & sign-in"),()->new AlertDialog.Builder(this)
            .setTitle(t("YouTube hesabı","YouTube account"))
            .setMessage(t("YouTube uygulamasında profil simgesinden oturum açabilirsin. Sedir bu hesaba erişmez. Buradaki listeler yalnızca bu TV’de saklanır.",
              "Sign in from the profile icon in the YouTube app. Sedir has no access to the account. These playlists stay on this TV."))
            .setPositiveButton(t("YouTube’u aç","Open YouTube"),(d,i)->external(null,true))
            .setNegativeButton(t("Kapat","Close"),null).show());
        LinearLayout body = bar(root,888);
        LinearLayout left = column();
        body.addView(left,new LinearLayout.LayoutParams(px(636),-1));
        left.setPadding(0,px(24),px(48),0);
        tabs = bar(left,78);
        button(tabs,picks.name,()->browse(picks));
        button(tabs,t("Listelerim","My lists"),()->browse(null));
        button(tabs,t("+ Yeni","+ New"),()->create(null));
        section = label("",26,LIME);
        left.addView(section,-1,px(78));
        scroll = new ScrollView(this);
        scroll.setFocusable(false);
        rows = column();
        scroll.addView(rows);
        left.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        more = button(left,t("+  Video veya liste kodu","+  Video or playlist ID"),this::enterLink);
        LinearLayout right = column();
        fill(body,right);
        right.setPadding(0,px(24),0,0);
        FrameLayout surface = new FrameLayout(this);
        surface.setBackgroundColor(0xff1b2027);
        right.addView(surface,-1,px(632));
        placeholder = label(t("▶   İzlemek için bir video seç","▶   Select a video to watch"),34,WHITE);
        placeholder.setGravity(Gravity.CENTER);
        surface.addView(placeholder,-1,-1);
        player = new MiniPlayer(this,surface,this::state);
        title = label(current.title,34,WHITE);
        right.addView(title,-1,px(74));
        LinearLayout controls = bar(right,82);
        play = button(controls,t("Oynat","Play"),this::toggle);
        button(controls,t("Sonraki","Next"),()->advance(true));
        saveButton = button(controls,t("+ Listeye ekle","+ Save to list"),()->saveTo(current));
        button(controls,t("YouTube’da aç","Open in YouTube"),()->external(null,false));
        note = label(t("Listeler bu TV’ye kaydedilir.","Playlists are saved on this TV."),25,MUTED);
        right.addView(note,-1,px(70));
        setContentView(root);
        if (only) { if (yt && !signed) signIn(); else finish(); }
        if (signed) {   // the user's own YouTube: Sedir's picks and local lists step aside
            tabs.setVisibility(View.GONE);
            more.setVisibility(View.GONE);
            saveButton.setVisibility(View.GONE);
            title.setText("");   // nothing of Sedir's picks here: the first list sets the video
            ownLists();
        } else browse(picks);
    }

    // ------------------------------------------------------------------ the user's own YouTube

    private boolean only;

    private void signIn() {
        TextView status = label(t("Kod alınıyor…","Getting a code…"),26,MUTED);
        LinearLayout box = column();
        box.setPadding(px(48),px(16),px(48),px(8));
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView qr = new ImageView(this);
        box.addView(qr,px(260),px(260));
        TextView how = label(t("Telefonla QR'ı okut ya da google.com/device adresine git, bu kodu gir:","Scan the QR with a phone or go to google.com/device and enter this code:"),24,WHITE);
        how.setSingleLine(false);
        how.setGravity(Gravity.CENTER);
        box.addView(how,-1,-2);
        TextView code = label("",64,LIME);
        code.setGravity(Gravity.CENTER);
        code.setLetterSpacing(0.08f);
        box.addView(code,-1,px(110));
        status.setGravity(Gravity.CENTER);
        box.addView(status,-1,px(60));
        AlertDialog d = new AlertDialog.Builder(this,android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(t("YouTube hesabınla giriş yap","Sign in with YouTube")).setView(box)
            .setNegativeButton(t("Şimdi değil","Not now"),null).create();
        final boolean[] open = {true};
        d.setOnDismissListener(x->{ open[0]=false; if (only) finish(); });
        d.show();
        new Thread(()->{
            while (open[0]) {
                YouTubeAccount.Code c;
                try { c = YouTubeAccount.start(); }
                catch (Exception e) { runOnUiThread(()->status.setText(t("Google'a ulaşılamadı. Bağlantını kontrol et.","Couldn't reach Google. Check the connection."))); return; }
                runOnUiThread(()->{
                    code.setText(c.user);
                    code.setContentDescription(c.user);
                    qr.setImageBitmap(qr(c.url,px(260)));
                    status.setText(t("Telefonda onay bekleniyor…","Waiting for approval on the phone…"));
                });
                long until = System.currentTimeMillis()+c.expires*1000L;
                int wait = c.interval;
                while (open[0] && System.currentTimeMillis()<until) {
                    try { Thread.sleep(wait*1000L); } catch (InterruptedException e) { return; }
                    if (!open[0]) return;
                    YouTubeAccount.Poll p;
                    try { p = YouTubeAccount.poll(this,c); } catch (Exception e) { continue; }   // a dropped request: ask again
                    if (p==YouTubeAccount.Poll.SLOWER) wait+=5;
                    else if (p==YouTubeAccount.Poll.DONE) {
                        try { YouTubeAccount.setName(this,YouTubeLists.channelName(this)); } catch (Exception ignored) { }
                        runOnUiThread(()->{ if (open[0]) { d.dismiss(); if (!only) recreate(); } });
                        return;
                    } else if (p==YouTubeAccount.Poll.DENIED) {
                        runOnUiThread(()->status.setText(t("İzin verilmedi. Yeniden denemek için kapatıp tekrar aç.","Access was not given. Close and open again to retry.")));
                        return;
                    } else if (p==YouTubeAccount.Poll.EXPIRED || p==YouTubeAccount.Poll.FAILED) break;   // a fresh code
                }
            }
        },"yt-signin").start();
    }

    private static android.graphics.Bitmap qr(String url,int side) {
        try {
            com.google.zxing.common.BitMatrix m = new com.google.zxing.qrcode.QRCodeWriter().encode(url,com.google.zxing.BarcodeFormat.QR_CODE,side,side);
            int[] px = new int[side*side];
            for (int y=0;y<side;y++) for (int x=0;x<side;x++) px[y*side+x] = m.get(x,y)?0xff000000:0xffffffff;
            return android.graphics.Bitmap.createBitmap(px,side,side,android.graphics.Bitmap.Config.ARGB_8888);
        } catch (Exception e) { return null; }
    }

    private void account() {
        String who = YouTubeAccount.name(this);
        new AlertDialog.Builder(this).setTitle(t("YouTube hesabı","YouTube account"))
            .setMessage((who.isEmpty()?"":who+"\n\n")+t("Sedir yalnızca listelerini okuyabilir; hiçbir şeyi değiştiremez.","Sedir can only read your playlists; it can't change anything."))
            .setPositiveButton(t("Çıkış yap","Sign out"),(d,i)->new Thread(()->{
                YouTubeAccount.signOut(this);
                YouTubeLists.forget();
                runOnUiThread(this::recreate);
            }).start())
            .setNegativeButton(t("Kapat","Close"),null).show()
                    .getButton(android.content.DialogInterface.BUTTON_NEGATIVE).requestFocus();   // a stray OK keeps the account
    }

    private void waitRow(String text) {
        rows.removeAllViews();
        TextView w = label(text,27,MUTED);
        w.setFocusable(true);
        rows.addView(w,-1,px(78));
        w.requestFocus();
    }

    private void ownLists() {
        page = null;
        section.setText(t("YouTube hesabın","Your YouTube"));
        waitRow(t("Listeler yükleniyor…","Loading your playlists…"));
        new Thread(()->{
            List<YouTubeLists.Entry> l;
            try { l = YouTubeLists.playlists(this,t("Beğendiklerim","Liked videos")); }
            catch (Exception e) { runOnUiThread(()->failed(this::ownLists)); return; }
            runOnUiThread(()->{
                rows.removeAllViews();
                for (YouTubeLists.Entry e : l)
                    artButton(rows,e.title+(e.count>=0?"   ·   "+e.count:""),e.art,()->ownVideos(e));
                if (l.size()==1) note.setText(t("Hesabında henüz liste yok; Beğendiklerim burada.","No playlists on the account yet; your liked videos are here."));
                else note.setText(t("YouTube ve YouTube Music listelerin. OK ile aç.","Your YouTube and YouTube Music playlists. OK opens one."));
                scroll.scrollTo(0,0);
                rows.getChildAt(0).requestFocus();
            });
        },"yt-lists").start();
    }

    private void ownVideos(YouTubeLists.Entry list) {
        section.setText(list.title);
        waitRow(t("Videolar yükleniyor…","Loading videos…"));
        new Thread(()->{
            List<YouTubeLists.Entry> l;
            try { l = YouTubeLists.videos(this,list.id); }
            catch (Exception e) { runOnUiThread(()->failed(()->ownVideos(list))); return; }
            Group g = new Group(list.title);
            java.util.Map<String,String> art = new java.util.HashMap<>();
            for (YouTubeLists.Entry e : l) { try { if (g.add(new Video(e.id,e.title,false))) art.put(e.id,e.art); } catch (IllegalArgumentException ignored) { } }
            runOnUiThread(()->{
                if (!g.items.isEmpty() && placeholder.getVisibility()==View.VISIBLE) { queue=g; current=g.items.get(0); title.setText(current.title); }   // nothing loaded yet
                rows.removeAllViews();
                button(rows,t("‹  Listelerim","‹  My playlists"),this::ownLists);
                int i = 0;
                for (Video v : g.items) artButton(rows,(++i<10?"0":"")+i+"    "+v.title,art.get(v.id),()->start(g,v));
                if (!g.items.isEmpty()) {
                    boolean home = HomeVideo.isChosen(this,g);
                    button(rows,home?t("✓  Ana ekranda oynuyor · kaldır","✓  On the home screen · remove"):t("▶  Ana ekranda oynat","▶  Play on the home screen"),()->{
                        HomeVideo.choose(this,home?null:g);
                        message(home?t("Ana ekrandan kaldırıldı","Removed from the home screen"):t("Ana ekranda sessiz oynayacak · Oynat ile sesi aç","Plays silently on the home screen · Play turns the sound on"));
                        ownVideos(list);
                    });
                }
                note.setText(g.items.isEmpty()?t("Bu liste boş.","This playlist is empty."):t("OK ile oynat.","Press OK to play."));
                scroll.scrollTo(0,0);
                rows.getChildAt(g.items.isEmpty()?0:1).requestFocus();
            });
        },"yt-videos").start();
    }

    private void failed(Runnable retry) {
        rows.removeAllViews();
        note.setText(t("YouTube'a ulaşılamadı.","Couldn't reach YouTube."));
        button(rows,t("Tekrar dene","Try again"),retry).requestFocus();
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout bar(LinearLayout parent,int height) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row,-1,px(height));
        return row;
    }
    private void fill(LinearLayout parent,View child) {
        parent.addView(child,new LinearLayout.LayoutParams(0,-1,1));
    }
    private TextView label(String text,int size,int color) {
        TextView v = Ui.text(this,Typeface.create("sans-serif-medium",Typeface.NORMAL),size,color);
        v.setText(text);
        v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private TextView button(LinearLayout parent,String name,Runnable action) {
        TextView v = label(name,27,WHITE);
        v.setFocusable(true);
        v.setPadding(px(21),0,px(21),0);
        v.setBackground(Ui.rounded(13,0xff262a30,0));
        v.setOnFocusChangeListener((view,f)->{
            v.setBackground(Ui.rounded(13,f?LIME:0xff262a30,0));
            v.setTextColor(f?DARK:WHITE);
        });
        v.setOnClickListener(view->action.run());
        boolean vertical = parent.getOrientation()==LinearLayout.VERTICAL;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(vertical?-1:-2,px(68));
        lp.setMargins(0,px(5),vertical?0:px(12),px(5));
        parent.addView(v,lp);
        return v;
    }
    /** A row with the list's or video's cover on the left; the rest as {@link #button}. */
    private View artButton(LinearLayout parent,String name,String artUrl,Runnable action) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setPadding(px(8),0,px(21),0);
        r.setBackground(Ui.rounded(13,0xff262a30,0));
        ImageView pic = new ImageView(this);
        pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pic.setBackground(Ui.rounded(8,0xff1a1d22,0));
        pic.setClipToOutline(true);
        if (artUrl==null || artUrl.isEmpty()) { pic.setScaleType(ImageView.ScaleType.CENTER); pic.setImageResource(R.drawable.t_music); pic.setColorFilter(0x99ffffff); }
        else { pic.setTag(artUrl); HomeTube.picture(artUrl,b->{ if (artUrl.equals(pic.getTag())) pic.setImageBitmap(b); }); }
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(px(94),px(53));
        il.rightMargin = px(16);
        r.addView(pic,il);
        TextView v = label(name,27,WHITE);
        r.addView(v,new LinearLayout.LayoutParams(0,-1,1));
        r.setOnFocusChangeListener((view,f)->{
            r.setBackground(Ui.rounded(13,f?LIME:0xff262a30,0));
            v.setTextColor(f?DARK:WHITE);
        });
        r.setOnClickListener(view->action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,px(68));
        lp.setMargins(0,px(5),0,px(5));
        parent.addView(r,lp);
        return r;
    }
    private void browse(Group g) {
        page = g;
        rows.removeAllViews();
        section.setText(g==null?t("Bu TV’de","On this TV"):g.name+"   /   "+g.items.size());
        if (g==null) {
            for (Group group : library.groups)
                button(rows,group.name+"   ·   "+group.items.size(),()->browse(group));
            button(rows,t("+  Liste oluştur","+  Create playlist"),()->create(null));
        } else {
            int i = 0;
            for (Video v : g.items) {
                TextView row = button(rows,(++i<10?"0":"")+i+"    "+v.title,()->start(g,v));
                row.setOnLongClickListener(view->{
                    if (g==picks) saveTo(v);
                    else confirm(t("Listeden çıkar","Remove from playlist"),v.title,()->{
                        g.items.remove(v); persist(); browse(g);
                    });
                    return true;
                });
            }
            boolean home = HomeVideo.isChosen(this,g);
            button(rows,home?t("✓  Ana ekranda oynuyor · kaldır","✓  On the home screen · remove"):t("▶  Ana ekranda oynat","▶  Play on the home screen"),()->{
                HomeVideo.choose(this,home?null:g);
                message(home?t("Ana ekrandan kaldırıldı","Removed from the home screen"):t("Ana ekranda sessiz oynayacak · Oynat ile sesi aç","Plays silently on the home screen · Play turns the sound on"));
                browse(g);
            });
            if (g!=picks) {
                button(rows,t("+  Seçkilere git","+  Browse picks"),()->browse(picks));
                button(rows,t("Listeyi sil","Delete playlist"),()->confirm(t("Listeyi sil","Delete playlist"),g.name,()->{
                    library.groups.remove(g);
                    if (queue==g) queue=null;
                    persist(); browse(null);
                }));
            }
        }
        scroll.scrollTo(0,0);
        rows.getChildAt(0).requestFocus();
        note.setText(g==picks?t("OK ile oynat. Listeye eklemek için OK tuşunu basılı tut.","Press OK to play. Hold OK to save to a playlist."):
            g==null?t("Listeler yalnızca bu TV’de saklanır.","Playlists are stored on this TV only."):
            t("Videoyu çıkarmak için OK tuşunu basılı tut.","Hold OK to remove a video."));
    }
    private void persist() {
        prefs.edit().putString("video_lists_v1",library.encode()).apply();
        // Keep the home screen's copy in step with an edited list; a deleted list leaves the home screen too.
        VideoLibrary.Group home = HomeVideo.chosen(this);
        if (home==null || home.name.equals(picks.name)) return;
        Group now = null;
        for (Group g : library.groups) if (g.name.equals(home.name)) now = g;
        HomeVideo.choose(this,now);
    }
    private void confirm(String heading,String name,Runnable action) {
        new AlertDialog.Builder(this).setTitle(heading).setMessage(name)
            .setPositiveButton(t("Onayla","Confirm"),(d,i)->action.run())
            .setNegativeButton(t("İptal","Cancel"),null).show();
    }
    private void input(String heading,String preset,int max,Consumer<String> action) {
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setText(preset);
        e.selectAll();
        AlertDialog d = new AlertDialog.Builder(this).setTitle(heading).setView(e)
            .setPositiveButton(t("Tamam","OK"),(dialog,i)->{
                String text = e.getText().toString().trim();
                if (!text.isEmpty()) action.accept(text);
            }).setNegativeButton(t("İptal","Cancel"),null).create();
        e.setOnEditorActionListener((v,id,event)->{
            if (id==0) return false;
            d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        d.show();
        if (!preset.isEmpty()) d.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
        else e.requestFocus();
    }
    private void create(Video v) {
        int n = library.groups.size()+1;
        String base = t("Listem ","My playlist ");
        for (Group g : library.groups) if (g.name.equalsIgnoreCase(base+n)) n++;
        input(t("Yeni liste","New playlist"),base+n,60,name->{
            Group g = library.create(name);
            if (g==null) { message(t("Başka bir ad seç.","Choose another name.")); return; }
            if (v!=null) g.add(v);
            persist(); browse(g);
        });
    }
    private void saveTo(Video v) {
        if (library.groups.isEmpty()) { create(v); return; }
        List<String> names = new ArrayList<>();
        for (Group g : library.groups) names.add(g.name);
        names.add(t("+ Yeni liste","+ New playlist"));
        new AlertDialog.Builder(this).setTitle(t("Listeye ekle","Save to playlist"))
            .setItems(names.toArray(new String[0]),(d,i)->{
                if (i==library.groups.size()) { create(v); return; }
                Group g = library.groups.get(i);
                if (!g.add(v)) { message(t("Zaten listede.","Already saved.")); return; }
                persist();
                if (page==null || page==g) browse(page);
                message(t("Eklendi · ","Saved · ")+g.name);
            }).show();
    }
    private void enterLink() {
        input(t("YouTube bağlantısı veya kodu","YouTube URL or ID"),"",512,s->{
            Video v = VideoLibrary.parse(s,"");
            if (v==null) { message(t("Geçersiz YouTube bağlantısı","Invalid YouTube link")); return; }
            input(t("Görünen ad","Display name"),v.id,100,name->saveTo(new Video(v.id,name,v.playlist)));
        });
    }

    private void message(String s) { Toast.makeText(this,s,Toast.LENGTH_SHORT).show(); }
    private void start(Group g,Video v) {
        queue=g;
        current=v;
        title.setText(v.title);
        placeholder.setVisibility(View.GONE);
        note.setText(t("YouTube yükleniyor…","Loading YouTube…"));
        player.load(v);
    }
    private void toggle() {
        if (!player.toggle()) start(queue,current);
    }
    private void advance(boolean wrap) {
        if (queue==null || queue.items.isEmpty()) return;
        int i = queue.items.indexOf(current)+1;
        if (i<queue.items.size() || wrap) start(queue,queue.items.get(i%queue.items.size()));
    }
    private void state(String s) {
        boolean playing = "1".equals(s);
        play.setText(playing?t("Duraklat","Pause"):t("Oynat","Play"));
        if (playing) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            note.setText(t("Oynatılıyor  ·  YouTube","Playing  ·  YouTube"));
        } else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if ("2".equals(s)) note.setText(t("Duraklatıldı","Paused"));
        if ("0".equals(s)) { note.setText(t("Bitti","Finished")); if (active) advance(false); }
        if ("blocked".equals(s)) note.setText(t("Oynat’a bas.","Press Play."));
        if (s.startsWith("error") || "timeout".equals(s)) {
            note.setText(t("Video açılamadı. Tekrar dene veya YouTube’da aç.","Playback unavailable. Retry or open in YouTube."));
            placeholder.setText(t("Video yüklenemedi","Video unavailable"));
            placeholder.setVisibility(View.VISIBLE);
        }
    }
    private void external(String q,boolean account) {
        Intent i;
        if (account) i = getPackageManager().getLeanbackLaunchIntentForPackage(YOUTUBE);
        else if (q!=null) i = new Intent(Intent.ACTION_SEARCH).setPackage(YOUTUBE).putExtra(SearchManager.QUERY,q);
        else i = new Intent(Intent.ACTION_VIEW,Uri.parse(current.url())).setPackage(YOUTUBE);
        if (i!=null) try { startActivity(i); return; } catch (RuntimeException ignored) { }
        if (q!=null) try {
            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com/results?search_query="+Uri.encode(q))).setPackage(YOUTUBE));
            return;
        } catch (RuntimeException ignored) { }
        message(t("YouTube TV uygulaması açılamadı.","Could not open the YouTube TV app."));
    }
    @Override protected void onResume() { super.onResume(); active=true; }
    @Override protected void onPause() {
        active=false;
        if (player!=null) {
            player.release();
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            placeholder.setVisibility(View.VISIBLE);
            placeholder.setText(t("▶   Oynat","▶   Play"));
            play.setText(t("Oynat","Play"));
            note.setText(t("Yeniden başlatmak için Oynat’a bas.","Press Play to restart."));
        }
        super.onPause();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k=e.getKeyCode();
        if (k!=KeyEvent.KEYCODE_MEDIA_NEXT && k!=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            return super.dispatchKeyEvent(e);
        if (e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0) {
            if (k==KeyEvent.KEYCODE_MEDIA_NEXT) advance(true); else toggle();
        }
        return true;
    }
}
