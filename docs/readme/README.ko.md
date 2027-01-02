https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="SubOverlay 배너" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Android TV · Fire TV · Android 스마트폰 및 태블릿용 무지연 이중 플로팅 자막.

41개 지원 플레이어(Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 서드파티 클라이언트 19종, 로그인 없는 로컬 플레이어 16종)에서 FFsubsync 자동 싱크 온라인 자막 검색과 20개 AI 번역 엔진을 지원합니다.
무료, 오픈소스, 광고 없음, PC 불필요.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · **한국어**

`947 KB` · `Android 9+ (TV / Google TV / 스마트폰 / 태블릿)` · `Fire OS 7+` · `루팅 불필요` · `PC 불필요` · `자막 46개 언어`

</div>

## 작동 원리

기본값인 **자동** 모드에서는 다음 순서로 자막을 찾습니다.

1. **영상에 이미 있는 자막**: 원하는 언어가 있으면 바로 표시합니다. 온라인 검색도 AI도 사용하지 않습니다.
2. **온라인 검색**: 원하는 언어가 없으면 자막 사이트에서 검색합니다.
3. **AI 번역**: 온라인에서도 알맞은 자막을 찾지 못하면, 설정해 둔 AI가 영상에 있는 자막을 번역합니다.

- **영상과 맞춰 표시**: 자막은 플레이어 위의 별도 레이어에 표시되고 재생 위치를 따라가므로, 일시정지하거나 건너뛰어도 어긋나지 않습니다. 영상 자체는 바뀌지 않습니다.
- **싱크**: 온라인 자막은 영상에 있는 자막과 비교해 시간을 자동으로 맞춥니다.
- **AI 번역 방식**: 화면에 나온 대사부터 시작해 이어지는 대사를 번역합니다. 번역된 대사는 기기에 저장되므로 다시 볼 때 AI를 또 사용하지 않습니다.
- **두 번째 언어**: 영상에 없으면 AI가 바로 번역합니다.

## 왜 SubOverlay인가요?

### 🎬 지연 없는 듀얼 플로팅 자막 (41개 지원 플레이어)

플레이어의 실시간 재생 시계를 따라가며 **Android TV, Fire TV, Android 스마트폰 및 태블릿**에서 모두 동작합니다:

- **6대 공식 미디어 서버 플랫폼:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19개 서드파티 서버 클라이언트:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. 사용 중인 앱이 목록에 없나요? 플랫폼에 로그인한 뒤 **기타 앱**에서 추가하세요.
- **16개 기타 플레이어(로그인 불필요) + 앱 직접 선택:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium 및 **+ 설치된 다른 앱 선택**으로 기기의 모든 플레이어 지원.
- **주 자막 및 보조 자막** 46개 언어 지원, 함께 표시하거나 상단/하단 분리 표시 가능, **6단계 높이**, **50%~200% 크기**, **12가지 색상**, 실시간 **싱크 오프셋** 조절.
- **내 파일의 자막:** **MKV, WebM, MP4, M4V, MOV** 영상에 내장된 텍스트 자막과 영상 옆에 있는 **SRT, ASS, SSA, VTT** 자막 파일을 기기나 USB 드라이브에서 읽습니다. 로그인 없는 플레이어에서 사용할 수 있으며 기본값은 꺼짐입니다. **플랫폼 › 기타 플레이어**에서 켜고 파일 접근을 허용하세요.
- **휴대폰·태블릿 PIP(화면 속 화면) 자막**: 플레이어를 PIP 작은 창으로 축소해 재생하는 동안에도 플로팅 자막이 동기화되어 계속 표시됩니다.
- **리소스 낭비 제로:** **플로팅 자막**을 끄면 모든 백그라운드 서비스가 완전히 종료됩니다.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 자막 동작 방식 (로그인 vs 비로그인, 온라인 검색 및 AI 토큰 절약)

모든 과정이 투명하며 AI 토큰을 불필요하게 쓰지 않도록 설계되었습니다:

