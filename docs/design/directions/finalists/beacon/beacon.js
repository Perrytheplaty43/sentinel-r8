/* Beacon, the drawing engine. Shared by drive.html, wake.html, proof.html and rest.html, so that one body is drawn everywhere.
 *
 * THE BODY is a cut stone round one fixed seat. The seat holds the picture and the number. The outline is a list of 240 radii round the
 * seat, the first one at the bearing. All forms have the same list, so any form can turn into any other by mixing numbers. On the phone the
 * lists are a ready table, one every 5 degrees per form: nothing is solved while driving.
 *
 * THE RULE: the front of the body is as sharp as the knowledge.
 *   point  two taut edges that meet in a tip    the bearing is known within 15 degrees
 *   cut    the same stone, the tip cut off      only the sector is known
 *   both   cut on both sides                    beside, the side is not known
 *   whole  no front, closed all round           the direction is not known
 *   rest   whole and wide open                  nothing is heard. An alert draws this outline together
 * and the light on its edge is as wide as the doubt.
 * THE SECOND RULE: a body with a fill is heard for sure. A hollow body is weak (light on its front) or you have muted this one (no light at all).
 * THE THIRD RULE: a crossed speaker in a gap of the edge = this alert will not speak, whatever the reason. With all sound off the stone keeps its fill: nobody has seen it yet.
 * Light that is stronger on one side always means "there". Without a source the stone is lit the same all round.
 */
window.BX = (() => {
  const RAD = Math.PI / 180, N = 240, C = [206, 242], AREA = 84000, f = v => +v.toFixed(2);
  const at = (phi, r) => [C[0] + Math.sin(phi * RAD) * r, C[1] - Math.cos(phi * RAD) * r];
  const sub = (a, b) => [a[0] - b[0], a[1] - b[1]], len = a => Math.hypot(a[0], a[1]), unit = a => { const l = len(a); return [a[0] / l, a[1] / l]; }, rot = (u, d) => { const c = Math.cos(d * RAD), s = Math.sin(d * RAD); return [u[0] * c - u[1] * s, u[0] * s + u[1] * c]; };
  const bez = (a, b, c, d, n = 40) => Array.from({ length: n + 1 }, (_, i) => { const k = i / n, m = 1 - k; return [0, 1].map(q => m * m * m * a[q] + 3 * m * m * k * b[q] + 3 * m * k * k * c[q] + k * k * k * d[q]); });

  // MASTERS, one every 45 degrees; the left side is the mirror of the right. Between two masters only the numbers move: no flip, no jump.
  //   R distance of the tip or face; l r u d half width and height of the stone; n squareness; f its flat back, opposite the source;
  //   b1 b2 bow of the clockwise and of the other front edge in degrees (0 = taut), e1 e2 how far round they land; w half width of a cut face
  // Behind you the stone stays wide and nearly square down to its lower edge, and a clearly narrower tip grows out of that flat edge (foot 1: the tip lands 31 degrees beside its middle and runs out into the edge; where that would hit a corner, the taut edge stays): a taper would draw a shield.
  const LEAN = { pl: [0, .12, .06, 1.2], pr: [0, 0, -.06, 1.2], cl: [.28, .06, .06, 2], cr: [.16, .06, -.06, 1.2] }; // room for the unit: flat back, height, side, squareness; point and cut, leaning left and right
  const POINT = {
    0: { R: 202, l: 168, r: 168, u: 100, d: 140, n: 3, f: 138, b1: 1, b2: 1, e1: 4, e2: 4 },
    45: { R: 264, l: 146, r: 156, u: 98, d: 146, n: 3, f: 196, b1: 0, b2: 9, e1: 0, e2: 9 },
    90: { R: 195, l: 150, r: 138, u: 136, d: 136, n: 2.8, f: 148, b1: 4, b2: 4, e1: 6, e2: 6 },
    135: { R: 258, l: 150, r: 156, u: 122, d: 134, n: 3, f: 190, b1: 11, b2: 0, e1: 9, e2: 0 },
    180: { R: 190, l: 156, r: 156, u: 128, d: 124, n: 4, f: 130, b1: 0, b2: 0, e1: 0, e2: 0, foot: 1 } };
  const CUT = {
    0: { R: 186, l: 160, r: 160, u: 100, d: 136, n: 3.6, f: 142, b1: 3, b2: 3, e1: 6, e2: 6, w: 92 },
    45: { R: 200, l: 147, r: 154, u: 110, d: 142, n: 3.3, f: 172, b1: 0, b2: 10, e1: 0, e2: 12, w: 76 },
    90: { R: 192, l: 146, r: 130, u: 128, d: 126, n: 3, f: 146, b1: 3, b2: 3, e1: 6, e2: 6, w: 86 },
    135: { R: 202, l: 148, r: 148, u: 118, d: 136, n: 3, f: 170, b1: 10, b2: 0, e1: 12, e2: 0, w: 82 },
    180: { R: 188, l: 158, r: 158, u: 134, d: 130, n: 2.5, f: 138, b1: 2, b2: 2, e1: 4, e2: 4, w: 118 } };
  POINT.left = LEAN.pl; POINT.right = LEAN.pr; CUT.left = LEAN.cl; CUT.right = LEAN.cr;
  const master = (T, th) => {
    let t = ((th % 360) + 360) % 360; const flip = t > 180; if (flip) t = 360 - t;
    const i = Math.min(3, Math.floor(t / 45)), a = T[i * 45], b = T[(i + 1) * 45], x = t / 45 - i, s = .5 * x + .5 * x * x * (3 - 2 * x), o = {};
    for (const k in { ...a, ...b }) o[k] = (a[k] ?? 0) + ((b[k] ?? 0) - (a[k] ?? 0)) * s;
    // the seat is not symmetrical: the unit sits at its lower right. Where the back of the stone lies there, it gets a fuller corner (grows from 0 at straight ahead and at straight behind)
    const g = Math.sin(t * RAD), [F, D, L, U] = flip ? T.left : T.right; o.f *= 1 + F * g; o.d *= 1 + D * g; if (flip) o.l *= 1 + L * g; else o.r *= 1 + L * g; o.n += U * g;
    return flip ? { ...o, l: o.r, r: o.l, b1: o.b2, b2: o.b1, e1: o.e2, e2: o.e1 } : o;
  };
  const stone0 = (phi, th, k) => { const s = Math.sin(phi * RAD), c = Math.cos(phi * RAD), q = -Math.cos((phi - th) * RAD) / k.f; let r = ((Math.abs(s) / (s > 0 ? k.r : k.l)) ** k.n + (Math.abs(c) / (c > 0 ? k.u : k.d)) ** k.n) ** (-1 / k.n); if (q > 0) r = (r ** -10 + q ** 10) ** -.1; return r; };
  // outline as points, first point = the tip or the middle of the face
  const trace = (form, th, k) => {
    const A = p => at(p, stone0(p, th, k)), dir = [Math.sin(th * RAD), -Math.cos(th * RAD)], per = [-dir[1], dir[0]], cut = form === 'cut';
    const H = (cut ? [1, -1] : [0, 0]).map(q => [C[0] + dir[0] * k.R + per[0] * q * (k.w || 0), C[1] + dir[1] * k.R + per[1] * q * (k.w || 0)]);
    const flank = (sg, h, bow, ext) => {
      const base = unit(sub(C, h)); let best = 0, bv = -1e9; const see = p => { const u = unit(sub(A(th + sg * p), h)), c = (base[0] * u[1] - base[1] * u[0]) * -sg; if (c > bv) { bv = c; best = p; } };
      for (let p = 18; p < 176; p += 2) see(p); const b0 = best; for (let p = b0 - 2; p <= b0 + 2; p += .1) see(p);
      const beside = Math.abs(180 - (((th + sg * 31) % 360) + 360) % 360), ft = (k.foot ?? 0) * Math.max(0, Math.min(1, (46 - beside) / 15)), c1 = .38 + .3 * ft, c2 = .38 - .2 * ft; best += (31 - best) * ft; const ph = th + sg * (best + ext), a = A(ph), t = unit(sub(A(ph + sg), A(ph - sg))), L = len(sub(a, h)), u = rot(unit(sub(a, h)), -bow * sg);
      return { ph, u, Q: bez(h, [h[0] + u[0] * L * c1, h[1] + u[1] * L * c1], [a[0] - t[0] * L * c2, a[1] - t[1] * L * c2], a) };
    };
    const r = flank(1, H[0], k.b1, k.e1), l = flank(-1, H[1], k.b2, k.e2), O = [], ring = []; for (let p = r.ph + 2; p < l.ph + 359; p += 2) ring.push(A(p));
    if (cut) { // the two corners of a face are round: only a true tip is sharp
      const c = 38, z = .6, turn = (h, u, inw) => { const a = [h[0] + u[0] * c, h[1] + u[1] * c], b = [h[0] + inw[0] * c, h[1] + inw[1] * c]; return bez(b, [b[0] + (h[0] - b[0]) * z, b[1] + (h[1] - b[1]) * z], [a[0] + (h[0] - a[0]) * z, a[1] + (h[1] - a[1]) * z], a, 16); }, far = (Q, h) => Q.filter(p => len(sub(p, h)) > c + 1);
      O.push(...turn(H[0], r.u, [-per[0], -per[1]]), ...far(r.Q, H[0]), ...ring, ...far(l.Q, H[1]).reverse(), ...turn(H[1], l.u, per).reverse());
    } else O.push(...r.Q, ...ring, ...l.Q.reverse());
    return O;
  };
  // points -> 240 radii, the first at th
  const radii = (O, th) => {
    const W = O.map(p => [p, (Math.atan2(p[0] - C[0], C[1] - p[1]) / RAD)]), out = new Array(N), dirs = Array.from({ length: N }, (_, i) => (th + i * 360 / N) * RAD);
    for (let i = 0; i < N; i++) { const dx = Math.sin(dirs[i]), dy = -Math.cos(dirs[i]); let best = 0; for (let j = 0; j < W.length; j++) { const a = W[j][0], b = W[(j + 1) % W.length][0], ax = a[0] - C[0], ay = a[1] - C[1], ex = b[0] - a[0], ey = b[1] - a[1], D = dx * ey - dy * ex; if (Math.abs(D) < 1e-9) continue; const t = (ax * ey - ay * ex) / D, s = (ax * dy - ay * dx) / D; if (t > 0 && s >= -1e-6 && s <= 1 + 1e-6 && t > best) best = t; } out[i] = best; }
    return out;
  };
  // where a corner meets a flank the bend runs over a few degrees instead of one point. A true tip stays sharp
  const soften = (r, tip, sg = 2.6) => { const K = 11, w = Array.from({ length: 2 * K + 1 }, (_, i) => Math.exp(-((i - K) ** 2) / (2 * sg * sg))), W = w.reduce((a, b) => a + b); return r.map((q, i) => { let s = 0; for (let j = -K; j <= K; j++) s += w[j + K] * r[(i + j + N) % N]; const e = tip ? Math.max(0, Math.min(1, (Math.min(i, N - i) - 3) / 14)) : 1; return q + (s / W - q) * e; }); };
  const areaOf = r => { let A = 0; for (let i = 0; i < N; i++) A += r[i] * r[(i + 1) % N]; return A * Math.sin(2 * Math.PI / N) / 2; };
  const cache = new Map();
  const HALF = { point: 15, both: 30, whole: 180, rest: 180 }, OPEN = { a: 187, u: 190, d: 206, n: 2.75 }; // OPEN: the stone at rest
  // body(form, dir, { half, v, reach, area }): half = half of the known sector in degrees; v = room above and below the seat (sideways there is less); reach = longest tip
  const body = (form, dir = 0, { half, v = 999, reach = 999, area = AREA } = {}) => {
    dir = Math.round(dir / 5) * 5; const key = [form, dir, v, reach, area].join(); let r = cache.get(key);
    if (!r) {
      const solve = make => { let lo = .8, hi = 1.25, m = 1, q; for (let i = 0; i < 14; i++) { m = (lo + hi) / 2; q = make(m); areaOf(q) > area ? hi = m : lo = m; } return q; };
      if (form === 'whole') r = solve(m => Array.from({ length: N }, (_, i) => { const p = (dir + i * 360 / N) * RAD; return m * ((Math.abs(Math.sin(p)) / 163) ** 2.5 + (Math.abs(Math.cos(p)) / (Math.cos(p) > 0 ? 143 : 137)) ** 2.5) ** (-1 / 2.5); }));
      else if (form === 'rest') r = Array.from({ length: N }, (_, i) => { const p = (dir + i * 360 / N) * RAD, s = Math.sin(p), c = Math.cos(p); return ((Math.abs(s) / OPEN.a) ** OPEN.n + (Math.abs(c) / (c > 0 ? OPEN.u : OPEN.d)) ** OPEN.n) ** (-1 / OPEN.n); });
      else if (form === 'both') r = solve(m => { const c = 127 * m; return Array.from({ length: N }, (_, i) => { const p = (dir + i * 360 / N) * RAD, s = Math.abs(Math.sin(p)), k = Math.abs(Math.cos(p)); return ((s / (178 + 6 * m)) ** 5 + (k / (c * (1.05 - .1 * s * s))) ** 5) ** (-1 / 5); }); });
      else { const M = master(form === 'cut' ? CUT : POINT, dir), co = Math.abs(Math.cos(dir * RAD)), si = Math.abs(Math.sin(dir * RAD)); M.R = Math.min(M.R, reach); if (co > .3) M.R = Math.min(M.R, v / co); if (si > .3) M.R = Math.min(M.R, (196 - (M.w ? (M.w - 8) * co : 0)) / si); r = solve(m => soften(radii(trace(form, dir, { ...M, l: M.l * m, r: M.r * m, u: M.u * m, d: M.d * m, f: M.f * m }), dir), form === 'point')); }
      cache.set(key, r);
    }
    return shape(r, dir, form, half ?? HALF[form] ?? (Math.abs(Math.sin(dir * RAD)) < .35 ? 55 : 37.5));
  };
  const shape = (r, dir, form, half) => {
    const P = r.map((q, i) => at(dir + i * 360 / N, q)), xs = P.map(p => p[0]), ys = P.map(p => p[1]);
    // how much a step inwards along the edge normal costs on the radius
    const slant = P.map((p, i) => { const g = (a, b) => { const e = unit(sub(b, a)), q = unit(sub(p, C)); return Math.abs(e[0] * q[1] - e[1] * q[0]); }, a = g(P[(i + N - 1) % N], p), b = g(p, P[(i + 1) % N]); return Math.max(.42, Math.min(a, b)); });
    const heads = form === 'both' ? [90, 270] : form === 'whole' || form === 'rest' ? [] : [dir];
    return { r, dir, form, half, P, slant, heads, box: [Math.min(...xs), Math.min(...ys), Math.max(...xs), Math.max(...ys)], tip: P[0], area: areaOf(r), d: line(P) };
  };
  const mix = (a, b, t, dir = b.dir) => shape(a.r.map((v, i) => { const q = b.r[i]; return v + (q - v) * t; }), dir, b.form, 180 + (b.half - 180) * Math.min(1, t));
  const line = P => 'M' + P.map(p => f(p[0]) + ' ' + f(p[1])).join('L') + 'Z';
  // a step inwards, square to the edge. At a tip the two edges meet in a mitre
  const inset = (b, w) => {
    const P = b.P, n = N, Q = [], tip = b.form === 'point'; let u1, u2, half = 0, g0 = 0;
    if (tip) { u1 = unit(sub(P[1], P[0])); u2 = unit(sub(P[n - 1], P[0])); half = Math.acos(Math.max(-1, Math.min(1, u1[0] * u2[0] + u1[1] * u2[1]))) / 2; const run = P.slice(0, 60).map(p => len(sub(p, P[0]))); g0 = w(0); for (let q = 0; q < 6; q++) { const L = g0 / Math.tan(half), j = run.findIndex(v => v >= L), t = j < 1 ? 0 : (L - run[j - 1]) / (run[j] - run[j - 1]); g0 = j < 1 ? w(0) : w(j - 1) + (w(j) - w(j - 1)) * t; } }
    for (let i = 0; i < n; i++) {
      const g = w(i);
      if (tip && i === 0) { const m = unit([u1[0] + u2[0], u1[1] + u2[1]]), k = g0 / Math.sin(half); Q.push([P[0][0] + m[0] * k, P[0][1] + m[1] * k]); continue; }
      if (tip && Math.min(i, n - i) < 60 && len(sub(P[i], P[0])) < g0 / Math.tan(half)) continue;
      const a = tip && i === 1 ? P[1] : P[(i + n - 1) % n], c = tip && i === n - 1 ? P[n - 1] : P[(i + 1) % n], e = unit(sub(c, a)); Q.push([P[i][0] - e[1] * g, P[i][1] + e[0] * g]);
    }
    return Q;
  };
  // a band along the edge, from the edge to depth w(i). One filled path. THE THREAD is made of this.
  const band = (b, w) => b.d + line(inset(b, w).reverse());
  // a fine line that repeats the outline inside it: the same path, scaled by k about the point o, t(i) dp wide. Its ends run out to nothing
  const echo = (b, k, t, o = C) => { const q = (i, d) => { const p = b.P[i], x = o[0] + (p[0] - o[0]) * k, y = o[1] + (p[1] - o[1]) * k, r = unit([x - C[0], y - C[1]]); return [x - r[0] * d, y - r[1] * d]; }; return line(b.P.map((_, i) => q(i, 0))) + line(b.P.map((_, i) => q(i, t(i))).reverse()); };

  // THE FIGURES. One nib on a 47.6 x 100 cell: bars 17.5, stems 20.3 after the stretch. Tabular. 6 and 9 are open. Letters only for what the app can say in this place: NEAR, Ka, K, X, Ku, LASER.
  const NIB = 17.5, SX = 1.16, SLIM = .93, S = d => `<path d="${d}" fill="none" stroke="currentColor" stroke-width="${NIB}" stroke-miterlimit="6"/>`, Fl = d => `<path d="${d}" fill="currentColor" fill-rule="evenodd"/>`;
  const six = 'M41.500 8.750H36.500C17.500 8.750 8.750 27 8.750 62C8.750 82.500 13.500 91.250 23.900 91.250S38.900 82.500 38.900 66.500S33.900 43.500 24.600 43.500C16 43.500 10 49.500 8.900 60';
  const DG = {
    0: S('M8.750 36C8.750 17 13.300 8.750 23.800 8.750S38.850 17 38.850 36V64C38.850 83 34.300 91.250 23.800 91.250S8.750 83 8.750 64Z'),
    1: Fl('M38 0V100H20.500V25L5 32.500V14L23 0Z'),
    2: S('M8.750 35V30.500C8.750 15.800 13.500 8.750 23.800 8.750S38.850 15.500 38.850 28C38.850 40.500 31 51.500 21.500 64.500C13 76 9.300 83 9 91.250H47.600'),
    3: S('M8.750 33V29.500C8.750 15.500 13.500 8.750 23.500 8.750S37.600 15.500 37.600 27C37.600 39.500 32 46.200 20 46.200H15M20 46.200C33 46.200 38.850 53.500 38.850 67.500C38.850 83.500 34 91.250 23.800 91.250S8.750 84.500 8.750 70V66'),
    4: Fl('M19 0H40.500V62H48V79H40.500V100H23V79H-.500V63.500ZM23 62V28L13.800 62Z'),
    5: Fl('M4 0H46.500V17.500H20.500L19 52H2Z') + S('M12 45C15.500 40.500 19.500 38.500 24.500 38.500C34.500 38.500 38.850 46.500 38.850 61V65C38.850 83 34 91.250 23.800 91.250S8.750 84.500 8.750 71V67.500'),
    6: S(six), 7: Fl('M0 0H47.600V15.500C36.500 40 29.500 68 28.500 100H10.500C11.500 70 19 42 29.500 17.500H0Z'),
    8: S('M23.800 46.500C13.800 46.500 10.200 39 10.200 27.500S14 8.750 23.800 8.750S37.400 16 37.400 27.500S33.800 46.500 23.800 46.500C13 46.500 8.750 55 8.750 69S13.200 91.250 23.800 91.250S38.850 83 38.850 69S34.600 46.500 23.800 46.500Z'),
    9: `<g transform="rotate(180 23.8 50)">${S(six)}</g>`, '.': Fl('M0 80H18V100H0Z'), '~': '<path d="M7 62C7 49 12 43 18.500 43C27.500 43 30 58 38.500 58C45 58 48.500 52 48.500 40" fill="none" stroke="currentColor" stroke-width="15"/>',
    N: Fl('M0 0H19L31 50V0H47.600V100H29.500L16.600 47V100H0Z'), E: Fl('M2 0H45V17.500H19.500V40.500H41V57.500H19.500V82.500H45.500V100H2Z'), A: Fl('M14.500 0H33.100L48.600 100H30.800L28.700 81.500H18.500L16.400 100H-1ZM20.300 65H27L23.700 32Z'),
    R: Fl('M2 0H25C40 0 46.500 9 46.500 29C46.500 43 43 51 36 55L48.500 100H30L19.500 58V100H2ZM19.500 16.500V43H24C28 43 29.200 38 29.200 29.500S28 16.500 24 16.500Z'), K: Fl('M2 0H19.500V39L30.500 0H48.500L33.500 46L49.500 100H31L19.500 58V100H2Z'), X: Fl('M0 0H18.500L24 28L29.500 0H47.600L33.500 48.500L48.600 100H30L23.800 70L17.600 100H-1L14.200 48.500Z'),
    L: Fl('M2 0H19.500V82.500H46V100H2Z'), B: Fl('M2 0H26C40 0 46 8.500 46 25C46 36.500 43 44.500 35.500 48C44 51 48 59.500 48 72C48 91 41 100 26.500 100H2ZM19.500 16.500V41H24.500C28 41 29.200 37 29.200 28.500S28 16.500 24.500 16.500ZM19.500 56.500V83.500H25C29 83.500 30.500 79.500 30.500 70S29 56.500 25 56.500Z'), S: S('M38.850 31V29C38.850 15 34 8.750 23.800 8.750S8.750 15 8.750 26.500C8.750 38 14 42.500 24 48.500C34 54.500 38.850 60 38.850 72.500C38.850 85 34 91.250 23.800 91.250S8.750 85 8.750 71V68'),
    a: S('M10.500 47C10.500 38.500 15 35.750 23 35.750C32.500 35.750 37.500 40 37.500 51V100M37.500 60.500C33 59.500 29.500 59.500 25 60.300C14.500 62 9.200 66.500 9.200 77C9.200 86.500 13.500 91.750 21 91.750C31 91.750 37.500 85 37.500 73'), u: S('M8.750 27V75C8.750 86.500 12.500 91.250 20.500 91.250C31 91.250 37.500 84 37.500 70M37.500 27V100'),
  };
  let uid = 0; const W1 = c => c === '.' ? 18 : c === '~' ? 52 : 47.6, GAP = 5.2;
  const width = (t, h, sx = SX) => ([...String(t)].reduce((s, c) => s + W1(c) + GAP, 0) - GAP) * sx * h / 100;
  // figures(text, h, { x, y, anchor, sx }) : x, y = baseline. Colour = currentColor. Four figures are drawn slimmer (SLIM), never lower
  const figures = (text, h, { x = 0, y = 0, anchor = 'start', sx: wide = SX } = {}) => {
    const s = h / 100, sx = s * wide; let w = 0; const parts = [...String(text)].map(c => { const o = w; w += W1(c) + GAP; return [c, o]; }); w -= GAP;
    const W = w * sx, x0 = anchor === 'middle' ? x - W / 2 : anchor === 'end' ? x - W : x, id = 'fg' + ++uid;
    return { w: W, x0, x1: x0 + W, svg: `<g transform="translate(${f(x0)} ${f(y - h)}) scale(${sx.toFixed(4)} ${s.toFixed(4)})"><clipPath id="${id}"><rect x="-4" y="0" width="${w + 8}" height="100"/></clipPath><g clip-path="url(#${id})">${parts.map(([c, o]) => `<g transform="translate(${f(o)} 0)">${DG[c] ?? ''}</g>`).join('')}</g></g>` };
  };
  return { C, N, AREA, OPEN, SX, SLIM, body, shape, mix, inset, band, echo, line, figures, width, f, RAD, at, areaOf, id: () => 'b' + ++uid };
})();

