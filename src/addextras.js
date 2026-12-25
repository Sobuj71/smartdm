// "নতুন ডাউনলোড" ফর্মে টরেন্ট, লাইভ রেকর্ড, ZIP-এর ভেতরের ফাইল আর হ্যাশ যাচাই (মূল জানালা আর আলাদা জানালা দুটোতেই)
(function () {
  const q = (s) => document.querySelector(s);
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 1 : 0) + ' ' + u[i]; };
  let live = false, seq = 0;
  const isTorrent = (u) => /^magnet:\?/i.test(u || '') || /\.torrent(\?|#|$)/i.test(u || '');
  const X = {
    isTorrent,
    isM3u8: (u) => /^https?:[^?#]*\.m3u8(\?|#|$)/i.test(u || ''),
    reset() { seq++; live = false; q('#liveNote').hidden = true; q('#torNote').hidden = true; q('#zipBox').hidden = true; q('#zipBox').textContent = ''; q('#expHash').value = ''; },
    checking() { seq++; live = false; q('#liveNote').hidden = true; q('#torNote').hidden = true; q('#zipBox').hidden = true; q('#zipBox').textContent = ''; },
    live(on) { live = !!on; q('#liveNote').hidden = !live; },
    torrent() { q('#torNote').hidden = false; },
    payload: (video) => ({ record: video && live, hash: q('#expHash').value.trim() }),
    // যাচাইয়ে ZIP ধরা পড়লে: ভেতরের ফাইল বেছে নেওয়ার সুযোগ
    zip(url, name, from, v, ctx) {
      if (!/\.zip$/i.test(name || '') || !v.resumable) return;
      const box = q('#zipBox'); box.hidden = false;
      box.innerHTML = '<button type="button" class="btn ghost" id="zipShow">🗜 ZIP-এর ভেতরের ফাইল বেছে নিন</button>';
      q('#zipShow').onclick = () => list(url, from, ctx);
    },
  };
  async function list(url, from, ctx) {
    const box = q('#zipBox'), my = ++seq;
    box.innerHTML = '<div class="muted">ZIP-এর ভেতরের তালিকা আনা হচ্ছে…</div>';
    const r = await dm.zipList(url, from); if (my !== seq) return;
    if (!r.ok) { box.innerHTML = `<div class="err">${esc(r.error)}</div>`; return; }
    const all = r.v.entries.slice(0, 2000);
    box.innerHTML = `<div class="frow"><input id="zipFind" class="in" placeholder="ফাইলের নাম খুঁজুন"><button type="button" class="btn ghost" id="zipAll">সব বাছুন</button></div>
      <div class="ziplist">${all.map((e, k) => `<label class="chk"${e.ok ? '' : ' title="পাসওয়ার্ড দেওয়া বা অচেনা ধরনের ফাইল"'}><input type="checkbox" data-k="${k}"${e.ok ? '' : ' disabled'}><span>${esc(e.name)}</span><small class="muted">${fmt(e.usize)}</small></label>`).join('')}</div>
      <div class="dfoot"><span class="muted" id="zipSum"></span><div class="grow"></div><button type="button" class="btn green" id="zipGet" disabled>বাছাই করা ফাইল নামান</button></div><div class="err" id="zipErr"></div>`;
    const picked = () => [...box.querySelectorAll('input[data-k]:checked')].map((c) => all[+c.dataset.k]);
    const sum = () => { const p = picked(); q('#zipSum').textContent = p.length ? `${p.length}টা বাছাই • ${fmt(p.reduce((s, e) => s + e.csize, 0))}` : ''; q('#zipGet').disabled = !p.length; };
    box.querySelector('.ziplist').onchange = sum;
    q('#zipFind').oninput = (e) => { const w = e.target.value.toLowerCase(); box.querySelectorAll('.ziplist label').forEach((l, k) => { l.hidden = !all[k].name.toLowerCase().includes(w); }); };
    q('#zipAll').onclick = () => { box.querySelectorAll('.ziplist label:not([hidden]) input:not(:disabled)').forEach((c) => { c.checked = true; }); sum(); };
    q('#zipGet').onclick = async () => {
      q('#zipGet').disabled = true;
      const res = await dm.zipAdd(url, picked(), { dir: ctx.dir(), referrer: from && from.referrer, cookie: from && from.cookie });
      if (res.errs && res.errs.length) { q('#zipErr').textContent = `${res.n}টা যোগ হয়েছে, ${res.errs.length}টা হয়নি`; return; }
      ctx.close();
    };
  }
  q('#btnTorrentFile').onclick = async () => { const f = await dm.pickTorrent(); if (f) { q('#url').value = f; q('#url').dispatchEvent(new Event('input')); } };
  window.ADDX = X;
})();
