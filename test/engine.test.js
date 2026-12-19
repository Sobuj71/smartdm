const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto');
const { DownloadManager, startApi } = require('../src/engine');
const assert = require('assert');

const SIZE = 12 * 1024 * 1024 + 345;
const data = crypto.randomBytes(SIZE);
const hash = (b) => crypto.createHash('sha256').update(b).digest('hex');
let hits = 0;
const srv = http.createServer((req, res) => {
  if (req.url.startsWith('/redir')) { res.writeHead(302, { Location: '/file.bin' }); return res.end(); }
  if (req.url.startsWith('/norange')) { res.writeHead(200, { 'Content-Length': 500000 }); return res.end(data.subarray(0, 500000)); }
  hits++;
  const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
  const hdr = { 'Accept-Ranges': 'bytes', 'Content-Disposition': 'attachment; filename="test file.bin"' };
  const send = (s, e, code) => {
    const h = { ...hdr, 'Content-Length': e - s + 1 }; if (code === 206) h['Content-Range'] = `bytes ${s}-${e}/${SIZE}`;
    res.writeHead(code, h);
    let off = s; const iv = setInterval(() => { // থ্রটল: পজ টেস্টের জন্য
      if (off > e) { clearInterval(iv); return res.end(); }
      const n = Math.min(256 * 1024, e - off + 1); res.write(data.subarray(off, off + n)); off += n;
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

  dm2.shutdown(); srv.close(); bad.close(); api.close();
  console.log('ALL TESTS PASSED'); process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
