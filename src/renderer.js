const $ = (s) => document.querySelector(s);
const items = new Map();
let filter = 'all', selected = null, query = '';
const picked = new Set(); // একসাথে বাছা সারি (selected = সবশেষে চাপা সারি)
let shown = []; // এখন পর্দায় যে ক্রমে আছে
let sortBy = localStorage.getItem('sort') || 'date-desc';
const ST = { queued: 'অপেক্ষায়', downloading: 'চলছে', paused: 'বিরতি', done: 'সম্পন্ন', error: 'ত্রুটি', scheduled: 'শিডিউল', waiting: 'অপেক্ষা' };
const CATS = { compressed: ['zip', 'rar', '7z', 'tar', 'gz', 'bz2', 'xz', 'iso'], document: ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'txt', 'epub', 'csv'],
  program: ['exe', 'msi', 'apk', 'dmg', 'deb', 'bat'], video: ['mp4', 'mkv', 'webm', 'avi', 'mov', 'flv', 'wmv', 'm4v', 'ts'], music: ['mp3', 'm4a', 'wav', 'flac', 'aac', 'ogg', 'opus'], image: ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'svg'] };
const CAT_LABEL = { compressed: ['🗜', 'কমপ্রেসড'], document: ['📄', 'ডকুমেন্ট'], program: ['⚙', 'প্রোগ্রাম'], video: ['🎬', 'ভিডিও'], music: ['🎵', 'মিউজিক'], image: ['🖼', 'ছবি'] };
const ICON = { video: '▶', program: '▣', music: '♪', compressed: '▤', document: '▤', image: '◧', other: '•' };
const VIDEO_SITES = /(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|tiktok\.com|instagram\.com|twitter\.com|x\.com|bilibili\.com|b23\.tv)\//i;

const urlName = (u) => { try { return decodeURIComponent(new URL(u).pathname.split('/').pop()); } catch (e) { return ''; } };
const extOf = (n) => (/\.([a-z0-9]{1,5})$/i.exec(n || '') || [, ''])[1].toLowerCase();
const catOf = (i) => { if ((i.type === 'video' || i.type === 'live') && !extOf(i.filename)) return 'video'; const e = extOf(i.filename || (i.url && urlName(i.url))); for (const k in CATS) if (CATS[k].includes(e)) return k; return 'other'; };
const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
const hms = (s) => { s = Math.round(s); const p = (n) => String(n).padStart(2, '0'); return `${p(Math.floor(s / 3600))}:${p(Math.floor((s % 3600) / 60))}:${p(s % 60)}`; };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
let userCats = [];
// তালিকায় ক্যাটাগরি: নিজের বানানোটা থাকলে সেটা, না থাকলে ফাইলের ধরন
const groupOf = (i) => (i.category && userCats.some((c) => c.name === i.category) ? 'u:' + i.category : catOf(i));
const icoHtml = (i, big) => { const c = catOf(i); const e = (extOf(i.filename) || (i.type === 'video' ? 'vid' : '?')).toUpperCase(); return `<div class="ico c-${c}${big ? ' big' : ''}">${ICON[c]}<span>${esc(e)}</span></div>`; };

const T = (x) => (window.I18N ? I18N.t(x) : x);
const SVG = (d) => `<svg class="i" viewBox="0 0 24 24" aria-hidden="true">${d}</svg>`;
const NI = { all: '<path d="M3 6h6l2 2h10v11H3z"/>', video: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M10 9l5 3-5 3z"/>', compressed: '<rect x="5" y="3" width="14" height="18" rx="2"/><path d="M12 3v8M10 7h4"/>',
  program: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M3 9h18"/>', document: '<path d="M6 3h8l4 4v14H6z"/><path d="M9 13h6M9 17h6"/>', music: '<circle cx="8" cy="17" r="3"/><path d="M11 17V5l9-2v12"/>',
  image: '<rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="10" r="2"/><path d="M21 17l-6-6-9 8"/>', other: '<circle cx="12" cy="12" r="8"/>',
  queue: '<path d="M12 3l9 5-9 5-9-5z"/><path d="M3 13l9 5 9-5"/>', active: '<path d="M12 4v13M6 11l6 6 6-6"/>', done: '<path d="M5 12l5 5 9-10"/>', other2: '<path d="M8 5v14M16 5v14"/>', scheduled: '<circle cx="12" cy="12" r="8"/><path d="M12 8v4l3 2"/>' };
const FILTERS = [['all', 'all', 'সব ডাউনলোড', () => true], ['active', 'active', 'চলছে', (i) => ['downloading', 'queued', 'waiting'].includes(i.status)],
  ['done', 'done', 'সম্পন্ন', (i) => i.status === 'done'], ['other', 'other2', 'বিরতি / ত্রুটি', (i) => ['paused', 'error'].includes(i.status)],
  ['scheduled', 'scheduled', 'শিডিউল', (i) => i.status === 'scheduled' && !i.inQueue], ['queue', 'queue', 'মূল কিউ', (i) => i.inQueue && i.status !== 'done']];
const fnOf = (k) => (FILTERS.find((f) => f[0] === k) || [])[3] || ((i) => groupOf(i) === k);

