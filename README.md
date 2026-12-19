# SmartDM

IDM-এর মতো Windows ডাউনলোড ম্যানেজার (Electron) + Chrome এক্সটেনশন।

- মাল্টি-সেগমেন্ট দ্রুত ডাউনলোড, Pause/Resume, শিডিউল
- ব্রাউজার থেকে অটো ধরা, yt-dlp দিয়ে ভিডিও ডাউনলোড

## চালানো
    npm install
    npm test          # ইঞ্জিন টেস্ট
    npm start
    npm run dist      # Windows build (dist/win-unpacked)

ভিডিওর জন্য `bin/yt-dlp.exe` রাখুন (https://github.com/yt-dlp/yt-dlp/releases)।
Chrome এক্সটেনশন: `extension/` ফোল্ডার Load unpacked করুন।

## ওয়েব ভার্সন
`web/` ফোল্ডারে Cloudflare Workers-এ চলার মতো ওয়েবসাইট আছে। দেখুন web/README.md
