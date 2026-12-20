#!/usr/bin/env python3
"""NIGHT_PATCH: Levels 1001-2000 (Gardens 21-40, night map and backgrounds), the frog, and Frost Waltz from Level 1001.
Run last. Needs www/night-levels.js, www/bg/g21-g40.webp, www/map/map5-8.webp, www/audio/frost-waltz.mp3, frog art."""
import sys,base64,pathlib,re
here=pathlib.Path(__file__).resolve().parent/'night';p=pathlib.Path(sys.argv[1] if len(sys.argv)>1 else 'www/index.html')
s=p.read_text(encoding='utf-8')
if 'NIGHT_PATCH' in s:print('night already applied');sys.exit(0)
def r(a,b,n=1):
    global s
    if s.count(a)!=n:sys.exit(f'patch-night: expected {n} of {a[:80]!r}, found {s.count(a)}')
    s=s.replace(a,b)
uri=lambda n:'data:image/webp;base64,'+base64.b64encode((here/n).read_bytes()).decode()
r('<script src="board-webgl.js"></script>','<script src="night-levels.js"></script>\n<script src="board-webgl.js"></script>')
G=["Twilight Gate","Firefly Glade","Frog Hollow","Evening Primrose Path","Lantern Orchard","Starlight Meadow","Midnight Iris Marsh","Silver Birch Grove","Owl\\u2019s Arbor","Glowcap Forest","Crescent Lagoon","Night Jasmine Court","Velvet Rose Garden","Crystal Cavern","Comet Hill","Frostbloom Garden","Aurora Fields","Black Dahlia Manor","Queen of the Night","Moonlit Palace"]
r('function buildLayout(L) {','''{ // NIGHT_PATCH: Levels 1001-2000
  PLAN_GARDENS.push(%s);
  const DF = { Easy: "Easy", Hard: "Hard", "Very Hard": "Expert", Extreme: "Expert" }; let firstFrog = true;
  (window.NIGHT_LEVELS || []).forEach(([kind, nc, mv, lay, por, goals], i) => {
    const layout = lay.split("/"), n = 1001 + i, W = layout.reduce((a, q) => [...q].reduce((b, ch, c) => ch === "." ? b : [Math.min(b[0], c), Math.max(b[1], c)], a), [9, 0]);
    const rows = layout.filter(q => /[^.]/.test(q)), frog = lay.includes("F");
    LEVELS.push({ n, shape: 0, colors: PAL.slice(0, nc), moves: mv, rows, chutes: [], starters: [], starterAt: [], fans: [], teleport: false, layout, portals: por, nudge: [(W[0] === 8 - W[1]) ? 0 : .5, rows.length %% 2 ? .5 : 0],
      diff: DF[kind], focus: "", reward: 0, open4: false, goals: goals.map(([k, a, b]) => k === "color" ? { k, c: a, n: b } : k === "hive" ? { k, n: a, big: false } : { k, n: a }), intro: frog && firstFrog ? "frog" : null, stars: [mv * 60, mv * 220, mv * 420] });
    if (frog) firstFrog = false;
  });
}
function buildLayout(L) {'''%','.join(f'["{g}", ""]' for g in G))
# map
r('const HOME_PANEL_STEP = 24.895104895104893;','HOME_PANELS.push("map/map5.webp", "map/map6.webp", "map/map7.webp", "map/map8.webp");   // NIGHT_PATCH: 8 panels, 36 px overlap\nconst HOME_PANEL_STEP = 12.473720;')
m=re.search(r'const PANO_POS = (\[\[.*?\]\]);',s);import json
old=json.loads(m[1]);px=[[q*85.8 if i%2==0 else q for i,q in enumerate(x)] for x in old]
new=px+[[x[0]+8544,x[1],x[2]+8544,x[3]] for x in px]
s=s.replace(m[0],'const PANO_POS = '+json.dumps([[round(q/171.24,5) if i%2==0 else q for i,q in enumerate(x)] for x in new],separators=(',',':'))+';')
r('.h3strip{width:720.530387%!important}','.h3strip{width:1438.04%!important}');r('.h3pano{width:25.31468531%;max-width:none}','.h3pano{width:12.683952%;max-width:none}')
r('vw * 7.20530387 *','vw * 14.380378 *');r('artWidth * .2531468531','artWidth * .12683952')
r('const outbound = 9000 /','const outbound = 18000 /')
r('Math.min(19, Math.floor(i / 50))','Math.min(39, Math.floor(i / 50))')
# frog rules
r('"SHEBGW".includes(ch)','"SHEBGWF".includes(ch)');r('ch === "S" || ch === "E" || ch === "G" ? 1','ch === "S" || ch === "F" || ch === "E" || ch === "G" ? 1')
r('''      else if (ground[nr][nc] > 0) { const k = nr * COLS + nc;''','''      else if (ground[nr][nc] > 0 && groundType[nr][nc] !== "F") { const k = nr * COLS + nc;''')
r('function damageGround(r, c, d) {\n','''function damageGround(r, c, d) {
  if (groundType[r] && groundType[r][c] === "F") {   // NIGHT_PATCH: only a power-up's blast chases a frog away
    if (d < 2 || !(ground[r][c] > 0)) return;
    ground[r][c] = 0; groundType[r][c] = 0; tongues = tongues.filter(q => q.r !== r || q.c !== c);
    burst(r, c, 3, 14, 1.6); sfx("crack"); popups.push({ x: c, y: r, text: "Bye, frog!", color: "#2f8f2a", t0: T() }); return;
  }
''')
r('if (ground[r][c] > 0 && !reserved.has(r * COLS + c)) pool.push([r, c]);','if (ground[r][c] > 0 && groundType[r][c] !== "F" && !reserved.has(r * COLS + c)) pool.push([r, c]);')
r('async function flyBee(r, c, color, carry) {\n','''let tongues = [], frogBusy = {};
function hungryFrog(r, c) {   // the nearest frog that isn't already eating
  let best = null, bd = 1e9;
  for (let y = 0; y < ROWS; y++) for (let x = 0; x < COLS; x++) if (groundType[y] && groundType[y][x] === "F" && ground[y][x] > 0 && !(frogBusy[y * COLS + x] > gameNow())) { const d = Math.hypot(y - r, x - c); if (d < bd) { bd = d; best = [y, x]; } }
  return best;
}
async function frogEats(r, c, color, [fr, fc]) {
  frogBusy[fr * COLS + fc] = gameNow() + 1300;
  const d = Math.max(.01, Math.hypot(r - fr, c - fc)), k = Math.min(1, 2.2 / d), x = fc + (c - fc) * k, y = fr + (r - fr) * k;
  const fl = { sx: c, sy: r, ex: x, ey: y, t0: T(), dur: 620, color }; flyers.push(fl); sfx("buzz");
  await sleep(460);
  const tg = { r: fr, c: fc, x, y, t0: T(), color }; if (groundType[fr] && groundType[fr][fc] === "F") tongues.push(tg);
  await sleep(170); flyers.splice(flyers.indexOf(fl), 1); sfx("sting");
  await sleep(330); tongues = tongues.filter(q => q !== tg);
  popups.push({ x: fc, y: fr, text: "Gulp!", color: "#2f8f2a", t0: T() });
}
async function flyBee(r, c, color, carry) {
  if (!inShower) { const f = hungryFrog(r, c); if (f) return frogEats(r, c, color, f); }
''')
r('hives = []; hiveAt = {};\n','hives = []; hiveAt = {}; tongues = []; frogBusy = {};\n')
r('''    else if (ty === "W") ctx.drawImage(swampSprite(''','''    else if (ty === "F") { const q = tongues.find(z => z.r === r && z.c === c); ctx.drawImage(frogSprite(!!q, q ? q.x > c : c < COLS / 2 - .5, Math.round(S * DPR)), c * S + sh, r * S, S, S); }
    else if (ty === "W") ctx.drawImage(swampSprite(''')
