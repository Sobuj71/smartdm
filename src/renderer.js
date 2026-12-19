const $ = (s) => document.querySelector(s);
const items = new Map();
let filter = 'all', selected = null, query = '';
const ST = { queued: 'অপেক্ষায়', downloading: 'চলছে', paused: 'বিরতি', done: 'সম্পন্ন', error: 'ত্রুটি', scheduled: 'শিডিউল' };
const CATS = { compressed: ['zip', 'rar', '7z', 'tar', 'gz', 'bz2', 'xz', 'iso'], document: ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'txt', 'epub', 'csv'],
  program: ['exe', 'msi', 'apk', 'dmg', 'deb', 'bat'], video: ['mp4', 'mkv', 'webm', 'avi', 'mov', 'flv', 'wmv', 'm4v', 'ts'], music: ['mp3', 'm4a', 'wav', 'flac', 'aac', 'ogg', 'opus'], image: ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'svg'] };
const CAT_LABEL = { compressed: ['🗜', 'কমপ্রেসড'], document: ['📄', 'ডকুমেন্ট'], program: ['⚙', 'প্রোগ্রাম'], video: ['🎬', 'ভিডিও'], music: ['🎵', 'মিউজিক'], image: ['🖼', 'ছবি'] };
const ICON = { video: '▶', program: '▣', music: '♪', compressed: '▤', document: '▤', image: '◧', other: '•' };
const VIDEO_SITES = /(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|tiktok\.com|instagram\.com|twitter\.com|x\.com)\//i;

const urlName = (u) => { try { return decodeURIComponent(new URL(u).pathname.split('/').pop()); } catch (e) { return ''; } };
const extOf = (n) => (/\.([a-z0-9]{1,5})$/i.exec(n || '') || [, ''])[1].toLowerCase();
const catOf = (i) => { if (i.type === 'video' && !extOf(i.filename)) return 'video'; const e = extOf(i.filename || (i.url && urlName(i.url))); for (const k in CATS) if (CATS[k].includes(e)) return k; return 'other'; };
const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
const hms = (s) => { s = Math.round(s); const p = (n) => String(n).padStart(2, '0'); return `${p(Math.floor(s / 3600))}:${p(Math.floor((s % 3600) / 60))}:${p(s % 60)}`; };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const icoHtml = (i, big) => { const c = catOf(i); const e = (extOf(i.filename) || (i.type === 'video' ? 'vid' : '?')).toUpperCase(); return `<div class="ico c-${c}${big ? ' big' : ''}">${ICON[c]}<span>${esc(e)}</span></div>`; };

const FILTERS = [['all', '📥', 'সব ডাউনলোড', () => true], ['active', '⬇', 'চলছে', (i) => ['downloading', 'queued'].includes(i.status)],
  ['done', '✔', 'সম্পন্ন', (i) => i.status === 'done'], ['scheduled', '🕒', 'শিডিউল', (i) => i.status === 'scheduled' && !i.inQueue], ['queue', '🗂', 'কিউ', (i) => i.inQueue && i.status !== 'done'], ['other', '⏸', 'বিরতি / ত্রুটি', (i) => ['paused', 'error'].includes(i.status)]];
const fnOf = (k) => (FILTERS.find((f) => f[0] === k) || [])[3] || ((i) => catOf(i) === k);

