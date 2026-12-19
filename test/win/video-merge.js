// Windows-এ ইনস্টল করা SmartDM-এর yt-dlp আর ffmpeg দিয়ে ভিডিও+অডিও জোড়া লাগে কিনা পরীক্ষা
const { DownloadManager } = require('../../src/engine.js');
const fs = require('fs'), path = require('path'), { execFileSync } = require('child_process');
const root = process.argv[2]; const bin = path.join(root, 'resources', 'bin');
const out = path.resolve(process.argv[3] || 'vt-out'); fs.rmSync(out, { recursive: true, force: true });
(async () => {
  const m = new DownloadManager({ dataDir: path.resolve('vt-data'), defaultDir: out, ytdlpPath: path.join(bin, 'yt-dlp.exe'), ffmpegPath: bin, jsRuntime: path.join(root, 'SmartDM.exe') });
  const it = await m.add({ url: process.argv[4] || 'http://127.0.0.1:8799/manifest.mpd', video: true });
  await new Promise((res) => { const t = setInterval(() => { const x = m.items.get(it.id); if (['done', 'error'].includes(x.status)) { clearInterval(t); console.log('RESULT', x.status, x.filename, x.error || ''); res(); } }, 500); });
  const files = fs.readdirSync(out, { recursive: true }); console.log('FILES', JSON.stringify(files));
  for (const f of files) { let info = ''; try { execFileSync(path.join(bin, 'ffmpeg.exe'), ['-hide_banner', '-i', path.join(out, f)], { stdio: 'pipe' }); } catch (e) { info = String(e.stderr || ''); }
    console.log('STREAMS', f, (info.match(/Stream #\S+: (Video|Audio)/g) || []).join(' ')); }
  m.shutdown(); process.exit(0);
})();
