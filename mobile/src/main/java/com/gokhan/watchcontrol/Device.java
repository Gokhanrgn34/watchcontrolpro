package com.gokhan.watchcontrol;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.ConsumerIrManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.telephony.SmsManager;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;

/** Telefon donanımıyla ilgili işlemler. */
final class Device {
    private Device() {}

    static final Handler main = new Handler(Looper.getMainLooper());

    static boolean has(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    static int battery(Context c) {
        BatteryManager b = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        return b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    static boolean charging(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i != null && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    static String network(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities n = cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (n == null) return "İnternet yok";
        if (n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
        if (n.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobil veri";
        return "Bağlı";
    }

    static String status(Context c) {
        return "Pil %" + battery(c) + (charging(c) ? " (şarjda)" : "") + "\n" + network(c)
                + "\nKoruma: " + (GuardService.running ? "AÇIK" : "kapalı");
    }

    @SuppressWarnings("deprecation")
    static String wifiDetails(Context c) {
        StringBuilder s = new StringBuilder("Bağlantı: ").append(network(c));
        WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiInfo i = w.getConnectionInfo();
        if (i != null && i.getNetworkId() != -1 || i != null && i.getRssi() > -127) {
            s.append("\nAğ adı: ").append(i.getSSID().replace("\"", ""))
             .append("\nSinyal: ").append(i.getRssi()).append(" dBm")
             .append("\nBağlantı hızı: ").append(i.getLinkSpeed()).append(" Mbps")
             .append("\nFrekans: ").append(i.getFrequency()).append(" MHz");
        }
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network n = cm.getActiveNetwork();
        LinkProperties lp = n == null ? null : cm.getLinkProperties(n);
        if (lp != null) {
            lp.getLinkAddresses().forEach(a -> s.append("\nIP: ").append(a.getAddress().getHostAddress()));
            lp.getRoutes().forEach(r -> {
                if (r.isDefaultRoute() && r.getGateway() != null)
                    s.append("\nAğ geçidi: ").append(r.getGateway().getHostAddress());
            });
            lp.getDnsServers().forEach(d -> s.append("\nDNS: ").append(d.getHostAddress()));
        }
        return s.toString();
    }

    /** Arka planda çağrılmalı. Gecikme ve indirme hızı ölçer. */
    static String netTest() {
        try {
            long t = System.nanoTime();
            try (Socket s = new Socket()) { s.connect(new InetSocketAddress("1.1.1.1", 443), 4000); }
            long ping = (System.nanoTime() - t) / 1_000_000;
            HttpURLConnection h = (HttpURLConnection) new URL("https://speed.cloudflare.com/__down?bytes=8000000").openConnection();
            h.setConnectTimeout(5000);
            h.setReadTimeout(8000);
            long start = System.nanoTime(), total = 0;
            try (InputStream in = h.getInputStream()) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0 && System.nanoTime() - start < 10_000_000_000L) total += n;
            }
            double sec = (System.nanoTime() - start) / 1e9;
            return String.format("Gecikme: %d ms\nİndirme: %.1f Mbps", ping, total * 8 / sec / 1e6);
        } catch (Exception e) {
            return "Test başarısız: " + e.getMessage();
        }
    }

    // ---- Alarm / telefonu bul ----
    private static Ringtone ring;
    private static int oldVolume = -1;
    private static boolean blink;
    private static Context alarmContext;
    private static final Runnable autoStop = () -> { if (alarmContext != null) stopAlarm(alarmContext); };

    static synchronized void alarm(Context context, String reason) {
        Context c = context.getApplicationContext();
        Store.log(c, "Alarm: " + reason);
        notify(c, 7, "Alarm çalıyor", reason + " — durdurmak için dokunun", true);
        if (ring != null) return;
        alarmContext = c;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        oldVolume = am.getStreamVolume(AudioManager.STREAM_ALARM);
        try { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0); }
        catch (SecurityException ignored) {}
        ring = RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (ring == null) return;
        ring.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
        if (Build.VERSION.SDK_INT >= 28) ring.setLooping(true);
        ring.play();
        Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        v.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 300}, 0));
        blink = true;
        flash(c, false);
        main.postDelayed(autoStop, 120_000);
    }

    private static void flash(Context c, boolean on) {
        if (!blink) { torch(c, false); return; }
        torch(c, on);
        main.postDelayed(() -> flash(c, !on), 400);
    }

    static synchronized void stopAlarm(Context context) {
        Context c = context.getApplicationContext();
        blink = false;
        main.removeCallbacks(autoStop);
        if (ring != null) {
            ring.stop();
            ring = null;
            ((Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE)).cancel();
            try {
                ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).setStreamVolume(AudioManager.STREAM_ALARM, oldVolume, 0);
            } catch (Exception ignored) {}
        }
        torch(c, false);
        c.getSystemService(NotificationManager.class).cancel(7);
    }

    static boolean torchOn;

    static boolean torch(Context c, boolean on) {
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            for (String id : m.getCameraIdList()) {
                if (Boolean.TRUE.equals(m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                    m.setTorchMode(id, on);
                    torchOn = on;
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    static void notify(Context c, int id, String title, String text, boolean urgent) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        String ch = urgent ? "alert" : "info";
        nm.createNotificationChannel(new NotificationChannel(ch, urgent ? "Uyarılar" : "Bilgi",
                urgent ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent pi = PendingIntent.getActivity(c, id,
                new Intent(c, MainActivity.class).putExtra("stopAlarm", id == 7).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(id, new Notification.Builder(c, ch).setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title).setContentText(text).setContentIntent(pi).setAutoCancel(true).build());
    }

    @SuppressLint("MissingPermission")
    static Location location(Context c) {
        if (!has(c, Manifest.permission.ACCESS_FINE_LOCATION) && !has(c, Manifest.permission.ACCESS_COARSE_LOCATION)) return null;
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {}
        }
        return best;
    }

    static String mapsLink(Location l) {
        return l == null ? "konum alınamadı" : "https://maps.google.com/?q=" + l.getLatitude() + "," + l.getLongitude();
    }

    static void open(Context c, String uri) {
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { android.widget.Toast.makeText(c, "Bunu açacak uygulama yok", android.widget.Toast.LENGTH_SHORT).show(); }
    }

    /** Acil kişiye konumlu SMS gönderir. */
    @SuppressWarnings("deprecation")
    static String sos(Context c) {
        String number = Store.str(c, "sosNumber");
        Location l = location(c);
        if (l != null) Store.saveLocation(c, l, "SOS");
        Store.log(c, "SOS tetiklendi");
        notify(c, 9, "SOS", "Acil durum başlatıldı", true);
        if (number.isEmpty()) return "Telefonda acil kişi numarası yok";
        if (!has(c, Manifest.permission.SEND_SMS)) return "SMS izni verilmemiş";
        try {
            SmsManager sms = SmsManager.getDefault();
            String msg = "ACİL DURUM! Yardıma ihtiyacım var. Konumum: " + mapsLink(l);
            sms.sendMultipartTextMessage(number, null, sms.divideMessage(msg), null, null);
            return "SOS mesajı gönderime verildi: " + number;
        } catch (Exception e) {
            return "SMS gönderilemedi: " + e.getMessage();
        }
    }

    // ---- Kızılötesi kumanda ----
    static final String[] TV = {"Samsung", "LG", "Sony"};
    static final String[] IR_KEYS = {"power", "vol_up", "vol_down", "mute", "ch_up", "ch_down"};
    static final String[] IR_NAMES = {"Güç", "Ses +", "Ses −", "Sessiz", "Kanal +", "Kanal −"};

    static String ir(Context c, String key) {
        ConsumerIrManager m = (ConsumerIrManager) c.getSystemService(Context.CONSUMER_IR_SERVICE);
        if (m == null || !m.hasIrEmitter()) return "Bu telefonda kızılötesi verici yok";
        int k = java.util.Arrays.asList(IR_KEYS).indexOf(key);
        if (k < 0) return "Bilinmeyen tuş";
        int tv = Store.p(c).getInt("tv", 0);
        if (tv == 2) {
            int[] cmd = {21, 18, 19, 20, 16, 17};
            m.transmit(40000, sony(cmd[k]));
        } else if (tv == 1) {
            int[] cmd = {0x08, 0x02, 0x03, 0x09, 0x00, 0x01};
            m.transmit(38000, nec(9000, 0x04, 0xFB, cmd[k]));
        } else {
            int[] cmd = {0x02, 0x07, 0x0B, 0x0F, 0x12, 0x10};
            m.transmit(38000, nec(4500, 0x07, 0x07, cmd[k]));
        }
        return TV[tv] + " TV: " + IR_NAMES[k] + " gönderildi";
    }

    private static int[] nec(int header, int a1, int a2, int cmd) {
        int data = a1 | a2 << 8 | cmd << 16 | (~cmd & 0xFF) << 24;
        int[] p = new int[67];
        p[0] = header;
        p[1] = 4500;
        for (int i = 0; i < 32; i++) {
            p[2 + i * 2] = 560;
            p[3 + i * 2] = (data >>> i & 1) == 1 ? 1690 : 560;
        }
        p[66] = 560;
        return p;
    }

    private static int[] sony(int cmd) {
        int data = cmd | 1 << 7;
        int[] one = new int[26];
        one[0] = 2400;
        one[1] = 600;
        for (int i = 0; i < 12; i++) {
            one[2 + i * 2] = (data >>> i & 1) == 1 ? 1200 : 600;
            one[3 + i * 2] = 600;
        }
        one[25] = 20000;
        int[] p = new int[26 * 3];
        for (int r = 0; r < 3; r++) System.arraycopy(one, 0, p, r * 26, 26);
        return p;
    }
}
