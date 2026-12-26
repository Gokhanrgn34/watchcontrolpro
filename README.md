# Watch Control Pro
Galaxy Watch 6 (Wear OS) + Android telefon.

## İndir
En son sürüm: https://github.com/Gokhanrgn34/watchcontrolpro/releases/latest
- `WatchControlPro-telefon.apk` — telefona
- `WatchControlPro-saat.apk` — saate

## Saate kurulum
1. Saat: Ayarlar → Saat hakkında → Yazılım bilgisi → Yazılım sürümüne 7 kez dokun.
2. Ayarlar → Geliştirici seçenekleri → ADB hata ayıklama ve Kablosuz hata ayıklama: açık.
3. Telefondaki bir Wear OS APK yükleyici uygulamasıyla (ör. GeminiMan WearOS Manager) ya da bilgisayardan:
   `adb pair IP:PORT`, `adb connect IP:PORT`, `adb install WatchControlPro-saat.apk`

## İlk kullanım
Telefonda Güvenlik → istediğiniz uzaktan özellikleri açın → Korumayı aç.
Xiaomi/Redmi: Pil tasarrufu "Kısıtlama yok", Otomatik başlatma açık.

## Sınırlar
- Uzaktan komutlar saat telefonla Wear OS üzerinden bağlıyken çalışır (Bluetooth veya Wi-Fi). Ayrı bir sunucu yoktur.
- Telefon yeniden başlarsa koruma modunu elle açmanız gerekir.
- Rota kaydı uygulama açıkken yapılır.
- İmza anahtarı `signing/` içinde depoda durur (güncellemeler aynı imzayla kurulsun diye). Depo herkese açık olduğu
  sürece APK'yı yalnızca bu deponun Releases sayfasından indirin.

## Derleme
GitHub Actions her `main` gönderiminde derler. Yerelde: `gradle :mobile:assembleRelease :wear:assembleRelease` (JDK 17, Android SDK 34).
