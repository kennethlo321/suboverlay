<div align="center">

<img src="../banner.webp" alt="แบนเนอร์ SubOverlay" width="360">

# SubOverlay

### ผู้ช่วยซับไตเติลลอยสองภาษาแบบไร้ดีเลย์สำหรับ Android TV และ Fire TV

รองรับ Emby, Jellyfin, Kodi, Plex และ Stremio — ผสานการค้นหาซับไตเติลออนไลน์ (จัดเวลาอัตโนมัติด้วย FFsubsync) กับ 14 เอ็นจิ้นแปลภาษา AI
ฟรี โอเพนซอร์ส ไม่มีโฆษณา ตั้งค่าได้โดยไม่ต้องใช้คอมพิวเตอร์

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · **ไทย** · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `ไม่ต้อง Root` · `ไม่ต้องใช้คอมพิวเตอร์` · `20 ภาษา`

</div>

## ทำไมต้อง SubOverlay

### 🎬 ซับไตเติลลอยสองภาษาแบบไร้ดีเลย์

ซิงก์ตามนาฬิกาการเล่นของระบบแบบเรียลไทม์ ใช้งานได้กับ **Emby, Jellyfin, Kodi, Plex และ Stremio**

- **ซับหลักและซับรอง** รองรับ 20 ภาษา แสดงซ้อนกันหรือแยกไว้ด้านบนและด้านล่างของหน้าจอได้อิสระ
- **ปรับความสูงได้ 6 ระดับ**, **ขนาดตัวอักษร 4 ขนาด** และปรับ **ดีเลย์เวลาซับไตเติล** ได้ทันทีจากรีโมต
- **ไม่เปลืองทรัพยากร**: เมื่อปิดสวิตช์ "ซับไตเติลลอย" บริการพื้นหลังทั้งหมดจะหยุดทำงานทันที ไม่กินหน่วยความจำหรือซีพียูของทีวี

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 หลักการทำงานของซับไตเติล (การเข้าสู่ระบบแพลตฟอร์ม ค้นหาออนไลน์ และ AI Token)

ขั้นตอนการดึงและแปลซับไตเติลถูกออกแบบให้โปร่งใสและประหยัด Token:

1. **ถ้าไม่เข้าสู่ระบบแพลตฟอร์มสื่อ จะมีซับไตเติลขึ้นไหม?**
   **ไม่ขึ้น** ข้อมูลการเล่นจากระบบ Android ส่งให้เพียงชื่อเรื่องและระยะเวลาเท่านั้น ไม่มีแทร็กซับไตเติลในไฟล์ รหัส IMDb หรือเลขซีซัน/ตอน เมื่อเข้าสู่ระบบแพลตฟอร์มที่คุณใช้ (**Emby, Jellyfin, Kodi, Plex หรือ Stremio**) แล้ว SubOverlay จึงจะอ่านแทร็กซับและข้อมูลเรื่องได้อย่างแม่นยำ แอปที่ไม่ได้เข้าสู่ระบบจะถูกข้าม

2. **หากวิดีโอมีซับหลักและซับรองที่ต้องการอยู่แล้ว แอปจะยังค้นหาออนไลน์หรือใช้ AI ไหม?**
   **ไม่ (ในโหมด "อัตโนมัติ" ค่าเริ่มต้น)** SubOverlay จะดึงแทร็กซับข้อความที่มีอยู่จากเซิร์ฟเวอร์ของคุณโดยตรง จัดซิงก์ภายใน 400ms และแสดงในตำแหน่งที่คุณตั้งไว้ — **ไม่ค้นหาออนไลน์ ไม่เรียก AI ไม่เสีย Token แม้แต่หน่วยเดียว** (หากเลือกภาษาจีนตัวเต็มแต่เซิร์ฟเวอร์มีเฉพาะจีนตัวย่อ ระบบจะแปลงให้ฟรีบนเครื่องทีวีทันที)
   *ข้อยกเว้น*: หากคุณเปลี่ยน "ลำดับแหล่งซับ" เป็น "ค้นหาออนไลน์ก่อน" แอปจะค้นหาออนไลน์ก่อนแม้ไฟล์จะมีซับฝังอยู่แล้ว

3. **ในโหมด "อัตโนมัติ" หากขาดซับไตเติล ระบบจะจัดการอย่างไร?**
   - **ขาดซับหลัก**: ค้นหาจาก **OpenSubtitles** และ **Xunlei** ก่อน หากเปิดซับรองพร้อมกันและใส่ AI API Key ไว้ ผลลัพธ์ออนไลน์ต้องผ่านการปรับเวลา **FFsubsync** (ความเชื่อมั่น ≥ 0.65) จึงจะนำมาใช้เพื่อไม่ให้ซับสองภาษาเหลื่อมกัน หากไม่พบหรือจัดเวลาไม่ผ่าน จึงจะสลับไปใช้ **AI แปล** จากแทร็กซับข้อความเดิมของวิดีโอ
   - **มีซับหลักแต่ขาดซับรอง**: ใช้ซับหลักเดิมจากเซิร์ฟเวอร์ และส่งให้ **AI แปล** เพื่อสร้างซับรองโดยตรง
   - **วิดีโอไม่มีแทร็กซับข้อความเลย** (เช่น มีเฉพาะซับภาพ PGS หรือไม่มีซับเลย): ค้นหาออนไลน์อย่างเดียว และไม่เรียก AI เนื่องจากไม่มีต้นฉบับข้อความให้แปล
   - **แคชบนเครื่อง 7 วัน**: ซับไตเติลที่ดาวน์โหลดและแปลด้วย AI จะถูกเก็บแคชไว้บนทีวี 7 วัน ดูซ้ำหรือดูต่อจะไม่เสีย Token ซ้ำ

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 รองรับ 14 เอ็นจิ้นแปลภาษา AI

