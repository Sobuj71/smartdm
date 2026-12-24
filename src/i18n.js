/* SmartDM — Bangla / English language switch.
   Pages are written in Bangla; this file translates text nodes and a few
   attributes to English when the language is 'en', and restores them for 'bn'. */
(function () {
  const D = {
    'SmartDM ডাউনলোড': 'SmartDM download', 'SmartDM বন্ধ': 'Quit SmartDM', 'SmartDM বন্ধ হবে': 'SmartDM will quit',
    'SmartDM — ডাউনলোড চলছে': 'SmartDM — downloading', 'SmartDM — নতুন ডাউনলোড': 'SmartDM — new download',
    'Windows চালু হলে SmartDM নিজে চালু হোক': 'Start SmartDM when Windows starts',
    'অগ্রগতি (কানেকশন অনুযায়ী)': 'Progress (per connection)', 'অজানা': 'Unknown', 'অন্ধকার (ডার্ক)': 'Dark',
    'অন্য স্ক্যানার': 'Other scanner', 'অন্যান্য': 'Other', 'অপেক্ষায়': 'Queued', 'অপেক্ষায়…': 'Waiting…',
    'অবস্থা': 'Status', 'অবস্থা / তথ্য': 'Status / info', 'অসম্পূর্ণ ফাইলটিও মুছে ফেলবেন?': 'Also delete the incomplete file?',
    'অ্যান্টিভাইরাস': 'Antivirus', 'আবার চালু (resume)': 'Resume', 'আবার ডাউনলোড': 'Download again', 'আলো (লাইট)': 'Light',
    'ইউজার নাম': 'User name', 'এই ডাউনলোডের স্পিড সীমিত করুন': 'Limit the speed of this download',
    'একবার করলেই হবে। চালু হলে এই বার্তা নিজে সরে যাবে।': 'You only need to do this once. This message goes away when it is on.',
    'একসাথে ডাউনলোড': 'Simultaneous downloads', 'এখন কোনো সীমা নেই': 'No limit right now', 'এখনই': 'Now',
    'এখনই চালু করুন': 'Start now', 'এখনকার': 'Current', 'এখনকার সীমা': 'Current limit', 'এখনকার স্পিড': 'Current speed',
    'এখানে কোনো ডাউনলোড নেই।': 'No downloads here.', 'এখানে লিংক ছেড়ে দিন': 'Drop links here', 'কমপ্রেসড': 'Compressed',
    'কম্পিউটার বন্ধ': 'Shut down', 'কম্পিউটার বন্ধ হবে': 'The computer will shut down', 'কম্পিউটার স্লিপ': 'Sleep',
    'কম্পিউটার স্লিপে যাবে': 'The computer will sleep', 'কানেকশন': 'Connections',
    'কানেকশন অনুযায়ী শুরু ও অগ্রগতি': 'Start and progress per connection', 'কানেকশন চালু': 'connections active',
    'কানেকশনের বিস্তারিত': 'Connection details', 'কিউ': 'Queues', 'কিউ ও শিডিউলার': 'Queue & scheduler', 'কিউ চালু': 'Start queue',
    'কিউ থামান': 'Stop queue', 'কিউ থেকে সরান': 'Remove from queue', 'কিউ শেষ হলে': 'When the queue finishes', 'কিউতে': 'Queued',
    'কিউতে যোগ করুন': 'Add to queue', 'কিউতে রাখুন (শিডিউলারের সময়ে বা "কিউ চালু" চাপলে শুরু)': 'Put in queue (starts at the scheduled time or on "Start queue")',
    'কিউতে রাখুন, এখনই শুরু নয়': 'Put in queue, don\'t start now', 'কিছু না': 'Nothing', 'কিছু বাছাই করা হয়নি': 'Nothing selected',
    'কিছুই না': 'Nothing', 'কোনো লিংক নেই': 'No links', 'কোয়ালিটি বেছে নিন': 'Choose quality', 'ক্যাটাগরি': 'Categories',
    'ক্লিপবোর্ড': 'Clipboard', 'খালি': 'Free', 'খালি রাখলে Windows Defender': 'Leave empty for Windows Defender', 'খুঁজুন': 'Search',
    'খুলুন': 'Open', 'খুলে যাওয়া': 'Opened', 'খোলা YouTube বা অন্য পেজগুলো একবার রিফ্রেশ করুন।': 'Refresh open YouTube or other pages once.',
    'গত ৬০ সেকেন্ডের স্পিড': 'Speed over the last 60 seconds', 'চলছে': 'Active', 'চাপুন।': 'press it.', 'চালু': 'On',
    'চালু করুন': 'Start', 'চালু করুন।': 'turn it on.', 'চালু কানেকশন': 'Active connections', 'ছবি': 'Images', 'ঠিক আছে': 'OK',
    'ঠিক করুন': 'Fix', 'ডকুমেন্ট': 'Documents',
    'ডাউনলোড এলে আগে নাম, ফোল্ডার, কোয়ালিটি বাছাইয়ের জানালা দেখাবে': 'Show a window to choose name, folder and quality before a download starts',
    'ডাউনলোড লিংক কপি করলে নিজে ধরবে': 'Catch download links copied to the clipboard', 'ডাউনলোড শেষ হলে জানাবে': 'Notify when a download finishes', 'ব্যবহারের হিসাব': 'Usage count', 'দিনে একবার নামহীন সংকেত পাঠাবে (শুধু ভার্সন, কোনো ব্যক্তিগত তথ্য নয়)': 'Send one anonymous signal a day (version only, no personal data)',
    'ডাউনলোড': 'Download', 'ডাউনলোডের অবস্থা': 'Download status', 'ডান-উপরে': 'top right', 'ডার্ক / লাইট মোড': 'Dark / light mode',
    'ডিফল্ট ফোল্ডার': 'Default folder', 'ডিস্ক': 'Disk', 'ডিস্কে খালি': 'Disk free', 'ডেটা আসছে…': 'Receiving data…',
    'তালিকা থেকে সরাবেন?': 'Remove from the list?', 'তালিকা বানান': 'Build list', 'ত্রুটি': 'Error', 'ত্রুটি হয়েছে': 'Failed',
    'থাকলে তার': 'if present', 'থামবে': 'Stop at', 'থিম': 'Theme', 'থেমে আছে': 'Paused', 'দিন': 'Days', 'ধরন': 'Type', 'নং': 'No.',
    'নতুন ডাউনলোড': 'New download', 'নতুন ডাউনলোড টাস্ক': 'New download task', 'নতুন লিংক বসান': 'Paste the new link', 'না': 'No',
    'না/জানা নেই': 'No / unknown', 'নাম': 'Name', 'নাম নির্ধারণ হচ্ছে…': 'Resolving name…', 'নামান': 'Download', 'নির্দিষ্ট সময়': 'At a set time',
    'নেমেছে': 'Downloaded', 'নোটিফিকেশন': 'Notifications', 'পরে ডাউনলোড': 'Download later', 'পাথ কপি': 'Copy path', 'পাসওয়ার্ড': 'Password',
    'পেজে আগের': 'the old one on the page', 'পোর্ট': 'Port', 'প্রক্সি': 'Proxy', 'প্রক্সি ইউজার (ঐচ্ছিক)': 'Proxy user (optional)',
    'প্রতি লাইনে একটা লিংক দিন। ক্রমিক ফাইলের জন্য [01-20] বা [a-z] লিখুন, যেমন: https://site.com/photo[001-050].jpg': 'One link per line. For numbered files write [01-20] or [a-z], e.g. https://site.com/photo[001-050].jpg',
    'প্রতিদিন নির্দিষ্ট সময়ে কিউ চালু হবে': 'Start the queue every day at a set time', 'প্রপার্টিজ': 'Properties', 'প্রয়োগ করুন': 'Apply',
    'প্রস্তুত': 'Ready', 'প্রোগ্রাম': 'Programs', 'ফাইল': 'File', 'ফাইল খুলুন': 'Open file', 'ফাইলের নাম': 'File name',
    'ফাইলের নাম (লিংক দিলে নিজে আসবে)': 'File name (filled in from the link)', 'ফাইলের সাইজ': 'File size', 'ফিল্টার': 'Filter',
    'ফোল্ডার': 'Folder', 'ফোল্ডার খুলুন': 'Open folder', 'ফোল্ডার বাছাইয়ে নিচের পাথ পেস্ট করুন (কপি করা আছে) →': 'Paste this path in the folder picker (already copied) →',
    'বদলান': 'Change', 'বন্ধ': 'Off', 'বসান': 'Set', 'বাকি সময়': 'Time left', 'বাছুন': 'Browse', 'বাতিল': 'Cancel', 'বাতিল করুন': 'Cancel',
    'বিরতি': 'Pause', 'বিরতি / ত্রুটি': 'Paused / error', 'বিরতি দেওয়া আছে': 'Paused', 'বিস্তারিত দেখুন': 'Show details',
    'বন্ধ করুন': 'Close', 'বিস্তারিত লুকান': 'Hide details', 'ব্যাচ': 'Batch', 'ব্যাচ ডাউনলোড': 'Batch download', 'ব্রাউজার': 'Browser',
    'ব্রাউজার ইন্টিগ্রেশন চালু নেই — চালু করলে Chrome/Edge-এর ডাউনলোড নিজে থেকে SmartDM-এ আসবে।': 'Browser integration is off — turn it on and Chrome/Edge downloads come to SmartDM by themselves.',
    'ব্রাউজার থেকে': 'From browser', 'ব্রাউজারে SmartDM চালু করুন': 'Turn on SmartDM in the browser', 'ব্রাউজারে এক্সটেনশন চালু করুন': 'Turn on the browser extension',
    'ভাইরাস!': 'Virus!', 'ভাইরাসমুক্ত': 'Clean', 'ভাষা: বাংলা / English': 'Language: বাংলা / English', 'ভিডিও': 'Video',
    'ভিডিও (yt-dlp)': 'Video (yt-dlp)', 'ভিডিও ডাউনলোড: yt-dlp পাওয়া গেছে': 'Video download: yt-dlp found',
    'ভিডিও ডাউনলোডের জন্য bin ফোল্ডারে yt-dlp.exe দিন।': 'Put yt-dlp.exe in the bin folder for video downloads.', 'ভিডিও নামছে…': 'Downloading video…',
    'মিউজিক': 'Music', 'মুছুন': 'Delete', 'মূল কিউ': 'Main queue', 'মোট': 'Total', 'মোট স্পিড': 'Total speed', 'যাচাই হচ্ছে…': 'Checking…',
    'যেমন: zip,pdf,mp4 (খালি = সব)': 'e.g. zip,pdf,mp4 (empty = all)', 'যোগ করুন': 'Add', 'লগইন': 'Login',
    'লাইভ নেটওয়ার্ক স্পিড': 'Live network speed', 'লিংক': 'Link', 'লিংক কপি': 'Copy link', 'লিংক বদলান (মেয়াদ শেষ হলে)': 'Change link (if expired)',
    'লিংক যোগ': 'Add URL', 'লিংকের মেয়াদ শেষ হলে সাইট থেকে আবার লিংক কপি করে এখানে দিন। আগে যতটুকু নেমেছে তা থেকে চলবে।': 'If the link expired, copy it again from the site and paste it here. It resumes from what was already downloaded.',
    'শিডিউল': 'Schedule', 'শিডিউলার': 'Scheduler',
    'শিডিউলার কাজ করতে SmartDM চালু থাকতে হবে (ট্রেতে থাকলেও চলবে)। থামার সময় খালি রাখলে কিউ শেষ না হওয়া পর্যন্ত চলবে।': 'SmartDM must be running for the scheduler (the tray is fine). Leave the stop time empty to run until the queue finishes.',
    'শুরু': 'Start at', 'শুরু হচ্ছে…': 'Starting…', 'শেষ': 'Done', 'শেষ হলে এই জানালা বন্ধ করুন': 'Close this window when finished',
    'শেষ হলে কী হবে': 'On completion', 'শেষ হলে ফাইল স্ক্যান (Windows Defender)': 'Scan the file when finished (Windows Defender)',
    'শেষ হলে ফাইলটা খুলুন': 'Open the file when finished', 'শেষ হলে ফোল্ডারটা খুলুন': 'Open the folder when finished',
    'শেষ হলে: অ্যাপ বন্ধ': 'When done: quit app', 'শেষ হলে: কম্পিউটার বন্ধ': 'When done: shut down', 'শেষ হলে: কিছু না': 'When done: nothing',
    'শেষ হলে: স্লিপ': 'When done: sleep', 'সব ডাউনলোড': 'All downloads', 'সব ডাউনলোড খুঁজুন…': 'Search all downloads…',
    'সব ডাউনলোড মিলিয়ে সর্বোচ্চ কত স্পিডে নামবে। 0 দিলে সীমাহীন।': 'The highest total speed for all downloads together. 0 means unlimited.',
    'সব ডাউনলোড শেষ হয়েছে': 'All downloads finished', 'সব ডাউনলোড শেষ হলে': 'When all downloads finish', 'সব ডাউনলোড শেষ হলে:': 'When all downloads finish:',
    'সব ডাউনলোডের মোট সীমা মূল জানালার "স্পিড লিমিট" বোতাম থেকে বদলানো যায়।': 'The total limit for all downloads is set with the "Speed limit" button in the main window.',
    'সব বাছুন': 'Select all', 'সময় ঠিক নয়': 'Invalid time', 'সম্পন্ন': 'Completed', 'সরান': 'Remove', 'সর্বোচ্চ স্পিড': 'Peak speed',
    'সাইজ': 'Size', 'সাইজ অজানা': 'Size unknown', 'সাইটে লগইন লাগে (ইউজার/পাসওয়ার্ড)': 'The site needs a login (user/password)',
    'আপডেট দেখুন': 'Check for updates', 'দেখা হচ্ছে…': 'Checking…', 'নতুন ভার্সন আছে কিনা দেখুন': 'See if a new version is out', 'এখন নতুন ভার্সন দেখা গেল না, নেট সংযোগ দেখে আবার চাপুন।': 'Could not check for a new version now. Check the internet connection and try again.', 'সীমাহীন': 'Unlimited', 'সেকেন্ড': 'seconds', 'সেগমেন্ট সংখ্যা': 'Segments', 'সেটিংস': 'Settings', 'সেভ': 'Save', 'সেভ করুন': 'Save',
    'স্ক্যান হচ্ছে…': 'Scanning…', 'স্ক্যান হয়নি': 'Not scanned', 'স্ক্যান হয়েছে': 'Scanned', 'স্টার্টআপ': 'Startup', 'স্পিড': 'Speed',
    'স্পিড লিমিট': 'Speed limit', 'স্পিড লিমিট (KB/s)': 'Speed limit (KB/s)', 'হোস্ট/IP': 'Host/IP', 'হ্যাঁ': 'Yes',
    '“লিংক যোগ” চাপুন বা ব্রাউজার এক্সটেনশন ব্যবহার করুন।': 'Press “Add URL” or use the browser extension.',
    'থামান': 'Stop', 'ব্রাউজারে SmartDM যুক্ত করুন': 'Add SmartDM to your browser', 'মাত্র ৪টা ছোট ধাপ, একবারই করতে হবে। প্রতিটা ধাপের পাশের বোতাম চাপুন আর ছবির হলুদ দাগ দেওয়া জায়গাটা খুঁজুন।': 'Just 4 short steps, only once. Press the button in each step and look for the spot marked in yellow in the picture.', 'আগের SmartDM থাকলে সরান': 'Remove the old SmartDM first', 'এক্সটেনশন পাতায় পুরনো "SmartDM Integration"-এর': 'On the extensions page, press', 'চাপুন, তারপর নিচের ধাপগুলো করুন।': 'on the old "SmartDM Integration", then do the steps below.', 'এক্সটেনশন পাতা খুলুন': 'Open the extensions page', 'বোতাম চাপলে ব্রাউজারে এক্সটেনশন পাতা খুলবে। না খুললে ঠিকানার ঘরে': "The button opens the extensions page in your browser. If it doesn't open, type", 'লিখে Enter চাপুন (ঠিকানাটা কপি করা আছে, Ctrl+V দিলেই হবে)।': 'in the address bar and press Enter (it is already copied, just press Ctrl+V).', 'Developer mode চালু করুন': 'Turn on Developer mode', 'পাতার ডান-উপরে': 'At the top right of the page, turn on the', 'সুইচটা চালু করুন।': 'switch.', 'পাতার বাঁ পাশে, একেবারে নিচে': 'On the left side of the page, at the very bottom, turn on the', 'করেছি ✓': 'Done ✓', 'Load unpacked চাপুন': 'Press Load unpacked', 'সুইচ চালু করলে উপরে': 'After the switch is on, a', 'বোতাম আসবে, সেটা চাপুন। একটা ফোল্ডার বাছাইয়ের জানালা খুলবে।': 'button appears at the top. Press it and a folder picker opens.', 'SmartDM-এর ফোল্ডার বাছুন': 'Choose the SmartDM folder', 'ফোল্ডার বাছাইয়ের জানালার উপরের ঠিকানার ঘরে ক্লিক করে': 'In the folder picker, click the address bar at the top and press', 'চাপুন, তারপর': 'then press', 'চাপুন। ফোল্ডারের ঠিকানা কপি করা আছে:': '. The folder address is already copied:', 'ঠিকানা আবার কপি': 'Copy address again', 'ফোল্ডারটা দেখুন': 'Show the folder', '‹ আগের ধাপ': '‹ Previous step', 'পরের ধাপ ›': 'Next step ›', 'এক্সটেনশন চালু হওয়ার অপেক্ষায়… হয়ে গেলে এখানে নিজে থেকে সবুজ হয়ে যাবে।': 'Waiting for the extension… this turns green by itself when it is done.', 'হয়ে গেছে! ব্রাউজারের সাথে SmartDM যুক্ত হয়েছে। এখন থেকে Chrome/Edge-এর ডাউনলোড আর ভিডিওর বাটন SmartDM-এ আসবে।': 'Done! SmartDM is connected to your browser. Chrome/Edge downloads and the video button now come to SmartDM.', 'কোনো ধাপে আটকে গেলে ছবির সাথে মিলিয়ে দেখুন।': 'If you get stuck, compare with the picture.', 'পরে করব': 'Later', 'SmartDM Integration চালু হয়েছে': 'SmartDM Integration is on', 'হয়ে গেছে': 'Done',  'মোটা দাগ (সাহসী)': 'Bold lines', 'নরম কাচ (Mac ধাঁচ)': 'Soft glass (Mac style)', 'ছোট করুন': 'Minimize', 'বড় করুন': 'Maximize', 'থিম বদলান': 'Change theme', 'আবার চালু': 'Resume', 'সার্ভার ত্রুটি': 'Server error', 'এখনই চালু': 'Start now', 'সাধারণ': 'General', 'এই লিংক আগে থেকেই তালিকায় আছে। তবুও নামাতে পারেন।': 'This link is already in the list. You can still download it.',
    'বাতিল ✕': 'Cancel ✕', 'যোগ করুন ⬇': 'Add ⬇', 'বাং': 'EN', 'রবি': 'Sun', 'সোম': 'Mon', 'মঙ্গল': 'Tue', 'বুধ': 'Wed', 'বৃহঃ': 'Thu', 'শুক্র': 'Fri', 'শনি': 'Sat',
    '(নাম নির্ধারণ হচ্ছে…)': '(resolving name…)', '✓ রিজিউম সাপোর্ট করে': '✓ Resume supported', 'লাইভ ট্রান্সফার গ্রাফ': 'Live transfer graph', 'ডাউনলোড ফাইলের তথ্য': 'Download file info', 'ডাউনলোড ফাইলের তথ্য — SmartDM': 'Download file info — SmartDM', 'এই লিংকের গতি': 'Speed of this link', 'নতুন ক্যাটাগরি': 'New category', 'নতুন ক্যাটাগরির নাম': 'New category name', 'যেমন: apk,obb (ঐচ্ছিক)': 'e.g. apk,obb (optional)', 'এই ক্যাটাগরি মুছুন': 'Delete this category', 'ব্রাউজ…': 'Browse…', 'বিবরণ': 'Description', 'ঐচ্ছিক: ফাইলটা কীসের, লিখে রাখুন': 'Optional: note what this file is', 'বড় করে লিখুন': 'Write a longer note', 'ডাউনলোড সেটিংস': 'Download settings', 'সর্বোচ্চ কানেকশন': 'Max connections', 'ডিফল্ট': 'Default', '১টা': '1', '২টা': '2', '৪টা': '4', '৮টা': '8', '১৬টা (সর্বোচ্চ)': '16 (max)', 'নিজে লিখুন…': 'Custom…', 'এই ক্যাটাগরির ফোল্ডার মনে রাখুন': 'Remember folder for this category', 'সাথে সাথে ডাউনলোড শুরু করুন': 'Start downloading immediately', 'ডাউনলোড শুরু': 'Start download', 'আরও অপশন ▾': 'More options ▾', 'কম অপশন ▴': 'Fewer options ▴', 'ফোল্ডার মনে রাখুন': 'Remember folder', 'সাথে সাথে শুরু করুন': 'Start immediately', 'আর দেখাবেন না': 'Don\'t show again', 'রিজিউম সুবিধা': 'Resume capability', 'ট্রান্সফার রেট': 'Transfer rate',
    'ডাউনলোডেড': 'Downloaded', 'বিস্তারিত': 'Details', 'লিমিট চালু': 'Limit on', 'এখনকার অবস্থা': 'Current status',
  };
  // Phrases used inside longer, generated strings (longest first when replacing).
  const W = {
    'ধাপ': 'Step',
    'কানেকশন চালু': 'connections active', 'কানেকশন': 'connections', 'বিরতি': 'paused', 'কিউতে': 'queued', 'মূল কিউ': 'Main queue',
    'সেকেন্ড পর': 'seconds until', 'টা ফাইল কিউতে': ' files in queue', ' — চলছে': ' — running', 'টা যোগ হয়েছে': ' added', 'টা হয়নি': ' failed',
    'টা বাছাই': ' selected', 'অ্যাপ বন্ধ হবে': 'the app quits', 'কম্পিউটার বন্ধ হবে': 'the computer shuts down', 'কম্পিউটার স্লিপে যাবে': 'the computer sleeps',
    'SmartDM-এর নতুন ভার্সন': 'A new SmartDM version', 'এসেছে': 'is out',
    'ব্রাউজারে SmartDM এক্সটেনশনের পুরনো ভার্সন': 'An old SmartDM extension version', 'চলছে, তাই ভিডিওর বাটন ঠিকমতো কাজ করবে না। নতুনটা': 'is running in the browser, so the video button won\'t work right. The new one is',
    'শেষ': 'done', 'চলছে': 'running', 'অপেক্ষায়': 'queued', 'হ্যাঁ': 'yes', 'না': 'no',
  };
  const BN = /[\u0980-\u09FF]/;
  const DIG = '০১২৩৪৫৬৭৮৯';
  const keysW = Object.keys(W).sort((a, b) => b.length - a.length);
  const keysD = Object.keys(D).sort((a, b) => b.length - a.length);
  const P = [
    [/^ডিফল্ট \((\d+)\)$/g, 'Default ($1)'],
    [/^ডিস্কে খালি: ([^()]+?)(?: \(([A-Z]): ড্রাইভ\))?$/g, (m, f, d) => 'Free disk space: ' + f + (d ? ' on drive ' + d + ':' : '')],
    [/(\d+)টা ফাইল কিউতে/g, '$1 files in queue'],
    [/নতুন ভার্সন নামানো হচ্ছে… (\d+)%/g, 'Downloading the new version… $1%'],
    [/^নতুন ভার্সন নামানো হচ্ছে…$/g, 'Downloading the new version…'],
    [/^নামানো শেষ। ইনস্টলার খুলছে, SmartDM বন্ধ হয়ে নতুন ভার্সন বসবে।$/g, 'Download finished. The installer is opening; SmartDM will close and the new version will be installed.'],
    [/^আপনার SmartDM ([\d.]+) সর্বশেষ ভার্সন।$/g, 'Your SmartDM $1 is the latest version.'],
    [/^অ্যাপের ভেতরে নামানো গেল না, ব্রাউজারে নামানো শুরু হয়েছে।$/g, 'Could not download inside the app; the download started in the browser.'],
    [/(\d+)টা যোগ হয়েছে, (\d+)টা হয়নি/g, '$1 added, $2 failed'],
    [/(\d+) সেকেন্ড পর ([^।]*)।?/g, (m, n, r) => 'In ' + n + ' seconds ' + (W[r] || D[r] || r).replace(/^The /, 'the ') + '.'],
  ];
  const cache = new Map();
  const api = { lang: 'bn' };

  function tr(s) {
    if (!s || !BN.test(s)) return s;
    if (cache.has(s)) return cache.get(s);
    let out;
    const m = s.match(/^(\s*)([\s\S]*?)(\s*)$/); const lead = m[1], core = m[2], tail = m[3];
    if (D[core] != null) out = lead + D[core] + tail;
    else {
      const p = core.match(/^([^\u0980-\u09FFA-Za-z0-9“"(]*)([\s\S]*?)([\s:…⬇✕✔।.!?→]*)$/);
      if (p && D[p[2]] != null) out = lead + p[1] + D[p[2]] + p[3].replace('।', '.') + tail;
      else {
        let x = core;
        for (const [re, f] of P) x = x.replace(re, f);
        for (const k of keysW) if (k.length > 4 && x.includes(k)) x = x.split(k).join(W[k]);
        for (const k of keysD) if (k.length > 3 && x.includes(k)) x = x.split(k).join(D[k]);
        for (const k of keysW) if (x.includes(k)) x = x.split(k).join(W[k]);
        x = x.replace(/[০-৯]/g, (c) => DIG.indexOf(c)).replace(/।/g, '.');
        out = lead + x + tail;
      }
    }
    cache.set(s, out); return out;
  }
  api.t = (s) => (api.lang === 'en' ? tr(String(s)) : s);

  const ATTRS = ['placeholder', 'title', 'aria-label'];
  function doText(n) {
    const v = n.nodeValue;
    if (v === n.__set) return;            // our own write
    n.__bn = v;                           // page wrote a new value
    const nv = api.lang === 'en' ? tr(v) : v;
    if (nv !== v) { n.__set = nv; n.nodeValue = nv; } else n.__set = v;
  }
  function doEl(el) {
    for (const a of ATTRS) {
      if (!el.hasAttribute || !el.hasAttribute(a)) continue;
      const v = el.getAttribute(a); el.__bnA = el.__bnA || {}; el.__setA = el.__setA || {};
      if (v === el.__setA[a]) continue;
      el.__bnA[a] = v; const nv = api.lang === 'en' ? tr(v) : v;
      el.__setA[a] = nv; if (nv !== v) el.setAttribute(a, nv);
    }
  }
  function walk(root) {
    if (!root) return;
    if (root.nodeType === 3) return doText(root);
    if (root.nodeType !== 1 && root.nodeType !== 9 && root.nodeType !== 11) return;
    if (root.nodeType === 1) { if (root.tagName === 'SCRIPT' || root.tagName === 'STYLE') return; doEl(root); }
    const it = document.createTreeWalker(root, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT, {
      acceptNode: (n) => (n.nodeType === 1 && (n.tagName === 'SCRIPT' || n.tagName === 'STYLE') ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT),
    });
    let n; while ((n = it.nextNode())) { if (n.nodeType === 3) doText(n); else doEl(n); }
  }
  function reapply(root) {
    const it = document.createTreeWalker(root, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT);
    let n = root;
    do {
      if (n.nodeType === 3 && n.__bn != null) { const nv = api.lang === 'en' ? tr(n.__bn) : n.__bn; n.__set = nv; if (n.nodeValue !== nv) n.nodeValue = nv; }
      else if (n.nodeType === 1 && n.__bnA) for (const a in n.__bnA) { const nv = api.lang === 'en' ? tr(n.__bnA[a]) : n.__bnA[a]; n.__setA[a] = nv; n.setAttribute(a, nv); }
    } while ((n = it.nextNode()));
  }
  let docTitle = null;
  api.set = function (lang) {
    api.lang = lang === 'en' ? 'en' : 'bn';
    document.documentElement.lang = api.lang;
    if (docTitle == null) docTitle = document.title;
    document.title = api.lang === 'en' ? tr(docTitle) : docTitle;
    if (document.body) { walk(document.body); reapply(document.body); }
    document.dispatchEvent(new CustomEvent('langchange', { detail: api.lang }));
  };
  const mo = new MutationObserver((list) => {
    for (const r of list) {
      if (r.type === 'characterData') doText(r.target);
      else if (r.type === 'attributes') doEl(r.target);
      else r.addedNodes.forEach(walk);
    }
  });
  function start() { mo.observe(document.body, { childList: true, subtree: true, characterData: true, attributes: true, attributeFilter: ATTRS }); walk(document.body); }
  if (document.body) start(); else document.addEventListener('DOMContentLoaded', start);
  window.I18N = api;
})();

/* থিম: dark, light, brutal (মোটা দাগ), mac (নরম কাচ) */
(function () {
  const ALL = ['dark', 'lite', 't-brutal', 't-mac'];
  function lights() {
    const bar = document.querySelector('#titlebar, #tb, #dragbar');
    if (!bar || bar.querySelector('.tlights')) return;
    const d = document.createElement('div'); d.className = 'tlights';
    d.innerHTML = '<i class="tc" data-w="close" title="বন্ধ">×</i><i class="tm" data-w="min" title="ছোট করুন">−</i><i class="tx" data-w="max" title="বড় করুন">+</i>';
    d.addEventListener('click', (e) => { const w = e.target.dataset && e.target.dataset.w; if (w && window.dm && dm.win) dm.win(w); });
    bar.prepend(d);
  }
  window.SDMTheme = {
    names: ['dark', 'light', 'brutal', 'mac'],
    norm: (t) => (['dark', 'light', 'brutal', 'mac'].includes(t) ? t : 'dark'),
    apply(t) {
      t = this.norm(t); const b = document.body; if (!b) return t;
      ALL.forEach((c) => b.classList.remove(c));
      if (t === 'dark') b.classList.add('dark'); else if (t === 'light') b.classList.add('lite'); else if (t === 'brutal') b.classList.add('t-brutal'); else if (t === 'mac') b.classList.add('t-mac');
      lights(); return t;
    },
  };
})();
