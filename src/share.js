'use strict';
// পিসি থেকে ফোনে বা অন্য পিসিতে ফাইল পাঠানো: কাছের যন্ত্র খোঁজা, জোড়া দেওয়া আর পাঠানো। সব একই Wi-Fi-র ভেতরে।
const http = require('http');
const fs = require('fs');
const os = require('os');
const path = require('path');
const crypto = require('crypto');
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
      found.set(r.address + ':' + (+port), { addr: r.address + ':' + (+port), name: String(name || '').slice(0, 40), kind: kind === 'phone' ? 'phone' : 'pc' });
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
        try { const j = JSON.parse(b); resolve(res.statusCode === 200 && j.ok ? { ok: true, name: String(j.pc || ''), files: !!j.files, closed: !!j.closed, v: +j.v || 1, text: !!j.text } : { ok: false, error: 'unreachable' }); } catch (e) { resolve({ ok: false, error: 'unreachable' }); }
      });
    });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', () => resolve({ ok: false, error: 'unreachable' }));
    req.end();
  });
}

// অন্য যন্ত্রকে আগেই তালিকাটা জানানো; সেখানে "নেব" চাপা পর্যন্ত অপেক্ষা। না নিলে 'declined'।
// পুরনো ভার্সন না বুঝলেও ফাইল যায়
function offer(addr, code, batch, files) {
  return new Promise((resolve) => {
    const body = Buffer.from(JSON.stringify({ batch, from: os.hostname().slice(0, 40), files }));
    const req = http.request({ ...hostPort(addr), method: 'POST', path: '/offer', headers: { 'X-SmartDM-Code': norm(code), 'Content-Type': 'application/json', 'Content-Length': body.length }, timeout: 75000 }, (res) => { let b = ''; res.on('data', (d) => { b = (b + d).slice(0, 300); }); res.on('end', () => resolve(res.statusCode === 200 ? true : res.statusCode === 403 && b.includes('declined') ? 'declined' : false)); });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', () => resolve(false));
    req.end(body);
  });
}

function sendFile(addr, code, file, onProgress = () => {}, { batch, index, signal, rel, key, offset = 0 } = {}) {
  return new Promise((resolve) => {
    let size;
    try { const st = fs.statSync(file); if (!st.isFile()) return resolve(false); size = st.size; } catch (e) { return resolve(false); }
    if (offset > size) offset = 0;
    let done = offset;
    const req = http.request({ ...hostPort(addr), method: 'POST', signal, path: '/file?name=' + encodeURIComponent(path.basename(file)) + (batch ? '&batch=' + encodeURIComponent(batch) + '&i=' + index : '') + (rel ? '&rel=' + encodeURIComponent(rel) : '') + (key ? '&key=' + key + '&off=' + offset : ''), headers: { 'X-SmartDM-Code': norm(code), 'Content-Length': size - offset, 'Content-Type': 'application/octet-stream' }, timeout: 180000 }, (res) => {
      res.resume(); res.on('end', () => resolve(res.statusCode === 200));
    });
    req.on('timeout', () => req.destroy(new Error('timeout'))); // অন্য প্রান্ত বড় ফাইল গুছিয়ে উত্তর দিতে সময় নেয়
    const rs = offset === size && size > 0 ? require('stream').Readable.from([]) : fs.createReadStream(file, { start: offset });
    const fail = () => { rs.destroy(); req.destroy(); resolve(false); };
    req.on('error', fail); rs.on('error', fail);
    rs.on('data', (d) => { done += d.length; onProgress(done, size); });
    rs.pipe(req);
  });
}

