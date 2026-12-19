# SmartDM for Android

IDM-এর মতো Android ডাউনলোড ম্যানেজার।

- মাল্টি-কানেকশন (১–১৬) ডাউনলোড, ডায়নামিক সেগমেন্টেশন, Pause/Resume (অ্যাপ বন্ধ হলেও)
- Facebook, Instagram, TikTok, YouTube-সহ হাজারখানেক সাইটের **পাবলিক** ভিডিও (yt-dlp + ffmpeg); লগইন বা DRM পার হয় না
- যেকোনো অ্যাপের Share থেকে SmartDM-এ পাঠানো, কপি করা লিংক ধরা, ভেতরের ব্রাউজার
- কিউ, একসাথে কয়টা চলবে, স্পিড লিমিট, শুধু Wi-Fi, শেষ হলে নোটিফিকেশন/ফাইল খোলা
- ডার্ক ও লাইট মোড, বাংলা ও English
- ফাইল থাকে `Download/SmartDM` ফোল্ডারে

## Build

GitHub Actions (`.github/workflows/android.yml`) প্রতিবার `android/` বদলালে APK বানায় আর ইমুলেটরে চালিয়ে
স্ক্রিনশট ও ডাউনলোড পরীক্ষা করে। `v*` tag দিয়ে Release প্রকাশ করলে `SmartDM-Android.apk` (৬৪-বিট) আর
`SmartDM-Android-32bit.apk` Release-এ যোগ হয়। versionCode = Actions run নম্বর, তাই নতুনটা পুরনোটার ওপর বসে।

নিজের কম্পিউটারে: `cd android && ./gradlew assembleRelease` (Android SDK লাগবে)।

### সাইনিং key
`SMARTDM_KEYSTORE_B64` (keystore ফাইলের base64) আর `SMARTDM_KEYSTORE_PASSWORD` নামে দুটো repository secret
থাকলে Release APK সেই স্থায়ী key দিয়ে সাইন হয় (alias `smartdm`)। না থাকলে অস্থায়ী debug key দিয়ে সাইন হয়,
তখন পরের বিল্ড আগেরটার ওপর আপডেট হিসেবে বসবে না।
