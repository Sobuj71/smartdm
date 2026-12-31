package com.mohammadia.smartdm;

/** খোঁজ, লগইন, গোপন ফোল্ডার, অংশ কাটা, লিংকের তালিকা, চ্যানেলে নজর আর বিজ্ঞাপন বন্ধের লেখা */
final class TxMore {
    static void load() {
        // লগইন দিয়ে প্রাইভেট ভিডিও
        T.p("err_private_login", "ভিডিওটা পাবলিক নয়। SmartDM-এর ব্রাউজার ট্যাবে ওই সাইটে লগইন করে আবার চেষ্টা করুন, যে ভিডিও আপনি দেখতে পান সেটা নামবে।",
                "This video isn't public. Log in to that site in SmartDM's Browser tab and try again; videos you can see will download.");
        T.p("public_only", "প্রাইভেট ভিডিওর জন্য ব্রাউজার ট্যাবে লগইন করে নিন।", "For private videos, log in from the Browser tab first.");
        T.p("br_note", "Facebook, Instagram বা TikTok অ্যাপ থেকেও সরাসরি নামাতে পারেন: ভিডিওর Share → SmartDM। বন্ধুদের বা গ্রুপের ভিডিও নামাতে এখানে লগইন করে নিন।",
                "You can also download from the Facebook, Instagram or TikTok app: Share → SmartDM. Log in here to download friends' or group videos.");

        // অংশ কাটা
        T.p("cut_toggle", "শুধু একটা অংশ নামান", "Download only a part");
        T.p("cut_from", "শুরু", "From");
        T.p("cut_to", "শেষ", "To");
        T.p("cut_bad", "অংশের সময় ঠিক নেই। যেমন শুরু 1:20, শেষ 1:50", "The part times aren't valid, e.g. from 1:20 to 1:50");

        // খোঁজ
        T.p("sr_hint", "ভিডিও বা গানের নাম লিখুন", "Search videos or songs");
        T.p("sr_go", "খুঁজুন", "Search");
        T.p("sr_note", "নাম লিখে খুঁজুন, ফল থেকে চাপ দিলেই নামানোর পাতা খুলবে।", "Type a name; tap a result to download it.");
        T.p("sr_searching", "\"%s\" খোঁজা হচ্ছে…", "Searching \"%s\"…");
        T.p("sr_failed", "খোঁজা গেল না", "Search failed");
        T.p("sr_none", "কিছু পাওয়া যায়নি, অন্য নাম দিয়ে খুঁজুন", "Nothing found, try other words");
        T.p("sr_count", "%d টা ফল: \"%s\"", "%d results for \"%s\"");

        // লিংকের তালিকা
        T.p("ll_from_file", "লিংকের তালিকা ফাইল থেকে", "Links from a file");
        T.p("ll_read_fail", "ফাইলটা পড়া গেল না", "Couldn't read the file");
        T.p("ll_none", "ফাইলে কোনো লিংক পাওয়া যায়নি", "No links found in the file");
        T.p("ll_found", "%d টা লিংক পাওয়া গেছে (এর মধ্যে ভিডিও %d টা)", "Found %d links (%d videos)");
        T.p("ll_title", "%d টা লিংক একসাথে", "%d links together");
        T.p("ll_quality", "ভিডিওর মান", "Video quality");
        T.p("ll_added", "%d টা ডাউনলোড যোগ হয়েছে", "Added %d downloads");

        // গোপন ফোল্ডার
        T.p("ty_vault", "গোপন 🔒", "Private 🔒");
        T.p("vault_setup", "গোপন ফোল্ডারের PIN বানান", "Set a PIN for the private folder");
        T.p("vault_title", "গোপন ফোল্ডার", "Private folder");
        T.p("vault_new_pin", "নতুন PIN (৪ থেকে ৮ সংখ্যা)", "New PIN (4 to 8 digits)");
        T.p("vault_pin", "PIN দিন", "Enter PIN");
        T.p("vault_pin_again", "PIN আবার দিন", "Enter the PIN again");
        T.p("vault_warn", "PIN ভুলে গেলে গোপন ফাইলগুলো আর খোলা যাবে না, তাই মনে রাখুন।", "If you forget the PIN, private files can't be opened again.");
        T.p("vault_open", "খুলুন", "Open");
        T.p("vault_pin_len", "PIN ৪ থেকে ৮ সংখ্যার হতে হবে", "The PIN must be 4 to 8 digits");
        T.p("vault_pin_mismatch", "দুইবারের PIN মেলেনি", "The two PINs don't match");
        T.p("vault_wrong", "PIN ভুল", "Wrong PIN");
        T.p("vault_in", "গোপন ফোল্ডারে রাখুন", "Move to private folder");
        T.p("vault_out", "গোপন ফোল্ডার থেকে বের করুন", "Move out of private folder");
        T.p("vault_moved_in", "গোপন ফোল্ডারে রাখা হয়েছে, গ্যালারি বা অন্য অ্যাপে আর দেখা যাবে না", "Moved to the private folder; other apps can't see it");
        T.p("vault_moved_out", "আবার Download ফোল্ডারে ফেরানো হয়েছে", "Moved back to the Download folder");
        T.p("vault_fail", "সরানো গেল না", "Couldn't move it");
        T.p("vault_only_inside", "গোপন ফাইল শুধু SmartDM-এর ভেতরে চলে। বাইরে খুলতে আগে গোপন ফোল্ডার থেকে বের করুন।", "Private files play only inside SmartDM. Move it out first to open elsewhere.");

        // চ্যানেলে নজর
        T.p("wa_add", "নতুন ভিডিও এলে নিজে নামান", "Auto-download new videos");
        T.p("wa_on", "নজর চালু আছে (মান বদলাতে চাপুন)", "Watching (tap to change quality)");
        T.p("wa_added", "নজর রাখা হলো, নতুন ভিডিও এলে নিজে নামবে", "Watching; new videos will download by themselves");
        T.p("wa_hint", "এখনকার ভিডিওগুলো নামবে না, শুধু এর পরে যেগুলো আসবে। ফোন ৬ ঘণ্টা পরপর দেখবে।", "Current videos won't download, only new ones. Checked every 6 hours.");
        T.p("s_watch", "চ্যানেল ও প্লেলিস্টে নজর", "Watched channels & playlists");
        T.p("wa_none", "কোনো নজর নেই। YouTube চ্যানেল বা প্লেলিস্টের লিংক দিলে নিচে \"নতুন ভিডিও এলে নিজে নামান\" বোতাম পাবেন।",
                "Nothing watched. Open a YouTube channel or playlist link to find the auto-download button.");
        T.p("wa_line", "মান %s • শেষ দেখা %s", "Quality %s • last checked %s");
        T.p("wa_check_now", "এখনই দেখুন", "Check now");
        T.p("wa_checking", "নতুন ভিডিও দেখা হচ্ছে…", "Checking for new videos…");
        T.p("wa_found", "%d টা নতুন ভিডিও পাওয়া গেছে", "%d new videos found");
        T.p("wa_how", "নজর বন্ধ করতে পাশের মুছুন চিহ্নে চাপুন।", "Tap the delete icon to stop watching.");

        // ব্রাউজার ও গোপনীয়তা
        T.p("s_browser", "ব্রাউজার ও গোপনীয়তা", "Browser & privacy");
        T.p("s_adblock", "বিজ্ঞাপন বন্ধ", "Block ads");
        T.p("s_adblock_hint", "ভেতরের ব্রাউজারে বিজ্ঞাপন আর হঠাৎ খুলে যাওয়া পাতা আটকায়", "Blocks ads and pop-ups in the built-in browser");
        T.p("s_login", "ব্রাউজারের লগইন দিয়ে নামান", "Use browser login");
        T.p("s_login_hint", "ব্রাউজার ট্যাবে Facebook বা অন্য সাইটে লগইন থাকলে বন্ধুদের বা গ্রুপের ভিডিওও নামবে। লগইন তথ্য ফোনের বাইরে যায় না।",
                "If you're logged in to Facebook or another site in the Browser tab, friends' and group videos download too. Login data stays on the phone.");
        T.p("s_vault", "গোপন ফোল্ডার", "Private folder");
        T.p("s_vault_hint", "%d টা ফাইল আছে। ডাউনলোড তালিকায় \"গোপন 🔒\" চাপুন; ফাইলে লম্বা চাপ দিয়ে \"গোপন ফোল্ডারে রাখুন\"।",
                "%d files. Tap \"Private 🔒\" in the downloads list; long-press a file to move it in.");
        TxMusic.load();   // মিউজিক, প্লেয়ার, ব্রাউজার বার, হিস্টরি (TxMusic.java)
    }
}
