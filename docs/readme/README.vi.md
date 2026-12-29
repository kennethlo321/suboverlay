<div align="center">

<img src="../banner.webp" alt="Banner SubOverlay" width="360">

# SubOverlay

### Phụ đề nổi song ngữ không độ trễ cho Android TV & Fire TV.

Phụ đề 2 ngôn ngữ, tìm kiếm trực tuyến với đồng bộ FFsubsync và 14 công cụ dịch AI — cho Emby, Jellyfin, Kodi, Plex và Stremio.
Miễn phí, mã nguồn mở, không quảng cáo, không cần máy tính.

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · **Tiếng Việt** · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `Không cần Root` · `Không cần máy tính` · `20 ngôn ngữ`

</div>

## Vì sao chọn SubOverlay

### 🎬 Phụ đề nổi song ngữ không độ trễ

Bám sát đồng hồ phát trực tiếp trên **Emby, Jellyfin, Kodi, Plex và Stremio**.

- **Phụ đề chính & phụ** hỗ trợ 20 ngôn ngữ — hiển thị gộp hoặc tách riêng trên/dưới.
- **6 mức chiều cao**, **4 cỡ chữ** và chỉnh **độ lệch thời gian** tức thì bằng điều khiển.
- **Không lãng phí tài nguyên:** tắt **Phụ đề nổi** sẽ dừng hoàn toàn mọi tiến trình nền.

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 Nguyên lý hoạt động (Đăng nhập nền tảng, Tìm trực tuyến & AI Token)

1. **Không đăng nhập nền tảng có hiện phụ đề không?**
   **Không.** Phiên phát của Android chỉ cung cấp tên phim và thời lượng — không có danh sách phụ đề nhúng, IMDb ID hay số tập. Đăng nhập **Emby, Jellyfin, Kodi, Plex hoặc Stremio** giúp ứng dụng đọc phụ đề nhúng và dữ liệu phim chính xác. Trình phát chưa đăng nhập sẽ bị bỏ qua.

2. **Phim đã có sẵn phụ đề chính & phụ tôi muốn — có tìm online hay gọi AI không?**
   **Không (ở chế độ Tự động mặc định).** Ứng dụng tải thẳng phụ đề văn bản từ máy chủ, khớp phụ đề phụ trong 400 ms và hiển thị — **không tìm online, không dùng AI, 0 token**.
   *Ngoại lệ:* nếu bạn tự chuyển **Ưu tiên nguồn** sang **Ưu tiên tìm trực tuyến**.

3. **Ở chế độ Tự động, khi thiếu phụ đề thì sao?**
   - **Thiếu phụ đề chính:** tìm trước trên **OpenSubtitles** và **Xunlei**. Nếu bật cả phụ đề phụ + khóa AI, kết quả online phải đạt đồng bộ **FFsubsync** (độ tin cậy ≥ 0,65); nếu không tìm thấy hoặc lệch nhịp, tự động chuyển sang **dịch AI** từ phụ đề văn bản có sẵn.
   - **Có chính, thiếu phụ:** dùng phụ đề chính sẵn có và dịch phụ đề phụ bằng **AI**.
   - **Không có phụ đề văn bản nào** (vd. chỉ có PGS hình ảnh): tìm trực tuyến thẳng, không gọi AI.
   - **Bộ nhớ đệm 7 ngày:** phụ đề tải về và dịch AI được lưu trên TV 7 ngày, xem lại không tốn thêm token.

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 công cụ dịch AI

**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 Riêng tư & Bảo mật

- **Mã hóa trên TV:** mọi khóa API và token được mã hóa cục bộ bằng **AndroidKeyStore AES-256-GCM**.
- **Trang QR chỉ trong mạng LAN:** chỉ mở tạm trên đường dẫn ngẫu nhiên thuộc Wi-Fi gia đình.
- **Siêu nhẹ (~487 KB) & không thư viện bên thứ ba:** APK Java thuần chỉ ~487 KB cho Android 9+ (Android TV / Google TV) & Fire OS 7+, mã nguồn mở, không quảng cáo hay theo dõi.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 Thiết lập lần đầu (không cần máy tính)

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### Bước 1: Bật Tùy chọn cho nhà phát triển
- **Fire TV:** Cài đặt › My Fire TV › Giới thiệu — nhấn **7 lần** vào tên thiết bị.
- **Google TV / Android TV:** Cài đặt › Hệ thống › Giới thiệu — nhấn OK **7 lần** vào **Bản dựng HĐH Android TV**.

### Bước 2: Chọn cách trong Quyền & ADB
- **Kết nối trực tiếp (Fire TV / Android TV):** bật **Gỡ lỗi ADB** / **Gỡ lỗi mạng**, chọn **Kết nối trực tiếp (Fire TV / Android TV)**, chấp nhận VPN cục bộ dùng một lần và tích **Luôn cho phép** gỡ lỗi USB.
- **Mã ghép nối (Google TV / Android 11+):** bật **Gỡ lỗi không dây**, chọn **Mã ghép nối (Google TV / Android 11+)**, quét QR bằng điện thoại *(có sẵn nút **Trợ giúp**)* và nhập mã 6 chữ số. Không cần VPN.

## Cài đặt

1. Tải `SubOverlay.apk` tại trang **Releases** của kho này và cài lên TV.
2. Mở **SubOverlay**, chọn ngôn ngữ, cấp quyền và đăng nhập nền tảng phim của bạn.

<details>
<summary><b>Cấp quyền từ máy tính (ADB)</b></summary>

<br>

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

</details>

## ☕ Ủng hộ

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## Ứng dụng khác cùng tác giả

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Cảm giác Apple TV trên Android TV / Fire TV của bạn.</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a> là ứng dụng xem bilibili cho Android TV của cùng tác giả, cùng phong cách kính, phát ổn định hơn và kiểm tra cập nhật hằng ngày.</td>
</tr>
</table>

## Ghi công & Giấy phép

- **[Stickman](https://github.com/MohamedNofal/stickman)** của [MohamedNofal](https://github.com/MohamedNofal), MIT ([giấy phép](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)).
