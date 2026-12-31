package com.suboverlay;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lightweight, zero-dependency subtitle language detector for unlabeled / "und" tracks.
 * Checks script first (Chinese, Japanese, Korean, Thai, Hindi, Greek, Hebrew, Bengali, Tamil,
 * Arabic/Persian, Cyrillic languages), then scores Latin-script languages using common stopwords
 * and distinctive diacritics. Returns "" when text is too short or ambiguous (especially between
 * closely related language pairs/groups).
 */
final class SubtitleLang {
    private static final Pattern TIMECODE_LINE = Pattern.compile(
            "(?m)^(?:\\d+\\s*$|.*-->.*$|WEBVTT.*$|NOTE\\b.*$|STYLE\\b.*$|\\[Script Info\\].*$|[A-Za-z]+:\\s*.*$)");
    private static final Pattern TAGS = Pattern.compile("\\{[^}]*\\}|<[^>]*>");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}']+");

    private static final Set<String> BG_WORDS = set(
            "съм", "сме", "сте", "няма", "някой", "нещо", "нищо", "всичко", "всички", "защото",
            "къде", "кога", "какво", "който", "която", "което", "които", "това", "този", "тази",
            "тези", "мога", "трябва", "искам", "знам", "добре", "благодаря", "моля", "още", "вече",
            "сега", "тук", "много", "обаче", "дали", "ако", "че", "ще", "беше", "бяха", "бъде", "каза", "кажи");
    private static final Set<String> RU_WORDS = set(
            "это", "что", "как", "его", "она", "они", "мы", "вы", "мне", "меня", "тебя", "тебе",
            "вас", "вам", "нас", "нам", "нет", "есть", "был", "была", "было", "были", "будет", "буду",
            "можно", "нужно", "надо", "очень", "здесь", "сейчас", "потом", "почему", "когда", "куда",
            "откуда", "который", "которая", "всегда", "никогда", "только", "просто", "чтобы", "если",
            "уже", "еще", "ещё", "тоже", "теперь", "знаю", "хочу", "могу", "спасибо", "пожалуйста", "хорошо", "привет");
    private static final Set<String> MK_WORDS = set(
            "дека", "сум", "тој", "таа", "тие", "нема", "сакам", "еден", "една", "многу",
            "тогаш", "зошто", "кога", "каде", "во", "веќе", "уште", "тука", "благодарам", "молам");
    private static final Set<String> SR_CYR_WORDS = set(
            "није", "сам", "јесам", "смо", "сте", "овде", "ово", "шта", "зашто", "када",
            "где", "већ", "још", "било", "могу", "хвала", "њега", "њему", "који", "која", "хоћу");
    private static final Set<String> SR_LATIN_EKAVIAN = set(
            "gde", "ovde", "vreme", "čovek", "uvek", "lepo", "dete", "svet",
            "hteo", "deo", "nedelja", "videti", "mesto", "mleko", "hleb");
    private static final Set<String> BCMS_IJEKAVIAN = set(
            "gdje", "ovdje", "vrijeme", "čovjek", "uvijek", "lijepo", "dijete", "svijet",
            "htio", "dio", "vidjeti", "mjesto", "mlijeko");
    private static final Set<String> HR_FEATURE_WORDS = set(
            "tko", "netko", "nitko", "svatko", "tisuća", "tisuće", "tisuću",
            "tjedan", "tjedna", "tjedana", "uopće", "također", "glazba", "glazbu", "glazbe",
            "obitelj", "obitelji", "točno", "netočno", "vlak", "kruh", "tijekom", "sustav");
    private static final Set<String> BS_FEATURE_WORDS = set(
            "šta", "ko", "niko", "svako", "iko", "sedmica", "sedmice", "sedmicu",
            "hiljada", "hiljade", "hiljadu", "uopšte", "tačno", "netačno",
            "porodica", "porodice", "porodicu", "muzika", "muziku", "muzike",
            "vazduh", "tokom", "hljeb");
    private static final Set<String> SQ_CORRUPTED_WORDS = set(
            "tė", "nė", "ėshtė", "njė", "qė", "pėr", "mė", "unė", "kėtė",
            "kėtu", "shumė", "vetėm", "ēfarė", "janė", "atėherė", "nėse", "mirė",
            "pėrshėndetje", "ēdo", "gjithēka", "asgjė", "diēka");

    private static final Map<String, Set<String>> STOPWORDS = new HashMap<>();
    static {
        STOPWORDS.put("en", set("the", "and", "you", "that", "have", "for", "not", "with", "this", "but",
                "from", "they", "what", "are", "was", "were", "been", "will", "would", "there", "their",
                "about", "just", "know", "your", "here", "don't", "it's", "i'm", "we're", "can't", "you're",
                "she", "him", "her", "out", "all", "can", "going", "right", "think", "come", "want"));
        STOPWORDS.put("es", set("que", "los", "las", "una", "por", "para", "con", "pero", "como", "más",
                "todo", "está", "estoy", "tengo", "quiero", "esto", "aquí", "muy", "bien", "eres", "hacer",
                "algo", "ahora", "del", "nos", "ellos", "ella", "porque", "cuando", "donde", "siempre", "nada"));
        STOPWORDS.put("fr", set("je", "vous", "nous", "pas", "les", "des", "une", "est", "que", "qui",
                "dans", "pour", "avec", "sur", "mais", "tout", "plus", "c'est", "suis", "être", "ici",
                "elle", "ils", "sont", "cette", "mon", "ton", "bien", "faire", "rien", "toujours", "quoi"));
        STOPWORDS.put("de", set("ich", "nicht", "und", "die", "der", "das", "ist", "wir", "sie", "ein",
                "eine", "haben", "mit", "auf", "für", "aber", "auch", "noch", "was", "hier", "dich", "mich",
                "sind", "war", "kann", "mein", "dein", "wie", "wenn", "alles", "schon", "jetzt", "nur"));
        STOPWORDS.put("it", set("che", "non", "per", "una", "sono", "con", "come", "questo", "questa",
                "cosa", "tutto", "bene", "qui", "mio", "mia", "sei", "siamo", "anche", "molto", "sempre",
                "fatto", "fare", "perché", "grazie", "degli", "della", "nella", "alle", "loro", "quando", "dove"));
        STOPWORDS.put("nl", set("het", "een", "van", "niet", "dat", "ik", "je", "jij", "wij", "zijn",
                "maar", "voor", "met", "op", "aan", "ook", "naar", "wat", "hier", "hebben", "heeft", "kan",
                "nog", "geen", "waar", "alles", "mijn", "jouw", "zij", "hun", "moet", "gaan", "goed"));
        STOPWORDS.put("pl", set("nie", "się", "jest", "że", "to", "tak", "jak", "ale", "czy", "co",
                "na", "do", "dla", "mnie", "tego", "być", "tylko", "już", "tutaj", "bardzo", "wszystko",
                "jesteś", "jestem", "może", "teraz", "gdzie", "kiedy", "nigdy", "zawsze", "chcę", "wiem"));
        STOPWORDS.put("pt", set("não", "você", "para", "com", "uma", "que", "isso", "está", "estou",
                "como", "mais", "mas", "por", "aqui", "muito", "bem", "ele", "ela", "meu", "minha", "tudo",
                "fazer", "agora", "também", "dos", "das", "nós", "eles", "onde", "quando", "sempre", "nada"));
        STOPWORDS.put("cs", set("jsem", "jsi", "není", "ale", "jako", "když", "tak", "pro", "byl", "byla",
                "jsme", "který", "protože", "už", "tady", "co", "jsou", "všechno", "dobře", "teď", "kde",
                "nikdy", "vždycky", "chci", "vím", "můžeš", "musíme", "tohle", "tam", "můj", "moje",
                "děkuji", "prosím", "promiň", "nechci", "nevím", "jenom", "taky", "ještě", "proč"));
        STOPWORDS.put("sk", set("som", "si", "nie", "ale", "ako", "keď", "tak", "pre", "bol", "bola",
                "sme", "ktorý", "pretože", "už", "tu", "čo", "sú", "všetko", "dobre", "teraz", "kde",
                "nikdy", "vždy", "chcem", "viem", "môžeš", "musíme", "toto", "tam", "môj", "moja",
                "ďakujem", "prosím", "prepáč", "nechcem", "neviem", "iba", "tiež", "ešte", "prečo", "alebo"));
        STOPWORDS.put("tr", set("bir", "ve", "bu", "için", "değil", "ben", "sen", "ama", "çok", "var",
                "yok", "ne", "da", "de", "mi", "mı", "benim", "senin", "burada", "şimdi", "neden", "nasıl",
                "her", "şey", "gibi", "daha", "sonra", "olarak", "bunu", "bana", "sana", "evet", "hayır"));
        STOPWORDS.put("vi", set("không", "của", "và", "những", "người", "được", "một", "này", "trong",
                "cho", "với", "tôi", "anh", "em", "chúng", "ta", "rất", "đã", "đang", "sẽ", "cũng", "nhưng",
                "vì", "khi", "nào", "đâu", "làm", "gì", "biết", "muốn", "phải", "có", "là", "ở"));
        STOPWORDS.put("id", set("yang", "dan", "tidak", "ini", "itu", "untuk", "dengan", "dari", "akan",
                "ada", "saya", "aku", "kamu", "kau", "dia", "kita", "kami", "mereka", "sudah",
                "tapi", "kalau", "juga", "apa", "bagaimana", "di", "ke", "pada", "belum",
                "bisa", "karena", "saja", "harus", "nggak", "gak", "enggak", "banget", "gimana",
                "kalian", "udah", "butuh", "uang", "mobil", "kenapa"));
        STOPWORDS.put("ms", set("yang", "dan", "tidak", "ini", "itu", "untuk", "dengan", "dari", "akan",
                "ada", "saya", "aku", "kamu", "kau", "dia", "kita", "kami", "mereka", "sudah",
                "tapi", "kalau", "juga", "apa", "bagaimana", "di", "ke", "pada", "belum",
                "awak", "kerana", "sahaja", "mahu", "cakap", "macam", "duit", "daripada", "selepas", "mesti"));
        // New Latin-script languages
        STOPWORDS.put("ca", set("amb", "però", "més", "els", "les", "una", "per", "tot", "està", "estic",
                "tinc", "vull", "això", "aquí", "molt", "bé", "ets", "fer", "ara", "dels", "ens", "ells",
                "elles", "perquè", "quan", "sempre", "res", "aquest", "aquesta", "també", "només",
                "després", "abans", "llavors", "sóc", "són", "vaig", "gràcies", "meva", "teva", "nostre"));
        STOPWORDS.put("da", set("jeg", "det", "er", "ikke", "og", "til", "med", "på", "for", "han", "hun",
                "vi", "de", "som", "har", "var", "kan", "vil", "skal", "men", "her", "der", "hvor",
                "hvad", "mig", "dig", "sig", "meget", "noget", "nogen", "ved", "efter", "bliver", "blev",
                "gøre", "gør", "siger", "sagde", "måske", "altid", "aldrig", "lidt", "godt", "tilbage", "uden"));
        STOPWORDS.put("nb", set("jeg", "det", "er", "ikke", "og", "til", "med", "på", "for", "han", "hun",
                "vi", "de", "som", "har", "var", "kan", "vil", "skal", "men", "her", "der", "hvor",
                "hva", "meg", "deg", "seg", "veldig", "mye", "noe", "noen", "vet", "etter", "blir", "ble",
                "gjøre", "gjør", "sier", "sa", "kanskje", "alltid", "aldri", "litt", "bra", "tilbake", "uten", "dere"));
        STOPWORDS.put("et", set("olen", "oled", "oleme", "olete", "pole", "mitte", "aga", "kui", "kas",
                "mis", "kes", "kus", "miks", "kuidas", "siin", "seal", "nüüd", "juba", "veel", "ainult",
                "väga", "palju", "kõik", "midagi", "keegi", "selle", "seda", "need", "tema", "meie",
                "minu", "sinu", "oma", "peab", "saab", "tahan", "tean", "aitäh", "palun", "tere", "hästi", "sest", "või"));
        STOPWORDS.put("fi", set("olen", "olet", "olemme", "olette", "ovat", "ole", "ei", "en", "et", "emme",
                "mutta", "kun", "että", "jos", "mikä", "mitä", "kuka", "missä", "miksi", "kuinka", "miten",
                "täällä", "siellä", "nyt", "jo", "vielä", "vain", "hyvin", "paljon", "kaikki", "jotain",
                "joku", "tämä", "tätä", "nämä", "hän", "minä", "sinä", "minun", "sinun", "hänen",
                "pitää", "täytyy", "voin", "haluan", "tiedän", "kiitos", "anteeksi", "kyllä", "koska", "niin", "sitten"));
        STOPWORDS.put("hu", set("nem", "hogy", "egy", "van", "vagyok", "vagy", "vagyunk", "vannak", "volt",
                "lesz", "ez", "az", "ezt", "azt", "itt", "ott", "most", "már", "még", "csak", "nagyon",
                "minden", "semmi", "valami", "valaki", "senki", "miért", "hogyan", "mikor", "hol", "mert",
                "és", "akkor", "igen", "köszönöm", "kérem", "bocsánat", "szeretlek", "tudom", "akarom",
                "kell", "lehet", "nekem", "neked", "velem", "veled"));
        STOPWORDS.put("lt", set("ir", "kad", "tai", "bet", "yra", "esu", "esi", "esame", "buvo", "bus",
                "taip", "čia", "ten", "dabar", "jau", "dar", "tik", "labai", "viskas", "nieko", "kažkas",
                "kas", "kur", "kada", "kodėl", "kaip", "nes", "jei", "arba", "ačiū", "prašau", "atsiprašau",
                "gerai", "žinau", "noriu", "galiu", "turiu", "mano", "tavo", "mūsų", "jūsų", "mane", "tave", "mes", "labas"));
        STOPWORDS.put("lv", set("un", "bet", "vai", "ka", "tas", "tā", "šis", "šī", "ir", "esmu", "esi",
                "esam", "bija", "būs", "nē", "jā", "šeit", "tur", "tagad", "jau", "vēl", "tikai", "ļoti",
                "viss", "nekas", "kaut", "kas", "kur", "kad", "kāpēc", "kā", "jo", "ja", "paldies", "lūdzu",
                "atvaino", "labi", "zinu", "gribu", "varu", "man", "tev", "mēs", "jūs", "viņš", "viņa", "mans", "tavs", "sveiki"));
        STOPWORDS.put("ro", set("și", "şi", "este", "sunt", "ești", "eşti", "nu", "da", "dar", "sau", "că",
                "care", "ce", "cine", "unde", "când", "cum", "pe", "cu", "la", "în", "din", "pentru",
                "aici", "acolo", "acum", "deja", "încă", "doar", "foarte", "tot", "nimic", "ceva",
                "cineva", "nimeni", "dacă", "atunci", "mulțumesc", "mulţumesc", "rog", "scuze", "bine",
                "știu", "ştiu", "vreau", "pot", "trebuie", "meu", "mea", "tău", "noi", "voi", "bună"));
        STOPWORDS.put("sl", set("in", "je", "sem", "si", "smo", "ste", "so", "ni", "bil", "bila", "bilo",
                "bo", "boš", "bomo", "bodo", "ampak", "toda", "ali", "ker", "če", "ko", "kjer", "kje",
                "kdaj", "zakaj", "kako", "kaj", "kdo", "tukaj", "zdaj", "že", "še", "samo", "zelo", "vse",
                "nič", "nekaj", "nekdo", "nihče", "tisto", "moj", "moja", "tvoj", "tvoja", "hvala",
                "prosim", "oprosti", "dobro", "vem", "hočem", "želim", "lahko", "moram", "moraš", "živjo"));
        STOPWORDS.put("sq", set("dhe", "të", "në", "me", "për", "nga", "por", "ose", "që", "është", "jam",
                "jemi", "jeni", "janë", "ishte", "nuk", "jo", "po", "këtu", "atje", "tani", "tash", "ende",
                "vetëm", "shumë", "gjithçka", "asgjë", "diçka", "dikush", "askush", "çfarë", "kush", "ku",
                "kur", "pse", "sepse", "nëse", "atëherë", "faleminderit", "lutem", "më", "fal", "mirë",
                "dua", "mund", "duhet", "ata", "ato", "përshëndetje"));
        STOPWORDS.put("sv", set("och", "att", "det", "är", "jag", "inte", "ett", "som", "för", "med", "på",
                "till", "av", "har", "var", "kan", "ska", "skulle", "vill", "måste", "men", "eller", "om",
                "när", "varför", "hur", "vad", "vem", "här", "där", "nu", "redan", "fortfarande", "bara",
                "mycket", "allt", "inget", "något", "någon", "ingen", "oss", "dem", "mitt", "ditt", "vår",
                "tack", "förlåt", "hej", "bra", "vet", "kanske", "alltid", "aldrig", "eftersom", "också", "tillbaka", "utan"));
        // Closely related BCMS Latin group: shared core words in all three so ambiguous text returns ""
        STOPWORDS.put("hr", set("je", "sam", "nije", "što", "ali", "ovo", "tako", "samo", "dobro", "kako",
                "nešto", "ništa", "zašto", "može", "znam", "smo", "ste", "već", "još", "hvala", "molim",
                "tko", "netko", "nitko", "svatko", "gdje", "ovdje", "vrijeme", "čovjek", "uvijek", "lijepo",
                "dijete", "svijet", "mlijeko", "vidjeti", "mjesto", "tisuću", "tjedan", "kruh", "vlak", "glazba", "kazalište", "općenito"));
        STOPWORDS.put("bs", set("je", "sam", "nije", "što", "šta", "ali", "ovo", "tako", "samo", "dobro", "kako",
                "nešto", "ništa", "zašto", "može", "znam", "smo", "ste", "već", "još", "hvala", "molim",
                "gdje", "ovdje", "vrijeme", "čovjek", "uvijek", "lijepo", "dijete", "svijet", "vidjeti", "mjesto",
                "sedmica", "hiljada", "muzika", "pozorište", "lahko", "kahva", "baš", "merhaba"));
        STOPWORDS.put("sr", set("je", "sam", "nije", "što", "šta", "ali", "ovo", "tako", "samo", "dobro", "kako",
                "nešto", "ništa", "zašto", "može", "znam", "smo", "ste", "već", "još", "hvala", "molim",
                "gde", "ovde", "vreme", "čovek", "uvek", "lepo", "dete", "svet", "mleko",
                "hiljada", "nedelja", "hleb", "voz", "muzika", "pozorište", "hteo", "deo", "videti", "mesto"));
    }

    private SubtitleLang() {}

    private static Set<String> set(String... words) {
        return new HashSet<>(Arrays.asList(words));
    }

    static boolean needsDetection(String language) {
        if (language == null) return true;
        String c = language.trim().toLowerCase(Locale.ROOT);
        return c.isEmpty() || "und".equals(c) || "unknown".equals(c) || "unk".equals(c);
    }

    /**
     * Detects language from parsed subtitle cues (samples up to the first 30 cues, then falls back
     * to up to 300 evenly spaced cues across the full track when the first pass is "", "id", or "ms").
     */
    static String detectFromCues(List<Srt.Cue> cues) {
        if (cues == null || cues.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(cues.size(), 30);
        for (int i = 0; i < limit && sb.length() < 4000; i++) {
            String t = cues.get(i).text;
            if (t != null && !t.isEmpty()) sb.append(t).append('\n');
        }
        String first = detect(sb.toString());
        if (cues.size() <= 30
                || (!first.isEmpty() && !"id".equals(first) && !"ms".equals(first))) {
            return first;
        }
        int size = cues.size();
        int sampleCount = Math.min(size, 300);
        StringBuilder wide = new StringBuilder();
        for (int i = 0; i < sampleCount && wide.length() < 40000; i++) {
            int idx = sampleCount == size ? i : (int) ((long) i * (size - 1) / (sampleCount - 1));
            String t = cues.get(idx).text;
            if (t != null && !t.isEmpty()) wide.append(t).append('\n');
        }
        String second = detect(wide.toString());
        if ("hr".equals(second) || "bs".equals(second) || "sr".equals(second)
                || "id".equals(second) || "ms".equals(second)) {
            return second;
        }
        return first;
    }

    /** Detects language from raw subtitle head text (SRT / VTT / ASS / plain dialogue). */
    static String detectFromRawSubtitle(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        List<Srt.Cue> parsed = Srt.parse(raw);
        if (!parsed.isEmpty()) {
            return detectFromCues(parsed);
        }
        // Fallback: strip headers/timestamps/tags directly
        String cleaned = TIMECODE_LINE.matcher(raw).replaceAll(" ");
        cleaned = TAGS.matcher(cleaned).replaceAll(" ");
        return detect(cleaned);
    }

    /** Detects ISO 639-1 language code from plain dialogue text, or "" if unknown/too short. */
    static String detect(String text) {
        if (text == null || text.isEmpty()) return "";
        String clean = TAGS.matcher(text).replaceAll(" ");

        int cjk = 0, kana = 0, hangul = 0, thai = 0, devanagari = 0;
        int greek = 0, hebrew = 0, bengali = 0, tamil = 0;
        int arabic = 0, faUnique = 0, faKafYeh = 0, arKafYeh = 0;
        int cyrillic = 0, kkUnique = 0, ukSpecific = 0, mkUnique = 0, srUnique = 0;
        int srMkShared = 0, ruOnly = 0, hardSign = 0;
        int latin = 0;

        for (int i = 0; i < clean.length(); i++) {
            char ch = clean.charAt(i);
            if ((ch >= '\u3040' && ch <= '\u309F') || (ch >= '\u30A0' && ch <= '\u30FF')) {
                kana++;
            } else if ((ch >= '\uAC00' && ch <= '\uD7AF') || (ch >= '\u1100' && ch <= '\u11FF')
                    || (ch >= '\u3130' && ch <= '\u318F')) {
                hangul++;
            } else if ((ch >= '\u4E00' && ch <= '\u9FFF') || (ch >= '\u3400' && ch <= '\u4DBF')) {
                cjk++;
            } else if (ch >= '\u0E00' && ch <= '\u0E7F') {
                thai++;
            } else if (ch >= '\u0900' && ch <= '\u097F') {
                devanagari++;
            } else if ((ch >= '\u0370' && ch <= '\u03FF') || (ch >= '\u1F00' && ch <= '\u1FFF')) {
                if (Character.isLetter(ch)) greek++;
            } else if (ch >= '\u0590' && ch <= '\u05FF') {
                hebrew++;
            } else if (ch >= '\u0980' && ch <= '\u09FF') {
                bengali++;
            } else if (ch >= '\u0B80' && ch <= '\u0BFF') {
                tamil++;
            } else if (((ch >= '\u0600' && ch <= '\u06FF') || (ch >= '\u0750' && ch <= '\u077F')
                    || (ch >= '\u08A0' && ch <= '\u08FF') || (ch >= '\uFB50' && ch <= '\uFDFF')
                    || (ch >= '\uFE70' && ch <= '\uFEFF')) && Character.isLetter(ch)) {
                arabic++;
                if (ch == '\u067E' || ch == '\u0686' || ch == '\u0698' || ch == '\u06AF') {
                    faUnique++; // پ چ ژ گ
                } else if (ch == '\u06A9' || ch == '\u06CC') {
                    faKafYeh++; // ک ی
                } else if (ch == '\u0643' || ch == '\u064A') {
                    arKafYeh++; // ك ي
                }
            } else if (ch >= '\u0400' && ch <= '\u04FF') {
                cyrillic++;
                char lo = Character.toLowerCase(ch);
                if (lo == '\u04D9' || lo == '\u0493' || lo == '\u049B' || lo == '\u04A3'
                        || lo == '\u04E9' || lo == '\u04B1' || lo == '\u04AF' || lo == '\u04BB') {
                    kkUnique++; // ә ғ қ ң ө ұ ү һ
                } else if (lo == '\u0456' || lo == '\u0457' || lo == '\u0454' || lo == '\u0491') {
                    ukSpecific++; // і ї є ґ
                } else if (lo == '\u0453' || lo == '\u045C' || lo == '\u0455') {
                    mkUnique++; // ѓ ќ ѕ
                } else if (lo == '\u0452' || lo == '\u045B') {
                    srUnique++; // ђ ћ
                } else if (lo == '\u0458' || lo == '\u0459' || lo == '\u045A' || lo == '\u045F') {
                    srMkShared++; // ј љ њ џ
                } else if (lo == '\u044B' || lo == '\u044D' || lo == '\u0451') {
                    ruOnly++; // ы э ё
                } else if (lo == '\u044A') {
                    hardSign++; // ъ
                }
            } else if (Character.isLetter(ch)) {
                latin++;
            }
        }

        int total = cjk + kana + hangul + thai + devanagari + greek + hebrew
                + bengali + tamil + arabic + cyrillic + latin;
        if (total < 10) return "";

        // 1. Non-Latin script checks
        if (kana >= 3 && (kana + cjk) * 3 >= total) return "ja";
        if (hangul >= 6 && hangul * 2 >= total) return "ko";
        if (cjk >= 6 && cjk * 2 >= total) return "zh";
        if (thai >= 8 && thai * 2 >= total) return "th";
        if (devanagari >= 8 && devanagari * 2 >= total) return "hi";
        if (greek >= 8 && greek * 2 >= total) return "el";
        if (hebrew >= 8 && hebrew * 2 >= total) return "he";
        if (bengali >= 8 && bengali * 2 >= total) return "bn";
        if (tamil >= 8 && tamil * 2 >= total) return "ta";
        if (arabic >= 8 && arabic * 2 >= total) {
            return (faUnique > 0 || (faKafYeh > 0 && faKafYeh >= arKafYeh)) ? "fa" : "ar";
        }
        if (cyrillic >= 8 && cyrillic * 2 >= total) {
            return classifyCyrillic(clean, kkUnique, ukSpecific, mkUnique, srUnique, srMkShared, ruOnly, hardSign);
        }

        // 2. Latin-script language scoring
        if (latin * 2 < total) return "";
        return scoreLatin(clean);
    }

    private static String classifyCyrillic(String text, int kkUnique, int ukSpecific, int mkUnique,
            int srUnique, int srMkShared, int ruOnly, int hardSign) {
        if (kkUnique > 0) return "kk";
        if (ukSpecific > 0) return "uk";
        if (mkUnique > 0 && srUnique == 0) return "mk";
        if (srUnique > 0 && mkUnique == 0) return "sr";

        String[] tokens = NON_WORD.split(text.toLowerCase(Locale.ROOT));
        if (srMkShared > 0 || (mkUnique > 0 && srUnique > 0)) {
            int mkScore = mkUnique * 3;
            int srScore = srUnique * 3;
            for (String w : tokens) {
                if (w.isEmpty()) continue;
                if (MK_WORDS.contains(w)) mkScore += 2;
                if (SR_CYR_WORDS.contains(w)) srScore += 2;
            }
            if (mkScore >= 2 && mkScore >= srScore + 2) return "mk";
            if (srScore >= 2 && srScore >= mkScore + 2) return "sr";
            return "";
        }

        if (ruOnly > 0) return "ru";

        int bgScore = hardSign * 3;
        int ruScore = 0;
        for (String w : tokens) {
            if (w.isEmpty()) continue;
            if (BG_WORDS.contains(w)) bgScore += 2;
            if (RU_WORDS.contains(w)) ruScore += 2;
        }
        if (bgScore >= 4 && bgScore >= ruScore + 2) return "bg";
        return "ru";
    }

    private static boolean areCloseSiblings(String a, String b) {
        if (a == null || b == null || a.equals(b)) return false;
        if (("hr".equals(a) || "bs".equals(a) || "sr".equals(a))
                && ("hr".equals(b) || "bs".equals(b) || "sr".equals(b))) return true;
        if (("da".equals(a) && "nb".equals(b)) || ("nb".equals(a) && "da".equals(b))) return true;
        return ("cs".equals(a) && "sk".equals(b)) || ("sk".equals(a) && "cs".equals(b));
    }

    private static String scoreLatin(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        String[] tokens = NON_WORD.split(lower);
        int wordCount = 0;
        int srEkavianCount = 0;
        int bcmsIjekavianCount = 0;
        int hrFeatureCount = 0;
        int bsFeatureCount = 0;
        int sqCorruptedHits = 0;
        int sqCoreHits = 0;
        Map<String, Integer> scores = new HashMap<>();
        for (String lang : STOPWORDS.keySet()) scores.put(lang, 0);

        for (String w : tokens) {
            if (w.isEmpty()) continue;
            wordCount++;
            if (SR_LATIN_EKAVIAN.contains(w)) srEkavianCount++;
            if (BCMS_IJEKAVIAN.contains(w)) bcmsIjekavianCount++;
            if (HR_FEATURE_WORDS.contains(w)) hrFeatureCount++;
            if (BS_FEATURE_WORDS.contains(w)) bsFeatureCount++;
            if (SQ_CORRUPTED_WORDS.contains(w)) {
                sqCorruptedHits++;
                add(scores, "sq", 2);
            }
            for (Map.Entry<String, Set<String>> e : STOPWORDS.entrySet()) {
                if (e.getValue().contains(w)) {
                    scores.put(e.getKey(), scores.get(e.getKey()) + 2);
                    if ("sq".equals(e.getKey())) sqCoreHits++;
                }
            }
        }
        if (wordCount < 4) return "";
        boolean looksCorruptedSq = sqCorruptedHits >= 2 || (sqCorruptedHits >= 1 && sqCoreHits >= 1);

        // Distinctive diacritics / characters bonus
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            switch (c) {
                case 'ß':
                    add(scores, "de", 4);
                    break;
                case 'ñ': case '¿': case '¡':
                    add(scores, "es", 4);
                    break;
                case 'œ':
                    add(scores, "fr", 4);
                    break;
                case 'ã':
                    add(scores, "pt", 4);
                    break;
                case 'õ':
                    add(scores, "pt", 2);
                    add(scores, "et", 2);
                    break;
                case 'ł': case 'ń': case 'ś': case 'ź': case 'ż':
                    add(scores, "pl", 3);
                    break;
                case 'ą': case 'ę':
                    add(scores, "pl", 2);
                    add(scores, "lt", 1);
                    break;
                case 'ć':
                    add(scores, "pl", 2);
                    add(scores, "hr", 1);
                    add(scores, "bs", 1);
                    add(scores, "sr", 1);
                    break;
                case 'ř': case 'ě': case 'ů':
                    add(scores, "cs", 4);
                    break;
                case 'ľ': case 'ĺ': case 'ŕ': case 'ô':
                    add(scores, "sk", 4);
                    break;
                case 'ď': case 'ť': case 'ň':
                    add(scores, "cs", 2);
                    add(scores, "sk", 2);
                    break;
                case 'ğ': case 'ı':
                    add(scores, "tr", 4);
                    break;
                case 'ş':
                    add(scores, "tr", 3);
                    add(scores, "ro", 1);
                    break;
                case 'ș': case 'ț':
                    add(scores, "ro", 4);
                    break;
                case 'ţ':
                    add(scores, "ro", 3);
                    break;
                case 'ă':
                    add(scores, "vi", 2);
                    add(scores, "ro", 2);
                    break;
                case 'đ':
                    add(scores, "vi", 2);
                    add(scores, "hr", 1);
                    add(scores, "bs", 1);
                    add(scores, "sr", 1);
                    break;
                case 'ơ': case 'ư':
                case 'ệ': case 'ế': case 'ề': case 'ể': case 'ễ':
                case 'ộ': case 'ố': case 'ồ': case 'ổ': case 'ỗ':
                case 'ợ': case 'ớ': case 'ờ': case 'ở': case 'ỡ':
                case 'ự': case 'ứ': case 'ừ': case 'ử': case 'ữ':
                case 'ặ': case 'ắ': case 'ằ': case 'ẳ': case 'ẵ':
                case 'ậ': case 'ấ': case 'ầ': case 'ẩ': case 'ẫ':
                case 'ả': case 'ạ': case 'ẻ': case 'ẽ': case 'ẹ': case 'ỉ': case 'ĩ': case 'ị':
                case 'ỏ': case 'ọ': case 'ủ': case 'ũ': case 'ụ': case 'ỷ': case 'ỹ': case 'ỵ':
                    add(scores, "vi", 3);
                    break;
                case 'ő': case 'ű':
                    add(scores, "hu", 4);
                    break;
                case 'ė':
                    add(scores, looksCorruptedSq ? "sq" : "lt", looksCorruptedSq ? 3 : 4);
                    break;
                case 'į': case 'ų':
                    add(scores, "lt", 4);
                    break;
                case 'ē':
                    add(scores, looksCorruptedSq ? "sq" : "lv", looksCorruptedSq ? 1 : 4);
                    break;
                case 'ā': case 'ī': case 'ģ': case 'ķ': case 'ļ': case 'ņ':
                    add(scores, "lv", 4);
                    break;
                case 'ū':
                    add(scores, "lt", 2);
                    add(scores, "lv", 2);
                    break;
                case 'æ': case 'ø':
                    add(scores, "da", 2);
                    add(scores, "nb", 2);
                    break;
                case 'å':
                    add(scores, "da", 1);
                    add(scores, "nb", 1);
                    add(scores, "sv", 2);
                    break;
                case 'ë':
                    add(scores, "sq", 3);
                    break;
                case 'ä': case 'ö':
                    add(scores, "de", 1);
                    add(scores, "tr", 1);
                    add(scores, "fi", 1);
                    add(scores, "et", 1);
                    add(scores, "sv", 1);
                    break;
                case 'ü':
                    add(scores, "de", 1);
                    add(scores, "tr", 1);
                    add(scores, "et", 1);
                    add(scores, "hu", 1);
                    break;
                case 'ç':
                    add(scores, "fr", 1);
                    add(scores, "pt", 1);
                    add(scores, "tr", 1);
                    add(scores, "ca", 1);
                    add(scores, "sq", 1);
                    break;
                case 'è': case 'ò':
                    add(scores, "it", 1);
                    add(scores, "fr", 1);
                    add(scores, "ca", 1);
                    break;
                case 'ì':
                    add(scores, "it", 1);
                    add(scores, "fr", 1);
                    break;
                case 'î':
                    add(scores, "ro", 2);
                    break;
                default:
                    break;
            }
        }

        String bestLang = "";
        String secondLang = "";
        int bestScore = 0;
        int secondScore = 0;
        for (Map.Entry<String, Integer> e : scores.entrySet()) {
            int sc = e.getValue();
            if (sc > bestScore) {
                secondScore = bestScore;
                secondLang = bestLang;
                bestScore = sc;
                bestLang = e.getKey();
            } else if (sc > secondScore) {
                secondScore = sc;
                secondLang = e.getKey();
            }
        }

        // Indonesian / Malay: shared vocabulary scores both; classify as ms only when Malay-unique words clearly appear, otherwise default to id
        if ("id".equals(bestLang) || "ms".equals(bestLang)) {
            int idScore = scores.get("id");
            int msScore = scores.get("ms");
            int otherBest = 0;
            for (Map.Entry<String, Integer> e : scores.entrySet()) {
                String k = e.getKey();
                if (!"id".equals(k) && !"ms".equals(k) && e.getValue() > otherBest) {
                    otherBest = e.getValue();
                }
            }
            if (bestScore < 4 || bestScore - otherBest < 2) return "";
            return msScore >= idScore + 4 ? "ms" : "id";
        }

        // BCMS (Croatian / Bosnian / Serbian Latin): disambiguate using Ekavian and hr/bs feature words
        // once BCMS clearly beats non-BCMS languages, without requiring a total-score gap among hr/bs/sr
        if ("hr".equals(bestLang) || "bs".equals(bestLang) || "sr".equals(bestLang)) {
            int otherBest = 0;
            for (Map.Entry<String, Integer> e : scores.entrySet()) {
                String k = e.getKey();
                if (!"hr".equals(k) && !"bs".equals(k) && !"sr".equals(k) && e.getValue() > otherBest) {
                    otherBest = e.getValue();
                }
            }
            if (bestScore < 4 || bestScore - otherBest < 2) return "";
            if (srEkavianCount >= 2 && srEkavianCount >= bcmsIjekavianCount + 2
                    && srEkavianCount >= bcmsIjekavianCount * 2) {
                return "sr";
            }
            if (hrFeatureCount >= 2 && hrFeatureCount >= bsFeatureCount * 2) {
                return "hr";
            }
            if (bsFeatureCount >= 2 && bsFeatureCount >= hrFeatureCount * 2 && bcmsIjekavianCount >= 1) {
                return "bs";
            }
            return "";
        }

        // Require clear signal and margin over runner-up; stricter margin for close sibling languages
        if (bestScore < 4) return "";
        int minMargin = areCloseSiblings(bestLang, secondLang) ? 4 : 2;
        if (bestScore - secondScore < minMargin) return "";
        return bestLang;
    }

    /**
     * Repairs Albanian subtitles corrupted by converting windows-1252 bytes as windows-1257
     * (ë -> ė, ç -> ē, and uppercase equivalents). Applied only when language is sq and cues
     * contain ė/ē without any genuine ë/Ë; never modifies Lithuanian, Latvian, or other languages.
     */
    static List<Srt.Cue> repairCorruptedAlbanian(String langCode, List<Srt.Cue> cues) {
        if (cues == null || cues.isEmpty() || !"sq".equals(Pick.lang(langCode))) return cues;
        boolean hasCorrupted = false;
        for (Srt.Cue c : cues) {
            String t = c.text;
            if (t == null) continue;
            for (int i = 0; i < t.length(); i++) {
                char ch = t.charAt(i);
                if (ch == 'ë' || ch == 'Ë') return cues;
                if (ch == 'ė' || ch == 'Ė' || ch == 'ē' || ch == 'Ē') hasCorrupted = true;
            }
        }
        if (!hasCorrupted) return cues;
        List<Srt.Cue> out = new ArrayList<>(cues.size());
        for (Srt.Cue c : cues) {
            out.add(new Srt.Cue(c.start, c.end, replaceCorruptedAlbanianChars(c.text)));
        }
        return out;
    }

    private static String replaceCorruptedAlbanianChars(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder sb = null;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            char rep = ch;
            if (ch == 'ė') rep = 'ë';
            else if (ch == 'Ė') rep = 'Ë';
            else if (ch == 'ē') rep = 'ç';
            else if (ch == 'Ē') rep = 'Ç';
            if (rep != ch) {
                if (sb == null) {
                    sb = new StringBuilder(s.length());
                    sb.append(s, 0, i);
                }
                sb.append(rep);
            } else if (sb != null) {
                sb.append(ch);
            }
        }
        return sb == null ? s : sb.toString();
    }

    private static void add(Map<String, Integer> scores, String lang, int delta) {
        Integer cur = scores.get(lang);
        if (cur != null) scores.put(lang, cur + delta);
    }
}
