// main.js-এর "নতুন ভার্সন" খোঁজার অংশটুকু আলাদা করে নকল net.fetch দিয়ে চালানো হয়।
const fs = require('fs'), path = require('path'), assert = require('assert');
const src = fs.readFileSync(path.join(__dirname, '../src/main.js'), 'utf8');
const block = src.slice(src.indexOf('  const SITE ='), src.indexOf("  ipcMain.handle('dm:latest'"));
assert(block.includes('checkUpdate'), 'update block not found');
async function run(installed, responses) {
  const sent = [], asked = [];
  const net = { fetch: async (u) => { asked.push(u); const r = responses.find(([k]) => u.includes(k)); if (!r) throw new Error('offline'); return { ok: r[1] !== null, json: async () => r[1] }; } };
  const app = { getVersion: () => installed };
  const BrowserWindow = { getAllWindows: () => [{ isDestroyed: () => false, webContents: { send: (c, v) => sent.push([c, v]) } }] };
  const plat = { installer: () => require('../src/platform').installer('win32') };
  const f = new Function('net', 'app', 'BrowserWindow', 'plat', block + '; return { checkUpdate, get latest() { return latest; } };');
  const o = f(net, app, BrowserWindow, plat);
  await o.checkUpdate();
  return { latest: o.latest, sent, asked };
}
(async () => {
  let r = await run('1.1.1', [['/api/windows?check', { ok: true, version: '1.1.31', from: 'r2' }]]);
  assert.strictEqual(r.latest, '1.1.31'); assert.deepStrictEqual(r.sent, [['dm:newVersion', '1.1.31']]);
  assert.strictEqual(r.asked.length, 1, 'site answered, GitHub not asked');
  r = await run('1.1.31', [['/api/windows?check', { ok: true, version: '1.1.31' }]]);
  assert.strictEqual(r.latest, null); assert.strictEqual(r.sent.length, 0);
  r = await run('1.1.1', [['/api/windows?check', { ok: false, from: 'github' }], ['api.github.com', { tag_name: 'v1.1.2' }]]);
  assert.strictEqual(r.latest, null, 'no version on the site: no notice');
  assert(!r.asked.some((u) => u.includes('github')), 'GitHub is never asked');
  r = await run('1.1.1', []);
  assert.strictEqual(r.latest, null, 'fully offline: no notice, no crash');
  assert(src.includes("shell.openExternal(SITE + plat.installer().api)"));
  assert(!/github\.com/i.test(block), 'no GitHub link in the update check');
  console.log('PASS update check (website only, no GitHub)');
})().catch((e) => { console.error(e); process.exit(1); });
