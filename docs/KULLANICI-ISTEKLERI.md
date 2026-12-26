# Kullanıcının istekleri (önce bunlar)

Kural: Her otonom tur ve her oturum önce bu dosyayı okur. Bir istek ancak **kabul denemelerinin hepsi**,
kullanıcının anlattığı yoldan (kumanda tuşlarıyla, ekranda baştan sona) geçince ve isteği yalnızca
kullanıcının sözlerinden okuyan **ayrı bir denetçi ajan** ekran görüntülerine bakıp "karşılıyor" deyince
kapanır. Kendi yorumumuzu denemek yetmez. Kapanmamış istek varken başka işe geçilmez.

## İ2 · Tam engelli dostu kontrol üssü (24 Ara gecesi) — EMÜLATÖRDE DOĞRULANDI (denetçi 4. tur "karşılıyor"; sonraki eklemeler 7. tur "karşılıyor"); gerçek TalkBack, sesin kulakla duyulması ve Mi Box'ta deneme bekleniyor

Kullanıcının sözleri (24 Ara gecesi, aynen):
> uygulamayı launcherın da ötesine taşımamız gerekiyor. tam bir kontrol üssü. ilk olarak full engelli dostu
> olacak ve engelliler için yenilikçi özellikler inovatif özellikler olacak. bu sayede launcherlar içinde
> engelli uyumu kategorisinde öne geçeriz.

Aynı mesajda: "planındaki tüm bu işleri ve daha fazlasını yap bitir … yarın saat 10'a kadar %100 otonom çalış."

Kabul denemeleri (hepsi gerekli; kumandayla, ekran görüntüsü ve logla):
1. **Görme:** Sedir'in kendi sesli rehberi açılınca, kumandayla gezerken odaktaki öğenin adı Türkçe okunuyor (TalkBack açmadan). Bir tuşla saat, tarih ve hava okunuyor.
2. **TalkBack:** ana ekranda, dock'ta ve ayarlarda odaklanabilen her öğenin okunur bir adı var (taramada adsız öğe 0).
3. **Az görme:** büyük yazı ve yüksek kontrast kipi açılınca yazılar büyüyor, odak çerçevesi kalın ve belirgin; kapatınca eski hâline dönüyor.
4. **Hareket:** tek tuşla tarama kipi: odak kendiliğinden sırayla ilerliyor, OK seçiyor. Tuş yavaşlatma: titreyen elle art arda gelen tekrar basışlar yok sayılıyor.
5. **İşitme:** alarm ve zamanlayıcı ses yerine (ya da sesle birlikte) ekranı yakıp söndürerek ve büyük yazıyla uyarıyor.
6. Hepsi tek bir yerden açılıyor (Ayarlar › Erişilebilirlik) ve ilk açılışta sunuluyor.
7. Ayrı denetçi ajan, kullanıcının sözlerine ve ekran görüntülerine bakıp "karşılıyor" diyor.

### İ2 ilerleme (25 Ara gecesi, emülatörde kumandayla)

- A1 sesli rehber: odak okunuyor (TTS logu "speaking/done"), ana ekranda Geri saati/tarihi/havayı söylüyor. ✓ (emülatör sessiz: ses kulakla duyulmadı, log ile)
- A2 TalkBack adları: 6 temada ana ekran taraması; adsız tek öğe YouTube penceresinin içindeki WebView'dı, gizlendi; pencere artık ne çaldığını söylüyor. Ayarlar ve paneller de tarandı (26 Ara, `scripts/adlar-ekran.py`, uiautomator; docs/olcum/adlar-ekranlar-26ara.tsv): Ayarlar listesi baştan sona kaydırılarak 114 satır, hepsi adlı; Devam et, Widget, Bildirimler, Süreli izleme panelleri adlı. Misafir modunun PIN sorusundaki kutu adsızdı: artık "PIN". Aynı eksik dört metin kutusunda vardı (PIN, Ev adı, medya sayfasındaki ad sorusu, Ayarlar'daki metin soruları); hepsine başlığıyla aynı ipucu verildi. Gerçek TalkBack ile dinlenmedi.
- A3 büyüteç + kalın çerçeve: ekran görüntüsünde ayarlarda ve ana ekranda görünüyor. ✓ (Büyük yazı kipi yok; yerine büyüteç. Denetçiye sorulacak.)
- A4 tarama: odak kendiliğinden ilerliyor, uzun listede de; tarama kendi satırındayken tek OK ile kapatıldı. Tuş yavaşlatma: 3 hızlı basıştan 2'si ve basılı tutma yok sayıldı. ✓
- A5 görsel alarm: deneme alarmında ekran beyaz/kırmızı yanıp söndü, tuş durdurdu. ✓
- A6 tek yer: Ayarlar › Erişilebilirlik (en üstte); ilk açılışta karşılama sesli söylüyor, Sol tuşu rehberi açıyor, "Erişilebilirlik" düğmesi üç anahtar sunuyor. ✓
- Ek (az görme): yeni **Kolay** teması: siyah zemin, Sedir'in en büyük yazıları, iki sırada altı büyük karo, odak sarı karo üstünde siyah yazı. Kontrast: 8 yazı, eşiğin altında 0.
- A2 ek tarama: 9 panel ve müzik sayfası; Işık panelindeki 14 renk noktasına ad verildi; YouTube penceresinin WebView'ı tıklanamaz ve gizli.
- A7 denetçi (1. tur): **"GENEL: kısmen"**. A5 ve A6 karşılıyor; A1–A4 kısmen. Bulduğu hatalar ve yapılanlar:
  - Diyalogda tarama ve rehber duruyordu → 53 diyalog `Access.dialog` ile bağlandı: rehber satırları okuyor, çerçeve seçili satırda, tarama satır satır geziyor, tuş yavaşlatma diyalogda da çalışıyor. ✓ (YouTube penceresi seçeneklerinde ekran görüntüsü ve log)
  - Taramada geri dönülemiyordu → sol üstte taramanın parçası olan bir **Geri** düğmesi; ayrıca taramada OK'a uzun basmak Geri. ✓ (müzik sayfasından uzun OK ile ana ekrana dönüldü; diyalog uzun OK ile kapandı)
  - Odak alamayan öğede tarama takılabiliyordu → o öğe atlanıyor.
  - Uzun listenin sonu: RecyclerView'de 45+ satırlık çalma listesi taraması sona kadar ilerledi (log). Koddaki yanlış yorum düzeltildi.
  - Tuş yavaşlatma uzun basmayı kırıyordu → OK'un uzun basışı geçiyor. ✓ (750 ms'de uzun OK seçenek menüsünü açtı)
  - Konuşma kuyruğu birikebiliyordu → duyuru sürerken yalnız son odak adı bekletiliyor.
  - TalkBack algılaması dokunmatik keşfe bağlıydı → herhangi bir sesli geri bildirim hizmeti de sayılıyor.
  - Bilgi tuşu havayı okumuyordu → ana ekranın son hava satırını okuyor. Geri tuşu artık seçili öğeyi de söylüyor.
  - Flaş fotosensitif kullanıcı için sertti → kehribar/siyah, saniyede bir değişim, kırmızı yok. ✓ (6 karede FFC24D/siyah sırası)
  - Büyük yazı kipi yoktu → **Büyük yazı %100–200**: ayarlar, sayfalar ve diyaloglardaki tüm yazılar; %100'e dönünce eski boyut. ✓ (%150 ayarlar ve diyalog ekran görüntüsü, %100'de diyalog normal)
  - Kolay temasında dock yazıları küçüktü → 24 px kalın beyaz; Kolay'da kalın çerçeve hep açık. ✓
  - Hâlâ denenmedi: gerçek TalkBack, sesin kulakla duyulması, Mi Box (YouTube oynadığı için kurulum ertelendi).
