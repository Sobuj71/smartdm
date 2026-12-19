const $ = (s) => document.querySelector(s);
const items = new Map();
let filter = 'all', selected = null, query = '';
const ST = { queued: 'অপেক্ষায়', downloading: 'চলছে', paused: 'বিরতি', done: 'সম্পন্ন', error: 'ত্রুটি', scheduled: 'শিডিউল' };
const CATS = { compressed: ['zip', 'rar', '7z', 'tar', 'gz', 'bz2', 'xz', 'iso'], document: ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'txt', 'epub', 'csv'],
  program: ['exe', 'msi', 'apk', 'dmg', 'deb', 'bat'], video: ['mp4', 'mkv', 'webm', 'avi', 'mov', 'flv', 'wmv', 'm4v', 'ts'], music: ['mp3', 'm4a', 'wav', 'flac', 'aac', 'ogg', 'opus'], image: ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'svg'] };
const CAT_LABEL = { compressed: ['🗜', 'কমপ্রেসড'], document: ['📄', 'ডকুমেন্ট'], program: ['⚙', 'প্রোগ্রাম'], video: ['🎬', 'ভিডিও'], music: ['🎵', 'মিউজিক'], image: ['🖼', 'ছবি'] };
const ICON = { video: '▶', program: '▣', music: '♪', compressed: '▤', document: '▤', image: '◧', other: '•' };
const VIDEO_SITES = /(youtube\.com|youtu\.be|facebook\.com|fb\.watch|vimeo\.com|dailymotion\.com|tiktok\.com|instagram\.com|twitter\.com|x\.com)\//i;

const extOf = (n) => (/\.([a-z0-9]{1,5})$/i.exec(n || '') || [, ''])[1].toLowerCase();
const catOf = (i) => { if (i.type === 'video' && !extOf(i.filename)) return 'video'; const e = extOf(i.filename); for (const k in CATS) if (CATS[k].includes(e)) return k; return 'other'; };
const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
const hms = (s) => { s = Math.round(s); const p = (n) => String(n).padStart(2, '0'); return `${p(Math.floor(s / 3600))}:${p(Math.floor((s % 3600) / 60))}:${p(s % 60)}`; };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const icoHtml = (i, big) => { const c = catOf(i); const e = (extOf(i.filename) || (i.type === 'video' ? 'vid' : '?')).toUpperCase(); return `<div class="ico c-${c}${big ? ' big' : ''}">${ICON[c]}<span>${esc(e)}</span></div>`; };

const FILTERS = [['all', '📥', 'সব ডাউনলোড', () => true], ['active', '⬇', 'চলছে', (i) => ['downloading', 'queued'].includes(i.status)],
  ['done', '✔', 'সম্পন্ন', (i) => i.status === 'done'], ['scheduled', '🕒', 'শিডিউল', (i) => i.status === 'scheduled'], ['other', '⏸', 'বিরতি / ত্রুটি', (i) => ['paused', 'error'].includes(i.status)]];
const fnOf = (k) => (FILTERS.find((f) => f[0] === k) || [])[3] || ((i) => catOf(i) === k);