1. **미디어 서버에 반드시 로그인해야 하나요?**
   **필수는 아닙니다.** SubOverlay는 두 가지 모드를 지원합니다:
   - **미디어 서버 API 모드** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** 및 서드파티 클라이언트 19개): 로그인하면 내장 텍스트 자막, IMDb ID, 정확한 시즌/에피소드 정보를 읽어 토큰 소비 없는 내장 자막과 AI 번역을 모두 사용할 수 있습니다. 같은 기기의 Kodi는 주소나 비밀번호가 필요 없습니다. Kodi를 먼저 연 다음 SubOverlay에서 **연결**을 누르세요.
   - **기타 플레이어(로그인 불필요) 모드** (VLC, mpv, Next Player, Nuvio 등 16개 + 사용자 지정 앱): 서버 로그인 없이 재생 중인 제목을 **Cinemeta**로 보내 알려진 영화·시리즈인지 확인하고(어떤 언어의 제목이든 인식되며, **Wikidata**는 IMDb ID로만 확인하고 제목은 받지 않습니다), **일치하는 경우에만** 온라인 자막 사이트(**OpenSubtitles, Subvault, Podnapisi, Xunlei**, 설정 시 **SubDL / SubSource**)를 검색합니다. 일치하지 않는 개인·로컬 영상의 제목은 다른 자막 사이트로 전송되지 않습니다. 파일에 필요한 자막이 이미 있으면 제목은 전혀 전송되지 않습니다. AI 번역이 필요하면 자막 텍스트는 선택한 AI 엔진으로만 전송됩니다. 그래도 영상을 식별할 수 없고 AI 엔진이 설정되어 있으면, 원제를 찾기 위해 제목이 해당 엔진으로 전송됩니다. 동영상 파일명, 카메라 파일명, 20분 미만의 영상은 이 용도로 절대 전송되지 않습니다.

2. **영상에 원하는 주 자막과 보조 자막이 이미 있으면 온라인 검색이나 AI를 호출하나요?**
   **아니요 (기본 자동 모드).** 서버의 기존 텍스트 자막을 그대로 받아 400밀리초 이내로 타임라인을 맞춘 뒤 원하는 위치에 표시합니다 — **온라인 검색 없음, AI 호출 없음, 토큰 소비 0**. (번체 중국어를 선택했는데 간체만 있을 경우 기기 내에서 무료 변환합니다.)
   *소스 우선순위 옵션*: **온라인 검색 우선**은 내장 트랙이 있어도 온라인을 먼저 검색하며, **AI 번역 우선**은 내장 텍스트 자막이 있을 때 AI 번역을 우선 사용하고 없을 때는 온라인 자막을 검색합니다.

3. **자동 모드에서 자막이 없을 때는 어떻게 되나요?**
   - **주 자막이 없는 경우**: 먼저 온라인 자막 사이트를 검색합니다 — KEY 불필요: **OpenSubtitles**, **Subvault**(시리즈 전용), **Podnapisi**, **Xunlei**; 선택적 무료 KEY: **SubDL**, **SubSource**. 보조 자막과 AI 엔진이 모두 켜져 있으면 온라인 자막이 **FFsubsync** 싱크 정렬(신뢰도 ≥ 0.65)을 통과해야 채택하며, 실패 시 내장 텍스트 트랙을 **AI로 번역**합니다.
   - **주 자막은 있고 보조 자막만 없음:** 주 자막은 내장 트랙을 쓰고 보조 자막만 **AI 번역**합니다.
   - **내장 텍스트 자막이 전혀 없는 경우**(예: PGS 이미지 자막만 있는 경우): 온라인 자막을 직접 검색합니다. 찾은 온라인 자막이 선택한 언어가 아니고 AI 엔진이 설정되어 있으면 **AI로 번역**합니다(토큰이 사용됩니다).
   - **사용자 지정 로컬 캐시 + 탐색 위치 우선 번역**: 다운로드 및 AI 번역 자막은 기기에 캐시되어(기본 **7일, 100 MB**; **1~90일 또는 삭제 안 함**, **50 MB~2 GB** 설정 및 **원탭 삭제** 지원) 다시 보거나 이어 볼 때 토큰을 중복 사용하지 않으며, 앞으로 건너뛰면 현재 재생 위치 주변 대사를 즉시 우선 번역합니다.
   - **다른 자막을 원하나요?** 영상 재생 중에 <b>자막 소스 › 현재 영상: 자막 선택 / 검색</b>을 열면 직접 고르거나 온라인에서 검색할 수 있습니다.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20개 AI 번역 엔진 지원

원하는 API 키를 자유롭게 연결하거나, API 키 없이 가정 내 LAN의 **Ollama / 사용자 지정 OpenAI 호환 서버**에 연결할 수 있습니다:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

TV에서는 같은 Wi-Fi의 스마트폰으로 QR 코드를 스캔해 API 키를 간편하게 붙여넣고, 스마트폰·태블릿에서는 앱에 직접 붙여넣을 수 있습니다.

