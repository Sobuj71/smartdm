// আসল popup.html Electron-এ চালিয়ে অ্যানিমেশনের পরপর ছবি তোলে:  npx electron test/win/orb-shot.js <ফোল্ডার>
const { app, BrowserWindow, ipcMain } = require('electron');
const fs = require('fs');
const path = require('path');
const { SIZES, POPUP_SHORT } = require('../../src/win-size');
const out = path.resolve(process.argv[process.argv.length - 1]);
app.whenReady().then(async () => {
  fs.mkdirSync(out, { recursive: true });
  const w = new BrowserWindow({ width: SIZES.popup.width, height: POPUP_SHORT, useContentSize: true, webPreferences: { preload: path.join(__dirname, 'orb-preload.js'), backgroundThrottling: false } });
  let height = POPUP_SHORT;
  ipcMain.handle('h', (e, h) => { height = h; w.setContentSize(SIZES.popup.width, h); });
  const errors = [];
  w.webContents.on('console-message', (e, level, msg) => { if (level >= 2) errors.push(msg); });
  await w.loadFile(path.join(__dirname, '../../src/popup.html'), { query: { id: 'orb-' + Date.now() } });
  const size = 184 * 1048576, start = Date.now();
  let n = 0;
  for (;;) {
    const t = Date.now() - start;
    if (t > 13000) break;
    const paused = t > 7000 && t < 8400;
    const pct = Math.min(100, Math.max(0, (Math.min(t, 7000) - 1000) / 6000 * 70) + Math.max(0, (t - 8400) / 2000 * 30));
    const status = pct >= 100 ? 'done' : paused ? 'paused' : 'downloading';
    const speed = status === 'downloading' ? 9.4 * 1048576 : 0;
    w.webContents.send('push', { id: new URL(w.webContents.getURL()).searchParams.get('id'), filename: 'Eid-Natok-2026.mp4', url: 'https://example.com/Eid-Natok-2026.mp4', status, percent: pct, size, downloaded: size * pct / 100, speed, eta: speed ? (size - size * pct / 100) / speed : 0, resumable: true, conns: 8, dir: 'Downloads' });
    const img = await w.webContents.capturePage();
    fs.writeFileSync(path.join(out, `f${String(n++).padStart(4, '0')}-${String(t).padStart(5, '0')}.png`), img.toPNG());
    // popup নিজে শেষে window.close() করে; তার আগেই থামি
    if (status === 'done' && t > 12000) break;
    await new Promise((r) => setTimeout(r, 30));
  }
  console.log('frames', n, 'window height', height, 'errors', JSON.stringify(errors));
  app.exit(errors.length || n < 20 ? 1 : 0);
});