ใช้ API Key ของคุณเองและสลับผู้ให้บริการได้ตามต้องการ:
**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

สแกน QR Code บนหน้าจอทีวีด้วยมือถือใน Wi-Fi เดียวกันเพื่อวาง API Key หรือเข้าสู่ระบบแพลตฟอร์มได้ง่ายๆ ไม่ต้องกดพิมพ์ผ่านรีโมตทีวี

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 ความเป็นส่วนตัวและความปลอดภัยต้องมาก่อน

- **เข้ารหัสระดับฮาร์ดแวร์บนเครื่อง**: AI API Key และโทเค็นแพลตฟอร์มทั้งหมดถูกเข้ารหัสด้วย **AndroidKeyStore AES-256-GCM** และเก็บไว้บนทีวีของคุณเท่านั้น ไม่เคยส่งไปยังเซิร์ฟเวอร์ภายนอก
- **หน้า QR ภายในเครือข่ายบ้านเท่านั้น**: หน้าช่วยกรอกบนมือถือจะเปิดเฉพาะตอนแสดง QR Code ผ่านลิงก์สุ่มแบบใช้ครั้งเดียวใน LAN และปิดทันทีเมื่อเสร็จสิ้น
- **เบาพิเศษ (~487 KB) และไม่มีไลบรารีภายนอกแฝง**: ไฟล์ APK ภาษา Java ล้วนขนาดเพียง ~487 KB สำหรับ Android 9+ (Android TV / Google TV) และ Fire OS 7+ โอเพนซอร์ส ไม่มีโฆษณา ไม่มีการติดตามหรือเก็บสถิติ

### 🌏 รองรับครบ 20 ภาษา

ทั้งหน้าจอทีวีและหน้า QR ช่วยตั้งค่าบนมือถือรองรับครบ 20 ภาษา:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, 한국어.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 การตั้งค่าครั้งแรก (ไม่ต้องใช้คอมพิวเตอร์)

SubOverlay ต้องการสิทธิ์ระบบ 3 รายการเพื่อแสดงซับไตเติลแบบซิงก์ทับหน้าจอเครื่องเล่น (**แสดงทับแอปอื่น**, **การเข้าถึงการแจ้งเตือน**, **การเข้าถึงข้อมูลการใช้งาน**) และสิทธิ์เสริม **ติดตั้งแอปที่ไม่รู้จัก** สำหรับอัปเดตเวอร์ชันใหม่จาก GitHub ภายในแอป ทำทุกขั้นตอนได้บนทีวีโดยไม่ต้องใช้คอมพิวเตอร์

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### ขั้นตอนที่ 1: เปิด "ตัวเลือกสำหรับนักพัฒนา" (Developer options)

กดปุ่มโฮมบนรีโมตแล้วเข้าสู่การตั้งค่าทีวี:
- **Fire TV**: การตั้งค่า › My Fire TV (หรือ อุปกรณ์และซอฟต์แวร์) › เกี่ยวกับ › กดปุ่ม OK ที่ชื่ออุปกรณ์ **7 ครั้ง**
- **Google TV / Android TV**: การตั้งค่า › ระบบ › เกี่ยวกับ › กดปุ่ม OK ที่ **หมายเลขบิลด์ Android TV OS** **7 ครั้ง**

### ขั้นตอนที่ 2: เลือกวิธีในเมนู "สิทธิ์และการตั้งค่า ADB"

- **เชื่อมต่อโดยตรง (Fire TV / Android TV)**
  1. เปิด **การดีบัก ADB** หรือ **การดีบักผ่านเครือข่าย** ในตัวเลือกสำหรับนักพัฒนา
  2. เข้า SubOverlay › **สิทธิ์และการตั้งค่า ADB** แล้วเลือก **เชื่อมต่อโดยตรง (Fire TV / Android TV)**
  3. เมื่อมีหน้าต่าง **คำขอการเชื่อมต่อ (VPN)** กด **ตกลง** (ใช้เพียงครั้งเดียว เชื่อมต่อเฉพาะทีวีเครื่องนี้ และปิดอัตโนมัติทันทีที่ให้สิทธิ์เสร็จ)
  4. เมื่อขึ้น **"อนุญาตการดีบัก USB หรือไม่?"** ให้ติ๊ก **อนุญาตเสมอ** แล้วกด **ตกลง**

