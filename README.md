<div align="center">

<img src="docs/banner.webp" alt="SubOverlay banner" width="360">

# SubOverlay

### Zero-delay dual floating subtitles for Android TV & Fire TV.

Bilingual subtitles, online search with FFsubsync alignment, and 14 AI translation engines — across Emby, Jellyfin, Kodi, Plex, and Stremio.
Free, open-source, no ads, no computer needed.

**English** · [繁體中文](docs/readme/README.zh-TW.md) · [简体中文](docs/readme/README.zh-CN.md) · [Bahasa Indonesia](docs/readme/README.id.md) · [Čeština](docs/readme/README.cs.md) · [Deutsch](docs/readme/README.de.md) · [Español](docs/readme/README.es.md) · [Français](docs/readme/README.fr.md) · [Italiano](docs/readme/README.it.md) · [Nederlands](docs/readme/README.nl.md) · [Polski](docs/readme/README.pl.md) · [Português (Brasil)](docs/readme/README.pt-BR.md) · [Tiếng Việt](docs/readme/README.vi.md) · [Türkçe](docs/readme/README.tr.md) · [Русский](docs/readme/README.ru.md) · [Українська](docs/readme/README.uk.md) · [हिन्दी](docs/readme/README.hi.md) · [ไทย](docs/readme/README.th.md) · [日本語](docs/readme/README.ja.md) · [한국어](docs/readme/README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `No Root` · `No Computer Needed` · `20 Languages`

</div>

## Why SubOverlay

### 🎬 Zero-delay dual floating subtitles

Follows your player's live playback clock across **Emby, Jellyfin, Kodi, Plex, and Stremio**.

- **Main & Secondary subtitles** in 20 languages, displayed together or split independently (top & bottom).
- **6 screen heights**, **4 font sizes**, and instant **timing offset** adjustment with your remote.
- **Zero wasted resources:** turn **Floating Subtitles** off and every background service stops completely.

<p align="center"><img src="docs/screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="docs/screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 How Subtitles Work (Platform Sign-in, Online Search & AI Tokens)

Everything is designed to be transparent and avoid wasting AI tokens:

1. **Do I need to sign in to a media platform?**
   **Yes.** Android's media session only exposes the video title and duration — not embedded subtitle tracks, IMDb IDs, or season/episode metadata. Signing in to your player platform (**Emby, Jellyfin, Kodi, Plex, or Stremio**) lets SubOverlay fetch embedded tracks and exact movie/episode details. Players that are not signed in are ignored.

2. **The video already has my Main & Secondary subtitles — does it search online or use AI?**
   **No (in default Auto mode).** SubOverlay downloads the existing text tracks straight from your server, snaps the secondary timeline within 400 ms, and renders them at your chosen positions — **no online search, no AI calls, zero tokens spent**. (If you pick Traditional Chinese and the server only has Simplified Chinese, it converts locally for free.)
   *Exception:* if you manually switch **Source Priority** to **Online Search First**, it searches online first even when embedded tracks exist.

3. **In Auto mode, what happens when subtitles are missing?**
   - **Missing Main subtitle:** searches **OpenSubtitles** and **Xunlei** first. If Secondary subtitle + an AI API key are both active, online results must pass **FFsubsync** timing alignment (confidence ≥ 0.65) so both languages stay in sync; if no match is found or alignment fails, it falls back to **AI translation** using an embedded text track as the source.
   - **Have Main, missing Secondary:** uses the embedded Main track and translates the Secondary subtitle with **AI**.
   - **No embedded text tracks at all** (e.g. PGS image subtitles only): searches online subtitles directly; AI translation is not invoked without a text source track.
   - **7-day local cache:** downloaded and AI-translated subtitles are cached locally on your TV for 7 days, so replaying or resuming never spends tokens twice.

<p align="center"><img src="docs/screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="docs/screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 AI Translation Engines

Bring your own API key and pick any provider:
**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

Paste API keys or sign in to platforms effortlessly by scanning a QR code with your phone on the same Wi-Fi.

<p align="center"><img src="docs/screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacy & Security First

- **Encrypted on-device storage:** all AI API keys and media server tokens are encrypted locally with **AndroidKeyStore AES-256-GCM** and never uploaded to any third-party server.
- **Local-only QR pages:** phone companion pages listen only on your home LAN at a random one-time path and close immediately after use.
- **Ultra-lightweight (~487 KB) & zero third-party libraries:** pure Java APK around 487 KB (< 1 MB), supports Android 9+ (Android TV / Google TV) & Fire OS 7+, open-source, no ads, no analytics, no trackers.

### 🌏 20 Languages

Both the TV interface and the phone QR pages are fully localized in:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, and 한국어.

<p align="center"><img src="docs/screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="docs/screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 First-Launch Setup (No Computer Needed)

SubOverlay needs 3 permissions to draw synced subtitles over your player (**Display over other apps**, **Notification access**, **Usage access**), plus optional **Install unknown apps** for in-app GitHub updates. You can grant them directly on your TV — no PC required.

<p align="center"><img src="docs/screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Step 1: Turn on Developer options

Press **Home** on your remote and open TV Settings:
- **Fire TV:** Settings › My Fire TV *(or Device & Software)* › About — click the device name **7 times**.
- **Google TV / Android TV:** Settings › System › About — press OK **7 times** on **Android TV OS build**.

### Step 2: Choose a method in Permissions & ADB Setup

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

1. **Install the APK:** download `SubOverlay.apk` from this repository's **Releases** page (or sideload via **Downloader** / `adb install`).
2. **Open SubOverlay**, pick your language, grant permissions via **Direct connection** or **Pairing code**, sign in to your media platform, and optionally add an AI API key.
3. **Play a video** in Emby, Jellyfin, Kodi, Plex, or Stremio — floating subtitles appear automatically.

Future updates can be checked and installed directly inside **About › Updates** on your TV.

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
```

| Permission | Why |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Draws floating subtitles over your media player |
| Notification access (`CaptionService`) | Reads the active media session clock for zero-delay sync (never reads notifications) |
| `GET_USAGE_STATS` | Detects when your media player is in the foreground so subtitles hide automatically elsewhere |
| `REQUEST_INSTALL_PACKAGES` | Optional — lets **About › Updates** install new GitHub releases directly |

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

<div align="center">
<br>
<sub>Not affiliated with Emby, Jellyfin, Kodi, Plex, Stremio, Amazon, or Google. All trademarks belong to their respective owners.</sub>
</div>
