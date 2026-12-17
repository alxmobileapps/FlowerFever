"""Fewer Firebase reads (the free plan allows 50,000 a day, and the game was using them all).
- "Playing now" and the level map read the 30 most recent players (not 100), at most once every 10 minutes,
  and remember them when the app is closed and opened again.
- Friends' levels and names: at most once every 10 minutes (the Friends window did it on every redraw).
- The Home "playing now" line only shows with 50+ players, so Home no longer reads anything for it.
Runs after patch-players.py (edits the final page)."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "FEWER_READS_PATCH" in src: print("fewer reads already applied"); raise SystemExit(0)
def rep(a, b):
    global src
    if src.count(a) != 1: raise SystemExit("patch-fewer-reads: anchor not found: " + a[:80])
    src = src.replace(a, b)
rep("let plCache = null, plWait = null, frCache = null;",
    "/* FEWER_READS_PATCH */ const PL_MS = 600000; let frRefAt = 0;\n"
    "function plLoad(k) { try { const v = JSON.parse(localStorage.getItem(k) || \"null\"); return v && Date.now() - v.t < PL_MS ? v : null; } catch (e) { return null; } }\n"
    "function plKeep(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }\n"
    "let plCache = plLoad(\"ff.plc\"), plWait = null, frCache = plLoad(\"ff.frc\");")
rep("if (!force && plCache && Date.now() - plCache.t < 120000) return plCache.list;",
    "if (!force && plCache && Date.now() - plCache.t < PL_MS) return plCache.list;")
rep("await S.recent(100)", "await S.recent(30)")
rep("plCache = { t: Date.now(), list }; plWait = null; return list;",
    "plCache = { t: Date.now(), list }; plKeep(\"ff.plc\", plCache); plWait = null; return list;")
rep("if (frCache && Date.now() - frCache.t < 120000) return frCache.list;",
    "if (frCache && Date.now() - frCache.t < PL_MS) return frCache.list;")
rep("frCache = { t: Date.now(), list }; return list;",
    "frCache = { t: Date.now(), list }; plKeep(\"ff.frc\", frCache); frRefAt = Date.now(); return list;")
rep("const list = await playersNow(); if (!t.isConnected) return;",
    "const list = plCache ? plCache.list : []; if (!t.isConnected) return;")
rep("fr.slice(0, 20).forEach(async (x, i) => { try { const d = await S.get(\"profiles/\" + x.p);",
    "(Date.now() - frRefAt > PL_MS ? (frRefAt = Date.now(), fr.slice(0, 20)) : []).forEach(async (x, i) => { try { const d = await S.get(\"profiles/\" + x.p);")
path.write_text(src, encoding="utf-8"); print("fewer Firebase reads")
