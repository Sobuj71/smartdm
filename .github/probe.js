const fs = require('fs');
const torrent = require('../src/torrent');
const dht = require('../src/dht');
(async () => {
  for (let i = 0; i < 3; i++) { const t0 = Date.now(); console.log('ENTRY', await dht.findEntryPoint(), (Date.now() - t0) + 'ms'); }
  fs.mkdirSync('app_data', { recursive: true });
  for (const round of ['fresh', 'again']) {
    let last = null;
    const t = torrent.run({ aria2: 'aria2c', url: process.argv[2], dir: require('path').resolve('app_out'), dataDir: require('path').resolve('app_data'), onStatus: (s) => { last = s; }, onFile: () => {} });
    for (let i = 1; i <= 8; i++) { await new Promise((r) => setTimeout(r, 10000)); if (last) console.log(`APP ${round} ${i * 10}s conns=${last.conns} seeds=${last.seeds} rate=${Math.round(last.speed / 1024)}KB/s done=${Math.round(last.done / 1048576)}MB`); }
    t.proc.kill(); await t.done.catch(() => {});
    console.log('dht.dat', fs.existsSync('app_data/dht.dat') ? fs.statSync('app_data/dht.dat').size : -1);
    fs.rmSync('app_out', { recursive: true, force: true });
  }
  process.exit(0);
})();
