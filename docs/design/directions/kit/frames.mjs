#!/usr/bin/env node
// node --no-warnings --experimental-websocket frames.mjs <page.html> <outDir> [--only a,b] [--views grey,blur,sun,protan,deutan,tritan,noborder]
//      [--scale 2] [--no-board] [--board-width 2600] [--board-name board] [--wake 0,40,80]  (needs window.wake(ms) in the page; writes wake-<ms>.png and wake.png)
// Draws every [data-frame] of the page to <outDir>/<id>.png, all together to <outDir>/board.png, runs the checks.
import { spawn } from 'node:child_process';
import { mkdtempSync, mkdirSync, rmSync, existsSync, readFileSync, writeFileSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve, dirname } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { inflateSync } from 'node:zlib';

const args = process.argv.slice(2), opt = (k, d) => { const i = args.indexOf('--' + k); return i < 0 ? d : args[i + 1]; };
const [page, outDir] = args; if (!page || !outDir) { console.error('usage: frames.mjs page.html outDir'); process.exit(2); }
const only = opt('only')?.split(','), views = opt('views')?.split(',') ?? [], bn = opt('board-name', 'board'), scale = +opt('scale', 2), sleep = ms => new Promise(r => setTimeout(r, ms));
mkdirSync(outDir, { recursive: true });

// At most 5 browsers at a time on this PC.
const slots = join(dirname(fileURLToPath(import.meta.url)), '..', 'tmp'); mkdirSync(slots, { recursive: true });
let slot; for (let t = 0; !slot; t++) {
  for (let i = 0; i < 5 && !slot; i++) {
    const d = join(slots, 'chrome-slot-' + i);
    try { mkdirSync(d); slot = d; } catch { try { if (Date.now() - statSync(d).mtimeMs > 240e3) rmSync(d, { recursive: true, force: true }); } catch {} }
  }
  if (!slot) { if (t > 900) { console.error('no free browser slot'); process.exit(75); } await sleep(400 + Math.random() * 400); }
}
const prof = mkdtempSync(join(tmpdir(), 'kit-')); let chrome;
const done = code => { try { chrome?.kill(); } catch {} rmSync(slot, { recursive: true, force: true }); setTimeout(() => { try { rmSync(prof, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }); } catch {} process.exit(code); }, 300); };
setTimeout(() => { console.error('timed out'); done(1); }, 200e3).unref();

