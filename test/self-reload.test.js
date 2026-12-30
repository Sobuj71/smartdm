// অ্যাপ আপডেটের পর "Load unpacked" এক্সটেনশন নিজে একবার Reload করে কিনা; আর ওয়েবসাইটের zip যেন extension/ ফোল্ডারের সাথে মেলে।
const fs = require('fs'), path = require('path'), assert = require('assert'), { execFileSync } = require('child_process');
const src = fs.readFileSync(path.join(__dirname, '../extension/background.js'), 'utf8');
const block = src.slice(src.indexOf('function newerVer'), src.indexOf('async function cookieFor'));
async function run({ mine = '1.1.11', ext, store = {}, storeBuild = false }) {
  let n = 0;
  const chrome = { runtime: { getManifest: () => ({ version: mine }), reload: () => { n++; } }, storage: { local: { get: async (d) => ({ ...d, ...store }), set: async (v) => Object.assign(store, v) } } };
  const selfReload = new Function('chrome', 'STORE_BUILD', block + '; return selfReload;')(chrome, storeBuild);
  const res = () => ({ clone: () => ({ json: async () => ({ ok: true, ext }) }) });
  await selfReload(res()); await selfReload(res());
  return n;
}
(async () => {
  assert.strictEqual(await run({ ext: '1.1.12' }), 1, 'newer: reload exactly once');
  assert.strictEqual(await run({ ext: '1.1.11' }), 0);
  assert.strictEqual(await run({ ext: '1.1.9' }), 0);
  assert.strictEqual(await run({ ext: undefined }), 0, 'old app sends no version');
  assert.strictEqual(await run({ ext: '1.1.12', storeBuild: true }), 0);
  const { startApi } = require('../src/engine');
  const server = await startApi({}, { port: 0, bundledExt: () => '1.1.99' });
  const j = await (await fetch(`http://127.0.0.1:${server.address().port}/ping`, { headers: { 'X-SmartDM': '1' } })).json();
  server.close(); assert.strictEqual(j.ext, '1.1.99');
  const zip = path.join(__dirname, '../web/public/downloads/SmartDM-Chrome-Extension.zip');
  if (process.platform !== 'win32') {
    for (const f of fs.readdirSync(path.join(__dirname, '../extension')).filter((f) => !f.endsWith('.zip'))) {
      assert(execFileSync('unzip', ['-p', zip, f], { maxBuffer: 1e8 }).equals(fs.readFileSync(path.join(__dirname, '../extension', f))), 'website zip is stale: ' + f);
    }
  }
  console.log('PASS extension self-reload' + (process.platform !== 'win32' ? ' and website zip matches' : ''));
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
