<div align="center">

<img src="../banner.webp" alt="SubOverlay 橫幅" width="360">

# SubOverlay

### Android TV 與 Fire TV 專用的零延遲雙語懸浮字幕助手。

跨平台支援 Emby、Jellyfin、Kodi、Plex 與 Stremio，結合線上字幕搜尋（FFsubsync 自動對齊）與 14 大 AI 翻譯引擎。
免費、開源、零廣告、全程免電腦設定。

[English](../../README.md) · **繁體中文** · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `免 Root` · `全程免電腦` · `20 種語言`

</div>

## 為什麼選擇 SubOverlay

### 🎬 零延遲雙語懸浮字幕

即時跟隨系統播放時鐘，跨平台支援 **Emby、Jellyfin、Kodi、Plex 與 Stremio**。

- **主字幕與副字幕**支援 20 種語言，可上下合併顯示，亦可獨立分離於螢幕頂部與底部。
- **6 段螢幕高度**、**4 種字體大小**，並可用遙控器即時微調**字幕時間軸**。
- **零資源浪費**：關閉「浮動字幕」開關後，所有背景服務會徹底停止，絕不白白佔用電視記憶體與效能。

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 字幕運作原理（平台登入、線上搜尋與 AI Token 說明）

所有字幕取得與翻譯流程皆以透明、省 Token 為原則：

1. **不登入媒體平台會有字幕嗎？**
   **不會。** Android 系統的播放資訊只會提供片名與時長，不包含影片的內嵌字幕軌、IMDb ID 或劇集季／集數。登入你使用的媒體平台（**Emby、Jellyfin、Kodi、Plex 或 Stremio**）後，SubOverlay 才能讀取內嵌字幕與準確影片資料；未登入的播放器會被忽略。

2. **影片本身已經有我想要的主字幕與副字幕，還會上網搜尋或出動 AI 嗎？**
   **不會（在預設「自動」模式下）。** SubOverlay 會直接從你的伺服器下載現有文字字幕軌，自動做 400ms 內時間軸貼齊並顯示在你設定的位置——**不搜尋線上字幕、不呼叫 AI、零 Token 消耗**。（若你選擇繁體中文而伺服器只有簡體中文，會在本機免費即時轉成繁體。）
   *例外情況*：若你手動將「來源優先順序」改為「優先網上搜尋」，則即使影片已有內嵌字幕，仍會先上網搜尋。

3. **在「自動」模式下，缺少字幕時會怎麼處理？**
   - **缺少主字幕**：先搜尋 **OpenSubtitles** 與 **迅雷字幕**。若同時開啟副字幕且已填寫 AI API Key，線上字幕必須通過 **FFsubsync** 時間軸自動對齊（信心值 ≥ 0.65）才會採用，避免雙語錯位；若找不到或對齊失敗，才退回使用 **AI 翻譯**影片原有的文字字幕軌。
   - **已有主字幕、但缺少副字幕**：主字幕使用影片原有軌，副字幕直接交由 **AI 翻譯**生成。
   - **影片完全沒有文字字幕軌**（例如只有 PGS 圖片字幕或無字幕）：直接搜尋線上字幕；因沒有文字底稿，不會呼叫 AI。
   - **7 天本機快取**：下載與 AI 翻譯完成的字幕都會儲存在電視本機快取 7 天，重播或續播絕不重複消耗 Token。

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 支援 14 大 AI 翻譯引擎

自帶 API Key，自由切換喜好的 AI 服務商：
**ChatGPT · Claude · Cohere · DeepSeek · 豆包 (Doubao) · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · 通義千問 (Qwen) · 智譜 GLM**

用同一 Wi-Fi 下的手機掃描 QR Code，即可輕鬆貼上 API Key 或完成平台登入，不必用電視遙控器慢慢打字。

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 隱私與安全優先

- **本機硬體級加密**：所有 AI API Key 與媒體平台登入權杖均透過 **AndroidKeyStore AES-256-GCM** 加密儲存於本機電視，絕不上傳任何第三方伺服器。
- **純區網掃碼頁**：手機輔助頁僅在顯示 QR Code 時短暫開啟於家中區域網路的隨機一次性路徑，完成即關閉。
- **超輕量約 487 KB、零第三方依賴**：純 Java 編寫、安裝檔僅約 487 KB（不到 0.5 MB），支援 Android 9+（Android TV / Google TV）與 Fire OS 7+，開源、無廣告、無分析追蹤。

