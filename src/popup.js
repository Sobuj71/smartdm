// ডাউনলোড চলার জানালা: ট্যাব, স্ট্যাট কার্ড, কানেকশন ম্যাপ ও টেবিল
const id = new URLSearchParams(location.search).get('id');
const $ = (s) => document.getElementById(s);
const T = (x) => (window.I18N ? I18N.t(x) : x);
const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 2 : 0) + ' ' + u[i]; };
const hms = (s) => { s = Math.round(s); const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), x = s % 60; return h ? `${h}:${String(m).padStart(2, '0')}:${String(x).padStart(2, '0')}` : m ? `${m}:${String(x).padStart(2, '0')}` : `${x} ${T('সেকেন্ড')}`; };
const kb = (b) => Math.round((b || 0) / 1024).toLocaleString('en-US') + ' KB';
let last = null, closing = false, wasDone = false, hidden = localStorage.getItem('popDetails') !== '1';
const spark = new Array(40).fill(0);

// ট্যাব
document.querySelectorAll('.tab').forEach((t) => (t.onclick = () => showTab(t.dataset.t)));
function showTab(k) { document.querySelectorAll('.tab').forEach((x) => x.classList.toggle('on', x.dataset.t === k)); ['status', 'limit', 'finish', 'conns'].forEach((p) => ($('p-' + p).hidden = p !== k)); if (k === 'conns') { document.body.classList.remove('auto'); asked = 0; dm.resizeSelf(FULL); } else if (k === 'status') { asked = 0; fit(); } else document.body.classList.remove('auto'); }

