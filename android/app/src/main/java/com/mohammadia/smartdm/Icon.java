package com.mohammadia.smartdm;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** ছোট আইকনগুলো কোড দিয়ে আঁকা, ২৪×২৪ ঘরে */
public class Icon extends Drawable {
    public static final int DOWNLOAD = 1, GLOBE = 2, QUEUE = 3, GEAR = 4, PAUSE = 5, PLAY = 6, CLOSE = 7, GAUGE = 8, FOLDER = 9,
            COPY = 10, BACK = 11, MORE = 12, PLUS = 13, CHECK = 14, REFRESH = 15, LINK = 16, TRASH = 17, OPEN = 18, FWD = 19,
            HOME = 20, VIDEO = 21, CLOSE_CIRCLE = 22, PAUSE_CIRCLE = 23, SUN = 24, MOON = 25;

    final int type;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final boolean fill;

    public Icon(int type, int color) { this(type, color, false); }

    public Icon(int type, int color, boolean fill) {
        this.type = type;
        this.fill = fill;
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override public void draw(Canvas c) {
        float w = getBounds().width(), hgt = getBounds().height();
        float s = Math.min(w, hgt) / 24f;
        c.save();
        c.translate(getBounds().left + (w - 24 * s) / 2f, getBounds().top + (hgt - 24 * s) / 2f);
        c.scale(s, s);
        p.setStrokeWidth(1.9f);
        p.setStyle(Paint.Style.STROKE);
        path.reset();
        switch (type) {
            case DOWNLOAD:
                if (fill) {
                    p.setStyle(Paint.Style.FILL);
                    c.drawRoundRect(new RectF(3, 9, 21, 21), 3, 3, p);
                    p.setStyle(Paint.Style.STROKE);
                    int col = p.getColor();
                    p.setColor(0xFF062530);
                    line(c, 12, 4, 12, 16); line(c, 8, 12, 12, 16); line(c, 16, 12, 12, 16);
                    p.setColor(col);
                    line(c, 12, 2, 12, 9);
                } else {
                    line(c, 12, 3, 12, 15); line(c, 7, 10, 12, 15); line(c, 17, 10, 12, 15);
                    path.moveTo(4, 15); path.lineTo(4, 20); path.lineTo(20, 20); path.lineTo(20, 15); c.drawPath(path, p);
                }
                break;
            case GLOBE:
                c.drawCircle(12, 12, 9, p);
                c.drawOval(new RectF(8, 3, 16, 21), p);
                line(c, 3, 12, 21, 12); line(c, 4.5f, 7.5f, 19.5f, 7.5f); line(c, 4.5f, 16.5f, 19.5f, 16.5f);
                break;
            case QUEUE:
                c.drawRoundRect(new RectF(7, 3, 20, 16), 2, 2, p);
                path.moveTo(4, 7); path.lineTo(4, 19); path.quadTo(4, 20, 5, 20); path.lineTo(16, 20); c.drawPath(path, p);
                break;
            case GEAR:
                c.drawCircle(12, 12, 3, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4;
                    line(c, (float) (12 + Math.cos(a) * 6.2), (float) (12 + Math.sin(a) * 6.2), (float) (12 + Math.cos(a) * 9), (float) (12 + Math.sin(a) * 9));
                }
                c.drawCircle(12, 12, 6.2f, p);
                break;
            case PAUSE:
                p.setStrokeWidth(3f); line(c, 8.5f, 6, 8.5f, 18); line(c, 15.5f, 6, 15.5f, 18); break;
            case PLAY:
                p.setStyle(Paint.Style.FILL);
                path.moveTo(8, 5); path.lineTo(19, 12); path.lineTo(8, 19); path.close(); c.drawPath(path, p); break;
            case CLOSE:
                line(c, 6, 6, 18, 18); line(c, 18, 6, 6, 18); break;
            case CLOSE_CIRCLE:
                p.setStyle(Paint.Style.FILL); c.drawCircle(12, 12, 10, p);
                p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFFFFFF); p.setStrokeWidth(2.2f);
                line(c, 8.5f, 8.5f, 15.5f, 15.5f); line(c, 15.5f, 8.5f, 8.5f, 15.5f); break;
            case PAUSE_CIRCLE: {
                int col = p.getColor();
                p.setStyle(Paint.Style.FILL); c.drawCircle(12, 12, 10, p);
                p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFFFFFF); p.setStrokeWidth(2.4f);
                line(c, 9.5f, 8, 9.5f, 16); line(c, 14.5f, 8, 14.5f, 16);
                p.setColor(col);
                break;
            }
            case GAUGE:
                c.drawCircle(12, 12, 9, p);
                line(c, 12, 12, 16, 8);
                for (int i = 0; i < 5; i++) {
                    double a = Math.PI + Math.PI * i / 4;
                    line(c, (float) (12 + Math.cos(a) * 6), (float) (12 + Math.sin(a) * 6), (float) (12 + Math.cos(a) * 7.5), (float) (12 + Math.sin(a) * 7.5));
                }
                break;
            case FOLDER:
                path.moveTo(3, 7); path.lineTo(3, 18); path.quadTo(3, 19, 4, 19); path.lineTo(20, 19); path.quadTo(21, 19, 21, 18);
                path.lineTo(21, 9); path.quadTo(21, 8, 20, 8); path.lineTo(11, 8); path.lineTo(9, 5); path.lineTo(4, 5); path.quadTo(3, 5, 3, 6); path.close();
                c.drawPath(path, p); break;
            case COPY:
                c.drawRoundRect(new RectF(8, 8, 20, 20), 2, 2, p);
                path.moveTo(16, 8); path.lineTo(16, 5); path.quadTo(16, 4, 15, 4); path.lineTo(5, 4); path.quadTo(4, 4, 4, 5); path.lineTo(4, 15); path.quadTo(4, 16, 5, 16); path.lineTo(8, 16);
                c.drawPath(path, p); break;
            case BACK:
                p.setStrokeWidth(2.4f); line(c, 15, 4, 7, 12); line(c, 7, 12, 15, 20); break;
            case FWD:
                p.setStrokeWidth(2.4f); line(c, 9, 4, 17, 12); line(c, 17, 12, 9, 20); break;
            case MORE:
                c.drawCircle(12, 12, 10, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(7.5f, 12, 1.4f, p); c.drawCircle(12, 12, 1.4f, p); c.drawCircle(16.5f, 12, 1.4f, p); break;
            case PLUS:
                p.setStrokeWidth(2.4f); line(c, 12, 5, 12, 19); line(c, 5, 12, 19, 12); break;
            case CHECK:
                p.setStyle(Paint.Style.FILL); c.drawCircle(12, 12, 10, p);
                p.setStyle(Paint.Style.STROKE); p.setColor(0xFFFFFFFF); p.setStrokeWidth(2.4f);
                path.moveTo(7.5f, 12.5f); path.lineTo(10.5f, 15.5f); path.lineTo(16.5f, 9); c.drawPath(path, p); break;
            case REFRESH:
                c.drawArc(new RectF(4, 4, 20, 20), -60, 300, false, p);
                line(c, 19.5f, 4, 19.5f, 9); line(c, 19.5f, 9, 14.5f, 9); break;
            case LINK:
                c.drawRoundRect(new RectF(2.5f, 8.5f, 13, 15.5f), 3.5f, 3.5f, p);
                c.drawRoundRect(new RectF(11, 8.5f, 21.5f, 15.5f), 3.5f, 3.5f, p); break;
            case TRASH:
                line(c, 4, 6, 20, 6); line(c, 9, 6, 10, 3); line(c, 15, 6, 14, 3); line(c, 10, 3, 14, 3);
                path.moveTo(6, 6); path.lineTo(7, 20); path.lineTo(17, 20); path.lineTo(18, 6); c.drawPath(path, p);
                line(c, 10, 10, 10, 16); line(c, 14, 10, 14, 16); break;
            case OPEN:
                path.moveTo(14, 4); path.lineTo(20, 4); path.lineTo(20, 10); c.drawPath(path, p);
                line(c, 20, 4, 11, 13);
                path.reset(); path.moveTo(18, 14); path.lineTo(18, 19); path.quadTo(18, 20, 17, 20); path.lineTo(5, 20); path.quadTo(4, 20, 4, 19);
                path.lineTo(4, 7); path.quadTo(4, 6, 5, 6); path.lineTo(10, 6); c.drawPath(path, p); break;
            case HOME:
                path.moveTo(3, 11); path.lineTo(12, 3.5f); path.lineTo(21, 11); c.drawPath(path, p);
                path.reset(); path.moveTo(5.5f, 9.5f); path.lineTo(5.5f, 20); path.lineTo(18.5f, 20); path.lineTo(18.5f, 9.5f); c.drawPath(path, p); break;
            case VIDEO:
                c.drawRoundRect(new RectF(3, 5, 21, 19), 3, 3, p);
                p.setStyle(Paint.Style.FILL);
                path.moveTo(10, 9); path.lineTo(15.5f, 12); path.lineTo(10, 15); path.close(); c.drawPath(path, p); break;
            case SUN:
                c.drawCircle(12, 12, 4, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4;
                    line(c, (float) (12 + Math.cos(a) * 7), (float) (12 + Math.sin(a) * 7), (float) (12 + Math.cos(a) * 9.5), (float) (12 + Math.sin(a) * 9.5));
                }
                break;
            case MOON:
                path.moveTo(20, 14.5f);
                path.cubicTo(18.5f, 19.5f, 11.5f, 22, 7, 18.5f);
                path.cubicTo(2.5f, 15, 3, 7, 9.5f, 4);
                path.cubicTo(7.5f, 9, 10.5f, 16, 20, 14.5f);
                c.drawPath(path, p); break;
        }
        c.restore();
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2) { c.drawLine(x1, y1, x2, y2, p); }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
