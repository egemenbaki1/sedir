package app.sedir.home;

import android.app.Activity;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.ArrayList;
import android.app.AlertDialog;
import android.content.Intent;

/**
 * Widgets: other apps' small windows (clock, weather, calendar) on the Widgets panel and the one a Studio theme places on the home screen. MainActivity routes the bind/configure results here and starts and stops the host with the screen.
 */
final class WidgetPanel {
    private final MainActivity home;

    WidgetPanel(MainActivity home) { this.home = home; }

    static final int WIDGET_HOST = 0x5ED1, REQ_WIDGET_BIND = 61, REQ_WIDGET_CONF = 62;
    android.appwidget.AppWidgetHost host;
    android.app.Dialog widgetDialog;
    int widgetPending;

    /** A Studio theme's "Widget" layer: the first widget of the Widgets panel where the theme puts it. Not focusable. */
    void addToHome() {
        ThemePack.Studio s = Ui.pack.studio;
        if (s == null || !s.widgetShow) return;
        List<Integer> ids = WidgetIds.parse(home.prefs.getString(WidgetIds.PREF, ""));
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(home);
        android.appwidget.AppWidgetProviderInfo info = null;
        int id = 0;
        for (int i : ids) { info = mgr.getAppWidgetInfo(i); if (info != null) { id = i; break; } }
        View v;
        if (info == null) {   // nothing on the Widgets panel yet: a quiet frame that says where to add one
            TextView hint = Ui.text(home, Ui.sans500, 18, 0x99FFFFFF);
            hint.setText(L.t("Widget: kontrol merkezi › Widget'lar'dan ekleyin", "Widget: add one in the control centre › Widgets"));
            hint.setGravity(Gravity.CENTER);
            hint.setBackground(Ui.rounded(18, 0x22000000, 0x33FFFFFF));
            v = hint;
        } else {
            android.appwidget.AppWidgetHost host = host();
            host.startListening();
            android.appwidget.AppWidgetHostView hv = host.createView(home.getApplicationContext(), id, info);
            hv.setAppWidget(id, info);
            float dens = home.getResources().getDisplayMetrics().density;
            int wd = Math.round(Ui.px(s.widgetW) / dens), hd = Math.round(Ui.px(s.widgetH) / dens);
            hv.updateAppWidgetSize(null, wd, hd, wd, hd);
            hv.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            hv.setFocusable(false);
            v = hv;
        }
        v.setTag("home_widget");
        home.main.addView(v, home.box(s.widgetW, s.widgetH, Gravity.TOP | Gravity.START, Math.round(s.widgetX), Math.round(s.widgetY), 0, 0));
        android.util.Log.i("SedirHome", "home widget: " + (info == null ? "none yet" : id));
    }

    android.appwidget.AppWidgetHost host() {
        if (host == null) host = new android.appwidget.AppWidgetHost(home.getApplicationContext(), WIDGET_HOST);
        return host;
    }

