<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

### Subtitle mengambang ganda tanpa jeda untuk Android TV & Fire TV.

Subtitle dua bahasa, pencarian online dengan sinkronisasi FFsubsync, dan 14 mesin terjemahan AI — untuk Emby, Jellyfin, Kodi, Plex, dan Stremio.
Gratis, open-source, tanpa iklan, tanpa komputer.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · **Bahasa Indonesia** · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Tanpa Root` · `Tanpa Komputer` · `20 Bahasa`

</div>

## Mengapa SubOverlay

### 🎬 Subtitle mengambang ganda tanpa jeda

Mengikuti jam pemutaran langsung di **Emby, Jellyfin, Kodi, Plex, dan Stremio**.

- **Subtitle Utama & Sekunder** dalam 20 bahasa, tampil menyatu atau terpisah (atas & bawah).
- **6 ketinggian layar**, **4 ukuran font**, dan penyesuaian **offset waktu** instan lewat remote.
- **Tanpa pemborosan daya:** matikan **Subtitle Mengambang** untuk menghentikan seluruh layanan latar belakang.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Cara Kerja Subtitle (Masuk Platform, Pencarian Online & Token AI)

1. **Apakah harus masuk ke platform media?**
   **Ya.** Sesi media Android hanya menyediakan judul dan durasi video — bukan trek subtitle tertanam, ID IMDb, atau nomor episode. Masuk ke platform Anda (**Emby, Jellyfin, Kodi, Plex, atau Stremio**) memungkinkan SubOverlay membaca trek tertanam dan metadata akurat. Pemutar yang belum masuk akan diabaikan.

2. **Video sudah punya subtitle Utama & Sekunder yang saya mau — apakah tetap mencari online atau memakai AI?**
   **Tidak (pada mode Otomatis standar).** SubOverlay mengunduh trek teks dari server Anda, menyelaraskan subtitle sekunder dalam 400 ms, dan menampilkannya di posisi pilihan Anda — **tanpa pencarian online, tanpa AI, 0 token**.
   *Pengecualian:* jika Anda mengubah **Prioritas Sumber** ke **Pencarian Online Dulu**.

3. **Di mode Otomatis, bagaimana jika subtitle tidak tersedia?**
   - **Subtitle Utama tidak ada:** mencari di **OpenSubtitles** dan **Xunlei** lebih dulu. Jika Subtitle Sekunder + kunci AI aktif, hasil online wajib lulus penyelarasan **FFsubsync** (akurasi ≥ 0,65); jika gagal atau tidak ketemu, otomatis beralih ke **terjemahan AI** dari trek teks tertanam.
   - **Ada Utama, kurang Sekunder:** menggunakan trek Utama tertanam dan menerjemahkan Subtitle Sekunder dengan **AI**.
   - **Tidak ada trek teks sama sekali** (mis. hanya PGS gambar): langsung mencari subtitle online tanpa memanggil AI.
   - **Cache lokal 7 hari:** subtitle yang diunduh atau diterjemahkan AI disimpan di TV selama 7 hari agar pemutaran ulang tidak memakai token lagi.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 Mesin Terjemahan AI

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

Pindai kode QR dengan ponsel di Wi-Fi yang sama untuk menempel kunci API atau masuk ke platform.

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Privasi & Keamanan Utama

- **Enkripsi lokal:** semua kunci API dan token server dienkripsi di TV dengan **AndroidKeyStore AES-256-GCM** dan tidak pernah diunggah ke server pihak ketiga.
- **Halaman QR khusus LAN:** hanya aktif sementara di jaringan lokal dengan jalur acak sekali pakai.
- **Super ringan (~487 KB) & tanpa pustaka pihak ketiga:** APK Java murni ~487 KB untuk Android 9+ (Android TV / Google TV) & Fire OS 7+, open-source, tanpa iklan atau pelacak.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Pengaturan Awal (Tanpa Komputer)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Langkah 1: Aktifkan Opsi developer
- **Fire TV:** Pengaturan › My Fire TV *(atau Device & Software)* › Tentang — klik nama perangkat **7 kali**.
- **Google TV / Android TV:** Pengaturan › Sistem › Tentang — tekan OK **7 kali** pada **Build OS Android TV**.

### Langkah 2: Pilih metode di Izin & Pengaturan ADB
- **Koneksi langsung (Fire TV / Android TV):** aktifkan **Debugging ADB** / **Debugging jaringan**, pilih **Koneksi langsung (Fire TV / Android TV)**, tekan **OK** pada permintaan VPN lokal sekali pakai, lalu centang **Selalu izinkan** & **OK** pada dialog debugging USB.
- **Kode penyambungan (Google TV / Android 11+):** aktifkan **Debugging nirkabel**, pilih **Kode penyambungan (Google TV / Android 11+)**, pindai QR dengan ponsel *(ketuk **Bantuan** di halaman ponsel untuk panduan lengkap)*, lalu masukkan kode 6 digit dari TV. Tanpa VPN.

## Cara Pasang

1. Unduh `SubOverlay.apk` dari halaman **Releases** repositori ini lalu pasang di TV Anda.
2. Buka **SubOverlay**, pilih bahasa, berikan izin via **Koneksi langsung** atau **Kode penyambungan**, masuk ke platform media, dan tambahkan kunci AI jika perlu.
3. Putar video di Emby, Jellyfin, Kodi, Plex, atau Stremio.

<details>
<summary><b>Berikan izin lewat komputer (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Dukung SubOverlay

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Karya lain penulis

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Nuansa Apple TV di Android TV / Fire TV Anda.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> adalah klien bilibili untuk Android TV dari pembuat yang sama, dengan gaya kaca yang sama, pemutaran lebih stabil, dan pemeriksaan pembaruan harian.</td>
</tr>
</table>

## Kredit & Lisensi

- **[Stickman](https://github.com/MohamedNofal/stickman)** oleh [MohamedNofal](https://github.com/MohamedNofal), MIT ([lisensi](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
