'use strict';
// নতুন সুবিধার মূল (main process) অংশ: ডেটার হিসাব ও দৈনিক সীমা, নেট ফিরলে নিজে চালু,
// প্লেলিস্ট আর ফোন থেকে লিংক নেওয়া। main.js শুধু setup() ডাকে, যাতে মূল ফাইলে বদল কম থাকে।
const { ipcMain, net, powerMonitor, Notification, dialog, shell, BrowserWindow } = require('electron');
const phone = require('./phone');
const share = require('./share');
const { createLink } = require('./link');
const { Session } = require('./transfer');
const { createHistory } = require('./history');
const I18N = require('./i18n');
const { playlistOnly, isPlaylistUrl } = require('./engine');

const VIDEO_SITES = /(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|tiktok\.com|instagram\.com|twitter\.com|x\.com)\//i;

function setup({ manager, opt, saveCfg, openAddWindow, openPopup, icon, showWin = () => {} }) {
  // ===== ডেটার হিসাব ও দৈনিক সীমা =====
  ipcMain.handle('dm:usage', () => manager.getUsage());
  ipcMain.handle('dm:setCap', (e, mb) => manager.setCap(mb));
  let capTold = '';
  setInterval(() => { // সীমা শেষ হলে দিনে একবার জানানো
    const u = manager.getUsage(), day = new Date().toDateString();
    if (u.capReached && capTold !== day && opt.notify !== false && Notification.isSupported()) {
      capTold = day;
      const L = (t) => (opt.lang === 'en' ? I18N.tr(t) : t);
      new Notification({ title: L('আজকের ডেটা সীমা শেষ'), body: L('ডাউনলোড থামানো হয়েছে, কাল নিজে আবার চালু হবে। সীমা বদলাতে SmartDM-এ "ডেটার হিসাব" খুলুন।'), icon }).show();
    }
  }, 15000).unref();

  // ===== নেট ফিরলে নিজে চালু =====
  ipcMain.handle('dm:retryNet', () => manager.retryNetNow());
  let wasOnline = true;
  setInterval(() => { let on = true; try { on = net.isOnline(); } catch (e) { /* ignore */ } if (on && !wasOnline) manager.retryNetNow(); wasOnline = on; }, 3000).unref();
  try { powerMonitor.on('resume', () => setTimeout(() => manager.retryNetNow(), 4000)); } catch (e) { /* ignore */ }

  // ===== প্লেলিস্ট =====
  ipcMain.handle('dm:isPlaylist', (e, url) => ({ any: isPlaylistUrl(url), only: playlistOnly(url) }));
  ipcMain.handle('dm:playlistInfo', (e, url) => manager.playlistInfo(url).then((v) => ({ ok: true, v }), (err) => ({ ok: false, error: err.message })));

  // ===== ফোন থেকে লিংক =====
  opt.phone = { enabled: false, code: '', ...(opt.phone || {}) };
  if (!opt.phone.code) { opt.phone.code = phone.newCode(); saveCfg(); }
  let server = null, finder = null, lastError = '';
  const history = createHistory(require('path').join(require('electron').app.getPath('userData'), 'share-history.json'));
  require('electron').app.on('before-quit', () => history.flush());
  const incoming = [], outgoing = []; // এই চালুর মধ্যে নেওয়া আর পাঠানোর দফা, নতুনটা আগে
  const keep = (list, s) => { list.unshift(s); list.length = Math.min(list.length, 12); return s; };
  // ফাইল আসা শুরু হলে মূল জানালাকে জানানো, যাতে অগ্রগতির পর্দা নিজে খোলে
  const announce = (id) => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:shareIncoming', id));
  // আগে তালিকা পাঠানো এক দফার সব ফাইল এসে গেলে ফাইল নেওয়া বন্ধ হয় (সংযোগ ঝুলে থাকে না)
  let recvClosed = false;
  const tell = () => BrowserWindow.getAllWindows().forEach((w) => !w.isDestroyed() && w.webContents.send('dm:shareState'));
  const closeIfDone = (s) => {
    // যুক্ত ফোনের পাঠানো দফা শেষ: সংযোগও বন্ধ
    if (s.fromLink) { if (s.files.every((f) => f.state === 'done')) link.finished(true); return; }
    if (recvClosed || !s.offered || !s.files.every((f) => f.state === 'done')) return;
    if (incoming.some((x) => x !== s && x.offered && !x.view().finished)) return; // আরেকজনের ফাইল তখনো আসছে
    recvClosed = true; tell();
  };
  const onOffer = ({ batch, from, files, ip }) => {
    if (!files.length) return;
    const s = keep(incoming, new Session({ id: batch, dir: 'in', peer: from, files }));
    s.offered = true; s.fromLink = link.isFrom(ip); announce(batch);
  };
  const slots = new Map(); // জমা হওয়ার পথ → কোন দফার কত নম্বর ফাইল
  const onProgress = (p) => {
    const slot = p.slot || p.path;
    let at = slots.get(slot);
    if (!at) {
      let s = p.batch && incoming.find((x) => x.id === p.batch);
      if (!s) { s = keep(incoming, new Session({ id: p.batch || p.path, dir: 'in' })); announce(s.id); } // পুরনো ভার্সনের প্রেরক
      const i = p.index >= 0 && p.index < s.files.length ? p.index : s.add({ name: p.name, size: p.size });
      slots.set(slot, at = { s, i });
    }
    at.s.set(at.i, { name: p.name, size: p.size, done: p.done, state: p.state, path: p.path });
    if (p.state !== 'running') slots.delete(slot);
    if (p.state === 'done') closeIfDone(at.s);
  };
  const onFile = (f) => {
    manager.addReceived(f.path, f.size);
    const from = incoming.find((x) => x.id === f.batch) || (link.phone() ? { peer: link.phone().name } : null);
    history.add({ dir: 'in', peer: (from && from.peer) || '', kind: 'file', name: f.name, size: f.size, path: f.path, ok: true });
    if (opt.notify !== false && Notification.isSupported()) {
      const n = new Notification({ title: opt.lang === 'en' ? 'File received' : 'ফাইল এসেছে', body: f.name, icon });
      n.on('click', () => shell.showItemInFolder(f.path)); n.show();
    }
  };
  // যুক্ত ফোন: Accept / Refuse, ফোনের ছবি-ভিডিও দেখা আর নামানো
  const link = createLink({
    saveDir: () => manager.settings.defaultDir, onFile,
    idle: () => !sending && !incoming.some((x) => x.fromLink && !x.view().finished),
    onAccept: () => { recvClosed = false; },
    onDone: (received) => { if (received) recvClosed = true; tell(); },
    addSession: (s) => { keep(incoming, s); announce(s.id); },
    onChange: tell,
    onAsk: () => {
      showWin(); tell();
      if (opt.notify !== false && Notification.isSupported()) {
        const n = new Notification({ title: opt.lang === 'en' ? 'A phone wants to connect' : 'ফোন কানেক্ট করতে চায়', body: 'SmartDM', icon });
        n.on('click', showWin); n.show();
      }
    },
  });
  const onLink = ({ url, title, video }) => {
    const isVideo = video || VIDEO_SITES.test(url);
    if (opt.askFirst !== false) { openAddWindow({ url, video: isVideo, filename: isVideo ? '' : '' }); return; }
    manager.add({ url, video: isVideo }).then((v) => { if (v && openPopup) openPopup(v.id); }).catch((err) => openAddWindow({ url, video: isVideo, error: err.message }));
  };
  const onText = ({ from, text }) => {
    history.add({ dir: 'in', peer: from, kind: 'text', text, ok: true });
    showWin(); tell(); announce('text');
    if (opt.notify !== false && Notification.isSupported()) {
      const n = new Notification({ title: from || 'SmartDM', body: text.slice(0, 200), icon });
      n.on('click', showWin); n.show();
    }
  };
  const stop = () => new Promise((r) => {
    if (finder) { try { finder.close(); } catch (e) { /* ignore */ } finder = null; }
    if (!server) return r(); server.close(() => r()); server.closeAllConnections(); server = null;
  });
  // কেউ ফাইল পাঠাতে চাইলে: "নেব / নেব না"
  const takes = new Map();
  const onTake = ({ from, ip, files }) => new Promise((resolve) => {
    const id = require('crypto').randomBytes(6).toString('hex');
    const size = files.reduce((a, f) => a + f.size, 0);
    const done = (yes) => { if (!takes.delete(id)) return; clearTimeout(timer); if (yes) recvClosed = false; tell(); resolve(yes); };
    const timer = setTimeout(() => done(false), 60000);
    takes.set(id, { id, from: from || ip.replace(/^::ffff:/, ''), count: files.length, size, first: files[0] ? files[0].name : '', done });
    showWin(); tell();
    if (opt.notify !== false && Notification.isSupported()) {
      const n = new Notification({ title: opt.lang === 'en' ? 'Someone wants to send files' : 'ফাইল পাঠাতে চায়', body: from || 'SmartDM', icon });
      n.on('click', showWin); n.show();
    }
  });
  ipcMain.handle('dm:takeState', () => { const t = takes.values().next().value; return t ? { id: t.id, from: t.from, count: t.count, size: t.size, first: t.first } : null; });
  ipcMain.handle('dm:takeAnswer', (e, id, yes) => { const t = takes.get(id); if (t) t.done(!!yes); });
  const startServer = async () => {
    await stop(); lastError = '';
    if (!opt.phone.enabled) { await link.end(); return; }
    try { server = await phone.start({ code: () => opt.phone.code, onLink, saveDir: () => manager.settings.defaultDir, onFile, onProgress, onOffer, onText, open: (ip) => (link.isFrom(ip) ? 'linked' : !recvClosed), onConnect: link.onConnect, onBye: link.onBye, onAsk: onTake, trusted: (ip) => link.isFrom(ip) }); finder = phone.answerFind(phone.PORT); } catch (e) { lastError = e.code === 'EADDRINUSE' ? 'পোর্ট ' + phone.PORT + ' অন্য প্রোগ্রাম ব্যবহার করছে' : e.message; server = null; }
  };
  const state = () => ({ enabled: opt.phone.enabled, running: !!server, closed: recvClosed && !!server, code: opt.phone.code, addrs: phone.lanAddrs(), port: phone.PORT, pair: phone.pairText(opt.phone.code), error: lastError });
  ipcMain.handle('dm:phone', () => state());
  ipcMain.handle('dm:linkState', () => link.state());
  ipcMain.handle('dm:linkAnswer', (e, id, yes) => link.answer(id, yes));
  ipcMain.handle('dm:linkEnd', () => link.end());
  ipcMain.handle('dm:linkList', (e, kind, offset) => link.list(kind, offset));
  ipcMain.handle('dm:linkThumb', (e, kind, id) => link.thumb(kind, String(id)));
  ipcMain.handle('dm:linkGet', (e, kind, items) => link.get(kind, Array.isArray(items) ? items : []));
  ipcMain.handle('dm:linkSend', async () => {
    const to = link.target(); if (!to) return { ok: false, error: 'unreachable' };
    const testPick = !require('electron').app.isPackaged && process.env.SMARTDM_TEST_PICK;
    const r = testPick ? { filePaths: [testPick] } : await dialog.showOpenDialog({ properties: ['openFile', 'multiSelections'] });
    if (r.canceled || !r.filePaths.length) return { ok: true };
    return sendMany([{ addr: to.addr, code: to.code }], r.filePaths);
  });
  ipcMain.handle('dm:shareReopen', () => { recvClosed = false; tell(); return state(); });
  ipcMain.handle('dm:phoneSet', async (e, on) => { recvClosed = false; opt.phone.enabled = !!on; saveCfg(); await startServer(); return state(); });
  ipcMain.handle('dm:phoneNewCode', async () => { opt.phone.code = phone.newCode(); saveCfg(); return state(); });
  ipcMain.handle('dm:shareLists', () => ({ incoming: incoming.map((x) => x.view()), outgoing: outgoing.map((x) => x.view()), dir: manager.settings.defaultDir }));
  ipcMain.handle('dm:shareShow', (e, p) => { if (incoming.some((x) => x.files.some((f) => f.path === p && f.state === 'done'))) shell.showItemInFolder(p); });
  ipcMain.handle('dm:shareFind', () => share.find());
  const picked = []; // শুধু ব্যবহারকারী নিজে বেছে দেওয়া ফাইল বা ফোল্ডারই পাঠানো যায়
  const pickedNames = () => picked.map((p) => require('path').basename(p));
  const addPicked = (paths) => { for (const p of paths) if (typeof p === 'string' && p && !picked.includes(p)) picked.push(p); return pickedNames(); };
  ipcMain.handle('dm:shareAdd', (e, paths) => addPicked(Array.isArray(paths) ? paths.slice(0, 2000) : []));
  ipcMain.handle('dm:sharePick', async (e, clear, folder) => {
    if (clear) { picked.length = 0; return []; }
    // শুধু পরীক্ষায় (বানানো অ্যাপে নয়): ফাইল বাছার জানালা ছাড়াই একটা ফাইল
    const testPick = !require('electron').app.isPackaged && process.env.SMARTDM_TEST_PICK;
    const r = testPick ? { filePaths: [testPick] } : await dialog.showOpenDialog({ properties: [folder ? 'openDirectory' : 'openFile', 'multiSelections'] });
    return addPicked(r.canceled ? [] : r.filePaths);
  });
  // আগে যেসব যন্ত্রে পাঠানো হয়েছে: নাম, ঠিকানা আর কোড মনে রাখা, যাতে এক চাপে আবার পাঠানো যায়
  opt.shareDevices = Array.isArray(opt.shareDevices) ? opt.shareDevices : [];
  const remember = (name, addr, code) => {
    if (!name || (link.phone() && link.phone().token === code)) return; // যুক্ত ফোনের টোকেন শুধু ওই সংযোগের
    opt.shareDevices = [{ name, addr, code: phone.norm(code) }, ...opt.shareDevices.filter((d) => d.name !== name)].slice(0, 10);
    saveCfg();
  };
  // যন্ত্রের IP বদলে গেলে নাম দিয়ে আবার খোঁজা
  const reach = async (t) => {
    const saved = opt.shareDevices.find((d) => d.name === t.saved);
    let addr = saved ? saved.addr : t.addr; const code = saved ? saved.code : t.code;
    let h = await share.hello(addr, code);
    if (!h.ok && h.error === 'unreachable' && saved) {
      const found = (await share.find()).find((d) => d.name === saved.name);
      if (found) { addr = found.addr; h = await share.hello(addr, code); }
    }
    return { addr, code, h };
  };
  let sending = null; // চলতে থাকা পাঠানোর AbortController
  ipcMain.handle('dm:shareCancel', () => { if (sending) sending.abort(); link.cancel(); });
  ipcMain.handle('dm:shareSend', async (e, targets) => {
    if (!picked.length) return { ok: false, error: 'nofile' };
    const r = await sendMany(targets, picked.slice());
    if (r.ok) picked.length = 0;
    return r;
  });
  // "যুক্ত হন": পাঠানোর আগে ঠিকানা আর কোড ঠিক আছে কিনা দেখা
  ipcMain.handle('dm:shareCheck', async (e, target) => { const { h } = await reach(target || {}); return h.ok ? { ok: true, name: h.name } : { ok: false, error: h.error }; });
  ipcMain.handle('dm:shareText', async (e, targets, text) => {
    text = String(text || '').trim().slice(0, 20000);
    if (!text || !Array.isArray(targets) || !targets.length) return { ok: false, error: 'empty' };
    const results = await Promise.all(targets.slice(0, 10).map(async (t) => {
      const { addr, code, h } = await reach(t);
      if (!h.ok) return { ok: false, error: h.error };
      if (!h.text) return { ok: false, error: 'old' };
      const ok = await share.sendText(addr, code, text);
      history.add({ dir: 'out', peer: h.name, kind: 'text', text, ok });
      if (ok) remember(h.name, addr, code);
      return { ok, error: ok ? '' : 'unreachable' };
    }));
    tell();
    return results.find((r) => !r.ok) || { ok: true };
  });
  ipcMain.handle('dm:shareTextTargetLink', () => (link.target() ? { addr: link.target().addr, code: link.target().code } : null));
  ipcMain.handle('dm:shareDevices', () => opt.shareDevices.map((d) => ({ name: d.name })));
  ipcMain.handle('dm:shareForget', (e, name) => { opt.shareDevices = opt.shareDevices.filter((d) => d.name !== name); saveCfg(); return opt.shareDevices.map((d) => ({ name: d.name })); });
  ipcMain.handle('dm:shareHistory', () => history.list().slice(-200).map(({ path: p, ...e }) => ({ ...e, path: p && require('fs').existsSync(p) ? p : '' })));
  ipcMain.handle('dm:shareHistoryClear', () => { history.clear(); });
  ipcMain.handle('dm:shareCopy', (e, text) => { require('electron').clipboard.writeText(String(text || '')); });

  // একসাথে এক বা একাধিক যন্ত্রে
  async function sendMany(targets, paths) {
    if (sending) return { ok: false, error: 'busy' };
    if (!Array.isArray(targets) || !targets.length) return { ok: false, error: 'unreachable' };
    const stop = sending = new AbortController();
    try {
      const { files, more } = share.expand(paths);
      if (!files.length) return { ok: false, error: 'nofile' };
      const results = await Promise.all(targets.slice(0, 10).map((t) => sendOne(t, files, stop)));
      const bad = results.find((r) => !r.ok);
      // যুক্ত ফোনে সব পৌঁছালে সংযোগ বন্ধ
      if (!bad && link.phone() && targets.length === 1 && link.phone().token === targets[0].code) { sending = null; await link.finished(false); }
      if (bad) return bad;
      return { ok: true, note: more ? 'more' : results.find((r) => r.note)?.note || '' };
    } finally { sending = null; }
  }
  async function sendOne(t, files, stop) {
    const { addr, code, h } = await reach(t);
    if (!h.ok) return h;
    if (!h.files) return { ok: false, error: 'old' };
    if (h.closed) return { ok: false, error: 'closed' };
    const list = files.map((f) => ({ name: f.rel ? f.rel + '/' + f.name : f.name, size: f.size }));
    const batch = require('crypto').randomBytes(8).toString('hex');
    const session = keep(outgoing, new Session({ id: batch, dir: 'out', peer: h.name, files: list }));
    const said = await share.offer(addr, code, batch, files.map((f) => ({ name: f.name, size: f.size })));
    if (said === 'declined') { session.cancel(); tell(); return { ok: false, error: 'declined' }; }
    const results = await share.sendAll(addr, code, files, { batch, signal: stop.signal, peer: h, onState: (i, patch) => session.set(i, patch) });
    files.forEach((f, i) => history.add({ dir: 'out', peer: h.name, kind: 'file', name: list[i].name, size: f.size, ok: results[i] }));
    remember(h.name, addr, code);
    tell();
    if (stop.signal.aborted) { session.cancel(); return { ok: false, error: 'cancelled' }; }
    const failed = results.some((ok) => !ok);
    return { ok: !failed, error: failed ? 'some' : '', note: h.v < 2 && files.some((f) => f.rel) ? 'flat' : '' };
  }
  startServer();
}

module.exports = { setup };
