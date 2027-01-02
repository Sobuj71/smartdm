// অন্য যন্ত্রের স্ক্রিন: ছবি একটার পর একটা আনা, আর মাউস/কিবোর্ড ওখানে পাঠানো
(function () {
  const q = (s) => document.querySelector(s);
  const p = new URLSearchParams(location.search), id = +p.get('id'), cam = p.get('cam') === '1', phone = p.get('kind') === 'phone' && !cam;
  const img = q('#img'), note = q('#note');
  q('#phone').hidden = !phone;
  const say = (t) => { note.textContent = t; };
  const send = (cmd) => dm.accInput(id, cmd).then((r) => { if (!r.ok && r.error === 'off') say('ওই যন্ত্রে "স্ক্রিন দেখতে ও চালাতে দিন" চালু নেই।'); });
  // ফোনের ক্যামেরা: ছবি দেখা, স্থির ছবি রাখা, ভিডিও (শব্দ ছাড়া) রাখা
  q('#camera').hidden = !cam;
  let front = false, rec = null, draw = null;
  const saved = (r) => say(r.ok ? 'রাখা হয়েছে: ' + r.name : 'রাখা যায়নি।');
  q('#flip').onclick = () => { front = !front; };
  q('#shot').onclick = async () => { if (img.src) saved(await dm.accSaveShot(Uint8Array.from(atob(img.src.split(',')[1]), (c) => c.charCodeAt(0)).buffer, false)); };
  q('#rec').onclick = () => {
    if (rec) { rec.stop(); return; }
    if (!img.naturalWidth) return;
    const c = document.createElement('canvas'), g = c.getContext('2d'), parts = [];
    c.width = img.naturalWidth; c.height = img.naturalHeight;
    draw = setInterval(() => {
      const k = Math.min(c.width / img.naturalWidth, c.height / img.naturalHeight), w = img.naturalWidth * k, h = img.naturalHeight * k;
      g.fillStyle = '#000'; g.fillRect(0, 0, c.width, c.height); g.drawImage(img, (c.width - w) / 2, (c.height - h) / 2, w, h);
    }, 66);
    rec = new MediaRecorder(c.captureStream(15), { mimeType: 'video/webm' });
    rec.ondataavailable = (e) => parts.push(e.data);
    rec.onstop = async () => { clearInterval(draw); rec = null; q('#rec').textContent = 'ভিডিও রেকর্ড'; saved(await dm.accSaveShot(await new Blob(parts).arrayBuffer(), true)); };
    rec.start(1000); q('#rec').textContent = 'রেকর্ড বন্ধ করুন';
  };
  const look = async () => {
    const r = await dm.accCamera(id, front);
    if (r.ok) { img.src = r.src; if (!/রাখা|Saved/.test(note.textContent)) say(''); setTimeout(look, 80); }
    else if (r.error === 'closed') say('সংযোগ বন্ধ হয়ে গেছে।');
    else { say(r.error === 'off' ? 'ফোনে "ক্যামেরা দেখতে দিন" চালু নেই, বা অন্য অ্যাপ ক্যামেরা ব্যবহার করছে।' : 'ছবি আসছে না। আবার চেষ্টা হচ্ছে…'); setTimeout(look, 2000); }
  };
  // ফোনে যা বাজছে তা এখানে শোনা
  let ear = null;
  q('#sound').hidden = !phone;
  q('#sound').onclick = () => {
    if (ear) { ear.close(); ear = null; q('#sound').textContent = 'ফোনের শব্দ শুনুন'; return; }
    const ctx = (ear = new AudioContext());
    q('#sound').textContent = 'শব্দ বন্ধ করুন';
    let next = 0;
    const hear = async () => {
      if (ear !== ctx) return;
      const r = await dm.accAudio(id);
      if (ear !== ctx) return;
      if (!r.ok) { say(r.error === 'off' ? 'ফোন শব্দ পাঠাচ্ছে না। ফোনে পর্দা দেখানো বন্ধ করে আবার চালু করুন, মাইক্রোফোনের অনুমতি দিন।' : 'সংযোগ বন্ধ হয়ে গেছে।'); q('#sound').onclick(); return; }
      const bytes = new Uint8Array(r.data), n = bytes.length >> 2;
      if (n) {
        const v = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength), b = ctx.createBuffer(2, n, r.rate);
        for (let c = 0; c < 2; c++) { const d = b.getChannelData(c); for (let i = 0; i < n; i++) d[i] = v.getInt16(i * 4 + c * 2, true) / 32768; }
        const src = ctx.createBufferSource(); src.buffer = b; src.connect(ctx.destination);
        if (next < ctx.currentTime + 0.05 || next > ctx.currentTime + 1.5) next = ctx.currentTime + 0.2; // পিছিয়ে পড়লে নতুন করে ধরা
        src.start(next); next += b.duration;
      }
      setTimeout(hear, 20);
    };
    hear();
  };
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
  if (cam) look(); else loop();
})();
dm.settings().then((s) => { if (window.I18N) I18N.set(s.opt && s.opt.lang === 'en' ? 'en' : 'bn'); });
