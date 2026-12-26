package com.gokhan.watchcontrol;

import android.content.Intent;
import com.gokhan.watchcontrol.shared.Protocol;
import com.google.android.gms.wearable.CapabilityInfo;
import com.google.android.gms.wearable.MessageEvent;
import com.google.android.gms.wearable.WearableListenerService;
import java.nio.charset.StandardCharsets;

public class PhoneListener extends WearableListenerService {
    @Override public void onMessageReceived(MessageEvent e) {
        if (!e.getPath().startsWith(Protocol.CMD)) return;
        String cmd = e.getPath().substring(Protocol.CMD.length());
        String arg = new String(e.getData(), StandardCharsets.UTF_8);
        Device.main.post(() -> {
            try { Link.reply(this, Commands.run(getApplicationContext(), cmd, arg)); }
            catch (Exception ex) { Link.reply(this, "Hata: " + ex.getMessage()); }
        });
    }

    @Override public void onCapabilityChanged(CapabilityInfo info) {
        if (!Protocol.CAP_WATCH.equals(info.getName()) || !info.getNodes().isEmpty()) return;
        Store.log(this, "Saat bağlantısı koptu");
        if (GuardService.running) startService(new Intent(this, GuardService.class).putExtra("cmd", "disconnect"));
    }
}
