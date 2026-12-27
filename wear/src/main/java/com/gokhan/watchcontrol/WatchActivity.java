package com.gokhan.watchcontrol;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.gokhan.watchcontrol.shared.Protocol;
import com.gokhan.watchcontrol.shared.Theme;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.ChannelClient;
import com.google.android.gms.wearable.MessageClient;
import com.google.android.gms.wearable.MessageEvent;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

public class WatchActivity extends Activity implements MessageClient.OnMessageReceivedListener,
        SensorEventListener, LocationListener {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newCachedThreadPool();
    private Theme t;
    private LinearLayout page;
    private ScrollView scroll;
    private String screen = "home";
    private TextView sensorView;
    private byte[] lastPhoto;
    private Dial dial;
    private int heart, steps, sosLeft;
    private FrameLayout root;
    private View popup;
    private float downX, downY;
    private boolean swiped;

    private final Runnable noReply = () -> popup("Telefondan yanıt yok.\nTelefonda Watch Control Pro'yu bir kez açın ve pil kısıtlamasını kaldırın.", null);

    private final ChannelClient.ChannelCallback live = new ChannelClient.ChannelCallback() {
        @Override public void onChannelOpened(ChannelClient.Channel ch) {
            if (Protocol.LIVE_CHANNEL.equals(ch.getPath())) io.execute(() -> play(ch));
        }
    };

    private final Runnable sosTick = new Runnable() {
        @Override public void run() {
            if (--sosLeft <= 0) {
                buzz(600);
                show("home");
                send(Protocol.SOS, "");
            } else {
                buzz(80);
                show("sos");
                main.postDelayed(this, 1000);
            }
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String s = getIntent().getStringExtra("screen");
        show(s == null ? "home" : s);
    }

    @Override protected void onResume() {
        super.onResume();
        Wearable.getMessageClient(this).addListener(this);
        Wearable.getChannelClient(this).registerChannelCallback(live);
        show(screen);
    }

    @Override protected void onPause() {
        super.onPause();
        Wearable.getMessageClient(this).removeListener(this);
        stopSensors();
        cancelSos();
    }

    @Override protected void onDestroy() {
        Wearable.getChannelClient(this).unregisterChannelCallback(live);
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (popup != null) { closePopup(); return; }
        cancelSos();
        if (screen.equals("home")) finish();
        else show("home");
    }

    /** Sağa kaydırınca bir önceki ekrana döner. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            swiped = false;
        } else if (!swiped && e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float dx = e.getX() - downX;
            if (dx > dp(60) && dx > 2 * Math.abs(e.getY() - downY)) {
                swiped = true;
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                onBackPressed();
                return true;
            }
        }
        return swiped || super.dispatchTouchEvent(e);
    }

    /** Cevabı kaydırma konumundan bağımsız, tüm ekranı kaplayan kartta gösterir. */
    private void popup(String message, byte[] jpeg) {
        closePopup();
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.setBackgroundColor(t.bg);
        s.setClickable(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(22), dp(30), dp(22), dp(40));
        if (jpeg != null) {
            ImageView image = new ImageView(this);
            image.setImageBitmap(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length));
            image.setAdjustViewBounds(true);
            box.addView(image, new LinearLayout.LayoutParams(-1, -2));
        }
        TextView m = text(message, 14, t.text);
        m.setPadding(0, dp(8), 0, dp(12));
        box.addView(m, new LinearLayout.LayoutParams(-1, -2));
        TextView ok = text("Tamam", 14, contrast(t.accent));
        GradientDrawable g = new GradientDrawable();
        g.setColor(t.accent);
        g.setCornerRadius(dp(24));
        ok.setBackground(g);
        ok.setOnClickListener(v -> closePopup());
        box.addView(ok, new LinearLayout.LayoutParams(dp(110), dp(44)));
        s.addView(box);
        popup = s;
        root.addView(s);
    }

    private void closePopup() {
        if (popup != null) root.removeView(popup);
        popup = null;
    }

    private void cancelSos() {
        main.removeCallbacks(sosTick);
        if (screen.equals("sos")) show("home");
    }

    // ---------------- iletişim ----------------
    private void send(String cmd, String arg) {
        popup("Telefona gönderiliyor…", null);
        main.removeCallbacks(noReply);
        main.postDelayed(noReply, 8000);
        io.execute(() -> {
            try {
                List<Node> nodes = Tasks.await(Wearable.getNodeClient(this).getConnectedNodes());
                if (nodes.isEmpty()) { say("Telefon bağlı değil"); return; }
                for (Node n : nodes)
                    Tasks.await(Wearable.getMessageClient(this).sendMessage(n.getId(), Protocol.CMD + cmd,
                            arg.getBytes(StandardCharsets.UTF_8)));
            } catch (Exception e) {
                say("Gönderilemedi");
            }
        });
    }

    private void say(String s) {
        main.post(() -> {
            main.removeCallbacks(noReply);
            popup(s, null);
        });
    }

    @Override public void onMessageReceived(MessageEvent e) {
        byte[] data = e.getData();
        if (Protocol.REPLY.equals(e.getPath())) {
            say(new String(data, StandardCharsets.UTF_8));
            buzz(40);
        } else if (Protocol.THUMB.equals(e.getPath())) {
            main.post(() -> {
                lastPhoto = data;
                popup("Fotoğraf telefona kaydedildi", data);
            });
        } else if (Protocol.THEME.equals(e.getPath()) && data.length > 0) {
            getSharedPreferences("wcp", MODE_PRIVATE).edit().putInt("theme", data[0]).apply();
            main.post(() -> show(screen));
        }
    }

    private void play(ChannelClient.Channel ch) {
        AudioTrack track = null;
        try (InputStream in = Tasks.await(Wearable.getChannelClient(this).getInputStream(ch))) {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(Protocol.SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(12800).build();
            track.play();
            say("🔊 Canlı ses dinleniyor\nKapatmak için Güvenlik → Canlı ses kapat");
            byte[] buf = new byte[3200];
            int n;
            while ((n = in.read(buf)) > 0) track.write(buf, 0, n);
        } catch (Exception ignored) {
        } finally {
            if (track != null) track.release();
        }
    }

    // ---------------- arayüz ----------------
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void buzz(int ms) {
        ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
    }

    private void add(View v, int h, int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, h);
        l.topMargin = dp(top);
        page.addView(v, l);
    }

    private TextView text(String s, float size, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private TextView button(String label, int fill, Runnable action) {
        TextView b = text(label, 14, (fill == t.card) ? t.text : contrast(fill));
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(26));
        if (fill == t.card) g.setStroke(dp(1), (t.accent & 0xFFFFFF) | 0x66000000);
        b.setBackground(g);
        b.setPadding(dp(8), dp(6), dp(8), dp(6));
        b.setMinHeight(dp(48));
        b.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            action.run();
        });
        add(b, -2, 6);
        return b;
    }

    private static int contrast(int c) {
        return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10 > 150 ? 0xFF10131A : 0xFFFFFFFF;
    }

    private void command(String label, String cmd) {
        button(label, t.card, () -> {
            send(cmd, "");
        });
    }

    private void show(String name) {
        boolean same = name.equals(screen);
        int keep = same && scroll != null ? scroll.getScrollY() : 0;
        screen = name;
        stopSensors();
        t = Theme.get(getSharedPreferences("wcp", MODE_PRIVATE).getInt("theme", 0));
        dial = null;
        sensorView = null;
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(t.bg);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(22), dp(18), dp(52));
        scroll.addView(page);
        // döner çerçeve ile kaydırma
        scroll.setFocusableInTouchMode(true);
        scroll.setOnGenericMotionListener((v, ev) -> {
            if (ev.getAction() != MotionEvent.ACTION_SCROLL || !ev.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) return false;
            float d = -ev.getAxisValue(MotionEvent.AXIS_SCROLL) * ViewConfiguration.get(this).getScaledVerticalScrollFactor();
            scroll.scrollBy(0, Math.round(d));
            return true;
        });
        popup = null;
        root = new FrameLayout(this);
        root.addView(scroll);
        setContentView(root);
        scroll.requestFocus();

        if (!name.equals("home") && !name.equals("sos")) add(text(title(name), 16, t.accent), -2, 0);
        if (!name.equals("home") && !name.equals("sos")) button("‹ Geri", t.card, () -> show("home"));

        switch (name) {
            case "sos":
                add(text("SOS", 34, 0xFFFF4444), -2, 4);
                add(text(sosLeft + " sn sonra gönderilecek", 14, t.text), -2, 2);
                button("İPTAL", t.accent, () -> {
                    cancelSos();
                    say("SOS iptal edildi");
                });
                break;
            case "phone":
                command("📍 Telefonu bul", Protocol.FIND);
                command("⏹ Durdur", Protocol.STOP);
                command("ℹ Telefon durumu", Protocol.STATUS);
                command("🔦 Flaş aç / kapat", Protocol.TORCH);
                command("🌐 İnternet testi", Protocol.NETTEST);
                command("✓ Bağlantı testi", Protocol.PING);
                break;
            case "guard":
                if (lastPhoto != null) button("🖼 Son fotoğraf", t.accent, () -> popup("Son fotoğraf", lastPhoto));
                add(text("Kamera ve ses için önce telefonda Güvenlik ekranından izinleri açıp Korumayı başlatın.", 11, t.sub), -2, 4);
                command("📷 Arka fotoğraf", Protocol.PHOTO_BACK);
                command("🤳 Ön fotoğraf", Protocol.PHOTO_FRONT);
                command("🎬 Video 20 sn", Protocol.VIDEO);
                command("🎙 Ses kaydı 30 sn", Protocol.AUDIO);
                command("🔊 Canlı ses aç", Protocol.LIVE_START);
                command("🔇 Canlı ses kapat", Protocol.LIVE_STOP);
                command("🔔 Alarm çal", Protocol.FIND);
                command("⏹ Alarmı durdur", Protocol.STOP);
                if (WatchGuardService.listening || WatchGuardService.tracking)
                    add(text("Telefon " + (WatchGuardService.listening && WatchGuardService.tracking ? "sesi ve konumu"
                            : WatchGuardService.listening ? "sesi" : "konumu") + " dinliyor", 11, t.accent2), -2, 6);
                if (!granted(android.Manifest.permission.RECORD_AUDIO) || !granted(android.Manifest.permission.ACCESS_FINE_LOCATION)) {
                    add(text("Telefondan dinleme/konum için bu saatte izin gerekir.", 11, t.sub), -2, 6);
                    button("İzinleri ver", t.card, () -> requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO,
                            android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION}, 4));
                }
                button("🛑 Uzaktan izlemeyi durdur (bu saatte)", t.card, () -> {
                    startService(new Intent(this, WatchGuardService.class).putExtra("cmd", "stop_all"));
                    say("İzleme durduruldu");
                });
                break;
            case "ir":
                String[][] keys = {{"🔴 Güç", "power"}, {"🔊 Ses +", "vol_up"}, {"🔉 Ses −", "vol_down"},
                        {"🔇 Sessiz", "mute"}, {"▲ Kanal +", "ch_up"}, {"▼ Kanal −", "ch_down"}};
                for (String[] k : keys) button(k[0], t.card, () -> send(Protocol.IR, k[1]));
                break;
            case "health":
                sensorView = text("Ölçülüyor…", 17, t.text);
                add(sensorView, -2, 8);
                button("Telefona kaydet", t.accent, () -> {
                    try {
                        send(Protocol.HEALTH, new JSONObject().put("hr", heart).put("steps", steps).toString());
                    } catch (Exception ignored) {}
                });
                startHealth();
                break;
            case "gps":
                sensorView = text("GPS bekleniyor…", 17, t.text);
                add(sensorView, -2, 8);
                startGps();
                break;
            default:
                dial = new Dial(this, t, ((BatteryManager) getSystemService(BATTERY_SERVICE))
                        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));
                add(dial, -2, 0);
                checkConnection();
                button("🆘 SOS", 0xFFD92D2D, () -> {
                    sosLeft = 6;
                    main.post(sosTick);
                });
                button("📍 Telefonu bul", t.accent, () -> send(Protocol.FIND, ""));
                button("🛡 Güvenlik", t.card, () -> show("guard"));
                button("📱 Telefon kontrolü", t.card, () -> show("phone"));
                button("🎤 Sesli komut", t.card, this::voice);
                button("📺 IR kumanda", t.card, () -> show("ir"));
                button("❤ Sağlık", t.card, () -> show("health"));
                button("🧭 GPS ve hız", t.card, () -> show("gps"));
                button("🎨 Tema: " + t.name, t.card, () -> {
                    int next = (getSharedPreferences("wcp", MODE_PRIVATE).getInt("theme", 0) + 1) % Theme.ALL.length;
                    getSharedPreferences("wcp", MODE_PRIVATE).edit().putInt("theme", next).apply();
                    show("home");
                });
        }
        if (keep > 0) scroll.post(() -> scroll.scrollTo(0, keep));
    }

    private static String title(String name) {
        switch (name) {
            case "phone": return "Telefon";
            case "guard": return "Güvenlik";
            case "ir": return "IR Kumanda";
            case "health": return "Sağlık";
            case "gps": return "GPS";
            default: return "";
        }
    }

    private void checkConnection() {
        Dial d = dial;
        io.execute(() -> {
            boolean ok = false;
            try { ok = !Tasks.await(Wearable.getNodeClient(this).getConnectedNodes()).isEmpty(); }
            catch (Exception ignored) {}
            boolean result = ok;
            main.post(() -> {
                d.connected = result;
                d.invalidate();
            });
        });
    }

    private void voice() {
        try {
            startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR"), 1);
        } catch (Exception e) {
            say("Konuşma tanıma yok");
        }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        List<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (r != null && !r.isEmpty()) {
            send(Protocol.VOICE, r.get(0));
        }
    }

    // ---------------- sensörler ----------------
    private boolean granted(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    private void startHealth() {
        if (!granted(Manifest.permission.BODY_SENSORS) || !granted(Manifest.permission.ACTIVITY_RECOGNITION)) {
            if (sensorView != null) sensorView.setText("Sensör izni gerekli");
            button("İzin ver", t.card, () -> requestPermissions(
                    new String[]{Manifest.permission.BODY_SENSORS, Manifest.permission.ACTIVITY_RECOGNITION}, 2));
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        for (int type : new int[]{Sensor.TYPE_HEART_RATE, Sensor.TYPE_STEP_COUNTER}) {
            Sensor s = sm.getDefaultSensor(type);
            if (s != null) sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    @SuppressLint("MissingPermission")
    private void startGps() {
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            button("Konum izni ver", t.card, () -> requestPermissions(
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 3));
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm.getAllProviders().contains(LocationManager.GPS_PROVIDER))
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
    }

    private void stopSensors() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ((SensorManager) getSystemService(SENSOR_SERVICE)).unregisterListener(this);
        ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(this);
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { show(screen); }

    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_HEART_RATE) heart = Math.round(e.values[0]);
        else steps = Math.round(e.values[0]);
        if (sensorView != null) sensorView.setText("❤ " + (heart > 0 ? heart : "--") + " atım/dk\n👟 " + steps + " adım");
    }

    @Override public void onAccuracyChanged(Sensor s, int a) {}

    @Override public void onLocationChanged(Location l) {
        if (sensorView != null)
            sensorView.setText(String.format("%.0f km/sa\n%.5f\n%.5f\nRakım %.0f m",
                    l.getSpeed() * 3.6f, l.getLatitude(), l.getLongitude(), l.getAltitude()));
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}
}
