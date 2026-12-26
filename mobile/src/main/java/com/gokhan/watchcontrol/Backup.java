package com.gokhan.watchcontrol;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Map;
import org.json.JSONObject;

/** Ayarlar ve kayıtların JSON yedeği. API anahtarı yedeğe girmez. */
final class Backup {
    private Backup() {}

    static String export(Context c) throws Exception {
        JSONObject data = new JSONObject();
        for (Map.Entry<String, ?> e : Store.p(c).getAll().entrySet()) {
            if (e.getKey().equals("aiKey")) continue;
            Object v = e.getValue();
            String type = v instanceof Boolean ? "b" : v instanceof Integer ? "i" : "s";
            data.put(e.getKey(), new JSONObject().put("t", type).put("v", v));
        }
        return new JSONObject().put("app", "WatchControlPro").put("version", 1).put("date", Store.now())
                .put("data", data).toString(2);
    }

    static int restore(Context c, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!"WatchControlPro".equals(root.optString("app"))) throw new IllegalArgumentException("Bu dosya WCP yedeği değil");
        JSONObject data = root.getJSONObject("data");
        SharedPreferences.Editor ed = Store.p(c).edit();
        int n = 0;
        for (java.util.Iterator<String> it = data.keys(); it.hasNext(); n++) {
            String k = it.next();
            // uzaktan erişim izinleri yedekten açılmaz; kullanıcı yeniden açar
            if (k.startsWith("r_") || k.equals("aiKey")) continue;
            JSONObject o = data.getJSONObject(k);
            switch (o.getString("t")) {
                case "b": ed.putBoolean(k, o.getBoolean("v")); break;
                case "i": ed.putInt(k, o.getInt("v")); break;
                default: ed.putString(k, o.getString("v"));
            }
        }
        ed.apply();
        return n;
    }
}