- **รหัสจับคู่ (Google TV / Android 11+)**
  1. เปิด **การดีบักไร้สาย** ในตัวเลือกสำหรับนักพัฒนา
  2. เข้า SubOverlay › **สิทธิ์และการตั้งค่า ADB** เลือก **รหัสจับคู่ (Google TV / Android 11+)** แล้วใช้มือถือสแกน QR Code (มีปุ่ม **ช่วยเหลือ** มุมขวาบนของหน้ามือถือพร้อมขั้นตอนอย่างละเอียด)
  3. บนทีวีไปที่ **การดีบักไร้สาย › จับคู่อุปกรณ์ด้วยรหัสจับคู่** แล้วกรอกรหัส 6 หลักบนมือถือ ระบบจะให้สิทธิ์อัตโนมัติโดยไม่ต้องใช้ VPN

*ไม่แน่ใจว่าควรเลือกแบบไหน?* เปิด **การดีบักไร้สาย**: ถ้าเห็นเมนู **"จับคู่อุปกรณ์ด้วยรหัสจับคู่"** ให้เลือก **รหัสจับคู่** แต่ถ้าไม่มีให้เลือก **เชื่อมต่อโดยตรง**

## การติดตั้ง

1. **ดาวน์โหลดและติดตั้ง APK**: ดาวน์โหลด `SubOverlay.apk` จากหน้า **Releases** ของรีโพซิทอรีนี้ (หรือติดตั้งผ่าน **Downloader** บนทีวี / `adb install`)
2. **เปิด SubOverlay**: เลือกภาษา ให้สิทธิ์ผ่าน **เชื่อมต่อโดยตรง** หรือ **รหัสจับคู่** เข้าสู่ระบบแพลตฟอร์มสื่อ และใส่ AI API Key ตามต้องการ
3. **เริ่มรับชม**: เปิดวิดีโอใน Emby, Jellyfin, Kodi, Plex หรือ Stremio ซับไตเติลลอยจะปรากฏขึ้นอัตโนมัติ

เวอร์ชันถัดไปสามารถตรวจสอบและติดตั้งได้ในคลิกเดียวที่ **เกี่ยวกับ › อัปเดต** บนทีวี

<details>
<summary><b>การให้สิทธิ์อัตโนมัติไม่สำเร็จ? ให้สิทธิ์ผ่านคอมพิวเตอร์</b></summary>

<br>

เปลี่ยน `192.168.1.50` เป็น IP ของทีวีคุณ:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

| สิทธิ์ | วัตถุประสงค์ |
|---|---|
| `SYSTEM_ALERT_WINDOW` | แสดงซับไตเติลลอยทับหน้าจอเครื่องเล่นวิดีโอ |
| การเข้าถึงการแจ้งเตือน (`CaptionService`) | อ่านนาฬิกาการเล่นของระบบเพื่อซิงก์แบบไร้ดีเลย์ (ไม่อ่านข้อความการแจ้งเตือน) |
| `GET_USAGE_STATS` | ตรวจจับว่าเครื่องเล่นอยู่หน้าหลักหรือไม่ และซ่อนซับเมื่อออกจากวิดีโอ |
| `REQUEST_INSTALL_PACKAGES` | เสริม — ให้เมนู เกี่ยวกับ › อัปเดต ติดตั้งไฟล์ APK รุ่นใหม่จาก GitHub ได้โดยตรง |

</details>

<details>
<summary><b>การคอมไพล์จากซอร์สโค้ด</b></summary>

<br>

ต้องมี **JDK 17+** และ **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# หลังจากโคลน kennethlo321/suboverlay:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ สนับสนุน SubOverlay

SubOverlay ใช้งานฟรี โอเพนซอร์ส ไม่มีโฆษณา และไม่ติดตามข้อมูล หากแอปนี้ช่วยให้การดูหนังในห้องนั่งเล่นสะดวกขึ้น สามารถเลี้ยงกาแฟเพื่อสนับสนุนการพัฒนาต่อได้ครับ!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## ผลงานอื่นจากผู้พัฒนาเดียวกัน

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>ลอนเชอร์สไตล์กระจกฝ้าแบบ Apple TV สำหรับ Android TV / Fire TV ไม่มีโฆษณา ไม่ต้องใช้คอมพิวเตอร์</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>แอป Bilibili สำหรับ Android TV ในดีไซน์กระจกเดียวกัน</td>
</tr>
</table>

## กิตติกรรมประกาศและสัญญาอนุญาต

- **[Stickman](https://github.com/MohamedNofal/stickman)** (โดย [MohamedNofal](https://github.com/MohamedNofal)), สัญญาอนุญาต MIT ([ดูสัญญาอนุญาต](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): ไคลเอนต์ ADB ในเครื่อง, สแตก TCP และ loopback VPN สำหรับตั้งค่าโดยไม่ต้องใช้คอมพิวเตอร์

<div align="center">
<br>
<sub>ไม่มีส่วนเกี่ยวข้องกับ Emby, Jellyfin, Kodi, Plex, Stremio, Amazon หรือ Google เครื่องหมายการค้าทั้งหมดเป็นทรัพย์สินของเจ้าของที่เกี่ยวข้อง</sub>
</div>
