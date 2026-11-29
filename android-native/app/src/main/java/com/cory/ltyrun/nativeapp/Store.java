package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 本机数据：打卡 / 绽放 / 设置 / 歌单。
 *
 * 打卡规则（与网页版 v6.js 一致）：开始运动 → 正常结束且超过 15 秒，自动记一次 +4%，
 * 每天只记一次，绽放封顶 100%。网页版还允许手动补记（+1/+5/+20）。
 */
final class Store {

    static final int AUTO_STEP = 4;
    static final int MIN_SEC = 15;

    private static SharedPreferences sp;

    /* 打卡 */
    static final Set<String> days = new HashSet<>();          /* 有运动的日期 */
    static final JSONObject months = new JSONObject();        /* "season|idx" -> pct */
    static int todaySessions = 0;
    static String todayKey = "";
    static int totalMin = 0;            /* 累计运动分钟 */
    static int todayMin = 0;            /* 今日运动分钟（首页统计用，对齐网页版） */

    /* 设置 */
    static String nick = "跑者";
    static String avatar = "";
    static int bpm = 160;
    static boolean metro = true;
    static String tone = "木块";
    static boolean voice = true;
    static String voiceRate = "标准";
    static boolean lowPerf = true;      /* 原生默认开低性能：只做必须的动画 */
    /** 画面效果档位（对齐网页版 v1.3）：0 实时渲染 / 1 预渲染 / 2 简洁模式 */
    static int quality = 0;
    static int bgMode = 0;              /* 0 季节渐变 / 1 图片 */
    static int bgPick = 0;              /* 0..3 内置立绘 / 4 自定义文件(bgCustom) */
    static String bgCustom = "";        /* 自定义背景图绝对路径，空 = 未导入 */
    static int bgRotate = 0;            /* 内置背景切换：0 固定 / 1 每日随机 / 2 按顺序轮换 */
    static int bgBlur = 8;
    static int bgDim = 28;
    static boolean guideDone = false;
    static boolean keepAwake = true;
    static int season = -1;             /* -1 = 按当前月份自动；0..3 = 用户手动锁定 */
    /** 自定义主题色 "#RRGGBB"；空 = 跟随季节（网页版 ⑪） */
    static String accent = "";
    static String runMode = "guide";    /* guide 跟天依跑 / follow 天依跟你跑 / custom 自定义 */

    /* 歌单 */
    static final List<String[]> playlists = new ArrayList<>(); /* {名字, 曲名\001曲名...} */

    private Store() { }

    static void load(Context c) {
        sp = c.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE);

        String d = sp.getString("days", "");
        days.clear();
        if (d.length() > 0) for (String s : d.split(",")) if (s.length() > 0) days.add(s);

        try {
            String m = sp.getString("months", "{}");
            JSONObject o = new JSONObject(m);
            JSONArray ks = o.names();
            if (ks != null) for (int i = 0; i < ks.length(); i++) {
                String k = ks.getString(i);
                months.put(k, o.optInt(k, 0));
            }
        } catch (Exception e) { }

        todayKey = dayKey(0);
        todaySessions = sp.getInt("s_" + todayKey, 0);
        totalMin = sp.getInt("totalmin", 0);
        todayMin = sp.getInt("min_" + todayKey, 0);

        nick = sp.getString("nick", "跑者");
        avatar = sp.getString("avatar", "");
        bpm = sp.getInt("bpm", 160);
        metro = sp.getBoolean("metro", true);
        tone = sp.getString("tone", "木块");
        voice = sp.getBoolean("voice", true);
        voiceRate = sp.getString("vrate", "标准");
        lowPerf = sp.getBoolean("lowperf", true);
        quality = sp.getInt("quality", 0);
        bgMode = sp.getInt("bgmode", 0);
        bgPick = sp.getInt("bgpick", 0);
        bgCustom = sp.getString("bgcustom", "");
        /* 换包重装/数据清理后文件可能已不在：失效的自定义路径自动回落到内置图 */
        if (bgPick == 4 && (bgCustom == null || bgCustom.isEmpty()
                || !new java.io.File(bgCustom).exists())) {
            bgCustom = "";
            bgPick = 0;
            if (bgMode == 1) bgMode = 1; /* 图片模式保留，落到内置第一张 */
        }
        bgRotate = sp.getInt("bgrot2", 0);
        bgBlur = sp.getInt("bgblur", 8);
        bgDim = sp.getInt("bgdim", 28);
        guideDone = sp.getBoolean("guide", false);
        keepAwake = sp.getBoolean("awake", true);
        season = sp.getInt("season", -1);
        accent = sp.getString("accent", "");
        runMode = sp.getString("runmode", "guide");

        playlists.clear();
        try {
            JSONArray a = new JSONArray(sp.getString("pls", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                playlists.add(new String[]{o.optString("n"), o.optString("s")});
            }
        } catch (Exception e) { }
    }

    static void save() {
        if (sp == null) return;
        StringBuilder sb = new StringBuilder();
        for (String s : days) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        SharedPreferences.Editor e = sp.edit();
        e.putString("days", sb.toString());
        e.putString("months", months.toString());
        e.putInt("s_" + todayKey, todaySessions);
        e.putInt("totalmin", totalMin);
        e.putInt("min_" + todayKey, todayMin);

        e.putString("nick", nick);
        e.putString("avatar", avatar);
        e.putInt("bpm", bpm);
        e.putBoolean("metro", metro);
        e.putString("tone", tone);
        e.putBoolean("voice", voice);
        e.putString("vrate", voiceRate);
        e.putBoolean("lowperf", lowPerf);
        e.putInt("quality", quality);
        e.putInt("bgmode", bgMode);
        e.putInt("bgpick", bgPick);
        e.putString("bgcustom", bgCustom);
        e.putInt("bgrot2", bgRotate);
        e.putInt("bgblur", bgBlur);
        e.putInt("bgdim", bgDim);
        e.putBoolean("guide", guideDone);
        e.putBoolean("awake", keepAwake);
        e.putInt("season", season);
        e.putString("accent", accent);
        e.putString("runmode", runMode);

        JSONArray a = new JSONArray();
        for (String[] p : playlists) {
            try {
                JSONObject o = new JSONObject();
                o.put("n", p[0]);
                o.put("s", p[1]);
                a.put(o);
            } catch (Exception ex) { }
        }
        e.putString("pls", a.toString());
        e.apply();
    }

