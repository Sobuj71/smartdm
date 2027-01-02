// অন্য যন্ত্রের স্ক্রিন: ছবি একটার পর একটা আনা, আর মাউস/কিবোর্ড ওখানে পাঠানো
(function () {
  const q = (s) => document.querySelector(s);
  const p = new URLSearchParams(location.search), id = +p.get('id'), phone = p.get('kind') === 'phone';
  const img = q('#img'), note = q('#note');
  q('#phone').hidden = !phone;
  const say = (t) => { note.textContent = t; };
  const send = (cmd) => dm.accInput(id, cmd).then((r) => { if (!r.ok && r.error === 'off') say('ওই যন্ত্রে "স্ক্রিন দেখতে ও চালাতে দিন" চালু নেই।'); });
  const loop = async () => {
    const r = await dm.accScreen(id);
    if (r.ok) {
      img.src = r.src; say(phone ? 'চাপলে ফোনে চাপ পড়বে, টানলে সোয়াইপ।' : 'এখানে মাউস আর কিবোর্ড ওই কম্পিউটারে যায়।');
      setTimeout(loop, 60);
    } else if (r.error === 'closed') say('সংযোগ বন্ধ হয়ে গেছে।');
    else { say(r.error === 'off' ? 'ওই যন্ত্রে "স্ক্রিন দেখতে ও চালাতে দিন" চালু নেই।' : 'ছবি আসছে না। আবার চেষ্টা হচ্ছে…'); setTimeout(loop, 2000); }
  };
  const at = (e) => {
    const r = img.getBoundingClientRect(), f = (v) => Math.max(0, Math.min(10000, Math.round(v * 10000)));
    return { x: f((e.clientX - r.left) / r.width), y: f((e.clientY - r.top) / r.height) };
  };
  let from = null, moved = 0;
  img.addEventListener('contextmenu', (e) => e.preventDefault());
  img.addEventListener('mousedown', (e) => { e.preventDefault(); from = { ...at(e), time: Date.now() }; if (!phone) send({ t: 'down', ...at(e), b: e.button }); });
  window.addEventListener('mouseup', (e) => {
    if (!from) return;
    const to = at(e);
    if (!phone) send({ t: 'up', ...to, b: e.button });
    else if (Math.hypot(to.x - from.x, to.y - from.y) < 150) send({ t: Date.now() - from.time > 500 ? 'long' : 'tap', x: from.x, y: from.y });
    else send({ t: 'swipe', x: from.x, y: from.y, x2: to.x, y2: to.y });
    from = null;
  });
  img.addEventListener('mousemove', (e) => { if (!phone && Date.now() - moved > 80) { moved = Date.now(); send({ t: 'move', ...at(e) }); } });
  img.addEventListener('wheel', (e) => {
    e.preventDefault();
    const c = at(e);
    if (!phone) send({ t: 'scroll', ...c, d: -Math.sign(e.deltaY) * 120 });
    else if (Date.now() - moved > 350) { moved = Date.now(); const y2 = Math.max(0, Math.min(10000, c.y - Math.sign(e.deltaY) * 2500)); send({ t: 'swipe', x: c.x, y: c.y, x2: c.x, y2 }); }
  }, { passive: false });
  window.addEventListener('keydown', (e) => {
    if (phone || e.target.tagName === 'INPUT') return;
    e.preventDefault();
    if (e.key.length === 1 && !e.ctrlKey && !e.altKey && !e.metaKey) send({ t: 'text', s: e.key });
    else if (!['Control', 'Shift', 'Alt'].includes(e.key)) send({ t: 'key', k: e.key, ctrl: +e.ctrlKey, alt: +e.altKey, shift: +e.shiftKey });
  });
  for (const b of document.querySelectorAll('[data-t]')) b.onclick = () => send({ t: b.dataset.t });
  q('#text').onkeydown = (e) => { if (e.key === 'Enter' && e.target.value) { send({ t: 'text', s: e.target.value }); e.target.value = ''; } };
  q('#full').onclick = () => (document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen());
  loop();
})();
dm.settings().then((s) => { if (window.I18N) I18N.set(s.opt && s.opt.lang === 'en' ? 'en' : 'bn'); });
