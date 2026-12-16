#!/usr/bin/env python3
"""See other players: friends and other people playing Flower Fever.

- Home: the Profile button shows the player's name once they have one.
- Your name: after Level 10 every player needs a name. Signed in with Google or Apple: their first name is used
  by itself, no window. Not signed in: they pick a name once (no skip). Rude names are refused.
- Level map (friends further ahead than the map shows sit on its last level with "↑ their level"): small round badges with a first letter show where your friends are (pink ring) and a few other
  players near your level (white ring). A green dot means they are playing now (last 10 minutes).
  Tap a badge: their name, level, garden level and when they last played, with Visit garden, Add friend,
  Report and Block. Other players only see a first name, never a photo.
- Friends' Gardens: each friend shows "Playing now" or when they last played.
- Home: the Friends' Gardens row shows how many players are playing now (real numbers only), once 50 or more are.
- "Show me to other players" (on by default) in the Friends window. Turned off, you are not shown to people
  who are not your friends.
- While the game is open, the profile is refreshed every 5 minutes so "playing now" is right.
Needs the Firestore rules in firestore.rules (profile field "hide", and the "reports" collection).
Report and Block use patch-ugc-safety.py (reports/ in Firestore). Runs after patch-social.py, patch-ugc-safety.py and patch-friends-scroll.py (it edits the final www/index.html)."""
from pathlib import Path

path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "PLAYERS_PATCH" in src: print("players already added"); raise SystemExit(0)
if "SOCIAL_PATCH" not in src or "UGC_SAFETY_PATCH" not in src: raise SystemExit("patch-players: run after patch-social and patch-ugc-safety")

def rep(a, b, n=1):
    global src
    if src.count(a) != n: raise SystemExit(f"patch-players: expected {n} of: {a[:90]!r}, found {src.count(a)}")
    src = src.replace(a, b)

# --- profile: hidden flag, and refresh "at" every 5 minutes while playing ----------------------------------
rep("glv: farmLevel(farm().xp).lv, g: gardenPublic(), at: Date.now(), ",
    "glv: farmLevel(farm().xp).lv, g: gardenPublic(), at: Date.now(), ...(save.hideMe ? { hide: true } : {}), ")
rep("    if (!force && sig === socLast) return true;",
    "    if (!force && sig === socLast && Date.now() - socAt < 270000) return true;   // PLAYERS_PATCH: but refresh \"last played\" every few minutes")

# --- name window: changing the name by hand also counts as "picked a name" --------------------------------
rep('save.nick = v; persist(); socPublish(true); track("nickname_set", {}); back(); };',
    'save.nick = v; save.nickOk = 1; persist(); socPublish(true); track("nickname_set", {}); back(); };')

# --- after Level 10: pick a name before the next level ----------------------------------------------------
rep("function startLevel(i, asChallenge = false) {\n  stopLifeFlash(); lifeLvTok++;",
    "function startLevel(i, asChallenge = false) {\n  if (nameDue()) { nameWindow(() => startLevel(i, asChallenge)); return; }   // PLAYERS_PATCH\n  stopLifeFlash(); lifeLvTok++;")

# --- Friends window: last played, and "Show me to other players" -------------------------------------------
rep('${x.lv ? `Level ${x.lv}` : pidShow(x.p)}${x.glv ? ` · Garden Lv ${x.glv}` : ""}',
    '${x.lv ? `Level ${x.lv}` : pidShow(x.p)}${x.glv ? ` · Garden Lv ${x.glv}` : ""}${seenTxt(x.at)}')
rep('Object.assign(x, { n: String(d.name || x.n || "").slice(0, 16), lv: d.lv, glv: d.glv, av: d.av, ask: d.ask || null });',
    'Object.assign(x, { n: String(d.name || x.n || "").slice(0, 16), lv: d.lv, glv: d.glv, av: d.av, ask: d.ask || null, at: d.at });')
rep('s.textContent = `Level ${x.lv} · Garden Lv ${x.glv}',
    's.textContent = `Level ${x.lv} · Garden Lv ${x.glv}${seenTxt(x.at)}')
