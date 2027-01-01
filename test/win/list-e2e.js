'use strict';
// আসল Windows-এ পুরো অ্যাপ: ZIP নিজে খোলা, লম্বা নাম, সাজানো, একসাথে বাছা, সরানো ও পরিষ্কার। ছবিও তোলে।
//   node test/win/list-e2e.js <ছবির ফোল্ডার>
const path = require('path'), fs = require('fs'), os = require('os'), http = require('http'), zlib = require('zlib'), assert = require('assert');
const { spawn, spawnSync } = require('child_process');
const { crc32 } = require('../../src/zip.js');

const out = path.resolve(process.argv[2] || 'list-shots');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function makeZip(name, text) {
  const n = Buffer.from(name, 'utf8'), data = Buffer.from(text), packed = zlib.deflateRawSync(data);
  const l = Buffer.alloc(30); l.writeUInt32LE(0x04034b50, 0); l.writeUInt16LE(0x800, 6); l.writeUInt16LE(8, 8); l.writeUInt32LE(crc32(data), 14); l.writeUInt32LE(packed.length, 18); l.writeUInt32LE(data.length, 22); l.writeUInt16LE(n.length, 26);
  const c = Buffer.alloc(46); c.writeUInt32LE(0x02014b50, 0); c.writeUInt16LE(0x800, 8); c.writeUInt16LE(8, 10); c.writeUInt32LE(crc32(data), 16); c.writeUInt32LE(packed.length, 20); c.writeUInt32LE(data.length, 24); c.writeUInt16LE(n.length, 28);
  const at = 30 + n.length + packed.length, e = Buffer.alloc(22);
  e.writeUInt32LE(0x06054b50, 0); e.writeUInt16LE(1, 8); e.writeUInt16LE(1, 10); e.writeUInt32LE(46 + n.length, 12); e.writeUInt32LE(at, 16);
  return Buffer.concat([l, n, packed, c, n, e]);
}
const zipBody = makeZip('ভেতরে/পড়ুন.txt', 'SmartDM zip test');
const LONG = 'Windows_11_Bangla_Edition_Official_Full_Setup_x64_December_2026_Cumulative_Update_Final_Release.iso';
const srv = http.createServer((q, res) => {
  const body = q.url.includes('.zip') ? zipBody : Buffer.alloc(q.url.includes('small') ? 1000 : 300000, 1);
  res.writeHead(200, { 'content-length': body.length }); res.end(body);
});

