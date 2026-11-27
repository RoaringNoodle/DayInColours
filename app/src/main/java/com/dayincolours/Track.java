package com.dayincolours;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

/**
 * One day's ride: raw GPS points plus what we work out from them
 * (positions in metres, smoothed speed, stops, distance, time riding).
 * Plain Java so the same code runs on the phone and on a PC.
 */
public final class Track {
    public static final float STOP_SPEED = 0.8f; // m/s; slower than this counts as stopped

    public final String date; // yyyy-MM-dd
    public int n;
    public long[] t = new long[1024];
    public double[] lat = new double[1024], lon = new double[1024];
    public float[] spd = new float[1024]; // m/s from GPS, or -1 if unknown

    // worked out by analyze()
    public float[] x, y, sm;
    public final List<Stop> stops = new ArrayList<>();
    public double distM, movingS;
    public float minX, maxX, minY, maxY;

    public static final class Stop {
        public float x, y;
        public long t0, t1;
        public double seconds() { return (t1 - t0) / 1000.0; }
    }

    public Track(String date) { this.date = date; }

    public void add(long time, double la, double lo, float speed) {
        if (n == t.length) {
            int c = n * 2;
            t = java.util.Arrays.copyOf(t, c);
            lat = java.util.Arrays.copyOf(lat, c);
            lon = java.util.Arrays.copyOf(lon, c);
            spd = java.util.Arrays.copyOf(spd, c);
        }
        t[n] = time; lat[n] = la; lon[n] = lo; spd[n] = speed; n++;
    }

    public long start() { return n > 0 ? t[0] : 0; }
    public long end() { return n > 0 ? t[n - 1] : 0; }

