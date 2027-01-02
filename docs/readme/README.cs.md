https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Duální plovoucí titulky bez zpoždění pro Android TV, Fire TV, telefony a tablety Android.

Dvojjazyčné titulky, online vyhledávání se synchronizací FFsubsync a 20 AI překladových enginů — ve 41 podporovaných přehrávačích (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 klientů třetích stran a 16 lokálních přehrávačů bez přihlášení).
Zdarma, open-source, bez reklam, bez nutnosti PC.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · **Čeština** · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Telefon / Tablet)` · `Fire OS 7+` · `Bez Rootu` · `Bez PC` · `46 jazyků titulků`

</div>

## Jak to funguje

Ve výchozím režimu **Automaticky** hledá SubOverlay titulky v tomto pořadí:

1. **Titulky, které už ve videu jsou.** Pokud jsou v požadovaném jazyce, SubOverlay je rovnou zobrazí. Nehledá online a nepoužívá AI.
2. **Online vyhledávání.** Pokud požadovaný jazyk chybí, SubOverlay prohledá weby s titulky.
3. **AI překlad.** Pokud se online nenajde nic vhodného, přeloží nastavená AI titulky, které jsou součástí videa.

- **V souladu s videem:** titulky se zobrazují v samostatné vrstvě nad přehrávačem a sledují jeho pozici, takže sedí i po pozastavení nebo přeskočení. Video se nijak nemění.
- **Časování:** online titulky se porovnají s titulky ve videu a jejich čas se podle nich upraví.
- **AI překlad:** začíná řádkem, který je právě na obrazovce, a pokračuje dál. Hotové řádky se ukládají v zařízení, takže při dalším přehrání se AI znovu nepoužije.
- **Druhý jazyk:** pokud ve videu není, přeloží ho rovnou AI.

## Proč SubOverlay

### 🎬 Duální plovoucí titulky bez zpoždění (41 podporovaných přehrávačů)

Sleduje živý čas přehrávání na **Android TV, Fire TV, telefonech a tabletech Android**:

- **6 oficiálních serverových platforem:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 klientů třetích stran:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Vaše aplikace v seznamu není? Přihlaste se k platformě a přidejte ji v části **Další aplikace**.
- **16 dalších přehrávačů (bez přihlášení) + vlastní výběr:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — plus **+ Vybrat jinou nainstalovanou aplikaci** pro libovolný přehrávač v zařízení.
- **Hlavní a vedlejší titulky** ve 46 jazycích, společně nebo odděleně (nahoře a dole), se **6 výškami**, **velikostí od 50 % do 200 %**, **12 barvami** a okamžitou úpravou **časového posunu**.
- **Titulky z vašich souborů:** načte textové titulky uvnitř souborů **MKV, WebM, MP4, M4V, MOV** a soubory **SRT, ASS, SSA, VTT** vedle videa, v zařízení nebo na USB disku. Funguje s přehrávači bez přihlášení a ve výchozím stavu je vypnuto: zapněte v **Platformy › Další přehrávače** a povolte přístup k souborům.
- **Titulky v režimu Obraz v obraze (PiP) na telefonech a tabletech:** plovoucí titulky zůstávají viditelné i při přepnutí přehrávače do okna PiP.
- **Nulové plýtvání zdroji:** vypněte **Plovoucí titulky** a všechny služby na pozadí se zcela zastaví.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Jak titulky fungují (Přihlášení vs. bez přihlášení, online hledání a AI tokeny)

Vše je navrženo transparentně tak, aby nedocházelo ke zbytečné spotřebě AI tokenů:

1. **Musím se přihlásit k mediálnímu serveru?**
   **Ne nutně.** SubOverlay podporuje dva režimy:
   - **Režim API mediálního serveru** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** a jejich 19 klientů třetích stran): přihlášení umožní číst vložené textové stopy, IMDb ID a přesnou sérii/epizodu, čímž zpřístupní vložené titulky bez tokenů i AI překlad. Kodi na stejném zařízení nepotřebuje adresu ani heslo: otevřete Kodi a poté v SubOverlay stiskněte **Připojit**.
   - **Režim Další přehrávače (bez přihlášení)** (VLC, mpv, Next Player, Nuvio atd. nebo jakákoli zvolená aplikace): bez přihlášení — SubOverlay odešle název přehrávaného videa do **Cinemeta**, aby ověřil, zda jde o známý film či seriál (fungují názvy v jakémkoli jazyce; **Wikidata** je ověřují pouze podle IMDb ID a samotný název nikdy nedostávají), a **pouze při nalezení shody** prohledá online databáze titulků (**OpenSubtitles, Subvault, Podnapisi, Xunlei** a případně **SubDL / SubSource**). Názvy neznámých lokálních a domácích videí se neodesílají na jiné weby s titulky. Pokud soubor už obsahuje potřebné titulky, název se neodesílá vůbec. Je-li potřeba AI překlad, text titulků se odešle jen vybranému AI enginu. Pokud se video stále nepodaří rozpoznat a máte nastavený AI engine, název se mu odešle k nalezení původního názvu. Názvy videosouborů, názvy souborů z fotoaparátu ani videa kratší než 20 minut se za tímto účelem nikdy neodesílají.

2. **Video už obsahuje mé hlavní i vedlejší titulky — hledá online nebo používá AI?**
   **Ne (ve výchozím režimu Automaticky).** SubOverlay stáhne existující textové stopy přímo ze serveru, zarovná vedlejší stopu v rozmezí 400 milisekund a zobrazí je — **žádné online hledání, žádné volání AI, nulová spotřeba tokenů**. (Při volbě tradiční čínštiny lokálně zdarma převede zjednodušenou čínštinu.)
   *Možnosti priority zdroje:* **Nejdříve online vyhledávání** hledá online i při přítomnosti vložených stop; **Nejdříve AI překlad** upřednostňuje překlad AI, pokud existují vložené textové stopy, a bez nich automaticky vyhledá titulky online.

3. **Co se děje v režimu Automaticky, když titulky chybí?**
   - **Chybí hlavní titulky:** nejprve hledá v online zdrojích — bez klíče: **OpenSubtitles**, **Subvault** (pouze seriály), **Podnapisi** a **Xunlei**; s volitelným bezplatným API KEY: **SubDL** a **SubSource**. Jsou-li aktivní vedlejší titulky i AI engine, online výsledek musí projít zarovnáním **FFsubsync** (spolehlivost ≥ 0,65); jinak přeloží vloženou textovou stopu pomocí **AI**.
   - **Hlavní jsou, vedlejší chybí:** použije vloženou hlavní stopu a vedlejší přeloží pomocí **AI**.
   - **Žádné vložené textové stopy** (např. jen obrázkové PGS): hledá titulky přímo online. Pokud nalezené online titulky nejsou ve zvoleném jazyce a je nastaven AI engine, SubOverlay je přeloží pomocí **AI** (spotřebuje tokeny).
   - **Nastavitelná lokální mezipaměť a prioritní překlad při přetáčení:** stažené a přeložené titulky se ukládají lokálně (výchozí **7 dní, 100 MB**; lze nastavit **1 až 90 dní nebo nikdy nemazat**, velikost **50 MB až 2 GB**, plus **vymazání jedním klepnutím**), aby opakované přehrání nestálo další tokeny; při přetočení vpřed se přednostně přeloží repliky kolem aktuální pozice.
   - **Chcete jiné titulky?** Během přehrávání otevřete **Zdroj titulků › Aktuální video: vybrat / hledat titulky** a vyberte si je sami nebo je vyhledejte online.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 AI překladových enginů

Použijte vlastní API klíč — nebo se bez API klíče připojte k lokálnímu serveru **Ollama / OpenAI-kompatibilnímu** v domácí síti LAN:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Na TV naskenujte QR kód telefonem na stejné Wi-Fi pro snadné vložení klíčů; na telefonu a tabletu vložte klíč přímo v aplikaci.

Pokud AI přestane odpovídat, SubOverlay může přejít na jinou AI, kterou máte nastavenou. Ve výchozím stavu je to vypnuté: zapněte **Přepnout na jinou AI při nedostupnosti** v části **AI API**. Text titulků se pak odešle i této AI a může být zpoplatněn.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Soukromí a bezpečnost na prvním místě

- **Šifrované lokální úložiště:** všechny API klíče a serverové tokeny jsou lokálně šifrovány pomocí **AndroidKeyStore AES-256-GCM** a nikdy se neposílají třetím stranám.
- **Přenos dat při online vyhledávání:** při hledání online titulků se název videa (nebo IMDb ID) odesílá na výše uvedené weby s titulky; režim **Další přehrávače (bez přihlášení)** navíc nejprve odešle název do **Cinemeta** (databáze filmů a seriálů Stremio) a na weby s titulky hledá až po nalezení shody. **Wikidata** mohou k ověření názvu obdržet IMDb ID a název, který se stále nepodaří rozpoznat, se může odeslat vámi nastavenému AI enginu. **Vaše účty, hesla ani API KEY se na tyto weby nikdy neodesílají.**
- **Lokální QR stránky:** pomocná stránka běží pouze v domácí LAN na náhodné jednorázové adrese a ihned po použití se zavře.
- **Ultralehká (947 KB) a bez externích knihoven:** čistá Java APK (947 KB), podpora **Android 9+ (Android TV / Google TV / Telefon / Tablet)** a **Fire OS 7+**, open-source, bez reklam a sledování.

### 🌏 20 jazyků aplikace, 46 jazyků titulků

Rozhraní aplikace i QR stránky v telefonu jsou kompletně přeloženy do 20 jazyků:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 a 한국어.

Můžete si vybrat ze 46 jazyků titulků: 20 výše uvedených a dále:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 První nastavení (bez počítače)

SubOverlay vyžaduje 3 oprávnění pro zobrazování synchronizovaných titulků (**Zobrazovat přes jiné aplikace**, **Přístup k oznámením**, **Přístup k údajům o využití**) a volitelně **Instalovat neznámé aplikace** pro aktualizace z GitHubu přímo v aplikaci.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Telefon a tablet Android (bez ADB)

Na telefonech a tabletech udělíte všechna oprávnění přímo v Nastavení systému — bez Možností pro vývojáře a bez ADB:
1. Otevřete **SubOverlay › Oprávnění a ADB** a klepnutím na jednotlivé položky povolte **SubOverlay** (**Zobrazovat přes jiné aplikace**, **Přístup k oznámením**, **Přístup k údajům o využití** a volitelně **Instalovat neznámé aplikace**).
2. *(Android 13+ při ruční instalaci APK)* Pokud je přepínač zašedlý s hláškou *„Omezené nastavení“*, otevřete **Nastavení Androidu › Aplikace › SubOverlay › ⋮ (vpravo nahoře) › Povolit omezená nastavení** a poté přepínač zapněte.
3. *Tipy:* na stejné stránce povolte **Spuštění na pozadí (ignorovat optimalizaci baterie)**, aby systém SubOverlay při dlouhých filmech neukončil, a upravte výšku/velikost pro sledování na šířku.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (bez počítače)

#### Krok 1: Zapněte Možnosti pro vývojáře

Stiskněte **Domů** na ovladači a otevřete Nastavení TV:
- **Fire TV:** Nastavení › Moje Fire TV *(nebo Zařízení a software)* › O zařízení — klikněte **7×** na název zařízení.
- **Google TV / Android TV:** Nastavení › Systém › Informace — stiskněte **7×** OK na **Sestavení OS Android TV**.

#### Krok 2: Zvolte metodu v Oprávnění a ADB

- **Přímé připojení (Fire TV / Android TV)**
  1. V Možnostech pro vývojáře zapněte **Ladění ADB** nebo **Síťové ladění**.
  2. V SubOverlay › **Oprávnění a ADB** vyberte **Přímé připojení (Fire TV / Android TV)**.
  3. Při zobrazení **Požadavek na připojení (VPN)** stiskněte **OK** (použije se jednorázově jen lokálně na této TV a samo se zavře).
  4. U „**Povolit ladění USB?**“ zaškrtněte **Vždy povolit** a stiskněte **OK**.

- **Párovací kód (Google TV / Android 11+)**
  1. V Možnostech pro vývojáře zapněte **Bezdrátové ladění**.
  2. V SubOverlay › **Oprávnění a ADB** vyberte **Párovací kód (Google TV / Android 11+)** a naskenujte QR kód telefonem *(klepnutím na **Nápověda** na stránce v telefonu zobrazíte podrobný postup)*.
  3. Na TV otevřete **Bezdrátové ladění › Spárovat zařízení pomocí párovacího kódu** a zadejte 6místný kód v telefonu. VPN není potřeba.

*Nevíte, co zvolit?* Otevřete **Bezdrátové ladění**: pokud vidíte „**Spárovat zařízení pomocí párovacího kódu**“, zvolte **Párovací kód**; jinak **Přímé připojení**.

## Instalace

1. **Nainstalujte APK:** stáhněte `SubOverlay.apk` ze stránky **Releases** tohoto repozitáře (na TV přes **Downloader** nebo `adb install`; na telefonu/tabletu klepněte přímo na APK).
   - **Na TV:** otevřete **Downloader** a zadejte kód **8502416**.
2. **Otevřete SubOverlay**, vyberte jazyk, udělte oprávnění (přímo v Nastavení na telefonu/tabletu, nebo přes **Přímé připojení** / **Párovací kód** na TV), přihlaste se ke své platformě nebo zapněte **Další přehrávače (bez přihlášení)** a volitelně nastavte AI engine.
3. **Spusťte video** v libovolném podporovaném přehrávači — plovoucí titulky se objeví automaticky.

Budoucí aktualizace zkontrolujete a nainstalujete v **O aplikaci › Aktualizace**.

<details>
<summary><b>Automatické nastavení nefungovalo? Udělte oprávnění z počítače</b></summary>

<br>

Nahraďte `192.168.1.50` IP adresou vaší TV:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Oprávnění | Účel |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Vykresluje plovoucí titulky nad přehrávačem |
| Přístup k oznámením (`CaptionService`) | Čte čas aktivní mediální relace pro synchronizaci bez zpoždění (nikdy nečte oznámení) |
| `GET_USAGE_STATS` | Rozpozná, kdy je přehrávač v popředí, aby jinde titulky automaticky skryl |
| `REQUEST_INSTALL_PACKAGES` | Volitelné — umožňuje instalovat nová vydání GitHub z **O aplikaci › Aktualizace** |
| `cmd deviceidle whitelist` | Volitelné — udržuje SubOverlay spuštěný na pozadí (bez optimalizace baterie) |

</details>

<details>
<summary><b>Sestavení ze zdrojového kódu</b></summary>

<br>

Vyžaduje **JDK 17+** a **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Naklonujte kennethlo321/suboverlay a spusťte:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Podpořte SubOverlay

SubOverlay je zdarma, open-source, bez reklam a sledování. Pokud vám zpříjemňuje filmové večery, káva pomůže v dalším vývoji!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Další aplikace od stejného autora

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Domovská obrazovka ve stylu matného skla Apple TV pro Android TV a Fire TV, bez reklam a bez PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Klient Bilibili pro Android TV ve stejném čistém skleněném stylu.</td>
</tr>
</table>

## Poděkování a licence

- **[Stickman](https://github.com/MohamedNofal/stickman)** od [MohamedNofal](https://github.com/MohamedNofal), MIT ([licence](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): lokální ADB klient, uživatelský TCP stack a technika loopback VPN pro nastavení bez počítače.
- **Loga**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Není spojeno s Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon ani Google. Všechny ochranné známky patří jejich vlastníkům.</sub>
</div>
