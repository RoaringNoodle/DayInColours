package com.dayincolours;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;

/**
 * Turns a day's ride into a painting. Three styles, three palettes.
 * Ribbons: your route as glowing strokes, coloured by speed; stops bloom like ink.
 * Weave: the day as cloth, one row per hour, one thread per minute, thicker when you were quicker.
 * Stars: every stop is a star sized by how long you stayed, joined into a constellation.
 */
public final class Painter {
    public static final String[] STYLES = {"Ribbons", "Weave", "Stars"};

    public static final class Palette {
        public final String name;
        final int bgTop, bgBot, stop, ink;
        final int[] ramp;
        final boolean dark;

        Palette(String name, int bgTop, int bgBot, int stop, int ink, boolean dark, int... ramp) {
            this.name = name; this.bgTop = bgTop; this.bgBot = bgBot; this.stop = stop; this.ink = ink; this.dark = dark; this.ramp = ramp;
        }
    }

    public static final Palette[] PALETTES = {
        new Palette("Daylight", 0xFFF5F0E6, 0xFFEAE1D0, 0xFF7A3E9D, 0xFF2A2A2E, false,
                0xFF1F6F78, 0xFF3FA7A0, 0xFFF2C14E, 0xFFF08A4B, 0xFFD7263D),
        new Palette("Night ride", 0xFF0A0D1A, 0xFF1B1F3B, 0xFFFFC857, 0xFFE9E9F2, true,
                0xFF3A4BC8, 0xFF7B5CFF, 0xFFC04CFD, 0xFFFF6EC7, 0xFFFFC857),
        new Palette("Riso", 0xFFF3EDE2, 0xFFEDE4D3, 0xFFFF48B0, 0xFF3D5588, false,
                0xFF3D5588, 0xFF0078BF, 0xFF00A95C, 0xFFFF48B0, 0xFFFF6C2F),
    };

    static final float FAST = 7.5f; // m/s (about 16 mph) counts as full speed on a cargo bike

    private Painter() { }

    /** Paint the day into a w x h area. caption adds the date and stats along the bottom. */
    public static void paint(Track tr, Surface s, float w, float h, int style, int palette, boolean caption, boolean miles) {
        Palette p = PALETTES[Math.floorMod(palette, PALETTES.length)];
        float u = Math.min(w, h) / 1000f;
        s.gradient(0, 0, w, h, p.bgTop, p.bgBot);
        grain(s, w, h, u, p, seed(tr));
        float capH = caption ? 120 * u : 0;
        if (tr.n < 2) {
            s.text("No ride recorded yet", w / 2, h / 2, 34 * u, alpha(p.ink, 150), false, 0);
        } else {
            switch (Math.floorMod(style, STYLES.length)) {
                case 1: weave(tr, s, w, h - capH, u, p); break;
                case 2: stars(tr, s, w, h - capH, u, p); break;
                default: ribbons(tr, s, w, h - capH, u, p);
            }
        }
        if (caption) caption(tr, s, w, h, u, p, miles);
    }

    // ---------------- styles ----------------

    private static void ribbons(Track tr, Surface s, float w, float h, float u, Palette p) {
        float[][] xy = fit(tr, w, h, 70 * u);
        float[] X = xy[0], Y = xy[1];
        long t0 = tr.start(), span = Math.max(1, tr.end() - t0);
        // stops soak in like ink under the line: bigger the longer you stayed
        for (Track.Stop st : tr.stops) {
            if (st.seconds() < 40) continue;
            float[] q = map(st.x, st.y, tr, w, h, 70 * u);
            float r = Math.min(110, 8 + 2.2f * (float) Math.sqrt(st.seconds())) * u;
            s.glow(q[0], q[1], r, alpha(p.stop, p.dark ? 85 : 60));
        }
        // three passes: wide haze, body, bright core. Runs of similar speed are drawn as one stroke.
        float[] widths = {26 * u, 9 * u, 2.6f * u};
        int[] alphas = p.dark ? new int[]{22, 80, 235} : new int[]{20, 70, 225};
        for (int pass = 0; pass < 3; pass++) {
            int i = 0;
            while (i < tr.n - 1) {
                int b = bucket(tr.sm[i]);
                int j = i + 1;
                while (j < tr.n - 1 && bucket(tr.sm[j]) == b && tr.t[j] - tr.t[j - 1] < 60000 && j - i < 400) j++;
                if (tr.sm[i] >= Track.STOP_SPEED) {
                    // the line gets a little bolder as the day goes on
                    float day = (tr.t[i] - t0) / (float) span;
                    s.polyline(X, Y, i, j, widths[pass] * (.8f + .45f * day), alpha(ramp(p, b / 11f), alphas[pass]));
                }
                i = j;
            }
        }
        for (Track.Stop st : tr.stops) {
            if (st.seconds() < 40) continue;
            float[] q = map(st.x, st.y, tr, w, h, 70 * u);
            s.circle(q[0], q[1], Math.min(9, 1.6f + .12f * (float) Math.sqrt(st.seconds())) * u, alpha(p.stop, 230));
        }
    }

