// ব্রাউজার থেকে আলাদা নামা শব্দহীন ভিডিও আর অডিও অ্যাপ নিজে জুড়ে দেয় কিনা, আর আগের আলাদা অংশ জোড়া লাগে কিনা
const { DownloadManager } = require('../../src/engine.js');
const fs = require('fs'), path = require('path'), { execFileSync } = require('child_process');
const [ffDir, base, outArg] = process.argv.slice(2);
const out = path.resolve(outArg || 'pair-out'); fs.rmSync(out, { recursive: true, force: true }); fs.mkdirSync(out, { recursive: true });
const ff = path.join(ffDir, process.platform === 'win32' ? 'ffmpeg.exe' : 'ffmpeg');
const streams = (f) => { let e = ''; try { execFileSync(ff, ['-hide_banner', '-i', f], { stdio: 'pipe' }); } catch (x) { e = String(x.stderr || ''); } return (e.match(/: (Video|Audio):/g) || []).join(' '); };
const wait = (m, ids) => new Promise((res) => { const t = setInterval(() => { if (ids.every((id) => !m.items.has(id) || ['done', 'error'].includes(m.items.get(id).status))) { clearInterval(t); setTimeout(res, 1500); } }, 300); });
(async () => {
  let fail = 0;
  const m = new DownloadManager({ dataDir: path.join(out, 'data'), defaultDir: out, ffmpegPath: ffDir });
  const ref = 'https://example.com/watch/1';
  const a = await m.add({ url: base + '/v.mp4', referrer: ref }); const b = await m.add({ url: base + '/a.m4a', referrer: ref });
  await wait(m, [a.id, b.id]);
  const left = [...m.items.values()];
  console.log('PAIR items', left.length, left.map((i) => i.filename + ':' + streams(path.join(i.dir, i.filename))).join(' | '));
  if (left.length !== 1 || !/Video.*Audio/.test(streams(path.join(left[0].dir, left[0].filename)))) fail++;
  // আগের ডাউনলোডে আলাদা পড়ে থাকা অংশ
  const d2 = path.join(out, 'old'); fs.mkdirSync(d2);
  fs.copyFileSync(path.join(out, left[0].filename), path.join(d2, 'x.tmp'));
  execFileSync(ff, ['-loglevel', 'error', '-y', '-i', path.join(d2, 'x.tmp'), '-an', '-c', 'copy', '-f', 'mp4', path.join(d2, 'Clip [abc12345].f137.mp4')]);
  execFileSync(ff, ['-loglevel', 'error', '-y', '-i', path.join(d2, 'x.tmp'), '-vn', '-c', 'copy', '-f', 'mp4', path.join(d2, 'Clip [abc12345].f140.m4a')]); fs.unlinkSync(path.join(d2, 'x.tmp'));
  m.items.set('old1', { id: 'old1', type: 'video', status: 'done', dir: d2, filename: 'Clip [abc12345].f140.m4a', url: 'https://youtu.be/abc12345', headers: {} });
  const n = await m.mergeLeftovers();
  const files = fs.readdirSync(d2); console.log('LEFTOVER merged', n, JSON.stringify(files), streams(path.join(d2, 'Clip [abc12345].mp4')));
  if (n !== 1 || files.length !== 1 || !/Video.*Audio/.test(streams(path.join(d2, 'Clip [abc12345].mp4')))) fail++;
  m.shutdown(); console.log(fail ? 'PAIR TEST FAILED' : 'PAIR TEST PASSED'); process.exit(fail ? 1 : 0);
})();
