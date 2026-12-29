<div align="center">

<img src="../banner.webp" alt="SubOverlay 배너" width="360">

# SubOverlay

### Android TV 및 Fire TV용 무지연 이중 플로팅 자막 도우미.

Emby, Jellyfin, Kodi, Plex, Stremio 지원 — 온라인 자막 검색(FFsubsync 자동 동기화)과 14개 AI 번역 엔진을 결합했습니다.
무료, 오픈소스, 광고 없음, PC 없이 설정 가능.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · **한국어**

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `루팅 불필요` · `PC 불필요` · `20개 언어`

</div>

## 왜 SubOverlay인가요?

### 🎬 무지연 이중 플로팅 자막

**Emby, Jellyfin, Kodi, Plex, Stremio**의 재생 시계에 실시간 동기화됩니다.

- **주 자막 & 보조 자막** 20개 언어 지원 — 함께 표시하거나 화면 상단/하단으로 분리 배치 가능.
- **6단계 화면 높이**, **4단계 글꼴 크기**, 리모컨으로 즉시 **자막 싱크 미세 조정**.
- **리소스 낭비 제로**: **플로팅 자막**을 끄면 모든 백그라운드 서비스가 완전히 중단됩니다.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 자막 작동 원리 (플랫폼 로그인, 온라인 검색 & AI 토큰)

AI 토큰 낭비를 막기 위해 모든 흐름이 투명하게 설계되었습니다:

1. **미디어 플랫폼에 로그인하지 않아도 자막이 나오나요?**
   **아니요.** Android 미디어 세션은 영상 제목과 길이만 제공할 뿐 내장 자막 트랙, IMDb ID, 시즌/에피소드 정보를 제공하지 않습니다. **Emby, Jellyfin, Kodi, Plex, Stremio**에 로그인해야 내장 자막과 정확한 영상 정보를 가져올 수 있습니다(로그인하지 않은 플레이어는 무시됩니다).

2. **영상에 이미 원하는 주/보조 자막이 있으면 온라인 검색이나 AI를 쓰나요?**
   **아니요(기본 '자동' 모드).** 서버에서 기존 텍스트 자막을 직접 받아 400ms 이내로 타임라인을 맞춘 뒤 지정한 위치에 표시합니다 — **온라인 검색 없음, AI 호출 없음, 토큰 소비 0**. (번체 중국어 선택 시 간체만 있으면 로컬에서 무료 변환)
   *예외*: '소스 우선순위'를 수동으로 '온라인 검색 우선'으로 바꾼 경우에만 내장 자막이 있어도 온라인을 먼저 검색합니다.

3. **자동 모드에서 자막이 없을 때는 어떻게 되나요?**
   - **주 자막이 없을 때**: 먼저 **OpenSubtitles**와 **Xunlei**를 검색합니다. 보조 자막과 AI API 키가 모두 켜져 있으면 이중 자막 어긋남을 막기 위해 **FFsubsync** 정렬(신뢰도 ≥ 0.65)을 통과한 자막만 사용하며, 찾지 못하거나 정렬 실패 시 내장 텍스트 자막을 **AI 번역**합니다.
   - **주 자막은 있고 보조 자막만 없을 때**: 주 자막은 내장 트랙을 쓰고 보조 자막만 **AI 번역**합니다.
   - **내장 텍스트 자막이 전혀 없을 때**(예: PGS 이미지 자막만 존재): 바로 온라인 검색을 수행하며, 번역 원문이 없으므로 AI는 호출하지 않습니다.
   - **7일 로컬 캐시**: 다운로드 및 AI 번역 자막은 TV에 7일간 저장되어 재재생 시 토큰을 다시 쓰지 않습니다.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14개 AI 번역 엔진 지원

직접 API 키를 연결해 원하는 AI를 선택하세요:
**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

같은 Wi-Fi의 휴대폰으로 QR 코드를 스캔해 API 키 입력과 플랫폼 로그인을 간편하게 끝낼 수 있습니다.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 개인정보 보호 및 보안 우선

- **기기 내 하드웨어 암호화**: 모든 AI API 키와 플랫폼 토큰은 **AndroidKeyStore AES-256-GCM**으로 TV에만 암호화 저장되며 외부 서버로 전송되지 않습니다.
- **로컬 Wi-Fi 전용 QR 페이지**: 홈 네트워크의 일회성 랜덤 경로로만 열리며 사용 후 즉시 종료됩니다.
- **약 487 KB 초경량 · 외부 라이브러리 제로**: 약 487 KB의 순수 Java APK(Android 9+ / Google TV / Fire OS 7+ 지원), 오픈소스, 광고 및 추적기 없음.

