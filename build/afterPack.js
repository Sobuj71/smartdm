// electron-builder-এ signAndEditExecutable বন্ধ থাকায় SmartDM.exe-তে আইকন বসত না (Electron-এর আইকন থেকে যেত)।
// তাই প্যাক হওয়ার পর rcedit দিয়ে exe-তে নিজের আইকন আর নাম বসানো হয়।
const path = require('path');
const { execFileSync } = require('child_process');
const rcedit = require('rcedit');
exports.default = async function (ctx) {
  // Mac: Apple-এর পেইড সই নেই, তাই অন্তত নিজে-সই (ad-hoc); না দিলে Apple Silicon-এ "ক্ষতিগ্রস্ত" বলে খোলে না
  if (ctx.electronPlatformName === 'darwin') {
    const app = path.join(ctx.appOutDir, `${ctx.packager.appInfo.productFilename}.app`);
    execFileSync('codesign', ['--force', '--deep', '--sign', '-', app], { stdio: 'inherit' });
    return;
  }
  if (ctx.electronPlatformName !== 'win32') return;
  const name = ctx.packager.appInfo.productFilename;
  const exe = path.join(ctx.appOutDir, `${name}.exe`);
  const v = ctx.packager.appInfo.version;
  await rcedit(exe, {
    icon: path.join(__dirname, 'icon.ico'),
    'file-version': v, 'product-version': v,
    'version-string': { ProductName: 'SmartDM', FileDescription: 'SmartDM — Smart Download Manager', CompanyName: 'SmartDM', OriginalFilename: `${name}.exe`, InternalName: name },
  });
  console.log('afterPack: icon set on', exe);
};
