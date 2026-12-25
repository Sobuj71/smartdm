package com.mohammadia.smartdm;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.util.HashSet;
import java.util.Set;

/**
 * ডাউনলোডের অ্যানিমেশন: থ্রিডি গোলা ফাইলের আইকন গিলে ফেলে, তারপর ধূমকেতু হয়ে প্রোগ্রেস বার ধরে এগোয়, শেষে টিক।
 * পিসির src/orb.js-এর সঙ্গে একই সময়-রেখা ও মাপ (মাপ dp-তে)।
 */
public class OrbView extends View {
    private static final float INTRO = 2700, DONE_IN = 900, PI = (float) Math.PI;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();

    private String name = "", ext = "", info = "", doneText = "";
    private float pct;
    private int status;
    private boolean known = true, started;
    private float t0, prev, shown, doneAt = -1;

    public OrbView(Context c) { super(c); }

    /** প্রতিটা ডাউনলোডে গেলার দৃশ্য একবারই চলে */
    public void set(Item it, String info, String doneText) {
        name = it.name; ext = it.ext(); this.info = info; this.doneText = doneText;
        pct = it.status == Item.DONE ? 1 : it.frac();
        status = it.status;
        known = it.total > 0 || it.status == Item.DONE;
        if (!started && (!name.isEmpty() || status == Item.ERROR)) {
            SharedPreferences sp = getContext().getSharedPreferences("orb", Context.MODE_PRIVATE);
            Set<String> ate = new HashSet<>(sp.getStringSet("ate", new HashSet<>()));
            String key = String.valueOf(it.id);
            boolean fresh = status != Item.DONE && status != Item.ERROR && !ate.contains(key);
            if (fresh) { if (ate.size() > 200) ate.clear(); ate.add(key); sp.edit().putStringSet("ate", ate).apply(); }
            float now = SystemClock.uptimeMillis();
            t0 = fresh ? now : now - INTRO; prev = now; shown = 0; doneAt = -1; started = true;
        }
        invalidate();
    }

    /** অন্য ডাউনলোড দেখানোর আগে */
    public void reset() { started = false; doneAt = -1; shown = 0; }

    private boolean running() { return status == Item.RUNNING || status == Item.CONNECTING || status == Item.SAVING; }

    private boolean settled(float now) {
        if (now - t0 < INTRO) return false;
        if (status == Item.DONE) return doneAt >= 0 && now - doneAt > DONE_IN + 900;
        return !running() && Math.abs(shown - pct) < .002f;
    }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static float lerp(float a, float b, float k) { return a + (b - a) * k; }
    private static float prog(float t, float a, float b) { return clamp((t - a) / (b - a)); }
    private static float inOut(float k) { return k < .5f ? 4 * k * k * k : 1 - (float) Math.pow(-2 * k + 2, 3) / 2; }
    private static float out(float k) { return 1 - (float) Math.pow(1 - k, 3); }
    private static float back(float k) { return Math.max(0, 1 + 2.7f * (float) Math.pow(k - 1, 3) + 1.7f * (float) Math.pow(k - 1, 2)); }
    private static float sin(double a) { return (float) Math.sin(a); }
    private static float cos(double a) { return (float) Math.cos(a); }
    private static int alpha(int color, float a) { return (color & 0x00FFFFFF) | (Math.round(clamp(a) * 255) << 24); }

