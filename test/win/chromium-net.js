// Electron-এর ভেতরে চালানো হয় (npx electron test/win/chromium-net.js): আসল Chromium নেটওয়ার্ক দিয়ে বিকল্প সংযোগ পরীক্ষা।
// নকল "Cloudflare" সার্ভার Node-এর সংযোগ আটকায় (Accept-Encoding ছাড়া অনুরোধ), Chromium-এরটা ছাড়ে।
const { app, net, session } = require('electron');
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto');
const { DownloadManager, setAltOpener, setBrowserUA, open } = require('../../src/engine');
const { makeChromiumOpener } = require('../../src/chromium-net');

const SIZE = 9 * 1024 * 1024 + 123;
const data = crypto.randomBytes(SIZE);
const hash = (b) => crypto.createHash('sha256').update(b).digest('hex');
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36';
const seen = [];
const srv = http.createServer((req, res) => {
  const chromium = !!req.headers['accept-encoding'];
  seen.push({ url: req.url, chromium, ua: req.headers['user-agent'], cookie: req.headers.cookie || '', referer: req.headers.referer || '', ae: req.headers['accept-encoding'] || '', range: req.headers.range || '' });
  if (req.url.startsWith('/jump-other')) { res.writeHead(302, { Location: `http://localhost:${srv.address().port}/plain` }); return res.end(); }
  if (req.url.startsWith('/plain')) { res.writeHead(200, { 'Content-Length': 2 }); return res.end('ok'); }
  if (!chromium || req.headers.cookie !== 'sess=abc') { res.writeHead(403, { Server: 'cloudflare', 'cf-mitigated': 'challenge', 'Content-Type': 'text/html' }); return res.end('<html>Just a moment...</html>'); }
  if (req.url.startsWith('/jump')) { res.writeHead(302, { Location: '/file' }); return res.end(); }
  const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
  const s = m ? +m[1] : 0, e = m && m[2] ? +m[2] : SIZE - 1;
  const h = { 'Accept-Ranges': 'bytes', 'Content-Length': e - s + 1, 'Content-Type': 'application/x-msdownload', 'Content-Disposition': 'attachment; filename="BDTV Pro.exe"' };
  if (m) h['Content-Range'] = `bytes ${s}-${e}/${SIZE}`;
  res.writeHead(m ? 206 : 200, h);
  const slow = req.url.startsWith('/file2');
  let off = s; const iv = setInterval(() => { if (off > e) { clearInterval(iv); return res.end(); } const n = Math.min(slow ? 32 * 1024 : 128 * 1024, e - off + 1); res.write(data.subarray(off, off + n)); off += n; }, slow ? 20 : 5);
  res.on('close', () => clearInterval(iv));
});
const wait = (f, ms = 60000) => new Promise((ok, no) => { const t0 = Date.now(); const iv = setInterval(() => { if (f()) { clearInterval(iv); ok(); } else if (Date.now() - t0 > ms) { clearInterval(iv); no(new Error('timeout')); } }, 50); });
const got = (i) => (i.segments || []).reduce((a, g) => a + g.downloaded, 0);
const check = (cond, msg) => { if (!cond) throw new Error('FAIL ' + msg); console.log('PASS ' + msg); };

app.whenReady().then(async () => {
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const base = `http://127.0.0.1:${srv.address().port}`;
  setBrowserUA(UA);
  setAltOpener(makeChromiumOpener(net, { session: session.fromPartition('smartdm-net-test') }));
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-cr-'));
  const dm = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: path.join(tmp, 'dl') });

  const it = await dm.add({ url: base + '/jump', cookie: 'sess=abc', referrer: 'https://claude.ai/chat/1' });
  await wait(() => ['done', 'error'].includes(dm.items.get(it.id).status));
  const d = dm.items.get(it.id);
  check(d.status === 'done', 'blocked file finishes through Chromium (' + (d.error || d.status) + ')');
  check(d.filename === 'BDTV Pro.exe', 'file name from the server: ' + d.filename);
  check(hash(fs.readFileSync(path.join(tmp, 'dl', d.filename))) === hash(data), 'file bytes match');
  const cr = seen.filter((x) => x.chromium);
  check(d.segments.length > 1 && cr.filter((x) => x.range).length >= d.segments.length, d.segments.length + ' parts with Range through Chromium');
  check(cr.every((x) => x.cookie === 'sess=abc'), 'cookie sent through Chromium');
  check(cr.every((x) => x.ua === UA), 'browser user-agent sent through Chromium');
  check(cr.every((x) => /identity/.test(x.ae)), 'no compression asked: ' + cr[0].ae);
  console.log('INFO referer through Chromium:', JSON.stringify(cr[0].referer));
  check(seen.filter((x) => !x.chromium).length <= 1, 'after the first block, the site goes straight to Chromium');

  // অন্য সাইটে রিডাইরেক্ট: কুকি যায় না
  seen.length = 0;
  const r = await open(base + '/jump-other', { headers: { Cookie: 'sess=abc' } }); r.resume();
  console.log('INFO redirect requests:', JSON.stringify(seen.map((x) => [x.url, x.chromium, x.cookie])));
  check(seen.filter((x) => x.url === '/plain').every((x) => x.cookie === ''), 'cookie not sent to another site after redirect');

  // থামানো (pause) হলে Chromium অনুরোধ বন্ধ হয়
  const it2 = await dm.add({ url: base + '/file2', cookie: 'sess=abc' });
  await wait(() => dm.items.get(it2.id).status === 'downloading' && got(dm.items.get(it2.id)) > 0);
  dm.pause(it2.id);
  await new Promise((r2) => setTimeout(r2, 800));
  const a = got(dm.items.get(it2.id)); await new Promise((r2) => setTimeout(r2, 1200));
  check(dm.items.get(it2.id).status === 'paused' && got(dm.items.get(it2.id)) === a, 'pause stops the Chromium download');
  dm.resume(it2.id);
  await wait(() => ['done', 'error'].includes(dm.items.get(it2.id).status));
  const d2 = dm.items.get(it2.id);
  check(d2.status === 'done' && hash(fs.readFileSync(path.join(tmp, 'dl', d2.filename))) === hash(data), 'resume finishes with matching bytes');

  dm.shutdown(); srv.close();
  console.log('ALL CHROMIUM NET TESTS PASSED');
  app.exit(0);
}).catch((e) => { console.error(e); app.exit(1); });
