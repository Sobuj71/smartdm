'use strict';
// ডিভাইস অ্যাক্সেস: নিজের আরেকটা ফোন বা কম্পিউটারের ফাইল দেখা, নামানো আর তোলা। একই Wi-Fi/হটস্পটে।
// যে যন্ত্রে ঢোকা হয় সেখানে "অনুমতি দিন" চাপতে হয়, দুই পর্দায় একই ৬ অঙ্কের নম্বর দেখা যায়,
// আর সব আদান-প্রদান AES-256-GCM দিয়ে বন্ধ। ফোনের দিকটা android/.../AccessCore.java (একই নিয়ম)।
const http = require('http');
const fs = require('fs');
const os = require('os');
const path = require('path');
const dgram = require('dgram');
const crypto = require('crypto');
const { safeName, safeRel, lanAddrs } = require('./phone');
const { broadcasts } = require('./share');

const PORT = 6804, FIND_PORT = 6805;
const CHUNK = 1024 * 1024, MAX_BODY = CHUNK + 64 * 1024, MAX_LIST = 5000, ASK_MS = 60000;

const sha = (...parts) => { const h = crypto.createHash('sha256'); for (const p of parts) h.update(p); return h.digest(); };
const keyOf = (secret, a, b) => sha('smartdm-access-1', secret, a, b);
const sasOf = (key) => String(sha('sas', key).readUInt32BE(0) % 1000000).padStart(6, '0');
const form = (o) => new URLSearchParams(Object.entries(o).map(([k, v]) => [k, String(v)])).toString();
const unform = (s) => Object.fromEntries(new URLSearchParams(String(s)));

// [৪ বাইট দৈর্ঘ্য][form-লেখা][বাকিটা কাঁচা ডেটা], পুরোটা GCM-এ
function seal(key, aad, head, data = Buffer.alloc(0)) {
  const h = Buffer.from(form(head)), len = Buffer.alloc(4); len.writeUInt32BE(h.length);
  const iv = crypto.randomBytes(12), c = crypto.createCipheriv('aes-256-gcm', key, iv);
  c.setAAD(Buffer.from(aad));
  return Buffer.concat([iv, c.update(len), c.update(h), c.update(data), c.final(), c.getAuthTag()]);
}
function open(key, aad, body) {
  const d = crypto.createDecipheriv('aes-256-gcm', key, body.subarray(0, 12));
  d.setAAD(Buffer.from(aad)); d.setAuthTag(body.subarray(body.length - 16));
  const p = Buffer.concat([d.update(body.subarray(12, body.length - 16)), d.final()]);
  const n = p.readUInt32BE(0);
  return { head: unform(p.subarray(4, 4 + n).toString('utf8')), data: p.subarray(4 + n) };
}

// ===== ফাইল: শুধু বলে দেওয়া ফোল্ডারগুলোর ভেতরে =====
function defaultRoots() {
  const home = os.homedir(), out = [];
  for (const [id, name] of [['Desktop', 'Desktop'], ['Downloads', 'Downloads'], ['Documents', 'Documents'], ['Pictures', 'Pictures'], ['Videos', 'Videos'], ['Movies', 'Movies'], ['Music', 'Music']]) {
    const dir = path.join(home, id);
    try { if (fs.statSync(dir).isDirectory()) out.push({ id, name, dir }); } catch (e) { /* নেই */ }
  }
  if (process.platform === 'win32') { // This PC-র মতো সব লোকাল ড্রাইভ (C:, D:, E: ...)
    for (const l of 'CDEFGHIJKLMNOPQRSTUVWXYZ') {
      const dir = l + ':\\';
      try { if (fs.statSync(dir).isDirectory()) out.push({ id: 'drive' + l, name: l + ': ড্রাইভ', dir, noKinds: l === 'C' }); } catch (e) { /* নেই */ }
    }
  }
  return out;
}

