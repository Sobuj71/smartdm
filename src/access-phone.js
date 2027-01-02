// যুক্ত ফোনের পাতা: বাঁ পাশে নোটিফিকেশন, উপরে ফাইল / মেসেজ / কল / অ্যাপ
(function () {
  let phoneTabs = null;
  // পাতাটা পরে আঁকা হয়, তাই প্রথম সংযোগের সময় বানানো হয়
  const build = () => {
  const box = document.querySelector('#sdmxAccLink');
  const node = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text !== undefined) e.textContent = text; return e; };
  const q = (s) => wrap.querySelector(s) || side.querySelector(s);
  const wrap = node('div', 'sdmx-phone');
  wrap.hidden = true;
  // চওড়া জানালায় Phone Link-এর মতো: নোটিফিকেশন বাঁ পাশে, বাকি সব ডান পাশে
  const side = node('aside', 'sdmx-aside');
  side.hidden = true;
  wrap.innerHTML = `<style>@media(min-width:1080px){.sdmx-wrap:has(#sdmxAccLink.has-phone){max-width:1240px!important}#sdmxAccLink.has-phone:not([hidden]){display:grid;grid-template-columns:290px minmax(0,1fr);column-gap:14px;align-content:start}#sdmxAccLink.has-phone>*{grid-column:2}#sdmxAccLink.has-phone>.sdmx-aside{grid-column:1;grid-row:1/span 8}.sdmx-aside .sheet{max-height:640px}}.sdmx-aside .sheet{max-height:320px;overflow:auto;display:flex;flex-direction:column;gap:6px;margin-top:8px}.sdmx-aside .item{border:1px solid rgba(128,128,160,.35);border-radius:10px;padding:8px 10px;white-space:pre-wrap;overflow-wrap:anywhere}.sdmx-aside input{font:inherit;padding:6px 10px;border-radius:8px;border:1px solid rgba(128,128,160,.5);background:transparent;color:inherit;min-width:0}.sdmx-aside .line{display:flex;gap:8px;margin-top:6px}.sdmx-aside .line input.grow{flex:1}.sdmx-phone .tabs{display:flex;gap:8px;margin:10px 0;flex-wrap:wrap}.sdmx-phone .sheet{max-height:420px;overflow:auto;display:flex;flex-direction:column;gap:6px}.sdmx-phone .item{border:1px solid rgba(128,128,160,.35);border-radius:10px;padding:8px 10px;white-space:pre-wrap;overflow-wrap:anywhere}.sdmx-phone .item.out{margin-left:40px}.sdmx-phone input{font:inherit;padding:6px 10px;border-radius:8px;border:1px solid rgba(128,128,160,.5);background:transparent;color:inherit}.sdmx-phone .line{display:flex;gap:8px;margin-top:6px}.sdmx-phone .line input.grow{flex:1}</style>
    <div class="tabs"><button class="btn green" data-p="files">ফাইল</button><button class="btn ghost" data-p="sms">মেসেজ</button><button class="btn ghost" data-p="calls">কল</button><button class="btn ghost" data-p="apps">অ্যাপ</button></div>
    <div data-s="sms" hidden><div class="line"><input data-r="to" placeholder="নম্বর"><input class="grow" data-r="body" placeholder="মেসেজ লিখুন"><button class="btn green" data-r="send">পাঠান</button></div><div class="sheet" data-r="sms"></div></div>
    <div data-s="calls" hidden><div class="line"><input class="grow" data-r="number" placeholder="নম্বর"><button class="btn green" data-r="dial">কল করুন</button><button class="btn" data-r="answer">কল ধরুন</button><button class="btn ghost" data-r="hang">কল কাটুন</button></div><div class="muted">কথা ফোনেই বলতে হবে; ল্যাপটপে শুধু কল করা, ধরা আর কাটা যায়।</div></div>
    <div data-s="apps" hidden><div class="muted">অ্যাপে চাপলে ফোনে খোলে। ল্যাপটপে চালাতে "স্ক্রিন দেখুন ও চালান" খুলুন।</div><div class="tabs" data-r="apps"></div></div>`;
  side.innerHTML = '<b>ফোনের নোটিফিকেশন</b><div><small class="muted" data-r="note"></small></div><div class="sheet" data-r="notes"></div>';
  box.insertBefore(wrap, box.querySelector('.sdmx-two'));
  box.insertBefore(side, box.firstChild);
  const files = box.querySelector('.sdmx-two');
  let id = null, page = 'files', timer = null, shown = '';
  const say = (t) => { q('[data-r="note"]').textContent = t; };
  const ask = async (cmd) => {
    const r = await dm.accPhone(id, cmd);
    if (r.ok) return r.data;
    say(r.error === 'off' ? 'ফোনে "মেসেজ, নোটিফিকেশন আর কল ল্যাপটপে" চালু নেই।' : 'ফোন থেকে আনা যাচ্ছে না।');
    return null;
  };
  const did = async (cmd, ok) => { const d = await ask(cmd); if (d) say(d.done ? ok : 'হয়নি। ফোনে অনুমতি দেওয়া আছে কিনা দেখুন।'); return !!(d && d.done); };
  const when = (t) => new Date(t).toLocaleString();
  const noteItem = (n) => {
    const it = node('div', 'item');
    it.append(node('b', '', n.app + (n.title ? ' · ' + n.title : '')), node('div', '', n.text));
    const line = node('div', 'line');
    if (n.reply) {
      const input = node('input', 'grow'); input.placeholder = 'উত্তর লিখে Enter দিন';
      input.onkeydown = async (e) => { if (e.key === 'Enter' && input.value && (await did({ t: 'reply', key: n.key, text: input.value }, 'উত্তর গেছে।'))) input.value = ''; };
      line.append(input);
    }
    const x = node('button', 'btn ghost', 'সরান'); x.onclick = async () => { if (await did({ t: 'dismiss', key: n.key }, '')) it.remove(); };
    line.append(x); it.append(line);
    return it;
  };
  const state = async () => {
    const me = id, d = await ask({ t: 'state' });
    if (!d || me !== id) return;
    const key = JSON.stringify(d.notes);
    // কিছু না বদলালে বা উত্তর লেখার মাঝে তালিকা নতুন করে আঁকা হয় না
    if (key !== shown && !q('[data-r="notes"]').contains(document.activeElement)) {
      shown = key;
      q('[data-r="notes"]').replaceChildren(...(d.notes.length ? d.notes.sort((a, b) => b.time - a.time).map(noteItem) : [node('div', 'muted', d.can.notes ? 'কোনো নোটিফিকেশন নেই।' : 'ফোনে নোটিফিকেশন দেখার অনুমতি দেওয়া নেই।')]));
    }
    if (d.call === 'ringing') say('ফোনে কল আসছে।'); else if (d.call === 'offhook') say('ফোনে কল চলছে।');
  };
  const loadSms = async () => {
    const d = await ask({ t: 'sms' });
    if (d) q('[data-r="sms"]').replaceChildren(...d.sms.map((m) => {
      const it = node('div', 'item' + (m.out ? ' out' : ''));
      it.append(node('b', '', m.addr), node('small', 'muted', ' ' + when(m.time)), node('div', '', m.text));
      it.onclick = () => { q('[data-r="to"]').value = m.addr; };
      return it;
    }));
  };
  const loadApps = async () => {
    const d = await ask({ t: 'apps' });
    if (d) q('[data-r="apps"]').replaceChildren(...d.apps.map((a) => {
      const b = node('button', 'btn ghost', a.name); b.onclick = () => did({ t: 'open', pkg: a.pkg }, 'ফোনে খোলা হয়েছে।'); return b;
    }));
  };
  const go = (p) => {
    page = p;
    for (const b of wrap.querySelectorAll('[data-p]')) b.className = 'btn ' + (b.dataset.p === p ? 'green' : 'ghost');
    for (const s of wrap.querySelectorAll('[data-s]')) s.hidden = s.dataset.s !== p;
    files.hidden = p !== 'files';
    if (p === 'sms') loadSms();
    if (p === 'apps') loadApps();
  };
  for (const b of wrap.querySelectorAll('[data-p]')) b.onclick = () => go(b.dataset.p);
  q('[data-r="send"]').onclick = async () => {
    const number = q('[data-r="to"]').value.trim(), text = q('[data-r="body"]').value;
    if (number && text && (await did({ t: 'smsSend', number, text }, 'মেসেজ পাঠানো হয়েছে।'))) { q('[data-r="body"]').value = ''; setTimeout(loadSms, 1500); }
  };
  q('[data-r="dial"]').onclick = () => { const number = q('[data-r="number"]').value.trim(); if (number) did({ t: 'dial', number }, 'কল যাচ্ছে।'); };
  q('[data-r="answer"]').onclick = () => did({ t: 'answer' }, 'কল ধরা হয়েছে।');
  q('[data-r="hang"]').onclick = () => did({ t: 'hangup' }, 'কল কাটা হয়েছে।');
  return {
    show(d) {
      clearInterval(timer); timer = null; id = d.id; shown = ''; say('');
      wrap.hidden = side.hidden = d.kind !== 'phone';
      box.classList.toggle('has-phone', d.kind === 'phone');
      q('[data-r="notes"]').replaceChildren(); q('[data-r="sms"]').replaceChildren(); q('[data-r="apps"]').replaceChildren();
      go('files');
      if (d.kind !== 'phone') return;
      state(); timer = setInterval(() => { if (!box.hidden) state(); }, 4000);
    },
  };
  };
  window.sdmxTabs = { show: (d) => { (phoneTabs = phoneTabs || build()).show(d); } };
})();