    /* ================= 日期 ================= */

    static String dayKey(int offsetDays) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, offsetDays);
        return c.get(Calendar.YEAR) + "-" + pad(c.get(Calendar.MONTH) + 1) + "-" + pad(c.get(Calendar.DAY_OF_MONTH));
    }

    private static String pad(int n) { return n < 10 ? "0" + n : "" + n; }

    static boolean doneToday() { return days.contains(todayKey); }

    static int todayCount() { return todaySessions; }

    /** 本周 7 天：周一 → 周日，true 表示那天有记录 */
    static boolean[] week() {
        boolean[] r = new boolean[7];
        Calendar c = Calendar.getInstance();
        int dow = c.get(Calendar.DAY_OF_WEEK);            /* 周日=1 */
        int back = (dow == Calendar.SUNDAY) ? 6 : dow - 2; /* 回到周一 */
        for (int i = 0; i < 7; i++) {
            r[i] = days.contains(dayKey(i - back));
        }
        return r;
    }

    /** 今天是本周第几天（0=周一） */
    static int weekPos() {
        Calendar c = Calendar.getInstance();
        int dow = c.get(Calendar.DAY_OF_WEEK);
        return (dow == Calendar.SUNDAY) ? 6 : dow - 2;
    }

    /** 连续天数：今天打过就从今天数，否则从昨天数 */
    static int streak() {
        int n = 0;
        int start = days.contains(todayKey) ? 0 : -1;
        for (int i = start; i > -400; i--) {
            if (days.contains(dayKey(i))) n++;
            else break;
        }
        return n;
    }

    /* ================= 绽放 ================= */

    /** 当前季节在「一年中的第几个月」：0/1/2 */
    static int monthIdx() {
        int m = Calendar.getInstance().get(Calendar.MONTH) + 1;
        int[] ms = T.FLOWER_MONTHS[T.season];
        for (int i = 0; i < 3; i++) if (ms[i] == m) return i;
        return 1;
    }

    static int monthPct(int season, int idx) {
        return months.optInt(season + "|" + idx, 0);
    }

    static int curPct() { return monthPct(T.season, monthIdx()); }

    /** 季节总绽放：三个月平均 */
    static int seasonPct(int season) {
        return (monthPct(season, 0) + monthPct(season, 1) + monthPct(season, 2)) / 3;
    }

    static void setMonthPct(int season, int idx, int v) {
        v = Math.max(0, Math.min(100, v));
        try { months.put(season + "|" + idx, v); } catch (Exception e) { }
    }

    /**
     * 自动打卡。seconds = 本次运动秒数。
     * @return 本次增加的百分比，0 表示不记（太短 / 今天已记过）
     */
    static int autoCheckin(int seconds) {
        if (seconds < MIN_SEC) return 0;
        /* 分钟每次都记，百分比每天只记一次（与网页版 v6 的行为一致） */
        todayMin += Math.max(1, Math.round(seconds / 60f));
        totalMin += Math.max(1, Math.round(seconds / 60f));
        if (doneToday()) { save(); return 0; }

        int before = curPct();
        int after = Math.min(100, before + AUTO_STEP);
        setMonthPct(T.season, monthIdx(), after);
        days.add(todayKey);
        todaySessions++;
        save();
        return after - before;
    }

    /** 手动补记 */
    static int manualCheckin(int step) {
        int before = curPct();
        int after = Math.max(0, Math.min(100, before + step));
        setMonthPct(T.season, monthIdx(), after);
        days.add(todayKey);
        todaySessions++;
        save();
        return after - before;
    }

    /* ================= 歌单 ================= */

    static void addPlaylist(String name, List<String> songs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < songs.size(); i++) {
            if (i > 0) sb.append('\001');
            sb.append(songs.get(i).replace('\001', ' '));
        }
        playlists.add(0, new String[]{name, sb.toString()});
        save();
    }

    static List<String> playlistSongs(String[] pl) {
        List<String> r = new ArrayList<>();
        if (pl == null || pl[1] == null || pl[1].length() == 0) return r;
        for (String s : pl[1].split("\001")) if (s.length() > 0) r.add(s);
        return r;
    }

    /* ================= 重置 ================= */

    static void resetAll(Context c) {
        days.clear();
        for (String k : jsonKeys()) {
            try { months.remove(k); } catch (Exception e) { }
        }
        todaySessions = 0;
        playlists.clear();
        nick = "跑者";
        avatar = "";
        bgMode = 0;
        bgPick = 0;
        bgCustom = "";
        bgRotate = 0;
        bgBlur = 8;
        bgDim = 28;
        quality = 0;
        season = -1;
        accent = "";
        save();
        try { c.getSharedPreferences("lty_lib", Context.MODE_PRIVATE).edit().clear().apply(); } catch (Exception e) { }
    }

    private static List<String> jsonKeys() {
        List<String> r = new ArrayList<>();
        JSONArray ks = months.names();
        if (ks != null) for (int i = 0; i < ks.length(); i++) r.add(ks.optString(i));
        return r;
    }
}
