// SmartDM Web: ডাউনলোড প্রক্সি (Range সাপোর্টসহ) + স্ট্যাটিক সাইট + ভিজিটর/ব্যবহারের হিসাব
import { Stats } from './stats.js';
import { FILES, APK, RELEASE_BASE, json, later, countable, statsStub, statsApi, fromR2, android, crossSite, parseTarget, probe, proxy, DL_KIND } from './core.js';
import { call } from './stats.js';
export { Stats };

export default {
  async fetch(req, env, ctx) {
    const u = new URL(req.url);
    if (u.pathname === '/api/hit' || u.pathname === '/api/ping' || u.pathname === '/api/stats' || u.pathname.startsWith('/api/stats/')) {
      try { return await statsApi(req, env, ctx, u); } catch (e) { return json({ error: 'হিসাবে সমস্যা' }, 500); }
    }
    if (u.pathname === '/api/extension') {
      if (countable(req, u)) { const st = statsStub(env); if (st) later(ctx, call(st, 'download', 'extension')); }
      const a = new URL('/downloads/SmartDM-Chrome-Extension.zip', u);
      const r = env && env.ASSETS ? await env.ASSETS.fetch(new Request(a, req)) : new Response('Not found', { status: 404 });
      const h = new Headers(r.headers); h.set('Content-Disposition', 'attachment; filename="SmartDM-Chrome-Extension.zip"');
      return new Response(r.body, { status: r.status, headers: h });
    }
    if (FILES[u.pathname]) {
      if (!['GET', 'HEAD'].includes(req.method)) return json({ error: 'method' }, 405);
      if (countable(req, u)) { const st = statsStub(env); if (st) later(ctx, call(st, 'download', DL_KIND[u.pathname])); }
      try { const r = await fromR2(req, env, FILES[u.pathname], u); if (r) return r; } catch (e) { /* R2-তে সমস্যা হলে GitHub থেকে */ }
      if (APK[u.pathname]) { try { return await android(req, u); } catch (e) { return json({ error: 'সংযোগ ব্যর্থ: ' + (e.message || e) }, 502); } }
      if (u.searchParams.has('check')) return json({ ok: false, size: 0, from: 'github' });
      return new Response(null, { status: 302, headers: { Location: RELEASE_BASE + FILES[u.pathname].file, 'Cache-Control': 'no-store' } });
    }
    if (u.pathname === '/api/probe' || u.pathname === '/api/dl') {
      if (!['GET', 'HEAD'].includes(req.method)) return json({ error: 'method' }, 405);
      if (crossSite(req)) return json({ error: 'অন্য সাইট থেকে ব্যবহার করা যাবে না' }, 403);
      const target = parseTarget(u.searchParams.get('url') || '');
      if (!target) return json({ error: 'লিংক সঠিক নয় বা অনুমতি নেই' }, 400);
      try {
        if (u.pathname === '/api/probe') { const r = await probe(target); return r.error ? json(r, 502) : json(r); }
        return await proxy(req, target, u.searchParams.get('name') || '');
      } catch (e) { return json({ error: 'সংযোগ ব্যর্থ: ' + (e.message || e) }, 502); }
    }
    if (u.pathname === '/api/health') return json({ ok: true, app: 'SmartDM Web' });
    return env && env.ASSETS ? env.ASSETS.fetch(req) : new Response('Not found', { status: 404 });
  },
};
