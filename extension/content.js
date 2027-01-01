// ভিডিও পেজে ভাসমান "SmartDM দিয়ে নামান" বাটন + পেজে চলা ভিডিও/অডিওর তালিকা (IDM-এর প্যানেলের মতো)
(function () {
  // Chrome Web Store-এর কপিতে (build/webstore-pack.js এটাকে true করে) YouTube-এ এক্সটেনশন কিছুই দেখায় না
  const STORE_BUILD = false;
  if (STORE_BUILD && /(^|\.)(youtube\.com|youtube-nocookie\.com|youtu\.be)$/i.test(location.hostname)) return;
  // পেজের সব লিংক (IDM-এর "Download All") — ফ্রেমের ভেতরেও কাজ করে
  chrome.runtime.onMessage.addListener((msg, sender, reply) => {
    if (msg.type !== 'links') return;
    if (window.top !== window) return; // শুধু মূল পেজ উত্তর দেবে
    const seen = new Set(), out = [];
    const add = (u, text) => { try { u = new URL(u, location.href).href; } catch (e) { return; } if (!/^https?:/i.test(u) || seen.has(u)) return; seen.add(u); out.push({ url: u, text: (text || '').trim().slice(0, 120) }); };
    document.querySelectorAll('a[href]').forEach((a) => add(a.getAttribute('href'), a.textContent));
    document.querySelectorAll('img[src],video[src],audio[src],source[src]').forEach((e) => add(e.getAttribute('src'), e.getAttribute('alt') || ''));
    reply(out.slice(0, 5000));
  });
  if (window.top !== window) return;
  const SITES = /(youtube\.com\/watch|youtu\.be\/|youtube\.com\/shorts|facebook\.com\/.*(videos|watch|reel)|fb\.watch|vimeo\.com\/\d|dailymotion\.com\/video|tiktok\.com\/.*video|instagram\.com\/(reel|p)\/|x\.com\/.*status|twitter\.com\/.*status)/i;
  const LABEL = '⬇ এই ভিডিও নামান';
  let btn = null, labelEl = null, panel = null, mediaCount = 0, timer = null;
  // ভাসমান বোতামের পছন্দ: চালু/বন্ধ, কোন সাইটে লুকানো, আর টেনে রাখা জায়গা
  const PREFS = { floatBtn: true, hiddenSites: [], btnPos: null };
  let prefs = { ...PREFS }, ready = false, hiddenFor = '', dragging = false;
  const site = location.hostname;
  const save = (o) => { Object.assign(prefs, o); try { chrome.storage.local.set(o); } catch (e) { /* পুরনো স্ক্রিপ্ট */ } };
  // এক্সটেনশন Reload/আপডেট হলে পেজে থাকা পুরনো স্ক্রিপ্ট আর কাজ করে না ("Extension context invalidated")।
  // তখন ত্রুটি না ছুড়ে বাটনে পেজ রিফ্রেশ করতে বলা হয়।
  const live = () => { try { return !!(chrome.runtime && chrome.runtime.id); } catch (e) { return false; } };
  function stale() { if (timer) { clearInterval(timer); timer = null; } closePanel(); if (labelEl) labelEl.textContent = '↻ পেজটা রিফ্রেশ করুন'; }
  function ask(msg, cb) {
    if (!live()) return stale();
    try {
      chrome.runtime.sendMessage(msg, (r) => {
        let err = null; try { err = chrome.runtime.lastError; } catch (e) { err = e; }
        if (cb) cb(err ? { ok: false, error: err.message } : r);
      });
    } catch (e) { stale(); }
  }
  const fmt = (b) => { if (!b) return ''; const u = ['B', 'KB', 'MB', 'GB']; let i = 0; while (b >= 1024 && i < 3) { b /= 1024; i++; } return b.toFixed(i ? 1 : 0) + ' ' + u[i]; };
  const flash = (t) => { labelEl.textContent = t; place(); setTimeout(() => { labelEl.textContent = LABEL; place(); }, 2500); };
  const done = (r) => flash(r && r.ok ? (r.asked ? '✔ SmartDM-এ খুলেছে' : '✔ পাঠানো হয়েছে') : '! SmartDM অ্যাপ চালু করুন');
  function closePanel() { if (panel) { panel.remove(); panel = null; } }
  function newPanel() {
    closePanel();
    panel = document.createElement('div');
    panel.style.cssText = 'position:fixed;z-index:2147483647;width:320px;max-height:320px;overflow:auto;background:#fff;color:#1d2433;border-radius:12px;box-shadow:0 8px 28px #0006;font:13px "Segoe UI","Nirmala UI",sans-serif;padding:6px;box-sizing:border-box';
    const row = (txt, sub, fn) => { const d = document.createElement('div'); d.style.cssText = 'padding:8px 10px;border-radius:8px;cursor:pointer;display:flex;gap:8px;align-items:center'; d.onmouseenter = () => (d.style.background = '#eaf1ff'); d.onmouseleave = () => (d.style.background = ''); const a = document.createElement('span'); a.textContent = txt; a.style.cssText = 'flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap'; const b = document.createElement('span'); b.textContent = sub; b.style.cssText = 'color:#667;font-size:11px;flex:none'; d.append(a, b); d.onclick = () => { closePanel(); fn(); }; panel.appendChild(d); };
    return row;
  }
  function showPanel() {
    (document.fullscreenElement || document.documentElement).appendChild(panel);
    place();
  }
  // বোতামের × চাপলে: কোথায় আর কতক্ষণের জন্য সরবে
  function showHideMenu() {
    const row = newPanel();
    panel.dataset.menu = '1';
    const hide = (fn) => () => { fn(); ensure(); };
    row('✕ এখন এই পেজে লুকান', '', hide(() => { hiddenFor = location.href; }));
    row('🚫 এই সাইটে আর দেখাবেন না', '', hide(() => save({ hiddenSites: [...new Set([...prefs.hiddenSites, site])] })));
    row('⛔ কোনো সাইটেই দেখাবেন না', '', hide(() => save({ floatBtn: false })));
    const tip = document.createElement('div');
    tip.textContent = 'বোতামটা টেনে যেকোনো জায়গায় সরানো যায়। আবার চালু করতে ব্রাউজারের ওপরে SmartDM আইকনে ক্লিক করুন।';
    tip.style.cssText = 'padding:6px 10px;color:#667;font-size:11px;line-height:1.5;white-space:normal';
    panel.appendChild(tip);
    showPanel();
  }
  function showMedia(list) {
    const row = newPanel();
    const ICON = { video: '🎬', audio: '🎵', stream: '📡' };
    const au = list.filter((x) => x.kind === 'audio').sort((a, b) => (b.size || 0) - (a.size || 0))[0];
    list.slice(0, 10).forEach((m) => row(`${ICON[m.kind] || '🎬'} ${m.name}`, m.kind === 'stream' ? 'স্ট্রিম' : fmt(m.size) + (m.kind === 'video' && au ? ' • সাউন্ডসহ' : ''),
      () => ask(m.kind === 'stream' ? { type: 'video', url: m.url, referrer: location.href } : m.kind === 'video' && au ? { type: 'pair', video: m.url, audio: au.url, referrer: location.href } : { type: 'file', url: m.url, filename: '', referrer: location.href }, done)));
    row('🌐 পুরো পেজ থেকে ভিডিও খুঁজুন', '', () => ask({ type: 'video', url: location.href, referrer: location.href }, done));
    showPanel();
  }
  // সবচেয়ে বড় দেখা যাওয়া ভিডিওর ডান-উপর কোণে বাটন (IDM-এর মতো ভিডিওর পাশে)
  function bigVideo() {
    let best = null, area = 0;
    for (const v of document.querySelectorAll('video')) {
      const r = v.getBoundingClientRect(), a = r.width * r.height;
      if (r.width >= 200 && r.height >= 120 && r.bottom > 0 && r.top < innerHeight && a > area) { best = r; area = a; }
    }
    return best;
  }
  const clamp = (v, max) => Math.min(Math.max(v, 4), Math.max(4, max - 4));
  const viewW = () => document.documentElement.clientWidth || innerWidth;
  const viewH = () => document.documentElement.clientHeight || innerHeight;
  function moveTo(x, y) {
    btn.style.left = clamp(x, viewW() - btn.offsetWidth) + 'px';
    btn.style.top = clamp(y, viewH() - btn.offsetHeight) + 'px';
  }
  // টেনে রাখা জায়গা: ভিডিওর ভেতরে হলে ভিডিওর অনুপাতে, বাইরে হলে পর্দার অনুপাতে মনে রাখা হয়
  function spot(r) {
    const w = btn.offsetWidth, h = btn.offsetHeight, p = prefs.btnPos;
    if (p && p.in === 'video' && r) return [r.left + p.x * (r.width - w), r.top + p.y * (r.height - h)];
    if (p && p.in === 'page') return [p.x * (viewW() - w), p.y * (viewH() - h)];
    if (!r) return [viewW() - w - 16, viewH() - h - 90];
    // শুরুর জায়গা: প্লেয়ারের বোতাম যেন না ঢাকে, তাই ভিডিওর ঠিক ওপরে; জায়গা না থাকলে ভিডিওর ওপরের মাঝখানে
    if (r.top >= h + 10) return [r.right - w, r.top - h - 6];
    return [r.left + (r.width - w) / 2, r.top + 10];
  }
  function remember() {
    const r = bigVideo(), b = btn.getBoundingClientRect();
    const cx = b.left + b.width / 2, cy = b.top + b.height / 2;
    const part = (v, size) => (size > 0 ? Math.min(Math.max(v / size, 0), 1) : 0);
    const inVideo = r && cx >= r.left && cx <= r.right && cy >= r.top && cy <= r.bottom;
    save({ btnPos: inVideo ? { in: 'video', x: part(b.left - r.left, r.width - b.width), y: part(b.top - r.top, r.height - b.height) }
      : { in: 'page', x: part(b.left, viewW() - b.width), y: part(b.top, viewH() - b.height) } });
  }
  function place() {
    if (!btn || btn.style.display === 'none') return;
    const host = document.fullscreenElement || document.documentElement;
    if (btn.parentNode !== host) host.appendChild(btn);
    if (!dragging) moveTo(...spot(bigVideo()));
    if (panel) {
      if (panel.parentNode !== host) host.appendChild(panel);
      const b = btn.getBoundingClientRect(), w = panel.offsetWidth, h = panel.offsetHeight;
      panel.style.left = clamp(b.right - w, viewW() - w) + 'px';
      panel.style.top = clamp(b.bottom + 8 + h > viewH() && b.top - h - 8 >= 0 ? b.top - h - 8 : b.bottom + 8, viewH() - h) + 'px';
    }
  }
  // টেনে সরানো: ৫ পিক্সেলের কম নড়লে সেটা সাধারণ ক্লিক
  function makeDraggable(el) {
    let start = null, moved = false;
    el.addEventListener('pointerdown', (e) => {
      e.stopPropagation();
      if (e.button !== 0) return;
      e.preventDefault(); // পেজের লেখা সিলেক্ট হওয়া আটকায়
      const b = el.getBoundingClientRect();
      start = { x: e.clientX, y: e.clientY, left: b.left, top: b.top }; moved = false;
      try { e.target.setPointerCapture(e.pointerId); } catch (err) { /* ignore */ }
    });
    el.addEventListener('pointermove', (e) => {
      if (!start) return;
      const dx = e.clientX - start.x, dy = e.clientY - start.y;
      if (!moved && Math.hypot(dx, dy) < 5) return;
      if (!moved) { moved = dragging = true; closePanel(); el.style.cursor = 'grabbing'; }
      moveTo(start.left + dx, start.top + dy);
    });
    const end = () => { if (!start) return; start = null; el.style.cursor = 'grab'; if (dragging) { dragging = false; remember(); place(); } };
    el.addEventListener('pointerup', end);
    el.addEventListener('pointercancel', end);
    // টানার পরের ক্লিকে যেন ডাউনলোড শুরু না হয়
    el.addEventListener('click', (e) => { e.preventDefault(); if (moved) { moved = false; e.stopPropagation(); } }, true);
  }
  let raf = 0;
  const placeSoon = () => { if (!raf) raf = requestAnimationFrame(() => { raf = 0; place(); }); };
  addEventListener('scroll', placeSoon, { passive: true, capture: true });
  addEventListener('resize', placeSoon, { passive: true });
  document.addEventListener('fullscreenchange', placeSoon);
  function download() {
    if (panel && !panel.dataset.menu) return closePanel();
    closePanel();
    if (SITES.test(location.href)) return ask({ type: 'video', url: location.href, referrer: location.href }, done);
    ask({ type: 'media' }, (list) => {
      if (list && list.length) return showMedia(list);
      const v = document.querySelector('video');
      const direct = v && v.currentSrc && /^https?:/.test(v.currentSrc);
      ask(direct ? { type: 'file', url: v.currentSrc, referrer: location.href } : { type: 'video', url: location.href, referrer: location.href }, done);
    });
  }
  function create() {
    btn = document.createElement('div');
    btn.style.cssText = 'all:initial;position:fixed;z-index:2147483647;display:flex;align-items:center;border:1px solid rgba(255,255,255,.6);border-radius:20px;background:rgba(47,108,246,.88);backdrop-filter:blur(10px);box-shadow:inset 0 1px 0 rgba(255,255,255,.45),0 4px 14px #0005;opacity:.92;cursor:grab;user-select:none;touch-action:none;white-space:nowrap';
    const part = (text, title, css, fn) => {
      const b = document.createElement('button');
      b.type = 'button'; b.textContent = text; b.title = title;
      b.style.cssText = 'all:initial;cursor:inherit;color:#fff;font:600 13px "Segoe UI","Nirmala UI",sans-serif;' + css;
      b.onclick = fn;
      btn.appendChild(b);
      return b;
    };
    labelEl = part(LABEL, 'ক্লিক করলে নামাবে, টেনে সরানো যায়', 'padding:8px 4px 8px 14px', download);
    part('×', 'বোতামটা লুকান', 'padding:6px 11px 8px 7px;font-size:17px;line-height:1;cursor:pointer', () => { if (panel && panel.dataset.menu) return closePanel(); showHideMenu(); });
    ['mousedown', 'mouseup', 'pointerup', 'dblclick', 'click'].forEach((ev) => btn.addEventListener(ev, (e) => e.stopPropagation())); // ভিডিও প্লেয়ার যেন ক্লিকটা নিয়ে না নেয়
    makeDraggable(btn);
    document.documentElement.appendChild(btn);
  }
  function ensure() {
    if (!ready) return;
    const off = !prefs.floatBtn || prefs.hiddenSites.includes(site) || hiddenFor === location.href;
    const has = !off && (SITES.test(location.href) || document.querySelector('video') || mediaCount > 0);
    if (!has) { if (btn) btn.style.display = 'none'; closePanel(); return; }
    if (!btn) create();
    btn.style.display = 'flex';
    place();
  }
  try { chrome.runtime.onMessage.addListener((msg) => { if (msg.type === 'mediaFound') { mediaCount = msg.count; ensure(); } }); } catch (e) { /* পুরনো স্ক্রিপ্ট */ }
  let lastHref = location.href;
  try {
    chrome.storage.local.get(PREFS, (v) => { Object.assign(prefs, v); ready = true; ensure(); });
    chrome.storage.onChanged.addListener((c, area) => {
      if (area !== 'local') return;
      let changed = false;
      for (const k of Object.keys(PREFS)) if (c[k]) { prefs[k] = c[k].newValue === undefined ? PREFS[k] : c[k].newValue; changed = true; }
      if (!changed) return;
      if (c.floatBtn || c.hiddenSites) hiddenFor = ''; // পপআপ থেকে আবার চালু করলে সাথে সাথে ফিরে আসে
      ensure();
    });
  } catch (e) { ready = true; }
  timer = setInterval(() => { if (!live()) return stale(); if (location.href !== lastHref) { lastHref = location.href; mediaCount = 0; closePanel(); } ensure(); }, 1000);
})();
