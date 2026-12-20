#!/usr/bin/env bash
# ইমুলেটরে SmartDM চালিয়ে স্ক্রিনশট নেয় আর আসল ডাউনলোড পরীক্ষা করে।
APK="$1"; OUT="${2:-screens}"
PKG=com.mohammadia.smartdm
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "$*" | tee -a "$REPORT"; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1"; }
start_main() { adb shell am start -W -n $PKG/.MainActivity "$@" > /dev/null; }
share() { adb shell am start -W -n $PKG/.AddActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'$1'" "${@:2}" > /dev/null; }
wait_log() {   # wait_log <pattern> <seconds>
  for i in $(seq 1 "$2"); do adb logcat -d -s SmartDM:* | grep -q -E "$1" && return 0; sleep 1; done; return 1
}

adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell input keyevent 82
adb install -r -g "$APK" || { log "INSTALL FAILED"; exit 1; }
adb logcat -c
FAIL=0

# ১. প্রথমবার খোলা (ডার্ক, বাংলা)
start_main --es test_theme dark --es test_lang bn --ei tab 0
shot 01-downloads-empty-dark 20

# ২. আসল ফাইল ডাউনলোড: মাঝপথে থামিয়ে আবার চালু, তারপর SHA-256 মেলানো
# ছোট (১০ MB) স্থায়ী পরীক্ষার ফাইল: ইনস্টলারের চেয়ে অনেক ছোট, তাই থামানো-চালু আর নেট বন্ধ-চালু দুটো পরীক্ষাই অল্প সময়ে হয়
TEST_URL="https://proof.ovh.net/files/10Mb.dat"
curl -sSL -o /tmp/ref.bin "$TEST_URL"
REF=$(sha256sum /tmp/ref.bin | cut -d' ' -f1); REFSZ=$(stat -c %s /tmp/ref.bin)
log "reference size=$REFSZ sha256=$REF"
share "$TEST_URL" --ez test_autostart true --ei test_limit_kb 1024
sleep 6
start_main --ez test_pause_all true --ei tab 2
if wait_log "PAUSED id=" 20; then log "pause ok: $(adb logcat -d -s SmartDM:* | grep PAUSED | tail -1)"; else log "PAUSE NOT SEEN"; FAIL=1; fi
shot 04-queue-paused-dark 2
start_main --ez test_resume_all true --ei tab 0
if wait_log "DONE id=1 " 240; then
  log "$(adb logcat -d -s SmartDM:* | grep 'DONE id=1 ' | tail -1)"
  NAME=$(adb shell ls /sdcard/Download/SmartDM/ | tr -d '\r' | grep -i 10mb | head -1)
  adb pull "/sdcard/Download/SmartDM/$NAME" /tmp/got.bin > /dev/null
  GOT=$(sha256sum /tmp/got.bin | cut -d' ' -f1)
  if [ "$GOT" = "$REF" ]; then log "INTEGRITY OK ($NAME, $(stat -c %s /tmp/got.bin) bytes, paused and resumed)"; else log "INTEGRITY MISMATCH got=$GOT"; FAIL=1; fi
else
  log "FILE DOWNLOAD DID NOT FINISH"; adb logcat -d -s SmartDM:* | tail -5 | tee -a "$REPORT"; FAIL=1
fi

# ২ক. নেট চলে গেলে "ব্যর্থ" না হয়ে অপেক্ষা, নেট ফিরলে নিজে চালু হয়ে ঠিকঠাক শেষ
share "$TEST_URL" --ez test_autostart true --ei test_limit_kb 512
sleep 8
adb shell cmd connectivity airplane-mode enable
if wait_log "(HOLD|NETWAIT) id=2 " 60; then log "net drop ok: $(adb logcat -d -s SmartDM:* | grep -E '(HOLD|NETWAIT) id=2 ' | tail -1)"; else log "NET WAIT NOT SEEN"; FAIL=1; fi
start_main --ei tab 0
shot 03a-netwait-dark 4
adb shell cmd connectivity airplane-mode disable
for i in $(seq 1 60); do adb shell ping -c 1 -W 2 8.8.8.8 > /dev/null 2>&1 && break; sleep 2; done
log "network back after airplane mode: $(adb shell ping -c 1 -W 2 8.8.8.8 > /dev/null 2>&1 && echo yes || echo no)"
if wait_log "DONE id=2 " 300; then
  NAME2=$(adb shell ls -t /sdcard/Download/SmartDM/ | tr -d '\r' | grep -i 10mb | head -1)
  adb pull "/sdcard/Download/SmartDM/$NAME2" /tmp/got2.bin > /dev/null
  if [ "$(sha256sum /tmp/got2.bin | cut -d' ' -f1)" = "$REF" ]; then log "NET RESUME OK ($NAME2 resumed by itself after the internet came back)"; else log "NET RESUME INTEGRITY MISMATCH"; FAIL=1; fi
else
  log "NET RESUME DID NOT FINISH"; adb logcat -d -s SmartDM:* | tail -8 | tee -a "$REPORT"; FAIL=1
fi

# ৩. বড় ফাইল চলার সময়ের ছবি (স্পিড লিমিট দিয়ে, যাতে মাঝপথে ধরা যায়)
share "https://proof.ovh.net/files/1Gb.dat" --ez test_autostart true --ei test_limit_kb 6144
shot 02-detail-dark 14
start_main --ei tab 0
shot 03-downloads-dark 3
start_main --ei tab 2
shot 05-queue-dark 3
start_main --ei tab 3
shot 06-settings-dark 3
adb shell input swipe 540 1800 540 500 400
shot 06b-settings-data-dark 2
adb shell input swipe 540 1800 540 700 400
shot 06c-settings-pc-dark 2
start_main --ei tab 1
shot 07-browser-dark 6

# ৪. লাইট মোড
start_main --es test_theme light --ei tab 0
shot 08-downloads-light 4
start_main --ez test_open_detail true
shot 09-detail-light 5
adb shell input keyevent 4
start_main --ei tab 2
shot 10-queue-light 3
start_main --ei tab 3
shot 11-settings-light 3
start_main --ei tab 1
shot 12-browser-light 6
start_main --ez test_pause_all true --ei tab 0
sleep 3

# ৫. ভিডিও: Facebook, Instagram, TikTok, YouTube আর অন্য কিছু পাবলিক সাইট
# (GitHub-এর সার্ভারের IP-কে অনেক সাইট আটকায়, তাই এখানে ব্যর্থ হলে ফোনে আলাদা যাচাই দরকার)
VIDS=(
  "https://www.facebook.com/watch/?v=10153231379946729"
  "https://www.instagram.com/reel/C2ZRkfdPmuv/"
  "https://www.tiktok.com/@leenabhushan/video/6748451240264420610"
  "https://www.youtube.com/watch?v=jNQXAC9IVRw"
  "https://www.dailymotion.com/video/x5kesuj"
  "https://vimeo.com/76979871"
  "https://archive.org/details/Popeye_forPresident"
)
share "${VIDS[0]}"
shot 13-add-video-light 45
adb shell input keyevent 4
start_main --es test_theme dark --ei tab 0
sleep 2
share "${VIDS[4]}"
shot 14-add-video-dark 45
adb shell input keyevent 4
for v in "${VIDS[@]}"; do
  share "$v" --ez test_autostart true --es test_quality 360
  if wait_log "INFO (ok|failed) url=$v" 90; then
    if adb logcat -d -s SmartDM:* | grep -q "INFO ok url=$v"; then
      wait_log "(DONE|FAILED) id=[0-9]+ kind=1 .*" 5 >/dev/null
      for i in $(seq 1 150); do
        n=$(adb logcat -d -s SmartDM:* | grep -cE "(DONE|FAILED) id=[0-9]+ kind=1")
        [ "$n" -gt "${LASTN:-0}" ] && break; sleep 1
      done
      LASTN=$(adb logcat -d -s SmartDM:* | grep -cE "(DONE|FAILED) id=[0-9]+ kind=1")
    fi
  else
    log "no answer for $v"
  fi
  adb shell input keyevent 4
done
start_main --ei tab 0
shot 15-downloads-videos-dark 4
# প্লেলিস্টের লিংক শেয়ার করলে সব ভিডিওর তালিকা
share "https://www.youtube.com/playlist?list=PLzMcBGfZo4-mP7qA9cagf68V06sko5otr"
shot 15c-add-playlist-dark 40
adb shell input keyevent 4
log "---- SmartDM log ----"
adb logcat -d -s SmartDM:* | cut -c1-400 | tee -a "$REPORT"
log "---- files in Download/SmartDM ----"
adb shell ls -l /sdcard/Download/SmartDM/ | tee -a "$REPORT"
start_main --ez test_open_detail true
shot 15b-detail-video-dark 5
adb shell input keyevent 4

# ৬. ইংরেজি
start_main --es test_lang en --ei tab 0
shot 16-downloads-en-dark 4

adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION" -A 25 "$OUT/logcat.txt" | grep -q "$PKG"; then
  log "APP CRASHED:"; grep -E "FATAL EXCEPTION" -A 25 "$OUT/logcat.txt" | tee -a "$REPORT"; FAIL=1
fi
log "result FAIL=$FAIL"
exit $FAIL
