/* SmartDM — Bangla / English language switch.
   Pages are written in Bangla; this file translates text nodes and a few
   attributes to English when the language is 'en', and restores them for 'bn'. */
(function () {
  const page = typeof document !== 'undefined'; // main process থেকেও require করা হয় (ট্রে, নোটিফিকেশন)
  const D = {
    'SmartDM — স্ক্রিন দেখা হচ্ছে': 'SmartDM — screen is being viewed',
    'কেটে দিন': 'Disconnect',
    'SmartDM — স্ক্রিন': 'SmartDM — screen',
    'ব্যাক': 'Back',
    'হোম': 'Home',
    'সাম্প্রতিক': 'Recents',
    'ফুল স্ক্রিন': 'Full screen',
    'ফোনের ক্যামেরা': 'Phone camera',
    'ফোনের শব্দ শুনুন': 'Play phone sound',
    'শব্দ বন্ধ করুন': 'Stop sound',
    'ফোন শব্দ পাঠাচ্ছে না। ফোনে পর্দা দেখানো বন্ধ করে আবার চালু করুন, মাইক্রোফোনের অনুমতি দিন।': 'The phone is not sending sound. Stop and restart screen sharing on the phone and allow the microphone permission.',
    'সামনের / পেছনের ক্যামেরা': 'Front / back camera',
    'ছবি তুলুন': 'Take photo',
    'ভিডিও রেকর্ড': 'Record video',
    'রেকর্ড বন্ধ করুন': 'Stop recording',
    'রাখা হয়েছে: ': 'Saved: ',
    'রাখা যায়নি।': 'Could not save.',
    'ফোনে "ক্যামেরা দেখতে দিন" চালু নেই, বা অন্য অ্যাপ ক্যামেরা ব্যবহার করছে।': '"Allow camera viewing" is off on the phone, or another app is using the camera.',
    'লিখে Enter দিন': 'Type and press Enter',
    'ওই যন্ত্রে "স্ক্রিন দেখতে ও চালাতে দিন" চালু নেই।': '"Allow viewing and control of the screen" is off on that device.',
    'চাপলে ফোনে চাপ পড়বে, টানলে সোয়াইপ।': 'Click to tap, drag to swipe.',
    'এখানে মাউস আর কিবোর্ড ওই কম্পিউটারে যায়।': 'Mouse and keyboard here go to that computer.',
    'ছবি আসছে না। আবার চেষ্টা হচ্ছে…': 'No picture. Retrying…',
    'স্ক্রিন দেখতে ও চালাতে দিন': 'Allow viewing and control of the screen',
    'চালু থাকলে যুক্ত যন্ত্র আপনার পর্দা দেখে মাউস-কিবোর্ড চালাতে পারবে। দেখার সময় কোণায় লাল চিহ্ন থাকে।': 'While on, a connected device can see your screen and use the mouse and keyboard. A red mark stays in the corner while it is viewed.',
    'স্ক্রিন দেখুন ও চালান': 'View and control screen',
    'কপি-পেস্ট: যুক্ত যন্ত্রের সাথে কপি করা লেখা আদান-প্রদান': 'Copy and paste: share copied text with connected devices',
    'পাসওয়ার্ড': 'Password',
    'কমপক্ষে ৮ অক্ষর': 'At least 8 characters',
    'দেখান': 'Show',
    'সেভ করুন': 'Save',
    'সেভ রাখুন': 'Remember',
    'না থাকলে ফাঁকা রাখুন': 'Leave empty if none',
    'পাসওয়ার্ড দিলে ওই পাসওয়ার্ড জানা যন্ত্র অনুমতি চাপা ছাড়াই ঢুকতে পারে, আর এই কম্পিউটার চালু থাকা পর্যন্ত জেগে থাকে। লম্বা পাসওয়ার্ড দিন, অন্য কোথাও যেটা ব্যবহার করেন সেটা নয়।': 'With a password set, a device that knows it gets in without approval, and this computer stays awake while access is on. Use a long password you do not use elsewhere.',
    'বাইরে থেকে ঢুকতে: দুই যন্ত্রেই ফ্রি Tailscale অ্যাপ বসিয়ে একই অ্যাকাউন্টে ঢুকুন, এখানে পাসওয়ার্ড দিন, তারপর অন্য যন্ত্রে Tailscale-এর 100 দিয়ে শুরু ঠিকানাটা লিখুন।': 'From outside: install the free Tailscale app on both devices with the same account, set a password here, then type the Tailscale address starting with 100 on the other device.',
    'সব অনুমতি বাতিল করুন': 'Revoke all access',
    'ওই যন্ত্রের সব অনুমতি বাতিল': 'Revoke all access there',
    'পাসওয়ার্ড চালু আছে। ঘর ফাঁকা রেখে সেভ করলে বন্ধ হবে।': 'Password is on. Save an empty box to turn it off.',
    'পাসওয়ার্ড বন্ধ আছে।': 'Password is off.',
    'পাসওয়ার্ড দিয়ে': 'by password',
    'অনুমতি নিয়ে': 'approved',
    'ভুল পাসওয়ার্ড, আটকানো হয়েছে': 'wrong password, locked',
    'ওই যন্ত্রের পাসওয়ার্ড মুছে সব সংযোগ কেটে দেব?': 'Remove the password on that device and disconnect everyone?',
    'পাসওয়ার্ড মুছে সব সংযোগ কেটে দেব?': 'Remove the password and disconnect everyone?',
    'পাসওয়ার্ড মেলেনি।': 'Wrong password.',
    'অনেকবার ভুল হয়েছে। ১০ মিনিট পরে চেষ্টা করুন।': 'Too many wrong tries. Try again in 10 minutes.',
    'পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের দিন।': 'Use at least 8 characters.',
    'এই কম্পিউটারে পাসওয়ার্ড সেভ রাখা যায়নি; অ্যাপ বন্ধ করলে আবার দিতে হবে।': 'The password could not be saved on this computer; enter it again after closing the app.',
    'এই ফোনে ফাইল পাঠাতে পারবেন। ফোনের ফাইল দেখতে "ডিভাইস অ্যাক্সেস" খুলুন।': 'You can send files to this phone. To browse its files, open "Device access".',
    '১. যন্ত্রের সাথে যুক্ত হন': '1. Connect to a device',
    '২. ফাইল বাছুন': '2. Choose files',
    'যুক্ত আছে': 'Connected',
    'অন্য যন্ত্র বাছুন': 'Choose another device',
    'মেসেজ': 'Messages',
    'ছবি-ভিডিও': 'Media',
    'বড় করুন': 'Enlarge',
    'ছোট করুন': 'Shrink',
    'ছবি': 'Photos',
    'ভিডিও': 'Videos',
    'ডকুমেন্ট': 'Documents',
    'আগে "ফোল্ডার" ট্যাবে একটা ফোল্ডার খুলুন।': 'First open a folder in the "Folders" tab.',
    'অন্য ফোন বা PC-তে ঢুকুন (একসাথে কয়েকটা)': 'Open other phones or PCs (several at once)',
    'ফাইল পাঠানো': 'Send files',
    'ডিভাইস অ্যাক্সেস': 'Device access',
    'ডিভাইস অ্যাক্সেস চাইছে': 'A device wants access',
    'ফাইল পাঠাতে চায়': 'Wants to send files',
    'নেব': 'Accept',
    'নেব না': 'Decline',
    'অনুমতি দিন': 'Allow',
    'অন্য পর্দায় ঠিক এই নম্বরটা দেখালে তবেই অনুমতি দিন। অনুমতি দিলে ওই যন্ত্র আপনার ফাইল দেখতে, নামাতে আর নতুন ফাইল রাখতে পারবে, আপনি বন্ধ না করা পর্যন্ত।': 'Allow only if the other screen shows this same number. The device can then see and copy your files and add new ones until you close it.',
    'নিজের আরেকটা ফোন বা কম্পিউটারের ফাইল দেখা': 'Browse files on your other phone or computer',
    'নিজের আরেকটা ফোন বা কম্পিউটারের ফাইল দেখা, নামানো আর তোলা। একই Wi-Fi বা হটস্পটে থাকতে হবে।': 'Browse, download and upload files on your other phone or computer. Both must be on the same Wi-Fi or hotspot.',
    'এই কম্পিউটারে অ্যাক্সেস নিতে দিন': 'Let a device into this computer',
    'চালু থাকলেও প্রতিবার আপনার অনুমতি লাগে। যাকে অনুমতি দেবেন সে C: সহ সব ড্রাইভ, অর্থাৎ এই কম্পিউটারের প্রায় সব ফাইল দেখতে পাবে।': 'You are asked every time. Whoever you allow can see all drives including C:, that is, almost every file on this computer.',
    'অন্য ফোন বা PC-তে ঢুকুন': 'Open another phone or PC',
    'আগে ওই যন্ত্রের "ডিভাইস অ্যাক্সেস" পাতায় অ্যাক্সেস চালু করুন।': 'First turn access on in "Device access" on that device.',
    'যুক্ত হন': 'Connect',
    'অন্য পর্দায় এই নম্বর মিলিয়ে "অনুমতি দিন" চাপুন:': 'Check this number on the other screen and press Allow:',
    'ফাইল বা ফোল্ডার এক পাশ থেকে অন্য পাশে টেনে আনুন। Explorer থেকেও ডান পাশে ছাড়তে পারেন।': 'Drag files or folders from one side to the other. You can also drop from Explorer onto the right side.',
    'সংযোগ বন্ধ করুন': 'Disconnect',
    'এই কম্পিউটার': 'This computer',
    'পাঠান →': 'Send →',
    '← নামান': '← Download',
    'অ্যাক্সেস বন্ধ করুন': 'Stop access',
    'এই কম্পিউটারের ফাইল দেখতে পাচ্ছে': 'can see files on this computer',
    'কিছু পাওয়া যায়নি। ঠিকানা লিখুন।': 'Nothing found. Type the address.',
    'অন্য যন্ত্র অনুমতি দেয়নি।': 'The other device did not allow it.',
    'অন্য যন্ত্র এখন ব্যস্ত। একটু পরে আবার চেষ্টা করুন।': 'The other device is busy. Try again shortly.',
    'যন্ত্রটা পাওয়া যায়নি। দুটো একই Wi-Fi-তে আছে কিনা আর সেখানে অ্যাক্সেস চালু কিনা দেখুন।': 'Device not reached. Check both are on the same Wi-Fi and access is on there.',
    'সংযোগ বন্ধ হয়ে গেছে।': 'The connection was closed.',
    'বাতিল করা হয়েছে।': 'Cancelled.',
    'কিছু ফাইল যায়নি।': 'Some files did not transfer.',
    'এই ফোল্ডার খোলার অনুমতি নেই।': 'No permission to open this folder.',
    'এই জায়গা খোলা যায় না।': 'This place cannot be opened.',
    'জায়গা নেই।': 'Not enough space.',
    'পোর্ট 6804 অন্য প্রোগ্রাম ব্যবহার করছে।': 'Port 6804 is used by another program.',
    'কাজটা হয়নি।': 'That did not work.',
    'অন্য যন্ত্র ফাইল নেয়নি।': 'The other device declined the files.',
    'অডিওর ভাষা': 'Audio language',
    'নাম বদলান': 'Rename', 'নতুন নাম': 'New name', 'নতুন নাম দিন': 'Enter a new name',
    'এই নামে ফাইল আগে থেকেই আছে': 'A file with this name already exists',
    'এই ফাইলের নাম এখন বদলানো যাবে না': 'This file cannot be renamed right now',
    'নাম বদলানো গেল না। ফাইলটা অন্য কোনো প্রোগ্রামে খোলা থাকলে বন্ধ করে আবার চেষ্টা করুন।': 'Could not rename. If the file is open in another program, close it and try again.',
    'ব্যাকআপ': 'Backup', 'তালিকা ও সেটিংস': 'List and settings', 'ব্যাকআপ রাখুন': 'Save a backup', 'ব্যাকআপ থেকে ফেরান': 'Restore from backup',
    'SmartDM আবার বসানোর আগে ব্যাকআপ রাখুন। পাসওয়ার্ড, কুকি আর Header ফাইলে থাকে না।': 'Save a backup before reinstalling SmartDM. Passwords, cookies and headers are not stored in the file.',
    'এটা SmartDM-এর ব্যাকআপ ফাইল নয়': 'This is not a SmartDM backup file',
    'সাজান': 'Sort',
    'তারিখ: নতুন আগে': 'Date: newest first',
    'তারিখ: পুরনো আগে': 'Date: oldest first',
    'নাম: ক থেকে': 'Name: A to Z',
    'নাম: উল্টো দিকে': 'Name: Z to A',
    'সাইজ: বড় আগে': 'Size: largest first',
    'সাইজ: ছোট আগে': 'Size: smallest first',
    'বাছাইগুলো সরান': 'Remove selected',
    'বাছাই বাতিল': 'Clear selection',
    'সম্পন্নগুলো পরিষ্কার': 'Clear completed',
    'শেষ হওয়াগুলো তালিকা থেকে সরান; ফাইল কম্পিউটারে থাকবে': 'Remove finished downloads from the list; files stay on the computer',
    'বাছাইগুলো চালু করুন': 'Resume selected',
    'বাছাইগুলো বিরতি': 'Pause selected',
    'খোলা ZIP-এর ফোল্ডার': 'Open extracted ZIP folder',
    'ZIP ফাইল': 'ZIP files',
    'ডাউনলোড শেষ হলে পাশের নতুন ফোল্ডারে নিজে খুলবে': 'Extract into a new folder beside it when the download finishes',
    'ZIP খোলা হচ্ছে…': 'Extracting ZIP…',
    'ZIP খোলা হয়েছে': 'ZIP extracted',
    'ZIP খোলা যায়নি': 'ZIP not extracted',
    'অ্যাপ বন্ধ হওয়ায় ZIP পুরোটা খোলা হয়নি': 'The app closed before the ZIP was fully extracted',
    'ZIP-এর ভেতরে অনিরাপদ পথ আছে, তাই খোলা হয়নি': 'The ZIP contains an unsafe path, so it was not extracted',
    'পাসওয়ার্ড দেওয়া বা অচেনা ধরনের ZIP, তাই খোলা হয়নি': 'Password protected or unsupported ZIP, so it was not extracted',
    'ডিস্কে জায়গা কম, তাই ZIP খোলা হয়নি': 'Not enough disk space to extract the ZIP',
    'ZIP-এ অনেক বেশি ফাইল, তাই খোলা হয়নি': 'The ZIP has too many files, so it was not extracted',
    'ফাইলগুলোও কম্পিউটার থেকে মুছে ফেলবেন? OK: শেষ হওয়া ফাইল Recycle Bin-এ যাবে; অসম্পূর্ণ, টরেন্ট ও FTP ফাইল স্থায়ীভাবে মুছে যাবে। Cancel: ফাইল থাকবে।': 'Also delete the files from the computer? OK: finished files go to the Recycle Bin; incomplete, torrent and FTP files are deleted permanently. Cancel: the files stay.',
    'মূল অডিও': 'Original audio',
    'সাবটাইটেল (আলাদা .srt ফাইল)': 'Subtitles (separate .srt file)',
    'স্বয়ংক্রিয়': 'auto',
    'শুধু একটা অংশ নামান': 'Download only a part',
    'অংশের সময় ঠিক নয় (শেষ সময় শুরুর পরে হতে হবে)': 'The clip times are wrong (end must be after start)',
    'টরেন্ট ডাউনলোড ব্যর্থ': 'Torrent download failed',
    'টরেন্ট': 'Torrent',
    'টরেন্ট ফাইল…': 'Torrent file…',
    'কম্পিউটার থেকে .torrent ফাইল বাছুন': 'Choose a .torrent file from this computer',
    '🧲 টরেন্ট: নামার সময় একই ফাইলের অংশ অন্যদের কাছেও যায়; শেষ হলে আর শেয়ার হয় না।': '🧲 Torrent: parts of the file are also uploaded to others while downloading; sharing stops when it finishes.',
    '🔴 লাইভ চলছে: রেকর্ড শুরু হবে, "রেকর্ড থামান" চাপলে ফাইল সেভ হবে।': '🔴 Live now: recording will start, press "Stop recording" to save the file.',
    'হ্যাশ': 'Hash',
    'ঐচ্ছিক: সাইটে দেওয়া MD5 / SHA-256, শেষে মিলিয়ে দেখবে': 'Optional: the MD5 / SHA-256 from the site, checked at the end',
    'হ্যাশ যাচাই': 'Verify hash',
    'সাইটে দেওয়া হ্যাশ (MD5, SHA-1, SHA-256 বা SHA-512) পেস্ট করে "মিলিয়ে দেখুন" চাপুন।': 'Paste the hash from the site (MD5, SHA-1, SHA-256 or SHA-512) and press "Compare".',
    'হ্যাশ পেস্ট করুন': 'Paste the hash',
    'এই ফাইলের SHA-256': 'SHA-256 of this file',
    'কপি': 'Copy',
    'মিলিয়ে দেখুন': 'Compare',
    'হিসাব করা হচ্ছে…': 'Calculating…',
    '✅ মিলেছে: ফাইলটা ঠিকমতো নেমেছে।': '✅ Match: the file downloaded correctly.',
    '❌ মেলেনি: ফাইলটা নষ্ট বা আলাদা হতে পারে।': '❌ No match: the file may be damaged or different.',
    'হ্যাশ মিলেছে': 'Hash matches',
    'হ্যাশ মেলেনি': 'Hash mismatch',
    'রেকর্ড থামান': 'Stop recording',
    'রেকর্ড হচ্ছে': 'Recording',
    'লাইভ রেকর্ড': 'Live recording',
    'ZIP-এর ভেতরের ফাইল': 'File from a ZIP',
    '🗜 ZIP-এর ভেতরের ফাইল বেছে নিন': '🗜 Choose files inside the ZIP',
    'ZIP-এর ভেতরের তালিকা আনা হচ্ছে…': 'Reading the ZIP contents…',
    'ফাইলের নাম খুঁজুন': 'Find a file name',
    'পাসওয়ার্ড দেওয়া বা অচেনা ধরনের ফাইল': 'Password protected or unsupported file',
    'বাছাই করা ফাইল নামান': 'Download selected files',
    'সার্ভার অংশ করে নামাতে দেয় না, তাই ভেতরের ফাইল আলাদা করে নামানো যাবে না': 'The server does not allow partial downloads, so single files cannot be taken out',
    'ZIP ফাইলটা পড়া গেল না': 'Could not read the ZIP file',
    'ফাইল যাচাই ব্যর্থ: ZIP-এর হিসাবের সাথে মেলে না': 'File check failed: it does not match the ZIP record',
    'সংযোগ কেটে গেছে': 'Connection lost',
    'হ্যাশটা ঠিক নয় (MD5, SHA-1, SHA-256 বা SHA-512 দিন)': 'Not a valid hash (use MD5, SHA-1, SHA-256 or SHA-512)',
    'অচেনা হ্যাশ ধরন': 'Unknown hash type',
    'ফাইলটা পাওয়া যায়নি': 'File not found',
    'ফোল্ডারের হ্যাশ হয় না, ভেতরের ফাইল আলাদা করে দেখুন': 'A folder has no hash, check the files inside one by one',
    'aria2c পাওয়া যায়নি, তাই টরেন্ট নামানো গেল না': 'aria2c was not found, so the torrent could not be downloaded',
    'ffmpeg পাওয়া যায়নি, তাই লাইভ রেকর্ড করা গেল না': 'ffmpeg was not found, so live recording is not possible',
    'লাইভ রেকর্ড শুরু করা গেল না': 'Could not start the live recording',
    'প্লেলিস্ট অনেক বড়': 'Playlist is too large',
    'লাইভ স্ট্রিম থেকে কিছু ধরা যায়নি': 'Nothing was captured from the live stream',
    'লাইভ স্ট্রিম পাওয়া যায়নি': 'Live stream not found',
    'সংযোগ কেটে যাওয়ায় রেকর্ড থেমেছে': 'Recording stopped because the connection dropped',
    'SmartDM ডাউনলোড': 'SmartDM download', 'SmartDM বন্ধ': 'Quit SmartDM', 'SmartDM বন্ধ হবে': 'SmartDM will quit',
    'SmartDM — ডাউনলোড চলছে': 'SmartDM — downloading', 'SmartDM — নতুন ডাউনলোড': 'SmartDM — new download',
    'কম্পিউটার চালু হলে SmartDM নিজে চালু হোক': 'Start SmartDM when the computer starts',
    'মিরর (ঐচ্ছিক)': 'Mirrors (optional)', 'https://… (খালি রাখলে সরাসরি)': 'https://… (leave empty for direct)', 'মিরর অন্য কারও সার্ভার। শুধু ভরসার ঠিকানা দিন।': 'A mirror is someone else\'s server. Only enter one you trust.',
    'FTP ডাউনলোড ব্যর্থ': 'FTP download failed', 'aria2c পাওয়া যায়নি, তাই FTP নামানো গেল না': 'aria2c was not found, so the FTP file could not be downloaded',
    'সার্টিফিকেট': 'Certificate', 'যাচাই বন্ধ রাখুন (ঝুঁকি আছে, ভরসার সাইট ছাড়া নয়)': 'Skip the check (risky, only for a site you trust)', 'ঐচ্ছিক, এক লাইনে একটা: Referer: https://…': 'Optional, one per line: Referer: https://…', 'সেট বাছুন': 'Choose a set',
    'নেটওয়ার্ক': 'Network', 'ব্রাউজার পরিচয়': 'Browser identity', 'নিজে থেকে (ডিফল্ট)': 'Automatic (default)', 'DNS সার্ভার': 'DNS server', 'খালি রাখলে কম্পিউটারেরটা (যেমন 1.1.1.1)': 'Empty uses the computer\'s (e.g. 1.1.1.1)', 'Header সেট': 'Header sets', '[নাম] লিখে নিচে Referer: https://…': '[name], then Referer: https://… below',
    'শেষ হলে নিচের স্ক্যানার দিয়ে ফাইল স্ক্যান': 'Scan finished files with the scanner below', 'স্ক্যানার প্রোগ্রাম বাছুন': 'Choose a scanner program', 'ফোন পিসি না পেলে: কম্পিউটারের ফায়ারওয়ালে SmartDM-কে ঢুকতে দিন।': 'If the phone cannot find the computer, allow SmartDM through the firewall.', 'অন্য প্রোগ্রাম থেকে ডাউনলোড পাঠানো চালু': 'Let other programs send downloads here', 'ঠিকানা': 'Address', 'গোপন কোড': 'Secret', 'আওয়াজ': 'Sound', 'ডাউনলোড শেষ হলে আওয়াজ': 'Play a sound when a download finishes', 'ফাইলের তারিখ': 'File date', 'সার্ভারের দেওয়া তারিখ রাখুন': 'Keep the date given by the server', 'Header বদলান': 'Change headers', 'এক লাইনে একটা। আগে যতটুকু নেমেছে তা থেকে চলবে।': 'One per line. Continues from what is already downloaded.',
    'পিয়ার খোঁজা হচ্ছে…': 'Looking for peers…', 'সিডার': 'seeds',
    'অগ্রগতি (কানেকশন অনুযায়ী)': 'Progress (per connection)', 'অজানা': 'Unknown', 'অন্ধকার (ডার্ক)': 'Dark',
    'অন্য স্ক্যানার': 'Other scanner', 'অন্যান্য': 'Other', 'অপেক্ষায়': 'Queued', 'অপেক্ষায়…': 'Waiting…',
    'অবস্থা': 'Status', 'অবস্থা / তথ্য': 'Status / info', 'অসম্পূর্ণ ফাইলটিও মুছে ফেলবেন?': 'Also delete the incomplete file?', 'ফাইলটিও কম্পিউটার থেকে স্থায়ীভাবে মুছে ফেলবেন?': 'Also permanently delete the file from this computer?', 'ফাইলটিও কম্পিউটার থেকে মুছে ফেলবেন? (Recycle Bin-এ যাবে)': 'Also delete the file from this computer? (it goes to the Recycle Bin)', 'ফাইলটা মোছা গেল না। অন্য কোনো প্রোগ্রামে খোলা থাকলে বন্ধ করে আবার চেষ্টা করুন।': 'Could not delete the file. If it is open in another program, close it and try again.',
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
    'থামান': 'Stop', 'ব্রাউজারে SmartDM যুক্ত করুন': 'Add SmartDM to your browser', 'মাত্র ৪টা ছোট ধাপ, একবারই করতে হবে। প্রতিটা ধাপের পাশের বোতাম চাপুন আর ছবির হলুদ দাগ দেওয়া জায়গাটা খুঁজুন।': 'Just 4 short steps, only once. Press the button in each step and look for the spot marked in yellow in the picture.', 'আগের SmartDM থাকলে সরান': 'Remove the old SmartDM first', 'এক্সটেনশন পাতায় পুরনো "SmartDM Integration"-এর': 'On the extensions page, press', 'চাপুন, তারপর নিচের ধাপগুলো করুন।': 'on the old "SmartDM Integration", then do the steps below.', 'এক্সটেনশন পাতা খুলুন': 'Open the extensions page', 'বোতাম চাপলে ব্রাউজারে এক্সটেনশন পাতা খুলবে। না খুললে ঠিকানার ঘরে': "The button opens the extensions page in your browser. If it doesn't open, type", 'লিখে Enter চাপুন (ঠিকানাটা কপি করা আছে, Ctrl+V (Mac-এ Cmd+V) দিলেই হবে)।': 'in the address bar and press Enter (it is already copied, just press Ctrl+V, or Cmd+V on a Mac).', 'Developer mode চালু করুন': 'Turn on Developer mode', 'পাতার ডান-উপরে': 'At the top right of the page, turn on the', 'সুইচটা চালু করুন।': 'switch.', 'পাতার বাঁ পাশে, একেবারে নিচে': 'On the left side of the page, at the very bottom, turn on the', 'করেছি ✓': 'Done ✓', 'Load unpacked চাপুন': 'Press Load unpacked', 'সুইচ চালু করলে উপরে': 'After the switch is on, a', 'বোতাম আসবে, সেটা চাপুন। একটা ফোল্ডার বাছাইয়ের জানালা খুলবে।': 'button appears at the top. Press it and a folder picker opens.', 'SmartDM-এর ফোল্ডার বাছুন': 'Choose the SmartDM folder', 'ফোল্ডার বাছাইয়ের জানালার উপরের ঠিকানার ঘরে ক্লিক করে': 'In the folder picker, click the address bar at the top and press', 'চাপুন, তারপর': 'then press', 'চাপুন। ফোল্ডারের ঠিকানা কপি করা আছে:': '. The folder address is already copied:', 'ঠিকানা আবার কপি': 'Copy address again', 'ফোল্ডারটা দেখুন': 'Show the folder', '‹ আগের ধাপ': '‹ Previous step', 'পরের ধাপ ›': 'Next step ›', 'এক্সটেনশন চালু হওয়ার অপেক্ষায়… হয়ে গেলে এখানে নিজে থেকে সবুজ হয়ে যাবে।': 'Waiting for the extension… this turns green by itself when it is done.', 'হয়ে গেছে! ব্রাউজারের সাথে SmartDM যুক্ত হয়েছে। এখন থেকে Chrome/Edge-এর ডাউনলোড আর ভিডিওর বাটন SmartDM-এ আসবে।': 'Done! SmartDM is connected to your browser. Chrome/Edge downloads and the video button now come to SmartDM.', 'কোনো ধাপে আটকে গেলে ছবির সাথে মিলিয়ে দেখুন।': 'If you get stuck, compare with the picture.', 'পরে করব': 'Later', 'SmartDM Integration চালু হয়েছে': 'SmartDM Integration is on', 'হয়ে গেছে': 'Done',  'মোটা দাগ (সাহসী)': 'Bold lines', 'নরম কাচ (Mac ধাঁচ)': 'Soft glass (Mac style)', 'ছোট করুন': 'Minimize', 'বড় করুন': 'Maximize', 'থিম বদলান': 'Change theme', 'আবার চালু': 'Resume', 'সার্ভার ত্রুটি': 'Server error', 'এখনই চালু': 'Start now', 'সাধারণ': 'General', 'এই লিংক আগে থেকেই তালিকায় আছে। তবুও নামাতে পারেন।': 'This link is already in the list. You can still download it.',
    'বাতিল ✕': 'Cancel ✕', 'যোগ করুন ⬇': 'Add ⬇', 'বাং': 'EN', 'রবি': 'Sun', 'সোম': 'Mon', 'মঙ্গল': 'Tue', 'বুধ': 'Wed', 'বৃহঃ': 'Thu', 'শুক্র': 'Fri', 'শনি': 'Sat',
    '(নাম নির্ধারণ হচ্ছে…)': '(resolving name…)', '✓ রিজিউম সাপোর্ট করে': '✓ Resume supported', 'লাইভ ট্রান্সফার গ্রাফ': 'Live transfer graph', 'ডাউনলোড ফাইলের তথ্য': 'Download file info', 'ডাউনলোড ফাইলের তথ্য — SmartDM': 'Download file info — SmartDM', 'এই লিংকের গতি': 'Speed of this link', 'নতুন ক্যাটাগরি': 'New category', 'নতুন ক্যাটাগরির নাম': 'New category name', 'যেমন: apk,obb (ঐচ্ছিক)': 'e.g. apk,obb (optional)', 'এই ক্যাটাগরি মুছুন': 'Delete this category', 'ব্রাউজ…': 'Browse…', 'বিবরণ': 'Description', 'ঐচ্ছিক: ফাইলটা কীসের, লিখে রাখুন': 'Optional: note what this file is', 'বড় করে লিখুন': 'Write a longer note', 'ডাউনলোড সেটিংস': 'Download settings', 'সর্বোচ্চ কানেকশন': 'Max connections', 'ডিফল্ট': 'Default', '১টা': '1', '২টা': '2', '৪টা': '4', '৮টা': '8', '১৬টা (সর্বোচ্চ)': '16 (max)', 'নিজে লিখুন…': 'Custom…', 'এই ক্যাটাগরির ফোল্ডার মনে রাখুন': 'Remember folder for this category', 'সাথে সাথে ডাউনলোড শুরু করুন': 'Start downloading immediately', 'ডাউনলোড শুরু': 'Start download', 'আরও অপশন ▾': 'More options ▾', 'কম অপশন ▴': 'Fewer options ▴', 'ফোল্ডার মনে রাখুন': 'Remember folder', 'সাথে সাথে শুরু করুন': 'Start immediately', 'আর দেখাবেন না': 'Don\'t show again', 'রিজিউম সুবিধা': 'Resume', 'ট্রান্সফার রেট': 'Transfer rate',
    'ডাউনলোডেড': 'Downloaded', 'বিস্তারিত': 'Details', 'লিমিট চালু': 'Limit on', 'এখনকার অবস্থা': 'Current status',
    // — আরও বাক্য —
    'কোথায় রাখা': 'Saved in',
    'ডাউনলোড শেষ হয়েছে': 'Download finished',
    'ইন্টারনেট সংযোগ নেই, নেট ফিরলে নিজে আবার চালু হবে': 'No internet connection. It will resume by itself when you are back online.',
    'আজকের ডেটা সীমা শেষ, কাল নিজে আবার চালু হবে': 'Today\'s data limit is used up. It will resume by itself tomorrow.',
    'প্রক্সি সংযোগ ব্যর্থ': 'Proxy connection failed',
    'প্রক্সি পাওয়া যায়নি': 'Proxy not found',
    'প্রক্সির সময় শেষ': 'The proxy timed out',
    'অবৈধ লিংক': 'Invalid link',
    'শুধু http/https লিংক চলবে': 'Only http/https links work',
    'লিংক দিন': 'Enter a link',
    'পাওয়া যায়নি': 'Not found',
    'yt-dlp চালু করা যায়নি': 'Could not start yt-dlp',
    'সময় শেষ, আবার চেষ্টা করুন': 'Timed out. Try again.',
    'সংযোগের সময় শেষ': 'Connection timed out',
    'অনুরোধ বাতিল': 'Request cancelled',
    'yt-dlp পাওয়া যায়নি (bin ফোল্ডারে yt-dlp.exe দিন)': 'yt-dlp not found (put yt-dlp.exe in the bin folder)',
    'ভিডিওর তথ্য পাওয়া যায়নি': 'Could not get the video details',
    'অডিও': 'Audio',
    'গান': 'Music',
    'সেরা': 'Best',
    'ভিডিওর তথ্য পড়া যায়নি': 'Could not read the video details',
    'প্লেলিস্ট পড়া যায়নি': 'Could not read the playlist',
    'সাইটটা ব্রাউজার যাচাই (Cloudflare) চাইছে, তাই SmartDM সরাসরি নামাতে পারল না': 'The site asks for a browser check (Cloudflare), so SmartDM could not download it directly',
    'সার্ভার resume সাপোর্ট করছে না': 'The server does not support resume',
    'সার্ভারের ফাইল বদলে গেছে, "আবার ডাউনলোড" করুন': 'The file on the server has changed. Use "Download again".',
    'ডাউনলোড ব্যর্থ': 'Download failed',
    'ভিডিও ডাউনলোড ব্যর্থ': 'Video download failed',
    'সাইট ফাইলের বদলে একটা ওয়েব পাতা দিল (লগইন বা যাচাই পাতা)': 'The site returned a web page instead of the file (a login or check page)',
    'আজকের ডেটা সীমা শেষ': 'Today\'s data limit is used up',
    'ডাউনলোড থামানো হয়েছে, কাল নিজে আবার চালু হবে। সীমা বদলাতে SmartDM-এ "ডেটার হিসাব" খুলুন।': 'Downloads are stopped and resume by themselves tomorrow. To change the limit, open "Data usage" in SmartDM.',
    'বাংলা': 'Bangla',
    'ইংরেজি': 'English',
    'এই ভিডিওর পুরো প্লেলিস্ট দেখুন': 'See this video\'s whole playlist',
    'MP3 (গান)': 'MP3 (music)',
    'প্লেলিস্টের ভিডিওর তালিকা আনা হচ্ছে…': 'Getting the list of videos in the playlist…',
    'প্লেলিস্ট': 'Playlist',
    'সব ভিডিওর মান': 'Quality for all videos',
    'কিউতে রাখুন (শিডিউলারের সময়ে শুরু হবে, যেমন রাতে)': 'Put in queue (starts at the scheduler\'s time, e.g. at night)',
    'ডেটার হিসাব ও দৈনিক সীমা': 'Data usage and daily limit',
    'একই Wi-Fi-র ফোন বা পিসির সাথে ফাইল দেওয়া-নেওয়া': 'Exchange files with a phone or PC on the same Wi-Fi',
    'পাঠান / নিন': 'Send / Receive',
    '← ডাউনলোড তালিকা': '← Download list', 'সব ফাইল এসে গেছে। সংযোগ বন্ধ।': 'All files received. Disconnected.', 'আবার ফাইল নিতে চাইলে চাপুন। লিংক নেওয়া চালুই আছে।': 'Press to receive files again. Receiving links stays on.', 'আবার নিন': 'Receive again', 'ফাইল নেওয়া বন্ধ': 'File receiving is off', 'অন্য যন্ত্রে সংযোগ বন্ধ হয়ে গেছে। সেখানে "আবার নিন" চাপতে বলুন।': 'The other device has disconnected. Ask them to press "Receive again".',
    'একই Wi-Fi বা হটস্পটে থাকা ফোন আর পিসির মধ্যে ফাইল দেওয়া-নেওয়া। ইন্টারনেট বা MB লাগে না।': 'Move files between phones and PCs on the same Wi-Fi or hotspot. No internet or mobile data needed.',
    'নিন': 'Receive',
    'SmartDM ফাইল': 'SmartDM files',
    'ফোনের SmartDM-এ "পিসিকে ডকুমেন্ট দেখার অনুমতি দিন" চেপে অনুমতি চালু করুন, তারপর "আবার দেখুন" চাপুন।': 'In SmartDM on the phone press "Let the PC see documents" and turn it on, then press "Refresh".',
    '.apks ফাইল ফোনে বসাতে SAI-এর মতো অ্যাপ লাগে।': 'Installing an .apks file on a phone needs an app such as SAI.',
    'ফোনের ছবি, ভিডিও, গান, অ্যাপ আর ডকুমেন্ট এখান থেকেই দেখুন আর নামান। নেওয়া শেষ হলে সংযোগ নিজে বন্ধ হয়।': 'See and download the phone\'s photos, videos, music, apps and documents from here. The connection closes once a download finishes.',
    'ফাইল পাঠান': 'Send files',
    'সংযোগ কাটুন': 'Disconnect',
    'অ্যাপ': 'Apps',
    'আবার দেখুন': 'Refresh',
    'ফোন কানেক্ট করতে চায়': 'A phone wants to connect',
    'Accept করলে এই পিসি থেকে ফোনের ছবি, ভিডিও, গান, অ্যাপ ও ডকুমেন্ট দেখা ও নামানো যাবে, আর ফোন এখানে ফাইল পাঠাতে পারবে। দেওয়া-নেওয়া শেষ হলে সংযোগ নিজে বন্ধ হবে। নিজের ফোন না হলে Refuse করুন।': 'If you accept, this PC can see and download the phone\'s photos, videos, music, apps and documents, and the phone can send files here. The connection closes by itself once a transfer finishes. If it is not your phone, press Refuse.',
    'আনা হচ্ছে…': 'Loading…',
    'ফোন থেকে তালিকা আসেনি। ফোনে SmartDM খোলা রেখে "আবার দেখুন" চাপুন।': 'The phone did not send the list. Keep SmartDM open on the phone and press "Refresh".',
    'ফোনে অনুমতি দেওয়া হয়নি। ফোনে অনুমতি দিয়ে "আবার দেখুন" চাপুন।': 'Permission was not given on the phone. Allow it there and press "Refresh".',
    'এখানে কিছু নেই।': 'Nothing here.',
    'আরও দেখুন': 'Show more',
    'পাঠান': 'Send',
    'নেওয়া চালু রাখুন': 'Keep receiving on',
    'ফোনের SmartDM-এ নিচের "শেয়ার" ট্যাব → "পাঠান" → ফাইল বাছুন → "QR স্ক্যান করে যুক্ত করুন"। স্ক্যান না হলে ঠিকানা আর কোড লিখুন:': 'On your phone open the "Share" tab in SmartDM → "Send" → pick files → "Scan the QR to link". If it will not scan, type the address and code:',
    'ফাইল বাছুন': 'Choose files',
    'বাছা বাদ দিন': 'Clear',
    'যে ফোন বা পিসিতে পাঠাবেন সেখানে "নিন" চালু করুন। তারপর খুঁজুন চেপে বাছুন, অথবা ঠিকানা লিখুন, আর সেখানে দেখানো কোড দিন।': 'Turn on "Receive" on the other phone or PC. Then press find and pick it, or type its address, and enter the code it shows.',
    'কাছের যন্ত্র খুঁজুন': 'Find nearby devices',
    'ঠিকানা': 'Address',
    '✖ হয়নি': '✖ failed',
    'অপেক্ষায়': 'Waiting',
    'ফাইল জমা হবে:': 'Files are saved to:',
    'খোঁজা হচ্ছে…': 'Searching…',
    'কিছু পাওয়া যায়নি, ঠিকানা লিখুন': 'Nothing found, type the address',
    'কোড মেলেনি। অন্য যন্ত্রে দেখানো কোডটা দিন।': 'The code did not match. Use the code shown on the other device.',
    'যন্ত্রটা পাওয়া যায়নি। দুটো একই Wi-Fi-তে আছে কিনা আর সেখানে "নিন" চালু কিনা দেখুন।': 'Could not reach the device. Check that both are on the same Wi-Fi and "Receive" is on there.',
    'ফাইল বা ফোল্ডার টেনে এনে এখানে ছাড়ুন': 'Drag files or folders and drop them here',
    'ফোল্ডার বাছুন': 'Choose folder',
    'আগের যন্ত্র (এক বা একাধিকে টিক দিন; টিক দিলে নিচের ঠিকানা-কোড লাগে না)': 'Earlier devices (tick one or more; a ticked device needs no address or code below)',
    'মেসেজ, লিংক বা নম্বর লিখুন': 'Type a message, link or number',
    'লেখা পাঠান': 'Send text',
    'আগের দেওয়া-নেওয়া': 'History',
    'ভুলে যান': 'Forget',
    'কপি হয়েছে': 'Copied',
    'সব': 'All',
    'একবারে ২০০০টা ফাইল যায়; বাকিগুলো পরের বারে পাঠান।': 'One send takes up to 2000 files; send the rest next time.',
    'অন্য যন্ত্রের SmartDM পুরনো, তাই ফোল্ডার ছাড়া শুধু ফাইলগুলো গেছে।': 'SmartDM on the other device is old, so only the files went, without folders.',
    'আগে ফাইল বাছুন।': 'Choose files first.',
    'অন্য যন্ত্রের SmartDM পুরনো। সেটা আপডেট করুন।': 'SmartDM on the other device is old. Update it.',
    'কিছু ফাইল যায়নি। আবার পাঠান চাপুন।': 'Some files did not go. Press Send again.',
    'আগের পাঠানো এখনো চলছে।': 'The previous send is still running.',
    'পাঠানো বাতিল করুন': 'Cancel sending',
    'বাতিল করা হয়েছে': 'Cancelled',
    'কিছু ফাইল হয়নি': 'Some files failed',
    'সব ফাইল এসে গেছে': 'All files received',
    'সব ফাইল গেছে': 'All files sent',
    'ফাইল নেওয়া হচ্ছে': 'Receiving files',
    'ফাইল পাঠানো হচ্ছে': 'Sending files',
    'এসেছে': 'Received',
    'গেছে': 'Sent',
    'ফাইল': 'Files',
    'সময় লেগেছে': 'Took',
    'গড় গতি': 'Average speed',
    'গতি': 'Speed',
    'বাকি সময়': 'Time left',
    'সেভ হচ্ছে…': 'Saving…',
    'পাঠানো বাতিল করা হয়েছে।': 'Sending cancelled.',
    'ফোন থেকে লিংক': 'Links from phone',
    'ফোনে Share করা লিংক এই পিসিতে নামান': 'Download links shared on your phone on this PC',
    'আজ নামানো': 'Downloaded today',
    'এই মাসে': 'This month',
    'আজকের সীমা': 'Today\'s limit',
    'নেই': 'None',
    'সীমা নেই': 'No limit',
    'আজ': 'Today',
    'মোবাইল হটস্পট বা কম MB-এর প্যাকেজে চালালে দিনের একটা সীমা দিন। সীমা শেষ হলে সব ডাউনলোড থেমে যাবে, পরের দিন নিজে আবার চালু হবে।': 'On a mobile hotspot or a small data package, set a daily limit. When it is used up all downloads stop, and they resume by themselves the next day.',
    'দৈনিক সীমা (MB)': 'Daily limit (MB)',
    'ফোন থেকে লিংক নিন': 'Get links from your phone',
    'ফোনে Facebook, YouTube বা যেকোনো অ্যাপ থেকে Share চেপে SmartDM বাছুন, তারপর "পিসিতে পাঠান" চাপুন। ফাইলটা এই পিসিতে নামবে। ফোন আর পিসি একই Wi-Fi-তে থাকতে হবে।': 'On your phone, press Share in Facebook, YouTube or any app, choose SmartDM, then press "Send to PC". The file downloads on this PC. The phone and the PC must be on the same Wi-Fi.',
    'চালু রাখুন': 'Keep on',
    'ফোনের SmartDM-এ Settings → PC → "QR স্ক্যান করে যুক্ত করুন" চাপুন। স্ক্যান না হলে "ঠিকানা আর কোড লিখে যুক্ত করুন" চেপে নিচেরটা লিখুন (একাধিক ঠিকানা থাকলে একটা একটা করে):': 'In SmartDM on your phone go to Settings → PC → "Scan the QR to link". If it will not scan, press "Link with address and code" and type these (if there are several addresses, try one at a time):',
    'পিসির ঠিকানা': 'PC address',
    'কোড': 'Code',
    'নতুন কোড (আগের ফোনগুলো আর পাঠাতে পারবে না)': 'New code (phones added before can no longer send)',
    'ফোন পিসি না পেলে: Windows Security → Firewall & network protection → Allow an app through firewall-এ SmartDM-এর Private আর Public দুটো ঘরেই টিক আছে কিনা দেখুন।': 'If the phone cannot find the PC: in Windows Security → Firewall & network protection → Allow an app through firewall, check that both Private and Public are ticked for SmartDM.',
    'চালু আছে': 'On',
    'চালু হয়নি': 'Could not start',
    'বন্ধ আছে': 'Off',
    'এই পিসি কোনো Wi-Fi বা LAN-এ যুক্ত নেই।': 'This PC is not connected to any Wi-Fi or LAN.',
    'এই লিংক আগে থেকেই তালিকায় আছে। তবুও নামাতে পারেন।': 'This link is already in the list. You can still download it.',
    'শেষ হলে জানালা': 'Finish window',
    'ডাউনলোড শেষ হলে "ফাইল খুলুন / ফোল্ডার খুলুন" জানালা দেখাবে': 'Show an "Open file / Open folder" window when a download finishes',
    'ডাউনলোড সম্পন্ন': 'Download complete',
    'ভাইরাস পাওয়া গেছে': 'Virus found',
    'Windows Defender ব্যবস্থা নিয়েছে': 'Windows Defender has taken action',
    'সাইট ভার্সন জানায়নি': 'The site did not report a version',
    'পুরোটা নামেনি': 'The download is incomplete',
    'কিউ চালু করুন': 'Start queue',
    'জানালা বন্ধ করুন (ডাউনলোড চলতে থাকবে)': 'Close window (the download keeps going)',
    'অপেক্ষা': 'Waiting',
    'ব্রাউজার ইন্টিগ্রেশন চালু নেই — চালু করলে Chrome/Edge-এর ডাউনলোড নিজে থেকে SmartDM-এ আসবে।': 'Browser integration is off. Turn it on and Chrome/Edge downloads come to SmartDM by themselves.',
    'নতুন ভার্সন নামানো হচ্ছে…': 'Downloading the new version…',
    'অ্যাপের ভেতরে নামানো গেল না, ব্রাউজারে নামানো শুরু হয়েছে।': 'Could not download inside the app, so the download started in the browser.',
    'নামানো শেষ। ইনস্টলার খুলছে, SmartDM বন্ধ হয়ে নতুন ভার্সন বসবে।': 'Download finished. The installer is opening; SmartDM will close and the new version will be installed.',
    'ডাউনলোড শেষ': 'Download finished',
    'চেহারা': 'Appearance', 'ব্রাউজার ও জানালা': 'Browser and windows', 'নিরাপত্তা': 'Security',
    'রিজিউম হবে': 'Resumable',
    'শুরু': 'Start',
    'বন্ধ': 'Close',
    'ধাপ ১': 'Step 1',
    'ধাপে ধাপে': 'Step by step',
  };
  // পুরো বাক্য মিললে তবেই অনুবাদ হয়; বাক্যের ভেতরের শব্দ আলাদা করে বদলানো হয় না, তাই বাংলা-ইংরেজি মিশে যায় না।
  const BN = /[\u0980-\u09FF]/;
  const DIG = '০১২৩৪৫৬৭৮৯';
  const num = (x) => String(x).replace(/[০-৯]/g, (c) => DIG.indexOf(c));
  const s1 = (n, one, many) => `${num(n)} ${+num(n) === 1 ? one : many}`;
  const AFTER = { 'SmartDM বন্ধ হবে': 'SmartDM will quit', 'কম্পিউটার স্লিপে যাবে': 'the computer will sleep', 'কম্পিউটার বন্ধ হবে': 'the computer will shut down' };
  const LANGS = { 'বাংলা': 'Bangla', 'ইংরেজি': 'English' };
  // বদলে যায় এমন অংশ (সংখ্যা, ফাইলের নাম, ভার্সন) থাকা বাক্য
  const P = [
    [/^ডিফল্ট \((\d+)\)$/, (m) => `Default (${m[1]})`],
    [/^ডিস্কে খালি: ([^()]+?)(?: \(([A-Z]): ড্রাইভ\))?$/, (m) => 'Free disk space: ' + m[1] + (m[2] ? ` on drive ${m[2]}:` : '')],
    [/^(\d+)টা ফাইল কিউতে( — চলছে)?$/, (m) => s1(m[1], 'file', 'files') + ' in queue' + (m[2] ? ' — running' : '')],
    [/^নতুন ভার্সন নামানো হচ্ছে… (\d+)%$/, (m) => `Downloading the new version… ${m[1]}%`],
    [/^আপনার SmartDM ([\d.]+) সর্বশেষ ভার্সন।$/, (m) => `Your SmartDM ${m[1]} is the latest version.`],
    [/^SmartDM-এর নতুন ভার্সন (\S+) এসেছে।$/, (m) => `SmartDM ${m[1]} is available.`],
    [/^ব্রাউজারে SmartDM এক্সটেনশনের পুরনো ভার্সন \((.+?)\) চলছে, তাই ভিডিওর বাটন ঠিকমতো কাজ করবে না। নতুনটা (.+?)।$/, (m) => `The browser is running an old SmartDM extension (${num(m[1])}), so the video button will not work properly. The new version is ${m[2]}.`],
    [/^(\d+)টা যোগ হয়েছে, (\d+)টা হয়নি$/, (m) => `${m[1]} added, ${m[2]} failed`],
    [/^(\d+) সেকেন্ড পর (.+?)।$/, (m) => (AFTER[m[2]] ? `In ${s1(m[1], 'second', 'seconds')} ${AFTER[m[2]]}.` : null)],
    [/^(\d+)টা বাছাই$/, (m) => `${m[1]} selected`],
    [/^রেকর্ড হচ্ছে (\d[\d:]*)$/, (m) => `Recording ${m[1]}`],
    [/^টরেন্ট • (\d+) কানেকশন • (\d+) সিডার$/, (m) => `Torrent • ${s1(m[1], 'connection', 'connections')} • ${s1(m[2], 'seed', 'seeds')}`],
    [/^(\d+)টা বাছাই • (.+)$/, (m) => `${m[1]} selected • ${m[2]}`],
    [/^টরেন্ট ডাউনলোড ব্যর্থ \(কোড (\d+)\)$/, (m) => `Torrent download failed (code ${m[1]})`],
    [/^FTP ডাউনলোড ব্যর্থ \(কোড (\d+)\)$/, (m) => `FTP download failed (code ${m[1]})`],
    [/^(\d+) কানেকশন$/, (m) => s1(m[1], 'connection', 'connections')],
    [/^(\d+) কানেকশন চালু$/, (m) => s1(m[1], 'active connection', 'active connections')],
    [/^(\d+) সেকেন্ড$/, (m) => `${m[1]} sec`],
    [/^আজ (—|[\d.]+ [KMGT]?B)$/, (m) => `Today ${m[1]}`],
    [/^এই মাসে ([\d.]+ [KMGT]?B)$/, (m) => `This month ${m[1]}`],
    [/^সীমা ([\d.]+ [KMGT]?B)$/, (m) => `Limit ${m[1]}`],
    [/^([\d.]+ [KMGT]?B) \(শেষ\)$/, (m) => `${m[1]} (used up)`],
    [/^([\d,]+) বাইট$/, (m) => `${m[1]} bytes`],
    [/^(\d+)টা বাছা$/, (m) => `${m[1]} selected`],
    [/^(\d+)টা ফাইল মোছা গেল না। অন্য কোনো প্রোগ্রামে খোলা থাকলে বন্ধ করে আবার চেষ্টা করুন।$/, (m) => `${s1(m[1], 'file', 'files')} could not be deleted. Close any program that has them open and try again.`],
    [/^(\d+)টা ডাউনলোড তালিকা থেকে সরাবেন\?$/, (m) => `Remove ${s1(m[1], 'download', 'downloads')} from the list?`],
    [/^সম্পন্ন (\d+)টা তালিকা থেকে সরাবেন\? ফাইলগুলো কম্পিউটারে থাকবে।$/, (m) => `Remove ${s1(m[1], 'finished download', 'finished downloads')} from the list? The files stay on the computer.`],
    [/^(\d+)টা ভিডিও$/, (m) => s1(m[1], 'video', 'videos')],
    [/^(\d+)টা ভিডিও \(মোট (\d+)টার প্রথম (\d+)টা\)$/, (m) => `${s1(m[1], 'video', 'videos')} (first ${m[3]} of ${m[2]})`],
    [/^\(মোট (\d+)টার প্রথম (\d+)টা\)$/, (m) => `(first ${m[2]} of ${m[1]})`],
    [/^সব (\d+)টা নামান ⬇$/, (m) => `Download all ${m[1]} ⬇`],
    [/^সাবটাইটেলও নামান \((.+?), আলাদা \.srt ফাইল\)$/, (m) => `Also download subtitles (${m[1].split(' ও ').map((l) => LANGS[l] || l).join(' and ')}, separate .srt file)`],
    [/^ধাপ ([০-৯\d]+): (.+)$/, (m) => { const t = one(m[2]); return t == null ? null : `Step ${num(m[1])}: ${t}`; }],
    [/^এর আগে আরও (\d+)টা ডাউনলোড শেষ হয়েছে, সেগুলো মূল তালিকায় আছে।$/, (m) => `${s1(m[1], 'other download', 'other downloads')} finished earlier; you can find ${+m[1] === 1 ? 'it' : 'them'} in the main list.`],
    [/^সাইট লগইন বা অনুমতি চাইছে \(HTTP (\d+)\); ব্রাউজারের ডাউনলোড বোতাম থেকে আবার চেষ্টা করুন$/, (m) => `The site asks for a login or permission (HTTP ${m[1]}). Try again from the download button in your browser.`],
    [/^নতুন লিংকের ফাইল সাইজ \((\d+)\) আগের \((\d+)\) সাথে মেলে না$/, (m) => `The file size at the new link (${m[1]}) does not match the old one (${m[2]})`],
    [/^পোর্ট (\d+) অন্য প্রোগ্রাম ব্যবহার করছে$/, (m) => `Port ${m[1]} is being used by another program`],
    [/^সম্পন্ন — (.*)$/, (m) => `Completed — ${m[1]}`],
    [/^(\d+)টা চলছে$/, (m) => `${m[1]} running`],
    [/^(\d+)টা ডাউনলোডের ব্যাকআপ রাখা হয়েছে$/, (m) => `Backed up ${s1(m[1], 'download', 'downloads')}`],
    [/^(\d+)টা ডাউনলোড আর সেটিংস ফিরেছে$/, (m) => `Restored ${s1(m[1], 'download', 'downloads')} and the settings`],
    [/^([\d.]+%) — SmartDM — (.+)$/, (m) => { const t = one(m[2]); return `${m[1]} — SmartDM — ${t == null ? m[2] : t}`; }],
    [/^SmartDM — (.+)$/, (m) => { const t = one(m[1]); return t == null ? null : `SmartDM — ${t}`; }],
  ];
  // একটা পুরো বাক্য/অংশ; অনুবাদ জানা না থাকলে null
  function one(s) {
    if (!BN.test(s)) return s;
    if (D[s] != null) return D[s];
    for (const [re, f] of P) { const m = re.exec(s); if (m) { const r = f(m); if (r != null) return r; } }
    if (s.includes(' • ')) { const parts = s.split(' • ').map(one); return parts.every((x) => x != null) ? parts.join(' • ') : null; }
    const lv = /^([^:\n]+): (.+)$/.exec(s); // "নাম: মান"
    if (lv && D[lv[1]] != null) { const v = one(lv[2]); return `${D[lv[1]]}: ${v == null ? lv[2] : v}`; }
    // সামনে-পিছনের চিহ্ন (⚠, …, ✕, :) বাদ দিয়ে আবার খোঁজা; আগে শুধু সামনের, তারপর দুই পাশের
    const p = /^([^\u0980-\u09FFA-Za-z0-9“"(]*)([\s\S]*?)([\s:…⬇✕✔▴▾।.!?→—-]*)$/.exec(s);
    if (p) {
      if (p[1] && p[2]) { const r = one(p[2] + p[3]); if (r != null) return p[1] + r; }
      if (p[3] && p[2] && p[2] !== s) { const r = one(p[2]); if (r != null) return p[1] + r + p[3].replace('।', '.'); }
    }
    return null;
  }
  const cache = new Map();
  const api = { lang: 'bn' };

  function tr(s) {
    if (!s || !BN.test(s)) return s;
    if (cache.has(s)) return cache.get(s);
    const m = s.match(/^(\s*)([\s\S]*?)(\s*)$/);
    const r = one(m[2]);
    const out = r == null ? s : m[1] + r + m[3];
    if (cache.size > 2000) cache.clear();
    cache.set(s, out); return out;
  }
  api.tr = tr;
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
  if (!page) { module.exports = api; return; }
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
  if (typeof window !== 'undefined') window.SDMTheme = {
    names: ['dark', 'light', 'brutal', 'mac'],
    norm: (t) => (['dark', 'light', 'brutal', 'mac'].includes(t) ? t : 'dark'),
    apply(t) {
      t = this.norm(t); const b = document.body; if (!b) return t;
      ALL.forEach((c) => b.classList.remove(c));
      if (t === 'dark') b.classList.add('dark'); else if (t === 'light') b.classList.add('lite'); else if (t === 'brutal') b.classList.add('t-brutal'); else if (t === 'mac') b.classList.add('t-mac');
      return t;
    },
  };
})();
