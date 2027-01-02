'use strict';
// "ডিভাইস অ্যাক্সেস"-এর মূল অংশ: এই কম্পিউটারে ঢুকতে দেওয়া, আর অন্য ফোন/PC-তে ঢোকা। নিয়ম access.js-এ।
const fs = require('fs');
const path = require('path');
const { ipcMain, dialog, shell, Notification, BrowserWindow, app } = require('electron');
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
  const host = access.createHost({
    onAsk: () => { showWin(); note(L('এই কম্পিউটারে ঢুকতে চায়', 'A device wants access to this computer'), host.state().ask ? host.state().ask.name : 'SmartDM'); },
    onChange: () => {
      const now = host.state().sessions;
      for (const s of now) if (!connected.has(s.id)) note(L('অ্যাক্সেস চালু', 'Access is on'), s.name);
      connected = new Set(now.map((s) => s.id));
      tell();
    },
  });
  app.on('before-quit', () => { host.stop(); });

  let other = null, stop = null, joining = null, timer = null;
  const drop = () => { other = null; clearInterval(timer); timer = null; if (stop) stop.abort(); tell(); };
  const state = () => ({ ...host.state(), other: other ? { name: other.name, kind: other.kind } : null, joining: !!joining, busy: !!stop });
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
      const c = await access.connect(String(addr), { signal: mine.signal, onCode: (code) => send('dm:accCode', code) });
      if (other) await other.close();
      drop(); other = c;
      // অন্য প্রান্ত থেকে বন্ধ করলে এখানেও বোঝা যায়
      timer = setInterval(() => { c.ping().catch((err) => { if (other === c && (c.dead() || err.message === 'closed')) drop(); }); }, 5000);
      return { ok: true };
    } catch (err) { return fail(mine.signal.aborted ? new Error('cancelled') : err); } finally { joining = null; tell(); }
  });
  ipcMain.handle('dm:accAbort', () => { if (joining) joining.abort(); });
  ipcMain.handle('dm:accClose', async () => { const c = other; if (!c) return; if (stop) stop.abort(); await c.close(); if (other === c) drop(); });
  ipcMain.handle('dm:accCancel', () => { if (stop) stop.abort(); });
  ipcMain.handle('dm:accList', async (e, side, p) => {
    try {
      p = String(p || '');
      if (side === 'there') return other ? { ok: true, items: await other.list(p) } : { ok: false, error: 'closed' };
      return { ok: true, items: access.listDir(roots(), p) };
    } catch (err) { if (other && other.dead()) drop(); return fail(err); }
  });
  ipcMain.handle('dm:accOpen', (e, p) => { try { shell.openPath(localDir(String(p || ''))); } catch (err) { /* ফোল্ডার নেই */ } });

  // এক দফা কাজ: একসাথে একটাই
  async function job(work) {
    if (!other) return { ok: false, error: 'closed' };
    if (stop) return { ok: false, error: 'busy' };
    const mine = stop = new AbortController(); tell();
    let done = 0, failed = 0;
    const step = (name) => (at, size) => send('dm:accProgress', { name, at, size, done });
    try {
      const c = other;
      await work(c, mine.signal, async (name, one) => {
        if (mine.signal.aborted) return;
        try { await one(step(name)); done++; } catch (err) { if (err.message === 'closed' || err.message === 'unreachable') throw err; failed++; }
      });
      if (mine.signal.aborted) return { ok: false, error: 'cancelled', done };
      return failed ? { ok: false, error: 'some', done } : { ok: true, done };
    } catch (err) { if (other && other.dead()) drop(); return fail(err); } finally { stop = null; send('dm:accProgress', null); tell(); }
  }
  // অন্য যন্ত্র থেকে নামানো (ফোল্ডারসহ)
  ipcMain.handle('dm:accGet', (e, items, into) => job(async (c, signal, each) => {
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
  const put = (paths, into) => job(async (c, signal, each) => {
    for (const f of share.expand(paths).files) await each(f.name, (onProgress) => c.upload(f.path, String(into), { rel: f.rel, signal, onProgress }));
  });
  // এই কম্পিউটারের পাশ থেকে টানা বা বাছা জিনিস
  ipcMain.handle('dm:accPut', (e, local, into) => {
    let paths; try { paths = (Array.isArray(local) ? local : []).slice(0, 2000).map((p) => access.resolve(roots(), String(p))); } catch (err) { return fail(err); }
    return put(paths, into);
  });
  // Explorer থেকে টেনে আনা বা "ফাইল বাছুন"
  ipcMain.handle('dm:accPutOs', (e, paths, into) => put((Array.isArray(paths) ? paths : []).filter((p) => typeof p === 'string' && p).slice(0, 2000), into));
  ipcMain.handle('dm:accPick', async (e, into) => {
    const r = await dialog.showOpenDialog(BrowserWindow.fromWebContents(e.sender), { properties: ['openFile', 'multiSelections'] });
    return r.canceled || !r.filePaths.length ? { ok: true, done: 0 } : put(r.filePaths, into);
  });
}

module.exports = { setup };
