https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="SubOverlay 橫幅" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Android TV、Fire TV、Android 手機與平板適用的零延遲雙語懸浮字幕助手。

跨平台支援 41 款播放器（Emby、Jellyfin、Kodi、Plex、Silo、Stremio、19 款第三方客戶端與 16 款免登入播放器），結合線上字幕搜尋（FFsubsync 自動對齊）與 20 大 AI 翻譯引擎。
免費、開源、零廣告、全程免電腦設定。

[English](../../README.md) · **繁體中文** · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / 手機 / 平板)` · `Fire OS 7+` · `免 Root` · `全程免電腦` · `46 種字幕語言`

</div>

## 運作原理

在預設的「**自動**」模式下，SubOverlay 會依照以下順序取得字幕：

1. **影片原有的字幕**：如果已經有你要的語言，就直接顯示，不會上網搜尋，也不會使用 AI。
2. **線上搜尋**：如果沒有你要的語言，才會到字幕網站搜尋。
3. **AI 翻譯**：如果網路上也找不到合適的字幕，才會由你設定的 AI 翻譯影片原有的字幕。

- **與影片同步**：字幕顯示在播放器上方的獨立圖層，並跟隨播放器的播放位置，暫停或跳轉時都能保持同步，不會更動你的影片。
- **時間對齊**：線上字幕會與影片原有的字幕比對，再自動調整時間。
- **AI 翻譯方式**：從畫面上正在播放的台詞開始，再繼續往後翻譯。翻譯好的台詞會存在裝置上，重播時不必再用一次 AI。
- **第二種語言**：如果影片沒有這種語言的字幕，會直接由 AI 翻譯。

## 為什麼選擇 SubOverlay

### 🎬 零延遲雙語懸浮字幕（支援 41 款播放器）

即時跟隨系統播放時鐘，支援 **Android TV、Fire TV、Android 手機與平板**：

- **6 大官方媒體伺服器平台**：Emby、Jellyfin、Kodi、Plex、Silo、Stremio。
- **19 款第三方伺服器客戶端**：Streamyfin、Plezy、Findroid、Wholphin、Fladder、Moonfin、DUNE、Litefin、AFinity、Navigator、OpalPlayer、VoidTV、JellyCine、Swiftly、Jellybeam、JellyPlay、Zerk-Play、Serenity、Maven's Kodi。你用的應用程式不在清單上？登入平台後，可在「**其他應用程式**」自行加入。
- **16 款「其他播放器（免登入）」＋自訂應用程式**：Nuvio、Next Player、VLC、mpv、Just Player、mpvKt、Kazumi、AnymeX、Dartotsu、mpvEx、mpvRx、REX-Player、Shiru、Only Player、LocalViewer、mpvium，另可透過「**+ 選擇其他已安裝應用程式**」自行加入裝置上的任何播放器。
- **主字幕與副字幕**支援 46 種語言，可上下合併顯示，亦可獨立分離於螢幕頂部與底部；提供 **6 段螢幕高度**、**50% 至 200% 的字幕大小**、**12 種顏色**與即時**字幕時間軸微調**。
- **讀取你自己檔案的字幕**：可讀取 **MKV、WebM、MP4、M4V、MOV** 影片內的文字字幕，以及影片旁邊的 **SRT、ASS、SSA、VTT** 字幕檔，支援裝置與 USB 儲存裝置。適用於免登入播放器，預設關閉：請在**播放平台 › 其他播放器**開啟，並允許存取檔案。
- **手機與平板子母畫面（PiP）字幕**：在手機或平板以子母畫面縮小播放影片時，懸浮字幕仍會同步顯示，邊看片邊處理其他事項也不中斷。
- **零資源浪費**：關閉「浮動字幕」開關後，所有背景服務會徹底停止，不佔用裝置記憶體與電量。

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 字幕運作原理（登入 vs 免登入、線上搜尋與 AI Token 說明）

所有字幕取得與翻譯流程皆以透明、省 Token 為原則：

1. **一定要登入媒體伺服器嗎？**
   **不一定。** SubOverlay 提供兩種模式：
   - **媒體伺服器 API 模式**（**Emby、Jellyfin、Kodi、Plex、Silo、Stremio** 及 19 款第三方客戶端）：登入後可讀取影片內嵌文字字幕軌、IMDb ID 與準確季／集數，同時支援零 Token 內嵌字幕與 AI 翻譯。同一裝置上的 Kodi 不需要網址或密碼：開啟 Kodi，再在 SubOverlay 按「**連線並登入**」即可。
   - **其他播放器（免登入）模式**（VLC、mpv、Next Player、Nuvio 等 16 款預設或自行挑選的播放器）：無需登入任何伺服器。播放時會將片名傳送至 **Cinemeta** 比對是否為電影或影集（任何語言的片名都適用；**Wikidata** 只用 IMDb ID 核對，不會收到片名），**僅在比對成功時**才會向線上字幕庫（**OpenSubtitles、Subvault、Podnapisi、迅雷**，以及已設定的 **SubDL／SubSource**）搜尋字幕。未比對到的私人或家庭影片，片名不會傳送到其他字幕網站。如果檔案已有你需要的字幕，片名完全不會傳送。需要 AI 翻譯時，字幕文字只會傳送到你選擇的 AI 引擎。如果仍然無法辨認影片，且你已設定 AI 引擎，片名會傳送給該引擎以找出原片名；影片檔名、相機檔名，以及短於 20 分鐘的影片都不會因此傳送。

2. **影片本身已經有我想要的主字幕與副字幕，還會上網搜尋或出動 AI 嗎？**
   **不會（在預設「自動」模式下）。** SubOverlay 會直接從你的伺服器下載現有文字字幕軌，自動做 400 毫秒內時間軸貼齊並顯示在你設定的位置——**不搜尋線上字幕、不呼叫 AI、零 Token 消耗**。（若你選擇繁體中文而伺服器只有簡體中文，會在本機免費即時轉成繁體。）
   *來源優先順序選項*：選擇「**優先線上搜尋**」時，即使影片已有內嵌字幕仍會先上網搜尋；選擇「**優先 AI 翻譯**」時，有內嵌文字字幕會優先交由 AI 翻譯，沒有內嵌文字字幕時仍會自動搜尋線上字幕。

3. **在「自動」模式下，缺少字幕時會怎麼處理？**
   - **缺少主字幕**：先搜尋線上字幕庫——免 KEY 來源：**OpenSubtitles**、**Subvault**（只限劇集）、**Podnapisi**、**迅雷**；可選免費 KEY 來源：**SubDL**、**SubSource**。若同時開啟副字幕且已設定 AI 引擎，線上字幕必須通過 **FFsubsync** 時間軸自動對齊（信心值 ≥ 0.65）才會採用，避免雙語錯位；若找不到或對齊失敗，才退回使用 **AI 翻譯**影片原有的文字字幕軌。
   - **已有主字幕、但缺少副字幕**：主字幕使用影片原有軌，副字幕直接交由 **AI 翻譯**生成。
   - **影片完全沒有文字字幕軌**（例如只有 PGS 圖片字幕）：直接搜尋線上字幕；如果找到的線上字幕不是你選擇的語言，且已設定 AI 引擎，SubOverlay 會使用 **AI 翻譯**（並消耗 Token）。
   - **自訂本機快取＋快轉優先翻譯**：下載與 AI 翻譯完成的字幕會儲存在本機快取（預設 **7 天、100 MB**，可自行設定 **1 至 90 天或永不刪除**、容量 **50 MB 至 2 GB**，並支援**一鍵清除**），重播或續播絕不重複消耗 Token；拖曳進度條快轉時，會優先翻譯目前播放位置附近的台詞，不必等待整部翻完。
   - **想換另一個字幕？** 播放影片時，開啟「**字幕來源 › 目前影片：手動選擇／搜尋字幕**」，即可自行選擇或上網搜尋。

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 支援 20 大 AI 翻譯引擎

自帶 API KEY 自由切換，亦可直接連接家中區網的 **Ollama / 自訂 OpenAI 相容端點**（免 API KEY）：

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · 豆包 (Doubao) · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / 自訂 · OpenRouter · Perplexity · 通義千問 (Qwen) · 硅基流動 (SiliconFlow) · 智譜 GLM**

在電視上可用同一 Wi-Fi 的手機掃描 QR Code 輕鬆貼上 API KEY 或登入平台；在手機與平板上則可直接貼上完成設定。

如果 AI 沒有回應，SubOverlay 可以改用你設定好的其他 AI。這項功能預設關閉，請在「**AI API**」開啟「**AI 無法使用時，自動改用其他 AI**」。開啟後，字幕文字也會傳送到該 AI，並可能產生費用。

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 隱私與安全優先

- **本機硬體級加密**：所有 AI API KEY 與媒體平台登入權杖均透過 **AndroidKeyStore AES-256-GCM** 加密儲存於本機，絕不上傳任何第三方伺服器。
- **線上搜尋資料傳輸說明**：搜尋線上字幕時，片名（或 IMDb ID）會傳送到上述字幕網站；**其他播放器（免登入）** 模式也會先將片名傳送到 **Cinemeta**（Stremio 電影與劇集資料庫），僅在比對成功時才繼續向字幕網站搜尋。**Wikidata** 可能會收到 IMDb ID 以核對片名；仍然無法辨認的片名則可能會傳送給你設定的 AI 引擎。**你的帳號、密碼與 API KEY 絕不會傳送給這些網站。**
- **純區網掃碼頁**：手機輔助頁僅在顯示 QR Code 時短暫開啟於家中區域網路的隨機一次性路徑，完成即關閉。
- **超輕量約 947 KB、零第三方依賴**：純 Java 編寫、安裝檔僅約 947 KB，支援 **Android 9+（Android TV / Google TV / 手機 / 平板）** 與 **Fire OS 7+**，開源、無廣告、無分析追蹤。

### 🌏 20 種介面語言、46 種字幕語言

應用程式介面與掃碼後的手機輔助頁均完整支援 20 種語言：
English、繁體中文、简体中文、Bahasa Indonesia、Čeština、Deutsch、Español、Français、Italiano、Nederlands、Polski、Português (Brasil)、Tiếng Việt、Türkçe、Русский、Українська、हिन्दी、ไทย、日本語、한국어。

字幕語言共有 46 種，除以上 20 種外，還有：
Bahasa Melayu、Bosanski、Català、Dansk、Eesti、Hrvatski、Latviešu、Lietuvių、Magyar、Norsk bokmål、Română、Shqip、Slovenčina、Slovenščina、Srpski、Suomi、Svenska、Ελληνικά、Български、Қазақша、Македонски、עברית、العربية、فارسی、বাংলা、தமிழ்。

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 首次啟動設定（全程免電腦）

SubOverlay 需要 3 項系統權限以在播放器上層同步顯示字幕（**顯示在其他應用程式上層**、**通知存取權**、**使用情況存取權**），另可選授予**安裝未知應用程式**以於應用程式內直接安裝 GitHub 更新。

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android 手機與平板（無需 ADB）

手機與平板可直接在系統設定中手動開啟所有權限，完全不需要開開發人員選項或 ADB：
1. 打開 **SubOverlay › 權限與 ADB 設定**，依序點選各項權限跳轉至系統設定頁並開啟 **SubOverlay**（**顯示在其他應用程式上層**、**通知存取權**、**使用情況存取權**，以及選填的**安裝未知應用程式**）。
2. *（Android 13+ 側載 APK 提示）* 若開關呈現灰色並顯示「受限制的設定」，請前往 **Android 設定 › 應用程式 › SubOverlay › 右上角 ⋮ › 允許受限制的設定**，再回來開啟即可。
3. *使用建議*：在同一頁面允許「**背景執行（略過電池最佳化）**」，以免長時間看片時 SubOverlay 被系統關閉；橫向全螢幕播放時可微調字幕大小與高度。

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV（全程免電腦）

#### 第 1 步：開啟「開發人員選項」（Developer options）

先按遙控器主頁鍵進入電視設定：
- **Fire TV**：設定 › 我的 Fire TV（部分電視為 Device & Software）› 關於，在裝置名稱上連按確定 **7 下**。
- **Google TV / Android TV**：設定 › 系統 › 關於，在「**Android TV 作業系統版本**」上連按確定 **7 下**。

#### 第 2 步：在「權限與 ADB 設定」選擇一種方式

- **直接連線（Fire TV / Android TV）**
  1. 在「開發人員選項」開啟 **ADB 偵錯** 或 **網路偵錯**。
  2. 進入 SubOverlay › **權限與 ADB 設定**，選擇 **直接連線（Fire TV / Android TV）**。
  3. 出現 **連線要求（VPN）** 時按 **確定**（僅使用一次且只連接本機電視，授權完自動關閉）。
  4. 出現「**允許 USB 偵錯嗎？**」時勾選 **一律允許** 並按 **確定**。

- **配對碼連線（Google TV / Android 11+）**
  1. 在「開發人員選項」開啟 **無線偵錯**。
  2. 進入 SubOverlay › **權限與 ADB 設定**，選擇 **配對碼連線（Google TV / Android 11+）** 並用手機掃描 QR Code（手機頁右上角有 **說明** 按鈕可看完整圖文步驟）。
  3. 在電視進入 **無線偵錯 › 使用配對碼配對裝置**，於手機輸入 6 位數配對碼即可自動完成授權，無需 VPN。

*不確定選哪一種？* 打開 **無線偵錯**：若看到「**使用配對碼配對裝置**」就選 **配對碼連線**；沒有就選 **直接連線**。

## 安裝方式

1. **下載並安裝 APK**：前往本專案的 **Releases** 頁面下載 `SubOverlay.apk`（電視可透過 **Downloader** 或 `adb install` 安裝；手機與平板直接點擊 APK 安裝即可）。
   - **電視**：開啟 **Downloader**，輸入代碼 **8502416**。
2. **開啟 SubOverlay**，選擇語言並完成權限授權（手機／平板直接於系統設定開啟；電視透過 **直接連線** 或 **配對碼連線**），登入媒體平台或啟用 **其他播放器（免登入）**，並依需要設定 AI 引擎。
3. **開始看片**：打開任何支援的播放器播放影片，懸浮字幕即會自動出現。

日後版本可直接在 **關於 › 更新方式** 檢查並一鍵安裝。

<details>
<summary><b>自動授權失敗？改用電腦授予權限</b></summary>

<br>

請將 `192.168.1.50` 換成你電視的 IP 位址：

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| 權限 | 用途 |
|---|---|
| `SYSTEM_ALERT_WINDOW` | 在播放器畫面上層繪製懸浮字幕 |
| 通知存取權（`CaptionService`） | 讀取系統媒體播放進度以達零延遲同步（絕不讀取通知內容） |
| `GET_USAGE_STATS` | 偵測播放器是否在前景顯示，離開影片時自動隱藏字幕 |
| `REQUEST_INSTALL_PACKAGES` | 選填——讓「關於 › 更新方式」能直接安裝 GitHub 新版 APK |
| `cmd deviceidle whitelist` | 選填——讓 SubOverlay 在背景持續執行（不受電池最佳化限制） |

</details>

<details>
<summary><b>自行編譯</b></summary>

<br>

需要 **JDK 17+** 與 **Android SDK**（compileSdk 35，minSdk 28）：

```powershell
# 複製 kennethlo321/suboverlay 後執行：
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ 支持 SubOverlay

SubOverlay 完全免費、開源、沒有廣告也沒有追蹤。如果它讓你看片更輕鬆，歡迎請我喝杯咖啡支持持續開發！

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 同作者其他作品

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 風格毛玻璃 Android TV / Fire TV 桌面，零廣告、全程免電腦。</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>同款玻璃風格的 Android TV Bilibili 客戶端。</td>
</tr>
</table>

## 致謝與授權

- **[Stickman](https://github.com/MohamedNofal/stickman)**（作者 [MohamedNofal](https://github.com/MohamedNofal)），MIT 授權（[授權條款](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)）：本機 ADB 客戶端、使用者空間 TCP 堆疊與免電腦迴路 VPN 技術來源。
- **標誌**：[LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>與 Emby、Jellyfin、Kodi、Plex、Silo、Stremio、Amazon 或 Google 無關。所有商標均歸其各自擁有者所有。</sub>
</div>