function renderSide() {
  const all = [...items.values()];
  const row = (k, ic, lb, cls = '') => { const n = all.filter(fnOf(k)).length; return `<div class="nav${cls}${filter === k ? ' on' : ''}" data-f="${k}">${SVG(NI[ic] || NI.other)}<span>${lb}</span><span class="n${n ? '' : ' z'}">${n}</span></div>`; };
  const cats = [['video', 'ভিডিও'], ['compressed', 'কমপ্রেসড'], ['program', 'প্রোগ্রাম'], ['document', 'ডকুমেন্ট'], ['music', 'মিউজিক'], ['image', 'ছবি'], ['other', 'অন্যান্য'], ...userCats.map((c) => ['u:' + c.name, esc(c.name)])];
  const catRow = ([k, lb]) => { const n = all.filter((i) => groupOf(i) === k).length; return `<div class="nav${filter === 'c:' + k ? ' on' : ''}" data-f="c:${esc(k)}">${SVG(NI[k] || NI.other)}<span>${lb}</span><span class="n${n ? '' : ' z'}">${n}</span></div>`; };
  $('#navs').innerHTML = '<div class="sec">ক্যাটাগরি</div>' + row('all', 'all', 'সব ডাউনলোড') + cats.map(catRow).join('')
    + '<div class="sec">কিউ</div>' + row('queue', 'queue', 'মূল কিউ')
    + '<div class="sec">অবস্থা</div>' + FILTERS.slice(1, 5).map((f) => row(f[0], f[1], f[2])).join('');
}
const fOf = (k) => (k.startsWith('c:') ? (i) => groupOf(i) === k.slice(2) : fnOf(k));
const CATNAME = { video: 'ভিডিও', compressed: 'কমপ্রেসড', program: 'প্রোগ্রাম', document: 'ডকুমেন্ট', music: 'মিউজিক', image: 'ছবি', other: 'অন্যান্য' };
const SCAN = { scanning: ['', 'স্ক্যান হচ্ছে…'], clean: ['ok', 'ভাইরাসমুক্ত'], threat: ['bad', 'ভাইরাস!'], error: ['bad', 'স্ক্যান হয়নি'], done: ['', 'স্ক্যান হয়েছে'] };
const UNZIP = { busy: ['', 'ZIP খোলা হচ্ছে…'], done: ['ok', 'ZIP খোলা হয়েছে'], fail: ['bad', 'ZIP খোলা যায়নি'] };
// ২৪টা ঘরে ভাগ করা অগ্রগতি: প্রতিটা ঘর কতটুকু নেমেছে (কানেকশনের অংশ থেকে)
function cellsHtml(i) {
  const N = 24, fill = new Array(N).fill(0);
  if (i.segs && i.segs.length) {
    for (const [a, w, d] of i.segs) { const s0 = a, s1 = a + w * d; for (let k = 0; k < N; k++) { const c0 = k / N, c1 = (k + 1) / N; const ov = Math.max(0, Math.min(c1, s1) - Math.max(c0, s0)); fill[k] += ov * N; } }
  } else { const p = i.percent / 100 * N; for (let k = 0; k < N; k++) fill[k] = Math.max(0, Math.min(1, p - k)); }
  return '<div class="cells">' + fill.map((f) => `<i><b style="width:${Math.min(100, f * 100).toFixed(0)}%"></b></i>`).join('') + '</div>';
}
function rowBtns(i) {
  const run = ['downloading', 'queued', 'waiting'].includes(i.status);
  const b = (a, t, d) => `<button type="button" data-r="${a}" title="${t}" aria-label="${t}">${SVG(d)}</button>`;
  const main = i.status === 'done' ? '' : run ? b('pause', i.type === 'live' ? 'রেকর্ড থামান' : 'বিরতি', '<path d="M8 5v14M16 5v14"/>') : b('resume', 'আবার চালু', '<path d="M7 5l12 7-12 7z"/>');
  return `<span class="ract">${main}${b('del', 'মুছুন', '<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/>')}</span>`;
}
function row(i) {
  const c = catOf(i), ext = (extOf(i.filename || urlName(i.url)) || (i.type === 'video' ? 'vid' : '')).toUpperCase().slice(0, 4);
  const name = i.filename || (i.type !== 'video' && urlName(i.url)) || '(নাম নির্ধারণ হচ্ছে…)';
  const live = ['downloading', 'queued'].includes(i.status);
  let st = ST[i.status], sub = '';
  if (i.status === 'downloading') sub = i.type === 'live' ? `রেকর্ড হচ্ছে ${hms(i.secs)}` : i.type === 'torrent' ? (i.speed ? `টরেন্ট • ${i.conns} কানেকশন • ${i.seeds} সিডার` : 'পিয়ার খোঁজা হচ্ছে…') : i.conns > 1 ? `${i.conns} কানেকশন` : (i.type === 'video' ? 'ভিডিও' : '');
  if (i.status === 'scheduled') { st = i.inQueue ? 'কিউতে' : 'শিডিউল'; sub = i.scheduledAt ? new Date(i.scheduledAt).toLocaleString(curLang === 'en' ? 'en-US' : 'bn-BD-u-nu-latn') : ''; }
  if (i.status === 'error' || i.status === 'waiting') sub = i.error || ''; // নেটের বা ডেটা সীমার অপেক্ষার কারণ
  const prog = i.status === 'downloading' ? cellsHtml(i) : `<div class="pbar"><i style="width:${i.percent.toFixed(1)}%"></i></div>`;
  const psub = i.status === 'done' ? '100%' : `${i.percent.toFixed(1)}%${i.status === 'downloading' && i.conns > 1 ? ' • ' + i.conns + ' কানেকশন' : ''}${i.status === 'paused' ? ' • বিরতি' : ''}${i.status === 'scheduled' && i.inQueue ? ' • কিউতে' : ''}`;
  const tag = (i.scan && SCAN[i.scan] ? `<span class="tag ${SCAN[i.scan][0]}">${SCAN[i.scan][1]}</span>` : '')
    + (i.unzip && UNZIP[i.unzip.state] ? `<span class="tag ${UNZIP[i.unzip.state][0]}" title="${esc(i.unzip.error || i.unzip.dir || '')}">${UNZIP[i.unzip.state][1]}</span>` : '')
    + (i.check ? `<span class="tag ${i.check.ok ? 'ok' : 'bad'}">${i.check.ok ? 'হ্যাশ মিলেছে' : 'হ্যাশ মেলেনি'}</span>` : '');
  return `<tr class="row st-${i.status}${picked.has(i.id) ? ' sel' : ''}" data-id="${i.id}"${i.status === 'done' ? ' draggable="true"' : ''}>
  <td><div class="fname"><input type="checkbox" class="pick" aria-label="বাছুন"${picked.has(i.id) ? ' checked' : ''}>${(window.SDMX && SDMX.icon(i, render)) || `<div class="ft c-${c}">${esc(ext)}</div>`}<div class="nmbox"><span class="nm" title="${esc(i.note ? name + ' — ' + i.note : name)}">${esc(name)}${i.note ? `<small class="note">${esc(i.note)}</small>` : ''}</span>${tag ? `<div class="tags">${tag}</div>` : ''}</div>${rowBtns(i)}</div></td>
  <td>${i.size ? fmt(i.size) : '—'}</td>
  <td${i.status === 'error' ? ' class="bad"' : ''}><div class="st2"><span>${st}</span>${sub ? `<small title="${esc(sub)}">${esc(sub)}</small>` : ''}</div></td>
  <td>${prog}<div class="psub">${psub}</div></td>
  <td>${i.status === 'downloading' ? fmt(i.speed) + '/s' : i.status === 'done' ? 'শেষ' : '—'}</td>
  <td>${i.status === 'downloading' && i.eta ? hms(i.eta) : '—'}</td>
  <td>${i.category && userCats.some((u) => u.name === i.category) ? esc(i.category) : CATNAME[c]}</td>
  <td>${i.inQueue ? 'মূল কিউ' : '—'}</td></tr>`;
}
let raf = false;
function render() {
  if (raf) return; raf = true;
  requestAnimationFrame(() => {
    raf = false; renderSide();
    const q = query.toLowerCase();
    const list = sortList([...items.values()].filter(fOf(filter)).filter((i) => !q || ((i.filename || '') + ' ' + i.url + ' ' + (i.note || '')).toLowerCase().includes(q)));
    shown = list.map((i) => i.id);
    // পর্দায় নেই এমন কিছু বাছা থাকে না, যাতে না-দেখা ফাইল মুছে না যায়
    for (const id of picked) if (!shown.includes(id)) picked.delete(id);
    if (selected && !shown.includes(selected)) selected = null;
    $('#list').innerHTML = list.map(row).join(''); $('#empty').hidden = list.length > 0;
    listBar();
    stats();
  });
}
$('#navs').onclick = (e) => { const n = e.target.closest('.nav'); if (n) { filter = n.dataset.f; render(); } };
$('#q').oninput = (e) => { query = e.target.value; render(); };
// ===== সাজানো =====
const shownName = (i) => i.filename || urlName(i.url) || i.url || '';
function sortList(list) {
  const [key, dir] = sortBy.split('-'), s = dir === 'asc' ? 1 : -1;
  return list.sort((a, b) => {
    if (key === 'name') return s * shownName(a).localeCompare(shownName(b), ['bn', 'en'], { numeric: true, sensitivity: 'base' }) || b.createdAt - a.createdAt;
    if (key === 'size') { if (!a.size !== !b.size) return a.size ? -1 : 1; return s * ((a.size || 0) - (b.size || 0)) || b.createdAt - a.createdAt; } // অজানা সাইজ সবসময় শেষে
    return s * (a.createdAt - b.createdAt);
  });
}
function setSort(v) {
  sortBy = v; localStorage.setItem('sort', v); $('#sortBy').value = v;
  document.querySelectorAll('.grid th.sortable').forEach((th) => { const on = v.startsWith(th.dataset.sort + '-'); th.querySelector('.arrow').textContent = on ? (v.endsWith('asc') ? ' ▲' : ' ▼') : ''; });
  render();
}
$('#sortBy').onchange = (e) => setSort(e.target.value);
document.querySelectorAll('.grid th.sortable').forEach((th) => (th.onclick = (e) => {
  if (e.target.id === 'pickAll') return;
  const k = th.dataset.sort, first = k === 'name' ? 'asc' : 'desc';
  setSort(k + '-' + (sortBy === k + '-' + first ? (first === 'asc' ? 'desc' : 'asc') : first));
}));

// ===== একসাথে বাছা =====
const doneShown = () => shown.filter((id) => items.get(id) && items.get(id).status === 'done');
function listBar() {
  $('#selbar').hidden = picked.size === 0; $('#selCount').textContent = `${picked.size}টা বাছা`;
  $('#btnClearDone').disabled = doneShown().length === 0;
  $('#pickAll').checked = shown.length > 0 && picked.size === shown.length;
  $('#pickAll').indeterminate = picked.size > 0 && picked.size < shown.length;
}
function pick(id, { toggle, range }) {
  const a = shown.indexOf(selected), b = shown.indexOf(id);
  if (range && a >= 0 && b >= 0) { if (!toggle) picked.clear(); for (let k = Math.min(a, b); k <= Math.max(a, b); k++) picked.add(shown[k]); }
  else if (toggle) { if (picked.has(id)) picked.delete(id); else picked.add(id); selected = id; }
  else { picked.clear(); picked.add(id); selected = id; }
  render();
}
function pickNone() { picked.clear(); selected = null; render(); }
function pickAll() { shown.forEach((id) => picked.add(id)); render(); }
$('#pickAll').onclick = (e) => (e.target.checked ? pickAll() : pickNone());
$('#selNone').onclick = pickNone;
$('#selDel').onclick = () => removePicked();
// যা বাছা আছে সেগুলো; কিছু বাছা না থাকলে সব
const targets = (pred) => (picked.size ? [...picked].map((id) => items.get(id)).filter(Boolean) : [...items.values()]).filter(pred);
const removePicked = () => (picked.size > 1 ? askDeleteMany([...picked]) : picked.size ? askDelete([...picked][0]) : undefined);

