'use strict';
// FTP, arXiv আর মিরর
const assert = require('assert');
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), net = require('net'), crypto = require('crypto');
const { spawnSync } = require('child_process');
const links = require('../src/links');
const { DownloadManager, open, setMirrors } = require('../src/engine');

// ছোট্ট FTP সার্ভার (passive mode), একটা ফাইল
function ftpServer(data, log) {
  return net.createServer((c) => {
    let pasv = null, data$ = null, rest = 0;
    const say = (s) => c.write(s + '\r\n');
    say('220 hi');
    let buf = '';
    c.on('data', (d) => {
      buf += d; let i;
      while ((i = buf.indexOf('\r\n')) >= 0) {
        const line = buf.slice(0, i); buf = buf.slice(i + 2);
        const [cmd, ...a] = line.split(' '); log.push(line);
        if (cmd === 'USER') say('331 pass');
        else if (cmd === 'PASS') say('230 ok');
        else if (cmd === 'TYPE') say('200 ok');
        else if (cmd === 'CWD') say('250 ok');
        else if (cmd === 'PWD') say('257 "/"');
        else if (cmd === 'SIZE') say(a.join(' ') === 'file.bin' ? '213 ' + data.length : '550 no');
        else if (cmd === 'MDTM') say('213 20260101000000');
        else if (cmd === 'REST') { rest = +a[0]; say('350 ok'); }
        else if (cmd === 'PASV') {
          pasv = net.createServer((s) => { data$(s); });
          const wait = new Promise((r) => { data$ = r; });
          pasv.wait = wait;
          pasv.listen(0, '127.0.0.1', () => { const p = pasv.address().port; say(`227 ok (127,0,0,1,${p >> 8},${p & 255})`); });
        } else if (cmd === 'RETR') {
          const from = rest; rest = 0; say('150 ok');
          pasv.wait.then((s) => { s.on('error', () => {}); s.end(data.subarray(from), () => say('226 done')); });
        } else if (cmd === 'QUIT') { say('221 bye'); c.end(); }
        else say('502 no');
      }
    });
    c.on('error', () => {});
  });
}

const listen = (s) => new Promise((r) => s.listen(0, '127.0.0.1', () => r(s.address().port)));
const read = (res) => new Promise((r) => { let t = ''; res.on('data', (d) => (t += d)); res.on('end', () => r(t)); });

(async () => {
  assert.deepStrictEqual(links.arxiv('https://arxiv.org/abs/1706.03762v7'), { id: '1706.03762v7', url: 'https://arxiv.org/pdf/1706.03762v7', abs: 'https://arxiv.org/abs/1706.03762v7' });
  assert.strictEqual(links.arxiv('https://arxiv.org/pdf/hep-th/9901001.pdf').id, 'hep-th/9901001');
  assert.strictEqual(links.arxiv('https://example.com/abs/1706.03762'), null);
  assert.strictEqual(links.arxivTitle('<meta name="citation_title" content="Attention Is All &amp; You Need" />'), 'Attention Is All & You Need');
  const asset = 'https://github.com/o/r/releases/download/v1/a.zip';
  setMirrors({ github: 'https://m.example/', hf: 'https://hf.example' });
  assert.strictEqual(links.mirror(asset), 'https://m.example/' + asset);
  assert.strictEqual(links.mirror('https://github.com/o/r/issues'), 'https://github.com/o/r/issues');
  assert.strictEqual(links.mirror('https://huggingface.co/o/m/resolve/main/x.bin'), 'https://hf.example/o/m/resolve/main/x.bin');
  setMirrors(null);
  assert.strictEqual(links.mirror(asset), asset);
  console.log('PASS arXiv and mirror links');

  let seen = null;
  const web = http.createServer((q, r) => { seen = q.headers; r.end('from mirror ' + q.url); });
  const base = 'http://127.0.0.1:' + (await listen(web));
  setMirrors({ github: base });
  const res = await open(asset, { headers: { Cookie: 's=1', Authorization: 'Basic x', Referer: 'https://github.com/' } });
  assert.strictEqual(await read(res), 'from mirror /' + asset);
  assert(!seen.cookie && !seen.authorization && !seen.referer);
  setMirrors(null); web.close();
  console.log('PASS mirror download sends no cookie or password');

  if (spawnSync('aria2c', ['--version']).error) { console.log('SKIP FTP (aria2c নেই)'); process.exit(0); }
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm3-')), data = crypto.randomBytes(3 * 1024 * 1024), log = [];
  const ftp = ftpServer(data, log);
  const port = await listen(ftp);
  const dm = new DownloadManager({ dataDir: tmp, defaultDir: tmp });
  fs.writeFileSync(path.join(tmp, 'file.bin'), 'আগের ফাইল');
  const started = Date.now();
  const v = await dm.add({ url: `ftp://127.0.0.1:${port}/file.bin`, user: 'me', pass: 'secret' });
  assert.strictEqual(v.type, 'ftp');
  assert.notStrictEqual(v.filename, 'file.bin');
  for (let i = 0; i < 1500 && !['done', 'error'].includes(dm.list()[0].status); i++) await new Promise((r) => setTimeout(r, 100));
  const done = dm.list()[0];
  if (done.status !== 'done') console.log('FTP log:', log.slice(-30).join(' | '), done.downloaded, done.size);
  assert.strictEqual(done.status, 'done', done.error);
  assert(fs.readFileSync(path.join(tmp, done.filename)).equals(data));
  assert.strictEqual(fs.readFileSync(path.join(tmp, 'file.bin'), 'utf8'), 'আগের ফাইল');
  assert(log.includes('USER me') && log.includes('PASS secret'));
  console.log(`PASS FTP download with password, old file kept (${Math.round((Date.now() - started) / 1000)}s)`);
  process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
