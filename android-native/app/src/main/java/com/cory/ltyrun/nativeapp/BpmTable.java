package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.HashMap;

/** BPM 预制表：与网页版 ext.js 里的表逐条一致（由脚本生成，别手改） */
final class BpmTable {

    static final HashMap<String, Integer> RAW = new HashMap<>();
    static final HashMap<String, Integer> NORM = new HashMap<>();
    /** 本机识别过、已记住的结果，键为归一化曲名 */
    static final HashMap<String, Integer> USER = new HashMap<>();
    private static final String SP = "bpm_user";

    static {
        HashMap<String, Integer> m = RAW;
        put(m, "66ccff", 128);
        put(m, "达拉崩吧", 140);
        put(m, "权御天下", 145);
        put(m, "九九八十一", 150);
        put(m, "万神纪", 140);
        put(m, "天行健", 132);
        put(m, "霜雪千年", 128);
        put(m, "牵丝戏", 96);
        put(m, "赤伶", 100);
        put(m, "芒种", 128);
        put(m, "琵琶行", 116);
        put(m, "广寒宫", 122);
        put(m, "白鸟过河滩", 130);
        put(m, "锦鲤抄", 124);
        put(m, "棠梨煎雪", 118);
        put(m, "春不渡", 120);
        put(m, "参商", 110);
        put(m, "故人叹", 104);
        put(m, "山水之间", 108);
        put(m, "青丝", 126);
        put(m, "清明上河图", 124);
        put(m, "生僻字", 132);
        put(m, "一人之下", 138);
        put(m, "起风了", 112);
        put(m, "极乐净土", 146);
        put(m, "大鱼", 96);
        put(m, "画心", 96);
        put(m, "红昭愿", 128);
        put(m, "离人愁", 128);
        put(m, "盗将行", 128);
        put(m, "童话镇", 128);
        put(m, "千本樱", 154);
        put(m, "千本桜", 154);
        put(m, "病名は愛だった", 136);
        put(m, "夜に駆ける", 130);
        put(m, "ヴァンパイア", 164);
        put(m, "神っぽいな", 146);
        put(m, "フォニイ", 150);
        put(m, "少女レイ", 128);
        put(m, "命に嫌われている", 136);
        put(m, "ドライフラワー", 130);
        put(m, "可爱くてごめん", 140);
        put(m, "私は最強", 128);
        put(m, "群青", 135);
        put(m, "唱", 130);
        put(m, "廻廻奇譚", 172);
        put(m, "残酷な天使のテーゼ", 128);
        put(m, "ロキ", 150);
        put(m, "ハッピーシンセサイザ", 150);
        put(m, "メルト", 130);
        put(m, "ワールドイズマイン", 130);
        put(m, "えれくとりっく・えんじぇぅ", 145);
        put(m, "砂の惑星", 130);
        put(m, "マトリョシカ", 148);
        put(m, "パンダヒーロー", 150);
        put(m, "アンハッピーリフレイン", 190);
        put(m, "tell your world", 128);
        put(m, "odds&ends", 130);
        put(m, "king", 140);
        put(m, "春を告げる", 118);
        put(m, "酔いどれ知らず", 124);
        put(m, "可愛いだけじゃダメかしら", 140);
        put(m, "稻香", 106);
        put(m, "晴天", 138);
        put(m, "七里香", 108);
        put(m, "告白气球", 100);
        put(m, "夜曲", 128);
        put(m, "兰亭序", 118);
        put(m, "青花瓷", 116);
        put(m, "双截棍", 100);
        put(m, "以父之名", 96);
        put(m, "简单爱", 108);
        put(m, "说好不哭", 132);
        put(m, "mojito", 115);
        put(m, "小苹果", 130);
        put(m, "最炫民族风", 128);
        put(m, "野狼disco", 128);
        put(m, "沙漠骆驼", 128);
        put(m, "学猫叫", 128);
        put(m, "爱情买卖", 128);
        put(m, "倍儿爽", 130);
        put(m, "海草舞", 128);
        put(m, "卡路里", 128);
        put(m, "燃烧我的卡路里", 128);
        put(m, "阳光彩虹小白马", 128);
        put(m, "追梦赤子心", 120);
        put(m, "倔强", 140);
        put(m, "干杯", 168);
        put(m, "温柔", 108);
        put(m, "平凡之路", 116);
        put(m, "夜空中最亮的星", 112);
        put(m, "海阔天空", 74);
        put(m, "光辉岁月", 120);
        put(m, "千千阙歌", 90);
        put(m, "爱情转移", 104);
        put(m, "十年", 92);
        put(m, "浮夸", 140);
        put(m, "说散就散", 132);
        put(m, "后来的我们", 88);
        put(m, "慢慢喜欢你", 92);
        put(m, "光年之外", 124);
        put(m, "泡沫", 132);
        put(m, "倒数", 128);
        put(m, "演员", 128);
        put(m, "模特", 120);
        put(m, "李白", 130);
        put(m, "成都", 108);
        put(m, "离歌", 96);
        put(m, "酒醉的蝴蝶", 128);
        put(m, "可可托海的牧羊人", 108);
        put(m, "那女孩对我说", 100);
        put(m, "孤勇者", 128);
        put(m, "花海", 100);
        put(m, "晴天(周杰伦)", 138);
        put(m, "sunflower", 90);
        put(m, "blinding lights", 171);
        put(m, "shape of you", 96);
        put(m, "believer", 125);
        put(m, "thunder", 168);
        put(m, "counting stars", 122);
        put(m, "faded", 90);
        put(m, "alone", 97);
        put(m, "on my way", 130);
        put(m, "level up", 128);
        put(m, "happy", 160);
        put(m, "stronger", 104);
        put(m, "titanium", 126);
        put(m, "wake me up", 124);
        put(m, "a sky full of stars", 125);
        put(m, "viva la vida", 138);
        put(m, "eye of the tiger", 109);
        put(m, "uptown funk", 115);
        put(m, "shake it off", 160);
        put(m, "roar", 90);
        put(m, "firework", 124);
        put(m, "timber", 130);
        put(m, "animals", 128);
        put(m, "rather be", 121);
        put(m, "sugar", 120);
        put(m, "cheap thrills", 100);
        put(m, "sorry", 100);
        put(m, "closer", 95);
        put(m, "something just like this", 103);
        put(m, "senorita", 117);
        put(m, "havana", 105);
        put(m, "despacito", 89);
        put(m, "dance monkey", 98);
        put(m, "memories", 91);
        put(m, "perfect", 95);
        put(m, "photograph", 108);
        put(m, "yellow", 87);
        put(m, "fix you", 138);
        put(m, "paradise", 140);
        put(m, "till i collapse", 171);
        put(m, "lose yourself", 171);
        put(m, "remember the name", 84);
        put(m, "survivor", 120);
        put(m, "the nights", 126);
        put(m, "hey brother", 125);
        put(m, "waiting for love", 128);
        put(m, "without you", 128);
        put(m, "in the name of love", 128);
        put(m, "seve", 126);
        put(m, "turn down for what", 100);
        put(m, "bangarang", 128);
        put(m, "clarity", 128);
        put(m, "feel so close", 128);
        put(m, "adventure of a lifetime", 112);
        put(m, "hymn for the weekend", 90);
        put(m, "bad guy", 135);
        put(m, "old town road", 136);
        put(m, "rockstar", 150);
        put(m, "lucid dreams", 84);
        put(m, "sicko mode", 155);
        put(m, "humble", 150);
        put(m, "industry baby", 150);
        put(m, "montero", 178);
        put(m, "stay", 102);
        put(m, "ghost", 128);
        put(m, "heat waves", 81);
        put(m, "as it was", 174);
        put(m, "sunroof", 130);
        put(m, "unholy", 131);
        put(m, "flowers", 118);
        put(m, "gangnam style", 132);
        put(m, "江南style", 132);
        put(m, "dynamite", 114);
        put(m, "butter", 110);
        put(m, "how you like that", 130);
        put(m, "kill this love", 132);
        put(m, "ddu-du ddu-du", 130);
        put(m, "fantastic baby", 130);
        put(m, "bang bang bang", 130);
        put(m, "deja vu", 154);
        put(m, "running in the 90s", 158);
        put(m, "gas gas gas", 158);
        put(m, "eurobeat", 160);
        put(m, "initial d", 160);
        put(m, "night of fire", 158);

        /* 随 App 内置的 4 首示范曲：2026-11-21 用网页版 analyzeSegment 原算法
           在本地解码的 PCM 上实测（每首取 6 段 18s，按 1x/2x/3x 归一投票）。
           别按感觉改：越冰船 6 段里 3 段 146、2 段 73、1 段 58（146 的前奏慢速段）。 */
        put(m, "越冰船", 146);
        put(m, "风吹过", 66);
        put(m, "monologue", 65);
        put(m, "风之子", 73);

        for (String k : RAW.keySet()) {
            String n = norm(k);
            if (n.length() > 0 && !NORM.containsKey(n)) NORM.put(n, RAW.get(k));
        }
    }

