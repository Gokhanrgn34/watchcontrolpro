package com.gokhan.watchcontrol;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import com.gokhan.watchcontrol.shared.Theme;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Tüm ayarlar ve kayıtlar telefonda tutulur. */
final class Store {
    private Store() {}

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("wcp", Context.MODE_PRIVATE);
    }

    static boolean is(Context c, String k) { return p(c).getBoolean(k, false); }
    static void set(Context c, String k, boolean v) { p(c).edit().putBoolean(k, v).apply(); }
    static String str(Context c, String k) { return p(c).getString(k, ""); }
    static void put(Context c, String k, String v) { p(c).edit().putString(k, v).apply(); }
    static Theme theme(Context c) { return Theme.get(p(c).getInt("theme", 0)); }

    static String now() {
        return new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", new Locale("tr")).format(new Date());
    }

    static JSONArray list(Context c, String k) {
        try { return new JSONArray(p(c).getString(k, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    /** Listeye başa ekler, en fazla max kayıt tutar. */
    static synchronized void add(Context c, String k, Object item, int max) {
        JSONArray old = list(c, k), out = new JSONArray();
        out.put(item);
        for (int i = 0; i < old.length() && out.length() < max; i++) out.put(old.opt(i));
        p(c).edit().putString(k, out.toString()).apply();
    }

    static synchronized void remove(Context c, String k, int index) {
        JSONArray a = list(c, k);
        a.remove(index);
        p(c).edit().putString(k, a.toString()).apply();
    }

    static void log(Context c, String text) { add(c, "log", now() + "  •  " + text, 200); }

    static void saveLocation(Context c, Location l, String reason) {
        try {
            JSONObject o = new JSONObject().put("lat", l.getLatitude()).put("lon", l.getLongitude())
                    .put("acc", l.getAccuracy()).put("time", now()).put("reason", reason);
            p(c).edit().putString("lastLoc", o.toString()).apply();
        } catch (Exception ignored) {}
    }

    static JSONObject lastLocation(Context c) {
        try { return new JSONObject(p(c).getString("lastLoc", "")); }
        catch (Exception e) { return null; }
    }

    /** Konum kayıtlı güvenilir bölgelerden birinin içindeyse adını döndürür. */
    static String zoneOf(Context c, Location l) {
        if (l == null) return null;
        JSONArray z = list(c, "zones");
        for (int i = 0; i < z.length(); i++) {
            JSONObject o = z.optJSONObject(i);
            if (o == null) continue;
            float[] d = new float[1];
            Location.distanceBetween(l.getLatitude(), l.getLongitude(), o.optDouble("lat"), o.optDouble("lon"), d);
            if (d[0] <= o.optInt("radius", 150)) return o.optString("name");
        }
        return null;
    }
}
