package app.sedir.home;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.List;

/**
 * Bildirim erişimi anahtarı. Android, çalan müziğin oturumlarını (MediaSession) bu izni olan uygulamalara gösterir
 * (müzik kartı). Yalnızca kullanıcı "Ana ekranda bildirimler"i açarsa Sedir diğer uygulamaların bildirimlerinin
 * başlığını ve metnini, TV'de listelemek için okur; hiçbir şey saklanmaz, TV'den dışarı gönderilmez.
 */
public class MediaListener extends NotificationListenerService {
    private static volatile MediaListener live;

    @Override public void onListenerConnected() { live = this; }

    @Override public void onListenerDisconnected() { live = null; }

    /** What was last said, so an update of the same notification (a progress tick, a re-post) is not said again. */
    private static final java.util.LinkedHashSet<String> said = new java.util.LinkedHashSet<>();

    /**
     * A new message while the home screen is in front and the spoken guide is on: its app and title are said
     * ("Yeni bildirim, WhatsApp: Ayşe"), not its text, which stays on the screen in Notifications (a room may hear it).
     * Only when the user let the home show notifications (the promise above), and not for apps a guest can't see.
     */
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            Notification n = sbn.getNotification();
            if (n == null || !MainActivity.shown) return;
            Context c = getApplicationContext();
            if (!Access.on(c, Access.SPEAK) || !Access.prefs(c).getBoolean(Settings.NOTIF_HOME, false)) return;
            CharSequence t = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
            boolean status = sbn.isOngoing() || !sbn.isClearable() || (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0;
            if (!NotifRule.keep(status, summary, sbn.getPackageName(), c.getPackageName(), t == null ? null : t.toString(), n.category)) return;
            if (!Lock.shows(c, sbn.getPackageName())) return;
            CharSequence x = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            String key = sbn.getKey() + "|" + t + "|" + x;
            synchronized (said) {
                if (!said.add(key)) return;
                if (said.size() > 40) { java.util.Iterator<String> it = said.iterator(); it.next(); it.remove(); }
            }
            String app = sbn.getPackageName();
            try { app = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(app, 0))); } catch (Exception ignored) { }
            final String line = NotifRule.spoken(app, t.toString(), L.t("tr", "en").equals("tr"));
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Access.announce(c, line));
        } catch (Exception e) {
            android.util.Log.w("SedirHome", "notification speech: " + e);
        }
    }

    /** The system has notification access bound to Sedir right now. */
    static boolean connected() { return live != null; }

    static final class Notif {
        final String pkg, title, text;
        final long when;
        final PendingIntent open;

        Notif(String pkg, String title, String text, long when, PendingIntent open) {
            this.pkg = pkg; this.title = title; this.text = text; this.when = when; this.open = open;
        }
    }

    /** Current notifications worth showing, newest first; empty without access. */
    static List<Notif> active(Context c) {
        List<Notif> out = new ArrayList<>();
        MediaListener l = live;
        if (l == null) return out;
        StatusBarNotification[] all;
        try { all = l.getActiveNotifications(); } catch (Exception e) { return out; }
        if (all == null) return out;
        for (StatusBarNotification sbn : all) {
            Notification n = sbn.getNotification();
            if (n == null) continue;
            CharSequence t = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence x = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
            // a running service or a notice the user can't clear is a status, not a message
            boolean status = sbn.isOngoing() || !sbn.isClearable() || (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0;
            if (!NotifRule.keep(status, summary, sbn.getPackageName(), c.getPackageName(), t == null ? null : t.toString(), n.category)) continue;
            out.add(new Notif(sbn.getPackageName(), t.toString(), x == null ? "" : x.toString(), sbn.getPostTime(), n.contentIntent));
        }
        out.sort((a, b) -> Long.compare(b.when, a.when));
        return out;
    }
}
