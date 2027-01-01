'use strict';
// SmartDM ডাউনলোড ইঞ্জিন: মাল্টি-সেগমেন্ট, pause/resume, শিডিউল, ভিডিও (yt-dlp)
const fs = require('fs');
const path = require('path');
const http = require('http');
const https = require('https');
const tls = require('tls');
const { URL } = require('url');
const { EventEmitter } = require('events');
const { spawn, execFile, spawnSync } = require('child_process');
const crypto = require('crypto');
const netMod = require('net');
const zip = require('./zip');
const { extractZip } = require('./unzip');
const torrent = require('./torrent');
const rpc = require('./rpc');
const links = require('./links');
const netopts = require('./netopts');
const live = require('./live');
const { cleanHash, algoOf, hashFile } = require('./hash');

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';
const MIN_SEG = 1024 * 1024;
const SPLIT_MIN = 2 * MIN_SEG; // এর চেয়ে বেশি বাকি থাকলে খালি হওয়া কানেকশন সেটাকে ভাগ করে নেয় (ডায়নামিক সেগমেন্টেশন)
const DAYS = [0, 1, 2, 3, 4, 5, 6];
// ইন্টারনেট চলে যাওয়ার মতো ত্রুটি: এগুলোতে ডাউনলোড "ব্যর্থ" না হয়ে অপেক্ষা করে, নেট ফিরলে নিজে আবার চলে
const NET_ERR = /ENOTFOUND|EAI_AGAIN|ECONNRESET|ECONNREFUSED|ECONNABORTED|ETIMEDOUT|ENETUNREACH|EHOSTUNREACH|ENETDOWN|ENETRESET|EPIPE|socket hang up|সংযোগের সময় শেষ|getaddrinfo|timed? ?out|Connection (reset|refused|aborted)|Network is unreachable|name resolution|Unable to download (webpage|API page)|Failed to resolve|No route to host|Remote end closed|IncompleteRead|HTTP( Error)? 50[234]/i;
const isNetErr = (m) => NET_ERR.test(String(m || ''));
const NET_MSG = 'ইন্টারনেট সংযোগ নেই, নেট ফিরলে নিজে আবার চালু হবে';
const CAP_MSG = 'আজকের ডেটা সীমা শেষ, কাল নিজে আবার চালু হবে';
const BUSY = ['downloading', 'queued', 'waiting'];
const dayKey = (d = new Date()) => d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
// লিংকের সার্ভারে TCP সংযোগ হয় কিনা (নেট ফিরেছে কিনা বোঝার জন্য)
function reachable(url, ms = 5000) {
  return new Promise((resolve) => {
    let u; try { u = new URL(url); } catch (e) { return resolve(false); }
    const host = PROXY ? PROXY.host : bare(u.hostname), port = PROXY ? PROXY.port : (+u.port || (u.protocol === 'https:' ? 443 : 80));
    const s = netMod.connect({ host, port }); let done = false;
    const end = (v) => { if (done) return; done = true; s.destroy(); resolve(v); };
    s.setTimeout(ms, () => end(false)); s.on('connect', () => end(true)); s.on('error', () => end(false));
  });
}

// প্রক্সি (IDM-এর মতো): { host, port, user, pass } — http লিংক সরাসরি প্রক্সিতে, https লিংক CONNECT টানেলে
let PROXY = null;
function setProxy(p) { PROXY = p && p.host ? { host: String(p.host).trim(), port: +p.port || 8080, user: p.user || '', pass: p.pass || '' } : null; }
function getProxy() { return PROXY; }
function proxyAuth() { return PROXY && PROXY.user ? { 'Proxy-Authorization': 'Basic ' + Buffer.from(PROXY.user + ':' + PROXY.pass).toString('base64') } : {}; }
const bare = (h) => h.replace(/^\[|\]$/g, '');
function tunnel(u) {
  return new Promise((resolve, reject) => {
    const port = u.port || 443;
    const r = http.request({ host: PROXY.host, port: PROXY.port, method: 'CONNECT', path: `${u.hostname}:${port}`, headers: { Host: `${u.hostname}:${port}`, ...proxyAuth() } });
    r.on('connect', (res, sock) => { if (res.statusCode !== 200) { sock.destroy(); return reject(new Error('প্রক্সি সংযোগ ব্যর্থ: HTTP ' + res.statusCode)); } resolve(sock); });
    r.on('error', (e) => reject(new Error('প্রক্সি পাওয়া যায়নি: ' + e.message)));
    r.setTimeout(30000, () => r.destroy(new Error('প্রক্সির সময় শেষ')));
    r.end();
  });
}
// ব্রাউজারের আসল User-Agent (এক্সটেনশন পাঠায়)। লগইন/Cloudflare-সুরক্ষিত সাইটের কুকি ব্রাউজারের UA-র সাথে বাঁধা থাকে,
// তাই অন্য UA পাঠালে সাইট "যাচাই" পাতা দেয়।
let BROWSER_UA = '';
function setBrowserUA(ua) { ua = String(ua || ''); if (/^Mozilla\/5\.0 /.test(ua) && ua.length < 400 && !/[\r\n]/.test(ua)) BROWSER_UA = ua; }
let PROFILE = ''; // বাছাই করা ব্রাউজার পরিচয় (খালি = আসল ব্রাউজার থেকে পাওয়াটা)
function setProfile(name) { PROFILE = netopts.PROFILES[name] || ''; }
function getBrowserUA() { return PROFILE || BROWSER_UA || UA; }
// বিকল্প সংযোগ (অ্যাপের Chromium নেটওয়ার্ক): Node-এর সংযোগ সাইট আটকে দিলে (HTTP 403/503) একই লিংক এই পথে আবার চাওয়া হয়।
// Chromium-এর সংযোগ ব্রাউজারের মতো দেখায়, তাই Cloudflare-এর মতো সুরক্ষা সাধারণত খুলে দেয়।
let ALT = null; const altHosts = new Set();
function setAltOpener(fn) { ALT = typeof fn === 'function' ? fn : null; altHosts.clear(); }
const BLOCKED = (res) => res.statusCode === 403 || res.statusCode === 503;
const challenged = (res) => !!(res.headers && (res.headers['cf-mitigated'] || (/cloudflare/i.test(res.headers.server || '') && BLOCKED(res) && /text\/html/i.test(res.headers['content-type'] || ''))));
// দুটো হোস্ট একই সাইটের কিনা (শেষ দুই অংশ মিলিয়ে): অন্য সাইটে রিডাইরেক্ট হলে কুকি পাঠানো হয় না, ব্রাউজারও পাঠায় না
const siteOf = (h) => bare(String(h || '')).toLowerCase().split(':')[0].split('.').slice(-2).join('.');
const basic = (user, pass) => 'Basic ' + Buffer.from(user + ':' + (pass || '')).toString('base64');

async function open(url, { method = 'GET', headers = {}, insecure = false } = {}, left = 8) {
  if (left === 8) url = links.mirror(url);
  if (links.isMirror(url)) { headers = { ...headers }; for (const k of Object.keys(headers)) if (/^(cookie|authorization|referer)$/i.test(k)) delete headers[k]; }
  let u;
  try { u = new URL(url); } catch (e) { throw new Error('অবৈধ লিংক'); }
  if (!/^https?:$/.test(u.protocol)) throw new Error('শুধু http/https লিংক চলবে');
  const h = { 'User-Agent': getBrowserUA(), Accept: '*/*', ...headers };
  if (u.username && !h.Authorization) h.Authorization = basic(decodeURIComponent(u.username), decodeURIComponent(u.password));
  const clean = new URL(u.href); clean.username = ''; clean.password = '';
  let lib, opts;
  if (PROXY && u.protocol === 'http:') {
    lib = http; opts = { host: PROXY.host, port: PROXY.port, path: clean.href, method, headers: { ...h, Host: u.host, ...proxyAuth() } };
  } else if (PROXY) {
    const sock = await tunnel(u);
    lib = https; opts = { host: bare(u.hostname), port: u.port || 443, path: u.pathname + u.search, method, headers: { ...h, Host: u.host }, createConnection: () => tls.connect({ socket: sock, servername: bare(u.hostname), rejectUnauthorized: !insecure }) };
  } else {
    lib = u.protocol === 'https:' ? https : http;
    opts = { protocol: u.protocol, hostname: bare(u.hostname), port: u.port, path: u.pathname + u.search, method, headers: h, lookup: netopts.lookup };
    if (insecure) opts.rejectUnauthorized = false; // শুধু যে ডাউনলোডে ব্যবহারকারী নিজে বলেছেন
  }
  const useAlt = ALT && !PROXY && !insecure && !netopts.getDns(); // প্রক্সি চালু থাকলে ব্যবহারকারীর প্রক্সিই চলবে
  const viaAlt = () => ALT(clean.href, { method, headers: h });
  let res;
  if (useAlt && altHosts.has(u.host)) res = await viaAlt(); // এই সাইট আগেই Node-এর সংযোগ আটকেছে
  else {
    res = await new Promise((resolve, reject) => {
      const req = lib.request(opts, resolve);
      req.on('error', reject);
      req.setTimeout(30000, () => req.destroy(new Error('সংযোগের সময় শেষ')));
      req.end();
    });
    if (useAlt && BLOCKED(res)) {
      let alt = null;
      try { alt = await viaAlt(); } catch (e) { /* বিকল্প পথও ব্যর্থ: আগের উত্তরই থাকবে */ }
      if (alt && !(BLOCKED(alt) && challenged(alt))) { res.resume(); res = alt; if (res.statusCode < 400) altHosts.add(u.host); }
      else if (alt) alt.resume();
    }
  }
  if ([301, 302, 303, 307, 308].includes(res.statusCode) && res.headers.location && left > 0) {
    res.resume();
    const next = new URL(res.headers.location, u);
    const nh = { ...headers };
    if (next.host !== u.host) delete nh.Authorization; // অন্য সাইটে পাসওয়ার্ড পাঠানো হবে না
    if (siteOf(next.host) !== siteOf(u.host)) delete nh.Cookie; // অন্য সাইটে লগইন কুকি নয় (ব্রাউজারও পাঠায় না)
    return open(next.href, { method, headers: nh, insecure }, left - 1);
  }
  res.finalUrl = u.href;
  return res;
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

// Windows (NTFS) ফাইলের মাঝখানে বা শেষে প্রথম লেখার আগে সামনের পুরো ফাঁকা অংশ শূন্য দিয়ে ভরে; বড় ফাইল কয়েক কানেকশনে
// নামালে তখন ডিস্ক আটকে থাকে আর গতি পড়ে যায়। ফাইলটা "sparse" চিহ্নিত করলে সেটা হয় না। না পারলে (FAT32 ইত্যাদি) আগের মতোই চলে।
function markSparse(file) {
  if (process.platform !== 'win32') return null;
  const exe = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'fsutil.exe');
  return new Promise((resolve) => {
    try { execFile(exe, ['sparse', 'setflag', file], { windowsHide: true, timeout: 5000 }, () => resolve()); } catch (e) { resolve(); }
  });
}

// Windows-এ yt-dlp.exe আসলে দুটো প্রক্রিয়া (চালু করার অংশ আর তার ভেতরের আসল প্রোগ্রাম, সাথে ffmpeg)। শুধু kill() করলে
// ভেতরেরটা চলতেই থাকে আর ডেটা নামাতে থাকে, তাই পুরো গাছটা বন্ধ করতে হয়।
function childPids(pid, depth = 0) {
  if (depth > 5) return [];
  let out = '';
  try { out = String(spawnSync('pgrep', ['-P', String(pid)], { timeout: 3000 }).stdout || ''); } catch (e) { /* pgrep নেই */ }
  return out.split(/\s+/).map(Number).filter((n) => n > 1).flatMap((n) => [...childPids(n, depth + 1), n]);
}

function killTree(proc) {
  if (!proc) return;
  if (process.platform === 'win32' && proc.pid) {
    const exe = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'taskkill.exe');
    try { spawnSync(exe, ['/pid', String(proc.pid), '/T', '/F'], { windowsHide: true, timeout: 5000 }); } catch (e) { /* নিচের kill() তো আছেই */ }
  } else if (proc.pid) { // Mac/Linux: ভেতরের প্রক্রিয়াগুলোও (yt-dlp-র চালানো ffmpeg)
    for (const pid of childPids(proc.pid)) try { process.kill(pid, 'SIGKILL'); } catch (e) { /* আগেই বন্ধ */ }
  }
  try { proc.kill(); } catch (e) { /* ignore */ }
}