AI가 응답하지 않으면 설정해 둔 다른 AI로 전환할 수 있습니다. 기본값은 꺼짐이므로 <b>AI API</b>에서 <b>AI를 사용할 수 없을 때 다른 AI로 자동 전환</b>을 켜세요. 이 경우 자막 텍스트가 해당 AI에도 전송되며 요금이 발생할 수 있습니다.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 개인정보 보호 및 보안 최우선

- **기기 내 하드웨어 암호화:** 모든 AI API 키와 미디어 서버 토큰은 **AndroidKeyStore AES-256-GCM**으로 기기 내부에 암호화 저장되며 외부 서버로 전송되지 않습니다.
- **온라인 검색 전송 정보 안내**: 온라인 자막을 검색할 때 영상 제목(또는 IMDb ID)이 위 자막 사이트로 전송됩니다. **기타 플레이어(로그인 불필요)** 모드에서는 먼저 제목을 **Cinemeta**(Stremio 영화/시리즈 데이터베이스)로 보내며 일치하는 경우에만 자막 사이트를 검색합니다. **Wikidata**는 제목 확인을 위해 IMDb ID를 받을 수 있으며, 그래도 식별되지 않는 제목은 설정해 둔 AI 엔진으로 전송될 수 있습니다. **계정, 비밀번호, API KEY는 이 사이트들로 절대 전송되지 않습니다.**
- **로컬 전용 QR 페이지:** 스마트폰 도우미 페이지는 QR 코드 표시 중에만 가정용 LAN의 임의 일회성 경로로 열리고 완료 즉시 닫힙니다.
- **초경량 947 KB · 외부 라이브러리 제로:** 순수 Java로 작성된 약 947 KB APK, **Android 9+(Android TV / Google TV / 스마트폰 / 태블릿)** 및 **Fire OS 7+** 지원, 오픈소스, 광고 없음, 추적 없음.

### 🌏 앱 20개 언어, 자막 46개 언어

앱 인터페이스와 스마트폰 QR 페이지 모두 20개 언어로 현지화되어 있습니다:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, 한국어.

자막은 46개 언어 중에서 고를 수 있습니다. 위의 20개 언어 외에 다음 언어도 지원합니다:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 최초 실행 설정 (PC 불필요)

SubOverlay가 플레이어 위에 자막을 동기화해 표시하려면 3가지 권한(**다른 앱 위에 표시**, **알림 접근**, **사용정보 접근**)이 필요하며, 앱 내 GitHub 업데이트를 위해 **출처를 알 수 없는 앱 설치**를 선택적으로 허용할 수 있습니다.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android 스마트폰 및 태블릿 (ADB 불필요)

스마트폰과 태블릿에서는 개발자 옵션이나 ADB 없이 시스템 설정에서 바로 권한을 허용할 수 있습니다:
1. <b>SubOverlay › 권한 및 ADB 설정</b>에서 각 항목을 눌러 시스템 설정 화면으로 이동한 뒤 **SubOverlay**를 켭니다(**다른 앱 위에 표시**, **알림 접근**, **사용정보 접근**, 선택 사항 **출처를 알 수 없는 앱 설치**).
2. *(Android 13+ APK 직접 설치 시)* 스위치가 비활성화되고 *"제한된 설정"*이라고 표시되면 **Android 설정 › 앱 › SubOverlay › 우측 상단 ⋮ › 제한된 설정 허용**을 누른 뒤 다시 돌아와 켜세요.
3. *팁:* 같은 페이지에서 <b>백그라운드 실행(배터리 최적화 무시)</b>를 허용하면 긴 영화를 보는 중에 시스템이 SubOverlay를 종료하지 않습니다. 가로 화면에 맞춰 자막 높이·크기도 조절하세요.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (PC 불필요)

#### 1단계: 개발자 옵션 켜기

리모컨의 **홈** 버튼을 눌러 TV 설정을 엽니다:
- **Fire TV:** 설정 › 내 Fire TV*(또는 기기 및 소프트웨어)* › 정보 — 기기 이름을 **7번** 클릭.
- **Google TV / Android TV:** 설정 › 시스템 › 정보 — **Android TV OS 빌드**를 **7번** 클릭.

#### 2단계: '권한 및 ADB 설정'에서 연결 방식 선택

