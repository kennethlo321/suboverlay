<div align="center">

<img src="../banner.webp" alt="Banner de SubOverlay" width="360">

# SubOverlay

### Subtítulos dobles flotantes sin retraso para Android TV y Fire TV.

Subtítulos bilingües, búsqueda online con sincronización FFsubsync y 14 motores de IA — para Emby, Jellyfin, Kodi, Plex y Stremio.
Gratis, código abierto, sin anuncios, sin ordenador.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · **Español** · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Sin root` · `Sin ordenador` · `20 idiomas`

</div>

## Por qué SubOverlay

### 🎬 Subtítulos dobles flotantes sin retraso

Sigue en tiempo real el reloj de reproducción de **Emby, Jellyfin, Kodi, Plex y Stremio**.

- **Subtítulo principal y secundario** en 20 idiomas — juntos o separados (arriba y abajo).
- **6 alturas de pantalla**, **4 tamaños de letra** y ajuste instantáneo de **desfase temporal** con el mando.
- **Cero desperdicio de recursos:** al desactivar **Subtítulos flotantes**, se detienen todos los servicios en segundo plano.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Cómo funcionan los subtítulos (Inicio de sesión, Búsqueda online y Tokens de IA)

1. **¿Es necesario iniciar sesión en una plataforma?**
   **Sí.** La sesión multimedia de Android solo expone el título y la duración — no las pistas de subtítulos, el ID de IMDb ni los episodios. Iniciar sesión en **Emby, Jellyfin, Kodi, Plex o Stremio** permite leer las pistas y metadatos exactos. Los reproductores sin sesión iniciada se ignoran.

2. **El vídeo ya tiene mis subtítulos principal y secundario — ¿busca online o usa IA?**
   **No (en el modo Automático predeterminado).** Descarga las pistas de texto directamente de tu servidor, alinea el secundario en 400 ms y los muestra en tus posiciones — **sin búsqueda online, sin IA, 0 tokens**.
   *Excepción:* si cambias manualmente **Prioridad de fuente** a **Búsqueda online primero**.

3. **En modo Automático, ¿qué ocurre cuando faltan subtítulos?**
   - **Falta el subtítulo principal:** busca primero en **OpenSubtitles** y **Xunlei**. Con subtítulo secundario + clave de IA activos, los resultados online deben superar **FFsubsync** (confianza ≥ 0,65); si fallan o no hay coincidencias, traduce con **IA** una pista de texto integrada.
   - **Hay principal, falta secundario:** usa el principal integrado y traduce el secundario con **IA**.
   - **Sin pistas de texto integradas** (p. ej. solo PGS de imagen): busca online directamente sin invocar IA.
   - **Caché local de 7 días:** los subtítulos descargados y traducidos se guardan 7 días en el TV.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 Motores de Traducción IA

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacidad y Seguridad

- **Cifrado en el dispositivo:** todas las claves API y tokens se cifran localmente con **AndroidKeyStore AES-256-GCM**.
- **Páginas QR solo en red local:** escuchan temporalmente en una ruta aleatoria de tu Wi-Fi.
- **Ultraligera (~487 KB) y sin dependencias externas:** APK en Java puro de ~487 KB para Android 9+ (Android TV / Google TV) y Fire OS 7+, código abierto, sin anuncios ni rastreadores.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Configuración inicial (sin ordenador)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Paso 1: Activa las Opciones de desarrollador
- **Fire TV:** Configuración › Mi Fire TV › Acerca de — pulsa **7 veces** en el nombre del dispositivo.
- **Google TV / Android TV:** Ajustes › Sistema › Información — pulsa **7 veces** OK en **Compilación del SO Android TV**.

### Paso 2: Elige un método en Permisos y ADB
- **Conexión directa (Fire TV / Android TV):** activa **Depuración ADB** / **Depuración de red**, elige **Conexión directa (Fire TV / Android TV)**, acepta la solicitud VPN local única y marca **Permitir siempre** en depuración USB.
- **Conexión por código (Google TV / Android 11+):** activa **Depuración inalámbrica**, elige **Conexión por código (Google TV / Android 11+)**, escanea el QR con el móvil *(pulsa **Ayuda** en el móvil)* e introduce el código de 6 dígitos. Sin VPN.

## Instalación

1. Descarga `SubOverlay.apk` en la página **Releases** de este repositorio e instálalo en tu TV.
2. Abre **SubOverlay**, elige idioma, concede permisos e inicia sesión en tu plataforma.

<details>
<summary><b>Conceder permisos desde el ordenador (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Apoyar el proyecto

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Más apps del mismo autor

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>El estilo Apple TV en tu Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> es un cliente de bilibili para Android TV del mismo autor, con el mismo estilo de cristal, reproducción más estable y comprobación diaria de actualizaciones.</td>
</tr>
</table>

## Créditos y licencias

- **[Stickman](https://github.com/MohamedNofal/stickman)** de [MohamedNofal](https://github.com/MohamedNofal), MIT ([licencia](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
