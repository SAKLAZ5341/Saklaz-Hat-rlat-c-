# Saklaz Hatırlatıcı

Notu sana kendisi getiren, telefonla bilgisayarın senkron çalıştığı not uygulaması.

Not yazarken ne zaman hatırlatılacağını seçersin:

- **Eve varınca / İşe girince:** telefon titrer (konum takibi).
- **Bilgisayarı açınca:** bilgisayarda ekrana gelir.
- **Belirli bir saatte:** o saatte telefon titrer, bilgisayarda bildirim çıkar.
- **Hemen:** not hemen etkin olur.

Nota **resim, video ya da PDF** da ekleyebilirsin; dosya diğer cihaza da geçer:

- **Telefonda:** notu açıp "Resim, video ya da PDF ekle"ye bas. Ya da galeride, dosyalarda **Paylaş → Saklaz Hatırlatıcı** de, yeni not açılır.
- **Bilgisayarda:** notta "Dosya ekle"ye bas ya da dosyayı listeye sürükleyip bırak. Telefondan gelen dosyalar kendiliğinden **Belgeler\Saklaz Hatırlatıcı** klasörüne iner.

Dosya başına sınır 500 MB. Cloudflare'in ücretsiz KV alanı toplam 1 GB tutar, büyük videoları işin bitince nottan kaldırırsan yer açılır.

"Tamamlandı" demediğin sürece not her sabah ve akşam (varsayılan 09:00 ve 20:00) yeniden gelir.

## İndir

[Sürümler (Releases)](../../releases) sayfasında:

- **Telefon:** `SaklazHatirlatici-*.apk` dosyasını telefondan indirip aç. "Bilinmeyen uygulamalar" izni isterse ver.
- **Bilgisayar:** `SaklazHatirlatici-Kurulum-*.exe` dosyasını indirip çalıştır. Windows "bilgisayarınızı korudu" derse **Ek bilgi → Yine de çalıştır**.

## İlk ayarlar

**Telefonda:** Ayarlar → evdeyken "Şu anki konumu EV olarak kaydet", işteyken "İŞ olarak kaydet". Konum izninde **Her zaman izin ver** seç. Pil kısıtlamasını kaldır.

**İki cihazda da:** Ayarlar → Sunucu adresi ve Anahtar aynı olmalı.

## Senkron sunucusu (Cloudflare, bir kez)

1. Cloudflare panelinde **Storage & Databases → KV → Create** ile `saklaz-hatirlatici` adında bir alan aç.
2. **Workers & Pages → Create → Hello World** ile `saklaz-hatirlatici` adında bir Worker oluştur, **Deploy**.
3. **Edit code**: içini sil, bu depodaki [`worker/worker.js`](worker/worker.js) dosyasının tamamını yapıştır, **Deploy**.
4. Worker → **Settings → Bindings → Add → KV namespace**: Variable name `NOTES`, alan olarak 1. adımdakini seç.
5. Worker → **Settings → Variables and Secrets → Add**: Type **Secret**, Name `SYNC_KEY`, değer olarak kendi anahtarın.
6. Worker'ın adresini (`https://saklaz-hatirlatici.….workers.dev`) iki uygulamaya da yaz.

## Klasörler

- `android/` telefon uygulaması (Kotlin)
- `windows/` bilgisayar uygulaması (.NET 8, Windows)
- `worker/` senkron sunucusu (Cloudflare Worker + KV)
- `logo/` logo
