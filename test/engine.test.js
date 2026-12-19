const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto');
const { DownloadManager, startApi, setProxy, expandBatch } = require('../src/engine');
const assert = require('assert');

const SIZE = 12 * 1024 * 1024 + 345;
const data = crypto.randomBytes(SIZE);
const hash = (b) => crypto.createHash('sha256').update(b).digest('hex');
let hits = 0;
const srv = http.createServer((req, res) => {
  if (req.url.startsWith('/redir')) { res.writeHead(302, { Location: '/file.bin' }); return res.end(); }
  if (req.url.startsWith('/auth')) { if (req.headers.authorization !== 'Basic ' + Buffer.from('sobuj:pw').toString('base64')) { res.writeHead(401); return res.end(); } res.writeHead(200, { 'Content-Length': 1000 }); return res.end(data.subarray(0, 1000)); }
  if (req.url.startsWith('/gone')) { res.writeHead(403); return res.end(); }
  if (req.url.startsWith('/norange')) { res.writeHead(200, { 'Content-Length': 500000 }); return res.end(data.subarray(0, 500000)); }
  hits++;
  const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
  const hdr = { 'Accept-Ranges': 'bytes', 'Content-Disposition': 'attachment; filename="test file.bin"' };
  const send = (s, e, code) => {
    const h = { ...hdr, 'Content-Length': e - s + 1 }; if (code === 206) h['Content-Range'] = `bytes ${s}-${e}/${SIZE}`;
    res.writeHead(code, h);
    const slow = req.url.startsWith('/slow') && s === 0; // প্রথম অংশ ধীর: ডায়নামিক ভাগ পরীক্ষার জন্য
    let off = s; const iv = setInterval(() => { // থ্রটল: পজ টেস্টের জন্য
      if (off > e) { clearInterval(iv); return res.end(); }
      const n = Math.min(slow ? 16 * 1024 : 256 * 1024, e - off + 1); res.write(data.subarray(off, off + n)); off += n;
    }, 20);
    res.on('close', () => clearInterval(iv));
  };
  if (m) send(+m[1], m[2] ? +m[2] : SIZE - 1, 206); else send(0, SIZE - 1, 200);
});
const wait = (f, ms = 30000) => new Promise((ok, no) => { const t0 = Date.now(); const iv = setInterval(() => { if (f()) { clearInterval(iv); ok(); } else if (Date.now() - t0 > ms) { clearInterval(iv); no(new Error('timeout')); } }, 100); });

