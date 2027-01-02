https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="Banner do SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Legendas flutuantes duplas sem atraso para Android TV, Fire TV, celulares e tablets Android.

Legendas bilíngues, busca online com alinhamento FFsubsync e 20 motores de tradução por IA — em 41 players suportados (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 clientes de terceiros e 16 players locais sem login).
Grátis, código aberto, sem anúncios, sem precisar de computador.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · **Português (Brasil)** · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Celular / Tablet)` · `Fire OS 7+` · `Sem Root` · `Sem Computador` · `46 idiomas de legenda`

</div>

## Como funciona

No modo padrão **Automático**, o SubOverlay procura legendas nesta ordem:

1. **Legendas que já estão no vídeo.** Se estiverem no idioma que você quer, o SubOverlay mostra direto, sem buscar online e sem usar IA.
2. **Busca online.** Se faltar o seu idioma, o SubOverlay procura nos sites de legendas.
3. **Tradução por IA.** Se não houver nada adequado online, a IA que você configurou traduz as legendas do próprio vídeo.

- **Em sincronia com o vídeo:** as legendas ficam em uma camada separada sobre o player e seguem a posição da reprodução, então continuam certas ao pausar ou pular. Seu vídeo nunca é alterado.
- **Tempo:** as legendas online são comparadas com as do vídeo e ajustadas para coincidir.
- **Tradução por IA:** começa pela linha que está na tela e segue adiante. As linhas prontas ficam salvas no aparelho, então rever o vídeo não usa a IA de novo.
- **Segundo idioma:** se não estiver no vídeo, a IA traduz direto.

## Por que escolher o SubOverlay

### 🎬 Legendas flutuantes duplas sem atraso (41 players suportados)

Acompanha o relógio de reprodução em tempo real no **Android TV, Fire TV, celulares e tablets Android**:

- **6 plataformas oficiais de servidor:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 clientes de terceiros:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Seu app não está na lista? Entre na plataforma e adicione-o em **Outros apps**.
- **16 outros players (sem login) + seletor personalizado:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — além de **+ Escolher outro app instalado** para qualquer player no dispositivo.
- **Legenda principal e secundária** em 46 idiomas, juntas ou separadas (topo e base), com **6 alturas**, **tamanhos de 50% a 200%**, **12 cores** e ajuste imediato de **sincronia**.
- **Legendas dos seus próprios arquivos:** lê as legendas de texto dentro de arquivos **MKV, WebM, MP4, M4V, MOV** e os arquivos **SRT, ASS, SSA, VTT** ao lado do vídeo, no dispositivo ou em uma unidade USB. Funciona com os players sem login e vem desativado: ative em **Plataformas › Outros players** e permita o acesso aos arquivos.
- **Legendas em Picture-in-Picture (PiP) em celulares e tablets:** mantém as legendas flutuantes visíveis quando o player é minimizado no modo PiP.
- **Zero desperdício de recursos:** desligue **Legendas flutuantes** e todos os serviços em segundo plano param completamente.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Como as legendas funcionam (Com ou sem login, busca online e tokens de IA)

Tudo foi feito para ser transparente e evitar gasto desnecessário de tokens:

1. **Preciso fazer login em um servidor de mídia?**
   **Não necessariamente.** O SubOverlay oferece dois modos:
   - **Modo API de servidor de mídia** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** e seus 19 clientes de terceiros): entrar permite ler faixas de texto embutidas, ID do IMDb e temporada/episódio exatos, liberando faixas embutidas sem gastar tokens e tradução por IA. O Kodi no mesmo dispositivo não precisa de endereço nem senha: abra o Kodi e depois pressione **Conectar** no SubOverlay.
   - **Modo Outros players (sem login)** (VLC, mpv, Next Player, Nuvio, etc., ou qualquer app escolhido): sem precisar entrar em servidor — o SubOverlay envia o título em reprodução ao **Cinemeta** para verificar se é um filme ou série conhecida (títulos em qualquer idioma funcionam; o **Wikidata** confirma usando apenas o ID do IMDb, sem nunca receber o título) e **somente se houver correspondência** busca nos bancos de legendas online (**OpenSubtitles, Subvault, Podnapisi, Xunlei**, além de **SubDL / SubSource** se configurados). Os títulos de vídeos locais ou caseiros sem correspondência não são enviados a outros sites de legendas. Se o arquivo já tiver as legendas de que você precisa, o título não é enviado. Se for preciso traduzir com IA, o texto das legendas vai apenas para o motor de IA que você escolheu. Se o vídeo ainda não puder ser identificado e você tiver configurado um motor de IA, o título é enviado a esse motor para encontrar o título original. Nomes de arquivos de vídeo, nomes de arquivos de câmera e vídeos com menos de 20 minutos nunca são enviados para isso.

2. **O vídeo já tem minhas legendas principal e secundária — ele busca online ou usa IA?**
   **Não (no modo Automático padrão).** O SubOverlay baixa as faixas de texto existentes direto do servidor, ajusta a secundária em até 400 milissegundos e exibe nas posições escolhidas — **sem busca online, sem chamadas de IA, zero tokens gastos**. (Se escolher chinês tradicional e o servidor só tiver simplificado, converte localmente de graça.)
   *Opções de prioridade de fonte:* **Busca online primeiro** pesquisa online mesmo quando existem faixas embutidas; **Tradução IA primeiro** prioriza a tradução por IA quando há faixas de texto embutidas e ainda busca legendas online quando não há nenhuma.

3. **No modo Automático, o que acontece quando faltam legendas?**
   - **Sem legenda principal:** busca primeiro nas fontes online — sem chave: **OpenSubtitles**, **Subvault** (somente séries), **Podnapisi** e **Xunlei**; com chave gratuita opcional: **SubDL** e **SubSource**. Se a legenda secundária e um motor de IA estiverem ativos, o resultado online precisa passar no alinhamento **FFsubsync** (confiança ≥ 0,65); caso contrário, recorre à **tradução por IA** a partir de uma faixa de texto embutida.
   - **Tem principal, falta secundária:** usa a principal embutida e traduz a secundária com **IA**.
   - **Nenhuma faixa de texto embutida** (ex.: apenas legendas de imagem PGS): busca legendas online diretamente. Se a legenda online encontrada não estiver no idioma escolhido e um motor de IA estiver configurado, o SubOverlay a traduz com **IA** (consumindo tokens).
   - **Cache local configurável e tradução prioritária ao avançar:** legendas baixadas e traduzidas ficam salvas localmente (padrão **7 dias, 100 MB**; configurável de **1 a 90 dias ou nunca apagar**, **50 MB a 2 GB**, com **limpeza em um toque**) para nunca gastar tokens duas vezes ao rever; ao avançar o vídeo, prioriza imediatamente a tradução perto do ponto atual.
   - **Quer outra legenda?** Com um vídeo em reprodução, abra **Fonte das legendas › Vídeo atual: escolher / buscar legenda** para escolher você mesmo ou buscar online.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 motores de tradução por IA

Use sua própria chave API — ou conecte um servidor local **Ollama / compatível com OpenAI** na sua rede doméstica sem precisar de chave API:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Na TV, escaneie um QR code com o celular no mesmo Wi-Fi para colar chaves ou fazer login facilmente; no celular e tablet, cole diretamente no app.

Se a sua IA parar de responder, o SubOverlay pode passar para outra IA que você configurou. Isso vem desativado: ative **Trocar para outra IA quando indisponível** em **API de IA**. O texto das legendas também será enviado a essa IA, que pode cobrar por isso.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privacidade e segurança em primeiro lugar

- **Armazenamento local criptografado:** todas as chaves API e tokens de servidor são criptografados localmente com **AndroidKeyStore AES-256-GCM** e nunca enviados a terceiros.
- **Dados enviados na busca online:** ao buscar legendas online, o título do vídeo (ou IMDb ID) é enviado aos sites de legendas listados acima; o modo **Outros players (sem login)** também envia o título primeiro ao **Cinemeta** (base de filmes e séries do Stremio) e só pesquisa nos sites de legendas se houver correspondência. O **Wikidata** pode receber o ID do IMDb para confirmar um título, e um título que ainda não puder ser identificado pode ser enviado ao motor de IA que você configurou. **Suas contas, senhas e API KEYs nunca são enviadas a esses sites.**
- **Páginas QR somente na rede local:** a página auxiliar escuta apenas na sua LAN doméstica em um endereço aleatório de uso único e fecha imediatamente após o uso.
- **Ultraleve (947 KB) e zero bibliotecas externas:** APK em Java puro (947 KB), compatível com **Android 9+ (Android TV / Google TV / Celular / Tablet)** e **Fire OS 7+**, código aberto, sem anúncios e sem rastreadores.

### 🌏 20 idiomas no app, 46 idiomas de legenda

Tanto a interface do app quanto as páginas QR para celular são totalmente traduzidas em 20 idiomas:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 e 한국어.

Você pode escolher entre 46 idiomas de legenda: os 20 acima e mais:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Configuração inicial (sem computador)

O SubOverlay precisa de 3 permissões para exibir legendas sincronizadas (**Sobrepor a outros apps**, **Acesso a notificações**, **Acesso a dados de uso**), além da permissão opcional **Instalar apps desconhecidos** para atualizações via GitHub dentro do app.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Celular e tablet Android (sem ADB)

Em celulares e tablets Android você concede todas as permissões direto nas Configurações do sistema — sem Opções do desenvolvedor nem ADB:
1. Abra **SubOverlay › Permissões e configuração ADB** e toque em cada item para ativar o **SubOverlay** (**Sobrepor a outros apps**, **Acesso a notificações**, **Acesso a dados de uso** e opcionalmente **Instalar apps desconhecidos**).
2. *(Android 13+ com APK instalado manualmente)* Se a opção aparecer desativada como *«Configuração restrita»*, abra **Configurações do Android › Apps › SubOverlay › ⋮ (canto superior direito) › Permitir configurações restritas** e volte para ativar.
3. *Dicas:* na mesma página, permita **Executar em segundo plano (Ignorar otimização de bateria)** para o sistema não fechar o SubOverlay em filmes longos e ajuste altura/tamanho no modo paisagem.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (sem computador)

#### Passo 1: Ative as Opções do desenvolvedor

Pressione **Início** no controle e abra as Configurações da TV:
- **Fire TV:** Configurações › Meu Fire TV *(ou Dispositivo e software)* › Sobre — clique **7 vezes** no nome do dispositivo.
- **Google TV / Android TV:** Configurações › Sistema › Sobre — pressione OK **7 vezes** em **Compilação do SO Android TV**.

#### Passo 2: Escolha um método em Permissões e configuração ADB

- **Conexão direta (Fire TV / Android TV)**
  1. Nas Opções do desenvolvedor, ative **Depuração ADB** ou **Depuração de rede**.
  2. Em SubOverlay › **Permissões e configuração ADB**, selecione **Conexão direta (Fire TV / Android TV)**.
  3. Quando aparecer **Solicitação de conexão (VPN)**, pressione **OK** (usada uma única vez localmente nesta TV e fechada em seguida).
  4. Em «**Permitir depuração USB?**», marque **Sempre permitir** e pressione **OK**.

- **Conexão por código (Google TV / Android 11+)**
  1. Nas Opções do desenvolvedor, ative **Depuração sem fio**.
  2. Em SubOverlay › **Permissões e configuração ADB**, selecione **Conexão por código (Google TV / Android 11+)** e escaneie o QR code com o celular *(toque em **Ajuda** na página do celular para ver o passo a passo)*.
  3. Abra **Depuração sem fio › Parear dispositivo com código de pareamento** na TV e digite o código de 6 dígitos no celular. Não precisa de VPN.

*Não sabe qual escolher?* Abra **Depuração sem fio**: se aparecer «**Parear dispositivo com código de pareamento**», escolha **Conexão por código**; caso contrário, **Conexão direta**.

## Como instalar

1. **Instale o APK:** baixe `SubOverlay.apk` na página **Releases** deste repositório (na TV via **Downloader** ou `adb install`; no celular/tablet, toque diretamente no APK).
   - **Na TV:** abra o **Downloader** e digite o código **8502416**.
2. **Abra o SubOverlay**, escolha o idioma, conceda as permissões (nas Configurações no celular/tablet, ou por **Conexão direta** / **Conexão por código** na TV), entre na sua plataforma ou ative **Outros players (sem login)** e configure um motor de IA se desejar.
3. **Reproduza um vídeo** em qualquer player compatível — as legendas flutuantes aparecem automaticamente.

Atualizações futuras podem ser verificadas e instaladas direto em **Sobre › Atualizações**.

<details>
<summary><b>A configuração automática falhou? Conceda permissões pelo computador</b></summary>

<br>

Substitua `192.168.1.50` pelo endereço IP da sua TV:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Permissão | Finalidade |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Exibe legendas flutuantes sobre o reprodutor de mídia |
| Acesso a notificações (`CaptionService`) | Lê o relógio da sessão de mídia ativa para sincronia sem atraso (nunca lê notificações) |
| `GET_USAGE_STATS` | Detecta quando o player está em primeiro plano para ocultar legendas em outros apps |
| `REQUEST_INSTALL_PACKAGES` | Opcional — permite instalar novas versões do GitHub em **Sobre › Atualizações** |
| `cmd deviceidle whitelist` | Opcional — mantém o SubOverlay funcionando em segundo plano (sem otimização de bateria) |

</details>

<details>
<summary><b>Compile você mesmo</b></summary>

<br>

Precisa de **JDK 17+** e **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Clone kennethlo321/suboverlay e execute:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Apoie o SubOverlay

O SubOverlay é grátis, código aberto, sem anúncios e sem rastreamento. Se ele melhorar suas noites de filme, um café ajuda a manter o projeto!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Outros apps do mesmo autor

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Tela inicial em estilo vidro fosco Apple TV para Android TV e Fire TV, sem anúncios e sem PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Cliente Bilibili para Android TV no mesmo estilo vidro limpo.</td>
</tr>
</table>

## Créditos e licenças

- **[Stickman](https://github.com/MohamedNofal/stickman)** por [MohamedNofal](https://github.com/MohamedNofal), MIT ([licença](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): cliente ADB no dispositivo, pilha TCP em espaço de usuário e técnica de VPN loopback para configuração sem PC.
- **Logotipos**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Não afiliado a Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon ou Google. Todas as marcas pertencem aos seus respectivos proprietários.</sub>
</div>
