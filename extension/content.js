// ভিডিও পেজে ভাসমান "SmartDM দিয়ে নামান" বাটন + পেজে চলা ভিডিও/অডিওর তালিকা (IDM-এর প্যানেলের মতো)
(function () {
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
  const LABEL = '⬇ SmartDM দিয়ে নামান';
  let btn = null, panel = null, mediaCount = 0, timer = null;
  // এক্সটেনশন Reload/আপডেট হলে পেজে থাকা পুরনো স্ক্রিপ্ট আর কাজ করে না ("Extension context invalidated")।
  // তখন ত্রুটি না ছুড়ে বাটনে পেজ রিফ্রেশ করতে বলা হয়।
  const live = () => { try { return !!(chrome.runtime && chrome.runtime.id); } catch (e) { return false; } };
  function stale() { if (timer) { clearInterval(timer); timer = null; } closePanel(); if (btn) btn.textContent = '↻ পেজটা রিফ্রেশ করুন'; }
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
  const flash = (t) => { btn.textContent = t; setTimeout(() => (btn.textContent = LABEL), 2500); };
  const done = (r) => flash(r && r.ok ? '✔ পাঠানো হয়েছে' : '! SmartDM অ্যাপ চালু করুন');
  function closePanel() { if (panel) { panel.remove(); panel = null; } }
  function showPanel(list) {
    closePanel();
    panel = document.createElement('div');
    panel.style.cssText = 'position:fixed;right:16px;bottom:136px;z-index:2147483647;width:320px;max-height:320px;overflow:auto;background:#fff;color:#1d2433;border-radius:12px;box-shadow:0 8px 28px #0006;font:13px "Segoe UI","Nirmala UI",sans-serif;padding:6px';
    const row = (txt, sub, fn) => { const d = document.createElement('div'); d.style.cssText = 'padding:8px 10px;border-radius:8px;cursor:pointer;display:flex;gap:8px;align-items:center'; d.onmouseenter = () => (d.style.background = '#eaf1ff'); d.onmouseleave = () => (d.style.background = ''); const a = document.createElement('span'); a.textContent = txt; a.style.cssText = 'flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap'; const b = document.createElement('span'); b.textContent = sub; b.style.cssText = 'color:#667;font-size:11px;flex:none'; d.append(a, b); d.onclick = () => { closePanel(); fn(); }; panel.appendChild(d); };
    const ICON = { video: '🎬', audio: '🎵', stream: '📡' };
    list.slice(0, 10).forEach((m) => row(`${ICON[m.kind] || '🎬'} ${m.name}`, m.kind === 'stream' ? 'স্ট্রিম' : fmt(m.size),
      () => ask(m.kind === 'stream' ? { type: 'video', url: m.url, referrer: location.href } : { type: 'file', url: m.url, filename: '', referrer: location.href }, done)));
    row('🌐 পুরো পেজ থেকে ভিডিও খুঁজুন (yt-dlp)', '', () => ask({ type: 'video', url: location.href, referrer: location.href }, done));
    document.documentElement.appendChild(panel);
  }
  function ensure() {
    const has = SITES.test(location.href) || document.querySelector('video') || mediaCount > 0;
    if (!has) { if (btn) btn.style.display = 'none'; closePanel(); return; }
    if (!btn) {
      btn = document.createElement('button');
      btn.textContent = LABEL;
      btn.style.cssText = 'position:fixed;right:16px;bottom:90px;z-index:2147483647;padding:10px 14px;border:0;border-radius:24px;background:#1a56db;color:#fff;font:600 14px "Segoe UI","Nirmala UI",sans-serif;cursor:pointer;box-shadow:0 4px 14px #0005';
      btn.onclick = () => {
        if (panel) return closePanel();
        if (SITES.test(location.href)) return ask({ type: 'video', url: location.href, referrer: location.href }, done);
        ask({ type: 'media' }, (list) => {
          if (list && list.length) return showPanel(list);
          const v = document.querySelector('video');
          const direct = v && v.currentSrc && /^https?:/.test(v.currentSrc);
          ask(direct ? { type: 'file', url: v.currentSrc, referrer: location.href } : { type: 'video', url: location.href, referrer: location.href }, done);
        });
      };
      document.documentElement.appendChild(btn);
    }
    btn.style.display = 'block';
  }
  try { chrome.runtime.onMessage.addListener((msg) => { if (msg.type === 'mediaFound') { mediaCount = msg.count; ensure(); } }); } catch (e) { /* পুরনো স্ক্রিপ্ট */ }
  let lastHref = location.href;
  ensure();
  timer = setInterval(() => { if (!live()) return stale(); if (location.href !== lastHref) { lastHref = location.href; mediaCount = 0; closePanel(); } ensure(); }, 2000);
})();
