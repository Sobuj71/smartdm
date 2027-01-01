// সাইটের সাধারণ কাজ: থিম বদল, মেনু, ডাউনলোড লিংক, APK তথ্য আর ভিজিট গোনা
(function () {
  var root = document.documentElement;
  document.getElementById('themeBtn').onclick = function () {
    var t = root.dataset.theme === 'light' ? 'dark' : 'light';
    root.dataset.theme = t; try { localStorage.setItem('sdm-theme', t); } catch (e) { /* ignore */ }
  };
  var links = document.getElementById('links');
  document.getElementById('menuBtn').onclick = function () { links.classList.toggle('open'); };
  links.addEventListener('click', function (e) { if (e.target.tagName === 'A') links.classList.remove('open'); });

  var S = window.SMARTDM || {};
  document.querySelectorAll('[data-installer]').forEach(function (a) { a.href = S.installer; });
  if (S.chromeStore) {
    var b = document.getElementById('storeBtn'); b.href = S.chromeStore; b.hidden = false;
    document.querySelectorAll('[data-addext]').forEach(function (a) { a.href = S.chromeStore; a.target = '_blank'; a.rel = 'noopener'; });
  }
  if (/Android/i.test(navigator.userAgent)) document.querySelectorAll('a[href="#android"].btn').forEach(function (a) { a.href = S.android; });

  var ab = document.getElementById('apkBtn'); ab.href = S.android; document.getElementById('apk32').href = S.android32;
  fetch(S.android + '?check=1').then(function (r) { return r.json(); }).then(function (j) {
    if (j.ok) { if (j.size) ab.textContent = '📱 Android APK ডাউনলোড (' + Math.round(j.size / 1048576) + ' MB)'; }
    else { ab.textContent = 'Android APK এখন পাওয়া যাচ্ছে না'; ab.removeAttribute('href'); ab.classList.add('off'); document.getElementById('apkInfo').textContent = 'কয়েক মিনিট পরে পাতাটা আবার খুলুন।'; }
  }).catch(function () {});
  // সবশেষ Windows ভার্সনের নম্বর (R2-তে থাকলে)
  fetch(S.installer + '?check=1').then(function (r) { return r.json(); }).then(function (j) {
    if (j.ok && j.version) { var v = document.getElementById('verTag'); v.textContent = 'v' + String(j.version).replace(/^v/, '') + ' • '; v.hidden = false; }
  }).catch(function () {});

  // Mac আর Linux: যেটার ফাইল আছে শুধু সেটার বোতাম দেখানো
  document.querySelectorAll('[data-desktop]').forEach(function (a) {
    fetch(a.getAttribute('href') + '?check=1').then(function (r) { return r.json(); }).then(function (j) {
      if (j.ok) { a.hidden = false; document.getElementById('desktop').hidden = false; }
    }).catch(function () {});
  });

  // ভিজিট গোনা: শুধু একটা খালি সংকেত, কুকি নেই
  try { if (navigator.sendBeacon) navigator.sendBeacon('/api/hit'); else fetch('/api/hit', { method: 'POST', keepalive: true }); } catch (e) { /* ignore */ }
})();
