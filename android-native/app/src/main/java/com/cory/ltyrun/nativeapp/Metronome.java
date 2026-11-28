package com.cory.ltyrun.nativeapp;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

/**
 * 节拍器。不加载音频文件，直接合成短音 —— 体积零成本、延迟极低、可随 BPM 无级变速。
 *
 * 音色：木块（短促 1.2kHz 衰减）/ 电子（方波）/ 水滴（下滑正弦）/ 鼓点（低频闷响）。
 * 计时用 System.nanoTime 绝对时刻推进，不做累加，避免掉拍漂移。
 */
final class Metronome {

    static final String[] TONES = {"木块", "电子", "水滴", "鼓点"};

    private static final int SR = 44100;

    private AudioTrack track;
    private Thread thread;
    private volatile boolean running;
    private volatile int bpm = 160;
    private volatile int tone = 0;
    private volatile float gain = 0.9f;
    private volatile int beats = 0;

    private final short[][] clips = new short[4][];
    private int hiBeat = 0;

    Metronome() {
        for (int i = 0; i < 4; i++) clips[i] = synth(i);
    }

    /* ---------------- 合成 ---------------- */

    private short[] synth(int kind) {
        int n;
        short[] out;
        switch (kind) {
            case 1: n = (int) (SR * 0.05); break;      /* 电子：50ms 方波 */
            case 2: n = (int) (SR * 0.16); break;      /* 水滴：160ms 下滑 */
            case 3: n = (int) (SR * 0.10); break;      /* 鼓点：100ms 低频 */
            default: n = (int) (SR * 0.055); break;    /* 木块：55ms */
        }
        out = new short[n];
        java.util.Random rnd = new java.util.Random(7);

        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double env;
            double v;
            switch (kind) {
                case 1: {
                    env = Math.exp(-t * 90);
                    double sq = Math.sin(2 * Math.PI * 880 * t) >= 0 ? 1 : -1;
                    v = sq * 0.42 + Math.sin(2 * Math.PI * 1760 * t) * 0.12;
                    break;
                }
                case 2: {
                    env = Math.exp(-t * 26);
                    double f = 2400 - 1400 * Math.min(1, t / 0.16);
                    v = Math.sin(2 * Math.PI * f * t) * 0.55;
                    break;
                }
                case 3: {
                    env = Math.exp(-t * 42);
                    v = Math.sin(2 * Math.PI * 130 * t) * 0.7
                            + Math.sin(2 * Math.PI * 62 * t) * 0.35;
                    break;
                }
                default: {
                    env = Math.exp(-t * 62);
                    double body = Math.sin(2 * Math.PI * 1180 * t) * 0.5
                            + Math.sin(2 * Math.PI * 690 * t) * 0.22;
                    v = body + (rnd.nextDouble() - 0.5) * 0.16;
                    break;
                }
            }
            /* 起音 3ms 淡入，去掉爆音 */
            if (t < 0.003) env *= t / 0.003;
            double s = v * env * 0.78;
            if (s > 1) s = 1;
            if (s < -1) s = -1;
            out[i] = (short) (s * 32000);
        }
        return out;
    }

    /* ---------------- 控制 ---------------- */

    void setBpm(int v) {
        bpm = Math.max(40, Math.min(240, v));
    }

    void setTone(int i) {
        tone = Math.max(0, Math.min(3, i));
    }

    void setGain(float g) { gain = Math.max(0, Math.min(1, g)); }

    boolean isRunning() { return running; }

    /** 已播拍数（运动页用来算步数） */
    int beats() { return beats; }

    synchronized void start() {
        if (running) return;
        running = true;
        beats = 0;
        hiBeat = 0;
        thread = new Thread(new Runnable() {
            @Override public void run() { loop(); }
        }, "metro");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    synchronized void stop() {
        running = false;
        Thread t = thread;
        thread = null;
        if (t != null) t.interrupt();
        release();
    }

    private void loop() {
        AudioTrack at = null;
        try {
            int min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            at = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SR)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(Math.max(min, 8192))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track = at;
            at.play();

            long next = System.nanoTime();
            while (running) {
                int b = bpm;
                long periodNs = (long) (60_000_000_000d / Math.max(1, b));

                short[] clip = clips[tone];
                float g = gain;
                /* 每 4 拍第一拍重音：把音量提上去，跑者能听出小节 */
                float beatGain = (hiBeat % 4 == 0) ? 1f : 0.62f;
                short[] play = clip;
                if (beatGain < 0.99f) {
                    play = new short[clip.length];
                    for (int i = 0; i < clip.length; i++) {
                        play[i] = (short) (clip[i] * beatGain);
                    }
                }
                if (g < 0.999f) {
                    float gg = g;
                    short[] tmp = new short[play.length];
                    for (int i = 0; i < play.length; i++) tmp[i] = (short) (play[i] * gg);
                    play = tmp;
                }
                try {
                    at.write(play, 0, play.length);
                } catch (Exception e) { break; }

                beats++;
                hiBeat++;
                next += periodNs;
                long sleep = next - System.nanoTime();
                if (sleep > 0) {
                    try { Thread.sleep(sleep / 1_000_000, (int) (sleep % 1_000_000)); }
                    catch (InterruptedException e) { break; }
                } else if (sleep < -periodNs) {
                    next = System.nanoTime();   /* 掉队太远就重新对表，不追赶 */
                }
            }
        } catch (Exception e) {
            /* 某些设备造 AudioTrack 会抛，静默降级：没节拍但 App 不崩 */
        } finally {
            releaseOf(at);
        }
    }

    private void releaseOf(AudioTrack at) {
        if (at == null) return;
        try { at.stop(); } catch (Exception e) { }
        try { at.release(); } catch (Exception e) { }
    }

    private void release() {
        releaseOf(track);
        track = null;
    }
}
