Tools that read the current web game (the built www/index.html, test.html = index.html with `window.__T = c => eval(c);`
inserted before `let lifeFlashT = 0`) with Playwright, to copy it 1:1 into the native app:
- dump.js <name> "<js to open a screen>" "<css selector>": screenshot + computed styles of every element (sizes, colours, shadows, fonts).
- sheet_web.js: the board art sprite sheet (compare with RenderTest's sheet_native.png).
- sfx_render.js: records every sound effect variant with an OfflineAudioContext (assets/sfx).
- icons.js: goal icons (assets/icons).
Native pictures from the render tests are pushed by CI to the `native-screens` branch.
