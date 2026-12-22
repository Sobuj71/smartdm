#!/usr/bin/env bash
# আপডেট পরীক্ষা: পুরনো ভার্সনে ফাইল নামিয়ে নতুন ভার্সন ওপর দিয়ে বসানো (তালিকা আর ফাইল থাকতে হবে),
# তারপর আনইনস্টল করে আবার বসানো (ফাইল ফোনে থাকে) আর "আগের ডাউনলোড ফিরিয়ে আনুন" দিয়ে তালিকায় ফেরানো।
OLD="$1"; NEW="$2"; OUT="${3:-upgrade}"
PKG=com.mohammadia.smartdm
mkdir -p "$OUT"
REPORT="$OUT/report.txt"; : > "$REPORT"
log() { echo "$*" | tee -a "$REPORT"; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1"; }
share() { adb shell am start -W -n $PKG/.AddActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'$1'" "${@:2}" > /dev/null; }
wait_log() { for i in $(seq 1 "$2"); do adb logcat -d -s SmartDM:* | grep -q -E "$1" && return 0; sleep 1; done; return 1; }
# পর্দায় লেখা খুঁজে চাপা (uiautomator), না পেলে 1 ফেরত
tap_text() {
  for i in $(seq 1 "${2:-15}"); do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1
    # ইমুলেটরের লঞ্চার মাঝে মাঝে "isn't responding" দেখায়, সেটা সরিয়ে আবার দেখা
    if grep -q "isn.t responding" /tmp/ui.xml; then
      W=$(python3 -I -c "import re,sys;t=open(sys.argv[1]).read();m=re.search(r'text=\"Wait\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',t);print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else ''" /tmp/ui.xml)
      [ -n "$W" ] && adb shell input tap $W && log "dismissed a launcher not-responding box"
      sleep 2; continue
    fi
    XY=$(python3 -I - "$1" /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
pat = re.compile(sys.argv[1], re.I)
try: root = ET.parse(sys.argv[2]).getroot()
except Exception: sys.exit(0)
for n in root.iter('node'):
    t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if pat.search(t.strip()):
        a, b, c, d = map(int, re.findall(r'\d+', n.get('bounds')))
        print((a + c) // 2, (b + d) // 2); break
PY
)
    if [ -n "$XY" ]; then adb shell input tap $XY; log "tapped '$1' at $XY"; return 0; fi
    sleep 1
  done
  log "NOT FOUND on screen: $1"
  log "screen texts: $(grep -oE 'text="[^"]+"' /tmp/ui.xml | head -20 | tr '\n' ' ')"
  return 1
}

adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell input keyevent 82
FAIL=0

# ১) পুরনো ভার্সন, দুটো ফাইল নামানো
adb install -g "$OLD" || { log "OLD INSTALL FAILED"; exit 1; }
log "old: $(adb shell dumpsys package $PKG | grep -m1 versionCode | tr -s ' ')"
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4
share "https://proof.ovh.net/files/1Mb.dat" --ez test_autostart true
if wait_log "DONE id=1 " 180; then log "old download 1 done"; else log "OLD DOWNLOAD 1 NOT DONE"; FAIL=1; fi
share "https://proof.ovh.net/files/10Mb.dat" --ez test_autostart true
if wait_log "DONE id=2 " 240; then log "old download 2 done"; else log "OLD DOWNLOAD 2 NOT DONE"; FAIL=1; fi
adb shell am start -W -n $PKG/.MainActivity --ei tab 0 > /dev/null
shot 01-old-version-list 3
log "files: $(adb shell ls /sdcard/Download/SmartDM/ | tr -d '\r' | tr '\n' ' ')"

# ২) নতুন ভার্সন পুরনোটার ওপর (আপডেট)
adb logcat -c
if adb install -r -g "$NEW"; then log "update over old: OK"; else log "UPDATE INSTALL FAILED"; FAIL=1; fi
log "new: $(adb shell dumpsys package $PKG | grep -m1 versionCode | tr -s ' ')"
adb shell am start -W -n $PKG/.MainActivity --ei tab 0 > /dev/null
if wait_log "HUB loaded" 20; then
  L=$(adb logcat -d -s SmartDM:* | grep "HUB loaded" | tail -1); log "after update: $L"
  echo "$L" | grep -q "done=2" && log "UPDATE KEEPS LIST OK" || { log "UPDATE LOST THE LIST"; FAIL=1; }
else log "HUB LOG NOT SEEN"; FAIL=1; fi
shot 02-after-update-list 4
N=$(adb shell ls /sdcard/Download/SmartDM/ | tr -d '\r' | grep -ci "mb")
[ "$N" -ge 2 ] && log "UPDATE KEEPS FILES OK ($N)" || { log "UPDATE LOST FILES ($N)"; FAIL=1; }

# ৩) আনইনস্টল করে আবার বসানো: তালিকা খালি, ফাইল ফোনে থাকে, তারপর ফেরানো
adb uninstall $PKG > /dev/null
N=$(adb shell ls /sdcard/Download/SmartDM/ | tr -d '\r' | grep -ci "mb")
log "files left on phone after uninstall: $N"
adb install -g "$NEW" || { log "REINSTALL FAILED"; FAIL=1; }
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity --ei tab 0 --ez test_restore_offer true > /dev/null
wait_log "HUB loaded" 20 && log "after reinstall: $(adb logcat -d -s SmartDM:* | grep 'HUB loaded' | tail -1)"
shot 03-reinstall-offer 4
log "$(adb logcat -d -s SmartDM:* | grep 'RESTORE offer' | tail -1)"
if tap_text "ফোল্ডার দেখান|Show folder" 15; then
  shot 04-folder-picker 4
  tap_text "use this folder" 20 && shot 05-allow 3
  tap_text "^allow$" 15
  if wait_log "RESTORE added=" 30; then
    L=$(adb logcat -d -s SmartDM:* | grep "RESTORE added=" | tail -1); log "restore: $L"
    echo "$L" | grep -qE "added=2" && log "RESTORE OK" || { log "RESTORE COUNT WRONG"; FAIL=1; }
  else log "RESTORE NOT SEEN"; FAIL=1; fi
else FAIL=1; fi
shot 06-restored-list 4
# ফেরানো ফাইলগুলো অ্যাপ থেকে সত্যিই পড়া যায় কিনা
adb shell am start -W -n $PKG/.MainActivity --ez test_read_done true > /dev/null
sleep 6
adb logcat -d -s SmartDM:* | grep "READ name=" | tee -a "$REPORT"
BAD=$(adb logcat -d -s SmartDM:* | grep "READ name=" | awk '{for(i=1;i<=NF;i++){if($i~/^bytes=/)b=substr($i,7); if($i~/^size=/)s=substr($i,6)}; if(b!=s)print}' | wc -l)
GOOD=$(adb logcat -d -s SmartDM:* | grep -c "READ name=")
[ "$GOOD" -ge 2 ] && [ "$BAD" = "0" ] && log "RESTORED FILES READABLE OK" || { log "RESTORED FILES NOT READABLE (good=$GOOD bad=$BAD)"; FAIL=1; }
adb shell am start -W -n $PKG/.MainActivity --ez test_open_detail true > /dev/null
shot 07-restored-detail 4
adb shell input keyevent 4
# দ্বিতীয়বার ফেরালে একই ফাইল আবার যোগ হয় না
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity --ez test_restore_pick true > /dev/null
sleep 3
tap_text "use this folder" 20; tap_text "^allow$" 15
if wait_log "RESTORE added=" 30; then
  L=$(adb logcat -d -s SmartDM:* | grep "RESTORE added=" | tail -1); log "second restore: $L"
  echo "$L" | grep -q "added=0" && log "NO DUPLICATES OK" || { log "DUPLICATES ADDED"; FAIL=1; }
else log "SECOND RESTORE NOT SEEN"; FAIL=1; fi
shot 08-final-list 3

adb logcat -d > "$OUT/logcat.txt"
log "FAIL=$FAIL"
exit $FAIL
