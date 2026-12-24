// পরীক্ষার জন্য নকল dm API
const item = { id: 'a', filename: 'Very-long-installer-name-Setup-x64-2026.exe', url: 'https://example.com/files/Very-long-installer-name-Setup-x64-2026.exe', size: 1500000000, downloaded: 640000000, speed: 5200000, status: 'downloading', resumable: true, eta: 180, dir: 'C:\\Users\\user\\Downloads\\SmartDM', segments: [], type: 'file' };
window.dm = new Proxy({}, { get: (t, k) => {
  if (k === 'list') return async () => [item];
  if (k === 'settings') return async () => ({ opt: { theme: 'dark', lang: 'bn', proxy: {} }, defaultDir: item.dir, version: '0.0.0', scheduler: {}, maxActive: 3, maxSegments: 8, speedLimit: 0 });
  if (String(k).startsWith('on')) return () => {};
  return async () => null;
} });
