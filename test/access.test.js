// ডিভাইস অ্যাক্সেস: পিসি↔পিসি, আর javac থাকলে ফোনের Java অংশের সাথেও দুই দিকে
'use strict';
const fs = require('fs'), os = require('os'), path = require('path'), assert = require('assert'), crypto = require('crypto');
const { spawn, spawnSync } = require('child_process');
const access = require('../src/access');
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');

(async () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-access-'));
  const desk = path.join(tmp, 'desk'), work = path.join(tmp, 'work'), secret = path.join(tmp, 'secret');
  for (const d of [desk, work, secret, path.join(desk, 'ভেতরে')]) fs.mkdirSync(d, { recursive: true });
  const big = path.join(desk, 'বড় ফাইল.bin');
  fs.writeFileSync(big, crypto.randomBytes(2 * 1048576 + 321));
  fs.writeFileSync(path.join(desk, '.hidden'), 'x');
  fs.writeFileSync(path.join(secret, 's.txt'), 'no');
  let linked = true; try { fs.symlinkSync(secret, path.join(desk, 'শর্টকাট'), 'dir'); } catch (e) { linked = false; }

  let code = '', yes = true, h;
  h = access.createHost({ roots: [{ id: 'Desktop', name: 'Desktop', dir: desk }], port: 0, host: '127.0.0.1', findPort: 0, onAsk: () => setTimeout(() => { const a = h.state().ask; assert.strictEqual(a.sas, code); h.answer(a.id, yes); }, 50) });
  await h.start();
  const addr = '127.0.0.1:' + h.port();

  yes = false;
  await assert.rejects(access.connect(addr, { onCode: (c) => { code = c; } }), /refused/);
  assert.strictEqual(h.state().sessions.length, 0);
  console.log('PASS refused means no access');

  yes = true;
  const c = await access.connect(addr, { onCode: (x) => { code = x; } });
  assert.deepStrictEqual((await c.list('')).map((f) => f.id), ['Desktop']);
  assert.deepStrictEqual((await c.list('Desktop')).map((f) => f.name), ['ভেতরে', 'বড় ফাইল.bin']);
  const got = await c.download('Desktop/বড় ফাইল.bin', work, 'বড় ফাইল.bin');
  assert.strictEqual(sha(got), sha(big));
  assert.strictEqual(await c.upload(got, 'Desktop/ভেতরে'), 'বড় ফাইল.bin');
  assert.strictEqual(await c.upload(got, 'Desktop/ভেতরে'), 'বড় ফাইল (1).bin');
  assert.strictEqual(sha(path.join(desk, 'ভেতরে', 'বড় ফাইল (1).bin')), sha(big));
  await c.upload(got, 'Desktop', { rel: '../../a/b' });
  assert(fs.existsSync(path.join(desk, 'a', 'b', 'বড় ফাইল.bin')));
  console.log('PASS browse, download, upload; nothing is overwritten');

  for (const bad of ['Desktop/..', 'Desktop/../secret', 'Desktop/.hidden', 'Nope', ...(linked ? ['Desktop/শর্টকাট', 'Desktop/শর্টকাট/s.txt'] : [])]) await assert.rejects(c.list(bad), /path|failed/, bad);
  console.log('PASS cannot leave the shared folders');

  const s = h.state().sessions[0];
  h.end(s.id);
  await assert.rejects(c.list('Desktop'), /closed/);
  console.log('PASS closing on the accessed side cuts access at once');
  await h.stop();

  if (spawnSync('javac', ['-version']).status !== 0) { console.log('SKIP Java interop (no javac)'); return; }
  const src = path.join(__dirname, '..', 'android'), out = path.join(tmp, 'classes');
  const jc = spawnSync('javac', ['-encoding', 'UTF-8', '-d', out, path.join(src, 'app/src/main/java/com/mohammadia/smartdm/AccessCore.java'), path.join(src, 'ci/unit/AccessInterop.java')], { encoding: 'utf8' });
  assert.strictEqual(jc.status, 0, jc.stderr);
  const java = (...a) => {
    const p = spawn('java', ['-Dfile.encoding=UTF-8', '-Dsun.jnu.encoding=UTF-8', '-cp', out, 'com.mohammadia.smartdm.AccessInterop', ...a], { env: { ...process.env, LC_ALL: 'C.UTF-8' } });
    p.text = ''; p.stdout.setEncoding('utf8'); p.stdout.on('data', (d) => { p.text += d; }); p.stderr.on('data', () => {});
    return p;
  };
  const until = async (p, re) => { for (let i = 0; i < 300; i++) { const m = p.text.match(re); if (m) return m; await new Promise((r) => setTimeout(r, 100)); } throw new Error('timeout ' + re + ' ' + p.text); };

  // পিসি থেকে ফোনে
  const phone = java('host', desk);
  try {
    const port = (await until(phone, /PORT (\d+)/))[1];
    let mine = '';
    const pc = await access.connect('127.0.0.1:' + port, { onCode: (x) => { mine = x; } });
    assert.strictEqual((await until(phone, /ASK (\d+)/))[1], mine);
    assert.deepStrictEqual((await pc.list('')).map((f) => f.id), ['Phone']);
    assert((await pc.list('Phone')).some((f) => f.name === 'বড় ফাইল.bin'));
    const f = await pc.download('Phone/বড় ফাইল.bin', work, 'phone.bin');
    assert.strictEqual(sha(f), sha(big));
    const name = await pc.upload(f, 'Phone');
    assert.strictEqual(sha(path.join(desk, name)), sha(big));
    await assert.rejects(pc.list('Phone/..'), /path/);
    await pc.close();
    console.log('PASS PC opens the phone (Java host)');
  } finally { phone.kill(); }

  // ফোন থেকে পিসিতে
  let shown = '';
  h = access.createHost({ roots: [{ id: 'Desktop', name: 'Desktop', dir: desk }], port: 0, host: '127.0.0.1', findPort: 0, onAsk: () => setTimeout(() => { const a = h.state().ask; shown = a.sas; h.answer(a.id, true); }, 50) });
  await h.start();
  const j = java('client', '127.0.0.1:' + h.port(), work);
  try {
    await until(j, /DONE/);
    assert.strictEqual(j.text.match(/CODE (\d+)/)[1], shown);
    assert(/LIST .*বড় ফাইল\.bin/.test(j.text) && /REFUSED path/.test(j.text), j.text);
    assert.strictEqual(sha(path.join(desk, j.text.match(/UP (.+)/)[1].trim())), sha(big));
    assert.strictEqual(h.state().sessions.length, 0);
    console.log('PASS phone (Java client) opens the PC');
  } finally { j.kill(); await h.stop(); }
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
