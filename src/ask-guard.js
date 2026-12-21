// ব্রাউজার থেকে একসাথে অনেক লিংক এলে (যেমন Chrome চালুর সময় পুরনো ডাউনলোড আবার পাঠালে)
// প্রতিটার জন্য আলাদা জানালা না খুলে: প্রথমটা সাথে সাথে, বাকিগুলো একটা তালিকায়।
// একই লিংকের জানালা আগে থেকে খোলা থাকলে নতুন জানালা খোলে না, সেটাকেই সামনে আনে।
function createAskGuard({ open, batch, burstMs = 4000, settleMs = 1500, now = Date.now, setT = setTimeout, clearT = clearTimeout }) {
  const wins = new Map(); // url -> জানালা
  let last = -Infinity, timer = null, burst = [];
  const isOpen = (w) => w && !(w.isDestroyed && w.isDestroyed());
  function openOne(d) {
    const w = open(d);
    if (w) { wins.set(d.url, w); if (w.on) w.on('closed', () => { if (wins.get(d.url) === w) wins.delete(d.url); }); }
  }
  function flush() {
    timer = null; const b = burst.splice(0);
    if (!b.length) return;
    if (b.length === 1) return openOne(b[0]);
    batch({ links: b.map((x) => ({ url: x.url, text: x.filename || '' })), referrer: b[0].referrer || '', cookie: '' });
  }
  return function ask(d) {
    const t = now();
    const w = wins.get(d.url);
    if (isOpen(w)) { if (w.show) w.show(); if (w.focus) w.focus(); last = t; return; }
    if (burst.some((x) => x.url === d.url)) { last = t; return; }
    const quiet = t - last > burstMs && !burst.length;
    last = t;
    if (quiet) return openOne(d);
    burst.push(d);
    if (timer) clearT(timer);
    timer = setT(flush, settleMs);
  };
}
module.exports = { createAskGuard };
