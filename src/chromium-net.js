'use strict';
// অ্যাপের ভেতরের Chromium নেটওয়ার্ক দিয়ে একটা অনুরোধ (Electron-এর net)। engine.js-এর open()-এর বিকল্প পথ:
// কিছু সাইট (Cloudflare-এর মতো সুরক্ষা) Node-এর সংযোগ চিনে আটকে দেয়, কিন্তু Chromium-এর সংযোগ ব্রাউজারের মতো দেখায়।
// উত্তরটা Node-এর IncomingMessage-এর মতো: statusCode, headers (ছোট হাতের নাম), ডেটা স্ট্রিম, destroy() দিলে অনুরোধ বন্ধ।
// রিডাইরেক্ট নিজে মানে না, শুধু location জানায়; open() নিজেই পরের ধাপে যায় (তাতে অন্য সাইটে কুকি যায় না)।
const { PassThrough } = require('stream');

const SKIP = /^(host|connection|content-length|keep-alive|transfer-encoding|upgrade|proxy-connection)$/i;

function makeChromiumOpener(net, { session = null, timeout = 30000 } = {}) {
  const one = (url, method, headers) =>
    new Promise((resolve, reject) => {
      let settled = false, req;
      const done = (fn, v) => { if (settled) return; settled = true; clearTimeout(timer); fn(v); };
      // referrerPolicy: ব্রাউজার যে রেফারার পাঠিয়েছিল, সেটাই যাক (Chromium নইলে কিছু রেফারার "অবৈধ" বলে অনুরোধ বাতিল করে)
      const opt = { url, method, redirect: 'manual', useSessionCookies: false, cache: 'no-store', referrerPolicy: 'unsafe-url' };
      if (session) opt.session = session;
      try { req = net.request(opt); } catch (e) { return reject(e); }
      for (const [k, v] of Object.entries(headers || {})) {
        if (SKIP.test(k) || v == null) continue;
        try { req.setHeader(k, String(v)); } catch (e) { /* Chromium কিছু হেডার নিজে বসায় */ }
      }
      // ফাইল যেমন আছে তেমন (সংকোচন নয়), নইলে Range আর সাইজ মেলে না
      try { req.setHeader('Accept-Encoding', 'identity'); } catch (e) { /* ignore */ }
      const timer = setTimeout(() => { try { req.abort(); } catch (e) { /* ignore */ } done(reject, new Error('সংযোগের সময় শেষ')); }, timeout);
      req.on('redirect', (status, m, redirectUrl) => {
        const r = new PassThrough(); r.statusCode = status; r.headers = { location: redirectUrl }; r.end();
        done(resolve, r);
        try { req.abort(); } catch (e) { /* ignore */ }
      });
      req.on('response', (res) => {
        const out = new PassThrough();
        out.statusCode = res.statusCode;
        const h = {};
        for (const [k, v] of Object.entries(res.headers || {})) h[k.toLowerCase()] = Array.isArray(v) && k.toLowerCase() !== 'set-cookie' ? v.join(', ') : v;
        out.headers = h;
        const destroy = out.destroy.bind(out);
        out.destroy = (e) => { try { req.abort(); } catch (x) { /* ignore */ } return destroy(e); };
        res.on('error', (e) => out.destroy(e));
        res.on('aborted', () => out.destroy());
        res.pipe(out);
        done(resolve, out);
      });
      req.on('error', (e) => done(reject, e));
      req.on('abort', () => done(reject, new Error('অনুরোধ বাতিল')));
      req.end();
    });
  return async function chromiumOpen(url, { method = 'GET', headers = {} } = {}) {
    try { return await one(url, method, headers); } catch (e) {
      // রেফারার নিয়ে Chromium আপত্তি করলে রেফারার ছাড়া আরেকবার
      const k = Object.keys(headers || {}).find((x) => x.toLowerCase() === 'referer');
      if (!k || /সময় শেষ/.test(e.message)) throw e;
      const h = { ...headers }; delete h[k];
      return one(url, method, h);
    }
  };
}

module.exports = { makeChromiumOpener };
