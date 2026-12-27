package com.gokhan.watchcontrol;

import android.content.ContentValues;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import com.gokhan.watchcontrol.shared.Protocol;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.CapabilityInfo;
import com.google.android.gms.wearable.ChannelClient;
import com.google.android.gms.wearable.MessageEvent;
import com.google.android.gms.wearable.Wearable;
import com.google.android.gms.wearable.WearableListenerService;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class PhoneListener extends WearableListenerService {
    @Override public void onMessageReceived(MessageEvent e) {
        if (e.getPath().startsWith(Protocol.CMD)) {
            String cmd = e.getPath().substring(Protocol.CMD.length());
            String arg = new String(e.getData(), StandardCharsets.UTF_8);
            Device.main.post(() -> {
                try { Link.reply(this, Commands.run(getApplicationContext(), cmd, arg)); }
                catch (Exception ex) { Link.reply(this, "Hata: " + ex.getMessage()); }
            });
        } else if (Protocol.LOC.equals(e.getPath())) {
            try {
                JSONObject o = new JSONObject(new String(e.getData(), StandardCharsets.UTF_8));
                Store.put(this, "watchLiveLoc", o.toString());
                Store.add(this, "watchTrack", o, 2000);
            } catch (Exception ignored) {}
        }
    }

    @Override public void onCapabilityChanged(CapabilityInfo info) {
        if (!Protocol.CAP_WATCH.equals(info.getName()) || !info.getNodes().isEmpty()) return;
        Store.log(this, "Saat bağlantısı koptu");
        if (GuardService.running) startService(new Intent(this, GuardService.class).putExtra("cmd", "disconnect"));
    }

    /** Saatin mikrofonundan gelen canlı sesi çalar ve dosyaya kaydeder; süre sınırı yoktur. */
    @Override public void onChannelOpened(ChannelClient.Channel channel) {
        if (!Protocol.LIVE_FROM_WATCH.equals(channel.getPath())) return;
        Store.log(this, "Saat sesi dinleniyor");
        startForegroundService(new Intent(this, WatchAudioService.class));
        Link.io.execute(() -> {
            AudioTrack track = null;
            File tmp = new File(getCacheDir(), "watchlive_" + System.currentTimeMillis() + ".pcm");
            long bytes = 0;
            try (InputStream in = Tasks.await(Wearable.getChannelClient(this).getInputStream(channel));
                 RandomAccessFile raf = new RandomAccessFile(tmp, "rw")) {
                raf.write(new byte[44]); // WAV başlığı sona yazılacak
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(Protocol.SAMPLE_RATE)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(12800).setTransferMode(AudioTrack.MODE_STREAM).build();
                track.play();
                byte[] buf = new byte[3200];
                int n;
                while (WatchAudioService.active && (n = in.read(buf)) > 0) {
                    track.write(buf, 0, n);
                    raf.write(buf, 0, n);
                    bytes += n;
                }
                writeWavHeader(raf, bytes);
            } catch (Exception ignored) {
            } finally {
                if (track != null) track.release();
            }
            saveWav(tmp, bytes);
            stopService(new Intent(this, WatchAudioService.class));
        });
    }

    private static void writeWavHeader(RandomAccessFile raf, long dataBytes) throws Exception {
        raf.seek(0);
        raf.writeBytes("RIFF");
        raf.writeInt(Integer.reverseBytes((int) (36 + dataBytes)));
        raf.writeBytes("WAVEfmt ");
        raf.writeInt(Integer.reverseBytes(16));
        raf.writeShort(Short.reverseBytes((short) 1));
        raf.writeShort(Short.reverseBytes((short) 1));
        raf.writeInt(Integer.reverseBytes(Protocol.SAMPLE_RATE));
        raf.writeInt(Integer.reverseBytes(Protocol.SAMPLE_RATE * 2));
        raf.writeShort(Short.reverseBytes((short) 2));
        raf.writeShort(Short.reverseBytes((short) 16));
        raf.writeBytes("data");
        raf.writeInt(Integer.reverseBytes((int) dataBytes));
    }

    private void saveWav(File tmp, long bytes) {
        if (bytes <= 0) { tmp.delete(); return; }
        try {
            String name = "saat_ses_" + System.currentTimeMillis() + ".wav";
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "audio/wav");
            if (Build.VERSION.SDK_INT >= 29)
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/WatchControlPro");
            Uri dest = getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream out = getContentResolver().openOutputStream(dest); FileInputStream in = new FileInputStream(tmp)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            Store.add(this, "media", name + "|audio/wav|" + dest, 100);
            Store.log(this, "Saat sesi kaydı kaydedildi: " + name);
        } catch (Exception e) {
            Store.log(this, "Saat sesi kaydedilemedi: " + e.getMessage());
        } finally {
            tmp.delete();
        }
    }
}
