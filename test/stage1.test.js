// হ্যাশ যাচাই, ZIP-এর ভেতরের ফাইল, টরেন্ট (aria2c) আর লাইভ রেকর্ড (ffmpeg)।
// aria2c বা ffmpeg না থাকলে ওই অংশটা SKIP দেখায়।
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto'), zlib = require('zlib'), assert = require('assert');
const { spawnSync } = require('child_process');
const { DownloadManager } = require('../src/engine');
const { crc32 } = require('../src/zip');
const { cleanHash } = require('../src/hash');
const { parseStatus, removeFiles } = require('../src/torrent');

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm1-'));
const has = (bin) => !spawnSync(bin, [bin.includes('ffmpeg') ? '-version' : '--version']).error;
const sha = (b, a = 'sha256') => crypto.createHash(a).update(b).digest('hex');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function until(fn, ms = 40000) { const end = Date.now() + ms; while (Date.now() < end) { const v = fn(); if (v) return v; await sleep(100); } throw new Error('timeout'); }

function makeZip(files) {
  const local = [], central = []; let at = 0;
  for (const [name, data, method] of files) {
    const n = Buffer.from(name), packed = method === 8 ? zlib.deflateRawSync(data) : data, crc = crc32(data);
    const h = Buffer.alloc(30); h.writeUInt32LE(0x04034b50, 0); h.writeUInt16LE(0x800, 6); h.writeUInt16LE(method, 8); h.writeUInt32LE(crc, 14); h.writeUInt32LE(packed.length, 18); h.writeUInt32LE(data.length, 22); h.writeUInt16LE(n.length, 26);
    const c = Buffer.alloc(46); c.writeUInt32LE(0x02014b50, 0); c.writeUInt16LE(0x800, 8); c.writeUInt16LE(method, 10); c.writeUInt32LE(crc, 16); c.writeUInt32LE(packed.length, 20); c.writeUInt32LE(data.length, 24); c.writeUInt16LE(n.length, 28); c.writeUInt32LE(at, 42);
    local.push(h, n, packed); central.push(c, n); at += 30 + n.length + packed.length;
  }
  const dir = Buffer.concat(central), end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0); end.writeUInt16LE(files.length, 8); end.writeUInt16LE(files.length, 10); end.writeUInt32LE(dir.length, 12); end.writeUInt32LE(at, 16);
  return Buffer.concat([...local, dir, end]);
}

const bencode = (v) => {
  if (typeof v === 'number') return Buffer.from(`i${v}e`);
  if (typeof v === 'string' || Buffer.isBuffer(v)) { const b = Buffer.from(v); return Buffer.concat([Buffer.from(b.length + ':'), b]); }
  if (Array.isArray(v)) return Buffer.concat([Buffer.from('l'), ...v.map(bencode), Buffer.from('e')]);
  return Buffer.concat([Buffer.from('d'), ...Object.keys(v).sort().flatMap((k) => [bencode(k), bencode(v[k])]), Buffer.from('e')]);
};
function makeTorrent(name, data, webseed) {
  const len = 32768, pieces = [];
  for (let i = 0; i < data.length; i += len) pieces.push(crypto.createHash('sha1').update(data.subarray(i, i + len)).digest());
  return bencode({ info: { name, length: data.length, 'piece length': len, pieces: Buffer.concat(pieces) }, 'url-list': [webseed] });
}