function renderSide() {
  const all = [...items.values()];
  const row = (k, ic, lb) => { const n = all.filter(fnOf(k)).length; return `<div class="nav${filter === k ? ' on' : ''}" data-f="${k}"><span>${ic}</span>${lb}<span class="n${n ? '' : ' z'}">${n}</span></div>`; };
  $('#side').innerHTML = FILTERS.map((f) => row(f[0], f[1], f[2])).join('') + '<div class="sec">ক্যাটাগরি</div>' + Object.entries(CAT_LABEL).map(([k, v]) => row(k, v[0], v[1])).join('');
}
function card(i) {
  const bad = i.status === 'error';
  const right = bad ? `<span class="bad">${esc(i.error || 'ত্রুটি')}</span>` : i.status === 'downloading' ? `<span class="spd">${fmt(i.speed)}/সেকেন্ড</span>`
    : i.status === 'done' ? '<span class="ok">সম্পন্ন ✔</span>' : i.status === 'scheduled' && i.scheduledAt ? `<span class="spd">${new Date(i.scheduledAt).toLocaleString('bn-BD')}</span>` : `<span>${ST[i.status]}</span>`;
  const btn = i.status === 'downloading' || i.status === 'queued' ? '<button data-a="pause" title="বিরতি">⏸</button>' : i.status === 'done' ? '' : '<button data-a="resume" title="চালু">▶</button>';
  return `<div class="card st-${i.status}${selected === i.id ? ' sel' : ''}" data-id="${i.id}">${icoHtml(i)}<div class="mid"><div class="top"><span class="nm" title="${esc(i.filename)}">${esc(i.filename || '(নাম নির্ধারণ হচ্ছে…)')}</span><span class="pct">${i.percent.toFixed(2)}%</span></div>
  <div class="bar"><i style="width:${i.percent.toFixed(1)}%"></i></div><div class="meta"><span>${fmt(i.downloaded)}${i.size ? '/' + fmt(i.size) : ''}</span>${i.status === 'downloading' && i.eta ? `<span>${hms(i.eta)}</span>` : ''}${right}</div></div>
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
  const x = $('#ctx'); x.innerHTML = m('open', '↗ খুলুন', !done) + m('folder', '📁 ফোল্ডার খুলুন') + '<hr>' + m('resume', '▶ চালু করুন', run || done) + m('pause', '⏸ বিরতি', !run) + '<hr>' + m('redo', '↻ আবার ডাউনলোড') + m('copy', '⧉ লিংক কপি') + '<hr>' + m('del', '✕ মুছুন') + m('prop', 'ⓘ প্রপার্টিজ');
  x.hidden = false; x.style.left = Math.min(e.clientX, innerWidth - 210) + 'px'; x.style.top = Math.min(e.clientY, innerHeight - 290) + 'px';
});
document.addEventListener('click', (e) => {
  const x = $('#ctx'); const d = e.target.closest('#ctx [data-a]'); if (!d) { x.hidden = true; return; } x.hidden = true;
  const id = selected, a = d.dataset.a, i = items.get(id); if (!i) return;
  if (a === 'open') dm.openFile(id); else if (a === 'folder') dm.openFolder(id); else if (a === 'resume') dm.resume(id); else if (a === 'pause') dm.pause(id);
  else if (a === 'redo') dm.redownload(id); else if (a === 'copy') dm.copy(i.url); else if (a === 'del') askDelete(id);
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
async function resetAdd() { const s = await dm.settings(); baseDir = s.defaultDir; dirManual = false; $('#cat').value = 'other'; applyCat(); ['#url', '#fname', '#when'].forEach((k) => ($(k).value = '')); $('#fsize').textContent = ''; $('#isVideo').checked = false; $('#vbox').hidden = true; $('#schedRow').hidden = true; $('#addErr').textContent = ''; fmtSel = null; setAddIcon('', false); }
$('#btnAdd').onclick = async () => { await resetAdd(); $('#dlgAdd').showModal(); $('#url').focus(); };
$('#cancelAdd').onclick = () => $('#dlgAdd').close();
$('#pick').onclick = async () => { const d = await dm.chooseDir(); if (d) { dirManual = true; curDir = d; $('#dir').value = d; showFree(); } };
$('#cat').onchange = () => { dirManual = false; applyCat(); };
$('#btnLater').onclick = () => { $('#schedRow').hidden = !$('#schedRow').hidden; };
$('#url').oninput = () => { clearTimeout(probeTimer); probeTimer = setTimeout(inspect, 600); };
$('#isVideo').onchange = inspect;
async function inspect() {
  const url = $('#url').value.trim(); if (!/^https?:\/\//i.test(url)) return; const seq = ++probeSeq; $('#addErr').textContent = '';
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
    const r = await dm.probe(url); if (seq !== probeSeq) return;
    if (!r.ok) { $('#fsize').textContent = ''; $('#addErr').textContent = r.error; return; }
    $('#fsize').textContent = r.v.size ? fmt(r.v.size) : 'সাইজ অজানা'; if (!$('#fname').value) $('#fname').value = r.v.name; setAddIcon($('#fname').value, false); $('#cat').value = catOf({ filename: $('#fname').value, type: 'file' }); applyCat();
  }
}
$('#fname').oninput = () => setAddIcon($('#fname').value, $('#isVideo').checked);
$('#doAdd').onclick = async () => {
  const url = $('#url').value.trim(); let at = null;
  if (!$('#schedRow').hidden && $('#when').value) { at = new Date($('#when').value).getTime(); if (isNaN(at)) { $('#addErr').textContent = 'সময় ঠিক নয়'; return; } }
  const video = $('#isVideo').checked;
  const r = await dm.add({ url, filename: video ? '' : $('#fname').value.trim(), dir: curDir, video, scheduledAt: at, format: video ? fmtSel : null });
  if (!r.ok) { $('#addErr').textContent = r.error; return; } $('#dlgAdd').close();
};

// সেটিংস
$('#btnSet').onclick = async () => { const s = await dm.settings(); $('#sDir').value = s.defaultDir; $('#sMax').value = s.maxActive; $('#sSeg').value = s.maxSegments; $('#sLim').value = Math.round((s.speedLimit || 0) / 1024); $('#ytHint').textContent = s.ytdlpFound ? 'ভিডিও ডাউনলোড: yt-dlp পাওয়া গেছে ✔' : 'ভিডিও ডাউনলোডের জন্য bin ফোল্ডারে yt-dlp.exe দিন।'; $('#sAuto').checked = await dm.getAutostart(); $('#dlgSet').showModal(); };
$('#sPick').onclick = async () => { const d = await dm.chooseDir(); if (d) $('#sDir').value = d; };
$('#cancelSet').onclick = () => $('#dlgSet').close();
$('#saveSet').onclick = async () => { await dm.setSettings({ defaultDir: $('#sDir').value, maxActive: $('#sMax').value, maxSegments: $('#sSeg').value, speedLimit: $('#sLim').value }); await dm.setAutostart($('#sAuto').checked); $('#dlgSet').close(); };

// ব্রাউজার ইন্টিগ্রেশন
async function refreshExt() { const st = await dm.extStatus(); const dismissed = sessionStorage.getItem('bannerX') === '1'; $('#banner').hidden = st.seen || dismissed; if (!st.seen) setTimeout(refreshExt, 4000); }
async function enableBrowser() { const r = await dm.enableBrowser(); if (r.mode === 'manual') { $('#extPath').textContent = r.path; $('#dlgExt').showModal(); } }
$('#btnEnable').onclick = enableBrowser; $('#sEnable').onclick = () => { $('#dlgSet').close(); enableBrowser(); };
$('#btnBannerX').onclick = () => { sessionStorage.setItem('bannerX', '1'); $('#banner').hidden = true; };
$('#closeExt').onclick = () => $('#dlgExt').close(); $('#copyPath').onclick = () => dm.copy($('#extPath').textContent);
refreshExt();
