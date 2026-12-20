// IDM-এর মতো আলাদা ছোট "নতুন ডাউনলোড" জানালা: ব্রাউজার বা ক্লিপবোর্ড থেকে লিংক এলে পুরো অ্যাপ না খুলে এটাই আসে
const $ = (s) => document.querySelector(s);
const CATS = { compressed: ['zip', 'rar', '7z', 'tar', 'gz', 'bz2', 'xz', 'iso'], document: ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'txt', 'epub', 'csv'],
  program: ['exe', 'msi', 'apk', 'dmg', 'deb', 'bat'], video: ['mp4', 'mkv', 'webm', 'avi', 'mov', 'flv', 'wmv', 'm4v', 'ts'], music: ['mp3', 'm4a', 'wav', 'flac', 'aac', 'ogg', 'opus'], image: ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'svg'] };
const ICON = { video: '▶', program: '▣', music: '♪', compressed: '▤', document: '▤', image: '◧', other: '•' };
const VIDEO_SITES = /(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|tiktok\.com|instagram\.com|twitter\.com|x\.com)\//i;
const urlName = (u) => { try { return decodeURIComponent(new URL(u).pathname.split('/').pop()); } catch (e) { return ''; } };
const extOf = (n) => (/\.([a-z0-9]{1,5})$/i.exec(n || '') || [, ''])[1].toLowerCase();
const catOf = (i) => { if (i.type === 'video' && !extOf(i.filename)) return 'video'; const e = extOf(i.filename || (i.url && urlName(i.url))); for (const k in CATS) if (CATS[k].includes(e)) return k; return 'other'; };
const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
const hms = (s) => { s = Math.round(s); const p = (n) => String(n).padStart(2, '0'); return `${p(Math.floor(s / 3600))}:${p(Math.floor((s % 3600) / 60))}:${p(s % 60)}`; };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

