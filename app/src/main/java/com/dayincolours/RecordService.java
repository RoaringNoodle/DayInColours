package com.dayincolours;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;

/** Records your route in the background, one point every couple of seconds, into today's file. */
public class RecordService extends Service implements LocationListener {
    static final String ACT_START = "com.dayincolours.START", ACT_STOP = "com.dayincolours.STOP";
    private static final String CHANNEL = "rec";

    static volatile boolean running = false;
    static volatile int points = 0;
    static volatile long lastFix = 0;
    static volatile String problem = null;

    private BufferedWriter out;
    private String outKey;
    private int unflushed;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (!ACT_START.equals(a) || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            stop();
            return START_NOT_STICKY;
        }
        foreground();
        if (!running) {
            problem = null;
            points = 0;
            try {
                ((LocationManager) getSystemService(LOCATION_SERVICE))
                        .requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, this, Looper.getMainLooper());
                running = true;
            } catch (SecurityException | IllegalArgumentException e) {
                problem = "Couldn't start GPS on this phone.";
                stop();
            }
        }
        return START_NOT_STICKY;
    }

    private void foreground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Recording your ride", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, RecordService.class).setAction(ACT_STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Painting your day")
                .setContentText("Recording your route. Stop when your shift ends.")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder((Icon) null, "Stop", stop).build())
                .build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
    }

    @Override public void onLocationChanged(Location loc) {
        if (loc.hasAccuracy() && loc.getAccuracy() > 35f) return; // too vague to draw with
        long t = loc.getTime() > 0 ? loc.getTime() : System.currentTimeMillis();
        String key = Days.dateOf(t); // a ride past midnight starts a new day
        try {
            if (out == null || !key.equals(outKey)) {
                closeFile();
                out = new BufferedWriter(new FileWriter(Days.file(this, key), true));
                outKey = key;
            }
            out.write(Track.line(t, loc.getLatitude(), loc.getLongitude(), loc.hasSpeed() ? loc.getSpeed() : -1f));
            if (++unflushed >= 5) { out.flush(); unflushed = 0; }
            points++;
            lastFix = System.currentTimeMillis();
        } catch (IOException e) {
            problem = "Couldn't save your route: is the phone full?";
        }
    }

    // Older Android versions call these, so they must exist.
    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
    @Override public void onProviderEnabled(String provider) { problem = null; }
    @Override public void onProviderDisabled(String provider) { problem = "Location is turned off in your phone's settings."; }

    private void closeFile() {
        if (out == null) return;
        try { out.close(); } catch (IOException ignored) { }
        out = null;
    }

    private void stop() {
        if (running) ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(this);
        running = false;
        closeFile();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onDestroy() {
        if (running) stop();
        super.onDestroy();
    }
}