### 🌏 20개 언어 완벽 지원

TV 화면과 QR 스캔 휴대폰 페이지 모두 20개 언어를 지원합니다.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 첫 실행 설정 (PC 불필요)

동기화된 자막 표시를 위해 3가지 권한(**다른 앱 위에 표시**, **알림 액세스**, **사용 정보 액세스**)과 선택 사항인 **알 수 없는 앱 설치**(GitHub 앱 내 업데이트용)가 필요합니다.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 1단계: 개발자 옵션 켜기

리모컨의 홈 버튼을 눌러 TV 설정으로 이동하세요:
- **Fire TV**: 설정 › 내 Fire TV *(또는 Device & Software)* › 정보 — 기기 이름을 **7번** 클릭.
- **Google TV / Android TV**: 설정 › 시스템 › 정보 — **Android TV OS 빌드**에서 확인 버튼 **7번** 클릭.

### 2단계: '권한 및 ADB 설정'에서 방식 선택

- **직접 연결 (Fire TV / Android TV)**
  1. 개발자 옵션에서 **ADB 디버깅** 또는 **네트워크 디버깅**을 켭니다.
  2. SubOverlay › **권한 및 ADB 설정**에서 **직접 연결 (Fire TV / Android TV)**을 선택합니다.
  3. **연결 요청(VPN)** 창이 뜨면 **확인**을 누릅니다(이 TV 자체에만 한 번 연결 후 자동 종료).
  4. **"USB 디버깅을 허용하시겠습니까?"**에서 **항상 허용**을 체크하고 **확인**을 누릅니다.

- **페어링 코드 연결 (Google TV / Android 11+)**
  1. 개발자 옵션에서 **무선 디버깅**을 켭니다.
  2. SubOverlay › **권한 및 ADB 설정**에서 **페어링 코드 연결 (Google TV / Android 11+)**을 선택하고 휴대폰으로 QR 코드를 스캔합니다(휴대폰 페이지의 **도움말**에서 전체 단계 확인 가능).
  3. TV에서 **무선 디버깅 › 페어링 코드로 기기 페어링**을 열고 6자리 코드를 휴대폰에 입력합니다. VPN 요청이 없습니다.

*헷갈린다면?* **무선 디버깅**을 열었을 때 **"페어링 코드로 기기 페어링"**이 있으면 **페어링 코드 연결**, 없으면 **직접 연결**을 선택하세요.

## 설치 방법

1. **APK 다운로드**: 이 저장소의 **Releases** 페이지에서 `SubOverlay.apk`를 내려받아 **Downloader** 또는 `adb install`로 설치하세요.
2. **SubOverlay 실행** 후 언어 선택, 권한 부여(직접 연결 또는 페어링 코드 연결), 미디어 플랫폼 로그인, 필요 시 AI API 키를 등록합니다.
3. **영상 재생**: Emby, Jellyfin, Kodi, Plex, Stremio에서 재생하면 자막이 자동으로 나타납니다.

<details>
<summary><b>자동 설정이 안 될 때 (PC에서 ADB 권한 부여)</b></summary>

<br>

`192.168.1.50`을 TV의 IP 주소로 바꾸세요:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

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

## ☕ 후원하기

SubOverlay는 무료 오픈소스이며 광고와 추적이 없습니다. 도움이 되었다면 커피 한 잔으로 응원해 주세요!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 같은 개발자의 다른 앱

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 스타일 유리 홈 화면 런처(Android TV / Fire TV).</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>같은 유리 디자인의 Android TV Bilibili 클라이언트.</td>
</tr>
</table>

## 크레딧 및 라이선스

- **[Stickman](https://github.com/MohamedNofal/stickman)** by [MohamedNofal](https://github.com/MohamedNofal), MIT ([라이선스](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): PC 없는 ADB 설정을 위한 온디바이스 ADB 클라이언트, 유저 공간 TCP 스택 및 로컬 VPN 기법.

<div align="center">
<br>
<sub>Emby, Jellyfin, Kodi, Plex, Stremio, Amazon, Google과 무관합니다. 모든 상표는 각 소유자의 자산입니다.</sub>
</div>