r('''  ctx.textAlign = "center"; ctx.textBaseline = "middle";
  for (const p of popups) {''','''  for (const q of tongues) {   // NIGHT_PATCH: the tongue shoots out, then pulls the bee in
    const e = t - q.t0, k = e < 170 ? e / 170 : Math.max(0, 1 - (e - 170) / 330), dir = q.x > q.c ? 1 : -1;
    const x0 = (q.c + .5 + dir * .24) * S, y0 = (q.r + .5) * S, x1 = x0 + ((q.x + .5) * S - x0) * k, y1 = y0 + ((q.y + .5) * S - y0) * k;
    ctx.lineCap = "round";
    for (const [w, col] of [[.17, "#7d1034"], [.11, "#f23f7c"]]) { ctx.strokeStyle = col; ctx.lineWidth = S * w; ctx.beginPath(); ctx.moveTo(x0, y0); ctx.lineTo(x1, y1); ctx.stroke(); }
    ctx.fillStyle = "#7d1034"; circle(ctx, x1, y1, S * .16); ctx.fill(); ctx.fillStyle = "#f23f7c"; circle(ctx, x1, y1, S * .12); ctx.fill();
    if (e >= 170 && k > .12) { ctx.save(); ctx.translate(x1, y1); ctx.scale(S * .85, S * .85); drawBee(ctx, q.color, t * 1.6, dir < 0); ctx.restore(); }
  }
  ctx.textAlign = "center"; ctx.textBaseline = "middle";
  for (const p of popups) {''')
r('function soilSprite(type, cracked, S) {','''const FROG_IMG = [new Image(), new Image()]; FROG_IMG[0].src = "%s"; FROG_IMG[1].src = "%s";
const frogCache = {};
function frogSprite(open, right, S) {   // the frog on a dark tile, so it never looks like a clover
  const im = FROG_IMG[open ? 1 : 0], k = (open ? 1 : 0) + (right ? "r" : "l") + S; if (frogCache[k]) return frogCache[k];
  const cv = document.createElement("canvas"); cv.width = cv.height = S; const g = cv.getContext("2d");
  g.fillStyle = "#16324f"; rrect(g, S * .03, S * .03, S * .94, S * .94, S * .16); g.fill();
  if (!im.complete || !im.naturalWidth) return cv;
  if (right) { g.translate(S, 0); g.scale(-1, 1); } g.drawImage(im, S * .02, S * .02, S * .96, S * .96);
  return (frogCache[k] = cv);
}
function soilSprite(type, cracked, S) {'''%(uri('frog.webp'),uri('frog-open.webp')))
r('''  swamp: () => `<div class="legend">''','''  frog: () => `<div class="legend"><img alt="" src="${frogSprite(false, false, 192).toDataURL()}"><div><b>Frogs eat bees!</b> Each frog can catch one bee every time bees fly. Hit a frog with a <b>power-up</b> to chase it away.</div></div>`,
  swamp: () => `<div class="legend">''')
# music
r('bgmWanted = false;\nfunction bgmLoad() {','''bgmWanted = false;
let bgmKey = "day"; const bgmBufs = {};   // NIGHT_PATCH: Frost Waltz from Level 1001
function bgmPick(i) {
  const k = i >= 1000 ? "night" : "day"; if (k === bgmKey) return;
  bgmStop(); bgmKey = k; bgmBuf = bgmBufs[k] || null; bgmLoading = null; bgmOffset = 0; if (bgmWanted) music(true);
}
function bgmLoad() {''')
r('''  bgmLoading = (async () => {
    try {
      const raw = await (await fetch(BGM_SRC)).arrayBuffer();''','''  const key = bgmKey; let out = null;
  return bgmLoading = (async () => {
    try {
      const raw = await (await fetch(key === "night" ? "audio/frost-waltz.mp3" : BGM_SRC)).arrayBuffer();''')
r('        bgmBuf = await new Promise((res, rej) => { const p = off','        out = await new Promise((res, rej) => { const p = off')
r('} catch (e) { bgmBuf = full; }','} catch (e) { out = full; }')
r('''    } catch (e) { bgmLoading = null; }
    return bgmBuf;
  })();
  return bgmLoading;''','''    } catch (e) { if (key === bgmKey) bgmLoading = null; }
    if (out) { bgmBufs[key] = out; bgmReady(key); }
    return out;
  })();''')
r('function bgmStop() {','function bgmReady(key) { if (key === bgmKey) bgmBuf = bgmBufs[key]; }\nfunction bgmStop() {')
r('syncBanner(); gardenBg(i); movesUsed = 0;','syncBanner(); gardenBg(i); bgmPick(i); movesUsed = 0;')
r('<div><b>Music</b>"${m.title}" ${m.artist}','<div><b>Music</b>"${m.title}" and "Frost Waltz" ${m.artist}')
r(': `Break a beehive`',': g.n > 1 ? `Break ${g.n} beehives` : `Break a beehive`')
r(': "break a beehive")',': g.n > 1 ? `break all ${g.n} beehives` : "break a beehive")')

