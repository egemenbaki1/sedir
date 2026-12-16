# Tema Galerisi

Galeri iki yerde görünür: **sedir.brand35.com/galeri/** (web) ve TV'de **Ayarlar › Tema Galerisi**. İkisi de aynı `index.json` dosyasını okur.

## Parçalar

| Yer | Ne yapar |
|---|---|
| `tools/galeri/build.py` | Yerleşik temalardan, örnek paketlerden ve `gallery/community/` içindeki onaylı temalardan `gallery/out/galeri/` klasörünü kurar: `index.json`, `onizleme/*.webp` (1280×720), `paketler/*.sedirtema` (boyut + SHA-256 ile), site dosyaları. |
| `gallery/site/` | Web sayfası (`index.html`, `galeri.css`, `galeri.js`) ve PHP uçları (`api/`). PHP 7.4+ ve `zip` eklentisi gerekir. |
| `api/oy.php` | Beğeni. Cihaz kimliği ve IP yalnızca HMAC özeti olarak `veri/oylar.json` içinde durur. Saatte 120 istek. |
| `api/gonder.php` | Tema gönderme. Zip, ad, uzantı, boyut ve kimlik denetimi; geçerse `bekleyen/` klasörüne yazar ve bir inceleme kodu döner. Günde IP başına 5 kabul, saatte 30 deneme, kuyrukta en çok 300 tema. |
| `api/yonetim.php` | Sadece sahibi için: bekleyenleri listeler, indirir, siler. Anahtar `veri/ayar.php` içinde. |
| `tools/galeri/denetle.py` | Gönderilen temanın güvenlik denetimi: zip yapısı, zip bombası, sihirli baytlar, görseller açılıyor mu, videolar `ffprobe` ile, yazı tipleri, `theme.json` içinde adres/betik, ve en sonda TV'nin kendi içe aktarıcısı (`GalleryPacksTest`, `SEDIR_CHECK`). |
| `tools/galeri/onayla.py` | Denetimden geçen temayı `gallery/community/` içine önizlemesi ve kaydıyla ekler. |
| `GalleryActivity` (TV) | Izgara, tür/renk/ton filtreleri, sıralama, beğeni, indir-doğrula-kur-uygula, "Temamı gönder". Paket ancak boyutu ve SHA-256'sı `index.json` ile tutarsa kurulur; sonra içe aktarıcının bütün denetimlerinden de geçer. Yönlendirmeler izlenmez. |

## Yayınlama (ilk kez)

1. `python tools/galeri/build.py`
2. `gallery/out/galeri/` klasörünü sunucuda `sedir.brand35.com/galeri/` olarak yükleyin.
3. Sunucuda `galeri/veri/ayar.php` dosyasını bir kez oluşturun (Git'e girmez):
   ```php
   <?php $ANAHTAR = 'en-az-32-karakterlik-rastgele-bir-anahtar';
   ```
   Hazır paket (`Brand35/sedir.brand35.com`) içinde bu dosya rastgele bir anahtarla zaten oluşturulmuş gelir.
4. `veri/` ve `bekleyen/` klasörlerinin PHP tarafından yazılabilir olduğundan emin olun. İkisi de `.htaccess` ile dışarıya kapalıdır.

Sonraki güncellemelerde `galeri/` klasörünü yeniden yükleyin ama sunucudaki `veri/` içeriğine (oylar, tuz, anahtar) dokunmayın.

## Gönderilen bir temayı incelemek

1. `https://sedir.brand35.com/galeri/api/yonetim.php?anahtar=ANAHTAR` → bekleyenler listesi.
2. `…&indir=KOD` ile dosyayı indirin.
3. `python tools/galeri/denetle.py KOD.sedirtema` → `GEÇTİ` ya da sorunların listesi.
4. Görsel olarak da bakın (uygunsuz içerik, telif). Lisans yazılmamışsa gönderene sorun.
5. `python tools/galeri/onayla.py KOD.sedirtema --yazar "Görünecek ad"` → `python tools/galeri/build.py` → `galeri/` klasörünü yeniden yükleyin.
6. `…&sil=KOD` ile kuyruktan silin (onaylanan da reddedilen de).

## Yerelde deneme

```
php -c php-test.ini -S 127.0.0.1:8792 -t <site kopyası>
adb shell am start -n app.sedir.home.qa/app.sedir.home.MainActivity --es galeri http://10.0.2.2:8792/galeri/
```
`galeri` ekstrası yalnızca hata ayıklama sürümlerinde çalışır.
