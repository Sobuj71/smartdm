// SmartDM Web-এর ভেতরের কাজগুলো। index.js শুধু Worker আর Durable Object এক্সপোর্ট করে,
// কারণ Workers runtime মূল ফাইলের প্রতিটা এক্সপোর্টকে হ্যান্ডলার ধরে নেয়।
import { validPing, call } from './stats.js';

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';

export function isPrivateHost(h) {
  h = (h || '').toLowerCase();
  if (!h || h === 'localhost' || h.endsWith('.localhost') || h.endsWith('.local') || h.endsWith('.internal') || h.endsWith('.lan')) return true;
  if (h.includes(':')) return true; // IPv6 লিটারেল বন্ধ
  const m = /^(\d+)\.(\d+)\.(\d+)\.(\d+)$/.exec(h);
  if (m) {
    const a = +m[1], b = +m[2];
    return a === 0 || a === 10 || a === 127 || (a === 169 && b === 254) || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168) || (a === 100 && b >= 64 && b <= 127) || a >= 224;
  }
  return false;
}

export function parseTarget(raw) {
  let t;
  try { t = new URL(raw); } catch (e) { return null; }
  if (!/^https?:$/.test(t.protocol)) return null;
  if (t.port && !['80', '443'].includes(t.port)) return null;
  if (t.username || t.password) return null;
  if (isPrivateHost(t.hostname)) return null;
  return t;
}

export function sanitize(name) {
  return (name || '').replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_').replace(/^\.+/, '').trim().slice(0, 180);
}

function nameFrom(headers, url) {
  const cd = headers.get('content-disposition') || '';
  let m = /filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)/i.exec(cd);
  if (m) { try { return sanitize(decodeURIComponent(m[1])); } catch (e) { /* ignore */ } }
  m = /filename\s*=\s*"?([^";]+)"?/i.exec(cd);
  if (m) return sanitize(m[1]);
  try { const b = decodeURIComponent(new URL(url).pathname.split('/').pop() || ''); if (b) return sanitize(b); } catch (e) { /* ignore */ }
  return 'download';
}

export const json = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' } });

export function crossSite(req) { return (req.headers.get('Sec-Fetch-Site') || '') === 'cross-site'; }

export async function probe(target) {
  const res = await fetch(target.href, { headers: { 'User-Agent': UA, Range: 'bytes=0-0', 'Accept-Encoding': 'identity' }, redirect: 'follow' });
  if (res.status >= 400) { await res.body?.cancel(); return { error: `সার্ভার ত্রুটি: HTTP ${res.status}` }; }
  let size = 0, resumable = false;
  if (res.status === 206) { const m = /\/(\d+)$/.exec(res.headers.get('content-range') || ''); if (m) { size = +m[1]; resumable = true; } }
  else { size = +res.headers.get('content-length') || 0; resumable = /bytes/i.test(res.headers.get('accept-ranges') || '') && size > 0; }
  const out = { name: nameFrom(res.headers, res.url || target.href), size, resumable, type: res.headers.get('content-type') || '' };
  await res.body?.cancel();
  return out;
}

export async function proxy(req, target, nameOverride) {
  const h = { 'User-Agent': UA, 'Accept-Encoding': 'identity' };
  const range = req.headers.get('Range'); if (range && /^bytes=\d*-\d*$/.test(range)) h.Range = range;
  const ifr = req.headers.get('If-Range'); if (ifr && h.Range) h['If-Range'] = ifr;
  const up = await fetch(target.href, { headers: h, redirect: 'follow', method: req.method === 'HEAD' ? 'HEAD' : 'GET' });
  const out = new Headers();
  for (const k of ['content-type', 'content-length', 'content-range', 'accept-ranges', 'last-modified', 'etag']) { const v = up.headers.get(k); if (v) out.set(k, v); }
  if (!out.has('accept-ranges')) out.set('accept-ranges', 'bytes');
  const name = sanitize(nameOverride) || nameFrom(up.headers, up.url || target.href);
  out.set('Content-Disposition', `attachment; filename*=UTF-8''${encodeURIComponent(name)}`);
  out.set('Cache-Control', 'no-store');
  out.set('X-Content-Type-Options', 'nosniff');
  return new Response(up.body, { status: up.status, headers: out });
}

// Android APK: GitHub Release-এর ফাইল নিজের সাইটের ঠিকানা দিয়ে দেওয়া হয়, যাতে ফোনে GitHub লিংক না খুললেও নামে
export const APK = {
  '/api/android': { file: 'SmartDM-Android.apk' },
  '/api/android32': { file: 'SmartDM-Android-32bit.apk' },
};
export const RELEASE_BASE = 'https://github.com/Sobuj71/smartdm/releases/latest/download/';

// Cloudflare R2: প্রতিটা নতুন Release-এ GitHub Actions একই নামে নতুন ফাইল তোলে আর বাকি সব মুছে দেয়, তাই R2-তে শুধু সবশেষ ফাইল থাকে
export const FILES = {
  '/api/windows': { file: 'SmartDM-Setup.exe', type: 'application/vnd.microsoft.portable-executable' },
  '/api/android': { file: 'SmartDM-Android.apk', type: 'application/vnd.android.package-archive' },
  '/api/android32': { file: 'SmartDM-Android-32bit.apk', type: 'application/vnd.android.package-archive' },
};

function parseRange(h, size) {
  const m = /^bytes=(\d*)-(\d*)$/.exec(h || ''); if (!m || (!m[1] && !m[2])) return null;
  let start, end;
  if (!m[1]) { const n = +m[2]; if (!n) return null; start = Math.max(0, size - n); end = size - 1; }
  else { start = +m[1]; end = m[2] ? Math.min(+m[2], size - 1) : size - 1; }
  if (start > end || start >= size) return 'bad';
  return { offset: start, length: end - start + 1, end };
}

