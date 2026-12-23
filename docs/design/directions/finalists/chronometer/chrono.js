/* The Chronometer numerals. One construction for every digit and weight:
 *   a bowl  = an outer and an inner superellipse, so counters stay open when the line gets heavy
 *   a tail  = one straight line that leaves the bowl at its tangent (2, 6, 9); 1, 4 and 7 use the same slope
 *   a cut   = always on the cap line, on the base line, or upright
 * NUM.set('410', { h, w, a, b, g }) -> { svg, w }   h cap height, w digit width, a uprights, b flats, g gap. All px. Equal cells, so numbers do not jitter. */
window.NUM = (() => {
  const { PI, sin, cos, abs, sign, hypot, max, min } = Math, f = n => +n.toFixed(2);
  const exp = o => 2.3 + 1.5 * max(0, min(1, (o.b / o.a - 1.15) / 2.6));
  const O = (x0, y0, x1, y1) => { const o = { x: (x0 + x1) / 2, y: (y0 + y1) / 2, a: (x1 - x0) / 2, b: (y1 - y0) / 2 }; o.n = exp(o); return o; };
  const at = (o, d) => { const r = d * PI / 180, c = cos(r), s = sin(r); return [o.x + o.a * sign(c) * abs(c) ** (2 / o.n), o.y + o.b * sign(s) * abs(s) ** (2 / o.n)]; }; // 0 right, 90 down, 180 left, -90 up
  const run = (o, p, q) => { const k = Math.ceil(abs(q - p) / 2.5), r = []; for (let i = 0; i <= k; i++) r.push(at(o, p + (q - p) * i / k)); return r; };
  const solve = (g, lo, hi) => { let a = lo, b = hi; const s = sign(g(a)); for (let i = 0; i < 48; i++) { const m = (a + b) / 2; sign(g(m)) === s ? a = m : b = m; } return a; };
  const dir = (o, d) => { const p = at(o, d - .05), q = at(o, d + .05); return [q[0] - p[0], q[1] - p[1]]; };
  const touch = (o, P, lo, hi) => solve(d => { const e = at(o, d), v = dir(o, d); return v[0] * (P[1] - e[1]) - v[1] * (P[0] - e[0]); }, lo, hi); // tangent through P
  const along = (o, D, lo, hi) => solve(d => { const v = dir(o, d); return v[0] * D[1] - v[1] * D[0]; }, lo, hi);                              // tangent parallel to D
  const P = p => 'M' + p.map(q => f(q[0]) + ' ' + f(q[1])).join('L') + 'Z', R = (x0, y0, x1, y1) => `M${f(x0)} ${f(y0)}H${f(x1)}V${f(y1)}H${f(x0)}Z`;
  function glyph(ch, w, h, a, b) {
    const o = h * .012, I = q => { const i = { x: q.x, y: q.y, a: q.a - a, b: q.b - b }; i.n = exp(i); return i; };
    const ring = q => P(run(q, 0, 357.5)) + P(run(I(q), 0, 357.5)), band = (q, d0, d1) => P([...run(q, d0, d1), ...run(I(q), d1, d0)]);
    const wd = (dx, dy) => a * .95 * hypot(dx, dy) / abs(dy); // level width of a slanted line
    switch (ch) {
      case '0': return [ring(O(0, -o, w, h + o))];
      case '1': { const x = w * .60 - a / 2, t = h * .215, v = b * 1.42, k = t / (x + a * .3); // one outline: stem and flag
        return [P([[x + a * .3, 0], [x + a, 0], [x + a, h], [x, h], [x, v + k * a * .3 + .01], [0, t + v], [0, t]])]; }
      case '2': { const q = O(w * .03, -o, w * .97, h * .60), i = I(q), y = h - b, di = touch(i, [0, y], 2, 88), e = at(i, di), D = [-e[0], y - e[1]], d0 = along(q, D, 2, 88), g = at(q, d0), X = g[0] + D[0] / D[1] * (y - g[1]);
        return [P([...run(q, -172, d0), [X, y], [w * .98, y], [w * .98, h], [0, h], [0, y], ...run(i, di, -172)])]; }
      case '3': { const m = h * .468, u = O(w * .05, -o, w * .95, m + b / 2), l = O(0, m - b / 2, w, h + o); return [band(u, -158, 90), band(l, -90, 158), R(w * .30, m - b / 2, w * .51, m + b / 2)]; }
      case '4': { const lip = max(h * .075, a * .42), y = h * .70 - b * .25, xs = w - lip - a, xt = xs - a * .08, y0 = y + b * .12, k = xt / y0, W = wd(k, 1), xl = xt + W - k * y, yt = (xt + W - xs) / k; // one closed outline and its counter
        return [P([[xt, 0], [xs + a, 0], [xs + a, y], [w, y], [w, y + b], [xs + a, y + b], [xs + a, h], [xs, h], [xs, y + b], [0, y + b], [0, y0]]) + P([[xs, yt], [xs, y], [xl, y]])]; }
      case '5': { const q = O(0, h * .335, w, h + o), i = I(q), xs = w * .055, X = xs + a * .96, s = solve(d => at(i, d)[0] - X, -178, -92), t = solve(d => at(q, d)[0] - X, -178, -92), y = at(i, s)[1]; // one outline: bar, stem, bowl
        return [P([[xs, 0], [w * .94, 0], [w * .94, b], [X, b], ...run(q, t, 158), ...run(i, 158, s), [X, y], [xs, y]])]; }
      case '6': { const q = O(0, h * .345, w, h + o), xt = w * .66 - a * .5, d = touch(q, [xt, 0], -178, -92), e = at(q, d), D = [e[0] - xt, e[1]], W = wd(...D), s = solve(t => { const p = at(q, t); return p[0] - (xt + W + D[0] / D[1] * p[1]); }, d, -80), n = { ...q, a: q.a - a * .4, b: q.b - b * .4 };
        return [ring(q), P([[xt, 0], [xt + W, 0], at(q, s), ...run(n, s, d), e])]; }
      case '7': { const x = w * .27, W = wd(w - x, h), k = (w - W - x) / (h - b); return [P([[0, 0], [w, 0], [w, b * .8], [x + W, h], [x, h], [w - W - k * b * .2 + k * b * .2, b], [0, b]])]; }
      case '8': { const m = h * .468; return [ring(O(w * .055, -o, w * .945, m + b / 2)), ring(O(0, m - b / 2, w, h + o))]; }
      case '~': { const u = [], v = [], A = h * .10, t = b * .36; for (let i = 0; i <= 40; i++) { const q = i / 40, z = q * 2 * PI, x = w * q, y = h * .54 - A * sin(z), s = -A * 2 * PI / w * cos(z), k = hypot(1, s); u.push([x, y - t * k]); v.push([x, y + t * k]); } return [P([...u, ...v.reverse()])]; }
      case '-': return [R(0, h * .55 - b / 2, w, h * .55 + b / 2)];
      case 'K': { const W = wd(w - a, h * .62) * .92, y = h * .52, X = a * .9, k = (w - W - X) / y, m = h * .40, x1 = X + (y - m) * k; return [R(0, 0, a, h), P([[w - W, 0], [w, 0], [X, Math.min(h, y + W / k * .98)], [X, y - .5]]), P([[x1 - W * .16, m + h * .17], [x1 + W * .62, m - h * .05], [w * 1.05, h], [w * 1.05 - W * 1.04, h]])]; }
      case 'X': { const W = wd(w - a, h) * .98; return [P([[0, 0], [W, 0], [w, h], [w - W, h]]), P([[w - W, 0], [w, 0], [W, h], [0, h]])]; }
      case 'a': case 'A': { const t = ch === 'a' ? h * .29 : 0, H = h - t, y0 = t + H * .42, cx = w * .50, u = O(w * .05, t - o, w, t + H * .86), q = O(0, y0, cx * 2, h), i = I(q); // top arc, stem, and a bowl that runs level into the stem: its foot stands on the base line
        return [band(u, -158, 4), R(w - a, t + H * .36, w, h), P([[w - a * .5, y0], [cx, y0], ...run(q, -90, -270), [cx, h], [w - a * .5, h]]) + P([[w - a * .5, y0 + b], [cx, y0 + b], ...run(i, -90, -270), [cx, h - b], [w - a * .5, h - b]])]; }
      case 'H': return [R(0, 0, a, h), R(w - a, 0, w, h), R(a * .5, h * .43, w - a * .5, h * .43 + b)];
      case 'r': { const q = O(0, -o, w * 1.62, h * 1.10); return [R(0, 0, a, h), band(q, -172, -64)]; }
      case 'k': { const y = h * .28, k = (w - a * .55) / (h - y), W = wd(w - a, h - y) * .98, m = y + (h - y) * .50; // the upper arm leans like the tail of 2, 6 and 9
        return [R(0, 0, a, h), P([[w * .97 - W, y], [w * .97, y], [a * .8 + W * .55, h * .80], [a * .8, h * .80], [a * .8, h * .66]]), P([[w * .40, m + h * .06], [w * .40 + W * .74, m - h * .10], [w * 1.03, h], [w * 1.03 - W * 1.06, h]])]; }
      case 'w': { const c = w / 2, p = w * .27, W = a * 1.0, v = (x0, x1) => P([[x0, 0], [x0 + W, 0], [x1 + W * .5, h], [x1 - W * .5, h]]), z = (x0, x1) => P([[x0 - W, 0], [x0, 0], [x1 + W * .5, h], [x1 - W * .5, h]]); return [v(0, p), P([[c - W * .5, h * .06], [c + W * .5, h * .06], [p + W * .5, h], [p - W * .5, h]]), P([[c - W * .5, h * .06], [c + W * .5, h * .06], [w - p + W * .5, h], [w - p - W * .5, h]]), z(w, w - p)]; }
      case 'y': { const W = a * 1.06, c = w * .5, D = h * 1.36, k = (w - W * .5 - c) / h; return [P([[0, 0], [W, 0], [c + W * .5, h], [c - W * .5, h]]), P([[w - W, 0], [w, 0], [w - k * D, D], [w - W - k * D, D]])]; }
    }
    return [];
  }
  const REL = { H: 1.12, r: .66, k: 1.02, w: 1.5, y: 1.0, A: .92, 1: .80, 4: 1.10, 7: .96, 2: .97, '~': .72, '-': .56, K: 1.1, X: 1.1 };
  function set(txt, { h = 100, w = 60, a = 20, b = 15, g = 9, tab = true, x = 0, y = 0, anchor = 'start', fill = 'currentColor' } = {}) {
    let cx = 0, s = '';
    for (const c of String(txt)) {
      if (c === '.') { const r = a * .56; s += `<circle cx="${f(cx + r)}" cy="${f(h - r)}" r="${f(r)}"/>`; cx += 2 * r + g; continue; }
      if (c === ',') { const r = a * .54, e = h + a * .62; s += `<circle cx="${f(cx + r)}" cy="${f(h - r)}" r="${f(r)}"/><path d="M${f(cx + r * 2)} ${f(h - r)}L${f(cx + r * 1.05)} ${f(e)}H${f(cx - r * .1)}L${f(cx + r * .75)} ${f(h - r * .6)}Z"/>`; cx += 2 * r + g; continue; }
      const W = w * (REL[c] ?? 1), cell = !tab || /[~\-KXa]/.test(c) ? W : w;
      s += `<g transform="translate(${f(cx + (cell - W) / 2)} 0)${c === '9' ? ` rotate(180 ${f(W / 2)} ${f(h / 2)})` : ''}">${glyph(c === '9' ? '6' : c, W, h, a, b).filter(Boolean).map(d => `<path fill-rule="evenodd" d="${d}"/>`).join('')}</g>`; cx += cell + g;
    }
    const W = cx - g; return { w: W, svg: `<g fill="${fill}" transform="translate(${f(x - (anchor === 'middle' ? W / 2 : anchor === 'end' ? W : 0))} ${f(y)})">${s}</g>` };
  }
  /* The name, set in the letters of the numerals: capital and stems from 1 and 4, bowls from 0, slopes from 7. x-height 72 % of the capital. */
  function word(txt, { h = 100, a = 17.5, b = 14, g = 11, x = 0, y = 0, fill = 'currentColor' } = {}) {
    const xh = h * .72, w = xh * .80; let cx = 0, s = ''; const kern = { rk: .045, ka: -.06, kw: -.04, wa: -.05, ay: -.03, ar: 0 };
    [...txt].forEach((c, i) => { const cap = c === 'H', tall = cap || c === 'k', H = tall ? h : xh, ch = c === 'a' ? 'A' : c, W = w * (REL[ch] ?? 1); cx += (kern[(txt[i - 1] || '') + c] || 0) * h;
      s += `<g transform="translate(${f(cx)} ${f(tall ? 0 : h - xh)})">${glyph(ch, W, H, a, b).map(d => `<path fill-rule="evenodd" d="${d}"/>`).join('')}</g>`; cx += W + g; });
    return { w: cx - g, svg: `<g fill="${fill}" transform="translate(${f(x)} ${f(y)})">${s}</g>` };
  }
  return { set, word };
})();


