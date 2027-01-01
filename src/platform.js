// Windows, Mac আর Linux-এ যেসব কাজ আলাদা ভাবে করতে হয়
const fs = require('fs');
const path = require('path');
const os = require('os');

const SITE_FILES = {
  'win32': { api: '/api/windows', ext: '.exe' },
  'darwin-arm64': { api: '/api/mac', ext: '.dmg' },
  'darwin-x64': { api: '/api/mac-intel', ext: '.dmg' },
  'appimage': { api: '/api/linux', ext: '.AppImage' },
  'deb': { api: '/api/linux-deb', ext: '.deb' }
};

// সাইট থেকে এই কম্পিউটারের জন্য কোন ইনস্টলার
function installer(platform = process.platform, arch = process.arch, env = process.env) {
  if (platform === 'darwin') return SITE_FILES[arch === 'arm64' ? 'darwin-arm64' : 'darwin-x64'];
  if (platform === 'linux') return SITE_FILES[env.APPIMAGE ? 'appimage' : 'deb'];
  return SITE_FILES.win32;
}

const family = (platform = process.platform) => (platform === 'darwin' ? 'mac' : platform === 'linux' ? 'linux' : 'windows');
const ytdlpAsset = (platform = process.platform) => (platform === 'darwin' ? 'yt-dlp_macos' : platform === 'linux' ? 'yt-dlp_linux' : 'yt-dlp.exe');

// সব শেষ হলে স্লিপ বা বন্ধ করার কমান্ড
function powerCommand(action, platform = process.platform) {
  const table = {
    win32: { sleep: ['rundll32.exe', ['powrprof.dll,SetSuspendState', '0,1,0']], shutdown: ['shutdown', ['/s', '/t', '0']] },
    darwin: { sleep: ['pmset', ['sleepnow']], shutdown: ['osascript', ['-e', 'tell application "System Events" to shut down']] },
    linux: { sleep: ['systemctl', ['suspend']], shutdown: ['systemctl', ['poweroff']] }
  };
  return (table[platform] && table[platform][action]) || null;
}

// Linux: লগইনের সময় চালু হওয়ার ফাইল (~/.config/autostart)
function linuxAutostart(on, exec, configHome = process.env.XDG_CONFIG_HOME || path.join(os.homedir(), '.config')) {
  const file = path.join(configHome, 'autostart', 'smartdm.desktop');
  if (!on) { fs.rmSync(file, { force: true }); return file; }
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const quoted = '"' + String(exec).replace(/([\\"`$])/g, '\\$1').replace(/%/g, '%%') + '"';
  fs.writeFileSync(file, `[Desktop Entry]\nType=Application\nName=SmartDM\nExec=${quoted} --hidden\nTerminal=false\nX-GNOME-Autostart-enabled=true\n`);
  return file;
}

// Chrome বা Edge বসানো আছে কিনা (Mac/Linux)
function unixBrowser(browser, platform = process.platform, env = process.env) {
  const edge = browser === 'edge';
  const list = platform === 'darwin'
    ? ['/Applications', path.join(os.homedir(), 'Applications')].map((d) => path.join(d, edge ? 'Microsoft Edge.app/Contents/MacOS/Microsoft Edge' : 'Google Chrome.app/Contents/MacOS/Google Chrome'))
    : String(env.PATH || '').split(':').flatMap((d) => (edge ? ['microsoft-edge', 'microsoft-edge-stable'] : ['google-chrome', 'google-chrome-stable', 'chromium', 'chromium-browser']).map((n) => path.join(d, n)));
  return list.find((p) => fs.existsSync(p)) || null;
}

module.exports = { installer, family, ytdlpAsset, powerCommand, linuxAutostart, unixBrowser };