    // ---------- আঁকার ছোট সাহায্য ----------
    private void fill(int color) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color); }
    private void line(int color, float width) { p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(width); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color); }
    private void shade(Shader s) { p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF); p.setShader(s); }
    private void oval(Canvas c, float x, float y, float rx, float ry) { r.set(x - rx, y - ry, x + rx, y + ry); c.drawOval(r, p); }
    private void rr(Canvas c, float x, float y, float w, float h, float rad) { r.set(x, y, x + w, y + h); c.drawRoundRect(r, rad, rad, p); }
    private void font(float size, int weight) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setTextSize(size); p.setTypeface(weight > 0 ? Typeface.create("sans-serif-medium", weight > 1 ? Typeface.BOLD : Typeface.NORMAL) : Typeface.DEFAULT); }
    private void text(Canvas c, String s, float x, float y, Paint.Align a, int color, float al) { p.setTextAlign(a); p.setColor(alpha(color, al)); c.drawText(s, x, y, p); }
    private String cut(String s, float w) {
        if (p.measureText(s) <= w) return s;
        int n = s.length();
        while (n > 1 && p.measureText(s, 0, n) + p.measureText("…") > w) n--;
        if (n > 0 && Character.isHighSurrogate(s.charAt(n - 1))) n--;
        return s.substring(0, n) + "…";
    }

    private void fileIcon(Canvas c, float x, float y, float s, float rot) {
        if (s <= .02f) return;
        String e = ext.toLowerCase(java.util.Locale.ROOT);
        String k = e.matches("mp4|mkv|webm|avi|mov|flv|ts|m4v|3gp|vid") ? "video" : e.matches("mp3|m4a|aac|flac|wav|ogg|opus") ? "music"
                : e.matches("zip|rar|7z|gz|tar|bz2|xz|iso") ? "zip" : e.matches("apk|exe|msi|apks|xapk|dmg") ? "app"
                : e.matches("jpg|jpeg|png|gif|webp|bmp|svg|heic") ? "image" : "doc";
        int col = k.equals("video") ? 0xFFF0436B : k.equals("music") ? 0xFFE8A012 : k.equals("zip") ? 0xFFC9822B : k.equals("app") ? 0xFF14A37F
                : k.equals("image") ? 0xFF1A93E0 : e.equals("pdf") ? 0xFFE0453A : 0xFF5B4BE0;
        c.save(); c.translate(x, y); c.rotate((float) Math.toDegrees(rot)); c.scale(s, s);
        fill(0x3328146E); rr(c, -15, -16, 34, 42, 6);
        path.reset(); path.moveTo(-17, -17); path.quadTo(-17, -21, -13, -21); path.lineTo(6, -21); path.lineTo(17, -10); path.lineTo(17, 17);
        path.quadTo(17, 21, 13, 21); path.lineTo(-13, 21); path.quadTo(-17, 21, -17, 17); path.close();
        shade(new LinearGradient(-17, -21, 17, 21, 0xFFFFFFFF, 0xFFDCDCF6, Shader.TileMode.CLAMP)); c.drawPath(path, p);
        path.reset(); path.moveTo(6, -21); path.lineTo(6, -13); path.quadTo(6, -10, 9, -10); path.lineTo(17, -10); path.close(); fill(0xFFB9B8EA); c.drawPath(path, p);
        path.reset();
        switch (k) {
            case "video": fill(col); path.moveTo(-5, -12); path.lineTo(7, -5); path.lineTo(-5, 2); path.close(); c.drawPath(path, p); break;
            case "music": line(col, 2.2f); path.moveTo(-2, 0); path.lineTo(-2, -12); path.lineTo(7, -14); path.lineTo(7, -3); c.drawPath(path, p); fill(col); oval(c, -5, 0, 3.4f, 2.8f); oval(c, 4, -3, 3.4f, 2.8f); break;
            case "zip": fill(col); for (int i = 0; i < 5; i++) c.drawRect(i % 2 == 1 ? 0 : -4, -21 + i * 4.6f, (i % 2 == 1 ? 0 : -4) + 4, -17 + i * 4.6f, p); break;
            case "app": line(col, 2.2f); path.moveTo(0, -13); path.lineTo(0, 0); path.moveTo(-5, -5); path.lineTo(0, 0); path.lineTo(5, -5); c.drawPath(path, p); break;
            case "image": fill(col); oval(c, -5, -9, 3, 3); path.moveTo(-11, 2); path.lineTo(-3, -6); path.lineTo(2, -1); path.lineTo(6, -5); path.lineTo(12, 2); path.close(); c.drawPath(path, p); break;
            default: line(col, 2.2f); for (int i = 0; i < 3; i++) c.drawLine(-10, -11 + i * 5, i == 2 ? 2 : 9, -11 + i * 5, p);
        }
        fill(col); rr(c, -13, 6, 26, 11, 3);
        font(8, 2); String label = ext.isEmpty() ? "FILE" : ext.substring(0, Math.min(4, ext.length())).toUpperCase(java.util.Locale.ROOT);
        text(c, label, 0, 14.6f, Paint.Align.CENTER, 0xFFFFFFFF, 1);
        c.restore();
    }

    /** থ্রিডি গোলা (কেন্দ্র 0,0): আলো ওপর-বাঁয়ে, নিচে আকাশি আভা */
    private void sphere(Canvas c, float rad, boolean err) {
        if (rad <= 0) return;
        int light = err ? 0xFFFFD0D4 : 0xFFCBB8FF, mid = err ? 0xFFE2546A : 0xFF6A3CF5, dark = err ? 0xFF8D1F45 : 0xFF2C0F9E, rim = err ? 0xFFFFB08F : 0xFF7FE6FF;
        shade(new RadialGradient(0, 0, rad * 1.55f, new int[]{alpha(mid, .4f), alpha(mid, .4f), alpha(mid, 0)}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP)); oval(c, 0, 0, rad * 1.55f, rad * 1.55f);
        shade(new RadialGradient(-rad * .2f, -rad * .25f, rad * 1.3f, new int[]{light, mid, dark}, new float[]{0, .38f, 1}, Shader.TileMode.CLAMP)); oval(c, 0, 0, rad, rad);
        shade(new RadialGradient(0, rad * .8f, rad * .95f, alpha(rim, .93f), alpha(rim, 0), Shader.TileMode.CLAMP)); oval(c, 0, 0, rad, rad);
        c.save(); c.translate(-rad * .36f, -rad * .55f); c.rotate(-28.6f); fill(0x99FFFFFF); oval(c, 0, 0, rad * .30f, rad * .15f); c.restore();
    }

    // eyes: 0 খোলা, 1 খুশি, 2 বোজা, 3 ক্রস ; mouth: 0 (হাসি) থেকে 1 (বড় হাঁ)
    private void face(Canvas c, float rad, int eyes, float mouth, float look) {
        if (rad <= 0) return;
        float lw = Math.max(1.4f, rad * .085f);
        for (int s = -1; s <= 1; s += 2) {
            float x = s * rad * .30f + look * rad * .14f, y = -rad * .22f;
            if (eyes == 1) { line(0xFFFFFFFF, lw); float a = rad * .13f; r.set(x - a, y + rad * .04f - a, x + a, y + rad * .04f + a); c.drawArc(r, 198, 144, false, p); }
            else if (eyes == 2) { line(0xFFFFFFFF, lw); c.drawLine(x - rad * .12f, y, x + rad * .12f, y, p); }
            else if (eyes == 3) { line(0xFFFFFFFF, lw); float d = rad * .09f; c.drawLine(x - d, y - d, x + d, y + d, p); c.drawLine(x + d, y - d, x - d, y + d, p); }
            else { fill(0xFFFFFFFF); rr(c, x - rad * .075f, y - rad * .17f, rad * .15f, rad * .34f, rad * .075f); }
        }
        if (mouth > .06f) {
            float mx = look * rad * .12f, my = rad * .28f, rx = rad * (.20f + .26f * mouth), ry = rad * .46f * mouth;
            fill(0xFF1B0758); oval(c, mx, my, rx, ry);
            path.reset(); r.set(mx - rx, my - ry, mx + rx, my + ry); path.addOval(r, Path.Direction.CW);
            c.save(); c.clipPath(path); fill(0xFFB267E8); oval(c, mx, my + ry * .85f, rx * .8f, ry * .6f); c.restore();
        } else {
            line(0xFFFFFFFF, lw);
            float a = eyes == 3 ? rad * .18f : rad * .22f, cx = look * rad * .1f, cy = eyes == 3 ? rad * .48f : rad * .10f;
            r.set(cx - a, cy - a, cx + a, cy + a);
            c.drawArc(r, eyes == 3 ? 216 : 40, eyes == 3 ? 108 : 100, false, p);
        }
    }

    private void shadow(Canvas c, float x, float y, float rx) {
        if (rx <= 0) return;
        c.save(); c.translate(x, y); c.scale(1, .28f);
        shade(new RadialGradient(0, 0, rx, 0x4D4628BE, 0x004628BE, Shader.TileMode.CLAMP)); oval(c, 0, 0, rx, rx);
        c.restore();
    }

    private void track(Canvas c, float x0, float x1, float y, float h, float al) {
        fill(alpha(0xFF806EEB, .20f * al)); rr(c, x0, y - h / 2, x1 - x0, h, h / 2);
        line(alpha(0xFF9682FF, .30f * al), 1); rr(c, x0, y - h / 2, x1 - x0, h, h / 2);
        fill(alpha(0xFF1E0F6E, .14f * al)); rr(c, x0 + 3, y - h / 2 + 2, x1 - x0 - 6, h * .25f, h * .12f);
    }

    private void tube(Canvas c, float x0, float x1, float y, float h, float t, int tone) {   // tone: 0 চলছে, 1 থেমে, 2 ত্রুটি
        if (x1 - x0 < 1) return;
        float w = Math.max(h, x1 - x0);
        int[] col = tone == 2 ? new int[]{0xFFFF9AA8, 0xFFD9415C, 0xFF8D1F45} : tone == 1 ? new int[]{0xFFB9B4DC, 0xFF837CB4, 0xFF57517F} : new int[]{0xFFA98BFF, 0xFF5B2BEA, 0xFF39139F};
        shade(new LinearGradient(0, y - h / 2, 0, y + h / 2, col, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP)); rr(c, x0, y - h / 2, w, h, h / 2);
        if (tone == 0) {
            path.reset(); r.set(x0, y - h / 2, x0 + w, y + h / 2); path.addRoundRect(r, h / 2, h / 2, Path.Direction.CW);
            c.save(); c.clipPath(path);
            float sx = x0 + ((t * .16f) % (w + 90)) - 45;
            shade(new LinearGradient(sx - 40, 0, sx + 40, 0, new int[]{0x00A0F0FF, 0x8CA0F0FF, 0x00A0F0FF}, null, Shader.TileMode.CLAMP));
            c.drawRect(sx - 40, y - h / 2, sx + 40, y + h / 2, p);
            c.restore();
        }
        fill(0x73FFFFFF); rr(c, x0 + 4, y - h / 2 + 2, w - 8, h * .22f, h * .11f);
    }

    /** ধূমকেতু: গোল মাথা, পেছনে দুলতে থাকা লেজ আর কণা */
    private void comet(Canvas c, float x, float y, float rad, float t, int eyes, boolean idle, boolean moving) {
        if (moving) for (int i = 0; i < 7; i++) {
            float k = (t / 520 + i / 7f) % 1;
            fill(alpha(0xFF8C6EFF, .7f * (1 - k))); oval(c, x - rad * 1.4f - k * 34, y + sin(i * 2.4) * rad * .8f, 2.6f * (1 - k), 2.6f * (1 - k));
        }
        float[][] tails = {{-.72f, 2.0f, 0}, {0, 2.7f, 2}, {.72f, 1.9f, 4}};
        for (float[] s : tails) {
            float dy = s[0], w = moving ? sin(t / 90 + s[2]) : 0, w1 = moving ? sin(t / 90 + s[2] + 1) : 0;
            float tx = x - rad * s[1] - w * 3, ty = y + dy * rad * 1.25f + w1 * 3;
            path.reset(); path.moveTo(x, y + dy * rad * .2f - rad * .45f);
            path.quadTo(x - rad * 1.1f, y + dy * rad * .9f - rad * .3f, tx, ty);
            path.quadTo(x - rad * .9f, y + dy * rad * .8f + rad * .4f, x, y + dy * rad * .2f + rad * .45f);
            path.close();
            shade(new LinearGradient(x, y, tx, ty, idle ? 0xFFA39DD0 : 0xFFA57BFF, 0x267FE6FF, Shader.TileMode.CLAMP)); c.drawPath(path, p);
        }
        c.save(); c.translate(x, y + (moving ? sin(t / 90) * 1.2f : 0)); sphere(c, rad, false); face(c, rad, eyes, 0, .9f); c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        if (!started) return;
        float d = getResources().getDisplayMetrics().density;
        float W = getWidth() / d, H = getHeight() / d;
        if (W <= 0 || H <= 0) return;
        float now = SystemClock.uptimeMillis();
        c.save(); c.scale(d, d);
        paintFrame(c, now, W, H);
        c.restore();
        if (!settled(now)) postInvalidateOnAnimation();   // পর্দায় না থাকলে Android নিজেই আঁকা থামিয়ে দেয়
    }

    private void paintFrame(Canvas c, float now, float W, float H) {
        float t = now - t0, dt = Math.max(0, Math.min(100, now - prev));
        prev = now;
        float x0 = 36, x1 = W - 8, by = H * .50f, bh = 14, cr = 17;
        if (t < INTRO) { intro(c, t, W, H, x0, x1, by, bh, cr); return; }
        float target = status == Item.DONE ? 1 : pct;
        shown += (target - shown) * (1 - (float) Math.exp(-dt / 260));
        if (status == Item.DONE) {
            if (doneAt < 0 && shown > .985f) doneAt = now;
            if (doneAt >= 0) { finishFrame(c, now - doneAt, W, H, x0, x1, by, bh); return; }
        } else doneAt = -1;
        boolean run = running(), err = status == Item.ERROR, unknown = run && !known;
        float q = unknown ? .5f - .5f * cos(now / 900) : shown;
        float hx = lerp(x0 + cr, x1 - cr, q);
        track(c, x0, x1, by, bh, 1);
        tube(c, x0, hx, by, bh, now % 100000, err ? 2 : run ? 0 : 1);
        shadow(c, hx, by + 24, 20);
        if (err) { c.save(); c.translate(hx, by); sphere(c, cr + 2, true); face(c, cr + 2, 3, 0, 0); c.restore(); }
        else comet(c, hx, by, cr, now % 100000, run ? (now % 3200 < 130 ? 2 : 0) : 2, !run, run);
        if (!run && !err) for (int i = 0; i < 3; i++) { font(8 + i * 2, 2); text(c, "z", hx + 12 + i * 8, by - 12 - i * 8, Paint.Align.LEFT, Pal.sub, 1); }
        meta(c, W, H, unknown ? "" : Fmt.pct(shownPct()), 1);
    }

    private float shownPct() { return status == Item.DONE ? 1 : pct; }

    private void meta(Canvas c, float W, float H, String percent, float al) {
        float y = H - 8;
        font(13, 2); text(c, percent, W - 8, y, Paint.Align.RIGHT, Pal.text, al);
        float pw = p.measureText(percent);
        font(12, 1); text(c, cut(name, W - pw - 30), 8, y, Paint.Align.LEFT, Pal.text, al);
    }

    // গিলে ফেলা: আসা → টেনে নেওয়া → চিবানো → হাসি → ধূমকেতু হয়ে বারে
    private void intro(Canvas c, float t, float W, float H, float x0, float x1, float by, float bh, float cr) {
        float R = Math.min(34, H * .27f), ox = Math.max(R * 1.8f, W * .22f), oy = H * .46f;
        float morph = inOut(prog(t, 2150, INTRO));
        if (morph > 0) {
            track(c, x0, Math.max(x0 + bh, lerp(ox, x1, out(morph))), by, bh, morph);
            meta(c, W, H, Fmt.pct(shownPct()), morph);
        }
        float pull = inOut(prog(t, 600, 1300)), sx = ox + R + 46;
        orbAt(c, t, ox, oy, R, morph, x0, by, cr);
        if (pull >= 1) return;
        float appear = back(prog(t, 100, 450)), bob = sin(t / 130) * 3 * (1 - pull);
        float ix = lerp(sx, ox + R * .12f, pull), iy = lerp(oy + bob, oy + R * .28f, pull) - sin(pull * PI) * 24;
        float nameA = prog(t, 200, 450) * (1 - prog(t, 600, 900));
        if (nameA > 0) {
            float nx = sx + 28;
            font(13, 1); text(c, cut(name, W - nx - 4), nx, oy - 3, Paint.Align.LEFT, Pal.text, nameA);
            font(11.5f, 0); text(c, cut(info, W - nx - 4), nx, oy + 15, Paint.Align.LEFT, Pal.sub, nameA);
        }
        float s = appear * (pull < .55f ? 1 : lerp(1, .12f, prog(pull, .55f, 1)));
        fileIcon(c, ix, iy, s, -.12f + pull * 2.2f + sin(t / 160) * .08f * (1 - pull));
    }

    private void orbAt(Canvas c, float t, float ox, float oy, float R, float morph, float x0, float by, float cr) {
        float pop = back(prog(t, 0, 380)), mouth = out(prog(t, 150, 550)), sqx = 1, sqy = 1, look = .8f;
        int eyes = 0;
        if (t > 1250) {   // চিবানো
            float k = prog(t, 1250, 1800);
            mouth = k < 1 ? Math.abs(sin(k * PI * 3)) * .5f * (1 - k * .5f) : 0;
            float gulp = sin(clamp((t - 1250) / 750) * PI * 4) * (1 - prog(t, 1250, 2000));
            sqx = 1 + gulp * .14f; sqy = 1 - gulp * .12f; look = 0;
            if (t > 1700) eyes = 1;
        }
        if (t > 2150) { eyes = 0; look = .9f * morph; }
        float x = lerp(ox, x0 + cr, morph), y = lerp(oy + sin(t / 260) * 2 * (1 - morph), by, morph), rad = lerp(R, cr, morph) * pop;
        shadow(c, x, lerp(oy + R * 1.35f, by + 24, morph), rad * 1.3f);
        c.save(); c.translate(x, y); c.scale(sqx, sqy); sphere(c, rad, false); face(c, rad, eyes, mouth, look); c.restore();
        if (t > 1250 && t < 2100) for (int i = 0; i < 9; i++) {   // ঝিকিমিকি
            float k = prog(t, 1250 + i * 25, 1900 + i * 25), a = i * .7f + .3f, d = R * (1.05f + k * .8f), s = 3 * sin(k * PI);
            fill(i % 2 == 1 ? 0xFF7FE6FF : 0xFFA98BFF); oval(c, ox + cos(a) * d, oy + sin(a) * d, s, s);
        }
    }

    private void finishFrame(Canvas c, float t, float W, float H, float x0, float x1, float by, float bh) {
        float k = inOut(prog(t, 0, DONE_IN * .7f)), R = 28;
        if (k < 1) { track(c, x0, x1, by, bh, 1 - k); c.saveLayerAlpha(0, 0, W, H, Math.round((1 - k) * 255)); tube(c, lerp(x0, W / 2, k), lerp(x1, W / 2, k), by, bh, t, 0); c.restore(); }
        float x = lerp(x1 - 17, W / 2, k), y = lerp(by, H * .40f, k), rad = lerp(17, R, back(k));
        shadow(c, x, y + rad * 1.35f, rad * 1.3f);
        c.save(); c.translate(x, y); sphere(c, rad, false);
        float d = out(prog(t, DONE_IN * .6f, DONE_IN));
        if (d > 0) {
            float a = clamp(d / .4f), b = clamp((d - .4f) / .6f);
            path.reset(); path.moveTo(-rad * .42f, rad * .02f);
            path.lineTo(lerp(-rad * .42f, -rad * .12f, a), lerp(rad * .02f, rad * .30f, a));
            if (b > 0) path.lineTo(lerp(-rad * .12f, rad * .44f, b), lerp(rad * .30f, -rad * .28f, b));
            line(0xFFFFFFFF, rad * .17f); c.drawPath(path, p);
        } else face(c, rad, 1, 0, 0);
        c.restore();
        float ring = prog(t, DONE_IN * .7f, DONE_IN + 500);
        if (ring > 0 && ring < 1) { line(alpha(0xFF7FE6FF, 1 - ring), 3 * (1 - ring) + .5f); float rr = R * (1 + ring * .9f); oval(c, W / 2, H * .40f, rr, rr); }
        font(12.5f, 1); text(c, cut(doneText + (name.isEmpty() ? "" : " • " + name), W - 20), W / 2, H - 8, Paint.Align.CENTER, Pal.text, prog(t, DONE_IN * .6f, DONE_IN));
    }
}
