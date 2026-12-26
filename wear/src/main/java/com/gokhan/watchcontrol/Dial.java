package com.gokhan.watchcontrol;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import com.gokhan.watchcontrol.shared.Theme;
import java.util.Calendar;

/** Ana ekran göstergesi: saat, pil halkası ve bağlantı durumu. */
class Dial extends View {
    private final Theme t;
    private final int battery;
    boolean connected;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Dial(Context c, Theme t, int battery) {
        super(c);
        this.t = t;
        this.battery = battery;
    }

    @Override protected void onMeasure(int w, int h) {
        int s = MeasureSpec.getSize(w);
        setMeasuredDimension(s, s * 3 / 4);
    }

    @Override protected void onDraw(Canvas c) {
        float u = getWidth() / 200f;
        c.scale(u, u);
        p.setShader(new RadialGradient(100, 76, 80, (t.accent & 0xFFFFFF) | 0x55000000, 0, Shader.TileMode.CLAMP));
        c.drawCircle(100, 76, 80, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(8);
        RectF r = new RectF(34, 10, 166, 142);
        p.setColor(t.card);
        c.drawArc(r, 135, 270, false, p);
        p.setColor(t.accent);
        c.drawArc(r, 135, 2.7f * battery, false, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        Calendar now = Calendar.getInstance();
        p.setColor(t.text);
        p.setTextSize(36);
        p.setFakeBoldText(true);
        c.drawText(String.format("%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)), 100, 82, p);
        p.setTextSize(11);
        p.setColor(t.accent2);
        c.drawText("SAAT PİLİ %" + battery, 100, 102, p);
        p.setColor(connected ? 0xFF35D07F : 0xFFFF5C5C);
        p.setTextSize(11);
        c.drawText(connected ? "● Telefon bağlı" : "● Telefon yok", 100, 138, p);
        p.setColor(t.sub);
        p.setTextSize(10);
        c.drawText("WATCH CONTROL", 100, 50, p);
    }
}
