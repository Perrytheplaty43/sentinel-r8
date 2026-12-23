/* THE BOARD. One alert = one row. Every row has the same seats:
 *   dial (which way) | name bar (what, trend) | distance (how far) | fine print (time, span, signal) | lane (how far to scale, how sure, which way it moves)
 * All lanes share one bent scale, 50 ft to 5 mi, always the same. It starts at the own car, so an arrow to the car is "closer".
 * How sure has one form everywhere: "exact" and one pin, or the two ends in feet and a band.
 * Row height = free height / number of rows. The lead is a filled name bar. It moves; rows do not. */
(() => {
  const DAY = { K: '#000000', W: '#ffffff', G1: '#c9c9c9', G2: '#9b9b9b', G3: '#707070', G4: '#444444', G5: '#1f1f1f' };
  const NIGHT = { K: '#000000', W: '#b8b8b8', G1: '#a2a2a2', G2: '#979797', G3: '#5c5c5c', G4: '#383838', G5: '#151515' };
  let C = DAY;
  const CAP = .7; // height of a figure / font size in Barlow
  document.body.insertAdjacentHTML('beforeend', '<svg width="0" height="0" style="position:absolute;visibility:hidden"><text font-size="100"></text></svg>');
  const ruler = document.body.lastElementChild.firstChild; let seen = {};
  const wid = (s, size, w = 600) => { const k = w + s; if (!(k in seen)) { ruler.setAttribute('font-weight', w); ruler.textContent = s; seen[k] = ruler.getComputedTextLength(); } return seen[k] * size / 100; };
  const r1 = n => Math.round(n * 10) / 10;

  /* ---------- small parts ---------- */
  const T = (x, base, s, size, { w = 600, fill = C.W, a = 'start', alert = 0 } = {}) =>
    `<text x="${r1(x)}" y="${r1(base)}" font-size="${r1(size)}" font-weight="${w}" fill="${fill}" text-anchor="${a}"${alert ? ' data-alert' : ''}>${s}</text>`;
  const R = (x, y, w, h, fill, r = 0) => `<rect x="${r1(x)}" y="${r1(y)}" width="${r1(w)}" height="${r1(h)}" rx="${r}" fill="${fill}"/>`;
  const icon = (k, x, y, s, fill, mode = 'solid') => `<g transform="translate(${r1(x)} ${r1(y)}) scale(${s / 48})" style="color:${fill}">${HK.glyph(k, s < 40 ? mode + '24' : mode)}</g>`;
  const pol = (cx, cy, r, d) => { const t = (d - 90) * Math.PI / 180; return [r1(cx + r * Math.cos(t)), r1(cy + r * Math.sin(t))]; };
  const arc = (cx, cy, r, a, b) => `M${pol(cx, cy, r, a)}A${r1(r)} ${r1(r)} 0 ${b - a > 180 ? 1 : 0} 1 ${pol(cx, cy, r, b)}`;
  const ring = (cx, cy, r0, r, a, b) => `${arc(cx, cy, r, a, b)}L${pol(cx, cy, r0, b)}A${r1(r0)} ${r1(r0)} 0 ${b - a > 180 ? 1 : 0} 0 ${pol(cx, cy, r0, a)}Z`;
  const RIM = .88; // ring radius / dial radius: a bearing dot sits on the ring and may stand out of it. Rings, not dots, line up with the text edge.
  const comma = s => s.replace(/\d{4,}/g, n => (+n).toLocaleString('en-US'));
  const feet = n => n.toLocaleString('en-US');

  /* ---------- direction ---------- */
  // Every answer is a list of [centre, half width]; soft = the app cannot say where in it
  function where(a) {
    const r = a.rel;
    if (a.bearing != null) return { arcs: [[a.bearing, a.bearingUnc]], point: a.bearingUnc <= 15 };
    if (r === 'unknown') return { all: 1 };
    if (r === 'beside') return a.sideKnown === false || !a.side ? { arcs: [[-90, 30], [90, 30]], soft: 1 } : { arcs: [[a.side === 'left' ? -90 : 90, 30]] };
    const [c, h] = { ahead: [0, 55], 'ahead left': [-37.5, 37.5], 'ahead right': [37.5, 37.5], behind: [180, 55] }[r];
    return { arcs: [[c, a.bearingUnc ?? h]] };
  }
  const words = a => { if (a.bearing != null) { const b = Math.abs(a.bearing), side = a.bearing < 0 ? 'left' : 'right';
      return b <= 15 ? 'Ahead' : b < 75 ? 'Ahead, ' + side : b <= 105 ? 'On your ' + side : b < 165 ? 'Behind, ' + side : 'Behind you'; }
    return ({ ahead: 'Ahead', 'ahead left': 'Ahead, left', 'ahead right': 'Ahead, right', behind: 'Behind you', beside: a.side ? 'On your ' + a.side : 'Left or right', unknown: 'Direction unknown' })[a.rel]; };

  function car(cx, cy, R0, fill) { // own car from above, nose up
    const w = R0 * .27, h = R0 * .5, x = cx - w / 2, y = cy - h / 2;
    return `<path fill="${fill}" fill-rule="evenodd" d="M${r1(x)} ${r1(y + h * .24)}Q${r1(x)} ${r1(y)} ${r1(cx)} ${r1(y)}Q${r1(x + w)} ${r1(y)} ${r1(x + w)} ${r1(y + h * .24)}V${r1(y + h * .92)}Q${r1(x + w)} ${r1(y + h)} ${r1(x + w * .86)} ${r1(y + h)}H${r1(x + w * .14)}Q${r1(x)} ${r1(y + h)} ${r1(x)} ${r1(y + h * .92)}ZM${r1(x + w * .2)} ${r1(y + h * .46)}H${r1(x + w * .8)}L${r1(x + w * .7)} ${r1(y + h * .32)}H${r1(x + w * .3)}Z"/>`;
  }
  function dial(a, cx, cy, R0, dim) {
    const tiny = R0 < 40, sw = Math.max(tiny ? 6.5 : 5, R0 * .1), rr = R0 * (tiny ? .93 : RIM), hot = dim ? C.G1 : C.W, soft = dim ? C.G4 : C.G3; let s = '';
    // the ring is four dark seats, ahead 110, beside 70 and 70, behind 110 degrees: the same sectors the app can answer with
    const gp = tiny ? 7 : 4; if (!(a && a.rel === 'unknown')) for (const [c, h] of [[0, 55], [90, 35], [180, 55], [270, 35]]) s += `<path d="${arc(cx, cy, rr, c - h + gp / 2, c + h - gp / 2)}" fill="none" stroke="${C.G4}" stroke-width="${r1(Math.max(3, R0 * .035))}"/>`;
    if (!a) return s + car(cx, cy, R0, C.G3);
    const q = where(a), me = tiny ? `<circle cx="${r1(cx)}" cy="${r1(cy)}" r="${r1(R0 * .13)}" fill="${C.G1}"/>` : car(cx, cy, R0, dim ? C.G2 : C.G1);
    if (q.all) { const n = 12, st = 360 / n;
      for (let i = 0; i < n; i++) s += `<path d="${arc(cx, cy, rr, i * st + 5, (i + 1) * st - 5)}" fill="none" stroke="${hot}" stroke-width="${r1(sw)}"/>`;
      return s + T(cx, cy + R0 * .82 * CAP / 2, '?', R0 * .82, { a: 'middle', fill: hot, w: 700, alert: 1 }); }
    // straight ahead: a thin line from the nose to the ring, so that a small lean shows as a lean
    if (q.point) s += `<path d="M${pol(cx, cy, R0 * (tiny ? .3 : .33), 0)}L${pol(cx, cy, rr, 0)}" stroke="${Math.abs(a.bearing) < 30 ? C.G3 : C.G4}" stroke-width="2"/>`;
    for (const [c, h] of q.arcs) {
      s += `<path d="${ring(cx, cy, R0 * (tiny ? .28 : .4), rr - sw / 2 - 1.5, c - h, c + h)}" fill="${soft}"/>`;
      if (q.point) { const out = tiny ? R0 * .72 : rr, [x, y] = pol(cx, cy, R0 * (tiny ? .13 : .36), c), [u, v] = pol(cx, cy, out, c);
        s += `<path d="M${x} ${y}L${u} ${v}" stroke="${hot}" stroke-width="${r1(Math.max(tiny ? 5.5 : 4, R0 * .075))}"/><circle cx="${u}" cy="${v}" r="${r1(Math.max(7, R0 * (tiny ? .25 : .17)))}" fill="${hot}"/>`; }
      else if (q.soft) for (let i = 0; i < 4; i++) s += `<path d="${arc(cx, cy, rr, c - h + i * h / 2 + 3, c - h + (i + 1) * h / 2 - 3)}" fill="none" stroke="${hot}" stroke-width="${r1(sw)}"/>`;
      else s += `<path d="${arc(cx, cy, rr, c - h, c + h)}" fill="none" stroke="${hot}" stroke-width="${r1(sw)}"/>`;
    }
    return s + me;
  }

  /* ---------- distance to scale: one scale for every lane, in every frame ---------- */
  const LO = 50, HI = 26400, MAJOR = [[100, '100 ft'], [1000, '1,000 ft'], [5280, '1 mi'], [26400, '5 mi']], MINOR = [200, 500, 2640, 10560];
  const X = (ft, x, w) => x + w * Math.log(Math.min(HI, Math.max(LO, ft)) / LO) / Math.log(HI / LO);
  const carR = h => Math.min(62, Math.max(36, h * 1.6)), NOSE = h => Math.round(carR(h) * .27 + 6); // room for the own car at the zero end of a lane
  function lane(a, x, y, w, h, dim, mute) {
    const m = y + h / 2, hot = dim ? C.G1 : C.W, o = NOSE(h); const me = car(x + carR(h) * .135, m, carR(h), !a ? C.G3 : dim ? C.G2 : C.G1); let s = me; x += o; w -= o; s += R(x, m - 1.5, w, 3, C.G4);
    for (const [f] of MAJOR) s += R(Math.min(X(f, x, w), x + w - 1.25) - 1.25, y, 2.5, h, C.G4);
    for (const f of MINOR) s += R(X(f, x, w) - 1, y + h * .28, 2, h * .44, C.G4);
    if (!a) return s;
    if (a.ft == null && a.minFt == null) { // no distance: the lane says so and shows nothing that could be read as one
      const t = 'no distance', z = Math.min(26, Math.max(20, h * .7)), tw = wid(t, z, 500) + 16;
      let d = ''; for (let u = x; u < x + w - 6; u += 14) d += R(u, m - 1.5, 7, 3, C.G2);
      return me + (mute ? d : d + R(x + w / 2 - tw / 2, y, tw, h, C.K) + T(x + w / 2, m + z * CAP / 2, t, z, { w: 500, fill: C.G1, a: 'middle', alert: 1 }));
    }
    const st = Math.max(5, h * .16), ah = h * .74, aw = h * .56; let lo, hi;
    if (a.minFt != null) { // span: two clear ends, the estimate as a full stem inside
      lo = X(a.minFt, x, w); hi = X(a.maxFt, x, w);
      s += R(lo, y + h * .17, hi - lo, h * .66, dim ? C.G4 : C.G3) + R(lo - 1.5, y, 3, h, hot) + R(hi - 1.5, y, 3, h, hot); lo -= 1.5; hi += 1.5;
    }
    if (a.ft != null) { const p = X(a.ft, x, w); s += R(p - st / 2, y, st, h, hot); if (lo == null) { lo = p - st / 2; hi = p + st / 2; } }
    const tip = (e, d) => `<path fill="${hot}" stroke="${C.K}" stroke-width="2" paint-order="stroke" d="M${r1(e + d * 2.5)} ${r1(m - ah / 2)}L${r1(e + d * (2.5 + aw))} ${r1(m)}L${r1(e + d * 2.5)} ${r1(m + ah / 2)}Z"/>`;
    if (a.trend === 'closer') s += tip(lo, -1); if (a.trend === 'away') s += tip(hi, 1);
    return s;
  }
  function labels(x, base, w, lh, size = 19) {
    x += NOSE(lh); w -= NOSE(lh); let end = -99, s = '';
    for (const [f, t0] of MAJOR.filter((m, i) => w < 100 ? i === 2 : w < 136 ? i % 2 === 0 : i < (w < 215 ? 3 : 4))) {
      const t = f === 1000 && w < 215 ? '1,000' : t0, tw = wid(t, size, 500), u = Math.min(x + w - tw, Math.max(x, X(f, x, w) - tw / 2, end + 9)); s += T(u, base, t, size, { w: 500, fill: C.G2 }); end = u + tw; }
    return s;
  }

  /* ---------- numbers and words ---------- */
  function split(a) { const s = comma(a.say), i = s.lastIndexOf(' '); return [s.slice(0, i), s.slice(i + 1)]; }
  // the number, its unit, and "exact" over the unit (beside it when the row is too low; tag 2: nothing stands above, so it may rise a little)
  function geo(a, z, tag) {
    const [n, u] = split(a), us = Math.max(24, z * .46), nw = wid(n, z, 700), gap = z * .1, uw = wid(u, us), ts = Math.max(20, Math.min(28, z * .32)), tw = tag && a.exact ? wid('exact', ts) : 0, over = us * .76 + 4 + ts * .66 <= z * CAP + (tag === 2 ? 12 : 4);
    return { n, u, us, nw, gap, uw, ts, tw, over, w: nw + gap + (!tw ? uw : over ? Math.max(uw, tw) : uw + 8 + tw) };
  }
  function number(a, x, base, z, max, dim, tag) { // returns [svg, right edge]
    const fill = dim ? C.G1 : C.W;
    if (!a.say) return ['', x];
    let g = geo(a, z, tag); while (z > 30 && g.w > max) g = geo(a, z -= .5, tag);
    const ux = x + g.nw + g.gap;
    return [`<text x="${r1(x)}" y="${r1(base)}" font-weight="700" font-size="${r1(z)}" fill="${fill}" data-alert>${g.n}<tspan dx="${r1(g.gap)}" font-size="${r1(g.us)}" font-weight="600">${g.u}</tspan></text>`
      + (g.tw ? T(g.over ? ux : ux + g.uw + 8, g.over ? base - g.us * .76 - 5 : base, 'exact', g.ts, { fill, alert: 1 }) : ''), x + g.w];
  }
  // seconds until he is there: "in 17 s"
  const inZ = z => Math.max(20, z * .6), etaW = (t, z) => wid('in', inZ(z), 500) + z * .2 + wid(t, z);
  const eta = (x, base, t, z, a = 'end') => `<text x="${r1(a === 'end' ? x - etaW(t, z) : x)}" y="${r1(base)}" font-size="${r1(inZ(z))}" font-weight="500" fill="${C.W}" data-alert>in<tspan dx="${r1(z * .2)}" font-size="${r1(z)}" font-weight="600">${t}</tspan></text>`;
  function bars(n, x, y, w, h, dim) { // signal, eight steps
    const g = Math.max(2, w * .035), b = (w - 7 * g) / 8; let s = '';
    for (let i = 0; i < 8; i++) { const k = h * (.3 + .1 * i); s += i < n ? R(x + i * (b + g), y + h - k, b, k, dim ? C.G2 : C.W) : R(x + i * (b + g), y + h - 3, b, 3, C.G3); }
    return s;
  }
  const trend = a => a.passed ? 'Passed' : a.trend === 'closer' ? (a.fastClosing ? 'Closing fast' : 'Closer') : a.trend === 'away' ? 'Away' : 'Steady';
  // what else is known, most useful first: {t: seconds} {s: short words} {b: signal}
  function facts(a) {
    const o = [];
    if (a.etaS != null) o.push({ t: a.etaS + ' s' });
    if (a.minFt != null && !a.coarse) o.push({ s: feet(a.minFt) + '–' + feet(a.maxFt) + ' ft', hot: 1 });
    if (a.muted) o.push({ s: 'muted' });
    if (a.memory) o.push({ s: 'memory' });
    if (a.ageMin != null) o.push({ s: a.ageMin + ' min old' });
    if (a.altFt) o.push({ s: feet(a.altFt) + ' ft up' });
    if (a.circling) o.push({ s: 'circling' });
    if (a.strength != null && a.etaS == null) o.push({ b: a.strength });
    return o;
  }
  // the same in words, for rows with a line of their own for it
  const extra = a => a.memory ? 'from memory' : a.ageMin != null ? a.ageMin + ' min old' : a.altFt ? feet(a.altFt) + ' ft up' : '';
  const sure = a => a.noDistance ? '' : a.exact ? 'Exact' + (extra(a) ? ', ' + extra(a) : '') : a.coarse ? '' : feet(a.minFt) + ' to ' + feet(a.maxFt) + ' ft';
  const iconOf = a => a.memory ? 'memory' : a.kind;
  const modeOf = a => a.passed || a.muted || a.confidence !== 'high' ? 'outline' : 'solid';
  const dimOf = a => !!(a.passed || a.muted);
  const nameOf = a => a.kind === 'r8' ? a.name + ' ' + a.ghz : a.name;

  // The name bar: what it is and how it moves. Filled = this one leads.
  let nameMax = 99, nameMin = 99, moved = false; // moved: the trend word did not fit in the last bar drawn
  function bar(a, x, y, w, h, lead, noTrend) {
    const ink = lead ? C.K : dimOf(a) ? C.G1 : C.W, p = w < 250 ? 5 : 8, ic = r1(Math.max(21, h * (w < 250 ? .72 : .78))), gap = w < 250 ? 8 : 16, mid = y + h / 2, room = w - 3 * p - ic;
    let z = Math.min(nameMax, Math.max(20, h * .7)), tz = Math.min(Math.max(19.5, h * .68), nameMax + .5), t = noTrend ? '' : trend(a);
    const fits = () => wid(nameOf(a), z) + (t ? wid(t, tz) + gap : 0) <= room;
    while (!fits() && z > 19.5) { z -= .5; tz = Math.max(19.5, Math.min(tz, z)); }
    moved = !!t && !fits(); if (moved) { t = ''; z = Math.min(nameMax, Math.max(20, h * .7)); while (!fits() && z > 19) z -= .5; }
    nameMin = Math.min(nameMin, z);
    return (lead ? R(x, y, w, h, C.W, 6) : '') + icon(iconOf(a), x + p, mid - ic / 2, ic, ink, modeOf(a))
      + T(x + 2 * p + ic, mid + z * CAP / 2, nameOf(a), z, { fill: ink, alert: 1 })
      + (t ? T(x + w - p, mid + tz * CAP / 2, t, tz, { fill: lead ? C.K : dimOf(a) ? C.G1 : C.W, a: 'end', alert: 1 }) : '');
  }
  const plus = (a, f) => { const t = { s: trend(a), hot: !dimOf(a) }; return !moved ? f : f[0]?.hot ? [f[0], t] : [t, ...f]; };
  // the big seat: the number, or the signal in eight steps, or the plain words. Never an invented distance
  function how(a, x, base, z, max, dim, tag) {
    if (a.say) return number(a, x, base, z, max, dim, tag)[0];
    if (a.strength) { const bw = Math.min(z * 1.9, max * .62), t = a.strength + ' of 8', tz = Math.max(20, Math.min(26, z * .36)); return bars(a.strength, x + 4, base - z * CAP, bw, z * CAP, dim) + T(x + bw + 16, base, t, tz, { w: 500, fill: C.G1, alert: 1 }); }
    let q = z * .62; while (q > 24 && wid('No distance', q, 700) > max) q -= .5; return T(x, base, 'No distance', q, { w: 700, fill: dim ? C.G1 : C.W, alert: 1 });
  }

  /* ---------- rows ---------- */
  // three to five rows, upright: dial, then bar / number / lane
  const tightLane = h => h < 100 ? 15 : Math.min(34, Math.max(24, h * .2));
  const tightCol = (x, w, h) => { const D = Math.min(h + 2, w * .32); return [D, x + D * RIM + 15]; };
  function rowTight(a, x, y, w, h, lead) {
    const [D, zx] = tightCol(x, w, h), zw = x + w - zx, dim = dimOf(a), short = h < 100, bh = short ? 26 : Math.min(38, Math.max(29, h * .225)), lh = tightLane(h);
    let s = dial(a, x + D * RIM / 2, y + h / 2, D / 2, dim) + bar(a, zx, y + 2, zw, bh, lead) + lane(a, zx, y + h - lh - (short ? 0 : 2), zw, lh, dim, !a.strength), fs = short || w < 350 ? 20 : 22;
    const top = y + 2 + bh, bot = y + h - lh - 2, z = short ? 41 : lead ? 72 : w < 350 ? 60 : 64, base = top + (bot - top + z * CAP) / 2, ct = base - z * CAP;
    if (!a.say && !a.strength) return s + how(a, zx + 4, base, z, zw - 12, dim);
    if (a.noDistance && a.strength && !short) return s + bars(a.strength, zx + 8, ct, 130, z * CAP) + T(zx + zw - 8, base - 26, 'signal', 20, { w: 500, fill: C.G1, a: 'end', alert: 1 }) + T(zx + zw - 8, base, a.strength + ' of 8', 24, { a: 'end', alert: 1 });
    if (!a.say) return s + how(a, zx + 4, base, z, zw - 12, dim);
    if (a.coarse && !moved) return s + number(a, zx + 4, base, short ? z : 56, zw - 12, dim)[0] + bars(a.strength, zx + zw - 54, short ? base - 18 : base - 64 * CAP - 10, 46, short ? 18 : 15, dim);
    const f = plus(a, facts(a)).slice(0, short ? 1 : 2), rx = zx + zw - 8, fw = f.map(k => k.t ? etaW(k.t, 30) : k.s ? wid(k.s, fs, k.hot ? 600 : 500) : 54), nx = zx + 3;
    // the first line of the fine print may stand above the unit, the second one beside it
    f.forEach((k, i) => { if (k.hot && /\d ft$/.test(k.s) && (w < 350 || fw[i] > 104)) { k.s = k.s.replace(' ft', ''); fw[i] = wid(k.s, fs, 600); } });
    const fit = q => { const g = geo(a, q, 1); return f.length === 2 && fw[0] > fw[1] && !f[0].t && !a.exact ? Math.max(g.nw + 7 + fw[0], g.w + 8 + fw[1]) : g.w + 9 + Math.max(0, ...fw); };
    let q = z; while (q > 40 && nx + fit(q) > rx) q -= .5; s += number(a, nx, base, q, 999, dim, 1)[0];
    f.forEach((k, i) => { const one = f.length === 1, b = one || i ? base : k.t ? base - 24 : base - 28;
      s += k.t ? eta(rx, b, k.t, 30) : k.s ? T(rx, b, k.s, fs, { a: 'end', w: k.hot ? 600 : 500, fill: k.hot && !dim ? C.W : C.G1, alert: 1 }) : bars(k.b, rx - 54, b - 22, 54, 22, dim); });
    return s;
  }
  // three rows, upright: bar and lane go over the full width
  function rowWide(a, x, y, w, h, lead, own) {
    const bh = 40, lh = 32, lb = own ? 20 : 0, dim = dimOf(a), D = h - bh - lh - lb - 7, zx = x + D * RIM + 20, zw = x + w - zx, cy = y + bh + 4 + D / 2, z = lead ? 86 : 80, fz = 25, time = a.etaS != null ? a.etaS + ' s' : '';
    const t0 = cy - (z * CAP + 15 + fz * CAP) / 2, base = t0 + z * CAP, b = base + 15 + fz * CAP, rx = x + w - 2;
    let s = bar(a, x, y, w, bh, lead) + dial(a, x + D * RIM / 2 + 1, cy, D / 2, dim) + lane(a, x, y + h - lh - lb, w, lh, dim, !a.strength) + (own ? labels(x, y + h - 2, w, lh) : '') + how(a, zx, base, z, zw - 2 - (time ? etaW(time, 40) + 12 : 0), dim);
    if (time) s += eta(rx, base, time, 40);
    const l = [sure(a), a.muted ? 'muted ' + a.muted : '', a.circling ? 'circling' : '', moved ? trend(a) : ''].filter(Boolean);
    if (l[0]) s += T(zx + 1, b, l[0], fz, { fill: dim ? C.G1 : C.W, alert: 1 });
    if (l[1]) s += T(rx, b, l[1], fz, { a: 'end', w: 500, fill: C.G1, alert: 1 }); else if (a.say && a.strength != null) s += bars(a.strength, rx - 72, b - 24, 72, 24, dim);
    return s;
  }
  // two rows, upright: the one-alert row at half height
  function rowTwo(a, x, y, w, h, lead) {
    const bh = 44, lh = 36, lb = 21, dim = dimOf(a), z0 = 101, nb = y + h - lh - lb - 15, D = h - bh - lh - lb - 15 - z0 * CAP - 14, dy = y + bh + 6, zx = x + D * RIM + 24, rx = x + w, time = a.etaS != null ? a.etaS + ' s' : '';
    let s = bar(a, x, y, w, bh, lead) + dial(a, x + D * RIM / 2 + 1, dy + D / 2, D / 2, dim) + lane(a, x, y + h - lh - lb, w, lh, dim, !a.strength) + labels(x, y + h - 2, w, lh) + how(a, x - 2, nb, z0, w, dim);
    const l1 = dy + 6 + 32 * CAP, l3 = dy + D - 6, sz = 27;
    s += T(zx, l1, words(a), 32, { fill: dim ? C.G1 : C.W, alert: 1 }) + (sure(a) ? T(zx, l1 + 15 + sz * CAP, sure(a), sz, { fill: dim ? C.G1 : C.W, alert: 1 }) : '');
    if (a.muted) return s + T(zx, l3 - 20, 'Muted ' + a.muted, 25, { w: 500, fill: C.G1, alert: 1 }) + key(rx - 104, dy + D - 58, 104, 60, 30, 'Undo', C.G5, word(null, 'Undo', 26));
    if (time && !dim) s += eta(zx, l3, time, 50, 'start');
    if (a.strength != null && a.say) s += bars(a.strength, time ? rx - 96 : zx, l3 - 36, time ? 96 : 124, 36, dim); else if (a.circling) s += T(zx, l3, 'circling', sz, { w: 500, fill: C.G1, alert: 1 });
    return s;
  }
  // one alert, upright: the same seats, all of them as large as they go
  function rowOne(a, x, y, w, h) {
    const low = h < 520, bh = low ? 48 : 58, dim = dimOf(a), lh = low ? 42 : 58, D = low ? 168 : Math.min(w * .69, h - 58 - 58 - 34 - 184), dy = y + bh + (low ? 2 : 10), cx = x + D * RIM / 2 + 1, cy = dy + D / 2, zx = x + D * RIM + 28, right = x + w;
    let s = bar(a, x, y, w, bh, 1) + dial(a, cx, cy, D / 2, dim);
    const time = facts(a).find(k => k.t), wo = a.rel === 'unknown' ? ['Direction', 'unknown'] : a.rel === 'beside' && !a.side ? ['Left or', 'right'] : words(a).split(', ').map((t, i, l) => i < l.length - 1 ? t + ',' : t);
    // right of the dial: which way in words, seconds to go, signal
    let b = dy + D * (1 - RIM) / 2 + 30 * CAP; const st = [];
    if (low) { s += T(zx, b, words(a), 30, { alert: 1 }); } else wo.forEach(t => { s += T(zx, b, t, 30, { alert: 1 }); b += 32; });
    if (time) { let tz = low ? 58 : 72; while (etaW(time.t, tz) > right - zx) tz -= .5; s += eta(zx, cy + tz * CAP / 2 + (low ? 4 : 16), time.t, tz, 'start'); }
    if (a.strength != null) { const by = dy + D * (1 + RIM) / 2; s += low ? bars(a.strength, zx, by - 32, Math.min(130, right - zx), 32, dim) : bars(a.strength, zx, by - 40 - 26, right - zx, 40, dim) + T(zx, by, 'signal ' + a.strength + ' of 8', 21, { w: 500, fill: C.G1, alert: 1 }); }
    const ly = y + h - lh - 30, top = dy + D, z = low ? 122 : 156, sg = low ? 14 : 20;
    if (a.noDistance) { const zz = low ? 62 : 74, bb = top + (ly - top) / 2 + zz * CAP / 2 - 18; s += T(x, bb, 'No distance', zz, { w: 700, alert: 1 }) + T(x + 2, bb + 40, a.rangeHidden ? 'Shown above 10 mph' : a.kind === 'r8' ? 'The R8 gives none' : 'Not known yet', 32, { alert: 1 }); }
    else { const say = a.exact ? 'Exact, within ' + a.errFt + ' ft' + (extra(a) ? ', ' + extra(a) : '') : 'Between ' + feet(a.minFt) + ' and ' + feet(a.maxFt) + ' ft', sub = Math.min(low ? 28 : 32, (w - 4) / wid(say, 1)); let zz = z; while (geo(a, zz).w > w) zz -= 1; const blk = zz * CAP + sg + sub * CAP, bb = top + (ly - top - blk) / 2 + zz * CAP;
      s += number(a, x - 4, bb, zz, w + 4, dim)[0] + T(x + 2, bb + sg + sub * CAP, say, sub, { alert: 1 }); }
    return s + lane(a, x, ly, w, lh, dim, 1) + (a.noDistance ? '' : labels(x, y + h - 4, w, lh, 21));
  }
  // one alert, sideways
  function rowOneL(a, x, y, w, h) {
    const D = Math.min(h, w * .4), zx = x + D * RIM + 34, zw = x + w - zx, low = h < 330, bh = low ? 42 : 54, lh = low ? 38 : 46, bz = low ? 112 : 142; let s = dial(a, x + D * RIM / 2, y + h / 2, D / 2) + bar(a, zx, y, zw, bh, 1);
    const time = a.etaS != null ? a.etaS + ' s' : '', ly = y + h - lh - 28, tw = time ? etaW(time, 66) : 0, t0 = y + bh;
    const ex = extra(a), say = a.noDistance ? words(a) + (a.rangeHidden ? ', distance above 10 mph' : '') : words(a) + (a.exact ? ', exact within ' + a.errFt + ' ft' + (ex ? ', ' + ex : '') : a.coarse ? '' : ', ' + feet(a.minFt) + ' to ' + feet(a.maxFt) + ' ft');
    const bw = a.strength != null && a.say ? (low ? 70 : 92) : 0, fz = Math.min(low ? 25 : 29, (zw - bw - 14) / wid(say, 1)), blk = bz * CAP + 18 + fz * CAP, bb = t0 + (ly - t0 - blk) / 2 + bz * CAP;
    s += how(a, zx - 3, bb, bz, zw - tw - 14);
    if (time) s += eta(x + w, bb, time, 66);
    s += T(zx, bb + 18 + fz * CAP, say, fz, { alert: 1 });
    if (bw) s += bars(a.strength, x + w - bw, bb + 18 + fz * CAP - (low ? 24 : 28), bw, low ? 24 : 28);
    return s + lane(a, zx, ly, zw, lh, false, !a.strength) + (a.noDistance ? '' : labels(zx, y + h - 2, zw, lh, 21));
  }
  // sideways, two or three rows: bar on top; number and lane side by side
  const midCol = (x, w, h) => { const D = Math.min(h + 2, w * .3), zx = x + D * RIM + 16; return [D, zx, zx + (x + w - zx) * .485 + 6]; };
  function rowMid(a, x, y, w, h, lead) {
    const [D, zx, lx] = midCol(x, w, h), zw = x + w - zx, lw = x + w - lx, dim = dimOf(a), bh = Math.min(48, Math.max(31, h * .29)), lh = Math.min(42, Math.max(26, h * .25)), z = Math.min(100, (h - bh) * (lead ? 1.03 : .95));
    let s = dial(a, x + D * RIM / 2, y + h / 2, D / 2, dim) + bar(a, zx, y + 1, zw, bh, lead);
    const base = y + bh + 1 + (h - bh - 1 + z * CAP) / 2, f = plus(a, facts(a).filter(k => !(k.b && !a.say))), fz = Math.max(20, Math.min(26, h * .17)), b = y + h - lh - 11;
    s += how(a, zx + 4, base, z, lx - zx - 14, dim, 1) + lane(a, lx, y + h - lh - 3, lw, lh, dim, !a.strength);
    f.slice(0, 2).forEach((k, i) => { s += k.b ? bars(k.b, x + w - 62, b - 17, 54, 18, dim) : k.t ? eta(lx, b, k.t, fz * 1.25, 'start') : T(i ? x + w - 8 : lx, b, k.s, fz, { a: i ? 'end' : 'start', w: k.hot ? 600 : 500, fill: k.hot && !dim ? C.W : C.G1, alert: 1 }); });
    return s;
  }
  // sideways, four or five rows: one line each, five columns
  const COL = (x, w, h) => { const t = w < 500, D = Math.min(h + 1, 104), nx = x + D * .95 + (t ? 9 : 14), nw = t ? 158 : 233, dx = nx + nw + (t ? 8 : 12), dw = t ? 134 : 186, lx = dx + dw + (t ? 8 : 12); return { D, nx, nw, dx, dw, lx, lw: x + w - lx }; };
  function rowLine(a, x, y, w, h, lead) {
    const c = COL(x, w, h), t = w < 500, bh = t ? 27 : Math.min(38, 34 * h / 67), zb = t ? 50 : 66, z = lead ? (t ? 54 : 72) : zb, f = facts(a).filter(k => !(k.b && !a.say)).slice(0, 2), b = y + h - (t ? 5 : 7), dim = dimOf(a), tz = t ? 19.5 : 21.5, fq = 19.5, rx = c.nx + c.nw - 8;
    let s = dial(a, x + c.D * .475, y + h / 2, c.D / 2, dim) + bar(a, c.nx, y + 1, c.nw, bh, lead, 1) + how(a, c.dx, y + h / 2 + zb * CAP / 2, z, c.dw, dim, 2) + lane(a, c.lx, y + h / 2 - (t ? 12 : 16), c.lw, t ? 24 : 32, dim, c.lw < 150 || !a.strength);
    s += T(c.nx + 8, b, trend(a), tz, { fill: dim ? C.G1 : C.W, alert: 1 });
    const kw = k => k.b ? 50 : k.t ? etaW(k.t, 25) : wid(k.s, fq, k.hot ? 600 : 500), left = c.nx + 8 + wid(trend(a), tz) + 8;
    while (f.length > (t ? 0 : 1) && rx - left < f.reduce((q, k) => q + kw(k) + 8, -8)) f.pop();
    let u = rx; f.reverse().forEach(k => { s += k.b ? bars(k.b, u - 50, b - 18, 50, 18, dim) : k.t ? eta(u, b, k.t, 25) : T(u, b, k.s, fq, { a: 'end', w: k.hot ? 600 : 500, fill: k.hot && !dim ? C.W : C.G1, alert: 1 }); u -= kw(k) + 8; });
    return s;
  }

  /* ---------- speed, count, state ---------- */
  function speed(S, x, base, z) { if (S.mph > 99) z *= .86; return `<text x="${x}" y="${base}" font-size="${z}" font-weight="700" fill="${C.W}">${S.mph}<tspan dx="5" font-size="20" font-weight="500" fill="${C.G1}">mph</tspan></text>`; }
  // how many ahead, beside, behind: three fixed places, an empty one is only its dark sign
  function count(S, x, base, z) {
    const n = { a: 0, b: 0, c: 0 }; for (const a of S.alerts) n[a.rel.startsWith('ahead') ? 'a' : a.rel === 'beside' ? 'b' : a.rel === 'behind' ? 'c' : 'u']++;
    const g = z * .68, m = base - z * CAP / 2, dw = wid('0', z, 700); let s = '', u = x;
    const tri = (cx, r, on) => `<path fill="${on ? C.W : C.G4}" d="M0 ${-g / 2}L${g / 2} ${g / 2}H${-g / 2}Z" transform="translate(${r1(cx)} ${r1(m)}) rotate(${r})"/>`;
    const put = (gl, w, v) => { s += gl(u, v > 0); if (v) s += T(u + w + 5, base, v, z, { w: 700 }); u += w + 5 + dw + z * .3; };
    put((p, on) => tri(p + g / 2, 0, on), g, n.a);
    put((p, on) => tri(p + g / 2, -90, on) + tri(p + g * 1.5 + 3, 90, on), g * 2 + 3, n.b);
    put((p, on) => tri(p + g / 2, 180, on), g, n.c);
    return s;
  }
  function state(S, x, base, z = 20) {
    const u = S.alerts.filter(a => a.rel === 'unknown').length, m = S.alerts.filter(a => a.muted).length; let s = '', t = S.alerts.length ? 'Listening' : '', w = 500, fill = C.G1;
    if (S.edition === 'lab') { s = R(x, base - 17.5, 40, 21, C.G1, 3) + T(x + 20, base, 'LAB', 19, { w: 700, fill: C.K, a: 'middle' }); x += 47; t = 'R8 linked'; }
    if (u) { // the fourth sign of the count: the same broken ring as in the row
      const cx = x + 11.5, cy = base - 7.5; for (let i = 0; i < 8; i++) s += `<path d="${arc(cx, cy, 12, i * 45 + 8, i * 45 + 37)}" fill="none" stroke="${C.W}" stroke-width="3"/>`;
      s += T(cx, cy + 6.7, '?', 19, { w: 700, a: 'middle' }) + T(x + 29, base, u, 24, { w: 700 }); x += 52; }
    if (m) t = m + ' muted';
    if (S.hidden?.muted) t = '+' + S.hidden.muted + ' muted';
    if (S.soundOff) { t = 'Sound off'; fill = C.W; w = 700; }
    if (S.deaf) { t = 'Not hearing all'; fill = C.W; w = 700; }
    return s + T(x, base, t, z, { w, fill });
  }

  /* ---------- keys ---------- */
  const key = (x, y, w, h, r, label, fill, draw) => `<g data-touch="${label}">${R(x, y, w, h, fill, r)}${draw({ x, y, w, h })}</g>`;
  const word = (ic, t, z, is, fill = C.W) => k => { const tw = wid(t, z), all = (ic ? is + 9 : 0) + tw, u = k.x + (k.w - all) / 2, m = k.y + k.h / 2; return (ic ? icon(ic, u, m - is / 2, is, fill) : '') + T(u + (ic ? is + 9 : 0), m + z * CAP / 2, t, z, { fill }); };
  const two = (ic, a, b, z, is) => k => { const tw = Math.max(wid(a, z), wid(b, z)), all = (ic ? is + 9 : 0) + tw, u = k.x + (k.w - all) / 2, m = k.y + k.h / 2; return (ic ? icon(ic, u, m - is / 2, is, C.W) : '') + T(u + (ic ? is + 9 : 0), m - 4, a, z) + T(u + (ic ? is + 9 : 0), m + 4 + z * CAP, b, z); };
  const only = (ic, is) => k => icon(ic, k.x + (k.w - is) / 2, k.y + (k.h - is) / 2, is, C.W);
  const K = {
    stop: (x, y, w, h) => key(x, y, w, h, 14, 'Stop', C.G5, word(null, 'Stop', 24)),
    all: (S, x, y, w, h, tight) => S.soundOff ? key(x, y, w, h, h / 2, 'Sound off', C.W, word('soundoff', 'Sound off', tight ? 21 : 24, tight ? 26 : 30, C.K)) : key(x, y, w, h, h / 2, 'Mute all', C.G5, word('sound', 'Mute all', tight ? 22 : 24, tight ? 26 : 30)),
    one: (S, x, y, w, h, tight) => S.alerts.some(a => !a.muted) ? key(x, y, w, h, h / 2, 'Mute this', C.G5, word('muteone', 'Mute this', tight ? 22 : 24, tight ? 26 : 32)) : '',
    menu: (x, y, w, h) => key(x, y, w, h, 14, 'Map, Logs, Setup', C.G5, only('menu', 30)),
  };

  /* ---------- order: a row keeps its seat ---------- */
  const PREV = { 'five2-p': ['radar', 'router', 'flock2', 'report', 'air'] }; // what stood on the board a moment before
  function seats(S) {
    const lead = S.alerts.find(a => a.id === S.leader && !dimOf(a)) || S.alerts.find(a => !dimOf(a)), old = PREV[S.id];
    const same = old && old.length === S.alerts.length && S.alerts.every(a => old.includes(a.id));
    const L = same ? old.map(i => S.alerts.find(a => a.id === i)) // nobody came or left: nothing moves
      : [...S.alerts].sort((a, b) => (b === lead) - (a === lead) || dimOf(a) - dimOf(b)); // somebody did, or he muted one: lead first, passed and muted last
    return [L, lead];
  }
  const stack = (L, y, h, gap, fn) => { const rh = (h - gap * (L.length - 1)) / L.length; const go = m => { nameMax = m; nameMin = 99; return L.map((a, i) => fn(a, y + i * (rh + gap), rh)).join(''); }; go(99); const s = go(nameMin); nameMax = 99; return s; };

  /* ---------- pages ---------- */
  function upright(S, W, H) {
    const small = W < 400, M = 12, w = W - 2 * M, hb = small ? 84 : 95, ky = H - 24 - (small ? 64 : 76), kh = small ? 64 : 76, [L, lead] = seats(S); let s = '';
    s += speed(S, M + 2, hb, small ? 50 : 62) + count(S, small ? 130 : 154, hb - (small ? 25 : 27), small ? 24 : 28) + state(S, small ? 130 : 154, hb) + K.stop(W - M - 76, small ? 38 : 40, 76, small ? 56 : 60);
    let top = small ? 100 : 116, bot = ky - (small ? 10 : 14);
    if (S.deaf) { const h = 92; s += deaf(S, M, top, w, h); top += h + 14; }
    if (!L.length) s += calm(S, M, top, w, bot - top);
    else if (L.length === 1) s += rowOne(L[0], M, top, w, bot - top);
    else { const wide = !small && L.length < 4 || L.length === 2, own = !small && L.length < 4; // own: every lane carries its own labels
      if (!own) { const rh = (bot - top - 23 - 7 * (L.length - 1)) / L.length, D = wide ? 0 : tightCol(0, w, rh)[1]; s += labels(M + D, top + 14, w - D, wide ? 32 : tightLane(rh)); top += 23; }
      s += stack(L, top, bot - top, L.length === 2 ? 16 : wide ? 12 : 7, (a, y, h) => (L.length === 2 && !small ? rowTwo : wide ? rowWide : rowTight)(a, M, y, w, h, a === lead, own)); }
    if (S.edition === 'lab') { // four keys: words on two lines keep them tall and apart
      s += key(M, ky, 112, kh, 38, 'Mute this', C.G5, two('muteone', 'Mute', 'this', 24, 32)) + key(M + 124, ky, 104, kh, 38, 'Mute all', C.G5, two('sound', 'Mute', 'all', 24, 30)) + key(M + 240, ky, 76, kh, 38, 'Save signals', C.G5, two(null, 'Save', 'signals', 21)) + K.menu(M + 328, ky, 60, kh);
    } else { const a = small ? 134 : 156, b = small ? 124 : 144, m = 60, g = (w - a - b - m) / 2; s += K.one(S, M, ky, a, kh, small) + K.all(S, M + a + g, ky, b, kh, small) + K.menu(W - M - m, ky, m, kh); }
    return s;
  }
  function sideways(S, W, H) {
    const small = W < 700, M = small ? 12 : 16, rw = small ? 136 : 160, bx = M + rw + (small ? 14 : 22), bw = W - M - bx, [L, lead] = seats(S), t0 = small ? 28 : 32, bot = H - (small ? 18 : 20); let s = '';
    s += speed(S, M, t0 + (small ? 40 : 46), small ? 56 : 66) + count(S, M, t0 + (small ? 68 : 84), small ? 25 : 30) + state(S, M, t0 + (small ? 91 : 111));
    const k1 = small ? 64 : 76, k2 = 56, k3 = 56, g = small ? 8 : 12, yb = bot - k3, ya = yb - g - k2, yo = ya - g - k1, hw = (rw - g) / 2;
    s += K.one(S, M, yo, rw, k1, small) + K.all(S, M, ya, rw, k2, small) + K.stop(M, yb, hw, k3) + K.menu(M + hw + g, yb, hw, k3);
    if (!L.length) s += calmL(S, bx, t0 + 4, bw, bot - t0 - 4);
    else if (L.length === 1) s += rowOneL(L[0], bx, t0 + 4, bw, bot - t0 - 4);
    else { const top = t0, end = H - 25, mid = L.length < 4, gap = small && mid ? 7 : mid ? 10 : 5, rh = (end - top - gap * (L.length - 1)) / L.length, lx = mid ? midCol(bx, bw, rh)[2] : COL(bx, bw, rh).lx, lw = bx + bw - lx;
      s += labels(lx, H - 6, lw, mid ? Math.min(42, Math.max(26, rh * .25)) : small ? 24 : 32) + stack(L, top, end - top, gap, (a, y, h) => (mid ? rowMid : rowLine)(a, bx, y, bw, h, a === lead)); }
    return s;
  }
  function calm(S, x, y, w, h) { // the one-alert board with nothing on it
    const D = 300, cx = x + w / 2, cy = y + 24 + D / 2, lh = 54, ly = y + h - lh - 30;
    return dial(null, cx, cy, D / 2) + T(cx, (cy + D / 2 + ly) / 2 + 46 * CAP / 2, 'Listening', 46, { a: 'middle', fill: C.G1 }) + lane(null, x, ly, w, lh) + labels(x, y + h - 4, w, lh, 21);
  }
  function calmL(S, x, y, w, h) {
    const D = Math.min(h, w * .4), zx = x + D * RIM + 34, zw = x + w - zx, lh = 46, ly = y + h - lh - 28;
    return dial(null, x + D * RIM / 2, y + h / 2, D / 2) + T(zx, y + 96, 'Listening', 56, { fill: C.G1 }) + (S.road ? T(zx, y + 146, S.road, 30, { w: 500, fill: C.G2 }) : '') + lane(null, zx, ly, zw, lh) + labels(zx, y + h - 2, zw, lh, 21);
  }
  function deaf(S, x, y, w, h) { // a row of its own; hatched edge = broken
    let s = R(x, y, w, h, C.G5, 6), d = ''; for (let i = 0; i < 6; i++) d += `<path d="M${x} ${y + 8 + i * 16}l12 -8v8l-12 8z" fill="${C.W}"/>`;
    return s + icon('bluetoothoff', x + 26, y + h / 2 - 28, 56, C.W) + T(x + 98, y + 44, S.deaf.title, 34, { w: 700, alert: 1 }) + T(x + 98, y + 74, S.deaf.text, 24, { w: 500, fill: C.W, alert: 1 }) + d;
  }
  function parked(S, W, H) {
    const M = 12, w = W - 24, cx = W / 2, D = 300, cy = 140 + D / 2; let s = T(M + 4, 84, 'Harkway', 34, { w: 700 });
    s += dial(null, cx, cy, D / 2) + T(cx, cy + D / 2 + 66, 'Not listening', 46, { a: 'middle' }) + T(cx, cy + D / 2 + 102, S.text, 22, { a: 'middle', w: 500, fill: C.G1 });
    s += key(M, 606, w, 112, 56, 'Start', C.W, word('start', 'Start', 46, 44, C.K));
    const kw = (w - 24) / 3; ['map', 'logs', 'setup'].forEach((k, i) => s += key(M + i * (kw + 12), 746, kw, 64, 14, k, C.G5, word(k, k[0].toUpperCase() + k.slice(1), 23, 28)));
    return s;
  }

  /* ---------- run ---------- */
  for (const S of window.SCENES) document.write(`<section data-frame="${S.id}" data-size="${S.size}" data-label="${S.label}"${S.parked ? ' data-parked' : ''}></section>`);
  const draw = () => { seen = {}; for (const S of SCENES) {
    const [W, H] = S.size.split('x').map(Number), f = document.querySelector(`[data-frame="${S.id}"]`); C = S.night ? NIGHT : DAY; f.querySelector(':scope>svg')?.remove();
    f.insertAdjacentHTML('afterbegin', `<svg width="${W}" height="${H}" viewBox="0 0 ${W} ${H}">${(S.parked ? parked : W > H ? sideways : upright)(S, W, H)}</svg>`);
  } };
  draw(); Promise.all([500, 600, 700].map(w => document.fonts.load(`${w} 40px "Barlow Semi Condensed"`, '0ab~–?'))).then(draw);
})();
