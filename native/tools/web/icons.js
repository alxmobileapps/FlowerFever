const { chromium } = require('playwright'); const fs = require('fs');
(async () => { const b = await chromium.launch(); const pg = await (await b.newContext()).newPage();
  await pg.goto('file:///tmp/fbw.5g8Y/www/test.html'); await pg.waitForTimeout(4000);
  const m = await pg.evaluate(() => __T(`(() => { const o = {}; for (const k in ICONS) if (typeof ICONS[k] === 'string' && ICONS[k].startsWith('data:image')) o[k] = ICONS[k]; for (let i = 0; i < 6; i++) o['flower' + i] = flowerIcon(i); return o; })()`));
  for (const [k, v] of Object.entries(m)) fs.writeFileSync('/home/claude/flowerfever/native/app/src/main/assets/icons/' + k + '.png', Buffer.from(v.split(',')[1], 'base64'));
  console.log(Object.keys(m).join(' ')); await b.close(); })();
