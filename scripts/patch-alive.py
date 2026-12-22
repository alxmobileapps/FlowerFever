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
# players on the level map: a grey silhouette in place of the first letter of the name
rep('    d.textContent = (firstName(x.name) || "?").charAt(0).toUpperCase();', '    d.innerHTML = TOP_SIL;   // ALIVE_PATCH: silhouette, no initials')
rep("</head>", "<style>/* ALIVE_PATCH */ .h3alive{position:absolute;inset:0;width:100%;height:100%;z-index:2;pointer-events:none}"
    ".mpl{display:grid;place-items:center;overflow:hidden;padding:0;background:radial-gradient(circle at 35% 30%,#fff,#e4dcf7 65%,#bfb0e8)!important}"
    ".mpl svg{width:92%;height:92%;margin-top:14%}"
    ".mpl.fr{background:radial-gradient(circle at 35% 30%,#fff,#ffd3e4 65%,#ff9cc1)!important;border-color:#ff5c9a!important;animation:mtpglow 1.6s ease-in-out infinite}"
    "</style>\n</head>")
path.write_text(src, encoding="utf-8"); print("living garden on the home panorama")