/* The dial. All geometry is in units of the dial radius R, so one number scales everything (s = R / 180).
 *   H     YOU. The seat: a dark well toward the back of the dial. The speed lives here and never leaves. All 72 lines start here, and EVERY bearing is counted here: 0 = ahead, 90 = level with you, clockwise.
 *         The own car on the map is the same black disc with the same rule, so there is one origin on all screens.
 *   C     centre of the round plate, 84 above H. Only a construction point. A bearing b meets the rim at the plate angle toRim(b).
 *   lines 72 engraved lines, 5 degrees apart on the rim. Long ahead and short behind, wide ahead (2.8) and fine behind (1.5). No fifth line is longer: this is an engraving, not a scale.
 *   light at rest it lies around you, equal on all sides, and gets weaker with the distance. It never stands on a bearing. In an alert it goes out to the side of the source. When something has passed, the last of it is behind you.
 *   swell every line has a strength 0..1. 0 = engraved line at rest, 1 = it touches its neighbours. Lines that touch are a plate of lume: that is how the dial lights.
 *   core  the part of the plate behind the number: closed in an alert. Only for a source behind you it stays dark: there the light is behind you, and the number is light on black.
 *   marker dart = bearing known within 15 degrees, band = sector, both = level with you on both sides, with = moving with you (front and rear), ring = unknown, closed all around.
 *         Equal doubt has equal length on the rim, wherever it lies: ahead or behind 100 degrees of rim, one quarter 60, beside and with you 40 on each side. So "narrow means sure" holds all around.
 *         A bearing is never moved, not for the second alert either. A sector that has a side in its name never reaches over 0 or 180.
 *         The dart is one line of the engraving, grown up: it lies on its own ray, is twice as long as wide, so it has one tip (28 degrees) and a flat foot. */
