# Sedir Launcher

**1.1 beta** · 19 yerleşik tema, QR kodla tema yükleme ve alt menü. [Değişiklikler](CHANGELOG.md) · [Dağıtım](docs/RELEASE.md)

**Android TV için sakin ve güzel bir ana ekran.** Ücretsiz ve açık kaynak (GPL-3.0). Hesap yok, reklam yok, takip yok.

- **Duvar kâğıdından fazlası: temalar.** Her tema düzeni, renkleri, yazı tipini, arka planı (fotoğraf ya da döngü video) ve kendi alt çubuğunu belirler. Hazır temalar: Heykel, Kokpit, Sinema ve diğerleri. Kendi temanızı [docs/THEME-SPEC.md](docs/THEME-SPEC.md) ile yapın.
- **Her şey TV'de.** Bütün ayarlar TV'nin kendisinde (kontrol merkezi › Ayarlar): tema, duvar kâğıdı, bölümler, ekran parlaklığı, gece modu, "uyuyakaldınız mı?" sorusu, alarmlar ve Tuya akıllı ampul. Çalma listelerini müzik kartından yönetin. Telefon uygulaması ya da web sayfası gerekmez.
- **İş gören bir duvar.** Saat, hava durumu, duvarda YouTube Music çalar, yerel yedek sesli alarmlar (beklemeden uyanma cihaza ve izinlere bağlıdır), uyku zamanlayıcısı, bakım (RAM boşaltma, depolama).
- **[Zapla](https://github.com/egemenbaki1/zapla) ile uyumlu.** Zapla kuruluysa ana ekran onun "izlemeye devam et" rafını (yarım kalan videolar, sıradaki bölümler, afişleriyle) gösterir ve telefondan gönderdiğiniz dizi ve filmlerin kataloğunu açar. Zapla yoksa Sedir tek başına eksiksizdir.

## Kurulum

1. [Sürümler](../../releases/latest) sayfasından `Sedir-Launcher.apk` dosyasını indirip TV'ye kurun (USB bellek ve dosya yöneticisi ya da `adb install`).
2. Ana ekran yapın: Ana ekran tuşuna basıp Sedir'i seçin; sormayan kutularda `adb shell cmd package set-home-activity app.sedir.home/.MainActivity`.
3. Bazı özellikler (uyku, bakım, gece denetimi) TV'nin kendi ağ hata ayıklamasını kullanır; ilk seferde TV'deki *USB hata ayıklamaya izin verilsin mi?* sorusunu onaylayın.
