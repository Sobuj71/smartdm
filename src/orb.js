// ডাউনলোডের অ্যানিমেশন: বেগুনি থ্রিডি গোলা ফাইলের আইকনটা গিলে ফেলে, তারপর ধূমকেতু হয়ে প্রোগ্রেস বার ধরে এগোয়, শেষে টিক।
// সবটা canvas-এ আঁকা; android-এর OrbView.java-তে একই সময়-রেখা ও মাপ আছে।
(function () {
  const INTRO = 2700, DONE_IN = 900;
  const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
  const lerp = (a, b, k) => a + (b - a) * k;
  const prog = (t, a, b) => clamp((t - a) / (b - a));
  const inOut = (k) => (k < .5 ? 4 * k * k * k : 1 - Math.pow(-2 * k + 2, 3) / 2);
  const out = (k) => 1 - Math.pow(1 - k, 3);
  const back = (k) => Math.max(0, 1 + 2.7 * Math.pow(k - 1, 3) + 1.7 * Math.pow(k - 1, 2));

  function kind(ext) {
    const e = (ext || '').toLowerCase();
    if (/^(mp4|mkv|webm|avi|mov|flv|ts|m4v|3gp|vid)$/.test(e)) return ['video', '#f0436b'];
    if (/^(mp3|m4a|aac|flac|wav|ogg|opus)$/.test(e)) return ['music', '#e8a012'];
    if (/^(zip|rar|7z|gz|tar|bz2|xz|iso)$/.test(e)) return ['zip', '#c9822b'];
    if (/^(apk|exe|msi|apks|xapk|dmg)$/.test(e)) return ['app', '#14a37f'];
    if (/^(jpg|jpeg|png|gif|webp|bmp|svg|heic)$/.test(e)) return ['image', '#1a93e0'];
    if (e === 'pdf') return ['doc', '#e0453a'];
    return ['doc', '#5b4be0'];
  }
  function rrect(c, x, y, w, h, r) { r = Math.max(0, Math.min(r, w / 2, h / 2)); c.beginPath(); c.moveTo(x + r, y); c.arcTo(x + w, y, x + w, y + h, r); c.arcTo(x + w, y + h, x, y + h, r); c.arcTo(x, y + h, x, y, r); c.arcTo(x, y, x + w, y, r); c.closePath(); }
  function ellipse(c, x, y, rx, ry, fill) { c.beginPath(); c.ellipse(x, y, Math.max(0, rx), Math.max(0, ry), 0, 0, Math.PI * 2); c.fillStyle = fill; c.fill(); }
  function fit(c, text, w) { if (c.measureText(text).width <= w) return text; let a = Array.from(text); while (a.length > 1 && c.measureText(a.join('') + '…').width > w) a.pop(); return a.join('') + '…'; }

  // ফাইলের আইকন (ভাঁজ করা কাগজ + ধরন অনুযায়ী রং ও চিহ্ন)
  function fileIcon(c, ext, x, y, s, rot) {
    if (s <= .02) return;
    const [k, col] = kind(ext);
    c.save(); c.translate(x, y); c.rotate(rot); c.scale(s, s);
    c.fillStyle = 'rgba(40,20,110,.20)'; rrect(c, -15, -16, 34, 42, 6); c.fill();
    const g = c.createLinearGradient(-17, -21, 17, 21); g.addColorStop(0, '#ffffff'); g.addColorStop(1, '#dcdcf6');
    c.fillStyle = g; c.beginPath(); c.moveTo(-17, -17); c.quadraticCurveTo(-17, -21, -13, -21); c.lineTo(6, -21); c.lineTo(17, -10); c.lineTo(17, 17); c.quadraticCurveTo(17, 21, 13, 21); c.lineTo(-13, 21); c.quadraticCurveTo(-17, 21, -17, 17); c.closePath(); c.fill();
    c.fillStyle = '#b9b8ea'; c.beginPath(); c.moveTo(6, -21); c.lineTo(6, -13); c.quadraticCurveTo(6, -10, 9, -10); c.lineTo(17, -10); c.closePath(); c.fill();
    c.fillStyle = col; c.strokeStyle = col; c.lineWidth = 2.2; c.lineCap = 'round'; c.lineJoin = 'round';
    c.beginPath();
    if (k === 'video') { c.moveTo(-5, -12); c.lineTo(7, -5); c.lineTo(-5, 2); c.closePath(); c.fill(); }
    else if (k === 'music') { c.moveTo(-2, 0); c.lineTo(-2, -12); c.lineTo(7, -14); c.lineTo(7, -3); c.stroke(); ellipse(c, -5, 0, 3.4, 2.8, col); ellipse(c, 4, -3, 3.4, 2.8, col); }
    else if (k === 'zip') { for (let i = 0; i < 5; i++) c.fillRect(i % 2 ? 0 : -4, -21 + i * 4.6, 4, 4); }
    else if (k === 'app') { c.moveTo(0, -13); c.lineTo(0, 0); c.moveTo(-5, -5); c.lineTo(0, 0); c.lineTo(5, -5); c.stroke(); }
    else if (k === 'image') { ellipse(c, -5, -9, 3, 3, col); c.beginPath(); c.moveTo(-11, 2); c.lineTo(-3, -6); c.lineTo(2, -1); c.lineTo(6, -5); c.lineTo(12, 2); c.closePath(); c.fill(); }
    else { for (let i = 0; i < 3; i++) { c.moveTo(-10, -11 + i * 5); c.lineTo(i === 2 ? 2 : 9, -11 + i * 5); } c.stroke(); }
    rrect(c, -13, 6, 26, 11, 3); c.fillStyle = col; c.fill();
    c.fillStyle = '#fff'; c.font = 'bold 8px "Segoe UI",sans-serif'; c.textAlign = 'center'; c.textBaseline = 'middle';
    c.fillText((ext || 'FILE').slice(0, 4).toUpperCase(), 0, 12);
    c.restore();
  }

  // থ্রিডি গোলা: আলো ওপর-বাঁয়ে, নিচে আকাশি আভা
  function sphere(c, r, tone) {
    const pal = tone === 'err' ? ['#ffd0d4', '#e2546a', '#8d1f45', '#ffb08f'] : tone === 'ok' ? ['#d6fff0', '#23c48c', '#0b6b63', '#8ff6ff'] : ['#cbb8ff', '#6a3cf5', '#2c0f9e', '#7fe6ff'];
    const glow = c.createRadialGradient(0, 0, r * .7, 0, 0, r * 1.55); glow.addColorStop(0, pal[1] + '66'); glow.addColorStop(1, pal[1] + '00');
    ellipse(c, 0, 0, r * 1.55, r * 1.55, glow);
    const g = c.createRadialGradient(-r * .35, -r * .45, r * .05, 0, 0, r * 1.05);
    g.addColorStop(0, pal[0]); g.addColorStop(.35, pal[1]); g.addColorStop(1, pal[2]);
    ellipse(c, 0, 0, r, r, g);
    const rim = c.createRadialGradient(0, r * .95, 0, 0, r * .7, r * .95); rim.addColorStop(0, pal[3] + 'ee'); rim.addColorStop(1, pal[3] + '00');
    ellipse(c, 0, 0, r, r, rim);
    c.save(); c.translate(-r * .36, -r * .55); c.rotate(-.5); ellipse(c, 0, 0, r * .30, r * .15, 'rgba(255,255,255,.60)'); c.restore();
  }
  // চোখ-মুখ। eyes: open | happy | shut | x ;  mouth: 0 (হাসি) থেকে 1 (বড় হাঁ)
  function face(c, r, eyes, mouth, look) {
    c.strokeStyle = '#fff'; c.lineWidth = Math.max(1.4, r * .085); c.lineCap = 'round';
    for (const s of [-1, 1]) {
      const x = s * r * .30 + look * r * .14, y = -r * .22;
      c.beginPath();
      if (eyes === 'happy') { c.arc(x, y + r * .04, r * .13, Math.PI * 1.1, Math.PI * 1.9); c.stroke(); }
      else if (eyes === 'shut') { c.moveTo(x - r * .12, y); c.lineTo(x + r * .12, y); c.stroke(); }
      else if (eyes === 'x') { const d = r * .09; c.moveTo(x - d, y - d); c.lineTo(x + d, y + d); c.moveTo(x + d, y - d); c.lineTo(x - d, y + d); c.stroke(); }
      else { rrect(c, x - r * .075, y - r * .17, r * .15, r * .34, r * .075); c.fillStyle = '#fff'; c.fill(); }
    }
    if (mouth > .06) {
      const mx = look * r * .12, my = r * .28, rx = r * (.20 + .26 * mouth), ry = r * .46 * mouth;
      ellipse(c, mx, my, rx, ry, '#1b0758');
      c.save(); c.beginPath(); c.ellipse(mx, my, rx, ry, 0, 0, Math.PI * 2); c.clip(); ellipse(c, mx, my + ry * .85, rx * .8, ry * .6, '#b267e8'); c.restore();
    } else {
      c.beginPath();
      if (eyes === 'x') c.arc(look * r * .1, r * .48, r * .18, Math.PI * 1.2, Math.PI * 1.8);
      else c.arc(look * r * .1, r * .10, r * .22, Math.PI * .22, Math.PI * .78);
      c.stroke();
    }
  }
  function shadow(c, x, y, rx) { if (rx <= 0) return; const g = c.createRadialGradient(x, y, 0, x, y, rx); g.addColorStop(0, 'rgba(70,40,190,.30)'); g.addColorStop(1, 'rgba(70,40,190,0)'); c.save(); c.translate(x, y); c.scale(1, .28); c.translate(-x, -y); ellipse(c, x, y, rx, rx, g); c.restore(); }

  function track(c, x0, x1, y, h) {
    rrect(c, x0, y - h / 2, x1 - x0, h, h / 2); c.fillStyle = 'rgba(128,110,235,.20)'; c.fill();
    c.strokeStyle = 'rgba(150,130,255,.30)'; c.lineWidth = 1; c.stroke();
    rrect(c, x0 + 3, y - h / 2 + 2, x1 - x0 - 6, h * .25, h * .12); c.fillStyle = 'rgba(30,15,110,.14)'; c.fill();
  }
  function tube(c, x0, x1, y, h, t, tone) {
    if (x1 - x0 < 1) return;
    const w = Math.max(h, x1 - x0), g = c.createLinearGradient(0, y - h / 2, 0, y + h / 2);
    const col = tone === 'err' ? ['#ff9aa8', '#d9415c', '#8d1f45'] : tone === 'idle' ? ['#b9b4dc', '#837cb4', '#57517f'] : ['#a98bff', '#5b2bea', '#39139f'];
    g.addColorStop(0, col[0]); g.addColorStop(.45, col[1]); g.addColorStop(1, col[2]);
    rrect(c, x0, y - h / 2, w, h, h / 2); c.fillStyle = g; c.fill();
    c.save(); c.clip();
    if (!tone) { const sx = x0 + ((t * .16) % (w + 90)) - 45, s = c.createLinearGradient(sx - 40, 0, sx + 40, 0); s.addColorStop(0, 'rgba(160,240,255,0)'); s.addColorStop(.5, 'rgba(160,240,255,.55)'); s.addColorStop(1, 'rgba(160,240,255,0)'); c.fillStyle = s; c.fillRect(sx - 40, y - h / 2, 80, h); }
    rrect(c, x0 + 4, y - h / 2 + 2, w - 8, h * .22, h * .11); c.fillStyle = 'rgba(255,255,255,.45)'; c.fill();
    c.restore();
  }
  // ধূমকেতু: গোল মাথা, পেছনে দুলতে থাকা লেজ আর কণা
  function comet(c, x, y, r, t, eyes, tone, moving) {
    const w = (p) => (moving ? Math.sin(t / 90 + p) : 0);
    if (moving) for (let i = 0; i < 7; i++) { const k = ((t / 520 + i / 7) % 1); ellipse(c, x - r * 1.4 - k * 34, y + Math.sin(i * 2.4) * r * .8, 2.6 * (1 - k), 2.6 * (1 - k), 'rgba(140,110,255,' + (.7 * (1 - k)).toFixed(3) + ')'); }
    for (const [dy, len, p] of [[-.72, 2.0, 0], [0, 2.7, 2], [.72, 1.9, 4]]) {
      const tx = x - r * len - w(p) * 3, ty = y + dy * r * 1.25 + w(p + 1) * 3;
      const g = c.createLinearGradient(x, y, tx, ty); g.addColorStop(0, tone === 'idle' ? '#a39dd0' : '#a57bff'); g.addColorStop(1, 'rgba(127,230,255,.15)');
      c.fillStyle = g; c.beginPath(); c.moveTo(x, y + dy * r * .2 - r * .45); c.quadraticCurveTo(x - r * 1.1, y + dy * r * .9 - r * .3, tx, ty); c.quadraticCurveTo(x - r * .9, y + dy * r * .8 + r * .4, x, y + dy * r * .2 + r * .45); c.closePath(); c.fill();
    }
    c.save(); c.translate(x, y + w(0) * 1.2); sphere(c, r); face(c, r, eyes, 0, .9); c.restore();
  }

  class DownloadOrb {
    constructor(canvas) { this.cv = canvas; this.c = canvas.getContext('2d'); this.v = { name: '', ext: '', pct: 0, status: 'queued', known: true, info: '', doneText: '' }; this.t0 = null; this.doneAt = null; this.shown = 0; this.prev = 0; this.ink = '#16202c'; this.muted = '#5d6b7c'; }
    start(now, playIntro) { this.t0 = playIntro ? now : now - INTRO; this.shown = 0; this.prev = now; this.doneAt = null; }
    introLeft(now) { return this.t0 === null ? 0 : Math.max(0, INTRO - (now - this.t0)); }
    set(v) { Object.assign(this.v, v); }
    // চলমান কিছু না থাকলে আঁকার লুপ থামানো যায়
    settled(now) { if (this.introLeft(now) > 0) return false; if (this.v.status === 'done') return this.doneAt !== null && now - this.doneAt > DONE_IN + 900; return this.v.status !== 'downloading' && this.v.status !== 'waiting' && Math.abs(this.shown - this.v.pct / 100) < .002; }

    draw(now) {
      if (this.t0 === null) this.start(now, false);
      const cv = this.cv, c = this.c, v = this.v;
      const W = cv.clientWidth, H = cv.clientHeight; if (!W || !H) return;
      const dpr = window.devicePixelRatio || 1;
      if (cv.width !== Math.round(W * dpr) || cv.height !== Math.round(H * dpr)) { cv.width = Math.round(W * dpr); cv.height = Math.round(H * dpr); }
      c.setTransform(dpr, 0, 0, dpr, 0, 0); c.clearRect(0, 0, W, H);
      const t = now - this.t0, dt = clamp(now - this.prev, 0, 100); this.prev = now;
      const x0 = 36, x1 = W - 14, by = H * .50, bh = 14, cr = 17;
      const font = '"Segoe UI Variable","Segoe UI","Nirmala UI",sans-serif';
      if (t < INTRO) { this.intro(now, t, W, H, x0, x1, by, bh, cr, font); return; }
      const target = v.status === 'done' ? 1 : v.pct / 100;
      this.shown += (target - this.shown) * (1 - Math.exp(-dt / 260));
      if (v.status === 'done') {
        if (this.doneAt === null && this.shown > .985) this.doneAt = now;
        if (this.doneAt !== null) { this.finish(now - this.doneAt, W, H, x0, x1, by, bh, font); return; }
      } else this.doneAt = null;
      const run = v.status === 'downloading';
      const tone = v.status === 'error' ? 'err' : run ? '' : 'idle';
      const unknown = run && !v.known;
      const p = unknown ? .5 - .5 * Math.cos(now / 900) : this.shown;
      const hx = lerp(x0 + cr, x1 - cr, p);
      track(c, x0, x1, by, bh);
      tube(c, x0, hx, by, bh, now, tone);
      shadow(c, hx, by + 24, 20);
      if (v.status === 'error') { c.save(); c.translate(hx, by); sphere(c, cr + 2, 'err'); face(c, cr + 2, 'x', 0, 0); c.restore(); }
      else comet(c, hx, by, cr, now, run ? (now % 3200 < 130 ? 'shut' : 'open') : 'shut', tone, run);
      if (!run && v.status !== 'error') { c.fillStyle = this.muted; c.textAlign = 'left'; c.textBaseline = 'alphabetic'; for (let i = 0; i < 3; i++) { c.font = `bold ${8 + i * 2}px ${font}`; c.fillText('z', hx + 12 + i * 8, by - 12 - i * 8); } }
      this.meta(W, H, x0, x1, unknown ? '' : (v.pct || 0).toFixed(2) + '%', font, 1);
    }

    meta(W, H, x0, x1, pct, font, alpha) {
      const c = this.c, y = H - 10; c.save(); c.globalAlpha = alpha; c.textBaseline = 'alphabetic';
      c.textAlign = 'right'; c.font = `bold 13px ${font}`; c.fillStyle = this.ink; c.fillText(pct, x1, y); const pw = c.measureText(pct).width;
      c.font = `11.5px ${font}`; c.fillStyle = this.muted; c.fillText(this.v.info, x1 - pw - 10, y); const iw = c.measureText(this.v.info).width;
      c.textAlign = 'left'; c.font = `600 12px ${font}`; c.fillStyle = this.ink; c.fillText(fit(c, this.v.name, x1 - pw - iw - 40), 14, y);
      c.restore();
    }

    // গিলে ফেলা: আসা → টেনে নেওয়া → চিবানো → হাসি → ধূমকেতু হয়ে বারে
    intro(now, t, W, H, x0, x1, by, bh, cr, font) {
      const c = this.c, v = this.v, R = Math.min(34, H * .27);
      const ox = Math.max(R * 1.8, W * .30), oy = H * .46;
      const morph = inOut(prog(t, 2150, INTRO));
      if (morph > 0) {
        c.save(); c.globalAlpha = morph;
        track(c, x0, Math.max(x0 + bh, lerp(ox, x1, out(morph))), by, bh); c.restore();
        this.meta(W, H, x0, x1, (v.pct || 0).toFixed(2) + '%', font, morph);
      }
      const pull = inOut(prog(t, 600, 1300));
      const sx = ox + R + 58, sy = oy;
      if (pull < 1) {
        const appear = back(prog(t, 100, 450));
        const bob = Math.sin(t / 130) * 3 * (1 - pull);
        const mx = ox + R * .12, my = oy + R * .28;
        const ix = lerp(sx, mx, pull), iy = lerp(sy + bob, my, pull) - Math.sin(pull * Math.PI) * 24;
        const nameA = prog(t, 200, 450) * (1 - prog(t, 600, 900));
        if (nameA > 0) {
          c.save(); c.globalAlpha = nameA; c.textAlign = 'left'; c.textBaseline = 'middle';
          c.font = `600 13px ${font}`; c.fillStyle = this.ink; const nx = sx + 30, nm = fit(c, v.name, W - nx - 8); c.fillText(nm, nx, sy - 8);
          c.font = `11.5px ${font}`; c.fillStyle = this.muted; c.fillText(fit(c, v.info, W - nx - 8), nx, sy + 10); c.restore();
        }
        this.orbAt(t, ox, oy, R, morph, x0, by, cr);
        const s = appear * (pull < .55 ? 1 : lerp(1, .12, prog(pull, .55, 1)));
        fileIcon(c, v.ext, ix, iy, s, -.12 + pull * 2.2 + Math.sin(t / 160) * .08 * (1 - pull));
        return;
      }
      this.orbAt(t, ox, oy, R, morph, x0, by, cr);
    }
    orbAt(t, ox, oy, R, morph, x0, by, cr) {
      const c = this.c;
      const pop = back(prog(t, 0, 380));
      let mouth = out(prog(t, 150, 550)), eyes = 'open', sqx = 1, sqy = 1, look = .8;
      if (t > 1250) { // চিবানো
        const k = prog(t, 1250, 1800); mouth = k < 1 ? Math.abs(Math.sin(k * Math.PI * 3)) * .5 * (1 - k * .5) : 0;
        const gulp = Math.sin(clamp((t - 1250) / 750) * Math.PI * 4) * (1 - prog(t, 1250, 2000));
        sqx = 1 + gulp * .14; sqy = 1 - gulp * .12; look = 0; if (t > 1700) eyes = 'happy';
      }
      if (t > 2150) { eyes = 'open'; look = .9 * morph; }
      const x = lerp(ox, x0 + cr, morph), y = lerp(oy + Math.sin(t / 260) * 2 * (1 - morph), by, morph), r = lerp(R, cr, morph) * pop;
      shadow(c, x, lerp(oy + R * 1.35, by + 24, morph), r * 1.3);
      c.save(); c.translate(x, y); c.scale(sqx, sqy); sphere(c, r); face(c, r, eyes, mouth, look); c.restore();
      if (t > 1250 && t < 2100) for (let i = 0; i < 9; i++) { // ঝিকিমিকি
        const k = prog(t, 1250 + i * 25, 1900 + i * 25), a = i * .7 + .3, d = R * (1.05 + k * .8);
        ellipse(c, ox + Math.cos(a) * d, oy + Math.sin(a) * d, 3 * Math.sin(k * Math.PI), 3 * Math.sin(k * Math.PI), i % 2 ? '#7fe6ff' : '#a98bff');
      }
    }
    finish(t, W, H, x0, x1, by, bh, font) {
      const c = this.c, k = inOut(prog(t, 0, DONE_IN * .7)), R = 28;
      if (k < 1) { c.save(); c.globalAlpha = 1 - k; track(c, x0, x1, by, bh); tube(c, lerp(x0, W / 2, k), lerp(x1, W / 2, k), by, bh, t, ''); c.restore(); }
      const x = lerp(x1 - 17, W / 2, k), y = lerp(by, H * .40, k), r = lerp(17, R, back(k));
      shadow(c, x, y + r * 1.35, r * 1.3);
      c.save(); c.translate(x, y); sphere(c, r);
      const d = out(prog(t, DONE_IN * .6, DONE_IN));
      if (d > 0) {
        c.strokeStyle = '#fff'; c.lineWidth = r * .17; c.lineCap = 'round'; c.lineJoin = 'round'; c.beginPath(); c.moveTo(-r * .42, r * .02);
        const a = clamp(d / .4), b = clamp((d - .4) / .6);
        c.lineTo(lerp(-r * .42, -r * .12, a), lerp(r * .02, r * .30, a)); if (b > 0) c.lineTo(lerp(-r * .12, r * .44, b), lerp(r * .30, -r * .28, b)); c.stroke();
      } else face(c, r, 'happy', 0, 0);
      c.restore();
      const ring = prog(t, DONE_IN * .7, DONE_IN + 500);
      if (ring > 0 && ring < 1) { c.beginPath(); c.arc(W / 2, H * .40, R * (1 + ring * .9), 0, Math.PI * 2); c.strokeStyle = 'rgba(127,230,255,' + (1 - ring).toFixed(3) + ')'; c.lineWidth = 3 * (1 - ring) + .5; c.stroke(); }
      c.save(); c.globalAlpha = prog(t, DONE_IN * .6, DONE_IN); c.textAlign = 'center'; c.textBaseline = 'alphabetic'; c.font = `600 12.5px ${font}`; c.fillStyle = this.ink;
      c.fillText(fit(c, this.v.doneText + (this.v.name ? ' • ' + this.v.name : ''), W - 20), W / 2, H - 8); c.restore();
    }
  }
  DownloadOrb.INTRO = INTRO;
  window.DownloadOrb = DownloadOrb;
})();
