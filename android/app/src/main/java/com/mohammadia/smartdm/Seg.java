package com.mohammadia.smartdm;

/** একটা কানেকশনের অংশ: start থেকে end (দুটোই সহ), pos পর্যন্ত নামানো হয়েছে। */
public class Seg {
    public long start, end, pos;
    public volatile long speed;
    public volatile String state = "";
    public volatile boolean owned;
    long lastPos = -1;

    public long remaining() { return end - pos + 1; }
    public boolean finished() { return pos > end; }
    public float frac() {
        long len = end - start + 1;
        return len <= 0 ? 1f : Math.min(1f, (pos - start) / (float) len);
    }
}
