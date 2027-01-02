// প্রতিটা পপআপের উপরে ডান কোণে ✕ বোতাম। ✕ (আর Esc) সেই পপআপের নিজের "বাতিল/বন্ধ" বোতামের কাজটাই করে।
(() => {
  const addButtons = () => {
  const CANCEL = { dlgAdd: 'cancelAdd', dlgSet: 'cancelSet', dlgExt: 'closeExt', dlgBatch: 'bCancel', dlgSched: 'scCancel', dlgAfter: 'afCancel', dlgUrl: 'nuCancel', dlgLimit: 'limCancel', dlgProp: 'closeProp', sdmxDlgUsage: 'sdmxUClose', sdmxDlgPhone: 'sdmxPhClose', sdmxAsk: 'sdmxRefuse', sdmxAccAsk: 'sdmxAccNo', sdmxTake: 'sdmxTakeNo' };
  document.querySelectorAll('dialog').forEach((d) => {
    const close = () => { const b = document.getElementById(CANCEL[d.id]); if (b) b.click(); else d.close(); };
    const bar = document.createElement('div'); bar.className = 'dxbar';
    bar.innerHTML = '<button type="button" class="btn dx" title="বন্ধ করুন" aria-label="বন্ধ করুন">✕</button>';
    bar.firstChild.onclick = close;
    d.prepend(bar);
    d.addEventListener('cancel', (e) => { e.preventDefault(); close(); });
  });
  };
  // extras.js কিছু পপআপ DOMContentLoaded-এ বানায়, তাই তার পরে ✕ বসাই
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', addButtons); else addButtons();
})();