### 🌏 完整 20 種語言

電視介面與掃碼後的手機輔助頁均完整支援 20 種語言：
English、繁體中文、简体中文、Bahasa Indonesia、Čeština、Deutsch、Español、Français、Italiano、Nederlands、Polski、Português (Brasil)、Tiếng Việt、Türkçe、Русский、Українська、हिन्दी、ไทย、日本語、한국어。

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 首次啟動設定（全程免電腦）

SubOverlay 需要 3 項系統權限以在播放器上層同步顯示字幕（**顯示在其他應用程式上層**、**通知存取**、**使用情況存取**），另可選授予**安裝未知應用程式**以於 App 內直接安裝 GitHub 更新。全程可在電視上完成，無需電腦。

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 第 1 步：開啟「開發人員選項」（Developer options）

先按遙控器主頁鍵進入電視設定：
- **Fire TV**：設定 › 我的 Fire TV（部分電視為 Device & Software）› 關於，在裝置名稱上連按確定 **7 下**。
- **Google TV / Android TV**：設定 › 系統 › 關於，在「**Android TV 作業系統版本**」上連按確定 **7 下**。

### 第 2 步：在「權限與 ADB 設定」選擇一種方式

- **直接連線（Fire TV / Android TV）**
  1. 在「開發人員選項」開啟 **ADB 偵錯** 或 **網路偵錯**。
  2. 進入 SubOverlay › **權限與 ADB 設定**，選擇 **直接連線（Fire TV / Android TV）**。
  3. 出現 **連線要求（VPN）** 時按 **確定**（僅使用一次且只連接本機電視，授權完自動關閉）。
  4. 出現 **「允許 USB 偵錯嗎？」** 時勾選 **一律允許** 並按 **確定**。

- **配對碼連線（Google TV / Android 11+）**
  1. 在「開發人員選項」開啟 **無線偵錯**。
  2. 進入 SubOverlay › **權限與 ADB 設定**，選擇 **配對碼連線（Google TV / Android 11+）** 並用手機掃描 QR Code（手機頁右上角有 **說明** 按鈕可看完整圖文步驟）。
  3. 在電視進入 **無線偵錯 › 使用配對碼配對裝置**，於手機輸入 6 位數配對碼即可自動完成授權，無需 VPN。

*不確定選哪一種？* 打開 **無線偵錯**：若看到「**使用配對碼配對裝置**」就選 **配對碼連線**；沒有就選 **直接連線**。

## 安裝方式

1. **下載並安裝 APK**：前往本專案的 **Releases** 頁面下載 `SubOverlay.apk`（或透過電視上的 **Downloader** / `adb install` 安裝）。
2. **開啟 SubOverlay**，選擇語言並透過 **直接連線** 或 **配對碼連線** 完成權限授權，登入媒體平台並依需要填入 AI API Key。
3. **開始看片**：打開 Emby、Jellyfin、Kodi、Plex 或 Stremio 播放影片，懸浮字幕即會自動出現。

日後版本可直接在電視上的 **關於 › 更新方式** 檢查並一鍵安裝。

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
```

| 權限 | 用途 |
|---|---|
| `SYSTEM_ALERT_WINDOW` | 在播放器畫面上層繪製懸浮字幕 |
| 通知存取（`CaptionService`） | 讀取系統媒體播放進度以達零延遲同步（絕不讀取通知內容） |
| `GET_USAGE_STATS` | 偵測播放器是否在前景顯示，離開影片時自動隱藏字幕 |
| `REQUEST_INSTALL_PACKAGES` | 選填——讓「關於 › 更新」能直接安裝 GitHub 新版 APK |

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

SubOverlay 完全免費、開源、沒有廣告也沒有追蹤。如果它讓你在客廳看片更輕鬆，歡迎請我喝杯咖啡支持持續開發！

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

<div align="center">
<br>
<sub>與 Emby、Jellyfin、Kodi、Plex、Stremio、Amazon 或 Google 無關。所有商標均歸其各自擁有者所有。</sub>
</div>
