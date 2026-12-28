// এক ডাউনলোডের গতি মাপা, সাধারণ Node বা Electron-এর main process দুটোতেই চলে।
// env: BENCH_REPO (কোন কোড), BENCH_URL, BENCH_LABEL, BENCH_SEGS
const fs = require('fs'), path = require('path'), os = require('os');
async function run() {
  const { DownloadManager } = require(path.join(path.resolve(process.env.BENCH_REPO), 'src/engine.js'));
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-'));
  const m = new DownloadManager({ dataDir: dir, defaultDir: dir, maxSegments: +process.env.BENCH_SEGS || 8 });
  const t = Date.now();
  await new Promise((ok, no) => {
    m.on('update', (v) => { if (v.status === 'done') ok(); if (v.status === 'error' || v.status === 'waiting') no(new Error(v.error)); });
    m.add({ url: process.env.BENCH_URL, filename: 'x.bin' }).catch(no);
  });
  const sec = (Date.now() - t) / 1000, mb = fs.statSync(path.join(dir, 'x.bin')).size / 1048576;
  console.log(`RESULT ${process.env.BENCH_LABEL}: ${mb.toFixed(0)} MB in ${sec.toFixed(1)}s = ${(mb / sec).toFixed(1)} MB/s`);
  m.shutdown(); try { fs.rmSync(dir, { recursive: true, force: true }); } catch (e) { /* ignore */ }
}
const electron = process.versions.electron ? require('electron') : null;
(electron ? electron.app.whenReady() : Promise.resolve()).then(run)
  .then(() => (electron ? electron.app.exit(0) : process.exit(0)))
  .catch((e) => { console.log(`RESULT ${process.env.BENCH_LABEL}: FAILED ${e.message}`); if (electron) electron.app.exit(0); else process.exit(0); });
