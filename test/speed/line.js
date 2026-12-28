// বাড়ির লাইনের মতো সার্ভার: সব কানেকশন মিলিয়ে TOTAL, প্রতি কানেকশনে PER (MB/s, 0 = সীমাহীন)। node line.js <port> <total> <per>
const http = require('http');
const [port, total, per] = process.argv.slice(2).map(Number);
const block = Buffer.alloc(64 * 1024, 7), live = new Set(); let turn = 0, budget = 0, last = Date.now();
setInterval(() => {
  const now = Date.now(), dt = (now - last) / 1000; last = now;
  budget = total ? Math.min(total * 1048576 * 0.2, budget + total * 1048576 * dt) : Infinity;
  for (const c of live) c.own = per ? Math.min(per * 1048576 * 0.2, c.own + per * 1048576 * dt) : Infinity;
  const list = [...live]; let moved = true;
  while (budget >= 1 && moved) {
    moved = false;
    for (let i = 0; i < list.length && budget >= 1; i++) {
      const c = list[(turn + i) % list.length];
      if (!live.has(c) || c.res.writableNeedDrain || c.own < 1 || c.left <= 0) continue;
      const n = Math.floor(Math.min(16 * 1024, c.left, c.own, budget));
      c.res.write(block.subarray(0, n)); c.left -= n; c.own -= n; budget -= n; moved = true;
      if (c.left <= 0) { live.delete(c); c.res.end(); }
    }
    turn++;
  }
}, 10);
http.createServer((q, res) => {
  const size = +(/size=(\d+)/.exec(q.url) || [0, 50])[1] * 1048576;
  let a = 0, b = size - 1; const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || '');
  if (m) { a = +m[1]; if (m[2]) b = +m[2]; res.writeHead(206, { 'Content-Range': `bytes ${a}-${b}/${size}`, 'Content-Length': b - a + 1, 'Accept-Ranges': 'bytes' }); }
  else res.writeHead(200, { 'Content-Length': size, 'Accept-Ranges': 'bytes' });
  const c = { res, left: b - a + 1, own: 0 }; live.add(c); res.on('close', () => live.delete(c)); res.on('error', () => live.delete(c));
}).listen(port, '127.0.0.1');
