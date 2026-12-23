// লগইন/Cloudflare-সুরক্ষিত ফাইল: ব্রাউজারের UA, বিকল্প (Chromium) সংযোগ, অন্য সাইটে কুকি না যাওয়া, /check আর এক্সটেনশনের আচরণ
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto'), vm = require('vm');
const assert = require('assert');
const engine = require('../src/engine');
const { DownloadManager, startApi, setBrowserUA, getBrowserUA, setAltOpener, open } = engine;

const SIZE = 5 * 1024 * 1024 + 77;
const data = crypto.randomBytes(SIZE);
const hash = (b) => crypto.createHash('sha256').update(b).digest('hex');
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36';
const seen = [];
// নকল "Cloudflare": x-chromium হেডার ছাড়া অনুরোধে যাচাই পাতা (Node-এর সংযোগ), থাকলে আসল ফাইল (ব্রাউজারের মতো সংযোগ)
const srv = http.createServer((req, res) => {
  seen.push({ url: req.url, ua: req.headers['user-agent'], cookie: req.headers.cookie || '', referer: req.headers.referer || '', alt: !!req.headers['x-chromium'] });
  if (req.url.startsWith('/page')) { res.writeHead(200, { 'Content-Type': 'text/html' }); return res.end('<html>login</html>'); }
  if (req.url.startsWith('/deny')) { res.writeHead(403, { 'Content-Type': 'text/plain' }); return res.end('no'); }
  if (req.url.startsWith('/jump-other')) { res.writeHead(302, { Location: `http://localhost:${srv.address().port}/plain.bin` }); return res.end(); }
  if (req.url.startsWith('/jump-same')) { res.writeHead(302, { Location: '/plain.bin' }); return res.end(); }
  if (req.url.startsWith('/plain')) { res.writeHead(200, { 'Content-Length': 10, 'Content-Type': 'application/octet-stream' }); return res.end('0123456789'); }
  if (req.url.startsWith('/cf') && (!req.headers['x-chromium'] || req.headers.cookie !== 'sess=abc')) {
    res.writeHead(403, { Server: 'cloudflare', 'cf-mitigated': 'challenge', 'Content-Type': 'text/html' }); return res.end('<html>Just a moment...</html>');
  }
  const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
  const s = m ? +m[1] : 0, e = m && m[2] ? +m[2] : SIZE - 1;
  const h = { 'Accept-Ranges': 'bytes', 'Content-Length': e - s + 1, 'Content-Type': 'application/x-msdownload', 'Content-Disposition': 'attachment; filename="BDTV Pro.exe"', Server: 'cloudflare' };
  if (m) h['Content-Range'] = `bytes ${s}-${e}/${SIZE}`;
  res.writeHead(m ? 206 : 200, h); res.end(data.subarray(s, e + 1));
});
const wait = (f, ms = 30000) => new Promise((ok, no) => { const t0 = Date.now(); const iv = setInterval(() => { if (f()) { clearInterval(iv); ok(); } else if (Date.now() - t0 > ms) { clearInterval(iv); no(new Error('timeout')); } }, 50); });
// বিকল্প সংযোগের নকল: একই অনুরোধ, শুধু "ব্রাউজারের মতো" চিহ্ন দিয়ে (আসল অ্যাপে এটা Electron-এর Chromium net)
let altCalls = 0;
const fakeAlt = (url, { method, headers }) => new Promise((resolve, reject) => {
  altCalls++;
  const u = new URL(url);
  const q = http.request({ hostname: u.hostname, port: u.port, path: u.pathname + u.search, method, headers: { ...headers, 'x-chromium': '1' } }, resolve);
  q.on('error', reject); q.end();
});