rep('<div class="frrow2"><button class="btn alt" id="frCopy">Copy ID</button>',
    '<label class="plhide"><input type="checkbox" id="frHide"${save.hideMe ? "" : " checked"}> Show me to other players</label><div class="frrow2"><button class="btn alt" id="frCopy">Copy ID</button>')
rep('    el.querySelector("#frName").onclick = () => nickWindow(again);',
    '    el.querySelector("#frName").onclick = () => nickWindow(again);\n    el.querySelector("#frHide").onchange = e => { save.hideMe = !e.target.checked; persist(); socPublish(true); track("players_show", { on: e.target.checked }); };')

# --- Home: players playing now ------------------------------------------------------------------------------
rep("<span>Friends' Gardens</span><em class=\"h3new\">",
    "<span>Friends' Gardens<small class=\"h3now\" id=\"plNow\"></small></span><em class=\"h3new\">")
rep('{ const nf = el.querySelector("#nFriends"); if (nf) nf.onclick = () => showFriends(back); }',
    '{ const nf = el.querySelector("#nFriends"); if (nf) nf.onclick = () => showFriends(back); homeNow(el); }')

# --- Home: the Profile button shows the player's name -------------------------------------------------------
rep('<button class="h3pill" id="hProfile"><span class="h3av"><img alt="" src="${SPRITE_SRC[av] || flowerIcon(av)}"></span>Profile</button>',
    '<button class="h3pill" id="hProfile"><span class="h3av"><img alt="" src="${SPRITE_SRC[av] || flowerIcon(av)}"></span><span class="h3nm">${socEsc(profName())}</span></button>')

# --- Level map: friends and players near your level ----------------------------------------------------------
rep('  const sc = el.querySelector(".mscroll"), pgs = [...el.querySelectorAll(".mpage")], jump = el.querySelector(".mnav.jump");',
    '  const sc = el.querySelector(".mscroll"), pgs = [...el.querySelectorAll(".mpage")], jump = el.querySelector(".mnav.jump");\n  mapPlayers(el, onClose);   // PLAYERS_PATCH')

