package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * 折线图：心率 / 配速共用。
 * 曲线 + 同色渐隐填充 + 三条淡网格线，比网页版 SVG 多一层面积感。
 */
public class Chart extends View {

    private final List<Float> data = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path area = new Path();
    private int color = T.LUO;
    private boolean invert = false;   /* 配速：数值越小越快，纵轴要翻 */

    public Chart(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(U.dp(2.2f));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(1f);
        grid.setColor(T.BD);
    }

    public void setColor(int c) { color = c; invalidate(); }

    public void setInvert(boolean b) { invert = b; invalidate(); }

    public void setData(List<Float> d) {
        data.clear();
        if (d != null) data.addAll(d);
        invalidate();
    }

    public void clear() { data.clear(); invalidate(); }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        float padL = U.dp(6), padR = U.dp(6), padT = U.dp(8), padB = U.dp(8);
        for (int i = 1; i <= 3; i++) {
            float y = padT + (h - padT - padB) * i / 4f;
            c.drawLine(padL, y, w - padR, y, grid);
        }

        if (data.size() < 2) return;

        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (Float f : data) {
            if (f == null) continue;
            min = Math.min(min, f);
            max = Math.max(max, f);
        }
        /* 值恒定时画一条居中的平线，别把线顶到边上、半边全填满 */
        boolean flat = max - min < 0.0001f;
        if (flat) { max = min + 1; }

        float l = padL, r = w - padR, t = padT, b = h - padB;
        path.reset();
        area.reset();
        int n = data.size();
        for (int i = 0; i < n; i++) {
            float x = l + (r - l) * i / (n - 1f);
            float v = data.get(i) == null ? min : data.get(i);
            float k = flat ? 0.5f : (v - min) / (max - min);
            if (invert && !flat) k = 1 - k;
            float y = b - (b - t) * k;
            if (i == 0) {
                path.moveTo(x, y);
                area.moveTo(x, b);
                area.lineTo(x, y);
            } else {
                path.lineTo(x, y);
                area.lineTo(x, y);
            }
        }
        area.lineTo(r, b);
        area.close();

        if (!flat) {
            fill.setShader(new LinearGradient(0, t, 0, b,
                    T.alpha(color, 0.26f), T.alpha(color, 0.02f), Shader.TileMode.CLAMP));
            c.drawPath(area, fill);
            fill.setShader(null);
        }

        line.setColor(color);
        c.drawPath(path, line);
    }
}