# NIGHT_LOOK: navy tiles, lavender lines, gold outline, shadow and glow (backgrounds are pre-dimmed files)
r('let tileCache = null; const liftT = {};\n',"""let tileCache = null; const liftT = {};
const isNight = () => !!(L && L.n > 1000);
let nightEl = null;
function nightFrame(S) {   // gold outline, soft glow and dark shadow on their own canvas behind the board
  if (!isNight()) { if (nightEl) nightEl.style.display = "none"; return; }
  if (!nightEl) { nightEl = document.createElement("canvas"); nightEl.style.cssText = "position:absolute;pointer-events:none;z-index:-1"; canvas.parentNode.insertBefore(nightEl, canvas); }
  const M = 44, W = S * COLS + M * 2, H = S * ROWS + M * 2, on = (r, c) => r >= 0 && r < ROWS && c >= 0 && c < COLS && mask[r][c] > 0;
  nightEl.width = Math.round(W * DPR); nightEl.height = Math.round(H * DPR);
  Object.assign(nightEl.style, { display: "block", left: canvas.offsetLeft - M + "px", top: canvas.offsetTop - M + "px", width: W + "px", height: H + "px", transform: canvas.style.transform });
  const g = nightEl.getContext("2d"); g.scale(DPR, DPR); g.translate(M, M);
  const o = 3, path = new Path2D();
  for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) { if (!on(r, c)) continue;
    const u = !on(r - 1, c), d = !on(r + 1, c), l = !on(r, c - 1), t = !on(r, c + 1), R = S * .26 + o;
    const x0 = c * S - (l ? o : 0), y0 = r * S - (u ? o : 0), x1 = (c + 1) * S + (t ? o : 0), y1 = (r + 1) * S + (d ? o : 0), q = (a, b) => a && b ? R : 0;
    path.roundRect(x0, y0, x1 - x0, y1 - y0, [q(u, l), q(u, t), q(d, t), q(d, l)]); }
  g.fillStyle = "#FFD978";
  g.shadowColor = "rgba(6,12,36,.7)"; g.shadowBlur = 20 * DPR; g.shadowOffsetY = 8 * DPR; g.fill(path);   // dark navy shadow, 70%
  g.shadowColor = "rgba(255,217,120,.6)"; g.shadowBlur = 16 * DPR; g.shadowOffsetY = 0; g.fill(path);     // subtle warm glow
  g.shadowColor = "transparent"; g.fill(path);                                                            // 3 px warm gold
}
""")
r('  const cv = document.createElement("canvas"); cv.width = Math.round(S * COLS * DPR); cv.height = Math.round(S * ROWS * DPR);\n  const g = cv.getContext("2d"); g.scale(DPR, DPR);\n  const clip','  const night = isNight(); nightFrame(S);\n  const cv = document.createElement("canvas"); cv.width = Math.round(S * COLS * DPR); cv.height = Math.round(S * ROWS * DPR);\n  const g = cv.getContext("2d"); g.scale(DPR, DPR);\n  const clip')
r('shape(0); g.fillStyle = "#a8e3dc"; g.fill();','shape(0); g.fillStyle = night ? "#20365C" : "#a8e3dc"; g.fill();')
r('shape(S * .05); g.fillStyle = "#6fbdb6"; g.fill();','shape(S * .05); g.fillStyle = night ? "#20365C" : "#6fbdb6"; g.fill();')
r('bg.addColorStop(1, "#3f9a9b"); g.fillStyle = bg; g.fill();','bg.addColorStop(1, "#3f9a9b"); g.fillStyle = night ? "#20365C" : bg; g.fill();')
r('g.fillStyle = alt ? "rgba(255,255,255,.16)" : "rgba(255,255,255,.06)"; g.fillRect(x, y, x2 - x, y2 - y);','if (!night) { g.fillStyle = alt ? "rgba(255,255,255,.16)" : "rgba(255,255,255,.06)"; g.fillRect(x, y, x2 - x, y2 - y); }')
r('g.strokeStyle = "rgba(255,255,255,.3)"; g.lineWidth = 1;\n    if (on(r, c + 1))','g.strokeStyle = night ? "#8096CA" : "rgba(255,255,255,.3)"; g.lineWidth = 1;\n    if (on(r, c + 1))')
r("""  if (typeof positionShowerControls === "function") requestAnimationFrame(positionShowerControls);
}
addEventListener("resize", () => { layout(); if (L) placeBoard(); });""","""  if (nightEl) nightEl.style.transform = canvas.style.transform;
  if (typeof positionShowerControls === "function") requestAnimationFrame(positionShowerControls);
}
addEventListener("resize", () => { layout(); tileCache = null; if (L) placeBoard(); });""")
r('g.fillStyle = "#16324f"; rrect(g, S * .03','g.fillStyle = "#20365C"; rrect(g, S * .03')

# NIGHT_FROG2: breathing, turning frogs; a bee that carries a power-up blows the frog up; a bee tile beside a frog is eaten at once
i0=s.index('async function frogEats(');i1=s.index('async function flyBee(',i0)
s=s[:i0]+"""const frogAt = (r, c) => !!(groundType[r] && groundType[r][c] === "F" && ground[r][c] > 0);
let frogSwell = {};
async function frogEats(r, c, color, [fr, fc], carry) {
  frogBusy[fr * COLS + fc] = gameNow() + 1300;
  const d = Math.max(.01, Math.hypot(r - fr, c - fc)), k = Math.min(1, 2.2 / d), x = fc + (c - fc) * k, y = fr + (r - fr) * k;
  const fl = { sx: c, sy: r, ex: x, ey: y, t0: T(), dur: 620, color }; flyers.push(fl); sfx("buzz");
  await sleep(460);
  const tg = { r: fr, c: fc, x, y, t0: T(), color }; if (frogAt(fr, fc)) tongues.push(tg);
  await sleep(170); flyers.splice(flyers.indexOf(fl), 1); sfx("sting");
  await sleep(330); tongues = tongues.filter(q => q !== tg);
  if (!carry) popups.push({ x: fc, y: fr, text: "Gulp!", color: "#2f8f2a", t0: T() });
  if (carry && frogAt(fr, fc)) await frogPops(fr, fc, color, carry);
}
async function frogPops(r, c, color, carry) {   // it swallowed a bouquet or a line flower: it swells up, then that power-up goes off from its space
  const k = r * COLS + c; frogSwell[k] = T(); sfx("charge"); await sleep(420); delete frogSwell[k];
  if (!frogAt(r, c)) return;
  damageGround(r, c, 2);
  const np = newPiece(color, carry === "stripe" ? (Math.random() < .5 ? "stripeH" : "stripeV") : "wrap");
  np.r = r; np.c = c; np.px = c; np.py = r; grid[r][c] = np;
  await blast([[r, c]]);
}
async function frogsGrab() {   // a busy-bee flower resting on any of the 8 spaces around a frog never gets to fly
  if (inShower) return false;
  const used = new Set(), jobs = [];
  for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) { if (!frogAt(r, c)) continue;
    for (const [dr, dc] of [[0, -1], [0, 1], [-1, 0], [1, 0], [-1, -1], [-1, 1], [1, -1], [1, 1]]) { const y = r + dr, x = c + dc, p = inB(y, x) && grid[y][x]; if (!p || p.type !== "bee" || p.frozen || p.fired || used.has(p)) continue; used.add(p); jobs.push([r, c, p]); break; } }
  if (!jobs.length) return false;
  await sleep(220);
  await Promise.all(jobs.map(async ([r, c, p]) => {
    const tg = { r, c, x: p.c, y: p.r, t0: T(), color: p.color }; tongues.push(tg);
    await sleep(170); p.fired = true; destroy(p, { noAnim: true }); sfx("sting");
    await sleep(330); tongues = tongues.filter(q => q !== tg);
    popups.push({ x: c, y: r, text: "Gulp!", color: "#2f8f2a", t0: T() });
  }));
  return true;
}
"""+s[i1:]
r('if (f) return frogEats(r, c, color, f); }','if (f) return frogEats(r, c, color, f, carry); }')
r('    if (!groups.length && !armed.length) break;\n    if (groups.length) { cascades++;','    if (!groups.length && !armed.length) { if (await frogsGrab()) continue; break; }\n    if (groups.length) { cascades++;')
r('tongues = []; frogBusy = {};\n','tongues = []; frogBusy = {}; frogSwell = {};\n')
i0=s.index('    else if (ty === "F") {');i1=s.index('\n',i0)
s=s[:i0]+'    else if (ty === "F") drawFrog(r, c, S, t, sh);'+s[i1:]
r('const frogCache = {};',"""const frogCache = {}, frogBody = {};
const frogLook = (k, n) => { const v = Math.sin(k * 91.7 + n * 37.3) * 43758.5453; return v - Math.floor(v) < .5 ? -1 : 1; };   // 1 = right
function drawFrog(r, c, S, t, sh) {   // breathes all the time and turns left or right every few seconds
  const k = r * COLS + c, q = tongues.find(z => z.r === r && z.c === c), px = Math.round(S * DPR), id = (q ? "o" : "n") + px, im = FROG_IMG[q ? 1 : 0];
  if (!frogBody[id]) { if (!im.complete || !im.naturalWidth) return; const cv = document.createElement("canvas"); cv.width = cv.height = px; cv.getContext("2d").drawImage(im, 0, 0, px, px); frogBody[id] = cv; }
  const per = 2400 + (k * 577) % 1900, at = t + k * 733, n = Math.floor(at / per), into = at - n * per;
  let face = frogLook(k, n), sx = face;
  if (q && q.x !== c) sx = q.x > c ? 1 : -1;
  else if (reduceMotion) sx = c < COLS / 2 - .5 ? 1 : -1;
  else if (into < 240 && frogLook(k, n - 1) !== face) { sx = -face * Math.cos(into / 240 * Math.PI); if (Math.abs(sx) < .12) sx = .12 * face; }   // the turn
  const br = reduceMotion ? 0 : Math.sin(t / 430 + k * 1.7), sw = frogSwell[k] ? Math.min(1, (t - frogSwell[k]) / 420) : 0;
  const shk = sw ? Math.sin(t / 18) * S * .04 * sw : 0;
  ctx.save(); ctx.translate((c + .5) * S + sh + shk, (r + .9) * S);
  ctx.scale(-sx * (1 - br * .025 + sw * .35), 1 + br * .055 + sw * .35);
  ctx.drawImage(frogBody[id], -S * .48, -S * .88, S * .96, S * .96); ctx.restore();
}""")
r('<b>Frogs eat bees!</b> Each frog can catch one bee every time bees fly. Hit a frog with a <b>power-up</b> to chase it away.','<b>Frogs eat bees</b>, even one sitting on any of the 8 spaces around them. Hit a frog with a <b>power-up</b> to remove it, or feed it a bee that <b>carries</b> one: boom!')

