// সাইটে কতজন এসেছে, কতবার নামানো হয়েছে আর কতজন অ্যাপ চালাচ্ছে তার হিসাব।
// একটা Durable Object (SQLite) সব গুনে রাখে। কোনো IP, নাম বা ফাইলের তথ্য জমা থাকে না:
// দর্শক চেনার জন্য শুধু সেদিনের একটা এলোমেলো হ্যাশ রাখা হয়, যা দুই দিন পর মুছে যায়।

export const PLATFORMS = ['windows', 'android'];
export const DL_KINDS = ['windows', 'android', 'android32', 'extension'];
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
async function pbkdf2(pw, salt) {
  const k = await crypto.subtle.importKey('raw', new TextEncoder().encode(pw), 'PBKDF2', false, ['deriveBits']);
  return hex(await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt: new TextEncoder().encode(salt), iterations: 100000 }, k, 256));
}
function same(a, b) { if (a.length !== b.length) return false; let r = 0; for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i); return r === 0; }

const OPS = ['hit', 'download', 'ping', 'status', 'login', 'valid', 'logout', 'report'];
// Worker থেকে Durable Object-এ কাজ পাঠানো (fetch দিয়ে, যাতে Node-এ টেস্টেও চলে)
export async function call(stub, op, ...args) {
  const r = await stub.fetch('https://stats.internal/', { method: 'POST', body: JSON.stringify({ op, args }) });
  return r.json();
}

export class Stats {
  constructor(ctx, env) {
    this.env = env;
    this.sql = ctx.storage.sql;
    this.sql.exec(`CREATE TABLE IF NOT EXISTS daily (day TEXT, metric TEXT, n INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (day, metric));
      CREATE TABLE IF NOT EXISTS seen (day TEXT, k TEXT, PRIMARY KEY (day, k));
      CREATE TABLE IF NOT EXISTS installs (id TEXT PRIMARY KEY, p TEXT, v TEXT, first TEXT, last TEXT);
      CREATE TABLE IF NOT EXISTS cfg (k TEXT PRIMARY KEY, v TEXT);
      CREATE TABLE IF NOT EXISTS sessions (token TEXT PRIMARY KEY, exp INTEGER);`);
  }
  async fetch(req) {
    const { op, args } = await req.json();
    if (!OPS.includes(op)) return Response.json({ error: 'op' }, { status: 400 });
    return Response.json(await this[op](...(args || [])) ?? null);
  }
  cfg(k) { const r = this.sql.exec('SELECT v FROM cfg WHERE k = ?', k).toArray()[0]; return r ? r.v : null; }
  setCfg(k, v) { this.sql.exec('INSERT INTO cfg (k, v) VALUES (?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v', k, String(v)); }
  bump(day, metric, by = 1) { this.sql.exec('INSERT INTO daily (day, metric, n) VALUES (?, ?, ?) ON CONFLICT(day, metric) DO UPDATE SET n = n + excluded.n', day, metric, by); }
  firstToday(day, k) {
    const before = this.sql.exec('SELECT 1 FROM seen WHERE day = ? AND k = ?', day, k).toArray().length;
    if (before) return false;
    this.sql.exec('INSERT INTO seen (day, k) VALUES (?, ?)', day, k);
    this.sql.exec('DELETE FROM seen WHERE day < ?', daysAgo(1));
    return true;
  }

  // সাইটের পাতা খোলা হলে
  async hit({ ip, ua, country }) {
    const day = today();
    this.bump(day, 'pv');
    let salt = this.cfg('salt'); if (!salt) { salt = rand(); this.setCfg('salt', salt); }
    const k = 'v:' + (await sha(`${day}|${ip}|${ua}|${salt}`)).slice(0, 32);
    if (this.firstToday(day, k)) { this.bump(day, 'uv'); if (/^[A-Z]{2}$/.test(country || '')) this.bump(day, 'c:' + country); }
    return true;
  }
  download(kind) { if (DL_KINDS.includes(kind)) this.bump(today(), 'dl:' + kind); return true; }
  // অ্যাপের দৈনিক সংকেত
  ping({ id, p, v }) {
    const day = today();
    const had = this.sql.exec('SELECT 1 FROM installs WHERE id = ?', id).toArray().length;
    if (had) this.sql.exec('UPDATE installs SET p = ?, v = ?, last = ? WHERE id = ?', p, v, day, id);
    else { this.sql.exec('INSERT INTO installs (id, p, v, first, last) VALUES (?, ?, ?, ?, ?)', id, p, v, day, day); this.bump(day, 'new:' + p); }
    if (this.firstToday(day, 'a:' + id)) this.bump(day, 'act:' + p);
    return true;
  }

