https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="SubOverlay バナー" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Android TV・Fire TV・Android スマホ＆タブレット向けのゼロ遅延デュアル字幕オーバーレイ。

41 の対応プレーヤー（Emby、Jellyfin、Kodi、Plex、Silo、Stremio、サードパーティ製クライアント 19 種、ログイン不要のローカルプレーヤー 16 種）で、FFsubsync 同期付きオンライン字幕検索と 20 種類の AI 翻訳エンジンに対応。
無料・オープンソース・広告なし・PC 不要。

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · **日本語** · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / スマホ / タブレット)` · `Fire OS 7+` · `Root 不要` · `PC 不要` · `字幕 46 言語`

</div>

## 仕組み

初期設定の「**自動**」では、次の順番で字幕を用意します。

1. **動画に入っている字幕**：希望の言語があれば、そのまま表示します。オンライン検索も AI も使いません。
2. **オンライン検索**：希望の言語がなければ、字幕サイトで検索します。
3. **AI 翻訳**：オンラインでも合う字幕が見つからなければ、設定した AI が動画に入っている字幕を翻訳します。

- **動画に合わせて表示**：字幕はプレーヤーの上に別のレイヤーで表示され、再生位置に合わせて動きます。一時停止やスキップをしてもずれません。動画そのものは変更しません。
- **タイミング**：オンラインの字幕は、動画に入っている字幕と比べて時間を自動で合わせます。
- **AI 翻訳の進め方**：画面に出ているセリフから始めて、先へ進みます。翻訳済みのセリフは端末に保存されるので、もう一度見るときに AI は使いません。
- **2 つ目の言語**：動画に入っていなければ、AI が直接翻訳します。

## SubOverlay が選ばれる理由

### 🎬 遅延ゼロのデュアルフローティング字幕（41 の対応プレーヤー）

プレーヤーの再生クロックにリアルタイム追従し、**Android TV・Fire TV・Android スマホ・タブレット**すべてで動作します：

- **6 つの公式サーバープラットフォーム**：Emby、Jellyfin、Kodi、Plex、Silo、Stremio。
- **19 種のサードパーティ製クライアント**：Streamyfin、Plezy、Findroid、Wholphin、Fladder、Moonfin、DUNE、Litefin、AFinity、Navigator、OpalPlayer、VoidTV、JellyCine、Swiftly、Jellybeam、JellyPlay、Zerk-Play、Serenity、Maven's Kodi。お使いのアプリが一覧にない場合は、プラットフォームにログインして「**その他のアプリ**」から追加できます。
- **16 種の「その他のプレーヤー（ログイン不要）」＋カスタム選択**：Nuvio、Next Player、VLC、mpv、Just Player、mpvKt、Kazumi、AnymeX、Dartotsu、mpvEx、mpvRx、REX-Player、Shiru、Only Player、LocalViewer、mpvium。さらに 「**+ インストール済みの他のアプリを選択**」 で端末内の任意のプレーヤーを追加可能。
- **メイン＆サブ字幕**は 46 言語対応。重ね表示・上下分離表示、**6 段階の高さ**、**50%～200% のサイズ**、**12 色**、リアルタイムの**タイミング微調整**に対応。
- **手元のファイルの字幕：** **MKV、WebM、MP4、M4V、MOV** の動画に内蔵されたテキスト字幕と、動画と同じ場所にある **SRT、ASS、SSA、VTT** の字幕ファイルを、本体や USB ドライブから読み込みます。ログイン不要プレーヤーで使えます。初期設定はオフです。**プラットフォーム › その他のプレーヤー**でオンにし、ファイルへのアクセスを許可してください。
- **スマホ・タブレットのピクチャー・イン・ピクチャー（PiP）字幕**：プレーヤーを PiP 小窓で再生している間も、フローティング字幕を同期表示し続けます。
- **無駄なリソース消費ゼロ**：「フローティング字幕」をオフにすると、すべてのバックグラウンドサービスが完全に停止します。

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 字幕の仕組み（ログイン vs ログイン不要・オンライン検索・AI トークン節約）

すべてが透明で、AI トークンを無駄に消費しない設計です：

1. **メディアサーバーへのログインは必須ですか？**
   **必須ではありません。** SubOverlay は 2 つのモードに対応しています：
   - **メディアサーバー API モード**（**Emby・Jellyfin・Kodi・Plex・Silo・Stremio** および 19 種のサードパーティ製クライアント）：ログインすることで埋め込みテキスト字幕、IMDb ID、正確なシーズン／話数を取得し、トークン消費ゼロの字幕表示と AI 翻訳の両方が利用できます。同じ端末上の Kodi にはアドレスもパスワードも不要です。Kodi を開いてから、SubOverlay で「**接続**」を押してください。
   - **その他のプレーヤー（ログイン不要）モード**（VLC、mpv、Next Player、Nuvio など 16 種＋任意アプリ）：サーバーへのログイン不要で、再生中のタイトルを **Cinemeta** に送信して映画・ドラマかどうかを照合し（どの言語のタイトルにも対応しており、**Wikidata** は IMDb ID のみで照合するためタイトルは受け取りません）、**一致した場合のみ**オンライン字幕サイト（**OpenSubtitles、Subvault、Podnapisi、Xunlei**、設定済みの場合は **SubDL / SubSource**）を検索します。一致しないローカル動画やホームビデオのタイトルは、他の字幕サイトには送信されません。必要な字幕がファイルにある場合、タイトルは一切送信されません。AI 翻訳が必要な場合、字幕のテキストは選択した AI エンジンにのみ送信されます。それでも動画を識別できず、AI エンジンが設定されている場合は、原題を見つけるためにタイトルがそのエンジンへ送信されます。動画ファイル名、カメラのファイル名、20 分未満の動画はこの目的で送信されることはありません。

2. **動画に目的のメイン・サブ字幕がすでにある場合、オンライン検索や AI は使われますか？**
   **いいえ（デフォルトの「自動」モード）。** サーバーから既存のテキスト字幕をそのまま取得し、400 ミリ秒以内でタイムラインを合わせて表示します——**オンライン検索なし、AI 呼び出しなし、トークン消費ゼロ**。（繁体字中国語を選択し簡体字しかない場合は、端末内で無料変換します。）
   *ソース優先順位のオプション*：「**オンライン検索優先**」にすると内蔵トラックがあっても先にオンライン検索します。「**AI 翻訳優先**」にすると、内蔵テキスト字幕がある場合は AI 翻訳を優先し、内蔵テキスト字幕がない場合はオンライン字幕を検索します。

3. **「自動」モードで字幕が不足している場合は？**
   - **メイン字幕がない場合**：まずオンライン字幕サイトを検索します——KEY 不要：**OpenSubtitles**、**Subvault**（ドラマ・アニメ等のシリーズのみ）、**Podnapisi**、**Xunlei（迅雷）**；任意の無料 KEY：**SubDL**、**SubSource**。サブ字幕と AI エンジンが両方有効な場合、オンライン字幕は **FFsubsync** のタイミング合わせ（信頼度 ≥ 0.65）を通過した場合のみ採用し、見つからない・一致しない場合は内蔵テキスト字幕を **AI 翻訳**します。
   - **メイン字幕があり、サブ字幕がない場合**：メインは埋め込み字幕を使用し、サブ字幕のみ **AI 翻訳**します。
   - **内蔵テキスト字幕がまったくない場合**（PGS 画像字幕のみ）：オンライン字幕を直接検索します。見つかったオンライン字幕が選択した言語と異なり、AI エンジンが設定されている場合は **AI で翻訳**されます（トークンを消費します）。
   - **設定可能なローカルキャッシュ＋シーク優先翻訳**：取得・AI 翻訳した字幕は端末内にキャッシュされ（初期設定 **7 日間・100 MB**、**1〜90 日または削除しない**、容量 **50 MB〜2 GB**、**ワンタップ削除**に対応）、再視聴や続き再生でトークンを二重消費しません。早送り・シーク時は現在の再生位置周辺を最優先で翻訳します。
   - **別の字幕を使いたいとき**：動画の再生中に「**字幕ソース › 再生中の動画：字幕を選択／検索**」を開くと、自分で選んだりオンラインで検索したりできます。

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 種類の AI 翻訳エンジンに対応

お好みの API キーを自由に設定できるほか、自宅 LAN 上の **Ollama / カスタム OpenAI 互換サーバー**には API キー不要で接続できます：

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

TV では同じ Wi-Fi のスマホで QR コードを読み取って簡単にキー貼り付けやログインが可能。スマホ・タブレットではアプリ内に直接貼り付けできます。

AI が応答しないときは、設定済みの別の AI に切り替えられます。初期設定ではオフなので、「**AI API**」で「**AIが使えないときは別のAIへ自動切替**」をオンにしてください。字幕の文章はその AI にも送信され、料金がかかる場合があります。

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 プライバシー＆セキュリティ最優先

- **端末内ハードウェア暗号化**：すべての AI API キーとサーバートークンは **AndroidKeyStore AES-256-GCM** で端末内に暗号化保存され、外部サーバーへ送信されません。
- **オンライン検索時の送信データ**：オンライン字幕を検索する際、作品タイトル（または IMDb ID）が上記の字幕サイトに送信されます。**その他のプレーヤー（ログイン不要）** モードでは、まずタイトルが **Cinemeta**（Stremio の映画・ドラマデータベース）に送信され、一致した場合のみ字幕サイトを検索します。タイトル確認のために **Wikidata** へ IMDb ID が送信される場合があるほか、それでも識別できないタイトルは設定済みの AI エンジンに送信される場合があります。**アカウント、パスワード、API KEY がこれらのサイトに送信されることはありません。**
- **LAN 限定の QR ページ**：スマホ補助ページは QR コード表示中のみ自宅 LAN のランダムな使い捨て URL で起動し、完了と同時に終了します。
- **超軽量約 947 KB・外部ライブラリゼロ**：純粋な Java 製 APK（約 947 KB）。**Android 9+（Android TV / Google TV / スマホ / タブレット）** と **Fire OS 7+** に対応。オープンソース・広告なし・トラッキングなし。

### 🌏 アプリは 20 言語、字幕は 46 言語

アプリ UI とスマホ QR ページの両方が以下の 20 言語に完全対応しています：
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, 한국어。

字幕は 46 言語から選べます。上記の 20 言語に加えて、以下の言語にも対応しています：
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 初回セットアップ（PC 不要）

SubOverlay がプレーヤー上に字幕を同期表示するには 3 つの権限（**他のアプリの上に重ねて表示**、**通知へのアクセス**、**使用状況へのアクセス**）が必要です。アプリ内更新用に**不明なアプリのインストール**も任意で付与できます。

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Android スマホ・タブレット（ADB 不要）

スマホ・タブレットではシステム設定から直接権限を許可でき、開発者オプションや ADB は不要です：
1. **SubOverlay › 権限と ADB 設定** を開き、各項目をタップして設定画面で **SubOverlay** をオンにします（**他のアプリの上に重ねて表示**、**通知へのアクセス**、**使用状況へのアクセス**、および任意の**不明なアプリのインストール**）。
2. *（Android 13+ で APK を直接インストールした場合）* トグルがグレーアウトして「制限付き設定」と表示されたら、**Android 設定 › アプリ › SubOverlay › 右上の ⋮ › 制限付き設定を許可** を選んでから戻って有効にしてください。
3. *ヒント*：同じページで「**バックグラウンド実行（電池の最適化を無視）**」を許可すると、長い映画の途中でシステムに SubOverlay を終了されにくくなります。横画面では字幕の高さ・サイズも調整してください。

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV（PC 不要）

#### ステップ 1：開発者向けオプションを有効にする

リモコンの**ホーム**を押し、TV の設定を開きます：
- **Fire TV**：設定 › マイ Fire TV*（または デバイスとソフトウェア）* › バージョン情報 — デバイス名を **7 回**クリック。
- **Google TV / Android TV**：設定 › システム › デバイス情報 — **Android TV OS ビルド**を **7 回**押す。

#### ステップ 2：「権限と ADB 設定」から接続方法を選択

- **直接接続（Fire TV / Android TV）**
  1. 開発者向けオプションで **ADB デバッグ** または **ネットワークデバッグ** をオンにします。
  2. SubOverlay › **権限と ADB 設定** で **直接接続（Fire TV / Android TV）** を選択。
  3. **接続リクエスト（VPN）** が表示されたら **OK** を押します（この TV 本体へのローカル接続に一度だけ使用し、完了後自動で閉じます）。
  4. 「**USB デバッグを許可しますか？**」が表示されたら **常に許可** にチェックを入れて **OK** を押します。

- **ペア設定コード接続（Google TV / Android 11+）**
  1. 開発者向けオプションで **ワイヤレスデバッグ** をオンにします。
  2. SubOverlay › **権限と ADB 設定** で **ペア設定コード接続（Google TV / Android 11+）** を選び、スマホで QR コードをスキャンします*（スマホページの **ヘルプ** に手順ガイドあり）*。
  3. TV で **ワイヤレスデバッグ › ペア設定コードによるデバイスのペア設定** を開き、6 桁のコードをスマホに入力します。VPN は不要です。

*どちらを選べばよいか迷ったら？* **ワイヤレスデバッグ**を開き、「**ペア設定コードによるデバイスのペア設定**」があれば **ペア設定コード接続**、なければ **直接接続** を選んでください。

## インストール方法

1. **APK をインストール**：このリポジトリの **Releases** ページから `SubOverlay.apk` をダウンロード（TV は **Downloader** または `adb install`、スマホ・タブレットは APK を直接タップしてインストール）。
   - **TV の場合**：**Downloader** を開いて、コード **8502416** を入力します。
2. **SubOverlay を起動**し、言語を選択して権限を許可（スマホ・タブレットはシステム設定から直接、TV は **直接接続** または **ペア設定コード接続**）、メディアプラットフォームにログインするか **その他のプレーヤー（ログイン不要）** を有効にし、必要に応じて AI エンジンを設定します。
3. **動画を再生**：対応プレーヤーで再生を開始すると、フローティング字幕が自動で表示されます。

今後のアップデートは **このアプリについて › アップデート** から直接確認・インストールできます。

<details>
<summary><b>自動設定がうまくいかない場合（PC から ADB で権限付与）</b></summary>

<br>

`192.168.1.50` を TV の IP アドレスに置き換えて実行してください：

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| 権限 | 用途 |
|---|---|
| `SYSTEM_ALERT_WINDOW` | プレーヤー画面上にフローティング字幕を描画 |
| 通知へのアクセス（`CaptionService`） | 再生セッションの時刻を取得してゼロ遅延同期（通知本文は一切読み取りません） |
| `GET_USAGE_STATS` | プレーヤーが前面にあるかを検知し、他の画面では字幕を自動非表示 |
| `REQUEST_INSTALL_PACKAGES` | 任意——**このアプリについて › アップデート** から GitHub の新版 APK を直接インストール |
| `cmd deviceidle whitelist` | 任意——SubOverlay をバックグラウンドで動かし続ける（電池の最適化の対象外にする） |

</details>

<details>
<summary><b>ソースからビルドする</b></summary>

<br>

**JDK 17+** と **Android SDK**（compileSdk 35, minSdk 28）が必要です：

```powershell
# kennethlo321/suboverlay をクローン後：
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ SubOverlay を応援する

SubOverlay は完全無料・オープンソース・広告なし・トラッキングなしです。映画鑑賞が快適になったら、コーヒー 1 杯で開発を応援していただけると嬉しいです！

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 同じ作者のアプリ

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 風すりガラスデザインの Android TV / Fire TV ホーム画面。広告なし・PC 不要。</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>同じガラスデザインを採用した Android TV 向け Bilibili クライアント。</td>
</tr>
</table>

## クレジットとライセンス

- **[Stickman](https://github.com/MohamedNofal/stickman)**（[MohamedNofal](https://github.com/MohamedNofal) 作）、MIT ライセンス（[ライセンス](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)）：PC 不要の権限設定を支える端末内 ADB クライアント、ユーザー空間 TCP スタック、ループバック VPN 技術。
- **ロゴ**：[LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Emby、Jellyfin、Kodi、Plex、Silo、Stremio、Amazon、Google とは無関係です。すべての商標は各所有者に帰属します。</sub>
</div>
