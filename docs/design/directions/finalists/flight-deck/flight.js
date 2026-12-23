/* Flight Deck drawing. One function draws every driving frame from facts: FD.draw(state) -> SVG string.
 * Nothing here is a picture: a few static gradients, one distance law, one shape rule, one table of seats.
 *
 * THE PICTURE    upper half = synthetic vision, the world in front of you: sky, three ridges that turn with your heading, a meshed
 *                land, one road with solid edges. Scenery: it carries no data. It ends at your own line.
 *                lower half = the panel: your heading while nothing else needs the room, and whatever is behind you.
 * DISTANCE LAW   y(d) = horizon + (own line - horizon) * K / (d + K), K = 350 ft. Plain perspective, so the foot of the sign, the lit road
 *                and the tape on the right agree. Behind you, tape only: y(d) = own line + (panel end - own line) * d / (d + K).
 * SIGN           a plate. What it stands on is the answer to "where exactly":
 *                one post with a point = bearing known within 15 degrees; no post but a lit stretch of road = a sector, as long as the doubt;
 *                two blunt legs down to your own line = beside you, side unknown (one leg = side known); nothing = no distance, then the horizon
 *                lights up. Behind you: a solid wedge outside the plate = bearing known, no wedge = a sector.
 *                a bracket in front of you AND behind you = it moves with you, front or rear unknown: the road stays dark. An aircraft hangs in the sky:
 *                no post, no lit road, no tape, a solid wedge on the upper edge. A direction that is not in the list is unknown, never ahead.
 * SEATS          the leading alert has one half of the screen: ahead, beside and with = the sky, behind and passed = the panel, unknown = a disc
 *                around you with its words under it. Everything else (second alert, area activity, a lost source) takes the OTHER half. So no
 *                pair can meet. See others(). There a lost source comes before the area, and the rows are measured before they are drawn: stack().
 * LOOKS          full = amber plate, black words: heard now. memory = black plate, WHITE frame and white solid post: known from before, not heard.  night = black plate, amber line and number: live, night setting. muted = black plate,
 *                GREY line, WHITE number, crossed bell. faint = grey broken line, grey number a third smaller. passed = grey line, no number.
 *
 * state: { layout: 'p' 412x915 | 'q' 360x640 | 'l' 915x412 | 's' 640x360, big (font scale 2.0), speed, trend, heading (the last one is held while you stand), alert, second, night,
 *          muted (minutes left), quiet (Quiet Ride keeps this silent), menu (opened while driving), soundOff, noGps, deaf, area, idle, road, lab, wake }
 * alert: { kind, name, name2, b (bearing, degrees clockwise from straight ahead; place() then gives where, side and whereText), lo, hi (a range), where: 'ahead' | 'beside' | 'behind' | 'with' | 'unknown', side: -1 | 1 | undefined, exact, dist (ft), num, unit,
 *          whereText, note (a fact: never left out), trend (a helper: left out when room is short), level: 'alert' | 'faint' | 'passed', band, freq } */
