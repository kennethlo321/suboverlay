https://github.com/user-attachments/assets/038359ec-b3d2-46fd-8ff0-39cdf5e86f01

<div align="center">

<img src="../banner.webp" alt="แบนเนอร์ SubOverlay" width="360">

# SubOverlay

**You pick the movie. We'll handle the subtitles.**

### ซับไตเติลลอยสองภาษาไร้ดีเลย์สำหรับ Android TV, Fire TV, มือถือ และแท็บเล็ต Android

ซับไตเติลสองภาษา ค้นหาออนไลน์พร้อมซิงก์ FFsubsync และเอ็นจินแปล AI 20 ตัว — รองรับ 41 โปรแกรมเล่น (Emby, Jellyfin, Kodi, Plex, Silo, Stremio, แอปเสริม 19 ตัว และโปรแกรมเล่นแบบไม่ต้องลงชื่อเข้าใช้ 16 ตัว)
ฟรี โอเพนซอร์ส ไม่มีโฆษณา ไม่ต้องใช้คอมพิวเตอร์

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · [हिन्दी](README.hi.md) · **ไทย** · [日本語](README.ja.md) · [한국어](README.ko.md)

`947 KB` · `Android 9+ (TV / Google TV / มือถือ / แท็บเล็ต)` · `Fire OS 7+` · `ไม่ต้องรูท` · `ไม่ต้องใช้คอม` · `ซับไตเติล 46 ภาษา`

</div>

## หลักการทำงาน

ในโหมดเริ่มต้น **อัตโนมัติ** SubOverlay จะหาซับไตเติลตามลำดับนี้:

1. **ซับที่มีอยู่แล้วในวิดีโอ** ถ้ามีภาษาที่ต้องการ SubOverlay จะแสดงทันที ไม่ค้นหาออนไลน์และไม่ใช้ AI
2. **ค้นหาออนไลน์** ถ้าไม่มีภาษาที่ต้องการ SubOverlay จะค้นหาจากเว็บซับไตเติล
3. **แปลด้วย AI** ถ้าไม่พบซับที่เหมาะสมทางออนไลน์ AI ที่คุณตั้งค่าไว้จะแปลซับที่มากับวิดีโอ

- **ตรงกับวิดีโอ:** ซับแสดงเป็นเลเยอร์แยกเหนือเครื่องเล่นและตามตำแหน่งการเล่น จึงยังตรงกันเมื่อหยุดชั่วคราวหรือกรอข้าม โดยไม่แก้ไขวิดีโอของคุณ
- **เวลา:** ซับออนไลน์จะถูกเทียบกับซับในวิดีโอ แล้วเลื่อนเวลาให้ตรงกัน
- **การแปลด้วย AI:** เริ่มจากประโยคที่อยู่บนหน้าจอแล้วแปลต่อไปข้างหน้า ประโยคที่แปลแล้วจะเก็บไว้ในเครื่อง ดูซ้ำจึงไม่ต้องใช้ AI อีก
- **ภาษาที่สอง:** ถ้าไม่มีในวิดีโอ AI จะแปลให้โดยตรง

## ทำไมต้อง SubOverlay

### 🎬 ซับไตเติลลอยสองภาษาแบบไร้ดีเลย์ (รองรับ 41 โปรแกรมเล่น)

ติดตามเวลาการเล่นแบบเรียลไทม์ทั้งบน **Android TV, Fire TV, มือถือ และแท็บเล็ต Android**:

