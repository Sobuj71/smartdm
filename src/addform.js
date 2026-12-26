// "নতুন ডাউনলোড" ফর্মের বাড়তি অংশ (মূল জানালার ডায়ালগ আর আলাদা জানালা দুটোতেই চলে):
// ক্যাটাগরি (নিজের বানানোসহ), সেভের ফোল্ডার ও ডিস্কে খালি জায়গা, বিবরণ, কানেকশন ও স্পিড সীমা, স্পিড মিটার।
(function () {
  const q = (s) => document.querySelector(s);
  const T = (x) => (window.I18N ? I18N.t(x) : x);
  const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? (b < 100 ? 1 : 0) : 0) + ' ' + u[i]; };
  const DIR = { video: 'Video', music: 'Music', document: 'Documents', program: 'Programs', compressed: 'Compressed', image: 'Images', other: 'General' };
  const join = (b, n) => b + (b.includes('\\') ? '\\' : '/') + n;
  let baseDir = '', curDir = '', manual = false, cats = [], saved = {}, samples = [], seq = 0, freeSeq = 0;

  const catKey = () => q('#cat').value;
  const isCustom = (k) => k.startsWith('u:');
  function showPath() {
    const name = q('#fname').value.trim();
    q('#dir').value = name && !q('#isVideo').checked ? join(curDir, name) : curDir; q('#dir').title = q('#dir').value;
  }
  async function showFree() {
    const my = ++freeSeq; const dir = curDir; const f = await dm.freeSpace(dir); if (my !== freeSeq) return;
    const drive = /^([A-Za-z]):/.exec(dir);
    q('#free').textContent = f ? `ডিস্কে খালি: ${fmt(f)}${drive ? ` (${drive[1].toUpperCase()}: ড্রাইভ)` : ''}` : '';
  }
  function applyDir() {
    const k = catKey();
    if (!manual) curDir = saved[k] || join(baseDir, isCustom(k) ? k.slice(2) : DIR[k] || DIR.other);
    q('#remember').checked = !!saved[k];
    showPath(); showFree();
  }
  function fillCats(select) {
    const s = q('#cat'), keep = select || s.value;
    [...s.querySelectorAll('option[data-u]')].forEach((o) => o.remove());
    for (const c of cats) { const o = document.createElement('option'); o.value = 'u:' + c.name; o.dataset.u = '1'; o.textContent = '🏷 ' + c.name; s.appendChild(o); }
    s.value = [...s.options].some((o) => o.value === keep) ? keep : 'other';
  }
  function catList() {
    const box = q('#catList'); box.textContent = '';
    for (const c of cats) {
      const chip = document.createElement('span'); chip.className = 'catchip'; chip.textContent = c.name + (c.ext ? ` (${c.ext})` : '');
      const x = document.createElement('button'); x.type = 'button'; x.textContent = '✕'; x.title = 'এই ক্যাটাগরি মুছুন';
      x.onclick = async () => { cats = cats.filter((v) => v.name !== c.name); delete saved['u:' + c.name]; await dm.setOpt({ categories: cats, catDirs: saved }); fillCats(); catList(); applyDir(); };
      chip.appendChild(x); box.appendChild(chip);
    }
  }
  async function addCat() {
    const name = q('#catName').value.replace(/[<>:"/\\|?*\x00-\x1f]/g, '').replace(/[. ]+$/, '').trim().slice(0, 30);
    if (!name) { q('#catName').focus(); return; }
    const ext = q('#catExt').value.toLowerCase().split(/[\s,.]+/).filter(Boolean).join(',');
    const o = await dm.setOpt({ categories: [...cats.filter((c) => c.name.toLowerCase() !== name.toLowerCase()), { name, ext }] });
    cats = o.categories || []; q('#catName').value = ''; q('#catExt').value = ''; q('#catForm').hidden = true;
    fillCats('u:' + name); manual = false; applyDir();
  }

  // ===== স্পিড মিটার ও ঢেউ =====
  function draw(bps) {
    samples.push(bps); if (samples.length > 24) samples.shift();
    const max = Math.max(1, ...samples), flat = samples.every((v) => !v);
    const pts = (amp, shift) => Array.from({ length: 48 }, (_, k) => {
      const v = flat ? 0 : (samples[Math.floor(k / 48 * samples.length)] || 0) / max;
      return (k ? 'L' : 'M') + (k / 47 * 120).toFixed(1) + ' ' + (24 - Math.sin(k / 3.4 + shift) * amp * (0.25 + 0.75 * v) * Math.sin(Math.PI * k / 47)).toFixed(1);
    }).join(' ');
    q('#wave').innerHTML = `<path class="w1" d="${pts(flat ? 3 : 18, samples.length / 2)}"/><path class="w2" d="${pts(flat ? 2 : 12, samples.length / 2 + 2.4)}"/>`;
    // কাঁটা: ২০ MB/s-কে পুরো ধরে বর্গমূল স্কেল, যাতে কম গতিও চোখে পড়ে
    const part = Math.min(100, Math.round(Math.sqrt(bps / (20 * 1048576)) * 100));
    q('#spdArc').style.strokeDasharray = `${part} 100`; q('#spdArc').style.opacity = part ? 1 : 0; // শূন্যে গোল মাথার বিন্দু যেন না থাকে
    const [n, u] = bps ? fmt(bps).split(' ') : ['—', 'MB'];
    q('#spdNum').textContent = n; q('#spdUnit').textContent = u + '/s';
  }
  function stopSpeed() { seq++; if (dm.speedStop) dm.speedStop(); }
  function resetSpeed() { stopSpeed(); samples = []; draw(0); samples = []; }
  dm.onSpeedSample((v) => draw(v));

  const F = {
    async reset() {
      manual = false;
      const s = await dm.settings(); baseDir = s.defaultDir; cats = (s.opt && s.opt.categories) || []; saved = { ...((s.opt && s.opt.catDirs) || {}) };
      fillCats('other'); q('#catForm').hidden = true; q('#catName').value = ''; q('#catExt').value = '';
      q('#note').value = ''; q('#note').rows = 1; fillSets((s.opt && s.opt.headerSets) || ''); q('#noCert').checked = false; q('#conns').value = '0'; q('#spdLim').value = '0'; q('#spdCustom').hidden = true; q('#spdCustom').value = '';
      q('#conns').options[0].textContent = `ডিফল্ট (${s.maxSegments})`;
      q('#startNow').checked = true; q('#resBadge').hidden = true; const tb = q('#tbRes'); if (tb) tb.hidden = true;
      setMore(localStorage.getItem('addMore') === '1'); resetSpeed(); applyDir(); F.sync();
    },
    dir: () => curDir,
    setDir(d) { manual = true; curDir = d; showPath(); showFree(); },
    category(k) { q('#cat').value = k; manual = false; applyDir(); },
    // ফাইলের নাম থেকে ক্যাটাগরি: আগে নিজের বানানো ক্যাটাগরির এক্সটেনশন, না মিললে সাধারণ ধরন
    auto(name, builtin) {
      const ext = (/\.([a-z0-9]{1,8})$/i.exec(name || '') || [, ''])[1].toLowerCase();
      const c = ext && cats.find((v) => v.ext.split(',').includes(ext));
      q('#cat').value = c ? 'u:' + c.name : builtin; applyDir();
    },
    showPath,
    // নতুন লিংক যাচাই শুরু: আগের ফলাফল সরানো
    checking() { q('#resBadge').hidden = true; const tb = q('#tbRes'); if (tb) tb.hidden = true; resetSpeed(); },
    // যাচাই শেষ: রিজিউম ব্যাজ আর এই লিংকের গতি মাপা
    async probed(url, from, v) {
      q('#resBadge').hidden = !v.resumable; const tb = q('#tbRes'); if (tb) tb.hidden = !v.resumable;
      showPath();
      if (/text\/html/i.test(v.ct || '') || !(v.size > 0)) return;
      const my = ++seq; const r = await dm.speedTest(url, from); if (my === seq && r && r.bps) draw(r.bps);
    },
    // "পরে ডাউনলোড" খোলা থাকলে "সাথে সাথে শুরু" অর্থহীন
    sync() { const later = !q('#schedRow').hidden; q('#startNow').disabled = later; q('#startNow').parentElement.classList.toggle('dis', later); },
    payload(later) {
      const k = catKey(), sel = q('#spdLim').value;
      return { headerText: q('#hdrText').value, insecure: q('#noCert').checked, note: q('#note').value.trim(), category: isCustom(k) ? k.slice(2) : '', maxSegments: +q('#conns').value || 0,
        limit: sel === 'custom' ? Math.max(0, +q('#spdCustom').value || 0) : +sel || 0, paused: !later && !q('#startNow').checked };
    },
    async remember() {
      stopSpeed();
      const k = catKey(), want = q('#remember').checked ? curDir : undefined;
      if (saved[k] === want) return;
      if (want) saved[k] = want; else delete saved[k];
      await dm.setOpt({ catDirs: saved });
    },
    stop: stopSpeed,
  };

  // সেভ করা header সেট: "[নাম]" লাইনের নিচের লাইনগুলো
  function fillSets(text) {
    const sets = [];
    for (const line of String(text).split(/\r?\n/)) {
      const m = /^\s*\[(.+)\]\s*$/.exec(line);
      if (m) sets.push({ name: m[1], lines: [] }); else if (sets.length && line.trim()) sets[sets.length - 1].lines.push(line);
    }
    const sel = q('#hdrSet'); sel.textContent = ''; sel.hidden = !sets.length;
    sel.add(new Option(T('সেট বাছুন'), ''));
    sets.forEach((x) => sel.add(new Option(x.name, x.lines.join('\n'))));
    sel.onchange = () => { q('#hdrText').value = sel.value; };
    q('#hdrText').value = '';
  }

  // কম লাগে এমন অপশন (লগইন, বিবরণ, কানেকশন, স্পিড) "আরও অপশন"-এ; খোলা রাখলে পরের বারও খোলা থাকে
  function setMore(on) { q('#moreBox').hidden = !on; const b = q('#btnMore'); b.textContent = on ? 'কম অপশন ▴' : 'আরও অপশন ▾'; b.setAttribute('aria-expanded', String(on)); }
  q('#btnMore').onclick = () => { const on = q('#moreBox').hidden; setMore(on); localStorage.setItem('addMore', on ? '1' : '0'); };
  q('#cat').onchange = () => { manual = false; applyDir(); };
  q('#btnCatAdd').onclick = () => { q('#catForm').hidden = !q('#catForm').hidden; if (!q('#catForm').hidden) { catList(); q('#catName').focus(); } };
  q('#catOk').onclick = addCat;
  for (const id of ['#catName', '#catExt']) q(id).addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); addCat(); } });
  q('#btnNote').onclick = () => { q('#note').rows = q('#note').rows === 1 ? 3 : 1; q('#note').focus(); };
  q('#spdLim').onchange = () => { q('#spdCustom').hidden = q('#spdLim').value !== 'custom'; if (!q('#spdCustom').hidden) q('#spdCustom').focus(); };
  window.AddForm = F;
})();