// নতুন টাস্ক
let curDir = '', baseDir = '', dirManual = false, fmtSel = null, probeTimer = null, probeSeq = 0;
const CAT_DIR = { video: 'Video', music: 'Music', document: 'Documents', program: 'Programs', compressed: 'Compressed', image: 'Images', other: 'General' };
const joinDir = (b, n) => b + (b.includes('\\') ? '\\' : '/') + n;
async function showFree() { const f = await dm.freeSpace(curDir); $('#free').textContent = f ? 'খালি: ' + fmt(f) : ''; }
function applyCat() { if (!dirManual) { curDir = joinDir(baseDir, CAT_DIR[$('#cat').value]); $('#dir').value = curDir; showFree(); } }
function setAddIcon(name, video) { const c = catOf({ filename: name, type: video ? 'video' : 'file' }); const e = (extOf(name) || (video ? 'vid' : '?')).toUpperCase(); $('#addIco').className = 'ico big c-' + c; $('#addIco').innerHTML = `${ICON[c]}<span>${esc(e)}</span>`; }
let fromBrowser = null; // ব্রাউজার থেকে এলে referrer/cookie মনে রাখা
async function resetAdd() { fromBrowser = null; const s = await dm.settings(); baseDir = s.defaultDir; dirManual = false; $('#cat').value = 'other'; applyCat(); ['#url', '#fname', '#when', '#aUser', '#aPass'].forEach((k) => ($(k).value = '')); $('#useAuth').checked = false; $('#authRow').hidden = true; $('#dupWarn').hidden = true; $('#toQueue').checked = true; $('#fsize').textContent = ''; $('#isVideo').checked = false; $('#vbox').hidden = true; $('#schedRow').hidden = true; $('#addErr').textContent = ''; fmtSel = null; setAddIcon('', false); if (window.SDMX) SDMX.reset(); }
$('#cancelAdd').onclick = () => window.close();
$('#pick').onclick = async () => { const d = await dm.chooseDir(); if (d) { dirManual = true; curDir = d; $('#dir').value = d; showFree(); } };
$('#cat').onchange = () => { dirManual = false; applyCat(); };
$('#btnLater').onclick = () => { $('#schedRow').hidden = !$('#schedRow').hidden; };
$('#url').oninput = () => { clearTimeout(probeTimer); probeTimer = setTimeout(inspect, 600); };
$('#isVideo').onchange = inspect;
async function inspect() {
  const url = $('#url').value.trim(); if (!/^https?:\/\//i.test(url)) return; const seq = ++probeSeq; $('#addErr').textContent = '';
  $('#dupWarn').hidden = !(await dm.findUrl(url)); if (seq !== probeSeq) return;
  const sx = { dir: () => curDir, close: () => window.close() }; // প্লেলিস্ট (extras.js)
  if (window.SDMX && await SDMX.isPlaylistOnly(url)) { if (seq !== probeSeq) return; $('#isVideo').checked = true; $('#cat').value = 'video'; applyCat(); setAddIcon('x.mp4', true); SDMX.playlist(url, { ...sx, onlyPlaylist: true }); return; }
  const video = $('#isVideo').checked || VIDEO_SITES.test(url);
  if (video) {
    $('#isVideo').checked = true; $('#fsize').textContent = 'যাচাই হচ্ছে…';
    const r = await dm.videoInfo(url); if (seq !== probeSeq) return; $('#fsize').textContent = '';
    if (!r.ok) { $('#addErr').textContent = r.error; $('#vbox').hidden = true; return; }
    const v = r.v; $('#vbox').hidden = false; $('#vtitle').textContent = v.title || ''; $('#vthumb').src = v.thumbnail || ''; $('#vmeta').textContent = [v.uploader, v.duration ? hms(v.duration) : ''].filter(Boolean).join(' • ');
    $('#fname').value = v.title || ''; setAddIcon('x.mp4', true); $('#cat').value = 'video'; applyCat();
    $('#vchips').innerHTML = v.options.map((o, k) => `<div class="chip${k === (v.options.length > 2 ? 1 : 0) ? ' on' : ''}" data-k="${k}"><b>${esc(o.ext)}</b>${esc(o.label)}</div>`).join('');
    const pre = v.options.length > 2 ? 1 : 0; fmtSel = v.options[pre].format; $('#vchips').onclick = (e) => { const c = e.target.closest('.chip'); if (!c) return; document.querySelectorAll('.chip').forEach((x) => x.classList.toggle('on', x === c)); fmtSel = v.options[+c.dataset.k].format; };
    if (window.SDMX) SDMX.videoExtras(v, url, sx);
  } else {
    $('#vbox').hidden = true; $('#fsize').textContent = 'যাচাই হচ্ছে…';
    const r = await dm.probe(url, fromBrowser); if (seq !== probeSeq) return;
    if (!r.ok) { $('#fsize').textContent = ''; $('#addErr').textContent = r.error; return; }
    $('#fsize').textContent = r.v.size ? fmt(r.v.size) : 'সাইজ অজানা'; if (!$('#fname').value) $('#fname').value = r.v.name; setAddIcon($('#fname').value, false); $('#cat').value = catOf({ filename: $('#fname').value, type: 'file' }); applyCat();
  }
}
$('#useAuth').onchange = () => { $('#authRow').hidden = !$('#useAuth').checked; };
$('#fname').oninput = () => setAddIcon($('#fname').value, $('#isVideo').checked);
$('#doAdd').onclick = async () => {
  const url = $('#url').value.trim(); let at = null;
  const later = !$('#schedRow').hidden;
  if (later && $('#when').value) { at = new Date($('#when').value).getTime(); if (isNaN(at)) { $('#addErr').textContent = 'সময় ঠিক নয়'; return; } }
  const video = $('#isVideo').checked, auth = $('#useAuth').checked;
  const r = await dm.add({ url, filename: video ? '' : $('#fname').value.trim(), dir: curDir, video, scheduledAt: at, format: video ? fmtSel : null,
    queue: later && !at && $('#toQueue').checked, user: auth ? $('#aUser').value : '', pass: auth ? $('#aPass').value : '', subs: video && window.SDMX ? SDMX.opts().subs : false,
    referrer: fromBrowser && fromBrowser.referrer, cookie: fromBrowser && fromBrowser.cookie });
  if (!r.ok) { $('#addErr').textContent = r.error; return; }
  if (r.v && r.v.status !== 'scheduled') await dm.popup(r.v.id); // IDM-এর মতো মাঝখানে প্রোগ্রেস জানালা
  window.close();
};

// জানালার উচ্চতা ভেতরের লেখার মাপে
const fit = () => dm.fitAdd(Math.ceil(document.getElementById('panel').getBoundingClientRect().height) + 60);
new ResizeObserver(fit).observe(document.getElementById('panel'));
document.addEventListener('keydown', (e) => { if (e.key === 'Escape') window.close(); });
const T = (x) => (window.I18N ? I18N.t(x) : x);
dm.settings().then((s) => { SDMTheme.apply(s.opt && s.opt.theme); if (window.I18N) I18N.set((s.opt && s.opt.lang) || 'bn'); });
dm.onPrefill(async (v) => {
  await resetAdd(); $('#url').value = v.url || '';
  if (v.referrer !== undefined) fromBrowser = { referrer: v.referrer || '', cookie: v.cookie || '' };
  if (v.filename) $('#fname').value = v.filename; $('#isVideo').checked = !!v.video;
  inspect(); $('#doAdd').focus();
});
dm.onTheme((t) => SDMTheme.apply(t));
dm.onLang((l) => window.I18N && I18N.set(l));
