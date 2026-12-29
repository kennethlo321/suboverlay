<div align="center">

<img src="../banner.webp" alt="Baner SubOverlay" width="360">

# SubOverlay

### Podwójne pływające napisy bez opóźnień dla Android TV i Fire TV.

Dwujęzyczne napisy, wyszukiwanie online z synchronizacją FFsubsync i 14 silników AI — dla Emby, Jellyfin, Kodi, Plex i Stremio.
Darmowy, open-source, bez reklam, bez komputera.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · **Polski** · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Bez roota` · `Bez komputera` · `20 języków`

</div>

## Dlaczego SubOverlay

### 🎬 Podwójne pływające napisy bez opóźnień

Synchronizuje się na żywo z odtwarzaniem w **Emby, Jellyfin, Kodi, Plex i Stremio**.

- **Napisy główne i dodatkowe** w 20 językach — razem lub oddzielnie (góra i dół).
- **6 wysokości ekranu**, **4 rozmiary czcionki** i natychmiastowe **przesunięcie czasu** pilotem.
- **Zero marnowania zasobów:** wyłączenie **Pływających napisów** całkowicie zatrzymuje usługi w tle.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Jak działają napisy (Logowanie, Wyszukiwanie online i Tokeny AI)

1. **Czy muszę zalogować się na platformę multimedialną?**
   **Tak.** Sesja mediów Androida podaje tylko tytuł i długość filmu — bez ścieżek napisów, ID IMDb czy numerów odcinków. Zalogowanie do **Emby, Jellyfin, Kodi, Plex lub Stremio** umożliwia pobranie ścieżek i dokładnych metadanych. Niezalogowane odtwarzacze są pomijane.

2. **Film ma już moje napisy główne i dodatkowe — czy aplikacja szuka online lub używa AI?**
   **Nie (w domyślnym trybie Auto).** Pobiera istniejące napisy tekstowe prosto z serwera, wyrównuje dodatkowe w granicach 400 ms i wyświetla je — **bez szukania online, bez AI, 0 tokenów**.
   *Wyjątek:* gdy ręcznie ustawisz **Priorytet źródła** na **Najpierw online**.

3. **Co dzieje się w trybie Auto, gdy brakuje napisów?**
   - **Brak napisów głównych:** najpierw szuka w **OpenSubtitles** i **Xunlei**. Przy włączonych napisach dodatkowych i kluczu AI wynik musi przejść synchronizację **FFsubsync** (pewność ≥ 0,65); w przeciwnym razie tłumaczy **AI** wbudowaną ścieżkę tekstową.
   - **Są główne, brak dodatkowych:** używa wbudowanych głównych i tłumaczy dodatkowe przez **AI**.
   - **Brak jakichkolwiek ścieżek tekstowych** (np. tylko obrazkowe PGS): szuka bezpośrednio online bez AI.
   - **7-dniowa pamięć lokalna:** pobrane i przetłumaczone napisy są przechowywane w TV przez 7 dni.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 silników tłumaczenia AI

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Prywatność i Bezpieczeństwo

- **Szyfrowanie na urządzeniu:** wszystkie klucze API i tokeny są szyfrowane lokalnie przez **AndroidKeyStore AES-256-GCM**.
- **Strony QR tylko w sieci lokalnej:** działają tymczasowo pod losowym adresem w Twoim Wi-Fi.
- **Ultralekka (~487 KB) i zero zewnętrznych bibliotek:** plik APK ~487 KB w czystej Javie dla Android 9+ (Android TV / Google TV) i Fire OS 7+, open-source, bez reklam i śledzenia.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Pierwsze uruchomienie (bez komputera)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Krok 1: Włącz Opcje programisty
- **Fire TV:** Ustawienia › Mój Fire TV › Informacje — kliknij **7×** nazwę urządzenia.
- **Google TV / Android TV:** Ustawienia › System › Informacje — naciśnij **7×** OK na **Kompilacja systemu Android TV**.

### Krok 2: Wybierz metodę w Uprawnienia i ADB
- **Połączenie bezpośrednie (Fire TV / Android TV):** włącz **Debugowanie ADB** / **Debugowanie sieciowe**, wybierz **Połączenie bezpośrednie (Fire TV / Android TV)**, zaakceptuj jednorazowe lokalne VPN i zaznacz **Zawsze zezwalaj** przy debugowaniu USB.
- **Kod parowania (Google TV / Android 11+):** włącz **Debugowanie bezprzewodowe**, wybierz **Kod parowania (Google TV / Android 11+)**, zeskanuj QR telefonem *(przycisk **Pomoc** dostępny na stronie)* i wpisz 6-cyfrowy kod. Bez VPN.

## Instalacja

1. Pobierz `SubOverlay.apk` ze strony **Releases** tego repozytorium i zainstaluj na TV.
2. Otwórz **SubOverlay**, wybierz język, przyznaj uprawnienia i zaloguj się do swojej platformy.

<details>
<summary><b>Przyznawanie uprawnień z komputera (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Wsparcie

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Inne aplikacje autora

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Klimat Apple TV na Twoim Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> to klient bilibili dla Android TV od tego samego autora, w tym samym szklanym stylu, ze stabilniejszym odtwarzaniem i codziennym sprawdzaniem aktualizacji.</td>
</tr>
</table>

## Podziękowania i licencje

- **[Stickman](https://github.com/MohamedNofal/stickman)** autorstwa [MohamedNofal](https://github.com/MohamedNofal), MIT ([licencja](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