- **6 แพลตฟอร์มเซิร์ฟเวอร์หลัก:** Emby, Jellyfin, Kodi, Plex, Silo, Stremio
- **19 แอปไคลเอนต์เสริม:** Streamyfin, Plezy, Findroid, Wholphin, Fladder, Moonfin, DUNE, Litefin, AFinity, Navigator, OpalPlayer, VoidTV, JellyCine, Swiftly, Jellybeam, JellyPlay, Zerk-Play, Serenity, Maven's Kodi ไม่พบแอปของคุณในรายการ? ลงชื่อเข้าใช้แพลตฟอร์ม แล้วเพิ่มแอปได้ที่ **แอปอื่น ๆ**
- **16 แอปเล่นวิดีโออื่น (ไม่ต้องล็อกอิน) + เลือกแอปเองได้:** Nuvio, Next Player, VLC, mpv, Just Player, mpvKt, Kazumi, AnymeX, Dartotsu, mpvEx, mpvRx, REX-Player, Shiru, Only Player, LocalViewer, mpvium พร้อม **+ เลือกแอปอื่นที่ติดตั้งไว้** สำหรับแอปเล่นวิดีโอใดก็ได้ในเครื่อง
- **ซับหลักและซับรอง** 46 ภาษา แสดงรวมกันหรือแยกบน-ล่าง ปรับได้ **6 ระดับความสูง**, **ขนาดตั้งแต่ 50% ถึง 200%**, **12 สี** และปรับ**เลื่อนเวลาซับ**ได้ทันที
- **ซับจากไฟล์ของคุณเอง:** อ่านซับข้อความในไฟล์ **MKV, WebM, MP4, M4V, MOV** และไฟล์ **SRT, ASS, SSA, VTT** ที่อยู่ข้างวิดีโอ ทั้งในอุปกรณ์และไดรฟ์ USB ใช้ได้กับโปรแกรมเล่นแบบไม่ต้องลงชื่อเข้าใช้ และปิดไว้ตามค่าเริ่มต้น: เปิดได้ที่ **แพลตฟอร์ม › เครื่องเล่นอื่น** แล้วอนุญาตให้เข้าถึงไฟล์
- **ซับไตเติลโหมด Picture-in-Picture (PiP) บนโทรศัพท์และแท็บเล็ต:** ซับไตเติลลอยยังคงแสดงซิงก์ต่อเนื่องเมื่อย่อโปรแกรมเล่นเป็นหน้าต่างเล็ก PiP
- **ไม่เปลืองทรัพยากร:** ปิดสวิตช์ **ซับไตเติลลอย** แล้วบริการพื้นหลังทั้งหมดจะหยุดทำงานทันที

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/10_other_players.png" alt="Other players that need no sign-in: Nuvio, Next Player, VLC, mpv and more" width="400"></p>

<p align="center"><img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"> <img src="../screenshots/06_secondary_subtitle.png" alt="Secondary subtitle settings with both languages in the preview" width="400"></p>

### 🧠 หลักการทำงานของซับไตเติล (ล็อกอิน vs ไม่ต้องล็อกอิน, ค้นหาออนไลน์ และโทเค็น AI)

ออกแบบมาให้โปร่งใสและประหยัดโทเค็น AI ที่สุด:

