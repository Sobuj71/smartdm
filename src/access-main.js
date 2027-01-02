'use strict';
// "ডিভাইস অ্যাক্সেস"-এর মূল অংশ: এই কম্পিউটারে ঢুকতে দেওয়া, আর অন্য ফোন/PC-তে ঢোকা। নিয়ম access.js-এ।
const fs = require('fs');
const path = require('path');
const { ipcMain, dialog, shell, Notification, BrowserWindow, app, nativeImage } = require('electron');
const access = require('./access');
const share = require('./share');
const { safeName } = require('./phone');

function setup({ manager, opt, showWin = () => {}, icon }) {
  const send = (ch, v) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send(ch, v));
  const tell = () => send('dm:accState');
  const note = (title, body) => {
    if (opt.notify === false || !Notification.isSupported()) return;
    const n = new Notification({ title, body, icon }); n.on('click', showWin); n.show();
  };
  const L = (bn, en) => (opt.lang === 'en' ? en : bn);
  let connected = new Set();
  // অন্য যন্ত্রের "ছবি-ভিডিও" ট্যাবের ছোট ছবি
  const thumb = async (file) => {
    if (!/\.(jpe?g|png|gif|webp|bmp|heic|mp4|mkv|mov|avi|webm|m4v|3gp)$/i.test(file)) return null;
    let im = null;
    if (nativeImage.createThumbnailFromPath && process.platform !== 'linux') im = await nativeImage.createThumbnailFromPath(file, { width: 160, height: 160 });
    else { const all = nativeImage.createFromPath(file); if (!all.isEmpty()) im = all.resize({ width: 160 }); }
    return im && !im.isEmpty() ? im.toJPEG(75) : null;
  };
  const host = access.createHost({
    thumb,
    onAsk: () => { showWin(); note(L('এই কম্পিউটারে ঢুকতে চায়', 'A device wants access to this computer'), host.state().ask ? host.state().ask.name : 'SmartDM'); },
    onChange: () => {
      const now = host.state().sessions;
      for (const s of now) if (!connected.has(s.id)) note(L('অ্যাক্সেস চালু', 'Access is on'), s.name);
      connected = new Set(now.map((s) => s.id));
      tell();
    },
  });
  app.on('before-quit', () => { host.stop(); });

  // একসাথে কয়েকটা যন্ত্রে যুক্ত থাকা যায়; প্রতিটার নিজের সংযোগ আর নিজের কাজ
  const links = new Map(); // নম্বর → { c, stop, timer }
  let nextId = 0, joining = null;
  const drop = (id) => { const l = links.get(id); if (!l) return; links.delete(id); clearInterval(l.timer); if (l.stop) l.stop.abort(); tell(); };
  const state = () => ({ ...host.state(), joining: !!joining, others: [...links].map(([id, l]) => ({ id, name: l.c.name, kind: l.c.kind, addr: l.c.addr, busy: !!l.stop })) });
  const roots = () => access.defaultRoots();
  const localDir = (p) => (p ? access.resolve(roots(), p) : manager.settings.defaultDir);
  const fail = (e) => ({ ok: false, error: e && e.message ? e.message : 'failed' });

  ipcMain.handle('dm:accState', () => state());
  ipcMain.handle('dm:accOn', async (e, on) => { try { if (on) await host.start(); else await host.stop(); return { ok: true }; } catch (err) { return { ok: false, error: err.code === 'EADDRINUSE' ? 'port' : 'failed' }; } });
  ipcMain.handle('dm:accAnswer', (e, id, yes) => host.answer(String(id), !!yes));
  ipcMain.handle('dm:accEnd', (e, id) => host.end(String(id)));
  ipcMain.handle('dm:accFind', () => access.find());
  ipcMain.handle('dm:accConnect', async (e, addr) => {
    if (joining) return { ok: false, error: 'busy' };
    const mine = joining = new AbortController(); tell();
    try {
      addr = String(addr).trim();
      const c = await access.connect(addr, { signal: mine.signal, onCode: (code) => send('dm:accCode', code) });
      for (const [id, l] of links) if (l.c.addr === addr) { drop(id); l.c.close(); } // একই যন্ত্রে আবার: পুরনোটা বন্ধ
      const id = ++nextId, l = { c, stop: null };
      links.set(id, l);
      // অন্য প্রান্ত থেকে বন্ধ করলে এখানেও বোঝা যায়
      l.timer = setInterval(() => { c.ping().catch((err) => { if (c.dead() || err.message === 'closed') drop(id); }); }, 5000);
      return { ok: true, id };
    } catch (err) { return fail(mine.signal.aborted ? new Error('cancelled') : err); } finally { joining = null; tell(); }
  });
  ipcMain.handle('dm:accAbort', () => { if (joining) joining.abort(); });
  ipcMain.handle('dm:accClose', async (e, id) => { const l = links.get(id); if (!l) return; if (l.stop) l.stop.abort(); await l.c.close(); drop(id); });
  ipcMain.handle('dm:accCancel', (e, id) => { const l = links.get(id); if (l && l.stop) l.stop.abort(); });
  ipcMain.handle('dm:accList', async (e, side, p, id) => {
    try {
      p = String(p || '');
      if (side !== 'there') return { ok: true, items: access.listDir(roots(), p) };
      const l = links.get(id);
      return l ? { ok: true, items: await l.c.list(p) } : { ok: false, error: 'closed' };
    } catch (err) { const l = links.get(id); if (l && l.c.dead()) drop(id); return fail(err); }
  });
  ipcMain.handle('dm:accThumb', async (e, id, p) => {
    const l = links.get(id);
    if (!l) return '';
    try {
      const b = await l.c.thumb(String(p || ''));
      return b.length ? 'data:image/' + (b[0] === 0x89 ? 'png' : 'jpeg') + ';base64,' + b.toString('base64') : '';
    } catch (err) { return ''; }
  });
  ipcMain.handle('dm:accOpen', (e, p) => { try { shell.openPath(localDir(String(p || ''))); } catch (err) { /* ফোল্ডার নেই */ } });

  // এক যন্ত্রে একসাথে এক দফা কাজ; আলাদা যন্ত্রে পাশাপাশি চলে
  async function job(id, work) {
    const l = links.get(id);
    if (!l) return { ok: false, error: 'closed' };
    if (l.stop) return { ok: false, error: 'busy' };
    const mine = l.stop = new AbortController(); tell();
    let done = 0, failed = 0;
    const step = (name) => (at, size) => send('dm:accProgress', { id, name, at, size, done });
    try {
      await work(l.c, mine.signal, async (name, one) => {
        if (mine.signal.aborted) return;
        try { await one(step(name)); done++; } catch (err) { if (err.message === 'closed' || err.message === 'unreachable') throw err; failed++; }
      });
      if (mine.signal.aborted) return { ok: false, error: 'cancelled', done };
      return failed ? { ok: false, error: 'some', done } : { ok: true, done };
    } catch (err) { if (l.c.dead()) drop(id); return fail(err); } finally { l.stop = null; send('dm:accProgress', { id, end: true }); tell(); }
  }
  // অন্য যন্ত্র থেকে নামানো (ফোল্ডারসহ)
  ipcMain.handle('dm:accGet', (e, id, items, into) => job(id, async (c, signal, each) => {
    let left = share.MAX_FILES;
    const walk = async (it, dir, depth) => {
      if (signal.aborted || left <= 0) return;
      if (it.dir) {
        const sub = path.join(dir, safeName(it.name));
        fs.mkdirSync(sub, { recursive: true });
        if (depth < 12) for (const f of await c.list(it.path)) await walk({ ...f, path: it.path + '/' + f.id }, sub, depth + 1);
        return;
      }
      left--;
      await each(it.name, (onProgress) => c.download(String(it.path), dir, it.name, { signal, onProgress }));
    };
    const dir = localDir(String(into || ''));
    for (const it of (Array.isArray(items) ? items : []).slice(0, 2000)) await walk(it, dir, 0);
  }));
  const put = (id, paths, into) => job(id, async (c, signal, each) => {
    for (const f of share.expand(paths).files) await each(f.name, (onProgress) => c.upload(f.path, String(into), { rel: f.rel, signal, onProgress }));
  });
  // এই কম্পিউটারের পাশ থেকে টানা বা বাছা জিনিস
  ipcMain.handle('dm:accPut', (e, id, local, into) => {
    let paths; try { paths = (Array.isArray(local) ? local : []).slice(0, 2000).map((p) => access.resolve(roots(), String(p))); } catch (err) { return fail(err); }
    return put(id, paths, into);
  });
  // Explorer থেকে টেনে আনা বা "ফাইল বাছুন"
  ipcMain.handle('dm:accPutOs', (e, id, paths, into) => put(id, (Array.isArray(paths) ? paths : []).filter((p) => typeof p === 'string' && p).slice(0, 2000), into));
  ipcMain.handle('dm:accPick', async (e, id, into) => {
    const r = await dialog.showOpenDialog(BrowserWindow.fromWebContents(e.sender), { properties: ['openFile', 'multiSelections'] });
    return r.canceled || !r.filePaths.length ? { ok: true, done: 0 } : put(id, r.filePaths, into);
  });
}

module.exports = { setup };
