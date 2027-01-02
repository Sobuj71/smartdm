'use strict';
// ফোন থেকে পিসিতে লিংক: একই Wi-Fi-তে থাকা ফোনের SmartDM পিসির এই ছোট সার্ভারে লিংক পাঠায়।
// কোনো অনলাইন সার্ভার লাগে না, তাই খরচও নেই। জোড়া দেওয়ার কোড ছাড়া কেউ লিংক পাঠাতে পারে না।
const http = require('http');
const os = require('os');
const fs = require('fs');
const path = require('path');
const dgram = require('dgram');
const crypto = require('crypto');

const PORT = 6801;
const FIND_PORT = 6803; // কাছের যন্ত্র খোঁজা (UDP)
const ALPHA = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'; // গুলিয়ে যায় এমন অক্ষর (O/0, I/1/L) বাদ
function newCode(n = 8) { const b = crypto.randomBytes(n); let s = ''; for (let i = 0; i < n; i++) s += ALPHA[b[i] % ALPHA.length]; return s; }
const norm = (c) => String(c || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
function same(a, b) { const x = Buffer.from(norm(a)), y = Buffer.from(norm(b)); return x.length === y.length && x.length > 0 && crypto.timingSafeEqual(x, y); }

// এই পিসির লোকাল নেটওয়ার্কের ঠিকানা (Wi-Fi/LAN), VirtualBox বা VPN-এর মতো ঠিকানা পরে
function lanAddrs() {
  const out = [];
  for (const [name, list] of Object.entries(os.networkInterfaces())) {
    for (const a of list || []) {
      if (a.family !== 'IPv4' && a.family !== 4) continue;
      if (a.internal || /^169\.254\./.test(a.address)) continue;
      // VirtualBox-এর হোস্ট-ওনলি অ্যাডাপ্টার Windows-এ প্রায়ই "Ethernet 2" নামে থাকে, তাই ঠিকানা দেখেও চেনা
      const virt = /virtual|vmware|vbox|hyper-v|vethernet|docker|wsl|tailscale|zerotier|loopback/i.test(name) || /^192\.168\.56\./.test(a.address);
      const priv = /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(a.address);
      out.push({ ip: a.address, score: (priv ? 0 : 2) + (virt ? 4 : 0) + (/wi-?fi|wlan|wireless/i.test(name) ? -1 : 0) });
    }
  }
  return out.sort((x, y) => x.score - y.score).map((x) => x.ip).slice(0, 4);
}

// জোড়া দেওয়ার QR-এ যা থাকে: smartdm://pc?a=ঠিকানা১,ঠিকানা২&p=পোর্ট&t=কোড&n=পিসির নাম
function pairText(code, port = PORT) {
  return `smartdm://pc?a=${lanAddrs().join(',')}&p=${port}&t=${norm(code)}&n=${encodeURIComponent(os.hostname().slice(0, 40))}`;
}

// অন্য যন্ত্র থেকে আসা ফাইলের নাম নিরাপদ করা: ফোল্ডারের পথ, নিষিদ্ধ অক্ষর আর Windows-এর সংরক্ষিত নাম বাদ
function safeName(n) {
  let s = String(n || '').replace(/[\\/:*?"<>|\x00-\x1f]/g, '_').replace(/^[. ]+/, '').replace(/[. ]+$/, '');
  if (s.length > 150) { const e = path.extname(s).slice(0, 10); s = s.slice(0, 150 - e.length) + e; }
  if (/^(con|prn|aux|nul|com\d|lpt\d)(\.|$)/i.test(s)) s = '_' + s;
  return s || 'file';
}
function freePath(dir, name) {
  const e = path.extname(name), b = name.slice(0, name.length - e.length);
  for (let i = 0; ; i++) { const p = path.join(dir, i ? `${b} (${i})${e}` : name); if (!fs.existsSync(p) && !fs.existsSync(p + '.part')) return p; }
}

// ফোল্ডারসহ পাঠানো ফাইলের ভেতরের পথ: প্রতিটা অংশ আলাদা করে নিরাপদ করা, তাই বাইরে যাওয়া যায় না
function safeRel(rel) {
  return String(rel || '').split(/[\\/]+/).filter((x) => x && x !== '.' && x !== '..').slice(0, 12).map(safeName);
}
const KEY = /^[a-f0-9]{16,40}$/;
const partOf = (dir, key) => path.join(dir, `.sdm-${key}.part`);
const busyKeys = new Set();
// কেটে যাওয়া ফাইলের অংশ সাত দিন রাখা, তারপর মোছা
function sweepParts(dir, maxAge = 7 * 86400000) {
  try {
    for (const n of fs.readdirSync(dir)) {
      if (!/^\.sdm-[a-f0-9]+\.part$/.test(n)) continue;
      const p = path.join(dir, n);
      if (Date.now() - fs.statSync(p).mtimeMs > maxAge) fs.rmSync(p, { force: true });
    }
  } catch (e) { /* ফোল্ডার এখনো নেই */ }
}

// ফাইল নেওয়া: আগে .part নামে, পুরো আকার এলে তবেই আসল নামে।
// প্রেরক key দিলে কেটে যাওয়া অংশ থেকে যায়, পরে off থেকে বাকিটা আসে।
function takeFile(req, json, q, dir, onProgress, onFile, batch = null, index = -1) {
  const len = Number(req.headers['content-length']);
  if (!Number.isSafeInteger(len) || len < 0) return json(411, { ok: false, error: 'no size' });
  const key = KEY.test(q.get('key') || '') ? q.get('key') : '';
  const off = key ? Number(q.get('off') || 0) : 0;
  if (!Number.isSafeInteger(off) || off < 0) return json(400, { ok: false, error: 'bad request' });
  if (key && busyKeys.has(key)) { req.resume(); return json(423, { ok: false, error: 'busy' }); }
  const size = off + len;
  let dest, part, fd, folder, name;
  try {
    folder = path.join(dir, ...safeRel(q.get('rel')));
    name = safeName(q.get('name'));
    fs.mkdirSync(folder, { recursive: true });
    if (fs.statfsSync) { const v = fs.statfsSync(folder); if (v.bavail * v.bsize < len + 50 * 1048576) return json(507, { ok: false, error: 'disk full' }); }
    dest = freePath(folder, name);
    part = key ? partOf(dir, key) : dest + '.part';
    if (off > 0) {
      let have = -1; try { have = fs.statSync(part).size; } catch (e) { /* নেই */ }
      if (have !== off) { req.resume(); return json(409, { ok: false, error: 'offset' }); }
      fd = fs.openSync(part, 'a');
    } else fd = fs.openSync(part, key ? 'w' : 'wx'); // নামটা সাথে সাথে দখল, পাশাপাশি আসা ফাইল যেন একই নাম না নেয়
  } catch (e) { return json(500, { ok: false, error: 'cannot save' }); }
  if (key) busyKeys.add(key);
  const out = fs.createWriteStream(part, { fd });
  let done = off, ended = false;
  const info = { name: path.basename(dest), path: dest, slot: part, size, batch, index };
  const fail = () => {
    if (ended) return; ended = true;
    req.unpipe(out);
    out.end(() => { if (key) busyKeys.delete(key); else fs.rm(part, { force: true }, () => {}); });
    onProgress({ ...info, done, state: 'failed' });
  };
  req.socket.setTimeout(60000); // থেমে গেলে সার্ভার নিজে সংযোগ কাটে; callback দিলে একই সংযোগে জমতে থাকে
  req.on('data', (d) => { done += d.length; onProgress({ ...info, done, state: 'running' }); });
  req.on('aborted', fail); req.on('error', fail); out.on('error', () => { fail(); json(500, { ok: false, error: 'cannot save' }); });
  out.on('finish', () => {
    if (ended) return;
    if (done !== size) { fail(); return json(400, { ok: false, error: 'short' }); }
    ended = true;
    out.once('close', () => {
      try {
        info.path = key ? freePath(folder, name) : dest; info.name = path.basename(info.path);
        fs.renameSync(part, info.path);
      } catch (e) { if (key) busyKeys.delete(key); onProgress({ ...info, done, state: 'failed' }); return json(500, { ok: false, error: 'cannot save' }); }
      if (key) busyKeys.delete(key);
      onProgress({ ...info, done, state: 'done' }); onFile(info); json(200, { ok: true });
    });
  });
  req.pipe(out);
}

// ছোট লেখা (মেসেজ, লিংক, নম্বর) এক যন্ত্র থেকে অন্যটায়
function takeText(req, json, onText) {
  const ip = req.socket.remoteAddress || '';
  const parts = []; let n = 0;
  req.on('data', (d) => { n += d.length; if (n > 70 * 1024) return req.destroy(); parts.push(d); });
  req.on('end', () => {
    try {
      const o = JSON.parse(Buffer.concat(parts).toString('utf8'));
      const text = String(o.text || '').slice(0, 20000);
      if (!text.trim()) return json(400, { ok: false, error: 'empty' });
      onText({ from: String(o.from || '').slice(0, 40), text, ip });
      json(200, { ok: true });
    } catch (e) { json(400, { ok: false, error: 'bad request' }); }
  });
}

// কাছের যন্ত্রের "কে আছেন?" প্রশ্নের উত্তর: শুধু নাম আর পোর্ট, কোড নয়
function answerFind(port, findPort = FIND_PORT) {
  const s = dgram.createSocket({ type: 'udp4', reuseAddr: true });
  s.on('error', () => { try { s.close(); } catch (e) { /* ignore */ } });
  s.on('message', (m, r) => { if (m.toString() === 'SMARTDM?1') s.send(`SMARTDM!1\n${port}\n${os.hostname().slice(0, 40)}\npc`, r.port, r.address); });
  s.bind(findPort);
  return s;
}

// পাঠানোর আগে পুরো তালিকা: যাতে নেওয়ার দিকেও মোট কত আসবে আর কোনটা বাকি দেখানো যায়
function takeOffer(req, json, onOffer, gate) {
  const ip = req.socket.remoteAddress || '';
  const parts = []; let n = 0;
  req.on('data', (d) => { n += d.length; if (n > 512 * 1024) return req.destroy(); parts.push(d); });
  req.on('end', async () => {
    try {
      const o = JSON.parse(Buffer.concat(parts).toString('utf8'));
      const files = o.files.slice(0, 2000).map((f) => ({ name: safeName(f.name), size: Math.max(0, Math.round(+f.size || 0)) }));
      const offer = { batch: String(o.batch).slice(0, 64), from: String(o.from || '').slice(0, 40), files, ip };
      // ফাইল আসার আগে ব্যবহারকারীর "নেব"
      if (gate && !(await gate(offer.batch, { from: offer.from, ip, files }))) return json(403, { ok: false, error: 'declined' });
      onOffer(offer);
      json(200, { ok: true });
    } catch (e) { json(400, { ok: false, error: 'bad request' }); }
  });
}

function start({ code, port = PORT, host = '0.0.0.0', onLink, saveDir, onFile = () => {}, onProgress = () => {}, onOffer = () => {}, onText, open = () => true, onConnect, onBye = () => {}, onAsk, trusted = () => false, askMs = 60000 }) {
  if (saveDir) sweepParts(saveDir());
  const hits = new Map(); // ঠিকানা অনুযায়ী মিনিটে কতবার
  // "নেব কিনা": একটা দফার জন্য একবারই জিজ্ঞেস, উত্তর না পেলে "না"। যুক্ত ফোনকে আর জিজ্ঞেস করা হয় না।
  const answers = new Map();
  const gate = onAsk && ((batch, info) => {
    if (trusted(info.ip)) return Promise.resolve(true);
    const key = info.ip + '|' + batch;
    if (!answers.has(key)) {
      let timer;
      const late = new Promise((r) => { timer = setTimeout(() => r(false), askMs); });
      const p = Promise.race([Promise.resolve(onAsk(info)), late]).then((yes) => { clearTimeout(timer); return !!yes; }, () => false);
      answers.set(key, p);
      if (answers.size > 200) answers.delete(answers.keys().next().value);
    }
    return answers.get(key);
  });
  const server = http.createServer((req, res) => {
    const json = (st, o) => { res.writeHead(st, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(o)); };
    const ip = req.socket.remoteAddress || '';
    const now = Date.now(), h = hits.get(ip) || { t: now, bad: 0 };
    if (now - h.t > 60000) { h.t = now; h.bad = 0; }
    hits.set(ip, h);
    // সঠিক কোডে অনেক ছোট ফাইল আসতে পারে, তাই সীমা শুধু ভুল কোডে
    if (h.bad > 10) return json(429, { ok: false, error: 'too many' });
    if (!same(req.headers['x-smartdm-code'], code())) { h.bad++; return json(403, { ok: false, error: 'wrong code' }); }
    if (req.method === 'GET' && req.url === '/hello') return json(200, { ok: true, app: 'SmartDM', pc: os.hostname(), kind: 'pc', files: !!saveDir, closed: !open(ip), v: 2, text: !!onText });
    if (req.method === 'GET' && saveDir && req.url.startsWith('/have?')) {
      const key = new URL(req.url, 'http://x').searchParams.get('key') || '';
      let size = 0; try { if (KEY.test(key)) size = fs.statSync(partOf(saveDir(), key)).size; } catch (e) { /* কিছু নেই */ }
      return json(200, { ok: true, size });
    }
    if (req.method === 'POST' && onText && req.url === '/text') return takeText(req, json, onText);
    // ফোন থেকে কানেক্টের অনুরোধ: পিসিতে Accept / Refuse চাপা পর্যন্ত উত্তর আটকে থাকে
    if (req.method === 'POST' && onConnect && (req.url === '/connect' || req.url === '/bye')) {
      let body = '';
      req.on('data', (d) => { body += d; if (body.length > 4000) req.destroy(); });
      req.on('end', async () => {
        let d; try { d = JSON.parse(body); } catch (e) { return json(400, { ok: false, error: 'bad request' }); }
        const token = norm(d && d.token);
        if (token.length < 24 || token.length > 64) return json(400, { ok: false, error: 'bad request' });
        if (req.url === '/bye') { onBye(token); return json(200, { ok: true }); }
        const port = Number(d.port);
        if (!Number.isInteger(port) || port < 1 || port > 65535) return json(400, { ok: false, error: 'bad request' });
        const gone = new AbortController();
        res.on('close', () => { if (!res.writableEnded) gone.abort(); });
        const accepted = await onConnect({ ip: ip.replace(/^::ffff:/, ''), port, token, name: String(d.name || '').slice(0, 40) || 'Phone', signal: gone.signal }).catch(() => false);
        if (!gone.signal.aborted) json(200, { ok: true, accepted: !!accepted, pc: os.hostname().slice(0, 40) });
      });
      return;
    }
    if (req.method === 'POST' && req.url === '/send') {
      let body = '';
      req.on('data', (d) => { body += d; if (body.length > 20000) req.destroy(); });
      req.on('end', () => {
        try {
          const d = JSON.parse(body || '{}'); const url = String(d.url || '').trim();
          if (!/^https?:\/\//i.test(url) || url.length > 4000) return json(400, { ok: false, error: 'bad link' });
          new URL(url);
          onLink({ url, title: String(d.title || '').slice(0, 200), video: !!d.video });
          json(200, { ok: true });
        } catch (e) { json(400, { ok: false, error: 'bad request' }); }
      });
      return;
    }
    // এক দফা ফাইল এসে গেলে ফাইল নেওয়া বন্ধ থাকে, "আবার নিন" চাপা পর্যন্ত; লিংক নেওয়া চলতেই থাকে
    if (req.method === 'POST' && saveDir && !open(ip) && (req.url === '/offer' || req.url.startsWith('/file?'))) { req.resume(); return json(409, { ok: false, error: 'closed' }); }
    if (req.method === 'POST' && saveDir && req.url.startsWith('/file?')) {
      const q = new URL(req.url, 'http://x').searchParams, i = Number(q.get('i') ?? -1);
      const take = () => takeFile(req, json, q, saveDir(), onProgress, onFile, q.get('batch'), Number.isInteger(i) ? i : -1);
      if (!gate) return take();
      // তালিকা ছাড়া আসা ফাইল (পুরনো ভার্সন): ফাইল ধরে জিজ্ঞেস
      const name = safeName(q.get('name')), batch = q.get('batch') || 'one:' + name;
      return gate(batch, { from: '', ip, files: [{ name, size: Number(req.headers['content-length']) || 0 }] }).then((yes) => {
        if (!q.get('batch')) setTimeout(() => answers.delete(ip + '|' + batch), askMs).unref();
        if (req.destroyed) return;
        if (!yes) { req.resume(); return json(403, { ok: false, error: 'declined' }); }
        take();
      });
    }
    if (req.method === 'POST' && saveDir && req.url === '/offer') return takeOffer(req, json, onOffer, gate);
    json(404, { ok: false });
  });
  server.requestTimeout = 0; // বড় ফাইল ৫ মিনিটের বেশি লাগতে পারে
  return new Promise((resolve, reject) => { server.once('error', reject); server.listen(port, host, () => resolve(server)); });
}

module.exports = { start, newCode, pairText, lanAddrs, norm, same, safeName, safeRel, answerFind, PORT, FIND_PORT };
