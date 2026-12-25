'use strict';
// ফাইল যাচাই: MD5 / SHA-1 / SHA-256 / SHA-512 মিলিয়ে দেখা
const fs = require('fs');
const crypto = require('crypto');

const BY_LEN = { 32: 'md5', 40: 'sha1', 64: 'sha256', 128: 'sha512' };

// "SHA256: AB12..." বা "ab12...  file.zip" যেভাবেই পেস্ট করা হোক, আসল হ্যাশটুকু বের করা
function cleanHash(s) {
  const m = String(s || '').replace(/^\s*(md5|sha-?1|sha-?256|sha-?512)\s*[:=]\s*/i, '').trim().split(/\s+/)[0].toLowerCase();
  return /^[0-9a-f]+$/.test(m) && BY_LEN[m.length] ? m : '';
}
const algoOf = (hex) => BY_LEN[String(hex || '').length] || '';

function hashFile(file, algo = 'sha256') {
  return new Promise((resolve, reject) => {
    if (!Object.values(BY_LEN).includes(algo)) return reject(new Error('অচেনা হ্যাশ ধরন'));
    const h = crypto.createHash(algo);
    fs.createReadStream(file).on('error', reject).on('data', (d) => h.update(d)).on('end', () => resolve(h.digest('hex')));
  });
}

module.exports = { cleanHash, algoOf, hashFile };
