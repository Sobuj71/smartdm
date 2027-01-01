'use strict';
// ভিডিও ইঞ্জিন (yt-dlp) নিজে হালনাগাদ: নতুন অ্যাপ ছাড়াই ভিডিও নামানো সচল থাকে।
// শুধু yt-dlp-র অফিসিয়াল GitHub রিলিজ থেকে নামানো হয়। ব্যবহারের আগে তিনটা যাচাই:
//   ১) SHA2-256SUMS ফাইলে yt-dlp প্রকল্পের নিজের সই (নিচের ফিঙ্গারপ্রিন্টের কী),
//   ২) নামানো ফাইলের SHA-256 সেই তালিকার সাথে মেলে,  ৩) ফাইলটা চালু হয়ে ভার্সন বলে।
// কোনো একটা না মিললে আগের ইঞ্জিনই থাকে।
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFile } = require('child_process');

const BASE = 'https://github.com/yt-dlp/yt-dlp/releases/latest/download/';
const ASSET = 'yt-dlp.exe';
const FINGERPRINT = 'AC0CBBE6848D6A873464AF4E57CF65933B5A7581';
const KEY_FILE = path.join(__dirname, 'ytdlp-key.asc');
const MAX_EXE = 200 * 1024 * 1024;
const HASHES = { 8: 'sha256', 9: 'sha384', 10: 'sha512' };

// ===== OpenPGP (শুধু যতটুকু লাগে: RSA কী আর আলাদা সই) =====
function dearmor(buf) {
  const s = buf.toString('latin1');
  if (!s.startsWith('-----BEGIN')) return buf;
  const body = s.split(/\r?\n\r?\n/).slice(1).join('\n').split('-----END')[0];
  return Buffer.from(body.split(/\r?\n/).filter((l) => l && l[0] !== '=').join(''), 'base64');
}
function packet(b) { // প্রথম packet-এর {tag, body}
  const c = b[0]; if (!(c & 0x80)) throw new Error('সই পড়া যায়নি');
  let tag, len, at;
  if (c & 0x40) { // নতুন ধাঁচ
    tag = c & 0x3f; const l = b[1];
    if (l < 192) { len = l; at = 2; } else if (l < 224) { len = ((l - 192) << 8) + b[2] + 192; at = 3; } else if (l === 255) { len = b.readUInt32BE(2); at = 6; } else throw new Error('সই পড়া যায়নি');
  } else {
    tag = (c >> 2) & 0x0f; const t = c & 3; if (t === 3) throw new Error('সই পড়া যায়নি');
    const n = 1 << t; len = b.readUIntBE(1, n); at = 1 + n;
  }
  if (at + len > b.length) throw new Error('সই অসম্পূর্ণ');
  return { tag, body: b.subarray(at, at + len) };
}
function mpi(b, at) { const n = Math.ceil(b.readUInt16BE(at) / 8); return { value: b.subarray(at + 2, at + 2 + n), next: at + 2 + n }; }

function readKey(armored, fingerprint = FINGERPRINT) {
  const { tag, body } = packet(dearmor(armored));
  if (tag !== 6 || body[0] !== 4 || body[5] !== 1) throw new Error('সই যাচাইয়ের কী ঠিক নয়');
  const head = Buffer.from([0x99, body.length >> 8, body.length & 255]);
  if (crypto.createHash('sha1').update(head).update(body).digest('hex').toUpperCase() !== fingerprint) throw new Error('সই যাচাইয়ের কী বদলে গেছে');
  const n = mpi(body, 6), e = mpi(body, n.next);
  const key = crypto.createPublicKey({ key: { kty: 'RSA', n: n.value.toString('base64url'), e: e.value.toString('base64url') }, format: 'jwk' });
  return { key, size: n.value.length };
}

function verifySig(data, sigBytes, pub) {
  try {
    const { tag, body } = packet(dearmor(sigBytes));
    if (tag !== 2 || body[0] !== 4 || body[1] !== 0 || body[2] !== 1 || !HASHES[body[3]]) return false;
    const hashedEnd = 6 + body.readUInt16BE(4);
    const unhashed = body.readUInt16BE(hashedEnd);
    const s = mpi(body, hashedEnd + 2 + unhashed + 2).value;
    const trailer = Buffer.alloc(6); trailer[0] = 4; trailer[1] = 0xff; trailer.writeUInt32BE(hashedEnd, 2);
    const signed = Buffer.concat([data, body.subarray(0, hashedEnd), trailer]);
    const sig = Buffer.concat([Buffer.alloc(Math.max(0, pub.size - s.length)), s]);
    return crypto.verify(HASHES[body[3]], signed, pub.key, sig);
  } catch (e) { return false; }
}

function hashFor(sums, name = ASSET) {
  for (const line of String(sums).split(/\r?\n/)) {
    const m = /^([0-9a-f]{64})[ \t]+\*?(.+?)\s*$/i.exec(line);
    if (m && m[2] === name) return m[1].toLowerCase();
  }
  return null;
}

// "2026.12.12" ধরনের ভার্সন তুলনা
function compare(a, b) {
  const x = String(a || '0').split('.').map(Number), y = String(b || '0').split('.').map(Number);
  for (let k = 0; k < Math.max(x.length, y.length); k++) { const d = (x[k] || 0) - (y[k] || 0); if (d) return d > 0 ? 1 : -1; }
  return 0;
}

