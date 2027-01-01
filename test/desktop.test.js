'use strict';
// Mac আর Linux-এর আলাদা কাজ: ইনস্টলার বাছাই, ইঞ্জিনের নাম, স্লিপ/বন্ধ, নিজে চালু হওয়া
const assert = require('assert');
const fs = require('fs'), os = require('os'), path = require('path');
const plat = require('../src/platform');

assert.strictEqual(plat.installer('win32', 'x64', {}).api, '/api/windows');
assert.strictEqual(plat.installer('darwin', 'arm64', {}).api, '/api/mac');
assert.strictEqual(plat.installer('darwin', 'x64', {}).api, '/api/mac-intel');
assert.strictEqual(plat.installer('linux', 'x64', { APPIMAGE: '/a/SmartDM.AppImage' }).api, '/api/linux');
assert.strictEqual(plat.installer('linux', 'x64', {}).ext, '.deb');
assert.deepStrictEqual(['win32', 'darwin', 'linux'].map(plat.ytdlpAsset), ['yt-dlp.exe', 'yt-dlp_macos', 'yt-dlp_linux']);
assert.deepStrictEqual(['win32', 'darwin', 'linux'].map(plat.family), ['windows', 'mac', 'linux']);
assert.strictEqual(plat.powerCommand('sleep', 'linux')[0], 'systemctl');
assert.strictEqual(plat.powerCommand('exit', 'darwin'), null);

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-desk-'));
const file = plat.linuxAutostart(true, '/opt/My Apps/smart"dm', tmp);
assert.ok(fs.readFileSync(file, 'utf8').includes('Exec="/opt/My Apps/smart\\"dm" --hidden'));
plat.linuxAutostart(false, '', tmp);
assert.ok(!fs.existsSync(file));

// সাইটে যত ফাইল দেওয়া হয়, R2-র রাখার তালিকায়ও ততগুলো থাকতে হবে, নইলে পরের আপলোডে মুছে যাবে
const root = path.join(__dirname, '..');
const keep = /KEEP="([^"]+)"/.exec(fs.readFileSync(path.join(root, '.github/scripts/r2-upload.sh'), 'utf8'))[1].split(' ');
const files = [...fs.readFileSync(path.join(root, 'web/src/core.js'), 'utf8').matchAll(/file: '([^']+)'/g)].map((m) => m[1]);
assert.deepStrictEqual(files.sort(), keep.sort());
console.log('ALL DESKTOP TESTS PASSED');