# NIGHT_FROG3: the artist's animation (throat puffs, real turn frames) on one sheet of 37 frames
i0=s.index('function drawFrog(');i1=s.index('\n}',i0)+2
s=s[:i0]+"""const FROG_SHEET = new Image(); FROG_SHEET.src = "%s";
const FROG_SEQ = [];   // [frame, how long in ms]: puff left, turn, puff right, turn back
{ const up = n => { for (let i = 0; i <= 16; i++) FROG_SEQ.push([n + i, i ? 60 : 160]); for (let i = 15; i >= 0; i--) FROG_SEQ.push([n + i, i ? 60 : 160]); };
  up(0); [17, 18, 19].forEach(f => FROG_SEQ.push([f, 85])); up(20); [19, 18, 17].forEach(f => FROG_SEQ.push([f, 85])); }
const FROG_LOOP = FROG_SEQ.reduce((a, q) => a + q[1], 0);
function frogFrame(ms) { ms %%= FROG_LOOP; for (const [f, d] of FROG_SEQ) { if (ms < d) return f; ms -= d; } return 0; }
function drawFrog(r, c, S, t, sh) {
  const k = r * COLS + c, q = tongues.find(z => z.r === r && z.c === c), px = Math.round(S * DPR), im = q ? FROG_IMG[1] : FROG_SHEET;
  if (!im.complete || !im.naturalWidth) return;
  const f = reduceMotion ? (c < COLS / 2 - .5 ? 20 : 0) : frogFrame(t * (.86 + (k * 37 %% 10) * .028) + k * 1733), id = (q ? "o" : f) + "/" + px;   // every frog keeps its own time
  if (!frogBody[id]) { const cv = document.createElement("canvas"), n = 144; cv.width = cv.height = px; const g = cv.getContext("2d"); g.imageSmoothingQuality = "high";
    if (q) g.drawImage(im, 0, 0, px, px); else g.drawImage(im, f %% 8 * n, Math.floor(f / 8) * n, n, n, 0, 0, px, px); frogBody[id] = cv; }
  const sx = q ? (q.x > c ? -1 : 1) : 1, sw = frogSwell[k] ? Math.min(1, (t - frogSwell[k]) / 420) : 0, shk = sw ? Math.sin(t / 18) * S * .04 * sw : 0, z = 1 + sw * .35, Z = q ? .96 : 1;
  ctx.save(); ctx.translate((c + .5) * S + sh + shk, (r + .9) * S); ctx.scale(sx * z, z);
  ctx.drawImage(frogBody[id], -S * Z / 2, -S * (q ? .88 : 1), S * Z, S * Z); ctx.restore();
}"""%uri('frog-sheet.webp')+s[i1:]
i0=s.index('const frogLook = ');s=s[:i0]+s[s.index('\n',i0)+1:]

# NIGHT_FROG4: the moment the Flower Shower starts, every frog left on the board goes pop
r('async function flowerShower() {\n',"""async function frogsBurst() {
  const fs = []; for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) if (frogAt(r, c)) fs.push([r, c]);
  if (!fs.length) return;
  tongues = []; fs.forEach(([r, c]) => { frogSwell[r * COLS + c] = T(); }); sfx("charge"); await sleep(420);
  for (const [r, c] of fs) {
    delete frogSwell[r * COLS + c]; ground[r][c] = 0; groundType[r][c] = 0; score += 500;
    fxRing(r, c, 1, 3); burst(r, c, 3, 18, 2); popups.push({ x: c, y: r, text: "Pop!", color: "#2f8f2a", t0: T() });
  }
  sfx("boom"); shake(8); updateHud(); await sleep(260);
  await resolve(null);   // flowers drop into the frogs' spaces
}
async function flowerShower() {
""")
r('  if (left > 0) praise("Flower Shower!");\n  await sleep(500);\n  comboLevel = 1;\n','  if (left > 0) praise("Flower Shower!");\n  await frogsBurst();\n  await sleep(500);\n  comboLevel = 1;\n')

