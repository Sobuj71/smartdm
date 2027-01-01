package com.mohammadia.smartdm;

import java.util.Locale;

/** ডাউনলোড তালিকা সাজানোর নিয়ম (Android-এর কিছু লাগে না, তাই আলাদা পরীক্ষা করা যায়) */
final class ListSort {
    static final String[] KEYS = {"date-desc", "date-asc", "name-asc", "name-desc", "size-desc", "size-asc"};

    static int compare(String key, String an, long asize, long atime, String bn, long bsize, long btime) {
        int c;
        if (key.startsWith("name-")) c = natural(an, bn) * (key.endsWith("asc") ? 1 : -1);
        else if (key.startsWith("size-")) {
            if ((asize > 0) != (bsize > 0)) return asize > 0 ? -1 : 1;   // অজানা সাইজ সবসময় শেষে
            c = Long.compare(asize, bsize) * (key.endsWith("asc") ? 1 : -1);
        } else return Long.compare(atime, btime) * (key.endsWith("asc") ? 1 : -1);
        return c != 0 ? c : Long.compare(btime, atime);
    }

    /** "ফাইল 2" আগে, "ফাইল 10" পরে */
    static int natural(String a, String b) {
        String x = a == null ? "" : a.toLowerCase(Locale.ROOT), y = b == null ? "" : b.toLowerCase(Locale.ROOT);
        int i = 0, j = 0;
        while (i < x.length() && j < y.length()) {
            char p = x.charAt(i), q = y.charAt(j);
            if (Character.isDigit(p) && Character.isDigit(q)) {
                int s = i, t = j;
                while (i < x.length() && Character.isDigit(x.charAt(i))) i++;
                while (j < y.length() && Character.isDigit(y.charAt(j))) j++;
                String m = x.substring(s, i).replaceFirst("^0+(?!$)", ""), n = y.substring(t, j).replaceFirst("^0+(?!$)", "");
                if (m.length() != n.length()) return m.length() - n.length();
                int c = m.compareTo(n);
                if (c != 0) return c;
            } else {
                if (p != q) return p - q;
                i++;
                j++;
            }
        }
        return (x.length() - i) - (y.length() - j);
    }

    private ListSort() { }
}
