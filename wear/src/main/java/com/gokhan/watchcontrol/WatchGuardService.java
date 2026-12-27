package com.gokhan.watchcontrol;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import com.gokhan.watchcontrol.shared.Protocol;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.ChannelClient;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/**
 * Telefonun isteğiyle saat mikrofonunu ve/veya konumunu telefona aktarır. Süre sınırı yoktur;
 * yalnızca telefondan durdurulunca veya bu saatten elle durdurulunca biter. Bağlantı geçici
 * olarak kesilirse (Bluetooth/Wi-Fi/internet) birkaç saniyede bir kendiliğinden yeniden dener.
 */
public class WatchGuardService extends Service implements LocationListener {
    private static final ExecutorService io = Executors.newCachedThreadPool();
    static volatile boolean listening, tracking;
    private PowerManager.WakeLock wake;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String cmd = intent == null ? null : intent.getStringExtra("cmd");
        if ("stop_all".equals(cmd)) {
            listening = false;
            stopLocationInternal();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Protocol.LISTEN_STOP.equals(cmd)) { listening = false; return afterStop(); }
        if (Protocol.LOC_STOP.equals(cmd)) { stopLocationInternal(); return afterStop(); }
        if (!foreground()) { stopSelf(); return START_NOT_STICKY; }
        if (Protocol.LISTEN_START.equals(cmd) && !listening) { listening = true; io.execute(this::streamAudio); }
        if (Protocol.LOC_START.equals(cmd) && !tracking) startLocationInternal();
        return START_STICKY;
    }

    private int afterStop() {
        if (!listening && !tracking) stopSelf(); else foreground();
        return START_NOT_STICKY;
    }

    private boolean foreground() {
        if (wake == null) {
            wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wcp:watchguard");
            wake.acquire();
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("watch", "Uzaktan izleme", NotificationManager.IMPORTANCE_LOW));
        String text = listening && tracking ? "Ses ve konum telefona aktarılıyor"
                : listening ? "Ses telefona aktarılıyor" : "Konum telefona aktarılıyor";
        PendingIntent stopAll = PendingIntent.getService(this, 2,
                new Intent(this, WatchGuardService.class).putExtra("cmd", "stop_all"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "watch").setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Uzaktan izleme açık").setContentText(text).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Tümünü durdur", stopAll).build()).build();
        try {
            int type = 0;
            if (listening) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            if (tracking) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
            if (type == 0) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
            startForeground(2, n, type);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void streamAudio() {
        AudioRecord rec = null;
        try {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
            int min = AudioRecord.getMinBufferSize(Protocol.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(MediaRecorder.AudioSource.MIC, Protocol.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 6400));
            rec.startRecording();
            byte[] buf = new byte[3200];
            ChannelClient cc = Wearable.getChannelClient(this);
            while (listening) {
                Node target = null;
                try {
                    for (Node n : Tasks.await(Wearable.getNodeClient(this).getConnectedNodes())) { target = n; break; }
                } catch (Exception ignored) {}
                if (target == null) { Thread.sleep(2000); continue; }
                ChannelClient.Channel ch = null;
                try {
                    ch = Tasks.await(cc.openChannel(target.getId(), Protocol.LIVE_FROM_WATCH));
                    try (OutputStream out = Tasks.await(cc.getOutputStream(ch))) {
                        while (listening) {
                            int r = rec.read(buf, 0, buf.length);
                            if (r > 0) { out.write(buf, 0, r); out.flush(); }
                        }
                    }
                } catch (Exception e) {
                    if (listening) Thread.sleep(2000); // bağlantı koptu, yeniden dene
                } finally {
                    if (ch != null) try { cc.close(ch); } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (rec != null) { try { rec.stop(); } catch (Exception ignored) {} rec.release(); }
            afterStop();
        }
    }

    @SuppressLint("MissingPermission")
    private void startLocationInternal() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        tracking = true;
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER})
            if (lm.getAllProviders().contains(p)) lm.requestLocationUpdates(p, 5000, 0, this);
    }

    private void stopLocationInternal() {
        tracking = false;
        ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(this);
    }

    @Override public void onLocationChanged(Location l) {
        io.execute(() -> {
            try {
                JSONObject o = new JSONObject().put("lat", l.getLatitude()).put("lon", l.getLongitude())
                        .put("acc", l.getAccuracy()).put("speed", l.getSpeed()).put("time", System.currentTimeMillis());
                byte[] data = o.toString().getBytes(StandardCharsets.UTF_8);
                for (Node n : Tasks.await(Wearable.getNodeClient(this).getConnectedNodes()))
                    Tasks.await(Wearable.getMessageClient(this).sendMessage(n.getId(), Protocol.LOC, data));
            } catch (Exception ignored) {}
        });
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}

    @Override public void onDestroy() {
        listening = false;
        stopLocationInternal();
        if (wake != null && wake.isHeld()) wake.release();
        super.onDestroy();
    }
}
