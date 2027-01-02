"""চারটা ইমুলেটর ফোন: প্রত্যেকে বাকি তিনটায় যুক্ত, ফাইল নামানো, একসাথে কয়েকটায় পাঠানো আর কয়েকটা থেকে নেওয়া।
ইমুলেটররা একে অন্যকে রানারের মাধ্যমে পায়: 10.0.2.2:<পোর্ট> → adb forward → অন্য ফোন।"""
import hashlib, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], sys.argv[2]
PKG = 'com.mohammadia.smartdm'
PHONES = ['emulator-%d' % p for p in (5554, 5556, 5558, 5560)]
os.makedirs(OUT, exist_ok=True)
REPORT = open(os.path.join(OUT, 'report.txt'), 'w')
FAIL = []


def say(*a):
    line = ' '.join(str(x) for x in a)
    print(line, flush=True)
    REPORT.write(line + '\n')
    REPORT.flush()


def check(name, ok, extra=''):
    say(name, 'OK' if ok else 'FAILED ' + extra)
    if not ok:
        FAIL.append(name)


def adb(i, *a, timeout=180):
    return subprocess.run(['adb', '-s', PHONES[i], *a], capture_output=True, text=True, timeout=timeout).stdout


def start(i, *extras):
    adb(i, 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity', *extras)


def logs(i):
    return adb(i, 'logcat', '-d', '-s', 'SmartDM:*')


def wait_log(i, pattern, seconds=60):
    end = time.time() + seconds
    while time.time() < end:
        if re.search(pattern, logs(i)):
            return True
        time.sleep(1)
    return False


def nodes(i):
    adb(i, 'shell', 'rm', '-f', '/sdcard/ui.xml')
    adb(i, 'shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
    try:
        root = ET.fromstring(adb(i, 'exec-out', 'cat', '/sdcard/ui.xml'))
    except ET.ParseError:
        return []
    out = []
    for n in root.iter('node'):
        text = (n.get('text') or '').strip()
        a, b, c, d = map(int, re.findall(r'\d+', n.get('bounds')))
        if text and c > a and d > b:
            out.append((text, (a + c) // 2, (b + d) // 2))
    return out


def tap(i, pattern, seconds=40, scroll=False):
    end = time.time() + seconds
    while time.time() < end:
        now = nodes(i)
        for text, x, y in now:
            if re.search(pattern, text, re.I) and y < 2050:   # নিচের মেনুর আড়ালে থাকলে আগে স্ক্রল
                adb(i, 'shell', 'input', 'tap', str(x), str(y))
                time.sleep(1)
                return True
        for text, x, y in now:
            if text in ('Wait', 'Close app'):   # ধীর ইমুলেটরের "isn't responding"
                adb(i, 'shell', 'input', 'keyevent', '4')
        if scroll:
            adb(i, 'shell', 'input', 'swipe', '540', '1500', '540', '900', '400')
        time.sleep(1)
    say('NOT FOUND on phone', i + 1, pattern, [t for t, _, _ in nodes(i)][:30])
    FAIL.append('tap ' + pattern)
    return False


def shot(i, name):
    with open(os.path.join(OUT, name + '.png'), 'wb') as f:
        f.write(subprocess.run(['adb', '-s', PHONES[i], 'exec-out', 'screencap', '-p'], capture_output=True).stdout)


def sha(i, path):
    return adb(i, 'shell', "sha256sum '%s'" % path).split(' ')[0].strip()


for i in range(4):
    subprocess.run(['adb', '-s', PHONES[i], 'wait-for-device'], timeout=900)
    end = time.time() + 900
    while adb(i, 'shell', 'getprop', 'sys.boot_completed').strip() != '1':
        if time.time() > end:
            say('BOOT FAILED phone', i + 1)
            sys.exit(1)
        time.sleep(5)
    say('phone', i + 1, 'booted')
time.sleep(30)
for i in range(4):
    adb(i, 'shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1')
    adb(i, 'shell', 'settings', 'put', 'system', 'screen_off_timeout', '1800000')
    adb(i, 'shell', 'svc', 'power', 'stayon', 'true')
    adb(i, 'shell', 'input', 'keyevent', '82')
    check('install %d' % (i + 1), 'Success' in adb(i, 'install', '-r', '-g', APK, timeout=600))
    adb(i, 'shell', 'appops', 'set', PKG, 'MANAGE_EXTERNAL_STORAGE', 'allow')
    adb(i, 'shell', 'mkdir', '-p', '/sdcard/Download')
    adb(i, 'shell', 'head -c %d /dev/urandom > /sdcard/Download/marker-%d.bin' % (3145728 + i, i + 1))
    adb(i, 'forward', 'tcp:%d' % (7001 + i), 'tcp:6804')
    adb(i, 'forward', 'tcp:%d' % (7101 + i), 'tcp:6801')
    start(i, '--es', 'test_lang', 'en', '--es', 'test_theme', 'light', '--ez', 'test_access_on', 'true', '--ei', 'tab', '5')
    check('access on %d' % (i + 1), wait_log(i, 'ACCESS on', 90))

# ১) প্রত্যেকে বাকি তিনটায়: ১২টা সংযোগ, প্রতিটায় অন্য ফোনে "Allow"
links = 0
for i in range(4):
    for j in range(4):
        if i == j:
            continue
        start(j, '--ei', 'tab', '5')
        adb(i, 'logcat', '-c')
        adb(j, 'logcat', '-c')
        start(i, '--es', 'test_access_open', '10.0.2.2:%d' % (7001 + j))
        ok = wait_log(j, 'ACCESS asked', 60) and tap(j, '^allow$') and wait_log(i, r'ACCESS list \d', 60)
        links += bool(ok)
        say('link phone %d -> phone %d' % (i + 1, j + 1), 'ok' if ok else 'FAILED', logs(i)[-300:] if not ok else '')
check('12 LINKS', links == 12, str(links))


def notice(i):
    d = adb(i, 'shell', 'dumpsys', 'notification', '--noredact')
    found = re.findall(r'android\.text=String \(([^)]*-[0-9A-F]{4}[^)]*)\)', d)
    return max((len(re.findall(r'-[0-9A-F]{4}', f)) for f in found), default=0)


# ২) সব সংযোগ একসাথে টিকে আছে, আর প্রতিটা ফোন আরেকটা থেকে ফাইল নামায়
names = []
for i in range(4):
    start(i, '--ei', 'tab', '5')
    time.sleep(3)
    check('phone %d still shares with 3' % (i + 1), notice(i) == 3, str(notice(i)))
    opened = set()
    for _ in range(12):
        opened |= {t[5:] for t, _, _ in nodes(i) if t.startswith('Open ') and re.search(r'-[0-9A-F]{4}$', t)}
        if len(opened) == 3:
            break
        adb(i, 'shell', 'input', 'swipe', '540', '1500', '540', '900', '400')
        time.sleep(1)
    check('phone %d holds 3 named devices' % (i + 1), len(opened) == 3, str(opened))
    names.append(opened)
    shot(i, 'links-phone%d' % (i + 1))
say('names', sorted(set().union(*names)))

for i in range(4):
    start(i, '--ei', 'tab', '5')
    adb(i, 'logcat', '-c')
    if not tap(i, '^Open .*-[0-9A-F]{4}$', 60, scroll=True):
        continue
    ok = tap(i, '^Phone storage$') and tap(i, '^Download$', scroll=True) and tap(i, r'^marker-\d\.bin$')
    picked = [t for t, _, _ in nodes(i) if re.match(r'marker-\d\.bin$', t)]
    ok = ok and tap(i, r'^Download \(1\)$') and wait_log(i, 'ACCESS job 1 downloaded', 60)
    good = ok and picked and sha(i, '/sdcard/Download/SmartDM/' + picked[0]) == sha((int(picked[0][7]) - 1), '/sdcard/Download/' + picked[0])
    check('phone %d downloads from another phone' % (i + 1), bool(good), str(picked))

# ৩) ফোন ১ থেকে বাকি তিনটায় একসাথে পাঠানো (প্রতিটায় "Accept")
for i in range(4):
    adb(i, 'shell', 'am', 'force-stop', PKG)
    adb(i, 'logcat', '-c')


def receive(j):
    adb(j, 'logcat', '-c')
    start(j, '--es', 'test_lang', 'en', '--es', 'test_share_receive', 'ABCD2345', '--ez', 'test_share_ask', 'true', '--ei', 'tab', '5')
    wait_log(j, 'SHARE receiving', 60)


# আগে একবার করে পাঠিয়ে তিনটা যন্ত্রই "আগের যন্ত্র" তালিকায় আনা
for j in (1, 2, 3):
    receive(j)
    adb(0, 'logcat', '-c')
    start(0, '--es', 'test_lang', 'en', '--es', 'test_share_send', "'10.0.2.2:%d|ABCD-2345'" % (7101 + j))
    tap(j, '^accept$', 60)
    check('phone 1 sends to phone %d' % (j + 1), wait_log(0, 'SHARE send finished ok', 90))
for j in (1, 2, 3):
    receive(j)
    adb(j, 'shell', 'rm', '-rf', '/sdcard/Download/SmartDM')
adb(0, 'shell', 'screencap -p /sdcard/Download/to-three.png')
adb(0, 'shell', 'content call --uri content://media --method scan_volume --arg external_primary')
time.sleep(5)
ids = re.findall(r'_id=(\d+)', adb(0, 'shell', 'content query --uri content://media/external/file --projection _id:_display_name --where "_display_name=\'to-three.png\'"'))
adb(0, 'logcat', '-c')
adb(0, 'shell', 'am start -W -n %s/.MainActivity -a android.intent.action.SEND -t image/png --eu android.intent.extra.STREAM content://media/external/images/media/%s --grant-read-uri-permission' % (PKG, ids[-1] if ids else '0'))
time.sleep(5)
ticked = 0
done = set()
for _ in range(15):
    for t, x, y in nodes(0):
        if re.match(r'sdk.*-[0-9A-F]{4}$', t) and t not in done and y < 2050:
            adb(0, 'shell', 'input', 'tap', str(x), str(y))
            done.add(t)
            time.sleep(2)
            break
    else:
        if len(done) >= 3:
            break
        adb(0, 'shell', 'input', 'swipe', '540', '1500', '540', '1000', '400')
        time.sleep(1)
say('ticked', sorted(done))
shot(0, 'three-ticked')
if tap(0, r'^Send to 3 ', 60, scroll=True):
    for j in (1, 2, 3):
        tap(j, '^accept$', 60)
    got = [wait_log(j, 'SHARE got name=to-three.png', 90) for j in (1, 2, 3)]
    check('ONE TO THREE AT ONCE', all(got), str(got))
shot(0, 'sent-to-three')

# ৪) তিন ফোন থেকে ফোন ১-এ একসাথে
receive(0)
for j in (1, 2, 3):
    adb(j, 'shell', 'am', 'force-stop', PKG)
    adb(j, 'logcat', '-c')
for j in (1, 2, 3):
    start(j, '--es', 'test_lang', 'en', '--es', 'test_share_send', "'10.0.2.2:7101|ABCD-2345'")
for n in range(3):
    tap(0, '^accept$', 60)
got = [wait_log(j, 'SHARE send finished ok', 120) for j in (1, 2, 3)]
check('THREE TO ONE AT ONCE', all(got), str(got) + logs(0)[-600:])
say('phone 1 received', adb(0, 'shell', 'ls /sdcard/Download/SmartDM'))
shot(0, 'received-from-three')

for i in range(4):
    crash = adb(i, 'logcat', '-d', '-s', 'AndroidRuntime:E')
    check('no crash on phone %d' % (i + 1), PKG not in crash, crash[-1500:])
say('result', 'FAIL' if FAIL else 'ALL OK', FAIL)
sys.exit(1 if FAIL else 0)
