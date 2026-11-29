package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * UI 组件库。
 *
 * 网页版是「白玻璃卡 + 28px 圆角 + 紫灰软阴影 + 白色内高光边」。
 * 原生用 GradientDrawable 圆角 + elevation 真实阴影（API28 起可自定义阴影色）+ 1px 白描边复刻。
 * 阴影色不取黑而取紫灰 0x40724872 —— 浅底上黑阴影会显脏，这是网页版 --sh 的做法。
 */
final class U {

    private static Context ctx;
    private static float den = 2f;

    /**
     * 网页标题是 font-weight:800，原生默认 bold 只有 700 —— 差这一档，观感就从
     * 「杂志标题」掉到「系统设置项」。API 28+ 直接要 800 字重，低版本退回 black 家族。
     */
    private static Typeface tf(int w) {
        /* 不用 Typeface.create(String,int,boolean)——那是 API 28 才有的重载，
           编译目标低于它时不可见。直接用系统内置家族取同一档字重。 */
        try {
            if (w >= 800) return Typeface.create("sans-serif-black", Typeface.NORMAL);
            if (w >= 700) return Typeface.create("sans-serif", Typeface.BOLD);
            if (w >= 600) return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        } catch (Throwable ignored) { }
        return Typeface.DEFAULT;
    }

    static final Typeface TF800 = tf(800);
    static final Typeface TF700 = tf(700);
    static final Typeface TF600 = tf(600);

    static void init(Context c) {
        ctx = c.getApplicationContext();
        den = c.getResources().getDisplayMetrics().density;
    }

    static Context ctx() { return ctx; }

    static int dp(float v) { return (int) (v * den + 0.5f); }

    /* ---------------- 形状 ---------------- */

