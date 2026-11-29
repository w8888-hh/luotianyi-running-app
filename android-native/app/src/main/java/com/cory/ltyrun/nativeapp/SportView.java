package com.cory.ltyrun.nativeapp;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 运动页：环形计时 + 四阶段带速 + 节拍器 + 语音 + 心率 + 步频调节。
 *
 * 计时用 SystemClock.elapsedRealtime，和渲染帧率彻底解耦 —— 网页版在低端机掉帧时计时会跳，
 * 这里一秒都不差。暂停是真暂停（累加 pausedTotal），不是把界面冻住。
 */
public class SportView extends LinearLayout implements MainActivity.Page, Player.Listener {

    /* 四阶段：占比 % 与相对基准 BPM 的倍率 */
    static final String[] PHASE = {"热身", "燃脂", "冲刺", "放松"};
    static final int[][] PRESET = {{25, 50, 15, 10}, {25, 45, 20, 10}, {20, 40, 30, 10}};
    static final String[] PRESET_NAME = {"轻松", "标准", "进阶"};
    static final float[] MULT = {0.82f, 0.95f, 1.06f, 0.78f};
    static final int TARGET_SEC = 30 * 60;
    /** 跟随跑没有心率时的阶段基频（网页版 guideBpmForPhase） */
    static final int[] FOLLOW_BASE = {150, 160, 170, 180};

    static String modeLabel(String m) {
        return "guide".equals(m) ? "跟天依跑"
                : "follow".equals(m) ? "天依跟你跑" : "自定义";
    }

    static String modeTip(String m) {
        return "guide".equals(m) ? "天依会按热身 → 燃脂 → 冲刺 → 放松 带你跑，节拍跟着阶段变"
                : "follow".equals(m) ? "天依跟着你的心率走：强度高就慢下来，心率平稳就稳住节奏"
                        : "全程固定在你设的步频，不分阶段，跟着拍子落脚就好";
    }

    static class Session {
        int seconds;
        int avgHr, maxHr;
        double distKm;
        int steps;
        int pctBefore, pctAfter;
        String date;
        final List<Float> hrSeries = new ArrayList<>();
        final List<Float> paceSeries = new ArrayList<>();
        final List<String> songs = new ArrayList<>();
    }

    private final MainActivity a;
    private final Player player;
    private final Metronome metro;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private RingView ring;
    private TextView timeTxt, phaseTxt, phaseRemain, allRemain, tipTxt;
    private TextView songName, songSub, playIcon;
    /** 顶栏「模式 chip + 当前歌」那一行的小字。注意：和下方音乐卡的 songSub 是两个不同的控件，
        以前两个共用 songSub 字段，顶栏那个 TextView 一建完就丢了引用，永远停在「未播放音乐」 */
    private TextView songPill;
    private TextView hrVal, hrZone, bpmValTxt;
    private TextView stepVal;
    private TextView startBtn, endBtn;
    private TextView modeChip;
    private U.Slider bpmSlider;
    private LinearLayout phaseBar, phaseLegend;

    private long baseElapsed = 0;    /* 暂停时冻结的累计毫秒 */
    private long segStart = 0;       /* 本段开始时刻 */
    private boolean running = false, paused = false;
    private int phase = -1;
    private int preset = 1;
    private String mode = Store.runMode;   /* guide 跟天依跑 / follow 天依跟你跑 / custom 自定义 */
    private final VoicePlan plan = new VoicePlan();
    private float liveBpm;                 /* 跟随跑的实时步频（每秒向目标靠拢 ≤2.5 拍） */
    private int followTgt = -1;
    private int runToken = 0;              /* 会话号：心率自动暂停/结束的定时器靠它防止误杀 */
    private int lastPhase = -1;
    private int hrSum = 0, hrCnt = 0, hrMax = 0;
    private int lastSample = 0;
    private double geoDist = 0;
    private float geoSpeed = 0;
    private int geoPace = 0;
    private boolean geoReal = false;
    private int beatsAtStart = 0;
    private final List<Float> hrSeries = new ArrayList<>();
    private final List<Float> paceSeries = new ArrayList<>();
    private final List<String> songs = new ArrayList<>();

    public SportView(MainActivity act, Player p, Metronome m) {
        super(act);
        this.a = act;
        this.player = p;
        this.metro = m;
        setOrientation(VERTICAL);
        build();
        player.addListener(this);
    }