// একসাথে কয়েকটা সরানো। আগে যেগুলো চলছে না সেগুলো, যাতে মোছার মাঝে অপেক্ষার কোনোটা চালু না হয়ে যায়
async function removeMany(ids, del) {
  const running = (id) => (items.get(id) && items.get(id).status === 'downloading' ? 1 : 0);
  let failed = 0;
  for (const id of [...ids].sort((a, b) => running(a) - running(b))) {
    const r = await dm.remove(id, del);
    if (r && !r.ok) failed++; else picked.delete(id);
  }
  render();
  if (failed) alert(T(`${failed}টা ফাইল মোছা গেল না। অন্য কোনো প্রোগ্রামে খোলা থাকলে বন্ধ করে আবার চেষ্টা করুন।`));
}
async function askDeleteMany(ids) {
  const list = ids.map((id) => items.get(id)).filter(Boolean); if (!list.length) return;
  if (!confirm(T(`${list.length}টা ডাউনলোড তালিকা থেকে সরাবেন?`))) return;
  const del = confirm(T('ফাইলগুলোও কম্পিউটার থেকে মুছে ফেলবেন? OK: শেষ হওয়া ফাইল Recycle Bin-এ যাবে; অসম্পূর্ণ, টরেন্ট ও FTP ফাইল স্থায়ীভাবে মুছে যাবে। Cancel: ফাইল থাকবে।'));
  await removeMany(list.map((i) => i.id), del);
}
$('#btnClearDone').onclick = async () => {
  const ids = doneShown(); if (!ids.length) return;
  if (confirm(T(`সম্পন্ন ${ids.length}টা তালিকা থেকে সরাবেন? ফাইলগুলো কম্পিউটারে থাকবে।`))) await removeMany(ids, false);
};
$('#btnPauseAll').onclick = () => targets((i) => ['downloading', 'queued', 'waiting'].includes(i.status)).forEach((i) => dm.pause(i.id));
$('#btnResumeAll').onclick = () => targets((i) => ['paused', 'error', 'scheduled'].includes(i.status)).forEach((i) => dm.resume(i.id));
$('#btnRemove').onclick = () => removePicked();
$('#btnOpenDir').onclick = () => (selected && items.get(selected) ? dm.openFolder(selected) : dm.openDir());

$('#list').addEventListener('click', (e) => { const c = e.target.closest('tr.row'); if (!c || e.target.closest('button, input.pick')) return; pick(c.dataset.id, { toggle: e.ctrlKey || e.metaKey, range: e.shiftKey }); });
// টিক-ঘর: তালিকা ঘনঘন নতুন করে আঁকা হয় বলে mousedown-এ ধরা
$('#list').addEventListener('mousedown', (e) => { const x = e.target.closest('input.pick'); if (!x || e.button !== 0) return; e.preventDefault(); pick(x.closest('tr.row').dataset.id, { toggle: true, range: e.shiftKey }); });
$('#list').addEventListener('click', (e) => { const x = e.target.closest('input.pick'); if (!x) return; e.preventDefault(); if (e.detail === 0) pick(x.closest('tr.row').dataset.id, { toggle: true }); });
$('#list').addEventListener('dblclick', (e) => { const c = e.target.closest('tr.row'); if (!c || e.target.closest('button, input')) return; const i = items.get(c.dataset.id); if (i.status === 'done') dm.openFile(i.id); else dm.popup(i.id); });
document.addEventListener('keydown', (e) => {
  const t = document.activeElement;
  if (document.querySelector('dialog[open]') || $('#pane').hidden || (t && /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName) && t.type !== 'checkbox')) return;
  if (e.key === 'Delete') removePicked();
  else if (e.key === 'F2') { if (selected) openRename(selected); }
  else if (e.key === 'Escape') pickNone();
  else if ((e.ctrlKey || e.metaKey) && e.code === 'KeyA') { e.preventDefault(); pickAll(); }
});
async function askDelete(id) {
  const i = items.get(id); if (!i) return;
  if (!confirm(T('তালিকা থেকে সরাবেন?'))) return;
  const done = i.status === 'done', torrent = i.type === 'torrent' || i.type === 'ftp';
  const del = confirm(T(!done ? 'অসম্পূর্ণ ফাইলটিও মুছে ফেলবেন?' : torrent ? 'ফাইলটিও কম্পিউটার থেকে স্থায়ীভাবে মুছে ফেলবেন?' : 'ফাইলটিও কম্পিউটার থেকে মুছে ফেলবেন? (Recycle Bin-এ যাবে)'));
  const r = await dm.remove(id, del);
  if (r && !r.ok) alert(r.error);
  else { picked.delete(id); if (selected === id) selected = null; }
}

// সারির বোতাম। চলার সময় তালিকা ঘনঘন নতুন করে আঁকা হয় বলে click হারিয়ে যেতে পারে, তাই mousedown
$('#list').addEventListener('mousedown', (e) => {
  const b = e.target.closest('button[data-r]'); if (!b || e.button !== 0) return;
  e.preventDefault(); rowAct(b);
});
// কিবোর্ডে (Enter/Space) চাপলে
$('#list').addEventListener('click', (e) => { const b = e.target.closest('button[data-r]'); if (b && e.detail === 0) rowAct(b); });
function rowAct(b) {
  const id = b.closest('tr.row').dataset.id, a = b.dataset.r;
  if (a === 'del') setTimeout(() => askDelete(id)); else if (a === 'pause') dm.pause(id); else dm.resume(id);
}

