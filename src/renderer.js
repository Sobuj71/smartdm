const $ = (s) => document.querySelector(s);
const items = new Map(); let filter = 'all';
const ST = { queued: 'অপেক্ষায়', downloading: 'চলছে', paused: 'বিরতি', done: 'সম্পন্ন', error: 'ত্রুটি', scheduled: 'শিডিউল' };
const fmt = (b) => { if (!b) return '-'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 1 : 0) + ' ' + u[i]; };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const match = (i) => filter === 'all' || (filter === 'active' && ['downloading', 'queued', 'scheduled'].includes(i.status)) || (filter === 'done' && i.status === 'done') || (filter === 'other' && ['paused', 'error'].includes(i.status));

function actions(i) {
  const b = [];
  if (i.status === 'downloading' || i.status === 'queued' || i.status === 'scheduled') b.push(['pause', '⏸ বিরতি']);
  if (i.status === 'paused' || i.status === 'error') b.push(['resume', '▶ চালু']);
  if (i.status === 'done') { b.push(['open', 'খুলুন']); }
  b.push(['folder', '📁']); b.push(['del', '✕']);
  return b.map(([a, t]) => `<button class="sm" data-a="${a}" data-id="${i.id}">${t}</button>`).join(' ');
}
function row(i) {
  const when = i.status === 'scheduled' && i.scheduledAt ? '<br><span class="badge">' + new Date(i.scheduledAt).toLocaleString('bn-BD') + '</span>' : '';
  return `<tr id="r-${i.id}" class="st-${i.status}"><td><div class="name" title="${esc(i.filename)}">${esc(i.filename || '(নাম নির্ধারণ হচ্ছে...)')}</div><div class="url">${esc(i.url)}</div></td>
  <td><div class="bar"><i style="width:${i.percent.toFixed(1)}%"></i></div><span class="badge">${i.percent.toFixed(1)}%</span></td>
  <td>${fmt(i.downloaded)} / ${fmt(i.size)}</td><td>${i.status === 'downloading' ? fmt(i.speed) + '/s' : '-'}</td>
  <td>${ST[i.status] || i.status}${i.type === 'video' ? ' 🎬' : ''}${when}${i.error ? '<div class="err">' + esc(i.error) + '</div>' : ''}</td><td>${actions(i)}</td></tr>`;
}
let raf = false;
function render() {
  if (raf) return; raf = true;
  requestAnimationFrame(() => {
    raf = false;
    const list = [...items.values()].filter(match).sort((a, b) => b.createdAt - a.createdAt);
    $('#rows').innerHTML = list.map(row).join('');
    $('#empty').hidden = list.length > 0;
  });
}
$('#rows').addEventListener('click', (e) => {
  const b = e.target.closest('button'); if (!b) return; const id = b.dataset.id, a = b.dataset.a;
  if (a === 'pause') dm.pause(id); else if (a === 'resume') dm.resume(id); else if (a === 'open') dm.openFile(id); else if (a === 'folder') dm.openFolder(id);
  else if (a === 'del') { if (confirm('তালিকা থেকে সরাবেন?\nOK = শুধু তালিকা থেকে, Cancel = কিছু না')) { const d = items.get(id).status !== 'done' && confirm('অসম্পূর্ণ ফাইলও মুছে ফেলবেন?'); dm.remove(id, d); } }
});
$('#tabs').addEventListener('click', (e) => { const b = e.target.closest('button'); if (!b) return; filter = b.dataset.f; document.querySelectorAll('#tabs button').forEach((x) => x.classList.toggle('on', x === b)); render(); });
dm.onUpdate((v) => { items.set(v.id, v); render(); });
dm.onRemoved((id) => { items.delete(id); render(); });
dm.list().then((l) => { l.forEach((v) => items.set(v.id, v)); render(); });

let curDir = '';
$('#btnAdd').onclick = async () => { const s = await dm.settings(); curDir = s.defaultDir; $('#dir').value = curDir; $('#url').value = ''; $('#fname').value = ''; $('#isVideo').checked = false; $('#useSched').checked = false; $('#when').disabled = true; $('#addErr').textContent = ''; $('#dlgAdd').showModal(); $('#url').focus(); };
$('#cancelAdd').onclick = () => $('#dlgAdd').close();
$('#pick').onclick = async () => { const d = await dm.chooseDir(); if (d) { curDir = d; $('#dir').value = d; } };
$('#useSched').onchange = (e) => { $('#when').disabled = !e.target.checked; };
$('#doAdd').onclick = async () => {
  const url = $('#url').value.trim(); let at = null;
  if ($('#useSched').checked) { at = new Date($('#when').value).getTime(); if (!at || isNaN(at)) { $('#addErr').textContent = 'শিডিউলের সময় দিন'; return; } }
  const r = await dm.add({ url, filename: $('#fname').value.trim(), dir: curDir, video: $('#isVideo').checked, scheduledAt: at });
  if (!r.ok) { $('#addErr').textContent = r.error; return; }
  $('#dlgAdd').close();
};
$('#btnSet').onclick = async () => { const s = await dm.settings(); $('#sDir').value = s.defaultDir; $('#sMax').value = s.maxActive; $('#sSeg').value = s.maxSegments; $('#sLim').value = Math.round((s.speedLimit || 0) / 1024); $('#ytHint').textContent = s.ytdlpFound ? 'ভিডিও ডাউনলোড: yt-dlp পাওয়া গেছে ✔' : 'ভিডিও ডাউনলোডের জন্য bin ফোল্ডারে yt-dlp.exe দিন।'; $('#dlgSet').showModal(); };
$('#sPick').onclick = async () => { const d = await dm.chooseDir(); if (d) $('#sDir').value = d; };
$('#cancelSet').onclick = () => $('#dlgSet').close();
$('#saveSet').onclick = async () => { await dm.setSettings({ defaultDir: $('#sDir').value, maxActive: $('#sMax').value, maxSegments: $('#sSeg').value, speedLimit: $('#sLim').value }); $('#dlgSet').close(); };
