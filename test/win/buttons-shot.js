// আসল অ্যাপ "নরম কাচ" থিমে চালিয়ে পুরো স্ক্রিনের ছবি (অস্থায়ী যাচাই)
const { app, BrowserWindow } = require('electron');
const fs = require('fs'), os = require('os'), path = require('path');
const { execFile } = require('child_process');
const out = path.resolve(process.argv[process.argv.length - 1]);
fs.mkdirSync(out, { recursive: true });
const data = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-'));
app.setPath('userData', data);
fs.writeFileSync(path.join(data, 'settings.json'), JSON.stringify({ opt: { theme: 'mac', lang: 'bn' } }));
require('../../src/main.js');
app.whenReady().then(() => setTimeout(async () => {
  const w = BrowserWindow.getAllWindows()[0];
  w.show(); w.focus(); w.setAlwaysOnTop(true);
  await w.webContents.executeJavaScript("document.querySelectorAll('dialog[open]').forEach((d) => d.close()); 1");
  await new Promise((r) => setTimeout(r, 2000));
  const left = await w.webContents.executeJavaScript("document.querySelectorAll('.tlights').length + ':' + document.body.className");
  console.log('tlights:theme', left);
  const ps = "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; $b=[System.Windows.Forms.Screen]::PrimaryScreen.Bounds; $i=New-Object System.Drawing.Bitmap $b.Width,$b.Height; $g=[System.Drawing.Graphics]::FromImage($i); $g.CopyFromScreen($b.Location,[System.Drawing.Point]::Empty,$b.Size); $i.Save('" + path.join(out, 'screen.png') + "')";
  execFile('powershell', ['-NoProfile', '-Command', ps], (e) => { if (e) console.log(e.message); app.exit(!e && left.startsWith('0:') && left.includes('t-mac') ? 0 : 1); });
}, 8000));
