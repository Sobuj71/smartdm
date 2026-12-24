// Electron-এ প্রতিটা জানালা নতুন মাপে খুলে ছবি তোলে, আর পাশে কিছু কাটা পড়ে কিনা দেখে (npx electron test/win/window-size.js)
const { app, BrowserWindow } = require('electron');
const fs = require('fs'), path = require('path');
const { SIZES, POPUP_SHORT } = require('../../src/win-size');
const src = path.join(__dirname, '..', '..', 'src');
const shots = [
  ['main', 'index.html', SIZES.main.width, SIZES.main.height],
  ['main-small-screen', 'index.html', 929, 490],
  ['settings-small-screen', 'index.html', 929, 490, "document.getElementById('btnSet2').click()"],
  ['settings-scrolled', 'index.html', 929, 490, "document.getElementById('btnSet2').click(); setTimeout(() => (document.getElementById('dlgSet').scrollTop = 9999), 200)"],
  ['every-dialog', 'index.html', 929, 490, `(async () => { const bad = []; for (const d of document.querySelectorAll('dialog')) { d.showModal(); d.scrollTop = 9999; await new Promise((r) => setTimeout(r, 100)); const b = d.querySelector('.dx').getBoundingClientRect(); const top = document.elementFromPoint(b.x + b.width / 2, b.y + b.height / 2); if (!b.width || b.bottom > innerHeight || b.top < 0 || !top || !top.classList.contains('dx')) bad.push(d.id); d.querySelector('.dx').click(); if (d.open) bad.push(d.id + ' stayed open'); } if (bad.length) throw new Error(bad.join(', ')); })()`],
  // ডাউনলোড পপআপ ছোট মাপে খোলে; "বিস্তারিত দেখুন" চাপলে পুরো মাপ
  ['popup-short', 'popup.html', SIZES.popup.width, POPUP_SHORT],
  ['popup', 'popup.html', SIZES.popup.width, SIZES.popup.height, "document.getElementById('bHide').click()"],
  ['popup-small-screen', 'popup.html', SIZES.popup.width, 440],
  ['add', 'add.html', SIZES.add.width, SIZES.add.height],
  ['add-more', 'add.html', SIZES.add.width, 440, "document.getElementById('btnMore').click()"],
  ['add-small-screen', 'add.html', 520, 320],
];
app.on('window-all-closed', () => {});
app.whenReady().then(async () => {
  fs.mkdirSync('window-shots', { recursive: true });
  let fail = 0;
  for (const [name, file, width, height, js] of shots) {
    const w = new BrowserWindow({ width, height, useContentSize: true, show: true, webPreferences: { preload: path.join(__dirname, 'window-size-preload.js'), contextIsolation: false, sandbox: false } });
    await w.loadFile(path.join(src, file), { query: { id: 'a' } });
    await new Promise((r) => setTimeout(r, 1200));
    if (js) { try { await w.webContents.executeJavaScript(js); } catch (e) { fail++; console.log('FAIL', name, e.message); } await new Promise((r) => setTimeout(r, 400)); }
    const m = await w.webContents.executeJavaScript("({w: innerWidth, h: innerHeight, sw: document.documentElement.scrollWidth, cut: [...document.querySelectorAll('.btns .b, .dfoot .btn, .tab, .dx')].filter((e) => e.offsetParent && (e.getBoundingClientRect().right > innerWidth + 1 || e.getBoundingClientRect().bottom > innerHeight + 1)).length})");
    fs.writeFileSync(path.join('window-shots', name + '.png'), (await w.webContents.capturePage()).toPNG());
    const bad = m.sw > m.w + 1 || m.cut > 0;
    if (bad) fail++;
    console.log(bad ? 'FAIL' : 'PASS', name, JSON.stringify(m));
    w.destroy();
  }
  console.log(fail ? 'WINDOW SIZE TEST FAILED' : 'WINDOW SIZE TEST PASSED');
  app.exit(fail ? 1 : 0);
});
