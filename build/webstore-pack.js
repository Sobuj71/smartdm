// SmartDM: Chrome Web Store-এ জমা দেওয়ার জন্য এক্সটেনশনের কপি আর zip তৈরি করে।
// চালানো: node build/webstore-pack.js [আউটপুট-ফোল্ডার] [--no-zip]
// extension/ ফোল্ডার বদলায় না; আলাদা কপিতে:
//  - STORE_BUILD = true (YouTube-এ কাজ বন্ধ, প্রথমবার অনুমতির পাতা)
//  - অপ্রয়োজনীয় activeTab অনুমতি বাদ (<all_urls> থাকায় লাগে না)
//  - স্টোরের জন্য ইংরেজি+বাংলা ছোট বিবরণ
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const SRC = path.join(__dirname, '..', 'extension');
const args = process.argv.slice(2);
const noZip = args.includes('--no-zip');
const OUT = path.resolve(args.find((a) => !a.startsWith('--')) || path.join(__dirname, '..', 'dist-webstore'));
const DESC = 'Send browser downloads and page videos to the SmartDM download manager on your PC. ডাউনলোড SmartDM অ্যাপে পাঠায়।';

function build() {
  const dir = path.join(OUT, 'extension');
  fs.rmSync(dir, { recursive: true, force: true });
  fs.mkdirSync(dir, { recursive: true });
  for (const f of fs.readdirSync(SRC)) {
    if (f.endsWith('.zip') || f.startsWith('.')) continue;
    fs.cpSync(path.join(SRC, f), path.join(dir, f), { recursive: true });
  }
  for (const f of ['background.js', 'content.js']) {
    const p = path.join(dir, f);
    const s = fs.readFileSync(p, 'utf8');
    const n = s.split('const STORE_BUILD = false;').length - 1;
    if (n !== 1) throw new Error(`${f}: STORE_BUILD লাইন ${n} বার পাওয়া গেছে (১ বার থাকার কথা)`);
    fs.writeFileSync(p, s.replace('const STORE_BUILD = false;', 'const STORE_BUILD = true;'));
  }
  const mp = path.join(dir, 'manifest.json');
  const m = JSON.parse(fs.readFileSync(mp, 'utf8'));
  m.permissions = m.permissions.filter((p) => p !== 'activeTab');
  if (DESC.length > 132) throw new Error('বিবরণ ১৩২ অক্ষরের বেশি');
  m.description = DESC;
  fs.writeFileSync(mp, JSON.stringify(m, null, 2) + '\n');
  return { dir, version: m.version };
}

function zip(dir, version) {
  const file = path.join(OUT, `SmartDM-Extension-${version}-webstore.zip`);
  fs.rmSync(file, { force: true });
  if (process.platform === 'win32') {
    execFileSync('powershell', ['-NoProfile', '-Command', `Compress-Archive -Path '${dir}\\*' -DestinationPath '${file}'`], { stdio: 'inherit' });
  } else {
    execFileSync('zip', ['-r', '-X', '-q', file, '.'], { cwd: dir, stdio: 'inherit' });
  }
  return file;
}

if (require.main === module) {
  const { dir, version } = build();
  console.log('কপি তৈরি:', dir);
  if (!noZip) console.log('zip তৈরি:', zip(dir, version));
}
module.exports = { build, DESC };
