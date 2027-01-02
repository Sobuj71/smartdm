'use strict';
// ইমুলেটরের ফোনের সাথে ডিভাইস অ্যাক্সেস: "client" = PC ঢোকে ফোনে, "host" = ফোন ঢোকে PC-তে
const fs = require('fs'), path = require('path'), crypto = require('crypto'), assert = require('assert');
const access = require('../../src/access');
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');

(async () => {
  const dir = '/tmp/access'; fs.mkdirSync(path.join(dir, 'pc'), { recursive: true });
  const file = path.join(dir, 'pc', 'from-pc.bin');
  fs.writeFileSync(file, crypto.randomBytes(3 * 1048576 + 11));
  if (process.argv[2] === 'client') {
    const c = await access.connect('127.0.0.1:6814', { name: 'Office-PC', onCode: (x) => console.log('CODE', x) });
    const c2 = await access.connect('127.0.0.1:6814', { name: 'My-Laptop', onCode: (x) => console.log('CODE2', x) });
    assert((await c.list('')).some((r) => r.id === 'Phone'));
    await Promise.all([c.upload(file, 'Phone/Download'), c2.upload(file, 'Phone/Download')]);
    console.log('TWO AT ONCE OK');
    const got = await c.download('Phone/Download/from-pc.bin', path.join(dir, 'back'), 'from-pc.bin');
    assert.strictEqual(sha(got), sha(file));
    await assert.rejects(c.list('Phone/..'), /path/);
    console.log('PC IN PHONE OK');
    for (let i = 0; i < 60; i++) { await new Promise((r) => setTimeout(r, 1000)); try { await c.ping(); } catch (e) { console.log('CUT', e.message); await c2.list('Phone'); console.log('SECOND STILL ON'); await c2.close(); process.exit(0); } }
    process.exit(1);
  }
  let h;
  h = access.createHost({ roots: [{ id: 'Desktop', name: 'Desktop', dir: path.join(dir, 'pc') }], port: +process.argv[3] || 6815, findPort: 0, name: +process.argv[3] === 6816 ? 'My-Laptop' : 'Office-PC',
    onAsk: () => { console.log('ASK', h.state().ask.sas); h.answer(h.state().ask.id, true); } });
  await h.start();
  console.log('READY');
  setTimeout(() => process.exit(0), 90000);
})().catch((e) => { console.log('FAIL', e.message); process.exit(1); });
