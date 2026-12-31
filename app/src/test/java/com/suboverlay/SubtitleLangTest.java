package com.suboverlay;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/** Unit tests for SubtitleLang unlabeled subtitle language detection across all 46 subtitle languages. */
public class SubtitleLangTest {

    @Test
    public void detectsNonLatinScriptsIncludingArabicPersianAndCyrillicVariants() {
        // New non-Latin scripts
        assertEquals("el", SubtitleLang.detect("Καλημέρα, πώς είσαι σήμερα; Όλα είναι πολύ καλά."));
        assertEquals("he", SubtitleLang.detect("שלום לכולם, מה שלומכם היום? הכל בסדר גמור."));
        assertEquals("bn", SubtitleLang.detect("নমস্কার, আপনি কেমন আছেন? আজকের দিনটা খুব সুন্দর।"));
        assertEquals("ta", SubtitleLang.detect("வணக்கம், நீங்கள் எப்படி இருக்கிறீர்கள்? எல்லாம் நன்றாக இருக்கிறது."));
        assertEquals("ar", SubtitleLang.detect("مرحبا بكم في هذا الفيلم، كيف حالكم اليوم؟"));
        assertEquals("fa", SubtitleLang.detect("سلام، حال شما چطور است؟ امروز هوا خیلی خوب و پاک است."));
        assertEquals("fa", SubtitleLang.detect("سلام، من می دانم که این کار درست است."));
        assertEquals("bg", SubtitleLang.detect("Здравей, как си? Аз съм добре, благодаря ти много. Какво ще правим сега?"));
        assertEquals("mk", SubtitleLang.detect("Добро утро, како си? Не можам да верувам дека веќе е доцна."));
        assertEquals("sr", SubtitleLang.detect("Добро јутро, шта радиш? Не могу да верујем да је већ касно."));
        assertEquals("kk", SubtitleLang.detect("Сәлем, қалың қалай? Мен бүгін үйге барамын."));

        // Existing non-Latin scripts remain accurate
        assertEquals("ja", SubtitleLang.detect("おはようございます。今日はとてもいい天気ですね。"));
        assertEquals("ko", SubtitleLang.detect("안녕하세요, 오늘 날씨가 정말 좋네요."));
        assertEquals("zh", SubtitleLang.detect("我們今天晚上一起去吃飯吧，順便討論明天的計畫。"));
        assertEquals("th", SubtitleLang.detect("สวัสดีครับ วันนี้อากาศดีมากเลยครับ"));
        assertEquals("hi", SubtitleLang.detect("नमस्ते, आज मौसम बहुत अच्छा है।"));
        assertEquals("uk", SubtitleLang.detect("Привіт, як справи? Я дуже радий тебе бачити, це неймовірно."));
        assertEquals("ru", SubtitleLang.detect("Привет, как дела? Я очень рад тебя видеть, мы давно не встречались."));
    }

