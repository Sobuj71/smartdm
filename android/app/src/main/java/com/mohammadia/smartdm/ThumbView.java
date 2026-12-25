package com.mohammadia.smartdm;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** ফাইলের ছোট ছবি, কোণে ধরন (MP4, ZIP...) আর শেষ হলে সবুজ টিক। ছবি না থাকলে ধরনের রঙিন আইকন। */
final class ThumbView extends FrameLayout {
    final ImageView pic, mark, center;
    final TextView tag, big;
    final FrameLayout tick;
    private Bitmap shown;
    private String key = "";

    ThumbView(Context c, float wDp, float hDp) {
        super(c);
        setLayoutParams(Ui.lp(Ui.dp(wDp), Ui.dp(hDp)));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(12)); }
        });
        setClipToOutline(true);
        pic = new ImageView(c);
        pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
        addView(pic, new LayoutParams(Ui.MATCH, Ui.MATCH));
        center = new ImageView(c);
        addView(center, new LayoutParams(Ui.dp(hDp * 0.42f), Ui.dp(hDp * 0.42f), Gravity.CENTER));
        big = Ui.one(c, "", hDp / 4.4f, 0, true);
        big.setGravity(Gravity.CENTER);
        addView(big, new LayoutParams(Ui.MATCH, Ui.MATCH));
        mark = new ImageView(c);
        mark.setImageDrawable(new Icon(Icon.PLAY, 0xFFFFFFFF, true));
        mark.setBackground(Ui.round(0x88000000, 14));
        mark.setPadding(Ui.dp(5), Ui.dp(5), Ui.dp(5), Ui.dp(5));
        addView(mark, new LayoutParams(Ui.dp(26), Ui.dp(26), Gravity.CENTER));
        tag = Ui.one(c, "", 9.5f, 0xFFFFFFFF, true);
        tag.setBackground(Ui.round(0xAA000000, 5));
        tag.setPadding(Ui.dp(4), 0, Ui.dp(4), 0);
        LayoutParams tp = new LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.START);
        tp.setMargins(Ui.dp(3), 0, 0, Ui.dp(3));
        addView(tag, tp);
        tick = new FrameLayout(c);
        ImageView t = new ImageView(c);
        t.setImageDrawable(new Icon(Icon.CHECK, 0xFFFFFFFF));
        tick.addView(t, new LayoutParams(Ui.dp(13), Ui.dp(13), Gravity.CENTER));
        tick.setBackground(Ui.round(0xFF16A34A, 10));
        LayoutParams kp = new LayoutParams(Ui.dp(19), Ui.dp(19), Gravity.TOP | Gravity.END);
        kp.setMargins(0, Ui.dp(3), Ui.dp(3), 0);
        addView(tick, kp);
    }

    void bind(Item it) {
        int type = ListFilter.typeOf(it);
        String ext = it.ext();
        if (ext.length() > 4) ext = ext.substring(0, 4);
        Bitmap b = Thumbs.of(it);
        tick.setVisibility(it.status == Item.DONE ? VISIBLE : GONE);
        String k = type + ext + (b != null);
        if (b == shown && k.equals(key)) return;
        shown = b;
        key = k;
        // ধরন অনুযায়ী রং: ভিডিও বেগুনি, গান গোলাপি, APK সবুজ, কাগজ লাল, ছবি নীল, বাকি ধূসর-নীল
        int col = type == 1 ? 0xFF7C3AED : type == 2 ? 0xFFDB2777 : type == 3 ? 0xFF16A34A : type == 4 ? 0xFFDC2626 : type == 5 ? 0xFF2563EB : 0xFF475569;
        setBackgroundColor(col);
        pic.setImageBitmap(b);
        boolean icon = b == null && (type == 1 || type == 2);
        center.setVisibility(icon ? VISIBLE : GONE);
        if (icon) center.setImageDrawable(new Icon(type == 1 ? Icon.VIDEO : Icon.MUSIC, 0xFFFFFFFF));
        big.setVisibility(b == null && !icon ? VISIBLE : GONE);
        big.setText(ext);
        big.setTextColor(0xFFFFFFFF);
        mark.setVisibility(b != null && type == 1 ? VISIBLE : GONE);
        tag.setVisibility(b != null || icon ? VISIBLE : GONE);
        tag.setText(ext);
    }
}
