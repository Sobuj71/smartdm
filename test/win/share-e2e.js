'use strict';
// আসল Windows-এ পুরো অ্যাপ: পাঠান / নিন জানালা, ফাইল নেওয়া আর পাঠানো। ছবিও তোলে।
//   node test/win/share-e2e.js <ছবির ফোল্ডার>
const path = require('path'), fs = require('fs'), os = require('os'), assert = require('assert'), crypto = require('crypto');
const { spawn } = require('child_process');
const phone = require('../../src/phone'), share = require('../../src/share'), throttle = require('../throttle');

const out = path.resolve(process.argv[2] || 'share-shots');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');

async function connect(file = 'index.html') {
  let page = null;
  for (let i = 0; i < 60 && !page; i++) {
    await sleep(1000);
    try { page = (await (await fetch('http://127.0.0.1:9334/json/list')).json()).find((t) => t.url.endsWith(file)); } catch (e) { /* এখনো চালু হয়নি */ }
  }
  assert(page, 'অ্যাপের জানালা পাওয়া যায়নি');
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((r, j) => { ws.onopen = r; ws.onerror = j; });
  let id = 0; const wait = new Map();
  ws.onmessage = (m) => { const d = JSON.parse(m.data); const w = wait.get(d.id); if (w) { wait.delete(d.id); w(d); } };
  const send = (method, params = {}) => new Promise((r) => { const n = ++id; wait.set(n, r); ws.send(JSON.stringify({ id: n, method, params })); });
  const run = async (expression) => {
    const r = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    if (r.result.exceptionDetails) throw new Error(JSON.stringify(r.result.exceptionDetails));
    return r.result.result.value;
  };
  const shot = async (name) => { const r = await send('Page.captureScreenshot', { format: 'png' }); fs.writeFileSync(path.join(out, name), Buffer.from(r.result.data, 'base64')); };
  return { run, shot };
}

