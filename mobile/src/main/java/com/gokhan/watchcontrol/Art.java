package com.gokhan.watchcontrol;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import com.gokhan.watchcontrol.shared.Theme;

/** Ana ekran görseli ve modül simgeleri; tema renkleriyle çizilir. */
final class Art {
    private Art() {}

    static int alpha(int color, int a) { return (color & 0x00FFFFFF) | (a << 24); }

    /** Telefon + saat illüstrasyonu. */
    static class Hero extends View {
        private final Theme t;
        private final int battery;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Hero(Context c, Theme t, int battery) {
            super(c);
            this.t = t;
            this.battery = battery;
        }

        private void box(Canvas c, float l, float top, float r, float b, float rad, int color) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawRoundRect(new RectF(l, top, r, b), rad, rad, p);
        }

        private void line(Canvas c, float x1, float y1, float x2, float y2, float w, int color) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(w);
            p.setColor(color);
            c.drawLine(x1, y1, x2, y2, p);
        }

        private void text(Canvas c, String s, float x, float y, float size, int color, boolean bold) {
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(size);
            p.setFakeBoldText(bold);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(color);
            c.drawText(s, x, y, p);
        }

        @Override protected void onDraw(Canvas c) {
            float u = getWidth() / 360f;
            c.scale(u, u);
            // zemin
            p.setShader(new LinearGradient(0, 0, 360, 220, 0xFF141A28, 0xFF07090F, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, 0, 360, 220), 22, 22, p);
            p.setShader(new RadialGradient(190, 130, 170, alpha(t.accent, 90), 0, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, 0, 360, 220), 22, 22, p);
            p.setShader(null);
            // neon çizgiler
            float[][] neon = {{14, 62, 52, 40}, {20, 80, 44, 66}, {300, 24, 346, 50}, {318, 170, 348, 153}, {24, 196, 70, 196}, {255, 18, 278, 30}};
            for (float[] n : neon) {
                line(c, n[0], n[1], n[2], n[3], 7, alpha(t.accent, 60));
                line(c, n[0], n[1], n[2], n[3], 2.5f, t.accent2);
            }
            // telefon
            c.save();
            c.rotate(-13, 125, 115);
            box(c, 71, 22, 179, 232, 20, alpha(t.accent, 110));
            box(c, 74, 25, 176, 229, 18, 0xFF2A3040);
            box(c, 77, 28, 173, 226, 15, 0xFF0C0F17);
            box(c, 108, 32, 142, 40, 4, 0xFF000000);
            text(c, "Merhaba!", 110, 57, 10, 0xFFFFFFFF, true);
            box(c, 83, 66, 167, 124, 9, 0xFF181D29);
            Path g = new Path();
            g.moveTo(89, 114);
            g.cubicTo(100, 112, 101, 90, 112, 93);
            g.cubicTo(123, 96, 123, 108, 134, 100);
            g.cubicTo(146, 90, 144, 74, 161, 75);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.6f);
            p.setColor(t.accent);
            c.drawPath(g, p);
            for (int i = 0; i < 3; i++) {
                float y = 130 + i * 24;
                box(c, 83, y, 167, y + 20, 7, 0xFF181D29);
                line(c, 92, y + 10, 93, y + 10, 8, t.accent);
                line(c, 104, y + 8, 138 + i * 9, y + 8, 3, 0xFF8992A6);
                line(c, 104, y + 14, 126, y + 14, 3, alpha(t.accent2, 200));
            }
            c.restore();
            // saat
            box(c, 232, 30, 288, 80, 14, 0xFF232938);
            box(c, 232, 158, 288, 212, 14, 0xFF232938);
            for (int i = 0; i < 3; i++) box(c, 252, 180 + i * 10, 268, 184 + i * 10, 2, 0xFF0C0F17);
            box(c, 306, 98, 316, 124, 4, t.accent);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF4A5266);
            c.drawCircle(260, 120, 52, p);
            p.setColor(0xFF05070B);
            c.drawCircle(260, 120, 46, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(6);
            p.setColor(0xFF262C3B);
            c.drawCircle(260, 120, 38, p);
            p.setColor(t.accent);
            c.drawArc(new RectF(222, 82, 298, 158), -90, 3.6f * battery, false, p);
            text(c, "%" + battery, 260, 126, 21, 0xFFFFFFFF, true);
            text(c, "TELEFON PİLİ", 260, 140, 6.5f, t.accent2, true);
            text(c, "WCP", 260, 104, 8, 0xFF9AA3B2, true);
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            setMeasuredDimension(width, width * 220 / 360);
        }
    }

    /** Basit çizgi simgeleri. */
    static class Icon extends View {
        private final String kind;
        private final int color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(Context c, String kind, int color) {
            super(c);
            this.kind = kind;
            this.color = color;
        }

        @Override protected void onDraw(Canvas c) {
            c.scale(getWidth() / 24f, getHeight() / 24f);
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            Path a = new Path();
            switch (kind) {
                case "gps":
                    c.drawCircle(12, 12, 7, p); c.drawCircle(12, 12, 2, p);
                    c.drawLine(12, 2, 12, 5, p); c.drawLine(12, 19, 12, 22, p);
                    c.drawLine(2, 12, 5, 12, p); c.drawLine(19, 12, 22, 12, p);
                    break;
                case "health":
                    a.moveTo(12, 20); a.cubicTo(-4, 10, 6, -1, 12, 7); a.cubicTo(18, -1, 28, 10, 12, 20);
                    c.drawPath(a, p);
                    break;
                case "phone":
                    c.drawRoundRect(new RectF(6, 2, 18, 22), 3, 3, p); c.drawLine(10, 19, 14, 19, p);
                    break;
                case "wifi":
                    c.drawArc(new RectF(1, 5, 23, 27), 225, 90, false, p);
                    c.drawArc(new RectF(5, 9, 19, 23), 225, 90, false, p);
                    c.drawCircle(12, 18, 1.4f, p);
                    break;
                case "ir":
                    c.drawRoundRect(new RectF(8, 9, 16, 22), 2.5f, 2.5f, p); c.drawCircle(12, 13, 1, p);
                    c.drawArc(new RectF(7, 3, 17, 13), 230, 80, false, p);
                    c.drawArc(new RectF(4, 0, 20, 16), 235, 70, false, p);
                    break;
                case "guard":
                    a.moveTo(12, 2); a.lineTo(20, 5); a.lineTo(19, 14); a.quadTo(17, 20, 12, 22);
                    a.quadTo(7, 20, 5, 14); a.lineTo(4, 5); a.close();
                    c.drawPath(a, p); c.drawLine(8.5f, 12, 11, 14.5f, p); c.drawLine(11, 14.5f, 16, 9.5f, p);
                    break;
                case "ai":
                    a.moveTo(12, 3); a.quadTo(13, 11, 21, 12); a.quadTo(13, 13, 12, 21);
                    a.quadTo(11, 13, 3, 12); a.quadTo(11, 11, 12, 3);
                    c.drawPath(a, p); c.drawCircle(19, 5, 1.2f, p);
                    break;
                case "nav":
                    a.moveTo(12, 3); a.lineTo(19, 21); a.lineTo(12, 17); a.lineTo(5, 21); a.close();
                    c.drawPath(a, p);
                    break;
                case "theme":
                    c.drawCircle(12, 12, 9, p); c.drawCircle(8, 9, 1.2f, p); c.drawCircle(13, 7, 1.2f, p);
                    c.drawCircle(17, 11, 1.2f, p); c.drawCircle(9, 16, 2, p);
                    break;
                case "backup":
                    c.drawArc(new RectF(4, 4, 20, 20), 40, 300, false, p);
                    c.drawLine(12, 8, 12, 12.5f, p); c.drawLine(12, 12.5f, 15, 14, p);
                    c.drawLine(18.5f, 14, 19, 18.5f, p); c.drawLine(18.5f, 18.5f, 22, 16, p);
                    break;
                default:
                    c.drawCircle(12, 12, 9, p);
            }
        }
    }
}
