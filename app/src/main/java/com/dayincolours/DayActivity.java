package com.dayincolours;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One day's painting, big, with style and colour choices, save, share and delete. */
public class DayActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private String key;
    private Track track;
    private int style, palette;
    private Ui.Portrait img;
    private TextView msg, stats;
    private final List<Button> styleBtns = new ArrayList<>(), palBtns = new ArrayList<>();
    private volatile int drawId;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        key = getIntent().getStringExtra("key");
        if (key == null) { finish(); return; }
        style = Days.style(this, key);
        palette = Days.palette(this, key);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        setContentView(build());
        worker.execute(() -> {
            Track t = Days.load(this, key);
            handler.post(() -> { track = t; stats.setText(Painter.stats(t, Days.miles(this))); redraw(); });
        });
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private View build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        LinearLayout page = Ui.col(this);
        int pad = Ui.dp(this, 18);
        page.setPadding(pad, pad, pad, pad);
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            page.setPadding(pad, pad + in.getSystemWindowInsetTop(), pad, pad + in.getSystemWindowInsetBottom());
            return in;
        });

        LinearLayout head = Ui.row(this);
        Button back = Ui.chip(this, "← Wall");
        back.setOnClickListener(v -> finish());
        head.addView(back);
        TextView t = Ui.title(this, MainActivity.label(key), 22);
        t.setPadding(Ui.dp(this, 14), 0, 0, 0);
        head.addView(t);
        page.addView(head);

        img = new Ui.Portrait(this);
        img.setBackground(Ui.box(this, Ui.PANEL, 0, 16));
        img.setClipToOutline(true);
        page.addView(img, Ui.lp(Ui.dp(this, 14)));
        stats = Ui.text(this, "", 14, Ui.MUTE);
        page.addView(stats, Ui.lp(Ui.dp(this, 8)));

        page.addView(Ui.text(this, "Style", 14, Ui.MUTE), Ui.lp(Ui.dp(this, 16)));
        page.addView(chips(Painter.STYLES, styleBtns, i -> { style = i; Days.prefs(this).edit().putInt("style_" + key, i).putInt("style", i).apply(); redraw(); }), Ui.lp(Ui.dp(this, 6)));
        String[] pn = new String[Painter.PALETTES.length];
        for (int i = 0; i < pn.length; i++) pn[i] = Painter.PALETTES[i].name;
        page.addView(Ui.text(this, "Colours", 14, Ui.MUTE), Ui.lp(Ui.dp(this, 12)));
        page.addView(chips(pn, palBtns, i -> { palette = i; Days.prefs(this).edit().putInt("pal_" + key, i).putInt("pal", i).apply(); redraw(); }), Ui.lp(Ui.dp(this, 6)));

        LinearLayout acts = Ui.row(this);
        Button save = Ui.button(this, "Save to Photos", Ui.ACCENT, 0xFF111111, 0);
        Button share = Ui.button(this, "Share", Ui.PANEL, Ui.INK, Ui.LINE);
        acts.addView(save, Ui.weight(0));
        acts.addView(share, Ui.weight(Ui.dp(this, 10)));
        page.addView(acts, Ui.lp(Ui.dp(this, 20)));
        save.setOnClickListener(v -> export(false));
        share.setOnClickListener(v -> export(true));
        msg = Ui.text(this, "", 14, Ui.ACCENT);
        page.addView(msg, Ui.lp(Ui.dp(this, 8)));

        Button del = Ui.button(this, "Delete this day", Ui.BG, Ui.STOP, Ui.LINE);
        del.setOnClickListener(v -> confirmDelete());
        page.addView(del, Ui.lp(Ui.dp(this, 28)));
        styleChips();
        return scroll;
    }

    interface Pick { void on(int i); }

    private View chips(String[] names, List<Button> into, Pick pick) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = Ui.row(this);
        for (int i = 0; i < names.length; i++) {
            Button b = Ui.chip(this, names[i]);
            final int idx = i;
            b.setOnClickListener(v -> { pick.on(idx); styleChips(); });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) l.leftMargin = Ui.dp(this, 8);
            r.addView(b, l);
            into.add(b);
        }
        hs.addView(r);
        return hs;
    }

    private void styleChips() {
        for (int i = 0; i < styleBtns.size(); i++) Ui.chipOn(this, styleBtns.get(i), i == style);
        for (int i = 0; i < palBtns.size(); i++) Ui.chipOn(this, palBtns.get(i), i == palette);
    }

    private void redraw() {
        if (track == null) return;
        int id = ++drawId, st = style, pl = palette;
        boolean miles = Days.miles(this);
        Track t = track;
        worker.execute(() -> {
            if (id != drawId) return;
            Bitmap b = Days.render(t, 1080, 1350, st, pl, true, miles);
            handler.post(() -> { if (id == drawId) img.setImageBitmap(b); });
        });
    }

    /** Renders a large copy into Pictures/Day in Colours, then optionally opens the share sheet. */
    private void export(boolean share) {
        if (track == null) return;
        msg.setText(share ? "Getting it ready…" : "Saving…");
        int st = style, pl = palette;
        boolean miles = Days.miles(this);
        Track t = track;
        worker.execute(() -> {
            Uri uri = null;
            try {
                Bitmap b = Days.render(t, 2160, 2700, st, pl, true, miles);
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, "day-in-colours-" + key + "-" + Painter.STYLES[st].toLowerCase() + ".png");
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Day in Colours");
                uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    try (OutputStream o = getContentResolver().openOutputStream(uri)) {
                        if (o == null || !b.compress(Bitmap.CompressFormat.PNG, 100, o)) uri = null;
                    }
                }
            } catch (Exception e) {
                uri = null;
            }
            final Uri done = uri;
            handler.post(() -> {
                if (done == null) { msg.setText("Couldn't save the picture."); return; }
                if (!share) { msg.setText("Saved to Photos, in the \"Day in Colours\" album."); return; }
                msg.setText("");
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("image/png");
                send.putExtra(Intent.EXTRA_STREAM, done);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(send, "Share your day"));
            });
        });
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Delete this day?")
                .setMessage("Its route and painting will be gone for good. Pictures you already saved to Photos stay.")
                .setNegativeButton("Keep it", null)
                .setPositiveButton("Delete", (d, w) -> {
                    if (Days.today().equals(key) && RecordService.running) {
                        startService(new Intent(this, RecordService.class).setAction(RecordService.ACT_STOP));
                    }
                    if (!Days.file(this, key).delete()) { msg.setText("Couldn't delete it."); return; }
                    finish();
                })
                .show();
    }
}
