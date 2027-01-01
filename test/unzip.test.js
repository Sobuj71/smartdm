'use strict';
// ZIP নিজে খোলা: ফোল্ডারের বাইরে লেখা যাবে না, আগের ফাইল বদলাবে না, ব্যর্থ হলে আধখোলা কিছু থাকবে না
const path = require('path'), fs = require('fs'), os = require('os'), http = require('http'), zlib = require('zlib'), assert = require('assert');
const { extractZip, safeParts } = require('../src/unzip.js');
const { crc32 } = require('../src/zip.js');
const { DownloadManager } = require('../src/engine.js');

function makeZip(files) {
  const locals = [], dir = []; let at = 0;
  for (const f of files) {
    const name = Buffer.from(f.name, 'utf8'), data = Buffer.from(f.data || ''), method = f.method === undefined ? 8 : f.method;
    const packed = method === 8 ? zlib.deflateRawSync(data) : data;
    const crc = f.crc === undefined ? crc32(data) : f.crc, usize = f.usize === undefined ? data.length : f.usize;
    const l = Buffer.alloc(30); l.writeUInt32LE(0x04034b50, 0); l.writeUInt16LE(f.flags || 0, 6); l.writeUInt16LE(method, 8); l.writeUInt32LE(crc, 14); l.writeUInt32LE(packed.length, 18); l.writeUInt32LE(usize, 22); l.writeUInt16LE(name.length, 26);
    locals.push(l, name, packed);
    const c = Buffer.alloc(46); c.writeUInt32LE(0x02014b50, 0); c.writeUInt16LE(f.flags || 0, 8); c.writeUInt16LE(method, 10); c.writeUInt32LE(crc, 16); c.writeUInt32LE(packed.length, 20); c.writeUInt32LE(usize, 24); c.writeUInt16LE(name.length, 28); c.writeUInt32LE(at, 42);
    dir.push(c, name); at += 30 + name.length + packed.length;
  }
  const cd = Buffer.concat(dir), e = Buffer.alloc(22);
  e.writeUInt32LE(0x06054b50, 0); e.writeUInt16LE(files.length, 8); e.writeUInt16LE(files.length, 10); e.writeUInt32LE(cd.length, 12); e.writeUInt32LE(at, 16);
  return Buffer.concat([...locals, cd, e]);
}
const tmp = () => fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-unzip-'));
const put = (d, name, files) => { const f = path.join(d, name); fs.writeFileSync(f, makeZip(files)); return f; };
const tree = (d) => fs.readdirSync(d, { recursive: true }).map((x) => x.split(path.sep).join('/')).sort();

(async () => {
  let d = tmp();
  let f = put(d, 'pack.zip', [{ name: 'a.txt', data: 'hello' }, { name: 'sub/বাংলা.txt', data: 'x'.repeat(100000) }, { name: 'empty.bin', method: 0 }]);
  fs.mkdirSync(path.join(d, 'pack')); fs.writeFileSync(path.join(d, 'pack', 'a.txt'), 'OLD');
  const out = await extractZip(f);
  assert.strictEqual(out, path.join(d, 'pack (1)'));
  assert.deepStrictEqual(tree(out), ['a.txt', 'empty.bin', 'sub', 'sub/বাংলা.txt']);
  assert.strictEqual(fs.readFileSync(path.join(out, 'a.txt'), 'utf8'), 'hello');
  assert.strictEqual(fs.readFileSync(path.join(d, 'pack', 'a.txt'), 'utf8'), 'OLD');
  assert(fs.existsSync(f));
  console.log('PASS extracts into a new folder, existing files untouched');

  d = tmp();
  f = put(d, 'dup.zip', [{ name: 'a.txt', data: '1' }, { name: 'a.txt', data: '2' }]);
  assert.deepStrictEqual(tree(await extractZip(f)), ['a (1).txt', 'a.txt']);
  console.log('PASS duplicate names inside a zip are both kept');

  for (const name of ['../evil.txt', 'a/../../evil.txt', '..\\evil.txt', '/etc/evil', 'C:/evil.txt', '\\\\host\\share\\x', '.. /evil']) {
    d = tmp(); fs.mkdirSync(path.join(d, 'in'));
    f = put(path.join(d, 'in'), 'bad.zip', [{ name: 'ok.txt', data: 'ok' }, { name, data: 'evil' }]);
    await assert.rejects(extractZip(f), /অনিরাপদ/, name);
    assert.deepStrictEqual(tree(d), ['in', 'in/bad.zip'], name);
  }
  assert.deepStrictEqual(safeParts('x/file.txt:stream/CON.txt/name. '), ['x', 'file.txt_stream', '_CON.txt', 'name']);
  console.log('PASS paths that leave the folder are refused');

  for (const [files, why] of [[[{ name: 'a', data: 'x', flags: 1 }], /পাসওয়ার্ড/], [[{ name: 'a', data: 'x' }, { name: 'b', data: 'y', crc: 1 }], /যাচাই/], [[{ name: 'a', data: 'x'.repeat(5000), usize: 10 }], /পড়া/], [[{ name: 'a', data: 'x' }, { name: 'a/b', data: 'y' }], /./]]) {
    d = tmp(); f = put(d, 'no.zip', files);
    await assert.rejects(extractZip(f), why);
    assert.deepStrictEqual(tree(d), ['no.zip']);
  }
  d = tmp(); f = put(d, 'big.zip', [{ name: 'a', data: 'x'.repeat(1000) }]);
  await assert.rejects(extractZip(f, { freeBytes: 500, keepFree: 0 }), /জায়গা/);
  fs.writeFileSync(path.join(d, 'junk.zip'), 'not a zip at all, just some text');
  await assert.rejects(extractZip(path.join(d, 'junk.zip')), /পড়া/);
  assert.deepStrictEqual(tree(d), ['big.zip', 'junk.zip']);
  console.log('PASS locked, damaged, oversized and junk zips leave nothing behind');

  // ডাউনলোড ম্যানেজারের ভেতর দিয়ে
  const body = makeZip([{ name: 'in.txt', data: 'from zip' }]);
  const srv = http.createServer((q, res) => { res.writeHead(200, { 'content-length': body.length }); res.end(body); });
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  d = tmp();
  const m = new DownloadManager({ dataDir: path.join(d, 'data'), defaultDir: path.join(d, 'dl') });
  const done = new Promise((r) => m.once('completed', r));
  const v = await m.add({ url: 'http://127.0.0.1:' + srv.address().port + '/got.zip' });
  await done;
  assert.strictEqual(m.canUnzip(v.id), true);
  const job = m.unzip(v.id);
  assert.strictEqual(m.items.get(v.id).unzip.state, 'busy');
  assert.strictEqual(await job, true);
  assert.strictEqual(fs.readFileSync(path.join(d, 'dl', 'got', 'in.txt'), 'utf8'), 'from zip');
  assert.strictEqual(m.list()[0].unzip.dir, path.join(d, 'dl', 'got'));
  m.items.get(v.id).check = { ok: false };
  assert.strictEqual(m.canUnzip(v.id), false);
  m.items.get(v.id).unzip = { state: 'busy' }; m.saveNow(); m.shutdown();
  const m2 = new DownloadManager({ dataDir: path.join(d, 'data'), defaultDir: path.join(d, 'dl') });
  assert.strictEqual(m2.items.get(v.id).unzip.state, 'fail');
  console.log('PASS a finished .zip download is extracted'); m2.shutdown(); srv.close(); process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
