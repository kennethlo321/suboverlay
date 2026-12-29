<div align="center">

<img src="../banner.webp" alt="SubOverlay Banner" width="360">

# SubOverlay

### Verzögerungsfreie zweisprachige Untertitel für Android TV & Fire TV.

Doppelte Untertitel, Online-Suche mit FFsubsync-Abgleich und 14 KI-Übersetzungs-APIs — für Emby, Jellyfin, Kodi, Plex und Stremio.
Kostenlos, Open Source, werbefrei, ohne Computer einrichtbar.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · **Deutsch** · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Kein Root` · `Ohne Computer` · `20 Sprachen`

</div>

## Warum SubOverlay

### 🎬 Verzögerungsfreie zweisprachige Untertitel

Folgt der Live-Wiedergabezeit von **Emby, Jellyfin, Kodi, Plex und Stremio**.

- **Haupt- & Zweituntertitel** in 20 Sprachen — zusammen oder getrennt (oben & unten).
- **6 Bildschirmhöhen**, **4 Schriftgrößen** und sofortiger **Zeitversatz** per Fernbedienung.
- **Keine Ressourcenverschwendung:** Ist **Schwebende Untertitel** aus, stoppen alle Hintergrunddienste vollständig.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 So funktionieren die Untertitel (Anmeldung, Online-Suche & KI-Tokens)

1. **Muss ich mich bei einer Medienplattform anmelden?**
   **Ja.** Androids Mediensitzung liefert nur Titel und Dauer — keine eingebetteten Untertitelspuren, IMDb-IDs oder Episodendaten. Durch die Anmeldung bei **Emby, Jellyfin, Kodi, Plex oder Stremio** liest SubOverlay Spuren und exakte Videodaten aus. Nicht angemeldete Player werden ignoriert.

2. **Das Video hat bereits meine Haupt- und Zweituntertitel — wird online gesucht oder KI genutzt?**
   **Nein (im Standardmodus „Automatisch“).** Die vorhandenen Textspuren werden direkt vom Server geladen, innerhalb von 400 ms synchronisiert und an deinen Positionen angezeigt — **keine Online-Suche, keine KI, 0 Tokens**.
   *Ausnahme:* wenn du **Quellenpriorität** manuell auf **Online-Suche zuerst** stellst.

3. **Was passiert im Modus „Automatisch“, wenn Untertitel fehlen?**
   - **Hauptuntertitel fehlt:** sucht zuerst bei **OpenSubtitles** und **Xunlei**. Bei aktivem Zweituntertitel + KI-Schlüssel muss das Ergebnis den **FFsubsync**-Abgleich bestehen (Konfidenz ≥ 0,65); sonst folgt **KI-Übersetzung** aus einer eingebetteten Textspur.
   - **Hauptuntertitel vorhanden, Zweituntertitel fehlt:** nutzt die vorhandene Hauptspur und übersetzt den Zweituntertitel per **KI**.
   - **Gar keine Textspuren vorhanden** (z. B. nur PGS-Bilduntertitel): sucht direkt online ohne KI-Aufruf.
   - **7-Tage-Cache:** geladene und übersetzte Untertitel werden 7 Tage lokal gespeichert.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 KI-Übersetzungs-APIs

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Datenschutz & Sicherheit

- **Verschlüsselt auf dem TV:** Alle API-Schlüssel und Server-Tokens werden lokal mit **AndroidKeyStore AES-256-GCM** verschlüsselt.
- **QR-Seiten nur im Heimnetz:** laufen nur kurzzeitig auf einem zufälligen Pfad im lokalen WLAN.
- **Ultraleicht (~487 KB) & keine Drittbibliotheken:** ~487 KB APK in reinem Java für Android 9+ (Android TV / Google TV) & Fire OS 7+, Open Source, keine Werbung, keine Tracker.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Ersteinrichtung (ohne Computer)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Schritt 1: Entwickleroptionen aktivieren
- **Fire TV:** Einstellungen › Mein Fire TV › Info — **7×** auf den Gerätenamen klicken.
- **Google TV / Android TV:** Einstellungen › System › Info — **7×** OK auf **Android TV-Betriebssystem-Build**.

### Schritt 2: Methode unter Berechtigungen & ADB wählen
- **Direktverbindung (Fire TV / Android TV):** **ADB-Debugging** / **Netzwerk-Debugging** aktivieren, **Direktverbindung (Fire TV / Android TV)** wählen, einmalige lokale VPN-Anfrage mit **OK** bestätigen und **Immer zulassen** bei USB-Debugging anklicken.
- **Kopplungscode-Verbindung (Google TV / Android 11+):** **Kabelloses Debugging** einschalten, **Kopplungscode-Verbindung (Google TV / Android 11+)** wählen, QR mit dem Handy scannen *(**Hilfe**-Taste auf der Handy-Seite verfügbar)* und 6-stelligen Code eingeben. Kein VPN nötig.

## Installation

1. `SubOverlay.apk` auf der **Releases**-Seite dieses Repositorys herunterladen und auf dem TV installieren.
2. **SubOverlay** öffnen, Sprache wählen, Berechtigungen erteilen und bei deiner Medienplattform anmelden.

<details>
<summary><b>Berechtigungen per Computer erteilen (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Unterstützen

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Weitere Apps vom selben Autor

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Das Apple-TV-Gefühl auf deinem Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> ist ein bilibili-Client für Android TV vom selben Entwickler, im selben Glasdesign, mit stabilerer Wiedergabe und täglicher Update-Prüfung.</td>
</tr>
</table>

## Credits & Lizenzen

- **[Stickman](https://github.com/MohamedNofal/stickman)** von [MohamedNofal](https://github.com/MohamedNofal), MIT ([Lizenz](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