/* THE MATERIAL. Flat fills and filled lines: no blur, no filter, no shader. All in seat coordinates (the 412 dp portrait screen).
 *   One stone = copies of its own outline, each one smaller, laid on top of each other like the steps of a canyon.
 *   still    nothing heard     wide open, mostly black: twelve steps, each turned a little further than the one before. The outer lines are bronze at half light, only the
 *                              innermost are embers. In the corner of the eye it is one small light, not a turning wheel. The same from all sides: no direction
 *   lit      an alert          the stone is drawn together, the turn is gone, all steps point at the source; the light is at the surface
 *   hollow   weak or muted     no fill. Weak: light on the front. Muted: no light at all, and the crossed speaker sits in a gap of the edge. All sound off: lit, with the same speaker in the same gap
 *   cold     parked, passed    the folds in ash, no heat
 *   deaf     cannot hear       the folds are gone, the stone is filled with hatching on every side
 *   haze     somewhere here    wide open, evenly warm, and its edge runs out softly: no line, no middle, no side
 */
Object.assign(BX, (() => {
  const { id, f, C, N, band, echo, line, inset, body, mix, RAD } = BX, v = n => n[0] === '#' || n.includes('(') ? n : `var(--${n})`;
  const stops = s => s.map(([o, c, a = 1]) => `<stop offset="${f(o)}" style="stop-color:${v(c)}"${a === 1 ? '' : ` stop-opacity="${f(a)}"`}/>`).join('');
  const lin = (i, s, a, b) => `<linearGradient id="${i}" gradientUnits="userSpaceOnUse" x1="${f(a[0])}" y1="${f(a[1])}" x2="${f(b[0])}" y2="${f(b[1])}">${stops(s)}</linearGradient>`;
  const ang = (b, i) => b.dir + i * 360 / N, dist = (a, c) => Math.abs(((a - c + 540) % 360 + 360) % 360 - 180), cl = x => Math.max(0, Math.min(1, x)), ease = x => x * x * (3 - 2 * x);
  // light on the known sector, measured along the edge: full in its middle, a clean taper to its ends. k: how far past the sector it runs out
  const run = b => b.S ??= (() => { const S = [0]; for (let i = 0; i < N; i++) S.push(S[i] + Math.hypot(b.P[(i + 1) % N][0] - b.P[i][0], b.P[(i + 1) % N][1] - b.P[i][1])); return S; })();
  const front = (b, w, k = 1.3) => {
    if (!b.heads.length) return () => w; const S = run(b), L = S[N], reach = (b.half * k + (b.form === 'point' ? 6 : 0)) / 1.5, H = b.heads.map(h => { const i = Math.round((((h - b.dir) % 360 + 360) % 360) / 1.5) % N, end = q => { const j = i + q * Math.round(reach), a = S[((j % N) + N) % N] + Math.floor(j / N) * L; return Math.abs(a - S[i]); }; return [i, end(1), end(-1)]; });
    return i => Math.max(...H.map(([h, e1, e2]) => { let d = S[i] - S[h]; if (d > L / 2) d -= L; if (d < -L / 2) d += L; const x = 1 - Math.abs(d) / (d >= 0 ? e1 : e2); return x <= 0 ? 0 : w * (b.form === 'point' ? x : ease(Math.min(1, x * 1.7))); }));
  };
  const rear = (b, w) => i => { const d = Math.min(...b.heads.map(h => dist(ang(b, i), h))), e = b.form === 'both' ? 90 : 180, s = b.form === 'both' ? 45 : 95; return w * Math.max(0, Math.cos(Math.PI / 2 * Math.min(1, (e - d) / s))) ** 1.1; };
  // lines that repeat the lit edge inside the body, like an echo. run 0..1 moves them one step outwards (the pulse)
  const lines = (b, { n = 4, first = b.form === 'point' ? .145 : .1, step = .05, c = 'edge-hi', w = 1.9, a = .8, run = 0 } = {}) => Array.from({ length: n }, (_, k) => { const q = front(b, w, b.form === 'point' ? 1.8 : 1.4), j = k - run, o = a * (1 - (k + (1 - run) * .4) / (n + .2)) * (k === 0 ? 1 - run * .85 : 1); return `<path d="${echo(b, 1 - first - j * step - j * j * .006, q)}" fill="${v(c)}" opacity="${f(Math.max(0, o))}"/>`; }).join('');
  const RIM = { point: 19, cut: 12, both: 12, whole: 8, rest: 8 };
  // a colour of a ramp of named stops, t 0..1
  const mixv = (a, b, t) => t <= .001 ? v(a) : t >= .999 ? v(b) : `color-mix(in srgb, ${v(a)}, ${v(b)} ${f(t * 100)}%)`;
  const ramp = (S, t) => { t = cl(t); let i = 0; while (i < S.length - 2 && t > S[i + 1][0]) i++; return mixv(S[i][1], S[i + 1][1], (t - S[i][0]) / (S[i + 1][0] - S[i][0])); };
  const HEAT = [[0, 'heat-0'], [.3, 'heat-0'], [.55, 'heat-1'], [.74, 'heat-2'], [.9, 'heat-3'], [.96, 'heat-4'], [1, 'heat-5']], COLD = [[0, 'cool-3'], [.5, 'cool-2'], [1, 'cool-1']];
  const WIRE = [[0, 'wire-0'], [.08, 'wire-1'], [.4, 'wire-2'], [.7, 'wire-0'], [.86, 'wire-4'], [.94, 'wire-3'], [1, 'heat-5']], BARE = [[0, 'bone'], [.1, 'ash'], [.6, 'cool-0'], [1, 'cool-0']];
  const LIT = [[0, 'body-lo'], [.14, 'body'], [.3, 'body-hi'], [.48, 'core'], [1, 'core']];
  const STEPS = 12, TURN = -56, END = .06, HAIR = [.7, 5.2], SOURCE = [0, 28];     // number of steps; turn of the innermost; its size; where the steps of a lit stone run to
  // the four corners carry the light: the same from all sides
  const lobes = (b, lo, hi, p = 2.2) => i => lo + (hi - lo) * Math.abs(Math.sin(2 * (ang(b, i) - (b.lean ?? 0)) * RAD)) ** p;
  // still: n copies of the outline b, folded. Towards the middle they become an even rounded square, so that no fold crosses the next one.
  // bent 1 = the full turn, 0 = straight. hair = width of a line on the sides and at the corners
  const SEED = (() => { const P = Array.from({ length: N }, (_, i) => { const p = i * 360 / N * RAD; return ((Math.abs(Math.sin(p)) / 186) ** 3.3 + (Math.abs(Math.cos(p)) / 186) ** 3.3) ** (-1 / 3.3); }); return { r: P }; })();
  const still = (b, { n = STEPS, end = END, turn = TURN, ramp: R = HEAT, wire = WIRE, hair = HAIR, skin = [2.3, 3.6], bent = 1, heat = 1, wires = 1, from = 0, to = [0, 5], slow = .45, gap = 0 } = {}) => {
    const shift = Math.round(b.dir / 1.5); let o = ''; for (let j = from; j < n; j++) {
      const t = j / (n - 1), k = j ? 1 - gap - (1 - end - gap) * t : 1, a = turn * (t * (1 - slow) + t * t * slow) * bent, h = j ? hair : skin, e = ease(cl(t * 1.7)) * bent, q = e < .01 ? b : BX.shape(b.r.map((v, i) => v + (SEED.r[(i + shift + N) % N] - v) * e), b.dir, 'rest', 180);
      o += `<g${j ? ` transform="translate(${f(C[0] + to[0] * (1 - k))} ${f(C[1] + to[1] * (1 - k))}) rotate(${f(a)}) scale(${k.toFixed(4)}) translate(${-C[0]} ${-C[1]})"` : ''}><path d="${q.d}" fill="${ramp(R, t * heat)}"/>${h[1] ? `<path d="${band(q, lobes(q, h[0] / k, h[1] * (j ? 1 - .72 * t * t : 1) / k, j ? 2.4 : 1.6))}" fill="${ramp(wire, t)}"${wires < 1 ? ` opacity="${f(wires)}"` : ''}/>` : ''}</g>`;
    } return `<g>${o}</g>`;
  };
  const cold = (b, o = {}) => still(b, { ramp: COLD, wire: BARE, hair: [.6, 2.1], skin: [3, 4.6], ...o });
  const halo = (b, a = 1) => a > .01 ? Array.from({ length: 18 }, (_, k) => `<path d="${b.d}" fill="none" stroke="var(--halo)" stroke-width="${f(3 + k * 2.4 + k * k * .16)}" stroke-linejoin="round" opacity="${((.03 - k * .00155) * a).toFixed(4)}"/>`).join('') : '';
  // lit: a woken stone. Fill in flat steps, brightest behind the picture and the number
  const surface = (b, n = 14, bent = 0) => Array.from({ length: n }, (_, j) => { const t = j / (n - 1), k = 1 - .64 * t; return `<path d="${b.d}" fill="${ramp(LIT, t)}"${j ? ` transform="translate(${f(C[0] + SOURCE[0] * (1 - k))} ${f(C[1] + SOURCE[1] * (1 - k))}) rotate(${f(TURN * t * bent)}) scale(${k.toFixed(4)}) translate(${-C[0]} ${-C[1]})"` : ''}/>`; }).join('');
  // mute 1 = it will not speak (all sound is off): the same stone, a corner taken out of it, the crossed speaker in the gap. seam: at night a thin closed edge, by day nothing
  const lit = (b, { glow = 1, rim = RIM[b.form], pulse = null, hair = 4, back = 8, p = 1, mute = 0 } = {}) => {
    const swell = pulse === null ? 0 : Math.sin(Math.PI * pulse) ** 2; if (mute) return gapped(b, lit(b, { glow, rim, hair, back, p }), { gap: 38, s: 52 });
    return `<g>${halo(b, glow)}${surface(b)}${b.heads.length && back ? `<path d="${band(b, rear(b, b.form === 'both' ? back / 2 : back))}" fill="var(--shade)"/>` : ''}<path d="${band(b, () => 2.6)}" fill="var(--seam)"/>${lines(b, { n: hair, run: swell * .9, a: .8 * p })}<path d="${band(b, front(b, rim * (1 + swell)))}" fill="var(--edge-hi)"/></g>`;
  };
  // hollow and weak: an edge all round, light on the front
  const hollow = (b, { edge = 'edge-lo', w = 3, rim = 8, c = 'where', fill = 'none' } = {}) => `<g><path d="${b.d}" fill="${fill}"/><path d="${band(b, () => w)}" fill="${v(edge)}"/>${rim ? `<path d="${band(b, front(b, rim))}" fill="${v(c)}"/>` : ''}</g>`;
  // hollow and muted: the light is out. The edge opens at an upper corner away from the source, the crossed speaker sits in the gap
  const plug = b => { const D = [-50, 50].map(a => [dist(a, b.dir), a]); return D[0][0] >= 62 || D[0][0] > D[1][0] ? -50 : 50; };
  const spot = b => { const a = plug(b), p = b.P[Math.round((((a - b.dir) % 360 + 360) % 360) / 1.5) % N]; return [p[0] + (a < 0 ? 2 : 0), p[1]]; };
  const gapped = (b, m, { s = 54, gap = 40 } = {}) => { const [x, y] = spot(b), g = id(); return `<g><defs><mask id="${g}" maskUnits="userSpaceOnUse" x="-60" y="-60" width="560" height="640"><rect x="-60" y="-60" width="560" height="640" fill="#fff"/><circle cx="${f(x)}" cy="${f(y)}" r="${gap}" fill="#000"/></mask></defs><g mask="url(#${g})">${m}</g></g><g style="color:var(--ivory)">${pic('soundoff', x, y, s)}</g>`; };
  const silent = (b, { w = 4, front: q = 15 } = {}) => { const o = b.heads.length ? front(b, q) : () => 0; return gapped(b, `<path d="${band(b, k => Math.max(w, o(k)))}" fill="var(--hush)"/>`); };
  // deaf: hatched on every side, the edge broken at even gaps, a clear middle for the sign of what is lost. The hatching runs through the middle of the stone, so it is the same on both sides
  const deaf = (b, { hole = .5, pitch = 22.6, bar = 8.4, gaps = 12, c = 'ash' } = {}) => {
    const g = id(), S = run(b), L = S[N], In = inset(b, () => 5), spot = s => { s = ((s % L) + L) % L; let i = S.findIndex(v => v > s) - 1; const k = (s - S[i]) / (S[i + 1] - S[i]), m = (A, q) => A[i][q] + (A[(i + 1) % N][q] - A[i][q]) * k; return [[m(b.P, 0), m(b.P, 1)], [m(In, 0), m(In, 1)]]; }, seg = Array.from({ length: gaps }, (_, q) => { const D = L / gaps, I = Array.from({ length: 25 }, (_, i) => spot(D * (q + .13 + .74 * i / 24))); return line([...I.map(p => p[0]), ...I.map(p => p[1]).reverse()]); }).join(''), core = `translate(${C[0]} ${C[1] + 6}) scale(${hole}) translate(${-C[0]} ${-C[1] - 6})`;
    return `<g><defs><clipPath id="${g}o"><path d="${line(inset(b, () => 13))}"/></clipPath><mask id="${g}m" maskUnits="userSpaceOnUse" x="0" y="0" width="412" height="520"><rect width="412" height="520" fill="#fff"/><path d="${b.d}" transform="${core}" fill="#000"/></mask></defs><path d="${seg}" fill="${v(c)}"/><g clip-path="url(#${g}o)"><g mask="url(#${g}m)"><g transform="translate(${C[0]} ${C[1] + 6}) rotate(38)">${Array.from({ length: 17 }, (_, i) => `<rect x="${f((i - 8) * pitch - bar / 2)}" y="-330" width="${bar}" height="660" fill="${v(c)}"/>`).join('')}</g></g></g></g>`;
  };
  // haze: the open stone, evenly warm. No line anywhere: flat steps run out to black over a wide edge, so it has a size but no border. No middle, no side
  const haze = (b, { n = 26, out = 1.07, core = .64, c = 'haze' } = {}) => `<g>${Array.from({ length: n }, (_, j) => { const t = (j + 1) / n, k = out - (out - core) * (j / (n - 1)); return `<path d="${b.d}" fill="color-mix(in srgb, #000, var(--${c}) ${f(100 * ease(t))}%)" transform="translate(${C[0]} ${C[1] + 8}) scale(${k.toFixed(4)}) translate(${-C[0]} ${-C[1] - 8})"/>`; }).join('')}</g>`;
  // crest: a crescent of light on the edge, its middle at phi, gone after `spread` degrees. THE THREAD
  const crest = (b, { phi = 180, spread = 74, w = 13, p = .8 } = {}) => i => w * Math.max(0, Math.cos(Math.min(1, dist(ang(b, i), phi) / spread) * Math.PI / 2)) ** p;
  // the car of the shared family. radio: two waves over its roof, the same to both sides. The picture says what it is; only the stone says where
  const CAR = () => HK.G.patrol.solid.match(/ d="([^"]*)"/)[1].split(/(?<=z)(?=M)/i).slice(0, 4).join('');
  const car = (x, y, s, radio = 1) => { const small = s < 48, A = (r, a) => `M${f(24 - r * Math.sin(a))} ${f(32 - r * Math.cos(a))}A${r} ${r} 0 0 1 ${f(24 + r * Math.sin(a))} ${f(32 - r * Math.cos(a))}`, k = radio ? .84 : 1.2; return `<svg x="${f(x - s / 2)}" y="${f(y - s / 2)}" width="${f(s)}" height="${f(s)}" viewBox="0 0 48 48"><g transform="translate(24 ${radio ? 35.6 : 24}) scale(${k}) translate(-20.900 -31.800)"><path fill="currentColor" fill-rule="evenodd" d="${CAR()}"/></g>${radio ? `<path d="${A(16.4, .82)}${A(small ? 25 : 24, .86)}" fill="none" stroke="currentColor" stroke-width="${small ? 4.6 : 3.8}" stroke-linecap="round"/>` : ''}</svg>`; };
  // a picture from the shared family, placed by its centre
  const pic = (kind, x, y, s, mode = 'solid') => kind === 'patrol' ? car(x, y, s) : kind === 'car' ? car(x, y, s, 0) : `<svg x="${f(x - s / 2)}" y="${f(y - s / 2)}" width="${f(s)}" height="${f(s)}" viewBox="0 0 48 48">${HK.glyph(kind, s < 48 ? mode + '24' : mode)}</svg>`; // under 48 dp the drawing made for small sizes
  // a whole stone drawn into a box: its longer side becomes `size`, its box is centred on x, y
  const fit = (b, m, x, y, size) => { const [a, t, r, l] = b.box; return `<g transform="translate(${f(x)} ${f(y)}) scale(${(size / Math.max(r - a, l - t)).toFixed(4)}) translate(${f(-(a + r) / 2)} ${f(-(t + l) / 2)})">${m}</g>`; };
  return { stops, lin, front, lines, lit, surface, crest, still, cold, halo, hollow, silent, deaf, haze, pic, car, dist, ang, cl, ease, fit, ramp, LIT, spot };
})());

