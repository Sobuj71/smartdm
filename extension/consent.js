// প্রথমবার বসানোর পর দেখানো অনুমতির পাতা (Chrome Web Store-এর কপি)
const done = document.getElementById('done');
const show = (t) => { done.textContent = t; done.style.display = 'block'; };
chrome.storage.local.get({ consent: false }, (v) => { if (v.consent) show('আপনি আগেই অনুমতি দিয়েছেন। এই পাতা বন্ধ করতে পারেন।'); });
document.getElementById('yes').onclick = () => chrome.storage.local.set({ consent: true, capture: true }, () => { show('ধন্যবাদ! এখন থেকে ডাউনলোড SmartDM অ্যাপে যাবে। এই পাতা বন্ধ করতে পারেন।'); setTimeout(() => window.close(), 2500); });
document.getElementById('no').onclick = () => chrome.storage.local.set({ consent: false }, () => show('ঠিক আছে, এক্সটেনশন কিছুই পাঠাবে না। মত বদলালে এক্সটেনশনের বোতাম থেকে আবার এই পাতা খুলতে পারেন, অথবা এক্সটেনশন সরিয়ে দিতে পারেন।'));
