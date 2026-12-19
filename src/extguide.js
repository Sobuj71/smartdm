/* SmartDM — ব্রাউজারে এক্সটেনশন বসানোর ধাপের ছবি (SVG)। অ্যাপ আর ওয়েবসাইট দুই জায়গায় একই ফাইল। */
(function () {
  const GOLD = '#f5b800';
  const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
  function ring(x, y, w, h, r) {
    return `<rect x="${x - 4}" y="${y - 4}" width="${w + 8}" height="${h + 8}" rx="${(r || 6) + 4}" fill="none" stroke="${GOLD}" stroke-width="3">
      <animate attributeName="stroke-opacity" values="1;.25;1" dur="1.4s" repeatCount="indefinite"/></rect>
      <rect x="${x - 4}" y="${y - 4}" width="${w + 8}" height="${h + 8}" rx="${(r || 6) + 4}" fill="none" stroke="${GOLD}" stroke-width="2" opacity=".5">
      <animate attributeName="stroke-width" values="2;9;2" dur="1.4s" repeatCount="indefinite"/><animate attributeName="opacity" values=".5;0;.5" dur="1.4s" repeatCount="indefinite"/></rect>`;
  }
  function toggle(x, y, on) {
    return `<rect x="${x}" y="${y}" width="26" height="14" rx="7" fill="${on ? '#1a73e8' : '#bdc1c6'}"/><circle cx="${on ? x + 19 : x + 7}" cy="${y + 7}" r="5.5" fill="#fff"/>`;
  }
  function btn(x, y, w, label, hot) {
    return `<rect x="${x}" y="${y}" width="${w}" height="20" rx="10" fill="#fff" stroke="${hot ? '#1a73e8' : '#dadce0'}"/><text x="${x + w / 2}" y="${y + 13.5}" font-size="8.5" text-anchor="middle" fill="#1a73e8" font-weight="600">${label}</text>`;
  }
  function mock(browser, step) {
    const edge = browser === 'edge';
    const addr = edge ? 'edge://extensions' : 'chrome://extensions';
    const devOn = step >= 3;
    let s = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 360 210" font-family="Segoe UI, system-ui, sans-serif" role="img">
      <rect x="1" y="1" width="358" height="208" rx="10" fill="#fff" stroke="#c8ccd1"/>
      <path d="M1 11a10 10 0 0 1 10-10h338a10 10 0 0 1 10 10v19H1z" fill="${edge ? '#e9eef6' : '#dee1e6'}"/>
      <rect x="14" y="7" width="110" height="20" rx="6" fill="#fff"/><text x="24" y="21" font-size="9" fill="#3c4043">${edge ? 'Extensions' : 'Extensions'}</text>
      <rect x="1" y="30" width="358" height="24" fill="#fff"/><line x1="1" y1="54" x2="359" y2="54" stroke="#e3e5e8"/>
      <rect x="40" y="34" width="250" height="16" rx="8" fill="#f1f3f4"/><text x="52" y="45.5" font-size="9" fill="#202124">${addr}</text>`;
    if (step === 1) s += ring(40, 34, 250, 16, 8);
    if (!edge) {
      s += `<text x="16" y="74" font-size="12" font-weight="600" fill="#202124">Extensions</text>
        <text x="252" y="74" font-size="8.5" fill="#5f6368">Developer mode</text>${toggle(326, 65, devOn || step >= 3)}`;
      if (step === 2) s += ring(248, 63, 106, 18, 8);
      if (devOn) { s += `<line x1="1" y1="86" x2="359" y2="86" stroke="#e3e5e8"/>${btn(14, 92, 76, 'Load unpacked', step === 3)}${btn(96, 92, 80, 'Pack extension')}${btn(182, 92, 48, 'Update')}`; if (step === 3) s += ring(14, 92, 76, 20, 10); }
    } else {
      s += `<rect x="1" y="55" width="114" height="154" fill="#f7f8fa"/><text x="12" y="74" font-size="11" font-weight="600" fill="#202124">Extensions</text>
        <text x="12" y="94" font-size="8.5" fill="#202124">Installed extensions</text><text x="12" y="110" font-size="8.5" fill="#5f6368">Keyboard shortcuts</text>
        <text x="12" y="184" font-size="8" fill="#202124">Developer mode</text>${toggle(82, 176, devOn)}`;
      if (step === 2) s += ring(8, 173, 102, 20, 8);
      s += `<text x="124" y="74" font-size="11" font-weight="600" fill="#202124">Installed extensions</text>`;
      if (devOn) { s += `${btn(124, 82, 76, 'Load unpacked', step === 3)}${btn(206, 82, 80, 'Pack extension')}${btn(292, 82, 50, 'Reload')}`; if (step === 3) s += ring(124, 82, 76, 20, 10); }
    }
    const cx = edge ? 124 : 14, cy = edge ? 112 : 122, cw = edge ? 222 : 332;
    if (step >= 5) {
      s += `<rect x="${cx}" y="${cy}" width="${cw}" height="62" rx="8" fill="#fff" stroke="#dadce0"/>
        <rect x="${cx + 10}" y="${cy + 10}" width="26" height="26" rx="6" fill="#141416"/><text x="${cx + 23}" y="${cy + 28}" font-size="10" font-weight="800" text-anchor="middle" fill="${GOLD}">DM</text>
        <text x="${cx + 44}" y="${cy + 20}" font-size="9.5" font-weight="600" fill="#202124">SmartDM Integration</text><text x="${cx + 44}" y="${cy + 32}" font-size="8" fill="#5f6368">1.1.4</text>
        ${toggle(cx + cw - 36, cy + 42, true)}`;
      s += ring(cx, cy, cw, 62, 8);
    } else {
      s += `<rect x="${cx}" y="${cy}" width="${cw}" height="62" rx="8" fill="#f8f9fa" stroke="#eceef0"/><rect x="${cx + 10}" y="${cy + 10}" width="26" height="26" rx="6" fill="#e8eaed"/><rect x="${cx + 44}" y="${cy + 13}" width="90" height="7" rx="3" fill="#e3e5e8"/><rect x="${cx + 44}" y="${cy + 26}" width="60" height="6" rx="3" fill="#eceef0"/>`;
    }
    if (step === 4) {
      s += `<rect x="30" y="58" width="300" height="146" rx="6" fill="#fff" stroke="#9aa0a6" filter="drop-shadow(0 4px 10px rgba(0,0,0,.25))"/>
        <text x="40" y="72" font-size="8.5" fill="#202124">Select the extension directory</text>
        <rect x="40" y="80" width="280" height="16" rx="3" fill="#fff" stroke="#8a8f95"/><text x="46" y="91" font-size="8" fill="#202124">…\\SmartDM\\browser-extension</text><text x="292" y="91" font-size="8" fill="#5f6368">Ctrl+V</text>
        ${ring(40, 80, 280, 16, 3)}
        <rect x="40" y="102" width="280" height="68" fill="#fafafa" stroke="#e3e5e8"/>
        <rect x="48" y="110" width="14" height="11" rx="2" fill="#f2c94c"/><text x="68" y="119" font-size="8" fill="#202124">icons</text>
        <text x="48" y="138" font-size="8" fill="#5f6368">manifest.json · background.js · content.js</text>
        <rect x="196" y="178" width="66" height="18" rx="3" fill="#0067c0"/><text x="229" y="190" font-size="8.5" text-anchor="middle" fill="#fff">Select Folder</text>
        <rect x="268" y="178" width="52" height="18" rx="3" fill="#fff" stroke="#8a8f95"/><text x="294" y="190" font-size="8.5" text-anchor="middle" fill="#202124">Cancel</text>
        ${ring(196, 178, 66, 18, 3)}`;
    }
    return s + '</svg>';
  }
  window.ExtGuide = { mock, esc };
})();
