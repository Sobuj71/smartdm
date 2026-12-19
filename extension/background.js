const API = 'http://127.0.0.1:6800';
const H = { 'Content-Type': 'application/json', 'X-SmartDM': '1' };
const VIDEO_SITES = /^https?:\/\/([^/]*\.)?(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|twitter\.com|x\.com|instagram\.com|tiktok\.com)\//i;
const SKIP_EXT = /\.(html?|php|aspx?)(\?|$)/i;

async function alive() { try { const r = await fetch(API + '/ping', { headers: H }); return r.ok; } catch (e) { return false; } }
async function cookieFor(url) { try { const cs = await chrome.cookies.getAll({ url }); return cs.map((c) => c.name + '=' + c.value).join('; '); } catch (e) { return ''; } }
async function send(payload) {
  if (!payload.cookie) payload.cookie = await cookieFor(payload.url);
  const r = await fetch(API + '/add', { method: 'POST', headers: H, body: JSON.stringify(payload) });
  return r.json();
}
function badge(text, color) { chrome.action.setBadgeText({ text }); chrome.action.setBadgeBackgroundColor({ color }); setTimeout(() => chrome.action.setBadgeText({ text: '' }), 2500); }

chrome.runtime.onInstalled.addListener(() => {
  chrome.storage.local.get({ capture: true }, (v) => chrome.storage.local.set(v));
  chrome.contextMenus.create({ id: 'sdm-link', title: 'SmartDM দিয়ে ডাউনলোড', contexts: ['link', 'video', 'audio'] });
  chrome.contextMenus.create({ id: 'sdm-video', title: 'SmartDM দিয়ে এই পেজের ভিডিও ডাউনলোড', contexts: ['page'] });
});

chrome.contextMenus.onClicked.addListener(async (info, tab) => {
  try {
    const isVideoPage = info.menuItemId === 'sdm-video';
    const url = isVideoPage ? (info.pageUrl || tab.url) : (info.linkUrl || info.srcUrl);
    const r = await send({ url, video: isVideoPage, referrer: info.pageUrl });
    badge(r.ok ? '✔' : '!', r.ok ? '#16a34a' : '#dc2626');
  } catch (e) { badge('!', '#dc2626'); }
});

// ব্রাউজারের ডাউনলোড ধরে SmartDM-এ পাঠানো
chrome.downloads.onCreated.addListener(async (item) => {
  try {
    const { capture } = await chrome.storage.local.get({ capture: true });
    if (!capture || item.byExtensionId) return;
    const url = item.finalUrl || item.url;
    if (!/^https?:/i.test(url) || SKIP_EXT.test(new URL(url).pathname) && !item.filename) return;
    if (!(await alive())) return; // অ্যাপ বন্ধ থাকলে Chrome নিজেই ডাউনলোড করবে
    const name = item.filename ? item.filename.split(/[\\/]/).pop() : '';
    const r = await send({ url, filename: name, referrer: item.referrer });
    if (r.ok) { chrome.downloads.cancel(item.id, () => chrome.downloads.erase({ id: item.id })); badge('✔', '#16a34a'); }
  } catch (e) { /* Chrome-এর ডাউনলোড চলতে দিন */ }
});

chrome.runtime.onMessage.addListener((msg, sender, reply) => {
  (async () => {
    if (msg.type === 'status') return reply({ app: await alive(), videoSite: VIDEO_SITES.test(msg.url || '') });
    if (msg.type === 'video') { const r = await send({ url: msg.url, video: true, referrer: msg.referrer }); return reply(r); }
  })().catch((e) => reply({ ok: false, error: e.message }));
  return true;
});

chrome.runtime.onStartup.addListener(() => { alive(); });
chrome.runtime.onInstalled.addListener(() => { alive(); });
alive();
