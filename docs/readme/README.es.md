https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="Banner de SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Subtítulos flotantes duales sin retraso para Android TV, Fire TV, teléfonos y tablets Android.

Subtítulos bilingües, búsqueda en línea con alineación FFsubsync y 20 motores de traducción IA — compatible con 41 reproductores (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 clientes de terceros y 16 reproductores locales sin inicio de sesión).
Gratis, código abierto, sin anuncios y sin necesidad de PC.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · **Español** · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Teléfono / Tablet)` · `Fire OS 7+` · `Sin Root` · `Sin PC` · `46 idiomas de subtítulos`

</div>

## Cómo funciona

En el modo predeterminado **Automático**, SubOverlay busca los subtítulos en este orden:

1. **Subtítulos que ya vienen en el vídeo.** Si están en el idioma que quieres, SubOverlay los muestra directamente, sin buscar en línea ni usar IA.
2. **Búsqueda en línea.** Si falta tu idioma, SubOverlay busca en las webs de subtítulos.
3. **Traducción con IA.** Si no encuentra nada adecuado en línea, la IA que hayas configurado traduce los subtítulos que trae el vídeo.

- **Sincronizados con el vídeo:** los subtítulos se muestran en una capa aparte sobre el reproductor y siguen su posición de reproducción, así que no se desajustan al pausar o saltar. Tu vídeo nunca se modifica.
- **Tiempos:** los subtítulos en línea se comparan con los del vídeo y se ajustan para que coincidan.
- **Traducción con IA:** empieza por la línea que está en pantalla y sigue hacia delante. Las líneas ya traducidas se guardan en el dispositivo, así que al volver a ver el vídeo no se usa la IA otra vez.
- **Segundo idioma:** si no está en el vídeo, la IA lo traduce directamente.

## Por qué elegir SubOverlay

### 🎬 Subtítulos flotantes duales sin retraso (41 reproductores compatibles)

Sigue el reloj de reproducción en tiempo real en **Android TV, Fire TV, teléfonos y tablets Android**:

- **6 plataformas oficiales de servidor:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 clientes de terceros:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. ¿Tu app no está en la lista? Inicia sesión en la plataforma y añádela en **Otras apps**.
- **16 otros reproductores (sin inicio de sesión) + selector libre:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — además de **+ Elegir otra app instalada** para cualquier reproductor del dispositivo.
- **Subtítulo principal y secundario** en 46 idiomas, juntos o separados (arriba y abajo), con **6 alturas**, **tamaños del 50 % al 200 %**, **12 colores** y ajuste instantáneo de **desfase temporal**.
- **Subtítulos de tus propios archivos:** lee los subtítulos de texto dentro de archivos **MKV, WebM, MP4, M4V, MOV** y los archivos **SRT, ASS, SSA, VTT** que están junto al vídeo, en el dispositivo o en una unidad USB. Funciona con los reproductores sin inicio de sesión y está desactivado de forma predeterminada: actívalo en **Plataformas › Otros reproductores** y permite el acceso a los archivos.
- **Subtítulos en Imagen en imagen (PiP) en teléfonos y tablets:** mantiene los subtítulos flotantes visibles cuando el reproductor se minimiza en modo PiP.
- **Cero desperdicio de recursos:** al desactivar **Subtítulos flotantes**, todos los servicios en segundo plano se detienen por completo.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Cómo funcionan los subtítulos (Con o sin inicio de sesión, búsqueda en línea y tokens IA)

Todo está diseñado para ser transparente y no desperdiciar tokens de IA:

1. **¿Necesito iniciar sesión en un servidor multimedia?**
   **No necesariamente.** SubOverlay ofrece dos modos:
   - **Modo API de servidor multimedia** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** y sus 19 clientes de terceros): iniciar sesión permite leer pistas de texto integradas, ID de IMDb y temporada/episodio exactos, habilitando tanto pistas integradas sin gastar tokens como traducción con IA. Kodi en el mismo dispositivo no necesita dirección ni contraseña: abre Kodi y luego pulsa **Conectar** en SubOverlay.
   - **Modo Otros reproductores (sin inicio de sesión)** (VLC, mpv, Next Player, Nuvio, etc., o cualquier app elegida): sin iniciar sesión — SubOverlay envía el título en reproducción a **Cinemeta** para comprobar si es una película o serie conocida (funcionan títulos en cualquier idioma; **Wikidata** los confirma usando solo el ID de IMDb, nunca recibe el título) y **solo si hay coincidencia** busca en bases de subtítulos en línea (**OpenSubtitles, Subvault, Podnapisi, Xunlei**, además de **SubDL / SubSource** si están configurados). Los títulos de vídeos locales o caseros sin coincidencia no se envían a otros sitios de subtítulos. Si el archivo ya tiene los subtítulos que necesitas, el título no se envía. Si hace falta traducción IA, el texto de los subtítulos se envía solo al motor de IA que elegiste. Si un vídeo sigue sin poder identificarse y has configurado un motor de IA, el título se envía a ese motor para encontrar el título original. Los nombres de archivos de vídeo, los nombres de archivos de cámara y los vídeos de menos de 20 minutos nunca se envían para esto.

2. **El vídeo ya incluye mis subtítulos principal y secundario: ¿busca en línea o usa IA?**
   **No (en el modo Automático predeterminado).** SubOverlay descarga las pistas de texto existentes desde tu servidor, ajusta la pista secundaria dentro de 400 milisegundos y las muestra en tus posiciones — **sin búsqueda en línea, sin llamadas a IA, cero tokens gastados**. (Si eliges chino tradicional y el servidor solo tiene simplificado, lo convierte localmente gratis.)
   *Opciones de prioridad de fuente:* **Búsqueda en línea primero** busca en línea aunque existan pistas integradas; **Traducción IA primero** prioriza la traducción por IA cuando hay pistas de texto integradas y, si no las hay, recurre igualmente a la búsqueda en línea.

3. **En modo Automático, ¿qué ocurre cuando faltan subtítulos?**
   - **Falta el subtítulo principal:** busca primero en fuentes en línea — sin clave: **OpenSubtitles**, **Subvault** (solo series), **Podnapisi** y **Xunlei**; con clave gratuita opcional: **SubDL** y **SubSource**. Si el subtítulo secundario y un motor IA están activos, el resultado en línea debe superar la alineación **FFsubsync** (confianza ≥ 0,65); si no hay coincidencia o falla la alineación, recurre a la **traducción IA** desde una pista de texto integrada.
   - **Hay principal, falta secundario:** usa la pista principal integrada y traduce el secundario con **IA**.
   - **No hay pistas de texto integradas** (p. ej., solo subtítulos PGS en imagen): busca subtítulos en línea directamente. Si el subtítulo encontrado no está en tu idioma elegido y tienes un motor IA configurado, SubOverlay lo traduce con **IA** (consumiendo tokens).
   - **Caché local configurable y traducción prioritaria al adelantar:** los subtítulos descargados y traducidos se guardan localmente (por defecto **7 días, 100 MB**; configurable de **1 a 90 días o nunca borrar**, de **50 MB a 2 GB**, con **borrado en un toque**) para no gastar tokens al volver a verlos; al adelantar el vídeo, prioriza traducir de inmediato alrededor del punto actual.
   - **¿Prefieres otro subtítulo?** Mientras se reproduce un vídeo, abre **Fuente de subtítulos › Vídeo actual: elegir / buscar subtítulo** para elegirlo tú o buscar en línea.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 motores de traducción IA

Usa tu propia clave API — o conéctate a un servidor local **Ollama / compatible con OpenAI** en tu red doméstica sin necesidad de clave API:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

En TV, escanea un código QR con tu teléfono en el mismo Wi-Fi para pegar claves o iniciar sesión sin esfuerzo; en teléfonos y tablets, pega directamente en la app.

Si tu IA deja de responder, SubOverlay puede pasar a otra IA que hayas configurado. Está desactivado de forma predeterminada: activa **Cambiar a otra IA cuando no esté disponible** en **API de IA**. El texto de los subtítulos se enviará también a esa IA, que puede cobrarte.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacidad y seguridad ante todo

- **Almacenamiento local cifrado:** todas las claves API y tokens de servidor se cifran localmente con **AndroidKeyStore AES-256-GCM** y nunca se envían a terceros.
- **Envío de datos en búsquedas en línea:** al buscar subtítulos en línea, el título del vídeo (o su IMDb ID) se envía a los sitios de subtítulos indicados arriba; el modo **Otros reproductores (sin inicio de sesión)** también envía primero el título a **Cinemeta** (base de datos de cine y series de Stremio) y solo busca en sitios de subtítulos si hay coincidencia. **Wikidata** puede recibir el ID de IMDb para confirmar un título, y un título que siga sin identificarse puede enviarse al motor de IA que hayas configurado. **Tus cuentas, contraseñas y API KEY nunca se envían a estos sitios.**
- **Páginas QR solo en red local:** la página auxiliar solo escucha en tu LAN doméstica mediante una ruta aleatoria de un solo uso y se cierra al instante.
- **Ultraligera (947 KB) y sin librerías de terceros:** APK en Java puro (947 KB), compatible con **Android 9+ (Android TV / Google TV / Teléfono / Tablet)** y **Fire OS 7+**, código abierto, sin anuncios ni rastreadores.

### 🌏 20 idiomas en la app, 46 idiomas de subtítulos

Tanto la interfaz de la app como las páginas QR para teléfono están traducidas a 20 idiomas:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 y 한국어.

Puedes elegir entre 46 idiomas de subtítulos. Además de los 20 anteriores, incluye:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Configuración inicial (sin PC)

SubOverlay necesita 3 permisos para mostrar subtítulos sincronizados (**Mostrar sobre otras apps**, **Acceso a notificaciones**, **Acceso a datos de uso**), más el permiso opcional **Instalar apps desconocidas** para actualizar desde GitHub dentro de la app.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Teléfono y tablet Android (sin ADB)

En teléfonos y tablets Android puedes conceder todos los permisos directamente en los Ajustes del sistema, sin opciones de desarrollador ni ADB:
1. Abre **SubOverlay › Permisos y configuración ADB** y toca cada permiso para activar **SubOverlay** en el sistema (**Mostrar sobre otras apps**, **Acceso a notificaciones**, **Acceso a datos de uso** y opcionalmente **Instalar apps desconocidas**).
2. *(Android 13+ con APK instalado manualmente)* Si un interruptor aparece desactivado con *«Ajuste restringido»*, ve a **Ajustes de Android › Aplicaciones › SubOverlay › ⋮ (arriba a la derecha) › Permitir ajustes restringidos** y vuelve a activarlo.
3. *Consejos:* en la misma página, permite **Ejecutar en segundo plano (Ignorar optimización de batería)** para que el sistema no cierre SubOverlay en películas largas, y ajusta altura/tamaño para pantalla horizontal.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (sin PC)

#### Paso 1: Activar Opciones de desarrollador

Pulsa **Inicio** en el mando y abre los Ajustes del TV:
- **Fire TV:** Configuración › Mi Fire TV *(o Dispositivo y software)* › Acerca de — pulsa el nombre del dispositivo **7 veces**.
- **Google TV / Android TV:** Ajustes › Sistema › Información — pulsa OK **7 veces** en **Compilación de SO Android TV**.

#### Paso 2: Elegir método en Permisos y configuración ADB

- **Conexión directa (Fire TV / Android TV)**
  1. En Opciones de desarrollador, activa **Depuración ADB** o **Depuración de red**.
  2. En SubOverlay › **Permisos y configuración ADB**, elige **Conexión directa (Fire TV / Android TV)**.
  3. Al aparecer la **Solicitud de conexión (VPN)**, pulsa **Aceptar** (solo se usa una vez localmente en este TV y se cierra sola).
  4. En «**¿Permitir depuración USB?**», marca **Permitir siempre** y pulsa **Aceptar**.

- **Conexión por código (Google TV / Android 11+)**
  1. En Opciones de desarrollador, activa **Depuración inalámbrica**.
  2. En SubOverlay › **Permisos y configuración ADB**, elige **Conexión por código (Google TV / Android 11+)** y escanea el QR con tu teléfono *(toca **Ayuda** en la página del teléfono para ver los pasos)*.
  3. Abre **Depuración inalámbrica › Vincular dispositivo con código de vinculación** en el TV e introduce el código de 6 dígitos en tu teléfono. No requiere VPN.

*¿No sabes cuál elegir?* Abre **Depuración inalámbrica**: si ves «**Vincular dispositivo con código de vinculación**», elige **Conexión por código**; si no, **Conexión directa**.

## Cómo instalar

1. **Instala el APK:** descarga `SubOverlay.apk` desde la página de **Releases** de este repositorio (en TV mediante **Downloader** o `adb install`; en teléfono/tablet toca el APK directamente).
   - **En TV:** abre **Downloader** e introduce el código **8502416**.
2. **Abre SubOverlay**, elige tu idioma, concede los permisos (directamente en Ajustes en teléfono/tablet, o con **Conexión directa** / **Conexión por código** en TV), inicia sesión en tu plataforma o activa **Otros reproductores (sin inicio de sesión)** y configura opcionalmente un motor IA.
3. **Reproduce un vídeo** en cualquier reproductor compatible: los subtítulos flotantes aparecerán automáticamente.

Las actualizaciones futuras se comprueban e instalan directamente desde **Acerca de › Actualizaciones**.

<details>
<summary><b>¿Falló la configuración automática? Concede permisos desde un PC</b></summary>

<br>

Sustituye `192.168.1.50` por la dirección IP de tu TV:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Permiso | Para qué sirve |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Dibuja los subtítulos flotantes sobre tu reproductor |
| Acceso a notificaciones (`CaptionService`) | Lee el reloj de la sesión multimedia activa para sincronización sin retraso (nunca lee notificaciones) |
| `GET_USAGE_STATS` | Detecta cuándo el reproductor está en primer plano para ocultar los subtítulos al salir |
| `REQUEST_INSTALL_PACKAGES` | Opcional — permite instalar nuevas versiones de GitHub desde **Acerca de › Actualizaciones** |
| `cmd deviceidle whitelist` | Opcional — mantiene SubOverlay funcionando en segundo plano (sin optimización de batería) |

</details>

<details>
<summary><b>Compílalo tú mismo</b></summary>

<br>

Requiere **JDK 17+** y **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Clona kennethlo321/suboverlay y ejecuta:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Apoya a SubOverlay

SubOverlay es gratis, código abierto, sin anuncios ni rastreo. Si mejora tus noches de cine, ¡un café ayuda a mantenerlo vivo!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Otras apps del mismo autor

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Pantalla de inicio estilo vidrio esmerilado Apple TV para Android TV y Fire TV, sin anuncios y sin PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Cliente de Bilibili para Android TV con el mismo estilo de vidrio limpio.</td>
</tr>
</table>

## Créditos y licencias

- **[Stickman](https://github.com/MohamedNofal/stickman)** de [MohamedNofal](https://github.com/MohamedNofal), MIT ([licencia](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): cliente ADB en el dispositivo, pila TCP en espacio de usuario y técnica VPN loopback para la configuración sin PC.
- **Logotipos**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>No afiliado con Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon ni Google. Todas las marcas pertenecen a sus respectivos propietarios.</sub>
</div>