# NIGHT_OPEN: the night gardens stay hidden until Level 1000 is won; then the film, Close, and the map's journey into the night
i0=s.index('function drawMapFlower(');i1=s.index('\n',i0)+1
NIGHT_PROPS=(here/'night-maps.js').read_text(encoding='utf-8')
s=s[:i1]+'  if (f.t === "prop") { nightProp(g, f.k, x, y + s * .4, s * .52, rnd || Math.random); return; }\n'+s[i1:]
r('/* Home page panorama: all 20 gardens along',NIGHT_PROPS+'\n/* Home page panorama: all 20 gardens along')
r('kind: rnd() < (th.tree ? .3 : .16) ? (th.tree || "tree") : "bed" });','kind: th.props && rnd() < (th.pk || .42) ? "*" + th.props[Math.floor(rnd() * th.props.length)] : rnd() < (th.tree ? .3 : .16) ? (th.tree || "tree") : "bed" });')
r('  deco.sort((a, b) => a.y - b.y);\n','''  const lands = [];
  if (th.big) {   // the garden's landmark stands in the widest open spots
    const spots = []; for (let i = 0; i < 260; i++) { const x = W * (.1 + rnd() * .8), y = H * (.06 + rnd() * .9); let d = 1e9; for (const [a, b] of curve) d = Math.min(d, Math.hypot(a - x, b - y)); spots.push([d, x, y]); }
    spots.sort((a, b) => b[0] - a[0]); const got = [];
    for (const [d, x, y] of spots) { if (got.length >= (th.bigN || 3)) break; if (d < PW * .9 || got.some(q => Math.hypot(q[0] - x, q[1] - y) < H * .2)) continue; got.push([x, y]); const gap = d - PW * .5, r2 = Math.min(PW * .85, gap * .84);
      for (let j = deco.length - 1; j >= 0; j--) if (Math.hypot(deco[j].x - x, deco[j].y - y) < r2 + deco[j].r) deco.splice(j, 1);
      lands.push([x, y + gap * .92, r2]); }
  }
  deco.sort((a, b) => a.y - b.y);
''')
r('bg.addColorStop(0, dark ? "#4f9a45" : "#5fb04f"); bg.addColorStop(1, dark ? "#1f5a27" : "#2a6e2c");','bg.addColorStop(0, th.bush ? th.bush[0] : dark ? "#4f9a45" : "#5fb04f"); bg.addColorStop(1, th.bush ? th.bush[1] : dark ? "#1f5a27" : "#2a6e2c");')
r('    if (d.kind === "tree") {\n','    if (d.kind[0] === "*") { nightProp(g, d.kind.slice(1), d.x, d.y + d.r * .4, d.r, rnd); continue; }\n    if (d.kind === "tree") {\n')
r('g.strokeStyle = th.water ? "#5a3d22" : "#3f8a3a"; g.lineWidth = PW + 12;','g.strokeStyle = th.water ? "#5a3d22" : th.edge || "#3f8a3a"; g.lineWidth = PW + 12;')
r('  side.sort((a, b) => a[1] - b[1]);\n','  for (let j = side.length - 1; j >= 0; j--) if (lands.some(([x, y, q]) => Math.abs(side[j][0] - x) < q * 1.5 && side[j][1] > y - q * 2.6 && side[j][1] < y + q * .5)) side.splice(j, 1);   // keep the landmarks clear\n  side.sort((a, b) => a[1] - b[1]);\n')
r('  // rose arches over the walk\n','  for (const [x, y, q] of lands.sort((a, b) => a[1] - b[1])) { g.fillStyle = "rgba(8,14,40,.28)"; g.beginPath(); g.ellipse(x, y, q * 1.2, q * .28, 0, 0, TAU); g.fill(); nightProp(g, th.big, x, y, q, rnd); }\n  // rose arches over the walk\n')
r('  // beds, bushes and trees in the open ground (drawn back to front)\n','  if (th.sky2) nightSky(g, th.sky2, W, H, rnd);\n  // beds, bushes and trees in the open ground (drawn back to front)\n')
# gates and gifts on the night levels follow the same rhythm as Levels 1-1000
r('focus: "", reward: 0, open4: false','focus: "", reward: n % 25 === 0 ? 2 : n % 5 === 0 ? 1 : 0, open4: false')
r('function showHome() {\n',"""const nightDue = () => (save.stars[999] || 0) > 0 && !save.nightSeen;          // Level 1000 is won, the film hasn't been watched yet
const nightOpen = () => !!save.nightSeen || (save.unlocked > 1000 && !nightDue());
const gardensShown = () => nightOpen() ? PLAN_GARDENS.length : 20;
let revealNight = false;
function nightMusic() { revealNight = false; nightHold = false; bgmPick(1000); music(soundOn); }
function nightIntro() {   // the day music stops, the film plays, Close appears at the end
  if (document.getElementById("nightFilm")) return;
  nightHold = true; music(false); clearPraise(); hide(); closeHome(); busy = true;
  const el = document.createElement("div"); el.id = "nightFilm"; el.setAttribute("role", "dialog"); el.setAttribute("aria-label", "The night gardens open");
  el.innerHTML = `<video playsinline webkit-playsinline preload="auto" src="video/night-opens.mp4"></video><div class="nfwait" role="status"><i aria-hidden="true"></i><b>Please wait...</b></div><button class="btn nfclose" hidden>Close</button>`;
  document.body.appendChild(el);
  const v = el.querySelector("video"), cb = el.querySelector(".nfclose"), wt = el.querySelector(".nfwait"), wb = wt.querySelector("b");
  v.muted = !soundOn;
  let last = -1, still = 0, shown = false, needTap = false, sung = false;
  const sing = () => { if (sung) return; sung = true; nightHold = false; bgmPick(1000); music(soundOn); };   // the night music comes in at 18 seconds, once the voice is done
  const canClose = () => { wt.hidden = true; cb.hidden = false; sing(); };
  const start = () => { needTap = false; wb.textContent = "Please wait..."; const p = v.play(); if (p && p.catch) p.catch(e => { if (el.isConnected && cb.hidden && e && e.name === "NotAllowedError") { needTap = true; wb.textContent = "Tap to start"; } }); };   // only a phone that blocks sound until a tap ever asks for one
  el.addEventListener("click", () => { if (needTap) start(); });
  bgmPick(1000); bgmLoad();   // have the night music ready (still silent)
  const beat = () => { if (!el.isConnected) return; if (!shown && v.currentTime > .05) { shown = true; v.classList.add("on"); wt.hidden = true; } if (v.currentTime >= 18) sing(); requestAnimationFrame(beat); };
  requestAnimationFrame(beat);
  const watch = setInterval(() => { if (!el.isConnected) { clearInterval(watch); return; } if (needTap || document.hidden || v.ended) return; if (v.currentTime === last) { if (++still >= (shown ? 12 : 30)) canClose(); } else { still = 0; last = v.currentTime; } }, 1000);   // a film that can't load never traps the player
  v.onended = canClose; v.onerror = canClose;
  const vis = () => { if (document.hidden) v.pause(); else if (!v.ended && !needTap && cb.hidden) start(); };
  document.addEventListener("visibilitychange", vis);
  cb.onclick = () => {
    clearInterval(watch); document.removeEventListener("visibilitychange", vis); v.pause();
    save.nightSeen = 1; save.unlocked = Math.max(save.unlocked, 1001); persist();
    panoramaIntroPlayed = false; panoT0 = null; panoStopped = false; revealNight = true;
    showHome(); el.classList.add("out"); setTimeout(() => el.remove(), 700);
  };
  start();
}
function showHome() {
  if (nightDue()) { nightIntro(); return; }
""")
r('if (nameDue()) { nameWindow(() => startLevel(i, asChallenge)); return; }','if (i >= 1000 && !asChallenge && nightDue()) { nightIntro(); return; }\n  if (nameDue()) { nameWindow(() => startLevel(i, asChallenge)); return; }')
r('  const leaveWin = next => wasCh ? next() : afterRatedMilestone(next);','  const leaveWin = next => !wasCh && nightDue() ? nightIntro() : wasCh ? next() : afterRatedMilestone(next);')
r('id="next">Next level <span>${levelIdx + 2}</span></button>','id="next">${!wasCh && nightDue() ? "Continue ▶" : `Next level <span>${levelIdx + 2}</span>`}</button>')
r('${gi + 1} of ${PLAN_GARDENS.length} · Chapter ${ci + 1} of ${Math.ceil(LEVELS.length / 25)}','${gi + 1} of ${gardensShown()} · Chapter ${ci + 1} of ${gardensShown() * 2}')
r('const last = Math.ceil(LEVELS.length / 25) - 1, cur =','const last = gardensShown() * 2 - 1, cur =')
r('function music(on) {\n','let nightHold = false;   // quiet while the night film and its map journey play\nfunction music(on) {\n  if (nightHold) on = false;\n')
# players who had already finished Level 1000 before the night gardens existed
r('if (save.plan === 1) { save.plan = 2;','if (save.stars && save.stars[999] > 0 && save.unlocked === 1000) save.unlocked = 1001;\nif (save.plan === 1) { save.plan = 2;')
# home map: 4 day panels until the night opens, then all 8
r('gi = Math.floor(next / 50), ch = Math.floor(next / 25);\n  const beds','gi = Math.floor(next / 50), ch = Math.floor(next / 25), full = nightOpen(), NP = full ? 8 : 4, KX = full ? 1 : 17124 / 8580;\n  const beds')
r('${HOME_PANELS.map((src, i) => `<img class="h3pano" alt="" draggable="false" src="${src}" style="left:${i * HOME_PANEL_STEP}%">`).join("")}','${HOME_PANELS.slice(0, NP).map((src, i) => `<img class="h3pano" alt="" draggable="false" src="${src}" style="left:${i * HOME_PANEL_STEP * KX}%;width:${12.683952 * KX}%">`).join("")}')
r('addEdge("end", HOME_PANELS.at(-1))','addEdge("end", HOME_PANELS[NP - 1])')
r('const outbound = 18000 / (.75 * .75 * .5), pause = 250, inbound = 6500 / (.75 * .75 * .5);\n  const introDuration = outbound + pause + inbound;','const reveal = revealNight, lead = reveal ? 4600 : 0;   // reveal: last day garden, across to the first night garden, to the far end, and back\n  const outbound = reveal ? 20000 : 9000 / (.75 * .75 * .5), pause = reveal ? 700 : 250, inbound = reveal ? 7500 : 6500 / (.75 * .75 * .5);\n  const introDuration = lead + outbound + pause + inbound;')
r('center = 0, rightEnd = 0;\n','center = 0, rightEnd = 0, from = 0, dayEnd = 0;\n  const ease = k => { k = Math.min(1, Math.max(0, k)); return k * k * (3 - 2 * k); };\n')
r('    cancelAnimationFrame(homeRaf);\n  };\n  for (const event of','    cancelAnimationFrame(homeRaf);\n    if (revealNight) nightMusic();\n  };\n  for (const event of')
r('    const elapsed = now - introStart;\n','    const elapsed = now - introStart - lead;\n    if (elapsed < 0) { sc.scrollLeft = dayEnd + (from - dayEnd) * ease((elapsed + lead - 900) / 2900); homeRaf = requestAnimationFrame(animatePanorama); return; }\n')
r('sc.scrollLeft = elapsed < outbound ? rightEnd * elapsed / outbound\n','sc.scrollLeft = elapsed < outbound ? from + (rightEnd - from) * (reveal ? ease(elapsed / outbound) : elapsed / outbound)\n')
r('    if (k < 1) homeRaf = requestAnimationFrame(animatePanorama);\n','    if (k < 1) homeRaf = requestAnimationFrame(animatePanorama); else if (revealNight) nightMusic();\n')
r('vw * 14.380378 *','vw * 14.380378 / KX *')
r('const pin = PANO_POS[gi][2] / 100 * artWidth;','const pin = PANO_POS[gi][2] * KX / 100 * artWidth;')
r('artWidth * .12683952;','artWidth * .12683952 * KX;')
r('      rightEnd = Math.max(0, leftPad + artWidth - vw);\n','      rightEnd = Math.max(0, leftPad + artWidth - vw);\n      if (gi >= 20) { from = Math.min(rightEnd, leftPad + artWidth * 8590 / 17124); center = Math.max(center, from); dayEnd = leftPad + PANO_POS[19][2] / 100 * artWidth - vw / 2; }   // night players rest on the night side; the day gardens are a scroll away\n')
r('lab.innerHTML = PLAN_GARDENS.map(([name], g2) => { const [lx, ly] = PANO_POS[g2];','lab.innerHTML = PLAN_GARDENS.slice(0, full ? 40 : 20).map(([name], g2) => { const ly = PANO_POS[g2][1], lx = PANO_POS[g2][0] * KX;')
r('(() => { const [, , px, py] = PANO_POS[gi];','(() => { const py = PANO_POS[gi][3], px = PANO_POS[gi][2] * KX;')
r('        sc.scrollLeft = 0;\n        homeRaf','        sc.scrollLeft = reveal ? dayEnd : from;\n        homeRaf')
r('        homeRaf = requestAnimationFrame(animatePanorama);\n        return;\n      }\n','        homeRaf = requestAnimationFrame(animatePanorama);\n        return;\n      }\n      if (revealNight) nightMusic();\n')
r('.h3edge{position:absolute;','''#nightFilm{position:fixed;inset:0;z-index:99990;background:#140c30;display:grid;place-items:center;overflow:hidden;transition:opacity .6s}
#nightFilm.out{opacity:0;pointer-events:none}
#nightFilm video{grid-area:1/1;width:min(110vw,56.25vh);width:min(110vw,56.25dvh);aspect-ratio:9/16;display:block;background:#140c30}
#nightFilm video{opacity:0}#nightFilm video.on{opacity:1}
#nightFilm .nfwait{position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);white-space:nowrap;display:flex;align-items:center;gap:14px;padding:22px 30px;border-radius:24px;background:#fff8ec;color:#7a3a52;font:800 24px/1.2 var(--body);box-shadow:0 0 0 4px #f3b6cc,0 12px 36px rgba(0,0,0,.45)}
#nightFilm .nfwait i{width:30px;height:30px;border-radius:50%;border:5px solid #f3b6cc;border-top-color:#e8467e;animation:nfspin 1s linear infinite}
@keyframes nfspin{to{transform:rotate(360deg)}}
#nightFilm .nfclose{position:absolute;left:50%;transform:translateX(-50%);bottom:calc(28px + env(safe-area-inset-bottom) + var(--navb,0px));min-width:220px;width:auto;font-size:22px;min-height:60px;margin:0}
#nightFilm [hidden]{display:none}
.h3edge{position:absolute;''')
r('      gardenPromo(el);\n','      if (!nightDue()) gardenPromo(el);\n')
# first win of Level 1000: only Continue and Share
r('    <div class="wgrid">\n','    <div class="wgrid${!wasCh && nightDue() ? " wfirst" : ""}">\n')
r('#nightFilm{position:fixed;','.wgrid.wfirst #wGarden,.wgrid.wfirst #wHome,.wgrid.wfirst #again{display:none}.wgrid.wfirst #wShare{grid-column:1/-1}\n#nightFilm{position:fixed;')