/* THE PARTS of a driving screen. */
Object.assign(BX, (() => {
  const { figures, f, C, N, RAD, SX, SLIM, body, pic, lit, hollow, silent, line, band, front, width } = BX;
  const art = (w, h, s) => `<svg class="art" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" aria-hidden="true">${s}</svg>`;
  const w = (cls, x, y, text, o = '') => `<p class="w ${cls}" style="left:${f(x)}px;top:${f(y)}px;${o}"${/what|where|unit|say/.test(cls) ? ' data-alert' : ''}>${text}</p>`;
  // one spoken sentence for everything inside; the single words and figures are not read. live: said by itself when it changes
  const spoken = (sentence, html, live = 1) => `<div role="img"${live ? ' aria-live="polite"' : ''} aria-label="${sentence}">${html}</div>`;
  // speed: one seat, one size per screen size, mph on its baseline. It steps back to ash while something is heard, it never moves
  const speed = (n, { x = 24, y = 720, h = 80, W = 412, H = 915, u = 27, quiet = 0 } = {}) => { const d = figures(n, h, { x, y }); return spoken(`${n} miles per hour`, `<svg class="art" width="${W}" height="${H}" style="color:var(--${quiet ? 'ash' : 'ivory'})">${d.svg}</svg>` + w('help', Math.round(d.x1 + 9), y - u * .82, 'mph', `font-size:${u}px`), 0); };
  const key = (icon, label, { cls = '', touch = label, s = 40, style = '', attr = '' } = {}) => `<button class="key ${cls}" data-touch="${touch.replace(/<br>/g, ' ')}" style="${style}" ${attr}>${icon && icon[0] === '<' ? icon : icon ? `<svg width="${s}" height="${s}" viewBox="0 0 48 48" aria-hidden="true">${HK.glyph(icon, 'solid')}</svg>` : ''}<span>${label}</span></button>`;
  const plate = (x, y, W, H, keys, cls = '', st = '') => `<div class="slab ${cls}" data-bg="#1b100b" style="left:${x}px;top:${y}px;width:${W}px;height:${H}px;${st}"${cls.includes('tabs') ? ' role="tablist"' : ''}>${keys.join('')}</div>`;
  // the key is always called Sound. Silent now: the crossed speaker, ivory, with an ivory edge
  const sound = on => on ? key('sound', 'Sound', { attr: 'aria-label="Sound is on"' }) : key('soundoff', 'Sound', { cls: 'off', attr: 'aria-label="Sound is off"' });
  // the slab: Stop lies alone, 24 dp away; Sound and Menu share one piece. Sentinel R8 has a third piece, again 24 dp away: Save signals, in calm as well
  const controls = ({ x = 20, y = 772, W = 372, h = 90, stop = 108, lamp = 0, snd = 1, lab = 0, st = '' } = {}) => { const c = lamp ? 'lamp' : '', a = lab ? 80 : stop, m = lab ? W - 2 * a - 48 : W - a - 24; return plate(x, y, a, h, [key('stop', 'Stop')], c, st) + plate(x + a + 24, y, m, h, [sound(snd), key('menu', 'Menu')], c, st) + (lab ? plate(x + W - a, y, a, h, [key('save', 'Save<br>signals', { s: 28, cls: 'two' })], c, st) : ''); };
  const rail = ({ x, y, W, H, lamp = 0, snd = 1 }) => { const k = (H - 24) / 3; return plate(x, y, W, f(k), [key('stop', 'Stop')], 'v' + (lamp ? ' lamp' : '')) + plate(x, f(y + k + 24), W, f(2 * k), [sound(snd), key('menu', 'Menu')], 'v' + (lamp ? ' lamp' : '')); };
  // parked: four tabs in one piece, the light lies on its edge over the open one and bends round the corner with it
  const tabs = (x, y, W, H, keys, open) => plate(x, y, W, H, keys, 'tabs', `--at:${((open + .5) / keys.length * 100).toFixed(2)}%`);
  // the body as a one colour glyph from 24 dp
  const glyph = (form, { dir = 35, s = 40, mode = 'solid', w: sw = 3 } = {}) => { const b = body(form, dir), [x0, y0, x1, y1] = b.box, k = (44 - (mode === 'solid' ? 0 : sw)) / Math.max(x1 - x0, y1 - y0); return `<svg width="${s}" height="${s}" viewBox="0 0 48 48" aria-hidden="true"><path transform="translate(24 24) scale(${k.toFixed(4)}) translate(${f(-(x0 + x1) / 2)} ${f(-(y0 + y1) / 2)})" d="${b.d}" fill="${mode === 'solid' ? 'currentColor' : 'none'}" stroke="currentColor" stroke-width="${mode === 'solid' ? 0 : f(sw / k)}" stroke-linejoin="round"/></svg>`; };

  // THE SEAT: picture above, number below, unit on the baseline, lead-in word flush left with the first digit; then the picture makes room for it.
  // Three figures or four, the number is always 112 high; four stand slimmer. A range leads with its near end: "100 to 300 ft".
  const BASE = 344, CAP = 112;
  const cargo = (kind, n, unit = '', { say = '', to = '', c = 'ink', mode = 'solid', size } = {}) => {
    const L = String(n).replace('.', '').length, h = L > 4 ? 84 : CAP, sx = L > 3 || to ? SLIM : SX, uw = to ? 84 : { ft: 26, mi: 36 }[unit] ?? 0, W = width(n, h, sx), x = C[0] - (W + (uw ? 8 + uw : 0)) / 2, px = C[0] + (say ? 30 : 0);
    const draw = `${pic(kind, px, 177, size ?? (kind === 'patrol' ? 92 : 88), mode)}${figures(n, h, { x, y: BASE, sx }).svg}`;
    return { svg: `<g style="color:var(--${c})">${draw}</g>`, draw, x, right: x + W + 8, h, unit, say, to, c };
  };
  // the words of the seat as real text, for any scale. S = { x, y, k }: where the seat coordinates lie on this screen
  const seatWords = (q, S = { x: 0, y: 0, k: 1 }, bg = '#ffc680', c = q.c) => { const p = (cls, x, y, t, s) => w(cls, S.x + x * S.k, S.y + y * S.k, t, `font-size:${f(s * S.k)}px;color:var(--${c})${q.c === 'ink' ? `" data-bg="${bg}` : ''}`); return (q.to ? p('unit', q.right, BASE - 60, 'to', 32) + p('unit', q.right, BASE - 26, `${q.to} ${q.unit}`, 32) : q.unit ? p('unit', q.right, BASE - 26, q.unit, 32) : '') + (q.say ? p('unit say', q.x + 1, BASE - q.h - 37, q.say, 30) : ''); };
  const put = (s, S) => S ? `<g transform="translate(${f(S.x)} ${f(S.y)}) scale(${S.k})">${s}</g>` : s;

  // TWO ALERTS. The big stone has ONE seat and ONE size for every pair (0.86: its number is 96 high). It takes that one step when the second alert arrives and none after it: a change of leader changes
  // the outline, the picture and the figures, never their place. To leave a free band all round, its outline is a little slimmer here and its tip a little shorter.
  // The small stone, 66 dp, goes round it on its true bearing. Where the glass is too narrow, or where it would stand in front of the first one's tip, its PLACE gives way along the rim, on the side
  // that keeps the order of the two, most often not at all, 51 degrees at the worst; its own FRONT never does. Every pair is on the sheet "two" in proof.html
  const DUO = { x: C[0] * .14, y: 250 - C[1] * .86, k: .86 };
  const duo = (form, dir = 0) => body(form, dir, { area: { point: 75000, cut: 82000 }[form] ?? 78000, reach: form === 'cut' ? 186 - 26 * Math.abs(Math.sin(2 * dir * RAD)) : 205 });
  // a small stone: dark, its own front lit. Closed: the same thin light all round
  const small = (form, dir, kind, x, y, r, weak = 0) => { const s = body(form, dir), k = r / 172; return `<g transform="translate(${f(x)} ${f(y)}) scale(${k.toFixed(4)}) translate(${-C[0]} ${-C[1]})"><path d="${s.d}" fill="#000" stroke="#000" stroke-width="${f(10 / k)}" stroke-linejoin="round"/><path d="${s.d}" fill="${weak ? '#000' : 'var(--second)'}"/><path d="${band(s, () => 9)}" fill="var(--edge-lo)"/><path d="${band(s, form === 'whole' ? () => 17 : front(s, form === 'point' ? 54 : 32))}" fill="var(--where)"/></g><g style="color:var(--${weak ? 'soft' : 'ivory'})">${pic(kind, x, y + (form === 'whole' ? 1 : 0), r * (form === 'both' ? 1 : 1.1), weak ? 'outline' : 'solid')}</g>`; };
  // keep: rectangles that stay free (the LAB mark, the crossed speaker). more: the room "+3" needs beside the small stone
  const pair = (b, form, dir, kind, { S = DUO, r = 33, gaps = [15, 7], frame = [6, 38, 406, 466], apart = 24, keep = [], more = [24, 20], weak = 0 } = {}) => {
    const s = body(form, dir), q = r / 172, cx = S.x + C[0] * S.k, cy = S.y + C[1] * S.k, A = b.P.map(p => [S.x + p[0] * S.k, S.y + p[1] * S.k]), B = s.P.filter((_, i) => i % 4 === 0).map(p => [(p[0] - C[0]) * q, (p[1] - C[1]) * q]);
    const X = B.map(p => p[0]), Y = B.map(p => p[1]), bx = [Math.min(...X), Math.min(...Y), Math.max(...X), Math.max(...Y)], at = (x, y, q = bx) => [x + q[0], y + q[1], x + q[2], y + q[3]], fits = R => R[0] >= frame[0] && R[1] >= frame[1] && R[2] <= frame[2] && R[3] <= frame[3] && !keep.some(k => R[0] < k[2] && R[2] > k[0] && R[1] < k[3] && R[3] > k[1]);
    const near = (P, lim) => P.some(p => A.some((a, i) => i % 2 === 0 && (a[0] - p[0]) ** 2 + (a[1] - p[1]) ** 2 < lim * lim)), rim = a => b.r[Math.round((((a - b.dir) % 360 + 360) % 360) / 1.5) % N] * S.k, heads = b.form === 'both' ? [] : b.heads, turn = ((dir - b.dir + 540) % 360) - 180, side = turn < 0 ? -1 : 1;
    let best = null; for (const gap of gaps) for (let j = 0; j <= 90; j += 3) for (const g of j ? [side, -side] : [1]) {
      const a = dir + g * j, cost = j + (g !== side && heads.length && Math.abs(turn) < 60 ? 24 : 0) + (gap < 10 ? 7 : 0); if ((best && cost >= best.cost) || heads.some(h => BX.dist(a, h) < apart)) continue;
      const u = [Math.sin(a * RAD), -Math.cos(a * RAD)]; let R = rim(a) + r * .7; while (near(B.map(p => [cx + u[0] * R + p[0], cy + u[1] * R + p[1]]), gap) && R < 320) R += 1.5;
      const x = cx + u[0] * R, y = cy + u[1] * R; if (fits(at(x, y))) best = { cost, off: g * j, x, y };
    }
    best ??= { off: 99, x: cx, y: cy }; const { x, y } = best, [mw, mh] = more, g = 7, T = at(x, y), mb = (mx, my) => [mx - mw / 2, my - mh / 2, mx + mw / 2, my + mh / 2];
    // +3: right of it, left, under, over; the first free place
    const free = [[T[2] + g + mw / 2, y], [T[0] - g - mw / 2, y], [x, T[3] + g + mh / 2], [x, T[1] - g - mh / 2], ...[45, 135, 225, 315, 20, 70, 110, 160, 200, 250, 290, 340].map(a => [x + Math.sin(a * RAD) * (r + 24), y - Math.cos(a * RAD) * (r + 21)])].find(([mx, my]) => { const R = mb(mx, my), c = [[R[0], R[1]], [R[2], R[1]], [R[0], R[3]], [R[2], R[3]], [mx, my], [mx, R[1]], [mx, R[3]]]; return R[0] >= 12 && R[2] <= 400 && fits(R) && !near(c, 8) && Math.hypot(mx - cx, my - cy) > rim(Math.atan2(mx - cx, cy - my) / RAD); });
    return { S, off: best.off, at: [x, y], more: free, svg: small(form, dir, kind, x, y, r, weak) };
  };
  return { art, w, spoken, speed, key, plate, controls, rail, tabs, glyph, cargo, seatWords, put, pair, duo, small, DUO, BASE, CAP };
})());