// পাসওয়ার্ডে ঢোকা: পাসওয়ার্ড কখনো তারে যায় না; দুই পক্ষ এই সংযোগের চাবির ওপর প্রমাণ দেয়
const verifier = (password, salt) => crypto.pbkdf2Sync(Buffer.from(String(password), 'utf8'), salt, 150000, 32, 'sha256');
const proof = (v, side, key) => crypto.createHmac('sha256', v).update(side).update(key).digest('hex');
const CLIP_MAX = 100000;
const MIN_PASSWORD = 8, TRIES = 5, LOCK_MS = 10 * 60000;

const badPart = (s) => !s || s === '.' || s === '..' || s.startsWith('.') || /[\\/\0:]/.test(s);
function resolve(roots, p) {
  const [id, ...parts] = String(p || '').split('/').filter((x) => x !== '');
  const root = roots.find((r) => r.id === id);
  if (!root || parts.some(badPart)) throw new Error('path');
  const base = fs.realpathSync(root.dir), full = fs.realpathSync(path.join(base, ...parts));
  // শর্টকাট বা লিংক দিয়ে বাইরে যাওয়া যায় না
  if (full !== base && !full.startsWith(base.endsWith(path.sep) ? base : base + path.sep)) throw new Error('path');
  return full;
}
function listDir(roots, p) {
  if (!p) return roots.map((r) => ({ dir: true, size: 0, name: r.name, id: r.id }));
  const dir = resolve(roots, p), out = [];
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    if (e.name.startsWith('.') || e.name.startsWith('$') || !(e.isFile() || e.isDirectory())) continue;
    let size = 0; if (e.isFile()) { try { size = fs.statSync(path.join(dir, e.name)).size; } catch (x) { continue; } }
    out.push({ dir: e.isDirectory(), size, name: e.name, id: e.name });
    if (out.length >= MAX_LIST) break;
  }
  return out.sort((a, b) => (a.dir === b.dir ? a.name.localeCompare(b.name) : a.dir ? -1 : 1));
}
// ধরন অনুযায়ী দেখা: ভাগ করা ফোল্ডারগুলো ঘেঁটে, নতুনটা আগে
const KINDS = {
  photos: /\.(jpe?g|png|gif|webp|bmp|heic)$/i, videos: /\.(mp4|mkv|mov|avi|webm|m4v|3gp)$/i, music: /\.(mp3|m4a|aac|wav|flac|ogg|opus)$/i,
  apps: /\.(apk|apks|exe|msi|dmg|deb|appimage)$/i, docs: /\.(pdf|docx?|xlsx?|pptx?|od[tsp]|txt|rtf|csv|epub|zip|rar|7z)$/i,
};
function listKind(roots, kind) {
  const want = Object.prototype.hasOwnProperty.call(KINDS, kind) && KINDS[kind];
  if (!want) throw new Error('path');
  const found = []; let seen = 0;
  const walk = (dir, rel, depth) => {
    let all; try { all = fs.readdirSync(dir, { withFileTypes: true }); } catch (e) { return; }
    for (const e of all) {
      if (++seen > 40000 || e.name.startsWith('.') || e.name.startsWith('$') || e.name === 'node_modules') continue;
      const full = path.join(dir, e.name), at = rel + '/' + e.name;
      if (e.isDirectory()) { if (depth < 5) walk(full, at, depth + 1); continue; }
      if (!e.isFile() || !want.test(e.name)) continue;
      let st; try { st = fs.statSync(full); } catch (x) { continue; }
      found.push({ dir: false, size: st.size, id: encodeURIComponent(at), name: e.name, t: st.mtimeMs });
    }
  };
  // C:-র সিস্টেম ফাইল "ছবি-ভিডিও" তালিকায় ঘাঁটা হয় না; সেখানকার নিজের ফোল্ডারগুলো আগেই আছে
  for (const r of roots) if (!r.noKinds) walk(r.dir, r.id, 0);
  return found.sort((a, b) => b.t - a.t).slice(0, MAX_LIST);
}
// "@ধরন/id" থেকে আসল ফাইল; ভাগ করা ফোল্ডারের বাইরে যাওয়া যায় না
function locate(roots, p) {
  p = String(p || '');
  if (!p.startsWith('@')) return resolve(roots, p);
  const at = p.indexOf('/');
  if (at < 0 || !Object.prototype.hasOwnProperty.call(KINDS, p.slice(1, at))) throw new Error('path');
  return resolve(roots, decodeURIComponent(p.slice(at + 1)));
}

