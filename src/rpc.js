// aria2-এর মতো JSON-RPC (POST /jsonrpc): যেসব প্রোগ্রাম বা পেজ aria2-তে ডাউনলোড পাঠায়, তারা SmartDM-এ পাঠাতে পারে।
// সেটিংসে চালু না করলে বন্ধ; প্রতিটা ডাকে গোপন কোড ("token:…") লাগে।
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const VERSION = '1.37.0'; // ক্লায়েন্টরা aria2-এর ভার্সন আশা করে
const gidOf = (id) => String(id).padEnd(16, '0');
const idOf = (manager, gid) => {
  for (const id of manager.items.keys()) if (gidOf(id) === String(gid)) return id;
  throw new Error(`GID ${gid} is not found`);
};
const STATUS = { downloading: 'active', queued: 'waiting', scheduled: 'waiting', waiting: 'waiting', paused: 'paused', done: 'complete', error: 'error' };
const str = (n) => String(Math.max(0, Math.round(+n || 0)));

function status(v, keys) {
  const all = {
    gid: gidOf(v.id), status: STATUS[v.status] || 'waiting',
    totalLength: str(v.size), completedLength: str(v.status === 'done' ? v.size || v.downloaded : v.downloaded), uploadLength: '0',
    downloadSpeed: str(v.speed), uploadSpeed: '0', connections: str(v.conns), numSeeders: str(v.seeds),
    errorCode: v.status === 'error' ? '1' : '0', errorMessage: v.status === 'error' ? String(v.error || '') : '', dir: v.dir,
    files: [{ index: '1', path: v.filename ? path.join(v.dir, v.filename) : '', length: str(v.size), completedLength: str(v.downloaded), selected: 'true', uris: [{ uri: v.url, status: 'used' }] }]
  };
  if (!Array.isArray(keys) || !keys.length) return all;
  return Object.fromEntries(keys.filter((k) => k in all).map((k) => [k, all[k]]));
}

const speedKb = (s) => { // "500K", "2M" বা বাইট → KB/s
  const m = /^(\d+(?:\.\d+)?)\s*([KM])?/i.exec(String(s || '')); if (!m) return 0;
  return Math.round(+m[1] * (/m/i.test(m[2] || '') ? 1024 : /k/i.test(m[2] || '') ? 1 : 1 / 1024));
};

// aria2-এর অপশন থেকে SmartDM-এর ডাউনলোড
function addOptions(o = {}) {
  const lines = [].concat(o.header || []).map(String);
  if (o.referer) lines.push('Referer: ' + o.referer);
  if (o['user-agent']) lines.push('User-Agent: ' + o['user-agent']);
  const sum = /^(?:md5|sha-1|sha-256|sha-512)=([0-9a-f]+)$/i.exec(o.checksum || '');
  return {
    filename: o.out ? path.basename(String(o.out)) : '', dir: o.dir && path.isAbsolute(String(o.dir)) ? String(o.dir) : undefined,
    headerText: lines.join('\n'), hash: sum ? sum[1] : '', paused: String(o.pause) === 'true',
    maxSegments: Math.min(16, +o.split || +o['max-connection-per-server'] || 0), limit: speedKb(o['max-download-limit']),
    user: o['http-user'] || o['ftp-user'], pass: o['http-passwd'] || o['ftp-passwd'], insecure: String(o['check-certificate']) === 'false'
  };
}

