https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="SubOverlay Banner" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Verzögerungsfreie doppelte schwebende Untertitel für Android TV, Fire TV, Android-Smartphones & Tablets.

Zweisprachige Untertitel, Online-Suche mit FFsubsync-Abgleich und 20 KI-Übersetzungs-Engines — für 41 unterstützte Player (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 Drittanbieter-Clients und 16 lokale Player ohne Anmeldung).
Kostenlos, Open Source, werbefrei, ohne PC einrichtbar.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · **Deutsch** · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Smartphone / Tablet)` · `Fire OS 7+` · `Kein Root` · `Kein PC nötig` · `46 Untertitelsprachen`

</div>

## So funktioniert es

Im Standardmodus **Automatisch** sucht SubOverlay Untertitel in dieser Reihenfolge:

1. **Untertitel, die schon im Video sind.** Ist deine Sprache dabei, zeigt SubOverlay sie direkt an, ohne Online-Suche und ohne KI.
2. **Online-Suche.** Fehlt deine Sprache, durchsucht SubOverlay die Untertitel-Seiten.
3. **KI-Übersetzung.** Findet sich online nichts Passendes, übersetzt die von dir eingerichtete KI die Untertitel aus dem Video.

- **Synchron zum Video:** Die Untertitel liegen in einer eigenen Ebene über dem Player und folgen dessen Wiedergabeposition. So passen sie auch nach Pausen und Sprüngen. Dein Video wird nie verändert.
- **Timing:** Online-Untertitel werden mit denen im Video verglichen und zeitlich angepasst.
- **KI-Übersetzung:** Sie beginnt bei der Zeile auf dem Bildschirm und arbeitet dann voraus. Fertige Zeilen werden auf dem Gerät gespeichert, sodass beim erneuten Abspielen keine KI mehr nötig ist.
- **Zweite Sprache:** Ist sie nicht im Video, übersetzt die KI sie direkt.

## Warum SubOverlay

### 🎬 Verzögerungsfreie doppelte Untertitel (41 unterstützte Player)

Folgt der Live-Wiedergabezeit deines Players auf **Android TV, Fire TV, Android-Smartphones und Tablets**:

- **6 offizielle Server-Plattformen:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 Drittanbieter-Clients:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Deine App ist nicht dabei? Melde dich bei der Plattform an und füge sie unter **Andere Apps** hinzu.
- **16 weitere Player (ohne Anmeldung) + freie App-Auswahl:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — plus **+ Andere installierte App wählen** für beliebige Player auf dem Gerät.
- **Haupt- & Zweituntertitel** in 46 Sprachen, gemeinsam oder getrennt (oben & unten), mit **6 Höhenstufen**, **Größen von 50 % bis 200 %**, **12 Farben** und sofortiger **Timing-Anpassung**.
- **Untertitel aus eigenen Dateien:** liest Textuntertitel in **MKV, WebM, MP4, M4V, MOV**-Dateien sowie **SRT, ASS, SSA, VTT**-Dateien neben dem Video, auf dem Gerät oder einem USB-Laufwerk. Funktioniert mit den Playern ohne Anmeldung und ist standardmäßig aus: unter **Plattformen › Andere Player** einschalten und den Dateizugriff erlauben.
- **Bild-in-Bild-Untertitel (PiP) auf Smartphones & Tablets:** schwebende Untertitel bleiben sichtbar, wenn der Player im PiP-Modus verkleinert weiterläuft.
- **Null Ressourcenverschwendung:** Schalte **Schwebende Untertitel** aus und alle Hintergrunddienste stoppen vollständig.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 So funktionieren die Untertitel (Anmeldung vs. ohne Anmeldung, Online-Suche & KI-Tokens)

Alles ist transparent gestaltet, um keine KI-Tokens zu verschwenden:

1. **Muss ich mich bei einem Medienserver anmelden?**
   **Nicht zwingend.** SubOverlay unterstützt zwei Modi:
   - **Medienserver-API-Modus** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** und ihre 19 Drittanbieter-Clients): Durch die Anmeldung liest SubOverlay eingebettete Textspuren, IMDb-IDs und Staffel-/Episodendaten aus und ermöglicht sowohl eingebettete Spuren ohne Token-Verbrauch als auch KI-Übersetzung. Für Kodi auf demselben Gerät sind weder Adresse noch Passwort nötig: Öffne Kodi und drücke dann in SubOverlay auf **Verbinden**.
   - **Andere Player (ohne Anmeldung)** (VLC, mpv, Next Player, Nuvio usw. oder jede gewählte App): Keine Server-Anmeldung nötig — SubOverlay sendet den Titel der aktiven Wiedergabe an **Cinemeta**, um zu prüfen, ob es sich um einen bekannten Film oder eine Serie handelt (Titel in jeder Sprache funktionieren; **Wikidata** gleicht sie nur über die IMDb-ID ab und erhält nie den Titel), und durchsucht **nur bei einem Treffer** Online-Untertiteldatenbanken (**OpenSubtitles, Subvault, Podnapisi, Xunlei** sowie ggf. **SubDL / SubSource**). Titel nicht erkannter lokaler oder privater Videos werden nicht an andere Untertitel-Websites gesendet. Enthält die Datei bereits die benötigten Untertitel, wird der Titel gar nicht gesendet. Ist eine KI-Übersetzung nötig, geht der Untertiteltext nur an die von dir gewählte KI. Wenn sich ein Video weiterhin nicht erkennen lässt und du eine KI-Engine eingerichtet hast, wird der Titel an diese Engine gesendet, um den Originaltitel zu ermitteln. Videodateinamen, Kameradateinamen und Videos unter 20 Minuten werden dafür nie gesendet.

2. **Das Video hat bereits meine Haupt- und Zweituntertitel — wird online gesucht oder KI genutzt?**
   **Nein (im Standardmodus „Automatisch“).** SubOverlay lädt die vorhandenen Textspuren direkt vom Server, gleicht die Zweitspur innerhalb von 400 Millisekunden an und zeigt sie an den gewählten Positionen — **keine Online-Suche, keine KI-Aufrufe, null Tokens verbraucht**. (Bei Auswahl von Traditionellem Chinesisch wird Vereinfachtes Chinesisch lokal kostenlos umgewandelt.)
   *Optionen für die Quellenpriorität:* **Online-Suche zuerst** sucht auch bei vorhandenen Spuren zuerst online; **KI-Übersetzung zuerst** bevorzugt die KI-Übersetzung, wenn eingebettete Textspuren vorhanden sind, und sucht dennoch online, falls keine Textspuren existieren.

3. **Was passiert im Modus „Automatisch“, wenn Untertitel fehlen?**
   - **Hauptuntertitel fehlt:** Sucht zuerst in Online-Quellen — ohne Schlüssel: **OpenSubtitles**, **Subvault** (nur Serien), **Podnapisi** und **Xunlei**; optionaler kostenloser KEY: **SubDL** und **SubSource**. Sind Zweituntertitel und eine KI-Engine aktiv, müssen Online-Treffer den **FFsubsync**-Abgleich (Konfidenz ≥ 0,65) bestehen; andernfalls wird eine eingebettete Textspur per **KI übersetzt**.
   - **Hauptuntertitel vorhanden, Zweituntertitel fehlt:** Nutzt die eingebettete Hauptspur und übersetzt den Zweituntertitel per **KI**.
   - **Keine Textspuren vorhanden** (z. B. nur PGS-Bilduntertitel): Sucht direkt online. Ist der gefundene Online-Untertitel nicht in deiner gewählten Sprache und eine KI-Engine ist eingerichtet, übersetzt SubOverlay ihn per **KI** (verbraucht Tokens).
   - **Konfigurierbarer lokaler Cache & Vorlauf-Übersetzung:** Geladene und übersetzte Untertitel werden lokal zwischengespeichert (Standard: **7 Tage, 100 MB**; einstellbar von **1 bis 90 Tagen oder nie löschen**, **50 MB bis 2 GB**, plus **Löschen mit einem Tipp**), sodass erneutes Ansehen keine Tokens kostet; beim Vorspulen wird sofort der Bereich rund um die aktuelle Position bevorzugt übersetzt.
   - **Lieber ein anderer Untertitel?** Öffne während der Wiedergabe **Untertitelquelle › Aktuelles Video: Untertitel wählen / suchen**, um selbst einen auszuwählen oder online zu suchen.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 KI-Übersetzungs-Engines

Nutze deinen eigenen API-Schlüssel — oder verbinde dich ganz ohne API-Schlüssel mit einem lokalen **Ollama / OpenAI-kompatiblen** Server im Heimnetz:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Am TV kannst du API-Schlüssel bequem per QR-Code vom Smartphone im selben WLAN einfügen; auf Smartphone und Tablet fügst du sie direkt in der App ein.

Antwortet deine KI nicht mehr, kann SubOverlay zu einer anderen von dir eingerichteten KI wechseln. Das ist standardmäßig aus: Aktiviere **Bei Ausfall automatisch zu anderer KI wechseln** unter **KI-API**. Der Untertiteltext wird dann auch an diese KI gesendet, was Kosten verursachen kann.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Datenschutz & Sicherheit zuerst

- **Verschlüsselte lokale Speicherung:** Alle KI-API-Schlüssel und Server-Tokens werden lokal per **AndroidKeyStore AES-256-GCM** verschlüsselt und niemals an Drittserver gesendet.
- **Datenübertragung bei der Online-Suche:** Bei der Suche nach Online-Untertiteln wird der Videotitel (oder die IMDb-ID) an die oben genannten Untertitel-Websites gesendet; der Modus **Andere Player (ohne Anmeldung)** sendet den Titel zuvor an **Cinemeta** (Film-/Seriendatenbank von Stremio) und sucht nur bei einem Treffer weiter. **Wikidata** erhält gegebenenfalls die IMDb-ID zur Titelprüfung, und ein weiterhin nicht erkannter Titel kann an die von dir eingerichtete KI-Engine gesendet werden. **Konten, Passwörter und API KEYs werden niemals an diese Websites gesendet.**
- **Lokale QR-Seiten:** Die Smartphone-Hilfsseite läuft nur im Heim-LAN unter einer zufälligen Einmal-URL und schließt sich sofort nach Verwendung.
- **Ultraleicht (947 KB) & ohne Drittanbieter-Bibliotheken:** Reines Java-APK (947 KB), unterstützt **Android 9+ (Android TV / Google TV / Smartphone / Tablet)** & **Fire OS 7+**, Open Source, keine Werbung, keine Tracker.

### 🌏 20 App-Sprachen, 46 Untertitelsprachen

Sowohl die App-Oberfläche als auch die Smartphone-QR-Seiten sind vollständig lokalisiert in:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 und 한국어.

Für Untertitel stehen 46 Sprachen zur Auswahl: die 20 oben genannten und zusätzlich:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Ersteinrichtung (ohne PC)

SubOverlay benötigt 3 Berechtigungen für synchronisierte Untertitel (**Über anderen Apps einblenden**, **Benachrichtigungszugriff**, **Nutzungszugriff**) sowie optional **Unbekannte Apps installieren** für In-App-Updates über GitHub.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android-Smartphone & Tablet (kein ADB nötig)

Auf Smartphones und Tablets erteilst du alle Berechtigungen direkt in den Systemeinstellungen — ohne Entwickleroptionen oder ADB:
1. Öffne **SubOverlay › Berechtigungen & ADB-Einrichtung** und tippe jede Berechtigung an, um **SubOverlay** im System zu aktivieren (**Über anderen Apps einblenden**, **Benachrichtigungszugriff**, **Nutzungszugriff** und optional **Unbekannte Apps installieren**).
2. *(Android 13+ bei APK-Sideload)* Falls ein Schalter als *„Eingeschränkte Einstellung“* ausgegraut ist, öffne **Android-Einstellungen › Apps › SubOverlay › ⋮ (oben rechts) › Eingeschränkte Einstellungen zulassen** und aktiviere den Schalter danach.
3. *Tipps:* Erlaube auf derselben Seite **Im Hintergrund ausführen (Akku-Optimierung ignorieren)**, damit das System SubOverlay bei langen Filmen nicht beendet, und passe Höhe/Größe für die Querformat-Wiedergabe an.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (ohne PC)

#### Schritt 1: Entwickleroptionen aktivieren

Drücke **Home** auf der Fernbedienung und öffne die TV-Einstellungen:
- **Fire TV:** Einstellungen › Mein Fire TV *(oder Gerät & Software)* › Info — **7-mal** auf den Gerätenamen klicken.
- **Google TV / Android TV:** Einstellungen › System › Info — **7-mal** OK auf **Android TV OS-Build** drücken.

#### Schritt 2: Methode unter „Berechtigungen & ADB-Einrichtung“ wählen

- **Direktverbindung (Fire TV / Android TV)**
  1. Aktiviere in den Entwickleroptionen **ADB-Debugging** oder **Netzwerk-Debugging**.
  2. Wähle in SubOverlay › **Berechtigungen & ADB-Einrichtung** den Punkt **Direktverbindung (Fire TV / Android TV)**.
  3. Bestätige die **Verbindungsanfrage (VPN)** mit **OK** (wird einmalig lokal nur für diesen TV genutzt und sofort beendet).
  4. Setze bei „**USB-Debugging zulassen?**“ das Häkchen bei **Immer zulassen** und drücke **OK**.

- **Kopplungscode-Verbindung (Google TV / Android 11+)**
  1. Aktiviere in den Entwickleroptionen **Kabelloses Debugging**.
  2. Wähle in SubOverlay › **Berechtigungen & ADB-Einrichtung** den Punkt **Kopplungscode-Verbindung (Google TV / Android 11+)** und scanne den QR-Code mit dem Smartphone *(tippe auf **Hilfe** auf der Smartphone-Seite für eine Schritt-für-Schritt-Anleitung)*.
  3. Öffne am TV **Kabelloses Debugging › Gerät über Kopplungscode koppeln** und gib den 6-stelligen Code am Smartphone ein. Kein VPN nötig.

*Unsicher?* Öffne **Kabelloses Debugging**: Siehst du „**Gerät über Kopplungscode koppeln**“, wähle **Kopplungscode-Verbindung**; sonst **Direktverbindung**.

## Installation

1. **APK installieren:** Lade `SubOverlay.apk` von der **Releases**-Seite dieses Repositories herunter (am TV per **Downloader** oder `adb install`; auf Smartphone/Tablet direkt antippen).
   - **Am TV:** Öffne **Downloader** und gib den Code **8502416** ein.
2. **SubOverlay öffnen**, Sprache wählen, Berechtigungen erteilen (auf Smartphone/Tablet direkt in den Einstellungen; am TV per **Direktverbindung** oder **Kopplungscode-Verbindung**), Medienplattform anmelden oder **Andere Player (ohne Anmeldung)** aktivieren und optional eine KI-Engine einrichten.
3. **Video abspielen** in einem unterstützten Player — die schwebenden Untertitel erscheinen automatisch.

Künftige Updates lassen sich direkt unter **Über › Updates** prüfen und installieren.

<details>
<summary><b>Automatische Einrichtung fehlgeschlagen? Berechtigungen per PC erteilen</b></summary>

<br>

Ersetze `192.168.1.50` durch die IP-Adresse deines TVs:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Berechtigung | Zweck |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Blendet schwebende Untertitel über dem Player ein |
| Benachrichtigungszugriff (`CaptionService`) | Liest die aktive Medien-Wiedergabezeit für verzögerungsfreie Synchronisation (liest niemals Benachrichtigungen) |
| `GET_USAGE_STATS` | Erkennt, wann dein Player im Vordergrund ist, und blendet Untertitel sonst automatisch aus |
| `REQUEST_INSTALL_PACKAGES` | Optional — ermöglicht direkte GitHub-Updates unter **Über › Updates** |
| `cmd deviceidle whitelist` | Optional — lässt SubOverlay im Hintergrund weiterlaufen (ohne Akku-Optimierung) |

</details>

<details>
<summary><b>Selbst kompilieren</b></summary>

<br>

Benötigt **JDK 17+** und das **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# kennethlo321/suboverlay klonen, dann:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ SubOverlay unterstützen

SubOverlay ist kostenlos, Open Source, werbe- und trackingfrei. Wenn es deine Filmabende verbessert, hilft ein Kaffee bei der Weiterentwicklung!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Weitere Apps desselben Autors

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Startbildschirm im Apple-TV-Milchglasstil für Android TV & Fire TV, werbefrei und ohne PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Bilibili-Client für Android TV im selben klaren Glasdesign.</td>
</tr>
</table>

## Danksagung & Lizenzen

- **[Stickman](https://github.com/MohamedNofal/stickman)** von [MohamedNofal](https://github.com/MohamedNofal), MIT ([Lizenz](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): lokaler ADB-Client, Userspace-TCP-Stack und Loopback-VPN-Technik für die PC-freie Einrichtung.
- **Logos**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Nicht verbunden mit Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon oder Google. Alle Marken gehören ihren jeweiligen Eigentümern.</sub>
</div>
