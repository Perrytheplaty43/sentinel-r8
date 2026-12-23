/* RUNWAY LIGHTS. This file = how it looks. hud.js = where everything stands and what it says (the engine of skeletons/road). light.js = the light on the ground.
 *
 * One idea: the screen is wet ground at night, seen from the approach. Only lamps shine.
 *   paint   = the scale. Worn white paint, it gives no light: lines, centreline, the threshold stripes in front of and behind the car.
 *   lamps   = what is true now. White: the runway is on. Green: I am listening. Amber: this one, now. Dark glass: not on.
 *   ground  = the rows. A slab of the apron, lit through a groove by its own gate. Far slabs get less light, and cooler.
 * A form returns SVG for what is hard (lamps, words, signs) and puts what is soft (light on the ground) on C.lights, for light.js.
 */
window.THEME = {
  name: 'Runway Lights',
  font: { family: "'Saira', 'Roboto Flex', sans-serif", cap: .69 },
  type: {
    num:   { wt: 620, wd: 86, min: 50, op: 144, tight: .034 }, tilde: { wt: 500, wd: 72, min: 50, op: 144 }, unit: { wt: 560, wd: 84, min: 62, op: 40 }, mile: { wt: 640, wd: 92, min: 70, op: 40 },
    name:  { wt: 560, wd: 88, min: 58, op: 72 }, dir:   { wt: 560, wd: 84, min: 56, op: 48 },
    trend: { wt: 660, wd: 88, min: 58, op: 36 }, sure:  { wt: 560, wd: 86, min: 56, op: 36 }, chip: { wt: 640, wd: 76, min: 60, op: 36 },
    speed: { wt: 680, wd: 92, min: 56, op: 60 }, scale: { wt: 500, wd: 74, min: 52, op: 40 }, label: { wt: 540, wd: 88, min: 60, op: 30 },
    title: { wt: 640, wd: 92, min: 62, op: 30 }, body:  { wt: 460, wd: 88, min: 62, op: 30 },
    key:   { wt: 640, wd: 90, min: 60, op: 30 }, keySub: { wt: 480, wd: 82, min: 54, op: 72 },
  },
  size: {
    hero:  { lead: 128, other: 128, quiet: 106, name: 27, dir: 23, trend: 38, sure: 24, ring: 116 },
    panel: { lead: 158, other: 158, quiet: 112, name: 29, dir: 24, trend: 38, sure: 24, ring: 138 },
    tall:  { lead: 98,  other: 82,  quiet: 58,  name: 25, dir: 22, trend: 27, sure: 23, ring: 88 },
    slot:  { lead: 82,  other: 60,  quiet: 53,  name: 21.5, dir: 20, trend: 21, sure: 21, ring: 84 },
    low:   { lead: 54,  other: 46,  quiet: 41,  name: 20, dir: 19, trend: 19, sure: 19, ring: 57 },
    wide:  { lead: 80,  other: 64,  quiet: 51,  name: 23, dir: 22, trend: 23, sure: 22, ring: 61 },
    wideTall: { lead: 108, other: 90, quiet: 58, name: 27, dir: 24, trend: 28, sure: 24, ring: 86 },
    silent: { slot: [33, 30], tall: [36, 32], hero: [42, 40] },
    unit: { ft: [.29, 21], mi: [.42, 28] },
    scale: 19, head: 25, zone: 24,
  },
  gap: { row: 5, margin: 8, key: 7, keyFar: 12, keyStop: 20 },
  shape: {
    row: 5, plate: 9, chip: 7, link: 1.75, linkLead: 3,
    bar: [17, 6.5], barLead: [21, 8], slabEnd: 4.5, guess: 5, guessLead: 6.5, guessOut: 3,
  },
  tone: {
    day: {
      bg: '#020304',
      label: '#a9b3bc', tick: '#7d8790', head: '#f6f3ec', headSoft: '#b9c2ca', speed: '#fbf7ee', unit: '#cfd5da',
      // lamps: core, glass, rim of the glass, light on the ground
      lamp: { white: ['#ffffff', '#efe6d4', '#857d6e', '#ffeccb'], far: ['#f4f9ff', '#b9cadb', '#5e6e7f', '#bcd4f0'], amber: ['#fff8e6', '#ffb02c', '#c86a00', '#ff9d1c'], green: ['#f0fff7', '#39e29a', '#0a7f4f', '#1fd78b'], quiet: ['#8d959c', '#4d555d', '#262b30', '#5a646e'], off: ['#262b30', '#14181c', '#31373d', '#000000'] },
      light: { base: [.0017, .0021, .0027], lamp: [1, .93, .82], haze: [.0072, .0110, .0168], paint: [.105, .108, .108], edge: .045, streak: .34, head: .045 },
      // slabs: base = the slab without light, hot = next to the lamp, deep = far from it, p = how much, ax ay = how far it runs
      slab: {
        lead:  { base: '#0c0906', hot: '#ffae34', deep: '#ff8408', p: .40, spot: .95, cap: .172, run: 1.1, ax: 88, ay: 62, lip: .6, edge: 2, over: .5 },
        near:  { base: '#0a0c0f', hot: '#fff0da', deep: '#a9bdd4', p: .062, spot: .32, cap: .1, run: .4, ax: 66, ay: 46, lip: .9, edge: 2, over: .26 },
        far:   { base: '#080a0e', hot: '#c9dcf2', deep: '#7d9bbf', p: .026, spot: .17, run: .2, ax: 66, ay: 46, lip: .9, edge: 2, over: .4 },
        quiet: { base: '#090b0d', hot: '#8f9aa6', deep: '#6b7886', p: .008, spot: 0, ax: 60, ay: 50, lip: 1, edge: 2, over: .01 },
        key:   { base: '#15181b', hot: '#dfe8f2', deep: '#dfe8f2', p: 0, spot: 0, ax: 80, ay: 60, lip: 0, edge: 3, smooth: true },
        dim:   { base: '#0d0f11', hot: '#dfe8f2', deep: '#dfe8f2', p: 0, spot: 0, ax: 80, ay: 60, lip: 0, edge: 2.4, smooth: true },
        main:  { base: '#17171a', hot: '#ffac30', deep: '#ff8a10', p: .15, spot: 0, sx: 27, ax: 34, ay: 40, k: 2.2, lip: .4, edge: 3, smooth: true },
        mainW: { base: '#17191c', hot: '#fff0da', deep: '#b8c9dc', p: .05, spot: 0, sx: 27, ax: 36, ay: 40, lip: .6, edge: 3, smooth: true },
      },
      lead:  { fig: ['#fffdf8', '#ffe6b4'], ink: '#fff9ee', soft: '#ffe9c6', rim: '#a8712a', off: '#6e4a1c', chip: '#fff3dc', chipInk: '#201303', mark: '#ffc05a' },
      row:   { ink: '#f8f6f1', soft: '#d5dce3', rim: '#4d565f', off: '#414a53', chip: '#e9e5dc', chipInk: '#0b0d0f', mark: '#ffffff' },
      rowFar: { ink: '#cdd9e5' },
      quiet: { ink: '#a9b2ba', soft: '#a9b2ba', rim: '#3a4249', off: '#2c3238', chip: '#2a3037', chipInk: '#f0ede6', mark: '#a9b2ba' },
      keyInk: '#f6f3ec', keySub: '#dfe3e6', keyQuiet: '#a9b2ba', on: '#f3eee2', onInk: '#0b0c0d', start: '#35dc95', startInk: '#02140c',
    },
  },
};
/* Night: the same field with its lamps at the lowest step, as on a real runway. A dimmed filament turns warm, so everything does; nothing is blue, no plate is white. */
// The narrower the cut of the large figures, the closer they stand: a band like 100–300 keeps its height
THEME.tight = (role, wd) => { const t = THEME.type[role]; return t.tight ? -Math.round(t.tight * (t.wd - wd) / (t.wd - t.min) * 1e4) / 1e4 : 0; };
THEME.tone.night = (d => ({
  bg: '#000', label: '#ae9b80', tick: '#6b5a45', head: '#c4ae8f', headSoft: '#b3a085', speed: '#d2bc9a', unit: '#b3a085',
  lamp: { white: ['#ecd0a6', '#a5835a', '#4c3a26', '#ffb878'], far: ['#c9a67a', '#7a5d3c', '#38291a', '#ff9f5c'], amber: ['#ffe9bf', '#e58f1f', '#7d4406', '#ff8d14'], green: ['#8fc9a4', '#2b7d55', '#0c3d28', '#136b41'], quiet: ['#5f5344', '#3a3229', '#1e1a15', '#4a3d2e'], off: ['#1d1915', '#0d0b09', '#2b2620', '#000000'] },
  light: { base: [.0012, .0010, .0008], lamp: [1, .72, .44], haze: [.0026, .0019, .0012], paint: [.034, .029, .023], edge: .014, streak: .10, head: .014 },
  slab: {
    lead:  { ...d.slab.lead,  base: '#0b0805', hot: '#ffa02a', deep: '#ff7c08', p: .12, spot: .36, cap: .12, run: .35, over: .4 },
    near:  { ...d.slab.near,  base: '#080706', hot: '#ffbd80', deep: '#c98e5c', p: .014, spot: .07, cap: .02, run: .08 },
    far:   { ...d.slab.far,   base: '#060504', hot: '#ffac68', deep: '#b87c4a', p: .007, spot: .035, run: .04 },
    quiet: { ...d.slab.quiet, base: '#060504', hot: '#a08060', deep: '#806040', p: .002 },
    key:   { ...d.slab.key,   base: '#110f0d' }, dim: { ...d.slab.dim, base: '#0a0908' },
    main:  { ...d.slab.main,  base: '#120e0a', p: .06 }, mainW: { ...d.slab.mainW, base: '#110f0d', hot: '#ffbd80', deep: '#c98e5c', p: .02 },
  },
  lead:  { fig: ['#fff4dc', '#ffd592'], ink: '#fff0d2', soft: '#f0d6a8', rim: '#7d5522', off: '#4a3214', chip: '#c9ac7e', chipInk: '#0d0804', mark: '#f0a53c' },
  row:   { ink: '#c0ab8e', soft: '#ab987d', rim: '#4a3d2e', off: '#362c21', chip: '#b09a76', chipInk: '#080502', mark: '#c9b08c' },
  rowFar: { ink: '#b19c80' },
  quiet: { ink: '#ab987d', soft: '#ab987d', rim: '#332a20', off: '#241e17', chip: '#1d1813', chipInk: '#c4ae8f', mark: '#a18e74' },
  keyInk: '#c4ae8f', keySub: '#b7a387', keyQuiet: '#ab987d', on: '#ad9772', onInk: '#0b0805', start: '#2f9a68', startInk: '#010b06',
}))(THEME.tone.day);

