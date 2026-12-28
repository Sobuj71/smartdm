'use strict';
// পুরনো ফাইল মুছে যাওয়া, resume ছাড়া সার্ভারে নষ্ট ফাইল, মেয়াদ শেষ হওয়া রিডাইরেক্ট — এগুলো যেন আর না ফেরে
const path = require('path'), fs = require('fs'), os = require('os'), http = require('http'), crypto = require('crypto'), assert = require('assert');
const { DownloadManager } = require('../src/engine.js');

const data = crypto.randomBytes(4 * 1024 * 1024);
const hits = {};
let token = 1, slow = true;
const srv = http.createServer((q, res) => {
  const u = q.url.split('?')[0]; hits[u] = (hits[u] || 0) + 1;
  const range = /bytes=(\d+)-(\d*)/.exec(q.headers.range || '');
  const part = (b) => { const s = +range[1], e = range[2] ? +range[2] : b.length - 1; res.writeHead(206, { 'content-length': e - s + 1, 'content-range': `bytes ${s}-${e}/${b.length}` }); return b.subarray(s, e + 1); };
  if (u === '/drop' || u === '/hang') { // resume নেই; প্রথম আসল ডাউনলোড মাঝপথে থেমে যায় (১ নম্বর অনুরোধ হলো যাচাই)
    res.writeHead(200, { 'content-length': data.length });
    if (hits[u] !== 2) return res.end(data);
    return res.write(data.subarray(0, data.length / 2), () => { if (u === '/drop') setTimeout(() => res.destroy(), 200); });
  }
  if (u === '/always') { res.writeHead(200, { 'content-length': data.length }); return res.write(data.subarray(0, data.length / 2), () => setTimeout(() => res.destroy(), 30)); }
  if (u === '/a' || u === '/b') return res.end(part(Buffer.alloc(u === '/a' ? 3e6 : 2e6, u[1])));
  if (u === '/redir') { res.writeHead(302, { location: '/signed?t=' + token }); return res.end(); }
  if (u === '/signed') {
    if (!q.url.endsWith('t=' + token)) { res.writeHead(403); return res.end(); }
    const b = part(data);
    return slow ? res.write(b.subarray(0, Math.floor(b.length / 3))) : res.end(b);
  }
  res.writeHead(404); res.end();
});

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function until(f, ms = 30000) { const t = Date.now(); while (!f()) { assert(Date.now() - t < ms, 'সময় শেষ: ' + f); await sleep(30); } }
function make() {
  const d = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-fix-'));
  const m = new DownloadManager({ dataDir: path.join(d, 'data'), defaultDir: path.join(d, 'dl') });
  m.settings.retryDelay = 50;
  return { m, dir: path.join(d, 'dl') };
}
const ended = (m, id) => ['done', 'error', 'waiting'].includes(m.items.get(id).status);
const read = (dir, m, id) => fs.readFileSync(path.join(dir, m.items.get(id).filename));

(async () => {
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + srv.address().port;

  let { m, dir } = make();
  let v = await m.add({ url: base + '/drop' });
  await until(() => ended(m, v.id));
  assert.strictEqual(m.items.get(v.id).status, 'done'); assert(read(dir, m, v.id).equals(data));
  console.log('PASS no-resume server drops mid-way -> file intact'); m.shutdown();

  ({ m, dir } = make());
  v = await m.add({ url: base + '/hang' });
  await until(() => m.items.get(v.id).segments && m.items.get(v.id).segments[0].downloaded > 1e6);
  m.pause(v.id); await sleep(200); m.resume(v.id);
  await until(() => ended(m, v.id));
  assert.strictEqual(m.items.get(v.id).status, 'done'); assert(read(dir, m, v.id).equals(data));
  console.log('PASS no-resume server pause and resume -> file intact'); m.shutdown();

  ({ m, dir } = make());
  v = await m.add({ url: base + '/always' });
  await until(() => ['error', 'waiting'].includes(m.items.get(v.id).status));
  assert(hits['/always'] <= 9, 'বারবার চেষ্টা থামেনি: ' + hits['/always']);
  console.log('PASS no-resume server that always drops -> stops retrying'); m.shutdown();

  ({ m, dir } = make());
  fs.mkdirSync(dir, { recursive: true }); fs.writeFileSync(path.join(dir, 'file.bin'), 'OLD');
  const a = await m.add({ url: base + '/a', filename: 'file.bin' }), b = await m.add({ url: base + '/b', filename: 'file.bin' });
  await until(() => ended(m, a.id) && ended(m, b.id));
  assert.strictEqual(fs.readFileSync(path.join(dir, 'file.bin'), 'utf8'), 'OLD');
  assert.deepStrictEqual(fs.readdirSync(dir).sort(), ['file (1).bin', 'file (2).bin', 'file.bin']);
  assert(read(dir, m, a.id).equals(Buffer.alloc(3e6, 'a'))); assert(read(dir, m, b.id).equals(Buffer.alloc(2e6, 'b')));
  console.log('PASS same file name never overwrites'); m.shutdown();

  ({ m, dir } = make());
  v = await m.add({ url: base + '/redir' });
  await until(() => (m.items.get(v.id).segments || []).some((s) => s.downloaded > 0));
  m.pause(v.id); await sleep(200); token = 2; slow = false; m.resume(v.id);
  await until(() => ended(m, v.id));
  assert.strictEqual(m.items.get(v.id).status, 'done', m.items.get(v.id).error); assert(read(dir, m, v.id).equals(data));
  console.log('PASS expired redirect link is fetched again on resume'); m.shutdown();

  console.log('ALL BUGFIX TESTS PASSED'); process.exit(0);
})().catch((e) => { console.error('FAIL', e.message); process.exit(1); });
