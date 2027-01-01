// Chrome Web Store-এর জন্য বানানো কপিতে build/webstore-pack.js এটাকে true করে দেয়।
// এখানে (Load unpacked কপিতে) false থাকে, তাই আগের মতোই সব কাজ করে।
const STORE_BUILD = false;
// Web Store-এর নিয়মে স্টোরের এক্সটেনশন YouTube থেকে কিছু নামায় না
const YT = /^https?:\/\/([^/]*\.)?(youtube\.com|youtu\.be|youtube-nocookie\.com|googlevideo\.com|ytimg\.com)(:\d+)?(\/|$)/i;
const blockedUrl = (u) => STORE_BUILD && YT.test(u || '');
const NO_SITE = 'এই সাইটে SmartDM এক্সটেনশন কাজ করে না';
const NEED_OK = 'আগে খোলা পাতায় SmartDM-কে অনুমতি দিন';
// স্টোরের কপিতে ব্যবহারকারী "রাজি আছি" না চাপা পর্যন্ত কোনো তথ্য SmartDM অ্যাপে যায় না
let consent = !STORE_BUILD;
if (STORE_BUILD) chrome.storage.local.get({ consent: false }, (v) => { consent = !!v.consent; });
if (STORE_BUILD) chrome.storage.onChanged.addListener((c, area) => { if (area === 'local' && c.consent) consent = !!c.consent.newValue; });
async function hasConsent() { if (!STORE_BUILD) return true; const v = await chrome.storage.local.get({ consent: false }); consent = !!v.consent; return consent; }
function askConsent() { chrome.tabs.create({ url: chrome.runtime.getURL('consent.html') }); }
if (STORE_BUILD) chrome.runtime.onInstalled.addListener((d) => { if (d && d.reason === 'install') askConsent(); });

// বাদ রাখা সাইট: সেখানকার ডাউনলোড SmartDM ধরে না, ব্রাউজারই নামায় (ডান-ক্লিক বা বোতাম চাপলে SmartDM-ই)
const hostOf = (u) => { try { const x = new URL(u); return /^https?:$/.test(x.protocol) ? x.hostname.toLowerCase().replace(/^www\./, '').replace(/\.$/, '') : ''; } catch (e) { return ''; } };
function onSkipList(urls, list) {
  return urls.map(hostOf).filter(Boolean).some((h) => (list || []).some((s) => s && (h === s || h.endsWith('.' + s))));
}
async function skipped(item) {
  const { skipSites = [] } = await chrome.storage.local.get({ skipSites: [] });
  if (!skipSites.length) return false;
  const urls = [item.url, item.finalUrl, item.referrer];
  // কিছু সাইট referrer পাঠায় না; তখন সামনের ট্যাবটা দেখা
  if (!item.referrer) { try { const [t] = await chrome.tabs.query({ active: true, lastFocusedWindow: true }); if (t && t.url) urls.push(t.url); } catch (e) { /* ignore */ } }
  return onSkipList(urls, skipSites);
}

const API = 'http://127.0.0.1:6800';
// ব্রাউজারের আসল User-Agent অ্যাপকে জানানো: লগইন/Cloudflare-এর কুকি এই UA-র সাথে বাঁধা থাকে
const H = { 'Content-Type': 'application/json', 'X-SmartDM': '1', 'X-SmartDM-Ver': chrome.runtime.getManifest().version, ...(typeof navigator !== 'undefined' && navigator.userAgent ? { 'X-SmartDM-UA': navigator.userAgent } : {}) };
const VIDEO_SITES = /^https?:\/\/([^/]*\.)?(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|twitter\.com|x\.com|instagram\.com|tiktok\.com)\//i;
const SKIP_EXT = /\.(html?|php|aspx?)(\?|$)/i;

