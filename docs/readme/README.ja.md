<div align="center">

<img src="../banner.webp" alt="SubOverlay バナー" width="360">

# SubOverlay

### Android TV・Fire TV 向けの遅延ゼロ二言語フローティング字幕アシスタント。

Emby・Jellyfin・Kodi・Plex・Stremio に対応。オンライン字幕検索（FFsubsync 自動同期）と 14 の AI 翻訳エンジンを搭載。
無料・オープンソース・広告なし・PC 不要でセットアップ可能。

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · **日本語** · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Root 不要` · `PC 不要` · `20 言語対応`

</div>

## SubOverlay の特徴

### 🎬 遅延ゼロの二言語フローティング字幕

再生中のプレーヤーのクロックにリアルタイム同期し、**Emby・Jellyfin・Kodi・Plex・Stremio** に対応します。

- **メイン字幕＆サブ字幕**は 20 言語に対応。並べて表示することも、画面の上下に独立配置することもできます。
- **6 段階の高さ**、**4 段階の文字サイズ**、リモコンでの**タイミング微調整**に対応。
- **無駄なリソース消費ゼロ**：**フローティング字幕**をオフにするとバックグラウンド処理は完全に停止します。

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 字幕の仕組み（プラットフォームログイン・オンライン検索・AI トークン）

AI トークンを無駄にしない透明な仕組みです：

1. **メディアプラットフォームにログインしないと字幕は出ませんか？**
   **はい。** Android のメディアセッションから取得できるのは作品名と再生時間のみで、内蔵字幕トラック・IMDb ID・話数情報は含まれません。**Emby・Jellyfin・Kodi・Plex・Stremio** にログインすることで内蔵字幕と正確な作品情報を取得します（未ログインのプレーヤーは無視されます）。

2. **動画に希望のメイン・サブ字幕がすでにある場合、オンライン検索や AI は使いますか？**
   **いいえ（デフォルトの「自動」モード時）。** サーバーから既存のテキスト字幕をそのまま取得し、400ms 以内でタイムラインを揃えて指定位置に表示します。**オンライン検索も AI 呼び出しも行わず、トークン消費はゼロ**です（繁体字中国語を選択し簡体字しかない場合はローカルで無料変換します）。
   *例外*：「ソース優先度」を手動で「オンライン検索優先」に変更した場合は、内蔵字幕があっても先にオンライン検索します。

3. **自動モードで字幕が足りないときはどうなりますか？**
   - **メイン字幕がない場合**：まず **OpenSubtitles** と **Xunlei** を検索します。サブ字幕と AI API キーの両方が有効な場合、二言語のズレを防ぐため **FFsubsync** の自動同期（信頼度 ≥ 0.65）に合格した字幕のみ採用し、見つからない・合わない場合は内蔵テキスト字幕を元に **AI 翻訳**します。
   - **メイン字幕はあるがサブ字幕がない場合**：メインは内蔵字幕を使い、サブ字幕を **AI 翻訳**で生成します。
   - **テキスト字幕が一切ない場合**（PGS 画像字幕のみ等）：直接オンライン検索します（翻訳元テキストがないため AI は呼び出しません）。
   - **7 日間のローカルキャッシュ**：取得・翻訳した字幕はテレビ内に 7 日間保存されるため、再再生でトークンを二重消費しません。

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 の AI 翻訳エンジン

お好みの AI サービスの API キーを設定して利用できます：
**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

同じ Wi-Fi のスマホで QR コードを読み取るだけで、API キーの貼り付けやログインが簡単に完了します。

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 プライバシー＆セキュリティ優先

- **端末内ハードウェア暗号化**：すべての AI API キーとプラットフォームのトークンは **AndroidKeyStore AES-256-GCM** でテレビ内に暗号化保存され、第三者サーバーへ送信されません。
- **LAN 限定 QR ページ**：スマホ用ページはホームネットワーク内のランダムな一時 URL でのみ待ち受け、完了後すぐ閉じます。
- **約 487 KB の超軽量・外部ライブラリゼロ**：純粋な Java 実装で APK サイズ約 487 KB（Android 9+ / Google TV / Fire OS 7+ 対応）、オープンソース、広告・トラッカー一切なし。

### 🌏 20 言語完全対応

テレビ画面とスマホ用 QR ページの両方が 20 言語に対応しています。

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 初回セットアップ（PC 不要）

同期字幕の表示には 3 つの権限（**他のアプリの上に重ねて表示**・**通知へのアクセス**・**使用状況へのアクセス**）と、任意で GitHub アプリ内更新用の**不明なアプリのインストール**が必要です。PC なしでテレビ上から付与できます。

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### ステップ 1：開発者向けオプションを有効にする

リモコンのホームボタンからテレビの設定を開きます：
- **Fire TV**：設定 › My Fire TV（または Device & Software）› バージョン情報 — デバイス名を **7 回** 押します。
- **Google TV / Android TV**：設定 › システム › デバイス情報 — **Android TV の OS ビルド**を決定ボタンで **7 回** 押します。

### ステップ 2：「権限と ADB 設定」で接続方式を選ぶ

- **直接接続（Fire TV / Android TV）**
  1. 開発者向けオプションで **ADB デバッグ** または **ネットワーク デバッグ** をオンにします。
  2. SubOverlay › **権限と ADB 設定** で **直接接続（Fire TV / Android TV）** を選びます。
  3. **接続リクエスト（VPN）** が出たら **OK** を押します（このテレビ本体に一度だけローカル接続し、自動で閉じます）。
  4. **「USB デバッグを許可しますか？」** が出たら **常に許可** にチェックを入れて **OK** を押します。

- **ペア設定コード接続（Google TV / Android 11+）**
  1. 開発者向けオプションで **ワイヤレス デバッグ** をオンにします。
  2. SubOverlay › **権限と ADB 設定** で **ペア設定コード接続（Google TV / Android 11+）** を選び、スマホで QR コードを読み取ります（スマホ画面の **ヘルプ** で手順を確認できます）。
  3. テレビで **ワイヤレス デバッグ › ペア設定コードによるデバイスのペア設定** を開き、6 桁コードをスマホに入力します。VPN 確認は不要です。

*迷ったときは* **ワイヤレス デバッグ** を開き、**「ペア設定コードによるデバイスのペア設定」** があれば **ペア設定コード接続**、なければ **直接接続** を選んでください。

## インストール方法

1. **APK を入手**：本リポジトリの **Releases** ページから `SubOverlay.apk` をダウンロードし、**Downloader** または `adb install` でテレビにインストールします。
2. **SubOverlay を起動**し、言語選択・権限設定（直接接続またはペア設定コード接続）・メディアプラットフォームへのログイン・必要に応じて AI API キー登録を行います。
3. **動画を再生**：Emby・Jellyfin・Kodi・Plex・Stremio で再生を始めると自動で字幕が表示されます。

今後のアップデートはテレビの **アプリについて › アップデート** から確認・インストールできます。

<details>
<summary><b>自動設定がうまくいかない場合（PC から ADB で権限を付与）</b></summary>

<br>

`192.168.1.50` はテレビの IP アドレスに置き換えてください：

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

<details>
<summary><b>自分でビルドする</b></summary>

<br>

**JDK 17+** と **Android SDK**（compileSdk 35, minSdk 28）が必要です：

```powershell
# kennethlo321/suboverlay をクローン後：
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ サポート

SubOverlay は完全無料・オープンソース・広告なしです。気に入っていただけたらコーヒー 1 杯で開発を応援してください！

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## 同作者の他のアプリ

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV 風すりガラス UI の Android TV / Fire TV ホーム画面。</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>同じガラスデザインの Android TV 用 Bilibili クライアント。</td>
</tr>
</table>

## クレジット・ライセンス

- **[Stickman](https://github.com/MohamedNofal/stickman)** by [MohamedNofal](https://github.com/MohamedNofal), MIT ([ライセンス](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): PC 不要 ADB 権限設定の基盤となるオンデバイス ADB クライアント・ユーザー空間 TCP スタック・ローカル VPN 技術。

<div align="center">
<br>
<sub>Emby、Jellyfin、Kodi、Plex、Stremio、Amazon、Google とは無関係です。各商標はそれぞれの所有者に帰属します。</sub>
</div>
