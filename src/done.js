// ডাউনলোড শেষের জানালা (IDM-এর মতো)
const $ = (s) => document.getElementById(s);
const fmt = (b) => { if (!b) return '—'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
function show(d) {
  if (!d) return;
  $('nm').textContent = d.filename; $('nm').title = d.filename;
  $('sz').textContent = fmt(d.size); $('dir').textContent = d.dir; $('dir').title = d.file || d.dir;
  $('url').textContent = d.url; $('url').title = d.url;
  $('ext').textContent = ((d.filename.split('.').pop() || 'FILE').slice(0, 4)).toUpperCase();
  const old = $('pic').querySelector('img'); if (old) old.remove();
  if (d.thumb) { const im = document.createElement('img'); im.src = d.thumb; im.alt = ''; $('pic').appendChild(im); $('ext').hidden = true; } else $('ext').hidden = false;
  $('bFile').disabled = !d.file;
  $('more').hidden = !d.more; $('more').textContent = d.more ? `এর আগে আরও ${d.more}টা ডাউনলোড শেষ হয়েছে, সেগুলো মূল তালিকায় আছে।` : '';
}
const done = async () => { if ($('never').checked) await dm.doneSet(false); window.close(); };
$('bFile').onclick = async () => { await dm.doneOpen('file'); done(); };
$('bFolder').onclick = async () => { await dm.doneOpen('folder'); done(); };
$('bClose').onclick = done;
document.addEventListener('keydown', (e) => { if (e.key === 'Escape') done(); if (e.key === 'Enter') $('bFile').click(); });
// জানালার উচ্চতা লেখার মাপে, নিচে ফাঁকা না রেখে
const dw = document.querySelector('.dw');
new ResizeObserver(() => dm.resizeSelf(Math.ceil(dw.getBoundingClientRect().bottom))).observe(dw);
dm.onDoneInfo(show);
dm.doneInfo().then(show);
dm.settings().then((s) => { SDMTheme.apply(s.opt && s.opt.theme); if (window.I18N) I18N.set((s.opt && s.opt.lang) || 'bn'); });
dm.onTheme((t) => SDMTheme.apply(t));
