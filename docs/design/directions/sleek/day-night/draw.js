/* Day and night. One function, DN.draw(frame, scene). Day and night differ only in the tones below.
 * Geometry: everything is straight. Distance is height on one logarithmic ruler (level = distance), and a sign stands where its true
 * bearing crosses that level, so the angle seen from the car is true as well (up to the screen's margin). No arcs, no rings.
 * The most important alert is one orange line: it starts on the ruler at its distance, leaves by the right edge and ends as the slab. */
window.DN = (() => {
  const TONE = {
    day:   { ground: '#eceeef', ink: '#0b0c0d', soft: '#4a4e52', key: '#dadde0', hot: '#ff6f28', hotInk: '#0b0c0d', hotKey: '#e85c17' },
    night: { ground: '#000000', ink: '#ededea', soft: '#a3a3a0', key: '#1c1c1e', hot: '#ff6f28', hotInk: '#000000', hotKey: '#e85c17' },
  };
  const FONT = `Geist, sans-serif`, W = 412, H = 915, CX = 206, M = 20, X = 64, R = W - M, LANE = 60, KEY = 819, TOP = 62;
  const S = 19, N = 21, FIG = 38, TILDE = 64, CAP = .71; // second lines, names; height of a figure in em
  const MI = 5280, MARKS = [[100], [300, '300'], [1000, '1,000 ft'], [MI / 2], [2 * MI, '2 mi'], [6 * MI, '6 mi']], dec = ft => Math.log10(Math.max(ft, 100) / 100), DTOP = dec(6 * MI);
  const n1 = v => +v.toFixed(2), rad = Math.PI / 180;
  const rr = (g, ft) => g.R1 + g.K * dec(ft); // distance from the car's middle in px
  // ---- text, placed by its real ink so that margins are true
  const cv = document.createElement('canvas').getContext('2d');
  const met = (s, size, wt, ls = 0) => { cv.font = `${wt} ${size}px ${FONT}`; cv.letterSpacing = ls * size + 'px'; const m = cv.measureText(s); return { l: -m.actualBoundingBoxLeft, r: m.actualBoundingBoxRight, w: m.width }; };
  const width = (s, size, wt, ls) => { const m = met(s, size, wt, ls); return m.r - m.l; };
  const text = (x, y, s, size, wt, fill, { a = 'start', ls = 0 } = {}) => { const m = met(s, size, wt, ls), x0 = a === 'start' ? x - m.l : a === 'end' ? x - m.r : x - (m.l + m.r) / 2;
    return `<text x="${n1(x0)}" y="${n1(y)}" font-size="${size}" font-weight="${wt}" fill="${fill}" style="letter-spacing:${ls}em">${s}</text>`; };
  const box = (x, y, w, h, f, r = 0) => `<rect x="${n1(x)}" y="${n1(y)}" width="${n1(w)}" height="${n1(h)}" fill="${f}"${r ? ` rx="${r}"` : ''}/>`;
  // ---- signs, 48 grid, one weight. Router: a boxy van from the front with the radar car's one arc
  const ARC = 'M30.580 3.480C37.510 5.080 42.920 10.490 44.520 17.420C44.870 18.920 43.930 20.430 42.420 20.770C40.920 21.120 39.410 20.180 39.070 18.680C37.950 13.830 34.170 10.050 29.320 8.930C27.820 8.590 26.880 7.080 27.230 5.580C27.570 4.070 29.080 3.130 30.580 3.480Z';
  const P = {
    camera: '<rect x="3" y="7" width="5.400" height="31" rx="2.700" fill="currentColor"/><path d="M6 25.300H17V18H22.400V28.200A2.500 2.500 0 0 1 19.900 30.700H6Z" fill="currentColor"/><rect x="12" y="7.500" width="33" height="15.500" rx="4.500" transform="rotate(13 28.500 15)" fill="currentColor"/>',
    aircraft: '<rect x="13" y="4" width="32" height="5" rx="2.500" fill="currentColor"/><rect x="26.500" y="6" width="5" height="9" fill="currentColor"/><rect x="3" y="12.500" width="5" height="15" rx="2.500" fill="currentColor"/><path fill="currentColor" fill-rule="evenodd" d="M19 13.500H31C39 13.500 45 19.500 45 27C45 31.500 41.500 34.500 37 34.500H26.500C22 34.500 19.500 32 17.500 28L15.200 22.500H6V17.500H15ZM32.500 18.300V25.700H40C39.200 21.300 36.500 18.300 32.500 18.300Z"/><path d="M22.500 33h4.800v8h5.700v-8h4.800v7h1.700a2.500 2.500 0 0 1 0 5h-20a2.500 2.500 0 0 1 0-5h3Z" fill="currentColor"/>',
    router: `<path fill="currentColor" fill-rule="evenodd" d="M8.500 11H22.500C25.500 11 27.300 13.500 28.500 15.800C30 18.300 32 20 34.500 21V42.500C34.500 43.900 33.400 45 32 45H29.500C28.100 45 27 43.900 27 42.500V41.300H10.500V42.500C10.500 43.900 9.400 45 8 45H5.500C4.100 45 3 43.900 3 42.500V16.500C3 13.500 5.500 11 8.500 11ZM9 16.500V26.500H28.500V22.800C25.800 21 24 18.900 22.600 16.500ZM7.500 32V36.500H12.500V32ZM25 32V36.500H30V32Z"/><path fill="currentColor" d="${ARC}"/>`,
  };
  const sign = (kind, cx, cy, size, fill) => `<g transform="translate(${n1(cx - size / 2)} ${n1(cy - size / 2)}) scale(${n1(size / 48)})" color="${fill}">${P[kind] ?? HK.glyph(kind, 'solid24')}</g>`;
  const chev = (t, x, y, c, s) => `<path transform="translate(${n1(x)} ${n1(y)}) scale(${s}${t === 'away' ? ' -' + s : ''})" d="M0 -6L6 -.5L12 -6M0 1L6 6.500L12 1" fill="none" stroke="${c}" stroke-width="2.500"/>`; // down = it comes toward you, up = it leaves
  // ---- words
  const SIDE = { ahead: 'Ahead', 'ahead left': 'Ahead left', 'ahead right': 'Ahead right', behind: 'Behind', beside: 'Either side', unknown: 'Side unknown' };
  const sideWord = a => a.rel === 'behind' && a.bearing != null ? (Math.abs(a.bearing) > 165 ? 'Behind' : a.bearing > 0 ? 'Behind right' : 'Behind left') : SIDE[a.rel] ?? SIDE.unknown;
  const comma = s => String(s).replace(/(\d)(\d{3})(?!\d)/g, '$1,$2');
  const num = a => a.noDistance || !a.say && !a.band ? [(a.strength ?? 9) < 5 ? 'Weak' : 'Strong', ''] : a.say === 'FAR' ? ['Far', ''] : a.band ? [a.band.replace(' ft', ''), 'ft'] : (([, v, u]) => [comma(v), u])(a.say.match(/^(.*) (\w+)$/));
  const sure = a => a.noDistance || a.minFt == null && !a.exact ? 'no distance' : a.ageMin ? a.ageMin + ' min old' : a.exact ? `±${a.errFt} ft` : a.maxFt == null ? `over ${comma(a.minFt)} ft` : a.band ? '' : `${comma(a.minFt)}–${comma(a.maxFt)} ft`;
  const eta = s => s < 60 ? `in ${s} s` : `in ${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  const trendWord = a => a.silentS ? `silent ${a.silentS} s` : a.fastClosing ? 'closing fast' : a.etaS && a.trend === 'closer' ? eta(a.etaS) : a.trend ?? '';
  const nameOf = (a, room, size) => { if (a.confidence !== 'medium') return a.name; const long = 'Likely ' + a.name[0].toLowerCase() + a.name.slice(1); return width(long, size, 600) <= room ? long : a.name + '?'; };
  const mid = a => a.ft ?? (a.maxFt ? (a.minFt + a.maxFt) / 2 : a.minFt), base = a => a.bearing ?? ({ ahead: 0, behind: 180 })[a.rel];
  const along = a => { const v = a.rel === 'beside' || base(a) == null ? 0 : mid(a) * Math.cos(base(a) * rad); return a.noDistance ? ({ ahead: 1, behind: -1 })[a.rel] ?? 0 : Number.isFinite(v) ? v : 0; }; // side or distance not known: stands at 'You', never drops out
  const drawn = a => a.exact ? a.bearing != null : a.minFt > 0 && (a.rel === 'beside' || base(a) != null); // only what is known gets a place in the picture

  // ---- the picture
  const place = (g, a, half) => { const b = a.bearing, q = rr(g, a.ft), m = Math.abs(b), s = Math.sign(b) || 1; let x, y;
    if (m <= 75) { y = -q; x = q * Math.tan(m * rad); } else if (m >= 105) { y = q; x = q * Math.tan((180 - m) * rad); } else { x = q; y = -q / Math.tan(m * rad); }
    x = Math.min(Math.max(x, g.B / 2 + 8 + half), CX - M - half); return [CX + s * x, g.cy + y]; }; // a sign never stands on the bar and never over the margin
  const picture = (s, c, g, slab) => {
    const o = [], lead = s.alerts[0], L = CX - LANE, rear = g.rear, reach = rr(g, s.mph * MI / 360), foot = g.foot, big = g.sign, small = s.alerts.length > 5 ? 26 : 30, ax = L - 8;
    const areas = s.alerts.filter(a => !a.exact && drawn(a)), exact = s.alerts.filter(a => a.exact && drawn(a));
    // the grammar: an exact place is one line with its sign, an estimate is a flat field between two lines (from, to), the most important one is orange
    for (const a of areas) if (a !== lead) {
      const q0 = rr(g, a.minFt), q1 = a.maxFt ? rr(g, a.maxFt) : null, far = q1 ?? Math.max(g.down, q0 + 24), k = a.rel === 'behind' ? 1 : -1; // no largest value: no second line, the field stays open
      if (a.rel === 'beside') for (const j of [-1, 1]) { o.push(box(Math.min(CX + j * q0, CX + j * far), g.cy - 32, far - q0, 64, c.key)); for (const q of [q0, q1]) if (q) o.push(box(CX + j * q - 1.5, g.cy - 32, 3, 64, c.soft)); }
      else { o.push(box(L, Math.min(g.cy + k * q0, g.cy + k * far), 2 * LANE, far - q0, c.key)); for (const q of [q0, q1]) if (q) o.push(box(L, g.cy + k * q - 1.5, 2 * LANE, 3, c.soft)); }
    }
    // the lead: field or tick, arm, right edge, slab: one shape
    let ly = null, lx = null; if (lead && drawn(lead)) { const T = g.arm, f = 14; let x0;
      if (lead.exact) { [lx, ly] = place(g, lead, big / 2); const e = big / 2 + 9, ln = (p, q) => q - p > 4 && o.push(box(p, ly - T / 2, q - p, T, c.hot)); if (lx < ax) { ln(lx + e, ax - 90); x0 = ax - 8; } else { ln(ax - 8, lx - e); x0 = lx + e; } }
      else if (lead.rel === 'beside') { const q0 = rr(g, lead.minFt), q1 = rr(g, lead.maxFt); ly = g.cy; for (const j of [-1, 1]) o.push(box(j < 0 ? CX - q1 : CX + q0, g.cy - 32, q1 - q0, 64, c.hot)); x0 = CX + q1 - 1; }
      else { const k = lead.rel === 'behind' ? 1 : -1, a0 = g.cy + k * rr(g, lead.minFt), a1 = g.cy + k * rr(g, lead.maxFt); ly = g.cy + k * rr(g, lead.ft); o.push(box(L, Math.min(a0, a1), 2 * LANE, Math.abs(a1 - a0), c.hot)); x0 = CX + LANE - 1; }
      const a = ly - T / 2, b = ly + T / 2; o.push(`<path d="M${n1(x0)} ${n1(a)}H${W - T - f}A${T + f} ${T + f} 0 0 1 ${W} ${n1(a + T + f)}V${slab + 1}H${W - T - f}V${slab}A${f} ${f} 0 0 0 ${W - T} ${slab - f}V${n1(b + f)}A${f} ${f} 0 0 0 ${W - T - f} ${n1(b)}H${n1(x0)}Z" fill="${c.hot}"/>`);
    }
    // the ruler: labels centred on their ticks, a column of its own that nothing crosses
    const lab = []; for (const k of rear ? [-1, 1] : [-1]) for (const [ft, t] of MARKS) { const y = g.cy + k * rr(g, ft); if (k > 0 && rr(g, ft) > g.down + 1) continue; if (!exact.some(a => (k > 0) === (Math.abs(a.bearing) > 90) && Math.abs(rr(g, a.ft) - rr(g, ft)) < 5)) o.push(box(ax - 8, y - .75, 8, 1.5, c.soft)); if (t && !(k > 0 && ft > 1000)) { lab.push([y, width(t, S, 500)]); o.push(text(ax - 14, y + 6.700, t, S, 500, c.soft, { a: 'end' })); } }
    // the ten-second bar
    const y0 = g.cy - foot, y1 = g.cy - reach; o.push(box(CX - g.B / 2, y1, g.B, y0 - y1, c.ink));
    if (lead && !lead.exact && lead.rel === 'ahead') { const a = Math.max(y1, g.cy - rr(g, lead.maxFt)), b = g.cy - rr(g, lead.minFt); if (b > a) o.push(box(CX - g.B / 2, a, g.B, b - a, c.cut)); }
    if (lead?.exact && ly > y1 && ly < y0) o.push(box(CX - g.B / 2, ly - g.arm / 2, g.B, g.arm, c.hot));
    // exact alerts: a level line from the ruler to the sign
    const field = lead && drawn(lead) && !lead.exact && lead.rel !== 'beside' ? [rr(g, lead.minFt), rr(g, lead.maxFt)].map(q => g.cy + (lead.rel === 'behind' ? q : -q)).sort((p, q) => p - q) : null;
    for (const a of exact) if (a !== lead) { const [x, y] = place(g, a, small / 2), on = field && y > field[0] && y < field[1] && Math.abs(x - CX) < LANE, z = on ? 24 : small, e = z / 2 + 6, m = Math.abs(a.bearing);
      if (m <= 75 || m >= 105) { const ln = (p, q) => q > p && o.push(box(p, y - 1.25, q - p, 2.5, c.ink)), hit = x < ax ? lab.filter(l => Math.abs(l[0] - y) < 9.5) : [];
        if (on) ln(ax - 8, L); else if (x > ax) ln(ax - 8, x - e); else if (!hit.length) ln(x + e, ax + 8); else { ln(x + e, ax - 14 - Math.max(...hit.map(l => l[1])) - 8); ln(ax - 8, ax + 8); } }
      o.push(sign(a.kind, x, y, z, on ? c.hotInk : c.ink)); }
    if (lead?.exact) o.push(sign(lead.kind, lx, ly, big, c.ink));
    return o.join('');
  };
  // ---- rows
  const second = (a, x, y, size, wt, i, c2) => { const t = trendWord(a), mv = a.trend === 'closer' || a.trend === 'away', w = sideWord(a); if (!mv) return text(x, y, t ? `${w}, ${t}` : w, size, wt, c2);
    const q = x + width(w, size, wt) + 10, k = n1(size / 19 * .92); return text(x, y, w, size, wt, c2) + chev(a.trend, q, y - size * .35, i, k) + text(q + 12 * k + 7, y, t, size, wt, c2); };
  const row = (a, y, h, c) => { const [v, u] = num(a), uw = u ? width(u, N, 500) + 6 : 0, b1 = y + (h - 55) / 2 + 27, b2 = b1 + 24, nw = width(v, FIG, 500, -.035), nm = nameOf(a, R - uw - nw - 12 - X, N);
    return `<g data-alert>${sign(a.kind, M + 14, (b1 + b2) / 2 - 7, small30, c.ink)}${text(X, b1, nm, N, 600, c.ink)}${u ? text(R, b1, u, N, 500, c.ink, { a: 'end' }) : ''}${text(R - uw, b1, v, FIG, 500, c.ink, { a: 'end', ls: -.035 })}${second(a, X, b2, S, 500, c.ink, c.soft)}${sure(a) ? text(R, b2, sure(a), S, 500, c.soft, { a: 'end' }) : ''}</g>`; }, small30 = 30;
  const figure = (v, xr, b, size, i) => { const est = v[0] === '~', d = est ? v.slice(1) : v, w = width(d, size, 500, -.05), t = TILDE; // the wave is a small sign before the figure, not a digit
    return [text(xr, b, d, size, 500, i, { a: 'end', ls: -.05 }) + (est ? text(xr - w - 12, b - size * CAP / 2 + t * .29, '~', t, 500, i, { a: 'end' }) : ''), w + (est ? 12 + width('~', t, 500) : 0)]; };
  const compact = (a, y, h, c) => { const [v, u] = num(a), i = c.hotInk, uw = width(u, 32, 500), b = y + h - 20, t = trendWord(a), ww = Math.max(width(sideWord(a), N, 600), width(t, N, 600) + (/closer|away/.test(a.trend) ? 20 : 0)), size = Math.min(100, Math.floor(100 * (R - uw - 8 - M - ww - 12) / figure(v, 0, 0, 100, i)[1])), fg = figure(v, R - uw - 8, b, size, i), mv = /closer|away/.test(a.trend), free = R - uw - 8 - fg[1], x = X + Math.max(width(sideWord(a), N, 600), width(t, N, 600)) + 8 < free ? X : M;
    return `<g data-alert>${box(0, y, W, h, c.hot)}${sign(a.kind, M + 14, y + 26, 30, i)}${text(X, y + 34, nameOf(a, 200, N), N, 600, i)}${text(R, y + 34, sure(a), N, 500, i, { a: 'end' })}
      ${text(R, b, u, 32, 500, i, { a: 'end' })}${fg[0]}${text(x, b - 31, sideWord(a), N, 600, i)}${mv ? chev(a.trend, x === X ? M + 7.500 : M, b - 7.500, i, 1.080) : ''}${text(mv && x === M ? M + 20 : x, b, t, N, 600, i)}</g>`; };
  const wide = (a, y, h, c, z) => { const [v, u] = num(a), i = c.hotInk, est = v[0] === '~', uw = width(u, z.u, 500), wv = est ? width('~', z.t, 500) + 12 : 0, d = est ? v.slice(1) : v, size = Math.min(z.max, Math.floor(100 * (R - M - uw - 10 - wv) / width(d, 100, 500, -.05))), b1 = y + z.b1, b2 = b1 + z.gap + z.max * CAP, hn = Math.min(z.n, Math.floor(z.n * (R - X - 18) / (width(nameOf(a, 210, z.n), z.n, 600) + width(sure(a), z.n, 500)))), b3 = b2 + z.b3, t = trendWord(a), k = n1(z.n / 19), tw = width(t, z.n, 600);
    return `<g data-alert>${box(0, y, W, h, c.hot)}${sign(a.kind, M + z.i / 2, b1 - z.n * .355, z.i, i)}${text(X, b1, nameOf(a, 210, z.n), hn, 600, i)}${text(R, b1, sure(a), hn, 500, i, { a: 'end' })}
      ${est ? text(M, b2 - size * CAP / 2 + z.t * .29, '~', z.t, 500, i) : ''}${text(M + wv, b2, d, size, 500, i, { ls: -.05 })}${u ? text(R, b2, u, z.u, 500, i, { a: 'end' }) : ''}
      ${text(M, b3, sideWord(a), z.n, 600, i)}${/closer|away/.test(a.trend) ? chev(a.trend, R - tw - 10 - 12 * k, b3 - z.n * .35, i, k) : ''}${text(R, b3, t, z.n, 600, i, { a: 'end' })}</g>`; };
  const you = (y, c) => text(X, y + 6.700, 'You', S, 500, c.soft) + box(X + 46, y - .75, R - X - 46, 1.5, c.key) + box(M, y - .75, X - M - 12, 1.5, c.key);
  // ---- keys: only what can be touched is rounded. Three in a group, Stop apart
  const keys = (s, c, hot) => { const y = KEY, h = 76, lead = s.alerts[0], f = hot ? c.hotKey : c.key, i = hot ? c.hotInk : c.ink, r = 22;
    const bars = (x, w) => `<path d="M${x + w / 2 - 12} ${y + 31}h24M${x + w / 2 - 12} ${y + 38}h24M${x + w / 2 - 12} ${y + 45}h24" stroke="${i}" stroke-width="2.500" fill="none"/>`;
    const set = lead ? [['Mute', M - 4, 100], ['Mute all', 122, 112], ['Menu', 240, 64], ['Stop', 316, 80]] : [['Menu', M - 4, 76], ['Stop', 312, 84]];
    return set.map(([l, x, w]) => { const m = l === 'Mute'; return `<rect data-touch="${l}" x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${m ? c.mute : f}"/>` + (l === 'Menu' ? bars(x, w) : text(x + w / 2, y + 45.700, l, N, 600, m ? c.muteInk : i, { a: 'middle' })); }).join(''); };

  const draw = (f, s) => {
    const day = !s.night, c = { ...TONE[day ? 'day' : 'night'] }, o = [], n = s.alerts.length;
    c.cut = day ? '#ffffff' : c.ink; c.mute = n === 1 ? c.hotInk : day ? c.ink : '#3a3a3d'; c.muteInk = n === 1 || day ? (day ? '#ffffff' : c.ink) : c.ink;
    f.style.background = c.ground; f.style.setProperty('--kit-sb', c.ink); f.style.setProperty('--kit-nav', n === 1 ? c.hotInk : c.ink);
    const mph = String(s.mph);
    if (!n) { // the speed is the car: as wide as the screen, and the ten seconds grow out of it
      const b = 748, size = Math.min(334, Math.floor(100 * (W - 48) / width(mph, 100, 500, -.05))), top = b - size * CAP, R1 = 100, y100 = top - 40, g = { R1, cy: y100 + R1, K: (y100 - TOP) / DTOP, B: 32, foot: 0 }; g.foot = g.cy - top + 18;
      const reach = rr(g, s.mph * MI / 360);
      o.push(picture(s, c, g, 0), text(CX, b, mph, size, 500, c.ink, { a: 'middle', ls: -.05 }), text(CX + 30, g.cy - reach + 14, 'in 10 s', S, 500, c.soft), text(CX, b + 38, 'mph', N, 500, c.soft, { a: 'middle' }), text(202, KEY + 45.700, 'Listening', N, 600, c.ink, { a: 'middle' }));
    } else if (n === 1) {
      const slab = 482, fs = 118, b = slab - 16, g = { cy: b - fs * CAP / 2, R1: 66, B: 18, arm: 10, sign: 44 }; g.K = (g.cy - TOP - g.R1) / DTOP; g.foot = fs * CAP / 2 + 12;
      o.push(picture(s, c, g, slab), wide(s.alerts[0], slab, H - slab, c, { n: 26, i: 34, u: 40, b1: 50, gap: 36, b3: 52, max: 214, t: 118 }), text(CX, b, mph, fs, 500, c.ink, { a: 'middle', ls: -.05 }), text(CX + width(mph, fs, 500, -.05) / 2 + 10, b, 'mph', N, 500, c.soft));
    } else {
      const lead = s.alerts[0], ord = [...s.alerts].sort((a, b) => along(b) - along(a)), ahead = ord.filter(a => along(a) > 0), rest = ord.filter(a => along(a) <= 0), few = n < 4, rh = few ? 72 : n < 6 ? 64 : 61, hh = few ? 252 : 136, yh = rest.length ? 28 : 0, pad = ahead.length > 1 || ahead[0] !== lead ? 6 : 0, end = KEY - 10, last = ahead.length && ahead.at(-1) !== lead && !few ? 6 : 0, T = end - (n - 1) * rh - hh - yh - pad - last;
      // the picture takes what the rows leave
      const behind = s.alerts.filter(a => drawn(a) && Math.abs(base(a) ?? 0) > 90), fs = few ? 96 : 64, h2 = fs * CAP / 2, far = behind.length ? Math.max(...behind.map(a => a.exact ? a.ft : a.maxFt ?? 1000)) : 0, g = { R1: h2 + 24, B: few ? 18 : 16, arm: few ? 10 : 8, sign: 36, rear: far > 0 }, low = far ? g.R1 + 18 : h2 + 32;
      const room = T - 14 - TOP - g.R1 - low; g.K = room / (DTOP + (far ? dec(far) : 0)); g.cy = TOP + g.R1 + g.K * DTOP; g.down = far ? rr(g, far) : 0; g.foot = h2 + 10;
      let y = T, slab = 0, list = []; for (const a of ahead) { if (a === lead) { if (ahead[0] !== a) y += pad; slab = y; list.push(few ? wide(a, y, hh, c, { n: N, i: 30, u: 32, b1: 40, gap: 26, b3: 40, max: 172, t: 96 }) : compact(a, y, hh, c)); y += hh + last; } else { list.push(row(a, y, rh, c)); y += rh; } }
      if (yh) { list.push(you(y + yh / 2 + 2, c)); y += yh; } for (const a of rest) if (a === lead) { slab = y; list.push(few ? wide(a, y, hh, c, { n: N, i: 30, u: 32, b1: 40, gap: 26, b3: 40, max: 172, t: 96 }) : compact(a, y, hh, c)); y += hh; } else { list.push(row(a, y, rh, c)); y += rh; }
      o.push(picture(s, c, g, slab), ...list, text(CX, g.cy + h2, mph, fs, 500, c.ink, { a: 'middle', ls: -.05 }), text(CX, g.cy + h2 + 20, 'mph', S, 500, c.soft, { a: 'middle' }));
    }
    if (s.hidden?.muted) o.push(text(R, TOP + 6.700, `+${s.hidden.muted} muted`, S, 500, c.soft, { a: 'end' }));
    o.push(keys(s, c, n === 1));
    f.querySelector('svg.dn')?.remove();
    f.insertAdjacentHTML('afterbegin', `<svg class="dn" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" style="position:absolute;inset:0;display:block;font-family:${FONT}">${o.join('')}</svg>`);
  };
  return { draw };
})();
