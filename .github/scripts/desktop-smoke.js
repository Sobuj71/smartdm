// বানানো অ্যাপটা সত্যি চালিয়ে দেখা: ইঞ্জিনগুলো চলে, অ্যাপ খোলে, একটা ফাইল পুরো নামে, পর্দার ছবি
// ব্যবহার: node desktop-smoke.js <অ্যাপের exe> <resources/bin> <ছবির নাম> [অ্যাপের বাড়তি আর্গুমেন্ট...]
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), crypto = require('crypto'), assert = require('assert');
const { spawn, execFileSync, execFile } = require('child_process');
const [exe, bin, shot, ...extra] = process.argv.slice(2);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
(async () => {
  const run = (f, a) => String(execFileSync(path.join(bin, f), a, { timeout: 120000 })).split('\n')[0];
  console.log('yt-dlp', run('yt-dlp', ['--version']), '|', run('ffmpeg', ['-version']), '|', run('aria2c', ['--version']));
  const data = crypto.randomBytes(5 * 1024 * 1024);
  const web = http.createServer((q, r) => {
    const m = /bytes=(\d+)-(\d*)/.exec(q.headers.range || ''); const a = m ? +m[1] : 0, e = m && m[2] ? +m[2] : data.length - 1;
    r.writeHead(m ? 206 : 200, { 'Content-Length': e - a + 1, 'Accept-Ranges': 'bytes', ...(m ? { 'Content-Range': `bytes ${a}-${e}/${data.length}` } : {}) });
    r.end(data.subarray(a, e + 1));
  });
  await new Promise((r) => web.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + web.address().port;
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-smoke-')), out = path.join(tmp, 'out');
  await new Promise((res, rej) => execFile(path.join(bin, 'aria2c'), ['--no-conf', '-d', tmp, '-o', 'aria.bin', base + '/a.bin'], { timeout: 60000 }, (e) => (e ? rej(e) : res())));
  assert.ok(fs.readFileSync(path.join(tmp, 'aria.bin')).equals(data), 'bundled aria2c download');
  fs.writeFileSync(path.join(tmp, 'settings.json'), JSON.stringify({ defaultDir: out, autostart: false, opt: { rpc: true, rpcSecret: 'ci', stats: false, clipboard: false } }));
  const app = spawn(exe, ['--user-data-dir=' + tmp, ...extra], { stdio: 'inherit', env: { ...process.env, ELECTRON_ENABLE_LOGGING: '1' } });
  let code = null; app.on('exit', (c, sig) => { code = c === null ? 'signal' : c; console.log('APP EXIT', c, sig); });
  try {
    const rpc = async (method, params = []) => { const r = await fetch('http://127.0.0.1:6800/jsonrpc', { method: 'POST', body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params: ['token:ci', ...params] }) }); const j = await r.json(); if (j.error) throw new Error(j.error.message); return j.result; };
    let up = false;
    for (let i = 0; i < 90 && !up; i++) { assert.strictEqual(code, null, 'app exited early: ' + code); try { await rpc('aria2.getVersion'); up = true; } catch (e) { await sleep(1000); } }
    assert.ok(up, 'app did not start');
    const gid = await rpc('aria2.addUri', [[base + '/file.bin']]);
    let st = null;
    for (let i = 0; i < 60; i++) { st = await rpc('aria2.tellStatus', [gid]); if (st.status === 'complete' || st.status === 'error') break; await sleep(1000); }
    assert.strictEqual(st.status, 'complete', JSON.stringify(st));
    assert.ok(fs.readFileSync(path.join(out, 'file.bin')).equals(data), 'file downloaded by the app');
    await sleep(5000);
    if (process.platform === 'darwin') execFileSync('screencapture', ['-x', shot]); else execFileSync('import', ['-window', 'root', shot]);
    console.log('SMOKE OK', process.platform, process.arch);
  } catch (e) { // অ্যাপ হঠাৎ বন্ধ হলে কারণ দেখা
    await sleep(8000); console.log('after failure: exit =', code);
    const dir = path.join(os.homedir(), 'Library/Logs/DiagnosticReports');
    if (fs.existsSync(dir)) for (const f of fs.readdirSync(dir).filter((n) => /SmartDM/i.test(n))) console.log(f, fs.readFileSync(path.join(dir, f), 'utf8').slice(0, 6000));
    try { console.log('state', fs.readFileSync(path.join(tmp, 'downloads.json'), 'utf8').slice(0, 2000)); } catch (x) { console.log('no state file'); }
    throw e;
  } finally { app.kill(); web.close(); }
  process.exit(0);
})().catch((e) => { console.error('SMOKE FAIL', e); process.exit(1); });
