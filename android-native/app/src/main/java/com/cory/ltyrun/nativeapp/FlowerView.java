package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.InputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 花房：逐帧绘制绽放 / 呼吸循环。
 *
 * 网页版靠 img.src 换帧，每帧都要重新解码 + 上传纹理，低端机掉帧严重。
 * 原生这里一直是一次性把 70 帧解成 Bitmap —— 640 素材时是 114MB，换成 1024 素材
 * 就是 280MB，必爆。所以改成「惰性 + LRU」：
 *   只留最近用到的 8 帧（8 × 1024×1024×4 = 32MB），用到哪帧解哪帧，
 *   播放时提前解后面两帧，未命中就用上一次成功绘制的帧顶上，绝不白屏。
 * 这样既拿到了 1024 素材的清晰度，内存反而比原来的 640 全量还小。
 */
public class FlowerView extends View {

    public interface OnReady { void ready(); }

    /** 每季 70 帧：1-50 绽放，51-70 呼吸循环 */
    private static final int FRAME_COUNT = 70;
    /** LRU 上限：8 帧。1024² × 4B = 4MB/帧 → 峰值约 32MB（+ 可能滞留 1 帧 lastShown） */
    private static final int CACHE_MAX = 8;

    /**
     * 同时在解的最大帧数。
     *
     * 动画 30fps + 预取 2 帧，每帧在子线程解一张 4MB 位图。原来是「每帧无脑 new Thread」，
     * 慢机上解码速度跟不上就 30 个/秒往上堆，每个线程手里还攥着一张 1024² 的位图，
     * 峰值内存完全不可控（largeHeap 都兜不住的场景）。这里给并发封顶：
     * 预取超出的直接放弃，下一帧 onDraw 还会再来要，不影响观感。
     * 当前帧 idx == cur 的特权放行 —— 否则静态定格时（只有一次 onDraw）会永远等在 lastShown 上。
     */
    private static final int MAX_DECODING = 3;

