'use strict';
// টাস্কবারের আইকনে অগ্রগতি: চলতে থাকা ডাউনলোডগুলো মিলিয়ে কত হলো
// ফেরত: { value, mode, count }; value < 0 মানে দাগ সরিয়ে দাও, value > 1 মানে সাইজ অজানা (চলন্ত দাগ)
function progressOf(list) {
  const run = list.filter((i) => i.status === 'downloading');
  if (!run.length) return { value: -1, mode: 'none', count: 0 };
  let size = 0, done = 0, pct = 0, known = 0;
  for (const i of run) {
    if (i.size > 0) { size += i.size; done += Math.min(i.size, i.size * (i.percent || 0) / 100); }
    else if (i.percent > 0) { pct += Math.min(100, i.percent); known++; }
  }
  if (size > 0) return { value: Math.min(1, done / size), mode: 'normal', count: run.length };
  if (known) return { value: pct / known / 100, mode: 'normal', count: run.length };
  return { value: 2, mode: 'indeterminate', count: run.length };
}
module.exports = { progressOf };
