"""Living garden on the home panorama: a light canvas layer over the garden pictures.
Day gardens: butterflies that flap and wander, slow clouds in the sky, sun sparkles and falling petals.
Night gardens: fireflies that glow and fade, twinkling stars. Everything moves with the panorama when it scrolls.
It runs at ~30 frames a second only while the home screen is open and the app is in front, and not at all when
the phone asks for less motion. Runs after patch-polish.py (edits the final page)."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "ALIVE_PATCH" in src: print("living garden already applied"); raise SystemExit(0)
def rep(a, b):
    global src
    if src.count(a) != 1: raise SystemExit("patch-alive: anchor not found: " + a[:80])
    src = src.replace(a, b)

rep('  el.querySelectorAll(".h3arr").forEach(a => a.onclick',
    '  homeAlive(el, full);   // ALIVE_PATCH\n  el.querySelectorAll(".h3arr").forEach(a => a.onclick')
rep("function showHome() {", r'''/* ALIVE_PATCH: butterflies, clouds, sparkles and petals by day; fireflies and stars by night */
function homeAlive(home, full) {
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) return;
  const map = home.querySelector(".h3map"), sc = home.querySelector(".h3scroll"), strip = home.querySelector(".h3strip");
  if (!map || !sc || !strip) return;
  const cv = document.createElement("canvas"); cv.className = "h3alive"; cv.setAttribute("aria-hidden", "true");
  map.insertBefore(cv, sc.nextSibling);
  const g = cv.getContext("2d"), R = Math.random;
  let W = 0, H = 0, dpr = 1, last = 0, raf = 0, t = 0;
  const fit = () => { dpr = Math.min(2, devicePixelRatio || 1); W = map.clientWidth; H = map.clientHeight; cv.width = W * dpr; cv.height = H * dpr; };
  fit();
  const nightX = () => full ? strip.offsetLeft + strip.offsetWidth / 2 : Infinity;   // world x where the night gardens begin
  const isNight = wx => wx >= nightX();
  const items = [], clouds = [], stars = [];
  for (let k = 0; k < 4; k++) clouds.push({ wx: sc.scrollLeft + R() * W * 1.4 - W * .2, y: H * (.05 + R() * .14), s: .7 + R() * .6, v: 4 + R() * 5 });
  for (let k = 0; k < 40; k++) stars.push({ f: R(), y: H * (.03 + R() * .22), p: R() * 6.3, s: .6 + R() * .9 });
  const BF = [["#ff7eb6", "#ffc1dc"], ["#ffd23a", "#fff0a8"], ["#6fb8ff", "#c8e6ff"], ["#ff9a4a", "#ffd2a8"], ["#b98cff", "#e2d2ff"]];
  const spawn = () => {
    const x0 = sc.scrollLeft, wx = x0 + R() * W, night = isNight(wx), n = k => items.filter(i => i.k === k).length;
    if (night) { if (n("fly") < 12) items.push({ k: "fly", wx, y: H * (.35 + R() * .55), vx: (R() - .5) * 10, vy: (R() - .5) * 8, p: R() * 6.3, life: 0, max: 5 + R() * 5 }); return; }
    const r = R();
    if (r < .38 && n("bf") < 3) { const left = R() < .5; items.push({ k: "bf", wx: x0 + (left ? -12 : W + 12), y: H * (.35 + R() * .45), vx: (left ? 1 : -1) * (14 + R() * 14), p: R() * 6.3, c: BF[Math.floor(R() * BF.length)], life: 0, max: 14, s: .8 + R() * .5 }); }
    else if (r < .7 && n("sp") < 6) items.push({ k: "sp", wx, y: H * (.08 + R() * .6), life: 0, max: 1.1 + R() * .6, s: 3 + R() * 4 });
    else if (n("pe") < 4) items.push({ k: "pe", wx, y: -6, vx: 6 + R() * 8, vy: 10 + R() * 8, rot: R() * 6.3, vr: (R() - .5) * 3, life: 0, max: 30, c: R() < .5 ? "#ffb3cf" : "#fff3f7" });
  };
  const cloud = (x, y, s) => {
    g.fillStyle = "rgba(255,255,255,.55)";
    for (const [dx, dy, r] of [[0, 0, 13], [14, -6, 12], [27, 0, 11], [12, 5, 12], [-12, 3, 9]]) { g.beginPath(); g.arc(x + dx * s, y + dy * s, r * s, 0, 6.3); g.fill(); }
  };
  const butterfly = (x, y, i) => {
    const flap = .25 + .75 * Math.abs(Math.sin(t * 11 + i.p)), s = 9 * i.s, dir = i.vx > 0 ? 1 : -1;
    g.save(); g.translate(x, y); g.scale(dir, 1); g.rotate(Math.sin(t * 3 + i.p) * .15);
    for (const side of [-1, 1]) {
      g.save(); g.scale(1, side); g.scale(1, flap);
      g.fillStyle = i.c[0]; g.beginPath(); g.ellipse(-s * .2, -s * .85, s * .75, s * .95, -.5, 0, 6.3); g.fill();
      g.fillStyle = i.c[1]; g.beginPath(); g.ellipse(-s * .55, -s * .45, s * .5, s * .55, -.9, 0, 6.3); g.fill();
      g.restore();
    }
    g.fillStyle = "#4a2a3a"; g.beginPath(); g.ellipse(0, 0, s * .95, s * .2, 0, 0, 6.3); g.fill();
    g.restore();
  };
  const frame = now => {
    if (!home.isConnected) { cancelAnimationFrame(raf); return; }
    raf = requestAnimationFrame(frame);
    if (document.hidden || now - last < 32) return;
    const dt = Math.min(.1, (now - (last || now)) / 1000); last = now; t += dt;
    if (map.clientWidth !== W || map.clientHeight !== H) fit();
    const x0 = sc.scrollLeft, nx = nightX();
    g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, W, H);
    // night stars, only over the night part of the picture
    if (nx - x0 < W) for (const s of stars) {
      const x = s.f * W; if (x0 + x < nx) continue;
      g.globalAlpha = .35 + .65 * Math.abs(Math.sin(t * 1.4 + s.p)); g.fillStyle = "#fffbe0";
      g.beginPath(); g.arc(x, s.y, s.s, 0, 6.3); g.fill();
    }
    g.globalAlpha = 1;
    // clouds drift right over the day part, and come back from the left
    for (const c of clouds) {
      c.wx += c.v * dt; if (c.wx - x0 > W + 40) { c.wx = x0 - 50; c.y = H * (.05 + R() * .14); }
      if (c.wx - x0 < -60) c.wx = x0 + W + 30;
      if (c.wx < nx - 30) cloud(c.wx - x0, c.y, c.s);
    }
    if (R() < dt * (nx - x0 < W / 2 ? 2.2 : 1.1)) spawn();
    for (let n = items.length - 1; n >= 0; n--) {
      const i = items[n]; i.life += dt;
      if (i.life > i.max) { items.splice(n, 1); continue; }
      const fade = Math.min(1, i.life / .6, (i.max - i.life) / .6), x = i.wx - x0;
      if (x < -40 || x > W + 40) { if (i.k !== "bf") items.splice(n, 1); else i.wx += i.vx * dt; continue; }
      g.globalAlpha = Math.max(0, fade);
      if (i.k === "bf") { i.wx += i.vx * dt; i.y += Math.sin(t * 2 + i.p) * 18 * dt; butterfly(x, i.y, i); }
      else if (i.k === "sp") { const k = Math.sin(Math.PI * i.life / i.max), s = i.s * k; g.globalAlpha = k; g.fillStyle = "#fffbe6";
        g.beginPath(); g.moveTo(x, i.y - s * 1.6); g.lineTo(x + s * .35, i.y - s * .35); g.lineTo(x + s * 1.6, i.y); g.lineTo(x + s * .35, i.y + s * .35); g.lineTo(x, i.y + s * 1.6); g.lineTo(x - s * .35, i.y + s * .35); g.lineTo(x - s * 1.6, i.y); g.lineTo(x - s * .35, i.y - s * .35); g.fill(); }
      else if (i.k === "pe") { i.wx += (i.vx + Math.sin(t * 2 + i.rot) * 8) * dt; i.y += i.vy * dt; i.rot += i.vr * dt; if (i.y > H + 8) { items.splice(n, 1); continue; }
        g.save(); g.translate(x, i.y); g.rotate(i.rot); g.fillStyle = i.c; g.beginPath(); g.ellipse(0, 0, 4.5, 2.6, 0, 0, 6.3); g.fill(); g.restore(); }
      else if (i.k === "fly") { i.vx += (R() - .5) * 30 * dt; i.vy += (R() - .5) * 30 * dt; i.vx *= .98; i.vy *= .98; i.wx += i.vx * dt; i.y += i.vy * dt;
        const glow = fade * (.45 + .55 * Math.max(0, Math.sin(t * 2.2 + i.p))); g.globalAlpha = glow;
        const gr = g.createRadialGradient(x, i.y, 0, x, i.y, 9); gr.addColorStop(0, "rgba(240,255,150,1)"); gr.addColorStop(.3, "rgba(200,255,90,.55)"); gr.addColorStop(1, "rgba(200,255,90,0)");
        g.fillStyle = gr; g.beginPath(); g.arc(x, i.y, 9, 0, 6.3); g.fill(); }
    }
    g.globalAlpha = 1;
  };
  raf = requestAnimationFrame(frame);
}
function showHome() {''')
# Top 3 of the level moves from the map to the level start window; tapping a player opens their garden
rep("  mapTop(el, onClose);   // LEVEL_TOP_PATCH\n", "")
rep('    <div class="goals">${goalsHTML(goals, false)}</div>\n    ${first ? legendHTML() : ""}',
    '    <div class="goals">${goalsHTML(goals, false)}</div>\n    ${!challenge && SOC() ? `<div class="stop3" id="sTop" aria-live="polite"></div>` : ""}\n    ${first ? legendHTML() : ""}')
rep('      el.querySelector("#sHome").onclick = showHome;\n      const go = el.querySelector("#go");',
    '      el.querySelector("#sHome").onclick = showHome;\n      startTop(el);   // ALIVE_PATCH\n      const go = el.querySelector("#go");')
rep("function showStart() {", r"""async function startTop(el) {   // ALIVE_PATCH: the level's Top 3 in the start window
  const box = el.querySelector("#sTop"); if (!box) return;
  const i = levelIdx, ch = Math.floor(i / 25);
  let d; try { d = await topChapter(ch); } catch (e) { box.remove(); return; }
  if (!box.isConnected || levelIdx !== i) return;
  const fr = new Set((save.friends || []).map(x => x.p)), l = topClean(d["a" + (i % 25)]).filter(x => !isBlocked(x.p));
  if (!l.length) { box.innerHTML = `<p class="stop3e">🏆 Be the first in this level's Top 3!</p>`; return; }
  box.innerHTML = `<p class="stop3t">🏆 Top 3 on this level</p><div class="stop3r">${l.map((x, r) => {
    const me = x.p === save.pid, f = fr.has(x.p), nm = me ? "You" : f ? x.n : firstName(x.n);
    return `<button class="stp${me ? " me" : ""}" data-r="${r}" ${me ? "disabled" : ""} aria-label="${["1st", "2nd", "3rd"][r]}: ${socEsc(nm)}, ${x.s.toLocaleString()} points${me ? "" : ", visit garden"}"><span class="tpav m${r + 1}${f ? " fr" : ""}">${TOP_SIL}</span><i><b>${socEsc(nm)}</b><small>${x.s.toLocaleString()}</small></i></button>`;
  }).join("")}</div>`;
  box.querySelectorAll(".stp:not(.me)").forEach(b => b.onclick = () => {
    const x = l[+b.dataset.r]; track("top_visit", { rank: +b.dataset.r + 1, from: "start" });
    hide(); busy = false; visitFriend(x.p, () => startLevel(i), null, true);
  });
}
function showStart() {""")
# view-only visits from the Top 3: no auto "add friend", no Water or Gift buttons; if the garden can't be opened, go back
rep("async function visitFriend(pid, back, msgEl) {", "async function visitFriend(pid, back, msgEl, only) {")
rep('  catch (e) { if (msgEl && msgEl.isConnected) msgEl.textContent = socWhy(e); return; }\n  if (!d) { if (msgEl',
    '  catch (e) { if (only) { back(); return; } if (msgEl && msgEl.isConnected) msgEl.textContent = socWhy(e); return; }\n  if (!d && only) { back(); return; }\n  if (!d) { if (msgEl')
rep('  addFriend({ p: pid, n: name, lv: d.lv, glv: d.glv, av: d.av }); persist(); track("friend_visit", {});',
    '  if (!only) { addFriend({ p: pid, n: name, lv: d.lv, glv: d.glv, av: d.av }); persist(); } track("friend_visit", { only: !!only });')
rep('  hide(); showMyGarden(back, null, { pid, name, lv: d.lv || 1, farm: farmFromPublic(g) });',
    '  hide(); showMyGarden(back, null, { pid, name, lv: d.lv || 1, farm: farmFromPublic(g), only: !!only });')
rep('    btns.querySelector("#fBack").onclick = close;\n    if (!done) btns.querySelector("#vWater").onclick = waterIt;',
    '    if (visit.only) { btns.innerHTML = `<button class="btn alt" id="fBack">⬅ Back</button>`; btns.querySelector("#fBack").onclick = close; return; }   // ALIVE_PATCH: Top 3 visit\n    btns.querySelector("#fBack").onclick = close;\n    if (!done) btns.querySelector("#vWater").onclick = waterIt;')
# level map: pages 35% taller so levels sit further apart, and room under Level 1 so the Play button covers nothing
rep('  const size = () => { const h = sc.clientHeight; pgs.forEach(p => p.style.height = h + "px"); visible.forEach(paint); };',
    '  const size = () => { const h = sc.clientHeight * MAP_K; pgs.forEach(p => p.style.height = h + "px"); visible.forEach(paint); };')
rep("const pgEl = b.closest(\".mpage\"), y = pgEl.offsetTop + parseFloat(b.style.top) / 100 * sc.clientHeight - sc.clientHeight * .55;",
    "const pgEl = b.closest(\".mpage\"), y = pgEl.offsetTop + parseFloat(b.style.top) / 100 * pgEl.offsetHeight - sc.clientHeight * .55;")
rep("k = Math.min(pgs.length - 1, Math.max(0, Math.floor(mid / sc.clientHeight)));",
    "k = Math.min(pgs.length - 1, Math.max(0, Math.floor(mid / (sc.clientHeight * MAP_K))));")
rep('  const sc = el.querySelector(".mscroll"), pgs = [...el.querySelectorAll(".mpage")], jump = el.querySelector(".mnav.jump");',
    '  const sc = el.querySelector(".mscroll"), pgs = [...el.querySelectorAll(".mpage")], jump = el.querySelector(".mnav.jump");\n  { const foot = document.createElement("div"); foot.className = "mfoot"; foot.style.background = MAP_THEMES[0].lawn[1]; sc.appendChild(foot); }   // ALIVE_PATCH')
rep("function showMap(onClose, page) {", "const MAP_K = 1.35;   // ALIVE_PATCH: a map page is this many screens tall\nfunction showMap(onClose, page) {")
# back from a player's garden opened on the map: the map opens where it was, not at the current level
rep('    else if (k === "visit") { mapEl.remove(); mapOpen = null; busy = false; track("player_visit", { friend: isFr }); visitFriend(x.p, () => showMap(onClose)); }',
    '    else if (k === "visit") { const mb = mapBackTo(mapEl, onClose); mapEl.remove(); mapOpen = null; busy = false; track("player_visit", { friend: isFr }); visitFriend(x.p, mb); }')
rep("  scrollTo(Math.min(want, cur)); header();\n", "  scrollTo(Math.min(want, cur)); header();\n  if (mapBackTop != null) { sc.scrollTop = mapBackTop; mapBackTop = null; header(); }   // ALIVE_PATCH\n")
rep("const MAP_K = 1.35;", "let mapBackTop = null;\nconst mapBackTo = (mapEl, onClose) => { const sc = mapEl.querySelector('.mscroll'), t = sc ? sc.scrollTop : null; return () => { mapBackTop = t; showMap(onClose); }; };\nconst MAP_K = 1.35;")
# players on the level map: a grey silhouette in place of the first letter of the name
rep('    d.textContent = (firstName(x.name) || "?").charAt(0).toUpperCase();', '    d.innerHTML = TOP_SIL;   // ALIVE_PATCH: silhouette, no initials\n    if (b.classList.contains("cur")) d.classList.add("dn", "cur");')
rep("</head>", "<style>/* ALIVE_PATCH */ .h3alive{position:absolute;inset:0;width:100%;height:100%;z-index:2;pointer-events:none}"
    ".mpl{display:grid;place-items:center;overflow:hidden;padding:0;background:radial-gradient(circle at 35% 30%,#f1ebff,#b8a3ee 60%,#8a6cd8)!important}"
    ".mpl svg{width:92%;height:92%;margin-top:14%}"
    ".mpl{width:26px!important;height:26px!important;border-width:2px!important;z-index:4!important;transform:translate(calc(-50% - 20px + var(--k) * 20px),calc(-50% - 46px))!important}"
    ".mpl.dn{transform:translate(calc(-50% - 20px + var(--k) * 20px),calc(-50% + 50px))!important}.mpl.dn.cur{transform:translate(calc(-50% - 20px + var(--k) * 20px),calc(-50% + 62px))!important}"
    ".mpl.on::after{width:9px!important;height:9px!important;right:-2px!important;bottom:-2px!important}" ".mfoot{height:104px}"
    ".stop3{min-height:52px;margin:6px 0 0}.stop3t,.stop3e{margin:0 0 4px!important;font-weight:800;color:#7a3a55!important;font-size:.8em}"
    ".stop3e{padding-top:14px}.stop3r{display:flex;justify-content:center;gap:6px}"
    ".stp{flex:0 1 33%;min-width:0;display:flex;align-items:center;gap:5px;border:0;background:#fff;border-radius:999px;padding:3px 8px 3px 3px;box-shadow:0 2px 0 #f3d6e2;font-family:inherit;color:#7a3a55;cursor:pointer;text-align:left}"
    ".stp .tpav{flex:none;width:28px;height:28px;border-width:2px;box-shadow:none}.stp i{display:flex;flex-direction:column;min-width:0;font-style:normal;line-height:1.1}"
    ".stp b{font-size:.72em;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.stp small{font-size:.66em;color:#8a5e6e}"
    ".stp.me{opacity:1;cursor:default;box-shadow:0 0 0 2px #ffd23a,0 3px 0 #f3d6e2}"
    ".mpl.fr{background:radial-gradient(circle at 35% 30%,#fff,#ffd3e4 65%,#ff9cc1)!important;border-color:#ff5c9a!important;animation:mtpglow 1.6s ease-in-out infinite}"
    "</style>\n</head>")
path.write_text(src, encoding="utf-8"); print("living garden on the home panorama")
