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

  const { Session } = require('../src/transfer');
  let clock = 1000;
  const s = new Session({ id: 'x', dir: 'out', files: [{ name: 'a', size: 1000 }, { name: 'b', size: 3000 }] }, () => clock);
  s.set(0, { state: 'running' }); s.view();
  clock += 1000; s.set(0, { done: 500 });
  let pv = s.view();
  assert.deepStrictEqual([pv.percent, pv.done, pv.total, pv.speed, pv.eta, pv.finished], [12, 500, 4000, 500, 7, false]);
  clock += 1000; s.set(0, { done: 1000, state: 'done' }); s.set(1, { done: 3000, state: 'done' });
  pv = s.view();
  assert.deepStrictEqual([pv.percent, pv.ok, pv.finished, pv.elapsed, pv.average], [100, 2, true, 2000, 2000]);
  const cut = new Session({ id: 'y', dir: 'in', files: [{ name: 'a', size: 10 }] }, () => clock);
  clock += 30000; assert.strictEqual(cut.view().failed, 1);
  console.log('PASS progress: percent, speed, time left, and an abandoned batch ends');

  const offers = [], seen = [];
  const rx = await phone.start({ code: () => 'ABCD2345', port: 0, host: '127.0.0.1', onLink() {}, saveDir: () => path.join(tmp, 'in2'), onOffer: (o) => offers.push(o), onProgress: (p) => seen.push(p) });
  const to = '127.0.0.1:' + rx.address().port;
  assert(await share.offer(to, 'ABCD2345', 'b1', [{ name: '../a.bin', size: 5 }]));
  assert(!(await share.offer(to, 'ZZZZ9999', 'b2', [])));
  assert(await share.sendFile(to, 'ABCD2345', file, () => {}, { batch: 'b1', index: 0 }));
  assert.strictEqual(offers.length, 1); assert.strictEqual(offers[0].files[0].name, '_a.bin');
  assert(seen.length && seen.every((p) => p.batch === 'b1' && p.index === 0) && seen[seen.length - 1].state === 'done');
  const stop = new AbortController();
  assert(!(await share.sendFile(to, 'ABCD2345', file, () => stop.abort(), { signal: stop.signal })));
  await new Promise((r) => setTimeout(r, 300));
  assert.strictEqual(fs.readdirSync(path.join(tmp, 'in2')).length, 1, 'cancelled file must not stay');
  rx.close(); rx.closeAllConnections();
  console.log('PASS the list is announced first, and cancelling leaves nothing behind');

  const find = phone.answerFind(port, 47803);
  await new Promise((r) => find.once('listening', r));
  const list = await share.find({ findPort: 47803, targets: ['127.0.0.1'], self: 'someone-else', ms: 500 });
  assert.strictEqual(list.length, 1); assert.strictEqual(list[0].addr, '127.0.0.1:' + port);
  console.log('PASS nearby search finds a receiver');

  // ফাইল নেওয়া বন্ধ থাকলে: ফাইল আর তালিকা ফিরিয়ে দেওয়া হয়, লিংক তবু যায়
  const links = [];
  const shut = await phone.start({ code: () => 'ABCD2345', port: 0, host: '127.0.0.1', onLink: (l) => links.push(l), saveDir: () => path.join(tmp, 'shut'), open: () => false });
  const sa = '127.0.0.1:' + shut.address().port;
  assert.strictEqual((await share.hello(sa, 'ABCD2345')).closed, true);
  assert.strictEqual(await share.offer(sa, 'ABCD2345', 'x', [{ name: 'a', size: 1 }]), false);
  fs.writeFileSync(path.join(tmp, 'shut.bin'), 'x');
  assert.strictEqual(await share.sendFile(sa, 'ABCD2345', path.join(tmp, 'shut.bin')), false);
  assert(!fs.existsSync(path.join(tmp, 'shut')));
  const sent = await fetch('http://' + sa + '/send', { method: 'POST', headers: { 'X-SmartDM-Code': 'ABCD2345' }, body: JSON.stringify({ url: 'https://example.com/a.zip' }) });
  assert(sent.ok && links.length === 1);
  shut.close(); shut.closeAllConnections();
  console.log('PASS a closed receiver refuses files but still takes links');
  find.close(); server.close(); server.closeAllConnections(); fs.rmSync(tmp, { recursive: true, force: true });
  console.log('ALL SHARE TESTS PASSED');
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