- A7 denetçi (2. tur): **"GENEL: kısmen"**. A1, A5, A6 karşılıyor; A2–A4 kısmen. Bulguları ve yapılanlar:
  - **Yeni hata:** taramada uzun OK, öğenin kendi uzun basma menüsünü de açıyordu → taramada OK ekrana hemen gitmiyor; kısa basış bırakılınca tek OK olarak gönderiliyor, uzun basış yalnız Geri. ✓ (Play Games karosunda uzun OK: menü açılmadı, yalnız "Geri"; kısa OK Zapla TV'yi açtı)
  - Arama panelinden tek tuşla çıkılamıyordu → Geri artık gerçek bir Geri tuşu olarak pencereye gönderiliyor ve arama paneli ana ekranın Geri sırasında. ✓ (se45.png: uzun OK ile arama kapandı)
  - Boş alan okunmuyordu → ipucu okunuyor ("Uygulama, video ya da şarkı", log). ✓
  - Rehber kapatılınca susuyordu → son sözü "Sesli rehber kapalı". ✓ (log, a11y_speak=false)
  - Duyuru süresi konuşma hızını saymıyordu → sayıyor.
  - Büyük yazı, ekranın sonradan değiştirdiği boyu eziyordu → o boy yeni taban oluyor.
  - Diyalogda çerçeve ilk açılışta tüm listeyi sarıyordu: o ekran görüntüsü (dl150s) düzeltmeden önceydi; düzeltmeden sonra ilk açılışta çerçeve seçili satırda (dl3s.png). ✓
  - Ayarlar adsız öğe taraması: 7 sayfa, adsız 0 (ekran kenarında 5–15 px kalan 3 yarım satır dışında; yazıları ekran dışında).
  - Kalan: ekran klavyesi penceresinde tarama çalışmıyor (sistem penceresi); sesli zamanlayıcı yok (uyku zamanlayıcısı TV'yi kapatıyor); gerçek TalkBack, ses, Mi Box denenmedi. **26 Ara:** ekran okuyucu adları ürünün 20 temasının hepsinde tarandı (`scripts/adlar.py`, debug `namecheck`; docs/olcum/adlar-26ara.tsv): 305 öğe, adsız 0 ("43 tema" eski Egemen Home sayısıydı). Tutarsız okunan tümü düğmesi birleştirildi: Heykel/Sinaps "Tümü" → ekran okuyucu "Tüm uygulamalar" der (görünen yazı kısa kaldı), Kokpit/Sinema/Sakin "Tüm Uygulamalar" → "Tüm uygulamalar". Ayarlar ve paneller de tarandı (26 Ara, `scripts/adlar-ekran.py`, uiautomator; docs/olcum/adlar-ekranlar-26ara.tsv): Ayarlar listesi baştan sona kaydırılarak 114 satır, hepsi adlı; Devam et, Widget, Bildirimler, Süreli izleme panelleri adlı. Misafir modunun PIN sorusundaki kutu adsızdı: artık "PIN". Aynı eksik dört metin kutusunda vardı (PIN, Ev adı, medya sayfasındaki ad sorusu, Ayarlar'daki metin soruları); hepsine başlığıyla aynı ipucu verildi. Gerçek TalkBack ile dinlenmedi.
- A7 denetçi (3. tur): **"GENEL: kısmen"**. A1, A2, A3, A5, A6 karşılıyor; A4 kısmen. Bulduğu üç gerileme ve yapılanlar:
  - **Android 13+'ta kodla gönderilen Geri tuşu sayfaya/diyaloğa ulaşmıyordu** (Geri sistem geri çağrısı) → sayfada taramanın Geri'si doğrudan sayfanın onBackPressed'ini çağırıyor; diyalogda önce görünümlere Geri tuşu, alan olmazsa cancel(). ✓ Emülatörde (API 36): Ayarlar uzun OK ile kapandı (SettingsActivity → MainActivity); ana ekranda uzun OK "Ana ekran. Saat…" duyurdu; arama paneli kapandı; diyalog uzun OK ile ve taramanın Geri düğmesine OK ile kapandı (bk.png).
  - **OK basılıyken tarama ilerliyordu** → basışta tarama duruyor, bırakınca 2,5 sn bekliyor. ✓ (1,5 sn basışta "scan:" adımı 0)
  - **Uzun basış eşiği fiilen ~0,5 sn'ydi** → saatle 1 sn; kumanda tekrar gönderse de göndermese de. ✓ (600 ms basış OK sayıldı ve "Müzik seç"i açtı; 1500 ms Geri)
  - Ek bulgu (bu turda): uzun OK bir sayfayı kapatınca bırakış alttaki ekranda OK olarak işleniyordu (Play Store açılmıştı) → basışı görmemiş ekran bırakışı yutuyor. ✓
  - Taramanın Geri düğmesi panel ve diyalog başlıklarını örtüyordu → sol alta taşındı (bk.png).
- A7 denetçi (4. tur, commit e396b74): **"GENEL: karşılıyor"**. A1–A6 hepsi karşılıyor; 3. turun üç gerilemesi kodda ve emülatör kanıtında giderilmiş. Küçük notları da kapatıldı:
  - Pencere odağı basış ortasında giderse (iptal edilmiş bırakış) OK gönderilmiyor.
  - Taramanın Geri düğmesi müzik çekmecesinin sol alttaki düğmesini örtebiliyordu → sağ alta alındı.
- Ek (rakip karşılaştırmasından, docs/RAKIPLER.md "Accessibility"): Fire TV'nin kumandadan ekran okuyucu açma kısayoluna karşılık **her ekranda Geri'ye 3 sn basılı tutmak sesli rehberi açıp kapatıyor** (ilk açılış karşılaması bunu söylüyor). Büyük yazı, hiç ayarlanmadıysa TV'nin sistem yazı boyunu izliyor.
- Ek (denetçinin yenilik listesindeki "sesle komut"): "Sesle ara" sesli komutları anlıyor: saat, hava, neredeyim, rehber aç/kapat, "… aç" (Sedir özelliği ya da uygulama). Yanıt hem söyleniyor hem büyük yazıyla gösteriliyor. Emülatörde debug `voicetest` ile denendi: "saat kaç" → "Saat 23:02" (v5s.png); "alarmı aç" → Alarm paneli; "Zapla TV yi aç" → com.zapla.tv; "rehberi aç/kapat" → a11y_speak true/false; "Marc Anthony" → arama. Gerçek mikrofonla denenmedi (emülatörde mikrofon yok).
- Ek (rakiplere karşı açık "tam ekran büyütme"): **Ekran büyüteci %100–250**. Ekran, seçili öğenin çevresinde büyüyor ve odak ekranda kalıyor. Emülatörde kumandayla: Ayarlar'da %150 (z123.png sol), ana ekranda Play Games çevresinde büyüdü, odak dock'a inince onu izledi (z123.png orta, sağ); %100'e dönünce ekran normal (z4.png).
- 5. denetçi ("kısmen", 25 Ara) bulguları düzeltildi:
  - Geri kısayolunun tek seferlik geri çağrısı, bırakıştan 400 ms sonra kaldırılıyor; sonraki gerçek Geri'yi yutamıyor. Emülatör (API 36): ayarlarda 3,5 sn Geri → ayarlar açık kaldı, "guide shortcut: off", "its Back caught"; 1 sn sonra kısa Geri → ana ekran.
  - Büyük yazı artık sistem yazı boyunu ikinci kez çarpmıyor (Ui.text zaten izliyor); ayar ipucu "TV'nin kendi yazı boyunun üstüne eklenir".
  - Sesli komut yalnız tam kelime kalıplarıyla tetikleniyor. "Sıcak Hava", "Stormy Weather", tek başına "saat", "maç saat kaçta" ve "rehber hacı" artık arama (birim testli). Uygulama yalnız tek ve güçlü eşleşmeyle açılıyor: "TV yi aç" → arama sonuçları. Çift Toast kaldırıldı.
  - Büyüteç pivotu her karede yeniden hesaplanıyor (kaydırma sonrası). Pencere ekran içinde tutuluyor: kenardaki karo bütün; genişse başından hizalanıyor. Tam ekran görünümde büyütme yok.
  - Emülatör kanıtı (%200): Play Games ve Güç bütün (zz.png); ayarlarda 14 satır aşağıda odaklı satır ve yazısı tam (zz4s.png). Birim testi pivotFor.
  - Denenmedi: API 33/34 cihazda Geri DOWN'ın gelip gelmediği (denetçinin B notu); tam ekran oynatıcıda büyüteç.
- 6. denetçi ("kısmen") bulguları düzeltildi:
  - Uygulama seçimi: birebir ad önce ("YouTube'u aç" → YouTube, YouTube Music değil), sonra tek ve güçlü eşleşme. VoiceCommand.pickApp, birim testli.
  - Doğal Türkçe kipler: "saat kaç oldu", "saat kaçtır", "saati söyler misin", "hava bugün nasıl", "sesli rehberi açar mısın", "rehberi açabilir misin", "rehberi kapatır mısın" ve "netflixi açar mısın" (birim testli).
  - "TV rehberi aç" sesli rehberi açmıyor; uygulama/özellik araması oluyor.
  - Büyüteçte geniş satır sığacak kadar büyüyor; sağdaki değer görünüyor.
  - Emülatörde debug voicetest ile "sesli rehberi açar mısın" → açık; "rehberi kapatır mısın" → kapalı; "TV rehberi aç" → OPEN "tv rehber"; "saat kaç oldu" → "Saat 23:28". %200'de ayar satırlarının değerleri görünüyor, ana ekran 2× (zz56.png).
  - Denenmedi: emülatörde YouTube kurulu değil, birebir ad kuralı yalnız birim testiyle; gerçek mikrofon; API 33/34; Mi Box'ta kumandayla deneme.
- 7. denetçi (25 Ara): **"GENEL: karşılıyor"**. Kalan küçük notlar da kapatıldı:
  - "rehber açık mı" artık durumu söylüyor (emülatör: "Sesli rehber kapalı").
  - "acil durum rehberi", "telefon/program rehberi", "rehberi açıklar mısın" ve "on rehber" sesli rehberi açmıyor (birim testli).
  - Başa ya da sona eklenen "lütfen" atılıyor (emülatör: "lütfen alarm aç" → Alarm).
- Ek (yenilik, 25 Ara): **Sesle hatırlatıcı kurmak:** Sesle ara'da tek cümle: "saat 9'da ilacımı hatırlat", "her gün akşam 8 buçukta su içmeyi hatırlat", "10 dakika sonra hatırlat", "saat 5'te annemi aramayı hatırlat". Kurulan hatırlatıcı tam olarak geri söylenir ve ekrana yazılır ("Hatırlatıcı kuruldu: her gün saat 20:30, Su içme zamanı"); yanlış duyulan saat hemen fark edilir. Saat yoksa ya da "yarın" denirse kurmaz, nasıl söyleneceğini anlatır. Gün belirtilmeyen "saat 9" bir kezlik ise sıradaki 9 (09:00 ya da 21:00) olur; "her gün saat 9" sabah 9'dur. Tam saat izni yoksa bunu da söyler.
  - Birim testli (VoiceReminderTest 5 test, 20 cümle). Emülatörde hata ayıklama ekiyle (sesle ara'nın duyduğu metin verilerek): 4 cümle doğru kuruldu, saatsiz cümle yardım verdi; "2 dakika sonra çöpü çıkarmayı hatırlat" 04:28'e kuruldu ve hatırlatma ekranı 04:29:17'de geldi (tam saat izni yokken 1 dk geç). Kendi sözleri harfleriyle korunur ("Çöpü çıkar", "Annemi ara").
  - Denetçi (e5e8d0a) "kısmen": "öğlen 2" gece 02:00'ye kuruluyordu; "yarına", "pazartesi", "haftaya" bugüne kuruluyordu ("yarın denirse kurmaz" iddiası yalnız tam sözcük için doğruydu); "9 15'te" dakikası düşüyordu; "on bir", "kırk beş" yanlış okunuyordu; "her akşam" bir kezlikti; şarkı/film adları aranmıyordu; aynı cümle iki kayıt açıyordu; İngilizce çalışmıyordu.
  - Düzeltildi: öğlen 1–5 → 13–17, akşam 12 → 00:00; gün adları, "yarın…", "haftaya", "gün sonra", "itibaren" kurulmaz, "başka gün sesle kurulmaz" denir; ayrı söylenen dakika ("9 15", "dokuz otuzda") okunur; iki sözcüklü sayılar birleşir; "her sabah/akşam/öğlen/gece" her gündür; iki saat, çeyrek ya da artan bir sayı varsa kurmaz ("kesin anlayamadım"); şarkı/film/klip geçen cümle arama kalır; aynı hatırlatıcı ikinci kez açılmaz ("zaten var"); "remind me at 9 / in 10 minutes" çalışır; "hap" ilaç sayılır; kesme işareti korunur. VoiceReminderTest 8 test. Emülatörde: "öğlen 2'de ilacımı hatırlat" → 14:00; ikinci kez → "zaten var", tek kayıt; "yarına saat 9'da" → kurmadı; "saat 7 ile 8 arası" → kurmadı; "Bana Hatırlat şarkısı" → arama.
  - 2. denetçi (2eb1ba7) "kısmen": "12 am/pm" ters; "hafta içi her sabah" her güne dönüyordu; "öğlen 6" sabah 6'ya kuruluyordu; "10 dakika sonra saat 9'da" saati yok sayıyordu; çok büyük İngilizce sayı çökertebiliyordu; "maçı/dizimi izlemeyi hatırlat" aramaya gidiyordu; kendi sözlerde "Bu", "Karşı", "Da", "An" gibi artıklar kalıyordu.
  - Düzeltildi: 12 pm öğlen, 12 am gece yarısı, "afternoon/in the morning" tanınır; hafta içi/sonu "her gün"den önce gelir (ikisi birden → kurmaz); öğlen 6–11, gece 6–8, "sabah 21" gibi çelişkiler kurulmaz; "… sonra" ile birlikte saat söylenirse kurmaz; sayı uzunluğu sınırlı (çökme yok); arama yalnız şarkı/film/klip/albüm ya da "çal" geçince; artık sözcükler düşer. VoiceReminderTest 9 test. Emülatörde: "hafta içi her sabah 7'de ilaç" → hafta içi 07:00; "saat 8'de maçı izlemeyi hatırlat" → 08:00 "Maçı izle" (emülatör saati 04:4x, sıradaki 8; birim testte 10:00'da söylenince 20:00); "öğlen 6'da" → kurmadı.
  - 3. denetçi (4ab3035) "kısmen": İngilizce birleşik süreler ("in 1 hour and 30 minutes" → 60 dk), "hafta içleri / hafta sonları / haftaiçi", "every weekday", "bir hafta/ay sonra", "hafta sonu hariç" yanlış gün ya da saat kuruyordu; "film izlemeyi hatırlat" aramaya gidiyordu; "water the plants" su içme sayılıyordu; kendi sözlerde artıklar vardı ("artık sözcükler düşer" fazla iddiaydı).
  - Yapısal düzeltme: parça parça yamamak yerine her anlaşılan parça kendi sözcüklerini "okundu" diye işaretliyor; zamanla ilgili bir sözcük okunmadan kalırsa (hafta, sonra, gün, kez, hariç, week, minutes, every…) cümle kurulmuyor. Böylece "günde iki kez", "gün aşırı", "her hafta", "hafta sonu hariç" gibi okunamayanlar tahmin edilmez. Ayrıca: İngilizce "in N hours (and) M minutes / an hour and a half", çoğul ve bitişik hafta içi/sonu, "every weekday / on weekdays", "every afternoon", "günlük", "gece yarısı" okunur; "bir hafta/ay sonra", "sonraki", "next", "in a week" başka gün sayılır; "bugün sabah 9" (geçmişse) kurulmaz; zaman da söylenmişse film/şarkı geçen cümle de hatırlatıcıdır; su içme yalnız "iç/drink" ile. VoiceReminderTest 10 test (yaklaşık 85 cümle). Emülatörde: "hafta içleri saat 8'de ilacımı" → hafta içi 08:00; "bir hafta sonra saat 9'da" → kurmadı (başka gün); "günde iki kez" → kurmadı; "akşam 8'de filmi izlemeyi" → 20:00 "Filmi izle".
  - 4. denetçi (881cc30) "kısmen": olumsuzluk ("hafta sonu değil her gün", "but not on weekends") günleri tersine çeviriyordu; "akşam 1", "tonight at 1" 13:00'e, "öğleden sonra 12" 00:00'a kuruluyordu; "geçe" sadeleşince "gece" sanılıyordu ("saat 9 10 geçe" → 21:10); "eczaneden ilaç almayı" "İlaç zamanı" diye söyleniyordu. Önceki "okunamayanlar tahmin edilmez" sözü olumsuzluk ve bu saatler için fazla iddiaydı.
  - Düzeltildi: olumsuzluk sözcüğü (değil, yok, olmadan, olmasın, ama, fakat, alma, but, not, don't, without, excluding, except…) varsa kurmaz; akşam/tonight 1–4 ve 13–16, öğleden sonra 7–11 kurulmaz, öğleden sonra 12 öğlen 12'dir; "geçe" sadeleştirmeden önce yakalanır ve kurulmaz; "İlaç zamanı" gibi hazır sözler yalnız cümle sadece onu söylüyorsa ("ilacımı almayı"), yoksa kendi sözleri ("Annemin ilacını ver", "Eczaneden ilaç al"); "sabahları / akşamları" her gündür. VoiceReminderTest 11 test. Emülatörde: "hafta sonu değil her gün saat 8'de" → kurmadı; "saat 9 10 geçe" → kurmadı; "annemin ilacını vermeyi" → "Annemin ilacını ver".
  - 5. denetçi (ec731da) "kısmen": 2. turdaki "hafta içi/sonu her günden önce gelir" kuralı yanlıştı; "her gün hafta sonları dahil" yalnız hafta sonuna, "her gün … hafta sonu tatil" de hafta sonuna kuruluyordu. "yemekten yarım saat sonra", "uyandıktan 10 dakika sonra" şimdiden sayılıyordu.
  - Düzeltildi: açıkça "her gün / every day" ile hafta içi ya da sonu birlikte söylenirse kurmaz ("hafta içi her sabah" hafta içidir); bir olaya bağlı süre (-dan/-den, -ince, after/before/when) kurulmaz; gün söylenen hatırlatıcıda sabah/akşam denmeden saat 1–6 kurulmaz ("her gün saat 2" gece mi öğleden sonra mı belli değil); "bu sabah / bu akşam" geçmişse kurulmaz; "sadece, gibi, civarı" söze girmez. VoiceReminderTest 12 test. Emülatörde: "her gün hafta sonları dahil saat 8'de" → kurmadı; "yemekten yarım saat sonra" → kurmadı; "her gün öğleden sonra 2'de ilacımı" → her gün 14:00.
  - 6. denetçi (7ca27f4) "kısmen": önceki düzeltme yalnız sözcüğü sözcüğüne "her gün" için çalışıyordu; "her sabah 8'de hafta sonları dahil / da", "hafta sonları hatırlatma", "weekends too / skip weekends" yine yalnız hafta sonuna kuruluyordu (olumsuzluk listesi de bunları kapsamıyordu: "olumsuzluk varsa kurmaz" bir listeye dayanıyordu). "öğlen yarımda" 12:00'ye kuruluyordu; "onda", "birde" saat sanılıyordu.
  - Yapısal düzeltme (liste yerine izin listesi): hafta içi ya da hafta sonu söylenen cümlede saat sözcükleri, hatırlatma fiili ve ilaç/su/yemek/randevu sözcükleri dışında tek bir sözcük kalırsa kurmaz ("dahil", "da", "tatil", "hatırlatma", "too", "off"…). Ayrıca: "öğlen yarımda" / "12 yarımda" → 12:30; "onda", "birde", "ikide" ancak saat ipucuyla sayı; bir kezlikte sabah/gece denmeden gece saatine (00:00–06:59) düşecek saat kurulmaz ("saat 3'te" öğleden sonra söylenince); "bu hafta (sonu)" kurulmaz. VoiceReminderTest 13 test. Emülatörde: "her sabah 8'de hafta sonları dahil" → kurmadı; "hafta sonları sabah 8'de ilacımı" → hafta sonu 08:00; "öğlen yarımda ilacımı" → 12:30.
  - 7. denetçi (a1d069d) "kısmen": "yarım" her yerde buçuk sayılıyordu, "saat 9'da yarım hap" 09:30'a kuruluyordu (bu committe gelen gerileme); "on mondays" bugüne; tekil "hafta sonu randevum var" her hafta sonuna; "saat 12" öğleden sonra yarın öğlene kuruluyordu; "hatırlatma kurma" kuruyordu. Defterdeki "sıradaki 9" 12 için doğru değildi.
  - Düzeltildi: yalnız çıplak saatten hemen sonra ya da "öğlen"den sonra "yarımda" buçuktur; "yarım hap / bardak / ekmek" doz olarak söze girer ("Yarım hap iç"); İngilizce çoğul gün adları başka gün; tekil "hafta sonu" ancak "her" ile (yoksa kurmaz; "hafta sonları" kurar), "hafta içinde" kurulmaz; bir kezlik "saat 12" öğlen geçmişse kurulmaz; "kurma / ekleme" olumsuzluktur. VoiceReminderTest 14 test. Emülatörde: "akşam 8'de yarım bardak su içmeyi" → 20:00 "Yarım bardak su iç"; "hafta sonu randevum var saat 10'da" → kurmadı; "remind me on mondays at 9" → kurmadı (başka gün).
  - 8. denetçi (39d5cef) "kısmen": commit iddiaları doğru, ama: "9 buçuğa" dakikasız kuruluyordu; bayram, yılbaşı, ay adları, "ayın 15'inde", "ertesi sabah", christmas/birthday bugüne kuruluyordu; "12 midnight" öğlene; "9 thirty" dakikasız; tek kelime "everyday" ve "workdays" bir kezlik; "vazgeçtim / iptal / nevermind / no need" ve "hatırlatır mı?" sorusu kuruluyordu. Önceki turlardaki "okunmayan zaman sözcüğü kalırsa kurmaz" ve "olumsuzluk varsa kurmaz" ifadeleri bu sınıflar için doğru değildi.
  - Düzeltildi: "buçuğa" buçuk; bayram/kandil/yılbaşı/düğün/doğum günü, 12 ay adı, "ayın", "ertesi/öbür/gelecek", İngilizce bayram ve ay adları ve sıra tarihleri başka gün sayılır (kurmaz); "tatil", "midnight", vazgeç/boşver/iptal/hayır/dur/yanlış, "mı/mu" sorusu, no/did/nevermind/cancel kurmaz; okunmayan sayı sözcüğü ("otuza", "ikiye", "thirty", "oh") kurmaz; "everyday" her gün, "workdays" hafta içi. VoiceReminderTest 15 test. Emülatörde: "akşam 9 buçuğa ilacımı" → 21:30; "bayramda saat 9'da" → kurmadı (başka gün); "saat 9'da hatırlat vazgeçtim" → kurmadı.
  - 9. denetçi (99bac25) "kısmen": gerileme yok, yanlış saat yok; ama başka gün kara listesi yine eksikti: "seneye", "kurbanda", "arifede", "Ramazan'da", "on beşinde", "okullar açılınca", "maaş yattığında", "on the fifth", "in may", "new year's eve" bugüne kuruluyordu. 8. turdaki "İngilizce ay adları ve sıra tarihleri" ve "okunmayan sayı sözcüğü kurmaz" ifadeleri bu yüzden fazlaydı (may, fifth, "beşinde" kaçıyordu). Ayrıca "istemiyorum / neyse / forget it" ve "hatırlatacak mısın" kuruyordu.
  - Yapısal düzeltme: okunmamış ve "ne zaman / nerede" eki taşıyan her sözcük (-da/-de/-ta/-te, -ken, -ınca, -dığında…) ve İngilizcede okunmamış "on/in/during/until/after/before/this/next … X" kurmaz; ayrıca seneye, dün, yazın/kışın, kurban, arife, ramazan, oruç, yazıyla sıra sayıları, mevsimler, kısaltılmış gün adları. "istemiyorum, neyse, unut, sakın, forget, scratch, hatırlatacak" kurmaz. Bedeli: sözde yer/zaman bildiren sözcük olan cümleler ("mutfakta", "toplantıda") artık kurulmaz, nasıl söyleneceği anlatılır. VoiceReminderTest 16 test. Emülatörde: "kurbanda saat 9'da" → kurmadı; "emekli maaşı yattığında saat 9'da" → kurmadı; "her gün sabah 8'de ilacımı" → her gün 08:00.
  - 10. denetçi (4118dc4) "kısmen": yanlış saat 0, gerileme 0 (133 değişikliğin hepsi "kuruyordu → kurmuyor"); 40 sıradan Türkçe cümlenin 40'ı doğru. Kalanlar: "kadir/berat… gecesi", "aybaşı", "evvelsi/başka akşam", "yirmisi", "the sixth", "wed/sun/mon", "the night before" bugüne; "hep/sürekli/always" bir kezliğe; "bitene kadar" yok sayılıyordu. Bedel defterde yazandan büyüktü: "unutma diye", "civarında", İngilizcede -te/-de ile biten sözcükler (write, update, chicken) de reddediliyordu (İngilizce sıradan cümlelerde ~%23 ret). 9. turdaki "kısaltılmış gün adları" ve "yazıyla sıra sayıları" ifadeleri eksik kapsıyordu.
  - Düzeltildi: kandil gecelerinin adları, nevruz, hıdrellez, paskalya, aybaşı, evvelsi/öteki/diğer/başka, hep/sürekli/daima/devamlı, bitene/kadar, "yirmisi/on yedisi", sixth…twelfth, first, mon/tue/wed/thu/sun, İngilizcede okunmamış before/after/until/always kurmaz. "-da/-de" ekli sözcük kuralı yalnız Türkçede uygulanır; "unutma diye", "civarında / sularında" artık kurar. Ret cevabı "Saati ya da günü kesin anlayamadım… yalnız saat ve ne yapılacağını söyleyin" oldu. Kalan bilinen bedel: Türkçede yer sözcüğü ("mutfakta", "evde"), İngilizcede okunmamış on/in/this'li nesne ("put on my socks") kurulmaz. VoiceReminderTest 17 test. Emülatörde: "kadir gecesi saat 9'da" → kurmadı; "saat 9'da ilacımı unutma diye" → 09:00 İlaç zamanı; "saat 9'da hep ilacımı" → kurmadı.
  - 11. denetçi (d3dc0e6) "kısmen": yanlış saat 0; Türkçe düzeltmeler çalışıyor; sıradan cümleler Türkçe 38/40, İngilizce 30/30. Ama gerileme: "-da/-de kuralı yalnız Türkçede" değişikliği aynı kalıptaki İngilizce başka gün sözcüklerini de kapattı; "new year's eve", "the fifth", "ramadan", "payday", "sat", "yesterday" yine bugüne kuruluyordu (10. turdaki defter ifadesi bunu yazmıyordu). Ayrıca "yeni yıl", "yıl/sene sonu", "aysonu", "boş ver" (ayrı yazım; 8. turdaki "boşver kurmaz" ifadesi bunun için doğru değildi), "düzenli olarak / yine / bir ara" kuruyordu.
  - Düzeltildi: ek kuralı (yalnız Türkçe) ile başka gün sözcükleri (her dil) ayrı kalıplar oldu; İngilizce başka gün sözcükleri yeniden kurmaz. "yeni yıl, yıl/sene sonu/başı, ay sonu/başı, aysonu, bir ara, boş ver, unutsana, düzenli, tekrar, yine, artık" kurmaz. VoiceReminderTest 18 test. Emülatörde: "remind me the fifth at 9" → kurmadı; "yıl sonu saat 9'da" → kurmadı; "akşam 8'de annemi aramayı" → 20:00.
  - 12. denetçi (049c91c) **"GENEL: karşılıyor"**: akla yatkın bir cümlede yanlış saat ya da gün yok; yeni kurulan cümle 0; anlam ızgarası 264.192 cümlede yanlış 0; fuzz çökme 0; sıradan cümleler Türkçe 38/40, İngilizce 30/30. **Kapandı (25 Ara 09:30).**
  - Bilinen bedeller (ret, yanlış kurma değil): "10 dakika / 1 saat sonra yine (tekrar) hatırlat" kurmaz; "second pill / second dose" kurmaz; yer sözcüğü ("mutfakta", "evde") ve "ocaktan" kurmaz; "hafta sonları … annemi aramayı" kurmaz; "ara ara / regularly / from now on" bir kezlik kurulur (geri okumada "bugün" denir). "İftar vakti saat 7'de" gece söylenirse açıklanmış "sıradaki saat" kuralıyla 07:00'ye kurulur ve öyle geri okunur.
  - Denenmeyen: gerçek mikrofon, gerçek TalkBack, Mi Box'ta sesle kurma (Mi Box'a yalnız kuruldu).
  - **Ek (25 Ara öğleden önce): "10 dakika sonra yine/tekrar hatırlat"** (kapanıştaki bilinen bedellerden biri). Göreli sürede tek bir yine/tekrar/gene "bir kez daha, o kadar sonra" diye okunuyor; ancak cümlede başka yalnız dolgu ve yapılacak iş ("ilacımı", "annemi aramayı") varsa, fiilden sonra dolgu dışında söz yoksa ve "bir daha" yoksa. Denetçi 13 "kısmen" ("yarım dakika" 30 dakika okunuyordu, eskiden beri; "ara ara / sık sık / kalkana dek" bir kezliğe dönüyordu), 14 "kısmen" (fiilden sonra "ısrarla / gelene değin"), 15 "kısmen" (fiilden önce "sıkça / ardı ardına / ha bire"); her biri düzeltildi, sonunda bütün cümleye bakan yapısal kural. **Denetçi 16 "GENEL: karşılıyor"**: 33 dosyada değişen 25 sonucun hepsi "kuruyordu → reddediyor"; yeni kurulmaya başlayan ya da saati değişen cümle 0; ızgara yanlış 0, fuzz çökme 0. "yarım dakika" artık kurulmuyor. VoiceReminderTest 22 test. Kalan zorlama durumlar: "bir daha bir daha" bir kezlik kurulur; "remind me again in 10 minutes" metni "Again". Emülatörde denenmedi (emülatör Zapla oturumundaydı).
  - Sınır: haftanın belli bir günü ("her pazar") sesle kurulamaz, menüden kurulur; "pazar" (market) sözcüğü de gün sayılıp kurulmaz.
  - Denenmedi: gerçek mikrofonla (emülatörde mikrofon yok; tanıyıcının sayıları rakamla mı yazıyla mı verdiği burada ölçülmedi, ikisi de destekleniyor), Mi Box.
- Ek (yenilik, 25 Ara): **Saati sesli söyleyen saat (25 Ara):** Erişilebilirlik › "Saati sesli söyle": kapalı, 30 dk ya da 60 dk. Saat başı "Saat 14", yarımda "Saat 9 buçuk" der; 22:00–08:00 arası susar; bir şey oynarken (müzik akışı etkinse) susar, Sedir'in kendi sesi sayılmaz. Açılışta, güncellemede, Sedir'e dönüşte yeniden kurulur.
  - Birim testli (ChimeTest: sıradaki dilim, gece sessizliği, söz).
  - Emülatörde kumandayla ayarlandı (Kapalı / 30 dk / 60 dk). Gerçek alarm 03:30 dilimi için 03:33'te geldi (tam saat izni yok), gece olduğundan söylemedi ("quiet hours: 3:30"), sıradakini 04:00'e kurdu.
  - İlk sürümün gündüz denemesi (hata ayıklama ekiyle) "13:47 → Saat 14" gibi yuvarlamalar içeriyordu; denetçi bunu yanlış bilgi saydı ("kısmen"), aşağıda düzeltildi. İlk denemede Sedir'in kendi sesi "bir şey oynuyor" sayılıp söylenmemişti; düzeltildi.
  - Denetçi bulguları düzeltildi: alarm kendi diliminin saatini taşıyor ve onu söylüyor (yuvarlama yok, 60 dk ayarında buçuk söylenmez); 10 dk'dan geç gelen alarm hiç konuşmuyor; aynı dilim ikinci kez söylenmiyor; birkaç saniye erken gelen alarm sıradaki dilimi kuruyor; konuşma sesli rehberin cümlesini kesmiyor (sıraya giriyor). Birim testli (ChimeTest 5 test). Emülatörde ekle: "15:00 15:03" → "Saat 15"; "15:00 15:16" → söylenmedi (960 sn geç); "14:30 14:30" → "Saat 14 buçuk"; aynı dilim yine → söylenmedi; "23:00" → söylenmedi.
  - Sınırlar: Sedir'e dönüş, gecikmiş bir alarmı sıradaki dilime kurarsa o dilim söylenmez (kayıp, çift değil). Oynatma denetimi müzik akışına bakıyor: TV yayını ya da HDMI girişi algılanmaz (Mi Box'ta bunlar yok); Sedir'in kendi sesi konuşurken oynatma denetimi atlanır.
  - Gerçek alarm (58a5fe8 sonrası, emülatör): 04:00 dilimi 04:14:45'te geldi; log "not said: late 885 s" (dilim saati alarmla taşındı, 10 dk sınırı ve gece kuralı işledi), sıradaki 04:30'a kuruldu. Tam saat izni olmayan cihazda gecikmenin 10 dk'yı aşabildiği de böylece görüldü: Android 12+ ve izinsizse saat çoğu zaman susar. Ayarın açıklaması artık izin satırını gösteriyor. Mi Box (Android 9) tam saatli alarm kullanır.
  - Denetçi (58a5fe8): **"GENEL: karşılıyor"**. Not: TV yayını ve HDMI girişi olan bir Android TV'de saat yayının üstüne konuşabilir.
  - Denenmedi: gerçek bir video oynarken susması (müzik akışı etkinken atlama dalı yalnız Sedir'in kendi sesiyle tetiklendi); Mi Box'ta gündüz çalması.
  - Aynı turda: "Boştayken hareketi durdur" 0'da "Sınırsız" yazıyordu, artık "Kapalı".
- Geri tutulup hiç bırakılmazsa yakalama yedeği 15 sn'den 60 sn'ye çıkarıldı (9bd8fe0'da yapılmış, burada belgelendi; emülatörde denenmedi).
- Ek (yenilik, 25 Ara): **Konuşan hatırlatıcılar** (Ayarlar › Konuşan hatırlatıcılar). "İlaç zamanı", "Su içme zamanı", "Yemek zamanı", "Randevu var" ya da kendi sözlerin; her gün, hafta içi, hafta sonu ya da bir kez. Saatinde tam ekranda çok büyük yazılıyor ve sesli rehber kapalı olsa da söyleniyor; cevap gelmezse 30 sn arayla 3 kez. Görsel alarm açıksa ekran yanıp sönüyor. Bir tuş kapatıyor.
  - Emülatörde kumandayla: + Yeni hatırlatıcı → "İlaç zamanı" → saat → "Her gün" → listede "03:00 Her gün · İlaç zamanı". Satır › "Şimdi dene" → tam ekran (r5s.png), "say: Hatırlatma: İlaç zamanı"; OK → "Tamam", ayarlara dönüş.
  - Saatinde kendiliğinden: 00:24'e kurulan deneme 00:24:53'te çaldı ve 30 sn sonra yeniden söyledi. Gecikme, emülatörde tam saat alarm izni olmadığı için. Deneme kaydı sonra silindi.
  - Birim testi: RemindersTest, 8 test (her gün, hafta içi/sonu, kapalı, aynı dakika ve geç alarm, önceki dakika tekrar yok, saatlerce geç bırakılır, geç "bir kez" bırakılır, geç her öğe için ayrı).
  - Denenmedi: Mi Box'ta saatinde çalması ve TV uykudayken ekranı açması.
  - Denetçi ("kısmen") bulguları düzeltildi:
    - Aynı dakikadaki ya da alarm geç geldiği için kaçan hatırlatıcılar artık hepsi birlikte gösteriliyor ve söyleniyor (Reminders.due, birim testli). Emülatör: 00:32'ye iki hatırlatıcı → "now: İlaç zamanı/Su içme zamanı", ikisi tek ekranda (rf.png).
    - Ekran açılamasa da hatırlatma alıcıdan hemen söyleniyor.
    - Ses yarının altındaysa 95 sn için yarıya çıkıyor, sonra eski seviyeye dönüyor (emülatör: "volume 4 -> 7").
    - "Kapatmak için bir tuşa basın" (2. denetçiye göre ilk sürümde yalnız "Şimdi dene"de söyleniyordu; düzeltildi, aşağıda).
    - Yanıp sönerken yazı amber üstünde siyah oluyor ve okunuyor (rf3s.png).
    - Hatırlatma açıldığında zaten basılı olan tuşun bırakılışı ekranı kapatmıyor. Emülatör: 3 sn basılı ▼ sırasında açıldı, açık kaldı; yeni bir OK kapattı.
    - Home'da tekrarlar duruyor (o an söylenen cümle bitiyor).
    - Saat ya da saat dilimi değişince yeniden kuruluyor.
    - Bölümde "Tam saatinde hatırlatma izni" satırı var.
    - Boş söz yazılırsa sesli ve yazılı uyarı veriliyor.
    - Denenmedi: Mi Box'ta saatinde çalma. (Saat seçici 25 Ara'da okunan listelerle değişti, aşağıda.)
  - 2. denetçi ("kısmen") bulguları düzeltildi:
    - Bir önceki dakikanın hatırlatıcısı yeniden gösterilmiyor (pencere kurulu dakikadan başlıyor; birim testli). Emülatörde tam saat izniyle 00:48 ve 00:49: loglar 00:48:00.007 "now: 00:48 Birinci" ve 00:49:00.030 "now: 00:49 İkinci", tekrar yok (saniyeler logcat damgasından). İzinsiz denemede alarm 1 dk 17 sn geç geldi, ikisi birlikte gösterildi; bu, beklenen davranış.
    - Kapatma ipucu ilk söyleyişte de var; ekrandaki yazı aynı sözle ("Kapatmak için bir tuşa basın").
    - Ses kısılmışsa (mute) hatırlatmadan sonra yeniden kısılıyor; TV sesi sabitse dokunulmuyor ve loga yazılıyor. Yalnız kodla; cihazda denenmedi.
    - Geç alarm beklerken bir şey yeniden kurarsa (açılış, ayar, saat değişimi) kaçan hatırlatma önce gösteriliyor. Kanıt: 3. turdaki emülatör denemesi bu yoldan geçti (ARMED 10 dk geçmişte, açılışta "Kaçırılan hatırlatma, saat 00:43").
  - 3. denetçi ("kısmen") bulguları düzeltildi:
    - Kaçan hatırlatma en çok 30 dk geç gösteriliyor; daha eskisi bırakılıyor (ilaçta ikinci doz riski). Geç olan "Kaçırılan hatırlatma, saat HH:MM" diye söyleniyor ve yazılıyor. Birim testli: 7 saat kapalı kalan kutuda 13:00 bırakılıyor, 19:50 gösteriliyor. Emülatörde 10 dk önceki ve 2 saat önceki iki hatırlatıcı: yalnız "Kaçırılan hatırlatma, saat 00:43: On dakika önce. Kapatmak için bir tuşa basın." söylendi.
    - Ekran görünmez olunca (Home ya da başka uygulama üstte) tekrar ve yanıp sönme duruyor; görünür olunca sürüyor. Emülatörde: Android ayarları üste açıldı, Geri ile hatırlatma yeniden önde (Reminders$Screen). Home'dan sonra 35 sn'de ikinci söyleyiş yok. Sedir'e dönünce MainActivity (singleTask) ekranı kapattı.
    - Kısılmış seste düzey yeniden yazılmıyor (kısıkken 0 okunuyordu); yalnız yeniden kısılıyor. Cihazda denenmedi.
  - 4. denetçi ("kısmen") bulguları düzeltildi:
    - 30 dk'dan geç kalan "bir kez" hatırlatıcı kapatılıyor, ertesi güne kurulmuyor (expiredOnce, birim testli). Yeniden kurma yolunda emülatörde iki saat önceki "bir kez" kaydı: log "let go (over 30 min late): 1", söylenmedi, sıradaki kurulmadı. 5. denetçi alarmın kendisi 30 dk'dan geç gelirse (Fire yolu) bunun çalışmadığını buldu; ortak letGoStale artık Fire'da da ARMED silinmeden önce çağrılıyor. Fire yolu yalnız kodla; emülatörde alıcı dışarıdan tetiklenemediği için denenmedi.
    - Geç olup olmadığı her hatırlatıcı için ayrı bakılıyor: zamanında olanlar önce, geç olan "(kaçırılan, saat HH:MM)" ekiyle söyleniyor; hepsi geçse başlık "Kaçırılan hatırlatma, saat <ilkinin saati>", saati farklı olan diğerleri kendi saat ekini alıyor. isLate birim testli; karışık durum cihazda denenmedi.
    - Emülatörde Sedir varsayılan ana ekran değil: Home stok ana ekrana gitti. Sedir'in Home olduğu Mi Box'ta Home tuşu yolu denenmedi.
  - 6. denetçi (6726de2): **"GENEL: karşılıyor"**. Hepsi geç ve saatleri farklı durum da cihazda denenmedi.
  - Düzenleme ve okunan saat seçimi (25 Ara):
    - Hatırlatıcı menüsünde "Saatini ve günlerini değiştir" ve "Sözünü değiştir" var. Saati değişen hatırlatıcı açılıyor; yalnız sözü değişen açık ya da kapalı haliyle kalıyor (denetçi bulgusu, düzeltildi).
    - Saat, kadranlı seçici yerine iki büyük listeyle seçiliyor ("Saat 08", sonra "30 geçe", 5 dakikalık adımlar), ardından günler. Düzenlerken listeler mevcut değerden başlıyor.
    - Emülatörde yalnız kumanda tuşlarıyla: yeni hatırlatıcı (İlaç zamanı, 02:00 her gün), sonra 08:30 hafta içi ve "Su içme zamanı" yapıldı; satır "08:30 Hafta içi · Su içme zamanı · Açık", log "next: 08:30 Su içme zamanı".
    - Sesli rehber açıkken listedeki satırları okuyor: "say: Saat 08", "Saat 09", "Saat 10". Liste başlığı ("Saat kaçta?") ayrıca söylenmiyor.
    - Sınır: yeni seçimde dakika 5'in katları. Var olan 08:07 gibi bir dakika listede "07 geçe (şimdiki)" satırı olarak kalıyor ve seçili geliyor (denetçi bulgusu: önceden sessizce 05'e yuvarlanıyordu). Birim testli (minuteChoices). Emülatörde kapalı 08:07 hatırlatıcı: sözü değişince "Kapalı" kaldı; saat düzenlemesinde liste "Saat 08", "07 geçe (şimdiki)", "Her gün" ile başladı, OK'lerle 08:07 kaldı ve açıldı.
    - Kuruldu ya da değişti bilgisi sesli rehber açıksa söyleniyor (önceden yalnız yazı).
    - Tuş yavaşlatma artık hatırlatma ekranında da geçerli: açıkken basılı tutulan (tekrarlayan) tuş ekranı kapatmıyor, kısa basış kapatıyor; kapalıyken her basış kapatıyor. Emülatörde üç durum denendi.
    - Denetçi (630cc7b): **"GENEL: karşılıyor"**. Bildirdiği küçük farklar: tekrar göndermeyen bir kumandada basılı tuşun bırakılışı ekranı kapatır; titremeyle gelen ikinci basış, ilk basış ekranı kapattıktan sonra alttaki ekrana gidebilir.
    - Açık: izin verildikten sonra izin satırı sayfa yenilenene kadar kalıyor.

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
