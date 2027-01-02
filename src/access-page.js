// "ডিভাইস অ্যাক্সেস" পাতা: এই কম্পিউটারে ঢুকতে দেওয়া, আর অন্য ফোন/PC-র ফাইল দুই পাশে রেখে টেনে আনা-নেওয়া।
(function () {
  const start = () => {
    const q = (s) => document.querySelector(s);
    const el = (html) => { const t = document.createElement('template'); t.innerHTML = html.trim(); return t.content.firstChild; };
    const node = (tag, cls, text) => { const n = document.createElement(tag); n.className = cls; if (text !== undefined) n.textContent = text; return n; };
    const size = (b) => { const u = ['B', 'KB', 'MB', 'GB', 'TB']; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return b.toFixed(i ? 1 : 0) + ' ' + u[i]; };
    const ERR = { refused: 'অন্য যন্ত্র অনুমতি দেয়নি।', busy: 'অন্য যন্ত্র এখন ব্যস্ত। একটু পরে আবার চেষ্টা করুন।', unreachable: 'যন্ত্রটা পাওয়া যায়নি। দুটো একই Wi-Fi-তে আছে কিনা আর সেখানে অ্যাক্সেস চালু কিনা দেখুন।',
      closed: 'সংযোগ বন্ধ হয়ে গেছে।', cancelled: 'বাতিল করা হয়েছে।', some: 'কিছু ফাইল যায়নি।', denied: 'এই ফোল্ডার খোলার অনুমতি নেই।', path: 'এই জায়গা খোলা যায় না।', full: 'জায়গা নেই।', password: 'পাসওয়ার্ড মেলেনি।', locked: 'অনেকবার ভুল হয়েছে। ১০ মিনিট পরে চেষ্টা করুন।', weak: 'পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের দিন।', nokeep: 'এই কম্পিউটারে পাসওয়ার্ড সেভ রাখা যায়নি; অ্যাপ বন্ধ করলে আবার দিতে হবে।', folder: 'আগে "ফোল্ডার" ট্যাবে একটা ফোল্ডার খুলুন।', old: 'অন্য যন্ত্রের SmartDM পুরনো। সেটা আপডেট করুন।', port: 'পোর্ট 6804 অন্য প্রোগ্রাম ব্যবহার করছে।', failed: 'কাজটা হয়নি।' };
    const say = (error) => { q('#sdmxAccErr').textContent = error ? (ERR[error] || ERR.failed) : ''; };

    // আলাদা জানালায় (access.html) শুধু এই পাতা
    const own = document.body.dataset.win === 'access';
    const btn = el('<button class="side-link" id="sdmxAccBtn" title="নিজের আরেকটা ফোন বা কম্পিউটারের ফাইল দেখা"><svg class="i" viewBox="0 0 24 24" aria-hidden="true"><rect x="2" y="4" width="14" height="11" rx="2"/><path d="M6 19h6"/><rect x="17" y="9" width="5" height="11" rx="1"/></svg><span>ডিভাইস অ্যাক্সেস</span><em class="badge" id="sdmxAccBadge" hidden>চালু</em></button>');
    const anchor = q('#sdmxPhone'); if (!own) anchor.parentNode.insertBefore(btn, anchor.nextSibling);
    document.body.appendChild(el('<dialog id="sdmxAccAsk" class="glass"><div class="dhead">ডিভাইস অ্যাক্সেস চাইছে</div><div><b id="sdmxAccWho"></b></div><div class="sdmx-code" id="sdmxAccSas"></div><div class="muted">অন্য পর্দায় ঠিক এই নম্বরটা দেখালে তবেই অনুমতি দিন। অনুমতি দিলে ওই যন্ত্র আপনার ফাইল দেখতে, নামাতে আর নতুন ফাইল রাখতে পারবে, আপনি বন্ধ না করা পর্যন্ত।</div><div class="frow"><span class="grow"></span><button class="btn ghost" id="sdmxAccNo">না</button><button class="btn green" id="sdmxAccYes">অনুমতি দিন</button></div></dialog>'));
    q('#shell').appendChild(el(`<section id="sdmxAccess" hidden><div class="sdmx-wrap"><div class="sdmx-phead"><button class="btn ghost" id="sdmxAccBack">← ডাউনলোড তালিকা</button><h2>ডিভাইস অ্যাক্সেস</h2></div>
      <div class="muted">নিজের আরেকটা ফোন বা কম্পিউটারের ফাইল দেখা, নামানো আর তোলা। একই Wi-Fi বা হটস্পটে থাকতে হবে।</div>
      <div id="sdmxAccHome">
        <div class="sdmx-card"><div class="frow"><label class="chk"><input type="checkbox" id="sdmxAccOn"> এই কম্পিউটারে অ্যাক্সেস নিতে দিন</label><span class="grow"></span><span class="muted" id="sdmxAccMe"></span></div>
          <div class="muted">চালু থাকলেও প্রতিবার আপনার অনুমতি লাগে। যাকে অনুমতি দেবেন সে C: সহ সব ড্রাইভ, অর্থাৎ এই কম্পিউটারের প্রায় সব ফাইল দেখতে পাবে।</div><div id="sdmxAccWhoList"></div>
          <div class="frow"><span class="lbl">পাসওয়ার্ড</span><input id="sdmxAccPw" class="in" type="password" maxlength="100" autocomplete="off" placeholder="কমপক্ষে ৮ অক্ষর"><label class="chk"><input type="checkbox" id="sdmxAccPwShow"> দেখান</label><button class="btn" id="sdmxAccPwSave">সেভ করুন</button></div>
          <div class="muted" id="sdmxAccPwState"></div>
          <div class="muted">পাসওয়ার্ড দিলে ওই পাসওয়ার্ড জানা যন্ত্র অনুমতি চাপা ছাড়াই ঢুকতে পারে, আর এই কম্পিউটার চালু থাকা পর্যন্ত জেগে থাকে। লম্বা পাসওয়ার্ড দিন, অন্য কোথাও যেটা ব্যবহার করেন সেটা নয়।</div>
          <div class="muted">বাইরে থেকে ঢুকতে: দুই যন্ত্রেই ফ্রি Tailscale অ্যাপ বসিয়ে একই অ্যাকাউন্টে ঢুকুন, এখানে পাসওয়ার্ড দিন, তারপর অন্য যন্ত্রে Tailscale-এর 100 দিয়ে শুরু ঠিকানাটা লিখুন।</div>
          <label class="chk"><input type="checkbox" id="sdmxAccScreen"> স্ক্রিন দেখতে ও চালাতে দিন</label>
          <div class="muted">চালু থাকলে যুক্ত যন্ত্র আপনার পর্দা দেখে মাউস-কিবোর্ড চালাতে পারবে। দেখার সময় কোণায় লাল চিহ্ন থাকে।</div>
          <label class="chk"><input type="checkbox" id="sdmxAccClip"> কপি-পেস্ট: যুক্ত যন্ত্রের সাথে কপি করা লেখা আদান-প্রদান</label>
          <div class="frow"><button class="btn ghost" id="sdmxAccRevokeAll">সব অনুমতি বাতিল করুন</button></div>
          <div id="sdmxAccLog" class="muted"></div></div>
        <div class="sdmx-card"><b>অন্য ফোন বা PC-তে ঢুকুন (একসাথে কয়েকটা)</b><div class="muted">আগে ওই যন্ত্রের "ডিভাইস অ্যাক্সেস" পাতায় অ্যাক্সেস চালু করুন।</div>
          <div class="frow"><button class="btn" id="sdmxAccFind">কাছের যন্ত্র খুঁজুন</button><span class="sdmx-found" id="sdmxAccFound"></span></div>
          <div class="frow"><span class="lbl">ঠিকানা</span><input id="sdmxAccAddr" class="in" placeholder="192.168.0.5"><button class="btn green" id="sdmxAccGo">যুক্ত হন</button></div>
          <div class="frow"><span class="lbl">পাসওয়ার্ড</span><input id="sdmxAccTheirPw" class="in" type="password" maxlength="100" autocomplete="off" placeholder="না থাকলে ফাঁকা রাখুন"><label class="chk"><input type="checkbox" id="sdmxAccTheirShow"> দেখান</label><label class="chk"><input type="checkbox" id="sdmxAccKeep"> সেভ রাখুন</label></div>
          <div class="sdmx-devs" id="sdmxAccSaved"></div>
          <div id="sdmxAccWait" hidden><div class="muted">অন্য পর্দায় এই নম্বর মিলিয়ে "অনুমতি দিন" চাপুন:</div><div class="sdmx-code" id="sdmxAccMine"></div><button class="btn ghost" id="sdmxAccAbort">বাতিল</button></div></div>
      </div>
      <div id="sdmxAccLink" hidden>
        <div class="sdmx-devs" id="sdmxAccDevs"></div>
        <div class="sdmx-closed"><div><b id="sdmxAccName"></b><small class="muted">ফাইল বা ফোল্ডার এক পাশ থেকে অন্য পাশে টেনে আনুন। Explorer থেকেও ডান পাশে ছাড়তে পারেন।</small></div><button class="btn green" id="sdmxAccView">স্ক্রিন দেখুন ও চালান</button><button class="btn" id="sdmxAccCam">ফোনের ক্যামেরা</button><button class="btn ghost" id="sdmxAccRevoke">ওই যন্ত্রের সব অনুমতি বাতিল</button><button class="btn ghost" id="sdmxAccClose">সংযোগ বন্ধ করুন</button></div>
        <div class="sdmx-linkbar" id="sdmxAccProg" hidden><div class="sdmx-bar"><i></i></div><small></small><button class="btn ghost" id="sdmxAccCancel">বাতিল</button></div>
        <div class="sdmx-two">
          <div class="sdmx-pane" data-side="here"><div class="frow"><b>এই কম্পিউটার</b><span class="grow"></span><button class="btn ghost" data-a="up">↑</button><button class="btn" data-a="move">পাঠান →</button><button class="btn ghost" data-a="full">বড় করুন</button></div><div class="muted sdmx-path"></div><div class="sdmx-rows"></div></div>
          <div class="sdmx-pane" data-side="there"><div class="frow"><b class="sdmx-there"></b><span class="grow"></span><button class="btn ghost" data-a="up">↑</button><button class="btn ghost" data-a="pick">ফাইল বাছুন</button><button class="btn green" data-a="move">← নামান</button><button class="btn ghost" data-a="full">বড় করুন</button></div>
            <div class="sdmx-tabs"><button class="btn green" data-tab="folder">ফোল্ডার</button><button class="btn ghost" data-tab="media">ছবি-ভিডিও</button></div>
            <div class="sdmx-kinds" hidden><button class="btn ghost" data-k="photos">ছবি</button><button class="btn ghost" data-k="videos">ভিডিও</button><button class="btn ghost" data-k="music">গান</button><button class="btn ghost" data-k="apps">অ্যাপ</button><button class="btn ghost" data-k="docs">ডকুমেন্ট</button></div>
            <div class="muted sdmx-path"></div><div class="sdmx-rows"></div></div>
        </div>
      </div>
      <div class="err" id="sdmxAccErr"></div></div></section>`));

    const page = q('#sdmxAccess');
    const pane = () => ({ path: '', names: [], items: [], chosen: new Set(), turn: 0 });
    const panes = { here: pane(), there: pane() };
    for (const side in panes) panes[side].el = page.querySelector(`[data-side="${side}"]`);
    let current = 0; // ডান পাশে এখন কোন যন্ত্র
    const places = new Map(), progress = new Map(); // যন্ত্র ধরে ফোল্ডারের জায়গা আর চলমান কাজ
    const show = (on) => {
      page.hidden = !on; btn.classList.toggle('on', on);
      if (on && !own) { const s = q('#sdmxPage'); if (s) s.hidden = true; q('#pane').hidden = true; q('#sdmxPhone').classList.remove('on'); }
    };
    const leave = () => { if (page.hidden) return; show(false); q('#pane').hidden = false; };
    if (own) {
      q('#sdmxAccBack').hidden = true;
      dm.settings().then((s) => { SDMTheme.apply(s.opt && s.opt.theme); if (window.I18N) I18N.set(s.opt && s.opt.lang === 'en' ? 'en' : 'bn'); });
      dm.onTheme((t) => SDMTheme.apply(t)); dm.onLang((l) => { if (window.I18N) I18N.set(l); });
    } else {
      q('#navs').addEventListener('click', (e) => { if (e.target.closest('.nav')) leave(); });
      q('#sdmxPhone').addEventListener('click', () => show(false));
      q('#sdmxAccBack').onclick = leave;
      btn.onclick = () => dm.accWindow();
    }

    const full = (side, it) => (panes[side].path ? panes[side].path + '/' + it.id : it.id);
    const picked = (side) => panes[side].items.filter((it) => panes[side].chosen.has(it.id)).map((it) => ({ path: full(side, it), name: it.name, dir: it.dir }));
    // "ছবি-ভিডিও" ট্যাব: ধরন অনুযায়ী টাইল, ছোট ছবি একটা একটা করে
    let lastKind = 'photos';
    const kindOf = () => (panes.there.path.startsWith('@') ? panes.there.path.slice(1) : '');
    const waiting = []; let thumbing = false;
    const pump = async () => {
      if (thumbing) return; thumbing = true;
      while (waiting.length) {
        const { box, id, at, t } = waiting.shift();
        if (t !== panes.there.turn || id !== current) continue;
        const src = await dm.accThumb(id, at);
        if (src && box.isConnected) { const im = document.createElement('img'); im.alt = ''; im.src = src; box.replaceChildren(im); }
      }
      thumbing = false;
    };
    const seen = new IntersectionObserver((list) => { for (const e of list) if (e.isIntersecting) { seen.unobserve(e.target); waiting.push(e.target.job); } pump(); });
    const tabs = () => {
      const k = kindOf(), el2 = panes.there.el;
      for (const b of el2.querySelectorAll('[data-tab]')) b.className = 'btn ' + ((b.dataset.tab === 'media') === !!k ? 'green' : 'ghost');
      el2.querySelector('.sdmx-kinds').hidden = !k;
      for (const b of el2.querySelectorAll('[data-k]')) b.className = 'btn ' + (b.dataset.k === k ? 'green' : 'ghost');
      el2.querySelector('[data-a="up"]').hidden = el2.querySelector('[data-a="pick"]').hidden = !!k;
      el2.querySelector('.sdmx-rows').classList.toggle('grid', !!k);
    };
    const browse = (k) => {
      const p = panes.there; if (k) lastKind = k;
      p.path = k ? '@' + k : ''; p.names = []; p.items = []; p.chosen.clear(); waiting.length = 0;
      p.el.querySelector('.sdmx-rows').replaceChildren(); p.el.querySelector('.sdmx-path').textContent = '';
      say(''); tabs(); load('there');
    };
    const load = async (side) => {
      const p = panes[side], t = ++p.turn, at = p.path;
      const r = await dm.accList(side, at, current);
      if (t !== p.turn) return;
      const media = side === 'there' && at.startsWith('@');
      if (!r.ok) { say(media && r.error === 'path' ? 'old' : r.error); return; }
      p.items = r.items; p.chosen.clear();
      if (media) {
        p.el.querySelector('.sdmx-path').textContent = r.items.length ? '' : 'এখানে কিছু নেই।';
        p.el.querySelector('.sdmx-rows').replaceChildren(...r.items.map((it) => {
          const b = node('button', 'sdmx-tile'), pic = node('span', 'sdmx-pic', (it.name.split('.').pop() || '?').slice(0, 4).toUpperCase());
          b.title = it.name; b.draggable = true; b.append(pic, node('span', 'sdmx-tname', it.name), node('small', '', size(it.size)));
          b.onclick = () => { const on = !p.chosen.has(it.id); if (on) p.chosen.add(it.id); else p.chosen.delete(it.id); b.classList.toggle('on', on); };
          b.ondragstart = (e) => { if (!p.chosen.has(it.id)) { p.chosen.add(it.id); b.classList.add('on'); } e.dataTransfer.setData('application/x-smartdm-there', '1'); e.dataTransfer.effectAllowed = 'copy'; };
          pic.job = { box: pic, id: current, at: at + '/' + it.id, t };
          if (at === '@photos' || at === '@videos' || at === '@apps') seen.observe(pic);
          return b;
        }));
        return;
      }
      p.el.querySelector('.sdmx-path').textContent = p.names.join(' / ');
      p.el.querySelector('.sdmx-rows').replaceChildren(...r.items.map((it) => {
        const row = node('div', 'sdmx-frow'); row.draggable = !!at;
        row.append(node('span', '', it.dir ? '📁' : '📄'), node('span', 'sdmx-fname', it.name), node('small', 'muted', it.dir ? '' : size(it.size)));
        row.onclick = () => { if (!at) return open(side, it); const on = !p.chosen.has(it.id); if (on) p.chosen.add(it.id); else p.chosen.delete(it.id); row.classList.toggle('on', on); };
        row.ondblclick = () => { if (at && it.dir) open(side, it); };
        row.ondragstart = (e) => {
          if (!p.chosen.has(it.id)) { p.chosen.add(it.id); row.classList.add('on'); }
          e.dataTransfer.setData('application/x-smartdm-' + side, '1'); e.dataTransfer.effectAllowed = 'copy';
        };
        return row;
      }));
    };
    const open = (side, it) => { const p = panes[side]; p.path = full(side, it); p.names.push(it.name); load(side); };
    // কাজ চলার মাঝে অন্য যন্ত্রে গেলে তার তালিকা ঘেঁটে দেওয়া হয় না
    const done = async (r, side, id) => { if (!r || (side === 'there' && id !== current)) return; say(r.ok ? '' : r.error); await load(side); };
    const get = async () => { const id = current, list = picked('there'); if (list.length) await done(await dm.accGet(id, list, panes.here.path), 'here', id); };
    const noDrop = () => !panes.there.path || !!kindOf(); // ফাইল রাখা যায় শুধু ফোল্ডারে
    const put = async () => {
      if (noDrop()) { say('folder'); return; }
      const id = current, list = picked('here'); if (list.length) await done(await dm.accPut(id, list.map((f) => f.path), panes.there.path), 'there', id);
    };
    for (const side in panes) {
      const p = panes[side];
      p.el.querySelector('[data-a="up"]').onclick = () => { if (!p.path) return; p.path = p.path.split('/').slice(0, -1).join('/'); p.names.pop(); load(side); };
      p.el.querySelector('[data-a="move"]').onclick = () => { say(''); (side === 'here' ? put : get)(); };
      const other = side === 'here' ? 'there' : 'here';
      const takes = (types) => types.includes('application/x-smartdm-' + other) || (side === 'there' && types.includes('Files'));
      p.el.addEventListener('dragover', (e) => { if (!takes([...e.dataTransfer.types])) return; e.preventDefault(); e.stopPropagation(); e.dataTransfer.dropEffect = 'copy'; p.el.classList.add('over'); });
      p.el.addEventListener('dragleave', () => p.el.classList.remove('over'));
      p.el.addEventListener('drop', async (e) => {
        p.el.classList.remove('over');
        const types = [...e.dataTransfer.types]; if (!takes(types)) return;
        e.preventDefault(); e.stopPropagation(); say('');
        if (types.includes('application/x-smartdm-' + other)) return side === 'there' ? put() : get();
        if (noDrop()) { say('folder'); return; }
        const id = current;
        await done(await dm.accDrop(id, e.dataTransfer.files, panes.there.path), 'there', id);
      });
    }
    // যেকোনো পাশ বড় করে দেখা, আবার পাশাপাশি
    const two = page.querySelector('.sdmx-two');
    const enlarge = (side) => {
      const on = !two.classList.contains('full-' + side);
      two.classList.remove('full-here', 'full-there'); if (on) two.classList.add('full-' + side);
      page.classList.toggle('wide', on);
      for (const s in panes) panes[s].el.querySelector('[data-a="full"]').textContent = on && s === side ? 'ছোট করুন' : 'বড় করুন';
    };
    for (const side in panes) panes[side].el.querySelector('[data-a="full"]').onclick = () => enlarge(side);
    for (const b of panes.there.el.querySelectorAll('[data-tab]')) b.onclick = () => browse(b.dataset.tab === 'media' ? lastKind : '');
    for (const b of panes.there.el.querySelectorAll('[data-k]')) b.onclick = () => browse(b.dataset.k);
    // পাতার বাকি জায়গায় ফেলা ফাইল যেন "নতুন ডাউনলোড" না হয়
    page.addEventListener('dragover', (e) => e.preventDefault());
    page.addEventListener('drop', (e) => { e.preventDefault(); e.stopPropagation(); });
    page.querySelector('[data-a="pick"]').onclick = async () => { if (noDrop()) { say('folder'); return; } const id = current; await done(await dm.accPick(id, panes.there.path), 'there', id); };
    q('#sdmxAccCancel').onclick = () => dm.accCancel(current);
    q('#sdmxAccClose').onclick = () => dm.accClose(current);
    q('#sdmxAccRevoke').onclick = async () => { if (!confirm('ওই যন্ত্রের পাসওয়ার্ড মুছে সব সংযোগ কেটে দেব?')) return; const r = await dm.accRevoke(current); if (!r.ok) say(r.error); };
    q('#sdmxAccRevokeAll').onclick = async () => { if (!confirm('পাসওয়ার্ড মুছে সব সংযোগ কেটে দেব?')) return; await dm.accRevokeAll(); q('#sdmxAccPw').value = ''; await refresh(); };
    for (const [box, field] of [['#sdmxAccPwShow', '#sdmxAccPw'], ['#sdmxAccTheirShow', '#sdmxAccTheirPw']]) q(box).onchange = (e) => { q(field).type = e.target.checked ? 'text' : 'password'; };
    q('#sdmxAccPwSave').onclick = async () => {
      say(''); const r = await dm.accSetPw(q('#sdmxAccPw').value);
      if (!r.ok) say(r.error); else if (!r.kept) say('nokeep');
      await refresh();
    };
    q('#sdmxAccScreen').onchange = (e) => dm.accScreenOn(e.target.checked);
    q('#sdmxAccView').onclick = () => dm.accView(current);
    q('#sdmxAccCam').onclick = () => dm.accView(current, true);
    q('#sdmxAccClip').onchange = (e) => dm.accClip(e.target.checked);
    dm.accPw().then((p) => { q('#sdmxAccPw').value = p; });

    const bar = () => {
      const p = progress.get(current), b = q('#sdmxAccProg'); b.hidden = !p; if (!p) return;
      b.querySelector('i').style.width = (p.size ? Math.round(p.at * 100 / p.size) : 100) + '%';
      b.querySelector('small').textContent = p.name + '  ' + size(p.at) + ' / ' + size(p.size);
    };
    const icon = (k) => (k === 'phone' ? '📱 ' : '💻 ');
    let others = [];
    const choose = (id) => {
      if (current) places.set(current, { path: panes.there.path, names: panes.there.names });
      current = id;
      const d = others.find((x) => x.id === id); if (!d) return;
      const at = places.get(id) || { path: '', names: [] };
      Object.assign(panes.there, { path: at.path, names: at.names, items: [] });
      panes.there.chosen.clear(); panes.there.el.querySelector('.sdmx-rows').replaceChildren(); panes.there.el.querySelector('.sdmx-path').textContent = '';
      q('#sdmxAccName').textContent = icon(d.kind) + d.name; q('#sdmxAccCam').hidden = d.kind !== 'phone'; window.sdmxPhone && window.sdmxPhone.show(d); page.querySelector('.sdmx-there').textContent = d.name;
      say(''); devs(); bar(); tabs(); load('there');
    };
    const devs = () => q('#sdmxAccDevs').replaceChildren(...others.map((d) => {
      const b = node('button', 'btn ' + (d.id === current ? 'green' : 'ghost'), icon(d.kind) + d.name + (d.busy ? ' ⇅' : ''));
      b.dataset.dev = d.id; b.onclick = () => { if (d.id !== current) choose(d.id); };
      return b;
    }));
    const refresh = async () => {
      const st = await dm.accState(), dlg = q('#sdmxAccAsk');
      if (st.ask) {
        q('#sdmxAccWho').textContent = st.ask.name + ' (' + st.ask.ip + ')'; q('#sdmxAccSas').textContent = st.ask.sas.replace(/(...)/, '$1 '); dlg.dataset.id = st.ask.id;
        if (!dlg.open) dlg.showModal();
      } else if (dlg.open) dlg.close();
      q('#sdmxAccOn').checked = st.on;
      if (!own) q('#sdmxAccBadge').hidden = !st.sessions.length && !st.others.length;
      q('#sdmxAccMe').textContent = st.on ? st.name + '  •  ' + (st.addrs.join('  /  ') || '—') : '';
      q('#sdmxAccWhoList').replaceChildren(...st.sessions.map((s) => {
        const row = node('div', 'sdmx-closed'), info = node('div', ''), x = node('button', 'btn ghost', 'অ্যাক্সেস বন্ধ করুন');
        info.append(node('b', '', (s.kind === 'phone' ? '📱 ' : '💻 ') + s.name), node('small', 'muted', 'এই কম্পিউটারের ফাইল দেখতে পাচ্ছে'));
        x.onclick = () => dm.accEnd(s.id); row.append(info, x); return row;
      }));
      q('#sdmxAccClip').checked = st.clip;
      q('#sdmxAccScreen').checked = st.screen;
      q('#sdmxAccPwState').textContent = st.pwSet ? 'পাসওয়ার্ড চালু আছে। ঘর ফাঁকা রেখে সেভ করলে বন্ধ হবে।' : 'পাসওয়ার্ড বন্ধ আছে।';
      const how = { password: 'পাসওয়ার্ড দিয়ে', ask: 'অনুমতি নিয়ে', locked: 'ভুল পাসওয়ার্ড, আটকানো হয়েছে' };
      q('#sdmxAccLog').replaceChildren(...st.log.map((x) => { const r = node('div', ''); r.append(node('span', '', new Date(x.t).toLocaleString('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) + ' • ' + x.name + ' • '), node('span', '', how[x.how] || '')); return r; }));
      q('#sdmxAccSaved').replaceChildren(...st.saved.map((d) => {
        const wrap = node('span', 'chk sdmx-dev'), b = node('button', 'btn ghost', d.name + ' (' + d.addr + ')' + (d.hasPw ? ' 🔑' : '')), x = node('button', 'sdmx-x', '✕');
        b.onclick = () => { q('#sdmxAccAddr').value = d.addr; q('#sdmxAccKeep').checked = d.hasPw; join(d.addr); };
        x.title = 'ভুলে যান'; x.onclick = () => dm.accForget(d.addr);
        wrap.append(b, x); return wrap;
      }));
      q('#sdmxAccWait').hidden = !st.joining; q('#sdmxAccGo').disabled = st.joining;
      q('#sdmxAccLink').hidden = !st.others.length;
      // নতুন যন্ত্র যুক্ত হলে সেটা সামনে; দেখা যন্ত্রটা চলে গেলে পরেরটা
      const added = st.others.find((d) => !others.some((x) => x.id === d.id));
      const first = !others.length && st.others.length;
      others = st.others;
      for (const id of places.keys()) if (!others.some((d) => d.id === id)) places.delete(id);
      for (const id of progress.keys()) if (!others.some((d) => d.id === id)) progress.delete(id);
      if (first) { panes.here.path = ''; panes.here.names = []; load('here'); }
      if (added) choose(added.id);
      else if (!others.some((d) => d.id === current)) { current = 0; if (others.length) choose(others[0].id); else devs(); }
      else devs();
      q('#sdmxAccCancel').hidden = !others.some((d) => d.id === current && d.busy);
    };
    if (own) show(true);
    dm.onAccState(refresh); refresh();
    dm.onAccCode((c) => { q('#sdmxAccMine').textContent = c.replace(/(...)/, '$1 '); });
    dm.onAccProgress((p) => { if (p.end) progress.delete(p.id); else progress.set(p.id, p); bar(); });
    q('#sdmxAccYes').onclick = () => dm.accAnswer(q('#sdmxAccAsk').dataset.id, true);
    q('#sdmxAccNo').onclick = () => dm.accAnswer(q('#sdmxAccAsk').dataset.id, false);
    q('#sdmxAccOn').onchange = async (e) => { say(''); const r = await dm.accOn(e.target.checked); if (!r.ok) say(r.error); await refresh(); };
    const join = async (addr) => { if (!addr) return; say(''); q('#sdmxAccMine').textContent = '…'; const r = await dm.accConnect(addr, q('#sdmxAccTheirPw').value, q('#sdmxAccKeep').checked); if (!r.ok && r.error !== 'cancelled') say(r.error); else if (r.ok) q('#sdmxAccTheirPw').value = ''; await refresh(); };
    q('#sdmxAccGo').onclick = () => join(q('#sdmxAccAddr').value.trim());
    q('#sdmxAccAbort').onclick = () => dm.accAbort();
    q('#sdmxAccFind').onclick = async () => {
      say(''); q('#sdmxAccFound').textContent = 'খোঁজা হচ্ছে…';
      const list = await dm.accFind();
      q('#sdmxAccFound').replaceChildren(...(list.length ? list.map((d) => { const b = node('button', 'btn ghost', (d.kind === 'phone' ? '📱 ' : '💻 ') + d.name); b.onclick = () => join(d.addr); return b; }) : [node('span', 'muted', 'কিছু পাওয়া যায়নি। ঠিকানা লিখুন।')]));
    };

    // ফাইল পাঠাতে চাইলে "নেব / নেব না"
    if (own) return;
    document.body.appendChild(el('<dialog id="sdmxTake" class="glass"><div class="dhead">ফাইল পাঠাতে চায়</div><div><b id="sdmxTakeWho"></b></div><div class="muted" id="sdmxTakeWhat"></div><div class="frow"><span class="grow"></span><button class="btn ghost" id="sdmxTakeNo">নেব না</button><button class="btn green" id="sdmxTakeYes">নেব</button></div></dialog>'));
    const takeShow = async () => {
      const t = await dm.takeState(), dlg = q('#sdmxTake');
      if (!t) { if (dlg.open) dlg.close(); return; }
      q('#sdmxTakeWho').textContent = t.from; q('#sdmxTakeWhat').textContent = t.count + ' × ' + size(t.size) + '  •  ' + t.first; dlg.dataset.id = t.id;
      if (!dlg.open) dlg.showModal();
    };
    dm.onShareState(takeShow); takeShow();
    q('#sdmxTakeYes').onclick = () => dm.takeAnswer(q('#sdmxTake').dataset.id, true);
    q('#sdmxTakeNo').onclick = () => dm.takeAnswer(q('#sdmxTake').dataset.id, false);
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
