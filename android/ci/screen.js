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
  try {
    await c.audio(); await sleep(800);
    const s = await c.audio();
    console.log(s.rate === 32000 && s.data.length > 10000 ? 'AUDIO OK' : 'AUDIO BAD', s.rate, s.data.length);
  } catch (e) { console.log('AUDIO FAIL', e.message); }
  try {
    const st = await c.phone({ t: 'state' }), sms = await c.phone({ t: 'sms' }), apps = await c.phone({ t: 'apps' });
    console.log('PHONE STATE', JSON.stringify(st.can), st.call, 'notes', st.notes.length, 'sms', sms.sms.length, 'apps', apps.apps.length);
    console.log(st.can.sms && st.can.calls && st.can.notes && apps.apps.length > 3 ? 'PHONE OK' : 'PHONE BAD');
    const open = await c.phone({ t: 'open', pkg: 'com.android.settings' });
    console.log(open.done ? 'OPEN OK' : 'OPEN BAD');
    await sleep(2000);
    const bad = await c.phone({ t: 'dial', number: '*#06#' });
    console.log(bad.done ? 'DIAL CODE NOT BLOCKED' : 'DIAL CODE BLOCKED');
  } catch (e) { console.log('PHONE FAIL', e.message); }
  for (const front of [false, true]) {
    try {
      const f = await c.camera(front);
      fs.writeFileSync(process.argv[2] + '/113-camera-' + (front ? 'front' : 'back') + '.jpg', f.data);
      console.log(f.data[0] === 0xff && f.data[1] === 0xd8 ? 'CAMERA OK' : 'CAMERA BAD', front ? 'front' : 'back', f.data.length);
    } catch (e) { console.log('CAMERA FAIL', front ? 'front' : 'back', e.message); }
  }
  await c.close();
  process.exit(0);
})().catch((e) => { console.log('FAIL', e.message); process.exit(1); });
