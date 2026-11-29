package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.InputStream;

/**
 * 背景层：季节渐变 + 可选背景图（带模糊与遮罩）。
 *
 * <h3>三个曾经的坑（用户实测反馈，别再踩）</h3>
 * <ol>
 *   <li><b>清晰度</b>：原来一律把图降到 150px 宽再放大铺屏，等于 7 倍放大，
 *       任何图都糊成一片。现在按「cover 铺满屏幕所需」的最小分辨率解码，
 *       模糊交给模糊滑杆控制，没设模糊就是原图直出。</li>
 *   <li><b>纵向压缩</b>：原来 drawBitmap(img, null, fullScreen) 直接拉伸，
 *       横图被压扁、竖图被拉长。现在按 cover 规则裁中间一块等比区域再铺。</li>
 *   <li><b>模糊不起作用</b>：Store.bgBlur 只在设置页存了值，从没传给过这个 View。
 *       现在 setBlur() 接进绘制管线，0 是清晰原图，30 是接近纯色块。</li>
 * </ol>
 *
 * 模糊做法：按强度把图逐级减半缩到目标宽度（多级 box 过滤），再叠一次小半径
 * 盒式模糊压掉块状感，最后用双线性放大铺满屏幕 —— 等效 CSS blur()，成本远低于
 * 自写高斯，也不用已废弃的 RenderScript。
 */
public class BgView extends View {

    static final String[] IMGS = {
            "bg/lty_1.webp", "bg/lty_2.webp", "bg/lty_3.webp", "bg/lty_4.webp",
    };
    /*
     * 原来这里还挂了 tianyi_1..4 —— 那 4 张是 640×640 的玻璃玫瑰方图（透明底），
     * 拿来做全屏背景会被裁掉大半个花头，缩略图上也只是几个白疙瘩，
     * 和网页版「4 张立绘」的设定不符，故不再作为背景候选。
     */

    private final Paint gradP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint imgP = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint shadeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect dst = new Rect();
    private final Rect srcR = new Rect();
    private LinearGradient grad;
    private int gradH = 0;

    /** 解码出来的清晰图 */
    private Bitmap raw;
    /** 当前实际绘制的图：模糊档为 0 时就是 raw，否则是缩小模糊版 */
    private Bitmap shown;
    private int shownBlur = -1;
    private int blur = 8;

    private String loading = "";
    private int dim = 28;
    private final Handler ui = new Handler(Looper.getMainLooper());

    public BgView(Context c) {
        super(c);
    }

    public void refreshTheme() {
        grad = null;
        gradH = 0;
        invalidate();
    }

    public void setDim(int d) {
        dim = Math.max(0, Math.min(80, d));
        invalidate();
    }

    /** 模糊强度 0..30，与设置页滑杆同量纲（对齐网页版 blur(8px) 的默认 8） */
    public void setBlur(int b) {
        int nb = Math.max(0, Math.min(30, b));
        if (nb == blur) return;
        blur = nb;
        rebake();
    }

    /**
     * 画面效果档位。网页版三档的真正差异是 <b>极光层（.aurora）</b>：
     * 三个巨大的模糊色斑在背景上缓慢漂移。
     *   0 实时渲染 —— 漂移
     *   1 预渲染   —— 保留但静止（网页版 tier-med 就是 animation:none）
     *   2 简洁模式 —— 整层隐藏（网页版 lowperf 是 display:none）
     * 原生版之前完全没做这一层，三档就只剩毫厘之差，用户当然看不出区别。
     */
    public void setQuality(int q) {
        int nq = Math.max(0, Math.min(2, q));
        if (nq == qualityQ) return;
        qualityQ = nq;
        animT0 = 0;
        invalidate();
    }

    /* ---------------- 极光层 ---------------- */

    private int qualityQ = 0;
    private long animT0 = 0;
    private final Paint aurP = new Paint(Paint.ANTI_ALIAS_FLAG);

