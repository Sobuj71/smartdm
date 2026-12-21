package com.mohammadia.smartdm;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;

import java.util.Calendar;
import java.util.Locale;

/**
 * এখন ডাউনলোড চলতে পারবে কিনা: নেট, শুধু Wi-Fi, দৈনিক ডেটা সীমা, রাতের সময়, চার্জ আর ব্যাটারি।
 * না পারলে কারণটা বলে, আর অ্যাপ বন্ধ থাকলেও ঠিক সময়ে বা শর্ত মিললে ফোন যেন SmartDM-কে জাগায় তার ব্যবস্থা করে।
 */
final class Gate {
    static final int JOB_MAIN = 7701, JOB_WIFI = 7702;
    static long battAt;
    static int battPct = -1;
    static boolean charging = true;
    static String lastPlan = "";

    static boolean online() {
        try {
            ConnectivityManager cm = (ConnectivityManager) Hub.app.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) { return true; }
    }

    static void battery() {
        long now = System.currentTimeMillis();
        if (now - battAt < 5000) return;
        battAt = now;
        try {
            Intent b = Hub.app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b == null) return;
            int lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            battPct = lvl >= 0 && sc > 0 ? lvl * 100 / sc : -1;
            charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        } catch (Exception ignored) { }
    }

    static int nowMin() { Calendar c = Calendar.getInstance(); return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); }

    static boolean inNight(int m) {
        int a = PrefsX.nightFrom(), b = PrefsX.nightTo();
        if (a == b) return true;
        return a < b ? (m >= a && m < b) : (m >= a || m < b);   // রাত ১১টা থেকে সকাল ৭টা: মাঝরাত পার হয়
    }

    /** এখন চলতে না পারলে তার কারণ, পারলে null */
    static String reason() {
        if (!online()) return T.s("w_net");
        boolean wifi = Hub.onWifi();
        if (Prefs.wifiOnly() && !wifi) return T.s("w_wifi");
        if (!wifi && Usage.capReached()) return T.s("w_cap");
        if (PrefsX.night() && !inNight(nowMin())) return T.f("w_night", PrefsX.hm(PrefsX.nightFrom()));
        if (PrefsX.chargeOnly() || PrefsX.lowBattery()) {
            battery();
            if (PrefsX.chargeOnly() && !charging) return T.s("w_charge");
            if (PrefsX.lowBattery() && !charging && battPct >= 0 && battPct < 15) return T.s("w_battery");
        }
        return null;
    }

    /** কতক্ষণ পর রাতের সময় শুরু (মিলিসেকেন্ড) */
    static long msToNight() {
        if (!PrefsX.night() || inNight(nowMin())) return 0;
        int d = PrefsX.nightFrom() - nowMin();
        if (d <= 0) d += 24 * 60;
        return d * 60_000L;
    }

    static long msToMidnight() {
        Calendar c = Calendar.getInstance();
        long now = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 1); c.set(Calendar.SECOND, 0);
        return c.getTimeInMillis() - now;
    }

    /**
     * কিউতে অপেক্ষার ডাউনলোড থাকলে ফোনকে বলে রাখা: নেট এলে, চার্জে লাগালে, রাতের সময় হলে বা নির্দিষ্ট সময় পর
     * SmartDM-কে জাগাতে (অ্যাপ বন্ধ বা ফোন রিস্টার্ট হলেও)। waitMs = নেট ফেরার পরের চেষ্টা কত পরে।
     */
    static void plan(boolean need, long waitMs) {
        try {
            JobScheduler js = (JobScheduler) Hub.app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (!need) {
                if (!lastPlan.isEmpty()) { js.cancel(JOB_MAIN); js.cancel(JOB_WIFI); lastPlan = ""; }
                return;
            }
            boolean capWait = !Hub.onWifi() && Usage.capReached();
            long latency = Math.max(waitMs, msToNight());
            if (capWait) latency = Math.max(latency, msToMidnight());
            String sig = String.format(Locale.US, "%b|%b|%b|%b|%d", Prefs.wifiOnly(), PrefsX.chargeOnly(), PrefsX.lowBattery(), capWait, latency / 300_000);
            if (sig.equals(lastPlan)) return;
            lastPlan = sig;
            ComponentName cn = new ComponentName(Hub.app, WakeJob.class);
            JobInfo.Builder b = new JobInfo.Builder(JOB_MAIN, cn)
                    .setRequiredNetworkType(Prefs.wifiOnly() ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true);
            if (latency > 0) b.setMinimumLatency(latency);
            if (PrefsX.chargeOnly()) b.setRequiresCharging(true);
            if (PrefsX.lowBattery() && Build.VERSION.SDK_INT >= 26) b.setRequiresBatteryNotLow(true);
            js.schedule(b.build());
            if (capWait && !Prefs.wifiOnly()) {   // ডেটা সীমা শেষ: Wi-Fi পেলে তখনই
                JobInfo.Builder w = new JobInfo.Builder(JOB_WIFI, cn).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setPersisted(true);
                if (msToNight() > 0) w.setMinimumLatency(msToNight());
                if (PrefsX.chargeOnly()) w.setRequiresCharging(true);
                js.schedule(w.build());
            } else js.cancel(JOB_WIFI);
        } catch (Exception e) {
            android.util.Log.w("SmartDM", "plan failed: " + e);
        }
    }
}
