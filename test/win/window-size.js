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
  ['popup', 'popup.html', SIZES.popup.width, SIZES.popup.height],
  ['popup-short', 'popup.html', SIZES.popup.width, POPUP_SHORT, "document.getElementById('bHide').click()"],
  ['popup-small-screen', 'popup.html', 660, 490],
  ['add', 'add.html', SIZES.add.width, SIZES.add.height],
];
app.on('window-all-closed', () => {});
app.whenReady().then(async () => {
  fs.mkdirSync('window-shots', { recursive: true });
  let fail = 0;
  for (const [name, file, width, height, js] of shots) {
    const w = new BrowserWindow({ width, height, useContentSize: true, show: true, webPreferences: { preload: path.join(__dirname, 'window-size-preload.js'), contextIsolation: false, sandbox: false } });
    await w.loadFile(path.join(src, file), { query: { id: 'a' } });
    await new Promise((r) => setTimeout(r, 1200));
    if (js) { await w.webContents.executeJavaScript(js); await new Promise((r) => setTimeout(r, 400)); }
    const m = await w.webContents.executeJavaScript("({w: innerWidth, h: innerHeight, sw: document.documentElement.scrollWidth, cut: [...document.querySelectorAll('.btns .b, .dfoot .btn, .tab, .dx')].filter((e) => e.offsetParent && (e.getBoundingClientRect().right > innerWidth + 1 || e.getBoundingClientRect().bottom > innerHeight + 1) && !e.closest('body.addwin')).length})");
    fs.writeFileSync(path.join('window-shots', name + '.png'), (await w.webContents.capturePage()).toPNG());
    const bad = m.sw > m.w + 1 || m.cut > 0;
    if (bad) fail++;
    console.log(bad ? 'FAIL' : 'PASS', name, JSON.stringify(m));
    w.destroy();
  }
  console.log(fail ? 'WINDOW SIZE TEST FAILED' : 'WINDOW SIZE TEST PASSED');
  app.exit(fail ? 1 : 0);
});
