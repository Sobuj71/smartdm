'use strict';
// নতুন সুবিধার মূল (main process) অংশ: ডেটার হিসাব ও দৈনিক সীমা, নেট ফিরলে নিজে চালু,
// প্লেলিস্ট আর ফোন থেকে লিংক নেওয়া। main.js শুধু setup() ডাকে, যাতে মূল ফাইলে বদল কম থাকে।
const { ipcMain, net, powerMonitor, Notification, dialog, shell, BrowserWindow } = require('electron');
const phone = require('./phone');
const share = require('./share');
const { createLink } = require('./link');
const { Session } = require('./transfer');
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
  const incoming = [], outgoing = []; // এই চালুর মধ্যে নেওয়া আর পাঠানোর দফা, নতুনটা আগে
  const keep = (list, s) => { list.unshift(s); list.length = Math.min(list.length, 6); return s; };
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
    let at = slots.get(p.path);
    if (!at) {
      let s = p.batch && incoming.find((x) => x.id === p.batch);
      if (!s) { s = keep(incoming, new Session({ id: p.batch || p.path, dir: 'in' })); announce(s.id); } // পুরনো ভার্সনের প্রেরক
      const i = p.index >= 0 && p.index < s.files.length ? p.index : s.add({ name: p.name, size: p.size });
      slots.set(p.path, at = { s, i });
    }
    at.s.set(at.i, { name: p.name, size: p.size, done: p.done, state: p.state, path: p.path });
    if (p.state !== 'running') slots.delete(p.path);
    if (p.state === 'done') closeIfDone(at.s);
  };
  const onFile = (f) => {
    manager.addReceived(f.path, f.size);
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
  const stop = () => new Promise((r) => {
    if (finder) { try { finder.close(); } catch (e) { /* ignore */ } finder = null; }
    if (!server) return r(); server.close(() => r()); server.closeAllConnections(); server = null;
  });
  const startServer = async () => {
    await stop(); lastError = '';
    if (!opt.phone.enabled) { await link.end(); return; }
    try { server = await phone.start({ code: () => opt.phone.code, onLink, saveDir: () => manager.settings.defaultDir, onFile, onProgress, onOffer, open: (ip) => (link.isFrom(ip) ? 'linked' : !recvClosed), onConnect: link.onConnect, onBye: link.onBye }); finder = phone.answerFind(phone.PORT); } catch (e) { lastError = e.code === 'EADDRINUSE' ? 'পোর্ট ' + phone.PORT + ' অন্য প্রোগ্রাম ব্যবহার করছে' : e.message; server = null; }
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
    return sendTo(to.addr, to.code, r.filePaths);
  });
  ipcMain.handle('dm:shareReopen', () => { recvClosed = false; tell(); return state(); });
  ipcMain.handle('dm:phoneSet', async (e, on) => { recvClosed = false; opt.phone.enabled = !!on; saveCfg(); await startServer(); return state(); });
  ipcMain.handle('dm:phoneNewCode', async () => { opt.phone.code = phone.newCode(); saveCfg(); return state(); });
  ipcMain.handle('dm:shareLists', () => ({ incoming: incoming.map((x) => x.view()), outgoing: outgoing.map((x) => x.view()), dir: manager.settings.defaultDir }));
  ipcMain.handle('dm:shareShow', (e, p) => { if (incoming.some((x) => x.files.some((f) => f.path === p && f.state === 'done'))) shell.showItemInFolder(p); });
  ipcMain.handle('dm:shareFind', () => share.find());
  const picked = []; // শুধু ব্যবহারকারী নিজে বেছে দেওয়া ফাইলই পাঠানো যায়
  ipcMain.handle('dm:sharePick', async (e, clear) => {
    if (clear) { picked.length = 0; return []; }
    // শুধু পরীক্ষায় (বানানো অ্যাপে নয়): ফাইল বাছার জানালা ছাড়াই একটা ফাইল
    const testPick = !require('electron').app.isPackaged && process.env.SMARTDM_TEST_PICK;
    const r = testPick ? { filePaths: [testPick] } : await dialog.showOpenDialog({ properties: ['openFile', 'multiSelections'] });
    if (!r.canceled) for (const p of r.filePaths) if (!picked.includes(p)) picked.push(p);
    return picked.map((p) => require('path').basename(p));
  });
  let sending = null; // চলতে থাকা পাঠানোর AbortController
  ipcMain.handle('dm:shareCancel', () => { if (sending) sending.abort(); link.cancel(); });
  ipcMain.handle('dm:shareSend', async (e, addr, code) => {
    if (!picked.length) return { ok: false, error: 'nofile' };
    const r = await sendTo(addr, code, picked.slice());
    if (r.ok) picked.length = 0;
    return r;
  });
  async function sendTo(addr, code, files) {
    if (sending) return { ok: false, error: 'busy' };
    const stop = sending = new AbortController();
    try {
      const h = await share.hello(addr, code);
      if (!h.ok) return h;
      if (!h.files) return { ok: false, error: 'old' };
      if (h.closed) return { ok: false, error: 'closed' };
      const list = files.map((f) => { let size = 0; try { size = require('fs').statSync(f).size; } catch (err) { /* পরে "হয়নি" দেখাবে */ } return { name: require('path').basename(f), size }; });
      const batch = require('crypto').randomBytes(8).toString('hex');
      const session = keep(outgoing, new Session({ id: batch, dir: 'out', peer: h.name, files: list }));
      await share.offer(addr, code, batch, list);
      let failed = 0;
      for (let i = 0; i < files.length; i++) {
        if (stop.signal.aborted) break;
        session.set(i, { state: 'running' });
        const ok = await share.sendFile(addr, code, files[i], (done) => session.set(i, { done }), { batch, index: i, signal: stop.signal });
        session.set(i, { state: ok ? 'done' : 'failed' }); if (!ok) failed++;
      }
      if (stop.signal.aborted) { session.cancel(); return { ok: false, error: 'cancelled' }; }
      // যুক্ত ফোনে সব পৌঁছালে সংযোগ বন্ধ
      if (!failed && link.phone() && link.phone().token === code) { sending = null; await link.finished(false); }
      return { ok: !failed, error: failed ? 'some' : '' };
    } finally { sending = null; }
  }
  startServer();
}

module.exports = { setup };
