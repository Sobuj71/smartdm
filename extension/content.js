// ভিডিও পেজে ভাসমান "SmartDM দিয়ে নামান" বাটন
(function () {
  if (window.top !== window) return;
  const SITES = /(youtube\.com\/watch|youtu\.be\/|youtube\.com\/shorts|facebook\.com\/.*(videos|watch|reel)|fb\.watch|vimeo\.com\/\d|dailymotion\.com\/video|tiktok\.com\/.*video|instagram\.com\/(reel|p)\/|x\.com\/.*status|twitter\.com\/.*status)/i;
  let btn = null;
  function ensure() {
    const has = SITES.test(location.href) || document.querySelector('video');
    if (!has) { if (btn) btn.style.display = 'none'; return; }
    if (!btn) {
      btn = document.createElement('button');
      btn.textContent = '⬇ SmartDM দিয়ে নামান';
      btn.style.cssText = 'position:fixed;right:16px;bottom:90px;z-index:2147483647;padding:10px 14px;border:0;border-radius:24px;background:#1a56db;color:#fff;font:600 14px "Segoe UI","Nirmala UI",sans-serif;cursor:pointer;box-shadow:0 4px 14px #0005';
      btn.onclick = () => {
        const v = document.querySelector('video');
        const direct = v && v.currentSrc && /^https?:/.test(v.currentSrc) && !/^blob:/.test(v.currentSrc) && !SITES.test(location.href);
        chrome.runtime.sendMessage({ type: 'video', url: direct ? v.currentSrc : location.href, referrer: location.href }, (r) => {
          btn.textContent = r && r.ok ? '✔ পাঠানো হয়েছে' : '! SmartDM অ্যাপ চালু করুন';
          setTimeout(() => (btn.textContent = '⬇ SmartDM দিয়ে নামান'), 2500);
        });
      };
      document.documentElement.appendChild(btn);
    }
    btn.style.display = 'block';
  }
  ensure();
  setInterval(ensure, 2000);
})();
