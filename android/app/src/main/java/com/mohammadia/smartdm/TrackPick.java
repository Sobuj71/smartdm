package com.mohammadia.smartdm;

import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** নতুন ডাউনলোডের পাতায় অডিওর ভাষা আর সাবটাইটেল বাছাই */
final class TrackPick {
    private static final String CODE = "[A-Za-z]{2,3}(-[A-Za-z0-9]{1,12}){0,3}";

    final List<String> audio = new ArrayList<>();
    final Map<String, Boolean> subs = new LinkedHashMap<>();   // ভাষা → স্বয়ংক্রিয় কিনা
    final LinkedHashSet<String> chosen = new LinkedHashSet<>();
    String audioLang = "";

    boolean hasSubList() { return !subs.isEmpty(); }

    /** yt-dlp-এর তথ্য থেকে: একাধিক ভাষার অডিও, নিজের দেওয়া সাবটাইটেল, আর স্বয়ংক্রিয় বাংলা/ইংরেজি/মূল ভাষা */
    static TrackPick read(JSONObject j) {
        TrackPick p = new TrackPick();
        if (j == null) return p;
        LinkedHashSet<String> langs = new LinkedHashSet<>();
        JSONArray f = j.optJSONArray("formats");
        for (int i = 0; f != null && i < f.length(); i++) {
            JSONObject x = f.optJSONObject(i);
            if (x == null || !"none".equals(x.optString("vcodec"))) continue;
            String l = x.optString("language");
            if (l.matches(CODE)) langs.add(l);
        }
        if (langs.size() > 1) p.audio.addAll(langs);
        JSONObject own = j.optJSONObject("subtitles"), auto = j.optJSONObject("automatic_captions");
        for (Iterator<String> it = own == null ? null : own.keys(); it != null && it.hasNext() && p.subs.size() < 30; ) {
            String l = it.next();
            if (l.matches(CODE)) p.subs.put(l, false);
        }
        for (Iterator<String> it = auto == null ? null : auto.keys(); it != null && it.hasNext() && p.subs.size() < 30; ) {
            String l = it.next();
            if (!p.subs.containsKey(l) && l.matches(CODE) && (l.equals("bn") || l.equals("en") || l.endsWith("-orig"))) p.subs.put(l, true);
        }
        return p;
    }

    static String name(String code) {
        String c = code.replace("-orig", "");
        String n = Locale.forLanguageTag(c).getDisplayName(new Locale(T.bn ? "bn" : "en"));
        return n == null || n.isEmpty() ? code : n;
    }

    /** ভিডিওর পাতায় সারিগুলো বসায় */
    void addTo(AddActivity a, LinearLayout parent) {
        if (!audio.isEmpty()) {
            TextView t = row(a, parent, T.s("gd_audio_lang"), T.s("gd_audio_orig"));
            t.setOnClickListener(v -> {
                String[] names = new String[audio.size() + 1];
                names[0] = T.s("gd_audio_orig");
                for (int i = 0; i < audio.size(); i++) names[i + 1] = name(audio.get(i)) + " (" + audio.get(i) + ")";
                new AlertDialog.Builder(a).setTitle(T.s("gd_audio_lang")).setItems(names, (d, w) -> {
                    audioLang = w == 0 ? "" : audio.get(w - 1);
                    t.setText(T.s("gd_audio_lang") + ": " + names[w] + "  ▾");
                }).show();
            });
        }
        if (!subs.isEmpty()) {
            TextView t = row(a, parent, T.s("gd_subs"), T.s("gd_none"));
            t.setOnClickListener(v -> {
                List<String> keys = new ArrayList<>(subs.keySet());
                CharSequence[] names = new CharSequence[keys.size()];
                boolean[] on = new boolean[keys.size()];
                for (int i = 0; i < names.length; i++) {
                    names[i] = name(keys.get(i)) + (subs.get(keys.get(i)) ? " • " + T.s("gd_auto") : "");
                    on[i] = chosen.contains(keys.get(i));
                }
                new AlertDialog.Builder(a).setTitle(T.s("gd_subs"))
                        .setMultiChoiceItems(names, on, (d, w, x) -> on[w] = x)
                        .setPositiveButton(T.s("ok"), (d, w) -> {
                            chosen.clear();
                            StringBuilder s = new StringBuilder();
                            for (int i = 0; i < on.length && chosen.size() < 10; i++) {
                                if (!on[i]) continue;
                                chosen.add(keys.get(i));
                                if (s.length() > 0) s.append(", ");
                                s.append(name(keys.get(i)));
                            }
                            t.setText(T.s("gd_subs") + ": " + (s.length() == 0 ? T.s("gd_none") : s) + "  ▾");
                        })
                        .setNegativeButton(T.s("cancel"), null)
                        .show();
            });
        }
    }

    private static TextView row(AddActivity a, LinearLayout parent, String label, String value) {
        TextView t = Ui.text(a, label + ": " + value + "  ▾", 13.5f, Pal.text, false);
        t.setPadding(Ui.dp(12), Ui.dp(11), Ui.dp(12), Ui.dp(11));
        t.setBackground(Ui.round(Pal.card2, 12, Pal.stroke, 1));
        parent.addView(t, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 6, 0, 0));
        return t;
    }

    /** ডাউনলোডের format-এ যা যোগ হবে, যেমন "|subs=bn,en|alang=hi" */
    String token(boolean audioOnly, boolean generic) {
        String s = "";
        if (!audioOnly) {
            if (!chosen.isEmpty()) s += "|subs=" + String.join(",", chosen);
            else if (generic) s += "|subs";
        }
        if (!audioLang.isEmpty()) s += "|alang=" + audioLang;
        return s;
    }
}
