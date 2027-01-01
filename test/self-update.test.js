// "নামান" চাপলে অ্যাপ নিজেই সাইট থেকে ইনস্টলার নামিয়ে চালু করে কিনা, নকল net/shell দিয়ে দেখা।
const fs = require('fs'), path = require('path'), os = require('os'), assert = require('assert');
const src = fs.readFileSync(path.join(__dirname, '../src/main.js'), 'utf8');
const block = src.slice(src.indexOf('  let updating = false;'), src.indexOf("  setTimeout(checkUpdate"));
assert(block.includes("'dm:openReleases'"), 'handler not found');
assert(!/github/i.test(block), 'no GitHub in the self-update');
const plat = require('../src/platform');
async function run(chunks, opts = {}) {
  const os_ = opts.os || 'win32', env = opts.env || {};
  const fakePlat = { installer: () => plat.installer(os_, 'x64', env) };
  const relaunched = [];
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-'));
  const handlers = {}, sent = [], opened = [], external = []; let quit = 0;
  const body = { getReader() { let i = 0; return { read: async () => (i < chunks.length ? { done: false, value: chunks[i++] } : { done: true }) }; } };
  const total = opts.total != null ? opts.total : chunks.reduce((a, c) => a + c.length, 0);
  const net = { fetch: async (u) => { assert(u.endsWith(fakePlat.installer().api)); if (opts.fail) throw new Error('offline'); return { ok: true, body, headers: { get: (k) => (k === 'content-length' ? String(total) : null) } }; } };
  const app = { getVersion: () => '1.1.1', getPath: () => tmp, quit: () => { quit++; }, relaunch: (o) => relaunched.push(o) };
  const shell = { openPath: async (f) => { opened.push(f); return ''; }, openExternal: (u) => external.push(u) };
  const ipcMain = { handle: (k, f) => { handlers[k] = f; } };
  const BrowserWindow = { getAllWindows: () => [{ isDestroyed: () => false, webContents: { send: (c, v) => sent.push([c, v]) } }] };
  const SITE = 'https://example.test', latest = '1.1.50'; let quitting = false;
  const f = new Function('net', 'app', 'shell', 'ipcMain', 'BrowserWindow', 'SITE', 'latest', 'quitting', 'fs', 'path', 'setTimeout', 'plat', 'process', block);
  f(net, app, shell, ipcMain, BrowserWindow, SITE, latest, quitting, fs, path, (fn) => fn(), fakePlat, { platform: os_, env });
  const r = await handlers['dm:openReleases']();
  return { r, sent, opened, external, quit, tmp, relaunched };
}
(async () => {
  const a = new Uint8Array(1000).fill(65), b = new Uint8Array(500).fill(66);
  let x = await run([a, b]);
  assert.strictEqual(x.r.ok, true);
  assert.strictEqual(x.opened.length, 1); assert(x.opened[0].endsWith('SmartDM-Setup-1.1.50.exe'));
  assert.strictEqual(fs.statSync(x.opened[0]).size, 1500, 'whole installer written');
  assert.strictEqual(x.quit, 1, 'app closes so the installer can replace it');
  assert(x.sent.some(([, p]) => p.pct === 66) && x.sent.some(([, p]) => p.done), 'progress and done sent');
  x = await run([a], { total: 5000 });
  assert.strictEqual(x.r.ok, false); assert.strictEqual(x.opened.length, 0); assert.strictEqual(x.quit, 0);
  assert.deepStrictEqual(x.external, ['https://example.test/api/windows'], 'half download falls back to the browser');
  x = await run([], { fail: true });
  assert.strictEqual(x.r.ok, false); assert.strictEqual(x.external.length, 1);
  if (process.platform !== 'win32') { // চলতে থাকা AppImage নিজের জায়গাতেই বদলায়
    const img = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-img-')), 'SmartDM.AppImage'); fs.writeFileSync(img, 'old');
    x = await run([a], { os: 'linux', env: { APPIMAGE: img } });
    assert.strictEqual(x.r.ok, true); assert.strictEqual(fs.statSync(img).size, 1000); assert.ok(fs.statSync(img).mode & 0o111);
    assert.deepStrictEqual(x.relaunched, [{ execPath: img, args: [] }]); assert.strictEqual(x.quit, 1);
  }
  console.log('PASS self-update downloads the installer from the website and starts it');
})().catch((e) => { console.error(e); process.exit(1); });
