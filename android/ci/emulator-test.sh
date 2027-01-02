#!/usr/bin/env bash
# ইমুলেটরে SmartDM চালিয়ে স্ক্রিনশট নেয় আর আসল ডাউনলোড পরীক্ষা করে।
APK="$1"; OUT="${2:-screens}"; SUITE="${3:-full}"   # full = সব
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

# সাইট অ্যাপের মতো, স্ক্রলে বার লুকানো, পুরো পর্দা, ভাসমান ছোট ভিডিও
app_tests() {
  start_main --es open_url "https://www.dailymotion.com/"
  shot 30a-site-splash-dark 1
  shot 30-site-app-mode-dark 12
  adb shell input swipe 540 1700 540 500 300
  adb shell input swipe 540 1700 540 500 300
  shot 31-bars-hidden-dark 2
  adb shell input swipe 540 500 540 1600 300
  shot 31b-bars-back-dark 2
  start_main --ez test_full true --es open_url "https://www.dailymotion.com/"
  shot 32-full-screen-dark 10
  adb shell input keyevent 4
  N0=$(adb logcat -d -s SmartDM:* | grep -cE "PLAYER (playing|failed)")
  start_main --ez test_music_video true --es test_video_url "https://archive.org/details/Popeye_forPresident"
  for i in $(seq 1 120); do [ "$(adb logcat -d -s SmartDM:* | grep -cE "PLAYER (playing|failed)")" -gt "$N0" ] && break; sleep 1; done
  log "video play: $(adb logcat -d -s SmartDM:* | grep -E 'PLAYER (playing|failed)' | tail -1 | cut -c1-200)"
  shot 33-player-video-dark 5
  adb shell input keyevent 3
  sleep 5
  if adb logcat -d -s SmartDM:* | grep -q "PIP player true"; then log "PLAYER PIP OK"; else log "PLAYER PIP NOT SEEN"; fi
  shot 34-pip-player-home 1
  start_main --ez test_browser_pip true --es open_url "https://archive.org/details/Popeye_forPresident"
  sleep 14
  if adb logcat -d -s SmartDM:* | grep -q "PIP true"; then log "BROWSER PIP OK"; else log "BROWSER PIP NOT SEEN"; fi
  shot 35-pip-browser 1
  start_main --ei tab 1
  sleep 3
}

finish() {
  log "---- SmartDM log (music) ----"
  adb logcat -d -s SmartDM:* | grep -E "MUSIC|PLAYER|PIP|BROWSER" | cut -c1-300 | tee -a "$REPORT"
  adb logcat -d > "$OUT/logcat.txt"
  if grep -E "FATAL EXCEPTION" -A 25 "$OUT/logcat.txt" | grep -q "$PKG"; then
    log "APP CRASHED:"; grep -E "FATAL EXCEPTION" -A 25 "$OUT/logcat.txt" | tee -a "$REPORT"; FAIL=1
  fi
  log "result FAIL=$FAIL"
  exit $FAIL
}

# ডাউনলোডের অ্যানিমেশন: ভিডিও রেকর্ড (গেলা → ধূমকেতু → বিরতি → টিক)
# টরেন্ট, ZIP-এর ভেতরের ফাইল আর লাইভ রেকর্ড: রানারের নিজের ছোট সার্ভার থেকে (ইমুলেটরে ঠিকানা 10.0.2.2)
# নতুন চেহারা: নড়াচড়া চালু রেখে ভিডিও, আর পাঠান / নিন পাতার ছবি
if [ "$SUITE" = "look" ]; then
  adb shell settings put global hide_error_dialogs 1
  for k in animator_duration_scale transition_animation_scale window_animation_scale; do adb shell settings put global $k 1; done
  start_main --es test_theme dark --es test_lang bn --ei tab 0; sleep 25
  share "https://proof.ovh.net/files/100Mb.dat" --ez test_autostart true --ei test_limit_kb 400
  sleep 8
  start_main --ei tab 3; sleep 2
  adb shell screenrecord --time-limit 16 --size 720x1600 /sdcard/look.mp4 &
  REC=$!
  sleep 2; start_main --ei tab 0; sleep 5; start_main --ei tab 5; sleep 3; start_main --ei test_share_mode 2; sleep 4
  wait $REC; adb pull /sdcard/look.mp4 "$OUT/look.mp4" > /dev/null
  start_main --ei tab 0; shot 40-look-downloads 5
  adb shell am force-stop $PKG
  start_main --ei tab 5; shot 41-look-share-start 6
  start_main --ei test_share_mode 2; shot 42-look-share-send 4
  start_main --ei test_share_mode 1; shot 43-look-share-receive 6
  finish
fi

if [ "$SUITE" = "gd" ]; then
  python3 android/ci/gd-server.py 8099 > /tmp/gd-server.log 2>&1 &
  SRV=$!
  for i in $(seq 1 60); do curl -s http://127.0.0.1:8099/ready >/dev/null && break; sleep 1; done
  start_main --es test_theme dark; sleep 25
  share "http://10.0.2.2:8099/t.torrent" --ez test_autostart true
  if wait_log "DONE id=[0-9]+ kind=2 size=1048576 " 180; then log "TORRENT OK"; else log "TORRENT FAILED"; FAIL=1; fi
  share "http://10.0.2.2:8099/a.zip" --ez test_autostart true --ez test_zip true
  for i in $(seq 1 90); do [ "$(adb logcat -d -s SmartDM:* | grep -cE 'DONE id=[0-9]+ kind=3')" -ge 2 ] && break; sleep 1; done
  if [ "$(adb logcat -d -s SmartDM:* | grep -cE 'DONE id=[0-9]+ kind=3')" -ge 2 ]; then log "ZIP OK"; else log "ZIP FAILED"; FAIL=1; fi
  share "http://10.0.2.2:8099/live.m3u8" --ez test_autostart true --ei test_stop_ms 20000
  shot 60-live-recording 14
  if wait_log "DONE id=[0-9]+ kind=4 " 180; then log "LIVE OK: $(adb logcat -d -s SmartDM:* | grep -E 'DONE id=[0-9]+ kind=4' | tail -1 | cut -c1-200)"; else log "LIVE FAILED"; FAIL=1; fi
  share "http://10.0.2.2:8099/master.m3u8"
  shot 62-gd-tracks 25
  adb shell input keyevent BACK
  adb shell am force-stop $PKG
  adb logcat -c
  share "http://10.0.2.2:8099/master.m3u8" --ez test_autostart true --es test_alang hi --es test_subs en
  for i in $(seq 1 120); do adb logcat -d -s SmartDM:* | grep -qE 'DONE id=[0-9]+ kind=1' && break; sleep 1; done
  if adb logcat -d -s SmartDM:* | grep -qE 'DONE id=[0-9]+ kind=1' && grep -q "GET /ahi_0.ts" /tmp/gd-server.log && ! grep -q "GET /aen_0.ts" /tmp/gd-server.log && adb shell ls /sdcard/Download/SmartDM/ | grep -qE '\.(srt|vtt)'; then log "TRACKS OK"; else log "TRACKS FAILED: $(grep -oE 'GET /(a|sub|master)[^ ]*' /tmp/gd-server.log | tr '\n' ' ')"; FAIL=1; fi
  # মাঝের টুকরা না এলে ছোট ভিডিও "সম্পন্ন" হবে না; আবার চেষ্টায় পুরো ২০ সেকেন্ড
  adb logcat -c
  adb shell am force-stop $PKG
  share "http://10.0.2.2:8099/flaky.m3u8" --ez test_autostart true
  if wait_log "DONE id=[0-9]+ kind=1 " 240; then
    NAME=$(adb logcat -d -s SmartDM:* | grep -E 'DONE id=[0-9]+ kind=1 ' | tail -1 | sed -E 's/.* name=(.*) uri=.*/\1/')
    adb pull "/sdcard/Download/SmartDM/$NAME" /tmp/flaky.mp4 > /dev/null
    DUR=$(ffprobe -v error -show_entries format=duration -of csv=p=0 /tmp/flaky.mp4 | cut -d. -f1)
    if [ "${DUR:-0}" -ge 19 ] && adb logcat -d -s SmartDM:* | grep -q "NETWAIT"; then log "FRAGMENT RETRY OK: ${DUR}s"; else log "FRAGMENT RETRY FAILED: ${DUR:-0}s"; FAIL=1; fi
  else log "FRAGMENT RETRY FAILED: $(adb logcat -d -s SmartDM:* | grep -E 'NETWAIT|ERROR' | tail -2 | cut -c1-200)"; FAIL=1; fi
  adb logcat -c
  # লিংক বদলানো: ধীরে নামতে থাকা ফাইল থামিয়ে অন্য ঠিকানা বসানো
  share "http://10.0.2.2:8099/big.bin" --ez test_autostart true --ei test_limit_kb 200 --ei test_stop_ms 5000 --es test_relink "http://10.0.2.2:8099/big2.bin"
  if wait_log "DONE id=[0-9]+ kind=0 size=4194304 " 180 && adb logcat -d -s SmartDM:* | grep -q "RELINK ok"; then log "RELINK OK"; else log "RELINK FAILED: $(adb logcat -d -s SmartDM:* | grep -E 'RELINK|PAUSED' | tail -2 | cut -c1-200)"; FAIL=1; fi
  adb logcat -c
  share "ftp://10.0.2.2:8021/ftpfile.bin" --ez test_autostart true
  if wait_log "DONE id=[0-9]+ kind=2 size=4194304 " 120; then log "FTP OK"; else log "FTP FAILED: $(adb logcat -d -s SmartDM:* | grep -E 'aria2|ERROR' | tail -3 | cut -c1-200)"; FAIL=1; fi
  adb logcat -c
  share "https://arxiv.org/abs/1706.03762" --ez test_autostart true
  if wait_log "DONE id=[0-9]+ kind=0 .*name=Attention Is All You Need\.pdf" 120; then log "ARXIV OK"; else log "ARXIV NOT SEEN: $(adb logcat -d -s SmartDM:* | grep -E 'DONE|ERROR' | tail -2 | cut -c1-200)"; fi
  start_main --ei tab 0
  shot 61-gd-downloads 5
  adb shell ls -l /sdcard/Download/SmartDM/ | tee -a "$REPORT"
  log "---- SmartDM log ----"
  adb logcat -d -s SmartDM:* | cut -c1-400 | tee -a "$REPORT"
  kill $SRV 2>/dev/null
  finish
