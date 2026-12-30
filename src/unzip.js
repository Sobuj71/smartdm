'use strict';
// নামানো ZIP পাশের নতুন ফোল্ডারে খোলা। নিরাপত্তার নিয়ম: ফোল্ডারের বাইরে কিছু লেখা হয় না,
// আগের কোনো ফাইল বদলানো হয় না, ভেতরের কিছু চালানো হয় না।
const fs = require('fs');
const path = require('path');
const { Readable } = require('stream');
const zip = require('./zip');

const MAX_ENTRIES = 20000;
const BAD = 'ZIP ফাইলটা পড়া গেল না';
const UNSAFE = 'ZIP-এর ভেতরে অনিরাপদ পথ আছে, তাই খোলা হয়নি';
const LOCKED = 'পাসওয়ার্ড দেওয়া বা অচেনা ধরনের ZIP, তাই খোলা হয়নি';
const NO_SPACE = 'ডিস্কে জায়গা কম, তাই ZIP খোলা হয়নি';
const TOO_MANY = 'ZIP-এ অনেক বেশি ফাইল, তাই খোলা হয়নি';

const RESERVED = /^(con|prn|aux|nul|com\d|lpt\d)(\.|$)/i;

// একটা নামের টুকরো Windows-এ বানানো যায় এমন করা (':' থাকলে NTFS-এর লুকানো স্ট্রিম হয়ে যেত)
function safePart(p) {
  let s = p.replace(/[<>:"/\\|?*\x00-\x1f]/g, '_').slice(0, 200).replace(/[. ]+$/, '');
  if (!s) s = '_';
  return RESERVED.test(s) ? '_' + s : s;
}

// ZIP-এর ভেতরের নাম থেকে নিরাপদ টুকরোর তালিকা; ফোল্ডারের বাইরে যেতে চাইলে ত্রুটি
function safeParts(name) {
  const n = String(name).replace(/\\/g, '/');
  if (n.startsWith('/') || /^[a-z]:/i.test(n)) throw new Error(UNSAFE);
  const parts = n.split('/').filter((p) => p && p !== '.');
  if (!parts.length || parts.some((p) => /^\.\.[. ]*$/.test(p))) throw new Error(UNSAFE);
  return parts.map(safePart);
}

// UTF-8 চিহ্ন ছাড়া ZIP-এও বাংলা নাম অনেক সময় UTF-8-এই থাকে
function fixName(name) {
  if (/[^\x00-\xff]/.test(name)) return name;
  try { return new TextDecoder('utf-8', { fatal: true }).decode(Buffer.from(name, 'latin1')); } catch (e) { return name; }
}

async function readAt(fh, pos, len) {
  const b = Buffer.alloc(len);
  const { bytesRead } = await fh.read(b, 0, len, pos);
  if (bytesRead !== len) throw new Error(BAD);
  return b;
}

async function readEntries(fh) {
  const total = (await fh.stat()).size;
  if (total < 22) throw new Error(BAD);
  const from = Math.max(0, total - 65557 - 20);
  const tail = await readAt(fh, from, total - from);
  let p = tail.length - 22;
  while (p >= 0 && tail.readUInt32LE(p) !== 0x06054b50) p--;
  if (p < 0) throw new Error(BAD);
  let count = tail.readUInt16LE(p + 10), size = tail.readUInt32LE(p + 12), offset = tail.readUInt32LE(p + 16);
  if (size === 0xffffffff || offset === 0xffffffff || count === 0xffff) {
    if (p < 20 || tail.readUInt32LE(p - 20) !== 0x07064b50) throw new Error(BAD);
    const z = await readAt(fh, Number(tail.readBigUInt64LE(p - 12)), 56);
    if (z.readUInt32LE(0) !== 0x06064b50) throw new Error(BAD);
    count = Number(z.readBigUInt64LE(32)); size = Number(z.readBigUInt64LE(40)); offset = Number(z.readBigUInt64LE(48));
  }
  if (count > MAX_ENTRIES) throw new Error(TOO_MANY);
  if (size > 32 * 1024 * 1024 || offset + size > total) throw new Error(BAD);
  const entries = size ? zip.parseDirectory(await readAt(fh, offset, size)) : [];
  if (entries.length > MAX_ENTRIES) throw new Error(TOO_MANY);
  return { total, entries };
}

// আগে থেকে থাকা নামের ওপর কিছু লেখা হয় না: "নাম (1)"
function freeName(dir, name) {
  const ext = path.extname(name), base = name.slice(0, name.length - ext.length);
  let n = name;
  for (let i = 1; fs.existsSync(path.join(dir, n)); i++) n = `${base} (${i})${ext}`;
  return n;
}

async function rename(from, to) {
  for (let i = 0; ; i++) {
    try { return await fs.promises.rename(from, to); } catch (e) {
      // Windows-এ অ্যান্টিভাইরাস নতুন ফাইল একটু ধরে রাখতে পারে
      if (i >= 10 || !['EPERM', 'EACCES', 'EBUSY'].includes(e.code)) throw e;
      await new Promise((r) => setTimeout(r, 500));
    }
  }
}

// file-এর পাশে নতুন ফোল্ডারে সব খোলে, ফোল্ডারের পথ ফেরত দেয়। না পারলে আধখোলা কিছু রেখে যায় না।
async function extractZip(file, { freeBytes = null, keepFree = 200 * 1024 * 1024 } = {}) {
  const parent = path.dirname(file);
  const fh = await fs.promises.open(file, 'r');
  let tmp = null;
  try {
    const { total, entries } = await readEntries(fh);
    if (!entries.length) throw new Error(BAD);
    if (entries.some((e) => !e.ok)) throw new Error(LOCKED);
    const list = entries.map((e) => ({ e, parts: safeParts(fixName(e.name)) }));
    let free = freeBytes;
    if (free === null) { try { const st = await fs.promises.statfs(parent); free = st.bavail * st.bsize; } catch (e) { free = Infinity; } }
    if (list.reduce((s, x) => s + x.e.usize, 0) > free - keepFree) throw new Error(NO_SPACE);

    tmp = await fs.promises.mkdtemp(path.join(parent, '.sdm-unzip-'));
    for (const { e, parts } of list) {
      const dir = path.join(tmp, ...parts.slice(0, -1));
      await fs.promises.mkdir(dir, { recursive: true });
      const out = path.join(dir, freeName(dir, parts[parts.length - 1]));
      const h = await readAt(fh, e.offset, 30);
      if (h.readUInt32LE(0) !== 0x04034b50) throw new Error(BAD);
      const start = e.offset + 30 + h.readUInt16LE(26) + h.readUInt16LE(28);
      if (start + e.csize > total) throw new Error(BAD);
      const src = e.csize ? fs.createReadStream(file, { start, end: start + e.csize - 1 }) : Readable.from([]);
      await zip.unpack(src, out, e, { flags: 'wx' });
    }
    const name = freeName(parent, safePart(path.basename(file).replace(/\.zip$/i, '')));
    const dest = path.join(parent, name);
    await rename(tmp, dest);
    tmp = null;
    return dest;
  } finally {
    await fh.close();
    if (tmp) await fs.promises.rm(tmp, { recursive: true, force: true }).catch(() => {});
  }
}

module.exports = { extractZip, safeParts };
