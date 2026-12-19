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
TEST_URL="https://github.com/Sobuj71/smartdm/releases/download/v1.0.0/SmartDM-Setup.exe"
curl -sSL -o /tmp/ref.bin "$TEST_URL"
REF=$(sha256sum /tmp/ref.bin | cut -d' ' -f1); REFSZ=$(stat -c %s /tmp/ref.bin)
log "reference size=$REFSZ sha256=$REF"
share "$TEST_URL" --ez test_autostart true --ei test_limit_kb 3072
sleep 6
start_main --ez test_pause_all true --ei tab 2
if wait_log "PAUSED id=" 20; then log "pause ok: $(adb logcat -d -s SmartDM:* | grep PAUSED | tail -1)"; else log "PAUSE NOT SEEN"; FAIL=1; fi
shot 04-queue-paused-dark 2
start_main --ez test_resume_all true --ei tab 0
if wait_log "DONE id=1 " 240; then
  log "$(adb logcat -d -s SmartDM:* | grep 'DONE id=1 ' | tail -1)"
  NAME=$(adb shell ls /sdcard/Download/SmartDM/ | tr -d '\r' | grep -i setup | head -1)
  adb pull "/sdcard/Download/SmartDM/$NAME" /tmp/got.bin > /dev/null
  GOT=$(sha256sum /tmp/got.bin | cut -d' ' -f1)
  if [ "$GOT" = "$REF" ]; then log "INTEGRITY OK ($NAME, $(stat -c %s /tmp/got.bin) bytes, paused and resumed)"; else log "INTEGRITY MISMATCH got=$GOT"; FAIL=1; fi
else
  log "FILE DOWNLOAD DID NOT FINISH"; adb logcat -d -s SmartDM:* | tail -5 | tee -a "$REPORT"; FAIL=1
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

# ৫. ভিডিও: Facebook, Instagram, TikTok, YouTube-এর পাবলিক লিংক
VIDS=(
  "https://www.tiktok.com/@leenabhushan/video/6748451240264420610"
  "https://www.facebook.com/watch/?v=10153231379946729"
  "https://www.instagram.com/p/C1xNkWbLXJ8/"
  "https://www.youtube.com/watch?v=jNQXAC9IVRw"
)
share "${VIDS[0]}"
shot 13-add-video-light 40
adb shell input keyevent 4
start_main --es test_theme dark --ei tab 0
sleep 2
share "${VIDS[3]}"
shot 14-add-video-dark 35
adb shell input keyevent 4
for v in "${VIDS[@]}"; do share "$v" --ez test_autostart true; sleep 45; done
sleep 60
start_main --ei tab 0
shot 15-downloads-videos-dark 4
log "---- video results ----"
adb logcat -d -s SmartDM:* | grep -E "kind=1" | tee -a "$REPORT"
log "---- files in Download/SmartDM ----"
adb shell ls -l /sdcard/Download/SmartDM/ | tee -a "$REPORT"

# ৬. ইংরেজি
start_main --es test_lang en --ei tab 0
shot 16-downloads-en-dark 4

adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION" -A 25 "$OUT/logcat.txt" | grep -q "$PKG"; then
  log "APP CRASHED:"; grep -E "FATAL EXCEPTION" -A 25 "$OUT/logcat.txt" | tee -a "$REPORT"; FAIL=1
fi
log "result FAIL=$FAIL"
exit $FAIL
