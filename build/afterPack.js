// electron-builder-এ signAndEditExecutable বন্ধ থাকায় SmartDM.exe-তে আইকন বসত না (Electron-এর আইকন থেকে যেত)।
// তাই প্যাক হওয়ার পর rcedit দিয়ে exe-তে নিজের আইকন আর নাম বসানো হয়।
const path = require('path');
const rcedit = require('rcedit');
exports.default = async function (ctx) {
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
