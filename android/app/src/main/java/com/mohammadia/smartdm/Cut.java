package com.mohammadia.smartdm;

import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

/** নতুন ডাউনলোডের পাতায় "শুধু একটা অংশ নামান": শুরু আর শেষের সময় */
final class Cut {
    final LinearLayout view;
    final EditText from, to;
    boolean on;

    private Cut(LinearLayout v, EditText f, EditText t) { view = v; from = f; to = t; }

    static Cut ui(AddActivity a, long durationSec) {
        LinearLayout box = Ui.col(a);
        LinearLayout sr = Ui.row(a);
        sr.setPadding(Ui.dp(4), Ui.dp(6), 0, Ui.dp(2));
        sr.addView(Ui.text(a, T.s("cut_toggle"), 13.5f, Pal.text, false), Ui.lpw(1));
        LinearLayout times = Ui.row(a);
        EditText f = box(a, "0:00"), t = box(a, durationSec > 0 ? VideoX.hms((int) Math.min(durationSec, 30)) : "0:30");
        Cut c = new Cut(box, f, t);
        times.addView(Ui.one(a, T.s("cut_from"), 13, Pal.sub, false));
        times.addView(f, Ui.margins(Ui.lpw(1), 6, 0, 12, 0));
        times.addView(Ui.one(a, T.s("cut_to"), 13, Pal.sub, false));
        times.addView(t, Ui.margins(Ui.lpw(1), 6, 0, 0, 0));
        times.setVisibility(View.GONE);
        sr.addView(Ui.toggle(a, false, (b, v) -> { c.on = v; times.setVisibility(v ? View.VISIBLE : View.GONE); }));
        box.addView(sr);
        box.addView(times, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 4, 4, 0, 4));
        return c;
    }

    static EditText box(AddActivity a, String val) {
        EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setText(val);
        e.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
        e.setTextColor(Pal.text);
        e.setTextSize(14);
        e.setBackground(Ui.round(Pal.card2, 12, Pal.stroke, 1));
        e.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        return e;
    }

    /** "" = পুরো ভিডিও, "|cut=a-b" = অংশ, null = সময় ভুল */
    String token() {
        if (!on) return "";
        int a = VideoX.secs(from.getText().toString()), b = VideoX.secs(to.getText().toString());
        if (a < 0 || b <= a) return null;
        return "|cut=" + a + "-" + b;
    }
}
