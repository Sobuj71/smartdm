'use strict';
// PC থেকে ইমুলেটরের পর্দা দেখা আর চালানো: ছবি আসে, "হোম" চাপলে পর্দা বদলায়
const fs = require('fs');
const access = require('../../src/access');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
(async () => {
  const c = await access.connect('127.0.0.1:6814', { name: 'Home-PC' });
  await sleep(1500);
  const a = await c.screen();
  fs.writeFileSync(process.argv[2] + '/111-remote-before.jpg', a.data);
  console.log('SCREEN', a.w, a.h, a.data.length);
  await c.input({ t: 'home' });
  await sleep(3000);
  const b = await c.screen();
  fs.writeFileSync(process.argv[2] + '/112-remote-after-home.jpg', b.data);
  console.log(a.data.equals(b.data) ? 'HOME DID NOTHING' : 'CONTROL OK');
  await c.close();
  process.exit(0);
})().catch((e) => { console.log('FAIL', e.message); process.exit(1); });
