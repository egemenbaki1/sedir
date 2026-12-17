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

## Adım 0: Kullanıcının yapacağı (yaklaşık 5 dakika)

1. console.cloud.google.com adresinde yeni bir proje aç: "Sedir".
2. API'ler ve Hizmetler › Kitaplık bölümünden "YouTube Data API v3"ü etkinleştir.
3. OAuth izin ekranını ayarla:
   - Tür: Harici.
   - Uygulama adı: Sedir.
   - Destek e-postası: kendi e-postan.
   - Kapsamlara `youtube.readonly` ekle.
   - Test kullanıcılarına kendi Google hesabını ekle.
   - Uygulama "Test" durumunda kalır. En fazla 100 test kullanıcısı olabilir; doğrulama gerekmez ama girişte bir uyarı çıkar.
4. Kimlik bilgileri bölümünde OAuth istemci kimliği oluştur:
   - Tür: "TV ve sınırlı girişli cihazlar".
   - Çıkan **istemci kimliğini** ve **istemci gizli anahtarını** bana ilet. Bunlar repoya yazılmayacak, aşağıya bak.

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
- **İstemci kimliği ve gizli anahtar:** Koda gömülmez.
  - Ayarlarda gizli bir alan olur; yalnızca TV'de girilir.
  - Ya da yerel `local.properties` dosyasından `BuildConfig` alanına okunur. Bu dosya git'e girmez.
  - Herkese açık sürüm için ayrıca karar verilecek.

**Yeni dosya `YouTubeLists.java`, Data API v3 ile:**
- `playlists?part=snippet,contentDetails&mine=true&maxResults=50` sayfa sayfa okunur: başlık, kapak, video sayısı.
- `playlistItems?part=snippet&playlistId=X&maxResults=50` ile bir listenin videoları okunur: videoId, başlık, kapak.
- "Beğendiklerim" (`LL`) sabit bir satır olarak eklenir.
- Sonuçlar 10 dakika önbellekte tutulur. Kota çok rahat: günlük 10.000 birim, bir okuma 1 birim.

**`MediaActivity` yeniden düzenlenir:**
- Kaldırılacaklar: sol taraftaki sekmeler (Sedir seçkisi, Listelerim, + Yeni), "+ Video veya liste kodu" ve "+ Listeye ekle".
- **Giriş yapılmamışsa:** Ekranın ortasında tek bir kart: "YouTube hesabınla giriş yap".
  - Kart; büyük harflerle kodu, `google.com/device` adresini ve bu adresin QR kodunu gösterir. QR kodu üreten sınıf Sedir'de zaten var.
  - Giriş tamamlanınca kart kendiliğinden listelere geçer.
- **Giriş yapılmışsa:**
  - Sol sütunda kullanıcının listeleri kapaklarıyla görünür: YouTube ve YouTube Music listeleri, en üstte Beğendiklerim.
  - Sağda seçilen listenin videoları görünür. OK'a basılınca video ana ekrandaki mini pencerede çalar.
  - Mevcut `HomeTube.play` kullanılır, böylece varsayılan sessiz açılış korunur.
- Üst çubukta "YouTube'da ara" kalır. "Hesap ve giriş" düğmesi "Hesap: ad ·" ifadesine ve "Çıkış yap" seçeneğine dönüşür.
- `TubeShelf` (ana ekrandaki "Listelerim" penceresi) aynı listeleri gösterir. Giriş yoksa bugünkü Sedir seçkisi görünür.
- Mini oynatıcı panelindeki "Listelerim" düğmesi doğrudan bu listeleri açar.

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

- Herkese açık sürümde istemci kimliği nasıl dağıtılacak? Google doğrulaması (hassas kapsam) yaklaşık 2–6 hafta sürer; o zamana kadar özellik yalnızca test kullanıcılarında çalışır.
- YouTube Music'e özel listeler ("Beğenilen müzikler", otomatik mixler) API'de görünmezse, bunları YouTube Music uygulamasında açan bir kısayol eklenecek.
