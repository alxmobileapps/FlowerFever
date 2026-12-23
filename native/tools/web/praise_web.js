const { chromium } = require('playwright');
(async () => { const b = await chromium.launch(); const ctx = await b.newContext({ viewport: { width: 393, height: 851 }, deviceScaleFactor: 2 }); const pg = await ctx.newPage();
  await pg.addInitScript(() => { if (!sessionStorage.x) { sessionStorage.x = 1; localStorage.setItem('petalpop.v1', JSON.stringify({ unlocked: 13, stars: {}, best: {}, boost: {shovel:0,swap:0,shuffle:0}, adOnly: true, plan: 2, lives: 5, gems: 3, pid: 'FFME0001', nick: 'Rosa', nickOk: 1, topUp: 1, friends: [] })); }
    window.FlowerFeverSocial = { uid: async () => 'me', get: async () => ({}), set: async () => {}, merge: async () => {}, del: async () => {}, list: async () => [], watch: async () => () => {}, recent: async () => [] }; });
  await pg.goto('file:///tmp/fbw.5g8Y/www/test.html'); await pg.waitForTimeout(7000);
  await pg.evaluate(() => __T('closeHome && closeHome(); hide(); startLevel(11)')).catch(() => {}); await pg.waitForTimeout(2500); await pg.evaluate(() => __T('hide()')).catch(() => {}); await pg.waitForTimeout(500);
  await pg.evaluate(() => __T('score = 9999; updateHud(); showPraise("Gorgeous!")')); await pg.waitForTimeout(600);
  await pg.screenshot({ path: '/tmp/t/praise_w.png', clip: { x: 0, y: 0, width: 393, height: 350 } }); await b.close(); })();