const fileHash = (file) => new Promise((resolve) => {
  const h = crypto.createHash('sha256');
  fs.createReadStream(file).on('data', (d) => h.update(d)).on('end', () => resolve(h.digest('hex'))).on('error', () => resolve(null));
});
const runVersion = (file) => new Promise((resolve) => {
  try {
    execFile(file, ['--version'], { windowsHide: true, timeout: 90000 }, (err, out) => { const v = String(out || '').trim(); resolve(!err && /^\d{4}\.\d{1,2}\.\d{1,2}(\.\d+)?$/.test(v) ? v : null); });
  } catch (e) { resolve(null); }
});

/**
 * dir: নামানো ইঞ্জিন রাখার ফোল্ডার, bundled: অ্যাপের সাথে আসা yt-dlp.exe,
 * open: engine.js-এর open() (প্রক্সি, DNS, রিডাইরেক্ট সেখানেই), onUse(file): কোন ইঞ্জিন চলবে
 */
function createEngineUpdater({ dir, bundled, open, onUse, asset = ASSET, publicKey, versionOf = runVersion, allowed = () => true, count = () => {} }) {
  const stateFile = path.join(dir, 'state.json');
  const ext = asset.endsWith('.exe') ? '.exe' : ''; // Mac/Linux-এর ফাইলে .exe নেই
  const ours = new RegExp('^yt-dlp-\\d[\\d.]*-[0-9a-f]{8}' + ext.replace('.', '\\.') + '$');
  let current = { file: bundled, version: null, sha256: null }, running = null, ready = null;
  const use = (c) => { current = c; onUse(c.file); };

  // চালুর সময়: আগে নামানো ইঞ্জিন অক্ষত আর অ্যাপের সাথেরটার চেয়ে নতুন হলে সেটাই
  async function load() {
    let st = null;
    try { st = JSON.parse(fs.readFileSync(stateFile, 'utf8')); } catch (e) { /* এখনো কিছু নামেনি */ }
    const own = { file: bundled, version: bundled ? await versionOf(bundled) : null, sha256: null };
    if (st && ours.test(st.name || '')) {
      const file = path.join(dir, st.name);
      if (await fileHash(file) === st.sha256 && compare(st.version, own.version) > 0) return use({ file, version: st.version, sha256: st.sha256 });
    }
    use(own);
  }
  const activate = () => ready || (ready = load().catch(() => {}));

  async function get(url, limit, onData) {
    const res = await open(url);
    if (res.statusCode !== 200) { res.resume(); throw new Error('HTTP ' + res.statusCode); }
    let n = 0; const chunks = [];
    for await (const d of res) {
      n += d.length; if (n > limit) { res.destroy(); throw new Error('ফাইল অস্বাভাবিক বড়'); }
      if (onData) await onData(d); else chunks.push(d);
    }
    if (res.complete === false) throw new Error('ফাইল অসম্পূর্ণ');
    return Buffer.concat(chunks);
  }

  async function update() {
    await activate();
    if (!allowed()) return { updated: false, reason: 'cap' };
    const sums = await get(BASE + 'SHA2-256SUMS', 1 << 20);
    const sig = await get(BASE + 'SHA2-256SUMS.sig', 1 << 16);
    if (!verifySig(sums, sig, publicKey || readKey(fs.readFileSync(KEY_FILE)))) throw new Error('সই মেলেনি');
    const want = hashFor(sums, asset); if (!want) throw new Error('তালিকায় yt-dlp.exe নেই');
    if (!current.sha256 && current.file) current.sha256 = await fileHash(current.file);
    if (current.sha256 === want) return { updated: false, reason: 'latest', version: current.version };

    fs.mkdirSync(dir, { recursive: true });
    const tmp = path.join(dir, 'download' + ext);
    try {
      const h = crypto.createHash('sha256'); const fd = await fs.promises.open(tmp, 'w', 0o755);
      try { await get(BASE + asset, MAX_EXE, async (d) => { h.update(d); count(d.length); await fd.write(d); }); } finally { await fd.close(); }
      if (h.digest('hex') !== want) throw new Error('হ্যাশ মেলেনি');
      const version = await versionOf(tmp);
      if (!version) throw new Error('নতুন ইঞ্জিন চালু হলো না');
      if (compare(version, current.version) < 0) return { updated: false, reason: 'older', version: current.version };
      // চলতে থাকা ডাউনলোড পুরনো ফাইলটা ধরে রাখে, তাই নতুনটা আলাদা নামে
      const name = `yt-dlp-${version}-${want.slice(0, 8)}${ext}`;
      fs.renameSync(tmp, path.join(dir, name));
      fs.writeFileSync(stateFile, JSON.stringify({ name, version, sha256: want }));
      use({ file: path.join(dir, name), version, sha256: want });
      for (const f of fs.readdirSync(dir)) if (f !== name && ours.test(f)) try { fs.unlinkSync(path.join(dir, f)); } catch (e) { /* ব্যবহার হচ্ছে, পরের বার */ }
      return { updated: true, version };
    } finally { try { fs.unlinkSync(tmp); } catch (e) { /* নাম বদলে গেছে */ } }
  }

  // একসাথে দুবার নয়; ব্যর্থ হলে আগের ইঞ্জিন থাকে, পরের বার আবার চেষ্টা
  const check = () => running || (running = update().catch((e) => ({ updated: false, reason: 'error', error: e.message })).finally(() => { running = null; }));

  return { activate, check, version: () => current.version };
}

module.exports = { createEngineUpdater, readKey, verifySig, hashFor, compare };
