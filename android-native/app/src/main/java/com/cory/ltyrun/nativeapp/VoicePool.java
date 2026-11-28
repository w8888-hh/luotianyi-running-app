package com.cory.ltyrun.nativeapp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 语音池表 —— 纯 Java，不 import Android。
 *
 * 抽出来是为了能用虚拟时钟 + 真实 wav 时长跑回归
 * （tools/VoicePlanTest.java 会断言：59 个文件各归一个池，零重复零遗漏）。
 * 每条语音只归一个池，是网页版 _v5/voice.js 第六节定下的规则。
 */
final class VoicePool {

    static final Map<String, String[]> POOL = new LinkedHashMap<>();

    static {
        /* 运动前补水（每日首次进运动页） */
        POOL.put("pre", new String[]{"water_before.wav"});

        /* 开场：先「三二一」，6.7 秒后接开场白 */
        POOL.put("start", new String[]{"zhunbei.wav"});
        POOL.put("start2", new String[]{"start_a.wav", "start_b.wav"});

        /* 阶段：热身 / 燃脂 / 冲刺 / 放松 */
        POOL.put("phase0", new String[]{"warmup_a.wav", "warmup_b.wav", "reshen.wav"});
        POOL.put("phase1", new String[]{"ranzhi.wav"});
        POOL.put("phase2", new String[]{"jianchi.wav"});
        POOL.put("phase3", new String[]{"chongci.wav", "chongya.wav"});

        /* 闲聊：0–180 秒用开场池，之后用日常池 */
        POOL.put("chatStart", new String[]{"chat_start_a.wav", "chat_start_b.wav", "chat_start_c.wav"});
        POOL.put("chat", new String[]{"chat_mid_a.wav", "chat_mid_b.wav", "chat_mid_c.wav",
                "chat_mid_d.wav", "jiayou.wav", "henbang.wav", "huxi.wav", "songjian.wav",
                "zaiyici.wav", "chat_casual_a.wav", "chat_casual_b.wav",
                "chat_casual_c.wav", "chat_casual_d.wav"});

        /* 收尾舒缓（全程 90%） */
        POOL.put("midEnd", new String[]{"chat_end_a.wav", "chat_end_b.wav", "chat_end_c.wav"});

        /* 补水 / 时长 */
        POOL.put("water", new String[]{"water_a.wav", "water_b.wav", "water_c.wav"});
        POOL.put("time60", new String[]{"time_60_a.wav", "time_60_b.wav"});
        POOL.put("time90", new String[]{"time_90_a.wav", "time_90_b.wav"});
        POOL.put("timeLong", new String[]{"time_long_a.wav", "time_long_b.wav"});

        /* 心率四级 */
        POOL.put("hr1", new String[]{"hr_l1_a.wav", "hr_l1_b.wav", "hr_l1_c.wav"});
        POOL.put("hr2", new String[]{"hr_l2_a.wav", "hr_l2_b.wav", "hr_l2_c.wav"});
        POOL.put("hr3", new String[]{"hr_l3_a.wav", "hr_l3_b.wav"});
        POOL.put("hrOk", new String[]{"hr_ok_a.wav", "hr_ok_b.wav"});

        /* 控制 */
        POOL.put("pause", new String[]{"zanting.wav"});
        POOL.put("resume", new String[]{"kaishi.wav"});

        /* 结束链路 */
        POOL.put("end", new String[]{"jieshu.wav"});
        POOL.put("endCool", new String[]{"cooldown_a.wav", "cooldown_b.wav", "fangsong.wav"});
        POOL.put("endSkip", new String[]{"skip_cooldown_a.wav", "skip_cooldown_b.wav"});
        POOL.put("endWater", new String[]{"water_after.wav"});

        /* 切到自定义节奏 */
        POOL.put("bpmMode", new String[]{"maikaibu.wav"});
    }

    private VoicePool() { }

    /** 池里所有文件名（含重复），用于回归断言 */
    static List<String> allFiles() {
        List<String> out = new ArrayList<>();
        for (String[] arr : POOL.values()) {
            for (String f : arr) out.add(f);
        }
        return out;
    }

    static int uniqueCount() {
        return new java.util.HashSet<>(allFiles()).size();
    }
}
