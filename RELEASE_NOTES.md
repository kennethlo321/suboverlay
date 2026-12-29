# SubOverlay v1.0

Zero-delay dual floating subtitles for **Android 9+ (Android TV / Google TV)** and **Fire OS 7+ (Fire TV)** — only **~487 KB**, free, open-source, zero ads, no computer needed.

### Highlights
- **5 Media Platforms**: Emby, Jellyfin, Kodi, Plex, and Stremio.
- **Dual Subtitles, Your Way**: 20 subtitle languages, 6 screen heights, 4 font sizes, combined or independent top/bottom overlay, and live timing offset from your remote.
- **Smart, Token-Saving Pipeline**:
  - Uses existing server subtitle tracks directly in Auto mode (**zero online search, zero AI tokens**).
  - Searches **OpenSubtitles** & **Xunlei** with **FFsubsync** auto-alignment when Main subtitles are missing, falling back to AI translation only when needed.
  - Caches downloaded & AI-translated subtitles locally for **7 days**.
- **14 AI Providers**: ChatGPT, Claude, Cohere, DeepSeek, Doubao, Gemini, Grok, Groq, Kimi, Mistral, OpenRouter, Perplexity, Qwen, and Zhipu GLM.
- **No-Computer Setup**: Grant permissions directly on TV via **Direct connection (Fire TV / Android TV)** or **Pairing code (Google TV / Android 11+)**, with a built-in **Help** guide on the phone QR page.
- **Ultra-Lightweight (~487 KB) & Private**: Pure Java APK around **487 KB** with zero third-party dependencies (requires **Android 9+** / **Fire OS 7+**). All AI API keys and platform tokens are stored encrypted locally with **AndroidKeyStore AES-256-GCM** and sent only directly to your chosen AI provider or media server.
- **20 Languages**: Full localization on both TV and phone QR companion pages.

### Install
1. Download **`SubOverlay.apk`** below and install it on your Android TV / Google TV / Fire TV.
2. Follow the first-launch guide to enable Developer options and complete permission setup via **Direct connection** or **Pairing code**.
3. Sign in to your media platform (required so SubOverlay can read embedded tracks and accurate video metadata) and start watching!

---

### 繁體中文簡介（v1.0 正式發佈）
- **支援 5 大媒體平台**：Emby、Jellyfin、Kodi、Plex、Stremio 零延遲雙語懸浮字幕。
- **聰明省 Token 機制**：預設「自動」模式下，影片已有主／副字幕時直接讀取顯示（零搜尋、零 AI 消耗）；缺少主字幕時先上網搜尋並以 FFsubsync 自動對齊，找不到或對齊失敗才出動 AI 翻譯，並提供 7 天本機快取。
- **支援 14 大 AI 翻譯引擎**，所有 API Key 與平台權杖均以 **AndroidKeyStore AES-256-GCM** 加密儲存於本機電視，僅直接傳送至你所選的 AI 供應商或媒體伺服器。
- **全程免電腦授權**：支援「直接連線（Fire TV / Android TV）」與「配對碼連線（Google TV / Android 11+）」，手機掃碼頁內建 20 語言 **說明** 新手教學。
- **超輕量 ~487 KB & 支援 Android 9+**：純 Java 編寫、零第三方依賴，安裝檔僅約 **487 KB**，支援 **Android 9+（Android TV / Google TV）** 與 **Fire OS 7+**，完整 20 種語言，關閉「浮動字幕」即徹底停止背景服務。
