package com.cory.ltyrun.nativeapp;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;

/**
 * 首页：问候 → 连续天数 → 花房大卡 → 季节 → 步频 → 心率入口 → 今日打卡 → 四格统计 → 本周。
 *
 * 视觉基线是网页版，再往上抬：花卡圆角 28 + 真实投影 + 季节光晕，百分比做成玻璃药丸，
 * 统计数字用等宽紧字距（读数不跳），本周格用主色完成态。
 */
public class HomeView extends ScrollView implements MainActivity.Page {

    private final MainActivity a;
    private final Player player;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private FlowerView flower;
    private TextView greet, greetSub, streakNum, flowerName, flowerSub, pctTxt, monthTxt;
    private TextView todayTxt, todaySub, weekSum;
    private TextView[] statVals = new TextView[4];
    private View[] weekDots = new View[7];
    private TextView[] weekLbl = new TextView[7];
    private LinearLayout pillRow;
    private U.Slider bpmSlider;
    private TextView bpmVal;
    private LinearLayout[] modeBtns = new LinearLayout[3];
    private TextView modeHint;
    private LinearLayout bpmArea;

    public HomeView(MainActivity act, Player p) {
        super(act);
        this.a = act;
        this.player = p;
        setFillViewport(true);
        setClipToPadding(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        build();
        refreshData();
    }

    /* ---------------- 结构 ---------------- */

    private void build() {
        LinearLayout col = U.col();
        col.setPadding(U.dp(20), U.dp(14), U.dp(20), U.dp(24));
        addView(col, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        /* 头部 */
        LinearLayout head = U.row();
        LinearLayout ht = U.col();
        greet = U.tv("", 26, T.TX, true);
        greet.setLetterSpacing(-0.02f);
        greetSub = U.tv("洛天依陪跑 · AUTUMN 2026", 10.5f, T.TX2, false);
        greetSub.setLetterSpacing(0.14f);
        U.readable(greetSub);
        greetSub.setPadding(0, U.dp(5), 0, 0);
        ht.addView(greet);
        ht.addView(greetSub);
        head.addView(ht, U.lpw(1f));

        TextView avatar = U.tv(nick0(), 13, T.ACC_INK, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(U.glass(99));
        U.shadow(avatar, 5, 0x2E6A548C);
        avatar.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.selectTab(4); }
        });
        LinearLayout.LayoutParams alp = U.lp(U.dp(44), U.dp(44));
        alp.leftMargin = U.dp(10);
        head.addView(avatar, alp);
        col.addView(head);

        /* 连续天数 */
        LinearLayout badgeRow = U.row();
        LinearLayout badge = U.row();
        badge.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 99));
        badge.setPadding(U.dp(11), U.dp(6), U.dp(12), U.dp(6));
        TextView bdot = U.tv("●", 7.5f, T.ACC, false);
        badge.addView(bdot);
        TextView bl = U.tv(" 连续 ", 12, T.ACC_INK, false);
        badge.addView(bl);
        streakNum = U.num("0", 12.5f, T.ACC_INK, true);
        badge.addView(streakNum);
        badge.addView(U.tv(" 天", 12, T.ACC_INK, false));
        badgeRow.addView(badge);
        badgeRow.addView(new View(a), U.spring());
        LinearLayout.LayoutParams brp = U.matchH();
        brp.topMargin = U.dp(14);
        col.addView(badgeRow, brp);

        /* 花房大卡 —— 网页版 .home-flower 是透明背景，花直接坐在页面渐变上；
           原生之前垫了玻璃卡，半透明白膜叠在花后面就是「灰蒙蒙」的来源，去掉 */
        LinearLayout card = U.col();
        LinearLayout.LayoutParams clp = U.matchH();
        clp.topMargin = U.dp(12);
        col.addView(card, clp);

        FrameLayout stage = new FrameLayout(a);
        card.addView(stage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(340)));

        flower = new FlowerView(a);
        flower.load(T.FLOWER_KEY[T.season]);
        stage.addView(flower, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        /* 花下沿居中百分比玻璃药丸（网页 .hf-pct 的位置） */
        LinearLayout pctPill = U.row();
        pctPill.setBackground(U.glass(99));
        pctPill.setPadding(U.dp(13), U.dp(6), U.dp(13), U.dp(6));
        U.shadow(pctPill, 7, 0x356A548C);
        pctTxt = U.num("0%", 15, T.ACC_INK, true);
        monthTxt = U.tv("", 8.5f, T.TX3, false);
        monthTxt.setPadding(U.dp(6), 0, 0, 0);
        pctPill.addView(pctTxt);
        pctPill.addView(monthTxt);
        FrameLayout.LayoutParams pplp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pplp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
        pplp.bottomMargin = U.dp(4);
        stage.addView(pctPill, pplp);

        /* 卡底部：花名 + 去跑步 */
        LinearLayout meta = U.row();
        meta.setPadding(U.dp(20), U.dp(6), U.dp(18), U.dp(18));
        LinearLayout mt = U.col();
        flowerName = U.tv(T.FLOWER_TITLE[T.season], 23, T.TX, true);
        flowerName.setLetterSpacing(-0.02f);
        flowerSub = U.tv(T.FLOWER_SUB[T.season], 11.5f, T.TX2, false);
        U.readable(flowerSub);
        flowerSub.setPadding(0, U.dp(5), 0, 0);
        mt.addView(flowerName);
        mt.addView(flowerSub);
        meta.addView(mt, U.lpw(1f));

        TextView go = U.tv("去跑步", 12.5f, 0xFFFFFFFF, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(U.accBtn(T.ACC, 22));
        U.glow(go, 9);
        go.setPadding(U.dp(18), U.dp(11), U.dp(18), U.dp(11));
        go.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.selectTab(2); }
        });
        meta.addView(go);
        LinearLayout.LayoutParams mlp = U.matchH();
        mlp.topMargin = U.dp(-6);
        card.addView(meta, mlp);

        /* 季节 */
        pillRow = U.row();
        LinearLayout.LayoutParams plp = U.matchH();
        plp.topMargin = U.dp(14);
        col.addView(pillRow, plp);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView p = U.tv(T.FLOWER_NAME[i], 11, T.TX2, false);
            p.setGravity(Gravity.CENTER);
            p.setPadding(0, U.dp(9), 0, U.dp(9));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 3 ? U.dp(7) : 0;
            p.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    a.setSeason(idx, loc[0] + v.getWidth() / 2f, loc[1] + v.getHeight() / 2f);
                }
            });
            pillRow.addView(p, lp);
        }
        paintPills();

        /* 跑法选择卡（网页版 v1.3 首页 mode-card：三模式 + 一句话说明 + 自定义时无级调步频） */
        LinearLayout modeCard = card();
        LinearLayout modeRow = U.row();
        String[][] modes = {
                {"天依跟你跑", "跟着你的心率"}, {"跟天依跑", "天依带你加速"}, {"自定义", "自己定步频"},
        };
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout mb = U.col();
            mb.setGravity(Gravity.CENTER);
            mb.setPadding(U.dp(4), U.dp(10), U.dp(4), U.dp(10));
            TextView t1 = U.tv(modes[i][0], 11.5f, T.TX, true);
            t1.setGravity(Gravity.CENTER);
            TextView t2 = U.tv(modes[i][1], 8.5f, T.TX3, false);
            t2.setGravity(Gravity.CENTER);
            t2.setPadding(0, U.dp(3), 0, 0);
            mb.addView(t1);
            mb.addView(t2);
            LinearLayout.LayoutParams mlp2 = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            mlp2.rightMargin = i < 2 ? U.dp(6) : 0;
            mb.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Store.runMode = new String[]{"follow", "guide", "custom"}[idx];
                    Store.save();
                    paintModes();
                    /* 切到自定义时念一句「迈开步子」；跟随/引导各有自己的节奏 */
                    Voice.say("bpmMode", Voice.P_TALK);
                }
            });
            modeRow.addView(mb, mlp2);
            modeBtns[i] = mb;
        }
        modeCard.addView(modeRow);

        modeHint = U.tv("", 9.5f, T.TX3, false);
        modeHint.setPadding(U.dp(4), U.dp(8), U.dp(4), 0);
        modeCard.addView(modeHint);

        bpmArea = U.col();
        LinearLayout bpmTop = U.row();
        bpmTop.addView(U.tv("步频", 10.5f, T.TX2, false));
        bpmTop.addView(new View(a), U.spring());
        bpmVal = U.num(Store.bpm + "", 15, T.ACC_INK, true);
        bpmTop.addView(bpmVal);
        bpmTop.addView(U.tv(" BPM", 9.5f, T.TX3, false));
        LinearLayout.LayoutParams btlp = U.matchH();
        btlp.topMargin = U.dp(10);
        bpmArea.addView(bpmTop, btlp);

        bpmSlider = new U.Slider(a);
        bpmSlider.setAccent(T.ACC);
        bpmSlider.set(60, 220, 1, Store.bpm);
        bpmSlider.cb = new U.Slider.OnChange() {
            @Override public void onChange(int v, boolean fromUser) {
                bpmVal.setText(String.valueOf(v));
                Store.bpm = v;
                Store.save();
            }
        };
        LinearLayout.LayoutParams bslp = U.matchH();
        bslp.topMargin = U.dp(8);
        bpmArea.addView(bpmSlider, bslp);

        LinearLayout bpmScale = U.row();
        for (String s : new String[]{"60", "110", "160", "220"}) {
            TextView t = U.tv(s, 8.5f, T.TX3, false);
            bpmScale.addView(t, U.lpw(1f));
        }
        bpmArea.addView(bpmScale);
        modeCard.addView(bpmArea);

        /* 心率入口 */
        LinearLayout hr = card();
        LinearLayout hrRow = U.row();
        TextView hrIco = U.tv("♥", 15, T.DANGER, true);
        hrIco.setGravity(Gravity.CENTER);
        hrIco.setBackground(U.shape(T.alpha(T.DANGER, 0.10f), 12));
        hrRow.addView(hrIco, U.lp(U.dp(34), U.dp(34)));
        LinearLayout hrTxt = U.col();
        hrTxt.setPadding(U.dp(10), 0, 0, 0);
        hrTxt.addView(U.tv("连接手环 / 手表", 12.5f, T.TX, true));
        hrTxt.addView(U.tv("实时心率 · 跑起来更安心", 9.5f, T.TX3, false));
        hrRow.addView(hrTxt, U.lpw(1f));
        hrRow.addView(U.tv("去连接 ›", 10.5f, T.ACC_INK, true));
        hr.addView(hrRow);
        hr.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                a.openOverlay(new HrSheet(a, player));
            }
        });

        /* 今日卡 */
        LinearLayout today = U.col();
        today.setBackground(U.vgrad(T.alpha(T.ACC, 0.16f), T.alpha(T.ACC, 0.06f), 20));
        today.setPadding(U.dp(16), U.dp(14), U.dp(14), U.dp(14));
        LinearLayout.LayoutParams tlp = U.matchH();
        tlp.topMargin = U.dp(12);
        col.addView(today, tlp);

        LinearLayout trow = U.row();
        LinearLayout tcol = U.col();
        todayTxt = U.tv("今天还没动", 13.5f, T.TX, true);
        todaySub = U.tv("跑步满 15 秒会自动打卡，每次 +4%，每天一次", 9.5f, T.TX2, false);
        todaySub.setPadding(0, U.dp(4), 0, 0);
        tcol.addView(todayTxt);
        tcol.addView(todaySub);
        trow.addView(tcol, U.lpw(1f));

        TextView ck = U.tv("打卡", 11.5f, 0xFFFFFFFF, true);
        ck.setGravity(Gravity.CENTER);
        ck.setBackground(U.accBtn(T.ACC, 18));
        U.glow(ck, 6);
        ck.setPadding(U.dp(14), U.dp(8), U.dp(14), U.dp(8));
        ck.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (Store.doneToday() && Store.todayCount() > 0) {
                    /* 每天只自动记一次；手动可以继续补，但提示一下 */
                    int add = Store.manualCheckin(Store.AUTO_STEP);
                    a.toast(add > 0 ? ("已补记 +" + add + "%") : "这朵已经开满了");
                } else {
                    int add = Store.manualCheckin(Store.AUTO_STEP);
                    a.toast(add > 0 ? ("今日打卡 +" + add + "%") : "这朵已经开满了");
                }
                refreshData();
            }
        });
        trow.addView(ck);
        today.addView(trow);

        /* 四格统计 */
        LinearLayout grid = U.row();
        LinearLayout.LayoutParams glp = U.matchH();
        glp.topMargin = U.dp(12);
        col.addView(grid, glp);
        String[][] stats = {
                {"0", "连续", "天"}, {"0", "今日", "分钟"},
                {"0", "收集", "/3 朵"}, {"0", "绽放", "%"},
        };
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout cell = U.col();
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(U.dp(6), U.dp(14), U.dp(6), U.dp(14));
            cell.setBackground(U.glass(18));
            U.shadow(cell, 5, 0x246A548C);
            TextView v = U.num(stats[i][0], 22, T.LUO, true);
            v.setGravity(Gravity.CENTER);
            TextView l = U.tv(stats[i][1], 9.5f, T.TX3, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, U.dp(3), 0, 0);
            TextView u = U.tv(stats[i][2], 8.5f, T.TX3, false);
            u.setPadding(U.dp(2), 0, 0, U.dp(3));
            LinearLayout vr = U.row();
            vr.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            vr.addView(v);
            vr.addView(u);
            cell.addView(vr);
            cell.addView(l);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 3 ? U.dp(8) : 0;
            grid.addView(cell, lp);
            statVals[i] = v;
        }

        /* 本周 */
        LinearLayout weekCard = card();
        LinearLayout wtop = U.row();
        wtop.addView(U.tv("本周运动", 12, T.TX, true));
        wtop.addView(new View(a), U.spring());
        weekSum = U.tv("0 天", 10.5f, T.ACC_INK, true);
        wtop.addView(weekSum);
        weekCard.addView(wtop);

        LinearLayout wrow = U.row();
        wrow.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams wrp = U.matchH();
        wrp.topMargin = U.dp(10);
        weekCard.addView(wrow, wrp);
        String[] wd = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < 7; i++) {
            LinearLayout cell = U.col();
            cell.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            View bar = new View(a);
            bar.setBackground(U.shape(T.alpha(0xFF584C7C, 0.09f), 99));
            cell.addView(bar, U.lp(U.dp(8), U.dp(6)));
            TextView l = U.tv(wd[i], 9.5f, T.TX3, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, U.dp(6), 0, 0);
            cell.addView(l);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(46), 1f);
            lp.rightMargin = i < 6 ? U.dp(4) : 0;
            wrow.addView(cell, lp);
            weekDots[i] = bar;
            weekLbl[i] = l;
        }
    }

    private LinearLayout card() {
        LinearLayout c = U.col();
        c.setPadding(U.dp(16), U.dp(14), U.dp(16), U.dp(15));
        c.setBackground(U.glass(22));
        U.shadow(c, 8, 0x2E6A548C);
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(12);
        ((ViewGroup) getChildAt(0)).addView(c, lp);
        return c;
    }

    private String nick0() {
        String n = Store.nick == null || Store.nick.length() == 0 ? "跑" : Store.nick;
        return n.substring(0, 1);
    }

    private void paintPills() {
        for (int i = 0; i < pillRow.getChildCount(); i++) {
            TextView p = (TextView) pillRow.getChildAt(i);
            boolean on = i == T.season;
            p.setTextColor(on ? T.ACC_INK : T.TX2);
            p.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            p.setBackground(U.shape(on ? T.alpha(T.ACC, 0.18f) : T.alpha(0xFF584C7C, 0.05f), 12));
        }
    }

    /** 跑法卡三态：选中底色 + 说明文案 + 自定义才露步频滑杆（网页版 runModeHint 同款） */
    private void paintModes() {
        String[] keys = {"follow", "guide", "custom"};
        for (int i = 0; i < 3; i++) {
            boolean on = keys[i].equals(Store.runMode);
            LinearLayout mb = modeBtns[i];
            mb.setBackground(U.shape(on ? T.alpha(T.ACC, 0.12f) : 0x00000000, 14));
            ((TextView) mb.getChildAt(0)).setTextColor(on ? T.ACC_INK : T.TX);
            ((TextView) mb.getChildAt(1)).setTextColor(on ? T.ACC_INK : T.TX3);
        }
        modeHint.setText("guide".equals(Store.runMode)
                ? "天依按四阶段带速：热身 → 燃脂 → 冲刺 → 放松"
                : "follow".equals(Store.runMode)
                        ? "跟着你的心率走，强度高天依就慢下来"
                        : "全程固定在你设的步频，不分阶段");
        bpmArea.setVisibility("custom".equals(Store.runMode) ? View.VISIBLE : View.GONE);
        bpmVal.setText(String.valueOf(Store.bpm));
        /*
         * 用户可能在跑步页用 ± 按钮或那边的滑杆改过步频（SportView.setBaseBpm 写的就是 Store.bpm），
         * 回到首页时这里只刷新了文字、没同步滑杆自身的 val —— 会出现「数字 220、把手还停在 160」。
         * setVal() 只改值与重绘，不回调 cb，不会反向写 Store。
         */
        if (bpmSlider != null) bpmSlider.setVal(Store.bpm);
    }

    /* ---------------- 数据 ---------------- */

    @Override public void onShown() {
        refreshData();
        if (greet != null && !T.FLOWER_KEY[T.season].equals("") ) {
            /* 季节色可能已被别处改过 */
            if (flower != null) flower.refreshTheme();
        }
    }

    void refreshData() {
        if (greet == null) return;
        if (flower != null) flower.setQuality(Store.quality);
        paintModes();

        greet.setText(greeting() + "，" + Store.nick);
        greetSub.setText("洛天依陪跑 · " + seasonEn(T.season) + " 2026");
        streakNum.setText(String.valueOf(Store.streak()));

        int pct = Store.curPct();
        pctTxt.setText(pct + "%");
        int mi = Store.monthIdx();
        monthTxt.setText("第 " + (mi + 1) + " 月 · " + bloomWord(pct));
        flowerName.setText(T.FLOWER_TITLE[T.season]);
        flowerSub.setText(T.FLOWER_SUB[T.season]);

        if (Store.doneToday()) {
            todayTxt.setText("今天已完成 · 花开了一点");
            todaySub.setText("今天已记 " + Store.todayCount() + " 次 · 本月绽放 " + pct + "%");
        } else {
            todayTxt.setText("今天还没动");
            todaySub.setText("跑步满 15 秒会自动打卡，每次 +4%，每天一次");
        }

        statVals[0].setText(String.valueOf(Store.streak()));
        statVals[1].setText(String.valueOf(Store.todayMin));
        int got = 0;
        for (int i = 0; i < 3; i++) if (Store.monthPct(T.season, i) >= 100) got++;
        statVals[2].setText(String.valueOf(got));
        statVals[3].setText(String.valueOf(Store.seasonPct(T.season)));

        boolean[] w = Store.week();
        int sum = 0;
        int pos = Store.weekPos();
        for (int i = 0; i < 7; i++) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) weekDots[i].getLayoutParams();
            if (w[i]) {
                sum++;
                lp.height = U.dp(26 + (i % 3) * 4);
                weekDots[i].setBackground(U.shape(T.ACC, 99));
                weekLbl[i].setTextColor(T.ACC_INK);
                weekLbl[i].setTypeface(U.TF800);
            } else if (i == pos) {
                lp.height = U.dp(18);
                weekDots[i].setBackground(U.shape(T.alpha(T.ACC, 0.30f), 99));
                weekLbl[i].setTextColor(T.ACC_INK);
                weekLbl[i].setTypeface(U.TF700);
            } else {
                lp.height = U.dp(9);
                weekDots[i].setBackground(U.shape(T.alpha(0xFF584C7C, 0.13f), 99));
                weekLbl[i].setTextColor(T.TX3);
                weekLbl[i].setTypeface(Typeface.DEFAULT);
            }
            weekDots[i].setLayoutParams(lp);
        }
        weekSum.setText(sum + " 天");

        /* 花按本月绽放度定格 */
        if (flower != null) flower.setProgress(pct);
        if (flower != null) flower.refreshTheme();
    }

    /** 今天那格加一圈主色描边，提示「就是今天」 */
    private void GradientDrawableRing(View v) {
        android.graphics.drawable.GradientDrawable g = U.shape(0x00FFFFFF, 99);
        g.setStroke(U.dp(1.6f), T.alpha(T.ACC, 0.65f));
        v.setBackground(g);
    }

    private String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 5) return "夜深了";
        if (h < 11) return "早上好";
        if (h < 14) return "中午好";
        if (h < 18) return "下午好";
        if (h < 23) return "晚上好";
        return "夜深了";
    }

    private String seasonEn(int s) {
        return new String[]{"SPRING", "SUMMER", "AUTUMN", "WINTER"}[s];
    }

    private String bloomWord(int pct) {
        if (pct <= 0) return "还没开";
        if (pct < 30) return "含苞";
        if (pct < 70) return "绽放中";
        if (pct < 100) return "将满";
        return "开满了";
    }

    void release() {
        if (flower != null) flower.release();
    }

    /**
     * 切页离开时把花房帧缓存缩到 1 帧。
     * 首页 View 会一直留在 MainActivity.pages[0] 里（不销毁），不缩就是和赏花页双份 32MB。
     */
    void trim() {
        if (flower != null) flower.trimMemory();
    }

    /** 设置页切了画面效果档位 */
    void applyQuality() {
        if (flower != null) flower.setQuality(Store.quality);
    }
}