function renderSide() {
  const all = [...items.values()];
  const row = (k, ic, lb) => { const n = all.filter(fnOf(k)).length; return `<div class="nav${filter === k ? ' on' : ''}" data-f="${k}"><span>${ic}</span>${lb}<span class="n${n ? '' : ' z'}">${n}</span></div>`; };
  $('#side').innerHTML = FILTERS.map((f) => row(f[0], f[1], f[2])).join('') + '<div class="sec">ক্যাটাগরি</div>' + Object.entries(CAT_LABEL).map(([k, v]) => row(k, v[0], v[1])).join('');
}
function card(i) {
  const bad = i.status === 'error';
  const right = bad ? `<span class="bad">${esc(i.error || 'ত্রুটি')}</span>` : i.status === 'downloading' ? `<span class="spd">${fmt(i.speed)}/সেকেন্ড</span>`
    : i.status === 'done' ? '<span class="ok">সম্পন্ন ✔</span>' : i.status === 'scheduled' && i.scheduledAt ? `<span class="spd">${new Date(i.scheduledAt).toLocaleString('bn-BD')}</span>` : i.status === 'scheduled' && i.inQueue ? '<span>কিউতে অপেক্ষায়</span>' : `<span>${ST[i.status]}</span>`;
  const SCAN = { scanning: ['', 'স্ক্যান হচ্ছে…'], clean: ['ok', 'ভাইরাসমুক্ত ✔'], threat: ['bad', '⚠ ভাইরাস'], error: ['bad', 'স্ক্যান হয়নি'], done: ['', 'স্ক্যান হয়েছে'] };
  const tags = (i.inQueue && i.status !== 'done' ? '<span class="tag q">কিউ</span>' : '') + (i.conns > 1 ? `<span class="tag">${i.conns} কানেকশন</span>` : '') + (i.scan && SCAN[i.scan] ? `<span class="tag ${SCAN[i.scan][0]}">${SCAN[i.scan][1]}</span>` : '');
  const btn = i.status === 'downloading' || i.status === 'queued' ? '<button data-a="pause" title="বিরতি">⏸</button>' : i.status === 'done' ? '' : '<button data-a="resume" title="চালু">▶</button>';
  return `<div class="card st-${i.status}${selected === i.id ? ' sel' : ''}" data-id="${i.id}"${i.status === 'done' ? ' draggable="true"' : ''}>${icoHtml(i)}<div class="mid"><div class="top"><span class="nm" title="${esc(i.filename)}">${esc(i.filename || (i.type !== 'video' && urlName(i.url)) || '(নাম নির্ধারণ হচ্ছে…)')}</span><span class="pct">${i.percent.toFixed(2)}%</span></div>
  <div class="bar"><i style="width:${i.percent.toFixed(1)}%"></i></div><div class="meta"><span>${fmt(i.downloaded)}${i.size ? '/' + fmt(i.size) : ''}</span>${i.status === 'downloading' && i.eta ? `<span>${hms(i.eta)}</span>` : ''}${tags}${right}</div></div>
  <div class="btns">${btn}<button data-a="del" title="সরান">✕</button></div></div>`;
}
let raf = false;
function render() {
  if (raf) return; raf = true;
  requestAnimationFrame(() => {
    raf = false; renderSide();
    const q = query.toLowerCase();
    const list = [...items.values()].filter(fnOf(filter)).filter((i) => !q || (i.filename + ' ' + i.url).toLowerCase().includes(q)).sort((a, b) => b.createdAt - a.createdAt);
    $('#list').innerHTML = list.length ? list.map(card).join('') : '<div class="empty">এখানে কোনো ডাউনলোড নেই।<br>“＋ নতুন টাস্ক” চাপুন বা Chrome এক্সটেনশন ব্যবহার করুন।</div>';
  });
}
$('#side').onclick = (e) => { const n = e.target.closest('.nav'); if (n) { filter = n.dataset.f; render(); } };
$('#q').oninput = (e) => { query = e.target.value; render(); };
$('#btnPauseAll').onclick = () => items.forEach((i) => ['downloading', 'queued'].includes(i.status) && dm.pause(i.id));
$('#btnResumeAll').onclick = () => items.forEach((i) => ['paused', 'error'].includes(i.status) && dm.resume(i.id));

$('#list').addEventListener('click', (e) => {
  const c = e.target.closest('.card'); if (!c) return; selected = c.dataset.id;
  const b = e.target.closest('button');
  if (b) { const a = b.dataset.a; if (a === 'pause') dm.pause(selected); else if (a === 'resume') dm.resume(selected); else if (a === 'del') askDelete(selected); }
  render();
});
$('#list').addEventListener('dblclick', (e) => { const c = e.target.closest('.card'); if (c && items.get(c.dataset.id).status === 'done') dm.openFile(c.dataset.id); });
function askDelete(id) { const i = items.get(id); if (!i) return; if (!confirm('তালিকা থেকে সরাবেন?')) return; dm.remove(id, i.status !== 'done' && confirm('অসম্পূর্ণ ফাইলটিও মুছে ফেলবেন?')); }

