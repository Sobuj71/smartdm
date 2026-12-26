'use strict';
// header সেট, ব্রাউজার পরিচয়, সার্ভারের তারিখ, চলার মাঝে header বদলানো, সার্টিফিকেট
const assert = require('assert');
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), crypto = require('crypto');
const netopts = require('../src/netopts');
const { DownloadManager, open, setProfile, setDns } = require('../src/engine');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const read = (res) => new Promise((r) => { let t = ''; res.on('data', (d) => (t += d)); res.on('end', () => r(t)); });

(async () => {
  assert.deepStrictEqual(netopts.parseHeaders('referer: https://a/b\nX-Key:  1 \nHost: evil\nRange: bytes=0-\nbroken line\nuser-agent: me'), { Referer: 'https://a/b', 'X-Key': '1', 'User-Agent': 'me' });
  console.log('PASS header text');

  const data = crypto.randomBytes(3 * 1024 * 1024), when = new Date('2020-05-06T07:08:09Z');
  let seen = {}, need = '';
  const web = http.createServer((q, r) => {
    seen = q.headers;
    if (need && q.headers['x-key'] !== need) { r.writeHead(403); return r.end(); }
    const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || ''), a = m ? +m[1] : 0, b = m && m[2] ? +m[2] : data.length - 1;
    r.writeHead(m ? 206 : 200, { 'Content-Length': b - a + 1, 'Accept-Ranges': 'bytes', 'Last-Modified': when.toUTCString(), ...(m ? { 'Content-Range': `bytes ${a}-${b}/${data.length}` } : {}) });
    r.end(data.subarray(a, b + 1));
  });
  await new Promise((r) => web.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + web.address().port;

  setProfile('firefox');
  await read(await open(base + '/x'));
  assert(/Firefox/.test(seen['user-agent']));
  setProfile('');
  await read(await open(base + '/x'));
  assert(!/Firefox/.test(seen['user-agent']));
  setDns('not an address');
  assert.strictEqual(netopts.getDns(), '');
  setDns('203.0.113.1'); // কেউ উত্তর দেয় না: সিস্টেমের DNS-এ ফেরে, localhost সরাসরি
  await read(await open(base.replace('127.0.0.1', 'localhost') + '/x'));
  setDns('');
  console.log('PASS browser identity and DNS setting');

  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm4-'));
  const dm = new DownloadManager({ dataDir: tmp, defaultDir: tmp });
  dm.settings.keepDate = true;
  const wait = async (id) => { for (let i = 0; i < 200; i++) { const v = dm.list().find((x) => x.id === id); if (['done', 'error'].includes(v.status)) return v; await sleep(100); } return dm.list().find((x) => x.id === id); };
  need = 'right';
  const v = await dm.add({ url: base + '/file.bin', headerText: 'X-Key: wrong' });
  assert.strictEqual((await wait(v.id)).status, 'error');
  assert.strictEqual(dm.headersOf(v.id), 'X-Key: wrong');
  dm.updateHeaders(v.id, 'X-Key: right');
  await sleep(200);
  const done = await wait(v.id);
  assert.strictEqual(done.status, 'done', done.error);
  const file = path.join(tmp, done.filename);
  assert(fs.readFileSync(file).equals(data));
  assert.strictEqual(Math.round(fs.statSync(file).mtimeMs / 1000), when.getTime() / 1000);
  console.log('PASS headers changed on a failed download, server date kept');
  web.close();

  // প্রক্সি বা DNS বদলালে যা হয়: চলতে থাকা ডাউনলোড আবার জোড়া লাগে, ফাইল ঠিক থাকে
  const slow = http.createServer((q, r) => {
    const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || ''), a = m ? +m[1] : 0, b = m && m[2] ? +m[2] : data.length - 1;
    r.writeHead(m ? 206 : 200, { 'Content-Length': b - a + 1, 'Accept-Ranges': 'bytes', ...(m ? { 'Content-Range': `bytes ${a}-${b}/${data.length}` } : {}) });
    let at = a;
    const t = setInterval(() => { r.write(data.subarray(at, Math.min(at + 16384, b + 1))); at += 16384; if (at > b) { clearInterval(t); r.end(); } }, 20);
    r.on('close', () => clearInterval(t));
  });
  await new Promise((r) => slow.listen(0, '127.0.0.1', r));
  const v2 = await dm.add({ url: `http://127.0.0.1:${slow.address().port}/slow.bin` });
  for (let i = 0; i < 100 && !(dm.list().find((x) => x.id === v2.id).downloaded > 100000); i++) await sleep(50);
  assert.strictEqual(dm.restartActive(), 1);
  await sleep(300);
  const d2 = await wait(v2.id);
  assert.strictEqual(d2.status, 'done', d2.error);
  assert(fs.readFileSync(path.join(tmp, d2.filename)).equals(data));
  console.log('PASS running download reconnects after a network change');
  slow.close();
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
