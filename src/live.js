'use strict';
// লাইভ স্ট্রিম রেকর্ড: ffmpeg দিয়ে চলতে থাকা স্ট্রিম .ts ফাইলে ধরা, থামালে MP4 বানানো
const fs = require('fs');
const { spawn } = require('child_process');
const { URL } = require('url');

const isM3u8 = (u) => { try { return /\.m3u8$/i.test(new URL(u).pathname); } catch (e) { return false; } };

async function text(open, url, headers) {
  const res = await open(url, { headers });
  if (res.statusCode >= 400) { res.resume(); throw new Error(`HTTP ${res.statusCode}`); }
  return new Promise((resolve, reject) => {
    let s = '';
    res.on('data', (d) => { s += d; if (s.length > 4e6) res.destroy(new Error('প্লেলিস্ট অনেক বড়')); });
    res.on('end', () => resolve({ s, url: res.finalUrl || url }));
    res.on('error', reject);
  });
}

// .m3u8-এ শেষের চিহ্ন (#EXT-X-ENDLIST) না থাকলে স্ট্রিমটা এখনও চলছে
async function isLivePlaylist(open, url, headers = {}) {
  let p = await text(open, url, headers);
  if (!/^#EXTM3U/.test(p.s)) return false;
  if (/#EXT-X-STREAM-INF/.test(p.s)) {
    const next = p.s.split(/\r?\n/).find((l) => l && !l.startsWith('#'));
    if (!next) return false;
    p = await text(open, new URL(next, p.url).href, headers);
  }
  return /#EXTINF/.test(p.s) && !/#EXT-X-ENDLIST|#EXT-X-PLAYLIST-TYPE:\s*VOD/.test(p.s);
}

const headerText = (h) => Object.entries(h || {}).filter(([k, v]) => v && !/[\r\n]/.test(k + v)).map(([k, v]) => `${k}: ${v}\r\n`).join('');

// inputs: [{ url, headers }] (ভিডিও আর অডিও আলাদা হলে দুটো)
function record({ ffmpeg, inputs, out, proxy = null, onProgress }) {
  const args = ['-hide_banner', '-loglevel', 'error', '-nostats', '-progress', 'pipe:1', '-y'];
  for (const i of inputs) {
    if (/^https?:/i.test(i.url)) {
      args.push('-reconnect', '1', '-reconnect_streamed', '1', '-reconnect_delay_max', '30', '-rw_timeout', '30000000');
      const h = headerText(i.headers); if (h) args.push('-headers', h);
      if (proxy) args.push('-http_proxy', `http://${proxy.user ? encodeURIComponent(proxy.user) + ':' + encodeURIComponent(proxy.pass) + '@' : ''}${proxy.host}:${proxy.port}`);
    }
    args.push('-i', i.url);
  }
  if (inputs.length > 1) args.push('-map', '0:v:0?', '-map', '1:a:0?');
  args.push('-c', 'copy', '-f', 'mpegts', out);
  const proc = spawn(ffmpeg, args, { windowsHide: true });
  let asked = false, err = '', buf = '', timer = null;
  proc.stdin.on('error', () => { /* ffmpeg আগেই বন্ধ */ });
  const done = new Promise((resolve, reject) => {
    proc.stdout.on('data', (d) => {
      buf += d; const ls = buf.split('\n'); buf = ls.pop();
      for (const l of ls) { const m = /^out_time_us=(\d+)/.exec(l); if (m) onProgress(+m[1] / 1e6); }
    });
    proc.stderr.on('data', (d) => { err = (err + d).slice(-600); });
    proc.on('error', () => reject(new Error('ffmpeg পাওয়া যায়নি, তাই লাইভ রেকর্ড করা গেল না')));
    proc.on('close', (code) => {
      clearTimeout(timer);
      if (code === 0 || asked) return resolve({ cut: false });
      let size = 0; try { size = fs.statSync(out).size; } catch (e) { /* নেই */ }
      if (size > 0) return resolve({ cut: true }); // সংযোগ কেটে গেছে, যতটুকু ধরা হয়েছে সেটুকু রাখা
      reject(new Error(err.trim().split('\n').pop() || 'লাইভ রেকর্ড শুরু করা গেল না'));
    });
  });
  // ffmpeg-কে ভদ্রভাবে থামানো ('q'), না থামলে বন্ধ করা
  const stop = () => { if (asked) return; asked = true; try { proc.stdin.write('q'); } catch (e) { /* ignore */ } timer = setTimeout(() => { try { proc.kill('SIGKILL'); } catch (e) { /* ignore */ } }, 8000); };
  return { proc, done, stop };
}

function toMp4(ffmpeg, ts, mp4) {
  return new Promise((resolve) => {
    let p;
    try { p = spawn(ffmpeg, ['-hide_banner', '-loglevel', 'error', '-y', '-i', ts, '-map', '0:v?', '-map', '0:a?', '-c', 'copy', '-bsf:a', 'aac_adtstoasc', '-movflags', '+faststart', mp4], { windowsHide: true }); } catch (e) { return resolve(false); }
    p.on('error', () => resolve(false));
    p.on('close', (code) => { const ok = code === 0 && fs.existsSync(mp4) && fs.statSync(mp4).size > 0; if (!ok) { try { fs.unlinkSync(mp4); } catch (e) { /* ignore */ } } resolve(ok); });
  });
}

module.exports = { isM3u8, isLivePlaylist, record, toMp4 };
