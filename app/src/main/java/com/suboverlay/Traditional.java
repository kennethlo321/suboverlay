package com.suboverlay;

import android.icu.text.Transliterator;
import android.os.Build;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts between Simplified and Traditional Chinese.
 * On Android 10+ (API 29+), uses ICU Transliterator.
 * On Android 9 (API 28) or environments without ICU Transliterator, falls back to a compact (< 15 KB)
 * high-frequency character table covering common subtitle vocabulary (B12, B18).
 */
final class Traditional {
    private static final String ALSO_IN_BIG5 = "个来国会当体无万与号点听礼双医声归么优价儿党厂圣坏庄异怀怜惊扰机构极气洁确种离网胜荐虫触赶适宁吨愿复茧蚕";
    // ^ simplified, though Big5 has them too. Not 灶, 痴, 据, 杰, 范 and the like: those are right in Traditional as well
    private static final String FINE = "着裏台沉";                                    // Hong Kong usage: stays as it is

    // B18: Compact 1-to-1 unambiguous Simplified->Traditional pairs (each 2 chars = 1 pair) for Android 9 fallback.
    // Excludes context-ambiguous chars (后/只/里/发/干/面/台/着/沉/复/松/云/准/制/钟/历/系/冲/致/范/余/谷/伙/回/汇/脏/借/征/症/丑/斗/卷/舍/板/纤).
    private static final String FALLBACK_S2T_PAIRS =
            "这這个個们們来來时時会會说說国國学學为為电電视視频頻脑腦机機车車门門问問间間开開关關听聽见見觉覺欢歡乐樂爱愛让讓请請谢謝对對错錯"
            + "没沒还還进進过過边邊远遠选選择擇连連续續经經给給结結红紅绿綠蓝藍线線组組织織级級纸紙约約练練习習终終维維统統总總绝絕继繼编編"
            + "译譯话話语語读讀写寫认認识識记記许許设設计計试試证證词詞诉訴诊診该該详詳调調谈談谋謀谓謂谨謹议議论論评評课課谁誰误誤访訪诚誠"
            + "诺諾买買卖賣贵貴费費资資质質账賬败敗货貨贷貸贸貿赛賽赞贊赢贏赠贈赔賠赚賺赖賴题題额額风風飞飛饭飯饮飲饿餓馆館马馬"
            + "驾駕驶駛验驗骑騎骗騙惊驚鱼魚鲜鮮鸟鳥鸡雞鸣鳴鸭鴨鹅鵝麦麥黄黃齐齊齿齒龙龍龟龜"
            + "体體无無万萬与與号號点點礼禮双雙医醫声聲归歸么麼优優价價儿兒党黨厂廠圣聖坏壞庄莊异異怀懷怜憐扰擾构構极極气氣洁潔确確种種离離"
            + "网網胜勝荐薦虫蟲触觸赶趕适適宁寧吨噸愿願茧繭蚕蠶"
            + "动動务務劳勞势勢励勵劝勸办辦劲勁区區协協单單华華卫衛却卻压壓厌厭厕廁参參变變叠疊叹嘆吓嚇启啟吴吳员員响響哑啞唤喚丧喪"
            + "严嚴团團园園围圍图圖圆圓场場块塊坚堅坠墜坛壇坝壩坞塢坟墳壳殼处處备備够夠头頭夹夾夺奪奋奮奖獎奥奧妇婦妈媽妆妝娇嬌"
            + "娱娛婴嬰孙孫实實审審宽寬宠寵宝寶导導寻尋寿壽将將尔爾尘塵尝嘗层層属屬岁歲岛島峡峽岭嶺币幣帅帥师師帐帳带帶帮幫"
            + "广廣庆慶库庫应應庙廟废廢弃棄张張弥彌弹彈强強录錄彻徹径徑态態恋戀恳懇恶惡恼惱悬懸惧懼惨慘惭慚惯慣"
            + "愤憤懒懶戏戲战戰户戶扑撲托託执執扩擴扫掃扬揚护護报報担擔拟擬拥擁拦攔拨撥挂掛挡擋挣掙挤擠挥揮捞撈损損换換据據"
            + "携攜摄攝摆擺摇搖摊攤撑撐击擊敌敵数數断斷旧舊旷曠显顯晋晉晒曬晓曉暂暫术術杀殺杂雜权權条條"
            + "杨楊枪槍标標栋棟栏欄树樹样樣档檔桥橋梦夢检檢楼樓樱櫻横橫欧歐"
            + "残殘毁毀毕畢氢氫氧氧汉漢汤湯决決沟溝沪滬沥瀝沦淪沧滄泪淚泻瀉泼潑泽澤洒灑浅淺浆漿浇澆浊濁测測济濟"
            + "浑渾浓濃涂塗涌湧涛濤涨漲涩澀润潤涧澗净淨渐漸渔漁渗滲温溫湾灣湿濕溃潰溅濺滚滾满滿滤濾滥濫滨濱滩灘潜潛濒瀕"
            + "灭滅灯燈灵靈灾災灿燦炉爐炼煉烂爛烟煙烦煩烧燒热熱爷爺牵牽牺犧状狀犹猶独獨狭狹狮獅狱獄猎獵猪豬猫貓献獻"
            + "环環现現产產画畫当當疗療疯瘋皱皺监監盖蓋盘盤睁睜矿礦码碼砖磚础礎硕碩"
            + "祸禍称稱税稅稳穩积積穷窮窃竊窝窩竞競笔筆笼籠筛篩简簡篮籃筹籌签簽"
            + "类類粮糧紧緊纠糾纪紀纬緯纯純纲綱纳納纵縱纷紛纹紋纺紡纽紐绅紳细細绊絆绑綁绕繞绘繪绚絢络絡绞絞绩績绪緒绳繩绵綿绷繃综綜缓緩"
            + "缘緣缝縫缩縮缴繳罗羅罚罰罢罷耻恥职職联聯聘聘聪聰肾腎肿腫胀脹胁脅胆膽脉脈脚腳脱脫脸臉腊臘腾騰卧臥临臨兴興舰艦舱艙"
            + "艳豔艺藝节節苍蒼苏蘇苹蘋荣榮药藥获獲营營萧蕭萨薩葱蔥蔬蔬虑慮虚虛虽雖虾蝦蚁蟻蜡蠟补補袭襲装裝裤褲"
            + "观觀规規览覽订訂讨討训訓讯訊讲講讳諱讶訝讼訟讽諷诀訣诅詛诈詐诗詩诞誕询詢诱誘诲誨诸諸谅諒谊誼谍諜谎謊谐諧谜謎谣謠谦謙谬謬谭譚谱譜"
            + "丰豐贝貝贞貞负負贡貢财財责責贤賢贩販贪貪贫貧贬貶购購贮貯贯貫贱賤贴貼贺賀贼賊贾賈贿賄赋賦赌賭赏賞赐賜"
            + "趋趨跃躍踪蹤轧軋轨軌轩軒转轉轮輪软軟轰轟轻輕载載较較辅輔辆輛辈輩辉輝辑輯输輸辞辭辩辯"
            + "辽遼达達迁遷迈邁运運违違迟遲逊遜递遞逻邏遗遺遥遙邓鄧邮郵邻鄰郑鄭释釋"
            + "针針钉釘钓釣钢鋼钥鑰钦欽钩鉤钮鈕钱錢钻鑽铁鐵铃鈴铅鉛铜銅铝鋁铭銘银銀销銷锁鎖锅鍋锋鋒锡錫锦錦键鍵锻鍛镇鎮镜鏡链鏈长長"
            + "闪閃闭閉闯闖闰閏闷悶闹鬧闻聞阀閥阁閣阅閱阳陽阴陰阵陣阶階际際陆陸陈陳险險随隨隐隱难難"
            + "雾霧静靜韦韋韧韌韩韓韵韻页頁顶頂项項顺順须須顽頑顾顧顿頓颁頒颂頌预預领領颇頗颈頸颗顆颜顏颠顛飘飄"
            + "饥飢饰飾饱飽饲飼饶饒饺餃饼餅驭馭驱驅驳駁驻駐驼駝骂罵骄驕骚騷骤驟鬓鬢鲁魯鲤鯉鲸鯨鸿鴻鹰鷹龄齡";

