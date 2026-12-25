// পপআপের ছবি তোলার পরীক্ষার জন্য নকল dm
const { contextBridge, ipcRenderer } = require('electron');
let cb = null;
ipcRenderer.on('push', (e, v) => cb && cb(v));
const no = async () => {};
const names = ['pause', 'resume', 'remove', 'openFile', 'openFolder', 'copy', 'itemLimit', 'setAfterAll', 'onRemoved', 'onTheme', 'onLang'];
const dm = Object.fromEntries(names.map((n) => [n, no]));
contextBridge.exposeInMainWorld('dm', {
  ...dm,
  list: async () => [],
  settings: async () => ({ opt: { theme: 'dark', lang: 'bn' } }),
  getAfterAll: async () => 'none',
  onUpdate: (f) => { cb = f; },
  resizeSelf: (h) => ipcRenderer.invoke('h', h),
});