window.CH = (() => {
  const { PI, sin, cos, asin, atan2, abs, sqrt, min, max } = Math, rad = d => d * PI / 180, deg = r => r * 180 / PI, f = n => +n.toFixed(2), mix = (a, b, t) => a + (b - a) * t;
  const clamp = (x, a = 0, b = 1) => max(a, min(b, x)), ease = x => { x = clamp(x); return x * x * (3 - 2 * x); }, away = (a, b) => abs((a - b + 540) % 360 - 180);
  const K = { e: 84, seat: 66, core: 149, gap: 7, step: 5, dart: 76, foot: 73, over: 20, slim: .25, b0: 166, b1: 185, s0: 168, s1: 184, r0: 170, r1: 184, t0: 192, t1: 204, zone: 86 };   // px at R = 180
  const HALF = { band: 50, half: 30, both: 20, with: 20 };               // half length of a sector, in degrees of RIM: the same doubt is equally long everywhere
  const pol = (o, r, b) => [o[0] + r * sin(rad(b)), o[1] - r * cos(rad(b))];
  const poly = p => 'M' + p.map(q => f(q[0]) + ' ' + f(q[1])).join('L') + 'Z';
  const circ = (c, r) => `M${f(c[0] - r)} ${f(c[1])}a${f(r)} ${f(r)} 0 1 0 ${f(2 * r)} 0a${f(r)} ${f(r)} 0 1 0 ${f(-2 * r)} 0Z`;
  let uid = 0; const nid = p => p + (++uid);
  const toRim = b => b + deg(asin(K.e / 180 * sin(rad(b))));             // bearing at H -> plate angle at C

  function at(cx, cy, R) {
    const s = R / 180, g = { C: [cx, cy], H: [cx, cy + K.e * s], R, s, rs: K.seat * s, gap: K.gap * s };
    g.dir = p => { const q = pol(g.C, R, p); return deg(atan2(q[0] - g.H[0], -(q[1] - g.H[1]))); };                      // plate angle -> bearing at H
    g.ext = (b, r) => { const e = K.e * s, k = e * cos(rad(b)); return k + sqrt(max(0, k * k - e * e + r * r)); };          // from H along bearing b to the circle r around C
    return g;
  }
  const steps = []; for (let p = -175; p <= 180; p += K.step) steps.push(p);
  const front = p => (1 + cos(rad(p))) / 2;                       // 1 ahead, 0 behind

  /* One engraved line at plate angle p. v = strength 0..1, from, to = radii around C (from null: it starts near the seat). */
  function line(g, p, v = 0, { from = null, to = g.R, thin = 1, odd = (p / 5) % 2 !== 0, seat = 9 } = {}) {
    const t = g.dir(p), u = [sin(rad(t)), -cos(rad(t))], n = [-u[1], u[0]], far = g.ext(t, to), len = g.ext(t, g.R) - g.rs;
    const d0 = g.rs + mix(odd ? max(seat * g.s, len * .36) : seat * g.s, 0, ease(v * 1.6)), near = from == null ? d0 : max(d0, g.ext(t, from)); if (far - near < 1.5) return '';
    const w1 = mix(1.5, 2.8, front(p)) * g.s ** .5 * thin, w0 = max(1.45, w1 * .56), full = d => { const a = g.dir(p - 2.5), c = g.dir(p + 2.5); return rad((c - a + 540) % 360 - 180) * d + .7; };
    const a = mix(w0, full(near), v) / 2, c = mix(w1, full(far), v) / 2, P = (d, h) => [g.H[0] + u[0] * d + n[0] * h, g.H[1] + u[1] * d + n[1] * h];
    return poly([P(near, -a), P(far, -c), P(far, c), P(near, a)]);
  }

  /* A closed piece of plate from plate angle p0 to p1, between the seat and radius r. */
  function piece(g, p0, p1, r = g.R) {
    const o = [], q = []; for (let i = 0; i <= 60; i++) o.push(pol(g.C, r, mix(p0, p1, i / 60)));
    const t0 = g.dir(p0), t1 = t0 + ((g.dir(p1) - t0) % 360 + 360) % 360; for (let i = 0; i <= 60; i++) q.push(pol(g.H, g.rs, mix(t1, t0, i / 60)));
    return poly([...o, ...q]);
  }
  const core = (g, r = K.core) => piece(g, -K.zone, K.zone, r * g.s);

  /* Ends of the marker on the rim, as plate angles. */
  const half = m => m.half ?? HALF[m.kind];
  const LEVEL = toRim(90), norm = b => (b + 540) % 360 - 180, sided = b => abs(norm(b)) >= 15 && abs(norm(b)) <= 165;    // LEVEL: where the rim is level with the seat. sided: the words name a side
  const isRear = m => !!m && (m.kind === 'point' || m.kind === 'band') && abs(norm(m.b)) > 105;                          // the words say "behind"
  const spans = m => { if (!m) return []; const h = half(m); if (m.kind === 'both') return [[LEVEL - h, LEVEL + h], [-LEVEL - h, -LEVEL + h]]; if (m.kind === 'with') return [[-h, h], [180 - h, 180 + h]]; if (m.kind !== 'band') return [];
    let c = toRim(norm(m.b)); if (sided(m.b)) c = Math.sign(c) * clamp(abs(c), h + 3, 177 - h); return [[c - h, c + h]]; };

  /* Strength of every line in an alert. The core is always closed. Around it the light leans toward the source: closed on its side, then single lines, and at rest on the far side.
   * Behind the seat the lines stay apart (at most .84), so the seat is never closed in. Only when the source is behind you do they close there: then that is where the light is. */
  const lean = m => p => {
    if (!m) return 0; const back = isRear(m), cap = !back && away(p, 180) < 48 ? .84 : 1, near = (q, w, soft = 50) => cap * (1 - ease((away(p, q) - w) / soft));
    if (m.kind === 'ring') return cap * (1 - ease((away(p, 0) - 92) / 60));
    if (m.kind === 'both') return max(near(LEVEL, 24, 46), near(-LEVEL, 24, 46));
    if (m.kind === 'with') return max(near(0, 24, 40), 1 - ease((away(p, 180) - 20) / 34));
    if (m.kind === 'band') { const [a, z] = spans(m)[0]; return back ? near((a + z) / 2, (z - a) / 2 + 6, 34) : near((a + z) / 2, max(46, (z - a) / 2 + 4), 50); }
    return back ? near(toRim(m.b), 46, 40) : near(toRim(m.b), 60, 56); };
  /* Night: an arc means doubt, so an exact source wakes single lines only, and only close to its dart. */
  const nightLean = m => p => m && m.kind === 'point' ? .8 * (1 - ease((away(p, toRim(m.b)) - 7) / 17)) : 0;
  /* Where lines have grown together, their seams stay visible near the rim: the plate is made of lines. */
  const seams = (g, str) => { let v = ''; for (const b of steps) { if (str(b) < .985 || str(b + 5 > 180 ? -175 : b + 5) < .985) continue; v += line(g, b + 2.5, 0, { from: (K.core + 4) * g.s, to: g.R + 4, thin: .5, odd: false }); } return `<path d="${v}" style="fill:var(--ink)" opacity=".17"/>`; };
  const runs = str => { const o = []; let r = null; for (const b of steps) { if (str(b) > .985) { r ? r[1] = b : o.push(r = [b, b]); } else r = null; } if (o.length > 1 && o[0][0] === -175 && o[o.length - 1][1] === 180) { o[0][0] = o.pop()[0] - 360; } return o; };

  /* The markers, as paths. */
  const arcp = (g, r, a, z, n = 40) => { const o = []; for (let i = 0; i <= n; i++) o.push(pol(g.C, r, mix(a, z, i / n))); return o; };
  function band(g, a, z, r0, r1, q = 3.5) { // piece of rim with soft corners, a to z in plate angles
    const s = g.s; r0 *= s; r1 *= s; q *= s; const C = g.C, d0 = deg(q / r0), d1 = deg(q / r1), p = (r, x) => pol(C, r, x).map(f).join(' '), big = z - a > 180 ? 1 : 0;
    return `M${p(r1, a + d1)}A${f(r1)} ${f(r1)} 0 ${big} 1 ${p(r1, z - d1)}Q${p(r1, z)} ${p(r1 - q, z)}L${p(r0 + q, z)}Q${p(r0, z)} ${p(r0, z - d0)}A${f(r0)} ${f(r0)} 0 ${big} 0 ${p(r0, a + d0)}Q${p(r0, a)} ${p(r0 + q, a)}L${p(r1 - q, a)}Q${p(r1, a)} ${p(r1, a + d1)}Z`;
  }
  /* Foot, tip and length of the dart on bearing b, in units from H. It stands 20 out of the rim, behind you up to 40, because the seat is close there. Never nearer to the seat than 7. */
  const reach = b => { const c = cos(rad(b)), ex = K.e * c + sqrt((K.e * c) ** 2 - K.e ** 2 + 180 ** 2), tip = ex + K.over + 20 * ((1 - c) / 2) ** 3, len = min(K.dart, tip - K.foot); return { tip, len, foot: tip - len, ex }; };
  function corners(g, b, { push = 0, k = 1 } = {}) {
    const s = g.s, { tip, len } = reach(b), L = len * k, t = tip - (len - L) * .3 + push, o = t - L, w = L * K.slim, x = pol([0, 0], 1, b), y = pol([0, 0], 1, b + 90), P = (r, q) => [g.H[0] + (x[0] * r + y[0] * q) * s, g.H[1] + (x[1] * r + y[1] * q) * s];
    return [P(o, -w), P(t, 0), P(o, w)];
  }
  const dart = (g, b, o) => poly(corners(g, b, o));
  /* A dart with its black gap: the three corners moved out by d, mitred, as the stroke draws them. */
  const swell = (q, d) => q.map((p, i) => { const u = [1, 2].map(j => { const r = q[(i + j) % 3], x = r[0] - p[0], y = r[1] - p[1], l = Math.hypot(x, y); return [x / l, y / l]; }), h = [u[0][0] + u[1][0], u[0][1] + u[1][1]], l = Math.hypot(...h), k = min(d * 2.4, d / sqrt((1 - u[0][0] * u[1][0] - u[0][1] * u[1][1]) / 2)); return [p[0] - h[0] / l * k, p[1] - h[1] / l * k]; });
  function marker(g, m, { push = 0, k = 1, track = 0 } = {}) { // k: size of a second marker. track 1: outside the rim, for a second sector on the side of the first
    if (m.kind === 'point') return dart(g, m.b, { push, k });
    if (m.kind === 'ring') return Array.from({ length: 24 }, (_, i) => band(g, i * 15 - 5.3, i * 15 + 5.3, K.r0, K.r1 + push, 2)).join('');
    const [r0, r1] = track ? [K.t0, K.t1] : m.kind === 'both' || m.kind === 'with' ? [K.s0, K.s1] : [K.b0, K.b1];
    return spans(m).map(([a, z]) => band(g, a, z, r0, r1 + push)).join('');
  }
  /* black gap around a marker */
  const clear = (g, m, o) => m.kind === 'ring' ? `<path fill-rule="evenodd" d="${circ(g.C, (K.r1 + 8) * g.s) + circ(g.C, (K.r0 - K.gap) * g.s)}" style="fill:var(--ground)"/>` : `<path data-gap="first" d="${marker(g, m, o)}" style="fill:var(--ground);stroke:var(--ground)" stroke-width="${f(2 * g.gap)}" stroke-linejoin="miter" stroke-miterlimit="2.4"/>`;
  /* The second alert keeps its own shape as an outline, and its own bearing. A bearing is never moved. When its dart would touch the dart of the leader, only the leader is drawn: both are in the same place, and the text line names the second one.
   * A sector on the side of the leader stands on a track of its own, outside, at its full length. A muted one is an outline in text-2. size: { k, push } of the dart, from arrange(). */
  const second = (g, m, lead, size = {}) => {
    if (!m || m.kind === 'ring') return null; let track = 0; const { k = .8, push = 0 } = size;
    if (m.kind !== 'point' && lead && lead.kind !== 'point' && lead.kind !== 'ring' && spans(m).some(([a, z]) => spans(lead).some(([c, e]) => away((a + z) / 2, (c + e) / 2) < (z - a + e - c) / 2 + 6))) track = 1;
    const sw = (m.kind === 'point' ? 4.2 : 3.4) * g.s, d = marker(g, m, { k, push, track });
    return { mark: m, over: m.kind === 'point', svg: `<path data-gap="second" d="${d}" style="fill:var(--ground);stroke:var(--ground)" stroke-width="${f(2 * g.gap + sw)}" stroke-linejoin="miter" stroke-miterlimit="2.4"/><path data-mark="second" d="${d}" style="fill:var(--ground);stroke:var(--${m.muted ? 'text-2' : 'text'})" stroke-width="${f(sw)}" stroke-linejoin="round"/>` };
  };

  /* Depth, with static gradients only. The seat is a well sunk into the plate: light from above falls on its lower wall. */
  const well = (c, r, color = 'var(--well)', w = 2.2, from = .3, low = 0) => { const id = nid('w'); return `<linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="${from}" style="stop-color:${color}" stop-opacity="${low}"/><stop offset="1" style="stop-color:${color}"/></linearGradient><circle cx="${f(c[0])}" cy="${f(c[1])}" r="${f(r - w / 2)}" fill="none" stroke="url(#${id})" stroke-width="${f(w)}"/>`; };
  const RIM = { day: '#d2c398', night: '#b0966a' };   // the darkest lume that ink is ever printed on. Told to the contrast checker, which cannot see a gradient
  /* A radial gradient around you. stops: [share of the way from the seat to the rim ahead, color, opacity] */
  const round = (g, stops) => { const id = nid('l'), R = g.ext(0, g.R), o = t => f((g.rs + t * (R - g.rs)) / R * 1000) / 1000; return { id: `url(#${id})`, def: `<radialGradient id="${id}" gradientUnits="userSpaceOnUse" cx="${f(g.H[0])}" cy="${f(g.H[1])}" r="${f(R)}">${stops.map(([t, c, a = 1]) => `<stop offset="${o(t)}" style="stop-color:var(--${c})" stop-opacity="${a}"/>`).join('')}</radialGradient>` }; };
  const glow = g => round(g, [[0, 'lume-in'], [.5, 'lume'], [1, 'lume-out']]);

  /* The plate at rest: a brushed dial. 360 facets, one per degree, all running out of the seat like the lines. The light lies around the seat and falls off with the distance, in eight soft lobes between the compass points, so that neither the picture nor its blur names a direction.
   * k strength, ang(p) 0..1 = where there is light at all (passed: only behind you). In Compose: two radial brushes around H times one sweep of grain, drawn once into a bitmap. */
  const grain = b => { const x = sin(abs(b) * 127.1 + 3.7) * 43758.5453; return x - Math.floor(x); }, lobe = t => .5 - .5 * cos(rad(8 * t)), ONE = () => 1;
  const wedge = (g, b0, b1, r = g.R + 6 * g.s) => { const t0 = rad(g.dir(b0)), t1 = rad(g.dir(b1)), H = g.H, r0 = g.rs - 1, a = pol(g.C, r, b0), z = pol(g.C, r, b1); return poly([[H[0] + sin(t0) * r0, H[1] - cos(t0) * r0], a, z, [H[0] + sin(t1) * r0, H[1] - cos(t1) * r0]]); };
  const buckets = (items, n = 24) => { const m = new Map(); for (const [v, d] of items) { const k = Math.round(clamp(v) * n) / n; if (k > 0) m.set(k, (m.get(k) || '') + d); } return [...m]; };   // same strength, same path
  function plate(g, { k = 1, ang = ONE } = {}) {
    const f1 = [], f2 = []; for (let p = -180; p < 180; p++) { const d = wedge(g, p - .06, p + 1.06), q = p < 0 ? -p - 1 : p, l = lobe(g.dir(p + .5)), a = ang(p + .5); if (a <= 0) continue; f1.push([a * (.76 + .24 * l) * (.62 + .38 * grain(q)), d]); f2.push([a * (.6 + .4 * l) * (.2 + .8 * grain(q + 400)), d]); }
    const A = round(g, [[0, 'facet', 1], [.1, 'facet', .9], [.25, 'facet', .62], [.45, 'facet', .36], [.7, 'facet', .2], [1, 'facet', .13]]), B = round(g, [[0, 'gleam', .9], [.08, 'gleam', .52], [.19, 'gleam', .24], [.36, 'gleam', .08], [.6, 'gleam', 0]]);
    return `<defs>${A.def}${B.def}</defs>` + buckets(f1).map(([o, d]) => `<path d="${d}" fill="${A.id}" opacity="${f(o * k)}"/>`).join('') + buckets(f2, 14).map(([o, d]) => `<path d="${d}" fill="${B.id}" opacity="${f(o * k)}"/>`).join('');
  }
  /* The engraving at rest: every line is a groove, with a lit flank and a dark one, bright near you and quiet at the rim. */
  function engraving(g, { k = 1, ang = ONE, only = ONE, shine = 1, v = 0 } = {}) {
    const S = steps.filter(only), D = p => line(g, p, v, { to: g.R + 4 }), sh = 1.15 * g.s ** .5, A = round(g, [[0, 'line', 1], [.2, 'line', .9], [.5, 'bronze', 1], [1, 'bronze', .8]]), B = round(g, [[0, 'spark', 1], [.1, 'spark', .7], [.3, 'spark', .18], [.5, 'spark', 0]]);
    const dark = q => S.filter(q).map(D).join('');
    return `<g opacity="${k}"><defs>${A.def}${B.def}</defs><path d="${dark(b => b > 0)}" transform="translate(${f(sh)} ${f(sh * .5)})" fill="#000" opacity=".7"/><path d="${dark(b => b < 0)}" transform="translate(${f(-sh)} ${f(sh * .5)})" fill="#000" opacity=".7"/>`
      + buckets(S.map(p => [ang(p), D(p)]), 20).map(([o, d]) => `<path d="${d}" fill="${A.id}" opacity="${f(o)}"/>`).join('')
      + (shine ? buckets(S.map(p => [ang(p) * (.45 + .55 * lobe(g.dir(p))), D(p)]), 10).map(([o, d]) => `<path d="${d}" fill="${B.id}" opacity="${f(o * shine)}"/>`).join('') : '') + '</g>';
  }
  /* The same brushing on the lit plate, one tone down: hardly there, but it is what makes it metal and not paper. */
  const brush = (g, k = 1) => { const it = []; for (let b = -180; b < 180; b++) it.push([(1 - lobe(g.dir(b + .5))) * .5 + .5 * grain(b < 0 ? -b - 1 : b), wedge(g, b, b + 1)]); return buckets(it, 10).map(([o, d]) => `<path d="${d}" style="fill:var(--brush)" opacity="${f(o * .22 * k)}"/>`).join(''); };
  /* Start: the same brushed light, folded into the seat. */
  const sun = (o, r) => { const q = nid('s'), it = []; for (let b = 0; b < 180; b++) it.push([.5 * (1 - lobe(2 * b)) + .5 * grain(b + 900), poly([o, pol(o, r, 2 * b - .1), pol(o, r, 2 * b + 2.1)])]); return `<radialGradient id="${q}" gradientUnits="userSpaceOnUse" cx="${f(o[0])}" cy="${f(o[1])}" r="${f(r)}"><stop offset="0" style="stop-color:var(--lume-in)"/><stop offset=".6" style="stop-color:var(--lume-in)"/><stop offset="1" style="stop-color:var(--lume)"/></radialGradient><circle cx="${f(o[0])}" cy="${f(o[1])}" r="${f(r)}" fill="url(#${q})"/>` + buckets(it, 10).map(([a, d]) => `<path d="${d}" style="fill:var(--brush)" opacity="${f(a * .26)}"/>`).join('') + `<circle cx="${f(o[0])}" cy="${f(o[1])}" r="${f(r - .8)}" fill="none" style="stroke:var(--spark)" stroke-width="1.4" opacity=".7"/>`; };
  const rim = (g, k = 1) => { const id = nid('r'); return `<linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" style="stop-color:var(--well)"/><stop offset=".6" style="stop-color:var(--edge)" stop-opacity=".8"/><stop offset="1" style="stop-color:var(--well)"/></linearGradient><circle cx="${g.C[0]}" cy="${g.C[1]}" r="${f(g.R + 4.5 * g.s)}" fill="none" style="stroke:url(#${id})" stroke-width="1.6" opacity="${k}"/>`; };
  /* Where the light is when something has just passed: behind you, and nowhere else. */
  const rear = p => 1 - ease((away(p, 180) - 58) / 46);
  /* Last heard: the same dim light, on the side where the source was heard last. No side known: no light at all. */
  const lastSide = m => !m || m.kind === 'ring' ? () => 0 : m.kind === 'both' ? p => max(0, 1 - ease((min(away(p, LEVEL), away(p, -LEVEL)) - 18) / 36)) : m.kind === 'with' ? p => max(0, 1 - ease((min(away(p, 0), away(p, 180)) - 18) / 36)) : (c => p => 1 - ease((away(p, c) - 44) / 46))(m.kind === 'point' ? toRim(m.b) : (spans(m)[0][0] + spans(m)[0][1]) / 2);
  /* A part of the light, seen from the source: everything within w degrees of it (plate angles), inside the core. For the wake. */
  const front2 = (g, m, w) => { const src = m.kind === 'ring' ? [180] : m.kind === 'point' ? [toRim(m.b)] : spans(m).map(([a, z]) => (a + z) / 2), h = m.kind === 'band' || m.kind === 'both' ? (spans(m)[0][1] - spans(m)[0][0]) / 2 * .6 : 0; return src.flatMap(c => [-360, 0, 360].map(o => [max(-K.zone, c + o - w - h), min(K.zone, c + o + w + h)]).filter(([a, z]) => z - a > .5)); };

  /* numerals in place */
  const speed = (g, n, color, { unit = 'mph', ucol = 'var(--text-2)' } = {}) => {
    const s = g.s, long = String(n).length > 2, o = long ? { h: 52, w: 31, a: 5.4, b: 4.6, g: 6, tab: false } : { h: 62, w: 40, a: 6, b: 5.1, g: 8.8 };
    for (const k of ['h', 'w', 'a', 'b', 'g']) o[k] *= s;
    return NUM.set(n, { ...o, x: g.H[0], y: g.H[1] + 18 * s - o.h, anchor: 'middle', fill: color }).svg + `<text class="t-unit" x="${g.H[0]}" y="${f(g.H[1] + 43 * s)}" font-size="${f(max(19, 21 * s))}" text-anchor="middle" style="fill:${ucol};font-weight:500">${unit}</text>`;
  };
  /* No fix yet, or lost: a dash where the number will stand, and the reason. Never 0, never the old number. */
  const nospeed = g => { const s = g.s, w = 30 * s; return `<path d="M${f(g.H[0] - w / 2)} ${f(g.H[1] - 19 * s)}h${f(w)}" style="stroke:var(--text-2)" stroke-width="${f(5 * s)}"/><text class="t-unit" x="${g.H[0]}" y="${f(g.H[1] + 18 * s)}" font-size="${f(max(20, 25 * s))}" text-anchor="middle" style="fill:var(--text);font-weight:600">No GPS</text>`; };
  const W8 = { heavy: { a: 18, b: 14 }, mid: { a: 12, b: 10 } };
  /* What stands in the core never touches a dart, neither the first nor the second. It gives way first (at most 20 to the side, 8 down, never off the core), then it gets smaller, at most to 72 %.
   * darts = [[three corners of the dart with its black gap, free space around them], ...]. rects(k, dx, dy) = the boxes of what is to be placed. In the app this is a table: both bearings in steps of 5 degrees, number of characters. */
  const apart = (q, R) => { let m = 1e9; for (let e = 0; e < 3; e++) for (let i = 0; i <= 16; i++) { const a = q[e], b = q[(e + 1) % 3], x = mix(a[0], b[0], i / 16), y = mix(a[1], b[1], i / 16); for (const [l, t, w, h] of R) m = min(m, Math.hypot(max(l - x, 0, x - l - w), max(t - y, 0, y - t - h))); } return m; };
  const STEPS = [1, .95, .9, .85, .8, .76, .72], SHIFT = [[0, 0], [3, 0], [0, 4], [6, 0], [4, 4], [9, 0], [0, 8], [8, 4], [12, 0], [6, 8], [14, 4], [12, 8], [18, 4], [20, 8]].flatMap(([x, y]) => x ? [[x, y], [-x, y]] : [[x, y]]);
  const place = (g, darts, build) => { let last; for (const k of STEPS) for (const [dx, dy] of SHIFT) { last = { ...build(k, dx * g.s, dy * g.s), k }; if (!darts.length || (darts.every(([q, free]) => apart(q, last.rects) >= free) && (last.reach <= K.core - 2 || dx === 0))) return { ...last, ok: true }; } return { ...last, ok: false }; };
  const setting = (g, n, unit, { est = false, weight = 'heavy', darts = [] } = {}) => {
    const t = W8[weight], L = String(n).length, long = L > 5, base = long ? { h: 62, w: 30, g: 5, a: t.a * .58, b: t.b * .64, tab: false } : L > 4 ? { h: 76, w: 42, g: 6, a: t.a * .77, b: t.b * .79, tab: false } : { h: 95, w: 55, g: 7.8, ...t };
    return place(g, darts, (k, dx, dy) => {
      const s = g.s * k, o = { ...base }; for (const z in o) if (z !== 'tab') o[z] *= s;
      const y = g.C[1] - (long ? 19 : L > 4 ? 14 : 5) * g.s + dy - o.h, w = NUM.set(n, o).w, us = max(24, 34 * s), uw = us * (unit === 'mi' ? .98 : .76), x = g.C[0] - (w + 7 * s + uw) / 2 + dx, as = max(21, 25 * g.s), ux = x + w + 7 * s;
      return { o, x, y, w, us, as, ux, rects: [[x, y, w, o.h], [ux, y + o.h - us * .72, uw, us * .72], ...(est ? [[g.C[0] - as * 1.15, y - 9 * g.s - as * .72, as * 2.3, as * .72]] : [])], reach: max(...[x, x + w].map(X => Math.hypot(X - g.C[0], y - g.C[1])), ux + uw - g.C[0]) / g.s };
    });
  };
  /* A word or a pictogram in the core, in the same way: a box of w x h standing on y, in units. */
  const boxed = (g, darts, w, h, y) => place(g, darts, (k, dx, dy) => { const W = w * g.s * k, H = h * g.s * k, x = g.C[0] - W / 2 + dx, t = g.C[1] + y * g.s + dy - H; return { x, y: t, w: W, h: H, cx: x + W / 2, cy: t + H / 2, rects: [[x, t, W, H]], reach: 0 }; });
  /* The whole core at once: how large the second dart may be, and where the number stands between both. The number comes first: the second dart gets shorter and moves out along its own ray before the number loses more than a tenth. If there is no room for both, the second one is only in the text line. */
  const arrange = (g, lead, sec, make) => {
    const one = lead && lead.kind === 'point' ? [[swell(corners(g, lead.b), g.gap), 5 * g.s]] : [], alone = make(one); if (!sec || sec.kind !== 'point') return { set: alone, size: sec ? {} : null }; let best = null;
    for (const size of [{ k: .8 }, { k: .66, push: 3 }, { k: .54, push: 6 }]) { const q = corners(g, sec.b, size); if (one.length && gapTo(q, one[0][0]) < g.gap + 3 * g.s) continue; const t = make([...one, [swell(q, g.gap + 2.1 * g.s), 5 * g.s]]); if (!t.ok) continue; if (!best || t.k > best.set.k) best = { set: t, size }; if (t.k >= min(.9, alone.k)) break; }
    return best || { set: alone, size: null };
  };
  const inside3 = (p, q) => { const d = [0, 1, 2].map(i => { const a = q[i], b = q[(i + 1) % 3]; return (b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0]); }); return d.every(x => x >= 0) || d.every(x => x <= 0); };
  const toSeg = (p, a, b) => { const x = b[0] - a[0], y = b[1] - a[1], t = clamp(((p[0] - a[0]) * x + (p[1] - a[1]) * y) / (x * x + y * y)); return Math.hypot(p[0] - a[0] - t * x, p[1] - a[1] - t * y); };
  const gapTo = (A, B) => { if (A.some(p => inside3(p, B)) || B.some(p => inside3(p, A))) return 0; let m = 1e9; for (const [P, Q] of [[A, B], [B, A]]) for (let e = 0; e < 3; e++) for (let i = 0; i < 16; i++) { const p = [0, 1].map(j => mix(P[e][j], P[(e + 1) % 3][j], i / 16)); for (let k = 0; k < 3; k++) m = min(m, toSeg(p, Q[k], Q[(k + 1) % 3])); } return m; };
  const dist = (g, n, unit, color, { est = false, bg = '', set = null, weight = 'heavy' } = {}) => {
    const { o, x, y, us, as, ux } = set || setting(g, n, unit, { est, weight }), B = bg ? `data-bg="${bg}"` : '';
    return `<g data-num>` + NUM.set(n, { ...o, x, y, fill: color }).svg + `<text class="t-unit" ${B} x="${f(ux)}" y="${f(y + o.h)}" font-size="${f(us)}" style="fill:${color}">${unit}</text>` + (est ? `<text class="t-unit" ${B} x="${f(g.C[0])}" y="${f(y - 9 * g.s)}" font-size="${f(as)}" text-anchor="middle" style="fill:${color}">about</text>` : '') + '</g>';
  };
  const pic = (kind, mode, x, y, size, color) => `<svg x="${f(x - size / 2)}" y="${f(y - size / 2)}" width="${f(size)}" height="${f(size)}" viewBox="0 0 48 48" style="color:${color}">${HK.glyph(kind, mode)}</svg>`;
  /* The patrol car for the inside of the dial: the shared drawing with its waves put straight above the roof. In a direction instrument nothing may lean to one side. */
  const subs = (kind, mode) => ((HK.glyph(kind, mode).match(/ d="([^"]+)"/) || [])[1] || '').match(/M[^M]+/g) || [];
  const carEven = (x, y, size, color) => {
    const car = subs('patrol', 'solid').filter(q => +q.match(/M[\d.]+ ([\d.]+)/)[1] > 15).join('');
    const wave = r => { const p = a => [24 + r * sin(rad(a)), 17.6 - r * cos(rad(a))].map(f).join(' '); return `M${p(-46)}A${r} ${r} 0 0 1 ${p(46)}`; };
    return `<svg x="${f(x - size / 2)}" y="${f(y - size / 2)}" width="${f(size)}" height="${f(size)}" viewBox="0 0 48 48" style="color:${color}"><path fill="currentColor" fill-rule="evenodd" transform="translate(3.1 0)" d="${car}"/><path d="${wave(5.4)}${wave(12.6)}" fill="none" stroke="currentColor" stroke-width="4.6" stroke-linecap="round"/></svg>`;
  };
  /* The bell of the shared crossed bell, without its cross: a bell that rings. Crossed = silent now, and nothing else. */
  const bell = (size, off = false) => `<svg width="${size}" height="${size}" viewBox="${off ? '0 0 48 48' : '-5.600 1.500 48 48'}" style="display:block;flex:none"><path fill="currentColor" fill-rule="evenodd" d="${subs('muteone', 'solid').slice(0, off ? 3 : 2).join('')}"/></svg>`;
  return { K, HALF, LEVEL, toRim, norm, isRear, nightLean, spans, reach, corners, apart, setting, boxed, arrange, gapTo, second, engraving, brush, wedge, buckets, grain, lobe, round, at, pol, poly, circ, steps, line, piece, core, lean, runs, seams, band, dart, marker, clear, well, glow, RIM, plate, rim, rear, lastSide, sun, front2, speed, nospeed, dist, pic, subs, carEven, bell, nid, f, rad, deg, mix, clamp, ease, away, front };
})();