// Saira, SIL Open Font License. The metrics of its line box are far taller than its letters; here they are the ones of the letters.
document.head.insertAdjacentHTML('beforeend', `<style>@font-face{font-family:'Saira';font-weight:400 800;font-stretch:50% 125%;font-display:block;ascent-override:94%;descent-override:24%;line-gap-override:0%;src:url(https://fonts.gstatic.com/s/saira/v23/memwYa2wxmKQyNknTZM.woff2) format('woff2')}</style>`);

window.FORMS = (() => {
  const TH = THEME, S = TH.shape, r = v => Math.round(v * 100) / 100, clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v)), mix = (a, b, t) => a + (b - a) * t;
  const hexMix = (a, b, t) => '#' + [1, 3, 5].map(i => Math.round(mix(parseInt(a.slice(i, i + 2), 16), parseInt(b.slice(i, i + 2), 16), t)).toString(16).padStart(2, '0')).join('');

  // ================= Small helpers =================
  const rect = (x, y, w, h, rad, fill, more = '') => `<rect x="${r(x)}" y="${r(y)}" width="${r(w)}" height="${r(h)}" rx="${r(rad)}" fill="${fill}" ${more}/>`;
  const path = (d, fill, more = '') => `<path d="${d}" fill="${fill}" ${more}/>`;
  const stroke = (d, col, w, more = '') => path(d, 'none', `stroke="${col}" stroke-width="${r(w)}" ${more}`);
  const line = (x0, y0, x1, y1, col, w, more) => stroke(`M${r(x0)} ${r(y0)}L${r(x1)} ${r(y1)}`, col, w, more);
  const dot = (x, y, q, fill, more = '') => `<circle cx="${r(x)}" cy="${r(y)}" r="${r(q)}" fill="${fill}" ${more}/>`;
  const icon = (kind, x, y, s, col, mode = 'solid') => `<g transform="translate(${r(x)} ${r(y)}) scale(${r(s / 48)})" color="${col}">${HK.glyph(kind, s < 40 ? mode + '24' : mode)}</g>`;
  const text = (i, col, more = '') => {
    const t = TH.type[i.role], style = `font-weight:${t.wt};font-stretch:${r(i.wd ?? t.wd)}%;font-variation-settings:'opsz' ${r(Math.max(i.z, t.op))}` + (t.tight ? `;letter-spacing:${TH.tight(i.role, i.wd ?? t.wd)}em` : '');
    return `<text x="${r(i.x)}" y="${r(i.y)}" font-size="${r(i.z)}" text-anchor="${i.a ?? 'start'}" fill="${col}" style="${style}" ${more}>${i.s}</text>`;
  };
  const onRoad = (C, f, y) => `${r(C.road.cx + f * C.road.hw(y))} ${r(y)}`;
  const piece = (C, y0, y1, f0, f1) => `M${onRoad(C, f0, y0)}L${onRoad(C, f1, y0)}L${onRoad(C, f1, y1)}L${onRoad(C, f0, y1)}Z`;
  const chevron = (x, y, w, up, thick) => {
    const k = up ? -1 : 1, h = w * .42;
    return `M${r(x - w / 2)} ${r(y - k * h / 2)}L${r(x)} ${r(y + k * h / 2)}L${r(x + w / 2)} ${r(y - k * h / 2)}v${r(k * thick)}L${r(x)} ${r(y + k * (h / 2 + thick))}L${r(x - w / 2)} ${r(y - k * h / 2 + k * thick)}Z`;
  };

  // ================= Lamps =================
  // How far away, 0 at the car to 1 at the end of the road: far lamps are smaller, dimmer, cooler
  const depth = (C, y) => { const R = C.road; return y < R.car ? clamp((R.car - y) / (R.car - R.top)) : .25 + .45 * clamp((y - R.car) / (R.bot - R.car)); };
  const lampOf = (C, i) => i.faint ? 'off' : i.quiet ? 'quiet' : i.lead ? 'amber' : 'white';
  // One round lamp in its metal collar. k = size
  const lamp = (C, x, y, k, kind, o = 1) => { const q = 2.5 * k; return dot(x, y, q, `url(#${C.id}-${kind})`, o < 1 ? `opacity="${r(o)}"` : ''); };
  /* A gate: hard lamps side by side in one housing. n = 0: one tube without gaps, white hot from end to end. */
  const gate = (C, x, y, w, h, kind, n = 0) => {
    const [core, glass, rim] = C.t.lamp[kind], x0 = x - w / 2, y0 = y - h / 2, hot = kind === 'off' ? 0 : 1;
    if (!hot) return rect(x0, y0, w, h, 2, C.t.bg, `stroke="${rim}" stroke-width="1.5"`);
    let o = n ? '' : rect(x0 - 1.3, y0 - 1.3, w + 2.6, h + 2.6, 2.6, C.t.bg, 'opacity=".75"') + rect(x0, y0, w, h, 1.5, glass) + rect(x0 + .9, y - h * .3, w - 1.8, h * .6, 1, core);
    const st = w / n; for (let i = 0; i < n; i++) o += dot(x0 + st * (i + .5), y, h / 2, `url(#${C.id}-${kind})`);
    return o;
  };

  return { rect, path, stroke, line, icon, text, piece, chevron, lamp, gate, depth, clamp, mix, hexMix,

    // ================= Behind everything =================
    // Fills the road with its fixed things: edge lamps, paint, green threshold. light.js reads them from C.road.
    back(C) {
      const R = C.road, t = C.t, lamps = [], paint = [], k = R.hn / 26, calm = !C.scene.alerts.some(a => !a.muted && !a.passed), hear = !R.dead;
      const add = (x, y, size, p, kind, tt = 0) => lamps.push({ x, y, k: size, p, kind, rgb: kind === 'green' || kind === 'off' ? LIGHT.lin(t.lamp[kind][3]) : LIGHT.lin(hexMix(t.lamp.white[3], t.lamp.far[3], clamp(tt * 1.6))), tt, ...(calm && kind !== 'green' ? { streak: t.light.streak * 1.5, len: 20 } : {}), ...(kind === 'green' ? { len: calm ? 40 : 11, streak: calm ? .46 : .2, pool: calm ? .13 : .08 } : {}) });
      for (const way of [-1, 1]) for (let y = way < 0 ? R.near - 3 : R.far + 3; way < 0 ? y > R.top + 1 : y < R.bot - 6;) {
        const d = depth(C, y), size = mix(1.24, .38, Math.sqrt(d)) * Math.min(1, k * 1.05), hw = R.hw(Math.max(R.top, y));
        for (const s of [-1, 1]) add(R.cx + s * hw, y, size, mix(1, .4, Math.sqrt(d)) * (y < R.top ? .5 : 1), d > .3 ? 'far' : 'white', d);
        y += way * mix(24, 6.6, Math.sqrt(d)) * k;
      }
      R.lamps = lamps;
      // paint
      const bar = (y, h, f0, f1, a) => { const hw = R.hw(y); paint.push({ x: R.cx + f0 * hw, y: y - h / 2, w: (f1 - f0) * hw, h, a }); };
      for (const l of R.lines) bar(l.y, 1.7, -.86, .86, 1);
      for (const y of R.ticks) { bar(y, 1.3, -.86, -.5, .75); bar(y, 1.3, .5, .86, .75); }
      const z = R.zero * .7, n = 6, u = 2 * R.hn * .84 / (n * 1.75 - .75);
      for (const y of [R.near - 3 - z, R.far + 3]) for (let i = 0; i < n; i++) paint.push({ x: R.cx - R.hn * .84 + i * u * 1.75, y, w: u, h: z, a: 1 });
      for (const [a, b, s] of [[R.near - R.zero - 5, R.top + 4, -1], [R.far + R.zero + 5, R.bot - 4, 1]]) for (let y = a; s < 0 ? y > b : y < b;) {
        const d = depth(C, y), len = mix(9, 3, d); if (!R.lines.some(l => Math.abs(l.y - (y + s * len / 2)) < len / 2 + 3)) paint.push({ x: R.cx - .8, y: s < 0 ? y - len : y, w: 1.6, h: len, a: .8 }); y += s * len * 1.9;
      }
      R.paint = paint;
      // green: the threshold, level with the car. It is lit while the app listens.
      const S0 = C.seats?.line; if (S0 && !S0.word && !C.scene.parked) {
        const p = calm ? 1 : .55, st = C.land ? 12.5 : 11.5, kind = hear ? 'green' : 'off', L = C.g.list, y = R.car, g = [];
        for (let x = L.x + 26; x <= L.x + L.w - 2; x += st) g.push(x);
        if (!C.land) for (let x = R.labL + 3; x < R.cx - R.plateW / 2 - 7; x += st) g.push(x);
        g.forEach((x, j) => { const v = .5 + .5 * Math.sin(j * 2.4 + 1) * Math.cos(j * 1.13), far = clamp((x - R.cx) / (L.x + L.w - R.cx)); add(x, y, calm ? .82 : .68, p * (1 - .45 * far), kind, 0); const l = lamps[lamps.length - 1]; if (hear) { l.len *= .55 + .8 * v; l.streak *= .8 + .5 * v; } });
      }
      const lit = [['on', '#ffffff', t.on], ['start', hexMix(t.start, '#ffffff', .16), t.start]].map(([n, a, b]) => `<radialGradient id="${C.id}-${n}" cx=".5" cy=".5" r=".62"><stop offset="0" stop-color="${C.night ? b : a}"/><stop offset="1" stop-color="${b}"/></radialGradient>`).join('');
      const defs = Object.entries(t.lamp).map(([n, [a, b, c]]) => `<radialGradient id="${C.id}-${n}" cx=".5" cy=".46" r=".54">${n === 'off' ? `<stop offset="0" stop-color="${b}"/><stop offset=".72" stop-color="${b}"/><stop offset=".9" stop-color="${c}"/>` : `<stop offset="0" stop-color="${a}"/><stop offset=".44" stop-color="${a}"/><stop offset=".62" stop-color="${b}"/><stop offset="1" stop-color="${c}"/>`}</radialGradient>`).join('');
      return `<defs>${defs}${lit}</defs>`;
    },
    front: C => '',

    // ================= The road =================
    // Crossbars: the lines of the scale run on over free ground as lamps. The same steps sideways look closer together far away, so they run towards the end of the runway.
    field(C, i) {
      const R = C.road, hear = !R.dead; if (!hear) return '';
      for (const l of i.lines) {
        if (!l.main) continue; const d = depth(C, l.y), back = l.y > R.car, x0 = R.cx + R.hw(l.y), d0 = back ? .3 : .16, n = C.land ? 12 : 8, st = (mix(i.x1 - 4, x0 + (i.x1 - x0) * (back ? .62 : C.land ? .5 : .36), clamp((d - d0) / (back ? .4 : 1 - d0)) ** .8) - x0) / (n - .3);
        for (let k = 1; k <= n; k++) { const x = x0 + st * (k - .3); if (x > i.x1 - 2) break; R.lamps.push({ x, y: l.y, k: mix(.95, .32, d ** .8), p: mix(1, .36, d) * (back ? .5 : 1) * (1 - k / (n + 9)), kind: 'far', rgb: LIGHT.lin(C.t.lamp.far[3]), field: true, tt: d, ...(C.scene.alerts.length ? {} : { streak: C.t.light.streak * 1.35, len: 20 }) }); }
      }
      return '';
    },
    road(C, R) {
      const t = C.t, on = (C.marks ?? []).filter(m => !m.faint && !m.quiet && (m.form === 'slab' || m.form === 'edge')); let o = '';
      for (const l of R.lines) if (!R.off) o += text(l.label, t.label);
      for (const l of R.lamps) {
        // lamps between the least and the most distance take the light of the alert
        const m = !l.field && l.kind !== 'green' && on.filter(m => m.form === 'slab' ? l.y > m.y0 - 1 && l.y < m.y1 + 1 : m.half === 'both' || (m.half === 'ahead') === (l.y < R.car)).sort((a, b) => b.lead - a.lead)[0];
        const kind = R.dead ? 'off' : m && m.lead ? 'amber' : l.kind; o += lamp(C, l.x, l.y, l.k * (m ? 1.15 : 1), kind, l.field ? clamp(.4 + l.p) : 1);
      }
      return o;
    },
    // The speed is painted between the threshold stripes, where a runway carries its number. It never moves.
    car(C, i) {
      const t = C.t;
      return i.texts.map((q, k) => text(q, k || i.off ? t.unit : t.speed, 'data-m')).join('');
    },

    // ================= Marks on the road =================
    bar(C, m) {
      const kind = lampOf(C, m); C.lights.push({ type: 'pool', id: m.id, x: m.x, y: m.y, w: m.w, rgb: C.t.lamp[kind][3], p: m.quiet || m.faint ? .02 : m.lead ? .6 : .13, r: m.lead ? 11 : 6, q: m.quiet || m.faint ? 0 : m.lead ? 1.2 : .55, len: m.lead ? 24 : 17 });
      return gate(C, m.x, m.y, m.w, m.h, kind);
    },
    slab(C, m) {
      const R = C.road, kind = lampOf(C, m), ahead = m.half === 'ahead', near = ahead ? m.y1 : m.y0, far = ahead ? m.y0 : m.y1, k = ahead ? -1 : 1, ends = m.open ? [near] : [near, far], mk = C.t.lamp[kind];
      const cx = y => R.cx + (m.f0 + m.f1) / 2 * R.hw(y), wd = y => (m.f1 - m.f0) * R.hw(y); let o = '';
      if (!m.faint) C.lights.push({ type: 'stretch', id: m.id, y0: m.y0, y1: m.y1, yg: m.yg, f0: m.f0, f1: m.f1, rgb: mk[3], p: m.lead ? .26 : m.quiet ? .02 : .085 });
      else for (const f of [m.f0, m.f1]) o += stroke(`M${onRoad(C, f, near)}L${onRoad(C, f, far)}`, C.t.tick, 1.75, 'stroke-dasharray="4 4"');
      if (m.open) { const x = cx(far), y = far - k * 7, c = m.faint ? C.t.tick : mk[1]; o += path(chevron(x, y - k * 5, 15, ahead, 4) + chevron(x, y - k * 14, 15, ahead, 4), c); }
      for (const y of ends) o += gate(C, cx(y), y, wd(y), S.slabEnd, kind, Math.round(wd(y) / 5.4));
      if (m.yg != null && !m.faint) o += gate(C, cx(m.yg), m.yg, wd(m.yg) + 2 * S.guessOut, m.lead ? S.guessLead : S.guess, kind);
      return o;
    },
    beside(C, m) {
      const kind = lampOf(C, m), h = m.y1 - m.y0, n = h > 50 ? 3 : 1, st = h / n; let o = '';
      for (const s of m.sides) {
        const x = C.road.cx + s * (m.x + 1), w = 6; C.lights.push({ type: 'pool', id: m.id, x, y: (m.y0 + m.y1) / 2, w: 2, rgb: C.t.lamp[kind][3], p: m.lead ? .4 : m.quiet || m.faint ? .02 : .1, r: 9, q: m.quiet || m.faint ? 0 : m.lead ? .5 : .22, len: 26 });
        for (let k = 0; k < n; k++) { const y = m.y0 + st * (k + .5), lean = n === 3 ? s * (k - 1) * 9 : 0, X = x - (lean ? s * 1.6 : 0); o += `<g transform="rotate(${90 + lean} ${r(X)} ${r(y)})">${gate(C, X, y, st - 3.5, 5.5, kind)}</g>`; }
      }
      return o;
    },
    around(C, m) {
      const kind = lampOf(C, m), mk = C.t.lamp[kind], R = C.road; let o = '';
      for (const p of m.parts) {
        const d = piece(C, p.y0, p.y1, -p.f, p.f); if (!m.faint) C.lights.push({ type: 'stretch', id: m.id, y0: p.y0, y1: p.y1, yg: null, f0: -p.f, f1: p.f, rgb: mk[3], p: m.lead ? .09 : .03 });
        o += stroke(d, C.t.bg, 5, 'opacity=".7"') + stroke(d, mk[1], 2.4, 'stroke-dasharray="8 4"');
        if (p.yg != null) for (const s of [-1, 1]) { const hw = R.hw(p.yg) * p.f; o += gate(C, R.cx + s * hw * .75, p.yg, hw * .5, S.guess, kind); }
      }
      // a ring of lamps round the car
      const x = m.x + 1, y0 = m.y0, h = m.y1 - m.y0, q = 16, L = 2 * (2 * x - 2 * q) + 2 * (h - 2 * q) + 2 * Math.PI * q, n = Math.round(L / 13);
      const d = `M${r(R.cx)} ${r(y0)}H${r(R.cx + x - q)}a${q} ${q} 0 0 1 ${q} ${q}V${r(y0 + h - q)}a${q} ${q} 0 0 1 ${-q} ${q}H${r(R.cx - x + q)}a${q} ${q} 0 0 1 ${-q} ${-q}V${r(y0 + q)}a${q} ${q} 0 0 1 ${q} ${-q}Z`;
      const dash = `pathLength="${n * 12}" stroke-dasharray="8 4"`;
      return o + stroke(d, C.t.bg, 8, 'opacity=".7"') + stroke(d, mk[1], 5.2, dash) + stroke(d, mk[0], 2, dash);
    },
    // No distance: the edge lamps of that half burn, nothing lies on the runway.
    edge(C, m) {
      const R = C.road, kind = lampOf(C, m), runs = { ahead: [[R.top, R.near]], behind: [[R.far, R.bot]], both: [[R.top, R.near], [R.far, R.bot]] }[m.half], mk = C.t.lamp[kind]; let o = '';
      for (let [a, b] of runs) {
        if (m.half === 'both') { if (a < R.car) b = Math.min(b, m.y0 - 7); else a = Math.max(a, m.y1 + 7); } // clear of the ring round the car
        if (!m.faint) C.lights.push({ type: 'stretch', id: m.id, y0: a, y1: b, yg: null, f0: -.95, f1: .95, rgb: mk[3], p: m.lead ? .10 : .035 });
        const ys = R.lamps.filter(l => !l.field && l.kind !== 'green' && l.x < R.cx && l.y > a - 4 && l.y < b + (m.half === 'both' && a < R.car ? 0 : 4) && !(m.half === 'both' && a > R.car && l.y < a)).map(l => l.y).sort((p, q) => p - q);
        ys.forEach((y, j) => {
          const gap = Math.min(j ? y - ys[j - 1] : 99, j + 1 < ys.length ? ys[j + 1] - y : 99), e = depth(C, y), h = gap * .66, w = mix(m.lead ? 5.6 : 4.6, m.lead ? 3.8 : 3, e);
          for (const s of [-1, 1]) { const x = R.cx + s * (R.hw(y) - m.n * 8); o += rect(x - w / 2 - 1, y - h / 2 - 1, w + 2, h + 2, 2, C.t.bg, 'opacity=".6"') + rect(x - w / 2, y - h / 2, w, h, 1.3, mk[1]) + rect(x - w * .22, y - h / 2 + 1, w * .44, h - 2, .8, mk[0]); }
        });
      }
      return o;
    },
    // Closing fast: arrows of light run from the mark to the car, each one brighter than the one before.
    closing(C, m) {
      const to = m.to + (m.up ? 5 : -5), n = Math.max(1, Math.floor(Math.abs(to - m.from) / 14)), st = (to - m.from) / n, q = C.marks.find(q => q.a.fastClosing), mk = C.t.lamp[q?.lead ? 'amber' : 'white']; let o = '';
      for (let i = 0; i < n; i++) { const y = m.from + st * (i + .5), w = C.road.hw(y) * 1.15; o += path(chevron(C.road.cx, y + (m.up ? 2 : -2), w, m.up, 4.6), i > n * .6 ? mk[0] : mk[1], `opacity="${r(.55 + .45 * (i + 1) / n)}"`); }
      return o;
    },

    // ================= Between the road and the rows =================
    link(C, l) {
      const kind = lampOf(C, l), mk = C.t.lamp[kind], w = l.lead ? S.linkLead : S.link, dy = l.y1 - l.y0, k = Math.sign(dy), x1 = l.x1 - 6, q = Math.min(7, Math.abs(dy) / 2, l.cx - l.x0, x1 - l.cx);
      const d = dy ? `M${r(l.x0)} ${r(l.y0)}H${r(l.cx - q)}q${r(q)} 0 ${r(q)} ${r(k * q)}V${r(l.y1 - k * q)}q0 ${r(k * q)} ${r(q)} ${r(k * q)}H${r(x1)}` : `M${r(l.x0)} ${r(l.y0)}H${r(x1)}`;
      if (l.dash) return stroke(d, C.t.tick, w, 'stroke-dasharray="4 4"');
      const run = `pathLength="1" data-link="${l.id}"`; return stroke(d, C.t.bg, w + 2.4, 'opacity=".6"') + stroke(d, mk[1], w, run) + (l.lead ? stroke(d, mk[0], 1.1, run) : '');
    },
    stub: (C, l) => line(l.x0, l.y, Math.min(l.x1, C.g.list.x), l.y, C.t.lamp[lampOf(C, l)][1], S.link + .5),
    // The threshold: green lamps from the car across the whole ground. Above it is ahead. The lamps are in C.road.lamps.
    carline(C, i) {
      const t = C.t, h = i.h, w = h * .56, x = i.x0 + 4, y = i.y - h / 2, p = (a, b) => `${r(x + w * a)} ${r(y + h * b)}`;
      const body = `M${p(.06, .2)}Q${p(.1, 0)} ${p(.5, 0)}Q${p(.9, 0)} ${p(.94, .2)}L${p(.94, .3)}L${p(1.12, .34)}L${p(1.1, .39)}L${p(.94, .39)}L${p(.94, .88)}Q${p(.92, 1)} ${p(.5, 1)}Q${p(.08, 1)} ${p(.06, .88)}L${p(.06, .39)}L${p(-.1, .39)}L${p(-.12, .34)}L${p(.06, .3)}Z`,
        pane = `M${p(.2, .5)}L${p(.8, .5)}Q${p(.86, .4)} ${p(.88, .33)}Q${p(.5, .25)} ${p(.12, .33)}Q${p(.14, .4)} ${p(.2, .5)}ZM${p(.22, .8)}L${p(.78, .8)}L${p(.84, .9)}Q${p(.5, .94)} ${p(.16, .9)}Z`;
      return path(body + pane, t.speed, 'fill-rule="evenodd"');
    },
    divider: (C, i) => text(i.text, C.t.head) + line(i.x0, i.y, i.x1, i.y, C.t.lamp.green[2], 2),

    // ================= A row =================
    // Its tones: the leader amber, the others by distance, warm and near to cool and far
    rowTone(C, i) {
      const t = C.t; if (i.quiet) return t.quiet; if (i.lead && !i.faint) return t.lead;
      return { ...t.row, ink: hexMix(t.row.ink, t.rowFar.ink, i.far), mark: hexMix(t.row.mark, t.rowFar.ink, i.far) };
    },
    row(C, i, c) {
      const t = C.t.slab, l = C.links.find(q => q.id === i.id), sy = clamp((l?.y1 ?? i.y + i.h / 2) - i.y, 10, i.h - 10), f = Math.round(i.far * 4) / 4, a = t.near, b = t.far;
      const big = i.mode === 'hero' || i.mode === 'panel', wide = C.land && !big
      const tone = i.quiet || i.faint ? t.quiet : i.lead ? t.lead : { ...a, hot: hexMix(a.hot, b.hot, f), deep: hexMix(a.deep, b.deep, f), base: hexMix(a.base, b.base, f), p: mix(a.p, b.p, f) }, z = clamp(i.h / 137, .75, 1.6);
      /* The light yields to the words: no text may stand on more light than leaves it 7 : 1 (cap). The wash gets weaker and the hot spot smaller until that holds. */
      // A slab that stands alone has room for the whole fall of the light: a wide bright mouth, and almost black at its far end.
      const K = big && i.lead ? 1.75 : 1.2, ax = r(tone.ax * (big ? (C.land ? 1.6 : 1.45) : 1)), ay = r(tone.ay * z * (big ? 1.2 : 1)), cap = (i.lead ? t.lead.cap : t.near.cap) * (big ? 1.12 : 1), wash = tone.p, dim = { p: wash, spot: tone.spot, rx: big ? 12 : 20, ry: big ? 24 : 16 };
      if (!i.quiet && !i.faint) for (const q of i.texts) {
        const w = C.width(q.s, q.z, q.role, q.wd), x0 = q.x - (q.a === 'middle' ? w / 2 : q.a === 'end' ? w : 0) - i.x, y0 = q.y - q.z * .72 - i.y - sy, y1 = q.y - i.y - sy, dy = y0 > 0 ? y0 : y1 < 0 ? y1 : 0, d2 = ((x0 + 5) / ax) ** 2 + (dy / (ay * (1 + x0 / (C.w - i.x) * .8))) ** 2;
        dim.p = Math.min(dim.p, cap * .62 * (1 + d2) ** K); const h2 = ((x0 + 2) / dim.rx) ** 2 + (dy / dim.ry) ** 2, need = (dim.spot / (cap * .17)) ** (2 / 3) - 1; if (h2 < need) { const k = Math.sqrt(h2 / need); dim.rx *= k; dim.ry *= k; }
      }
      for (const k in dim) dim[k] = Math.round(dim[k] * 1000) / 1000;
      C.lights.push({ type: 'slab', id: i.id, x: i.x, y: i.y, w: C.w - i.x + 8, h: i.h, r: Array(4).fill(S.row), sy, tone: { ...tone, ...dim, ax, ay, k: K } });
      if (i.quiet || i.faint) return '';
      // the lens through which the light comes in
      const k = C.t.lamp[i.lead ? 'amber' : 'white'], h = i.lead ? 17 : 11, y = i.y + sy;
      return rect(i.x - 1.6, y - h / 2, 4.2, h, 2, k[1]) + rect(i.x - .4, y - h / 2 + 2.2, 1.8, h - 4.4, .9, k[0]);
    },
    // Kind inside, direction on the rim: a lit arrow when it is known, a row of lamps as wide as the doubt when it is not.
    ring(C, i, c) {
      const { cx, cy, D } = i, R = D * .345, s = D * .41, at = (deg, q) => `${r(cx + q * Math.sin(deg * Math.PI / 180))} ${r(cy - q * Math.cos(deg * Math.PI / 180))}`;
      const arc = (b, u, w, col) => stroke(`M${at(b - u, R)}A${r(R)} ${r(R)} 0 ${u > 90 ? 1 : 0} 1 ${at(b + u, R)}`, col, w), th = D * .098;
      const lead = c === C.t.lead, glass = lead ? C.t.lamp.amber[1] : c.mark, core = lead ? C.t.lamp.amber[0] : c.mark;
      const lit = (b, u) => { const n = Math.max(1, Math.round(2 * u / 13.5)), st = 2 * u / n; let o = ''; for (let k = 0; k < n; k++) { const m = b - u + st * (k + .5), v = st / 2 - 1.6; o += arc(m, v, th, glass) + (lead ? arc(m, Math.max(.5, v - 1.6), th * .42, core) : ''); } return o; };
      let o = icon(i.kind, cx - s / 2, cy - s / 2, s, c.ink, i.solid ? 'solid' : 'outline');
      if (i.dashed) { for (let k = 0; k < 12; k++) o += arc(k * 30, 8.8, th, glass) + (lead ? arc(k * 30, 7, th * .42, core) : ''); return o; }
      if (i.point == null) {
        o += arc(0, 179.9, 1.5, c.rim);
        for (const [b, u] of i.arcs) o += i.faint ? [-.66, 0, .66].map(k => arc(b + u * k, u * .22, th * .8, c.ink)).join('') : lit(b, u);
        return o;
      }
      const b = i.point, base = R + D * .015, tip = R + D * .19, half = D * .115, gap = Math.atan((half + 3) / R) * 180 / Math.PI, a = b * Math.PI / 180, side = k => `${r(cx + base * Math.sin(a) + k * half * Math.cos(a))} ${r(cy - base * Math.cos(a) + k * half * Math.sin(a))}`;
      return o + arc(b + 180, 180 - gap, 1.5, c.rim) + path(`M${side(-1)}Q${at(b, base + 1.5)} ${side(1)}L${at(b, tip)}Z`, glass, `stroke="${glass}" stroke-width="2.6" stroke-linejoin="round"`);
    },
    sign(C, i, c) {
      const { x, y, z } = i, m = x + z / 2, h = z / 2;
      if (i.way === 'mute') return icon('muteone', x - 2, y - z * .62, z * 1.2, c.ink);
      if (i.way === 'eq') return rect(x, y - z * .30, z, z * .17, z * .085, c.ink) + rect(x, y + z * .13, z, z * .17, z * .085, c.ink);
      const bar = rect(x, y + h - z * .15, z, z * .15, z * .075, c.mark), top = y - h, low = y + h - z * .25, a = z * .36, k = i.way === 'in', w = z * .16;
      const [tail, tip] = k ? [top, low - w * .5] : [low - w * .5, top + w * .6], n = tip + (k ? -1 : 1) * a;
      return bar + stroke(`M${r(m)} ${r(tail)}V${r(tip)}M${r(m - a)} ${r(n)}L${r(m)} ${r(tip)}L${r(m + a)} ${r(n)}`, c.ink, w, 'stroke-linecap="round" stroke-linejoin="round"');
    },
    fast(C, i, c) {
      const st = 16, n = Math.floor((i.h - 8) / st), y0 = i.y + (i.h - 8 - n * st) / 2; let o = '';
      for (let k = 0; k < n; k++) o += path(chevron(i.x + i.w / 2, y0 + st * (k + .5) - 3, i.w, false, 6), k >= n - 2 ? c.ink : c.mark, `opacity="${r(.4 + .6 * (k + 1) / n)}"`);
      return o + rect(i.x, i.y + i.h - 4.5, i.w, 4.5, 2, c.ink);
    },
    stair(C, i, c) {
      const w = i.w / 8;
      return Array.from({ length: 8 }, (_, k) => { const h = i.h * (k + 1.7) / 8.7; return rect(i.x + k * w, i.y - h, w - 1.3, h, .8, k < i.n ? c.ink : c.off); }).join('');
    },
    strength(C, i, c) {
      const w = (i.w + 3) / 8, lead = c === C.t.lead;
      return Array.from({ length: 8 }, (_, k) => k < i.n ? rect(i.x + k * w, i.y, w - 3, i.h, 3, lead ? C.t.lamp.amber[1] : c.mark) + (lead ? rect(i.x + k * w + 3, i.y + i.h * .33, w - 9, i.h * .34, 2, C.t.lamp.amber[0]) : '') : rect(i.x + k * w + .75, i.y + .75, w - 4.5, i.h - 1.5, 2.5, 'none', `stroke="${c.rim}" stroke-width="1.5"`)).join('');
    },
    rowText(C, i, c) {
      if (!i.hollow) return text(i, i.soft ? c.soft : c.ink, 'data-m') + (c.fig && (i.role === 'num' || i.role === 'tilde') ? `<linearGradient id="${C.id}-f${Math.round(i.y)}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${r(i.y - i.z * .69)}" y2="${r(i.y)}"><stop offset=".15" stop-color="${c.fig[0]}"/><stop offset="1" stop-color="${c.fig[1]}"/></linearGradient>` + text(i, `url(#${C.id}-f${Math.round(i.y)})`, 'data-kit aria-hidden="true"') : '');
      const id = `${C.id}-h${Math.round(i.x)}-${Math.round(i.y)}`, w = Math.max(1.4, i.z * .03);
      const cut = `<filter id="${id}" x="-5%" y="-5%" width="110%" height="110%"><feMorphology in="SourceAlpha" operator="erode" radius="${r(w)}" result="in"/><feComposite in="SourceGraphic" in2="in" operator="out"/></filter>`;
      return cut + text(i, c.ink, `filter="url(#${id})" data-m`);
    },
    chip: (C, i, c) => rect(i.x, i.y, i.w, i.h, Math.min(S.chip + i.h * .1, i.h / 2), c.chip) + text(i.label, c.chipInk),

    // ================= Head line =================
    count(C, i) {
      const { x, y, z } = i, col = C.t.head, j = `stroke="${col}" stroke-width="2.4" stroke-linejoin="round"`, tri = (a, b) => `M${r(a)} ${r(y - z * .36)}V${r(y + z * .36)}L${r(b)} ${r(y)}Z`;
      if (i.way === 'beside') return path(tri(x + z * .5, x + 1) + tri(x + z * .76, x + z * 1.24 - 1), col, j);
      if (i.way === 'unknown') {
        const R = z * .4, p = a => `${r(x + z / 2 + R * Math.sin(a))} ${r(y - R * Math.cos(a))}`, d = Array.from({ length: 6 }, (_, k) => `M${p(k * 1.047 - .3)}A${r(R)} ${r(R)} 0 0 1 ${p(k * 1.047 + .3)}`).join('');
        return stroke(d, col, 3.6);
      }
      const k = i.way === 'ahead' ? 1 : -1;
      return path(`M${r(x + 1)} ${r(y + k * z * .35)}H${r(x + z - 1)}L${r(x + z / 2)} ${r(y - k * z * .36)}Z`, col, j);
    },
    headText: (C, i) => text(i, i.soft ? C.t.headSoft : C.t.head, 'data-m'),
    dot(C, i) { C.lights.push({ type: 'pool', id: 'hear', x: i.x, y: i.y, w: 2, rgb: C.t.lamp.green[3], p: .22, r: 7, q: .5, len: 13 }); return lamp(C, i.x, i.y, 2.1, 'green'); },
    plate: (C, i) => { C.lights.push({ type: 'aura', id: 'plate', x: i.x, y: i.y, w: i.w, h: i.h, r: Array(4).fill(S.plate), rgb: C.t.on, p: C.night ? .02 : .06, reach: 22 }); return rect(i.x, i.y, i.w, i.h, S.plate, C.t.on) + (i.icon ? icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, C.t.onInk) : '') + i.texts.map(q => text(q, C.t.onInk)).join(''); },
    deaf(C, i) {
      const t = C.t, id = C.id + '-deaf', n = Math.ceil((i.bars + i.h) / 14); let d = '';
      for (let k = 0; k < n; k++) d += `M${i.x + k * 14 - i.h} ${i.y + i.h}l${i.h} ${-i.h}h7l${-i.h} ${i.h}Z`;
      C.lights.push({ type: 'aura', id: 'deaf', x: i.x, y: i.y, w: i.w, h: i.h, r: [0, 0, 0, 0], rgb: t.on, p: C.night ? .02 : .07, reach: 46 });
      let o = rect(i.x, i.y, i.w, i.h, 0, t.on) + `<clipPath id="${id}"><rect x="${i.x}" y="${i.y}" width="${i.bars}" height="${i.h}"/></clipPath><g clip-path="url(#${id})">${path(d, t.onInk)}</g>`;
      o += icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, t.onInk) + i.texts.map(q => text(q, t.onInk)).join('');
      if (i.chip) o += rect(i.chip.x, i.chip.y, i.chip.w, i.chip.h, S.plate, t.onInk) + icon('soundoff', i.chip.x + 9, i.chip.y + i.chip.h / 2 - 11, 22, t.on) + text(i.chip.label, t.on);
      return o;
    },
    fieldText: (C, i) => text(i, i.soft ? C.t.headSoft : C.t.head, 'data-m'),

    // ================= Keys: smooth dry plates set into the wet ground =================
    key(C, k) {
      const t = C.t, cs = k.corners ?? Array(4).fill(20), lead = C.scene.alerts.some(a => a.id === C.lead && !a.muted && !a.passed);
      const [tone, ink, sub] = { main: [lead ? 'main' : 'mainW', t.keyInk, t.keySub], plain: ['key', t.keyInk, t.keySub], on: [null, t.onInk, t.onInk], dim: ['dim', t.keyQuiet, t.keyQuiet], stop: ['dim', t.keyInk, t.keySub] }[k.look];
      const [a, b, c, d] = cs, { x, y, w, h } = k, shape = `M${r(x + a)} ${r(y)}H${r(x + w - b)}a${b} ${b} 0 0 1 ${b} ${b}V${r(y + h - c)}a${c} ${c} 0 0 1 ${-c} ${c}H${r(x + d)}a${d} ${d} 0 0 1 ${-d} ${-d}V${r(y + a)}a${a} ${a} 0 0 1 ${a} ${-a}Z`;
      const start = k.id === 'Start listening', bg = start ? t.start : t.on, I = start ? t.startInk : ink;
      if (tone) C.lights.push({ type: 'slab', id: 'key ' + k.id, x, y, w, h, r: cs, sy: k.look === 'main' && k.icon ? k.icon.y + k.icon.z / 2 - y : h / 2, tone: t.slab[tone] }); const lens = k.look === 'main' ? t.lamp[lead ? 'amber' : 'white'] : null;
      if (!tone) C.lights.push({ type: 'aura', id: 'key ' + k.id, x, y, w, h, r: cs, rgb: bg, p: C.night ? .03 : start ? .07 : .05, reach: start ? 64 : 22 });
      return path(shape, tone ? '#000' : bg, `data-touch="${k.id}"${tone ? ' fill-opacity="0"' : ''}`) + (tone ? '' : path(shape, `url(#${C.id}-${start ? 'start' : 'on'})`, 'pointer-events="none"')) + (k.icon ? icon(k.icon.kind, k.icon.x, k.icon.y, k.icon.z, lens && lead ? lens[1] : I) : '') + k.texts.map(i => text(i, start ? I : i.sub ? sub : ink, tone ? 'data-m' : '')).join('');
    },
  };
})();
