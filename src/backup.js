'use strict';
// তালিকা আর সেটিংসের ব্যাকআপ (SmartDM আবার বসালে ফেরানোর জন্য)।
// পাসওয়ার্ড, কুকি, Header, গোপন কোড ফাইলে রাখা হয় না, আর ফেরানোর সময়ও নেওয়া হয় না।
const path = require('path');

const KIND = 'smartdm-backup';
const TYPES = ['file', 'video', 'torrent', 'ftp', 'zip', 'live'];
const OPT_BOOL = ['askFirst', 'unzip', 'clipboard', 'notify', 'stats', 'doneDialog', 'sound', 'keepDate'];
const ITEM_KEYS = ['id', 'url', 'type', 'dir', 'filename', 'size', 'status', 'createdAt', 'finishedAt', 'note', 'category', 'format', 'inQueue', 'scheduledAt',
  'resumable', 'downloaded', 'percent', 'segments', 'tfiles', 'zip', 'subs', 'subLangs', 'alang', 'cut', 'limit', 'maxSeg', 'expect', 'secs'];

// লিংকের ভেতরের user:password বাদ
function cleanUrl(u) {
  u = String(u || '');
  try { const x = new URL(u); if (x.username || x.password) { x.username = ''; x.password = ''; return x.href; } } catch (e) { /* ম্যাগনেট বা ফাইলের পথ */ }
  return u;
}

const isAbs = (p) => typeof p === 'string' && (path.win32.isAbsolute(p) || path.posix.isAbsolute(p));
const plainName = (n) => typeof n === 'string' && !/[\\/\x00-\x1f]/.test(n) && n !== '.' && n !== '..';
const inside = (p) => typeof p === 'string' && p && !isAbs(p) && !/^[a-z]:/i.test(p) && !p.split(/[\\/]/).includes('..');

// একটা ডাউনলোডের শুধু অনুমোদিত ঘরগুলো; ঠিক না হলে null
function cleanItem(raw) {
  if (!raw || typeof raw !== 'object') return null;
  const it = {};
  for (const k of ITEM_KEYS) if (raw[k] !== undefined && raw[k] !== null) it[k] = raw[k];
  if (typeof it.id !== 'string' || !/^[a-z0-9_-]{1,40}$/i.test(it.id) || !TYPES.includes(it.type)) return null;
  it.url = cleanUrl(it.url);
  if (!it.url || !isAbs(it.dir)) return null;
  if (it.filename !== undefined && it.filename !== '' && !plainName(it.filename)) return null;
  it.filename = it.filename || '';
  if (it.tfiles !== undefined && !(Array.isArray(it.tfiles) && it.tfiles.every(inside))) return null;
  if (it.segments !== undefined && !(Array.isArray(it.segments) && it.segments.every((g) => g && ['start', 'end', 'downloaded'].every((k) => Number.isFinite(g[k]))))) return null;
  if (it.segments) it.segments = it.segments.map((g) => ({ start: g.start, end: g.end, downloaded: g.downloaded }));
  return it;
}

function cleanSettings(s) {
  s = s && typeof s === 'object' ? s : {};
  const out = {};
  if (isAbs(s.defaultDir)) out.defaultDir = s.defaultDir;
  for (const k of ['maxActive', 'maxSegments', 'speedLimit']) if (Number.isFinite(s[k]) && s[k] >= 0) out[k] = s[k];
  if (typeof s.autostart === 'boolean') out.autostart = s.autostart;
  if (s.scheduler && typeof s.scheduler === 'object') out.scheduler = s.scheduler;
  const o = s.opt && typeof s.opt === 'object' ? s.opt : {};
  const opt = {};
  for (const k of OPT_BOOL) if (typeof o[k] === 'boolean') opt[k] = o[k];
  for (const k of ['theme', 'lang', 'profile', 'dns']) if (typeof o[k] === 'string') opt[k] = o[k];
  if (o.proxy && typeof o.proxy === 'object') opt.proxy = { enabled: !!o.proxy.enabled, host: String(o.proxy.host || ''), port: +o.proxy.port || 8080 };
  if (o.mirrors && typeof o.mirrors === 'object') opt.mirrors = { github: String(o.mirrors.github || ''), hf: String(o.mirrors.hf || '') };
  if (Array.isArray(o.categories)) opt.categories = o.categories;
  if (o.catDirs && typeof o.catDirs === 'object') opt.catDirs = o.catDirs;
  out.opt = opt;
  return out;
}

function make({ settings, items, version }) {
  return JSON.stringify({ kind: KIND, v: 1, app: version || '', createdAt: Date.now(), settings: cleanSettings(settings), items: items.map(cleanItem).filter(Boolean) }, null, 1);
}

function read(text) {
  let j = null;
  try { j = JSON.parse(String(text).replace(/^\uFEFF/, '')); } catch (e) { /* নিচে */ }
  if (!j || j.kind !== KIND || j.v !== 1 || !Array.isArray(j.items)) throw new Error('এটা SmartDM-এর ব্যাকআপ ফাইল নয়');
  return { settings: cleanSettings(j.settings), items: j.items.map(cleanItem).filter(Boolean) };
}

module.exports = { make, read, cleanItem, cleanSettings };