/* Whole driving screens. CH.screen(config) -> HTML for one frame. Every fact has one fixed seat; a state only changes what sits in it.
 *   config: { size:'p'|'q'|'l'|'s', state:'calm'|'starting'|'alert'|'faint'|'passed'|'heard'|'deaf'|'area'|'idle' (with deaf: true = Bluetooth is off before the start), speed (null = no GPS), num, est, unit, big, pic, name:[lines], side, trend,
 *             mark:{kind,b,half}, second:{mark,name,side,dist}, more, muted:'this'|'all', until, deaf:'text', road, lab, save, night, big2 (font scale over 1.3), hold (leader changed less than 1 s ago), wake:{v,front,push} } */
CH.LAYOUT = { // C, R of the dial; words: left, top, width; say: the calm word; mute: left, top, width, height; keys: centres, well radius
  p: { w: 412, h: 915, C: [206, 438], R: 176, words: [28, 68, 356], say: 158, tag: [28, 40], keys: [[66, 812], [206, 812], [346, 812]], r: 38, mute: [28, 680, 356, 72], pic: 66 },
  q: { w: 360, h: 640, C: [180, 284], R: 126, words: [20, 40, 320], say: 80, tag: [285, 45], keys: [[56, 551], [180, 551], [304, 551]], r: 29, mute: [20, 454, 320, 56], pic: 56, q: true },
  l: { w: 915, h: 412, C: [256, 198], R: 159, words: [482, 36, 286], keys: [[846, 78], [846, 200], [846, 322]], r: 34, mute: [482, 304, 286, 68], save: [58, 304], pic: 58, land: true },
  s: { w: 640, h: 360, C: [204, 172], R: 136, words: [376, 28, 180], keys: [[594, 66], [594, 172], [594, 278]], r: 29, mute: [378, 284, 164, 56], save: [54, 272], pic: 42, land: true, small: true },
};
CH.screen = c => {
  /* The app never lets a muted alert lead. If a second one is live, it takes the dial, and the muted one becomes a key under the words: its name, and Unmute. */
  if (c.muted === 'this' && c.second) { const q = c.second, [, about, n, u] = q.dist.match(/^(about )?([\d.,-]+) (\w+)$/) || []; const cap = t => t[0].toUpperCase() + t.slice(1);
    return CH.screen({ ...c, muted: null, trend: null, state: 'alert', name: q.name, nameSmall: null, side: cap(q.side).replace(/ (left|right)$/, ', $1'), mark: q.mark, num: n, unit: u, est: !!about, pic: q.pic || 'camera', second: { mark: { ...c.mark, muted: true }, muted: true, name: [].concat(c.name).join(' '), dist: 'muted', side: String(c.side).replace(/<[^>]+>/g, '').replace(',', '').toLowerCase() } }); }
  if (c.big2 && c.side) c = { ...c, side: c.size === 's' ? c.side.replace(/, [\d.]+ GHz/, '') : c.side.replace(/(\d+\.\d)\d+ GHz/, '$1 GHz') };   // large type: 34.7 GHz, and on the smallest phone only the side
  const { at, line, piece, core, lean, marker, clear, well, glow, plate, engraving, brush, rim, speed, nospeed, dist, setting, boxed, arrange, pic, carEven, circ, steps, nid, f, bell } = CH;
  const L = CH.LAYOUT[c.size || 'p'], P = c.lift ? { ...L, C: [L.C[0], L.C[1] - c.lift] } : L, g = Object.assign(at(...P.C, P.R), { night: c.night }), s = g.s, W = c.wake, still = c.muted === 'this', lit = c.state === 'alert' && !still, open = c.state === 'faint' || still, live = lit || open, back = lit && !c.night && !c.hold && CH.isRear(c.mark);   // back: the source is behind you, so is the light
  let v = '', h = '';
  const gl = glow(g), ink = 'var(--ink)', bg = CH.RIM[c.night ? 'night' : 'day'];

  // the number, the word or the pictogram for the core. It is ink where there is light under it, and light where there is none. It stands clear of both darts.
  const big = c.big && c.big.length < 3 ? NUM.set(c.big, { h: 100, w: 68, a: 20, b: 15.6, g: 9 }).w : 0, inPic = c.pic === 'patrol' ? 124 : 112;
  const plan = arrange(g, c.mark, live && c.second ? c.second.mark : null, darts => c.num ? setting(g, c.num, c.unit, { est: c.est, weight: c.state === 'faint' ? 'mid' : 'heavy', darts }) : c.big ? (big ? boxed(g, darts, big, 100, -10) : boxed(g, darts, c.big.length * 50, 64, -16)) : c.pic ? boxed(g, darts, inPic * .94, inPic * .94, -12) : { k: 1, ok: true }), S = plan.set;
  const word = (t, col, b) => `<g data-num>${big ? NUM.set(t, { h: 100 * s * S.k, w: 68 * s * S.k, a: 20 * s * S.k, b: 15.6 * s * S.k, g: 9 * s * S.k, x: S.cx, y: S.y, anchor: 'middle', fill: col }).svg : `<text class="t-unit" ${b} x="${f(S.cx)}" y="${f(S.y + S.h)}" font-size="${f(88 * s * S.k)}" text-anchor="middle" style="fill:${col};font-weight:700">${t}</text>`}</g>`;
  const print = (col, b) => c.num ? dist(g, c.num, c.unit, col, { est: c.est, bg: b, set: S }) : c.big ? word(c.big, col, b ? `data-bg="${b}"` : '') : c.pic ? `<g data-num>${c.pic === 'patrol' ? carEven(S.cx, S.cy, inPic * s * S.k, col) : pic(c.pic, 'solid', S.cx, S.cy, inPic * s * S.k, col)}</g>` : '';

  // 1 the dial. The same 72 lines in every state; a state only changes how strong they are and where the light is.
  const cp = nid('c'); v += `<defs>${gl.def}<clipPath id="${cp}"><path d="${circ(g.C, g.R)}"/></clipPath></defs>`; const inside = x => `<g clip-path="url(#${cp})">${x}</g>`, hole = `<path d="${core(g)}" style="fill:var(--ground)"/>`;
  if (c.state === 'calm') v += rim(g) + inside(plate(g) + engraving(g));
  if (c.state === 'passed' || c.state === 'heard') { const q = c.state === 'passed' ? CH.rear : CH.lastSide(c.mark); v += rim(g) + inside(plate(g, { ang: q }) + engraving(g, { ang: p => .34 + .66 * q(p), shine: 0 }) + `<g opacity=".8">${engraving(g, { ang: q, only: p => q(p) > .05, v: .3 })}</g>`); }
  if (c.state === 'starting') v += rim(g) + inside(engraving(g, { k: .5, shine: 0 }));
  if (c.state === 'idle') v += c.deaf ? CH.deaf(g) : rim(g) + inside(plate(g, { k: .62 }) + engraving(g, { k: .62, shine: .45 }));           // parked: the light sits in Start, and the dial only catches a little of it
  if (c.state === 'area') v += rim(g) + inside(plate(g, { k: .8 }) + CH.area(g, gl));
  if (c.state === 'deaf') v += CH.deaf(g);
  if (open) v += rim(g) + inside(engraving(g, { k: .6, shine: 0 }) + hole) + `<path d="${circ(g.C, g.R - 1.6 * s)}" fill="none" style="stroke:${still ? 'var(--text-2)' : 'var(--lume)'}" stroke-width="${f(3.2 * s)}"/>`;
  let wash = null;
  if (lit) {
    const str = W ? W.v : c.hold ? () => 0 : c.night ? CH.nightLean(c.mark) : lean(c.mark), full = b => str(b) > .985, far = b => str(b) < .02, near = steps.filter(b => !far(b) && !full(b)), going = W && W.front < 170;
    const bars = `${CH.buckets(near.map(b => [CH.mix(.5, 1, CH.ease(str(b) * 2)), line(g, b, str(b), { to: g.R + 4, from: c.night ? (CH.K.core - 14) * s : (going || back) && CH.away(b, 0) <= CH.K.zone ? CH.K.core * s : null })]), 20).map(([o, d]) => `<path d="${d}" fill="${gl.id}" opacity="${f(o)}"/>`).join('')}${CH.runs(str).map(([a, z]) => `<path d="${piece(g, a - 2.6, z + 2.6, g.R + 1)}" fill="${gl.id}"/>`).join('')}`;
    v += (c.deaf ? CH.deaf(g) : rim(g)) + inside((W ? plate(g, { k: 1 - .5 * (W.t ?? 1) }) : c.night ? '' : plate(g, { k: .5 })) + (c.deaf ? '' : engraving(g, { only: far, ...(c.night ? { k: .7, shine: 0 } : {}) })) + (c.night || going || back ? hole : '') + (c.night ? (q => `<clipPath id="${q}"><path clip-rule="evenodd" d="${circ(g.C, g.R + 2)}${circ(g.C, (CH.K.core + 6) * s)}"/></clipPath><g clip-path="url(#${q})">${bars}</g>`)(nid('n')) : bars));
    // night, or a source behind you: the number itself is light on black, not ink on a plate
    if (c.night || back) ; else if (going) { wash = CH.front2(g, c.mark, W.front).map(([a, z]) => piece(g, a, z, CH.K.core * s)).join(''); v += print('var(--lume)', '') + `<path d="${wash}" fill="${gl.id}"/>`; }   // the wake: the light goes across the core
    else v += `<path d="${core(g)}" fill="${gl.id}"/>`;
    if (!c.night) v += (wash == null && !back ? inside(brush(g)) : (q => `<clipPath id="${q}"><path d="${(wash || '') + CH.runs(str).map(([a, z]) => piece(g, a - 2.6, z + 2.6, g.R + 1)).join('')}"/></clipPath><g clip-path="url(#${q})">${brush(g)}</g>`)(nid('b'))) + CH.seams(g, str);
  }

  // 2 the seat
  v += `<circle cx="${g.H[0]}" cy="${f(g.H[1])}" r="${f(g.rs)}" style="fill:var(--ground)"/>`;
  v += lit && !c.night ? well(g.H, g.rs, 'var(--lume-out)', 3 * s, .5) : c.state === 'calm' ? well(g.H, g.rs, 'var(--lume-out)', 2.4 * s, 0, .55) : well(g.H, g.rs, 'var(--well)', 2.6 * s, .1, .35);

  // 3 markers. Solid = the one that calls. The second alert is an outline of the same shape. It is drawn in every state of the leader.
  const sec = c.second && live && plan.size ? CH.second(g, c.second.mark, c.mark, plan.size) : null, o = W ? { push: W.push } : {};
  if (sec && !sec.over) v += sec.svg;
  if (c.mark && live) {
    const d = marker(g, c.mark, o), sw = 3.6 * s;
    v += still ? `<path d="${d}" style="fill:var(--ground);stroke:var(--ground)" stroke-width="${f(2 * g.gap + sw)}" stroke-linejoin="miter" stroke-miterlimit="2.4"/><path data-mark="first" d="${d}" fill="none" style="stroke:var(--text-2)" stroke-width="${f(sw)}" stroke-linejoin="round"/>` : clear(g, c.mark, o) + `<path data-mark="first" d="${d}" style="fill:${lit ? 'var(--hot)' : 'var(--lume)'}"/>`;
  }
  if (sec && sec.over) v += sec.svg;
  if ((c.state === 'passed' || c.state === 'heard') && c.mark) { const d = marker(g, c.mark, { k: .92 }), sw = 4 * s; v += `<path d="${d}" style="fill:var(--ground);stroke:var(--ground)" stroke-width="${f(2 * g.gap + sw)}" stroke-linejoin="miter" stroke-miterlimit="2.4"/><path d="${d}" fill="none" style="stroke:var(--lume)" stroke-width="${f(sw)}" stroke-linejoin="round"/>`; }

  // 4 what stands in the core
  if (lit && (c.night || back)) v += print('var(--lume)', '');
  else if (lit && wash != null) { const q = nid('w'); v += `<clipPath id="${q}"><path d="${wash}"/></clipPath><g clip-path="url(#${q})">${print(ink, bg)}</g>`; }
  else if (lit) v += print(ink, bg);
  if (open) v += print(still ? 'var(--text-2)' : 'var(--lume)', '');
  if (c.state === 'deaf') v += pic(c.pic, 'solid', g.C[0] + 6 * s, g.C[1] - 68 * s, 104 * s, 'var(--text)');

  // 5 the speed: always the same seat, the same size and the same light. When parked, the seat holds the one start key.
  if (c.speed != null) v += speed(g, c.speed, c.night && live ? 'var(--quiet)' : 'var(--lume)'); else if (c.state !== 'idle' && c.speed === null && !c.bare) v += nospeed(g);
  if (c.state === 'idle') { const d = 2 * g.rs - 2; v += c.deaf ? `<circle cx="${f(g.H[0])}" cy="${f(g.H[1])}" r="${f(g.rs - 5 * s)}" style="fill:var(--key);stroke:var(--text-2)" stroke-width="2.6"/>` : CH.sun(g.H, g.rs - 5 * s);   // Bluetooth is off: Start stays, but the light is in the key that repairs it
    h += `<div class="ch-key" role="button" ${c.deaf ? '' : 'data-bg="#dccb9c"'} data-touch="Start" style="left:${f(g.H[0] - d / 2)}px;top:${f(g.H[1] - d / 2)}px;width:${f(d)}px;height:${f(d)}px;color:var(--${c.deaf ? 'text' : 'ink'});font-weight:600;font-size:${P.small || P.q ? 28 : 36}px">Start</div>`; }

  // 6 words. An alert: one column with one fixed left edge, the pictogram at its right edge. Everything about the app itself (listening, starting, deaf, off) is centred over the dial.
  const [wx, wy, ww] = P.words, al = live ? 'data-alert' : '', inCore = lit && !c.num && !c.big, beside = c.pic && !inCore && !c.big2, nm = [].concat((P.small && c.nameSmall) || c.name || []);
  const off = t => `<div class="t-help is-off">${bell(P.small ? 24 : 28, true)}${t}</div>`, mute = c.muted === 'all' ? `<div class="t-help is-off"><i data-icon="soundoff" data-size="${P.small ? 24 : 28}" style="flex:none"></i>Sound off</div>` : still ? off(`Muted until ${c.until || '5:47'}`) : '';
  if (c.status) {
    const help = c.muted === 'all' ? mute : c.help ? `<div class="t-help">${c.help.replace('Wi-Fi', 'Wi-&#8288;Fi')}</div>` : c.road ? `<div class="t-help">${c.road}</div>` : '';
    h += P.land ? `<div class="ch-say ${P.small ? 'is-small' : ''}" style="left:${wx}px;top:0;height:${2 * g.C[1]}px;width:${ww}px"><div class="t-status">${c.status}</div>${help}</div>` : `<div class="ch-say is-mid" style="left:0;top:${P.say}px;width:${P.w}px"><div class="t-status">${c.status}</div>${help}</div>`;
  }
  if (nm.length) {
    const un = c.second && c.second.muted, room = !c.big2, plus = !room && c.second && !un ? ` <b class="t-plus">+${(c.more || 0) + 1}</b>` : '', line2 = un ? `<div class="ch-un" role="button" aria-label="Unmute ${c.second.name}, ${c.second.side}" data-touch="Unmute ${c.second.name}">${bell(P.small ? 24 : 28, true)}<span>${c.second.name}</span><b>Unmute</b></div>` : c.second && room ? `<div class="t-second"><span>${c.second.name},</span> <span>${c.second.dist} ${c.second.side}</span>${c.more ? ` <b>+${c.more}</b>` : ''}</div>` : '';
    const pc = beside && !((P.small || P.q) && c.lab) && !(P.small && un) ? `<i class="ch-pic" data-icon="${c.pic}" data-mode="${lit ? 'solid' : 'outline'}" data-size="${P.pic}"></i>` : '', third = c.deaf ? `<div class="t-help is-off"><i data-icon="bluetoothoff" data-size="${P.small ? 24 : 28}" style="flex:none"></i>${c.deaf}</div>` : mute || (c.trend && !((c.big2 || P.q) && c.second) && !(c.big2 && P.q) && !P.small && !(P.land && c.second) ? `<div class="t-help">${c.trend}</div>` : '');
    h += `<div class="ch-col ${P.small ? 'is-small' : ''} ${P.q ? 'is-q' : ''} ${c.big2 ? 'fs2' : ''}" style="left:${wx}px;top:${wy}px;width:${ww}px"><div class="ch-lead" ${al}>${pc}${c.lab && P.land ? '<div class="ch-lab in">LAB</div>' : ''}${nm.map(n => `<div class="t-name">${n}</div>`).join('')}${c.side ? `<div class="t-side ${P.small && c.lab ? 'is-tight' : ''}">${plus ? (c.side + plus).replace(/([\d.]+ GHz)(<\/span>)?(.*)$/, '<span>$1$3</span>$2') : c.side}</div>` : ''}${third}</div>${line2}</div>`;
  }
  if (c.lab && !P.land) h += `<div class="ch-lab" style="left:${P.tag[0]}px;top:${P.tag[1]}px">LAB</div>`;

  // 7 keys
  if (!c.bare) { const k = CH.keys(c, P, live); v += k.svg; h += k.html; }
  return `<svg class="ch-svg" width="${P.w}" height="${P.h}" viewBox="0 0 ${P.w} ${P.h}" role="img" aria-label="${CH.say(c)}">${v}</svg>${h}`;
};

