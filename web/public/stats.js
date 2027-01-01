// হিসাবের পাতা: পাসওয়ার্ড দিয়ে ঢুকে সাইট ভিজিট, ডাউনলোড আর অ্যাপ ব্যবহারের সংখ্যা দেখা
(function () {
  var $ = function (s) { return document.querySelector(s); };
  var root = document.documentElement;
  $('#themeBtn').onclick = function () { var t = root.dataset.theme === 'light' ? 'dark' : 'light'; root.dataset.theme = t; try { localStorage.setItem('sdm-theme', t); } catch (e) { /* ignore */ } };
  var KEY = 'sdm-stats-token', token = '';
  try { token = localStorage.getItem(KEY) || ''; } catch (e) { /* ignore */ }
  var bn = function (n) { return Number(n || 0).toLocaleString('bn-BD'); };
  var esc = function (s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); };

  function showLogin() {
    $('#dash').hidden = true; $('#out').hidden = true; $('#login').hidden = false;
    fetch('/api/stats/status').then(function (r) { return r.json(); }).then(function (j) {
      var locked = !!j.locked;
      $('#lf').hidden = locked;
      $('#lt').textContent = locked ? 'হিসাবের পাতা এখনো বন্ধ' : 'হিসাবের পাতা';
      $('#lh').textContent = locked ? 'সাইটের মালিক Cloudflare-এ STATS_PASSWORD নামে একটা গোপন পাসওয়ার্ড সেট করলে এই পাতা খুলবে।' : 'পাসওয়ার্ড দিন।';
      if (j.error) $('#le').textContent = j.error;
    }).catch(function () { $('#le').textContent = 'সার্ভারে পৌঁছানো গেল না'; });
  }
  $('#lf').onsubmit = function (e) {
    e.preventDefault(); $('#le').textContent = '';
    fetch('/api/stats/login', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ password: $('#pw').value }) })
      .then(function (r) { return r.json(); }).then(function (j) {
        if (!j.token) { $('#le').textContent = j.error || 'ঢোকা গেল না'; return; }
        token = j.token; try { localStorage.setItem(KEY, token); } catch (e2) { /* ignore */ }
        $('#pw').value = ''; load();
      }).catch(function () { $('#le').textContent = 'সার্ভারে পৌঁছানো গেল না'; });
  };
  $('#out').onclick = function () {
    fetch('/api/stats/logout', { method: 'POST', headers: { Authorization: 'Bearer ' + token } }).catch(function () {});
    token = ''; try { localStorage.removeItem(KEY); } catch (e) { /* ignore */ }
    showLogin();
  };
  $('#rf').onclick = function () { load(); };

  function load() {
    if (!token) return showLogin();
    fetch('/api/stats', { headers: { Authorization: 'Bearer ' + token } }).then(function (r) {
      if (r.status === 401) { token = ''; try { localStorage.removeItem(KEY); } catch (e) { /* ignore */ } showLogin(); return null; }
      return r.json();
    }).then(function (d) { if (d) render(d); }).catch(function () { $('#upd').textContent = 'লোড হয়নি, আবার চেষ্টা করুন'; });
  }

  var NAME = { windows: 'Windows', android: 'Android', mac: 'Mac', linux: 'Linux' };
  function render(d) {
    $('#login').hidden = true; $('#dash').hidden = false; $('#out').hidden = false;
    $('#upd').textContent = 'আজ ' + d.today + ' (বাংলাদেশ সময়), ' + new Date().toLocaleTimeString('bn-BD', { hour: 'numeric', minute: '2-digit' }) + '-এ দেখা';
    var T = d.totals, A = d.active;
    var dl = function (k) { return ['windows', 'android', 'android32', 'extension', 'mac', 'linux'].reduce(function (a, x) { return a + T['dl:' + x][k]; }, 0); };
    var kp = [
      ['k1', 'আজকের ভিজিটর', T.uv.today, 'গতকাল ' + bn(T.uv.yesterday) + ' • ৩০ দিনে ' + bn(T.uv.d30)],
      ['k1', 'পাতা দেখা (আজ)', T.pv.today, 'মোট ' + bn(T.pv.all)],
      ['k2', 'ডাউনলোড (আজ)', dl('today'), '৩০ দিনে ' + bn(dl('d30')) + ' • মোট ' + bn(dl('all'))],
      ['k3', 'আজ চালু অ্যাপ', A.windows.today + A.android.today + A.mac.today + A.linux.today, 'Windows ' + bn(A.windows.today) + ' • Android ' + bn(A.android.today) + ' • Mac ' + bn(A.mac.today) + ' • Linux ' + bn(A.linux.today)],
      ['k3', '৩০ দিনে চালু অ্যাপ', A.windows.d30 + A.android.d30 + A.mac.d30 + A.linux.d30, 'মোট ইনস্টল ' + bn(A.windows.all + A.android.all + A.mac.all + A.linux.all)],
    ];
    $('#kpis').innerHTML = kp.map(function (k) { return '<div class="kpi ' + k[0] + '"><div class="k">' + k[1] + '</div><div class="v">' + bn(k[2]) + '</div><div class="s">' + k[3] + '</div></div>'; }).join('');

    var rows = [
      ['ভিজিটর (দিনে একজন একবার)', T.uv], ['পাতা দেখা', T.pv],
      ['Windows ইনস্টলার নামানো', T['dl:windows']], ['Android APK নামানো', T['dl:android']], ['Android ৩২-বিট APK নামানো', T['dl:android32']], ['এক্সটেনশন ZIP নামানো', T['dl:extension']], ['Mac ইনস্টলার নামানো', T['dl:mac']], ['Linux ইনস্টলার নামানো', T['dl:linux']],
      ['নতুন Windows ইনস্টল (প্রথম সংকেত)', T['new:windows']], ['নতুন Android ইনস্টল (প্রথম সংকেত)', T['new:android']], ['নতুন Mac ইনস্টল (প্রথম সংকেত)', T['new:mac']], ['নতুন Linux ইনস্টল (প্রথম সংকেত)', T['new:linux']],
    ];
    var h = '<tr><th></th><th>আজ</th><th>গতকাল</th><th>৭ দিন</th><th>৩০ দিন</th><th>মোট</th></tr>';
    h += rows.map(function (r) { var x = r[1]; return '<tr><td>' + r[0] + '</td><td>' + bn(x.today) + '</td><td>' + bn(x.yesterday) + '</td><td>' + bn(x.d7) + '</td><td>' + bn(x.d30) + '</td><td>' + bn(x.all) + '</td></tr>'; }).join('');
    ['windows', 'android', 'mac', 'linux'].forEach(function (p) { var x = A[p]; h += '<tr><td>চালু ' + NAME[p] + ' অ্যাপ</td><td>' + bn(x.today) + '</td><td>–</td><td>' + bn(x.d7) + '</td><td>' + bn(x.d30) + '</td><td>' + bn(x.all) + '</td></tr>'; });
    $('#tbl').innerHTML = h;

    // ৩০ দিনের চার্ট
    var W = 900, H = 220, P = 28, n = d.days.length, bw = (W - P * 2) / n;
    var val = function (day, ks) { var s = d.series[day] || {}; return ks.reduce(function (a, k) { return a + (s[k] || 0); }, 0); };
    var vs = d.days.map(function (day) { return [val(day, ['uv']), val(day, ['dl:windows', 'dl:android', 'dl:android32', 'dl:extension', 'dl:mac', 'dl:linux']), val(day, ['act:windows', 'act:android', 'act:mac', 'act:linux'])]; });
    var max = Math.max(4, Math.max.apply(null, vs.map(function (v) { return Math.max(v[0], v[1], v[2]); })));
    var y = function (v) { return H - P - (v / max) * (H - P * 2); };
    var svg = '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="গত ৩০ দিনের হিসাব">';
    [0, .5, 1].forEach(function (f) { var v = Math.round(max * f), yy = y(v); svg += '<line x1="' + P + '" x2="' + (W - P) + '" y1="' + yy + '" y2="' + yy + '" stroke="currentColor" opacity=".12"/><text x="4" y="' + (yy + 3) + '">' + bn(v) + '</text>'; });
    var cols = ['#22d3ee', '#3ddc84', '#fbbf24'];
    vs.forEach(function (v, i) {
      var x0 = P + i * bw, w = bw / 3.6;
      v.forEach(function (val2, j) { if (!val2) return; svg += '<rect x="' + (x0 + 2 + j * w).toFixed(1) + '" y="' + y(val2).toFixed(1) + '" width="' + (w - 1).toFixed(1) + '" height="' + (H - P - y(val2)).toFixed(1) + '" rx="1.5" fill="' + cols[j] + '"><title>' + d.days[i] + ': ' + bn(val2) + '</title></rect>'; });
      if (i % 5 === 0 || i === n - 1) svg += '<text x="' + (x0 + 2) + '" y="' + (H - 8) + '">' + d.days[i].slice(5) + '</text>';
    });
    $('#chart').innerHTML = svg + '</svg>';
    $('#cty').innerHTML = d.countries.length ? d.countries.map(function (c) { return '<div><span>' + esc(c.c) + '</span><b>' + bn(c.n) + '</b></div>'; }).join('') : '<div class="muted">এখনো কিছু নেই</div>';
    showVersions(d.versions);
  }
  // কে সর্বশেষ ভার্সনে আর কে পুরনোতে: সর্বশেষ ভার্সন সাইটের ডাউনলোড ফাইল (R2) থেকে
  var latestV = null;
  function newer(a, b) { var x = String(a).split('.'), y = String(b).split('.'); for (var k = 0; k < 3; k++) { var m = +x[k] || 0, n = +y[k] || 0; if (m !== n) return m > n; } return false; }
  function getLatest() {
    if (latestV) return Promise.resolve(latestV);
    function one(u) { return fetch(u + '?check', { cache: 'no-store' }).then(function (r) { return r.json(); }).then(function (j) { return (j && j.ok && j.version) || ''; }).catch(function () { return ''; }); }
    return Promise.all([one('/api/windows'), one('/api/android'), one('/api/mac'), one('/api/linux')]).then(function (a) { latestV = { windows: a[0], android: a[1], mac: a[2], linux: a[3] }; return latestV; });
  }
  function showVersions(vs) {
    if (!vs.length) { $('#ver').innerHTML = '<div class="muted">এখনো কোনো অ্যাপ সংকেত পাঠায়নি</div>'; return; }
    getLatest().then(function (L) {
      var sum = { windows: [0, 0], android: [0, 0], mac: [0, 0], linux: [0, 0] };
      var rows = vs.map(function (v) {
        var p = NAME[v.p] ? v.p : 'android', top = L[p], old = top && v.v && newer(top, v.v);
        if (top) sum[p][old ? 1 : 0] += v.n;
        var tag = !top ? '' : old ? ' <small class="old">পুরনো</small>' : ' <small class="new">সর্বশেষ</small>';
        return '<div><span>' + NAME[p] + ' ' + esc(v.v || '?') + tag + '</span><b>' + bn(v.n) + '</b></div>';
      });
      var head = ['windows', 'android', 'mac', 'linux'].filter(function (p) { return L[p] && (sum[p][0] + sum[p][1]); }).map(function (p) {
        return '<div class="muted">' + NAME[p] + ': সর্বশেষ ' + esc(L[p]) + '-এ ' + bn(sum[p][0]) + 'টি, পুরনোতে ' + bn(sum[p][1]) + 'টি</div>';
      });
      $('#ver').innerHTML = head.join('') + rows.join('');
    });
  }
  load();
})();