// R2-তে ফাইল থাকলে সেখান থেকে (Range সহ), না থাকলে null
export async function fromR2(req, env, f, u) {
  if (!env || !env.FILES) return null;
  const head = await env.FILES.head(f.file); if (!head) return null;
  const size = head.size, version = (head.customMetadata && head.customMetadata.version) || '';
  if (u.searchParams.has('check')) return json({ ok: true, size, version, from: 'r2' });
  const h = new Headers({ 'Content-Type': f.type, 'Accept-Ranges': 'bytes', 'Content-Disposition': `attachment; filename="${f.file}"`, 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff', ETag: head.httpEtag });
  if (req.method === 'HEAD') { h.set('Content-Length', String(size)); return new Response(null, { status: 200, headers: h }); }
  const r = parseRange(req.headers.get('Range'), size);
  if (r === 'bad') { h.set('Content-Range', `bytes */${size}`); return new Response(null, { status: 416, headers: h }); }
  const obj = await env.FILES.get(f.file, r ? { range: { offset: r.offset, length: r.length } } : undefined);
  if (!obj) return null;
  if (r) { h.set('Content-Range', `bytes ${r.offset}-${r.end}/${size}`); h.set('Content-Length', String(r.length)); return new Response(obj.body, { status: 206, headers: h }); }
  h.set('Content-Length', String(size));
  return new Response(obj.body, { status: 200, headers: h });
}

export async function android(req, u) {
  const a = APK[u.pathname];
  const target = new URL(RELEASE_BASE + a.file);
  if (u.searchParams.has('check')) {
    try {
      const r = await fetch(target.href, { method: 'HEAD', headers: { 'User-Agent': UA }, redirect: 'follow' });
      return json({ ok: r.ok, size: +r.headers.get('content-length') || 0 });
    } catch (e) { return json({ ok: false, size: 0 }); }
  }
  const res = await proxy(req, target, a.file);
  if (res.status === 404) {
    await res.body?.cancel();
    return new Response(null, { status: 302, headers: { Location: '/#android', 'Cache-Control': 'no-store' } });
  }
  const h = new Headers(res.headers);
  h.set('Content-Type', 'application/vnd.android.package-archive');
  return new Response(res.body, { status: res.status, headers: h });
}

// হিসাবের Durable Object; না থাকলে (লোকাল টেস্ট) চুপচাপ বাদ
export function statsStub(env) { try { return env && env.STATS ? env.STATS.get(env.STATS.idFromName('main')) : null; } catch (e) { return null; } }
export const later = (ctx, p) => { const q = Promise.resolve(p).catch(() => {}); if (ctx && ctx.waitUntil) ctx.waitUntil(q); return q; };
// একটা ডাউনলোড একবারই গোনা হয়: HEAD, ?check আর মাঝখান থেকে চালু (Range 0 নয়) বাদ
export function countable(req, u) {
  if (req.method !== 'GET' || u.searchParams.has('check')) return false;
  const r = req.headers.get('Range'); return !r || /^bytes=0-/.test(r);
}
export const DL_KIND = { '/api/windows': 'windows', '/api/android': 'android', '/api/android32': 'android32' };
const bearer = (req) => (/^Bearer\s+(\S+)$/.exec(req.headers.get('Authorization') || '') || [])[1] || '';

export async function statsApi(req, env, ctx, u) {
  const st = statsStub(env);
  if (u.pathname === '/api/hit') {
    if (req.method !== 'POST' || crossSite(req)) return new Response(null, { status: 204 });
    if (st) later(ctx, call(st, 'hit', { ip: req.headers.get('CF-Connecting-IP') || '', ua: (req.headers.get('User-Agent') || '').slice(0, 300), country: (req.cf && req.cf.country) || '' }));
    return new Response(null, { status: 204, headers: { 'Cache-Control': 'no-store' } });
  }
  if (u.pathname === '/api/ping') {
    if (req.method !== 'POST') return json({ error: 'method' }, 405);
    const raw = await req.text(); if (raw.length > 1000) return json({ error: 'বড়' }, 413);
    let j = null; try { j = validPing(JSON.parse(raw)); } catch (e) { /* ignore */ }
    if (!j) return json({ error: 'ভুল তথ্য' }, 400);
    if (st) await call(st, 'ping', j);
    return json({ ok: true });
  }
  if (!st) return json({ error: 'হিসাব চালু নেই' }, 503);
  if (crossSite(req)) return json({ error: 'অন্য সাইট থেকে ব্যবহার করা যাবে না' }, 403);
  if (u.pathname === '/api/stats/status') return json(await call(st, 'status', !!(env && env.STATS_PASSWORD)));
  if (u.pathname === '/api/stats/login') {
    if (req.method !== 'POST') return json({ error: 'method' }, 405);
    let b = {}; try { b = await req.json(); } catch (e) { /* ignore */ }
    const r = await call(st, 'login', b && b.password, (env && env.STATS_PASSWORD) || '');
    return r.error ? json({ error: r.error }, r.status) : json({ token: r.token });
  }
  if (u.pathname === '/api/stats/logout') { await call(st, 'logout', bearer(req)); return json({ ok: true }); }
  if (u.pathname === '/api/stats') {
    if (!(env && env.STATS_PASSWORD)) return json({ error: 'হিসাবের পাতা এখনো বন্ধ' }, 503);
    if (!(await call(st, 'valid', bearer(req)))) return json({ error: 'লগইন দরকার' }, 401);
    return json(await call(st, 'report'));
  }
  return json({ error: 'not found' }, 404);
}