  // পাসওয়ার্ড: STATS_KEY সিক্রেট থাকলে সেটা, না থাকলে প্রথমবার /stats খুলে যে পাসওয়ার্ড দেবে সেটা
  status(hasEnvKey) { return { setup: !hasEnvKey && !this.cfg('pw') }; }
  async login(pw, envKey) {
    const now = Date.now();
    const lock = +(this.cfg('lock') || 0);
    if (lock > now) return { error: 'অনেকবার ভুল হয়েছে। ' + Math.ceil((lock - now) / 60000) + ' মিনিট পর আবার চেষ্টা করুন।', status: 429 };
    pw = String(pw || '');
    let ok = false;
    if (envKey) ok = same(await sha(pw), await sha(envKey));
    else if (!this.cfg('pw')) {
      if (pw.length < 6) return { error: 'পাসওয়ার্ড অন্তত ৬ অক্ষরের দিন', status: 400 };
      const s = rand(16); this.setCfg('pwsalt', s); this.setCfg('pw', await pbkdf2(pw, s)); ok = true;
    } else ok = same(await pbkdf2(pw, this.cfg('pwsalt')), this.cfg('pw'));
    if (!ok) {
      const f = +(this.cfg('fails') || 0) + 1;
      if (f >= 5) { this.setCfg('lock', now + 15 * 60000); this.setCfg('fails', 0); } else this.setCfg('fails', f);
      return { error: 'পাসওয়ার্ড ভুল', status: 401 };
    }
    this.setCfg('fails', 0);
    const token = rand();
    this.sql.exec('DELETE FROM sessions WHERE exp < ?', now);
    this.sql.exec('INSERT INTO sessions (token, exp) VALUES (?, ?)', await sha(token), now + 30 * 86400000);
    return { token };
  }
  async valid(token) {
    if (!token || token.length > 100) return false;
    const r = this.sql.exec('SELECT exp FROM sessions WHERE token = ?', await sha(token)).toArray()[0];
    return !!r && r.exp > Date.now();
  }
  async logout(token) { if (token) this.sql.exec('DELETE FROM sessions WHERE token = ?', await sha(token)); return true; }

  report() {
    const t = today(), from = daysAgo(29);
    const rows = this.sql.exec('SELECT day, metric, n FROM daily WHERE day >= ? ORDER BY day', from).toArray();
    const days = []; for (let i = 29; i >= 0; i--) days.push(daysAgo(i));
    const series = Object.fromEntries(days.map((d) => [d, {}]));
    for (const r of rows) if (series[r.day]) series[r.day][r.metric] = r.n;
    const sum = (metric, n) => days.slice(30 - n).reduce((a, d) => a + (series[d][metric] || 0), 0);
    const all = (metric) => this.sql.exec('SELECT COALESCE(SUM(n), 0) AS n FROM daily WHERE metric = ?', metric).toArray()[0].n;
    const metrics = ['pv', 'uv', ...DL_KINDS.map((k) => 'dl:' + k), ...PLATFORMS.map((p) => 'new:' + p)];
    const totals = {};
    for (const m of metrics) totals[m] = { today: series[t][m] || 0, yesterday: series[daysAgo(1)][m] || 0, d7: sum(m, 7), d30: sum(m, 30), all: all(m) };
    const active = {};
    for (const p of PLATFORMS) {
      const q = (since) => this.sql.exec('SELECT COUNT(*) AS n FROM installs WHERE p = ? AND last >= ?', p, since).toArray()[0].n;
      active[p] = { today: q(t), d7: q(daysAgo(6)), d30: q(daysAgo(29)), all: this.sql.exec('SELECT COUNT(*) AS n FROM installs WHERE p = ?', p).toArray()[0].n };
    }
    const versions = this.sql.exec('SELECT p, v, COUNT(*) AS n FROM installs WHERE last >= ? GROUP BY p, v ORDER BY n DESC LIMIT 20', daysAgo(29)).toArray();
    const countries = this.sql.exec("SELECT substr(metric, 3) AS c, SUM(n) AS n FROM daily WHERE metric LIKE 'c:%' AND day >= ? GROUP BY metric ORDER BY n DESC LIMIT 10", from).toArray();
    return { today: t, days, series, totals, active, versions, countries };
  }
}
