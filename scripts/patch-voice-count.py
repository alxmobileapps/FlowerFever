"""Glass and chime sounds no longer go missing after an ad or after switching apps.
The game plays at most 20-48 small sounds at the same time. It counted them up when a sound started and down
when the phone said the sound had ended. When the sound engine was paused (ads, other apps) or replaced, the
"ended" never came, so the count stayed full and every glass/chime sound was skipped from then on.
Now each sound simply remembers when it will be finished, so the count is always right."""
from pathlib import Path
path = Path(__file__).resolve().parent.parent / "www" / "index.html"
src = path.read_text(encoding="utf-8")
if "VOICE_COUNT_PATCH" in src: print("voice count already fixed"); raise SystemExit(0)
def rep(a, b):
    global src
    if src.count(a) != 1: raise SystemExit("patch-voice-count: anchor not found: " + a[:70])
    src = src.replace(a, b)
rep("let liveVoices = 0;", "let liveVoices = 0, voiceEnds = [];   // VOICE_COUNT_PATCH: when each playing sound ends")
rep("""  if (liveVoices >= MAX_VOICES()) return;   // too many sounds at once: skip the extra ones instead of crackling
  liveVoices++;""", """  const nowMs = performance.now(); voiceEnds = voiceEnds.filter(t => t > nowMs);
  if (voiceEnds.length >= MAX_VOICES()) return;   // too many sounds at once: skip the extra ones instead of crackling
  voiceEnds.push(nowMs + (delay + dur + .1) * 1000);""")
rep("o.onended = () => { liveVoices = Math.max(0, liveVoices - 1); }; ", "")
path.write_text(src, encoding="utf-8"); print("sound count fixed: glass sounds never go missing")
