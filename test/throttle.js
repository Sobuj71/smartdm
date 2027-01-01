'use strict';
// পরীক্ষার জন্য ধীর পথ: অগ্রগতির মাঝখানের অবস্থা দেখা ও ছবি তোলার জন্য।
//   node test/throttle.js <শোনার পোর্ট> <গন্তব্য পোর্ট> <বাইট/সেকেন্ড>
const net = require('net');
function throttle(listen, target, bps) {
  const server = net.createServer((a) => {
    const b = net.connect(target, '127.0.0.1');
    a.on('data', (d) => { a.pause(); b.write(d); setTimeout(() => a.resume(), d.length * 1000 / bps); });
    a.on('end', () => b.end()); b.pipe(a);
    a.on('error', () => b.destroy()); b.on('error', () => a.destroy());
    a.on('close', () => setTimeout(() => b.destroy(), 500));
  });
  server.listen(listen);
  return server;
}
module.exports = throttle;
if (require.main === module) throttle(+process.argv[2], +process.argv[3], +process.argv[4]);
