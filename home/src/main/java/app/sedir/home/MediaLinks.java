package app.sedir.home;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.content.pm.PackageManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Media servers and their apps on the Continue panel: opening Jellyfin, Plex, Emby or Kodi, Kodi's play-from-where-you-stopped, and connecting once (Jellyfin Quick Connect, the plex.tv/link code, Emby's sign-in).
 */
final class MediaLinks {
    private final MainActivity home;

    MediaLinks(MainActivity home) { this.home = home; }

    void openApp(String pkg, String name) {
        if (!Lock.allowed(home, pkg)) { Lock.ask(home, name + L.t(" kilitli.", " is locked."), () -> openApp(pkg, name), null); return; }
        PackageManager pm = home.getPackageManager();
        if (pm.getLeanbackLaunchIntentForPackage(pkg) == null && pm.getLaunchIntentForPackage(pkg) == null) {
            home.say(null, L.t("Oynatmak için Play Store'dan " + name + " uygulamasını kurun", "Install the " + name + " app from the Play Store to play it"));
            return;
        }
        home.closeZaplaPanel();
        home.launchPkg(pkg, name);
    }

    /** Kodi: plays the item from where it stopped; a Kodi on this TV comes to the front first, then gets the order. */
    void kodiPlay(Jellyfin.Item j) {
        if (!Lock.allowed(home, Kodi.APP)) { Lock.ask(home, L.t("Kodi kilitli.", "Kodi is locked."), () -> kodiPlay(j), null); return; }
        final boolean here = Kodi.local(Kodi.server(home));
        if (here) {
            if (home.getPackageManager().getLeanbackLaunchIntentForPackage(Kodi.APP) == null && home.getPackageManager().getLaunchIntentForPackage(Kodi.APP) == null) {
                home.say(null, L.t("Kodi bu TV'de kurulu değil", "Kodi isn't installed on this TV"));
                return;
            }
            home.closeZaplaPanel();
            home.launchPkg(Kodi.APP, "Kodi");
        }
        home.runBg(() -> {
            for (int i = 0; i < 6; i++) {   // Kodi just brought forward may need a moment before it answers
                try { Kodi.play(home, j.id); android.util.Log.i("SedirHome", "kodi play " + j.id); return; }
                catch (Exception e) { android.os.SystemClock.sleep(1500); }
            }
            home.postUi(() -> home.say(null, L.t("Kodi oynatmayı başlatamadı", "Kodi couldn't start playing")));
        });
        if (!here) home.say(null, L.t("Kodi'de oynatılıyor: ", "Playing on Kodi: ") + j.title);
    }

