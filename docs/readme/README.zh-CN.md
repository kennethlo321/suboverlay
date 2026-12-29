<div align="center">

<img src="../banner.webp" alt="SubOverlay 横幅" width="360">

# SubOverlay

### Android TV 与 Fire TV 专用的零延迟双语悬浮字幕助手。

跨平台支持 Emby、Jellyfin、Kodi、Plex 与 Stremio，结合在线字幕搜索（FFsubsync 自动对齐）与 14 大 AI 翻译引擎。
免费、开源、零广告、全程免电脑设置。

[English](../../README.md) · [繁體中文](README.zh-TW.md) · **简体中文** · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `免 Root` · `全程免电脑` · `20 种语言`

</div>

## 为什么选择 SubOverlay

### 🎬 零延迟双语悬浮字幕

实时跟随系统播放时钟，跨平台支持 **Emby、Jellyfin、Kodi、Plex 与 Stremio**。

- **主字幕与副字幕**支持 20 种语言，可上下合并显示，也可独立分离于屏幕顶部与底部。
- **6 档屏幕高度**、**4 种字体大小**，并可用遥控器实时微调**字幕时间轴**。
- **零资源浪费**：关闭“浮动字幕”开关后，所有后台服务会彻底停止，绝不白白占用电视内存与性能。

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 字幕运作原理（平台登录、在线搜索与 AI Token 说明）

所有字幕获取与翻译流程皆以透明、省 Token 为原则：

1. **不登录媒体平台会有字幕吗？**
   **不会。** Android 系统的播放信息只提供片名与时长，不包含影片的内嵌字幕轨、IMDb ID 或剧集季／集数。登录你使用的媒体平台（**Emby、Jellyfin、Kodi、Plex 或 Stremio**）后，SubOverlay 才能读取内嵌字幕与准确影片信息；未登录的播放器会被忽略。

2. **影片本身已经有我想要的主字幕与副字幕，还会上网搜索或出动 AI 吗？**
   **不会（在默认“自动”模式下）。** SubOverlay 会直接从你的服务器下载现有文字字幕轨，自动做 400ms 内时间轴贴齐并显示在你设置的位置——**不搜索在线字幕、不调用 AI、零 Token 消耗**。（若选择繁体中文而服务器只有简体中文，会在本机免费实时转为繁体。）
   *例外情况*：若手动将“来源优先级”改为“优先网上搜索”，即使影片已有内嵌字幕，仍会先上网搜索。

3. **在“自动”模式下，缺少字幕时会怎么处理？**
   - **缺少主字幕**：先搜索 **OpenSubtitles** 与 **迅雷字幕**。若同时开启副字幕且已填写 AI API Key，在线字幕必须通过 **FFsubsync** 时间轴自动对齐（置信度 ≥ 0.65）才会采用，避免双语错位；若找不到或对齐失败，才回退使用 **AI 翻译**影片原有的文字字幕轨。
   - **已有主字幕、但缺少副字幕**：主字幕使用影片原有轨，副字幕直接交由 **AI 翻译**生成。
   - **影片完全没有文字字幕轨**（例如只有 PGS 图形字幕或无字幕）：直接搜索在线字幕；因没有文字底稿，不会调用 AI。
   - **7 天本地缓存**：下载与 AI 翻译完成的字幕都会缓存在电视本地 7 天，重播或续播绝不重复消耗 Token。

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 支持 14 大 AI 翻译引擎

自带 API Key，自由切换喜欢的 AI 服务商：
**ChatGPT · Claude · Cohere · DeepSeek · 豆包 (Doubao) · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · 通义千问 (Qwen) · 智谱 GLM**

用同一 Wi-Fi 下的手机扫描二维码，即可轻松粘贴 API Key 或完成平台登录，不必用电视遥控器慢慢打字。

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 隐私与安全优先

- **本地硬件级加密**：所有 AI API Key 与媒体平台登录令牌均通过 **AndroidKeyStore AES-256-GCM** 加密保存在本机电视，绝不上传任何第三方服务器。
- **纯局域网扫码页**：手机辅助页仅在显示二维码时短暂开启于家中局域网的随机一次性路径，完成即关闭。
- **超轻量约 487 KB、零第三方依赖**：纯 Java 编写、安装包仅约 487 KB（不到 0.5 MB），支持 Android 9+（Android TV / Google TV）与 Fire OS 7+，开源、无广告、无分析追踪。