async function connect() {
  let page = null;
  for (let i = 0; i < 60 && !page; i++) {
    await sleep(1000);
    try { page = (await (await fetch('http://127.0.0.1:9333/json/list')).json()).find((t) => t.url.endsWith('index.html')); } catch (e) { /* এখনো চালু হয়নি */ }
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
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + srv.address().port;
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-list-'));
  const dl = path.join(profile, 'dl');
  fs.writeFileSync(path.join(profile, 'settings.json'), JSON.stringify({ defaultDir: dl, autostart: false, opt: { stats: false, clipboard: false, doneDialog: false, askFirst: false } }));
  const app = spawn(require('electron'), ['.', '--user-data-dir=' + profile, '--remote-debugging-port=9333'], { stdio: 'inherit' });
  try {
    const { run, shot } = await connect();
    const until = async (expr, what) => { for (let i = 0; i < 100; i++) { if (await run(expr)) return; await sleep(300); } throw new Error('timeout: ' + what); };
    await run(`document.querySelectorAll('dialog[open]').forEach((d) => d.close()); localStorage.setItem('wizShown', '1'); sessionStorage.setItem('bannerX', '1'); document.querySelector('#banner').hidden = true; window.confirm = () => true; window.alert = (m) => console.error(m)`);
    for (const f of [LONG, 'file10.bin', 'file2-small.bin', 'pack.zip']) { await run(`dm.add({ url: ${JSON.stringify(base + '/' + f)} }).then((r) => r.ok)`); await sleep(400); }
    await until(`dm.list().then((l) => l.length === 4 && l.every((i) => i.status === 'done') && l.some((i) => i.unzip && i.unzip.state === 'done'))`, 'downloads and unzip');
    assert.strictEqual(fs.readFileSync(path.join(dl, 'pack', 'ভেতরে', 'পড়ুন.txt'), 'utf8'), 'SmartDM zip test');
    assert(!fs.readdirSync(dl).some((n) => n.startsWith('.sdm-unzip')));
    console.log('PASS zip extracted into its own folder on real Windows');
    await sleep(3000); await run(`document.querySelectorAll('dialog[open]').forEach((d) => d.close())`);
    const names = `[...document.querySelectorAll('tr.row .nm')].map((x) => x.textContent)`;
    await shot('1-list.png');
    await run(`(() => { const t = document.querySelector('.tablewrap'); t.scrollTop = t.scrollHeight; })()`); await sleep(300);
    const box = await run(`[...document.querySelectorAll('tr.row .nm')].map((x) => [x.textContent, Math.round(x.getBoundingClientRect().width), x.scrollHeight <= x.clientHeight + 1])`);
    console.log('name boxes', JSON.stringify(box));
    assert(box.every((b) => b[1] > 90), 'name column too narrow');
    await shot('3-long-name.png');
    assert(await run(`(() => { const x = [...document.querySelectorAll('tr.row .nm')].find((e) => e.textContent === '${LONG}'); return x.getBoundingClientRect().height > 30; })()`), 'long name should wrap');
    await run(`(() => { const s = document.querySelector('#sortBy'); s.value = 'name-asc'; s.onchange({ target: s }); })()`); await sleep(500);
    const n = await run(names); assert(n.indexOf('file2-small.bin') < n.indexOf('file10.bin'), n.join());
    console.log('PASS sorted by name');
    await run(`document.querySelector('#pickAll').click()`); await sleep(500);
    assert.strictEqual(await run(`document.querySelectorAll('tr.row.sel').length`), 4);
    await shot('2-selected.png');
    await run(`document.querySelector('#selNone').click()`); await sleep(300);
    for (const f of ['pack.zip', 'file10.bin']) await run(`[...document.querySelectorAll('tr.row')].find((r) => r.querySelector('.nm').textContent === '${f}').querySelector('input.pick').dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true, button: 0 }))`);
    await sleep(500); await run(`document.querySelector('#selDel').click()`);
    await until(`dm.list().then((l) => l.length === 2)`, 'bulk remove');
    assert(!fs.existsSync(path.join(dl, 'pack.zip')) && !fs.existsSync(path.join(dl, 'file10.bin')), 'files should be gone');
    assert(fs.existsSync(path.join(dl, 'pack')), 'extracted folder stays');
    console.log('PASS several removed with their files (Recycle Bin)');
    // নাম বদলানো (আসল Windows ফাইল সিস্টেমে): থাকা নামের ওপর লেখে না
    const rowId = `(await dm.list()).find((i) => i.filename === 'file2-small.bin').id`;
    const no = await run(`(async () => dm.rename(${rowId}, ${JSON.stringify(LONG)}))()`);
    assert(!no.ok, 'must refuse an existing name');
    await run(`(async () => { const id = ${rowId}; const tr = document.querySelector('tr.row[data-id="' + id + '"]'); tr.dispatchEvent(new MouseEvent('contextmenu', { bubbles: true, cancelable: true, clientX: 300, clientY: 300 })); document.querySelector('#ctx [data-a="rename"]').click(); })()`);
    await sleep(300); await run(`document.querySelector('#nmNew').value = 'নতুন নাম'`); await shot('4-rename.png');
    await run(`document.querySelector('#nmOk').click()`);
    await until(`dm.list().then((l) => l.some((i) => i.filename === 'নতুন নাম.bin'))`, 'rename');
    assert(fs.existsSync(path.join(dl, 'নতুন নাম.bin')) && !fs.existsSync(path.join(dl, 'file2-small.bin')));
    assert.strictEqual(fs.statSync(path.join(dl, LONG)).size, 300000);
    console.log('PASS renamed on real Windows, existing name refused');
    await run(`document.querySelector('#btnSet').click()`); await sleep(800);
    await run(`document.querySelector('#sBkSave').scrollIntoView({ block: 'center' })`); await sleep(300); await shot('5-backup-settings.png');
    await run(`document.querySelector('#dlgSet').close()`);
    await sleep(500); await run(`document.querySelector('#btnClearDone').click()`);
    await until(`dm.list().then((l) => l.length === 0)`, 'clear completed');
    assert(fs.existsSync(path.join(dl, LONG)) && fs.existsSync(path.join(dl, 'নতুন নাম.bin')), 'files stay');
    console.log('PASS clear completed keeps the files');
  } finally { spawnSync('taskkill', ['/pid', String(app.pid), '/T', '/F']); }
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
