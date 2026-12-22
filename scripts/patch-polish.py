"""Polish batch (Dec 2026):
- Animated logo (video/logo-intro.mp4, ~4 s) when the app is opened; a tap skips it. The home garden's opening
  pan waits until it is over.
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

# ---------- animated logo when the app opens ----------
rep("<body>\n", '''<body>
<div id="ffSplash" aria-label="Flower Fever"><video id="ffSplashV" muted playsinline webkit-playsinline autoplay preload="auto" src="video/logo-intro.mp4"></video></div>
<script>/* POLISH_PATCH: animated logo on app open; a tap skips it */
(() => {
  const el = document.getElementById("ffSplash"), v = document.getElementById("ffSplashV");
  window.ffSplashOn = true;
  let done = false;
  const end = () => { if (done) return; done = true; window.ffSplashOn = false; el.classList.add("out"); setTimeout(() => el.remove(), 450); };
  v.addEventListener("ended", end);
  v.addEventListener("error", end);
  el.addEventListener("pointerdown", end);
  setTimeout(() => { if (v.paused || v.currentTime === 0) end(); }, 1500);   // the video could not start: go straight on
  setTimeout(end, 5200);
  const p = v.play(); if (p && p.catch) p.catch(end);
})();
</script>
''')
rep("    if (introStart === null) introStart = panoT0 = now;",
    "    if (window.ffSplashOn) { homeRaf = requestAnimationFrame(animatePanorama); return; }   // POLISH_PATCH: wait for the logo\n    if (introStart === null) introStart = panoT0 = now;")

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
    done = true; timers.forEach(clearTimeout);
    stars.forEach(s => s.classList.remove("pend")); if (title) title.classList.remove("pend");
    if (nx) { place(nx); nx.classList.remove("pre"); }
    setTimeout(() => hop.remove(), 50);
    skipB.remove(); if (playB) { playB.hidden = false; playB.focus(); }
  };
  skipB.onclick = ready;
  if (playB) playB.onclick = () => nx.click();
  let t = 500;
  stars.forEach(s => { later(t, () => { s.classList.remove("pend"); s.classList.add("popin"); }); t += 380; });
  if (title) { t += 150; later(t, () => { title.classList.remove("pend"); title.classList.add("stamp"); }); t += 900; }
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
#ffSplash{position:fixed;inset:0;z-index:100000;display:grid;place-items:center;background:radial-gradient(circle at 50% 50%,#086a43 0,#065b3e 31vmin,#064635 47vmin,#03352f 66vmin,#022c28 110vmax);transition:opacity .4s ease}
#ffSplash video{width:min(100vw,100vh);height:min(100vw,100vh);object-fit:cover;-webkit-mask-image:radial-gradient(circle,#000 58%,transparent 71%);mask-image:radial-gradient(circle,#000 58%,transparent 71%)}
#ffSplash.out{opacity:0;pointer-events:none}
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
@media (prefers-reduced-motion:reduce){.h3arr,.mhop.jump svg,.mn.bump,.mn.arrive,.mn.arrive .pin{animation:none}}
</style>
</head>""")
path.write_text(src, encoding="utf-8"); print("polish: logo intro, map hop, home refinements")