    @Test
    public void detectsNewAndExistingLatinLanguages() {
        // New distinct Latin languages
        assertEquals("ca", SubtitleLang.detect("Això és molt important, però també vull fer una altra cosa ara mateix. Gràcies!"));
        assertEquals("et", SubtitleLang.detect("Tere, kuidas sul läheb? Ma olen siin väga rahul, aga peab veel ootama, aitäh."));
        assertEquals("fi", SubtitleLang.detect("Kiitos paljon, minä olen täällä nyt, mutta meidän pitää tietää mitä tapahtuu."));
        assertEquals("hu", SubtitleLang.detect("Köszönöm szépen, nem tudom hogy miért volt ez nagyon fontos, de most már itt vagyok."));
        assertEquals("lt", SubtitleLang.detect("Labas, ačiū labai! Aš žinau kad tai yra tikrai gerai, bet dabar noriu eiti namo."));
        assertEquals("lv", SubtitleLang.detect("Sveiki, paldies ļoti! Es zinu ka tas ir labi, bet tagad man jāiet mājās."));
        assertEquals("ro", SubtitleLang.detect("Bună, mulțumesc foarte mult! Nu știu unde sunt acum, dar vreau să merg acasă."));
        assertEquals("sl", SubtitleLang.detect("Živjo, hvala lepa! Ne vem zakaj sem tukaj zdaj, ampak lahko gremo domov."));
        assertEquals("sq", SubtitleLang.detect("Përshëndetje, faleminderit shumë! Nuk di pse jam këtu tani, por dua të shkoj."));
        assertEquals("sv", SubtitleLang.detect("Hej, tack så mycket! Jag vet inte varför det är här nu, men vi ska gå hem."));

        // Clearly distinct samples from close-sibling pairs
        assertEquals("da", SubtitleLang.detect("Hvad siger du til mig? Måske bliver det meget godt, jeg ved ikke noget."));
        assertEquals("nb", SubtitleLang.detect("Hva sier du til meg? Kanskje blir det veldig bra, jeg vet ikke noe."));
        assertEquals("cs", SubtitleLang.detect("Děkuji, jsem tady protože vím že to není dobře. Když chceš, můžeme jít."));
        assertEquals("sk", SubtitleLang.detect("Ďakujem, som tu pretože viem že to nie je dobre. Keď chceš, môžeme ísť."));
        assertEquals("id", SubtitleLang.detect("Saya tidak bisa datang karena harus bekerja, uang saya nggak cukup."));
        assertEquals("ms", SubtitleLang.detect("Awak tak boleh pergi kerana mesti kerja sahaja, duit awak tiada."));

        // Existing Latin languages must not regress
        assertEquals("en", SubtitleLang.detect("What are you going to do about this? I don't think they know where we are."));
        assertEquals("es", SubtitleLang.detect("¿Qué vamos a hacer ahora? No tengo nada que decir porque siempre está aquí."));
        assertEquals("fr", SubtitleLang.detect("Je ne sais pas quoi faire avec vous, mais c'est toujours bien ici."));
        assertEquals("de", SubtitleLang.detect("Ich weiß nicht, was wir hier machen können, aber es ist schon sehr spät."));
        assertEquals("it", SubtitleLang.detect("Non so cosa fare adesso, ma sono sempre qui con te, grazie molto."));
        assertEquals("nl", SubtitleLang.detect("Ik weet niet wat we hier moeten gaan doen, maar het is altijd goed."));
        assertEquals("pl", SubtitleLang.detect("Nie wiem co się dzieje, ale jestem tutaj i bardzo chcę ci pomóc."));
        assertEquals("pt", SubtitleLang.detect("Não sei o que você vai fazer agora, mas estou aqui com tudo muito bem."));
        assertEquals("tr", SubtitleLang.detect("Ben burada çok mutluyum ama şimdi neden böyle bir şey oluyor bilmiyorum."));
        assertEquals("vi", SubtitleLang.detect("Tôi không biết người này đang làm gì nhưng chúng ta phải đi ngay."));
    }

    @Test
    public void returnsUnknownRatherThanGuessingBetweenAmbiguousCloseLanguages() {
        // Ambiguous Croatian / Bosnian / Serbian Latin
        assertEquals("", SubtitleLang.detect("Dobro jutro, kako si? Ne znam što nije u redu, ali samo tako."));
        // Ambiguous Danish / Norwegian Bokmål
        assertEquals("", SubtitleLang.detect("Jeg er her og det er ikke for han men til de som har var."));
        // Ambiguous Czech / Slovak
        assertEquals("", SubtitleLang.detect("Ale tak tam pro to už kde nikdy musíme."));
    }