1. **จำเป็นต้องล็อกอินเซิร์ฟเวอร์มีเดียไหม?**
   **ไม่จำเป็นเสมอไป** SubOverlay รองรับ 2 โหมด:
   - **โหมด Media Server API** (**Emby, Jellyfin, Kodi, Plex, Silo, Stremio** และแอปเสริม 19 ตัว): การล็อกอินช่วยให้อ่านซับข้อความที่ฝังในไฟล์, IMDb ID และซีซัน/ตอนที่แม่นยำ ใช้ได้ทั้งซับฝังที่ไม่เสียโทเค็นและการแปล AI สำหรับ Kodi บนอุปกรณ์เครื่องเดียวกัน ไม่ต้องกรอกที่อยู่หรือรหัสผ่าน เพียงเปิด Kodi แล้วกด **เชื่อมต่อ** ใน SubOverlay
   - **โหมดเครื่องเล่นอื่น (ไม่ต้องเข้าสู่ระบบ)** (VLC, mpv, Next Player, Nuvio ฯลฯ หรือแอปใดก็ได้ที่เลือก): ไม่ต้องลงชื่อเข้าใช้เซิร์ฟเวอร์ — SubOverlay จะส่งชื่อเรื่องที่กำลังเล่นไปตรวจสอบกับ **Cinemeta** ว่าเป็นภาพยนตร์หรือซีรีส์ที่รู้จักหรือไม่ (รองรับชื่อเรื่องทุกภาษา โดย **Wikidata** ใช้เพียง IMDb ID ในการตรวจสอบและจะไม่ได้รับชื่อเรื่อง) และ**ค้นหาเฉพาะเมื่อพบเรื่องที่ตรงกันเท่านั้น**ในเว็บซับออนไลน์ (**OpenSubtitles, Subvault, Podnapisi, Xunlei** รวมถึง **SubDL / SubSource** หากตั้งค่าไว้) ชื่อวิดีโอในเครื่องหรือวิดีโอส่วนตัวที่ไม่ตรงกันจะไม่ถูกส่งไปยังเว็บซับอื่น หากไฟล์มีซับที่คุณต้องการอยู่แล้ว ชื่อเรื่องจะไม่ถูกส่งเลย หากต้องใช้การแปลด้วย AI ข้อความซับจะถูกส่งไปยัง AI ที่คุณเลือกเท่านั้น หากยังระบุวิดีโอไม่ได้และคุณได้ตั้งค่าเอ็นจิน AI ไว้ ชื่อเรื่องจะถูกส่งไปยังเอ็นจินดังกล่าวเพื่อค้นหาชื่อเรื่องต้นฉบับ ทั้งนี้ ชื่อไฟล์วิดีโอ ชื่อไฟล์จากกล้อง และวิดีโอที่ยาวไม่ถึง 20 นาทีจะไม่ถูกส่งไปด้วยเหตุผลนี้

2. **ถ้าวิดีโอมีซับหลักและซับรองที่ต้องการอยู่แล้ว จะค้นหาออนไลน์หรือเรียก AI ไหม?**
   **ไม่ (ในโหมดอัตโนมัติเริ่มต้น)** SubOverlay ดึงซับข้อความที่มีอยู่จากเซิร์ฟเวอร์โดยตรง จัดเวลาซับรองภายใน 400 มิลลิวินาที แล้วแสดงผล — **ไม่ค้นหาออนไลน์ ไม่เรียก AI ไม่เสียโทเค็น**
   *ตัวเลือกลำดับความสำคัญของแหล่งซับ:* **ค้นหาออนไลน์ก่อน** จะค้นหาออนไลน์ก่อนแม้มีแทร็กฝังอยู่แล้ว ส่วน **แปลด้วย AI ก่อน** จะให้ความสำคัญกับการแปลด้วย AI เมื่อมีซับข้อความฝังอยู่ และหากไม่มีจะยังคงค้นหาซับออนไลน์ให้

