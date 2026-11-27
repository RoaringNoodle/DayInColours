package com.dayincolours;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Draws the paintings onto an Android Canvas. */
final class CanvasSurface implements Surface {
    private final Canvas c;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Typeface regular = Typeface.create("sans-serif", Typeface.NORMAL), bold = Typeface.create("sans-serif", Typeface.BOLD);

    CanvasSurface(Canvas c) {
        this.c = c;
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        shade.setStyle(Paint.Style.FILL);
    }

    @Override public void gradient(float x, float y, float w, float h, int top, int bottom) {
        shade.setShader(new LinearGradient(x, y, x, y + h, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(x, y, x + w, y + h, shade);
        shade.setShader(null);
    }

    @Override public void rect(float x, float y, float w, float h, int argb) {
        fill.setColor(argb);
        c.drawRect(x, y, x + w, y + h, fill);
    }

    @Override public void polyline(float[] xs, float[] ys, int from, int to, float width, int argb) {
        if (to <= from) return;
        path.reset();
        path.moveTo(xs[from], ys[from]);
        for (int i = from + 1; i <= to; i++) path.lineTo(xs[i], ys[i]);
        stroke.setColor(argb);
        stroke.setStrokeWidth(width);
        c.drawPath(path, stroke);
    }

    @Override public void line(float x1, float y1, float x2, float y2, float width, int argb) {
        stroke.setColor(argb);
        stroke.setStrokeWidth(width);
        c.drawLine(x1, y1, x2, y2, stroke);
    }

    @Override public void circle(float x, float y, float r, int argb) {
        fill.setColor(argb);
        c.drawCircle(x, y, r, fill);
    }

    @Override public void glow(float x, float y, float r, int argb) {
        if (r < 1) return;
        shade.setShader(new RadialGradient(x, y, r, argb, argb & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, shade);
        shade.setShader(null);
    }

    @Override public void text(String s, float x, float y, float size, int argb, boolean isBold, int align) {
        txt.setColor(argb);
        txt.setTextSize(size);
        txt.setTypeface(isBold ? bold : regular);
        txt.setTextAlign(align < 0 ? Paint.Align.LEFT : align == 0 ? Paint.Align.CENTER : Paint.Align.RIGHT);
        c.drawText(s, x, y, txt);
    }
}