    @Test
    public void indonesianAndMalayDisambiguationDefaultsToIndonesian() {
        // Shared Indonesian / Malay text defaults to existing language id
        assertEquals("id", SubtitleLang.detect("Saya dan kamu akan ada di rumah dia untuk makan dengan mereka."));
        assertEquals("id", SubtitleLang.detect("Apa yang kamu lakukan di sini? Saya tidak yakin kita punya cukup waktu untuk ini."));
        // Real Indonesian subtitle with words also used in Malay (tak, boleh, sangat, bila, kereta)
        assertEquals("id", SubtitleLang.detect(
                "Apa yang aku dan kau lakukan ini? Tidak ada waktu lagi, ayah bilang kita tidak boleh pergi "
                        + "karena sangat berbahaya. Dia bisa menjadi seorang pemimpin yang baik untuk kalian sekarang."));
        // Real Malay subtitle with Malay-unique words clearly appearing
        assertEquals("ms", SubtitleLang.detect(
                "Saya tahu awak ada di sini untuk kita. Ayah tak boleh datang, tapi awak mesti cakap "
                        + "dengan dia kerana awak sahaja yang tahu macam mana nak buat."));
        // Real Malay subtitle where "awak" appears repeatedly alongside shared words
        assertEquals("ms", SubtitleLang.detect(
                "Saya dan awak akan pergi ke rumah ayah. Awak tak boleh tunggu di sini lagi, "
                        + "awak tahu kita akan dalam bahaya untuk ini."));
    }

    @Test
    public void bosnianWithStaNotMisclassifiedAsSerbianAndCroatianStillDetected() {
        // Bosnian with "šta" and Ijekavian forms must NOT be misclassified as sr
        String bosnianWithSta = "Šta radiš ovdje? Gdje je taj čovjek, uvijek kaže da lijepo vrijeme dolazi, "
                + "ali ne znam šta će biti kad ćemo se vidjeti na ovom mjestu.";
        assertNotEquals("sr", SubtitleLang.detect(bosnianWithSta));

        // Ambiguous BCMS with "šta" and no Serbian Ekavian forms returns ""
        assertEquals("", SubtitleLang.detect("Šta nije u redu? Dobro znam šta sam rekao, ali samo tako."));

        // Mixed Ekavian + Ijekavian without clear Ekavian majority returns ""
        assertEquals("", SubtitleLang.detect("Šta radiš gde i ovdje? Vrijeme je lijepo ali čovek ne zna gdje ide."));

        // Genuine Serbian Latin with clear Ekavian forms is detected as sr
        assertEquals("sr", SubtitleLang.detect(
                "Gde si bio ovde celo vreme? Čovek uvek hteo da lepo vidi dete i svet, "
                        + "videti to mesto u nedelja je deo života."));

        // Genuine Croatian still detected as hr
        assertEquals("hr", SubtitleLang.detect(
                "Tko je ovdje? Gdje si bio cijelo vrijeme? Ovaj tjedan vlak kasni, "
                        + "ali glazba u kazalištu je uvijek lijepo zvučala, hvala."));
    }

