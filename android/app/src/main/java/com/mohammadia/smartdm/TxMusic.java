package com.mohammadia.smartdm;

/** মিউজিক, প্লেয়ার, ব্রাউজারের বার আর হিস্টরির লেখা */
final class TxMusic {
    static void load() {
        T.p("tab_music", "মিউজিক", "Music");
        T.p("delete", "মুছুন", "Delete");
        T.p("cant_play", "চালানো গেল না", "Couldn't play this");
        T.p("mu_too_slow", "নেট ধীর, গানটা আনা গেল না। আবার চাপুন", "The connection is slow and the song didn't load. Tap play to try again");

        // মিউজিক ট্যাব
        T.p("mu_tagline", "বিজ্ঞাপন ছাড়া গান, স্ক্রিন বন্ধ করলেও চলে", "Ad-free music that keeps playing with the screen off");
        T.p("mu_search_hint", "গান, শিল্পী বা Spotify লিংক", "Song, artist or Spotify link");
        T.p("mu_home", "হোম", "Home");
        T.p("mu_library", "লাইব্রেরি", "Library");
        T.p("mu_lists", "প্লেলিস্ট", "Playlists");
        T.p("mu_hist", "হিস্টরি", "History");
        T.p("mu_m_top", "টপ হিট", "Top hits");
        T.p("mu_m_bangla", "নতুন বাংলা", "New Bangla");
        T.p("mu_m_hindi", "হিন্দি", "Hindi");
        T.p("mu_m_romantic", "রোমান্টিক", "Romantic");
        T.p("mu_m_folk", "লোকগীতি", "Folk");
        T.p("mu_m_lofi", "লো-ফাই", "Lo-fi");
        T.p("mu_m_english", "ইংরেজি পপ", "English pop");
        T.p("mu_m_rabindra", "রবীন্দ্রসংগীত", "Rabindra Sangeet");
        T.p("mu_m_nazrul", "নজরুলগীতি", "Nazrul Geeti");
        T.p("mu_m_band", "বাংলা ব্যান্ড", "Bangla band");
        T.p("mu_searching", "YouTube Music-এ খোঁজা হচ্ছে…", "Searching YouTube Music…");
        T.p("mu_results_for", "\"%s\"-এর গান", "Songs for \"%s\"");
        T.p("mu_play_all", "সব চালান", "Play all");
        T.p("mu_shuffle", "এলোমেলো", "Shuffle");
        T.p("mu_close", "বন্ধ", "Close");
        T.p("mu_recent", "সম্প্রতি শোনা", "Recently played");
        T.p("mu_lib_count", "ফোনে নামানো গান (%d)", "Songs on this phone (%d)");
        T.p("mu_lib_empty", "এখনো কোনো গান নামানো হয়নি। কোনো গানের মেনু থেকে \"নামান\" চাপলে MP3 হিসেবে রাখা যায়।",
                "No songs saved yet. Pick \"Download\" from a song's menu to keep it as MP3.");
        T.p("mu_favs", "পছন্দের গান", "Liked songs");
        T.p("mu_v_songs", "গান", "Songs");
        T.p("mu_v_artists", "শিল্পী", "Artists");
        T.p("mu_v_albums", "অ্যালবাম", "Albums");
        T.p("mu_sort_new", "সাজানো: নতুন আগে", "Sort: newest");
        T.p("mu_sort_name", "সাজানো: নাম", "Sort: name");
        T.p("mu_lib_filter", "নামানো গানের মধ্যে খুঁজুন", "Search your saved songs");
        T.p("mu_unknown_artist", "অজানা শিল্পী", "Unknown artist");
        T.p("mu_unknown_album", "অজানা অ্যালবাম", "Unknown album");
        T.p("mu_q_next", "এর পরেই চালান", "Play next");
        T.p("mu_q_up", "ওপরে সরান", "Move up");
        T.p("mu_q_down", "নিচে সরান", "Move down");
        T.p("mu_q_remove", "তালিকা থেকে সরান", "Remove from queue");
        T.p("mu_favs_empty", "এখনো কিছু নেই। প্লেয়ারে ♥ চাপলে গান এখানে জমা হয়।", "Nothing yet. Tap ♥ in the player to keep a song here.");
        T.p("mu_n_songs", "%d টা গান", "%d songs");
        T.p("mu_lists_hint", "Spotify থেকে আনা প্লেলিস্ট এখানে থাকে, পরে আবার চালানো যায়।", "Playlists you bring over from Spotify stay here.");
        T.p("mu_del_list", "\"%s\" প্লেলিস্টটা মুছবেন?", "Delete the playlist \"%s\"?");
        T.p("mu_play_next", "পরেরটা হিসেবে চালান", "Play next");
        T.p("mu_add_queue", "তালিকার শেষে যোগ", "Add to queue");
        T.p("mu_fav", "পছন্দে রাখুন ♥", "Like ♥");
        T.p("mu_unfav", "পছন্দ থেকে সরান", "Remove from liked");
        T.p("mu_dl", "নামান (MP3 বা ভিডিও)", "Download (MP3 or video)");
        T.p("mu_open_browser", "ব্রাউজারে খুলুন", "Open in browser");
        T.p("mu_added_next", "পরের গান হিসেবে বসানো হলো", "Will play next");
        T.p("mu_added_queue", "তালিকায় যোগ হলো", "Added to queue");
        T.p("mu_faved", "পছন্দের গানে রাখা হলো", "Added to liked songs");
        T.p("mu_unfaved", "পছন্দ থেকে সরানো হলো", "Removed from liked songs");
        T.p("mu_finding", "গানটা খোঁজা হচ্ছে…", "Finding the song…");
        T.p("mu_not_found", "YouTube Music-এ গানটা পাওয়া গেল না", "Couldn't find this song on YouTube Music");

        // Spotify
        T.p("mu_sp_title", "Spotify-র গান আনুন", "Bring songs from Spotify");
        T.p("mu_sp_sub", "প্লেলিস্ট, অ্যালবাম বা গানের লিংক দিন; একই গান YouTube Music থেকে চলবে", "Paste a playlist, album or song link; the same songs play from YouTube Music");
        T.p("mu_sp_how", "Spotify অ্যাপে Share → Copy link চেপে এখানে বসান।", "In Spotify tap Share → Copy link and paste it here.");
        T.p("mu_sp_go", "আনুন", "Bring");
        T.p("mu_sp_loading", "Spotify থেকে গানের তালিকা আনা হচ্ছে…", "Getting the song list from Spotify…");
        T.p("mu_sp_got", "%d টা গান পাওয়া গেছে", "%d songs found");
        T.p("mu_sp_note", "Spotify থেকে শুধু গানের নাম আর শিল্পী নেওয়া হয়; প্রতিটা গান চালানোর সময় YouTube Music-এ খুঁজে চালানো হয়।",
                "Only song names and artists come from Spotify; each song is found on YouTube Music when it plays.");
        T.p("mu_sp_bad", "এটা Spotify-র গান, অ্যালবাম বা প্লেলিস্টের লিংক নয়", "This isn't a Spotify song, album or playlist link");
        T.p("mu_sp_fail", "Spotify থেকে তালিকা আনা গেল না। প্লেলিস্টটা পাবলিক কিনা দেখুন।", "Couldn't read the list from Spotify. Check the playlist is public.");

        // প্লেয়ার
        T.p("mu_now", "এখন চলছে", "NOW PLAYING");
        T.p("mu_nothing", "কিছু চলছে না", "Nothing playing");
        T.p("mu_loading", "চালু হচ্ছে…", "Loading…");
        T.p("mu_prev", "আগের", "Previous");
        T.p("mu_next", "পরের", "Next");
        T.p("mu_up_next", "পরের গান", "Up next");
        T.p("mu_queue_hint", "গানের মেনু থেকে \"তালিকার শেষে যোগ\" চাপলে এখানে আসে। ছবির ওপর বাঁয়ে টানলে পরের গান, ডানে টানলে আগের গান।", "Use \"Add to queue\" from a song's menu to line up more. Swipe the picture left for the next song, right for the previous one.");
        T.p("mu_mode_audio", "শুধু গান", "Audio");
        T.p("mu_mode_video", "ভিডিও", "Video");
        T.p("mu_video_na", "নামানো ফাইলে এটা নেই", "Not for saved files");
        T.p("mu_speed", "গতি", "Speed");
        T.p("mu_sleep", "ঘুমের টাইমার", "Sleep timer");
        T.p("mu_sleep_off", "টাইমার বন্ধ", "Timer off");
        T.p("mu_sleep_end", "এই গান শেষে", "End of song");
        T.p("mu_sleep_left", "%d মি. বাকি", "%d min left");
        T.p("mu_min", "%d মিনিট", "%d minutes");
        T.p("mu_shuffled", "পরের গানগুলো এলোমেলো করা হলো", "Up next shuffled");
        T.p("mu_rep0", "আবার চালানো বন্ধ", "Repeat off");
        T.p("mu_rep1", "পুরো তালিকা আবার চলবে", "Repeat all");
        T.p("mu_rep2", "এই গানটা বারবার চলবে", "Repeat this song");
        T.p("mu_try_dl", "নামিয়ে শুনতে পারেন", "you can download it instead");

        // ব্রাউজার
        T.p("br_bg_play", "পেছনে চালান", "Play in background");
        T.p("br_music_card", "YouTube Music-এর গান, বিজ্ঞাপন ছাড়া, স্ক্রিন বন্ধেও", "YouTube Music songs, ad-free, even with the screen off");
        T.p("br_g_torrent", "ফ্রি ও বৈধ টরেন্ট", "Free legal torrents");
        T.p("br_g_music", "গান", "Music");
        T.p("br_g_video", "ভিডিও", "Video");
        T.p("br_g_social", "সোশ্যাল আর অন্যান্য", "Social and more");
        T.p("br_m_back", "পেছনে", "Back");
        T.p("br_m_fwd", "সামনে", "Forward");
        T.p("br_m_home", "শুরুর পাতা", "Home");
        T.p("br_m_reload", "আবার লোড", "Reload");
        T.p("br_m_bar_top", "বার উপরে নিন", "Move bar to top");
        T.p("br_m_bar_bottom", "বার নিচে নিন", "Move bar to bottom");
        T.p("br_m_bar_full", "পুরো বার দেখান", "Show full bar");
        T.p("br_m_bar_compact", "ছোট বার", "Compact bar");
        T.p("br_m_desktop", "ডেস্কটপ সাইট", "Desktop site");
        T.p("br_m_mobile", "মোবাইল সাইট", "Mobile site");
        T.p("br_m_share", "লিংক শেয়ার", "Share link");

        // হিস্টরি
        T.p("hi_title", "হিস্টরি", "History");
        T.p("hi_web", "ব্রাউজিং", "Browsing");
        T.p("hi_play", "শোনা ও দেখা", "Played");
        T.p("hi_search", "হিস্টরিতে খুঁজুন", "Search history");
        T.p("hi_empty", "এখানে এখনো কিছু নেই", "Nothing here yet");
        T.p("hi_off", "হিস্টরি রাখা বন্ধ আছে (সেটিংস → ব্রাউজার ও মিউজিক)", "History is turned off (Settings → Browser and music)");
        T.p("hi_all", "সব দেখুন", "See all");
        T.p("hi_today", "আজ", "Today");
        T.p("hi_yesterday", "গতকাল", "Yesterday");
        T.p("hi_now", "এইমাত্র", "just now");
        T.p("hi_min_ago", "%d মি. আগে", "%d min ago");
        T.p("hi_hour_ago", "%d ঘ. আগে", "%d h ago");
        T.p("hi_day_ago", "%d দিন আগে", "%d d ago");
        T.p("hi_clear_web", "ব্রাউজিংয়ের সব হিস্টরি মুছবেন?", "Delete all browsing history?");
        T.p("hi_clear_play", "শোনা ও দেখার সব হিস্টরি মুছবেন?", "Delete all played history?");

        // সেটিংস
        T.p("s_brmu", "ব্রাউজার ও মিউজিক", "Browser and music");
        T.p("s_bar_bottom", "ঠিকানার বার নিচে", "Address bar at the bottom");
        T.p("s_bar_bottom_hint", "এক হাতে চালাতে সুবিধা", "Easier to reach with one hand");
        T.p("s_bar_compact", "ছোট বার", "Compact bar");
        T.p("s_bar_compact_hint", "পেছনে/সামনে/হোম বোতাম মেনুতে থাকবে, পাতার জন্য বেশি জায়গা", "Back, forward and home move to the menu for more page space");
        T.p("s_yt_premium", "YouTube পেছনেও চলবে", "Keep YouTube playing");
        T.p("s_yt_premium_hint", "অন্য অ্যাপে গেলে YouTube না থামা, আর \"পেছনে চালান\" বোতাম। বিজ্ঞাপন সরায় আপনার অ্যাকাউন্টের YouTube Premium", "YouTube keeps playing when you switch apps, plus a \"Play in background\" button. Ads are removed by your account's YouTube Premium");
        // YouTube অ্যাকাউন্ট
        T.p("yt_acc_title", "আপনার YouTube অ্যাকাউন্টে সাইন ইন", "Sign in to your YouTube account");
        T.p("yt_acc_sub", "নিজের Google অ্যাকাউন্টে সাইন ইন করুন। অ্যাকাউন্টে YouTube Premium থাকলে বিজ্ঞাপন ছাড়া চলবে", "Sign in with your own Google account. With YouTube Premium on it, there are no ads");
        T.p("yt_acc_in", "YouTube অ্যাকাউন্টে সাইন ইন করা আছে", "Signed in to YouTube");
        T.p("yt_acc_in_sub", "Premium থাকলে YouTube আর YouTube Music-এ বিজ্ঞাপন আসবে না; না থাকলে YouTube নিজেই বিজ্ঞাপন দেখাবে", "With Premium there are no ads on YouTube and YouTube Music; without it YouTube shows its own ads");
        T.p("yt_acc_hint", "Google-এর নিজের পাতায় সাইন ইন করুন। পাসওয়ার্ড শুধু Google পায়, SmartDM নয়", "Sign in on Google's own page. Only Google sees your password, not SmartDM");
        T.p("yt_acc_check", "Premium আছে কি না দেখুন", "Check my Premium");
        T.p("yt_acc_open_music", "YouTube Music খুলুন", "Open YouTube Music");
        T.p("yt_acc_switch", "অন্য অ্যাকাউন্টে সাইন ইন", "Sign in with another account");
        T.p("mu_open_ytm", "YouTube Music-এ চালান (আপনার অ্যাকাউন্টে)", "Play on YouTube Music (your account)");
        T.p("mu_try_ytm", "নিচের বোতামে YouTube Music-এ চালাতে পারেন", "you can play it on YouTube Music below");
        T.p("s_history", "হিস্টরি রাখা", "Keep history");
        T.p("s_history_hint", "খোলা পাতা আর শোনা গান ফোনেই থাকে, কোথাও পাঠানো হয় না", "Pages and songs stay on this phone and are never sent anywhere");
        T.p("s_history_open", "হিস্টরি দেখুন", "Open history");
        T.p("s_data_saver", "কম ডেটায় গান", "Data saver for music");
        T.p("s_data_saver_hint", "গান কম মানে চলবে, মোবাইল ডেটা কম লাগবে", "Streams lower quality audio to use less data");

        // ভাসমান ভিডিও, পুরো পর্দা, অ্যাপের মতো সাইট
        T.p("s_autohide", "স্ক্রল করলে বার লুকানো", "Hide bars while scrolling");
        T.p("s_autohide_hint", "নিচে স্ক্রল করলে উপর-নিচের বার সরে পুরো পর্দা, উপরে টানলে ফিরে আসে", "Scroll down for a full screen page, scroll up to bring the bars back");
        T.p("s_appmode", "সাইট অ্যাপের মতো দেখানো", "Show sites like apps");
        T.p("s_appmode_hint", "শুরুর পাতা থেকে খোলা সাইটে ঠিকানার জায়গায় সাইটের লোগো, নাম আর রং", "Sites opened from the start page show their logo, name and colour instead of the address");
        T.p("s_pip", "ভাসমান ছোট ভিডিও", "Floating mini video");
        T.p("s_pip_hint", "ভিডিও চলার সময় অ্যাপ ছাড়লে ভিডিওটা ছোট জানালায় ভাসতে থাকে, অন্য কাজও করা যায়", "When you leave the app while a video plays, it keeps playing in a small floating window");
        T.p("br_m_full", "পুরো পর্দায় দেখুন", "Full screen");
        T.p("br_m_full_exit", "পুরো পর্দা বন্ধ", "Exit full screen");
        T.p("br_m_address", "ঠিকানা দেখান", "Show address");
        T.p("br_m_pip", "ভাসমান ভিডিও", "Floating video");
        T.p("br_full_hint", "বের হতে পেছনের বোতাম চাপুন", "Press back to exit");
        T.p("pip_no_video", "এখন কোনো ভিডিও চলছে না", "No video is playing");
        Restore.strings();
        SaveDir.strings();
        TxStatus.strings();   // আগের ডাউনলোড তালিকায় ফেরানো (Restore.java)
    }
}
