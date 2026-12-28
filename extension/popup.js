const $ = (s) => document.querySelector(s);
const fmt = (b) => { if (!b) return ''; const u = ['B', 'KB', 'MB', 'GB']; let i = 0; while (b >= 1024 && i < 3) { b /= 1024; i++; } return ' (' + b.toFixed(i ? 1 : 0) + ' ' + u[i] + ')'; };
chrome.storage.local.get({ capture: true }, (v) => { $('#cap').checked = v.capture; });
$('#cap').onchange = (e) => chrome.storage.local.set({ capture: e.target.checked });
chrome.storage.local.get({ floatBtn: true }, (v) => { $('#fbtn').checked = v.floatBtn; });
$('#fbtn').onchange = (e) => chrome.storage.local.set({ floatBtn: e.target.checked });
$('#freset').onclick = (e) => { e.preventDefault(); chrome.storage.local.remove('btnPos', () => { $('#msg').textContent = 'বোতাম আগের জায়গায় ফিরেছে ✔'; }); };
const show = (r) => { $('#msg').textContent = r && r.ok ? 'পাঠানো হয়েছে ✔' : 'ব্যর্থ: ' + ((r && r.error) || ''); };
chrome.tabs.query({ active: true, currentWindow: true }, ([tab]) => {
  let host = ''; try { const u = new URL(tab.url); if (/^https?:$/.test(u.protocol)) host = u.hostname; } catch (e) { /* ignore */ }
  if (host) chrome.storage.local.get({ hiddenSites: [] }, (v) => {
    $('#sitebox').hidden = false; $('#fsite').checked = !v.hiddenSites.includes(host);
    $('#fsite').onchange = (e) => chrome.storage.local.get({ hiddenSites: [] }, (now) => {
      const rest = now.hiddenSites.filter((h) => h !== host);
      chrome.storage.local.set({ hiddenSites: e.target.checked ? rest : [...rest, host] });
    });
  });
  chrome.runtime.sendMessage({ type: 'status', url: tab.url }, (r) => {
    $('#st').innerHTML = r && r.app ? '<span class="ok">● অ্যাপ চালু আছে</span>' : '<span class="no">● SmartDM অ্যাপ চালু করুন</span>';
    $('#vid').disabled = $('#all').disabled = !(r && r.app) || !!(r && r.blocked);
    if (r && r.blocked) $('#msg').textContent = 'এই সাইটে SmartDM এক্সটেনশন কাজ করে না';
    if (r && r.consent === false) { // স্টোরের কপিতে অনুমতি না দেওয়া পর্যন্ত
      $('#vid').disabled = $('#all').disabled = $('#cap').disabled = true;
      const b = document.createElement('button'); b.textContent = 'SmartDM-কে অনুমতি দিন'; b.onclick = () => chrome.runtime.sendMessage({ type: 'consent' }, () => window.close());
      $('#msg').textContent = 'আপনি অনুমতি না দেওয়া পর্যন্ত এক্সটেনশন কিছু পাঠায় না।'; $('#msg').after(b);
    }
  });
  $('#vid').onclick = () => chrome.runtime.sendMessage({ type: 'video', url: tab.url }, show);
  $('#all').onclick = () => chrome.runtime.sendMessage({ type: 'all', tabId: tab.id, referrer: tab.url }, (r) => { $('#msg').textContent = r && r.ok ? `${r.count}টা লিংক SmartDM-এ খুলেছে ✔` : 'ব্যর্থ: ' + ((r && r.error) || ''); });
  chrome.runtime.sendMessage({ type: 'media', tabId: tab.id }, (list) => {
    if (!list || !list.length) return;
    const box = $('#media'); const h = document.createElement('div'); h.className = 's'; h.style.marginTop = '10px'; h.textContent = 'এই পেজে চলা ভিডিও/অডিও:'; box.appendChild(h);
    const au = list.filter((x) => x.kind === 'audio').sort((a, b) => (b.size || 0) - (a.size || 0))[0];
    list.slice(0, 8).forEach((m) => { const b = document.createElement('button'); b.className = 'm'; b.textContent = (m.kind === 'stream' ? '📡 ' : m.kind === 'audio' ? '🎵 ' : '🎬 ') + m.name + fmt(m.size);
      b.onclick = () => chrome.runtime.sendMessage(m.kind === 'stream' ? { type: 'video', url: m.url, referrer: tab.url } : m.kind === 'video' && au ? { type: 'pair', video: m.url, audio: au.url, referrer: tab.url } : { type: 'file', url: m.url, referrer: tab.url }, show); box.appendChild(b); });
  });
});