function segMap(el, v) {
  if (!v.segs || !v.segs.length) { el.innerHTML = `<i style="left:0;width:${v.percent.toFixed(1)}%"></i>`; return; }
  el.innerHTML = v.segs.map(([a, w, d]) => `<i class="${d >= 1 ? 'd' : ''}" style="left:${(a * 100).toFixed(2)}%;width:${(w * d * 100).toFixed(2)}%"></i><u style="left:${(a * 100).toFixed(2)}%"></u>`).join('');
}
function render(v) {
  last = v;
  const done = v.status === 'done', active = v.status === 'downloading';
  const name = v.filename || T('নাম নির্ধারণ হচ্ছে…');
  const pct = v.percent || 0;
  $('ttl').textContent = `${pct.toFixed(1)}% — SmartDM — ${name}`;
  $('url').textContent = v.url || ''; $('url').title = v.url || '';
  $('ext').textContent = (v.type === 'video' && !/\.\w+$/.test(name) ? 'VID' : ((name.split('.').pop() || 'FILE').slice(0, 4))).toUpperCase();
  const st = done ? T('সম্পন্ন') : v.status === 'error' ? T('ত্রুটি') : v.status === 'paused' ? T('বিরতি দেওয়া আছে') : v.status === 'queued' ? T('অপেক্ষায়…') : v.status === 'scheduled' ? T('শিডিউল') : v.status === 'waiting' ? T('অপেক্ষা') : (v.type === 'video' ? T('ভিডিও নামছে…') : v.type === 'live' ? `${T('রেকর্ড হচ্ছে')} ${hms(v.secs || 0)}` : v.type === 'torrent' && !v.speed ? T('পিয়ার খোঁজা হচ্ছে…') : T('ডেটা আসছে…'));
  $('stTxt').textContent = st; $('dot').style.background = done ? 'var(--ok)' : v.status === 'error' ? 'var(--danger)' : active ? 'var(--accent)' : 'var(--muted)';
  const conns = v.conns || (active && v.type !== 'torrent' ? 1 : 0);
  $('connPill').textContent = `${conns} ${T('কানেকশন চালু')}` + (v.type === 'torrent' && active ? ` • ${v.seeds || 0} ${T('সিডার')}` : ''); $('connPill2').textContent = `${v.segs ? v.segs.length : conns} ${T('কানেকশন')}`;
  $('cSize').textContent = v.size ? fmt(v.size) : T('অজানা'); $('cSize2').textContent = v.size ? v.size.toLocaleString('en-US') + ' বাইট' : '';
  $('cDone').textContent = fmt(v.downloaded); $('cPct').textContent = `(${pct.toFixed(2)}%)`;
  $('cRate').textContent = active ? fmt(v.speed) + '/s' : '—';
  $('cEta').textContent = done ? '0' : active && v.eta ? hms(v.eta) : '—';
  $('cRes').textContent = v.type === 'video' || v.type === 'torrent' || v.type === 'ftp' ? T('হ্যাঁ') : v.type === 'live' ? T('না') : v.resumable ? T('হ্যাঁ') : v.size ? T('না') : '—';
  showOrb(v, name);
  const msg = $('msg'); msg.className = 'msg'; msg.textContent = '';
  if (done && v.check && !v.check.ok) { msg.textContent = T('হ্যাশ মেলেনি'); msg.classList.add('err'); }
  else if (done) { msg.textContent = T('সম্পন্ন') + ' — ' + (v.dir || '') + (v.check ? ' • ' + T('হ্যাশ মিলেছে') : ''); msg.classList.add('ok'); }
  else if (v.status === 'error') { msg.textContent = v.error || T('ত্রুটি হয়েছে'); msg.classList.add('err'); }
  else if (v.status === 'waiting') msg.textContent = v.error || '';
  $('bPause').hidden = done; $('pauseTxt').textContent = active || v.status === 'queued' || v.status === 'waiting' ? (v.type === 'live' ? T('রেকর্ড থামান') : T('বিরতি')) : T('আবার চালু');
  $('bPause').querySelector('path').setAttribute('d', active || v.status === 'queued' || v.status === 'waiting' ? 'M8 5v14M16 5v14' : 'M7 5l12 7-12 7z');
  $('bOpen').hidden = !done; $('bCancel').hidden = done; $('bLimit').hidden = done;
  segMap($('segmap'), v); segMap($('segmap2'), v);
  const segs = v.segInfo || [];
  $('ctab').innerHTML = segs.length ? segs.map((g, k) => `<tr><td>${k + 1}</td><td>${kb(g.d)}</td><td>${g.spd ? fmt(g.spd) + '/s' : '—'}</td><td><i class="s ${g.done ? 'd' : g.spd ? '' : 'w'}"></i>${g.done ? T('শেষ') : g.spd ? T('ডেটা আসছে…') : active ? T('অপেক্ষায়…') : T('থেমে আছে')}</td></tr>`).join('')
    : `<tr><td>1</td><td>${kb(v.downloaded)}</td><td>${active ? fmt(v.speed) + '/s' : '—'}</td><td><i class="s ${done ? 'd' : ''}"></i>${st}</td></tr>`;
  let pos = 0;
  $('ctab2').innerHTML = segs.map((g, k) => { const r = `<tr><td>${k + 1}</td><td>${kb(pos)}</td><td>${g.len ? kb(g.len) : '—'}</td><td>${kb(g.d)}</td><td>${g.spd ? fmt(g.spd) + '/s' : '—'}</td><td><i class="s ${g.done ? 'd' : g.spd ? '' : 'w'}"></i>${g.done ? T('শেষ') : g.spd ? T('ডেটা আসছে…') : T('অপেক্ষায়…')}</td></tr>`; pos += g.len; return r; }).join('');
  requestAnimationFrame(fit);
  $('lNow').textContent = v.limit ? `${T('এখনকার সীমা')}: ${Math.round(v.limit / 1024)} KB/s` : T('এখন কোনো সীমা নেই');
  if (done && !wasDone) {
    wasDone = true;
    if ($('oFile').checked) dm.openFile(id); else if ($('oFolder').checked) dm.openFolder(id);
    if ($('auto').checked && !closing) { closing = true; setTimeout(() => window.close(), orb.introLeft(performance.now()) + 2600); }
  }
}
// গিলে-ফেলা অ্যানিমেশন (orb.js)। প্রতিটা ডাউনলোডে গেলার দৃশ্য একবারই চলে।
const orb = new DownloadOrb($('orb'));
let orbOn = false, orbRaf = 0;
function showOrb(v, name) {
  const done = v.status === 'done';
  if (!orbOn && (v.filename || v.status === 'error')) {
    orbOn = true;
    const ate = JSON.parse(localStorage.getItem('orbAte') || '[]');
    const fresh = !done && v.status !== 'error' && !ate.includes(id);
    if (fresh) localStorage.setItem('orbAte', JSON.stringify([...ate.slice(-199), id]));
    orb.start(performance.now(), fresh);
  }
  orb.set({ name, ext: $('ext').textContent, pct: v.percent || 0, status: v.status, known: !!(v.size || v.percent), doneText: T('সম্পন্ন'),
    info: `${fmt(v.downloaded)}${v.size ? ' / ' + fmt(v.size) : ''}${v.status === 'downloading' ? ' • ' + fmt(v.speed) + '/s' : ''}` });
  const css = getComputedStyle(document.body); orb.ink = css.getPropertyValue('--ink').trim() || orb.ink; orb.muted = css.getPropertyValue('--muted').trim() || orb.muted;
  if (orbOn && !orbRaf) orbRaf = requestAnimationFrame(orbFrame);
}
// জানালা লুকানো বা ছোট করা থাকলে requestAnimationFrame নিজেই থেমে যায়; স্থির অবস্থাতেও লুপ থামে
function orbFrame(now) {
  orbRaf = 0;
  if ($('p-status').hidden) return;
  orb.draw(now);
  if (!orb.settled(now)) orbRaf = requestAnimationFrame(orbFrame);
}
function tickSpark() {
  if (last && orbOn && !orbRaf) orbRaf = requestAnimationFrame(orbFrame);
  spark.push(last && last.status === 'downloading' ? last.speed || 0 : 0); spark.shift();
  const max = Math.max(1, ...spark);
  $('spark').innerHTML = `<path d="${spark.map((v, k) => (k ? 'L' : 'M') + (k / (spark.length - 1) * 120).toFixed(1) + ' ' + (24 - v / max * 22).toFixed(1)).join(' ')}"/>`;
  drawGraph(max);
  if (last) fit(); // ভাষা, থিম বা বার্তা বদলে উচ্চতা বদলালে
}
// বড় গ্রাফ ও গোল মিটার (ডার্ক/লাইট থিমে দেখা যায়)
let peak = 0;
function drawGraph(max) {
  const line = spark.map((v, k) => (k ? 'L' : 'M') + (k / (spark.length - 1) * 240).toFixed(1) + ' ' + (86 - v / max * 76).toFixed(1)).join(' ');
  $('graph').innerHTML = [22, 44, 66].map((y) => `<line x1="0" x2="240" y1="${y}" y2="${y}"/>`).join('') + `<path class="area" d="${line} L240 90 L0 90 Z"/><path class="lnn" d="${line}"/>`;
  const now = spark[spark.length - 1]; peak = Math.max(peak, now);
  $('gArc').style.strokeDasharray = `${peak ? Math.round(now / peak * 100) : 0} 100`; $('gArc').style.opacity = now ? 1 : 0;
  const [n, u] = now ? fmt(now).split(' ') : ['0', 'KB'];
  $('gNum').textContent = n; $('gUnit').textContent = u + '/s';
}
setInterval(tickSpark, 500);
// জানালার উচ্চতা ভেতরের জিনিসের মাপে, যাতে নিচে ফাঁকা না থাকে। "বিস্তারিত" খোলা থাকলে সর্বোচ্চ FULL, তার বেশি হলে তালিকা স্ক্রল হয়।
const FULL = 580;
let asked = 0;
function fit() {
  const body = document.body;
  if ($('p-status').hidden) { body.classList.remove('auto'); return; } // অন্য ট্যাবে মাপ বদলায় না
  body.classList.add('auto');
  const last = hidden ? document.querySelector('#p-status .btns') : $('details');
  const need = Math.ceil(last.getBoundingClientRect().bottom + 10), h = Math.min(need, FULL);
  if (need > FULL) body.classList.remove('auto');
  if (h === asked || Math.abs(h - innerHeight) <= 1) return;
  asked = h; dm.resizeSelf(h);
}
function setHidden(h) { hidden = h; document.body.classList.toggle('short', h); $('details').hidden = h; $('hideTxt').textContent = h ? T('বিস্তারিত দেখুন') : T('বিস্তারিত লুকান'); asked = 0; fit(); }

