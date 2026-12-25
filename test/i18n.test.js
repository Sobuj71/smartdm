// ভাষা: ইংরেজি বাছলে পুরো লেখা ইংরেজি, বাংলা বাছলে পুরো বাংলা — মাঝামাঝি মিশ্রণ নয়।
'use strict';
const fs = require('fs'), path = require('path'), assert = require('assert');
const I = require('../src/i18n.js');
const SRC = path.join(__dirname, '..', 'src');
const BN = /[\u0980-\u09FF]/;
const bad = [];
const check = (s, from) => { s = s.trim(); if (!BN.test(s)) return; const t = I.tr(s).replace('বাংলা / English', 'x'); if (BN.test(t)) bad.push(`${from}: ${s} => ${t}`); };

// জানালাগুলোর HTML-এ যত বাংলা লেখা আছে
for (const f of fs.readdirSync(SRC).filter((x) => x.endsWith('.html'))) {
  const s = fs.readFileSync(path.join(SRC, f), 'utf8').replace(/<!--[\s\S]*?-->/g, '').replace(/<style[\s\S]*?<\/style>/g, '');
  for (const m of s.matchAll(/>([^<>]+)</g)) check(m[1].replace(/&quot;/g, '"'), f);
  for (const m of s.matchAll(/(?:title|placeholder|aria-label)="([^"]*)"/g)) check(m[1], f);
}
// কোড থেকে বানানো লেখা (যেমনটা পর্দায় দাঁড়ায়)
[
  'চলছে: 2 / 5 • মোট স্পিড: 1.20 MB/s', 'প্রস্তুত • চলছে: 2 • অপেক্ষায়: 0 • স্পিড লিমিট: সীমাহীন • মোট স্পিড: 0 B/s',
  '8 কানেকশন', '8 কানেকশন চালু', '45.0% • 8 কানেকশন', '10.0% • বিরতি', '0.0% • কিউতে', '12 সেকেন্ড', 'খালি: 12.00 GB',
  'ডিস্কে খালি: 12.00 GB (D: ড্রাইভ)', 'ডিফল্ট (8)', '1,048,576 বাইট', 'ধাপ ২: Developer mode চালু করুন', '3টা ফাইল কিউতে — চলছে',
  '2টা যোগ হয়েছে, 1টা হয়নি', '4টা বাছাই', 'আজ 5.00 MB', 'আজ —', 'এই মাসে 1.00 GB • সীমা 2.00 GB', '1.00 GB (শেষ)',
  '12টা ভিডিও', '(মোট 300টার প্রথম 200টা)', 'সব 12টা নামান ⬇', 'সাবটাইটেলও নামান (বাংলা ও ইংরেজি, আলাদা .srt ফাইল)',
  '29 সেকেন্ড পর কম্পিউটার বন্ধ হবে।', 'SmartDM-এর নতুন ভার্সন 1.1.80 এসেছে।', 'নতুন ভার্সন নামানো হচ্ছে… 42%',
  'আপনার SmartDM 1.1.80 সর্বশেষ ভার্সন।', 'ব্রাউজারে SmartDM এক্সটেনশনের পুরনো ভার্সন (১.০) চলছে, তাই ভিডিওর বাটন ঠিকমতো কাজ করবে না। নতুনটা 1.1.9।',
  '🌐 ব্রাউজার ইন্টিগ্রেশন চালু নেই — চালু করলে Chrome/Edge-এর ডাউনলোড নিজে থেকে SmartDM-এ আসবে।',
  'এর আগে আরও 2টা ডাউনলোড শেষ হয়েছে, সেগুলো মূল তালিকায় আছে।', 'ডাউনলোড ব্যর্থ: socket hang up', 'সার্ভার ত্রুটি: HTTP 500',
  'প্রক্সি পাওয়া যায়নি: getaddrinfo ENOTFOUND', 'সাইট লগইন বা অনুমতি চাইছে (HTTP 403); ব্রাউজারের ডাউনলোড বোতাম থেকে আবার চেষ্টা করুন',
  'নতুন লিংকের ফাইল সাইজ (10) আগের (20) সাথে মেলে না', 'পোর্ট 6801 অন্য প্রোগ্রাম ব্যবহার করছে', 'ভিডিও ডাউনলোড: yt-dlp পাওয়া গেছে ✔',
  'SmartDM — ডাউনলোড শেষ', 'SmartDM — নতুন ডাউনলোড', 'এখনকার সীমা: 512 KB/s', 'সম্পন্ন — C:\\Users\\a\\Downloads',
  // ট্রে আর নোটিফিকেশন
  'খুলুন', 'কিউ চালু করুন', 'কিউ থামান', 'আপডেট দেখুন', 'বন্ধ করুন', 'ডাউনলোড সম্পন্ন', '⚠ ভাইরাস পাওয়া গেছে', 'Windows Defender ব্যবস্থা নিয়েছে',
  'আজকের ডেটা সীমা শেষ',
  'রেকর্ড হচ্ছে 00:01:05', 'টরেন্ট • 3 কানেকশন', '2টা বাছাই • 1.0 MB', 'টরেন্ট ডাউনলোড ব্যর্থ (কোড 1)', 'টরেন্ট ডাউনলোড ব্যর্থ: no peers',
].forEach((s) => check(s, 'runtime'));
// বাকি সব স্ক্রিপ্টে থাকা পুরো বাক্য (দাঁড়ি দিয়ে শেষ হওয়া লেখা, ভুল-বার্তা)
for (const f of ['engine.js', 'zip.js', 'hash.js', 'torrent.js', 'live.js', 'addextras.js', 'chromium-net.js', 'extras.js', 'extras-main.js', 'renderer.js', 'popup.js', 'add.js', 'addform.js']) {
  const s = fs.readFileSync(path.join(SRC, f), 'utf8');
  for (const m of s.matchAll(/(?:new Error\(|textContent = |T\()'([^'\n]*)'\)?/g)) if (!/[:(]\s*$/.test(m[1])) check(m[1], f);
}

assert.deepStrictEqual(bad, [], 'ইংরেজি মোডে বাংলা থেকে গেছে');
// অজানা লেখা আধা-অনুবাদ হয় না, যেমন আছে তেমন থাকে
assert.strictEqual(I.tr('আমার ছবি শেষ না হওয়া ভিডিও.mp4'), 'আমার ছবি শেষ না হওয়া ভিডিও.mp4');
assert.strictEqual(I.tr('বন্ধ'), 'Close');
assert.strictEqual(I.t('বন্ধ'), 'বন্ধ'); // বাংলা মোডে কিছু বদলায় না
console.log('i18n ok');
