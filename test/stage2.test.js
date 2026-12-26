// ভিডিওর ট্র্যাক বাছাই আর অংশ কেটে নামানো। yt-dlp আর ffmpeg থাকলে আসল কাটাও পরীক্ষা হয়।
const http = require('http'), fs = require('fs'), os = require('os'), path = require('path'), assert = require('assert');
const { spawnSync } = require('child_process');
const { DownloadManager, audioTracks, subTracks, withAudioLang } = require('../src/engine');

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm2-'));
const has = (b) => !spawnSync(b, [b === 'ffmpeg' ? '-version' : '--version']).error;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
  const info = { formats: [{ vcodec: 'none', language: 'en-US' }, { vcodec: 'none', language: 'bn' }, { vcodec: 'none', language: 'bn' }, { vcodec: 'avc1', language: 'hi' }],
    subtitles: { fr: [], live_chat: [] }, automatic_captions: { bn: [], en: [], de: [], 'ja-orig': [], fr: [] } };
  assert.deepStrictEqual(audioTracks(info).map((t) => t.lang), ['en-US', 'bn']);
  assert.deepStrictEqual(audioTracks({ formats: [{ vcodec: 'none', language: 'en' }] }), []);
  assert.deepStrictEqual(subTracks(info).map((t) => t.lang + (t.auto ? '*' : '')), ['fr', 'bn*', 'en*', 'ja-orig*']);
  assert.strictEqual(withAudioLang('bv*+ba/b', 'bn', false), 'bv*+ba[language=bn]/bv*+ba/b');
  assert.strictEqual(withAudioLang('ba/b', 'bn', true), 'ba[language=bn]/ba/b');
  assert.strictEqual(withAudioLang('bv*+ba/b', '', false), 'bv*+ba/b');
  console.log('PASS audio and subtitle tracks are listed and chosen');

  const m = new DownloadManager({ dataDir: path.join(tmp, 'data'), defaultDir: path.join(tmp, 'out'), ytdlpPath: 'yt-dlp', ffmpegPath: has('ffmpeg') ? path.dirname(String(spawnSync(process.platform === 'win32' ? 'where' : 'which', ['ffmpeg']).stdout).split(/\r?\n/)[0]) : null });
  await assert.rejects(() => m.add({ url: 'http://127.0.0.1:9/x', video: true, cut: { from: 10, to: 5 }, paused: true }));
  const bad = await m.add({ url: 'http://127.0.0.1:9/x', video: true, paused: true, subLangs: ['bn', '../x', '--exec'], audioLang: '; rm' });
  assert.deepStrictEqual(m.items.get(bad.id).subLangs, ['bn']);
  assert.strictEqual(m.items.get(bad.id).alang, undefined);
  console.log('PASS bad clip times and language codes are refused');

  if (has('ffmpeg') && has('yt-dlp')) {
    const src = path.join(tmp, 'clip.mp4');
    assert.strictEqual(spawnSync('ffmpeg', ['-y', '-loglevel', 'error', '-f', 'lavfi', '-i', 'testsrc=size=160x120:rate=25', '-f', 'lavfi', '-i', 'sine', '-t', '20', '-c:v', 'libx264', '-preset', 'ultrafast', '-c:a', 'aac', '-shortest', src]).status, 0);
    const data = fs.readFileSync(src);
    const server = http.createServer((req, res) => {
      const r = /bytes=(\d+)-(\d*)/.exec(req.headers.range || ''); const s = r ? +r[1] : 0, e = r && r[2] ? Math.min(+r[2], data.length - 1) : data.length - 1;
      res.writeHead(r ? 206 : 200, { 'Content-Type': 'video/mp4', 'Content-Length': e - s + 1, 'Accept-Ranges': 'bytes', ...(r ? { 'Content-Range': `bytes ${s}-${e}/${data.length}` } : {}) });
      res.end(data.subarray(s, e + 1));
    });
    await new Promise((r) => server.listen(0, '127.0.0.1', r));
    const v = await m.add({ url: `http://127.0.0.1:${server.address().port}/clip.mp4`, video: true, cut: { from: 5, to: 10 } });
    for (let i = 0; i < 600 && !['done', 'error'].includes(m.items.get(v.id).status); i++) await sleep(100);
    const it = m.items.get(v.id);
    assert.strictEqual(it.status, 'done', it.error);
    assert.ok(/5s-10s\.mp4$/.test(it.filename), it.filename);
    const p = spawnSync('ffmpeg', ['-hide_banner', '-i', path.join(it.dir, it.filename)]);
    const d = /Duration: 00:00:([\d.]+)/.exec(String(p.stderr));
    assert.ok(d && +d[1] > 4 && +d[1] < 6.5, 'clip length ' + (d && d[1]));
    server.close();
    console.log('PASS only the chosen part of the video is saved (' + d[1] + 's)');
  } else console.log('SKIP real clip (no yt-dlp or ffmpeg)');

  m.shutdown(); fs.rmSync(tmp, { recursive: true, force: true });
  console.log('ALL STAGE 2 TESTS PASSED');
  process.exit(0);
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