// রাইট-ক্লিক মেনু
$('#list').addEventListener('contextmenu', (e) => {
  const c = e.target.closest('tr.row'); if (!c) return; e.preventDefault();
  const many = picked.size > 1 && picked.has(c.dataset.id);
  if (!many) pick(c.dataset.id, {}); else selected = c.dataset.id;
  const i = items.get(selected), done = i.status === 'done', run = ['downloading', 'queued', 'waiting'].includes(i.status);
  const m = (a, t, dis) => `<div data-a="${a}"${dis ? ' class="dis"' : ''}>${t}</div>`;
  const x = $('#ctx'); x.innerHTML = m('open', 'খুলুন', !done) + m('folder', 'ফোল্ডার খুলুন') + m('detail', 'বিস্তারিত দেখুন', done) + '<hr>' + m('resume', 'চালু করুন', run || done) + m('pause', i.type === 'live' ? 'রেকর্ড থামান' : 'বিরতি', !run) + '<hr>' + m('redo', 'আবার ডাউনলোড', !i.url) + m('url', 'লিংক বদলান (মেয়াদ শেষ হলে)', done || i.type !== 'file') + m('headers', 'Header বদলান', done || (i.type !== 'file' && i.type !== 'video')) + m('queue', i.inQueue ? 'কিউ থেকে সরান' : 'কিউতে যোগ করুন', done) + m('copy', 'লিংক কপি', !i.url) + m('rename', 'নাম বদলান', !done || i.type === 'torrent') + m('hash', 'হ্যাশ যাচাই', !done) + '<hr>' + m('del', 'মুছুন') + m('prop', 'প্রপার্টিজ');
  if (i.unzip && i.unzip.state === 'done') x.innerHTML = m('unzipped', 'খোলা ZIP-এর ফোল্ডার') + x.innerHTML;
  if (many) x.innerHTML = m('resumeMany', 'বাছাইগুলো চালু করুন') + m('pauseMany', 'বাছাইগুলো বিরতি') + '<hr>' + m('delMany', 'বাছাইগুলো সরান');
  x.hidden = false; x.style.left = Math.min(e.clientX, innerWidth - 240) + 'px'; x.style.top = Math.min(e.clientY, innerHeight - 400) + 'px';
});
document.addEventListener('click', (e) => {
  const x = $('#ctx'); const d = e.target.closest('#ctx [data-a]'); if (!d) { x.hidden = true; return; } x.hidden = true;
  const id = selected, a = d.dataset.a, i = items.get(id); if (!i) return;
  if (a === 'resumeMany') return $('#btnResumeAll').click();
  if (a === 'pauseMany') return $('#btnPauseAll').click();
  if (a === 'delMany') return removePicked();
  if (a === 'unzipped') return dm.openUnzipped(id);
  if (a === 'open') dm.openFile(id); else if (a === 'folder') dm.openFolder(id); else if (a === 'detail') dm.popup(id); else if (a === 'resume') dm.resume(id); else if (a === 'pause') dm.pause(id);
  else if (a === 'redo') dm.redownload(id); else if (a === 'url') openUrlDlg(id); else if (a === 'headers') openHdrDlg(id); else if (a === 'queue') dm.setQueue(id, !i.inQueue); else if (a === 'copy') dm.copy(i.url); else if (a === 'del') askDelete(id); else if (a === 'hash') openHash(id); else if (a === 'rename') openRename(id);
  else if (a === 'prop') { $('#propTxt').textContent = `${T('নাম')}: ${i.filename}\n${i.note ? T('বিবরণ') + ': ' + i.note + '\n' : ''}${T('লিংক')}: ${i.url}\n${T('ফোল্ডার')}: ${i.dir}\n${T('সাইজ')}: ${fmt(i.size)}\n${T('ধরন')}: ${T({ video: 'ভিডিও (yt-dlp)', torrent: 'টরেন্ট', ftp: 'FTP', zip: 'ZIP-এর ভেতরের ফাইল', live: 'লাইভ রেকর্ড' }[i.type] || 'ফাইল')}\n${T('রিজিউম সুবিধা')}: ${i.resumable ? T('হ্যাঁ') : T('না/জানা নেই')}\n${T('অবস্থা')}: ${T(ST[i.status])}`; $('#dlgProp').showModal(); }
});
$('#closeProp').onclick = () => $('#dlgProp').close();

// ===== নাম বদলানো =====
let nameId = null;
function openRename(id) {
  const i = items.get(id); if (!i || i.status !== 'done' || i.type === 'torrent') return;
  nameId = id; $('#nmNew').value = i.filename || ''; $('#nmErr').textContent = ''; $('#dlgName').showModal();
  const dot = (i.filename || '').lastIndexOf('.'); $('#nmNew').focus(); $('#nmNew').setSelectionRange(0, dot > 0 ? dot : (i.filename || '').length);
}
async function saveName() {
  const r = await dm.rename(nameId, $('#nmNew').value);
  if (r.ok) $('#dlgName').close(); else $('#nmErr').textContent = r.error;
}
$('#nmOk').onclick = saveName;
$('#nmNew').onkeydown = (e) => { if (e.key === 'Enter') { e.preventDefault(); saveName(); } };
$('#nmCancel').onclick = () => $('#dlgName').close();

// ===== হ্যাশ যাচাই =====
let hashId = null;
async function openHash(id) {
  hashId = id; $('#hsWant').value = ''; $('#hsGot').value = ''; $('#hsMsg').textContent = 'হিসাব করা হচ্ছে…'; $('#dlgHash').showModal();
  const r = await dm.hashOf(id); if (hashId !== id) return;
  $('#hsMsg').textContent = r.ok ? '' : r.error; if (r.ok) $('#hsGot').value = r.v;
}
$('#hsCheck').onclick = async () => {
  $('#hsMsg').textContent = 'হিসাব করা হচ্ছে…';
  const r = await dm.verify(hashId, $('#hsWant').value);
  $('#hsMsg').textContent = !r.ok ? r.error : r.v.ok ? '✅ মিলেছে: ফাইলটা ঠিকমতো নেমেছে।' : '❌ মেলেনি: ফাইলটা নষ্ট বা আলাদা হতে পারে।';
};
$('#hsCopy').onclick = () => $('#hsGot').value && dm.copy($('#hsGot').value);
$('#hsClose').onclick = () => { hashId = null; $('#dlgHash').close(); };

// ===== মোট স্পিড, চার্ট, ডিস্ক, স্ট্যাটাস বার =====
const hist = new Array(60).fill(0); let peak = 0, diskFree = 0, diskTotalGuess = 0;
function totals() { let spd = 0, act = 0, conns = 0, queued = 0; for (const i of items.values()) { if (i.status === 'downloading') { spd += i.speed || 0; act++; conns += Math.max(1, i.conns || 1); } if (i.status === 'queued' || (i.status === 'scheduled' && i.inQueue)) queued++; } return { spd, act, conns, queued }; }
function stats() {
  const t = totals();
  $('#gstat').textContent = `${T('চলছে')}: ${t.act} / ${items.size} • ${T('মোট স্পিড')}: ${fmt(t.spd)}/s`;
  $('#tCur').textContent = fmt(t.spd) + '/s'; $('#tPeak').textContent = fmt(peak) + '/s'; $('#tConn').textContent = t.conns;
  $('#sbar').textContent = `${T('প্রস্তুত')} • ${T('চলছে')}: ${t.act} • ${T('অপেক্ষায়')}: ${t.queued} • ${T('স্পিড লিমিট')}: ${limTxt} • ${T('মোট স্পিড')}: ${fmt(t.spd)}/s`;
}
function drawChart() {
  const t = totals(); hist.push(t.spd); hist.shift(); peak = Math.max(peak, t.spd);
  const max = Math.max(1024 * 64, ...hist) * 1.15, W = 600, H = 140;
  const pts = hist.map((v, k) => [k / (hist.length - 1) * W, H - (v / max) * (H - 8)]);
  const line = pts.map((p, k) => (k ? 'L' : 'M') + p[0].toFixed(1) + ' ' + p[1].toFixed(1)).join(' ');
  const grid = [0.25, 0.5, 0.75].map((f) => `<line class="gridl" x1="0" x2="${W}" y1="${(H * f).toFixed(0)}" y2="${(H * f).toFixed(0)}"/>`).join('');
  $('#chart').innerHTML = grid + `<path class="area" d="${line} L${W} ${H} L0 ${H} Z"/><path class="lnn" d="${line}"/>`;
  $('#axis').textContent = fmt(max) + '/s';
  stats();
}
setInterval(drawChart, 1000);
async function refreshDisk() { const s = await dm.settings(); diskFree = await dm.freeSpace(s.defaultDir); $('#tDisk').textContent = diskFree ? fmt(diskFree) : '—'; $('#diskTxt').textContent = diskFree ? `${T('খালি')}: ${fmt(diskFree)}` : T('ডিস্ক'); diskTotalGuess = Math.max(diskTotalGuess, diskFree * 1.6); $('#diskBar').style.width = diskFree ? (100 - diskFree / diskTotalGuess * 100).toFixed(0) + '%' : '0'; }
refreshDisk(); setInterval(refreshDisk, 30000);
let limTxt = 'সীমাহীন';
async function refreshCats() { const s = await dm.settings(); userCats = (s.opt && s.opt.categories) || []; render(); }
refreshCats(); dm.onTheme(() => refreshCats()); // সেটিংস বদলালে (যেমন আলাদা জানালায় নতুন ক্যাটাগরি) তালিকাও হালনাগাদ
async function refreshLimit() { const s = await dm.settings(); const k = Math.round((s.speedLimit || 0) / 1024); limTxt = k ? (k >= 1024 ? (k / 1024).toFixed(1) + ' MB/s' : k + ' KB/s') : T('সীমাহীন'); $('#limBadge').textContent = limTxt; const sc = s.scheduler; $('#schedBadge').hidden = !(sc && sc.enabled); $('#schedBadge').textContent = sc && sc.enabled ? sc.start : ''; }
refreshLimit();
$('#btnLimit').onclick = async () => { const s = await dm.settings(); $('#limVal').value = Math.round((s.speedLimit || 0) / 1024); $('#dlgLimit').showModal(); };
document.querySelectorAll('#dlgLimit [data-k]').forEach((b) => (b.onclick = () => ($('#limVal').value = b.dataset.k)));
$('#limCancel').onclick = () => $('#dlgLimit').close();
$('#limOk').onclick = async () => { await dm.setSettings({ speedLimit: Math.max(0, +$('#limVal').value || 0) }); await refreshLimit(); $('#dlgLimit').close(); };
$('#btnAdd2').onclick = () => $('#btnAdd').click();
$('#btnSet2').onclick = () => $('#btnSet').click();

