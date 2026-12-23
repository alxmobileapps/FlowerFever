#!/usr/bin/env python3
"""Copies the current game's art, fonts and sounds into the native app, unchanged, so the native app looks the same.
Usage: extract_assets.py <built www folder> <native assets folder>
Images embedded in index.html as data: URIs are saved under art/ with the name of the variable (and key) that holds them."""
import base64, json, os, re, shutil, sys

www, out = sys.argv[1], sys.argv[2]
art = os.path.join(out, "art"); os.makedirs(art, exist_ok=True)
s = open(os.path.join(www, "index.html"), encoding="utf-8").read()
EXT = {"jpeg": "jpg", "svg+xml": "svg", "mpeg": "mp3", "png": "png", "webp": "webp"}
blobs = []
def keep(m): blobs.append((m.group(2), m.group(3))); return "@@%d@@" % (len(blobs) - 1)
t = re.sub(r'data:(image|audio)/([a-z0-9+]+);base64,([A-Za-z0-9+/=]+)', keep, s)
used = {}
for m in re.finditer(r'@@(\d+)@@', t):
    i = int(m.group(1)); ls = t.rfind("\n", 0, m.start()) + 1; pre = t[ls:m.start()]
    var = None
    for v in re.finditer(r'(?:const|let|var)\s+([A-Za-z_$][\w$]*)\s*=|([A-Za-z_$][\w$]*(?:\[\d+\])?)\.src\s*=|id="([\w-]+)"|aria-label="([^"]+)"|class="([\w -]+)"|\b(body)\{', pre):
        var = next(g for g in v.groups() if g)
    base = re.sub(r'[^\w]+', '_', (var or "img")).strip("_").lower()
    km = re.search(r'"([\w-]+)"\s*:\s*(\[\s*(?:"@@\d+@@"\s*,\s*)*)?"?$', pre)
    if km:
        base += "_" + km.group(1)
        if km.group(2) is not None: base += "_%d" % (km.group(2).count("@@") // 2)
    elif re.search(r'\[\s*(?:"@@\d+@@"\s*,\s*)*"?$', pre):
        base += "_%d" % (re.search(r'\[\s*((?:"@@\d+@@"\s*,\s*)*)"?$', pre).group(1).count("@@") // 2)
    n = used.get(base, 0); used[base] = n + 1
    fn = base if n == 0 else f"{base}_{n}"
    kind, data = blobs[i]
    open(os.path.join(art, f"{fn}.{EXT.get(kind, kind)}"), "wb").write(base64.b64decode(data))
for d in ("bg", "map", "ui", "audio", "video"):
    src = os.path.join(www, d)
    if os.path.isdir(src): shutil.copytree(src, os.path.join(out, d), dirs_exist_ok=True)
fonts = os.path.join(out, "fonts"); os.makedirs(fonts, exist_ok=True)
from fontTools.ttLib import TTFont
for f in os.listdir(os.path.join(www, "fonts")):
    if f.endswith(".woff2"):
        t = TTFont(os.path.join(www, "fonts", f)); t.flavor = None; t.save(os.path.join(fonts, f[:-6] + ".ttf"))
for m in re.finditer(r'font-family:"([^"]+)"[^}]*?src:url\(data:font/woff2;base64,([A-Za-z0-9+/=]+)\)', s):
    import io
    t = TTFont(io.BytesIO(base64.b64decode(m.group(2)))); t.flavor = None; t.save(os.path.join(fonts, m.group(1).lower().replace(" ", "-") + ".ttf"))
print(len(os.listdir(art)), "images")
