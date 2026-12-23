# Sedir Launcher: açık listesi

`docs/HEDEF.md`'deki çıtalara göre. Kaynaklar: rakip incelemesi (Projectivy, LeTa, FLauncher, ATV, Google TV, tvOS; 21 Aralık 2026) ve kod denetimi.

**Öncelik:** P0 ürünün amacını engelliyor · P1 en iyi rakibin gerisinde · P2 iyileştirme.

| # | Öncelik | Açık | Bugün | Ne yapılacak |
|---|---|---|---|---|
| 1 | P0 | **Home tuşunu sahiplenmek.** Google TV'de Home tuşu stok ana ekrana gider ve "ana ekran seç" ekranı çıkmaz. Rakiplerde 1 numaralı şikâyet bu. | Yok. Mi Box'ta eski ana ekranlar elle kapatıldığı için çalışıyor. | Sedir'in varsayılan ana ekran olup olmadığı denetlenecek. Değilse isteğe bağlı bir "Home tuşu yardımcısı" (erişilebilirlik servisi) yalnızca HOME tuşunu yakalayacak, başka tuşa dokunmayacak. Her açılışta kendi kendini sınayacak ve bozulursa kullanıcıya düz dille söyleyecek. |
| 2 | P0 | **ADB'siz çalışmak.** Sıradan kullanıcıda ağ hata ayıklama kapalı; ADB isteyen özellikler bugün "izin onaylanmadı" hatası veriyor. Play'de kendi kendine ADB kuran uygulamalar var (LADB), yani kesin yasak değil ama zorunlu olmamalı. | ADB'ye bağlı olanlar: uyku (Ekranı kapat, uyku zamanlayıcı, kilit uyutma), yeniden başlatma, uzaktan erişim (CEC), bakım (önbellek temizleme, uygulama kapatma), Cast'i kapatma, alarmdan önceki etkinlik denetimi. Alarm uyandırması zaten ADB'siz çalışıyor (ACQUIRE_CAUSES_WAKEUP). **Uyku artık ADB'siz** (aşağıda). | Kalanlar: yeniden başlatma, kapalıyken uzaktan erişim (CEC), bakım, Cast'i kapatma. Bunlar "İleri özellik" açıklaması gösteriyor. Yeniden başlatma ve CEC için ADB'siz yol yok (sistem izni gerekiyor). |
| 3 | P0 | **Ölçülmüş hız.** Home'dan ilk kare, boştayken işlemci, kaydırmada kare süresi, bellek. Rakiplerden hiçbiri bunları yayımlamıyor; Projectivy boştayken %17–20 işlemci harcıyor. | Ölçülmedi. Home'a dönüşteki ana iş parçacığı yükü kaldırıldı (0222066). | `scripts/olc.sh`: Mi Box'ta tekrarlanabilir ölçüm. Sonuçlar `docs/OLCUM.md`'ye yazılacak. |
| 4 | P0 | **Güvenli çıkış.** Sedir çökerse ya da kaldırılırsa Home yine bir yere gitmeli. Stok ana ekrana dönmek tek tuşla olmalı. | **Büyük ölçüde var:** Ayarlar › Home tuşu satırında "Stok ana ekranı aç" (HomeRole.openStockHome), stok ana ekran hiç kapatılmıyor. | Ayarlar'a "Stok ana ekranı aç" ve "Home tuşu ayarları" satırları. Stok ana ekran hiçbir zaman kapatılmayacak. |
| 5 | P1 | **İlk açılış "Home çalışıyor" testiyle bitmeli.** | **Yapıldı** (aşağıda). | Kalan: "Şimdilik atla" diyen kullanıcıya Ayarlar'daki Home satırı hatırlatıyor; ayrıca bir hatırlatma yok. |
| 6 | P1 | **İzlemeye devam rafı.** | **Panel yapıldı** (aşağıda). | Kalan: ana ekranda (temaya göre) bir "Devam et" sırası; Mi Box'ta gerçek YouTube kayıtlarıyla doğrulandı (23 Ara): 12 kart, resim ve kalan süre doğru. |
| 7 | P1 | **Marka tuşları ve ses bozulmamalı.** Netflix, YouTube ve ses tuşları stoktaki gibi çalışmalı. | Sedir tuş filtrelemiyor (iyi). Yardımcı servis eklenince test şart. | Yardımcı yalnızca HOME'u tüketecek. Tuş uyumluluk tablosu tutulacak. |
| 8 | P1 | **Düşük bellekte soğuk açılış olmamalı.** YouTube 4K'dan dönüşte Sedir yeniden başlamamalı. | Bilinmiyor. | Ölçüm (#3). Gerekirse onTrimMemory stratejisi değişecek. |
| 9 | P1 | **Yedek, her şeyi geri getirmeli** (gizli uygulamalar, duvar kâğıdı, Stüdyo düzeni). | **Yapıldı:** gizli uygulamalar doğru tipte (eski yedek açılışta çökertebiliyordu), Stüdyo temaları ve albüm yedekte; geri yükleme silmiyor. BackupTest; emülatörde eski biçim yedek geri yüklendi, çökme yok. | Kalan: Mi Box\'ta gerçek Stüdyo temasıyla geri yükleme denemesi. |
| 10 | P1 | **Telefondan duvar kâğıdı ve fotoğraf** (TV'de dosya seçici yok). | Zapla üzerinden kısmen var. | Akış denetlenecek. |
| 11 | P2 | **Geri tuşu Android 16 API'si.** | `enableOnBackInvokedCallback=false` ile eski yol korunuyor. | Paneller `OnBackInvokedCallback`'e taşınacak. |
| 12 | P2 | **Metinler kaynak dosyalarında; daha çok dil.** | `L.t("tr","en")` koda gömülü. | `strings.xml`'e taşınacak, sonra DE/ES/AR eklenecek. |
| 13 | P2 | **MainActivity 9000 satır.** | Değişiklik riski yüksek. | Temalar ve paneller ayrı sınıflara bölünecek. |
| 14 | P2 | **APK 68 MB.** | 4K duvar kâğıtları ve videolar APK'da. | 4K video yalnızca 4K ekrana indirilecek (Play Asset Delivery ya da galeri). PNG panoramalar kayıpsız WebP'ye çevrilecek. |
| 15 | P2 | **Erişilebilirlik:** ekran okuyucu, kontrast, büyük yazı. Rakiplerde hiç yok. | Denetlenmedi. | TalkBack ile tur; içerik açıklamaları. |
| 16 | P2 | **Google TV güncellemelerine karşı gece testi** ("Home'a bas, Sedir önde mi?"). | Yok. | Google TV emülatöründe otomatik test. |

## Yapıldı

- **Devam et tuşu her dock'ta** (Oynatıcı'nın yanında, yeni RESUME simgesi). Stüdyo dock'ları dokuz tuşta kalıyor: önce Bakım, Ekran, Arka plan, Alarm düşüyor. Emülatörde tuş rafı açtı.