    private static void put(HashMap<String, Integer> m, String k, int v) { m.put(k, v); }

    /** 歌名归一化：小写、去扩展名 / 括号内容 / 音质标记 / 开头序号 / 符号 */
    static String norm(String n) {
        if (n == null) return "";
        String s = n.toLowerCase();
        s = s.replaceAll("\\.[a-z0-9]{2,4}$", "");
        s = s.replaceAll("[\\uFF08(\\[\\u3010].*?[)\\]\\u3011]", "");
        s = s.replaceAll("\\b(feat|ft|remix|live|cover|ver|version|mv|official|hq|320k|flac|inst|instrumental)\\b\\.?", "");
        s = s.replaceAll("^\\s*\\d{1,2}[\\s._-]+", "");
        s = s.replaceAll("[\\s_\\-\\u00b7\\u3001,\\uFF0C.\\u3002\\u0022\\u0027\\u2018\\u2019\\u201c\\u201d!\\uFF01?:\\uFF1A;\\uFF1B]+", "");
        return s.trim();
    }

    static int lookup(String name) {
        String n = norm(name);
        if (n.length() == 0) return 0;
        Integer exact = NORM.get(n);
        if (exact != null) return exact;
        Integer mine = USER.get(n);
        if (mine != null) return mine;

        int best = 0, bestLen = 0;
        for (String k : NORM.keySet()) {
            if (k.length() < 2 || k.equals(n)) continue;
            boolean tail = n.length() > k.length() && n.endsWith(k);
            boolean mid = k.length() >= 4 && n.contains(k) && (float) k.length() / n.length() >= 0.5f;
            if ((tail || mid) && k.length() > bestLen) {
                best = NORM.get(k);
                bestLen = k.length();
            }
        }
        if (best > 0) return best;
        /* 内置表没命中，再在「本机识别过」的库里模糊找一遍 */
        for (String k : USER.keySet()) {
            if (k.length() < 2 || k.equals(n)) continue;
            boolean tail = n.length() > k.length() && n.endsWith(k);
            boolean mid = k.length() >= 4 && n.contains(k) && (float) k.length() / n.length() >= 0.5f;
            if ((tail || mid) && k.length() > bestLen) {
                best = USER.get(k);
                bestLen = k.length();
            }
        }
        return best;
    }

    /** 启动时把上次识别过的结果读回内存 */
    static void init(Context c) {
        USER.clear();
        try {
            SharedPreferences sp = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
            JSONObject o = new JSONObject(sp.getString("map", "{}"));
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                int v = o.optInt(k, 0);
                if (v > 0) USER.put(k, v);
            }
        } catch (Exception e) { }
    }

    /** 本机识别成功后记住，下次同名歌直接命中，不再重复分析 */
    static void remember(Context c, String name, int bpm) {
        if (bpm <= 0) return;
        String n = norm(name);
        if (n.length() == 0) return;
        if (NORM.containsKey(n)) return;      /* 内置表更可靠，不覆盖 */
        if (USER.containsKey(n) && USER.get(n) == bpm) return;
        USER.put(n, bpm);
        try {
            SharedPreferences sp = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
            JSONObject o = new JSONObject(sp.getString("map", "{}"));
            o.put(n, bpm);
            sp.edit().putString("map", o.toString()).apply();
        } catch (Exception e) { }
    }

    static int size() { return NORM.size() + USER.size(); }
}
