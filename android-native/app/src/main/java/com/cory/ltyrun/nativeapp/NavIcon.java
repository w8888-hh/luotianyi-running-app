package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** 底部导航图标：24 网格描边风，和网页版 SVG 一致。选中时加粗 + 主色。 */
public class NavIcon extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF tmp = new RectF();
    private int kind = 0;
    private boolean on = false;
    private int color = T.TX3;

    public NavIcon(Context c) {
        super(c);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    public void set(int kind, boolean on, int color) {
        this.kind = kind;
        this.on = on;
        this.color = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float s = Math.min(w, h) / 24f;
        c.save();
        c.translate((w - 24 * s) / 2f, (h - 24 * s) / 2f);
        c.scale(s, s);

        p.setColor(color);
        p.setStrokeWidth(on ? 2.05f : 1.75f);

        if (kind == 4) {
            drawGear(c);
            c.restore();
            return;
        }

        path.reset();
        switch (kind) {
            case 0:
                path.moveTo(4f, 10.6f);
                path.lineTo(12f, 4f);
                path.lineTo(20f, 10.6f);
                path.lineTo(20f, 19.2f);
                path.quadTo(20f, 20.8f, 18.4f, 20.8f);
                path.lineTo(14.4f, 20.8f);
                path.lineTo(14.4f, 14.8f);
                path.lineTo(9.6f, 14.8f);
                path.lineTo(9.6f, 20.8f);
                path.lineTo(5.6f, 20.8f);
                path.quadTo(4f, 20.8f, 4f, 19.2f);
                path.close();
                break;
            case 1:
                path.moveTo(12f, 12.4f);
                path.cubicTo(9f, 10.4f, 6f, 9.6f, 5.1f, 10.6f);
                path.cubicTo(4.2f, 11.6f, 5.3f, 13.4f, 7.4f, 13.7f);
                path.cubicTo(9.4f, 14f, 11f, 13.2f, 12f, 12.4f);
                path.close();
                path.moveTo(12f, 12.4f);
                path.cubicTo(15f, 10.4f, 18f, 9.6f, 18.9f, 10.6f);
                path.cubicTo(19.8f, 11.6f, 18.7f, 13.4f, 16.6f, 13.7f);
                path.cubicTo(14.6f, 14f, 13f, 13.2f, 12f, 12.4f);
                path.close();
                path.moveTo(12f, 12.4f);
                path.cubicTo(12.4f, 9.2f, 12.2f, 6.6f, 11.1f, 6f);
                path.cubicTo(10f, 5.4f, 9.2f, 6.6f, 9.7f, 8.2f);
                path.cubicTo(10.2f, 9.8f, 11f, 11.2f, 12f, 12.4f);
                path.close();
                path.moveTo(12f, 12.4f);
                path.lineTo(12f, 20.6f);
                break;
            case 2:
                path.moveTo(6.2f, 20.6f);
                path.lineTo(9.5f, 14.4f);
                path.lineTo(11.6f, 8.6f);
                path.moveTo(9.2f, 8.2f);
                path.lineTo(13.2f, 10.2f);
                path.lineTo(16.6f, 14.6f);
                tmp.set(14.2f, 3.0f, 18.2f, 7.0f);
                path.addArc(tmp, 0, 360);
                break;
            default:
                path.moveTo(9.4f, 17.6f);
                path.lineTo(9.4f, 6.8f);
                path.lineTo(19f, 4.4f);
                path.lineTo(19f, 15.2f);
                tmp.set(6.8f, 15.4f, 12.0f, 20.6f);
                path.addArc(tmp, 0, 360);
                tmp.set(16.4f, 13.0f, 21.6f, 18.2f);
                path.addArc(tmp, 0, 360);
                break;
        }
        c.drawPath(path, p);
        c.restore();
    }

    private void drawGear(Canvas c) {
        float cx = 12f, cy = 12f;
        tmp.set(cx - 3.1f, cy - 3.1f, cx + 3.1f, cy + 3.1f);
        c.drawArc(tmp, 0, 360, false, p);
        tmp.set(cx - 7.2f, cy - 7.2f, cx + 7.2f, cy + 7.2f);
        c.drawArc(tmp, 0, 360, false, p);
        /* 8 个齿：短粗线，肉眼看就是齿轮 */
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            float x1 = (float) (cx + Math.cos(a) * 7.2f);
            float y1 = (float) (cy + Math.sin(a) * 7.2f);
            float x2 = (float) (cx + Math.cos(a) * 9.3f);
            float y2 = (float) (cy + Math.sin(a) * 9.3f);
            c.drawLine(x1, y1, x2, y2, p);
        }
    }
}
