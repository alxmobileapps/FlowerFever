"""Under an unbreakable rock ("R" in a level layout) no new flowers appear any more: the holes under it fill with
flowers sliding in diagonally from the next column, like under soil. Only when nothing can slide in (both cells
above-left and above-right are blocked) do new flowers still drop in under the rock, so no hole stays empty for good,
because these rocks never break. Before, the game treated a rock like the edge of the board and dropped new
flowers straight out of it. Runs after patch-diagonal-fill.py (edits the final page)."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "ROCK_FILL_PATCH" in src: print("rock fill already applied"); raise SystemExit(0)
a = "(forceFill || top === 0 || mask[top - 1][c] !== 1)"
if src.count(a) != 1: raise SystemExit("patch-rock-fill: anchor not found")
src = src.replace(a, "(forceFill || top === 0 || mask[top - 1][c] === 0 || (mask[top - 1][c] === 2 && ![c - 1, c + 1].some(x => x >= 0 && x < COLS && !blockedCell(top - 1, x))))   /* ROCK_FILL_PATCH */")
path.write_text(src, encoding="utf-8"); print("no new flowers out of rocks")
