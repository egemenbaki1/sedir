# Plan: Mini oynatıcıda kendi YouTube ve YouTube Music listelerim

Hedef: Mini oynatıcının "YouTube sayfası" ekranında kullanıcının kendi YouTube ve YouTube Music listeleri görünsün. Sedir'in seçkisi, yerel listeler ve "+ Yeni" gibi soldaki seçenekler kalksın. "Hesap ve giriş" düğmesi YouTube uygulamasına yönlendirmesin; gerçekten giriş yapsın.

## Neden bu yol

- YouTube uygulamasındaki oturum o uygulamaya aittir. Android başka bir uygulamanın bu oturumu kullanmasına izin vermez.
- Google, TV'de girişi bunun için yapmış: "TV ve sınırlı girişli cihazlar için OAuth 2.0". Bu akış "cihaz kodu" ile çalışır.
- TV'de bir kod görünür. Kullanıcı telefondan google.com/device adresine gidip kodu girer ve izin verir.
- İstenecek izin: `https://www.googleapis.com/auth/youtube.readonly`, yalnızca okuma.
- YouTube Music'te yapılan listeler aynı YouTube hesabındadır, bu yüzden YouTube Data API'de `playlists?mine=true` ile gelirler.
- "Beğenilen videolar" `LL` listesidir. YouTube Music'teki "Beğenilen müzikler" (`LM`) ise API'de gelmeyebilir; denemede bakılacak.
- WebView içinde Google girişi yapmak Google tarafından engellenir, bu yüzden o yol kullanılmayacak.

## Kullanıcı açısından: ne görecek, ne yapmayacak

Kullanıcı (Pro abone dahil) **hiçbir zaman** Google Cloud, proje, anahtar ya da ayar görmez. Tek yaptığı şey:

1. Mini oynatıcıda ya da kurulum sihirbazında "YouTube hesabını bağla"ya basar.
2. TV'de bir QR ve kısa bir kod çıkar ("ABCD-EFGH").
3. Telefonla QR'ı okutur (ya da google.com/device adresine kodu yazar).
4. Kendi Google hesabını seçer ve "İzin ver"e basar.
5. TV kendiliğinden listelere geçer. Toplam süre yaklaşık 20 saniye; telefonda zaten Google oturumu açıktır.

- "Şimdi değil" her zaman seçilebilir. Bağlamayan kullanıcı bugünkü Sedir seçkisini görür.
- Bağlantı kalıcıdır: TV yeniden başlasa da sorulmaz. Ayarlar › YouTube hesabı'ndan tek tuşla çıkış yapılır.
- Ekranda teknik kelime yok: "OAuth", "jeton", "API" geçmez. Hata olursa tek cümle yazar ve "Tekrar dene" düğmesi çıkar.

## Geliştirici (Sedir) tarafı: bir kez, yalnızca bizde

Google Cloud projesini **Sedir açar**, kullanıcı değil. Bütün kullanıcılar aynı istemci kimliğini kullanır ve bu kimlik uygulamanın içine gömülür.

- Google'a göre "TV ve sınırlı girişli cihaz" istemcilerinin gizli anahtarı gerçek bir sır sayılmaz; uygulamaya koymak bu türde olağandır.
- Yine de repoda düz metin durmaz: derlemede `local.properties` dosyasından `BuildConfig` alanına okunur. Böylece GPL kaynağını derleyen biri kendi kimliğini kullanır.

1. console.cloud.google.com adresinde "Sedir" projesi açılır. Bunu Egemen kendi hesabıyla yapar; ben adım adım yönlendiririm.
2. "YouTube Data API v3" etkinleştirilir.
3. OAuth izin ekranı hazırlanır:
   - Tür: Harici.
   - Ad, logo ve alan adı: sedir.brand35.com.
   - Gizlilik politikası ve kullanım koşulları sayfaları: sedir.brand35.com'a eklenir. Bunları ben yazarım.
   - Kapsam: yalnızca `youtube.readonly`.
