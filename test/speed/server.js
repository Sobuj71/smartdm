// পরীক্ষার স্থানীয় সার্ভার (Range সহ)। node server.js <port>
const http = require('http');
const SIZE = 512 * 1024 * 1024, block = Buffer.alloc(64 * 1024, 7);
http.createServer((q, res) => {
  let a = 0, b = SIZE - 1; const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || '');
  if (m) { a = +m[1]; if (m[2]) b = +m[2]; res.writeHead(206, { 'Content-Range': `bytes ${a}-${b}/${SIZE}`, 'Content-Length': b - a + 1, 'Accept-Ranges': 'bytes' }); }
  else res.writeHead(200, { 'Content-Length': SIZE, 'Accept-Ranges': 'bytes' });
  let left = b - a + 1; res.on('error', () => {});
  const w = () => { while (left > 0) { const c = left < block.length ? block.subarray(0, left) : block; left -= c.length; if (!res.write(c)) return res.once('drain', w); } res.end(); };
  w();
}).listen(+process.argv[2] || 8765, '127.0.0.1');
