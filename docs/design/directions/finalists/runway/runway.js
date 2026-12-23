/* RUNWAY: the drawing engine. Every page draws with this file, so drive, wake, proof and rest stay one picture.
 *
 *   RW.scene(view)        projection: { vx, hy, C, half }.  x = vx + side * half / d,  y = hy + C / d.  Feet to d: a straight line on a log scale, 50 ft to 1 mile, see scene.d
 *   RW.num / RW.paint     own numerals: standing (distance) and lying on the road (speed)
 *   RW.rest               one lamp at rest (near = large and soft, far = small and sharp) or out (open ring)
 *   RW.ring               24 places for lamps around you (34 to 40 sideways), each with its own bearing. Every answer lights the lamps that point to the source
 *   RW.lamps              a list of those lamps, awake: white-hot, amber around it, its light on the wet road
 *   RW.sign               exact spot
 *   RW.mark               the H: two rows of three lamps in strong perspective and a bar of light across the road
 *   RW.glyph              pictograms of the kit, plus the plain bell
 *
 * Colours are never written here: only var(--rw-*), see runway.css. Android: Path + static gradient, no blur, no shader.
 */
window.RW = (() => {
  let uid = 0;
  const f1 = n => Math.round(n * 10) / 10, f2 = n => Math.round(n * 1000) / 1000, rad = a => a * Math.PI / 180;
  const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), lerp = (a, b, k) => a + (b - a) * k;
  /* DISTANCE. One log scale for sign, bar and second alert: every doubling moves the spot by the same factor. It stops at 50 ft (right before the speed) and at 1 mile (just under the horizon).
   * step() = the picture moves in fixed steps, half a doubling each (50, 70, 100, 140, 200, 280, 400 ft ...), as a cut. The number is always exact */
  const NEAR = 50, FAR = 5280, SPAN = Math.log(FAR / NEAR), step = ft => clamp(NEAR * 2 ** (Math.round(2 * Math.log2(clamp(ft, NEAR, FAR) / NEAR)) / 2), NEAR, FAR), far01 = ft => Math.log(clamp(ft, NEAR, FAR) / NEAR) / SPAN;
  const scene = v => ({ ...v, d(ft) { return this.d0 * (this.d1 / this.d0) ** far01(ft); }, x(L, d) { return this.vx + L * this.half / d; }, y(d) { return this.hy + this.C / d; }, at(y) { return this.C / (y - this.hy); } });
  const glyph = (k, m = 'solid') => { const g = window.HK; if (!g) return ''; if (k === 'bell') return `<g transform="translate(5.6 0)">${g.glyph('muteone').replace(/M30\.97[^"]*/, '')}</g>`; return g.glyph(k === 'belloff' ? 'muteone' : k, m); };

  /* ---------- measured words ---------- */
  const cx = document.createElement('canvas').getContext('2d');
  const tw = (t, s, w = 700) => { cx.font = `${w} ${s}px Overpass, sans-serif`; return cx.measureText(t).width; };

  /* ---------- numerals: 100 high, one stroke, flat terminals ---------- */
  const arc = (x, y, rx, ry, a0, a1, n = 26) => Array.from({ length: n + 1 }, (_, i) => { const a = rad(a0 + (a1 - a0) * i / n); return [x + rx * Math.cos(a), y + ry * Math.sin(a)]; });
  const area = p => p.reduce((s, [x, y], i) => { const [q, r] = p[(i + 1) % p.length]; return s + x * r - q * y; }, 0);
  const cw = p => area(p) < 0 ? [...p].reverse() : p;
  const side = (p, a, closed) => p.map((q, i) => {
    const b = p[i - 1] ?? (closed ? p[p.length - 2] : null), c = p[i + 1] ?? (closed ? p[1] : null);
    const n = (u, v) => { const l = Math.hypot(v[0] - u[0], v[1] - u[1]) || 1; return [-(v[1] - u[1]) / l, (v[0] - u[0]) / l]; };
    const n1 = b && n(b, q), n2 = c && n(q, c), m = n1 && n2 ? [n1[0] + n2[0], n1[1] + n2[1]] : (n1 || n2), l2 = m[0] ** 2 + m[1] ** 2, k = n1 && n2 ? 2 * a / l2 : a;
    return [q[0] + m[0] * k, q[1] + m[1] * k]; });
  const stroke = (p, s) => [cw([...side(p, s / 2), ...side(p, -s / 2).reverse()])];
  const loop = (p, s) => { const o = side(p, s / 2, 1), i = side(p, -s / 2, 1), [big, sm] = Math.abs(area(o)) > Math.abs(area(i)) ? [o, i] : [i, o]; return [cw(big), cw(sm).reverse()]; };
  const clip = (polys, keep, y) => polys.map(p => { const out = []; p.forEach((a, i) => { const b = p[(i + 1) % p.length], ia = keep * (y - a[1]) >= 0, ib = keep * (y - b[1]) >= 0; if (ia) out.push(a); if (ia !== ib) { const t = (y - a[1]) / (b[1] - a[1]); out.push([a[0] + t * (b[0] - a[0]), y]); } }); return out; });
  const flip = (polys, w) => polys.map(p => p.map(([x, y]) => [w - x, 100 - y]));
  const GL = {
    0: (w, s, a) => { const rx = w / 2 - a, ry = rx * 1.2; return loop([...arc(w / 2, a + ry, rx, ry, 180, 360), ...arc(w / 2, 100 - a - ry, rx, ry, 0, 180), [a, a + ry]], s); },
    1: (w, s, a) => { const x = w * .66, l = x - a, r = x + a, f = w * .1; return [cw([[l + a * .55, 0], [r, 0], [r, 100], [l, 100], [l, s * 1.42], [f, s * 1.42 + (l - f) * .46], [f, s * .42 + (l - f) * .46]])]; }, // one outline
    2: (w, s, a) => { const rx = w / 2 - a, ry = rx * 1.08, x = w / 2, y = a + ry, ex = a * 1.75, ey = 100 - a; let e = 0, m = 9;
      for (let t = 0; t < 80; t++) { const X = x + rx * Math.cos(rad(t)), Y = y + ry * Math.sin(rad(t)), q = Math.abs(Math.atan2(ry * Math.cos(rad(t)), -rx * Math.sin(rad(t))) - Math.atan2(ey - Y, ex - X)); if (q < m) { m = q; e = t; } }
      return clip(stroke([...arc(x, y, rx, ry, 196, 360 + e, 34), [ex, ey], [w, ey]], s), 1, 100); },
    3: (w, s, a) => { const m = 48, r1 = (m - a) / 2, r2 = (100 - a - m) / 2, c = w / 2 - .5;
      return [...stroke([[c - 6, m], ...arc(c, a + r1, w / 2 - a - 2.5, r1, 90, -158, 44)], s), ...stroke([[c - 6, m], ...arc(c, m + r2, w / 2 - a + .5, r2, -90, 158, 44)], s)]; },
    4: (w, s, a) => { const x = w * .77, y = 75; return [cw([[x - a, 0], [x + a, 0], [x + a, 100], [x - a, 100]]), ...clip(stroke([[x + 1, -9], [a * 1.62, y], [w + 1, y]], s * .96), -1, 0)]; },
    5: (w, s, a) => { const c = w / 2 - .5, t = 38 + a * .15, r = (100 - a - t) / 2, rx = w / 2 - a + .5, y = t + r, x0 = a * .6, x1 = x0 + s * .96, q = Math.max(-.97, Math.min(-.05, (x1 - c) / (rx - a))), th = 360 - Math.acos(q) * 180 / Math.PI, yb = y + (r - a) * Math.sin(rad(th));
      return [cw([[x0, 0], [w - 3, 0], [w - 3, s], [x0, s]]), cw([[x0, 0], [x1, 0], [x1, yb], [x0 - 1.5, yb]]), ...stroke(arc(c, y, rx, r, th, 516, 40), s)]; },
    6: (w, s, a) => { const t = 37 + a * .2, ry = (100 - a - t) / 2, y = 100 - a - ry, rx = w / 2 - a; return [...loop(arc(w / 2, y, rx, ry, 180, 540, 48), s), ...stroke([[a, y], ...arc(w * .56, 46, w * .56 - a, 46 - a, 180, 306, 34)], s)]; },
    7: (w, s, a) => clip(stroke([[0, a], [w - a * 1.28, a], [w * .33, 106]], s), 1, 100),
    8: (w, s0) => { const s = s0 * .92, a = s / 2, m = 47.6, r1 = (m - a) / 2, r2 = (100 - a - m) / 2, X = w / 2, R1 = X - a - 1, R2 = X - a, u = 8; // a filled waist: no crease
      const e = (r, ry, dy) => (r + a) * Math.sqrt(1 - (dy / (ry + a)) ** 2), x1 = e(R1, r1, m - u - (a + r1)), x2 = e(R2, r2, m + r2 - (m + u));
      const wx = Array.from({ length: 11 }, (_, i) => { const t = i / 10; return [(x1 + (x2 - x1) * t) * (1 - .1 * (1 - (2 * t - 1) ** 2)), m - u + 2 * u * t]; });
      return [...loop(arc(X, a + r1, R1, r1, 0, 360, 44), s), ...loop(arc(X, m + r2, R2, r2, 0, 360, 44), s), ...[1, -1].map(k => cw([...wx.map(([q, y]) => [X + k * q, y]), [X + k * a * .9, m + a * .6], [X + k * a * .9, m - a * .6]]))]; },
    9: (w, s, a) => flip(GL[6](w, s, a), w),
    '.': (w, s) => [cw([[0, 100 - s * 1.05], [s * 1.05, 100 - s * 1.05], [s * 1.05, 100], [0, 100]])],
    '–': (w, s) => [cw([[0, 50 - s * .42], [w, 50 - s * .42], [w, 50 + s * .42], [0, 50 + s * .42]])],
    '~': (w, s) => { const h = s * .3, c = Array.from({ length: 31 }, (_, i) => { const u = i / 30; return [w * u, 52 - 9 * Math.sin(u * 2 * Math.PI)]; }); return [cw([...c.map(([x, y]) => [x, y - h]), ...c.reverse().map(([x, y]) => [x, y + h])])]; }
  };
  const ADV = { '~': .56, 4: 1.05, 1: .84, '–': .5 }, own = t => /^[\d.~–]+$/.test(t);
  const layout = (t, { s = 20, w = 66, gap = 11, tab = false } = {}) => { let x = 0; const out = [];
    for (const c of t) { const gw = c === '.' ? s * 1.05 : w * (tab && /\d/.test(c) ? 1 : ADV[c] ?? 1); GL[c](gw, s, s / 2).forEach(p => out.push(p.map(([a, b]) => [a + x, b]))); x += gw + gap; } return { polys: out, width: x - gap }; };
  const d = (polys, m = p => p) => polys.map(p => 'M' + p.map(q => m(q).map(f1).join(' ')).join('L') + 'Z').join('');
  /* a number and its unit as one group, centred on x, fitted into max. Words (NEAR, Laser, MRCD) fall back to Overpass 900 at the same height */
  const num = (t, { x = 0, y = 0, h = 104, s = 20, max = 360, unit = '', unitS = 34, min = 66, anchor = 'middle' } = {}) => {
    const g = 9, uw = unit ? tw(unit, unitS, 700) + g : 0;
    if (!own(t)) { let z = h / .705; const w1 = tw(t, z, 900); if (w1 + uw > max) z *= (max - uw) / w1; const w = tw(t, z, 900), x0 = anchor === 'middle' ? x - (w + uw) / 2 : x; return { word: 1, z, h: z * .705, x0, x1: x0 + w, end: x0 + w + uw }; }
    const long = t.replace(/[~.]/g, '').length > 4, l = layout(t, { s: long ? s * .84 : s, w: long ? 51 : 66, gap: long ? 8 : 11 }), k = Math.min(h / 100, (max - uw) / l.width), W = l.width * k, x0 = anchor === 'middle' ? x - (W + uw) / 2 : x;
    if (k * 100 < min) console.warn('RUNWAY number below its floor', t, f1(k * 100));
    return { h: k * 100, x0, x1: x0 + W, end: x0 + W + uw, path: d(l.polys, ([a, b]) => [x0 + a * k, y - k * (100 - b)]), mirror: d(l.polys, ([a, b]) => [x0 + a * k, (100 - b) * k * .55]) }; };
  /* lying on the road: a trapezoid of a third of the true convergence, so the stems lean less than 5 degrees and stay readable */
  const paint = (t, { x, base, h, taper = .9, wide = 1 }) => { const n = t.length, l = layout(t, { s: n > 2 ? 16.5 : 18, w: n > 2 ? 55 : 66, gap: n > 2 ? 8 : 9, tab: n > 1 }), k = h / 100 * wide;
    return { path: d(l.polys, ([a, b]) => [x + (a - l.width / 2) * k * lerp(taper, 1, b / 100), base - h * (1 - b / 100)]), w: l.width * k }; };

  /* ---------- light ---------- */
  const st = (c, list) => list.map(([o, a, k]) => `<stop offset="${o}" style="stop-color:var(--rw-${k || c});stop-opacity:${a}"/>`).join('');
  const R = (id, c, list, x = '') => `<radialGradient id="${id}" ${x}>${st(c, list)}</radialGradient>`, V = (id, c, list) => `<linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1">${st(c, list)}</linearGradient>`, H = (id, c, list) => `<linearGradient id="${id}">${st(c, list)}</linearGradient>`;
  const UP = 'cx=".5" cy="1" r=".5" gradientTransform="translate(0 -1) scale(1 2)"', DN = 'cx=".5" cy="0" r=".5" gradientTransform="scale(1 2)"', DROP = 'fx=".5" fy=".1"'; // a drop: bright near its top, fading all the way down
  const fall = k => [[0, .85 * k], [.1, .6 * k], [.2, .37 * k], [.34, .19 * k], [.52, .08 * k], [.75, .02 * k], [1, 0]].map(([o, a]) => [o, f2(a)]);
  const slow = k => [[0, 1 * k], [.18, .74 * k], [.36, .46 * k], [.56, .23 * k], [.78, .07 * k], [1, 0]].map(([o, a]) => [o, f2(a)]);
  const dusk = k => [[0, 1 * k], [.12, .8 * k], [.26, .52 * k], [.42, .28 * k], [.6, .12 * k], [.8, .035 * k], [1, 0]].map(([o, a]) => [o, f2(a)]);
  const defs = id => `<defs>
    ${R(id + 'h', 'lamp-halo', fall(.55))}${R(id + 's', 'lamp-streak', [[0, .66], [.14, .46], [.32, .26], [.55, .12], [.78, .035], [1, 0]], DROP)}
    ${R(id + 'o', 'open-in', [[0, 1, 'lamp-soft'], [.5, .9, 'open-in'], [1, 1]], 'cx=".42" cy=".2" r=".62"')}${R(id + 'n', 'lamp-core', [[0, .95], [.22, .9], [.42, .72, 'lamp'], [.6, .42, 'lamp-soft'], [.8, .14, 'lamp-soft'], [1, 0, 'lamp-soft']])}${R(id + 'H', 'amber-deep', fall(.95))}${R(id + 'S', 'wake', fall(.85), DROP)}
    ${R(id + 'A', 'wake', [[0, 1, 'hot'], [.17, 1, 'hot'], [.36, 1, 'amber-hi'], [.56, 1], [.67, .94], [.76, .52, 'amber-deep'], [.88, .17, 'amber-deep'], [1, 0, 'amber-deep']])}${R(id + 'C', 'open', [[0, 1, 'open-line'], [.45, 1], [.86, 1], [1, .5]])}${R(id + 'W', 'mark', [[0, 1], [.5, 1], [.8, 1, 'lamp'], [1, .9, 'lamp-soft']])}${R(id + 'J', 'globe', [[0, 1], [.62, .96], [.84, .8], [1, .35]])}${R(id + 'M', 'fog', [[0, .5], [.3, .44], [.55, .28], [.78, .1], [1, 0]])}
    ${R(id + 'g', 'sky', dusk(.8), UP)}${R(id + 'e', 'sky-hi', slow(.5), UP)}${R(id + 'f', 'sky', dusk(.42), DN)}
    ${R(id + 'G', 'dawn', slow(.5), UP)}${R(id + 'E', 'dawn-hi', slow(.36), UP)}${R(id + 'F', 'dawn', slow(.34), DN)}
    ${R(id + 'U', 'dawn-hi', slow(.6), UP)}${R(id + 'u', 'sky-hi', slow(.5), UP)}
    ${H(id + 'l', 'hair', [[0, .1], [.5, .95], [1, .1]])}${H(id + 'L', 'amber-hi', [[0, .1], [.5, .95], [1, .1]])}
    ${V(id + 'p', 'paint', [[0, 1, 'paint-far'], [1, 1]])}${V(id + 'm', 'number', [[0, .3], [.55, .07], [1, 0]])}
    ${V(id + 'c', 'dash', [[0, 1, 'dash-top'], [.5, 1], [1, 1]])}${V(id + 'q', 'wake', [[0, 1, 'plate-hi'], [1, 1]])}
    ${V(id + 'v', 'fog', [[0, .03], [.1, .06], [.2, .12], [.32, .2], [.44, .24], [.7, .24], [.86, .19], [1, .12]])}
    
  </defs>`;
  const half = (x, y, rx, ry, up) => `M${f1(x - rx)} ${f1(y)}v${f1(up ? -ry : ry)}h${f1(2 * rx)}v${f1(up ? ry : -ry)}z`;
  const drop = (x, y, rx, len, f, a = '') => `<ellipse cx="${f1(x)}" cy="${f1(y + len * .4)}" rx="${f1(rx)}" ry="${f1(len * .5)}" fill="${f}" ${a}/>`; // its brightest point lies on the lamp
  const circ = (x, y, r, f, a = '') => `<circle cx="${f1(x)}" cy="${f1(y)}" r="${f1(r)}" fill="${f}" ${a}/>`;

  /* AT REST. The eye looks far ahead: far lamps are sharp points, near ones melt into large quiet discs. So the row gets dimmer toward the driver and the speed stays the brightest thing.
   * floor = where words begin: the reflection ends there. haze < 1 = drier air and a harder lens: the icon. off = out: a dark glass with its rim. glass = out, but ready (parked): the same glass with a sheen of the last light */
  const rest = (v, id, L, dd, { dim = 1, off = 0, glass = 0, floor = 1e4, haze = 1, fog = 0 } = {}) => {
    const x = v.x(L, dd), y = v.y(dd), r = v.R / dd;
    if (fog) { const k = Math.max(r * .5, 2.1); return `<g opacity="${f2(dim * lerp(1, .34, clamp((dd - 1) / 9)))}">${circ(x, y, k * 2 + 15, `url(#${id}M)`, `opacity="${f2(dd ** -.6)}"`)}${circ(x, y, k, `url(#${id}J)`)}</g>`; } // mist: every lamp a pale globe with the same soft halo, no blue, no light on the road. The mist swallows the far ones, so the road does not point ahead
    if (off || glass) { const k = Math.max(r * .56, 1.5); return `<g opacity="${f2(dim)}">${glass ? circ(x, y, k * 2.4, `url(#${id}h)`, 'opacity=".34"') : ''}<ellipse cx="${f1(x)}" cy="${f1(y)}" rx="${f1(k)}" ry="${f1(k * .8)}" style="fill:${glass ? `url(#${id}o)` : 'var(--rw-open-in)'};stroke:var(--rw-off);stroke-width:${f1(clamp(r * .1, 1, 2.8))}"/></g>`; }
    const soft = clamp((2.6 - dd) / 1.35), thin = clamp((9.5 - dd) / 6), z = r * lerp(.68, 1.08, soft), len = Math.min(r * lerp(7, 8.6, soft), (floor - y) / .9); // one disc: the softer, the larger and the fainter. Below it the long reflection on the wet road
    return `<g opacity="${f2(dim)}">${circ(x, y, r * 2.6, `url(#${id}h)`, `opacity="${f2(haze * lerp(.92, .74, soft))}"`)}${len > r ? drop(x, y, r * 1.02, len, `url(#${id}s)`, `opacity="${f2(haze * lerp(.35, .86, thin))}"`) : ''}${haze < 1 ? circ(x, y, z * .54, `url(#${id}W)`) : circ(x, y, z, `url(#${id}n)`, `opacity="${f2(lerp(1, .74, soft))}"`)}</g>`; };
  /* AWAKE. In focus: a white-hot lens with a clear edge, its glow, and its light on the wet road. list = [{ x, y, r, p, heat }]
   * p = how far awake 0..1, heat = the flash when the light arrives, swell = the glow only, len = how far its light runs down the road.
   * tone  solid = live | quiet = this alert is muted (dull, no glow) | cool = possible, passed or second (small, spaced, no glow).
   * All glows first, then the light on the road, then the lenses: no lamp veils its neighbour */
  const FLAT = .82;
  const lamps = (id, list, { tone = 'solid', swell = 0, len = 5, glow = 1 } = {}) => { const el = (q, k, f, o = 1, dy = 0) => `<ellipse cx="${f1(q.x)}" cy="${f1(q.y + dy)}" rx="${f1(q.r * k)}" ry="${f1(q.r * k * FLAT)}" ${f.startsWith('url') ? `fill="${f}"` : `style="fill:${f}"`}${o < 1 ? ` opacity="${f2(clamp(o))}"` : ''}/>`;
    if (tone === 'cool') return list.map(q => el(q, .74, `url(#${id}C)`)).join('');
    if (tone === 'quiet') return list.map(q => el(q, .9, 'var(--rw-quiet)')).join('');
    const P = q => q.p ?? 1, Z = q => 1 + (q.heat || 0) * .16;
    return list.map(q => circ(q.x, q.y, q.r * 3.7 * (1 + .14 * swell + .2 * (q.heat || 0)), `url(#${id}H)`, `opacity="${f2(clamp(glow * lerp(.2, .6, P(q)) + .32 * swell + .4 * (q.heat || 0)))}"`)).join('')
      + list.map(q => drop(q.x, q.y + q.r * .3, q.r * 1.1, q.r * len, `url(#${id}S)`, `opacity="${f2(clamp(lerp(.24, .8, P(q)) + .2 * swell))}"`)).join('')
      + list.map(q => (P(q) < 1 ? el(q, Z(q), 'var(--rw-wake)', lerp(.55, 1, P(q))) : '') + el(q, 1.5 * Z(q), `url(#${id}A)`, P(q)) + (q.heat ? el(q, Z(q) * .98, 'var(--rw-hot)', q.heat * .9) : '')).join(''); };

  /* ---------- the ring ----------
   * One closed row of lamps lies on the road around you: a bar ahead, your two edges, a bar behind you, joined by true arcs with equal gaps. It sleeps and is not drawn.
   * Every lamp knows its bearing: 0 ahead, 45 upper corner, 90 beside, 135 lower corner, 180 behind. An answer lights only the lamps within its own doubt, so no answer can claim more than the app knows.
   * y0, y1 = level of the two bars; wt, wb = half their width; c0, c1 = radius of the arcs; r0, r1 = lamp radius ahead and behind; mid = level with you */
  const ring = ({ vx, y0, y1, wt, wb, c0, c1, r0, r1, mid, pitch = 2.3 }) => {
    const V = [[0, y0], [wt, y0], [wb, y1], [0, y1]], P = [[0, y0]], mark = [0], len = (a, b) => Math.hypot(b[0] - a[0], b[1] - a[1]), go = q => { const a = P[P.length - 1], n = Math.max(1, Math.ceil(len(a, q))); for (let i = 1; i <= n; i++) P.push([lerp(a[0], q[0], i / n), lerp(a[1], q[1], i / n)]); };
    [1, 2].forEach((i, n) => { const [A, B, C] = [V[i - 1], V[i], V[i + 1]], u = [(A[0] - B[0]) / len(A, B), (A[1] - B[1]) / len(A, B)], w = [(C[0] - B[0]) / len(C, B), (C[1] - B[1]) / len(C, B)], half = Math.acos(clamp(u[0] * w[0] + u[1] * w[1], -1, 1)) / 2, R = Math.min(n ? c1 : c0, Math.tan(half) * Math.min(len(A, B), len(B, C)) * .5), cut = R / Math.tan(half), bis = [u[0] + w[0], u[1] + w[1]], bl = Math.hypot(...bis), O = [B[0] + bis[0] / bl * R / Math.sin(half), B[1] + bis[1] / bl * R / Math.sin(half)];
      const s = [B[0] + u[0] * cut, B[1] + u[1] * cut], e = [B[0] + w[0] * cut, B[1] + w[1] * cut], a0 = Math.atan2(s[1] - O[1], s[0] - O[0]); let a1 = Math.atan2(e[1] - O[1], e[0] - O[0]); if (a1 < a0) a1 += 2 * Math.PI; go(s); const m = P.length; for (let k = 1; k <= 24; k++) go([O[0] + R * Math.cos(lerp(a0, a1, k / 24)), O[1] + R * Math.sin(lerp(a0, a1, k / 24))]); mark.push((m + P.length) >> 1); });
    go(V[3]); const rad1 = y => lerp(r0, r1, clamp((y - y0) / (y1 - y0))), U = [0]; for (let i = 1; i < P.length; i++) U[i] = U[i - 1] + len(P[i - 1], P[i]) / (rad1((P[i][1] + P[i - 1][1]) / 2) * pitch);
    let k2 = mark[1]; while (k2 < mark[2] && P[k2][1] < mid) k2++; const K = [[0, 0], [mark[1], 45], [k2, 90], [mark[2], 135], [P.length - 1, 180]], ang = j => { let i = 1; while (i < 4 && j > K[i][0]) i++; return lerp(K[i - 1][1], K[i][1], clamp((j - K[i - 1][0]) / (K[i][0] - K[i - 1][0] || 1))); };
    const T = U[U.length - 1], n = Math.round(T), out = []; let j = 0; for (let i = 0; i <= n; i++) { const u = T * i / n; while (j < U.length - 1 && U[j] < u) j++; const [x, y] = P[j], b = ang(j), r = rad1(y); out.push({ x: vx + x, y, r, b }); if (i && i < n) out.push({ x: vx - x, y, r, b: -b }); } return out; };
  /* a straight bar of lamps across the road. b0 = 0 ahead, 180 behind */
  const bar = (vx, y, w, r, { pitch = 2.3, b0 = 0, one = 0 } = {}) => { const n = Math.max(2, Math.round(w / (r * pitch))); return Array.from({ length: 2 * n + 1 }, (_, i) => i - n).filter(i => !one || i * one >= 0).map(i => ({ x: vx + w * i / n, y, r, b: b0 ? (180 - Math.abs(i) / n * 45) * (i < 0 ? -1 : 1) : i / n * 45, o: b0 ? Math.abs(i) / n : 1 - Math.abs(i) / n })); };

  /* ---------- the sign: an exact spot ----------
   * bx, by = its board (top left), fx, fy = its foot on the ground. The post always runs from the board to the foot.
   * tone solid | quiet (muted) | open (second, or possible).
   * lit 0..1: the plate fills with light when the wake arrives. 0 = an open board with a bright rim: its first frame, and always at night */
  const sign = (kind, bx, by, size, { fx = null, fy = null, tone = 'solid', heat = 0, lit = 1, id = '', swell = 0 } = {}) => {
    const open = tone === 'open', c = open ? 'var(--rw-open-line)' : tone === 'quiet' ? 'var(--rw-quiet)' : 'var(--rw-wake)', r = size * .15, o = [];
    if (fx != null) { const w = clamp(size * .068, 5, 8), px = clamp(fx, bx + r + w / 2, bx + size - r - w / 2);
      if (tone === 'solid' && id) o.push(circ(fx, fy, size * .62 * (1 + .2 * swell), `url(#${id}H)`, `opacity="${f2((.55 + .45 * swell) * lit)}"`));
      o.push(`<path d="M${f1(px - w / 2)} ${f1(by + size - 2)}h${f1(w)}L${f1(fx + w / 2)} ${f1(fy)}h${f1(-w)}z" style="fill:${c}"/>`); }
    const box = (i, f, x = '') => `<rect x="${f1(bx + i)}" y="${f1(by + i)}" width="${f1(size - 2 * i)}" height="${f1(size - 2 * i)}" rx="${f1(r - i * .6)}" style="${f}" ${x}/>`;
    const g = (cl, x = '') => { const k = size * (size < 60 ? .8 : .76) / 48; return `<g transform="translate(${f1(bx + size / 2 - 24 * k)} ${f1(by + size / 2 - 24 * k)}) scale(${f2(k)})" style="color:${cl}" ${x}>${glyph(kind, open ? (size < 60 ? 'outline24' : 'outline') : size < 60 ? 'solid24' : 'solid')}</g>`; };
    if (open) { const k = clamp(size * .05, 2.4, 3.6); o.push(box(k / 2, `fill:var(--rw-open-in);stroke:${c};stroke-width:${f1(k)}`), g(c)); }
    else { if (lit < 1) o.push(box(2, 'fill:var(--rw-ground);stroke:var(--rw-rim);stroke-width:4'), g('var(--rw-rim)'));
      if (lit > 0) o.push(`<g opacity="${f2(lit)}">${box(0, tone === 'solid' && id ? `fill:url(#${id}q)` : `fill:${c}`)}${heat ? box(0, 'fill:var(--rw-hot)', `opacity="${f2(heat)}"`) : ''}${box(size * .055, 'fill:none;stroke:var(--rw-ink);stroke-width:2.5')}${g('var(--rw-ink)')}</g>`); }
    return o.join(''); };

  /* ---------- the mark ----------
   * The road in its smallest form, and always an H: two rows of five lamps, nearly upright (the top gap is 74 % of the bottom gap), and a bar of light across the road exactly in the middle. 48 grid.
   * live  'logo' = the bar burns | 'rest' (listening) = the bar is a fine line | 'ahead' | 'ahead-left' | 'ahead-right' | 'beside' | 'beside-left' | 'beside-right' | 'behind' | 'behind-left' | 'behind-right' | 'with' | 'around' | 'off' | 'lost'
   *       the lamps that point to the source are lit and large, exactly as on the screen: top = ahead, middle = beside, bottom = behind, all of them = unknown
   * sharp an exact spot: the lit lamps are a small sign (square), as on the screen
   * tone  'color' | 'quiet' (muted: dull amber) | 'mono' (currentColor: themed icon, notification, 24 px). Lit lamps are also larger, so the mark works in one colour */
  const GRID = [[4.9, 13.4, 3.9], [14.2, 14.4, 4.1], [24, 15.5, 4.3], [33.8, 16.7, 4.5], [43.2, 18, 4.7]]; // y, distance of a row from the middle, radius
  const LIVE = { ahead: '0L 0M 0R', 'ahead-left': '0L 1L', 'ahead-right': '0R 1R', beside: '2L 3L 2R 3R', 'beside-left': '2L 3L', 'beside-right': '2R 3R', behind: '4L 4M 4R', 'behind-left': '4L 3L', 'behind-right': '4R 3R', with: '0L 0M 0R 4L 4M 4R', around: '0L 0M 0R 1L 1R 2L 2R 3L 3R 4L 4M 4R' };
  const mark = ({ size = 48, tone = 'color', live = 'logo', sharp = false, attr = '' } = {}) => {
    const mono = tone === 'mono', A = mono ? 'currentColor' : 'var(--rw-mark)', B = mono ? 'currentColor' : tone === 'quiet' ? 'var(--rw-quiet)' : 'var(--rw-wake)', out = live === 'off' || live === 'lost', lit = (LIVE[live] || '').split(' '), hot = !!LIVE[live], o = [], [my, ex, er] = GRID[2], bx = ex - er - 1.2, low = mono ? .7 : .6, bar = (h, f, a = 1) => `<rect x="${f2(24 - bx)}" y="${f2(my - h / 2)}" width="${f2(2 * bx)}" height="${h}" rx="${f2(Math.min(h / 2, 2))}" style="fill:${f}" opacity="${a}"/>`;
    if (live === 'logo') o.push(bar(6, B)); else if (live === 'rest') o.push(bar(2.6, A)); else if (hot && live !== 'around') o.push(bar(2.4, A, low));
    const S = sharp && lit.length === 2 ? { i: +lit[0][0], X: lit[0][1] === 'L' ? -1 : 1, z: 17 } : null, sq = S && { x: clamp(24 + S.X * 15, S.z / 2, 48 - S.z / 2), y: clamp(S.i === 4 ? 40 : S.i * 10 + 8, S.z / 2, 48 - S.z / 2) };
    GRID.forEach(([y, x, r], i) => [['L', -1], ['M', 0], ['R', 1]].forEach(([k, X]) => { const cx = 24 + X * x, on = lit.includes(i + k);
      if (sq && X === S.X && Math.abs(y - sq.y) < S.z / 2 + r + .6) return;
      if (out) return X ? o.push(`<circle cx="${f2(cx)}" cy="${y}" r="${f2(r - .9)}" style="fill:none;stroke:${mono ? A : 'var(--rw-off)'};stroke-width:1.9"/>`) : 0;
      if (on) o.push(`<circle cx="${f2(cx)}" cy="${y}" r="${f2(Math.min(48 - y, live === 'around' ? r * 1.08 : lit.length === 2 ? r * 1.4 : Math.max(r * 1.15, 4)))}" style="fill:${B}"/>`); else if (X) o.push(`<circle cx="${f2(cx)}" cy="${y}" r="${f2(hot ? r * .8 : r)}" style="fill:${A}"${hot ? ` opacity="${low}"` : ''}/>`); }));
    if (sq) o.push(`<rect x="${f2(sq.x - S.z / 2)}" y="${f2(sq.y - S.z / 2)}" width="${S.z}" height="${S.z}" rx="3.4" style="fill:${B}"/>`);
    if (live === 'lost') o.push(`<path d="M18.6 16.4L29.4 27.2M29.4 16.4L18.6 27.2" style="fill:none;stroke:${mono ? A : 'var(--rw-loss)'};stroke-width:4"/>`);
    return `<svg ${attr} xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 48 48" aria-hidden="true">${o.join('')}</svg>`; };

  return { uid: () => 'rw' + (++uid), f1, f2, clamp, lerp, NEAR, FAR, step, far01, glyph, scene, tw, own, num, paint, layout, defs, half, circ, rest, drop, lamps, ring, bar, sign, mark, GL };
})();