    @Test
    public void detectsAndRepairsCorruptedAlbanianWithoutAffectingLithuanianOrLatvian() {
        // Corrupted Albanian (windows-1252 decoded as windows-1257: ë -> ė, ç -> ē)
        String corruptedSq = "Ēfarė ėshtė kėtė? Unė nuk di pse jam kėtu, por ėshtė njė ditė e mirė "
                + "pėr tė shkuar nė shtėpi dhe mė vonė qė tė flasim.";
        assertEquals("sq", SubtitleLang.detect(corruptedSq));

        // Repair applies to sq (and ISO 639-2 codes like sqi / alb) when ė/ē present and no ë
        List<Srt.Cue> corruptedCues = Arrays.asList(
                new Srt.Cue(0, 2000, "Ēfarė ėshtė kėtė?"),
                new Srt.Cue(2000, 4000, "Ėshtė njė mik i mirė dhe Ēdo gjė ėshtė gati."));
        List<Srt.Cue> repaired = SubtitleLang.repairCorruptedAlbanian("sq", corruptedCues);
        assertEquals("Çfarë është këtë?", repaired.get(0).text);
        assertEquals("Është një mik i mirë dhe Çdo gjë është gati.", repaired.get(1).text);

        List<Srt.Cue> repairedByIso3 = SubtitleLang.repairCorruptedAlbanian("sqi", corruptedCues);
        assertEquals("Çfarë është këtë?", repairedByIso3.get(0).text);

        // Does NOT modify Albanian that already contains genuine ë
        List<Srt.Cue> normalSq = Arrays.asList(new Srt.Cue(0, 2000, "Çfarë është kėtė?"));
        List<Srt.Cue> untouchedSq = SubtitleLang.repairCorruptedAlbanian("sq", normalSq);
        assertEquals("Çfarë është kėtė?", untouchedSq.get(0).text);

        // NEVER modifies Lithuanian or Latvian cues
        List<Srt.Cue> ltCues = Arrays.asList(new Srt.Cue(0, 2000, "Jis atėjo čia ir padėkojo, ačiū labai."));
        List<Srt.Cue> untouchedLt = SubtitleLang.repairCorruptedAlbanian("lt", ltCues);
        assertEquals("Jis atėjo čia ir padėkojo, ačiū labai.", untouchedLt.get(0).text);

        List<Srt.Cue> lvCues = Arrays.asList(new Srt.Cue(0, 2000, "Mēs esam šeit, paldies ļoti, tagad vēl gaidām."));
        List<Srt.Cue> untouchedLv = SubtitleLang.repairCorruptedAlbanian("lv", lvCues);
        assertEquals("Mēs esam šeit, paldies ļoti, tagad vēl gaidām.", untouchedLv.get(0).text);

        // Real Lithuanian (with ė) and Latvian (with ē) still detected accurately
        assertEquals("lt", SubtitleLang.detect("Labas, ačiū labai! Jis atėjo čia, bet dabar noriu eiti namo, nes tai yra gerai."));
        assertEquals("lv", SubtitleLang.detect("Sveiki, paldies ļoti! Mēs zinām ka tas ir labi, bet tagad vēl jāiet mājās."));
    }

    @Test
    public void detectFromCuesSamplesAcrossTrackForCloseLanguages() {
        String neutralBcms = "Dobro jutro, kako si? Ne znam što nije u redu, ali samo tako.";
        String serbianCue = "Gde si bio ovde celo vreme? Čovek uvek hteo da lepo vidi dete i svet.";
        String bosnianCue = "Merhaba, kahva je baš dobra ovdje, gdje svira muzika i pozorište radi.";
        String sharedIdMs = "Saya dan kamu akan ada di rumah dia untuk makan dengan mereka.";
        String malayCue = "Awak mesti cakap dengan dia kerana awak sahaja yang mahu duit itu.";

        // First 30 cues lack distinctive words; later cues identify sr, bs, and ms (both <=300 and >300 cues)
        assertEquals("sr", SubtitleLang.detectFromCues(buildCues(30, neutralBcms, 60, serbianCue)));
        assertEquals("sr", SubtitleLang.detectFromCues(buildCues(30, neutralBcms, 570, serbianCue)));
        assertEquals("bs", SubtitleLang.detectFromCues(buildCues(30, neutralBcms, 60, bosnianCue)));
        assertEquals("bs", SubtitleLang.detectFromCues(buildCues(30, neutralBcms, 570, bosnianCue)));
        assertEquals("ms", SubtitleLang.detectFromCues(buildCues(30, sharedIdMs, 60, malayCue)));
        assertEquals("ms", SubtitleLang.detectFromCues(buildCues(30, sharedIdMs, 570, malayCue)));
    }

