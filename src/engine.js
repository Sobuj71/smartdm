'use strict';
// SmartDM ডাউনলোড ইঞ্জিন: মাল্টি-সেগমেন্ট, pause/resume, শিডিউল, ভিডিও (yt-dlp)
const fs = require('fs');
const path = require('path');
const http = require('http');
const https = require('https');
const { URL } = require('url');
const { EventEmitter } = require('events');
const { spawn } = require('child_process');
const crypto = require('crypto');

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';
const MIN_SEG = 1024 * 1024;

function open(url, { method = 'GET', headers = {} } = {}, left = 8) {
  return new Promise((resolve, reject) => {
    let u;
    try { u = new URL(url); } catch (e) { return reject(new Error('অবৈধ লিংক')); }
    if (!/^https?:$/.test(u.protocol)) return reject(new Error('শুধু http/https লিংক চলবে'));
    const lib = u.protocol === 'https:' ? https : http;
    const req = lib.request(u, { method, headers: { 'User-Agent': UA, Accept: '*/*', ...headers } }, (res) => {
      if ([301, 302, 303, 307, 308].includes(res.statusCode) && res.headers.location && left > 0) {
        res.resume();
        return resolve(open(new URL(res.headers.location, u).href, { method, headers }, left - 1));
      }
      res.finalUrl = u.href;
      resolve(res);
    });
    req.on('error', reject);
    req.setTimeout(30000, () => req.destroy(new Error('সংযোগের সময় শেষ')));
    req.end();
  });
}

function sanitize(name) {
  return (name || '').replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_').replace(/^\.+/, '').trim().slice(0, 180);
}

function nameFromHeaders(res, url) {
  const cd = res.headers['content-disposition'] || '';
  let m = /filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)/i.exec(cd);
  if (m) { try { return sanitize(decodeURIComponent(m[1])); } catch (e) { /* fallthrough */ } }
  m = /filename\s*=\s*"?([^";]+)"?/i.exec(cd);
  if (m) return sanitize(m[1]);
  try {
    const base = path.basename(new URL(url).pathname);
    if (base) return sanitize(decodeURIComponent(base)) || 'download';
  } catch (e) { /* ignore */ }
  return 'download';
}

function uniquePath(dir, name) {
  let p = path.join(dir, name);
  if (!fs.existsSync(p) && !fs.existsSync(p + '.sdm')) return name;
  const ext = path.extname(name), base = path.basename(name, ext);
  for (let i = 1; i < 10000; i++) {
    const n = `${base} (${i})${ext}`;
    p = path.join(dir, n);
    if (!fs.existsSync(p) && !fs.existsSync(p + '.sdm')) return n;
  }
  return `${base}-${Date.now()}${ext}`;
}

class DownloadManager extends EventEmitter {
  constructor({ dataDir, defaultDir, maxActive = 3, maxSegments = 8, speedLimit = 0, ytdlpPath = 'yt-dlp', ffmpegPath = null, jsRuntime = null }) {
    super();
    this.dataDir = dataDir;
    this.stateFile = path.join(dataDir, 'downloads.json');
    this.settings = { defaultDir, maxActive, maxSegments, speedLimit, ytdlpPath, ffmpegPath, jsRuntime };
    this._next = 0;
    this.items = new Map();
    this.ctl = new Map(); // id -> runtime control
    fs.mkdirSync(dataDir, { recursive: true });
    this._load();
    this._saveTimer = null;
    this._tick = setInterval(() => this._tickAll(), 500);
    this._sched = setInterval(() => this._checkSchedule(), 10000);
    this._tick.unref && this._tick.unref();
    this._sched.unref && this._sched.unref();
  }

  _load() {
    try {
      const arr = JSON.parse(fs.readFileSync(this.stateFile, 'utf8'));
      for (const it of arr) {
        if (it.status === 'downloading' || it.status === 'queued') it.status = 'paused';
        it.speed = 0;
        this.items.set(it.id, it);
      }
    } catch (e) { /* first run */ }
  }

  _saveSoon() {
    if (this._saveTimer) return;
    this._saveTimer = setTimeout(() => { this._saveTimer = null; this.saveNow(); }, 800);
  }

