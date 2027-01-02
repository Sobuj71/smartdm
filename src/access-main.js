'use strict';
// "ডিভাইস অ্যাক্সেস"-এর মূল অংশ: এই কম্পিউটারে ঢুকতে দেওয়া, আর অন্য ফোন/PC-তে ঢোকা। নিয়ম access.js-এ।
const fs = require('fs');
const path = require('path');
const { ipcMain, dialog, shell, Notification, BrowserWindow, app, nativeImage, safeStorage, powerSaveBlocker, clipboard } = require('electron');
const access = require('./access');
const share = require('./share');
const { safeName } = require('./phone');
const remoteScreen = require('./access-screen');

function setup({ manager, opt, saveCfg = () => {}, showWin = () => {}, openWindow = () => {}, icon }) {
  const send = (ch, v) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send(ch, v));
  const tell = () => send('dm:accState');
  const note = (title, body) => {
    if (opt.notify === false || !Notification.isSupported()) return;
    const n = new Notification({ title, body, icon }); n.on('click', showWin); n.show();
  };
  const L = (bn, en) => (opt.lang === 'en' ? en : bn);
  let connected = new Set();
  const store = () => (opt.access = Object.assign({ pw: '', on: false, log: [], saved: [] }, opt.access));
  // পাসওয়ার্ড সিস্টেমের নিজস্ব তালা (Windows DPAPI ইত্যাদি) দিয়ে বন্ধ করে রাখা; তালা না থাকলে সেভ হয় না
  const lock = (s) => { try { return s && safeStorage.isEncryptionAvailable() ? safeStorage.encryptString(s).toString('base64') : ''; } catch (e) { return ''; } };
  const unlock = (s) => { try { return s ? safeStorage.decryptString(Buffer.from(s, 'base64')) : ''; } catch (e) { return ''; } };
  const record = (name, how) => { const a = store(); a.log = [{ t: Date.now(), name, how }, ...a.log].slice(0, 50); saveCfg(); };
  // অ্যাক্সেস চালু থাকা অবস্থায় কম্পিউটার ঘুমিয়ে পড়ে না
  let awake = null;
  const keepAwake = (on) => {
    if (on && awake === null) awake = powerSaveBlocker.start('prevent-app-suspension');
    else if (!on && awake !== null) { powerSaveBlocker.stop(awake); awake = null; }
  };
  // অন্য যন্ত্রের "ছবি-ভিডিও" ট্যাবের ছোট ছবি
  const thumb = async (file) => {
    if (!/\.(jpe?g|png|gif|webp|bmp|heic|mp4|mkv|mov|avi|webm|m4v|3gp)$/i.test(file)) return null;
    let im = null;
    if (nativeImage.createThumbnailFromPath && process.platform !== 'linux') im = await nativeImage.createThumbnailFromPath(file, { width: 160, height: 160 });
    else { const all = nativeImage.createFromPath(file); if (!all.isEmpty()) im = all.resize({ width: 160 }); }
    return im && !im.isEmpty() ? im.toJPEG(75) : null;
  };
  let host = null;
  const view = remoteScreen.setup({ allowed: () => store().screen === true, end: (sid) => host.end(sid), label: (name) => name + L(' আপনার স্ক্রিন দেখছে', ' is viewing your screen') });
  host = access.createHost({
    thumb,
    screen: view,
    clip: { get: () => (store().clip === false ? '' : clipboard.readText()), set: (t) => { if (store().clip !== false && t) clipboard.writeText(t); } },
    onLocked: (name) => { note(L('ভুল পাসওয়ার্ড', 'Wrong password'), L('পাঁচবার ভুল হওয়ায় ১০ মিনিট বন্ধ: ', 'Locked for 10 minutes after 5 tries: ') + name); record(name, 'locked'); },
    onRevoke: () => { store().pw = ''; saveCfg(); note(L('সব অনুমতি বাতিল', 'All access revoked'), L('পাসওয়ার্ড মুছে গেছে।', 'The password was removed.')); },
    onAsk: () => { showWin(); note(L('এই কম্পিউটারে ঢুকতে চায়', 'A device wants access to this computer'), host.state().ask ? host.state().ask.name : 'SmartDM'); },
    onChange: () => {
      const now = host.state().sessions;
      for (const s of now) if (!connected.has(s.id)) {
        note(L('এই কম্পিউটারে ঢুকেছে', 'Connected to this computer'), s.name + (s.pw ? L(' (পাসওয়ার্ড দিয়ে)', ' (by password)') : ''));
        record(s.name, s.pw ? 'password' : 'ask');
      }
      connected = new Set(now.map((s) => s.id));
      tell();
    },
  });
  app.on('before-quit', () => { host.stop(); });
  // যুক্ত যন্ত্রের সাথে কপি-পেস্ট: এখানে কপি করলে ওখানে, ওখানে করলে এখানে। শুরুর লেখা পাঠানো হয় না।
  let mine = null, syncing = false;
  setInterval(async () => {
    if (syncing || !links.size || store().clip === false) { if (!links.size) mine = null; return; }
    syncing = true;
    try {
      const now = clipboard.readText();
      const changed = mine !== null && now !== mine && now;
      mine = now;
      for (const l of links.values()) {
        try {
          if (changed) { await l.c.clipSet(now); l.theirs = now; continue; }
          const t = await l.c.clipGet();
          if (l.theirs !== undefined && t && t !== l.theirs && t !== mine) { clipboard.writeText(t); mine = t; }
          l.theirs = t;
        } catch (e) { /* পুরনো ভার্সন বা সংযোগ নেই */ }
      }
    } finally { syncing = false; }
  }, 1500).unref();
  const turn = async (on) => { if (on) await host.start(); else await host.stop(); keepAwake(on); };
  // পাসওয়ার্ড দেওয়া থাকলে অ্যাপ চালু হলেই অ্যাক্সেস আবার চালু, যাতে বাইরে থেকে ঢোকা যায়
  app.whenReady().then(async () => {
    const pw = unlock(store().pw);
    if (!pw) return;
    try { host.setPassword(pw); if (store().on) await turn(true); } catch (e) { /* পোর্ট ব্যস্ত বা পাসওয়ার্ড ছোট */ }
  });

  // একসাথে কয়েকটা যন্ত্রে যুক্ত থাকা যায়; প্রতিটার নিজের সংযোগ আর নিজের কাজ
  const links = new Map(); // নম্বর → { c, stop, timer }
  let nextId = 0, joining = null;
  const drop = (id) => { const l = links.get(id); if (!l) return; links.delete(id); clearInterval(l.timer); if (l.stop) l.stop.abort(); tell(); };
  const state = () => ({ ...host.state(), screen: store().screen === true, clip: store().clip !== false, pwSet: host.hasPassword(), log: store().log.slice(0, 20), saved: store().saved.map((d) => ({ addr: d.addr, name: d.name, hasPw: !!d.pw })), joining: !!joining, others: [...links].map(([id, l]) => ({ id, name: l.c.name, kind: l.c.kind, addr: l.c.addr, busy: !!l.stop })) });
  const roots = () => access.defaultRoots();
  const localDir = (p) => (p ? access.resolve(roots(), p) : manager.settings.defaultDir);
  const fail = (e) => ({ ok: false, error: e && e.message ? e.message : 'failed' });

  ipcMain.handle('dm:accState', () => state());
  ipcMain.handle('dm:accOn', async (e, on) => { try { await turn(!!on); store().on = !!on; saveCfg(); return { ok: true }; } catch (err) { return { ok: false, error: err.code === 'EADDRINUSE' ? 'port' : 'failed' }; } });
  ipcMain.handle('dm:accAnswer', (e, id, yes) => host.answer(String(id), !!yes));
  ipcMain.handle('dm:accEnd', (e, id) => host.end(String(id)));
  ipcMain.handle('dm:accFind', () => access.find());
  ipcMain.handle('dm:accClip', (e, on) => { store().clip = !!on; saveCfg(); mine = null; for (const l of links.values()) l.theirs = undefined; });
  ipcMain.handle('dm:accScreenOn', (e, on) => { store().screen = !!on; saveCfg(); if (!on) view.hide(); tell(); });
  const screens = new Map();
  ipcMain.handle('dm:accView', (e, id, cam) => {
    const l = links.get(id);
    if (!l) return;
    cam = !!cam && l.c.kind === 'phone';
    const key = (cam ? 'c' : 's') + id;
    const old = screens.get(key);
    if (old && !old.isDestroyed()) { old.show(); old.focus(); return; }
    const w = new BrowserWindow({ width: l.c.kind === 'phone' ? 460 : 1100, height: l.c.kind === 'phone' ? 900 : 720, title: 'SmartDM — ' + l.c.name, autoHideMenuBar: true, icon,
      webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
    w.loadFile(path.join(__dirname, 'screen.html'), { query: { id: String(id), kind: l.c.kind, cam: cam ? '1' : '' } });
    screens.set(key, w); w.on('closed', () => screens.delete(key));
  });
  ipcMain.handle('dm:accScreen', async (e, id) => {
    const l = links.get(id);
    if (!l) return { ok: false, error: 'closed' };
    try { const f = await l.c.screen(); return { ok: true, w: f.w, h: f.h, src: 'data:image/jpeg;base64,' + f.data.toString('base64') }; } catch (err) { if (l.c.dead()) drop(id); return fail(err); }
  });
  ipcMain.handle('dm:accCamera', async (e, id, front) => {
    const l = links.get(id);
    if (!l) return { ok: false, error: 'closed' };
    try { const f = await l.c.camera(!!front); return { ok: true, src: 'data:image/jpeg;base64,' + f.data.toString('base64') }; } catch (err) { if (l.c.dead()) drop(id); return fail(err); }
  });
  // ক্যামেরা থেকে নেওয়া ছবি বা ভিডিও ডাউনলোড ফোল্ডারে
  ipcMain.handle('dm:accSaveShot', (e, data, video) => {
    try {
      const dir = manager.settings.defaultDir;
      fs.mkdirSync(dir, { recursive: true });
      const base = 'SmartDM-camera-' + new Date().toISOString().replace(/[:T]/g, '-').slice(0, 19), ext = video ? '.webm' : '.jpg';
      let name = base + ext;
      for (let i = 1; fs.existsSync(path.join(dir, name)); i++) name = `${base} (${i})${ext}`;
      fs.writeFileSync(path.join(dir, name), Buffer.from(data), { flag: 'wx' });
      return { ok: true, name };
    } catch (err) { return fail(err); }
  });
  ipcMain.handle('dm:accAudio', async (e, id) => {
    const l = links.get(id);
    if (!l) return { ok: false, error: 'closed' };
    try { const a = await l.c.audio(); return { ok: true, rate: a.rate, data: a.data }; } catch (err) { return fail(err); }
  });
  ipcMain.handle('dm:accPhone', async (e, id, cmd) => {
    const l = links.get(id);
    if (!l || !cmd || typeof cmd !== 'object') return { ok: false, error: 'closed' };
    try { return { ok: true, data: await l.c.phone(cmd) }; } catch (err) { if (l.c.dead()) drop(id); return fail(err); }
  });
  ipcMain.handle('dm:accInput', async (e, id, cmd) => {
    const l = links.get(id);
    if (!l || !cmd || typeof cmd !== 'object') return { ok: false, error: 'closed' };
    try { await l.c.input(cmd); return { ok: true }; } catch (err) { return fail(err); }
  });
  ipcMain.handle('dm:accWindow', () => openWindow());
  ipcMain.handle('dm:accPw', () => unlock(store().pw));
  ipcMain.handle('dm:accSetPw', (e, p) => {
    p = String(p || '');
    try { host.setPassword(p); } catch (err) { return fail(err); }
    store().pw = lock(p); saveCfg(); tell();
    return { ok: true, kept: !p || !!store().pw };
  });
  ipcMain.handle('dm:accRevokeAll', () => { host.revokeAll(); });
  // অন্য যন্ত্রের সব অনুমতি বাতিল (হারানো ফোনের জন্য)
  ipcMain.handle('dm:accRevoke', async (e, id) => { const l = links.get(id); if (!l) return { ok: false, error: 'closed' }; try { await l.c.revoke(); drop(id); return { ok: true }; } catch (err) { return fail(err); } });
  ipcMain.handle('dm:accForget', (e, addr) => { const a = store(); a.saved = a.saved.filter((d) => d.addr !== addr); saveCfg(); tell(); });
  ipcMain.handle('dm:accConnect', async (e, addr, password, keep) => {
    if (joining) return { ok: false, error: 'busy' };
    const mine = joining = new AbortController(); tell();
    try {
      addr = String(addr).trim();
      const known = store().saved.find((d) => d.addr === addr);
      const pw = String(password || '') || unlock(known && known.pw);
      const c = await access.connect(addr, { signal: mine.signal, password: pw, onCode: (code) => send('dm:accCode', code) });
      // ঠিকানা মনে রাখা; পাসওয়ার্ড শুধু "সেভ রাখুন" টিক থাকলে
      const a = store();
      a.saved = [{ addr, name: c.name, pw: keep ? lock(pw) : '' }, ...a.saved.filter((d) => d.addr !== addr)].slice(0, 12); saveCfg();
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