class DownloadManager extends EventEmitter {
  constructor({ dataDir, defaultDir, maxActive = 3, maxSegments = 8, speedLimit = 0, ytdlpPath = 'yt-dlp', aria2Path = 'aria2c', ffmpegPath = null, jsRuntime = null, scheduler = null }) {
    super();
    this.dataDir = dataDir;
    this.stateFile = path.join(dataDir, 'downloads.json');
    this.settings = { defaultDir, maxActive, maxSegments, speedLimit, ytdlpPath, aria2Path, ffmpegPath, jsRuntime,
      scheduler: { enabled: false, start: '02:00', stop: '', days: DAYS.slice(), afterDone: 'none', ...(scheduler || {}) } };
    this.queueRunning = false; this._lastSchedKey = '';
    this._next = 0;
    this.items = new Map();
    this.ctl = new Map(); // id -> runtime control
    fs.mkdirSync(dataDir, { recursive: true });
    this.usageFile = path.join(dataDir, 'usage.json');
    this.usage = { day: dayKey(), dayBytes: 0, month: dayKey().slice(0, 7), monthBytes: 0, cap: 0 };
    try { Object.assign(this.usage, JSON.parse(fs.readFileSync(this.usageFile, 'utf8'))); } catch (e) { /* প্রথমবার */ }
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
        // অ্যাপ বা PC বন্ধের সময় চলছিল/লাইনে ছিল: চিহ্ন থাকে, resumeInterrupted() আবার চালায়
        if (it.status === 'downloading' || it.status === 'queued') { if (it.type !== 'live') it.autoResume = true; it.status = 'paused'; }
        if (it.status === 'waiting') it.retryAt = 0; // অপেক্ষার ডাউনলোড চালুর পর আবার দেখা হবে
        it.speed = 0;
        if (it.unzip && it.unzip.state === 'busy') it.unzip = { state: 'fail', error: 'অ্যাপ বন্ধ হওয়ায় ZIP পুরোটা খোলা হয়নি' };
        // অ্যাপ বন্ধ হওয়ার সময় চলতে থাকা লাইভ রেকর্ড: যতটুকু ধরা হয়েছিল সেটাই ফাইল
        if (it.type === 'live' && it.recording) this._salvageLive(it);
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
    this._saveUsage();
  }

  // ===== ডেটার হিসাব ও দৈনিক সীমা =====
  _saveUsage() { try { fs.writeFileSync(this.usageFile, JSON.stringify(this.usage)); this._usageDirty = false; } catch (e) { /* ignore */ } }
  _rollUsage() {
    const d = dayKey(), m = d.slice(0, 7), u = this.usage;
    if (u.day !== d) { u.day = d; u.dayBytes = 0; this._usageDirty = true; }
    if (u.month !== m) { u.month = m; u.monthBytes = 0; this._usageDirty = true; }
  }
  _count(n) {
    if (!(n > 0)) return;
    this._rollUsage(); this.usage.dayBytes += n; this.usage.monthBytes += n; this._usageDirty = true;
    if (this.capReached()) this._holdForCap();
  }
  capReached() { this._rollUsage(); return this.usage.cap > 0 && this.usage.dayBytes >= this.usage.cap; }
  getUsage() { this._rollUsage(); const u = this.usage; return { today: u.dayBytes, month: u.monthBytes, cap: u.cap, capReached: this.capReached() }; }
  setCap(mb) { this.usage.cap = Math.max(0, Math.round(+mb || 0)) * 1024 * 1024; this._saveUsage(); this._releaseCap(); return this.getUsage(); }
  _holdForCap() {
    for (const it of this.items.values()) {
      if (it.status !== 'downloading' && it.status !== 'queued') continue;
      const c = this.ctl.get(it.id); if (c && c.rec) { c.rec.stop(); continue; } // লাইভ রেকর্ড: যতটুকু হয়েছে সেভ
      if (c) this._abort(c);
      it.status = 'waiting'; it.wait = 'cap'; it.error = CAP_MSG; it.speed = 0; this._emit(it);
    }
  }
  _releaseCap() {
    if (this.capReached()) return;
    let n = 0;
    for (const it of this.items.values()) if (it.status === 'waiting' && it.wait === 'cap') { it.status = 'queued'; it.wait = null; it.error = null; this._emit(it); n++; }
    if (n) this._pump();
  }

  // ===== নেট চলে গেলে অপেক্ষা, ফিরলে নিজে চালু =====
  _netWait(it) {
    it.netTries = (it.netTries || 0) + 1;
    it.status = 'waiting'; it.wait = 'net'; it.error = NET_MSG; it.speed = 0;
    it.retryAt = Date.now() + Math.min(5 * 60000, 10000 * 2 ** Math.min(5, it.netTries - 1));
  }
  // সব অপেক্ষার ডাউনলোড এখনই একবার দেখা (নেট ফিরলে বা কম্পিউটার ঘুম থেকে উঠলে)
  retryNetNow() { for (const it of this.items.values()) if (it.status === 'waiting' && it.wait === 'net') it.retryAt = 0; this._checkNet(); }
  _checkNet() {
    const now = Date.now();
    for (const it of this.items.values()) {
      if (it.status !== 'waiting' || it.wait !== 'net' || it._probing || (it.retryAt || 0) > now) continue;
      it._probing = true;
      reachable(it.finalUrl || it.url).then((ok) => {
        it._probing = false;
        if (it.status !== 'waiting' || it.wait !== 'net') return;
        if (ok) { it.status = 'queued'; it.wait = null; it.error = null; this._emit(it); this._pump(); }
        else it.retryAt = Date.now() + Math.min(5 * 60000, 10000 * 2 ** Math.min(5, it.netTries || 1));
      });
    }
  }

  list() { return [...this.items.values()].sort((a, b) => b.createdAt - a.createdAt).map((i) => this._view(i)); }

  _view(i) {
    const done = i.segments ? i.segments.reduce((s, g) => s + g.downloaded, 0) : i.downloaded || 0;
    const own = i.type !== 'file'; // ভিডিও, টরেন্ট, ZIP-এর ফাইল আর লাইভ নিজের হিসাব নিজে রাখে
    return { id: i.id, url: i.url, filename: i.filename, dir: i.dir, size: i.size, type: i.type, status: i.status, error: i.error,
      downloaded: own ? i.downloaded || 0 : done, percent: own ? i.percent || 0 : (i.size > 0 ? Math.min(100, (done / i.size) * 100) : 0),
      speed: i.speed || 0, eta: (i.speed > 0 && i.size > 0) ? Math.max(0, (i.size - (own ? i.downloaded || 0 : done)) / i.speed) : 0, format: i.format || null, scheduledAt: i.scheduledAt || null, createdAt: i.createdAt, resumable: i.resumable,
      inQueue: !!i.inQueue, scan: i.scan || null, unzip: i.unzip || null, finishedAt: i.finishedAt || null, wait: i.status === 'waiting' ? i.wait || null : null, subs: !!i.subs,
      conns: i.status !== 'downloading' ? 0 : i.segments ? i.segments.filter((g) => g.end >= 0 && g.downloaded < g.end - g.start + 1).length : i.conns || 0,
      secs: i.secs || 0, check: i.check || null, seeds: i.status === 'downloading' ? i.seeds || 0 : 0,
      limit: i.limit || 0, note: i.note || '', category: i.category || '', maxSeg: i.maxSeg || 0,
      segInfo: !own && i.segments && i.segments.length <= 64 ? i.segments.map((g) => { const len = g.end >= 0 ? g.end - g.start + 1 : 0; return { d: g.downloaded, len, spd: i.status === 'downloading' ? g.spd || 0 : 0, done: len > 0 && g.downloaded >= len }; }) : null,
      segs: !own && i.segments && i.size > 0 ? i.segments.map((g) => [g.start / i.size, (g.end - g.start + 1) / i.size, Math.min(1, g.downloaded / (g.end - g.start + 1))]) : null };
  }

  // মুছে ফেলা ডাউনলোডের পেছনের কাজ পরে শেষ হলেও তাকে আর তালিকায় ফেরত পাঠানো হয় না
  _emit(i) { if (this.items.get(i.id) !== i) return; this.emit('update', this._view(i)); this._saveSoon(); }