  saveNow() {
    try {
      const tmp = this.stateFile + '.tmp';
      fs.writeFileSync(tmp, JSON.stringify([...this.items.values()]));
      fs.renameSync(tmp, this.stateFile);
    } catch (e) { /* ignore */ }
  }

  list() { return [...this.items.values()].sort((a, b) => b.createdAt - a.createdAt).map((i) => this._view(i)); }

  _view(i) {
    const done = i.segments ? i.segments.reduce((s, g) => s + g.downloaded, 0) : i.downloaded || 0;
    return { id: i.id, url: i.url, filename: i.filename, dir: i.dir, size: i.size, type: i.type, status: i.status, error: i.error,
      downloaded: i.type === 'video' ? i.downloaded || 0 : done, percent: i.type === 'video' ? i.percent || 0 : (i.size > 0 ? Math.min(100, (done / i.size) * 100) : 0),
      speed: i.speed || 0, eta: (i.speed > 0 && i.size > 0) ? Math.max(0, (i.size - (i.type === 'video' ? i.downloaded || 0 : done)) / i.speed) : 0, format: i.format || null, scheduledAt: i.scheduledAt || null, createdAt: i.createdAt, resumable: i.resumable };
  }

  _emit(i) { this.emit('update', this._view(i)); this._saveSoon(); }

  async add({ url, filename, dir, headers = {}, video = false, scheduledAt = null, referrer, cookie, format }) {
    url = (url || '').trim();
    if (!url) throw new Error('লিংক দিন');
    new URL(url); // validate
    const id = crypto.randomBytes(5).toString('hex');
    const h = { ...headers };
    if (referrer) h.Referer = referrer;
    if (cookie) h.Cookie = cookie;
    const it = { id, url, type: video ? 'video' : 'file', dir: dir || this.settings.defaultDir, headers: h, status: 'queued', createdAt: Date.now(),
      filename: filename ? sanitize(filename) : '', format: format || null, size: 0, segments: null, speed: 0, scheduledAt: scheduledAt || null };
    fs.mkdirSync(it.dir, { recursive: true });
    this.items.set(id, it);
    if (scheduledAt && scheduledAt > Date.now()) it.status = 'scheduled';
    this._emit(it);
    this._pump();
    return this._view(it);
  }

  async probeUrl(url, headers = {}) {
    const p = await this._probe({ url, headers });
    return { name: p.name, size: p.size, resumable: p.resumable };
  }

  redownload(id) {
    const it = this.items.get(id); if (!it) return;
    const c = this.ctl.get(id); if (c) this._abort(c);
    if (it.filename && it.type !== 'video') for (const p of [path.join(it.dir, it.filename), path.join(it.dir, it.filename + '.sdm')]) { try { fs.unlinkSync(p); } catch (e) { /* ignore */ } }
    it.segments = null; it.downloaded = 0; it.percent = 0; it.speed = 0; it.error = null; it.status = 'queued';
    this._emit(it); this._pump();
  }

  // yt-dlp-র সাধারণ আর্গুমেন্ট ও এনভায়রনমেন্ট: YouTube-এর জন্য JS runtime (Electron-কেই node হিসেবে ব্যবহার) + ffmpeg
  _ytBase() {
    const a = [];
    const env = { ...process.env, PYTHONUTF8: '1', PYTHONIOENCODING: 'utf-8' };
    if (this.settings.jsRuntime) { a.push('--js-runtimes', 'node:' + this.settings.jsRuntime, '--remote-components', 'ejs:github'); env.ELECTRON_RUN_AS_NODE = '1'; }
    if (this.settings.ffmpegPath) a.push('--ffmpeg-location', this.settings.ffmpegPath);
    return { args: a, env };
  }

  // ডিস্কে আসল ফাইলটা খুঁজে বের করা: yt-dlp-র দেওয়া পাথে বিশেষ অক্ষর (｜ ： ইত্যাদি) গোলমাল করলে [ভিডিও-আইডি] দিয়ে মিলিয়ে নেয়
  resolveFile(it, vid) {
    try {
      const full = path.join(it.dir, it.filename || '');
      if (!it.filename || !fs.existsSync(full)) {
        const id = vid || (/\[([\w-]{6,})\]\.\w+$/.exec(it.filename || '') || [])[1];
        if (id) {
          const hit = fs.readdirSync(it.dir).filter((n) => n.includes('[' + id + ']') && !/\.(part|ytdl|temp)$/i.test(n) && !/\.f\d+\./.test(n))
            .map((n) => ({ n, t: fs.statSync(path.join(it.dir, n)).mtimeMs })).sort((a, b) => b.t - a.t)[0];
          if (hit) { it.filename = hit.n; this.saveNow(); }
        }
      }
      const st = fs.statSync(path.join(it.dir, it.filename));
      if (it.type === 'video') { it.size = st.size; it.downloaded = st.size; }
      return path.join(it.dir, it.filename);
    } catch (e) { return null; }
  }

