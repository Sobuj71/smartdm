'use strict';
// জানালার মাপ পর্দার কাজের জায়গার (workArea) ভেতরে রাখা। মাপগুলো Windows স্কেলিং-এর পরের (DIP) হিসাবে,
// তাই ১২৫%/১৫০% স্কেলিং-এও জানালা পর্দা ভরে ফেলে না।
const SIZES = {
  main: { width: 1080, height: 680, ratio: 0.85 },
  popup: { width: 560, height: 580, ratio: 0.85 },
  add: { width: 560, height: 370, ratio: 0.85 },
};
const POPUP_SHORT = 410; // "বিস্তারিত লুকান" অবস্থায় উচ্চতা (পপআপ এভাবেই খোলে)

function centered(wa, width, height) {
  return { width, height, x: Math.round(wa.x + (wa.width - width) / 2), y: Math.round(wa.y + (wa.height - height) / 2) };
}
function fitSize(name, wa) {
  const s = SIZES[name];
  return centered(wa, Math.min(s.width, Math.round(wa.width * s.ratio)), Math.min(s.height, Math.round(wa.height * s.ratio)));
}
module.exports = { SIZES, POPUP_SHORT, fitSize };
