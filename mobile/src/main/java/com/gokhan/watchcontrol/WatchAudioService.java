package com.gokhan.watchcontrol;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import com.gokhan.watchcontrol.shared.Protocol;

/** Saatten gelen canlı sesi dinlerken telefon tarafında görünen kalıcı bildirim. */
public class WatchAudioService extends Service {
    static volatile boolean active;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "stop".equals(intent.getAction())) {
            active = false;
            Link.toWatch(this, Protocol.LISTEN_STOP);
            stopSelf();
            return START_NOT_STICKY;
        }
        active = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("watchaudio", "Saat sesi", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 3,
                new Intent(this, WatchAudioService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "watchaudio").setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Saat sesi dinleniyor").setContentText("Kayıt da alınıyor, süre sınırı yok")
                .setOngoing(true).addAction(new Notification.Action.Builder(null, "Durdur", stop).build()).build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(11, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(11, n);
        } catch (Exception e) {
            active = false;
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        active = false;
        super.onDestroy();
    }
}
