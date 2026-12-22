"""Level Top 3, Rainbow flower on Level 89, and "Watch ad" highlighted after the diamond shop.
1. Every level on the map shows its Top 3 players by score: gold, silver and bronze circles with a grey silhouette
   (no initials). A friend's circle has a glowing pink edge. Tapping one shows the name, the score and only
   "Visit garden" (no add friend, water or gift). Scores are kept in Firestore lvtop/c<chapter> (one document for
   25 levels, fields a0..a24, each a list of up to 3 {p: Player ID, n: name, s: score}), so a map page costs
   1 read per chapter, at most once every 10 minutes. A win writes only when it gets into that level's Top 3.
   Once per player, the best scores already saved on the phone are sent up (players who hid themselves are left out).
2. Level 89 is hard, so it starts with 1 Rainbow flower in a random spot (not in the weekly challenge).
3. A player who taps diamonds (Continue or a lifeline), opens the shop and buys nothing comes back to the window
   with the "Watch ad" button glowing.
Runs after patch-fewer-reads.py (edits the final page)."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "LEVEL_TOP_PATCH" in src: print("level top already applied"); raise SystemExit(0)
def rep(a, b):
    global src
    if src.count(a) != 1: raise SystemExit("patch-level-top: anchor not found: " + a[:80])
    src = src.replace(a, b)

# ---------- 2. Rainbow flower on Level 89 ----------
rep('''    if (best) { best.type = t; if (t === "bomb") best.color = -1; }
  }
}
function placeStarter(kindName) {''', '''    if (best) { best.type = t; if (t === "bomb") best.color = -1; }
  }
  if (levelIdx === 88 && !challenge) {   // RAINBOW_89_PATCH: Level 89 is hard, so it starts with 1 Rainbow flower in a random spot
    const cells = []; eachPiece(p => { if (p.type === "normal" && !p.frozen) cells.push(p); });
    const p = cells[rnd(cells.length)]; if (p) { p.type = "bomb"; p.color = -1; }
  }
}
function placeStarter(kindName) {''')

# ---------- 3. Watch ad glows after the shop was closed with no purchase ----------
rep('''on("#lfFree", "free"); on("#lfGem", "gem"); on("#lfAd", "ad"); on("#lfShop", "shop"); on("#lfNo", null); }));''',
    '''on("#lfFree", "free"); on("#lfGem", "gem"); on("#lfAd", "ad"); on("#lfShop", "shop"); on("#lfNo", null); adGlow(el, "#lfAd"); }));''')
rep('''      const ok = await new Promise(res => showGems(r => res(r), lifePrice()));
      if (!ok) { hide(); busy = false; lastInput = T(); return; }''',
    '''      const ok = await new Promise(res => showGems(r => res(r), lifePrice()));
      if (!ok) { hide(); busy = false; lastInput = T(); if (!adLifeUsed && adLeft("lifeline")) { adGlowNext = true; useBooster(m); } return; }''')
rep('''if ((save.gems || 0) < cost) { showGems(ok => { if (ok) go(); else showLose(true); }, cost); return; }''',
    '''if ((save.gems || 0) < cost) { showGems(ok => { if (ok) go(); else { adGlowNext = true; showLose(true); } }, cost); return; }''')
rep('''      const ga = el.querySelector("#gemAd"); if (ga) ga.onclick = () => earnGemsByAd(() => showLose(true));''',
    '''      adGlow(el, "#more");
      const ga = el.querySelector("#gemAd"); if (ga) ga.onclick = () => earnGemsByAd(() => showLose(true));''')

# ---------- 1. Level Top 3 ----------
rep("  mapPlayers(el, onClose);   // PLAYERS_PATCH", "  mapPlayers(el, onClose);   // PLAYERS_PATCH\n  mapTop(el, onClose);   // LEVEL_TOP_PATCH")
rep("  save.best[levelIdx] = Math.max(prevBest, score);\n",
    "  save.best[levelIdx] = Math.max(prevBest, score);\n  if (!wasCh) lvTopSubmit(levelIdx, score);   // LEVEL_TOP_PATCH\n")
rep("async function mapPlayers(el, onClose) {", r'''/* LEVEL_TOP_PATCH: the Top 3 players of every level, by score */
let adGlowNext = false;
function adGlow(el, sel) { if (!adGlowNext) return; adGlowNext = false; const b = el.querySelector(sel); if (b) b.classList.add("adhi"); }
const TOP_MS = 600000, TOP_MAX = 5e6;
const TOP_SIL = '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8.6" r="4.3" fill="#8b8b8b"/><path d="M3.6 22c.3-5 3.9-8 8.4-8s8.1 3 8.4 8z" fill="#8b8b8b"/></svg>';
let topCache = {};
try { topCache = JSON.parse(localStorage.getItem("ff.top") || "{}") || {}; } catch (e) { topCache = {}; }
const topKeep = () => { try { localStorage.setItem("ff.top", JSON.stringify(topCache)); } catch (e) {} };
const topPhone = t => (String(t).replace(/[\s\-.+()]/g, "").match(/[0-9OoIl|]{7,}/g) || []).some(r => /[0-9]/.test(r));
const topName = n => { n = String(n || "").trim().slice(0, 16); return !n || topPhone(n) || /https?:|www\.|\.com|@/i.test(n) ? "Player" : n; };
const topClean = arr => (Array.isArray(arr) ? arr : []).filter(x => x && typeof x.p === "string" && /^FF[A-Z0-9]{6}$/.test(x.p) && typeof x.s === "number" && x.s > 0 && x.s <= TOP_MAX)
  .slice(0, 3).map(x => ({ p: x.p, n: topName(x.n), s: Math.round(x.s) }));
async function topChapter(ch, fresh) {
  const c = topCache[ch];
  if (!fresh && c && Date.now() - c.t < TOP_MS) return c.d;
  const d = (await SOC().get("lvtop/c" + ch)) || {};
  topCache[ch] = { t: Date.now(), d }; topKeep(); return d;
}
function topMerge(list, me, s) {   // the new Top 3 with this score in it, or null if it does not get in
  const cur = topClean(list), old = cur.find(x => x.p === me.p);
  if (old && old.s >= s) return null;
  const out = [...cur.filter(x => x.p !== me.p), { p: me.p, n: me.n, s }].sort((a, b) => b.s - a.s).slice(0, 3);
  return out.some(x => x.p === me.p) ? out : null;
}
const topMe = () => ({ p: save.pid, n: String(save.nick || "Player").slice(0, 16) });
async function lvTopSubmit(i, s) {
  s = Math.round(s); if (!SOC() || !save.pid || save.hideMe || !(s > 0) || s > TOP_MAX) return;
  const ch = Math.floor(i / 25), k = "a" + (i % 25), me = topMe(), c = topCache[ch];
  if (c && Date.now() - c.t < TOP_MS) { const l = topClean(c.d[k]); if (l.length >= 3 && l[2].s >= s && !l.some(x => x.p === me.p)) return; }   // surely not in the Top 3: no read, no write
  try { const d = await topChapter(ch, true), out = topMerge(d[k], me, s); if (!out) return; await SOC().merge("lvtop/c" + ch, { [k]: out }); d[k] = out; topKeep(); } catch (e) {}
}
async function lvTopBackfill() {   // once: the best scores already on this phone
  if (save.topUp || !SOC() || !save.pid || save.hideMe) return;
  const best = save.best || {}, byCh = {}, me = topMe();
  for (const i in best) if (best[i] > 0 && +i < LEVELS.length) (byCh[Math.floor(+i / 25)] = byCh[Math.floor(+i / 25)] || []).push(+i);
  for (const ch of Object.keys(byCh)) {
    try {
      const d = await topChapter(+ch, true), upd = {};
      for (const i of byCh[ch]) { const k = "a" + (i % 25), out = topMerge(d[k], me, Math.min(TOP_MAX, Math.round(best[i]))); if (out) { upd[k] = out; d[k] = out; } }
      if (Object.keys(upd).length) await SOC().merge("lvtop/c" + ch, upd);
      topKeep();
    } catch (e) { return; }   // offline: try again next time the app opens
    await new Promise(r => setTimeout(r, 1500));
  }
  save.topUp = 1; persist();
}
setTimeout(() => lvTopBackfill(), 20000 + Math.random() * 60000);
function mapTop(el, onClose) {
  if (!SOC()) return;
  const done = new Set();
  const load = async page => {
    const fr = new Set((save.friends || []).map(x => x.p));
    const chs = [...new Set([...page.querySelectorAll(".mn[data-i]")].map(n => Math.floor(+n.dataset.i / 25)))].filter(ch => !done.has(ch));
    for (const ch of chs) {
      done.add(ch);
      let d; try { d = await topChapter(ch); } catch (e) { done.delete(ch); return; }
      if (!el.isConnected) return;
      for (let j = 0; j < 25; j++) {
        const i = ch * 25 + j, b = el.querySelector(`.mn[data-i="${i}"]`); if (!b || b.parentElement.querySelector(`.mtop[data-i="${i}"]`)) continue;
        const l = topClean(d["a" + j]).filter(x => !isBlocked(x.p)); if (!l.length) continue;
        const w = document.createElement("div"); w.className = "mtop" + (b.classList.contains("cur") ? " dn cur" : parseFloat(b.style.top) < 14 ? " dn" : "");   /* above the level; near the top edge of a page: under it */ w.dataset.i = i;
        w.style.left = b.style.left; w.style.top = b.style.top;
        l.forEach((x, r) => {
          const t = document.createElement("button"); t.className = `mtp m${r + 1}` + (fr.has(x.p) ? " fr" : "") + (x.p === save.pid ? " me" : "");
          t.innerHTML = TOP_SIL; t.setAttribute("aria-label", `${["1st", "2nd", "3rd"][r]} on level ${i + 1}: ${x.p === save.pid ? "you" : firstName(x.n)}, ${x.s.toLocaleString()} points`);
          t.onclick = ev => { ev.stopPropagation(); topCard(el, x, r, i, onClose); };
          w.appendChild(t);
        });
        b.parentElement.appendChild(w);
      }
    }
  };
  const io = new IntersectionObserver(es => es.forEach(e => { if (e.isIntersecting) load(e.target); }), { root: el.querySelector(".mscroll"), rootMargin: "50% 0px" });
  el.querySelectorAll(".mpage").forEach(p => io.observe(p));
  const stop = new MutationObserver(() => { if (!el.isConnected) { io.disconnect(); stop.disconnect(); } }); stop.observe(document.body, { childList: true });
}
function topCard(mapEl, x, r, i, onClose) {
  mapEl.querySelectorAll(".plcard").forEach(c => c.remove());
  const me = x.p === save.pid, fr = (save.friends || []).some(y => y.p === x.p), name = me ? "You" : fr ? x.n : firstName(x.n);
  const c = document.createElement("div"); c.className = "plcard";
  c.innerHTML = `<div class="plin"><div class="tpav m${r + 1}${fr ? " fr" : ""}">${TOP_SIL}</div><p class="tprank">${["🥇 1st", "🥈 2nd", "🥉 3rd"][r]} on Level ${i + 1}</p>
    <h3>${socEsc(name)}</h3><p>${x.s.toLocaleString()} points</p>
    <div class="btns">${me ? "" : `<button class="btn" data-a="visit">🌷 Visit garden</button>`}<button class="btn alt" data-a="close">Close</button></div></div>`;
  mapEl.appendChild(c);
  c.onclick = e => {
    const a = e.target.closest("[data-a]"); if (!a) { if (e.target === c) c.remove(); return; }
    if (a.dataset.a === "close") c.remove();
    else { mapEl.remove(); mapOpen = null; busy = false; track("top_visit", { rank: r + 1, friend: fr }); visitFriend(x.p, () => showMap(onClose)); }
  };
}
document.head.insertAdjacentHTML("beforeend", `<style>
.mtop{position:absolute;z-index:2;display:flex;align-items:flex-end;gap:2px;transform:translate(-50%,calc(-100% - 30px));pointer-events:none}
.mtop.dn{transform:translate(-50%,46px)}
.mtop.dn.cur{transform:translate(-50%,62px)}
.mtp{pointer-events:auto;width:22px;height:22px;border-radius:50%;padding:0;border:2px solid #fff;display:grid;place-items:center;overflow:hidden;box-shadow:0 1px 4px rgba(0,0,0,.35);cursor:pointer}
.mtp svg,.tpav svg{width:92%;height:92%;margin-top:14%}
.mtp.m1{order:2;width:26px;height:26px;margin-bottom:3px;background:radial-gradient(circle at 35% 30%,#fff3b0,#f2c230 60%,#c99500)}
.mtp.m2{order:1;background:radial-gradient(circle at 35% 30%,#fff,#cfd6de 60%,#9aa4ae)}
.mtp.m3{order:3;background:radial-gradient(circle at 35% 30%,#ffd9b8,#d08a4f 60%,#9c5b2a)}
.mtp.fr,.tpav.fr{border-color:#ff5c9a;animation:mtpglow 1.6s ease-in-out infinite}
@keyframes mtpglow{0%,100%{box-shadow:0 0 0 2px rgba(255,92,154,.55),0 0 8px 3px rgba(255,92,154,.6)}50%{box-shadow:0 0 0 3px rgba(255,92,154,.9),0 0 14px 6px rgba(255,92,154,.85)}}
.tpav{width:66px;height:66px;margin:0 auto;border-radius:50%;border:4px solid #fff;display:grid;place-items:center;overflow:hidden;box-shadow:0 2px 8px rgba(0,0,0,.25)}
.tpav.m1{background:radial-gradient(circle at 35% 30%,#fff3b0,#f2c230 60%,#c99500)}
.tpav.m2{background:radial-gradient(circle at 35% 30%,#fff,#cfd6de 60%,#9aa4ae)}
.tpav.m3{background:radial-gradient(circle at 35% 30%,#ffd9b8,#d08a4f 60%,#9c5b2a)}
.tprank{margin:8px 0 0!important;font-size:1.05em;color:#6b2147!important}
.btn.adhi{position:relative;z-index:1;animation:adhi 1.1s ease-in-out infinite;outline:3px solid #ffd23a;outline-offset:2px}
@keyframes adhi{0%,100%{transform:scale(1);box-shadow:0 0 0 0 rgba(255,210,58,.0)}50%{transform:scale(1.06);box-shadow:0 0 18px 6px rgba(255,210,58,.85)}}
@media (prefers-reduced-motion:reduce){.mtp.fr,.tpav.fr,.btn.adhi{animation:none}}
</style>`);
async function mapPlayers(el, onClose) {''')
path.write_text(src, encoding="utf-8"); print("level Top 3, Rainbow flower on Level 89, Watch ad glow")
