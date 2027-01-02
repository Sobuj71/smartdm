#!/usr/bin/env bash
# অ্যাপের ভেতর থেকে আপডেট: নোটিফিকেশন বন্ধ রেখে, সার্ভার ভুল করলে বার্তা, তারপর নামানো, অনুমতি, ইনস্টল।
OLD="$1"; NEW="$2"; OUT="${3:-selfupdate}"
PKG=com.mohammadia.smartdm
mkdir -p "$OUT"
REPORT="$OUT/report.txt"; : > "$REPORT"
log() { echo "$*" | tee -a "$REPORT"; }
shot() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; log "shot $1"; }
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
see() { for i in $(seq 1 "${2:-20}"); do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -q -E "$1" && { log "seen: $1"; return 0; }; sleep 1; done; log "NOT SEEN: $1"; FAIL=1; return 1; }
ver() { adb shell dumpsys package $PKG | grep -m1 versionName | tr -d ' \r'; }

adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell input keyevent 82
adb shell settings put global hide_error_dialogs 1   # ধীর ইমুলেটরের লঞ্চারের "isn't responding" বাক্স যেন পর্দা না ঢাকে
FAIL=0
echo fail > /tmp/mode
python3 -I "$(dirname "$0")/update-server.py" "$NEW" /tmp/mode & SERVER=$!
trap 'kill $SERVER 2>/dev/null' EXIT

adb install "$OLD" || { log "OLD INSTALL FAILED"; exit 1; }   # -g ছাড়া: নোটিফিকেশনের অনুমতি নেই
log "old: $(ver)"
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity --es test_lang en --es test_update_url http://10.0.2.2:8765 > /dev/null
tap_text "Don.t allow" 15
log "notification permission: $(adb shell dumpsys package $PKG | grep -m1 'POST_NOTIFICATIONS: granted' | tr -s ' ')"

# ১) সার্ভারের ভুল: সহজ ভাষায় বার্তা আর আবার চেষ্টা
see "1.0.1-new is available"
tap_text "^ *download *$" || FAIL=1
see "Update failed"; see "code 500"; shot 01-error

# ২) নামানো (অগ্রগতি), তারপর একবারের অনুমতি
echo ok > /tmp/mode
tap_text "^ *try again *$" || FAIL=1
shot 02-progress 4
see "Permission needed once" 90; shot 03-permission
tap_text "^ *open settings *$" || FAIL=1
sleep 2; shot 04-settings
tap_text "Allow from this source" || FAIL=1
sleep 2; adb shell input keyevent 4

# ৩) Android-এর নিশ্চিতকরণ পাতা, তারপর নতুন ভার্সন
see "update this app|install this app" 30; shot 05-confirm
tap_text "^ *(update|install) *$" || FAIL=1
for i in $(seq 1 60); do ver | grep -q "1.0.1-new" && break; sleep 1; done
log "after: $(ver)"
ver | grep -q "1.0.1-new" && log "SELF UPDATE OK" || { log "SELF UPDATE FAILED"; FAIL=1; }
adb logcat -d -s SmartDM:* | grep UPDATE | tee -a "$REPORT"
adb logcat -d | grep -E "FATAL EXCEPTION" -A8 | tee -a "$REPORT"
shot 06-end 3
exit $FAIL
