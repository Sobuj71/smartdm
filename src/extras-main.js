'use strict';
// নতুন সুবিধার মূল (main process) অংশ: ডেটার হিসাব ও দৈনিক সীমা, নেট ফিরলে নিজে চালু,
// প্লেলিস্ট আর ফোন থেকে লিংক নেওয়া। main.js শুধু setup() ডাকে, যাতে মূল ফাইলে বদল কম থাকে।
const { ipcMain, net, powerMonitor, Notification, dialog, shell } = require('electron');
const phone = require('./phone');
const share = require('./share');
const I18N = require('./i18n');
const { playlistOnly, isPlaylistUrl } = require('./engine');

const VIDEO_SITES = /(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|tiktok\.com|instagram\.com|twitter\.com|x\.com)\//i;

function setup({ manager, opt, saveCfg, openAddWindow, openPopup, icon }) {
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
  const incoming = [], outgoing = []; // এই চালুর মধ্যে নেওয়া আর পাঠানো ফাইল
  const onProgress = (p) => {
    let t = incoming.find((x) => x.path === p.path && x.state === 'running');
    if (!t) { incoming.unshift(t = {}); incoming.length = Math.min(incoming.length, 100); }
    Object.assign(t, p);
  };
  const onFile = (f) => {
    manager.addReceived(f.path, f.size);
    if (opt.notify !== false && Notification.isSupported()) {
      const n = new Notification({ title: opt.lang === 'en' ? 'File received' : 'ফাইল এসেছে', body: f.name, icon });
      n.on('click', () => shell.showItemInFolder(f.path)); n.show();
    }
  };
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
    if (!opt.phone.enabled) return;
    try { server = await phone.start({ code: () => opt.phone.code, onLink, saveDir: () => manager.settings.defaultDir, onFile, onProgress }); finder = phone.answerFind(phone.PORT); } catch (e) { lastError = e.code === 'EADDRINUSE' ? 'পোর্ট ' + phone.PORT + ' অন্য প্রোগ্রাম ব্যবহার করছে' : e.message; server = null; }
  };
  const state = () => ({ enabled: opt.phone.enabled, running: !!server, code: opt.phone.code, addrs: phone.lanAddrs(), port: phone.PORT, pair: phone.pairText(opt.phone.code), error: lastError });
  ipcMain.handle('dm:phone', () => state());
  ipcMain.handle('dm:phoneSet', async (e, on) => { opt.phone.enabled = !!on; saveCfg(); await startServer(); return state(); });
  ipcMain.handle('dm:phoneNewCode', async () => { opt.phone.code = phone.newCode(); saveCfg(); return state(); });
  ipcMain.handle('dm:shareLists', () => ({ incoming, outgoing, dir: manager.settings.defaultDir }));
  ipcMain.handle('dm:shareShow', (e, p) => { if (incoming.some((x) => x.path === p && x.state === 'done')) shell.showItemInFolder(p); });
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
  let sending = false;
  ipcMain.handle('dm:shareSend', async (e, addr, code) => {
    if (sending) return { ok: false, error: 'busy' };
    if (!picked.length) return { ok: false, error: 'nofile' };
    sending = true;
    try {
      const h = await share.hello(addr, code);
      if (!h.ok) return h;
      if (!h.files) return { ok: false, error: 'old' };
      outgoing.length = 0;
      const files = picked.slice();
      for (const f of files) outgoing.push({ name: require('path').basename(f), done: 0, size: 0, state: 'waiting' });
      let failed = 0;
      for (let i = 0; i < files.length; i++) {
        const t = outgoing[i]; t.state = 'running';
        const ok = await share.sendFile(addr, code, files[i], (done, size) => { t.done = done; t.size = size; });
        t.state = ok ? 'done' : 'failed'; if (!ok) failed++;
      }
      if (!failed) picked.length = 0;
      return { ok: !failed, error: failed ? 'some' : '' };
    } finally { sending = false; }
  });
  startServer();
}

module.exports = { setup };
