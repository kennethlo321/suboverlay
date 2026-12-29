<div align="center">

<img src="../banner.webp" alt="SubOverlay banner" width="360">

# SubOverlay

### Dubbele zwevende ondertitels zonder vertraging voor Android TV & Fire TV.

Tweetalige ondertitels, online zoeken met FFsubsync-synchronisatie en 14 AI-vertaalengines — voor Emby, Jellyfin, Kodi, Plex en Stremio.
Gratis, open-source, geen reclame, geen computer nodig.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · **Nederlands** · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Geen root` · `Geen computer nodig` · `20 talen`

</div>

## Waarom SubOverlay

### 🎬 Dubbele zwevende ondertitels zonder vertraging

Volgt de live afspeelklok van **Emby, Jellyfin, Kodi, Plex en Stremio**.

- **Hoofd- en tweede ondertitel** in 20 talen — samen of apart (boven en onder).
- **6 schermhoogtes**, **4 lettergroottes** en directe **tijdcorrectie** met je afstandsbediening.
- **Geen verspilling van systeembronnen:** zet **Zwevende ondertitels** uit om alle achtergrondservices direct te stoppen.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Hoe ondertitels werken (Inloggen, Online zoeken & AI-tokens)

1. **Moet ik inloggen bij een mediaplatform?**
   **Ja.** Android deelt alleen titel en duur — geen ingesloten ondertitelsporen, IMDb-ID's of afleveringen. Door in te loggen bij **Emby, Jellyfin, Kodi, Plex of Stremio** kan SubOverlay sporen en exacte metadata ophalen. Niet-ingelogde spelers worden genegeerd.

2. **De video heeft al mijn hoofd- en tweede ondertitel — wordt er online gezocht of AI gebruikt?**
   **Nee (in de standaardmodus Automatisch).** Bestaande tekstsporen worden direct van je server gedownload, binnen 400 ms uitgelijnd en getoond — **geen online zoekopdracht, geen AI, 0 tokens**.
   *Uitzondering:* als je **Bronprioriteit** handmatig op **Eerst online zoeken** zet.

3. **Wat gebeurt er in modus Automatisch als ondertitels ontbreken?**
   - **Hoofdondertitel ontbreekt:** zoekt eerst op **OpenSubtitles** en **Xunlei**. Bij actieve tweede ondertitel + AI-sleutel moet het resultaat slagen voor **FFsubsync** (betrouwbaarheid ≥ 0,65); anders vertaalt **AI** een ingesloten tekstspoor.
   - **Hoofdondertitel aanwezig, tweede ontbreekt:** gebruikt het ingesloten hoofdspoor en vertaalt het tweede met **AI**.
   - **Geen enkel tekstspoor aanwezig** (bijv. alleen PGS-afbeeldingen): zoekt direct online zonder AI.
   - **7 dagen lokale cache:** gedownloade en vertaalde ondertitels blijven 7 dagen op je tv bewaard.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 AI-vertaalengines

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacy & Beveiliging

- **Lokale versleuteling:** alle API-sleutels en tokens worden versleuteld opgeslagen met **AndroidKeyStore AES-256-GCM**.
- **QR-pagina's alleen op lokaal netwerk:** tijdelijk actief op een willekeurig pad binnen je eigen wifi.
- **Ultralicht (~487 KB) & geen externe bibliotheken:** pure Java-APK van ~487 KB voor Android 9+ (Android TV / Google TV) en Fire OS 7+, open-source, zonder reclame of trackers.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Eerste keer instellen (zonder computer)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Stap 1: Ontwikkelaarsopties inschakelen
- **Fire TV:** Instellingen › Mijn Fire TV › Over — klik **7×** op de apparaatnaam.
- **Google TV / Android TV:** Instellingen › Systeem › Over — druk **7×** op OK bij **Build van Android TV OS**.

### Stap 2: Kies een methode in Machtigingen & ADB
- **Directe verbinding (Fire TV / Android TV):** zet **ADB-foutopsporing** / **Netwerkfoutopsporing** aan, kies **Directe verbinding (Fire TV / Android TV)**, bevestig het eenmalige lokale VPN-verzoek en vink **Altijd toestaan** aan bij USB-foutopsporing.
- **Koppelingscode (Google TV / Android 11+):** zet **Draadloze foutopsporing** aan, kies **Koppelingscode (Google TV / Android 11+)**, scan de QR met je telefoon *(**Help**-knop inbegrepen)* en vul de 6-cijferige code in. Geen VPN nodig.

## Installeren

1. Download `SubOverlay.apk` van de **Releases**-pagina van deze repository en installeer deze op je tv.
2. Open **SubOverlay**, kies je taal, verleen machtigingen en log in bij je mediaplatform.

<details>
<summary><b>Machtigingen verlenen vanaf een computer (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Steun het project

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Meer van dezelfde maker

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Het Apple TV-gevoel op je Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> is een bilibili-client voor Android TV van dezelfde maker, in dezelfde glasstijl, met stabielere weergave en een dagelijkse controle op updates.</td>
</tr>
</table>

## Credits & licenties

- **[Stickman](https://github.com/MohamedNofal/stickman)** door [MohamedNofal](https://github.com/MohamedNofal), MIT ([licentie](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