4. "TV ve sınırlı girişli cihazlar" türünde bir istemci kimliği oluşturulur.
5. **Yayın durumu:**
   - "Test" durumunda yenileme jetonları **7 gün sonra düşer**; kullanıcı her hafta yeniden bağlamak zorunda kalır. Bu yüzden Test durumu yalnızca bizim denememiz için.
   - "Üretim"e alınır ve Google doğrulamasına başvurulur. `youtube.readonly` hassas bir kapsamdır; inceleme birkaç hafta sürer.
   - Başvuru için gerekenler: alan adı doğrulaması (Search Console), gizlilik politikası ve izin akışının kısa bir videosu.
   - Doğrulama bitene kadar: en fazla 100 kullanıcı olabilir ve girişte "Google bu uygulamayı doğrulamadı" uyarısı çıkar.
   - Beta kullanıcıları ve ilk Pro aboneler bu sınırın içinde kalır. Uyarı için TV'de tek cümlelik bir açıklama gösterilir.
6. **Kota:**
   - Proje başına günde 10.000 birim vardır ve bütün kullanıcılar bunu paylaşır.
   - Bir liste okuma 1 birim tutar. Önbellek ile kullanıcı başına günde yaklaşık 10–20 birim harcanır; bu da yaklaşık 500 etkin kullanıcıya yeter.
   - Büyüyünce YouTube API uyum denetimiyle kota artışı istenir.
   - Kota dolarsa kullanıcı son önbelleği görür; hata görmez.
7. YouTube API Hizmetleri koşullarına uyulur: veriler yalnızca TV'de durur ve en fazla 30 gün önbellekte tutulur, sunucuya gitmez. Kullanıcı "çıkış"ta erişimi iptal edebilir.

## Pro ile ilişkisi

