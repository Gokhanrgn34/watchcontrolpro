package com.gokhan.watchcontrol;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;

/** Koruma modu: kalıcı bildirimle çalışır. */
public class GuardService extends Service implements SensorEventListener, LocationListener {
    static volatile boolean running;
    private long armedAt;
    private PowerManager.WakeLock wake;

    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Store.is(c, "chargerAlarm")) trigger("Şarj kablosu çıkarıldı");
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @SuppressLint({"MissingPermission", "WakelockTimeout"})
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String cmd = intent == null ? null : intent.getStringExtra("cmd");
        if ("disarm".equals(cmd)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running && "refresh".equals(cmd)) foreground();
        if (!running) {
            if (!foreground()) { stopSelf(); return START_NOT_STICKY; }
            running = true;
            armedAt = System.currentTimeMillis();
            wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wcp:guard");
            wake.acquire();
            registerReceiver(power, new IntentFilter(Intent.ACTION_POWER_DISCONNECTED));
            SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
            Sensor acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (acc != null) sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_NORMAL);
            if (Device.has(this, Manifest.permission.ACCESS_FINE_LOCATION)) {
                LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
                for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER})
                    if (lm.getAllProviders().contains(p)) lm.requestLocationUpdates(p, 60_000, 25, this);
            }
            Store.log(this, "Koruma modu açıldı");
        }
        if (cmd != null) command(cmd);
        return START_NOT_STICKY;
    }

    private boolean foreground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("guard", "Koruma modu", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent off = PendingIntent.getService(this, 2, new Intent(this, GuardService.class).putExtra("cmd", "disarm"),
                PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "guard").setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Koruma modu açık")
                .setContentText("Saatiniz bu telefona uzaktan erişebilir")
                .setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Kapat", off).build()).build();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                int type = 0;
                if (Device.has(this, Manifest.permission.ACCESS_FINE_LOCATION)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
                if (Build.VERSION.SDK_INT >= 30) {
                    if (Device.has(this, Manifest.permission.CAMERA)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                    if (Device.has(this, Manifest.permission.RECORD_AUDIO)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                }
                if (type == 0 && Build.VERSION.SDK_INT >= 34) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
                startForeground(1, n, type);
            } else {
                startForeground(1, n);
            }
            return true;
        } catch (Exception e) {
            Store.log(this, "Koruma başlatılamadı: " + e.getMessage());
            return false;
        }
    }

    private void command(String cmd) {
        switch (cmd) {
            case "photo_back": Capture.photo(this, false); break;
            case "photo_front": Capture.photo(this, true); break;
            case "video": Capture.video(this); break;
            case "audio": Capture.audio(this); break;
            case "live_start": Capture.liveStart(this); break;
            case "disconnect": disconnected(); break;
            default: break;
        }
    }

    private void disconnected() {
        Location l = Device.location(this);
        if (l != null) Store.saveLocation(this, l, "Saat bağlantısı koptu");
        String zone = Store.zoneOf(this, l);
        if (!Store.is(this, "linkAlarm")) return;
        if (zone != null) Store.log(this, "Bağlantı koptu; güvenilir bölgede (" + zone + "), alarm yok");
        else Device.alarm(this, "Saat ile bağlantı koptu");
    }

    private void trigger(String reason) {
        String zone = Store.zoneOf(this, Device.location(this));
        if (zone != null) { Store.log(this, reason + " (güvenilir bölge: " + zone + ")"); return; }
        Device.alarm(this, reason);
        Link.reply(this, "⚠ " + reason);
    }

    @Override public void onSensorChanged(SensorEvent e) {
        if (!Store.is(this, "motionAlarm") || System.currentTimeMillis() - armedAt < 10_000) return;
        double g = Math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]);
        if (Math.abs(g - SensorManager.GRAVITY_EARTH) > 3.5) {
            armedAt = System.currentTimeMillis() + 20_000;
            trigger("Telefon hareket ettirildi");
        }
    }

    @Override public void onAccuracyChanged(Sensor s, int a) {}
    @Override public void onLocationChanged(Location l) { Store.saveLocation(this, l, "Koruma modu"); }
    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}

    @Override public void onDestroy() {
        if (running) {
            running = false;
            unregisterReceiver(power);
            ((SensorManager) getSystemService(SENSOR_SERVICE)).unregisterListener(this);
            ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(this);
            if (wake != null && wake.isHeld()) wake.release();
            Capture.stopLive();
            Store.log(this, "Koruma modu kapatıldı");
        }
        super.onDestroy();
    }
}