$('bPause').onclick = () => { if (!last) return; (last.status === 'downloading' || last.status === 'queued' || last.status === 'waiting') ? dm.pause(id) : dm.resume(id); };
$('bCancel').onclick = async () => { await dm.remove(id, true); window.close(); };
$('bOpen').onclick = () => dm.openFile(id);
$('bClose').onclick = () => window.close(); // শুধু জানালা বন্ধ, ডাউনলোড চলতে থাকে
$('bFolder').onclick = () => dm.openFolder(id);
$('bLimit').onclick = () => showTab('limit');
$('bHide').onclick = () => { setHidden(!hidden); localStorage.setItem('popDetails', hidden ? '0' : '1'); };
setHidden(hidden); // আগেরবার "বিস্তারিত" খোলা রাখা হলে বড়, না হলে ছোট
$('bCopy').onclick = () => last && dm.copy(last.url);
$('auto').onchange = () => { if (!$('auto').checked) closing = false; };
$('lApply').onclick = () => dm.itemLimit(id, $('lOn').checked ? +$('lVal').value || 0 : 0);
$('lOn').onchange = () => { if (!$('lOn').checked) dm.itemLimit(id, 0); };
dm.getAfterAll().then((a) => ($('after').value = a));
$('after').onchange = async (e) => { e.target.value = await dm.setAfterAll(e.target.value); };
dm.onUpdate((v) => { if (v.id === id) render(v); });
dm.onRemoved((rid) => { if (rid === id) window.close(); });
dm.list().then((l) => { const v = l.find((x) => x.id === id); if (v) { if (v.limit) { $('lOn').checked = true; $('lVal').value = Math.round(v.limit / 1024); } render(v); } });
dm.settings().then((s) => { SDMTheme.apply(s.opt && s.opt.theme); if (window.I18N) I18N.set((s.opt && s.opt.lang) || 'bn'); });
dm.onTheme((t) => SDMTheme.apply(t)); dm.onLang((l) => window.I18N && I18N.set(l));
