// Windows-এ বড় ফাইলের শেষ দিকে প্রথম লেখায় কতক্ষণ আটকায় (NTFS ফাঁকা অংশ শূন্য দিয়ে ভরে)
const fs = require('fs'), path = require('path'), os = require('os'), { execFileSync } = require('child_process');
(async () => {
  for (const sparse of [false, true]) {
    const f = path.join(os.tmpdir(), 'pre-' + sparse + '.bin');
    const h = await fs.promises.open(f, 'w+');
    if (sparse) execFileSync('fsutil', ['sparse', 'setflag', f]);
    await h.truncate(2 * 1024 ** 3);
    const t = Date.now(); await h.write(Buffer.alloc(65536, 1), 0, 65536, 1792 * 1024 ** 2); await h.sync();
    console.log(`RESULT first write at 1.75 GB of a 2 GB file, sparse=${sparse}: ${Date.now() - t} ms`);
    await h.close(); fs.unlinkSync(f);
  }
})().catch((e) => console.log('RESULT prealloc FAILED ' + e.message));