// রাইট-ক্লিক মেনু
$('#list').addEventListener('contextmenu', (e) => {
  const c = e.target.closest('.card'); if (!c) return; e.preventDefault(); selected = c.dataset.id; render();
  const i = items.get(selected), done = i.status === 'done', run = ['downloading', 'queued'].includes(i.status);
  const m = (a, t, dis) => `<div data-a="${a}"${dis ? ' class="dis"' : ''}>${t}</div>`;
  const x = $('#ctx'); x.innerHTML = m('open', '↗ খুলুন', !done) + m('folder', '📁 ফোল্ডার খুলুন') + '<hr>' + m('resume', '▶ চালু করুন', run || done) + m('pause', '⏸ বিরতি', !run) + '<hr>' + m('redo', '↻ আবার ডাউনলোড') + m('url', '🔗 লিংক বদলান (মেয়াদ শেষ হলে)', done || i.type === 'video') + m('queue', i.inQueue ? '🗂 কিউ থেকে সরান' : '🗂 কিউতে যোগ করুন', done) + m('copy', '⧉ লিংক কপি') + '<hr>' + m('del', '✕ মুছুন') + m('prop', 'ⓘ প্রপার্টিজ');
  x.hidden = false; x.style.left = Math.min(e.clientX, innerWidth - 210) + 'px'; x.style.top = Math.min(e.clientY, innerHeight - 360) + 'px';
});
document.addEventListener('click', (e) => {
  const x = $('#ctx'); const d = e.target.closest('#ctx [data-a]'); if (!d) { x.hidden = true; return; } x.hidden = true;
  const id = selected, a = d.dataset.a, i = items.get(id); if (!i) return;
  if (a === 'open') dm.openFile(id); else if (a === 'folder') dm.openFolder(id); else if (a === 'resume') dm.resume(id); else if (a === 'pause') dm.pause(id);
  else if (a === 'redo') dm.redownload(id); else if (a === 'url') openUrlDlg(id); else if (a === 'queue') dm.setQueue(id, !i.inQueue); else if (a === 'copy') dm.copy(i.url); else if (a === 'del') askDelete(id);
  else if (a === 'prop') { $('#propTxt').textContent = `নাম: ${i.filename}\nলিংক: ${i.url}\nফোল্ডার: ${i.dir}\nসাইজ: ${fmt(i.size)}\nধরন: ${i.type === 'video' ? 'ভিডিও (yt-dlp)' : 'ফাইল'}\nresume: ${i.resumable ? 'হ্যাঁ' : 'না/জানা নেই'}\nঅবস্থা: ${ST[i.status]}`; $('#dlgProp').showModal(); }
});
$('#closeProp').onclick = () => $('#dlgProp').close();

dm.onUpdate((v) => { items.set(v.id, v); render(); });
dm.onRemoved((id) => { items.delete(id); render(); });
dm.list().then((l) => { l.forEach((v) => items.set(v.id, v)); render(); });

