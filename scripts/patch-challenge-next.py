#!/usr/bin/env python3
"""Weekly Challenge win -> Garden -> Play went to the level after the challenge level.
It now goes to the player's own next level (the latest unlocked one), like Play on Home.
Normal levels are unchanged (Garden -> Play still opens the next level)."""
import pathlib, sys
p = pathlib.Path(__file__).resolve().parent.parent / "www" / "index.html"
s = p.read_text(encoding="utf-8")
if "CHALLENGE_NEXT_PATCH" in s: print("challenge next already fixed"); sys.exit(0)
old_pl = 'const pl = el.querySelector("#plant"); if (pl) pl.onclick = () => showMyGarden(() => startLevel(Math.min(LEVELS.length - 1, levelIdx + 1)), Math.floor(levelIdx / 25));'
old_wg = 'el.querySelector("#wGarden").onclick = () => leaveWin(() => showMyGarden(() => startLevel(Math.min(LEVELS.length - 1, levelIdx + 1))));'
for o in (old_pl, old_wg):
    if s.count(o) != 1: sys.exit("patch-challenge-next: anchor not found: " + o[:60])
nxt = "/* CHALLENGE_NEXT_PATCH */ (wasCh ? Math.min(save.unlocked - 1, LEVELS.length - 1) : Math.min(LEVELS.length - 1, levelIdx + 1))"
s = s.replace(old_pl, old_pl.replace("Math.min(LEVELS.length - 1, levelIdx + 1)", nxt))
s = s.replace(old_wg, old_wg.replace("Math.min(LEVELS.length - 1, levelIdx + 1)", nxt))
p.write_text(s, encoding="utf-8")
print("weekly challenge win: Garden -> Play opens your own next level")
