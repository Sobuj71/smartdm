package com.mohammadia.smartdm;

/** ডাউনলোডের অবস্থা বোঝানোর লেখা (তালিকা, নোটিফিকেশন, অ্যাপের ভেতরের ব্যানার) */
final class TxStatus {
    static void strings() {
        T.p("x_running", "⬇ নামছে", "⬇ Downloading");
        T.p("x_done", "✓ ডাউনলোড শেষ", "✓ Download complete");
        T.p("x_sec_active", "এখন নামছে (%d)", "Downloading now (%d)");
        T.p("x_sec_wait", "অপেক্ষায় বা থেমে আছে (%d)", "Waiting or paused (%d)");
        T.p("x_sec_done", "নামানো শেষ (%d)", "Finished (%d)");
        T.p("x_share", "শেয়ার", "Share");
        T.p("x_open", "খুলুন", "Open");
        T.p("x_notif_off", "নোটিফিকেশন বন্ধ আছে, তাই ফোনের ওপরে কী নামছে আর কখন শেষ হলো দেখা যায় না।", "Notifications are off, so the phone can't show what is downloading or when it finishes.");
        T.p("x_notif_on", "নোটিফিকেশন চালু করুন", "Turn on notifications");
    }

    private TxStatus() { }
}
