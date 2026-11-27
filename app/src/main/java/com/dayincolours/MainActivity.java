package com.dayincolours;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Home screen: today's painting at the top, then the wall of every day so far. */
public class MainActivity extends Activity {
    private static final int REQ_LOCATION = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout page, wall;
    private Ui.Portrait todayImg;
    private TextView todayStats, todayHint, msg;
    private Button recordBtn, milesBtn, kmBtn;
    private boolean wasRunning;
    private volatile int generation; // bumps whenever the wall is rebuilt, so stale pictures are ignored

    private final Runnable live = new Runnable() {
        @Override public void run() {
            refreshToday();
            handler.postDelayed(this, RecordService.running ? 10_000 : 30_000);
        }
    };
    private final Runnable status = new Runnable() {
        @Override public void run() {
            boolean r = RecordService.running;
            if (r != wasRunning) { wasRunning = r; refreshToday(); if (!r) buildWall(); }
            styleRecord(r);
            String p = RecordService.problem;
            if (p != null) msg.setText(p);
            else if (r) msg.setText(System.currentTimeMillis() - RecordService.lastFix > 20_000 ? "Looking for GPS…" : "");
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        setContentView(build());
    }

    @Override protected void onResume() {
        super.onResume();
        wasRunning = RecordService.running;
        styleUnits();
        buildWall();
        handler.post(live);
        handler.post(status);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(live);
        handler.removeCallbacks(status);
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private View build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        page = Ui.col(this);
        int pad = Ui.dp(this, 18);
        page.setPadding(pad, pad, pad, pad);
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            page.setPadding(pad, pad + in.getSystemWindowInsetTop(), pad, pad + in.getSystemWindowInsetBottom());
            return in;
        });

        page.addView(Ui.title(this, "Day in Colours", 30));
        page.addView(Ui.text(this, "Ride. Stop. Ride again. Each day becomes a painting.", 15, Ui.MUTE), Ui.lp(Ui.dp(this, 2)));

