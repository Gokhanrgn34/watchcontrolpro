package com.gokhan.watchcontrol;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Surface;
import com.gokhan.watchcontrol.shared.Protocol;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.ChannelClient;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * Uzaktan fotoğraf, video, ses ve canlı ses. Yalnızca koruma modu açıkken (görünür bildirimle)
 * GuardService üzerinden çağrılır.
 */
final class Capture {
    private Capture() {}

    private static volatile boolean busy, live;
    private static Handler handler;

    private static synchronized Handler handler() {
        if (handler == null) {
            HandlerThread t = new HandlerThread("capture");
            t.start();
            handler = new Handler(t.getLooper());
        }
        return handler;
    }

    private static void done(Context c, String text) {
        busy = false;
        Store.log(c, text);
        Link.reply(c, text);
    }

    private static boolean begin(Context c) {
        if (busy || live) { Link.reply(c, "Kamera/mikrofon meşgul"); return false; }
        busy = true;
        return true;
    }

    private static String cameraId(CameraManager m, boolean front) throws Exception {
        int want = front ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        for (String id : m.getCameraIdList()) {
            Integer f = m.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (f != null && f == want) return id;
        }
        return m.getCameraIdList()[0];
    }

    private static Size pick(Size[] sizes, int maxWidth) {
        Size best = sizes[sizes.length - 1];
        for (Size s : sizes)
            if (s.getWidth() <= maxWidth && (best.getWidth() > maxWidth || s.getWidth() * s.getHeight() > best.getWidth() * best.getHeight()))
                best = s;
        return best;
    }

