const { chromium } = require('playwright'); const fs = require('fs');
(async () => { const b = await chromium.launch(); const ctx = await b.newContext({ viewport: { width: 393, height: 851 }, deviceScaleFactor: 2 }); const pg = await ctx.newPage();
  await pg.addInitScript(() => {
    if (!sessionStorage.x) { sessionStorage.x = 1; localStorage.setItem('petalpop.v1', JSON.stringify({ unlocked: 13, stars: Object.fromEntries(Array.from({length: 12}, (_, i) => [i, 2 + (i % 2)])), best: {}, boost: {shovel:0,swap:0,shuffle:0}, adOnly: true, plan: 2, lives: 5, gems: 3, pid: 'FFME0001', nick: 'Rosa', nickOk: 1, topUp: 1, weekly: null, friends: [] })); }
    window.FlowerFeverSocial = { uid: async () => 'me', get: async () => ({}), set: async () => {}, merge: async () => {}, del: async () => {}, list: async () => [], watch: async () => () => {}, recent: async () => [] };
  });
  await pg.goto('file:///tmp/fbw.5g8Y/www/test.html'); await pg.waitForTimeout(7000);
  await pg.screenshot({ path: '/tmp/t/ui-home.png' });
  await pg.evaluate(() => __T('closeHome && closeHome(); hide(); startLevel(11)')).catch(e => console.log('e1', e.message));
  await pg.waitForTimeout(2500);
  await pg.evaluate(() => __T('hide()')).catch(() => {});
  await pg.waitForTimeout(800);
  await pg.screenshot({ path: '/tmp/t/ui-game.png' });
  const dump = await pg.evaluate(() => {
    const out = []; const keys = ['display','position','backgroundColor','backgroundImage','borderRadius','border','boxShadow','color','fontFamily','fontSize','fontWeight','textShadow','padding','margin','opacity','transform','filter','gap','justifyContent','alignItems','flexDirection','lineHeight','letterSpacing','WebkitTextStroke','zIndex'];
    const walk = (el, d) => { const r = el.getBoundingClientRect(); const cs = getComputedStyle(el); if (cs.display === 'none' || el.hidden) return;
      const o = { d, tag: el.tagName.toLowerCase(), id: el.id, cls: el.className && el.className.baseVal === undefined ? el.className : '', box: [r.x, r.y, r.width, r.height].map(v => Math.round(v * 10) / 10), text: el.children.length ? '' : (el.textContent || '').trim().slice(0, 40) };
      for (const k of keys) { const v = cs[k]; if (v && v !== 'none' && v !== 'normal' && v !== '0px' && v !== 'rgba(0, 0, 0, 0)' && v !== 'static' && v !== 'auto' && v !== '1') o[k] = v.length > 300 ? v.slice(0, 300) + '…' : v; }
      for (const pe of ['::before', '::after']) { const p = getComputedStyle(el, pe); if (p.content && p.content !== 'none') o[pe] = { content: p.content.slice(0, 60), bg: p.backgroundImage.slice(0, 200), bgc: p.backgroundColor, w: p.width, h: p.height, pos: [p.left, p.top, p.right, p.bottom].join(' '), radius: p.borderRadius, shadow: p.boxShadow }; }
      out.push(o); if (el.tagName !== 'svg') for (const c of el.children) walk(c, d + 1); };
    walk(document.getElementById('app'), 0); walk(document.body, 0);
    return out.filter((o, i) => i < 4000);
  });
  fs.writeFileSync('/tmp/t/ui-game.json', JSON.stringify(dump, null, 1)); console.log(dump.length); await b.close(); })();
