<div align="center">

<img src="../banner.webp" alt="SubOverlay Banner" width="360">

# SubOverlay

### Android TV ve Fire TV için sıfır gecikmeli çift dilli kayan altyazı yardımcısı.

Emby, Jellyfin, Kodi, Plex ve Stremio'da çalışır — çevrimiçi altyazı aramayı (FFsubsync otomatik hizalama) ve 14 yapay zeka çeviri motorunu bir araya getirir.
Ücretsiz, açık kaynak, reklamsız, bilgisayarsız kurulum.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · **Türkçe** · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Root Gerekmez` · `Bilgisayar Gerekmez` · `20 Dil`

</div>

## Neden SubOverlay

### 🎬 Sıfır Gecikmeli Çift Dilli Kayan Altyazılar

Sistem oynatma saatini anlık olarak takip eder; **Emby, Jellyfin, Kodi, Plex ve Stremio** genelinde çalışır.

- **Ana ve ikincil altyazılar** 20 dilde desteklenir; üst üste birleşik ya da ekranın üstünde ve altında ayrı ayrı konumlandırılabilir.
- **6 dikey konum**, **4 yazı tipi boyutu** ve kumandayla anlık **altyazı zamanlama ayarı**.
- **Sıfır kaynak israfı**: "Kayan Altyazılar" anahtarını kapattığınızda tüm arka plan servisleri tamamen durur; TV belleğini veya performansını boşa harcamaz.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Altyazılar Nasıl Çalışır (Platform Girişi, Çevrimiçi Arama ve Yapay Zeka Token'ları)

Altyazı bulma ve çeviri süreci şeffaf ve token dostu olacak şekilde tasarlanmıştır:

1. **Medya platformuna giriş yapmadan altyazı görünür mü?**
   **Hayır.** Android'in sistem oynatma verisi yalnızca başlık ve süre bilgisini paylaşır — gömülü altyazı parçalarını, IMDb kimliğini veya bölüm bilgilerini içermez. Kullandığınız platforma (**Emby, Jellyfin, Kodi, Plex veya Stremio**) giriş yaptığınızda SubOverlay gömülü parçaları ve doğru meta verileri okuyabilir; giriş yapılmayan oynatıcılar yok sayılır.

2. **Videoda istediğim ana ve ikincil altyazılar zaten varsa yine de çevrimiçi arama yapılır veya yapay zeka kullanılır mı?**
   **Hayır (varsayılan Otomatik modda).** SubOverlay mevcut metin parçalarını doğrudan sunucunuzdan indirir, 400 ms içinde hizalar ve seçtiğiniz konumda gösterir — **çevrimiçi arama yok, yapay zeka çağrısı yok, sıfır token harcaması**. (Geleneksel Çince seçiliyse ve sunucuda yalnızca Basitleştirilmiş Çince varsa, cihazda ücretsiz olarak anında dönüştürülür.)
   *İstisna*: "Kaynak önceliği" ayarını manuel olarak "Önce çevrimiçi ara" yaparsanız, videoda gömülü altyazı olsa bile önce çevrimiçi arama yapılır.

3. **Otomatik modda altyazı eksikse ne olur?**
   - **Ana altyazı eksikse**: Önce **OpenSubtitles** ve **Xunlei** üzerinde arama yapar. İkincil altyazı da açıksa ve yapay zeka API anahtarı girildiyse, çift dil kaymasını önlemek için çevrimiçi sonucun **FFsubsync** zamanlama hizalamasından (güven ≥ 0,65) geçmesi gerekir; bulunamazsa veya hizalama başarısız olursa mevcut bir metin parçasının **yapay zeka çevirisine** geçer.
   - **Ana altyazı var, ikincil altyazı eksikse**: Ana altyazı sunucudan alınır, ikincil altyazı doğrudan **yapay zeka çevirisiyle** oluşturulur.
   - **Videoda hiç metin altyazı parçası yoksa** (ör. yalnızca PGS görsel altyazı veya hiç altyazı yoksa): Yalnızca çevrimiçi arama yapılır; çevrilecek metin kaynağı olmadığı için yapay zeka çağrılmaz.
   - **7 günlük yerel önbellek**: İndirilen ve yapay zeka ile çevrilen altyazılar TV'de 7 gün boyunca önbellekte tutulur; tekrar izlediğinizde veya kaldığınız yerden devam ettiğinizde yeniden token harcanmaz.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 Yapay Zeka Çeviri Motoru

Kendi API anahtarınızı kullanın ve istediğiniz sağlayıcıya geçin:
**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

Aynı Wi-Fi ağındaki telefonunuzla ekrandaki QR kodu tarayarak API anahtarınızı yapıştırın veya platform girişini tamamlayın — TV kumandasıyla uzun yazılar yazmanıza gerek yok.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Önce Gizlilik ve Güvenlik

- **Donanım destekli yerel şifreleme**: Tüm yapay zeka API anahtarları ve platform oturum belirteçleri **AndroidKeyStore AES-256-GCM** ile yalnızca TV'nizde şifrelenerek saklanır; asla üçüncü taraf sunuculara gönderilmez.
- **Yalnızca yerel ağ QR sayfası**: Telefon yardımcı sayfası yalnızca QR kod ekrandayken rastgele tek kullanımlık bir yerel ağ yolunda açılır ve işlem biter bitmez kapanır.
- **Ultra hafif (~487 KB) ve sıfır üçüncü taraf bağımlılık**: Android 9+ (Android TV / Google TV) ve Fire OS 7+ için yalnızca ~487 KB saf Java APK, açık kaynak, reklamsız, izleme veya analitik yok.

### 🌏 Tam 20 Dil Desteği

Hem TV arayüzü hem de telefondaki QR yardımcı sayfaları 20 dili tam olarak destekler:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, 한국어.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 İlk Kurulum (Bilgisayar Gerekmez)

SubOverlay, oynatıcıların üzerinde senkronize altyazı gösterebilmek için 3 sistem iznine ihtiyaç duyar (**Diğer uygulamaların üzerinde gösterme**, **Bildirim erişimi**, **Kullanım erişimi**); ayrıca GitHub güncellemelerini uygulama içinden yüklemek için isteğe bağlı olarak **Bilinmeyen uygulamaları yükle** izni verilebilir. Hepsi doğrudan TV üzerinden, bilgisayarsız tamamlanır.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Adım 1: "Geliştirici seçenekleri"ni açın

Kumandanın Ana Ekran tuşuna basıp TV Ayarları'na girin:
- **Fire TV**: Ayarlar › My Fire TV (veya Cihaz ve Yazılım) › Hakkında › cihaz adına **7 kez** OK tuşuna basın.
- **Google TV / Android TV**: Ayarlar › Sistem › Hakkında › **Android TV OS derlemesi** üzerine **7 kez** OK tuşuna basın.

### Adım 2: "İzinler ve ADB Kurulumu" bölümünden bir yöntem seçin

- **Doğrudan bağlantı (Fire TV / Android TV)**
  1. Geliştirici seçenekleri içinde **ADB hata ayıklama** veya **Ağ hata ayıklama** seçeneğini açın.
  2. SubOverlay › **İzinler ve ADB Kurulumu** ekranına gidip **Doğrudan bağlantı (Fire TV / Android TV)** seçeneğini seçin.
  3. **Bağlantı isteği (VPN)** çıktığında **Tamam**'a basın (yalnızca tek seferlik ve sadece bu TV'ye bağlanır; bitince otomatik kapanır).
  4. **"USB hata ayıklamaya izin verilsin mi?"** uyarısında **Her zaman izin ver** kutusunu işaretleyip **Tamam**'a basın.

- **Eşleştirme kodu (Google TV / Android 11+)**
  1. Geliştirici seçenekleri içinde **Kablosuz hata ayıklama** seçeneğini açın.
  2. SubOverlay › **İzinler ve ADB Kurulumu** ekranına gidip **Eşleştirme kodu (Google TV / Android 11+)** seçeneğini seçin ve telefonunuzla QR kodu tarayın (adım adım görsel rehber için telefon sayfasının sağ üstündeki **Yardım** düğmesine dokunabilirsiniz).
  3. TV'de **Kablosuz hata ayıklama › Cihazı eşleştirme koduyla eşleştir** bölümüne girin ve 6 haneli kodu telefonunuza yazın — VPN gerekmeden izinler otomatik verilir.

*Hangisini seçeceğinizden emin değil misiniz?* **Kablosuz hata ayıklama**'yı açın: **"Cihazı eşleştirme koduyla eşleştir"** seçeneğini görüyorsanız **Eşleştirme kodu**'nu, görmüyorsanız **Doğrudan bağlantı**'yı seçin.

## Kurulum

1. **APK'yı indirin ve yükleyin**: Bu deponun **Releases** sayfasından `SubOverlay.apk` dosyasını indirin (veya TV'de **Downloader** / `adb install` ile yükleyin).
2. **SubOverlay'ı açın**: Dilinizi seçin, **Doğrudan bağlantı** veya **Eşleştirme kodu** ile izinleri verin, medya platformunuza giriş yapın ve isterseniz yapay zeka API anahtarınızı ekleyin.
3. **İzlemeye başlayın**: Emby, Jellyfin, Kodi, Plex veya Stremio'da herhangi bir videoyu oynatın; kayan altyazılar otomatik olarak görünür.

Sonraki sürümleri TV'de **Hakkında › Güncelleme** menüsünden kontrol edip tek tıkla yükleyebilirsiniz.

<details>
<summary><b>Otomatik yetkilendirme başarısız mı oldu? Bilgisayarla izin verme</b></summary>

<br>

`192.168.1.50` adresini kendi TV'nizin IP adresiyle değiştirin:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

| İzin | Amaç |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Kayan altyazıları video oynatıcının üzerinde çizer |
| Bildirim erişimi (`CaptionService`) | Sıfır gecikmeli senkronizasyon için sistem oynatma saatini okur (bildirim metinlerini asla okumaz) |
| `GET_USAGE_STATS` | Oynatıcının ön planda olup olmadığını algılar ve videodan çıkınca altyazıyı gizler |
| `REQUEST_INSTALL_PACKAGES` | İsteğe bağlı — Hakkında › Güncelleme üzerinden yeni GitHub sürümlerini doğrudan yükler |

</details>

<details>
<summary><b>Kaynaktan derleme</b></summary>

<br>

**JDK 17+** ve **Android SDK** (compileSdk 35, minSdk 28) gerektirir:

```powershell
# kennethlo321/suboverlay deposunu klonladıktan sonra:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ SubOverlay'ı Destekleyin

SubOverlay tamamen ücretsiz, açık kaynak, reklamsız ve izlemesizdir. Oturma odanızda film izlemeyi kolaylaştırdıysa, geliştirme sürecine bir kahve ısmarlayarak destek olabilirsiniz!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Aynı Geliştiriciden Diğer Projeler

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV tarzı buzlu cam Android TV / Fire TV başlatıcısı; reklamsız, bilgisayarsız kurulum.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Aynı cam tasarıma sahip Android TV Bilibili istemcisi.</td>
</tr>
</table>

## Teşekkür ve Lisans

- **[Stickman](https://github.com/MohamedNofal/stickman)** ([MohamedNofal](https://github.com/MohamedNofal) tarafından), MIT Lisansı ([lisans metni](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): yerel ADB istemcisi, kullanıcı alanı TCP yığını ve bilgisayarsız yerel döngü VPN mimarisi.

<div align="center">
<br>
<sub>Emby, Jellyfin, Kodi, Plex, Stremio, Amazon veya Google ile bağlantılı değildir. Tüm ticari markalar ilgili sahiplerine aittir.</sub>
</div>