dm.onUpdate((v) => { items.set(v.id, v); render(); });
dm.onRemoved((id) => { items.delete(id); picked.delete(id); if (selected === id) selected = null; render(); });
setSort(/^(date|name|size)-(asc|desc)$/.test(sortBy) ? sortBy : 'date-desc');
dm.list().then((l) => { l.forEach((v) => items.set(v.id, v)); render(); });

// নতুন টাস্ক
let fmtSel = null, probeTimer = null, probeSeq = 0;
function setAddIcon(name, video) { const c = catOf({ filename: name, type: video ? 'video' : 'file' }); const e = (extOf(name) || (video ? 'vid' : '?')).toUpperCase(); $('#addIco').className = 'ico big c-' + c; $('#addIco').innerHTML = `${ICON[c]}<span>${esc(e)}</span>`; }
let fromBrowser = null; // ব্রাউজার থেকে এলে referrer/cookie মনে রাখা
async function resetAdd() { fromBrowser = null; ['#url', '#fname', '#when', '#aUser', '#aPass'].forEach((k) => ($(k).value = '')); $('#useAuth').checked = false; $('#authRow').hidden = true; $('#dupWarn').hidden = true; $('#toQueue').checked = true; $('#fsize').textContent = ''; $('#isVideo').checked = false; $('#vbox').hidden = true; $('#schedRow').hidden = true; $('#addErr').textContent = ''; fmtSel = null; setAddIcon('', false); if (window.SDMX) SDMX.reset(); ADDX.reset(); await AddForm.reset(); }
$('#btnAdd').onclick = async () => { await resetAdd(); $('#dlgAdd').showModal(); $('#url').focus(); };
$('#cancelAdd').onclick = () => $('#dlgAdd').close();
$('#dlgAdd').addEventListener('close', () => AddForm.stop());
$('#pick').onclick = async () => { const d = await dm.chooseDir(); if (d) AddForm.setDir(d); };
$('#btnLater').onclick = () => { $('#schedRow').hidden = !$('#schedRow').hidden; AddForm.sync(); };
$('#url').oninput = () => { clearTimeout(probeTimer); probeTimer = setTimeout(inspect, 600); };
$('#isVideo').onchange = inspect;
async function inspect() {
  const url = $('#url').value.trim(); if (!/^(https?|s?ftp):\/\//i.test(url) && !ADDX.isTorrent(url)) return; const seq = ++probeSeq; $('#addErr').textContent = ''; AddForm.checking(); ADDX.checking();
  $('#dupWarn').hidden = !(await dm.findUrl(url)); if (seq !== probeSeq) return;
  const sx = { dir: () => AddForm.dir(), close: () => $('#dlgAdd').close() }; // প্লেলিস্ট (extras.js)
  if (window.SDMX && await SDMX.isPlaylistOnly(url)) { if (seq !== probeSeq) return; $('#isVideo').checked = true; AddForm.category('video'); setAddIcon('x.mp4', true); SDMX.playlist(url, { ...sx, onlyPlaylist: true }); return; }
  if (/^s?ftp:\/\//i.test(url)) {
    $('#isVideo').checked = false; $('#vbox').hidden = true; $('#fsize').textContent = '';
    let name = ''; try { name = decodeURIComponent(new URL(url).pathname.split('/').pop()); } catch (e) { /* নাম পরে আসবে */ }
    $('#fname').value = name; setAddIcon(name, false); AddForm.auto(name, catOf({ filename: name, type: 'file' })); return;
  }
  if (ADDX.isTorrent(url)) {
    $('#isVideo').checked = false; $('#vbox').hidden = true; ADDX.torrent(); $('#fsize').textContent = '';
    const dn = /[?&]dn=([^&]+)/.exec(url); let name = ''; try { name = dn ? decodeURIComponent(dn[1].replace(/\+/g, ' ')) : /^magnet:/i.test(url) ? '' : urlName(url) || url.split(/[\\/]/).pop(); } catch (e) { /* নাম পরে আসবে */ }
    $('#fname').value = name.replace(/\.torrent$/i, ''); setAddIcon('', false); AddForm.category('other'); return;
  }
  const video = $('#isVideo').checked || VIDEO_SITES.test(url) || ADDX.isM3u8(url);
  if (video) {
    $('#isVideo').checked = true; $('#fsize').textContent = 'যাচাই হচ্ছে…';
    const r = await dm.videoInfo(url); if (seq !== probeSeq) return; $('#fsize').textContent = '';
    if (!r.ok) { $('#addErr').textContent = r.error; $('#vbox').hidden = true; return; }
    const v = r.v; $('#vbox').hidden = false; $('#vtitle').textContent = v.title || ''; $('#vthumb').src = v.thumbnail || ''; $('#vmeta').textContent = [v.uploader, v.duration ? hms(v.duration) : ''].filter(Boolean).join(' • ');
    $('#fname').value = v.title || ''; setAddIcon('x.mp4', true); AddForm.category('video');
    $('#vchips').innerHTML = v.options.map((o, k) => `<div class="chip${k === (v.options.length > 2 ? 1 : 0) ? ' on' : ''}" data-k="${k}"><b>${esc(o.ext)}</b>${esc(o.label)}</div>`).join('');
    const pre = v.options.length > 2 ? 1 : 0; fmtSel = v.options[pre].format; $('#vchips').onclick = (e) => { const c = e.target.closest('.chip'); if (!c) return; document.querySelectorAll('.chip').forEach((x) => x.classList.toggle('on', x === c)); fmtSel = v.options[+c.dataset.k].format; };
    if (window.SDMX) SDMX.videoExtras(v, url, sx);
    ADDX.live(v.live);
  } else {
    $('#vbox').hidden = true; $('#fsize').textContent = 'যাচাই হচ্ছে…';
    const r = await dm.probe(url, fromBrowser); if (seq !== probeSeq) return;
    if (!r.ok) { $('#fsize').textContent = ''; $('#addErr').textContent = r.error; return; }
    $('#fsize').textContent = r.v.size ? fmt(r.v.size) : 'সাইজ অজানা'; if (!$('#fname').value) $('#fname').value = r.v.name; setAddIcon($('#fname').value, false); AddForm.auto($('#fname').value, catOf({ filename: $('#fname').value, type: 'file' })); AddForm.probed(url, fromBrowser, r.v); ADDX.zip(url, $('#fname').value, fromBrowser, r.v, sx);
  }
}
$('#btnCopyUrl').onclick = () => { const u = $('#url').value.trim(); if (u) dm.copy(u); };
$('#useAuth').onchange = () => { $('#authRow').hidden = !$('#useAuth').checked; };
$('#fname').oninput = () => { setAddIcon($('#fname').value, $('#isVideo').checked); AddForm.showPath(); };
$('#doAdd').onclick = async () => {
  const url = $('#url').value.trim(); let at = null;
  const later = !$('#schedRow').hidden;
  if (later && $('#when').value) { at = new Date($('#when').value).getTime(); if (isNaN(at)) { $('#addErr').textContent = 'সময় ঠিক নয়'; return; } }
  const video = $('#isVideo').checked, auth = $('#useAuth').checked;
  await AddForm.remember();
  const extra = AddForm.payload(later);
  const r = await dm.add({ ...extra, ...ADDX.payload(video), url, filename: video ? '' : $('#fname').value.trim(), dir: AddForm.dir(), video, scheduledAt: at, format: video ? fmtSel : null,
    queue: later && !at && $('#toQueue').checked, user: auth ? $('#aUser').value : '', pass: auth ? $('#aPass').value : '', ...(video && window.SDMX ? SDMX.opts() : {}),
    referrer: fromBrowser && fromBrowser.referrer, cookie: fromBrowser && fromBrowser.cookie });
  if (!r.ok) { $('#addErr').textContent = r.error; return; }
  const wasBrowser = !!fromBrowser; $('#dlgAdd').close(); fromBrowser = null;
  if (wasBrowser && r.v && !['scheduled', 'paused'].includes(r.v.status)) dm.popup(r.v.id); // IDM-এর মতো মাঝখানে প্রোগ্রেস জানালা
};

// সেটিংস
if (dm.platform !== 'win32') { // Mac/Linux-এ Windows Defender নেই: শুধু নিজের দেওয়া স্ক্যানার
  $('#sAvText').textContent = 'শেষ হলে নিচের স্ক্যানার দিয়ে ফাইল স্ক্যান'; $('#sAvPath').placeholder = 'স্ক্যানার প্রোগ্রাম বাছুন';
}
$('#btnSet').onclick = async () => { const s = await dm.settings(); $('#sDir').value = s.defaultDir; $('#sMax').value = s.maxActive; $('#sSeg').value = s.maxSegments; $('#sLim').value = Math.round((s.speedLimit || 0) / 1024); $('#ytHint').textContent = s.ytdlpFound ? 'ভিডিও ডাউনলোড: yt-dlp পাওয়া গেছে ✔' : 'ভিডিও ডাউনলোডের জন্য bin ফোল্ডারে yt-dlp.exe দিন।'; $('#sAuto').checked = await dm.getAutostart(); const ev = await dm.engineVersion(); $('#ytVer').textContent = ev ? '(' + ev + ')' : '';
  const o = s.opt; $('#sAsk').checked = o.askFirst !== false; $('#sTheme').value = o.theme; $('#sClip').checked = o.clipboard; $('#sNotify').checked = o.notify; if ($('#sDoneDlg')) $('#sDoneDlg').checked = o.doneDialog !== false; $('#sStats').checked = o.stats !== false; $('#sUnzip').checked = o.unzip !== false; $('#sAv').checked = o.avScan; $('#sAvPath').value = o.avPath || '';
  $('#pxOn').checked = o.proxy.enabled; $('#pxHost').value = o.proxy.host; $('#pxPort').value = o.proxy.port; $('#pxUser').value = o.proxy.user; $('#pxPass').value = o.proxy.pass;
  $('#mirGit').value = (o.mirrors && o.mirrors.github) || ''; $('#mirHf').value = (o.mirrors && o.mirrors.hf) || '';
  $('#sProfile').value = o.profile || ''; $('#sDns').value = o.dns || ''; $('#sHdrSets').value = o.headerSets || ''; $('#sSound').checked = o.sound !== false; $('#sKeepDate').checked = !!o.keepDate;
  $('#sRpc').checked = !!o.rpc; $('#sRpcSecret').value = o.rpcSecret || '';
  $('#dlgSet').showModal(); };
$('#sAvPick').onclick = async () => { const f = await dm.pickFile(); if (f) $('#sAvPath').value = f; };
$('#sAvClr').onclick = () => { $('#sAvPath').value = ''; };
$('#sPick').onclick = async () => { const d = await dm.chooseDir(); if (d) $('#sDir').value = d; };
$('#cancelSet').onclick = () => $('#dlgSet').close();
$('#sBkSave').onclick = async () => { const r = await dm.backupSave(); if (r) $('#bkMsg').textContent = r.ok ? T(`${r.n}টা ডাউনলোডের ব্যাকআপ রাখা হয়েছে`) + ': ' + r.file : r.error; };
$('#sBkLoad').onclick = async () => {
  const r = await dm.backupRestore(); if (!r) return;
  if (!r.ok) { $('#bkMsg').textContent = r.error; return; }
  (await dm.list()).forEach((v) => items.set(v.id, v)); render(); refreshCats(); refreshLimit();
  $('#dlgSet').close(); // জানালার পুরনো মান যেন আবার সেভ না হয়
  const s = await dm.settings(); applyLang(s.opt.lang); applyTheme(s.opt.theme);
  alert(T(`${r.n}টা ডাউনলোড আর সেটিংস ফিরেছে`));
};
$('#saveSet').onclick = async () => { await dm.setSettings({ defaultDir: $('#sDir').value, maxActive: $('#sMax').value, maxSegments: $('#sSeg').value, speedLimit: $('#sLim').value }); await dm.setAutostart($('#sAuto').checked);
  const o = await dm.setOpt({ askFirst: $('#sAsk').checked, theme: $('#sTheme').value, clipboard: $('#sClip').checked, notify: $('#sNotify').checked, doneDialog: $('#sDoneDlg') ? $('#sDoneDlg').checked : true, stats: $('#sStats').checked, unzip: $('#sUnzip').checked, avScan: $('#sAv').checked, avPath: $('#sAvPath').value,
    proxy: { enabled: $('#pxOn').checked, host: $('#pxHost').value, port: $('#pxPort').value, user: $('#pxUser').value, pass: $('#pxPass').value },
    mirrors: { github: $('#mirGit').value, hf: $('#mirHf').value },
    profile: $('#sProfile').value, dns: $('#sDns').value, headerSets: $('#sHdrSets').value, sound: $('#sSound').checked, keepDate: $('#sKeepDate').checked, rpc: $('#sRpc').checked });
  applyTheme(o.theme); refreshLimit(); $('#dlgSet').close(); };

// ব্রাউজার ইন্টিগ্রেশন
async function refreshExt() {
  const st = await dm.extStatus(); const dismissed = sessionStorage.getItem('bannerX') === '1';
  if (st.outdated) { $('#bannerTxt').textContent = `ব্রাউজারে SmartDM এক্সটেনশনের পুরনো ভার্সন (${st.version || '১.০'}) চলছে, তাই ভিডিওর বাটন ঠিকমতো কাজ করবে না। নতুনটা ${st.bundled}।`; $('#btnEnable').textContent = 'ঠিক করুন'; }
  else { $('#bannerTxt').textContent = '🌐 ব্রাউজার ইন্টিগ্রেশন চালু নেই — চালু করলে Chrome/Edge-এর ডাউনলোড নিজে থেকে SmartDM-এ আসবে।'; $('#btnEnable').textContent = 'এখনই চালু করুন'; }
  $('#banner').hidden = (st.seen && !st.outdated) || dismissed;
  if (!st.seen && !localStorage.getItem('wizShown') && !refreshExt.first) { refreshExt.first = true; setTimeout(() => { if (!document.querySelector('dialog[open]')) openWizard(); }, 1500); }
  refreshExt.first = true;
  setTimeout(refreshExt, st.seen && !st.outdated ? 60000 : 4000);
}
// ধাপে ধাপে সাহায্য: ব্রাউজারে এক্সটেনশন বসানো
const WZ_TITLE = { 1: 'এক্সটেনশন পাতা খুলুন', 2: 'Developer mode চালু করুন', 3: 'Load unpacked চাপুন', 4: 'SmartDM-এর ফোল্ডার বাছুন', 5: 'হয়ে গেছে' };
const BN_NUM = ['০', '১', '২', '৩', '৪', '৫'];
const wz = { b: 'chrome', step: 1, done: new Set(), ok: false, timer: null };
function wzSet(n) {
  wz.step = Math.max(1, Math.min(wz.ok ? 5 : 4, n));
  document.querySelectorAll('#wzSteps li[data-s]').forEach((li) => { const k = +li.dataset.s; li.classList.toggle('on', k === wz.step); li.classList.toggle('done', wz.ok || wz.done.has(k)); });
  document.querySelectorAll('.wz-tab').forEach((t) => t.classList.toggle('on', t.dataset.b === wz.b));
  $('#wzUrl').textContent = wz.b === 'edge' ? 'edge://extensions' : 'chrome://extensions';
  $('#wzDevTxt').innerHTML = wz.b === 'edge' ? 'পাতার বাঁ পাশে, একেবারে নিচে <b>Developer mode</b> সুইচটা চালু করুন।' : 'পাতার ডান-উপরে <b>Developer mode</b> সুইচটা চালু করুন।';
  $('#wzPic').innerHTML = ExtGuide.mock(wz.b, wz.step);
  $('#wzCap').textContent = `ধাপ ${BN_NUM[Math.min(wz.step, 4)]}: ${WZ_TITLE[wz.step]}`;
  if (wz.step === 5) $('#wzCap').textContent = 'SmartDM Integration চালু হয়েছে';
  $('#wzPrev').disabled = wz.step <= 1; $('#wzNext').disabled = wz.step >= (wz.ok ? 5 : 4);
  if (wz.step === 4) dm.copy($('#extPath').textContent);
}
function wzSuccess() {
  wz.ok = true; [1, 2, 3, 4].forEach((k) => wz.done.add(k)); wzSet(5);
  $('#wzLive').classList.add('ok'); $('#wzLiveTxt').textContent = 'হয়ে গেছে! ব্রাউজারের সাথে SmartDM যুক্ত হয়েছে। এখন থেকে Chrome/Edge-এর ডাউনলোড আর ভিডিওর বাটন SmartDM-এ আসবে।';
  $('#closeExt').textContent = 'শেষ'; $('#closeExt').classList.add('primary'); $('#banner').hidden = true;
}
async function wzPoll() {
  clearTimeout(wz.timer); if (!$('#dlgExt').open || wz.ok) return;
  const st = await dm.extStatus(); if (st.seen && !st.outdated) return wzSuccess();
  wz.timer = setTimeout(wzPoll, 1500);
}
async function openWizard() {
  const st = await dm.extStatus();
  if (st.hasStoreId) { await dm.enableBrowser(); return; }
  const r = await dm.extPrepare(); $('#extPath').textContent = r.path;
  wz.b = !r.chrome && r.edge ? 'edge' : 'chrome'; wz.done = new Set(); wz.ok = false;
  $('#wzOld').hidden = !st.outdated; $('#wzLive').classList.remove('ok'); $('#closeExt').textContent = 'পরে করব'; $('#closeExt').classList.remove('primary');
  $('#wzLiveTxt').textContent = 'এক্সটেনশন চালু হওয়ার অপেক্ষায়… হয়ে গেলে এখানে নিজে থেকে সবুজ হয়ে যাবে।';
  wzSet(1); if (!$('#dlgExt').open) $('#dlgExt').showModal(); localStorage.setItem('wizShown', '1');
  if (st.seen && !st.outdated) wzSuccess(); else wzPoll();
}
document.querySelectorAll('.wz-tab').forEach((t) => (t.onclick = () => { wz.b = t.dataset.b; wzSet(wz.step); }));
document.querySelectorAll('#wzSteps li[data-s]').forEach((li) => li.addEventListener('click', (e) => { if (e.target.closest('button')) return; if (+li.dataset.s > 0) wzSet(+li.dataset.s); }));
document.querySelectorAll('[data-done]').forEach((x) => (x.onclick = () => { const k = +x.dataset.done; wz.done.add(k); wzSet(k + 1); }));
$('#wzOpen').onclick = async () => { await dm.extOpenPage(wz.b); wz.done.add(1); wzSet(2); };
$('#wzFolder').onclick = () => dm.extOpenFolder();
$('#wzPrev').onclick = () => wzSet(wz.step - 1); $('#wzNext').onclick = () => wzSet(wz.step + 1);
const enableBrowser = openWizard;
$('#btnEnable').onclick = enableBrowser; $('#sEnable').onclick = () => { $('#dlgSet').close(); enableBrowser(); };
$('#btnBannerX').onclick = () => { sessionStorage.setItem('bannerX', '1'); $('#banner').hidden = true; };
$('#closeExt').onclick = () => { clearTimeout(wz.timer); $('#dlgExt').close(); }; $('#copyPath').onclick = () => dm.copy($('#extPath').textContent);
refreshExt();


// ===== থিম ও ভাষা =====
let curTheme = 'dark', curLang = 'bn';
function applyTheme(t) { curTheme = SDMTheme.apply(t); }
function applyLang(l) { curLang = l === 'en' ? 'en' : 'bn'; if (window.I18N) I18N.set(curLang); $('#langTxt').textContent = curLang === 'en' ? 'বাং' : 'EN'; refreshLimit(); render(); }
dm.settings().then((s) => { applyTheme(s.opt && s.opt.theme); applyLang(s.opt && s.opt.lang); }); dm.onTheme(applyTheme); dm.onLang(applyLang);
$('#btnTheme').onclick = async () => { const n = SDMTheme.names; const o = await dm.setOpt({ theme: n[(n.indexOf(curTheme) + 1) % n.length] }); applyTheme(o.theme); };
$('#btnLang').onclick = async () => { const o = await dm.setOpt({ lang: curLang === 'en' ? 'bn' : 'en' }); applyLang(o.lang); };

// ===== ক্লিপবোর্ড / ড্র্যাগ-ড্রপ থেকে লিংক =====
async function openAddWith(url, extra) {
  if ($('#dlgAdd').open && $('#url').value.trim()) return; // কাজ চলা জানালার ওপর লেখা হবে না
  await resetAdd(); $('#url').value = url;
  if (extra) { fromBrowser = { referrer: extra.referrer || '', cookie: extra.cookie || '' }; if (extra.filename) $('#fname').value = extra.filename; $('#isVideo').checked = !!extra.video; }
  if (!$('#dlgAdd').open) $('#dlgAdd').showModal(); inspect();
}
dm.onPrefill((v) => openAddWith(v.url, v.referrer !== undefined ? v : null));
let dragDepth = 0;
const isOuterDrag = (e) => [...(e.dataTransfer.types || [])].some((t) => t === 'text/uri-list' || t === 'text/plain');
document.addEventListener('dragenter', (e) => { if (!isOuterDrag(e)) return; dragDepth++; $('#dropHint').hidden = false; });
document.addEventListener('dragleave', () => { if (--dragDepth <= 0) { dragDepth = 0; $('#dropHint').hidden = true; } });
document.addEventListener('dragover', (e) => { if (isOuterDrag(e)) e.preventDefault(); });
document.addEventListener('drop', (e) => {
  dragDepth = 0; $('#dropHint').hidden = true; if (!isOuterDrag(e)) return; e.preventDefault();
  const raw = e.dataTransfer.getData('text/uri-list') || e.dataTransfer.getData('text/plain') || '';
  const links = raw.split(/\r?\n/).map((l) => l.trim()).filter((l) => /^https?:\/\//i.test(l));
  if (links.length === 1) openAddWith(links[0]); else if (links.length > 1) openBatch(links.map((u) => ({ url: u })));
});
// সম্পন্ন ফাইল টেনে ডেস্কটপ/ফোল্ডারে নেওয়া
$('#list').addEventListener('dragstart', (e) => { const c = e.target.closest('tr.row'); if (!c || !c.draggable) return; e.preventDefault(); dm.drag(c.dataset.id); });

// ===== ব্যাচ ডাউনলোড ও পেজের সব লিংক =====
let bItems = [], bDir = '', bExtra = {};
const nameOf = (u) => { try { return decodeURIComponent(new URL(u).pathname.split('/').pop()) || u; } catch (e) { return u; } };
function renderBatch() {
  const exts = $('#bFilter').value.toLowerCase().split(/[\s,]+/).filter(Boolean);
  $('#bList').innerHTML = bItems.map((b, k) => { const show = !exts.length || exts.includes(extOf(nameOf(b.url))); return `<label${show ? '' : ' hidden'}><input type="checkbox" data-k="${k}"${b.on ? ' checked' : ''}><span title="${esc(b.url)}">${esc(nameOf(b.url))}</span><em>${esc((extOf(nameOf(b.url)) || '').toUpperCase())}</em></label>`; }).join('') || '<div class="empty" style="padding:20px">কোনো লিংক নেই</div>';
  countBatch();
}
function visibleOn() { const exts = $('#bFilter').value.toLowerCase().split(/[\s,]+/).filter(Boolean); return bItems.filter((b) => b.on && (!exts.length || exts.includes(extOf(nameOf(b.url))))); }
function countBatch() { $('#bCount').textContent = `${visibleOn().length}টা বাছাই`; }
async function openBatch(links, extra = {}) {
  const s = await dm.settings(); bDir = s.defaultDir; $('#bDir').value = bDir; bExtra = extra; $('#bErr').textContent = ''; $('#bQueue').checked = false;
  // পরিচিত ফাইল-ধরনের লিংক আগে থেকে বাছাই, সাধারণ ওয়েবপেজ বাদ
  bItems = (links || []).map((l) => ({ url: l.url, on: !!extOf(nameOf(l.url)) && !/^(html?|php|aspx?|jsp)$/.test(extOf(nameOf(l.url))) }));
  $('#bInput').hidden = !!(links && links.length); $('#bText').value = ''; $('#bFilter').value = '';
  renderBatch(); if (!$('#dlgBatch').open) $('#dlgBatch').showModal();
}
$('#btnBatch').onclick = () => openBatch([]);
dm.onBatch((b) => openBatch(b.links, { referrer: b.referrer, cookie: b.cookie }));
$('#bMake').onclick = async () => { const list = await dm.expandBatch($('#bText').value); bItems = list.map((u) => ({ url: u, on: true })); renderBatch(); };
$('#bFilter').oninput = renderBatch;
$('#bList').onchange = (e) => { const k = e.target.dataset.k; if (k !== undefined) { bItems[+k].on = e.target.checked; countBatch(); } };
$('#bAll').onclick = () => { bItems.forEach((b) => (b.on = true)); renderBatch(); };
$('#bNone').onclick = () => { bItems.forEach((b) => (b.on = false)); renderBatch(); };
$('#bPick').onclick = async () => { const d = await dm.chooseDir(); if (d) { bDir = d; $('#bDir').value = d; } };
$('#bCancel').onclick = () => $('#dlgBatch').close();
$('#bAdd').onclick = async () => {
  const list = visibleOn(); if (!list.length) { $('#bErr').textContent = 'কিছু বাছাই করা হয়নি'; return; }
  const r = await dm.addMany(list.map((b) => ({ url: b.url })), { dir: bDir, queue: $('#bQueue').checked, referrer: bExtra.referrer, cookie: bExtra.cookie });
  if (r.errs.length) $('#bErr').textContent = `${r.n}টা যোগ হয়েছে, ${r.errs.length}টা হয়নি`; else $('#dlgBatch').close();
};

// ===== কিউ ও শিডিউলার =====
const DAY_BN = ['রবি', 'সোম', 'মঙ্গল', 'বুধ', 'বৃহঃ', 'শুক্র', 'শনি'];
async function qInfo() { const q = await dm.queueState(); $('#qInfo').textContent = `${q.count}টা ফাইল কিউতে${q.running ? ' — চলছে' : ''}`; }
$('#btnSched').onclick = async () => {
  const s = await dm.settings(); const sc = s.scheduler;
  $('#scOn').checked = sc.enabled; $('#scStart').value = sc.start; $('#scStop').value = sc.stop || ''; $('#scAfter').value = sc.afterDone;
  $('#scDays').innerHTML = DAY_BN.map((d, k) => `<label><input type="checkbox" value="${k}"${sc.days.includes(k) ? ' checked' : ''}>${d}</label>`).join('');
  await qInfo(); $('#dlgSched').showModal();
};
$('#qStart').onclick = async () => { await dm.startQueue(); qInfo(); };
$('#qStop').onclick = async () => { await dm.stopQueue(); qInfo(); };
$('#btnQStart').onclick = () => dm.startQueue();
$('#btnQStop').onclick = () => dm.stopQueue();
$('#scCancel').onclick = () => $('#dlgSched').close();
$('#scSave').onclick = async () => {
  await dm.setOpt({ scheduler: { enabled: $('#scOn').checked, start: $('#scStart').value, stop: $('#scStop').value, afterDone: $('#scAfter').value,
    days: [...document.querySelectorAll('#scDays input:checked')].map((x) => +x.value) } });
  $('#dlgSched').close(); refreshLimit();
};

// ===== সব শেষ হলে =====
dm.getAfterAll().then((a) => ($('#afterAll').value = a));
$('#afterAll').onchange = async (e) => { e.target.value = await dm.setAfterAll(e.target.value); };
const AF = { exit: 'SmartDM বন্ধ হবে', sleep: 'কম্পিউটার স্লিপে যাবে', shutdown: 'কম্পিউটার বন্ধ হবে' };
let afTimer = null;
dm.onAfterAction(({ action }) => {
  if (!AF[action]) return; clearInterval(afTimer); $('#afterAll').value = 'none';
  let left = 30; $('#afTitle').textContent = 'সব ডাউনলোড শেষ হয়েছে';
  const tick = () => { $('#afTxt').textContent = `${left} সেকেন্ড পর ${AF[action]}।`; if (left-- <= 0) { clearInterval(afTimer); $('#dlgAfter').close(); dm.doAfter(action); } };
  tick(); afTimer = setInterval(tick, 1000); $('#afNow').onclick = () => { clearInterval(afTimer); $('#dlgAfter').close(); dm.doAfter(action); };
  if (!$('#dlgAfter').open) $('#dlgAfter').showModal();
});
$('#afCancel').onclick = () => { clearInterval(afTimer); $('#dlgAfter').close(); };

// ===== লিংক বদলানো =====
let nuId = null;
function openUrlDlg(id) { nuId = id; $('#nuUrl').value = ''; $('#nuErr').textContent = ''; $('#dlgUrl').showModal(); $('#nuUrl').focus(); }
$('#nuCancel').onclick = () => $('#dlgUrl').close();
$('#nuOk').onclick = async () => { const r = await dm.updateUrl(nuId, $('#nuUrl').value); if (!r.ok) { $('#nuErr').textContent = r.error; return; } $('#dlgUrl').close(); };

let hdId = null;
async function openHdrDlg(id) { hdId = id; $('#hdErr').textContent = ''; $('#hdText').value = await dm.headersOf(id); $('#dlgHdr').showModal(); $('#hdText').focus(); }
$('#hdCancel').onclick = () => $('#dlgHdr').close();
$('#hdOk').onclick = async () => { const r = await dm.updateHeaders(hdId, $('#hdText').value); if (!r.ok) { $('#hdErr').textContent = r.error; return; } $('#dlgHdr').close(); };

// ===== নতুন ভার্সন =====
let updVer = '';
function showUpd(v) { if (!v || sessionStorage.getItem('updX') === v) return; updVer = v; $('#updTxt').textContent = `SmartDM-এর নতুন ভার্সন ${v} এসেছে।`; $('#btnUpd').hidden = false; $('#btnUpd').disabled = false; $('#upd').hidden = false; }
dm.latest().then(showUpd); dm.onNewVersion(showUpd);
$('#btnUpd').onclick = () => { $('#btnUpd').disabled = true; $('#updTxt').textContent = 'নতুন ভার্সন নামানো হচ্ছে…'; dm.openReleases(); };
dm.onUpdProgress((p) => {
  $('#upd').hidden = false;
  if (p.error) { $('#btnUpd').disabled = false; $('#updTxt').textContent = 'অ্যাপের ভেতরে নামানো গেল না, ব্রাউজারে নামানো শুরু হয়েছে।'; return; }
  if (p.done) { $('#updTxt').textContent = 'নামানো শেষ। ইনস্টলার খুলছে, SmartDM বন্ধ হয়ে নতুন ভার্সন বসবে।'; return; }
  $('#updTxt').textContent = p.pct >= 0 ? `নতুন ভার্সন নামানো হচ্ছে… ${p.pct}%` : 'নতুন ভার্সন নামানো হচ্ছে…';
});
// "আপডেট দেখুন": এখনই দেখে, নতুন থাকলে সাথে সাথে নামানো শুরু
let chkBusy = false;
async function checkNow() {
  if (chkBusy) return; chkBusy = true;
  const t = $('#chkUpdTxt'); t.textContent = 'দেখা হচ্ছে…';
  try {
    const r = await dm.checkUpdate();
    if (r.isNew) { sessionStorage.removeItem('updX'); showUpd(r.latest); t.textContent = 'আপডেট দেখুন'; $('#btnUpd').click(); return; }
    $('#upd').hidden = false; $('#btnUpd').hidden = true;
    $('#updTxt').textContent = r.latest ? `আপনার SmartDM ${r.current} সর্বশেষ ভার্সন।` : 'এখন নতুন ভার্সন দেখা গেল না, নেট সংযোগ দেখে আবার চাপুন।';
    t.textContent = 'আপডেট দেখুন';
  } finally { chkBusy = false; }
}
$('#btnChkUpd').onclick = checkNow;
dm.onCheckNow(checkNow);
$('#btnUpdX').onclick = () => { sessionStorage.setItem('updX', updVer); $('#upd').hidden = true; };
