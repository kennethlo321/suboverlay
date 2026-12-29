<div align="center">

<img src="../banner.webp" alt="SubOverlay बैनर" width="360">

# SubOverlay

### Android TV और Fire TV के लिए ज़ीरो-लेटेंसी द्विभाषी फ़्लोटिंग सबटाइटल सहायक।

Emby, Jellyfin, Kodi, Plex और Stremio के साथ काम करता है — ऑनलाइन सबटाइटल खोज (FFsubsync ऑटो-सिंक के साथ) और 14 AI अनुवाद इंजनों का संयोजन।
मुफ़्त, ओपन-सोर्स, विज्ञापन-रहित, बिना कंप्यूटर सेटअप।

[English](../../README.md) · [繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Bahasa Indonesia](README.id.md) · [Čeština](README.cs.md) · [Deutsch](README.de.md) · [Español](README.es.md) · [Français](README.fr.md) · [Italiano](README.it.md) · [Nederlands](README.nl.md) · [Polski](README.pl.md) · [Português (Brasil)](README.pt-BR.md) · [Tiếng Việt](README.vi.md) · [Türkçe](README.tr.md) · [Русский](README.ru.md) · [Українська](README.uk.md) · **हिन्दी** · [ไทย](README.th.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

`~487 KB` · `Android 9+ (TV / Google TV)` · `Fire OS 7+` · `रूट की ज़रूरत नहीं` · `कंप्यूटर की ज़रूरत नहीं` · `20 भाषाएँ`

</div>

## SubOverlay क्यों चुनें

### 🎬 ज़ीरो-लेटेंसी द्विभाषी फ़्लोटिंग सबटाइटल

सिस्टम प्लेबैक घड़ी को रियल-टाइम में फॉलो करता है और **Emby, Jellyfin, Kodi, Plex व Stremio** पर काम करता है।

- **मुख्य और द्वितीयक सबटाइटल** 20 भाषाओं में — एक साथ स्टैक करके या स्क्रीन के ऊपर और नीचे अलग-अलग दिखाएँ।
- **6 ऊँचाई स्तर**, **4 फ़ॉन्ट आकार** और रिमोट से तुरंत **सबटाइटल टाइमिंग एडजस्टमेंट**।
- **शून्य संसाधन बर्बादी**: "फ़्लोटिंग सबटाइटल" टॉगल बंद करते ही सभी बैकग्राउंड सेवाएँ पूरी तरह बंद हो जाती हैं, जिससे TV की मेमोरी या परफ़ॉर्मेंस बिल्कुल बर्बाद नहीं होती।

<p align="center"><img src="../screenshots/03_home.png" alt="SubOverlay home screen" width="400"> <img src="../screenshots/05_main_subtitle.png" alt="Main subtitle settings and live preview" width="400"></p>

### 🧠 सबटाइटल कैसे काम करते हैं (प्लेटफ़ॉर्म साइन-इन, ऑनलाइन खोज और AI टोकन)

सबटाइटल खोजने और अनुवाद करने की पूरी प्रक्रिया पारदर्शी और टोकन बचाने वाली है:

1. **क्या मीडिया प्लेटफ़ॉर्म में साइन-इन किए बिना सबटाइटल दिखेंगे?**
   **नहीं।** Android का सिस्टम प्लेबैक डेटा केवल शीर्षक और अवधि देता है — इसमें एम्बेडेड सबटाइटल ट्रैक, IMDb ID या एपिसोड जानकारी नहीं होती। अपने प्लेटफ़ॉर्म (**Emby, Jellyfin, Kodi, Plex या Stremio**) में साइन-इन करने के बाद ही SubOverlay एम्बेडेड ट्रैक और सटीक मेटाडेटा पढ़ पाता है; बिना साइन-इन वाले प्लेयर अनदेखे किए जाते हैं।

2. **यदि वीडियो में मेरे पसंदीदा मुख्य और द्वितीयक सबटाइटल पहले से हैं, तो क्या ऑनलाइन खोज या AI का उपयोग होगा?**
   **नहीं (डिफ़ॉल्ट ऑटो मोड में)।** SubOverlay सीधे आपके सर्वर से मौजूदा टेक्स्ट ट्रैक डाउनलोड करता है, 400ms के भीतर सिंक करता है और आपकी चुनी जगह पर दिखाता है — **कोई ऑनलाइन खोज नहीं, कोई AI कॉल नहीं, शून्य टोकन खर्च**। (यदि आपने पारंपरिक चीनी चुना है और सर्वर पर केवल सरलीकृत चीनी है, तो TV पर स्थानीय रूप से मुफ़्त रूपांतरण हो जाता है।)
   *अपवाद*: यदि आप मैन्युअल रूप से "स्रोत प्राथमिकता" को "पहले ऑनलाइन खोजें" पर सेट करते हैं, तो एम्बेडेड ट्रैक होने पर भी पहले ऑनलाइन खोज होगी।

3. **ऑटो मोड में यदि सबटाइटल उपलब्ध न हों तो क्या होता है?**
   - **मुख्य सबटाइटल न होने पर**: पहले **OpenSubtitles** और **Xunlei** पर खोजता है। यदि द्वितीयक सबटाइटल भी चालू है और AI API कुंजी सेट है, तो दोनों भाषाओं को सिंक में रखने के लिए ऑनलाइन परिणाम का **FFsubsync** टाइमिंग अलाइनमेंट (विश्वास ≥ 0.65) पास करना आवश्यक है; न मिलने या अलाइनमेंट विफल होने पर मौजूदा टेक्स्ट ट्रैक का **AI अनुवाद** किया जाता है।
   - **मुख्य है, द्वितीयक नहीं**: मुख्य सबटाइटल सर्वर से लिया जाता है और द्वितीयक सीधे **AI अनुवाद** से तैयार किया जाता है।
   - **वीडियो में कोई टेक्स्ट सबटाइटल ट्रैक नहीं है** (जैसे केवल PGS इमेज सबटाइटल या कोई सबटाइटल नहीं): केवल ऑनलाइन खोज की जाती है; टेक्स्ट स्रोत न होने के कारण AI को कॉल नहीं किया जाता।
   - **7-दिन का स्थानीय कैश**: डाउनलोड और AI-अनुवादित सबटाइटल TV पर 7 दिनों तक कैश रहते हैं — दोबारा देखने या जारी रखने पर फिर से टोकन खर्च नहीं होते।

<p align="center"><img src="../screenshots/09_platforms.png" alt="Media platforms: Emby, Jellyfin, Kodi, Plex, Stremio" width="400"> <img src="../screenshots/07_subtitle_source.png" alt="Subtitle source priority and FFsubsync alignment" width="400"></p>

### 🤖 14 AI अनुवाद इंजन

अपनी API कुंजी का उपयोग करें और किसी भी प्रदाता के बीच स्विच करें:
**ChatGPT · Claude · Cohere · DeepSeek · Doubao · Gemini · Grok · Groq · Kimi · Mistral · OpenRouter · Perplexity · Qwen · Zhipu GLM**

एक ही Wi-Fi पर अपने फ़ोन से स्क्रीन का QR कोड स्कैन करें और बिना TV रिमोट से टाइप किए आसानी से API कुंजी पेस्ट करें या प्लेटफ़ॉर्म में साइन-इन करें।

<p align="center"><img src="../screenshots/08_ai_engines.png" alt="14 AI translation engines with QR code key setup" width="640"></p>

### 🔒 गोपनीयता और सुरक्षा सबसे पहले

- **हार्डवेयर-समर्थित स्थानीय एन्क्रिप्शन**: सभी AI API कुंजियाँ और प्लेटफ़ॉर्म टोकन **AndroidKeyStore AES-256-GCM** से एन्क्रिप्ट होकर केवल आपके TV पर सुरक्षित रहते हैं, कभी किसी तीसरे पक्ष के सर्वर पर नहीं भेजे जाते।
- **केवल लोकल नेटवर्क QR पेज**: फ़ोन सहायक पेज केवल QR कोड दिखने के समय एक रैंडम वन-टाइम LAN पते पर खुलता है और काम पूरा होते ही बंद हो जाता है।
- **अल्ट्रा-लाइट (~487 KB) और शून्य थर्ड-पार्टी निर्भरता**: Android 9+ (Android TV / Google TV) और Fire OS 7+ के लिए केवल ~487 KB का शुद्ध Java APK, ओपन-सोर्स, विज्ञापन-रहित, कोई ट्रैकिंग या एनालिटिक्स नहीं।

### 🌏 पूर्ण 20 भाषाओं का समर्थन

TV इंटरफ़ेस और फ़ोन के QR सहायक पेज दोनों में 20 भाषाओं का पूरा समर्थन है:
English, 繁體中文, 简体中文, Bahasa Indonesia, Čeština, Deutsch, Español, Français, Italiano, Nederlands, Polski, Português (Brasil), Tiếng Việt, Türkçe, Русский, Українська, हिन्दी, ไทย, 日本語, 한국어.

<p align="center"><img src="../screenshots/01_language.png" alt="20-language onboarding picker" width="400"> <img src="../screenshots/02_welcome.png" alt="First-launch welcome guide" width="400"></p>

## 🔐 पहली बार सेटअप (बिना कंप्यूटर)

प्लेयर के ऊपर सिंक सबटाइटल दिखाने के लिए 3 सिस्टम अनुमतियाँ चाहिए (**अन्य ऐप्स के ऊपर दिखाएँ**, **नोटिफ़िकेशन एक्सेस**, **उपयोग एक्सेस**), और ऐप के भीतर से GitHub अपडेट इंस्टॉल करने के लिए वैकल्पिक **अज्ञात ऐप्स इंस्टॉल करें** अनुमति। यह सब बिना कंप्यूटर के सीधे TV पर हो जाता है।

<p align="center"><img src="../screenshots/04_permissions.png" alt="Permissions and no-computer ADB setup" width="640"></p>

### चरण 1: "डेवलपर विकल्प" (Developer options) चालू करें

रिमोट का होम बटन दबाकर TV सेटिंग्स खोलें:
- **Fire TV**: सेटिंग्स › My Fire TV (या डिवाइस और सॉफ़्टवेयर) › परिचय › डिवाइस के नाम पर OK **7 बार** दबाएँ।
- **Google TV / Android TV**: सेटिंग्स › सिस्टम › परिचय › **Android TV OS बिल्ड** पर OK **7 बार** दबाएँ।

### चरण 2: "अनुमतियाँ और ADB सेटअप" में एक तरीका चुनें

- **सीधा कनेक्शन (Fire TV / Android TV)**
  1. डेवलपर विकल्प में **ADB डिबगिंग** या **नेटवर्क डिबगिंग** चालू करें।
  2. SubOverlay › **अनुमतियाँ और ADB सेटअप** में जाएँ और **सीधा कनेक्शन (Fire TV / Android TV)** चुनें।
  3. **कनेक्शन अनुरोध (VPN)** दिखने पर **ठीक है** दबाएँ (केवल एक बार, सिर्फ़ इसी TV से जुड़ता है और पूरा होते ही अपने आप बंद हो जाता है)।
  4. **"USB डिबगिंग की अनुमति दें?"** पर **हमेशा अनुमति दें** चुनें और **ठीक है** दबाएँ।

- **पेयरिंग कोड (Google TV / Android 11+)**
  1. डेवलपर विकल्प में **वायरलेस डिबगिंग** चालू करें।
  2. SubOverlay › **अनुमतियाँ और ADB सेटअप** में जाएँ, **पेयरिंग कोड (Google TV / Android 11+)** चुनें और फ़ोन से QR कोड स्कैन करें (चरण-दर-चरण मदद के लिए फ़ोन पेज के ऊपर दाएँ कोने में **सहायता** बटन है)।
  3. TV पर **वायरलेस डिबगिंग › पेयरिंग कोड से डिवाइस पेयर करें** खोलें और 6-अंकीय कोड फ़ोन पर दर्ज करें — बिना VPN के अनुमतियाँ अपने आप मिल जाएँगी।

*पता नहीं कौन सा चुनें?* **वायरलेस डिबगिंग** खोलें: यदि **"पेयरिंग कोड से डिवाइस पेयर करें"** दिखे तो **पेयरिंग कोड** चुनें; न दिखे तो **सीधा कनेक्शन** चुनें।

## इंस्टॉलेशन

1. **APK डाउनलोड और इंस्टॉल करें**: इस रिपॉजिटरी के **Releases** पेज से `SubOverlay.apk` डाउनलोड करें (या TV पर **Downloader** / `adb install` से इंस्टॉल करें)।
2. **SubOverlay खोलें**: भाषा चुनें, **सीधा कनेक्शन** या **पेयरिंग कोड** से अनुमतियाँ दें, अपने मीडिया प्लेटफ़ॉर्म में साइन-इन करें और चाहें तो AI API कुंजी जोड़ें।
3. **देखना शुरू करें**: Emby, Jellyfin, Kodi, Plex या Stremio में कोई भी वीडियो चलाएँ — फ़्लोटिंग सबटाइटल अपने आप दिखाई देंगे।

भविष्य के अपडेट सीधे TV पर **परिचय › अपडेट** से जाँचकर एक क्लिक में इंस्टॉल किए जा सकते हैं।

<details>
<summary><b>ऑटो सेटअप विफल हुआ? कंप्यूटर से अनुमतियाँ दें</b></summary>

<br>

`192.168.1.50` को अपने TV के IP पते से बदलें:

```bash
adb connect 192.168.1.50:5555
adb -s 192.168.1.50:5555 shell appops set com.suboverlay SYSTEM_ALERT_WINDOW allow
adb -s 192.168.1.50:5555 shell cmd notification allow_listener com.suboverlay/com.suboverlay.CaptionService
adb -s 192.168.1.50:5555 shell appops set com.suboverlay GET_USAGE_STATS allow
adb -s 192.168.1.50:5555 shell appops set com.suboverlay REQUEST_INSTALL_PACKAGES allow
```

| अनुमति | उद्देश्य |
|---|---|
| `SYSTEM_ALERT_WINDOW` | वीडियो प्लेयर के ऊपर फ़्लोटिंग सबटाइटल दिखाता है |
| नोटिफ़िकेशन एक्सेस (`CaptionService`) | ज़ीरो-लेटेंसी सिंक के लिए सिस्टम प्लेबैक घड़ी पढ़ता है (नोटिफ़िकेशन टेक्स्ट कभी नहीं पढ़ता) |
| `GET_USAGE_STATS` | जांचता है कि प्लेयर फ़ोरग्राउंड में है या नहीं और बाहर निकलने पर सबटाइटल छुपाता है |
| `REQUEST_INSTALL_PACKAGES` | वैकल्पिक — परिचय › अपडेट से सीधे नए GitHub रिलीज़ इंस्टॉल करने के लिए |

</details>

<details>
<summary><b>सोर्स से बिल्ड करें</b></summary>

<br>

**JDK 17+** और **Android SDK** (compileSdk 35, minSdk 28) आवश्यक हैं:

```powershell
# kennethlo321/suboverlay क्लोन करने के बाद:
"sdk.dir=$($env:LOCALAPPDATA -replace '\\','/')/Android/Sdk" | Set-Content local.properties -Encoding ascii
.\gradlew.bat testDebugUnitTest assembleRelease
```

</details>

## ☕ SubOverlay का समर्थन करें

SubOverlay पूरी तरह मुफ़्त, ओपन-सोर्स, विज्ञापन-रहित और ट्रैकिंग-मुक्त है। अगर इसने आपके लिविंग रूम में फ़िल्म देखने का अनुभव बेहतर बनाया है, तो एक कॉफ़ी के साथ इसके विकास का समर्थन करें!

<a href="https://buymeacoffee.com/kennethlo1w"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="50"></a>

## इसी डेवलपर के अन्य प्रोजेक्ट

<table>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/glass-pro-launcher"><img src="../icons/glass-pro-launcher.png" alt="Glass Pro Launcher" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/glass-pro-launcher"><b>Glass Pro Launcher</b></a><br>Apple TV स्टाइल फ़्रॉस्टेड-ग्लास Android TV / Fire TV लॉन्चर, विज्ञापन-रहित, बिना कंप्यूटर।</td>
</tr>
<tr>
<td width="112"><a href="https://github.com/kennethlo321/bv-pro"><img src="../icons/bv-pro.png" alt="BV Pro" width="88"></a></td>
<td><a href="https://github.com/kennethlo321/bv-pro"><b>BV Pro</b></a><br>उसी ग्लास डिज़ाइन में Android TV के लिए Bilibili क्लाइंट।</td>
</tr>
</table>

## आभार और लाइसेंस

- **[Stickman](https://github.com/MohamedNofal/stickman)** ([MohamedNofal](https://github.com/MohamedNofal) द्वारा), MIT लाइसेंस ([लाइसेंस देखें](../../app/src/main/java/com/suboverlay/adb/LICENSE-stickman.txt)): स्थानीय ADB क्लाइंट, यूज़रस्पेस TCP स्टैक और बिना कंप्यूटर लूपबैक VPN।

<div align="center">
<br>
<sub>Emby, Jellyfin, Kodi, Plex, Stremio, Amazon या Google से संबद्ध नहीं है। सभी ट्रेडमार्क उनके संबंधित स्वामियों के हैं।</sub>
</div>
