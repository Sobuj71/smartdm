'use strict';
// দূরের ZIP পুরোটা না নামিয়ে ভেতরের বাছাই করা ফাইল নামানো: শুধু ZIP-এর শেষের তালিকা আর ওই ফাইলের অংশটুকু Range দিয়ে আনা হয়।
const fs = require('fs');
const zlib = require('zlib');
const { Transform } = require('stream');
const { pipeline } = require('stream/promises');

const MAX_DIR = 32 * 1024 * 1024; // তালিকা এর চেয়ে বড় হলে পড়া হবে না
const NO_RANGE = 'সার্ভার অংশ করে নামাতে দেয় না, তাই ভেতরের ফাইল আলাদা করে নামানো যাবে না';
const BAD = 'ZIP ফাইলটা পড়া গেল না';

// url থেকে [start, end] অংশটুকু মেমরিতে
async function readRange(open, url, headers, start, end) {
  const res = await open(url, { headers: { ...headers, Range: `bytes=${start}-${end}` } });
  if (res.statusCode !== 206) { res.destroy(); throw new Error(res.statusCode >= 400 ? `সার্ভার ত্রুটি: HTTP ${res.statusCode}` : NO_RANGE); }
  const m = /bytes (\d+)-\d+\/(\d+)/.exec(res.headers['content-range'] || '');
  const want = end - start + 1;
  const buf = await new Promise((resolve, reject) => {
    const parts = []; let n = 0;
    res.on('data', (d) => { parts.push(d); n += d.length; if (n > want) res.destroy(new Error(BAD)); });
    res.on('end', () => resolve(Buffer.concat(parts)));
    res.on('error', reject);
    res.on('aborted', () => reject(new Error('সংযোগ কেটে গেছে')));
  });
  return { buf, total: m ? +m[2] : 0, finalUrl: res.finalUrl };
}

const u64 = (b, o) => Number(b.readBigUInt64LE(o));

function parseDirectory(dir) {
  const out = [];
  let p = 0;
  while (p + 46 <= dir.length && dir.readUInt32LE(p) === 0x02014b50) {
    const flags = dir.readUInt16LE(p + 8), method = dir.readUInt16LE(p + 10), crc = dir.readUInt32LE(p + 16);
    let csize = dir.readUInt32LE(p + 20), usize = dir.readUInt32LE(p + 24), offset = dir.readUInt32LE(p + 42);
    const nlen = dir.readUInt16LE(p + 28), elen = dir.readUInt16LE(p + 30), clen = dir.readUInt16LE(p + 32);
    const raw = dir.subarray(p + 46, p + 46 + nlen);
    const name = raw.toString(flags & 0x800 ? 'utf8' : 'latin1');
    // ZIP64: ৪ GB-র বড় মানগুলো বাড়তি ঘরে থাকে
    let e = p + 46 + nlen; const eEnd = e + elen;
    while (e + 4 <= eEnd) {
      const id = dir.readUInt16LE(e), len = dir.readUInt16LE(e + 2);
      if (id === 1) {
        let q = e + 4;
        if (usize === 0xffffffff) { usize = u64(dir, q); q += 8; }
        if (csize === 0xffffffff) { csize = u64(dir, q); q += 8; }
        if (offset === 0xffffffff) { offset = u64(dir, q); q += 8; }
      }
      e += 4 + len;
    }
    if (!name.endsWith('/')) out.push({ name, method, crc, csize, usize, offset, ok: !(flags & 1) && (method === 0 || method === 8) });
    p += 46 + nlen + elen + clen;
  }
  return out;
}

async function listZip(open, url, headers = {}) {
  const head = await readRange(open, url, headers, 0, 0);
  const total = head.total;
  if (!(total >= 22)) throw new Error(BAD);
  const from = Math.max(0, total - 65557 - 20);
  const tail = (await readRange(open, url, headers, from, total - 1)).buf;
  let p = tail.length - 22;
  while (p >= 0 && tail.readUInt32LE(p) !== 0x06054b50) p--;
  if (p < 0) throw new Error(BAD);
  let size = tail.readUInt32LE(p + 12), offset = tail.readUInt32LE(p + 16);
  if (size === 0xffffffff || offset === 0xffffffff || tail.readUInt16LE(p + 10) === 0xffff) {
    if (p < 20 || tail.readUInt32LE(p - 20) !== 0x07064b50) throw new Error(BAD);
    const at = u64(tail, p - 20 + 8);
    const z = (await readRange(open, url, headers, at, at + 55)).buf;
    if (z.readUInt32LE(0) !== 0x06064b50) throw new Error(BAD);
    size = u64(z, 40); offset = u64(z, 48);
  }
  if (size > MAX_DIR || offset + size > total) throw new Error(BAD);
  if (!size) return { total, entries: [] };
  const dir = (await readRange(open, url, headers, offset, offset + size - 1)).buf;
  return { total, entries: parseDirectory(dir) };
}

// ফাইলের আসল ডেটা কোথা থেকে শুরু (লোকাল হেডারের পরে)
async function dataStart(open, url, headers, offset) {
  const h = (await readRange(open, url, headers, offset, offset + 29)).buf;
  if (h.length < 30 || h.readUInt32LE(0) !== 0x04034b50) throw new Error(BAD);
  return offset + 30 + h.readUInt16LE(26) + h.readUInt16LE(28);
}

let CRC_TABLE = null;
function crc32(buf, crc = 0) {
  if (zlib.crc32) return zlib.crc32(buf, crc);
  if (!CRC_TABLE) CRC_TABLE = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
  let c = ~crc;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 255] ^ (c >>> 8);
  return ~c >>> 0;
}

// নামানো সংকুচিত অংশ থেকে আসল ফাইল বানানো, সাইজ আর CRC মিলিয়ে
async function unpack(packed, out, { method, crc, usize }, outOpts) {
  let sum = 0, n = 0;
  const check = new Transform({ transform(c, _e, cb) { n += c.length; if (n > usize) return cb(new Error(BAD)); sum = crc32(c, sum); cb(null, c); } });
  const steps = [typeof packed === 'string' ? fs.createReadStream(packed) : packed];
  if (method === 8) steps.push(zlib.createInflateRaw());
  steps.push(check, fs.createWriteStream(out, outOpts));
  await pipeline(steps);
  if (n !== usize || sum !== crc) throw new Error('ফাইল যাচাই ব্যর্থ: ZIP-এর হিসাবের সাথে মেলে না');
}

module.exports = { listZip, dataStart, unpack, crc32, parseDirectory };