/* One spoken sentence per screen, always built from the state, never typed: what, where, how far, muted or sound off, the second one, the speed. */
CH.say = c => {
  const plain = t => [].concat(t || []).join(' ').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').replace(/ ,/g, ',').trim(), U = { ft: 'feet', mi: 'miles' }, far = d => d.replace(/ ft\b/, ' feet').replace(/ mi\b/, ' miles').replace('-', ' to ');
  const sp = c.speed == null ? (c.state === 'idle' ? '' : 'Speed unknown, no GPS.') : `${c.speed} miles per hour.`, o = [];
  if (c.status) o.push(plain(c.status)); if (c.name) o.push([plain(c.name), plain(c.side).toLowerCase(), c.num ? far(`${c.est ? 'about ' : ''}${c.num} ${c.unit}`) : c.big && c.big.length < 3 ? c.big.toUpperCase().split('').join(' ') + ' band' : '', c.muted || c.deaf ? '' : (c.trend || '').toLowerCase()].filter(Boolean).join(', '));
  if (c.help) o.push(plain(c.help)); if (c.deaf) o.push(c.deaf); if (c.muted === 'all') o.push('Sound off'); if (c.muted === 'this') o.push(`Muted until ${c.until || '5:47'}`);
  if (c.second) o.push(`Also ${plain(c.second.name)}, ${far(c.second.dist)}, ${c.second.side}${c.more ? `, and ${c.more} more` : ''}`); if (c.road) o.push(c.road);
  return (o.join('. ') + '. ' + sp).trim();
};

