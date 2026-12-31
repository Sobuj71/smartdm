package com.mohammadia.smartdm;

/** নতুন সুবিধার বাংলা আর ইংরেজি লেখা (T.java-তে যোগ হয়) */
final class Tx {
    static void load() {
        // নেট ফিরলে নিজে চালু
        T.p("w_net", "নেট নেই, নেট ফিরলে নিজে আবার চালু হবে", "No internet, will resume by itself when it returns");
        T.p("w_wifi", "Wi-Fi-র অপেক্ষায় (শুধু Wi-Fi-তে নামানো চালু)", "Waiting for Wi-Fi (Wi-Fi only is on)");
        T.p("w_cap", "আজকের মোবাইল ডেটা সীমা শেষ, কাল বা Wi-Fi-তে নিজে চলবে", "Today's mobile data limit is used up; resumes tomorrow or on Wi-Fi");
        T.p("w_night", "রাতের সময়ের অপেক্ষায় (%s থেকে শুরু)", "Waiting for night hours (starts at %s)");
        T.p("w_charge", "চার্জে লাগালে নামবে", "Will download while charging");
        T.p("w_battery", "ব্যাটারি কম, চার্জ দিলে নামবে", "Battery low, will download when charging");
        T.p("n_netwait", "নেট নেই, ফিরলে নিজে চালু হবে", "No internet, will resume when it returns");

        // ডেটার হিসাব ও সময়
        T.p("s_data", "ডেটা ও সময়", "Data & timing");
        T.p("s_usage", "কত ডেটা গেল", "Data used");
        T.p("usage_line", "আজ মোবাইল ডেটা %s • Wi-Fi %s\nএই মাসে মোবাইল ডেটা %s • Wi-Fi %s", "Today mobile %s • Wi-Fi %s\nThis month mobile %s • Wi-Fi %s");
        T.p("usage_short", "আজ মোবাইল ডেটা %s", "Mobile data today %s");
        T.p("usage_short_cap", "আজ মোবাইল ডেটা %s / %s", "Mobile data today %s / %s");
        T.p("s_cap", "দৈনিক মোবাইল ডেটা সীমা", "Daily mobile data limit");
        T.p("s_cap_hint", "সীমা শেষ হলে মোবাইল ডেটায় ডাউনলোড থামবে। Wi-Fi-তে বা পরের দিন নিজে চলবে।", "When used up, downloads stop on mobile data and resume on Wi-Fi or the next day.");
        T.p("no_cap", "সীমা নেই", "No limit");
        T.p("s_night", "শুধু রাতে নামান", "Download only at night");
        T.p("s_night_hint", "রাতের প্যাকেজের সময়ে কিউ চলবে, বাকি সময় অপেক্ষা করবে", "The queue runs only in these hours (night packs)");
        T.p("s_night_from", "শুরু %s", "From %s");
        T.p("s_night_to", "শেষ %s", "Until %s");
        T.p("s_charge", "শুধু চার্জে থাকলে নামান", "Download only while charging");
        T.p("s_charge_hint", "বড় ডাউনলোডে ব্যাটারি বাঁচাতে", "Saves battery on big downloads");
        T.p("s_battery", "ব্যাটারি ১৫%-এর নিচে নামলে থামুন", "Pause when battery is below 15%");
        T.p("big_mobile", "আপনি মোবাইল ডেটায় আছেন, এটা প্রায় %s ডেটা খরচ করবে", "You're on mobile data; this will use about %s");

        // ফাইলের ধরন ও খোঁজ
        T.p("ty_all", "সব ধরন", "All types");
        T.p("ty_video", "ভিডিও", "Video");
        T.p("ty_music", "গান", "Music");
        T.p("ty_apk", "অ্যাপ", "Apps");
        T.p("ty_doc", "ডকুমেন্ট", "Documents");
        T.p("ty_image", "ছবি", "Images");
        T.p("ty_other", "অন্যান্য", "Other");
        T.p("search_hint", "নাম দিয়ে খুঁজুন", "Search by name");
        T.p("no_match", "এই খোঁজে কিছু নেই", "Nothing matches");

        // MP3, সাবটাইটেল, প্লেলিস্ট
        T.p("q_mp3", "শুধু গান (MP3)", "Audio only (MP3)");
        T.p("subs_toggle", "সাবটাইটেলও নামান (%s)", "Also download subtitles (%s)");
        T.p("lang_bn", "বাংলা", "Bangla");
        T.p("lang_en", "ইংরেজি", "English");
        T.p("pl_check", "পুরো প্লেলিস্ট দেখুন", "See the whole playlist");
        T.p("pl_loading", "প্লেলিস্টের তালিকা আনা হচ্ছে…", "Fetching the playlist…");
        T.p("pl_title", "প্লেলিস্ট: %d টা ভিডিও", "Playlist: %d videos");
        T.p("pl_more", "মোট %d টার প্রথম %d টা", "First %d of %d");
        T.p("pl_quality", "সব ভিডিওর মান", "Quality for all videos");
        T.p("pl_add", "সব %d টা নামান", "Download all %d");
        T.p("pl_later", "কিউতে রাখুন", "Add to queue");
        T.p("pl_added", "%d টা ভিডিও তালিকায় যোগ হলো", "%d videos added");
        T.p("pl_failed", "প্লেলিস্ট পড়া যায়নি", "Couldn't read the playlist");

        // পিসিতে পাঠানো
        T.p("s_pc", "পিসি", "PC");
        T.p("pc_none", "এখনো কোনো পিসি যুক্ত নেই। পিসির SmartDM-এ \"ফোন থেকে লিংক\" চালু করে QR দেখান।", "No PC linked yet. On the PC's SmartDM turn on \"Links from phone\" and show the QR.");
        T.p("pc_linked", "যুক্ত: %s", "Linked: %s");
        T.p("pc_scan", "QR স্ক্যান করে যুক্ত করুন", "Scan the QR to link");
        T.p("pc_manual", "ঠিকানা আর কোড লিখে যুক্ত করুন", "Link with address and code");
        T.p("pc_addr", "পিসির ঠিকানা (যেমন 192.168.0.5:6801)", "PC address (e.g. 192.168.0.5:6801)");
        T.p("pc_code", "কোড (৮ অক্ষর)", "Code (8 letters)");
        T.p("pc_forget", "পিসি সরান", "Unlink PC");
        T.p("pc_test", "পরীক্ষা করুন", "Test");
        T.p("pc_ok", "পিসির সাথে যুক্ত হয়েছে", "Linked to the PC");
        T.p("pc_fail", "পিসি পাওয়া যায়নি। দুটো একই Wi-Fi-তে আছে কিনা, পিসিতে \"ফোন থেকে লিংক\" চালু কিনা, আর Windows Firewall-এ SmartDM-কে অনুমতি দেওয়া আছে কিনা দেখুন।", "Couldn't reach the PC. Check that both are on the same Wi-Fi, \"Links from phone\" is on, and Windows Firewall allows SmartDM.");
        T.p("pc_nowifi", "ফোন Wi-Fi-তে যুক্ত নেই। পিসি যে Wi-Fi বা রাউটারে আছে সেটায় ফোন যুক্ত করুন (অথবা পিসিকে ফোনের হটস্পটে নিন)।", "This phone isn't on Wi-Fi. Join the same Wi-Fi or router as the PC (or connect the PC to this phone's hotspot).");
        T.p("pc_bad_code", "কোড মেলেনি। পিসিতে দেখানো নতুন কোডটা দিন।", "The code didn't match. Use the code shown on the PC.");
        T.p("pc_bad_qr", "এটা SmartDM-এর QR নয়", "This isn't a SmartDM QR");
        T.p("pc_send", "পিসিতে পাঠান", "Send to PC");
        T.p("pc_sent", "পিসিতে পাঠানো হয়েছে, সেখানে নামবে", "Sent to the PC; it will download there");
        T.p("pc_scan_fail", "QR স্ক্যানার চালু হয়নি, ঠিকানা আর কোড নিজে লিখুন", "The QR scanner didn't start; enter the address and code");

        // প্লেয়ার
        T.p("play", "চালান", "Play");
        T.p("open_other", "অন্য অ্যাপে খুলুন", "Open in another app");
        T.p("bg_play", "স্ক্রিন বন্ধ করলেও গান চলবে", "Keeps playing with the screen off");
        T.p("ch_player", "গান চলছে", "Now playing");
        T.p("cant_play", "এই ফাইলটা চালানো গেল না", "Couldn't play this file");
        TxMore.load();   // Snaptube/Vidmate-এর মতো নতুন সুবিধার লেখা
    }
}
