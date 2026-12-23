// usage: node dump.js <name> "<js to open>" "<root selector>" [waitMs]
const { chromium } = require('playwright'); const fs = require('fs');
const [name, open, sel, wait] = process.argv.slice(2);
(async () => { const b = await chromium.launch(); const ctx = await b.newContext({ viewport: { width: 393, height: 851 }, deviceScaleFactor: 2 }); const pg = await ctx.newPage();
  await pg.addInitScript(() => {
    if (!sessionStorage.x) { sessionStorage.x = 1; localStorage.setItem('petalpop.v1', JSON.stringify({ unlocked: 13, stars: Object.fromEntries(Array.from({length: 12}, (_, i) => [i, 2 + (i % 2)])), best: {}, boost: {shovel:0,swap:0,shuffle:0}, adOnly: true, plan: 2, lives: 5, gems: 3, pid: 'FFME0001', nick: 'Rosa', nickOk: 1, topUp: 1, weekly: null, friends: [] })); }
    window.FlowerFeverSocial = { uid: async () => 'me', get: async () => ({}), set: async () => {}, merge: async () => {}, del: async () => {}, list: async () => [], watch: async () => () => {}, recent: async () => [] };
  });
  await pg.goto('file:///tmp/fbw.5g8Y/www/test.html'); await pg.waitForTimeout(7000);
  if (open) { await pg.evaluate(c => __T(c), open).catch(e => console.log('open err', e.message)); await pg.waitForTimeout(+(wait || 1500)); }
  await pg.screenshot({ path: `/tmp/t/d-${name}.png` });
  const dump = await pg.evaluate(sel => {
    const out = []; const keys = ['display','position','backgroundColor','backgroundImage','borderRadius','borderTop','boxShadow','color','fontFamily','fontSize','fontWeight','textShadow','padding','margin','opacity','transform','filter','gap','justifyContent','alignItems','flexDirection','lineHeight','letterSpacing','WebkitTextStroke','textAlign','textTransform','width','height','top','left','right','bottom','animationName','animationDuration','zIndex','flexGrow','flexWrap'];
    const skip = { display: 'block', position: 'static', backgroundColor: 'rgba(0, 0, 0, 0)', backgroundImage: 'none', borderRadius: '0px', borderTop: '0px none', boxShadow: 'none', textShadow: 'none', padding: '0px', margin: '0px', opacity: '1', transform: 'none', filter: 'none', gap: 'normal', justifyContent: 'normal', alignItems: 'normal', flexDirection: 'row', lineHeight: 'normal', letterSpacing: 'normal', WebkitTextStroke: '0px', textAlign: 'start', textTransform: 'none', top: 'auto', left: 'auto', right: 'auto', bottom: 'auto', animationName: 'none', zIndex: 'auto', flexGrow: '0', flexWrap: 'nowrap' };
    const walk = (el, d, pcs) => { const r = el.getBoundingClientRect(); const cs = getComputedStyle(el); if (cs.display === 'none' || el.hidden) return;
      const o = [d, el.tagName.toLowerCase() + (el.id ? '#' + el.id : '') + (typeof el.className === 'string' && el.className ? '.' + el.className.trim().replace(/\s+/g, '.') : ''), [r.x, r.y, r.width, r.height].map(v => Math.round(v * 10) / 10), el.children.length ? '' : (el.textContent || '').trim().slice(0, 60)];
      const st = {}; for (const k of keys) { const v = cs[k]; if (!v) continue; if (skip[k] && (v === skip[k] || v.startsWith(skip[k]))) continue; if (['color','fontFamily','fontSize','fontWeight','lineHeight','textAlign','letterSpacing','WebkitTextStroke','textTransform','textShadow'].includes(k) && pcs && pcs[k] === v) continue; if (k === 'width' || k === 'height') continue; st[k] = v.length > 260 ? v.slice(0, 260) + '…' : v; }
      for (const pe of ['::before', '::after']) { const p = getComputedStyle(el, pe); if (p.content && p.content !== 'none' && p.display !== 'none') st[pe] = [p.content.slice(0, 40), p.backgroundImage.slice(0, 160), p.backgroundColor, p.width, p.height, [p.left, p.top, p.right, p.bottom].join(' '), p.borderRadius, p.boxShadow.slice(0, 120), p.color, p.fontSize].join(' | '); }
      if (el.tagName === 'IMG') st.src = (el.getAttribute('src') || '').slice(0, 60);
      o.push(st); out.push(o);
      if (el.tagName !== 'svg') for (const c of el.children) walk(c, d + 1, cs); else st.svg = el.outerHTML.slice(0, 700); };
    for (const el of document.querySelectorAll(sel)) walk(el, 0, null);
    return out;
  }, sel);
  const lines = dump.map(([d, tag, box, text, st]) => '  '.repeat(d) + tag + ' ' + JSON.stringify(box) + (text ? ' "' + text + '"' : '') + (Object.keys(st).length ? '\n' + '  '.repeat(d) + '   ' + Object.entries(st).map(([k, v]) => k + '=' + v).join('; ') : ''));
  fs.writeFileSync(`/tmp/t/d-${name}.txt`, lines.join('\n')); console.log(lines.length, 'nodes'); await b.close(); })();
