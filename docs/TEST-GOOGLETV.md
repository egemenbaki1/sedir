# Google TV ve Android TV testi (emülatör)

Tarih: 21 Aralık 2026. Görüntü: Google TV, Android 16 (API 36), x86_64, 1920×1080, 2 GB RAM.
Emülatör hesapsız ve kurulumsuz; Google TV bu durumda Home'da ana ekran yerine panoyu (dashboard) açıyor.

## Gerçek kumanda tuşu nasıl gönderilir

`adb shell input keyevent` ile gönderilen tuşlar erişilebilirlik filtresine hiç uğramaz; Home yardımcısını sınamaz.
Emülatör konsolunun `event send` komutu da bu görüntüde hiçbir giriş aygıtına ulaşmıyor.
Doğru yol, Android'in `uinput` aracıyla sanal bir kumanda tanımlamak:

    adb push scripts/uinput/home.json /data/local/tmp/home.json
    adb shell uinput /data/local/tmp/home.json

(Git Bash'te `MSYS_NO_PATHCONV=1` gerekir, yoksa cihaz yolu Windows yoluna çevrilir.)

**Düzeltme (22 Aralık):** ilk betik Home'u 80 ms değil 1,58 sn basılı tutuyordu: `uinput` aracı
kayıttan sonraki beklemeyi ilk basıştan sonra uyguluyor. 21 Aralık'taki bütün basışlar uzun basıştı.
Google TV'nin açtığı "pano" aslında uzun Home'un işiydi. Yeni `home.json` basıp bırakmayı tek olayda
gönderiyor (getevent ile doğrulandı); uzun basış için `home-uzun.json` var.
Yardımcının sonuçları geçerli (tuşu bırakınca çalışıyor); "Google TV'de varsayılan olmak Home'u taşımıyor"
sonucu uzun basışla ölçülmüştü; kısa basışla yeniden ölçüldü ve **doğrulandı**:

| Google TV 16, kısa basış | Sonuç |
|---|---|
| Yardımcı kapalı | Google TV ana ekranı (pano değil). |
| Android'in seçicisinden Sedir seçildi (rol Sedir'de), yardımcı kapalı | 0/3: Google TV ana ekranı. |
| Yardımcı açık | 3/3 Sedir. |
| Yardımcı açık, Home basılı | 2/2 Google TV panosu (sistemin kendi uzun basışı korunuyor). |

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

## Android TV 16 (API 36, stok Android TV ana ekranı), kısa basış

| Durum | Sonuç |
|---|---|
| Hiçbir şey ayarlı değil | Android TV ana ekranı. |
| Sedir, Android'in kendi "Varsayılan ana ekran uygulaması" seçicisinden seçildi (rol Sedir'de), yardımcı kapalı | **0/5**: Home yine Android TV ana ekranı. Android HOME çözümlemesini stok ana ekranda tutuyor. Sedir'in ayar satırı doğru söylüyor ("Home Sedir'i açmıyor"), çünkü rolü değil çözümlemeyi okuyor. |
| Yardımcı açık, Ayarlar'dan ×5, Play Store'dan ×5 | **10/10 Sedir.** |
| Yardımcı açık, Home basılı tutuldu | Önce yutuluyordu (uzun basışın sistemdeki işi kayboluyordu). Düzeltildi: basılı Home artık TV'nin kendi işini yapıyor (Android TV'de uygulama listesi, Google TV'de pano). 3/3. Kısa basış 3/3 Sedir. |

Sonuç: Android 16 TV'lerde (stok ve Google TV) Home'u Sedir'e yalnızca yardımcı verebiliyor. Mi Box'ta (Android 9) varsayılan ana ekran seçimi yetiyor.

## Ayrıca görülen

- İlk açılış kartı ("Sedir'e hoş geldiniz") sağ üstteki hava durumu kartının üstüne biniyor.

## Hesaplı Google TV'de yeniden sınanacak

Emülatör hesapsız olduğu için Home tuşunun kurulu bir Google TV'de ne yaptığı (ana ekran mı, pano mu) görülemedi.
Yardımcının davranışı bundan bağımsız: tuşu sistemden önce alıyor.
