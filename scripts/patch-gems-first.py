"""No interstitial ads, and diamonds always come first.
- Interstitial ads (the full-screen ad between levels) are turned off for everyone.
- Every place that offers "use diamonds" or "watch an ad" now shows the diamond button first (the big pink one)
  and the ad button under it: Continue (+7 moves) and the Lifeline. The lives window already showed diamonds first.
Rewarded ads stay available as the second choice. Runs after patch-continue-gems.py (edits the final page)."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "GEMS_FIRST_PATCH" in src: print("gems first already applied"); raise SystemExit(0)
def rep(a, b):
    global src
    if src.count(a) != 1: raise SystemExit("patch-gems-first: anchor not found: " + a[:80])
    src = src.replace(a, b)
rep("  return Date.now() - lastBigScreen > QUIET_MS && booted && levelIdx >= 199",
    "  return false /* GEMS_FIRST_PATCH: no interstitial ads */ && Date.now() - lastBigScreen > QUIET_MS && booted && levelIdx >= 199")
rep('`<button class="btn" id="lfAd">▶ Watch an ad</button><button class="btn alt lfgem" id="lfShop">${GEM_SVG}<span>Get diamonds</span></button>`',
    '`<button class="btn lfgem" id="lfShop">${GEM_SVG}<span>Get diamonds</span></button><button class="btn alt" id="lfAd">▶ Watch an ad</button>`')
rep('${adsLeft ? `<button class="btn" id="more">▶ Watch ad: +7 moves</button>` : ""}<button class="btn gembtn" id="gemMore">${GEM_SVG}<span>${cost}</span> Continue: +7 moves</button>',
    '<button class="btn gembtn" id="gemMore">${GEM_SVG}<span>${cost}</span> Continue: +7 moves</button>${adsLeft ? `<button class="btn alt" id="more">▶ Watch ad: +7 moves</button>` : ""}')
path.write_text(src, encoding="utf-8"); print("no interstitials; diamonds first everywhere")
