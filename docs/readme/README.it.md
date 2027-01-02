https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Doppi sottotitoli fluttuanti a latenza zero per Android TV, Fire TV, smartphone e tablet Android.

Sottotitoli bilingue, ricerca online con allineamento FFsubsync e 20 motori di traduzione IA — su 41 lettori supportati (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 client di terze parti e 16 lettori locali senza accesso).
Gratuito, open source, senza pubblicità, senza bisogno di PC.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · **Italiano** · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Smartphone / Tablet)` · `Fire OS 7+` · `Senza Root` · `Senza PC` · `46 lingue per i sottotitoli`

</div>

## Come funziona

Nella modalità predefinita **Auto**, SubOverlay cerca i sottotitoli in quest'ordine:

1. **Sottotitoli già presenti nel video.** Se sono nella lingua che vuoi, SubOverlay li mostra subito, senza cercare online e senza usare l'IA.
2. **Ricerca online.** Se manca la tua lingua, SubOverlay cerca nei siti di sottotitoli.
3. **Traduzione IA.** Se online non si trova nulla di adatto, l'IA che hai configurato traduce i sottotitoli presenti nel video.

- **Sincronizzati con il video:** i sottotitoli compaiono in un livello separato sopra il lettore e ne seguono la posizione di riproduzione, quindi restano allineati anche con pause e salti. Il video non viene mai modificato.
- **Tempi:** i sottotitoli online vengono confrontati con quelli del video e spostati per farli coincidere.
- **Traduzione IA:** parte dalla riga sullo schermo e prosegue in avanti. Le righe tradotte vengono salvate sul dispositivo, quindi rivedere il video non richiede di nuovo l'IA.
- **Seconda lingua:** se non è nel video, l'IA la traduce direttamente.

## Perché SubOverlay

### 🎬 Sottotitoli doppi flottanti senza ritardo (41 lettori supportati)

Segue in tempo reale l'orologio di riproduzione su **Android TV, Fire TV, smartphone e tablet Android**:

- **6 piattaforme server ufficiali:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 client di terze parti:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. La tua app non è nell’elenco? Accedi alla piattaforma e aggiungila in **Altre app**.
- **16 altri player (senza accesso) + selettore app:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — più **+ Scegli un'altra app installata** per qualsiasi player sul dispositivo.
- **Sottotitolo principale e secondario** in 46 lingue, insieme o separati (in alto e in basso), con **6 altezze**, **dimensioni dal 50% al 200%**, **12 colori** e regolazione immediata dello **sfasamento temporale**.
- **Sottotitoli dei tuoi file:** legge i sottotitoli di testo all'interno dei file **MKV, WebM, MP4, M4V, MOV** e i file **SRT, ASS, SSA, VTT** accanto al video, sul dispositivo o su un'unità USB. Funziona con i lettori senza accesso ed è disattivato per impostazione predefinita: attivalo in **Piattaforme › Altri lettori** e consenti l'accesso ai file.
- **Sottotitoli Picture-in-Picture (PiP) su telefoni e tablet:** i sottotitoli flottanti restano visibili anche quando il lettore è ridotto in finestra PiP.
- **Zero spreco di risorse:** disattiva **Sottotitoli mobili** e tutti i servizi in background si arrestano completamente.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Come funzionano i sottotitoli (Accesso vs senza accesso, ricerca online e token IA)

Tutto è trasparente e pensato per non sprecare token IA:

1. **Devo accedere a un media server?**
   **Non necessariamente.** SubOverlay supporta due modalità:
   - **Modalità API Media Server** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** e i loro 19 client di terze parti): l'accesso consente di leggere tracce testuali integrate, ID IMDb e stagione/episodio esatti, attivando sia tracce integrate a zero token sia traduzione IA. Kodi sullo stesso dispositivo non richiede indirizzo né password: apri Kodi, poi premi **Connetti** in SubOverlay.
   - **Modalità Altri lettori (senza accesso)** (VLC, mpv, Next Player, Nuvio, ecc. o qualsiasi app scelta): nessun accesso al server richiesto — SubOverlay invia il titolo in riproduzione a **Cinemeta** per verificare se si tratta di un film o di una serie conosciuta (funzionano titoli in qualsiasi lingua; **Wikidata** li verifica usando solo l'ID IMDb, senza mai ricevere il titolo) e **solo in caso di corrispondenza** cerca nei database di sottotitoli online (**OpenSubtitles, Subvault, Podnapisi, Xunlei**, più **SubDL / SubSource** se configurati). I titoli dei video locali o personali senza corrispondenza non vengono inviati ad altri siti di sottotitoli. Se il file contiene già i sottotitoli che ti servono, il titolo non viene inviato. Se serve la traduzione IA, il testo dei sottotitoli viene inviato solo al motore IA che hai scelto. Se comunque non è possibile identificare il video e hai configurato un motore IA, il titolo viene inviato a quel motore per trovare il titolo originale. I nomi dei file video, i nomi dei file della fotocamera e i video di durata inferiore a 20 minuti non vengono mai inviati per questo scopo.

2. **Il video ha già i miei sottotitoli principale e secondario: cerca online o usa l'IA?**
   **No (in modalità Auto predefinita).** SubOverlay scarica le tracce testuali esistenti dal server, allinea la traccia secondaria entro 400 millisecondi e le mostra nelle posizioni scelte — **nessuna ricerca online, nessuna chiamata IA, zero token spesi**. (Se scegli cinese tradizionale ed è disponibile solo il semplificato, converte localmente gratis.)
   *Opzioni di priorità sorgente:* **Prima ricerca online** cerca prima online anche se esistono tracce integrate; **Prima traduzione IA** dà priorità alla traduzione IA quando ci sono tracce di testo integrate e cerca comunque online se non ce ne sono.

3. **In modalità Auto, cosa succede se mancano i sottotitoli?**
   - **Sottotitolo principale mancante:** cerca prima nelle fonti online — senza chiave: **OpenSubtitles**, **Subvault** (solo serie TV), **Podnapisi** e **Xunlei**; con chiave gratuita facoltativa: **SubDL** e **SubSource**. Se il sottotitolo secondario e un motore IA sono attivi, il risultato online deve superare l'allineamento **FFsubsync** (affidabilità ≥ 0,65); altrimenti passa alla **traduzione IA** da una traccia di testo integrata.
   - **Principale presente, secondario mancante:** usa la traccia principale integrata e traduce il secondario con l'**IA**.
   - **Nessuna traccia di testo integrata** (es. solo sottotitoli immagine PGS): cerca direttamente online. Se il sottotitolo online trovato non è nella lingua scelta e un motore IA è configurato, SubOverlay lo traduce con l'**IA** (consumando token).
   - **Cache locale configurabile e traduzione prioritaria al salto:** i sottotitoli scaricati e tradotti restano salvati in locale (predefinito **7 giorni, 100 MB**; configurabile da **1 a 90 giorni o non eliminare mai**, **50 MB – 2 GB**, con **pulizia con un tocco**) per non spendere token due volte; avanzando nel video, traduce subito le battute intorno alla posizione attuale.
   - **Vuoi un altro sottotitolo?** Durante la riproduzione apri **Fonte sottotitoli › Video corrente: scegli / cerca** per sceglierlo tu o cercarlo online.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 motori di traduzione IA

Usa la tua chiave API — oppure collega un server locale **Ollama / compatibile OpenAI** nella tua rete LAN senza alcuna chiave API:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Sulla TV scansiona un codice QR con lo smartphone sullo stesso Wi-Fi per incollare chiavi o accedere facilmente; su smartphone e tablet incolla direttamente nell'app.

Se la tua IA non risponde più, SubOverlay può passare a un'altra IA che hai configurato. È disattivato per impostazione predefinita: attiva **Passa a un'altra IA se non disponibile** in **API IA**. Il testo dei sottotitoli viene inviato anche a quell'IA, che potrebbe addebitarti dei costi.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacy e sicurezza prima di tutto

- **Archiviazione locale cifrata:** tutte le chiavi API e i token server sono cifrati localmente con **AndroidKeyStore AES-256-GCM** e mai inviati a terzi.
- **Dati inviati durante la ricerca online:** quando cerchi sottotitoli online, il titolo del video (o l'ID IMDb) viene inviato ai siti di sottotitoli elencati sopra; la modalità **Altri lettori (senza accesso)** invia il titolo anche a **Cinemeta** (il database film/serie di Stremio) e prosegue sui siti di sottotitoli solo se trova una corrispondenza. **Wikidata** può ricevere l'ID IMDb per confermare un titolo, e un titolo che non è comunque possibile identificare può essere inviato al motore IA che hai configurato. **Account, password e API KEY non vengono mai inviati a questi siti.**
- **Pagine QR solo in rete locale:** la pagina mobile è attiva solo sulla tua LAN domestica su un percorso casuale monouso e si chiude subito dopo l'uso.
- **Ultraleggera (947 KB) e zero librerie esterne:** APK in puro Java (947 KB), supporta **Android 9+ (Android TV / Google TV / Smartphone / Tablet)** e **Fire OS 7+**, open source, senza pubblicità né tracker.

### 🌏 20 lingue per l'app, 46 per i sottotitoli

Sia l'interfaccia dell'app sia le pagine QR su telefono sono tradotte in 20 lingue:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 e 한국어.

Puoi scegliere tra 46 lingue per i sottotitoli. Oltre alle 20 elencate sopra, sono disponibili:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Configurazione iniziale (senza PC)

SubOverlay richiede 3 autorizzazioni per mostrare sottotitoli sincronizzati (**Mostra sopra altre app**, **Accesso alle notifiche**, **Accesso ai dati di utilizzo**), più quella opzionale **Installa app sconosciute** per gli aggiornamenti GitHub in-app.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Smartphone e tablet Android (senza ADB)

Su smartphone e tablet Android puoi concedere tutte le autorizzazioni direttamente nelle Impostazioni di sistema, senza Opzioni sviluppatore né ADB:
1. Apri **SubOverlay › Permessi e configurazione ADB** e tocca ogni voce per attivare **SubOverlay** (**Mostra sopra altre app**, **Accesso alle notifiche**, **Accesso ai dati di utilizzo** e opzionalmente **Installa app sconosciute**).
2. *(Android 13+ con APK installato manualmente)* Se un interruttore è disabilitato con *«Impostazione limitata»*, vai su **Impostazioni Android › App › SubOverlay › ⋮ (in alto a destra) › Consenti impostazioni limitate**, poi torna ad attivarlo.
3. *Consigli:* nella stessa pagina consenti **Esegui in background (Ignora ottimizzazione batteria)** per evitare che il sistema chiuda SubOverlay durante i film lunghi e regola altezza/dimensione per la visione orizzontale.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (senza PC)

#### Passo 1: Attiva le Opzioni sviluppatore

Premi **Home** sul telecomando e apri le Impostazioni TV:
- **Fire TV:** Impostazioni › La mia Fire TV *(o Dispositivo e software)* › Informazioni — clicca **7 volte** sul nome del dispositivo.
- **Google TV / Android TV:** Impostazioni › Sistema › Informazioni — premi OK **7 volte** su **Build del sistema operativo Android TV**.

#### Passo 2: Scegli un metodo in Permessi e configurazione ADB

- **Connessione diretta (Fire TV / Android TV)**
  1. Nelle Opzioni sviluppatore attiva **Debug ADB** o **Debug di rete**.
  2. In SubOverlay › **Permessi e configurazione ADB**, seleziona **Connessione diretta (Fire TV / Android TV)**.
  3. Alla **Richiesta di connessione (VPN)** premi **OK** (usata una sola volta in locale su questa TV e chiusa subito).
  4. Su «**Consentire debug USB?**» spunta **Consenti sempre** e premi **OK**.

- **Connessione con codice (Google TV / Android 11+)**
  1. Nelle Opzioni sviluppatore attiva **Debug wireless**.
  2. In SubOverlay › **Permessi e configurazione ADB**, seleziona **Connessione con codice (Google TV / Android 11+)** e scansiona il QR con il telefono *(tocca **Guida** sulla pagina mobile per i passaggi)*.
  3. Apri **Debug wireless › Accoppia dispositivo con codice di accoppiamento** sulla TV e inserisci il codice a 6 cifre sul telefono. Nessun VPN necessario.

*Non sai quale scegliere?* Apri **Debug wireless**: se vedi «**Accoppia dispositivo con codice di accoppiamento**», scegli **Connessione con codice**; altrimenti **Connessione diretta**.

## Come installare

1. **Installa l'APK:** scarica `SubOverlay.apk` dalla pagina **Releases** di questo repository (su TV con **Downloader** o `adb install`; su smartphone/tablet tocca direttamente l'APK).
   - **Su TV:** apri **Downloader** e inserisci il codice **8502416**.
2. **Apri SubOverlay**, scegli la lingua, concedi le autorizzazioni (direttamente nelle Impostazioni su telefono/tablet, o tramite **Connessione diretta** / **Connessione con codice** su TV), accedi alla piattaforma o attiva **Altri lettori (senza accesso)** e configura eventualmente un motore IA.
3. **Riproduci un video** in qualsiasi player supportato: i sottotitoli fluttuanti appariranno automaticamente.

Gli aggiornamenti futuri possono essere verificati e installati da **Info › Aggiornamenti**.

<details>
<summary><b>La configurazione automatica non ha funzionato? Concedi i permessi da PC</b></summary>

<br>

Sostituisci `192.168.1.50` con l'indirizzo IP della tua TV:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Autorizzazione | Scopo |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Mostra i sottotitoli fluttuanti sopra il media player |
| Accesso alle notifiche (`CaptionService`) | Legge l'orologio della sessione multimediale attiva per una sincronizzazione a latenza zero (non legge mai le notifiche) |
| `GET_USAGE_STATS` | Rileva quando il player è in primo piano per nascondere i sottotitoli altrove |
| `REQUEST_INSTALL_PACKAGES` | Opzionale — consente di installare nuove release GitHub da **Info › Aggiornamenti** |
| `cmd deviceidle whitelist` | Opzionale — mantiene SubOverlay attivo in background (senza ottimizzazione della batteria) |

</details>

<details>
<summary><b>Compila da solo</b></summary>

<br>

Richiede **JDK 17+** e **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Clona kennethlo321/suboverlay, poi:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Supporta SubOverlay

SubOverlay è gratuito, open source, senza pubblicità e senza tracciamento. Se migliora le tue serate cinema, un caffè aiuta a portarlo avanti!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Altre app dello stesso autore

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Schermata Home in stile vetro satinato Apple TV per Android TV e Fire TV, senza pubblicità e senza PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Client Bilibili per Android TV nello stesso elegante stile vetro.</td>
</tr>
</table>

## Crediti e licenze

- **[Stickman](https://github.com/MohamedNofal/stickman)** di [MohamedNofal](https://github.com/MohamedNofal), MIT ([licenza](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): client ADB su dispositivo, stack TCP in spazio utente e tecnica VPN loopback per la configurazione senza PC.
- **Loghi**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Non affiliato con Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon o Google. Tutti i marchi appartengono ai rispettivi proprietari.</sub>
</div>