const METHODS = {
  async 'aria2.addUri'(manager, [uris, options]) {
    const url = String((Array.isArray(uris) ? uris[0] : '') || '').trim();
    if (!/^(https?|s?ftp):\/\/|^magnet:\?/i.test(url)) throw new Error('No URI to download'); // কম্পিউটারের ফাইল-পাথ নয়
    return gidOf((await manager.add({ url, ...addOptions(options) })).id);
  },
  async 'aria2.addTorrent'(manager, [data, , options]) {
    const buf = Buffer.from(String(data || ''), 'base64');
    if (buf[0] !== 0x64 || !buf.includes('4:info')) throw new Error('Not a torrent file');
    const file = path.join(manager.dataDir, 'rpc-' + crypto.createHash('sha1').update(buf).digest('hex').slice(0, 16) + '.torrent');
    fs.writeFileSync(file, buf);
    const o = addOptions(options); delete o.filename;
    return gidOf((await manager.add({ url: file, ...o })).id);
  },
  async 'aria2.tellStatus'(manager, [gid, keys]) { const id = idOf(manager, gid); return status(manager.list().find((v) => v.id === id), keys); },
  async 'aria2.tellActive'(manager, [keys]) { return manager.list().filter((v) => v.status === 'downloading').map((v) => status(v, keys)); },
  async 'aria2.tellWaiting'(manager, [offset, num, keys]) { return page(manager.list().filter((v) => ['queued', 'scheduled', 'waiting', 'paused'].includes(v.status)), offset, num).map((v) => status(v, keys)); },
  async 'aria2.tellStopped'(manager, [offset, num, keys]) { return page(manager.list().filter((v) => v.status === 'done' || v.status === 'error'), offset, num).map((v) => status(v, keys)); },
  async 'aria2.pause'(manager, [gid]) { manager.pause(idOf(manager, gid)); return gid; },
  async 'aria2.unpause'(manager, [gid]) { manager.resume(idOf(manager, gid)); return gid; },
  async 'aria2.remove'(manager, [gid]) { manager.remove(idOf(manager, gid), false); return gid; }, // ফাইল মোছা হয় না
  async 'aria2.pauseAll'(manager) { for (const v of manager.list()) manager.pause(v.id); return 'OK'; },
  async 'aria2.unpauseAll'(manager) { for (const v of manager.list()) if (v.status === 'paused') manager.resume(v.id); return 'OK'; },
  async 'aria2.removeDownloadResult'(manager, [gid]) { manager.remove(idOf(manager, gid), false); return 'OK'; },
  async 'aria2.purgeDownloadResult'(manager) { for (const v of manager.list()) if (v.status === 'done' || v.status === 'error') manager.remove(v.id, false); return 'OK'; },
  async 'aria2.getGlobalStat'(manager) {
    const l = manager.list(); const n = (f) => str(l.filter(f).length);
    return { downloadSpeed: str(l.reduce((s, v) => s + (v.status === 'downloading' ? v.speed : 0), 0)), uploadSpeed: '0', numActive: n((v) => v.status === 'downloading'), numWaiting: n((v) => ['queued', 'scheduled', 'waiting', 'paused'].includes(v.status)), numStopped: n((v) => v.status === 'done' || v.status === 'error'), numStoppedTotal: n((v) => v.status === 'done' || v.status === 'error') };
  },
  async 'aria2.getVersion'() { return { version: VERSION, enabledFeatures: ['HTTPS', 'BitTorrent', 'SFTP'] }; },
  async 'aria2.getGlobalOption'(manager) { return { dir: manager.settings.defaultDir, 'max-concurrent-downloads': str(manager.settings.maxActive) }; }
};
METHODS['aria2.forcePause'] = METHODS['aria2.pause'];
METHODS['aria2.forceRemove'] = METHODS['aria2.remove'];
METHODS['aria2.forcePauseAll'] = METHODS['aria2.pauseAll'];

// tellWaiting/tellStopped: ঋণাত্মক offset মানে শেষ দিক থেকে উল্টো ক্রমে
function page(list, offset = 0, num = 1000) {
  const l = +offset < 0 ? list.slice().reverse() : list;
  const from = +offset < 0 ? -offset - 1 : +offset || 0;
  return l.slice(from, from + Math.max(0, +num || 0));
}

const same = (a, b) => { const x = Buffer.from(String(a)), y = Buffer.from(String(b)); return x.length === y.length && crypto.timingSafeEqual(x, y); };

async function call(manager, secret, method, params = []) {
  const p = Array.isArray(params) ? params.slice() : [];
  if (method === 'system.listMethods') return ['system.multicall', 'system.listMethods', ...Object.keys(METHODS)];
  if (method === 'system.multicall') {
    const out = [];
    for (const c of Array.isArray(p[0]) ? p[0].slice(0, 100) : []) {
      if (!c || c.methodName === 'system.multicall') { out.push({ code: 1, message: 'Bad call' }); continue; }
      try { out.push([await call(manager, secret, c.methodName, c.params)]); } catch (e) { out.push({ code: 1, message: e.message }); }
    }
    return out;
  }
  if (!secret || typeof p[0] !== 'string' || !same(p[0], 'token:' + secret)) throw new Error('Unauthorized');
  p.shift();
  if (!Object.prototype.hasOwnProperty.call(METHODS, method)) throw new Error(`No such method: ${method}`);
  return METHODS[method](manager, p);
}

async function one(manager, secret, req) {
  const id = req && req.id !== undefined ? req.id : null;
  if (!req || typeof req.method !== 'string') return { id, jsonrpc: '2.0', error: { code: -32600, message: 'Invalid Request' } };
  try { return { id, jsonrpc: '2.0', result: await call(manager, secret, req.method, req.params) }; }
  catch (e) { return { id, jsonrpc: '2.0', error: { code: 1, message: e.message } }; }
}

async function handle(manager, secret, body) {
  let req; try { req = JSON.parse(body); } catch (e) { return { id: null, jsonrpc: '2.0', error: { code: -32700, message: 'Parse error' } }; }
  return Array.isArray(req) ? Promise.all(req.slice(0, 100).map((r) => one(manager, secret, r))) : one(manager, secret, req);
}

module.exports = { handle, gidOf };
