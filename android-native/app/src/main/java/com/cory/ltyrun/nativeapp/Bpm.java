package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * 本机 BPM 识别（非预制表歌曲）。
 *
 * 流程与网页版 ext.js 的 analyzeSegment 同一套，只是用 MediaCodec 解码代替 WebAudio：
 *   解码 PCM → 100fps 能量包络 → log 压缩 → 差分 + 平滑 → 去均值/整流/归一化
 *   → 自相关（lag 0.22–2.2s）→ 抛物线插值取亚帧周期 → 拍点对齐分
 *   → 从最强候选向上探 2/3/4 倍 → 分段共识
 *
 * 亚帧插值是关键：160 BPM 的真实周期是 37.6 帧，取整成 38 会让拍点每拍偏 0.4 帧，
 * 几十拍后完全错开，自相关峰就假了。网页版修过这个坑，这里照做。
 */
final class Bpm {

    static final int FPS = 100;
    static final int SEG_DUR = 18;

    private Bpm() { }

    /* ================= 对外 ================= */

    static class Result {
        int bpm;
        float conf;
    }

    /**
     * 识别一首歌。必须在后台线程调用（解码 + 计算约 1–3 秒）。
     */
    static Result analyze(Context ctx, String path, boolean asset) {
        int[] offsets;
        long tdur = System.currentTimeMillis();
        int dur = durationSec(ctx, path, asset);
        android.util.Log.d("Bpm", "analyze dur=" + dur + "s (" + (System.currentTimeMillis() - tdur)
                + "ms) asset=" + asset + " " + path);
        if (dur >= 48) offsets = new int[]{10, 40, 68};
        else if (dur >= 24) offsets = new int[]{16, 58};
        else offsets = new int[]{6};

        List<int[]> votes = new ArrayList<>();   /* {bpm, align*100} */

        for (int pct : offsets) {
            int start = Math.max(0, dur * pct / 100 - SEG_DUR / 2);
            long t0 = System.currentTimeMillis();
            short[] pcm = decode(ctx, path, asset, start, SEG_DUR);
            int got = pcm == null ? -1 : pcm.length;
            android.util.Log.d("Bpm", "seg@" + start + "s pcm=" + got + " shorts in "
                    + (System.currentTimeMillis() - t0) + "ms");
            if (pcm == null || pcm.length < 44100 * 4) continue;
            int sr = 44100;
            float[] env = envelope(pcm, sr);
            int[] r = analyzeSegment(env);
            android.util.Log.d("Bpm", "seg@" + start + "s -> "
                    + (r == null ? "no-beat" : (r[0] + "bpm align" + r[1])));
            if (r != null) votes.add(r);
        }
        android.util.Log.d("Bpm", "votes=" + votes.size());

        if (votes.isEmpty()) return null;

        /* 分段共识：把 1x/2x/3x/4x 当同组，组内按对齐分定层级 */
        int best = 0;
        int bestAlign = -1;
        for (int[] v : votes) {
            int group = 0, align = 0;
            for (int[] u : votes) {
                if (sameTempo(v[0], u[0])) {
                    group++;
                    align += u[1];
                }
            }
            if (group > best || (group == best && align > bestAlign)) {
                best = group;
                bestAlign = align;
                if (group > 1) {
                    /* 组内选对齐分最高且播放速度最合理的 */
                }
            }
        }

        int[] pick = null;
        for (int[] v : votes) {
            if (pick == null || v[1] > pick[1]) pick = v;
        }
        if (pick == null) return null;

        Result r = new Result();
        r.bpm = pick[0];
        r.conf = Math.max(0.30f, Math.min(0.99f, pick[1] / 220f));
        return r;
    }

    private static boolean sameTempo(int a, int b) {
        if (a <= 0 || b <= 0) return false;
        float x = Math.max(a, b), y = Math.min(a, b);
        float k = x / y;
        if (k < 1.04f) return true;
        for (int m = 2; m <= 4; m++) {
            if (Math.abs(k - m) / m < 0.05f) return true;
        }
        return false;
    }

    /* ================= 解码 ================= */

    static int durationSec(Context ctx, String path, boolean asset) {
        MediaExtractor ex = new MediaExtractor();
        try {
            openSource(ctx, ex, path, asset);
            int track = audioTrack(ex);
            if (track < 0) return 0;
            MediaFormat f = ex.getTrackFormat(track);
            long durUs = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 0;
            return (int) (durUs / 1_000_000L);
        } catch (Exception e) {
            return 0;
        } finally {
            try { ex.release(); } catch (Exception e) { }
        }
    }