- **Önerim:** Hesap bağlamak ücretsiz kalsın. Bu temel bir beklenti; kilitlenirse ürün eksik görünür.
- Pro değeri başka yerde olur: birden çok TV'de aynı hesap, işletme modu, zamanlanmış listeler.
- Karar kullanıcının (Egemen'in). Ödeme kodu yine yok.

## Durum (23 Ara)

- **Yapıldı:**
  - `YouTubeAccount` (cihaz kodu, onay sorgusu, jeton yenileme, çıkış).
  - `YouTubeLists` (Beğendiklerim + kendi listeler, liste videoları, 10 dk önbellek, bağlantı yoksa son yanıt).
  - Yenileme jetonu Android Keystore ile şifreli olarak ayrı `yt` ayar dosyasında tutuluyor; `home` yedeğine hiç girmiyor.
  - İstemci kimliği `local.properties` (`sedir.yt.clientId`, `sedir.yt.secret`) → `BuildConfig`; dosya git'te yok. Kimlik yoksa giriş kapalı, ekran bugünkü gibi.
  - Birim testleri: `YouTubeAccountTest` (4).
- **Ekran yapıldı (MediaActivity):**
  - Sağ üstte "YouTube hesabınla giriş yap". Basınca QR, büyük kod ve "Telefonda onay bekleniyor…" çıkıyor; süresi dolan kodun yerine yenisi geliyor.
  - Girişten sonra sol sütunda Beğendiklerim ve kendi listeler görünüyor; seçkiler, "+ Yeni", "+ Video kodu" ve "+ Listeye ekle" gizleniyor.
  - Listedeki videolar mini pencerede oynuyor; "Ana ekranda oynat" da çalışıyor.
  - "Hesap: ad" düğmesi çıkış yaptırıyor; Google'a iptal isteği gidiyor.
- **Emülatör denemesi (23 Ara):** sahte Google sunucusuyla (debug `ytmock`) yapıldı.
  - Giriş akışı: kod; iki "bekleniyor" yanıtından sonra listeler kendiliğinden geldi.
  - Silinmiş video atlandı.
  - Uygulama yeniden başlayınca giriş kaldı ve jeton yenilendi.
  - Çıkışta iptal isteği gitti, yerel kayıt boşaldı.
  - Jetonlar `home` ayarlarında ve logda yok. `yt` dosyasında şifreli; düz metin yok.
- **Google Cloud kuruldu (23 Ara):** "Sedir" projesi, YouTube Data API v3 açık, izin ekranı (Harici, Test durumunda; kullanıcı test kullanıcısı), "TVs and Limited Input devices" istemcisi. Kimlik ve sır yalnızca `local.properties`'te (gitignore'da), depoda yok.
- **Gerçek Google'la denendi (23 Ara, emülatör):** kod google.com/device'ta onaylandı; ana hesap (marka hesabı değil) seçildi. Sedir kendiliğinden listelere geçti: Beğendiklerim, Health · 13, Pop Global · 13, Chosic playlist · 126 ve diğerleri. Pop Global açıldı, ikinci video mini pencerede oynadı. Logcat'te jeton yok.
- **Not:** Google onayda hesabın YouTube kanallarını (marka hesapları) da sunuyor; listeler o kanaldaysa çıkış yapıp o kanalla giriş yapmak gerekiyor.
- **Kurulum sihirbazı (23 Ara):** Home testinden önce "YouTube hesabını bağla" adımı (yalnızca Google istemcisi olan derlemede; 5 adım). "Bağla" yalnızca giriş kartını açar, bitince ya da "Şimdi değil"de sihirbaza döner; bağlıysa hesap adı ve "Devam". Emülatörde bağlı ve bağlı değilken denendi.
- **Yedek:** hesap ayrı `yt` dosyasında; Sedir yedeği yalnızca `home` ayarlarını alıyor, Android otomatik yedeği kapalı (`allowBackup=false`).
- **Kapak resimleri (23 Ara):** YouTube sayfasında kendi listelerin ve şarkıları solda küçük kapakla; resimler yalnızca YouTube'un görsel sunucularından (ytimg, ggpht, googleusercontent) alınıyor, raftaki resimlerle aynı önbellekte. Beğendiklerim'in kapağı yok, müzik simgesi. Emülatörde gerçek hesapla denendi.
- **Ana ekrandaki Müzik rafı (23 Ara):** girişliyken YouTube penceresinin rafında Sedir seçkilerinden sonra hesabın listeleri sekme olarak çıkıyor; şarkılar sekme ilk açılınca yükleniyor (açılamazsa ya da boşsa düz bir not). Seçilen şarkı mini pencerede çalıyor ve liste ana ekranda kalıyor. Emülatörde gerçek hesapla denendi (Latin listesi açıldı, şarkı pencerede çaldı). Debug: `--ez shelf true` rafı açar.
- **Ayarlar › YouTube hesabı (23 Ara):** kim girişte, OK ile çıkış; giriş yoksa OK YouTube sayfasını açar. Çıkış penceresinde odak "Kapat"ta, yanlışlıkla OK hesabı düşürmüyor (YouTube sayfasındaki pencerede de). Emülatörde denendi; gerçek hesapla çıkış denenmedi (iptal TV'deki girişi de düşürebilir).
- Debug: `--es ytmock real` YouTube sayfasını sahte sunucu olmadan açar.
- **Sırada:**
  - Google Cloud kurulumu: kullanıcının Chrome'unda yapılacak; kullanıcı yalnızca giriş ve onay adımlarında devreye girecek.

## Adım 1: Kod (Sedir, `app.sedir.home`)

**Yeni dosya `YouTubeAccount.java`:**
- `startDevice()`: `https://oauth2.googleapis.com/device/code` adresine POST atar ve `device_code`, `user_code`, `verification_url`, `interval`, `expires_in` döner.
- `poll()`: `https://oauth2.googleapis.com/token` adresine `grant_type=urn:ietf:params:oauth:grant-type:device_code` ile `interval` aralıklarla sorar.
  - `authorization_pending` gelirse beklemeye devam eder; `slow_down` gelirse aralığı 5 saniye uzatır.
  - `access_denied` ya da `expired_token` gelirse işlemi bitirir.
- `token()`: Erişim jetonunun süresi dolduysa `refresh_token` ile yeniler.
- `signOut()`: `https://oauth2.googleapis.com/revoke` adresine istek atar ve jetonları siler.
- **Saklama:** `refresh_token` yalnızca uygulamanın özel deposunda durur.
  - Android Keystore ile şifrelenir.
  - Ayar yedeğine (`Backup.SECRET`) girmez.
  - Ekrana ya da loga yazılmaz.
- **İstemci kimliği ve gizli anahtar:** Sedir'in kendi kimliğidir. Derlemede `local.properties` dosyasından `BuildConfig` alanına okunur; bu dosya git'e girmez. Kullanıcı hiçbir şey girmez.

**Yeni dosya `YouTubeLists.java`, Data API v3 ile:**
- `playlists?part=snippet,contentDetails&mine=true&maxResults=50` sayfa sayfa okunur: başlık, kapak, video sayısı.
- `playlistItems?part=snippet&playlistId=X&maxResults=50` ile bir listenin videoları okunur: videoId, başlık, kapak.
- "Beğendiklerim" (`LL`) sabit bir satır olarak eklenir.
- Sonuçlar 10 dakika önbellekte tutulur. Kota çok rahat: günlük 10.000 birim, bir okuma 1 birim.

**`MediaActivity` yeniden düzenlenir:**
- Kaldırılacaklar: sol taraftaki sekmeler (Sedir seçkisi, Listelerim, + Yeni), "+ Video veya liste kodu" ve "+ Listeye ekle".
- **Giriş yapılmamışsa:** Ekranın ortasında tek bir kart: "YouTube hesabınla giriş yap".
  - Kart; büyük harflerle kodu, `google.com/device` adresini ve bu adresin QR kodunu gösterir. QR kodu üreten sınıf Sedir'de zaten var.
  - Kodun QR'la telefonda kendiliğinden dolması denenecek. Olmazsa telefonda kodu yazmak gerekir; kod 8 harftir.
  - Bekleme sırasında "Telefonda onay bekleniyor…" yazar, kodun süresi dolunca yeni kod kendiliğinden gelir.
  - Giriş tamamlanınca kart kendiliğinden listelere geçer.
- **Giriş yapılmışsa:**
  - Sol sütunda kullanıcının listeleri kapaklarıyla görünür: YouTube ve YouTube Music listeleri, en üstte Beğendiklerim.
  - Sağda seçilen listenin videoları görünür. OK'a basılınca video ana ekrandaki mini pencerede çalar.
  - Mevcut `HomeTube.play` kullanılır, böylece varsayılan sessiz açılış korunur.
- Üst çubukta "YouTube'da ara" kalır. "Hesap ve giriş" düğmesi "Hesap: ad ·" ifadesine ve "Çıkış yap" seçeneğine dönüşür.
- `TubeShelf` (ana ekrandaki "Listelerim" penceresi) aynı listeleri gösterir. Giriş yoksa bugünkü Sedir seçkisi görünür.
- Mini oynatıcı panelindeki "Listelerim" düğmesi doğrudan bu listeleri açar.

**Kurulum sihirbazı:** "YouTube hesabını bağla" adımı eklenir; "Şimdi değil" her zaman seçilebilir.

**Ayarlar › Bölümler:**
- "YouTube hesabı" satırı: bağlıysa hesap adını, değilse "Bağlı değil" yazar. Satıra basınca giriş yapılır ya da çıkış yapılır.

## Adım 2: Test

- Birim testleri:
  - Token yanıtlarının ayrıştırılması (pending / slow_down / denied / expired).
  - Liste ve video JSON'unun ayrıştırılması.
  - Önbellek süresi.
- Mi Box'ta:
  - Kod ekranı çıkıyor mu, telefondan girişten sonra kendiliğinden geçiyor mu?
  - Listeler ve kapaklar geliyor mu, YouTube Music listeleri var mı?
  - Bir liste mini pencerede sessiz çalıyor mu?
  - TV yeniden başlatılınca giriş kalıyor mu? Çıkış yapınca jeton iptal ediliyor mu?
- Gizlilik: Logda jeton görünmemeli. Ayar yedeğinde jeton olmamalı.

## Adım 3: Teslim

- Sürüm: beta18 (versionCode 19). CHANGELOG ve PR #37 açıklaması güncellenir.
- Kurulum yalnızca Sedir öndeyken ve oynatma yokken yapılır. TV'deki tema ve pencere durumu korunur.

## Açık sorular

- Hesap bağlama ücretsiz mi kalsın, Pro'ya mı girsin? Önerim: ücretsiz.
- Google doğrulaması birkaç hafta sürer. O zamana kadar en fazla 100 kullanıcı olur ve girişte bir uyarı çıkar.
- YouTube Music'e özel listeler ("Beğenilen müzikler", otomatik mixler) API'de görünmezse, bunları YouTube Music uygulamasında açan bir kısayol eklenecek.