/* THE HERO PAIR, and the second between them. calm(), alert(ms): the same function draws the still frames and every moment of the wake. */
Object.assign(BX, (() => {
  const { C, f, RAD, id, body, mix, lit, surface, still, halo, lines, front, band, line, hollow, silent, cargo, seatWords, art, w, spoken, speed, key, controls, cl, ease } = BX;
  const P = s => art(412, 915, s), SLOT = 'left:256px;top:630px;width:136px;height:88px';
  const mute = (o = SLOT) => key('muteone', 'Mute<br>this', { cls: 'mute', style: o, attr: 'aria-label="Mute this alert"' });
  const muted = (o = SLOT) => key('soundoff', 'Muted<br>to 5:47', { cls: 'mute quiet', style: o, attr: 'aria-label="Muted to 5:47, tap to unmute"' });
  const words = (what, where, help = '', o = {}) => w('what', 24, o.y ?? 474, what, o.what) + w('where', 24, (o.y ?? 474) + (o.step ?? 50), where, o.where) + (help ? w('help', 24, (o.y ?? 474) + (o.step ?? 50) + 58, help) : '');
  const REST = () => body('rest', 0), SAIL = () => body('point', 35);
  const calm = (n = 63, o = {}) => P(still(REST())) + w('state', 24, 566, 'Listening', 'left:24px') + speed(n) + controls(o);

  // ms after the alert fired. 0 = calm. From the first drawn frame on, the picture, the number and every word stand still in their final place and size.
  // The stone is one and the same all the time. The light rises from its middle and runs outwards; the wide outline is drawn together to meet it; the folds turn back until they
  // line up with the source, and there the edge grows into a tip. The number is bright while it stands in the dark and turns dark where the light has passed it: readable in every frame.
  // 290: 3 % too far. 400: home. One slow swell at the tip until 1400, then still.
  const pull = ms => ms >= 400 ? 1 : ms < 290 ? 1.03 * (1 - (1 - ms / 290) ** 1.7) : 1 + .03 * Math.cos((ms - 290) / 110 * Math.PI / 2) ** 2;
  // the folds take on the light before it reaches them
  const hot = (kind, ms) => { const u = f(100 * cl((ms - 30) / 190)), M = (a, z) => `color-mix(in srgb, var(--${a}), var(--${z}) ${u}%)`; return kind === 'wire' ? [[0, M('wire-0', 'body-hi')], [.1, M('wire-1', 'body')], [1, M('wire-3', 'body-lo')]] : [[0, M('heat-0', 'shade')], [1, M('heat-3', 'body-lo')]]; };
  const SAYS = 'Flock camera, ahead right, 410 feet, getting closer';
  const alert = (ms = 1e9, { quiet = 0, bg, n = 63, snd = 1 } = {}) => {
    if (ms <= 0) return calm();
    const Z = SAIL(), T = (ms - 400) / 1000, pulse = T >= 0 && T < 1 ? T : null, q = cargo('camera', '410', 'ft', { c: quiet ? 'soft' : 'ink' }); let g, seat = q.svg, unit = seatWords(q, undefined, bg);
    if (quiet) g = silent(Z); else if (ms >= 400) g = lit(Z, { pulse, mute: !snd });
    else {
      const b = mix(body('rest', 35), Z, pull(ms)), s = .3 + .7 * (1 - (1 - cl(ms / 235)) ** 1.6), bent = (1 - cl(ms / 340)) ** 1.4, i = id(), a = -52 * bent * (1 - s), k = s * 1.002, ox = C[0], oy = C[1] + 34 * (1 - s), tr = `translate(${f(ox)} ${f(oy)}) rotate(${f(a)}) scale(${k.toFixed(4)}) translate(${-C[0]} ${-C[1]})`, late = cl((ms - 90) / 250);
      g = `${halo(b, s ** 3)}${still(b, { bent, wire: hot('wire', ms), ramp: hot('heat', ms) })}<g transform="${tr}">${surface(b, 14, bent * .5)}${still(b, { n: 9, end: .4, bent: bent * .5, hair: [.7, 3], skin: [3, 7], wire: [[0, 'edge-hi'], [1, 'body']], ramp: [[0, 'rgba(0,0,0,0)'], [1, 'rgba(0,0,0,0)']], wires: bent * .8 })}</g>${lines(b, { a: .8 * late })}<path d="${band(b, front(b, 19 * late))}" fill="var(--edge-hi)" opacity="${f(cl(late * 3))}"/>`;
      // the picture and the number, twice: dark where the light is, light where it is not yet
      const R = a * RAD, co = Math.cos(R), si = Math.sin(R), L = b.P.map(p => { const x = (p[0] - C[0]) * k, y = (p[1] - C[1]) * k; return [ox + x * co - y * si, oy + x * si + y * co]; }), d = line(L), inside = (x, y) => L.reduce((c, a, j) => { const e = L[(j + L.length - 1) % L.length]; return (a[1] > y) !== (e[1] > y) && x < (e[0] - a[0]) * (y - a[1]) / (e[1] - a[1]) + a[0] ? !c : c; }, false);
      seat = `<defs><clipPath id="${i}a"><path d="${d}"/></clipPath><clipPath id="${i}b"><path clip-rule="evenodd" d="M-40 -40H460V600H-40Z${d}"/></clipPath></defs><g clip-path="url(#${i}b)" style="color:var(--ivory)">${q.draw}</g><g clip-path="url(#${i}a)" style="color:var(--ink)">${q.draw}</g>`;
      unit = seatWords(q, undefined, bg, inside(q.right + 24, 320) && inside(q.right + 2, 344) ? 'ink' : 'ivory');
    }
    return spoken(SAYS + (quiet ? ', muted' : ''), P(g + seat) + unit + words('Flock camera', 'Ahead, right', 'Getting closer')) + speed(n, { quiet: 1 }) + (quiet ? muted() : snd ? mute() : '') + controls({ lamp: quiet ? 0 : 1, snd });
  };
  return { P, SLOT, mute, muted, words, calm, alert, REST, SAIL };
})());

