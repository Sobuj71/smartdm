'use strict';
// PC রিস্টার্ট বা অ্যাপ বন্ধের পর অসমাপ্ত ডাউনলোড নিজে চলে; নিজে থামানোটা থামাই থাকে
const path = require('path'), fs = require('fs'), os = require('os'), http = require('http'), crypto = require('crypto'), assert = require('assert');
const { DownloadManager } = require('../src/engine.js');

const data = crypto.randomBytes(4 * 1024 * 1024);
let slow = true;
const srv = http.createServer((q, res) => {
  const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || '');
  const s = m ? +m[1] : 0, e = m && m[2] ? +m[2] : data.length - 1;
  res.writeHead(m ? 206 : 200, { 'content-length': e - s + 1, 'accept-ranges': 'bytes', ...(m ? { 'content-range': `bytes ${s}-${e}/${data.length}` } : {}) });
  const b = data.subarray(s, e + 1);
  if (slow && b.length > 1) res.write(b.subarray(0, Math.floor(b.length / 2))); else res.end(b);
});
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function until(f, ms = 30000) { const t = Date.now(); while (!f()) { assert(Date.now() - t < ms, 'সময় শেষ: ' + f); await sleep(30); } }

(async () => {
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const url = `http://127.0.0.1:${srv.address().port}/f`;
  const d = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-boot-'));
  const make = () => new DownloadManager({ dataDir: path.join(d, 'data'), defaultDir: path.join(d, 'dl'), maxActive: 1 });
  const run = async (how) => {
    slow = true;
    const a = make();
    const active = await a.add({ url, filename: how + '-1.bin' });
    const queued = await a.add({ url, filename: how + '-2.bin' });
    const mine = await a.add({ url, filename: how + '-3.bin' });
    a.pause(mine.id);
    await until(() => a.items.get(active.id).status === 'downloading' && a.items.get(active.id).segments);
    assert.strictEqual(a.items.get(queued.id).status, 'queued');
    if (how === 'quit') a.shutdown(); else a.saveNow(); // 'kill' = হঠাৎ বন্ধ: অবস্থা "downloading" হয়েই থেকে যায়
    const file = fs.readFileSync(path.join(d, 'data', fs.readdirSync(path.join(d, 'data')).find((n) => n !== 'usage.json' && n.endsWith('.json'))), 'utf8');
    if (how === 'kill') { a.shutdown(); fs.writeFileSync(a.stateFile, file); }
    await sleep(100);
    slow = false;
    const b = make();
    assert.strictEqual(b.items.get(active.id).status, 'paused');
    assert.strictEqual(b.resumeInterrupted(), 2);
    await until(() => [active, queued].every((x) => b.items.get(x.id).status === 'done'));
    for (const x of [active, queued]) assert(fs.readFileSync(path.join(d, 'dl', b.items.get(x.id).filename)).equals(data), 'ফাইল মেলেনি');
    assert.strictEqual(b.items.get(mine.id).status, 'paused');
    assert.strictEqual(b.resumeInterrupted(), 0);
    for (const x of [active, queued, mine]) b.remove(x.id, true);
    b.shutdown();
    console.log(`PASS ${how}: running and queued downloads continue, user-paused stays paused`);
  };
  await run('quit');
  await run('kill');
  console.log('ALL RESTART TESTS PASSED');
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
