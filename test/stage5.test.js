'use strict';
// aria2-এর মতো JSON-RPC: গোপন কোড, যোগ, অবস্থা, থামানো/চালু/সরানো
const assert = require('assert');
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), crypto = require('crypto');
const { DownloadManager, startApi } = require('../src/engine');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
  const data = crypto.randomBytes(2 * 1024 * 1024);
  let seen = {};
  const web = http.createServer((q, r) => {
    seen = q.headers;
    const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || ''), a = m ? +m[1] : 0, b = m && m[2] ? +m[2] : data.length - 1;
    r.writeHead(m ? 206 : 200, { 'Content-Length': b - a + 1, 'Accept-Ranges': 'bytes', ...(m ? { 'Content-Range': `bytes ${a}-${b}/${data.length}` } : {}) });
    r.end(data.subarray(a, b + 1));
  });
  await new Promise((r) => web.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + web.address().port;
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm5-'));
  const m = new DownloadManager({ dataDir: path.join(tmp, 'd'), defaultDir: path.join(tmp, 'out') });
  let secret = '';
  const api = await startApi(m, { port: 0, rpcSecret: () => secret });
  const url = `http://127.0.0.1:${api.address().port}/jsonrpc`;
  const post = async (body, method = 'POST') => { const res = await fetch(url, { method, body: method === 'POST' ? (typeof body === 'string' ? body : JSON.stringify(body)) : undefined, headers: { Origin: 'https://ariang.example' } }); const t = await res.text(); return { code: res.status, cors: res.headers.get('access-control-allow-origin'), j: t ? JSON.parse(t) : null }; };
  const rpc = async (method, ...params) => (await post({ jsonrpc: '2.0', id: 1, method, params: ['token:' + secret, ...params] })).j;

  assert.strictEqual((await post({ id: 1, method: 'aria2.getVersion' })).code, 404, 'বন্ধ থাকলে নেই');
  secret = 'abc123';
  assert.strictEqual((await post(null, 'OPTIONS')).code, 204);
  const bad = await post({ id: 1, method: 'aria2.addUri', params: ['token:wrong', [base + '/a.bin']] });
  assert.strictEqual(bad.j.error.message, 'Unauthorized'); assert.strictEqual(bad.cors, '*');
  assert.strictEqual((await post({ id: 1, method: 'aria2.addUri', params: [[base + '/a.bin']] })).j.error.message, 'Unauthorized');
  assert.strictEqual((await post('{oops')).j.error.code, -32700);
  assert.strictEqual(m.list().length, 0);
  assert((await rpc('aria2.addUri', [path.join(tmp, 'x.torrent')])).error, 'কম্পিউটারের ফাইল-পাথ নেওয়া হয় না');
  assert((await rpc('aria2.addUri', ['file:///etc/passwd'])).error);
  assert((await rpc('aria2.constructor')).error);
  assert.strictEqual((await rpc('aria2.getVersion')).result.version, '1.37.0');
  console.log('PASS secret, off by default, bad input');

  const added = await rpc('aria2.addUri', [base + '/a.bin'], { out: '../../evil.bin', header: ['X-Key: 7'], referer: base + '/page' });
  const gid = added.result; assert(/^[0-9a-f]{16}$/.test(gid), JSON.stringify(added));
  let st;
  for (let i = 0; i < 100; i++) { st = (await rpc('aria2.tellStatus', gid)).result; if (st.status === 'complete') break; await sleep(100); }
  assert.strictEqual(st.status, 'complete'); assert.strictEqual(st.completedLength, String(data.length));
  assert.strictEqual(seen['x-key'], '7'); assert.strictEqual(seen.referer, base + '/page');
  assert.strictEqual(st.files[0].path, path.join(tmp, 'out', 'evil.bin'), 'ফোল্ডারের বাইরে যায় না');
  assert(fs.readFileSync(st.files[0].path).equals(data));

  const p = (await rpc('aria2.addUri', [base + '/b.bin'], { pause: 'true' })).result;
  assert.strictEqual((await rpc('aria2.tellWaiting', 0, 10, ['gid', 'status'])).result[0].status, 'paused');
  assert.strictEqual((await rpc('aria2.tellStopped', 0, 10)).result.length, 1);
  const multi = await post({ id: 2, method: 'system.multicall', params: [[{ methodName: 'aria2.getGlobalStat', params: ['token:' + secret] }, { methodName: 'aria2.tellActive', params: ['token:nope'] }]] });
  assert.strictEqual(multi.j.result[0][0].numStopped, '1'); assert.strictEqual(multi.j.result[1].message, 'Unauthorized');
  assert.strictEqual((await rpc('aria2.unpause', p)).result, p);
  for (let i = 0; i < 100; i++) { if ((await rpc('aria2.tellStatus', p)).result.status === 'complete') break; await sleep(100); }
  await rpc('aria2.remove', p);
  assert((await rpc('aria2.tellStatus', p)).error);
  assert(fs.existsSync(path.join(tmp, 'out', 'b.bin')), 'নামানো ফাইল থাকে');
  console.log('PASS add, status, pause/resume, remove, multicall');

  m.shutdown(); api.close(); web.close();
  process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