/* THE OTHER ANSWERS of the driving screen, each as one function, so that the day, the night and the proof sheets show the same thing. */
Object.assign(BX, (() => {
  const { C, body, lit, still, cold, hollow, deaf, haze, crest, band, pic, art, w, spoken, speed, key, controls, rail, cargo, seatWords, put, pair, duo, small, DUO, P, mute, words } = BX, G = (s, c = 'ink') => `<g style="color:var(--${c})">${s}</g>`;
  const unknown = ({ n = 6 } = {}) => spoken('Radar controller, direction unknown', P(lit(body('whole')) + G(pic('patrol', C[0], C[1] - 2, 204))) + words('Radar controller', 'Direction unknown')) + speed(n, { quiet: 1 }) + mute() + controls({ lamp: 1 });
  const faint = () => { const q = cargo('camera', '800', 'ft', { say: 'about', c: 'soft', mode: 'outline' }), t = 'font-size:46px;font-weight:600'; return spoken('Possible Flock battery, behind, about 800 feet', P(hollow(body('cut', 180)) + q.svg) + seatWords(q) + w('what', 24, 472, 'Possible<br>Flock battery', t) + w('where', 24, 564, 'Behind', t)) + speed(58, { quiet: 1 }) + mute() + controls(); };
  const beside = ({ bg } = {}) => { const q = cargo('patrol', '150', 'ft', { say: 'about' }); return spoken('Radar controller, beside you, side unknown, about 150 feet', P(lit(body('both')) + q.svg) + seatWords(q, undefined, bg) + words('Radar controller', 'Beside you', 'Side unknown')) + speed(35, { quiet: 1 }) + mute() + controls({ lamp: 1 }); };
  // TWO ALERTS, upright. One line of words for the second: its name and how far; the small stone says which way. A second alert WITHOUT a bearing has no place on the rim: its small stone, closed
  // (direction unknown) or two-sided (beside, side unknown), stands in the line, left of its name, where nothing means "ahead". Where the line is full the distance goes, never the name.
  // All sound off: the crossed speaker in the gap, and the fourth slot stays empty, there is nothing to mute
  const RADAR = { form: 'cut', dir: 0, kind: 'patrol', n: '450', unit: 'ft', say: 'about', what: 'Radar controller', where: 'Ahead' }, CAM2 = { form: 'point', dir: 146, kind: 'camera', name: 'Flock camera', far: '0.2 mi', says: 'behind right, 0.2 miles' };
  const placed = t => t.form === 'point' || t.form === 'cut';
  const line2 = (t, room) => { const all = t.name + (t.far ? ', ' + t.far : ''); return all.length <= room ? all : t.name; };
  const several = ({ bg, n = 47, snd = 1, more = 3, first: a = RADAR, second: t = CAM2, lab = 0, extra = '' } = {}) => {
    const b = duo(a.form, a.dir), q = a.n ? cargo(a.kind, a.n, a.unit, { say: a.say, c: a.weak ? 'soft' : 'ink', mode: a.weak ? 'outline' : 'solid' }) : { svg: G(pic(a.kind, C[0], C[1] - 2, 204)), c: 'ink' }, [sx, sy] = BX.spot(b), z = v => v * DUO.k;
    const m = more ? '+' + more : '', keep = [...(lab ? [[0, 36, 84, 92]] : []), ...(snd ? [] : [[DUO.x + z(sx - 40), DUO.y + z(sy - 40), DUO.x + z(sx + 40), DUO.y + z(sy + 40)]])], on = placed(t), p = on ? pair(b, t.form, t.dir, t.kind, { keep, weak: t.weak }) : null;
    const two = a.what.includes('<br>'), long = !two && a.what.length > 18, fs = two ? 42 : long ? 46 : 50, y = two ? 468 : 474, y2 = two ? 510 + 42 : 524, my = two ? 613 : 602, st = `font-size:${fs}px${a.weak ? ';font-weight:600' : ''}`;
    return spoken(`${a.what.replace('<br>', ' ')}, ${a.where.toLowerCase()}${a.n ? `, ${a.say ? a.say + ' ' : ''}${a.n} ${a.unit}` : ''}. ${t.name}, ${t.says}${more ? `. ${more} more` : ''}`, P(put((a.weak ? hollow(b) : lit(b, { mute: !snd })) + q.svg, DUO) + (on ? p.svg : small(t.form, 0, t.kind, 48, my, two ? 20 : 25, t.weak))) + (a.n ? seatWords(q, DUO, bg) : '') + w('what', 24, y, a.what, st) + w('where', 24, y2, a.where, st) + extra
      + w('help', on ? 24 : 82, my - 13, line2(t, on ? 40 : m ? 32 : 36), 'font-size:25px;color:var(--ivory)') + (m ? on ? w('help', p.more[0], p.more[1] - 13, m, 'font-size:26px;transform:translateX(-50%)') : w('help', 392, my - 13, m, 'font-size:26px;transform:translateX(-100%)') : ''))
      + speed(n, { quiet: 1 }) + (snd ? mute() : '') + controls({ lamp: 1, snd, lab }); };
  // it is over: the stone opens again and goes cold from the front to the back. Its folds still lie the way the alert laid them, one in the other. What was passed is in the middle, in
  // outline. The light that stood on the front now lies on the back, and in the folds above it the last embers go out, each one weaker: behind you
  const passed = () => { const b = body('rest'), k = .9, S = { x: C[0] * (1 - k), y: 8, k }, foot = b.box[3], E = [['where', 11.5, 64], ['lamp', 9.5, 57], ['wire-3', 8, 50], ['ember', 6.5, 44], ['ember', 4, 38]], cool = ['cool-3', 'cool-3', 'cool-2', 'cool-2', 'cool-1'];
    const folds = E.map(([c, w, spread], j) => { const z = 1 - .068 * (j + 1), y = foot - 17.5 * (j + 1) - 2 - foot * z; return `<g transform="translate(${C[0] * (1 - z)} ${y.toFixed(2)}) scale(${z.toFixed(4)})"><path d="${b.d}" fill="var(--${cool[j]})"/><path d="${band(b, i => (1.3 + 1.1 * Math.max(0, Math.cos(BX.ang(b, i) * BX.RAD))) / z)}" fill="var(--cool-0)"/><path d="${band(b, crest(b, { phi: 180, spread, w: w / z }))}" fill="var(--${c})"/></g>`; }).join('');
    return spoken('Passed. Flock camera, 300 feet behind', P(put(`<path d="${b.d}" fill="var(--cool-3)"/>` + folds + `<path d="${band(b, () => 3)}" fill="var(--bone)"/><path d="${band(b, crest(b, { phi: 180, spread: 72, w: 16 }))}" fill="var(--edge-hi)"/>` + G(pic('camera', C[0], C[1] - 24, 124, 'outline'), 'ash'), S)) + words('Passed', '300 ft behind', 'Flock camera', { where: 'color:var(--ash)' })) + speed(63) + controls(); };
  const lost = () => spoken('Bluetooth is off. Most signals are not heard', P(deaf(body('rest')) + G(pic('bluetoothoff', C[0] + 8, C[1] + 6, 112), 'ivory')) + w('what', 24, 486, 'Bluetooth is off') + w('help', 24, 544, 'Most signals are not heard', 'color:var(--bone)')) + speed(63) + controls();
  // somewhere in this area: the stone is wide open and evenly warm, its edge runs out softly. No middle, no front, no number
  const area = () => spoken('Police activity nearby, general area only', P(haze(body('rest'))) + w('what', 24, 474, 'Police activity<br>nearby') + w('help', 24, 582, 'General area only')) + speed(41, { quiet: 1 }) + controls();
  // Sentinel R8. The detector sits in the car; what is ahead is a Ka radar
  const labAlert = () => several({ n: 55, lab: 1, more: 0, first: { form: 'cut', dir: 0, kind: 'r8', n: 'Ka', unit: '', what: 'Ka radar', where: 'Ahead' }, second: { form: 'cut', dir: 0, kind: 'patrol', name: 'Radar controller', far: 'about 300 ft', says: 'ahead, about 300 feet' },
    extra: `<span class="lab" style="left:24px;top:50px">LAB</span>` + w('help', 150, 540, '34.712 GHz') });
  // 640 x 360 and 360 x 640: there is no free band round the big stone. It keeps the seat and the size it has with one alert, its number stays 96 high, and every second alert stands in the line, with its own front
  const severalSmall = ({ n = 47, snd = 0 } = {}) => { const b = duo('cut', 0), q = cargo('patrol', '450', 'ft', { say: 'about' }), X = 344, S = { x: 178 - C[0] * .86, y: 192 - C[1] * .86, k: .86 };
    return spoken('Radar controller, ahead, about 450 feet. Flock camera, behind right, 0.2 miles. 3 more', art(640, 360, put(lit(b, { hair: 3, glow: .7, mute: !snd }) + q.svg, S) + small('point', 146, 'camera', X + 22, 188, 25)) + seatWords(q, S) + w('what', X, 34, 'Radar<br>controller', 'font-size:38px;line-height:.95') + w('where', X, 107, 'Ahead', 'font-size:38px') + w('help', X + 54, 162, 'Flock camera', 'font-size:26px;color:var(--ivory)') + w('help', X + 54, 190, '0.2 mi', 'font-size:26px;color:var(--ivory)') + w('help', 546, 190, '+3', 'font-size:26px;transform:translateX(-100%)')) + speed(n, { x: X, y: 334, h: 54, W: 640, H: 360, u: 24, quiet: 1 }) + (snd ? key('muteone', 'Mute<br>this', { cls: 'mute tall', s: 32, style: 'left:474px;top:246px;width:64px;height:88px', attr: 'aria-label="Mute this alert"' }) : '') + rail({ x: 562, y: 28, W: 70, H: 312, snd, lamp: 1 }); };
  return { unknown, faint, beside, several, passed, lost, area, labAlert, severalSmall };
})());

