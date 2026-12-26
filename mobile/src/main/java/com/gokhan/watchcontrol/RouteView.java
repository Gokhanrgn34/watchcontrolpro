package com.gokhan.watchcontrol;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.location.Location;
import android.view.View;
import java.util.List;

/** Kaydedilen rotayı çizer. */
class RouteView extends View {
    private final List<Location> points;
    private final int color;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    RouteView(Context c, List<Location> points, int color) {
        super(c);
        this.points = points;
        this.color = color;
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d);
        p.setColor(Art.alpha(color, 35));
        for (float x = 0; x < getWidth(); x += 32 * d) c.drawLine(x, 0, x, getHeight(), p);
        for (float y = 0; y < getHeight(); y += 32 * d) c.drawLine(0, y, getWidth(), y, p);
        if (points.size() < 2) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(Art.alpha(color, 190));
            p.setTextSize(13 * d);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText("Kayıt başlayınca rota burada çizilir", getWidth() / 2f, getHeight() / 2f, p);
            return;
        }
        double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;
        for (Location l : points) {
            minLat = Math.min(minLat, l.getLatitude());
            maxLat = Math.max(maxLat, l.getLatitude());
            minLon = Math.min(minLon, l.getLongitude());
            maxLon = Math.max(maxLon, l.getLongitude());
        }
        double k = Math.cos(Math.toRadians(minLat));
        double w = Math.max((maxLon - minLon) * k, 1e-4), h = Math.max(maxLat - minLat, 1e-4);
        double s = Math.min((getWidth() - 40 * d) / w, (getHeight() - 40 * d) / h);
        Path path = new Path();
        float x = 0, y = 0;
        for (int i = 0; i < points.size(); i++) {
            Location l = points.get(i);
            x = (float) (getWidth() / 2f + ((l.getLongitude() - (minLon + maxLon) / 2) * k) * s);
            y = (float) (getHeight() / 2f - (l.getLatitude() - (minLat + maxLat) / 2) * s);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        p.setStrokeWidth(4 * d);
        p.setColor(color);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y, 7 * d, p);
    }
}