const encodeList = (items) => Buffer.from(items.map((f) => [f.dir ? 'd' : 'f', f.size, encodeURIComponent(f.id), encodeURIComponent(f.name)].join('\t')).join('\n'));
const decodeList = (buf) => String(buf).split('\n').filter(Boolean).map((l) => { const [t, size, id, name] = l.split('\t'); return { dir: t === 'd', size: +size || 0, id: decodeURIComponent(id), name: decodeURIComponent(name) }; });

function freePath(dir, name) {
  const e = path.extname(name), b = name.slice(0, name.length - e.length);
  for (let i = 0; ; i++) { const p = path.join(dir, i ? `${b} (${i})${e}` : name); if (!fs.existsSync(p) && !fs.existsSync(p + '.part')) return p; }
}

// ===== যে যন্ত্রে ঢোকা হয় =====
// onAsk: অনুমতি চাই; onChange: অবস্থা বদলেছে
function createHost({ roots = defaultRoots, onAsk = () => {}, onChange = () => {}, port = PORT, host = '0.0.0.0', findPort = FIND_PORT, kind = 'pc', name = os.hostname().slice(0, 40), askMs = ASK_MS, thumb = null, onLocked = () => {}, onRevoke = () => {}, lockMs = LOCK_MS, clip = null, screen = null, camera = null, phone = null } = {}) {
  let server = null, finder = null, ask = null;
  let secretPw = null, wrong = 0, lockedUntil = 0; // { salt, v }
  const setPassword = (p) => {
    wrong = 0; lockedUntil = 0;
    if (!p) { secretPw = null; return; }
    if ([...String(p)].length < MIN_PASSWORD) throw new Error('weak');
    const salt = crypto.randomBytes(16); secretPw = { salt, v: verifier(p, salt) };
  };
  // সব অনুমতি বাতিল: পাসওয়ার্ড মুছে যায়, সব সংযোগ কেটে যায়
  const revokeAll = (keep) => { setPassword(null); for (const id of [...sessions.keys()]) if (id !== keep) end(id); onRevoke(); onChange(); };
  const pairs = new Map(), sessions = new Map();

  const closeUploads = (s) => { for (const u of s.ups.values()) { try { fs.closeSync(u.fd); } catch (e) { /* ignore */ } fs.rmSync(u.part, { force: true }); } s.ups.clear(); };
  const end = (id) => { const s = sessions.get(id); if (!s) return; closeUploads(s); sessions.delete(id); onChange(); };

  async function rpc(s, head, data) {
    const R = typeof roots === 'function' ? roots() : roots;
    if (head.op === 'ping') return [{ ok: 1 }];
    // কপি-পেস্ট: শুধু লেখা, শুধু অনুমোদিত সংযোগে
    if (head.op === 'clip') { if (clip) clip.set(data.toString('utf8').slice(0, CLIP_MAX), s.name); return [{ ok: 1 }]; }
    // স্ক্রিন দেখা আর চালানো: যে যন্ত্রে ঢোকা হয় সেখানে আলাদা করে চালু থাকলেই
    if (head.op === 'screen') {
      const f = screen && (await screen.frame(s));
      if (!f) throw new Error('off');
      return [{ ok: 1, w: f.w, h: f.h }, f.data];
    }
    // ফোনের ক্যামেরা: ফোনে আলাদা করে চালু থাকলেই
    if (head.op === 'camera') {
      const f = camera && (await camera.frame(s, head.facing === 'front'));
      if (!f) throw new Error('off');
      return [{ ok: 1, w: f.w, h: f.h }, f.data];
    }
    // ফোনের শব্দ: পর্দা দেখানো চালু থাকলে, শেষবার চাওয়ার পরের অংশ
    if (head.op === 'audio') {
      const a = screen && screen.audio && (await screen.audio(s));
      if (!a) throw new Error('off');
      return [{ ok: 1, rate: a.rate }, a.data];
    }
    // ফোনের নোটিফিকেশন, SMS, কল, অ্যাপ: ফোনে আলাদা করে চালু থাকলেই
    if (head.op === 'phone') {
      const b = phone && (await phone.call(unform(data.toString('utf8')), s));
      if (!b) throw new Error('off');
      return [{ ok: 1 }, b];
    }
    if (head.op === 'input') {
      if (!screen || !(await screen.input(unform(data.toString('utf8')), s))) throw new Error('off');
      return [{ ok: 1 }];
    }
    if (head.op === 'clipget') return [{ ok: 1 }, Buffer.from(String((clip && clip.get()) || '').slice(0, CLIP_MAX), 'utf8')];
    if (head.op === 'list') return [{ ok: 1 }, encodeList(String(head.path).startsWith('@') ? listKind(R, String(head.path).slice(1)) : listDir(R, head.path))];
    if (head.op === 'thumb') {
      const file = locate(R, head.path);
      let b = null; try { b = thumb ? await thumb(file) : null; } catch (e) { /* ছোট ছবি নেই */ }
      return [{ ok: 1 }, b || Buffer.alloc(0)];
    }
    if (head.op === 'read') {
      const file = locate(R, head.path), off = Math.max(0, +head.off || 0);
      const fd = fs.openSync(file, 'r');
      try {
        const st = fs.fstatSync(fd); if (!st.isFile()) throw new Error('path');
        const b = Buffer.alloc(Math.max(0, Math.min(CHUNK, st.size - off)));
        const n = b.length ? fs.readSync(fd, b, 0, b.length, off) : 0;
        return [{ ok: 1, size: st.size }, b.subarray(0, n)];
      } finally { fs.closeSync(fd); }
    }
    if (head.op === 'open') { // ফাইল তোলা শুরু; আগের কোনো ফাইল ঢাকা পড়ে না
      let dir = resolve(R, head.path);
      for (const part of safeRel(head.rel)) {
        dir = path.join(dir, part);
        try { fs.mkdirSync(dir); } catch (e) { if (e.code !== 'EEXIST') throw e; }
        if (fs.lstatSync(dir).isSymbolicLink()) throw new Error('path');
      }
      if (s.ups.size >= 4) throw new Error('busy');
      const size = Math.max(0, +head.size || 0);
      if (fs.statfsSync) { const v = fs.statfsSync(dir); if (v.bavail * v.bsize < size + 50 * 1048576) throw new Error('full'); }
      const wanted = safeName(head.name), dest = freePath(dir, wanted), part = dest + '.part';
      const up = crypto.randomBytes(8).toString('hex');
      s.ups.set(up, { fd: fs.openSync(part, 'wx'), part, dir, name: wanted, size, done: 0 });
      return [{ ok: 1, up }];
    }
    const u = s.ups.get(head.up);
    if (head.op === 'write' && u) {
      if (+head.off !== u.done || u.done + data.length > u.size) throw new Error('offset');
      fs.writeSync(u.fd, data, 0, data.length, u.done); u.done += data.length;
      return [{ ok: 1 }];
    }
    if (head.op === 'done' && u) {
      s.ups.delete(head.up); fs.closeSync(u.fd);
      if (u.done !== u.size) { fs.rmSync(u.part, { force: true }); throw new Error('short'); }
      const e = path.extname(u.name), b = u.name.slice(0, u.name.length - e.length);
      let dest = path.join(u.dir, u.name);
      for (let i = 1; fs.existsSync(dest); i++) dest = path.join(u.dir, `${b} (${i})${e}`);
      fs.renameSync(u.part, dest);
      return [{ ok: 1, name: path.basename(dest) }];
    }
    throw new Error('op');
  }

  function handle(req, res) {
    const url = new URL(req.url, 'http://x'), parts = []; let n = 0;
    const say = (st, body) => { res.writeHead(st, { 'Content-Length': Buffer.byteLength(body) }); res.end(body); };
    req.on('data', (d) => { n += d.length; if (n > MAX_BODY) return req.destroy(); parts.push(d); });
    req.on('end', async () => {
      const body = Buffer.concat(parts);
      try {
        if (url.pathname === '/a/pair') { // ধাপ ১: অন্য যন্ত্র তার চাবির ছাপ দেয়, আমরা আমাদের চাবি
          const { commit } = unform(body);
          if (!/^[a-f0-9]{64}$/.test(commit || '')) return say(400, '');
          for (const [k, p] of pairs) if (Date.now() - p.t > askMs * 2) pairs.delete(k);
          if (pairs.size >= 8) return say(429, '');
          const ecdh = crypto.createECDH('prime256v1'), pub = ecdh.generateKeys(), id = crypto.randomBytes(16).toString('hex');
          pairs.set(id, { commit, ecdh, pub, t: Date.now() });
          return say(200, form({ id, pub: pub.toString('base64'), name, kind, ...(secretPw ? { pw: secretPw.salt.toString('hex') } : {}) }));
        }
        if (url.pathname === '/a/reveal') { // ধাপ ২: আসল চাবি; ছাপ না মিললে বাতিল
          const q = unform(body), p = pairs.get(q.id), a = Buffer.from(q.pub || '', 'base64');
          if (!p || p.key || sha(a).toString('hex') !== p.commit) { pairs.delete(q.id); return say(403, ''); }
          if (q.auth !== '1' && ask) return say(423, ''); // একবারে একটাই অনুরোধ
          p.key = keyOf(p.ecdh.computeSecret(a), a, p.pub);
          if (q.auth === '1') { // পাসওয়ার্ড দিয়ে: অনুমতি চাওয়ার জানালা লাগে না
            p.who = { name: String(q.name || '').slice(0, 40), kind: q.kind === 'phone' ? 'phone' : 'pc' };
            return say(200, form({ ok: 1 }));
          }
          const me = ask = { id: q.id, name: String(q.name || '').slice(0, 40), kind: q.kind === 'phone' ? 'phone' : 'pc', ip: String(req.socket.remoteAddress || '').replace(/^::ffff:/, ''), sas: sasOf(p.key), waiting: [] };
          me.answer = (yes) => {
            if (ask !== me) return;
            ask = null; clearTimeout(me.timer); p.answered = yes;
            if (yes) sessions.set(q.id, { id: q.id, key: p.key, name: me.name, kind: me.kind, ip: me.ip, seq: 0, ups: new Map(), since: Date.now() });
            else pairs.delete(q.id);
            for (const w of me.waiting) w(yes);
            onChange();
          };
          me.timer = setTimeout(() => me.answer(false), askMs);
          say(200, form({ ok: 1 }));
          onAsk(); return onChange();
        }
        if (url.pathname === '/a/auth') {
          const q = unform(body), p = pairs.get(q.id);
          pairs.delete(q.id); // প্রতিটা চেষ্টা আলাদা জোড়ায়
          if (!p || !p.who || !secretPw) return say(403, '');
          if (Date.now() < lockedUntil) return say(429, '');
          const want = Buffer.from(proof(secretPw.v, 'c', p.key)), got = Buffer.from(String(q.proof || ''));
          if (want.length !== got.length || !crypto.timingSafeEqual(want, got)) {
            if (++wrong >= TRIES) { wrong = 0; lockedUntil = Date.now() + lockMs; onLocked(p.who.name); }
            return say(403, '');
          }
          wrong = 0;
          sessions.set(q.id, { id: q.id, key: p.key, name: p.who.name, kind: p.who.kind, ip: String(req.socket.remoteAddress || '').replace(/^::ffff:/, ''), seq: 0, ups: new Map(), since: Date.now(), pw: true });
          say(200, form({ proof: proof(secretPw.v, 's', p.key) }));
          return onChange();
        }
        if (url.pathname === '/a/wait') {
          const id = url.searchParams.get('id'), p = pairs.get(id);
          const done = (yes) => { pairs.delete(id); say(200, form({ accepted: yes ? 1 : 0 })); };
          if (ask && ask.id === id) return ask.waiting.push(done);
          return done(!!(p && p.answered));
        }
        if (url.pathname === '/a/rpc') {
          const id = url.searchParams.get('s'), s = sessions.get(id), seq = +url.searchParams.get('n');
          if (!s || !(seq > s.seq)) return say(403, '');
          let m; try { m = open(s.key, `q:${id}:${seq}`, body); } catch (e) { return say(403, ''); }
          s.seq = seq;
          let out;
          if (m.head.op === 'bye' || m.head.op === 'revoke') out = [{ ok: 1 }];
          else { try { out = await rpc(s, m.head, m.data); } catch (e) { out = [{ ok: 0, error: /^(path|full|busy|offset|short|off)$/.test(e.message) ? e.message : e.code === 'EACCES' || e.code === 'EPERM' ? 'denied' : 'failed' }]; } }
          say(200, seal(s.key, `r:${id}:${seq}`, out[0], out[1]));
          if (m.head.op === 'revoke') revokeAll(id);
          if (m.head.op === 'bye' || m.head.op === 'revoke') end(id);
          return;
        }
        say(404, '');
      } catch (e) { say(400, ''); }
    });
    req.on('error', () => {});
  }

  return {
    async start() {
      if (server) return;
      const s = http.createServer(handle);
      s.requestTimeout = 0;
      await new Promise((res, rej) => { s.once('error', rej); s.listen(port, host, res); });
      server = s;
      if (findPort) {
        const f = finder = dgram.createSocket({ type: 'udp4', reuseAddr: true });
        f.on('error', () => { try { f.close(); } catch (e) { /* ignore */ } });
        f.on('message', (m, r) => { if (m.toString() === 'SMARTDMA?1') f.send(`SMARTDMA!1\n${s.address().port}\n${name}\n${kind}`, r.port, r.address); });
        f.bind(findPort);
      }
      onChange();
    },
    // অ্যাক্সেস বন্ধ: সব সংযোগ শেষ
    async stop() {
      if (ask) ask.answer(false);
      for (const id of [...sessions.keys()]) end(id);
      pairs.clear();
      if (finder) { try { finder.close(); } catch (e) { /* ignore */ } finder = null; }
      if (server) { const s = server; server = null; s.closeAllConnections(); await new Promise((r) => s.close(r)); }
      onChange();
    },
    end,
    setPassword,
    revokeAll: () => revokeAll(null),
    hasPassword: () => !!secretPw,
    answer(id, yes) { if (ask && ask.id === id) ask.answer(!!yes); },
    port: () => (server ? server.address().port : 0),
    state: () => ({
      on: !!server, name, addrs: server ? lanAddrs() : [],
      ask: ask ? { id: ask.id, name: ask.name, ip: ask.ip, sas: ask.sas, kind: ask.kind } : null,
      sessions: [...sessions.values()].map((s) => ({ id: s.id, name: s.name, kind: s.kind, ip: s.ip, since: s.since, pw: !!s.pw })),
    }),
  };
}

