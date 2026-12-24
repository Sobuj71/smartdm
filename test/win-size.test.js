'use strict';
// জানালার মাপ কখনো পর্দার কাজের জায়গার চেয়ে বড় হবে না
const assert = require('assert');
const { fitSize, SIZES } = require('../src/win-size');
const screens = { '1920x1080 @100%': [1920, 1032], '1920x1080 @150%': [1280, 672], '1366x768 @125%': [1093, 576], '1366x768 @100%': [1366, 720] };
for (const [label, [width, height]] of Object.entries(screens)) {
  const wa = { x: 0, y: 0, width, height };
  for (const name of Object.keys(SIZES)) {
    const b = fitSize(name, wa);
    assert(b.width <= width * 0.85 + 1 && b.height <= height * 0.85 + 1, `${label} ${name} ${b.width}x${b.height}`);
    assert(b.x >= 0 && b.y >= 0 && b.x + b.width <= width && b.y + b.height <= height, `${label} ${name} off screen`);
    console.log('PASS', label, name, `${b.width}x${b.height}`);
  }
}
