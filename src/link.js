'use strict';
// যুক্ত ফোন: অনুমতি, তালিকা, ছোট ছবি আর ফাইল নামানো। ফোনের দিকটা android/.../Share.java-এর browse()।
const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { safeName } = require('./phone');
const share = require('./share');
const { Session } = require('./transfer');

const KINDS = ['photos', 'videos', 'music', 'apps', 'docs', 'files'];
const ASK_MS = 70000, PING_MS = 5000, LOST = 6;

function request(phone, pathAndQuery, { method = 'GET', body, timeout = 30000, signal } = {}) {
  return new Promise((resolve, reject) => {
    const headers = { 'X-SmartDM-Code': phone.token };
    if (body) headers['Content-Length'] = Buffer.byteLength(body);
    const req = http.request({ host: phone.ip, port: phone.port, method, path: pathAndQuery, headers, timeout, signal }, resolve);
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', reject);
    req.end(body);
  });
}

async function read(res, max) {
  const parts = []; let n = 0;
  for await (const d of res) { n += d.length; if (n > max) { res.destroy(); throw new Error('too big'); } parts.push(d); }
  return Buffer.concat(parts);
}

// .part-সহ কোনো ফাইল মুছে বা ঢেকে না দিয়ে নতুন নাম
function freePath(dir, name) {
  const e = path.extname(name), b = name.slice(0, name.length - e.length);
  for (let i = 0; ; i++) { const p = path.join(dir, i ? `${b} (${i})${e}` : name); if (!fs.existsSync(p) && !fs.existsSync(p + '.part')) return p; }
}

