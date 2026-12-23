/* Black road. BLACKROAD.draw(el, scene) fills el with the whole 412 x 915 screen, everything from the data.
 * One idea: the road is the page. It widens until it fills the screen, and everything stands on it. An alert is flat paint on that road:
 * a stripe where it is, the lane from there back to you, and then the whole width with the number. */
window.BLACKROAD = (() => {
  const T = { ground: '#000000', road: '#1A1A1C', lane: '#303035', line: '#4E4E55', rough: '#73737B', quiet: '#B2B2B7', white: '#FFFFFF', signal: '#FF6417' };
  const F = 'Hanken Grotesk', W = 412, CX = 206, M = 24, R = W - M, TX = 64; // margins and the text column
  const SZ = { small: 19, name: 22, num: 30, big: 38, speed: 56, max: 360 };
  const n1 = v => +(+v).toFixed(2), cap = s => s * .7; // cap: height of capitals and figures
  // ---- text, measured in the same renderer that draws it
  const probe = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); probe.setAttribute('style', `position:absolute;visibility:hidden;font-family:'${F}';font-variant-numeric:tabular-nums`); const pt = document.createElementNS('http://www.w3.org/2000/svg', 'text'); probe.append(pt);
  const track = s => (s >= 100 ? -.02 : s >= 50 ? -.03 : s >= 30 ? -.02 : s >= 22 ? -.01 : 0) * s;
  const wide = (s, size, w = 400) => { if (!probe.isConnected) document.body.append(probe); pt.setAttribute('font-size', size); pt.setAttribute('font-weight', w); pt.setAttribute('letter-spacing', track(size)); pt.textContent = s; return pt.getComputedTextLength() - track(size); };
  const text = (s, x, y, size, { w = 400, c = T.white, a = 'start' } = {}) => { const l = a === 'start' ? 0 : wide(s, size, w); return `<text x="${n1(x - (a === 'end' ? l : l / 2))}" y="${n1(y)}" font-size="${n1(size)}" font-weight="${w}" letter-spacing="${n1(track(size))}" fill="${c}">${s}</text>`; };
  const poly = (p, c) => `<path d="M${p.map(q => q.map(n1).join(' ')).join('L')}Z" fill="${c}"/>`;
  const rect = (x, y, w, h, c) => `<rect x="${n1(x)}" y="${n1(y)}" width="${n1(w)}" height="${n1(h)}" fill="${c}"/>`;
  const glyph = (k, x, y, s, c) => `<g transform="translate(${n1(x - s / 2)} ${n1(y - s / 2)}) scale(${+(s / 48).toFixed(4)})" color="${c}">${SIGN(k)}</g>`;
  // ---- what the data says, in words and numbers
  const comma = v => String(Math.round(v)).replace(/\B(?=(\d{3})+$)/g, ','), far = ft => ft >= 2640;
  const value = a => a.coarse ? [a.maxFt ? `${a.minFt}–${a.maxFt}` : `${a.minFt}+`, 'ft'] : [(a.exact ? '' : '~') + (far(a.ft) ? (a.ft / 5280).toFixed(1) : comma(a.ft)), far(a.ft) ? 'mi' : 'ft'];
  const sure = a => a.ageMin ? `${a.ageMin} min old` : a.coarse ? 'rough' : a.exact ? `±${a.errFt} ft` : `${a.minFt}–${comma(a.maxFt)} ft`;
  const back = a => a.rel.startsWith('behind'), sin = a => Math.sin((a.bearing ?? 0) * Math.PI / 180), side = a => Math.abs(sin(a)) < .3 ? 0 : Math.sign(sin(a));
  const where = a => a.rel === 'beside' ? 'Either side' : (back(a) ? 'Behind' : 'Ahead') + (side(a) ? side(a) > 0 ? ' right' : ' left' : '');
  const turn = a => a.rel === 'beside' ? 'both' : back(a) ? 180 - 45 * side(a) : 45 * side(a); // the arrow says exactly what the word says
  const trend = a => a.silentS ? `heard ${a.silentS} s ago` : a.etaS ? `in ${a.etaS} s` : a.fastClosing ? 'closing fast' : a.trend;
  // ---- signs: one arrow for the side; for closer and away the same arrow against a short bar, and the bar is you
  const stroke = (d, c, w) => `<path d="${d}" fill="none" stroke="${c}" stroke-width="${n1(w)}"/>`;
  const arrow = (b, x, y, s, c, w) => { const h = s / 2 + (b === 'both' ? 1.5 : 0), k = s * (b === 'both' ? .3 : .36), q = w * .7; return b === 'both' ? stroke(`M${n1(x - h + q)} ${n1(y)}H${n1(x + h - q)}M${n1(x - h + k + q)} ${n1(y - k)}L${n1(x - h + q)} ${n1(y)}L${n1(x - h + k + q)} ${n1(y + k)}M${n1(x + h - k - q)} ${n1(y - k)}L${n1(x + h - q)} ${n1(y)}L${n1(x + h - k - q)} ${n1(y + k)}`, c, w) : `<g transform="translate(${n1(x)} ${n1(y)}) rotate(${b})">${stroke(`M0 ${n1(h)}V${n1(q - h)}M${n1(-k)} ${n1(k + q - h)}L0 ${n1(q - h)}L${n1(k)} ${n1(k + q - h)}`, c, w)}</g>`; };
  const sign = a => a.silentS || a.etaS || !['closer', 'away'].includes(a.trend) ? '' : a.trend;
  const move = (t, x, y, s, c, w, fast) => { const l = x - s / 2, r = x + s / 2, k = s * .3, q = w * .7, g = l + w * 1.6; return stroke(`M${n1(l + w / 2)} ${n1(y - s * .42)}V${n1(y + s * .42)}` + (t === 'closer' ? (fast ? '' : `M${n1(r)} ${n1(y)}H${n1(g + q)}`) + `M${n1(g + q + k)} ${n1(y - k)}L${n1(g + q)} ${n1(y)}L${n1(g + q + k)} ${n1(y + k)}` + (fast ? `M${n1(g + q + 2.3 * k)} ${n1(y - k)}L${n1(g + q + 1.3 * k)} ${n1(y)}L${n1(g + q + 2.3 * k)} ${n1(y + k)}` : '') : `M${n1(g + 1)} ${n1(y)}H${n1(r - q)}M${n1(r - q - k)} ${n1(y - k)}L${n1(r - q)} ${n1(y)}L${n1(r - q - k)} ${n1(y + k)}`), c, w); };

  // ---- the road: y is distance (logarithmic, 100 ft at the bumper, 6 mi at the far end), x is the side
  const LN = Math.log(31680 / 100), IN = 1 / 3, FAR = 62, HW = 7; // three equal lanes; half width at 6 mi
  const view = (end, car, tail) => { // tail: how much of the scale is needed behind the car
    const gap = 6, len = CAR.len(car), k = (end - 8 - FAR - len - 2 * gap) / (LN + tail), y0 = FAR + LN * k, y1 = y0 + len + 2 * gap, e = (124 - HW) / (y0 - FAR), l = ft => Math.log(Math.max(ft, 100) / 100) * k;
    return { end, car, k, y0, y1, mid: (y0 + y1) / 2, nose: y0 + gap, hwAt: y => HW + (y - FAR) * e, full: FAR + (CX - HW) / e, yAt: (ft, b) => b ? y1 + l(ft) : y0 - l(ft) }; };
  const inside = x => Math.max(0, Math.min(W, x));
  const slab = (v, ya, yb, ua, ub, c) => { const p = [[ua, ya], [ub, ya], [ub, yb], [ua, yb]].map(([u, y]) => [CX + u * v.hwAt(y), y]); if (p.every(q => q[0] >= 0 && q[0] <= W)) return poly(p, c); // cut at the screen's edges
    const cut = (u, y) => [inside(CX + u * v.hwAt(y)), y], f = Math.min(yb, Math.max(ya, v.full)); return poly([cut(ua, ya), cut(ub, ya), cut(ub, f), cut(ub, yb), cut(ua, yb), cut(ua, f)], c); };
  const strip = (v, u, ya, yb, w, c) => { const yb2 = Math.min(yb, FAR + (W + 20 - HW - CX) / ((v.hwAt(yb) - v.hwAt(FAR)) / (yb - FAR)) / Math.abs(u)); if (yb2 <= ya) return ''; const q = (y, s) => CX + u * v.hwAt(y) + s * w * (.35 + .65 * v.hwAt(y) / CX) / 2; return poly([[q(ya, -1), ya], [q(ya, 1), ya], [q(yb2, 1), yb2], [q(yb2, -1), yb2]], c); }; // a line along the road
  const reach = (v, s) => v.yAt(s.mph * 5280 / 3600 * 10);
  const road = (v, s, bottom, ten, slabs = []) => {
    const top = FAR - 12; let o = `<defs><linearGradient id="far-${s.id}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${top}" y2="${FAR + 44}"><stop offset="0" stop-color="${T.ground}"/><stop offset="1" stop-color="${T.road}"/></linearGradient></defs>`;
    o += slab(v, FAR + 43, bottom, -1, 1, T.road) + slab(v, top, FAR + 44, -1, 1, `url(#far-${s.id})`);
    if (ten) o += slab(v, reach(v, s), v.y0, -IN, IN, T.lane);
    for (const u of [-IN, IN]) for (let y = v.y1 - 6; y > FAR + 10;) { const l = v.hwAt(y) * .13, t = y - l; if (!slabs.some(([p, q]) => t < q + 2 && y > p - 2)) o += strip(v, u, t, y, 1.7, T.line); y = t - l * 1.5; }
    return o;
  };
  const scale = (v, behind, ink = () => T.quiet) => { let o = '';
    for (const [ft, t, b] of [[31680, '6 mi'], [10560, '2 mi'], [2640], [1000, '1,000 ft'], [300], [100, '100 ft'], ...(behind ? [[100, , 1], [300, behind > 1 ? '300 ft' : undefined, 1], [1000, behind > 1 ? undefined : '1,000 ft', 1]] : [])]) { const y = v.yAt(ft, b), x = Math.max(0, CX - v.hwAt(y)), l = t ? 10 : 6, c = ink(y); if (y > v.end - 3 || !t && c === T.ground) continue;
      o += rect(ft === 31680 ? x - 4 : x, y - .75, l, 1.5, c); if (t) o += text(t, M, y + cap(SZ.small) / 2, SZ.small, { c: x > M ? T.quiet : c, w: x > M || c === T.quiet ? 400 : 500 }); } return o; };
  // the leader: a stripe where it is (a slab from its smallest to its largest value), and when its field lies right under the road, the lane between it and you is painted too
  const CUT = 3;
  const paint = (v, a, touch, marks) => {
    const b = back(a), c = T.signal, d = side(a), y = v.yAt(a.ft, b), hw = v.hwAt(y), t = 9, runs = a.rel === 'beside' ? [] : d ? [d] : [-1, 1]; let o = '', from = y + t / 2;
    if (a.exact) { const xa = CX + (d ? d * IN : -1) * hw, xb = inside(CX + (d || 1) * (hw + (d ? 14 : 0))); o += rect(Math.min(xa, xb), y - t / 2, Math.abs(xb - xa), t, c) + (touch || !marks.length ? glyph(a.kind, CX + (d || 1) * (hw + 42), y - 4, 38, c) : ''); }
    else { const [p, q] = [v.yAt(a.maxFt, b), v.yAt(a.minFt, b)].sort((m, n) => m - n); from = q; o += slab(v, p, q, -1, 1, c); if (q - p > 24 && !marks.some(m => m.ft && back(m) === b && v.yAt(m.ft, b) > p - 4 && v.yAt(m.ft, b) < q + 4)) o += glyph(a.kind, CX, (p + q) / 2, Math.min(34, q - p - 3), T.ground); }
    if (touch && !b) for (const u of runs) o += slab(v, from + CUT, v.end, u < 0 ? -1 : IN - .01, u < 0 ? .01 - IN : 1, c);
    return o;
  };
  // the others: only their stripes
  const mark = (v, a, all, on) => { const b = back(a), y = v.yAt(a.ft ?? a.minFt, b), hw = v.hwAt(y), s = side(a), t = 5;
    if (a.rel === 'beside') return [0, 1].map(k => [v.yAt(a.minFt, k), v.yAt(a.maxFt, k)].sort((m, n) => m - n)).map(([p, q]) => slab(v, p, q, -1, -IN, T.rough) + slab(v, p, q, IN, 1, T.rough)).join('');
    if (!a.exact) { const [p, q] = [v.yAt(a.minFt, b), a.maxFt ? v.yAt(a.maxFt, b) : v.end].sort((m, n) => m - n); return slab(v, p, q, -1, 1, T.rough); }
    const off = Math.abs(sin(a)) > .6 && !b, twin = !s && all.find(m => m !== a && m.exact && !side(m) && back(m) === b && Math.abs(v.yAt(m.ft, b) - y) < t + 3); // two at nearly the same distance share the width
    const d = twin ? Math.sign(sin(a) - sin(twin)) || 1 : s || 1, xa = CX + d * (off ? 1 : s ? IN : twin ? .04 : -1) * hw, xb = inside(CX + d * (hw + (off ? 34 : s ? 10 : 0)));
    return rect(Math.min(xa, xb), y - t / 2, Math.abs(xb - xa), t, on(y, d) ? T.ground : T.white); };
  const speed = (v, mph, on) => { const z = v.car > 70 ? SZ.speed : 48, y = v.y1 - 10, b = y - cap(SZ.small) - 9, x = CX - IN * v.hwAt(y) - 14; return text(mph, x, b, z, { w: 600, a: 'end', c: on ? T.ground : T.white }) + text('mph', x, y, SZ.small, { c: on ? T.ground : T.quiet, w: on ? 500 : 400, a: 'end' }); }; // in the lane beside the car, on the line of its tail

  // ---- the list
  const S = SZ.small, P = M + 14; // P: middle of the pictogram column
  const says = (a, x, y, size, c, w, g) => { const my = y - cap(size) / 2, k = sign(a); return (k ? move(k, x + g / 2, my, g, c, g * .14, a.fastClosing) : '') + text(trend(a), x + (k ? g + 7 : 0), y, size, { c, w }); }; // closer, away or when
  const goes = (a, x, y, size, c, w, g) => arrow(turn(a), x + (a.rel === 'beside' ? g * .6 : g / 2), y - cap(size) / 2, g, c, g * .14) + text(where(a), x + g + 8, y, size, { c, w }); // which way
  const ROW = 60, YOU = 26;
  const row = (a, y) => { const b1 = y + 8 + cap(SZ.num), b2 = b1 + 23, [v, u] = value(a), uw = wide(u, SZ.name, 600);
    return `<g data-alert>${glyph(a.kind, P, (b1 - cap(SZ.num) + b2) / 2, 28, T.white)}${text(a.name, TX, b1, SZ.name, { w: 600 })}${text(u, R - uw, b1, SZ.name, { w: 600 })}${text(v, R - uw - 5, b1, SZ.num, { w: 600, a: 'end' })}${goes(a, TX, b2, S, T.quiet, 400, 15)}${says(a, TX + 23 + wide(where(a), S) + 16, b2, S, T.quiet, 400, 15)}${text(sure(a), R, b2, S, { c: T.quiet, a: 'end' })}</g>`; };
  // the leader's field: the number runs from margin to margin, whatever the height
  const field = (a, y, h) => { const c = T.ground, step = h > 360 ? 2 : h > 260 ? 1 : 0, Z = [SZ.name, SZ.num, SZ.big][step], E = [SZ.name, SZ.name, SZ.big][step], uz = step === 2 ? SZ.big : SZ.num, tz = [48, 56, 56][step], EL = [SZ.name, SZ.num, SZ.big][step], air = [15, 20, 26][step], foot = [16, 24, 32][step];
    const [v, u] = value(a), n = v.replace('~', ''), uw = wide(u, uz, 600), tw = n === v ? 0 : wide('~', tz, 600) + 4, b1 = y + air + cap(Z), b2 = step ? b1 + Z * 1.13 : b1, b4 = y + h - foot, b3 = b4 - cap(EL) - [16, 20, 26][step];
    const z = Math.min(SZ.max, (b3 - b2 - [16, 20, 40][step]) / .7, 100 * (R - M - uw - 8 - tw + 6) / wide(n, 100, 600)), nx = M - 2 + tw, x = step ? M + [0, 48, 58][step] : TX, gz = [30, 36, 44][step], gx = step ? M + gz / 2 : P;
    const g = [18, 22, 28][step], w = step ? 600 : 500, ue = nx + wide(n, z, 600) + 8;
    return `<g data-alert>${rect(0, y, W, h, T.signal)}${glyph(a.kind, gx, b1 - cap(Z) / 2, gz, c)}${text(a.name, x, b1, Z, { w: 600, c })}${step ? arrow(turn(a), gx, b2 - cap(Z) / 2, g, c, g * .14) + text(where(a), x, b2, Z, { c }) : goes(a, R - wide(where(a), Z, 500) - g - 8, b1, Z, c, 500, g)}`
      + `${tw ? text('~', M - 2, b3 - cap(z) / 2 + tz * .27, tz, { w: 600, c }) : ''}${text(n, nx, b3, z, { w: 600, c })}${text(u, ue + uw > R - 14 ? R - uw : ue, b3, uz, { w: 600, c })}${says(a, M, b4, EL, c, w, g)}${text(sure(a), R, b4, E, { c, w: step === 2 ? 400 : 500, a: 'end' })}</g>`; };
  const you = (y, h) => { const b = y + h / 2 + cap(S) / 2; return text('You', TX, b, S, { c: T.quiet }) + rect(TX + wide('You', S) + 12, y + h / 2 - .5, R - TX - wide('You', S) - 12, 1, T.line); };

  // ---- keys: one white key, the rest bare words, Stop apart behind a cut
  const KY = 814, KH = 76, KM = KY + KH / 2;
  const hit = (x, w, name) => `<rect data-touch="${name}" x="${x}" y="${KY}" width="${w}" height="${KH}" fill="none" pointer-events="all"/>`;
  const menu = (x, c = T.white) => [-7, 0, 7].map(d => rect(x - 12, KM + d - 1.25, 24, 2.5, c)).join(''), nb = KM + cap(SZ.name) / 2;
  const keys = L => { const f = SZ.name, stop = R - wide('Stop', f, 600), mute = 2 * M + wide('Mute', SZ.num, 600), all = wide('Mute all', f, 600), g = (stop - mute - all - 24 - 2) / 4, m = stop - 2 * g - 2 - 24; // equal gaps
    return hit(stop - g, W - stop + g, 'Stop') + text('Stop', stop, nb, f, { w: 600 }) + rect(stop - g - 2, KM - 14, 2, 28, T.line) + hit(m - g / 2 - 1, 26 + g, 'Menu') + menu(m + 12) + (L
    ? `<rect data-touch="Mute" x="0" y="${KY}" width="${n1(mute)}" height="${KH}" fill="${T.white}"/>` + text('Mute', M, KM + cap(SZ.num) / 2, SZ.num, { w: 600, c: T.ground }) + hit(n1(mute + 2), n1(all + 1.4 * g), 'Mute all') + text('Mute all', mute + g, nb, f, { w: 600 }) : ''); };

  // ---- the screen
  const BOTTOM = 811, FULL = 400, HEAD = 208, LOW = 290;
  const place = a => a.rel === 'beside' ? 0 : back(a) ? -(a.ft ?? a.minFt) : 1e6 + (a.ft ?? a.minFt);
  const draw = (el, s) => {
    const al = s.alerts, L = al[0], more = al.length - 1, behind = al.some(back), after = al.some(a => place(a) < 1e6); let o = '';
    if (!L) { const v = view(FULL, 84, 1.15), z = Math.min(SZ.max, 100 * (R - M + 14) / wide(s.mph, 100, 600));
      o += road(v, s, 915, 1) + scale(v) + CAR(CX, v.nose, v.car, { body: T.white, shade: T.quiet, glass: T.ground }) + text('10 s', CX, reach(v, s) - 8, S, { a: 'middle' });
      o += text(s.mph, M - 6, FULL + 316, z, { w: 600 }) + text('mph', M, FULL + 368, SZ.big, { w: 600 }) + text('Listening', R, FULL + 368, SZ.big, { c: T.quiet, a: 'end' }); }
    else { const rest = more ? more * ROW + YOU + 24 : 0, end = Math.min(FULL, Math.max(LOW, BOTTOM - rest - HEAD)), t = (end - LOW) / (FULL - LOW), v = view(end, 48 + 36 * Math.max(0, Math.min(1, t)), behind ? 2.5 : 1.15 * Math.max(.15, t));
      const over = al.some(a => !a.exact && !back(a) && a.rel !== 'beside' && v.yAt(a.minFt) > reach(v, s)), rows = al.slice().sort((a, b) => place(b) - place(a)), hl = BOTTOM - end - rest;
      let y = end + (more ? 8 : 0), past = 0, into = y, list = ''; for (const a of rows) { if (!past && place(a) < 1e6) { list += you(y, YOU); y += YOU; past = 1; } if (a === L) { if (a === rows[0]) y = end; else y += 6; into = y; list += field(a, y, hl); y += hl + 4; } else { list += row(a, y); y += ROW; } }
      if (more && !past) list += you(y, YOU);
      const touch = L === rows[0], rest2 = al.slice(1), lb = back(L), span = L.exact ? null : [v.yAt(L.minFt, lb), v.yAt(L.maxFt, lb)].sort((m, n) => m - n);
      const on = (y, d) => span && y > span[0] - 1 && y < span[1] + 2 || touch && !lb && y > (span ? span[1] : v.yAt(L.ft)) && (!side(L) || side(L) === d); // is there paint under this stripe
      const rough = y => rest2.some(a => !a.exact && [0, 1].some(k => (a.rel === 'beside' || k === +back(a)) && y > Math.min(v.yAt(a.minFt, k), v.yAt(a.maxFt ?? 1e5, k)) && y < Math.max(v.yAt(a.minFt, k), v.yAt(a.maxFt ?? 1e5, k))));
      o += road(v, s, 915, !over, al.filter(a => !a.exact).flatMap(a => (a.rel === 'beside' ? [0, 1] : [+back(a)]).map(k => [v.yAt(a.minFt, k), v.yAt(a.maxFt ?? 1e5, k)].sort((m, n) => m - n)))) + rest2.filter(a => !a.exact).map(a => mark(v, a, rest2)).join('') + paint(v, L, touch, rest2) + scale(v, behind && (touch && !rest2.some(a => a.exact && back(a)) ? 2 : 1), y => on(y, -1) || rough(y) ? T.ground : T.quiet) + rest2.filter(a => a.exact).map(a => mark(v, a, rest2, on)).join('');
      if (!over) o += text('10 s', CX, reach(v, s) - 8, S, { a: 'middle' });
      o += CAR(CX, v.nose, v.car, { body: T.white, shade: T.quiet, glass: T.ground }) + speed(v, s.mph, touch && side(L) <= 0) + list; }
    if (s.hidden?.muted) o += text(`+${s.hidden.muted} muted`, R, FAR + cap(S) / 2, S, { c: T.quiet, a: 'end' });
    el.innerHTML = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} 915" width="${W}" height="915" style="display:block;font-family:'${F}',sans-serif;font-variant-numeric:tabular-nums">${o}${keys(L)}</svg>`;
  };
  return { draw, T, F };
})();
