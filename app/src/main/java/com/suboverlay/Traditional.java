package com.suboverlay;

import android.icu.text.Transliterator;
import android.os.Build;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts between Simplified and Traditional Chinese.
 * On Android 10+ (API 29+), uses ICU Transliterator with document/batch-level Simplified detection
 * and a compact longest-match-first phrase fix table for known ICU conversion mistakes.
 * On Android 9 (API 28) or environments without ICU Transliterator, falls back to a compact (< 15 KB)
 * high-frequency character table covering common subtitle vocabulary (B12, B18).
 */
final class Traditional {
    private static final String ALSO_IN_BIG5 = "个来国会当体无万与号点听礼双医声归么优价儿党厂圣坏庄异怀怜惊扰机构极气洁确种离网胜荐虫触赶适宁吨愿复茧蚕";
    // ^ simplified, though Big5 has them too. Not 灶, 痴, 据, 杰, 范 and the like: those are right in Traditional as well
    private static final String FINE = "裏台沉";                                      // Hong Kong usage: stays as it is (着 -> 著 in Taiwan)

    // B18: Compact 1-to-1 unambiguous Simplified->Traditional pairs (each 2 chars = 1 pair) for Android 9 fallback.
    // Excludes context-ambiguous chars (后/只/里/发/干/面/台/沉/复/松/云/准/制/钟/历/系/冲/致/范/余/谷/伙/回/汇/脏/借/征/症/丑/斗/卷/舍/板/纤).
    private static final String FALLBACK_S2T_PAIRS =
            "着著这這个個们們来來时時会會说說国國学學为為电電视視频頻脑腦机機车車门門问問间間开開关關听聽见見觉覺欢歡乐樂爱愛让讓请請谢謝对對错錯"
            + "没沒还還进進过過边邊远遠选選择擇连連续續经經给給结結红紅绿綠蓝藍线線组組织織级級纸紙约約练練习習终終维維统統总總绝絕继繼编編"
            + "译譯话話语語读讀写寫认認识識记記许許设設计計试試证證词詞诉訴诊診该該详詳调調谈談谋謀谓謂谨謹议議论論评評课課谁誰误誤访訪诚誠"
            + "诺諾买買卖賣贵貴费費资資质質账帳败敗货貨贷貸贸貿赛賽赞贊赢贏赠贈赔賠赚賺赖賴题題额額风風飞飛饭飯饮飲饿餓馆館马馬"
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
            + "饥飢饰飾饱飽饲飼饶饒饺餃饼餅驭馭驱驅驳駁驻駐驼駝骂罵骄驕骚騷骤驟鬓鬢鲁魯鲤鯉鲸鯨鸿鴻鹰鷹龄齡"
            + "伤傷仅僅仆僕从從仓倉仪儀亿億众眾伞傘伟偉传傳伦倫伪偽佣傭侠俠侣侶侦偵侧側侨僑俭儉债債倾傾偿償储儲"
            + "兑兌兰蘭养養兽獸册冊军軍农農冯馮冻凍况況凄淒凉涼减減凑湊凛凜凤鳳凭憑凯凱凿鑿刘劉则則刚剛创創删刪剂劑剑劍剥剝剧劇"
            + "勋勳匀勻匮匱卢盧厅廳厉厲厢廂厦廈厨廚厮廝县縣叙敘叽嘰吗嗎呐吶呕嘔呛嗆呜嗚咏詠咙嚨哗嘩哟喲乔喬喷噴嘱囑"
            + "垒壘垦墾垫墊堕墮墙牆壮壯壶壺夸誇婶嬸宪憲宾賓寝寢尧堯尴尷尸屍届屆屡屢岂豈岗崗巅巔帜幟帧幀庞龐弯彎"
            + "忆憶怂慫悯憫惩懲惫憊慑懾抚撫抠摳抢搶拧擰挚摯挛攣捡撿捣搗掳擄掷擲掸撣掺摻搀攙搁擱搂摟搅攪攒攢敛斂斋齋"
            + "晕暈暧曖枣棗枫楓枭梟柜櫃栈棧栖棲桩樁椭橢槛檻槟檳橱櫥殒殞殴毆毙斃毡氈洼窪滞滯烃烴焕煥焖燜犊犢狰猙玛瑪玮瑋琐瑣瑶瑤莹瑩琼瓊"
            + "畅暢畴疇疟瘧疡瘍瘫癱痒癢瘾癮瞒瞞瞩矚矫矯砚硯砾礫碍礙祷禱秃禿秽穢窍竅窑窯窜竄窥窺笋筍笺箋箫簫粤粵粪糞"
            + "纱紗绍紹绎繹绒絨缀綴缅緬缆纜缔締缕縷缚縛缠纏羁羈翘翹耸聳肃肅肠腸肤膚胫脛腻膩举舉艰艱芦蘆荤葷荧螢莱萊莲蓮萝蘿蒋蔣蕴蘊"
            + "蚀蝕蛮蠻蜕蛻蝇蠅蝉蟬衬襯袄襖讹訛诡詭诽誹谚諺谤謗谴譴赵趙践踐踊踴躯軀辖轄迹跡酿釀鉴鑒钙鈣钝鈍钞鈔钧鈞钳鉗铆鉚铲鏟铸鑄铺鋪"
            + "闲閒闸閘阉閹队隊隶隸雏雛颤顫馅餡馈饋馋饞驯馴驰馳驴驢骇駭肮骯鸥鷗鸦鴉鸽鴿鹤鶴胶膠";

    // Additional Traditional->Simplified mappings for many-to-one Traditional characters (B12, B18).
    private static final String FALLBACK_T2S_EXTRA =
            "後后裡里裏里髮发發发幹干乾干麵面臺台檯台颱台隻只鐘钟鍾钟雲云鬆松複复復复準准製制颳刮彙汇迴回夥伙穀谷鬱郁禦御餘余範范髒脏藉借"
            + "徵征癥症醜丑鬥斗捲卷捨舍闆板慄栗係系繫系縴纤衝冲緻致著着";