(async () => {
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const base = `http://127.0.0.1:${srv.address().port}`;
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-login-'));
  const dm = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: path.join(tmp, 'dl') });

  // ১. এক্সটেনশনের পাঠানো ব্রাউজারের UA সব অনুরোধে যায়; ভুল UA নেওয়া হয় না
  setBrowserUA('evil\r\nX: 1'); assert.notStrictEqual(getBrowserUA(), 'evil\r\nX: 1');
  setBrowserUA(UA); assert.strictEqual(getBrowserUA(), UA);
  (await open(base + '/plain.bin')).resume();
  assert.strictEqual(seen.pop().ua, UA);
  console.log('PASS browser user-agent is used');

  // ২. বিকল্প সংযোগ না থাকলে: যাচাই পাতায় পরিষ্কার ত্রুটি
  let it = await dm.add({ url: base + '/cf/file', cookie: 'sess=abc', referrer: 'https://claude.ai/chat/x' });
  await wait(() => dm.items.get(it.id).status === 'error');
  assert.match(dm.items.get(it.id).error, /Cloudflare/);
  console.log('PASS challenge page gives a clear error:', dm.items.get(it.id).error);

  // ৩. বিকল্প সংযোগ থাকলে: আটকে যাওয়া ফাইল ঠিকঠাক নামে, কুকি আর রেফারার যায়, কয়েকটা অংশে
  setAltOpener(fakeAlt); seen.length = 0;
  it = await dm.add({ url: base + '/cf/file', cookie: 'sess=abc', referrer: 'https://claude.ai/chat/x' });
  await wait(() => ['done', 'error'].includes(dm.items.get(it.id).status));
  const done = dm.items.get(it.id);
  assert.strictEqual(done.status, 'done', done.error);
  assert.strictEqual(done.filename, 'BDTV Pro.exe');
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', done.filename))), hash(data));
  assert.ok(done.segments.length > 1, 'multi-segment');
  const viaAlt = seen.filter((x) => x.alt);
  assert.ok(viaAlt.length >= done.segments.length);
  assert.ok(viaAlt.every((x) => x.cookie === 'sess=abc' && x.referer === 'https://claude.ai/chat/x' && x.ua === UA));
  assert.ok(seen.filter((x) => !x.alt).length <= 1, 'after the first block, the site goes straight to the alternate connection');
  console.log('PASS blocked file downloads through the alternate connection:', done.segments.length, 'parts,', altCalls, 'alt requests');

  // ৪. সত্যিকারের "অনুমতি নেই" (Cloudflare নয়): পরিষ্কার ত্রুটি
  setAltOpener(null);
  it = await dm.add({ url: base + '/deny' });
  await wait(() => dm.items.get(it.id).status === 'error');
  assert.match(dm.items.get(it.id).error, /লগইন বা অনুমতি/);
  console.log('PASS 403 gives a login/permission message');

  // ৫. অন্য সাইটে রিডাইরেক্ট হলে কুকি যায় না, একই সাইটে যায়
  seen.length = 0;
  (await open(base + '/jump-other', { headers: { Cookie: 'sess=abc' } })).resume();
  assert.strictEqual(seen[1].cookie, '');
  seen.length = 0;
  (await open(base + '/jump-same', { headers: { Cookie: 'sess=abc' } })).resume();
  assert.strictEqual(seen[1].cookie, 'sess=abc');
  console.log('PASS cookie stays on its own site across redirects');

  // ৬. /check: ফাইল হলে হ্যাঁ, লগইন পাতা বা আটকালে না
  setAltOpener(fakeAlt);
  const api = await startApi(dm, { port: 0 }); const ap = api.address().port;
  const check = (body, extra = {}) => new Promise((r) => { const q = http.request({ host: '127.0.0.1', port: ap, path: '/check', method: 'POST', headers: { 'x-smartdm': '1', origin: 'chrome-extension://abc', ...extra } }, (s) => { let b = ''; s.on('data', (d) => (b += d)); s.on('end', () => r(JSON.parse(b))); }); q.end(JSON.stringify(body)); });
  let c = await check({ url: base + '/cf/file2', cookie: 'sess=abc', mime: 'application/x-msdownload', filename: 'BDTV Pro.exe' }, { 'x-smartdm-ua': UA });
  assert.ok(c.ok, JSON.stringify(c)); assert.strictEqual(c.size, SIZE);
  c = await check({ url: base + '/cf/file3', cookie: 'wrong=1', mime: 'application/x-msdownload' });
  assert.ok(!c.ok); assert.match(c.error, /Cloudflare|লগইন/);
  c = await check({ url: base + '/page', mime: 'application/zip', filename: 'a.zip' });
  assert.ok(!c.ok); assert.match(c.error, /ওয়েব পাতা/);
  c = await check({ url: base + '/page', mime: 'text/html', filename: 'a.html' });
  assert.ok(c.ok);
  c = await check({ url: 'blob:https://claude.ai/1' });
  assert.ok(!c.ok);
  console.log('PASS /check says whether SmartDM can take the file');
  api.close();

  // ৬খ. এক্সটেনশনের ভার্সন: Origin ছাড়া GET (Chrome এক্সটেনশন এমনই পাঠায়) আর হেডারে ভার্সন, দুটোই ধরা পড়ে
  const vers = []; const api3 = await startApi(dm, { port: 0, onExtension: (v) => vers.push(v) }); const ap3 = api3.address().port;
  const hit = (p, headers, method = 'GET', body) => new Promise((r) => { const q = http.request({ host: '127.0.0.1', port: ap3, path: p, method, headers }, (s) => { s.resume(); s.on('end', () => r(s.statusCode)); }); q.end(body); });
  assert.strictEqual(await hit('/ping?v=1.1.9', { 'x-smartdm': '1' }), 200);
  await hit('/add', { 'x-smartdm': '1', origin: 'chrome-extension://abc', 'x-smartdm-ver': '1.1.9' }, 'POST', JSON.stringify({ url: base + '/plain.bin' }));
  assert.strictEqual(await hit('/ping', { 'x-smartdm': '1', origin: 'https://evil.example' }), 403);
  assert.deepStrictEqual(vers, ['1.1.9', '1.1.9']);
  api3.close();
  console.log('PASS extension version is read from origin-less pings and the version header');

  // ৭. এক্সটেনশন: অ্যাপ না পারলে Chrome-এর ডাউনলোড বাতিল হয় না; পুরনো অ্যাপে (/check নেই) আগের মতো
  const src = fs.readFileSync(path.join(__dirname, '..', 'extension', 'background.js'), 'utf8');
  const run = (checkReply) => {
    let created; const sent = [], cancelled = [], hdrs = [];
    const ev = () => ({ addListener() {} });
    const chrome = {
      runtime: { onInstalled: ev(), onStartup: ev(), onMessage: ev(), getManifest: () => ({ version: 'x' }) },
      contextMenus: { onClicked: ev(), create() {} }, tabs: { onRemoved: ev(), onUpdated: ev() },
      webRequest: { onHeadersReceived: ev() },
      downloads: { onCreated: { addListener(f) { created = f; } }, cancel(id, cb) { cancelled.push(id); cb && cb(); }, erase() {} },
      storage: { local: { get: async () => ({ capture: true }), set() {} }, session: { get: async () => ({}), set: async () => {}, remove() {} } },
      cookies: { getAll: async () => [{ name: 'sess', value: 'abc' }] }, action: { setBadgeText() {}, setBadgeBackgroundColor() {} },
    };
    const fetch = async (u, o) => {
      hdrs.push(o && o.headers);
      if (String(u).includes('/check')) return checkReply === 404 ? { status: 404, ok: false, json: async () => ({ ok: false }) } : { status: 200, ok: true, json: async () => checkReply };
      if (String(u).includes('/add')) sent.push(JSON.parse(o.body));
      return { status: 200, ok: true, json: async () => ({ ok: true }) };
    };
    vm.runInNewContext(src, { chrome, fetch, URL, Date, setTimeout, clearTimeout, AbortController, console, JSON, navigator: { userAgent: UA } });
    return { go: (item) => created(item), sent, cancelled, hdrs };
  };
  const item = { id: 9, url: 'https://claude.ai/api/x/download', state: 'in_progress', startTime: new Date().toISOString(), filename: 'C:\\Users\\me\\Downloads\\BDTV Pro.exe', mime: 'application/x-msdownload', referrer: 'https://claude.ai/chat/1' };
  let e1 = run({ ok: false, error: 'Cloudflare' }); await e1.go(item);
  assert.deepStrictEqual(e1.sent, []); assert.deepStrictEqual(e1.cancelled, []);
  let e2 = run({ ok: true }); await e2.go(item);
  assert.strictEqual(e2.sent.length, 1); assert.strictEqual(e2.sent[0].cookie, 'sess=abc'); assert.strictEqual(e2.sent[0].filename, 'BDTV Pro.exe'); assert.deepStrictEqual(e2.cancelled, [9]);
  assert.ok(e2.hdrs.every((h) => h && h['X-SmartDM-UA'] === UA && h['X-SmartDM-Ver'] === 'x'));
  let e3 = run(404); await e3.go(item);
  assert.strictEqual(e3.sent.length, 1); assert.deepStrictEqual(e3.cancelled, [9]);
  console.log('PASS extension keeps Chrome downloading when SmartDM cannot take the file');

  dm.shutdown(); srv.close();
  console.log('ALL LOGIN-DOWNLOAD TESTS PASSED'); process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
