'use strict';
// আসল Windows-এ পুরো অ্যাপ: পাঠান / নিন জানালা, ফাইল নেওয়া আর পাঠানো। ছবিও তোলে।
//   node test/win/share-e2e.js <ছবির ফোল্ডার>
const path = require('path'), fs = require('fs'), os = require('os'), assert = require('assert'), crypto = require('crypto');
const { spawn } = require('child_process');
const phone = require('../../src/phone'), share = require('../../src/share');

const out = path.resolve(process.argv[2] || 'share-shots');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');

async function connect() {
  let page = null;
  for (let i = 0; i < 60 && !page; i++) {
    await sleep(1000);
    try { page = (await (await fetch('http://127.0.0.1:9334/json/list')).json()).find((t) => t.url.endsWith('index.html')); } catch (e) { /* এখনো চালু হয়নি */ }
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
  const peer = await phone.start({ code: () => 'WXYZ6789', port: 6899, onLink() {}, saveDir: () => other });
  try {
    const { run, shot } = await connect();
    const until = async (expr, what) => { for (let i = 0; i < 100; i++) { if (await run(expr)) return; await sleep(300); } throw new Error('timeout: ' + what); };
    await run(`document.querySelectorAll('dialog[open]').forEach((d) => d.close()); localStorage.setItem('wizShown', '1'); sessionStorage.setItem('bannerX', '1'); document.querySelector('#banner').hidden = true`);
    await sleep(2000);
    await run(`document.querySelectorAll('dialog[open]').forEach((d) => d.close()); document.querySelector('#sdmxPhone').click()`);
    await until(`!!document.querySelector('#sdmxQr svg')`, 'QR');

    assert(await share.sendFile('127.0.0.1:6801', 'ABCD2345', file));
    assert.strictEqual(sha(path.join(dl, path.basename(file))), sha(file));
    await until(`document.querySelector('#sdmxIn').textContent.includes('✔')`, 'received row');
    console.log('PASS the app receives a file on real Windows');
    await shot('1-receive.png');
    assert(await run(`dm.list().then((l) => l.some((i) => i.status === 'done' && i.filename === ${JSON.stringify(path.basename(file))} && i.percent === 100 && !i.url))`), 'not in the list');
    await run(`document.querySelector('#sdmxPhClose').click()`);
    await until(`[...document.querySelectorAll('tr.row .nm')].some((x) => x.textContent.includes(${JSON.stringify(path.basename(file))}))`, 'row');
    console.log('PASS the received file is in the download list');
    await shot('3-list.png');
    await run(`document.querySelector('#sdmxPhone').click()`);

    await run(`document.querySelector('#sdmxModeSend').click(); document.querySelector('#sdmxPick').click()`);
    await until(`document.querySelector('#sdmxPicked').textContent.includes('1')`, 'picked');
    await run(`document.querySelector('#sdmxToAddr').value = '127.0.0.1:6899'; document.querySelector('#sdmxToCode').value = 'wxyz-6789'; document.querySelector('#sdmxSendGo').click()`);
    await until(`document.querySelector('#sdmxOut').textContent.includes('✔')`, 'sent row');
    assert.strictEqual(sha(path.join(other, path.basename(file))), sha(file));
    console.log('PASS the app sends a picked file on real Windows');
    await shot('2-send.png');
    console.log('ALL WINDOWS SHARE TESTS PASSED');
  } finally {
    app.kill(); peer.close(); peer.closeAllConnections();
  }
  process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
