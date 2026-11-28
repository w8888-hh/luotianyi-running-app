package com.cory.ltyrun.nativeapp;

import java.util.ArrayList;
import java.util.List;

/**
 * 运动中语音时间轴 —— 纯逻辑，不 import 任何 Android 类。
 *
 * 这样可以用虚拟时钟把 20 分钟压成毫秒跑回归（tools/VoicePlanTest.java），
 * 与网页版 _v5/voice.js 第六节「最终归属表」逐条对齐：
 *
 *   一条语音只归一个池，59 个文件零重复；
 *   闲聊默认 90 秒一条，阶段切换点前后 20 秒静默；
 *   时长提醒 3600 / 5400 / 7200 秒，到点必播（旧实现错成 60/90/600 秒）；
 *   补水每 800 秒，避开整点提醒；
 *   收尾提示在全程 90% 处；
 *   心率按 %HRmax 持续时长分级，L2 自动暂停、L3 自动结束。
 */
final class VoicePlan {

    /* 与 Voice 的优先级常量同值（Voice 依赖 Android，这里保持纯 Java 可测） */
    static final int P_SAFE = 0;
    static final int P_CTRL = 1;
    static final int P_PHASE = 2;
    static final int P_TALK = 3;

    static final class Say {
        final String pool;
        final int prio;
        Say(String pool, int prio) { this.pool = pool; this.prio = prio; }
        @Override public String toString() { return pool + "(" + prio + ")"; }
    }

    static final class EndSay {
        final String pool;
        final int prio;
        final long delayMs;
        EndSay(String pool, int prio, long delayMs) {
            this.pool = pool; this.prio = prio; this.delayMs = delayMs;
        }
    }

    /* ---------------- 配置 ---------------- */
    int totalSec = 1800;
    int[] phasePct = {25, 50, 15, 10};
    int chatGap = 90;
    /** 引导跑才有阶段推进与阶段语音；跟随 / 自定义只走闲聊、时长、补水 */
    boolean guide = true;

    /* ---------------- 状态 ---------------- */
    int sec;
    int phase = -1;
    private int phAnn = -1;
    private int lastChat;
    private final int[] phaseEnds = new int[4];

    /* 心率 */
    private int hrLv = -2;
    private int hrSince;
    private boolean hrFired;
    /** 心率判定要求执行的动作：0 无 / 2 自动暂停 / 3 自动结束 */
    int hrAction;
    /** 最近一次心率判定播了哪条，便于回归断言 */
    Say lastHrSay;

    void reset(int totalSec, int[] pct, int gapSec) {
        reset(totalSec, pct, gapSec, true);
    }

    void reset(int totalSec, int[] pct, int gapSec, boolean guideMode) {
        this.totalSec = totalSec;
        this.phasePct = pct.clone();
        this.chatGap = gapSec;
        this.guide = guideMode;
        sec = 0;
        phase = -1;
        phAnn = -1;
        lastChat = 0;
        int cum = 0;
        for (int i = 0; i < 4; i++) {
            cum += totalSec * pct[i] / 100;
            phaseEnds[i] = cum;
        }
        resetHr();
    }

    void resetHr() {
        hrLv = -2;
        hrSince = 0;
        hrFired = false;
        hrAction = 0;
        lastHrSay = null;
    }

    int phaseAt(int s) {
        for (int i = 0; i < 4; i++) if (s < phaseEnds[i]) return i;
        return 3;
    }

    int[] phaseEnds() { return phaseEnds.clone(); }

    /** 阶段切换点前 20 秒 + 后 20 秒，闲聊让路 */
    boolean nearPhase(int s) {
        for (int e : phaseEnds) if (Math.abs(s - e) <= 20) return true;
        return false;
    }

