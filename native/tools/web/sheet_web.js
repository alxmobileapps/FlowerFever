const { chromium } = require('playwright'); const fs = require('fs');
(async () => { const b = await chromium.launch(); const pg = await (await b.newContext({ viewport: { width: 500, height: 900 } })).newPage();
  await pg.goto('file:///tmp/fbw.5g8Y/www/test.html'); await pg.waitForTimeout(4000);
  const url = await pg.evaluate(() => __T(`(() => {
    const keepC = CELL, keepD = DPR, keepCtx = ctx; CELL = 48; DPR = 2; spriteCache = {}; stripeCache = {}; glowCache = null;
    const N = 8, S = 48, cv = document.createElement('canvas'); cv.width = N * S * 2; cv.height = 4 * S * 2; const g = cv.getContext('2d'); g.scale(2, 2);
    g.fillStyle = '#4aa7a5'; g.fillRect(0, 0, N * S, 4 * S); ctx = g;
    const P = (type, color, extra) => Object.assign({ type, color, id: 1, armed: false, frozen: false, nope: 0 }, extra || {});
    const cells = [];
    for (let i = 0; i < 6; i++) cells.push(['p', P('normal', i)]);
    cells.push(['p', P('stripeH', 0)]); cells.push(['p', P('stripeV', 3)]);
    cells.push(['p', P('wrap', 1)]); cells.push(['p', P('bomb', -1)]); cells.push(['p', P('bee', 2)]); cells.push(['ice', P('normal', 4)]);
    cells.push(['soil', 'S']); cells.push(['soil', 'H']); cells.push(['soilc', 'H']); cells.push(['iceblk']);
    cells.push(['swamp', 3]); cells.push(['swamp', 2]); cells.push(['swamp', 1]); cells.push(['hive', 0]); cells.push(['hive', 2]); cells.push(['hive', 3]);
    cells.push(['mush', 3]); cells.push(['mush', 1]); cells.push(['frog']); cells.push(['rock']);
    cells.forEach(([k, v], i) => { const c = i % N, r = Math.floor(i / N), x = c * S, y = r * S, t = 0;
      if (k === 'p') drawPiece(g, v, x + S / 2, y + S / 2, S, t);
      else if (k === 'ice') { drawPiece(g, v, x + S / 2, y + S / 2, S, t); g.save(); g.translate(x + S / 2, y + S / 2); g.scale(S, S); drawIce(g, t, v); g.restore(); }
      else if (k === 'soil' || k === 'soilc') g.drawImage(soilSprite(v, k === 'soilc', 96), x, y, S, S);
      else if (k === 'iceblk') { g.save(); g.translate(x + S / 2, y + S / 2); g.scale(S, S); g.fillStyle = 'rgba(190,230,255,.55)'; rrect(g, -.46, -.46, .92, .92, .16); g.fill(); drawIce(g, t, {}); g.restore(); }
      else if (k === 'swamp') g.drawImage(swampSprite(v, 96), x, y, S, S);
      else if (k === 'hive') g.drawImage(hiveSprite(v, 96), x, y, S, S);
      else if (k === 'mush') drawMush(r, c, S, 0, 0, v);
      else if (k === 'frog') drawFrog(r, c, S, 0, 0);
      else if (k === 'rock') { g.save(); g.translate(x + S / 2, y + S / 2); g.scale(S, S); drawRock(g); g.restore(); }
    });
    CELL = keepC; DPR = keepD; ctx = keepCtx; spriteCache = {}; stripeCache = {}; glowCache = null;
    return cv.toDataURL();
  })()`));
  fs.writeFileSync('/tmp/t/sheet_web.png', Buffer.from(url.split(',')[1], 'base64')); await b.close(); })();