    // Additional Traditional->Simplified mappings for many-to-one Traditional characters (B12, B18).
    private static final String FALLBACK_T2S_EXTRA =
            "後后裡里裏里髮发發发幹干乾干麵面臺台檯台颱台隻只鐘钟鍾钟雲云鬆松複复復复準准製制颳刮彙汇迴回夥伙穀谷鬱郁禦御餘余範范髒脏藉借"
            + "徵征癥症醜丑鬥斗捲卷捨舍闆板慄栗係系繫系縴纤衝冲緻致著着";

    private static final Map<Character, Character> S2T_MAP = new HashMap<>();
    private static final Map<Character, Character> T2S_MAP = new HashMap<>();

    static {
        for (int i = 0; i + 1 < FALLBACK_S2T_PAIRS.length(); i += 2) {
            char simp = FALLBACK_S2T_PAIRS.charAt(i);
            char trad = FALLBACK_S2T_PAIRS.charAt(i + 1);
            if (simp != trad) {
                S2T_MAP.putIfAbsent(simp, trad);
                T2S_MAP.putIfAbsent(trad, simp);
            }
        }
        for (int i = 0; i + 1 < FALLBACK_T2S_EXTRA.length(); i += 2) {
            char trad = FALLBACK_T2S_EXTRA.charAt(i);
            char simp = FALLBACK_T2S_EXTRA.charAt(i + 1);
            if (trad != simp) {
                T2S_MAP.put(trad, simp);
            }
        }
    }

