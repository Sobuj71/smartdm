// সাইটে কতজন এসেছে, কতবার নামানো হয়েছে আর কতজন অ্যাপ চালাচ্ছে তার হিসাব।
// Cloudflare D1 ডাটাবেজ (smartdm-stats-db) সব গুনে রাখে। কোনো IP, নাম বা ফাইলের তথ্য জমা থাকে না:
// দর্শক চেনার জন্য শুধু সেদিনের একটা এলোমেলো হ্যাশ রাখা হয়, যা দুই দিন পর মুছে যায়।

export const PLATFORMS = ['windows', 'android', 'mac', 'linux'];
export const DL_KINDS = ['windows', 'android', 'android32', 'extension', 'mac', 'linux'];
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

// দিনের হিসাব বাংলাদেশ সময়ে (UTC+6)
const TZ = 6 * 3600000;
export const today = (d = new Date()) => new Date(d.getTime() + TZ).toISOString().slice(0, 10);
export const daysAgo = (n, d = new Date()) => today(new Date(d.getTime() - n * 86400000));

export function validPing(j) {
  if (!j || typeof j !== 'object') return null;
  const id = String(j.id || ''), p = String(j.p || ''), v = String(j.v || '').slice(0, 20);
  if (!UUID.test(id) || !PLATFORMS.includes(p) || !/^[0-9A-Za-z._-]*$/.test(v)) return null;
  return { id: id.toLowerCase(), p, v };
}

const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
const rand = (n = 32) => hex(crypto.getRandomValues(new Uint8Array(n)));
async function sha(s) { return hex(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s))); }
function same(a, b) { if (a.length !== b.length) return false; let r = 0; for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i); return r === 0; }

export const SCHEMA = [
  'CREATE TABLE IF NOT EXISTS daily (day TEXT, metric TEXT, n INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (day, metric))',
  'CREATE TABLE IF NOT EXISTS seen (day TEXT, k TEXT, PRIMARY KEY (day, k))',
  'CREATE TABLE IF NOT EXISTS installs (id TEXT PRIMARY KEY, p TEXT, v TEXT, first TEXT, last TEXT)',
  'CREATE TABLE IF NOT EXISTS cfg (k TEXT PRIMARY KEY, v TEXT)',
  'CREATE TABLE IF NOT EXISTS sessions (token TEXT PRIMARY KEY, exp INTEGER)',
];
const OPS = ['hit', 'download', 'ping', 'status', 'login', 'valid', 'logout', 'report'];
export async function call(store, op, ...args) {
  if (!OPS.includes(op)) throw new Error('op');
  return store[op](...args);
}

let ready = null; // টেবিল তৈরি প্রতি isolate-এ একবার
export class Stats {
  constructor(db) { this.db = db; }
  async init() { if (!ready) ready = this.db.batch(SCHEMA.map((q) => this.db.prepare(q))).catch((e) => { ready = null; throw e; }); return ready; }
  async q(sql, ...b) { await this.init(); return this.db.prepare(sql).bind(...b); }
  async all(sql, ...b) { return (await (await this.q(sql, ...b)).all()).results || []; }
  async first(sql, ...b) { return (await this.q(sql, ...b)).first(); }
  async run(sql, ...b) { return (await this.q(sql, ...b)).run(); }
  async cfg(k) { const r = await this.first('SELECT v FROM cfg WHERE k = ?', k); return r ? r.v : null; }
  async setCfg(k, v) { await this.run('INSERT INTO cfg (k, v) VALUES (?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v', k, String(v)); }
  async bump(day, metric, by = 1) { await this.run('INSERT INTO daily (day, metric, n) VALUES (?, ?, ?) ON CONFLICT(day, metric) DO UPDATE SET n = n + excluded.n', day, metric, by); }
  async firstToday(day, k) {
    const r = await this.run('INSERT OR IGNORE INTO seen (day, k) VALUES (?, ?)', day, k);
    if (Math.random() < 0.05) await this.run('DELETE FROM seen WHERE day < ?', daysAgo(1));
    return !!(r.meta && r.meta.changes);
  }

