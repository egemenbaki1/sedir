# Sedir: ürün ve mağazaya çıkış planı

21 Aralık 2026. Rakip: LeTa Launcher (letalauncher.com, Google Play `com.leta.launcher`).

## 1. Dürüst tespit

Sedir şu ana kadar istek listesiyle büyüdü: tek tek iyi özellikler, ama bir ürün olarak mağazaya hazır değil.
- Mağazada yok. Dağıtım GitHub APK'sı.
- Para kazanma modeli yok.
- İki dil var (TR/EN), metinler kod içine gömülü.
- Kullanıcıya "neden Sedir?" diyen bir tanıtım sayfası, video ya da topluluk kanalı yok.

LeTa aynı pazarda, Türk geliştirici, yapay zekâyla geliştiriliyor. Google Play'de yayında ve 1.9 sürümünde.

## 2. LeTa ne sunuyor

**Kapsam**
- 74 ana ekran stili ve 37 hareketli dünya.
- 37 masa oyunu: tavla, pişti, batak, mangala. Telefonlar tarayıcıdan oyuna katılabiliyor.
- İkon atölyesi (17 koleksiyon), tablo atölyesi ve 100'den fazla duvar kâğıdı.
- Canlı hava sahneleri.
- İçerik rafları: Jellyfin, Plex, Emby, Kodi, M3U.
- Home Assistant, WLED ve Hyperion ışıkları.
- Çocuk modu, misafir Wi-Fi QR kartı, TV'den TV'ye aktarım.
- 19 dil.

**Para kazanma**
- Ücretsiz uygulama, reklam yok.
- Tek seferlik "LeTa Pro" satın alımı; abonelik yok ve "hiç olmayacak" diyor.
- Her Pro özelliği günde 5 dakika canlı denenebiliyor.

**Pazarlama**
- "0 reklam · 0 hesap · 0 izleyici".
- Sinematik "oda" dili, iki tanıtım filmi, YouTube ve Reddit kanalları.
- Neyin yapay zekâyla üretildiğini dürüstçe etiketliyor.

**Zayıf görünen yanları**
- Topluluk tema galerisi yok.
- Tam ekran düzenleyici yalnızca telefonda ve yalnızca Pro'da.
- Telefondan yayın ya da "nerede izlenir" yok.
- İşletme kullanımı yok.
- Kapalı kaynak.

## 3. Karşılaştırma

| Konu | LeTa | Sedir bugün |
|---|---|---|
| Mağaza | Google Play | Yok (GitHub APK) |
| Tema/stil sayısı | 74 stil + 37 hareketli dünya | 17 tema + Stüdyo düzenleyici |
| Kendi temanı yapma | Telefon editörü (Pro) | **TV'de piksel düzeyinde Stüdyo** |
| Tema paylaşımı | Yok | **Galeri: yükleme, oy, güvenlik incelemesi** |
| Oyun | 37 | Yok |
| Telefondan yayın | Fotoğraf/video | **Zapla: dizi/film, kaldığın yer, nerede izlenir** |
| Ana ekranda video | Yok | **Mini oynatıcı (YouTube), canlı radyo** |
| Işık | WLED/Hyperion/Home Assistant | Tuya ampul, temaya uyan ışık |
| Yerel içerik | — | **Namaz vakitleri, Türk radyoları** |
| İşletme | Yok | **İşletme modu, logolu tema** |
| Dil | 19 | 2 |
| Para | Tek seferlik Pro + 5 dk deneme | Yok |
| Kaynak | Kapalı | GPL |

