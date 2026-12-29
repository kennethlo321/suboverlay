<div align="center">

<img src="../banner.webp" alt="Bannière SubOverlay" width="360">

# SubOverlay

### Doubles sous-titres flottants sans latence pour Android TV & Fire TV.

Sous-titres bilingues, recherche en ligne avec alignement FFsubsync et 14 moteurs d'IA — sur Emby, Jellyfin, Kodi, Plex et Stremio.
Gratuit, open-source, sans publicité, sans ordinateur.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · **Français** · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Sans root` · `Sans ordinateur` · `20 langues`

</div>

## Pourquoi SubOverlay

### 🎬 Doubles sous-titres flottants sans latence

Suit l'horloge de lecture en temps réel sur **Emby, Jellyfin, Kodi, Plex et Stremio**.

- **Sous-titres principal et secondaire** en 20 langues — regroupés ou séparés (haut et bas).
- **6 hauteurs d'écran**, **4 tailles de police** et **décalage temporel** instantané à la télécommande.
- **Zéro gaspillage de ressources :** désactivez **Sous-titres flottants** pour arrêter complètement l'arrière-plan.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Fonctionnement des sous-titres (Connexion, Recherche en ligne & Jetons IA)

1. **Dois-je me connecter à une plateforme média ?**
   **Oui.** Android n'expose que le titre et la durée de la vidéo — ni les pistes intégrées, ni l'ID IMDb ni les épisodes. La connexion à **Emby, Jellyfin, Kodi, Plex ou Stremio** permet de lire les pistes et métadonnées exactes. Les lecteurs non connectés sont ignorés.

2. **La vidéo possède déjà mes sous-titres principal et secondaire — y a-t-il une recherche en ligne ou un appel IA ?**
   **Non (en mode Auto par défaut).** Les pistes texte existantes sont téléchargées directement depuis votre serveur, recalées sous 400 ms et affichées — **aucune recherche en ligne, aucune IA, 0 jeton**.
   *Exception :* si vous passez manuellement la **Priorité de source** sur **Recherche en ligne d'abord**.

3. **En mode Auto, que se passe-t-il s'il manque des sous-titres ?**
   - **Sous-titre principal manquant :** cherche d'abord sur **OpenSubtitles** et **Xunlei**. Si le sous-titre secondaire + clé IA sont actifs, le résultat doit réussir l'alignement **FFsubsync** (confiance ≥ 0,65) ; sinon, bascule sur la **traduction IA** depuis une piste texte intégrée.
   - **Principal présent, secondaire manquant :** utilise le principal intégré et traduit le secondaire par **IA**.
   - **Aucune piste texte intégrée** (ex. PGS image uniquement) : recherche en ligne directe sans IA.
   - **Cache local de 7 jours :** évite de dépenser deux fois vos jetons lors d'une reprise.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 moteurs de traduction IA

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Confidentialité & Sécurité

- **Chiffrement local :** toutes les clés API et jetons sont chiffrés sur le TV via **AndroidKeyStore AES-256-GCM**.
- **Pages QR strictement LAN :** actives temporairement sur un chemin aléatoire de votre Wi-Fi domestique.
- **Ultra-légère (~487 Ko) et zéro dépendance tierce :** APK pur Java d'environ 487 Ko pour Android 9+ (Android TV / Google TV) et Fire OS 7+, open-source, sans pub ni traceurs.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Premier lancement (sans ordinateur)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Étape 1 : Activer les Options pour les développeurs
- **Fire TV :** Paramètres › Ma Fire TV › À propos — cliquez **7 fois** sur le nom de l'appareil.
- **Google TV / Android TV :** Paramètres › Système › À propos — appuyez **7 fois** sur OK sur **Build du système d'exploitation Android TV**.

### Étape 2 : Choisir une méthode dans Autorisations et ADB
- **Connexion directe (Fire TV / Android TV) :** activez **Débogage ADB** / **Débogage réseau**, choisissez **Connexion directe (Fire TV / Android TV)**, validez la demande VPN locale unique puis cochez **Toujours autoriser** sur le débogage USB.
- **Connexion par code (Google TV / Android 11+) :** activez **Débogage sans fil**, choisissez **Connexion par code (Google TV / Android 11+)**, scannez le QR *(bouton **Aide** disponible sur le téléphone)* et saisissez le code à 6 chiffres. Sans VPN.

## Installation

1. Téléchargez `SubOverlay.apk` depuis la page **Releases** de ce dépôt et installez-le sur votre TV.
2. Ouvrez **SubOverlay**, choisissez la langue, accordez les autorisations et connectez votre plateforme média.

<details>
<summary><b>Accorder les autorisations depuis un ordinateur (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Soutenir

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Autres applications du même auteur

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>L'esprit Apple TV, sur votre Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> est un client bilibili pour Android TV du même auteur, avec la même interface en verre, une lecture plus stable et une vérification quotidienne des mises à jour.</td>
</tr>
</table>

## Crédits et licences

- **[Stickman](https://github.com/MohamedNofal/stickman)** par [MohamedNofal](https://github.com/MohamedNofal), MIT ([licence](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