    /** Widgets from any installed app on a panel of their own: up to four, added and taken off with the remote. */
    void open() {
        if (widgetDialog != null) widgetDialog.dismiss();
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(home);
        android.appwidget.AppWidgetHost host = host();
        host.startListening();
        LinearLayout box = new LinearLayout(home);
        box.setOrientation(LinearLayout.VERTICAL);
        home.panelBg(box);
        box.setPadding(Ui.px(44), Ui.px(30), Ui.px(44), Ui.px(34));
        TextView t = Ui.text(home, Ui.head, 24, Ui.INK);
        t.setText(L.t("Widget'lar", "Widgets"));
        box.addView(t);
        TextView sub = Ui.text(home, Ui.sans500, 17, Ui.INK_DIM);
        sub.setText(L.t("Uzun basınca kaldırırsın; Tamam widget'ın uygulamasını açar", "Long-press to take one off; OK opens the widget's app"));
        box.addView(sub);
        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2);
        rl.topMargin = Ui.px(20);
        box.addView(row, rl);
        List<Integer> ids = WidgetIds.parse(home.prefs.getString(WidgetIds.PREF, ""));
        int shown = 0;
        for (int id : ids) {
            android.appwidget.AppWidgetProviderInfo info = mgr.getAppWidgetInfo(id);
            if (info == null) { home.prefs.edit().putString(WidgetIds.PREF, WidgetIds.remove(home.prefs.getString(WidgetIds.PREF, ""), id)).apply(); continue; }   // its app was removed
            int w = ids.size() > 2 ? 400 : 560, h = 300;
            android.appwidget.AppWidgetHostView hv = host.createView(home.getApplicationContext(), id, info);
            hv.setAppWidget(id, info);
            float dens = home.getResources().getDisplayMetrics().density;
            int wd = Math.round(Ui.px(w) / dens), hd = Math.round(Ui.px(h) / dens);
            hv.updateAppWidgetSize(null, wd, hd, wd, hd);
            hv.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            FrameLayout frame = new FrameLayout(home);
            frame.setFocusable(true);
            frame.setClickable(true);
            frame.setPadding(Ui.px(6), Ui.px(6), Ui.px(6), Ui.px(6));
            frame.setBackground(Ui.rounded(18, 0x00000000, 0x00000000));
            frame.setOnFocusChangeListener((v, has) -> v.setBackground(Ui.rounded(18, 0x00000000, has ? 0xFFFFFFFF : 0x00000000)));
            frame.addView(hv, new FrameLayout.LayoutParams(-1, -1));
            final String pkg = info.provider.getPackageName();
            final String name = String.valueOf(info.loadLabel(home.getPackageManager()));
            frame.setContentDescription(name);
            frame.setOnClickListener(v -> {
                if (pkg.equals(home.getPackageName())) { widgetDialog.dismiss(); return; }
                widgetDialog.dismiss();
                home.launchPkg(pkg, home.appLabel(pkg));
            });
            frame.setOnLongClickListener(v -> {
                Access.dialog(new AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(name)
                        .setItems(new String[]{L.t("Widget'ı kaldır", "Take the widget off")}, (d, which) -> {
                            host.deleteAppWidgetId(id);
                            home.prefs.edit().putString(WidgetIds.PREF, WidgetIds.remove(home.prefs.getString(WidgetIds.PREF, ""), id)).apply();
                            android.util.Log.i("SedirHome", "widget off: " + id);
                            open();
                        }).show());
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.px(w), Ui.px(h));
            if (row.getChildCount() > 0) lp.leftMargin = Ui.px(20);
            row.addView(frame, lp);
            shown++;
        }
        if (shown < WidgetIds.MAX) {
            TextView add = Ui.text(home, Ui.sans500, 20, Ui.INK);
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
        android.app.Dialog d = new android.app.Dialog(home, android.R.style.Theme_Translucent_NoTitleBar);
        FrameLayout wrap = new FrameLayout(home);
        wrap.addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        d.setContentView(wrap);
        d.setOnDismissListener(x -> {
            if (widgetDialog != d) return;
            widgetDialog = null;
            if (Ui.pack.studio != null && Ui.pack.studio.widgetShow) home.rebuildAll();   // the home screen's widget may have changed
        });
        widgetDialog = d;
        d.show();
        if (row.getChildCount() > 0) row.getChildAt(0).requestFocus();
        android.util.Log.i("SedirHome", "widgets: " + shown);
    }

    void pickWidget() {
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(home);
        final List<android.appwidget.AppWidgetProviderInfo> all = new ArrayList<>();
        for (android.appwidget.AppWidgetProviderInfo i : mgr.getInstalledProviders())
            if (Lock.shows(home, i.provider.getPackageName())) all.add(i);
        if (all.isEmpty()) { home.say(null, L.t("Bu TV'de widget sunan bir uygulama yok", "No app on this TV offers a widget")); return; }
        java.text.Collator col = java.text.Collator.getInstance(L.locale());
        all.sort((a, b) -> col.compare(home.appLabel(a.provider.getPackageName()) + a.loadLabel(home.getPackageManager()), home.appLabel(b.provider.getPackageName()) + b.loadLabel(home.getPackageManager())));
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) {
            String app = home.appLabel(all.get(i).provider.getPackageName()), w = String.valueOf(all.get(i).loadLabel(home.getPackageManager()));
            names[i] = w.equals(app) ? app : app + " · " + w;
        }
        Access.dialog(new AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Hangi widget?", "Which widget?"))
                .setItems(names, (d, which) -> addWidget(all.get(which)))
                .show());
    }

