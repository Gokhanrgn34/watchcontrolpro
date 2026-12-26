package com.gokhan.watchcontrol;

import android.location.Location;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Aktif rota kaydı (uygulama açıkken). */
final class Trip {
    private Trip() {}

    static final List<Location> points = new ArrayList<>();
    static boolean recording;
    static float meters, maxSpeed;
    static long started;

    static void start() {
        points.clear();
        meters = 0;
        maxSpeed = 0;
        started = System.currentTimeMillis();
        recording = true;
    }

    static void add(Location l) {
        if (!recording || l.getAccuracy() > 40) return;
        if (!points.isEmpty()) {
            float d = points.get(points.size() - 1).distanceTo(l);
            if (d < 3) return;
            meters += d;
        }
        points.add(l);
        maxSpeed = Math.max(maxSpeed, l.getSpeed() * 3.6f);
    }

    static String summary() {
        long s = recording ? (System.currentTimeMillis() - started) / 1000 : 0;
        return String.format("%.2f km   •   %02d:%02d:%02d   •   en yüksek %.0f km/sa",
                meters / 1000, s / 3600, s / 60 % 60, s % 60, maxSpeed);
    }

    static String gpx() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<gpx version=\"1.1\" creator=\"WatchControlPro\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><trkseg>\n");
        for (Location l : points)
            b.append("<trkpt lat=\"").append(l.getLatitude()).append("\" lon=\"").append(l.getLongitude())
             .append("\"><ele>").append(l.getAltitude()).append("</ele><time>").append(f.format(new Date(l.getTime())))
             .append("</time></trkpt>\n");
        return b.append("</trkseg></trk></gpx>\n").toString();
    }
}