**Sonuç:** Genişlikte (stil, oyun, dil) geriyiz ve o yarışı kovalamak yanlış olur. Kazanabileceğimiz alan şu dört şey:
- Stüdyo (TV'de kendi ekranını yap).
- Topluluk galerisi.
- Zapla ile oturma odası bütünlüğü.
- İşletme.

## 4. Konumlandırma önerisi

**"Ekranını kendin tasarla, paylaş."**

LeTa hazır odalar sunuyor. Sedir ise kumandayla kendi ekranını kurdurur, galeriden başkalarınınkini indirtir.

**Ev kullanıcısı:** Stüdyo ve galeri, artı Zapla ("telefondan gönder, kaldığın yerden devam et").

**İşletme:** Kafe, otel, bekleme salonu.
- Logolu tema, açılış/kapanış saati, PIN, izinli uygulamalar.
- LeTa bu alana hiç girmiyor. Para burada daha kolay.

## 5. Mağazaya çıkış engelleri (Google Play, Android TV)

**Hesap ve takvim (sizin)**
- **Geliştirici hesabı.** Kişisel hesaplar 2023 sonrasında açıldıysa üretime çıkmadan önce **en az 12 test kullanıcısıyla 14 gün kapalı test** şart. Takvimi en çok bu belirler, o yüzden kapalı test ilk hafta başlamalı.
- **Kurum hesabı** bu şartı taşımaz ama D-U-N-S numarası ister.

**Teknik (benim)**
- **targetSdk:** Şu an 34. Yeni uygulamalar için en az 35 gerekiyor; 2026 kuralı muhtemelen 36. Play Console'da teyit edilecek.
- **AAB ve Play App Signing:** Mevcut dağıtım anahtarı yükleme anahtarı olur.
- **Riskli izinler ve davranışlar:**
  - **Kendi kendine ADB (`AdbLocal`):** `settings put`, uyku, yeniden başlatma, CEC ayarı. "Cihaz ve ağ kötüye kullanımı" politikasında red riski taşıyor. **Yapıldı (23 Ara):** `store` derleme türü (`BuildConfig.SELF_ADB` false). ADB'ye bağlı düğmeler orada görünmüyor ve R8 bağlantı kodunu çıkarıyor. GitHub `release` sürümü aynı kaldı. Bkz. RELEASE.md.
  - **`KILL_BACKGROUND_PROCESSES`:** Kaldırıldı (23 Ara): kodda hiç kullanılmıyordu.
  - **`SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE_SPECIAL_USE`, `SCHEDULE_EXACT_ALARM`:** Her biri için Console'da gerekçe yazılmalı. Alarm için `USE_EXACT_ALARM` değerlendirilecek.
- **TV kalite şartları:**
  - `touchscreen required=false`
  - Banner
  - Her ekranın D-pad ile kullanılabilmesi
  - Geri tuşu davranışı
- **YouTube mini oynatıcı:** YouTube oynatıcı kurallarına uymalı: reklamı gizlememe, en küçük boyut, oynatıcının üstüne bir şey çizmeme. Bu kontrol edilecek.
- **Galeri (kullanıcı içeriği):** Uygulama içinden "bildir" ve "gizle" düğmeleri ile yayımlanmış moderasyon kuralı gerekiyor.

**Belgeler ve mağaza sayfası**
- **Veri güvenliği formu ve gizlilik politikası URL'si:** `legal/` hazır; sedir.brand35.com'da yayımlanacak.
- **Mağaza sayfası:**
  - TV banner'ı (1280×720), 1920×1080 ekran görüntüleri (gerçek TV'den), özellik görseli.
  - 30 saniyelik video.
  - TR ve EN metin: **hazır**, `fastlane/metadata/android/` (sınırları `StoreListingTest` denetliyor). Yalnızca kodda olan ve denenmiş özellikler yazıldı.

## 6. Para kazanma önerisi (karar sizin; kod yazılmayacak)

- **Model:** Ücretsiz uygulama, reklam yok, tek seferlik **Sedir Pro**. Türk kullanıcı aboneliği sevmiyor ve LeTa bu beklentiyi kurdu.
- **Deneme:** LeTa'dakine benzer canlı deneme. Önce dene, sonra al.
- **Pro'ya girecekler:**
  - Stüdyo'nun gelişmiş katmanları.
  - Galeriden premium paketler.
  - Ayar yedeğini başka TV'ye taşıma.
  - Mini oynatıcı listeleri ve YouTube hesabı.
- **Ücretsiz kalacaklar:** Temel temalar ve galeriden ücretsiz temalar.
- **Sedir İşletme:** Ayrı, yıllık lisans. Çok ekran yönetimi ve zamanlanmış içerik.
- **GPL notu:** Kod açık olduğu için uygulama kopyalanabilir. Asıl değer sunucuda: galeri, premium paketler ve işletme yönetimi.

## 7. Dört haftalık plan

**Hafta 1: Engeller**
- targetSdk yükseltme.
- `store` / `github` sürüm ayrımı (ADB ve riskli izinler yalnızca github'da).
- AAB, veri güvenliği formu, gizlilik sayfası.
- Play Console ve kapalı test başlangıcı (14 günlük saat başlar).

**Hafta 2: İlk izlenim**
- Kurulum sihirbazı: 60 saniyede güzel bir ekran.
- Çökme ve ANR taraması.
- Galeriye "bildir" düğmesi.
- Gerçek TV'den ekran görüntüleri ve 30 saniyelik video.
- sedir.brand35.com'a tanıtım sayfası.

**Hafta 3: Fark yaratan iki şey**
- Stüdyo'ya "hazır başlangıç şablonları" (boş tuvalden korkan kullanıcı için).
- Galeride haftanın temaları.
- Pro altyapısı: karar verilirse Play Billing, yoksa yalnızca "Pro yakında" ekranı.

**Hafta 4: Yayın**
- 1.1.0 üretime, TR ve EN.
- Duyuru: r/AndroidTV, Donanımhaber, Technopat, YouTube.
- Geri bildirim formu.

**Sonra**
- YouTube hesabıyla listeler (1.2.0, Google doğrulaması bekliyor).
- Metinleri `strings.xml`'e taşıyıp dil sayısını artırma.
- İşletme paneli.

## 8. Sizin vermeniz gereken kararlar

1. **Play geliştirici hesabı:** Var mı? Kişisel mi, kurum mu? Kapalı test için 12 kişi bulunabilir mi?
2. **Para modeli:** Tek seferlik Pro mu, ve Pro altyapısı şimdi mi yazılsın?
3. **Odak:** Ev (Stüdyo ve galeri) ve işletme birlikte mi, yoksa önce yalnızca ev mi?
