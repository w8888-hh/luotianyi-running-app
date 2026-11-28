package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;

/**
 * 环形计时。网页版是 SVG circle + stroke-dasharray，这里自绘：
 * 轨道 → 主色渐变弧（带圆头）→ 外发光一层。
 *
 * 纯 Canvas，不分配对象（onDraw 里复用 RectF / Paint / Shader），跑表时每秒重绘也不掉帧。
 */
public class RingView extends View {

    private final Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float prog = 0f;
    private boolean idlePulse = false;
    private long t0 = 0;
    private SweepGradient shader;
    private int shaderW = 0;

    public RingView(Context c) {
        super(c);
        trackP.setStyle(Paint.Style.STROKE);
        trackP.setStrokeCap(Paint.Cap.ROUND);
        arcP.setStyle(Paint.Style.STROKE);
        arcP.setStrokeCap(Paint.Cap.ROUND);
        glowP.setStyle(Paint.Style.STROKE);
        glowP.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setProgress(float p) {
        prog = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    /**
     * 阶段推进时的过冲回弹（Spring Stepper Progress）：
     * 引导跑切换阶段那一下，弧长先冲过真实进度约 +4%，再弹回来。
     * 只动观感，进度数值全程照旧，不耽误计时。
     */
    public void snapPulse() {
        if (pulse != null) pulse.cancel();
        pulse = android.animation.ValueAnimator.ofFloat(0, 1);
        pulse.setDuration(480);
        pulse.setInterpolator(new android.view.animation.OvershootInterpolator(2.2f));
        pulse.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator an) {
                pulseT = 1f - (float) an.getAnimatedValue();   /* 1 → 0，过冲量衰减 */
                invalidate();
            }
        });
        pulse.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { pulseT = 0; }
        });
        pulse.start();
    }

    private android.animation.ValueAnimator pulse;
    private float pulseT = 0;

    /** 未开始时让环轻轻呼吸，别死气沉沉 */
    public void setIdlePulse(boolean b) {
        idlePulse = b;
        if (b) {
            t0 = System.currentTimeMillis();
            invalidate();
        }
    }

    public void refreshTheme() {
        shader = null;
        shaderW = 0;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        float stroke = U.dp(11);
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) / 2f - stroke;
        oval.set(cx - r, cy - r, cx + r, cy + r);

        trackP.setStrokeWidth(stroke);
        trackP.setColor(T.alpha(0xFF584C7C, 0.13f));
        c.drawArc(oval, 0, 360, false, trackP);

        /* 起点标记：12 点方向一个小圆点，让空环也有「从这里开始」的暗示 */
        arcP.setStyle(Paint.Style.FILL);
        arcP.setColor(T.alpha(T.ACC, 0.35f));
        c.drawCircle(cx, cy - r, stroke * 0.46f, arcP);
        arcP.setStyle(Paint.Style.STROKE);

        float p = prog;
        if (pulseT > 0) {
            p = Math.min(1f, prog + pulseT * 0.04f);
            postInvalidateDelayed(30);
        }
        if (idlePulse) {
            long now = System.currentTimeMillis();
            p = 0.62f + 0.04f * (float) Math.sin((now - t0) / 1400.0);
            postInvalidateDelayed(60);
        }
        if (p <= 0.001f) return;

        if (shader == null || shaderW != w) {
            shaderW = w;
            shader = new SweepGradient(cx, cy,
                    new int[]{T.ACC, T.ACC_D, T.mix(T.ACC_D, 0xFFFFFFFF, 0.5f), T.ACC},
                    new float[]{0f, 0.45f, 0.75f, 1f});
        }

        /* 外发光：粗一圈、低透明度，模拟网页版 drop-shadow */
        glowP.setStrokeWidth(stroke + U.dp(7));
        glowP.setColor(T.alpha(T.ACC, 0.18f));
        glowP.setShader(shader);
        c.drawArc(oval, -90, 360 * p, false, glowP);
        glowP.setShader(null);

        arcP.setStrokeWidth(stroke);
        arcP.setShader(shader);
        c.drawArc(oval, -90, 360 * p, false, arcP);
        arcP.setShader(null);
    }
}