    // Compact (< 15 KB) post-conversion phrase fix table (longest-match-first) for known ICU
    // Simplified->Traditional mistakes and common movie/TV dialogue context-ambiguous words.
    // Format: "wrong=right" separated by '|'. Never alters correct words (皇后, 公里, 千里之外, 茶几, 掙扎, 鋼板, 丑時, 小丑, 頭髮裡面).
    private static final String PHRASE_FIX_TABLE =
            // 什么 -> 什麼 (fixes ICU 甚麼); 干/乾/幹 handled by unified resolveGanChar rule
            "甚麼=什麼|"
            // 沉 -> 沉 (fixes ICU 沈默 etc.)
            + "死氣沈沈=死氣沉沉|沈默=沉默|沈重=沉重|沈思=沉思|沈迷=沉迷|沈浸=沉浸|沈睡=沉睡|沈穩=沉穩|"
            + "沈着=沉著|沈著=沉著|沈痛=沉痛|沈船=沉船|沈沒=沉沒|下沈=下沉|低沈=低沉|深沈=深沉|陰沈=陰沉|消沈=消沉|"
            // 复 -> 複 / 覆 (fixes ICU 重復, 回復 etc.; 復合 vs 複合 handled by material phrases + contextual rule)
            + "重復=重複|反復=反覆|復雜=複雜|復印=複印|復習=複習|復製=複製|復制=複製|復試=複試|"
            + "復查=複查|復審=複審|復數=複數|復式=複式|回復=回覆|"
            + "復合材料=複合材料|復合式=複合式|復合弓=複合弓|復合物=複合物|復合體=複合體|復合肥=複合肥|復合型=複合型|復合性=複合性|復合板=複合板|復合機=複合機|復合傷=複合傷|"
            // 面 -> 麵 (fixes ICU 吃面 etc.)
            + "義大利面=義大利麵|意大利面=意大利麵|陽春面=陽春麵|牛肉面=牛肉麵|炸醬面=炸醬麵|方便面=方便麵|"
            + "速食面=速食麵|一碗面=一碗麵|兩碗面=兩碗麵|吃面=吃麵|煮面=煮麵|泡面=泡麵|拉面=拉麵|炒面=炒麵|"
            + "拌面=拌麵|湯面=湯麵|乾面=乾麵|涼面=涼麵|意面=意麵|碗面=碗麵|面條=麵條|面包=麵包|面粉=麵粉|"
            + "面團=麵團|面皮=麵皮|面館=麵館|面店=麵店|面攤=麵攤|"
            // 里 -> 裡 (fixes ICU 杯子里, 腸子里, 心里 etc.; never touches 公里 / 千里之外)
            + "字里行間=字裡行間|杯子里=杯子裡|腸子里=腸子裡|腦子里=腦子裡|屋子里=屋子裡|房子里=房子裡|"
            + "箱子里=箱子裡|袋子里=袋子裡|瓶子里=瓶子裡|盒子里=盒子裡|車子里=車子裡|院子里=院子裡|"
            + "村子里=村子裡|鎮子里=鎮子裡|林子里=林子裡|被子里=被子裡|袖子里=袖子裡|褲子里=褲子裡|"
            + "鞋子里=鞋子裡|肚子里=肚子裡|骨子里=骨子裡|口袋里=口袋裡|電話里=電話裡|新聞里=新聞裡|"
            + "電影里=電影裡|電視里=電視裡|平日里=平日裡|私下里=私下裡|背地里=背地裡|暗地里=暗地裡|"
            + "在心里=在心裡|心里=心裡|手里=手裡|眼里=眼裡|耳里=耳裡|嘴里=嘴裡|懷里=懷裡|家里=家裡|"
            + "屋里=屋裡|城里=城裡|村里=村裡|夜里=夜裡|夢里=夢裡|水里=水裡|火里=火裡|土里=土裡|"
            + "山谷里=山谷裡|山洞里=山洞裡|樹林里=樹林裡|山里=山裡|河里=河裡|湖里=湖裡|井里=井裡|地里=地裡|洞里=洞裡|坑里=坑裡|"
            + "霧里=霧裡|暗里=暗裡|書里=書裡|畫里=畫裡|這里=這裡|那里=那裡|哪里=哪裡|里面=裡面|"
            + "里頭=裡頭|里邊=裡邊|里外=裡外|表里=表裡|"
            // 彷徨 / 包紮 / 繫 (fixes ICU 徬徨, 包扎, 系鞋帶)
            + "徬徨=彷徨|包扎=包紮|扎實=紮實|扎根=紮根|扎營=紮營|駐扎=駐紮|捆扎=捆紮|結扎=結紮|"
            + "系安全帶=繫安全帶|系鞋帶=繫鞋帶|系皮帶=繫皮帶|系領帶=繫領帶|系圍裙=繫圍裙|系扣子=繫扣子|"
            + "系上=繫上|系緊=繫緊|系好=繫好|系着=繫著|系著=繫著|聯系=聯繫|關系=關係|"
            // 后 -> 後 (never touches 皇后 / 太后 / 天后 / 王后 / 影后)
            + "后遺症=後遺症|后腦勺=後腦勺|然后=然後|最后=最後|以后=以後|之后=之後|背后=背後|身后=身後|"
            + "前后=前後|今后=今後|往后=往後|随后=隨後|稍后=稍後|事后=事後|酒后=酒後|飯后=飯後|雨后=雨後|"
            + "午后=午後|幕后=幕後|日后=日後|后來=後來|后面=後面|后果=後果|后悔=後悔|后退=後退|后門=後門|"
            + "后背=後背|后座=後座|后代=後代|后輩=後輩|后怕=後怕|后勁=後勁|后路=後路|后院=後院|"
            // 松 -> 鬆 (never touches 松樹 / 松鼠 / 馬拉松)
            + "松了一口氣=鬆了一口氣|松了口氣=鬆了口氣|松一口氣=鬆一口氣|松口氣=鬆口氣|松口=鬆口|"
            + "放松=放鬆|輕松=輕鬆|寬松=寬鬆|疏松=疏鬆|蓬松=蓬鬆|稀松=稀鬆|肉松=肉鬆|"
            + "松手=鬆手|松開=鬆開|松脫=鬆脫|松懈=鬆懈|松散=鬆散|松軟=鬆軟|松動=鬆動|松綁=鬆綁|松弛=鬆弛|松垮=鬆垮|"
            + "松了=鬆了|太松=太鬆|很松=很鬆|好松=好鬆|真松=真鬆|"
            // 只 -> 隻 (never touches 只是 / 只要 / 只有 / 只好 / 只能)
            + "只言片語=隻言片語|一只只=一隻隻|一隻只=一隻隻|一只=一隻|兩只=兩隻|三只=三隻|四只=四隻|五只=五隻|幾只=幾隻|"
            + "這只=這隻|那只=那隻|每只=每隻|單只=單隻|船只=船隻|只身=隻身|"
            // 几 -> 幾 / 茶几 protection
            + "窗明幾淨=窗明几淨|茶幾=茶几|几乎=幾乎|"
            // 板 -> 闆 (never touches 鋼板 / 黑板 / 木板 / 地板)
            + "老板娘=老闆娘|老板=老闆|"
            // 制 -> 製
            + "粗制濫造=粗製濫造|制造=製造|制作=製作|制品=製品|制片=製片|制藥=製藥|制衣=製衣|制表=製表|"
            + "制圖=製圖|自制=自製|特制=特製|秘制=秘製|精制=精製|炮制=炮製|錄制=錄製|繪制=繪製|配制=配製|"
            + "印制=印製|縫制=縫製|研制=研製|監制=監製|仿制=仿製|定制=定製|"
            // 舍 -> 捨 (never touches 宿舍 / 校舍 / 農舍)
            + "戀戀不舍=戀戀不捨|緊追不舍=緊追不捨|依依不舍=依依不捨|四舍五入=四捨五入|舍不得=捨不得|"
            + "舍棄=捨棄|舍得=捨得|舍命=捨命|舍身=捨身|施舍=施捨|取舍=取捨|割舍=割捨|"
            // 胡 -> 鬍 (never touches 胡說 / 胡鬧 / 胡同)
            + "絡腮胡=絡腮鬍|小胡子=小鬍子|大胡子=大鬍子|胡子=鬍子|胡鬚=鬍鬚|胡須=鬍鬚|刮胡=刮鬍|"
            // 于 / 并 / 凶 / 致 / 借
            + "于是=於是|并沒有=並沒有|合并=合併|并且=並且|并不=並不|并非=並非|并肩=並肩|并列=並列|"
            + "并排=並排|并存=並存|一并=一併|吞并=吞併|兼并=兼併|"
            + "凶巴巴=兇巴巴|凶手=兇手|凶殺=兇殺|凶器=兇器|凶殘=兇殘|凶狠=兇狠|凶猛=兇猛|凶惡=兇惡|"
            + "凶徒=兇徒|凶悍=兇悍|元凶=元兇|真凶=真兇|幫凶=幫兇|行凶=行兇|追凶=追兇|緝凶=緝兇|"
            + "精致=精緻|細致=細緻|別致=別緻|雅致=雅緻|緊致=緊緻|標致=標緻|景致=景緻|"
            + "借口=藉口|慰借=慰藉|憑借=憑藉|狼借=狼藉|"
            // 发 -> 髮 / 斗 -> 鬥 / 丑 -> 醜 / 伙 -> 夥 / 云 -> 雲 / 准 -> 準 / 脏 -> 髒 / 卷 -> 捲 / 冲 -> 衝 / 游 -> 遊
            + "發際線=髮際線|頭發=頭髮|白發=白髮|黑發=黑髮|長發=長髮|短發=短髮|金發=金髮|紅發=紅髮|"
            + "卷發=捲髮|捲發=捲髮|理發=理髮|洗發=洗髮|染發=染髮|剪發=剪髮|脫發=脫髮|假發=假髮|"
            + "發型=髮型|發夾=髮夾|發帶=髮帶|發廊=髮廊|發絲=髮絲|"
            + "打斗=打鬥|格斗=格鬥|奮斗=奮鬥|決斗=決鬥|戰斗=戰鬥|爭斗=爭鬥|斗志=鬥志|斗嘴=鬥嘴|"
            + "斗氣=鬥氣|斗智=鬥智|斗毆=鬥毆|內斗=內鬥|"
            + "丑八怪=醜八怪|長得丑=長得醜|出丑=出醜|丟丑=丟醜|丑聞=醜聞|丑陋=醜陋|丑惡=醜惡|丑態=醜態|"
            + "丑化=醜化|好丑=好醜|真丑=真醜|太丑=太醜|很丑=很醜|"
            + "伙計=夥計|伙伴=夥伴|同伙=同夥|團伙=團夥|合伙=合夥|散伙=散夥|入伙=入夥|一伙=一夥|"
            + "烏云=烏雲|白云=白雲|風云=風雲|云層=雲層|云朵=雲朵|云端=雲端|云彩=雲彩|星云=星雲|浮云=浮雲|煙云=煙雲|云霧=雲霧|"
            + "說不准=說不準|拿不准=拿不準|准備=準備|准時=準時|准確=準確|標准=標準|水准=水準|瞄准=瞄準|"
            + "對准=對準|精准=精準|校准=校準|基准=基準|找准=找準|刮大風=颳大風|刮風=颳風|"
            + "臟衣服=髒衣服|臟話=髒話|臟水=髒水|好臟=好髒|真臟=真髒|太臟=太髒|很臟=很髒|弄臟=弄髒|骯臟=骯髒|"
            + "卷土重來=捲土重來|龍卷風=龍捲風|卷袖子=捲袖子|卷入=捲入|席卷=席捲|卷起=捲起|卷走=捲走|"
            + "一捲膠帶=一卷膠帶|捲膠帶=卷膠帶|一捲衛生紙=一卷衛生紙|一捲紙=一卷紙|一捲膠片=一卷膠片|一捲底片=一卷底片|一捲線=一卷線|一捲布=一卷布|"
            + "橫沖直撞=橫衝直撞|首當其沖=首當其衝|沖過去=衝過去|沖過來=衝過來|沖突=衝突|沖動=衝動|"
            + "沖擊=衝擊|沖刺=衝刺|沖鋒=衝鋒|沖浪=衝浪|沖出=衝出|沖進=衝進|沖上=衝上|沖破=衝破|沖昏=衝昏|"
            + "沖我=衝我|沖你=衝你|沖他=衝他|沖她=衝她|沖著=衝著|沖着=衝著|沖向=衝向|沖撞=衝撞|沖天=衝天|沖勁=衝勁|脈沖=脈衝|緩沖=緩衝|俯沖=俯衝|"
            + "衝了個澡=沖了個澡|衝個澡=沖個澡|衝了個涼=沖了個涼|衝個涼=沖個涼|衝乾淨=沖乾淨|衝廁所=沖廁所|衝馬桶=沖馬桶|衝咖啡=沖咖啡|衝奶粉=沖奶粉|衝牛奶=沖牛奶|"
            + "衝水=沖水|衝澡=沖澡|衝涼=沖涼|衝茶=沖茶|衝泡=沖泡|衝洗=沖洗|衝淡=沖淡|衝走=沖走|衝掉=沖掉|衝淨=沖淨|衝刷=沖刷|衝毀=沖毀|衝垮=沖垮|衝散=沖散|衝劑=沖劑|"
            + "游手好閒=遊手好閒|游樂園=遊樂園|游戲=遊戲|漫游=漫遊|導游=導遊|郊游=郊遊|巡游=巡遊|"
            + "旅游=旅遊|游客=遊客|游行=遊行|游艇=遊艇|游蕩=遊蕩|"
            // Real-device ICU error fixes (斗篷, 噁心, 薑湯, 鹹魚, 里長, 高升, 家具, 諮詢, 答覆, 復甦, 週)
            + "鬥篷=斗篷|惡心=噁心|"
            + "姜母鴨=薑母鴨|姜湯=薑湯|姜茶=薑茶|生姜=生薑|老姜=老薑|嫩姜=嫩薑|姜絲=薑絲|姜片=薑片|姜末=薑末|姜汁=薑汁|"
            + "醃咸魚=醃鹹魚|咸魚=鹹魚|咸菜=鹹菜|咸蛋=鹹蛋|咸肉=鹹肉|咸水=鹹水|咸味=鹹味|有點咸=有點鹹|好咸=好鹹|太咸=太鹹|很咸=很鹹|真咸=真鹹|"
            + "高昇=高升|傢具=家具|咨詢=諮詢|答復=答覆|復蘇=復甦|復苏=復甦|"
            + "周一=週一|周二=週二|周三=週三|周四=週四|周五=週五|周六=週六|周日=週日|周末=週末|周年=週年|周期=週期|周刊=週刊|周報=週報|"
            + "上周=上週|這周=這週|下周=下週|每周=每週|本周=本週|當周=當週|前周=前週|後周=後週|一周=一週|兩周=兩週|三周=三週|幾周=幾週|"
            // Taiwan Traditional ICU fixes (颱風, 曆, 餘下, 鉤, 摺, 註, 籤, 膠捲, 矇, 云, 讚, 禦, 甦, 喝采, 饑荒, 仆, 迴, 痠, 檯, 唸)
            + "台風=颱風|萬年歷=萬年曆|農歷=農曆|掛歷=掛曆|日歷=日曆|公歷=公曆|陽歷=陽曆|陰歷=陰曆|西歷=西曆|國歷=國曆|月歷=月曆|年歷=年曆|黃歷=黃曆|皇歷=皇曆|"
            + "余下=餘下|鈎子=鉤子|掛鈎=掛鉤|魚鈎=魚鉤|折疊=摺疊|折紙=摺紙|折扇=摺扇|折痕=摺痕|折頁=摺頁|"
            + "注釋=註釋|備注=備註|注定=註定|注冊=註冊|注解=註解|注腳=註腳|注明=註明|標注=標註|批注=批註|附注=附註|"
            + "牙簽=牙籤|書簽=書籤|標簽=標籤|抽簽=抽籤|竹簽=竹籤|棉簽=棉籤|求簽=求籤|膠卷=膠捲|花卷=花捲|"
            + "蒙在鼓裡=矇在鼓裡|蒙騙=矇騙|欺蒙=欺矇|蒙混=矇混|蒙蔽=矇蔽|子曰詩雲=子曰詩云|人雲亦雲=人云亦云|不知所雲=不知所云|"
            + "交口稱贊=交口稱讚|贊美=讚美|稱贊=稱讚|贊嘆=讚嘆|贊歎=讚嘆|贊揚=讚揚|贊賞=讚賞|贊譽=讚譽|贊許=讚許|贊歌=讚歌|點贊=點讚|按贊=按讚|誇贊=誇讚|盛贊=盛讚|"
            + "抵御=抵禦|防御=防禦|抗御=抗禦|御寒=禦寒|御敵=禦敵|蘇醒=甦醒|喝彩=喝采|飢荒=饑荒|前僕後繼=前仆後繼|僕倒=仆倒|"
            + "回旋=迴旋|輪回=輪迴|巡回=巡迴|迂回=迂迴|回響=迴響|回音=迴音|回路=迴路|回廊=迴廊|回流=迴流|回避=迴避|回蕩=迴盪|回盪=迴盪|"
            + "腰酸背痛=腰痠背痛|酸痛=痠痛|酸軟=痠軟|腰酸=腰痠|背酸=背痠|腿酸=腿痠|手酸=手痠|腳酸=腳痠|肩酸=肩痠|頸酸=頸痠|眼酸=眼痠|"
            + "一見鐘情=一見鍾情|鐘情=鍾情|台燈=檯燈|臺燈=檯燈|櫃台=櫃檯|櫃臺=櫃檯|吧台=吧檯|吧臺=吧檯|收銀台=收銀檯|收銀臺=收銀檯|"
            + "碎碎念=碎碎唸|碎念=碎唸|念書=唸書|念經=唸經|念咒=唸咒|"
            + "奇跡=奇蹟|雇用=僱用|解雇=解僱|凶險=兇險|抽煙=抽菸|香煙=香菸|吸煙=吸菸|戒煙=戒菸";

