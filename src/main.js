'use strict';
const { app, BrowserWindow, ipcMain, dialog, shell, Tray, Menu, nativeImage, clipboard, Notification, net, powerSaveBlocker } = require('electron');
const path = require('path');
const fs = require('fs');
const { DownloadManager, open: openUrl, startApi, setProxy, expandBatch, setAltOpener, setMirrors, setProfile, setDns } = require('./engine');
const { makeChromiumOpener } = require('./chromium-net');
const { execFile, spawn } = require('child_process');
const cfgExt = require('./config');
const plat = require('./platform');
const { createEngineUpdater } = require('./ytupdate');
const { SIZES, POPUP_SHORT, fitSize } = require('./win-size');
const I18N = require('./i18n');
const STATS_URL = 'https://smartdm.sksobuj7171.workers.dev/api/ping';

let currentTheme = 'light';
// Windows-এ .ico (১৬–২৫৬ পিক্সেল) দিলে টাস্কবার, ট্রে আর জানালায় ঠিক মাপের আইকন আসে
const APP_PNG = path.join(__dirname, '..', 'build', 'icon.png');
const APP_ICON = process.platform === 'win32' ? path.join(__dirname, '..', 'build', 'icon.ico') : APP_PNG;
if (process.platform === 'win32') app.setAppUserModelId('com.mohammadia.smartdm');
let trayMenu = null;
let win = null, tray = null, manager = null, quitting = false, lastClip = '', afterAll = 'none';
// Mac-এ লগইনের সময় চালু হলে আর্গুমেন্ট আসে না; সিস্টেমই জানায়
const startHidden = process.argv.includes('--hidden') || (process.platform === 'darwin' && app.getLoginItemSettings().wasOpenedAtLogin);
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
  const { screen } = require('electron'); const wa = screen.getDisplayNearestPoint(screen.getCursorScreenPoint()).workArea;
  const full = fitSize('popup', wa), height = Math.min(POPUP_SHORT, full.height); // ছোট মাপে খোলে; "বিস্তারিত দেখুন" চাপলে বড় হয়
  const w = new BrowserWindow({ ...full, height, useContentSize: true, y: Math.round(wa.y + (wa.height - height) / 2), resizable: false, maximizable: false, minimizable: true, alwaysOnTop: true,
    title: 'SmartDM ডাউনলোড', autoHideMenuBar: true, titleBarStyle: 'hidden', titleBarOverlay: overlay(),
    icon: APP_ICON,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
  w.loadFile(path.join(__dirname, 'popup.html'), { query: { id } });
  popups.set(id, w); w.on('closed', () => popups.delete(id));
}

const OVERLAY = { dark: ['#101a37', '#e8eefc'], light: ['#f7f9ff', '#17203a'], brutal: ['#d7f20f', '#111111'], mac: ['#f6f1f1', '#3a3a3c'] };
function overlay(h = 34) { const c = OVERLAY[currentTheme] || OVERLAY.dark; return { color: c[0], symbolColor: c[1], height: h }; }
// ব্রাউজার/ক্লিপবোর্ড থেকে লিংক এলে আলাদা ছোট জানালা (পুরো অ্যাপ খোলে না)
function openAddWindow(data) {
  const { screen } = require('electron'); const wa = screen.getDisplayNearestPoint(screen.getCursorScreenPoint()).workArea;
  const size = fitSize('add', wa);
  const w = new BrowserWindow({ ...size, useContentSize: true, minWidth: Math.min(520, size.width), minHeight: 240, resizable: true, maximizable: true, minimizable: true,
    alwaysOnTop: true, show: false, skipTaskbar: false, title: 'SmartDM — নতুন ডাউনলোড', autoHideMenuBar: true, titleBarStyle: 'hidden', titleBarOverlay: overlay(),
    icon: APP_ICON,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
  w.loadFile(path.join(__dirname, 'add.html'));
  w.webContents.once('did-finish-load', () => { w.webContents.send('dm:prefill', data); w.show(); w.focus(); });
  return w;
}
// "ডিভাইস অ্যাক্সেস" আলাদা জানালায়; মূল জানালা বন্ধ করলেও এটা চলে
let accessWin = null;
function openAccessWindow() {
  if (accessWin && !accessWin.isDestroyed()) { if (accessWin.isMinimized()) accessWin.restore(); accessWin.show(); accessWin.focus(); return; }
  const { screen } = require('electron'); const wa = screen.getDisplayNearestPoint(screen.getCursorScreenPoint()).workArea;
  accessWin = new BrowserWindow({ width: Math.min(1280, wa.width), height: Math.min(820, wa.height), title: 'SmartDM — ডিভাইস অ্যাক্সেস', autoHideMenuBar: true, icon: APP_ICON,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
  accessWin.loadFile(path.join(__dirname, 'access.html'));
  accessWin.on('closed', () => { accessWin = null; });
}
function showWin() { if (!win) createWindow(); if (win.isMinimized()) win.restore(); win.show(); win.focus(); }
function toMain(ch, data) { showWin(); if (win) { win.setAlwaysOnTop(true); setTimeout(() => win && !win.isDestroyed() && win.setAlwaysOnTop(false), 400); } const send = () => win && win.webContents.send(ch, data); if (win.webContents.isLoading()) win.webContents.once('did-finish-load', send); else send(); }

// ক্লিপবোর্ডে ডাউনলোডযোগ্য লিংক কপি হলে ধরা (IDM-এর মতো)
const CLIP_EXT = /\.(zip|rar|7z|tar|gz|bz2|xz|iso|exe|msi|apk|dmg|deb|pdf|docx?|xlsx?|pptx?|epub|mp4|mkv|webm|avi|mov|flv|wmv|m4v|mp3|m4a|wav|flac|aac|ogg|opus|torrent|bin|img)(\?|#|$)/i;


function createWindow() {
  const { screen } = require('electron'); const size = fitSize('main', screen.getDisplayNearestPoint(screen.getCursorScreenPoint()).workArea);
  win = new BrowserWindow({ ...size, minWidth: Math.min(980, size.width), minHeight: Math.min(600, size.height), title: 'SmartDM', autoHideMenuBar: true, show: !startHidden,
    titleBarStyle: 'hidden', titleBarOverlay: overlay(48),
    icon: APP_ICON,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
  win.loadFile(path.join(__dirname, 'index.html'));
  win.on('close', (e) => { if (!quitting) { e.preventDefault(); win.hide(); } });
  win.on('closed', () => { win = null; });
  // Windows বন্ধ বা রিস্টার্টে before-quit আসে না; এখানেই অবস্থা সেভ, যাতে পরের বার ডাউনলোড নিজে চলে
  win.on('session-end', () => { if (manager) manager.shutdown(); });
}

app.on('second-instance', showWin);
app.on('activate', () => { if (manager) showWin(); }); // Mac: ডকের আইকনে চাপলে

app.whenReady().then(async () => {
  const dataDir = app.getPath('userData');
  const cfgFile = path.join(dataDir, 'settings.json');
  let cfg = {};
  try { cfg = JSON.parse(fs.readFileSync(cfgFile, 'utf8')); } catch (e) { /* defaults */ }
  const defaultDir = cfg.defaultDir || path.join(app.getPath('downloads'), 'SmartDM');
  manager = new DownloadManager({ dataDir, defaultDir, maxActive: cfg.maxActive || 3, maxSegments: cfg.maxSegments || 8, speedLimit: cfg.speedLimit || 0, scheduler: cfg.scheduler,
    ytdlpPath: process.env.SMARTDM_YTDLP || binPath('yt-dlp.exe') || binPath('yt-dlp') || 'yt-dlp', ffmpegPath: binPath('ffmpeg.exe') || binPath('ffmpeg') ? path.dirname(binPath('ffmpeg.exe') || binPath('ffmpeg')) : null, aria2Path: binPath('aria2c.exe') || binPath('aria2c') || 'aria2c', jsRuntime: process.execPath });
  for (const i of manager.items.values()) if (i.type === 'video' && i.status === 'done') manager.resolveFile(i); // পুরনো সম্পন্ন ভিডিওর নাম/সাইজ ঠিক করা
  let extSeenAt = cfg.extSeenAt || 0;
  // অতিরিক্ত সেটিংস: প্রক্সি, ক্লিপবোর্ড, অ্যান্টিভাইরাস, থিম, সম্পন্ন হলে নোটিফিকেশন
  const opt = { askFirst: true, unzip: true, clipboard: true, avScan: false, avPath: '', theme: 'dark', lang: 'bn', notify: true, stats: true, proxy: { enabled: false, host: '', port: 8080, user: '', pass: '' }, mirrors: { github: '', hf: '' }, profile: '', dns: '', headerSets: '', sound: true, keepDate: false, rpc: false, rpcSecret: '', ...(cfg.opt || {}) };
  if (!opt.rpcSecret) opt.rpcSecret = require('crypto').randomBytes(16).toString('hex'); // aria2 API-র গোপন কোড; API চালু না করলে কাজে লাগে না
  setMirrors(opt.mirrors); setProfile(opt.profile); setDns(opt.dns); manager.settings.keepDate = !!opt.keepDate;
  // সাইট Node-এর সংযোগ আটকালে (লগইন/Cloudflare-সুরক্ষিত ফাইল) অ্যাপের Chromium নেটওয়ার্ক দিয়ে আবার চাওয়া
  try { setAltOpener(makeChromiumOpener(net, { session: require('electron').session.fromPartition('smartdm-net') })); } catch (e) { /* পুরনো Electron */ }
  const applyProxy = () => setProxy(opt.proxy && opt.proxy.enabled ? opt.proxy : null);
  applyProxy(); currentTheme = opt.theme;
  const L = (s) => (opt.lang === 'en' ? I18N.tr(s) : s); // ট্রে আর নোটিফিকেশনও বাছাই করা ভাষায়
  const saveCfg = () => { try { Object.assign(cfg, { defaultDir: manager.settings.defaultDir, maxActive: manager.settings.maxActive, maxSegments: manager.settings.maxSegments, speedLimit: manager.settings.speedLimit, scheduler: manager.settings.scheduler, extSeenAt, opt }); fs.writeFileSync(cfgFile, JSON.stringify(cfg)); } catch (e) { /* ignore */ } };

  setTimeout(() => { manager.mergeLeftovers().then((n) => { if (n) console.log('merged leftovers', n); }).catch(() => {}); }, 4000);
  manager.on('update', (v) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:update', v)));
  manager.on('removed', (id) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:removed', id)));

  // টাস্কবারের আইকনে অগ্রগতি: মূল জানালায় সব মিলিয়ে, ছোট প্রোগ্রেস জানালায় ওই একটার
  const { progressOf } = require('./taskbar');
  const bars = new Map(); // জানালা -> আগে যা বসানো হয়েছে
  let tip = '';
  setInterval(() => {
    const list = manager.list();
    const set = (w, p) => {
      if (!w || w.isDestroyed()) return;
      const key = p.mode + ':' + p.value.toFixed(3);
      if (bars.get(w) === key) return;
      if (!bars.has(w)) w.once('closed', () => bars.delete(w));
      bars.set(w, key);
      try { w.setProgressBar(p.value, { mode: p.mode }); } catch (e) { /* ignore */ }
    };
    const all = progressOf(list);
    set(win, all);
    for (const [id, w] of popups) set(w, progressOf(list.filter((i) => i.id === id)));
    const t = !all.count ? 'SmartDM' : `SmartDM — ${all.mode === 'normal' ? Math.floor(all.value * 100) + '% • ' : ''}${L(all.count + 'টা চলছে')}`;
    if (tray && t !== tip) { tip = t; tray.setToolTip(t); }
  }, 1000).unref();

  ipcMain.handle('dm:list', () => manager.list());
  ipcMain.handle('dm:add', (e, o) => manager.add(o).then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message })));
  ipcMain.handle('dm:popup', (e, id) => openPopup(id));
  ipcMain.handle('dm:itemLimit', (e, id, kbps) => manager.setItemLimit(id, kbps));
  ipcMain.handle('dm:openDir', () => { fs.mkdirSync(manager.settings.defaultDir, { recursive: true }); shell.openPath(manager.settings.defaultDir); });
  ipcMain.handle('dm:resizeSelf', (e, h) => { const w = BrowserWindow.fromWebContents(e.sender); if (!w || w === win) return; const { screen } = require('electron'); const wa = screen.getDisplayMatching(w.getBounds()).workArea; const b = w.getContentBounds(); // ভেতরের অংশের মাপ, যাতে Windows-এর ফ্রেমে হিসাব না ভোলে
    const nh = Math.max(180, Math.min(Math.round(+h || b.height), wa.height - 40)); w.setContentBounds({ x: b.x, y: Math.max(wa.y, Math.min(b.y + Math.round((b.height - nh) / 2), wa.y + wa.height - nh)), width: b.width, height: nh }); });
  ipcMain.handle('dm:fitAdd', (e, h) => { const w = BrowserWindow.fromWebContents(e.sender); if (!w || w === win) return; const { screen } = require('electron'); const wa = screen.getDisplayMatching(w.getBounds()).workArea; if (w.isMaximized()) return; const nh = Math.max(240, Math.min(Math.round(+h || SIZES.add.height), wa.height - 40)); const b = w.getContentBounds(); if (Math.abs(b.height - nh) > 1) w.setContentBounds({ x: b.x, y: Math.max(wa.y + 10, Math.round(wa.y + (wa.height - nh) / 2)), width: b.width, height: nh }); });
  const fromHeaders = (h) => (h && typeof h === 'object' ? { ...(h.cookie ? { Cookie: String(h.cookie) } : {}), ...(h.referrer ? { Referer: String(h.referrer) } : {}) } : {});
  const reply = (p) => p.then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message }));
  ipcMain.handle('dm:zipList', (e, url, h) => reply(manager.listZip(String(url), fromHeaders(h))));
  ipcMain.handle('dm:zipAdd', (e, url, list, c) => manager.addZipEntries(String(url), list, c && typeof c === 'object' ? { dir: c.dir || undefined, referrer: c.referrer || '', cookie: c.cookie || '' } : {}));
  ipcMain.handle('dm:pickTorrent', async (e) => { const r = await dialog.showOpenDialog(BrowserWindow.fromWebContents(e.sender), { properties: ['openFile'], filters: [{ name: 'Torrent', extensions: ['torrent'] }] }); return r.canceled ? null : r.filePaths[0]; });
  ipcMain.handle('dm:hashOf', (e, id) => reply(manager.hashOf(id)));
  ipcMain.handle('dm:verify', (e, id, h) => reply(manager.verify(id, h)));
  ipcMain.handle('dm:probe', (e, url, h) => manager.probeUrl(url, h && typeof h === 'object' ? { ...(h.cookie ? { Cookie: String(h.cookie) } : {}), ...(h.referrer ? { Referer: String(h.referrer) } : {}) } : {}).then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message })));
  // নতুন ডাউনলোড জানালার স্পিড মিটার: প্রতি জানালায় একবারে একটাই মাপ
  const speedTests = new Map();
  const stopSpeed = (id) => { const t = speedTests.get(id); if (t) { speedTests.delete(id); t.stop(); } };
  ipcMain.handle('dm:speedTest', (e, url, h) => {
    const id = e.sender.id; stopSpeed(id);
    if (!/^https?:\/\//i.test(String(url || ''))) return { bps: 0 };
    const headers = h && typeof h === 'object' ? { ...(h.cookie ? { Cookie: String(h.cookie) } : {}), ...(h.referrer ? { Referer: String(h.referrer) } : {}) } : {};
    const t = manager.measureSpeed(String(url), headers, (bps) => { if (!e.sender.isDestroyed()) e.sender.send('dm:speedSample', bps); });
    speedTests.set(id, t); e.sender.once('destroyed', () => stopSpeed(id));
    return t.promise;
  });
  ipcMain.handle('dm:speedStop', (e) => stopSpeed(e.sender.id));
  ipcMain.handle('dm:videoInfo', (e, url) => manager.videoInfo(url).then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message })));
  ipcMain.handle('dm:redownload', (e, id) => manager.redownload(id));
  ipcMain.handle('dm:copy', (e, t) => { lastClip = String(t || ''); clipboard.writeText(lastClip); });
  ipcMain.handle('dm:pause', (e, id) => manager.pause(id));
  ipcMain.handle('dm:resume', (e, id) => manager.resume(id));
  ipcMain.handle('dm:remove', async (e, id, del) => {
    const i = manager.items.get(id);
    // সম্পন্ন ফাইল স্থায়ীভাবে না মুছে Recycle Bin-এ পাঠানো
    if (del && i && i.status === 'done' && i.type !== 'torrent' && i.type !== 'ftp' && i.filename) {
      const f = path.join(i.dir, i.filename);
      if (fs.existsSync(f)) {
        try { await shell.trashItem(f); } catch (err) { return { ok: false, error: L('ফাইলটা মোছা গেল না। অন্য কোনো প্রোগ্রামে খোলা থাকলে বন্ধ করে আবার চেষ্টা করুন।') }; }
      }
      manager.remove(id, false);
    } else manager.remove(id, del);
    return { ok: true };
  });
  ipcMain.handle('dm:rename', (e, id, name) => { try { return { ok: true, v: manager.rename(String(id), name) }; } catch (err) { return { ok: false, error: L(err.message) }; } });
  // ===== ব্যাকআপ =====
  const backup = require('./backup');
  const backupFilter = [{ name: 'SmartDM Backup', extensions: ['json'] }];
  ipcMain.handle('dm:backupSave', async (e) => {
    const day = new Date().toISOString().slice(0, 10);
    const r = await dialog.showSaveDialog(BrowserWindow.fromWebContents(e.sender), { defaultPath: path.join(app.getPath('documents'), 'SmartDM-backup-' + day + '.json'), filters: backupFilter });
    if (r.canceled || !r.filePath) return null;
    try {
      manager.saveNow(); saveCfg();
      fs.writeFileSync(r.filePath, backup.make({ version: app.getVersion(), items: [...manager.items.values()], settings: { ...manager.settings, autostart: cfg.autostart !== false, opt } }));
      return { ok: true, n: manager.items.size, file: r.filePath };
    } catch (err) { return { ok: false, error: err.message }; }
  });
  ipcMain.handle('dm:backupRestore', async (e) => {
    const r = await dialog.showOpenDialog(BrowserWindow.fromWebContents(e.sender), { properties: ['openFile'], filters: backupFilter, defaultPath: app.getPath('documents') });
    if (r.canceled || !r.filePaths[0]) return null;
    try {
      if (fs.statSync(r.filePaths[0]).size > 50 * 1024 * 1024) throw new Error('এটা SmartDM-এর ব্যাকআপ ফাইল নয়');
      const data = backup.read(fs.readFileSync(r.filePaths[0], 'utf8'));
      const s = data.settings;
      for (const k of ['maxActive', 'maxSegments', 'speedLimit']) if (s[k] !== undefined) manager.settings[k] = k === 'speedLimit' ? s[k] : Math.max(1, Math.min(k === 'maxActive' ? 10 : 16, Math.round(s[k])));
      if (s.defaultDir && fs.existsSync(s.defaultDir)) manager.settings.defaultDir = s.defaultDir; // অন্য PC-র পথ হলে এখনকারটাই থাকে
      if (s.autostart !== undefined) { autostart = s.autostart; cfg.autostart = autostart; setAutostart(autostart); }
      // প্রক্সির ইউজার/পাসওয়ার্ড ব্যাকআপে থাকে না; একই প্রক্সি হলে এখনকারটা থাকে
      const o = { ...s.opt };
      if (s.scheduler) o.scheduler = s.scheduler;
      if (o.proxy) { const same = o.proxy.host === opt.proxy.host && o.proxy.port === opt.proxy.port; o.proxy = { ...o.proxy, user: same ? opt.proxy.user : '', pass: same ? opt.proxy.pass : '' }; }
      applyOpt(o);
      return { ok: true, n: manager.importItems(data.items), total: data.items.length };
    } catch (err) { return { ok: false, error: L(err.message) }; }
  });
  ipcMain.handle('dm:openFile', (e, id) => { const i = manager.items.get(id); if (i) shell.openPath(manager.resolveFile(i) || path.join(i.dir, i.filename)); });
  ipcMain.handle('dm:openFolder', (e, id) => { const i = manager.items.get(id); if (!i) return; const f = manager.resolveFile(i) || path.join(i.dir, i.filename); fs.existsSync(f) ? shell.showItemInFolder(f) : shell.openPath(i.dir); });
  ipcMain.handle('dm:openUnzipped', (e, id) => { const i = manager.items.get(id); if (i && i.unzip && i.unzip.dir && fs.existsSync(i.unzip.dir)) shell.openPath(i.unzip.dir); });
  ipcMain.handle('dm:settings', () => ({ ...manager.settings, opt, version: app.getVersion(), ytdlpFound: !!binPath('yt-dlp.exe') || !!binPath('yt-dlp') }));
  const applyOpt = (o) => {
    const netWas = { proxy: { ...opt.proxy }, dns: opt.dns };
    if (!o || typeof o !== 'object') return opt;
    for (const k of ['askFirst', 'clipboard', 'avScan', 'notify', 'stats', 'doneDialog', 'unzip']) if (k in o) opt[k] = !!o[k];
    if (typeof o.avPath === 'string') opt.avPath = o.avPath.trim();
    if (['light', 'dark', 'brutal', 'mac'].includes(o.theme)) opt.theme = o.theme;
    if (['bn', 'en'].includes(o.lang)) { opt.lang = o.lang; if (trayMenu) trayMenu(); }
    if (o.proxy) opt.proxy = { enabled: !!o.proxy.enabled, host: String(o.proxy.host || '').trim(), port: Math.max(1, Math.min(65535, +o.proxy.port || 8080)), user: String(o.proxy.user || ''), pass: String(o.proxy.pass || '') };
    // নিজের বানানো ক্যাটাগরি আর ক্যাটাগরিভিত্তিক মনে রাখা ফোল্ডার
    if (Array.isArray(o.categories)) opt.categories = o.categories.slice(0, 20).map((c) => ({ name: String((c && c.name) || '').replace(/[<>:"/\\|?*\x00-\x1f]/g, '').replace(/[. ]+$/, '').trim().slice(0, 30), ext: String((c && c.ext) || '').toLowerCase().replace(/[^a-z0-9,]/g, '').slice(0, 120) })).filter((c) => c.name);
    if (o.catDirs && typeof o.catDirs === 'object') opt.catDirs = Object.fromEntries(Object.entries(o.catDirs).slice(0, 40).map(([k, v]) => [String(k).slice(0, 40), String(v)]));
    if (o.scheduler) { const sc = o.scheduler; const hm = (v) => (/^\d{2}:\d{2}$/.test(v || '') ? v : ''); manager.settings.scheduler = { enabled: !!sc.enabled, start: hm(sc.start) || '02:00', stop: hm(sc.stop), days: (sc.days || []).map(Number).filter((d) => d >= 0 && d <= 6), afterDone: ['none', 'exit', 'sleep', 'shutdown'].includes(sc.afterDone) ? sc.afterDone : 'none' }; }
    if (o.mirrors) { const m = (v) => (/^https:\/\/[^\s]+$/i.test(String(v || '').trim()) ? String(v).trim() : ''); opt.mirrors = { github: m(o.mirrors.github), hf: m(o.mirrors.hf) }; setMirrors(opt.mirrors); }
    const netBefore = JSON.stringify([netWas.proxy, netWas.dns]);
    if (typeof o.profile === 'string') opt.profile = ['chrome', 'edge', 'firefox', 'safari'].includes(o.profile) ? o.profile : '';
    if (typeof o.dns === 'string') opt.dns = require('net').isIP(o.dns.trim()) ? o.dns.trim() : '';
    if (typeof o.headerSets === 'string') opt.headerSets = o.headerSets.slice(0, 8000);
    if ('sound' in o) opt.sound = !!o.sound;
    if ('keepDate' in o) opt.keepDate = !!o.keepDate;
    if ('rpc' in o) opt.rpc = !!o.rpc;
    setProfile(opt.profile); setDns(opt.dns); manager.settings.keepDate = opt.keepDate;
    applyProxy(); currentTheme = opt.theme; saveCfg();
    if (netBefore !== JSON.stringify([opt.proxy, opt.dns])) manager.restartActive();
    BrowserWindow.getAllWindows().forEach((w) => { if (w.isDestroyed()) return; w.webContents.send('dm:theme', opt.theme); w.webContents.send('dm:lang', opt.lang); try { w.setTitleBarOverlay(overlay(w === win ? 48 : 34)); } catch (e) { /* ignore */ } });
    return opt;
  };
  ipcMain.handle('dm:setOpt', (e, o) => applyOpt(o));
  ipcMain.handle('dm:findUrl', (e, url) => manager.findByUrl(url));
  ipcMain.handle('dm:headersOf', (e, id) => manager.headersOf(id));
  ipcMain.handle('dm:updateHeaders', (e, id, t) => { try { return { ok: true, v: manager.updateHeaders(id, String(t || '')) }; } catch (err) { return { ok: false, error: err.message }; } });
  ipcMain.handle('dm:updateUrl', (e, id, url) => { try { return { ok: true, v: manager.updateUrl(id, url) }; } catch (err) { return { ok: false, error: err.message }; } });
  ipcMain.handle('dm:expandBatch', (e, text) => expandBatch(text));
  ipcMain.handle('dm:addMany', async (e, list, common) => { let n = 0; const errs = []; for (const l of (list || []).slice(0, 5000)) { try { await manager.add({ ...common, url: l.url, filename: l.filename || '' }); n++; } catch (err) { errs.push(l.url + ': ' + err.message); } } return { ok: true, n, errs }; });
  ipcMain.handle('dm:startQueue', () => manager.startQueue());
  ipcMain.handle('dm:stopQueue', () => manager.stopQueue());
  ipcMain.handle('dm:setQueue', (e, id, on) => manager.setQueue(id, on));
  ipcMain.handle('dm:queueState', () => ({ running: manager.queueRunning, count: manager.queueCount() }));
  ipcMain.handle('dm:setAfterAll', (e, a) => { afterAll = ['none', 'exit', 'sleep', 'shutdown'].includes(a) ? a : 'none'; return afterAll; });
  ipcMain.handle('dm:getAfterAll', () => afterAll);
  ipcMain.handle('dm:doAfter', (e, a) => doAfter(a));
  ipcMain.on('dm:drag', (e, id) => { const i = manager.items.get(id); if (!i || i.status !== 'done') return; const f = manager.resolveFile(i); if (f && fs.existsSync(f)) e.sender.startDrag({ file: f, icon: nativeImage.createFromPath(path.join(__dirname, '..', 'build', 'icon.png')).resize({ width: 32, height: 32 }) }); });
  ipcMain.handle('dm:pickFile', async () => { const r = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: process.platform === 'win32' ? [{ name: 'Program', extensions: ['exe', 'bat', 'cmd'] }] : [] }); return r.canceled ? null : r.filePaths[0]; });
  ipcMain.handle('dm:setSettings', (e, s) => { if (s.defaultDir) manager.settings.defaultDir = s.defaultDir; if (s.maxActive) manager.settings.maxActive = Math.max(1, Math.min(10, +s.maxActive)); if (s.speedLimit !== undefined) manager.settings.speedLimit = Math.max(0, +s.speedLimit || 0) * 1024; if (s.maxSegments) manager.settings.maxSegments = Math.max(1, Math.min(16, +s.maxSegments)); saveCfg(); return true; });
  ipcMain.handle('dm:chooseDir', async () => { const r = await dialog.showOpenDialog(win, { properties: ['openDirectory', 'createDirectory'] }); return r.canceled ? null : r.filePaths[0]; });

  let extVersion = cfg.extVersion || null;
  const markExt = (v) => { if (v) extVersion = v; if (Date.now() - extSeenAt > 5000) { extSeenAt = Date.now(); cfg.extVersion = extVersion; saveCfg(); } };
  const extDir = () => [path.join(process.resourcesPath || '', 'extension'), path.join(__dirname, '..', 'extension')].find((p) => fs.existsSync(path.join(p, 'manifest.json')));
  const bundledExt = () => { try { return JSON.parse(fs.readFileSync(path.join(extDir(), 'manifest.json'), 'utf8')).version; } catch (e) { return null; } };
  const older = (a, b) => { const x = String(a || '0').split('.').map(Number), y = String(b || '0').split('.').map(Number); for (let k = 0; k < 3; k++) { if ((x[k] || 0) !== (y[k] || 0)) return (x[k] || 0) < (y[k] || 0); } return false; };
  ipcMain.handle('dm:extStatus', () => { const b = bundledExt(); return { seen: extSeenAt > 0, seenAt: extSeenAt, version: extVersion, bundled: b, outdated: extSeenAt > 0 && !!b && !!extVersion && older(extVersion, b), hasStoreId: !!(cfgExt.chromeId || cfgExt.edgeId) }; });
  // আগে "Load unpacked" করা ফোল্ডারটা প্রতিবার চালুর সময় নতুন ফাইল দিয়ে হালনাগাদ, যাতে Chrome-এ শুধু Reload চাপলেই হয়
  try { const src = extDir(), dest = path.join(dataDir, 'browser-extension'); if (src && fs.existsSync(path.join(dest, 'manifest.json'))) fs.cpSync(src, dest, { recursive: true, force: true }); } catch (e) { /* ignore */ }
  ipcMain.handle('dm:freeSpace', async (e, dir) => { try { fs.mkdirSync(dir, { recursive: true }); const st = await fs.promises.statfs(dir); return st.bavail * st.bsize; } catch (err) { return 0; } });
  // ধাপে ধাপে সাহায্যের জানালার জন্য
  const extDest = () => path.join(dataDir, 'browser-extension');
  const prepExt = () => { const src = extDir(), dest = extDest(); if (src) { fs.rmSync(dest, { recursive: true, force: true }); fs.cpSync(src, dest, { recursive: true }); } return dest; };
  const browserExe = (b) => { if (process.platform !== 'win32') return plat.unixBrowser(b); const e = process.env; const c = b === 'edge'
      ? [path.join(e['ProgramFiles(x86)'] || '', 'Microsoft', 'Edge', 'Application', 'msedge.exe'), path.join(e.ProgramFiles || '', 'Microsoft', 'Edge', 'Application', 'msedge.exe')]
      : [path.join(e.ProgramFiles || '', 'Google', 'Chrome', 'Application', 'chrome.exe'), path.join(e['ProgramFiles(x86)'] || '', 'Google', 'Chrome', 'Application', 'chrome.exe'), path.join(e.LOCALAPPDATA || '', 'Google', 'Chrome', 'Application', 'chrome.exe')];
    return c.find((p) => { try { return p && fs.existsSync(p); } catch (err) { return false; } }) || null; };
  ipcMain.handle('dm:extPrepare', () => { const dest = prepExt(); return { path: dest, chrome: !!browserExe('chrome'), edge: !!browserExe('edge') }; });
  ipcMain.handle('dm:extOpenPage', (e, b) => {
    const url = b === 'edge' ? 'edge://extensions' : 'chrome://extensions'; clipboard.writeText(url);
    if (process.platform !== 'win32') return { ok: false, url };
    const exe = browserExe(b);
    if (exe) spawn(exe, [url], { detached: true, stdio: 'ignore' }).unref();
    else spawn('cmd', ['/c', 'start', '', b === 'edge' ? 'msedge' : 'chrome', url], { detached: true, stdio: 'ignore', windowsHide: true }).unref();
    return { ok: true, url };
  });
  ipcMain.handle('dm:extOpenFolder', () => { const dest = fs.existsSync(path.join(extDest(), 'manifest.json')) ? extDest() : prepExt(); shell.openPath(dest); return dest; });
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
    if (src) { fs.rmSync(dest, { recursive: true, force: true }); fs.cpSync(src, dest, { recursive: true }); lastClip = dest; clipboard.writeText(dest); }
    if (process.platform === 'win32') spawn('cmd', ['/c', 'start', '', 'chrome', 'chrome://extensions'], { detached: true, stdio: 'ignore', windowsHide: true }).unref();
    return { mode: 'manual', path: dest };
  });
  // ডাউনলোড শেষে IDM-এর মতো জানালা আর তালিকায় ফাইলের আসল ছবি/আইকন (done-main.js)
  require('./done-main').setup({ manager, opt, saveCfg, preload: path.join(__dirname, 'preload.js'), appIcon: APP_ICON, overlay });
  // ব্রাউজার থেকে একসাথে অনেক লিংক এলে অনেক জানালা নয়: প্রথমটা জানালায়, বাকিগুলো এক তালিকায় (ask-guard.js)
  const askBrowser = require('./ask-guard').createAskGuard({ open: openAddWindow, batch: (b) => toMain('dm:batch', b) });
  // নতুন সুবিধা: ডেটার হিসাব ও সীমা, নেট ফিরলে নিজে চালু, প্লেলিস্ট, ফোন থেকে লিংক (extras-main.js)
  require('./extras-main').setup({ manager, opt, saveCfg, openAddWindow, openPopup, icon: nativeImage.createFromPath(APP_PNG), showWin });
  require('./access-main').setup({ manager, opt, saveCfg, showWin, openWindow: openAccessWindow, icon: nativeImage.createFromPath(APP_PNG) });
  try { await startApi(manager, { port: 6800, onShow: (item) => openPopup(item.id), onExtension: markExt, bundledExt, rpcSecret: () => (opt.rpc ? opt.rpcSecret : ''), onBatch: (b) => toMain('dm:batch', b), onAsk: (d) => { if (!opt.askFirst) return false; askBrowser(d); return true; } }); } catch (e) { console.error('port 6800 busy'); }

  // Windows চালু হলে অটো-স্টার্ট (IDM-এর মতো); সেটিংসে বন্ধ করা যায়
  const setAutostart = (on) => { if (!app.isPackaged) return;
    if (process.platform === 'darwin') return app.setLoginItemSettings({ openAtLogin: on });
    if (process.platform === 'linux') { try { plat.linuxAutostart(on, process.env.APPIMAGE || process.execPath); } catch (e) { console.error('autostart', e); } return; }
    if (on) execFile('reg', ['add', 'HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run', '/v', 'SmartDM', '/t', 'REG_SZ', '/d', `"${process.execPath}" --hidden`, '/f'], () => {});
    else execFile('reg', ['delete', 'HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run', '/v', 'SmartDM', '/f'], () => {}); };
  let autostart = cfg.autostart !== false;
  setAutostart(autostart);
  ipcMain.handle('dm:getAutostart', () => autostart);
  ipcMain.handle('dm:setAutostart', (e, on) => { autostart = !!on; cfg.autostart = autostart; setAutostart(autostart); saveCfg(); return autostart; });

  // সব শেষ হলে: অ্যাপ বন্ধ / স্লিপ / কম্পিউটার বন্ধ (IDM-এর মতো) — ৩০ সেকেন্ডের সুযোগে বাতিল করা যায়
  function doAfter(a) {
    if (a === 'exit') { quitting = true; app.quit(); }
    else if (plat.powerCommand(a)) { if (a === 'shutdown') manager.shutdown(); const [cmd, args] = plat.powerCommand(a); execFile(cmd, args, () => {}); }
    return true;
  }
  let zipJobs = Promise.resolve(); // ZIP একটা একটা করে খোলে
  // ZIP খোলা শেষ না হওয়া পর্যন্ত কম্পিউটার বন্ধ/স্লিপের প্রশ্ন আসে না
  const askAfter = (a, why) => { if (a && a !== 'none') zipJobs.then(() => toMain('dm:afterAction', { action: a, why })); };
  manager.on('queueDone', () => askAfter(manager.settings.scheduler.afterDone, 'queue'));
  manager.on('idle', () => { if (afterAll !== 'none') { const a = afterAll; afterAll = 'none'; askAfter(a, 'all'); } });

  // ডাউনলোড চলার সময় কম্পিউটার যেন নিজে স্লিপে না যায়
  let psb = null;
  setInterval(() => { const busy = [...manager.items.values()].some((i) => i.status === 'downloading'); if (busy && psb === null) psb = powerSaveBlocker.start('prevent-app-suspension'); else if (!busy && psb !== null) { powerSaveBlocker.stop(psb); psb = null; } }, 5000).unref();

  // সম্পন্ন হলে: নোটিফিকেশন + (চালু থাকলে) অ্যান্টিভাইরাস স্ক্যান
  const defender = () => process.platform === 'win32' && [path.join(process.env.ProgramFiles || 'C:\\Program Files', 'Windows Defender', 'MpCmdRun.exe')].find((p) => fs.existsSync(p));
  manager.on('completed', (v, file) => {
    if (opt.notify && Notification.isSupported()) { const n = new Notification({ title: L('ডাউনলোড সম্পন্ন'), body: v.filename || '', silent: !opt.sound, icon: nativeImage.createFromPath(APP_PNG) }); n.on('click', () => shell.showItemInFolder(file)); n.show(); }
    else if (opt.sound) shell.beep(); // নোটিফিকেশন বন্ধ থাকলেও আওয়াজ
    // ভাইরাস স্ক্যান চালু থাকলে স্ক্যান ভালো হলে তবেই ZIP খোলা হয়
    let scanned = () => {};
    const scan = new Promise((res) => { scanned = res; });
    if (opt.unzip && manager.canUnzip(v.id)) zipJobs = zipJobs.then(() => scan).then((safe) => safe && manager.unzip(v.id)).catch((e) => console.error('unzip', e));
    if (!opt.avScan || !fs.existsSync(file)) return scanned(true);
    const it = manager.items.get(v.id); if (!it) return scanned(false);
    const custom = opt.avPath && fs.existsSync(opt.avPath) ? opt.avPath : null;
    const exe = custom || defender(); if (!exe && process.platform !== 'win32') return scanned(true); // Mac/Linux-এ নিজের স্ক্যানার না দিলে স্ক্যান নেই
    if (!exe) { it.scan = 'error'; manager._emit(it); return scanned(false); }
    const args = custom ? [file] : ['-Scan', '-ScanType', '3', '-File', file];
    it.scan = 'scanning'; manager._emit(it);
    execFile(exe, args, { windowsHide: true, timeout: 10 * 60 * 1000 }, (err) => {
      const code = err ? (typeof err.code === 'number' ? err.code : -1) : 0;
      it.scan = code === 0 ? 'clean' : (!custom && code === 2) ? 'threat' : custom ? 'done' : 'error'; manager._emit(it);
      scanned(it.scan === 'clean' || it.scan === 'done');
      if (it.scan === 'threat' && Notification.isSupported()) new Notification({ title: L('⚠ ভাইরাস পাওয়া গেছে'), body: (v.filename || '') + ' — ' + L('Windows Defender ব্যবস্থা নিয়েছে'), icon: nativeImage.createFromPath(APP_PNG) }).show();
    });
  });

  // ভিডিও ইঞ্জিন নিজে হালনাগাদ (পরীক্ষার জন্য SMARTDM_YTDLP দিলে বন্ধ)
  let engineUp = null;
  if (!process.env.SMARTDM_YTDLP && (binPath('yt-dlp.exe') || binPath('yt-dlp'))) {
    engineUp = createEngineUpdater({ dir: path.join(dataDir, 'engine'), bundled: binPath('yt-dlp.exe') || binPath('yt-dlp'), asset: plat.ytdlpAsset(), open: openUrl,
      onUse: (file) => { if (file) manager.settings.ytdlpPath = file; }, allowed: () => !manager.capReached(), count: (n) => manager._count(n) });
    setTimeout(() => engineUp.check(), 45000).unref();
    setInterval(() => engineUp.check(), 6 * 60 * 60 * 1000).unref();
  }
  ipcMain.handle('dm:engineVersion', () => (engineUp ? engineUp.version() : null));
  // থেমে যাওয়া ডাউনলোড আবার চালু, আগে নতুন ভিডিও ইঞ্জিনটা বেছে নিয়ে
  Promise.resolve(engineUp && engineUp.activate()).then(() => manager.resumeInterrupted());

  // ক্লিপবোর্ড মনিটর
  lastClip = clipboard.readText();
  setInterval(() => {
    let t = ''; try { t = clipboard.readText().trim(); } catch (e) { return; }
    if (t === lastClip) return; lastClip = t;
    if (!opt.clipboard) return;
    if (/^s?ftp:\/\/\S+\.\w{1,5}$/i.test(t) && t.length < 2000) { if (!manager.findByUrl(t)) openAddWindow({ url: t }); return; }
    if (/^magnet:\?xt=/i.test(t) && t.length < 8000 && !/\s/.test(t)) { if (!manager.findByUrl(t)) openAddWindow({ url: t }); return; }
    if (t.length > 2000 || /\s/.test(t) || !/^https?:\/\//i.test(t) || manager.findByUrl(t)) return;
    let pathname = ''; try { pathname = new URL(t).pathname; } catch (e) { return; }
    if (CLIP_EXT.test(pathname)) openAddWindow({ url: t });
  }, 1000).unref();

  // নতুন ভার্সন আছে কিনা (দিনে একবার)। শুধু নিজের ওয়েবসাইট থেকে (Cloudflare R2-তে রাখা ইনস্টলারের ভার্সন), GitHub নয়।
  const SITE = 'https://smartdm.sksobuj7171.workers.dev';
  const newer = (a, b) => { const x = a.replace(/^v/, '').split('.').map(Number), y = b.replace(/^v/, '').split('.').map(Number); for (let k = 0; k < 3; k++) { if ((x[k] || 0) > (y[k] || 0)) return true; if ((x[k] || 0) < (y[k] || 0)) return false; } return false; };
  let latest = null;
  const fromSite = async () => { const r = await net.fetch(SITE + plat.installer().api + '?check', { headers: { 'User-Agent': 'SmartDM/' + app.getVersion() } }); if (!r.ok) return ''; const j = await r.json(); return (j && j.ok && j.version) || ''; };
  let lastCheck = 0;
  const checkUpdate = async () => {
    let v = '', error = '';
    lastCheck = Date.now();
    try { v = await fromSite(); if (!v) error = 'সাইট ভার্সন জানায়নি'; } catch (e) { error = e.message || String(e); /* অফলাইন বা সাইট বন্ধ */ }
    const isNew = !!(v && newer(v, app.getVersion()));
    if (isNew) { latest = v.replace(/^v/, ''); BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:newVersion', latest)); }
    return { current: app.getVersion(), latest: v ? v.replace(/^v/, '') : '', isNew, error: v ? '' : error };
  };
  ipcMain.handle('dm:latest', () => latest);
  // "আপডেট দেখুন" বোতাম: এখনই সাইটে দেখে; নতুন থাকলে অ্যাপ নিজেই নামানো শুরু করে
  ipcMain.handle('dm:checkUpdate', () => checkUpdate());
  // জানালা খুললে আবার দেখা (অ্যাপ ট্রেতে অনেকক্ষণ চললেও নতুন ভার্সন চোখে পড়ে), ১০ মিনিটে একবারের বেশি নয়
  app.on('browser-window-focus', () => { if (Date.now() - lastCheck > 10 * 60 * 1000) checkUpdate(); });
  // "নামান" চাপলে অ্যাপ নিজেই সাইট থেকে নতুন ইনস্টলার নামিয়ে চালু করে, তারপর বন্ধ হয় যাতে ইনস্টলার পুরনো ফাইল বদলাতে পারে
  let updating = false;
  const updSend = (p) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:updProgress', p));
  ipcMain.handle('dm:openReleases', async () => {
    if (updating) return { ok: true };
    updating = true;
    try {
      const r = await net.fetch(SITE + plat.installer().api, { headers: { 'User-Agent': 'SmartDM/' + app.getVersion() } });
      if (!r.ok || !r.body) throw new Error('HTTP ' + r.status);
      const total = Number(r.headers.get('content-length')) || 0;
      // Linux AppImage: চলতে থাকা ফাইলটার পাশেই নামিয়ে বদলে দেওয়া; Mac/deb: Downloads ফোল্ডারে
      const appImage = process.platform === 'linux' ? process.env.APPIMAGE : '';
      const name = 'SmartDM-Setup-' + (latest || 'new').replace(/[^0-9.]/g, '') + plat.installer().ext;
      const file = appImage ? appImage + '.new' : path.join(app.getPath(process.platform === 'win32' ? 'temp' : 'downloads'), name);
      const out = fs.createWriteStream(file);
      const reader = r.body.getReader();
      let got = 0, last = -1;
      for (;;) {
        const { done, value } = await reader.read();
        if (done) break;
        got += value.length;
        if (!out.write(Buffer.from(value))) await new Promise((res) => out.once('drain', res));
        const pct = total ? Math.floor((got * 100) / total) : -1;
        if (pct !== last) { last = pct; updSend({ pct, got, total }); }
      }
      await new Promise((res, rej) => out.end((e) => (e ? rej(e) : res())));
      if (total && got !== total) throw new Error('পুরোটা নামেনি');
      updSend({ done: true });
      if (appImage) {
        fs.chmodSync(file, 0o755); fs.renameSync(file, appImage);
        app.relaunch({ execPath: appImage, args: [] });
      } else if (file.endsWith('.deb')) { // প্যাকেজ বসাতে অনুমতি লাগে; ফাইলটা দেখিয়ে দেওয়া, অ্যাপ চালু থাকে
        shell.showItemInFolder(file); updating = false; return { ok: true };
      } else {
        const err = await shell.openPath(file);
        if (err) throw new Error(err);
      }
      setTimeout(() => { quitting = true; app.quit(); }, 1500);
      return { ok: true };
    } catch (e) {
      updating = false;
      updSend({ error: e.message || String(e) });
      shell.openExternal(SITE + plat.installer().api); // না হলে ব্রাউজারে নামানো
      return { ok: false, error: e.message || String(e) };
    }
  });
  setTimeout(checkUpdate, 15000); setInterval(checkUpdate, 3 * 3600 * 1000).unref(); // আগে দিনে একবার ছিল, এখন ৩ ঘণ্টায় একবার

  // কতজন অ্যাপ ব্যবহার করছে: দিনে একবার একটা নামহীন সংকেত (এলোমেলো ইনস্টল-আইডি, ভার্সন, কোন ধরনের কম্পিউটার)। নাম, ফাইল, লিংক বা IP কিছুই পাঠায় না। সেটিংস থেকে বন্ধ করা যায়।
  if (!cfg.installId) { cfg.installId = require('crypto').randomUUID(); saveCfg(); }
  const ping = async () => {
    const day = new Date().toISOString().slice(0, 10);
    if (opt.stats === false || cfg.pingDay === day) return;
    try { const r = await net.fetch(STATS_URL, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ id: cfg.installId, p: plat.family(), v: app.getVersion() }) }); if (r.ok) { cfg.pingDay = day; saveCfg(); } } catch (e) { /* অফলাইন */ }
  };
  setTimeout(ping, 20000); setInterval(ping, 3 * 3600 * 1000).unref();

  createWindow();
  tray = new Tray(process.platform === 'win32' ? nativeImage.createFromPath(APP_ICON) : nativeImage.createFromPath(APP_PNG).resize({ width: 16, height: 16 }));
  tray.setToolTip('SmartDM');
  trayMenu = () => tray.setContextMenu(Menu.buildFromTemplate([{ label: L('খুলুন'), click: showWin }, { label: L('কিউ চালু করুন'), click: () => manager.startQueue() }, { label: L('কিউ থামান'), click: () => manager.stopQueue() }, { label: L('আপডেট দেখুন'), click: () => { showWin(); toMain('dm:checkNow', true); } }, { type: 'separator' }, { label: L('বন্ধ করুন'), click: () => { quitting = true; app.quit(); } }]));
  trayMenu();
  tray.on('click', showWin);
});

app.on('before-quit', () => { quitting = true; if (manager) manager.shutdown(); });
app.on('window-all-closed', () => { /* ট্রেতে চলতে থাকবে */ });
