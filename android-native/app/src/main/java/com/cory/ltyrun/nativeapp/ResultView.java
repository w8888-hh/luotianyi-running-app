package com.cory.ltyrun.nativeapp;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 结果页：这次跑了多少 → 心率 / 配速曲线 → 放了哪些歌 → 保存歌单。
 *
 * 曲线只在有数据时出现，没数据就给一句「这次没接心率」，不画空图糊弄。
 */
public class ResultView extends FrameLayout {

    /** 跑完分享的句子：洛天依歌词 + 出处 */
    static final String[] LYR = {
            "用最大化的音量，唱出我的心跳。\n——《66CCFF》",
            "要让这次元，染上我的颜色。\n——《66CCFF》",
            "在最大化的窗口，跳最爱的动作。\n——《66CCFF》",
            "七十二般胆魄，这次我决意不闪躲。\n——《九九八十一》",
            "一肩担路坎坷，我不说。\n——《九九八十一》",
            "纵使有千万种寂寞和孤单相伴。\n——《权御天下》",
            "光阴逝千载过，功成者都付笑谈间。\n——《权御天下》",
            "只消暮雨点滴，便足以粉饰这是非。\n——《霜雪千年》",
    };

    private final MainActivity a;
    private final SportView.Session s;
    private TextView lyric;
    private final Random rnd = new Random();

