# Kullanıcının istekleri (önce bunlar)

Kural: Her otonom tur ve her oturum önce bu dosyayı okur. Bir istek ancak **kabul denemelerinin hepsi**,
kullanıcının anlattığı yoldan (kumanda tuşlarıyla, ekranda baştan sona) geçince ve isteği yalnızca
kullanıcının sözlerinden okuyan **ayrı bir denetçi ajan** ekran görüntülerine bakıp "karşılıyor" deyince
kapanır. Kendi yorumumuzu denemek yetmez. Kapanmamış istek varken başka işe geçilmez.

## İ1 · Tek YouTube oynatıcı (24 Ara) — EMÜLATÖRDE DOĞRULANDI, Mi Box'ta kullanıcı denemesi bekleniyor

Kullanıcının sözleri (24 Ara, aynen):
> ekranda mini bir youtube player olacak, video izlenebilecek. durdurulup oynatılabilecek. varsayılan olarak
> sessizde olacak. buradaki müzik seç butonuna tıklayınca login olmamızı isteyecek login olduktan sonra bu
> müzik seç ekranına kaldığı yerden devam edecek. kendi playlistimizi ya da şarkımızı seçebileceğiz. bu kadar

Önceki şikâyetler: "ekranda hem mini player var hem müzik player" · "iki tane player var aynı işi yapması
gereken. sana bunu söyledim ama çözmemişsin. çözdüm diyip başka işe geçiyorsun."

Kabul denemeleri (hepsi gerekli; her biri ekran görüntüsüyle):
1. Ana ekranda tek oynatıcı var: mini YouTube penceresi. Müzik kartı ya da ikinci bir oynatıcı görünmüyor (birkaç temada).
2. Pencere açılınca video oynuyor ve **sessiz** başlıyor.
3. Durdur / oynat çalışıyor.
4. Penceredeki "Müzik seç" tuşu: girişli değilse önce giriş (kod/QR) istiyor.
5. Giriş bitince aynı ekran kendiliğinden müzik seçmeye geçiyor (baştan başlatmadan).
6. Kendi listesi ve listedeki tek şarkı seçilebiliyor; seçilen **o mini pencerede** çalıyor (sayfa kapanıyor, başka oynatıcı başlamıyor).
7. "Oynatıcıyı aç" ya da "Pencereyi aç" ikinci bir oynatıcı göstermiyor.

### İ1 sonucu (24 Ara, akşam)

- 7 kabul testi emülatörde kullanıcının yolunda yapıldı. Pencerenin kendi tuş şeridindeki "Müzik seç"e kumandayla basıldı, gerçek hesabın kendi listesi seçildi ve pencerede sesli çaldı. Giriş yapılmamış hâl yerel sahte Google sunucusuyla denendi: kart → onay → aynı sayfada kendi listeler.
- Bağımsız doğrulayıcı ajan: "GENEL: karşılıyor". A7 yalnız log ve koda dayanıyor.
- Doğrulayıcının bulduğu ve düzeltilenler:
  - Sinaps'ta pencere alt satırı örtüyordu; artık havanın altında.
  - Paneldeki aynı işi yapan iki düğme tek "Müzik seç" oldu.
  - Liste sayfasındaki "Ana ekranda oynat" yalnız işaretliyordu; artık "Listenin tamamını çal" hemen çalıyor.
- Açık kalan küçük kusurlar:
  - ~~Pikap'ta "şimdi çalıyor" süresi pencere çalarken 00:00 görünüyor.~~ 25 Ara gecesi düzeldi: süre pencereyi izliyor (emülatörde 00:20 → 00:26).
  - ~~Kaset/Pikap'ta pencere sahnenin bir kısmının üstünde.~~ 25 Ara gecesi düzeldi: Kaset'te sağ hoparlör, Pikap'ta BPM ile hava arası; dar pencerede 7 tuş da sığıyor. Doğrulayıcı: "GENEL: karşılıyor"; bulduğu Pikap çift odağı, Sinaps boşluğu ve üst kenar payı da düzeltildi.
  - ~~Liste sayfasının sağında boş önizleme kutusu var.~~ 25 Ara gecesi düzeldi: odaktaki liste/şarkının kapağı büyük gösteriliyor.
- Test edilmedi: sesli dinleme (emülatör sessiz) ve gerçek Google hesabından çıkış/giriş. Mi Box'a kurulum ayrıca yazılı.
