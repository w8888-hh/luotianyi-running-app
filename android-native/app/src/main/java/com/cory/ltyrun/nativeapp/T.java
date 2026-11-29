package com.cory.ltyrun.nativeapp;

import android.graphics.Color;

/**
 * 视觉常量 + 四季主题。
 *
 * 色值取自网页版 patch.js 的 THEME（浅底上主色必须压深，否则白字压不住、文字发虚）。
 * 每个季节三档：ACC 主色（按钮底）/ ACC_D 柔光（光晕、渐变）/ ACC_INK 文字色（浅底可读）。
 * 这三个字段是 static 非 final —— 切季节时整体换掉，旧 View 重建后自动跟上。
 */
final class T {

    /* ---------- 底色 ---------- */
    static final int BG = 0xFFFBF9F7;          /* 暖白 */
    static final int BG_2 = 0xFFF4F1FA;        /* 淡紫 */
    static final int PAPER = 0xFFFFFFFF;

    /* ---------- 玻璃 ---------- */
    static final int GLASS = 0xF2FFFFFF;       /* .95 实玻璃 */
    static final int GLASS_2 = 0x8AFFFFFF;     /* .54 薄玻璃 */
    static final int GLASS_HI = 0xFFFFFFFF;
    static final int CARD = 0xF7FFFFFF;        /* 列表项这类要更实的白 */
    static final int BD_W = 0xEFFFFFFF;        /* 白色内高光边 */

    /*
     * 文字三级（带 alpha）。原来是 60% / 36% —— 在纯色底上和网页一致，
     * 但背景换成照片后（用户现在就是自定义花图），36% 的灰字直接糊进花纹里，
     * 就是「有文字看不清」。整体抬到 75% / 54%：层级还在（100 > 75 > 54），
     * 但任何明暗的背景上都能读。
     */
    static final int TX = 0xFF241F35;
    static final int TX2 = 0xBE241F35;         /* 75% */
    static final int TX3 = 0x8A241F35;         /* 54% */

    /* ---------- 洛天依蓝：所有「数据」用 ---------- */
    static final int LUO = 0xFF2E93D6;
    static final int LUO_SOFT = 0x1A2E93D6;

    /* ---------- 功能色 ---------- */
    static final int OK = 0xFF1FA97C;
    static final int WARN = 0xFFE08A2E;
    static final int DANGER = 0xFFE4546E;

    /* ---------- 分隔线 ---------- */
    static final int BD = 0x1A584C7C;
    static final int BD2 = 0x33584C7C;

    static final int NAV_BG = 0xFFFFFFFF;

    /* ================= 四季主题 ================= */

    /** {主色, 柔光, 文字色} */
    static final int[][] SEASON = {
            {0xFFE05C8C, 0xFFF7B8CE, 0xFFB23A63},   /* 春 · 桃 */
            {0xFF12A184, 0xFF8FE0CE, 0xFF0B7A64},   /* 夏 · 荷 */
            {0xFFE4711F, 0xFFF8BE93, 0xFFB8511A},   /* 秋 · 芙蓉 */
            {0xFF5E6DDB, 0xFFB6BEF7, 0xFF4653B8},   /* 冬 · 梅 */
    };

    static final String[] FLOWER_KEY = {"peach", "lotus", "hibiscus", "plum"};
    static final String[] FLOWER_NAME = {"春桃", "夏荷", "秋芙蓉", "冬梅"};
    static final String[] FLOWER_TITLE = {"春 · 桃", "夏 · 荷", "秋 · 芙蓉", "冬 · 梅"};
    static final String[] FLOWER_SEASON = {"春天 · 桃花", "夏天 · 荷花", "秋天 · 芙蓉", "冬天 · 梅花"};
    static final String[] FLOWER_SUB = {
            "洛天依陪你 · 一朵花开满春天",
            "洛天依陪你 · 一朵花开满夏天",
            "洛天依陪你 · 一朵花开满秋天",
            "洛天依陪你 · 一朵花开满冬天",
    };
    /** 每季对应的月份（1-based） */
    static final int[][] FLOWER_MONTHS = {{3, 4, 5}, {6, 7, 8}, {9, 10, 11}, {12, 1, 2}};