3. **ในโหมดอัตโนมัติ หากขาดซับไตเติลจะทำอย่างไร?**
   - **ไม่มีซับหลัก:** ค้นหาจากแหล่งออนไลน์ก่อน — ไม่ต้องใช้ KEY: **OpenSubtitles**, **Subvault** (เฉพาะซีรีส์), **Podnapisi** และ **Xunlei**; ใช้ KEY ฟรีแบบเลือกได้: **SubDL** และ **SubSource** หากเปิดซับรองและตั้งค่า AI ไว้ ผลลัพธ์ออนไลน์ต้องผ่านการเทียบเวลา **FFsubsync** (ความเชื่อมั่น ≥ 0.65) มิฉะนั้นจะใช้ **AI แปล** จากแทร็กข้อความที่ฝังอยู่ในวิดีโอ
   - **มีซับหลัก แต่ขาดซับรอง:** ใช้ซับหลักที่ฝังไว้ และให้ **AI แปล** ซับรอง
   - **ไม่มีแทร็กข้อความฝังอยู่เลย** (เช่น มีเฉพาะซับภาพ PGS ): ค้นหาซับออนไลน์โดยตรง หากซับออนไลน์ที่พบไม่ใช่ภาษาที่คุณเลือกและมีการตั้งค่า AI ไว้ SubOverlay จะแปลด้วย **AI** (และใช้โทเค็น)
   - **แคชในเครื่องที่ปรับตั้งได้และการแปลลำดับแรกเมื่อกรอข้าม:** ซับที่ดาวน์โหลดและแปลด้วย AI จะเก็บไว้ในเครื่อง (ค่าเริ่มต้น **7 วัน, 100 MB** ปรับได้ **1 ถึง 90 วันหรือไม่ลบเลย**, ขนาด **50 MB ถึง 2 GB** พร้อม**ล้างแคชในแตะเดียว**) เพื่อไม่ให้เสียโทเค็นซ้ำเมื่อดูใหม่ และเมื่อกรอไปข้างหน้าจะเร่งแปลบทพูดรอบตำแหน่งปัจจุบันทันที
   - **อยากได้ซับอื่น?** ขณะเล่นวิดีโอ ให้เปิด **แหล่งซับไตเติล › วิดีโอปัจจุบัน: เลือก / ค้นหาซับไตเติล** เพื่อเลือกเองหรือค้นหาออนไลน์

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Silo, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 รองรับ 20 เอ็นจินแปลภาษา AI

นำ API Key ของคุณมาใช้ได้อิสระ หรือเชื่อมต่อเซิร์ฟเวอร์ **Ollama / OpenAI-compatible** ในวง LAN ที่บ้านได้โดยไม่ต้องใช้ API Key:

**Cerebras · ChatGPT · Claude · Cohere · DeepL · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · MiniMax · Mistral · NVIDIA NIM · Ollama / Custom · OpenRouter · Perplexity · Qwen · SiliconFlow · Zhipu GLM**

บนทีวีสามารถใช้มือถือใน Wi-Fi เดียวกันสแกน QR Code เพื่อวาง API Key ได้ง่ายๆ ส่วนบนมือถือและแท็บเล็ตวางในแอปได้ทันที

ถ้า AI ไม่ตอบสนอง SubOverlay สามารถเปลี่ยนไปใช้ AI อื่นที่คุณตั้งค่าไว้ ฟังก์ชันนี้ปิดอยู่ตามค่าเริ่มต้น ให้เปิด **สลับไปใช้ AI อื่นอัตโนมัติเมื่อใช้งานไม่ได้** ใน **AI API** โดยข้อความซับจะถูกส่งไปยัง AI นั้นด้วย และอาจมีค่าใช้จ่าย

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="AI translation engines with QR code key setup" width="640"></p>

### 🔒 ความเป็นส่วนตัวและความปลอดภัยมาก่อน

- **เข้ารหัสในเครื่องระดับฮาร์ดแวร์:** API Key และโทเค็นเซิร์ฟเวอร์ทั้งหมดเข้ารหัสเก็บไว้ในเครื่องด้วย **AndroidKeyStore AES-256-GCM** ไม่ส่งออกไปยังเซิร์ฟเวอร์ภายนอก
- **การส่งข้อมูลเมื่อค้นหาซับออนไลน์:** เมื่อค้นหาซับออนไลน์ ชื่อเรื่องวิดีโอ (หรือ IMDb ID) จะถูกส่งไปยังเว็บไซต์ซับไตเติลข้างต้น และโหมด **เครื่องเล่นอื่น (ไม่ต้องเข้าสู่ระบบ)** จะส่งชื่อเรื่องไปที่ **Cinemeta** (ฐานข้อมูลหนัง/ซีรีส์ของ Stremio) ก่อน โดยจะค้นหาต่อเฉพาะเมื่อพบเรื่องที่ตรงกัน **Wikidata** อาจได้รับ IMDb ID เพื่อยืนยันชื่อเรื่อง และชื่อเรื่องที่ยังระบุไม่ได้อาจถูกส่งไปยังเอ็นจิน AI ที่คุณตั้งค่าไว้ **บัญชี รหัสผ่าน และ API KEY ของคุณจะไม่ถูกส่งไปยังเว็บไซต์เหล่านี้เด็ดขาด**
- **หน้า QR ภายในวง LAN เท่านั้น:** หน้าช่วยกรอกบนมือถือเปิดชั่วคราวเฉพาะในเครือข่ายบ้านด้วยลิงก์สุ่มใช้ครั้งเดียวแล้วปิดทันที
- **เบาสุดๆ (947 KB) ไร้ไลบรารีภายนอก:** เขียนด้วย Java ล้วนขนาดราว 947 KB รองรับ **Android 9+ (Android TV / Google TV / มือถือ / แท็บเล็ต)** และ **Fire OS 7+** โอเพนซอร์ส ไม่มีโฆษณา ไม่มีตัวติดตาม

