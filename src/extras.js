// নতুন সুবিধার পর্দার অংশ (মূল জানালা আর "নতুন ডাউনলোড" জানালা দুটোতেই চলে):
// সাবটাইটেল, পুরো প্লেলিস্ট, ডেটার হিসাব ও দৈনিক সীমা, ফোন থেকে লিংক।
(function () {
  const q = (s, r) => (r || document).querySelector(s);
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const fmt = (b) => { if (!b) return '0 B'; const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? (b < 10 ? 2 : 1) : 0) + ' ' + u[i]; };
  const el = (html) => { const t = document.createElement('template'); t.innerHTML = html.trim(); return t.content.firstChild; };
  const S = { subs: false, playlist: null, langs: new Set(), audio: '', cut: null };
  const secs = (s) => { s = String(s || '').trim(); return /^\d+$|^\d{1,2}(:\d{1,2}){1,2}$/.test(s) ? s.split(':').reduce((t, p) => t * 60 + +p, 0) : -1; };
  const langName = (code) => { const c = code.replace(/-orig$/, ''); try { return new Intl.DisplayNames([window.I18N && I18N.lang === 'en' ? 'en' : 'bn'], { type: 'language' }).of(c) || code; } catch (e) { return code; } };
  const X = {};

  // ===== নতুন ডাউনলোড: সাবটাইটেল আর প্লেলিস্ট =====
  function box() {
    let b = q('#sdmxBox'); const vbox = q('#vbox');
    if (!b && vbox) { b = el('<div id="sdmxBox" class="sdmx"></div>'); vbox.appendChild(b); }
    return b;
  }
  X.reset = () => { S.subs = false; S.playlist = null; S.langs.clear(); S.audio = ''; S.cut = null; const b = q('#sdmxBox'); if (b) b.remove(); const d = q('#doAdd'); if (d) d.hidden = false; const t = q('#vthumb'); if (t) t.hidden = false; const lb = q('#vbox > .muted'); if (lb) lb.hidden = false; };
  X.opts = () => ({ subs: S.langs.size > 0, subLangs: [...S.langs], audioLang: S.audio,
    cut: S.cut ? { from: secs(S.cut.from.value), to: secs(S.cut.to.value) } : null });

  // একটা ভিডিওর তথ্য আসার পর: সাবটাইটেলের বাছাই, আর লিংকে প্লেলিস্ট থাকলে "পুরো প্লেলিস্ট" বোতাম
  X.videoExtras = async (v, url, ctx) => {
    const b = box(); if (!b) return; b.innerHTML = '';
    S.langs.clear(); S.audio = ''; S.cut = null;
    if (v.audioTracks && v.audioTracks.length) {
      const row = el(`<div class="frow sdmx-row"><span class="lbl">অডিওর ভাষা</span><select id="sdmxAudio" class="in mini"><option value="">মূল অডিও</option>${v.audioTracks.map((t) => `<option value="${esc(t.lang)}">${esc(langName(t.lang))} (${esc(t.lang)})</option>`).join('')}</select></div>`);
      row.querySelector('select').onchange = (e) => { S.audio = e.target.value; };
      b.appendChild(row);
    }
    if (v.subTracks && v.subTracks.length) {
      const row = el(`<div class="sdmx-row"><div class="muted">সাবটাইটেল (আলাদা .srt ফাইল)</div><div class="sdmx-subs">${v.subTracks.map((t) => `<label class="chk"><input type="checkbox" value="${esc(t.lang)}"> <span>${esc(langName(t.lang))}</span>${t.auto ? ' <small class="muted">স্বয়ংক্রিয়</small>' : ''}</label>`).join('')}</div></div>`);
      row.onchange = (e) => { if (e.target.checked) S.langs.add(e.target.value); else S.langs.delete(e.target.value); };
      b.appendChild(row);
    }
    if (!v.live && v.duration) {
      const hms = (s) => (s >= 3600 ? Math.floor(s / 3600) + ':' + String(Math.floor(s / 60) % 60).padStart(2, '0') : String(Math.floor(s / 60))) + ':' + String(Math.floor(s % 60)).padStart(2, '0');
      const row = el(`<div class="sdmx-row"><label class="chk"><input type="checkbox" id="sdmxCut"> শুধু একটা অংশ নামান</label><div class="frow" id="sdmxCutRow" hidden><span class="lbl">শুরু</span><input id="sdmxFrom" class="in w80" value="0:00"><span class="lbl">শেষ</span><input id="sdmxTo" class="in w80" value="${hms(Math.floor(v.duration))}"></div></div>`);
      row.querySelector('#sdmxCut').onchange = (e) => { const on = e.target.checked; row.querySelector('#sdmxCutRow').hidden = !on; S.cut = on ? { from: row.querySelector('#sdmxFrom'), to: row.querySelector('#sdmxTo') } : null; };
      b.appendChild(row);
    }
    const pl = await dm.isPlaylist(url);
    if (pl && pl.any) {
      const btn = el('<button class="btn ghost sdmx-row" type="button">▤ এই ভিডিওর পুরো প্লেলিস্ট দেখুন</button>');
      btn.onclick = () => X.playlist(url, ctx);
      b.appendChild(btn);
    }
  };

  // পুরো প্লেলিস্ট: তালিকা, মান বাছাই, সব একসাথে কিউতে বা এখনই
  const PQ = [['', 'সেরা'], ['h1080', '1080p'], ['h720', '720p'], ['h480', '480p'], ['h360', '360p'], ['mp3', 'MP3 (গান)']];
  X.playlist = async (url, ctx) => {
    const vbox = q('#vbox'); if (!vbox) return;
    vbox.hidden = false; const b = box(); if (!b) return;
    b.innerHTML = '<div class="muted sdmx-row">প্লেলিস্টের ভিডিওর তালিকা আনা হচ্ছে…</div>';
    if (ctx && ctx.onlyPlaylist) { q('#vtitle').textContent = ''; q('#vmeta').textContent = ''; q('#vthumb').hidden = true; q('#vchips').innerHTML = ''; const lb = q('#vbox > .muted'); if (lb) lb.hidden = true; const d = q('#doAdd'); if (d) d.hidden = true; }
    const r = await dm.playlistInfo(url);
    if (!r.ok) { b.innerHTML = `<div class="err sdmx-row">${esc(r.error)}</div>`; return; }
    const p = r.v; S.playlist = p; let fmtSel = '';
    if (ctx && ctx.onlyPlaylist) { q('#vtitle').textContent = p.title || 'প্লেলিস্ট'; q('#vmeta').textContent = [p.uploader, p.count + 'টা ভিডিও'].filter(Boolean).join(' • '); }
    const more = p.total > p.count ? ` (মোট ${p.total}টার প্রথম ${p.count}টা)` : '';
    b.innerHTML = `<div class="sdmx-pl"><div class="sdmx-plh"><b>${esc(p.title || 'প্লেলিস্ট')}</b><span class="muted">${p.count}টা ভিডিও${more}</span></div>
      <div class="sdmx-list">${p.entries.slice(0, 200).map((e, k) => `<div><span class="muted">${k + 1}.</span> ${esc(e.title || e.url)}</div>`).join('')}</div>
      <div class="muted" style="margin:8px 0 4px">সব ভিডিওর মান</div><div class="chips sdmx-q">${PQ.map(([f, l], k) => `<div class="chip${k === 0 ? ' on' : ''}" data-f="${f}">${l}</div>`).join('')}</div>
      <label class="chk sdmx-row"><input type="checkbox" id="sdmxPlQueue"> কিউতে রাখুন (শিডিউলারের সময়ে শুরু হবে, যেমন রাতে)</label>
      <div class="dfoot"><div class="grow"></div><button class="btn green" type="button" id="sdmxPlAdd">সব ${p.count}টা নামান ⬇</button></div><div class="err" id="sdmxPlErr"></div></div>`;
    b.querySelector('.sdmx-q').onclick = (e) => { const c = e.target.closest('.chip'); if (!c) return; b.querySelectorAll('.sdmx-q .chip').forEach((x) => x.classList.toggle('on', x === c)); fmtSel = c.dataset.f; };
    q('#sdmxPlAdd').onclick = async () => {
      q('#sdmxPlAdd').disabled = true;
      const res = await dm.addMany(p.entries.map((e) => ({ url: e.url })), { video: true, format: fmtSel || null, dir: ctx && ctx.dir ? ctx.dir() : undefined, queue: q('#sdmxPlQueue').checked });
      if (res.errs && res.errs.length) { q('#sdmxPlErr').textContent = `${res.n}টা যোগ হয়েছে, ${res.errs.length}টা হয়নি`; q('#sdmxPlAdd').disabled = false; return; }
      if (ctx && ctx.close) ctx.close();
    };
  };
  X.isPlaylistOnly = async (url) => { try { const r = await dm.isPlaylist(url); return !!(r && r.only); } catch (e) { return false; } };

  // ===== মূল জানালা: ডেটার হিসাব আর ফোন থেকে লিংক =====
  function mainWindow() {
    const side = q('#side'), anchor = q('#btnSet2'); if (!side || !anchor) return;
    const w = el(`<button class="side-link sdmx-usage" id="sdmxUsage" title="ডেটার হিসাব ও দৈনিক সীমা"><svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/></svg><span><b id="sdmxToday">আজ —</b><small id="sdmxMonth"></small><i class="sdmx-cap"><i id="sdmxCapBar"></i></i></span></button>`);
    const ph = el(`<button class="side-link" id="sdmxPhone" title="একই Wi-Fi-র ফোন বা পিসির সাথে ফাইল দেওয়া-নেওয়া"><svg class="i" viewBox="0 0 24 24" aria-hidden="true"><rect x="7" y="2" width="10" height="20" rx="2"/><path d="M11 18h2"/></svg><span>ফাইল পাঠানো</span><em class="badge" id="sdmxPhoneOn" hidden>চালু</em></button>`);
    side.insertBefore(w, anchor); side.insertBefore(ph, anchor);
    document.body.appendChild(el(`<dialog id="sdmxDlgUsage" class="glass"><div class="dhead">ডেটার হিসাব ও দৈনিক সীমা</div>
      <div class="sdmx-tiles"><div class="tile"><span>আজ নামানো</span><b id="sdmxUT">0</b></div><div class="tile"><span>এই মাসে</span><b id="sdmxUM">0</b></div><div class="tile"><span>আজকের সীমা</span><b id="sdmxUC">নেই</b></div></div>
      <div class="muted" style="margin:12px 0 8px">মোবাইল হটস্পট বা কম MB-এর প্যাকেজে চালালে দিনের একটা সীমা দিন। সীমা শেষ হলে সব ডাউনলোড থেমে যাবে, পরের দিন নিজে আবার চালু হবে।</div>
      <div class="chips4" id="sdmxCapChips"><button class="btn" data-m="0">সীমা নেই</button><button class="btn" data-m="500">500 MB</button><button class="btn" data-m="1024">1 GB</button><button class="btn" data-m="2048">2 GB</button><button class="btn" data-m="5120">5 GB</button></div>
      <div class="frow"><span class="lbl">দৈনিক সীমা (MB)</span><input id="sdmxCapVal" class="in" type="number" min="0" step="100"></div>
      <div class="dfoot"><div class="grow"></div><button class="btn ghost" id="sdmxUClose">বন্ধ</button><button class="btn green" id="sdmxUSave">সেভ</button></div></dialog>`));
    // পপ-আপ নয়, ডাউনলোড তালিকার জায়গায় পুরো পেজ
    document.body.appendChild(el(`<dialog id="sdmxAsk" class="glass"><div class="dhead">ফোন কানেক্ট করতে চায়</div><div><b id="sdmxAskName"></b></div>
      <div class="muted" style="margin:10px 0">Accept করলে এই পিসি থেকে ফোনের ছবি, ভিডিও, গান, অ্যাপ ও ডকুমেন্ট দেখা ও নামানো যাবে, আর ফোন এখানে ফাইল পাঠাতে পারবে। দেওয়া-নেওয়া শেষ হলে সংযোগ নিজে বন্ধ হবে। নিজের ফোন না হলে Refuse করুন।</div>
      <div class="dfoot"><div class="grow"></div><button class="btn ghost" id="sdmxRefuse">Refuse</button><button class="btn green" id="sdmxAccept">Accept</button></div></dialog>`));
    q('#shell').appendChild(el(`<section id="sdmxPage" hidden><div class="sdmx-wrap"><div class="sdmx-phead"><button class="btn ghost" id="sdmxPhClose">← ডাউনলোড তালিকা</button><h2>ফাইল পাঠানো</h2></div>
      <div class="muted">একই Wi-Fi বা হটস্পটে থাকা ফোন আর পিসির মধ্যে ফাইল দেওয়া-নেওয়া। ইন্টারনেট বা MB লাগে না।</div>
      <div id="sdmxLink" hidden>
        <div class="sdmx-closed"><div><b id="sdmxLinkName"></b><small class="muted">ফোনের ছবি, ভিডিও, গান, অ্যাপ আর ডকুমেন্ট এখান থেকেই দেখুন আর নামান। নেওয়া শেষ হলে সংযোগ নিজে বন্ধ হয়।</small></div><button class="btn green" id="sdmxLinkSend">ফাইল পাঠান</button><button class="btn ghost" id="sdmxLinkEnd">সংযোগ কাটুন</button></div>
        <div class="sdmx-linkbar" id="sdmxLinkBar" hidden><div class="sdmx-bar"><i></i></div><small></small></div>
        <div class="sdmx-modes" id="sdmxKinds"><button class="btn green" data-k="photos">ছবি</button><button class="btn ghost" data-k="videos">ভিডিও</button><button class="btn ghost" data-k="music">গান</button><button class="btn ghost" data-k="apps">অ্যাপ</button><button class="btn ghost" data-k="docs">ডকুমেন্ট</button><button class="btn ghost" data-k="files">SmartDM ফাইল</button></div>
        <div class="frow"><button class="btn ghost" id="sdmxSelAll">সব বাছুন</button><button class="btn ghost" id="sdmxReload">আবার দেখুন</button><span class="grow"></span><span class="muted" id="sdmxSelCount"></span><button class="btn green" id="sdmxGet" disabled>নামান</button></div>
        <div class="muted" id="sdmxGridNote"></div>
        <div class="sdmx-grid" id="sdmxGrid"></div>
        <div class="frow"><span class="grow"></span><button class="btn ghost" id="sdmxMore" hidden>আরও দেখুন</button></div>
      </div>
      <div class="sdmx-modes"><button class="btn green" id="sdmxModeRecv">নিন</button><button class="btn ghost" id="sdmxModeSend">পাঠান</button></div>
      <div id="sdmxRecv">
        <div class="sdmx-closed" id="sdmxClosed" hidden><div><b>সব ফাইল এসে গেছে। সংযোগ বন্ধ।</b><small class="muted">আবার ফাইল নিতে চাইলে চাপুন। লিংক নেওয়া চালুই আছে।</small></div><button class="btn green" id="sdmxAgain">আবার নিন</button></div>
        <div class="sdmx-panels" id="sdmxIn"></div>
        <div class="frow"><label class="chk"><input type="checkbox" id="sdmxPhOn"> নেওয়া চালু রাখুন</label><span class="grow"></span><span class="muted" id="sdmxPhState"></span></div>
        <div id="sdmxPhBody" hidden><div class="sdmx-ph"><div id="sdmxQr" class="sdmx-qr"></div><div><div class="muted">ফোনের SmartDM-এ নিচের "শেয়ার" ট্যাব → "পাঠান" → ফাইল বাছুন → "QR স্ক্যান করে যুক্ত করুন"। স্ক্যান না হলে ঠিকানা আর কোড লিখুন:</div>
          <div class="sdmx-kv"><span>পিসির ঠিকানা</span><b id="sdmxPhAddr"></b></div><div class="sdmx-kv"><span>কোড</span><b id="sdmxPhCode"></b></div>
          <button class="btn ghost" id="sdmxPhNew" style="margin-top:8px">নতুন কোড (আগের ফোনগুলো আর পাঠাতে পারবে না)</button></div></div>
          <div class="warn" style="margin-top:12px">${dm.platform === 'win32' ? 'ফোন পিসি না পেলে: Windows Security → Firewall & network protection → Allow an app through firewall-এ SmartDM-এর Private আর Public দুটো ঘরেই টিক আছে কিনা দেখুন।' : 'ফোন পিসি না পেলে: কম্পিউটারের ফায়ারওয়ালে SmartDM-কে ঢুকতে দিন।'}</div>
          <div class="muted" style="margin-top:10px"><span>ফাইল জমা হবে:</span> <b id="sdmxInDir"></b></div></div>
      </div>
      <div id="sdmxSend" hidden>
        <div class="sdmx-panels" id="sdmxOut"></div>
        <div class="frow" id="sdmxCancelRow" hidden><span class="grow"></span><button class="btn ghost" id="sdmxCancel">পাঠানো বাতিল করুন</button></div>
        <div class="sdmx-drop" id="sdmxDrop">ফাইল বা ফোল্ডার টেনে এনে এখানে ছাড়ুন</div>
        <div class="frow"><button class="btn" id="sdmxPick">ফাইল বাছুন</button><button class="btn ghost" id="sdmxPickDir">ফোল্ডার বাছুন</button><button class="btn ghost" id="sdmxPickClear">বাছা বাদ দিন</button><span class="grow"></span><span class="muted" id="sdmxPicked"></span></div>
        <div class="muted" style="margin-top:12px">যে ফোন বা পিসিতে পাঠাবেন সেখানে "নিন" চালু করুন। তারপর খুঁজুন চেপে বাছুন, অথবা ঠিকানা লিখুন, আর সেখানে দেখানো কোড দিন।</div>
        <div id="sdmxSaved" hidden><div class="muted" style="margin-top:10px">আগের যন্ত্র (এক বা একাধিকে টিক দিন; টিক দিলে নিচের ঠিকানা-কোড লাগে না)</div><div class="sdmx-devs" id="sdmxDevs"></div></div>
        <div class="frow" style="margin-top:8px"><button class="btn ghost" id="sdmxFind">কাছের যন্ত্র খুঁজুন</button><span class="sdmx-found" id="sdmxFound"></span></div>
        <div class="frow"><span class="lbl">ঠিকানা</span><input id="sdmxToAddr" class="in" placeholder="192.168.0.5:6801"></div>
        <div class="frow"><span class="lbl">কোড</span><input id="sdmxToCode" class="in" maxlength="12"></div>
        <div class="frow"><span class="grow"></span><button class="btn green" id="sdmxSendGo">পাঠান</button></div>
        <div class="frow"><textarea id="sdmxText" class="in" rows="2" maxlength="20000" placeholder="মেসেজ, লিংক বা নম্বর লিখুন"></textarea><button class="btn ghost" id="sdmxTextGo">লেখা পাঠান</button></div>
      </div>
      <div class="sdmx-hist"><div class="frow"><b>আগের দেওয়া-নেওয়া</b><span class="grow"></span><button class="btn ghost" id="sdmxHistClear">মুছুন</button></div><div class="sdmx-chips" id="sdmxChips"></div><div class="sdmx-chat" id="sdmxChat"></div></div>
      <div class="err" id="sdmxPhErr"></div></div></section>`));

    let usage = null;
    const refresh = async () => {
      usage = await dm.usage();
      q('#sdmxToday').textContent = 'আজ ' + fmt(usage.today);
      q('#sdmxMonth').textContent = 'এই মাসে ' + fmt(usage.month) + (usage.cap ? ` • সীমা ${fmt(usage.cap)}` : '');
      q('#sdmxCapBar').style.width = usage.cap ? Math.min(100, usage.today / usage.cap * 100).toFixed(0) + '%' : '0';
      q('#sdmxUsage').classList.toggle('full', !!usage.capReached);
    };
    refresh(); setInterval(refresh, 4000);
    const capText = (u) => (u.cap ? fmt(u.cap) + (u.capReached ? ' (শেষ)' : '') : 'নেই');
    w.onclick = async () => { await refresh(); q('#sdmxUT').textContent = fmt(usage.today); q('#sdmxUM').textContent = fmt(usage.month); q('#sdmxUC').textContent = capText(usage); q('#sdmxCapVal').value = Math.round(usage.cap / 1048576); q('#sdmxDlgUsage').showModal(); };
    q('#sdmxCapChips').onclick = (e) => { const b = e.target.closest('[data-m]'); if (b) q('#sdmxCapVal').value = b.dataset.m; };
    q('#sdmxUClose').onclick = () => q('#sdmxDlgUsage').close();
    q('#sdmxUSave').onclick = async () => { await dm.setCap(Math.max(0, +q('#sdmxCapVal').value || 0)); await refresh(); q('#sdmxDlgUsage').close(); };

    const page = q('#sdmxPage');
    const showPage = (on) => { const ac = q('#sdmxAccess'); if (ac && on) { ac.hidden = true; q('#sdmxAccBtn').classList.remove('on'); } page.hidden = !on; q('#pane').hidden = on; ph.classList.toggle('on', on); };
    const showPhone = (st) => {
      q('#sdmxPhOn').checked = st.enabled; q('#sdmxPhoneOn').hidden = !st.running || st.closed; q('#sdmxPhBody').hidden = !st.enabled || st.closed || !q('#sdmxLink').hidden;
      q('#sdmxClosed').hidden = !st.closed;
      q('#sdmxPhState').textContent = st.enabled ? (st.running ? (st.closed ? 'ফাইল নেওয়া বন্ধ' : 'চালু আছে') : 'চালু হয়নি') : 'বন্ধ আছে';
      q('#sdmxPhErr').textContent = st.error || (st.enabled && !st.addrs.length ? 'এই পিসি কোনো Wi-Fi বা LAN-এ যুক্ত নেই।' : '');
      q('#sdmxPhAddr').textContent = st.addrs.length ? st.addrs.map((a) => a + ':' + st.port).join('  /  ') : '—';
      q('#sdmxPhCode').textContent = st.code.replace(/(.{4})/, '$1-');
      if (st.enabled && window.qrcode) { const qr = qrcode(0, 'M'); qr.addData(st.pair); qr.make(); q('#sdmxQr').innerHTML = qr.createSvgTag({ cellSize: 4, margin: 2, scalable: true }); }
    };
    dm.phone().then(showPhone);
    dm.onShareState(async () => showPhone(await dm.phone()));
    ph.onclick = async () => { showPhone(await dm.phone()); showPage(true); await update(); };
    q('#sdmxAgain').onclick = async () => showPhone(await dm.shareReopen());
    q('#navs').addEventListener('click', (e) => { if (e.target.closest('.nav')) showPage(false); });
    q('#sdmxPhOn').onchange = async (e) => showPhone(await dm.phoneSet(e.target.checked));
    q('#sdmxPhNew').onclick = async () => showPhone(await dm.phoneNewCode());

    // ===== পাঠান / নিন =====
    const mode = (send) => {
      q('#sdmxRecv').hidden = send; q('#sdmxSend').hidden = !send; q('#sdmxPhErr').textContent = '';
      q('#sdmxModeRecv').className = 'btn ' + (send ? 'ghost' : 'green'); q('#sdmxModeSend').className = 'btn ' + (send ? 'green' : 'ghost');
    };
    q('#sdmxModeRecv').onclick = () => mode(false); q('#sdmxModeSend').onclick = () => mode(true);
    // ===== অগ্রগতির কার্ড =====
    // লেখাগুলো আলাদা টুকরোয়, যাতে ভাষা বদলালে অনুবাদ হয়
    const node = (tag, cls, text) => { const n = document.createElement(tag); if (cls) n.className = cls; if (text != null) n.textContent = text; return n; };
    const clock = (sec) => { sec = Math.max(0, Math.round(sec)); const h = Math.floor(sec / 3600), m = Math.floor(sec % 3600 / 60); return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(sec % 60).padStart(2, '0'); };
    const bar = (pct, cls) => { const b = node('div', 'sdmx-bar' + (cls ? ' ' + cls : '')), i = node('i'); i.style.width = pct + '%'; b.appendChild(i); return b; };
    const pair = (label, value) => { const p = node('span', 'sdmx-pair'); p.append(node('small', '', label), node('b', '', value)); return p; };
    const card = (t) => {
      const fin = t.finished, bad = fin && t.failed > 0;
      const c = node('div', 'sdmx-card' + (fin ? (bad ? ' bad' : ' good') : ''));
      const head = node('div', 'sdmx-head'), left = node('div', 'sdmx-title');
      left.append(node('b', '', fin ? (bad ? (t.cancelled ? 'বাতিল করা হয়েছে' : 'কিছু ফাইল হয়নি') : t.dir === 'in' ? 'সব ফাইল এসে গেছে' : 'সব ফাইল গেছে') : t.dir === 'in' ? 'ফাইল নেওয়া হচ্ছে' : 'ফাইল পাঠানো হচ্ছে'));
      if (t.peer) left.append(node('small', '', t.peer));
      head.append(left, node('span', 'sdmx-pct', t.percent + '%'));
      const stats = node('div', 'sdmx-stats');
      stats.append(pair(t.dir === 'in' ? 'এসেছে' : 'গেছে', fmt(t.done) + ' / ' + fmt(t.total)), pair('ফাইল', t.ok + ' / ' + t.files.length));
      if (fin) stats.append(pair('সময় লেগেছে', clock(t.elapsed / 1000)), pair('গড় গতি', fmt(t.average) + '/s'));
      else stats.append(pair('গতি', t.speed ? fmt(t.speed) + '/s' : '—'), pair('বাকি সময়', t.speed ? clock(t.eta) : '—'));
      c.append(head, bar(t.percent), stats);
      const list = node('div', 'xf-list');
      for (const f of t.files.slice(0, 100)) {
        const r = node('div', 'xf-row ' + f.state), line = node('div', 'xf-line');
        const n = node('span', 'xf-name', f.name); n.title = f.name;
        const st = f.state === 'done' ? '✔ ' + fmt(f.size) : f.state === 'failed' ? '✖ হয়নি' : f.state === 'waiting' ? 'অপেক্ষায়' : f.size && f.done >= f.size ? 'সেভ হচ্ছে…' : fmt(f.done) + ' / ' + fmt(f.size);
        line.append(n, node('small', '', st)); r.appendChild(line);
        if (f.state === 'running') r.appendChild(bar(f.size ? Math.min(100, f.done / f.size * 100) : 0, 'thin'));
        if (t.dir === 'in' && f.path && f.state === 'done') { r.classList.add('open'); r.dataset.path = f.path; }
        list.appendChild(r);
      }
      c.appendChild(list);
      return c;
    };
    const drawn = new WeakMap();
    const panels = (box, sessions) => {
      const show = sessions.filter((t, i) => i === 0 || !t.finished);
      const key = JSON.stringify(show.map((t) => [t.id, t.done, t.speed, t.eta, t.finished, t.files.map((f) => f.state)]));
      if (drawn.get(box) === key) return; // শেষ হওয়া কার্ড বারবার না আঁকা, যাতে ক্লিক ফসকে না যায়
      drawn.set(box, key);
      const top = box.querySelector('.xf-list'), y = top ? top.scrollTop : 0;
      box.replaceChildren(...show.map(card));
      const now = box.querySelector('.xf-list'); if (now) now.scrollTop = y;
    };
    const update = async () => {
      if (page.hidden) return;
      const l = await dm.shareLists();
      panels(q('#sdmxIn'), l.incoming); panels(q('#sdmxOut'), l.outgoing);
      q('#sdmxCancelRow').hidden = !l.outgoing.some((t) => !t.finished);
      q('#sdmxInDir').textContent = l.dir;
      // যুক্ত ফোনের সাথে চলতে থাকা বা সদ্য শেষ দেওয়া-নেওয়া, তালিকার ওপরেই
      const t = [...l.incoming, ...l.outgoing].filter((x) => x.peer && x.peer === phoneName).sort((a, b) => a.finished - b.finished)[0];
      const lb = q('#sdmxLinkBar'); lb.hidden = !t;
      if (t) {
        lb.querySelector('i').style.width = t.percent + '%';
        const head = t.finished ? (t.failed ? 'কিছু ফাইল হয়নি' : t.dir === 'in' ? 'সব ফাইল এসে গেছে' : 'সব ফাইল গেছে') : t.dir === 'in' ? 'ফাইল নেওয়া হচ্ছে' : 'ফাইল পাঠানো হচ্ছে';
        const small = lb.querySelector('small');
        small.replaceChildren(node('span', '', head), node('span', '', ' • ' + t.percent + '% • ' + t.ok + ' / ' + t.files.length));
      }
    };
    setInterval(update, 500);

    // ===== যুক্ত ফোন =====
    const chosen = new Map();
    let kind = 'photos', items = [], total = 0, turn = 0, phoneName = null, running = 0;
    const waiting = [];
    const pump = () => {
      while (running < 4 && waiting.length) {
        const { box, k, id, t } = waiting.shift();
        if (t !== turn) continue;
        running++;
        dm.linkThumb(k, id).then((src) => { if (src && box.isConnected) { const im = document.createElement('img'); im.alt = ''; im.src = src; box.replaceChildren(im); } }).finally(() => { running--; pump(); });
      }
    };
    const seen = new IntersectionObserver((list) => { for (const e of list) if (e.isIntersecting) { seen.unobserve(e.target); waiting.push(e.target.job); } pump(); });
    const count = () => {
      let size = 0; for (const f of chosen.values()) size += f.size;
      q('#sdmxSelCount').textContent = chosen.size ? chosen.size + 'টা বাছাই • ' + fmt(size) : '';
      q('#sdmxGet').disabled = !chosen.size;
    };
    const tile = (f) => {
      const b = node('button', 'sdmx-tile' + (chosen.has(f.id) ? ' on' : '')), pic = node('span', 'sdmx-pic', (f.name.split('.').pop() || '?').slice(0, 4).toUpperCase());
      b.title = f.name;
      b.append(pic, node('span', 'sdmx-tname', f.name), node('small', '', fmt(f.size)));
      b.onclick = () => { if (chosen.has(f.id)) chosen.delete(f.id); else chosen.set(f.id, f); b.classList.toggle('on', chosen.has(f.id)); count(); };
      pic.job = { box: pic, k: kind, id: f.id, t: turn }; if (kind !== 'music') seen.observe(pic);
      return b;
    };
    const load = async (more) => {
      if (!more) { turn++; items = []; chosen.clear(); waiting.length = 0; q('#sdmxGrid').replaceChildren(); q('#sdmxMore').hidden = true; count(); }
      const t = turn;
      q('#sdmxGridNote').textContent = 'আনা হচ্ছে…';
      const r = await dm.linkList(kind, items.length);
      if (t !== turn) return;
      if (!r.ok) { q('#sdmxGridNote').textContent = 'ফোন থেকে তালিকা আসেনি। ফোনে SmartDM খোলা রেখে "আবার দেখুন" চাপুন।'; return; }
      q('#sdmxGridNote').textContent = r.denied ? (kind === 'docs' ? 'ফোনের SmartDM-এ "পিসিকে ডকুমেন্ট দেখার অনুমতি দিন" চেপে অনুমতি চালু করুন, তারপর "আবার দেখুন" চাপুন।' : 'ফোনে অনুমতি দেওয়া হয়নি। ফোনে অনুমতি দিয়ে "আবার দেখুন" চাপুন।')
        : !r.total ? 'এখানে কিছু নেই।' : kind === 'apps' ? '.apks ফাইল ফোনে বসাতে SAI-এর মতো অ্যাপ লাগে।' : '';
      total = r.total; items = items.concat(r.items);
      q('#sdmxGrid').append(...r.items.map(tile));
      q('#sdmxMore').hidden = items.length >= total || !r.items.length;
    };
    const showLink = async () => {
      const st = await dm.linkState(), dlg = q('#sdmxAsk');
      if (st.ask) {
        q('#sdmxAskName').textContent = st.ask.name + ' (' + st.ask.ip + ')'; dlg.dataset.id = st.ask.id;
        if (!dlg.open) dlg.showModal();
      } else if (dlg.open) dlg.close();
      const name = st.phone ? st.phone.name : null;
      q('#sdmxLink').hidden = !name;
      showPhone(await dm.phone()); // যুক্ত থাকলে QR লুকানো
      if (name === phoneName) return;
      phoneName = name;
      if (!name) { turn++; return; }
      q('#sdmxLinkName').textContent = '📱 ' + name;
      if (page.hidden) showPage(true);
      load(false); await update();
    };
    dm.onShareState(showLink); showLink();
    const answer = (yes) => dm.linkAnswer(q('#sdmxAsk').dataset.id, yes);
    q('#sdmxAccept').onclick = () => answer(true);
    q('#sdmxRefuse').onclick = () => answer(false);
    q('#sdmxKinds').onclick = (e) => {
      const b = e.target.closest('[data-k]'); if (!b) return;
      kind = b.dataset.k;
      for (const x of q('#sdmxKinds').children) x.className = 'btn ' + (x === b ? 'green' : 'ghost');
      load(false);
    };
    q('#sdmxReload').onclick = () => load(false);
    q('#sdmxMore').onclick = () => load(true);
    q('#sdmxSelAll').onclick = () => {
      const all = items.length && items.every((f) => chosen.has(f.id));
      for (const [n, b] of [...q('#sdmxGrid').children].entries()) { if (all) chosen.delete(items[n].id); else chosen.set(items[n].id, items[n]); b.classList.toggle('on', !all); }
      count();
    };
    q('#sdmxGet').onclick = async () => {
      const list = [...chosen.values()];
      chosen.clear(); for (const b of q('#sdmxGrid').children) b.classList.remove('on'); count();
      q('#sdmxPhErr').textContent = '';
      const r = await dm.linkGet(kind, list);
      q('#sdmxPhErr').textContent = r.ok ? '' : (ERR[r.error] || ERR.unreachable);
    };
    q('#sdmxLinkSend').onclick = async () => { q('#sdmxPhErr').textContent = ''; mode(true); const r = await dm.linkSend(); q('#sdmxPhErr').textContent = r.ok ? '' : (ERR[r.error] || ERR.unreachable); };
    q('#sdmxLinkEnd').onclick = () => dm.linkEnd();
    q('#sdmxIn').onclick = (e) => { const r = e.target.closest('[data-path]'); if (r) dm.shareShow(r.dataset.path); };
    q('#sdmxCancel').onclick = () => dm.shareCancel();
    // ফাইল বা মেসেজ আসা শুরু হলে পর্দাটা নিজে খোলে (অন্য কোনো জানালা খোলা না থাকলে)
    dm.onShareIncoming(async () => {
      if (page.hidden) { if (document.querySelector('dialog[open]:not(#sdmxTake)')) return; showPhone(await dm.phone()); showPage(true); }
      mode(false); await update(); page.scrollTop = 0;
    });
    const picked = (names) => { q('#sdmxPicked').textContent = names.length ? '✔ ' + names.length : ''; q('#sdmxPicked').title = names.join('\n'); };
    q('#sdmxPickDir').onclick = async () => picked(await dm.sharePick(false, true));
    // টেনে আনা ফাইল/ফোল্ডার: শেয়ারের পাতার যেকোনো জায়গায় ছাড়া যায়
    const drop = q('#sdmxDrop');
    page.addEventListener('dragover', (e) => { if (![...e.dataTransfer.types].includes('Files')) return; e.preventDefault(); e.stopPropagation(); drop.classList.add('over'); });
    page.addEventListener('dragleave', () => drop.classList.remove('over'));
    page.addEventListener('drop', async (e) => { if (!e.dataTransfer.files.length) return; e.preventDefault(); e.stopPropagation(); drop.classList.remove('over'); mode(true); picked(await dm.shareDrop(e.dataTransfer.files)); });
    const ticked = new Set();
    const devices = async (list) => {
      list = list || await dm.shareDevices();
      for (const n of [...ticked]) if (!list.some((d) => d.name === n)) ticked.delete(n);
      q('#sdmxSaved').hidden = !list.length;
      q('#sdmxDevs').replaceChildren(...list.map((d) => {
        const l = node('label', 'chk sdmx-dev'), c = document.createElement('input'), x = node('button', 'sdmx-x', '✕');
        c.type = 'checkbox'; c.checked = ticked.has(d.name);
        c.onchange = () => { if (c.checked) ticked.add(d.name); else ticked.delete(d.name); };
        x.title = 'ভুলে যান'; x.onclick = async (e) => { e.preventDefault(); devices(await dm.shareForget(d.name)); };
        l.append(c, node('span', '', d.name), x);
        return l;
      }));
    };
    const targets = () => (ticked.size ? [...ticked].map((saved) => ({ saved })) : [{ addr: q('#sdmxToAddr').value, code: q('#sdmxToCode').value }]);
    // আগের দেওয়া-নেওয়া: যন্ত্র বাছলে শুধু তার সাথে কথাবার্তার মতো
    let peerPick = '', histKey = '';
    const history = async () => {
      const list = await dm.shareHistory();
      const key = JSON.stringify([peerPick, list.length, list.length && list[list.length - 1].time]);
      if (key === histKey) return; histKey = key;
      const peers = [...new Set(list.map((e) => e.peer).filter(Boolean))];
      if (!peers.includes(peerPick)) peerPick = '';
      q('#sdmxChips').replaceChildren(...(peers.length > 1 ? ['', ...peers] : []).map((p) => {
        const b = node('button', 'btn ' + (p === peerPick ? 'green' : 'ghost'), p || 'সব'); b.onclick = () => { peerPick = p; history(); }; return b;
      }));
      const box = q('#sdmxChat');
      box.replaceChildren(...list.filter((e) => !peerPick || e.peer === peerPick).slice(-100).map((e) => {
        const m = node('div', 'sdmx-msg ' + e.dir + (e.ok ? '' : ' bad'));
        m.appendChild(node('small', '', (e.dir === 'in' ? '⬇ ' : '⬆ ') + (e.peer || '') + ' • ' + new Date(e.time).toLocaleString('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })));
        if (e.kind === 'text') {
          const b = node('button', 'btn ghost', 'কপি'); b.onclick = async () => { await dm.shareCopy(e.text); b.textContent = 'কপি হয়েছে'; };
          m.append(node('div', 'sdmx-text', e.text), b);
        } else {
          m.appendChild(node('div', 'sdmx-text', '📄 ' + e.name + ' • ' + fmt(e.size)));
          if (e.path) { m.classList.add('open'); m.onclick = () => dm.shareShow(e.path); }
        }
        if (!e.ok) m.appendChild(node('small', '', '✖ হয়নি'));
        return m;
      }));
      box.scrollTop = box.scrollHeight;
    };
    q('#sdmxHistClear').onclick = async () => { await dm.shareHistoryClear(); history(); };
    setInterval(() => { if (!page.hidden) history(); }, 1500);
    ph.addEventListener('click', () => { devices(); history(); });
    devices(); history();
    q('#sdmxPick').onclick = async () => picked(await dm.sharePick(false));
    q('#sdmxPickClear').onclick = async () => picked(await dm.sharePick(true));
    q('#sdmxFind').onclick = async () => {
      const box = q('#sdmxFound'); box.textContent = 'খোঁজা হচ্ছে…';
      const list = await dm.shareFind();
      box.textContent = list.length ? '' : 'কিছু পাওয়া যায়নি, ঠিকানা লিখুন';
      for (const d of list) {
        const b = document.createElement('button'); b.className = 'btn'; b.textContent = d.name;
        b.onclick = () => { q('#sdmxToAddr').value = d.addr; q('#sdmxToCode').focus(); };
        box.appendChild(b);
      }
    };
    const ERR = { declined: 'অন্য যন্ত্র ফাইল নেয়নি।', code: 'কোড মেলেনি। অন্য যন্ত্রে দেখানো কোডটা দিন।', unreachable: 'যন্ত্রটা পাওয়া যায়নি। দুটো একই Wi-Fi-তে আছে কিনা আর সেখানে "নিন" চালু কিনা দেখুন।', nofile: 'আগে ফাইল বাছুন।', old: 'অন্য যন্ত্রের SmartDM পুরনো। সেটা আপডেট করুন।', some: 'কিছু ফাইল যায়নি। আবার পাঠান চাপুন।', busy: 'আগের পাঠানো এখনো চলছে।', closed: 'অন্য যন্ত্রে সংযোগ বন্ধ হয়ে গেছে। সেখানে "আবার নিন" চাপতে বলুন।', cancelled: 'পাঠানো বাতিল করা হয়েছে।' };
    q('#sdmxSendGo').onclick = async () => {
      q('#sdmxPhErr').textContent = '';
      const r = await dm.shareSend(targets());
      q('#sdmxPhErr').textContent = r.ok ? (NOTE[r.note] || '') : (ERR[r.error] || ERR.unreachable);
      if (r.ok) picked([]);
      devices(); history();
    };
    q('#sdmxTextGo').onclick = async () => {
      const text = q('#sdmxText').value.trim(); if (!text) return;
      q('#sdmxPhErr').textContent = '';
      const linked = await dm.shareLinkTarget();
      const r = await dm.shareText(linked && !ticked.size && !q('#sdmxToAddr').value ? [linked] : targets(), text);
      q('#sdmxPhErr').textContent = r.ok ? '' : (ERR[r.error] || ERR.unreachable);
      if (r.ok) q('#sdmxText').value = '';
      devices(); history();
    };
    const NOTE = { more: 'একবারে ২০০০টা ফাইল যায়; বাকিগুলো পরের বারে পাঠান।', flat: 'অন্য যন্ত্রের SmartDM পুরনো, তাই ফোল্ডার ছাড়া শুধু ফাইলগুলো গেছে।' };
    q('#sdmxPhClose').onclick = () => showPage(false);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', mainWindow); else mainWindow();
  // তালিকায় শেষ হওয়া ফাইলের আসল ছবি/আইকন (ভিডিওর দৃশ্য, ছবি, প্রোগ্রামের আইকন); না পেলে আগের রঙিন ঘর
  const icons = new Map(), asked = new Set();
  X.icon = (i, rerender) => {
    if (i.status !== 'done') return '';
    if (icons.has(i.id)) { const d = icons.get(i.id); return d ? `<div class="ficon${i.type === 'video' || /\.(mp4|mkv|webm|mov|avi|m4v|jpe?g|png|gif|webp)$/i.test(i.filename || '') ? ' pic' : ''}"><img src="${d}" alt=""></div>` : ''; }
    if (!asked.has(i.id) && window.dm && dm.thumb) { asked.add(i.id); dm.thumb(i.id).then((d) => { icons.set(i.id, d || null); if (d && rerender) rerender(); }).catch(() => icons.set(i.id, null)); }
    return '';
  };
  window.SDMX = X;
})();