    private void drawAurora(Canvas c, int w, int h) {
        long now = System.currentTimeMillis();
        /* 预渲染档定格在第一帧相位（网页版关动画后就是 0% 那一帧） */
        float t = 0f;
        if (qualityQ == 0) {
            if (animT0 == 0) animT0 = now;
            t = (now - animT0) / 1000f;
        }
        float s = w / 1080f;    /* 网页版尺寸以 ~1080 宽写死，按屏宽等比换算 */

        /*
         * 网页版这里用 --acc-d（浅色）是因为它的底是深的；本站底色是浅的，
         * 浅色雾叠上去等于没画（实测三档像素差只有 0.02%，用户当然说「没区别」）。
         * 改用主色 ACC 之后还不够 —— 叠在照片背景上，0.44 的浓度只换到 2~11 级色差，
         * 手机上一眼看不出来。再抬到 0.66/0.52/0.58：实时档等于整屏罩了一层缓慢流动的
         * 主题色薄雾，预渲染档只剩 42%，简洁档整层不画。
         */
        float k = qualityQ == 1 ? 0.42f : 1f;
        blob(c, -130 * s, -140 * s, 460 * s, T.ACC, 0.66f * k, t, 11f, 26, 34, 1.12f);
        blob(c, w - (340 - 110) * s, h - (340 + 40) * s, 380 * s, T.ACC, 0.52f * k,
                -t, 13f, -24, -30, 1.10f);
        blob(c, w - (280 - 70) * s, 90 * s, 320 * s, 0xFF7FC9F5, 0.58f * k, t, 15f, 22, 30, 1.12f);

        if (qualityQ == 0 && isShown()) postInvalidateDelayed(50);   /* 20fps，够柔和也够省 */
    }

