package com.dayincolours;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Where days are stored (one CSV file per day) and how they're turned into pictures. */
final class Days {
    private Days() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("dic", Context.MODE_PRIVATE); }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "days");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static File file(Context c, String key) { return new File(dir(c), key + ".csv"); }

    static String dateOf(long ms) { return new SimpleDateFormat("yyyy-MM-dd", Locale.UK).format(new Date(ms)); }

    static String today() { return dateOf(System.currentTimeMillis()); }

    static boolean isDemo(String key) { return key.endsWith("-demo"); }

    /** All saved days, newest first. */
    static List<String> keys(Context c) {
        List<String> out = new ArrayList<>();
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) if (f.getName().endsWith(".csv") && f.length() > 0) out.add(f.getName().substring(0, f.getName().length() - 4));
        Collections.sort(out, Collections.reverseOrder());
        return out;
    }

    static Track load(Context c, String key) { return Track.load(file(c, key), key); }

    static int style(Context c, String key) { SharedPreferences p = prefs(c); return p.getInt("style_" + key, p.getInt("style", 0)); }
    static int palette(Context c, String key) { SharedPreferences p = prefs(c); return p.getInt("pal_" + key, p.getInt("pal", 1)); }
    static boolean miles(Context c) { return prefs(c).getBoolean("miles", true); }

    static Bitmap render(Track tr, int w, int h, int style, int palette, boolean caption, boolean miles) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Painter.paint(tr, new CanvasSurface(new Canvas(b)), w, h, style, palette, caption, miles);
        return b;
    }

    /** Small picture for the wall, cached on disk so scrolling stays quick. */
    static Bitmap thumb(Context c, String key) {
        File f = file(c, key);
        int st = style(c, key), pl = palette(c, key);
        File cache = new File(c.getCacheDir(), "t_" + key + "_" + st + "_" + pl + "_" + f.length() + ".jpg");
        if (cache.exists()) {
            Bitmap b = BitmapFactory.decodeFile(cache.getPath());
            if (b != null) return b;
        }
        Bitmap b = render(load(c, key), 480, 600, st, pl, false, miles(c));
        try (FileOutputStream o = new FileOutputStream(cache)) {
            b.compress(Bitmap.CompressFormat.JPEG, 90, o);
        } catch (IOException ignored) { }
        return b;
    }

    /** Writes a made-up delivery day (dated yesterday) so there's something to look at straight away. */
    static String makeDemo(Context c) {
        String date = dateOf(System.currentTimeMillis() - 86_400_000L);
        String key = date + "-demo";
        Track tr = Track.demo(date, System.currentTimeMillis());
        try (BufferedWriter w = new BufferedWriter(new FileWriter(file(c, key)))) {
            for (int i = 0; i < tr.n; i++) w.write(Track.line(tr.t[i], tr.lat[i], tr.lon[i], tr.spd[i]));
        } catch (IOException ignored) { }
        return key;
    }
}