(async () => {
  fs.mkdirSync(out, { recursive: true });
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-share-'));
  const dl = path.join(profile, 'dl'), other = path.join(profile, 'other');
  const file = path.join(profile, 'PC থেকে ফোনে.bin');
  fs.writeFileSync(file, crypto.randomBytes(4 * 1048576 + 3));
  fs.writeFileSync(path.join(profile, 'settings.json'), JSON.stringify({ defaultDir: dl, autostart: false, opt: { stats: false, clipboard: false, doneDialog: false, askFirst: false, phone: { enabled: true, code: 'ABCD2345' } } }));
  const app = spawn(require('electron'), ['.', '--user-data-dir=' + profile, '--remote-debugging-port=9334'], { stdio: 'inherit', env: { ...process.env, SMARTDM_TEST_PICK: file } });
  // দ্বিতীয় যন্ত্র (ফোনের জায়গায়)
  const slowOut = throttle(6900, 6899, 900 * 1024);
  const peer = await phone.start({ code: () => 'WXYZ6789', port: 6899, onLink() {}, saveDir: () => other });
  try {
    let { run, shot } = await connect();
    const until = async (expr, what) => { for (let i = 0; i < 100; i++) { if (await run(expr)) return; await sleep(300); } throw new Error('timeout: ' + what); };
    await run(`document.querySelectorAll('dialog[open]').forEach((d) => d.close()); localStorage.setItem('wizShown', '1'); sessionStorage.setItem('bannerX', '1'); document.querySelector('#banner').hidden = true`);
    await sleep(2000);
    await run(`document.querySelectorAll('dialog[open]').forEach((d) => d.close()); document.querySelector('#sdmxPhone').click()`);
    await until(`!!document.querySelector('#sdmxQr svg')`, 'QR');

    // ধীর পথে দুটো ফাইল: মাঝখানে অগ্রগতি দেখা যায় কিনা। জানালা বন্ধ, তাই নিজে খোলাও যাচাই হয়
    await run(`document.querySelector('#sdmxPhClose').click()`);
    const slowIn = throttle(6902, 6801, 900 * 1024);
    const list = [{ name: path.basename(file), size: fs.statSync(file).size }, { name: 'second.bin', size: fs.statSync(file).size }];
    fs.copyFileSync(file, path.join(profile, 'second.bin'));
    const sendBoth = (async () => {
      const offered = share.offer('127.0.0.1:6902', 'ABCD2345', 'e2e', list);
      await until(`document.querySelector('#sdmxTake') && document.querySelector('#sdmxTake').open`, 'take ask');
      await sleep(400); await shot('0-take-ask.png');
      await run(`document.querySelector('#sdmxTakeYes').click()`);
      assert.strictEqual(await offered, true);
      console.log('PASS the PC asks before receiving files');
      assert(await share.sendFile('127.0.0.1:6902', 'ABCD2345', file, () => {}, { batch: 'e2e', index: 0 }));
      assert(await share.sendFile('127.0.0.1:6902', 'ABCD2345', path.join(profile, 'second.bin'), () => {}, { batch: 'e2e', index: 1 }));
    })();
    const mid = (box) => `(() => { const p = parseInt((document.querySelector('${box} .sdmx-pct') || {}).textContent, 10); return !document.querySelector('#sdmxPage').hidden && p >= 20 && p <= 80; })()`;
    await until(mid('#sdmxIn'), 'receiving progress');
    await shot('4-receiving.png');
    console.log('PASS receiving progress shows and the page opens by itself');
    await sendBoth; slowIn.close();
    assert.strictEqual(sha(path.join(dl, path.basename(file))), sha(file));
    await until(`document.querySelector('#sdmxIn .sdmx-pct').textContent === '100%'`, 'received');
    console.log('PASS the app receives a file on real Windows');
    await until(`!document.querySelector('#sdmxClosed').hidden`, 'closed');
    assert.strictEqual((await share.hello('127.0.0.1:6801', 'ABCD2345')).closed, true);
    assert.strictEqual(await share.sendFile('127.0.0.1:6801', 'ABCD2345', file), false);
    console.log('PASS receiving closes after the files arrive');
    await shot('1-receive.png');
    await run(`document.querySelector('#sdmxAgain').click()`);
    await until(`document.querySelector('#sdmxClosed').hidden && !!document.querySelector('#sdmxQr svg')`, 'reopen');
    assert.strictEqual((await share.hello('127.0.0.1:6801', 'ABCD2345')).closed, false);
    console.log('PASS receive again reopens with the same code');
    assert(await run(`dm.list().then((l) => l.some((i) => i.status === 'done' && i.filename === ${JSON.stringify(path.basename(file))} && i.percent === 100 && !i.url))`), 'not in the list');
    await run(`document.querySelector('#sdmxPhClose').click()`);
    await until(`[...document.querySelectorAll('tr.row .nm')].some((x) => x.textContent.includes(${JSON.stringify(path.basename(file))}))`, 'row');
    await sleep(500);
    console.log('PASS the received file is in the download list');
    await shot('3-list.png');
    await run(`document.querySelector('#sdmxPhone').click()`);

    await run(`document.querySelector('#sdmxModeSend').click(); document.querySelector('#sdmxPick').click()`);
    await until(`document.querySelector('#sdmxPicked').textContent.includes('1')`, 'picked');
    await run(`document.querySelector('#sdmxToAddr').value = '127.0.0.1:6900'; document.querySelector('#sdmxToCode').value = 'wxyz-6789'; document.querySelector('#sdmxJoin').click()`);
    await until(`!document.querySelector('#sdmxStep2').hidden`, 'connected');
    await run(`document.querySelector('#sdmxSendGo').click()`);
    await until(mid('#sdmxOut'), 'sending progress');
    await shot('5-sending.png');
    console.log('PASS sending progress shows');
    await until(`!!document.querySelector('#sdmxOut .sdmx-card.good')`, 'sent'); // ১০০% দেখালেও অন্য প্রান্ত তখনো ফাইল গোছাতে পারে
    assert.strictEqual(sha(path.join(other, path.basename(file))), sha(file));
    console.log('PASS the app sends a picked file on real Windows');
    await shot('2-send.png');

    // ফোন কানেক্ট: Accept জিজ্ঞেস, তারপর ফোনের ছবি দেখা আর নামানো
    const token = 'ABCDEFGHJKMNPQRSTUVWXYZ234567892';
    const colors = ['logo.png'];
    const pic = fs.readFileSync(path.join(__dirname, '../../src', colors[0]));
    const shots = Array.from({ length: 8 }, (_, i) => { const f = path.join(profile, `IMG_${1001 + i}.png`); fs.writeFileSync(f, pic); return { kind: 'photos', id: String(i), name: path.basename(f), path: f }; });
    for (const [i, name] of ['বেতনের হিসাব.xlsx', 'রিপোর্ট.pdf'].entries()) { const f = path.join(profile, name); fs.writeFileSync(f, pic); shots.push({ kind: 'docs', id: 'd' + i, name, path: f }); }
    const phoneSrv = await require('../fake-phone')({ token: () => token, thumb: pic, files: shots, port: 6898 });
    await run(`document.querySelector('#sdmxModeRecv').click(); document.querySelector('#sdmxPhClose').click()`);
    const asked = fetch('http://127.0.0.1:6801/connect', { method: 'POST', headers: { 'X-SmartDM-Code': 'ABCD2345' }, body: JSON.stringify({ name: 'Galaxy A54', port: 6898, token }) }).then((r) => r.json());
    await until(`document.querySelector('#sdmxAsk').open`, 'ask');
    await sleep(500); await shot('6-accept.png');
    await run(`document.querySelector('#sdmxAccept').click()`);
    assert.strictEqual((await asked).accepted, true);
    console.log('PASS the PC asks before connecting');
    await until(`!document.querySelector('#sdmxLink').hidden`, 'linked');
    assert(!(await run(`!!document.querySelector('#sdmxGrid')`)), 'the file page must not browse the phone');
    await sleep(500); await shot('7-linked.png');
    const relink = async () => {
      const a = fetch('http://127.0.0.1:6801/connect', { method: 'POST', headers: { 'X-SmartDM-Code': 'ABCD2345' }, body: JSON.stringify({ name: 'Galaxy A54', port: 6898, token }) }).then((r) => r.json());
      await until(`document.querySelector('#sdmxAsk').open`, 'ask again');
      await run(`document.querySelector('#sdmxAccept').click()`);
      assert.strictEqual((await a).accepted, true);
      await until(`!document.querySelector('#sdmxLink').hidden`, 'linked again');
    };
    // ফোন থেকে দুটো ফাইল: প্রথমটার পরও যুক্ত, দুটোই এলে বন্ধ
    const two = [{ name: 'a.bin', size: pic.length }, { name: 'b.bin', size: pic.length }];
    for (const n of two) fs.writeFileSync(path.join(profile, n.name), pic);
    assert(await share.offer('127.0.0.1:6801', 'ABCD2345', 'ln', two));
    assert(await share.sendFile('127.0.0.1:6801', 'ABCD2345', path.join(profile, 'a.bin'), () => {}, { batch: 'ln', index: 0 }));
    await sleep(1000);
    assert(!(await run(`document.querySelector('#sdmxLink').hidden`)), 'closed after the first file');
    assert(await share.sendFile('127.0.0.1:6801', 'ABCD2345', path.join(profile, 'b.bin'), () => {}, { batch: 'ln', index: 1 }));
    await until(`document.querySelector('#sdmxLink').hidden`, 'closed after upload');
    console.log('PASS the connection closes after the last file from the phone');
    await run(`document.querySelector('#sdmxAgain').click()`);
    await relink();
    await run(`document.querySelector('#sdmxLinkEnd').click()`);
    await until(`document.querySelector('#sdmxLink').hidden`, 'unlinked');
    console.log('PASS disconnect works');
    phoneSrv.close(); phoneSrv.closeAllConnections();

    // ডিভাইস অ্যাক্সেস: অন্য যন্ত্র এই PC-তে ঢোকে, তারপর এই PC অন্য যন্ত্রে
    const access = require('../../src/access');
    await run(`document.querySelector('#sdmxAccBtn').click()`);
    ({ run, shot } = await connect('access.html')); // আলাদা জানালা
    await until(`!!document.querySelector('#sdmxAccOn')`, 'access window');
    console.log('PASS device access opens in its own window');
    await run(`document.querySelector('#sdmxAccOn').click()`);
    await until(`!!document.querySelector('#sdmxAccMe').textContent`, 'access on');
    const coming = access.connect('127.0.0.1:6804', { name: 'Galaxy A54', kind: 'phone' });
    await until(`document.querySelector('#sdmxAccAsk').open`, 'access ask');
    await sleep(400); await shot('10-access-ask.png');
    await run(`document.querySelector('#sdmxAccYes').click()`);
    const inside = await coming;
    assert((await inside.list('')).length > 0);
    await until(`document.querySelectorAll('#sdmxAccWhoList button').length === 1`, 'session shown');
    await shot('11-access-on.png');
    await run(`document.querySelector('#sdmxAccWhoList button').click()`);
    await sleep(500);
    await assert.rejects(inside.list(''), /closed/);
    console.log('PASS the PC lets a device in only after Allow, and closing cuts it');

    const shared = path.join(profile, 'shared'); fs.mkdirSync(shared); fs.writeFileSync(path.join(shared, 'ফোনের ছবি.bin'), crypto.randomBytes(1048576 + 5));
    let h;
    h = access.createHost({ roots: [{ id: 'Phone', name: 'ফোনের স্টোরেজ', dir: shared }], port: 6897, findPort: 0, name: 'Galaxy A54', kind: 'phone', onAsk: () => setTimeout(() => h.answer(h.state().ask.id, true), 1500) });
    await h.start();
    await run(`document.querySelector('#sdmxAccAddr').value = '127.0.0.1:6897'; document.querySelector('#sdmxAccGo').click()`);
    await until(`/\\d/.test(document.querySelector('#sdmxAccMine').textContent)`, 'code shown');
    await until(`!document.querySelector('#sdmxAccLink').hidden && document.querySelectorAll('[data-side="there"] .sdmx-frow').length === 1`, 'connected');
    const clickRow = (side, name) => run(`[...document.querySelectorAll('[data-side="${side}"] .sdmx-frow')].find((r) => r.textContent.includes(${JSON.stringify(name)})).click()`);
    await clickRow('there', 'ফোনের স্টোরেজ');
    await until(`document.querySelectorAll('[data-side="there"] .sdmx-frow').length === 1 && document.querySelector('[data-side="there"] .sdmx-frow').textContent.includes('bin')`, 'remote files');
    await clickRow('there', 'ফোনের ছবি.bin');
    await sleep(300); await shot('12-access-two-panes.png');
    await run(`document.querySelector('[data-side="there"] [data-a="move"]').click()`);
    for (let i = 0; i < 50 && !fs.existsSync(path.join(dl, 'ফোনের ছবি.bin')); i++) await sleep(200);
    assert.strictEqual(sha(path.join(dl, 'ফোনের ছবি.bin')), sha(path.join(shared, 'ফোনের ছবি.bin')));
    // দ্বিতীয় যন্ত্রও একই সাথে যুক্ত; দুটোর মধ্যে বদল করা যায়, একটা বন্ধ করলে অন্যটা থাকে
    const lap = path.join(profile, 'laptop'); fs.mkdirSync(lap); fs.writeFileSync(path.join(lap, 'ল্যাপটপের ফাইল.bin'), 'x');
    let h2;
    h2 = access.createHost({ roots: [{ id: 'Laptop', name: 'ল্যাপটপ', dir: lap }], port: 6896, findPort: 0, name: 'My-Laptop', onAsk: () => setTimeout(() => h2.answer(h2.state().ask.id, true), 300) });
    await h2.start();
    await run(`document.querySelector('#sdmxAccAddr').value = '127.0.0.1:6896'; document.querySelector('#sdmxAccGo').click()`);
    const there = (text) => `[...document.querySelectorAll('[data-side="there"] .sdmx-frow')].some((r) => r.textContent.includes(${JSON.stringify(text)}))`;
    await until(`document.querySelectorAll('#sdmxAccDevs button').length === 2 && ${there('ল্যাপটপ')}`, 'second device');
    await sleep(300); await shot('13-access-two-devices.png');
    await run(`document.querySelector('#sdmxAccDevs button').click()`);
    await until(there('ফোনের ছবি.bin'), 'back to the first, same folder');
    await run(`document.querySelector('#sdmxAccClose').click()`);
    await until(`document.querySelectorAll('#sdmxAccDevs button').length === 1 && ${there('ল্যাপটপ')}`, 'one left');
    await run(`document.querySelector('#sdmxAccClose').click()`);
    await until(`document.querySelector('#sdmxAccLink').hidden`, 'closed');
    await h.stop(); await h2.stop();
    // পাসওয়ার্ডে ঢোকা: অনুমতি চাপা লাগে না
    await run(`document.querySelector('#sdmxAccPw').value = 'laptop-secret-99'; document.querySelector('#sdmxAccPwSave').click()`);
    await until(`document.querySelector('#sdmxAccPwState').textContent.includes('চালু')`, 'password on');
    const byPw = await access.connect('127.0.0.1:6804', { name: 'Galaxy A54', kind: 'phone', password: 'laptop-secret-99', onCode: () => assert.fail('asked') });
    assert((await byPw.list('')).some((f) => /^drive/.test(f.id)), 'drives are shown');
    assert((await byPw.list('driveC')).length > 0);
    await until(`document.querySelector('#sdmxAccLog').textContent.includes('Galaxy A54')`, 'log');
    await sleep(300); await shot('14-password.png');
    await byPw.revoke();
    await until(`document.querySelector('#sdmxAccPwState').textContent.includes('বন্ধ আছে')`, 'revoked');
    console.log('PASS password access and revoke, with the C: drive');
    console.log('PASS two devices stay connected together');
    console.log('PASS the PC opens a device and downloads from it');
    console.log('ALL WINDOWS SHARE TESTS PASSED');
  } finally {
    app.kill(); slowOut.close(); peer.close(); peer.closeAllConnections();
  }
  process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
