# Sedir: isim, kategori ve kurulum kararı

Tarih: 3 Aralık 2026. Rakipler ve kurulum yolları için yapılan web araştırmasına dayanır.

## 1. Ne olarak yayınlanıyor?

**Kategori: launcher, yani TV ana ekranı.** Ürünün çekirdeği, TV açılınca ilk görülen ekran. Oynatıcı ve telefon
uygulaması bu ekranın yardımcıları.

Bu alanda öne çıkan Projectivy Launcher, FLauncher ve Wolf Launcher hepsi adında "Launcher" geçirir. Google TV'nin
reklamlı ana ekranından kaçan kullanıcı tam olarak "Android TV launcher" ya da "Google TV launcher alternative"
diye arar. Mağaza ve GitHub başlığında bu kelime olmazsa Sedir bulunmaz.

| Yer | Görünen ad | Alt başlık / açıklama |
|---|---|---|
| GitHub deposu | `sedir` | Open-source home screen for Android TV & Google TV, with a phone remote. No ads, no account. |
| TV ana ekranı | **Sedir** | Mağaza başlığı: *Sedir Launcher: reklamsız TV ana ekranı* |
| TV oynatıcı | **Sedir Oynatıcı** (EN: Sedir Player) | Telefondan gönderilen videoyu oynatır |
| Telefon | **Sedir Kumanda** (EN: Sedir Remote) | Kumanda, klavye, müzik, ışık, kurulum |

Neden "Sedir TV" değil: TV'deki her uygulama zaten TV'de. "TV" eki bir şey anlatmıyor, telefon uygulamasıyla da
karışıyor. Ana ekran markanın kendisi olduğu için çıplak "Sedir" adı ona ait. Diğer ikisi ne yaptıklarını
söyleyen tek bir kelime alıyor.

**Ana mesaj (TR):** Televizyonunun ana ekranı yeniden senin. Reklam yok, hesap yok, açık kaynak.

**Ana mesaj (EN):** Your TV's home screen, yours again. No ads, no account, open source.

Sedir'in farkı, rakiplerde olmayan üç şey: telefondan tek dokunuşla kurulum, telefonla gelen kumanda ve oynatıcı,
ve Türkçe öncelikli olması. Projectivy kapalı kaynak ve ücretli özellikleri var. FLauncher yalnız bir uygulama
ızgarası.

## 2. Kurulum için ekstra ayar gerekiyor mu?

Evet, cihaza göre değişiyor. Kullanıcıyı en çok yoran adım bu, ürünün en önemli işi de bunu ortadan kaldırmak.

| Cihaz | Ana ekranı değiştirmek | Not |
|---|---|---|
| Eski Android TV (Mi Box S, 2015–2020 Philips/Sony) | Çoğunda Home'a basınca seçim çıkar. Çıkmazsa ADB ile `cmd package set-home-activity` ya da stok launcher'ı (`com.google.android.tvlauncher`) kapatmak gerekir. | Telefon uygulaması bunu ADB ile yapıyor. |
| Google TV (Chromecast GTV, yeni TV'ler) | Seçim hiç çıkmaz. `set-home-activity` "Success" dese bile Home tuşu Google TV'ye gider. Çalışan yol: ADB ile `com.google.android.apps.tv.launcherx` ve `com.google.android.tungsten.setupwraith` paketlerini `pm disable-user --user 0` ile kapatmak. | Sıra çok önemli: önce Sedir kurulur, sonra stok kapatılır. Ters sırada TV açılmaz hale gelebilir. Geri almak için `pm enable`. |
| Erişilebilirlik ile Home tuşunu yakalamak (Projectivy yolu) | ADB gerektirmez | 2026 Google TV güncellemelerinin bu yolu kapattığına dair raporlar var. Güvenilir değil. |

Kurulumdan sonra istenen izinler:
- Bildirim erişimi (müzik kartı)
- Diğer uygulamaların üzerinde gösterme (oynatıcı)
- Kablosuz hata ayıklama (bakım, Chromecast aç/kapa)

Bunların hepsi isteğe bağlı. Ana ekran izinsiz de çalışır.

**Karar:** Telefon uygulamasındaki *TV'ye kur* akışı Google TV'yi tanıyıp `launcherx` ve `setupwraith`
paketlerini kapatabilmeli. Bunu kullanıcı onayıyla ve görünür bir *Geri al* düğmesiyle yapmalı. Şu an yalnız
`set-home-activity` var, o da Google TV'de yetmiyor. Bu, yayından önceki en önemli eksik.

## 3. Yayından önce temizlik

- Temalar ve duvar kâğıtları: ana ekranda *Ana ekranı düzenle › Temaları ayıkla* ve *Duvar kâğıtlarını
  ayıkla* ekranlarında tek tek "Kalsın" ya da "Silinsin" seçilir. Liste TV'de
  `Android/data/<paket>/files/ayiklama.txt` dosyasına yazılır. Yayın sürümünden yalnız "Kalsın" denenler
  çıkarılmadan kalır, diğerleri koddan ve `assets/walls` klasöründen silinir.
- Kullanıcının kendine göre özelleştirmesi: kalan temalar, kendi fotoğrafını duvar kâğıdı yapma, bölümleri
  aç/kapa ve telefondan tüm ayarlar.

## Kaynaklar

- [Android Authority: Projectivy, Google TV override'ı](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)
- [Android Authority: Google TV güncellemesi override'ı engelliyor](https://www.androidauthority.com/google-tv-update-blocks-projectivy-override-3649445)
- [Gadget Hacks: Projectivy kurulum rehberi](https://android.gadgethacks.com/how-to/best-google-tv-launcher-replacement-projectivy-setup-guide/)
- [Google TV launcher'ı root'suz değiştirmek (Kasım 2026)](https://mustafa.net/2026/11/01/replace-google-tv-launcher-without-root/)
- [freya.cat: Google TV'de launcherx ve setupwraith](https://freya.cat/blog/post/2025-03-11)
- [FLauncher (GitHub)](https://github.com/svrooij/flauncher), [XDA: FLauncher](https://www.xda-developers.com/flauncher-android-tv/)
