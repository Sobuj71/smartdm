// এক ডাউনলোডের গতি মাপা, সাধারণ Node বা Electron-এর main process দুটোতেই চলে।
// env: BENCH_REPO (কোন কোড), BENCH_URL, BENCH_LABEL, BENCH_SEGS
const fs = require('fs'), path = require('path'), os = require('os');
async function run() {
  const { DownloadManager } = require(path.join(path.resolve(process.env.BENCH_REPO), 'src/engine.js'));
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-'));
  const bin = path.resolve('bin');
  const m = new DownloadManager({ dataDir: dir, defaultDir: dir, maxSegments: +process.env.BENCH_SEGS || 8, ytdlpPath: path.join(bin, 'yt-dlp.exe'), aria2Path: path.join(bin, 'aria2c.exe') });
  // BENCH_TORRENT দিলে আগে একটা টরেন্ট চালু করে ২০ সেকেন্ড পর আসল ডাউনলোড (পেছনে টরেন্ট চলার অবস্থা)
  let tor = null;
  if (process.env.BENCH_TORRENT) { tor = await m.add({ url: process.env.BENCH_TORRENT }); await new Promise((r) => setTimeout(r, 20000)); }
  const show = () => { const i = tor && m.items.get(tor.id); if (i) console.log(`RESULT   (torrent ${i.status} ${((i.downloaded || 0) / 1048576).toFixed(0)} MB, ${((i.speed || 0) / 1048576).toFixed(1)} MB/s)`); };
  show();
  const video = !!process.env.BENCH_VIDEO;
  const t = Date.now(); let id = null;
  const view = await new Promise((ok, no) => {
    m.on('update', (v) => { if (v.id === (tor && tor.id)) return; if (v.status === 'done') ok(v); if (v.status === 'error' || v.status === 'waiting') no(new Error(v.error)); });
    m.add({ url: process.env.BENCH_URL, filename: video ? '' : 'x.bin', video }).then((v) => { id = v.id; }).catch(no);
  });
  const sec = (Date.now() - t) / 1000, mb = fs.statSync(path.join(view.dir, view.filename)).size / 1048576;
  console.log(`RESULT ${process.env.BENCH_LABEL}: ${mb.toFixed(0)} MB in ${sec.toFixed(1)}s = ${(mb / sec).toFixed(2)} MB/s`);
  show();
  if (tor) m.pause(tor.id);
  m.shutdown(); try { fs.rmSync(dir, { recursive: true, force: true }); } catch (e) { /* ignore */ }
}
const electron = process.versions.electron ? require('electron') : null;
(electron ? electron.app.whenReady() : Promise.resolve()).then(run)
  .then(() => (electron ? electron.app.exit(0) : process.exit(0)))
  .catch((e) => { console.log(`RESULT ${process.env.BENCH_LABEL}: FAILED ${e.message}`); if (electron) electron.app.exit(0); else process.exit(0); });
