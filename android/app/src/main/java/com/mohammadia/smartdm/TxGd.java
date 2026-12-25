package com.mohammadia.smartdm;

/** টরেন্ট, লাইভ রেকর্ড, ZIP আর হ্যাশ যাচাইয়ের লেখা */
final class TxGd {
    static void load() {
        T.p("gd_peers", "পিয়ার খোঁজা হচ্ছে…", "Looking for peers…");
        T.p("gd_bt_state", "টরেন্ট নামছে • %d কানেকশন", "Torrent downloading • %d connections");
        T.p("gd_bt_failed", "টরেন্ট ডাউনলোড ব্যর্থ", "Torrent download failed");
        T.p("gd_bt_title", "টরেন্ট", "Torrent");
        T.p("gd_bt_note", "নামার সময় একই ফাইলের অংশ অন্যদের কাছেও যায়; শেষ হলে আর শেয়ার হয় না। বড় ফাইল হলে Wi-Fi ব্যবহার করুন।", "Parts of the file are also uploaded to others while downloading; sharing stops when it finishes. Use Wi-Fi for big files.");
        T.p("gd_bt_file", "টরেন্ট ফাইল বাছুন", "Choose a torrent file");
        T.p("gd_live_note", "🔴 লাইভ চলছে: রেকর্ড শুরু হবে, \"রেকর্ড থামান\" চাপলে ফাইল সেভ হবে।", "🔴 Live now: recording will start. Tap \"Stop recording\" to save the file.");
        T.p("gd_live_start", "রেকর্ড শুরু", "Start recording");
        T.p("gd_live_stop", "রেকর্ড থামান", "Stop recording");
        T.p("gd_recording", "রেকর্ড হচ্ছে %s", "Recording %s");
        T.p("gd_no_live", "লাইভ স্ট্রিম পাওয়া যায়নি", "Live stream not found");
        T.p("gd_zip_show", "ZIP-এর ভেতরের ফাইল বেছে নিন", "Choose files inside the ZIP");
        T.p("gd_zip_reading", "ZIP-এর ভেতরের তালিকা আনা হচ্ছে…", "Reading the ZIP contents…");
        T.p("gd_zip_get", "বাছাই করা ফাইল নামান", "Download selected");
        T.p("gd_zip_norange", "সার্ভার অংশ করে নামাতে দেয় না", "The server does not allow partial downloads");
        T.p("gd_zip_bad", "ZIP ফাইলটা পড়া গেল না", "Could not read the ZIP file");
        T.p("gd_zip_crc", "ফাইল যাচাই ব্যর্থ: ZIP-এর হিসাবের সাথে মেলে না", "File check failed: it does not match the ZIP record");
        T.p("gd_hash", "হ্যাশ যাচাই", "Verify hash");
        T.p("gd_hash_hint", "সাইটে দেওয়া MD5 / SHA-1 / SHA-256 পেস্ট করুন", "Paste the MD5 / SHA-1 / SHA-256 from the site");
        T.p("gd_hash_compare", "মিলিয়ে দেখুন", "Compare");
        T.p("gd_hash_busy", "হিসাব করা হচ্ছে…", "Calculating…");
        T.p("gd_hash_ok", "✅ মিলেছে: ফাইলটা ঠিকমতো নেমেছে।", "✅ Match: the file downloaded correctly.");
        T.p("gd_hash_bad", "❌ মেলেনি: ফাইলটা নষ্ট বা আলাদা হতে পারে।", "❌ No match: the file may be damaged or different.");
        T.p("gd_hash_invalid", "হ্যাশটা ঠিক নয়", "Not a valid hash");
        T.p("gd_hash_fail", "ফাইলটা পড়া গেল না", "Could not read the file");
        T.p("gd_hash_mine", "এই ফাইলের SHA-256:", "SHA-256 of this file:");
    }
    private TxGd() { }
}
