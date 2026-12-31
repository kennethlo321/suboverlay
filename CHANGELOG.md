# Changelog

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