    private static void openSource(Context ctx, MediaExtractor ex, String path, boolean asset) throws Exception {
        if (asset) {
            AssetFileDescriptor afd = ctx.getAssets().openFd(path);
            ex.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
        } else {
            ex.setDataSource(path);
        }
    }

    private static int audioTrack(MediaExtractor ex) {
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) return i;
        }
        return -1;
    }

    /** 解出指定区间，下混成单声道 short[] */
    private static short[] decode(Context ctx, String path, boolean asset, int startSec, int durSec) {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec dec = null;
        try {
            openSource(ctx, ex, path, asset);
            int track = audioTrack(ex);
            if (track < 0) return null;
            ex.selectTrack(track);
            MediaFormat fmt = ex.getTrackFormat(track);
            String mime = fmt.getString(MediaFormat.KEY_MIME);

            dec = MediaCodec.createDecoderByType(mime);
            dec.configure(fmt, null, null, 0);
            dec.start();

            ex.seekTo(startSec * 1_000_000L, MediaExtractor.SEEK_TO_NEXT_SYNC);

            ByteArrayOutputStream out = new ByteArrayOutputStream(1024 * 512);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false, outputDone = false;
            long endUs = (startSec + durSec) * 1_000_000L;
            long guard = System.currentTimeMillis() + 20000;

            int ch = fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;

            while (!outputDone) {
                if (System.currentTimeMillis() > guard) break;

                if (!inputDone) {
                    int inI = dec.dequeueInputBuffer(4000);
                    if (inI >= 0) {
                        ByteBuffer buf = dec.getInputBuffer(inI);
                        int size = buf == null ? -1 : ex.readSampleData(buf, 0);
                        if (size < 0) {
                            dec.queueInputBuffer(inI, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            long pts = ex.getSampleTime();
                            dec.queueInputBuffer(inI, 0, size, pts, 0);
                            ex.advance();
                            if (pts > endUs) inputDone = true;
                        }
                    }
                }

                int outI = dec.dequeueOutputBuffer(info, 4000);
                if (outI >= 0) {
                    if (info.size > 0) {
                        ByteBuffer ob = dec.getOutputBuffer(outI);
                        if (ob != null) {
                            ob.position(info.offset);
                            ob.limit(info.offset + info.size);
                            short[] s = new short[info.size / 2];
                            ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s);
                            /* 下混 */
                            if (ch <= 1) {
                                byte[] b = new byte[s.length * 2];
                                for (int i = 0; i < s.length; i++) {
                                    b[i * 2] = (byte) (s[i] & 0xFF);
                                    b[i * 2 + 1] = (byte) ((s[i] >> 8) & 0xFF);
                                }
                                out.write(b, 0, b.length);
                            } else {
                                byte[] b = new byte[s.length / ch * 2];
                                int k = 0;
                                for (int i = 0; i + ch <= s.length; i += ch) {
                                    int sum = 0;
                                    for (int j = 0; j < ch; j++) sum += s[i + j];
                                    short m = (short) (sum / ch);
                                    b[k++] = (byte) (m & 0xFF);
                                    b[k++] = (byte) ((m >> 8) & 0xFF);
                                }
                                out.write(b, 0, k);
                            }
                        }
                    }
                    dec.releaseOutputBuffer(outI, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true;
                } else if (outI == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                }
            }

            byte[] all = out.toByteArray();
            short[] pcm = new short[all.length / 2];
            for (int i = 0; i < pcm.length; i++) {
                pcm[i] = (short) ((all[i * 2] & 0xFF) | (all[i * 2 + 1] << 8));
            }
            return pcm;
        } catch (Exception e) {
            return null;
        } finally {
            try { if (dec != null) { dec.stop(); dec.release(); } } catch (Exception e) { }
            try { ex.release(); } catch (Exception e) { }
        }
    }

    /* ================= 算法 ================= */

    /** 100fps 能量包络：每 10ms 一个 RMS，再 log 压缩 */
    private static float[] envelope(short[] pcm, int sr) {
        int win = Math.max(1, sr / FPS);
        int n = pcm.length / win;
        float[] env = new float[n];
        for (int i = 0; i < n; i++) {
            double sum = 0;
            int base = i * win;
            for (int j = 0; j < win; j++) {
                double v = pcm[base + j] / 32768.0;
                sum += v * v;
            }
            double rms = Math.sqrt(sum / win);
            env[i] = (float) Math.log(1 + 80 * Math.sqrt(rms));
        }
        return env;
    }

    /** @return {bpm, align*100} */
    private static int[] analyzeSegment(float[] raw) {
        int n = raw.length;
        if (n < 400) return null;

        /* 正向差分 + 3 点平滑（抓起音而不是能量本身） */
        float[] d = new float[n];
        for (int i = 1; i < n; i++) d[i] = raw[i] - raw[i - 1];
        float[] s = new float[n];
        for (int i = 1; i < n - 1; i++) s[i] = (d[i - 1] + d[i] + d[i + 1]) / 3f;

        /* 去均值 → 半波整流 → 归一化 */
        double mean = 0;
        for (float v : s) mean += v;
        mean /= n;
        float max = 0.0001f;
        for (int i = 0; i < n; i++) {
            s[i] = (float) Math.max(0, s[i] - mean);
            if (s[i] > max) max = s[i];
        }
        for (int i = 0; i < n; i++) s[i] /= max;

        int lagMin = (int) (0.22f * FPS);
        int lagMax = Math.min(n / 2, (int) (2.2f * FPS));
        if (lagMax <= lagMin + 2) return null;

        /* 自相关 */
        float[] acf = new float[lagMax + 2];
        for (int lag = lagMin; lag <= lagMax; lag++) {
            double sum = 0;
            for (int i = 0; i + lag < n; i++) sum += s[i] * s[i + lag];
            acf[lag] = (float) (sum / (n - lag));
        }

        /* 找局部峰 + 抛物线插值 */
        List<float[]> peaks = new ArrayList<>();   /* {lagF, val} */
        for (int lag = lagMin + 1; lag < lagMax; lag++) {
            if (acf[lag] > acf[lag - 1] && acf[lag] >= acf[lag + 1]) {
                float y0 = acf[lag - 1], y1 = acf[lag], y2 = acf[lag + 1];
                float den = (y0 - 2 * y1 + y2);
                float dl = den != 0 ? 0.5f * (y0 - y2) / den : 0f;
                if (dl > 0.5f) dl = 0.5f;
                if (dl < -0.5f) dl = -0.5f;
                peaks.add(new float[]{lag + dl, y1});
            }
        }
        if (peaks.isEmpty()) return null;

        /* 每个候选算对齐分，取最强 */
        float[] best = null;
        float bestScore = -1;
        for (float[] pk : peaks) {
            float period = pk[0];
            float align = alignOf(s, period);
            float score = align * (0.55f + 0.45f * pk[1] / maxOf(peaks));
            if (score > bestScore) {
                bestScore = score;
                best = new float[]{period, align};
            }
        }
        if (best == null) return null;

        float period = best[0];
        float align = best[1];

        /* 向上探 2/3/4 倍：真值常常是最强峰的一半（半速） */
        for (int mult = 2; mult <= 4; mult++) {
            float target = period / mult;
            if (target < lagMin) break;
            float hit = -1;
            for (float[] pk : peaks) {
                if (Math.abs(pk[0] - target) / target <= 0.06f) {
                    hit = pk[0];
                    break;
                }
            }
            if (hit < 0) continue;
            float a2 = alignOf(s, hit);
            if (a2 >= align * 0.92f) {
                period = hit;
                align = a2;
            }
        }

        int bpm = Math.round(60f * FPS / period);
        if (bpm < 55) bpm *= 2;
        if (bpm > 200) bpm /= 2;
        return new int[]{bpm, Math.round(align * 100)};
    }

    private static float maxOf(List<float[]> peaks) {
        float m = 0.0001f;
        for (float[] p : peaks) if (p[1] > m) m = p[1];
        return m;
    }

    /**
     * 拍点对齐分：相位 + k×周期 现算，绝不逐拍累加（累加会漂）。
     * 返回「拍点处的平均能量 / 全段平均能量」，1.0 表示毫无对齐，>1.5 表示拍点很准。
     */
    private static float alignOf(float[] s, float period) {
        int n = s.length;
        if (period < 1) return 0;
        int steps = Math.round(period * 4);
        if (steps < 4) steps = 4;
        int pb = Math.max(1, Math.round(period));

        double mean = 0;
        for (float v : s) mean += v;
        mean /= n;

        double best = 0;
        for (int ph = 0; ph < pb; ph++) {
            double sum = 0;
            int cnt = 0;
            for (int k = 0; ; k++) {
                int x = Math.round(ph + k * period);
                if (x >= n - 1) break;
                /* 取峰附近 ±1 帧的最大值，容忍抖动 */
                float v = Math.max(s[x], Math.max(s[x - 1 < 0 ? 0 : x - 1], s[x + 1]));
                sum += v;
                cnt++;
            }
            if (cnt > 2) {
                double sc = sum / cnt / Math.max(0.0001, mean);
                if (sc > best) best = sc;
            }
        }
        return (float) best;
    }
}