/* One second of the wake as a still picture, for the first page: at rest on the far side, light toward the dart, your speed in the seat. No number: nothing has been measured. */
CH.awake = (C, R, { b = 38, speed = '63' } = {}) => {
  const g = CH.at(...C, R), gl = CH.glow(g), cp = CH.nid('c'), m = { kind: 'point', b }, p0 = CH.toRim(b), v = p => .98 * (1 - CH.ease((CH.away(p, p0) - 12) / 74));
  const L = CH.steps.filter(p => v(p) > .02), d = CH.marker(g, m), lit = L.filter(p => v(p) > .5).map(p => CH.line(g, p, v(p), { to: g.R + 4 })).join('');
  return `<g aria-hidden="true"><defs>${gl.def}<clipPath id="${cp}"><path d="${CH.circ(g.C, g.R)}"/></clipPath></defs>${CH.rim(g)}<g clip-path="url(#${cp})">${CH.plate(g)}${CH.engraving(g, { only: p => v(p) <= .02 })}${CH.buckets(L.map(p => [CH.mix(.55, 1, CH.ease(v(p) * 1.7)), CH.line(g, p, v(p), { to: g.R + 4 })]), 20).map(([o, q]) => `<path d="${q}" fill="${gl.id}" opacity="${CH.f(o)}"/>`).join('')}<clipPath id="${cp}b"><path d="${lit}"/></clipPath><g clip-path="url(#${cp}b)">${CH.brush(g, 1.3)}</g></g><circle cx="${g.H[0]}" cy="${CH.f(g.H[1])}" r="${CH.f(g.rs)}" style="fill:var(--ground)"/>${CH.well(g.H, g.rs, 'var(--lume-out)', 2.4 * g.s, 0, .55)}${CH.clear(g, m)}<path data-mark="first" d="${d}" style="fill:var(--hot)"/>${R < 110 ? '' : CH.speed(g, speed, 'var(--lume)')}</g>`;   // a small picture has no room for words: the seat stays empty, as in the sign
};

/* Police activity somewhere around you. A line carries a bearing; here every line is awake and none more than another: a third light, evenly all around. No plate, no number, no object, no ring. */
CH.area = (g, gl) => `<path d="${CH.steps.map(p => CH.line(g, p, .32, { to: g.R + 4, seat: 12, odd: false })).join('')}" fill="${gl.id}" opacity=".86"/>`;

