(function () {
  function draw(b) {
    document.querySelectorAll('.gpic').forEach(function (el) { el.innerHTML = ExtGuide.mock(b, +el.dataset.step); });
    document.querySelectorAll('.gurl').forEach(function (el) { el.textContent = b === 'edge' ? 'edge://extensions' : 'chrome://extensions'; });
    document.querySelectorAll('.gdev').forEach(function (el) { el.textContent = b === 'edge' ? 'পাতার বাঁ পাশে, একেবারে নিচে Developer mode সুইচটা চালু করুন।' : 'পাতার ডান-উপরে Developer mode সুইচটা চালু করুন।'; });
    document.querySelectorAll('.gtab').forEach(function (t) { t.classList.toggle('on', t.dataset.gb === b); });
  }
  document.querySelectorAll('.gtab').forEach(function (t) { t.onclick = function () { draw(t.dataset.gb); }; });
  if (window.ExtGuide) draw('chrome');
})();
