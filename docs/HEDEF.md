# Sedir Launcher: hedef ve çıtalar

Kabul tarihi 21 Aralık 2026. Bu belge her geliştirme turunun ölçütüdür. Değerler her turda güncellenir (bkz. `docs/OLCUM.md`).

## Amaç

TV açıldığında ilk görülen ekran. Uygulamaları, sürmekte olan izlemeyi ve evin küçük bilgilerini tek bakışta, sakin ve güzel biçimde sunar. Kullanıcı bu ekranı kumandayla kendi zevkine göre tasarlar (Stüdyo) ve paylaşır (galeri).

## Çalışma mantığı

Önce hız ve güvenilirlik, sonra güzellik, en son özellik sayısı. Ana ekran bir uygulama değil, işletim sisteminin yüzüdür.

Her özellik üç kurala uyar:
- Hiç donmaz.
- Hiç çökmez.
- Oynayan bir şeyin önüne geçmez.

## İki temel kural

1. Sıradan kullanıcı geliştirici ayarı açmaz. Çekirdek iş ADB, USB hata ayıklama, API anahtarı ya da bulut projesi gerektirmez. Bunları isteyen özellikler "İleri" diye ayrılır ve onlar olmadan da her şey çalışır.
2. Hiçbir ekran kumandayla çıkmaza girmez. Geri tuşu her yerde bir adım geri götürür.

## Rakipler

| Boyut | En iyisi | Hedef |
|---|---|---|
| Kararlılık, sadelik | Projectivy Launcher | Aynı sağlamlık, daha az ayar karmaşası |
| Genişlik | LeTa | Sayıda yarışmamak; her temada daha yüksek kalite |
| Hareket, odak | Apple tvOS | Odak, parallax ve geçişte tvOS'e yakın his |
| İçerik önce | Google TV ana ekranı | Tek rafta "kaldığın yerden devam" |
| Kendi ekranını yapmak | Yok | Stüdyo, TV'de ve kumandayla |
| Paylaşım | Yok | Topluluk galerisi |

## Ölçülebilir çıtalar (Mi Box S, 2 GB)

| Ölçü | Çıta |
|---|---|
| Home'dan ilk kare (sıcak) | < 300 ms |
| Soğuk açılış | < 1,5 sn |
| Odak tepkisi | < 50 ms |
| Kaydırmada düşen kare | < %1, 60 fps |
| Bellek (PSS) | < 150 MB, arkada video kod çözücü tutmaz |
| Çökme yaşanmayan oturum | ≥ %99,9 |
| ANR | 0 |
| 4K keskinlik | Bulanık ikon ya da görsel yok |
| Kurulumdan güzel ekrana | ≤ 60 sn |

## Kusursuz olması gereken akışlar

1. İlk açılış ve kurulum sihirbazı.
2. Uygulama açıp geri dönme.
3. Kaldığın yerden devam.
4. Tema değiştirme.
5. Stüdyo'da bir ekranı baştan sona yapıp kaydetme.
6. Galeriden tema indirme.
7. Mini oynatıcı.
8. Güç menüsü.
9. Ekran koruyucu ve uyku.
10. Kilit ve çocuk modu.

## Test düzeni

- **Birim testleri:** Her yeni mantık için.
- **Otomatik kumanda gezintisi:** Her ekranda odak yolları ve Geri tuşu (`scripts/`).
- **Hız ve bellek ölçümü:** Her sürümde, önceki sürümle karşılaştırılır.
- **Tema görüntü testi:** Tüm temaların ekran görüntüsü gözle kontrol edilir.
- **Cihazlar:**
  - Mi Box S, 1080p ve 4K.
  - Android TV 12 ve 14 emülatörü.
  - Google TV emülatörü.
- **Dayanıklılık:** Uzun açık kalma, uyku/uyanma, Wi-Fi kopması ve rastgele tuş (monkey) testi.

## Disiplinler

- Ürün araştırması
- Kullanım tasarımı
- Görsel ve hareket tasarımı
- Mimari
- Hız
- Kalite güvencesi
- Erişilebilirlik
- Güvenlik ve gizlilik
- Hukuk ve kurallar
- İçerik lisansları
- Yayın

## Döngü

1. Ölç.
2. Rakiple karşılaştır.
3. En büyük açığı kapat.
4. Gerçek TV'de doğrula.
5. GitHub'a gönder.
6. Tekrarla.
