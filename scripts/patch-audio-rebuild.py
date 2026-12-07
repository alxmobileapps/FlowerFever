"""Sound comes back after switching to another app and back (Android and iPhone).
After another app has used the speaker, the old sound engine can say it is "running" but stay silent.
Now the game pauses its sound engine when it goes to the background, and when it comes back after more than
1.5 seconds it starts a fresh sound engine (the music and sounds are already loaded, so nothing is downloaded
again). If the phone still wants a tap before playing sound, the next tap starts it (patch-audio-resume.py).
Also listens to the app's own "back in front" event, which is more reliable than the web page event on some phones.
Runs after patch-audio-resume.py and patch-bgm-webaudio.py (it edits the final www/index.html)."""
from pathlib import Path
path = Path("www/index.html"); src = path.read_text()
if "AUDIO_REBUILD_PATCH" in src: print("audio rebuild already applied"); raise SystemExit(0)
if "AUDIO_RESUME_PATCH" not in src or "BGM_WEBAUDIO_PATCH" not in src: raise SystemExit("patch-audio-rebuild: run after patch-audio-resume and patch-bgm-webaudio")
anchor = "window.FlowerFeverAudio = { pause() {"
if src.count(anchor) != 1: raise SystemExit("patch-audio-rebuild: anchor not found")
code = r"""// AUDIO_REBUILD_PATCH: a fresh sound engine after coming back from another app
let audioAway = 0;
function audioAwayStart() {
  if (audioAway) return; audioAway = Date.now();
  try { if (bgm) bgm.pause(); if (AC && AC.state === "running" && AC.suspend) AC.suspend(); } catch (e) {}
}
function audioRebuild() {
  const want = bgmWanted, old = AC;
  try { if (bgm) bgm.pause(); } catch (e) {}
  AC = null; master = null; verb = null; bgm = null; bgmGain = null; bgmNode = null; bgmLoading = null;
  try { if (old && old.close) { const r = old.close(); if (r && r.catch) r.catch(() => {}); } } catch (e) {}
  if (!soundOn) return;
  ac();
  if (want) music(true);
}
function audioBack() {
  if (!audioAway || document.hidden) return;
  const away = Date.now() - audioAway; audioAway = 0;
  if (!soundOn || !AC) return;
  if (away > 1500) audioRebuild();
  else { wakeAudio(); if (bgmWanted) music(true); }
}
document.addEventListener("visibilitychange", () => { if (document.hidden) audioAwayStart(); else audioBack(); });
addEventListener("pagehide", audioAwayStart); addEventListener("pageshow", audioBack);
setTimeout(() => { try { const App = window.Capacitor && Capacitor.Plugins && Capacitor.Plugins.App; if (App && App.addListener) App.addListener("appStateChange", s => { if (s.isActive) setTimeout(audioBack, 50); else audioAwayStart(); }); } catch (e) {} }, 0);
"""
src = src.replace(anchor, code + anchor)
path.write_text(src); print("sound comes back after switching apps (fresh sound engine)")