    @Test
    public void detectFromCuesKeepsFirstPassWhenAlreadyDetectedOrSecondPassNotAllowed() {
        // Language already determined in the first 30 cues stays unchanged even if later cues differ
        String englishCue = "What are you going to do about this? I don't think they know where we are.";
        String serbianCue = "Gde si bio ovde celo vreme? Čovek uvek hteo da lepo vidi dete i svet.";
        assertEquals("en", SubtitleLang.detectFromCues(buildCues(30, englishCue, 60, englishCue)));
        assertEquals("en", SubtitleLang.detectFromCues(buildCues(30, englishCue, 60, serbianCue)));

        // Second pass result outside {hr, bs, sr, id, ms} (e.g. nb) must not override first pass ""
        String ambiguousIcelandic = "Hvað er að gerast hérna?";
        String norwegianCue = "Hva sier du til meg? Kanskje blir det veldig bra, jeg vet ikke noe.";
        assertEquals("", SubtitleLang.detectFromCues(buildCues(30, ambiguousIcelandic, 60, norwegianCue)));
    }

    @Test
    public void detectFromCuesUnchangedForFewerThan30Cues() {
        String neutralBcms = "Dobro jutro, kako si? Ne znam što nije u redu, ali samo tako.";
        String englishCue = "What are you going to do about this? I don't think they know where we are.";
        String sharedIdMs = "Saya dan kamu akan ada di rumah dia untuk makan dengan mereka.";
        String malayCue = "Awak mesti cakap dengan dia kerana awak sahaja yang mahu duit itu.";

        assertEquals("", SubtitleLang.detectFromCues(buildCues(10, neutralBcms, 0, "")));
        assertEquals("en", SubtitleLang.detectFromCues(buildCues(10, englishCue, 0, "")));
        assertEquals("id", SubtitleLang.detectFromCues(buildCues(10, sharedIdMs, 0, "")));
        assertEquals("ms", SubtitleLang.detectFromCues(buildCues(10, malayCue, 0, "")));
    }

    @Test
    public void bcmsRealisticDisambiguationAndAmbiguousFallback() {
        // Two realistic Croatian (hr) passages
        assertEquals("hr", SubtitleLang.detect(
                "Tko je zvao? Netko iz obitelji kaže da vlak ovaj tjedan kasni, "
                        + "ali točno znam gdje je sustav stao."));
        assertEquals("hr", SubtitleLang.detect(
                "Ne znam što misliš, ali nitko ne može reći da je to uopće točno. "
                        + "Također sam kupio kruh za obitelj tijekom dana."));

        // Two realistic Bosnian (bs) passages
        assertEquals("bs", SubtitleLang.detect(
                "Šta se dešava ovdje? Ko je rekao da niko ne zna gdje je porodica, "
                        + "donesi hljeb i vidimo se za sedmicu."));
        assertEquals("bs", SubtitleLang.detect(
                "Nije uopšte tačno da je ovdje loš vazduh, muzika je baš lijepo svirala "
                        + "tokom cijele noći za hiljadu ljudi."));

        // Two realistic Serbian Latin (sr) passages
        assertEquals("sr", SubtitleLang.detect(
                "Šta radiš ovde? Ko je taj čovek i gde je bio sve ovo vreme, nisam hteo da čekam."));
        assertEquals("sr", SubtitleLang.detect(
                "Uvek je lepo kad dete dođe na ovo mesto, kupi hleb i mleko jer nemamo ništa kod kuće."));

        // Ambiguous BCMS passage (even with šta/ko, no Ekavian or Ijekavian markers) returns ""
        assertEquals("", SubtitleLang.detect(
                "Šta misliš ko je došao? Nije to ništa, dobro znam kako smo sve ovo već prošli, ali samo tako."));
    }

    private static List<Srt.Cue> buildCues(int headCount, String headText, int tailCount, String tailText) {
        List<Srt.Cue> cues = new ArrayList<>(headCount + tailCount);
        long t = 0;
        for (int i = 0; i < headCount; i++) {
            cues.add(new Srt.Cue(t, t + 2000, headText));
            t += 2000;
        }
        for (int i = 0; i < tailCount; i++) {
            cues.add(new Srt.Cue(t, t + 2000, tailText));
            t += 2000;
        }
        return cues;
    }
}
