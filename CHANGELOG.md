# Changelog

## 1.1.3 · 2027-01-01

### Fixed

- **Subtitles cut off at the bottom of the TV:** when a subtitle went from one line to two, the second line could end up below the edge of the screen. Both lines now stay fully on screen, at every subtitle size and with two languages.

## 1.1.2 · 2026-12-31

### Added

- **26 more subtitle languages, 46 in total:** Albanian, Arabic, Bengali, Bosnian, Bulgarian, Catalan, Croatian, Danish, Estonian, Finnish, Greek, Hebrew, Hungarian, Kazakh, Latvian, Lithuanian, Macedonian, Malay, Norwegian, Persian, Romanian, Serbian, Slovak, Slovenian, Swedish and Tamil. Use them for the main or the secondary subtitle. The app itself stays in 20 languages.
- **Right-to-left subtitles:** Arabic, Hebrew and Persian are shown in the right direction, with punctuation in the right place.
- **Update window:** when a new version is out, a small window shows what's new and lets you install it or cancel. It appears once per version, and only if updates are set to check automatically.

### Changed

- **Subtitle language list:** English and Chinese come first, then all other languages from A to Z.
- **Subtitles without a language label** are now recognized in the new languages too, including similar ones such as Croatian, Bosnian and Serbian.
- **Older subtitle files** in the new languages are read with the right letters.
- **About page on phones:** the top card is tidier, both upright and sideways.
- The app is now about 954 KB, up from 923 KB.

### Fixed

- **Chinese, Japanese and Korean text** now uses the right letter shapes and punctuation for each language, even when your device is set to another language.
- Some Estonian subtitles were mistaken for Spanish.
- Many Albanian subtitles found online have wrong letters (ė and ē). SubOverlay now corrects them.

## 1.1.1 · 2026-12-31

### Added

- **Titles in any language:** when a movie or show has a foreign title, SubOverlay looks up its original title and searches for subtitles with that. If it still can't be identified and you have set up an AI, the title is sent to that AI to find the original one.

### Changed

- **Kodi on the same device no longer needs an address or password.** Open Kodi, then press **Connect** under **Platforms › Kodi**.
- The app is now about 923 KB, up from 886 KB.

### Fixed

- **Kodi:** subtitles did not appear, and episodes and files played from a folder were not recognized.
- **Nuvio and other players:** season and episode numbers are now read in all 20 languages, such as "T1 E2" in Spanish.
- **Movies and shows with the same name** are now told apart by episode title, year and length, so you no longer get subtitles from the wrong one.

## 1.1 · 2026-12-30

### Added

- **Phones and tablets:** SubOverlay now also runs on Android phones and tablets, with subtitles in picture-in-picture.
- **Players that need no sign-in:** VLC, mpv, Next Player, Nuvio and 12 more, or any other installed app you choose.
- **Silo** joins Emby, Jellyfin, Kodi, Plex and Stremio.
- **Subtitles from your own files:** reads text subtitles inside MKV, WebM, MP4, M4V and MOV files, and SRT, ASS, SSA and VTT files next to the video.
- **Pick or search yourself:** choose another subtitle for the video that is playing.
- **12 colors and sizes from 50% to 200%** for each subtitle.
- **More subtitle sites:** Subvault and Podnapisi, plus SubDL and SubSource with your own free key.
- **Six more AI choices (20 in total):** Cerebras, DeepL, MiniMax, NVIDIA NIM, SiliconFlow, and Ollama or any OpenAI-compatible server.
- **Optional switch to another AI** when the first one stops responding. It is off by default.
- **On-screen messages** that say what is happening while subtitles load, are searched for or are translated.
- **Subtitle cache settings:** how much space to use and how long to keep subtitles.

### Changed

- The app is now about 886 KB, up from 487 KB.

### Fixed

- On TVs with little memory, SubOverlay could be closed by the system after a video ended, so the next one started without subtitles.
- The main subtitle no longer covers picture subtitles in the same language that your player already shows.

## 1.0 · 2026-12-28

- **Zero-delay floating dual subtitles**: Real-time playback sync across Emby, Jellyfin, Kodi, Plex, and Stremio with 6 screen heights, 4 font sizes, independent top/bottom placement, and instant remote timing offset.
- **Online subtitle search & FFsubsync alignment**: Automatic OpenSubtitles and Xunlei lookup with automatic timeline alignment (FFsubsync) before falling back to AI translation.
- **14 AI translation engines**: Bring your own API key for ChatGPT, Claude, Cohere, DeepSeek, Doubao, Gemini, Grok, Groq, Kimi, Mistral, OpenRouter, Perplexity, Qwen, or Zhipu GLM, with a 7-day local translation cache.
- **No-computer ADB setup**: Grant all required TV permissions directly on-device via Direct connection (Fire TV / Android TV) or Pairing code (Google TV / Android 11+) with a built-in phone Help guide.
- **On-device AES-256-GCM encryption**: All AI API keys and media server tokens are stored encrypted locally via AndroidKeyStore and sent only directly to your chosen AI provider or media server — never to any other server.
- **Ultra-lightweight (~487 KB) & 20 languages**: Pure Java zero-dependency APK (~487 KB) for Android 9+ (Android TV / Google TV) & Fire OS 7+ with full localization across both TV UI and LAN QR phone pages, plus built-in GitHub Releases updater and What's New dialog.
