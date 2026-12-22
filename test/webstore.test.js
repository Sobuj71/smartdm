// Web Store-এর কপি ঠিকমতো বানানো হচ্ছে কি না
const assert = require('assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const out = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-ws-'));
process.argv = [process.argv[0], 'x', out, '--no-zip'];
const { build } = require('../build/webstore-pack.js');
const { dir } = build();
const m = JSON.parse(fs.readFileSync(path.join(dir, 'manifest.json'), 'utf8'));
assert.strictEqual(m.manifest_version, 3);
assert.ok(!m.permissions.includes('activeTab'), 'activeTab বাদ যায়নি');
assert.ok(m.description.length <= 132);
for (const f of ['background.js', 'content.js']) {
  const s = fs.readFileSync(path.join(dir, f), 'utf8');
  assert.ok(s.includes('const STORE_BUILD = true;'), f + ': STORE_BUILD true হয়নি');
  assert.ok(!s.includes('const STORE_BUILD = false;'));
}
for (const f of ['consent.html', 'consent.js', 'icon.png', 'popup.html']) assert.ok(fs.existsSync(path.join(dir, f)), f + ' নেই');
// মূল ফোল্ডার যেমন ছিল তেমন
const src = fs.readFileSync(path.join(__dirname, '..', 'extension', 'background.js'), 'utf8');
assert.ok(src.includes('const STORE_BUILD = false;'));
// স্টোরের কপিতে YouTube আটকানো
const yt = /^https?:\/\/([^/]*\.)?(youtube\.com|youtu\.be|youtube-nocookie\.com|googlevideo\.com|ytimg\.com)(:\d+)?(\/|$)/i;
const bg = fs.readFileSync(path.join(dir, 'background.js'), 'utf8');
assert.ok(bg.includes(yt.source.replace(/\//g, '\\/')) || bg.includes('youtube-nocookie'), 'YouTube নিয়ম নেই');
for (const u of ['https://www.youtube.com/watch?v=x', 'https://youtu.be/x', 'https://rr1.googlevideo.com/v', 'https://m.youtube.com/', 'https://www.youtube.com']) assert.ok(yt.test(u), u);
for (const u of ['https://example.com/a.zip', 'https://notyoutube.com/x', 'https://vimeo.com/1']) assert.ok(!yt.test(u), u);
fs.rmSync(out, { recursive: true, force: true });
console.log('webstore test OK');
