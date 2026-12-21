// নতুন সুবিধার টেস্ট: নেট ফিরলে নিজে চালু, ডেটার হিসাব ও দৈনিক সীমা, MP3, সাবটাইটেল, প্লেলিস্ট
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto');
const assert = require('assert');
const { DownloadManager, isNetErr, isPlaylistUrl, playlistOnly, parsePlaylist, subLangs } = require('../src/engine');

const SIZE = 6 * 1024 * 1024 + 77;
const data = crypto.randomBytes(SIZE);
const hash = (b) => crypto.createHash('sha256').update(b).digest('hex');
const wait = (f, ms = 30000) => new Promise((ok, no) => { const t0 = Date.now(); const iv = setInterval(() => { if (f()) { clearInterval(iv); ok(); } else if (Date.now() - t0 > ms) { clearInterval(iv); no(new Error('timeout')); } }, 50); });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function makeServer() {
  const socks = new Set();
  const srv = http.createServer((req, res) => {
    const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
    const s = m ? +m[1] : 0, e = m && m[2] ? +m[2] : SIZE - 1;
    const h = { 'Accept-Ranges': 'bytes', 'Content-Length': e - s + 1, 'Content-Disposition': 'attachment; filename="f.bin"' };
    if (m) h['Content-Range'] = `bytes ${s}-${e}/${SIZE}`;
    res.writeHead(m ? 206 : 200, h);
    let off = s; const iv = setInterval(() => { if (off > e) { clearInterval(iv); return res.end(); } const n = Math.min(64 * 1024, e - off + 1); res.write(data.subarray(off, off + n)); off += n; }, 15);
    res.on('close', () => clearInterval(iv));
  });
  srv.on('connection', (sk) => { socks.add(sk); sk.on('close', () => socks.delete(sk)); });
  srv.kill = () => new Promise((r) => { srv.close(() => r()); for (const sk of socks) sk.destroy(); });
  return srv;
}

