package com.mohammadia.smartdm;

import java.util.HashMap;
import java.util.Locale;

/** বাংলা আর ইংরেজি লেখা */
public final class T {
    static volatile boolean bn = true;
    private static final HashMap<String, String[]> M = new HashMap<>();

    public static String s(String k) {
        String[] v = M.get(k);
        if (v == null) return k;
        return bn ? v[0] : v[1];
    }

    public static String f(String k, Object... a) { return String.format(Locale.US, s(k), a); }

    static void p(String k, String b, String e) { M.put(k, new String[]{b, e}); }

    static {
        p("sel_start", "বাছুন", "Select");
        p("sel_count", "%dটা বাছা", "%d selected");
        p("sel_all", "সব বাছুন", "Select all");
        p("sel_remove", "সরান", "Remove");
        p("sel_q", "%dটা ডাউনলোড সরাবেন?", "Remove %d downloads?");
        p("sel_q_hint", "\"ফাইলসহ মুছুন\" বাছলে ফাইলগুলো ফোন থেকে স্থায়ীভাবে মুছে যাবে।", "\"Delete files too\" permanently deletes the files from the phone.");
        p("sel_list_only", "শুধু তালিকা থেকে", "List only");
        p("sel_with_files", "ফাইলসহ মুছুন", "Delete files too");
        p("sort_by", "সাজান: %s", "Sort: %s");
        p("sort_date-desc", "নতুন আগে", "Newest first");
        p("sort_date-asc", "পুরনো আগে", "Oldest first");
        p("sort_name-asc", "নাম: ক থেকে", "Name A to Z");
        p("sort_name-desc", "নাম: উল্টো", "Name Z to A");
        p("sort_size-desc", "বড় আগে", "Largest first");
        p("sort_size-asc", "ছোট আগে", "Smallest first");
        p("clear_done", "সম্পন্ন পরিষ্কার", "Clear completed");
        p("clear_q", "সম্পন্ন %dটা তালিকা থেকে সরাবেন? ফাইল ফোনেই থাকবে।", "Remove %d completed downloads from the list? Files stay on the phone.");
        p("rn_menu", "নাম বদলান", "Rename");
        p("rn_title", "নতুন নাম", "New name");
        p("rn_taken", "এই নামে ফাইল আগে থেকেই আছে", "A file with this name already exists");
        p("rn_fail", "নাম বদলানো গেল না", "Could not rename the file");
        p("zip_menu", "ZIP খুলুন", "Extract ZIP");
        p("zip_set", "ZIP নিজে খুলবে", "Extract ZIP files automatically");
        p("zip_set_hint", "ডাউনলোড শেষ হলে নতুন ফোল্ডারে খুলবে; ZIP ফাইলটাও থাকবে", "Into a new folder when the download finishes; the ZIP stays too");
        p("zip_busy", "ZIP খোলা হচ্ছে…", "Extracting ZIP…");
        p("zip_cut", "ZIP পুরোটা খোলা হয়নি", "ZIP was not fully extracted");
        p("zip_ok", "খোলা হয়েছে: %s", "Extracted to: %s");
        p("zip_why1", "ZIP-এ অনিরাপদ পথ, খোলা হয়নি", "Unsafe path in ZIP, not extracted");
        p("zip_why2", "পাসওয়ার্ড দেওয়া বা ভাঙা ZIP, খোলা হয়নি", "Password protected or damaged ZIP");
        p("zip_why3", "জায়গা কম, ZIP খোলা হয়নি", "Not enough space to extract");
        p("zip_why4", "ZIP-এ অনেক বেশি ফাইল, খোলা হয়নি", "Too many files in the ZIP");
        p("zip_why5", "ZIP খোলা যায়নি", "Could not extract the ZIP");
        p("mu_hi_morning", "সুপ্রভাত", "Good morning");
        p("mu_hi_day", "শুভ দিন", "Good afternoon");
        p("mu_hi_evening", "শুভ সন্ধ্যা", "Good evening");
        p("mu_hi_night", "শুভ রাত্রি", "Good night");
        p("mu_one_search", "গান, শিল্পী, বা Spotify/YouTube লিংক", "Song, artist, or Spotify/YouTube link");
        p("mu_for_you", "আপনার জন্য", "For you");
        p("mu_your_lists", "আপনার প্লেলিস্ট", "Your playlists");
        p("mu_popular", "এখন জনপ্রিয়", "Popular now");
        p("mu_moods", "মুড অনুযায়ী", "By mood");
        p("mu_add_list", "তালিকা যোগ", "Add a list");
        p("mu_top_result", "সেরা ফল", "Top result");
        p("mu_recent_q", "আগে যা খুঁজেছেন", "Recent searches");
        p("mu_clear", "মুছুন", "Clear");
        p("mu_f_all", "সব", "All");
        p("mu_f_mine", "আমার কাছে", "Mine");
        p("mu_f_online", "অনলাইন", "Online");
        p("mu_f_video", "ভিডিও", "Videos");
        p("mu_f_lists", "প্লেলিস্ট", "Playlists");
        p("mu_f_phone", "ফোনে", "On phone");
        p("mu_f_favs", "পছন্দ", "Liked");
        p("src_phone", "ফোনে", "Phone");
        p("src_myyt", "আমার YouTube", "My YouTube");
        p("src_video", "YouTube ভিডিও", "YouTube video");
        p("acc_title", "অ্যাকাউন্ট ও উৎস", "Accounts and sources");
        p("g_title", "Google অ্যাকাউন্ট যুক্ত করুন", "Connect Google account");
        p("g_sub", "আপনার YouTube প্লেলিস্ট আর পছন্দের গান এখানে আসবে। শুধু পড়া হয়, কিছু বদলানো হয় না।", "Your YouTube playlists and liked songs appear here. Read only.");
        p("g_in", "Google যুক্ত আছে", "Google connected");
        p("g_n_lists", "%d টি তালিকা", "%d playlists");
        p("g_syncing", "তালিকা আনা হচ্ছে…", "Getting your playlists…");
        p("g_done", "%d টি তালিকা এসেছে", "Got %d playlists");
        p("g_liked", "YouTube-এ পছন্দের গান", "Liked on YouTube");
        p("g_failed", "Google থেকে আনা গেল না", "Couldn't get it from Google");
        p("g_not_ready", "এই অ্যাপে Google লগইন এখনো চালু করা হয়নি", "Google sign-in isn't set up for this app yet");
        p("g_refresh", "আবার আনুন", "Refresh");
        p("g_remove", "বিচ্ছিন্ন করুন (ফোন থেকে তালিকা মুছবে)", "Disconnect (removes the lists from this phone)");
        p("g_perms", "Google-এ অনুমতি দেখুন", "Manage access at Google");
        p("acc_sp_sub", "প্লেলিস্টের লিংক দিন; গানের নাম আসবে, বাজবে YouTube Music থেকে। Spotify-তে লগইন করা যায় না।", "Paste a playlist link; song names come in and play from YouTube Music. Spotify login isn't possible.");
        p("acc_auto", "তালিকা শেষ হলে একই রকম গান চলুক", "Keep playing similar songs");
        p("mu_n_src", "%d টি গান • %s", "%d songs • %s");
        p("tab_downloads", "ডাউনলোড", "Downloads");
        p("tab_browser", "ব্রাউজার", "Browser");
        p("tab_queue", "কিউ", "Queue");
        p("tab_settings", "সেটিংস", "Settings");
        p("tagline", "দ্রুত ডাউনলোড ম্যানেজার", "Fast download manager");
        p("add", "নতুন ডাউনলোড", "New download");
        p("new_download", "নতুন ডাউনলোড", "New download");
        p("now_speed", "এখনকার মোট স্পিড", "Current total speed");
        p("counts", "চলছে %d  •  অপেক্ষায় %d  •  সম্পন্ন %d", "Running %d  •  Waiting %d  •  Done %d");
        p("f_all", "সব", "All");
        p("f_active", "চলছে / বাকি", "Active");
        p("f_done", "সম্পন্ন", "Finished");
        p("empty_title", "এখনো কোনো ডাউনলোড নেই", "No downloads yet");
        p("empty_hint", "Facebook, Instagram, TikTok বা YouTube-এ ভিডিওর Share চেপে SmartDM বাছুন। অথবা ওপরের + চেপে লিংক বসান।",
                "In Facebook, Instagram, TikTok or YouTube tap Share and pick SmartDM. Or tap + above and paste a link.");
        p("clip_found", "কপি করা লিংক পাওয়া গেছে", "Copied link found");
        p("download", "নামান", "Download");
        p("no_thanks", "দরকার নেই", "No thanks");

        p("st_connecting", "যুক্ত হচ্ছে…", "Connecting…");
        p("st_receiving", "ডেটা আসছে…", "Receiving data…");
        p("st_preparing", "তৈরি হচ্ছে…", "Preparing…");
        p("st_saving", "ফাইল রাখা হচ্ছে…", "Saving file…");
        p("st_merging", "ভিডিও-অডিও জোড়া হচ্ছে…", "Merging video and audio…");
        p("st_done", "সম্পন্ন", "Complete");
        p("st_paused", "থামানো", "Paused");
        p("st_queued", "কিউতে অপেক্ষায়", "Waiting in queue");
        p("st_error", "সমস্যা", "Error");
        p("st_failed", "ব্যর্থ", "Failed");
        p("st_retry", "আবার চেষ্টা %d", "Retry %d");
        p("left", "বাকি", "left");
        p("sec", "সে.", "sec");
        p("min", "মি.", "min");
        p("hour", "ঘ.", "h");

        p("err_expired", "লিংকের মেয়াদ শেষ বা অনুমতি নেই, পেজ থেকে নতুন করে নামান", "The link expired or access was denied; start again from the page");
        p("err_404", "ফাইলটা সার্ভারে নেই (404)", "File not found on the server (404)");
        p("err_net", "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না", "No internet connection");
        p("err_timeout", "সার্ভার সাড়া দিচ্ছে না", "The server is not responding");
        p("err_space", "ফোনে জায়গা নেই", "Not enough storage space");
        p("err_yt_init", "ভিডিও ইঞ্জিন চালু হয়নি", "Video engine failed to start");
        p("err_no_output", "ভিডিও ফাইল পাওয়া যায়নি", "No video file was produced");
        p("err_private", "এই ভিডিওটা পাবলিক নয় বা লগইন ছাড়া দেখা যায় না, তাই নামানো যাবে না", "This video isn't public or needs a login, so it can't be downloaded");
        p("err_blocked", "সাইটটা এই ইন্টারনেট সংযোগ থেকে আপাতত ভিডিও দিচ্ছে না। একটু পরে, বা Wi-Fi/মোবাইল ডেটা বদলে আবার চেষ্টা করুন", "The site is refusing this connection for now. Try again later, or switch between Wi-Fi and mobile data");
        p("err_unsupported", "এই লিংক থেকে ভিডিও চেনা যায়নি", "No video found at this link");

        p("ch_progress", "ডাউনলোড চলছে", "Downloads in progress");
        p("ch_done", "ডাউনলোড শেষ", "Finished downloads");
        p("n_running", "%d টি ডাউনলোড চলছে", "%d downloads running");
        p("n_waiting", "%d টি অপেক্ষায়", "%d waiting");
        p("n_ready", "তৈরি", "Ready");
        p("n_done", "ডাউনলোড সম্পন্ন", "Download complete");
        p("n_failed", "ডাউনলোড হয়নি", "Download failed");
        p("pause_all", "সব থামান", "Pause all");
        p("start_all", "সব শুরু", "Start all");

        p("tab_queue_title", "কিউ", "Queue");
        p("parallel", "একসাথে কয়টা নামবে", "Downloads at the same time");
        p("parallel_hint", "বাকিগুলো কিউতে অপেক্ষা করবে, একটা শেষ হলে পরেরটা নিজে শুরু হবে।", "The rest wait in the queue and start by themselves.");
        p("queue_empty", "কিউ খালি", "The queue is empty");
        p("queue_summary", "চলছে %d  •  কিউতে %d", "Running %d  •  Queued %d");

        p("open_file", "ফাইল খুলুন", "Open file");
        p("open_folder", "ফোল্ডার খুলুন", "Open folder");
        p("open_folder_file", "ফোল্ডার / ফাইল খুলুন", "Open Folder / File");
        p("copy_link", "লিংক কপি", "Copy link");
        p("restart", "নতুন করে শুরু", "Restart");
        p("remove_list", "তালিকা থেকে সরান", "Remove from list");
        p("delete_file", "ফাইলসহ মুছুন", "Delete with file");
        p("copied", "লিংক কপি হয়েছে", "Link copied");
        p("cant_open", "ফাইল খোলার মতো অ্যাপ পাওয়া যায়নি", "No app found to open this file");
        p("folder_path", "ফাইল আছে: Download/SmartDM", "Files are in Download/SmartDM");

        p("d_title", "ডাউনলোডের অবস্থা", "Download Progress");
        p("status", "অবস্থা", "Status");
        p("active_conns", "%d টি কানেকশন চালু", "%d Active Connections");
        p("complete", "%s সম্পন্ন", "%s Complete");
        p("of_size", "%s / %s", "%s of %s");
        p("time_left", "বাকি সময়", "Time left");
        p("pause", "থামান", "Pause");
        p("resume", "চালু", "Resume");
        p("cancel", "বাতিল", "Cancel");
        p("speed_limit", "স্পিড লিমিট", "Speed Limit");
        p("resume_cap", "আবার চালুর সুবিধা", "Resume Capability");
        p("supported", "আছে", "Supported");
        p("not_supported", "নেই", "Not supported");
        p("checking", "দেখা হচ্ছে", "Checking");
        p("t_conns", "কানেকশন (%d)", "Connections (%d)");
        p("t_limit", "স্পিড লিমিট", "Speed Limiter");
        p("t_done", "শেষ হলে", "On Completion");
        p("conn_title", "কোন কানেকশন কোথা থেকে শুরু করল আর কতটুকু নামাল", "Start positions and download progress by connections");
        p("limit_title", "এই ডাউনলোডের সর্বোচ্চ স্পিড", "Maximum speed for this download");
        p("limit_hint", "লিমিট দিলে ফোনে অন্য কাজের জন্য ইন্টারনেট বাকি থাকে।", "A limit leaves bandwidth for other apps.");
        p("no_limit", "লিমিট নেই", "No limit");
        p("custom", "নিজে লিখুন", "Custom");
        p("custom_limit", "স্পিড লিমিট (KB/s)", "Speed limit (KB/s)");
        p("ok", "ঠিক আছে", "OK");
        p("done_title", "এই ডাউনলোড শেষ হলে", "When this download finishes");
        p("bg_download", "ব্যাকগ্রাউন্ডে নামান", "Background Download");
        p("cancel_q", "ডাউনলোড বাতিল করবেন?", "Cancel this download?");
        p("cancel_yes", "হ্যাঁ, বাতিল", "Yes, cancel");
        p("keep", "না, রাখুন", "No, keep it");

        p("url_hint", "লিংক বসান (https://...)", "Paste a link (https://...)");
        p("share_hint", "Facebook, Instagram, TikTok, YouTube-এর পাবলিক ভিডিও বা যেকোনো ফাইলের লিংক।", "A public Facebook, Instagram, TikTok or YouTube video, or any file link.");
        p("check_link", "লিংক দেখুন", "Check link");
        p("bad_link", "ঠিক লিংক পাওয়া যায়নি", "That doesn't look like a link");
        p("no_link_in_share", "শেয়ার করা লেখায় কোনো লিংক নেই", "There's no link in what was shared");
        p("checking_link", "লিংক দেখা হচ্ছে…", "Checking the link…");
        p("checking_page", "পেজে ভিডিও খোঁজা হচ্ছে…", "Looking for a video on the page…");
        p("checking_video", "%s থেকে ভিডিওর তথ্য আনা হচ্ছে…", "Getting video info from %s…");
        p("check_failed", "লিংক খোলা যায়নি", "Couldn't open the link");
        p("try_as_file", "সরাসরি ফাইল হিসেবে চেষ্টা", "Try as a direct file");
        p("size_unknown", "সাইজ জানা নেই", "Unknown size");
        p("resumable", "থামিয়ে আবার চালানো যাবে", "Can pause and resume");
        p("not_resumable", "থামালে প্রথম থেকে নামবে", "Restarts from the beginning if paused");
        p("save_as", "যে নামে রাখবে", "Save as");
        p("file_name", "ফাইলের নাম", "File name");
        p("will_use_conns", "%d টি কানেকশনে নামবে", "Will use %d connections");
        p("duplicate", "এই লিংকটা আগেই তালিকায় আছে", "This link is already in your list");
        p("pick_quality", "মান বাছুন", "Pick quality");
        p("public_only", "শুধু পাবলিক ভিডিও নামানো যায়।", "Only public videos can be downloaded.");
        p("start_download", "ডাউনলোড শুরু", "Start download");
        p("later", "পরে", "Later");
        p("added_queue", "তালিকায় রাখা হলো, পরে চালু করুন", "Added to the list; start it later");

        p("addr_hint", "ঠিকানা বা খোঁজ লিখুন", "Address or search");
        p("br_title", "কোথায় যাবেন?", "Where to?");
        p("br_sub", "পেজ খুলে ভিডিও চালান, তারপর নিচের বোতাম চেপে নামান।", "Open a page, play the video, then tap the button below.");
        p("br_note", "ফেসবুক, ইনস্টাগ্রাম বা টিকটক অ্যাপ থেকেও সরাসরি নামাতে পারেন: ভিডিওর Share → Copy link বা SmartDM.", "You can also download straight from the Facebook, Instagram or TikTok app: Share → Copy link or SmartDM.");
        p("grab_video", "এই পেজের ভিডিও নামান", "Download this video");
        p("grab_media", "পাওয়া মিডিয়া নামান (%d)", "Download found media (%d)");

        p("s_look", "চেহারা", "Appearance");
        p("s_theme", "মোড", "Mode");
        p("s_theme_hint", "ডার্ক (কালো) বা লাইট (সাদা)", "Dark or light");
        p("dark", "ডার্ক", "Dark");
        p("light", "লাইট", "Light");
        p("system", "ফোনের মতো", "System");
        p("s_lang", "ভাষা", "Language");
        p("s_download", "ডাউনলোড", "Downloads");
        p("s_conns", "প্রতি ডাউনলোডে কানেকশন", "Connections per download");
        p("s_conns_hint", "বেশি কানেকশনে সাধারণত দ্রুত নামে। কিছু সার্ভার ৮-এর বেশি পছন্দ করে না।", "More connections are usually faster. Some servers dislike more than 8.");
        p("s_limit", "নতুন ডাউনলোডের স্পিড লিমিট", "Speed limit for new downloads");
        p("s_limit_hint", "চলতি ডাউনলোডের লিমিট তার নিজের পাতায় বদলানো যায়।", "Change a running download's limit on its own page.");
        p("s_wifi", "শুধু Wi-Fi-তে নামান", "Download on Wi-Fi only");
        p("s_wifi_hint", "মোবাইল ডেটায় থাকলে কিউ অপেক্ষা করবে", "The queue waits while on mobile data");
        p("s_bg", "ব্যাকগ্রাউন্ডে চালু রাখুন", "Keep running in background");
        p("s_bg_hint", "স্ক্রিন বন্ধ থাকলেও ফোন জাগিয়ে রেখে নামায়", "Keeps downloading with the screen off");
        p("s_clip", "কপি করা লিংক ধরুন", "Catch copied links");
        p("s_clip_hint", "অ্যাপ খুললে কপি করা লিংক নামানোর প্রস্তাব দেয়", "Offers to download a copied link when you open the app");
        p("s_done", "ডাউনলোড শেষ হলে", "When a download finishes");
        p("s_notify", "নোটিফিকেশন দেখান", "Show a notification");
        p("s_open", "ফাইল নিজে থেকে খুলুন", "Open the file automatically");
        p("s_vibrate", "হালকা কাঁপুন", "Vibrate briefly");
        p("s_stats", "নামহীন ব্যবহারের হিসাব পাঠান", "Send anonymous usage count");
        p("s_stats_hint", "দিনে একবার শুধু ভার্সন যায়, কোনো ব্যক্তিগত তথ্য নয়", "Once a day, version only, no personal data");
        p("s_video", "ভিডিও", "Video");
        p("s_quality", "ভিডিওর মান", "Video quality");
        p("s_quality_hint", "প্রতিবার জিজ্ঞেস করবে, নাকি একটা ঠিক করা থাকবে", "Ask every time, or always use one");
        p("q_ask", "সেরাটা বাছাই রেখে জিজ্ঞেস", "Ask (best preselected)");
        p("q_best", "সেরা মান", "Best quality");
        p("q_audio", "শুধু অডিও", "Audio only");
        p("q_audio_m4a", "শুধু অডিও (m4a)", "Audio only (m4a)");
        p("s_sites", "Facebook, Instagram, TikTok, YouTube, X, Vimeo-সহ হাজারখানেক সাইটের পাবলিক ভিডিও নামানো যায়। লগইন লাগে এমন বা প্রাইভেট ভিডিও নামে না।",
                "Public videos from Facebook, Instagram, TikTok, YouTube, X, Vimeo and about a thousand more sites. Private or login-only videos won't download.");
        p("yt_engine", "ভিডিও ইঞ্জিন (yt-dlp)", "Video engine (yt-dlp)");
        p("yt_loading", "ভিডিও ইঞ্জিন চালু হচ্ছে, প্রথমবার একটু সময় লাগে…", "Starting the video engine; the first time takes a moment…");
        p("yt_updating", "আপডেট হচ্ছে…", "Updating…");
        p("yt_latest", "ভিডিও ইঞ্জিন আগে থেকেই নতুন", "The video engine is already up to date");
        p("yt_updated", "ভিডিও ইঞ্জিন আপডেট হয়েছে", "The video engine was updated");
        p("yt_update_fail", "আপডেট হয়নি", "Update failed");
        p("update", "আপডেট", "Update");
        p("s_about", "অ্যাপ", "App");
        p("s_folder", "নামানো ফাইল থাকে ফোনের Download/SmartDM ফোল্ডারে।", "Downloads are saved in Download/SmartDM.");
        p("check_update", "নতুন ভার্সন আছে কিনা দেখুন", "Check for a new version");
        p("app_checking", "নতুন ভার্সন খোঁজা হচ্ছে…", "Checking for a new version…");
        p("app_latest", "আপনার অ্যাপই সবচেয়ে নতুন", "You have the latest version");
        p("app_check_fail", "এখন খোঁজা গেল না, ইন্টারনেট দেখে আবার চেষ্টা করুন", "Could not check now. Check the internet and try again");
        p("app_new_title", "SmartDM-এর নতুন ভার্সন %s এসেছে", "SmartDM %s is available");
        p("app_new_body", "আপনার ফোনে আছে %s। নামান চাপলে নতুন ভার্সন নামবে, তারপর Android-এর পাতায় Install চাপুন।", "You have %s. Tap Download, then tap Install on the Android screen.");
        p("app_download", "নামান", "Download");
        p("app_later", "পরে", "Later");
        p("app_downloading", "নতুন ভার্সন নামানো হচ্ছে, নোটিফিকেশনে দেখা যাবে", "Downloading the new version; see the notification");
    }
    static { Tx.load(); TxGd.load(); }   // নতুন সুবিধার লেখা (Tx.java); শেষে চলে, তাই পুরনো কোনো লেখা বদলাতে পারে
}
