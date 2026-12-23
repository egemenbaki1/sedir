# Tuş uyumluluk tablosu (ACIKLAR #7)

Sedir'in Home yardımcısı (erişilebilirlik servisi) yalnızca HOME tuşunu tüketiyor; diğer her tuş olduğu gibi geçmeli.
Ölçüm: `scripts/tus-uyum.sh <cihaz> [--enable-helper]` sanal bir kumandayla (uinput) gerçek tuşa basar ve TV'nin ne
yaptığını okur. Oynat/Duraklat, `ZAPLA_TOKEN` ve `ZAPLA_URL` verilince Zapla'da gerçek bir videoda denenir.
Home tuşunun kendisi `scripts/gece-home.sh` ile ölçülür.

| Tarih | Cihaz | Yardımcı | Ses − | Ses + | Sessiz | Geri | Oynat/Duraklat | Home |
|---|---|---|---|---|---|---|---|---|
| 23 Ara 2026 | Emülatör, Google TV 16 | kapalı | ✓ 3→2 | ✓ 2→3 | ✓ | ✓ Ayarlar → Sedir | ✓ oynuyor → durdu → oynuyor | Google TV'ye gider (0/5) |
| 23 Ara 2026 | Emülatör, Google TV 16 | açık | ✓ 3→2 | ✓ 2→3 | ✓ | ✓ Ayarlar → Sedir | ✓ oynuyor → durdu → oynuyor | Sedir (5/5) |

Denenmedi: marka tuşları (Netflix, YouTube, Prime). Bunlar kumandaya özgü tarama kodlarıyla gelir; emülatörde karşılıkları
yok. Gerçek kumandada (Mi Box) elle denenecek. Yardımcının kodu yalnızca `KEYCODE_HOME`'a bakıyor (HomeKey.onKeyEvent),
geri kalan her tuşta `false` döndürüyor.
