package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;

import java.io.InputStream;

/**
 * 从背景图里提取主题色候选。
 *
 * 算法照搬网页版 v7.js 的 extractColors()：缩到 44×44 → 按色相 15° 分 24 桶 →
 * 每桶累计颜色，按「出现次数 ×（0.5 + 饱和度）」排序 → 取前几个，
 * 再把饱和度和亮度夹到"能当主色用"的区间（s .42~.86 / l .40~.58），
 * 避免选出接近白、接近黑或者灰扑扑的颜色做主题色。
 */
final class ColorPick {

    private ColorPick() { }

    /** path 为 assets 路径或文件绝对路径；解不出就返回空数组 */
    static String[] from(Context ctx, String path, boolean isAsset, int want) {
        Bitmap b = null;
        try {
            b = load(ctx, path, isAsset);
            if (b == null) return new String[0];
            return extract(b, want);
        } catch (OutOfMemoryError e) {
            return new String[0];
        } catch (Exception e) {
            return new String[0];
        } finally {
            if (b != null && !b.isRecycled()) b.recycle();
        }
    }

    private static Bitmap load(Context ctx, String path, boolean isAsset) throws Exception {
        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        InputStream i0 = isAsset ? ctx.getAssets().open(path) : new java.io.FileInputStream(path);
        if (i0 != null) {
            BitmapFactory.decodeStream(i0, null, probe);
            i0.close();
        }
        int sample = 1;
        if (probe.outWidth > 44) {
            while (probe.outWidth / (sample * 2) >= 44) sample *= 2;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        InputStream in = isAsset ? ctx.getAssets().open(path) : new java.io.FileInputStream(path);
        Bitmap raw = null;
        if (in != null) {
            raw = BitmapFactory.decodeStream(in, null, o);
            in.close();
        }
        if (raw == null) return null;
        /* 统一缩到 44×44 再统计，保证每张图的采样权重一致 */
        Bitmap small = Bitmap.createScaledBitmap(raw, 44, 44, true);
        if (small != raw) raw.recycle();
        return small;
    }

    private static String[] extract(Bitmap b, int want) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);

        int[] cnt = new int[24];
        double[] rs = new double[24], gs = new double[24], bs = new double[24], ss = new double[24];

        for (int p : px) {
            int a = (p >>> 24);
            if (a < 140) continue;
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, bl = p & 0xFF;
            float[] hsl = rgb2hsl(r, g, bl);
            float hh = hsl[0], s = hsl[1], l = hsl[2];
            if (l < 0.14f || l > 0.94f) continue;
            if (s < 0.14f) continue;
            int k = Math.round(hh / 15f) % 24;
            if (k < 0) k += 24;
            cnt[k]++;
            rs[k] += r; gs[k] += g; bs[k] += bl; ss[k] += s;
        }

        /* 按「数量 × 饱和度权重」从高到低挑桶 */
        Integer[] order = new Integer[24];
        for (int i = 0; i < 24; i++) order[i] = i;
        final int[] c2 = cnt;
        final double[] s2 = ss;
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
            @Override public int compare(Integer a, Integer b) {
                double va = c2[a] * (0.5 + (c2[a] > 0 ? s2[a] / c2[a] : 0));
                double vb = c2[b] * (0.5 + (c2[b] > 0 ? s2[b] / c2[b] : 0));
                return Double.compare(vb, va);
            }
        });

        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < 24 && out.size() < want; i++) {
            int k = order[i];
            if (cnt[k] < 2) continue;
            int r = (int) (rs[k] / cnt[k]);
            int g = (int) (gs[k] / cnt[k]);
            int bl = (int) (bs[k] / cnt[k]);
            float[] hsl = rgb2hsl(r, g, bl);
            String hex = hex(hsl[0], clamp(hsl[1], 0.42f, 0.86f), clamp(hsl[2], 0.40f, 0.58f));
            if (!out.contains(hex)) out.add(hex);
        }
        return out.toArray(new String[0]);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** 返回 {h:0..360, s:0..1, l:0..1} */
    static float[] rgb2hsl(int r, int g, int b) {
        float rf = r / 255f, gf = g / 255f, bf = b / 255f;
        float mx = Math.max(rf, Math.max(gf, bf));
        float mn = Math.min(rf, Math.min(gf, bf));
        float l = (mx + mn) / 2f;
        float d = mx - mn;
        float hh = 0f, s = 0f;
        if (d > 0.00001f) {
            s = d / (1f - Math.abs(2f * l - 1f));
            if (mx == rf) hh = 60f * (((gf - bf) / d) % 6f);
            else if (mx == gf) hh = 60f * (((bf - rf) / d) + 2f);
            else hh = 60f * (((rf - gf) / d) + 4f);
            if (hh < 0) hh += 360f;
        }
        return new float[]{hh, Math.min(1f, Math.max(0f, s)), l};
    }

    private static String hex(float h, float s, float l) {
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = l - c / 2f;
        float rf, gf, bf;
        if (h < 60) { rf = c; gf = x; bf = 0; }
        else if (h < 120) { rf = x; gf = c; bf = 0; }
        else if (h < 180) { rf = 0; gf = c; bf = x; }
        else if (h < 240) { rf = 0; gf = x; bf = c; }
        else if (h < 300) { rf = x; gf = 0; bf = c; }
        else { rf = c; gf = 0; bf = x; }
        int r = Math.round((rf + m) * 255f);
        int g = Math.round((gf + m) * 255f);
        int b = Math.round((bf + m) * 255f);
        return String.format("#%02X%02X%02X", r, g, b);
    }

    /** 网页版同样的 hexRgb 用途：给需要拆通道的地方用 */
    static int parse(String hex) {
        try {
            return Color.parseColor(hex);
        } catch (Exception e) {
            return 0;
        }
    }
}