    static int season = 2;   /* 默认秋，和网页版首页一致 */

    static int ACC = SEASON[2][0];
    static int ACC_D = SEASON[2][1];
    static int ACC_INK = SEASON[2][2];

    /** 自定义主题色（"#RRGGBB"）；空串 = 跟随季节。对齐网页版 ⑪ 自定义主题色 */
    static String customAccent = "";

    static final String[] TAB_NAME = {"首页", "赏花", "跑步", "音乐", "设置"};

    /** 预设色板：第一格是「跟随季节」，其余与网页版 v7.js 的 PRESETS 一致 */
    static final String[] PRESETS = {
            "#66CCFF", "#E05C8C", "#12A184", "#E4711F", "#5E6DDB", "#2E93D6",
            "#8B5CF6", "#E4546E", "#0EA5A4", "#F2C14E", "#3FA796", "#C06C84",
            "#6C5CE7", "#F0783C", "#26A69A", "#EC407A", "#7E57C2",
    };

    static void setSeason(int i) {
        if (i < 0 || i > 3) i = 2;
        season = i;
        paintAccent();
    }

    /**
     * 设置自定义主题色；传空或非法值表示回到「跟随季节」。
     *
     * 推导规则与网页版 paintAccent() 逐条一致：
     *   ACC     = 原色
     *   ACC_D   = lighten(0.62)   —— 光晕、渐变、柔光底
     *   ACC_INK = darken(0.30)    —— 浅底上的文字色（不压深就白字发虚）
     */
    static void setAccent(String hex) {
        customAccent = normalizeHex(hex);
        paintAccent();
    }

    /** 把 "#66ccff" / "66CCFF" / "#6cf" 统一成 "#66CCFF"；非法返回空串 */
    static String normalizeHex(String hex) {
        if (hex == null) return "";
        String s = hex.trim().toUpperCase();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() == 3) {
            s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
        }
        if (s.length() != 6) return "";
        for (int i = 0; i < 6; i++) {
            char c = s.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F');
            if (!ok) return "";
        }
        return "#" + s;
    }

    /** 按当前「季节 + 自定义色」重算三档色。所有换色路径都必须走这里 */
    static void paintAccent() {
        String hex = normalizeHex(customAccent);
        if (hex.length() == 7) {
            int c = Color.parseColor(hex);
            ACC = c | 0xFF000000;
            ACC_D = mix(ACC, 0xFFFFFFFF, 0.62f);   /* lighten .62 */
            ACC_INK = mix(ACC, 0xFF000000, 0.30f); /* darken .30 */
        } else {
            int i = (season < 0 || season > 3) ? 2 : season;
            ACC = SEASON[i][0];
            ACC_D = SEASON[i][1];
            ACC_INK = SEASON[i][2];
        }
    }

    /** 页面底色上端的季节柔光 */
    static int bgTop() {
        return mix(BG, ACC_D, 0.30f);
    }

    /** 页面底色下端 */
    static int bgBot() {
        return mix(BG_2, ACC_D, 0.10f);
    }

    static int alpha(int c, float a) {
        int x = (int) (a * 255);
        if (x < 0) x = 0;
        if (x > 255) x = 255;
        return (c & 0x00FFFFFF) | (x << 24);
    }

    static int mix(int a, int b, float t) {
        if (t < 0) t = 0;
        if (t > 1) t = 1;
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.rgb(
                (int) (ar + (br - ar) * t),
                (int) (ag + (bg - ag) * t),
                (int) (ab + (bb - ab) * t));
    }

    /** 把 0xFFRRGGBB 变成 rgb 三元组，给渐变用 */
    static int[] rgb(int c) {
        return new int[]{Color.red(c), Color.green(c), Color.blue(c)};
    }
}
