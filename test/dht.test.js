'use strict';
// DHT-র শুরুর ঠিকানা: নকল রাউটার আর নোড দিয়ে
const assert = require('assert');
const dgram = require('dgram');
const { findEntryPoint } = require('../src/dht');
const { args } = require('../src/torrent');

const bind = () => new Promise((r) => { const s = dgram.createSocket('udp4'); s.bind(0, '127.0.0.1', () => r(s)); });

(async () => {
  const node = await bind(), router = await bind();
  node.on('message', (m, f) => node.send('d1:rd2:id20:aaaaaaaaaaaaaaaaaaaa5:token4:abcde1:t2:sd1:y1:re', f.port, f.address));
  router.on('message', (m, f) => {
    const n = Buffer.alloc(26, 1); n.set([127, 0, 0, 1], 20); n.writeUInt16BE(nodePort, 24);
    router.send(Buffer.concat([Buffer.from('d1:rd2:id20:bbbbbbbbbbbbbbbbbbbb5:nodes26:'), n, Buffer.from('e1:t2:sd1:y1:re')]), f.port, f.address);
  });
  const nodePort = node.address().port;
  const routers = [['127.0.0.1', router.address().port]];
  assert.strictEqual(await findEntryPoint({ routers }), '127.0.0.1:' + node.address().port);
  node.close();
  assert.strictEqual(await findEntryPoint({ routers, timeout: 500 }), null);
  router.close();
  assert(args({ url: 'u', dir: 'd', dataDir: 'x', entry: '1.2.3.4:5' }).includes('--dht-entry-point=1.2.3.4:5'));
  console.log('PASS DHT entry point');
})().catch((e) => { console.error(e); process.exit(1); });