/* One ear is gone. Nothing is added: the light is out, the engraving is gone but for a few dull stubs, and the rim itself is broken. The loss stands in the middle, where a number would be. */
CH.deaf = g => { const s = g.s; let v = '', d = ''; for (const [a, z] of [[-172, -141], [-113, -72], [-40, -21], [13, 47], [78, 92], [118, 159]]) { const p = x => CH.pol(g.C, g.R + 4.5 * s, x).map(CH.f).join(' '); v += `M${p(a)}A${CH.f(g.R + 4.5 * s)} ${CH.f(g.R + 4.5 * s)} 0 0 1 ${p(z)}`; for (let p = Math.ceil(a / 5) * 5; p <= z; p += 5) { const t = g.dir(p), far = g.ext(t, g.R - 2 * s), near = Math.max(g.rs + 12 * s, far - (p % 10 ? 15 : 30) * s); d += `M${CH.pol(g.H, near, t).map(CH.f).join(' ')}L${CH.pol(g.H, far, t).map(CH.f).join(' ')}`; } } return `<path d="${v}" fill="none" style="stroke:var(--hatch)" stroke-width="${CH.f(2.6 * s)}"/><path d="${d}" style="stroke:var(--hatch)" stroke-width="${CH.f(2.6 * s)}" opacity=".8"/>`; };

/* Keys. Everything that is yours sits in a well: the speed in the seat, Start, Stop, Sound, Menu, Mute this. Everything that is lume comes from the world.
 * On every key of the app, large or small: the SIGN shows how it is now, the WORD says what a press does. Bell + Mute this, crossed bell + Unmute, crossed speaker + Sound on. */
CH.keys = (c, P, live) => {
  const { f, well } = CH; let svg = '', html = ''; const off = c.muted === 'all', on = c.muted === 'this';
  if (c.state === 'idle' && c.deaf) { const [x, y, w, hh] = P.mute, id = CH.nid('m'), t = CH.keys({ state: 'idle', sign: 'deaf' }, P); return { svg: t.svg + `<linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" style="stop-color:var(--lume-in)"/><stop offset=".45" style="stop-color:var(--lume)"/><stop offset="1" style="stop-color:var(--lume-out)"/></linearGradient><rect x="${x}" y="${y}" width="${w}" height="${hh}" rx="${hh / 2}" fill="url(#${id})"/>`, html: t.html + `<div class="ch-key ch-bar" role="button" data-bg="${CH.RIM.day}" data-touch="Turn on Bluetooth" style="left:${x}px;top:${y}px;width:${w}px;height:${hh}px;color:var(--ink)"><span style="font-size:${P.small ? 20 : P.q ? 25 : 28}px">Turn on Bluetooth</span></div>` }; }
  if (c.state === 'idle') return P.land ? CH.rail({ x: P.small ? 564 : 790, w: P.w - (P.small ? 564 : 790), h: P.h }, { active: 'Drive', state: c.sign || 'off' }) : CH.tabs({ w: P.w, y: P.h - (P.q ? 112 : 130) }, { active: 'Drive', state: c.sign || 'off' });
  const face = ([x, y], r) => `<circle cx="${x}" cy="${y}" r="${r}" style="fill:var(--key)"/>` + well([x, y], r, 'var(--well)', 2.4, 0, .5);
  const stop = n => `<svg width="${n}" height="${n}" viewBox="0 0 48 48" style="display:block"><path fill="currentColor" fill-rule="evenodd" d="M11.5 14.5a3 3 0 0 1 3-3h19a3 3 0 0 1 3 3v19a3 3 0 0 1-3 3h-19a3 3 0 0 1-3-3z"/></svg>`;
  const defs = [['Stop', stop(P.small ? 32 : 38)], ['Sound', HK.icon(off ? 'soundoff' : 'sound', { size: P.small ? 30 : 36 })], ['Menu', HK.icon('menu', { size: P.small ? 28 : 33 })]];
  P.keys.forEach((p, i) => { const [t, ic] = defs[i], w = P.land ? (P.small ? 84 : 104) : P.q ? 96 : 108, top = p[1] - P.r - 4, hh = P.land ? (P.small ? 94 : 100) : P.r * 2 + 40;
    svg += face(p, P.r); html += `<div class="ch-key" role="button" aria-label="${t === 'Sound' ? (off ? 'Sound, off' : 'Sound, on') : t}" data-touch="${t}" style="left:${f(p[0] - w / 2)}px;top:${f(top)}px;width:${w}px;height:${f(hh)}px;${i === 1 && off ? 'color:var(--text)' : ''}"><span style="height:${2 * P.r + 8}px;display:flex;align-items:center;flex:none;color:${i === 1 && off ? 'var(--text)' : 'var(--mark)'}">${ic}</span><span class="t-key ${c.big2 ? 'fs2' : ''}">${t}</span></div>`; });
  const bar = ([x, y, w, hh], icon, t, fs) => { const id = CH.nid('m'); svg += `<linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" style="stop-color:var(--well)"/><stop offset="1" style="stop-color:var(--text-2)"/></linearGradient><rect x="${x + 1.2}" y="${y + 1.2}" width="${w - 2.4}" height="${hh - 2.4}" rx="${hh / 2 - 1.2}" style="fill:var(--key)" stroke="url(#${id})" stroke-width="2.4"/>`;
    html += `<div class="ch-key ch-bar" role="button" data-touch="${t}" style="left:${x}px;top:${y}px;width:${w}px;height:${hh}px">${icon || ''}<span style="font-size:${fs}px">${t}</span></div>`; };
  const [mx, my, mw, mh] = P.mute, act = on ? 'Unmute' : 'Mute this', k = c.big2 ? 1.36 : 1;
  const muteKey = (box, fs, n) => bar(box, c.big2 && (P.small || (c.save && !P.save)) ? '' : CH.bell(n, on), act, fs);
  if (c.save && P.save) { // Sentinel R8, sideways: Save signals is a round key of its own at the other end of the screen, under the other thumb. It can never be hit instead of Mute this.
    const [x, y] = P.save, w = P.small ? 104 : 112, n = P.small ? 28 : 33; svg += face([x, y], P.r);
    html += `<div class="ch-key" role="button" aria-label="Save signals" data-touch="Save signals" style="left:${f(x - w / 2)}px;top:${f(y - P.r - 4)}px;width:${w}px;height:${P.r * 2 + (c.big2 ? 62 : 32)}px"><span style="height:${2 * P.r + 8}px;display:flex;align-items:center;flex:none;color:var(--mark)">${HK.icon('save', { size: n })}</span><span class="t-key ${c.big2 ? 'fs2' : ''}" style="text-align:center">${c.big2 ? 'Save<br>signals' : 'Save signals'}</span></div>`;
  } else if (c.save) { // Sentinel R8, upright: the slot holds two keys, 24 apart, each as wide as its words. At large type the words need the room of the signs.
    const fs = Math.round((P.q ? 20 : 22) * (c.big2 ? 1.25 : 1)), n = P.q ? 20 : 26, a = Math.round((mw - 24) * .45), sv = c.big2 ? '' : HK.icon('save', { size: n });
    if (live && !off) muteKey([mx, my, a, mh], fs, n); bar([mx + a + 24, my, mw - 24 - a, mh], sv, 'Save signals', fs);
  }
  if (live && !off && !(c.save && !P.save)) muteKey(P.mute, Math.round((P.small ? 23 : P.q ? 25 : 28) * k), P.small || P.q ? 28 : 34);
  return { svg, html };
};

/* The four tabs of every parked screen. Their edge is the rim of the dial, rolled out: over the tab you are on it is lit, like the rim beside a source. The dart is for bearings and is never used here. */
CH.TABS = [['Drive', 'drive'], ['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']];
CH.logsIcon = n => `<svg width="${n}" height="${n}" viewBox="0 0 48 48" style="display:block"><path fill="currentColor" d="M4 9h7v7H4zM4 20.500h7v7H4zM4 32h7v7H4zM16 9.500h28v6H16zM16 21h20v6H16zM16 32.500h25v6H16z"/></svg>`;
CH.drive = s => 'Drive, ' + { off: 'not listening', calm: 'listening', alert: 'live alert', faint: 'faint or muted alert', deaf: 'Bluetooth is off' }[s || 'off'];
CH.tab = (n, ic, on, { state = 'off', b, m, hot, size = 34, fs = 19 }) => `${n === 'Drive' ? CH.sign(state, size, { b, ...(m ? { m } : {}), hot, color: 'currentColor' }) : n === 'Logs' ? CH.logsIcon(size) : HK.icon(ic, { size })}<span style="font-weight:${on ? 600 : 500};font-size:${fs}px;line-height:${fs + 2}px">${n}</span>`;
CH.tabs = ({ w, y, x = 0 }, { active = 'Drive', ...o } = {}) => {
  const { f } = CH, cw = (w - 24) / 4; let svg = '', html = '';
  CH.TABS.forEach(([n, ic], i) => { const on = n === active, cx = x + 12 + cw * (i + .5);
    if (on) svg += `<path d="M${x} ${y}H${x + w}" style="stroke:var(--well)" stroke-width="2"/><rect x="${f(cx - 30)}" y="${y - 3}" width="60" height="6" rx="2" style="fill:var(--lume)"/>`;
    html += `<div class="ch-key" role="tab" aria-selected="${on}" aria-label="${n === 'Drive' ? CH.drive(o.state) : n}" data-touch="${n}" style="left:${f(cx - cw / 2 + 4)}px;top:${y + 12}px;width:${f(cw - 8)}px;height:76px;gap:5px;justify-content:center;color:var(${on ? '--text' : '--text-2'})">${CH.tab(n, ic, on, o)}</div>`; });
  return { svg, html };
};
CH.rail = ({ x, w, h }, { active = 'Drive', ...o } = {}) => { // sideways: the same edge, upright, on the side of the keys
  const { f } = CH, y0 = 24, ch = (h - y0 - 12) / 4; let svg = `<path d="M${x} 0V${h}" style="stroke:var(--well)" stroke-width="2"/>`, html = '';
  CH.TABS.forEach(([n, ic], i) => { const on = n === active, cy = y0 + ch * (i + .5); if (on) svg += `<rect x="${x - 3}" y="${f(cy - 30)}" width="6" height="60" rx="2" style="fill:var(--lume)"/>`;
    html += `<div class="ch-key" role="tab" aria-selected="${on}" aria-label="${n === 'Drive' ? CH.drive(o.state) : n}" data-touch="${n}" style="left:${x + 6}px;top:${f(cy - ch / 2 + 2)}px;width:${w - 12}px;height:${f(ch - 4)}px;gap:4px;justify-content:center;color:var(${on ? '--text' : '--text-2'})">${CH.tab(n, ic, on, { ...o, size: 32 })}</div>`; });
  return { svg, html };
};

/* The sign: the dial at 24 to 76 px. One disc in every state, only its filling changes. Tab, mini display, widget, notification.
 * The seat is a gate in the lower rim, open to the road behind you: no closed ring ever stands inside a ring, so it can not be read as an eye.
 *   calm = rim, gate and lines | alert = the disc is full of light, the marker of the source in its edge | faint = the same, but only outlines and no hot color | off = bare rim and gate | deaf = broken rim and a cross | area = every line awake, no marker
 * All small dials count bearings from the same seat as the big one: CH.edge gives the marker for a disc of any size.
 *   CH.edge(m, C, R, { t: thickness of a sector, L, w: length and half width of the dart, over: how far it stands out, box: limit of the drawing, free: room for the seat }) -> path */
