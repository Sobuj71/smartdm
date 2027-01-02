'use strict';
// এই কম্পিউটারের স্ক্রিন অন্য যন্ত্রে দেখানো আর সেখান থেকে চালানো। ডিফল্টে বন্ধ।
// দেখা হলেই কোণায় একটা চিহ্ন থাকে, এক চাপে সংযোগ কাটা যায়। চালানো আপাতত শুধু Windows-এ।
const { spawn } = require('child_process');
const path = require('path');
const { app, BrowserWindow, desktopCapturer, ipcMain, screen } = require('electron');

// PowerShell একবার চালু থেকে লাইন পড়ে Windows-এর SendInput ডাকে; আলাদা কোনো প্রোগ্রাম লাগে না
const PS = `
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -TypeDefinition @"
using System; using System.Runtime.InteropServices;
public static class I {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern int GetSystemMetrics(int n);
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, int x, int y, int d, UIntPtr e);
  [DllImport("user32.dll")] public static extern void keybd_event(byte vk, byte scan, uint f, UIntPtr e);
  [StructLayout(LayoutKind.Sequential)] public struct KI { public ushort vk, scan; public uint flags, time; public IntPtr extra; public int pad1, pad2; }
  [StructLayout(LayoutKind.Sequential)] public struct IN { public uint type; public KI ki; }
  [DllImport("user32.dll")] public static extern uint SendInput(uint n, IN[] i, int size);
  public static void Char(char c) {
    var a = new IN[2]; a[0].type = 1; a[0].ki.scan = c; a[0].ki.flags = 4; a[1] = a[0]; a[1].ki.flags = 6;
    SendInput(2, a, Marshal.SizeOf(typeof(IN)));
  }
}
"@
[I]::SetProcessDPIAware() | Out-Null
while (($l = [Console]::In.ReadLine()) -ne $null) {
  $p = $l.Split(' ')
  if ($p[0] -eq 'm') { [I]::SetCursorPos([int]([I]::GetSystemMetrics(0) * [int]$p[1] / 10000), [int]([I]::GetSystemMetrics(1) * [int]$p[2] / 10000)) | Out-Null }
  elseif ($p[0] -eq 'b') { [I]::mouse_event([uint32]$p[1], 0, 0, [int]$p[2], [UIntPtr]::Zero) }
  elseif ($p[0] -eq 'k') { [I]::keybd_event([byte]$p[1], 0, [uint32]$p[2], [UIntPtr]::Zero) }
  elseif ($p[0] -eq 't') { foreach ($c in [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($p[1])).ToCharArray()) { [I]::Char($c) } }
}
`;
const KEYS = { Enter: 13, Backspace: 8, Tab: 9, Escape: 27, Delete: 46, Home: 36, End: 35, PageUp: 33, PageDown: 34, ArrowLeft: 37, ArrowUp: 38, ArrowRight: 39, ArrowDown: 40, Control: 17, Shift: 16, Alt: 18, Meta: 91, ' ': 32 };
for (let i = 1; i <= 12; i++) KEYS['F' + i] = 111 + i;