# NIGHT_MUSH: the luminous mushroom. 3 hits (a match beside it or a power-up = 1 hit each), then it bursts into 3 random power-ups
r('"SHEBGWF".includes(ch)','"SHEBGWFM".includes(ch)')
r('ch === "H" || ch === "B" ? 2 : ch === "W" ? 3 : 0','ch === "H" || ch === "B" ? 2 : ch === "W" || ch === "M" ? 3 : 0')
r('tongues = []; frogBusy = {}; frogSwell = {};\n','tongues = []; frogBusy = {}; frogSwell = {}; pendingMush = []; spores = []; sporeShow = null;\n')
r('function damageGround(r, c, d) {\n',"""let pendingMush = [], spores = [], sporeShow = null;
async function scatterSpores() {   // each burst mushroom throws 3 sparks that turn flowers into power-ups: 5% rainbow, 10% a frog, otherwise line flower, bouquet or bee
  const list = pendingMush.splice(0); if (!list.length) return;
  if (inShower && (showerSkip || showerCalm)) return;
  const used = new Set(), jobs = [], ports = new Set((L.portals || []).flatMap(([a, b, x, y]) => [a * COLS + b, x * COLS + y]));
  let frogs = groundType.flat().filter(x => x === "F").length;
  for (const [r0, c0] of list) for (let i = 0; i < 3; i++) {
    const free = []; eachPiece((p, r, c) => { if (p.type === "normal" && !p.frozen && !p.shield && !p.fired && !used.has(r * COLS + c)) free.push([r, c]); });
    if (!free.length) break;
    const roll = Math.random(); let type = roll < .05 ? "bomb" : roll < .15 ? "frog" : ["stripe", "wrap", "bee"][rnd(3)], pool = free;
    if (type === "frog") { pool = inShower || frogs >= 4 ? [] : free.filter(([r, c]) => r > 0 && mask[r - 1][c] === 1 && !(ground[r - 1][c] > 0) && !ports.has(r * COLS + c)); if (pool.length) frogs++; else { type = ["stripe", "wrap", "bee"][rnd(3)]; pool = free; } }
    const far = pool.filter(([r, c]) => ![...used].some(k => Math.abs(Math.floor(k / COLS) - r) + Math.abs(k % COLS - c) < 2));   // spread them out
    const [r, c] = (far.length ? far : pool)[rnd((far.length ? far : pool).length)]; used.add(r * COLS + c); jobs.push({ r0, c0, r, c, type, p: grid[r][c] });
  }
  if (inShower) { await waitForShowerBeat(); if (showerSkip) return; beginShowerEffect(); }
  // the board holds still: flash, sparks fly, the new power-ups land and settle, and only then do flowers fall
  const q8 = inShower ? .6 : 1, fly = 900 * q8; sporeShow = { t0: T(), end: 0 };
  list.forEach(([r, c]) => spores.push({ flash: true, sx: c, sy: r, t0: T(), dur: 650 })); await sleep(260 * q8);
  const all = jobs.map(async (j, i) => {
    await sleep(i * 130 * q8); const s = { sx: j.c0, sy: j.r0, ex: j.c, ey: j.r, t0: T(), dur: fly, frog: j.type === "frog" }; spores.push(s); sfx("star", i % 3);
    await sleep(fly); spores = spores.filter(q => q !== s); spores.push({ flash: true, small: true, sx: j.c, sy: j.r, t0: T(), dur: 420, frog: s.frog }); spores.push({ lit: true, sx: j.c, sy: j.r, t0: T(), frog: s.frog });
    if (grid[j.r][j.c] !== j.p) return;
    if (j.type === "frog") { grid[j.r][j.c] = null; ground[j.r][j.c] = 1; groundType[j.r][j.c] = "F"; burst(j.r, j.c, 3, 12, 1.4); sfx("sting"); popups.push({ x: j.c, y: j.r, text: "A frog!", color: "#2f8f2a", t0: T() }); return; }
    j.p.type = j.type === "stripe" ? (Math.random() < .5 ? "stripeH" : "stripeV") : j.type; if (j.type === "bomb") j.p.color = -1;
    j.p.pop = T(); sparkleAt(j.r, j.c, j.type === "bomb" ? 22 : 12); sfx("create");
  });
  await Promise.all(all); await sleep(1000 * q8);   // the new power-ups shine for a second while the rest of the board stays dim
  sporeShow.end = T(); await sleep(480 * q8); spores = []; sporeShow = null;
}
function mushHit(r, c) {
  if (!(ground[r][c] > 0)) return;
  ground[r][c]--; score += 60; burst(r, c, 2, 7, 1);
  if (ground[r][c] > 0) { crackT[r * COLS + c] = T(); sfx("crack"); return; }
  groundType[r][c] = 0; pendingMush.push([r, c]); score += 500;
  fxRing(r, c, 1, 2); burst(r, c, 2, 18, 2.2); burst(r, c, 4, 12, 1.6); sfx("boom"); shake(7); haptic("boom");
  popups.push({ x: c, y: r, text: "Boom!", color: "#c48a00", t0: T() });
}
function damageGround(r, c, d) {
  if (groundType[r] && groundType[r][c] === "M") return mushHit(r, c);
""")
r('    soilHits.forEach((n, k) => damageGround(','    soilHits.forEach((n, k) => { const y = Math.floor(k / COLS), x = k % COLS; if (groundType[y][x] === "M") { soilHits.delete(k); for (let i = 0; i < n; i++) mushHit(y, x); } });\n    soilHits.forEach((n, k) => damageGround(')
r("    if (pendingBees.length) await releaseBees();   // a broken hive","    if (pendingMush.length) await scatterSpores();\n    if (pendingBees.length) await releaseBees();   // a broken hive")
r('    else if (ty === "F") drawFrog(r, c, S, t, sh);','    else if (ty === "F") drawFrog(r, c, S, t, sh);\n    else if (ty === "M") drawMush(r, c, S, t, sh, hp);')
r('const FROG_SHEET = new Image();',"""const sparkCache = {};
function haloSprite(frog, rays) {   // clear in the middle so the power-up itself stays sharp
  const id = "h" + (frog ? 1 : 0) + (rays ? "r" : ""); if (sparkCache[id]) return sparkCache[id];
  const N = 256, cv = document.createElement("canvas"); cv.width = cv.height = N; const g = cv.getContext("2d"), a = frog ? "170,255,110" : "255,238,120", b = frog ? "70,220,40" : "255,190,20"; g.translate(N / 2, N / 2);
  if (rays) { for (let i = 0; i < 8; i++) { g.rotate(TAU / 8); const q = g.createLinearGradient(N * .2, 0, N * .48, 0); q.addColorStop(0, `rgba(${a},0)`); q.addColorStop(.3, `rgba(${a},.9)`); q.addColorStop(1, `rgba(${b},0)`); g.fillStyle = q; g.beginPath(); g.moveTo(N * .2, -N * .035); g.lineTo(N * .48, 0); g.lineTo(N * .2, N * .035); g.fill(); } return (sparkCache[id] = cv); }
  const q = g.createRadialGradient(0, 0, 0, 0, 0, N / 2); q.addColorStop(0, `rgba(${a},.12)`); q.addColorStop(.3, `rgba(${a},.2)`); q.addColorStop(.43, "rgba(255,255,235,.95)"); q.addColorStop(.5, `rgba(${a},.9)`); q.addColorStop(.68, `rgba(${b},.45)`); q.addColorStop(1, `rgba(${b},0)`);
  g.fillStyle = q; g.beginPath(); g.arc(0, 0, N / 2, 0, TAU); g.fill(); return (sparkCache[id] = cv);
}
function sparkSprite(frog) {   // a bright star-shaped spark with a wide glow
  const id = frog ? 1 : 0; if (sparkCache[id]) return sparkCache[id];
  const N = 192, cv = document.createElement("canvas"); cv.width = cv.height = N; const g = cv.getContext("2d"); g.translate(N / 2, N / 2);
  const [a, b] = frog ? ["150,255,90", "60,210,30"] : ["255,236,110", "255,180,0"], q = g.createRadialGradient(0, 0, 0, 0, 0, N / 2);
  q.addColorStop(0, "rgba(255,255,255,1)"); q.addColorStop(.16, "rgba(255,255,240,1)"); q.addColorStop(.3, `rgba(${a},.95)`); q.addColorStop(.55, `rgba(${b},.45)`); q.addColorStop(1, `rgba(${b},0)`);
  g.fillStyle = q; g.beginPath(); g.arc(0, 0, N / 2, 0, TAU); g.fill();
  g.fillStyle = "rgba(255,255,255,.95)"; g.beginPath(); for (let i = 0; i < 8; i++) { const w = i / 8 * TAU, l = N * (i %% 2 ? .07 : .47); g.lineTo(Math.cos(w) * l, Math.sin(w) * l); } g.closePath(); g.fill();
  return (sparkCache[id] = cv);
}
const MUSH_SHEET = new Image(); MUSH_SHEET.src = "%s"; const mushCache = {};
function mushSprite(f, hp, px) {   // 1.4 tiles wide, so the yellow glow can spill past the edges
  const id = f + "/" + hp + "/" + px; if (mushCache[id]) return mushCache[id];
  const W = Math.round(px * 1.4), cv = document.createElement("canvas"), n = 144; cv.width = cv.height = W; if (!MUSH_SHEET.complete || !MUSH_SHEET.naturalWidth) return cv;
  const g = cv.getContext("2d"), s = px * .88, o = (W - s) / 2, put = () => g.drawImage(MUSH_SHEET, f %% 5 * n, Math.floor(f / 5) * n, n, n, o, o, s, s); g.imageSmoothingQuality = "high";
  g.shadowColor = "rgba(255,214,40,1)"; g.shadowBlur = px * .2; put(); put(); g.shadowBlur = px * .11; put(); put(); put(); g.shadowColor = "rgba(255,240,130,.95)"; g.shadowBlur = px * .04; put(); g.shadowColor = "transparent"; put();
  const crack = pts => { for (const [col, w] of [["rgba(255,245,170,.95)", .075], ["#2a1150", .036]]) { g.strokeStyle = col; g.lineWidth = px * w; g.lineCap = g.lineJoin = "round"; g.beginPath(); pts.forEach(([a, b], i) => i ? g.lineTo(o + a * s, o + b * s) : g.moveTo(o + a * s, o + b * s)); g.stroke(); } };
  if (hp < 3) crack([[.5, .04], [.44, .17], [.55, .27], [.47, .42]]);
  if (hp < 2) { crack([[.2, .2], [.31, .27], [.27, .38], [.37, .46]]); crack([[.82, .22], [.71, .28], [.77, .4], [.66, .47]]); crack([[.44, .66], [.52, .76], [.46, .9]]); }
  return (mushCache[id] = cv);
}
function drawMush(r, c, S, t, sh, hp) {
  const k = (t / (hp === 1 ? 55 : 95) + (r * 7 + c * 3) * 2) %% 24, f = Math.round(reduceMotion ? 0 : k < 12 ? k : 24 - k), z = 1 + (reduceMotion ? 0 : Math.sin(t / (hp === 1 ? 130 : 420) + c) * (hp === 1 ? .035 : .018));
  const W = S * 1.4 * z; ctx.drawImage(mushSprite(Math.min(12, f), hp, Math.round(S * DPR)), (c + .5) * S + sh - W / 2, (r + .5) * S - W / 2, W, W);
}
const FROG_SHEET = new Image();""" % uri('mush-sheet.webp'))
r('  for (const q of tongues) {   // NIGHT_PATCH','''  if (sporeShow) {   // the board dims a little so the sparks shine
    const a = Math.min(1, (t - sporeShow.t0) / 220) * (sporeShow.end ? Math.max(0, 1 - (t - sporeShow.end) / 450) : 1) * .5;
    const lit = new Set(spores.filter(q => q.lit).map(q => q.sy * COLS + q.sx));
    if (a > .01) { ctx.fillStyle = `rgba(6,10,34,${a.toFixed(3)})`; for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) if (mask[r][c] > 0 && !lit.has(r * COLS + c)) ctx.fillRect(c * S, r * S, S, S); }
  }
  for (const q of spores) {   // sparks flying out of a burst mushroom
    const orb = sparkSprite(q.frog), put = (x, y, w, al, rot = 0) => { ctx.save(); ctx.globalAlpha = Math.max(0, Math.min(1, al)); ctx.translate(x, y); if (rot) ctx.rotate(rot); ctx.drawImage(orb, -w / 2, -w / 2, w, w); ctx.restore(); };
    if (q.lit) {   // a landed power-up: pulsing halo with a slow turning star behind its edges
      const on = Math.min(1, (t - q.t0) / 160) * (sporeShow && sporeShow.end ? Math.max(0, 1 - (t - sporeShow.end) / 450) : 1), b = .5 + .5 * Math.sin((t - q.t0) / 95), w = S * (2.15 + b * .5);
      ctx.save(); ctx.globalAlpha = on * (.8 + b * .2); ctx.translate((q.sx + .5) * S, (q.sy + .5) * S); ctx.drawImage(haloSprite(q.frog), -w / 2, -w / 2, w, w); ctx.rotate((t - q.t0) / 700); ctx.drawImage(haloSprite(q.frog, true), -w * .62, -w * .62, w * 1.24, w * 1.24); ctx.restore(); continue;
    }
    if (q.flash) { const k = Math.min(1, (t - q.t0) / q.dur), w = S * (q.small ? 1.2 + k * 1.6 : 1.6 + k * 4); put((q.sx + .5) * S, (q.sy + .5) * S, w, (1 - k) * 1.1, k); continue; }
    const at = u => { const e = u < .5 ? 2 * u * u : 1 - (2 - 2 * u) * (2 - 2 * u) / 2; return [(q.sx + .5 + (q.ex - q.sx) * e) * S, (q.sy + .5 + (q.ey - q.sy) * e) * S - Math.sin(u * Math.PI) * S * 1.5]; };
    const u = Math.min(1, Math.max(0, (t - q.t0) / q.dur));
    for (let i = 12; i >= 1; i--) { const v = u - i * .028; if (v <= 0) continue; const [x, y] = at(v); put(x, y, S * (1.15 - i * .07), .75 - i * .055); }
    const [x, y] = at(u); put(x, y, S * (1.75 + Math.sin(t / 45) * .22), 1, t / 260); put(x, y, S * 1.05, 1, -t / 200);
  }
  for (const q of tongues) {   // NIGHT_PATCH''')
