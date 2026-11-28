package com.cory.ltyrun.nativeapp;

import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 首次启动引导：必须看到并勾选，且只有一次。
 * 设置里可以「重看使用说明」—— 只展示，不改已确认状态。
 */
public class GuideView extends FrameLayout {

    private final MainActivity a;
    private boolean agree;
    private TextView go;
    private U.Toggle check;

    public GuideView(MainActivity act, boolean replay, final Runnable onDone) {
        super(act);
        this.a = act;

        setBackgroundColor(0xB3241F35);
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { }
        });

        LinearLayout panel = U.col();
        /* 弹窗必须是实白：半透明玻璃叠在遮罩上会透出底下的花和文字 */
        panel.setBackground(U.glass(0xFBFFFFFF, 28));
        U.shadow(panel, 24, 0x66724872);
        panel.setPadding(U.dp(20), U.dp(18), U.dp(20), U.dp(16));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        plp.leftMargin = U.dp(18);
        plp.rightMargin = U.dp(18);
        addView(panel, plp);

        LinearLayout head = U.row();
        head.addView(U.tv("开始之前，先看三件事", 19, T.TX, true), U.lpw(1f));
        TextView step = U.tv(replay ? "重看说明" : "首次使用", 9, T.ACC_INK, true);
        step.setBackground(U.shape(T.alpha(T.ACC, 0.13f), 9));
        step.setPadding(U.dp(8), U.dp(4), U.dp(8), U.dp(4));
        head.addView(step);
        panel.addView(head);

        ScrollView sv = new ScrollView(a);
        LinearLayout list = U.col();
        list.setPadding(0, U.dp(12), 0, U.dp(6));
        sv.addView(list);
        panel.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(280)));

        /* 红色警示块 */
        LinearLayout warn = U.col();
        warn.setBackground(U.shape(T.alpha(T.DANGER, 0.09f), 16));
        warn.setPadding(U.dp(14), U.dp(12), U.dp(14), U.dp(12));
        warn.addView(U.tv("距离与配速目前不准确", 11.5f, T.DANGER, true));
        TextView wt = U.tv("没有接 GPS 时会用步频估算，数字只能当参考，别拿它做训练计划。",
                10, T.TX2, false);
        wt.setPadding(0, U.dp(5), 0, 0);
        wt.setLineSpacing(U.dp(3), 1f);
        warn.addView(wt);
        list.addView(warn, U.matchH());

        item(list, "1", "跟着节拍跑",
                "节拍器会按热身 → 燃脂 → 冲刺 → 放松 四阶段变速。跟不上就调低步频，别硬顶。");
        item(list, "2", "音量留一格",
                "戴耳机时把音量压到能听见环境声，过马路先摘一只。跑步听歌别开最大。");
        item(list, "3", "身体不适马上停",
                "胸闷、头晕、膝盖刺痛 —— 立刻停下来。这是陪跑工具，不是教练，也不替代医嘱。");

        TextView note = U.tv("本作是粉丝同人作品，与官方无关。所有数据只存在你手机上，不上传。",
                9.5f, T.TX3, false);
        note.setPadding(U.dp(2), U.dp(10), 0, 0);
        note.setLineSpacing(U.dp(3), 1f);
        list.addView(note);

        /* 勾选 */
        LinearLayout ckRow = U.row();
        ckRow.setPadding(0, U.dp(6), 0, U.dp(10));
        check = new U.Toggle(a);
        check.setAccent(T.ACC);
        check.set(replay);
        ckRow.addView(check, U.lp(U.dp(46), U.dp(27)));
        TextView ckTxt = U.tv("  我已阅读，理解距离与配速仅供参考", 10, T.TX2, false);
        ckTxt.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { check.toggle(); syncGo(); }
        });
        ckRow.addView(ckTxt, U.lpw(1f));
        panel.addView(ckRow);

        check.cb = new U.Toggle.OnChange() {
            @Override public void onChange(boolean on) { syncGo(); }
        };

        go = U.tv(replay ? "知道了" : "同意并开始使用", 13, 0xFFFFFFFF, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(U.accBtn(T.ACC, 24));
        U.glow(go, 8);
        go.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (!agree) return;
                onDone.run();
            }
        });
        panel.addView(go, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(48)));

        agree = replay;
        syncGo();

        panel.setTranslationY(U.dp(30));
        panel.setAlpha(0f);
        panel.animate().translationY(0).alpha(1f).setDuration(260).start();
    }

    private void syncGo() {
        agree = check.on;
        go.setAlpha(agree ? 1f : 0.45f);
        go.setBackground(agree ? U.accBtn(T.ACC, 24)
                : U.shape(T.alpha(0xFF584C7C, 0.18f), 24));
    }

    private void item(LinearLayout parent, String idx, String title, String body) {
        LinearLayout row = U.row();
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(12);
        parent.addView(row, lp);

        TextView n = U.tv(idx, 10, T.ACC_INK, true);
        n.setGravity(Gravity.CENTER);
        n.setBackground(U.shape(T.alpha(T.ACC, 0.13f), 99));
        row.addView(n, U.lp(U.dp(22), U.dp(22)));

        LinearLayout box = U.col();
        box.setPadding(U.dp(10), 0, 0, 0);
        box.addView(U.tv(title, 12, T.TX, true));
        TextView b = U.tv(body, 10, T.TX2, false);
        b.setPadding(0, U.dp(4), 0, 0);
        b.setLineSpacing(U.dp(3), 1f);
        box.addView(b);
        row.addView(box, U.lpw(1f));
    }
}
