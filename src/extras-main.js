'use strict';
// নতুন সুবিধার মূল (main process) অংশ: ডেটার হিসাব ও দৈনিক সীমা, নেট ফিরলে নিজে চালু,
// প্লেলিস্ট আর ফোন থেকে লিংক নেওয়া। main.js শুধু setup() ডাকে, যাতে মূল ফাইলে বদল কম থাকে।
const { ipcMain, net, powerMonitor, Notification } = require('electron');
const phone = require('./phone');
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
  let server = null, lastError = '';
  const onLink = ({ url, title, video }) => {
    const isVideo = video || VIDEO_SITES.test(url);
    if (opt.askFirst !== false) { openAddWindow({ url, video: isVideo, filename: isVideo ? '' : '' }); return; }
    manager.add({ url, video: isVideo }).then((v) => { if (v && openPopup) openPopup(v.id); }).catch((err) => openAddWindow({ url, video: isVideo, error: err.message }));
  };
  const stop = () => new Promise((r) => { if (!server) return r(); server.close(() => r()); server = null; });
  const startServer = async () => {
    await stop(); lastError = '';
    if (!opt.phone.enabled) return;
    try { server = await phone.start({ code: () => opt.phone.code, onLink }); } catch (e) { lastError = e.code === 'EADDRINUSE' ? 'পোর্ট ' + phone.PORT + ' অন্য প্রোগ্রাম ব্যবহার করছে' : e.message; server = null; }
  };
  const state = () => ({ enabled: opt.phone.enabled, running: !!server, code: opt.phone.code, addrs: phone.lanAddrs(), port: phone.PORT, pair: phone.pairText(opt.phone.code), error: lastError });
  ipcMain.handle('dm:phone', () => state());
  ipcMain.handle('dm:phoneSet', async (e, on) => { opt.phone.enabled = !!on; saveCfg(); await startServer(); return state(); });
  ipcMain.handle('dm:phoneNewCode', async () => { opt.phone.code = phone.newCode(); saveCfg(); return state(); });
  startServer();
}

module.exports = { setup };
