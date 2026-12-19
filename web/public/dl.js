// ব্রাউজারে মাল্টি-সেগমেন্ট ডাউনলোডার (pause/resume সহ). Node-এ টেস্টযোগ্য।
(function (root) {
  class SegDownload {
    constructor({ url, name, size, segments = 8, writable, fetchFn, base = '', onProgress }) {
      this.url = url; this.name = name; this.size = size; this.writable = writable; this.onProgress = onProgress || (() => {});
      this.fetchFn = fetchFn || ((...a) => fetch(...a)); this.base = base; this.status = 'ready'; this.error = null;
      const n = Math.max(1, Math.min(segments, Math.floor(size / (1024 * 1024)) || 1));
      const part = Math.floor(size / n);
      this.segs = Array.from({ length: n }, (_, i) => ({ start: i * part, end: i === n - 1 ? size - 1 : (i + 1) * part - 1, done: 0 }));
      this.ctls = new Set(); this.bytesTick = 0; this.speed = 0; this._t = null;
    }
    get downloaded() { return this.segs.reduce((s, g) => s + g.done, 0); }
    get percent() { return this.size ? Math.min(100, (this.downloaded / this.size) * 100) : 0; }
    get eta() { return this.speed > 0 ? (this.size - this.downloaded) / this.speed : 0; }
    _emit() { this.onProgress(this); }
    async start() {
      if (this.status === 'running') return;
      this.status = 'running'; this.error = null; this._aborted = false;
      this._t = setInterval(() => { this.speed = this.bytesTick * 2; this.bytesTick = 0; this._emit(); }, 500);
      const results = await Promise.allSettled(this.segs.map((s) => this._seg(s)));
      clearInterval(this._t); this.speed = 0;
      if (this._aborted) { this.status = 'paused'; this._emit(); return; }
      const bad = results.find((r) => r.status === 'rejected');
      if (bad) { this.status = 'error'; this.error = bad.reason.message; this._emit(); return; }
      try { await this.writable.close(); this.status = 'done'; } catch (e) { this.status = 'error'; this.error = e.message; }
      this._emit();
    }
    pause() { if (this.status !== 'running') return; this._aborted = true; for (const c of this.ctls) c.abort(); }
    async cancel() { this._aborted = true; for (const c of this.ctls) c.abort(); clearInterval(this._t); try { await this.writable.abort(); } catch (e) { /* ignore */ } this.status = 'cancelled'; this._emit(); }
    async _seg(s) {
      const total = s.end - s.start + 1; let fails = 0;
      while (!this._aborted && s.done < total) {
        const ctl = new AbortController(); this.ctls.add(ctl);
        try {
          const res = await this.fetchFn(`${this.base}/api/dl?url=${encodeURIComponent(this.url)}`, { headers: { Range: `bytes=${s.start + s.done}-${s.end}` }, signal: ctl.signal });
          if (res.status !== 206) throw new Error('সার্ভার resume সাপোর্ট করছে না (HTTP ' + res.status + ')');
          const reader = res.body.getReader();
          for (;;) {
            const { done, value } = await reader.read(); if (done) break;
            const room = total - s.done; const chunk = value.length > room ? value.subarray(0, room) : value;
            await this.writable.write({ type: 'write', position: s.start + s.done, data: chunk });
            s.done += chunk.length; this.bytesTick += chunk.length; fails = 0;
            if (s.done >= total) { ctl.abort(); break; }
          }
        } catch (e) {
          if (this._aborted || s.done >= total) break;
          if (++fails > 6) throw new Error('ডাউনলোড ব্যর্থ: ' + e.message);
          await new Promise((r) => setTimeout(r, 800 * fails));
        } finally { this.ctls.delete(ctl); }
      }
    }
  }
  if (typeof module !== 'undefined' && module.exports) module.exports = { SegDownload }; else root.SegDownload = SegDownload;
})(typeof self !== 'undefined' ? self : globalThis);