// onAsk: ব্যবহারকারীকে জিজ্ঞেস করতে হবে; onChange: অবস্থা বদলেছে; saveDir, onFile: নামানো ফাইল
function createLink({ saveDir, onAsk = () => {}, onChange = () => {}, onFile = () => {}, addSession = () => {}, idle = () => true, onAccept = () => {}, onDone = () => {}, askMs = ASK_MS, pingMs = PING_MS }) {
  let phone = null, ask = null, timer = null, misses = 0, getting = null;
  const same = (p, t) => !!p && p.token === t;

  const drop = (p) => {
    if (!p || phone !== p) return;
    phone = null; clearInterval(timer); timer = null;
    if (getting) getting.abort();
    onChange();
  };
  const ping = async () => {
    const p = phone; if (!p) return;
    try {
      const res = await request(p, '/hello', { timeout: 4000 });
      res.resume();
      if (res.statusCode !== 200) return drop(p); // ফোন আর এই টোকেন মানছে না
      misses = 0;
    } catch (e) { if (++misses >= LOST) drop(p); }
  };

  const end = async () => {
    const p = phone; if (!p) return;
    drop(p);
    try { (await request(p, '/bye', { method: 'POST', timeout: 3000 })).resume(); } catch (e) { /* ফোন নিজেই ৪৫ সেকেন্ডে কেটে দেবে */ }
  };
  // একটা দফার সব ফাইল পৌঁছালে সংযোগ নিজে বন্ধ; অন্য দিকে তখনো কিছু চললে সেটা শেষ হওয়া পর্যন্ত থাকে
  const finished = async (received) => {
    if (!phone || getting || !idle()) return false;
    const done = end();
    onDone(received);
    await done;
    return true;
  };

  return {
    finished,
    state: () => ({ phone: phone ? { name: phone.name, ip: phone.ip } : null, ask: ask ? { id: ask.id, name: ask.name, ip: ask.ip } : null }),
    phone: () => phone,
    isFrom: (ip) => !!phone && String(ip || '').replace(/^::ffff:/, '') === phone.ip,
    onConnect({ ip, port, token, name, signal }) {
      if (ask) return Promise.resolve(false); // একবারে একটাই অনুরোধ
      return new Promise((resolve) => {
        const me = ask = { id: crypto.randomBytes(6).toString('hex'), ip, name };
        const done = (yes) => {
          if (ask !== me) return;
          ask = null; clearTimeout(t);
          if (yes) {
            if (phone) { const old = phone; drop(old); request(old, '/bye', { method: 'POST', timeout: 3000 }).then((r) => r.resume()).catch(() => {}); }
            phone = { ip, port, token, name }; misses = 0;
            timer = setInterval(ping, pingMs); if (timer.unref) timer.unref();
            onAccept();
          }
          onChange(); resolve(yes);
        };
        me.done = done;
        const t = setTimeout(() => done(false), askMs);
        if (signal) signal.addEventListener('abort', () => done(false));
        onAsk(); onChange();
      });
    },
    answer(id, yes) { if (ask && ask.id === id) ask.done(!!yes); },
    onBye(token) { if (same(phone, token)) drop(phone); },
    end,
    async list(kind, offset = 0) {
      if (!phone || !KINDS.includes(kind)) return { ok: false };
      try {
        const res = await request(phone, `/list?kind=${kind}&offset=${Math.max(0, offset | 0)}`);
        if (res.statusCode !== 200) { res.resume(); return { ok: false }; }
        const j = JSON.parse((await read(res, 4 * 1048576)).toString('utf8'));
        return { ok: true, denied: !!j.denied, total: j.total | 0, items: j.items.slice(0, 200).map((f) => ({ id: String(f.id).slice(0, 200), name: safeName(f.name), size: Math.max(0, +f.size || 0) })) };
      } catch (e) { return { ok: false }; }
    },
    async thumb(kind, id) {
      if (!phone || !KINDS.includes(kind)) return '';
      try {
        const res = await request(phone, `/thumb?kind=${kind}&id=${encodeURIComponent(id)}`, { timeout: 15000 });
        const type = res.headers['content-type'];
        if (res.statusCode !== 200 || (type !== 'image/jpeg' && type !== 'image/png')) { res.resume(); return ''; }
        return `data:${type};base64,` + (await read(res, 1048576)).toString('base64');
      } catch (e) { return ''; }
    },
    busy: () => !!getting,
    cancel() { if (getting) getting.abort(); },
    // বাছা ফাইলগুলো একটার পর একটা নামানো
    async get(kind, items) {
      const p = phone;
      if (!p || getting || !KINDS.includes(kind) || !items.length) return { ok: false, error: getting ? 'busy' : 'gone' };
      const stop = getting = new AbortController();
      const list = items.slice(0, 2000).map((f) => ({ id: String(f.id), name: safeName(f.name), size: Math.max(0, +f.size || 0) }));
      const session = new Session({ id: crypto.randomBytes(8).toString('hex'), dir: 'in', peer: p.name, files: list });
      addSession(session);
      let failed = 0;
      try {
        for (let i = 0; i < list.length && !stop.signal.aborted; i++) {
          session.set(i, { state: 'running' });
          let part = '';
          try {
            const dir = saveDir(); fs.mkdirSync(dir, { recursive: true });
            const res = await request(p, `/get?kind=${kind}&id=${encodeURIComponent(list[i].id)}`, { timeout: 60000, signal: stop.signal });
            const size = Number(res.headers['content-length']);
            if (res.statusCode !== 200 || !Number.isSafeInteger(size) || size < 0) { res.resume(); throw new Error('no file'); }
            if (fs.statfsSync) { const v = fs.statfsSync(dir); if (v.bavail * v.bsize < size + 50 * 1048576) { res.destroy(); throw new Error('disk full'); } }
            const dest = freePath(dir, list[i].name); part = dest + '.part';
            const out = fs.createWriteStream(part, { flags: 'wx' });
            let done = 0;
            session.set(i, { name: path.basename(dest), size });
            res.on('data', (d) => { done += d.length; session.set(i, { done }); });
            await require('stream/promises').pipeline(res, out, { signal: stop.signal });
            if (done !== size) throw new Error('short');
            fs.renameSync(part, dest); part = '';
            session.set(i, { done, state: 'done', path: dest });
            onFile({ path: dest, size, name: path.basename(dest) });
          } catch (e) {
            if (part) fs.rmSync(part, { force: true });
            session.set(i, { state: 'failed' }); failed++;
          }
        }
        if (stop.signal.aborted) { session.cancel(); return { ok: false, error: 'cancelled' }; }
        if (!failed) { getting = null; await finished(true); }
        return { ok: !failed, error: failed ? 'some' : '' };
      } finally { getting = null; }
    },
    // পিসি থেকে ফোনে: আলাদা ঠিকানা-কোড লাগে না
    target: () => (phone ? { addr: phone.ip + ':' + phone.port, code: phone.token, hello: () => share.hello(phone.ip + ':' + phone.port, phone.token) } : null),
  };
}

module.exports = { createLink, KINDS };
