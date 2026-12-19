'use strict';
const { app, BrowserWindow, ipcMain, dialog, shell, Tray, Menu, nativeImage, clipboard } = require('electron');
const path = require('path');
const fs = require('fs');
const { DownloadManager, startApi } = require('./engine');
const { execFile, spawn } = require('child_process');
const cfgExt = require('./config');

let win = null, tray = null, manager = null, quitting = false;
const startHidden = process.argv.includes('--hidden');
const lock = app.requestSingleInstanceLock();
if (!lock) { app.quit(); }

function binPath(name) {
  const cands = [path.join(process.resourcesPath || '', 'bin', name), path.join(__dirname, '..', 'bin', name)];
  return cands.find((p) => fs.existsSync(p)) || null;
}

// IDM-এর মতো ছোট প্রোগ্রেস উইন্ডো: ব্রাউজার থেকে ডাউনলোড এলে পপআপ হয়
const popups = new Map();
function openPopup(id) {
  const old = popups.get(id); if (old && !old.isDestroyed()) { old.show(); old.focus(); return; }
  const { screen } = require('electron'); const wa = screen.getPrimaryDisplay().workArea;
  const w = new BrowserWindow({ width: 520, height: 280, x: wa.x + wa.width - 540, y: wa.y + wa.height - 300, resizable: false, maximizable: false, minimizable: true, alwaysOnTop: true,
    title: 'SmartDM ডাউনলোড', autoHideMenuBar: true, titleBarStyle: 'hidden', titleBarOverlay: { color: '#eef2f9', symbolColor: '#1f2a3c', height: 34 },
    icon: path.join(__dirname, '..', 'build', 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
  w.loadFile(path.join(__dirname, 'popup.html'), { query: { id } });
  popups.set(id, w); w.on('closed', () => popups.delete(id));
}

function showWin() { if (!win) createWindow(); if (win.isMinimized()) win.restore(); win.show(); win.focus(); }

function createWindow() {
  win = new BrowserWindow({ width: 1180, height: 720, minWidth: 900, minHeight: 540, title: 'SmartDM', autoHideMenuBar: true, show: !startHidden,
    titleBarStyle: 'hidden', titleBarOverlay: { color: '#eef2f9', symbolColor: '#1f2a3c', height: 34 },
    icon: path.join(__dirname, '..', 'build', 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
  win.loadFile(path.join(__dirname, 'index.html'));
  win.on('close', (e) => { if (!quitting) { e.preventDefault(); win.hide(); } });
  win.on('closed', () => { win = null; });
}

app.on('second-instance', showWin);

app.whenReady().then(async () => {
  const dataDir = app.getPath('userData');
  const cfgFile = path.join(dataDir, 'settings.json');
  let cfg = {};
  try { cfg = JSON.parse(fs.readFileSync(cfgFile, 'utf8')); } catch (e) { /* defaults */ }
  const defaultDir = cfg.defaultDir || path.join(app.getPath('downloads'), 'SmartDM');
  manager = new DownloadManager({ dataDir, defaultDir, maxActive: cfg.maxActive || 3, maxSegments: cfg.maxSegments || 8, speedLimit: cfg.speedLimit || 0,
    ytdlpPath: process.env.SMARTDM_YTDLP || binPath('yt-dlp.exe') || binPath('yt-dlp') || 'yt-dlp', ffmpegPath: binPath('ffmpeg.exe') ? path.dirname(binPath('ffmpeg.exe')) : null, jsRuntime: process.execPath });
  for (const i of manager.items.values()) if (i.type === 'video' && i.status === 'done') manager.resolveFile(i); // পুরনো সম্পন্ন ভিডিওর নাম/সাইজ ঠিক করা
  let extSeenAt = cfg.extSeenAt || 0;
  const saveCfg = () => fs.writeFileSync(cfgFile, JSON.stringify({ defaultDir: manager.settings.defaultDir, maxActive: manager.settings.maxActive, maxSegments: manager.settings.maxSegments, speedLimit: manager.settings.speedLimit, extSeenAt, autostart: cfg.autostart }));

  manager.on('update', (v) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:update', v)));
  manager.on('removed', (id) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:removed', id)));

  ipcMain.handle('dm:list', () => manager.list());
  ipcMain.handle('dm:add', (e, o) => manager.add(o).then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message })));
  ipcMain.handle('dm:probe', (e, url) => manager.probeUrl(url).then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message })));
  ipcMain.handle('dm:videoInfo', (e, url) => manager.videoInfo(url).then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message })));
  ipcMain.handle('dm:redownload', (e, id) => manager.redownload(id));
  ipcMain.handle('dm:copy', (e, t) => clipboard.writeText(String(t || '')));
  ipcMain.handle('dm:pause', (e, id) => manager.pause(id));
  ipcMain.handle('dm:resume', (e, id) => manager.resume(id));
  ipcMain.handle('dm:remove', (e, id, del) => manager.remove(id, del));
  ipcMain.handle('dm:openFile', (e, id) => { const i = manager.items.get(id); if (i) shell.openPath(manager.resolveFile(i) || path.join(i.dir, i.filename)); });
  ipcMain.handle('dm:openFolder', (e, id) => { const i = manager.items.get(id); if (!i) return; const f = manager.resolveFile(i) || path.join(i.dir, i.filename); fs.existsSync(f) ? shell.showItemInFolder(f) : shell.openPath(i.dir); });
  ipcMain.handle('dm:settings', () => ({ ...manager.settings, ytdlpFound: !!binPath('yt-dlp.exe') || !!binPath('yt-dlp') }));
  ipcMain.handle('dm:setSettings', (e, s) => { if (s.defaultDir) manager.settings.defaultDir = s.defaultDir; if (s.maxActive) manager.settings.maxActive = Math.max(1, Math.min(10, +s.maxActive)); if (s.speedLimit !== undefined) manager.settings.speedLimit = Math.max(0, +s.speedLimit || 0) * 1024; if (s.maxSegments) manager.settings.maxSegments = Math.max(1, Math.min(16, +s.maxSegments)); saveCfg(); return true; });
  ipcMain.handle('dm:chooseDir', async () => { const r = await dialog.showOpenDialog(win, { properties: ['openDirectory', 'createDirectory'] }); return r.canceled ? null : r.filePaths[0]; });

  const markExt = () => { if (Date.now() - extSeenAt > 5000) { extSeenAt = Date.now(); saveCfg(); } };
  const extDir = () => [path.join(process.resourcesPath || '', 'extension'), path.join(__dirname, '..', 'extension')].find((p) => fs.existsSync(path.join(p, 'manifest.json')));
  ipcMain.handle('dm:extStatus', () => ({ seen: extSeenAt > 0, seenAt: extSeenAt, hasStoreId: !!(cfgExt.chromeId || cfgExt.edgeId) }));
  ipcMain.handle('dm:freeSpace', async (e, dir) => { try { fs.mkdirSync(dir, { recursive: true }); const st = await fs.promises.statfs(dir); return st.bavail * st.bsize; } catch (err) { return 0; } });
  ipcMain.handle('dm:enableBrowser', async () => {
    if (cfgExt.chromeId || cfgExt.edgeId) {
      // এক ক্লিকে চালু: রেজিস্ট্রিতে external extension যোগ + স্টোর পেজ খোলা
      if (process.platform === 'win32') {
        if (cfgExt.chromeId) execFile('reg', ['add', `HKCU\\Software\\Google\\Chrome\\Extensions\\${cfgExt.chromeId}`, '/v', 'update_url', '/t', 'REG_SZ', '/d', 'https://clients2.google.com/service/update2/crx', '/f'], () => {});
        if (cfgExt.edgeId) execFile('reg', ['add', `HKCU\\Software\\Microsoft\\Edge\\Extensions\\${cfgExt.edgeId}`, '/v', 'update_url', '/t', 'REG_SZ', '/d', 'https://edge.microsoft.com/extensionwebstorebase/v1/crx', '/f'], () => {});
      }
      if (cfgExt.chromeId) shell.openExternal(`https://chromewebstore.google.com/detail/${cfgExt.chromeId}`);
      return { mode: 'store' };
    }
    // স্টোরে প্রকাশ না হলে: এক্সটেনশন ফোল্ডার তৈরি রেখে chrome://extensions খোলা
    const src = extDir(); const dest = path.join(dataDir, 'browser-extension');
    if (src) { fs.rmSync(dest, { recursive: true, force: true }); fs.cpSync(src, dest, { recursive: true }); clipboard.writeText(dest); }
    if (process.platform === 'win32') spawn('cmd', ['/c', 'start', '', 'chrome', 'chrome://extensions'], { detached: true, stdio: 'ignore', windowsHide: true }).unref();
    return { mode: 'manual', path: dest };
  });
  try { await startApi(manager, { port: 6800, onShow: (item) => openPopup(item.id), onExtension: markExt }); } catch (e) { console.error('port 6800 busy'); }

  // Windows চালু হলে অটো-স্টার্ট (IDM-এর মতো); সেটিংসে বন্ধ করা যায়
  const setAutostart = (on) => { if (process.platform !== 'win32' || !app.isPackaged) return;
    if (on) execFile('reg', ['add', 'HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run', '/v', 'SmartDM', '/t', 'REG_SZ', '/d', `"${process.execPath}" --hidden`, '/f'], () => {});
    else execFile('reg', ['delete', 'HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run', '/v', 'SmartDM', '/f'], () => {}); };
  let autostart = cfg.autostart !== false;
  setAutostart(autostart);
  ipcMain.handle('dm:getAutostart', () => autostart);
  ipcMain.handle('dm:setAutostart', (e, on) => { autostart = !!on; cfg.autostart = autostart; setAutostart(autostart); try { fs.writeFileSync(cfgFile, JSON.stringify({ ...cfg, defaultDir: manager.settings.defaultDir, maxActive: manager.settings.maxActive, maxSegments: manager.settings.maxSegments, speedLimit: manager.settings.speedLimit, extSeenAt, autostart })); } catch (err) { /* ignore */ } return autostart; });

  createWindow();
  tray = new Tray(nativeImage.createFromPath(path.join(__dirname, '..', 'build', 'icon.png')).resize({ width: 16, height: 16 }));
  tray.setToolTip('SmartDM');
  tray.setContextMenu(Menu.buildFromTemplate([{ label: 'খুলুন', click: showWin }, { label: 'বন্ধ করুন', click: () => { quitting = true; app.quit(); } }]));
  tray.on('click', showWin);
});

app.on('before-quit', () => { quitting = true; if (manager) manager.shutdown(); });
app.on('window-all-closed', () => { /* ট্রেতে চলতে থাকবে */ });
