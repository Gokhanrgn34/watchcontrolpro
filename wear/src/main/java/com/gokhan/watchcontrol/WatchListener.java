package com.gokhan.watchcontrol;

import android.os.Build;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.VibrationEffect;
import android.os.Vibrator;
import com.gokhan.watchcontrol.shared.Protocol;
import com.google.android.gms.wearable.CapabilityInfo;
import com.google.android.gms.wearable.MessageEvent;
import com.google.android.gms.wearable.WearableListenerService;
import java.nio.charset.StandardCharsets;

/** Uygulama kapalıyken de tema, uyarı ve bağlantı kopmasını yakalar. */
public class WatchListener extends WearableListenerService {
    @Override public void onMessageReceived(MessageEvent e) {
        if (e.getPath().startsWith(Protocol.PCMD)) {
            String cmd = e.getPath().substring(Protocol.PCMD.length());
            Intent i = new Intent(this, WatchGuardService.class).putExtra("cmd", cmd);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        } else if (Protocol.THEME.equals(e.getPath()) && e.getData().length > 0) {
            getSharedPreferences("wcp", MODE_PRIVATE).edit().putInt("theme", e.getData()[0]).apply();
        } else if (Protocol.REPLY.equals(e.getPath())) {
            String s = new String(e.getData(), StandardCharsets.UTF_8);
            if (s.startsWith("⚠")) alert("Telefon uyarısı", s);
        }
    }

    @Override public void onCapabilityChanged(CapabilityInfo info) {
        if (Protocol.CAP_PHONE.equals(info.getName()) && info.getNodes().isEmpty())
            alert("Telefon bağlantısı koptu", "Telefonunuzu yanınıza aldığınızdan emin olun");
    }

    private void alert(String title, String text) {
        ((Vibrator) getSystemService(VIBRATOR_SERVICE))
                .vibrate(VibrationEffect.createWaveform(new long[]{0, 400, 200, 400}, -1));
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("alert", "Uyarılar", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, WatchActivity.class), PendingIntent.FLAG_IMMUTABLE);
        nm.notify(1, new Notification.Builder(this, "alert").setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title).setContentText(text).setContentIntent(pi).setAutoCancel(true).build());
    }
}