// নতুন টাস্ক
let curDir = '', baseDir = '', dirManual = false, fmtSel = null, probeTimer = null, probeSeq = 0;
const CAT_DIR = { video: 'Video', music: 'Music', document: 'Documents', program: 'Programs', compressed: 'Compressed', image: 'Images', other: 'General' };
const joinDir = (b, n) => b + (b.includes('\\') ? '\\' : '/') + n;
async function showFree() { const f = await dm.freeSpace(curDir); $('#free').textContent = f ? 'খালি: ' + fmt(f) : ''; }
function applyCat() { if (!dirManual) { curDir = joinDir(baseDir, CAT_DIR[$('#cat').value]); $('#dir').value = curDir; showFree(); } }
function setAddIcon(name, video) { const c = catOf({ filename: name, type: video ? 'video' : 'file' }); const e = (extOf(name) || (video ? 'vid' : '?')).toUpperCase(); $('#addIco').className = 'ico big c-' + c; $('#addIco').innerHTML = `${ICON[c]}<span>${esc(e)}</span>`; }
let fromBrowser = null; // ব্রাউজার থেকে এলে referrer/cookie মনে রাখা
async function resetAdd() { fromBrowser = null; const s = await dm.settings(); baseDir = s.defaultDir; dirManual = false; $('#cat').value = 'other'; applyCat(); ['#url', '#fname', '#when', '#aUser', '#aPass'].forEach((k) => ($(k).value = '')); $('#useAuth').checked = false; $('#authRow').hidden = true; $('#dupWarn').hidden = true; $('#toQueue').checked = true; $('#fsize').textContent = ''; $('#isVideo').checked = false; $('#vbox').hidden = true; $('#schedRow').hidden = true; $('#addErr').textContent = ''; fmtSel = null; setAddIcon('', false); }
$('#btnAdd').onclick = async () => { await resetAdd(); $('#dlgAdd').showModal(); $('#url').focus(); };
$('#cancelAdd').onclick = () => $('#dlgAdd').close();
$('#pick').onclick = async () => { const d = await dm.chooseDir(); if (d) { dirManual = true; curDir = d; $('#dir').value = d; showFree(); } };
$('#cat').onchange = () => { dirManual = false; applyCat(); };
$('#btnLater').onclick = () => { $('#schedRow').hidden = !$('#schedRow').hidden; };
$('#url').oninput = () => { clearTimeout(probeTimer); probeTimer = setTimeout(inspect, 600); };
$('#isVideo').onchange = inspect;
async function inspect() {
  const url = $('#url').value.trim(); if (!/^https?:\/\//i.test(url)) return; const seq = ++probeSeq; $('#addErr').textContent = '';
  $('#dupWarn').hidden = !(await dm.findUrl(url)); if (seq !== probeSeq) return;
  const video = $('#isVideo').checked || VIDEO_SITES.test(url);
  if (video) {
    $('#isVideo').checked = true; $('#fsize').textContent = 'যাচাই হচ্ছে…';
    const r = await dm.videoInfo(url); if (seq !== probeSeq) return; $('#fsize').textContent = '';
    if (!r.ok) { $('#addErr').textContent = r.error; $('#vbox').hidden = true; return; }
    const v = r.v; $('#vbox').hidden = false; $('#vtitle').textContent = v.title || ''; $('#vthumb').src = v.thumbnail || ''; $('#vmeta').textContent = [v.uploader, v.duration ? hms(v.duration) : ''].filter(Boolean).join(' • ');
    $('#fname').value = v.title || ''; setAddIcon('x.mp4', true); $('#cat').value = 'video'; applyCat();
    $('#vchips').innerHTML = v.options.map((o, k) => `<div class="chip${k === (v.options.length > 2 ? 1 : 0) ? ' on' : ''}" data-k="${k}"><b>${esc(o.ext)}</b>${esc(o.label)}</div>`).join('');
    const pre = v.options.length > 2 ? 1 : 0; fmtSel = v.options[pre].format; $('#vchips').onclick = (e) => { const c = e.target.closest('.chip'); if (!c) return; document.querySelectorAll('.chip').forEach((x) => x.classList.toggle('on', x === c)); fmtSel = v.options[+c.dataset.k].format; };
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
    queue: later && !at && $('#toQueue').checked, user: auth ? $('#aUser').value : '', pass: auth ? $('#aPass').value : '',
    referrer: fromBrowser && fromBrowser.referrer, cookie: fromBrowser && fromBrowser.cookie });
  if (!r.ok) { $('#addErr').textContent = r.error; return; }
  const wasBrowser = !!fromBrowser; $('#dlgAdd').close(); fromBrowser = null;
  if (wasBrowser && r.v && r.v.status !== 'scheduled') dm.popup(r.v.id); // IDM-এর মতো মাঝখানে প্রোগ্রেস জানালা
};

// সেটিংস
$('#btnSet').onclick = async () => { const s = await dm.settings(); $('#sDir').value = s.defaultDir; $('#sMax').value = s.maxActive; $('#sSeg').value = s.maxSegments; $('#sLim').value = Math.round((s.speedLimit || 0) / 1024); $('#ytHint').textContent = s.ytdlpFound ? 'ভিডিও ডাউনলোড: yt-dlp পাওয়া গেছে ✔' : 'ভিডিও ডাউনলোডের জন্য bin ফোল্ডারে yt-dlp.exe দিন।'; $('#sAuto').checked = await dm.getAutostart();
  const o = s.opt; $('#sAsk').checked = o.askFirst !== false; $('#sTheme').value = o.theme; $('#sClip').checked = o.clipboard; $('#sNotify').checked = o.notify; $('#sAv').checked = o.avScan; $('#sAvPath').value = o.avPath || '';
  $('#pxOn').checked = o.proxy.enabled; $('#pxHost').value = o.proxy.host; $('#pxPort').value = o.proxy.port; $('#pxUser').value = o.proxy.user; $('#pxPass').value = o.proxy.pass;
  $('#dlgSet').showModal(); };
