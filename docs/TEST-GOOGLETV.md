# Google TV testi (emülatör)

Tarih: 21 Aralık 2026. Görüntü: Google TV, Android 16 (API 36), x86_64, 1920×1080, 2 GB RAM.
Emülatör hesapsız ve kurulumsuz; Google TV bu durumda Home'da ana ekran yerine panoyu (dashboard) açıyor.

## Gerçek kumanda tuşu nasıl gönderilir

`adb shell input keyevent` ile gönderilen tuşlar erişilebilirlik filtresine hiç uğramaz; Home yardımcısını sınamaz.
Emülatör konsolunun `event send` komutu da bu görüntüde hiçbir giriş aygıtına ulaşmıyor.
Doğru yol, Android'in `uinput` aracıyla sanal bir kumanda tanımlamak:

    adb push scripts/uinput/home.json /data/local/tmp/home.json
    adb shell uinput /data/local/tmp/home.json

(Git Bash'te `MSYS_NO_PATHCONV=1` gerekir, yoksa cihaz yolu Windows yoluna çevrilir.)

## Bulgular

| # | Durum | Sonuç |
|---|---|---|
| 1 | Yardımcı kapalı, Home | Google TV'nin kendi ekranı. Açık doğrulandı. |
| 2 | Yardımcı açık, ilk sürüm | Home yine Google TV'ye gitti. **Hata:** manifest yalnızca simgesi olan uygulamaları görüyordu; Google TV ana ekranının simgesi yok, Sedir kendini tek ana ekran sanıp tuşu bıraktı. "TV'nin kendi ana ekranını aç" da aynı nedenle çalışmazdı. Düzeltme: `<queries>` içine MAIN+HOME. |
| 3 | Sedir HOME rolünde (resmî varsayılan), yardımcı kapalı | Home yine Google TV'ye gidiyor. **Google TV'de varsayılan ana ekran olmak yetmiyor.** Yardımcı artık "Sedir varsayılan" diye geri çekilmiyor; Google TV kuruluysa ayar satırı "varsayılan ✓" demiyor ve işe yaramayan "Ana ekran uygulamasını seç" seçeneğini göstermiyor. |
| 4 | Yardımcı açık, rol Sedir'de ×5, rol Google TV'de ×5 | **10/10 Sedir.** Tuş bırakılınca Sedir 5–25 ms içinde başlıyor. Google TV panosu hiç açılmıyor. |
| 5 | Aşağı ve Geri tuşları, yardımcı açık | Olduğu gibi geçiyor. |
| 6 | Kullanıcı yolu: Ayarlar › Home tuşu › yardımcı › açıklama › Erişilebilirlik › Hizmetler › Sedir Home tuşu › Etkinleştir › Tamam | Çalışıyor. Android genel ve korkutucu bir uyarı gösteriyor; Sedir'in açıklaması artık bunu önceden söylüyor. |
| 7 | "TV'nin kendi ana ekranını aç" | Google TV ana ekranı açılıyor. |

## Ayrıca görülen

- İlk açılış kartı ("Sedir'e hoş geldiniz") sağ üstteki hava durumu kartının üstüne biniyor.

## Hesaplı Google TV'de yeniden sınanacak

Emülatör hesapsız olduğu için Home tuşunun kurulu bir Google TV'de ne yaptığı (ana ekran mı, pano mu) görülemedi.
Yardımcının davranışı bundan bağımsız: tuşu sistemden önce alıyor.
