'use strict';
// শেয়ারের আগের দেওয়া-নেওয়া আর মেসেজ: এই কম্পিউটারেই থাকে, যন্ত্রের নাম ধরে আলাদা করা যায়
const fs = require('fs');
const MAX = 500;

function createHistory(file) {
  let list = [];
  try { const j = JSON.parse(fs.readFileSync(file, 'utf8')); if (Array.isArray(j)) list = j.slice(-MAX); } catch (e) { /* প্রথমবার */ }
  let timer = null;
  const save = () => {
    clearTimeout(timer); timer = null;
    try { fs.writeFileSync(file + '.tmp', JSON.stringify(list)); fs.renameSync(file + '.tmp', file); } catch (e) { /* পরেরবার */ }
  };
  return {
    add(e) {
      list.push({ time: Date.now(), ...e }); if (list.length > MAX) list = list.slice(-MAX);
      if (!timer) { timer = setTimeout(save, 500); if (timer.unref) timer.unref(); }
    },
    list: () => list.slice(),
    clear() { list = []; save(); },
    flush: save,
  };
}

module.exports = { createHistory };
