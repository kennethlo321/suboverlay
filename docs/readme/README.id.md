https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### Subtitle mengambang ganda tanpa jeda untuk Android TV, Fire TV, ponsel & tablet Android.

Subtitle dwibahasa, pencarian online dengan sinkronisasi FFsubsync, dan 20 mesin terjemahan AI — di 41 pemutar yang didukung (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, 19 klien pihak ketiga, dan 16 pemutar lokal tanpa login).
Gratis, open-source, tanpa iklan, tanpa komputer.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · **Bahasa Indonesia** · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / Ponsel / Tablet)` · `Fire OS 7+` · `Tanpa Root` · `Tanpa PC` · `46 Bahasa Subtitle`

</div>

## Cara kerja

Dalam mode bawaan **Otomatis**, SubOverlay mencari subtitle dengan urutan berikut:

1. **Subtitle yang sudah ada di video.** Jika bahasanya sudah sesuai, SubOverlay langsung menampilkannya, tanpa mencari online dan tanpa AI.
2. **Pencarian online.** Jika bahasa yang kamu inginkan tidak ada, SubOverlay mencarinya di situs subtitle.
3. **Terjemahan AI.** Jika tidak ada yang cocok secara online, AI yang sudah kamu atur menerjemahkan subtitle bawaan video.

- **Selaras dengan video:** subtitle tampil di lapisan terpisah di atas pemutar dan mengikuti posisi pemutarannya, jadi tetap selaras saat dijeda atau dilompati. Videomu tidak pernah diubah.
- **Waktu:** subtitle online dibandingkan dengan subtitle di video, lalu waktunya disesuaikan.
- **Terjemahan AI:** dimulai dari baris yang sedang tampil lalu berlanjut ke depan. Baris yang selesai disimpan di perangkat, jadi memutar ulang video tidak memakai AI lagi.
- **Bahasa kedua:** jika tidak ada di video, AI langsung menerjemahkannya.

## Mengapa SubOverlay

### 🎬 Subtitle mengambang ganda tanpa jeda (41 pemutar yang didukung)

Mengikuti jam pemutaran secara real-time di **Android TV, Fire TV, ponsel, dan tablet Android**:

- **6 platform server resmi:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio.
- **19 klien pihak ketiga:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi. Aplikasi Anda tidak ada di daftar? Masuk ke platformnya, lalu tambahkan di **Aplikasi lain**.
- **16 pemutar lainnya (tanpa login) + pilih aplikasi bebas:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium — plus **+ Pilih aplikasi terpasang lain** untuk pemutar apa pun di perangkat.
- **Subtitle utama & sekunder** dalam 46 bahasa, digabung atau dipisah (atas & bawah), dengan **6 ketinggian**, **ukuran dari 50% hingga 200%**, **12 warna**, dan penyesuaian **offset waktu** instan.
- **Subtitle dari file Anda sendiri:** membaca subtitle teks di dalam file **MKV, WebM, MP4, M4V, MOV** dan file **SRT, ASS, SSA, VTT** di samping video, di perangkat atau drive USB. Berfungsi dengan pemutar tanpa login dan nonaktif secara default: aktifkan di **Platform › Pemutar Lain** dan izinkan akses file.
- **Subtitle Picture-in-Picture (PiP) di ponsel & tablet:** subtitle mengambang tetap tampil sinkron saat pemutar diperkecil ke mode PiP.
- **Tanpa boros daya:** matikan **Subtitle Mengambang** dan seluruh layanan latar belakang langsung berhenti total.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 Cara Kerja Subtitle (Login vs. Tanpa Login, Pencarian Online & Token AI)

Semuanya dirancang transparan agar tidak memboroskan token AI:

1. **Apakah saya wajib login ke server media?**
   **Tidak selalu.** SubOverlay mendukung dua mode:
   - **Mode API Server Media** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** dan 19 klien pihak ketiga): login memungkinkan pembacaan trek teks bawaan, ID IMDb, serta info musim/episode akurat, sehingga mendukung trek bawaan tanpa token maupun terjemahan AI. Kodi di perangkat yang sama tidak memerlukan alamat atau kata sandi: buka Kodi, lalu tekan **Hubungkan** di SubOverlay.
   - **Mode Pemutar Lain (Tanpa Login)** (VLC, mpv, Next Player, Nuvio, dll., atau aplikasi pilihan Anda): tanpa perlu login server — SubOverlay mengirim judul yang sedang diputar ke **Cinemeta** untuk memeriksa apakah itu film atau serial yang dikenal (judul dalam bahasa apa pun bisa dikenali; **Wikidata** memverifikasinya hanya dengan ID IMDb dan tidak pernah menerima judul), dan **hanya jika cocok** mencari di basis data subtitle online (**OpenSubtitles, Subvault, Podnapisi, Xunlei**, ditambah **SubDL / SubSource** jika diatur). Judul video lokal atau pribadi yang tidak cocok tidak dikirim ke situs subtitle lain. Jika file sudah memiliki subtitle yang Anda perlukan, judulnya sama sekali tidak dikirim. Jika perlu terjemahan AI, teks subtitle hanya dikirim ke mesin AI pilihan Anda. Jika video masih belum bisa dikenali dan Anda telah mengatur mesin AI, judulnya akan dikirim ke mesin tersebut untuk mencari judul aslinya. Nama file video, nama file kamera, dan video berdurasi kurang dari 20 menit tidak pernah dikirim untuk keperluan ini.

2. **Video sudah punya subtitle utama & sekunder yang saya mau — apakah tetap mencari online atau memakai AI?**
   **Tidak (di mode Otomatis bawaan).** SubOverlay mengunduh trek teks yang ada langsung dari server, menyelaraskan trek sekunder dalam 400 milidetik, dan menampilkannya — **tanpa pencarian online, tanpa panggilan AI, nol token terpakai**.
   *Pilihan Prioritas Sumber:* **Cari Online Dulu** tetap mencari online dulu walau trek bawaan tersedia; **Terjemahan AI Dulu** memprioritaskan terjemahan AI jika ada trek teks bawaan, dan tetap mencari subtitle online jika tidak ada.

3. **Di mode Otomatis, apa yang terjadi jika subtitle tidak tersedia?**
   - **Subtitle utama kosong:** mencari dulu di sumber online — tanpa KEY: **OpenSubtitles**, **Subvault** (khusus serial), **Podnapisi**, dan **Xunlei**; KEY gratis opsional: **SubDL** dan **SubSource**. Jika subtitle sekunder dan mesin AI aktif, hasil online harus lolos penyelarasan **FFsubsync** (kepercayaan ≥ 0,65); jika gagal, beralih ke **terjemahan AI** dari trek teks bawaan.
   - **Utama ada, sekunder kosong:** memakai trek utama bawaan dan menerjemahkan subtitle sekunder dengan **AI**.
   - **Tidak ada trek teks sama sekali** (mis. hanya PGS gambar): mencari subtitle online langsung. Jika subtitle online yang ditemukan bukan dalam bahasa pilihanmu dan mesin AI sudah diatur, SubOverlay akan menerjemahkannya dengan **AI** (menggunakan token).
   - **Cache lokal yang dapat diatur & terjemahan prioritas saat melompat:** subtitle yang diunduh dan diterjemahkan disimpan secara lokal (bawaan **7 hari, 100 MB**; dapat diatur **1 hingga 90 hari atau jangan pernah hapus**, **50 MB hingga 2 GB**, plus **hapus sekali ketuk**) sehingga menonton ulang tidak menghabiskan token lagi; saat memajukan video, terjemahan langsung memprioritaskan dialog di sekitar posisi saat ini.
   - **Ingin subtitle lain?** Saat video diputar, buka **Sumber Subtitle › Video Saat Ini: Pilih / Cari Subtitle** untuk memilih sendiri atau mencari online.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 20 Mesin Terjemahan AI

Gunakan kunci API sendiri — atau hubungkan ke server lokal **Ollama / kompatibel OpenAI** di jaringan rumah (LAN) tanpa kunci API:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

Di TV, pindai kode QR lewat ponsel di Wi-Fi yang sama untuk menempelkan kunci dengan mudah; di ponsel & tablet, tempel langsung di aplikasi.

Jika AI tidak merespons, SubOverlay dapat beralih ke AI lain yang sudah kamu atur. Fitur ini nonaktif secara bawaan: aktifkan **Otomatis beralih ke AI lain saat tidak tersedia** di **AI API**. Teks subtitle juga akan dikirim ke AI tersebut dan mungkin dikenai biaya.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privasi & Keamanan Utama

- **Penyimpanan lokal terenkripsi:** semua kunci API dan token server dienkripsi lokal dengan **AndroidKeyStore AES-256-GCM** dan tidak pernah dikirim ke pihak ketiga.
- **Pengungkapan pencarian subtitle online:** saat mencari subtitle online, judul video (atau IMDb ID) dikirim ke situs subtitle di atas; mode **Pemutar Lain (Tanpa Login)** juga mengirim judul ke **Cinemeta** (basis data film/serial Stremio) dan hanya mencari ke situs subtitle jika cocok. **Wikidata** mungkin menerima ID IMDb untuk memastikan judul, dan judul yang masih belum dikenali mungkin dikirim ke mesin AI yang kamu atur. **Akun, kata sandi, dan API KEY kamu tidak pernah dikirim ke situs-situs ini.**
- **Halaman QR lokal saja:** halaman pendamping hanya aktif sementara di LAN rumah pada alamat acak sekali pakai dan langsung ditutup.
- **Super ringan (947 KB) & tanpa pustaka pihak ketiga:** APK Java murni (947 KB), mendukung **Android 9+ (Android TV / Google TV / Ponsel / Tablet)** & **Fire OS 7+**, open-source, tanpa iklan dan tanpa pelacak.

### 🌏 20 Bahasa Aplikasi, 46 Bahasa Subtitle

Antarmuka aplikasi dan halaman QR ponsel sepenuhnya tersedia dalam 20 bahasa:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, dan 한국어.

Anda dapat memilih dari 46 bahasa subtitle: 20 bahasa di atas, ditambah:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Pengaturan Awal (Tanpa Komputer)

SubOverlay memerlukan 3 izin untuk menampilkan subtitle tersinkron (**Tampilkan di atas aplikasi lain**, **Akses notifikasi**, **Akses penggunaan**), plus izin opsional **Instal aplikasi tidak dikenal** untuk pembaruan GitHub dalam aplikasi.

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 Ponsel & Tablet Android (Tanpa ADB)

Di ponsel dan tablet Android, semua izin dapat diaktifkan langsung di Pengaturan sistem tanpa Opsi Pengembang atau ADB:
1. Buka **SubOverlay › Izin & Pengaturan ADB** dan ketuk tiap izin untuk mengaktifkan **SubOverlay** (**Tampilkan di atas aplikasi lain**, **Akses notifikasi**, **Akses penggunaan**, dan opsional **Instal aplikasi tidak dikenal**).
2. *(Android 13+ instalasi APK manual)* Jika tombol nonaktif dengan pesan *"Setelan dibatasi"*, buka **Setelan Android › Aplikasi › SubOverlay › ⋮ (kanan atas) › Izinkan setelan yang dibatasi**, lalu kembali aktifkan.
3. *Tips:* di halaman yang sama, izinkan **Jalankan di Latar Belakang (Abaikan Pengoptimalan Baterai)** agar sistem tidak menutup SubOverlay saat menonton film panjang, dan sesuaikan tinggi/ukuran untuk mode lanskap.

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (Tanpa Komputer)

#### Langkah 1: Aktifkan Opsi Pengembang

Tekan **Beranda** di remote dan buka Pengaturan TV:
- **Fire TV:** Pengaturan › Fire TV Saya *(atau Perangkat & Perangkat Lunak)* › Tentang — klik nama perangkat **7 kali**.
- **Google TV / Android TV:** Setelan › Sistem › Tentang — tekan OK **7 kali** pada **Build OS Android TV**.

#### Langkah 2: Pilih metode di Izin & Pengaturan ADB

- **Koneksi langsung (Fire TV / Android TV)**
  1. Di Opsi Pengembang, aktifkan **Debugging ADB** atau **Debugging jaringan**.
  2. Di SubOverlay › **Izin & Pengaturan ADB**, pilih **Koneksi langsung (Fire TV / Android TV)**.
  3. Saat **Permintaan koneksi (VPN)** muncul, tekan **OK** (dipakai sekali secara lokal untuk TV ini saja lalu otomatis mati).
  4. Pada "**Izinkan debugging USB?**", centang **Selalu izinkan** lalu tekan **OK**.

- **Kode penyambungan (Google TV / Android 11+)**
  1. Di Opsi Pengembang, aktifkan **Debugging nirkabel**.
  2. Di SubOverlay › **Izin & Pengaturan ADB**, pilih **Kode penyambungan (Google TV / Android 11+)** lalu pindai QR dengan ponsel *(ketuk **Bantuan** di halaman ponsel untuk panduan langkah demi langkah)*.
  3. Buka **Debugging nirkabel › Sambungkan perangkat dengan kode penyambungan** di TV dan masukkan kode 6 digit di ponsel. Tidak perlu VPN.

*Bingung memilih?* Buka **Debugging nirkabel**: jika ada "**Sambungkan perangkat dengan kode penyambungan**", pilih **Kode penyambungan**; jika tidak, pilih **Koneksi langsung**.

## Cara Pasang

1. **Pasang APK:** unduh `SubOverlay.apk` dari halaman **Releases** repositori ini (di TV via **Downloader** atau `adb install`; di ponsel/tablet ketuk langsung file APK).
   - **Di TV:** buka **Downloader** lalu masukkan kode **8502416**.
2. **Buka SubOverlay**, pilih bahasa, berikan izin (langsung di Pengaturan pada ponsel/tablet, atau lewat **Koneksi langsung** / **Kode penyambungan** di TV), login ke platform media atau aktifkan **Pemutar Lain (Tanpa Login)**, dan atur mesin AI bila perlu.
3. **Putar video** di pemutar yang didukung — subtitle mengambang akan muncul otomatis.

Pembaruan berikutnya dapat diperiksa dan dipasang langsung di **Tentang › Pembaruan**.

<details>
<summary><b>Pengaturan otomatis gagal? Berikan izin lewat komputer</b></summary>

<br>

Ganti `192.168.1.50` dengan alamat IP TV-mu:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| Izin | Fungsi |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Menampilkan subtitle mengambang di atas pemutar media |
| Akses notifikasi (`CaptionService`) | Membaca jam sesi media aktif untuk sinkronisasi tanpa jeda (tidak pernah membaca notifikasi) |
| `GET_USAGE_STATS` | Mendeteksi saat pemutar berada di latar depan agar subtitle otomatis sembunyi di aplikasi lain |
| `REQUEST_INSTALL_PACKAGES` | Opsional — memungkinkan pemasangan rilis GitHub baru di **Tentang › Pembaruan** |
| `cmd deviceidle whitelist` | Opsional — menjaga SubOverlay tetap berjalan di latar belakang (tanpa pengoptimalan baterai) |

</details>

<details>
<summary><b>Bangun sendiri dari sumber</b></summary>

<br>

Membutuhkan **JDK 17+** dan **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# Kloning kennethlo321/suboverlay, lalu:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ Dukung SubOverlay

SubOverlay gratis, open-source, tanpa iklan dan tanpa pelacakan. Jika aplikasi ini membuat pengalaman nontonmu makin nyaman, secangkir kopi sangat membantu pengembangannya!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Aplikasi lain dari pembuat yang sama

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Layar utama bergaya kaca buram ala Apple TV untuk Android TV & Fire TV, tanpa iklan dan tanpa PC.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>Klien Bilibili untuk Android TV dengan gaya kaca bersih yang sama.</td>
</tr>
</table>

## Kredit dan lisensi

- **[Stickman](https://github.com/MohamedNofal/stickman)** oleh [MohamedNofal](https://github.com/MohamedNofal), MIT ([lisensi](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): klien ADB di perangkat, tumpukan TCP ruang pengguna, dan teknik VPN loopback untuk pengaturan tanpa komputer.
- **Logo**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>Tidak berafiliasi dengan Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon, atau Google. Semua merek dagang milik pemiliknya masing-masing.</sub>
</div>
