// পরীক্ষার জন্য নকল dm API
const item = { id: 'a', filename: 'Very-long-installer-name-Setup-x64-2026.exe', url: 'https://example.com/files/Very-long-installer-name-Setup-x64-2026.exe', size: 1500000000, downloaded: 640000000, speed: 5200000, status: 'downloading', resumable: true, eta: 180, dir: 'C:\\Users\\user\\Downloads\\SmartDM', segments: [], type: 'file', percent: 42.7, conns: 8, createdAt: 5 };
const more = [
  { ...item, id: 'b', filename: 'holiday-photos.zip', status: 'done', percent: 100, scan: 'clean', createdAt: 4, note: 'trip' },
  { ...item, id: 'c', filename: 'movie.mp4', type: 'video', status: 'scheduled', inQueue: true, percent: 0, createdAt: 3 },
  { ...item, id: 'd', filename: 'data.iso', status: 'error', error: 'সার্ভার ত্রুটি: HTTP 500', percent: 10, createdAt: 2 },
  { ...item, id: 'e', filename: 'setup.exe', status: 'waiting', error: 'ইন্টারনেট সংযোগ নেই, নেট ফিরলে নিজে আবার চালু হবে', percent: 5, createdAt: 1 },
];
window.dm = new Proxy({}, { get: (t, k) => {
  if (k === 'list') return async () => [item, ...more];
  if (k === 'settings') return async () => ({ opt: { theme: 'dark', lang: new URLSearchParams(location.search).get('lang') || 'bn', proxy: {} }, defaultDir: item.dir, version: '0.0.0', scheduler: {}, maxActive: 3, maxSegments: 8, speedLimit: 0 });
  if (String(k).startsWith('on')) return () => {};
  if (k === 'extStatus') return async () => ({ seen: false, outdated: true, version: '1.0', bundled: '1.1.9' });
  if (k === 'extPrepare') return async () => ({ path: 'C:\\SmartDM\\extension', chrome: true });
  if (k === 'usage') return async () => ({ today: 5242880, month: 1073741824, cap: 2147483648, capReached: false });
  if (k === 'phone') return async () => ({ enabled: true, running: true, addrs: ['192.168.0.5'], port: 6801, code: 'ABCD1234', pair: 'x', error: '' });
  if (k === 'latest') return async () => '9.9.9';
  if (k === 'resizeSelf' || k === 'fitAdd') return async (h) => { window.__h = h; }; // জানালা যে উচ্চতা চায়, পরীক্ষা সেটাই বসায়
  return async () => null;
} });