  async add({ url, filename, dir, headers = {}, video = false, scheduledAt = null, referrer, cookie, format, user, pass, queue = false, subs = false, note = '', category = '', maxSegments = 0, limit = 0, paused = false, hash = '', record = false, zipEntry = null, subLangs: wantSubs = null, audioLang = '', cut = null, headerText = '', insecure = false }) {
    url = (url || '').trim();
    if (!url) throw new Error('লিংক দিন');
    const isFtp = !zipEntry && links.isFtp(url);
    if (isFtp) video = false;
    const paper = !zipEntry && !video ? links.arxiv(url) : null;
    if (paper) { url = paper.url; if (!filename) filename = await this._paperName(paper); }
    const isTor = !zipEntry && !video && !isFtp && torrent.isTorrent(url);
    if (!(isTor && path.isAbsolute(url) && fs.existsSync(url))) new URL(url); // validate (টরেন্ট ফাইল কম্পিউটার থেকেও দেওয়া যায়)
    const expect = cleanHash(hash);
    if (String(hash || '').trim() && !expect) throw new Error('হ্যাশটা ঠিক নয় (MD5, SHA-1, SHA-256 বা SHA-512 দিন)');
    const id = crypto.randomBytes(5).toString('hex');
    const h = { ...headers, ...netopts.parseHeaders(headerText) };
    if (referrer) h.Referer = referrer;
    if (cookie) h.Cookie = cookie;
    if (user && !isFtp) h.Authorization = basic(user, pass);
    const type = zipEntry ? 'zip' : isTor ? 'torrent' : isFtp ? 'ftp' : record ? 'live' : video ? 'video' : 'file';
    if (isTor && !filename) filename = torrent.magnetName(url) || (/^magnet:/i.test(url) ? '' : path.basename(url.split(/[?#]/)[0]).replace(/\.torrent$/i, ''));
    if (zipEntry) filename = this._freeName(dir || this.settings.defaultDir, sanitize(filename || String(zipEntry.name).split('/').pop()) || 'file');
    // নিজের দেওয়া নামের ফাইল আগে থেকে থাকলে (বা তালিকার অন্য ডাউনলোড নামটা নিয়ে রাখলে) নতুন নাম, যাতে কিছু মুছে না যায়
    else if (type === 'file' && sanitize(filename || '')) filename = this._freeName(dir || this.settings.defaultDir, sanitize(filename));
    const it = { id, url, type, dir: dir || this.settings.defaultDir, headers: h, status: 'queued', createdAt: Date.now(),
      filename: filename ? sanitize(filename) : '', format: format || null, size: 0, segments: null, speed: 0, scheduledAt: scheduledAt || null, subs: !!(video && subs),
      note: String(note || '').trim().slice(0, 500), category: String(category || '').trim().slice(0, 30), // "নতুন ডাউনলোড" জানালার বিবরণ ও নিজের ক্যাটাগরি
      maxSeg: Math.max(0, Math.min(16, Math.round(+maxSegments || 0))), limit: Math.max(0, Math.round(+limit || 0)) * 1024 };
    if (expect) it.expect = expect;
    if (insecure) it.insecure = true;
    if (isFtp) { // aria2 নিজে নামায়; একই নামের ফাইল থাকলে নতুন নাম, যাতে পুরনোটার ওপর না পড়ে
      let base = ''; try { base = decodeURIComponent(path.posix.basename(new URL(url).pathname)); } catch (e) { /* নাম নেই */ }
      it.filename = this._freeName(it.dir, sanitize(it.filename || base) || 'file');
      it.tfiles = [it.filename];
      if (user) it.ftp = { user: String(user), pass: String(pass || '') };
    }
    if (video) { // বাছাই করা সাবটাইটেল, অডিওর ভাষা আর শুধু একটা অংশ
      const langs = (Array.isArray(wantSubs) ? wantSubs : []).filter((l) => LANG_CODE.test(l)).slice(0, 10);
      if (langs.length) { it.subLangs = langs; it.subs = true; }
      if (LANG_CODE.test(audioLang || '')) it.alang = audioLang;
      if (cut) {
        const a = Math.floor(+cut.from), b = Math.floor(+cut.to);
        if (!(a >= 0 && b > a)) throw new Error('অংশের সময় ঠিক নয় (শেষ সময় শুরুর পরে হতে হবে)');
        it.cut = [a, b];
      }
    }
    if (zipEntry) { const z = zipEntry; it.zip = { name: String(z.name), method: +z.method, crc: +z.crc >>> 0, csize: +z.csize, usize: +z.usize, offset: +z.offset }; it.size = it.zip.csize; it.resumable = true; } // শুধু এই ডাউনলোডের কানেকশন (0 = ডিফল্ট) ও স্পিড সীমা (KB/s)
    fs.mkdirSync(it.dir, { recursive: true });
    this.items.set(id, it);
    if (scheduledAt && scheduledAt > Date.now()) it.status = 'scheduled';
    else if (queue) { it.status = 'scheduled'; it.scheduledAt = null; it.inQueue = true; } // কিউতে: শিডিউলার বা "কিউ চালু" চাপলে শুরু হবে
    else if (paused) it.status = 'paused'; // "সাথে সাথে শুরু করুন" টিক না থাকলে: তালিকায় যোগ হয়, পরে চালু করা যায়
    this._emit(it);
    this._pump();
    return this._view(it);
  }

  // arXiv পেপারের নামে ফাইলের নাম; পাতা না পেলে আইডি দিয়ে
  async _paperName(paper) {
    let title = '';
    try {
      const res = await open(paper.abs, {});
      if (res.statusCode === 200) {
        title = await new Promise((resolve) => {
          let html = '';
          const t = setTimeout(() => { res.destroy(); resolve(links.arxivTitle(html)); }, 8000);
          const end = () => { clearTimeout(t); resolve(links.arxivTitle(html)); };
          res.on('data', (d) => { html += d; if (html.length > 300000 || links.arxivTitle(html)) { res.destroy(); end(); } });
          res.on('end', end); res.on('error', end);
        });
      } else res.resume();
    } catch (e) { /* নাম ছাড়াই চলবে */ }
    return (sanitize(title) || 'arXiv ' + paper.id.replace('/', '_')) + '.pdf';
  }

  // একই ZIP থেকে একই নামের দুটো ফাইল একসাথে যোগ হলেও যেন একটার ওপর আরেকটা না লেখে
  _freeName(dir, name, self = null) {
    // শেষ হয়ে যাওয়া ডাউনলোডের ফাইল ডিস্কে থাকলেই ধরা হয়; মুছে ফেলে থাকলে নামটা আবার ব্যবহার করা যায়
    const taken = new Set([...this.items.values()].filter((i) => i !== self && i.status !== 'done' && i.dir === dir).map((i) => String(i.filename).toLowerCase()));
    const ext = path.extname(name), base = path.basename(name, ext);
    let n = uniquePath(dir, name);
    for (let i = 1; taken.has(n.toLowerCase()); i++) n = uniquePath(dir, `${base} (${i})${ext}`);
    return n;
  }

  // এই একটা ডাউনলোডের স্পিড সীমা (KB/s, 0 = সীমাহীন)
  setItemLimit(id, kbps) {
    const it = this.items.get(id); if (!it) return;
    it.limit = Math.max(0, Math.round(+kbps || 0)) * 1024; it._next = 0; this._emit(it);
  }

  // চলার মাঝে header বদলানো: কানেকশন নতুন header দিয়ে আবার খোলে, নামানো অংশ থাকে
  updateHeaders(id, text) {
    const it = this.items.get(id); if (!it) throw new Error('পাওয়া যায়নি');
    const c = this.ctl.get(id); if (c) this._abort(c);
    it.headers = netopts.parseHeaders(text); it.finalUrl = null; it.error = null;
    if (['downloading', 'queued', 'error', 'waiting'].includes(it.status)) it.status = 'queued';
    this._emit(it); setTimeout(() => this._pump(), 50);
    return this._view(it);
  }
  headersOf(id) { const it = this.items.get(id); return it ? netopts.headerText(it.headers) : ''; }

  // প্রক্সি বা DNS বদলালে চলতে থাকা ডাউনলোড নতুন পথে আবার জোড়া লাগে
  restartActive() {
    let n = 0;
    for (const it of this.items.values()) {
      const c = this.ctl.get(it.id);
      if (!c || it.status !== 'downloading' || it.type === 'live' || (it.type === 'file' && !it.resumable)) continue;
      this._abort(c); it.status = 'queued'; n++; this._emit(it);
    }
    if (n) setTimeout(() => this._pump(), 100);
    return n;
  }

  // একই লিংক আগে থেকে তালিকায় আছে কিনা (IDM-এর ডুপ্লিকেট সতর্কতা)
  findByUrl(url) {
    url = (url || '').trim();
    for (const i of this.items.values()) if (i.url === url) return this._view(i);
    return null;
  }

  // লিংকের মেয়াদ শেষ হলে নতুন লিংক বসানো (IDM-এর "Refresh download address"); আগের নামানো অংশ থাকে
  updateUrl(id, url) {
    const it = this.items.get(id); if (!it) throw new Error('পাওয়া যায়নি');
    url = (url || '').trim(); new URL(url);
    const c = this.ctl.get(id); if (c) this._abort(c);
    it.url = url; it.finalUrl = null; it.recheck = !!it.segments; it.error = null;
    if (['downloading', 'queued', 'error', 'waiting'].includes(it.status)) it.status = 'queued'; else if (it.status !== 'done') it.status = 'paused';
    this._emit(it); setTimeout(() => this._pump(), 50);
    return this._view(it);
  }

  async probeUrl(url, headers = {}) {
    const paper = links.arxiv(url);
    const p = await this._probe({ url: paper ? paper.url : url, headers });
    if (paper) p.name = await this._paperName(paper);
    return { name: p.name, size: p.size, resumable: p.resumable, ct: p.ct };
  }

  // "নতুন ডাউনলোড" জানালার স্পিড মিটার: লিংকের শুরুর অল্প অংশ (সর্বোচ্চ ১ MB বা ২.৫ সেকেন্ড) এনে গতি মাপা।
  // নামানো অংশ রাখা হয় না, তবে ডেটার হিসাবে ধরা হয়; দৈনিক সীমা থাকলে সীমার ভেতরেই থাকে।
  measureSpeed(url, headers = {}, onSample = () => {}, { maxBytes = 1024 * 1024, ms = 2500 } = {}) {
    let res = null, timer = null, done = null, got = 0, from = 0, last = 0;
    if (this.usage.cap > 0) maxBytes = Math.min(maxBytes, Math.floor((this.usage.cap - this.usage.dayBytes) / 10));
    const rate = () => (from ? Math.round(got * 1000 / Math.max(50, Date.now() - from)) : 0);
    const promise = new Promise((resolve) => {
      done = () => { if (!done) return; done = null; clearTimeout(timer); const bps = rate(); if (res) res.destroy(); resolve({ bps, bytes: got }); };
      if (this.capReached() || maxBytes < 1024) return done();
      timer = setTimeout(() => done && done(), ms + 4000);
      open(url, { headers: { ...headers, Range: `bytes=0-${maxBytes - 1}` } }).then((r) => {
        res = r;
        if (!done || r.statusCode >= 400) { r.destroy(); return done && done(); }
        from = last = Date.now();
        clearTimeout(timer); timer = setTimeout(() => done && done(), ms);
        r.on('data', (b) => { if (!done) return; got += b.length; this._count(b.length); const now = Date.now(); if (now - last > 120) { last = now; onSample(rate()); } if (got >= maxBytes) done(); });
        r.on('end', () => done && done()); r.on('error', () => done && done()); r.on('close', () => done && done());
      }).catch(() => done && done());
    });
    return { promise, stop: () => done && done() };
  }

  // অন্য যন্ত্র থেকে নেওয়া ফাইল (পাঠান / নিন): তালিকায় সম্পন্ন হিসেবে
  addReceived(file, size) {
    const id = crypto.randomBytes(5).toString('hex');
    const it = { id, url: '', type: 'file', dir: path.dirname(file), filename: path.basename(file), headers: {}, status: 'done', createdAt: Date.now(), finishedAt: Date.now(),
      format: null, size, downloaded: size, segments: null, speed: 0, scheduledAt: null, resumable: false, note: '', category: '', maxSeg: 0, limit: 0 };
    this.items.set(id, it);
    this._emit(it);
    return this._view(it);
  }

  redownload(id) {
    const it = this.items.get(id); if (!it || !it.url) return; // লিংক ছাড়া ফাইল (নেওয়া): মুছে ফেলা যাবে না
    const c = this.ctl.get(id); if (c) this._abort(c);
    if (it.type === 'torrent' || it.type === 'ftp') torrent.removeFiles(it.dir, it.tfiles);
    it.check = null; it.secs = 0;
    if (it.filename && (it.type === 'file' || it.type === 'zip')) for (const p of [path.join(it.dir, it.filename), path.join(it.dir, it.filename + '.sdm')]) { try { fs.unlinkSync(p); } catch (e) { /* ignore */ } }
    it.segments = null; it.downloaded = 0; it.percent = 0; it.speed = 0; it.error = null; it.status = 'queued';
    this._emit(it); this._pump();
  }

  // yt-dlp-র সাধারণ আর্গুমেন্ট ও এনভায়রনমেন্ট: YouTube-এর জন্য JS runtime (Electron-কেই node হিসেবে ব্যবহার) + ffmpeg
  _ytBase() {
    const a = [];
    const env = { ...process.env, PYTHONUTF8: '1', PYTHONIOENCODING: 'utf-8' };
    if (this.settings.jsRuntime) { a.push('--js-runtimes', 'node:' + this.settings.jsRuntime, '--remote-components', 'ejs:github'); env.ELECTRON_RUN_AS_NODE = '1'; }
    if (this.settings.ffmpegPath) a.push('--ffmpeg-location', this.settings.ffmpegPath);
    if (PROXY) a.push('--proxy', `http://${PROXY.user ? encodeURIComponent(PROXY.user) + ':' + encodeURIComponent(PROXY.pass) + '@' : ''}${PROXY.host}:${PROXY.port}`);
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
      const timer = setTimeout(() => { killTree(proc); reject(new Error('সময় শেষ, আবার চেষ্টা করুন')); }, 60000);
      proc.on('error', () => { clearTimeout(timer); reject(new Error('yt-dlp পাওয়া যায়নি (bin ফোল্ডারে yt-dlp.exe দিন)')); });
      proc.stdout.on('data', (d) => (out += d)); proc.stderr.on('data', (d) => (err += d));
      proc.on('close', async (code) => {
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
          if (this.settings.ffmpegPath) options.push({ label: 'গান', ext: 'MP3', format: 'mp3' });
          if (options.length === (this.settings.ffmpegPath ? 2 : 1)) options.unshift({ label: 'সেরা', ext: 'MP4', format: this._ytFormat(0) });
          const isLive = !!j.is_live || (live.isM3u8(url) && await live.isLivePlaylist(open, url).catch(() => false));
          resolve({ live: isLive, title: j.title, thumbnail: j.thumbnail, duration: j.duration, uploader: j.uploader, options, subs: subLangs(j), audioTracks: audioTracks(j), subTracks: subTracks(j) });
        } catch (e) { reject(new Error('ভিডিওর তথ্য পড়া যায়নি')); }
      });
    });
  }

  // প্লেলিস্ট বা চ্যানেলের ভিডিও তালিকা (প্রতিটা ভিডিও খোলে না, তাই দ্রুত)
  playlistInfo(url, max = 300) {
    return new Promise((resolve, reject) => {
      let proc, out = '', err = '';
      const yb = this._ytBase();
      try { proc = spawn(this.settings.ytdlpPath, ['-J', '--flat-playlist', '--yes-playlist', '--no-warnings', '-I', '1:' + max, ...yb.args, url], { windowsHide: true, env: yb.env }); } catch (e) { return reject(new Error('yt-dlp চালু করা যায়নি')); }
      const timer = setTimeout(() => { killTree(proc); reject(new Error('সময় শেষ, আবার চেষ্টা করুন')); }, 120000);
      proc.on('error', () => { clearTimeout(timer); reject(new Error('yt-dlp পাওয়া যায়নি (bin ফোল্ডারে yt-dlp.exe দিন)')); });
      proc.stdout.on('data', (d) => (out += d)); proc.stderr.on('data', (d) => (err += d));
      proc.on('close', (code) => {
        clearTimeout(timer);
        if (code !== 0) return reject(new Error((err.split('\n').filter((l) => /ERROR/.test(l)).pop() || 'প্লেলিস্ট পড়া যায়নি').replace(/^ERROR:\s*/, '')));
        try { resolve(parsePlaylist(JSON.parse(out), max)); } catch (e) { reject(new Error('প্লেলিস্ট পড়া যায়নি')); }
      });
    });
  }

  _checkSchedule(now = new Date()) {
    const t = now.getTime();
    for (const it of this.items.values()) {
      if (it.status === 'scheduled' && it.scheduledAt && it.scheduledAt <= t) { it.status = 'queued'; it.scheduledAt = null; this._emit(it); }
    }
    // দৈনিক কিউ শিডিউলার: নির্দিষ্ট দিনে শুরুর সময়ে কিউ চালু, থামার সময়ে বিরতি
    const sc = this.settings.scheduler;
    if (sc && sc.enabled && (sc.days || DAYS).includes(now.getDay())) {
      const hm = String(now.getHours()).padStart(2, '0') + ':' + String(now.getMinutes()).padStart(2, '0');
      const key = now.toDateString() + ' ' + hm;
      if (key !== this._lastSchedKey) {
        if (hm === sc.start) { this._lastSchedKey = key; this.startQueue(); }
        else if (sc.stop && hm === sc.stop) { this._lastSchedKey = key; this.stopQueue(); }
      }
    }
    this._releaseCap(); // নতুন দিন শুরু হলে বা সীমা বাড়ালে
    this._checkNet();
    if (this._usageDirty) this._saveUsage();
    this._pump();
  }

  queueCount() { return [...this.items.values()].filter((i) => i.inQueue && i.status !== 'done').length; }
  // প্লেলিস্টের সব ভিডিও একসাথে যোগ
  async addMany(list, common = {}) {
    let n = 0; const errs = [];
    for (const l of (list || []).slice(0, 5000)) { try { await this.add({ ...common, url: l.url, filename: l.filename || '' }); n++; } catch (err) { errs.push(l.url + ': ' + err.message); } }
    return { ok: true, n, errs };
  }

  startQueue() {
    let n = 0;
    for (const it of this.items.values()) if (it.inQueue && ['scheduled', 'paused', 'error'].includes(it.status) && !it.scheduledAt) { it.status = 'queued'; it.error = null; this._emit(it); n++; }
    if (this.capReached()) this._holdForCap();
    this.queueRunning = n > 0 || this._queueBusy();
    this._pump();
    return n;
  }

  stopQueue() {
    this.queueRunning = false;
    for (const it of this.items.values()) {
      if (!it.inQueue || !BUSY.includes(it.status)) continue;
      const c = this.ctl.get(it.id); if (c && c.rec) { c.rec.stop(); continue; }
      if (c) this._abort(c);
      it.status = 'scheduled'; it.wait = null; it.error = null; it.speed = 0; this._emit(it);
    }
  }

  setQueue(id, on) {
    const it = this.items.get(id); if (!it || it.status === 'done') return;
    it.inQueue = !!on;
    if (on && ['paused', 'error'].includes(it.status)) { it.status = 'scheduled'; it.scheduledAt = null; }
    else if (!on && it.status === 'scheduled' && !it.scheduledAt) it.status = 'paused';
    this._emit(it);
  }

  _queueBusy() { return [...this.items.values()].some((i) => i.inQueue && BUSY.includes(i.status)); }

  // সব কাজ শেষ হলে: কিউ শেষ হলে 'queueDone', আর কোনো ডাউনলোড চলমান/অপেক্ষায় না থাকলে 'idle'
  _afterFinish(it) {
    if (this.queueRunning && !this._queueBusy()) { this.queueRunning = false; this.emit('queueDone'); }
    if (![...this.items.values()].some((i) => BUSY.includes(i.status))) this.emit('idle', it); // নেটের অপেক্ষায় থাকলে কম্পিউটার বন্ধ হবে না
  }

  _activeCount() { return [...this.items.values()].filter((i) => i.status === 'downloading').length; }

  // PC রিস্টার্ট বা অ্যাপ বন্ধে থেমে যাওয়া ডাউনলোড আবার চালু (নিজে "বিরতি" দেওয়াগুলো নয়)
  resumeInterrupted() {
    let n = 0;
    for (const it of this.items.values()) {
      if (!it.autoResume) continue;
      delete it.autoResume;
      if (it.status === 'paused') { it.status = 'queued'; it.error = null; n++; this._emit(it); }
    }
    this._saveSoon();
    if (n) this._pump();
    return n;
  }

  _pump() {
    if (this.stopped) return; // বন্ধ হওয়ার সময় নতুন কিছু শুরু নয়
    if (this.capReached()) { if ([...this.items.values()].some((i) => i.status === 'queued')) this._holdForCap(); return; }
    for (const it of this.items.values()) {
      if (this._activeCount() >= this.settings.maxActive) break;
      if (it.status === 'queued' && !this.ctl.has(it.id)) this._start(it);
    }
  }

  pause(id) {
    const it = this.items.get(id); if (!it) return;
    if (it.status === 'queued' || it.status === 'scheduled' || it.status === 'waiting') { it.status = 'paused'; it.wait = null; it.error = null; this._emit(it); return; }
    if (it.status !== 'downloading') return;
    const c = this.ctl.get(id);
    // লাইভ রেকর্ডে "বিরতি" মানে রেকর্ড থামিয়ে ফাইল সেভ করা (পরে আবার শুরু করলে মাঝের অংশ আর পাওয়া যায় না)
    if (it.type === 'live' && c) { c.finish = true; if (c.rec) c.rec.stop(); else if (!it.secs) { it.status = 'paused'; this._abort(c); this._emit(it); } return; }
    it.status = 'paused'; it.speed = 0;
    if (c) this._abort(c);
    this._emit(it);
  }

  resume(id) {
    const it = this.items.get(id); if (!it) return;
    if (['paused', 'error', 'scheduled', 'waiting'].includes(it.status)) { it.status = 'queued'; it.error = null; it.wait = null; it.netTries = 0; it.scheduledAt = null; this._emit(it); this._pump(); }
  }

  remove(id, deleteFile = false) {
    const it = this.items.get(id);
    if (!it) { this.emit('removed', id); return; } // পর্দায় থেকে যাওয়া পুরনো সারিও সরে যায়
    const c = this.ctl.get(id);
    if (c) this._abort(c);
    this.items.delete(id); this.ctl.delete(id);
    if (deleteFile) {
      // চলতে থাকা ডাউনলোডের ফাইল তখনও খোলা থাকে (বিশেষ করে Windows-এ), তাই কাজ থামার পরে মোছা
      if (c && c.finished) {
        let wiped = false; const once = () => { if (wiped) return; wiped = true; clearTimeout(t); this._deleteFiles(it); };
        const t = setTimeout(once, 5000); c.finished.then(once);
      } else this._deleteFiles(it);
    }
    this.emit('removed', id); this.saveNow();
  }

  _deleteFiles(it, tries = 0) {
    if (it.type === 'torrent' || it.type === 'ftp') return torrent.removeFiles(it.dir, it.tfiles);
    const paths = it.filename ? [path.join(it.dir, it.filename), path.join(it.dir, it.filename + '.sdm')] : [];
    if (it.type === 'zip' && it.filename) paths.push(path.join(it.dir, it.filename + '.part'));
    // yt-dlp-র অর্ধেক নামা টুকরো (.part, .ytdl, .f137.mp4); একই নামের অন্য ডাউনলোড থাকলে হাত দেওয়া হয় না
    if (it.type === 'video' && it.vstem && ![...this.items.values()].some((o) => o.vstem === it.vstem && o.dir === it.dir)) {
      try {
        for (const n of fs.readdirSync(it.dir)) {
          if (n.startsWith(it.vstem + '.') && /^\.(f[\w-]+\.|temp\.)\w+|\.(part|ytdl)$|\.part-Frag\d+/.test(n.slice(it.vstem.length))) paths.push(path.join(it.dir, n));
        }
      } catch (e) { /* ফোল্ডার নেই */ }
    }
    let busy = false;
    for (const p of paths) try { fs.unlinkSync(p); } catch (e) { if (e.code !== 'ENOENT') busy = true; }
    if (busy && tries < 5) setTimeout(() => this._deleteFiles(it, tries + 1), 700);
  }

  _abort(c) {
    c.aborted = true;
    for (const r of c.reqs) { try { r.destroy(); } catch (e) { /* ignore */ } }
    killTree(c.proc);
    if (c.rec) { try { c.rec.proc.kill('SIGKILL'); } catch (e) { /* ignore */ } }
  }

  async _start(it) {
    const c = { aborted: false, reqs: new Set(), live: new Map(), past: [], bytesTick: 0, fd: null, proc: null };
    this.ctl.set(it.id, c);
    let finished; c.finished = new Promise((r) => (finished = r));
    it.status = 'downloading'; it.error = null; it.unzip = null; this._emit(it);
    try {
      // ব্রাউজার থেকে সরাসরি আসা লাইভ .m3u8: সাধারণ ভিডিওর বদলে রেকর্ড
      if (it.type === 'video' && this.settings.ffmpegPath && live.isM3u8(it.url) && await live.isLivePlaylist(open, it.url, it.headers).catch(() => false)) it.type = 'live';
      if (c.aborted) return;
      if (it.type === 'video') await this._runVideo(it, c);
      else if (it.type === 'torrent' || it.type === 'ftp') await this._runTorrent(it, c);
      else if (it.type === 'zip') await this._runZip(it, c);
      else if (it.type === 'live') await this._runLive(it, c);
      else await this._runFile(it, c);
      if (!c.aborted) { it.status = 'done'; it.speed = 0; it.percent = 100; it.finishedAt = Date.now(); it.netTries = 0; it.wait = null; }
    } catch (e) {
      if (!c.aborted) {
        const msg = e.message || String(e);
        if (isNetErr(msg)) this._netWait(it); else { it.status = 'error'; it.error = msg; it.speed = 0; }
      }
    } finally {
      if (c.fd) { try { await c.fd.close(); } catch (e) { /* ignore */ } }
      finished();
      this.ctl.delete(it.id);
      this._emit(it); this.saveNow();
      if (it.status === 'done' && !c.aborted && it.expect) { try { await this.verify(it.id, it.expect); } catch (e) { /* ফোল্ডার হলে যাচাই হয় না */ } }
      if (it.status === 'done' && !c.aborted && it.type === 'file') { try { await this._pairPieces(it); } catch (e) { /* ignore */ } }
      if (it.status === 'done' && !c.aborted) this.emit('completed', this._view(it), path.join(it.dir, it.filename || ''));
      this._pump();
      if (!c.aborted) this._afterFinish(it);
    }
  }

  async _probe(it) {
    // Range: 0-0 দিয়ে সাইজ ও resume সাপোর্ট জানা
    const res = await open(it.url, { headers: { ...it.headers, Range: 'bytes=0-0' }, insecure: it.insecure });
    if (res.statusCode >= 400) {
      res.resume();
      if (challenged(res)) throw new Error('সাইটটা ব্রাউজার যাচাই (Cloudflare) চাইছে, তাই SmartDM সরাসরি নামাতে পারল না');
      if (res.statusCode === 401 || res.statusCode === 403) throw new Error(`সাইট লগইন বা অনুমতি চাইছে (HTTP ${res.statusCode}); ব্রাউজারের ডাউনলোড বোতাম থেকে আবার চেষ্টা করুন`);
      throw new Error(`সার্ভার ত্রুটি: HTTP ${res.statusCode}`);
    }
    let size = 0, resumable = false;
    if (res.statusCode === 206) {
      const m = /\/(\d+)$/.exec(res.headers['content-range'] || '');
      if (m) { size = +m[1]; resumable = true; }
    } else {
      size = +res.headers['content-length'] || 0;
      resumable = /bytes/i.test(res.headers['accept-ranges'] || '') && size > 0;
    }
    const name = nameFromHeaders(res, res.finalUrl);
    const finalUrl = res.finalUrl, ct = String(res.headers['content-type'] || '');
    const modified = Date.parse(res.headers['last-modified'] || '') || 0;
    res.destroy();
    return { size, resumable, name, finalUrl, ct, modified };
  }

  async _runFile(it, c) {
    if (it.segments && it.recheck) { // নতুন লিংক বসানো হয়েছে: একই ফাইল কিনা সাইজ মিলিয়ে দেখা
      const p = await this._probe(it);
      if (c.aborted) return;
      if (it.size > 0 && p.size !== it.size) throw new Error(`নতুন লিংকের ফাইল সাইজ (${p.size}) আগের (${it.size}) সাথে মেলে না`);
      it.finalUrl = p.finalUrl; it.resumable = p.resumable; it.recheck = false;
    }
    if (!it.segments) {
      const p = await this._probe(it);
      if (c.aborted) return;
      it.size = p.size; it.resumable = p.resumable; it.finalUrl = p.finalUrl; it.modified = p.modified || 0;
      if (!it.filename) it.filename = this._freeName(it.dir, p.name, it);
      const n = p.resumable ? Math.max(1, Math.min(it.maxSeg || this.settings.maxSegments, Math.floor(p.size / MIN_SEG))) : 1;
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
    if (!exists && it.size > 0) {
      if (it.segments.length > 1) await markSparse(tmp);
      await c.fd.truncate(it.size);
    }
    // প্রতিটা কানেকশন নিজের অংশ শেষ করে সবচেয়ে বড় বাকি অংশ অর্ধেক ভাগ করে নেয় (IDM-এর ডায়নামিক সেগমেন্টেশন)
    const launch = (seg) => this._runSegment(it, c, seg).then(() => { if (c.aborted) return; const ns = this._split(it); if (ns) return launch(ns); });
    const results = await Promise.allSettled(it.segments.slice().map(launch));
    if (c.aborted) return;
    const bad = results.find((r) => r.status === 'rejected');
    if (bad) throw bad.reason;
    await c.fd.close(); c.fd = null;
    fs.renameSync(tmp, final);
    if (this.settings.keepDate && it.modified > 0) { try { fs.utimesSync(final, new Date(), new Date(it.modified)); } catch (e) { /* তারিখ না বসলেও ফাইল ঠিক আছে */ } }
  }

  _split(it) {
    if (!it.resumable || !(it.size > 0)) return null;
    const left = (g) => g.end - g.start + 1 - g.downloaded;
    const live = it.segments.filter((g) => left(g) > 0);
    if (live.length >= (it.maxSeg || this.settings.maxSegments)) return null;
    let big = null;
    for (const g of live) if (!big || left(g) > left(big)) big = g;
    if (!big || left(big) < SPLIT_MIN) return null;
    const cur = big.start + big.downloaded;
    const mid = cur + Math.floor(left(big) / 2);
    const ns = { start: mid, end: big.end, downloaded: 0 };
    big.end = mid - 1;
    it.segments.push(ns);
    this._saveSoon();
    return ns;
  }

  // যে কানেকশন থেমে গেছে বা বাকিগুলোর তুলনায় অনেক ধীর, সেটা কেটে একই জায়গা থেকে নতুন কানেকশন খোলা (IDM-এর মতো)।
  // সব কানেকশন সমান ধীর হলে (লাইনই ধীর) কিছু করা হয় না। স্পিড সীমা থাকলেও না।
  _dropSlow(it, c, now = Date.now()) {
    const every = this.settings.slowCheckMs || 8000;
    if (!c.checkedAt) { c.checkedAt = now; return 0; }
    const span = now - c.checkedAt;
    if (span < every) return 0;
    c.checkedAt = now;
    const seen = [];
    for (const [seg, l] of c.live) {
      if (now - l.since >= span) seen.push({ seg, l, rate: (seg.downloaded - l.mark) / span }); // পুরো সময় ধরে চলছে এমনগুলোই
      l.mark = seg.downloaded;
    }
    if (this.settings.speedLimit || it.limit) return 0;
    const rates = seen.map((x) => x.rate).sort((a, b) => a - b);
    // তুলনার মাপ: এখনকার আর সদ্য শেষ হওয়া কানেকশনগুলোর মাঝারি গতি
    const all = rates.filter((r) => r > 0).concat(c.past).sort((a, b) => a - b);
    if (all.length >= 3) c.typical = all[Math.floor(all.length / 2)];
    if (!c.typical) return 0;
    let n = 0;
    for (const { seg, l, rate } of seen) {
      const left = seg.end - seg.start + 1 - seg.downloaded;
      if (rate >= c.typical / 4 || left < 256 * 1024 || (seg._drops || 0) >= 4) continue;
      seg._drops = (seg._drops || 0) + 1; n++;
      c.live.delete(seg); l.res.destroy(); // _runSegment বাকি অংশটা আবার চায়
    }
    return n;
  }

  async _runSegment(it, c, seg) {
    const total = () => (seg.end >= 0 ? seg.end - seg.start + 1 : Infinity); // ভাগ হলে seg.end কমে যায়, তাই প্রতিবার নতুন করে হিসাব
    let fails = 0;
    while (!c.aborted && seg.downloaded < total()) {
      try {
        // সার্ভার মাঝখান থেকে দিতে না পারলে আবার শুরু থেকেই আসবে; আগের অংশের পরে জুড়লে ফাইল নষ্ট হয়
        if (!it.resumable && seg.downloaded > 0) { seg.downloaded = 0; await c.fd.truncate(seg.end >= 0 ? it.size : 0); }
        const pos0 = seg.start + seg.downloaded;
        const headers = { ...it.headers };
        if (it.resumable) headers.Range = `bytes=${pos0}-${seg.end >= 0 ? seg.end : ''}`;
        const res = await open(it.finalUrl || it.url, { headers, insecure: it.insecure });
        c.reqs.add(res);
        if (res.statusCode >= 400) {
          res.resume();
          // রিডাইরেক্টে পাওয়া ঠিকানার মেয়াদ শেষ হতে পারে: আসল লিংক থেকে নতুন ঠিকানা নেওয়া
          if ([401, 403, 404, 410].includes(res.statusCode) && it.finalUrl && it.finalUrl !== it.url) it.finalUrl = null;
          throw new Error(`HTTP ${res.statusCode}`);
        }
        if (it.resumable && res.statusCode !== 206) { res.resume(); throw new Error('সার্ভার resume সাপোর্ট করছে না'); }
        const whole = it.resumable && /\/(\d+)$/.exec(res.headers['content-range'] || '');
        if (whole && it.size > 0 && +whole[1] !== it.size) { res.destroy(); throw new Error('সার্ভারের ফাইল বদলে গেছে, "আবার ডাউনলোড" করুন'); }
        if (!it.finalUrl) it.finalUrl = res.finalUrl;
        // শুরু থেকে আবার নামাতে হলে অল্প অগ্রগতিতে চেষ্টার হিসাব মুছে না যায়, নইলে অনন্তকাল ডেটা খরচ হতে পারে
        if (it.resumable) c.live.set(seg, { res, mark: seg.downloaded, mark0: seg.downloaded, since: Date.now() }); // ধীর কানেকশন চেনার জন্য
        try { await this._pipeSegment(it, c, seg, res, total, () => { if (it.resumable) fails = 0; }); }
        finally {
          const l = c.live.get(seg); c.live.delete(seg);
          // শেষ হওয়া কানেকশনের গতি মনে রাখা: শেষের দিকে একটাই কানেকশন থাকলে তুলনার জন্য লাগে
          if (l && !c.aborted && Date.now() - l.since > 300) { c.past.push((seg.downloaded - l.mark0) / (Date.now() - l.since)); if (c.past.length > 8) c.past.shift(); }
        }
        c.reqs.delete(res);
        if (seg.end < 0) break; // অজানা সাইজ: স্ট্রিম শেষ
        if (!it.resumable && !c.aborted && seg.downloaded < total()) throw new Error('Connection reset');
      } catch (e) {
        if (c.aborted) return;
        if (++fails > 6) throw new Error('ডাউনলোড ব্যর্থ: ' + e.message);
        await new Promise((r) => setTimeout(r, (this.settings.retryDelay || 1000) * fails));
      }
    }
    if (seg.end < 0) it.size = seg.downloaded;
  }

  // নেটওয়ার্ক থেকে আসা ডেটা ডিস্কে লেখা। আগে প্রতিটা ছোট টুকরো লেখা শেষ না হওয়া পর্যন্ত সংযোগ থামিয়ে রাখা হতো, তাতে গতি
  // কমত (বিশেষ করে Electron-এর ভেতরে)। এখন লেখা চলার সময়ও ডেটা আসতে থাকে, জমা টুকরোগুলো একবারে লেখা হয়।
  // seg.downloaded শুধু ডিস্কে লেখা হয়ে যাওয়া অংশই গোনে, তাই pause/resume আগের মতোই নিরাপদ।
  _pipeSegment(it, c, seg, res, total, progressed) {
    return new Promise((resolve, reject) => {
      // স্পিড সীমা থাকলে অল্প জমিয়েই থামা, যাতে সীমা ঠিক থাকে
      const max = this.settings.speedLimit || it.limit ? 64 * 1024 : 1024 * 1024;
      let queue = [], queued = 0, writing = 0, busy = false, ended = false, settled = false, failed = null;
      const settle = () => {
        if (busy || settled) return;
        if (failed) { settled = true; return reject(failed); }
        if (c.aborted || seg.downloaded >= total() || (ended && !queued)) { settled = true; res.destroy(); resolve(); }
      };
      const flush = async () => {
        if (busy) return;
        busy = true;
        try {
          while (queued && !c.aborted && !failed) {
            let buf = queue.length === 1 ? queue[0] : Buffer.concat(queue, queued);
            queue = []; queued = 0;
            const remain = total() - seg.downloaded; // চলার মাঝে ভাগ হলে শেষ সীমা কমে
            if (remain <= 0) break;
            if (buf.length > remain) buf = buf.subarray(0, remain);
            writing = buf.length;
            for (let off = 0; off < buf.length;) { const w = await c.fd.write(buf, off, buf.length - off, seg.start + seg.downloaded + off); off += w.bytesWritten; }
            await this._throttle(buf.length, it);
            seg.downloaded = Math.min(seg.downloaded + buf.length, total()); writing = 0;
            c.bytesTick += buf.length; seg._tick = (seg._tick || 0) + buf.length; progressed(); this._count(buf.length);
            if (res.isPaused() && queued < max) res.resume();
          }
        } catch (e) { failed = e; res.destroy(); }
        busy = false; writing = 0;
        settle();
      };
      res.on('data', (chunk) => {
        if (c.aborted || failed || settled) return;
        queue.push(chunk); queued += chunk.length;
        if (seg.downloaded + writing + queued >= total()) { ended = true; res.destroy(); } // এই অংশের সব ডেটা এসে গেছে
        else if (queued >= max) res.pause();
        flush();
      });
      const finish = () => { ended = true; if (queued) flush(); else settle(); };
      res.on('end', finish);
      res.on('close', finish);
      res.on('error', (e) => { if (!c.aborted) { failed = e; queue = []; queued = 0; } else ended = true; settle(); });
    });
  }

  // ===== টরেন্ট / ম্যাগনেট =====
  async _runTorrent(it, c) {
    const files = new Set(it.tfiles || []);
    const ftp = it.type === 'ftp' ? { out: it.filename, keepDate: this.settings.keepDate, ...(it.ftp || {}) } : null;
    const t = torrent.run({ aria2: this.settings.aria2Path, url: it.url, dir: it.dir, dataDir: this.dataDir, headers: it.headers, proxy: PROXY, ftp,
      limit: [it.limit, this.settings.speedLimit].filter((n) => n > 0).sort((a, b) => a - b)[0] || 0,
      onStatus: (s) => {
        if (c.aborted) return;
        const d = s.done - (c.lastDl === undefined ? s.done : c.lastDl); c.lastDl = s.done; if (d > 0) this._count(d);
        it.downloaded = s.done; it.size = s.size; it.speed = s.speed; it.conns = s.conns; it.seeds = s.seeds; it.percent = s.size > 0 ? Math.min(100, (s.done / s.size) * 100) : 0;
      },
      onFile: (f) => {
        const rel = path.relative(it.dir, f);
        if (/\.torrent$/i.test(rel)) return;
        if (it.type === 'ftp') return; // নাম আগেই ঠিক করা
        files.add(rel); it.tfiles = [...files];
        const root = rel.split(path.sep)[0]; if (it.filename !== root) { it.filename = root; this._emit(it); }
      } });
    c.proc = t.proc; it.resumable = true;
    await t.done;
    if (c.aborted) return;
    it.conns = 0;
    let total = 0; for (const rel of it.tfiles || []) { try { total += fs.statSync(path.join(it.dir, rel)).size; } catch (e) { /* ignore */ } }
    if (total) it.size = it.downloaded = total;
  }

  // ===== ZIP-এর ভেতরের একটা ফাইল =====
  async listZip(url, headers = {}) { return zip.listZip(open, url, headers); }
  async addZipEntries(url, entries, common = {}) {
    let n = 0; const errs = [], ids = [];
    for (const e of (entries || []).filter((x) => x && x.ok !== false).slice(0, 2000)) {
      try { const v = await this.add({ ...common, url, zipEntry: e, filename: '' }); ids.push(v.id); n++; } catch (err) { errs.push(e.name + ': ' + err.message); }
    }
    return { ok: true, n, errs, ids };
  }
  async _runZip(it, c) {
    const z = it.zip, tmp = path.join(it.dir, it.filename + '.sdm'), final = path.join(it.dir, it.filename);
    const start = await zip.dataStart(open, it.url, it.headers, z.offset);
    let have = 0; try { have = fs.statSync(tmp).size; } catch (e) { /* নতুন */ }
    if (have > z.csize) have = 0;
    c.fd = await fs.promises.open(tmp, have ? 'r+' : 'w');
    it.size = z.csize; it.downloaded = have;
    if (have < z.csize && !c.aborted) {
      const res = await open(it.url, { headers: { ...it.headers, Range: `bytes=${start + have}-${start + z.csize - 1}` } });
      c.reqs.add(res);
      if (res.statusCode !== 206) { res.destroy(); throw new Error(res.statusCode >= 400 ? `HTTP ${res.statusCode}` : 'সার্ভার resume সাপোর্ট করছে না'); }
      for await (let b of res) {
        if (c.aborted) return;
        if (b.length > z.csize - have) b = b.subarray(0, z.csize - have);
        await c.fd.write(b, 0, b.length, have); have += b.length;
        it.downloaded = have; it.percent = (have / z.csize) * 100; c.bytesTick += b.length; this._count(b.length);
        await this._throttle(b.length, it);
      }
      c.reqs.delete(res);
    }
    if (c.aborted) return;
    if (have < z.csize) throw new Error('ডাউনলোড ব্যর্থ: Connection reset');
    await c.fd.close(); c.fd = null;
    const part = final + '.part';
    try { await zip.unpack(tmp, part, z); } catch (e) { try { fs.unlinkSync(part); fs.unlinkSync(tmp); } catch (err) { /* ignore */ } throw e; }
    if (c.aborted) return;
    fs.renameSync(part, final); fs.unlinkSync(tmp);
    it.size = it.downloaded = z.usize;
  }

  // ===== লাইভ স্ট্রিম রেকর্ড =====
  // yt-dlp থেকে স্ট্রিমের আসল ঠিকানা; সরাসরি .m3u8 হলে লিংকটাই
  _liveInputs(it, c) {
    if (live.isM3u8(it.url)) return Promise.resolve({ title: '', inputs: [{ url: it.url, headers: { 'User-Agent': getBrowserUA(), ...it.headers } }] });
    return new Promise((resolve, reject) => {
      const yb = this._ytBase();
      const hq = /^h(\d{3,4})$/.exec(it.format || '');
      const f = hq ? this._ytFormat(+hq[1]) : it.format && it.format !== 'mp3' ? it.format : this._ytFormat(0);
      const args = ['-J', '--no-playlist', '--no-warnings', '-f', f + '/b', ...yb.args];
      if (it.headers && it.headers.Cookie) args.push('--add-header', 'Cookie:' + it.headers.Cookie);
      if (it.headers && it.headers.Referer) args.push('--referer', it.headers.Referer);
      args.push(it.url);
      let proc, out = '', err = '';
      try { proc = spawn(this.settings.ytdlpPath, args, { windowsHide: true, env: yb.env }); } catch (e) { return reject(new Error('yt-dlp চালু করা যায়নি')); }
      c.proc = proc;
      const timer = setTimeout(() => killTree(proc), 90000);
      proc.on('error', () => reject(new Error('yt-dlp পাওয়া যায়নি (bin ফোল্ডারে yt-dlp.exe দিন)')));
      proc.stdout.on('data', (d) => (out += d)); proc.stderr.on('data', (d) => { err = (err + d).slice(-600); });
      proc.on('close', () => {
        clearTimeout(timer);
        try {
          const j = JSON.parse(out);
          const list = (j.requested_formats && j.requested_formats.length ? j.requested_formats : [j]).filter((x) => x && x.url);
          if (!list.length) throw new Error();
          resolve({ title: j.title || '', inputs: list.map((x) => ({ url: x.url, headers: { ...(x.http_headers || j.http_headers || {}), ...it.headers } })) });
        } catch (e) { reject(new Error((err.split('\n').filter((l) => /ERROR/.test(l)).pop() || 'লাইভ স্ট্রিম পাওয়া যায়নি').replace(/^ERROR:\s*/, ''))); }
      });
    });
  }
  async _runLive(it, c) {
    const ff = this._ffmpegExe(); if (!ff) throw new Error('ffmpeg পাওয়া যায়নি, তাই লাইভ রেকর্ড করা গেল না');
    const { title, inputs } = await this._liveInputs(it, c);
    if (c.aborted) return;
    c.proc = null;
    const d = new Date(), p = (n) => String(n).padStart(2, '0');
    const base = sanitize((it.filename || title || 'live').replace(/\.(ts|mp4|m3u8)$/i, '').replace(/ \d{4}-\d{2}-\d{2} \d{2}[:_]\d{2}$/, '')).slice(0, 120) || 'live';
    const name = uniquePath(it.dir, `${base.replace(/ \[লাইভ [^\]]*\]$/, '')} [লাইভ ${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}-${p(d.getMinutes())}].ts`);
    it.filename = name; it.secs = 0; it.downloaded = 0; it.size = 0; it.percent = 0; it.recording = true; it.resumable = false;
    const ts = path.join(it.dir, name);
    let last = 0;
    c.rec = live.record({ ffmpeg: ff, inputs, out: ts, proxy: PROXY, onProgress: (s) => {
      it.secs = Math.round(s);
      let size = 0; try { size = fs.statSync(ts).size; } catch (e) { return; }
      const now = Date.now(); if (now - last >= 900) { it.speed = last ? Math.max(0, ((size - it.downloaded) * 1000) / (now - last)) : 0; this._count(size - it.downloaded); it.downloaded = size; last = now; }
    } });
    this._saveSoon();
    let r;
    try { r = await c.rec.done; } catch (e) { it.recording = false; try { fs.unlinkSync(ts); } catch (err) { /* ignore */ } throw e; }
    if (c.aborted) return; // বাতিল বা অ্যাপ বন্ধ: ফাইল থাকে, পরের চালুতে গোছানো হয়
    it.recording = false;
    const mp4 = ts.replace(/\.ts$/, '.mp4');
    if (await live.toMp4(ff, ts, mp4)) { try { fs.unlinkSync(ts); } catch (e) { /* ignore */ } it.filename = path.basename(mp4); }
    try { it.size = it.downloaded = fs.statSync(path.join(it.dir, it.filename)).size; } catch (e) { throw new Error('লাইভ স্ট্রিম থেকে কিছু ধরা যায়নি'); }
    if (r.cut) it.note = it.note || 'সংযোগ কেটে যাওয়ায় রেকর্ড থেমেছে';
  }
  _salvageLive(it) {
    it.recording = false;
    try { const size = fs.statSync(path.join(it.dir, it.filename)).size; if (size > 0) { it.status = 'done'; it.size = it.downloaded = size; it.percent = 100; it.finishedAt = Date.now(); } } catch (e) { /* ফাইল নেই */ }
  }

  // ===== নাম বদলানো =====
  // শেষ হওয়া ডাউনলোডের ফাইল; আগে থেকে থাকা কোনো ফাইলের ওপর কখনো লেখা হয় না
  rename(id, name) {
    const it = this.items.get(id);
    if (!it || it.status !== 'done' || it.type === 'torrent' || (it.type === 'ftp' && (it.tfiles || []).length > 1) || (it.unzip && it.unzip.state === 'busy') || it.scan === 'scanning') throw new Error('এই ফাইলের নাম এখন বদলানো যাবে না');
    const old = it.filename && this.resolveFile(it);
    if (!old || !fs.statSync(old).isFile()) throw new Error('ফাইলটা পাওয়া যায়নি');
    const typed = String(name || '').trim();
    if (!typed.replace(/\./g, '').trim()) throw new Error('নতুন নাম দিন');
    let next = sanitize(typed);
    if (!next) throw new Error('নতুন নাম দিন');
    const ext = path.extname(it.filename);
    if (ext && ext.length <= 8 && !path.extname(next)) next += ext; // এক্সটেনশন না লিখলে আগেরটা থাকে
    if (next === it.filename) return this._view(it);
    const to = path.join(it.dir, next), taken = 'এই নামে ফাইল আগে থেকেই আছে';
    const onlyCase = next.toLowerCase() === it.filename.toLowerCase();
    if (!onlyCase) {
      const reserved = [...this.items.values()].some((o) => o !== it && o.status !== 'done' && o.dir === it.dir && String(o.filename).toLowerCase() === next.toLowerCase());
      if (reserved || fs.existsSync(to) || fs.existsSync(to + '.sdm')) throw new Error(taken);
    }
    try {
      if (onlyCase) fs.renameSync(old, to);
      else {
        // link() আগে থেকে থাকা ফাইলের ওপর লেখে না (rename() লিখত)
        let linked = false;
        try { fs.linkSync(old, to); linked = true; } catch (e) { if (e.code === 'EEXIST') throw new Error(taken); }
        if (linked) { try { fs.unlinkSync(old); } catch (e) { fs.unlinkSync(to); throw e; } }
        else { if (fs.existsSync(to)) throw new Error(taken); fs.renameSync(old, to); } // FAT32/exFAT-এ link হয় না
      }
    } catch (e) {
      if (e.message === taken) throw e;
      throw new Error('নাম বদলানো গেল না। ফাইলটা অন্য কোনো প্রোগ্রামে খোলা থাকলে বন্ধ করে আবার চেষ্টা করুন।');
    }
    it.filename = next;
    if (it.tfiles && it.type === 'ftp') it.tfiles = [next];
    delete it.vstem; // পুরনো নামের টুকরো-ফাইলের হিসাব আর লাগে না
    this._emit(it); this.saveNow();
    return this._view(it);
  }

  // ===== ব্যাকআপ থেকে তালিকা ফেরানো =====
  // আগের কোনো ডাউনলোড বদলায় না বা মোছে না; অসমাপ্তগুলো বিরতিতে থাকে, নিজে চালু হয় না
  importItems(list) {
    let added = 0;
    const same = (a, b) => a.url === b.url && a.dir === b.dir && a.filename === b.filename;
    for (const raw of list) {
      const it = { ...raw };
      if (this.items.has(it.id) || [...this.items.values()].some((o) => same(o, it))) continue;
      it.headers = {}; it.speed = 0; it.createdAt = +it.createdAt || Date.now(); it.size = +it.size || 0;
      it.filename = sanitize(it.filename || '') || '';
      if (it.status !== 'done') {
        it.status = 'paused';
        it.scheduledAt = null; it.inQueue = false;
        // একই নামের ফাইল থাকলে (অন্য কিছু হতে পারে) নতুন নামে শুরু, যাতে কিছু চাপা না পড়ে
        if (it.filename && (it.type === 'file' || it.type === 'zip') && fs.existsSync(path.join(it.dir, it.filename))) { it.filename = this._freeName(it.dir, it.filename); it.segments = null; it.downloaded = 0; it.percent = 0; }
        else if (it.filename && it.segments && !fs.existsSync(path.join(it.dir, it.filename + '.sdm'))) { it.segments = null; it.downloaded = 0; it.percent = 0; }
      }
      this.items.set(it.id, it);
      this._emit(it); added++;
    }
    this.saveNow();
    return added;
  }

  // ===== ফাইল যাচাই (হ্যাশ) =====
  // নামানো শেষ হওয়া .zip পাশের ফোল্ডারে খোলা; অন্য কিছু হলে কিছুই করে না
  canUnzip(id) {
    const it = this.items.get(id);
    if (!it || it.status !== 'done' || !/\.zip$/i.test(it.filename || '') || (it.unzip && it.unzip.state === 'busy') || (it.check && !it.check.ok)) return false;
    try { return fs.statSync(path.join(it.dir, it.filename)).isFile(); } catch (e) { return false; }
  }

  async unzip(id) {
    if (!this.canUnzip(id)) return false;
    const it = this.items.get(id);
    it.unzip = { state: 'busy' }; this._emit(it);
    try { it.unzip = { state: 'done', dir: await extractZip(path.join(it.dir, it.filename)) }; }
    catch (e) { it.unzip = { state: 'fail', error: e.code === 'ENOSPC' ? 'ডিস্কে জায়গা কম, তাই ZIP খোলা হয়নি' : e.message || String(e) }; }
    this._emit(it); this.saveNow();
    return it.unzip.state === 'done';
  }

  async hashOf(id, algo = 'sha256') {
    const it = this.items.get(id); if (!it) throw new Error('পাওয়া যায়নি');
    const f = this.resolveFile(it) || path.join(it.dir, it.filename || '');
    let st; try { st = fs.statSync(f); } catch (e) { throw new Error('ফাইলটা পাওয়া যায়নি'); }
    if (!st.isFile()) throw new Error('ফোল্ডারের হ্যাশ হয় না, ভেতরের ফাইল আলাদা করে দেখুন');
    return hashFile(f, algo);
  }
  async verify(id, expected) {
    const want = cleanHash(expected); if (!want) throw new Error('হ্যাশটা ঠিক নয় (MD5, SHA-1, SHA-256 বা SHA-512 দিন)');
    const it = this.items.get(id); const algo = algoOf(want);
    const got = await this.hashOf(id, algo);
    it.check = { algo, ok: got === want }; this._emit(it);
    return { algo, ok: got === want, actual: got };
  }

  // ===== ভিডিও আর অডিও আলাদা হয়ে গেলে জোড়া লাগানো (ffmpeg) =====
  _ffmpegExe() {
    const f = this.settings.ffmpegPath; if (!f) return null;
    if (/ffmpeg(\.exe)?$/i.test(f)) return f;
    return path.join(f, process.platform === 'win32' ? 'ffmpeg.exe' : 'ffmpeg');
  }
  // ফাইলে কী কী আছে (ভিডিও / অডিও) — ffmpeg -i-এর লেখা পড়ে
  _streams(file) {
    const ff = this._ffmpegExe(); if (!ff) return Promise.resolve(null);
    return new Promise((res) => {
      let err = ''; let p;
      try { p = spawn(ff, ['-hide_banner', '-i', file], { windowsHide: true }); } catch (e) { return res(null); }
      p.stderr.on('data', (d) => { err += d; if (err.length > 200000) err = err.slice(-100000); });
      p.on('error', () => res(null));
      p.on('close', () => res({ v: /Stream #[^\n]*: Video:(?![^\n]*\(attached pic\))/.test(err), a: /Stream #[^\n]*: Audio:/.test(err) }));
    });
  }
  // ভিডিও-ফাইল আর অডিও-ফাইল এক MP4-এ; প্রথমে কপি, না হলে অডিও AAC করে
  _mux(videoFile, audioFile, outFile) {
    const ff = this._ffmpegExe(); if (!ff) return Promise.resolve(false);
    const tmp = outFile + '.merge-' + Date.now() + '.mp4';
    const run = (codec) => new Promise((res) => {
      let p; try { p = spawn(ff, ['-hide_banner', '-loglevel', 'error', '-y', '-i', videoFile, '-i', audioFile, '-map', '0:v:0', '-map', '1:a:0', ...codec, '-movflags', '+faststart', tmp], { windowsHide: true }); } catch (e) { return res(false); }
      p.on('error', () => res(false)); p.on('close', (code) => res(code === 0 && fs.existsSync(tmp) && fs.statSync(tmp).size > 0));
    });
    return (async () => {
      let ok = await run(['-c', 'copy']);
      if (!ok) { try { fs.unlinkSync(tmp); } catch (e) { /* ignore */ } ok = await run(['-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k']); }
      if (!ok) { try { fs.unlinkSync(tmp); } catch (e) { /* ignore */ } return false; }
      try { fs.rmSync(outFile, { force: true }); fs.renameSync(tmp, outFile); return true; } catch (e) { return false; }
    })();
  }
  // yt-dlp জোড়া লাগাতে না পারলে "নাম [id].f137.mp4" আর "নাম [id].f140.m4a" থেকে যায় — সেগুলো জুড়ে দেওয়া
  async _fixParts(it, vid) {
    if (!this._ffmpegExe() || !it.dir) return false;
    const id = vid || (/\[([\w-]{6,})\]/.exec(it.filename || '') || [])[1]; if (!id) return false;
    let names; try { names = fs.readdirSync(it.dir); } catch (e) { return false; }
    const parts = names.filter((n) => n.includes('[' + id + ']') && /\.f[\w-]+\.\w+$/i.test(n) && !/\.(part|ytdl|temp)$/i.test(n));
    if (parts.length < 2) return false;
    let vf = null, af = null;
    for (const n of parts) { const st = await this._streams(path.join(it.dir, n)); if (!st) continue; if (st.v && !vf) vf = n; else if (st.a && !st.v && !af) af = n; }
    if (!vf || !af) return false;
    const base = vf.replace(/\.f[\w-]+\.\w+$/i, ''); const out = path.join(it.dir, base + '.mp4');
    if (!(await this._mux(path.join(it.dir, vf), path.join(it.dir, af), out))) return false;
    for (const n of [vf, af]) { try { fs.unlinkSync(path.join(it.dir, n)); } catch (e) { /* ignore */ } }
    it.filename = base + '.mp4'; this.saveNow(); return true;
  }
  // ব্রাউজার থেকে একই পেজের শব্দহীন ভিডিও আর শুধু-অডিও আলাদা নামলে দুটো জুড়ে একটা ফাইল
  async _pairPieces(it) {
    if (!this._ffmpegExe() || !/\.(mp4|m4v|webm|mov|mkv|m4a|aac|mp3|opus|ogg|weba|m4s)$/i.test(it.filename || '')) return false;
    const file = path.join(it.dir, it.filename); const st = await this._streams(file);
    if (!st || st.v === st.a) return false; // দুটোই আছে বা কিছুই নেই
    const ref = (it.headers && it.headers.Referer) || '';
    let best = null;
    for (const o of this.items.values()) {
      if (o.id === it.id || o.status !== 'done' || o.type !== 'file' || !o.filename) continue;
      if (((o.headers && o.headers.Referer) || '') !== ref || !ref) continue;
      if (Math.abs((o.finishedAt || 0) - Date.now()) > 30 * 60 * 1000) continue;
      const of = path.join(o.dir, o.filename); if (!fs.existsSync(of)) continue;
      const os = await this._streams(of); if (!os || os.v === os.a || os.v === st.v) continue;
      if (!best || (o.finishedAt || 0) > (best.finishedAt || 0)) best = o;
    }
    if (!best) return false;
    const [vIt, aIt] = st.v ? [it, best] : [best, it];
    const vFile = path.join(vIt.dir, vIt.filename), aFile = path.join(aIt.dir, aIt.filename);
    let out = path.join(vIt.dir, vIt.filename.replace(/\.\w+$/, '') + '.mp4');
    if (path.resolve(out) !== path.resolve(vFile)) out = path.join(vIt.dir, uniquePath(vIt.dir, path.basename(out))); // আগের অন্য ফাইল মোছা নয়
    if (!(await this._mux(vFile, aFile, out))) return false;
    if (path.resolve(out) !== path.resolve(vFile)) { try { fs.unlinkSync(vFile); } catch (e) { /* ignore */ } }
    try { fs.unlinkSync(aFile); } catch (e) { /* ignore */ }
    vIt.filename = path.basename(out); try { vIt.size = vIt.downloaded = fs.statSync(out).size; } catch (e) { /* ignore */ }
    vIt.merged = true; this._emit(vIt);
    this.items.delete(aIt.id); this.emit('removed', aIt.id); this.saveNow();
    if (aIt === it) it.status = 'merged';
    return true;
  }
  // আগের ডাউনলোডে আলাদা পড়ে থাকা ভিডিও-অডিও (অ্যাপ চালুর সময় একবার)
  async mergeLeftovers() {
    if (!this._ffmpegExe()) return 0; let n = 0;
    for (const it of [...this.items.values()]) {
      if (it.status !== 'done') continue;
      try {
        if (it.type === 'video') { if (await this._fixParts(it)) { n++; this._emit(it); } }
        else if (it.type === 'file' && this.items.has(it.id) && await this._pairPieces(it)) n++;
      } catch (e) { /* ignore */ }
    }
    return n;
  }

  _runVideo(it, c, retry = false) {
    return new Promise((resolve, reject) => {
      const range = it.cut ? ` ${it.cut[0]}s-${it.cut[1]}s` : ''; // অংশের নাম আলাদা, যাতে পুরো ভিডিওর ফাইলের ওপর না পড়ে
      const tpl = 'download:SDM %(progress._percent_str)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s';
      const args = ['--no-playlist', '--newline', '--no-colors', '--no-simulate', '-P', it.dir, '-o', `%(title).150B [%(id)s]${range}.%(ext)s`,
        '--progress-template', tpl, '--print', 'after_move:SDMFILE %(filepath)s', '--print', 'pre_process:SDMTITLE %(title)s', '--print', 'pre_process:SDMID %(id)s', '--print', 'before_dl:SDMDEST %(filename)s', '--continue', '--progress'];  // --print চুপ করিয়ে দেয়, --progress দিলে স্পিড/শতাংশ আসে
      const yb = this._ytBase(); args.push(...yb.args);
      const hq = /^h(\d{3,4})$/.exec(it.format || ''); if (hq) it.format = this._ytFormat(+hq[1]); // প্লেলিস্টে বাছাই করা মান (h720 ইত্যাদি)
      const mp3 = it.format === 'mp3';
      const audioOnly = mp3 || (it.format && /^ba\b/.test(it.format));
      if (mp3) args.push('-f', withAudioLang('ba/b', it.alang, true), '-x', '--audio-format', 'mp3', '--audio-quality', '0');
      else args.push('-f', withAudioLang(it.format ? (audioOnly || /\/b$/.test(it.format) ? it.format : it.format + '/b') : this._ytFormat(0), it.alang, audioOnly));
      if (it.cut) args.push('--download-sections', `*${it.cut[0]}-${it.cut[1]}`, '--force-keyframes-at-cuts');
      if (!audioOnly) { args.push('-S', 'res,vcodec:h264,acodec:m4a'); if (this.settings.ffmpegPath) args.push('--merge-output-format', 'mp4'); }
      // সাবটাইটেল: বাংলা আর ইংরেজি (নিজের দেওয়া না থাকলে স্বয়ংক্রিয়টা), ভিডিওর পাশে আলাদা .srt ফাইল
      if (it.subs && !c.noSubs && !audioOnly) { args.push('--write-subs', '--write-auto-subs', '--sub-langs', it.subLangs && it.subLangs.length ? it.subLangs.join(',') : 'bn.*,en.*,-live_chat'); if (this.settings.ffmpegPath) args.push('--convert-subs', 'srt'); }
      if (it.headers && it.headers.Cookie) args.push('--add-header', 'Cookie:' + it.headers.Cookie);
      if (it.headers && it.headers.Referer) args.push('--referer', it.headers.Referer);
      if (retry) args.push('--extractor-args', 'youtube:player_client=default,android_vr');
      if (it.limit) args.push('--limit-rate', String(it.limit));
      if (this.settings.keepDate) args.push('--mtime');
      if (it.insecure) args.push('--no-check-certificates');
      for (const [k, v] of Object.entries(it.headers || {})) if (!/^(cookie|referer)$/i.test(k)) args.push('--add-header', k + ':' + v);
      // টুকরো-করা ভিডিও (HLS/DASH): একটা একটা না নামিয়ে কয়েকটা টুকরো একসাথে; স্পিড সীমা থাকলে একটাই, নইলে সীমা বহুগুণ হয়ে যায়
      const frags = it.maxSeg || (it.limit ? 1 : this.settings.maxSegments);
      if (frags > 1) args.push('--concurrent-fragments', String(frags));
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
          const d = num(dl); this._count(d >= (c.lastDl || 0) ? d - (c.lastDl || 0) : d); c.lastDl = d; // ভিডিও আর অডিও আলাদা নামলে দ্বিতীয়টা শূন্য থেকে শুরু হয়
          it.percent = num(pct); it.downloaded = d; it.size = num(tb) || num(te) || it.size; it.speed = num(sp); c.bytesTick = 0;
        } else if (line.startsWith('SDMFILE ')) { const f = line.slice(8).trim(); it.filename = path.basename(f); it.dir = path.dirname(f); }
        else if (line.startsWith('SDMDEST ')) { const f = path.basename(line.slice(8).trim()); it.vstem = f.slice(0, f.length - path.extname(f).length); this._saveSoon(); }
        else if (line.startsWith('SDMID ')) { c.vid = line.slice(6).trim(); }
        else if (line.startsWith('SDMTITLE ')) { if (!it.filename) it.filename = line.slice(9).trim(); }
      };
      proc.stdout.on('data', (d) => { buf += d.toString('utf8'); const ls = buf.split(/\r?\n/); buf = ls.pop(); ls.forEach(onLine); });
      proc.stderr.on('data', (d) => { errTxt += d.toString('utf8'); errTxt = errTxt.slice(-600); });
      proc.on('close', (code) => {
        if (c.aborted) return resolve();
        if (code === 0) { return this._fixParts(it, c.vid).catch(() => {}).then(() => { this.resolveFile(it, c.vid); resolve(); }); }
        if (it.subs && !c.noSubs && !isNetErr(errTxt)) { c.noSubs = true; it.subsSkipped = true; return resolve(this._runVideo(it, c, retry)); } // সাবটাইটেলে সমস্যা হলে শুধু ভিডিও
        if (!retry && /youtu\.?be/.test(it.url) && !isNetErr(errTxt)) return resolve(this._runVideo(it, c, true)); // অন্য ক্লায়েন্টে একবার আবার চেষ্টা
        const msg = (errTxt.split('\n').filter((l) => /ERROR/.test(l)).pop() || errTxt || 'ভিডিও ডাউনলোড ব্যর্থ').trim();
        reject(new Error(msg));
      });
    });
  }

  // গ্লোবাল স্পিড লিমিট (bytes/sec, 0 = সীমাহীন)
  _throttle(n, it) {
    const lim = this.settings.speedLimit, own = it && it.limit;
    if (!lim && !own) return null;
    const now = Date.now(); let wait = 0;
    if (lim) { this._next = Math.max(this._next, now) + (n / lim) * 1000; wait = this._next - now; }
    if (own) { it._next = Math.max(it._next || 0, now) + (n / own) * 1000; wait = Math.max(wait, it._next - now); }
    return wait > 5 ? new Promise((r) => setTimeout(r, wait)) : null;
  }

  _tickAll() {
    for (const [id, c] of this.ctl) {
      const it = this.items.get(id); if (!it || it.status !== 'downloading') continue;
      if (it.type === 'file') this._dropSlow(it, c);
      if (it.type === 'file' || it.type === 'zip') { it.speed = c.bytesTick * 2; c.bytesTick = 0; if (it.segments) for (const g of it.segments) { g.spd = (g._tick || 0) * 2; g._tick = 0; } }
      this.emit('update', this._view(it));
    }
  }

  shutdown() {
    this.stopped = true;
    for (const c of this.ctl.values()) this._abort(c);
    // লাইভ রেকর্ডের ফাইল পরের বার চালুতে গোছানো হবে (it.recording থেকেই যায়)
    for (const it of this.items.values()) if (it.status === 'downloading' || it.status === 'queued') { if (it.type !== 'live') it.autoResume = true; it.status = 'paused'; it.speed = 0; }
    clearInterval(this._tick); clearInterval(this._sched);
    this.saveNow();
  }
}

// ভিডিওতে কোন সাবটাইটেল আছে (বাংলা/ইংরেজি), নিজের দেওয়া আর স্বয়ংক্রিয় দুটোই
function subLangs(j) {
  const out = new Set();
  for (const src of [j && j.subtitles, j && j.automatic_captions]) {
    if (!src) continue;
    for (const k of Object.keys(src)) { const l = k.toLowerCase(); if (/^bn\b/.test(l)) out.add('bn'); else if (/^en\b/.test(l)) out.add('en'); }
  }
  return [...out].sort();
}

const LANG_CODE = /^[A-Za-z]{2,3}(-[A-Za-z0-9]{1,12}){0,3}$/;
// ভিডিওতে কয়টা ভাষার অডিও আছে (একটাই হলে বাছাই দেখানোর দরকার নেই)
function audioTracks(j) {
  const out = new Map();
  for (const f of (j && j.formats) || []) if (f.vcodec === 'none' && LANG_CODE.test(f.language || '') && !out.has(f.language)) out.set(f.language, { lang: f.language });
  return out.size > 1 ? [...out.values()].slice(0, 40) : [];
}
// বাছার মতো সাবটাইটেল: নিজের দেওয়া সবগুলো, আর স্বয়ংক্রিয়গুলোর মধ্যে বাংলা, ইংরেজি ও মূল ভাষা (বাকি শত শত যান্ত্রিক অনুবাদ নয়)
function subTracks(j) {
  const out = new Map();
  for (const l of Object.keys((j && j.subtitles) || {})) if (l !== 'live_chat' && LANG_CODE.test(l)) out.set(l, { lang: l, auto: false });
  for (const l of Object.keys((j && j.automatic_captions) || {})) if (!out.has(l) && LANG_CODE.test(l) && (/^(bn|en)$/.test(l) || /-orig$/.test(l))) out.set(l, { lang: l, auto: true });
  return [...out.values()].slice(0, 30);
}
// বাছাই করা ভাষার অডিও আগে, না পেলে আগের নিয়ম
function withAudioLang(format, lang, audioOnly) {
  if (!lang) return format;
  const first = format.split('/')[0];
  const pick = audioOnly ? `ba[language=${lang}]` : first.includes('+ba') ? first.replace('+ba', `+ba[language=${lang}]`) : `b[language=${lang}]`;
  return pick + '/' + format;
}

// প্লেলিস্টের লিংক চেনা: YouTube-এর list=, /playlist, চ্যানেলের ভিডিও পাতা
function isPlaylistUrl(u) {
  try {
    const x = new URL(u);
    if (/(^|\.)(youtube\.com|youtu\.be)$/i.test(x.hostname)) return x.searchParams.has('list') || /^\/(playlist|@[^/]+(\/(videos|shorts|streams))?\/?$|channel\/|c\/)/.test(x.pathname);
    return false;
  } catch (e) { return false; }
}
// শুধু প্লেলিস্ট (কোনো একটা ভিডিও নয়)
const playlistOnly = (u) => { try { return isPlaylistUrl(u) && !new URL(u).searchParams.has('v') && !/youtu\.be$/i.test(new URL(u).hostname); } catch (e) { return false; } };

function parsePlaylist(j, max = 300) {
  const entries = [];
  const walk = (arr) => {
    for (const e of arr || []) {
      if (entries.length >= max) return;
      if (!e) continue;
      if (e._type === 'playlist' || (Array.isArray(e.entries) && !e.url)) { walk(e.entries); continue; }
      let url = e.url || e.webpage_url || '';
      if (!/^https?:\/\//i.test(url) && e.id) url = 'https://www.youtube.com/watch?v=' + e.id;
      if (!/^https?:\/\//i.test(url)) continue;
      entries.push({ url, title: e.title || '', duration: e.duration || 0 });
    }
  };
  walk(j && j.entries);
  return { title: (j && j.title) || '', uploader: (j && (j.uploader || j.channel)) || '', count: entries.length, total: (j && j.playlist_count) || entries.length, entries };
}

// IDM-এর "Batch download": লিংকে [01-20] বা [a-z] থাকলে সব লিংক বানানো; একাধিক লাইনে লিংক দিলেও চলে
function expandBatch(text, max = 5000) {
  const out = [];
  for (const raw of String(text || '').split(/\r?\n/)) {
    const line = raw.trim(); if (!line) continue;
    const m = /\[(\d+)-(\d+)\]|\[([a-zA-Z])-([a-zA-Z])\]/.exec(line);
    if (!m) { if (/^https?:\/\//i.test(line)) out.push(line); continue; }
    const pre = line.slice(0, m.index), post = line.slice(m.index + m[0].length);
    if (m[1] !== undefined) {
      const a = +m[1], b = +m[2], w = m[1].length === m[2].length && m[1].startsWith('0') ? m[1].length : 0;
      for (let k = Math.min(a, b); k <= Math.max(a, b) && out.length < max; k++) out.push(...expandBatch(pre + String(k).padStart(w, '0') + post, max - out.length));
    } else {
      const a = m[3].charCodeAt(0), b = m[4].charCodeAt(0);
      for (let k = Math.min(a, b); k <= Math.max(a, b) && out.length < max; k++) out.push(...expandBatch(pre + String.fromCharCode(k) + post, max - out.length));
    }
    if (out.length >= max) break;
  }
  return [...new Set(out)].slice(0, max);
}

// ব্রাউজার এক্সটেনশনের জন্য লোকাল API (শুধু chrome-extension:// অরিজিন)
function startApi(manager, { port = 6800, onShow, onExtension, onBatch, onAsk, rpcSecret, bundledExt } = {}) {
  const server = http.createServer((req, res) => {
    if (/^\/jsonrpc(\?|$)/.test(req.url)) { // aria2-এর মতো API (rpc.js): চালু থাকলেই, আর গোপন কোড ছাড়া কিছু হয় না
      const secret = rpcSecret ? rpcSecret() : '';
      if (!secret) { res.writeHead(404); return res.end(); }
      res.setHeader('Access-Control-Allow-Origin', '*'); // AriaNg-এর মতো ওয়েব পেজ থেকেও; সুরক্ষা গোপন কোডে
      res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
      res.setHeader('Access-Control-Allow-Private-Network', 'true');
      if (req.method === 'OPTIONS') { res.writeHead(204); return res.end(); }
      if (req.method !== 'POST') { res.writeHead(405); return res.end(); }
      const chunks = []; let n = 0;
      req.on('data', (d) => { n += d.length; if (n > 12e6) return req.destroy(); chunks.push(d); });
      req.on('end', () => rpc.handle(manager, secret, Buffer.concat(chunks).toString('utf8')).then((out) => {
        res.writeHead(200, { 'Content-Type': 'application/json-rpc' }); res.end(JSON.stringify(out));
      }));
      return;
    }
    const origin = req.headers.origin || '';
    const allowed = origin.startsWith('chrome-extension://') || origin.startsWith('moz-extension://');
    if (allowed) {
      res.setHeader('Access-Control-Allow-Origin', origin);
      res.setHeader('Access-Control-Allow-Headers', 'Content-Type, X-SmartDM, X-SmartDM-UA, X-SmartDM-Ver');
      res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
    }
    if (req.method === 'OPTIONS') { res.writeHead(allowed ? 204 : 403); return res.end(); }
    const json = (code, obj) => { res.writeHead(code, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(obj)); };
    if (req.headers['x-smartdm'] !== '1' || (origin && !allowed)) return json(403, { ok: false, error: 'forbidden' });
    // এক্সটেনশনের GET অনুরোধে Chrome অনেক সময় Origin পাঠায় না; X-SmartDM হেডার থাকায় সেটা কোনো ওয়েব পেজ নয় (পেজ এই হেডার দিলে Origin যায়)
    const fromExt = allowed || !origin;
    if (fromExt && req.headers['x-smartdm-ua']) setBrowserUA(req.headers['x-smartdm-ua']);
    if (fromExt && onExtension) { const m = /[?&]v=([\d.]{1,20})/.exec(req.url) || /^([\d.]{1,20})$/.exec(req.headers['x-smartdm-ver'] || ''); onExtension(m ? m[1] : (req.url === '/ping' ? '1.0.0' : null)); } // পুরনো এক্সটেনশন ভার্সন পাঠায় না
    if (req.method === 'GET' && /^\/ping(\?|$)/.test(req.url)) return json(200, { ok: true, app: 'SmartDM', ext: (bundledExt && bundledExt()) || '' });
    if (req.method === 'POST' && req.url === '/batch') { // পেজের সব লিংক (IDM-এর "Download All")
      let body = '';
      req.on('data', (d) => { body += d; if (body.length > 4e6) req.destroy(); });
      req.on('end', () => {
        try {
          const d = JSON.parse(body || '{}');
          const links = (Array.isArray(d.links) ? d.links : []).filter((l) => l && /^https?:\/\//i.test(l.url || '')).slice(0, 5000)
            .map((l) => ({ url: String(l.url), text: String(l.text || '').slice(0, 200) }));
          if (!links.length) return json(400, { ok: false, error: 'কোনো লিংক নেই' });
          if (onBatch) onBatch({ links, referrer: d.referrer || '', cookie: d.cookie || '' });
          json(200, { ok: true, count: links.length });
        } catch (e) { json(400, { ok: false, error: e.message }); }
      });
      return;
    }
    if (req.method === 'POST' && req.url === '/check') { // ব্রাউজারের ডাউনলোড বাতিলের আগে: SmartDM কি নিজে এটা নামাতে পারবে?
      let body = '';
      req.on('data', (d) => { body += d; if (body.length > 1e6) req.destroy(); });
      req.on('end', async () => {
        try {
          const d = JSON.parse(body || '{}');
          if (!/^https?:\/\//i.test(d.url || '')) return json(200, { ok: false, error: 'শুধু http/https লিংক চলবে' });
          const h = {}; if (d.referrer) h.Referer = String(d.referrer); if (d.cookie) h.Cookie = String(d.cookie);
          const p = await manager.probeUrl(String(d.url), h);
          // ফাইল চাওয়া হয়েছিল অথচ সাইট একটা ওয়েব পাতা দিল: সাধারণত লগইন বা যাচাই পাতা
          const wantHtml = /html/i.test(d.mime || '') || /\.html?$/i.test(d.filename || '');
          if (/text\/html/i.test(p.ct || '') && !wantHtml && (d.mime || d.filename)) return json(200, { ok: false, error: 'সাইট ফাইলের বদলে একটা ওয়েব পাতা দিল (লগইন বা যাচাই পাতা)' });
          json(200, { ok: true, size: p.size, name: p.name });
        } catch (e) { json(200, { ok: false, error: e.message }); }
      });
      return;
    }
    if (req.method === 'POST' && req.url === '/add') {
      let body = '';
      req.on('data', (d) => { body += d; if (body.length > 1e6) req.destroy(); });
      req.on('end', async () => {
        try {
          const d = JSON.parse(body || '{}');
          // IDM-এর মতো: আগে "নতুন ডাউনলোড" জানালায় নাম/ফোল্ডার/কোয়ালিটি বাছাইয়ের সুযোগ
          if (onAsk && d.url && !d.pair && onAsk({ url: String(d.url), filename: d.filename || '', video: !!d.video, referrer: d.referrer || '', cookie: d.cookie || '' })) {
            new URL(d.url); return json(200, { ok: true, asked: true });
          }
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

module.exports = { setProfile, setDns: netopts.setDns, setMirrors: links.setMirrors, DownloadManager, startApi, open, sanitize, setProxy, getProxy, setBrowserUA, getBrowserUA, setAltOpener, expandBatch, isNetErr, isPlaylistUrl, playlistOnly, parsePlaylist, subLangs, audioTracks, subTracks, withAudioLang };