(async () => {
  assert.strictEqual(cleanHash('SHA256: ' + 'A'.repeat(64)), 'a'.repeat(64));
  assert.strictEqual(cleanHash('b'.repeat(32) + '  file.zip'), 'b'.repeat(32));
  assert.strictEqual(cleanHash('xyz'), '');
  assert.deepStrictEqual(parseStatus('[#2089b0 400.0KiB/33.2MiB(1%) CN:3 SD:1 DL:115.7KiB ETA:4m51s]'), { done: 409600, size: Math.round(33.2 * 1048576), speed: Math.round(115.7 * 1024), conns: 3, seeds: 1 });
  console.log('PASS hash text and aria2 status parsing');

  const big = crypto.randomBytes(3 * 1024 * 1024), text = Buffer.from('আমার সোনার বাংলা\n'.repeat(5000));
  const zipBuf = makeZip([['docs/readme.txt', text, 8], ['bin/big.bin', big, 0], ['অন্য/readme.txt', Buffer.from('two'), 8], ['skip.bin', crypto.randomBytes(100), 0]]);
  const served = [];
  let torrentBuf = null;
  const server = http.createServer((req, res) => {
    if (req.url === '/live.m3u8') { res.end('#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXTINF:2,\nseg.ts\n'); return; }
    if (req.url === '/vod.m3u8') { res.end('#EXTM3U\n#EXTINF:2,\nseg.ts\n#EXT-X-ENDLIST\n'); return; }
    const data = req.url.startsWith('/a.zip') ? zipBuf : req.url === '/t.torrent' ? torrentBuf : big;
    const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
    const s = m ? +m[1] : 0, e = m && m[2] ? Math.min(+m[2], data.length - 1) : data.length - 1;
    if (req.url.startsWith('/a.zip')) served.push(e - s + 1);
    res.writeHead(m ? 206 : 200, { 'Content-Length': e - s + 1, 'Accept-Ranges': 'bytes', ...(m ? { 'Content-Range': `bytes ${s}-${e}/${data.length}` } : {}) });
    res.end(data.subarray(s, e + 1));
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + server.address().port;
  const dir = path.join(tmp, 'out');
  const m = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: dir, ffmpegPath: has('ffmpeg') ? 'ffmpeg' : null });
  const doneItem = (id) => until(() => { const i = m.items.get(id); if (i.status === 'error') throw new Error(i.error); return i.status === 'done' && !m.ctl.has(id) && i; });

  // হ্যাশ
  const a = await m.add({ url: base + '/file.bin', hash: sha(big) });
  await until(() => m.items.get(a.id).check);
  assert.strictEqual(m.items.get(a.id).check.ok, true);
  assert.strictEqual((await m.verify(a.id, '0'.repeat(32))).ok, false);
  assert.strictEqual((await m.verify(a.id, sha(big, 'md5'))).ok, true);
  await assert.rejects(() => m.add({ url: base + '/file.bin', hash: 'nothex' }));
  console.log('PASS hash is checked after download and on request');

  // ZIP
  const list = await m.listZip(base + '/a.zip');
  assert.deepStrictEqual(list.entries.map((e) => e.name), ['docs/readme.txt', 'bin/big.bin', 'অন্য/readme.txt', 'skip.bin']);
  served.length = 0;
  const z = await m.addZipEntries(base + '/a.zip', list.entries.slice(0, 3));
  assert.strictEqual(z.n, 3);
  const got = []; for (const id of z.ids) { const i = await doneItem(id); got.push(fs.readFileSync(path.join(i.dir, i.filename))); }
  assert.ok(got[0].equals(text) && got[1].equals(big) && got[2].toString() === 'two');
  assert.deepStrictEqual(z.ids.map((id) => m.items.get(id).filename), ['readme.txt', 'big.bin', 'readme (1).txt']);
  assert.ok(served.reduce((x, y) => x + y, 0) < zipBuf.length + 1000, 'only the chosen parts were fetched');
  assert.deepStrictEqual(fs.readdirSync(dir).filter((f) => /\.(sdm|part)$/.test(f)), []);
  console.log('PASS chosen files come out of a remote ZIP');

  // টরেন্ট (ওয়েব-সিড দিয়ে, তাই কোনো বাইরের নেট লাগে না)
  if (has('aria2c')) {
    torrentBuf = makeTorrent('movie.bin', big, base + '/seed.bin');
    const t = await m.add({ url: base + '/t.torrent' });
    assert.strictEqual(m.items.get(t.id).type, 'torrent');
    const i = await doneItem(t.id);
    assert.strictEqual(i.filename, 'movie.bin');
    assert.ok(fs.readFileSync(path.join(i.dir, 'movie.bin')).equals(big));
    m.remove(t.id, true);
    assert.ok(!fs.existsSync(path.join(dir, 'movie.bin')));
    const local = path.join(tmp, 'local.torrent'); fs.writeFileSync(local, makeTorrent('second.bin', big, base + '/seed.bin'));
    const t2 = await m.add({ url: local });
    assert.strictEqual((await doneItem(t2.id)).filename, 'second.bin');
    console.log('PASS torrent from a link and from a file');
  } else console.log('SKIP torrent (no aria2c)');

  // বাইরের ফাইল কখনো মোছা হয় না
  fs.writeFileSync(path.join(tmp, 'keep.txt'), 'x'); removeFiles(dir, ['../keep.txt']);
  assert.ok(fs.existsSync(path.join(tmp, 'keep.txt')));

  // লাইভ
  const live = require('../src/live'), { open } = require('../src/engine');
  assert.strictEqual(await live.isLivePlaylist(open, base + '/live.m3u8'), true);
  assert.strictEqual(await live.isLivePlaylist(open, base + '/vod.m3u8'), false);
  console.log('PASS a live playlist is told apart from a finished one');
  if (has('ffmpeg')) {
    // অফুরন্ত স্ট্রিম: MPEG-TS টুকরো আস্তে আস্তে পাঠাতে থাকা
    const seg = path.join(tmp, 'seg.ts');
    const g = spawnSync('ffmpeg', ['-y', '-loglevel', 'error', '-f', 'lavfi', '-i', 'testsrc=size=160x120:rate=25', '-t', '60', '-c:v', 'mpeg2video', '-f', 'mpegts', seg]);
    assert.strictEqual(g.status, 0, String(g.stderr));
    const ts = fs.readFileSync(seg);
    const streamer = http.createServer((req, res) => { res.writeHead(200, { 'Content-Type': 'video/mp2t' }); let at = 0; const t = setInterval(() => { res.write(ts.subarray(at, at + 32768)); at = (at + 32768) % ts.length; }, 50); res.on('close', () => clearInterval(t)); });
    await new Promise((r) => streamer.listen(0, '127.0.0.1', r));
    const rec = await m.add({ url: `http://127.0.0.1:${streamer.address().port}/stream.m3u8`, record: true });
    // .m3u8 নাম দেওয়া হলেও সার্ভার সরাসরি TS পাঠাচ্ছে, ffmpeg ধরন নিজেই বোঝে
    await until(() => m.items.get(rec.id).secs >= 2);
    m.pause(rec.id);
    const r = await doneItem(rec.id);
    assert.ok(/\[লাইভ .+\]\.(mp4|ts)$/.test(r.filename), r.filename);
    assert.ok(fs.statSync(path.join(r.dir, r.filename)).size > 10000);
    streamer.close();
    console.log('PASS live stream records until stopped, then saves ' + path.extname(r.filename));
  } else console.log('SKIP live recording (no ffmpeg)');

  m.shutdown(); server.close();
  fs.rmSync(tmp, { recursive: true, force: true });
  console.log('ALL STAGE 1 TESTS PASSED');
  process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
