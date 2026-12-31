'use strict';
// ইমুলেটরের ফোনের জন্য পিসি: আসল src/phone.js + src/link.js, অনুরোধ এলেই Accept
const fs = require('fs'), path = require('path'), crypto = require('crypto');
const phone = require('../../src/phone');
const { createLink } = require('../../src/link');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const dl = '/tmp/pc-from-phone';
const raw = (p, kind, id) => new Promise((resolve, reject) => {
  require('http').get({ host: p.ip, port: p.port, path: `/get?kind=${kind}&id=${id}`, headers: { 'X-SmartDM-Code': p.token } }, (res) => {
    let n = 0; res.on('data', (d) => { n += d.length; }); res.on('end', () => resolve(n)); res.on('error', reject);
  }).on('error', reject);
});

(async () => {
  let link;
  link = createLink({ saveDir: () => dl, onAsk: () => setTimeout(() => link.answer(link.state().ask.id, true), 500) });
  await phone.start({ port: 6804, code: () => 'ABCD2345', onLink() {}, saveDir: () => dl, onConnect: link.onConnect, onBye: link.onBye });
  for (let i = 0; i < 60 && !link.phone(); i++) await sleep(1000);
  if (!link.phone()) throw new Error('no phone');
  link.phone().ip = '127.0.0.1'; link.phone().port = 6811; // adb forward
  await sleep(12000); // ফোনের পর্দার ছবি তোলার সময়
  let photos = [];
  for (const kind of ['photos', 'videos', 'music', 'apps', 'docs', 'files']) {
    const l = await link.list(kind);
    console.log(kind, l.ok ? l.total + (l.denied ? ' denied' : '') : 'no list');
    if (!l.ok || l.denied) throw new Error('list ' + kind);
    if (kind === 'photos') {
      if (l.total < 1) throw new Error('no photos');
      if (!(await link.thumb(kind, l.items[0].id)).startsWith('data:image/')) throw new Error('no thumb');
      photos = l.items.slice(0, 2);
    }
    if (kind === 'docs' || kind === 'music') {
      const want = kind === 'docs' ? 'sdm-report.pdf' : 'sdm-song.mp3', f = l.items.find((x) => x.name === want);
      if (!f) throw new Error('missing ' + want);
      const size = await raw(link.phone(), kind, f.id); // link.get শেষে সংযোগ কাটে, তাই সরাসরি
      if (size !== 40000) throw new Error('get ' + want + ' ' + size);
      console.log('read', want);
    }
  }
  if ((await link.thumb('files', '../../etc')) !== '') throw new Error('bad id answered');
  if (!(await link.get('photos', photos)).ok) throw new Error('get');
  for (const f of photos) {
    const want = path.join('/tmp/shots', f.name);
    const hash = (p) => crypto.createHash('sha256').update(fs.readFileSync(p)).digest('hex');
    if (fs.existsSync(want) && hash(want) !== hash(path.join(dl, f.name))) throw new Error('changed ' + f.name);
  }
  console.log('downloaded', fs.readdirSync(dl).join(', '));
  if (link.phone()) throw new Error('still connected after the transfer');
  console.log('LINK DONE');
  await sleep(1000);
  process.exit(0);
})().catch((e) => { console.log('LINK FAIL', e.message); process.exit(1); });