    /**
     * 走一秒，返回这一秒要播的语音（可能 0 条，正常最多 1 条）。
     * 调用方按返回顺序 say，不会同秒抢通道。
     */
    List<Say> step(int s) {
        sec = s;
        List<Say> out = new ArrayList<>(2);

        int ph = phaseAt(s);
        phase = ph;
        /* 阶段 0 等到第 13 秒再报：开场白（zhunbei → start_a/b）大概 5–12 秒，
           太早播会被开场白同级吃掉，和网页版 phase0 落在 13 秒一致。
           只有引导跑有阶段推进；跟随 / 自定义不分阶段，全程静默。 */
        boolean canAnn = guide && (ph > 0 || s >= 13);
        if (phAnn != ph && canAnn) {
            phAnn = ph;
            out.add(new Say("phase" + ph, P_PHASE));
        }

        /* 中途闲聊：0–180 秒用开场池，之后用日常池 */
        if (chatGap > 0 && !nearPhase(s) && s - lastChat >= chatGap) {
            lastChat = s;
            out.add(new Say(s <= 180 ? "chatStart" : "chat", P_TALK));
        }

        /* 时长提醒：到点必播，不进随机池 */
        if (s == 3600) out.add(new Say("time60", P_PHASE));
        else if (s == 5400) out.add(new Say("time90", P_PHASE));
        else if (s == 7200) out.add(new Say("timeLong", P_PHASE));

        /* 补水：每 800 秒，避开整点提醒（整点已经有时长语音） */
        if (s > 0 && s % 800 == 0 && s % 3600 != 0) {
            out.add(new Say("water", P_PHASE));
        }

        /* 收尾舒缓：全程 90% 处 */
        if (s == Math.round(totalSec * 0.9f)) {
            out.add(new Say("midEnd", P_TALK));
        }

        return out;
    }

    /* ---------------- 心率分级 ---------------- */

    static int hrMaxBpm(int age) {
        if (age < 10 || age > 90) age = 25;
        return 220 - age;
    }

    static int lvOf(int bpm, int age) {
        if (bpm <= 0) return -1;
        float p = bpm * 1f / hrMaxBpm(age);
        if (p >= 0.95f) return 3;
        if (p >= 0.90f) return 2;
        if (p >= 0.80f) return 1;
        if (p < 0.70f) return 0;
        return -1;
    }

    static int needSec(int lv) {
        switch (lv) {
            case 0: return 180;
            case 1: return 60;
            case 2: return 30;
            case 3: return 20;
            default: return Integer.MAX_VALUE;
        }
    }

    /**
     * 心率判定。只在一段持续时间达标的瞬间返回一条语音。
     * L2/L3 同时把 hrAction 置 2/3，调用方在 3.2 秒后执行暂停/结束。
     */
    Say hrStep(int bpm, int s, int age) {
        hrAction = 0;
        int lv = lvOf(bpm, age);
        if (lv != hrLv) {
            hrLv = lv;
            hrSince = s;
            hrFired = false;
            return null;
        }
        if (lv < 0) return null;
        if (hrFired) return null;
        if (s - hrSince < needSec(lv)) return null;

        hrFired = true;
        if (lv == 2) hrAction = 2;
        if (lv == 3) hrAction = 3;
        Say say = new Say(lv == 0 ? "hrOk" : ("hr" + lv), P_SAFE);
        lastHrSay = say;
        return say;
    }

    /* ---------------- 结束链路 ---------------- */

    /**
     * 结束时的语音序列（含延迟），对应网页版 endSport：
     *   不足 30 秒 → 只播「训练完成」；
     *   满额（引导跑 ≥1180 秒 / 其他 ≥1800 秒）→ 放松 → 8.2 秒后训练完成；
     *   中途结束 → 「不要突然停下」；
     *   两种情况都在 16 秒后补一句「运动完记得补水」。
     */
    static List<EndSay> endPlan(int durSec, boolean guide) {
        List<EndSay> out = new ArrayList<>(3);
        if (durSec < 30) {
            out.add(new EndSay("end", P_CTRL, 0));
            return out;
        }
        boolean full = guide ? durSec >= 1180 : durSec >= 1800;
        if (full) {
            out.add(new EndSay("endCool", P_CTRL, 0));
            out.add(new EndSay("end", P_CTRL, 8200));
        } else {
            out.add(new EndSay("endSkip", P_CTRL, 0));
        }
        out.add(new EndSay("endWater", P_PHASE, 16000));
        return out;
    }
}
