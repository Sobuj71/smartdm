// ফাইল নেওয়ার আগে "নেব": না নিলে কিছু জমে না, পুরনো প্রেরকও আটকায়
'use strict';
const fs = require('fs'), os = require('os'), path = require('path'), assert = require('assert');
const phone = require('../src/phone'), share = require('../src/share');

(async () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-take-')), inbox = path.join(tmp, 'in');
  const file = path.join(tmp, 'a.bin'); fs.writeFileSync(file, 'hello');
  let yes = false, asked = 0, trusted = false;
  const server = await phone.start({ code: () => 'ABCD2345', port: 0, host: '127.0.0.1', onLink() {}, saveDir: () => inbox, trusted: () => trusted,
    onAsk: () => { asked++; return new Promise((r) => setTimeout(() => r(yes), 200)); } });
  const to = '127.0.0.1:' + server.address().port, list = [{ name: 'a.bin', size: 5 }];
  const count = () => { try { return fs.readdirSync(inbox).length; } catch (e) { return 0; } };

  assert.strictEqual(await share.offer(to, 'ABCD2345', 'b1', list), 'declined');
  assert(!(await share.sendFile(to, 'ABCD2345', file, () => {}, { batch: 'b1', index: 0 })));
  assert.strictEqual(count(), 0); assert.strictEqual(asked, 1);
  console.log('PASS declined files are not saved');

  yes = true;
  assert.strictEqual(await share.offer(to, 'ABCD2345', 'b2', list), true);
  assert(await share.sendFile(to, 'ABCD2345', file, () => {}, { batch: 'b2', index: 0 }));
  assert.strictEqual(count(), 1); assert.strictEqual(asked, 2);
  console.log('PASS asked once for a batch');

  // পুরনো ভার্সন: তালিকা ছাড়া ফাইল, অথবা উত্তরের আগেই ফাইল
  yes = false;
  assert(!(await share.sendFile(to, 'ABCD2345', file)));
  const early = share.offer(to, 'ABCD2345', 'b3', list);
  assert(!(await share.sendFile(to, 'ABCD2345', file, () => {}, { batch: 'b3', index: 0 })));
  await early; assert.strictEqual(count(), 1);
  console.log('PASS a sender that does not wait is still held back');

  trusted = true; const before = asked;
  assert(await share.sendFile(to, 'ABCD2345', file)); assert.strictEqual(asked, before);
  console.log('PASS a linked phone is not asked again');
  server.close(); server.closeAllConnections();
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