    /** Emby: user name and password once; the password goes to the server only and is not kept. */
    void emby() {
        LinearLayout box = new LinearLayout(home);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.px(48), Ui.px(12), Ui.px(48), 0);
        final android.widget.EditText user = new android.widget.EditText(home);
        user.setSingleLine(true);
        user.setHint(L.t("Kullanıcı adı", "User name"));
        box.addView(user);
        final android.widget.EditText pass = new android.widget.EditText(home);
        pass.setSingleLine(true);
        pass.setHint(L.t("Şifre (boş olabilir)", "Password (may be empty)"));
        pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setTypeface(user.getTypeface());   // the password type would switch the hint to a monospace face
        user.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        pass.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        box.addView(pass);
        final AlertDialog[] dlg = new AlertDialog[1];
        pass.setOnEditorActionListener((v, action, e) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE || dlg[0] == null) return false;
            dlg[0].getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        dlg[0] = Access.dialog(new AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("Emby'ye bağlan", "Connect to Emby"))
                .setMessage(L.t("Şifre yalnızca Emby sunucunuza gider, Sedir saklamaz.", "The password goes only to your Emby server; Sedir doesn't keep it."))
                .setView(ScanKeys.wrap(home, box, new android.widget.EditText[]{user, pass},
                        new String[]{L.t("Kullanıcı adı", "User name"), L.t("Şifre", "Password")}))
                .setPositiveButton(L.t("Bağlan", "Connect"), (d, w) -> {
                    final String u = user.getText().toString().trim(), p = pass.getText().toString();
                    if (u.isEmpty()) return;
                    home.runBg(() -> {
                        String err = null;
                        try { Emby.signIn(home, u, p); }
                        catch (SecurityException e) { err = L.t("Kullanıcı adı ya da şifre yanlış", "Wrong user name or password"); }
                        catch (Exception e) { err = L.t("Emby sunucusuna ulaşılamadı", "Couldn't reach the Emby server"); }
                        final String fail = err;
                        android.util.Log.i("SedirHome", "emby sign-in: " + (fail == null ? "ok" : "failed"));
                        home.postUi(() -> {
                            if (fail != null) { home.say(null, fail); return; }
                            home.say(null, L.t("Emby bağlandı", "Emby connected"));
                            home.closeZaplaPanel();
                            home.openZaplaPanel();
                        });
                    });
                })
                .setNegativeButton(L.t("Vazgeç", "Cancel"), null)
                .show());
        user.requestFocus();
    }

    /** plex.tv/link: the TV shows a short code, the user enters it where they are signed in to Plex. */
    void plex() {
        home.say(null, L.t("Plex'e bağlanılıyor…", "Connecting to Plex…"));
        home.runBg(() -> {
            Plex.Pin pin;
            try { pin = Plex.start(home); }
            catch (Exception e) {
                android.util.Log.i("SedirHome", "plex pin: " + e);
                home.postUi(() -> home.say(null, L.t("plex.tv'ye ulaşılamadı", "Couldn't reach plex.tv")));
                return;
            }
            final boolean[] open = {true};
            home.postUi(() -> {
                AlertDialog d = codeDialog(L.t("Plex'e bağlan", "Connect to Plex"),
                        L.t("Telefonda ya da bilgisayarda plex.tv/link adresini açın ve bu kodu girin", "Open plex.tv/link on a phone or computer and enter this code"),
                        pin.code, L.t("Onayı bekliyor… Kod yaklaşık 15 dakika geçerli.", "Waiting… The code lasts about 15 minutes."));
                d.setOnDismissListener(x -> open[0] = false);
                d.show(); Access.dialog(d);
                home.runBg(() -> {
                    String why = null;
                    for (int i = 0; i < 300 && open[0]; i++) {
                        try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
                        try {
                            if (Plex.finish(home, pin)) {
                                android.util.Log.i("SedirHome", "plex connected");
                                home.postUi(() -> { d.dismiss(); home.say(null, L.t("Plex bağlandı", "Plex connected")); home.closeZaplaPanel(); home.openZaplaPanel(); });
                                return;
                            }
                        } catch (IllegalStateException e) { why = L.t("Bu Plex hesabında bir sunucu bulunamadı", "No server found on this Plex account"); break; }
                        catch (Exception ignored) { }
                    }
                    final String w = why;
                    home.postUi(() -> { if (open[0]) { d.dismiss(); home.say(null, w != null ? w : L.t("Kodun süresi doldu", "The code ran out")); } });
                });
            });
        });
    }

    /** A sign-in code on the TV: one line of how, the code large, one line of what happens now. */
    AlertDialog codeDialog(String title, String how, String code, String waiting) {
        LinearLayout box = new LinearLayout(home);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.px(48), Ui.px(8), Ui.px(48), 0);
        TextView h = Ui.text(home, Ui.sans500, 20, 0xDDFFFFFF);
        h.setText(how);
        box.addView(h);
        TextView big = Ui.text(home, Ui.head, 64, 0xFFFFFFFF);
        big.setText(code.length() == 6 ? code.substring(0, 3) + " " + code.substring(3) : code);
        big.setLetterSpacing(0.12f);
        big.setContentDescription(code);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.topMargin = Ui.px(18);
        box.addView(big, bl);
        TextView w = Ui.text(home, Ui.sans500, 17, 0x99FFFFFF);
        w.setText(waiting);
        box.addView(w);
        return new AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title).setView(box).setNegativeButton(L.t("Vazgeç", "Cancel"), null).create();
    }

    /** Quick Connect: show the server's code; the user approves it where they are signed in; no password on the TV. */
    void jellyfin() {
        home.say(null, L.t("Jellyfin'e bağlanılıyor…", "Connecting to Jellyfin…"));
        home.runBg(() -> {
            Jellyfin.Code code;
            try { code = Jellyfin.start(home); }
            catch (Exception e) {
                android.util.Log.i("SedirHome", "jellyfin quick connect: " + e);
                home.postUi(() -> Access.dialog(new AlertDialog.Builder(home, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("Jellyfin")
                        .setMessage(L.t("Sunucuya ulaşılamadı ya da Hızlı Bağlan kapalı. Adresi Ayarlar › Medya sunucusu'ndan kontrol edin; Hızlı Bağlan'ı Jellyfin'in Pano › Genel ayarlarından açabilirsiniz.",
                                "Couldn't reach the server, or Quick Connect is off. Check the address in Settings › Media server; Quick Connect is turned on in Jellyfin's Dashboard › General."))
                        .setPositiveButton(L.t("Tamam", "OK"), null).show()));
                return;
            }
            final boolean[] open = {true};
            home.postUi(() -> {
                AlertDialog d = codeDialog(L.t("Jellyfin'e bağlan", "Connect to Jellyfin"),
                        L.t("Jellyfin'de oturumu açık bir telefon ya da bilgisayarda: Kullanıcı menüsü › Hızlı Bağlan › bu kodu girin",
                                "On a phone or computer signed in to Jellyfin: user menu › Quick Connect › enter this code"),
                        code.code, L.t("Onayı bekliyor… Kod yaklaşık 5 dakika geçerli.", "Waiting for approval… The code lasts about 5 minutes."));
                d.setOnDismissListener(x -> open[0] = false);
                d.show(); Access.dialog(d);
                home.runBg(() -> {
                    for (int i = 0; i < 100 && open[0]; i++) {   // the code lives about 5 minutes on the server
                        try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
                        try {
                            if (Jellyfin.finish(home, code)) {
                                android.util.Log.i("SedirHome", "jellyfin connected");
                                home.postUi(() -> { d.dismiss(); home.say(null, L.t("Jellyfin bağlandı", "Jellyfin connected")); home.closeZaplaPanel(); home.openZaplaPanel(); });
                                return;
                            }
                        } catch (Exception ignored) { }
                    }
                    home.postUi(() -> { if (open[0]) { d.dismiss(); home.say(null, L.t("Kodun süresi doldu", "The code ran out")); } });
                });
            });
        });
    }
}