  // কোয়ালিটি অনুযায়ী ফরম্যাট: ffmpeg থাকলে ভিডিও+অডিও মার্জ (mp4, সব প্লেয়ারে অডিওসহ চলে), না থাকলে অডিওসহ রেডিমেড ফরম্যাট
  _ytFormat(height) {
    const ff = !!this.settings.ffmpegPath;
    if (height) return ff ? `bv*[height<=${height}]+ba/b[height<=${height}]/bv*+ba/b` : `b[height<=${height}]/b`;
    return ff ? 'bv*+ba/b' : 'b';
  }

  // yt-dlp দিয়ে ভিডিওর তথ্য ও কোয়ালিটি তালিকা
  videoInfo(url) {
    return new Promise((resolve, reject) => {
      let proc, out = '', err = '';
      const yb = this._ytBase(); try { proc = spawn(this.settings.ytdlpPath, ['-J', '--no-playlist', '--no-warnings', ...yb.args, url], { windowsHide: true, env: yb.env }); } catch (e) { return reject(new Error('yt-dlp চালু করা যায়নি')); }
      const timer = setTimeout(() => { try { proc.kill(); } catch (e) { /* ignore */ } reject(new Error('সময় শেষ, আবার চেষ্টা করুন')); }, 60000);
      proc.on('error', () => { clearTimeout(timer); reject(new Error('yt-dlp পাওয়া যায়নি (bin ফোল্ডারে yt-dlp.exe দিন)')); });
      proc.stdout.on('data', (d) => (out += d)); proc.stderr.on('data', (d) => (err += d));
      proc.on('close', (code) => {
        clearTimeout(timer);
        if (code !== 0) return reject(new Error((err.split('\n').filter((l) => /ERROR/.test(l)).pop() || 'ভিডিওর তথ্য পাওয়া যায়নি').replace(/^ERROR:\s*/, '')));
        try {
          const j = JSON.parse(out); const hasFF = !!this.settings.ffmpegPath;
          const byH = new Map();
          for (const f of j.formats || []) {
            if (!f.vcodec || f.vcodec === 'none' || !f.height) continue;
            if (!hasFF && (!f.acodec || f.acodec === 'none')) continue;
            const cur = byH.get(f.height);
            if (!cur || (f.ext === 'mp4' && cur.ext !== 'mp4')) byH.set(f.height, { height: f.height, ext: f.ext });
          }
          const options = [...byH.values()].sort((a, b) => b.height - a.height).map((o) => ({ label: o.height + 'p', ext: (o.ext || 'mp4').toUpperCase(),
            format: this._ytFormat(o.height) }));
          options.push({ label: 'অডিও', ext: 'M4A', format: 'ba[ext=m4a]/ba/b' });
          if (options.length === 1) options.unshift({ label: 'সেরা', ext: 'MP4', format: this._ytFormat(0) });
          resolve({ title: j.title, thumbnail: j.thumbnail, duration: j.duration, uploader: j.uploader, options });
        } catch (e) { reject(new Error('ভিডিওর তথ্য পড়া যায়নি')); }
      });
    });
  }

  _checkSchedule() {
    const now = Date.now();
    for (const it of this.items.values()) {
      if (it.status === 'scheduled' && it.scheduledAt && it.scheduledAt <= now) { it.status = 'queued'; it.scheduledAt = null; this._emit(it); }
    }
    this._pump();
  }

  _activeCount() { return [...this.items.values()].filter((i) => i.status === 'downloading').length; }

  _pump() {
    for (const it of this.items.values()) {
      if (this._activeCount() >= this.settings.maxActive) break;
      if (it.status === 'queued' && !this.ctl.has(it.id)) this._start(it);
    }
  }

