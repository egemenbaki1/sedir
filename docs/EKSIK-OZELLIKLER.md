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
| 6 | **Çocuğa şimdi N dakika ver** (süre bitince kilit, PIN uzatır) | LeTa | 🔶 Günlük süre sınırı ve yatma saati var | ⬜ |
| 7 | **Uygulama adı ve simgesi değiştirme** | ATV | 🔶 Tema simge paketleri var, tek uygulama için yok | ⬜ |
| 8 | **Klasörler** | ATV (Projectivy'de en çok istenenlerden) | Yok | ⬜ |
| 9 | **Medya sunucusu rafları** (Jellyfin, Plex, Emby) | LeTa | 🔶 Watch Next paneli var | ⬜ |
| 10 | **Bildirimleri ana ekranda gösterme** | LTvLauncher | Yok | ⬜ |
| 11 | **Misafir modu** (yalnızca seçili uygulamalar, ayarlar kapalı) | LeTa | 🔶 Çocuk ve işletme modu var | ⬜ |
| 12 | **Android widget'ları** | ATV | Yok (TV'de az widget var, cihazların %10'unda çalışmıyor) | ⬜ |
| 13 | **Boşta kalınca uyutma**, oynatma sırasında uyutmama | Projectivy | 🔶 Uyku zamanlayıcı var | ⬜ |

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

