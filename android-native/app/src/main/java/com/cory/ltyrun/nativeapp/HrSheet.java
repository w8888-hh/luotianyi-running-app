package com.cory.ltyrun.nativeapp;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 心率面板：实时值 + 曲线 + 手动记录 + 蓝牙连接。 */
public class HrSheet extends FrameLayout implements Hr.Listener {

    private final MainActivity a;
    private final Player p;
    private TextView bigVal, statusTxt, connBtnTxt, guide;
    private Chart chart;
    private TextView chartHint;
    private LinearLayout histRow;
    private int beats;

    public HrSheet(MainActivity act, Player player) {
        super(act);
        this.a = act;
        this.p = player;

        setBackgroundColor(0xB3241F35);
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });

        final LinearLayout panel = U.col();
        /* 实底：半透明时运动页的 00:00 / 开始按钮会透上来 */
        panel.setBackground(U.glass(0xFBFFFFFF, 28));
        U.shadow(panel, 22, 0x44724872);
        panel.setPadding(U.dp(18), U.dp(10), U.dp(18), U.dp(16));
        panel.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { /* 吃掉点击 */ }
        });
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        plp.leftMargin = U.dp(10);
        plp.rightMargin = U.dp(10);
        plp.bottomMargin = U.dp(10);
        addView(panel, plp);

        /* 把手 */
        View grip = new View(a);
        grip.setBackground(U.shape(T.alpha(0xFF584C7C, 0.18f), 99));
        LinearLayout.LayoutParams glp = U.lp(U.dp(38), U.dp(4));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = U.dp(12);
        panel.addView(grip, glp);

        LinearLayout head = U.row();
        head.addView(U.tv("心率", 17, T.TX, true), U.lpw(1f));
        TextView x = U.tv("×", 20, T.TX3, false);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        head.addView(x, U.lp(U.dp(32), U.dp(32)));
        panel.addView(head);

        LinearLayout statRow = U.row();
        statRow.setPadding(0, U.dp(6), 0, U.dp(2));
        bigVal = U.num("--", 42, T.DANGER, true);
        statRow.addView(bigVal);
        TextView unit = U.tv(" BPM", 12, T.TX3, true);
        unit.setPadding(U.dp(2), U.dp(12), 0, 0);
        statRow.addView(unit);
        statRow.addView(new View(a), U.spring());
        statusTxt = U.tv("未连接", 10, T.TX3, false);
        statRow.addView(statusTxt);
        panel.addView(statRow);

        /* 按钮行 */
        LinearLayout btns = U.row();
        TextView conn = U.tv("连接心率带", 11, 0xFFFFFFFF, true);
        conn.setGravity(Gravity.CENTER);
        conn.setBackground(U.shape(T.DANGER, 16));
        conn.setPadding(U.dp(14), U.dp(9), U.dp(14), U.dp(9));
        connBtnTxt = conn;
        conn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (Hr.connected()) {
                    Hr.disconnect();
                    connBtnTxt.setText("连接心率带");
                } else {
                    /* Android 12+ 蓝牙权限是运行时的：缺就当场请求，授权后自动接着连 */
                    a.ensureBlePerms(new Runnable() {
                        @Override public void run() { Hr.connect(); }
                    });
                }
            }
        });
        btns.addView(conn);

        final EditText et = new EditText(a);
        et.setHint("手动填");
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        et.setTextColor(T.TX);
        et.setHintTextColor(T.TX3);
        et.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 14));
        et.setPadding(U.dp(12), U.dp(6), U.dp(12), U.dp(6));
        et.setSingleLine(true);
        LinearLayout.LayoutParams etp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etp.leftMargin = U.dp(8);
        btns.addView(et, etp);

        TextView add = U.tv("记录", 11, T.ACC_INK, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(U.shape(T.alpha(T.ACC, 0.15f), 14));
        add.setPadding(U.dp(13), U.dp(9), U.dp(13), U.dp(9));
        add.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    int v2 = Integer.parseInt(et.getText().toString().trim());
                    Hr.add(v2);
                    et.setText("");
                } catch (Exception e) {
                    a.toast("填个数字，30–230");
                }
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = U.dp(8);
        btns.addView(add, alp);
        panel.addView(btns);

        /* 连接引导：不写清楚，打开面板只会看到一个红按钮，不知道要先开手表广播 */
        guide = U.tv("① 手表/手环里打开「心率广播」\n② 手机蓝牙保持开启\n③ 点上面的按钮，10 秒内自动连信号最强的那个", 9.5f, T.TX3, false);
        guide.setPadding(0, U.dp(9), 0, U.dp(2));
        guide.setLineSpacing(U.dp(4), 1f);
        panel.addView(guide);

        /* 曲线 */
        FrameLayout chartBox = new FrameLayout(a);
        chart = new Chart(a);
        chart.setColor(T.DANGER);
        chartBox.addView(chart, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        chartHint = U.tv("接上心率带，或手动记一条，曲线就出来了", 9.5f, T.TX3, false);
        chartHint.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams chintlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chintlp.gravity = Gravity.CENTER;
        chartBox.addView(chartHint, chintlp);
        LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(110));
        chp.topMargin = U.dp(10);
        panel.addView(chartBox, chp);

        /* 历史 */
        ScrollView hs = new ScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        histRow = U.row();
        hs.addView(histRow);
        LinearLayout.LayoutParams hsp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(38));
        hsp.topMargin = U.dp(6);
        panel.addView(hs, hsp);

        LinearLayout foot = U.row();
        foot.setPadding(0, U.dp(8), 0, 0);
        TextView clr = U.tv("清空记录", 10.5f, T.TX3, false);
        clr.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                Hr.clearHistory();
                paint();
            }
        });
        foot.addView(clr, U.lpw(1f));
        foot.addView(U.tv("标准心率服务 0x180D", 9, T.TX3, false));
        panel.addView(foot);

        panel.setTranslationY(U.dp(40));
        panel.setAlpha(0f);
        panel.animate().translationY(0).alpha(1f).setDuration(240).start();

        Hr.init(a);
        Hr.setListener(this);
        paint();
    }

    private void close() {
        Hr.setListener(null);
        animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
            @Override public void run() { a.closeOverlay(); }
        }).start();
    }

    /**
     * 覆盖层被摘掉时（点 ×、返回键、点遮罩三条路最后都走 overlay.removeAllViews()）会走到这里。
     *
     * 原来只有 close() 那条路会 Hr.setListener(null)：用返回键关面板时 cb 还指着这个已经脱离
     * View 树的面板，之后每来一次心率回调都会在一个没人看得到的 View 上重建 24 个 chip、
     * 重画曲线 —— 白烧 CPU，还把 HrSheet 和整个 Activity 钉在内存里；
     * 同时那轮还在跑的扫描/重连也会在后台一直跑到超时。
     */
    @Override protected void onDetachedFromWindow() {
        Hr.detach();
        super.onDetachedFromWindow();
    }

    private void paint() {
        int last = Hr.last();
        bigVal.setText(last > 0 ? String.valueOf(last) : "--");
        boolean conn = Hr.connected();
        if (conn) statusTxt.setText("实时 · 已连接");
        /* 已连上就把「怎么连」收起来，按钮跟着变成断开 —— 否则重开面板还是一片引导，像没连上 */
        if (guide != null) guide.setVisibility(conn ? View.GONE : View.VISIBLE);
        connBtnTxt.setText(conn ? "断开" : "连接心率带");

        List<Float> d = new ArrayList<>();
        List<Integer> h = Hr.history();
        int from = Math.max(0, h.size() - 60);
        for (int i = from; i < h.size(); i++) d.add((float) h.get(i));
        chart.setData(d);
        if (chartHint != null) chartHint.setVisibility(d.isEmpty() ? View.VISIBLE : View.GONE);

        histRow.removeAllViews();
        for (int i = Math.max(0, h.size() - 24); i < h.size(); i++) {
            TextView chip = U.tv(String.valueOf(h.get(i)), 10, T.DANGER, true);
            chip.setBackground(U.shape(T.alpha(T.DANGER, 0.10f), 9));
            chip.setPadding(U.dp(8), U.dp(4), U.dp(8), U.dp(4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = U.dp(5);
            histRow.addView(chip, lp);
        }
    }

    @Override public void onHr(int bpm) { paint(); }

    @Override public void onStatus(String text, boolean connected) {
        statusTxt.setText(text);
        if (connected) {
            connBtnTxt.setText("断开");
            if (guide != null) guide.setVisibility(View.GONE);
        } else if (text.contains("搜索") || text.contains("发现")) {
            connBtnTxt.setText("搜索中…");
        } else if (text.startsWith("连接 ")) {
            connBtnTxt.setText("连接中…");
        } else {
            connBtnTxt.setText("连接心率带");
            if (guide != null) guide.setVisibility(View.VISIBLE);
        }
    }
}
