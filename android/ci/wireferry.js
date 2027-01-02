// পিসি থেকে ইমুলেটরের ফোনে: ফোল্ডার, অনেক ছোট ফাইল, কেটে গিয়ে আবার শুরু, মেসেজ
'use strict';
const fs = require('fs'), path = require('path'), http = require('http'), crypto = require('crypto');
const share = require('../../src/share');
const addr = '127.0.0.1:6811', code = 'ABCD2345';
(async () => {
  const dir = '/tmp/wf/trip';
  fs.mkdirSync(path.join(dir, 'inner'), { recursive: true });
  for (let i = 0; i < 60; i++) fs.writeFileSync(path.join(dir, 'inner', 'n' + i + '.txt'), 'file ' + i);
  fs.writeFileSync('/tmp/wf/resume.bin', crypto.randomBytes(8 * 1048576));
  const h = await share.hello(addr, code);
  console.log('HELLO', h.v, h.text);
  const { files } = share.expand([dir]);
  // তালিকা দেওয়া দফা পুরো হলে ফোন নেওয়া বন্ধ করে, তাই ফোল্ডারটা সবার শেষে
  const [big] = share.expand(['/tmp/wf/resume.bin']).files, key = share.keyOf('ci', big);
  await new Promise((done) => {
    const req = http.request({ host: '127.0.0.1', port: 6811, method: 'POST', path: `/file?name=resume.bin&key=${key}&off=0`, headers: { 'X-SmartDM-Code': code, 'Content-Length': big.size } });
    req.on('error', () => {});
    req.write(fs.readFileSync(big.path).subarray(0, 3 * 1048576), () => setTimeout(() => { req.destroy(); done(); }, 1500));
  });
  await new Promise((r) => setTimeout(r, 1500));
  console.log('PART', await share.have(addr, code, key));
  console.log('TEXT', await share.sendText(addr, code, 'হ্যালো, পিসি থেকে https://example.com', 'Office-PC'));
  let first = null;
  const a = await share.sendAll(addr, code, [big], { batch: 'wf0', peer: h, from: 'ci', onState: (i, p) => { if (first === null && p.done != null) first = p.done; } });
  console.log('RESUMED', a[0], first > 1048576);
  await share.offer(addr, code, 'wf1', files);
  const f = await share.sendAll(addr, code, files, { batch: 'wf1', peer: h, from: 'ci' });
  console.log('FOLDER', f.filter(Boolean).length, files.length);
  await new Promise((r) => setTimeout(r, 1000));
})();