CH.edge = (m, C, R, { t = 7, L = 15.5, w = 4.7, over = 6, box = null, free = 0 } = {}) => {
  const { pol, poly, spans, K } = CH, arc = (r, a, z) => Array.from({ length: 25 }, (_, i) => pol(C, r, a + (z - a) * i / 24)), seg = (a, z) => poly([...arc(R - t * .45, a, z), ...arc(R + t * .55, z, a)]);
  if (m.kind === 'ring') return Array.from({ length: 12 }, (_, i) => seg(i * 30 - 10.5, i * 30 + 10.5)).join('');
  if (m.kind !== 'point') return spans(m).map(([a, z]) => seg(a, z)).join('');
  const e = K.e / 180 * R, H = [C[0], C[1] + e], u = pol([0, 0], 1, m.b), n = pol([0, 0], 1, m.b + 90), k = -e * u[1], ex = k + Math.sqrt(k * k - e * e + R * R); let tip = Math.max(ex + over, L + e * .9);
  if (box) for (const i of [0, 1]) if (Math.abs(u[i]) > .01) tip = Math.min(tip, ((u[i] > 0 ? box[1] : box[0]) - H[i]) / u[i]);
  if (free) L = Math.min(L, Math.max(12.5, tip - free)); const P = (r, q) => [H[0] + u[0] * r + n[0] * q, H[1] + u[1] * r + n[1] * q]; return poly([P(tip - L, -w), P(tip, 0), P(tip - L, w)]);
};
CH.sign = (state, size, { b = 38, m = { kind: 'point', b }, color = 'currentColor', hot = color } = {}) => {
  const { pol, poly, f, nid } = CH, C = [24, 24], sm = size < 40, id = nid('k'), sw = sm ? 3.7 : 2.9, R = 20 - sw / 2, gx = sm ? 6.6 : 6.4, gy = 31.6, H = [24, 32.4], ext = t => { const k = 8.4 * Math.cos(t * Math.PI / 180); return k + Math.sqrt(k * k - 8.4 ** 2 + 18.6 * 18.6); };
  const foot = f(24 + Math.sqrt(R * R - gx * gx)), body = `M${24 - gx} ${foot}V${gy}A${gx} ${gx} 0 0 1 ${24 + gx} ${gy}V${foot}A${f(R)} ${f(R)} 0 1 0 ${24 - gx} ${foot}Z`, ring = `<path d="${body}" fill="none" stroke="currentColor" stroke-width="${sw}" stroke-linejoin="round"/>`; let v = '';
  if (state === 'calm') { const A = sm ? [0, -46, 46, -88, 88] : [0, -26, 26, -52, 52, -79, 79], w = sm ? 3.3 : 2.6; v = ring + A.map(t => { const a = pol(H, sm ? 12.2 : 11.4, t), z = pol(H, ext(t) - (sm ? 1 : .6), t); return `<path d="M${a.map(f).join(' ')}L${z.map(f).join(' ')}" stroke="currentColor" stroke-width="${w}"/>`; }).join(''); }
  if (state === 'area') v = ring + Array.from({ length: sm ? 12 : 16 }, (_, i) => { const n = sm ? 12 : 16, t = (i + .5) * 360 / n, h = 360 / n * .25, r0 = sm ? 8.4 : 8, p = pol(H, r0, t - h), q = pol(H, ext(t - h), t - h), u = pol(H, ext(t + h), t + h), z = pol(H, r0, t + h); if (CH.away(t, 180) < 62) return ''; return `<path fill="currentColor" d="${poly([p, q, u, z])}"/>`; }).join('');
  if (state === 'off') v = ring;
  if (state === 'deaf') { const p = a => pol(C, R, a).map(f).join(' '); v = [0, 1, 2, 3].map(i => `<path d="M${p(i * 90 + 17)}A${f(R)} ${f(R)} 0 0 1 ${p(i * 90 + 73)}" fill="none" stroke="currentColor" stroke-width="${sw}"/>`).join('') + `<path d="M17.500 17.500 30.500 30.500M30.500 17.500 17.500 30.500" stroke="currentColor" stroke-width="${sm ? 4.4 : 3.8}" stroke-linecap="round"/>`; }
  if (state === 'alert' || state === 'faint') { // the dart stays inside the 48 box, so that Android can not cut it. Close behind you it takes the place of the gate
    const open = state === 'faint', closed = m.kind === 'ring', d = CH.edge(m, C, 18.6, { t: sm ? 7.4 : 6.6, L: sm ? 15.5 : 16.5, w: sm ? 4.9 : 4.6, box: [.6, 47.4], free: 9.6 }), g = sm ? 5.6 : 4.8, back = Math.abs(CH.norm(m.b || 0)) > 128 && m.kind === 'point' || (open && m.kind === 'both') || (m.kind === 'band' && Math.abs(CH.norm(m.b)) > 140) || m.kind === 'with';
    const cut = closed ? `<circle cx="24" cy="24" r="18.6" fill="none" stroke="#000" stroke-width="${sm ? 14 : 12.5}"/>` : `<path d="${d}" fill="#000" stroke="#000" stroke-width="${g}"/>`, gate = closed || back ? '' : `<path d="M${24 - gx - (sm ? -.8 : 0)} 50V${gy}a${gx - (sm ? .8 : 0)} ${gx - (sm ? .8 : 0)} 0 0 1 ${2 * (gx - (sm ? .8 : 0))} 0V50z" fill="#000"/>`;
    v = `<mask id="${id}"><path d="M-6-6H54V54H-6z" fill="#fff"/>${open ? '' : gate}${cut}</mask>` + (open ? (closed ? '' : `<g mask="url(#${id})">${back ? `<circle cx="24" cy="24" r="${f(R)}" fill="none" stroke="currentColor" stroke-width="${sw}"/>` : ring}</g>`) : `<circle cx="24" cy="24" r="20" fill="currentColor" mask="url(#${id})"/>`) + `<path d="${d}" style="fill:${open ? 'currentColor' : hot}"/>`; }
  return `<svg width="${size}" height="${size}" viewBox="0 0 48 48" style="flex:none;display:block;overflow:visible;color:${color}">${v}</svg>`;
};

/* The app icon is the alert screen itself: the whole dial, light on the side of the source, the dart through its edge, the seat as a gate in the lower rim, where you are. The tile is warm, not black, so that it stands on a black home screen.
 *   CH.icon(size, { shape:'round'|'circle'|'square', bg, line, hot, lab, flat }) -> svg. One drawing for all sizes: 22 thick lines that can still be counted at 48 px. flat (themed): 16 lines in one color, wider gaps. lab: a smaller dial over LAB in outlines. */
CH.icon = (size, { shape = 'round', bg = '#2a2010', bg2 = '#120d06', line = '#e6d8b0', hot = '#ff4a1c', lab = false, flat = false, b = 38 } = {}) => {
  const { f, pol, poly, mix, ease, nid } = CH, big = size >= 96, n = flat ? 16 : 22, g = CH.at(...(lab ? [250, 192, 150] : [238, 270, 196])), { C, H, R } = g, st = 360 / n, p0 = CH.toRim(b), gate = g.rs * (flat ? 1 : 1.03); let v = '';
  for (let i = 0; i < n; i++) { // every line is a wedge from the seat to the rim. On the side of the light they nearly touch, on the far side they are thin
    const a = -180 + (i + .5) * st, e = 1 - ease((CH.away(a, p0) - 66) / 62), w = st * mix(flat ? .24 : .17, flat ? .40 : .435, e), tm = g.dir(a), near = g.rs * (flat ? 1.32 : mix(1.34, 1.1, e)); if (CH.away(a, 180) < (flat ? 36 : 29) || (flat && CH.away(a, p0) < 8)) continue;   // in one color the dart takes the place of a line
    const o = []; for (let j = 0; j <= 6; j++) o.push(pol(C, R, a - w + 2 * w * j / 6)); const x = t => tm + ((g.dir(t) - tm + 540) % 360 - 180) * .92; v += poly([...o, pol(H, near, x(a + w)), pol(H, near, x(a - w))]);
  }
  const k = flat ? 1.5 : 1.62, { tip } = CH.reach(b), L = CH.K.dart * k, t = tip + 9 * k, o = t - L, w = L * .27, u = pol([0, 0], g.s, b), z = pol([0, 0], g.s, b + 90), Q = (r, m) => [H[0] + u[0] * r + z[0] * m, H[1] + u[1] * r + z[1] * m], T = poly([Q(o, -w), Q(t, 0), Q(o, w)]);
  const cp = nid('i'), mk = nid('m'), tg = nid('t'), gl = CH.glow(g), day = `--lume:${line};--lume-in:#f1e7ca;--lume-out:#d2c398;--facet:#6a5228;--gleam:#c9a868;--spark:#fff6dc;--line:#dccfa6;--bronze:#8d7850;--brush:#7d5f22`, disc = nid('d');
  const mask = `<mask id="${mk}"><rect width="512" height="512" fill="#fff"/><path d="M${f(H[0] - gate)} 512V${f(H[1])}a${f(gate)} ${f(gate)} 0 0 1 ${f(2 * gate)} 0V512z" fill="#000"/><path d="${T}" fill="#000" stroke="#000" stroke-width="${f(g.s * (flat ? 34 : 24))}" stroke-miterlimit="2.4"/></mask>`;
  const cut = shape === 'round' ? '<rect width="512" height="512" rx="116"/>' : shape === 'circle' ? '<circle cx="256" cy="256" r="256"/>' : '<path d="M0 0H512V512H0z"/>';
  const face = flat ? `<path d="${v}" fill="${line}" mask="url(#${mk})"/>` : `<clipPath id="${disc}"><path d="${CH.circ(C, R)}"/></clipPath><g mask="url(#${mk})"><path d="${CH.circ(C, R)}" fill="#0b0906"/><g clip-path="url(#${disc})">${CH.plate(g, { k: .6 })}<path d="${v}" fill="${gl.id}"/></g></g>`;
  const LAB = 'M0 0H25V65H63V88H0zM76 88 111 0H138L173 88H145L139 71H109L103 88zM116 51H133L124.500 24zM192 0H234C255 0 266 9 266 24 266 33 261 39 253 42 263 45 269 52 269 62 269 79 257 88 235 88H192zM217 20V34H231C237 34 240 32 240 27 240 22 237 20 231 20zM217 53V68H232C239 68 243 65.500 243 60.500 243 55.500 239 53 232 53z';
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 512 512" style="flex:none;display:block;${day}"><defs>${flat ? '' : gl.def}${mask}<radialGradient id="${tg}" cx=".5" cy=".42" r=".72"><stop offset="0" stop-color="${flat ? bg : '#3a2d17'}"/><stop offset=".55" stop-color="${bg}"/><stop offset="1" stop-color="${flat ? bg : bg2}"/></radialGradient><clipPath id="${cp}">${cut}</clipPath></defs><g clip-path="url(#${cp})"><path d="M0 0H512V512H0z" fill="url(#${tg})"/>${face}<path d="${T}" fill="${hot}"/>${lab ? `<path transform="translate(144.500 378) scale(.83)" fill-rule="evenodd" d="${LAB}" fill="${line}"/>` : ''}</g></svg>`;
};
