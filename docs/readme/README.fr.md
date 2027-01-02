https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="Bannière SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Sous-titres flottants doubles sans latence pour Android TV, Fire TV, smartphones et tablettes Android.

Sous-titres bilingues, recherche en ligne avec synchronisation FFsubsync et 20 moteurs de traduction IA — compatibles avec 41 lecteurs pris en charge (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 clients tiers et 16 lecteurs locaux sans connexion).
Gratuit, open source, sans publicité, sans ordinateur.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · **Français** · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 Ko` · `Android 9+ (TV / Google TV / Smartphone / Tablette)` · `Fire OS 7+` · `Sans Root` · `Sans PC` · `46 langues de sous-titres`

</div>

## Comment ça marche

Dans le mode par défaut **Auto**, SubOverlay cherche les sous-titres dans cet ordre :

1. **Les sous-titres déjà présents dans la vidéo.** S'ils sont dans la langue voulue, SubOverlay les affiche directement, sans recherche en ligne ni IA.
2. **La recherche en ligne.** Si votre langue manque, SubOverlay cherche sur les sites de sous-titres.
3. **La traduction par IA.** Si rien ne convient en ligne, l'IA que vous avez configurée traduit les sous-titres fournis avec la vidéo.

- **Synchronisés avec la vidéo :** les sous-titres s'affichent dans un calque séparé au-dessus du lecteur et suivent sa position de lecture. Ils restent donc calés en cas de pause ou de saut. Votre vidéo n'est jamais modifiée.
- **Calage :** les sous-titres en ligne sont comparés à ceux de la vidéo, puis décalés pour correspondre.
- **Traduction par IA :** elle commence par la ligne affichée à l'écran, puis continue plus loin. Les lignes traduites sont enregistrées sur l'appareil : revoir la vidéo ne sollicite plus l'IA.
- **Deuxième langue :** si elle n'est pas dans la vidéo, l'IA la traduit directement.

## Pourquoi SubOverlay

### 🎬 Sous-titres flottants doubles sans latence (41 lecteurs pris en charge)

Suit l'horloge de lecture en temps réel sur **Android TV, Fire TV, smartphones et tablettes Android** :

- **6 plateformes serveur officielles :** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 clients tiers :** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Votre application n’est pas dans la liste ? Connectez-vous à la plateforme, puis ajoutez-la dans **Autres applications**.
- **16 autres lecteurs (sans connexion) + sélecteur libre :** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — plus **+ Choisir une autre app installée** pour tout lecteur présent sur l'appareil.
- **Sous-titres principal et secondaire** en 46 langues, regroupés ou séparés (haut et bas), avec **6 hauteurs**, **tailles de 50 % à 200 %**, **12 couleurs** et réglage instantané du **décalage temporel**.
- **Sous-titres de vos propres fichiers :** lit les sous-titres texte contenus dans les fichiers **MKV, WebM, MP4, M4V, MOV**, ainsi que les fichiers **SRT, ASS, SSA, VTT** placés à côté de la vidéo, sur l'appareil ou une clé USB. Fonctionne avec les lecteurs sans connexion ; désactivé par défaut : activez-le dans **Plateformes › Autres lecteurs** et autorisez l'accès aux fichiers.
- **Sous-titres en mode Image dans l'image (PiP) sur smartphones et tablettes :** les sous-titres flottants restent affichés lorsque votre lecteur passe en fenêtre PiP.
- **Zéro ressource gaspillée :** désactivez **Sous-titres flottants** et tous les services en arrière-plan s'arrêtent complètement.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Fonctionnement des sous-titres (Connexion vs sans connexion, recherche en ligne et jetons IA)

Tout est pensé pour rester transparent et économiser vos jetons IA :

1. **Dois-je me connecter à un serveur multimédia ?**
   **Pas forcément.** SubOverlay propose deux modes :
   - **Mode API serveur multimédia** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** et leurs 19 clients tiers) : la connexion permet de lire les pistes texte intégrées, l'ID IMDb et la saison/épisode exacts, activant les pistes intégrées sans jeton et la traduction IA. Kodi sur le même appareil ne nécessite ni adresse ni mot de passe : ouvrez Kodi, puis appuyez sur **Connecter** dans SubOverlay.
   - **Mode Autres lecteurs (sans connexion)** (VLC, mpv, Next Player, Nuvio, etc., ou toute appli choisie) : aucune connexion requise — SubOverlay envoie le titre en cours de lecture à **Cinemeta** pour vérifier s'il s'agit d'un film ou d'une série connue (les titres dans n'importe quelle langue fonctionnent ; **Wikidata** les vérifie uniquement via l'ID IMDb, sans jamais recevoir le titre), et **uniquement en cas de correspondance** recherche sur les bases de sous-titres en ligne (**OpenSubtitles, Subvault, Podnapisi, Xunlei**, ainsi que **SubDL / SubSource** si configurés). Les titres des vidéos locales ou personnelles sans correspondance ne sont pas envoyés à d'autres sites de sous-titres. Si le fichier contient déjà les sous-titres voulus, le titre n'est pas envoyé du tout. Si une traduction IA est nécessaire, le texte des sous-titres est envoyé uniquement au moteur d'IA que vous avez choisi. Si une vidéo n'est toujours pas reconnue et que vous avez configuré un moteur d'IA, son titre est envoyé à ce moteur afin de trouver le titre original. Les noms de fichiers vidéo, les noms de fichiers issus d'un appareil photo et les vidéos de moins de 20 minutes ne sont jamais envoyés à cette fin.

2. **La vidéo contient déjà mes sous-titres principal et secondaire : y a-t-il une recherche en ligne ou un appel IA ?**
   **Non (en mode Auto par défaut).** SubOverlay récupère les pistes texte existantes directement depuis votre serveur, aligne la piste secondaire à 400 millisecondes près et les affiche — **aucune recherche en ligne, aucun appel IA, zéro jeton consommé**. (Si vous choisissez le chinois traditionnel et que seul le simplifié existe, il est converti localement gratuitement.)
   *Options de priorité des sources :* **Recherche en ligne d'abord** cherche en ligne même si des pistes intégrées existent ; **Traduction IA d'abord** privilégie la traduction par IA lorsqu'une piste texte intégrée est disponible, et bascule sur la recherche en ligne s'il n'y en a aucune.

3. **En mode Auto, que se passe-t-il si un sous-titre manque ?**
   - **Sous-titre principal manquant :** cherche d'abord sur les sources en ligne — sans clé : **OpenSubtitles**, **Subvault** (séries uniquement), **Podnapisi** et **Xunlei** ; clé gratuite optionnelle : **SubDL** et **SubSource**. Si le sous-titre secondaire et un moteur IA sont actifs, le résultat en ligne doit réussir l'alignement **FFsubsync** (confiance ≥ 0,65) ; sinon, il bascule sur la **traduction IA** d'une piste texte intégrée.
   - **Principal présent, secondaire manquant :** utilise la piste principale intégrée et traduit le secondaire par **IA**.
   - **Aucune piste texte intégrée** (ex. sous-titres image PGS uniquement) : recherche en ligne directe. Si le sous-titre trouvé n'est pas dans votre langue et qu'un moteur IA est configuré, SubOverlay le traduit par **IA** (ce qui consomme des jetons).
   - **Cache local configurable et traduction prioritaire à l'avance rapide :** les sous-titres téléchargés et traduits sont mis en cache localement (par défaut **7 jours, 100 Mo** ; réglable de **1 à 90 jours ou ne jamais supprimer**, de **50 Mo à 2 Go**, avec **effacement en un geste**) pour ne jamais dépenser de jetons deux fois ; lors d'un saut dans la vidéo, la traduction priorise immédiatement les répliques autour de la position actuelle.
   - **Envie d'un autre sous-titre ?** Pendant la lecture, ouvrez **Source des sous-titres › Vidéo en cours : choisir / rechercher** pour en choisir un vous-même ou chercher en ligne.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 moteurs de traduction IA

Utilisez votre propre clé API — ou connectez un serveur local **Ollama / compatible OpenAI** sur votre réseau local sans clé API :

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Sur TV, scannez un QR code avec votre téléphone sur le même Wi-Fi pour coller vos clés sans effort ; sur smartphone et tablette, collez directement dans l'application.

Si votre IA ne répond plus, SubOverlay peut passer à une autre IA que vous avez configurée. Cette option est désactivée par défaut : activez **Passer à une autre IA en cas d'indisponibilité** dans **API IA**. Le texte des sous-titres est alors aussi envoyé à cette IA, ce qui peut être facturé.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Confidentialité et sécurité avant tout

- **Stockage local chiffré :** toutes les clés API et jetons serveur sont chiffrés localement avec **AndroidKeyStore AES-256-GCM** et jamais transmis à un tiers.
- **Transparence sur la recherche en ligne :** lors d'une recherche de sous-titres en ligne, le titre de la vidéo (ou l'ID IMDb) est envoyé aux sites de sous-titres ci-dessus ; le mode **Autres lecteurs (sans connexion)** envoie également le titre à **Cinemeta** (base de films et séries de Stremio) et n'interroge les sites de sous-titres qu'en cas de correspondance. **Wikidata** peut recevoir l'ID IMDb pour confirmer un titre, et un titre qui reste non reconnu peut être envoyé au moteur d'IA que vous avez configuré. **Vos comptes, mots de passe et API KEY ne sont jamais envoyés à ces sites.**
- **Pages QR strictement locales :** la page mobile n'écoute que sur votre réseau domestique à une adresse aléatoire à usage unique et se ferme aussitôt.
- **Ultralégère (947 Ko) et zéro dépendance tierce :** APK Java pur (947 Ko), compatible **Android 9+ (Android TV / Google TV / Smartphone / Tablette)** et **Fire OS 7+**, open source, sans pub ni traceur.

### 🌏 20 langues pour l'application, 46 pour les sous-titres

L'interface de l'application et les pages QR mobiles sont intégralement traduites en 20 langues :
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 et 한국어.

Vous pouvez choisir parmi 46 langues de sous-titres. En plus des 20 ci-dessus, les langues suivantes sont également disponibles :
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Configuration initiale (sans ordinateur)

SubOverlay requiert 3 autorisations pour afficher des sous-titres synchronisés (**Superposition sur d'autres applis**, **Accès aux notifications**, **Accès aux données d'utilisation**), ainsi que l'autorisation facultative **Installer des applis inconnues** pour les mises à jour GitHub intégrées.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Smartphone et tablette Android (sans ADB)

Sur smartphone et tablette Android, accordez directement les autorisations dans les Paramètres système — sans options développeur ni ADB :
1. Ouvrez **SubOverlay › Autorisations et configuration ADB** et touchez chaque autorisation pour activer **SubOverlay** (**Superposition sur d'autres applis**, **Accès aux notifications**, **Accès aux données d'utilisation**, et optionnellement **Installer des applis inconnues**).
2. *(Android 13+ APK installé manuellement)* Si un bouton est grisé avec *« Paramètre restreint »*, ouvrez **Paramètres Android › Applications › SubOverlay › ⋮ (en haut à droite) › Autoriser les paramètres restreints**, puis revenez l'activer.
3. *Conseils :* sur la même page, autorisez **Exécuter en arrière-plan (Ignorer l'optimisation de la batterie)** pour que le système ne ferme pas SubOverlay pendant les longs films, et ajustez hauteur/taille en mode paysage.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (sans ordinateur)

#### Étape 1 : Activer les Options pour les développeurs

Appuyez sur **Accueil** sur votre télécommande et ouvrez les Paramètres du TV :
- **Fire TV :** Paramètres › Mon Fire TV *(ou Appareil et logiciel)* › À propos — cliquez **7 fois** sur le nom de l'appareil.
- **Google TV / Android TV :** Paramètres › Système › À propos — appuyez **7 fois** sur OK sur **Build du système Android TV**.

#### Étape 2 : Choisir une méthode dans Autorisations et configuration ADB

- **Connexion directe (Fire TV / Android TV)**
  1. Activez **Débogage ADB** ou **Débogage réseau** dans les Options pour les développeurs.
  2. Dans SubOverlay › **Autorisations et configuration ADB**, sélectionnez **Connexion directe (Fire TV / Android TV)**.
  3. À l'invite **Demande de connexion (VPN)**, appuyez sur **OK** (utilisé une seule fois localement sur ce TV, puis fermé automatiquement).
  4. À « **Autoriser le débogage USB ?** », cochez **Toujours autoriser** et appuyez sur **OK**.

- **Connexion par code (Google TV / Android 11+)**
  1. Activez **Débogage sans fil** dans les Options pour les développeurs.
  2. Dans SubOverlay › **Autorisations et configuration ADB**, sélectionnez **Connexion par code (Google TV / Android 11+)** et scannez le QR code avec votre téléphone *(touchez **Aide** sur la page mobile pour le guide étape par étape)*.
  3. Ouvrez **Débogage sans fil › Associer l'appareil avec un code d'association** sur le TV et saisissez le code à 6 chiffres sur le téléphone. Aucun VPN requis.

*Vous hésitez ?* Ouvrez **Débogage sans fil** : si vous voyez « **Associer l'appareil avec un code d'association** », choisissez **Connexion par code** ; sinon **Connexion directe**.

## Installation

1. **Installez l'APK :** téléchargez `SubOverlay.apk` depuis la page **Releases** de ce dépôt (sur TV via **Downloader** ou `adb install` ; sur smartphone/tablette, touchez directement l'APK).
   - **Sur TV :** ouvrez **Downloader** et saisissez le code **8502416**.
2. **Ouvrez SubOverlay**, choisissez votre langue, accordez les autorisations (dans les Paramètres sur mobile/tablette, ou par **Connexion directe** / **Connexion par code** sur TV), connectez-vous à votre plateforme ou activez **Autres lecteurs (sans connexion)** et configurez si besoin un moteur IA.
3. **Lancez une vidéo** dans un lecteur compatible : les sous-titres flottants s'affichent automatiquement.

Les mises à jour futures s'installent directement depuis **À propos › Mises à jour**.

<details>
<summary><b>Échec de l'installation automatique ? Accordez les autorisations depuis un PC</b></summary>

<br>

Remplacez `192.168.1.50` par l'adresse IP de votre TV :

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Autorisation | Rôle |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Affiche les sous-titres flottants par-dessus votre lecteur |
| Accès aux notifications (`CaptionService`) | Lit l'horloge de la session média active pour une synchro sans latence (ne lit jamais vos notifications) |
| `GET_USAGE_STATS` | Détecte si le lecteur est au premier plan afin de masquer automatiquement les sous-titres ailleurs |
| `REQUEST_INSTALL_PACKAGES` | Optionnel — permet d'installer les nouvelles versions GitHub depuis **À propos › Mises à jour** |
| `cmd deviceidle whitelist` | Optionnel — garde SubOverlay actif en arrière-plan (sans optimisation de la batterie) |

</details>

<details>
<summary><b>Compiler soi-même</b></summary>

<br>

Nécessite **JDK 17+** et le **SDK Android** (compileSdk 35, minSdk 28) :

```powershell
# Clonez kennethlo321/suboverlay, puis :
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Soutenir SubOverlay

SubOverlay est gratuit, open source, sans pub et sans suivi. S'il améliore vos soirées cinéma, un café aide à poursuivre le développement !

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Autres applications du même auteur

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Écran d'accueil en verre dépoli style Apple TV pour Android TV et Fire TV, sans pub et sans PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Client Bilibili pour Android TV dans le même style verre épuré.</td>
</tr>
</table>

## Crédits et licences

- **[Stickman](https://github.com/MohamedNofal/stickman)** par [MohamedNofal](https://github.com/MohamedNofal), MIT ([licence](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)) : client ADB embarqué, pile TCP en espace utilisateur et technique VPN loopback permettant la configuration sans PC.
- **Logos** : [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Non affilié à Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon ou Google. Toutes les marques appartiennent à leurs propriétaires respectifs.</sub>
</div>
