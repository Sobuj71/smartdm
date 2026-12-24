// Electron-এ প্রতিটা জানালা নতুন মাপে খুলে ছবি তোলে, আর পাশে কিছু কাটা পড়ে কিনা দেখে (npx electron test/win/window-size.js)
const { app, BrowserWindow } = require('electron');
const fs = require('fs'), path = require('path');
const { SIZES, POPUP_SHORT } = require('../../src/win-size');
const src = path.join(__dirname, '..', '..', 'src');
const EVERY = `(async () => { const bad = []; for (const d of document.querySelectorAll('dialog')) { d.showModal(); d.scrollTop = 9999; await new Promise((r) => setTimeout(r, 100)); const b = d.querySelector('.dx').getBoundingClientRect(); const top = document.elementFromPoint(b.x + b.width / 2, b.y + b.height / 2); if (!b.width || b.bottom > innerHeight || b.top < 0 || !top || !top.classList.contains('dx')) bad.push(d.id); if (d.scrollWidth > d.clientWidth + 1) bad.push(d.id + ' scrolls sideways'); d.querySelector('.dx').click(); if (d.open) bad.push(d.id + ' stayed open'); } if (bad.length) throw new Error(bad.join(', ')); })()`;
const shots = [
  ['main', 'index.html', SIZES.main.width, SIZES.main.height],
  ['main-small-screen', 'index.html', 929, 490],
  ['settings-small-screen', 'index.html', 929, 490, "document.getElementById('btnSet2').click()"],
  ['settings-scrolled', 'index.html', 929, 490, "document.getElementById('btnSet2').click(); setTimeout(() => (document.getElementById('dlgSet').scrollTop = 9999), 200)"],
  ['every-dialog', 'index.html', 929, 490, EVERY],
  // ডাউনলোড পপআপ ছোট মাপে খোলে, তারপর ভেতরের লেখার মাপে উচ্চতা ঠিক করে (নিচে ফাঁকা থাকে না)
  ['popup-short', 'popup.html', SIZES.popup.width, POPUP_SHORT],
  ['popup', 'popup.html', SIZES.popup.width, POPUP_SHORT, "document.getElementById('bHide').click()"],
  ['popup-closed-again', 'popup.html', SIZES.popup.width, SIZES.popup.height, "document.getElementById('bHide').click(); setTimeout(() => document.getElementById('bHide').click(), 300)"],
  ['popup-small-screen', 'popup.html', SIZES.popup.width, 440],
  ['done', 'done.html', 460, 250],
  ['add', 'add.html', SIZES.add.width, SIZES.add.height],
  ['add-more', 'add.html', SIZES.add.width, 440, "document.getElementById('btnMore').click()"],
  ['add-small-screen', 'add.html', 520, 320],
  // ইংরেজি ভাষায়ও একই জানালাগুলো
  ['main-en', 'index.html', 929, 490, null, 'en'],
  ['settings-en', 'index.html', 929, 600, "document.getElementById('btnSet2').click()", 'en'],
  ['every-dialog-en', 'index.html', 929, 490, EVERY, 'en'],
  ['wizard-en', 'index.html', 1080, 680, "document.getElementById('sEnable').click()", 'en'],
  ['usage-en', 'index.html', 1080, 680, "document.getElementById('sdmxUsage').click()", 'en'],
  ['phone-en', 'index.html', 1080, 680, "document.getElementById('sdmxPhone').click()", 'en'],
  ['menu-en', 'index.html', 1080, 680, "const r = document.querySelector('tr.row'); if (r) r.dispatchEvent(new MouseEvent('contextmenu', { bubbles: true, clientX: 300, clientY: 200 }))", 'en'],
  ['popup-en', 'popup.html', SIZES.popup.width, POPUP_SHORT, null, 'en'],
  ['add-en', 'add.html', SIZES.add.width, SIZES.add.height, null, 'en'],
  ['done-en', 'done.html', 460, 250, null, 'en'],
];
app.on('window-all-closed', () => {});
app.whenReady().then(async () => {
  fs.mkdirSync('window-shots', { recursive: true });
  let fail = 0;
  for (const [name, file, width, height, js, lang] of shots) {
    const w = new BrowserWindow({ width, height, useContentSize: true, show: true, webPreferences: { preload: path.join(__dirname, 'window-size-preload.js'), contextIsolation: false, sandbox: false } });
    await w.webContents.session.clearStorageData({ storages: ['localstorage'] }); // "বিস্তারিত" খোলা/বন্ধ আগের জানালা থেকে না আসে
    await w.loadFile(path.join(src, file), { query: { id: 'a', lang: lang || 'bn' } });
    await new Promise((r) => setTimeout(r, 1200));
    if (js) { try { await w.webContents.executeJavaScript(js); } catch (e) { fail++; console.log('FAIL', name, e.message); } await new Promise((r) => setTimeout(r, 400)); }
    // জানালা নিজে উচ্চতা চাইলে সেটা বসিয়ে নিচের ফাঁকা মাপা
    const want = await w.webContents.executeJavaScript('window.__h || 0');
    let gap = 0;
    if (want && !name.includes('small')) {
      w.setContentSize(width, Math.round(want)); await new Promise((r) => setTimeout(r, 700));
      gap = await w.webContents.executeJavaScript(`(() => { const d = document.getElementById('details'); const last = document.querySelector('.dw') || document.getElementById('panel') || (d && !d.hidden ? d : document.querySelector('#p-status .btns')); return Math.round(innerHeight - last.getBoundingClientRect().bottom); })()`);
    }
    // ইংরেজি মোডে কোনো জায়গায় (লুকানো পপআপসহ) বাংলা থেকে গেল কিনা
    const left = lang === 'en' ? await w.webContents.executeJavaScript(`(() => { const out = [], BN = /[\\u0980-\\u09FF]/; const ok = (t) => !BN.test(t.replace('বাংলা / English', '').replace(/^বাং$/, ''));
      const it = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT); let n; while ((n = it.nextNode())) if (!/^(SCRIPT|STYLE)$/.test(n.parentNode.nodeName) && !ok(n.nodeValue)) out.push(n.nodeValue.trim());
      document.querySelectorAll('[title],[placeholder],[aria-label]').forEach((e) => ['title', 'placeholder', 'aria-label'].forEach((a) => { if (e.hasAttribute(a) && !ok(e.getAttribute(a))) out.push(e.getAttribute(a)); }));
      if (!ok(document.title)) out.push(document.title); return [...new Set(out)]; })()`) : [];
    const m = await w.webContents.executeJavaScript("({w: innerWidth, h: innerHeight, sw: document.documentElement.scrollWidth, cut: [...document.querySelectorAll('.btns .b, .dfoot .btn, .tab, .dx')].filter((e) => e.offsetParent && (e.getBoundingClientRect().right > innerWidth + 1 || e.getBoundingClientRect().bottom > innerHeight + 1)).length})");
    fs.writeFileSync(path.join('window-shots', name + '.png'), (await w.webContents.capturePage()).toPNG());
    const bad = m.sw > m.w + 1 || m.cut > 0 || gap > 20 || gap < -2 || left.length > 0;
    if (bad) fail++;
    console.log(bad ? 'FAIL' : 'PASS', name, JSON.stringify({ ...m, want, gap, ...(left.length ? { bangla: left } : {}) }));
    w.destroy();
  }
  console.log(fail ? 'WINDOW SIZE TEST FAILED' : 'WINDOW SIZE TEST PASSED');
  app.exit(fail ? 1 : 0);
});
