const id = new URLSearchParams(location.search).get('id');
const $ = (s) => document.getElementById(s);
const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
const hms = (s) => { s = Math.round(s); const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), x = s % 60; return (h ? h + ':' : '') + String(m).padStart(h ? 2 : 1, '0') + ':' + String(x).padStart(2, '0'); };
let last = null, closing = false;

function render(v) {
  last = v;
  const ext = ((v.filename || '').split('.').pop() || 'FILE').slice(0, 4).toUpperCase();
  $('ico').textContent = v.type === 'video' ? 'VID' : ext;
  $('name').textContent = v.filename || 'নাম নির্ধারণ হচ্ছে…';
  $('url').textContent = v.url || '';
  $('fill').style.width = v.percent.toFixed(1) + '%';
  $('pct').textContent = v.percent.toFixed(1) + '%';
  $('sz').textContent = fmt(v.downloaded) + (v.size ? ' / ' + fmt(v.size) : '');
  const active = v.status === 'downloading';
  $('sp').textContent = active && v.speed ? fmt(v.speed) + '/s' : '';
  $('eta').textContent = active && v.eta ? 'বাকি ' + hms(v.eta) : '';
  const sg = $('segs');
  if (v.segs && v.segs.length > 1 && v.status !== 'done') { sg.hidden = false; sg.innerHTML = v.segs.map(([a, w, d]) => `<i class="${d >= 1 ? 'd' : ''}" style="left:${(a * 100).toFixed(2)}%;width:${(w * d * 100).toFixed(2)}%"></i>`).join(''); } else sg.hidden = true;
  if (active && v.conns > 1) $('sp').textContent += ` • ${v.conns} কানেকশন`;
  const msg = $('msg'); msg.className = 'msg';
  const done = v.status === 'completed' || v.status === 'done';
  if (done) { msg.textContent = 'সম্পন্ন ✓ — ' + (v.dir || ''); msg.classList.add('ok'); $('ttl').textContent = 'SmartDM — ডাউনলোড সম্পন্ন'; }
  else if (v.status === 'error') { msg.textContent = v.error || 'ত্রুটি হয়েছে'; msg.classList.add('err'); $('ttl').textContent = 'SmartDM — ব্যর্থ'; }
  else if (v.status === 'paused') { msg.textContent = 'বিরতি দেওয়া আছে'; $('ttl').textContent = 'SmartDM — বিরতি'; }
  else if (v.status === 'queued') { msg.textContent = 'অপেক্ষায়…'; }
  else { msg.textContent = v.type === 'video' ? 'ভিডিও/অডিও নামানো হচ্ছে…' : ''; $('ttl').textContent = 'SmartDM — ডাউনলোড চলছে'; }
  $('bPause').hidden = done; $('bPause').textContent = active || v.status === 'queued' ? '⏸ বিরতি' : '▶ চালু';
  $('bOpen').hidden = !done; $('bFolder').hidden = !done; $('bCancel').hidden = done;
  if (done && $('auto').checked && !closing) { closing = true; setTimeout(() => window.close(), 1800); }
}

$('bPause').onclick = () => { if (!last) return; (last.status === 'downloading' || last.status === 'queued') ? dm.pause(id) : dm.resume(id); };
$('bCancel').onclick = async () => { await dm.remove(id, true); window.close(); };
$('bOpen').onclick = () => dm.openFile(id);
$('bFolder').onclick = () => dm.openFolder(id);
$('bHide').onclick = () => window.close();
$('auto').onchange = () => { if (!$('auto').checked) closing = false; };
dm.onUpdate((v) => { if (v.id === id) render(v); });
dm.onRemoved((rid) => { if (rid === id) window.close(); });
dm.list().then((l) => { const v = l.find((x) => x.id === id); if (v) render(v); });

dm.settings().then((s) => document.body.classList.toggle('dark', !!(s.opt && s.opt.theme === 'dark')));