  // সাইটের পাতা খোলা হলে
  async hit({ ip, ua, country }) {
    const day = today();
    await this.bump(day, 'pv');
    let salt = await this.cfg('salt'); if (!salt) { salt = rand(); await this.setCfg('salt', salt); }
    const k = 'v:' + (await sha(`${day}|${ip}|${ua}|${salt}`)).slice(0, 32);
    if (await this.firstToday(day, k)) { await this.bump(day, 'uv'); if (/^[A-Z]{2}$/.test(country || '')) await this.bump(day, 'c:' + country); }
    return true;
  }
  async download(kind) { if (DL_KINDS.includes(kind)) await this.bump(today(), 'dl:' + kind); return true; }
  // অ্যাপের দৈনিক সংকেত
  async ping({ id, p, v }) {
    const day = today();
    const r = await this.run('INSERT OR IGNORE INTO installs (id, p, v, first, last) VALUES (?, ?, ?, ?, ?)', id, p, v, day, day);
    if (r.meta && r.meta.changes) await this.bump(day, 'new:' + p);
    else await this.run('UPDATE installs SET p = ?, v = ?, last = ? WHERE id = ?', p, v, day, id);
    if (await this.firstToday(day, 'a:' + id)) await this.bump(day, 'act:' + p);
    return true;
  }

  // পাসওয়ার্ড শুধু Cloudflare-এর গোপন সেটিং STATS_PASSWORD থেকে। সেটা না থাকলে পাতা বন্ধ থাকে।
  async status(hasPassword) { return { locked: !hasPassword }; }
  async login(pw, envPw) {
    if (!envPw) return { error: 'হিসাবের পাতা এখনো বন্ধ। Cloudflare-এ STATS_PASSWORD সেট করুন।', status: 503 };
    const now = Date.now();
    const lock = +((await this.cfg('lock')) || 0);
    if (lock > now) return { error: 'অনেকবার ভুল হয়েছে। ' + Math.ceil((lock - now) / 60000) + ' মিনিট পর আবার চেষ্টা করুন।', status: 429 };
    const ok = same(await sha(String(pw || '')), await sha(envPw));
    if (!ok) {
      const f = +((await this.cfg('fails')) || 0) + 1;
      if (f >= 5) { await this.setCfg('lock', now + 15 * 60000); await this.setCfg('fails', 0); } else await this.setCfg('fails', f);
      return { error: 'পাসওয়ার্ড ভুল', status: 401 };
    }
    await this.setCfg('fails', 0);
    const token = rand();
    await this.run('DELETE FROM sessions WHERE exp < ?', now);
    await this.run('INSERT INTO sessions (token, exp) VALUES (?, ?)', await sha(token), now + 30 * 86400000);
    return { token };
  }
  async valid(token) {
    if (!token || token.length > 100) return false;
    const r = await this.first('SELECT exp FROM sessions WHERE token = ?', await sha(token));
    return !!r && r.exp > Date.now();
  }
  async logout(token) { if (token) await this.run('DELETE FROM sessions WHERE token = ?', await sha(token)); return true; }

  async report() {
    const t = today(), from = daysAgo(29);
    const rows = await this.all('SELECT day, metric, n FROM daily WHERE day >= ? ORDER BY day', from);
    const days = []; for (let i = 29; i >= 0; i--) days.push(daysAgo(i));
    const series = Object.fromEntries(days.map((d) => [d, {}]));
    for (const r of rows) if (series[r.day]) series[r.day][r.metric] = r.n;
    const sum = (metric, n) => days.slice(30 - n).reduce((a, d) => a + (series[d][metric] || 0), 0);
    const allRows = await this.all('SELECT metric, SUM(n) AS n FROM daily GROUP BY metric');
    const all = (metric) => { const r = allRows.find((x) => x.metric === metric); return r ? r.n : 0; };
    const metrics = ['pv', 'uv', ...DL_KINDS.map((k) => 'dl:' + k), ...PLATFORMS.map((p) => 'new:' + p)];
    const totals = {};
    for (const m of metrics) totals[m] = { today: series[t][m] || 0, yesterday: series[daysAgo(1)][m] || 0, d7: sum(m, 7), d30: sum(m, 30), all: all(m) };
    const active = {};
    for (const p of PLATFORMS) {
      const r = await this.first('SELECT SUM(last >= ?) AS today, SUM(last >= ?) AS d7, SUM(last >= ?) AS d30, COUNT(*) AS n FROM installs WHERE p = ?', t, daysAgo(6), daysAgo(29), p);
      active[p] = { today: (r && r.today) || 0, d7: (r && r.d7) || 0, d30: (r && r.d30) || 0, all: (r && r.n) || 0 };
    }
    const versions = await this.all('SELECT p, v, COUNT(*) AS n FROM installs WHERE last >= ? GROUP BY p, v ORDER BY n DESC LIMIT 20', daysAgo(29));
    const countries = await this.all("SELECT substr(metric, 3) AS c, SUM(n) AS n FROM daily WHERE metric LIKE 'c:%' AND day >= ? GROUP BY metric ORDER BY n DESC LIMIT 10", from);
    return { today: t, days, series, totals, active, versions, countries };
  }
}