// ===== যে যন্ত্র থেকে ঢোকা হয় =====
function post(addr, pathAndQuery, body, { timeout = 30000, signal } = {}) {
  const [h, p] = String(addr).trim().replace(/^https?:\/\//, '').replace(/\/.*$/, '').split(':');
  return new Promise((ok, fail) => {
    const req = http.request({ host: h, port: +p || PORT, method: 'POST', path: pathAndQuery, headers: { 'Content-Length': Buffer.byteLength(body) }, timeout, signal }, (res) => {
      const parts = []; let n = 0;
      res.on('data', (d) => { n += d.length; if (n > 4 * 1048576) return req.destroy(new Error('big')); parts.push(d); });
      res.on('end', () => ok({ status: res.statusCode, body: Buffer.concat(parts) }));
      res.on('error', fail);
    });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', fail);
    req.end(body);
  });
}

// onCode: অন্য পর্দার সাথে মিলিয়ে দেখার নম্বর। ফল: সংযোগ, নইলে ত্রুটি (refused/busy/unreachable)
async function connect(addr, { name = os.hostname().slice(0, 40), kind = 'pc', onCode = () => {}, signal, password = '' } = {}) {
  const ecdh = crypto.createECDH('prime256v1'), pub = ecdh.generateKeys();
  const call = async (p, body, o) => {
    let r; try { r = await post(addr, p, body, { signal, ...o }); } catch (e) { throw new Error('unreachable'); }
    if (r.status === 423 || r.status === 429) throw new Error('busy');
    if (r.status !== 200) throw new Error('refused');
    return unform(r.body.toString('utf8'));
  };
  const a = await call('/a/pair', form({ commit: sha(pub).toString('hex') }), { timeout: 8000 });
  const theirs = Buffer.from(a.pub, 'base64'), key = keyOf(ecdh.computeSecret(theirs), pub, theirs);
  const byPassword = !!password && !!a.pw;
  await call('/a/reveal', form({ id: a.id, pub: pub.toString('base64'), name, kind, ...(byPassword ? { auth: 1 } : {}) }), { timeout: 8000 });
  if (byPassword) {
    const v = verifier(password, Buffer.from(a.pw, 'hex'));
    let r; try { r = await post(addr, '/a/auth', form({ id: a.id, proof: proof(v, 'c', key) }), { signal, timeout: 15000 }); } catch (e) { throw new Error('unreachable'); }
    if (r.status === 429) throw new Error('locked');
    if (r.status !== 200) throw new Error('password');
    if (unform(r.body.toString('utf8')).proof !== proof(v, 's', key)) throw new Error('password'); // অন্য যন্ত্রও পাসওয়ার্ড জানে কিনা
  } else {
    onCode(sasOf(key));
    const w = await call('/a/wait?id=' + a.id, '', { timeout: ASK_MS + 10000 });
    if (w.accepted !== '1') throw new Error('refused');
  }

  let seq = 0, queue = Promise.resolve(), dead = false;
  const rpc = (head, data) => {
    const once = async () => {
      if (dead) throw new Error('closed');
      const n = ++seq;
      let r; try { r = await post(addr, `/a/rpc?s=${a.id}&n=${n}`, seal(key, `q:${a.id}:${n}`, head, data), { timeout: 60000 }); } catch (e) { throw new Error('unreachable'); }
      if (r.status === 403) { dead = true; throw new Error('closed'); }
      const m = open(key, `r:${a.id}:${n}`, r.body);
      if (m.head.ok !== '1') throw new Error(m.head.error || 'failed');
      return m;
    };
    // সংযোগ থমকে গেলে পড়া আর তালিকা আবার চেষ্টা (একই অংশ দুবার পড়লে ক্ষতি নেই)
    const run = async () => {
      for (let t = 0; ; t++) {
        try { return await once(); } catch (e) {
          if (!(head.op === 'read' || head.op === 'list' || head.op === 'thumb') || t >= 5 || e.message !== 'unreachable' || (signal && signal.aborted)) throw e;
          await new Promise((r) => setTimeout(r, 2000 * (t + 1)));
        }
      }
    };
    const p = queue.then(run, run); queue = p.catch(() => {}); return p;
  };
  return {
    name: String(a.name || '').slice(0, 40), kind: a.kind === 'phone' ? 'phone' : 'pc', addr,
    dead: () => dead,
    ping: () => rpc({ op: 'ping' }),
    screen: async () => { const m = await rpc({ op: 'screen' }); return { w: +m.head.w, h: +m.head.h, data: m.data }; },
    camera: async (front) => { const m = await rpc({ op: 'camera', facing: front ? 'front' : 'back' }); return { w: +m.head.w, h: +m.head.h, data: m.data }; },
    audio: async () => { const m = await rpc({ op: 'audio' }); return { rate: +m.head.rate, data: m.data }; },
    phone: async (cmd) => JSON.parse((await rpc({ op: 'phone' }, Buffer.from(form(cmd), 'utf8'))).data.toString('utf8')),
    input: (cmd) => rpc({ op: 'input' }, Buffer.from(form(cmd), 'utf8')),
    clipSet: (text) => rpc({ op: 'clip' }, Buffer.from(String(text).slice(0, CLIP_MAX), 'utf8')),
    clipGet: async () => (await rpc({ op: 'clipget' })).data.toString('utf8'),
    revoke: async () => { await rpc({ op: 'revoke' }); dead = true; },
    list: async (p = '') => decodeList((await rpc({ op: 'list', path: p })).data),
    thumb: async (p) => (await rpc({ op: 'thumb', path: p })).data,
    async download(remote, localDir, wanted, { onProgress = () => {}, signal: stop } = {}) {
      fs.mkdirSync(localDir, { recursive: true });
      const dest = freePath(localDir, safeName(wanted)), part = dest + '.part';
      const fd = fs.openSync(part, 'wx');
      try {
        let off = 0, size = 0;
        do {
          if (stop && stop.aborted) throw new Error('cancelled');
          const m = await rpc({ op: 'read', path: remote, off });
          size = +m.head.size;
          if (!m.data.length && off < size) throw new Error('short');
          fs.writeSync(fd, m.data, 0, m.data.length, off); off += m.data.length; onProgress(off, size);
        } while (off < size);
        fs.closeSync(fd); fs.renameSync(part, dest);
        return dest;
      } catch (e) { try { fs.closeSync(fd); } catch (x) { /* ignore */ } fs.rmSync(part, { force: true }); throw e; }
    },
    async upload(local, remoteDir, { rel = '', onProgress = () => {}, signal: stop } = {}) {
      const size = fs.statSync(local).size, fd = fs.openSync(local, 'r');
      try {
        const { head } = await rpc({ op: 'open', path: remoteDir, rel, name: path.basename(local), size });
        const buf = Buffer.alloc(CHUNK);
        for (let off = 0; off < size;) {
          if (stop && stop.aborted) throw new Error('cancelled');
          const n = fs.readSync(fd, buf, 0, CHUNK, off); if (!n) throw new Error('short');
          await rpc({ op: 'write', up: head.up, off }, buf.subarray(0, n)); off += n; onProgress(off, size);
        }
        return (await rpc({ op: 'done', up: head.up })).head.name;
      } finally { fs.closeSync(fd); }
    },
    async close() { if (dead) return; try { await rpc({ op: 'bye' }); } catch (e) { /* অন্য প্রান্ত আগেই বন্ধ */ } dead = true; },
  };
}

// অ্যাক্সেস চালু আছে এমন কাছের যন্ত্র
function find({ ms = 1500, findPort = FIND_PORT, targets = broadcasts(), self = os.hostname().slice(0, 40) } = {}) {
  return new Promise((done) => {
    const found = new Map(), s = dgram.createSocket('udp4');
    const end = () => { try { s.close(); } catch (e) { /* ignore */ } done([...found.values()]); };
    s.on('error', end);
    s.on('message', (m, r) => {
      const [tag, port, name, kind] = m.toString().split('\n');
      if (tag !== 'SMARTDMA!1' || !(+port > 0) || name === self) return;
      found.set(r.address + ':' + port, { addr: r.address + ':' + (+port), name: String(name || '').slice(0, 40), kind: kind === 'phone' ? 'phone' : 'pc' });
    });
    s.bind(0, () => { s.setBroadcast(true); for (const t of targets) s.send('SMARTDMA?1', findPort, t, () => {}); setTimeout(end, ms); });
  });
}

module.exports = { MIN_PASSWORD, listKind, createHost, connect, find, listDir, resolve, defaultRoots, seal, open, encodeList, decodeList, PORT, FIND_PORT };
