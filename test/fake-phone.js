'use strict';
// পরীক্ষার ফোন: android-এর Share.java যেভাবে যুক্ত পিসিকে তালিকা, ছোট ছবি আর ফাইল দেয় সেভাবে
const http = require('http');
const fs = require('fs');

module.exports = function fakePhone({ token, files, thumb, port = 0, onBye = () => {} }) {
  const server = http.createServer((req, res) => {
    const json = (st, o) => { res.writeHead(st, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(o)); };
    if (req.headers['x-smartdm-code'] !== token()) return json(403, { ok: false });
    const u = new URL(req.url, 'http://x'), f = files.find((x) => x.id === u.searchParams.get('id'));
    if (u.pathname === '/hello') return json(200, { ok: true, app: 'SmartDM', pc: 'Test Phone', kind: 'phone', files: true });
    if (u.pathname === '/bye') { onBye(); return json(200, { ok: true }); }
    if (u.pathname === '/list') { const l = files.filter((x) => x.kind === u.searchParams.get('kind')); return json(200, { ok: true, total: l.length, items: l.map((x) => ({ id: x.id, name: x.name, size: fs.statSync(x.path).size })) }); }
    if (u.pathname === '/thumb' && f && thumb) { res.writeHead(200, { 'Content-Type': 'image/png' }); return res.end(thumb); }
    if (u.pathname === '/get' && f) { res.writeHead(200, { 'Content-Length': fs.statSync(f.path).size }); return fs.createReadStream(f.path).pipe(res); }
    json(404, { ok: false });
  });
  return new Promise((r) => server.listen(port, '127.0.0.1', () => r(server)));
};