// বাছা ফাইল আর ফোল্ডার থেকে পাঠানোর তালিকা; rel হলো ফোল্ডারের ভেতরের পথ। লিংক-ফোল্ডার ধরা হয় না।
const MAX_FILES = 2000;
function expand(paths, max = MAX_FILES) {
  const out = []; let more = false;
  const walk = (p, rel, depth) => {
    let st; try { st = depth ? fs.lstatSync(p) : fs.statSync(p); } catch (e) { if (!depth) out.push({ path: p, name: path.basename(p), rel: '', size: 0, mtime: 0 }); return; }
    if (st.isFile()) {
      if (out.length >= max) { more = true; return; }
      out.push({ path: p, name: path.basename(p), rel, size: st.size, mtime: Math.round(st.mtimeMs) });
    } else if (st.isDirectory() && depth < 12 && !more) {
      let names = []; try { names = fs.readdirSync(p); } catch (e) { return; }
      for (const n of names.sort()) walk(path.join(p, n), rel ? rel + '/' + path.basename(p) : path.basename(p), depth + 1);
    }
  };
  for (const p of paths) walk(p, '', 0);
  return { files: out, more };
}
const keyOf = (from, f) => crypto.createHash('sha1').update([from, f.rel, f.name, f.size, f.mtime].join('\n')).digest('hex').slice(0, 32);

// কেটে যাওয়া অংশ অন্য প্রান্তে কতটা আছে
function have(addr, code, key, timeout = 5000) {
  return new Promise((resolve) => {
    const req = http.request({ ...hostPort(addr), path: '/have?key=' + key, headers: { 'X-SmartDM-Code': norm(code) }, timeout }, (res) => {
      let b = ''; res.on('data', (d) => { b += d; if (b.length > 2000) req.destroy(); });
      res.on('end', () => { try { resolve(Math.max(0, +JSON.parse(b).size || 0)); } catch (e) { resolve(0); } });
    });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', () => resolve(0));
    req.end();
  });
}

function sendText(addr, code, text, from = os.hostname().slice(0, 40)) {
  return new Promise((resolve) => {
    const body = Buffer.from(JSON.stringify({ from, text: String(text).slice(0, 20000) }));
    const req = http.request({ ...hostPort(addr), method: 'POST', path: '/text', headers: { 'X-SmartDM-Code': norm(code), 'Content-Type': 'application/json', 'Content-Length': body.length }, timeout: 8000 }, (res) => { res.resume(); res.on('end', () => resolve(res.statusCode === 200)); });
    req.on('timeout', () => req.destroy(new Error('timeout')));
    req.on('error', () => resolve(false));
    req.end(body);
  });
}

// পুরো তালিকা পাঠানো। নতুন ভার্সনের কাছে: ছোট ফাইল একসাথে চারটা, কেটে গেলে যেখানে থেমেছিল সেখান থেকে আবার।
const SMALL = 4 * 1048576;
async function sendAll(addr, code, files, { batch, signal, peer = {}, onState = () => {}, retryMs = 2000, from = os.hostname().slice(0, 40) } = {}) {
  const smart = peer.v >= 2;
  const results = new Array(files.length).fill(false);
  const one = async (i) => {
    const f = files[i], key = smart ? keyOf(from, f) : '';
    onState(i, { state: 'running' });
    for (let attempt = 0; attempt < (smart ? 3 : 1) && !(signal && signal.aborted); attempt++) {
      if (attempt) await new Promise((r) => setTimeout(r, retryMs * attempt));
      const offset = key && (attempt || f.size >= SMALL) ? Math.min(f.size, await have(addr, code, key)) : 0;
      results[i] = await sendFile(addr, code, f.path, (done) => onState(i, { done }), { batch, index: i, signal, rel: smart ? f.rel : '', key, offset });
      if (results[i]) break;
    }
    onState(i, { state: results[i] ? 'done' : 'failed' });
  };
  const small = [], big = [];
  files.forEach((f, i) => (smart && f.size < SMALL ? small : big).push(i));
  const pump = async () => { while (small.length && !(signal && signal.aborted)) await one(small.shift()); };
  await Promise.all([pump(), pump(), pump(), pump()]);
  for (const i of big) { if (signal && signal.aborted) break; await one(i); }
  return results;
}

module.exports = { find, hello, offer, sendFile, sendText, sendAll, expand, keyOf, have, hostPort, broadcasts, MAX_FILES };