fi

if [ "$SUITE" = "bg" ]; then
  dump() { rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1; }
  tap_text() {
    for i in $(seq 1 30); do
      dump
      XY=$(python3 -I android/ci/find-text.py "$1" /tmp/ui.xml)
      if [ -n "$XY" ]; then adb shell input tap $XY; log "tapped '$1'"; sleep 1; return 0; fi
      sleep 1
    done
    log "NOT FOUND on screen: $1"; FAIL=1; return 1
  }
fi
# অ্যাপ পেছনে থাকলে ফাইল আটকায় কিনা: অন্য অ্যাপ সামনে রেখে ৬০ সেকেন্ড পর আসল ফাইল
if [ "$SUITE" = "bg" ]; then
  adb shell settings put global hide_error_dialogs 1
  away() { adb shell input keyevent 3; sleep 2; adb shell am start -a android.settings.SETTINGS > /dev/null 2>&1; sleep "$1"; }
  state() { log "  process: $(adb shell dumpsys activity processes | grep -E "\*APP\*.*$PKG|isFrozen|curProcState" | grep -A2 "$PKG" | tr -s ' ' | tr '\n' ' ' | cut -c1-200)"; log "  services: $(adb shell dumpsys activity services $PKG | grep -E 'ServiceRecord|isForeground=true' | tr -s ' ' | tr '\n' ' ' | cut -c1-300)"; }
  head -c 20971520 /dev/urandom > /tmp/bg.bin
  start_main --es test_lang en --es test_theme light --es test_share_receive ABCD2345 --ei tab 5
  wait_log "SHARE receiving" 40 || log "SHARE SERVER NOT SEEN"
  adb forward tcp:6811 tcp:6801
  away 60; state
  timeout 120 node -e "const s=require('./src/share'),a='127.0.0.1:6811',c='ABCD2345';(async()=>{await s.offer(a,c,'bg',[{name:'bg.bin',size:20971520}]);console.log('sent',await s.sendFile(a,c,'/tmp/bg.bin',()=>{},{batch:'bg',index:0}));process.exit(0)})()" > /tmp/bg1.log 2>&1
  if grep -q "sent true" /tmp/bg1.log; then log "RECEIVE IN BACKGROUND OK"; else log "RECEIVE IN BACKGROUND FAILED: $(cat /tmp/bg1.log)"; FAIL=1; fi
  # ফোন থেকে পাঠানো: ধীর পথে, মাঝপথে অন্য অ্যাপে
  adb shell am force-stop $PKG; adb logcat -c
  rm -rf /tmp/bg-inbox
  node -e "require('./src/phone.js').start({port:6802,code:()=>'ABCD2345',onLink(){},saveDir:()=>'/tmp/bg-inbox'})" > /tmp/bg2.log 2>&1 &
  SRV=$!
  node test/throttle.js 6803 6802 60000 > /dev/null 2>&1 &
  T=$!
  sleep 2
  start_main --es test_share_send "'10.0.2.2:6803|ABCD-2345'"
  sleep 5; away 30; state
  if wait_log "SHARE send finished ok" 200; then log "SEND IN BACKGROUND OK"; else log "SEND IN BACKGROUND FAILED: $(adb logcat -d -s SmartDM:* | grep SHARE | tail -4 | cut -c1-200)"; FAIL=1; fi
  kill $SRV $T 2>/dev/null
  # ডিভাইস অ্যাক্সেস: PC ফোন থেকে নামায়, ফোন তখন পেছনে
  adb shell am force-stop $PKG; adb logcat -c
  adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
  adb shell mkdir -p /sdcard/Download; adb push /tmp/bg.bin /sdcard/Download/bg-phone.bin > /dev/null
  start_main --es test_lang en --ez test_access_on true --ei tab 5
  wait_log "ACCESS on" 30 || log "ACCESS NOT ON"
  adb forward tcp:6814 tcp:6804
  cat > /tmp/bg-access.js <<'JS'
const access = require(process.cwd() + '/src/access');
(async () => {
  const c = await access.connect('127.0.0.1:6814', { name: 'Office-PC' });
  console.log('IN');
  await new Promise((r) => setTimeout(r, 75000));
  await c.download('Phone/Download/bg-phone.bin', '/tmp/bg-got', 'bg-phone.bin');
  await c.upload('/tmp/bg.bin', 'Phone/Download');
  console.log('MOVED'); process.exit(0);
})().catch((e) => { console.log('FAIL', e.message); process.exit(1); });
JS
  timeout 300 node /tmp/bg-access.js > /tmp/bg3.log 2>&1 &
  S=$!
  wait_log "ACCESS asked" 30; tap_text "^allow$"
  sleep 3; away 60; state
  wait $S
  if grep -q MOVED /tmp/bg3.log; then log "ACCESS IN BACKGROUND OK"; else log "ACCESS IN BACKGROUND FAILED: $(cat /tmp/bg3.log)"; FAIL=1; fi
  log "---- SmartDM log ----"
  adb logcat -d -s SmartDM:* | cut -c1-300 | tail -60 | tee -a "$REPORT"
  finish
fi