/* THE MARK. One colour, real forms. */
Object.assign(BX, (() => {
  const { C, f, body, band, front, line, figures, LIT } = BX, un = (a, b) => { const x = b[0] - a[0], y = b[1] - a[1], l = Math.hypot(x, y); return [x / l, y / l]; };
  const box = (P, s, x = 24, y = 24) => { const X = P.map(p => p[0]), Y = P.map(p => p[1]), a = Math.min(...X), b = Math.max(...X), c = Math.min(...Y), d = Math.max(...Y), k = s / Math.max(b - a, d - c), to = p => [x + (p[0] - (a + b) / 2) * k, y + (p[1] - (c + d) / 2) * k]; return { k, to, d: line(P.map(to)) }; };
  // one slot along the front, everywhere 3.4 wide with round ends, parallel to the edge: bent at a tip, straight at a face, one on either side for beside
  const slot = (b, to, size) => {
    const L = (a, z) => `M${f(a[0])} ${f(a[1])}L${f(z[0])} ${f(z[1])}`, z = size / 44;
    if (b.form === 'both') { const r = to([b.box[2], C[1]]), l = to([b.box[0], C[1]]), g = 6 * z, h = 5.5 * z; return L([r[0] - g, r[1] - h], [r[0] - g, r[1] + h]) + L([l[0] + g, l[1] - h], [l[0] + g, l[1] + h]); }
    const T = to(b.P[0]); if (b.form === 'cut') { const c = un(T, to(C)), n = [-c[1], c[0]], h = 8 * z, g = 6 * z, m = [T[0] + c[0] * g, T[1] + c[1] * g]; return L([m[0] - n[0] * h, m[1] - n[1] * h], [m[0] + n[0] * h, m[1] + n[1] * h]); }
    const u = un(T, to(b.P[5])), v = un(T, to(b.P[235])), half = Math.acos(u[0] * v[0] + u[1] * v[1]) / 2, m = un([0, 0], [u[0] + v[0], u[1] + v[1]]), g = 5.4 * z / Math.sin(half), V = [T[0] + m[0] * g, T[1] + m[1] * g], h = 12.5 * z;
    return `M${f(V[0] + u[0] * h)} ${f(V[1] + u[1] * h)}L${f(V[0])} ${f(V[1])}L${f(V[0] + v[0] * h)} ${f(V[1] + v[1] * h)}`;
  };
  // sign(state): the 24 dp glyph. off = the bare edge. listening = the edge and one small still stone in it, turned a little: the calm screen in two shapes, nothing that seems to go round. alert = the real form of the live
  // alert, filled, with one slot along its front; direction unknown = the closed stone, filled, no slot. Sentinel R8: the same on a bar
  const sign = (state = 'alert', { s = 24, form = 'point', dir = 35, lab = 0 } = {}) => {
    const y = lab ? 19.5 : 24, size = lab ? 36 : 44; let g;
    if (state === 'alert') { const b = body(form, dir), q = box(b.P, size, 24, y), i = BX.id(); g = b.heads.length ? `<mask id="${i}" maskUnits="userSpaceOnUse" x="0" y="0" width="48" height="48"><path d="M0 0H48V48H0Z" fill="#fff"/><path d="${slot(b, q.to, size)}" fill="none" stroke="#000" stroke-width="${f(3.4 * Math.max(.9, size / 44))}" stroke-linecap="round" stroke-linejoin="miter"/></mask><path mask="url(#${i})" d="${q.d}"/>` : `<path d="${q.d}"/>`; }
    else { const b = body('rest'), q = box(b.P, size - 4.4, 24, y), c = size * .235; g = `<path d="${q.d}" fill="none" stroke="currentColor" stroke-linejoin="round" stroke-width="${state === 'off' ? 3.6 : 4.2}"/>${state === 'off' ? '' : `<rect transform="rotate(-34 24 ${y})" x="${f(24 - c / 2)}" y="${f(y - c / 2)}" width="${f(c)}" height="${f(c)}" rx="${f(c * .22)}"/>`}`; }
    return `<svg width="${s}" height="${s}" viewBox="0 0 48 48" fill="currentColor" aria-hidden="true" style="display:block">${g}${lab ? '<rect x="8" y="41.500" width="32" height="5.500" rx="2.750"/>' : ''}</svg>`;
  };
  // THE ICON: the thing itself. The lit stone on black, one large tip in full light, nothing else: the glyph with its light on. Flat fills only. The tip stays inside 88 % of the round mask.
  // Sentinel R8: the same stone a little smaller, LAB in the light of the stone under it
  const HEX = { 'body-lo': '#ff5a1a', body: '#ff7a34', 'body-hi': '#ff9c50', core: '#ffc680' }, SAIL = body('point', 35), [bx0, by0, bx1, by1] = SAIL.box, at = (s, x, y) => `translate(${f(x)} ${f(y)}) scale(${s}) translate(${f(-(bx0 + bx1) / 2)} ${f(-(by0 + by1) / 2)})`;
  const hex = (a, b, t) => '#' + [1, 3, 5].map(i => Math.round(parseInt(a.slice(i, i + 2), 16) * (1 - t) + parseInt(b.slice(i, i + 2), 16) * t).toString(16).padStart(2, '0')).join('');
  const tone = t => { let i = 0; while (i < LIT.length - 2 && t > LIT[i + 1][0]) i++; return hex(HEX[LIT[i][1]], HEX[LIT[i + 1][1]], Math.min(1, (t - LIT[i][0]) / (LIT[i + 1][0] - LIT[i][0]))); };
  const icon = ({ lab = 0, ground = '#0b0402', tip = '#fff0dd' } = {}) => `<rect width="512" height="512" fill="${ground}"/><g transform="${lab ? at(.8, 254, 206) : at(1.02, 246, 266)}">${[[46, '#1a0602'], [30, '#2a0a02'], [16, '#451003']].map(([w, c]) => `<path d="${SAIL.d}" fill="none" stroke="${c}" stroke-width="${w}" stroke-linejoin="round"/>`).join('')}${Array.from({ length: 8 }, (_, j) => { const t = j / 7, k = 1 - .56 * t; return `<path d="${SAIL.d}" fill="${tone(t)}"${j ? ` transform="translate(${C[0]} ${f(C[1] + 14 * (1 - k))}) scale(${k.toFixed(4)}) translate(${-C[0]} ${-C[1]})"` : ''}/>`; }).join('')}<path d="${band(SAIL, front(SAIL, 60, 2.3))}" fill="${tip}"/></g>${lab ? `<g style="color:#ffc680" fill="#ffc680">${figures('LAB', 74, { x: 256, y: 464, anchor: 'middle', sx: 1.34 }).svg}</g>` : ''}`;
  return { sign, icon };
})());
Object.assign(BX, (() => { const { tabs, key, sign } = BX; return { nav: (open, live = 'off', o = {}) => tabs(20, 772, 372, 90, [key(live === 'alert' ? `<span style="color:var(--body);display:flex">${sign('alert', { s: 40, ...o })}</span>` : sign(live, { s: 40 }), 'Drive'), key('map', 'Map'), key('logs', 'Logs'), key('setup', 'Setup')].map((k, i) => k.replace('class="key ', `role="tab" aria-selected="${i === open}" class="key ${i === open ? 'sel ' : ''}`)), open) }; })());