- **직접 연결 (Fire TV / Android TV)**
  1. 개발자 옵션에서 **ADB 디버깅** 또는 **네트워크 디버깅**을 켭니다.
  2. SubOverlay › **권한 및 ADB 설정**에서 <b>직접 연결 (Fire TV / Android TV)</b>을 선택합니다.
  3. <b>연결 요청(VPN)</b>이 뜨면 **확인**을 누릅니다(이 TV 로컬 연결에만 1회 사용 후 자동 종료).
  4. "<b>USB 디버깅을 허용하시겠습니까?</b>" 창에서 **항상 허용**을 체크하고 **확인**을 누릅니다.

- **페어링 코드 연결 (Google TV / Android 11+)**
  1. 개발자 옵션에서 **무선 디버깅**을 켭니다.
  2. SubOverlay › **권한 및 ADB 설정**에서 <b>페어링 코드 연결 (Google TV / Android 11+)</b>을 선택하고 스마트폰으로 QR 코드를 스캔합니다*(스마트폰 페이지의 **도움말**에서 단계별 안내 확인 가능)*.
  3. TV에서 **무선 디버깅 › 페어링 코드로 기기 페어링**을 열고 6자리 코드를 스마트폰에 입력합니다. VPN 창은 뜨지 않습니다.

*어느 쪽을 선택할지 모르겠다면?* **무선 디버깅**을 열었을 때 "<b>페어링 코드로 기기 페어링</b>"이 보이면 **페어링 코드 연결**, 없으면 **직접 연결**을 선택하세요.

## 설치 방법

1. **APK 설치:** 이 저장소의 **Releases** 페이지에서 `SubOverlay.apk`를 다운로드합니다(TV는 **Downloader** 또는 `adb install`, 스마트폰·태블릿은 APK를 직접 탭해 설치).
   - **TV:** **Downloader**를 열고 코드 **8502416**을 입력합니다.
2. **SubOverlay 실행** 후 언어를 선택하고 권한을 허용(스마트폰·태블릿은 설정에서 직접, TV는 **직접 연결** 또는 **페어링 코드**)한 뒤, 미디어 플랫폼에 로그인하거나 <b>기타 플레이어(로그인 불필요)</b>를 켜고 필요 시 AI 엔진을 설정합니다.
3. **영상 재생:** 지원하는 플레이어에서 영상을 재생하면 플로팅 자막이 자동으로 나타납니다.

향후 업데이트는 **정보 › 업데이트**에서 바로 확인하고 설치할 수 있습니다.

<details>
<summary><b>자동 설정이 안 되나요? PC에서 ADB로 권한 부여</b></summary>

<br>

`192.168.1.50`을 TV의 IP 주소로 바꿔 실행하세요:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| 권한 | 용도 |
|---|---|
| `SYSTEM_ALERT_WINDOW` | 미디어 플레이어 위에 플로팅 자막 표시 |
| 알림 접근 (`CaptionService`) | 무지연 싱크를 위해 활성 미디어 세션 시간 읽기(알림 내용은 절대 읽지 않음) |
| `GET_USAGE_STATS` | 플레이어가 전면 실행 중인지 감지해 다른 화면에서 자막 자동 숨김 |
| `REQUEST_INSTALL_PACKAGES` | 선택 사항 — **정보 › 업데이트**에서 GitHub 새 버전 APK 직접 설치 |
| `cmd deviceidle whitelist` | 선택 사항 — SubOverlay를 백그라운드에서 계속 실행(배터리 최적화 제외) |

</details>

<details>
<summary><b>직접 빌드하기</b></summary>

<br>

**JDK 17+** 및 **Android SDK**(compileSdk 35, minSdk 28)가 필요합니다:

```powershell
# kennethlo321/suboverlay 클론 후:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ SubOverlay 후원하기

SubOverlay는 무료 오픈소스이며 광고와 추적이 없습니다. 영화 감상에 도움이 되었다면 커피 한 잔으로 개발을 응원해 주세요!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 같은 개발자의 다른 앱

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 스타일 반투명 글래스 Android TV / Fire TV 홈 화면. 광고 없음, PC 불필요.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>동일한 깔끔한 글래스 스타일의 Android TV용 Bilibili 클라이언트.</td>
</tr>
</table>

## 크레딧 및 라이선스

- **[Stickman](https://github.com/MohamedNofal/stickman)** ([MohamedNofal](https://github.com/MohamedNofal)), MIT ([라이선스](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): PC 없는 권한 설정을 가능하게 하는 기기 내 ADB 클라이언트, 사용자 공간 TCP 스택, 루프백 VPN 기술.
- **로고**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon 또는 Google과 제휴 관계가 아닙니다. 모든 상표는 각 소유자의 자산입니다.</sub>
</div>