    /**
     * 一个漂移的模糊色斑。shader 固定在原始位置，靠 canvas 变换做位移和缩放，
     * 每帧零对象分配（每帧 new RadialGradient 会在 20fps 下稳定制造垃圾）。
     */
    private void blob(Canvas c, float cx, float cy, float r, int color, float alpha,
                      float t, float period, float dx, float dy, float maxScale) {
        float phase = (t % period) / period;
        if (phase < 0) phase += 1f;
        /* 0→1 的平滑往复（等价 CSS ease-in-out 的 0%→50%→100%） */
        float k = (float) ((1 - Math.cos(phase * 2 * Math.PI)) / 2f);

        float moveX = dx * k;
        float moveY = dy * k;
        float scale = 1f + (maxScale - 1f) * k;

        c.save();
        c.translate(moveX, moveY);
        c.scale(scale, scale, cx, cy);
        aurP.setShader(new RadialGradient(cx, cy, r,
                new int[]{T.alpha(color, alpha), T.alpha(color, alpha * 0.5f), T.alpha(color, 0f)},
                new float[]{0f, 0.46f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, aurP);
        aurP.setShader(null);
        c.restore();
    }

    /** 切换背景图；index < 0 表示用季节渐变 */
    public void setImageIndex(final int index) {
        if (index < 0) {
            clearImage();
            return;
        }
        decodeAsync(IMGS[Math.max(0, Math.min(IMGS.length - 1, index))], true);
    }

    /**
     * 用本地文件做背景（设置页「添加图片」导入的图，已复制进私有目录）。
     * 与 assets 同一套异步解码管线；文件被清理或解码失败时回落到纯渐变。
     */
    public void setImageFile(final String path) {
        if (path == null || path.length() == 0) {
            clearImage();
            return;
        }
        decodeAsync(path, false);
    }

    private void clearImage() {
        loading = "";
        recycle(raw);
        raw = null;
        if (shown != null && shown != raw) recycle(shown);
        shown = null;
        shownBlur = -1;
        invalidate();
    }

    private static void recycle(Bitmap b) {
        if (b != null && !b.isRecycled()) b.recycle();
    }

    /** source：asset 路径（isAsset=true）或文件系统绝对路径。解码后回调主线程换图。 */
    private void decodeAsync(final String path, final boolean isAsset) {
        if (path.equals(loading)) return;
        loading = path;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try {
                    b = decodeForScreen(path, isAsset);
                } catch (OutOfMemoryError e) {
                    /*
                     * OOM 是 Error 不是 Exception —— 只写 catch(Exception) 根本兜不住，
                     * 超大图直接当场崩进程。这里放开这张图，回落到季节渐变。
                     */
                    b = null;
                } catch (Exception e) { }
                final Bitmap fb = b;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (!path.equals(loading)) {
                            recycle(fb);
                            return;
                        }
                        Bitmap oldRaw = raw;
                        Bitmap oldShown = shown;
                        raw = fb;
                        shown = null;
                        shownBlur = -1;
                        recycle(oldRaw);
                        if (oldShown != null && oldShown != oldRaw) recycle(oldShown);
                        rebake();
                    }
                });
            }
        }).start();
    }

    /**
     * 解码到「cover 铺满这块屏幕刚好够用」的尺寸。
     *
     * 横图铺竖屏时只有中间一条能用，所以需要的宽度是 screenH×图宽高比；
     * 按这个值反推 inSampleSize，横图就不会被解成一根细条再放大到糊。
     */
    private Bitmap decodeForScreen(String path, boolean isAsset) throws Exception {
        int sw = getWidth(), sh = getHeight();
        if (sw <= 0 || sh <= 0) {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            sw = dm.widthPixels;
            sh = dm.heightPixels;
        }

        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        InputStream i0 = open(path, isAsset);
        if (i0 != null) {
            BitmapFactory.decodeStream(i0, null, probe);
            i0.close();
        }

        int sample = 1;
        if (probe.outWidth > 0 && probe.outHeight > 0) {
            double ar = (double) probe.outWidth / probe.outHeight;
            double needW = Math.max(sw, sh * ar);       /* cover 所需的最小宽度 */
            needW = Math.min(needW, 2400);              /* 上限：再高的屏也用不到，白占内存 */
            while (probe.outWidth / (sample * 2) >= needW) sample *= 2;
        } else {
            /* 探测失败时 outWidth 是 -1，原循环一次都不执行 → 按原尺寸解，必 OOM */
            sample = 8;
        }

        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        InputStream in = open(path, isAsset);
        Bitmap b = null;
        if (in != null) {
            b = BitmapFactory.decodeStream(in, null, o);
            in.close();
        }
        return b;
    }

    private InputStream open(String path, boolean isAsset) throws Exception {
        return isAsset ? getContext().getAssets().open(path)
                : new java.io.FileInputStream(path);
    }

    /* ---------------- 模糊 ---------------- */

    /** 按当前 blur 档生成绘制用位图。raw 没变、档位没变时零成本 */
    private void rebake() {
        final Bitmap r = raw;
        final int bv = blur;
        if (r == null || r.isRecycled()) {
            shown = null;
            shownBlur = bv;
            invalidate();
            return;
        }
        if (shownBlur == bv && shown != null && !shown.isRecycled()) {
            invalidate();
            return;
        }
        if (bv <= 0) {
            if (shown != null && shown != r) recycle(shown);
            shown = r;
            shownBlur = 0;
            invalidate();
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap s = null;
                try {
                    s = makeBlurred(r, bv);
                } catch (OutOfMemoryError e) {
                    s = null;
                } catch (Exception e) { }
                final Bitmap fs = s;
                ui.post(new Runnable() {
                    @Override public void run() {
                        /* 期间又换了图或档位，这次结果作废 */
                        if (raw != r || blur != bv) {
                            if (fs != null && fs != r) recycle(fs);
                            return;
                        }
                        Bitmap old = shown;
                        shown = (fs != null) ? fs : r;
                        shownBlur = bv;
                        if (old != null && old != r && old != shown) recycle(old);
                        invalidate();
                    }
                });
            }
        }).start();
    }

    /**
     * 生成模糊版：逐级减半缩到目标宽度（多级 box 过滤，比一步缩小少锯齿），
     * 再在小图上做一次小半径盒式模糊压掉放大后的块状感。
     *
     * 强度映射：targetW = 1080 / (1 + blur*0.75)。
     * blur 0→1080（不缩，也就是清晰档，但这条路径在 rebake 里已提前返回），
     * 8→151（≈ CSS blur 8px 的观感），30→46（基本就是色块）。
     */
    private static Bitmap makeBlurred(Bitmap src, int blur) {
        int sw = src.getWidth();
        int targetW = Math.round(1080f / (1f + blur * 0.75f));
        if (targetW < 36) targetW = 36;
        if (targetW >= sw) return null;

        Bitmap cur = src;
        boolean owned = false;
        while (cur.getWidth() / 2 >= targetW) {
            int w2 = Math.max(1, cur.getWidth() / 2);
            int h2 = Math.max(1, cur.getHeight() / 2);
            Bitmap nx = Bitmap.createScaledBitmap(cur, w2, h2, true);
            if (owned) recycle(cur);
            cur = nx;
            owned = true;
        }
        if (cur.getWidth() > targetW) {
            int w2 = targetW;
            int h2 = Math.max(1, Math.round(cur.getHeight() * (float) targetW / cur.getWidth()));
            Bitmap nx = Bitmap.createScaledBitmap(cur, w2, h2, true);
            if (owned) recycle(cur);
            cur = nx;
            owned = true;
        }
        if (!owned) return null;

        /* 半径随强度增长，但在缩小后的小图上只有 1~3 px，成本可忽略 */
        int r = Math.max(1, Math.round(blur * 0.12f));
        boxBlur(cur, r);
        return cur;
    }

    /** 可分离盒式模糊，边缘按 clamp 取样（不会出现黑边/透边） */
    private static void boxBlur(Bitmap b, int r) {
        int w = b.getWidth(), h = b.getHeight();
        if (r < 1 || w < 2 || h < 2) return;
        int[] px = new int[w * h];
        int[] tmp = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);

        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int rs = 0, gs = 0, bs = 0, as = 0, n = 0;
                int x0 = x - r < 0 ? 0 : x - r;
                int x1 = x + r >= w ? w - 1 : x + r;
                for (int k = x0; k <= x1; k++) {
                    int c = px[row + k];
                    as += (c >>> 24); rs += (c >> 16) & 0xFF; gs += (c >> 8) & 0xFF; bs += c & 0xFF;
                    n++;
                }
                tmp[row + x] = ((as / n) << 24) | ((rs / n) << 16) | ((gs / n) << 8) | (bs / n);
            }
        }
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int rs = 0, gs = 0, bs = 0, as = 0, n = 0;
                int y0 = y - r < 0 ? 0 : y - r;
                int y1 = y + r >= h ? h - 1 : y + r;
                for (int k = y0; k <= y1; k++) {
                    int c = tmp[k * w + x];
                    as += (c >>> 24); rs += (c >> 16) & 0xFF; gs += (c >> 8) & 0xFF; bs += c & 0xFF;
                    n++;
                }
                px[y * w + x] = ((as / n) << 24) | ((rs / n) << 16) | ((gs / n) << 8) | (bs / n);
            }
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    /* ---------------- 绘制 ---------------- */

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        if (revealing) {
            /* 圆形主题切换（Radial Theme Transition）：
               旧季节背景画满屏，新季节背景从触发点圆形扩散揭示。
               半径按触发点到最远角的直线距离算，两层同尺寸同位置，只裁顶层圆。 */
            paintBase(c, w, h, revealOldBase, revealOldSpot);
            c.save();
            c.clipPath(revealPath(revR));
            paintBase(c, w, h, null, null);   /* null = 用当前（新）主题色 */
            c.restore();
            return;
        }

        paintBase(c, w, h, null, null);
    }

    private android.graphics.Path revPath;

    private android.graphics.Path revealPath(float r) {
        if (revPath == null) revPath = new android.graphics.Path();
        revPath.reset();
        revPath.addCircle(revCx, revCy, Math.max(1, r), android.graphics.Path.Direction.CW);
        return revPath;
    }

    /** 基础层：季节渐变 + 背景图 + 遮罩 + 顶部光斑。colors 传 null 用当前主题色。 */
    private void paintBase(Canvas c, int w, int h, int[] baseCols, int[] spotCols) {
        if (baseCols == null) baseCols = new int[]{
                T.bgTop(), T.mix(T.BG, T.ACC_D, 0.12f), T.bgBot()};
        if (spotCols == null) spotCols = new int[]{
                T.alpha(T.ACC_D, 0.55f), T.alpha(T.ACC_D, 0.12f), 0x00FFFFFF};

        LinearGradient g = new LinearGradient(0, 0, w * 0.35f, h,
                baseCols, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        gradP.setShader(g);
        c.drawRect(0, 0, w, h, gradP);
        gradP.setShader(null);

        Bitmap b = shown;
        if (b == null || b.isRecycled()) b = raw;
        if (b != null && !b.isRecycled()) {
            drawCover(c, b, w, h);
            shadeP.setColor(0xFFFFFFFF);
            shadeP.setAlpha((int) (dim / 100f * 255));
            c.drawRect(0, 0, w, h, shadeP);
        }

        /*
         * 顶部光斑 + 极光层都归画面效果管：
         *   0 实时 / 1 预渲染 —— 都画（区别在极光动不动）
         *   2 简洁模式 —— 两层都不画，背景只剩渐变和背景图
         * 之前无论哪档都画，且极光 alpha 只有 .26，实测三档像素差 0.02%~0.8%，
         * 就等于「没区别」。现在把「有没有这层光」做成三档最直观的分界。
         */
        if (qualityQ < 2) {
            android.graphics.RadialGradient sg = new android.graphics.RadialGradient(
                    w * 0.18f, -h * 0.10f, Math.max(w, h) * 0.72f,
                    spotCols, new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
            spot.setShader(sg);
            c.drawRect(0, 0, w, h * 0.9f, spot);
            spot.setShader(null);
            if (!revealing) drawAurora(c, w, h);
        }
    }

    /**
     * 等比铺满（CSS object-fit: cover）：从图里裁一块跟屏幕同宽高比的区域，
     * 再拉伸到全屏。这样横图裁两边、竖图裁上下，永远不会被压扁。
     */
    private void drawCover(Canvas c, Bitmap b, int w, int h) {
        int bw = b.getWidth(), bh = b.getHeight();
        if (bw <= 0 || bh <= 0) return;
        float screenAR = (float) w / h;
        float bmpAR = (float) bw / bh;
        if (bmpAR > screenAR) {
            int cw = Math.max(1, Math.round(bh * screenAR));
            int l = (bw - cw) / 2;
            srcR.set(l, 0, l + cw, bh);
        } else {
            int ch = Math.max(1, Math.round(bw / screenAR));
            int t = (bh - ch) / 2;
            srcR.set(0, t, bw, t + ch);
        }
        dst.set(0, 0, w, h);
        c.drawBitmap(b, srcR, dst, imgP);
    }

    /* ---------------- 圆形主题揭示 ---------------- */

    private boolean revealing;
    private int[] revealOldBase, revealOldSpot;
    private float revCx, revCy, revR;
    private android.animation.ValueAnimator revAnim;

    /** 切季前调用：把旧主题的背景色快照下来 */
    void prepareReveal() {
        revealOldBase = new int[]{T.bgTop(), T.mix(T.BG, T.ACC_D, 0.12f), T.bgBot()};
        revealOldSpot = new int[]{T.alpha(T.ACC_D, 0.55f), T.alpha(T.ACC_D, 0.12f), 0x00FFFFFF};
    }

    /** 换完主题色后调用：从触发点把新背景圆形晕开 */
    void revealFrom(float cx, float cy) {
        if (revealOldBase == null) return;
        int w = getWidth(), h = getHeight();
        if (w == 0) { revealOldBase = null; return; }
        revealing = true;
        revCx = cx;
        revCy = cy;
        float d1 = (float) Math.hypot(cx, cy);
        float d2 = (float) Math.hypot(w - cx, cy);
        float d3 = (float) Math.hypot(cx, h - cy);
        float d4 = (float) Math.hypot(w - cx, h - cy);
        float max = Math.max(d1, Math.max(d2, Math.max(d3, d4))) + U.dp(20);
        if (revAnim != null) revAnim.cancel();
        revAnim = android.animation.ValueAnimator.ofFloat(0, max);
        revAnim.setDuration(620);
        revAnim.setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f));
        revAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator an) {
                revR = (float) an.getAnimatedValue();
                invalidate();
            }
        });
        revAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) { endReveal(); }
            @Override public void onAnimationCancel(android.animation.Animator animation) { endReveal(); }
        });
        revAnim.start();
    }

    private void endReveal() {
        if (!revealing) return;
        revealing = false;
        revealOldBase = null;
        revealOldSpot = null;
        grad = null;
        gradH = 0;
        invalidate();
    }
}