r('''  frog: () => `<div class="legend">''','''  mush: () => `<div class="legend"><img alt="" style="transform:scale(1.35)" src="${mushSprite(0, 3, 160).toDataURL()}"><div><b>Glowing mushroom:</b> hit it <b>3 times</b> with matches beside it or power-ups. It bursts into <b>3 power-ups</b>, but sometimes a frog jumps out!</div></div>`,
  frog: () => `<div class="legend">''')
r('let firstFrog = true;','let firstFrog = true, firstMush = true;')
r('intro: frog && firstFrog ? "frog" : null,','intro: frog && firstFrog ? "frog" : lay.includes("M") && firstMush ? "mush" : null,')
r('    if (frog) firstFrog = false;\n','    if (frog) firstFrog = false; if (lay.includes("M")) firstMush = false;\n')
# Android Back during the Level 1000 film: use its Close button once it is there, otherwise stay in the film
r('window.FlowerFeverBack = function () {\n','window.FlowerFeverBack = function () {\n  const nf = document.getElementById("nightFilm"); if (nf) { const b = nf.querySelector(".nfclose"); if (b && !b.hidden) b.click(); return true; }\n')
# iOS 15 / older WebViews have no roundRect on canvas paths: add one so boards still draw with round corners
RR='''<script>(function () {
  function rr(x, y, w, h, r) {
    r = r === undefined ? 0 : r; if (!Array.isArray(r)) r = [r];
    r = r.map(function (v) { return v && typeof v === "object" ? (+v.x || 0) : (+v || 0); });
    var a = r.length === 1 ? [r[0], r[0], r[0], r[0]] : r.length === 2 ? [r[0], r[1], r[0], r[1]] : r.length === 3 ? [r[0], r[1], r[2], r[1]] : r.slice(0, 4);
    if (w < 0) { x += w; w = -w; } if (h < 0) { y += h; h = -h; }
    var e = 1e-9, f = Math.min(1, w / Math.max(a[0] + a[1], e), w / Math.max(a[3] + a[2], e), h / Math.max(a[0] + a[3], e), h / Math.max(a[1] + a[2], e));
    a = a.map(function (v) { return Math.max(0, v * f); });
    this.moveTo(x + a[0], y); this.arcTo(x + w, y, x + w, y + h, a[1]); this.arcTo(x + w, y + h, x, y + h, a[2]);
    this.arcTo(x, y + h, x, y, a[3]); this.arcTo(x, y, x + w, y, a[0]); this.closePath();
  }
  [window.CanvasRenderingContext2D, window.Path2D, window.OffscreenCanvasRenderingContext2D].forEach(function (C) {
    if (C && C.prototype && !C.prototype.roundRect) C.prototype.roundRect = rr;
  });
})();</script>
'''
r('<head>\n','<head>\n'+RR)
p.write_text(s,encoding='utf-8');print('night levels, frog, map and music added')
