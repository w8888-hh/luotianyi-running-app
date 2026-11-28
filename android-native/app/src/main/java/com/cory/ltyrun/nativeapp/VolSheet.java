package com.cory.ltyrun.nativeapp;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 音量面板：音乐 / 语音 / 节拍 三条独立音量，跑步时不用退出就能调。 */
public class VolSheet extends FrameLayout {

    public VolSheet(final MainActivity a, final Player p, final Metronome m) {
        super(a);
        setBackgroundColor(0xB3241F35);
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.closeOverlay(); }
        });

        LinearLayout panel = U.col();
        panel.setBackground(U.glass(0xFBFFFFFF, 26));
        U.shadow(panel, 20, 0x44724872);
        panel.setPadding(U.dp(18), U.dp(10), U.dp(18), U.dp(16));
        panel.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { }
        });
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        plp.leftMargin = U.dp(10);
        plp.rightMargin = U.dp(10);
        plp.bottomMargin = U.dp(10);
        addView(panel, plp);

        View grip = new View(a);
        grip.setBackground(U.shape(T.alpha(0xFF584C7C, 0.18f), 99));
        LinearLayout.LayoutParams glp = U.lp(U.dp(38), U.dp(4));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = U.dp(12);
        panel.addView(grip, glp);

        LinearLayout head = U.row();
        head.addView(U.tv("音量", 17, T.TX, true), U.lpw(1f));
        TextView x = U.tv("×", 20, T.TX3, false);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.closeOverlay(); }
        });
        head.addView(x, U.lp(U.dp(32), U.dp(32)));
        panel.addView(head);

        addRow(panel, "音乐", (int) (Voice.musicVol * 100), new U.Slider.OnChange() {
            @Override public void onChange(int v, boolean fromUser) {
                Voice.musicVol = v / 100f;
                p.setVolume(Voice.musicVol);
            }
        });
        addRow(panel, "语音", (int) (Voice.voiceVol * 100), new U.Slider.OnChange() {
            @Override public void onChange(int v, boolean fromUser) {
                Voice.voiceVol = v / 100f;
            }
        });
        addRow(panel, "节拍", (int) (Voice.metroVol * 100), new U.Slider.OnChange() {
            @Override public void onChange(int v, boolean fromUser) {
                Voice.metroVol = v / 100f;
                m.setGain(Voice.metroVol);
            }
        });

        panel.setTranslationY(U.dp(40));
        panel.setAlpha(0f);
        panel.animate().translationY(0).alpha(1f).setDuration(220).start();
    }

    private void addRow(LinearLayout parent, String name, int value, final U.Slider.OnChange cb) {
        LinearLayout row = U.row();
        LinearLayout.LayoutParams rlp = U.matchH();
        rlp.topMargin = U.dp(6);
        parent.addView(row, rlp);

        TextView n = U.tv(name, 11.5f, T.TX2, true);
        n.setWidth(U.dp(34));
        row.addView(n);
        final TextView v = U.num(String.valueOf(value), 11.5f, T.ACC_INK, true);
        v.setGravity(Gravity.CENTER);
        U.Slider s = new U.Slider(getContext());
        s.setAccent(T.ACC);
        s.set(0, 100, 1, value);
        s.cb = new U.Slider.OnChange() {
            @Override public void onChange(int val, boolean fromUser) {
                v.setText(String.valueOf(val));
                cb.onChange(val, fromUser);
            }
        };
        row.addView(s, U.lpw(1f));
        row.addView(v, U.lp(U.dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