    private static Transliterator converter, back;
    private static CharsetEncoder big5;
    private static boolean tried;

    private Traditional() {}

    static int fallbackTableBytes() {
        return FALLBACK_S2T_PAIRS.getBytes(StandardCharsets.UTF_8).length
                + FALLBACK_T2S_EXTRA.getBytes(StandardCharsets.UTF_8).length;
    }

    private static void ensureInit() {
        if (tried) return;
        tried = true;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                back = Transliterator.getInstance("Traditional-Simplified");
                converter = Transliterator.getInstance("Simplified-Traditional");
            }
            big5 = Charset.forName("Big5").newEncoder();
        } catch (Throwable notHere) {
            converter = null;
            back = null;
        }
    }

    static synchronized String of(String s) {
        if (s == null || s.isEmpty()) return s;
        ensureInit();
        if (converter == null) return fallbackToTraditional(s);
        boolean simplified = false, traditional = false;
        for (int i = 0; i < s.length() && !simplified; i++) simplified = simplified(s.charAt(i));
        if (!simplified) return s;
        for (int i = 0; i < s.length() && !traditional; i++) traditional = !simplified(s.charAt(i)) && traditional(s.charAt(i));
        // Whole, so that 头发 and 发现 come out right. A Traditional line with a slip in it: only the slip
        String all = traditional ? null : converter.transliterate(s);
        if (all != null && all.length() != s.length()) return all;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (all != null) out.append(FINE.indexOf(c) >= 0 ? c : all.charAt(i));
            else out.append(simplified(c) ? converter.transliterate(String.valueOf(c)) : c);
        }
        return out.toString();
    }

    /** B12: Converts Traditional Chinese to Simplified Chinese for zh-CN display. */
    static synchronized String toSimplified(String s) {
        if (s == null || s.isEmpty()) return s;
        ensureInit();
        if (back != null) {
            try {
                return back.transliterate(s);
            } catch (RuntimeException ignored) {}
        }
        return fallbackToSimplified(s);
    }

    /** B18: Compact fallback Simplified -> Traditional conversion for Android 9 (API 28). */
    static String fallbackToTraditional(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder out = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            Character mapped = FINE.indexOf(c) >= 0 ? null : S2T_MAP.get(c);
            if (mapped != null) {
                if (out == null) {
                    out = new StringBuilder(s.length());
                    out.append(s, 0, i);
                }
                out.append(mapped.charValue());
            } else if (out != null) {
                out.append(c);
            }
        }
        return out == null ? s : out.toString();
    }

    /** B12 & B18: Compact fallback Traditional -> Simplified conversion for Android 9 (API 28). */
    static String fallbackToSimplified(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder out = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            Character mapped = T2S_MAP.get(c);
            if (mapped != null) {
                if (out == null) {
                    out = new StringBuilder(s.length());
                    out.append(s, 0, i);
                }
                out.append(mapped.charValue());
            } else if (out != null) {
                out.append(c);
            }
        }
        return out == null ? s : out.toString();
    }

    /** Only ever simplified: not those that are right in both. */
    private static boolean simplified(char c) {
        if (c < 0x4E00 || c > 0x9FFF || FINE.indexOf(c) >= 0) return false;
        return ALSO_IN_BIG5.indexOf(c) >= 0 || (!big5.canEncode(c) && !converter.transliterate(String.valueOf(c)).equals(String.valueOf(c)));
    }

    /** Never found in Simplified. 著, 乾, 瞭, 藉 and 徵 are, now and then. */
    private static boolean traditional(char c) {
        return c >= 0x4E00 && c <= 0x9FFF && "著乾瞭藉徵".indexOf(c) < 0 && !back.transliterate(String.valueOf(c)).equals(String.valueOf(c));
    }

    static List<Srt.Cue> all(List<Srt.Cue> cues) {
        List<Srt.Cue> out = new ArrayList<>();
        for (Srt.Cue c : cues) out.add(new Srt.Cue(c.start, c.end, of(c.text)));
        return out;
    }

    static List<Srt.Cue> allSimplified(List<Srt.Cue> cues) {
        List<Srt.Cue> out = new ArrayList<>();
        for (Srt.Cue c : cues) out.add(new Srt.Cue(c.start, c.end, toSimplified(c.text)));
        return out;
    }
}