$('#sAvPick').onclick = async () => { const f = await dm.pickFile(); if (f) $('#sAvPath').value = f; };
$('#sAvClr').onclick = () => { $('#sAvPath').value = ''; };
$('#sPick').onclick = async () => { const d = await dm.chooseDir(); if (d) $('#sDir').value = d; };
$('#cancelSet').onclick = () => $('#dlgSet').close();
$('#saveSet').onclick = async () => { await dm.setSettings({ defaultDir: $('#sDir').value, maxActive: $('#sMax').value, maxSegments: $('#sSeg').value, speedLimit: $('#sLim').value }); await dm.setAutostart($('#sAuto').checked);
  const o = await dm.setOpt({ askFirst: $('#sAsk').checked, theme: $('#sTheme').value, clipboard: $('#sClip').checked, notify: $('#sNotify').checked, avScan: $('#sAv').checked, avPath: $('#sAvPath').value,
    proxy: { enabled: $('#pxOn').checked, host: $('#pxHost').value, port: $('#pxPort').value, user: $('#pxUser').value, pass: $('#pxPass').value } });
  applyTheme(o.theme); $('#dlgSet').close(); };

// ব্রাউজার ইন্টিগ্রেশন
async function refreshExt() {
  const st = await dm.extStatus(); const dismissed = sessionStorage.getItem('bannerX') === '1';
  if (st.outdated) { $('#bannerTxt').textContent = `ব্রাউজারে SmartDM এক্সটেনশনের পুরনো ভার্সন (${st.version || '১.০'}) চলছে, তাই ভিডিওর বাটন ঠিকমতো কাজ করবে না। নতুনটা ${st.bundled}।`; $('#btnEnable').textContent = 'ঠিক করুন'; }
  else { $('#bannerTxt').textContent = '🌐 ব্রাউজার ইন্টিগ্রেশন চালু নেই — চালু করলে Chrome/Edge-এর ডাউনলোড নিজে থেকে SmartDM-এ আসবে।'; $('#btnEnable').textContent = 'এখনই চালু করুন'; }
  $('#banner').hidden = (st.seen && !st.outdated) || dismissed;
  setTimeout(refreshExt, st.seen && !st.outdated ? 60000 : 4000);
}
async function enableBrowser() { const r = await dm.enableBrowser(); if (r.mode === 'manual') { $('#extPath').textContent = r.path; $('#dlgExt').showModal(); } }
$('#btnEnable').onclick = enableBrowser; $('#sEnable').onclick = () => { $('#dlgSet').close(); enableBrowser(); };
$('#btnBannerX').onclick = () => { sessionStorage.setItem('bannerX', '1'); $('#banner').hidden = true; };
$('#closeExt').onclick = () => $('#dlgExt').close(); $('#copyPath').onclick = () => dm.copy($('#extPath').textContent);
refreshExt();


// ===== থিম =====
function applyTheme(t) { document.body.classList.toggle('dark', t === 'dark'); }
dm.settings().then((s) => applyTheme(s.opt && s.opt.theme)); dm.onTheme(applyTheme);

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
$('#list').addEventListener('dragstart', (e) => { const c = e.target.closest('.card'); if (!c || !c.draggable) return; e.preventDefault(); dm.drag(c.dataset.id); });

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
  $('#dlgSched').close();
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

// ===== নতুন ভার্সন =====
function showUpd(v) { if (!v || sessionStorage.getItem('updX') === v) return; $('#updTxt').textContent = `SmartDM-এর নতুন ভার্সন ${v} এসেছে।`; $('#upd').hidden = false; }
dm.latest().then(showUpd); dm.onNewVersion(showUpd);
$('#btnUpd').onclick = () => dm.openReleases();
$('#btnUpdX').onclick = () => { sessionStorage.setItem('updX', $('#updTxt').textContent); $('#upd').hidden = true; };