- **İzlemeye devam paneli (#6).** `WatchNext.java`: `READ_TV_LISTINGS` ile TvProvider başka paketlerin `searchable=1` (varsayılan) Watch Next satırlarını veriyor (AOSP TvProvider `createSqlParams`; seçim ve sıralama gönderilmiyor, sağlayıcı reddediyor). Resimli kartlar, uygulama simgesi, ilerleme çizgisi, kalan süre; Zapla öğeleri arkadan. Kartın bağlantısı yalnızca yayımlayan uygulamayı açabiliyor (resolveActivity paketi = yayımlayan, exported, FLAG_GRANT_* düşürülüyor); resimler yalnızca content/android.resource ve Sedir'in kendi sağlayıcısı dışından. Google TV 16 emülatöründe: izin kartı → Android izin penceresi → `com.android.shell`'in eklediği satır kart olarak göründü. Aynı turda: Oynatıcı menüsünden açılan tam ekranda Geri çalışmıyordu (odak dock'ta kalıyordu), düzeltildi.

- **Kurulumun son adımı Home testi (#5).** 4. adım "Home tuşunu dene": Home Sedir'e gelirse (onNewIntent, CATEGORY_HOME) yeşil onay ve 2,2 sn sonra kurulum biter. Sedir önden giderse (onStop) dönüşte "TV'nin ana ekranı açıldı" ve "Home tuşunu düzelt" çıkar; düzeltme önce yardımcıyı önerir, tek yol varsa menüsüz açıklamaya gider. Google TV 16 emülatöründe iki yol da sınandı (sanal kumandayla; `input keyevent HOME` yardımcıya uğramıyor).

- **Uyku ADB'siz (#2'nin büyük kısmı).** Ekranı kapat, uyku zamanlayıcı, çocuk kilidinin yatma saati ve "uyuyakaldın" önce Home tuşu yardımcısının `GLOBAL_ACTION_LOCK_SCREEN` eylemini kullanıyor (Android 9+); ADB yalnızca yedek. İkisi de yoksa "Yardımcıyı aç" öneren bir pencere çıkıyor, zamanlayıcı kurulmuyor. Projectivy de uykuyu erişilebilirlik hizmetiyle yapıyor. Google TV 16 emülatöründe: `Going to sleep due to accessibility`, izin sorusu yok. Yardımcının açıklaması (Ayarlar ve erişilebilirlik ekranı) artık iki işi de söylüyor. Bilinen: ADB izin sorusu reddedilirse Sedir 60 sn bekleyip sonra pencereyi açıyor.

- 0222066: Home'a dönüşte paket taraması ana iş parçacığından çıkarıldı, ızgara tembel kuruluyor; targetSdk 36.
- Home tuşu yardımcısı Google TV 16 emülatöründe sınandı: 10/10 (docs/TEST-GOOGLETV.md). Bulunan iki hata düzeltildi: Sedir diğer ana ekran uygulamalarını göremiyordu; Google TV'de varsayılan olmak Home'u taşımıyor.
- İlk açılış kartı hava durumu kartının üstüne biniyordu: kurulum açıkken kartın en az dörtte birini örten ana ekran kartları soluyor, kurulum bitince geri geliyor (Google TV emülatöründe görüldü ve doğrulandı).
- **Boştayken işlemci (düzeltildi, ölçüm hatasıydı).** Emülatördeki %43–56 ve Mi Box'taki %55–129, 40 saniyelik sessiz YouTube önizlemesi sırasında ölçülmüştü. Mi Box'ta önizleme bitince Sedir + WebView %3–7 (docs/olcum/mibox-sonra.txt). olc.sh artık ikisini ayrı ölçüyor.
- **Önizleme sırasında gezinme (açık).** Mi Box'ta önizleme oynarken kare süresi 90. yüzdelikte 57–61 ms, dinlenirken 28–32 ms. Önizleme açıkken Sedir + WebView %115–240 işlemci kullanıyor (4 çekirdekte %400 üzerinden). Denenen: H.264'e zorlamak (donanım çözücü açıldı ama işlemci değişmedi: %147 → %143, geri alındı); tuşa basılırken videoyu durdurmak (90. yüzdelik 46–53 ms, az fark, geri alındı). Yük, video çözmekten değil YouTube sayfasının kendisinden geliyor.
- scripts/olc.sh: Sedir artık açıkça hedefleniyor (Google TV'de genel HOME Google TV'yi açıyordu) ve Android 16'nın topResumedActivity alanı okunuyor.