    /** File format: one point per line, "time_ms,lat,lon,speed_mps". */
    public static Track load(File f, String date) {
        Track tr = new Track(date);
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split(",");
                if (p.length < 4) continue;
                try {
                    tr.add(Long.parseLong(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), Float.parseFloat(p[3]));
                } catch (NumberFormatException ignored) { }
            }
        } catch (IOException ignored) { }
        tr.analyze();
        return tr;
    }

    public static String line(long time, double la, double lo, float speed) {
        return time + "," + String.format(java.util.Locale.US, "%.6f,%.6f,%.2f", la, lo, speed) + "\n";
    }

    /** Positions in metres, smoothed speed, stops and totals. */
    public void analyze() {
        x = new float[n]; y = new float[n]; sm = new float[n];
        stops.clear();
        distM = 0; movingS = 0;
        if (n == 0) return;
        double lat0 = lat[0], k = Math.cos(Math.toRadians(lat0));
        minX = minY = Float.MAX_VALUE; maxX = maxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            x[i] = (float) ((lon[i] - lon[0]) * 111320 * k);
            y[i] = (float) (-(lat[i] - lat0) * 110540);
            minX = Math.min(minX, x[i]); maxX = Math.max(maxX, x[i]);
            minY = Math.min(minY, y[i]); maxY = Math.max(maxY, y[i]);
        }
        float s = 0;
        for (int i = 0; i < n; i++) {
            float raw;
            double dt = i > 0 ? (t[i] - t[i - 1]) / 1000.0 : 1;
            if (spd[i] >= 0) raw = spd[i];
            else raw = i > 0 && dt > 0 ? (float) (Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]) / dt) : 0;
            if (i == 0) s = raw;
            else if (dt > 60) s = raw; // gap in the recording
            else s += (raw - s) * (float) (1 - Math.exp(-dt / 6.0));
            sm[i] = s;
            if (i > 0 && dt <= 60 && s >= STOP_SPEED) {
                distM += s * dt; // GPS speed is steadier than summing jittery positions
                movingS += dt;
            }
        }
        // stops: runs of slow points lasting 15 s or more
        int i = 0;
        while (i < n) {
            if (sm[i] < STOP_SPEED) {
                int j = i;
                double sx = 0, sy = 0;
                while (j < n && sm[j] < STOP_SPEED && (j == i || t[j] - t[j - 1] < 60000)) { sx += x[j]; sy += y[j]; j++; }
                if (t[j - 1] - t[i] >= 15000) {
                    Stop st = new Stop();
                    st.x = (float) (sx / (j - i)); st.y = (float) (sy / (j - i));
                    st.t0 = t[i]; st.t1 = t[j - 1];
                    stops.add(st);
                }
                i = j;
            } else i++;
        }
    }

    /** Stops of a minute or more (drops, breaks), not traffic lights. */
    public int longStops() {
        int c = 0;
        for (Stop s : stops) if (s.seconds() >= 60) c++;
        return c;
    }

    // ---------------------------------------------------------------
    /** A made-up but believable day of deliveries, so the app has something to show before your first ride. */
    public static Track demo(String date, long seed) {
        Random r = new Random(seed);
        Track tr = new Track(date);
        Calendar c = Calendar.getInstance();
        String[] d = date.split("-");
        c.set(Integer.parseInt(d[0]), Integer.parseInt(d[1]) - 1, Integer.parseInt(d[2]), 8, r.nextInt(15), 0);
        long now = c.getTimeInMillis();
        double lat0 = 51.523, lon0 = -0.085, k = Math.cos(Math.toRadians(lat0));
        // a loose street grid with a couple of long diagonals
        double[][] drops = new double[34][];
        for (int i = 0; i < drops.length; i++) drops[i] = new double[]{(r.nextDouble() - .5) * 4200, (r.nextDouble() - .5) * 3000};
        double px = 0, py = 0, sp = 0;
        double[] state = {px, py, sp, now};
        int[] order = new int[drops.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        int dropsDone = 0;
        boolean lunch = false;
        while (dropsDone < drops.length) {
            double[] target;
            boolean depot = dropsDone > 0 && dropsDone % 12 == 0 && r.nextDouble() < .9;
            if (!lunch && state[3] - now > 4.2 * 3600_000) { target = new double[]{900, -650}; lunch = true; ride(tr, state, target, r, lat0, lon0, k); pause(tr, state, 35 * 60, r, lat0, lon0, k); continue; }
            if (depot) target = new double[]{0, 0};
            else {
                // nearest few drops, pick one
                int best = dropsDone + r.nextInt(Math.min(3, drops.length - dropsDone));
                int tmp = order[dropsDone]; order[dropsDone] = order[best]; order[best] = tmp;
                target = drops[order[dropsDone]];
            }
            ride(tr, state, target, r, lat0, lon0, k);
            pause(tr, state, depot ? 6 * 60 + r.nextInt(300) : 60 + r.nextInt(200), r, lat0, lon0, k);
            if (!depot) dropsDone++;
        }
        ride(tr, state, new double[]{0, 0}, r, lat0, lon0, k);
        tr.analyze();
        return tr;
    }

    private static void ride(Track tr, double[] s, double[] to, Random r, double lat0, double lon0, double k) {
        // go along one street then the other (or diagonally on the "main roads")
        double cx = r.nextBoolean() ? to[0] : s[0], cy = cx == to[0] ? s[1] : to[1];
        if (r.nextDouble() < .25) { cx = (s[0] + to[0]) / 2 + (r.nextDouble() - .5) * 300; cy = (s[1] + to[1]) / 2 + (r.nextDouble() - .5) * 300; }
        leg(tr, s, cx, cy, r, lat0, lon0, k);
        leg(tr, s, to[0], to[1], r, lat0, lon0, k);
    }

    private static void leg(Track tr, double[] s, double tx, double ty, Random r, double lat0, double lon0, double k) {
        double cruise = 4.2 + r.nextDouble() * 3.2, nextLight = 150 + r.nextDouble() * 450, gone = 0;
        while (true) {
            double dx = tx - s[0], dy = ty - s[1], dist = Math.hypot(dx, dy);
            if (dist < 6) break;
            if (gone > nextLight) {
                if (r.nextDouble() < .35) { // red light: brake, wait, pull away
                    while (s[2] > .3) { s[2] = Math.max(0, s[2] - 2.4); emit(tr, s, r, lat0, lon0, k, dx / dist, dy / dist); }
                    pause(tr, s, 15 + r.nextInt(40), r, lat0, lon0, k);
                }
                gone = 0; nextLight = 150 + r.nextDouble() * 450;
            }
            double target = Math.min(cruise + (r.nextDouble() - .5) * .8, dist / 4 + .8);
            s[2] += Math.max(-2.2, Math.min(1.6, target - s[2]));
            double step = Math.min(dist, s[2] * 2);
            gone += step;
            emit(tr, s, r, lat0, lon0, k, dx / dist * step / Math.max(.01, s[2] * 2), dy / dist * step / Math.max(.01, s[2] * 2));
        }
    }

    private static void emit(Track tr, double[] s, Random r, double lat0, double lon0, double k, double ux, double uy) {
        s[0] += ux * s[2] * 2; s[1] += uy * s[2] * 2; s[3] += 2000;
        double jx = s[0] + r.nextGaussian() * 2.5, jy = s[1] + r.nextGaussian() * 2.5;
        tr.add((long) s[3], lat0 - jy / 110540, lon0 + jx / (111320 * k), (float) Math.max(0, s[2] + r.nextGaussian() * .25));
    }

    private static void pause(Track tr, double[] s, int secs, Random r, double lat0, double lon0, double k) {
        s[2] = 0;
        for (int i = 0; i < secs / 2; i++) emit(tr, s, r, lat0, lon0, k, 0, 0);
    }
}