    private static void weave(Track tr, Surface s, float w, float h, float u, Palette p) {
        long t0 = tr.start(), t1 = tr.end();
        long hour0 = t0 / 3_600_000L, hour1 = t1 / 3_600_000L;
        int rows = (int) (hour1 - hour0 + 1);
        float left = 92 * u, right = 40 * u, top = 60 * u, bottom = 20 * u;
        float rowH = (h - top - bottom) / rows, colW = (w - left - right) / 60f;
        // average speed per minute
        int minutes = rows * 60;
        double[] sum = new double[minutes];
        int[] cnt = new int[minutes];
        for (int i = 0; i < tr.n; i++) {
            int m = (int) ((tr.t[i] / 60_000L) - hour0 * 60);
            if (m >= 0 && m < minutes) { sum[m] += tr.sm[i]; cnt[m]++; }
        }
        SimpleDateFormat hf = new SimpleDateFormat("HH:00", Locale.UK);
        for (int r = 0; r < rows; r++) {
            float cy = top + r * rowH + rowH / 2;
            s.line(left, cy, w - right, cy, 1 * u, alpha(p.ink, 28));
            s.text(hf.format(new Date((hour0 + r) * 3_600_000L)), left - 16 * u, cy + 8 * u, 22 * u, alpha(p.ink, 140), false, 1);
            for (int c = 0; c < 60; c++) {
                int m = r * 60 + c;
                if (cnt[m] == 0) continue;
                float v = (float) (sum[m] / cnt[m]);
                float x = left + c * colW + colW / 2;
                if (v < Track.STOP_SPEED) {
                    s.circle(x, cy, Math.max(2 * u, colW * .22f), alpha(p.stop, 170));
                } else {
                    float q = Math.min(1, v / FAST);
                    float half = rowH * .44f * (.3f + .7f * q);
                    s.line(x, cy - half, x, cy + half, colW * .78f, alpha(ramp(p, q), 235));
                }
            }
        }
    }

    private static void stars(Track tr, Surface s, float w, float h, float u, Palette p) {
        float[][] xy = fit(tr, w, h, 90 * u);
        float[] X = xy[0], Y = xy[1];
        // faint trail of the whole route
        s.polyline(X, Y, 0, tr.n - 1, 1.3f * u, alpha(p.ink, p.dark ? 34 : 30));
        long t0 = tr.start(), span = Math.max(1, tr.end() - t0);
        float px = -1, py = -1;
        for (Track.Stop st : tr.stops) {
            if (st.seconds() < 40) continue; // traffic lights are too small to be stars
            float[] q = map(st.x, st.y, tr, w, h, 90 * u);
            if (px >= 0) s.line(px, py, q[0], q[1], 1.2f * u, alpha(p.ink, p.dark ? 70 : 60));
            px = q[0]; py = q[1];
        }
        for (Track.Stop st : tr.stops) {
            if (st.seconds() < 40) continue;
            float[] q = map(st.x, st.y, tr, w, h, 90 * u);
            float size = (float) Math.sqrt(st.seconds());
            int col = ramp(p, (st.t0 - t0) / (float) span); // colour shows time of day
            s.glow(q[0], q[1], (14 + 4.2f * size) * u, alpha(col, p.dark ? 150 : 120));
            s.circle(q[0], q[1], (2 + .32f * size) * u, p.dark ? 0xFFFFFFFF : alpha(p.ink, 230));
            // four-point sparkle on the bigger ones
            if (size > 10) {
                float a = (6 + 1.6f * size) * u;
                int c2 = p.dark ? 0xB0FFFFFF : alpha(p.ink, 150);
                s.line(q[0] - a, q[1], q[0] + a, q[1], 1.2f * u, c2);
                s.line(q[0], q[1] - a, q[0], q[1] + a, 1.2f * u, c2);
            }
        }
    }