  pause(id) {
    const it = this.items.get(id); if (!it) return;
    if (it.status === 'queued' || it.status === 'scheduled') { it.status = 'paused'; this._emit(it); return; }
    if (it.status !== 'downloading') return;
    const c = this.ctl.get(id);
    it.status = 'paused'; it.speed = 0;
    if (c) this._abort(c);
    this._emit(it);
  }

  resume(id) {
    const it = this.items.get(id); if (!it) return;
    if (['paused', 'error', 'scheduled'].includes(it.status)) { it.status = 'queued'; it.error = null; it.scheduledAt = null; this._emit(it); this._pump(); }
  }

  remove(id, deleteFile = false) {
    const it = this.items.get(id); if (!it) return;
    const c = this.ctl.get(id);
    if (c) this._abort(c);
    this.items.delete(id); this.ctl.delete(id);
    if (deleteFile && it.filename) {
      for (const p of [path.join(it.dir, it.filename), path.join(it.dir, it.filename + '.sdm')]) { try { fs.unlinkSync(p); } catch (e) { /* ignore */ } }
    }
    this.emit('removed', id); this.saveNow();
  }

  _abort(c) {
    c.aborted = true;
    for (const r of c.reqs) { try { r.destroy(); } catch (e) { /* ignore */ } }
    if (c.proc) { try { c.proc.kill(); } catch (e) { /* ignore */ } }
  }

  async _start(it) {
    const c = { aborted: false, reqs: new Set(), bytesTick: 0, fd: null, proc: null };
    this.ctl.set(it.id, c);
    it.status = 'downloading'; it.error = null; this._emit(it);
    try {
      if (it.type === 'video') await this._runVideo(it, c); else await this._runFile(it, c);
      if (!c.aborted) { it.status = 'done'; it.speed = 0; it.percent = 100; }
    } catch (e) {
      if (!c.aborted) { it.status = 'error'; it.error = e.message || String(e); it.speed = 0; }
    } finally {
      if (c.fd) { try { await c.fd.close(); } catch (e) { /* ignore */ } }
      this.ctl.delete(it.id);
      this._emit(it); this.saveNow();
      this._pump();
    }
  }

  async _probe(it) {
    // Range: 0-0 দিয়ে সাইজ ও resume সাপোর্ট জানা
    const res = await open(it.url, { headers: { ...it.headers, Range: 'bytes=0-0' } });
    if (res.statusCode >= 400) { res.resume(); throw new Error(`সার্ভার ত্রুটি: HTTP ${res.statusCode}`); }
    let size = 0, resumable = false;
    if (res.statusCode === 206) {
      const m = /\/(\d+)$/.exec(res.headers['content-range'] || '');
      if (m) { size = +m[1]; resumable = true; }
    } else {
      size = +res.headers['content-length'] || 0;
      resumable = /bytes/i.test(res.headers['accept-ranges'] || '') && size > 0;
    }
    const name = nameFromHeaders(res, res.finalUrl);
    const finalUrl = res.finalUrl;
    res.destroy();
    return { size, resumable, name, finalUrl };
  }

  async _runFile(it, c) {
    if (!it.segments) {
      const p = await this._probe(it);
      if (c.aborted) return;
      it.size = p.size; it.resumable = p.resumable; it.finalUrl = p.finalUrl;
      if (!it.filename) it.filename = uniquePath(it.dir, p.name);
      const n = p.resumable ? Math.max(1, Math.min(this.settings.maxSegments, Math.floor(p.size / MIN_SEG))) : 1;
      it.segments = [];
      if (p.size > 0) {
        const part = Math.floor(p.size / n);
        for (let i = 0; i < n; i++) it.segments.push({ start: i * part, end: i === n - 1 ? p.size - 1 : (i + 1) * part - 1, downloaded: 0 });
      } else it.segments.push({ start: 0, end: -1, downloaded: 0 });
      this._emit(it);
    }
    const tmp = path.join(it.dir, it.filename + '.sdm');
    const final = path.join(it.dir, it.filename);
    const exists = fs.existsSync(tmp);
    if (!exists) for (const s of it.segments) s.downloaded = 0;
    c.fd = await fs.promises.open(tmp, exists ? 'r+' : 'w+');
    if (!exists && it.size > 0) await c.fd.truncate(it.size);
    const results = await Promise.allSettled(it.segments.map((s) => this._runSegment(it, c, s)));
    if (c.aborted) return;
    const bad = results.find((r) => r.status === 'rejected');
    if (bad) throw bad.reason;
    await c.fd.close(); c.fd = null;
    fs.renameSync(tmp, final);
  }