async function alive() { try { const r = await fetch(API + '/ping?v=' + chrome.runtime.getManifest().version, { headers: H }); if (r.ok) selfReload(r); return r.ok; } catch (e) { return false; } }
// অ্যাপ আপডেট হলে "Load unpacked" ফোল্ডারে নতুন ফাইল বসে, কিন্তু Chrome পুরনোটাই চালাতে থাকে। তাই একবার নিজে Reload।
// একই ভার্সনের জন্য দ্বিতীয়বার নয় (অন্য ফোল্ডার থেকে বসানো থাকলে বারবার Reload হতো)। স্টোর থেকে বসানোটা স্টোরই আপডেট করে।
function newerVer(a, b) { const x = String(a || '').split('.').map(Number), y = String(b || '').split('.').map(Number); for (let k = 0; k < 3; k++) { if ((x[k] || 0) !== (y[k] || 0)) return (x[k] || 0) > (y[k] || 0); } return false; }
async function selfReload(r) {
  if (STORE_BUILD) return;
  try {
    const { ext } = await r.clone().json();
    if (!ext || !newerVer(ext, chrome.runtime.getManifest().version)) return;
    const { reloadedFor } = await chrome.storage.local.get({ reloadedFor: '' });
    if (reloadedFor === ext) return;
    await chrome.storage.local.set({ reloadedFor: ext });
    chrome.runtime.reload();
  } catch (e) { /* পুরনো অ্যাপ ভার্সন পাঠায় না */ }
}
async function cookieFor(url) { try { const cs = await chrome.cookies.getAll({ url }); return cs.map((c) => c.name + '=' + c.value).join('; '); } catch (e) { return ''; } }
async function send(payload) {
  if (blockedUrl(payload.url)) return { ok: false, error: NO_SITE };
  if (!(await hasConsent())) { askConsent(); return { ok: false, error: NEED_OK }; }
  if (!payload.cookie) payload.cookie = await cookieFor(payload.url);
  const r = await fetch(API + '/add', { method: 'POST', headers: H, body: JSON.stringify(payload) });
  return r.json();
}
// ব্রাউজারের ডাউনলোড বাতিলের আগে অ্যাপকে দিয়ে লিংকটা যাচাই: অ্যাপ নামাতে না পারলে Chrome-ই নামাবে, ফাইল হারাবে না।
// পুরনো অ্যাপে /check নেই (404): তখন আগের মতো অ্যাপেই পাঠানো হয়।
async function canTake(payload) {
  try {
    const ctl = new AbortController(); const t = setTimeout(() => ctl.abort(), 20000);
    const r = await fetch(API + '/check', { method: 'POST', headers: H, body: JSON.stringify(payload), signal: ctl.signal });
    clearTimeout(t);
    if (r.status === 404) return true;
    const j = await r.json();
    return !!(j && j.ok);
  } catch (e) { return true; } // যাচাই সময়মতো না এলে আগের মতো
}
function badge(text, color) { chrome.action.setBadgeText({ text }); chrome.action.setBadgeBackgroundColor({ color }); setTimeout(() => chrome.action.setBadgeText({ text: '' }), 2500); }

chrome.runtime.onInstalled.addListener(() => {
  chrome.storage.local.get({ capture: true }, (v) => chrome.storage.local.set(v));
  chrome.contextMenus.create({ id: 'sdm-link', title: 'SmartDM দিয়ে ডাউনলোড', contexts: ['link', 'video', 'audio'] });
  chrome.contextMenus.create({ id: 'sdm-video', title: 'SmartDM দিয়ে এই পেজের ভিডিও ডাউনলোড', contexts: ['page'] });
  chrome.contextMenus.create({ id: 'sdm-all', title: 'SmartDM দিয়ে এই পেজের সব লিংক নামান', contexts: ['page'] });
});

async function sendAll(tabId, referrer) {
  if (blockedUrl(referrer)) return { ok: false, error: NO_SITE };
  if (!(await hasConsent())) { askConsent(); return { ok: false, error: NEED_OK }; }
  const links = ((await chrome.tabs.sendMessage(tabId, { type: 'links' })) || []).filter((l) => !blockedUrl(l.url));
  if (!links || !links.length) return { ok: false, error: 'এই পেজে কোনো লিংক পাওয়া যায়নি' };
  const r = await fetch(API + '/batch', { method: 'POST', headers: H, body: JSON.stringify({ links, referrer, cookie: await cookieFor(referrer) }) });
  return r.json();
}

chrome.contextMenus.onClicked.addListener(async (info, tab) => {
  try {
    if (info.menuItemId === 'sdm-all') { const r = await sendAll(tab.id, info.pageUrl || tab.url); return badge(r.ok ? '✔' : '!', r.ok ? '#16a34a' : '#dc2626'); }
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
    if (!capture || item.byExtensionId || !(await hasConsent())) return;
    // Chrome চালুর সময় পুরনো (আগে শেষ বা বাতিল হওয়া) ডাউনলোডের জন্যও এই ঘটনা আসে; শুধু এইমাত্র শুরু হওয়াগুলো ধরা
    if (item.state && item.state !== 'in_progress') return;
    if (item.startTime && Date.now() - Date.parse(item.startTime) > 30000) return;
    const url = item.finalUrl || item.url;
    if (blockedUrl(url) || blockedUrl(item.referrer)) return; // Chrome নিজেই নামাবে
    if (await skipped(item)) return; // বাদ রাখা সাইট
    if (!/^https?:/i.test(url) || SKIP_EXT.test(new URL(url).pathname) && !item.filename) return;
    if (!(await alive())) return; // অ্যাপ বন্ধ থাকলে Chrome নিজেই ডাউনলোড করবে
    const name = item.filename ? item.filename.split(/[\\/]/).pop() : '';
    const cookie = await cookieFor(url);
    if (!(await canTake({ url, filename: name, referrer: item.referrer, cookie, mime: item.mime || '' }))) { badge('!', '#f59e0b'); return; } // Chrome নিজেই নামাক
    const r = await send({ url, filename: name, referrer: item.referrer, cookie });
    if (r.ok) { chrome.downloads.cancel(item.id, () => chrome.downloads.erase({ id: item.id })); badge('✔', '#16a34a'); }
  } catch (e) { /* Chrome-এর ডাউনলোড চলতে দিন */ }
});

