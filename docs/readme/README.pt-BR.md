<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

### Legendas duplas flutuantes sem atraso para Android TV e Fire TV.

Legendas bilíngues, busca online com alinhamento FFsubsync e 14 mecanismos de IA — no Emby, Jellyfin, Kodi, Plex e Stremio.
Grátis, open-source, sem anúncios, sem computador.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · **Português (Brasil)** · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Sem root` · `Sem computador` · `20 idiomas`

</div>

## Por que o SubOverlay

### 🎬 Legendas duplas flutuantes sem atraso

Acompanha em tempo real o relógio de reprodução no **Emby, Jellyfin, Kodi, Plex e Stremio**.

- **Legenda principal e secundária** em 20 idiomas — juntas ou separadas (topo e base).
- **6 alturas de tela**, **4 tamanhos de fonte** e ajuste instantâneo de **atraso/avanço** pelo controle.
- **Zero desperdício de recursos:** ao desligar **Legendas Flutuantes**, todos os serviços em segundo plano param.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Como funcionam as legendas (Login, Busca online e Tokens de IA)

1. **Preciso fazer login em uma plataforma de mídia?**
   **Sim.** A sessão de mídia do Android expõe apenas título e duração — sem faixas embutidas, ID do IMDb ou episódios. Entrar no **Emby, Jellyfin, Kodi, Plex ou Stremio** permite ler faixas e metadados exatos. Players não conectados são ignorados.

2. **O vídeo já tem minhas legendas principal e secundária — ele busca online ou usa IA?**
   **Não (no modo Automático padrão).** Baixa as faixas de texto direto do seu servidor, alinha a secundária em 400 ms e exibe nas suas posições — **sem busca online, sem IA, 0 tokens**.
   *Exceção:* se você mudar manualmente **Prioridade de fonte** para **Busca online primeiro**.

3. **No modo Automático, o que acontece quando faltam legendas?**
   - **Falta a legenda principal:** busca primeiro no **OpenSubtitles** e **Xunlei**. Com legenda secundária + chave de IA ativas, o resultado online precisa passar pelo **FFsubsync** (confiança ≥ 0,65); caso contrário, traduz com **IA** uma faixa de texto embutida.
   - **Tem principal, falta secundária:** usa a principal embutida e traduz a secundária com **IA**.
   - **Nenhuma faixa de texto embutida** (ex.: só PGS de imagem): busca online diretamente sem chamar IA.
   - **Cache local de 7 dias:** legendas baixadas e traduzidas ficam salvas na TV por 7 dias.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 mecanismos de tradução IA

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacidade e Segurança

- **Criptografia no dispositivo:** todas as chaves de API e tokens são criptografados localmente com **AndroidKeyStore AES-256-GCM**.
- **Páginas QR somente na rede local:** rodam temporariamente em um endereço aleatório do seu Wi-Fi.
- **Ultraleve (~487 KB) e zero bibliotecas externas:** APK em Java puro de ~487 KB para Android 9+ (Android TV / Google TV) e Fire OS 7+, open-source, sem anúncios ou rastreadores.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Primeira configuração (sem computador)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Passo 1: Ative as Opções do desenvolvedor
- **Fire TV:** Configurações › Meu Fire TV › Sobre — clique **7 vezes** no nome do dispositivo.
- **Google TV / Android TV:** Configurações › Sistema › Sobre — pressione OK **7 vezes** em **Build do SO Android TV**.

### Passo 2: Escolha um método em Permissões e ADB
- **Conexão direta (Fire TV / Android TV):** ative **Depuração ADB** / **Depuração de rede**, escolha **Conexão direta (Fire TV / Android TV)**, aceite a VPN local única e marque **Sempre permitir** na depuração USB.
- **Conexão por código (Google TV / Android 11+):** ative **Depuração sem fio**, escolha **Conexão por código (Google TV / Android 11+)**, escaneie o QR no celular *(botão **Ajuda** incluído)* e digite o código de 6 dígitos. Sem VPN.

## Instalação

1. Baixe `SubOverlay.apk` na página **Releases** deste repositório e instale na sua TV.
2. Abra o **SubOverlay**, escolha o idioma, conceda as permissões e entre na sua plataforma.

<details>
<summary><b>Conceder permissões pelo computador (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Apoiar

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Outros apps do mesmo autor

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>O jeito Apple TV na sua Android TV / Fire TV.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> é um cliente bilibili para Android TV do mesmo autor, no mesmo estilo de vidro, com reprodução mais estável e verificação diária de atualizações.</td>
</tr>
</table>

## Créditos e licenças

- **[Stickman](https://github.com/MohamedNofal/stickman)** por [MohamedNofal](https://github.com/MohamedNofal), MIT ([licença](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
