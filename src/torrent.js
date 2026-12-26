'use strict';
// টরেন্ট ও ম্যাগনেট: আলাদা aria2c প্রোগ্রাম চালিয়ে নামানো (aria2, GPL-2.0, https://aria2.github.io)
const fs = require('fs');
const path = require('path');
const { spawn } = require('child_process');
const dht = require('./dht');

const isTorrent = (u) => /^magnet:\?/i.test(u || '') || /\.torrent(\?|#|$)/i.test(u || '');

function magnetName(u) {
  const m = /[?&]dn=([^&]+)/.exec(u || '');
  if (!m) return '';
  try { return decodeURIComponent(m[1].replace(/\+/g, ' ')); } catch (e) { return ''; }
}

// aria2-এর অবস্থার লাইন, যেমন: [#2089b0 400KiB/33MiB(1%) CN:1 SD:1 DL:115KiB ETA:4m]
const UNIT = { B: 1, KiB: 1024, MiB: 1024 ** 2, GiB: 1024 ** 3, TiB: 1024 ** 4 };
const bytes = (s) => { const m = /^([\d.]+)(B|KiB|MiB|GiB|TiB)?$/.exec(s || ''); return m ? Math.round(+m[1] * UNIT[m[2] || 'B']) : 0; };
function parseStatus(line) {
  const m = /\[#\w+ (\S+?)\/(\S+?)(?:\((\d+)%\))?(?: |\])/.exec(line);
  if (!m) return null;
  const dl = / DL:([\d.]+[KMGT]?i?B?)/.exec(line), cn = / CN:(\d+)/.exec(line), sd = / SD:(\d+)/.exec(line);
  return { done: bytes(m[1]), size: bytes(m[2]), speed: dl ? bytes(dl[1]) : 0, conns: cn ? +cn[1] : 0, seeds: sd ? +sd[1] : 0 };
}

// ফোল্ডারের ভেতরেই আছে কিনা (বাইরের কোনো ফাইল যেন না ছোঁয়া হয়)
const inside = (dir, f) => { const r = path.relative(dir, f); return !!r && !r.startsWith('..') && !path.isAbsolute(r); };

// কানেকশন আর আপলোডের সীমা: না দিলে টরেন্ট পুরো লাইন দখল করে, বাকি সব ধীর হয়
function args({ url, dir, dataDir, headers = {}, limit = 0, proxy = null, entry = null, ftp = null }) {
  const a = ['--dir=' + dir, '--seed-time=0', '--summary-interval=1', '--console-log-level=warn', '--enable-color=false',
    '--file-allocation=none', '--auto-save-interval=10', '--continue=true', '--follow-torrent=mem', '--bt-save-metadata=false',
    '--enable-dht=true', '--dht-file-path=' + path.join(dataDir, 'dht.dat'), '--bt-max-peers=55', '--bt-request-peer-speed-limit=500K', '--max-overall-upload-limit=100K', '--max-connection-per-server=8', '--download-result=hide'];
  if (limit) a.push('--max-overall-download-limit=' + Math.round(limit));
  if (proxy) a.push('--all-proxy=http://' + proxy.host + ':' + proxy.port, ...(proxy.user ? ['--all-proxy-user=' + proxy.user, '--all-proxy-passwd=' + proxy.pass] : []));
  for (const [k, v] of Object.entries(headers)) if (v && !/[\r\n]/.test(k + v)) a.push(`--header=${k}: ${v}`);
  if (entry) a.push('--dht-entry-point=' + entry);
  if (ftp) { // FTP/SFTP: এক ফাইল, কয়েক কানেকশনে
    a.push('--split=8', '--min-split-size=1M');
    if (ftp.out) a.push('--out=' + ftp.out);
    if (ftp.keepDate) a.push('--remote-time=true');
    if (ftp.user) a.push('--ftp-user=' + ftp.user, '--ftp-passwd=' + (ftp.pass || ''));
  }
  a.push('--', url);
  return a;
}

// DHT-র ঠিকানা খুঁজতে কয়েক সেকেন্ড লাগতে পারে, তাই proc পরে তৈরি হয়; kill() আগেও ডাকা যায়
function run(o) {
  const { aria2, dir, proxy, onStatus, onFile } = o;
  let child = null, killed = false;
  const proc = { kill: (sig) => { killed = true; if (child) child.kill(sig); }, get pid() { return child && child.pid; } };
  const lookup = proxy || o.ftp ? Promise.resolve(null) : (o.findEntry || dht.findEntryPoint)();
  const done = lookup.then((entry) => killed ? undefined : new Promise((resolve, reject) => {
    child = spawn(aria2, args({ ...o, entry }), { windowsHide: true });
    let buf = '', tail = '';
    const onLine = (line) => {
      const s = parseStatus(line);
      if (s) return onStatus(s);
      const f = /^FILE: (.+?)(?: \(\d+more\))?$/.exec(line);
      if (f && !/^\[METADATA\]/.test(f[1])) { const p = path.resolve(dir, f[1]); if (inside(dir, p)) onFile(p); return; }
      if (/\[ERROR\]|errorCode=|Exception:/.test(line)) tail = (tail + '\n' + line).slice(-800);
    };
    const feed = (d) => { buf += d.toString('utf8'); const ls = buf.split(/\r?\n|\r/); buf = ls.pop(); ls.forEach(onLine); };
    child.stdout.on('data', feed); child.stderr.on('data', feed);
    child.on('error', () => reject(new Error(o.ftp ? 'aria2c পাওয়া যায়নি, তাই FTP নামানো গেল না' : 'aria2c পাওয়া যায়নি, তাই টরেন্ট নামানো গেল না')));
    child.on('close', (code) => {
      if (buf) onLine(buf);
      if (code === 0) return resolve();
      const why = (tail.split('\n').filter((l) => /Exception:|errorCode=|\[ERROR\]/.test(l)).pop() || '').replace(/^.*?(Exception: (\[[^\]]*\] )?|errorCode=\d+ |\[ERROR\] )/, '').trim();
      reject(new Error((o.ftp ? 'FTP ডাউনলোড ব্যর্থ' : 'টরেন্ট ডাউনলোড ব্যর্থ') + (why ? ': ' + why : ` (কোড ${code})`)));
    });
  }));
  return { proc, done };
}

// এই টরেন্টের ফাইলগুলোই মোছা, তারপর খালি হয়ে যাওয়া ফোল্ডার
function removeFiles(dir, files) {
  const dirs = new Set();
  for (const rel of files || []) {
    const p = path.resolve(dir, rel);
    if (!inside(dir, p)) continue;
    for (const f of [p, p + '.aria2']) { try { fs.unlinkSync(f); } catch (e) { /* ignore */ } }
    let d = path.dirname(p);
    while (inside(dir, d)) { dirs.add(d); d = path.dirname(d); }
  }
  for (const d of [...dirs].sort((a, b) => b.length - a.length)) {
    try { fs.unlinkSync(d + '.aria2'); } catch (e) { /* ignore */ }
    try { fs.rmdirSync(d); } catch (e) { /* খালি নয় */ }
  }
}

module.exports = { args, isTorrent, magnetName, parseStatus, run, removeFiles };