### 🌏 完整 20 种语言

电视界面与扫码后的手机辅助页均完整支持 20 种语言：
English、繁體中文、简体中文、Bahasa Indonesia、Čeština、Deutsch、Español、Français、Italiano、Nederlands、Polski、Português (Brasil)、Tiếng Việt、Türkçe、Русский、Українська、हिन्दी、ไทย、日本語、한국어。

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 首次启动设置（全程免电脑）

SubOverlay 需要 3 项系统权限以在播放器上层同步显示字幕（**显示在其他应用上层**、**通知使用权**、**使用情况访问权限**），另可选授予**安装未知应用**以在 App 内直接安装 GitHub 更新。全程可在电视上完成，无需电脑。

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 第 1 步：开启“开发者选项”（Developer options）

先按遥控器主页键进入电视设置：
- **Fire TV**：设置 › 我的 Fire TV（部分电视为 Device & Software）› 关于，在设备名称上连按确定 **7 下**。
- **Google TV / Android TV**：设置 › 系统 › 关于，在“**Android TV 操作系统版本**”上连按确定 **7 下**。

### 第 2 步：在“权限与 ADB 设置”选择一种方式

- **直接连接（Fire TV / Android TV）**
  1. 在“开发者选项”开启 **ADB 调试** 或 **网络调试**。
  2. 进入 SubOverlay › **权限与 ADB 设置**，选择 **直接连接（Fire TV / Android TV）**。
  3. 出现 **连接请求（VPN）** 时按 **确定**（仅使用一次且只连接本机电视，授权完自动关闭）。
  4. 出现 **“是否允许 USB 调试？”** 时勾选 **一律允许** 并按 **确定**。

- **配对码连接（Google TV / Android 11+）**
  1. 在“开发者选项”开启 **无线调试**。
  2. 进入 SubOverlay › **权限与 ADB 设置**，选择 **配对码连接（Google TV / Android 11+）** 并用手机扫描二维码（手机页右上角有 **帮助** 按钮可看完整图文步骤）。
  3. 在电视进入 **无线调试 › 使用配对码配对设备**，在手机输入 6 位配对码即可自动完成授权，无需 VPN。

*不确定选哪一种？* 打开 **无线调试**：若看到“**使用配对码配对设备**”就选 **配对码连接**；没有就选 **直接连接**。

## 安装方式

1. **下载并安装 APK**：前往本项目的 **Releases** 页面下载 `SubOverlay.apk`（或通过电视上的 **Downloader** / `adb install` 安装）。
2. **打开 SubOverlay**，选择语言并通过 **直接连接** 或 **配对码连接** 完成权限授权，登录媒体平台并按需填入 AI API Key。
3. **开始看片**：打开 Emby、Jellyfin、Kodi、Plex 或 Stremio 播放影片，悬浮字幕即会自动出现。

日后版本可直接在电视上的 **关于 › 更新方式** 检查并一键安装。

<details>
<summary><b>自动授权失败？改用电脑授予权限</b></summary>

<br>

请将 `192.168.1.50` 换成你电视的 IP 地址：

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

| 权限 | 用途 |
|---|---|
| `SYSTEM_ALERT_WINDOW` | 在播放器画面上层绘制悬浮字幕 |
| 通知使用权（`CaptionService`） | 读取系统媒体播放进度以实现零延迟同步（绝不读取通知内容） |
| `GET_USAGE_STATS` | 检测播放器是否在前台显示，离开影片时自动隐藏字幕 |
| `REQUEST_INSTALL_PACKAGES` | 选填——让“关于 › 更新”能直接安装 GitHub 新版 APK |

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

SubOverlay 完全免费、开源、没有广告也没有追踪。如果它让你在客厅看片更轻松，欢迎请我喝杯咖啡支持持续开发！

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

- **[Stickman](https://github.com/MohamedNofal/stickman)**（作者 [MohamedNofal](https://github.com/MohamedNofal)），MIT 许可（[许可条款](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)）：本机 ADB 客户端、用户空间 TCP 协议栈与免电脑回环 VPN 技术来源。

<div align="center">
<br>
<sub>与 Emby、Jellyfin、Kodi、Plex、Stremio、Amazon 或 Google 无关。所有商标均归其各自所有者所有。</sub>
</div>
