https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="SubOverlay afişi" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Android TV, Fire TV, Android telefon ve tabletler için gecikmesiz çift kayan altyazı.

Çift dilli altyazı, FFsubsync hizalamalı çevrimiçi arama ve 20 yapay zekâ çeviri motoru — 41 desteklenen oynatıcıda (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 üçüncü parti istemci ve oturum gerektirmeyen 16 yerel oynatıcı).
Ücretsiz, açık kaynaklı, reklamsız, bilgisayar gerektirmez.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · **Türkçe** · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Telefon / Tablet)` · `Fire OS 7+` · `Root Gerekmez` · `PC Gerekmez` · `46 Altyazı Dili`

</div>

## Nasıl çalışır

Varsayılan **Otomatik** modda SubOverlay altyazıları şu sırayla arar:

1. **Videoda zaten bulunan altyazılar.** İstediğiniz dildeyse SubOverlay doğrudan gösterir; çevrimiçi arama yapmaz, yapay zeka kullanmaz.
2. **Çevrimiçi arama.** İstediğiniz dil yoksa SubOverlay altyazı sitelerinde arar.
3. **Yapay zeka çevirisi.** Çevrimiçi uygun bir şey bulunamazsa, ayarladığınız yapay zeka videoyla gelen altyazıları çevirir.

- **Videoyla uyumlu:** altyazılar oynatıcının üzerinde ayrı bir katmanda durur ve oynatma konumunu izler; duraklatınca veya atlayınca da uyumlu kalır. Videonuz hiç değiştirilmez.
- **Zamanlama:** çevrimiçi altyazılar videodakilerle karşılaştırılır ve eşleşecek şekilde kaydırılır.
- **Yapay zeka çevirisi:** ekrandaki satırdan başlar ve ileriye doğru sürer. Çevrilen satırlar cihazda saklanır; videoyu yeniden izlerken yapay zeka tekrar kullanılmaz.
- **İkinci dil:** videoda yoksa yapay zeka doğrudan çevirir.

## Neden SubOverlay

### 🎬 Gecikmesiz çift yüzen altyazı (41 desteklenen oynatıcı)

**Android TV, Fire TV, Android telefon ve tabletlerde** oynatıcının canlı oynatma saatini takip eder:

- **6 resmi sunucu platformu:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 üçüncü taraf istemci:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Uygulamanız listede yok mu? Platforma giriş yapın ve **Diğer uygulamalar** bölümünden ekleyin.
- **16 diğer oynatıcı (oturum açmadan) + özel seçici:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — ayrıca cihazdaki herhangi bir oynatıcı için **+ Yüklü başka uygulama seç**.
- 46 dilde **ana ve ikincil altyazı**, birlikte veya ayrı (üst ve alt), **6 ekran yüksekliği**, **%50 ile %200 arası boyut**, **12 renk** ve anlık **zamanlama ayarı**.
- **Kendi dosyalarınızdaki altyazılar:** **MKV, WebM, MP4, M4V, MOV** dosyalarının içindeki metin altyazılarını ve videonun yanındaki **SRT, ASS, SSA, VTT** dosyalarını cihazdan veya USB sürücüden okur. Oturum gerektirmeyen oynatıcılarla çalışır ve varsayılan olarak kapalıdır: **Platformlar › Diğer Oynatıcılar** bölümünden açın ve dosya erişimine izin verin.
- **Telefon ve tabletlerde Resim İçinde Resim (PiP) altyazısı:** oynatıcı PiP penceresine küçültüldüğünde de yüzen altyazılar senkronize şekilde görünmeye devam eder.
- **Sıfır kaynak israfı:** **Kayan Altyazılar** kapatıldığında tüm arka plan hizmetleri tamamen durur.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Altyazılar Nasıl Çalışır (Oturumlu vs. Oturumsuz, Çevrimiçi Arama ve Yapay Zeka Jetonları)

Her şey şeffaf olacak ve gereksiz yapay zeka jetonu harcamayacak şekilde tasarlanmıştır:

1. **Bir medya sunucusunda oturum açmam gerekiyor mu?**
   **Şart değil.** SubOverlay iki mod sunar:
   - **Medya Sunucusu API modu** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** ve 19 üçüncü taraf istemci): oturum açmak gömülü metin altyazılarını, IMDb kimliğini ve sezon/bölüm bilgisini okur; hem sıfır jetonlu gömülü altyazıları hem de yapay zeka çevirisini etkinleştirir. Aynı cihazdaki Kodi için adres veya parola gerekmez: Kodi'yi açın, ardından SubOverlay'de **Bağlan** düğmesine basın.
   - **Diğer Oynatıcılar (Oturumsuz) modu** (VLC, mpv, Next Player, Nuvio vb. veya seçtiğiniz herhangi bir uygulama): sunucu oturumu gerekmez — SubOverlay oynatılan başlığı bilinen bir film veya dizi olup olmadığını kontrol etmek için **Cinemeta**'ya gönderir (herhangi bir dildeki başlıklar çalışır; **Wikidata** bunları yalnızca IMDb kimliğiyle doğrular, başlığı asla almaz) ve **yalnızca eşleşme bulunursa** çevrimiçi altyazı veritabanlarında (**OpenSubtitles, Subvault, Podnapisi, Xunlei** ve ayarlandıysa **SubDL / SubSource**) arama yapar. Eşleşmeyen yerel veya kişisel videoların adları başka altyazı sitelerine gönderilmez. Dosyada ihtiyacınız olan altyazılar zaten varsa ad hiç gönderilmez. Yapay zekâ çevirisi gerekirse altyazı metni yalnızca seçtiğiniz yapay zekâ motoruna gönderilir. Video hâlâ tanınamıyorsa ve bir yapay zekâ motoru ayarladıysanız, özgün başlığı bulmak için başlık bu motora gönderilir. Video dosya adları, kamera dosya adları ve 20 dakikadan kısa videolar bunun için asla gönderilmez.

2. **Videoda istediğim ana ve ikincil altyazılar zaten varsa çevrimiçi arama veya yapay zeka kullanılır mı?**
   **Hayır (varsayılan Otomatik modda).** SubOverlay mevcut metin altyazılarını doğrudan sunucudan indirir, ikincil zaman çizelgesini 400 milisaniye içinde hizalar ve gösterir — **çevrimiçi arama yok, yapay zeka çağrısı yok, sıfır jeton**.
   *Kaynak önceliği seçenekleri:* **Önce Çevrimiçi Ara**, gömülü parçalar olsa bile önce çevrimiçi arar; **Önce Yapay Zeka Çevirisi**, gömülü metin parçaları varsa yapay zekâ çevirisini tercih eder, yoksa yine çevrimiçi altyazı arar.

3. **Otomatik modda altyazı eksikse ne olur?**
   - **Ana altyazı eksik:** önce çevrimiçi kaynaklarda arar — anahtarsız: **OpenSubtitles**, **Subvault** (yalnızca diziler), **Podnapisi** ve **Xunlei**; isteğe bağlı ücretsiz anahtar: **SubDL** ve **SubSource**. İkincil altyazı ve bir yapay zekâ motoru etkinse çevrimiçi sonuç **FFsubsync** hizalamasını (güven ≥ 0,65) geçmelidir; aksi hâlde gömülü metin parçasını **yapay zekâ ile çevirir**.
   - **Ana var, ikincil eksik:** gömülü ana altyazı kullanılır, ikincil altyazı **yapay zeka** ile çevrilir.
   - **Hiç gömülü metin parçası yoksa** (ör. yalnızca PGS görsel altyazıları): doğrudan çevrimiçi altyazı arar. Bulunan çevrimiçi altyazı seçtiğiniz dilde değilse ve bir yapay zekâ motoru ayarlıysa SubOverlay bunu **yapay zekâ** ile çevirir (token kullanır).
   - **Özelleştirilebilir yerel önbellek ve ileri sarmada öncelikli çeviri:** indirilen ve çevrilen altyazılar cihazda saklanır (varsayılan **7 gün, 100 MB**; **1–90 gün veya asla silme**, **50 MB – 2 GB** aralığında ayarlanabilir ve **tek dokunuşla temizlenebilir**), böylece tekrar izlerken token harcanmaz; ileri sardığınızda mevcut konumun çevresi hemen öncelikli çevrilir.
   - **Başka bir altyazı mı istiyorsunuz?** Video oynarken **Altyazı Kaynağı › Geçerli Video: Altyazı Seç / Ara** bölümünü açıp kendiniz seçin veya çevrimiçi arayın.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 Yapay Zeka Çeviri Motoru

Kendi API anahtarınızı kullanın — veya API anahtarı olmadan yerel ağınızdaki **Ollama / OpenAI uyumlu** sunucuya bağlanın:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

TV'de aynı Wi-Fi'deki telefonla QR kod tarayarak anahtarları kolayca yapıştırın; telefon ve tablette doğrudan uygulamaya yapıştırın.

Yapay zeka yanıt vermezse SubOverlay, ayarladığınız başka bir yapay zekaya geçebilir. Bu özellik varsayılan olarak kapalıdır: **Yapay Zeka API** bölümünde **Kullanılamadığında başka bir yapay zekaya geç** seçeneğini açın. Altyazı metni bu yapay zekaya da gönderilir ve ücret doğabilir.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Önce Gizlilik ve Güvenlik

- **Şifreli yerel depolama:** tüm API anahtarları ve sunucu belirteçleri **AndroidKeyStore AES-256-GCM** ile cihazda şifrelenir ve hiçbir üçüncü tarafa gönderilmez.
- **Çevrimiçi arama veri bildirimi:** çevrimiçi altyazı aranırken video adı (veya IMDb ID) yukarıdaki altyazı sitelerine gönderilir; **Diğer Oynatıcılar (Oturumsuz)** modu başlığı önce **Cinemeta**'ya (Stremio film/dizi veritabanı) gönderir ve yalnızca eşleşme bulunursa altyazı sitelerinde arama yapar. **Wikidata**, başlığı doğrulamak için IMDb ID'yi alabilir; hâlâ tanınamayan bir başlık da ayarladığınız yapay zekâ motoruna gönderilebilir. **Hesaplarınız, parolalarınız ve API KEY'leriniz bu sitelere asla gönderilmez.**
- **Yalnızca yerel ağ QR sayfaları:** telefon sayfası yalnızca ev ağınızda rastgele tek kullanımlık bir adreste çalışır ve hemen kapanır.
- **Ultra hafif (947 KB) ve sıfır harici kütüphane:** saf Java APK (947 KB), **Android 9+ (Android TV / Google TV / Telefon / Tablet)** ve **Fire OS 7+** desteği, açık kaynaklı, reklamsız, izleyicisiz.

### 🌏 20 Uygulama Dili, 46 Altyazı Dili

Hem uygulama arayüzü hem de telefon QR sayfaları 20 dilde tam yerelleştirilmiştir:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 ve 한국어.

46 altyazı dili arasından seçim yapabilirsiniz. Yukarıdaki 20 dile ek olarak:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 İlk Kurulum (Bilgisayar Gerekmez)

SubOverlay, senkronize altyazı gösterebilmek için 3 izin (**Diğer uygulamaların üzerinde göster**, **Bildirim erişimi**, **Kullanım erişimi**) ve uygulama içi GitHub güncellemeleri için isteğe bağlı **Bilinmeyen uygulamaları yükle** izni ister.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android Telefon ve Tablet (ADB Gerekmez)

Telefon ve tabletlerde geliştirici seçenekleri veya ADB olmadan tüm izinleri doğrudan sistem Ayarlarından verebilirsiniz:
1. **SubOverlay › İzinler ve ADB Kurulumu** bölümünü açın ve her izne dokunarak sistem ayarlarında **SubOverlay** seçeneğini açın (**Diğer uygulamaların üzerinde göster**, **Bildirim erişimi**, **Kullanım erişimi** ve isteğe bağlı **Bilinmeyen uygulamaları yükle**).
2. *(Android 13+ manuel APK kurulumu)* Bir anahtar *"Kısıtlanmış ayar"* uyarısıyla pasifse **Android Ayarları › Uygulamalar › SubOverlay › ⋮ (sağ üst) › Kısıtlanmış ayarlara izin ver** yolunu izleyin ve geri dönüp etkinleştirin.
3. *İpuçları:* sistemin uzun filmlerde SubOverlay'i kapatmaması için aynı sayfada **Arka Planda Çalıştır (Pil Optimizasyonunu Yoksay)** seçeneğine izin verin ve yatay oynatma için yükseklik/boyut ayarı yapın.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (Bilgisayar Gerekmez)

#### Adım 1: Geliştirici seçeneklerini açın

Kumandadan **Ana Sayfa** tuşuna basın ve TV Ayarlarını açın:
- **Fire TV:** Ayarlar › Fire TV'm *(veya Cihaz ve Yazılım)* › Hakkında — cihaz adına **7 kez** tıklayın.
- **Google TV / Android TV:** Ayarlar › Sistem › Hakkında — **Android TV OS derlemesi** üzerine **7 kez** OK basın.

#### Adım 2: İzinler ve ADB Kurulumu'ndan bir yöntem seçin

- **Doğrudan bağlantı (Fire TV / Android TV)**
  1. Geliştirici seçeneklerinde **ADB hata ayıklama** veya **Ağ hata ayıklama** seçeneğini açın.
  2. SubOverlay › **İzinler ve ADB Kurulumu** içinden **Doğrudan bağlantı (Fire TV / Android TV)** seçin.
  3. **Bağlantı isteği (VPN)** çıktığında **Tamam**'a basın (yalnızca bu TV'ye yerel bağlanmak için tek sefer kullanılır ve otomatik kapanır).
  4. "**USB hata ayıklamaya izin verilsin mi?**" ekranında **Her zaman izin ver**'i işaretleyip **Tamam**'a basın.

- **Eşleme kodu (Google TV / Android 11+)**
  1. Geliştirici seçeneklerinde **Kablosuz hata ayıklama** seçeneğini açın.
  2. SubOverlay › **İzinler ve ADB Kurulumu** içinden **Eşleme kodu (Google TV / Android 11+)** seçin ve telefonla QR kodu tarayın *(adım adım rehber için telefon sayfasında **Yardım**'a dokunun)*.
  3. TV'de **Kablosuz hata ayıklama › Cihazı eşleme koduyla eşle** ekranını açıp 6 haneli kodu telefona girin. VPN gerekmez.

*Hangisini seçeceğinizden emin değil misiniz?* **Kablosuz hata ayıklama** menüsünü açın: "**Cihazı eşleme koduyla eşle**" görüyorsanız **Eşleme kodu**, aksi halde **Doğrudan bağlantı** seçin.

## Kurulum

1. **APK'yı yükleyin:** bu deponun **Releases** sayfasından `SubOverlay.apk` dosyasını indirin (TV'de **Downloader** veya `adb install`; telefon/tablette APK'ya doğrudan dokunun).
   - **TV'de:** **Downloader**'ı açın ve **8502416** kodunu girin.
2. **SubOverlay'i açın**, dilinizi seçin, izinleri verin (telefon/tablette doğrudan Ayarlardan; TV'de **Doğrudan bağlantı** veya **Eşleme kodu** ile), platformunuza giriş yapın veya **Diğer Oynatıcılar (Oturumsuz)** modunu açın ve isterseniz bir yapay zeka motoru ayarlayın.
3. **Video oynatın:** desteklenen herhangi bir oynatıcıda video başlattığınızda kayan altyazılar otomatik görünür.

Sonraki güncellemeler doğrudan **Hakkında › Güncellemeler** altından yüklenebilir.

<details>
<summary><b>Otomatik kurulum çalışmadı mı? Bilgisayardan izin verin</b></summary>

<br>

`192.168.1.50` adresini TV'nizin IP adresiyle değiştirin:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| İzin | Amaç |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Medya oynatıcının üzerinde kayan altyazı çizer |
| Bildirim erişimi (`CaptionService`) | Gecikmesiz senkronizasyon için aktif medya oturumu saatini okur (bildirimleri asla okumaz) |
| `GET_USAGE_STATS` | Oynatıcının ön planda olup olmadığını algılar, başka yerde altyazıyı otomatik gizler |
| `REQUEST_INSTALL_PACKAGES` | İsteğe bağlı — **Hakkında › Güncellemeler** üzerinden GitHub sürümlerini doğrudan yükler |
| `cmd deviceidle whitelist` | İsteğe bağlı — SubOverlay'in arka planda çalışmasını sağlar (pil optimizasyonu olmadan) |

</details>

<details>
<summary><b>Kendiniz derleyin</b></summary>

<br>

**JDK 17+** ve **Android SDK** (compileSdk 35, minSdk 28) gerektirir:

```powershell
# kennethlo321/suboverlay deposunu klonlayın, ardından:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ SubOverlay'i Destekleyin

SubOverlay ücretsiz, açık kaynaklı, reklamsız ve izleyicisizdir. Film gecelerinizi güzelleştiriyorsa bir kahveyle geliştirmeyi destekleyebilirsiniz!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Aynı yazarın diğer uygulamaları

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Android TV ve Fire TV için Apple TV tarzı buzlu cam ana ekran, reklamsız ve PC'siz.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Aynı sade cam tasarımında Android TV Bilibili istemcisi.</td>
</tr>
</table>

## Teşekkür ve lisanslar

- **[Stickman](https://github.com/MohamedNofal/stickman)** — [MohamedNofal](https://github.com/MohamedNofal), MIT ([lisans](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): bilgisayarsız izin kurulumunu sağlayan cihaz içi ADB istemcisi, kullanıcı alanı TCP yığını ve loopback VPN tekniği.
- **Logolar**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon veya Google ile bağlantılı değildir. Tüm ticari markalar ilgili sahiplerine aittir.</sub>
</div>
