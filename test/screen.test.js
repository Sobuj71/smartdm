'use strict';
// অন্য যন্ত্রের নির্দেশ PowerShell-এ যাওয়ার আগে শুধু সংখ্যা আর base64 হয়; বাইরের লেখা কমান্ড হতে পারে না
const assert = require('assert');
const Module = require('module');
const load = Module._load;
Module._load = (id, ...a) => (id === 'electron' ? {} : load(id, ...a));
const { lines } = require('../src/access-screen');
assert.deepStrictEqual(lines({ t: 'tap', x: '5000', y: '2500' }), ['m 5000 2500', 'b 2 0', 'b 4 0']);
assert.deepStrictEqual(lines({ t: 'move', x: '99999', y: '-5' }), ['m 10000 0']);
assert.deepStrictEqual(lines({ t: 'key', k: 'c', ctrl: '1' }), ['k 17 0', 'k 67 0', 'k 67 2', 'k 17 2']);
assert.deepStrictEqual(lines({ t: 'key', k: '; calc' }), []);
const evil = "\"; Remove-Item C:\\\n k 91 0";
const out = lines({ t: 'text', s: evil });
assert(out.length === 1 && /^t [A-Za-z0-9+/=]+$/.test(out[0]) && Buffer.from(out[0].slice(2), 'base64').toString() === evil);
assert.deepStrictEqual(lines({ t: 'nope' }), []);
console.log('PASS screen input commands are numbers and base64 only');