### 🌏 แอป 20 ภาษา ซับไตเติล 46 ภาษา

ทั้งหน้าจอแอปและหน้า QR บนมือถือรองรับ 20 ภาษาเต็มรูปแบบ:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語 และ 한국어

เลือกภาษาซับไตเติลได้ 46 ภาษา ได้แก่ 20 ภาษาข้างต้น และภาษาเพิ่มเติมดังนี้:
Bahasa Melayu, Bosanski, Català, Dansk, Eesti, Hrvatski, Latviešu, Lietuvių, Magyar, Norsk bokmål, Română, Shqip, Slovenčina, Slovenščina, Srpski, Suomi, Svenska, Ελληνικά, Български, Қазақша, Македонски, עברית, العربية, فارسی, বাংলা, தமிழ்.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 ตั้งค่าครั้งแรก (ไม่ต้องใช้คอมพิวเตอร์)

SubOverlay ต้องการสิทธิ์ 3 อย่างเพื่อแสดงซับให้ตรงเวลา (**แสดงทับแอปอื่น**, **การเข้าถึงการแจ้งเตือน**, **การเข้าถึงการใช้งาน**) และสิทธิ์เสริม **ติดตั้งแอปที่ไม่รู้จัก** สำหรับอัปเดตจาก GitHub ในแอป

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### 📱 มือถือและแท็บเล็ต Android (ไม่ต้องใช้ ADB)

บนมือถือและแท็บเล็ตสามารถเปิดสิทธิ์ทั้งหมดได้ตรงในการตั้งค่าระบบ ไม่ต้องเปิดโหมดนักพัฒนาหรือ ADB:
1. เปิด **SubOverlay › สิทธิ์และการตั้งค่า ADB** แล้วแตะแต่ละรายการเพื่อเปิดสิทธิ์ให้ **SubOverlay** (**แสดงทับแอปอื่น**, **การเข้าถึงการแจ้งเตือน**, **การเข้าถึงการใช้งาน** และตัวเลือก **ติดตั้งแอปที่ไม่รู้จัก**)
2. *(Android 13+ กรณีติดตั้ง APK เอง)* หากสวิตช์เป็นสีเทาและขึ้น *"การตั้งค่าที่จำกัด"* ให้ไปที่ **การตั้งค่า Android › แอป › SubOverlay › ⋮ (มุมขวาบน) › อนุญาตการตั้งค่าที่จำกัด** แล้วกลับมาเปิดอีกครั้ง
3. *คำแนะนำ:* ในหน้าเดียวกัน ให้อนุญาต **ทำงานในพื้นหลัง (ละเว้นการเพิ่มประสิทธิภาพแบตเตอรี่)** เพื่อไม่ให้ระบบปิด SubOverlay ระหว่างดูหนังยาว และปรับความสูง/ขนาดให้เหมาะกับแนวนอน

<p align="center"><img src="../screenshots/11_phone_welcome.png" alt="First-launch guide on a phone" width="240"> <img src="../screenshots/11_phone_home.png" alt="SubOverlay home screen on a phone" width="240"></p>

