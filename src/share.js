'use strict';
// পিসি থেকে ফোনে বা অন্য পিসিতে ফাইল পাঠানো: কাছের যন্ত্র খোঁজা, জোড়া দেওয়া আর পাঠানো। সব একই Wi-Fi-র ভেতরে।
const http = require('http');
const fs = require('fs');
const os = require('os');
const path = require('path');
const dgram = require('dgram');
const { norm, PORT, FIND_PORT } = require('./phone');

function broadcasts() {
  const out = new Set(['255.255.255.255']);
  for (const list of Object.values(os.networkInterfaces())) {
    for (const a of list || []) {
      if ((a.family !== 'IPv4' && a.family !== 4) || a.internal) continue;
      const ip = a.address.split('.'), m = a.netmask.split('.');
      out.add(ip.map((x, i) => (Number(x) | (~Number(m[i]) & 255))).join('.'));
    }
  }
  return [...out];
}

// যেসব যন্ত্রে "নিন" চালু আছে
function find({ ms = 1500, findPort = FIND_PORT, targets = broadcasts(), self = os.hostname().slice(0, 40) } = {}) {
  return new Promise((resolve) => {
    const found = new Map(), s = dgram.createSocket('udp4');
    const end = () => { try { s.close(); } catch (e) { /* ignore */ } resolve([...found.values()]); };
    s.on('error', end);
    s.on('message', (m, r) => {
      const [tag, port, name, kind] = m.toString().split('\n');
      if (tag !== 'SMARTDM!1' || !(+port > 0) || name === self) return;
      found.set(name + ':' + port, { addr: r.address + ':' + (+port), name: String(name || '').slice(0, 40), kind: kind === 'phone' ? 'phone' : 'pc' });
    });
    s.bind(0, () => {
      s.setBroadcast(true);
      for (const t of targets) s.send('SMARTDM?1', findPort, t, () => {});
      setTimeout(end, ms);
    });
  });
}

function hostPort(addr) {
  const [host, port] = String(addr || '').trim().replace(/^https?:\/\//, '').replace(/\/.*$/, '').split(':');
  return { host, port: +port || PORT };
}

function hello(addr, code, timeout = 4000) {
  return new Promise((resolve) => {
    const req = http.request({ ...hostPort(addr), path: '/hello', headers: { 'X-SmartDM-Code': norm(code) }, timeout }, (res) => {
      let b = ''; res.on('data', (d) => { b += d; if (b.length > 2000) req.destroy(); });
      res.on('end', () => {
        if (res.statusCode === 403) return resolve({ ok: false, error: 'code' });
        try { const j = JSON.parse(b); resolve(res.statusCode === 200 && j.ok ? { ok: true, name: String(j.pc || ''), files: !!j.files, closed: !!j.closed } : { ok: false, error: 'unreachable' }); } catch (e) { resolve({ ok: false, error: 'unreachable' }); }
      });
    });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', () => resolve({ ok: false, error: 'unreachable' }));
    req.end();
  });
}

// অন্য যন্ত্রকে আগেই তালিকাটা জানানো; পুরনো ভার্সন না বুঝলেও ফাইল যায়
function offer(addr, code, batch, files) {
  return new Promise((resolve) => {
    const body = Buffer.from(JSON.stringify({ batch, from: os.hostname().slice(0, 40), files }));
    const req = http.request({ ...hostPort(addr), method: 'POST', path: '/offer', headers: { 'X-SmartDM-Code': norm(code), 'Content-Type': 'application/json', 'Content-Length': body.length }, timeout: 8000 }, (res) => { res.resume(); res.on('end', () => resolve(res.statusCode === 200)); });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', () => resolve(false));
    req.end(body);
  });
}

function sendFile(addr, code, file, onProgress = () => {}, { batch, index, signal } = {}) {
  return new Promise((resolve) => {
    let size;
    try { const st = fs.statSync(file); if (!st.isFile()) return resolve(false); size = st.size; } catch (e) { return resolve(false); }
    let done = 0;
    const req = http.request({ ...hostPort(addr), method: 'POST', signal, path: '/file?name=' + encodeURIComponent(path.basename(file)) + (batch ? '&batch=' + encodeURIComponent(batch) + '&i=' + index : ''), headers: { 'X-SmartDM-Code': norm(code), 'Content-Length': size, 'Content-Type': 'application/octet-stream' } }, (res) => {
      res.resume(); res.on('end', () => resolve(res.statusCode === 200));
    });
    req.setTimeout(180000, () => req.destroy(new Error('timeout'))); // অন্য প্রান্ত বড় ফাইল গুছিয়ে উত্তর দিতে সময় নেয়
    const rs = fs.createReadStream(file);
    const fail = () => { rs.destroy(); req.destroy(); resolve(false); };
    req.on('error', fail); rs.on('error', fail);
    rs.on('data', (d) => { done += d.length; onProgress(done, size); });
    rs.pipe(req);
  });
}

module.exports = { find, hello, offer, sendFile, hostPort, broadcasts };