# ফোন থেকে পিসি যুক্ত করা: রানারে পিসির আসল সার্ভার (src/phone.js), ইমুলেটর থেকে ঠিকানা 10.0.2.2
if [ "$SUITE" = "pc" ]; then
  dump() { rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1; }
  tap_text() {
    for i in $(seq 1 30); do
      dump
      XY=$(python3 -I android/ci/find-text.py "$1" /tmp/ui.xml)
      if [ -n "$XY" ]; then adb shell input tap $XY; log "tapped '$1'"; sleep 1; return 0; fi
      sleep 1
    done
    log "NOT FOUND on screen: $1"; FAIL=1; return 1
  }
  adb shell settings put global hide_error_dialogs 1   # ইমুলেটরের নিজের "isn't responding" বাক্স ছবি ঢেকে দেয়
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
  node -e "require('./src/phone.js').start({code:()=>'ABCD2345',onLink:(l)=>console.log('LINK',l.url)})" > /tmp/pc.log 2>&1 &
  SRV=$!
  sleep 3
  run_pc() {   # run_pc <label> <expected pattern>
    adb shell am force-stop $PKG; adb logcat -c
    start_main --es test_lang en --es test_pc_pair "'192.168.0.99,10.0.2.2|ABCD-2345'" --ei tab 0
    if wait_log "$2" 60; then log "$1 OK: $(adb logcat -d -s SmartDM:* | grep -E 'PC(PAIR|SEND| via)' | tr '\n' ' ' | cut -c1-400)"; else log "$1 FAILED: $(adb logcat -d -s SmartDM:* | grep -E 'PC(PAIR|SEND| via)' | cut -c1-300)"; FAIL=1; fi
  }
  sleep 5
  run_pc "PAIR WITH WIFI AND MOBILE DATA" "PCSEND null"
  if grep -q "LINK https://example.com/file.zip" /tmp/pc.log; then log "PC RECEIVED LINK OK"; else log "PC DID NOT GET THE LINK"; FAIL=1; fi
  adb shell svc wifi disable; sleep 8
  run_pc "PAIR OVER THE DEFAULT ROUTE (WIFI OFF)" "PCPAIR ok"
  kill $SRV 2>/dev/null; sleep 2
  run_pc "NO WIFI MESSAGE" "PCPAIR failed: This phone isn't on Wi-Fi"
  adb shell svc wifi enable; sleep 12
  run_pc "PC OFF MESSAGE" "PCPAIR failed: Couldn't reach the PC"
  log "---- SmartDM log ----"
  adb logcat -d -s SmartDM:* | cut -c1-400 | tee -a "$REPORT"

  # পাঠান / নিন। ১) পিসি → ফোন: রানারের node থেকে ইমুলেটরের সার্ভারে
  adb shell am force-stop $PKG; adb logcat -c
  head -c 7340039 /dev/urandom > "/tmp/pc to phone.bin"
  start_main --es test_lang bn --es test_theme light --es test_share_receive ABCD2345 --ei tab 5
  wait_log "SHARE receiving" 40 || log "SHARE SERVER NOT SEEN"
  shot 90-share-receive 4
  adb forward tcp:6811 tcp:6801
  node -e "const s=require('./src/share');(async()=>{console.log('wrong',JSON.stringify(await s.hello('127.0.0.1:6811','ZZZZ9999')));console.log('right',JSON.stringify(await s.hello('127.0.0.1:6811','abcd-2345')));console.log('sent',await s.sendFile('127.0.0.1:6811','ABCD2345','/tmp/pc to phone.bin'))})()" | tee /tmp/p2p.log
  A=$(sha256sum "/tmp/pc to phone.bin" | cut -d' ' -f1)
  B=$(adb shell "sha256sum '/sdcard/Download/SmartDM/pc to phone.bin'" | cut -d' ' -f1)
  if [ "$A" = "$B" ] && grep -q "sent true" /tmp/p2p.log && grep -q 'wrong {"ok":false,"error":"code"}' /tmp/p2p.log; then log "PC TO PHONE OK"; else log "PC TO PHONE FAILED"; FAIL=1; fi
  shot 91-share-received 3
  # ২) ফোন → পিসি: ইমুলেটর থেকে রানারের আসল সার্ভারে
  adb shell am force-stop $PKG; adb logcat -c
  rm -rf /tmp/pc-inbox
  node -e "require('./src/phone.js').start({code:()=>'ABCD2345',onLink(){},saveDir:()=>'/tmp/pc-inbox'})" > /tmp/pc2.log 2>&1 &
  SRV=$!
  sleep 2
  start_main --es test_share_send "'10.0.2.2:6801|ABCD-2345'"
  if wait_log "SHARE send finished ok" 90 && [ "$(stat -c %s '/tmp/pc-inbox/phone one.bin' '/tmp/pc-inbox/ছবি দুই.bin' | tr '\n' ' ')" = "3145728 3145728 " ]; then log "PHONE TO PC OK"; else log "PHONE TO PC FAILED: $(ls -l /tmp/pc-inbox) $(adb logcat -d -s SmartDM:* | grep SHARE | tail -4 | cut -c1-200)"; FAIL=1; fi
  shot 92-share-sent 3
  kill $SRV 2>/dev/null
  start_main --es test_theme dark --ei tab 5
  shot 93-share-dark 3
  # ৪) অগ্রগতি: ধীর পথে পিসি → ফোন, তারপর ফোন → পিসি, মাঝখানে ছবি
  adb shell am force-stop $PKG; adb logcat -c
  head -c 6291456 /dev/urandom > /tmp/big-one.bin; cp /tmp/big-one.bin /tmp/big-two.bin
  start_main --es test_lang bn --es test_theme light --es test_share_receive ABCD2345 --ei tab 5
  wait_log "SHARE receiving" 40 || log "SHARE SERVER NOT SEEN"
  node test/throttle.js 6812 6811 900000 > /dev/null 2>&1 &
  T1=$!
  sleep 1
  node -e "const s=require('./src/share'),a='127.0.0.1:6812',c='ABCD2345';(async()=>{await s.offer(a,c,'emu',[{name:'big-one.bin',size:6291456},{name:'big-two.bin',size:6291456}]);console.log('one',await s.sendFile(a,c,'/tmp/big-one.bin',()=>{},{batch:'emu',index:0}));console.log('two',await s.sendFile(a,c,'/tmp/big-two.bin',()=>{},{batch:'emu',index:1}))})()" > /tmp/p3.log 2>&1 &
  S1=$!
  shot 97-receiving-progress 6
  wait $S1
  if wait_log "SHARE offer files=2 total=12582912" 5 && grep -q "one true" /tmp/p3.log && grep -q "two true" /tmp/p3.log; then log "PROGRESS RECEIVE OK"; else log "PROGRESS RECEIVE FAILED: $(cat /tmp/p3.log)"; FAIL=1; fi
  shot 98-received-summary 3
  adb forward tcp:6811 tcp:6801
  H=$(node -e "require('./src/share').hello('127.0.0.1:6811','ABCD2345').then((h)=>console.log(h.ok?'open':h.error))")
  if wait_log "SHARE closed after files=2" 5 && [ "$H" = "unreachable" ]; then log "AUTO CLOSE OK"; else log "AUTO CLOSE FAILED: $H"; FAIL=1; fi
  kill $T1 2>/dev/null
  adb shell am force-stop $PKG; adb logcat -c
  node -e "require('./src/phone.js').start({port:6802,code:()=>'ABCD2345',onLink(){},saveDir:()=>'/tmp/pc-inbox2',onOffer:(o)=>console.log('OFFER',o.files.length)})" > /tmp/pc3.log 2>&1 &
  SRV=$!
  node test/throttle.js 6803 6802 600000 > /dev/null 2>&1 &
  T2=$!
  sleep 2
  start_main --es test_share_send "'10.0.2.2:6803|ABCD-2345'"
  shot 99-sending-progress 5
  if wait_log "SHARE send finished ok" 120 && grep -q "OFFER 2" /tmp/pc3.log; then log "PROGRESS SEND OK"; else log "PROGRESS SEND FAILED"; FAIL=1; fi
  shot 99b-sent-summary 3
  kill $SRV $T2 2>/dev/null

  # ৫) দুই দিকের সংযোগ: ফোন অনুরোধ করে, পিসি (node) মেনে নেয়, তারপর ফোনের ছবি দেখে নামায়
  adb shell am force-stop $PKG; adb logcat -c
  python3 android/ci/six-photos.py /tmp/shots
  adb shell mkdir -p /sdcard/DCIM/Camera
  for f in /tmp/shots/*.png; do adb push "$f" /sdcard/DCIM/Camera/ > /dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/DCIM/Camera/$(basename "$f")" > /dev/null; done
  head -c 40000 /dev/urandom > /tmp/sdm-report.pdf; cp /tmp/sdm-report.pdf /tmp/sdm-song.mp3
  adb shell mkdir -p /sdcard/Documents /sdcard/Music
  for f in Documents/sdm-report.pdf Music/sdm-song.mp3; do adb push "/tmp/$(basename $f)" "/sdcard/$f" > /dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/$f" > /dev/null; done
  adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
  sleep 5
  start_main --ez test_apks true
  wait_log "APKS selftest ok" 40 && log "SPLIT APP BUNDLE OK" || { log "SPLIT APP BUNDLE FAILED: $(adb logcat -d -s SmartDM:* | grep APKS | cut -c1-200)"; FAIL=1; }
  adb shell am force-stop $PKG; adb logcat -c
  start_main --es test_lang bn --es test_theme light --es test_picker photos
  wait_log "PICK photos count=[1-9]" 40 && log "PICKER PHOTOS OK" || { log "PICKER PHOTOS FAILED"; FAIL=1; }
  shot 80-picker-photos 3
  adb shell input tap 200 600; adb shell input tap 540 600
  shot 81-picker-chosen 2
  adb shell am force-stop $PKG
  start_main --es test_picker apps; shot 82-picker-apps 4
  adb shell am force-stop $PKG; adb logcat -c
  adb forward tcp:6811 tcp:6801
  node android/ci/link-pc.js > /tmp/link.log 2>&1 &
  SRV=$!
  sleep 2
  start_main --es test_lang bn --es test_theme light --es test_link "'10.0.2.2:6804|ABCD-2345'" --ei tab 5
  if wait_log "LINK connected" 60; then log "LINK CONNECT OK"; else log "LINK CONNECT FAILED: $(adb logcat -d -s SmartDM:* | grep LINK | cut -c1-200)"; FAIL=1; fi
  shot 83-phone-connected 4
  for i in $(seq 1 90); do grep -q -E "LINK DONE|LINK FAIL" /tmp/link.log && break; sleep 1; done
  cat /tmp/link.log | tee -a "$REPORT"
  if grep -q "LINK DONE" /tmp/link.log; then log "PC BROWSES PHONE OK"; else log "PC BROWSE FAILED"; FAIL=1; fi
  shot 84-phone-after-browse 3
  wait $SRV 2>/dev/null
  if wait_log "LINK closed" 20; then log "PC DISCONNECT OK"; else log "PC DISCONNECT FAILED"; FAIL=1; fi
  shot 85-phone-disconnected 3

  # ৩) নেওয়া ফাইল Downloads তালিকায় আছে আর পড়া যায়; ক্যামেরার স্ক্যানার খোলে আর QR পড়ে
  adb shell am force-stop $PKG; adb logcat -c
  start_main --ez test_read_done true --ei tab 0
  sleep 5
  if adb logcat -d -s SmartDM:* | grep -q "READ name=pc to phone.bin bytes=7340039 size=7340039"; then log "RECEIVED FILE IN DOWNLOADS OK"; else log "RECEIVED FILE NOT IN DOWNLOADS: $(adb logcat -d -s SmartDM:* | grep 'READ name' | cut -c1-200)"; FAIL=1; fi
  shot 94-downloads-received 3
  adb logcat -c
  start_main --es test_lang en --ez test_qr_selftest true --ez test_scan true --ei tab 5
  if wait_log "SCAN frames arriving" 40 && adb logcat -d -s SmartDM:* | grep -q "SCAN selftest ok"; then log "QR SCANNER OK: $(adb logcat -d -s SmartDM:* | grep 'SCAN camera open' | tail -1 | cut -c1-120)"; else log "QR SCANNER FAILED: $(adb logcat -d -s SmartDM:* | grep SCAN | cut -c1-200)"; FAIL=1; fi
  shot 95-qr-scanner 3
  adb shell input keyevent 4
  start_main --ei tab 5
  adb shell input swipe 540 1500 540 900 300
  shot 96-share-buttons 2
  # ৬) ফোল্ডার, কেটে গিয়ে আবার শুরু, মেসেজ, আর অন্য অ্যাপ থেকে "Share"
  adb shell am force-stop $PKG; adb logcat -c
  start_main --es test_lang bn --es test_theme light --es test_share_receive ABCD2345 --ei tab 5
  wait_log "SHARE receiving" 40 || log "SHARE SERVER NOT SEEN"
  adb forward tcp:6811 tcp:6801
  node android/ci/wireferry.js > /tmp/wf.log 2>&1
  cat /tmp/wf.log | tee -a "$REPORT"
  shot 100-message-history 4
  N=$(adb shell "ls /sdcard/Download/SmartDM/trip/inner | wc -l" | tr -d '\r ')
  A=$(sha256sum /tmp/wf/resume.bin | cut -d' ' -f1)
  B=$(adb shell "sha256sum /sdcard/Download/SmartDM/resume.bin" | cut -d' ' -f1)
  if [ "$N" = "60" ] && grep -q "FOLDER 60 60" /tmp/wf.log; then log "FOLDER RECEIVE OK"; else log "FOLDER RECEIVE FAILED: $N"; FAIL=1; fi
  if [ "$A" = "$B" ] && grep -q "RESUMED true true" /tmp/wf.log; then log "RESUME OK"; else log "RESUME FAILED"; FAIL=1; fi
  if wait_log "SHARE message from=Office-PC" 5 && grep -q "TEXT true" /tmp/wf.log; then log "MESSAGE OK"; else log "MESSAGE FAILED"; FAIL=1; fi
  adb shell am force-stop $PKG; adb logcat -c
  ID=$(adb shell content query --uri content://media/external/images/media --projection _id | head -1 | sed 's/.*_id=//' | tr -d '\r ')
  adb shell am start -W -n $PKG/.MainActivity -a android.intent.action.SEND -t image/png --eu android.intent.extra.STREAM content://media/external/images/media/$ID --grant-read-uri-permission > /dev/null
  shot 101-shared-from-other-app 5
  adb logcat -d -s AndroidRuntime:E | grep -q smartdm && { log "SHARE INTENT CRASHED"; FAIL=1; } || log "SHARE INTENT OPENED"
  adb shell input swipe 540 1700 540 500 300
  shot 102-send-page-more 3
  # ৭) ফাইল নেওয়ার আগে "নেব": ফোনে বোতাম না চাপলে কিছু আসে না
  adb shell am force-stop $PKG; adb logcat -c
  start_main --es test_lang en --es test_theme light --es test_share_receive ABCD2345 --ez test_share_ask true --ei tab 5
  wait_log "SHARE receiving" 40 || log "SHARE SERVER NOT SEEN"
  adb forward tcp:6811 tcp:6801
  node -e "const s=require('./src/share');(async()=>{const f=[{name:'asked.bin',size:7340039}];console.log('offer',await s.offer('127.0.0.1:6811','ABCD2345','ask1',f))})()" > /tmp/ask.log 2>&1 &
  S1=$!
  wait_log "SHARE asked" 20; shot 103-take-ask 2
  tap_text "^decline$" 20; wait $S1
  if grep -q "offer declined" /tmp/ask.log; then log "DECLINE OK"; else log "DECLINE FAILED: $(cat /tmp/ask.log)"; FAIL=1; fi
  node -e "const s=require('./src/share');(async()=>{const f=[{name:'asked.bin',size:7340039}];console.log('offer',await s.offer('127.0.0.1:6811','ABCD2345','ask2',f));console.log('sent',await s.sendFile('127.0.0.1:6811','ABCD2345','/tmp/pc to phone.bin',()=>{},{batch:'ask2',index:0}))})()" > /tmp/ask.log 2>&1 &
  S1=$!
  sleep 3; tap_text "^accept$" 20; wait $S1
  if grep -q "offer true" /tmp/ask.log && grep -q "sent true" /tmp/ask.log; then log "ACCEPT OK"; else log "ACCEPT FAILED: $(cat /tmp/ask.log)"; FAIL=1; fi
  # ৮) ডিভাইস অ্যাক্সেস: PC ঢোকে ফোনে (ফোনে অনুমতি), তারপর ফোন ঢোকে PC-তে
  adb shell am force-stop $PKG; adb logcat -c
  adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
  adb shell mkdir -p /sdcard/Download
  start_main --es test_lang en --es test_theme light --ei tab 5
  shot 104-share-home 3
  start_main --ez test_access_on true --ei tab 5
  wait_log "ACCESS on" 30 || log "ACCESS NOT ON"
  shot 105-access-on 3
  adb forward tcp:6814 tcp:6804
  node android/ci/access.js client > /tmp/acc.log 2>&1 &
  S1=$!
  wait_log "ACCESS asked" 30; shot 106-access-ask 2
  tap_text "^allow$" 20
  sleep 3; tap_text "^allow$" 20
  for i in $(seq 1 60); do grep -q "PC IN PHONE OK" /tmp/acc.log && break; sleep 1; done
  shot 107-access-live 2
  tap_text "stop access for office-pc" 20
  wait $S1
  if grep -q "TWO AT ONCE OK" /tmp/acc.log && grep -q "SECOND STILL ON" /tmp/acc.log; then log "TWO DEVICES IN PHONE OK"; else log "TWO DEVICES IN PHONE FAILED: $(cat /tmp/acc.log)"; FAIL=1; fi
  if grep -q "PC IN PHONE OK" /tmp/acc.log && grep -q "CUT closed" /tmp/acc.log; then log "PC TO PHONE ACCESS OK"; else log "PC TO PHONE ACCESS FAILED: $(cat /tmp/acc.log)"; FAIL=1; fi
  node android/ci/access.js host > /tmp/acch.log 2>&1 &
  SRV=$!
  sleep 2
  adb logcat -c
  start_main --es test_access_open "10.0.2.2:6815"
  if wait_log "ACCESS list" 40 && grep -q "ASK " /tmp/acch.log; then log "PHONE TO PC ACCESS OK"; else log "PHONE TO PC ACCESS FAILED: $(cat /tmp/acch.log) $(adb logcat -d -s SmartDM:* | grep ACCESS | tail -3 | cut -c1-200)"; FAIL=1; fi
  tap_text "desktop" 20; sleep 2; tap_text "from-pc" 10
  shot 108-access-browse 2
  tap_text "^download \(1\)" 10
  if wait_log "ACCESS job 1 downloaded" 40; then log "PHONE DOWNLOAD FROM PC OK"; else log "PHONE DOWNLOAD FROM PC FAILED: $(adb logcat -d -s SmartDM:* | grep ACCESS | tail -3 | cut -c1-200)"; FAIL=1; fi
  shot 109-access-downloaded 2
  # ফোন একসাথে দুটো যন্ত্রে
  node android/ci/access.js host 6816 > /tmp/acch2.log 2>&1 &
  SRV2=$!
  sleep 2
  adb logcat -c
  start_main --es test_access_open "10.0.2.2:6816"
  wait_log "ACCESS list" 40 || log "SECOND HOST NOT SEEN"
  start_main --ei tab 5
  for i in 1 2 3 4; do adb shell input swipe 540 1700 540 600 300; sleep 1; dump; grep -q "Open My-Laptop" /tmp/ui.xml && grep -q "Open Office-PC" /tmp/ui.xml && break; done
  shot 110-two-devices 2
  dump
  if grep -q "Open Office-PC" /tmp/ui.xml && grep -q "Open My-Laptop" /tmp/ui.xml; then log "PHONE HOLDS TWO DEVICES OK"; else log "PHONE HOLDS TWO DEVICES FAILED"; FAIL=1; fi
  # স্ক্রিন দেখা আর চালানো
  adb shell settings put secure enabled_accessibility_services $PKG/$PKG.ControlService
  adb shell settings put secure accessibility_enabled 1
  adb shell am force-stop $PKG; sleep 2
  adb shell settings put secure enabled_accessibility_services $PKG/$PKG.ControlService
  start_main --es test_lang en --ez test_access_on true --ei tab 5; sleep 5
  adb shell input swipe 540 1700 540 700 300; sleep 2
  adb shell pm grant $PKG android.permission.RECORD_AUDIO
  for P in READ_SMS SEND_SMS READ_PHONE_STATE CALL_PHONE ANSWER_PHONE_CALLS; do adb shell pm grant $PKG android.permission.$P; done
  adb shell cmd notification allow_listener $PKG/$PKG.NotifyService
  adb emu sms send 5551234 "smartdm test sms"
  tap_text "^allow screen viewing" 20
  sleep 2
  dump
  if grep -q "A single app" /tmp/ui.xml; then tap_text "^a single app" 5; tap_text "^entire screen" 5; fi
  tap_text "^(start now|start)$" 10
  wait_log "SCREEN on" 20
  adb shell pm grant $PKG android.permission.CAMERA
  adb shell input swipe 540 1700 540 900 300; sleep 2
  tap_text "^allow camera viewing" 20
  wait_log "CAMERA allowed" 20
  adb shell input swipe 540 1700 540 900 300; sleep 2
  tap_text "^turn on$" 20
  adb forward tcp:6814 tcp:6804 > /dev/null
  adb logcat -c
  node android/ci/screen.js "$OUT" > /tmp/screen.log 2>&1 &
  SCR=$!
  wait_log "ACCESS asked" 30; sleep 3
  for i in 1 2 3 4 5; do adb shell input swipe 540 600 540 1800 200; sleep 1; done   # অনুমতির কার্ড পাতার উপরে থাকে
  shot 110b-screen-ask 2; tap_text "^allow$" 20; shot 110c-screen-after-allow 1
  wait $SCR
  cat /tmp/screen.log | tee -a "$REPORT"
  if grep -q "^PHONE OK" /tmp/screen.log && grep -q "^OPEN OK" /tmp/screen.log && grep -q "^DIAL CODE BLOCKED" /tmp/screen.log; then log "PC READS PHONE AND OPENS APPS OK"; else log "PHONE BRIDGE FAILED: $(adb logcat -d -s SmartDM:* | grep PHONE | tail -3 | cut -c1-200)"; FAIL=1; fi
  if grep -q "^AUDIO OK" /tmp/screen.log; then log "PC GETS PHONE SOUND OK"; else log "AUDIO FAILED: $(adb logcat -d -s SmartDM:* | grep audio | tail -3 | cut -c1-200)"; FAIL=1; fi
  if [ "$(grep -c "^CAMERA OK" /tmp/screen.log)" = 2 ]; then log "PC SEES PHONE CAMERA OK"; else log "CAMERA FAILED: $(adb logcat -d -s SmartDM:* | grep CAMERA | tail -4 | cut -c1-200)"; FAIL=1; fi
  if grep -q "CONTROL OK" /tmp/screen.log; then log "PC SEES AND CONTROLS PHONE OK"; else log "SCREEN FAILED: $(adb logcat -d -s SmartDM:* | grep -E 'SCREEN|ACCESS' | tail -5 | cut -c1-200)"; FAIL=1; fi
  kill $SRV $SRV2 2>/dev/null
  log "---- SmartDM share log ----"
  adb logcat -d -s SmartDM:* | grep SHARE | cut -c1-300 | tee -a "$REPORT"
  finish
fi

# একসাথে বাছা, সাজানো, সম্পন্ন পরিষ্কার, নাম বদলানো আর ZIP নিজে খোলা
if [ "$SUITE" = "six" ]; then
  python3 android/ci/six-files.py /tmp/six
  python3 -m http.server 8098 --directory /tmp/six > /tmp/six.log 2>&1 &
  SRV=$!
  adb shell settings put global hide_error_dialogs 1
  # পুরনো XML থেকে ভুল জায়গায় চাপ না পড়ে: প্রতিবার মুছে নতুন করে নেওয়া
  dump() { rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -v "dumped to" | tee -a "$REPORT"; adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1; }
  tap_text() {
    for i in $(seq 1 30); do
      dump
      XY=$(python3 -I android/ci/find-text.py "$1" /tmp/ui.xml)
      if [ -n "$XY" ]; then adb shell input tap $XY; log "tapped '$1'"; sleep 1; return 0; fi
      sleep 1
    done
    log "NOT FOUND on screen: $1"; FAIL=1; return 1
  }
  check() { if eval "$2"; then log "$1 OK"; else log "$1 FAILED"; FAIL=1; fi; }
  D=/sdcard/Download/SmartDM
  count() { adb logcat -d -s SmartDM:* | grep -cE "$1"; }
  wait_count() { for i in $(seq 1 "$3"); do [ "$(count "$1")" -ge "$2" ] && return 0; sleep 1; done; return 1; }
  start_main --es test_theme dark --es test_lang bn --ei tab 0; sleep 20
  get() { share "http://10.0.2.2:8098/$1" --ez test_autostart true; }
  get pack.zip; check "UNZIP" 'wait_log "UNZIP ok" 90'
  check "UNZIP FILES" '[ "$(adb shell cat $D/pack/a.txt)" = hello ] && [ "$(adb shell cat $D/pack/sub/b.txt)" = world ]'
  get pack.zip; check "UNZIP SECOND" 'wait_count "UNZIP ok" 2 90'
  check "UNZIP NEW FOLDER" 'adb shell ls "\"$D/pack (1)/a.txt\""'
  get evil.zip; check "UNSAFE ZIP REFUSED" 'wait_log "UNZIP failed id=[0-9]+ why=1" 90'
  check "NOTHING WRITTEN OUTSIDE" '! adb shell ls /sdcard/Download/evil.txt $D/evil.txt $D/evil/ok.txt 2>/dev/null | grep -q .'
  get file2.bin; check "FILE ONE" 'wait_count "DONE id=" 4 90'; sleep 3; get file10.bin; check "FILE TWO" 'wait_count "DONE id=" 5 90'
  start_main --es test_rename "'file2.bin|renamed.bin'"
  check "RENAME" 'wait_log "RENAMED id=[0-9]+ name=renamed.bin" 30 && adb shell ls $D/renamed.bin && ! adb shell ls $D/file2.bin 2>/dev/null | grep -q .'
  S10=$(adb shell stat -c %s $D/file10.bin | tr -d "\r")
  start_main --es test_rename "'renamed.bin|file10.bin'"
  check "RENAME REFUSES EXISTING" 'wait_log "RENAME refused" 30 && adb shell ls $D/renamed.bin && [ "$(adb shell stat -c %s $D/file10.bin | tr -d "\r")" = "$S10" ]'
  start_main --ei tab 0; shot 80-six-list 3
  tap_text "^সাজান"; shot 81-six-sort-menu 2; tap_text "^নাম: ক থেকে"; shot 82-six-sorted-name 3
  tap_text "^বাছুন$"; tap_text "^সব বাছুন$"; shot 83-six-selected 2
  tap_text "^বাতিল$"; tap_text "^সম্পন্ন পরিষ্কার"; shot 84-six-clear-ask 2; tap_text "^(ঠিক আছে|ওকে|OK)$"; shot 85-six-cleared 3
  check "FILES KEPT AFTER CLEAR" 'adb shell ls $D/renamed.bin $D/file10.bin $D/pack.zip'
  adb shell ls -R $D | tee -a "$REPORT"
  log "---- SmartDM log ----"
  adb logcat -d -s SmartDM:* | cut -c1-300 | tee -a "$REPORT"
  kill $SRV 2>/dev/null
  finish
fi

if [ "$SUITE" = "orb" ]; then
  adb shell settings put global hide_error_dialogs 1   # ইমুলেটরের নিজের "isn't responding" জানালা যেন ছবি না ঢাকে
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
  adb shell am force-stop com.google.android.apps.nexuslauncher; sleep 8
  start_main --es test_theme dark --es test_lang bn --ei tab 0
  sleep 3
  adb shell screenrecord --time-limit 40 /sdcard/orb.mp4 &
  REC=$!
  sleep 1
  share "https://proof.ovh.net/files/10Mb.dat" --ez test_autostart true --ei test_limit_kb 512
  shot 30-orb-eating 0
  shot 31-orb-riding 6
  start_main --ez test_pause_all true; start_main --ez test_open_detail true; shot 32-orb-paused 3
  adb shell input keyevent 4
  start_main --ez test_resume_all true; start_main --ez test_open_detail true; shot 33-orb-resumed 2
  if wait_log "DONE id=" 60; then log "orb download done"; else log "ORB DOWNLOAD NOT DONE"; FAIL=1; fi
  shot 34-orb-done 3
  wait $REC; adb pull /sdcard/orb.mp4 "$OUT/orb.mp4" >/dev/null && log "recording saved"
  CR=$(adb logcat -d | grep -c "FATAL EXCEPTION"); log "crashes: $CR"; [ "$CR" = "0" ] || FAIL=1
  exit $FAIL
fi

# ব্রাউজারের বৈধ টরেন্ট উৎস: শুরুর পাতা, প্রতিটা সাইট, ম্যাগনেট আর .torrent চাপলে কী হয়
if [ "$SUITE" = "bt" ]; then
  adb shell settings put global hide_error_dialogs 1
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
  dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1; }
  tap_text() {
    for i in $(seq 1 20); do
      dump
      XY=$(python3 -I - "$1" /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
pat = re.compile(sys.argv[1], re.I)
try: root = ET.parse(sys.argv[2]).getroot()
except Exception: sys.exit(0)
for n in root.iter('node'):
    t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if pat.search(t.strip()):
        a, b, c, d = map(int, re.findall(r'\d+', n.get('bounds')))
        if c > a and d > b:
            print((a + c) // 2, (b + d) // 2); break
PY
)
      if [ -n "$XY" ]; then adb shell input tap $XY; log "tapped '$1'"; return 0; fi
      sleep 1
    done
    log "NOT FOUND on screen: $1"; return 1
  }
  start_main --es test_theme dark --es test_lang bn --ei tab 1
  sleep 25
  shot 70-browser-home-torrent 8
  # আসল সাইটগুলো ভেতরের ব্রাউজারে কেমন খোলে
  n=0
  for u in https://ubuntu.com/download/alternative-downloads https://cdimage.debian.org/debian-cd/current/amd64/bt-cd/ https://fedoraproject.org/torrents/ https://archlinux.org/download/ https://webtorrent.io/free-torrents https://archive.org/details/prelinger; do
    n=$((n+1)); start_main --es open_url "$u"; shot "72-site-$n" 15
  done
  # আসল সাইটের লিংকে চাপলে "নতুন ডাউনলোড" টরেন্ট হিসেবে খোলে কিনা (নামানো শুরু করা হয় না)
  real_tap() {   # real_tap <name> <url> <link text>
    start_main --es open_url "$2"; sleep 14
    if tap_text "$3"; then
      sleep 6; dump
      if grep -qE "BitTorrent|টরেন্ট" /tmp/ui.xml && adb shell dumpsys activity activities | grep -m1 -E "ResumedActivity" | grep -q AddActivity; then log "REAL $1 OK"; else log "REAL $1 FAILED"; fi
      shot "74-$1" 1; adb shell input keyevent 4
    fi
  }
  real_tap fedora https://fedoraproject.org/torrents/ 'Budgie-Live.*torrent'
  real_tap arch https://archlinux.org/download/ '^Torrent for'
  real_tap magnet https://webtorrent.io/free-torrents 'magnet link'
  # আসল টরেন্ট চেপে নামানো: WebTorrent-এর পাতার Sintel (খোলা লাইসেন্স)
  start_main --es open_url "https://webtorrent.io/free-torrents"
  sleep 12
  dump; log "links seen: $(grep -oE '(text|content-desc)="[^"]*(orrent|agnet|Sintel)[^"]*"' /tmp/ui.xml | head -12 | tr '\n' ' ')"
  share "https://webtorrent.io/torrents/sintel.torrent" --ez test_autostart true
  if wait_log "DONE id=[0-9]+ kind=2 " 420; then log "REAL TORRENT OK: $(adb logcat -d -s SmartDM:* | grep -E 'DONE id=[0-9]+ kind=2' | tail -1 | cut -c1-200)"; else log "REAL TORRENT NOT DONE: $(adb logcat -d -s SmartDM:* | grep -E 'ERROR|FAILED|aria2' | tail -3 | cut -c1-200)"; fi
  start_main --ei tab 0
  shot 73-downloads 5
  finish
fi

# ভেতরের ব্রাউজার: ভাসমান বোতাম (লুকানো, টেনে সরানো), অ্যাপ-লিংক, পুরো পর্দা, সাইটের নিজের লগইন, Google-এর নোট
if [ "$SUITE" = "browser" ]; then
  adb shell settings put global hide_error_dialogs 1
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
  python3 android/ci/browser-server.py 8098 > /tmp/web.log 2>&1 &
  SRV=$!
  B=http://10.0.2.2:8098
  adb shell settings put secure immersive_mode_confirmations confirmed   # "Viewing full screen" বাক্স যেন না আসে
  sleep 2
  node() {   # node <content-desc/text regex> → "x y" (মাঝখান), না থাকলে খালি
    rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml
    timeout 60 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    [ -f /tmp/ui.xml ] && python3 android/ci/find-node.py /tmp/ui.xml "$1"
  }
  tap_node() { for i in 1 2 3 4 5; do XY=$(node "$1"); [ -n "$XY" ] && { adb shell input tap $XY; log "tapped $1 at $XY"; return; }; sleep 2; done; log "NOT FOUND: $1 in $(grep -oE '(text|content-desc)="[^"]+"' /tmp/ui.xml | tr '\n' ' ' | cut -c1-300)"; }
  check() { if eval "$2"; then log "$1 OK"; else log "$1 FAILED"; FAIL=1; fi; }
  start_main --es test_theme dark --es test_lang en --es open_url "$B/media"; sleep 25
  start_main --es open_url "$B/media?2"; sleep 10
  shot 80-fab 1
  P1=$(node "Download found media"); check "FAB SHOWN" '[ -n "$P1" ]'
  adb shell input swipe 300 1700 300 500 300; adb shell input swipe 300 1700 300 500 300; sleep 2
  shot 81-fab-hidden 1
  check "FAB HIDES ON SCROLL" '[ -z "$(node "Download found media")" ]'
  adb shell input swipe 300 500 300 1600 300; sleep 2
  P2=$(node "Download found media"); check "FAB COMES BACK" '[ -n "$P2" ]'
  adb shell input draganddrop $P2 200 600 1200; sleep 2
  P3=$(node "Download found media"); shot 82-fab-dragged 1
  check "FAB DRAGGED ($P2 -> $P3)" '[ -n "$P3" ] && [ "${P3%% *}" -lt 350 ]'
  start_main --es open_url "$B/media?3"; sleep 8
  P4=$(node "Download found media"); check "FAB POSITION KEPT ($P4)" '[ -n "$P4" ] && [ "${P4%% *}" -lt 350 ]'
  adb shell input tap $P4; sleep 5
  check "FAB TAP OPENS ADD" 'adb shell dumpsys activity activities | grep -m1 ResumedActivity | grep -q AddActivity'
  adb shell input keyevent 4; sleep 2
  start_main --es open_url "$B/redirect"; sleep 10
  shot 83-intent-redirect 1
  check "INTENT REDIRECT STAYS IN APP" 'grep -q "GET /fallback" /tmp/web.log && adb shell dumpsys activity activities | grep -m1 ResumedActivity | grep -q MainActivity'
  start_main --es open_url "$B/market"; sleep 8
  check "STORE REDIRECT STAYS IN APP" 'adb shell dumpsys activity activities | grep -m1 ResumedActivity | grep -q MainActivity'
  start_main --es open_url "$B/login"; sleep 8
  sleep 4
  shot 84-site-login 1
  check "SITE LOGIN KEEPS COOKIE" 'grep -q "LOGGED IN" /tmp/web.log'
  start_main --es open_url "https://accounts.google.com/"; sleep 10
  shot 85-google-note 1
  check "GOOGLE NOTE" '[ -n "$(node "Open in Chrome")" ]'
  start_main --ez test_full true --es open_url "$B/media?4"; sleep 10
  shot 86-full-screen 1
  check "NO FAB IN FULL SCREEN" '[ -z "$(node "Download found media")" ]'
  adb shell input keyevent 4; sleep 2
  start_main --es open_url "$B/video"; sleep 8
  tap_node "Go fullscreen"; sleep 5
  shot 87-video-full-screen 1
  check "VIDEO FULL SCREEN" 'adb logcat -d -s SmartDM:* | grep -q "BROWSER fullscreen video" && [ -z "$(node "Download found media")" ]'
  adb shell input keyevent 4; sleep 3
  start_main --es test_theme light --es test_lang bn --es open_url "$B/media?5"; sleep 10
  shot 88-fab-light-bn 1
  kill $SRV 2>/dev/null
  finish
fi

# থাম্বনেইল, ডাউনলোডের অবস্থা আর সেভ ফোল্ডার
if [ "$SUITE" = "files" ]; then
  # ইমুলেটরের নিজের "Pixel Launcher isn't responding" জানালা যেন কিছু না আটকায়
  adb shell settings put global hide_error_dialogs 1
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
  adb shell am force-stop com.google.android.apps.nexuslauncher; sleep 15
  # পর্দায় লেখা খুঁজে চাপা (uiautomator)
  tap_text() {
    for i in $(seq 1 "${2:-15}"); do
      adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
      adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1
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
      if [ -n "$XY" ]; then adb shell input tap $XY; log "tapped '$1'"; return 0; fi
      sleep 1
    done
    log "NOT FOUND on screen: $1"; return 1
  }
  done_count() { adb logcat -d -s SmartDM:* | grep -c "DONE id="; }
  wait_done() { for i in $(seq 1 "$2"); do [ "$(done_count)" -ge "$1" ] && return 0; sleep 1; done; log "ONLY $(done_count) DONE, wanted $1"; FAIL=1; return 1; }
  start_main --es test_theme dark --es test_lang bn --ei tab 0
  sleep 8
  wait_log "YT update" 120   # ভিডিও ইঞ্জিন আপডেট হওয়ার মাঝখানে লিংক দিলে ব্যর্থ হয়
  # চলার সময়: ভিডিও ফাইল (ধীরে) আর একটা ভিডিও সাইট
  share "https://archive.org/download/Popeye_forPresident/Popeye_forPresident_512kb.mp4" --ez test_autostart true --ei test_limit_kb 700
  sleep 3; adb shell input keyevent 4
  share "https://archive.org/details/Popeye_forPresident" --ez test_autostart true --es test_quality 360 --ei test_limit_kb 200
  wait_log "INFO (ok|failed) url=https://archive.org/details/Popeye_forPresident" 120; sleep 3; adb shell input keyevent 4
  start_main --ei tab 0
  shot 50-list-downloading 14
  adb shell cmd statusbar expand-notifications
  shot 51-notification-downloading 3
  adb shell cmd statusbar collapse
  start_main --ez test_open_detail true
  shot 52-detail-downloading 4
  adb shell input keyevent 4
  wait_done 1 240
  shot 53-banner-done 1
  wait_done 2 400
  # ছবি, PDF, গান
  share "https://www.gstatic.com/webp/gallery/1.jpg" --ez test_autostart true; sleep 3; adb shell input keyevent 4
  share "https://raw.githubusercontent.com/mozilla/pdf.js/master/web/compressed.tracemonkey-pldi-09.pdf" --ez test_autostart true; sleep 3; adb shell input keyevent 4
  share "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3" --ez test_autostart true; sleep 3; adb shell input keyevent 4
  wait_done 5 300
  start_main --ei tab 0
  shot 54-list-done-thumbnails 5
  adb shell cmd statusbar expand-notifications
  shot 55-notifications-done 3
  adb shell cmd statusbar collapse
  start_main --ez test_open_detail true
  shot 56-detail-done 3
  adb shell input keyevent 4
  log "$(adb logcat -d -s SmartDM:* | grep THUMB | cut -c1-200)"
  [ "$(adb logcat -d -s SmartDM:* | grep THUMB | awk '{for(i=1;i<=NF;i++) if($i~/^id=/) print $i}' | sort -u | wc -l)" -ge 4 ] && log "THUMBNAILS OK" || { log "THUMBNAILS MISSING"; FAIL=1; }
  # অন্য ফোল্ডার বাছা: সেটিংসে, তারপর সেখানে ডাউনলোড
  adb shell mkdir -p /sdcard/Download/MyVideos
  start_main --es test_pick_savedir "Download/MyVideos" --ei tab 3
  shot 57-folder-picker 5
  tap_text "use this folder" 20; tap_text "^allow$" 15
  sleep 2
  shot 58-settings-folder 2
  share "https://proof.ovh.net/files/1Mb.dat"
  shot 59-new-download-folder-row 8
  tap_text "বদলান" 10 && shot 60-folder-choice 2
  adb shell input keyevent 4; adb shell input keyevent 4
  N=$(done_count)
  share "https://proof.ovh.net/files/1Mb.dat" --ez test_autostart true
  wait_done $((N + 1)) 180
  F=$(adb shell ls /sdcard/Download/MyVideos/ | tr -d '\r' | tr '\n' ' ')
  if echo "$F" | grep -qi "1mb"; then log "CUSTOM FOLDER OK ($F)"; else log "CUSTOM FOLDER EMPTY ($F)"; FAIL=1; fi
  shot 61-detail-custom-folder 2
  # ফোল্ডার মুছে গেলেও ফাইল হারায় না: ডিফল্টে যায়
  adb shell rm -rf /sdcard/Download/MyVideos
  N=$(done_count)
  share "https://www.gstatic.com/webp/gallery/2.jpg" --ez test_autostart true
  wait_done $((N + 1)) 120
  if adb shell ls /sdcard/Download/SmartDM/ | grep -q "2.jpg"; then log "FALLBACK OK"; else log "FALLBACK FILE MISSING: $(adb logcat -d -s SmartDM:* | grep -E 'SAVEDIR|DONE' | tail -3 | cut -c1-200)"; FAIL=1; fi
  start_main --es test_theme light --ei tab 0
  shot 62-list-light 5
  CR=$(adb logcat -d | grep -c "FATAL EXCEPTION"); log "crashes: $CR"; [ "$CR" = "0" ] || FAIL=1
  adb logcat -d -s SmartDM:* | cut -c1-300 >> "$REPORT"
  adb logcat -d > "$OUT/logcat.txt"
  log "result FAIL=$FAIL"
  exit $FAIL
fi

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
# ৫ক. নতুন সুবিধা: ভিডিওর একটা অংশ (৫-১৫ সেকেন্ড) আর MP3-তে কভার ছবি
command -v ffprobe >/dev/null || sudo apt-get install -y -qq ffmpeg >/dev/null 2>&1 || true
last_done() { adb logcat -d -s SmartDM:* | grep -E "DONE id=[0-9]+ kind=1" | tail -1 | sed -n 's/.* uri=\(content:[^ ]*\).*/\1/p' | tr -d '\r'; }
pull_uri() { adb exec-out content read --uri "$1" > "$2" 2>/dev/null && [ -s "$2" ]; }
ARCH="https://archive.org/details/Popeye_forPresident"
N0=$(adb logcat -d -s SmartDM:* | grep -cE "DONE id=[0-9]+ kind=1")
share "$ARCH" --ez test_autostart true --es test_quality 360 --es test_cut 5-15
for i in $(seq 1 180); do [ "$(adb logcat -d -s SmartDM:* | grep -cE "DONE id=[0-9]+ kind=1")" -gt "$N0" ] && break; sleep 1; done
adb shell input keyevent 4
NM=$(last_done); log "cut file: $NM"
if [ -n "$NM" ] && pull_uri "$NM" /tmp/cut.mp4 && command -v ffprobe >/dev/null; then
  D=$(ffprobe -v error -show_entries format=duration -of csv=p=0 /tmp/cut.mp4 | cut -d. -f1)
  log "cut duration=${D}s"
  if [ -n "$D" ] && [ "$D" -ge 8 ] && [ "$D" -le 14 ]; then log "CUT OK"; else log "CUT CHECK FAILED"; fi
