'use strict';
// পাঠান / নিন: একবারে পাঠানো বা নেওয়া ফাইলগুলোর অগ্রগতি, গতি আর বাকি সময়ের হিসাব
const STALE_MS = 20000;

class Session {
  constructor({ id, dir, peer = '', files = [] }, now = Date.now) {
    this.now = now; this.id = id; this.dir = dir; this.peer = peer;
    this.files = files.map((f) => ({ name: f.name, size: f.size || 0, done: 0, state: 'waiting', path: '' }));
    this.startedAt = now(); this.endedAt = 0; this.touched = this.startedAt; this.samples = [];
  }
  set(i, patch) { Object.assign(this.files[i], patch); this.touched = this.now(); this.endedAt = 0; }
  add(f) { this.files.push({ done: 0, state: 'waiting', path: '', ...f }); this.touched = this.now(); this.endedAt = 0; return this.files.length - 1; }
  cancel() { this.cancelled = true; for (const f of this.files) if (f.state === 'waiting') f.state = 'failed'; }

  view() {
    const now = this.now();
    // প্রেরক মাঝপথে থেমে গেলে বাকিগুলো চিরকাল "অপেক্ষায়" না থাকে
    if (this.dir === 'in' && !this.files.some((f) => f.state === 'running') && now - this.touched > STALE_MS) for (const f of this.files) if (f.state === 'waiting') f.state = 'failed';
    let total = 0, done = 0, ok = 0, failed = 0, open = 0;
    for (const f of this.files) {
      total += f.size; done += f.state === 'done' ? f.size : f.done;
      if (f.state === 'done') ok++; else if (f.state === 'failed') failed++; else open++;
    }
    const finished = !!this.files.length && !open;
    if (finished && !this.endedAt) this.endedAt = now;
    this.samples.push([now, done]);
    while (this.samples.length > 2 && now - this.samples[0][0] > 3000) this.samples.shift();
    const [t0, d0] = this.samples[0];
    const speed = finished || now - t0 < 300 ? 0 : Math.max(0, (done - d0) * 1000 / (now - t0));
    const elapsed = (this.endedAt || now) - this.startedAt;
    return { id: this.id, dir: this.dir, peer: this.peer, files: this.files.map((f) => ({ ...f })), total, done, ok, failed, finished, cancelled: !!this.cancelled,
      percent: total ? Math.min(100, Math.floor(done / total * 100)) : (finished ? 100 : 0), speed, eta: speed > 0 ? Math.ceil((total - done) / speed) : 0,
      elapsed, average: elapsed > 0 ? done * 1000 / elapsed : done };
  }
}

module.exports = { Session };
