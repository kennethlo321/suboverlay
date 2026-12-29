<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

### Doppi sottotitoli mobili senza ritardo per Android TV e Fire TV.

Sottotitoli bilingue, ricerca online con sincronizzazione FFsubsync e 14 motori AI — per Emby, Jellyfin, Kodi, Plex e Stremio.
Gratuito, open-source, senza pubblicità, senza computer.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · **Italiano** · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Senza root` · `Senza computer` · `20 lingue`

</div>

## Perché SubOverlay

### 🎬 Doppi sottotitoli mobili senza ritardo

Segue in tempo reale l'orologio di riproduzione su **Emby, Jellyfin, Kodi, Plex e Stremio**.

- **Sottotitolo principale e secondario** in 20 lingue — insieme o separati (in alto e in basso).
- **6 altezze schermo**, **4 dimensioni testo** e **anticipo/ritardo** immediato dal telecomando.
- **Zero spreco di risorse:** disattivando **Sottotitoli mobili** si fermano tutti i processi in background.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Come funzionano i sottotitoli (Accesso piattaforma, Ricerca online e Token AI)

1. **Devo accedere a una piattaforma multimediale?**
   **Sì.** Android espone solo titolo e durata — non le tracce sottotitoli, l'ID IMDb né gli episodi. Accedere a **Emby, Jellyfin, Kodi, Plex o Stremio** permette di leggere tracce e metadati esatti. I player non connessi vengono ignorati.

2. **Il video ha già i sottotitoli principale e secondario — cerca online o usa l'AI?**
   **No (in modalità Auto predefinita).** Scarica le tracce testo dal tuo server, allinea il secondario entro 400 ms e li mostra — **nessuna ricerca online, nessuna AI, 0 token**.
   *Eccezione:* se imposti manualmente **Priorità fonte** su **Prima ricerca online**.

3. **In modalità Auto, cosa succede se mancano i sottotitoli?**
   - **Manca il principale:** cerca prima su **OpenSubtitles** e **Xunlei**. Con secondario + chiave AI attivi, il risultato deve superare **FFsubsync** (affidabilità ≥ 0,65); altrimenti traduce con **AI** una traccia testo integrata.
   - **Principale presente, manca il secondario:** usa il principale integrato e traduce il secondario con **AI**.
   - **Nessuna traccia testo integrata** (es. solo PGS immagine): cerca online direttamente senza chiamare AI.
   - **Cache locale di 7 giorni:** i sottotitoli scaricati e tradotti restano salvati sulla TV per 7 giorni.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 motori di traduzione AI

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacy e Sicurezza

- **Cifratura locale:** tutte le chiavi API e i token sono cifrati sulla TV con **AndroidKeyStore AES-256-GCM**.
- **Pagine QR solo in LAN:** attive temporaneamente su un percorso casuale del tuo Wi-Fi domestico.
- **Ultraleggera (~487 KB) e zero librerie esterne:** APK in Java puro di ~487 KB per Android 9+ (Android TV / Google TV) e Fire OS 7+, open-source, senza pubblicità né tracker.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Primo avvio (senza computer)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Passo 1: Attiva le Opzioni sviluppatore
- **Fire TV:** Impostazioni › La mia Fire TV › Informazioni — clicca **7 volte** sul nome del dispositivo.
- **Google TV / Android TV:** Impostazioni › Sistema › Informazioni — premi **7 volte** OK su **Build del sistema operativo Android TV**.

### Passo 2: Scegli un metodo in Permessi e ADB
- **Connessione diretta (Fire TV / Android TV):** attiva **Debug ADB** / **Debug di rete**, scegli **Connessione diretta (Fire TV / Android TV)**, accetta la richiesta VPN locale unica e spunta **Consenti sempre** su debug USB.
- **Connessione con codice (Google TV / Android 11+):** attiva **Debug wireless**, scegli **Connessione con codice (Google TV / Android 11+)**, scansiona il QR col telefono *(pulsante **Guida** incluso)* e inserisci il codice a 6 cifre. Senza VPN.

## Installazione

1. Scarica `SubOverlay.apk` dalla pagina **Releases** di questo repository e installalo sulla TV.
2. Apri **SubOverlay**, scegli la lingua, concedi i permessi e accedi alla tua piattaforma.

<details>
<summary><b>Concedi i permessi da computer (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Supporta il progetto

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Altre app dello stesso autore

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Lo stile Apple TV sulla tua Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> è un client bilibili per Android TV dello stesso autore, nello stesso stile di vetro, con riproduzione più stabile e controllo quotidiano degli aggiornamenti.</td>
</tr>
</table>

## Crediti e licenze

- **[Stickman](https://github.com/MohamedNofal/stickman)** di [MohamedNofal](https://github.com/MohamedNofal), MIT ([licenza](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