(async () => {
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const base = `http://127.0.0.1:${srv.address().port}`;
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-'));
  const dm = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: path.join(tmp, 'dl') });

  // 1) মাল্টি-সেগমেন্ট + রিডাইরেক্ট + ফাইলনাম
  let it = await dm.add({ url: base + '/redir' });
  await wait(() => dm.items.get(it.id).status === 'done');
  let f = path.join(tmp, 'dl', 'test file.bin');
  assert.strictEqual(hash(fs.readFileSync(f)), hash(data)); 
  assert.ok(dm.items.get(it.id).segments.length > 1, 'multi segment');
  console.log('PASS multi-segment, segments =', dm.items.get(it.id).segments.length);

  // 2) একই নামে আবার -> unique নাম
  it = await dm.add({ url: base + '/file.bin' });
  await wait(() => dm.items.get(it.id).status === 'done');
  assert.ok(fs.existsSync(path.join(tmp, 'dl', 'test file (1).bin')));
  console.log('PASS unique filename');

  // 3) pause / resume
  it = await dm.add({ url: base + '/file.bin', filename: 'p.bin' });
  await wait(() => dm.items.get(it.id).segments && dm.items.get(it.id).segments.reduce((s, g) => s + g.downloaded, 0) > 2e6);
  dm.pause(it.id);
  await new Promise((r) => setTimeout(r, 500));
  const mid = dm.items.get(it.id).segments.reduce((s, g) => s + g.downloaded, 0);
  assert.strictEqual(dm.items.get(it.id).status, 'paused');
  assert.ok(mid > 0 && mid < SIZE);
  await new Promise((r) => setTimeout(r, 600));
  assert.strictEqual(dm.items.get(it.id).segments.reduce((s, g) => s + g.downloaded, 0), mid, 'stopped while paused');
  dm.resume(it.id);
  await wait(() => dm.items.get(it.id).status === 'done');
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', 'p.bin'))), hash(data));
  console.log('PASS pause/resume, paused at', mid);

  // 4) অ্যাপ রিস্টার্ট থেকে resume
  it = await dm.add({ url: base + '/file.bin', filename: 'r.bin' });
  await wait(() => dm.items.get(it.id).segments && dm.items.get(it.id).segments.reduce((s, g) => s + g.downloaded, 0) > 2e6);
  dm.shutdown();
  const dm2 = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: path.join(tmp, 'dl') });
  assert.strictEqual(dm2.items.get(it.id).status, 'paused');
  dm2.resume(it.id);
  await wait(() => dm2.items.get(it.id).status === 'done');
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', 'r.bin'))), hash(data));
  console.log('PASS resume after restart');

  // 5) resume-অসমর্থিত সার্ভার
  it = await dm2.add({ url: base + '/norange', filename: 'n.bin' });
  await wait(() => dm2.items.get(it.id).status === 'done');
  assert.strictEqual(fs.statSync(path.join(tmp, 'dl', 'n.bin')).size, 500000);
  console.log('PASS no-range server');

  // 6) শিডিউল
  it = await dm2.add({ url: base + '/norange', filename: 's.bin', scheduledAt: Date.now() + 1500 });
  assert.strictEqual(dm2.items.get(it.id).status, 'scheduled');
  dm2._checkSchedule(); assert.strictEqual(dm2.items.get(it.id).status, 'scheduled');
  await new Promise((r) => setTimeout(r, 1700)); dm2._checkSchedule();
  await wait(() => dm2.items.get(it.id).status === 'done');
  console.log('PASS schedule');

  // 7) ত্রুটি (404) ও retry-তে error স্ট্যাটাস
  const bad = http.createServer((q, s) => { s.writeHead(404); s.end(); }); await new Promise((r) => bad.listen(0, '127.0.0.1', r));
  it = await dm2.add({ url: `http://127.0.0.1:${bad.address().port}/x` });
  await wait(() => dm2.items.get(it.id).status === 'error');
  console.log('PASS error status:', dm2.items.get(it.id).error);

  // 8) লোকাল API সিকিউরিটি
  const api = await startApi(dm2, { port: 0 }); const ap = api.address().port;
  const call = (opts, body) => new Promise((r) => { const q = http.request({ host: '127.0.0.1', port: ap, ...opts }, (s) => { let b = ''; s.on('data', (d) => (b += d)); s.on('end', () => r({ code: s.statusCode, b })); }); if (body) q.write(body); q.end(); });
  assert.strictEqual((await call({ path: '/ping' })).code, 403);
  assert.strictEqual((await call({ path: '/ping', headers: { 'x-smartdm': '1', origin: 'https://evil.com' } })).code, 403);
  assert.strictEqual((await call({ path: '/ping', headers: { 'x-smartdm': '1', origin: 'chrome-extension://abc' } })).code, 200);
  const r = await call({ path: '/add', method: 'POST', headers: { 'x-smartdm': '1', origin: 'chrome-extension://abc' } }, JSON.stringify({ url: base + '/norange', filename: 'api.bin' }));
  assert.strictEqual(r.code, 200);
  await wait(() => [...dm2.items.values()].some((i) => i.filename === 'api.bin' && i.status === 'done'));
  console.log('PASS local API + origin check');

  if (process.platform !== 'win32') { // নকল yt-dlp শেল-স্ক্রিপ্ট Windows-এ চলে না
  // 9) ভিডিও (নকল yt-dlp দিয়ে প্রোগ্রেস পার্সিং)
  const fake = path.join(tmp, 'fake-ytdlp.js');
  fs.writeFileSync(fake, `#!/usr/bin/env node
const a=process.argv; const dir=a[a.indexOf('-P')+1];
console.log('SDMTITLE My Video');
for (const p of [10,50,100]) console.log('SDM  '+p+'.0%|'+p*1000+'|100000|NA|5000.0');
require('fs').writeFileSync(dir+'/My Video.mp4','x'); console.log('SDMFILE '+dir+'/My Video.mp4');`);
  fs.chmodSync(fake, 0o755);
  dm2.settings.ytdlpPath = fake;
  it = await dm2.add({ url: 'https://example.com/watch?v=1', video: true });
  await wait(() => dm2.items.get(it.id).status === 'done');
  assert.strictEqual(dm2.items.get(it.id).filename, 'My Video.mp4');
  assert.strictEqual(dm2.items.get(it.id).percent, 100);
  console.log('PASS video (yt-dlp) flow');

  } else console.log('SKIP video test on Windows');

  // 10) স্পিড লিমিট
  dm2.settings.speedLimit = 4 * 1024 * 1024; dm2._next = 0;
  const t0 = Date.now();
  it = await dm2.add({ url: base + '/file.bin', filename: 'lim.bin' });
  await wait(() => dm2.items.get(it.id).status === 'done');
  const dt = (Date.now() - t0) / 1000;
  assert.ok(dt > 2.5, 'limited, took ' + dt);
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', 'lim.bin'))), hash(data));
  console.log('PASS speed limit, 12MB at 4MB/s took', dt.toFixed(1) + 's');


  // 11) ডায়নামিক সেগমেন্টেশন: ধীর অংশ ভাগ হয়ে নতুন কানেকশন পায়
  dm2.settings.speedLimit = 0; dm2.settings.maxSegments = 4;
  it = await dm2.add({ url: base + '/slow.bin', filename: 'dyn.bin' });
  await wait(() => dm2.items.get(it.id).status === 'done', 60000);
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', 'dyn.bin'))), hash(data));
  assert.ok(dm2.items.get(it.id).segments.length > 4, 'split happened: ' + dm2.items.get(it.id).segments.length);
  console.log('PASS dynamic segmentation, segments =', dm2.items.get(it.id).segments.length);

  // 12) Basic লগইন (ইউজার/পাসওয়ার্ড)
  it = await dm2.add({ url: base + '/auth', filename: 'auth.bin', user: 'sobuj', pass: 'pw' });
  await wait(() => ['done', 'error'].includes(dm2.items.get(it.id).status));
  assert.strictEqual(dm2.items.get(it.id).status, 'done');
  it = await dm2.add({ url: base.replace('http://', 'http://sobuj:pw@') + '/auth', filename: 'auth2.bin' });
  await wait(() => ['done', 'error'].includes(dm2.items.get(it.id).status));
  assert.strictEqual(dm2.items.get(it.id).status, 'done');
  console.log('PASS basic auth');

  // 13) HTTP প্রক্সি
  let proxied = 0;
  const px = http.createServer((q, s) => { proxied++; const u = new URL(q.url); const up = http.request({ host: u.hostname, port: u.port, path: u.pathname + u.search, headers: q.headers, method: q.method }, (r) => { s.writeHead(r.statusCode, r.headers); r.pipe(s); }); up.on('error', () => s.end()); up.end(); });
  await new Promise((r) => px.listen(0, '127.0.0.1', r));
  setProxy({ host: '127.0.0.1', port: px.address().port });
  it = await dm2.add({ url: base + '/norange', filename: 'px.bin' });
  await wait(() => ['done', 'error'].includes(dm2.items.get(it.id).status));
  assert.strictEqual(dm2.items.get(it.id).status, 'done'); assert.ok(proxied > 0, 'went through proxy');
  setProxy(null); px.close();
  console.log('PASS http proxy, requests =', proxied);

  // 14) কিউ: কিউতে রাখা, শিডিউলারের সময়ে শুরু, শেষ হলে queueDone
  let qDone = 0; dm2.on('queueDone', () => qDone++);
  const q1 = await dm2.add({ url: base + '/norange', filename: 'q1.bin', queue: true });
  const q2 = await dm2.add({ url: base + '/norange', filename: 'q2.bin', queue: true });
  assert.strictEqual(dm2.items.get(q1.id).status, 'scheduled'); assert.strictEqual(dm2.queueCount(), 2);
  dm2.settings.scheduler = { enabled: true, start: '03:15', stop: '', days: [0, 1, 2, 3, 4, 5, 6], afterDone: 'none' };
  dm2._checkSchedule(new Date(2026, 0, 5, 3, 14)); assert.strictEqual(dm2.items.get(q1.id).status, 'scheduled');
  dm2._checkSchedule(new Date(2026, 0, 5, 3, 15));
  await wait(() => dm2.items.get(q1.id).status === 'done' && dm2.items.get(q2.id).status === 'done');
  await wait(() => qDone === 1);
  console.log('PASS queue scheduler + queueDone');

  // 15) লিংক বদলানো (মেয়াদ শেষ হলে)
  it = await dm2.add({ url: base + '/gone', filename: 'ref.bin' });
  await wait(() => dm2.items.get(it.id).status === 'error');
  dm2.updateUrl(it.id, base + '/file.bin');
  await wait(() => dm2.items.get(it.id).status === 'done');
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', 'ref.bin'))), hash(data));
  assert.ok(dm2.findByUrl(base + '/file.bin'), 'duplicate check');
  console.log('PASS refresh link + duplicate check');

  // 16) ব্যাচ লিংক
  assert.deepStrictEqual(expandBatch('http://a/f[1-3].zip'), ['http://a/f1.zip', 'http://a/f2.zip', 'http://a/f3.zip']);
  assert.deepStrictEqual(expandBatch('http://a/p[08-10].jpg\nhttp://b/x[a-b]\nnot a link'), ['http://a/p08.jpg', 'http://a/p09.jpg', 'http://a/p10.jpg', 'http://b/xa', 'http://b/xb']);
  const br = await call({ path: '/batch', method: 'POST', headers: { 'x-smartdm': '1', origin: 'chrome-extension://abc' } }, JSON.stringify({ links: [{ url: base + '/a' }, { url: 'javascript:x' }] }));
  assert.strictEqual(br.code, 200);
  console.log('PASS batch');

  // 17) ব্রাউজার থেকে এলে আগে জিজ্ঞেস (onAsk)
  let asked = null; const api2 = await startApi(dm2, { port: 0, onAsk: (d) => { asked = d; return true; } }); const ap2 = api2.address().port;
  const before = dm2.items.size;
  const ar = await new Promise((r) => { const q = http.request({ host: '127.0.0.1', port: ap2, path: '/add', method: 'POST', headers: { 'x-smartdm': '1', origin: 'chrome-extension://abc' } }, (s) => { let b = ''; s.on('data', (d) => (b += d)); s.on('end', () => r(JSON.parse(b))); }); q.end(JSON.stringify({ url: base + '/file.bin', referrer: 'https://site/', cookie: 'a=1', video: true })); });
  assert.ok(ar.ok && ar.asked); assert.strictEqual(dm2.items.size, before); assert.strictEqual(asked.cookie, 'a=1'); assert.strictEqual(asked.video, true);
  api2.close();
  console.log('PASS ask-first from browser');

  dm2.shutdown(); srv.close(); bad.close(); api.close();
  console.log('ALL TESTS PASSED'); process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
