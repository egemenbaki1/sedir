package app.sedir.home;

import android.service.notification.NotificationListenerService;

/**
 * Yalnızca izin anahtarı: Android, çalan müziğin oturumlarını (MediaSession) bildirim dinleyicisi izni olan
 * uygulamalara gösterir. Bildirimlerin içeriği okunmaz, saklanmaz; müzik bilgisi TV'den dışarı çıkmaz.
 */
public class MediaListener extends NotificationListenerService { }
