package com.suboverlay;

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
 * Checks script first (Chinese, Japanese, Korean, Thai, Hindi, Russian, Ukrainian),
 * then scores Latin-script languages using common stopwords and distinctive diacritics.
 * Returns "" when the text is too short or ambiguous.
 */
final class SubtitleLang {
    private static final Pattern TIMECODE_LINE = Pattern.compile(
            "(?m)^(?:\\d+\\s*$|.*-->.*$|WEBVTT.*$|NOTE\\b.*$|STYLE\\b.*$|\\[Script Info\\].*$|[A-Za-z]+:\\s*.*$)");
    private static final Pattern TAGS = Pattern.compile("\\{[^}]*\\}|<[^>]*>");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}']+");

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
                "nikdy", "vždycky", "chci", "vím", "můžeš", "musíme", "tohle", "tam", "můj", "moje"));
        STOPWORDS.put("tr", set("bir", "ve", "bu", "için", "değil", "ben", "sen", "ama", "çok", "var",
                "yok", "ne", "da", "de", "mi", "mı", "benim", "senin", "burada", "şimdi", "neden", "nasıl",
                "her", "şey", "gibi", "daha", "sonra", "olarak", "bunu", "bana", "sana", "evet", "hayır"));
        STOPWORDS.put("vi", set("không", "của", "và", "những", "người", "được", "một", "này", "trong",
                "cho", "với", "tôi", "anh", "em", "chúng", "ta", "rất", "đã", "đang", "sẽ", "cũng", "nhưng",
                "vì", "khi", "nào", "đâu", "làm", "gì", "biết", "muốn", "phải", "có", "là", "ở"));
        STOPWORDS.put("id", set("yang", "dan", "tidak", "ini", "itu", "untuk", "dengan", "dari", "akan",
                "ada", "saya", "aku", "kamu", "kau", "dia", "kita", "kami", "mereka", "bisa", "sudah",
                "tapi", "kalau", "karena", "saja", "juga", "apa", "bagaimana", "di", "ke", "pada", "harus", "belum"));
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

    /** Detects language from parsed subtitle cues (samples up to the first 30 cues). */
    static String detectFromCues(List<Srt.Cue> cues) {
        if (cues == null || cues.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int limit = Math.min(cues.size(), 30);
        for (int i = 0; i < limit && sb.length() < 4000; i++) {
            String t = cues.get(i).text;
            if (t != null && !t.isEmpty()) sb.append(t).append('\n');
        }
        return detect(sb.toString());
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
        int cyrillic = 0, ukSpecific = 0, latin = 0;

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
            } else if (ch >= '\u0400' && ch <= '\u04FF') {
                cyrillic++;
                char lo = Character.toLowerCase(ch);
                if (lo == '\u0456' || lo == '\u0457' || lo == '\u0454' || lo == '\u0491') {
                    ukSpecific++; // і, ї, є, ґ
                }
            } else if (Character.isLetter(ch)) {
                latin++;
            }
        }

        int total = cjk + kana + hangul + thai + devanagari + cyrillic + latin;
        if (total < 10) return "";

        // 1. Non-Latin script checks
        if (kana >= 3 && (kana + cjk) * 3 >= total) return "ja";
        if (hangul >= 6 && hangul * 2 >= total) return "ko";
        if (cjk >= 6 && cjk * 2 >= total) return "zh";
        if (thai >= 8 && thai * 2 >= total) return "th";
        if (devanagari >= 8 && devanagari * 2 >= total) return "hi";
        if (cyrillic >= 8 && cyrillic * 2 >= total) {
            return ukSpecific > 0 ? "uk" : "ru";
        }

        // 2. Latin-script language scoring
        if (latin * 2 < total) return "";
        return scoreLatin(clean);
    }

    private static String scoreLatin(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        String[] tokens = NON_WORD.split(lower);
        int wordCount = 0;
        Map<String, Integer> scores = new HashMap<>();
        for (String lang : STOPWORDS.keySet()) scores.put(lang, 0);

        for (String w : tokens) {
            if (w.isEmpty()) continue;
            wordCount++;
            for (Map.Entry<String, Set<String>> e : STOPWORDS.entrySet()) {
                if (e.getValue().contains(w)) {
                    scores.put(e.getKey(), scores.get(e.getKey()) + 2);
                }
            }
        }
        if (wordCount < 4) return "";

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
                case 'ã': case 'õ':
                    add(scores, "pt", 4);
                    break;
                case 'ą': case 'ć': case 'ę': case 'ł': case 'ń': case 'ś': case 'ź': case 'ż':
                    add(scores, "pl", 3);
                    break;
                case 'ř': case 'ě': case 'ů': case 'č': case 'š': case 'ž': case 'ď': case 'ť': case 'ň':
                    add(scores, "cs", 3);
                    break;
                case 'ğ': case 'ş': case 'ı':
                    add(scores, "tr", 4);
                    break;
                case 'ă': case 'đ': case 'ơ': case 'ư':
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
                case 'ä': case 'ö': case 'ü':
                    add(scores, "de", 1);
                    add(scores, "tr", 1);
                    break;
                case 'ç':
                    add(scores, "fr", 1);
                    add(scores, "pt", 1);
                    add(scores, "tr", 1);
                    break;
                case 'è': case 'ò': case 'ì':
                    add(scores, "it", 1);
                    add(scores, "fr", 1);
                    break;
                default:
                    break;
            }
        }

        String bestLang = "";
        int bestScore = 0;
        int secondScore = 0;
        for (Map.Entry<String, Integer> e : scores.entrySet()) {
            int sc = e.getValue();
            if (sc > bestScore) {
                secondScore = bestScore;
                bestScore = sc;
                bestLang = e.getKey();
            } else if (sc > secondScore) {
                secondScore = sc;
            }
        }

        // Require clear signal and margin over runner-up; otherwise stay unknown
        if (bestScore < 4) return "";
        if (bestScore - secondScore < 2) return "";
        return bestLang;
    }

    private static void add(Map<String, Integer> scores, String lang, int delta) {
        Integer cur = scores.get(lang);
        if (cur != null) scores.put(lang, cur + delta);
    }
}