const n = (v, max = 10000) => Math.max(0, Math.min(max, Math.round(+v || 0)));
// অন্য যন্ত্রের নির্দেশ থেকে PowerShell-এর লাইন; বাইরের লেখা কখনো কমান্ড হয় না (শুধু সংখ্যা আর base64)
function lines(c) {
  const at = () => `m ${n(c.x)} ${n(c.y)}`;
  const right = c.b === '2';
  switch (c.t) {
    case 'move': return [at()];
    case 'down': return [at(), `b ${right ? 8 : 2} 0`];
    case 'up': return [at(), `b ${right ? 16 : 4} 0`];
    case 'tap': return [at(), 'b 2 0', 'b 4 0'];
    case 'long': return [at(), 'b 8 0', 'b 16 0']; // ফোনে লম্বা চাপ = এখানে ডান ক্লিক
    case 'scroll': return [at(), `b 2048 ${Math.max(-1200, Math.min(1200, Math.round(+c.d || 0)))}`];
    case 'swipe': return [at(), 'b 2 0', `m ${n(c.x2)} ${n(c.y2)}`, 'b 4 0'];
    case 'key': {
      const k = String(c.k || ''), vk = KEYS[k] || (/^[a-z0-9]$/i.test(k) ? k.toUpperCase().charCodeAt(0) : 0);
      if (!vk) return [];
      const mods = [c.ctrl === '1' && 17, c.alt === '1' && 18, c.shift === '1' && 16].filter(Boolean);
      return [...mods.map((m) => `k ${m} 0`), `k ${vk} 0`, `k ${vk} 2`, ...mods.reverse().map((m) => `k ${m} 2`)];
    }
    case 'text': return c.s ? ['t ' + Buffer.from(String(c.s).slice(0, 2000), 'utf8').toString('base64')] : [];
    default: return [];
  }
}

function setup({ allowed, end, label }) {
  let ps = null, mark = null, markFor = null, timer = null, last = null;
  const injector = () => {
    if (ps && ps.exitCode === null) return ps;
    ps = spawn('powershell.exe', ['-NoProfile', '-NonInteractive', '-EncodedCommand', Buffer.from(PS + '\n', 'utf16le').toString('base64')], { stdio: ['pipe', 'ignore', 'ignore'], windowsHide: true });
    ps.on('error', () => { ps = null; });
    ps.stdin.on('error', () => {});
    return ps;
  };
  const hide = () => { if (timer) clearTimeout(timer); timer = null; markFor = null; if (mark && !mark.isDestroyed()) mark.destroy(); mark = null; };
  // "অমুক আপনার স্ক্রিন দেখছে": সবার ওপরে, কোণায়; দেখা বন্ধ হলে সরে যায়
  const show = (s) => {
    if (timer) clearTimeout(timer);
    timer = setTimeout(hide, 6000);
    if (mark && !mark.isDestroyed() && markFor === s.id) return;
    if (mark && !mark.isDestroyed()) mark.destroy();
    markFor = s.id;
    const wa = screen.getPrimaryDisplay().workArea;
    mark = new BrowserWindow({ width: 340, height: 56, x: wa.x + wa.width - 350, y: wa.y + 8, frame: false, resizable: false, movable: true, minimizable: false, maximizable: false, closable: false,
      alwaysOnTop: true, skipTaskbar: true, focusable: true, show: false, webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true } });
    mark.setAlwaysOnTop(true, 'screen-saver');
    mark.loadFile(path.join(__dirname, 'screen-mark.html'), { query: { who: label(s.name) } });
    mark.once('ready-to-show', () => { if (mark) mark.showInactive(); });
  };
  ipcMain.handle('dm:screenCut', () => { if (markFor) end(markFor); hide(); });
  app.on('before-quit', () => { hide(); if (ps) ps.kill(); });

  return {
    async frame(s) {
      if (!allowed()) return null;
      show(s);
      const d = screen.getPrimaryDisplay(), real = { width: d.size.width * d.scaleFactor, height: d.size.height * d.scaleFactor };
      const k = Math.min(1, 1366 / real.width);
      try {
        const [src] = await desktopCapturer.getSources({ types: ['screen'], thumbnailSize: { width: Math.round(real.width * k), height: Math.round(real.height * k) } });
        if (src && !src.thumbnail.isEmpty()) { const z = src.thumbnail.getSize(); last = { data: src.thumbnail.toJPEG(55), w: z.width, h: z.height }; }
      } catch (e) { /* লক করা পর্দা: আগের ছবি */ }
      return last;
    },
    input(c, s) {
      if (!allowed()) return false;
      show(s);
      if (process.platform !== 'win32') return false;
      const out = lines(c);
      if (out.length) injector().stdin.write(out.join('\n') + '\n');
      return true;
    },
    hide,
  };
}

module.exports = { setup, lines, PS };
