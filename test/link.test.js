// ফোনের সাথে দুই দিকের সংযোগ: অনুমতি, ফোন দেখা, নামানো, কাটা
'use strict';
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), assert = require('assert'), crypto = require('crypto');
const phone = require('../src/phone');
const share = require('../src/share');
const { createLink } = require('../src/link');
const fakePhone = require('./fake-phone');
const sha = (f) => crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const TOKEN = 'ABCDEFGHJKMNPQRSTUVWXYZ234567892';

function post(port, url, code, body) {
  return new Promise((resolve) => {
    const req = http.request({ host: '127.0.0.1', port, method: 'POST', path: url, headers: { 'X-SmartDM-Code': code } }, (res) => { let b = ''; res.on('data', (d) => { b += d; }); res.on('end', () => resolve({ status: res.statusCode, body: b ? JSON.parse(b) : null })); });
    req.end(JSON.stringify(body));
  });
}

(async () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'sdm-link-')), dl = path.join(tmp, 'dl');
  const photo = path.join(tmp, 'p.jpg'); fs.writeFileSync(photo, crypto.randomBytes(2 * 1048576 + 5));
  let asked = 0; const got = [], sessions = [];
  const link = createLink({ saveDir: () => dl, onAsk: () => asked++, onFile: (f) => got.push(f), addSession: (s) => sessions.push(s), askMs: 1500, pingMs: 100 });
  const pc = await phone.start({ code: () => 'ABCD2345', port: 0, host: '127.0.0.1', onLink() {}, saveDir: () => dl, onConnect: link.onConnect, onBye: link.onBye, open: (ip) => (link.isFrom(ip) ? 'linked' : false) });
  const port = pc.address().port;
  let token = TOKEN, byes = 0;
  const ph = await fakePhone({ token: () => token, onBye: () => byes++, thumb: Buffer.from('png'), files: [{ kind: 'photos', id: '7', name: '../ছবি.jpg', path: photo }] });
  const req = { name: 'Test Phone', port: ph.address().port, token: TOKEN };

  assert.strictEqual((await post(port, '/connect', 'ZZZZ9999', req)).status, 403);
  assert.strictEqual((await post(port, '/connect', 'ABCD2345', { ...req, token: 'short' })).status, 400);
  assert.strictEqual(asked, 0);
  console.log('PASS a connect request needs the pairing code and a long token');

  let p = post(port, '/connect', 'ABCD2345', req); await sleep(200);
  assert.strictEqual(link.state().ask.name, 'Test Phone');
  assert.strictEqual((await post(port, '/connect', 'ABCD2345', req)).body.accepted, false); // একবারে একটা
  link.answer(link.state().ask.id, false);
  assert.strictEqual((await p).body.accepted, false);
  assert.strictEqual(link.state().phone, null);
  assert.deepStrictEqual(await link.list('photos'), { ok: false });
  assert.strictEqual((await post(port, '/connect', 'ABCD2345', req)).body.accepted, false); // কেউ না চাপলে নিজে Refuse
  console.log('PASS refused or unanswered requests connect nothing');

  p = post(port, '/connect', 'ABCD2345', req); await sleep(200);
  link.answer(link.state().ask.id, true);
  assert.strictEqual((await p).body.accepted, true);
  assert.strictEqual(link.state().phone.name, 'Test Phone');
  assert(!JSON.stringify(link.state()).includes(TOKEN), 'token must not reach the window');
  const l = await link.list('photos');
  assert(l.ok && l.total === 1 && l.items[0].name === '_ছবি.jpg', JSON.stringify(l));
  assert.deepStrictEqual(await link.list('secrets'), { ok: false });
  assert((await link.thumb('photos', '7')).startsWith('data:image/png;base64,'));
  assert.deepStrictEqual(await link.get('photos', [{ id: 'nope', name: 'x', size: 1 }]), { ok: false, error: 'some' });
  assert(link.state().phone, 'a failed batch keeps the connection for a retry');
  // যুক্ত ফোন থেকে ফাইল যায়
  assert(await share.sendFile('127.0.0.1:' + port, 'ABCD2345', photo));
  assert((await link.target().hello()).ok);
  console.log('PASS both directions work while connected');
  assert.deepStrictEqual(await link.get('photos', [l.items[0], l.items[0]]), { ok: true, error: '' });
  assert.strictEqual(link.state().phone, null); assert.strictEqual(byes, 1); assert.strictEqual(link.target(), null);
  console.log('PASS the connection closes only after the whole selection has arrived');
  assert.strictEqual(got.length, 2); assert.strictEqual(sha(got[0].path), sha(photo)); assert.notStrictEqual(got[0].path, got[1].path);
  assert.strictEqual(path.dirname(got[0].path), dl);
  assert.strictEqual(sessions[sessions.length - 1].view().percent, 100);
  assert(!fs.readdirSync(dl).some((n) => n.endsWith('.part')));
  console.log('PASS the PC lists the phone, shows thumbnails and downloads files intact');

  p = post(port, '/connect', 'ABCD2345', req); await sleep(200); link.answer(link.state().ask.id, true); await p;
  token = 'gone'; await sleep(500);
  assert.strictEqual(link.state().phone, null);
  assert(!(await share.sendFile('127.0.0.1:' + port, 'ABCD2345', photo)));
  console.log('PASS when the phone stops accepting, the PC disconnects and closes again');

  token = TOKEN;
  p = post(port, '/connect', 'ABCD2345', req); await sleep(200); link.answer(link.state().ask.id, true); await p;
  assert.strictEqual((await post(port, '/bye', 'ABCD2345', { token: 'ZZZZZZZZZZZZZZZZZZZZZZZZZZ' })).status, 200);
  assert(link.state().phone, 'a wrong token must not disconnect');
  await post(port, '/bye', 'ABCD2345', { token: TOKEN });
  assert.strictEqual(link.state().phone, null);
  p = post(port, '/connect', 'ABCD2345', req); await sleep(200); link.answer(link.state().ask.id, true); await p;
  await link.end(); assert.strictEqual(link.state().phone, null); assert.strictEqual(byes, 2);
  console.log('PASS either side can disconnect');

  pc.close(); pc.closeAllConnections(); ph.close(); ph.closeAllConnections(); fs.rmSync(tmp, { recursive: true, force: true });
  console.log('ALL LINK TESTS PASSED');
})().catch((e) => { console.error('FAIL', e); process.exit(1); });
