// পিসির পাঠান/নিন: আসল সার্ভার আর আসল প্রেরক, এই মেশিনেই
'use strict';
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), assert = require('assert'), crypto = require('crypto');
const phone = require('../src/phone');
const share = require('../src/share');
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');

(async () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-share-')), inbox = path.join(tmp, 'in');
  const got = [];
  const server = await phone.start({ code: () => 'ABCD2345', port: 0, host: '127.0.0.1', onLink() {}, saveDir: () => inbox, onFile: (f) => got.push(f) });
  const port = server.address().port, addr = '127.0.0.1:' + port;
  const file = path.join(tmp, 'ছবি one + two.bin');
  fs.writeFileSync(file, crypto.randomBytes(5 * 1048576 + 7));

  assert.deepStrictEqual(await share.hello(addr, 'wrong-code'), { ok: false, error: 'code' });
  const h = await share.hello(addr, 'abcd-2345'); assert(h.ok && h.files);
  console.log('PASS pairing needs the right code');

  assert(await share.sendFile(addr, 'ABCD2345', file));
  assert(await share.sendFile(addr, 'ABCD2345', file));
  assert.strictEqual(got.length, 2);
  assert.strictEqual(sha(got[0].path), sha(file));
  assert.strictEqual(path.basename(got[1].path), 'ছবি one + two (1).bin');
  console.log('PASS files arrive intact, same name is not overwritten');

  assert(!(await share.sendFile(addr, 'ZZZZ9999', file)));
  assert.strictEqual(fs.readdirSync(inbox).length, 2);
  console.log('PASS wrong code saves nothing');

  assert.strictEqual(phone.safeName('..\\..\\Windows/evil.exe'), '_.._Windows_evil.exe');
  assert.strictEqual(phone.safeName('CON.txt'), '_CON.txt');
  await new Promise((done) => {
    const req = http.request({ port, host: '127.0.0.1', method: 'POST', path: '/file?name=' + encodeURIComponent('../../x.bin'), headers: { 'X-SmartDM-Code': 'ABCD2345', 'Content-Length': 100000 } });
    req.on('error', () => {}); req.write(Buffer.alloc(1000)); setTimeout(() => { req.destroy(); setTimeout(done, 300); }, 300);
  });
  assert.strictEqual(fs.readdirSync(inbox).length, 2, 'half file must be removed: ' + fs.readdirSync(inbox));
  assert(!fs.existsSync(path.join(tmp, 'x.bin')));
  console.log('PASS unsafe names stay inside the folder, a cut transfer leaves nothing');

  const { DownloadManager } = require('../src/engine');
  const m = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: inbox });
  const v = m.addReceived(got[0].path, got[0].size);
  assert(v.status === 'done' && v.percent === 100 && v.filename === path.basename(got[0].path));
  m.redownload(v.id); // লিংক নেই: ফাইল যেন মুছে না যায়
  assert(fs.existsSync(got[0].path) && m.list()[0].status === 'done');
  m.saveNow(); clearInterval(m._tick); clearInterval(m._sched);
  console.log('PASS a received file is listed as done and is never wiped by download-again');

  const find = phone.answerFind(port, 47803);
  await new Promise((r) => find.once('listening', r));
  const list = await share.find({ findPort: 47803, targets: ['127.0.0.1'], self: 'someone-else', ms: 500 });
  assert.strictEqual(list.length, 1); assert.strictEqual(list[0].addr, '127.0.0.1:' + port);
  console.log('PASS nearby search finds a receiver');

  find.close(); server.close(); server.closeAllConnections(); fs.rmSync(tmp, { recursive: true, force: true });
  console.log('ALL SHARE TESTS PASSED');
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
