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

  // ধরন অনুযায়ী দেখা: নথি তালিকায় আসে, সেখান থেকে নামানো যায়, বাইরে যাওয়া যায় না
  fs.copyFileSync(big, path.join(desk, 'ভেতরে', 'হিসাব.pdf'));
  const docs = await c.list('@docs');
  assert.deepStrictEqual(docs.map((f) => f.name), ['হিসাব.pdf']);
  assert.strictEqual(sha(await c.download('@docs/' + docs[0].id, work, 'kind.pdf')), sha(big));
  assert.strictEqual((await c.thumb('@docs/' + docs[0].id)).length, 0);
  for (const bad of ['@nope', '@docs/' + encodeURIComponent('Desktop/../secret'), '@toString']) await assert.rejects(c.download(bad.includes('/') ? bad : bad + '/x', work, 'x'), /path|failed/, bad);
  fs.rmSync(path.join(desk, 'ভেতরে', 'হিসাব.pdf'));
  console.log('PASS browse by kind');

  const s = h.state().sessions[0];
  h.end(s.id);
  await assert.rejects(c.list('Desktop'), /closed/);
  console.log('PASS closing on the accessed side cuts access at once');
  // কপি-পেস্ট দুই দিকে
  {
    let held = 'শুরু';
    const hc = access.createHost({ roots: [], port: 0, host: '127.0.0.1', findPort: 0, clip: { get: () => held, set: (t) => { held = t; } }, onAsk: () => setTimeout(() => hc.answer(hc.state().ask.id, true), 20) });
    await hc.start();
    const cc = await access.connect('127.0.0.1:' + hc.port());
    assert.strictEqual(await cc.clipGet(), 'শুরু');
    await cc.clipSet('নতুন লেখা');
    assert.strictEqual(held, 'নতুন লেখা');
    assert.strictEqual(await cc.clipGet(), 'নতুন লেখা');
    await cc.close(); await hc.stop();
    console.log('PASS copy and paste over an approved connection');
  }

  // স্ক্রিন: চালু না থাকলে কিছুই যায় না; চালু থাকলে ছবি আসে আর চাপ পৌঁছায়
  {
    let open = false; const got = [];
    const hs = access.createHost({ roots: [], port: 0, host: '127.0.0.1', findPort: 0, onAsk: () => setTimeout(() => hs.answer(hs.state().ask.id, true), 20),
      screen: { frame: () => (open ? { data: Buffer.from('JPEG'), w: 1280, h: 720 } : null), input: (c) => { if (open) got.push(c); return open; } } });
    await hs.start();
    const cs = await access.connect('127.0.0.1:' + hs.port());
    await assert.rejects(cs.screen(), /off/);
    await assert.rejects(cs.input({ t: 'tap', x: 1, y: 2 }), /off/);
    open = true;
    const f = await cs.screen();
    assert(f.w === 1280 && f.h === 720 && f.data.toString() === 'JPEG');
    await cs.input({ t: 'text', s: 'বাংলা & more' });
    assert.deepStrictEqual(got, [{ t: 'text', s: 'বাংলা & more' }]);
    await cs.close(); await hs.stop();
    console.log('PASS screen view and control only when allowed');
  }

  // পাসওয়ার্ডে ঢোকা: অনুমতি চাওয়া হয় না, ভুলে আটকায়, সব বাতিল করা যায়
  assert.throws(() => h.setPassword('short'), /weak/);
  h.setPassword('অনেক-বড়-পাসওয়ার্ড');
  let asked = false;
  const p1 = await access.connect(addr, { password: 'অনেক-বড়-পাসওয়ার্ড', onCode: () => { asked = true; } });
  assert(!asked && h.state().sessions.some((x) => x.pw));
  assert((await p1.list('Desktop')).length);
  for (let i = 0; i < 5; i++) await assert.rejects(access.connect(addr, { password: 'wrong-password' }), /password/);
  await assert.rejects(access.connect(addr, { password: 'অনেক-বড়-পাসওয়ার্ড' }), /locked/);
  console.log('PASS password access; wrong tries lock it');
  await p1.revoke();
  assert(!h.hasPassword() && h.state().sessions.length === 0);
  console.log('PASS revoke all from the other device');
  await h.stop();

  // চার যন্ত্র (২ ফোন, ল্যাপটপ, PC): প্রত্যেকে বাকি তিনটায় যুক্ত, সব কপি একসাথে
  const names = ['phone1', 'phone2', 'laptop', 'pc'], hosts = [];
  for (const n of names) {
    const dir = path.join(tmp, n); fs.mkdirSync(dir); fs.writeFileSync(path.join(dir, n + '.bin'), crypto.randomBytes(1048576 + 7));
    const host = access.createHost({ roots: [{ id: 'R', name: n, dir }], port: 0, host: '127.0.0.1', findPort: 0, name: n, onAsk: () => setTimeout(() => host.answer(host.state().ask.id, true), 20) });
    await host.start(); hosts.push(host);
  }
  const conns = [];
  for (let i = 0; i < 4; i++) for (let j = 0; j < 4; j++) if (i !== j) conns.push({ i, j, c: await access.connect('127.0.0.1:' + hosts[j].port(), { name: names[i] }) });
  assert(hosts.every((x) => x.state().sessions.length === 3));
  await Promise.all(conns.map(async ({ i, j, c }) => {
    const file = names[j] + '.bin', got = await c.download('R/' + file, path.join(tmp, 'got-' + names[i]), file);
    assert.strictEqual(sha(got), sha(path.join(tmp, names[j], file)));
    await c.upload(path.join(tmp, names[i], names[i] + '.bin'), 'R', {});
  }));
  for (let j = 0; j < 4; j++) { // তিন যন্ত্রের তোলা ফাইল আলাদা নামে, অক্ষত
    const files = fs.readdirSync(path.join(tmp, names[j])).sort();
    assert.strictEqual(files.length, 4, files.join());
    for (let i = 0; i < 4; i++) if (i !== j) assert.strictEqual(sha(path.join(tmp, names[j], names[i] + '.bin')), sha(path.join(tmp, names[i], names[i] + '.bin')));
  }
  await conns[0].c.close();
  await conns[1].c.list('R');
  assert.strictEqual(hosts[conns[0].j].state().sessions.length, 2);
  console.log('PASS four devices hold twelve links and copy both ways at once; closing one keeps the rest');
  for (const x of hosts) await x.stop();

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
    const pw = await access.connect('127.0.0.1:' + port, { password: 'phone-secret-99', onCode: () => assert.fail('asked') });
    assert((await pw.list('Phone')).length);
    await assert.rejects(access.connect('127.0.0.1:' + port, { password: 'nope-nope-nope' }), /password/);
    const photos = await pc.list('@photos');
    assert.deepStrictEqual(photos.map((f) => f.name), ['a.jpg']);
    assert.strictEqual(sha(await pc.download('@photos/' + photos[0].id, work, 'a.jpg')), sha(big));
    assert.strictEqual((await pc.thumb('@photos/' + photos[0].id)).toString(), 'THUMB');
    await pc.close();
    console.log('PASS PC opens the phone (Java host)');
  } finally { phone.kill(); }

  // ফোন থেকে পিসিতে
  let shown = '';
  h = access.createHost({ roots: [{ id: 'Desktop', name: 'Desktop', dir: desk }], port: 0, host: '127.0.0.1', findPort: 0, onAsk: () => setTimeout(() => { const a = h.state().ask; shown = a.sas; h.answer(a.id, true); }, 50) });
  await h.start();
  h.setPassword('laptop-secret-99');
  const jp = java('password', '127.0.0.1:' + h.port(), 'laptop-secret-99');
  try { await until(jp, /DONE/); assert(/LIST .*Desktop|LIST .+/.test(jp.text), jp.text); console.log('PASS phone (Java client) enters the PC by password'); } finally { jp.kill(); }
  h.setPassword(null);
  const j = java('client', '127.0.0.1:' + h.port(), work);
  try {
    await until(j, /DONE/);
    assert.strictEqual(j.text.match(/CODE (\d+)/)[1], shown);
    assert(/LIST .*বড় ফাইল\.bin/.test(j.text) && /REFUSED path/.test(j.text), j.text);
    assert.strictEqual(sha(path.join(desk, j.text.match(/UP (.+)/)[1].trim())), sha(big));
    assert.strictEqual(h.state().sessions.length, 0);
    console.log('PASS phone (Java client) opens the PC');
    // ফোনের পাসওয়ার্ড দিয়ে PC ঢোকে, আর PC-র পাসওয়ার্ড দিয়ে ফোন
  } finally { j.kill(); await h.stop(); }
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