  async _runSegment(it, c, seg) {
    const total = seg.end >= 0 ? seg.end - seg.start + 1 : Infinity;
    let fails = 0;
    while (!c.aborted && seg.downloaded < total) {
      try {
        const pos0 = seg.start + seg.downloaded;
        const headers = { ...it.headers };
        if (it.resumable) headers.Range = `bytes=${pos0}-${seg.end >= 0 ? seg.end : ''}`;
        const res = await open(it.finalUrl || it.url, { headers });
        c.reqs.add(res);
        if (res.statusCode >= 400) { res.resume(); throw new Error(`HTTP ${res.statusCode}`); }
        if (it.resumable && res.statusCode !== 206) { res.resume(); throw new Error('সার্ভার resume সাপোর্ট করছে না'); }
        await new Promise((resolve, reject) => {
          res.on('data', (chunk) => {
            if (c.aborted) return;
            let buf = chunk;
            const remain = total - seg.downloaded;
            if (buf.length > remain) buf = buf.subarray(0, remain);
            res.pause();
            c.fd.write(buf, 0, buf.length, seg.start + seg.downloaded).then(() => this._throttle(buf.length)).then(() => {
              seg.downloaded += buf.length; c.bytesTick += buf.length; fails = 0;
              if (seg.downloaded >= total) { res.destroy(); resolve(); } else res.resume();
            }).catch(reject);
          });
          res.on('end', () => resolve());
          res.on('close', () => resolve());
          res.on('error', (e) => (c.aborted ? resolve() : reject(e)));
        });
        c.reqs.delete(res);
        if (seg.end < 0) break; // অজানা সাইজ: স্ট্রিম শেষ
      } catch (e) {
        if (c.aborted) return;
        if (++fails > 6) throw new Error('ডাউনলোড ব্যর্থ: ' + e.message);
        await new Promise((r) => setTimeout(r, 1000 * fails));
      }
    }
    if (seg.end < 0) it.size = seg.downloaded;
  }

  _runVideo(it, c, retry = false) {
    return new Promise((resolve, reject) => {
      const tpl = 'download:SDM %(progress._percent_str)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s';
      const args = ['--no-playlist', '--newline', '--no-colors', '--no-simulate', '-P', it.dir, '-o', '%(title).150B [%(id)s].%(ext)s',
        '--progress-template', tpl, '--print', 'after_move:SDMFILE %(filepath)s', '--print', 'pre_process:SDMTITLE %(title)s', '--print', 'pre_process:SDMID %(id)s', '--continue'];
      const yb = this._ytBase(); args.push(...yb.args);
      const audioOnly = it.format && /^ba\b/.test(it.format);
      args.push('-f', it.format ? (audioOnly || /\/b$/.test(it.format) ? it.format : it.format + '/b') : this._ytFormat(0));
      if (!audioOnly) { args.push('-S', 'res,vcodec:h264,acodec:m4a'); if (this.settings.ffmpegPath) args.push('--merge-output-format', 'mp4'); }
      if (it.headers && it.headers.Cookie) args.push('--add-header', 'Cookie:' + it.headers.Cookie);
      if (it.headers && it.headers.Referer) args.push('--referer', it.headers.Referer);
      if (retry) args.push('--extractor-args', 'youtube:player_client=default,android_vr');
      args.push(it.url);
      let proc;
      try { proc = spawn(this.settings.ytdlpPath, args, { windowsHide: true, env: yb.env }); } catch (e) { return reject(new Error('yt-dlp চালু করা যায়নি')); }
      c.proc = proc;
      let errTxt = '', buf = '';
      proc.on('error', () => reject(new Error('yt-dlp পাওয়া যায়নি (bin ফোল্ডারে yt-dlp.exe দিন)')));
      const onLine = (line) => {
        if (line.startsWith('SDM ')) {
          const [pct, dl, tb, te, sp] = line.slice(4).split('|');
          const num = (v) => (isNaN(parseFloat(v)) ? 0 : parseFloat(v));
          it.percent = num(pct); it.downloaded = num(dl); it.size = num(tb) || num(te) || it.size; it.speed = num(sp); c.bytesTick = 0;
        } else if (line.startsWith('SDMFILE ')) { const f = line.slice(8).trim(); it.filename = path.basename(f); it.dir = path.dirname(f); }
        else if (line.startsWith('SDMID ')) { c.vid = line.slice(6).trim(); }
        else if (line.startsWith('SDMTITLE ')) { if (!it.filename) it.filename = line.slice(9).trim(); }
      };
      proc.stdout.on('data', (d) => { buf += d.toString('utf8'); const ls = buf.split(/\r?\n/); buf = ls.pop(); ls.forEach(onLine); });
      proc.stderr.on('data', (d) => { errTxt += d.toString('utf8'); errTxt = errTxt.slice(-600); });
      proc.on('close', (code) => {
        if (c.aborted) return resolve();
        if (code === 0) { this.resolveFile(it, c.vid); return resolve(); }
        if (!retry && /youtu\.?be/.test(it.url)) return resolve(this._runVideo(it, c, true)); // অন্য ক্লায়েন্টে একবার আবার চেষ্টা
        const msg = (errTxt.split('\n').filter((l) => /ERROR/.test(l)).pop() || errTxt || 'ভিডিও ডাউনলোড ব্যর্থ').trim();
        reject(new Error(msg));
      });
    });
  }

