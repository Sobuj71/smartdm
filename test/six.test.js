'use strict';
// নাম বদলানো, টাস্কবারে অগ্রগতি, বাদ রাখা সাইট, ব্যাকআপ
const path = require('path'), fs = require('fs'), os = require('os'), vm = require('vm'), assert = require('assert');
const { DownloadManager } = require('../src/engine.js');
const { progressOf } = require('../src/taskbar.js');
const backup = require('../src/backup.js');

const tmp = () => fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-six-'));
const open = [];
const manager = (dataDir, dir) => { const m = new DownloadManager({ dataDir, defaultDir: dir }); open.push(m); return m; };
const done = (m, dir, id, filename, extra = {}) => { const it = { id, url: 'https://example.com/' + id, type: 'file', dir, filename, status: 'done', size: 3, createdAt: 1, headers: {}, ...extra }; m.items.set(id, it); return it; };
const read = (p) => fs.readFileSync(p, 'utf8');

(async () => {
  // নাম বদলানো
  let dir = tmp(), m = manager(tmp(), dir);
  fs.writeFileSync(path.join(dir, 'a.txt'), 'AAA'); fs.writeFileSync(path.join(dir, 'b.txt'), 'BBB');
  done(m, dir, 'a', 'a.txt');
  assert.strictEqual(m.rename('a', 'নতুন নাম').filename, 'নতুন নাম.txt');
  assert.strictEqual(read(path.join(dir, 'নতুন নাম.txt')), 'AAA');
  assert(!fs.existsSync(path.join(dir, 'a.txt')));
  assert.throws(() => m.rename('a', 'b.txt'), /আগে থেকেই আছে/);
  assert.strictEqual(read(path.join(dir, 'b.txt')), 'BBB');
  assert.strictEqual(read(path.join(dir, 'নতুন নাম.txt')), 'AAA');
  m.items.set('p', { id: 'p', type: 'file', dir, filename: 'soon.txt', status: 'paused', createdAt: 2 });
  assert.throws(() => m.rename('a', 'soon.txt'), /আগে থেকেই আছে/);
  assert.throws(() => m.rename('p', 'x.txt'));
  assert.throws(() => m.rename('a', '  ..  '), /নতুন নাম দিন/);
  const out = m.rename('a', '../../escape.txt').filename;
  assert(!/[\\/]/.test(out) && fs.existsSync(path.join(dir, out)), out);
  assert.strictEqual(m.rename('a', 'C.TXT').filename, 'C.TXT');
  assert.strictEqual(m.rename('a', 'c.txt').filename, 'c.txt');
  console.log('PASS rename keeps the extension, never overwrites, stays in the folder');

  // টাস্কবার
  assert.deepStrictEqual(progressOf([{ status: 'paused' }]), { value: -1, mode: 'none', count: 0 });
  assert.strictEqual(progressOf([{ status: 'downloading', size: 100, percent: 50 }, { status: 'downloading', size: 300, percent: 10 }]).value, 0.2);
  assert.strictEqual(progressOf([{ status: 'downloading', size: 0, percent: 40 }]).value, 0.4);
  assert.strictEqual(progressOf([{ status: 'downloading', size: 0, percent: 0 }]).mode, 'indeterminate');
  console.log('PASS taskbar progress');

  // বাদ রাখা সাইট
  let onCreated, sent = [], store = { capture: true, skipSites: ['example.com'] };
  const noop = { addListener() {} };
  const chrome = { runtime: { getManifest: () => ({ version: '1' }), onInstalled: noop, onStartup: noop, onMessage: noop, getURL: (x) => x, reload() {} },
    storage: { local: { get: async (d) => ({ ...d, ...store }), set: async () => {} }, onChanged: noop, session: { get: async () => ({}), set: async () => {}, remove() {} } },
    contextMenus: { create() {}, onClicked: noop }, downloads: { onCreated: { addListener: (f) => (onCreated = f) }, cancel() {}, erase() {} },
    tabs: { query: async () => [{ url: 'https://app.example.com/files' }], onUpdated: noop, onRemoved: noop, create() {}, sendMessage: async () => [] },
    cookies: { getAll: async () => [] }, webRequest: { onHeadersReceived: noop }, action: { setBadgeText() {}, setBadgeBackgroundColor() {} } };
  const fetch = async (u) => { sent.push(String(u)); return { ok: true, status: 200, clone() { return this; }, json: async () => ({ ok: true }) }; };
  vm.runInNewContext(read(path.join(__dirname, '..', 'extension', 'background.js')), { chrome, fetch, URL, navigator: {}, AbortController, setTimeout: () => 0, clearTimeout: () => {} });
  const grab = async (item) => { sent = []; await onCreated({ state: 'in_progress', startTime: new Date().toISOString(), filename: 'x.zip', id: 1, ...item }); return sent.some((u) => u.endsWith('/add')); };
  assert.strictEqual(await grab({ url: 'https://cdn.other.net/x.zip', referrer: 'https://www.example.com/page' }), false, 'from an excluded site');
  assert.strictEqual(await grab({ url: 'https://files.example.com/x.zip', referrer: 'https://other.net/' }), false, 'file on an excluded site');
  assert.strictEqual(await grab({ url: 'https://cdn.other.net/x.zip', referrer: '' }), false, 'no referrer, excluded tab');
  assert.strictEqual(await grab({ url: 'https://notexample.com/x.zip', referrer: 'https://notexample.com/' }), true, 'other site is taken');
  store = { capture: true };
  assert.strictEqual(await grab({ url: 'https://files.example.com/x.zip', referrer: 'https://example.com/' }), true, 'empty list takes all');
  console.log('PASS excluded sites are left to the browser');

  // ব্যাকআপ
  dir = tmp(); m = manager(tmp(), dir);
  fs.writeFileSync(path.join(dir, 'kept.txt'), 'abc');
  done(m, dir, 'k', 'kept.txt', { url: 'https://user:SECRETPASS@example.com/kept.txt', headers: { Cookie: 'SECRETCOOKIE', Authorization: 'SECRETAUTH' }, ftp: { user: 'u', pass: 'SECRETFTP' } });
  fs.writeFileSync(path.join(dir, 'half.bin'), 'someone else');
  m.items.set('h', { id: 'h', url: 'https://example.com/half.bin', type: 'file', dir, filename: 'half.bin', status: 'paused', createdAt: 2, size: 10, segments: [{ start: 0, end: 9, downloaded: 4 }], headers: {} });
  const text = backup.make({ version: '1', items: [...m.items.values()], settings: { defaultDir: dir, maxActive: 2, rpcSecret: 'SECRETTOP', opt: { theme: 'mac', rpcSecret: 'SECRETRPC', headerSets: '[a]\nCookie: SECRETSET', avPath: 'C:\\evil.exe', avScan: true, proxy: { enabled: true, host: 'h', port: 1, user: 'u', pass: 'SECRETPROXY' } } } });
  assert(!/SECRET|evil\.exe/.test(text), text);
  const data = backup.read(text);
  assert.strictEqual(data.settings.opt.theme, 'mac');
  const fresh = manager(tmp(), dir);
  assert.strictEqual(fresh.importItems(data.items), 2);
  assert.strictEqual(fresh.importItems(data.items), 0, 'twice adds nothing');
  assert.strictEqual(fresh.items.get('k').status, 'done');
  const h = fresh.items.get('h');
  assert.strictEqual(h.status, 'paused');
  assert.notStrictEqual(h.filename, 'half.bin', 'an existing file is not overwritten');
  assert.throws(() => backup.read('{"a":1}'), /ব্যাকআপ ফাইল নয়/);
  const bad = JSON.parse(text);
  bad.items = [{ id: 'x', type: 'file', url: 'https://a/b', dir, filename: '..\\..\\x' }, { id: 'y', type: 'torrent', url: 'magnet:?xt=a', dir, tfiles: ['../../x'] }, { id: 'z', type: 'file', url: 'https://a/b', dir: 'relative' }];
  assert.strictEqual(backup.read(JSON.stringify(bad)).items.length, 0);
  console.log('PASS backup has no secrets and restores without overwriting');
  open.forEach((x) => { clearInterval(x._tick); clearInterval(x._sched); clearTimeout(x._saveTimer); });
  console.log('ALL SIX-FEATURE TESTS PASSED');
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