(async () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdmf-'));

  // 1) ছোট সহায়ক ফাংশন
  assert.ok(isNetErr('getaddrinfo ENOTFOUND example.com'));
  assert.ok(isNetErr('ডাউনলোড ব্যর্থ: read ECONNRESET'));
  assert.ok(isNetErr('connect ECONNREFUSED 127.0.0.1:9'));
  assert.ok(!isNetErr('সার্ভার ত্রুটি: HTTP 404'));
  assert.ok(isPlaylistUrl('https://www.youtube.com/playlist?list=PL123'));
  assert.ok(isPlaylistUrl('https://www.youtube.com/watch?v=abc&list=PL123'));
  assert.ok(isPlaylistUrl('https://www.youtube.com/@someone/videos'));
  assert.ok(!isPlaylistUrl('https://www.youtube.com/watch?v=abc'));
  assert.ok(!isPlaylistUrl('https://www.facebook.com/watch?v=1'));
  assert.ok(playlistOnly('https://www.youtube.com/playlist?list=PL123'));
  assert.ok(!playlistOnly('https://www.youtube.com/watch?v=abc&list=PL123'));
  assert.deepStrictEqual(subLangs({ subtitles: { 'en-US': [] }, automatic_captions: { bn: [], fr: [], 'en-orig': [] } }), ['bn', 'en']);
  const pl = parsePlaylist({ title: 'P', playlist_count: 3, entries: [{ id: 'a1', url: 'a1', title: 'One' }, { url: 'https://www.youtube.com/watch?v=b2', title: 'Two' }, null, { _type: 'playlist', entries: [{ id: 'c3', title: 'Three' }] }] }, 10);
  assert.strictEqual(pl.count, 3); assert.strictEqual(pl.entries[0].url, 'https://www.youtube.com/watch?v=a1'); assert.strictEqual(pl.entries[2].title, 'Three');
  console.log('PASS helpers (net errors, playlist links, subtitles)');

  // 2) নেট চলে গেলে "ব্যর্থ" না হয়ে অপেক্ষা, নেট ফিরলে নিজে চালু হয়ে পুরো ফাইল ঠিকঠাক
  let srv = makeServer();
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const port = srv.address().port, base = `http://127.0.0.1:${port}`;
  const dm = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: path.join(tmp, 'dl') });
  dm.settings.retryDelay = 20;
  let it = await dm.add({ url: base + '/f.bin' });
  await wait(() => { const x = dm.items.get(it.id); return x.segments && x.segments.reduce((s, g) => s + g.downloaded, 0) > 1e6; });
  await srv.kill(); // নেট চলে গেল
  await wait(() => dm.items.get(it.id).status === 'waiting', 20000);
  assert.strictEqual(dm.items.get(it.id).wait, 'net');
  assert.ok(/নেট ফিরলে/.test(dm.items.get(it.id).error));
  let idle = 0; dm.on('idle', () => idle++);
  dm.retryNetNow(); await sleep(300);
  assert.strictEqual(dm.items.get(it.id).status, 'waiting', 'still offline, keeps waiting');
  srv = makeServer(); await new Promise((r) => srv.listen(port, '127.0.0.1', r)); // নেট ফিরল
  dm.retryNetNow();
  await wait(() => dm.items.get(it.id).status === 'done', 30000);
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', 'f.bin'))), hash(data));
  console.log('PASS net drop -> waits -> resumes by itself, file intact');

  // 3) ডেটার হিসাব
  const u1 = dm.getUsage();
  assert.ok(u1.today >= SIZE && u1.month >= SIZE, 'usage counted: ' + u1.today);
  console.log('PASS data usage counted, today =', u1.today);

  // 4) দৈনিক সীমা: সীমা শেষ হলে থামে, সীমা তুললে আবার চলে; আর ডেটা সীমায় থামলে "সব শেষ" ধরে কম্পিউটার বন্ধ হয় না
  idle = 0;
  dm.setCap(Math.ceil(u1.today / 1048576) + 2); // আর ~২ MB বাকি
  it = await dm.add({ url: base + '/f.bin', filename: 'cap.bin' });
  await wait(() => dm.items.get(it.id).status === 'waiting', 20000);
  assert.strictEqual(dm.items.get(it.id).wait, 'cap');
  assert.ok(dm.getUsage().capReached);
  const it2 = await dm.add({ url: base + '/f.bin', filename: 'cap2.bin' });
  await sleep(200);
  assert.strictEqual(dm.items.get(it2.id).status, 'waiting', 'new downloads wait too');
  assert.strictEqual(idle, 0, 'no idle event while waiting');
  dm.setCap(0);
  await wait(() => dm.items.get(it.id).status === 'done' && dm.items.get(it2.id).status === 'done', 30000);
  assert.strictEqual(hash(fs.readFileSync(path.join(tmp, 'dl', 'cap.bin'))), hash(data));
  const saved = JSON.parse(fs.readFileSync(path.join(tmp, 'data', 'usage.json'), 'utf8'));
  assert.ok(saved.dayBytes >= 3 * SIZE);
  console.log('PASS daily data cap holds and releases');

  if (process.platform !== 'win32') { // নকল yt-dlp স্ক্রিপ্ট Windows-এ সরাসরি চলে না
  // 5) MP3 আর সাবটাইটেল: yt-dlp-কে ঠিক আর্গুমেন্ট দেওয়া, সাবটাইটেলে সমস্যা হলে শুধু ভিডিও
  const log = path.join(tmp, 'yt-args.txt');
  const fake = path.join(tmp, 'fake-ytdlp.js');
  fs.writeFileSync(fake, `#!/usr/bin/env node
const fs = require('fs'), path = require('path'); const a = process.argv.slice(2);
fs.appendFileSync(${JSON.stringify(log)}, JSON.stringify(a) + '\\n');
if (a.includes('--flat-playlist')) { process.stdout.write(JSON.stringify({ title: 'My list', playlist_count: 2, entries: [{ id: 'aaa111', title: 'A' }, { id: 'bbb222', title: 'B' }] })); process.exit(0); }
if (a.includes('--write-subs') && a.includes('https://v/subfail')) { console.error('ERROR: Unable to download video subtitles for bn: HTTP Error 429'); process.exit(1); }
const dir = a[a.indexOf('-P') + 1]; const mp3 = a.includes('mp3');
const f = path.join(dir, 'Song [xyz123].' + (mp3 ? 'mp3' : 'mp4')); fs.writeFileSync(f, 'x'.repeat(5000));
console.log('SDM 100.0%|5000|5000|NA|1000'); console.log('SDMFILE ' + f); process.exit(0);
`);
  fs.chmodSync(fake, 0o755);
  dm.settings.ytdlpPath = fake;
  const args = () => fs.readFileSync(log, 'utf8').trim().split('\n').map((l) => JSON.parse(l));
  it = await dm.add({ url: 'https://v/song', video: true, format: 'mp3' });
  await wait(() => dm.items.get(it.id).status === 'done', 15000);
  let a = args().pop();
  assert.ok(a.includes('-x') && a[a.indexOf('--audio-format') + 1] === 'mp3' && a[a.indexOf('-f') + 1] === 'ba/b', 'mp3 args');
  assert.ok(!a.includes('--write-subs'));
  assert.ok(/\.mp3$/.test(dm.items.get(it.id).filename));
  it = await dm.add({ url: 'https://v/withsubs', video: true, subs: true });
  await wait(() => dm.items.get(it.id).status === 'done', 15000);
  a = args().pop();
  assert.ok(a.includes('--write-subs') && a.includes('--write-auto-subs') && a[a.indexOf('--sub-langs') + 1].startsWith('bn'), 'subtitle args');
  const before = args().length;
  it = await dm.add({ url: 'https://v/subfail', video: true, subs: true });
  await wait(() => dm.items.get(it.id).status === 'done', 15000);
  const tries = args().slice(before);
  assert.strictEqual(tries.length, 2); assert.ok(tries[0].includes('--write-subs') && !tries[1].includes('--write-subs'));
  assert.ok(dm.items.get(it.id).subsSkipped);
  console.log('PASS MP3 + subtitles (and video still downloads if subtitles fail)');

  // 6) প্লেলিস্ট: তালিকা পড়া আর সব ভিডিও একসাথে যোগ
  const p = await dm.playlistInfo('https://www.youtube.com/playlist?list=PLx');
  assert.strictEqual(p.count, 2); assert.strictEqual(p.entries[1].url, 'https://www.youtube.com/watch?v=bbb222');
  a = args().pop(); assert.ok(a.includes('--flat-playlist') && a.includes('--yes-playlist'));
  const r = await dm.addMany(p.entries, { video: true, format: 'mp3', queue: true });
  assert.strictEqual(r.n, 2);
  const added = [...dm.items.values()].filter((x) => /watch\?v=(aaa111|bbb222)/.test(x.url));
  assert.strictEqual(added.length, 2); assert.ok(added.every((x) => x.inQueue && x.format === 'mp3' && x.type === 'video'));
  console.log('PASS playlist read + add all');
  } else console.log('SKIP yt-dlp tests on Windows');

  dm.shutdown(); await srv.kill();
  console.log('ALL FEATURE TESTS PASSED'); process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