### 📺 Android TV / Google TV / Fire TV (ไม่ต้องใช้คอมพิวเตอร์)

#### ขั้นที่ 1: เปิดโหมดนักพัฒนาซอฟต์แวร์

กดปุ่ม **โฮม** บนรีโมตแล้วเข้าการตั้งค่าทีวี:
- **Fire TV:** การตั้งค่า › Fire TV ของฉัน *(หรือ อุปกรณ์และซอฟต์แวร์)* › เกี่ยวกับ — กดที่ชื่ออุปกรณ์ **7 ครั้ง**
- **Google TV / Android TV:** การตั้งค่า › ระบบ › เกี่ยวกับ — กด OK **7 ครั้ง** ที่ **บิลด์ระบบปฏิบัติการ Android TV**

#### ขั้นที่ 2: เลือกวิธีในเมนู สิทธิ์และการตั้งค่า ADB

- **เชื่อมต่อโดยตรง (Fire TV / Android TV)**
  1. ในโหมดนักพัฒนา เปิด **การดีบัก ADB** หรือ **การดีบักเครือข่าย**
  2. ใน SubOverlay › **สิทธิ์และการตั้งค่า ADB** เลือก **เชื่อมต่อโดยตรง (Fire TV / Android TV)**
  3. เมื่อขึ้น **คำขอเชื่อมต่อ (VPN)** กด **ตกลง** (ใช้เพียงครั้งเดียวเฉพาะภายในทีวีเครื่องนี้แล้วปิดอัตโนมัติ)
  4. เมื่อขึ้น "**อนุญาตการแก้ไขข้อบกพร่อง USB หรือไม่?**" ติ๊ก **อนุญาตเสมอ** แล้วกด **ตกลง**

- **รหัสการจับคู่ (Google TV / Android 11+)**
  1. ในโหมดนักพัฒนา เปิด **การดีบักแบบไร้สาย**
  2. ใน SubOverlay › **สิทธิ์และการตั้งค่า ADB** เลือก **รหัสการจับคู่ (Google TV / Android 11+)** แล้วใช้มือถือสแกน QR Code *(แตะ **วิธีใช้** บนหน้ามือถือเพื่อดูขั้นตอนละเอียด)*
  3. บนทีวีเข้า **การดีบักแบบไร้สาย › จับคู่อุปกรณ์ด้วยรหัสการจับคู่** แล้วกรอกรหัส 6 หลักบนมือถือ ไม่ต้องใช้ VPN

*ไม่แน่ใจว่าจะเลือกแบบไหน?* เปิด **การดีบักแบบไร้สาย**: ถ้าเห็น "**จับคู่อุปกรณ์ด้วยรหัสการจับคู่**" ให้เลือก **รหัสการจับคู่** หากไม่มีให้เลือก **เชื่อมต่อโดยตรง**

## วิธีติดตั้ง

1. **ติดตั้ง APK:** ดาวน์โหลด `SubOverlay.apk` จากหน้า **Releases** ของโปรเจกต์นี้ (บนทีวีใช้ **Downloader** หรือ `adb install` ส่วนมือถือ/แท็บเล็ตแตะไฟล์ APK เพื่อติดตั้งได้เลย)
   - **บนทีวี:** เปิด **Downloader** แล้วใส่รหัส **8502416**
2. **เปิด SubOverlay** เลือกภาษา อนุญาตสิทธิ์ (เปิดตรงในการตั้งค่าบนมือถือ/แท็บเล็ต หรือผ่าน **เชื่อมต่อโดยตรง** / **รหัสการจับคู่** บนทีวี) ล็อกอินแพลตฟอร์มมีเดียหรือเปิด **เครื่องเล่นอื่น (ไม่ต้องเข้าสู่ระบบ)** และตั้งค่า AI ตามต้องการ
3. **เปิดวิดีโอ** ในแอปที่รองรับ — ซับไตเติลลอยจะขึ้นอัตโนมัติ

