// থেমে যাওয়া বা অনেক ধীর কানেকশন বদলানো হয় কিনা, আর ফাইল ঠিক থাকে কিনা
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto');
const assert = require('assert');
const { DownloadManager } = require('../src/engine');

const data = crypto.randomBytes(8 * 1024 * 1024);
let conns = 0;
const srv = http.createServer((req, res) => {
  const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
  const s = m ? +m[1] : 0, e = m && m[2] ? +m[2] : data.length - 1;
  res.writeHead(m ? 206 : 200, { 'Accept-Ranges': 'bytes', 'Content-Length': e - s + 1, ...(m ? { 'Content-Range': `bytes ${s}-${e}/${data.length}` } : {}) });
  if (e === s) return res.end(data.subarray(s, e + 1));
  const stuck = ++conns === 2; // দ্বিতীয় কানেকশন অল্প দিয়ে আটকে থাকে
  if (stuck) return void res.write(data.subarray(s, s + 1000));
  let off = s; const iv = setInterval(() => {
    const n = Math.min(32 * 1024, e - off + 1); res.write(data.subarray(off, off + n)); off += n;
    if (off > e) { clearInterval(iv); res.end(); }
  }, 20);
  res.on('close', () => clearInterval(iv));
});

srv.listen(0, '127.0.0.1', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-'));
  const m = new DownloadManager({ dataDir: dir, defaultDir: dir, maxSegments: 4 });
  m.settings.slowCheckMs = 600;
  const t = Date.now();
  await new Promise((ok, no) => {
    m.on('update', (v) => { if (v.status === 'done') ok(); if (v.status === 'error') no(new Error(v.error)); });
    m.add({ url: `http://127.0.0.1:${srv.address().port}/x.bin`, filename: 'x.bin' }).catch(no);
  });
  assert.ok(Date.now() - t < 15000, 'stuck connection was replaced well before the 30s timeout');
  assert.ok(fs.readFileSync(path.join(dir, 'x.bin')).equals(data), 'file is intact');
  console.log('PASS a stuck connection is replaced and the file is intact');
  m.shutdown(); srv.closeAllConnections(); srv.close(); fs.rmSync(dir, { recursive: true, force: true });
});