    // ---------------- pieces ----------------

    private static void caption(Track tr, Surface s, float w, float h, float u, Palette p, boolean miles) {
        float x = 56 * u, y = h - 70 * u;
        String day = tr.n > 0 ? new SimpleDateFormat("EEEE d MMMM yyyy", Locale.UK).format(new Date(tr.start())) : tr.date;
        s.text(day, x, y, 30 * u, alpha(p.ink, 235), true, -1);
        s.text(stats(tr, miles), x, y + 38 * u, 22 * u, alpha(p.ink, 160), false, -1);
    }

    public static String stats(Track tr, boolean miles) {
        if (tr.n < 2) return "Nothing recorded";
        double d = tr.distM / (miles ? 1609.344 : 1000);
        long mins = Math.round(tr.movingS / 60);
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm", Locale.UK);
        return String.format(Locale.UK, "%.1f %s · %dh %02dm riding · %d stops · %s–%s",
                d, miles ? "mi" : "km", mins / 60, mins % 60, tr.longStops(), tf.format(new Date(tr.start())), tf.format(new Date(tr.end())));
    }

    private static void grain(Surface s, float w, float h, float u, Palette p, long seed) {
        Random r = new Random(seed);
        int c = p.dark ? 0x0FFFFFFF : alpha(p.ink, 9);
        for (int i = 0; i < 1800; i++) s.circle(r.nextFloat() * w, r.nextFloat() * h, (.6f + r.nextFloat()) * u, c);
        if (p.dark) for (int i = 0; i < 90; i++) s.circle(r.nextFloat() * w, r.nextFloat() * h, (.6f + r.nextFloat() * 1.2f) * u, 0x55FFFFFF);
    }

    private static long seed(Track tr) { return tr.date.hashCode() * 31L + 7; }

    private static int bucket(float v) { return Math.min(11, (int) (Math.pow(Math.min(1, v / FAST), 1.15) * 12)); }

    /** Route positions scaled to fit the area, keeping its shape. */
    private static float[][] fit(Track tr, float w, float h, float pad) {
        float[] X = new float[tr.n], Y = new float[tr.n];
        for (int i = 0; i < tr.n; i++) {
            // average a few neighbours to iron out GPS wobble (not across gaps)
            float sx = 0, sy = 0; int c = 0;
            for (int k = Math.max(0, i - 2); k <= Math.min(tr.n - 1, i + 2); k++) {
                if (Math.abs(tr.t[k] - tr.t[i]) > 15000) continue;
                sx += tr.x[k]; sy += tr.y[k]; c++;
            }
            float[] q = map(sx / c, sy / c, tr, w, h, pad);
            X[i] = q[0]; Y[i] = q[1];
        }
        return new float[][]{X, Y};
    }

    private static float[] map(float x, float y, Track tr, float w, float h, float pad) {
        float bw = Math.max(50, tr.maxX - tr.minX), bh = Math.max(50, tr.maxY - tr.minY);
        if ((bw > bh * 1.15f) != (w > h) && Math.abs(bw - bh) > .15f * Math.max(bw, bh)) {
            // turn a wide route on its side to fill a tall picture (and the other way round)
            float nx = tr.maxY - y + tr.minX, ny = x - tr.minX + tr.minY;
            float sc = Math.min((w - 2 * pad) / bh, (h - 2 * pad) / bw);
            float ox = (w - bh * sc) / 2 - tr.minX * sc, oy = (h - bw * sc) / 2 - tr.minY * sc;
            return new float[]{nx * sc + ox, ny * sc + oy};
        }
        float sc = Math.min((w - 2 * pad) / bw, (h - 2 * pad) / bh);
        float ox = (w - bw * sc) / 2 - tr.minX * sc, oy = (h - bh * sc) / 2 - tr.minY * sc;
        return new float[]{x * sc + ox, y * sc + oy};
    }

    static int ramp(Palette p, float t) {
        t = Math.max(0, Math.min(1, t));
        float f = t * (p.ramp.length - 1);
        int i = Math.min(p.ramp.length - 2, (int) f);
        return mix(p.ramp[i], p.ramp[i + 1], f - i);
    }

    static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    static int alpha(int c, int a) { return (Math.max(0, Math.min(255, a)) << 24) | (c & 0xFFFFFF); }
}
