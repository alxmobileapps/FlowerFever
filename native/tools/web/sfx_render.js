const { chromium } = require('playwright'); const fs = require('fs');
const jobs = [];
for (let i = 0; i < 12; i++) jobs.push(['pop_' + i, 'pop', Math.floor(i / 2) + 1, i % 2]);
for (const s of ['swap', 'bad', 'beam', 'boom', 'bomb', 'create', 'buzz', 'ice', 'pick', 'hurry', 'dirt', 'crack', 'hint', 'sting', 'charge', 'praise', 'win', 'lose']) jobs.push([s, s, 1, null]);
for (let i = 0; i < 8; i++) jobs.push(['convert_' + i, 'convert', i, null]);
for (let i = 0; i < 5; i++) jobs.push(['land_' + i, 'land', 1, i]);
for (let n = 1; n <= 9; n++) jobs.push(['fever_' + n, 'fever', n, null]);
for (let n = 0; n < 3; n++) jobs.push(['star_' + n, 'star', n, null]);
(async () => { const b = await chromium.launch(); const pg = await (await b.newContext()).newPage();
  await pg.goto('file:///tmp/fbw.5g8Y/www/test.html'); await pg.waitForTimeout(3000);
  for (const [file, name, n, fix] of jobs) {
    const wav = await pg.evaluate(([name, n, fix]) => __T(`(async () => {
      const SR = 44100, off = new OfflineAudioContext(2, SR * 4.5, SR);
      const keep = [AC, master, verb, soundOn]; soundOn = true; AC = off;
      const comp = off.createDynamicsCompressor(); comp.threshold.value = -14; comp.ratio.value = 4;
      master = off.createGain(); master.gain.value = .9; master.connect(comp); comp.connect(off.destination);
      verb = off.createConvolver(); verb.buffer = makeIR(off, 2.4); const vg = off.createGain(); vg.gain.value = .5; verb.connect(vg); vg.connect(master);
      const realR = Math.random; ${fix === null ? '' : 'let first = true; Math.random = () => { if (first) { first = false; return (' + fix + ' + .5) / ' + (name === 'pop' ? 3 : 5) + '; } return realR(); };'}
      lastPop = -1e9; voiceEnds = []; const hk = hapticsOn; hapticsOn = false;
      sfx(${JSON.stringify(name)}, ${n});
      Math.random = realR; hapticsOn = hk;
      const buf = await off.startRendering(); [AC, master, verb, soundOn] = keep;
      const L = buf.getChannelData(0), R = buf.getChannelData(1); let end = L.length;
      while (end > 1 && Math.abs(L[end - 1]) < 2e-4 && Math.abs(R[end - 1]) < 2e-4) end--;
      end = Math.min(L.length, end + 441);
      const out = new Int16Array(end * 2); for (let i = 0; i < end; i++) { out[2 * i] = Math.max(-1, Math.min(1, L[i])) * 32767; out[2 * i + 1] = Math.max(-1, Math.min(1, R[i])) * 32767; }
      let s = ''; const u8 = new Uint8Array(out.buffer); for (let i = 0; i < u8.length; i += 32768) s += String.fromCharCode.apply(null, u8.subarray(i, i + 32768));
      return btoa(s);
    })()`), [name, n, fix]);
    const pcm = Buffer.from(wav, 'base64'), h = Buffer.alloc(44);
    h.write('RIFF', 0); h.writeUInt32LE(36 + pcm.length, 4); h.write('WAVEfmt ', 8); h.writeUInt32LE(16, 16); h.writeUInt16LE(1, 20); h.writeUInt16LE(2, 22); h.writeUInt32LE(44100, 24); h.writeUInt32LE(44100 * 4, 28); h.writeUInt16LE(4, 32); h.writeUInt16LE(16, 34); h.write('data', 36); h.writeUInt32LE(pcm.length, 40);
    fs.writeFileSync('/tmp/sfx/' + file + '.wav', Buffer.concat([h, pcm]));
  }
  await b.close(); })();
