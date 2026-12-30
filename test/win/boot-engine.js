'use strict';
// আসল Windows-এ পুরো অ্যাপ চালিয়ে দেখা: (১) আগের বার অর্ধেকে থাকা ডাউনলোড নিজে শেষ হয়,
// (২) পুরনো yt-dlp থাকলে অ্যাপ নিজেই অফিসিয়াল নতুনটা যাচাই করে নামায় ও চালাতে পারে।
const path = require('path'), fs = require('fs'), os = require('os'), http = require('http'), crypto = require('crypto'), assert = require('assert');
const { spawn, execFileSync, spawnSync } = require('child_process');
const { DownloadManager } = require('../../src/engine.js');

const data = crypto.randomBytes(2 * 1024 * 1024);
let slow = true;
const srv = http.createServer((q, res) => {
  const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || '');
  const s = m ? +m[1] : 0, e = m && m[2] ? +m[2] : data.length - 1;
  res.writeHead(m ? 206 : 200, { 'content-length': e - s + 1, ...(m ? { 'content-range': `bytes ${s}-${e}/${data.length}` } : {}) });
  const b = data.subarray(s, e + 1);
  if (slow && b.length > 1) res.write(b.subarray(0, Math.floor(b.length / 2))); else res.end(b);
});
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function until(f, ms, what) { const t = Date.now(); while (!f()) { assert(Date.now() - t < ms, 'timeout: ' + what); await sleep(500); } }

(async () => {
  await new Promise((r) => srv.listen(0, '127.0.0.1', r));
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-e2e-'));
  const dl = path.join(profile, 'dl');
  const a = new DownloadManager({ dataDir: profile, defaultDir: dl });
  const v = await a.add({ url: `http://127.0.0.1:${srv.address().port}/f`, filename: 'boot.bin' });
  await until(() => a.items.get(v.id).segments, 20000, 'start');
  const left = JSON.stringify([...a.items.values()]); // PC হঠাৎ বন্ধ হলে ডিস্কে যা থাকে
  a.shutdown(); fs.writeFileSync(a.stateFile, left);
  fs.writeFileSync(path.join(profile, 'settings.json'), JSON.stringify({ defaultDir: dl, autostart: false }));
  slow = false;

  const old = execFileSync(path.join('bin', 'yt-dlp.exe'), ['--version']).toString().trim();
  const app = spawn(require('electron'), ['.', '--hidden', '--user-data-dir=' + profile], { stdio: 'inherit' });
  try {
    const item = () => JSON.parse(fs.readFileSync(a.stateFile, 'utf8')).find((i) => i.id === v.id);
    await until(() => { try { return item().status === 'done'; } catch (e) { return false; } }, 90000, 'resume');
    assert(fs.readFileSync(path.join(dl, 'boot.bin')).equals(data));
    console.log('PASS unfinished download completed on its own after the app started');
    const stateFile = path.join(profile, 'engine', 'state.json');
    await until(() => fs.existsSync(stateFile), 240000, 'engine update');
    const st = JSON.parse(fs.readFileSync(stateFile, 'utf8'));
    const now = execFileSync(path.join(profile, 'engine', st.name), ['--version']).toString().trim();
    assert.strictEqual(now, st.version); assert(now > old, now + ' <= ' + old);
    console.log(`PASS engine updated itself: ${old} -> ${now}`);
  } finally { spawnSync('taskkill', ['/pid', String(app.pid), '/T', '/F']); }
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
