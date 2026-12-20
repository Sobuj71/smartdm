// SmartDM Web: ডাউনলোড প্রক্সি (Range সাপোর্টসহ) + স্ট্যাটিক সাইট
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

const json = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' } });

function crossSite(req) { return (req.headers.get('Sec-Fetch-Site') || '') === 'cross-site'; }

async function probe(target) {
  const res = await fetch(target.href, { headers: { 'User-Agent': UA, Range: 'bytes=0-0', 'Accept-Encoding': 'identity' }, redirect: 'follow' });
  if (res.status >= 400) { await res.body?.cancel(); return { error: `সার্ভার ত্রুটি: HTTP ${res.status}` }; }
  let size = 0, resumable = false;
  if (res.status === 206) { const m = /\/(\d+)$/.exec(res.headers.get('content-range') || ''); if (m) { size = +m[1]; resumable = true; } }
  else { size = +res.headers.get('content-length') || 0; resumable = /bytes/i.test(res.headers.get('accept-ranges') || '') && size > 0; }
  const out = { name: nameFrom(res.headers, res.url || target.href), size, resumable, type: res.headers.get('content-type') || '' };
  await res.body?.cancel();
  return out;
}

async function proxy(req, target, nameOverride) {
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

async function android(req, u) {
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

export default {
  async fetch(req, env) {
    const u = new URL(req.url);
    if (FILES[u.pathname]) {
      if (!['GET', 'HEAD'].includes(req.method)) return json({ error: 'method' }, 405);
      try { const r = await fromR2(req, env, FILES[u.pathname], u); if (r) return r; } catch (e) { /* R2-তে সমস্যা হলে GitHub থেকে */ }
      if (APK[u.pathname]) { try { return await android(req, u); } catch (e) { return json({ error: 'সংযোগ ব্যর্থ: ' + (e.message || e) }, 502); } }
      if (u.searchParams.has('check')) return json({ ok: false, size: 0, from: 'github' });
      return new Response(null, { status: 302, headers: { Location: RELEASE_BASE + FILES[u.pathname].file, 'Cache-Control': 'no-store' } });
    }
    if (u.pathname === '/api/probe' || u.pathname === '/api/dl') {
      if (!['GET', 'HEAD'].includes(req.method)) return json({ error: 'method' }, 405);
      if (crossSite(req)) return json({ error: 'অন্য সাইট থেকে ব্যবহার করা যাবে না' }, 403);
      const target = parseTarget(u.searchParams.get('url') || '');
      if (!target) return json({ error: 'লিংক সঠিক নয় বা অনুমতি নেই' }, 400);
      try {
        if (u.pathname === '/api/probe') { const r = await probe(target); return r.error ? json(r, 502) : json(r); }
        return await proxy(req, target, u.searchParams.get('name') || '');
      } catch (e) { return json({ error: 'সংযোগ ব্যর্থ: ' + (e.message || e) }, 502); }
    }
    if (u.pathname === '/api/health') return json({ ok: true, app: 'SmartDM Web' });
    return env && env.ASSETS ? env.ASSETS.fetch(req) : new Response('Not found', { status: 404 });
  },
};