function png(buf) { // 8-bit RGB(A), not interlaced: share of dark pixels and mean light
  let p = 8, w, h, bpp, idat = []; while (p < buf.length) { const n = buf.readUInt32BE(p), t = buf.toString('latin1', p + 4, p + 8), d = buf.subarray(p + 8, p + 8 + n); if (t === 'IHDR') { w = d.readUInt32BE(0); h = d.readUInt32BE(4); bpp = d[9] === 6 ? 4 : 3; } if (t === 'IDAT') idat.push(d); p += 12 + n; }
  const raw = inflateSync(Buffer.concat(idat)), st = w * bpp; let prev = new Uint8Array(st), dark = 0, sum = 0;
  const L = Array.from({ length: 256 }, (_, i) => { const c = i / 255; return c <= .04045 ? c / 12.92 : ((c + .055) / 1.055) ** 2.4; });
  for (let y = 0; y < h; y++) {
    const f = raw[y * (st + 1)], r = Uint8Array.from(raw.subarray(y * (st + 1) + 1, (y + 1) * (st + 1)));
    for (let i = 0; i < st; i++) { const a = i >= bpp ? r[i - bpp] : 0, b = prev[i], c = i >= bpp ? prev[i - bpp] : 0; let v = 0; if (f === 1) v = a; else if (f === 2) v = b; else if (f === 3) v = (a + b) >> 1; else if (f === 4) { const q = a + b - c, pa = Math.abs(q - a), pb = Math.abs(q - b), pc = Math.abs(q - c); v = pa <= pb && pa <= pc ? a : pb <= pc ? b : c; } r[i] = (r[i] + v) & 255; }
    for (let i = 0; i < st; i += bpp) { const l = .2126 * L[r[i]] + .7152 * L[r[i + 1]] + .0722 * L[r[i + 2]]; sum += l; if (l < .012) dark++; } prev = r;
  }
  return { black: Math.round(100 * dark / (w * h)), light: +(100 * sum / (w * h)).toFixed(1) };
}
try {
  chrome = spawn('C:/Program Files/Google/Chrome/Application/chrome.exe', ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--no-first-run', '--allow-file-access-from-files', '--remote-debugging-port=0', '--user-data-dir=' + prof, 'about:blank'], { stdio: 'ignore' });
  const pf = join(prof, 'DevToolsActivePort'); for (let i = 0; i < 150 && !existsSync(pf); i++) await sleep(100); await sleep(150);
  const port = readFileSync(pf, 'utf8').split('\n')[0].trim();
  const tabs = await (await fetch(`http://127.0.0.1:${port}/json`)).json(), ws = new WebSocket(tabs.find(t => t.type === 'page').webSocketDebuggerUrl);
  await new Promise((r, j) => { ws.onopen = r; ws.onerror = j; });
  let id = 0; const wait = new Map(), on = {}; ws.onmessage = m => { const d = JSON.parse(m.data); if (d.id) { const [r, j] = wait.get(d.id); wait.delete(d.id); d.error ? j(new Error(d.error.message)) : r(d.result); } else on[d.method]?.(d.params); };
  const cdp = (method, params = {}) => new Promise((r, j) => { wait.set(++id, [r, j]); ws.send(JSON.stringify({ id, method, params })); });
  const js = async e => { const r = await cdp('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true }); if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description ?? r.exceptionDetails.text); return r.result.value; };
  const size = (w, h, s = scale) => cdp('Emulation.setDeviceMetricsOverride', { width: w, height: h, deviceScaleFactor: s, mobile: false });
  await cdp('Page.enable'); await cdp('Runtime.enable'); on['Runtime.exceptionThrown'] = p => console.log('page error:', p.exceptionDetails.exception?.description?.split('\n')[0]);
  await size(1400, 1000); const loaded = new Promise(r => on['Page.loadEventFired'] = r);
  await cdp('Page.navigate', { url: pathToFileURL(resolve(page)).href }); await loaded;
  const settle = () => js('document.fonts.ready.then(()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(()=>r(1)))))');
  await settle(); const frames = (await js('kit.list()')).filter(f => !only || only.includes(f.id)); if (!frames.length) throw new Error('no frames found');
  const shot = async (file, clip) => { const r = await cdp('Page.captureScreenshot', { format: 'png', ...(clip ? { clip, captureBeyondViewport: true } : {}) }), b = Buffer.from(r.data, 'base64'); writeFileSync(join(outDir, file), b); return b; };
  if (opt('wake')) {
    const f = frames[0], [w, h] = f.size.split('x').map(Number), ts = opt('wake').split(',').map(Number), strip = [];
    await size(w, h, 1); await js(`kit.solo('${f.id}')`);
    for (const t of ts) { await js(`wake(${t})`); await settle(); strip.push([t, (await shot(`wake-${t}.png`)).toString('base64')]); }
    const cw = 230, ch = Math.round(cw * h / w), cols = Math.min(6, ts.length), rows = Math.ceil(ts.length / cols);
    await js(`document.documentElement.className='';document.body.style.cssText='margin:0;background:#6b7178';document.body.innerHTML=${JSON.stringify('<div style="display:grid;grid-template-columns:repeat(' + cols + ',' + cw + 'px);gap:14px;padding:14px">' + strip.map(([t, b]) => `<div style="font:600 14px Arial;color:#fff">${t} ms<img style="display:block;margin-top:4px;width:${cw}px;height:${ch}px" src="data:image/png;base64,${b}"></div>`).join('') + '</div>')}`);
    await size(cols * (cw + 14) + 14, rows * (ch + 36) + 28, 1); await sleep(250); await shot('wake.png'); console.log(`${ts.length} moments -> ${resolve(outDir)}/wake.png`); done(0); await sleep(5000);
  }
  let fails = 0; const report = [];
  for (const f of frames) {
    const [w, h] = f.size.split('x').map(Number); await size(w, h); await js(`kit.view('');kit.solo('${f.id}')`); await settle();
    const px = png(await shot(f.id + '.png')), l = await js(`kit.lint('${f.id}')`); Object.assign(l, px); report.push(l);
    const nf = l.issues.filter(i => i.level === 'fail').length; fails += nf;
    console.log(`${f.id.padEnd(12)} ${f.size.padEnd(8)} black ${String(px.black).padStart(3)}%  light ${String(px.light).padStart(5)}%  texts ${String(l.texts).padStart(2)}  controls ${l.controls}  sizes ${l.sizes.join('/')}  lowest contrast ${l.minContrast}  ${nf ? nf + ' FAIL' : 'ok'}`);
    for (const i of l.issues) console.log(`   ${i.level.toUpperCase()} ${i.rule}: "${i.what}" ${i.detail}`);
    for (const v of views) { await js(`kit.view('${v}')`); await settle(); await shot(`${f.id}__${v}.png`); }
  }
  writeFileSync(join(outDir, bn === 'board' ? 'checks.json' : `checks-${bn}.json`), JSON.stringify(report, null, 1));
  if (!args.includes('--no-board') && !only) {
    const bw = +opt('board-width', 2600); await js(`kit.view('');kit.solo(null)`); await size(bw, 1000, 1); await settle();
    for (const v of ['', ...views]) { await js(`kit.view('${v}')`); await settle(); const h = await js('Math.ceil(document.querySelector(".kit-board").getBoundingClientRect().height)'); await shot(v ? `${bn}__${v}.png` : bn + '.png', { x: 0, y: 0, width: bw, height: h, scale: 1 }); }
  }
  console.log(`${frames.length} frames, ${fails} failures -> ${resolve(outDir)}`); done(0);
} catch (e) { console.error(e.stack || e); done(1); }