  // গ্লোবাল স্পিড লিমিট (bytes/sec, 0 = সীমাহীন)
  _throttle(n) {
    const lim = this.settings.speedLimit;
    if (!lim) return null;
    const now = Date.now();
    this._next = Math.max(this._next, now) + (n / lim) * 1000;
    const wait = this._next - now;
    return wait > 5 ? new Promise((r) => setTimeout(r, wait)) : null;
  }

  _tickAll() {
    for (const [id, c] of this.ctl) {
      const it = this.items.get(id); if (!it || it.status !== 'downloading') continue;
      if (it.type !== 'video') { it.speed = c.bytesTick * 2; c.bytesTick = 0; }
      this.emit('update', this._view(it));
    }
  }

  shutdown() {
    for (const c of this.ctl.values()) this._abort(c);
    for (const it of this.items.values()) if (it.status === 'downloading') it.status = 'paused';
    clearInterval(this._tick); clearInterval(this._sched);
    this.saveNow();
  }
}

// ব্রাউজার এক্সটেনশনের জন্য লোকাল API (শুধু chrome-extension:// অরিজিন)
function startApi(manager, { port = 6800, onShow, onExtension } = {}) {
  const server = http.createServer((req, res) => {
    const origin = req.headers.origin || '';
    const allowed = origin.startsWith('chrome-extension://') || origin.startsWith('moz-extension://');
    if (allowed) {
      res.setHeader('Access-Control-Allow-Origin', origin);
      res.setHeader('Access-Control-Allow-Headers', 'Content-Type, X-SmartDM');
      res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
    }
    if (req.method === 'OPTIONS') { res.writeHead(allowed ? 204 : 403); return res.end(); }
    const json = (code, obj) => { res.writeHead(code, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(obj)); };
    if (req.headers['x-smartdm'] !== '1' || (origin && !allowed)) return json(403, { ok: false, error: 'forbidden' });
    if (allowed && onExtension) onExtension();
    if (req.method === 'GET' && req.url === '/ping') return json(200, { ok: true, app: 'SmartDM' });
    if (req.method === 'POST' && req.url === '/add') {
      let body = '';
      req.on('data', (d) => { body += d; if (body.length > 1e6) req.destroy(); });
      req.on('end', async () => {
        try {
          const d = JSON.parse(body || '{}');
          const item = await manager.add({ url: d.url, filename: d.filename, headers: {}, video: !!d.video, referrer: d.referrer, cookie: d.cookie });
          if (onShow) onShow(item);
          json(200, { ok: true, id: item.id });
        } catch (e) { json(400, { ok: false, error: e.message }); }
      });
      return;
    }
    json(404, { ok: false });
  });
  return new Promise((resolve, reject) => {
    server.on('error', reject);
    server.listen(port, '127.0.0.1', () => resolve(server));
  });
}

module.exports = { DownloadManager, startApi, open, sanitize };