/* THE PARTS of a parked page: the same stone, the same glass, the same hand; normal reading sizes. */
Object.assign(BX, (() => {
  const { C, f, N, RAD, body, line, lit, still, cold, hollow, silent, surface, band, front, lines, fit, glyph, sign, key, pic, car, w, art, figures, id, spoken, speed, mute, nav, P, cargo, put, seatWords } = BX, REST = body('rest'), SAIL = body('point', 35);
  const tx = (cls, x, y, t, o = '') => `<p class="w ${cls}" style="left:${f(x)}px;top:${f(y)}px;${o}">${t}</p>`;
  const row = (y, h, name, state = '') => `<div class="hit" role="button" ${state} aria-label="${name}" data-touch="${name}" style="top:${y}px;height:${h}px"></div>`;
  // on = filled stone on the right, warm track, the word On. off = empty stone on the left, bare track, the word Off
  const toggle = (on, x, y, name) => `<div class="toggle ${on ? 'on' : 'off'}" role="switch" aria-checked="${!!on}" aria-label="${name}" data-touch="${name}" style="left:${x}px;top:${y}px"><i>${on ? 'On' : 'Off'}${glyph('rest', { s: 32, mode: on ? 'solid' : 'outline', w: 4 })}</i></div>`;
  // a small stone with a picture in its seat, centred on x, y
  const pebble = (b, m, x, y, size, kind, s, c = 'ink', mode = 'solid') => fit(b, m, x, y, size) + (kind ? `<g style="color:var(--${c})">${pic(kind, x + (b.form === 'point' ? -Math.sin(b.dir * RAD) * size * .07 : 0), y + (b.form === 'point' ? Math.cos(b.dir * RAD) * size * .09 : 0), s, mode)}</g>` : '');
  // the stone of one alert, small: the row marker in Logs, the second alert, the widget
  const bead = (form, dir, kind, x, y, { sure = 1, size = 48, s = 29, casing = 0 } = {}) => { const b = body(form, dir), k = size / Math.max(b.box[2] - b.box[0], b.box[3] - b.box[1]), m = `${casing ? `<path d="${b.d}" fill="#000" stroke="#000" stroke-width="${f(casing * 2 / k)}" stroke-linejoin="round"/>` : ''}<path d="${b.d}" fill="${sure ? 'var(--second)' : '#000'}"/><path d="${band(b, () => 1.6 / k)}" fill="var(--edge-lo)"/><path d="${band(b, form === 'whole' ? () => 3.2 / k : front(b, (form === 'point' ? 9 : 5.5) / k))}" fill="var(--where)"/>`; return pebble(b, m, x, y, size, kind, s, sure ? 'ivory' : 'ash', sure ? 'solid' : 'outline'); };
  // the opening sign of a group: a short crescent of light. Closed it stands on the right side, dim; open it lies below, lit
  const opener = (open, x, y) => `<path transform="translate(${x} ${y})${open ? ' rotate(90)' : ''}" d="M-4 -10Q7 0 -4 10" fill="none" stroke="var(--${open ? 'lamp' : 'ash'})" stroke-width="3.6" stroke-linecap="round"/>`;
  // the marks in Setup, 30 dp: one silhouette each
  const G48 = (n, x, y, s) => `<svg x="${f(x - s / 2)}" y="${f(y - s / 2)}" width="${s}" height="${s}" viewBox="0 0 48 48" fill="currentColor">${n}</svg>`, inner = s => s.replace(/^<svg[^>]*>/, '').replace('</svg>', ''), ln = d => `<path d="${d}" fill="none" stroke="currentColor" stroke-width="4.4" stroke-linecap="round" stroke-linejoin="round"/>`;
  const MARKS = {
    alerts: () => inner(sign('alert')), voice: () => HK.glyph('sound', 'solid'), detection: () => inner(sign('listening')), r8: () => HK.glyph('r8', 'solid24'), rules: () => HK.glyph('custom', 'solid'),
    display: () => { const k = 40 / (REST.box[3] - REST.box[1]), t = `translate(24 24) scale(${k.toFixed(4)}) translate(-206 -250)`; return `<g transform="${t}"><path d="${REST.d}" fill="none" stroke="currentColor" stroke-width="${f(4 / k)}"/><path d="${BX.line(REST.P.filter(p => p[0] < 207))}"/></g>`; },
    car: () => ln('M24 4.500C36 4.500 43.500 12 43.500 24S36 43.500 24 43.500S4.500 36 4.500 24S12 4.500 24 4.500ZM6 21L18 25M42 21L30 25M24 31V42') + '<circle cx="24" cy="25.500" r="7"/>', sharing: () => ln('M20 9H15Q5 9 5 19V33Q5 43 15 43H29Q39 43 39 33V29M21 27L42 6M28 5.500H42.500V20'),
    about: () => ln('M24 5C36 5 43 12 43 24S36 43 24 43S5 36 5 24S12 5 24 5Z') + '<rect x="21.500" y="21" width="5" height="14" rx="2"/><circle cx="24" cy="14.500" r="3.300"/>',
  };
  const mark = (n, x, y, c = 'ash', s = 32) => `<g style="color:var(--${c})">${G48(MARKS[n](), x, y, s)}</g>`;
  // pictures that show what a switch does
  const night = (x, y, s) => { const i = id(), k = s / (SAIL.box[3] - SAIL.box[1]); return `<defs><clipPath id="${i}a"><path d="M0 0H262L152 500H0Z"/></clipPath><clipPath id="${i}b"><path d="M500 0H276L166 500H500Z"/></clipPath></defs>${fit(SAIL, `<g clip-path="url(#${i}a)">${surface(SAIL, 5)}<path d="${band(SAIL, front(SAIL, 34))}" fill="var(--edge-hi)"/></g><g clip-path="url(#${i}b)">${`<path d="${SAIL.d}" fill="#4a1806"/><path d="${band(SAIL, () => 3 / k)}" fill="#a23d12"/><path d="${band(SAIL, front(SAIL, 44))}" fill="#ffb685"/>`}</g>`, x, y, s)}`; };
  const awake = (x, y, s) => `<rect x="${x - s * .36}" y="${y - s / 2}" width="${s * .72}" height="${s}" rx="9" fill="#000" stroke="var(--ash)" stroke-width="2.6"/><rect x="${x - s * .36 + 5}" y="${y - s / 2 + 5}" width="${s * .72 - 10}" height="${s - 10}" rx="5" fill="var(--core)"/><path d="M${x - 5} ${y + s / 2 - 10}H${x + 5}" stroke="var(--ink)" stroke-width="2.6" stroke-linecap="round"/>`;
  const calmer = (x, y, s) => { const k = s / 396, L = REST.P.filter(p => p[0] < 130).sort((a, b) => a[1] - b[1]), q = BX.line(L).replace(/Z$/, ''); return fit(REST, `<path d="${REST.d}" fill="var(--second)" stroke="var(--where)" stroke-width="${f(2.6 / k)}"/>`, x + 5, y, s) + [1, 2, 3].map(i => `<path transform="translate(${x + 5 - i * 6} ${y}) scale(${k.toFixed(4)}) translate(-206 -250)" d="${q}" fill="none" stroke="var(--ash)" stroke-width="${f(2.4 / k)}" stroke-linecap="round" opacity="${f(1.05 - i * .25)}"/>`).join(''); };
  // THE ROAD of one drive, running up the page like the road on the map: the start at the bottom, the end at the top. The stones hang on it, each turned to where its source was
  const road = (x, y0, y1) => `<path d="M${x} ${y1}V${y0}" stroke="var(--edge-lo)" stroke-width="3" stroke-linecap="round"/><path d="M${x - 8} ${y0}H${x + 8}M${x - 8} ${y1}H${x + 8}" stroke="var(--bone)" stroke-width="3" stroke-linecap="round"/>`;

  // THE MAP at zoom 15.5, where the app puts it when it follows the car. The tiles stay as they come, north up. One thing points: the small stone round your car, a ring with a tip on the line to the source.
  // The place is a dot, always on its true spot, as soon as that spot lies outside the ring (230 ft). From 410 to 600 ft the tip ends at the dot. Nearer the tip stays 46 dp long and the dot comes in along it; farther out the tip
  // stays 52 long and the dot goes on alone. The sign of the source appears from 700 ft on, behind its dot; nearer there is no second sign on the map, because it could only stand in a wrong place: the plate says
  // what and how far. Off the map the sign waits at the edge with a small arrow outwards
  const ZOOM = 1.4142, DPFT = .08 * ZOOM, PANE = [180, 612], RING = 25, SIGN = 700, tipAt = d => d < 46 ? 46 : d <= 68 ? d : 52;
  // the ring and the tip as one outline: the hull of a finely drawn ring and one point, so the two edges are true tangents and meet the ring without a step. light: its own shape, from tangent point to tip to tangent point
  const drop = (a, TIP) => {
    const M = 720, R = Array.from({ length: M }, (_, i) => { const p = (a + i * 360 / M) * RAD, q = RING * ((Math.abs(Math.sin(p)) ** 2.5 + Math.abs(Math.cos(p)) ** 2.5) ** (-1 / 2.5)); return [Math.sin(p) * q, -Math.cos(p) * q]; }), T = [Math.sin(a * RAD) * TIP, -Math.cos(a * RAD) * TIP];
    const far = sg => { let b = 1, bv = -1e9; for (let i = 1; i < M / 2; i++) { const p = R[(sg * i + M) % M], v = Math.atan2(Math.abs(T[0] * (p[1] - T[1]) - T[1] * (p[0] - T[0])), -(T[0] * (p[0] - T[0]) + T[1] * (p[1] - T[1]))); if (v > bv) { bv = v; b = i; } } return b; }, i1 = far(1), i2 = far(-1);
    const ring = []; for (let i = i1; i <= M - i2; i++) ring.push(R[i % M]); const A = R[i1], B = R[M - i2], pt = p => `${f(p[0])} ${f(p[1])}`, on = (p, k) => [p[0] * k, p[1] * k], In = on(T, 1 - 15 / TIP);
    return { d: line([T, ...ring]), light: `M${pt(T)}L${pt(A)}Q${pt([(A[0] * .55 + In[0]) / 1.62, (A[1] * .55 + In[1]) / 1.62])} ${pt(In)}Q${pt([(B[0] * .55 + In[0]) / 1.62, (B[1] * .55 + In[1]) / 1.62])} ${pt(B)}Z` };
  };
  const tiles = (W, H, Y) => `<div style="position:absolute;left:0;top:0;width:${W}px;height:${H}px;overflow:hidden"><div style="position:absolute;left:0;top:0;width:${W}px;height:${Math.round(Y * 2)}px;transform:scale(${ZOOM})">${HK.streets({ w: W, h: Math.round(Y * 2) })}</div></div>`;
  const mapView = ({ W = 412, heading = 0, rel = 35, feet = 410, kind = 'camera', form = 'point', others = 1, H = PANE[1] } = {}) => {
    const X = W / 2, Y = (PANE[0] + H) / 2, a = heading + rel, u = [Math.sin(a * RAD), -Math.cos(a * RAD)], d = feet * DPFT, b = form === 'point' ? null : body(form, a), q = n => [X + u[0] * n, Y + u[1] * n], box = [46, PANE[0] + 46, W - 46, H - 46];
    let far = d + 31; const lim = n => { const p = q(n); return p[0] >= box[0] && p[0] <= box[2] && p[1] >= box[1] && p[1] <= box[3]; }; const off = !lim(far); while (!lim(far)) far -= 1; const s = q(far), o = q(d);
    const sign2 = (k, x, y, z) => `<g stroke="#000" stroke-width="9" stroke-linejoin="round" style="color:#000">${pic(k, x, y, z)}</g><g style="color:var(--bone)">${pic(k, x, y, z)}</g>`;
    // no exact line: the ring round the car takes the form of the big stone, small. Its lit front is all the map may claim; no dot, no sign, nothing that looks like a place
    if (form !== 'point') { const z = 74 / Math.max(b.box[2] - b.box[0], b.box[3] - b.box[1]), m = `<path d="${b.d}" fill="#000" stroke="#000" stroke-width="${f(7 / z)}" stroke-linejoin="round"/><path d="${b.d}" fill="var(--heat-3)"/><path d="${band(b, () => 3 / z)}" fill="var(--hot)"/><path d="${band(b, form === 'whole' ? () => 6 / z : front(b, 9 / z))}" fill="var(--edge-hi)"/>`; return tiles(W, H, Y) + art(W, 915, `<g transform="translate(${X} ${Y}) ${form === 'both' ? `rotate(${heading})` : ''} scale(${z.toFixed(4)}) translate(${-C[0]} ${-C[1]})">${m}</g><path transform="translate(${X} ${Y}) rotate(${heading})" d="M0 -15L11.500 12Q0 5 -11.500 12Z" fill="var(--ivory)" stroke="#000" stroke-width="4" stroke-linejoin="round" paint-order="stroke"/>`); }
    const g = drop(a, tipAt(d)), ring = `<g transform="translate(${X} ${Y})"><path d="${g.d}" fill="#000" stroke="#000" stroke-width="8" stroke-linejoin="round"/><path d="${g.d}" fill="var(--heat-3)"/><path d="${g.d}" fill="none" stroke="var(--hot)" stroke-width="3" stroke-linejoin="miter" stroke-miterlimit="8"/><path d="${g.light}" fill="var(--edge-hi)" stroke="var(--edge-hi)" stroke-width="3" stroke-linejoin="miter" stroke-miterlimit="8"/></g>`;
    const me = `<path transform="translate(${X} ${Y}) rotate(${heading})" d="M0 -15L11.500 12Q0 5 -11.500 12Z" fill="var(--ivory)" stroke="#000" stroke-width="4" stroke-linejoin="round" paint-order="stroke"/>`;
    const R2 = body('whole'), sb = fit(R2, `<path d="${R2.d}" fill="var(--body)" stroke="#000" stroke-width="42" paint-order="stroke"/>${surface(R2, 4)}`, s[0], s[1], 46) + `<g style="color:var(--ink)">${pic(kind, s[0], s[1], 32)}</g>` + (off ? `<path d="M${f(s[0] + u[0] * 27 - u[1] * 9)} ${f(s[1] + u[1] * 27 + u[0] * 9)}L${f(s[0] + u[0] * 39)} ${f(s[1] + u[1] * 39)}L${f(s[0] + u[0] * 27 + u[1] * 9)} ${f(s[1] + u[1] * 27 - u[0] * 9)}Z" fill="var(--edge-hi)" stroke="#000" stroke-width="5" stroke-linejoin="round" paint-order="stroke"/>` : '');
    const dot = !off && d > RING ? `<circle cx="${f(o[0])}" cy="${f(o[1])}" r="5.500" fill="var(--edge-hi)" stroke="#000" stroke-width="3.4" />` : '';
    return tiles(W, H, Y) + art(W, 915, (others ? sign2('memory', 54, 226, 40) + sign2('report', 300, 246, 40) + sign2('aircraft', 74, 440, 42) : '') + (feet >= SIGN ? sb : '') + ring + dot + me);
  };
  // the plate on the map: what and how far, no pointer. The words say where
  const plateOn = (n, unit, kind, what, where, W = 412) => { const h = 66; return `<div class="live" style="left:12px;top:40px;width:${W - 24}px;height:134px"></div>` + art(W, 915, `<g style="color:var(--ink)">${figures(n, h, { x: 34, y: 123 }).svg}${pic(kind, W - 68, 90, 70)}</g>`) + w('unit', 34 + BX.width(n, h) + 7, 123 - 23, unit, 'font-size:28px;color:var(--ink)" data-bg="#ffc680') + w('what', 34, 130, what, 'font-size:29px;letter-spacing:-.2px;color:var(--ink)" data-bg="#ffc680') + w('where', W - 34, 130, where, 'font-size:29px;letter-spacing:-.2px;transform:translateX(-100%);color:var(--ink)" data-bg="#ffc680'); };
  return { tx, row, toggle, pebble, bead, opener, mark, MARKS, night, awake, calmer, road, mapView, plateOn, PANE, DPFT };
})());

