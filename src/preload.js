const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('dm', {
  list: () => ipcRenderer.invoke('dm:list'),
  add: (o) => ipcRenderer.invoke('dm:add', o),
  probe: (u) => ipcRenderer.invoke('dm:probe', u),
  videoInfo: (u) => ipcRenderer.invoke('dm:videoInfo', u),
  redownload: (id) => ipcRenderer.invoke('dm:redownload', id),
  copy: (t) => ipcRenderer.invoke('dm:copy', t),
  pause: (id) => ipcRenderer.invoke('dm:pause', id),
  resume: (id) => ipcRenderer.invoke('dm:resume', id),
  remove: (id, del) => ipcRenderer.invoke('dm:remove', id, del),
  openFile: (id) => ipcRenderer.invoke('dm:openFile', id),
  openFolder: (id) => ipcRenderer.invoke('dm:openFolder', id),
  settings: () => ipcRenderer.invoke('dm:settings'),
  setSettings: (s) => ipcRenderer.invoke('dm:setSettings', s),
  chooseDir: () => ipcRenderer.invoke('dm:chooseDir'),
  onUpdate: (cb) => ipcRenderer.on('dm:update', (e, v) => cb(v)),
  onRemoved: (cb) => ipcRenderer.on('dm:removed', (e, id) => cb(id)),
});