    /**
     * 帧缓存。accessOrder=true → 命中即移到队首，队尾真正是「最久没用」的那张。
     * 淘汰时顺手 recycle，避免只丢引用不还内存（Bitmap 的像素在 native 堆上，
     * 光靠 GC 回收不及时，连解十几帧就 OutOfMemory）。
     */
    private final LinkedHashMap<Integer, Bitmap> cache =
            new LinkedHashMap<Integer, Bitmap>(CACHE_MAX, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<Integer, Bitmap> eldest) {
                    if (size() <= CACHE_MAX) return false;
                    Bitmap old = eldest.getValue();
                    /* lastShown 可能正好是被淘汰的那张，它还要用来顶替未命中的帧，不能回收 */
                    if (old != null && old != lastShown && !old.isRecycled()) old.recycle();
                    return true;
                }
            };
    /** 正在子线程解码的帧号，防止同一帧重复起线程 */
    private final Set<Integer> decoding = new HashSet<>();
    /** 解不出来的帧号（缺素材），别反复重试 */
    private final Set<Integer> failed = new HashSet<>();
    /** 上一次成功绘制出来的帧：目标帧还没解好时用它顶上，保证画面不闪不白屏 */
    private Bitmap lastShown;
    private int lastShownIdx = -1;

    private int cur = 0;
    private long last = 0;
    private long t0 = 0;
    private boolean looping = true;
    private boolean halo = true;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 只给「载入中」的占位圆用，绝不与画花本体的 paint 共用（否则 alpha 被污染） */
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private android.graphics.RadialGradient haloShader;
    private android.graphics.RadialGradient shadowShader;
    private int haloW, haloH;
    /* 形状辉光/落影（复刻网页版两层 drop-shadow）：按花 alpha 形状发光，圆形 halo 盖不住花瓣边缘 */
    private Bitmap glowSmall, shadeSmall;   /* 主题色辉光 / 紫色落影，缩小位图放大画 = 低成本模糊 */
    private int glowForFrame = -1;          /* glowSmall 对应的帧号，换帧才重算 */
    private int glowForTheme = -1;          /* 主题色指纹，换季/换色才重染 */

    /** <0 = 按帧动画播；>=0 = 按这个绽放百分比静态定格（网页版就是这么画的） */
    private float progress = -1;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final RectF dst = new RectF();
    /** 辉光/落影单独的目标框（要外扩一点画，不能和花本体共用一个 RectF） */
    private final RectF dstFx = new RectF();
    private String loading = "";
    private OnReady onReady;
    private boolean readyFired = false;
    /** 0 实时渲染 / 1 预渲染（降帧）/ 2 简洁模式（关光晕、静止） */
    private int quality = 0;

    /* 播放节奏：帧 1-50 是绽放（30fps），51-70 是呼吸循环（12fps，无缝） */
    private static final int BLOOM_FRAMES = 50;
    private static final int LOOP_START = 49;   /* 0 基：第 50 帧 */
    private static final int LOOP_FRAME_MS = 83;
    private static final int BLOOM_FRAME_MS = 33;

    public FlowerView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        /* 对齐网页版 filter: saturate(1.22) contrast(1.06) —— 不加这层，玻璃花瓣会发灰 */
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
        cm.setSaturation(1.22f);
        android.graphics.ColorMatrix ct = new android.graphics.ColorMatrix(new float[]{
                1.06f, 0, 0, 0, -7.6f,
                0, 1.06f, 0, 0, -7.6f,
                0, 0, 1.06f, 0, -7.6f,
                0, 0, 0, 1, 0});
        cm.postConcat(ct);
        paint.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
    }

    public void setOnReady(OnReady l) { this.onReady = l; }

    public void setLooping(boolean b) { looping = b; }

    /** 花后面的季节柔光。网页版是 CSS radial-gradient + 呼吸，这里自绘同款。 */
    public void setHalo(boolean b) { halo = b; invalidate(); }

    /**
     * 画面效果三档。网页版是靠关掉极光/粒子/光晕来做省电档，原生这里只有光晕和帧率两件事可省：
     * 预渲染把帧间隔拉长到 1.8 倍（观感只是没那么跟手，看不出掉帧），
     * 简洁模式直接关光晕并定格在当前帧，等于一张静态图。
     */
    public void setQuality(int q) {
        quality = Math.max(0, Math.min(2, q));
        /* 光晕一律留着：玻璃花瓣是半透的，抽掉背后的柔光，花会立刻变灰白，
           比网页版还难看。省电靠「不推进帧 + 光晕不呼吸」，不是靠关光。 */
        halo = true;
        last = 0;
        invalidate();
    }

    public int quality() { return quality; }

    /** 主题色指纹：只有换季/换色才需要丢缓存重染，同一主题下反复调应当零成本 */
    private int themeFp = Integer.MIN_VALUE;

    private static int themeFingerprint() {
        return T.ACC * 31 + T.ACC_D * 17 + T.ACC_INK;
    }

    /** 丢掉所有与主题色有关的派生物（柔光 shader / 形状辉光），不碰帧缓存 */
    private void resetThemeVisuals() {
        haloShader = null;
        shadowShader = null;
        haloW = 0;
        if (glowSmall != null) { glowSmall.recycle(); glowSmall = null; }
        if (shadeSmall != null) { shadeSmall.recycle(); shadeSmall = null; }
        glowForFrame = -1;
        glowForTheme = -1;
    }

    public void refreshTheme() {
        int fp = themeFingerprint();
        if (fp == themeFp) {
            /*
             * 主题没变就直接返回。
             * HomeView.refreshData() 末尾与 GardenView.refreshData() 末尾都无条件调这里，
             * 而 refreshData() 会在每次切页 onShown、每次打卡、每次拖完滑杆时被调到 ——
             * 以前每调一次就 clearFrames(true) 把 8 帧缓存全丢再解一次当前帧，
             * 等于「回首页 = 白丢一次 LRU + 多解一张 1024² 位图」，还和 setProgress()
             * 刚发出的那次解码撞车（同一帧起两个线程、两张 4MB 位图）。
             */
            return;
        }
        themeFp = fp;
        resetThemeVisuals();
        /* 帧像素与主题色无关，但缓存里存的是上一轮解出来的位图，换季/换色后统一丢掉重解；
           keepLastShown = true：保留当前正在显示的那张，避免清缓存瞬间闪一下占位圆 */
        clearFrames(true);
        requestFrame(cur);
        invalidate();
    }

    /**
     * 按绽放百分比定格。网页版是「按天数静态取帧」，0% 是第 1 帧、100% 是第 50 帧，
     * 开满之后进 50-70 的呼吸循环。传 -1 恢复成自己播动画。
     */
    public void setProgress(float pct) {
        progress = pct < 0 ? -1f : Math.max(0, Math.min(100, pct));
        if (progress >= 0) {
            cur = Math.min(BLOOM_FRAMES - 1, Math.round(progress / 100f * (BLOOM_FRAMES - 1)));
            last = 0;
            /* 目标帧没缓存就立刻发解码；解好之前画面继续显示 lastShown */
            requestFrame(cur);
        }
        invalidate();
    }

    public float progress() { return progress; }

    /** 载入某个季节的花（peach / lotus / hibiscus / plum） */
    public void load(final String key) {
        if (key == null || key.equals(loading)) return;
        loading = key;
        cur = 0;
        readyFired = false;
        /* 换季即换主题：在这里就把指纹记下并清掉旧主题的辉光，免得紧接着构造完成后
           refreshData() → refreshTheme() 又把刚发出去的解码请求连缓存一起清掉，
           启动时同一帧解两次（两张 4MB 位图）。 */
        themeFp = themeFingerprint();
        resetThemeVisuals();
        clearFrames(false);
        invalidate();
        requestFrame(progress >= 0 && progress < 100
                ? Math.min(BLOOM_FRAMES - 1, Math.round(progress / 100f * (BLOOM_FRAMES - 1)))
                : 0);
    }

    public void release() {
        loading = "__none__";
        clearFrames(false);
        if (glowSmall != null) { glowSmall.recycle(); glowSmall = null; }
        if (shadeSmall != null) { shadeSmall.recycle(); shadeSmall = null; }
        glowForFrame = -1;
        glowForTheme = -1;
    }

    /**
     * 切页离开时调用：只留「正在显示的那一帧」，其余位图立刻还给系统。
     *
     * 首页与赏花页各持有一个 FlowerView，且两个页面都常驻 MainActivity.pages[]（不销毁），
     * 各自 8 帧 × 4MB = 32MB —— 用户在「首页 ↔ 赏花」来回切过之后，两份缓存同时驻留就是 64MB，
     * 这是本应用内存里最大的一块，也是低端机最容易被系统盯上的地方。
     *
     * 保留 loading（季节 key）与 lastShown，所以回到本页时 onDraw 里的 frame() 未命中会自动
     * 重新发起解码、并继续用 lastShown 顶着画，不会白屏。故意不在这里 requestFrame()：
     * 那样等于一离开就立刻再解一张 4MB，白折腾。
     */
    void trimMemory() {
        if (loading == null || loading.isEmpty() || "__none__".equals(loading)) return;
        clearFrames(lastShown != null && !lastShown.isRecycled());
    }

    /* ================= 惰性帧缓存 ================= */

    /** 取第 idx 帧：命中直接返回；未命中返回 null 并触发后台解码 */
    private Bitmap frame(int idx) {
        if (idx < 0 || idx >= FRAME_COUNT) return null;
        Bitmap b = cache.get(idx);
        if (b == null || b.isRecycled()) {
            cache.remove(idx);
            requestFrame(idx);
            return null;
        }
        return b;
    }

    /** 预取后面的帧：自动播放时提前解，避免每帧都「等解码」 */
    private void prefetch(int idx) {
        for (int i = 1; i <= 2; i++) {
            int n = idx + i;
            if (n >= FRAME_COUNT) n = LOOP_START + (n - FRAME_COUNT);
            requestFrame(n);
        }
    }

    /**
     * 后台解一帧 1024 原图（不做 inSampleSize —— 清晰度就靠它）。
     *
     * 解码在子线程，结果统一 ui.post 回主线程入缓存，避免 onDraw 拿到半成品，
     * 也避免在多线程里改 LinkedHashMap（非线程安全，并发 put 会把链表搞坏）。
     */
    private void requestFrame(final int idx) {
        if (idx < 0 || idx >= FRAME_COUNT) return;
        if (decoding.contains(idx) || failed.contains(idx)) return;
        if (cache.containsKey(idx)) return;
        /* 并发封顶：预取超额的请求直接放弃（下一帧 onDraw 还会再来要），
           当前帧必须让过，否则静态定格时只有一次 onDraw，错过就永远停在 lastShown 上 */
        if (idx != cur && decoding.size() >= MAX_DECODING) return;
        final String key = loading;
        if (key == null || key.isEmpty() || "__none__".equals(key)) return;
        decoding.add(idx);
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                try {
                    String p = "frames/" + key + "_" + String.format("%03d", idx + 1) + ".webp";
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    InputStream in = getContext().getAssets().open(p);
                    b = BitmapFactory.decodeStream(in, null, o);
                    in.close();
                } catch (Exception e) {
                    b = null;
                } catch (OutOfMemoryError e) {
                    b = null;
                }
                final Bitmap fb = b;
                ui.post(new Runnable() {
                    @Override public void run() {
                        decoding.remove(idx);
                        if (fb == null) { failed.add(idx); return; }
                        if (!key.equals(loading)) {                  /* 换季了，丢掉 */
                            if (!fb.isRecycled()) fb.recycle();
                            return;
                        }
                        if (cache.containsKey(idx)) {                /* 已经有别的线程填好 */
                            if (!fb.isRecycled()) fb.recycle();
                            return;
                        }
                        cache.put(idx, fb);
                        if (!readyFired && onReady != null) {
                            readyFired = true;
                            onReady.ready();
                        }
                        invalidate();
                    }
                });
            }
        }).start();
    }

    /**
     * 清空帧缓存。
     * @param keepLastShown true 时保留「正在显示的那张」并放回缓存 —— 换主题色时不清屏不闪；
     *                      release() / load() 传 false，全部回收。
     */
    private void clearFrames(boolean keepLastShown) {
        Bitmap keep = keepLastShown ? lastShown : null;
        int keepIdx = lastShownIdx;
        /*
         * lastShown 可能已经被 LRU 淘汰出 cache（removeEldestEntry 特意跳过了它的 recycle），
         * 这时它只被 lastShown 字段引用着 —— 如果只遍历 cache.values() 回收，
         * 这张 4MB 位图就漏在外面，要等 GC 才还。load()/release() 每次都会走到这里，
         * 换季两次就能漏 8MB。所以先单独处理它。
         */
        if (lastShown != null && lastShown != keep && !lastShown.isRecycled()) lastShown.recycle();
        for (Bitmap b : cache.values()) {
            if (b != null && b != keep && !b.isRecycled()) b.recycle();
        }
        cache.clear();
        decoding.clear();
        failed.clear();
        if (keep == null || keep.isRecycled()) {
            lastShown = null;
            lastShownIdx = -1;
        } else {
            cache.put(keepIdx, keep);
        }
    }

    /**
     * 复刻网页版给花加的两层形状 drop-shadow —— 玻璃花瓣是半透的，圆形 halo 只在花背后
     * 铺一片光，花瓣边缘照样发灰「隐身」；CSS 的 drop-shadow 是按 alpha 形状发光的：
     *   drop-shadow(0 22px 34px rgba(96,72,140,.22))  → 紫色落影，向下偏移
     *   drop-shadow(0 0 30px var(--acc-glow))         → 主题色辉光，中心对齐
     * 做法：当前帧缩到小图 + 染色（alpha 保留），画的时候放大 —— 放大本身就是
     * 双线性模糊，与 BgView 的低成本模糊同款。
     *
     * 小图尺寸/浓度是上一轮踩过的坑：72px 放大 8 倍多 + alpha 0.38，等于给花糊了一层
     * 彩色雾霾，比不加还难看。网页版那个 drop-shadow 是「22px 花上的小半径边缘光」，
     * 所以这里收到 120px（放大倍数 ≈5）并大幅压淡，只在轮廓外留一圈很薄的晕。
     */
    private void ensureGlow(Bitmap frame, int frameIdx) {
        int theme = T.ACC;
        if (glowSmall != null && frameIdx == glowForFrame && theme == glowForTheme) return;
        if (glowSmall != null) { glowSmall.recycle(); glowSmall = null; }
        if (shadeSmall != null) { shadeSmall.recycle(); shadeSmall = null; }
        try {
            int s = 120;
            Bitmap small = Bitmap.createScaledBitmap(frame, s, s, true);
            glowSmall = tint(small, T.ACC & 0xFFFFFF);
            shadeSmall = tint(small, 0xFF60488C & 0xFFFFFF);
            if (small != frame) small.recycle();
            glowForFrame = frameIdx;
            glowForTheme = theme;
        } catch (Exception e) {
            glowSmall = null;
            shadeSmall = null;
        }
    }

    /** RGB 染成纯色、alpha 通道原样保留 —— 得到一张「形状遮罩」小图 */
    private static Bitmap tint(Bitmap src, int rgb) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new android.graphics.ColorMatrixColorFilter(
                new android.graphics.ColorMatrix(new float[]{
                        0, 0, 0, 0, (rgb >> 16) & 0xFF,
                        0, 0, 0, 0, (rgb >> 8) & 0xFF,
                        0, 0, 0, 0, rgb & 0xFF,
                        0, 0, 0, 1, 0})));
        cv.drawBitmap(src, 0, 0, p);
        return out;
    }

    private void drawHalo(Canvas c, int w, int h, long now) {
        float cx = w / 2f, cy = h * 0.44f;
        float r = Math.min(w, h) * 0.62f;
        if (haloShader == null || haloW != w || haloH != h) {
            haloW = w;
            haloH = h;
            /* 网页版 .hf-halo：radial-gradient(acc-d → acc@34% → transparent@68%)，
               整体 opacity:.34 + blur(34px)。之前中心 alpha 0.95 不乘浓度，
               一整片实色圆压在花后面，就是「罩了层膜」的另一半来源 */
            haloShader = new RadialGradient(cx, cy, r,
                    new int[]{T.alpha(T.ACC_D, 0.30f), T.alpha(T.ACC, 0.11f), T.alpha(T.ACC, 0f)},
                    new float[]{0f, 0.40f, 0.72f}, Shader.TileMode.CLAMP);
            /* 花朵脚下的落影：网页版是第一层 drop-shadow(0 22px 34px) */
            shadowShader = new RadialGradient(cx, h * 0.80f, w * 0.40f,
                    new int[]{T.alpha(0xFF60488C, 0.20f), T.alpha(0xFF60488C, 0f)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        }
        /*
         * 三档之间必须能一眼看出差别。
         * 原来三档只差「帧间隔 ×1.8」和 3.5% 的光晕呼吸 —— 而花开到 100% 之前画面本来就是
         * 定格的，帧率差异根本不存在，所以用户实测「三个效果压根没区别」。
         * 现在把差异落在能看见的地方：
         *   0 实时渲染：辉光 + 脚下落影 + 呼吸全开
         *   1 预渲染  ：保留辉光、抽掉落影，呼吸幅度减半周期拉长
         *   2 简洁模式：两层都不画，只留花本体
         */
        float amp = quality == 0 ? 0.055f : (quality == 1 ? 0.022f : 0f);
        float period = quality == 1 ? 3000f : 1500f;
        float pulse = 1f + amp * (float) Math.sin((now - t0) / period);
        c.save();
        c.scale(pulse, pulse, cx, cy);
        haloPaint.setShader(haloShader);
        c.drawCircle(cx, cy, r, haloPaint);
        haloPaint.setShader(null);
        c.restore();

        c.save();
        c.scale(1f, 0.42f);
        haloPaint.setShader(shadowShader);
        c.drawCircle(cx, h * 0.80f / 0.42f, w * 0.40f, haloPaint);
        haloPaint.setShader(null);
        c.restore();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        long now = System.currentTimeMillis();
        if (t0 == 0) t0 = now;

        if (halo) drawHalo(c, w, h, now);

        if (last == 0) last = now;
        boolean auto;
        if (progress >= 0 && progress < 100) {
            /* 定格：按百分比取帧，不推进 */
            cur = Math.min(BLOOM_FRAMES - 1, Math.round(progress / 100f * (BLOOM_FRAMES - 1)));
            auto = false;
        } else {
            /* 未设进度，或已开满 → 呼吸循环 */
            if (progress >= 100 && cur < LOOP_START) cur = LOOP_START;
            int step = cur < BLOOM_FRAMES ? BLOOM_FRAME_MS : LOOP_FRAME_MS;
            if (quality == 1) step = Math.round(step * 1.8f);   /* 预渲染：降帧 */
            if (quality == 2) {
                auto = false;                                   /* 简洁模式：定格不动 */
            } else {
                if (now - last >= step) {
                    last = now;
                    cur++;
                    if (cur >= FRAME_COUNT) cur = LOOP_START;
                }
                auto = true;
            }
        }

        /* 目标帧优先；还没解好就用上一次成功绘制的帧顶着，画面不会白也不会闪 */
        Bitmap b = frame(cur);
        if (b != null) {
            lastShown = b;
            lastShownIdx = cur;
        } else if (lastShown != null && !lastShown.isRecycled()) {
            b = lastShown;
        } else {
            /* 真的第一帧都还没解出来：画一个很淡的圆，避免整块空白。
               ⚠ 这里绝对不能用 paint —— Paint.setColor() 会顺手把 alpha 一起改掉，
               占位圆用的 0.22 会让后面画花本体的 paint 永远停在 alpha=56，
               整朵花变成 22% 透明压在浅色背景上，看上去就是「糊成一团 / 罩了层雾」。
               实测 paint.getAlpha()=56 就是「花看不清」的真正根因。 */
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(2f);
            ringPaint.setColor(T.alpha(T.ACC, 0.22f));
            float r = Math.min(w, h) * 0.32f;
            c.drawCircle(w / 2f, h / 2f, r, ringPaint);
            if (halo) postInvalidateDelayed(90);
            return;
        }

        /* 播放/预取：提前把后面两帧解出来，避免换帧时「等」出现卡顿 */
        if (auto) prefetch(cur);

        /* 等比铺满中心方框，留出呼吸边距 */
        float side = Math.min(w, h) * 0.92f;
        float bw = b.getWidth(), bh = b.getHeight();
        float scale = Math.min(side / bw, side / bh);
        float dw = bw * scale, dh = bh * scale;
        float left = (w - dw) / 2f;
        float top = (h - dh) / 2f;
        dst.set(left, top, left + dw, top + dh);

        /*
         * 两层形状 drop-shadow（网页版同款）：先画落影和辉光，再画花本体压在上面。
         *
         * 原来两层都是「同尺寸 + 0.16/0.18 浓度」，实机上就是沿花瓣一圈几乎看不见的
         * 细晕 —— 用户连着两次说「三个效果压根没区别」，根因就在这里：
         * 静帧里唯一的差别被压到了噪声级别。现在把实时档的辉光外扩 6%、浓度提到
         * 0.34，落影下移 20dp、外扩 3%、浓度 0.30，让「有光有影」和「只有花」一眼能分。
         * 预渲染仍是一层薄辉光（0.18），简洁（quality==2）两层都不画。
         */
        if (quality < 2) ensureGlow(b, lastShownIdx);
        if (quality < 2 && glowSmall != null) {
            if (quality == 0) {
                float gx = dw * 0.06f, gy = dh * 0.06f;
                dstFx.set(left - gx, top - gy, left + dw + gx, top + dh + gy);
                glowPaint.setAlpha((int) (255 * 0.34f));
                c.drawBitmap(glowSmall, null, dstFx, glowPaint);
            } else {
                glowPaint.setAlpha((int) (255 * 0.18f));
                c.drawBitmap(glowSmall, null, dst, glowPaint);
            }
        }
        if (quality == 0 && shadeSmall != null) {
            float sx = dw * 0.03f, sy = U.dp(20);
            dstFx.set(left - sx, top + sy, left + dw + sx, top + dh + sy);
            glowPaint.setAlpha((int) (255 * 0.30f));
            c.drawBitmap(shadeSmall, null, dstFx, glowPaint);
            glowPaint.setAlpha(255);
        }

        /* 网页版 saturate(1.22) contrast(1.06)：用颜色滤镜补一点饱和度 */
        c.drawBitmap(b, null, dst, paint);

        if (auto) postInvalidateDelayed(cur < BLOOM_FRAMES ? BLOOM_FRAME_MS : LOOP_FRAME_MS);
    }

    public int currentFrame() { return cur; }
}
