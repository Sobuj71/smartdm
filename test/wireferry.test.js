// শেয়ারের নতুন সুবিধা: ফোল্ডার, কেটে গেলে আবার, একসাথে অনেক ছোট ফাইল, মেসেজ, হিস্টরি
'use strict';
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), assert = require('assert'), crypto = require('crypto');
const phone = require('../src/phone'), share = require('../src/share');
const { createHistory } = require('../src/history');
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-wf-')), inbox = path.join(tmp, 'in'), src = path.join(tmp, 'ছুটি');
  const texts = [], got = [];
  const server = await phone.start({ code: () => 'ABCD2345', port: 0, host: '127.0.0.1', onLink() {}, saveDir: () => inbox, onFile: (f) => got.push(f), onText: (t) => texts.push(t) });
  const addr = '127.0.0.1:' + server.address().port;
  const h = await share.hello(addr, 'ABCD2345');
  assert(h.ok && h.v === 2 && h.text);

  fs.mkdirSync(path.join(src, 'ভেতরে'), { recursive: true });
  for (let i = 0; i < 700; i++) fs.writeFileSync(path.join(src, 'ভেতরে', 's' + i + '.txt'), 'x' + i);
  fs.writeFileSync(path.join(src, 'বড়.bin'), crypto.randomBytes(6 * 1048576));
  try { fs.symlinkSync('/etc', path.join(src, 'link')); } catch (e) { /* Windows */ }
  const { files, more } = share.expand([src]);
  assert(files.length === 701 && !more, 'files ' + files.length);
  const res = await share.sendAll(addr, 'ABCD2345', files, { batch: 'b', peer: h });
  assert(res.every(Boolean), 'failed ' + res.filter((x) => !x).length);
  assert.strictEqual(fs.readdirSync(path.join(inbox, 'ছুটি', 'ভেতরে')).length, 700);
  assert.strictEqual(sha(path.join(inbox, 'ছুটি', 'বড়.bin')), sha(path.join(src, 'বড়.bin')));
  console.log('PASS a folder of 700 small files and a big one arrives with its structure; links are skipped');

  // মাঝপথে কাটা
  const big = path.join(tmp, 'movie.bin');
  fs.writeFileSync(big, crypto.randomBytes(8 * 1048576));
  const [item] = share.expand([big]).files, key = share.keyOf('me', item);
  await new Promise((done) => {
    const req = http.request({ port: server.address().port, host: '127.0.0.1', method: 'POST', path: `/file?name=movie.bin&key=${key}&off=0`, headers: { 'X-SmartDM-Code': 'ABCD2345', 'Content-Length': item.size } });
    req.on('error', () => {});
    req.write(fs.readFileSync(big).subarray(0, 3 * 1048576), () => setTimeout(() => { req.destroy(); done(); }, 300));
  });
  await wait(400);
  const part = await share.have(addr, 'ABCD2345', key);
  assert(part > 0 && part < item.size, 'kept ' + part);
  assert(!fs.existsSync(path.join(inbox, 'movie.bin')));
  let first = null;
  const r2 = await share.sendAll(addr, 'ABCD2345', [item], { batch: 'c', peer: h, from: 'me', onState: (i, p) => { if (first === null && p.done != null) first = p.done; } });
  assert(r2[0] && first > part, 'resumed from ' + first);
  assert.strictEqual(sha(path.join(inbox, 'movie.bin')), sha(big));
  assert(!fs.readdirSync(inbox).some((n) => n.startsWith('.sdm-')));
  console.log('PASS a cut transfer goes on from where it stopped');

  // ভুল offset আর বাইরে যাওয়ার চেষ্টা
  assert(!(await share.sendFile(addr, 'ABCD2345', big, () => {}, { key: 'a'.repeat(32), offset: 100 })));
  assert(await share.sendFile(addr, 'ABCD2345', big, () => {}, { rel: '../../..\\..\\out', key: 'b'.repeat(32) }));
  assert(fs.existsSync(path.join(inbox, 'out', 'movie.bin')) && !fs.existsSync(path.join(tmp, 'out')));
  console.log('PASS a wrong offset is refused and folder names cannot leave the inbox');

  assert(await share.sendText(addr, 'ABCD2345', 'হ্যালো\nhttps://example.com', 'Phone'));
  assert(!(await share.sendText(addr, 'ZZZZ9999', 'x')));
  assert(texts.length === 1 && texts[0].from === 'Phone' && texts[0].text.startsWith('হ্যালো'));
  console.log('PASS a message needs the right code');

  const hf = path.join(tmp, 'h.json'), hs = createHistory(hf);
  for (let i = 0; i < 510; i++) hs.add({ dir: 'in', peer: 'p', kind: 'text', text: String(i) });
  hs.flush();
  assert.strictEqual(createHistory(hf).list().length, 500);
  console.log('PASS history is kept across restarts');
  server.close(); server.closeAllConnections();
  fs.rmSync(tmp, { recursive: true, force: true });
})().catch((e) => { console.error(e); process.exit(1); });
