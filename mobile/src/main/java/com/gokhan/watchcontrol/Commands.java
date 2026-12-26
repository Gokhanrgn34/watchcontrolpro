package com.gokhan.watchcontrol;

import android.content.Context;
import android.content.Intent;
import android.location.Location;
import com.gokhan.watchcontrol.shared.Protocol;
import org.json.JSONObject;

/** Saatten gelen ve yapay zekâ ekranından verilen komutlar. */
final class Commands {
    private Commands() {}

    static String run(Context c, String cmd, String arg) {
        switch (cmd) {
            case Protocol.PING: return "Telefon yanıt verdi ✓";
            case Protocol.STATUS: return Device.status(c);
            case Protocol.FIND: Device.alarm(c, "Saatten telefonu bul"); return "Telefon çalıyor";
            case Protocol.STOP: Device.stopAlarm(c); Capture.stopLive(); return "Durduruldu";
            case Protocol.TORCH:
                return Device.torch(c, !Device.torchOn) ? "Flaş " + (Device.torchOn ? "açık" : "kapalı") : "Flaş kullanılamıyor";
            case Protocol.SOS: return Device.sos(c);
            case Protocol.IR: return Device.ir(c, arg);
            case Protocol.HEALTH: health(c, arg); return "Sağlık verisi telefona kaydedildi";
            case Protocol.VOICE: return voice(c, arg);
            case Protocol.NETTEST:
                Link.io.execute(() -> Link.reply(c, Device.netTest()));
                return "İnternet testi başladı…";
            case Protocol.LIVE_STOP: Capture.stopLive(); return "Canlı ses kapatılıyor";
            case Protocol.PHOTO_BACK:
            case Protocol.PHOTO_FRONT: return remote(c, "r_photo", cmd, "Fotoğraf çekiliyor…");
            case Protocol.VIDEO: return remote(c, "r_video", cmd, "Video hazırlanıyor…");
            case Protocol.AUDIO: return remote(c, "r_audio", cmd, "Ses kaydı hazırlanıyor…");
            case Protocol.LIVE_START: return remote(c, "r_live", cmd, "Canlı ses açılıyor…");
            default: return "Bilinmeyen komut";
        }
    }

    private static String remote(Context c, String pref, String cmd, String ok) {
        if (!Store.is(c, pref)) return "Bu özellik kapalı.\nTelefonda: Güvenlik → Uzaktan erişim bölümünden açın.";
        if (!GuardService.running) return "Koruma modu kapalı.\nTelefonda: Güvenlik → Korumayı aç.";
        Store.log(c, "Uzaktan komut: " + cmd);
        c.startService(new Intent(c, GuardService.class).putExtra("cmd", cmd));
        return ok;
    }

    private static void health(Context c, String json) {
        try { Store.add(c, "health", new JSONObject(json).put("time", Store.now()), 200); }
        catch (Exception ignored) {}
    }

    /** Türkçe cümleyi yerel komuta çevirir. */
    static String voice(Context c, String said) {
        String s = said.toLowerCase(new java.util.Locale("tr"));
        if (s.contains("şarj") || s.contains("pil")) return "Telefon şarjı %" + Device.battery(c);
        if (s.contains("bul") || s.contains("çaldır")) return run(c, Protocol.FIND, "");
        if (s.contains("durdur") || s.contains("sus")) return run(c, Protocol.STOP, "");
        if (s.contains("internet") || s.contains("hız")) return run(c, Protocol.NETTEST, "");
        if (s.contains("flaş") || s.contains("fener") || s.contains("ışık")) return run(c, Protocol.TORCH, "");
        if (s.contains("konum") || s.contains("neredeyim")) {
            Location l = Device.location(c);
            return l == null ? "Konum alınamadı" : String.format("Konum: %.5f, %.5f", l.getLatitude(), l.getLongitude());
        }
        if (s.contains("televizyon") || s.contains("tv")) return run(c, Protocol.IR, s.contains("sessiz") ? "mute" : "power");
        if (s.contains("sos") || s.contains("imdat") || s.contains("acil")) return "SOS için saatteki SOS düğmesini kullanın";
        if (s.contains("saat kaç")) return Store.now();
        return "Anlayamadım: “" + said + "”. Örnek: şarjım kaç, telefonumu bul, internetimi test et, konumum";
    }
}
