const http = require('http'), crypto = require('crypto'), assert = require('assert');
const { SegDownload } = require('../public/dl.js');
(async () => {
  const { default: worker } = await import('../src/index.js');
  const { parseTarget } = await import('../src/core.js');
  const SIZE = 9 * 1024 * 1024 + 77, data = crypto.randomBytes(SIZE);
  const up = http.createServer((q, s) => {
    const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || ''); const a = m ? +m[1] : 0, e = m && m[2] ? +m[2] : SIZE - 1;
    s.writeHead(m ? 206 : 200, { 'Content-Length': e - a + 1, 'Accept-Ranges': 'bytes', 'Content-Disposition': 'attachment; filename="my file.bin"', ...(m ? { 'Content-Range': `bytes ${a}-${e}/${SIZE}` } : {}) });
    s.end(data.subarray(a, e + 1));
  });
  await new Promise((r) => up.listen(0, '127.0.0.1', r));
  // Worker লোকাল সার্ভারে পৌঁছাতে পারে না (SSRF ব্লক), তাই fetch স্টাব: public host -> লোকাল সার্ভার
  const realFetch = global.fetch; const upPort = up.address().port;
  global.fetch = (u, init) => { const x = new URL(u); if (x.hostname === 'files.example.com') return realFetch(`http://127.0.0.1:${upPort}${x.pathname}`, init); return realFetch(u, init); };
  const call = (path, init) => worker.fetch(new Request('https://smartdm.test' + path, init), {});
  const target = 'https://files.example.com/a/b.bin';

  // SSRF
  for (const bad of ['http://127.0.0.1/x', 'http://localhost/x', 'http://10.0.0.5/x', 'http://192.168.1.1/', 'http://169.254.169.254/latest', 'http://[::1]/', 'file:///etc/passwd', 'http://example.com:8080/', 'http://2130706433/', 'ftp://a.com/x', 'http://user:pw@a.com/'])
    assert.strictEqual(parseTarget(bad), null, 'must block ' + bad);
  assert.ok(parseTarget('https://example.com/f.zip'));
  console.log('PASS SSRF blocklist');
  assert.strictEqual((await call('/api/dl?url=' + encodeURIComponent('http://127.0.0.1/x'))).status, 400);
  assert.strictEqual((await call('/api/dl?url=' + encodeURIComponent(target), { headers: { 'Sec-Fetch-Site': 'cross-site' } })).status, 403);
  console.log('PASS cross-site + bad url rejected');

  // probe
  const pr = await (await call('/api/probe?url=' + encodeURIComponent(target))).json();
  assert.deepStrictEqual([pr.name, pr.size, pr.resumable], ['my file.bin', SIZE, true]);
  console.log('PASS probe', pr.name, pr.size);

  // range proxy
  const r = await call('/api/dl?url=' + encodeURIComponent(target), { headers: { Range: 'bytes=100-199' } });
  assert.strictEqual(r.status, 206); const b = Buffer.from(await r.arrayBuffer());
  assert.ok(b.equals(data.subarray(100, 200))); assert.match(r.headers.get('content-disposition'), /attachment/);
  console.log('PASS range proxy');

  // মাল্টি-সেগমেন্ট + pause/resume (fake writable)
  const out = Buffer.alloc(SIZE); let closed = false;
  const writable = { write: async ({ position, data: d }) => { await new Promise((r) => setTimeout(r, 2)); Buffer.from(d).copy(out, position); }, close: async () => { closed = true; }, abort: async () => {} };
  const slow = async (u, init) => {
    const res = await call(u, init); const buf = Buffer.from(await res.arrayBuffer()); let off = 0;
    if (init && init.signal && init.signal.aborted) throw new Error('aborted');
    return { status: res.status, body: { getReader: () => ({ read: async () => {
      await new Promise((r) => setTimeout(r, 25));
      if (init.signal && init.signal.aborted) throw new Error('aborted');
      if (off >= buf.length) return { done: true }; const v = new Uint8Array(buf.subarray(off, off + 65536)); off += v.length; return { done: false, value: v }; } }) } };
  };
  const d = new SegDownload({ url: target, name: 'x', size: SIZE, segments: 8, writable, fetchFn: slow });
  const p = d.start();
  await new Promise((r) => setTimeout(r, 200)); d.pause(); await p;
  assert.strictEqual(d.status, 'paused'); const mid = d.downloaded; assert.ok(mid < SIZE, 'paused mid ' + mid);
  await d.start(); assert.strictEqual(d.status, 'done'); assert.ok(closed);
  assert.ok(out.equals(data), 'file identical'); assert.strictEqual(d.segs.length, 8);
  console.log('PASS multi-segment + pause/resume, paused at', mid);
  // ফাইল-স্টোর না পেলে GitHub-এর পুরনো ফাইল নয়, পরিষ্কার "পাওয়া যাচ্ছে না"
  const asked = []; const prevFetch = global.fetch;
  global.fetch = (u, init) => { asked.push(String(u)); return prevFetch(u, init); };
  const broken = { FILES: { async head() { throw new Error('r2 down'); }, async get() { return null; } } };
  for (const env0 of [undefined, broken, { FILES: { async head() { return null; } } }]) {
    for (const p of ['/api/windows', '/api/android', '/api/android32']) {
      const r = await worker.fetch(new Request('https://smartdm.test' + p), env0);
      assert.strictEqual(r.status, 503); assert.strictEqual(r.headers.get('location'), null); await r.arrayBuffer();
      const c = await (await worker.fetch(new Request('https://smartdm.test' + p + '?check'), env0)).json();
      assert.strictEqual(c.ok, false);
    }
  }
  assert.deepStrictEqual(asked, [], 'কোনো বাইরের ঠিকানায় যাওয়া হয়নি');
  assert.strictEqual((await call('/api/android', { method: 'POST' })).status, 405);
  global.fetch = prevFetch;
  console.log('PASS no stale fallback');
  // Cloudflare R2: ফাইল থাকলে R2 থেকে (Range সহ), না থাকলে GitHub
  const blob = Buffer.from('MZ' + 'x'.repeat(5000));
  const store = { 'SmartDM-Setup.exe': { data: blob, meta: { version: '1.2.0' } } };
  const FILES = {
    async head(k) { const o = store[k]; return o ? { size: o.data.length, customMetadata: o.meta, httpEtag: '"e1"' } : null; },
    async get(k, opt) { const o = store[k]; if (!o) return null; const r = opt && opt.range; const d = r ? o.data.subarray(r.offset, r.offset + r.length) : o.data; return { body: new Blob([d]).stream() }; },
  };
  const env = { FILES };
  const callE = (path, init) => worker.fetch(new Request('https://smartdm.test' + path, init), env);
  const w1 = await callE('/api/windows');
  assert.strictEqual(w1.status, 200); assert.match(w1.headers.get('content-disposition'), /SmartDM-Setup\.exe/);
  assert.ok(Buffer.from(await w1.arrayBuffer()).equals(blob));
  const w2 = await callE('/api/windows', { headers: { Range: 'bytes=10-19' } });
  assert.strictEqual(w2.status, 206); assert.strictEqual(w2.headers.get('content-range'), `bytes 10-19/${blob.length}`);
  assert.ok(Buffer.from(await w2.arrayBuffer()).equals(blob.subarray(10, 20)));
  const w3 = await callE('/api/windows', { headers: { Range: 'bytes=-5' } });
  assert.strictEqual(w3.status, 206); assert.ok(Buffer.from(await w3.arrayBuffer()).equals(blob.subarray(blob.length - 5)));
  assert.strictEqual((await callE('/api/windows', { headers: { Range: `bytes=${blob.length + 5}-` } })).status, 416);
  const wc = await (await callE('/api/windows?check=1')).json();
  assert.deepStrictEqual([wc.ok, wc.size, wc.version, wc.from], [true, blob.length, '1.2.0', 'r2']);
  const wh = await callE('/api/windows', { method: 'HEAD' }); assert.strictEqual(wh.headers.get('content-length'), String(blob.length));
  const ga = await callE('/api/android?check=1'); assert.strictEqual((await ga.json()).ok, false); // R2-তে এই ফাইল নেই
  console.log('PASS r2 downloads');
  // হিসাব: অ্যাপের সংকেত যাচাই, কোন ডাউনলোড গোনা হবে, হিসাব চালু না থাকলে কিছু ভাঙে না
  const { validPing, today } = await import('../src/stats.js');
  const { countable } = await import('../src/core.js');
  assert.deepStrictEqual(validPing({ id: '11111111-2222-4333-8444-555555555555', p: 'windows', v: '1.1.2' }), { id: '11111111-2222-4333-8444-555555555555', p: 'windows', v: '1.1.2' });
  for (const bad of [null, {}, { id: 'x', p: 'windows' }, { id: '11111111-2222-4333-8444-555555555555', p: 'ios' }, { id: '11111111-2222-4333-8444-555555555555', p: 'android', v: '<b>' }]) assert.strictEqual(validPing(bad), null);
  const R = (h, m = 'GET') => new Request('https://x/api/windows', { method: m, headers: h });
  assert.ok(countable(R({}), new URL('https://x/api/windows')));
  assert.ok(countable(R({ Range: 'bytes=0-' }), new URL('https://x/api/windows')));
  assert.ok(!countable(R({ Range: 'bytes=500-' }), new URL('https://x/api/windows')));
  assert.ok(!countable(R({}, 'HEAD'), new URL('https://x/api/windows')));
  assert.ok(!countable(R({}), new URL('https://x/api/windows?check=1')));
  assert.match(today(new Date('2026-12-20T19:00:00Z')), /^2026-12-21$/); // বাংলাদেশ সময়ে পরের দিন
  assert.strictEqual((await call('/api/ping', { method: 'POST', body: '{"id":"bad"}' })).status, 400);
  assert.strictEqual((await call('/api/ping', { method: 'POST', body: JSON.stringify({ id: '11111111-2222-4333-8444-555555555555', p: 'android', v: '1' }) })).status, 200);
  assert.strictEqual((await call('/api/hit', { method: 'POST' })).status, 204);
  assert.strictEqual((await call('/api/stats')).status, 503);
  console.log('PASS stats');
  up.close(); console.log('ALL WEB TESTS PASSED'); process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