else log "cut not checked"; fi
N0=$(adb logcat -d -s SmartDM:* | grep -cE "DONE id=[0-9]+ kind=1")
share "$ARCH" --ez test_autostart true --es test_quality mp3
for i in $(seq 1 240); do [ "$(adb logcat -d -s SmartDM:* | grep -cE "DONE id=[0-9]+ kind=1")" -gt "$N0" ] && break; sleep 1; done
adb shell input keyevent 4
NM=$(last_done); log "mp3 file: $NM"
if [ -n "$NM" ] && pull_uri "$NM" /tmp/song.mp3 && command -v ffprobe >/dev/null; then
  ffprobe -v error -show_entries stream=codec_type,codec_name:format_tags=title,artist -of compact /tmp/song.mp3 | tee -a "$REPORT"
  if ffprobe -v error -show_entries stream=codec_name -of csv=p=0 /tmp/song.mp3 | grep -qE "mjpeg|png"; then log "MP3 COVER OK"; else log "MP3 COVER MISSING"; fi
else log "mp3 not checked"; fi

start_main --ei tab 0
shot 15-downloads-videos-dark 4
# একসাথে অনেক লিংক (শেয়ার করা লেখায় ৩টা)
share "এগুলো নামান https://proof.ovh.net/files/1Mb.dat https://archive.org/details/Popeye_forPresident https://proof.ovh.net/files/10Mb.dat"
shot 17-linklist-dark 6
adb shell input keyevent 4
# অ্যাপের ভেতরে খোঁজা
start_main --es test_search "popeye cartoon"
shot 18-search-dark 45
adb shell input keyevent 4
# ব্রাউজারের শুরুর পাতা: খোঁজার ঘর আর নতুন সাইটগুলো
start_main --ei tab 1
shot 18b-browser-sites-dark 6
adb shell input swipe 540 1700 540 700 400
shot 18c-browser-sites-more-dark 2
# সেটিংসের নতুন অংশ (ব্রাউজার ও গোপনীয়তা, চ্যানেলে নজর)
start_main --ei tab 3
adb shell input swipe 540 1800 540 300 300
adb shell input swipe 540 1800 540 300 300
adb shell input swipe 540 1800 540 300 300
shot 19-settings-new-dark 2
# গোপন ফোল্ডার: PIN 1234, একটা ফাইল ভেতরে রেখে "গোপন" তালিকা
start_main --ei tab 0 --ez test_vault true
shot 20-vault-dark 8
if adb logcat -d | grep -q "vault"; then :; fi
start_main --ei tab 0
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

# ৬. ব্রাউজার আর প্লেয়ার
start_main --es test_open history --ei test_kind 0 --ei tab 0
shot 27-history-web-dark 4
adb shell input keyevent 4
app_tests

# ৭. ইংরেজি
start_main --es test_lang en --ei tab 0
shot 16-downloads-en-dark 4
finish
