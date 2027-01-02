https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="SubOverlay 横幅" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Android TV、Fire TV、Android 手机与平板适用的零延迟双语悬浮字幕助手。

跨平台支持 41 款播放器（Emby、Jellyfin、Kodi、Plex、Silo、Stremio、19 款第三方客户端与 16 款免登录播放器），结合在线字幕搜索（FFsubsync 自动对齐）与 20 大 AI 翻译引擎。
免费、开源、零广告、全程免电脑设置。

[English](../../README.md) · [繁體中文](README.zh-TW.md) · **简体中文** · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / 手机 / 平板)` · `Fire OS 7+` · `免 Root` · `全程免电脑` · `46 种字幕语言`

</div>

## 工作原理

在默认的“**自动**”模式下，SubOverlay 会按以下顺序获取字幕：

1. **视频自带的字幕**：如果已经有你要的语言，就直接显示，不会上网搜索，也不会使用 AI。
2. **在线搜索**：如果没有你要的语言，才会到字幕网站搜索。
3. **AI 翻译**：如果网上也找不到合适的字幕，才会由你设置的 AI 翻译视频自带的字幕。

- **与视频同步**：字幕显示在播放器上方的独立图层，并跟随播放器的播放位置，暂停或跳转时都能保持同步，不会改动你的视频。
- **时间对齐**：在线字幕会与视频自带的字幕比对，再自动调整时间。
- **AI 翻译方式**：从画面上正在播放的台词开始，再继续往后翻译。翻译好的台词会保存在设备上，重播时不必再用一次 AI。
- **第二种语言**：如果视频没有这种语言的字幕，会直接由 AI 翻译。

## 为什么选择 SubOverlay

### 🎬 零延迟双语悬浮字幕（支持 41 款播放器）

实时跟随系统播放时钟，支持 **Android TV、Fire TV、Android 手机与平板**：

- **6 大官方媒体服务器平台**：Emby、Jellyfin、Kodi、Plex、Silo、Stremio。
- **19 款第三方服务器客户端**：Streamyfin、Plezy、Findroid、Wholphin、Fladder、Moonfin、DUNE、Litefin、AFinity、Navigator、OpalPlayer、VoidTV、JellyCine、Swiftly、Jellybeam、JellyPlay、Zerk-Play、Serenity、Maven's Kodi。你用的应用不在列表里？登录平台后，可以在“**其他应用**”中自行添加。
- **16 款“其他播放器（免登录）”＋自定义应用**：Nuvio、Next Player、VLC、mpv、Just Player、mpvKt、Kazumi、AnymeX、Dartotsu、mpvEx、mpvRx、REX-Player、Shiru、Only Player、LocalViewer、mpvium，另可通过“**+ 选择其他已安装应用**”自行添加设备上的任意播放器。
- **主字幕与副字幕**支持 46 种语言，可上下合并显示，也可独立分离于屏幕顶部与底部；提供 **6 档屏幕高度**、**50% 至 200% 的字幕大小**、**12 种颜色**与实时**字幕时间轴微调**。
- **读取你自己文件的字幕**：可读取 **MKV、WebM、MP4、M4V、MOV** 视频内的文本字幕，以及视频旁边的 **SRT、ASS、SSA、VTT** 字幕文件，支持设备与 USB 存储设备。适用于免登录播放器，默认关闭：请在**播放平台 › 其他播放器**开启，并允许访问文件。
- **手机与平板画中画（PiP）字幕**：在手机或平板以画中画小窗播放视频时，悬浮字幕仍保持同步显示，边看片边处理其他操作也不中断。
- **零资源浪费**：关闭“浮动字幕”开关后，所有后台服务彻底停止，不占用设备内存与电量。

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 字幕工作原理（登录 vs 免登录、在线搜索与 AI Token 说明）

所有字幕获取与翻译流程均以透明、省 Token 为原则：

1. **一定要登录媒体服务器吗？**
   **不一定。** SubOverlay 提供两种模式：
   - **媒体服务器 API 模式**（**Emby、Jellyfin、Kodi、Plex、Silo、Stremio** 及 19 款第三方客户端）：登录后可读取影片内嵌文字字幕轨、IMDb ID 与准确季／集数，同时支持零 Token 内嵌字幕与 AI 翻译。同一设备上的 Kodi 无需填写地址或密码：先打开 Kodi，再在 SubOverlay 点击“**连接并登录**”即可。
   - **其他播放器（免登录）模式**（VLC、mpv、Next Player、Nuvio 等 16 款预设或自行挑选的播放器）：无需登录任何服务器。播放时会将片名发送至 **Cinemeta** 匹配是否为电影或剧集（任何语言的片名均可；**Wikidata** 仅凭 IMDb ID 核对，不会收到片名），**仅在匹配成功时**才会向在线字幕库（**OpenSubtitles、Subvault、Podnapisi、迅雷**，以及已设置的 **SubDL／SubSource**）搜索字幕。未匹配到的私人或家庭视频，片名不会发送到其他字幕网站。如果文件已有你需要的字幕，片名完全不会发送。需要 AI 翻译时，字幕文本只会发送到你选择的 AI 引擎。如果仍然无法识别视频，且你已配置 AI 引擎，片名会发送给该引擎以查找原片名；视频文件名、相机文件名以及短于 20 分钟的视频不会因此发送。

2. **影片本身已有我想要的主字幕与副字幕，还会联网搜索或调用 AI 吗？**
   **不会（在默认“自动”模式下）。** SubOverlay 会直接从服务器下载现有文字字幕轨，自动做 400 毫秒内时间轴贴齐并显示在设定位置——**不搜索在线字幕、不调用 AI、零 Token 消耗**。（若选择繁体中文而服务器只有简体中文，会在本地免费实时转换。）
   *来源优先级选项*：选择“**优先在线搜索**”时，即使视频已有内嵌字幕仍会先上网搜索；选择“**优先 AI 翻译**”时，有内嵌文本字幕会优先使用 AI 翻译，没有内嵌文本字幕时仍会自动搜索在线字幕。

3. **在“自动”模式下，缺少字幕时会怎么处理？**
   - **缺少主字幕**：先搜索在线字幕库——免 KEY 来源：**OpenSubtitles**、**Subvault**（仅限剧集）、**Podnapisi**、**迅雷**；可选免费 KEY 来源：**SubDL**、**SubSource**。若同时开启副字幕且已配置 AI 引擎，在线字幕必须通过 **FFsubsync** 时间轴自动对齐（置信度 ≥ 0.65）才会采用，避免双语错位；若找不到或对齐失败，再回退使用 **AI 翻译**视频原有的文本字幕轨。
   - **已有主字幕、缺少副字幕**：主字幕使用影片原有轨，副字幕直接交由 **AI 翻译**生成。
   - **视频完全没有文本字幕轨**（例如只有 PGS 图片字幕）：直接搜索在线字幕；如果找到的在线字幕不是你选择的语言，且已配置 AI 引擎，SubOverlay 会使用 **AI 翻译**（并消耗 Token）。
   - **自定义本地缓存＋快进优先翻译**：下载与 AI 翻译完成的字幕会保存在本地缓存（默认 **7 天、100 MB**，可自行选择 **1 至 90 天或永不删除**、容量 **50 MB 至 2 GB**，并支持**一键清除**），重播或续播绝不重复消耗 Token；拖动进度条快进时，会优先翻译当前播放位置附近的台词，无需等待整部翻完。
   - **想换另一个字幕？** 播放视频时，打开“**字幕来源 › 当前视频：手动选择／搜索字幕**”，即可自行选择或上网搜索。

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 支持 20 大 AI 翻译引擎

自带 API KEY 自由切换，也可直接连接局域网内的 **Ollama / 自定义 OpenAI 兼容端点**（免 API KEY）：

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · 豆包 (Doubao) · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / 自定义 · OpenRouter · Perplexity · 通义千问 (Qwen) · 硅基流动 (SiliconFlow) · 智谱 GLM**

在电视上可用同一 Wi-Fi 的手机扫码轻松粘贴 API KEY 或登录平台；在手机与平板上直接粘贴即可完成设置。

如果 AI 没有响应，SubOverlay 可以改用你设置好的其他 AI。此功能默认关闭，请在“**AI API**”中开启“**AI 无法使用时，自动改用其他 AI**”。开启后，字幕文本也会发送到该 AI，并可能产生费用。

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 隐私与安全优先

- **本地硬件级加密**：所有 AI API KEY 与媒体平台登录令牌均通过 **AndroidKeyStore AES-256-GCM** 加密存储在本地，绝不上传至任何第三方服务器。
- **在线搜索数据传输说明**：搜索在线字幕时，片名（或 IMDb ID）会发送到上述字幕网站；**其他播放器（免登录）** 模式也会先将片名发送到 **Cinemeta**（Stremio 影视数据库），仅在匹配成功时才继续向字幕网站搜索。**Wikidata** 可能会收到 IMDb ID 用于核对片名；仍然无法识别的片名则可能会发送给你配置的 AI 引擎。**你的账号、密码与 API KEY 绝不会发送给这些网站。**
- **纯局域网扫码页**：手机辅助页仅在显示 QR Code 时短暂开启于家庭局域网的随机一次性路径，用完即关闭。
- **超轻量约 947 KB、零第三方依赖**：纯 Java 编写、安装包仅约 947 KB，支持 **Android 9+（Android TV / Google TV / 手机 / 平板）** 与 **Fire OS 7+**，开源、无广告、无统计追踪。

### 🌏 20 种应用语言、46 种字幕语言

应用界面与扫码后的手机辅助页均完整支持 20 种语言：
English、繁體中文、简体中文、Bahasa Indonesia、Čeština、Deutsch、Español、Français、Italiano、Nederlands、Polski、Português (Brasil)、Tiếng Việt、Türkçe、Русский、Українська、हिन्दी、ไทย、日本語、한국어。

字幕语言共有 46 种，除以上 20 种外，还有：
Bahasa Melayu、Bosanski、Català、Dansk、Eesti、Hrvatski、Latviešu、Lietuvių、Magyar、Norsk bokmål、Română、Shqip、Slovenčina、Slovenščina、Srpski、Suomi、Svenska、Ελληνικά、Български、Қазақша、Македонски、עברית、العربية、فارسی、বাংলা、தமிழ்。

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 首次启动设置（全程免电脑）

SubOverlay 需要 3 项系统权限以在播放器上层同步显示字幕（**显示在其他应用上层**、**通知使用权**、**使用情况访问权限**），另可选授予**安装未知应用**以便在应用内直接安装 GitHub 更新。

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android 手机与平板（无需 ADB）

手机与平板可直接在系统设置中手动开启所有权限，完全不需要开发者选项或 ADB：
1. 打开 **SubOverlay › 权限与 ADB 设置**，依次点击各项权限跳转至系统设置页并开启 **SubOverlay**（**显示在其他应用上层**、**通知使用权**、**使用情况访问权限**，以及可选的**安装未知应用**）。
2. *（Android 13+ 侧载 APK 提示）* 若开关呈灰色并提示“受限制的设置”，请前往 **Android 设置 › 应用 › SubOverlay › 右上角 ⋮ › 允许受限制的设置**，再返回开启。
3. *使用建议*：在同一页面允许“**后台运行（忽略电池优化）**”，以免长时间观影时 SubOverlay 被系统关闭；横屏全屏播放时可微调字幕大小与高度。

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV（全程免电脑）

#### 第 1 步：开启“开发者选项”（Developer options）

先按遥控器主页键进入电视设置：
- **Fire TV**：设置 › 我的 Fire TV（部分设备为 Device & Software）› 关于，在设备名称上连按确定 **7 次**。
- **Google TV / Android TV**：设置 › 系统 › 关于，在“**Android TV 操作系统版本**”上连按确定 **7 次**。

#### 第 2 步：在“权限与 ADB 设置”中选择一种方式

- **直接连接（Fire TV / Android TV）**
  1. 在“开发者选项”中开启 **ADB 调试** 或 **网络调试**。
  2. 进入 SubOverlay › **权限与 ADB 设置**，选择 **直接连接（Fire TV / Android TV）**。
  3. 弹出 **连接请求（VPN）** 时按 **确定**（仅使用一次且只连接本机电视，授权后自动关闭）。
  4. 弹出“**是否允许 USB 调试？**”时勾选 **一律允许** 并按 **确定**。

- **配对码连接（Google TV / Android 11+）**
  1. 在“开发者选项”中开启 **无线调试**。
  2. 进入 SubOverlay › **权限与 ADB 设置**，选择 **配对码连接（Google TV / Android 11+）** 并用手机扫描 QR Code（手机页右上角有 **帮助** 按钮可查看详细步骤）。
  3. 在电视进入 **无线调试 › 使用配对码配对设备**，在手机输入 6 位配对码即可自动完成授权，无需 VPN。

*不确定选哪种？* 打开 **无线调试**：看到“**使用配对码配对设备**”就选 **配对码连接**；没有就选 **直接连接**。

## 安装方式

1. **下载并安装 APK**：前往本项目的 **Releases** 页面下载 `SubOverlay.apk`（电视可通过 **Downloader** 或 `adb install` 安装；手机与平板直接点击 APK 安装即可）。
   - **电视**：打开 **Downloader**，输入代码 **8502416**。
2. **打开 SubOverlay**，选择语言并完成权限授权（手机／平板直接在系统设置开启；电视通过 **直接连接** 或 **配对码连接**），登录媒体平台或启用 **其他播放器（免登录）**，并按需配置 AI 引擎。
3. **开始观影**：打开任意支持的播放器播放影片，悬浮字幕即会自动出现。

后续版本可直接在 **关于 › 更新方式** 检查并一键安装。

<details>
<summary><b>自动授权失败？改用电脑授予权限</b></summary>

<br>

请将 `192.168.1.50` 替换为电视的 IP 地址：

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| 权限 | 用途 |
|---|---|
| `SYSTEM_ALERT_WINDOW` | 在播放器画面上层绘制悬浮字幕 |
| 通知使用权（`CaptionService`） | 读取系统媒体播放进度以实现零延迟同步（绝不读取通知内容） |
| `GET_USAGE_STATS` | 检测播放器是否在前台显示，离开影片时自动隐藏字幕 |
| `REQUEST_INSTALL_PACKAGES` | 可选——让“关于 › 更新方式”能直接安装 GitHub 新版 APK |
| `cmd deviceidle whitelist` | 可选——让 SubOverlay 在后台持续运行（不受电池优化限制） |

</details>

<details>
<summary><b>自行编译</b></summary>

<br>

需要 **JDK 17+** 与 **Android SDK**（compileSdk 35，minSdk 28）：

```powershell
# 克隆 kennethlo321/suboverlay 后执行：
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ 支持 SubOverlay

SubOverlay 完全免费、开源、无广告也无追踪。如果它让你观影更轻松，欢迎请我喝杯咖啡支持持续开发！

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 同作者其他作品

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 风格毛玻璃 Android TV / Fire TV 桌面，零广告、全程免电脑。</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>同款玻璃风格的 Android TV Bilibili 客户端。</td>
</tr>
</table>

## 致谢与许可

- **[Stickman](https://github.com/MohamedNofal/stickman)**（作者 [MohamedNofal](https://github.com/MohamedNofal)），MIT 许可（[许可协议](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)）：本地 ADB 客户端、用户空间 TCP 协议栈与免电脑回环 VPN 技术来源。
- **标志**：[LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>与 Emby、Jellyfin、Kodi、Plex、Silo、Stremio、Amazon 或 Google 无关。所有商标均归其各自所有者所有。</sub>
</div>
