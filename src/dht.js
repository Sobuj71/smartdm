'use strict';
// DHT শুরু করার ঠিকানা খোঁজা। aria2 নিজে কোনো শুরুর ঠিকানা জানে না, আর পরিচিত রাউটারগুলো দিলেও
// token ছাড়া উত্তর দেয় বলে aria2 আটকে যায়। তাই রাউটার থেকে একটা সাধারণ নোড বের করে সেটাই দেওয়া হয়।
const dgram = require('dgram');
const crypto = require('crypto');

const ROUTERS = [['router.bittorrent.com', 6881], ['dht.transmissionbt.com', 6881], ['router.utorrent.com', 6881], ['dht.libtorrent.org', 25401]];

function query(q, target) {
  const id = crypto.randomBytes(20), key = q === 'find_node' ? '6:target' : '9:info_hash';
  return Buffer.concat([Buffer.from('d1:ad2:id20:'), id, Buffer.from(key + '20:'), target, Buffer.from(`e1:q${q.length}:${q}1:t2:sd1:y1:qe`)]);
}

// উত্তরের "nodes" অংশ: প্রতিটা ২৬ বাইট (২০ আইডি, ৪ IP, ২ পোর্ট)
function parseNodes(msg) {
  const at = msg.indexOf('5:nodes');
  if (at < 0) return [];
  const m = /^(\d+):/.exec(msg.toString('latin1', at + 7, at + 14));
  if (!m) return [];
  const from = at + 7 + m[0].length, out = [];
  for (let i = from; i + 26 <= Math.min(msg.length, from + +m[1]); i += 26) {
    const port = msg.readUInt16BE(i + 24);
    if (port) out.push([msg.subarray(i + 20, i + 24).join('.'), port]);
  }
  return out;
}

// "ip:port" অথবা null (ইন্টারনেট বা UDP বন্ধ থাকলে)
function findEntryPoint({ routers = ROUTERS, timeout = 4000 } = {}) {
  return new Promise((resolve) => {
    const sock = dgram.createSocket('udp4'), asked = new Set();
    const finish = (v) => { clearTimeout(timer); try { sock.close(); } catch (e) { /* বন্ধ হয়ে গেছে */ } resolve(v); };
    const timer = setTimeout(() => finish(null), timeout);
    sock.on('error', () => finish(null));
    sock.on('message', (msg, from) => {
      if (msg.includes('5:token')) return finish(`${from.address}:${from.port}`);
      for (const [ip, port] of parseNodes(msg)) {
        if (asked.size >= 64 || asked.has(ip + ':' + port)) continue;
        asked.add(ip + ':' + port);
        sock.send(query('get_peers', crypto.randomBytes(20)), port, ip, () => {});
      }
    });
    for (const [host, port] of routers) sock.send(query('find_node', crypto.randomBytes(20)), port, host, () => {});
  });
}

module.exports = { findEntryPoint, parseNodes };