window.FD = (() => {
  const K = 350, v = n => `var(--${n})`, r1 = n => Math.round(n * 10) / 10, r2 = n => Math.round(n * 100) / 100;
  const clamp = (t, a = 0, b = 1) => Math.max(a, Math.min(b, t)), lerp = (a, b, t) => a + (b - a) * clamp(t);
  let uid = 0;
  const lo = a => a.lo != null ? a.lo / a.dist : .7, hi = a => a.hi != null ? a.hi / a.dist : 1.45; // an estimate is a stretch from 0.7 to 1.45 of its number, never a mark. A range (100 to 300 ft) brings its own ends in lo and hi

  // B612 letter widths in 1/100 em, from space to ~. Bold and regular are equally wide. On Android the text measurer does this
  const ADV = [35,35,40,85,55,90,70,20,45,45,55,60,25,45,30,55,65,65,65,65,65,65,65,65,65,65,30,25,65,50,65,55,100,65,65,60,65,60,55,65,70,30,45,60,55,90,75,80,60,80,65,55,60,70,65,95,65,60,60,45,55,50,75,55,55,53,60,50,60,55,40,60,60,30,30,55,35,90,60,60,60,60,40,45,40,60,55,75,55,55,50,65,20,60,75];
  const tw = (s, size) => [...s].reduce((n, c) => n + (ADV[c.charCodeAt(0) - 32] ?? 60), 0) * size / 100;
  // font scale 2.0 on Android 14 and later: small type doubles, large type hardly grows
  const F2 = [[8, 16], [10, 20], [12, 24], [14, 26], [18, 30], [20, 34], [24, 36], [30, 38], [100, 100]];
  const grow = q => { for (let i = 1; i < F2.length; i++) if (q <= F2[i][0]) { const [a, b] = [F2[i - 1], F2[i]]; return r1(a[1] + (b[1] - a[1]) * (q - a[0]) / (b[0] - a[0])); } return q; };

  /* hz horizon, yr your own line, end lower end of the panel, cx road axis, slope road width, x0..x1 the open view beside the speed tape.
   * sky / pan: lower edge y1 of the plate, wanted figure height cap, wanted pictogram ic. sign() gives way in this order: figures, pictogram, words */
  const P = { W: 412, H: 915, hz: 322, yr: 518, end: 790, cx: 242, slope: .4, x0: 72, x1: 412, tape: { x: 0, w: 72, y0: 79, px: 10, wx: 5 }, cap: 50, right: { x: 352, w: 60 }, form: 'col', hill: 1, trend: 1,
    ann: { x: 0, w: 412, y: 37, h: 42, big: 25, small: 21 }, name: 38, min: 32, where: 26, note: 20, unit: 31,
    sky: { y1: 300, cap: 74, ic: 53 }, pan: { y1: 779, cap: 74, ic: 51 }, word: { ic: 88, size: 58 },
    disc: { r: 84, ic: 108 }, block: [24, 84], tile: 62, second: { y: 630, step: 32 }, line: 26, rose: { r: 226, top: 588 }, key: { y: 801, h: 84, x: [8, 107, 206, 304], w: [76, 76, 76, 100] }, save: [324, 700, 80, 82] };
  const LAYOUT = {
    p: P,
    pB: { ...P, end: 772, trend: 0, ann: { ...P.ann, bare: 1 }, pan: { ...P.pan, y1: 762 }, second: { y: 634, step: 39 }, key: { y: 781, h: 110, pad: 6, q: 28 }, save: [324, 690, 80, 76] },
    q: { ...P, W: 360, H: 640, hz: 248, yr: 350, end: 550, cx: 211, slope: .6, x0: 62, x1: 360, tape: { x: 0, w: 62, y0: 66, px: 9, wx: 3 }, cap: 44, right: null, hill: .72, trend: 0,
      ann: { x: 0, w: 360, y: 34, h: 32, big: 23, small: 20 }, name: 31, min: 27, where: 25, note: 19, unit: 27,
      sky: { y1: 238, cap: 54, ic: 39 }, pan: { y1: 543, cap: 54, ic: 36 }, word: { ic: 70, size: 48 },
      disc: { r: 62, ic: 80 }, block: [20, 56], tile: 50, second: { y: 442, step: 29 }, line: 24, rose: { r: 190, top: 404 }, key: { y: 557, h: 66, x: [6, 91, 176, 260], w: [64, 64, 64, 94] }, save: [288, 482, 64, 62] },
    l: { ...P, W: 915, H: 412, hz: 212, yr: 290, end: 412, cx: 464, slope: 1.5, x0: 122, x1: 806, tape: { x: 48, w: 74, y0: 26, px: 10, wx: 52 }, cap: 52, right: { x: 746, w: 60 }, form: 'row', hill: .78,
      ann: { x: 122, w: 684, y: 27, h: 33, big: 26, small: 21 }, name: 37, min: 32, where: 27, note: 21, unit: 30,
      sky: { y1: 199, cap: 69, ic: 68, h: 86 }, pan: { y1: 396, cap: 69, ic: 68, h: 86 },
      disc: { r: 58, ic: 76 }, block: [24, 60], tile: 58, second: { y: 338, step: 30 }, line: 26, rose: { r: 300, top: 322 }, rail: { x: 806, y0: 32, w: 97, h: 72 }, save: null },
    s: { ...P, W: 640, H: 360, hz: 184, yr: 247, end: 360, cx: 322, slope: 1.3, x0: 110, x1: 534, tape: { x: 48, w: 62, y0: 24, px: 9, wx: 48 }, cap: 45, right: null, form: 'row', split: 1, hill: .6,
      ann: { x: 110, w: 424, y: 25, h: 28, big: 24, small: 20 }, name: 32, min: 30, where: 26, note: 20, unit: 29,
      sky: { y1: 175, cap: 65, ic: 56, h: 74 }, pan: { y1: 344, cap: 49, ic: 47, h: 59 },
      disc: { r: 47, ic: 60 }, block: [20, 50], tile: 52, second: { y: 293, step: 28 }, line: 24, rose: { r: 230, top: 274 }, rail: { x: 534, y0: 30, w: 97, h: 62 }, save: [456, 288, 70, 62] },
  };
  LAYOUT.qB = { ...LAYOUT.q, hz: 262, yr: 360, end: 528, ann: { ...LAYOUT.q.ann, h: 37, bare: 1 }, tape: { ...LAYOUT.q.tape, y0: 71 }, sky: { y1: 253, cap: 48, ic: 34 }, pan: { y1: 521, cap: 48, ic: 32 }, second: { y: 440, step: 34 }, key: { y: 534, h: 90, pad: 3.5, q: 25.5 }, save: null, saveTape: [2, 440, 58, 82] };
  LAYOUT.lB = { ...LAYOUT.l, trend: 0, ann: { ...LAYOUT.l.ann, h: 40, bare: 1 }, sky: { ...LAYOUT.l.sky, h: 92 }, second: { y: 340, step: 38 }, rail: { ...LAYOUT.l.rail, q: 28, h: 70, tall: 94 } };
  LAYOUT.sB = { ...LAYOUT.s, trend: 0, ann: { ...LAYOUT.s.ann, h: 33, bare: 1 }, sky: { ...LAYOUT.s.sky, y1: 176 }, second: { y: 292, step: 36 }, rail: { ...LAYOUT.s.rail, q: 26, h: 58, tall: 84 } };


  // ---- the land. A relief that is the same all round the compass, so the ridges move past as you turn. Straight facets, no pictures
  const hash = (n, q) => { const t = Math.sin(n * 127.1 + q * 311.7) * 43758.5453; return t - Math.floor(t); };
  const facet = (deg, step, q) => { const N = Math.round(360 / step), t = (((deg % 360) + 360) % 360) / step, i = Math.floor(t), a = hash(i % N, q), b = hash((i + 1) % N, q); return a + (b - a) * (t - i); };
  const ridge = (deg, q) => .62 * facet(deg, 15, q) + .27 * facet(deg, 6, q + 7) + .11 * facet(deg, 2.5, q + 13); // 0..1
  const bump = (k, i) => { const f = (x, y) => hash(x * 3.7 + 11, y * 5.3 + 3) * 2 - 1, x = k * .55 + 40, y = i * .5, X = Math.floor(x), Y = Math.floor(y), e = t => t * t * (3 - 2 * t), u = e(x - X), w = e(y - Y); return (f(X, Y) * (1 - u) + f(X + 1, Y) * u) * (1 - w) + (f(X, Y + 1) * (1 - u) + f(X + 1, Y + 1) * u) * w; };
  // a fine grain of 0 to 3 steps of 255, so that the dark sky has no bands. On Android: one 128 px alpha bitmap, tiled, drawn once into the cached picture
  const GRAIN = (() => { const c = document.createElement('canvas'); c.width = c.height = 128; const g = c.getContext('2d'), d = g.createImageData(128, 128); for (let i = 0; i < 128 * 128; i++) { d.data.set([255, 255, 255, Math.round((hash(i, 1) + hash(i, 2)) * 1.9)], i * 4); } g.putImageData(d, 0, 0); return c.toDataURL(); })();
  // four tones on one smooth curve (a quadratic B-spline in OKLab): 25 stops, no corner, so no visible edge between two tones
  const curve = (cols, n = 24) => { const c = [cols[0], ...cols, cols.at(-1)], m = c.length - 2, out = []; for (let i = 0; i <= n; i++) { const t = i / n * m, k = Math.min(m - 1, Math.floor(t)), u = t - k, a = (1 - u) ** 2 / 2, z = u * u / 2, b = 1 - a - z, ab = a + b; out.push([r2(i / n * 1000) / 1000, `color-mix(in oklab, color-mix(in oklab, ${c[k]} ${r2(a / ab * 100)}%, ${c[k + 1]}) ${r2(ab * 100)}%, ${c[k + 2]})`]); } return out; };

  const T = (s, x, y, size, o = {}) => `<text x="${r1(x)}" y="${r1(y)}" font-size="${r1(size)}" font-weight="${o.w ?? 400}" fill="${o.c ?? v('ink')}" text-anchor="${o.a ?? 'start'}"${o.bg ? ` data-bg="${o.bg}"` : ''}${o.alert ? ' data-alert' : ''}${o.r ? ` transform="rotate(${o.r})"` : ''}>${s}</text>`;
  const N = (s, x, y, cap, sw, c, gap = 9, a = 'start') => { const q = FIG.num(s, { cap, s: sw, gap }); return { w: q.w, svg: `<g transform="translate(${r1(a === 'end' ? x - q.w : a === 'middle' ? x - q.w / 2 : x)} ${r1(y)})" color="${c}">${q.svg}</g>` }; };
  const svg = (inner, x, y, size, c) => `<svg x="${r1(x)}" y="${r1(y)}" width="${size}" height="${size}" viewBox="0 0 48 48" style="color:${c}">${inner}</svg>`;
  const icon = (k, x, y, size, c, mode = 'solid') => svg(HK.glyph(k, size < 40 && ['solid', 'outline'].includes(mode) ? mode + '24' : mode), x, y, size, c);
  const BELL = () => HK.glyph('muteone').replace(/zM30\.97.*?z"/, 'z"'); // the shared bell without its cross: not muted yet

  /* Where a bearing belongs, the same limits as KnownSiteIndex.kt: ahead up to 22.5, ahead left or right up to 67.5, beside up to 112.5, else behind.
   * 0 = straight ahead, clockwise. In the picture the bearing is the place from left to right, the distance is the height */
  const place = b => { b = ((b % 360) + 540) % 360 - 180; const q = Math.abs(b), side = q < 22.5 || q > 157.5 ? 0 : Math.sign(b), w = side < 0 ? 'left' : 'right'; return { b, side: side || undefined, where: q <= 67.5 ? 'ahead' : q <= 112.5 ? 'beside' : 'behind', whereText: q < 22.5 ? 'Ahead' : q <= 67.5 ? `Ahead, ${w}` : q <= 112.5 ? `Beside, ${w}` : side ? `Behind, ${w}` : 'Behind' }; };
  // two lines of nearly equal length
  const wide = ls => Math.max(...ls.map(t => tw(t, 1)));
  const two = s => { const w = s.split(' '); return w.length < 2 ? [s] : w.slice(1).map((_, i) => [w.slice(0, i + 1).join(' '), w.slice(i + 1).join(' ')]).sort((m, n) => wide(m) - wide(n))[0]; };
  // one row or stack that belongs together, named for the checker (seats.js): nothing else may lie on it
  const part = (name, s, attr = '') => `<g data-part="${name}"${attr}>${s}</g>`;
  // the solid wedge outside a plate: the bearing behind you is known. x, y = the corner of the plate, side -1, 0, 1, up = ahead instead of behind
  const wedge = (x, y, side, z, c, up) => { const q = up ? -1 : 1; return side ? `<path d="M${r1(x + side * 5)} ${r1(y)}h${r1(side * z)}v${r1(-q * z)}Z" fill="${c}"/>` : `<path d="M${r1(x - z * .75)} ${r1(y + q * 5)}h${r1(z * 1.5)}l${r1(-z * .75)} ${r1(q * z * .8)}Z" fill="${c}"/>`; };

  function draw(st0) {
    const known = a => !a ? a : ['ahead', 'beside', 'behind', 'with', 'unknown'].includes(a.where) ? a : { ...a, where: 'unknown', side: undefined, exact: false, whereText: 'Direction unknown' }; // a direction this file has never heard of is unknown. Never ahead
    const lead = a => { if (!a) return a; const q = known(a.b != null ? { ...a, ...place(a.b), ...(a.level === 'passed' && { where: 'behind', side: undefined, whereText: 'Passed' }) } : a); return q.kind === 'memory' && q.level === 'alert' ? { ...q, memory: true, note: q.note ?? 'From memory' } : q; };
    const st = { ...st0, alert: lead(st0.alert), second: known(st0.second) };
    const L = st.sheet ? { ...P, x0: 0, cx: 206, right: null, tape: { ...P.tape, wx: -60 } } : st.scene ? { ...P, x0: 0, x1: st.scene.W, right: null, ...st.scene } : st.idle ? { ...P, x0: 0, cx: 206, end: 806, right: null } : LAYOUT[(st.layout ?? 'p') + (st.big ? 'B' : '')], { W, H, hz, yr, end, slope, x0, x1, cx } = L;
    const id = 'f' + ++uid, A = st.alert, S = st.second, row = L.form === 'row', night = !!st.night, muted = !!st.muted && !!A, lost = !!st.deaf, solo = st.area && !A, air = A?.kind === 'aircraft', wth = A?.where === 'with', MUTE = `Muted, ${st.muted} min left`;
    const fs = q => st.big ? grow(q) : q, depth = d => hz + (yr - hz) * K / (d + K), back = d => yr + (pe - yr) * d / (d + K), half = y => slope * (y - hz);
    const live = A && A.level === 'alert' && !A.memory, dark = lost, ey = st.scene ? H : yr; // live = heard now. The road ends at your own line
    const g = { ride: 1, full: 1, post: 1, edge: 1, heat: 0, swell: 0, foot: 1, ...st.wake }; // the wake moves these, see wakeAt()
    // the speed window: nose = tip, up / low = its tall part, m = half height of the low part
    const nose = L.tape.wx + 24 + L.cap * (FIG.geo(14).w * .03 + .26), winM = L.cap / 2 + 9, winT = L.cap * 1.1, winLow = yr + winT;
    const save = st.lab && !st.idle && L.save, pe = save && !row ? save[1] - 8 : end, xp = save && row ? save[0] - 10 : x1; // the panel ends where the key of Sentinel R8 begins
    const fov = ((L.right ? L.right.x - 22 : x1 - 26) - cx) / 60; // dp per degree: 60 degrees to each side are always in view
    // the leading alert: which half it takes. mid = around you
    const seat = !A ? null : A.where === 'unknown' ? 'mid' : A.where === 'behind' ? 'low' : 'high';
    const rest = A ? [S && 'second', lost && 'loss', st.area && 'area'].filter(Boolean) : [S && 'second', lost && st.area && 'area'].filter(Boolean); // a lost source says more than an area: it comes first, the area leaves first
    // what the checker is told lies behind a text on a gradient: the lightest tone there
    const [SKY, SKYL, PAN, CON, KEY, TAPE] = night ? ['#020c12', '#06202b', '#070c10', '#000000', '#0a0d0f', '#020405'] : ['#082c40', '#0c394f', '#121d24', '#030506', '#1a2227', '#060b0f'];
    let o = '', defs = '';
    const grad = (n, stops, extra = 'x1="0" y1="0" x2="0" y2="1"') => { defs += `<linearGradient id="${id}${n}" ${extra}>${stops.map(([p, c, a]) => `<stop offset="${p}" stop-color="${c}"${a != null ? ` stop-opacity="${a}"` : ''}/>`).join('')}</linearGradient>`; return `url(#${id}${n})`; };
    const glow = (n, c, a) => { defs += `<radialGradient id="${id}${n}"><stop offset="0" stop-color="${c}" stop-opacity="${a}"/><stop offset=".4" stop-color="${c}" stop-opacity="${r2(a * .34)}"/><stop offset="1" stop-color="${c}" stop-opacity="0"/></radialGradient>`; return `url(#${id}${n})`; };
    const user = (y0, y1) => `gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${r1(y0)}" y2="${r1(y1)}"`;
    const look = muted ? 'muted' : A?.level === 'faint' ? 'faint' : A?.level === 'passed' ? 'passed' : A?.memory ? 'memory' : night ? 'night' : 'full';
    const LINE = v(look === 'full' || look === 'night' ? 'alert' : look === 'memory' ? 'ink' : 'ink-2'); // the colour of everything that points: amber only while it is heard now and speaks
    defs += `<clipPath id="${id}vw"><rect x="${x0}" width="${x1 - x0}" height="${H}"/></clipPath><clipPath id="${id}gd"><rect x="${x0}" y="${hz}" width="${x1 - x0}" height="${ey - hz}"/></clipPath>`;
    const ranged = A && A.dist != null && A.level !== 'passed' && !air && (A.where === 'ahead' || A.where === 'behind') && L.right; // the tape exists only then

    world();
    if (st.scene) return `<svg aria-hidden="true" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" xmlns="http://www.w3.org/2000/svg"><defs>${defs}</defs>${o}${st.scene.over ?? ''}</svg>`; // only the world, for the reading pages
    if (st.sheet) { sign(A); status(); return `<svg role="group" aria-label="${say(st)}" width="${W}" height="${hz + 1}" viewBox="0 0 ${W} ${hz + 1}" xmlns="http://www.w3.org/2000/svg"><defs>${defs}</defs>${o}</svg>`; } // the sky with the sign, above the sheet of facts
    panel();
    if (lost && !A) loss(); else if (lost) breaks();
    if (rest.length) others();
    if (S?.where === 'ahead' && S.dist != null) o += `<path d="${stretch(S)}" fill="${v('ink')}" fill-opacity=".14" stroke="${v('ink-2')}" stroke-width="2"/>`; // the second one's place on the road, in white
    if (A) seat === 'mid' ? disc(A) : sign(A);
    if (ranged) distTape(A);
    own(); if (!st.idle) speedTape(st.speed ?? null);
    if (solo && !lost) area();
    if (st.menu && !A) menu();
    if (st.idle) start();
    status(); if (st.idle) o += tabBar({ W, H, y: 806 }); else keys();
    return `<svg role="group" aria-label="${say(st)}" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" xmlns="http://www.w3.org/2000/svg"><defs>${defs}</defs>${o}</svg>`;

    // ====================================================== 1. the world in front of you: synthetic vision
    function world() {
      const vw = x1 - x0, sky = grad('sky', dark ? curve([v('sky-top'), v('sky-top'), v('sky-mid')]) : curve([v('sky-top'), v('sky-top'), v('sky-mid'), v('sky-mid'), v('sky-low'), v('sky-rim'), v('sky-air')]));
      const gnd = grad('gnd', dark ? [[0, v('ground-low')], [1, v('ground-low')]] : curve([v('ground-top'), v('ground-top'), v('ground-mid'), v('ground-low'), v('ground-low')])), road = grad('road', dark ? [[0, v('road-top')], [1, v('road-low')]] : curve([v('road-sheen'), v('road-top'), v('road-top'), v('road-low')]));
      let s = `<rect width="${W}" height="${hz}" fill="${sky}"/>`;
      if (!dark) { // the light behind the hills, where the road goes
        const bell = Array.from({ length: 13 }, (_, i) => [r2(i / 12), v('sky-glow'), `calc(var(--sky-glow-a) * ${r2((row ? .5 : 1) * Math.exp(-4.2 * (i / 12) ** 2) * (1 - (i / 12) ** 4) * 1000) / 1000})`]);
        defs += `<radialGradient id="${id}gl">${bell.map(([p, c, a]) => `<stop offset="${p}" stop-color="${c}" style="stop-opacity:${a}"/>`).join('')}</radialGradient><clipPath id="${id}sk"><rect width="${W}" height="${hz}"/></clipPath>`;
        s += `<ellipse cx="${cx}" cy="${hz}" rx="${r1(vw * (row ? .42 : .7))}" ry="${r1(hz * (row ? .46 : .42))}" fill="url(#${id}gl)" clip-path="url(#${id}sk)"/>`; }
      defs += `<pattern id="${id}gr" width="64" height="64" patternUnits="userSpaceOnUse"><image href="${GRAIN}" width="64" height="64" style="image-rendering:pixelated"/></pattern>`;
      s += `<rect width="${W}" height="${hz}" fill="url(#${id}gr)"/>` + hills();
      s += `<g clip-path="url(#${id}gd)"><rect x="${x0}" y="${hz}" width="${vw}" height="${ey - hz}" fill="${gnd}"/>${relief()}`;
      s += `<path d="M${cx} ${hz}L${r1(cx - half(ey))} ${ey}H${r1(cx + half(ey))}Z" fill="${road}"/>`;
      let ln = ''; for (let d = 16; d < 1500; d += 80) { const a = depth(d), b = depth(d + 26); if (a - hz < 6) continue; const wa = half(a) * .022, wb = half(b) * .022; ln += `M${r2(cx - wa)} ${r1(a)}H${r2(cx + wa)}L${r2(cx + wb)} ${r1(b)}H${r2(cx - wb)}Z`; }
      s += `<path d="${ln}" fill="${v('lane')}"/>`;
      if (live && A.where === 'ahead' && A.dist != null && !muted && !air) s += shine(A);
      s += edges() + '</g>'; o += s;
      if (st.idle) o += `<rect width="${W}" height="${ey}" fill="#000" fill-opacity=".42"/>`; // the same world, asleep
      if (!lost) horizon();
    }
    // three ridges, far to near, each darker. They turn with your heading. Where the road goes they are low
    function hills() {
      const u = L.hill, hd = st.heading ?? 0; let s = '';
      [['far', 1, 13, 25, .5], ['mid', 2, 6, 17, .7], ['near', 3, 1, 11, .9]].forEach(([n, q, base, amp, dip]) => { let d = '', step = 4; for (let x = x0; x <= x1 + step; x += step) { const h = (base + amp * ridge(hd + (x - cx) / fov, q)) * u * (1 - dip * Math.exp(-(((x - cx) / (row ? 90 : 62)) ** 2))); d += `${d ? 'L' : 'M'}${x} ${r1(hz - h)}`; }
        s += `<path d="${d}V${hz}H${x0}Z" fill="${dark ? v('ridge-near') : grad('h' + q, [[0, v(`ridge-${n}`)], [1, `color-mix(in oklab, ${v(`ridge-${n}`)} 72%, ${v('sky-rim')})`]], user(hz - (base + amp) * u, hz))}"${dark ? ` fill-opacity="${.3 + q * .2}"` : ''}/>`;
        if (!dark) s += `<path d="${d}" fill="none" stroke="${grad('r' + q, [[0, v('sky-glow'), 0], [.5, v('sky-glow'), .5 - q * .08], [1, v('sky-glow'), 0]], `gradientUnits="userSpaceOnUse" x1="${r1(cx - vw2())}" x2="${r1(cx + vw2())}" y1="0" y2="0"`)}" stroke-width=".8"/>`; });
      return `<g clip-path="url(#${id}vw)">${s}</g>`;
    }
    function vw2() { return row ? 260 : 150; }
    // the land as a mesh: a line every 60 ft away from you and every quarter road across, laid over soft bumps. Flat where the road is, finer and fainter far away
    function relief() {
      const D = [-60]; for (let d = 0; d < 480; d += 60) D.push(d); for (let d = 480; d < 1300; d += 140) D.push(d); D.push(1700, 2300, 3200, 4800, 8000, 16000); const A0 = (yr - hz) * .13, ks = []; for (let k = 1; k < 90;) { ks.push(k); k += k < 4 ? .5 : k < 10 ? 1 : k < 24 ? 2 : 5; }
      const zz = i => (depth(D[i]) - hz) / (yr - hz), h = (k, i) => bump(k * .9, i * .8) * clamp((Math.abs(k) - 1) / 2.6), G = (k, i) => { const z = zz(i); return [cx + k * half(depth(D[i])), hz + z * (yr - hz) - h(k, i) * A0 * z]; }, pt = q => q.map(r1).join(' '), out = x => x < x0 - 70 || x > x1 + 70;
      let up = '', down = '', ls = '';
      for (const q of [-1, 1]) {
        for (let i = 0; i < D.length; i++) { let d = ''; for (const k of ks) { const p = G(q * k, i); d += `${d ? 'L' : 'M'}${pt(p)}`; if (out(p[0])) break; } ls += d; }
        for (const k of ks.slice(1)) { let d = ''; for (let i = D.length - 1; i >= 0; i--) { const p = G(q * k, i); if (zz(i) < .06 || k % 1 && zz(i) < .3) continue; d += `${d ? 'L' : 'M'}${pt(p)}`; if (out(p[0])) break; } ls += d; }
        for (let i = 0; i < D.length - 1; i++) for (let n = 0; n < ks.length - 1; n++) { const k = q * ks[n], k2 = q * ks[n + 1], a = G(k, i); if (out(a[0]) || zz(i) < .06) break; const sl = (h(k2, i) - h(k, i)) + (h(k, i + 1) - h(k, i)) * .9; if (Math.abs(sl) < .07) continue; const quad = `M${pt(a)}L${pt(G(k2, i))}L${pt(G(k2, i + 1))}L${pt(G(k, i + 1))}Z`; sl > 0 ? up += quad : down += quad; } }
      const fade = (c, a, b) => grad('m' + r2(a * 100), [[0, v(c), 0], [.05, v(c), r2(a * .35)], [.3, v(c), a], [1, v(c), r2(a * b)]], user(hz, ey));
      const lit = st.area ? (A ? .75 : 1) * (night ? .5 : 1) : 0; // AREA: it has no place, so the whole land is a little lighter, on both sides alike. No amber, nothing points, nothing moves: the words do the work
      if (lit) return `<path d="${up}" fill="${v('ink')}" fill-opacity="${r2(.07 * lit)}"/><path d="${down}" fill="#000" fill-opacity=".18"/><path d="${ls}" stroke="${grad('ma', [[0, v('ink'), 0], [.06, v('ink'), r2(.12 * lit)], [.4, v('ink'), r2(.36 * lit)], [1, v('ink'), r2(.42 * lit)]], user(hz, ey))}" stroke-width="1" fill="none"/>`;
      return (dark ? '' : `<path d="${up}" fill="${fade('mesh', .09, 1)}"/><path d="${down}" fill="#000" fill-opacity=".16"/>`) + `<path d="${ls}" stroke="${fade('mesh', dark ? .12 : .3, .75)}" stroke-width=".8" fill="none"/>` + (dark ? '' : `<rect x="${x0}" y="${hz}" width="${x1 - x0}" height="${r1((yr - hz) * .2)}" fill="${grad('hazE', [[0, v('sky-rim'), .34], [.35, v('sky-rim'), .12], [1, v('sky-rim'), 0]])}"/>`); // the air between you and the horizon
    }
    // the edges of the road: one solid line each, as wide as perspective makes it. From you to the point it turns amber: on the known side only, on both sides for a sector
    function band(q, ya, yb, wide, w0 = .7) { const x = y => cx + q * half(y), w = y => (w0 + (y - hz) / (yr - hz) * wide) / 2; return `M${r1(x(ya) - w(ya))} ${r1(ya)}H${r1(x(ya) + w(ya))}L${r1(x(yb) + w(yb))} ${r1(yb)}H${r1(x(yb) - w(yb))}Z`; }
    function edges() {
      const k = Math.min(1.5, slope / .4), base = row ? 3.6 : 3.4, on = A && A.where === 'ahead' && A.dist != null && !air && !muted && (live || look === 'memory'); let s = '';
      for (const q of [-1, 1]) s += dark ? `<path d="M${r1(cx + q * half(hz + 4))} ${hz + 4}L${r1(cx + q * half(ey))} ${ey}" stroke="${v('light-off')}" stroke-width="2" stroke-dasharray="9 7" fill="none"/>` : `<path d="${band(q, hz, ey, base * k)}" fill="${v('light')}"${live ? '' : ' fill-opacity=".8"'}/>`;
      if (!on) return s;
      const top = A.exact ? foot(A).y : depth(A.dist * lo(A)), at = top + (yr - top) * g.edge, sides = A.side ? [A.side] : [-1, 1];
      if (at - top > .5) for (const q of sides) { if (live) for (let n = 7; n > 0; n--) s += `<path d="${band(q, top, at, (7 + n * 4) * k, 2.2 + n)}" fill="${v('alert')}" fill-opacity="${r2(.062 * g.foot)}"/>`; s += `<path d="${band(q, top, at, 7 * k, 2.2)}" fill="${LINE}"/>`; } // seven steps of light, no blur
      return s;
    }
    // one light that runs along a line at height y from x = e to x = c
    function runner(e, c, y, n) { const X = e + (c - e) * g.ride, len = 130, dir = Math.sign(c - e) || 1, a = dir > 0 ? X - len : X, hot = 'x1="0" y1="0" x2="1" y2="0"'; return `<g clip-path="url(#${id}vw)"><rect x="${r1(a)}" y="${y - 2.5}" width="${len}" height="5" fill="${grad('w' + n, dir > 0 ? [[0, v('alert'), 0], [.7, v('alert'), 1], [1, v('alert-heat')]] : [[0, v('alert-heat')], [.3, v('alert'), 1], [1, v('alert'), 0]], hot)}"/><ellipse cx="${r1(X)}" cy="${y}" rx="60" ry="20" fill="${glow('v' + n, v('alert-heat'), .9)}"/></g>`; }
    function horizon() { // THE THREAD
      const w = x1 - x0, hot = 'x1="0" y1="0" x2="1" y2="0"'; o += `<rect x="${x0}" y="${hz - 1}" width="${w}" height="2" fill="${v('horizon')}"${live ? '' : ` fill-opacity="${st.idle ? .5 : .64}"`}/>`;
      if (!live || muted || seat !== 'high' || wth) return;
      const legs = A.where === 'beside', c = A.exact ? foot(A).x : cx + (A.side ?? 0) * (legs ? half(yr) : 44 * fov), split = legs && !A.side ? half(yr) : 0;
      if (st.wake && g.ride < 1) { o += runner(x0 - 30, c - split, hz, 'l') + runner(x1 + 30, c + split, hz, 'r'); return; } // the line carries the light: from both ends of the view to what the sign stands on
      if (legs && !(g.heat || g.swell)) return;
      const wd = A.dist == null ? (A.side ? .34 : .62) : .3, r = wd * (1 + g.heat * 1.1 + g.swell * .35) * w, t = legs ? g.heat * 5 + g.swell * 5 : (A.dist == null ? 5 : 3) + g.heat * 3 + g.swell * 2.5; // no distance: the horizon itself is the answer
      o += `<g clip-path="url(#${id}vw)"><rect x="${r1(c - r)}" y="${r1(hz - t / 2)}" width="${r1(2 * r)}" height="${r1(t)}" fill="${grad('hz', [[0, v('alert'), 0], [.28, v('alert'), 1], [.72, v('alert'), 1], [1, v('alert'), 0]], hot)}"/></g>`;
    }

    // ====================================================== 2. what is heard
    // the exact place: left to right by the bearing, height by the distance. Beside the road when it is beside the road
    function foot(a) { const y = Math.max(a.where === 'beside' ? yr : depth(a.dist), hz + 7), b = a.b ?? (a.side ?? 0) * 38, px = Math.min(Math.abs(b), 60) * fov; return { x: clamp(cx + (a.side ? a.side * Math.max(px, half(y) + (row ? 26 : 16)) : Math.sign(b) * px), nose + 24, (L.right ? L.right.x : x1) - 22), y }; }
    function stretch(a) { const t = depth(a.dist * hi(a)), b = depth(a.dist * lo(a)), z = y => half(y) * 2.1 * a.side; if (a.side) return `M${cx} ${r1(t)}L${r1(cx + z(t))} ${r1(t)}L${r1(cx + z(b))} ${r1(b)}H${cx}Z`; return `M${r1(cx - half(t))} ${r1(t)}H${r1(cx + half(t))}L${r1(cx + half(b))} ${r1(b)}H${r1(cx - half(b))}Z`; }
    function shine(a) { // the sign's own light on the ground
      if (a.exact) { const f = foot(a), q = clamp((f.y - hz) / (yr - hz), .25, 1) * (row ? .8 : 1); return `<ellipse cx="${r1(f.x)}" cy="${r1(f.y)}" rx="${r1(62 * q + 14)}" ry="${r1(17 * q + 5)}" fill="${glow('sh', v('alert'), r2(.8 * g.foot * g.post))}"/>`; }
      if (a.side) return ''; const b = depth(a.dist * lo(a)), e = Math.min(yr, b + (yr - hz) * .3), k = grad('sh', [[0, v('alert'), r2(.36 * g.foot * g.post)], [1, v('alert'), 0]]); return `<path d="M${r1(cx - half(b))} ${r1(b)}H${r1(cx + half(b))}L${r1(cx + half(e))} ${r1(e)}H${r1(cx - half(e))}Z" fill="${k}"/>`;
    }
    function width(a, cap) { return FIG.num(a.num, { cap, s: 19, gap: 9 }).w + (a.exact || a.lo != null ? 0 : cap * .5) + 9 + tw(a.unit ?? 'ft', unit(cap)); }
    function unit(cap) { return Math.max(19, L.unit * Math.min(1, cap / 44)); }
    function number(a, x, base, cap, c, bg) { // the largest thing in an alert: "~450 ft"
      const n = FIG.num(a.num, { cap, s: 19, gap: 9 }), k = cap / 78; let xx = x, s = '';
      if (!a.exact && a.lo == null) { const y = base - cap * .5; s += `<path d="M${r1(xx + 2 * k)} ${r1(y + 6 * k)}C${r1(xx + 7 * k)} ${r1(y - 9 * k)} ${r1(xx + 14 * k)} ${r1(y - 4 * k)} ${r1(xx + 17 * k)} ${r1(y)}S${r1(xx + 27 * k)} ${r1(y + 9 * k)} ${r1(xx + 32 * k)} ${r1(y - 6 * k)}" fill="none" stroke="${c}" stroke-width="${r1(9.5 * k)}"/>`; xx += cap * .5; }
      return s + `<g transform="translate(${r1(xx)} ${r1(base - cap)})" color="${c}">${n.svg}</g>` + T(a.unit ?? 'ft', xx + n.w + 9, base, unit(cap), { w: 700, c, bg, alert: 1 });
    }

    /* The face of a sign. In: what it says and how much room there is. Out: its size and a function that paints it in any look.
     * notes are facts and stay. The helper ("Getting closer") leaves first, then the figures shrink, then the pictogram, then the place breaks into two lines */
    function face(a, room, high, inline, brief) {
      const mu = brief ? `${st.muted} min left` : MUTE, again = q => muted && !brief && q.w > room + .5 ? face(a, room, high, inline, 1) : q;
      const passed = a.level === 'passed', faint = a.level === 'faint', B = seat === 'low' ? L.pan : L.sky, notes = passed ? [] : [a.note, muted && mu].filter(Boolean); let nz = fs(L.note); let ws = fs(L.where);
      const paint = (f, w, h) => again({ w: Math.round(w), h: Math.round(h), paint: f });
      const note = (t, n, x, y, e = {}) => { const m = n === mu; if (!m) return t(n, x, y, nz, e); const z = nz * 1.12, w = z + 5 + tw(n, nz), x2 = e.a === 'end' ? x - w : x; return svg(HK.glyph('muteone'), x2, y - z * .86, r1(z), v('ink')) + t(n, x2 + z + 5, y, nz); }, nw = n => tw(n, nz) + (n === mu ? nz * 1.12 + 5 : 0), nmax = ns => ns.length ? Math.max(...ns.map(nw)) : 0;
      const M = (faint ? .62 : 1);
      if (!row) {
        if (passed || a.dist == null && !a.band) { // no number: the place takes its seat
          let bi = passed ? L.word.ic * .74 : L.word.ic, z = passed ? L.word.size * .76 : L.word.size, ls = [a.whereText], sub = passed ? [a.sub] : notes, sz = passed ? ws : nz; if (passed) { while (bi > 30 && (room - bi - 44) / tw(a.sub, 1) < Math.min(ws, 24)) bi -= 1; sz = Math.min(ws, (room - bi - 44) / tw(a.sub, 1)); } else if (sub.length) nz = sz = Math.min(nz, (room - bi - 48) / (nmax(sub) / nz)); const mw = room - 14 - bi - 14 - 16;
          if (tw(a.whereText, z) > mw) { ls = a.whereText.includes(', ') ? a.whereText.split(/(?<=,) /) : two(a.whereText); z = Math.min(z * .78, mw / wide(ls)); }
          const th = ls.length * z * 1.02 - z * .28 + sub.length * sz * 1.4, h = Math.min(high, Math.max(bi + 22, th + 32));
          return paint((c, ci, bg, t, x, y0) => { let y = y0 + (h - th) / 2 + z * .74; return icon(a.kind, x + 14, y0 + (h - bi) / 2, r1(bi), c, passed || faint ? 'outline' : 'solid') + ls.map((q, i) => t(q, x + 28 + bi, y + i * z * 1.02, z, { w: 700, c: passed ? ci : c })).join('') + sub.map((q, i) => { const yy = y + (ls.length - 1) * z * 1.02 + (i + 1) * sz * 1.4; return passed ? t(q, x + 28 + bi, yy, sz, { c: v('ink-2') }) : note(t, q, x + 28 + bi, yy); }).join(''); }, 28 + bi + Math.max(tw(ls[0], z), wide(ls) * z, passed ? tw(a.sub, sz) : nmax(sub)) + 16, h);
        }
        const ns = !notes.length && a.trend && L.trend && !faint ? [a.trend] : notes; let cap = B.cap * M, ic = B.ic * (faint ? .84 : 1), th, top, h; const bw = c => a.band ? tw(a.band, c / .72) + 14 + tw(a.freq, 29) : width(a, c);
        const size = () => { th = ws * .74 + ns.length * nz * 1.24; top = Math.max(ic, th + 2); h = 10 + top + 8 + cap + 13; };
        while (28 + bw(cap) > room && cap > 26) cap -= .5; size(); while (h > high && ic > th + 2 && ic > 26) { ic -= .5; size(); } while (h > high && st.big && ns.length && nz > 24) { nz -= .5; size(); } while (h > high && cap > 38) { cap -= .5; size(); } while (h > high && nz > 20) { nz -= .5; ws = Math.max(22, ws - .5); ic = Math.max(26, ic - .5); size(); } while (h > high && cap > 26) { cap -= .5; size(); }
        while (ns.length && nmax(ns) > room - 22 - ic - 14 && nz > 19) nz -= .25; size();
        ws = Math.min(ws, (room - 22 - ic - 13) / tw(a.whereText, 1)); const w = Math.max(28 + bw(cap), 22 + ic + Math.max(tw(a.whereText, ws), nmax(ns)) + 14, faint ? 0 : Math.min(room, W * .57));
        return paint((c, ci, bg, t, x, y0) => { const y1 = y0 + h, b = y1 - 13, ty = y0 + 10 + (top - th) / 2 + ws * .74;
          return icon(a.kind, x + 11, y0 + 10 + (top - ic) / 2, r1(ic), look === 'muted' ? v('ink') : c, faint ? 'outline' : 'solid') + t(a.whereText, x + 22 + ic, ty, ws, { w: 700 }) + ns.map((q, i) => note(t, q, x + 22 + ic, ty + (i + 1) * nz * 1.24)).join('')
            + (a.band ? t(a.band, x + 12, b, cap / .72, { w: 700, c }) + t(a.freq, x + w - 14, b - 29, 29, { w: 700, a: 'end', c }) + t('GHz', x + w - 14, b, 24, { a: 'end', c }) : number(a, x + 14, b, cap, c, bg)); }, w, h);
      }
      // sideways: one row. Pictogram, figures, then the place with its notes
      const h = Math.min(B.h, high), bare = seat === 'low' && !inline; let ic = Math.min(B.ic, h - 12) * (faint ? .84 : 1), cap = Math.min(B.cap * M, h - 9), nq = 1; const sub = passed ? a.sub : null;
      if (passed || a.dist == null && !a.band) {
        if (passed && L.split) { const long = a.sub, sub = 62 + tw(a.whereText, 24) + tw(long, 19.5) > room ? long.split(', ')[1] : long; let z = Math.min(fs(30), h * .74), sz = Math.min(fs(22), 30); while (ic > 24 && (room - ic - 58) / (tw(a.whereText, z) + tw(sub, sz)) < .9) ic -= 1; const q = Math.min(1, (room - ic - 58) / (tw(a.whereText, z) + tw(sub, sz))); z *= q; sz = Math.max(19.5, sz * q); const w1 = tw(a.whereText, z), y = y0 => y0 + h / 2 + z * .36; return paint((c, ci, bg, t, x, y0) => icon(a.kind, x + 12, y0 + (h - ic) / 2, r1(ic), c, 'outline') + t(a.whereText, x + 24 + ic, y(y0), z, { w: 700 }) + t(sub, x + 38 + ic + w1, y(y0), sz, { c: v('ink-2') }), 38 + ic + w1 + tw(sub, sz) + 16, h); }
        if (passed) { let z = Math.min(fs(36), h * .47), sz = Math.min(fs(L.where - 1), Math.max(20, h * .36)), q = Math.min(1, (room - ic - 40) / Math.max(tw(a.whereText, z), tw(sub, sz))); z *= q; sz *= q; const th = z * .74 + sz * 1.36; return paint((c, ci, bg, t, x, y0) => { const y = y0 + (h - th) / 2 + z * .74; return icon(a.kind, x + 12, y0 + (h - ic) / 2, r1(ic), c, 'outline') + t(a.whereText, x + 26 + ic, y, z, { w: 700 }) + t(sub, x + 26 + ic, y + sz * 1.36, sz, { c: v('ink-2') }); }, 26 + ic + Math.max(tw(a.whereText, z), tw(sub, sz)) + 14, h); }
        let z = cap * .9, ls = bare ? [] : [a.whereText]; if (bare) ic = Math.min(ic, h - 10);
        const ns = notes, sz = nz, nn = ns.length ? 20 + nmax(ns) : 0, mw = room - 26 - ic - 14 - nn; if (ls.length && tw(ls[0], z) > mw) { ls = ls[0].includes(', ') ? ls[0].split(/(?<=,) /) : two(ls[0]); z = Math.min(h * .4, mw / wide(ls)); }
        const w = 26 + ic + (ls.length ? wide(ls) * z : -12) + nn + 14, m = h / 2;
        return paint((c, ci, bg, t, x, y0) => icon(a.kind, x + 12, y0 + (h - ic) / 2, r1(ic), look === 'muted' ? v('ink') : c, faint ? 'outline' : 'solid') + ls.map((q, i) => t(q, x + 26 + ic, y0 + m + z * .36 + (ls.length > 1 ? (i - .5) * z * 1.04 : 0), z, { w: 700, c })).join('') + ns.map((q, i) => { const y = y0 + m + sz * .36 + (i - (ns.length - 1) / 2) * sz * 1.25; return note(t, q, x + w - 14, y, { a: 'end' }); }).join(''), w, h);
      }
      let ns = !notes.length && a.trend && L.trend && !faint ? [a.trend] : notes, ls = bare ? [] : [a.whereText]; const bw = c => a.band ? tw(a.band, c / .72) + 14 + tw(a.freq, 29) : width(a, c), cw = () => { const q = Math.max(ls.length ? wide(ls) * ws : 0, nmax(ns)); return q ? 20 + q : 0; }, W0 = () => 26 + ic + bw(cap) + cw() + 14;
      if (W0() > room && ns[0] === a.trend && a.trend) ns = [];
      if (W0() > room && muted && !brief) return face(a, room, high, inline, 1);
      if (W0() > room && !ns.length && ls[0]?.includes(', ')) ls = ls[0].split(/(?<=,) /); // two lines beside the figures cost nothing
      const tall = () => ls.length * ws * 1.16 + ns.length * nz * 1.16; while (tall() > h - 10 && nz > 19) { nz -= .25; ws = Math.max(22, ws - .25); } const c1 = cap * .72; while (W0() > room && cap > c1) cap -= .5; while (W0() > room && ic > 34) ic -= .5; while (W0() > room && (ws > 21 || nz > 19)) { ws = Math.max(21, ws - .25); nz = Math.max(19, nz - .25); } while (W0() > room && cap > 28) cap -= .5;
      const w = W0();
      return paint((c, ci, bg, t, x, y0) => { const b = y0 + (h + cap) / 2, xr = x + w - 14, xn = x + 26 + ic, all = [...ls.map(q => [q, ws, 1]), ...ns.map(q => [q, nz, 0])], tot = all.reduce((n, [, z]) => n + z * 1.16, 0); let y = y0 + (h - tot) / 2;
        return icon(a.kind, x + 12, y0 + (h - ic) / 2, r1(ic), look === 'muted' ? v('ink') : c, faint ? 'outline' : 'solid') + (a.band ? t(a.band, xn, b, cap / .72, { w: 700, c }) + t(a.freq, xn + 14 + tw(a.band, cap / .72), b - 28, 29, { w: 700, c }) + t('GHz', xn + 14 + tw(a.band, cap / .72), b, 23, { c }) : number(a, xn, b, cap, c, bg))
          + all.map(([q, z, big]) => { y += z * 1.16; return big ? t(q, xr, y - z * .3, z, { w: 700, a: 'end' }) : note(t, q, xr, y - z * .3, { a: 'end' }); }).join(''); }, w, h);
    }

    function sign(a) {
      const low = seat === 'low', passed = a.level === 'passed', faint = a.level === 'faint', B = low ? L.pan : L.sky, post = a.exact && a.dist != null && !low && !air && (a.where === 'ahead' || a.where === 'beside' && a.side), legs = a.where === 'beside' && !post && !air, name = [a.name2, a.name].filter(Boolean).join(' ');
      if (passed) a = { ...a, sub: `${a.note}, ${a.exact ? '' : '~'}${a.num} ${a.unit ?? 'ft'}` };
      const point = low && a.exact && !passed, fly = air && !low && a.exact, bz = row ? 18 : 24, bw = fly ? bz : row ? 14 : L === LAYOUT.q || L === LAYOUT.qB ? 14 : 18, bgn = low ? PAN : SKYL;
      // the room: left and right limit, highest line the words may reach. Below your own line nothing starts under the speed window
      const wall = low ? (L.right && (ranged || row) ? L.right.x - 12 : x1 - 8) : x1 - 8, right = low && save ? Math.min(wall, save[0] - 10) : wall; // the name lies higher than the key of Sentinel R8, so it may run over it
      let left = x0 + 8, top = low ? winLow + 9 : L.ann.y + L.ann.h + 9;
      const y1 = B.y1 - (point && !a.side ? bw + 1 : 0), capH = q => q * .74, split = low && row && L.split, column = low && row && !L.split;
      if (low && row) { left = nose + 10; top = yr + 12; }

      const wedged = (point || fly) && a.side, lift = fly && !a.side ? bz * .8 + 6 : 0; // room for the wedge outside the plate
      // the name: one line, two lines if it would become too small
      const names = (room, most) => { let ls = a.name2 && !row ? [a.name2, a.name] : [name], q = Math.min(fs(L.name), room / wide(ls)); if (ls.length > 1) q = Math.min(fs(L.min), q); else if (q < L.min && name.includes(' ') && !most) { ls = two(name); q = Math.min(fs(L.min), room / wide(ls)); } return { ls, q, h: capH(q) + (ls.length - 1) * q * 1.06 }; };
      const wz = split && !passed ? Math.min(fs(24), 28, (wall - left - 22) / (tw(a.whereText, 1) + tw(name, 1))) : 0; let nm = names(wall - left - 4 - (wz ? tw(a.whereText, wz) + 18 : 0), split), F;
      if (column) { const room = Math.min(right - left - 190, 470); F = face(a, room, y1 - top); }
      else {
        const high = () => y1 - top - nm.h - 10 - lift; F = face(a, right - left - (wedged ? bw + 6 : 0), high());
        if (low && !row && high() < (faint ? 84 : passed ? 70 : 94)) { left = nose + 12; top = yr + 14; nm = names(wall - left - 4); F = face(a, right - left - (point && a.side ? bw + 6 : 0), high()); } // small phone with an extra key: start beside the speed window
      }
      const { w, h } = F, y0 = y1 - h; if (low && !row) while (nm.q > 23 && y0 - 10 - nm.h < top) { nm.q -= .5; nm.h = capH(nm.q) + (nm.ls.length - 1) * nm.q * 1.06; }
      let x = low ? (column ? (a.side < 0 ? left + (point ? bw + 6 : 0) : right - w - (point && a.side > 0 ? bw + 6 : 0)) : a.side > 0 ? right - w - (point ? bw + 6 : 0) : left + (a.side < 0 && point ? bw + 6 : 0)) : a.side ? (a.side < 0 ? left + (fly ? bw + 6 : 0) : right - w - (fly ? bw + 6 : 0)) : clamp(cx - w / 2, left, Math.max(left, right - w));
      if (post && a.side) x = clamp(x, foot(a).x + 26 - w, foot(a).x - 26); // the sign always stands on its post
      if (legs && a.side) x = clamp(x, cx + a.side * half(yr) + 22 - w, cx + a.side * half(yr) - 22);
      x = clamp(x, left, Math.max(left, right - w));
      const hug = { w: row ? (L.split ? 58 : 70) : half(yr) * .8, t: L.block[1] * (row || H < 700 ? .17 : .155), o: L.block[1] / 2 * (row && rest.length ? .68 : 1), i: row && rest.length ? 9 : row || H < 700 ? 12 : 16 }; // the bracket around you: half width, stroke, outer and inner end

      // what it stands on
      const full = look === 'full' && g.full, pw = row ? 10 : 11, Bk = L.block, stand = on => {
        const hollow = `fill="${v('glass')}" fill-opacity=".8" stroke="${LINE}" stroke-width="3" stroke-linejoin="miter"${faint ? ' stroke-dasharray="7 5"' : ''}`; let s = '', d = '';
        if (post) { const f = foot(a), hw = row ? 14 : 16, hd = Math.min(row ? 26 : 36, f.y - y1 - 2); d = `M${r1(f.x - pw / 2)} ${y1 - 1}H${r1(f.x + pw / 2)}V${r1(f.y - hd)}H${r1(f.x + hw)}L${r1(f.x)} ${r1(f.y)}L${r1(f.x - hw)} ${r1(f.y - hd)}H${r1(f.x - pw / 2)}Z`; return on ? `<path d="${d}" fill="none" stroke="#000" stroke-width="4" stroke-opacity=".5"/><path d="${d}" fill="${live ? grad('po', [[0, v('alert-low')], [1, v('alert-top')]], user(y1, f.y)) : LINE}"/>` : `<path d="${d}" ${hollow}/>`; }
        if (legs) for (const q of a.side ? [a.side] : [-1, 1]) { const bx = cx + q * (half(yr) + (row ? 4 : 0)), [w2, h2] = Bk, t = row && rest.length ? yr + 8 - h2 : yr - h2 / 2; d = `M${r1(bx - pw / 2)} ${y1 - 1}H${r1(bx + pw / 2)}V${t}H${r1(bx + w2 / 2)}V${t + h2}H${r1(bx - w2 / 2)}V${t}H${r1(bx - pw / 2)}Z`; s += on ? `<path d="${d}" fill="none" stroke="#000" stroke-width="5" stroke-opacity=".6"/><path d="${d}" fill="${LINE}"/>` : `<path d="${d}" ${hollow}/>`; }
        else if (wth) for (const q of [-1, 1]) { const { w: b, t, o: e, i } = hug; d = `M${r1(cx - b)} ${r1(yr + q * i)}V${r1(yr + q * e)}H${r1(cx + b)}V${r1(yr + q * i)}H${r1(cx + b - t)}V${r1(yr + q * (e - t))}H${r1(cx - b + t)}V${r1(yr + q * i)}Z`; s += on ? `<path d="${d}" fill="none" stroke="#000" stroke-width="5" stroke-opacity=".6"/><path d="${d}" fill="${LINE}"/>` : `<path d="${d}" ${hollow}/>`; } // it moves with you: in front or behind, so the same bar on both sides of you, and no light on the road
        else if (!low && !air && a.dist != null) s += `<path d="${stretch(a)}" ${on ? `fill="${LINE}" fill-opacity="${r2(g.foot)}"` : hollow.replace('.8', '.5')}/>`; // only a sector: the plate hangs free and the road is lit as far as the doubt goes
        return s; };
      const lit = live && !muted, solid = lit || look === 'memory';
      if (lit && st.wake && g.post < 1) { const yb = post ? foot(a).y : row && rest.length ? yr + 8 : yr + Bk[1] / 2; defs += `<clipPath id="${id}po2"><rect y="${y1 - 2}" width="${W}" height="${r1((yb - y1 + 4) * g.post)}"/></clipPath>`; o += stand(false) + (g.post > 0 ? `<g clip-path="url(#${id}po2)">${stand(true)}</g>` : ''); } else o += stand(solid);
      if (wth) o += part('gate', [-1, 1].map(q => `<rect data-body x="${r1(cx - hug.w)}" y="${r1(yr + (q < 0 ? -hug.o : hug.o - hug.t))}" width="${r1(hug.w * 2)}" height="${r1(hug.t)}" fill="none"/>`).join(''));
      if (legs) o += part('gate', (a.side ? [a.side] : [-1, 1]).map(q => `<rect data-body x="${r1(cx + q * (half(yr) + (row ? 4 : 0)) - Bk[0] / 2)}" y="${y1 + 2}" width="${Bk[0]}" height="${r1((row && rest.length ? yr + 8 : yr + Bk[1] / 2) - y1 - 2)}" fill="none"/>`).join(''));

      // the plate
      const c = full ? v('on-alert') : { muted: v('ink'), memory: v('ink'), faint: v('ink-2'), passed: v('ink-2') }[look] ?? v('alert'), ci = full ? v('on-alert') : v('ink'), bg = full ? '#fba81f' : night ? '#000000' : '#04070a', t = (q, xx, yy, z, e = {}) => T(q, xx, yy, z, { c: ci, bg, alert: 1, ...e });
      const box = (i, e) => `<rect x="${r1(x + i)}" y="${r1(y0 + i)}" width="${r1(w - 2 * i)}" height="${r1(h - 2 * i)}" rx="${Math.max(1, 3 - i * .3)}" ${e}/>`; let s = '';
      if (full) s += box(-1.5, 'fill="#000" fill-opacity=".45"') + box(0, `fill="${grad('am', [[0, v('alert-top')], [1, v('alert-low')]], user(y0, y1))}"`) + (row && a.dist != null ? '' : box(row ? 4 : 5, `fill="none" stroke="${v('alert-frame')}" stroke-width="1.5"`)) + `<rect x="${r1(x + 2)}" y="${r1(y0)}" width="${w - 4}" height="1.5" fill="${v('alert-rim')}"/>` + (g.heat > 0 ? box(0, `fill="${v('alert-heat')}" fill-opacity="${r2(g.heat * .85)}"`) : ''); // at first brighter than at rest, never paler
      else s += box(1.75, `fill="${v('plate')}" stroke="${LINE}" stroke-width="${passed || faint ? 2.5 : look === 'memory' ? 4 : 3.5}"${faint ? ' stroke-dasharray="9 6"' : ''}`) + (look === 'night' || look === 'memory' ? box(look === 'memory' ? 7 : 6, `fill="none" stroke="${LINE}" stroke-width="1" stroke-opacity=".55"`) : '');
      if (fly) s += a.where === 'beside' ? `<path d="M${r1((a.side > 0 ? x + w : x) + a.side * 5)} ${r1(y0 + h / 2 - bw * .75)}v${r1(bw * 1.5)}l${r1(a.side * bw * .8)} ${r1(-bw * .75)}Z" fill="${LINE}"/>` : wedge(a.side ? (a.side > 0 ? x + w : x) : x + w / 2, y0, a.side ?? 0, bw, LINE, true); // an aircraft: over the horizon, so the wedge is on the upper edge
      if (point) s += wedge(a.side ? (a.side > 0 ? x + w : x) : x + w / 2, y1, a.side ?? 0, bw, LINE);
      o += part('sign', `<rect data-body x="${r1(x)}" y="${r1(y0)}" width="${w}" height="${h}" fill="none"/>` + s + F.paint(c, ci, bg, t, x, y0));
      if (low && ranged && !(row && a.side < 0)) { // a thin line ties the plate to its height on the tape
        const xr = x + w + (point && a.side > 0 ? bw + 4 : 0), X = L.right.x - 6, yd = back(a.dist), yp = clamp(yd, y0 + 10, y1 - 30); if (X - xr > 3) o += `<path d="M${r1(xr + 2)} ${r1(yp)}H${X}${Math.abs(yp - yd) > 1 ? `V${r1(yd)}` : ''}H${X + 5}" fill="none" stroke="${LINE}" stroke-width="2" stroke-dasharray="4 3"/>`; }
      if (low && lit && st.wake && g.ride < 1) o += runner(nose, x + w / 2, yr, 'l') + runner(x1 + 30, x + w / 2, yr, 'r'); // behind you the light runs along your own line
      if (wth && lit && st.wake && g.ride < 1) o += runner(nose, cx - hug.w, yr, 'l') + runner(x1 + 30, cx + hug.w, yr, 'r');
      if (g.swell > 0 && (low || wth)) o += `<rect x="${r1(x - 6)}" y="${r1(y0 - 6)}" width="${w + 12}" height="${h + 12}" rx="4" fill="none" stroke="${LINE}" stroke-width="4" stroke-opacity="${r2(g.swell)}"/>`;

      // the words over the plate, or beside it where the panel is low
      const nt = (q, xx, yy, z, e = {}) => T(q, xx, yy, z, { w: 700, bg: bgn, alert: 1, ...e });
      if (column) { const xa = a.side < 0 ? x + w + 16 : x - 16, cw = a.side < 0 ? right - xa : xa - left, an = a.side < 0 ? 'start' : 'end', ls = tw(name, fs(32)) > cw ? two(name) : [name], hd0 = passed ? 0 : 1; let q = Math.min(fs(32), cw / wide(ls)), wq = Math.min(fs(25), cw / tw(a.whereText, 1)); const hd = hd0 * wq * 1.12, tot = capH(q) + (ls.length - 1) * q * 1.04 + hd, k = Math.min(1, (H - 20 - yr - 12) / tot); if (k < 1) { q *= k; wq *= k; } const y = clamp(y0 + (h - tot * k) / 2, yr + 12, H) + capH(q); o += ls.map((k, i) => nt(k, xa, y + i * q * 1.04, q, { a: an })).join('') + (passed ? '' : nt(a.whereText, xa, y + (ls.length - 1) * q * 1.04 + wq * 1.12, wq, { a: an, w: 400 })); return; }
      const nx = wide(nm.ls) * nm.q, extra = wz ? tw(a.whereText, wz) + 18 : 0, toR = a.side > 0 && !split, mid = !a.side && !low;
      const ax = mid ? clamp(x + w / 2, left + nx / 2, right - nx / 2) : toR ? Math.max(x + w, left + nx) : Math.min(x + 1, wall - nx - extra);
      nm.ls.forEach((q, i) => { o += nt(q, ax, y0 - 10 - lift - (nm.ls.length - 1 - i) * nm.q * 1.06, nm.q, { a: mid ? 'middle' : toR ? 'end' : 'start' }); });
      if (extra) o += nt(a.whereText, ax + nx + 18, y0 - 10, wz, { w: 400 });
    }

    // unknown: a closed disc where you are, the same to every side. The world in front stays as it was
    function disc(a) {
      const { r, ic } = L.disc, faint = a.level === 'faint', R = x1 - x0 - 16, notes = [muted && MUTE].filter(Boolean), nz = fs(L.note), ws = Math.min(fs(L.where), R / tw(a.whereText, 1));
      const paint = on => on ? `<circle cx="${cx}" cy="${yr}" r="${r}" fill="${grad('am', [[0, v('alert-top')], [1, v('alert-low')]])}"/><circle cx="${cx}" cy="${yr}" r="${r - 6}" fill="none" stroke="${v('alert-frame')}" stroke-width="1.5"/>` + (g.heat > 0 ? `<circle cx="${cx}" cy="${yr}" r="${r}" fill="${v('alert-heat')}" fill-opacity="${r2(g.heat * .85)}"/>` : '') + icon(a.kind, cx - ic / 2, yr - ic / 2, ic, v('on-alert'))
        : `<circle cx="${cx}" cy="${yr}" r="${r - (faint ? 2 : 4)}" fill="${v('plate')}" stroke="${LINE}" stroke-width="${faint ? 3.5 : 8}"${faint ? ` stroke-dasharray="${r1((r - 2) * Math.PI / 18)} ${r1((r - 2) * Math.PI / 18 * .75)}"` : ''}/>` + icon(a.kind, cx - ic * (faint ? .42 : .5), yr - ic * (faint ? .42 : .5), r1(ic * (faint ? .84 : 1)), look === 'muted' ? v('ink') : LINE, faint ? 'outline' : 'solid');
      let s = `<circle cx="${cx}" cy="${yr}" r="${r + 6}" fill="#000" fill-opacity=".7"/>`;
      if (st.wake && g.ride < 1 && !muted && !faint) for (const [q, a2] of [[60, .35], [38, .6], [18, 1]]) s = `<circle cx="${cx}" cy="${yr}" r="${r1(r + 4 + q * (1.6 - g.ride * 1.4))}" fill="none" stroke="${v('alert')}" stroke-width="5" stroke-opacity="${a2}" clip-path="url(#${id}vw)"/>` + s; // the light closes in from all sides
      s += paint(look === 'full' && g.full); if (g.heat > 0 && look !== 'full' || g.swell > 0) s += `<circle cx="${cx}" cy="${yr}" r="${r + 7}" fill="none" stroke="${LINE}" stroke-width="5" stroke-opacity="${r2(Math.max(g.swell, g.heat))}"/>`;
      o += part('sign', `<circle data-body cx="${cx}" cy="${yr}" r="${r}" fill="none"/>` + s);
      const nt = (q, x, y, z, e = {}) => T(q, x, y, z, { a: 'middle', bg: PAN, alert: 1, ...e }), one = [a.name2, a.name].filter(Boolean).join(' ');
      if (row && !L.split) { const m = notes.length ? 22 + 24 + tw(notes[0], nz) : 0, tot0 = tw(one, 1) * fs(32) + 18 + tw(a.whereText, fs(L.where)) + m, k = Math.min(1, R / tot0), n = fs(32) * k, z = fs(L.where) * k; let x = cx - tot0 * k / 2; const y = H - 24;
        o += nt(one, x, y, n, { w: 700, a: 'start' }); x += tw(one, n) + 18 * k; o += nt(a.whereText, x, y, z, { a: 'start' }); x += tw(a.whereText, z) + 22 * k; if (notes.length) o += svg(HK.glyph('muteone'), x, y - 19 * k, r1(22 * k), v('ink')) + nt(notes[0], x + 27 * k, y, nz * k, { a: 'start' }); return; }
      const ls = a.name2 && !row ? [a.name2, a.name] : [one], lead = H < 700 || save && st.big ? 13 : 24, over = L.split ? 1 : Math.min(1, (pe0() - yr - r - 14) / (lead + fs(L.name - 1) * (.74 + (ls.length - 1) * 1.06) + fs(L.where) * 1.32 + notes.length * nz * 1.55)), n = over * Math.min(fs(ls.length > 1 ? L.min : L.split ? 32 : L.name - 1), R / wide(ls)); let y = L.split ? hz - (st.big ? 56 : 48) - (notes.length ? 20 : 0) : yr + r + n * .74 + lead;
      ls.forEach((q, i) => { o += nt(q, cx, y + i * n * 1.06, n, { w: 700 }); }); const wz = ws * over, mz = Math.max(19, nz * over); y += (ls.length - 1) * n * 1.06 + wz * (L.split ? 1.08 : H < 700 ? 1.18 : 1.32); o += nt(a.whereText, cx, y, wz);
      if (notes.length) { y += mz * (L.split || H < 700 ? 1.24 : 1.55); const w = tw(notes[0], mz) + mz * 1.12 + 5; o += svg(HK.glyph('muteone'), cx - w / 2, y - mz * .96, r1(mz * 1.12), v('ink')) + nt(notes[0], cx - w / 2 + mz * 1.12 + 5, y, mz, { a: 'start' }); }
    }
    function pe0() { return save && !row && st.big ? save[1] + 6 : end; }

    /* Everything that is not the leading alert, in the half that the leading alert leaves free. Leader in the sky: in the panel, big, on its own side.
     * Leader in the panel or around you: a dark strip under the status row, so that it does not claim a place in the sky. Never amber */
    function others() {
      const c = v('ink-2'), lines = rest.filter(q => q !== 'second'), split = L.split && seat === 'mid', AREA = ['Police activity nearby', 'General area only'], AREA1 = 'Police activity, general area', LOSS = 'Most signals are not heard';
      const X1 = xp - (row ? (save ? 6 : 18) : 17), z0 = L.tile - (row && save ? 8 : 0), tile = (s2, X, Y, z) => { // what it is, and on which side of the tile a bar or a wedge says where
        const q = 3, un = s2.where === 'unknown', wd = 13, side = s2.side ?? 0, up = s2.where === 'ahead', bars2 = s2.where === 'with', bar = (x, y, w, h) => `<rect x="${r1(x)}" y="${r1(y)}" width="${r1(w)}" height="${r1(h)}" fill="${c}"/>`;
        return part('tile', `<rect data-body x="${r1(X)}" y="${r1(Y)}" width="${z}" height="${z}" fill="none"/>` + (un ? `<circle cx="${X + z / 2}" cy="${Y + z / 2}" r="${z / 2 - 1.25}" fill="${v('plate')}" stroke="${c}" stroke-width="2.5"/>` : `<rect x="${X + 1.25}" y="${Y + 1.25}" width="${z - 2.5}" height="${z - 2.5}" rx="${q}" fill="${v('plate')}" stroke="${c}" stroke-width="2.5"/>`)
          + (un ? '' : bars2 ? bar(X, Y - 9, z, 6) + bar(X, Y + z + 3, z, 6) : s2.where === 'beside' ? (side ? [side] : [-1, 1]).map(k => bar(k < 0 ? X - 9 : X + z + 3, Y, 6, z)).join('') : s2.exact ? wedge(side ? (side > 0 ? X + z - 1 : X + 1) : X + z / 2, up ? Y : Y + z, side, wd, c, up) : bar(X, up ? Y - 9 : Y + z + 3, z, 6)) + icon(s2.kind, X + z * .13, Y + z * .13, r1(z * .74), v('ink'))); };
      const place2 = s2 => [s2.whereText, s2.text].filter(Boolean).join(', ');
      if (seat === 'high' || !A) { // the panel
        if (!row) return stack();
        let { y, step } = L.second; const ls1 = lines.slice(0, S ? 1 : 2), x = nose + 14, full = AREA.join(', ').replace('General', 'general'), foot = H - 20, top = wth ? yr + L.block[1] * .34 + 7 : yr + 9;
        const lowk = S ? Math.min(1, (foot - top) / (fs(25) * .74 + fs(23) * 1.08 + (ls1.length ? fs(L.line) * 1.08 : 0))) : 1; if (ls1.length) { y -= 13; step -= 3; } if (lowk < 1 || wth) { step = fs(23) * lowk * 1.08; y = Math.max(top + fs(25) * lowk * .74, Math.min(wth ? y : 0, foot - step * (ls1.length ? 2 : 1))); } // the rows end over the gesture bar and start under your own line, or under the bracket
        let right = X1; // where a row under the second alert has to end: at its tile
        if (S) for (const [tl, mo] of [[1, 1], [1, 0], [0, 1], [0, 0]]) {
          const left = tl && S.side < 0, X0 = nose + 14, z = z0, X = left ? X0 + 14 : X1 - z - (S.exact && S.side > 0 || S.where === 'beside' ? 14 : 0), Y = Math.max(yr + 5 + (S.where === 'ahead' || S.where === 'with' ? 9 : 0), Math.min(y - step * .82 - 2 + (save || S.where === 'ahead' || S.where === 'with' ? 6 : 0), H - z - (S.where === 'behind' || S.where === 'with' ? 13 : 4))), a0 = left ? X + z + 26 : X0, rm = (left || !tl ? X1 : X - (S.where === 'beside' ? 22 : 14)) - a0, more = mo && S.more, big1 = fs(25) * lowk, mz = Math.min(fs(22) * lowk, big1), tight = more && tw(S.name, big1) + 26 + tw(`+${S.more} more`, mz) > rm, n1 = Math.min(big1, (rm - (tight ? tw(`+${S.more}`, mz) + 12 : 0)) / tw(S.name, 1)), l2 = place2(S), n2 = Math.min(fs(23) * lowk, rm / tw(l2, 1), n1);
          if (tl && ls1.length && Y + z > y + step * 2 - 19 * .8) right = left ? X1 : X - 10; else right = X1;
          const need = ls1[0] === 'loss' ? tw(LOSS, 19) : ls1.length ? tw(AREA1, 19) : 0; if ((n1 < 19.5 || n2 < 19 || right - x < need) && (tl || mo)) continue;
          let t = (tl ? tile(S, X, Y, z) : '') + T(S.name, a0, y, n1, { w: 700, bg: PAN }) + T(l2, a0, y + step, n2, { bg: PAN });
          if (more) { const m = `+${S.more} more`, x = a0 + Math.max(tw(l2, n2), tw(S.name, n1)) + 26, mq = Math.min(mz, n1); t += !tight && rm + a0 - x > tw(m, mq) ? T(m, x, y, mq, { c, bg: PAN }) : T(`+${S.more}`, a0 + rm, y, mq, { a: 'end', w: 700, c, bg: PAN }); }
          o += part('second', t); break; }
        const rm = right - x; ls1.forEach((k, i) => { const t = k === 'loss' ? LOSS : tw(full, 20) <= rm ? full : AREA1, q = Math.min(fs(L.line) * lowk, rm / tw(t, 1)); o += part('line', T(t, x, (S ? y + step * 2 : L.second.y + 6) + i * q * 1.4, q, { w: 700, bg: PAN })); });
        return; }
      // upright: the rows are measured first, then drawn. The rows of a lost source and an area stand at the foot, the second alert over them in its usual seat; it moves up only if it must.
      // What leaves when the room is short, in this order: the area, "+3", the tile. Then the type gets smaller, never under 19. The loss never leaves
      function stack() {
        const x = x0 + 12, R = xp - 17, first = winLow + 9, bot = end - 14, sx = save ? save[0] - 12 : R, sy = save ? save[1] - 8 : end, zoom = st.big ? [1, .9, .82] : [1, .94, .88];
        const fit = (k, tl, more, ar) => {
          const g = foot2(k, lines.filter(q => q !== 'area' || ar)); if (!S) return { g };
          const left = S.side < 0, gap = S.exact && S.side || S.where === 'beside' ? 14 : 0, z = z0, X = left ? x + 14 : R - z - (left ? 0 : gap), a0 = tl && left ? X + z + 26 : x, far = tl && !left ? X - (S.where === 'beside' ? 22 : 14) : R, l2 = place2(S), step = L.second.step * k;
          const n1 = Math.min(fs(25) * k, (far - a0) / tw(S.name, 1)); let n2 = Math.min(fs(23) * k), ls = [l2]; if (tw(l2, n2) > far - a0) { if (tw(l2, Math.max(19, n2 * .84)) <= far - a0) n2 = (far - a0) / tw(l2, 1); else { ls = l2.split(/, (?=[^,]*$)/); if (ls[1]) ls[0] += ','; n2 = Math.min(n2, (far - a0) / wide(ls)); } }
          const mz = fs(22) * k, under = more && tl && (st.big || H < 700), own = more && !under, h = step * ls.length + (own ? step + 3 : 0) + (own ? mz : n2) * .24, ty = (S.where === 'ahead' || S.where === 'with' ? 9 : 0), low = (S.where === 'behind' || S.where === 'with' ? 12 : 0) + (under ? mz * .95 : 0);
          const yMin = first + n1 * .74, top = g.top - 13 * k; let y = Math.min(L.second.y, top - h); const Y = () => y - step * .82 - 2;
          if (tl) { const wideRow = g.rows.some(q => q.x + tw(q.t, q.z) > X - 8 || q.a === 'middle'); y = Math.min(y, (Math.min(sy, wideRow ? g.top - 6 : sy) - z - low) + step * .82 + 2); if (Y() - ty < yr + 14) return null; }
          if (y < yMin || Math.min(n1, n2, more ? mz : 99, ...g.rows.map(q => q.z)) < 18.9) return null;
          for (const [t, yy, q] of [...ls.map((t, i) => [t, y + step * (i + 1), n2]), ...(own ? [[`+${S.more} more`, y + step * (ls.length + 1) + 3, mz]] : [])]) if (yy + q * .24 > sy && a0 + tw(t, q) > sx) return null;
          return { g, y, Y: Y(), X, z, a0, n1, n2, ls, mz, step, own, under, tl };
        };
        const cfg = []; for (const [tl, more, ar] of [[1, 1, 1], [1, 1, 0], [1, 0, 0], [0, 0, 1], [0, 0, 0]]) for (const k of tl ? zoom : [1, .92, .84, .76, .68, .6]) cfg.push([k, tl, more && !!S?.more, ar]);
        if (!lost) cfg.sort((a, b) => b[3] - a[3]); // the area leaves only for a lost source
        let q = null; for (const f of cfg) if (q = fit(...f)) break; if (!q) return;
        if (S) { let t = q.tl ? tile(S, q.X, q.Y, q.z) : ''; t += T(S.name, q.a0, q.y, q.n1, { w: 700, bg: PAN }) + q.ls.map((k, i) => T(k, q.a0, q.y + q.step * (i + 1), q.n2, { bg: PAN })).join(''); if (q.own) t += T(`+${S.more} more`, q.a0, q.y + q.step * (q.ls.length + 1) + 3, q.mz, { c, bg: PAN }); if (q.under) t += T(`+${S.more}`, q.X + q.z / 2, q.Y + q.z + (S.where === 'behind' || S.where === 'with' ? 12 : 4) + q.mz * .82, q.mz, { a: 'middle', w: 700, c, bg: PAN }); o += part('second', t); }
        o += q.g.rows.map(k => part('line', T(k.t, k.x, k.y, k.z, { w: k.w, bg: PAN, a: k.a }))).join('');
      }
      if (split) { // 640 x 360 with the disc in the middle: under the disc
        const all = []; let y = H - 40; const flat = S ? (xp - x0 - 42) / (tw(S.name, 1) + tw(place2(S), 1) + (S.more ? tw(`+${S.more}`, 1) : 0)) : 99, duo = S && (save || st.big || flat < 19.5); if (duo) { const z1 = Math.min(fs(21), 23, (xp - x0 - 60) / tw(S.name, 1)), z2 = Math.min(fs(20), 21.5, (xp - x0 - 22) / tw(place2(S), 1)), c2 = clamp(cx, x0 + 8 + Math.max(tw(S.name, z1) + 40, tw(place2(S), z2)) / 2, xp - 8 - Math.max(tw(S.name, z1) + 40, tw(place2(S), z2)) / 2); y = H - 62 + z1 * .74; all.push(T(S.name + (S.more ? ` +${S.more}` : ''), c2, y, z1, { a: 'middle', w: 700, bg: PAN }) + T(place2(S), c2, y += z2 * 1.16, z2, { a: 'middle', bg: PAN })); } else if (S) { const z = Math.min(fs(21), (xp - x0 - 20 - 22) / (tw(S.name, 1) + tw(place2(S), 1) + (S.more ? tw(`+${S.more}`, 1) : 0))); let x = x0 + 10, w = tw(S.name, z) + 11 + tw(place2(S), z) + (S.more ? 11 + tw(`+${S.more}`, z) : 0); x = clamp(cx - w / 2, x0 + 8, xp - 8 - w); all.push(T(S.name, x, y, z, { w: 700, bg: PAN }) + T(place2(S), x + tw(S.name, z) + 11, y, z, { bg: PAN }) + (S.more ? T(`+${S.more}`, x + w, y, z, { a: 'end', w: 700, c, bg: PAN }) : '')); y += z * 1.2; }
        if (!S && lines.length) { const t = lines[0] === 'loss' ? LOSS : AREA1, z = Math.min(fs(21), (xp - x0 - 20) / tw(t, 1)); all.push(T(t, clamp(cx, x0 + 8 + tw(t, z) / 2, xp - 8 - tw(t, z) / 2), y + 6, z, { a: 'middle', w: 700, bg: PAN })); }
        o += part('second', all.join('')); if (!S || !lines.length) return; }
      // the strip under the status row: the second alert, what is lost, the area. All of it is measured first, so that it never comes down to the horizon and never loses the lost source
      const yt = L.ann.y + L.ann.h, one = row && !L.split, most = split ? hz - (st.big ? 58 : 50) - (muted ? 20 : 0) - fs(32) * .74 - 5 : hz - (row ? 14 : 26), wr = x1 - x0 - 26, full = AREA.join(', ').replace('General', 'general'), T2 = S && !split, nl = !!lost;
      const plan = (k, tl, mo, ar) => {
        let y = yt, s = ''; const z = (row ? (L.split ? 42 : 40) : 46), n1 = fs(24) * k, n2 = fs(21) * k, X = x0 + 20, a0 = tl ? X + z + 22 : x0 + 14, m = mo && S?.more ? `+${S.more}` : '', sizes = [];
        if (T2) { const rm = x1 - 14 - a0 - (m ? tw(m, n1) + 12 : 0), nm = S.name, pl = place2(S); let h;
          if (one) { const q = Math.min(1, rm / (tw(nm, n1) + 14 + tw(pl, n2))); h = Math.max(tl ? 54 : 34, n1 * q + 22); const b = y + h / 2 + n1 * q * .36; sizes.push(n1 * q, n2 * q); s += T(nm, a0, b, n1 * q, { w: 700, bg: CON }) + T(pl, a0 + tw(nm, n1 * q) + 14 * q, b, n2 * q, { bg: CON }) + (m ? T(m, x1 - 14, b, n1 * q, { a: 'end', w: 700, c, bg: CON }) : ''); }
          else { const wide2 = x1 - 14 - a0, q1 = Math.min(n1, rm / tw(nm, 1)); let ls = [pl], q2 = Math.min(n2, wide2 / tw(pl, 1)); if (q2 < 19 && pl.includes(', ')) { ls = pl.split(/, (?=[^,]*$)/); ls[0] += ','; q2 = Math.min(n2, wide2 / wide(ls)); } q2 = Math.min(q2, q1); if (tl && st.big && q1 < fs(24) * .72) return null; const th = /* in large type words come before the picture */ q1 * .74 + q2 * 1.24 * ls.length; h = Math.max(tl ? z + 20 : 0, th + 22); sizes.push(q1, q2); const t0 = y + (h - th) / 2 + q1 * .74; s += T(nm, a0, t0, q1, { w: 700, bg: CON }) + ls.map((t, i) => T(t, a0, t0 + q2 * 1.24 * (i + 1), q2, { bg: CON })).join('') + (m ? T(m, x1 - 12, t0, Math.min(n1, 30, q1 * 1.1), { a: 'end', w: 700, c, bg: CON }) : ''); }
          if (tl) s = tile(S, X, y + (h - z) / 2 - (S.where === 'behind' ? 3 : S.where === 'ahead' ? -3 : 0), z) + s; y += h; }
        for (const n of lines) { if (n === 'area' && !ar) continue; const big = fs(L.line - 1) * k, one1 = n === 'loss' ? [LOSS] : tw(full, 20) <= wr ? [full] : [AREA1], z1 = Math.min(big, wr / wide(one1)), t2 = z1 < Math.max(19, big * .74) && !split ? (n === 'loss' ? two(LOSS) : AREA) : one1, q = Math.min(big, wr / wide(t2)), h = q * (t2.length - 1) * 1.16 + q * 1.42; sizes.push(q);
          if (y > yt) s += `<rect x="${x0 + 14}" y="${r1(y)}" width="${x1 - x0 - 28}" height="1" fill="${v('line')}"/>`; t2.forEach((t, i) => { s += T(t, x0 + 14, y + (h - (t2.length - 1) * q * 1.16) / 2 + q * .36 + i * q * 1.16, i && n === 'area' ? Math.max(19, q * .92) : q, { w: i && n === 'area' ? 400 : 700, bg: CON }); }); y += h; }
        return y > most + 1 || Math.min(...sizes) < 18.9 ? null : { s, y }; };
      const cfg = [], ks = [1, .92, .85, .78, .7, .62, .55, .5]; for (const [tl, mo, ar] of [[1, 1, 1], ...(nl ? [[1, 1, 0]] : []), [1, 0, 1], ...(nl ? [[1, 0, 0]] : []), [0, 1, 1], [0, 0, 1], [0, 1, 0], [0, 0, 0]]) for (const k of tl ? (st.big ? ks.slice(0, 4) : ks.slice(0, 3)) : ks) cfg.push([k, tl, mo, ar]);
      if (nl) cfg.sort((a, b) => a[3] - b[3] || 0).sort((a, b) => (b[0] >= .85 && b[1] && b[3]) - (a[0] >= .85 && a[1] && a[3])); // with a lost source the area leaves before anything else does
      let p = null; for (const f of cfg) if (p = plan(...f)) break; if (!p || p.y === yt) return;
      o += part('second', `<rect x="${x0}" y="${yt}" width="${x1 - x0}" height="${r1(p.y - yt)}" fill="${v('console')}" fill-opacity=".86"/><rect x="${x0}" y="${r1(p.y)}" width="${x1 - x0}" height="1.5" fill="${v('line')}"/>` + p.s);
    }

    // not hearing everything: the horizon breaks, the lights go out. This stays, whatever else is heard
    function breaks() {
      const u = row ? .75 : 1, dash = 40 * u, gap = 12 * u; let s = ''; for (let q = x0; q < x1; q += dash + gap) s += `M${r1(q)} ${hz - 3}h${r1(Math.min(dash, x1 - q))}v6h${r1(-Math.min(dash, x1 - q))}Z`;
      defs += `<pattern id="${id}ht" width="9" height="9" patternUnits="userSpaceOnUse" patternTransform="skewX(-38)"><rect width="3.4" height="9" fill="${v('lost')}"/></pattern>`;
      o += `<rect x="${x0}" y="${hz + 7}" width="${x1 - x0}" height="${r1(13 * u)}" fill="url(#${id}ht)" fill-opacity=".8"/><path d="${s}" fill="${v('lost')}"/>`;
    }
    function loss() { // the app's own two sentences (HudScreen.kt:2354): the first is the white plate in the status row, the second stands large in the empty sky
      breaks(); const x = x0 + 9, rm = x1 - x - 10, ls = row ? [st.deaf.b] : two(st.deaf.b), z = Math.min(fs(39), rm / wide(ls)), y = hz - (row ? 24 : 30) - (ls.length - 1) * z * 1.1; o += part('loss', ls.map((t, i) => T(t, x, y + i * z * 1.1, z, { w: 700, bg: SKY, alert: 1 })).join(''));
    }
    // an area is not a thing and has no place. Nothing moves and nothing is taken away: the road, the dial and the speed stay as they were, two lines of words stand free in the sky, in the middle, without a sign, without amber
    function area() {
      const a = row ? ['Police activity nearby'] : ['Police activity', 'nearby'], z = Math.min(fs(row ? 36 : H < 700 ? 34 : 39), (x1 - x0 - 24) / wide(a)), z2 = Math.max(20, Math.min(fs(25), z * .7)), top = L.ann.y + L.ann.h, tot = z * .74 + (a.length - 1) * z * 1.1 + z2 * 1.5, y = top + (hz - (row ? 14 : 34) - top - tot) * .55 + z * .74, c = clamp(cx, x0 + 12 + z * wide(a) / 2, x1 - 12 - z * wide(a) / 2);
      o += part('area', a.map((t, i) => T(t, c, y + i * z * 1.1, z, { a: 'middle', w: 700, bg: SKYL, alert: 1 })).join('') + T('General area only', c, y + (a.length - 1) * z * 1.1 + z2 * 1.5, z2, { a: 'middle', bg: SKYL, alert: 1 }));
    }

    // ====================================================== 3. the panel: you
    function panel() {
      o += `<rect x="${x0}" y="${yr}" width="${x1 - x0}" height="${end - yr}" fill="${grad('pn', [[0, v('panel-top')], [1, v('panel-low')]])}"/><rect x="${x0}" y="${yr - .75}" width="${x1 - x0}" height="1.5" fill="${v('line')}"/>`;
      if (st.heading != null && !st.idle && !(st.menu && !A) && !(row && wth) && (!A || seat === 'high' && !(row ? rest.length : !dialStays()))) rose(!!A || lost, !row && rest.length > 0 && foot2(1).top < L.rose.top + (H < 700 ? 88 : 104) + 12, !row && rest.length ? foot2(1).top : 9999); // Bluetooth off: the sky is dead, but GPS still knows where you head
    }
    // the rows at the foot of the panel: what is lost, then the area. They stand beside the key of Sentinel R8, never under it. In: a size factor. Out: the rows and their upper edge
    function foot2(k = 1, which = rest.filter(q => q !== 'second')) {
      const mid = !S && !save, x = x0 + 12, w = (save ? save[0] - 12 : x1 - 17) - x, want = fs(L.line) * k, out = []; let y = end - 14;
      for (const n of [...which].reverse()) { const one = n === 'loss' ? ['Most signals are not heard'] : ['Police activity nearby', 'General area only'], z1 = Math.min(want, w / wide(one)), ls = n === 'loss' && z1 < Math.max(19, want * .8) ? two(one[0]) : one, z = Math.min(want, w / wide(ls));
        for (let i = ls.length - 1; i >= 0; i--) { const q = n === 'area' && i ? Math.max(Math.min(z, 19), z * .88) : z; y -= q * .22; out.unshift({ t: ls[i], x: mid ? clamp(cx, x + tw(ls[i], q) / 2, x + w - tw(ls[i], q) / 2) : x, y, z: q, w: n === 'area' && i ? 400 : 700, a: mid ? 'middle' : 'start' }); y -= q * (i ? .86 : .74); }
        y -= 9 * k; }
      return { rows: out, top: out.length ? y + 9 * k : end };
    }
    function dialStays() { return !S && (!rest.length || foot2(1).top > L.rose.top + (H < 700 ? 58 : 66)); } // the rows stand under the arc: then the dial stays where it was. Only its letters give way
    function rose(quiet, bare, under = 9999) { // the heading, measured by GPS while you move; standing still, the last one stays. The same instrument in calm and in an alert, there one step darker
      const { r, top } = L.rose, cy = top + r, hd = st.heading, NM = ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'], low = end, k = quiet ? .5 : 1; let s = '';
      defs += `<clipPath id="${id}rs"><rect x="${x0}" y="${yr}" width="${x1 - x0}" height="${low - yr}"/></clipPath>`;
      const at = (a, q) => [cx + q * Math.sin(a * Math.PI / 180), cy - q * Math.cos(a * Math.PI / 180)].map(r1).join(' '), lim = row ? 62 : 56, lr = r - (row ? 35 : 36); defs += `<path id="${id}ar" d="M${at(-lim, lr)}A${lr} ${lr} 0 0 1 ${at(lim, lr)}"/>`;
      s += `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${grad('dl', [[0, v('dial')], [1, v('panel-low')]], user(top, low))}"/><path d="M${at(-lim, r + 4.5)}A${r + 4.5} ${r + 4.5} 0 0 1 ${at(lim, r + 4.5)}" fill="none" stroke="${v('line')}" stroke-width="1" stroke-opacity=".4"/><path d="M${at(-lim, r)}A${r} ${r} 0 0 1 ${at(lim, r)}" fill="none" stroke="${v('line')}" stroke-width="1.5"/>`; let t1 = '', t2 = '', words = '', arc = '', gone = 0;
      for (let a = Math.ceil((hd - lim) / 5) * 5; a <= hd + lim; a += 5) { const q = a - hd; if (a % 45 === 0) t2 += `M${at(q, r)}L${at(q, r - 15)}`; else if (a % 15 === 0) t2 += `M${at(q, r)}L${at(q, r - 11)}`; else t1 += `M${at(q, r)}L${at(q, r - 6)}`;
        if (a % 45 === 0) { const [px, py] = at(q, lr).split(' ').map(Number); if (py < low - 6 && py >= under - 8) gone = 1; if (py < low - 6 && (st.road || Math.abs(q) > 13) && px > x0 + 16 && px < x1 - 16) arc += `<text font-size="20" fill="${v('ink-2')}" text-anchor="middle" data-bg="${PAN}"><textPath href="#${id}ar" startOffset="${r1((q + lim) * Math.PI / 180 * lr)}">${NM[((a / 45) % 8 + 8) % 8]}</textPath></text>`; } }
      s += `<path d="${t1}" stroke="${v('ink-2')}" stroke-width="1.5" stroke-opacity=".7"/><path d="${t2}" stroke="${v('ink-2')}" stroke-width="2.2"/><path d="M${cx - 8} ${top - 14}h16l-8 13z" fill="${v('ink')}"/>`;
      const nm = NM[Math.round(hd / 45) % 8]; if (!gone) words += arc; /* the letters of the arc come or go together */ words += bare ? '' : st.road ? T(st.road, cx, row ? H - 24 : top + 112, Math.min(fs(26), (x1 - x0 - 60) / tw(st.road, 1)), { a: 'middle', c: v(quiet ? 'ink-2' : 'ink'), bg: PAN }) : row ? '' : T(nm, cx, top + (H < 700 ? 88 : 104), H < 700 ? 30 : 34, { a: 'middle', c: v(quiet ? 'ink-2' : 'ink'), bg: PAN });
      o += `<g clip-path="url(#${id}rs)"><g${quiet ? ` opacity="${k}"` : ''}>${s}</g>${words}</g>`;
    }
    function speedTape(mph) { // always measured, so it may always be read. The scale fades away from the window; in an alert all of it steps back, the window does not
      const { x, w, y0, px, wx } = L.tape, xr = x + w, ft = 12, tp = grad('tg', [[0, v('tape-top')], [.5, v('tape')], [1, v('tape-top')]]), q0 = !!A || st.area; let s = `<rect x="0" y="${row ? 0 : y0}" width="${xr}" height="${end - (row ? 0 : y0)}" fill="${tp}"/><rect x="${xr - 1.5}" y="${y0}" width="1.5" height="${end - y0}" fill="${v('line')}"/><rect x="${xr - 4}" y="${y0}" width="1" height="${end - y0}" fill="${v('line')}" fill-opacity=".35"/>`;
      const c = L.cap, hf = c / 2, sw = 14, dw = FIG.geo(sw).w * c / 100, adv = dw + c * .13, ux = wx + 7 + adv * 2, r = ux + dw + 8, l = ux - c * .1, m = winM, M = winT, wl = mph != null && mph < 100 ? wx + adv - 5 : wx, uq = Math.min(fs(19), row ? (w - 15) / 2.1 : (w - 13 - (st.big ? 8 : 2)) / tw('mph', 1)), uy = yr + m + (st.big ? 9 : 5) + uq * .74, far = Math.max(yr - y0, end - yr);
      if (mph != null) for (let q = 0; q <= 160; q += 2) { const y = yr - (q - mph) * px, big = q % 10 === 0; if (y < y0 + 10 || y > end - ft || (y > yr && y < uy + 6)) continue; const fade = r2(clamp(1.12 - Math.abs(y - yr) / far * .95, .16, 1) * (q0 ? .42 : 1));
        s += `<rect x="${xr - (big ? 17 : 10)}" y="${r1(y - (big ? 1.25 : .75))}" width="${big ? 15.5 : 8.5}" height="${big ? 2.5 : 1.5}" fill="${v('ink-2')}" fill-opacity="${fade}"/>`;
        if (big && Math.abs(y - yr) > m + 12 && y > y0 + 16 && !(y > yr && y < uy + 15)) s += `<g opacity="${fade}">${N(String(q), xr - 23, y - 8.5, 17, 13, v('ink-2'), 14, 'end').svg}</g>`; }
      const unit = mph != null ? T('mph', xr - (st.big ? 13 : 12), uy, uq, { a: 'end', c: v('ink'), bg: TAPE }) : ''; // number and unit are one thing: it sits in the notch of the window
      if (st.trend && Math.abs(st.trend) >= 2) { const X = r + 15, Y = yr - st.trend * px, k = Math.sign(st.trend); s += `<path d="M${r1(X)} ${yr - 4 * k}V${r1(Y + 9 * k)}" stroke="${v('ink')}" stroke-width="3"/><path d="M${r1(X - 7)} ${r1(Y + 11 * k)}L${r1(X)} ${r1(Y)}L${r1(X + 7)} ${r1(Y + 11 * k)}Z" fill="${v('ink')}"/>`; } // where the speed will be in ten seconds
      o += `<g data-part="tape"><rect data-body x="0" y="${y0}" width="${xr}" height="${end - y0}" fill="none"/>${s}</g>`; s = '';
      // the window: exact edges, and a drum for the last digit
      const box = `M${r1(wl)} ${r1(yr - m)}H${r1(l)}V${r1(yr - M)}H${r1(r)}V${yr - 9}L${r1(r + 9)} ${yr}L${r1(r)} ${yr + 9}V${r1(yr + M)}H${r1(l)}V${r1(yr + m)}H${r1(wl)}Z`; s += `<rect data-body x="${r1(wl)}" y="${r1(yr - m)}" width="${r1(l - wl)}" height="${r1(m * 2)}" fill="none"/><rect data-body x="${r1(l)}" y="${r1(yr - M)}" width="${r1(r - l + 9)}" height="${r1(M * 2)}" fill="none"/><path d="${box}" fill="none" stroke="#000" stroke-width="7" stroke-opacity=".8"/><path d="${box}" fill="${v('window')}" stroke="${v('ink')}" stroke-width="2.5"/>`;
      if (mph == null) { o += part('speed', s + `<path d="M${r1(ux - adv + 5)} ${yr}h${r1(dw - 10)}M${r1(ux + 5)} ${yr}h${r1(dw - 10)}" stroke="${v('ink-2')}" stroke-width="5"/>`); return; }
      const str = String(mph), u = +str.at(-1), step = c * 1.1; str.slice(0, -1).split('').reverse().forEach((d, i) => { s += N(d, ux - adv * (i + 1), yr - hf, c, sw, v('ink'), 12).svg; });
      defs += `<clipPath id="${id}dr"><rect x="${r1(l + 1.5)}" y="${r1(yr - M + 1.5)}" width="${r1(r - l - 3)}" height="${r1(M * 2 - 3)}"/></clipPath>`;
      s += `<g clip-path="url(#${id}dr)">${[[u + 1, -1], [u, 0], [u - 1, 1]].map(([d, k]) => mph === 0 && k === 1 ? '' : N(String((d + 10) % 10), ux, yr - hf + k * step, c, sw, v(k ? 'ink-2' : 'ink'), 12).svg).join('')}</g>`;
      const e = (M - hf) / (2 * M), sh = grad('ds', [[0, '#000', .93], [r2(e * .96), '#000', .34], [r2(e), '#000', 0], [r2(1 - e), '#000', 0], [r2(1 - e * .96), '#000', .34], [1, '#000', .93]]);
      s += `<rect x="${r1(l + 1.5)}" y="${r1(yr - M + 1.5)}" width="${r1(r - l - 3)}" height="${r1(M * 2 - 3)}" fill="${sh}"/><path d="M${r1(l + 3)} ${r1(yr - M + 3)}H${r1(r - 3)}" stroke="${v('ink')}" stroke-width="1" stroke-opacity=".28"/>`;
      o += part('speed', s) + part('unit', unit);
    }
    // your own mark: one line from your speed, across your car, to zero on the distance tape. Thin while nothing is heard
    function own() {
      if (seat === 'mid') return;
      const hot = !!A && A.level !== 'passed', t = hot ? 4.5 : 3, ink = v(hot ? 'ink' : 'ink-2'), n0 = st.idle ? cx - half(yr) : nose + 9, hw = half(yr), gp = row ? 34 : 28, legs = A?.where === 'beside' && !(A.exact && A.side) ? L.block[0] / 2 + 8 : 0, tk = L.split && seat === 'low' ? 0 : 11, e = ranged ? L.right.x : cx + hw - (legs ? legs + 4 : 0), xl = cx - gp, xr = cx + gp;
      const d = (legs ? `M${r1(cx - hw + legs + 4)} ${yr}` : `M${r1(n0)} ${yr}`) + `H${xl}v${tk}M${r1(e)} ${yr}H${xr}v${tk}` + (legs && cx - hw - legs - 4 > n0 + 16 ? `M${r1(n0)} ${yr}H${r1(cx - hw - legs - 4)}` : '');
      o += `<path d="${d}" fill="none" stroke="#000" stroke-width="${t + 4}" stroke-opacity=".8"/><path d="${d}" fill="none" stroke="${ink}" stroke-width="${t}"/><rect x="${cx - 6}" y="${yr - 6}" width="12" height="12" fill="#000" fill-opacity=".8"/><rect x="${cx - 3.75}" y="${yr - 3.75}" width="7.5" height="7.5" fill="${v('ink')}"/>`;
    }
    function distTape(a) { // only when there is a distance. Same law as the road, so the same height means the same place
      const { x, w } = L.right, bh = seat === 'low', f = bh ? back : depth, y0 = bh ? yr : hz + 1, y1 = bh ? pe : yr + (row ? 14 : 22), c = LINE, show = row ? [0, 100, 500] : bh ? [0, 100, 300, 1000] : [0, 100, 300, 1000];
      let s = `<rect x="${x}" y="${y0}" width="${w}" height="${y1 - y0}" fill="${v('tape')}"/><rect x="${x}" y="${y0}" width="1.5" height="${y1 - y0}" fill="${v('line')}"/><rect x="${x + 3.5}" y="${y0}" width="1" height="${y1 - y0}" fill="${v('line')}" fill-opacity=".35"/>`;
      for (const d of [0, 50, 100, 150, 200, 300, 400, 500, 600, 800, 1000, 1500, 2000]) { const y = f(d), big = show.includes(d); if (y > y1 - 3 || y < y0 + 3) continue; s += `<rect x="${x + 1.5}" y="${r1(y - 1)}" width="${big ? 12 : 6.5}" height="${big ? 2 : 1.4}" fill="${v('ink-2')}" fill-opacity="${big ? 1 : .6}"/>`; if (big && y > y0 + 9 && y < y1 - 7) { const i = show.indexOf(d), by = d <= a.dist && !(show[i + 1] <= a.dist) || d > a.dist && !(show[i - 1] > a.dist); s += `<g opacity="${by ? 1 : .5}">${N(String(d), x + 17, y - 7, 14, 13, v('ink-2'), 9).svg}</g>`; } }
      if (!bh) { // the foot of the sign and its reading on the tape are one height
        if (a.exact) { const yd = f(a.dist), F = foot(a); s += `<rect x="${x}" y="${r1(yd)}" width="5.5" height="${r1(yr - yd)}" fill="${c}"/><path d="M${x - 15} ${r1(yd - 8)}L${x + 1} ${r1(yd)}L${x - 15} ${r1(yd + 8)}Z" fill="${c}"/>`; if (x - 19 > F.x + 6) s += `<path d="M${r1(F.x + 3)} ${r1(yd)}H${x - 14}" stroke="${c}" stroke-width="1.5" stroke-dasharray="4 4"/>`; }
        else { const a0 = f(a.dist * lo(a)), a1 = f(a.dist * hi(a)); s += `<rect x="${x - 4}" y="${r1(a1)}" width="10" height="${r1(a0 - a1)}" fill="${c}"/>`; } }
      else if (a.exact) s += `<rect x="${x}" y="${yr}" width="5.5" height="${r1(f(a.dist) - yr)}" fill="${c}"/>`; else s += `<rect x="${x - 1}" y="${r1(f(a.dist * lo(a)))}" width="9" height="${r1(f(a.dist * hi(a)) - f(a.dist * lo(a)))}" fill="${c}"/>`;
      o += part('scale', `<rect data-body x="${x}" y="${y0}" width="${w}" height="${y1 - y0}" fill="none"/>` + s);
    }

    // ====================================================== 4. status row and keys
    /* The dark row of an airliner: nothing but "Listening" while all is normal. What is not normal is a white plate, at the right end, always in this order:
     * a lost source, sound off, no GPS. If they do not fit, the last ones shrink to pictogram and "off". The words come first */
    function status() {
      const { x, w, y, h, big, small } = L.ann, q = Math.min(fs(big), h * .92), xr = x + w, sz = Math.min(fs(small), h * .72), ic = h - 13, white = night ? '#bcc6ca' : '#f3f8fa'; let s = `<rect data-body x="${x}" y="${y}" width="${w}" height="${h}" fill="none"/><rect x="${x}" y="0" width="${w}" height="${y + h}" fill="${v('console')}" fill-opacity=".62"/>${L.ann.bare ? '' : `<rect x="${x}" y="${y + h - 1}" width="${w}" height="1" fill="${v('line')}" fill-opacity=".8"/>`}`;
      let xe = xr - 6; if (st.lab) { const lw = 60; s += `<rect x="${xe - lw - 1}" y="${y + (h - 26) / 2}" width="${lw}" height="26" rx="2" fill="none" stroke="${v('ink')}" stroke-width="2"/>` + T('LAB', xe - 1 - lw / 2, y + h / 2 + 7, 20, { a: 'middle', w: 700, bg: CON }); xe -= lw + 10; }
      /* a lost source keeps its words at every size. The others give way first: words, then pictogram and "off", then the pictogram alone; then all type goes down to 19 */
      const word = st.idle ? 'Not listening' : 'Listening', L0 = x + 14, it = [lost && { t: st.deaf.a, g: 'bluetoothoff', all: 1 }, st.soundOff && { t: 'Sound off', g: 'soundoff', s: 'off' }, st.quiet && !st.soundOff && { t: 'Quiet below 15 mph', g: 'soundoff', s: 'Quiet', open: 1 }, st.noGps && { t: 'No GPS', g: 'locationoff', s: 'off' }].filter(Boolean); let sq = sz, air2 = 1;
      const W1 = k => k.all ? ic + 8 + tw(k.t, sq) + 20 * air2 : k.lv === 2 ? ic + 10 * air2 : k.lv === 1 ? ic + 6 + tw(k.s, sq) + 16 * air2 : tw(k.t, sq) + 20;
      const room = xe - (lost ? x + 6 : L0 + tw(word, q) + 14), need = () => it.reduce((n, k) => n + W1(k) + 6, -6); for (const lv of [1, 2]) for (let i = it.length - 1; i >= 0 && need() > room; i--) if (!it[i].all && !(lv === 2 && it[i].open)) it[i].lv = lv; while (need() > room && sq > 19) sq = Math.max(19, sq - .5); if (need() > room) air2 = .55;
      if (!lost) s += T(word, L0, y + h / 2 + q * (L.ann.bare ? .27 : .36), q, { w: 700, c: st.idle ? v('ink') : v('on'), bg: CON });
      let X = xe - Math.max(0, need()); if (lost) X = x + 6; const spare = lost ? Math.max(0, xe - X - need()) : 0;
      it.forEach((k, i) => { const bw = W1(k) + (i ? 0 : spare), pic = k.lv || k.all, txt = k.lv === 2 ? '' : k.lv ? k.s : k.t, tot = pic ? ic + (txt ? (k.lv ? 6 : 8) + tw(txt, sq) : 0) : tw(txt, sq), tx = X + (bw - tot) / 2, cc = k.open ? v('ink') : '#000'; s += `<rect x="${r1(X + (k.open ? 1 : 0))}" y="${y + (k.open ? 4 : 3)}" width="${r1(bw - (k.open ? 2 : 0))}" height="${h - (k.open ? 9 : 7)}" rx="2" ${k.open ? `fill="${v('console')}" stroke="${v('ink-2')}" stroke-width="2"` : `fill="${v('lost')}"`}/>` + (pic ? icon(k.g, tx, y + 3 + (h - 7 - ic) / 2, ic, cc) : '') + (txt ? T(txt, pic ? tx + ic + (k.lv ? 6 : 8) : tx, y + h / 2 - .5 + sq * .36, sq, { w: 700, c: cc, bg: k.open ? CON : white }) : ''); X += bw + 6; }); // Quiet Ride is a setting that works, not a fault: an open plate
      o += part('status', s);
    }
    function capFill() { grad('kc', [[0, v('key-top')], [1, v('key-low')]]); }
    function keyBox(x, y, w, h, c, edge = 1.5, fill = null) { return `<rect x="${r1(x + 1)}" y="${r1(y + 1)}" width="${r1(w - 2)}" height="${h - 2}" rx="6" fill="${fill ?? `url(#${id}kc)`}" stroke="${c}" stroke-width="${edge}"/><rect x="${r1(x + 7)}" y="${r1(y + 2.4)}" width="${r1(w - 14)}" height="1" fill="${v('ink-2')}" fill-opacity=".3"/>`; }
    /* Stop, Sound, Menu, Mute this: always these seats, 20 dp and more between them. The fourth is plain console until there is something to mute. Muted: white bar, crossed bell, the word Muted */
    function keys() {
      const R = L.rail, k = L.key, B = !!st.big; capFill(); let s = R ? `<rect data-body x="${R.x}" width="${W - R.x}" height="${H}" fill="${v('console')}"/><rect x="${R.x}" width="1.5" height="${H}" fill="${v('line')}"/>` : `<rect data-body y="${end}" width="${W}" height="${H - end}" fill="${v('console')}"/><rect y="${end}" width="${W}" height="1.5" fill="${v('line')}"/>`;
      const all = [['Stop', HK.glyph('stop')], ['Sound', HK.glyph(st.soundOff ? 'soundoff' : 'sound')], ['Menu', HK.glyph('menu')]]; if (st.lab && R && !L.save) all.push(['Save', HK.glyph('save')]);
      all.push([muted ? 'Muted' : B ? 'Mute|this' : 'Mute this', muted ? HK.glyph('muteone') : BELL(), 1]); const n = all.length, q = (R ? R.q : k.q) ?? fs(19), words = t => t.split('|');
      let box; if (R) { const hh = n > 4 ? 58 : R.h, last = n > 4 ? 58 : R.tall ?? R.h, gap = (H - R.y0 - 6 - hh * (n - 1) - last) / (n - 1); box = all.map((_, i) => [R.x + (W - R.x - R.w) / 2 + .75, R.y0 + i * (hh + gap), R.w, i === n - 1 ? last : hh]); }
      else if (k.x) box = all.map((_, i) => [k.x[i], k.y, k.w[i], k.h]);
      else { const ws = ['Stop', 'Sound', 'Menu', 'Muted'].map((t, i) => tw(i === 3 ? (muted ? t : 'Mute') : t, q) + k.pad * 2), gap = (W - 10 - ws.reduce((a, b) => a + b)) / 3; let x = 5; box = ws.map(w => { const b = [x, k.y, w, k.h]; x += w + gap; return b; }); }
      all.forEach(([t, gl, own4], i) => { if (own4 && !A) return; const [x, y, w, h] = box[i], latch = own4 && muted || t === 'Menu' && st.menu && !A, c = own4 ? (live && !muted && !st.quiet ? v('alert') : v('ink')) : latch ? v('ink') : v('ink-2'), ls = words(t), is = Math.min(38, Math.round((h - 10 - ls.length * q * .98) * (B ? .92 : .82))), tot = is + 5 + q * .74 + (ls.length - 1) * q, top = y + (h - tot) / 2 - 1, up = latch ? 3 : 0;
        s += `<g data-touch="${t.replace('|', ' ')}" role="button" aria-label="${t === 'Save' ? 'Save signals' : t === 'Muted' ? 'This alert is muted. Sound it again' : t.replace('|', ' ')}">` + keyBox(x, y, w, h, up ? v('ink') : v('line'), up ? 2.5 : 1.5) + (up ? `<path d="M${r1(x + 1.5)} ${r1(y + 9)}v-2q0 -6 6 -6h${r1(w - 15)}q6 0 6 6v2z" fill="${v('ink')}"/>` : '') + svg(gl, x + w / 2 - is / 2, top + up, is, c) + ls.map((t, j) => T(t, x + w / 2, top + is + 5 + q * .74 + j * q + (up ? 2 : 0), q, { a: 'middle', c, bg: KEY })).join('') + '</g>'; });
      o += part('keys', s); if (save || st.lab && L.saveTape) saveKey();
    }
    /* The menu while driving: it covers the panel and nothing else. The state, the speed, the picture and the three keys stay where they are. Three pages and one wide way back, 56 dp and more.
     * An alert closes it at once; without a touch it closes after 10 seconds; the Menu key, latched like a muted alert, closes it too */
    function menu() {
      const four = row || H < 700 && st.big, g = row ? 12 : H < 700 ? (four ? 10 : 8) : 14, X = row ? nose + 14 : 8, Wd = (row ? x1 - 8 : W - 8) - X, y0 = row ? yr + 14 : winLow + 11, y1 = row ? H - 10 : end, it = [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']], hb = row ? y1 - y0 : four ? y1 - y0 - 2 * g : H < 700 ? 58 : 66, h1 = four ? hb : y1 - y0 - 3 * g - hb, w1 = four ? (Wd - 3 * g) / 4 : (Wd - 2 * g) / 3, q = Math.min(fs(row ? 21 : 23), (w1 - 12) / tw('Setup', 1));
      if (!row) o += `<rect y="${r1(y0)}" width="${W}" height="${r1(end - y0)}" fill="${v('console')}"/><rect y="${r1(y0)}" width="${W}" height="2" fill="${v('horizon')}"/>`; let s = '';
      it.forEach(([t, k], i) => { const x = X + i * (w1 + g), y = row ? y0 : y0 + g, is = Math.min(44, h1 - q - 16), top = y + (h1 - is - 7 - q * .74) / 2; s += `<g data-touch="${t}" role="button" aria-label="${t}">` + keyBox(x, y, w1, r1(h1), v('line')) + icon(k, x + w1 / 2 - is / 2, top, r1(is), v('ink')) + T(t, x + w1 / 2, top + is + 7 + q * .74, q, { a: 'middle', bg: KEY }) + '</g>'; });
      const bx = four ? X + 3 * (w1 + g) : X, by = row ? y0 : four ? y0 + g : y0 + 2 * g + h1, bw = four ? w1 : Wd, qb = four ? q : fs(24), tot = 24 + 12 + tw('Back', qb), ax = four ? bx + bw / 2 - 13 : bx + (bw - tot) / 2, isb = Math.min(44, hb - qb - 16), ay = four ? by + (hb - isb - 7 - qb * .74) / 2 + isb / 2 : by + hb / 2; s += `<g data-touch="Back" role="button" aria-label="Back to the road">` + keyBox(bx, by, bw, r1(hb), v('ink'), 2.5) + `<path d="M${r1(ax + 14)} ${r1(ay - 12)}L${r1(ax + 2)} ${r1(ay)}L${r1(ax + 14)} ${r1(ay + 12)}M${r1(ax + 2)} ${r1(ay)}H${r1(ax + 25)}" fill="none" stroke="${v('ink')}" stroke-width="4"/>` + (four ? T('Back', bx + bw / 2, ay + isb / 2 + 7 + qb * .74, qb, { a: 'middle', w: 700, bg: KEY }) : T('Back', ax + 36, ay + qb * .36, qb, { w: 700, bg: KEY })) + '</g>';
      o += part('menu', s);
    }
    // Sentinel R8 only: saves the last 45 seconds of signals. Its own key, apart from the others, always in the lower right corner of the panel; on a wide phone the fourth in the rail
    function saveKey() { const [x, y, w, h] = save || L.saveTape, ls = w > 70 && !st.big ? ['Save', 'signals'] : ['Save'], q = st.big ? Math.min(28, (w - 14) / tw('Save', 1)) : 19, is = h - 14 - ls.length * q * 1.02; o += part('save', `<rect data-body x="${x}" y="${y}" width="${w}" height="${h}" fill="${v('panel-low')}"/><g data-touch="Save signals" role="button" aria-label="Save signals">` + keyBox(x, y, w, h, v('line')) + icon('save', x + w / 2 - is / 2, y + 5, r1(is), v('ink-2')) + ls.map((t, i) => T(t, x + w / 2, y + 5 + is + q * .84 + i * q * 1.02, q, { a: 'middle', c: v('ink-2'), bg: KEY })).join('') + '</g>'); }

    // ====================================================== parked
    function start() { // the start key is a sign too, made of glass: lit edge and lit word. It lies where the thumb is and fills with light only while pressed
      const w = 348, h = 128, x = cx - w / 2, y = 634, c = v('on'); defs += `<linearGradient id="${id}st" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${v('start-top')}"/><stop offset="1" stop-color="${v('start-low')}"/></linearGradient>`;
      o += `<g data-touch="Start" role="button"><rect x="${x + 1.75}" y="${y + 1.75}" width="${w - 3.5}" height="${h - 3.5}" rx="4" fill="url(#${id}st)" stroke="${c}" stroke-width="3.5"/><rect x="${x + 7}" y="${y + 7}" width="${w - 14}" height="${h - 14}" rx="2" fill="none" stroke="${c}" stroke-width="1" stroke-opacity=".45"/>` + icon('start', x + 66, y + 34, 60, c) + T('Start', x + 144, y + 83, 54, { w: 700, c, bg: '#0d2a38' }) + '</g>';
      o += T('Bluetooth, Wi-Fi and GPS are on', cx, y - 34, 21, { a: 'middle', c: v('ink'), bg: PAN });
    }
  }

  /* The four tabs, on every page. The bar hangs from the thread; the notch in it is the open page. The Drive tab carries the live miniature:
   * a sign in amber when something is heard, a road when listening, grey when off. size 19 while driving */
  function tabBar({ W = 412, H = 915, y = 806, active = 0, state = 'off', size = 16 } = {}) {
    const w = W / 4, m = w * (active + .5), big = size > 17; let o = `<rect y="${y}" width="${W}" height="${H - y}" fill="${v('console')}"/><path d="M0 ${y}H${W}" stroke="${v('horizon')}" stroke-width="2"/><path d="M${m - 14} ${y - 1}h28l-14 12z" fill="${v('horizon')}"/>`;
    [['Drive', null], ['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']].forEach(([t, k], i) => { const c = w * (i + .5), on = i === active, lit = !i && !['off', 'calm'].includes(state), col = on ? v('ink') : v('ink-2'); o += `<g data-touch="${t}" role="tab" aria-selected="${on}"><rect x="${w * i + 2}" y="${y + 4}" width="${w - 4}" height="82" fill="transparent"/>` + (k ? icon(k, c - 17, y + 17, 34, col) : `<svg x="${c - (big ? 25 : 20)}" y="${y + (big ? 13 : 18)}" width="${big ? 50 : 40}" height="${big ? 40 : 32}" viewBox="0 0 40 32">${mini(state)}</svg>`) + T(t, c, y + (big ? 76 : 73), size, { a: 'middle', w: on || lit ? 700 : 400, c: lit ? v('alert') : col, bg: '#030506' }) + '</g>'; });
    return o;
  }

  /* A plate anywhere: the sign on the map, the floating window. foot = [x, y] puts it on a post with its point there.
   * tone 'alert' = amber, 'open' = dark glass with a line in col, dashed if weak */
  function plate({ x, y, w, h, foot, tone = 'alert', col = v('alert'), lw = 3, dash, inset = 5, post = 10, head = [13, 22] }) {
    const id = 'pl' + ++uid, X = x + w, Y = y + h, up = foot && foot[1] < y, out = i => { const [l, t, r, b] = [x + i, y + i, X - i, Y - i]; if (!foot || i > 3) return `M${r1(l)} ${r1(t)}H${r1(r)}V${r1(b)}H${r1(l)}Z`; const [fx, fy] = foot, p = post / 2 - i * .5, [hw, hh] = head; return `M${l} ${t}H${r}V${b}H${r1(fx + p)}V${r1(fy - hh)}H${r1(fx + hw - i)}L${r1(fx)} ${r1(fy - i)}L${r1(fx - hw + i)} ${r1(fy - hh)}H${r1(fx - p)}V${b}H${l}Z`; };
    if (tone === 'memory') return `<path d="${out(0)}" fill="#000" stroke="#000" stroke-opacity=".6" stroke-width="5" stroke-linejoin="round"/><path d="${out(0)}" fill="${v('ink')}"/><rect x="${x + lw}" y="${y + lw}" width="${w - 2 * lw}" height="${h - 2 * lw}" fill="${v('plate')}"/>`; // known from before: black plate, white frame, solid white post
    if (tone === 'open') return `<path d="${out(lw / 2)}" fill="${v('plate')}" stroke="${col}" stroke-width="${lw}" stroke-linejoin="round"${dash ? ` stroke-dasharray="${dash}"` : ''}/>`;
    return `<defs><linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${y}" y2="${Y}"><stop offset="0" stop-color="${v('alert-top')}"/><stop offset="1" stop-color="${v('alert-low')}"/></linearGradient></defs><path d="${out(0)}" fill="#000" stroke="#000" stroke-opacity=".6" stroke-width="5" stroke-linejoin="round"/><path d="${out(0)}" fill="url(#${id})" stroke="url(#${id})" stroke-width="1" stroke-linejoin="round"/>${inset ? `<path d="${out(inset)}" fill="none" stroke="${v('alert-frame')}" stroke-width="1.3" stroke-linejoin="round"/>` : ''}<path d="M${x + 1} ${y + .5}H${X - 1}" stroke="${v('alert-rim')}" stroke-width="1.3"/>`;
  }
  // "~450 ft": the same figures as on the sign, for any size
  function dist({ num, unit = 'ft', exact, x, y, cap, c = v('ink'), u = cap * .5, bg, a = 'start', s: sw = 17 }) {
    const n = FIG.num(num, { cap, s: sw, gap: 9 }), k = cap / 78, pre = exact ? 0 : cap * .5, w = pre + n.w + cap * .12 + tw(unit, u); let xx = a === 'end' ? x - w : x, s = '';
    if (!exact) { const m = y - cap * .5; s += `<path d="M${r1(xx + 2 * k)} ${r1(m + 6 * k)}C${r1(xx + 7 * k)} ${r1(m - 9 * k)} ${r1(xx + 14 * k)} ${r1(m - 4 * k)} ${r1(xx + 17 * k)} ${r1(m)}S${r1(xx + 27 * k)} ${r1(m + 9 * k)} ${r1(xx + 32 * k)} ${r1(m - 6 * k)}" fill="none" stroke="${c}" stroke-width="${r1(sw * .55 * k)}"/>`; xx += pre; }
    return { w, svg: s + `<g transform="translate(${r1(xx)} ${r1(y - cap)})" color="${c}">${n.svg}</g>` + T(unit, xx + n.w + cap * .12, y, u, { w: 700, c, bg }) };
  }

  // one sentence for TalkBack: what, where, how far, trend, what is not heard, second alert with its side, sound
  const say = st => { const a = st.alert, S = st.second, un = u => u === 'mi' ? 'miles' : 'feet', far = a && a.dist != null && (a.lo != null ? `${a.lo} to ${a.hi} ${un(a.unit)}` : `${a.exact ? '' : 'about '}${a.num} ${un(a.unit)}`); return [a ? [a.name2, a.name].filter(Boolean).join(' ') : st.area ? 'Police activity nearby. General area only' : st.deaf ? `${st.deaf.a}. ${st.deaf.b}` : st.idle ? 'Not listening' : 'Listening', a && [a.whereText, a.band && `${a.band}, ${a.freq} gigahertz`, far].filter(Boolean).join(', '), a?.note, a?.trend, st.muted && a && `This alert is muted, ${st.muted} minutes left`, st.quiet && !st.soundOff && 'Quiet below 15 miles an hour', a && st.deaf && `${st.deaf.a}. ${st.deaf.b}`, st.noGps && 'No GPS. Speed and direction are not known', (a || st.deaf) && st.area && 'Police activity nearby. General area only', S && `Also ${[S.name, S.whereText, S.text?.replace('~', 'about ')].filter(Boolean).join(', ')}`, S?.more && `${S.more} more`, st.soundOff && 'Sound is off', st.speed != null && `${st.speed} miles an hour`].filter(Boolean).join('. '); };

  /* The wake, a pure function of the time since the alert fired. On the first frame the whole sign is there, at its true place, in dark glass with
   * lit figures: it can be read at once. Then the light arrives along the thread and the sign is full in ONE step: the figures are never half and half.
   *   ride   0 to 120 ms   two lights run along the horizon to what the sign stands on. Behind you: along your own line. Unknown: a ring of light closes in from all sides
   *   full   at 120 ms     the plate, the disc: full of light at once, brighter than at rest (heat), settled at 400
   *   post   120 to 250    the light falls through the post, or down both legs, to the point
   *   edge   230 to 400    from the point it runs down the edge of the road to your car
   *   swell  400 to 3400   three slow swells of the horizon (or of a line around a sign that is not ahead)
   *   foot   strength of the light on the road during the swells, never below .6. The plate never gets darker */
  const wakeAt = ms => { if (ms >= 3400) return {}; const ease = t => { t = clamp(t); return t * t * (3 - 2 * t); };
    if (ms < 400) return { ride: ms < 120 ? .12 + .86 * ease(ms / 120) : 1, full: ms >= 120 ? 1 : 0, post: ease((ms - 115) / 135), edge: ease((ms - 230) / 170), heat: ms < 120 ? 0 : (1 - clamp((ms - 120) / 280)) ** 1.2 };
    const p = (ms - 400) / 1000, sw = Math.sin(Math.PI * p) ** 2; return { swell: sw, foot: 1 - .4 * (1 - sw) * Math.min(1, p * 4, (3 - p) * 4) }; };

  /* The live miniature, 40 x 32: Drive tab, log rows, notification, widget, floating window. mono = one colour. It tells where, never what.
   * It is the driving screen in small: the road, you, and the sign on ITS side of the road. No arrow head, so it is never read as "download".
   * off, calm: the horizon and a road that runs into it. right, left (exact): the road moves aside and the sign stands on its stake beside it. ahead (a sector): the plate over a filled stretch of road.
   * besideright, besideleft: one leg down to your own line. beside: the gate, two legs. behind: plate under your own line; behindright, behindleft: moved to that side, with the solid wedge.
   * with: a bar in front of you and the same bar behind you. sky, skyright, skyleft: an aircraft, over the horizon, wedge on the upper edge. unknown: closed ring around you. deaf: broken line.
   * A state that is not in the list is unknown, never ahead */
  const stateOf = a => !a ? 'calm' : a.where === 'with' ? 'with' : a.kind === 'aircraft' && a.where === 'ahead' ? 'sky' + (a.side > 0 ? 'right' : a.side < 0 ? 'left' : '') : a.where === 'ahead' ? (a.side > 0 ? 'right' : a.side < 0 ? 'left' : 'ahead') : a.where === 'beside' || a.where === 'behind' ? a.where + (a.side > 0 ? 'right' : a.side < 0 ? 'left' : '') : 'unknown';
  function mini(state, { mono = false } = {}) {
    const cc = 'currentColor', a = mono ? cc : v('alert'), l = mono ? cc : v('horizon'), n = mono ? cc : v('ink-2');
    const road = (c, top) => `<rect y="8.5" width="40" height="3" fill="${top}"/><path d="M20.400 11L38.500 31H31.500L20 13.500 8.500 31H1.500L19.600 11Z" fill="${c}"/><path d="M19.300 18.500h1.400l.4 3.500h-2.200ZM18.500 25h3l.8 6h-4.600Z" fill="${c}"/>`;
    const lane = `<path d="M12.400 11.500L24.500 31H18.500L12 14.500 5.500 31H-.5L11.600 11.500Z" fill="${l}"/>`, you = (x, y) => `<rect x="${x - 3}" y="${y - 3}" width="6" height="6" fill="${l}"/>`, own = (x, y = 5.5) => you(x, y) + `<path d="M0 ${y - 1.5}H${x - 6}v3H0ZM${x + 6} ${y - 1.5}H40v3H${x + 6}Z" fill="${l}"/>`, flip = (q, s) => q > 0 ? s : `<g transform="matrix(-1 0 0 1 40 0)">${s}</g>`;
    const aside = q => flip(q, `<rect y="9.500" width="17" height="2.800" fill="${l}"/>` + lane + `<path d="M20 0h20v13H33.400L31 30L28.600 13H20Z" fill="${a}"/>`), leg = q => flip(q, you(9, 24.5) + `<path d="M0 23h3v3H0ZM15 23h6v3H15Z" fill="${l}"/><path d="M16 1h24v11H34v6h3.500v13h-11V18H30v-6H16Z" fill="${a}"/>`), rear = q => flip(q, own(13) + `<path d="M16 11.500h18v12H16ZM40 31V20.500L29.500 31Z" fill="${a}"/>`), up = q => `<rect y="27" width="40" height="3" fill="${l}"/>` + (q ? flip(q, `<path d="M9 9.500h21v13H9ZM40 1V12.500L28.500 1Z" fill="${a}"/>`) : `<path d="M9 10h22v12.500H9ZM13 7.500L20 0L27 7.500Z" fill="${a}"/>`);
    const S = { off: () => road(n, n), calm: () => road(mono ? cc : v('light'), l), right: () => aside(1), left: () => aside(-1), ahead: () => `<rect y="12" width="40" height="2.800" fill="${l}"/><path d="M20.400 14.500L33 31H27.500L20 17.500 12.500 31H7L19.600 14.500Z" fill="${l}"/><path d="M8 0h24v9.500H8ZM15.300 20.500h9.400l3.800 7h-17Z" fill="${a}"/>`,
      beside: () => `<path d="M4 1h32v10H33v7h3v13h-9V18h3v-7H10v7h3v13H4V18h3v-7H4Z" fill="${a}"/>` + you(20, 24.5), besideright: () => leg(1), besideleft: () => leg(-1), behind: () => own(20) + `<path d="M8 13h24v15H8Z" fill="${a}"/>`, behindright: () => rear(1), behindleft: () => rear(-1),
      with: () => `<path d="M7 1H33V10H28V6.500H12V10H7ZM7 31H33V22H28V25.500H12V22H7Z" fill="${a}"/>` + you(20, 16), sky: () => up(0), skyright: () => up(1), skyleft: () => up(-1), unknown: () => `<circle cx="20" cy="16" r="12.500" fill="none" stroke="${a}" stroke-width="6"/>` + you(20, 16), deaf: () => `<path d="M0 12h9v6H0ZM15.500 12h9v6h-9ZM31 12h9v6h-9Z" fill="${mono ? cc : v('lost')}"/>` };
    return (S[state] ?? S.unknown)();
  }
  /* The icon, 108 x 108, artwork for an adaptive icon (shown part 72, safe circle 66): one moment of the driving screen, the same to both sides.
   * Sky, two ridges, the bright line, the road that runs into it, one amber sign over the road and its light on the two edges. No letter, no arrow, no side.
   * The sign carries the mark of the app, the road, the same one as in the status bar, where the line lies over it. In Sentinel R8 it carries LAB. mono = themed icon, one colour, no fields */
  const LAB_ = 'M45.200 35H48.200V43.800H51.900V46.500H45.200ZM52.900 46.500L56.700 35H60.100L63.900 46.500H60.900L60.200 44.100H56.600L55.900 46.500ZM57.300 41.600H59.500L58.400 37.900ZM65.500 35H69.700A3.100 3.100 0 0 1 71.600 40.400A3.300 3.300 0 0 1 70 46.500H65.500ZM68.200 37.300V39.600H69.300A1.150 1.150 0 0 0 69.300 37.300ZM68.200 41.800V44.200H69.600A1.200 1.200 0 0 0 69.600 41.800Z';
  const ROAD_ = 'M7.700 8.700H10.100L6.200 22.500H.8ZM16.300 8.700H13.900L17.800 22.500H23.200ZM11.300 8.700h1.400l.3 2.500h-2ZM10.900 13.300h2.200l.4 3.200h-3ZM10.300 18.600h3.400l.5 3.900h-4.400Z', MARK_ = 'M0 4H24V6.900H0Z' + ROAD_;
  const SIGN_ = 'M33.500 26H74.500V52.500H33.500Z', onSign = (lab, c) => lab ? `<path d="${LAB_}" transform="translate(-14.150 -7.600) scale(1.150)" fill="${c}" fill-rule="evenodd"/>` : `<path d="${ROAD_}" transform="translate(37.700 18.050) scale(1.360)" fill="${c}"/>`;
  function icon108({ lab = false, mono = false } = {}) {
    const i = 'ic' + ++uid;
    if (mono) return `<defs><mask id="${i}m" maskUnits="userSpaceOnUse" x="0" y="0" width="108" height="108"><rect width="108" height="108" fill="#fff"/>${onSign(lab, '#000')}</mask></defs><g fill="currentColor"><path d="${SIGN_}" mask="url(#${i}m)"/><rect y="57.500" width="108" height="4"/><path d="M52 61L23.500 100H33L54 64.500 75 100H84.500L56 61Z"/><path d="M53 72h2l.9 6h-3.800ZM51.400 83h5.200l1.600 9h-8.400Z"/></g>`;
    const g = (n, a, stops) => `<linearGradient id="${i}${n}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${a[0]}" y2="${a[1]}">${stops.map(([o, c]) => `<stop offset="${o}" stop-color="${c}"/>`).join('')}</linearGradient>`;
    return `<defs>${g('a', [14, 60], [[0, '#052437'], [.5, '#0d4f6c'], [1, '#3d9cbe']])}${g('b', [60, 100], [[0, '#87592c'], [1, '#33200f']])}${g('c', [26, 53], [[0, '#ffc452'], [1, '#fba81f']])}${g('d', [62, 78], [[0, '#f3f8fa'], [.45, '#f3f8fa'], [1, '#ffb52e']])}<radialGradient id="${i}g" gradientUnits="userSpaceOnUse" cx="54" cy="60" r="40"><stop offset="0" stop-color="#cdf3ff" stop-opacity=".9"/><stop offset=".45" stop-color="#8fdcf2" stop-opacity=".3"/><stop offset="1" stop-color="#8fdcf2" stop-opacity="0"/></radialGradient></defs>`
      + `<rect width="108" height="60" fill="url(#${i}a)"/><rect width="108" height="60" fill="url(#${i}g)"/><path d="M0 45L12 42L22 46L31 43L43 49.500L54 51.500L65 49.500L76 45L87 48L98 42L108 46V60H0Z" fill="#1c6886"/><path d="M0 53L18 50.500L32 54.500L54 58.500L74 55L90 55.500L108 51V60H0Z" fill="#0b3f56"/><rect y="60" width="108" height="48" fill="url(#${i}b)"/>`
      + `<path d="M54 59L11 108H97Z" fill="#0a1014"/><path d="M54 59L9 108H19ZM54 59L99 108H89Z" fill="url(#${i}d)"/><path d="M53.300 69h1.400l.8 6h-3ZM52.200 79.500h3.600l1.500 10.500h-6.600Z" fill="#9fb0b9"/><rect y="58.400" width="108" height="3.200" fill="#e4f6fc"/>`
      + `<path d="${SIGN_}" fill="#04141c" stroke="#04141c" stroke-width="3.400" stroke-linejoin="round"/><path d="${SIGN_}" fill="url(#${i}c)"/><path d="M35.700 28.200H72.300V50.300H35.700Z" fill="none" stroke="#c47a0a" stroke-width=".9"/>${onSign(lab, '#04100a')}`;
  }
  // 24 px, one colour, for the status bar and the notification: the horizon and the road that runs into it. It claims no side and no alert
  const glyph24 = () => `<path d="${MARK_}" fill="currentColor"/>`;
  const bell = (x, y, size, c) => svg(BELL(), x, y, size, c);
  return { draw, place, mini, stateOf, icon108, bell, glyph24, tabBar, plate, dist, icon, T, tw, two, grow, say, wakeAt, LAYOUT };
})();
