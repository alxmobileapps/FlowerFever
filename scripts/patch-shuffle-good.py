"""Shuffle always leaves a GOOD move: one that makes a power-up (4 in a row, L/T or square) or breaks soil.
Before, the shuffle only made sure some move existed (and tried to help a goal). Now it keeps shuffling until
there is a move that makes a power-up, or a match next to/on soil when the board still has soil. Swapping two
power-ups or a bomb also counts. If a board is so blocked that this is impossible, it falls back to the old rule
(any move that helps a goal, then any move at all), so the game can never get stuck."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "SHUFFLE_GOOD_PATCH" in src: print("shuffle good move already added"); raise SystemExit(0)
a = "    if (!findGroups().length && findMove() && (tries > 260 || goalMove())) break;"
b = "    if (!findGroups().length && findMove() && (tries > 260 || (tries > 170 ? goodMove() : goodMove() && goalMove()))) break;   // SHUFFLE_GOOD_PATCH"
if src.count(a) != 1: raise SystemExit("patch-shuffle-good: shuffle anchor not found")
src = src.replace(a, b)
anchor = "async function shuffleBoard() {"
code = r"""// SHUFFLE_GOOD_PATCH: is there a move that makes a power-up, or breaks soil (when there is soil left)?
function goodMove() {
  let soilLeft = false; for (let r = 0; r < ROWS && !soilLeft; r++) for (let c = 0; c < COLS; c++) if (ground[r] && ground[r][c] > 0) { soilLeft = true; break; }
  const soilNear = (y, x) => [[0, 0], [0, 1], [0, -1], [1, 0], [-1, 0]].some(([dy, dx]) => inB(y + dy, x + dx) && ground[y + dy][x + dx] > 0);
  for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) for (const [dr, dc] of [[0, 1], [1, 0]]) {
    const r2 = r + dr, c2 = c + dc; if (!inB(r2, c2)) continue;
    const a = grid[r][c], b = grid[r2][c2]; if (!a || !b || a.frozen || b.frozen) continue;
    if (a.type === "bomb" || b.type === "bomb" || (isSpecial(a) && isSpecial(b))) return true;
    grid[r][c] = b; grid[r2][c2] = a; const gs = findGroups(); grid[r][c] = a; grid[r2][c2] = b;
    for (const g of gs) {
      if (g.cells.length >= 4 || (g.squares && g.squares.length)) return true;
      if (soilLeft && g.cells.some(([y, x]) => soilNear(y, x))) return true;
    }
  }
  return false;
}
"""
if src.count(anchor) != 1: raise SystemExit("patch-shuffle-good: function anchor not found")
src = src.replace(anchor, code + anchor)
path.write_text(src, encoding="utf-8"); print("shuffle always leaves a power-up or soil move")
