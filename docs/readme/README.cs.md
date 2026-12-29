<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

### Duální plovoucí titulky bez zpoždění pro Android TV a Fire TV.

Dvojjazyčné titulky, online vyhledávání se synchronizací FFsubsync a 14 AI překladačů — pro Emby, Jellyfin, Kodi, Plex a Stremio.
Zdarma, open-source, bez reklam, bez počítače.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · **Čeština** · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Bez rootu` · `Bez počítače` · `20 jazyků`

</div>

## Proč SubOverlay

### 🎬 Duální plovoucí titulky bez zpoždění

Sleduje živý čas přehrávání v **Emby, Jellyfin, Kodi, Plex a Stremio**.

- **Hlavní a vedlejší titulky** ve 20 jazycích — společně nebo odděleně (nahoře a dole).
- **6 výšek na obrazovce**, **4 velikosti písma** a okamžitý **posun časování** ovladačem.
- **Žádné plýtvání výkonem:** vypnutím **Plovoucích titulků** se zcela zastaví všechny procesy na pozadí.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Jak titulky fungují (Přihlášení, Online vyhledávání a AI tokeny)

1. **Musím být přihlášen k mediální platformě?**
   **Ano.** Android poskytuje pouze název a délku videa — ne vestavěné titulky, IMDb ID ani čísla epizod. Přihlášení k platformě (**Emby, Jellyfin, Kodi, Plex nebo Stremio**) umožňuje načíst vestavěné stopy a přesná metadata. Nepřihlášené přehrávače se ignorují.

2. **Video už má moje hlavní a vedlejší titulky — hledá se online nebo se používá AI?**
   **Ne (ve výchozím režimu Auto).** Aplikace stáhne textové stopy přímo z vašeho serveru, zarovná vedlejší stopu do 400 ms a zobrazí je na vašich pozicích — **žádné online hledání, žádná AI, 0 tokenů**.
   *Výjimka:* pokud ručně přepnete **Prioritu zdroje** na **Nejprve online hledání**.

3. **Co se děje v režimu Auto, když titulky chybí?**
   - **Chybí hlavní titulky:** nejprve hledá na **OpenSubtitles** a **Xunlei**. Při zapnutých vedlejších titulcích a AI klíči musí online výsledek projít synchronizací **FFsubsync** (spolehlivost ≥ 0,65); jinak použije **AI překlad** z vestavěné textové stopy.
   - **Hlavní jsou, chybí vedlejší:** použije vestavěnou hlavní stopu a vedlejší přeloží přes **AI**.
   - **Žádné textové stopy** (např. jen obrázkové PGS): hledá přímo online bez volání AI.
   - **7denní lokální mezipaměť:** stažené i přeložené titulky se ukládají v TV na 7 dní.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 AI překladových enginů

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Soukromí a bezpečnost

- **Šifrování v TV:** všechny API klíče a tokeny jsou šifrovány pomocí **AndroidKeyStore AES-256-GCM** pouze v televizi.
- **QR stránky jen v LAN:** běží pouze v domácí síti na jednorázové náhodné adrese.
- **Ultralehká (~487 KB) a bez externích knihoven:** APK v čisté Javě ~487 KB pro Android 9+ (Android TV / Google TV) a Fire OS 7+, open-source, bez reklam a sledování.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 První spuštění (bez počítače)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Krok 1: Zapněte nabídku Pro vývojáře
- **Fire TV:** Nastavení › Můj Fire TV › O zařízení — klikněte **7×** na název zařízení.
- **Google TV / Android TV:** Nastavení › Systém › O zařízení — stiskněte **7×** OK na **Sestavení OS Android TV**.

### Krok 2: Zvolte metodu v Oprávnění a ADB
- **Přímé připojení (Fire TV / Android TV):** zapněte **Ladění ADB** / **Ladění přes síť**, zvolte **Přímé připojení (Fire TV / Android TV)**, potvrďte lokální VPN jednorázově a zaškrtněte **Vždy povolit** u ladění USB.
- **Párovací kód (Google TV / Android 11+):** zapněte **Bezdrátové ladění**, zvolte **Párovací kód (Google TV / Android 11+)**, naskenujte QR telefonem *(klepněte na **Nápověda** v telefonu)* a zadejte 6místný kód. Bez VPN.

## Instalace

1. Stáhněte `SubOverlay.apk` ze stránky **Releases** tohoto repozitáře a nainstalujte jej do TV.
2. Otevřete **SubOverlay**, vyberte jazyk, udělte oprávnění a přihlaste se ke své platformě.

<details>
<summary><b>Udělení oprávnění přes počítač (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Podpora

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Další projekty autora

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Atmosféra Apple TV na vaší Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> je klient bilibili pro Android TV od stejného autora, ve stejném skleněném stylu, se stabilnějším přehráváním a denní kontrolou aktualizací.</td>
</tr>
</table>

## Poděkování a licence

- **[Stickman](https://github.com/MohamedNofal/stickman)** od [MohamedNofal](https://github.com/MohamedNofal), MIT ([licence](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
