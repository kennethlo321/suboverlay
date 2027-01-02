https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="docs/banner.webp" alt="SubOverlay banner" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Zero-delay dual floating subtitles for Android TV, Fire TV, Android Phones & Tablets.

Bilingual subtitles, online search with FFsubsync alignment, and 20 AI translation engines — across 41 supported players (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 third-party clients, and 16 no-sign-in local players).
Free, open-source, no ads, no computer needed.

**English** · [繁體中文](docs/readme/README.zh-TW.md) · [简体中文](docs/readme/README.zh-CN.md) · [Bahasa Indonesia](docs/readme/README.id.md) · [Čeština](docs/readme/README.cs.md) · [Deutsch](docs/readme/README.de.md) · [Español](docs/readme/README.es.md) · [Français](docs/readme/README.fr.md) · [Italiano](docs/readme/README.it.md) · [Nederlands](docs/readme/README.nl.md) · [Polski](docs/readme/README.pl.md) · [Português (Brasil)](docs/readme/README.pt-BR.md) · [Tiếng Việt](docs/readme/README.vi.md) · [Türkçe](docs/readme/README.tr.md) · [Русский](docs/readme/README.ru.md) · [Українська](docs/readme/README.uk.md) · [हिन्दी](docs/readme/README.hi.md) · [ไทย](docs/readme/README.th.md) · [日本語](docs/readme/README.ja.md) · [한국어](docs/readme/README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Phone / Tablet)` · `Fire OS 7+` · `No Root` · `No Computer Needed` · `46 Subtitle Languages`

</div>

## How it works

In the default **Auto** mode, SubOverlay looks for subtitles in this order:

1. **Subtitles already in your video.** If they are in the language you want, SubOverlay shows them. It doesn't search online and doesn't use AI.
2. **Online search.** If your language is missing, SubOverlay searches the subtitle sites.
3. **AI translation.** If nothing suitable is found online, the AI you set up translates the subtitles that came with your video.

- **In step with the video:** subtitles sit in a separate layer on top of your player and follow its playback position, so they stay in step when you pause or skip. Your video is never changed.
- **Timing:** online subtitles are compared with the ones in your video and shifted to match.
- **AI translation:** it starts from the line on screen and works ahead. Finished lines are saved on your device, so playing the video again doesn't use AI again.
- **Second language:** if it isn't in the video, AI translates it directly.

## Why SubOverlay

### 🎬 Zero-delay dual floating subtitles (41 Supported Players)

Follows your player's live playback clock across **Android TV, Fire TV, Android phones, and tablets**:

- **6 Official Server Platforms:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 Third-Party Server Clients:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Your app isn't listed? Sign in to its platform and add it under **Other apps**.
- **16 Other Players (No Sign-in) + Custom Picker:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — plus **+ Choose another installed app** for any player on your device.
- **Main & Secondary subtitles** in 46 languages, stacked together or split independently (top & bottom), with **6 screen heights**, **sizes from 50% to 200%**, **12 colors**, and instant **timing offset** adjustment.
- **Subtitles from your own files:** reads the text subtitles inside **MKV, WebM, MP4, M4V, MOV** files, and **SRT, ASS, SSA, VTT** files next to the video, on the device or a USB drive. It works with the No Sign-in players and is off by default: turn it on in **Platforms › Other Players** and allow file access.
- **Picture-in-Picture (PiP) subtitles on phones & tablets:** keeps floating subtitles visible when your player shrinks into PiP mode while you multitask.
- **Zero wasted resources:** turn **Floating Subtitles** off and every background service stops completely.

<p align="center"><img src="docs/screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="docs/screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="docs/screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="docs/screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 How Subtitles Work (Sign-in vs. No Sign-in, Online Search & AI Tokens)

Everything is designed to be transparent and avoid wasting AI tokens:

1. **Do I need to sign in to a media server?**
   **Not necessarily.** SubOverlay supports two modes:
   - **Media Server API mode** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** and their 19 third-party clients): signing in lets SubOverlay read embedded text tracks, IMDb IDs, and exact season/episode metadata, unlocking both zero-token embedded tracks and AI translation. Kodi on the same device needs no address or password: open Kodi, then press **Connect** in SubOverlay.
   - **Other Players (No Sign-in) mode** (VLC, mpv, Next Player, Nuvio, etc., or any installed app you pick): no server sign-in required — SubOverlay sends the active playback title to **Cinemeta** to check whether it is a known movie or TV series (titles in any language work; **Wikidata** confirms them using only the IMDb ID, never the title), and **only if matched** searches online subtitle databases (**OpenSubtitles, Subvault, Podnapisi, Xunlei**, plus **SubDL / SubSource** if configured). Titles of unmatched local or home videos are not sent to other subtitle sites. If the file already has the subtitles you need, its title is not sent at all. If AI translation is needed, the subtitle text goes only to the AI engine you chose. If a video still cannot be identified and you have set up an AI engine, its title is sent to that engine to find the original title. Video file names, camera file names, and videos under 20 minutes are never sent for this.

2. **The video already has my Main & Secondary subtitles — does it search online or use AI?**
   **No (in default Auto mode).** SubOverlay downloads the existing text tracks straight from your server, snaps the secondary timeline within 400 milliseconds, and renders them at your chosen positions — **no online search, no AI calls, zero tokens spent**. (If you pick Traditional Chinese and the server only has Simplified Chinese, it converts locally for free.)
   *Source Priority options:* **Online Search First** searches online first even when embedded tracks exist; **AI Translation First** prefers AI translation when embedded text tracks are available, and still falls back to online subtitle search if none exist.

3. **In Auto mode, what happens when subtitles are missing?**
   - **Missing Main subtitle:** searches online sources first — keyless: **OpenSubtitles**, **Subvault** (TV series only), **Podnapisi**, and **Xunlei**; optional free KEY: **SubDL** and **SubSource**. If Secondary subtitle + an AI engine are both active, online results must pass **FFsubsync** timing alignment (confidence ≥ 0.65) so both languages stay in sync; if no match is found or alignment fails, it falls back to **AI translation** using an embedded text track as the source.
   - **Have Main, missing Secondary:** uses the embedded Main track and translates the Secondary subtitle with **AI**.
   - **No embedded text tracks at all** (e.g. PGS image subtitles only): searches online subtitles directly. If the online subtitle found is not in your chosen language and an AI engine is configured, SubOverlay translates it with **AI** (using tokens).
   - **Configurable local cache & on-demand seek translation:** downloaded and AI-translated subtitles are cached locally (default **7 days, 100 MB**; configurable from **1 to 90 days or never delete**, **50 MB to 2 GB**, with **one-tap clear**) so replaying or resuming never spends tokens twice, and seeking forward prioritizes translating around your current timestamp immediately.
   - **Want a different subtitle?** While a video is playing, open **Subtitle Source › Current Video: Pick / Search Subtitle** to choose one yourself or search online.

<p align="center"><img src="docs/screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="docs/screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 AI Translation Engines

Bring your own API KEY — or connect a local **Ollama / OpenAI-compatible** server on your LAN with no API KEY required:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

On TV, scan a QR code with your phone on the same Wi-Fi to paste API KEYs or sign in effortlessly; on phones and tablets, paste directly in the app.

If your AI stops responding, SubOverlay can move on to another AI you have set up. This is off by default: turn on **Switch to another AI when unavailable** in **AI API**. The subtitle text is then also sent to that AI, which may charge you.

<p align="center"><img src="docs/screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacy & Security First

- **Encrypted on-device storage:** all AI API KEYs and media server tokens are encrypted locally with **AndroidKeyStore AES-256-GCM** and never uploaded to any third-party server.
- **Online subtitle search disclosure:** when searching for online subtitles, the video title (or IMDb ID) is sent to the subtitle sites listed above; **Other Players (No Sign-in)** mode also sends the title to **Cinemeta** (Stremio's movie/TV database) first and only searches subtitle sites if matched. **Wikidata** may receive the IMDb ID to confirm a title, and a title that still cannot be identified may be sent to the AI engine you set up. **Your accounts, passwords, and API KEYs are never sent to these sites.**
- **Local-only QR pages:** phone companion pages listen only on your home LAN at a random one-time path and close immediately after use.
- **Ultra-lightweight (947 KB) & zero third-party libraries:** pure Java APK around 947 KB, supports **Android 9+ (Android TV / Google TV / Phone / Tablet)** & **Fire OS 7+**, open-source, no ads, no analytics, no trackers.

### 🌏 20 App Languages, 46 Subtitle Languages

Both the app interface and the phone QR pages are fully localized in:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, and 한국어.

You can choose from 46 subtitle languages: the 20 above, plus:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="docs/screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="docs/screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 First-Launch Setup (No Computer Needed)

SubOverlay needs 3 permissions to draw synced subtitles over your player (**Display over other apps**, **Notification access**, **Usage access**), plus optional **Install unknown apps** for in-app GitHub updates.

<p align="center"><img src="docs/screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android Phone & Tablet (No ADB Needed)

Android phones and tablets let you grant all permissions directly in system Settings — no Developer options or ADB needed:
1. Open **SubOverlay › Permissions & ADB Setup** and tap each permission to open the matching system screen and toggle **SubOverlay** on (**Display over other apps**, **Notification access**, **Usage access**, and optionally **Install unknown apps**).
2. *(Android 13+ sideloaded APK)* If a toggle is greyed out with *"Restricted setting"*, open **Android Settings › Apps › SubOverlay › ⋮ (top right) › Allow restricted settings**, then return to enable it.
3. *Tips:* on the same page, allow **Run in Background (Ignore Battery Optimization)** so the system doesn't close SubOverlay during long movies, and adjust subtitle height/size for landscape playback.

<p align="center"><img src="docs/screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="docs/screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (No Computer Needed)

#### Step 1: Turn on Developer options

Press **Home** on your remote and open TV Settings:
- **Fire TV:** Settings › My Fire TV *(or Device & Software)* › About — click the device name **7 times**.
- **Google TV / Android TV:** Settings › System › About — press OK **7 times** on **Android TV OS build**.

#### Step 2: Choose a method in Permissions & ADB Setup

- **Direct connection (Fire TV / Android TV)**
  1. In Developer options, turn on **ADB debugging** or **Network debugging**.
  2. In SubOverlay › **Permissions & ADB Setup**, select **Direct connection (Fire TV / Android TV)**.
  3. When the **Connection request (VPN)** appears, press **OK** (used once locally to reach this TV only, then closes automatically).
  4. When **"Allow USB debugging?"** appears, tick **Always allow** and press **OK**.

- **Pairing code (Google TV / Android 11+)**
  1. In Developer options, turn on **Wireless debugging**.
  2. In SubOverlay › **Permissions & ADB Setup**, select **Pairing code (Google TV / Android 11+)** and scan the QR code with your phone *(tap **Help** on the phone page for step-by-step instructions)*.
  3. Open **Wireless debugging › Pair device with pairing code** on TV and enter the 6-digit code on your phone. No VPN prompt is needed.

*Not sure which one?* Open **Wireless debugging**: if you see **"Pair device with pairing code"**, choose **Pairing code**; otherwise choose **Direct connection**.

## Get it

1. **Install the APK:** download `SubOverlay.apk` from this repository's **Releases** page (on TV, sideload via **Downloader** or `adb install`; on phones/tablets, tap the downloaded APK directly).
   - **On a TV:** open **Downloader** and enter the code **8502416**.
2. **Open SubOverlay**, pick your language, grant permissions (directly in Settings on phone/tablet, or via **Direct connection** / **Pairing code** on TV), sign in to your media platform or enable **Other Players (No Sign-in)**, and optionally configure an AI engine.
3. **Play a video** in any supported player — floating subtitles appear automatically.

Future updates can be checked and installed directly inside **About › Updates**.

<details>
<summary><b>Self-setup didn't work? Grant permissions from a computer</b></summary>

<br>

Replace `192.168.1.50` with your TV's IP address:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Permission | Why |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Draws floating subtitles over your media player |
| Notification access (`CaptionService`) | Reads the active media session clock for zero-delay sync (never reads notifications) |
| `GET_USAGE_STATS` | Detects when your media player is in the foreground so subtitles hide automatically elsewhere |
| `REQUEST_INSTALL_PACKAGES` | Optional — lets **About › Updates** install new GitHub releases directly |
| `cmd deviceidle whitelist` | Optional — keeps SubOverlay running in the background (no battery optimization) |

</details>

<details>
<summary><b>Build it yourself</b></summary>

<br>

Needs **JDK 17+** and the **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Clone kennethlo321/suboverlay, then:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Support SubOverlay

SubOverlay is free, open-source, with no ads and no tracking. If it improves your movie nights, a coffee helps keep it going!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Also by the same author

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="docs/icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV-style frosted glass home screen for Android TV & Fire TV, with no ads and no computer needed.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="docs/icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Bilibili client for Android TV in the same clean glass style.</td>
</tr>
</table>

## Credits and licences

- **[Stickman](https://github.com/MohamedNofal/stickman)** by [MohamedNofal](https://github.com/MohamedNofal), MIT ([licence](app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): the on-device ADB client, user-space TCP stack, and loopback VPN technique behind no-computer permission setup.
- **Logos**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](docs/licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](docs/licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Not affiliated with Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon, or Google. All trademarks belong to their respective owners.</sub>
</div>