        // today
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.box(this, Ui.PANEL, Ui.LINE, 20));
        int cp = Ui.dp(this, 16);
        card.setPadding(cp, cp, cp, cp);
        card.addView(Ui.title(this, "Today", 22));
        todayImg = new Ui.Portrait(this);
        todayImg.setBackground(Ui.box(this, 0xFF0A0D1A, 0, 14));
        todayImg.setClipToOutline(true);
        todayImg.setVisibility(View.GONE);
        todayImg.setOnClickListener(v -> openDay(Days.today()));
        card.addView(todayImg, Ui.lp(Ui.dp(this, 12)));
        todayStats = Ui.text(this, "", 14, Ui.MUTE);
        card.addView(todayStats, Ui.lp(Ui.dp(this, 8)));
        todayHint = Ui.text(this, "Press start when your shift begins and put the phone away. "
                + "Your route is painted as you go; stop when you finish.", 15, Ui.MUTE);
        card.addView(todayHint, Ui.lp(Ui.dp(this, 6)));
        recordBtn = Ui.button(this, "Start recording", Ui.ACCENT, 0xFF111111, 0);
        recordBtn.setOnClickListener(v -> { if (RecordService.running) stopRecording(); else startRecording(); });
        card.addView(recordBtn, Ui.lp(Ui.dp(this, 12)));
        msg = Ui.text(this, "", 14, Ui.ACCENT);
        msg.setGravity(Gravity.CENTER);
        card.addView(msg, Ui.lp(Ui.dp(this, 6)));
        page.addView(card, Ui.lp(Ui.dp(this, 18)));

        page.addView(Ui.title(this, "Your wall", 22), Ui.lp(Ui.dp(this, 26)));
        wall = Ui.col(this);
        page.addView(wall, Ui.lp(Ui.dp(this, 10)));

        // units
        LinearLayout ur = Ui.row(this);
        ur.addView(Ui.text(this, "Distances in", 15, Ui.MUTE), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        milesBtn = Ui.chip(this, "miles");
        kmBtn = Ui.chip(this, "km");
        ur.addView(milesBtn);
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        kl.leftMargin = Ui.dp(this, 8);
        ur.addView(kmBtn, kl);
        milesBtn.setOnClickListener(v -> setMiles(true));
        kmBtn.setOnClickListener(v -> setMiles(false));
        page.addView(ur, Ui.lp(Ui.dp(this, 28)));
        page.addView(Ui.text(this, "Recording uses GPS all shift, so expect more battery use than usual. "
                + "If it stops when the screen is off, set this app's battery setting to Unrestricted.", 13, Ui.MUTE), Ui.lp(Ui.dp(this, 14)));
        return scroll;
    }

    // ---------------- recording ----------------

    private void startRecording() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            List<String> ask = new ArrayList<>();
            ask.add(Manifest.permission.ACCESS_FINE_LOCATION);
            ask.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            if (Build.VERSION.SDK_INT >= 33) ask.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(ask.toArray(new String[0]), REQ_LOCATION);
            return;
        }
        RecordService.lastFix = System.currentTimeMillis();
        startForegroundService(new Intent(this, RecordService.class).setAction(RecordService.ACT_START));
        msg.setText("Looking for GPS…");
        recordBtn.postDelayed(this::refreshToday, 1500);
    }

    private void stopRecording() {
        startService(new Intent(this, RecordService.class).setAction(RecordService.ACT_STOP));
        msg.setText("");
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_LOCATION) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) startRecording();
        else if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            msg.setText("Turn on \"Precise\" location for this app so it can draw your route.");
        else msg.setText("Location was refused. Allow it in Settings > Apps > Day in Colours > Permissions.");
    }

    private void styleRecord(boolean on) {
        boolean hasToday = Days.file(this, Days.today()).length() > 0;
        recordBtn.setText(on ? "Stop recording" : hasToday ? "Carry on recording" : "Start recording");
        recordBtn.setBackground(on ? Ui.box(this, Ui.PANEL, Ui.STOP, 14) : Ui.box(this, Ui.ACCENT, 0, 14));
        recordBtn.setTextColor(on ? Ui.STOP : 0xFF111111);
    }

    // ---------------- today ----------------

    private void refreshToday() {
        String key = Days.today();
        boolean has = Days.file(this, key).length() > 0;
        todayHint.setVisibility(has ? View.GONE : View.VISIBLE);
        if (!has) { todayImg.setVisibility(View.GONE); todayStats.setText(""); return; }
        int st = Days.style(this, key), pl = Days.palette(this, key);
        boolean miles = Days.miles(this);
        worker.execute(() -> {
            Track tr = Days.load(this, key);
            Bitmap b = Days.render(tr, 720, 900, st, pl, false, miles);
            String s = Painter.stats(tr, miles);
            handler.post(() -> {
                todayImg.setImageBitmap(b);
                todayImg.setVisibility(View.VISIBLE);
                todayStats.setText(s);
            });
        });
    }

    // ---------------- wall ----------------

    private void buildWall() {
        int gen = ++generation;
        wall.removeAllViews();
        String today = Days.today();
        List<String> keys = new ArrayList<>();
        for (String k : Days.keys(this)) if (!k.equals(today)) keys.add(k);
        if (keys.isEmpty()) {
            wall.addView(Ui.text(this, "Your paintings will hang here, one for every day you ride.", 15, Ui.MUTE));
            Button demo = Ui.button(this, "Add a demo day to see how it looks", Ui.PANEL, Ui.INK, Ui.LINE);
            demo.setOnClickListener(v -> {
                demo.setEnabled(false);
                demo.setText("Painting a demo day…");
                worker.execute(() -> {
                    String k = Days.makeDemo(this);
                    handler.post(() -> { buildWall(); openDay(k); });
                });
            });
            wall.addView(demo, Ui.lp(Ui.dp(this, 12)));
            return;
        }
        LinearLayout row = null;
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            if (i % 2 == 0) {
                row = Ui.row(this);
                row.setGravity(Gravity.TOP);
                wall.addView(row, Ui.lp(i == 0 ? 0 : Ui.dp(this, 14)));
            }
            LinearLayout tile = Ui.col(this);
            Ui.Portrait img = new Ui.Portrait(this);
            img.setBackground(Ui.box(this, Ui.PANEL, 0, 12));
            img.setClipToOutline(true);
            tile.addView(img);
            tile.addView(Ui.text(this, label(key), 13, Ui.MUTE), Ui.lp(Ui.dp(this, 6)));
            tile.setOnClickListener(v -> openDay(key));
            row.addView(tile, Ui.weight(i % 2 == 1 ? Ui.dp(this, 12) : 0));
            worker.execute(() -> {
                if (gen != generation) return;
                Bitmap b = Days.thumb(this, key);
                handler.post(() -> { if (gen == generation) img.setImageBitmap(b); });
            });
        }
        if (keys.size() % 2 == 1 && row != null) row.addView(new View(this), Ui.weight(Ui.dp(this, 12)));
    }

    static String label(String key) {
        String date = key.length() >= 10 ? key.substring(0, 10) : key;
        try {
            java.util.Date d = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.UK).parse(date);
            String s = new java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.UK).format(d);
            return Days.isDemo(key) ? s + " · demo" : s;
        } catch (java.text.ParseException e) {
            return key;
        }
    }

    private void openDay(String key) {
        startActivity(new Intent(this, DayActivity.class).putExtra("key", key));
    }

    private void setMiles(boolean m) {
        Days.prefs(this).edit().putBoolean("miles", m).apply();
        styleUnits();
        refreshToday();
    }

    private void styleUnits() {
        boolean m = Days.miles(this);
        Ui.chipOn(this, milesBtn, m);
        Ui.chipOn(this, kmBtn, !m);
    }
}