    void addWidget(android.appwidget.AppWidgetProviderInfo info) {
        int id = host().allocateAppWidgetId();
        widgetPending = id;
        android.appwidget.AppWidgetManager mgr = android.appwidget.AppWidgetManager.getInstance(home);
        if (mgr.bindAppWidgetIdIfAllowed(id, info.provider)) { configureWidget(id); return; }
        // Android asks the user once whether Sedir may show this app's widgets; Google TV has no such screen
        Intent i = new Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
        if (home.getPackageManager().resolveActivity(i, 0) != null) {
            try { home.startActivityForResult(i, REQ_WIDGET_BIND); return; } catch (Exception ignored) { }
        }
        host().deleteAppWidgetId(id);   // only the id Sedir just took
        widgetPending = 0;
        widgetGrant(info);
    }

    /** No permission screen on this TV: the one-time grant goes through the TV's own debugging connection. */
    void widgetGrant(android.appwidget.AppWidgetProviderInfo info) {
        final String cmd = "appwidget grantbind --package " + home.getPackageName();
        home.runBg(() -> {
            boolean adb = AdbLocal.probe();
            home.postUi(() -> {
                AlertDialog.Builder b = new AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(L.t("Widget izni", "Widget permission"));
                if (adb) {
                    b.setMessage(L.t("Bu TV widget iznini kendisi sormuyor. Sedir izni TV'nin ağ hata ayıklama bağlantısıyla bir kez kendine verebilir; TV ekranında bir onay sorusu çıkabilir.",
                                    "This TV doesn't ask for the widget permission itself. Sedir can give it to itself once over the TV's network debugging; the TV may ask you to allow it."))
                            .setPositiveButton(L.t("İzni ver", "Grant it"), (d, w) -> home.runBg(() -> {
                                String err = null;
                                try { AdbLocal.shell(home, cmd, 5555); } catch (Exception e) { err = e.getMessage(); }
                                final String fail = err;
                                android.util.Log.i("SedirHome", "widget grant: " + (fail == null ? "ok" : fail));
                                home.postUi(() -> {
                                    if (fail != null) { home.say(null, fail); return; }
                                    addWidget(info);
                                });
                            }))
                            .setNegativeButton(L.t("Vazgeç", "Cancel"), null);
                } else {
                    b.setMessage(L.t("Bu TV widget iznini kendisi sormuyor. Bir kez, aynı ağdaki bir bilgisayardan şu komutu çalıştırın (TV'de Geliştirici seçenekleri › Ağ hata ayıklaması açık olmalı):\n\nadb shell ",
                                    "This TV doesn't ask for the widget permission itself. Run this once from a computer on the same network (Developer options › Network debugging on the TV):\n\nadb shell ") + cmd)
                            .setPositiveButton(L.t("Tamam", "OK"), null);
                }
                Access.dialog(b.show());
            });
        });
    }

    void configureWidget(int id) {
        android.appwidget.AppWidgetProviderInfo info = android.appwidget.AppWidgetManager.getInstance(home).getAppWidgetInfo(id);
        if (info != null && info.configure != null) {
            try { host().startAppWidgetConfigureActivityForResult(home, id, 0, REQ_WIDGET_CONF, null); return; }
            catch (Exception e) { android.util.Log.i("SedirHome", "widget configure: " + e); }
        }
        widgetDone(id);
    }

    void widgetDone(int id) {
        home.prefs.edit().putString(WidgetIds.PREF, WidgetIds.add(home.prefs.getString(WidgetIds.PREF, ""), id)).apply();
        widgetPending = 0;
        android.util.Log.i("SedirHome", "widget on: " + id);
        home.ui.post(this::open);
    }

    void result(int request, int result) {
        int id = widgetPending;
        if (id == 0) return;
        if (result != Activity.RESULT_OK) { host().deleteAppWidgetId(id); widgetPending = 0; android.util.Log.i("SedirHome", "widget cancelled"); return; }   // only the id Sedir just took
        if (request == REQ_WIDGET_BIND) configureWidget(id); else widgetDone(id);
    }
}