    private static Uri save(Context c, byte[] data, String name, String mime, Uri collection, String dir) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        if (android.os.Build.VERSION.SDK_INT >= 29) v.put(MediaStore.MediaColumns.RELATIVE_PATH, dir + "/WatchControlPro");
        try {
            Uri u = c.getContentResolver().insert(collection, v);
            try (OutputStream o = c.getContentResolver().openOutputStream(u)) { o.write(data); }
            Store.add(c, "media", name + "|" + mime + "|" + u, 100);
            return u;
        } catch (Exception e) {
            // Android 8-9: depolama izni yoksa uygulamanın kendi klasörü
            File f = new File(c.getExternalFilesDir(dir), name);
            Files.write(f.toPath(), data);
            Store.add(c, "media", name + "|" + mime + "|" + Uri.fromFile(f), 100);
            return Uri.fromFile(f);
        }
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static void photo(Context c, boolean front) {
        if (!Device.has(c, Manifest.permission.CAMERA)) { Link.reply(c, "Kamera izni yok"); return; }
        if (!begin(c)) return;
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            String id = cameraId(m, front);
            CameraCharacteristics ch = m.getCameraCharacteristics(id);
            Size size = pick(ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(ImageFormat.JPEG), 2000);
            Integer orient = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            ImageReader reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.JPEG, 2);
            SurfaceTexture tex = new SurfaceTexture(10);
            tex.setDefaultBufferSize(640, 480);
            Surface preview = new Surface(tex);
            CameraDevice[] dev = new CameraDevice[1];
            Runnable close = () -> {
                if (dev[0] != null) dev[0].close();
                reader.close();
                preview.release();
                tex.release();
            };
            Runnable timeout = () -> { close.run(); done(c, "Fotoğraf çekilemedi (zaman aşımı)"); };
            handler().postDelayed(timeout, 10000);
            reader.setOnImageAvailableListener(r -> {
                try (Image img = r.acquireLatestImage()) {
                    if (img == null) return;
                    ByteBuffer b = img.getPlanes()[0].getBuffer();
                    byte[] data = new byte[b.remaining()];
                    b.get(data);
                    handler().removeCallbacks(timeout);
                    save(c, data, "foto_" + System.currentTimeMillis() + ".jpg", "image/jpeg",
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_PICTURES);
                    thumb(c, data, orient == null ? 0 : orient);
                    done(c, (front ? "Ön" : "Arka") + " kamera fotoğrafı telefona kaydedildi");
                } catch (Exception e) {
                    done(c, "Fotoğraf kaydedilemedi: " + e.getMessage());
                }
                handler().post(close);
            }, handler());
            m.openCamera(id, new CameraDevice.StateCallback() {
                public void onOpened(CameraDevice d) {
                    dev[0] = d;
                    try {
                        d.createCaptureSession(Arrays.asList(preview, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                            public void onConfigured(CameraCaptureSession s) {
                                try {
                                    CaptureRequest.Builder p = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                    p.addTarget(preview);
                                    s.setRepeatingRequest(p.build(), null, handler());
                                    // pozlama ve odak otursun
                                    handler().postDelayed(() -> {
                                        try {
                                            CaptureRequest.Builder q = d.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                            q.addTarget(reader.getSurface());
                                            if (orient != null) q.set(CaptureRequest.JPEG_ORIENTATION, orient);
                                            s.capture(q.build(), null, handler());
                                        } catch (Exception ignored) {}
                                    }, 1200);
                                } catch (Exception ignored) {}
                            }
                            public void onConfigureFailed(CameraCaptureSession s) {}
                        }, handler());
                    } catch (Exception ignored) {}
                }
                public void onDisconnected(CameraDevice d) { d.close(); }
                public void onError(CameraDevice d, int e) { d.close(); }
            }, handler());
        } catch (Exception e) {
            done(c, "Kamera açılamadı: " + e.getMessage());
        }
    }

    private static void thumb(Context c, byte[] jpeg, int rotate) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 4;
        Bitmap b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
        if (b == null) return;
        Bitmap s = Bitmap.createScaledBitmap(b, 320, Math.max(1, 320 * b.getHeight() / b.getWidth()), true);
        // Bazı cihazlar pikselleri zaten döndürür; yalnızca yatay gelenleri çevir
        if (rotate % 180 != 0 && s.getWidth() > s.getHeight()) {
            Matrix m = new Matrix();
            m.postRotate(rotate);
            s = Bitmap.createBitmap(s, 0, 0, s.getWidth(), s.getHeight(), m, true);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        s.compress(Bitmap.CompressFormat.JPEG, 65, out);
        Link.send(c, Protocol.THUMB, out.toByteArray());
    }

    /** 20 saniyelik sesli video. */
    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    static void video(Context c) {
        if (!Device.has(c, Manifest.permission.CAMERA) || !Device.has(c, Manifest.permission.RECORD_AUDIO)) {
            Link.reply(c, "Kamera/mikrofon izni yok");
            return;
        }
        if (!begin(c)) return;
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            String id = cameraId(m, false);
            Integer orient = m.getCameraCharacteristics(id).get(CameraCharacteristics.SENSOR_ORIENTATION);
            File file = new File(c.getCacheDir(), "video.mp4");
            MediaRecorder rec = new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setOutputFile(file.getAbsolutePath());
            rec.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setVideoSize(1280, 720);
            rec.setVideoFrameRate(30);
            rec.setVideoEncodingBitRate(5_000_000);
            if (orient != null) rec.setOrientationHint(orient);
            rec.prepare();
            Surface surface = rec.getSurface();
            CameraDevice[] dev = new CameraDevice[1];
            boolean[] started = {false};
            Runnable finish = () -> {
                try {
                    if (dev[0] != null) dev[0].close();
                    if (!started[0]) throw new IllegalStateException("kayıt başlamadı");
                    rec.stop();
                    save(c, Files.readAllBytes(file.toPath()), "video_" + System.currentTimeMillis() + ".mp4", "video/mp4",
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_MOVIES);
                    done(c, "20 sn video telefona kaydedildi");
                } catch (Exception e) {
                    done(c, "Video kaydedilemedi: " + e.getMessage());
                } finally {
                    rec.release();
                    file.delete();
                }
            };
            m.openCamera(id, new CameraDevice.StateCallback() {
                public void onOpened(CameraDevice d) {
                    dev[0] = d;
                    try {
                        d.createCaptureSession(Arrays.asList(surface), new CameraCaptureSession.StateCallback() {
                            public void onConfigured(CameraCaptureSession s) {
                                try {
                                    CaptureRequest.Builder q = d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                                    q.addTarget(surface);
                                    s.setRepeatingRequest(q.build(), null, handler());
                                    rec.start();
                                    started[0] = true;
                                    Link.reply(c, "Video kaydı başladı (20 sn)");
                                } catch (Exception ignored) {}
                            }
                            public void onConfigureFailed(CameraCaptureSession s) {}
                        }, handler());
                    } catch (Exception ignored) {}
                }
                public void onDisconnected(CameraDevice d) { d.close(); }
                public void onError(CameraDevice d, int e) { d.close(); }
            }, handler());
            handler().postDelayed(finish, 21000);
        } catch (Exception e) {
            done(c, "Video başlatılamadı: " + e.getMessage());
        }
    }

    /** 30 saniyelik ses kaydı. */
    @SuppressWarnings("deprecation")
    static void audio(Context c) {
        if (!Device.has(c, Manifest.permission.RECORD_AUDIO)) { Link.reply(c, "Mikrofon izni yok"); return; }
        if (!begin(c)) return;
        File file = new File(c.getCacheDir(), "audio.m4a");
        MediaRecorder rec = new MediaRecorder();
        try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioSamplingRate(44100);
            rec.setAudioEncodingBitRate(128000);
            rec.setOutputFile(file.getAbsolutePath());
            rec.prepare();
            rec.start();
            Link.reply(c, "Ses kaydı başladı (30 sn)");
        } catch (Exception e) {
            rec.release();
            done(c, "Ses kaydı başlatılamadı: " + e.getMessage());
            return;
        }
        handler().postDelayed(() -> {
            try {
                rec.stop();
                save(c, Files.readAllBytes(file.toPath()), "ses_" + System.currentTimeMillis() + ".m4a", "audio/mp4",
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_MUSIC);
                done(c, "30 sn ses telefona kaydedildi");
            } catch (Exception e) {
                done(c, "Ses kaydedilemedi: " + e.getMessage());
            } finally {
                rec.release();
                file.delete();
            }
        }, 30000);
    }

    static void stopLive() { live = false; }

    /** Telefon mikrofonunu en fazla 2 dakika saate aktarır. */
    @SuppressLint("MissingPermission")
    static void liveStart(Context c) {
        if (!Device.has(c, Manifest.permission.RECORD_AUDIO)) { Link.reply(c, "Mikrofon izni yok"); return; }
        if (busy || live) { Link.reply(c, "Kamera/mikrofon meşgul"); return; }
        live = true;
        Store.log(c, "Canlı ses aktarımı başladı");
        Device.notify(c, 8, "Canlı ses aktarımı açık", "Telefon mikrofonu saatinize aktarılıyor", true);
        Link.io.execute(() -> {
            AudioRecord rec = null;
            ChannelClient cc = Wearable.getChannelClient(c);
            try {
                int min = AudioRecord.getMinBufferSize(Protocol.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                rec = new AudioRecord(MediaRecorder.AudioSource.MIC, Protocol.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 6400));
                rec.startRecording();
                for (Node n : Tasks.await(Wearable.getNodeClient(c).getConnectedNodes())) {
                    ChannelClient.Channel channel = Tasks.await(cc.openChannel(n.getId(), Protocol.LIVE_CHANNEL));
                    try (OutputStream out = Tasks.await(cc.getOutputStream(channel))) {
                        byte[] buf = new byte[3200];
                        long end = System.currentTimeMillis() + 120_000;
                        while (live && System.currentTimeMillis() < end) {
                            int r = rec.read(buf, 0, buf.length);
                            if (r > 0) { out.write(buf, 0, r); out.flush(); }
                        }
                    } finally {
                        cc.close(channel);
                    }
                    break;
                }
            } catch (Exception ignored) {
            } finally {
                live = false;
                if (rec != null) rec.release();
                c.getSystemService(android.app.NotificationManager.class).cancel(8);
                Store.log(c, "Canlı ses aktarımı bitti");
                Link.reply(c, "Canlı ses kapandı");
            }
        });
    }
}
