'use strict';
// ফোন থেকে পিসিতে লিংক: একই Wi-Fi-তে থাকা ফোনের SmartDM পিসির এই ছোট সার্ভারে লিংক পাঠায়।
// কোনো অনলাইন সার্ভার লাগে না, তাই খরচও নেই। জোড়া দেওয়ার কোড ছাড়া কেউ লিংক পাঠাতে পারে না।
const http = require('http');
const os = require('os');
const crypto = require('crypto');

const PORT = 6801;
const ALPHA = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'; // গুলিয়ে যায় এমন অক্ষর (O/0, I/1/L) বাদ
function newCode(n = 8) { const b = crypto.randomBytes(n); let s = ''; for (let i = 0; i < n; i++) s += ALPHA[b[i] % ALPHA.length]; return s; }
const norm = (c) => String(c || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
function same(a, b) { const x = Buffer.from(norm(a)), y = Buffer.from(norm(b)); return x.length === y.length && x.length > 0 && crypto.timingSafeEqual(x, y); }

// এই পিসির লোকাল নেটওয়ার্কের ঠিকানা (Wi-Fi/LAN), VirtualBox বা VPN-এর মতো ঠিকানা পরে
function lanAddrs() {
  const out = [];
  for (const [name, list] of Object.entries(os.networkInterfaces())) {
    for (const a of list || []) {
      if (a.family !== 'IPv4' && a.family !== 4) continue;
      if (a.internal || /^169\.254\./.test(a.address)) continue;
      // VirtualBox-এর হোস্ট-ওনলি অ্যাডাপ্টার Windows-এ প্রায়ই "Ethernet 2" নামে থাকে, তাই ঠিকানা দেখেও চেনা
      const virt = /virtual|vmware|vbox|hyper-v|vethernet|docker|wsl|tailscale|zerotier|loopback/i.test(name) || /^192\.168\.56\./.test(a.address);
      const priv = /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(a.address);
      out.push({ ip: a.address, score: (priv ? 0 : 2) + (virt ? 4 : 0) + (/wi-?fi|wlan|wireless/i.test(name) ? -1 : 0) });
    }
  }
  return out.sort((x, y) => x.score - y.score).map((x) => x.ip).slice(0, 4);
}

// জোড়া দেওয়ার QR-এ যা থাকে: smartdm://pc?a=ঠিকানা১,ঠিকানা২&p=পোর্ট&t=কোড&n=পিসির নাম
function pairText(code, port = PORT) {
  return `smartdm://pc?a=${lanAddrs().join(',')}&p=${port}&t=${norm(code)}&n=${encodeURIComponent(os.hostname().slice(0, 40))}`;
}

function start({ code, port = PORT, host = '0.0.0.0', onLink }) {
  const hits = new Map(); // ঠিকানা অনুযায়ী মিনিটে কতবার
  const server = http.createServer((req, res) => {
    const json = (st, o) => { res.writeHead(st, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(o)); };
    const ip = req.socket.remoteAddress || '';
    const now = Date.now(), h = hits.get(ip) || { t: now, n: 0, bad: 0 };
    if (now - h.t > 60000) { h.t = now; h.n = 0; h.bad = 0; }
    h.n++; hits.set(ip, h);
    if (h.n > 60 || h.bad > 10) return json(429, { ok: false, error: 'too many' });
    if (!same(req.headers['x-smartdm-code'], code())) { h.bad++; return json(403, { ok: false, error: 'wrong code' }); }
    if (req.method === 'GET' && req.url === '/hello') return json(200, { ok: true, app: 'SmartDM', pc: os.hostname() });
    if (req.method === 'POST' && req.url === '/send') {
      let body = '';
      req.on('data', (d) => { body += d; if (body.length > 20000) req.destroy(); });
      req.on('end', () => {
        try {
          const d = JSON.parse(body || '{}'); const url = String(d.url || '').trim();
          if (!/^https?:\/\//i.test(url) || url.length > 4000) return json(400, { ok: false, error: 'bad link' });
          new URL(url);
          onLink({ url, title: String(d.title || '').slice(0, 200), video: !!d.video });
          json(200, { ok: true });
        } catch (e) { json(400, { ok: false, error: 'bad request' }); }
      });
      return;
    }
    json(404, { ok: false });
  });
  return new Promise((resolve, reject) => { server.once('error', reject); server.listen(port, host, () => resolve(server)); });
}

module.exports = { start, newCode, pairText, lanAddrs, norm, same, PORT };