code = r"""/* ===== PLAYERS_PATCH: see friends and other players ===== */
const NOW_MS = 10 * 60000, NOW_SHOW_MIN = 50;   // the Home line shows only when 50+ are playing now
function seenTxt(at) {
  if (!at) return ""; const m = (Date.now() - at) / 60000;
  return m < 10 ? " · 🟢 Playing now" : m < 60 ? ` · played ${Math.max(1, Math.round(m))} min ago` : m < 1440 ? ` · played ${Math.round(m / 60)} h ago` : m < 2880 ? " · played yesterday" : "";
}
function firstName(s) { return String(s || "").trim().split(/\s+/)[0] || ""; }
// the people who played most recently (everyone who allows it), kept for 2 minutes to save reads
let plCache = null, plWait = null, frCache = null;
async function playersNow(force) {
  const S = SOC(); if (!S || !S.recent) return [];
  if (!force && plCache && Date.now() - plCache.t < 120000) return plCache.list;
  if (plWait) return plWait;
  plWait = (async () => {
    let list = plCache ? plCache.list : [];
    try { list = (await S.recent(100)).map(x => ({ ...x.data, p: x.id })).filter(x => x.p !== save.pid && !x.hide && x.at && x.name && Date.now() - x.at < 86400000); } catch (e) {}
    plCache = { t: Date.now(), list }; plWait = null; return list;
  })();
  return plWait;
}
async function friendsNow() {
  const S = SOC(); if (!S) return [];
  if (frCache && Date.now() - frCache.t < 120000) return frCache.list;
  const list = (await Promise.all((save.friends || []).slice(0, 20).map(async x => {
    try { const d = await S.get("profiles/" + x.p); if (!d) return null;
      Object.assign(x, { n: String(d.name || x.n || "").slice(0, 16), lv: d.lv, glv: d.glv, av: d.av, at: d.at });
      return { ...d, p: x.p, friend: 1 }; } catch (e) { return null; }
  }))).filter(Boolean);
  frCache = { t: Date.now(), list }; return list;
}
async function homeNow(el) {
  const t = el.querySelector("#plNow"); if (!t) return;
  const list = await playersNow(); if (!t.isConnected) return;
  const n = list.filter(x => Date.now() - x.at < NOW_MS).length + 1;   // + you
  t.textContent = n >= NOW_SHOW_MIN ? `🟢 ${n >= 100 ? "100+" : n} playing now` : "";   // real numbers only, and only once there are enough
}
// the name on the Home "Profile" button (until a name is picked it says Profile)
function profName() { const n = String(save.nick || ""); return n && !/^Gardener [A-Z0-9]{4}$/.test(n) ? n : "Profile"; }
// a name that is not allowed any more (a phone number, a link): back to the default, so a new one is picked
if (save.nick && !/^Gardener [A-Z0-9]{4}$/.test(save.nick) && nickProblem(save.nick)) { save.nick = "Gardener " + String(save.pid || "0000").slice(-4); save.nickOk = 0; try { persist(); } catch (e) {} }
// after Level 10: everyone picks a name once (first name from Google/Apple already filled in)
function nameDue() { return !!(SOC() && booted && (save.unlocked || 1) > 10 && !save.nickOk && !autoName()); }
// signed in with Google/Apple: their first name becomes the name, no window (unless the name isn't allowed)
function autoName() {
  if (save.nickOk) return true;
  const A = ACCT(), fn = firstName(A && A.user && A.user.name).replace(/[<>&"]/g, "").slice(0, 16);
  if (!fn || nickProblem(fn) || /^Gardener [A-Z0-9]{4}$/i.test(fn)) return false;
  save.nick = fn; save.nickOk = 1; persist(); socPublish(true); track("nickname_first", { prefilled: 1, auto: 1 }); return true;
}
function nameWindow(then) {
  socEnsure(); busy = true;
  const acc = (ACCT() && ACCT().user && ACCT().user.name) || "";
  const fn = firstName(acc).replace(/[<>&"]/g, "").slice(0, 16), mine = /^Gardener [A-Z0-9]{4}$/.test(save.nick || "") ? "" : (save.nick || "");
  const signBox = ACCT() && !ACCT().user ? `<div class="nmsign">${acctBox(() => nameWindow(then))}</div>` : "";
  show(`<div class="ribbon">Your name</div><h2>What's your name?</h2><p>Friends and other players will see this name.</p>
    <input class="codein nickin" id="nmIn" maxlength="16" autocomplete="given-name" value="${socEsc(fn || mine)}" aria-label="Your name"><p class="llnote" id="nmMsg"></p>
    <div class="btns"><button class="btn" id="nmOk">OK</button></div>${signBox}`, el => {
    // sign in here: the first name from Google/Apple fills the box (and the progress is saved to the account)
    const reopen = () => { if (nameDue()) nameWindow(then); else { hide(); busy = false; then(); } };   // signed in: the name is set by itself
    const g = el.querySelector("#aIn"); if (g) g.onclick = () => acctSignIn(reopen, "google");
    const ap = el.querySelector("#aInApple"); if (ap) ap.onclick = () => acctSignIn(reopen, "apple");
    const inp = el.querySelector("#nmIn"), msg = el.querySelector("#nmMsg");
    const ok = () => { const v = inp.value.replace(/[<>&"]/g, "").replace(/\s+/g, " ").trim(), bad = nickProblem(v);
      if (bad) { msg.textContent = bad; return; }
      if (/^Gardener [A-Z0-9]{4}$/i.test(v)) { msg.textContent = "Please type your own name 🌷"; return; }
      save.nick = v; save.nickOk = 1; persist(); socPublish(true); track("nickname_first", { prefilled: !!fn });
      hide(); busy = false; then(); };
    el.querySelector("#nmOk").onclick = ok; inp.onkeydown = e => { if (e.key === "Enter") ok(); };
    if (!fn && !mine) setTimeout(() => { try { inp.focus(); } catch (e) {} }, 250);
  });
}
// level map: badges for friends and a few players near your level
async function mapPlayers(el, onClose) {
  if (!SOC()) return;
  let fr = [], pl = [];
  try { [fr, pl] = await Promise.all([friendsNow(), playersNow()]); } catch (e) { return; }
  if (!el.isConnected) return;
  const cur = Math.min(save.unlocked - 1, LEVELS.length - 1), mine = new Set((save.friends || []).map(x => x.p));
  const near = pl.filter(x => !mine.has(x.p) && !isBlocked(x.p) && Math.abs((x.lv || 1) - 1 - cur) <= 40)
    .sort((a, b) => (b.at || 0) - (a.at || 0)).slice(0, 5);
  const per = {};
  [...fr.filter(x => !isBlocked(x.p)), ...near].forEach(x => {
    let i = Math.min(LEVELS.length - 1, Math.max(0, (x.lv || 1) - 1)), b = el.querySelector(`.mn[data-i="${i}"]`), ahead = false;
    if (!b) {   // further than the map shows yet: put them at the last level on the map, with their level number
      const shown = [...el.querySelectorAll(".mn[data-i]")].map(n => +n.dataset.i), hi = Math.max(...shown);
      if (!shown.length || i < hi) return;
      i = hi; b = el.querySelector(`.mn[data-i="${hi}"]`); ahead = true;
    }
    const k = per[i] = (per[i] || 0) + 1; if (k > 3) return;
    const d = document.createElement("button");
    d.className = "mpl" + (x.friend ? " fr" : "") + (Date.now() - (x.at || 0) < NOW_MS ? " on" : "");
    d.style.left = b.style.left; d.style.top = b.style.top; d.style.setProperty("--k", k - 1); d.dataset.p = x.p;
    if (parseFloat(b.style.top) < 12) d.classList.add("dn");   // near the top edge of a map page: show it under the level instead
    d.textContent = (firstName(x.name) || "?").charAt(0).toUpperCase();
    if (ahead) { d.classList.add("ahead"); d.insertAdjacentHTML("beforeend", `<small>↑${x.lv}</small>`); }
    d.setAttribute("aria-label", `${x.friend ? x.name : firstName(x.name)}, level ${x.lv || 1}`);
    d.onclick = ev => { ev.stopPropagation(); playerCard(el, x, onClose); };
    b.parentElement.appendChild(d);
  });
}
function playerCard(mapEl, x, onClose) {
  mapEl.querySelectorAll(".plcard").forEach(c => c.remove());
  const isFr = (save.friends || []).some(y => y.p === x.p), name = isFr ? String(x.name || "") : firstName(x.name);
  const c = document.createElement("div"); c.className = "plcard";
  c.innerHTML = `<div class="plin"><div class="plav${isFr ? " fr" : ""}">${socEsc((name || "?").charAt(0).toUpperCase())}</div><h3>${socEsc(name)}</h3>
    <p>Level ${x.lv || 1} · Garden Lv ${x.glv || 1}${seenTxt(x.at)}</p>
    <div class="btns"><button class="btn" data-a="visit">🌷 Visit garden</button>${isFr ? "" : `<button class="btn alt" data-a="add">➕ Add friend</button>`}<button class="btn alt" data-a="close">Close</button></div>
    ${isFr ? "" : `<p class="plsmall"><button class="frlink" data-a="report">🚩 Report</button> · <button class="frlink" data-a="block">🚫 Block</button></p>`}</div>`;
  mapEl.appendChild(c);
  const gone = () => { mapEl.querySelectorAll(".mpl").forEach(d => { if (d.dataset.p === x.p) d.remove(); }); };
  c.onclick = async e => {
    const a = e.target.closest("[data-a]"); if (!a) { if (e.target === c) c.remove(); return; }
    const k = a.dataset.a;
    if (k === "close") c.remove();
    else if (k === "visit") { mapEl.remove(); mapOpen = null; busy = false; track("player_visit", { friend: isFr }); visitFriend(x.p, () => showMap(onClose)); }
    else if (k === "add") { addFriend({ p: x.p, n: String(x.name || "").slice(0, 16), lv: x.lv, glv: x.glv, av: x.av }); frCache = null; persist(); track("player_add", {}); a.outerHTML = `<b class="pldone">✓ Friend added</b>`; mapEl.querySelectorAll(".mpl").forEach(d => { if (d.dataset.p === x.p) d.classList.add("fr"); }); }
    else if (k === "report") { a.disabled = true;   // reports/ is read by the developer (patch-ugc-safety.py); the player is also blocked
      save.blocked = [...new Set([...(save.blocked || []), x.p])].slice(-200); save.friends = (save.friends || []).filter(y => y.p !== x.p); persist();
      try { await SOC().set(`reports/${save.pid}_${x.p}`, { pid: x.p, name: String(x.name || "").slice(0, 16), by: save.pid, why: "reported from map", at: Date.now() }); } catch (er) {}
      track("player_report", {}); gone(); c.querySelector(".plin").innerHTML = `<h3>Thank you</h3><p>We'll look at this player. You won't see them again.</p><div class="btns"><button class="btn" data-a="close">OK</button></div>`; }
    else if (k === "block") { blockPlayer(x.p, x.name); frCache = null; gone(); c.remove(); }
  };
}
setInterval(() => { if (!document.hidden && SOC() && save.pid) socPublish(); }, 300000);   // keep "playing now" right while the game is open
document.head.insertAdjacentHTML("beforeend", `<style>
.h3nm{display:inline-block;max-width:6.5em;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;vertical-align:middle}
.nmsign{margin-top:10px}
.h3now{display:block;font-size:.72em;font-weight:800;color:#2f8f4e;margin-top:1px}
.h3now:empty{display:none}
.plhide{display:flex;align-items:center;justify-content:center;gap:8px;font-weight:800;font-size:.9em;margin:6px 0 2px;color:#6b3a4e}
.plhide input{width:22px;height:22px;accent-color:#e0457b}
.mpl{position:absolute;z-index:3;width:34px;height:34px;border-radius:50%;border:3px solid #fff;background:#8a6cd8;color:#fff;font-family:inherit;font-weight:900;font-size:17px;line-height:28px;
  text-align:center;padding:0;box-shadow:0 2px 6px rgba(0,0,0,.35);transform:translate(calc(-50% + 30px + var(--k) * 22px),calc(-50% - 28px))}
.mpl.fr{border-color:#ff7fab;background:#e0457b}
.mpl.ahead small{position:absolute;left:50%;top:100%;transform:translate(-50%,2px);background:#fff;color:#6b2147;border-radius:9px;padding:0 5px;font-size:11px;line-height:16px;white-space:nowrap;box-shadow:0 1px 3px rgba(0,0,0,.25)}
.mpl.dn{transform:translate(calc(-50% + 30px + var(--k) * 22px),calc(-50% + 28px))}
.mpl.on::after{content:"";position:absolute;right:-3px;bottom:-3px;width:11px;height:11px;border-radius:50%;background:#2ecc5f;border:2px solid #fff}
.plcard{position:absolute;inset:0;z-index:30;background:rgba(40,20,30,.45);display:flex;align-items:center;justify-content:center;padding:16px}
.plin{background:#fff8f1;border-radius:24px;padding:18px 18px 12px;max-width:340px;width:100%;text-align:center;box-shadow:0 10px 30px rgba(0,0,0,.3)}
.plin h3{margin:6px 0 2px;font-size:1.4em;color:#6b2147}
.plin p{margin:4px 0 10px;color:#7a5566;font-weight:700}
.plav{width:62px;height:62px;margin:0 auto;border-radius:50%;background:#8a6cd8;color:#fff;font-weight:900;font-size:30px;line-height:54px;border:4px solid #fff;box-shadow:0 2px 8px rgba(0,0,0,.25)}
.plav.fr{background:#e0457b}
.plsmall{font-size:.9em}
.pldone{display:block;padding:10px;color:#2f8f4e}
</style>`);
"""
rep("function showFriends(back) {", code + "function showFriends(back) {")
path.write_text(src, encoding="utf-8")
print("players: name after Level 10, friends and players on the map, playing now")
