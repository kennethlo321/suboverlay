https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="Baner SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Podwójne pływające napisy bez opóźnień dla Android TV, Fire TV, telefonów i tabletów Android.

Dwujęzyczne napisy, wyszukiwanie online z synchronizacją FFsubsync i 20 silników tłumaczenia AI — w 41 obsługiwanych odtwarzaczach (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 klientów zewnętrznych i 16 lokalnych odtwarzaczy bez logowania).
Darmowe, open-source, bez reklam, bez komputera.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · **Polski** · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Telefon / Tablet)` · `Fire OS 7+` · `Bez Roota` · `Bez PC` · `46 języków napisów`

</div>

## Jak to działa

W domyślnym trybie **Automatycznie** SubOverlay szuka napisów w tej kolejności:

1. **Napisy, które już są w filmie.** Jeśli są w wybranym języku, SubOverlay od razu je wyświetla, bez szukania online i bez AI.
2. **Wyszukiwanie online.** Jeśli brakuje Twojego języka, SubOverlay przeszukuje serwisy z napisami.
3. **Tłumaczenie AI.** Jeśli online nie ma nic odpowiedniego, skonfigurowana przez Ciebie AI tłumaczy napisy zawarte w filmie.

- **Zgodnie z filmem:** napisy są w osobnej warstwie nad odtwarzaczem i podążają za jego pozycją, więc pasują także po pauzie lub przewinięciu. Sam film nie jest zmieniany.
- **Synchronizacja:** napisy z sieci są porównywane z napisami w filmie i odpowiednio przesuwane.
- **Tłumaczenie AI:** zaczyna się od linijki widocznej na ekranie i idzie dalej. Gotowe linijki są zapisywane na urządzeniu, więc przy ponownym oglądaniu AI nie jest już używana.
- **Drugi język:** jeśli nie ma go w filmie, od razu tłumaczy go AI.

## Dlaczego SubOverlay

### 🎬 Podwójne pływające napisy bez opóźnień (41 obsługiwanych odtwarzaczy)

Śledzi zegar odtwarzania w czasie rzeczywistym na **Android TV, Fire TV, telefonach i tabletach Android**:

- **6 oficjalnych platform serwerowych:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 klientów firm trzecich:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Twojej aplikacji nie ma na liście? Zaloguj się na platformę i dodaj ją w sekcji **Inne aplikacje**.
- **16 innych odtwarzaczy (bez logowania) + własny wybór:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — oraz **+ Wybierz inną zainstalowaną aplikację** dla dowolnego odtwarzacza.
- **Napisy główne i dodatkowe** w 46 językach, wyświetlane razem lub osobno (góra i dół), z **6 wysokościami**, **rozmiarem od 50% do 200%**, **12 kolorami** i natychmiastową regulacją **przesunięcia czasowego**.
- **Napisy z własnych plików:** odczytuje napisy tekstowe wewnątrz plików **MKV, WebM, MP4, M4V, MOV** oraz pliki **SRT, ASS, SSA, VTT** obok filmu, na urządzeniu lub dysku USB. Działa z odtwarzaczami bez logowania i jest domyślnie wyłączone: włącz w **Platformy › Inne odtwarzacze** i zezwól na dostęp do plików.
- **Napisy w trybie Obraz w obrazie (PiP) na telefonach i tabletach:** pływające napisy pozostają widoczne, gdy odtwarzacz działa w małym oknie PiP.
- **Zero marnowania zasobów:** wyłącz **Pływające napisy**, a wszystkie usługi w tle całkowicie się zatrzymają.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Jak działają napisy (Logowanie vs bez logowania, wyszukiwanie online i tokeny AI)

Wszystko zaprojektowano przejrzyście, aby nie marnować tokenów AI:

1. **Czy muszę logować się do serwera mediów?**
   **Niekoniecznie.** SubOverlay obsługuje dwa tryby:
   - **Tryb API serwera mediów** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** i 19 klientów firm trzecich): logowanie pozwala pobierać wbudowane ścieżki tekstowe, ID IMDb oraz numer sezonu/odcinka, odblokowując zarówno wbudowane napisy bez tokenów, jak i tłumaczenie AI. Kodi na tym samym urządzeniu nie wymaga adresu ani hasła: otwórz Kodi, a następnie naciśnij **Połącz** w SubOverlay.
   - **Tryb Inne odtwarzacze (bez logowania)** (VLC, mpv, Next Player, Nuvio itd. lub dowolna wybrana aplikacja): bez logowania do serwera — SubOverlay wysyła tytuł odtwarzanego wideo do **Cinemeta**, aby sprawdzić, czy to znany film lub serial (działają tytuły w dowolnym języku; **Wikidata** weryfikuje je wyłącznie na podstawie ID IMDb i nigdy nie otrzymuje tytułu), i **tylko w razie dopasowania** przeszukuje internetowe bazy napisów (**OpenSubtitles, Subvault, Podnapisi, Xunlei** oraz **SubDL / SubSource**, jeśli skonfigurowano). Tytuły niedopasowanych nagrań lokalnych i domowych nie są wysyłane do innych serwisów z napisami. Jeśli plik ma już potrzebne napisy, tytuł w ogóle nie jest wysyłany. Gdy potrzebne jest tłumaczenie AI, tekst napisów trafia tylko do wybranego silnika AI. Jeśli wideo nadal nie zostanie rozpoznane, a masz skonfigurowany silnik AI, tytuł jest wysyłany do tego silnika w celu znalezienia oryginalnego tytułu. Nazwy plików wideo, nazwy plików z aparatu ani filmy krótsze niż 20 minut nigdy nie są w tym celu wysyłane.

2. **Film ma już moje napisy główne i dodatkowe — czy aplikacja szuka online lub używa AI?**
   **Nie (w domyślnym trybie Automatycznie).** SubOverlay pobiera istniejące ścieżki tekstowe z serwera, wyrównuje dodatkową ścieżkę w granicach 400 milisekund i wyświetla je — **bez wyszukiwania online, bez wywołań AI, zero zużytych tokenów**. (Dla języka chińskiego tradycyjnego automatycznie i za darmo konwertuje lokalnie chiński uproszczony.)
   *Opcje priorytetu źródła:* **Najpierw szukaj online** szuka najpierw online nawet przy obecności wbudowanych ścieżek; **Najpierw tłumaczenie AI** preferuje tłumaczenie AI, gdy dostępne są wbudowane ścieżki tekstowe, a w ich braku nadal wyszukuje napisy online.

3. **Co dzieje się w trybie Automatycznie, gdy brakuje napisów?**
   - **Brak głównych napisów:** najpierw przeszukuje źródła online — bez klucza: **OpenSubtitles**, **Subvault** (tylko seriale), **Podnapisi** i **Xunlei**; opcjonalny darmowy klucz: **SubDL** i **SubSource**. Jeśli włączone są napisy dodatkowe oraz silnik AI, wynik online musi przejść dopasowanie **FFsubsync** (pewność ≥ 0,65); w przeciwnym razie tłumaczy wbudowaną ścieżkę tekstową przez **AI**.
   - **Główne są, brak dodatkowych:** używa wbudowanej ścieżki głównej i tłumaczy dodatkową przez **AI**.
   - **Brak wbudowanych ścieżek tekstowych** (np. tylko napisy obrazkowe PGS): wyszukuje napisy bezpośrednio online. Jeśli znalezione napisy online są w innym języku niż wybrany i skonfigurowano silnik AI, SubOverlay przetłumaczy je przez **AI** (zużywając tokeny).
   - **Konfigurowalna lokalna pamięć podręczna i priorytetowe tłumaczenie przy przewijaniu:** pobrane i przetłumaczone napisy są zapisywane lokalnie (domyślnie **7 dni, 100 MB**; zakres **1–90 dni lub nigdy nie usuwaj**, **50 MB – 2 GB**, plus **czyszczenie jednym dotknięciem**), więc ponowne odtwarzanie nie zużywa tokenów ponownie; po przewinięciu do przodu najpierw tłumaczone są kwestie wokół bieżącej pozycji.
   - **Wolisz inne napisy?** Podczas odtwarzania otwórz **Źródło napisów › Bieżące wideo: wybierz / szukaj napisów**, aby wybrać je samodzielnie lub poszukać online.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 silników tłumaczenia AI

Użyj własnego klucza API — lub połącz się bez klucza z lokalnym serwerem **Ollama / kompatybilnym z OpenAI** w swojej sieci LAN:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Na TV zeskanuj kod QR telefonem w tej samej sieci Wi-Fi, aby wygodnie wkleić klucze; na telefonie i tablecie wklej je bezpośrednio w aplikacji.

Jeśli AI przestanie odpowiadać, SubOverlay może przejść na inną skonfigurowaną AI. Domyślnie jest to wyłączone: włącz **Przełącz na inną AI, gdy obecna nie działa** w **AI API**. Tekst napisów trafi wtedy także do tej AI, co może wiązać się z opłatami.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Prywatność i bezpieczeństwo przede wszystkim

- **Szyfrowane przechowywanie lokalne:** wszystkie klucze API i tokeny serwerów są szyfrowane lokalnie za pomocą **AndroidKeyStore AES-256-GCM** i nigdy nie trafiają na obce serwery.
- **Dane wysyłane przy wyszukiwaniu online:** podczas szukania napisów online tytuł wideo (lub IMDb ID) jest wysyłany do wymienionych wyżej serwisów z napisami; tryb **Inne odtwarzacze (bez logowania)** wysyła tytuł również do **Cinemeta** (bazy filmów i seriali Stremio) i szuka dalej tylko po dopasowaniu. **Wikidata** może otrzymać ID IMDb w celu potwierdzenia tytułu, a tytuł, którego nadal nie udało się rozpoznać, może zostać wysłany do skonfigurowanego przez Ciebie silnika AI. **Twoje konta, hasła i API KEY nigdy nie są wysyłane do tych serwisów.**
- **Lokalne strony QR:** strona na telefonie działa wyłącznie w domowej sieci LAN pod losowym jednorazowym adresem i zamyka się natychmiast po użyciu.
- **Ultralekka (947 KB) i zero zewnętrznych bibliotek:** czysta Java APK (947 KB), obsługuje **Android 9+ (Android TV / Google TV / Telefon / Tablet)** i **Fire OS 7+**, open-source, bez reklam i śledzenia.

### 🌏 20 języków aplikacji, 46 języków napisów

Zarówno interfejs aplikacji, jak i strony QR na telefon są w pełni przetłumaczone na 20 języków:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 i 한국어.

Do wyboru jest 46 języków napisów: 20 powyższych oraz:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Pierwsza konfiguracja (bez komputera)

SubOverlay wymaga 3 uprawnień do wyświetlania zsynchronizowanych napisów (**Wyświetlanie nad innymi aplikacjami**, **Dostęp do powiadomień**, **Dostęp do danych o użyciu**) oraz opcjonalnie **Instalowanie nieznanych aplikacji** dla aktualizacji z GitHub w aplikacji.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Telefon i tablet Android (bez ADB)

Na telefonach i tabletach wszystkie uprawnienia przyznasz bezpośrednio w Ustawieniach systemu — bez opcji programisty i ADB:
1. Otwórz **SubOverlay › Uprawnienia i ADB** i kliknij każdą pozycję, aby włączyć **SubOverlay** (**Wyświetlanie nad innymi aplikacjami**, **Dostęp do powiadomień**, **Dostęp do danych o użyciu** oraz opcjonalnie **Instalowanie nieznanych aplikacji**).
2. *(Android 13+ po ręcznej instalacji APK)* Jeśli przełącznik jest wyszarzony z komunikatem *„Ograniczone ustawienie”*, wejdź w **Ustawienia Androida › Aplikacje › SubOverlay › ⋮ (prawy górny róg) › Zezwól na ograniczone ustawienia**, a następnie włącz uprawnienie.
3. *Wskazówki:* na tej samej stronie zezwól na **Działanie w tle (ignoruj optymalizację baterii)**, aby system nie zamknął SubOverlay podczas długiego filmu, i dopasuj wysokość/rozmiar napisów w trybie poziomym.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (bez komputera)

#### Krok 1: Włącz Opcje programisty

Naciśnij **Home** na pilocie i otwórz Ustawienia TV:
- **Fire TV:** Ustawienia › Mój Fire TV *(lub Urządzenie i oprogramowanie)* › Informacje — kliknij nazwę urządzenia **7 razy**.
- **Google TV / Android TV:** Ustawienia › System › Informacje — naciśnij OK **7 razy** na **Kompilacja systemu Android TV**.

#### Krok 2: Wybierz metodę w Uprawnienia i ADB

- **Połączenie bezpośrednie (Fire TV / Android TV)**
  1. W Opcjach programisty włącz **Debugowanie ADB** lub **Debugowanie sieciowe**.
  2. W SubOverlay › **Uprawnienia i ADB** wybierz **Połączenie bezpośrednie (Fire TV / Android TV)**.
  3. Gdy pojawi się **Żądanie połączenia (VPN)**, naciśnij **OK** (używane raz lokalnie tylko na tym TV i natychmiast zamykane).
  4. W oknie „**Zezwolić na debugowanie USB?**” zaznacz **Zawsze zezwalaj** i naciśnij **OK**.

- **Kod parowania (Google TV / Android 11+)**
  1. W Opcjach programisty włącz **Debugowanie bezprzewodowe**.
  2. W SubOverlay › **Uprawnienia i ADB** wybierz **Kod parowania (Google TV / Android 11+)** i zeskanuj kod QR telefonem *(kliknij **Pomoc** na stronie telefonu, aby zobaczyć instrukcję krok po kroku)*.
  3. Na TV otwórz **Debugowanie bezprzewodowe › Sparuj urządzenie za pomocą kodu** i wpisz 6-cyfrowy kod na telefonie. VPN nie jest wymagany.

*Nie wiesz, którą metodę wybrać?* Otwórz **Debugowanie bezprzewodowe**: jeśli widzisz „**Sparuj urządzenie za pomocą kodu**”, wybierz **Kod parowania**; w przeciwnym razie **Połączenie bezpośrednie**.

## Instalacja

1. **Zainstaluj APK:** pobierz `SubOverlay.apk` ze strony **Releases** tego repozytorium (na TV przez **Downloader** lub `adb install`; na telefonie/tablecie stuknij bezpośrednio plik APK).
   - **Na TV:** otwórz **Downloader** i wpisz kod **8502416**.
2. **Otwórz SubOverlay**, wybierz język, przyznaj uprawnienia (bezpośrednio w Ustawieniach na telefonie/tablecie, lub przez **Połączenie bezpośrednie** / **Kod parowania** na TV), zaloguj się na platformę lub włącz **Inne odtwarzacze (bez logowania)** i opcjonalnie skonfiguruj silnik AI.
3. **Odtwórz film** w dowolnym obsługiwanym odtwarzaczu — pływające napisy pojawią się automatycznie.

Kolejne aktualizacje sprawdzisz i zainstalujesz w **O aplikacji › Aktualizacje**.

<details>
<summary><b>Automatyczna konfiguracja nie zadziałała? Przyznaj uprawnienia z komputera</b></summary>

<br>

Zamień `192.168.1.50` na adres IP swojego TV:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Uprawnienie | Cel |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Wyświetla pływające napisy nad odtwarzaczem |
| Dostęp do powiadomień (`CaptionService`) | Odczytuje zegar aktywnej sesji multimedialnej dla synchronizacji bez opóźnień (nigdy nie czyta powiadomień) |
| `GET_USAGE_STATS` | Wykrywa, kiedy odtwarzacz jest na pierwszym planie, aby ukrywać napisy w innych aplikacjach |
| `REQUEST_INSTALL_PACKAGES` | Opcjonalne — umożliwia bezpośrednią instalację wydań GitHub w **O aplikacji › Aktualizacje** |
| `cmd deviceidle whitelist` | Opcjonalne — pozwala SubOverlay działać w tle (bez optymalizacji baterii) |

</details>

<details>
<summary><b>Zbuduj samodzielnie</b></summary>

<br>

Wymaga **JDK 17+** oraz **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Sklonuj kennethlo321/suboverlay, a następnie:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Wesprzyj SubOverlay

SubOverlay jest darmowy, open-source, bez reklam i śledzenia. Jeśli uprzyjemnia Twoje wieczory filmowe, kawa pomoże w dalszym rozwoju!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Inne aplikacje tego samego autora

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Ekran główny w stylu matowego szkła Apple TV dla Android TV i Fire TV, bez reklam i bez komputera.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Klient Bilibili dla Android TV w tym samym czystym szklanym stylu.</td>
</tr>
</table>

## Podziękowania i licencje

- **[Stickman](https://github.com/MohamedNofal/stickman)** autorstwa [MohamedNofal](https://github.com/MohamedNofal), MIT ([licencja](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): lokalny klient ADB, stos TCP w przestrzeni użytkownika oraz technika loopback VPN do konfiguracji bez komputera.
- **Logotypy**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Brak powiązań z Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon ani Google. Wszystkie znaki towarowe należą do ich właścicieli.</sub>
</div>