    private static final Map<Character, Character> S2T_MAP = new HashMap<>();
    private static final Map<Character, Character> T2S_MAP = new HashMap<>();
    private static final Map<Character, List<String[]>> PHRASE_FIX_MAP = new HashMap<>();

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
        for (String entry : PHRASE_FIX_TABLE.split("\\|")) {
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq + 1 >= entry.length()) continue;
            String from = entry.substring(0, eq);
            String to = entry.substring(eq + 1);
            char first = from.charAt(0);
            List<String[]> list = PHRASE_FIX_MAP.get(first);
            if (list == null) {
                list = new ArrayList<>();
                PHRASE_FIX_MAP.put(first, list);
            }
            list.add(new String[] { from, to });
        }
        Comparator<String[]> byLenDesc = (a, b) -> Integer.compare(b[0].length(), a[0].length());
        for (List<String[]> list : PHRASE_FIX_MAP.values()) {
            Collections.sort(list, byLenDesc);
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

    static int phraseFixTableBytes() {
        return PHRASE_FIX_TABLE.getBytes(StandardCharsets.UTF_8).length;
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

    /** Returns true if the line contains Hiragana or Katakana (Japanese lines must not be converted). */
    static boolean containsJapaneseKana(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x3040 && c <= 0x309F)
                    || (c >= 0x30A0 && c <= 0x30FF)
                    || (c >= 0xFF65 && c <= 0xFF9F)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pure ICU-independent corpus script detector. Counts strictly-Simplified-only characters
     * vs strictly-Traditional-only characters across all non-Japanese lines (also checking ICU
     * when available on Android 10+). Returns true iff Simplified-only clearly outnumbers Traditional-only.
     */
    static boolean isSimplifiedCorpus(Iterable<String> lines) {
        if (lines == null) return false;
        int simpCount = 0;
        int tradCount = 0;
        for (String line : lines) {
            if (line == null || line.isEmpty() || containsJapaneseKana(line)) continue;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c < 0x4E00 || c > 0x9FFF || FINE.indexOf(c) >= 0) continue;
                if (isStrictlySimplifiedChar(c)) {
                    simpCount++;
                } else if (isStrictlyTraditionalChar(c)) {
                    tradCount++;
                }
            }
        }
        return simpCount > 0 && simpCount > tradCount * 2;
    }

    private static boolean isStrictlySimplifiedChar(char c) {
        if (S2T_MAP.containsKey(c) || ALSO_IN_BIG5.indexOf(c) >= 0) return true;
        return converter != null && big5 != null && simplified(c);
    }

    private static boolean isStrictlyTraditionalChar(char c) {
        if ("著乾瞭藉徵".indexOf(c) >= 0) return false;
        if (T2S_MAP.containsKey(c)) return true;
        return back != null && traditional(c);
    }

    private static final String[] SURNAME_TITLES = {
            "檢察官", "先生", "小姐", "太太", "夫人", "女士", "醫生", "醫師", "大夫", "老師", "教授",
            "總監", "經理", "局長", "隊長", "院長", "主任", "市長", "縣長", "省長", "部長", "科長",
            "處長", "組長", "班長", "警官", "警長", "探長", "督察", "法官", "律師", "將軍", "上校",
            "中校", "少校", "上尉", "中尉", "少尉", "師父", "師傅", "同學", "同志",
            "總", "董", "哥", "姐", "姊", "叔", "伯", "姨", "媽", "爸"
    };
    private static final String[] GREETING_AFTER_WEI = {
            "你好", "您好", "哪位", "誰", "在嗎", "聽得", "哈囉", "嗨", "請問", "怎麼了", "幹嘛", "幹什麼", "等一下", "等等"
    };
    private static final String FEEDING_AFTER_WEI = "飯奶食養飽藥水湯狗貓魚鳥豬馬牛羊雞鴨兔蟲草料給一口了過完著着牠孩寶嬰兒仔小";
    private static final String WEI_PUNCT = "，、。！？…,!? —-~～:：;；)）」』\"\n";
    private static final String CLAUSE_OPEN = "，、。！？…,!? —-~～:：;；(（「『\"\n";
    private static final String NUM_BEFORE_FA = "一二兩三四五六七八九十百千萬幾這那每數0123456789";
    private static final String[] AMMO_AFTER_FA = {
            "子彈", "炮彈", "砲彈", "導彈", "飛彈", "核彈", "火箭", "信號彈", "訊號彈",
            "照明彈", "催淚彈", "煙霧彈", "空包彈", "實彈", "橡膠彈", "入魂"
    };
    private static final String YU_PREP_BEFORE = "對關至屬由在終忠位處源出忙善樂急敢便易難高低大小多少早晚近遠等免限止過勝優劣別異同歸陷淪瀕趨見取求死生醉沉迷溺執拘礙基鑑鑒始起發來自不";
    private static final String FAN_WORD_BEFORE = "模示典師規防";
    private static final String YU2_WORD_BEFORE = "其剩多業課茶飯劫";
    private static final String YOU_WORD_BEFORE = "導旅郊巡漫周上下中";
    private static final String LI_LOCATIVE_BEFORE = "這那哪家心城村屋房土水地山林夢眼手嘴懷耳子口頭面邊外內表暗夜書畫";
    private static final String LI_GROW_AFTER = "大出滿成得高毛草樹花葉角刺鬍鬚白黑紅綠青老矮胖瘦快慢久遠期短相著着了過起來去";
    private static final String LI_NEVER_INSIDE_AFTER = "程長約昂斯達雅奧爾奇克格森曼拉瓦納托諾尼基貝仁民弄鄰坊巷肌";
    private static final String[] LI_FOREIGN_NAMES = {
            "里昂", "里奧", "里德", "里奇", "里根", "里斯", "里維", "里卡多", "里約"
    };
    private static final String LI_NUMBER_PREFIX = "0123456789零一二兩三四五六七八九十百千萬億幾數半每";
    private static final String LI_INSIDE_BEFORE =
            "庭史頻系營棚棺沙室舍校間院店館廳樓閣廟寺宮殿堂獄牢倉庫廠場站港村鎮城街巷園林谷洞穴巢窩坑墓墳池塘溪江河湖洋泉潭溝渠井田地野漠灘島洲山雪雨風霧雲煙火水冰泥土灰草花樹夜光影"
            + "車船機艇艙廂梯包袋箱盒櫃屜籠桶盆缸壺瓶罐杯碗盤鍋爐灶籃筐壇管槽縫網帳幕鏡畫書本報誌紙信片照圖表單冊卷檔案要件碟腦器統群隊班組部局署司行社會圈界域家屋房廚廁門窗牆床被枕衣服褲裙袍袖鞋靴帽襪兜囊"
            + "心手掌拳懷胸肚腹胃腸肺肝腎骨血液肉皮眼瞳耳鼻口嘴喉牙舌髮頭身體魂靈夢憶事活生命情話語詞文字句詩歌曲劇戲視訊息聞目集章節段景境氛氣味聲音色暗明空宙星球世代年月天季春夏秋冬子";
    private static final String CHONG_WATER_MID = "了個一兩半幾杯壺碗點些";
    private static final String[] CHONG_WATER_TARGETS = {
            "水", "澡", "涼", "咖啡", "茶", "泡", "廁所", "洗", "馬桶", "淡", "走", "掉",
            "淨", "乾淨", "刷", "毀", "垮", "散", "奶粉", "牛奶", "飲料", "劑", "麥片", "可可", "豆漿", "蜂蜜"
    };
    private static final String ZHI_ADV_AFTER = "有是要能想會好剩差怕為顧得因管";
    private static final String FUHE_MATERIAL_AFTER = "材料式弓物體肥型性板機維碳詞句音韻味菌傷";
    private static final String FUHE_RELATION_BEFORE = "他們她們我們你們倆夫妻情侶男女友前任分手離婚感情談求想要願別再重破鏡";
    private static final String[] RECOVERY_WORDS = {
            "體力", "正常", "原狀", "平靜", "健康", "意識", "記憶", "視力", "聽力",
            "精神", "元氣", "傷勢", "體溫", "心跳", "血壓", "呼吸", "清醒", "理智",
            "生機", "狀態", "神智", "知覺"
    };

    // Unified 4-step 干/乾/幹 tables
    private static final String[] GAN_EXPLICIT_QIAN_AFTER = {
            "淨", "杯", "脆", "燥", "物燥", "旱", "枯", "糧", "貨", "洗", "癟", "涸", "巴",
            "爹", "媽", "兒子", "女兒", "哥", "妹", "姐", "弟",
            "著急", "着急", "等", "瞪眼", "笑", "咳", "嘔",
            "了這杯", "一杯", "為敬", "舌燥", "麵"
    };
    private static final String[] GAN_EXPLICIT_QIAN_BEFORE_2 = {
            "葡萄", "還沒", "老白", "床單", "被單", "衣服", "頭髮", "眼淚"
    };
    private static final String GAN_EXPLICIT_QIAN_BEFORE_1 = "餅肉果豆口擦晒曬烘吹風晾烤瀝榨吸抽流哭喝未半";
    private static final String[] GAN_EXPLICIT_GAN_AFTER = {
            "涉", "預", "擾", "係", "戈", "支",
            "你屁事", "我屁事", "他屁事", "她屁事",
            "你何事", "我何事", "他何事", "她何事", "卿底事"
    };
    private static final String[] GAN_EXPLICIT_GAN_BEFORE_2 = {
            "我何", "你何", "他何", "她何", "於何", "于何", "有何"
    };
    private static final String GAN_EXPLICIT_GAN_BEFORE_1 = "相若天無";
    private static final String[] GAN_EXPLICIT_BU_GAN_AFTER = {
            "你的事", "我事", "我的事", "他的事", "她的事", "你事", "他事", "這事"
    };
    private static final String[] GAN_EXPLICIT_VERB_NOUN_AFTER = {
            "部", "事", "線", "道", "練", "勁", "警", "活", "嘛", "啥", "掉", "架",
            "起來", "起来",
            "一場", "一票", "得漂亮", "得好", "壞事", "傻事", "蠢事", "好事", "大事", "正事", "什麼"
    };
    private static final String GAN_EXPLICIT_NOUN_BEFORE_1 = "骨樹軀主才精能實蠻硬單苦白";
    private static final String GAN_VERB_BEFORE = "我你您他她它咱誰谁們们都也就不没沒想要敢能會会肯该該別别再還还在一起來来去怎麼么";
    private static final String GAN_VERB_AFTER = "了过過完的得着著嘛吗嗎什甚啥這这那你我他她";

    private static boolean isPhraseBlocked(String s, int i, String from) {
        char prev = i > 0 ? s.charAt(i - 1) : 0;
        int end = i + from.length();
        char next = end < s.length() ? s.charAt(end) : 0;

        // 1. 里: protect distance units (十公里外, 兩英里外, 百里外) and foreign names (殺手里昂, 里奧, 里德...)
        if ("里外".equals(from) || "里面".equals(from) || "里頭".equals(from) || "里邊".equals(from)) {
            if (prev != 0 && "公英海華鄰鄉一二兩三四五六七八九十百千萬幾數".indexOf(prev) >= 0) return true;
        }
        if (from.endsWith("里") && isProtectedForeignLiName(s, end - 1)) return true;
        // 2. 面: protect 願意面對, 裡面包括, 全面包圍, 厚著面皮 / 厚着面皮 / 臉面皮 / 撕破面皮
        if ("意面".equals(from)) {
            if (prev != 0 && "願注故在滿同生誠心主創任隨大無惡善好美本原真特".indexOf(prev) >= 0) return true;
            if (next != 0 && "對子前試談向貌色情孔".indexOf(next) >= 0) return true;
        }
        if ("面包".equals(from)) {
            if (prev != 0 && "裡裏外上下前後表全側正反背局片方平畫界場".indexOf(prev) >= 0) return true;
            if (next != 0 && "括含圍抄紮扎裝著着".indexOf(next) >= 0) return true;
        }
        if ("面皮".equals(from) && prev != 0 && "着著脸臉厚薄破撕扯沒老".indexOf(prev) >= 0) return true;
        if ("拉面".equals(from) && next != 0 && "板子".indexOf(next) >= 0) return true;
        // 3. 后: protect 皇后來了, 太后面前, 王后座下
        if (from.charAt(0) == '后' && prev != 0 && "皇太天王影歌視".indexOf(prev) >= 0) return true;
        // 4. 只: protect 這只是開始, 那只好算了, 唯一只有他, 第一只是藉口
        if (("這只".equals(from) || "那只".equals(from)) && isAdverbialAfterZhi(s, i + 1)) return true;
        if ("一只".equals(from) && prev != 0 && "唯第萬單統".indexOf(prev) >= 0 && isAdverbialAfterZhi(s, i + 1)) return true;
        // 5. 发: protect 明白發現, 市長發表, 出發帶上
        if ("白發".equals(from)) {
            if (prev != 0 && "明表坦告清獨旁對".indexOf(prev) >= 0) return true;
            if (next != 0 && "現生出布佈放展揮明射作飆瘋呆楞愣".indexOf(next) >= 0) return true;
        }
        if ("長發".equals(from)) {
            if (prev != 0 && "市校局院部科處組班隊廠館店會董事成增擅特長".indexOf(prev) >= 0) return true;
            if (next != 0 && "現生出布佈表言放展揮明射作飆瘋呆話".indexOf(next) >= 0) return true;
        }
        if ("短發".equals(from) && next != 0 && "現生出布佈展射".indexOf(next) >= 0) return true;
        if ("發帶".equals(from)) {
            if (prev != 0 && "出開爆引散蒸啟派分轉批".indexOf(prev) >= 0) return true;
            if (next != 0 && "來動走去上回給".indexOf(next) >= 0) return true;
        }
        // 6. 松: protect 跑完馬拉松了, 青松
        if ("松了".equals(from) && prev != 0 && "拉青黑紅白雪古蒼".indexOf(prev) >= 0) return true;
        // 7. 系: protect 體系上, 中文系上課, 關係好, 體系著稱
        if ("系上".equals(from)) {
            if (prev != 0 && "體關聯星山河水譜派直旁嫡文理醫法工農商經外數物化生語歷哲心教音美".indexOf(prev) >= 0) return true;
            if (next != 0 && "課學的".indexOf(next) >= 0) return true;
        }
        if ("系好".equals(from) && prev != 0 && "關體聯".indexOf(prev) >= 0) return true;
        if (("系着".equals(from) || "系著".equals(from))
                && prev != 0 && "體關聯星山河水譜派直旁嫡文理醫法工農商經外數物化生語歷哲心教音美".indexOf(prev) >= 0) return true;
        // 8. 周: protect 上周先生家, 繞了一周, 環顧一周
        if (from.endsWith("周") && next != 0 && "先小總哥姐叔圍到".indexOf(next) >= 0) return true;
        if ("一周".equals(from)) {
            if (prev != 0 && "繞轉環顧巡視掃".indexOf(prev) >= 0) return true;
            if (prev == '了' && i >= 2 && "繞轉看掃巡走跑飛游".indexOf(s.charAt(i - 2)) >= 0) return true;
        }
        // 9. 回: protect 回復正常, 回復體力, 體力還沒回復
        if ("回復".equals(from) && isPhysicalRecoveryContext(s, i)) return true;
        // 10. 台風: protect stage presence (台風穩健)
        if ("台風".equals(from) && next != 0 && "穩佳正好大".indexOf(next) >= 0) return true;

        return false;
    }

    /**
     * Applies longest-match-first post-conversion phrase corrections and contextual fixes (pure, ICU-independent).
     */
    static String fixConvertedPhrases(String s) {
        if (s == null || s.isEmpty()) return s;
        String base = s;
        if (s.length() >= 2) {
            StringBuilder out = null;
            int i = 0;
            int len = s.length();
            while (i < len) {
                char c = s.charAt(i);
                List<String[]> candidates = PHRASE_FIX_MAP.get(c);
                String matchedTo = null;
                int matchedLen = 0;
                if (candidates != null) {
                    for (String[] pair : candidates) {
                        String from = pair[0];
                        if (s.startsWith(from, i) && !isPhraseBlocked(s, i, from)) {
                            matchedTo = pair[1];
                            matchedLen = from.length();
                            break; // sorted longest-first
                        }
                    }
                }
                if (matchedTo != null) {
                    if (out == null) {
                        out = new StringBuilder(len);
                        out.append(s, 0, i);
                    }
                    out.append(matchedTo);
                    i += matchedLen;
                } else {
                    if (out != null) out.append(c);
                    i++;
                }
            }
            if (out != null) base = out.toString();
        }
        return fixContextualChars(base);
    }

    private static String fixContextualChars(String s) {
        int len = s.length();
        StringBuilder out = null;
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            char rep = c;
            if (c == '着') {
                rep = '著';
            } else if (c == '啓') {
                rep = '啟';
            } else if (c == '賬') {
                rep = '帳';
            } else if (c == '鈎') {
                rep = '鉤';
            } else if (c == '餵') {
                if (shouldBeGreetingWei(s, i)) rep = '喂';
            } else if (c == '髮') {
                if (shouldBeAmmoFa(s, i)) rep = '發';
            } else if (c == '裡' || c == '裏') {
                if (shouldBeLiZhang(s, i)) rep = '里';
            } else if (c == '里') {
                if (shouldBeInsideLi(s, i)) rep = '裡';
            } else if (c == '衝') {
                if (shouldBeWaterChong(s, i)) rep = '沖';
            } else if (c == '准') {
                if (shouldBeZhunShi(s, i)) rep = '準';
            } else if (c == '贊') {
                if (isStandaloneZan(s, i)) rep = '讚';
            } else if (c == '隻') {
                if (shouldBeOnlyZhi(s, i)) rep = '只';
            } else if (c == '複') {
                if (shouldBeReconcileFuHe(s, i)) rep = '復';
            } else if (c == '覆') {
                if (i > 0 && s.charAt(i - 1) == '回' && isPhysicalRecoveryContext(s, i - 1)) rep = '復';
            } else if (c == '乾' || c == '干') {
                rep = resolveGanChar(s, i);
            } else {
                char surnameRep = surnameFixFor(c);
                if (surnameRep != 0 && isSurnameContext(s, i, c)) {
                    rep = surnameRep;
                }
            }
            if (rep != c) {
                if (out == null) {
                    out = new StringBuilder(len);
                    out.append(s, 0, i);
                }
                out.append(rep);
            } else if (out != null) {
                out.append(c);
            }
        }
        return out == null ? s : out.toString();
    }

    private static boolean isProtectedForeignLiName(String s, int liIndex) {
        if (liIndex < 0 || liIndex >= s.length()) return false;
        for (String name : LI_FOREIGN_NAMES) {
            if (s.startsWith(name, liIndex)) return true;
        }
        return false;
    }

    private static boolean shouldBeLiZhang(String s, int i) {
        if (i + 1 >= s.length() || s.charAt(i + 1) != '長') return false;
        if (i > 0 && LI_LOCATIVE_BEFORE.indexOf(s.charAt(i - 1)) >= 0) return false;
        if (i + 2 < s.length() && LI_GROW_AFTER.indexOf(s.charAt(i + 2)) >= 0) return false;
        return true;
    }

    private static boolean shouldBeInsideLi(String s, int i) {
        if (i <= 0) return false;
        if (isProtectedForeignLiName(s, i)) return false;
        char next = i + 1 < s.length() ? s.charAt(i + 1) : 0;
        if (next != 0 && LI_NEVER_INSIDE_AFTER.indexOf(next) >= 0) return false;
        char prev = s.charAt(i - 1);
        if (prev == '海') {
            if (i >= 2 && s.charAt(i - 2) == '腦') return true;
            if (i >= 2 && LI_NUMBER_PREFIX.indexOf(s.charAt(i - 2)) >= 0) return false;
            return true;
        }
        if (prev == '市' || prev == '縣') {
            if (i >= 2 && LI_NUMBER_PREFIX.indexOf(s.charAt(i - 2)) >= 0) return false;
            return true;
        }
        return LI_INSIDE_BEFORE.indexOf(prev) >= 0;
    }

    private static boolean shouldBeWaterChong(String s, int i) {
        if (s.startsWith("一下", i + 1)) {
            int after = i + 3;
            if (after >= s.length() || WEI_PUNCT.indexOf(s.charAt(after)) >= 0) return true;
        }
        int j = i + 1;
        int skipped = 0;
        while (j < s.length() && skipped < 3 && CHONG_WATER_MID.indexOf(s.charAt(j)) >= 0) {
            j++;
            skipped++;
        }
        if (j >= s.length()) return false;
        for (String target : CHONG_WATER_TARGETS) {
            if (s.startsWith(target, j)) return true;
        }
        return false;
    }

    private static boolean shouldBeZhunShi(String s, int i) {
        for (int k = 0; k < i; k++) {
            if (" \t\r\n「『\"'（(".indexOf(s.charAt(k)) < 0) return false;
        }
        return i + 2 < s.length() && s.charAt(i + 1) == '是'
                && "他她你我有這那".indexOf(s.charAt(i + 2)) >= 0;
    }

    private static boolean isStandaloneZan(String s, int i) {
        for (int k = 0; k < i; k++) {
            if (" \t\r\n「『\"'（(".indexOf(s.charAt(k)) < 0) return false;
        }
        for (int k = i + 1; k < s.length(); k++) {
            if (" \t\r\n！!。.~～…」』\"'）)".indexOf(s.charAt(k)) < 0) return false;
        }
        return true;
    }

    private static boolean isAdverbialAfterZhi(String s, int zhiIndex) {
        if (zhiIndex + 1 >= s.length()) return false;
        char next = s.charAt(zhiIndex + 1);
        if (ZHI_ADV_AFTER.indexOf(next) >= 0) return true;
        return s.startsWith("不過", zhiIndex + 1);
    }

    private static boolean shouldBeOnlyZhi(String s, int i) {
        if (i <= 0 || !isAdverbialAfterZhi(s, i)) return false;
        char prev = s.charAt(i - 1);
        if (prev == '這' || prev == '那') return true;
        if (prev == '一') {
            return i >= 2 && "唯第萬單統".indexOf(s.charAt(i - 2)) >= 0;
        }
        return false;
    }

    private static boolean shouldBeReconcileFuHe(String s, int i) {
        if (!s.startsWith("複合", i)) return false;
        char next = i + 2 < s.length() ? s.charAt(i + 2) : 0;
        if (next != 0 && FUHE_MATERIAL_AFTER.indexOf(next) >= 0) return false;
        if (next != 0 && "了嗎呢吧呀啊嘛的".indexOf(next) >= 0) return true;
        int start = Math.max(0, i - 8);
        for (int k = start; k < i; k++) {
            if (FUHE_RELATION_BEFORE.indexOf(s.charAt(k)) >= 0) return true;
        }
        return false;
    }

    private static boolean isPhysicalRecoveryContext(String s, int i) {
        int end = i + 2;
        char next = end < s.length() ? s.charAt(end) : 0;
        if (next != 0 && "正原體健平記意清生狀傷視聽精元呼心血理神力".indexOf(next) >= 0) return true;
        int preStart = Math.max(0, i - 8);
        String before = s.substring(preStart, i);
        int postEnd = Math.min(s.length(), end + 8);
        String after = end < postEnd ? s.substring(end, postEnd) : "";
        for (String w : RECOVERY_WORDS) {
            if (before.contains(w) || after.contains(w)) return true;
        }
        return false;
    }

    private static char resolveGanChar(String s, int i) {
        char c = s.charAt(i);
        char prev = i > 0 ? s.charAt(i - 1) : 0;
        char next = i + 1 < s.length() ? s.charAt(i + 1) : 0;

        // 1. Explicitly 乾
        for (String after : GAN_EXPLICIT_QIAN_AFTER) {
            if (s.startsWith(after, i + 1)) return '乾';
        }
        if ((s.startsWith("了它", i + 1) || s.startsWith("了他", i + 1))
                && (s.indexOf('杯') >= 0 || s.indexOf('酒') >= 0)) {
            return '乾';
        }
        if (i >= 2) {
            for (String b2 : GAN_EXPLICIT_QIAN_BEFORE_2) {
                if (s.startsWith(b2, i - 2)) return '乾';
            }
        }
        if (prev != 0 && GAN_EXPLICIT_QIAN_BEFORE_1.indexOf(prev) >= 0) return '乾';

        // 2. Explicitly 干
        for (String after : GAN_EXPLICIT_GAN_AFTER) {
            if (s.startsWith(after, i + 1)) return '干';
        }
        if (i >= 2) {
            for (String b2 : GAN_EXPLICIT_GAN_BEFORE_2) {
                if (s.startsWith(b2, i - 2)) return '干';
            }
        }
        if (prev != 0 && GAN_EXPLICIT_GAN_BEFORE_1.indexOf(prev) >= 0) return '干';
        if (prev == '不') {
            for (String after : GAN_EXPLICIT_BU_GAN_AFTER) {
                if (s.startsWith(after, i + 1)) return '干';
            }
        }

        // 3. Explicitly 幹 (nouns & fixed expressions)
        for (String after : GAN_EXPLICIT_VERB_NOUN_AFTER) {
            if (s.startsWith(after, i + 1)) return '幹';
        }
        if (prev != 0 && GAN_EXPLICIT_NOUN_BEFORE_1.indexOf(prev) >= 0) return '幹';
        if (prev == '說' && next == '就') return '幹';

        // 4. Remaining standalone verb 幹
        if (prev != 0 && GAN_VERB_BEFORE.indexOf(prev) >= 0) return '幹';
        if (next != 0 && GAN_VERB_AFTER.indexOf(next) >= 0) return '幹';

        return c;
    }

    private static boolean shouldBeGreetingWei(String s, int i) {
        int len = s.length();
        // Repeated 喂/餵 (e.g. 喂喂喂, 餵餵餵) are always greetings
        if ((i > 0 && (s.charAt(i - 1) == '餵' || s.charAt(i - 1) == '喂'))
                || (i + 1 < len && (s.charAt(i + 1) == '餵' || s.charAt(i + 1) == '喂'))) {
            return true;
        }
        if (i + 1 >= len) {
            return i == 0 || CLAUSE_OPEN.indexOf(s.charAt(i - 1)) >= 0;
        }
        char next = s.charAt(i + 1);
        if (WEI_PUNCT.indexOf(next) >= 0) return true;
        for (String g : GREETING_AFTER_WEI) {
            if (s.startsWith(g, i + 1)) return true;
        }
        // Pronouns followed by eat/drink (e.g. 餵他吃, 餵你喝) are feeding, not greeting
        if (next == '他' || next == '她' || next == '它' || next == '你' || next == '我' || next == '您') {
            return false;
        }
        if (FEEDING_AFTER_WEI.indexOf(next) >= 0) return false;
        return i == 0 || CLAUSE_OPEN.indexOf(s.charAt(i - 1)) >= 0;
    }

    private static boolean shouldBeAmmoFa(String s, int i) {
        if (i == 0 || NUM_BEFORE_FA.indexOf(s.charAt(i - 1)) < 0) return false;
        if (i + 1 >= s.length()) return false;
        for (String ammo : AMMO_AFTER_FA) {
            if (s.startsWith(ammo, i + 1)) return true;
        }
        return false;
    }

    private static char surnameFixFor(char c) {
        switch (c) {
            case '於': return '于';
            case '範': return '范';
            case '樸': return '朴';
            case '鬱': return '郁';
            case '薑': return '姜';
            case '餘': return '余';
            case '遊': return '游';
            case '鐘': return '鍾';
            case '佔': return '占';
            case '嚮': return '向';
            default: return 0;
        }
    }

    private static boolean isSurnameContext(String s, int i, char c) {
        if (i > 0 && s.charAt(i - 1) == '姓') return true;
        if (i + 1 >= s.length()) return false;
        if (i > 0) {
            char prev = s.charAt(i - 1);
            if (c == '於' && YU_PREP_BEFORE.indexOf(prev) >= 0) return false;
            if (c == '範' && FAN_WORD_BEFORE.indexOf(prev) >= 0) return false;
            if (c == '餘' && YU2_WORD_BEFORE.indexOf(prev) >= 0) return false;
            if (c == '遊' && YOU_WORD_BEFORE.indexOf(prev) >= 0) return false;
        }
        for (String title : SURNAME_TITLES) {
            if (s.startsWith(title, i + 1)) return true;
        }
        return false;
    }

    /**
     * Converts a single line known to belong to a Simplified Chinese document/batch.
     * Skips lines containing Japanese kana; preserves Hong Kong usage (着, 台, 沉, 裏);
     * applies post-conversion phrase fixes.
     */
    static synchronized String convertSimplifiedLine(String s) {
        if (s == null || s.isEmpty() || containsJapaneseKana(s)) return s;
        ensureInit();
        String converted;
        if (converter != null) {
            String all = converter.transliterate(s);
            if (all.length() == s.length()) {
                StringBuilder out = new StringBuilder(s.length());
                for (int i = 0; i < s.length(); i++) {
                    char c = s.charAt(i);
                    out.append(FINE.indexOf(c) >= 0 ? c : all.charAt(i));
                }
                converted = out.toString();
            } else {
                converted = all;
            }
        } else {
            converted = fallbackToTraditional(s);
        }
        return fixConvertedPhrases(converted);
    }

    static synchronized String of(String s) {
        if (s == null || s.isEmpty() || containsJapaneseKana(s)) return s;
        ensureInit();
        if (converter == null) return fallbackToTraditional(s);
        boolean simplified = false, traditional = false;
        for (int i = 0; i < s.length() && !simplified; i++) simplified = simplified(s.charAt(i));
        if (!simplified) return s;
        for (int i = 0; i < s.length() && !traditional; i++) traditional = !simplified(s.charAt(i)) && traditional(s.charAt(i));
        // Whole, so that 头发 and 发现 come out right. A Traditional line with a slip in it: only the slip
        String all = traditional ? null : converter.transliterate(s);
        if (all != null && all.length() != s.length()) return fixConvertedPhrases(all);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (all != null) out.append(FINE.indexOf(c) >= 0 ? c : all.charAt(i));
            else out.append(simplified(c) ? converter.transliterate(String.valueOf(c)) : c);
        }
        String res = out.toString();
        return all != null ? fixConvertedPhrases(res) : res;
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

    static synchronized List<Srt.Cue> all(List<Srt.Cue> cues) {
        ensureInit();
        List<String> texts = new ArrayList<>(cues.size());
        for (Srt.Cue c : cues) texts.add(c.text);
        boolean simplifiedFile = isSimplifiedCorpus(texts);
        List<Srt.Cue> out = new ArrayList<>(cues.size());
        for (Srt.Cue c : cues) {
            out.add(new Srt.Cue(c.start, c.end, simplifiedFile ? convertSimplifiedLine(c.text) : of(c.text)));
        }
        return out;
    }

    /** Judges an entire AI translation batch together before converting to Traditional Chinese. */
    static synchronized Map<Integer, String> cleanBatch(Map<Integer, String> batch) {
        if (batch == null || batch.isEmpty()) return Collections.emptyMap();
        ensureInit();
        boolean simplifiedBatch = isSimplifiedCorpus(batch.values());
        Map<Integer, String> out = new HashMap<>(batch.size());
        for (Map.Entry<Integer, String> e : batch.entrySet()) {
            String val = e.getValue();
            out.put(e.getKey(), simplifiedBatch ? convertSimplifiedLine(val) : of(val));
        }
        return out;
    }

    static List<Srt.Cue> allSimplified(List<Srt.Cue> cues) {
        List<Srt.Cue> out = new ArrayList<>();
        for (Srt.Cue c : cues) out.add(new Srt.Cue(c.start, c.end, toSimplified(c.text)));
        return out;
    }
}
