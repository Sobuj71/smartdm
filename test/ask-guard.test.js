// Chrome চালুর সময় একসাথে অনেক লিংক এলে অনেক জানালা খোলে না
const assert = require('assert');
const fs = require('fs'), path = require('path'), vm = require('vm');
const { createAskGuard } = require('../src/ask-guard');

function harness() {
  let t = 0; const timers = [];
  const opened = [], batches = [];
  const ask = createAskGuard({
    open: (d) => { const w = { url: d.url, focused: 0, dead: false, h: {}, isDestroyed() { return this.dead; }, show() {}, focus() { this.focused++; }, on(e, f) { this.h[e] = f; } }; opened.push(w); return w; },
    batch: (b) => batches.push(b),
    now: () => t, setT: (f, ms) => { const x = { f, at: t + ms }; timers.push(x); return x; }, clearT: (x) => { const i = timers.indexOf(x); if (i >= 0) timers.splice(i, 1); },
  });
  const advance = (ms) => { t += ms; timers.filter((x) => x.at <= t).forEach((x) => { timers.splice(timers.indexOf(x), 1); x.f(); }); };
  return { ask, opened, batches, advance };
}

// ১. Chrome চালুর সময় ৮টা লিংক একসাথে: ১টা জানালা, বাকি ৭টা এক তালিকায়
{
  const h = harness();
  for (let i = 0; i < 8; i++) { h.ask({ url: 'https://x.test/f' + i + '.zip', filename: 'f' + i + '.zip' }); h.advance(100); }
  h.advance(2000);
  assert.strictEqual(h.opened.length, 1); assert.strictEqual(h.batches.length, 1); assert.strictEqual(h.batches[0].links.length, 7);
  console.log('PASS burst of 8 -> 1 window + 1 list of 7');
}
// ২. একই লিংক আবার এলে নতুন জানালা নয়, আগেরটা সামনে আসে
{
  const h = harness();
  h.ask({ url: 'https://x.test/a.exe' }); h.advance(10000); h.ask({ url: 'https://x.test/a.exe' });
  h.advance(5000);
  assert.strictEqual(h.opened.length, 1); assert.strictEqual(h.opened[0].focused, 1); assert.strictEqual(h.batches.length, 0);
  console.log('PASS same link focuses the open window');
}
// ৩. স্বাভাবিক ব্যবহার: কয়েক সেকেন্ড পরপর আলাদা ডাউনলোড -> প্রতিটার নিজের জানালা, দেরি ছাড়াই
{
  const h = harness();
  h.ask({ url: 'https://x.test/1' }); h.advance(6000); h.ask({ url: 'https://x.test/2' }); h.advance(6000); h.ask({ url: 'https://x.test/3' });
  assert.strictEqual(h.opened.length, 3); assert.strictEqual(h.batches.length, 0);
  console.log('PASS separate downloads still open right away');
}
// ৪. দুটো দ্রুত এলে: প্রথমটা জানালায়, দ্বিতীয়টাও (একা থাকায়) জানালায়
{
  const h = harness();
  h.ask({ url: 'https://x.test/1' }); h.advance(500); h.ask({ url: 'https://x.test/2' }); h.advance(2000);
  assert.strictEqual(h.opened.length, 2); assert.strictEqual(h.batches.length, 0);
  console.log('PASS two quick links -> two windows');
}
// ৫. এক্সটেনশন: Chrome চালুর সময় পুরনো ডাউনলোড পাঠায় না, নতুনটা পাঠায়
(async () => {
  const src = fs.readFileSync(path.join(__dirname, '..', 'extension', 'background.js'), 'utf8');
  let created; const sent = [];
  const ev = () => ({ addListener() {} });
  const chrome = {
    runtime: { onInstalled: ev(), onStartup: ev(), onMessage: ev(), getManifest: () => ({ version: 'x' }) },
    contextMenus: { onClicked: ev(), create() {} }, tabs: { onRemoved: ev(), onUpdated: ev(), onActivated: ev() },
    webRequest: { onHeadersReceived: ev(), onBeforeRequest: ev(), onResponseStarted: ev(), onCompleted: ev() },
    downloads: { onCreated: { addListener(f) { created = f; } }, cancel(id, cb) { cb && cb(); }, erase() {} },
    storage: { local: { get: async () => ({ capture: true }), set() {} }, session: { get: async () => ({}), set: async () => {}, remove() {} } },
    cookies: { getAll: async () => [] }, action: { setBadgeText() {}, setBadgeBackgroundColor() {} },
  };
  const fetch = async (u, o) => { if (String(u).includes('/add')) sent.push(JSON.parse(o.body).url); return { ok: true, json: async () => ({ ok: true }) }; };
  vm.runInNewContext(src, { chrome, fetch, URL, Date, setTimeout, console, JSON });
  const old = new Date(Date.now() - 3600e3).toISOString(), fresh = new Date().toISOString();
  await created({ id: 1, url: 'https://x.test/old.zip', state: 'complete', startTime: old });
  await created({ id: 2, url: 'https://x.test/old2.zip', state: 'interrupted', startTime: old });
  await created({ id: 3, url: 'https://x.test/old3.zip', state: 'in_progress', startTime: old });
  await created({ id: 4, url: 'https://x.test/new.zip', state: 'in_progress', startTime: fresh });
  assert.deepStrictEqual(sent, ['https://x.test/new.zip']);
  console.log('PASS extension skips old downloads from Chrome history, sends the new one');
  console.log('ALL ASK-GUARD TESTS PASSED');
})().catch((e) => { console.error(e); process.exit(1); });
