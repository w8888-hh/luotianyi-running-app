package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Random;

/**
 * 语音层。单通道 —— 全局只有一个 MediaPlayer，物理上不可能叠音（网页版踩过的坑：
 * 多 Audio 同时播会叠两三条，语义全乱）。
 *
 * 优先级：数字越小越重要。高优先级直接抢占低优先级，播语音时音乐自动压低（ducking）。
 */
final class Voice {

    static final int P_SAFE = 0;     /* 心率越界这类安全告警，最高 */
    static final int P_END = 1;      /* 开始、暂停、结束这类控制语音 */
    static final int P_PHASE = 2;    /* 阶段切换、时长、补水 */
    static final int P_TALK = 3;     /* 闲聊鼓励 */

    private static final Random RND = new Random();
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static MediaPlayer sp;
    private static int curPrio = 99;
    private static long token = 0;
    private static Context ctx;
    private static Player duck;

    static boolean enabled = true;
    static float voiceVol = 0.95f;
    static float metroVol = 0.85f;
    static float musicVol = 0.80f;

    private Voice() { }

    static void init(Context c, Player p) {
        ctx = c.getApplicationContext();
        duck = p;
    }

    static int size() { return VoicePool.uniqueCount(); }

    /** 播一条。key 见 VoicePool。 */
    static void say(final String key, final int prio) {
        if (!enabled || ctx == null) return;
        String[] arr = VoicePool.POOL.get(key);
        if (arr == null || arr.length == 0) return;
        final String file = arr[RND.nextInt(arr.length)];

        /* 抢占规则与网页版一致：
           正在播更重要的 → 放弃；
           同级且属于闲聊/阶段（>P_END）→ 放弃；
           同级控制类（安全告警、开始/暂停/结束）→ 允许打断重播，
           否则「pre → start」这种同级的连续指令会被前一条吃掉。 */
        if (sp != null) {
            if (curPrio < prio) return;
            if (curPrio == prio && prio > P_END) return;
            hardStop();
        }

        final long my = ++token;
        curPrio = prio;

        try {
            AssetFileDescriptor fd = ctx.getAssets().openFd("voices/" + file);
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            m.setVolume(voiceVol, voiceVol);
            m.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) { done(my, mp); }
            });
            m.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mp, int w, int e) { done(my, mp); return true; }
            });
            m.prepare();
            sp = m;
            duckMusic(true);
            m.start();

            /* 兜底：wav 异常时 completion 不来，5 秒强制收尾 */
            UI.postDelayed(new Runnable() {
                @Override public void run() { if (my == token && sp != null) done(my, sp); }
            }, 5000);
        } catch (Exception e) {
            sp = null;
            curPrio = 99;
            duckMusic(false);
            Log.w("Voice", "play fail " + file + " " + e);
        }
    }

    private static void done(long my, MediaPlayer mp) {
        if (my != token) {          /* 已被更新的语音取代 */
            try { mp.release(); } catch (Exception e) { }
            return;
        }
        try { mp.release(); } catch (Exception e) { }
        sp = null;
        curPrio = 99;
        duckMusic(false);
    }

    private static void duckMusic(boolean on) {
        if (duck == null) return;
        try { duck.setDuckVolume(on ? 0.32f : musicVol); } catch (Exception e) { }
    }

    static void hardStop() {
        token++;
        if (sp != null) {
            try { sp.stop(); } catch (Exception e) { }
            try { sp.release(); } catch (Exception e) { }
            sp = null;
        }
        curPrio = 99;
        duckMusic(false);
    }

    /** 运动中每条语音至少间隔这么久才允许下一条（秒，由 VoicePlan 用池间隔控制） */
    static boolean playing() { return sp != null; }

    /**
     * 「运动前先喝两口水」——每日首次进运动页播一次，不是每次开跑都念。
     * 网页版 VB.preWater() 同款：用本地日期做 key，一天只播一次。
     */
    static void preWater(final Context c) {
        if (!enabled) return;
        try {
            android.content.SharedPreferences sp =
                    c.getSharedPreferences("lty_voice", Context.MODE_PRIVATE);
            String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                    .format(new java.util.Date());
            if (today.equals(sp.getString("prewater", ""))) return;
            sp.edit().putString("prewater", today).apply();
        } catch (Exception e) { return; }
        UI.postDelayed(new Runnable() {
            @Override public void run() { say("pre", P_PHASE); }
        }, 1200);
    }
}