เวอร์ชันถัดไปสามารถตรวจและอัปเดตได้ตรงใน **เกี่ยวกับ › การอัปเดต**

<details>
<summary><b>ตั้งค่าอัตโนมัติไม่ผ่าน? ให้สิทธิ์ผ่านคอมพิวเตอร์</b></summary>

<br>

เปลี่ยน `192.168.1.50` เป็น IP ของทีวีคุณ:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
adb -s 192.168.1.50:5555 shell cmd deviceidle whitelist +com.suboverlay
```

| สิทธิ์ | วัตถุประสงค์ |
|---|---|
| `SYSTEM_ALERT_WINDOW` | วาดซับไตเติลลอยทับแอปเล่นวิดีโอ |
| การเข้าถึงการแจ้งเตือน (`CaptionService`) | อ่านเวลาการเล่นของสื่อเพื่อซิงก์แบบไร้ดีเลย์ (ไม่อ่านข้อความแจ้งเตือน) |
| `GET_USAGE_STATS` | ตรวจจับว่าแอปเล่นวิดีโออยู่บนหน้าจอหรือไม่ เพื่อซ่อนซับอัตโนมัติเมื่อออกจากแอป |
| `REQUEST_INSTALL_PACKAGES` | เสริม — ให้ **เกี่ยวกับ › การอัปเดต** ติดตั้งรุ่นใหม่จาก GitHub ได้โดยตรง |
| `cmd deviceidle whitelist` | เสริม — ให้ SubOverlay ทำงานในพื้นหลังต่อไป (ไม่ถูกจำกัดด้วยการเพิ่มประสิทธิภาพแบตเตอรี่) |

</details>

<details>
<summary><b>คอมไพล์เองจากซอร์สโค้ด</b></summary>

<br>

ต้องใช้ **JDK 17+** และ **Android SDK** (compileSdk 35, minSdk 28):

```powershell
# โคลน kennethlo321/suboverlay แล้วรัน:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ สนับสนุน SubOverlay

SubOverlay ฟรี โอเพนซอร์ส ไม่มีโฆษณาและไม่มีการติดตาม หากช่วยให้อรรถรสการดูหนังของคุณดีขึ้น เลี้ยงกาแฟสักแก้วเพื่อสนับสนุนการพัฒนาต่อได้ครับ!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## แอปอื่นจากผู้พัฒนาเดียวกัน

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>หน้าจอโฮมสไตล์กระจกฝ้าแบบ Apple TV สำหรับ Android TV และ Fire TV ไม่มีโฆษณา ไม่ต้องใช้คอม</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>แอป Bilibili สำหรับ Android TV ในสไตล์กระจกใสแบบเดียวกัน</td>
</tr>
</table>

## กิตติกรรมประกาศและสัญญาอนุญาต

- **[Stickman](https://github.com/MohamedNofal/stickman)** โดย [MohamedNofal](https://github.com/MohamedNofal), MIT ([สัญญาอนุญาต](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): ไคลเอนต์ ADB ในเครื่อง, สแตก TCP ระดับผู้ใช้ และเทคนิค VPN loopback สำหรับการตั้งค่าสิทธิ์โดยไม่ใช้คอมพิวเตอร์
- **โลโก้**: [LobeHub Icons](https://github.com/lobehub/lobe-icons) ([MIT](../licenses/lobe-icons-MIT.txt)), [Dashboard Icons](https://github.com/homarr-labs/dashboard-icons) ([Apache-2.0](../licenses/dashboard-icons-Apache-2.0.txt)), [Silo](https://siloserver.org).

<div align="center">
<br>
<sub>ไม่มีส่วนเกี่ยวข้องกับ Emby, Jellyfin, Kodi, Plex, Silo, Stremio, Amazon หรือ Google เครื่องหมายการค้าทั้งหมดเป็นกรรมสิทธิ์ของเจ้าของแต่ละราย</sub>
</div>