    /* ---------------- 结构 ---------------- */

    private void build() {
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout col = U.col();
        col.setPadding(U.dp(16), U.dp(12), U.dp(16), U.dp(10));
        sv.addView(col);
        addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        /* 顶栏 */
        LinearLayout head = U.row();
        TextView back = U.tv("‹", 18, T.TX2, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 14));
        back.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.selectTab(0); }
        });
        head.addView(back, U.lp(U.dp(34), U.dp(34)));
        TextView ttl = U.tv("运动", 19, T.TX, true);
        ttl.setPadding(U.dp(10), 0, 0, 0);
        head.addView(ttl, U.lpw(1f));

        TextView vol = U.tv("♪", 14, T.TX2, true);
        vol.setGravity(Gravity.CENTER);
        vol.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 14));
        vol.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.openOverlay(new VolSheet(a, player, metro)); }
        });
        head.addView(vol, U.lp(U.dp(34), U.dp(34)));
        TextView set = U.tv("⚙", 14, T.TX2, true);
        set.setGravity(Gravity.CENTER);
        set.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 14));
        set.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.selectTab(4); }
        });
        LinearLayout.LayoutParams slp = U.lp(U.dp(34), U.dp(34));
        slp.leftMargin = U.dp(8);
        head.addView(set, slp);
        col.addView(head);

        /* 模式 chip + 当前歌 */
        LinearLayout chipRow = U.row();
        LinearLayout.LayoutParams crp = U.matchH();
        crp.topMargin = U.dp(10);
        col.addView(chipRow, crp);
        modeChip = U.chip(modeLabel(Store.runMode), 9.5f, T.ACC_INK,
                T.alpha(T.ACC, 0.13f), T.alpha(T.ACC, 0.20f));
        chipRow.addView(modeChip);
        songPill = U.tv("♪ 未播放音乐", 9.5f, T.TX2, false);
        songPill.setPadding(U.dp(8), 0, 0, 0);
        songPill.setSingleLine(true);
        U.readable(songPill);
        chipRow.addView(songPill, U.lpw(1f));

        /* 环形计时 */
        LinearLayout ringCard = U.col();
        ringCard.setBackground(U.glass(28));
        U.shadow(ringCard, 16, 0x3D6A548C);
        LinearLayout.LayoutParams rlp = U.matchH();
        rlp.topMargin = U.dp(10);
        col.addView(ringCard, rlp);

        android.widget.FrameLayout ringWrap = new android.widget.FrameLayout(a);
        ringCard.addView(ringWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(250)));

        ring = new RingView(a);
        ring.setId(1);
        ringWrap.addView(ring, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout center = U.col();
        center.setGravity(Gravity.CENTER);
        timeTxt = U.num("00:00", 44, T.TX, true);
        timeTxt.setGravity(Gravity.CENTER);
        phaseTxt = U.tv("还没开始 · 点下面开始运动", 10, T.TX3, false);
        phaseTxt.setGravity(Gravity.CENTER);
        phaseTxt.setPadding(0, U.dp(3), 0, 0);
        center.addView(timeTxt);
        center.addView(phaseTxt);
        android.widget.FrameLayout.LayoutParams clp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER;
        ringWrap.addView(center, clp);

        LinearLayout remain = U.row();
        remain.setPadding(U.dp(18), 0, U.dp(18), U.dp(14));
        phaseRemain = U.tv("本阶段剩 00:00", 9.5f, T.TX3, false);
        allRemain = U.tv("全程剩 30:00", 9.5f, T.TX3, false);
        allRemain.setGravity(Gravity.END);
        remain.addView(phaseRemain, U.lpw(1f));
        remain.addView(allRemain);
        ringCard.addView(remain);

        tipTxt = U.tv(modeTip(Store.runMode),
                9.5f, T.ACC_INK, false);
        tipTxt.setBackground(U.shape(T.alpha(T.ACC, 0.10f), 12));
        tipTxt.setPadding(U.dp(11), U.dp(8), U.dp(11), U.dp(8));
        LinearLayout.LayoutParams tlp = U.matchH();
        tlp.leftMargin = U.dp(16);
        tlp.rightMargin = U.dp(16);
        tlp.bottomMargin = U.dp(14);
        ringCard.addView(tipTxt, tlp);

        /* 音乐卡 */
        LinearLayout music = U.row();
        music.setPadding(U.dp(12), U.dp(10), U.dp(10), U.dp(10));
        music.setBackground(U.glass(20));
        U.shadow(music, 6, 0x2E6A548C);
        LinearLayout.LayoutParams mlp = U.matchH();
        mlp.topMargin = U.dp(10);
        col.addView(music, mlp);

        TextView cover = U.tv("♪", 14, Color.WHITE, true);
        cover.setGravity(Gravity.CENTER);
        cover.setBackground(U.vgrad(T.ACC_D, T.ACC, 12));
        music.addView(cover, U.lp(U.dp(36), U.dp(36)));
        LinearLayout mt = U.col();
        mt.setPadding(U.dp(10), 0, 0, 0);
        songName = U.tv("未选择歌曲", 12, T.TX, true);
        songName.setSingleLine(true);
        songSub = U.tv("去「音乐」挑一首", 9, T.TX3, false);
        songSub.setSingleLine(true);
        mt.addView(songName);
        mt.addView(songSub);
        music.addView(mt, U.lpw(1f));

        TextView prev = mb("⏮");
        music.addView(prev, U.lp(U.dp(30), U.dp(30)));
        TextView play = mb("▶");
        play.setBackground(U.shape(T.ACC, 99));
        play.setTextColor(Color.WHITE);
        playIcon = play;
        music.addView(play, U.lp(U.dp(34), U.dp(34)));
        TextView next = mb("⏭");
        music.addView(next, U.lp(U.dp(30), U.dp(30)));

        prev.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { player.prev(); }
        });
        play.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { player.toggle(running); }
        });
        next.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { player.next(false); }
        });

        /* 心率 + 步频 */
        LinearLayout duo = U.row();
        LinearLayout.LayoutParams dlp = U.matchH();
        dlp.topMargin = U.dp(10);
        col.addView(duo, dlp);

        LinearLayout hrCard = U.col();
        hrCard.setPadding(U.dp(14), U.dp(12), U.dp(14), U.dp(12));
        hrCard.setBackground(U.glass(20));
        U.shadow(hrCard, 6, 0x2E6A548C);
        LinearLayout hrTop = U.row();
        hrTop.addView(U.tv("♥", 11, T.DANGER, true));
        hrTop.addView(U.tv("  心率", 9, T.TX3, false));
        hrCard.addView(hrTop);
        LinearLayout hrValRow = U.row();
        hrValRow.setPadding(0, U.dp(2), 0, 0);
        hrVal = U.num("--", 24, T.DANGER, true);
        hrValRow.addView(hrVal);
        hrZone = U.tv("", 8.5f, T.TX3, false);
        hrZone.setPadding(U.dp(5), U.dp(9), 0, 0);
        hrValRow.addView(hrZone);
        hrCard.addView(hrValRow);
        hrCard.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.openOverlay(new HrSheet(a, player)); }
        });

        LinearLayout bpmCard = U.col();
        bpmCard.setPadding(U.dp(14), U.dp(12), U.dp(14), U.dp(12));
        bpmCard.setBackground(U.glass(20));
        U.shadow(bpmCard, 6, 0x2E6A548C);
        LinearLayout bpTop = U.row();
        bpTop.addView(U.tv("♪", 11, T.ACC, true));
        bpTop.addView(U.tv("  节奏", 9, T.TX3, false));
        bpmCard.addView(bpTop);
        bpmValTxt = U.num(Store.bpm + "", 24, T.ACC_INK, true);
        TextView bu = U.tv(" BPM", 8.5f, T.TX3, false);
        LinearLayout bpRow = U.row();
        bpRow.setPadding(0, U.dp(2), 0, 0);
        bpRow.addView(bpmValTxt);
        bpRow.addView(bu);
        bpmCard.addView(bpRow);

        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = U.dp(8);
        duo.addView(hrCard, half);
        duo.addView(bpmCard, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        /* 步频调节 */
        LinearLayout bpmSlideCard = U.col();
        bpmSlideCard.setPadding(U.dp(16), U.dp(12), U.dp(16), U.dp(8));
        bpmSlideCard.setBackground(U.glass(20));
        U.shadow(bpmSlideCard, 6, 0x2E6A548C);
        LinearLayout.LayoutParams bslp = U.matchH();
        bslp.topMargin = U.dp(10);
        col.addView(bpmSlideCard, bslp);

        LinearLayout bsTop = U.row();
        bsTop.addView(U.tv("自定义步频", 11, T.TX2, true), U.lpw(1f));
        TextView minus = stepBtn("−");
        /* 数值就在滑杆旁边，拖动时不用抬头去找上面那张卡 */
        stepVal = U.num(String.valueOf(Store.bpm), 13, T.ACC_INK, true);
        stepVal.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams svlp = U.lp(U.dp(38), ViewGroup.LayoutParams.WRAP_CONTENT);
        svlp.rightMargin = U.dp(8);
        bsTop.addView(stepVal, svlp);
        TextView plus = stepBtn("+");
        LinearLayout.LayoutParams mplp = U.lp(U.dp(28), U.dp(28));
        mplp.rightMargin = U.dp(8);
        bsTop.addView(minus, mplp);
        bsTop.addView(plus, U.lp(U.dp(28), U.dp(28)));
        bpmSlideCard.addView(bsTop);

        bpmSlider = new U.Slider(a);
        bpmSlider.setAccent(T.ACC);
        bpmSlider.set(60, 220, 5, Store.bpm);
        bpmSlider.cb = new U.Slider.OnChange() {
            @Override public void onChange(int v, boolean fromUser) {
                setBaseBpm(v);
            }
        };
        bpmSlideCard.addView(bpmSlider, U.matchH());

        minus.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { setBaseBpm(Store.bpm - 5); }
        });
        plus.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { setBaseBpm(Store.bpm + 5); }
        });

        /* 四阶段比例 */
        LinearLayout phaseCard = U.col();
        phaseCard.setPadding(U.dp(16), U.dp(13), U.dp(16), U.dp(14));
        phaseCard.setBackground(U.glass(20));
        U.shadow(phaseCard, 6, 0x2E6A548C);
        LinearLayout.LayoutParams phlp = U.matchH();
        phlp.topMargin = U.dp(10);
        col.addView(phaseCard, phlp);

        LinearLayout phTop = U.row();
        phTop.addView(U.tv("四阶段占比", 11, T.TX2, true), U.lpw(1f));
        final TextView presetBtn = U.tv(PRESET_NAME[preset] + " ›", 10.5f, T.ACC_INK, true);
        presetBtn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                preset = (preset + 1) % PRESET.length;
                presetBtn.setText(PRESET_NAME[preset] + " ›");
                paintPhaseBar();
            }
        });
        phTop.addView(presetBtn);
        phaseCard.addView(phTop);

        phaseBar = U.row();
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(10));
        pblp.topMargin = U.dp(10);
        phaseCard.addView(phaseBar, pblp);

        phaseLegend = U.row();
        LinearLayout.LayoutParams lglp = U.matchH();
        lglp.topMargin = U.dp(7);
        phaseCard.addView(phaseLegend, lglp);
        paintPhaseBar();

        /* 底部按钮区（不随滚动） */
        LinearLayout bottom = U.row();
        bottom.setPadding(U.dp(16), U.dp(8), U.dp(16), U.dp(12));

        startBtn = U.tv("开始运动", 14, Color.WHITE, true);
        startBtn.setGravity(Gravity.CENTER);
        startBtn.setBackground(U.accBtn(T.ACC, 26));
        U.glow(startBtn, 10);
        startBtn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (!running) startRun();
                else if (paused) resumeRun();
                else pauseRun();
            }
        });
        bottom.addView(startBtn, new LinearLayout.LayoutParams(0, U.dp(52), 1f));

        endBtn = U.tv("结束", 13, T.DANGER, true);
        endBtn.setGravity(Gravity.CENTER);
        endBtn.setBackground(U.shape(T.alpha(T.DANGER, 0.10f), 26));
        endBtn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { finishRun(); }
        });
        LinearLayout.LayoutParams elp = U.lp(U.dp(84), U.dp(52));
        elp.leftMargin = U.dp(10);
        endBtn.setVisibility(View.GONE);
        bottom.addView(endBtn, elp);

        addView(bottom, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        syncMini();
    }

    private TextView mb(String s) {
        TextView t = U.tv(s, 11, T.TX2, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 99));
        return t;
    }

    private TextView stepBtn(String s) {
        TextView t = U.tv(s, 14, T.ACC_INK, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 99));
        LinearLayout.LayoutParams lp = U.lp(U.dp(30), U.dp(30));
        lp.leftMargin = U.dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private void paintPhaseBar() {
        phaseBar.removeAllViews();
        int[] r = PRESET[preset];
        for (int i = 0; i < 4; i++) {
            View seg = new View(a);
            seg.setBackground(U.shape(T.alpha(T.ACC, 0.20f + i * 0.16f), 6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, r[i]);
            lp.rightMargin = i < 3 ? U.dp(3) : 0;
            phaseBar.addView(seg, lp);
        }
        phaseLegend.removeAllViews();
        for (int i = 0; i < 4; i++) {
            LinearLayout cell = U.col();
            cell.setGravity(Gravity.CENTER);
            cell.addView(U.tv(PHASE[i], 8.5f, T.TX3, false));
            cell.addView(U.num(r[i] + "%", 9.5f, T.TX2, true));
            phaseLegend.addView(cell, U.lpw(1f));
        }
    }

    /* ---------------- 运行控制 ---------------- */

    private void setBaseBpm(int v) {
        v = Math.max(60, Math.min(220, v));
        Store.bpm = v;
        Store.save();
        bpmValTxt.setText(String.valueOf(v));
        if (stepVal != null) stepVal.setText(String.valueOf(v));
        bpmSlider.setVal(v);
        int target = Math.round(v * (phase >= 0 ? MULT[phase] : 0.95f));
        metro.setBpm(target);
    }

    private void startRun() {
        running = true;
        paused = false;
        baseElapsed = 0;
        segStart = SystemClock.elapsedRealtime();
        phase = -1;
        hrSum = hrCnt = hrMax = 0;
        lastSample = 0;
        runToken++;
        mode = Store.runMode;
        liveBpm = Store.bpm;
        followTgt = -1;
        modeChip.setText(modeLabel(mode));
        /* 语音时间轴：闲聊间隔按设置页档位（频繁 60 / 标准 90 / 安静 180） */
        int gap = "频繁".equals(Store.voiceRate) ? 60 : ("安静".equals(Store.voiceRate) ? 180 : 90);
        plan.reset(TARGET_SEC, PRESET[preset], gap, "guide".equals(mode));
        hrSeries.clear();
        paceSeries.clear();
        songs.clear();
        beatsAtStart = 0;

        endBtn.setVisibility(View.VISIBLE);
        startBtn.setText("暂停");
        /* 跑步中别让屏幕黑掉，同时挂前台服务防止被系统回收 */
        if (Store.keepAwake) {
            a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        RunService.start(a);
        metro.start();
        if ("guide".equals(mode)) {
            metro.setBpm(Store.bpm);
            tipTxt.setText(modeTip(mode));
        } else if ("follow".equals(mode)) {
            metro.setBpm(Math.round(liveBpm));
            tipTxt.setText(modeTip(mode));
        } else {
            metro.setBpm(Store.bpm);
            tipTxt.setText(modeTip(mode));
        }
        Voice.say("start", Voice.P_END);
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (running && !paused) Voice.say("start2", Voice.P_TALK);
            }
        }, 6700);

        Geo.start(a, new Geo.Listener() {
            @Override public void onGeo(double distKm, float speed, int pace, boolean real) {
                geoDist = distKm;
                geoSpeed = speed;
                geoPace = pace;
                geoReal = real;
            }
        });

        openMusicIfNeeded();
        /* openMusicIfNeeded 会直接接着放当前曲，但 onSong 不会回调（曲目没变），
           结果页的「本次播放」就会是 0 —— 这里补记一次开头这首 */
        Player.Song first = player.current();
        if (first != null && !songs.contains(first.name)) songs.add(first.name);
        ui.post(tick);
    }

    private void pauseRun() {
        if (!running || paused) return;
        baseElapsed = elapsedMs();
        paused = true;
        startBtn.setText("继续");
        metro.stop();
        player.pause();
        Voice.say("pause", Voice.P_END);
        ring.setIdlePulse(true);
    }

    private void resumeRun() {
        if (!running) return;
        segStart = SystemClock.elapsedRealtime();
        paused = false;
        startBtn.setText("暂停");
        metro.start();
        int target = Math.round(Store.bpm * (phase >= 0 ? MULT[phase] : 0.95f));
        metro.setBpm(target);
        Voice.say("resume", Voice.P_PHASE);
        ring.setIdlePulse(false);
        ui.post(tick);
    }

    private long elapsedMs() {
        if (!running) return baseElapsed;
        if (paused) return baseElapsed;
        return baseElapsed + (SystemClock.elapsedRealtime() - segStart);
    }

    private void openMusicIfNeeded() {
        if (player.songs().isEmpty()) return;
        if (player.current() == null) player.pick(0, false);
        else if (!player.isPlaying()) player.play();
    }

    /**
     * 把运动页复位成「未开始」状态：计时归零、环清空、按钮回「开始运动」。
     *
     * 结束运动时原来只把环画满（setProgress(1f)）就弹结果页，返回后按钮已经是「开始运动」，
     * 而计时停在 00:39、环还是满的 —— 状态自相矛盾。收尾统一走这里。
     * 幂等，onShown 时若没在跑也会兜一次（防止上次异常退出留下残留）。
     */
    void resetIdle() {
        if (timeTxt != null) timeTxt.setText("00:00");
        if (ring != null) {
            ring.setProgress(0f);
            ring.setIdlePulse(false);
        }
        if (phaseRemain != null) phaseRemain.setText("本阶段剩 00:00");
        if (allRemain != null) allRemain.setText("全程剩 " + fmt(TARGET_SEC));
        if (phaseTxt != null) phaseTxt.setText("还没开始 · 点下面开始运动");
        if (tipTxt != null) tipTxt.setText(modeTip(Store.runMode));
        if (startBtn != null) startBtn.setText("开始运动");
        if (endBtn != null) endBtn.setVisibility(View.GONE);
        /* 注意：不要在这里改 phase —— finishRun 里 Session 的 dist/steps 估算还要用
           「当前阶段倍率」，而 startRun 自己会把 phase 置 -1 */
    }

    private void finishRun() {
        if (!running) { a.toast("还没开始"); return; }
        long ms = elapsedMs();
        int sec = (int) (ms / 1000);

        running = false;
        paused = false;
        a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        RunService.stop(a);
        metro.stop();
        Voice.hardStop();
        /* 结束链路对齐网页版 endSport：满额 → 放松 → 8.2s 后训练完成；
           中途结束 → 不要突然停下；16s 后补一句运动完补水 */
        List<VoicePlan.EndSay> ends = VoicePlan.endPlan(sec, "guide".equals(mode));
        for (VoicePlan.EndSay es : ends) {
            if (es.delayMs == 0) {
                Voice.say(es.pool, es.prio);
            } else {
                ui.postDelayed(new Runnable() {
                    @Override public void run() { Voice.say(es.pool, es.prio); }
                }, es.delayMs);
            }
        }
        Geo.stop();
        /* 收尾复位（计时归零 / 环清空 / 按钮回「开始运动」）挪到弹结果页之前，
           Session 数据上面已经取好了，不影响结果页数值 */
        resetIdle();

        Session s = new Session();
        s.seconds = sec;
        s.avgHr = hrCnt > 0 ? hrSum / hrCnt : 0;
        s.maxHr = hrMax;
        s.distKm = geoDist > 0 ? geoDist : estimateDist(sec);
        s.steps = estimateSteps(sec);
        s.hrSeries.addAll(hrSeries);
        s.paceSeries.addAll(paceSeries);
        s.songs.addAll(songs);
        s.date = dateStr();
        s.pctBefore = Store.curPct();

        int add = Store.autoCheckin(sec);
        Store.save();
        s.pctAfter = Store.curPct();

        a.refreshHome();
        a.openOverlay(new ResultView(a, s, add, new Runnable() {
            @Override public void run() {
                a.closeOverlay();
                a.selectTab(0);
            }
        }, new Runnable() {
            @Override public void run() {
                a.closeOverlay();
                a.selectTab(2);
                startRun();
            }
        }));
    }

    private double estimateDist(int sec) {
        int spm = Math.round(Store.bpm * (phase >= 0 ? MULT[phase] : 0.95f));
        double steps = sec / 60.0 * spm;
        return steps * 0.86 / 1000.0;
    }

    private int estimateSteps(int sec) {
        int spm = Math.round(Store.bpm * (phase >= 0 ? MULT[phase] : 0.95f));
        return (int) (sec / 60.0 * spm);
    }

    private String dateStr() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        return (c.get(java.util.Calendar.MONTH) + 1) + "月" + c.get(java.util.Calendar.DAY_OF_MONTH) + "日 "
                + String.format("%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY),
                c.get(java.util.Calendar.MINUTE));
    }

    /* ---------------- 心跳 ---------------- */

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running || paused) return;
            long ms = elapsedMs();
            int sec = (int) (ms / 1000);
            timeTxt.setText(fmt(sec));

            int total = TARGET_SEC;
            ring.setProgress(sec * 1f / total);

            /* 阶段推进（仅跟天依跑）；跟随 / 自定义显示各自的节奏文案 */
            if ("guide".equals(mode)) {
                int[] r = PRESET[preset];
                int acc = 0, ph = 0, phStart = 0;
                for (int i = 0; i < 4; i++) {
                    acc += total * r[i] / 100;
                    if (sec < acc) { ph = i; phStart = acc - total * r[i] / 100; break; }
                    ph = 3;
                    phStart = acc - total * r[3] / 100;
                }
                phase = ph;
                phaseTxt.setText("引导 · 阶段 " + (ph + 1) + "/4 · " + PHASE[ph]);
                tipTxt.setText(tipOf(ph));
                if (ph != lastPhase) ring.snapPulse();   /* 阶段切换：环过冲回弹一下 */
                lastPhase = ph;
                int phLen = total * r[ph] / 100;
                int phLeft = Math.max(0, phStart + phLen - sec);
                int allLeft = Math.max(0, total - sec);
                phaseRemain.setText("本阶段剩 " + fmt(phLeft));
                allRemain.setText("全程剩 " + fmt(allLeft));
                metro.setBpm(Math.round(Store.bpm * MULT[ph]));
            } else if ("follow".equals(mode)) {
                /* 跟随跑（网页版原始实现）：有心率跟心率（夹 110–190），
                   没心率用阶段基频；每秒朝目标靠拢 ≤2.5 拍，节拍器跟着走 */
                int tgt = FOLLOW_BASE[Math.max(0, plan.phase)];
                int hrNow = Hr.last();
                if (hrNow >= 90) tgt = Math.max(110, Math.min(190, hrNow));
                if (followTgt < 0 || Math.abs(followTgt - tgt) > 2) followTgt = tgt;
                float diff = followTgt - liveBpm;
                if (Math.abs(diff) > 0.5f) {
                    liveBpm += Math.max(-2.5f, Math.min(2.5f, diff));
                    metro.setBpm(Math.round(liveBpm));
                    bpmValTxt.setText(String.valueOf(Math.round(liveBpm)));
                }
                phaseTxt.setText("跟随跑 · BPM " + Math.round(liveBpm) + " → " + followTgt
                        + (hrNow >= 90 ? " · 心率 " + hrNow : ""));
                tipTxt.setText("跟着你的心率走，强度高天依就慢下来");
                phaseRemain.setText("跟随跑 · 自然节奏");
                allRemain.setText("全程剩 " + fmt(Math.max(0, total - sec)));
            } else {
                phaseTxt.setText("自定义 · " + Math.round(liveBpm) + " BPM");
                tipTxt.setText("全程固定在你设的步频，不分阶段");
                phaseRemain.setText("自定义 · 不分阶段");
                allRemain.setText("全程剩 " + fmt(Math.max(0, total - sec)));
            }

            /* 心率采样与四级判定（%HRmax 持续时长，L2 自动暂停 / L3 自动结束） */
            int hr = Hr.last();
            if (hr > 0) {
                hrVal.setText(String.valueOf(hr));
                hrZone.setText(zoneOf(hr));
                hrSum += hr;
                hrCnt++;
                if (hr > hrMax) hrMax = hr;
                VoicePlan.Say hs = plan.hrStep(hr, sec, 25);
                if (hs != null) {
                    Voice.say(hs.pool, hs.prio);
                    final int tk = runToken;
                    if (plan.hrAction == 2) {
                        ui.postDelayed(new Runnable() {
                            @Override public void run() {
                                if (running && !paused && tk == runToken) pauseRun();
                            }
                        }, 3200);
                    } else if (plan.hrAction == 3) {
                        ui.postDelayed(new Runnable() {
                            @Override public void run() {
                                if (running && tk == runToken) finishRun();
                            }
                        }, 3200);
                    }
                }
            }

            /* 每 5 秒采一点，结果页画曲线 */
            if (sec - lastSample >= 5) {
                lastSample = sec;
                if (hr > 0) hrSeries.add((float) hr);
                float paceSec = geoReal && geoPace > 0 ? geoPace
                        : (float) (estimateDist(Math.max(1, sec)) > 0.001
                        ? sec / estimateDist(Math.max(1, sec)) : 0);
                if (paceSec > 0) paceSeries.add(paceSec);
            }

            /* 语音时间轴：阶段语（仅引导）、闲聊（±20s 静默）、时长、补水、收尾 */
            for (VoicePlan.Say s : plan.step(sec)) {
                Voice.say(s.pool, s.prio);
            }

            ui.postDelayed(this, 200);
        }
    };

    private String tipOf(int ph) {
        switch (ph) {
            case 0: return "热身：别急，先把关节和心率带起来";
            case 1: return "燃脂：这个节奏能一直跑下去，跟着拍子落脚";
            case 2: return "冲刺：顶住，还有最后一段";
            default: return "放松：慢下来，让心率回落";
        }
    }

    private String zoneOf(int hr) {
        if (hr < 110) return "热身区";
        if (hr < 140) return "轻松区";
        if (hr < 160) return "有氧区";
        if (hr < 175) return "阈值区";
        return "冲刺区";
    }

    private String fmt(int sec) {
        int h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return h + ":" + p2(m) + ":" + p2(s);
        return p2(m) + ":" + p2(s);
    }

    private String p2(int n) { return n < 10 ? "0" + n : "" + n; }

    /* ---------------- 播放器回调 ---------------- */

    /**
     * 顶栏那行「♪ 曲名 · BPM」胶囊文案。
     *
     * 播放中：♪ 越冰船 · 146 BPM
     * 暂停：  ♪ 已暂停 · 146 BPM
     * 无曲：  ♪ 未播放音乐
     * 单独抽出来，onShown / onSong / onState 都会刷到（syncMini 里统一调）。
     */
    private void refreshSongPill() {
        if (songPill == null) return;
        Player.Song s = player.current();
        if (s == null) {
            songPill.setText("♪ 未播放音乐");
            return;
        }
        String bpm = s.bpm > 0 ? s.bpm + " BPM" : "待识别";
        if (player.isPlaying()) {
            songPill.setText("♪ " + s.name + " · " + bpm);
        } else {
            songPill.setText("♪ 已暂停 · " + bpm);
        }
    }

    private void syncMini() {
        refreshSongPill();
        Player.Song s = player.current();
        if (s == null) {
            songName.setText("未选择歌曲");
            if (songSub != null) songSub.setText("去「音乐」挑一首");
            playIcon.setText("▶");
            return;
        }
        songName.setText(s.name);
        String st = (player.isPlaying() ? "播放中" : "已暂停")
                + (s.bpm > 0 ? " · " + s.bpm + " BPM" : " · 待识别");
        if (songSub != null) songSub.setText("♪ " + st);
        playIcon.setText(player.isPlaying() ? "❚❚" : "▶");
    }

    @Override public void onSong(int index) {
        Player.Song s = player.current();
        if (s != null && running && !songs.contains(s.name)) songs.add(s.name);
        ui.post(new Runnable() { @Override public void run() { syncMini(); } });
    }

    @Override public void onState() {
        ui.post(new Runnable() { @Override public void run() { syncMini(); } });
    }

    @Override public void onMode(int mode) { }

    @Override public void onShown() {
        syncMini();
        modeChip.setText(modeLabel(Store.runMode));
        /* 没在跑就兜一次复位：避免上次结束/异常退出后回来还带着 00:39 和满环 */
        if (!running) resetIdle();
        /* 「运动前先喝两口水」——每日首次进运动页播一次 */
        Voice.preWater(a);
    }

    void releaseAll() {
        metro.stop();
        Geo.stop();
    }
}
