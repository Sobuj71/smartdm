const $ = (s) => document.querySelector(s);
const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
const hms = (s) => { s = Math.round(s); const p = (n) => String(n).padStart(2, '0'); return `${p(Math.floor(s / 3600))}:${p(Math.floor((s % 3600) / 60))}:${p(s % 60)}`; };
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const canFS = typeof window.showSaveFilePicker === 'function';
let cur = null;

async function check() {
  const url = $('#url').value.trim(); $('#err').textContent = ''; $('#info').hidden = true;
  if (!/^https?:\/\//i.test(url)) { $('#err').textContent = 'https:// দিয়ে শুরু হওয়া পূর্ণ লিংক দিন'; return; }
  $('#go').disabled = true; $('#go').textContent = 'যাচাই হচ্ছে…';
  try {
    const r = await fetch('/api/probe?url=' + encodeURIComponent(url)); const j = await r.json();
    if (!r.ok) throw new Error(j.error || 'যাচাই ব্যর্থ');
    cur = { url, ...j }; $('#fname').value = j.name; $('#ext').textContent = ((/\.([a-z0-9]{1,5})$/i.exec(j.name) || [, '?'])[1]).toUpperCase();
    $('#meta').textContent = (j.size ? fmt(j.size) : 'সাইজ অজানা') + (j.resumable ? ' • দ্রুত মাল্টি-কানেকশন সম্ভব' : ' • সাধারণ ডাউনলোড');
    const fast = j.resumable && j.size > 1048576 && canFS;
    $('#note').hidden = fast; $('#note').textContent = !canFS ? 'দ্রুত মাল্টি-কানেকশন চালাতে Chrome বা Edge (কম্পিউটারে) ব্যবহার করুন। এই ব্রাউজারে সাধারণ ডাউনলোড হবে।' : 'ফাইলটি ছোট বা সার্ভার ভাগ করে নামাতে দেয় না, তাই সাধারণ ডাউনলোড হবে।';
    $('#info').hidden = false;
  } catch (e) { $('#err').textContent = e.message; }
  $('#go').disabled = false; $('#go').textContent = 'যাচাই করুন';
}
$('#go').onclick = check; $('#url').addEventListener('keydown', (e) => e.key === 'Enter' && check()); $('#url').addEventListener('paste', () => setTimeout(check, 50));

function taskEl(t) {
  const d = document.createElement('div'); d.className = 'task'; d.innerHTML = '<div class="top"><span class="nm"></span><span class="pct"></span></div><div class="bar"><i></i></div><div class="meta"></div>'; $('#tasks').prepend(d);
  const upd = () => {
    d.className = 'task ' + t.status; d.querySelector('.nm').textContent = t.name; d.querySelector('.pct').textContent = t.percent.toFixed(1) + '%'; d.querySelector('.bar i').style.width = t.percent + '%';
    const st = { running: '', paused: 'বিরতি', done: 'সম্পন্ন ✔', error: 'ত্রুটি: ' + (t.error || ''), cancelled: 'বাতিল', ready: '' }[t.status];
    d.querySelector('.meta').innerHTML = `<span>${fmt(t.downloaded)} / ${fmt(t.size)}</span>${t.status === 'running' ? `<span>${hms(t.eta)}</span><span class="spd">${fmt(t.speed)}/সেকেন্ড</span>` : `<span>${esc(st)}</span>`}<span class="push">${t.status === 'running' ? '<button data-a="p">⏸ বিরতি</button>' : ['paused', 'error'].includes(t.status) ? '<button data-a="r">▶ চালু</button>' : ''}${['running', 'paused', 'error'].includes(t.status) ? '<button data-a="c">✕</button>' : ''}</span>`;
  };
  d.onclick = (e) => { const a = e.target.dataset.a; if (a === 'p') t.pause(); else if (a === 'r') t.start(); else if (a === 'c') t.cancel(); };
  t.onProgress = upd; upd();
}

$('#dl').onclick = async () => {
  if (!cur) return; const name = $('#fname').value.trim() || cur.name; $('#err').textContent = '';
  const fast = cur.resumable && cur.size > 1048576 && canFS;
  if (!fast) { const a = document.createElement('a'); a.href = `/api/dl?url=${encodeURIComponent(cur.url)}&name=${encodeURIComponent(name)}`; a.download = name; document.body.appendChild(a); a.click(); a.remove(); return; }
  try {
    const ext = (/\.([a-z0-9]{1,5})$/i.exec(name) || [])[0];
    const h = await showSaveFilePicker({ suggestedName: name, ...(ext ? { types: [{ description: 'ফাইল', accept: { '*/*': [ext] } }] } : {}) });
    const w = await h.createWritable();
    const t = new SegDownload({ url: cur.url, name: h.name || name, size: cur.size, segments: 8, writable: w }); taskEl(t); t.start();
  } catch (e) { if (e.name !== 'AbortError') $('#err').textContent = e.message; }
};
