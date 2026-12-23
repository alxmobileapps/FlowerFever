"""Polish batch (Dec 2026):
- The level map shows the move to the new level: a pin hops from the last level seen on the map to the new one.
- Home: logo ~13% smaller; left/right arrows on the garden panorama; the current dot of the 5-win track is solid
  pink with a white number, thicker lines between dots; the hearts sit on the right of the Play button; the ad
  button says "+1 💎"; a finished Weekly Challenge is green; small texts ~17% larger; color coding (Play pink,
  rewards golden, Choose a Level sky blue, My Garden green, Friends' Gardens lavender); illustrated Friends icon.
Runs after patch-level-top.py (edits the final page)."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "POLISH_PATCH" in src: print("polish already applied"); raise SystemExit(0)
def rep(a, b, count=1):
    global src
    if src.count(a) != count: raise SystemExit(f"patch-polish: anchor found {src.count(a)}x, wanted {count}: " + a[:80])
    src = src.replace(a, b)

# ---------- home ----------
rep('<div class="h3labels"></div></div></div></div></div>',
    '<div class="h3labels"></div></div></div></div><button class="h3arr l" aria-label="Scroll the garden left">‹</button><button class="h3arr r" aria-label="Scroll the garden right">›</button></div>')
rep('''  document.body.appendChild(el);
  const back = () => showHome(), lab = el.querySelector(".h3labels");''', '''  document.body.appendChild(el);
  el.querySelectorAll(".h3arr").forEach(a => a.onclick = () => { const s = el.querySelector(".h3scroll"); s.scrollBy({ left: (a.classList.contains("l") ? -.6 : .6) * s.clientWidth, behavior: "smooth" }); });
  const back = () => showHome(), lab = el.querySelector(".h3labels");''')
rep('>▶ +${AD_GEMS}</button>', '>▶ +${AD_GEMS} 💎</button>', 2)
rep('<button class="h3row h3week h3half" id="nWeek">', '<button class="h3row h3week h3half${save.weekly === weekKey() ? " done" : ""}" id="nWeek">')
rep('<b class="h3fr" aria-hidden="true">👥</b>', '<img class="h3fr h3frimg" alt="" src="ui/friends.webp">')

# ---------- after a win: Continue -> level map, stars appear, the player's pin walks to the next level, Play ----------
rep('`Next level <span>${levelIdx + 2}</span>`', '"Continue ▶"')
rep('const n = el.querySelector("#next"); if (n) n.onclick = () => leaveWin(() => startLevel(levelIdx + 1));',
    'const n = el.querySelector("#next"); if (n) n.onclick = () => leaveWin(() => (!wasCh && !nightDue() ? mapAfterWin(levelIdx) : startLevel(levelIdx + 1)));   // POLISH_PATCH')
rep("  const want = explicit ? (page === Math.floor(cur / 25) ? cur : page * 25 + 12) : levelIdx;",
    "  const winAt = mapWin; mapWin = null;   // POLISH_PATCH: opened by Continue after a win\n  const want = winAt != null ? winAt : explicit ? (page === Math.floor(cur / 25) ? cur : page * 25 + 12) : levelIdx;")
rep("  scrollTo(Math.min(want, cur)); header();\n", "  scrollTo(Math.min(want, cur)); header();\n  if (winAt != null) mapWinAnim(el, sc, winAt);   // POLISH_PATCH\n")
rep("function showMap(onClose, page) {", r"""let mapWin = null;
function mapAfterWin(i) { mapWin = i; showMap(() => showHome(), Math.floor(i / 25)); }
function mapWinAnim(el, sc, won) {
  const node = i => el.querySelector(`.mn[data-i="${i}"]`), w = node(won), nx = won + 1 < LEVELS.length ? node(won + 1) : null;
  if (!w) return;
  const stars = [...w.querySelectorAll(".mstars i")], title = w.querySelector(".mtitle"), timers = [];
  stars.forEach(s => s.classList.add("pend")); if (title) title.classList.add("pend");
  if (nx) nx.classList.add("pre");
  const mv = el.querySelector(".mscene");
  const bar = document.createElement("div"); bar.className = "mwinbar";
  bar.innerHTML = `<button class="mskip">Skip ⏭</button>${nx ? `<button class="btn mplay" hidden>▶ Play Level ${won + 2}</button>` : ""}`;
  mv.appendChild(bar);
  const skipB = bar.querySelector(".mskip"), playB = bar.querySelector(".mplay");
  const at = b => { const r = b.getBoundingClientRect(), s = sc.getBoundingClientRect(); return [r.left - s.left + r.width / 2, r.top - s.top + sc.scrollTop + r.height / 2]; };
  const hop = document.createElement("div"); hop.className = "mhop"; hop.setAttribute("aria-hidden", "true");
  hop.innerHTML = '<svg viewBox="0 0 40 52"><path d="M20 51C20 51 3 31 3 19a17 17 0 0 1 34 0c0 12-17 32-17 32z" fill="#e8467e" stroke="#fff" stroke-width="3"/><circle cx="20" cy="19" r="7.5" fill="#fff"/><circle cx="20" cy="19" r="3.6" fill="#ffd23a"/></svg>';
  const place = b => { const [x, y] = at(b); hop.style.left = x + "px"; hop.style.top = y + "px"; };
  place(w); sc.appendChild(hop);
  let done = false;
  const later = (ms, f) => timers.push(setTimeout(() => { if (el.isConnected && !done) f(); }, ms));
  const ready = () => {
    done = true; timers.forEach(clearTimeout); el.querySelectorAll(".mzoom").forEach(x => x.remove());
    stars.forEach(s => s.classList.remove("pend")); if (title) title.classList.remove("pend");
    if (nx) { place(nx); nx.classList.remove("pre"); }
    setTimeout(() => hop.remove(), 50);
    skipB.remove(); if (playB) { playB.hidden = false; playB.focus(); }
  };
  skipB.onclick = ready;
  if (playB) playB.onclick = () => nx.click();
  // a close-up in the middle of the map: big level disc, the stars slam in one by one, then the title with confetti; then it flies into the level
  const nOn = stars.filter(s => s.classList.contains("on")).length, tl = title ? title.textContent.trim() : "", tk = title ? ([...title.classList].find(c => /^t[0-9]$/.test(c)) || "") : "";
  const z = document.createElement("div"); z.className = "mzoom";
  z.innerHTML = `<div class="mzin"><div class="mzstars">${[1, 2, 3].map(k => `<i class="${k <= nOn ? "on" : ""}">★</i>`).join("")}</div><div class="mzdisc">${won + 1}</div>${tl ? `<div class="mztitle ${tk}">${tl}!</div>` : ""}</div>`;
  mv.appendChild(z);
  const burst = (e, n, col) => { const zr = z.getBoundingClientRect(), r = e.getBoundingClientRect(), cx = r.left + r.width / 2 - zr.left, cy = r.top + r.height / 2 - zr.top;
    for (let k = 0; k < n; k++) { const d = document.createElement("i"), a = Math.random() * 6.283, v = 60 + Math.random() * (col ? 70 : 150);
      d.className = "mzp" + (col ? " st" : ""); d.textContent = col ? "★" : ""; d.style.left = cx + "px"; d.style.top = cy + "px";
      d.style.setProperty("--dx", Math.cos(a) * v + "px"); d.style.setProperty("--dy", Math.sin(a) * v + "px");
      d.style.background = col ? "none" : ["#ff5c9a", "#ffd23a", "#6fd3ff", "#8ee07a", "#b98cff"][k % 5]; if (col) d.style.color = col;
      z.appendChild(d); setTimeout(() => d.remove(), 900); } };
  const zs = [...z.querySelectorAll(".mzstars i")];
  let t = 550;
  zs.forEach(s => { later(t, () => { s.classList.add("in"); if (s.classList.contains("on")) { burst(s, 9, "#ffc928"); try { sfx("create"); haptic("swap"); } catch (e) {} } }); t += 450; });
  if (tl) { t += 200; later(t, () => { const e = z.querySelector(".mztitle"); e.classList.add("in"); burst(e, 28); try { sfx("create"); haptic("swap"); } catch (e2) {} }); t += 1300; } else t += 500;
  later(t, () => {
    const zi = z.querySelector(".mzin"), d = z.querySelector(".mzdisc").getBoundingClientRect(), r = w.getBoundingClientRect();
    zi.style.transform = `translate(${r.left + r.width / 2 - (d.left + d.width / 2)}px,${r.top + r.height / 2 - (d.top + d.height / 2)}px) scale(.3)`; z.classList.add("out");
  });
  t += 560;
  later(t, () => { z.remove(); stars.forEach(s => { s.classList.remove("pend"); s.classList.add("popin"); }); if (title) { title.classList.remove("pend"); title.classList.add("stamp"); } });
  t += 450;
  if (!nx) { later(t, ready); return; }
  later(t, () => {
    sc.scrollTo({ top: Math.max(0, at(nx)[1] - sc.clientHeight * .55), behavior: "smooth" });
    hop.classList.add("jump"); place(nx);
  });
  later(t + 560, () => { nx.classList.remove("pre"); nx.classList.add("arrive"); hop.classList.add("gone"); });
  later(t + 1300, ready);
}
function showMap(onClose, page) {""")

# ---------- styles ----------
rep("</head>", """<style>/* POLISH_PATCH */
.h3top .h3name{font-size:calc(130 * var(--u))!important}
.h3top{height:calc(160 * var(--u))!important}
.h3arr{position:absolute;top:50%;z-index:3;width:calc(78 * var(--u));height:calc(78 * var(--u));margin-top:calc(-39 * var(--u));border:0;border-radius:50%;background:rgba(255,255,255,.82);color:#c11d5c;font:800 calc(60 * var(--u))/1 sans-serif;padding:0 0 calc(8 * var(--u));box-shadow:0 calc(3 * var(--u)) calc(10 * var(--u)) rgba(0,0,0,.18);animation:h3arr 1.4s ease-in-out 3}
.h3arr.l{left:calc(14 * var(--u))}.h3arr.r{right:calc(14 * var(--u))}
@keyframes h3arr{50%{transform:scale(1.12)}}
.h3dots i.now{background:linear-gradient(180deg,#ff6fa3,#e8467e)!important;color:#fff!important;box-shadow:0 0 0 calc(6 * var(--u)) #ffd0e1,0 calc(5 * var(--u)) calc(12 * var(--u)) rgba(232,70,126,.4)!important}
.h3dots b{height:calc(9 * var(--u))!important;border-radius:calc(5 * var(--u))}
.h3lives{left:auto!important;right:calc(26 * var(--u))!important}
.h3gt span,.h3week>.h3gt span{font-size:calc(35 * var(--u))!important}
.h3gift{background:radial-gradient(120% 140% at 50% 0%,#fff,#fff4d6)!important;box-shadow:0 0 0 calc(4 * var(--u)) #fff,0 calc(8 * var(--u)) 0 calc(4 * var(--u)) #f2c94c!important}
.h3gift .h3collect{background:linear-gradient(180deg,#ffd970,#f0a92b)!important;color:#5a3400!important;box-shadow:inset 0 calc(3 * var(--u)) 0 rgba(255,255,255,.55),0 calc(7 * var(--u)) 0 #b87412!important}
.h3week.done{box-shadow:inset 0 calc(-4 * var(--u)) 0 #cdeccf,0 calc(9 * var(--u)) 0 #8fd39a!important}
.h3week.done>.h3gt span{color:#2f8a3e!important;font-weight:800}
.h3week.done .h3wgo{background:linear-gradient(180deg,#6ad879,#2f9a3e)!important;color:#fff!important}
#nMap{box-shadow:inset 0 calc(-4 * var(--u)) 0 #d6ecfb,0 calc(9 * var(--u)) 0 #9fd0f5!important}#nMap i{color:#2f8fd6!important}
#nGarden{box-shadow:inset 0 calc(-4 * var(--u)) 0 #d8f0d3,0 calc(9 * var(--u)) 0 #a3d99c!important}#nGarden i{color:#3f9a3e!important}#nGarden em{background:#e2f5de!important;color:#2f7a33!important}
#nFriends{box-shadow:inset 0 calc(-4 * var(--u)) 0 #e9e0fb,0 calc(9 * var(--u)) 0 #c9b6f2!important}#nFriends i{color:#8a63d2!important}#nFriends em{background:#eee6fd!important;color:#6a45b8!important}
.h3frimg{width:calc(104 * var(--u))!important;height:calc(104 * var(--u));object-fit:contain}
.mhop{position:absolute;z-index:6;width:40px;height:52px;margin:-64px 0 0 -20px;pointer-events:none;transition:left .46s cubic-bezier(.4,0,.2,1),top .46s cubic-bezier(.4,0,.2,1),opacity .35s;filter:drop-shadow(0 3px 3px rgba(0,0,0,.3))}
.mhop svg{width:100%;height:100%;display:block}
.mhop.jump svg{animation:mhopj .46s ease-out}
@keyframes mhopj{0%{transform:translateY(0)}45%{transform:translateY(-26px) scale(1.06)}100%{transform:translateY(0)}}
.mhop.gone{opacity:0}
.mn.pre{box-shadow:none!important}.mn.pre .pin{opacity:0}
.mn.bump{animation:mnbump .3s ease-out}
@keyframes mnbump{50%{transform:translate(-50%,-56%) scale(1.12)}}
.mn.arrive{animation:mnarrive .8s cubic-bezier(.3,1.6,.5,1)}.mn.arrive .pin{animation:mnpin .8s ease-out}
@keyframes mnarrive{0%{transform:translate(-50%,-56%) scale(.8)}60%{transform:translate(-50%,-56%) scale(1.18)}100%{transform:translate(-50%,-56%) scale(1)}}
@keyframes mnpin{0%{opacity:0;transform:translate(-50%,10px)}100%{opacity:1;transform:translate(-50%,0)}}
.mn .mstars i.pend{opacity:0;transform:scale(0)}
.mn .mstars i.popin{animation:mstarpop .45s cubic-bezier(.3,1.8,.5,1)}
@keyframes mstarpop{0%{opacity:0;transform:scale(0) rotate(-40deg)}100%{opacity:1;transform:scale(1)}}
.mn .mtitle.pend{opacity:0}
.mn .mtitle.stamp{animation:mtstamp .6s cubic-bezier(.3,1.6,.5,1)}
@keyframes mtstamp{0%{opacity:0;transform:translateX(-50%) rotate(-4deg) scale(2.4)}100%{opacity:1;transform:translateX(-50%) rotate(-4deg) scale(1)}}
.mwinbar{position:absolute;left:0;right:0;bottom:16px;z-index:8;display:flex;justify-content:center;pointer-events:none}
.mwinbar>*{pointer-events:auto}
.mskip{position:absolute;right:14px;bottom:0;border:0;border-radius:999px;padding:10px 18px;background:rgba(255,255,255,.92);color:#7a3a55;font:800 17px/1 var(--body);box-shadow:0 3px 10px rgba(0,0,0,.22)}
.mplay{min-width:68%;font-size:22px!important;padding:16px 24px!important;animation:mplayin .45s cubic-bezier(.3,1.6,.5,1)}
@keyframes mplayin{0%{opacity:0;transform:translateY(30px) scale(.9)}100%{opacity:1;transform:none}}
.mzoom{position:absolute;inset:0;z-index:7;display:grid;place-items:center;background:radial-gradient(circle at 50% 45%,rgba(255,240,250,.35),rgba(60,10,40,.62));animation:mzfade .35s ease-out;transition:background .5s;pointer-events:none;overflow:hidden}
.mzoom.out{background:rgba(60,10,40,0)}
@keyframes mzfade{0%{opacity:0}100%{opacity:1}}
.mzin{position:relative;display:flex;flex-direction:column;align-items:center;transition:transform .55s cubic-bezier(.5,0,.6,1),opacity .55s;animation:mzin .5s cubic-bezier(.3,1.5,.5,1)}
.mzoom.out .mzin{opacity:0}
@keyframes mzin{0%{transform:scale(.3);opacity:0}100%{transform:scale(1);opacity:1}}
.mzstars{display:flex;align-items:flex-end;gap:6px;margin-bottom:-14px;z-index:2}
.mzstars i{font:900 62px/1 var(--body);font-style:normal;color:#eadfe5;-webkit-text-stroke:2px #cdb8c3;opacity:.0}
.mzstars i:nth-child(2){font-size:78px;transform:translateY(-14px)}
.mzstars i.in{opacity:1}
.mzstars i.in.on{color:#ffc928;-webkit-text-stroke:2px #b57d00;text-shadow:0 0 18px rgba(255,210,58,.95),0 4px 0 #c98a00;animation:mzslam .5s cubic-bezier(.3,1.7,.5,1)}
.mzstars i:nth-child(2).in.on{animation-name:mzslam2}
@keyframes mzslam{0%{transform:scale(3.2) rotate(-50deg);opacity:0}100%{transform:scale(1) rotate(0);opacity:1}}
@keyframes mzslam2{0%{transform:translateY(-14px) scale(3.2) rotate(50deg);opacity:0}100%{transform:translateY(-14px) scale(1) rotate(0);opacity:1}}
.mzdisc{width:132px;height:132px;border-radius:50%;display:grid;place-items:center;font:900 58px/1 var(--body);color:#fff;background:radial-gradient(circle at 35% 30%,#ffb3d0,#f05c95 60%,#c22f6c);border:7px solid #fff;box-shadow:0 0 0 6px #ffd0e1,0 12px 30px rgba(0,0,0,.35);text-shadow:0 3px 0 #a3265a}
.mztitle{margin-top:14px;font:400 50px/1.25 "Pacifico","Brush Script MT",cursive;color:#fff;-webkit-text-stroke:2px #ff3fae;paint-order:stroke fill;text-shadow:0 0 22px rgba(255,90,180,.95),0 5px 0 #b51d6e;transform:rotate(-5deg);opacity:0;white-space:nowrap}
.mztitle.t3{background:linear-gradient(90deg,#ff5c5c,#ffb13b,#ffe94a,#5fd36b,#4fb6ff,#b07cff);-webkit-background-clip:text;background-clip:text;color:transparent;-webkit-text-stroke:2px #fff}
.mztitle.in{opacity:1;animation:mztstamp .7s cubic-bezier(.3,1.6,.5,1),mztshake .5s .45s ease-in-out}
@keyframes mztstamp{0%{transform:rotate(-5deg) scale(3);opacity:0}100%{transform:rotate(-5deg) scale(1);opacity:1}}
@keyframes mztshake{0%,100%{transform:rotate(-5deg)}25%{transform:rotate(-8deg) translateX(-6px)}75%{transform:rotate(-2deg) translateX(6px)}}
.mzp{position:absolute;width:10px;height:10px;margin:-5px 0 0 -5px;border-radius:3px;animation:mzp .85s cubic-bezier(.2,.7,.4,1) forwards;font-style:normal}
.mzp.st{width:auto;height:auto;font:900 22px/1 var(--body);margin:-11px 0 0 -8px}
@keyframes mzp{0%{transform:translate(0,0) scale(1) rotate(0);opacity:1}100%{transform:translate(var(--dx),var(--dy)) scale(.4) rotate(220deg);opacity:0}}
@media (prefers-reduced-motion:reduce){.h3arr,.mhop.jump svg,.mn.bump,.mn.arrive,.mn.arrive .pin{animation:none}}
</style>
</head>""")
path.write_text(src, encoding="utf-8"); print("polish: logo intro, map hop, home refinements")
