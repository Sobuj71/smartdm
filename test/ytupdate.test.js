'use strict';
// ভিডিও ইঞ্জিনের নিজে-হালনাগাদ: সই আর হ্যাশ না মিললে কিছুই বদলায় না
const path = require('path'), fs = require('fs'), os = require('os'), crypto = require('crypto'), assert = require('assert');
const { Readable } = require('stream');
const { createEngineUpdater, readKey, verifySig, hashFor, compare } = require('../src/ytupdate.js');

const fx = (n) => fs.readFileSync(path.join(__dirname, 'fixtures', n));
const sha = (b) => crypto.createHash('sha256').update(b).digest('hex');
const { publicKey, privateKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
const mine = { key: publicKey, size: 256 };
function sign(data) { // পরীক্ষার জন্য OpenPGP v4 সই
  const head = Buffer.from([4, 0, 1, 10, 0, 0]);
  const tr = Buffer.from([4, 0xff, 0, 0, 0, head.length]);
  const s = crypto.sign('sha512', Buffer.concat([data, head, tr]), privateKey);
  const body = Buffer.concat([head, Buffer.from([0, 0, 0, 0, 8, 0]), s]);
  return Buffer.concat([Buffer.from([0x89, body.length >> 8, body.length & 255]), body]);
}

(async () => {
  // আসল yt-dlp রিলিজের তালিকা আর সই, অ্যাপে রাখা কী দিয়ে
  const real = readKey(fs.readFileSync(path.join(__dirname, '..', 'src', 'ytdlp-key.asc')));
  const sums = fx('ytdlp-SHA2-256SUMS'), sig = fx('ytdlp-SHA2-256SUMS.sig');
  assert(verifySig(sums, sig, real), 'আসল সই মেলা চাই');
  const bad = Buffer.from(sums); bad[0] ^= 1;
  assert(!verifySig(bad, sig, real)); assert(!verifySig(sums, sign(sums), real));
  assert(/^[0-9a-f]{64}$/.test(hashFor(sums)));
  assert.strictEqual(compare('2026.12.12', '2026.9.30'), 1);
  console.log('PASS real yt-dlp signature verifies, changed list or other key is refused');

  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-yt-'));
  const bundled = path.join(root, 'bundled.exe'); fs.writeFileSync(bundled, '2026.1.1');
  const dir = path.join(root, 'engine');
  let release = '2026.2.2', served = null, signed = true, used = null;
  const open = async (url) => {
    const list = Buffer.from(`${sha(Buffer.from(release))}  yt-dlp.exe\n`);
    const body = url.endsWith('SUMS') ? list : url.endsWith('.sig') ? (signed ? sign(list) : sign(Buffer.from('x'))) : Buffer.from(served || release);
    const r = Readable.from([body]); r.statusCode = 200; return r;
  };
  const make = () => createEngineUpdater({ dir, bundled, open, publicKey: mine, onUse: (f) => { used = f; }, versionOf: async (f) => fs.readFileSync(f, 'utf8') });
  let u = make();
  await u.activate(); assert.strictEqual(used, bundled);

  signed = false; assert.strictEqual((await u.check()).reason, 'error'); assert.strictEqual(used, bundled);
  signed = true; served = '2026.6.6'; assert.strictEqual((await u.check()).reason, 'error'); assert.strictEqual(used, bundled);
  assert(!fs.readdirSync(dir).some((n) => n.endsWith('.exe')), 'বাতিল ফাইল থেকে গেল');
  console.log('PASS bad signature or wrong file: old engine stays, nothing is left behind');

  served = null; assert.deepStrictEqual(await u.check(), { updated: true, version: '2026.2.2' });
  assert.strictEqual(fs.readFileSync(used, 'utf8'), '2026.2.2');
  assert.strictEqual((await u.check()).reason, 'latest');
  used = null; u = make(); await u.activate(); assert.strictEqual(u.version(), '2026.2.2');
  console.log('PASS new engine is downloaded, used, and kept after restart');

  fs.writeFileSync(used, 'tampered'); used = null; u = make(); await u.activate(); assert.strictEqual(used, bundled);
  await u.check(); assert.strictEqual(u.version(), '2026.2.2');
  fs.writeFileSync(bundled, '2026.3.3'); used = null; u = make(); await u.activate(); assert.strictEqual(used, bundled);
  assert.strictEqual((await u.check()).reason, 'older'); assert.strictEqual(used, bundled);
  console.log('PASS changed file is not run; a newer bundled engine wins');
  console.log('ALL ENGINE UPDATE TESTS PASSED');
})().catch((e) => { console.error(e); process.exit(1); });
