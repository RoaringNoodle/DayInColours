package com.dayincolours;

/** The few drawing operations the paintings need. Android's Canvas implements it on the phone. */
public interface Surface {
    void gradient(float x, float y, float w, float h, int top, int bottom);
    void rect(float x, float y, float w, float h, int argb);
    /** A joined, round-capped line through n points. */
    void polyline(float[] xs, float[] ys, int from, int to, float width, int argb);
    void line(float x1, float y1, float x2, float y2, float width, int argb);
    void circle(float x, float y, float r, int argb);
    /** Soft blob: colour in the middle fading to transparent at radius r. */
    void glow(float x, float y, float r, int argb);
    /** align: -1 left, 0 centre, 1 right. y is the text baseline. */
    void text(String s, float x, float y, float size, int argb, boolean bold, int align);
}
