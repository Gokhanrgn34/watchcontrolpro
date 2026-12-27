package com.gokhan.watchcontrol;

import android.content.Context;
import com.gokhan.watchcontrol.shared.Protocol;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Saate mesaj gönderimi. */
final class Link {
    private Link() {}

    static final ExecutorService io = Executors.newCachedThreadPool();

    static void send(Context c, String path, byte[] data) {
        Context app = c.getApplicationContext();
        io.execute(() -> {
            try {
                for (Node n : Tasks.await(Wearable.getNodeClient(app).getConnectedNodes()))
                    Tasks.await(Wearable.getMessageClient(app).sendMessage(n.getId(), path, data));
            } catch (Exception ignored) {}
        });
    }

    static void reply(Context c, String text) {
        send(c, Protocol.REPLY, text.getBytes(StandardCharsets.UTF_8));
    }

    static void theme(Context c) {
        send(c, Protocol.THEME, new byte[]{(byte) Store.p(c).getInt("theme", 0)});
    }

    /** Saate komut gönderir (ör. canlı ses/konum başlat-durdur). */
    static void toWatch(Context c, String cmd) {
        send(c, Protocol.PCMD + cmd, new byte[0]);
    }
}
