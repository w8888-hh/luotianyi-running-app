package com.cory.ltyrun.nativeapp;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;

/** 花历：一整年 12 个月，按季分组，每行一条绽放进度。点某月跳到对应季节。 */
public class AtlasView extends FrameLayout {

    private final MainActivity a;

    public AtlasView(MainActivity act) {
        super(act);
        this.a = act;

        setBackgroundColor(0xB3241F35);
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.closeOverlay(); }
        });

        LinearLayout panel = U.col();
        /* 实底玻璃：半透明时底下的花名、开始按钮会透上来，整块糊成一片 */
        panel.setBackground(U.glass(0xFBFFFFFF, 26));
        U.shadow(panel, 20, 0x44724872);
        panel.setPadding(0, U.dp(12), 0, U.dp(10));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        plp.leftMargin = U.dp(14);
        plp.rightMargin = U.dp(14);
        plp.topMargin = U.dp(40);
        plp.bottomMargin = U.dp(26);
        addView(panel, plp);
        panel.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { }
        });

        LinearLayout head = U.row();
        head.setPadding(U.dp(18), 0, U.dp(12), U.dp(8));
        head.addView(U.tv("花历图鉴", 18, T.TX, true), U.lpw(1f));
        TextView x = U.tv("×", 20, T.TX3, false);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.closeOverlay(); }
        });
        head.addView(x, U.lp(U.dp(32), U.dp(32)));
        panel.addView(head);

        ScrollView sv = new ScrollView(a);
        LinearLayout col = U.col();
        col.setPadding(U.dp(14), 0, U.dp(14), U.dp(16));
        sv.addView(col);
        panel.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        int nowMonth = Calendar.getInstance().get(Calendar.MONTH) + 1;

        for (int s = 0; s < 4; s++) {
            LinearLayout sHead = U.row();
            sHead.setPadding(U.dp(4), U.dp(14), U.dp(4), U.dp(8));
            View dot = new View(a);
            dot.setBackground(U.shape(T.SEASON[s][0], 99));
            sHead.addView(dot, U.lp(U.dp(8), U.dp(8)));
            TextView st = U.tv(T.FLOWER_SEASON[s], 12, T.TX, true);
            st.setPadding(U.dp(8), 0, 0, 0);
            sHead.addView(st, U.lpw(1f));
            int tot = (Store.monthPct(s, 0) + Store.monthPct(s, 1) + Store.monthPct(s, 2)) / 3;
            sHead.addView(U.num(tot + "%", 11, T.SEASON[s][2], true));
            col.addView(sHead);

            for (int m = 0; m < 3; m++) {
                final int season = s;
                final int mi = m;
                int month = T.FLOWER_MONTHS[s][m];
                int pct = Store.monthPct(s, m);
                boolean cur = month == nowMonth && s == T.season;

                LinearLayout row = U.row();
                row.setPadding(U.dp(12), U.dp(10), U.dp(12), U.dp(10));
                row.setBackground(U.shape(cur ? T.alpha(T.SEASON[s][0], 0.12f)
                        : T.alpha(0xFF584C7C, 0.04f), 14));
                LinearLayout.LayoutParams rlp = U.matchH();
                rlp.bottomMargin = U.dp(6);
                col.addView(row, rlp);

                TextView num = U.num(String.valueOf(month), 15, cur ? T.SEASON[s][2] : T.TX2, true);
                num.setWidth(U.dp(26));
                row.addView(num);
                TextView nm = U.tv("月", 9.5f, T.TX3, false);
                nm.setWidth(U.dp(18));
                row.addView(nm);

                /* 细进度条 */
                FrameLayout bar = new FrameLayout(a);
                bar.setBackground(U.shape(T.alpha(0xFF584C7C, 0.09f), 99));
                View f = new View(a);
                f.setBackground(U.shape(T.SEASON[s][0], 99));
                FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(0, U.dp(6));
                bar.addView(f, flp);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, U.dp(6), 1f);
                blp.leftMargin = U.dp(6);
                blp.rightMargin = U.dp(10);
                row.addView(bar, blp);
                int w = Math.max(0, Math.min(100, pct));
                f.getLayoutParams().width = 0;   /* 用权重比重算更稳，见下 */
                bar.post(new BarSetter(bar, f, w));

                row.addView(U.num(pct + "%", 10.5f, cur ? T.SEASON[s][2] : T.TX3, true));

                row.setOnClickListener(new OnClickListener() {
                    @Override public void onClick(View v) {
                        a.setSeason(season);
                        a.closeOverlay();
                        a.toast(T.FLOWER_NAME[season] + " · 第 " + (mi + 1) + " 月");
                    }
                });
            }
        }

        TextView foot = U.tv("每季 3 朵 · 每月开满 100% 收一朵", 9.5f, T.TX3, false);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, U.dp(10), 0, 0);
        col.addView(foot);
    }

    /** 等布局完成再按宽度百分比设进度 */
    private static class BarSetter implements Runnable {
        private final View bar, fill;
        private final int pct;

        BarSetter(View bar, View fill, int pct) {
            this.bar = bar;
            this.fill = fill;
            this.pct = pct;
        }

        @Override public void run() {
            int w = bar.getWidth();
            if (w <= 0) return;
            int fw = (int) (w * pct / 100f);
            if (fw < U.dp(3) && pct > 0) fw = U.dp(3);
            fill.getLayoutParams().width = fw;
            fill.requestLayout();
        }
    }
}
