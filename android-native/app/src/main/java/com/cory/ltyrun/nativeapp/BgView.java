package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.InputStream;

/**
 * 背景层：季节渐变 + 可选背景图（带模糊与遮罩）。
 *
 * 模糊不靠 RenderScript（已废弃）也不靠 GPU 滤镜：解码时直接把图降到 ~1/8 尺寸，
 * 再让 drawBitmap 以双线性铺满全屏 —— 放大本身就是一次低成本模糊，和网页版 blur(8px) 观感接近。
 * 遮罩是一层白色 alpha，调得越高文字越清楚。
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
    private LinearGradient grad;
    private int gradH = 0;
    private Bitmap img;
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

    /** 切换背景图；index < 0 表示用季节渐变 */
    public void setImageIndex(final int index) {
        if (index < 0) {
            loading = "";
            if (img != null && !img.isRecycled()) img.recycle();   /* 切回渐变时把旧图还掉 */
            img = null;
            invalidate();
            return;
        }
        decodeAsync(IMGS[Math.max(0, Math.min(IMGS.length - 1, index))], true);
    }

    /**
     * 用本地文件做背景（设置页「添加图片」导入的图，已复制进私有目录）。
     * 与 assets 同一套异步解码/降采样管线；文件被清理或解码失败时回落到纯渐变。
     */
    public void setImageFile(final String path) {
        if (path == null || path.length() == 0) {
            loading = "";
            if (img != null && !img.isRecycled()) img.recycle();
            img = null;
            invalidate();
            return;
        }
        decodeAsync(path, false);
    }

    /** source：asset 路径（isAsset=true）或文件系统绝对路径。解码后回调主线程换图。 */
    private void decodeAsync(final String path, final boolean isAsset) {
        if (path.equals(loading)) return;
        loading = path;
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try {
                    BitmapFactory.Options probe = new BitmapFactory.Options();
                    probe.inJustDecodeBounds = true;
                    InputStream i0 = open(path, isAsset);
                    if (i0 != null) {
                        BitmapFactory.decodeStream(i0, null, probe);
                        i0.close();
                    }

                    int target = 150;
                    int sample = 1;
                    if (probe.outWidth > 0) {
                        while (probe.outWidth / (sample * 2) >= target) sample *= 2;
                    } else {
                        /*
                         * 探测失败时 outWidth 是 -1，原来的循环一次都不执行 → inSampleSize=1
                         * 直接按原尺寸解。用户导入 6000×4000 的自定义图就是 6000*4000*2B(RGB_565)
                         * ≈ 46MB，解一张就够把 heap 顶穿。先垫 8 倍降采样，最坏也只有 1/64 的像素。
                         */
                        sample = 8;
                    }

                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = sample;
                    o.inPreferredConfig = Bitmap.Config.RGB_565;
                    InputStream in = open(path, isAsset);
                    if (in != null) {
                        b = BitmapFactory.decodeStream(in, null, o);
                        in.close();
                    }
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
                            if (fb != null && !fb.isRecycled()) fb.recycle();
                            return;
                        }
                        if (img != null && !img.isRecycled()) img.recycle();
                        img = fb;
                        invalidate();
                    }
                });
            }
        }).start();
    }

    private InputStream open(String path, boolean isAsset) throws Exception {
        return isAsset ? getContext().getAssets().open(path)
                : new java.io.FileInputStream(path);
    }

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

        if (img != null && !img.isRecycled()) {
            dst.set(0, 0, w, h);
            c.drawBitmap(img, null, dst, imgP);
            shadeP.setColor(0xFFFFFFFF);
            shadeP.setAlpha((int) (dim / 100f * 255));
            c.drawRect(0, 0, w, h, shadeP);
        }

        android.graphics.RadialGradient sg = new android.graphics.RadialGradient(
                w * 0.18f, -h * 0.10f, Math.max(w, h) * 0.72f,
                spotCols, new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
        spot.setShader(sg);
        c.drawRect(0, 0, w, h * 0.9f, spot);
        spot.setShader(null);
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
