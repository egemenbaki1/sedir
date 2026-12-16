package app.sedir.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.*;
import java.net.*;

public final class ThemeDropActivity extends Activity {
    static volatile String pendingThemeId;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile ThemeDrop session;
    private volatile boolean cancelled;
    private boolean installing;
    private File pending;
    private TextView status;
    private ImageView code;
    private final Runnable timeout = () -> end(L.t("Kodun süresi doldu.", "Code expired."));

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);
        column.setBackgroundColor(0xff101114);
        int side = getResources().getDisplayMetrics().heightPixels / 2;
        TextView title = Ui.text(this, Ui.sans700, 44, 0xfff5c995);
        title.setText(L.t("Sedir Stüdyo", "Sedir Studio"));
        title.setGravity(Gravity.CENTER);
        column.addView(title);
        code = new ImageView(this);
        column.addView(code, side, side);
        status = Ui.text(this, Ui.sans500, 25, 0xfffaf7ee);
        status.setGravity(Gravity.CENTER);
        status.setText(L.t("Bağlantı hazırlanıyor…", "Preparing connection…"));
        column.addView(status);
        setContentView(column);
        ui.postDelayed(timeout, 600000);
        new Thread(() -> receive(side), "theme-drop").start();
    }

    private Inet4Address address() throws IOException {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        android.net.Network net = cm.getActiveNetwork();
        NetworkCapabilities caps = cm.getNetworkCapabilities(net);
        LinkProperties props = cm.getLinkProperties(net);
        if (props != null && caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) {
            for (LinkAddress a : props.getLinkAddresses()) {
                InetAddress ip = a.getAddress();
                if (ip instanceof Inet4Address && ip.isSiteLocalAddress()) return (Inet4Address)ip;
            }
        }
        throw new IOException("No private IPv4 LAN");
    }

    private void receive(int side) {
        File file = null;
        try (ThemeDrop drop = new ThemeDrop(address(), L.tr())) {
            try (InputStream html = getAssets().open("studio.html");
                 java.util.Scanner scanner = new java.util.Scanner(html,"UTF-8")) {
                drop.studioPage = scanner.useDelimiter("\\A").next().replace("lang=auto", L.tr() ? "lang=tr" : "lang=en");
            }
            session = drop;
            if (cancelled) return;
            BitMatrix matrix = new QRCodeWriter().encode(drop.url(), BarcodeFormat.QR_CODE, side, side);
            int[] pixels = new int[side * side];
            for (int y = 0; y < side; y++) for (int x = 0; x < side; x++)
                pixels[y * side + x] = matrix.get(x, y) ? 0xff000000 : 0xffffffff;
            Bitmap qr = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888);
            ui.post(() -> {
                if (cancelled) return;
                code.setImageBitmap(qr);
                status.setText(L.t("Aynı ağdaki telefonla kodu tara. Tema oluştur veya bir .sedirtema seç.\nŞifresiz aktarım için yalnızca güvenilir ağ kullan.\n10 dakika • 30 MB • Geri ile iptal",
                        "Scan on the same network to design a theme or upload a .sedirtema file.\nUse a trusted network only. Transfer is unencrypted.\n10 minutes • 30 MB • Back to cancel"));
            });
            file = File.createTempFile("theme-drop-", ".zip", getCacheDir());
            drop.receive(file);
            File received = file;
            ui.post(() -> confirm(received));
            file = null;
        } catch (Exception e) {
            ui.post(() -> { if (!cancelled) end(L.t("Aktarım başarısız. Yerel ağ bağlantısını kontrol et.", "Transfer failed. Check the local network.")); });
        } finally {
            if (file != null) file.delete();
        }
    }

    private void confirm(File file) {
        if (cancelled || isFinishing()) { file.delete(); return; }
        ui.removeCallbacks(timeout);
        pending = file;
        code.setVisibility(android.view.View.GONE);
        status.setText("");
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage(L.t("Yalnızca kendi gönderdiğin temayı kur. Aynı kimlikteki özel tema değiştirilecek. Devam edilsin mi?",
                        "Only install a theme you sent. A custom theme with the same ID will be replaced. Continue?")
                        + String.format(L.locale(), " (%.2f MB)", file.length() / 1000000.0))
                .setNegativeButton(L.t("Vazgeç", "Cancel"), (dialog, w) -> finish())
                .setOnCancelListener(dialog -> finish())
                .setPositiveButton(L.t("Kur", "Install"), (dialog, w) -> install(file)).show();
        d.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    private void install(File file) {
        installing = true;
        pending = null;
        status.setText(L.t("Tema doğrulanıyor…", "Checking theme…"));
        new Thread(() -> {
            try (InputStream in = new FileInputStream(file)) {
                ThemePack pack = ThemePacks.importZip(this, in);
                ui.post(() -> {
                    if (cancelled) return;
                    getSharedPreferences("home", MODE_PRIVATE).edit().putString("theme_id", pack.id).putInt("wall", -1).apply();
                    pendingThemeId = pack.id;
                    setResult(RESULT_OK);
                    end(L.t("Tema kuruldu. ", "Theme installed. ") + pack.name());
                });
            } catch (Exception e) {
                ui.post(() -> { if (!cancelled) end(L.t("Tema kurulamadı. Dosyayı kontrol et.", "Cannot install theme. Check the file.")); });
            } finally { file.delete(); }
        }, "theme-import").start();
    }

    private void end(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override protected void onStop() {
        cancelled = true;
        ui.removeCallbacks(timeout);
        ThemeDrop drop = session;
        if (drop != null) new Thread(drop::close, "theme-close").start();
        if (pending != null) pending.delete();
        if (!isFinishing()) finish();
        super.onStop();
    }

    @Override public void onBackPressed() {
        if (!installing) super.onBackPressed();
    }
}
