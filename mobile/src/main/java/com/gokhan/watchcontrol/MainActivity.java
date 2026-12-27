package com.gokhan.watchcontrol;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.gokhan.watchcontrol.shared.Protocol;
import com.gokhan.watchcontrol.shared.Theme;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity implements LocationListener {
    private static final int REQ_BACKUP = 1, REQ_RESTORE = 2, REQ_GPX = 3, REQ_VOICE = 4;

    private Theme t;
    private LinearLayout page;
    private ScrollView scroll;
    private String screen = "home";
    private String aiAnswer = "Bir komut yazın ya da mikrofona dokunun.";
    private TextView gpsText, tripText;
    private RouteView route;
    private Runnable liveTick;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String s = state != null ? state.getString("screen") : getIntent().getStringExtra("screen");
        if (s != null) screen = s;
        show(screen);
        if (getIntent().getBooleanExtra("stopAlarm", false)) Device.stopAlarm(this);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.getBooleanExtra("stopAlarm", false)) Device.stopAlarm(this);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("screen", screen);
    }

    @Override protected void onResume() {
        super.onResume();
        show(screen);
    }

    @Override protected void onPause() {
        super.onPause();
        if (!Trip.recording) stopGps();
        if (liveTick != null) { Device.main.removeCallbacks(liveTick); liveTick = null; }
    }

    @Override protected void onDestroy() {
        stopGps();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (screen.equals("home")) super.onBackPressed();
        else show("home");
    }

    // ---------------- arayüz yardımcıları ----------------
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private RippleDrawable ripple(GradientDrawable g) {
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(Art.alpha(t.accent, 70)), g, null);
    }

    private LinearLayout.LayoutParams gap(int w, int h, int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h);
        l.topMargin = dp(top);
        return l;
    }

    private void add(View v, int top) {
        page.addView(v, gap(-1, -2, top));
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setLineSpacing(0, 1.12f);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private void section(String s) { add(text(s, 13, t.accent, true), 20); }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(shape(t.card, 18));
        add(c, 10);
        return c;
    }

    private TextView info(String s) {
        TextView v = text(s, 15, t.text, false);
        v.setTextIsSelectable(true);
        card().addView(v);
        return v;
    }

    private void note(String s) { add(text(s, 13, t.sub, false), 8); }

    private Button button(String label, boolean primary, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(primary ? (luminance(t.accent) > 150 ? 0xFF10131A : 0xFFFFFFFF) : t.text);
        GradientDrawable g = shape(primary ? t.accent : t.card, 16);
        if (!primary) g.setStroke(dp(1), Art.alpha(t.accent, 120));
        b.setBackground(ripple(g));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(52));
        b.setOnClickListener(v -> action.run());
        add(b, 10);
        return b;
    }

    private static int luminance(int c) {
        return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
    }

    private void toggle(LinearLayout parent, String label, String desc, String key, String... perms) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(15);
        s.setTextColor(t.text);
        s.setChecked(Store.is(this, key));
        s.setMinHeight(dp(44));
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new android.content.res.ColorStateList(states, new int[]{t.accent, 0xFF8A8F99}));
        s.setTrackTintList(new android.content.res.ColorStateList(states, new int[]{Art.alpha(t.accent, 140), 0x558A8F99}));
        s.setOnCheckedChangeListener((v, on) -> {
            Store.set(this, key, on);
            if (on && perms.length > 0) ask(perms);
            refreshGuard();
        });
        parent.addView(s, gap(-1, -2, 4));
        if (desc != null) parent.addView(text(desc, 12, t.sub, false));
    }

    private void ask(String... perms) {
        List<String> need = new ArrayList<>();
        for (String p : perms) if (!Device.has(this, p)) need.add(p);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 9);
    }

    /** Koruma açıkken verilen yeni kamera/mikrofon izinlerini servise uygular. */
    private void refreshGuard() {
        if (GuardService.running) startForegroundService(new Intent(this, GuardService.class).putExtra("cmd", "refresh"));
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        refreshGuard();
        show(screen);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private EditText input(String hint, String value, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(type);
        e.setTextColor(t.text);
        e.setHintTextColor(t.sub);
        e.setTextSize(15);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setBackground(shape(t.card, 14));
        add(e, 10);
        return e;
    }

    private void show(String name) {
        if (liveTick != null) { Device.main.removeCallbacks(liveTick); liveTick = null; }
        int keep = name.equals(screen) && scroll != null ? scroll.getScrollY() : 0;
        screen = name;
        gpsText = null;
        tripText = null;
        route = null;
        t = Store.theme(this);
        getWindow().setStatusBarColor(t.bg);
        getWindow().setNavigationBarColor(t.bg);
        getWindow().getDecorView().setSystemUiVisibility(luminance(t.bg) > 150
                ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(t.bg);
        scroll.setFillViewport(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(12), dp(16), dp(28));
        scroll.addView(page);
        setContentView(scroll);
        switch (name) {
            case "guard": guard(); break;
            case "phone": phone(); break;
            case "gps": gps(); break;
            case "nav": nav(); break;
            case "health": health(); break;
            case "wifi": wifi(); break;
            case "ir": ir(); break;
            case "ai": ai(); break;
            case "theme": themes(); break;
            case "backup": backup(); break;
            case "privacy": privacy(); break;
            default: home();
        }
        if (keep > 0) scroll.post(() -> scroll.scrollTo(0, keep));
    }

    private void header(String title) {
        TextView v = text("‹  " + title, 23, t.text, true);
        v.setPadding(0, dp(8), 0, dp(8));
        v.setOnClickListener(x -> show("home"));
        add(v, 0);
    }

    // ---------------- ekranlar ----------------
    private void home() {
        TextView title = text("WATCH CONTROL PRO", 24, t.text, true);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.04f);
        add(title, 6);
        TextView sub = text("Galaxy Watch 6 + Android telefon", 13, t.sub, false);
        sub.setGravity(Gravity.CENTER);
        add(sub, 2);
        add(new Art.Hero(this, t, Device.battery(this)), 12);

        TextView chip = text((GuardService.running ? "🛡  Koruma modu AÇIK" : "○  Koruma modu kapalı") + "   •   "
                + Device.network(this), 13, GuardService.running ? t.accent : t.sub, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(10), dp(10), dp(10), dp(10));
        chip.setBackground(shape(t.card, 14));
        add(chip, 10);

        String[][] m = {{"gps", "GPS ve sürüş"}, {"health", "Sağlık"}, {"phone", "Telefon kontrolü"}, {"wifi", "Wi-Fi araçları"},
                {"ir", "IR kumanda"}, {"guard", "Güvenlik"}, {"ai", "Yapay zekâ"}, {"nav", "Navigasyon"},
                {"theme", "Temalar"}, {"backup", "Yedekleme"}};
        for (int i = 0; i < m.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            for (int j = i; j < i + 2; j++) {
                String key = m[j][0];
                LinearLayout tile = new LinearLayout(this);
                tile.setGravity(Gravity.CENTER_VERTICAL);
                tile.setPadding(dp(14), 0, dp(8), 0);
                tile.setBackground(ripple(shape(t.card, 16)));
                tile.addView(new Art.Icon(this, key, t.accent), new LinearLayout.LayoutParams(dp(26), dp(26)));
                TextView label = text(m[j][1], 14, t.text, true);
                label.setPadding(dp(10), 0, 0, 0);
                tile.addView(label);
                tile.setOnClickListener(v -> show(key));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(68), 1);
                if (j > i) lp.leftMargin = dp(10);
                row.addView(tile, lp);
            }
            add(row, 10);
        }
        button("Gizlilik ve işlem kayıtları", false, () -> show("privacy"));
    }

    private void guard() {
        header("Güvenlik merkezi");
        boolean on = GuardService.running;
        info(on ? "🛡 Koruma modu AÇIK\nSaatten uzaktan komutlar kabul ediliyor." :
                "Koruma modu kapalı\nAlarm ve uzaktan komutlar için açın.");
        button(on ? "Korumayı kapat" : "Korumayı aç", true, () -> {
            Intent i = new Intent(this, GuardService.class);
            if (on) stopService(i);
            else {
                List<String> perms = new ArrayList<>();
                perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
                perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
                if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS);
                if (Store.is(this, "r_photo") || Store.is(this, "r_video")) perms.add(Manifest.permission.CAMERA);
                if (Store.is(this, "r_video") || Store.is(this, "r_audio") || Store.is(this, "r_live"))
                    perms.add(Manifest.permission.RECORD_AUDIO);
                for (String p : perms)
                    if (!Device.has(this, p) && !p.equals(Manifest.permission.ACCESS_COARSE_LOCATION)) {
                        ask(perms.toArray(new String[0]));
                        toast("İzinleri verdikten sonra tekrar dokunun");
                        if (!Store.is(this, "askedOnce")) { Store.set(this, "askedOnce", true); return; }
                        break;
                    }
                startForegroundService(i);
            }
            Device.main.postDelayed(() -> show("guard"), 500);
        });

        section("HIRSIZLIK KORUMASI");
        LinearLayout c = card();
        toggle(c, "Hareket alarmı", "Koruma açıldıktan 10 sn sonra telefon oynatılırsa alarm", "motionAlarm");
        toggle(c, "Şarjdan çıkarma alarmı", "Kablo çekilirse alarm", "chargerAlarm");
        toggle(c, "Bağlantı kopma alarmı", "Saat uzaklaşırsa alarm (güvenilir bölgede çalmaz)", "linkAlarm");

        section("UZAKTAN ERİŞİM (yalnızca kendi saatinizden)");
        LinearLayout r = card();
        toggle(r, "Uzaktan fotoğraf", "Ön veya arka kamera", "r_photo", Manifest.permission.CAMERA);
        toggle(r, "Uzaktan video (20 sn)", null, "r_video", Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO);
        toggle(r, "Uzaktan ses kaydı (30 sn)", null, "r_audio", Manifest.permission.RECORD_AUDIO);
        toggle(r, "Canlı ses (en çok 2 dk)", "Saatin hoparlöründen dinlenir", "r_live", Manifest.permission.RECORD_AUDIO);
        note("Kullanım sırasında bildirim ve Android'in "
                + "yeşil kamera/mikrofon göstergesi görünür. Bu uygulamayı yalnızca kendi telefonunuzda kullanın.");

        section("TELEFONU BUL");
        button("Alarmı dene", false, () -> Device.alarm(this, "Deneme"));
        button("Alarmı durdur", false, () -> Device.stopAlarm(this));

        section("SON BİLİNEN KONUM");
        JSONObject l = Store.lastLocation(this);
        if (l == null) info("Henüz kayıt yok.");
        else {
            info(String.format("%.5f, %.5f  (±%d m)\n%s • %s", l.optDouble("lat"), l.optDouble("lon"),
                    l.optInt("acc"), l.optString("time"), l.optString("reason")));
            button("Haritada aç", false, () -> Device.open(this,
                    "geo:0,0?q=" + l.optDouble("lat") + "," + l.optDouble("lon") + "(Son konum)"));
        }

        section("GÜVENİLİR BÖLGELER");
        JSONArray zones = Store.list(this, "zones");
        for (int i = 0; i < zones.length(); i++) {
            int index = i;
            JSONObject z = zones.optJSONObject(i);
            button("🏠 " + z.optString("name") + " • " + z.optInt("radius") + " m   (sil)", false, () -> {
                Store.remove(this, "zones", index);
                show("guard");
            });
        }
        EditText zone = input("Bölge adı (ör. Ev)", "", InputType.TYPE_CLASS_TEXT);
        button("Bulunduğum yeri güvenilir yap (150 m)", false, () -> {
            ask(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION);
            Location here = Device.location(this);
            if (here == null) { toast("Konum alınamadı. Önce GPS ekranını açın."); return; }
            try {
                String n = zone.getText().toString().trim();
                Store.add(this, "zones", new JSONObject().put("name", n.isEmpty() ? "Bölge" : n)
                        .put("lat", here.getLatitude()).put("lon", here.getLongitude()).put("radius", 150), 10);
            } catch (Exception ignored) {}
            show("guard");
        });

        section("SOS VE ACİL DURUM");
        EditText number = input("Acil kişi telefon numarası", Store.str(this, "sosNumber"), InputType.TYPE_CLASS_PHONE);
        button("Numarayı kaydet", false, () -> {
            Store.put(this, "sosNumber", number.getText().toString().trim());
            ask(Manifest.permission.SEND_SMS, Manifest.permission.ACCESS_FINE_LOCATION);
            toast("Kaydedildi");
        });
        button("🆘 SOS gönder", true, () -> {
            AlertDialog d = new AlertDialog.Builder(this).setTitle("SOS 5 saniye içinde gönderilecek")
                    .setNegativeButton("İPTAL", null).create();
            Runnable send = () -> { d.dismiss(); toast(Device.sos(this)); };
            d.setOnDismissListener(x -> Device.main.removeCallbacks(send));
            d.show();
            Device.main.postDelayed(send, 5000);
        });
        button("112'yi tuşla", false, () -> Device.open(this, "tel:112"));

        section("SAATTEN CANLI İZLEME (internet yeterli)");
        boolean lw = Store.is(this, "watchListening");
        button(lw ? "🔊 Saat sesini durdur" : "🎧 Saat sesini dinle ve kaydet", lw, () -> {
            Store.set(this, "watchListening", !lw);
            if (lw) startService(new Intent(this, WatchAudioService.class).setAction("stop"));
            else Link.toWatch(this, Protocol.LISTEN_START);
            show("guard");
        });
        note("Süre sınırı yoktur; elle durdurana kadar sürer. Kayıt otomatik olarak Müzik/WatchControlPro klasörüne kaydedilir.");
        boolean lt = Store.is(this, "watchTracking");
        button(lt ? "🧭 Saatin canlı konumunu durdur" : "🧭 Saatin canlı konumunu izle", lt, () -> {
            Store.set(this, "watchTracking", !lt);
            Link.toWatch(this, lt ? Protocol.LOC_STOP : Protocol.LOC_START);
            show("guard");
        });
        String wl = Store.str(this, "watchLiveLoc");
        if (!wl.isEmpty()) {
            try {
                JSONObject o = new JSONObject(wl);
                long age = (System.currentTimeMillis() - o.optLong("time")) / 1000;
                info(String.format("%.5f, %.5f  (±%.0f m)\n%d sn önce güncellendi", o.optDouble("lat"), o.optDouble("lon"),
                        o.optDouble("acc"), age));
                button("Haritada aç", false, () -> Device.open(this, "geo:0,0?q=" + o.optDouble("lat") + "," + o.optDouble("lon") + "(Saat)"));
            } catch (Exception ignored) {}
        }
        note("Saat telefonla aynı Google hesabında ve saatte Bulut senkronizasyonu açıksa, yan yana olmanıza gerek kalmadan internet üzerinden de çalışır.");
        if (lw || lt || !wl.isEmpty()) {
            liveTick = () -> { if (screen.equals("guard")) show("guard"); };
            Device.main.postDelayed(liveTick, 4000);
        }

        section("KAYITLI ÇEKİMLER");
        JSONArray media = Store.list(this, "media");
        if (media.length() == 0) info("Henüz fotoğraf, video veya ses kaydı yok.");
        for (int i = 0; i < Math.min(media.length(), 15); i++) {
            String[] f = media.optString(i).split("\\|", 3);
            if (f.length < 3) continue;
            button(f[0], false, () -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(f[2]), f[1])
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                } catch (Exception e) { toast("Dosyayı Galeri/Dosyalar uygulamasından açın (WatchControlPro klasörü)"); }
            });
        }
        section("PİL AYARI");
        note("Xiaomi/Redmi telefonlarda arka planda kapanmaması için: Uygulama bilgisi → Pil tasarrufu → Kısıtlama yok, "
                + "ve Otomatik başlatma açık.");
        button("Uygulama ayarlarını aç", false, () -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
    }

    private void phone() {
        header("Telefon kontrolü");
        info(Device.status(this));
        button(Device.torchOn ? "Flaşı kapat" : "Flaşı aç", true, () -> {
            Device.torch(this, !Device.torchOn);
            show("phone");
        });
        button("Telefonu çaldır", false, () -> Device.alarm(this, "Deneme"));
        button("Çalmayı durdur", false, () -> Device.stopAlarm(this));
        button("Ses ayarları", false, () -> startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS)));
        button("Saate test mesajı gönder", false, () -> {
            Link.reply(this, "Telefondan merhaba 👋");
            toast("Gönderildi. Saatte uygulama açıksa görünür.");
        });
        note("Saatteki “Telefon” düğmeleri bu telefona komut gönderir.");
    }

    @SuppressLint("MissingPermission")
    private void startGps() {
        if (!Device.has(this, Manifest.permission.ACCESS_FINE_LOCATION)) {
            ask(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION);
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        lm.removeUpdates(this);
        if (lm.getAllProviders().contains(LocationManager.GPS_PROVIDER))
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
    }

    private void stopGps() {
        ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(this);
    }

    @Override public void onLocationChanged(Location l) {
        Trip.add(l);
        if (gpsText != null)
            gpsText.setText(String.format("%.0f km/sa\nEnlem %.5f\nBoylam %.5f\nRakım %.0f m  •  doğruluk ±%.0f m",
                    l.getSpeed() * 3.6f, l.getLatitude(), l.getLongitude(), l.getAltitude(), l.getAccuracy()));
        if (tripText != null) tripText.setText(Trip.summary());
        if (route != null) route.invalidate();
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) {}
    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) {}

    private void gps() {
        header("GPS ve sürüş");
        gpsText = info("GPS bekleniyor… (açık alanda daha hızlı bulunur)");
        gpsText.setTextSize(20);
        section("ROTA");
        route = new RouteView(this, Trip.points, t.accent);
        route.setBackground(shape(t.card, 18));
        page.addView(route, gap(-1, dp(240), 10));
        tripText = info(Trip.summary());
        button(Trip.recording ? "Kaydı bitir" : "Rota kaydını başlat", true, () -> {
            if (Trip.recording) Trip.recording = false;
            else Trip.start();
            startGps();
            show("gps");
        });
        if (Trip.points.size() > 1) button("Rotayı GPX olarak dışa aktar", false, () -> create("rota.gpx", "application/gpx+xml", REQ_GPX));
        note("Rota, uygulama açıkken kaydedilir.");
        startGps();
    }

    private void nav() {
        header("Navigasyon");
        EditText dest = input("Nereye? (adres veya yer adı)", "", InputType.TYPE_CLASS_TEXT);
        String[][] modes = {{"🚗 Arabayla git", "d"}, {"🚶 Yürüyerek git", "w"}, {"🚲 Bisikletle git", "b"}};
        for (String[] m : modes)
            button(m[0], m[1].equals("d"), () -> {
                String d = dest.getText().toString().trim();
                if (d.isEmpty()) toast("Önce hedefi yazın");
                else Device.open(this, "google.navigation:q=" + Uri.encode(d) + "&mode=" + m[1]);
            });
        section("YAKINIMDA");
        for (String q : new String[]{"Benzin istasyonu", "Eczane", "Hastane", "Otopark", "Şarj istasyonu"})
            button(q, false, () -> Device.open(this, "geo:0,0?q=" + Uri.encode(q)));
        note("Yol tarifi telefondaki harita uygulamasında açılır.");
    }

    private void health() {
        header("Sağlık ve aktivite");
        JSONArray a = Store.list(this, "health");
        if (a.length() == 0) info("Henüz veri yok. Saatte “Sağlık” ekranından ölçüm gönderin.");
        else {
            JSONObject o = a.optJSONObject(0);
            TextView v = info("❤  " + o.optInt("hr") + " atım/dk\n👟  " + o.optInt("steps") + " adım (saat açıldığından beri)\n" + o.optString("time"));
            v.setTextSize(22);
            section("GEÇMİŞ");
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < Math.min(a.length(), 30); i++) {
                JSONObject h = a.optJSONObject(i);
                b.append(h.optString("time")).append("   ❤ ").append(h.optInt("hr")).append("   👟 ").append(h.optInt("steps")).append('\n');
            }
            info(b.toString().trim());
        }
        note("Bu ölçümler bilgi amaçlıdır; tıbbi teşhis yerine geçmez.");
    }

    @SuppressLint("MissingPermission")
    private void wifi() {
        header("Wi-Fi ve Bluetooth");
        info(Device.wifiDetails(this));
        TextView result = info("Hız testi yaklaşık 8 MB veri kullanır.");
        button("İnternet hız testi", true, () -> {
            result.setText("Ölçülüyor…");
            Link.io.execute(() -> {
                String r = Device.netTest();
                runOnUiThread(() -> result.setText(r));
            });
        });
        button("Wi-Fi ayarları", false, () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        section("BLUETOOTH");
        BluetoothAdapter ad = ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter();
        if (ad == null) info("Bluetooth yok");
        else if (Build.VERSION.SDK_INT >= 31 && !Device.has(this, Manifest.permission.BLUETOOTH_CONNECT)) {
            button("Eşleşmiş cihazları göster", false, () -> ask(Manifest.permission.BLUETOOTH_CONNECT));
        } else {
            StringBuilder b = new StringBuilder(ad.isEnabled() ? "Açık" : "Kapalı");
            if (ad.isEnabled()) for (BluetoothDevice d : ad.getBondedDevices()) b.append("\n• ").append(d.getName());
            info(b.toString());
        }
        button("Bluetooth ayarları", false, () -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        note("Ağ adı için Android konum izni isteyebilir.");
        if (!Device.has(this, Manifest.permission.ACCESS_FINE_LOCATION))
            button("Ağ adı için izin ver", false, () -> ask(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION));
    }

    private void ir() {
        header("IR kumanda");
        int tv = Store.p(this).getInt("tv", 0);
        section("TELEVİZYON MARKASI");
        for (int i = 0; i < Device.TV.length; i++) {
            int n = i;
            button((tv == i ? "✓  " : "") + Device.TV[i], tv == i, () -> {
                Store.p(this).edit().putInt("tv", n).apply();
                show("ir");
            });
        }
        section("TUŞLAR");
        for (int i = 0; i < Device.IR_KEYS.length; i++) {
            String k = Device.IR_KEYS[i];
            button(Device.IR_NAMES[i], i == 0, () -> toast(Device.ir(this, k)));
        }
        note("Telefonun kızılötesi vericisi gerekir. Saatte IR verici yoktur; saatteki tuşlar telefonu kullanır.");
    }

    private void ai() {
        header("Yapay zekâ asistanı");
        info(aiAnswer);
        EditText q = input("Komut veya soru yazın", "", InputType.TYPE_CLASS_TEXT);
        button("Gönder", true, () -> answer(q.getText().toString().trim()));
        button("🎤 Konuş", false, () -> {
            try {
                startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR"), REQ_VOICE);
            } catch (Exception e) { toast("Konuşma tanıma bulunamadı"); }
        });
        section("İSTEĞE BAĞLI: İNTERNET YAPAY ZEKÂSI");
        note("OpenAI uyumlu bir servisin adresini, modelini ve kendi API anahtarınızı girin. Anahtar yalnızca bu telefonda kalır.");
        EditText url = input("https://…/v1/chat/completions", Store.str(this, "aiUrl"), InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        EditText model = input("Model adı", Store.str(this, "aiModel"), InputType.TYPE_CLASS_TEXT);
        EditText key = input("API anahtarı", Store.str(this, "aiKey"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        button("Ayarları kaydet", false, () -> {
            Store.put(this, "aiUrl", url.getText().toString().trim());
            Store.put(this, "aiModel", model.getText().toString().trim());
            Store.put(this, "aiKey", key.getText().toString().trim());
            toast("Kaydedildi");
        });
    }

    private void answer(String q) {
        if (q.isEmpty()) return;
        String local = Commands.voice(this, q);
        String url = Store.str(this, "aiUrl"), key = Store.str(this, "aiKey"), model = Store.str(this, "aiModel");
        if (!local.startsWith("Anlayamadım") || url.isEmpty() || key.isEmpty()) {
            aiAnswer = local;
            show("ai");
            return;
        }
        aiAnswer = "Düşünüyor…";
        show("ai");
        Link.io.execute(() -> {
            String out;
            try {
                if (!url.startsWith("https://")) throw new Exception("Adres https ile başlamalı");
                HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                h.setRequestMethod("POST");
                h.setDoOutput(true);
                h.setConnectTimeout(8000);
                h.setReadTimeout(40000);
                h.setRequestProperty("Content-Type", "application/json");
                h.setRequestProperty("Authorization", "Bearer " + key);
                JSONObject body = new JSONObject().put("model", model).put("messages",
                        new JSONArray().put(new JSONObject().put("role", "user").put("content", q)));
                try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                if (h.getResponseCode() != 200) throw new Exception("Sunucu yanıtı " + h.getResponseCode());
                try (InputStream in = h.getInputStream()) {
                    out = new JSONObject(read(in)).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
                }
            } catch (Exception e) {
                out = "Hata: " + e.getMessage();
            }
            String result = out;
            runOnUiThread(() -> {
                aiAnswer = result;
                if (screen.equals("ai")) show("ai");
            });
        });
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0 && b.size() < 2_000_000) b.write(buf, 0, n);
        return b.toString("UTF-8");
    }

    private void themes() {
        header("Temalar (" + Theme.ALL.length + ")");
        note("Seçilen tema saate de gönderilir.");
        int current = Store.p(this).getInt("theme", 0);
        for (int i = 0; i < Theme.ALL.length; i++) {
            int n = i;
            Theme x = Theme.ALL[i];
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            GradientDrawable g = shape(x.bg, 18);
            g.setStroke(dp(i == current ? 3 : 1), i == current ? x.accent : Art.alpha(x.accent, 90));
            row.setBackground(g);
            row.addView(text((i == current ? "✓  " : "") + x.name, 16, x.text, true), new LinearLayout.LayoutParams(0, -2, 1));
            for (int color : new int[]{x.card, x.accent, x.accent2}) {
                View dot = new View(this);
                GradientDrawable d = shape(color, 14);
                d.setStroke(dp(1), x.sub);
                dot.setBackground(d);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(28), dp(28));
                lp.leftMargin = dp(8);
                row.addView(dot, lp);
            }
            row.setOnClickListener(v -> {
                Store.p(this).edit().putInt("theme", n).apply();
                Link.theme(this);
                show("theme");
            });
            add(row, 10);
        }
    }

    private void backup() {
        header("Yedekleme");
        info("Ayarlar, tema, güvenilir bölgeler, acil kişi, sağlık geçmişi ve kayıtlar tek dosyaya yedeklenir. "
                + "Dosya seçicide Google Drive'ı seçebilirsiniz.");
        button("Yedek al", true, () -> create("watchcontrol-yedek.json", "application/json", REQ_BACKUP));
        button("Yedekten geri yükle", false, () -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_RESTORE));
        note("Fotoğraf/video dosyaları ve API anahtarı yedeğe girmez. Uzaktan erişim izinleri geri yüklemede açılmaz. "
                + "Yedek dosyası şifresizdir; güvenli bir yerde saklayın.");
    }

    private void privacy() {
        header("Gizlilik");
        info("• Veriler bu telefonda tutulur; bize veya başka bir sunucuya gönderilmez.\n"
                + "• Saat ile iletişim, aynı imzalı uygulama arasında Wear OS bağlantısından yapılır.\n"
                + "• Kamera ve mikrofon yalnızca koruma modu açıkken ve ilgili izin açıkken kullanılır.\n"
                + "• İnternet yalnızca hız testi ve sizin ayarladığınız yapay zekâ servisi için kullanılır.");
        button("Tüm verileri sil", false, () -> new AlertDialog.Builder(this).setTitle("Ayar ve kayıtlar silinsin mi?")
                .setPositiveButton("Sil", (d, w) -> {
                    stopService(new Intent(this, GuardService.class));
                    Store.p(this).edit().clear().apply();
                    show("home");
                }).setNegativeButton("Vazgeç", null).show());
        section("İŞLEM KAYITLARI");
        JSONArray a = Store.list(this, "log");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(a.length(), 60); i++) b.append(a.optString(i)).append('\n');
        info(a.length() == 0 ? "Kayıt yok." : b.toString().trim());
    }

    // ---------------- dosya / ses sonuçları ----------------
    private void create(String name, String mime, int req) {
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime).putExtra(Intent.EXTRA_TITLE, name), req);
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        try {
            if (req == REQ_VOICE) {
                ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (r != null && !r.isEmpty()) answer(r.get(0));
            } else if (req == REQ_RESTORE) {
                try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                    toast(Backup.restore(this, read(in)) + " kayıt geri yüklendi");
                }
                Link.theme(this);
                show("backup");
            } else {
                String content = req == REQ_BACKUP ? Backup.export(this) : Trip.gpx();
                try (OutputStream o = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    o.write(content.getBytes(StandardCharsets.UTF_8));
                }
                toast("Dosya kaydedildi");
            }
        } catch (Exception e) {
            toast("Hata: " + e.getMessage());
        }
    }
}
