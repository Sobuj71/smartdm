'use strict';
// ১. ডাউনলোড শেষে IDM-এর মতো ছোট জানালা: ফাইল খুলুন / ফোল্ডার খুলুন / বন্ধ
// ২. তালিকায় প্রতিটা শেষ হওয়া ফাইলের আসল ছবি: ভিডিওর একটা দৃশ্য, ছবির নিজের ছোট রূপ, বাকিগুলোর Windows আইকন
const { app, ipcMain, BrowserWindow, nativeImage, shell, screen } = require('electron');
const path = require('path'), fs = require('fs');
const { spawn } = require('child_process');

const VIDEO = /\.(mp4|mkv|webm|mov|avi|flv|m4v|wmv|ts|3gp|mpg|mpeg)$/i;
const IMAGE = /\.(jpe?g|png|gif|webp|bmp|ico)$/i;

function setup({ manager, opt, saveCfg, preload, appIcon, overlay }) {
  if (opt.doneDialog === undefined) opt.doneDialog = true;
  const thumbDir = path.join(app.getPath('userData'), 'thumbs');
  const cache = new Map(); // id -> dataURL (বা null)
  const fileOf = (it) => { const f = manager.resolveFile(it) || path.join(it.dir || '', it.filename || ''); return it.filename && fs.existsSync(f) ? f : null; };

  // ভিডিওর ১০% জায়গা থেকে একটা ছোট ছবি (ffmpeg দিয়ে), একবার বানিয়ে রেখে দেয়
  function videoFrame(file, out) {
    const ff = manager._ffmpegExe && manager._ffmpegExe(); if (!ff) return Promise.resolve(false);
    return new Promise((res) => {
      let p; try { fs.mkdirSync(thumbDir, { recursive: true }); p = spawn(ff, ['-hide_banner', '-loglevel', 'error', '-y', '-ss', '3', '-i', file, '-frames:v', '1', '-vf', 'scale=160:-2', out], { windowsHide: true }); } catch (e) { return res(false); }
      const t = setTimeout(() => { try { p.kill(); } catch (e) { /* ignore */ } }, 15000);
      p.on('error', () => { clearTimeout(t); res(false); });
      p.on('close', () => { clearTimeout(t); res(fs.existsSync(out) && fs.statSync(out).size > 0); });
    });
  }
  const small = (img, w = 64) => (img && !img.isEmpty() ? 'data:image/jpeg;base64,' + img.resize({ width: w, quality: 'good' }).toJPEG(80).toString('base64') : null); // JPEG: তালিকায় হালকা থাকে

  async function thumbOf(it) {
    const file = fileOf(it); if (!file) return null;
    const name = file.toLowerCase();
    try {
      if (VIDEO.test(name) || (it.type === 'video' && !/\.(mp3|m4a|opus|aac|ogg|wav|flac)$/i.test(name))) {
        const out = path.join(thumbDir, it.id + '.jpg');
        if (fs.existsSync(out) || await videoFrame(file, out)) { const d = small(nativeImage.createFromPath(out), 96); if (d) return d; }
      }
      if (IMAGE.test(name) && fs.statSync(file).size < 40e6) { const d = small(nativeImage.createFromPath(file)); if (d) return d; }
    } catch (e) { /* নিচে আইকন */ }
    // Mac-এ 'large' চাইলে অ্যাপই বন্ধ হয়ে যায়
    try { const ic = await app.getFileIcon(file, { size: process.platform === 'darwin' ? 'normal' : 'large' }); if (ic && !ic.isEmpty()) return ic.toDataURL(); } catch (e) { /* ignore */ }
    return null;
  }
  ipcMain.handle('dm:thumb', async (e, id) => {
    if (cache.has(id)) return cache.get(id);
    const it = manager.items.get(id); if (!it || it.status !== 'done') return null;
    const d = await thumbOf(it); cache.set(id, d); return d;
  });
  manager.on('removed', (id) => { cache.delete(id); try { fs.unlinkSync(path.join(thumbDir, id + '.jpg')); } catch (e) { /* ignore */ } });

  // ===== ডাউনলোড শেষের জানালা =====
  let win = null, cur = null, more = 0;
  const info = async () => {
    const it = cur && manager.items.get(cur); if (!it) return null;
    const file = fileOf(it);
    return { id: it.id, filename: it.filename || '', size: it.size || it.downloaded || 0, dir: it.dir || '', url: it.url || '', file: file || '', more, thumb: await thumbOf(it) };
  };
  function show(id) {
    if (win && !win.isDestroyed()) { more++; cur = id; info().then((d) => win && !win.isDestroyed() && win.webContents.send('dm:doneInfo', d)); win.showInactive(); return; }
    cur = id; more = 0;
    const wa = screen.getDisplayNearestPoint(screen.getCursorScreenPoint()).workArea, W = 460, H = 250;
    win = new BrowserWindow({ width: W, height: H, useContentSize: true, x: Math.round(wa.x + (wa.width - W) / 2), y: Math.round(wa.y + (wa.height - H) / 2), resizable: false, maximizable: false, minimizable: false, alwaysOnTop: true, show: false,
      title: 'SmartDM — ডাউনলোড শেষ', autoHideMenuBar: true, titleBarStyle: 'hidden', titleBarOverlay: overlay ? overlay() : undefined, icon: appIcon,
      webPreferences: { preload, contextIsolation: true, nodeIntegration: false, sandbox: true } });
    win.loadFile(path.join(__dirname, 'done.html'));
    win.webContents.once('did-finish-load', () => { win.show(); });
    win.on('closed', () => { win = null; cur = null; more = 0; });
  }
  ipcMain.handle('dm:doneInfo', () => info());
  ipcMain.handle('dm:doneOpen', (e, what) => {
    const it = cur && manager.items.get(cur); if (!it) return false;
    const file = fileOf(it);
    if (what === 'file' && file) shell.openPath(file);
    else if (what === 'folder') { if (file) shell.showItemInFolder(file); else shell.openPath(it.dir); }
    return true;
  });
  ipcMain.handle('dm:doneSet', (e, on) => { opt.doneDialog = !!on; saveCfg(); return opt.doneDialog; });
  manager.on('completed', (v) => { if (opt.doneDialog !== false) setTimeout(() => show(v.id), 300); });
  return { show };
}
module.exports = { setup };
