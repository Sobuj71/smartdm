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
        T.p("tab_share", "শেয়ার", "Share");
        T.p("sh_pick_title", "ফাইল বাছুন", "Choose files");
        T.p("sh_next", "পরের ধাপ", "Next");
        T.p("sh_other_file", "ফোনের অন্য ফাইল বাছুন", "Pick another file on the phone");
        T.p("sh_files_hint", "নিচে SmartDM দিয়ে নামানো ও নেওয়া ফাইল।", "Below: files downloaded or received with SmartDM.");
        T.p("sh_need_perm", "এগুলো দেখাতে ফোনের অনুমতি লাগবে।", "Permission is needed to show these.");
        T.p("sh_allow", "অনুমতি দিন", "Allow");
        T.p("sh_perm_denied", "অনুমতি দেওয়া হয়নি। Settings → Apps → SmartDM → Permissions থেকে চালু করা যায়।", "Permission was not given. You can turn it on in Settings → Apps → SmartDM → Permissions.");
        T.p("sh_pc", "পিসির সাথে কানেক্ট", "Connect to a PC");
        T.p("sh_pc_hint", "কানেক্ট হলে পিসি থেকেই ফোনের ছবি, ভিডিও, গান দেখা ও নামানো যায়।", "Once connected, the PC can see and copy this phone's photos, videos and music.");
        T.p("sh_pc_connect", "QR স্ক্যান করে কানেক্ট করুন", "Scan the QR to connect");
        T.p("sh_asking", "পিসিতে অনুমতি চাওয়া হচ্ছে…", "Asking the PC…");
        T.p("sh_asking_hint", "পিসির SmartDM-এ Accept চাপুন।", "Press Accept in SmartDM on the PC.");
        T.p("sh_refused", "পিসিতে কানেক্টের অনুমতি দেওয়া হয়নি", "The PC did not accept the connection");
        T.p("sh_linked", "%1$s-এর সাথে কানেক্টেড", "Connected to %1$s");
        T.p("sh_link_sees", "পিসিটা এখন এই ফোনের ছবি, ভিডিও, গান, অ্যাপ, SmartDM-এর ফাইল আর অনুমতি দিলে ডকুমেন্টও দেখতে ও নিতে পারে। ফাইল দেওয়া-নেওয়া শেষ হলে সংযোগ নিজে কেটে যাবে।", "That PC can now see and copy this phone's photos, videos, music, apps, SmartDM files and, if you allow it, documents. The connection closes by itself once a transfer finishes.");
        T.p("sh_send_files", "ফাইল পাঠান", "Send files");
        T.p("sh_unlink", "সংযোগ কাটুন", "Disconnect");
        T.p("sh_link_channel", "পিসির সংযোগ", "PC connection");
        T.p("sh_allow_docs", "পিসিকে ডকুমেন্ট দেখার অনুমতি দিন", "Let the PC see documents");
        T.p("sh_scan_hint", "অন্য যন্ত্রের QR কোডটা ক্যামেরার সামনে ধরুন", "Point the camera at the QR code on the other device");
        T.p("sh_cam_denied", "ক্যামেরার অনুমতি দেওয়া হয়নি। ফোনের Settings → Apps → SmartDM → Permissions-এ Camera চালু করুন।", "Camera permission was not given. Turn it on in Settings → Apps → SmartDM → Permissions.");
        T.p("sh_receiving", "ফাইল নেওয়া হচ্ছে", "Receiving files");
        T.p("sh_sending", "ফাইল পাঠানো হচ্ছে", "Sending files");
        T.p("sh_got_all", "সব ফাইল এসে গেছে", "All files received");
        T.p("sh_partial", "কিছু ফাইল হয়নি", "Some files failed");
        T.p("sh_cancelled", "বাতিল করা হয়েছে", "Cancelled");
        T.p("sh_from", "%1$s থেকে", "From %1$s");
        T.p("sh_to", "%1$s-এ", "To %1$s");
        T.p("sh_bytes", "%1$s / %2$s", "%1$s of %2$s");
        T.p("sh_count", "%1$d / %2$d টা ফাইল", "%1$d of %2$d files");
        T.p("sh_left", "বাকি %1$s", "%1$s left");
        T.p("sh_took", "সময় %1$s • গড়ে %2$s", "Took %1$s • average %2$s");
        T.p("sh_starting", "শুরু হচ্ছে…", "Starting…");
        T.p("sh_more", "আরও %1$d টা ফাইল", "%1$d more files");
        T.p("sh_saving", "সেভ হচ্ছে…", "Saving…");
        T.p("sh_waiting", "অপেক্ষায়", "Waiting");
        T.p("sh_cancel", "পাঠানো বাতিল করুন", "Cancel sending");
        T.p("gl_month", "এ মাসে ডাউনলোডে গেছে", "Downloaded this month");
        T.p("gl_days", "শেষ হওয়া ফাইল, গত ১০ দিন", "Finished files, last 10 days");
        T.p("gl_idle", "এখন কিছু নামছে না", "Nothing is downloading");
        T.p("gl_files", "%dটা ফাইল", "%d files");
        T.p("sh_msg_from", "%s থেকে মেসেজ", "Message from %s");
        T.p("sh_msg_channel", "শেয়ারের মেসেজ", "Share messages");
        T.p("sh_msg", "মেসেজ পাঠান", "Send a message");
        T.p("sh_msg_hint", "লেখা, লিংক বা নম্বর", "Text, link or number");
        T.p("sh_msg_send", "লেখা পাঠান", "Send text");
        T.p("sh_msg_sent", "লেখা গেছে", "Text sent");
        T.p("sh_saved", "আগের যন্ত্র", "Earlier devices");
        T.p("sh_saved_hint", "চাপলে বাছা হয়, একাধিকও যায়। চেপে ধরলে ভুলে যাবে।", "Tap to select, several at once. Long-press to forget.");
        T.p("sh_forget", "ভুলে যান", "Forget");
        T.p("sh_send_to", "%d টা যন্ত্রে পাঠান", "Send to %d device(s)");
        T.p("sh_history", "আগের দেওয়া-নেওয়া ও মেসেজ", "History and messages");
        T.p("sh_history_clear", "মুছুন", "Clear");
        T.p("sh_history_none", "এখনো কিছু নেই", "Nothing yet");
        T.p("sh_all", "সব যন্ত্র", "All devices");
        T.p("sh_copied", "কপি হয়েছে", "Copied");
        T.p("sh_new_code", "নতুন কোড (আগের যন্ত্র আর পাঠাতে পারবে না)", "New code (earlier devices can no longer send)");
        T.p("sh_busy", "আগের পাঠানো এখনো চলছে", "The last send is still running");
        T.p("sh_title", "পাঠান / নিন", "Send / Receive");
        T.p("sh_sub", "একই Wi-Fi বা হটস্পটের ফোন আর পিসির সাথে। ইন্টারনেট বা MB লাগে না।", "With phones and PCs on the same Wi-Fi or hotspot. No internet or mobile data needed.");
        T.p("sh_send", "পাঠান", "Send");
        T.p("sh_recv", "নিন", "Receive");
        T.p("sh_recv_hint", "যিনি পাঠাবেন তিনি এই QR স্ক্যান করবেন, অথবা ঠিকানা আর কোড লিখবেন। এই সময় অ্যাপটা খোলা রাখুন।", "The sender scans this QR, or types the address and code. Keep the app open.");
        T.p("sh_no_net", "ফোন কোনো Wi-Fi বা হটস্পটে নেই। Wi-Fi-তে যুক্ত হোন বা হটস্পট চালু করে আবার \"নিন\" চাপুন।", "This phone is not on Wi-Fi or a hotspot. Join Wi-Fi or turn on the hotspot, then press \"Receive\" again.");
        T.p("sh_addr", "ঠিকানা", "Address");
        T.p("sh_code", "কোড", "Code");
        T.p("sh_closed", "সব ফাইল এসে গেছে। সংযোগ বন্ধ।", "All files received. Disconnected.");
        T.p("sh_again", "আবার নিন", "Receive again");
        T.p("sh_peer_closed", "অন্য যন্ত্রে সংযোগ বন্ধ হয়ে গেছে। সেখানে \"আবার নিন\" চাপতে বলুন।", "The other device has disconnected. Ask them to press \"Receive again\".");
        T.p("sh_stop", "নেওয়া বন্ধ করুন", "Stop receiving");
        T.p("sh_hotspot", "হটস্পট চালু করুন", "Turn on hotspot");
        T.p("sh_port", "পোর্ট 6801 অন্য প্রোগ্রাম ব্যবহার করছে", "Port 6801 is used by another app");
        T.p("sh_step_files", "১. ফাইল বাছুন", "1. Choose files");
        T.p("sh_photos", "ছবি", "Photos");
        T.p("sh_videos", "ভিডিও", "Videos");
        T.p("sh_music", "গান", "Music");
        T.p("sh_files", "ফাইল", "Files");
        T.p("sh_apps", "অ্যাপ", "Apps");
        T.p("sh_picked", "%1$d টা বাছা, মোট %2$s", "%1$d selected, %2$s in total");
        T.p("sh_clear", "বাছা বাদ দিন", "Clear");
        T.p("sh_step_peer", "২. কাকে পাঠাবেন", "2. Send to");
        T.p("sh_step_peer_hint", "অন্য যন্ত্রে \"নিন\" চালু করুন, তারপর নিচের যেকোনো একটা।", "Turn on \"Receive\" on the other device, then use one of these.");
        T.p("sh_find", "কাছের যন্ত্র খুঁজুন", "Find nearby devices");
        T.p("sh_searching", "খোঁজা হচ্ছে…", "Searching…");
        T.p("sh_none_found", "কিছু পাওয়া যায়নি। QR বা ঠিকানা দিয়ে চেষ্টা করুন।", "Nothing found. Use the QR or the address.");
        T.p("sh_links", "পিসিতে লিংক পাঠানো", "Send links to a PC");
        T.p("sh_links_hint", "জোড়া দিলে যেকোনো অ্যাপ থেকে Share → SmartDM → \"পিসিতে পাঠান\" দিয়ে পিসিতে নামানো যায়।", "Once linked, Share → SmartDM → \"Send to PC\" from any app downloads on the PC.");
        T.p("sh_failed", "হয়নি", "Failed");
        T.p("sh_done", "সব ফাইল গেছে", "All files sent");
        T.p("sh_nothing", "এখানে পাঠানোর মতো কিছু নেই", "Nothing to send here");
        T.p("sh_pick_first", "আগে ফাইল বাছুন", "Choose files first");
        T.p("sh_bad_code", "কোড মেলেনি। অন্য যন্ত্রে দেখানো কোডটা দিন।", "The code did not match. Use the code shown on the other device.");
        T.p("sh_old", "অন্য যন্ত্রের SmartDM পুরনো। সেটা আপডেট করুন।", "SmartDM on the other device is old. Update it.");
        T.p("sh_some", "কিছু ফাইল যায়নি। আবার পাঠান।", "Some files did not go. Send again.");
        T.p("pc_none", "এখনো কোনো পিসি যুক্ত নেই। পিসির SmartDM-এ \"পাঠান / নিন\" খুলে \"নিন\" চালু করুন।", "No PC linked yet. On the PC's SmartDM open \"Send / Receive\" and turn on receiving.");
        T.p("pc_linked", "যুক্ত: %s", "Linked: %s");
        T.p("pc_scan", "QR স্ক্যান করে যুক্ত করুন", "Scan the QR to link");
        T.p("pc_manual", "ঠিকানা আর কোড লিখে যুক্ত করুন", "Link with address and code");
        T.p("pc_addr", "পিসির ঠিকানা (যেমন 192.168.0.5:6801)", "PC address (e.g. 192.168.0.5:6801)");
        T.p("pc_code", "কোড (৮ অক্ষর)", "Code (8 letters)");
        T.p("pc_forget", "পিসি সরান", "Unlink PC");
        T.p("pc_test", "পরীক্ষা করুন", "Test");
        T.p("pc_ok", "পিসির সাথে যুক্ত হয়েছে", "Linked to the PC");
        T.p("pc_fail", "পিসি পাওয়া যায়নি। দুটো একই Wi-Fi-তে আছে কিনা, অন্য যন্ত্রে \"নিন\" চালু কিনা, আর Windows Firewall-এ SmartDM-কে অনুমতি দেওয়া আছে কিনা দেখুন।", "Couldn't reach the PC. Check that both are on the same Wi-Fi, \"Receive\" is on there, and Windows Firewall allows SmartDM.");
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
