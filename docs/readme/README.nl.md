https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="SubOverlay banner" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Vertragingvrije dubbele zwevende ondertitels voor Android TV, Fire TV, Android-telefoons & tablets.

Tweetalige ondertitels, online zoeken met FFsubsync-uitlijning en 20 AI-vertaalengines — in 41 ondersteunde spelers (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 clients van derden en 16 lokale spelers zonder aanmelden).
Gratis, open-source, geen advertenties, geen computer nodig.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · **Nederlands** · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Telefoon / Tablet)` · `Fire OS 7+` · `Geen Root` · `Geen PC nodig` · `46 ondertiteltalen`

</div>

## Hoe het werkt

In de standaardmodus **Automatisch** zoekt SubOverlay ondertitels in deze volgorde:

1. **Ondertitels die al in de video zitten.** Staat je taal erbij, dan toont SubOverlay die meteen, zonder online te zoeken en zonder AI.
2. **Online zoeken.** Ontbreekt je taal, dan zoekt SubOverlay op de ondertitelsites.
3. **AI-vertaling.** Is er online niets geschikts te vinden, dan vertaalt de AI die je hebt ingesteld de ondertitels uit de video.

- **Gelijk met de video:** de ondertitels staan in een aparte laag boven de speler en volgen de afspeelpositie, dus ze blijven kloppen als je pauzeert of doorspoelt. Je video wordt nooit aangepast.
- **Timing:** online ondertitels worden vergeleken met die in de video en zo nodig verschoven.
- **AI-vertaling:** begint bij de regel die in beeld is en werkt daarna vooruit. Vertaalde regels worden op je apparaat bewaard, dus opnieuw afspelen kost geen AI meer.
- **Tweede taal:** zit die niet in de video, dan vertaalt AI die direct.

## Waarom SubOverlay

### 🎬 Vertragingloze dubbele zwevende ondertitels (41 ondersteunde spelers)

Volgt de live afspeelklok op **Android TV, Fire TV, Android-telefoons en tablets**:

- **6 officiële serverplatforms:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 third-party clients:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Staat je app er niet bij? Log in op het platform en voeg hem toe onder **Andere apps**.
- **16 overige spelers (zonder inloggen) + vrije app-keuze:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — plus **+ Andere geïnstalleerde app kiezen** voor elke speler op je apparaat.
- **Hoofd- en secundaire ondertitels** in 46 talen, samen of gesplitst (boven & onder), met **6 hoogtes**, **groottes van 50% tot 200%**, **12 kleuren** en directe **timing-aanpassing**.
- **Ondertitels uit je eigen bestanden:** leest tekstondertitels in **MKV, WebM, MP4, M4V, MOV**-bestanden en **SRT, ASS, SSA, VTT**-bestanden naast de video, op het apparaat of een USB-station. Werkt met de spelers zonder aanmelden en staat standaard uit: zet het aan bij **Platforms › Andere spelers** en sta bestandstoegang toe.
- **Picture-in-Picture (PiP)-ondertitels op telefoons en tablets:** zwevende ondertitels blijven zichtbaar wanneer je speler in PiP-modus verkleind afspeelt.
- **Geen verspilde systeembronnen:** schakel **Zwevende ondertitels** uit en alle achtergrondservices stoppen volledig.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Hoe ondertitels werken (Inloggen vs. zonder inloggen, online zoeken & AI-tokens)

Alles is transparant ontworpen om geen AI-tokens te verspillen:

1. **Moet ik inloggen bij een mediaserver?**
   **Niet per se.** SubOverlay biedt twee modi:
   - **Mediaserver-API-modus** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** en hun 19 third-party clients): inloggen geeft toegang tot ingebedde tekstsporen, IMDb-ID's en exacte seizoen-/afleveringsinfo voor zowel ingebedde ondertitels zonder tokens als AI-vertaling. Kodi op hetzelfde apparaat heeft geen adres of wachtwoord nodig: open Kodi en druk daarna op **Verbinden** in SubOverlay.
   - **Modus Andere spelers (zonder aanmelden)** (VLC, mpv, Next Player, Nuvio enz. of elke gekozen app): geen serverlogin nodig — SubOverlay stuurt de actieve titel naar **Cinemeta** om te controleren of het een bekende film of serie is (titels in elke taal werken; **Wikidata** controleert ze alleen aan de hand van de IMDb-ID en ontvangt nooit de titel), en doorzoekt **alleen bij een match** online ondertiteldatabases (**OpenSubtitles, Subvault, Podnapisi, Xunlei**, plus **SubDL / SubSource** indien ingesteld). Titels van lokale of privévideo's zonder match worden niet naar andere ondertitelsites gestuurd. Heeft het bestand al de ondertitels die je nodig hebt, dan wordt de titel helemaal niet verstuurd. Is AI-vertaling nodig, dan gaat de ondertiteltekst alleen naar de AI die je hebt gekozen. Als een video nog steeds niet kan worden herkend en je een AI-engine hebt ingesteld, wordt de titel naar die engine gestuurd om de originele titel te vinden. Videobestandsnamen, camerabestandsnamen en video's korter dan 20 minuten worden hiervoor nooit verzonden.

2. **De video heeft al mijn hoofd- en secundaire ondertitels — zoekt hij online of gebruikt hij AI?**
   **Nee (in de standaardmodus Automatisch).** SubOverlay haalt de bestaande tekstsporen direct van je server, lijnt de secundaire track binnen 400 milliseconden uit en toont ze op jouw posities — **geen online zoekopdracht, geen AI-aanroep, nul tokens verbruikt**. (Kies je Traditioneel Chinees en heeft de server alleen Vereenvoudigd Chinees, dan wordt dit lokaal gratis omgezet.)
   *Opties voor bronprioriteit:* **Eerst online zoeken** zoekt altijd eerst online, ook als ingesloten tracks bestaan; **Eerst AI-vertaling** geeft voorrang aan AI-vertaling wanneer er ingesloten teksttracks zijn, en valt anders toch terug op online zoeken.

3. **Wat gebeurt er in de modus Automatisch als ondertitels ontbreken?**
   - **Hoofdondertitel ontbreekt:** zoekt eerst in online bronnen — zonder sleutel: **OpenSubtitles**, **Subvault** (alleen series), **Podnapisi** en **Xunlei**; optionele gratis KEY: **SubDL** en **SubSource**. Als de tweede ondertitel en een AI-engine actief zijn, moet een online resultaat slagen voor **FFsubsync**-uitlijning (betrouwbaarheid ≥ 0,65); anders valt het terug op **AI-vertaling** van een ingesloten teksttrack.
   - **Hoofd aanwezig, secundair ontbreekt:** gebruikt het ingebedde hoofdspoor en vertaalt de secundaire met **AI**.
   - **Geen enkele ingesloten teksttrack** (bijv. alleen PGS-beeldondertitels): zoekt direct online. Als de gevonden online ondertitel niet in jouw gekozen taal is en een AI-engine is ingesteld, vertaalt SubOverlay deze met **AI** (dit verbruikt tokens).
   - **Instelbare lokale cache & directe vertaling bij doorspoelen:** gedownloade en vertaalde ondertitels worden lokaal opgeslagen (standaard **7 dagen, 100 MB**; instelbaar van **1 tot 90 dagen of nooit verwijderen**, **50 MB tot 2 GB**, plus **wissen met één tik**) zodat opnieuw kijken nooit dubbel tokens kost; bij vooruitspoelen worden regels rond het huidige tijdstip direct met voorrang vertaald.
   - **Liever een andere ondertitel?** Open tijdens het afspelen **Ondertitelbron › Huidige video: kies / zoek ondertitel** om er zelf een te kiezen of online te zoeken.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 AI-vertaalengines

Gebruik je eigen API-sleutel — of verbind zonder API-sleutel met een lokale **Ollama / OpenAI-compatibele** server op je thuisnetwerk:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Op TV scan je een QR-code met je telefoon op dezelfde Wi-Fi om sleutels moeiteloos te plakken; op telefoon en tablet plak je direct in de app.

Reageert je AI niet meer, dan kan SubOverlay overschakelen naar een andere AI die je hebt ingesteld. Dit staat standaard uit: zet **Automatisch overschakelen naar andere AI bij storing** aan bij **AI API**. De ondertiteltekst gaat dan ook naar die AI, wat geld kan kosten.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacy & veiligheid voorop

- **Versleutelde lokale opslag:** alle AI-API-sleutels en servertokens worden lokaal versleuteld met **AndroidKeyStore AES-256-GCM** en nooit gedeeld met derden.
- **Gegevens bij online zoeken:** bij het zoeken naar online ondertitels wordt de videotitel (of IMDb-ID) naar de bovenstaande ondertitelsites gestuurd; de modus **Andere spelers (zonder aanmelden)** stuurt de titel ook eerst naar **Cinemeta** (de film-/seriedatabase van Stremio) en zoekt alleen verder bij een match. **Wikidata** kan de IMDb-ID ontvangen om een titel te bevestigen, en een titel die nog steeds niet wordt herkend kan naar de door jou ingestelde AI-engine worden gestuurd. **Je accounts, wachtwoorden en API KEY's worden nooit naar deze sites verzonden.**
- **Lokale QR-pagina's:** de telefoonpagina draait alleen op je eigen LAN op een willekeurig eenmalig pad en sluit direct na gebruik.
- **Ultralicht (947 KB) & geen externe bibliotheken:** pure Java-APK (947 KB), ondersteunt **Android 9+ (Android TV / Google TV / Telefoon / Tablet)** & **Fire OS 7+**, open-source, zonder advertenties of trackers.

### 🌏 20 apptalen, 46 ondertiteltalen

Zowel de app-interface als de QR-pagina's voor telefoon zijn volledig vertaald in 20 talen:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 en 한국어.

Je kunt kiezen uit 46 ondertiteltalen: de 20 hierboven, plus:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Eerste installatie (geen computer nodig)

SubOverlay heeft 3 machtigingen nodig om gesynchroniseerde ondertitels te tonen (**Weergeven over andere apps**, **Toegang tot meldingen**, **Toegang tot gebruiksgegevens**), plus optioneel **Onbekende apps installeren** voor GitHub-updates in de app.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android-telefoon & tablet (geen ADB nodig)

Op telefoons en tablets geef je alle machtigingen direct in de systeeminstellingen — zonder ontwikkelaarsopties of ADB:
1. Open **SubOverlay › Machtigingen & ADB-instelling** en tik op elke machtiging om **SubOverlay** in te schakelen (**Weergeven over andere apps**, **Toegang tot meldingen**, **Toegang tot gebruiksgegevens** en optioneel **Onbekende apps installeren**).
2. *(Android 13+ bij handmatige APK-installatie)* Als een schakelaar grijs is met *"Beperkte instelling"*, open **Android-instellingen › Apps › SubOverlay › ⋮ (rechtsboven) › Beperkte instellingen toestaan** en schakel hem daarna in.
3. *Tips:* sta op dezelfde pagina **Uitvoeren op de achtergrond (Batterijoptimalisatie negeren)** toe zodat het systeem SubOverlay niet stopt tijdens lange films, en pas hoogte/grootte aan voor liggende weergave.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (geen computer nodig)

#### Stap 1: Ontwikkelaarsopties inschakelen

Druk op **Home** op je afstandsbediening en open TV-instellingen:
- **Fire TV:** Instellingen › Mijn Fire TV *(of Apparaat en software)* › Over — klik **7 keer** op de apparaatnaam.
- **Google TV / Android TV:** Instellingen › Systeem › Over — druk **7 keer** op OK op **Android TV OS-build**.

#### Stap 2: Kies een methode in Machtigingen & ADB-instelling

- **Directe verbinding (Fire TV / Android TV)**
  1. Schakel in Ontwikkelaarsopties **ADB-foutopsporing** of **Netwerkfoutopsporing** in.
  2. Kies in SubOverlay › **Machtigingen & ADB-instelling** voor **Directe verbinding (Fire TV / Android TV)**.
  3. Druk op **OK** bij het **Verbindingsverzoek (VPN)** (eenmalig lokaal voor deze TV gebruikt en direct afgesloten).
  4. Vink bij "**USB-foutopsporing toestaan?**" **Altijd toestaan** aan en druk op **OK**.

- **Koppelingscode (Google TV / Android 11+)**
  1. Schakel in Ontwikkelaarsopties **Draadloze foutopsporing** in.
  2. Kies in SubOverlay › **Machtigingen & ADB-instelling** voor **Koppelingscode (Google TV / Android 11+)** en scan de QR-code met je telefoon *(tik op **Help** op de telefoonpagina voor stap-voor-stap uitleg)*.
  3. Open **Draadloze foutopsporing › Apparaat koppelen met koppelingscode** op de TV en voer de 6-cijferige code op je telefoon in. Geen VPN nodig.

*Twijfel je?* Open **Draadloze foutopsporing**: zie je "**Apparaat koppelen met koppelingscode**", kies dan **Koppelingscode**; anders **Directe verbinding**.

## Installeren

1. **Installeer de APK:** download `SubOverlay.apk` vanaf de **Releases**-pagina van deze repository (op TV via **Downloader** of `adb install`; op telefoon/tablet direct op de APK tikken).
   - **Op TV:** open **Downloader** en voer de code **8502416** in.
2. **Open SubOverlay**, kies je taal, geef de machtigingen (direct in Instellingen op telefoon/tablet, of via **Directe verbinding** / **Koppelingscode** op TV), log in op je platform of schakel **Andere spelers (zonder inloggen)** in en stel optioneel een AI-engine in.
3. **Speel een video af** in een ondersteunde speler — de zwevende ondertitels verschijnen automatisch.

Toekomstige updates controleer en installeer je direct via **Over › Updates**.

<details>
<summary><b>Automatische instelling mislukt? Machtigingen via PC verlenen</b></summary>

<br>

Vervang `192.168.1.50` door het IP-adres van je TV:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Machtiging | Waarom |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Tekent zwevende ondertitels boven je mediaspeler |
| Meldingstoegang (`CaptionService`) | Leest de actieve mediasessieklok voor vertragingvrije sync (leest nooit meldingen) |
| `GET_USAGE_STATS` | Detecteert wanneer de speler op de voorgrond staat zodat ondertitels elders verdwijnen |
| `REQUEST_INSTALL_PACKAGES` | Optioneel — laat **Over › Updates** nieuwe GitHub-releases direct installeren |
| `cmd deviceidle whitelist` | Optioneel — houdt SubOverlay actief op de achtergrond (zonder batterijoptimalisatie) |

</details>

<details>
<summary><b>Zelf bouwen</b></summary>

<br>

Vereist **JDK 17+** en de **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Kloon kennethlo321/suboverlay en voer uit:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Steun SubOverlay

SubOverlay is gratis, open-source, zonder advertenties en zonder tracking. Als het je filmavonden beter maakt, helpt een kop koffie om het project levend te houden!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Ook van dezelfde auteur

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Startscherm in Apple TV-matglasstijl voor Android TV & Fire TV, zonder advertenties en zonder PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Bilibili-client voor Android TV in dezelfde strakke glasstijl.</td>
</tr>
</table>

## Credits en licenties

- **[Stickman](https://github.com/MohamedNofal/stickman)** door [MohamedNofal](https://github.com/MohamedNofal), MIT ([licentie](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): de on-device ADB-client, user-space TCP-stack en loopback-VPN-techniek achter installatie zonder PC.
- **Logo's**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Niet gelieerd aan Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon of Google. Alle handelsmerken behoren toe aan hun respectieve eigenaren.</sub>
</div>