    public ResultView(MainActivity act, SportView.Session sess, int addPct,
                      final Runnable onDone, final Runnable onAgain) {
        super(act);
        this.a = act;
        this.s = sess;

        setBackgroundColor(0xB3241F35);

        LinearLayout panel = U.col();
        /* 结果页是模态层：底色必须实，否则后面的计时数字会透上来 */
        panel.setBackground(U.glass(0xFBFFFFFF, 28));
        U.shadow(panel, 24, 0x66724872);
        panel.setPadding(0, U.dp(12), 0, 0);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        plp.leftMargin = U.dp(12);
        plp.rightMargin = U.dp(12);
        plp.topMargin = U.dp(34);
        plp.bottomMargin = U.dp(24);
        addView(panel, plp);
        panel.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { }
        });

        LinearLayout head = U.row();
        head.setPadding(U.dp(18), 0, U.dp(12), U.dp(4));
        LinearLayout ht = U.col();
        ht.addView(U.tv("本次结果", 18, T.TX, true));
        ht.addView(U.tv("跑完自动打卡 · 花开了一点", 9.5f, T.TX3, false));
        head.addView(ht, U.lpw(1f));
        TextView x = U.tv("×", 20, T.TX3, false);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { onDone.run(); }
        });
        head.addView(x, U.lp(U.dp(32), U.dp(32)));
        panel.addView(head);

        ScrollView sv = new ScrollView(a);
        sv.setClipToPadding(false);
        LinearLayout col = U.col();
        col.setPadding(U.dp(16), U.dp(8), U.dp(16), U.dp(8));
        sv.addView(col);
        panel.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        /* 歌词卡 */
        LinearLayout lc = U.col();
        lc.setBackground(U.vgrad(T.alpha(T.ACC, 0.14f), T.alpha(T.ACC, 0.04f), 20));
        lc.setPadding(U.dp(16), U.dp(14), U.dp(16), U.dp(14));
        LinearLayout lcTop = U.row();
        lcTop.addView(U.tv("这次想说的话", 9.5f, T.ACC_INK, true), U.lpw(1f));
        TextView nx = U.tv("换一句", 9.5f, T.TX3, false);
        nx.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { nextLyric(); }
        });
        lcTop.addView(nx);
        lc.addView(lcTop);
        lyric = U.tv("", 14, T.TX, false);
        lyric.setPadding(0, U.dp(10), 0, U.dp(2));
        lyric.setLineSpacing(U.dp(6), 1f);
        lc.addView(lyric);
        col.addView(lc);
        nextLyric();

        /* 时长 */
        LinearLayout durRow = U.row();
        durRow.setPadding(U.dp(4), U.dp(16), U.dp(4), U.dp(10));
        durRow.addView(U.num(fmt(s.seconds), 40, T.TX, true));
        LinearLayout dt = U.col();
        dt.setPadding(U.dp(12), U.dp(6), 0, 0);
        dt.addView(U.tv("本次时长", 9.5f, T.TX3, false));
        dt.addView(U.tv(s.date, 10, T.TX2, false));
        durRow.addView(dt, U.lpw(1f));
        if (addPct > 0) {
            TextView badge = U.pill("+" + addPct + "%", 11, 0xFFFFFFFF, T.ACC);
            durRow.addView(badge);
        }
        col.addView(durRow);

        /* 四格 */
        LinearLayout grid = U.row();
        String[][] items = {
                {String.format("%.2f", s.distKm), "距离", "km"},
                {s.avgHr > 0 ? String.valueOf(s.avgHr) : "--", "平均心率", "bpm"},
                {String.valueOf(s.steps), "步数", "步"},
                {String.valueOf(s.pctAfter), "本月绽放", "%"},
        };
        for (int i = 0; i < 4; i++) {
            LinearLayout cell = U.col();
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(U.dp(4), U.dp(12), U.dp(4), U.dp(12));
            cell.setBackground(U.glass(18));
            U.shadow(cell, 4, 0x246A548C);
            TextView v = U.num(items[i][0], 17, T.LUO, true);
            v.setGravity(Gravity.CENTER);
            TextView l = U.tv(items[i][1], 8.5f, T.TX3, false);
            l.setGravity(Gravity.CENTER);
            l.setPadding(0, U.dp(3), 0, 0);
            TextView u = U.tv(items[i][2], 8, T.TX3, false);
            u.setGravity(Gravity.CENTER);
            cell.addView(v);
            cell.addView(l);
            cell.addView(u);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 3 ? U.dp(7) : 0;
            grid.addView(cell, lp);
        }
        LinearLayout.LayoutParams glp = U.matchH();
        glp.topMargin = U.dp(4);
        col.addView(grid, glp);

        /* 心率曲线 */
        col.addView(chartCard("心率曲线", s.hrSeries, T.DANGER, false,
                s.avgHr > 0 ? ("平均 " + s.avgHr + " · 最高 " + s.maxHr) : "这次没有心率数据",
                "接上手环或手动记录后会有曲线"));
        /* 配速曲线 */
        col.addView(chartCard("配速曲线", s.paceSeries, T.ACC, true,
                s.paceSeries.isEmpty() ? "暂无数据" : "越低越快",
                "时长不够 · 跑满 30 秒就出曲线"));

        /* 歌单 */
        LinearLayout songCard = U.col();
        songCard.setPadding(U.dp(16), U.dp(14), U.dp(16), U.dp(14));
        songCard.setBackground(U.glass(20));
        U.shadow(songCard, 6, 0x2E6A548C);
        LinearLayout.LayoutParams sclp = U.matchH();
        sclp.topMargin = U.dp(10);
        col.addView(songCard, sclp);
        LinearLayout sHead = U.row();
        sHead.addView(U.tv("本次播放", 11, T.TX, true), U.lpw(1f));
        sHead.addView(U.tv(s.songs.size() + " 首", 9.5f, T.TX3, false));
        songCard.addView(sHead);
        if (s.songs.isEmpty()) {
            TextView em = U.tv("这次没放歌 · 下次试试跟着节拍跑", 10, T.TX3, false);
            em.setPadding(0, U.dp(8), 0, 0);
            songCard.addView(em);
        } else {
            for (int i = 0; i < Math.min(6, s.songs.size()); i++) {
                TextView t = U.tv("· " + s.songs.get(i), 10.5f, T.TX2, false);
                t.setPadding(0, U.dp(5), 0, 0);
                t.setSingleLine(true);
                songCard.addView(t);
            }
            TextView save = U.tv("保存为歌单", 10.5f, T.ACC_INK, true);
            save.setGravity(Gravity.CENTER);
            save.setBackground(U.shape(T.alpha(T.ACC, 0.13f), 14));
            save.setPadding(U.dp(12), U.dp(7), U.dp(12), U.dp(7));
            LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            svlp.topMargin = U.dp(10);
            save.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Store.addPlaylist("跑歌单 " + s.date, s.songs);
                    a.toast("已存到「音乐 · 歌单」");
                }
            });
            songCard.addView(save, svlp);
        }

        /* 底部按钮 */
        LinearLayout bottom = U.row();
        bottom.setPadding(U.dp(16), U.dp(10), U.dp(16), U.dp(14));
        TextView again = U.tv("再跑一次", 12.5f, T.ACC_INK, true);
        again.setGravity(Gravity.CENTER);
        again.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 24));
        again.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { onAgain.run(); }
        });
        TextView done = U.tv("完成", 13.5f, 0xFFFFFFFF, true);
        done.setGravity(Gravity.CENTER);
        done.setBackground(U.accBtn(T.ACC, 24));
        U.glow(done, 8);
        done.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { onDone.run(); }
        });
        bottom.addView(again, new LinearLayout.LayoutParams(0, U.dp(48), 1f));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, U.dp(48), 1.4f);
        dlp.leftMargin = U.dp(9);
        bottom.addView(done, dlp);
        panel.addView(bottom);

        panel.setTranslationY(U.dp(50));
        panel.setAlpha(0f);
        panel.animate().translationY(0).alpha(1f).setDuration(260).start();
    }

    private View chartCard(String title, List<Float> data, int color, boolean invert,
                           String meta, String empty) {
        LinearLayout card = U.col();
        card.setPadding(U.dp(16), U.dp(14), U.dp(16), U.dp(14));
        card.setBackground(U.glass(20));
        U.shadow(card, 6, 0x2E6A548C);
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(10);
        card.setLayoutParams(lp);

        LinearLayout h = U.row();
        h.addView(U.tv(title, 11, T.TX, true), U.lpw(1f));
        h.addView(U.tv(meta, 9, T.TX3, false));
        card.addView(h);

        if (data.size() >= 2) {
            Chart c = new Chart(a);
            c.setColor(color);
            c.setInvert(invert);
            c.setData(data);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, U.dp(104));
            cp.topMargin = U.dp(8);
            card.addView(c, cp);
        } else {
            TextView e = U.tv(empty, 9.5f, T.TX3, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, U.dp(20), 0, U.dp(20));
            card.addView(e);
        }
        return card;
    }

    private void nextLyric() {
        lyric.setText(LYR[rnd.nextInt(LYR.length)]);
    }

    private String fmt(int sec) {
        int h = sec / 3600, m = (sec % 3600) / 60, x = sec % 60;
        if (h > 0) return h + ":" + p2(m) + ":" + p2(x);
        return p2(m) + ":" + p2(x);
    }

    private String p2(int n) { return n < 10 ? "0" + n : "" + n; }
}
