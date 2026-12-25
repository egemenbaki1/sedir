# Sedir'de olmayan rakip özellikleri

Kaynak: `docs/RAKIPLER.md`. Rakipler: Projectivy, LeTa, FLauncher ve çatalları (LTvLauncher), ATV Launcher Pro, Wolf, Google TV ve tvOS. Karşılaştırma Sedir'in koduna bakılarak yapıldı (23 Ara 2026). Sıra: kaç rakipte olduğu ve kullanıcıya etkisi.

**Durum:** ✅ eklendi · 🔶 kısmen var · ⬜ yok

| # | Özellik | Kimde var | Sedir'de | Durum |
|---|---|---|---|---|
| 1 | **Raftaki uygulamaların sırasını kullanıcı belirler**, yerleri değişmez (kas hafızası) | Projectivy, ATV, FLauncher, Google TV | Sıra otomatikti (bilinen uygulamalar önde); yalnızca gizlenebiliyordu. 19 temanın uygulama kutularında basılı tutma menüsü yoktu. | ✅ 23 Ara |
| 2 | Uygulama menüsünden **kaldırma** | Projectivy, FLauncher, ATV, Google TV | Yalnızca "Uygulama bilgisi" vardı | ✅ 23 Ara |
| 3 | **TV girişleri (HDMI) kısayolu**; açılışta bir girişi ya da uygulamayı başlatma | Projectivy, ATV, LTvLauncher | Yok | ✅ 23 Ara |
| 4 | **Görüntü test desenleri** (siyah seviyesi, beyaz, renk çubukları, gradyan, keskinlik) | Projectivy, LeTa | Yok | ✅ 23 Ara |
| 5 | **Gezinme sesi** (isteğe bağlı) | FLauncher (osrosal) | Yok | ✅ 23 Ara |
| 6 | **Çocuğa şimdi N dakika ver** (süre bitince kilit, PIN uzatır) | LeTa | 🔶 Günlük süre sınırı ve yatma saati var | ✅ 23 Ara |
| 7 | **Uygulama adı ve simgesi değiştirme** | ATV | 🔶 Tema simge paketleri var, tek uygulama için yok | ✅ 23 Ara (ad ve simge) |
| 8 | **Klasörler** | ATV (Projectivy'de en çok istenenlerden) | Yok | ✅ 23 Ara (Tüm uygulamalar ve tema rafları) |
| 9 | **Medya sunucusu rafları** (Jellyfin, Plex, Emby, Kodi) | LeTa | 🔶 Watch Next paneli var | ✅ 23 Ara (Jellyfin, Plex, Emby), 24 Ara (Kodi) |
| 10 | **Bildirimleri ana ekranda gösterme** | LTvLauncher | Yok | ✅ 23 Ara |
| 11 | **Misafir modu** (yalnızca seçili uygulamalar, ayarlar kapalı) | LeTa | 🔶 Çocuk ve işletme modu var | ✅ 23 Ara |
| 12 | **Android widget'ları** | ATV | Yok (TV'de az widget var, cihazların %10'unda çalışmıyor) | ✅ 23 Ara (widget paneli; Stüdyo temalarında ana ekranda) |
| 13 | **Boşta kalınca uyutma**, oynatma sırasında uyutmama | Projectivy | 🔶 Uyku zamanlayıcı var | ✅ 23 Ara |
| 14 | **Tanılama bilgisini kullanıcı dışa aktarır** (çökme kaydı cihazda kalır, dosya ya da QR ile verilir) | LeTa | Çökme döngüsü sayılıyordu ama çökmenin kendisi saklanmıyordu | ✅ 24 Ara |
| 15 | **Çok parlak duvar kâğıdını kendiliğinden yumuşatma** | LeTa | Temaların kendi karartması vardı; kullanıcının parlak fotoğrafında yazılar silikleşiyordu | ✅ 24 Ara |
| 16 | **Hareketli arka planı boştayken durdurma** | LeTa | Sahneler yalnızca ekran koruyucu ya da başka uygulama açılınca duruyordu | ✅ 24 Ara |
| 17 | **Ana ekrandan arama** (yazarak ya da sesle; uygulamalar, YouTube, müzik) | Google TV, Projectivy | Sesli arama yalnızca Ayarlar'daki müzik alanındaydı | ✅ 24 Ara |
| 18 | **Kumanda tuşuna uygulama atama** (renkli tuşlar, rakamlar) | Projectivy (en çok istenenlerden, #286), ATV | Yok | ✅ 25 Ara |

Sedir'de olup rakiplerde olmayanlar (karşılaştırma için): YouTube mini oynatıcı, müzik kartı, alarm ve gece modu, ampul kontrolü, çökme döngüsünde güvenli çıkış, ölçülmüş hız.

## Yapılanlar

- **#1 ve #2 (23 Ara):** 19 temanın hepsinde uygulama kutusunu basılı tutunca bir menü açılıyor. Menüde şunlar var: Aç, Sola taşı, En başa taşı, Sağa taşı, Raftan kaldır, Uygulama bilgisi ve Kaldır. Kaldır yalnızca kullanıcının yüklediği uygulamalarda görünüyor; onayı Android soruyor. Taşıyınca satırın tamamı o sırayla kaydediliyor (`ShelfOrder`, 6 birim testi), sonradan yüklenen uygulamalar arkaya ekleniyor. Odak taşınan uygulamada kalıyor. Tüm uygulamalar menüsünde "Rafın başına al" var: telefon uygulamaları da rafa böyle alınabiliyor. Google TV emülatöründe denendi:
  - basılı tutma menüsü 19 temanın hepsine bağlı;
  - Depo'da gerçek uzun basışla "Sağa taşı" Live TV'yi bir sağa aldı, odak onda kaldı.

  Yan bulgu: Depo'da "Devam et" kartı sonradan gelince ışık konisi bir yanlış kutuyu aydınlatıyordu. Düzeltildi.

- **#3 (23 Ara): girişler ve açılışta aç.**
  - **Girişler:** kontrol merkezinde ve kısayollarda "Girişler" var. Yalnızca TV'nin geçiş girişleri (HDMI, AV) varsa görünüyor; Mi Box gibi kutularda hiç görünmüyor. TV'de gizlenen girişler ve özel adları dikkate alınıyor. Çocuk ve işletme modunda girişler PIN istiyor.
  - **Açılışta aç:** Ayarlar'da, Home tuşu satırının altında. Seçilen uygulama ya da giriş TV her açıldığında bir kez açılıyor (Android'in açılış sayacı); Home ile ana ekrana dönülüyor. Seçim o anda değil, bir sonraki açılışta işliyor. Google TV açılışta kendi ana ekranını gösterdiği için Home yardımcısı açıksa açılış alıcısı Sedir'i öne alıyor.
  - **Emülatörde denenenler:**
    - Ayarlar'dan Play Store seçildi; aynı açılışta Sedir yeniden başlatılınca açılmadı.
    - Gerçek yeniden başlatmada (açılış 37) Play Store kendiliğinden açıldı.
    - Ardından gerçek Home tuşu Sedir'i açtı, Play Store yeniden açılmadı.
    - Sahte girişlerle (`--ez fakeinputs true`) menü göründü.
  - **Denenmeyen:** emülatörde HDMI girişi olmadığı için gerçek bir girişe geçiş denenmedi.

- **#4 (23 Ara): görüntü testi.** Kontrol merkezinde ve kısayollarda "Görüntü testi" var. 7 desen: siyah seviyesi (%1–10), beyaz seviyesi (%90–99), renk çubukları, gri geçiş (bant kontrolü), keskinlik, kenarlar ve taşma (%0 / 2,5 / 5), düz renkler ve ölü piksel. Desenlerin geçişi Sağ / Sol ile yapılıyor; OK yazıyı gizliyor, Geri kapatıyor. Her desenin altında ne ayarlanacağını söyleyen kısa bir açıklama var. Keskinlik deseni küçük bir döşemenin tekrarı, yani bir resim pikseli bir ekran pikseline düşüyor. Google TV emülatöründe 7 desenin ekran görüntüsü alındı. Keskinlik deseninde pikseller tek tek okundu: 1 px dikey ve yatay çizgiler, 1 px dama, 2 px çizgiler doğru. Sınır: uygulama penceresi 1920×1080; 4K ekranda TV bunu büyütür.

- **#5 (23 Ara): gezinme sesi.** Ayarlar › Görünüm › "Gezinme sesi" (varsayılan kapalı). Her odak değişiminde sistemin gezinme tıkı düşük seste çalıyor (`AudioManager.playSoundEffect`, sistemin dokunma sesi ayarından bağımsız). Emülatörde açıkken 3 hareket 3 çağrı, kapalıyken 0 (debug log). Emülatör sessiz çalıştığı için ses duyularak denenmedi.

- **#6 (23 Ara): süreli izleme.**
  - **Nasıl çalışıyor:** kontrol merkezinde "Süreli izleme". Ebeveyn PIN'i girip 15–120 dakika seçiyor. Süre dolunca ana ekran "Süre doldu" diyor ve 20 saniye sonra ekran kapanıyor. Ekranda iki düğme var: "15 dakika daha (PIN)" ve "Süreyi bitir (PIN)". Çocuk modu açık olmasa da çalışıyor. PIN yoksa Ayarlar açılıyor. Home yardımcısı kapalıysa önce bunun neden gerektiği söyleniyor.
  - **Bulunan ve düzeltilen eski açık:** Android, arka plandaki Sedir'in başka bir uygulamanın üstüne çıkmasını yalnızca Sedir öndeyken ya da Home yardımcısı çalışırken izin veriyor. Çocuk modunun günlük sınırı ve yatma saati de bu yüzden YouTube'un üstüne çıkamıyordu (emülatörde `Background activity launch blocked`). Şimdi bu durumda ekran doğrudan kapanıyor, Sedir bir sonraki açılışta nedenini söylüyor. Kontrol, yardımcının ayarda açık olmasına değil gerçekten bağlı olmasına bakıyor.
  - **Google TV emülatöründe denenenler:**
    - PIN yokken Ayarlar açıldı.
    - PIN'le 15 dakika başladı, bekçi servis çalıştı.
    - Ayarlar öndeyken süre doldu; yardımcı çalışırken Sedir "Süre doldu" ekranıyla öne geldi (log: `lock: session (home shown false, helper true)`).
    - "Süreyi bitir (PIN)" uyarıyı kapattı ve kaydı sildi.
    - Ekran uyandırılınca, süresi dolmuş oturum "Süre doldu"yu yeniden gösterdi.
  - **Test notu:** uiautomator dökümü erişilebilirlik yardımcısını geçici olarak ayırıyor. Bu yüzden ekranı kapatma adımı iki kez ADB yedeğine düştü ve emülatörde "USB hata ayıklamaya izin verilsin mi?" penceresi açıldı. İkisi de reddedildi (`adbd_auth: received packet: NO`). Mağaza derlemesinde ADB yedeği yok.

- **#13 (23 Ara): boşta kalınca uyutma.**
  - **Ne değişti:** "Uyuyakaldınız mı?" eskiden yalnızca gece (23:30–06:00) soruyordu. Yeni "Gündüz de sor" ayarı açılırsa gündüz de N dakika tuşa basılmayınca sorar, ama ses ya da video çalarken sormaz (`AudioManager.isMusicActive`). Gece eskisi gibi oynatma sırasında da sorar, çünkü amaç video açıkken uyuyakalan kişi. Karar `IdleRule.due` içinde ve 3 birim testi var.
  - **ADB gerekmiyor:** Home yardımcısı çalışıyorsa boşta kalma süresi yardımcının gördüğü son kumanda tuşundan ölçülüyor. Eskiden cihazın kendi ADB'siyle `dumpsys power` okunuyordu; o yol artık yalnızca yardımcı kapalıyken yedek.
  - **Google TV emülatöründe denenenler:**
    - Bekleme 1 dakikaya ve gündüz açığa ayarlandı. 72 sn tuşa basılmayınca uyarı çıktı (log: `asleep check: idle 1 min, night false, playing false`, ekran görüntüsü).
    - uinput ile gerçek bir kumanda tuşu (sol) gönderildi. Uyarı kapandı, sonraki denetim `idle 0 min` dedi.
    - "Gündüz de sor" kapalıyken gündüz denetim hiçbir şey göstermedi.
  - **Denenemeyenler:**
    - Ses çalarken atlama yalnızca birim testiyle doğrulandı; emülatör sessiz (-no-audio) çalışıyor.
    - `adb shell input keyevent` ile gönderilen tuşlar yardımcıya ulaşmıyor, yalnızca gerçek giriş aygıtı tuşları ulaşıyor. Testte bu yüzden uinput kullanıldı.

- **#7, ad kısmı (23 Ara): uygulamayı yeniden adlandırma.**
  - **Nerede:** temaların uygulama rafındaki uzun basma menüsünde ve Tüm uygulamalar menüsünde "Yeniden adlandır".
  - **Nasıl çalışıyor:** ad en çok 40 karakter, tek satır. Boş bırakılırsa ya da uygulamanın kendi adı yazılırsa özel ad silinir. Bütün temaların rafı (`skAppList`) ve Tüm uygulamalar (`scanApps`) aynı adı gösteriyor. Mantık `AppNames` içinde, 4 birim testi var.
  - **Google TV emülatöründe denenenler (Depo teması):**
    - Zapla TV'ye uzun basıldı, "Yeniden adlandır" ile "Dizilerim" yazıldı.
    - Raf "DIZILERIM" gösterdi (ekran görüntüsü); Tüm uygulamalar da "Dizilerim" gösterdi.
    - Tüm uygulamalar'dan boş ad kaydedildi; "Zapla TV" geri geldi (log: `rename com.zapla.tv: (own name)`).
  - **Açık kalanlar:**
    - Uygulamaya özel simge seçme henüz yapılmadı.
  - **Odak notu:** ilk denemede odak Devam kartında kalmıştı. Sebep testti: kaydetmeye `input tap` ile dokunulunca Android dokunma moduna geçiyor ve kutu odak alamıyor (`requestFocus` false; kutu görünür ve odaklanabilir). Aynı adımlar yalnızca kumanda tuşlarıyla yapılınca odak ilk denemede yeniden adlandırılan kutuya döndü (log `focus back on com.zapla.tv (try 1)`, ekran görüntüsü). Kodda değişiklik gerekmedi.

- **#8 (23 Ara): Tüm uygulamalar'da klasörler.**
  - **Klasör oluşturma:** bir uygulamaya basılı tutunca "Klasöre koy…" çıkıyor. Var olan bir klasör ya da "Yeni klasör…" (ad sorulur) seçiliyor.
  - **Görünüm:** klasörler ızgaranın başında duruyor. Kutuda en çok 4 uygulamanın simgesi ve "N uygulama" yazıyor. Klasördeki uygulamalar ızgarada tek başına görünmüyor.
  - **Klasörün içi:** Tamam klasörü açıyor. Başlık "Klasör <ad>" oluyor ve ilk kutu "‹ Geri". Geri tuşu da klasörden çıkıyor ve odak klasör kutusuna dönüyor.
  - **Düzenleme:** içerideki uygulamaya basılı tutunca "Klasörden çıkar". Klasöre basılı tutunca "Yeniden adlandır" ve "Klasörü dağıt" var; dağıtınca uygulamalar kalıyor. Hiçbir işlem uygulamaya ya da veriye dokunmuyor.
  - **Kod:** mantık `Folders` içinde (7 birim testi). Bir uygulama yalnızca tek klasörde olabiliyor, boşalan klasör kendiliğinden siliniyor, aynı ada yeniden adlandırılan iki klasör birleşiyor.
  - **Google TV emülatöründe yalnızca kumanda tuşlarıyla denenenler:**
    - Play Games "Yeni klasör" ile "Google" klasörüne kondu.
    - İkinci bir uygulama var olan klasöre eklendi ("2 apps").
    - Klasör açıldı ve Geri ile çıkıldı; odak klasör kutusuna döndü.
    - Bir uygulama klasörden çıkarıldı.
    - Klasör "Oyunlar" olarak yeniden adlandırıldı.
    - Klasör dağıtıldı ve bütün uygulamalar ızgaraya döndü.
    - Ekran görüntülerinde odaklı kutudaki "‹" oku ve mini simge zemini ilk sürümde görünmüyordu; düzeltildi ve yeniden bakıldı.
  - **Açık kalanlar:** klasörler henüz tema raflarında görünmüyor, yalnızca Tüm uygulamalar'da var.

- **#11 (23 Ara): misafir modu.**
  - **Açma:** kontrol merkezinde "Misafir modu". Ev sahibi PIN'i giriyor ve misafirin kullanacağı uygulamaları seçiyor.
  - **Misafirin gördüğü:** bütün temaların rafında ve Tüm uygulamalar'da yalnızca seçilen uygulamalar var. Ana ekrandaki "Devam et" kartı da yalnızca seçili bir uygulamadansa gösteriliyor.
  - **Kilitli olanlar:** Ayarlar ve diğer uygulamalar PIN istiyor. Çıkış da PIN'le.
  - **Güvenlik ayrıntısı:** başlatırken girilen PIN 10 dakikalık kilit açma süresi bırakmıyor (`Lock.relock`). Çocuk ya da işletme modu açıksa misafir yalnızca o listede de olan uygulamaları açabiliyor.
  - Ev sahibinin hiçbir ayarı ve uygulaması silinmiyor ya da değişmiyor. Kural `Lock.shows` içinde, birim testli.
  - **Google TV emülatöründe yalnızca kumanda tuşlarıyla denenenler:**
    - Zapla TV seçilince raf ve Tüm uygulamalar yalnızca Zapla TV'yi gösterdi.
    - Ayarlar "Ayarlar kilitli" diye PIN istedi.
    - PIN'le çıkışta bütün uygulamalar geri geldi.
    - Yalnızca Play Games seçilince Zapla'dan gelen "Devam et" kartı gizlendi (ekran görüntüsü).
  - **"Devam et" paneli de süzülüyor:** kontrol merkezindeki panel misafir modunda yalnızca seçili uygulamaların kayıtlarını ve izinliyse "Zapla TV'yi aç" düğmesini gösteriyor. Emülatörde ev sahibi görünümünde 3 "Gece Treni" kaydı vardı; yalnızca Play Games'e izin verilen misafirde 0 kayıt vardı ve düğme yoktu.

- **#10 (23 Ara): ana ekranda bildirimler.**
  - **Açma:** isteğe bağlı, varsayılanı kapalı. Ayarlar › Görünüm › "Ana ekranda bildirimler" açılınca kontrol merkezinde "Bildirimler" çıkıyor.
  - **Liste:** diğer uygulamaların güncel bildirimleri en yenisi başta (uygulama, ne zaman, başlık ve metin). Tamam bildirimi açıyor; kilitli uygulama PIN istiyor, misafir modunda yalnızca izinli uygulamaların bildirimleri görünüyor.
  - **Elenenler:** süren, temizlenemeyen, ön plan servisi, grup özeti, medya ve Sedir'in kendi bildirimleri (`NotifRule`, birim testli).
  - **Erişim:** müzik kartının zaten kullandığı bildirim dinleyicisinden (MediaListener) okunuyor. Erişim yoksa nereden verileceği yazıyor ve "Ayarları aç" Google TV'nin Bildirim erişimi ekranını açıyor (emülatörde çözümlendi: `NotificationAccessActivity`).
  - **Gizlilik metni** (TR/EN) buna göre güncellendi: içerik saklanmıyor, TV'den dışarı çıkmıyor.
  - **Google TV emülatöründe denenenler:**
    - Erişim yokken açıklama çıktı.
    - Erişim (yalnızca emülatörde `cmd notification allow_listener`) verilince ilk sürüm "Google Cast çalışıyor" ve "Live TV DVR" durum bildirimlerini de listeledi; temizlenemeyen ve ön plan servisi bildirimleri de elendi.
    - Sonra yalnızca kabuktan gönderilen deneme mesajı göründü ("Ayse — Yarin 8de bulusalim", ekran görüntüsü).
    - Erişim sonra geri alındı.
  - **Denenmeyen:** bildirime Tamam'la açılacak bir uygulamaya ait gerçek bir bildirimle denenmedi (deneme bildiriminin açılacak hedefi yok).

- **#7, simge kısmı (23 Ara): simgeyi değiştirme.**
  - **Nerede:** uzun basma menüsünde (tema rafları) ve Tüm uygulamalar menüsünde "Simgeyi değiştir".
  - **Seçenekler:**
    - kendi simgesi;
    - afişi (uygulamanın varsa);
    - 7 renkten birinde harf rozeti (özel ad varsa onun ilk harfi);
    - başka bir yüklü uygulamanın simgesi. O uygulama kaldırılırsa kendi simgesine dönüyor.
  - **Nasıl bağlandı:** temaların 12 simge noktası, Tüm uygulamalar ve tema simge paketleri (`PackIcons.bindAppIcon`) `AppIcons.icon`'a soruyor. Kullanıcının seçimi tema paketinin simgesinden önce geliyor. 3 birim testi var.
  - **Google TV emülatöründe yalnızca kumanda tuşlarıyla denenenler (Depo):**
    - Zapla TV'ye Play Store simgesi verildi; raf yeni simgeyi gösterdi.
    - Mavi harf rozeti verildi; raf ve Tüm uygulamalar mavi "Z" gösterdi (ekran görüntüleri).
    - "Kendi simgesi" ile geri dönüldü.
  - **Denenmeyen:** simge paketli (Heykel karolu) bir temada ekranda bakılmadı.

- **#8, tema rafları kısmı (23 Ara): klasörü rafa koyma.**
  - **Nasıl:** Tüm uygulamalar'da klasöre uzun basınca "Rafa koy" (rafın başına) ya da "Raftan kaldır".
  - **Rafta:** klasör tek kutu olarak duruyor, simgesi en çok dört uygulamasının simgesinden oluşuyor. İçindeki uygulamalar raftan çekiliyor; Tamam klasörü Tüm uygulamalar içinde açıyor. Uzun basınca taşıma ve "Raftan kaldır (klasör kalır)" var.
  - **Yeniden adlandırma ve dağıtma:** klasör yeniden adlandırılınca raftaki yerini koruyor; dağıtılınca raftan çıkıyor (`Folders.renameOnRow`). Klasör adındaki virgül boşluğa çevriliyor, çünkü raf sırası virgülle saklanıyor. Birim testi var.
  - **Google TV emülatöründe yalnızca kumanda tuşlarıyla denenenler (Depo):**
    - Play Games ve Play Store'lu "Google" klasörü rafa kondu; raf klasör kutusunu gösterdi (ekran görüntüsü).
    - Tamam, Tüm uygulamalar'ı klasörün içinde açtı (odak "Geri" kutusunda).
    - "Raftan kaldır" ile Play Games ve Zapla TV rafa geri geldi.
  - **Not:** Devam et kartı geldiğinde raftaki son uygulama zaten yer açıyor. Emülatörde az uygulama olduğu için klasör rafta iken Zapla TV görünmedi; bu eski davranış.
  - **Denenmeyen:** klasörü yeniden adlandırıp raftaki yerine bakmak (yalnızca birim testi).

- **#9, Jellyfin kısmı (23 Ara): Jellyfin'den izlemeye devam.**
  - **Kurulum:** Ayarlar › Medya sunucusu › "Jellyfin sunucusu" (ör. 192.168.1.20:8096; port yazılmazsa 8096).
  - **Giriş:** Devam et panelinde "Jellyfin'e bağlan" Hızlı Bağlan'ı başlatıyor; TV'de büyük bir kod çıkıyor. Kullanıcı kodu oturumu açık bir telefon ya da bilgisayarda onaylıyor; TV'ye şifre yazılmıyor. Onay 3 saniyede bir yoklanıyor.
  - **Belirteç:** Sedir'in özel ayarlarında duruyor (yedekleme kapalı) ve yalnızca girilen sunucuya gidiyor. Sunucu belirteci reddederse oturum kapanıyor ve panel yeniden bağlanmayı öneriyor.
  - **Raf:** Devam et panelinin başında sunucudaki yarım kalanlar: dizi adı, "S1 · B3 · bölüm adı" ve kalan süre, ilerleme çubuğu ve görsel.
  - **Kartlar:** Tamam Jellyfin uygulamasını açıyor; uygulama yoksa Play Store'dan kurulmasını söylüyor. Panelin altında "Jellyfin bağlantısını kes" var.
  - **Ek düzeltme:** `Thumbs` bir görseli ilk denemede alamazsa bir kez daha deniyor. Sunucunun kapattığı havuzdaki bağlantı ilk isteği düşürüyordu; emülatörde görüldü.
  - **Birim testi:** `JellyfinTest` (adres, süre ve bölüm etiketi).
  - **Google TV emülatöründe, bilgisayardaki sahte bir Jellyfin sunucusuyla denenenler:**
    - Kod büyük göründü (ekran görüntüsü).
    - İkinci yoklamada onaylandı; belirteçle istenen 2 öğe kartlarıyla ve görselleriyle göründü.
    - "Bağlantıyı kes" belirteci sildi ve "bağlan" kartı geri geldi.
  - **Denenmeyenler:**
    - gerçek bir Jellyfin sunucusu (sürüm farkları dahil);
    - Jellyfin uygulaması kurulu değilken çıkan uyarı (ekranda okunamadı);
    - öğeyi doğrudan oynatmak (Jellyfin TV uygulaması öğe bağlantısı almadığı için yalnızca uygulama açılıyor).

- **#12 (23 Ara): widget'lar, panelde.**
  - **Açma:** kontrol merkezinde "Widget'lar". En çok dört widget; "Ekle" yüklü uygulamaların widget'larını listeliyor.
  - **Kullanım:** uzun basma "Widget'ı kaldır", Tamam widget'ın uygulamasını açıyor. Kaldırılan uygulamanın widget'ı listeden kendiliğinden düşüyor (`WidgetIds`, birim testli).
  - **İzin:** Google TV'de Android'in widget izni penceresi yok (`ACTION_APPWIDGET_BIND` için etkinlik bulunamadı, emülatörde görüldü). Bu yüzden Sedir:
    - TV'nin ağ hata ayıklaması açıksa izni bir kez kendine vermeyi öneriyor (`appwidget grantbind`, TV onay sorabilir);
    - değilse bilgisayardan çalıştırılacak tek komutu gösteriyor.
  - **Sedir saat widget'ı:** Sedir artık kendi saat/tarih widget'ını da sunuyor (TextClock, kendini güncellemek için uyanmıyor). Widget gösteren başka ana ekranlarda da kullanılabilir.
  - **Google TV emülatöründe denenenler:**
    - İzinsizken açıklama penceresi çıktı. "İzni ver" emülatörde onaylanmadı; ADB onay penceresi kuralı.
    - İzin emülatörde kabuktan verilince Sedir saat eklendi ve göründü (ekran görüntüsü), uzun basınca kaldırıldı.
    - İzin sonra geri alındı.
  - **Denenmeyenler:**
    - başka uygulamaların widget'ları (emülatörde sağlayıcı yok);
    - widget'ın kendi ayar ekranı;
    - "İzni ver" ile yerel ADB yolu.
  - **Açık:** widget'ları ana ekranın kendisinde (tema raflarında) göstermek.

- **#9, Plex kısmı (23 Ara): Plex'ten izlemeye devam.**
  - **Açma:** Ayarlar › Medya sunucusu › "Plex". Devam et panelinde "Plex'e bağlan" plex.tv/link kodunu büyük gösteriyor; kullanıcı kodu oturumu açık olduğu yerde giriyor, TV'ye şifre yazılmıyor.
  - **Sunucu seçimi:** hesabın kendi sunucusu önce, yerel adresi önce; aracı (relay) bağlantı kullanılmıyor.
  - **Raf:** Devam et panelinde sunucunun "On Deck" listesi (dizi, "S2 · E4 · bölüm", kalan süre, görsel). Tamam Plex uygulamasını açıyor; "Plex bağlantısını kes" belirteçleri siliyor. Sunucu belirteci reddederse oturum kapanıyor.
  - **Belirteçler:** başlıkta gidiyor, bağlantıda ve kayıtta hiç yer almıyor. Hesap belirteci yalnızca plex.tv'ye, sunucu belirteci yalnızca o sunucuya (görseller de; `MediaTokens`, birim testli: başka sunucuya ya da benzer görünen adrese gitmiyor).
  - **Ortak kod ekranı:** Jellyfin ve Plex aynı `codeDialog` penceresini kullanıyor.
  - **Google TV emülatöründe, bilgisayardaki sahte plex.tv ve sunucuyla denenenler** (debug'da `plextv` ile adres değiştirilebiliyor):
    - Kod göründü; ikinci yoklamada bağlandı.
    - Yerel adres seçildi; 2 öğe görselleriyle geldi (ekran görüntüsü). Sahte sunucunun kaydına göre hesap belirteci yalnızca plex.tv yollarına, sunucu belirteci yalnızca sunucuya başlıkta gitti; adreste belirteç yoktu.
    - Bağlantıyı kesmek belirteçleri sildi.
  - **Denenmeyen:** gerçek plex.tv ve gerçek bir Plex sunucusu.

- **#9, Emby kısmı (23 Ara): Emby'den izlemeye devam.**
  - **Kurulum:** Ayarlar › Medya sunucusu › "Emby sunucusu".
  - **Giriş:** Emby'de Hızlı Bağlan olmadığı için "Emby'ye bağlan" bir kez kullanıcı adı ve şifre soruyor. Şifre yalnızca o sunucuya gidiyor ve saklanmıyor; yalnızca dönen belirteç saklanıyor.
  - **Klavye:** "İleri" şifreye geçiyor, "Bitti" bağlanıyor; şifre ipucu da aynı yazı tipinde.
  - **Raf:** Jellyfin ile aynı görünüm (`Emby.resume`, `X-Emby-Authorization`; birim testli). Tamam Emby uygulamasını açıyor, "Emby bağlantısını kes" var.
  - **Google TV emülatöründe denenen:** bilgisayardaki sahte bir Emby sunucusuyla, bu oturumda uydurulan deneme hesabıyla giriş yapıldı; 1 öğe görseliyle geldi (ekran görüntüsü).
  - **Emülatörde bulunan ve düzeltilenler:** ilk sürümde klavye açıkken aşağı ok şifre alanına geçmiyordu; şifre ipucu da tek aralıklı yazı tipine düşüyordu.
  - **Denenmeyen:** gerçek Emby sunucusu.

- **#12, ana ekran kısmı (23 Ara): Stüdyo'da "Widget" katmanı.**
  - **Neden Stüdyo'da:** hazır temaların ortak boş bir bölgesi yok. Widget, yerleşimi kullanıcının belirlediği Stüdyo temalarında yeni bir katman oldu.
  - **Editör:** Göster (varsayılanı kapalı), taşı, X/Y, genişlik ve yükseklik. Katman Widget'lar panelindeki ilk widget'ı gösteriyor, odak almıyor.
  - **Widget yokken:** katmanın yerinde "kontrol merkezi › Widget'lar'dan ekleyin" yazan sessiz bir çerçeve duruyor.
  - **Güncelleme:** widget'lar yalnızca ekran görünürken güncelleniyor (`stopListening` onStop'ta).
  - **Sedir saat widget'ı küçültüldü:** 44/15 sp. 540×260 kutuda tarih satırı kesiliyordu; emülatörde görüldü.
  - **Google TV emülatöründe denenenler** (`studio.widget` açık bir Stüdyo teması debug `importtheme` ile yüklendi):
    - Widget yokken çerçeve göründü.
    - Panelden Sedir saat eklenince ana ekranda temanın verdiği yerde göründü (ekran görüntüleri).
  - **Kumanda denemesi (23 Ara, sonra):** Ayarlar › Sedir Stüdyo › Düzenlenen: Widget › Göster: Açık › Taşı › Kaydet, hepsi kumandayla yapıldı; uygulama yeniden başlayınca widget yerinde.
    - **Bulunan hata:** varsayılan yer (sağ üst) YouTube penceresinin altında kalıyordu.
    - **Düzeltme:** widget ilk açılırken pencereyle çakışmayan ilk boş yere konuyor (`widgetSpot`, birim testi). Pencere kendi köşesini seçerken de widget'ın kutusunu dolu sayıyor.
- **#14 (24 Ara): tanılama bilgisi.** Çökme yakalayıcı son çökmeyi (zaman, sürüm, iş parçacığı, en çok 6000 karakter yığın) uygulamanın kendi klasörüne yazıyor (`Diag.saveCrash`). Ayarlar › Hakkında › "Tanılama bilgisi" satırı son çökmenin tarihini gösteriyor; açınca rapor metin olarak ve telefonla taranacak QR olarak çıkıyor. Raporda sürüm, cihaz modeli, Android sürümü, ekran, bellek, boş alan, tema, Home durumu, son çökme ve Android 11+ için ana işlemin son 5 sonlanma nedeni (düşük bellek, ANR, çökme...) var. Hesap, ağ adı, adres, anahtar ve uygulama listesi yazılmıyor, hiçbir şey gönderilmiyor. QR en çok 800 bayt (çökmenin ilk satırları, satır sınırında kesilir). Emülatörde `am crash` ile denendi: kayıt yazıldı, satırda tarih çıktı, ekran görüntüsündeki QR OpenCV ile okundu (743 bayt). 5 birim testi (`DiagTest`).
- **#15 (24 Ara): parlak fotoğrafı yumuşatma.** Fotoğraf arka plan ekrana gelmeden önce parlaklığı ölçülüyor (64×36 noktada ortalama luma; ortak duvar kâğıtlarında kenar karartmasından önce, temalarda temanın kendi karartmasından sonra). 0,55'in üstünde düzgün bir koyu örtü ekleniyor: (parlaklık − 0,55) × 1,2, en çok 0,45 (`Soften`). Koyu ve orta fotoğraflar, 14 ortak duvar kâğıdı (en parlağı 0,52) ve 19 hazır tema (en parlağı 0,12) hiç değişmiyor. Ayarlar › Görünüm › "Parlak fotoğrafı yumuşat" (varsayılan açık); değişince yalnızca arka plan yeniden çiziliyor. Emülatörde parlaklığı 0,85 olan bir kendi fotoğrafıyla denendi: 0,84 ölçüldü, 0,35 örtü; tarih şeridinin ortalama parlaklığı 0,44 → 0,29, beyaz yazının yaklaşık kontrastı 5,0:1 → 8,7:1 (alt şerit 10,3:1 → 14,0:1). 4 birim testi (`SoftenTest`).
- **#16 (24 Ara): boştayken hareketi durdur.** Ana ekranda 10 dakika tuşa basılmazsa (Ayarlar › Görünüm › "Boştayken hareketi durdur", 0–60 dk, 0: kapalı) tema sahneleri, döngü videosu, gökyüzü, mumlar ve parçacıklar duruyor; ilk tuşta sürüyor. Müzik çalarken (`AudioManager.isMusicActive`) durmuyor. Karar `IdleRule.still` (3 birim testi). Emülatörde, YouTube önizlemesi bittikten sonra ölçüldü (uygulama işlemcisi, `top`, hareketli → durmuş → ilk tuştan sonra): Lazer %12,3 → %0,0 → %12,1; Disko %14,3 → %0,1 → %12,3; Teras %9,6 → %0,6 → %11,6. İki saniye arayla iki ekran görüntüsünde değişen piksel: hareketliyken %0,4–1,8, dururken %0,0–0,03. Ölçerken eski bir hata bulundu ve düzeltildi: Disko sahnesi durdurulunca bir bayrak takılı kalıyordu, başka bir uygulamadan dönünce sahne kalıcı olarak donuyordu (eski sürüm dönüşte %0,1, yeni %12,6).
- **#9, Kodi kısmı (24 Ara): Kodi'den izlemeye devam.** Ayarlar › Medya sunucusu › Kodi adresi (bu TV için 127.0.0.1, port yazılmazsa 8080), kullanıcı (varsayılan kodi) ve şifre. Kodi'nin JSON-RPC web arayüzünden `VideoLibrary.GetMovies` ve `GetEpisodes` (yarım kalanlar, son oynatılan önce) çekiliyor; Devam et panelinde resim, bölüm, ilerleme ve kalan süreyle kart. Karta basınca bu TV'deki Kodi öne geliyor ve `Player.Open` (resume) ile kaldığı yerden oynuyor; başka cihazdaki Kodi'de orada oynuyor. Kodi'de kalıcı anahtar olmadığı için web şifresi uygulamanın kendi ayarlarında saklanıyor, yalnızca o Kodi'ye gidiyor, yedeğe yazılmıyor (`Backup.SECRET`); resimler de aynı girişle yalnızca o sunucudan isteniyor (`MediaTokens.putAuth`). Emülatörde sahte Kodi sunucusuyla denendi: yanlış şifrede "kullanıcı adı ya da şifresi yanlış" notu; doğru şifrede 2 kart (bölüm önce), resimler yüklendi, karta basınca sunucuya `Player.Open {"episodeid": 34}, {"resume": true}` gitti. Gerçek Kodi ile denenmedi. 3 birim testi (`KodiTest`).

- **#18 (25 Ara): Tuş kısayolları.** Ayarlar'ın en üstünde "Tuş kısayolları": kırmızı, yeşil, sarı, mavi tuşlar ve 1–9, ana ekrandayken seçilen uygulamayı açar (0 boş kalır). Uygulama, karosu seçilmiş gibi açılır: çocuk ya da işletme kilidi aynı şekilde PIN sorar. Panel ya da Tüm uygulamalar açıkken tuşlar karışmaz.
  - **Emülatörde, kumanda tuşlarıyla:** Ayarlar'da satıra inip OK › Kırmızı tuş › bir uygulama; satır "1 tuş" oldu. Ana ekranda kırmızı tuş (uinput KEY_RED) uygulamayı açtı; boş bırakılan 3 tuşu hiçbir şey açmadı. Sonra atama Ayarlar'dan "Boş bırak" ile kaldırıldı.
  - **Denenmeyenler:** kilit açıkken PIN sorusu, panel açıkken tuşa basmak, gerçek kumandada renkli tuş (Mi Box kumandasında renkli tuş yok, rakam da yok; Philips kumandasında var).
  - **Test düzeneği notu:** bu emülatör o kadar yavaş ki uinput'un 60 ms'lik basışı 1,06 sn sürüyor ve tuş tekrarı yüzünden Ayarlar'da odak iki satır iniyordu; uygulama hatası değil (`input keyevent` ile her basış bir satır).