chrome.runtime.onMessage.addListener((msg, sender, reply) => {
  (async () => {
    if (msg.type === 'status') return reply({ app: await alive(), videoSite: VIDEO_SITES.test(msg.url || '') && !blockedUrl(msg.url), blocked: blockedUrl(msg.url), consent: await hasConsent() });
    if (msg.type === 'consent') { askConsent(); return reply({ ok: true }); }
    if (msg.type === 'video') { const r = await send({ url: msg.url, video: true, referrer: msg.referrer }); return reply(r); }
    if (msg.type === 'pair') { // শব্দহীন ভিডিও আর আলাদা অডিও: দুটোই নামিয়ে অ্যাপ জুড়ে দেয়
      const a = await send({ url: msg.video, referrer: msg.referrer, pair: true }); const b = await send({ url: msg.audio, referrer: msg.referrer, pair: true });
      return reply({ ok: !!(a && a.ok && b && b.ok) });
    }
    if (msg.type === 'file') { const r = await send({ url: msg.url, filename: msg.filename || '', referrer: msg.referrer }); return reply(r); }
    if (msg.type === 'all') return reply(await sendAll(msg.tabId, msg.referrer));
    if (msg.type === 'media') { const tabId = msg.tabId || (sender.tab && sender.tab.id); return reply(await mediaOf(tabId)); }
  })().catch((e) => reply({ ok: false, error: e.message }));
  return true;
});

chrome.runtime.onStartup.addListener(() => { alive(); });
chrome.runtime.onInstalled.addListener(() => { alive(); });
alive();

// ===== পেজে চলা ভিডিও/অডিও ধরা (IDM-এর "Download this video" প্যানেলের মতো) =====
const MEDIA_CT = /^(video\/|audio\/|application\/(vnd\.apple\.mpegurl|x-mpegurl|dash\+xml))/i;
const MEDIA_EXT = /\.(m3u8|mpd|mp4|webm|mkv|mov|flv|m4v|mp3|m4a|aac|ogg|opus|wav)(\?|$)/i;
const SKIP_HOST = /(googlevideo\.com|youtube\.com|ytimg\.com|fbcdn\.net|doubleclick\.net|googlesyndication\.com)$/i;
async function mediaOf(tabId) { const k = 'm' + tabId; const v = await chrome.storage.session.get(k); return v[k] || []; }
async function saveMedia(tabId, list) { await chrome.storage.session.set({ ['m' + tabId]: list }); }
chrome.webRequest.onHeadersReceived.addListener((d) => {
  if (d.tabId < 0 || d.statusCode >= 400 || !/^https?:/i.test(d.url)) return;
  if (!consent || blockedUrl(d.url) || blockedUrl(d.initiator)) return;
  let host = ''; try { host = new URL(d.url).hostname; } catch (e) { return; }
  if (SKIP_HOST.test(host)) return;
  const hv = (n) => ((d.responseHeaders || []).find((h) => h.name.toLowerCase() === n) || {}).value || '';
  const ct = hv('content-type'), cr = /\/(\d+)$/.exec(hv('content-range'));
  const size = cr ? +cr[1] : +hv('content-length') || 0;
  const path = (() => { try { return new URL(d.url).pathname; } catch (e) { return ''; } })();
  const isList = /mpegurl|dash\+xml/i.test(ct) || /\.(m3u8|mpd)$/i.test(path);
  if (!isList && !MEDIA_CT.test(ct) && !MEDIA_EXT.test(path)) return;
  if (/\.(ts|m4s)$/i.test(path) || (!isList && size && size < 300 * 1024)) return; // ছোট টুকরা বাদ
  (async () => {
    const list = await mediaOf(d.tabId);
    const key = d.url.split('?')[0];
    if (list.some((x) => x.url.split('?')[0] === key)) return;
    list.unshift({ url: d.url, size, kind: isList ? 'stream' : (/^audio\//i.test(ct) || /\.(mp3|m4a|aac|ogg|opus|wav)/i.test(path) ? 'audio' : 'video'), name: decodeURIComponent(path.split('/').pop() || 'media') });
    await saveMedia(d.tabId, list.slice(0, 20));
    chrome.action.setBadgeText({ tabId: d.tabId, text: String(Math.min(list.length, 99)) }); chrome.action.setBadgeBackgroundColor({ tabId: d.tabId, color: '#1a56db' });
    chrome.tabs.sendMessage(d.tabId, { type: 'mediaFound', count: list.length }).catch(() => {});
  })();
}, { urls: ['<all_urls>'], types: ['media', 'xmlhttprequest', 'other'] }, ['responseHeaders']);
// পেজ বদলালে পুরনো তালিকা মুছে ফেলা
chrome.tabs.onUpdated.addListener((tabId, info) => { if (info.status === 'loading' && info.url) { saveMedia(tabId, []); chrome.action.setBadgeText({ tabId, text: '' }); } });
chrome.tabs.onRemoved.addListener((tabId) => chrome.storage.session.remove('m' + tabId));