    static GradientDrawable shape(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** 白玻璃卡：竖向微渐变（上亮下柔）+ 1px 白色内高光边（网页版 --bd） */
    static GradientDrawable glass(float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xEBFFFFFF, 0xC6FFFFFF});
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(0.8f), T.BD_W);
        return g;
    }

    static GradientDrawable glass(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(0.8f), T.BD_W);
        return g;
    }

    /** 带季节色的玻璃（首页花卡、运动环卡这类主角卡） */
    static GradientDrawable glassTint(float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xF2FFFFFF, T.mix(0xE8FFFFFF, T.ACC_D, 0.16f)});
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(0.8f), T.BD_W);
        return g;
    }

    /** 竖向渐变（顶 → 底） */
    static GradientDrawable vgrad(int top, int bot, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bot});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** 主色按钮：主色 → 深一档，带同色投影 */
    static GradientDrawable accBtn(int acc, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{T.mix(acc, 0xFFFFFFFF, 0.14f), acc, T.mix(acc, 0xFF000000, 0.10f)});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** 软阴影。浅底上阴影要「软而大」，不能黑。 */
    static void shadow(View v, float elevDp) {
        shadow(v, elevDp, 0x55724872);
    }

    static void shadow(View v, float elevDp, int color) {
        v.setElevation(dp(elevDp));
        if (Build.VERSION.SDK_INT >= 28) {
            v.setOutlineAmbientShadowColor(color);
            v.setOutlineSpotShadowColor(color);
        }
    }

    /** 主色光晕投影（用于开始按钮、当前花） */
    static void glow(View v, float elevDp) {
        shadow(v, elevDp, T.alpha(T.ACC, 0.55f));
    }

    /* ---------------- 文本 ---------------- */

    /**
     * 浮在背景图上的文字：补一层白色柔光。
     *
     * 背景换成自定义图片后（尤其是花图、立绘），浅灰的次要文字会直接糊进花纹里 ——
     * 用户反馈的「有文字看不清」就是这类位置。白色柔光相当于给文字描了一层光边，
     * 深色文字在任何明暗的背景上都能读出来；实心卡片里的文字不需要。
     */
    static void readable(TextView t) {
        t.setShadowLayer(dp(5), 0, dp(1), 0xE6FFFFFF);
    }

    static TextView tv(String text, float sp, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(TF800);
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView title(String text) {
        TextView t = tv(text, 21, T.TX, true);
        t.setLetterSpacing(0.01f);
        return t;
    }

    static TextView sub(String text) {
        TextView t = tv(text, 10.5f, T.TX3, false);
        t.setPadding(0, dp(4), 0, 0);
        t.setLineSpacing(dp(3), 1f);
        return t;
    }

    static TextView section(String text) {
        TextView t = tv(text, 10.5f, T.TX3, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    /** 所有数字统一用这个：等宽 + 紧字距，读数不跳动 */
    static TextView num(String text, float sp, int color, boolean bold) {
        TextView t = tv(text, sp, color, bold);
        t.setTypeface(bold ? TF800 : TF600);
        t.setLetterSpacing(-0.01f);
        try { t.setFontFeatureSettings("tnum"); } catch (Throwable ignored) { }
        return t;
    }

    /** 药丸标签（季节 pill、badge） */
    static TextView pill(String text, float sp, int fg, int bg) {
        TextView t = tv(text, sp, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(shape(bg, 11));
        t.setPadding(dp(11), dp(7), dp(11), dp(7));
        return t;
    }

    /** 描边小标签 */
    static TextView chip(String text, float sp, int fg, int bg, int stroke) {
        TextView t = tv(text, sp, fg, true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = shape(bg, 9);
        g.setStroke(dp(1), stroke);
        t.setBackground(g);
        t.setPadding(dp(8), dp(3), dp(8), dp(3));
        return t;
    }

    static TextView button(String text, float sp, int fg, GradientDrawable bg) {
        TextView t = tv(text, sp, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(bg);
        return t;
    }

    static LinearLayout row() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout col() {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static View hline() {
        View v = new View(ctx);
        v.setBackgroundColor(T.BD);
        return v;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams lpw(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    /**
     * 横向弹簧：宽度按权重撑开，<b>高度必须给死值</b>。
     *
     * 裸 View 的 WRAP_CONTENT 在 AT_MOST 约束下会被 getDefaultSize 直接当成「占满可用高度」，
     * 一个 1px 的分隔弹簧能把整张面板顶到 1900px 高（心率面板就栽在这上面）。
     */
    static LinearLayout.LayoutParams spring() {
        return new LinearLayout.LayoutParams(0, dp(1), 1f);
    }

    static LinearLayout.LayoutParams matchH() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /* ================= 自绘小三角 ================= */

    /**
     * 下拉/展开的小三角。
     *
     * 原来直接写字形「▾」(U+25BE)，在部分机器上会退化成逗号甚至方框 ——
     * 系统 sans-serif 并不保证收录这个几何形状字符。自己画一条路径最稳。
     */
    static class Caret extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private int color = 0xFFE4711F;

        Caret(Context c) {
            super(c);
            setWillNotDraw(false);
        }

        Caret color(int c) {
            color = c;
            invalidate();
            return this;
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(9), dp(6));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float inset = w * 0.08f;
            path.reset();
            path.moveTo(inset, h * 0.16f);
            path.lineTo(w - inset, h * 0.16f);
            path.lineTo(w * 0.5f, h * 0.94f);
            path.close();
            p.setColor(color);
            c.drawPath(path, p);
        }
    }

    /* ================= 自绘滑块 ================= */

    /** 网页版 .mc-range / .vs-sl / .bl-sl 的原生版：无系统 SeekBar 的土味 */
    static class Slider extends View {
        interface OnChange { void onChange(int v, boolean fromUser); }

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF track = new RectF();
        private final RectF fill = new RectF();
        int min = 60, max = 220, step = 1, val = 160;
        int accent = 0xFFE4711F;
        OnChange cb;
        private boolean drag;

        Slider(Context c) {
            super(c);
            setWillNotDraw(false);
            setFocusable(true);
        }

        void set(int min, int max, int step, int val) {
            this.min = min;
            this.max = max;
            this.step = Math.max(1, step);
            this.val = val;
            invalidate();
        }

        void setVal(int v) {
            val = clamp(v);
            invalidate();
        }

        int val() { return val; }

        void setAccent(int c) {
            accent = c;
            invalidate();
        }

        private int clamp(int v) {
            v = Math.max(min, Math.min(max, v));
            if (step > 1) v = min + Math.round((v - min) * 1f / step) * step;
            return Math.max(min, Math.min(max, v));
        }

        @Override protected void onMeasure(int w, int h) {
            super.onMeasure(w, h);
            setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), dp(34));
        }

        private float padL() { return dp(9); }
        private float padR() { return dp(9); }

        @Override protected void onDraw(Canvas c) {
            float cy = getHeight() / 2f;
            float l = padL(), r = getWidth() - padR();
            float h = dp(5);
            track.set(l, cy - h / 2, r, cy + h / 2);

            p.setStyle(Paint.Style.FILL);
            p.setColor(T.alpha(0xFF584C7C, 0.12f));
            c.drawRoundRect(track, h / 2, h / 2, p);

            float t = max > min ? (val - min) * 1f / (max - min) : 0;
            float x = l + (r - l) * t;

            fill.set(l, cy - h / 2, Math.max(l + h, x), cy + h / 2);
            p.setShader(new LinearGradient(l, cy, Math.max(l + 1, x), cy,
                    T.mix(accent, 0xFFFFFFFF, 0.25f), accent, Shader.TileMode.CLAMP));
            c.drawRoundRect(fill, h / 2, h / 2, p);
            p.setShader(null);

            /* 拇指：白圆 + 主色描边 + 一点阴影 */
            float rad = dp(9);
            p.setColor(0x22000000);
            c.drawCircle(x, cy + dp(1.5f), rad, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, cy, rad, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(accent);
            c.drawCircle(x, cy, rad - dp(1), p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getX();
                    lastT = e.getEventTime();
                    if (snap != null) snap.cancel();
                case MotionEvent.ACTION_MOVE: {
                    drag = true;
                    float l = padL(), r = getWidth() - padR();
                    float t = (e.getX() - l) / Math.max(1, r - l);
                    t = Math.max(0, Math.min(1, t));
                    int v = clamp(Math.round(min + t * (max - min)));
                    if (v != val) {
                        val = v;
                        invalidate();
                        if (cb != null) cb.onChange(v, true);
                    }
                    if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                        lastX = e.getX();
                        lastT = e.getEventTime();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    drag = false;
                    fling(e);
                    if (cb != null) cb.onChange(val, false);
                    return true;
            }
            return super.onTouchEvent(e);
        }

        /* 惯性吸附（Velocity-Based Slider Snap）：按最后一段位移估算释放速度，
           快速甩动时沿速度方向再预测一小段距离，弹簧动画落到最近的档位值。
           慢速松手不动，行为和普通滑杆一致。 */
        private float lastX = -1;
        private long lastT = 0;
        private android.animation.ValueAnimator snap;

        private void fling(MotionEvent e) {
            long dt = e.getEventTime() - lastT;
            float vx = lastX >= 0 && dt > 0 && dt < 120 ? (e.getX() - lastX) / dt : 0;
            lastX = -1;
            if (Math.abs(vx) < 0.55f) return;   /* px/ms，慢速不吸 */

            float l = padL(), r = getWidth() - padR();
            float predict = e.getX() + vx * 160f;   /* 160ms 惯性预测 */
            float t = Math.max(0, Math.min(1, (predict - l) / Math.max(1, r - l)));
            int target = clamp(Math.round(min + t * (max - min)));
            if (target == val) return;

            final int from = val, to = target;
            if (snap != null) snap.cancel();
            snap = android.animation.ValueAnimator.ofFloat(0, 1);
            snap.setDuration(260);
            snap.setInterpolator(new android.view.animation.OvershootInterpolator(0.8f));
            snap.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator an) {
                    float f = (float) an.getAnimatedValue();
                    int v = Math.round(from + (to - from) * f);
                    if (v != val) {
                        val = v;
                        invalidate();
                        if (cb != null) cb.onChange(v, true);
                    }
                }
            });
            snap.start();
        }

        @Override protected void onDetachedFromWindow() {
            if (snap != null) snap.cancel();
            super.onDetachedFromWindow();
        }
    }

    /* ================= 自绘开关 ================= */

    static class Toggle extends View {
        interface OnChange { void onChange(boolean on); }

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean on;
        private float anim;
        private int accent = 0xFFE4711F;
        OnChange cb;
        private final DecelerateInterpolator ease = new DecelerateInterpolator();

        Toggle(Context c) {
            super(c);
            setWillNotDraw(false);
        }

        void set(boolean v) {
            on = v;
            anim = v ? 1f : 0f;
            invalidate();
        }

        void setAccent(int c) { accent = c; invalidate(); }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(46), dp(27));
        }

        void toggle() {
            on = !on;
            animateTo(on ? 1f : 0f);
            if (cb != null) cb.onChange(on);
        }

        private void animateTo(float to) {
            final float from = anim;
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(180);
            a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator va) {
                    anim = from + (to - from) * ease.getInterpolation(va.getAnimatedFraction());
                    invalidate();
                }
            });
            a.start();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2;
            int bg = T.mix(0x1F584C7C, accent, anim);
            p.setColor(bg);
            c.drawRoundRect(new RectF(0, 0, w, h), r, r, p);

            float rad = r - dp(2.5f);
            float cx = r + (w - 2 * r) * anim;
            p.setColor(0x22000000);
            c.drawCircle(cx, h / 2 + dp(1), rad, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx, h / 2, rad, p);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                if (e.getX() >= -dp(6) && e.getX() <= getWidth() + dp(6)) {
                    toggle();
                    performClick();
                }
                return true;
            }
            return true;
        }

        @Override public boolean performClick() { return super.performClick(); }
    }
}