/* THE PARKED PAGES, each as one function of its size, so that the small phone and large text show the same page. */
Object.assign(BX, (() => {
  const { C, f, body, still, cold, lit, lin, fit, tx, w, key, art, P, REST, SAIL } = BX;
  // first run, page 1. The words of FirstRunScreen.kt, all of them, in their order
  const T = [['Drive first', 'Set it up while parked. Let it speak, and keep your eyes on the road.'], ['Obey the law', 'Follow every traffic law and speed limit. Rules about driving aids differ from place to place, so check yours. Never use this app to find, follow or get in the way of police officers.'], ['It will be wrong sometimes', 'It misses vehicles that give off no signal, and it can mistake a bus, tow truck or business for a patrol car. No alert does not mean no police.']];
  // where the words go on below: an arrow down on the cut, and the button is only an outline until the last line has been on the screen
  const DOWN = `<svg class="down" width="44" height="44" viewBox="0 0 48 48" aria-hidden="true"><path d="M24 5V41M9 27L24 42L39 27" fill="none" stroke="currentColor" stroke-width="5.5" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
  // the road that leads to the small light: two edge lines and a broken middle line, on black. The only picture that says what the app is for
  const ROAD = (() => { const X = 206, Y = 158, B = 312, e = (x, w, y0 = Y + 12) => { const at = (y, q) => X + (x * q) * (y - Y) / (B - Y); return `M${f(at(y0, 1) - w * .06)} ${y0}L${f(at(B, 1) - w / 2)} ${B}H${f(at(B, 1) + w / 2)}L${f(at(y0, 1) + w * .06)} ${y0}Z`; }, D = [[.13, .19], [.25, .335], [.42, .54], [.66, .82]];
    return `<path d="M${X - 1} ${Y + 6}L${X - 136} ${B}H${X + 136}L${X + 1} ${Y + 6}Z" fill="#000"/><path d="${e(-128, 11)}${e(128, 11)}" fill="var(--wire-4)"/>${D.map(([a, b]) => { const y = t => Y + (B - Y) * t, h = t => 7.5 * t; return `<path d="M${f(X - h(a))} ${f(y(a))}L${f(X - h(b))} ${f(y(b))}H${f(X + h(b))}L${f(X + h(a))} ${f(y(a))}Z" fill="var(--ivory)"/>`; }).join('')}`; })();
  const first = ({ title = 52, body: bz = 16, name = 21, more = 0, W = 412, top = 40, focus = 1 } = {}) => { const R = body('rest');
    return `<div class="first${more ? ' more' : ''}${W > 600 ? ' flat' : ''}"><div class="pict" aria-hidden="true"><svg viewBox="0 0 412 300" preserveAspectRatio="xMidYMid slice"><defs>${lin('fm', [[0, '#000', 0], [1, '#000']], [0, 210], [0, 300])}</defs><g transform="translate(206 148) scale(1.24) translate(-206 -248)">${still(R)}</g>${ROAD}<rect y="205" width="412" height="96" fill="url(#fm)"/></svg></div>`
      + `<div class="read" data-scroll="1" style="${more ? `padding-top:${top}px` : ''}"><p class="h" style="margin:0 0 10px;font-weight:700;font-size:${title}px;line-height:.94;letter-spacing:-.6px;font-stretch:75%">Welcome<br>to Harkway</p><p class="text para" style="margin:0;color:var(--ivory);font-size:${bz}px;line-height:${f(bz * 1.36)}px">Harkway helps you stay aware of traffic enforcement while you drive. It listens for radio signals given off by patrol-car equipment and license-plate cameras, and can add police aircraft and crowd reports.</p>${T.map(([a, b]) => `<p class="name" style="margin:${f(bz * .8)}px 0 2px;font-size:${name}px;line-height:${f(name * 1.2)}px">${a}</p><p class="text para" style="margin:0;font-size:${bz}px;line-height:${f(bz * 1.36)}px">${b}</p>`).join('')}</div>`
      + `${more ? DOWN : ''}<div class="foot"><button class="go" data-touch="I UNDERSTAND" data-bg="${more ? '#000' : '#ff7a34'}">I UNDERSTAND</button></div></div>`; };
  return { first };
})());

/* LARGE TEXT. T(sp) = the size in dp. a14: the curve of Android 14 and later at 2.0. x2: Android 10 to 13, everything doubled.
 * The stone, its number, ft and about never get smaller than at normal text. The headline grows until its line is full (364 dp): a longer word cannot grow further on this glass.
 * Then the helper goes, and the second alert is said by its stone, its name and, while the line has room, its distance. The speed keeps its size and its seat. mph stays on the baseline, keys keep one word where two do not fit. */
BX.large = (() => {
  const { body, duo, lit, hollow, art, put, cargo, seatWords, w, f, speed, key, spoken, pair, C } = BX;
  const A14 = [[8, 16], [10, 20], [12, 24], [14, 26], [18, 30], [20, 34], [24, 36], [30, 38], [100, 100]], a14 = s => { for (let i = 1; i < A14.length; i++) if (s <= A14[i][0]) { const [a, b] = A14[i - 1], [c, d] = A14[i]; return b + (d - b) * (s - a) / (c - a); } return s; }, x2 = s => 2 * s;
  const page = (T, { say, y = 474, step, what, where, help = '', q, b, faint, n, t = null, more = '', ws, hs, hc = '', slabY = 772, slabH = 100, muteLabel = 'Mute<br>this', mw = 136, icon = 34, cap = 80, base = 720, ks = 20 }) => {
    const S = t?.S, L = `font-size:${f(T(ks))}px`, kk = (i, s, c = '') => key(i, s, { s: icon, cls: c, style: L }), pl = (x, W, k) => `<div class="slab lamp" data-bg="#1b100b" style="left:${x}px;top:${slabY}px;width:${W}px;height:${slabH}px">${k.join('')}</div>`, lines = (what + '<br>' + where).split('<br>').length;
    return spoken(say, art(412, 915, put((faint ? hollow(b) : lit(b)) + q.svg, S) + (t?.svg ?? '')) + seatWords(q, S) + w('what', 24, y, what, `font-size:${ws}px;line-height:${step}px`) + w('where', 24, y + step * what.split('<br>').length, where, `font-size:${ws}px;line-height:${step}px`) + (help ? w('help', 24, y + step * lines + 3, help, `font-size:${hs}px${hc ? `;color:var(--${hc})` : ''}`) : '') + more)
      + speed(n, { h: cap, y: base, u: f(Math.min(T(27), 40)), quiet: 1 }) + key('muteone', muteLabel, { cls: 'mute' + (T === x2 ? ' tall' : ''), s: icon, style: `${L};left:${392 - mw}px;top:${base - 91}px;width:${mw}px;height:92px`, attr: 'aria-label="Mute this alert"' }) + pl(20, 108, [kk('stop', 'Stop')]) + pl(152, 240, [kk('sound', 'Sound'), kk('menu', 'Menu')]);
  };
  const alert = (n = 63) => page(a14, { say: 'Flock camera, ahead right, 410 feet, getting closer', y: 466, step: 56, ws: 56, what: 'Flock camera', where: 'Ahead, right', help: 'Getting closer', hs: 37, q: cargo('camera', '410', 'ft'), b: body('point', 35), n, mw: 146 });
  const nodist = (n = 6) => page(a14, { say: 'Radar controller, direction unknown', y: 466, step: 54, ws: 50, what: 'Radar controller', where: 'Direction unknown', q: { svg: `<g style="color:var(--ink)">${BX.pic('patrol', C[0], C[1] - 2, 204)}</g>`, c: 'ink' }, b: body('whole'), n, mw: 146 });
  const several = (n = 47) => { const b = duo('cut', 0), t = pair(b, 'point', 146, 'camera', { more: [36, 28] }); return page(a14, { say: 'Radar controller, ahead, about 450 feet. Flock camera, behind right, 0.2 miles. 3 more', y: 462, step: 54, ws: 52, what: 'Radar controller', where: 'Ahead', help: 'Flock camera, 0.2 mi', hs: 36, hc: 'ivory', t, more: w('help', t.more[0], t.more[1] - 18, '+3', 'font-size:37px;transform:translateX(-50%)'), q: cargo('patrol', '450', 'ft', { say: 'about' }), b, n, mw: 146 }); };
  const doubled = (n = 63) => page(x2, { say: 'Flock camera, ahead right, 410 feet, getting closer', y: 468, step: 68, ws: 70, what: 'Flock camera', where: 'Ahead, right', q: cargo('camera', '410', 'ft'), b: body('point', 35), n, mw: 148, slabH: 106, slabY: 770, icon: 32, muteLabel: 'Mute' });
  return { a14, x2, page, alert, nodist, several, doubled };
})();

/* THE SMALL PHONE, 360 x 640. The same order. The number is 96 high with one alert and with two: the second one stands in the line, with its own front. The helper goes first, then the distance of the second alert. */
BX.tiny = (() => {
  const { C, body, still, lit, art, put, cargo, seatWords, w, f, speed, key, controls, spoken, small, mute } = BX, W = 360, H = 640, sp = { y: 516, h: 60, W, H, u: 25 }, slab = { x: 20, y: 540, W: 320, h: 76, stop: 92 }, M = 'left:216px;top:444px;width:124px;height:72px';
  const calm = (n = 63) => { const k = .84; return art(W, H, put(still(body('rest')), { x: 180 - C[0] * k, y: 30 - 44 * k, k })) + w('state', 24, 402, 'Listening', 'font-size:40px') + speed(n, sp) + controls(slab); };
  const alert = (n = 63) => { const k = .86, S = { x: 180 - C[0] * k, y: 25 - 24 * k, k }, q = cargo('camera', '410', 'ft'); return spoken('Flock camera, ahead right, 410 feet, getting closer', art(W, H, put(lit(BX.duo('point', 35), { glow: .5 }) + q.svg, S)) + seatWords(q, S) + w('what', 24, 346, 'Flock camera', 'font-size:42px') + w('where', 24, 388, 'Ahead, right', 'font-size:42px')) + speed(n, { ...sp, quiet: 1 }) + mute(M) + controls({ ...slab, lamp: 1 }); };
  const several = (n = 47) => { const b = body('cut', 0, { area: 79000, reach: 186 }), q = cargo('patrol', '450', 'ft', { say: 'about' }), k = .86, S = { x: 180 - C[0] * k, y: 25 - 28 * k, k };
    return spoken('Radar controller, ahead, about 450 feet. Flock camera, behind right, 0.2 miles. 3 more', art(W, H, put(lit(b, { glow: .5 }) + q.svg, S) + small('point', 146, 'camera', 44, 420, 20)) + seatWords(q, S) + w('what', 24, 328, 'Radar controller', 'font-size:38px') + w('where', 24, 364, 'Ahead', 'font-size:38px') + w('help', 74, 408, 'Flock camera, 0.2 mi', 'font-size:25px;color:var(--ivory)') + w('help', 340, 408, '+3', 'font-size:26px;transform:translateX(-100%)')) + speed(n, { ...sp, quiet: 1 }) + mute(M) + controls({ ...slab, lamp: 1 }); };
  return { calm, alert, several };
})();
