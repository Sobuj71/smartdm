const $ = (s) => document.querySelector(s);
chrome.storage.local.get({ capture: true }, (v) => { $('#cap').checked = v.capture; });
$('#cap').onchange = (e) => chrome.storage.local.set({ capture: e.target.checked });
chrome.tabs.query({ active: true, currentWindow: true }, ([tab]) => {
  chrome.runtime.sendMessage({ type: 'status', url: tab.url }, (r) => {
    $('#st').innerHTML = r && r.app ? '<span class="ok">● অ্যাপ চালু আছে</span>' : '<span class="no">● SmartDM অ্যাপ চালু করুন</span>';
    $('#vid').disabled = !(r && r.app);
  });
  $('#vid').onclick = () => chrome.runtime.sendMessage({ type: 'video', url: tab.url }, (r) => { $('#msg').textContent = r && r.ok ? 'পাঠানো হয়েছে ✔' : 'ব্যর্থ: ' + ((r && r.error) || ''); });
});
