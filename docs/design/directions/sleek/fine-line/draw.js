/* FINE LINE. One function draws a whole screen from a scene. Every position follows from the data and the numbers below.
 * The dial looks forward: r(ft) = a + k * log10(ft / 100). One whole circle at 300 ft, all farther lines are arcs ahead that run off the screen,
 * the road you drive in ten seconds lies on the axis. The alert that counts is the only colored thing: its place, a line, its field. */
window.FINE = (() => {
  const T = { ground: '#0a0a0b', key: '#1d1e21', lane: '#33353a', area: '#64666c', line: '#8b8d93', soft: '#b3b5ba', white: '#f6f6f4', signal: '#ff6f31' };
  const W = 412, CX = 206, X0 = 24, X1 = 68, X2 = 388, X3 = 184, END = 812, TOP = 49, FONT = 'Geist';
  const MARKS = [[100, '100'], [300, '300'], [1000, '1,000'], [2640, '½ mi'], [10560, '2 mi'], [31680, '6 mi']], ARCS = [2640, 10560, 31680];
  const SECTOR = { ahead: [[-55, 55]], behind: [[125, 235]], beside: [[60, 120], [240, 300]], 'ahead right': [[7.5, 82.5]], 'ahead left': [[-82.5, -7.5]], unknown: [[0, 180], [180, 360]] };

  const cv = document.createElement('canvas').getContext('2d'), px = v => Math.round(v * 100) / 100, lg = ft => Math.log10(ft / 100);
  const met = (s, size, w, ls) => { cv.font = `${w} ${size * 8}px "${FONT}"`; cv.letterSpacing = ls * 8 + 'px'; const m = cv.measureText(s); return { L: m.actualBoundingBoxLeft / 8, R: m.actualBoundingBoxRight / 8, H: m.actualBoundingBoxAscent / 8 }; };
  const cap = size => met('0', size, 600, 0).H;
  // text whose INK (not its box) begins, ends or is centred at x. -> { svg, l, r }
  function t(x, y, s, size, o = {}) {
    const w = o.w ?? 400, ls = o.ls ?? (size > 40 ? -.045 * size : size > 30 ? -.035 * size : size > 21 ? -.012 * size : 0), m = met(s, size, w, ls), at = o.at ?? 'l', x0 = at === 'l' ? x + m.L : at === 'r' ? x - m.R : x - (m.R - m.L) / 2;
    return { l: x0 - m.L, r: x0 + m.R, y, size, svg: `<text x="${px(x0)}" y="${px(y)}" font-size="${size}" font-weight="${w}" letter-spacing="${px(ls)}" fill="${o.c ?? T.white}">${s}</text>` };
  }
  const RND = 'stroke-linecap="round" stroke-linejoin="round"', ln = (d, c, w = 1, more = '') => `<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" ${more}/>`;
  const rect = (x, y, w, h, c) => `<rect x="${x}" y="${px(y)}" width="${w}" height="${px(h)}" fill="${c}"/>`, dot = (x, y, r, c) => `<circle cx="${px(x)}" cy="${px(y)}" r="${r}" fill="${c}"/>`;

  // ---- pictograms: one family, 24 grid, one line of 1.75, round ends. The two police cars are one car: with a light bar, or with radio over the roof
  const P = {
    patrol: 'M4.6 11.5L6.4 7.2A2 2 0 0 1 8.2 6H15.8A2 2 0 0 1 17.6 7.2L19.4 11.5M3.5 17.8V13.5A2 2 0 0 1 5.5 11.5H18.5A2 2 0 0 1 20.5 13.5V17.8ZM5.6 17.8V20M18.4 17.8V20M9.8 3H14.2M7.2 14.65H7.9M16.1 14.65H16.8',
    router: 'M5.2 14L6.8 10.4A2 2 0 0 1 8.6 9.2H15.4A2 2 0 0 1 17.2 10.4L18.8 14M3.5 19.6V16A2 2 0 0 1 5.5 14H18.5A2 2 0 0 1 20.5 16V19.6ZM5.6 19.6V21.6M18.4 19.6V21.6M9.9 5.9A3.4 3.4 0 0 1 14.1 5.9M7.3 3.2A7.4 7.4 0 0 1 16.7 3.2M7.2 16.8H7.9M16.1 16.8H16.8',
    camera: 'M8.1 3.9L20.9 7.8L19.3 13L6.5 9.1ZM11.4 10.7L9.9 15.8H3.6M3.6 12V20.4',
    report: 'M5.5 3.8H18.5A2 2 0 0 1 20.5 5.8V14.6A2 2 0 0 1 18.5 16.6H11.6L7.2 20.4V16.6H5.5A2 2 0 0 1 3.5 14.6V5.8A2 2 0 0 1 5.5 3.8ZM12 7.2V10.6M12 13.3H12.01',
    aircraft: 'M5.5 3.8H20M12.8 3.8V7.6M9.4 7.6H14A7 7 0 0 1 21 14.6A2 2 0 0 1 19 16.6H12.6A5 5 0 0 1 7.9 13.3L7.2 11.4H3M3 8.8V14M14.6 7.7V10.6A2 2 0 0 0 16.6 12.6H20.6M9.8 20.2H20M12.9 16.6V20.2M17.4 16.6V20.2' };
  const pict = (k, x, y, s, c, w = 1.75) => `<path transform="translate(${px(x)} ${px(y)}) scale(${px(s / 24)})" d="${P[k]}" fill="none" stroke="${c}" stroke-width="${w}" ${RND}/>`;
  // which way: an arrow in steps of 45 degrees, the same step as its word. Both sides: two heads
  function arrow(a, x, y, s, c, w = 2) {
    const h = s / 2, q = s * .3; if (a.rel === 'unknown') return `<circle cx="${px(x + h)}" cy="${px(y + h)}" r="${px(h - 1)}" fill="none" stroke="${c}" stroke-width="${w}" stroke-dasharray="3 3.6"/>`;
    if (way(a) === 'Either side') return ln(`M${x} ${px(y + h)}H${x + s}M${px(x + q)} ${px(y + h - q)}L${x} ${px(y + h)}L${px(x + q)} ${px(y + h + q)}M${px(x + s - q)} ${px(y + h - q)}L${x + s} ${px(y + h)}L${px(x + s - q)} ${px(y + h + q)}`, c, w, RND);
    const deg = { ahead: 0, 'ahead right': 45, right: 90, 'behind right': 135, behind: 180, 'behind left': 225, left: 270, 'ahead left': 315 }[way(a).toLowerCase()] ?? 0;
    return ln(`M${h} ${s}V0M${px(h - q * 1.15)} ${px(q * 1.15)}L${h} 0L${px(h + q * 1.15)} ${px(q * 1.15)}`, c, w, RND + ` transform="translate(${px(x)} ${px(y)}) rotate(${deg} ${h} ${h})"`);
  }
  // you and it, the dot between: closing in, opening, or two level lines. Fast has a second pair. -> { svg, w }
  function trendSign(a, x, y, c, w = 2, z = 1) {
    const fast = a.fastClosing, d = { closer: fast ? 'M0 0l5 5l-5 5M7 0l5 5l-5 5M36 0l-5 5l5 5M29 0l-5 5l5 5' : 'M0 0l5 5l-5 5M20 0l-5 5l5 5', away: 'M5 0l-5 5l5 5M15 0l5 5l-5 5', steady: 'M0 2h18M0 8h18' }[a.trend], W0 = { closer: fast ? 36 : 20, away: 20, steady: 18 }[a.trend];
    if (!d) return { svg: '', w: 0 }; return { w: W0 * z, svg: `<g transform="translate(${px(x)} ${px(y)}) scale(${z})">${ln(d, c, px(w / z), RND)}${a.trend === 'steady' ? '' : dot(W0 / 2, 5, 2, c)}</g>` };
  }

  // ---- words
  const way = a => { if (a.rel === 'beside' && a.sideKnown === false) return 'Either side'; if (a.bearing == null) return a.rel[0].toUpperCase() + a.rel.slice(1);
    const b = a.bearing, s = Math.abs(b), side = s < 15 || s > 165 ? '' : b > 0 ? ' right' : ' left'; return s < 70 ? 'Ahead' + side : s > 110 ? 'Behind' + side : b > 0 ? 'Right' : 'Left'; };
  const timed = a => a.etaS && a.trend === 'closer' ? a.etaS < 120 ? `in ${a.etaS} s` : `in ${Math.round(a.etaS / 60)} min` : '';
  const trend = a => a.muted ? `muted ${a.muted}` : a.silentS ? `heard ${a.silentS} s ago` : timed(a) || (a.fastClosing ? 'closing fast' : a.trend ?? '');
  const num = a => a.coarse ? a.maxFt ? `${a.minFt}–${a.maxFt}` : a.minFt + '+' : a.ft > 1320 ? (a.ft / 5280).toFixed(1) : (a.ft ?? 0).toLocaleString('en-US');
  const unit = a => !a.coarse && a.ft > 1320 ? 'mi' : 'ft', near = a => (a.ft ?? a.minFt) <= 1500, quiet = a => !!(a.silentS || a.muted), about = a => !a.exact && !a.coarse;
  const sure = a => a.coarse ? 'rough' : a.ageMin ? `${a.ageMin} min old` : a.exact ? `±${a.errFt} ft` : `${a.minFt}–${a.maxFt.toLocaleString('en-US')} ft`;

  // ---- the dial. B: where the rows or the field begin
  function dial(s, lead, D, B, tied) {
    const { cy, a, k, speed } = D, r = ft => a + k * lg(ft), at = (deg, R) => [CX + R * Math.sin(deg * Math.PI / 180), cy - R * Math.cos(deg * Math.PI / 180)], pt = (deg, R) => at(deg, R).map(px).join(' ');
    const arc = (R, d0, d1) => `M${pt(d0, R)}A${px(R)} ${px(R)} 0 ${d1 - d0 > 180 ? 1 : 0} 1 ${pt(d1, R)}`, R3 = r(300), R6 = r(31680), few = k < 70;
    const shape = (d0, d1, R0, R1) => { const big = d1 - d0 > 180 ? 1 : 0; return `M${pt(d0, R1)}A${px(R1)} ${px(R1)} 0 ${big} 1 ${pt(d1, R1)}L${pt(d1, R0)}A${px(R0)} ${px(R0)} 0 ${big} 0 ${pt(d0, R0)}Z`; };
    const spans = s.alerts.filter(x => x.minFt), marks = s.alerts.filter(x => x.ft && !x.minFt), hot = spans.find(x => x === lead && /ahead/.test(x.rel)), parts = x => SECTOR[x.rel] ?? SECTOR.unknown;
    const cover = spans.filter(x => /ahead|unknown/.test(x.rel)), ten = s.mph * 5280 / 3600 * 10, road = D.road && ten > 140 && !hot;
    // the lines: one whole circle at 300 ft; what is farther are arcs ahead that run off the screen, or fade out beside you
    let o = `<circle cx="${CX}" cy="${px(cy)}" r="${px(R3)}" fill="none" stroke="${T.line}"/>`; const id = 'fade' + s.id, arcs = ARCS.filter(f => f !== 2640 || !few);
    o += `<defs><linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${px(cy - R6 * .5)}" y2="${px(cy - R6 * .08)}"><stop stop-color="${T.line}"/><stop offset="1" stop-color="${T.line}" stop-opacity="0"/></linearGradient></defs>`;
    for (const f of arcs) { const R = r(f), edge = R > CX ? Math.asin(CX / R) * 180 / Math.PI : 90; o += ln(arc(R, -edge, edge), cy - R * Math.cos(edge * Math.PI / 180) < cy - R6 * .5 ? T.line : `url(#${id})`); }
    // the scale: one rule, every number stands on its own line, all in one column. Where an area lies the number steps aside: 300 to the foot of its circle, 100 and 1,000 are left out
    const foot = road ? D.road : 0, half = R => foot + (2 - foot) * (R - a) / (R6 - a), words = [], clash = (w, list) => list.some(([qx, qy]) => qx + 9 > w.l && qx - 9 < w.r && qy + 8 > w.y - 14 && qy - 8 < w.y), pts = marks.map(x => at(x.bearing, r(x.ft)));
    const free = ([f, word]) => { const w = met(word, 19, 400, 0).R + foot + (road ? 9 : 11), [n, m] = f === 100 && road ? [r(f), Math.hypot(w, r(f) + 14)] : [Math.hypot(11, r(f) + 4), Math.hypot(w, r(f) + 18)]; return !(f === 100 && m > R3 - 5) && !cover.some(x => n < r(x.maxFt ?? 1e6) + 1 && m > r(x.minFt) - 2); }, hundred = ['100 ft', '100'].find(w => free([100, w])), shown = MARKS.filter(m => m[0] === 100 ? hundred : !(m[0] === 2640 && few) && free(m)).map(([f, word]) => [f, f === 100 ? hundred : f === 300 && hundred !== '100 ft' ? '300 ft' : word]), at300 = shown.some(m => m[0] === 300), column = x => shown.map(([f, word]) => ({ f, ...t(x, cy - r(f) - (f === 100 && road ? 0 : 4.5), word, 19, { at: 'r', c: T.soft }) }));
    let col = CX - foot - (road ? 9 : 11), ws = column(col); for (let i = 0; i < 40 && ws.some(w => clash(w, pts)); i++) ws = column(--col); words.push(...ws);
    const footed = (R, word) => { const w = met(word, 19, 400, 0).R / 2; words.push({ f: 0, ...t(CX, cy + Math.sqrt(R * R - w * w) - 4, word, 19, { at: 'c', c: T.soft }) }); }; if (!at300) { if (R3 < 78 && !spans.some(x => /beside|unknown/.test(x.rel))) words.push({ f: 0, ...t(CX + R3 + 8, cy + 6.7, '300 ft', 19, { c: T.soft }) }); else footed(R3, '300 ft'); }
    // behind there is a scale too, as soon as something is there: the line nearest to it
    const back = marks.filter(x => Math.abs(x.bearing) > 90 && x.ft > 420).map(x => MARKS.reduce((p, q) => Math.abs(lg(q[0]) - lg(x.ft)) < Math.abs(lg(p[0]) - lg(x.ft)) ? q : p)).sort((p, q) => q[0] - p[0])[0];
    if (back) { footed(r(back[0]), back[1] + (back[0] < 2000 ? ' ft' : '')); o += ln(arc(r(back[0]), 180 - 44, 180 + 44), T.line); }
    for (const x of spans.toReversed()) for (const [p, q] of parts(x)) { // an area breaks the lines 4 dp before its edge. What went quiet is only an outline
      const R0 = r(x.minFt), R1 = x.maxFt ? r(x.maxFt) : R6 * 2, e = 4 * 180 / Math.PI / R3; if (quiet(x)) { const mid = (p + q) / 2, edge = d => { const c = -Math.cos(d * Math.PI / 180), R = x.maxFt ? R1 : c > .1 ? (B - cy) / c : R6; return `M${pt(d, R0)}L${pt(d, R)}`; }; o += ln(edge(p) + edge(q) + arc(R0, p, q) + (x.maxFt ? arc(R1, p, q) : ''), T.line); const [ix, iy] = at(mid, x.maxFt ? (R0 + R1) / 2 : R0 + 25); if (iy < B - 14) o += pict(x.kind, ix - 11, iy - 11, 22, T.soft, 1.9); continue; }
      o += `<path d="${shape(p - e, q + e, Math.max(R0 - 4, 1), R1 + 4)}" fill="${T.ground}"/><path d="${shape(p, q, R0, R1)}" fill="${x === lead ? T.signal : T.area}"/>`; }
    // straight ahead, up to the 6 mi line: the road. Its solid part is what you drive in ten seconds
    if (road) { const y = R => px(cy - R), Rt = r(ten), h0 = foot, h1 = half(Rt), h2 = half(R6), w = t(CX + h1 + 15, cy - Rt + 6.7, 'in 10 s', 19, { w: 500 });
      o += `<path d="M${CX - h0} ${y(a)}L${CX - h2} ${y(R6)}H${CX + h2}L${CX + h0} ${y(a)}Z" fill="${T.ground}"/>` + ln(`M${px(CX - h1)} ${y(Rt)}L${CX - h2} ${y(R6)}M${px(CX + h1)} ${y(Rt)}L${CX + h2} ${y(R6)}`, T.line) + `<path d="M${CX - h0} ${y(a)}L${px(CX - h1)} ${y(Rt)}H${px(CX + h1)}L${CX + h0} ${y(a)}Z" fill="${T.lane}"/>` + rect(px(CX - h1 - 5), cy - Rt - 1.5, px(2 * h1 + 10), 3, T.white); words.push({ f: 0, ...w });
      for (let i = 1; i < 10; i++) { const f0 = Math.max(ten / 10 * i, 118), f1 = ten / 10 * (i + .5); if (f1 < f0 * 1.05) continue; const w0 = half(r(f0)) * .045 + .4, w1 = half(r(f1)) * .045 + .4; o += `<path d="M${px(CX - w0)} ${y(r(f0))}L${px(CX - w1)} ${y(r(f1))}H${px(CX + w1)}L${px(CX + w0)} ${y(r(f0))}Z" fill="${T.soft}"/>`; } }
    else { o += ln(`M${CX} ${px(cy - (cover.length ? Math.max(...cover.filter(x => x.maxFt).map(x => r(x.maxFt)), a) : a))}V${px(cy - R6)}`, T.line); }
    for (const w of words) { if (w.f === 100 && !road) o += ln(`M${px(w.l)} ${px(cy - a)}H${CX}`, T.line); if (w.f === 1000) { const g = v => Math.asin((v - CX) / r(1000)) * 180 / Math.PI; o += road ? ln(arc(r(1000), g(w.l), g(CX - half(r(1000)) - 9)), T.line) : ln(`M${CX - 8} ${px(cy - r(1000))}H${CX}`, T.line); } o += w.svg; }
    // an exact place is tied to its field by one line straight down, a step aside if the speed is in the way
    if (tied && !lead.minFt && lead.ft) { const [mx, my] = pts[marks.indexOf(lead)], dx = mx - CX, cw = met(String(s.mph), speed, 600, -.045 * speed).R / 2 + 9, x1 = CX + (dx < 0 ? -1 : 1) * Math.max(Math.abs(dx), my < cy ? cw : 0);
      o += Math.abs(x1 - mx) < 1 ? ln(`M${px(mx)} ${px(my)}V${B + 1}`, T.signal, 3) : ln(`M${px(mx)} ${px(my)}H${px(x1 - Math.sign(x1 - mx) * 12)}Q${px(x1)} ${px(my)} ${px(x1)} ${px(my + 12)}V${B + 1}`, T.signal, 3); }
    // exact places: one dot at the true spot, the lines run on under it. The sign stands beside it where there is room, else the row alone names it
    const signs = [], sz = few ? 19 : 21; marks.forEach((x, i) => { const [mx, my] = pts[i]; if (x === lead) { o += dot(mx, my, 10, T.signal); return; }
      const on = !!hot && x.ft > hot.minFt && x.ft < hot.maxFt && Math.abs(x.bearing) < 55; let best = null, cost = 3;
      for (const g of [90, 270, x.bearing + 90, x.bearing - 90, 60, 120, 300, 240, 0, 180, 30, 330, 150, 210]) { const [qx, qy] = [mx + (sz / 2 + 11) * Math.sin(g * Math.PI / 180), my - (sz / 2 + 11) * Math.cos(g * Math.PI / 180)], R = Math.hypot(qx - CX, qy - cy); let c = 0;
        for (const f of [300, ...arcs]) if (Math.abs(R - r(f)) < 11 && (f === 300 || qy < cy)) c += 1; if (back && qy > cy && Math.abs(R - r(back[0])) < 12) c += 1; if (Math.abs(qx - CX) < 14 && qy < cy) c += 2;
        for (const w of words) if (qx + 13 > w.l && qx - 13 < w.r && qy + 12 > w.y - 15 && qy - 12 < w.y + 3) c += 4; pts.forEach((p, j) => { if (j !== i && Math.hypot(p[0] - qx, p[1] - qy) < 19) c += 4; }); for (const p of signs) if (Math.hypot(p[0] - qx, p[1] - qy) < 38) c += 4;
        for (const z of spans) if (R > r(z.minFt) - 14 && R < (z.maxFt ? r(z.maxFt) : R6) + 14 && parts(z).some(([p, q]) => { let b = Math.atan2(qx - CX, cy - qy) * 180 / Math.PI; if (b < p - 9) b += 360; return b < q + 9; })) c += 4;
        if (qx < 18 || qx > W - 18 || qy < 40 || qy > B - 14) c += 5; if (s.hidden?.muted && qx > 290 && qy < 62) c += 4; if (c < cost) { cost = c; best = [qx, qy]; } }
      if (best) signs.push(best); o += dot(mx, my, 5, on ? T.ground : quiet(x) ? T.soft : T.white) + (best ? pict(x.kind, best[0] - sz / 2, best[1] - sz / 2, sz, quiet(x) ? T.soft : T.white, 1.9) : ''); });
    const h = cap(speed), y = cy + h / 2 - D.lift; o += t(CX, y, String(s.mph), speed, { at: 'c', w: 600 }).svg + t(CX, y + (speed > 100 ? 34 : 21), 'mph', 19, { at: 'c', c: T.soft }).svg;
    return `<g>${o}</g>`;
  }
  // the dial fills what the rows leave: 6 mi just under the status bar, the last line behind just over the rows
  function fit(s, B, speed) {
    const a = s.alerts.length === 1 && !s.alerts[0].minFt ? 100 : speed * .72, behind = Math.max(300, ...s.alerts.filter(x => /behind/.test(x.rel)).map(x => x.ft ?? 900)), q = lg(behind), pad = B > 500 || s.alerts.some(x => x.ft && !x.minFt && /behind/.test(x.rel) && x.ft < 420) ? 20 : 12, k = (B - pad - TOP - 2 * a) / (lg(31680) + q);
    return { cy: B - pad - a - k * q, a, k, speed, lift: 6 };
  }

  // ---- rows. What is near is set larger and higher, built like the filled one: the list has the depth of the road
  const NONE = { svg: '', w: 0 }, ROW = a => near(a) ? 80 : 58, signOf = (a, ...p) => quiet(a) || timed(a) ? NONE : trendSign(a, ...p);
  function row(a, y) {
    const ink = quiet(a) ? T.soft : T.white, head = b => pict(a.kind, X0 - 3, b - 21, 28, ink) + t(X1, b, a.name, 22, { w: 600, c: ink }).svg, small = (x, b, s, o = {}) => t(x, b, s, 19, { c: T.soft, ...o }).svg, turn = b => arrow(a, X0 + 3, b - 14.6, 16, ink) + small(X1, b, way(a), { w: 500, c: ink });
    const value = (b, z) => { const u = t(X2, b, unit(a), 22, { at: 'r', w: 500, c: ink }); return u.svg + t(u.l - 7, b, (about(a) ? '~' : '') + num(a), z, { at: 'r', w: 600, c: ink }).svg; };
    if (near(a)) { const b = y + 27; return head(b) + small(X2, b, sure(a), { at: 'r' }) + turn(b + 23) + signOf(a, X0 + 1, b + 33.3, T.soft).svg + small(X1, b + 45, trend(a)) + value(b + 45, 48); }
    const b = y + 27, sg = signOf(a, X3, b + 11.3, T.soft); return head(b) + turn(b + 23) + sg.svg + small(X3 + (sg.w ? sg.w + 7 : 0), b + 23, trend(a)) + small(X2, b + 23, sure(a), { at: 'r' }) + value(b + 1, 34);
  }
  function plate(a, y, h, z) { // the one that counts, among many
    const k = T.ground, base = y + h - 20, u = t(X2, base, unit(a), 22, { at: 'r', w: 600, c: k }), n = t(u.l - 7, base, num(a), z, { at: 'r', w: 600, c: k }), small = (x, yy, s, o = {}) => t(x, yy, s, 19, { w: 500, c: k, ...o }).svg;
    return pict(a.kind, X0 - 3, y + 10, 28, k) + t(X1, y + 31, a.name, 22, { w: 600, c: k }).svg + small(X2, y + 31, sure(a), { at: 'r' }) + n.svg + u.svg + (about(a) ? t(n.l - 5, base - z * .16, '~', 48, { at: 'r', w: 600, c: k }).svg : '')
      + arrow(a, X0 + 3, base - 38.6, 16, k) + small(X1, base - 24, way(a)) + signOf(a, X0 + 1, base - 11.7, k).svg + small(X1, base, trend(a));
  }
  // a rough band is a wide figure: it takes a line of its own
  function band(a, y) {
    const k = T.ground, { x, z, h } = big(a), top = y + 31, base = top + 13 + h, last = base + 28, o = { w: 500, c: k }, w = t(X2, last, trend(a), 19, { ...o, at: 'r' }), sw = signOf(a, 0, 0, k).w;
    return pict(a.kind, X0 - 3, y + 10, 28, k) + t(X1, top, a.name, 22, { w: 600, c: k }).svg + t(X2, top, sure(a), 19, { ...o, at: 'r' }).svg + t(x, base, num(a), z, { w: 600, c: k }).svg + t(X2, base, unit(a), 22, { w: 600, c: k, at: 'r' }).svg
      + arrow(a, X0 + 3, last - 14.6, 16, k) + t(X1, last, way(a), 19, o).svg + (sw ? trendSign(a, w.l - sw - 7, last - 11.7, k).svg : '') + w.svg;
  }
  // the one that counts, with room: it takes the lower screen. Its figure is as large as the width allows
  function big(a) { const x = X0 + (about(a) ? 32 : 0); let z = 200; while (t(x, 0, num(a), z, { w: 600 }).r > 342) z -= 2; return { x, z, h: cap(z), H: Math.round(44 + 22 + cap(z) + 24 + cap(28) + 24) }; }
  function field(a, y) {
    const k = T.ground, { x, z, h } = big(a), top = y + 44, base = top + 22 + h, last = base + 24 + cap(28), o = { w: 600, c: k }, w = t(X2, last, trend(a), 28, { ...o, at: 'r' }), sw = signOf(a, 0, 0, k, 2.8, 1.4).w;
    return pict(a.kind, X0 - 4, y + 17, 33, k, 1.9) + t(X1, top, a.name, 28, o).svg + t(X2, top, sure(a).replace(/(–.+) ft$/, '$1'), 19, { at: 'r', w: 500, c: k }).svg + (about(a) ? t(X0, base - h * .36, '~', 48, o).svg : '') + t(x, base, num(a), z, o).svg + t(X2, base, unit(a), 48, { ...o, at: 'r' }).svg
      + arrow(a, X0 + 1.5, last - 20.6, 21.5, k, 2.8) + t(X1, last, way(a), 28, o).svg + (sw ? trendSign(a, px(w.l - sw - 11), last - 17, k, 2.8, 1.4).svg : '') + w.svg;
  }
  function you(y, h) { const m = Math.round(y + h / 2) + .5, w = t(X1, m + 6.7, 'You', 19, { w: 500 }); return w.svg + ln(`M0 ${m}H${X1 - 12}M${px(w.r + 12)} ${m}H${W}`, T.line); }

  // ---- keys: one group cut in three, Stop apart. On the field they are cut out of it
  function keys(lead, on) {
    const y = 820, h = 76, R = 22, key = (x, w, l, r, name) => `<path data-touch="${name}" d="M${x + l} ${y}H${x + w - r}a${r} ${r} 0 0 1 ${r} ${r}V${y + h - r}a${r} ${r} 0 0 1 ${-r} ${r}H${x + l}a${l} ${l} 0 0 1 ${-l} ${-l}V${y + l}a${l} ${l} 0 0 1 ${l} ${-l}Z" fill="${on ? T.ground : T.key}"/>`;
    let o = key(24, 172, R, 0, 'Mute') + key(198, 64, 0, 0, 'Mute all') + key(264, 56, 0, R, 'Menu') + key(328, 60, R, R, 'Stop');
    o += lead ? t(40, y + 34, 'Mute', 22, { w: 600 }).svg + t(40, y + 58, lead.name, 19, { c: T.soft }).svg : t(40, y + 45.5, 'Mute', 22, { w: 600, c: T.soft }).svg;
    const c = lead ? T.white : T.soft; return o + t(230, y + 34, 'Mute', 19, { at: 'c', w: 500, c }).svg + t(230, y + 57, 'all', 19, { at: 'c', w: 500, c }).svg + ln(`M281 ${y + 30.5}h22M281 ${y + 38}h22M281 ${y + 45.5}h22`, T.white, 2, 'stroke-linecap="round"') + t(358, y + 44.7, 'Stop', 19, { at: 'c', w: 600 }).svg;
  }

  function draw(el, s) {
    const n = s.alerts.length, lead = s.alerts.find(a => !a.muted) ?? s.alerts[0], isBack = a => /behind/.test(a.rel) || Math.abs(a.bearing ?? 0) > 110, isSide = a => a.rel === 'beside', far = a => a.ft ?? a.maxFt ?? a.minFt;
    const ahead = s.alerts.filter(a => !isBack(a) && !isSide(a)).sort((a, b) => far(b) - far(a)), rest = [...s.alerts.filter(isSide), ...s.alerts.filter(isBack).sort((a, b) => far(a) - far(b))];
    let o = '', floor = false;
    if (!n) o = dial(s, null, { cy: 546, a: 100, k: 158.8, speed: 200, road: 52, lift: 0 }, 915) + t(CX, 772, 'Listening', 22, { at: 'c', w: 500 }).svg;
    else {
      const all = [...ahead, ...(rest.length ? ['you'] : []), ...rest], last = all.at(-1) === lead, first = all[0] === lead, Y = 28, GAP = 7, F = big(lead), PAD = first ? 0 : 5, others = PAD + s.alerts.filter(a => a !== lead).reduce((p, a) => p + ROW(a), 0) + (rest.length ? Y : 0);
      const H0 = last ? F.H - 820 + END : F.H, wide = END - others - H0 - 2 * GAP >= 370, tight = others > 330, H = wide ? H0 : lead.coarse ? Math.round(31 + 13 + F.h + 28 + 17) : tight ? 120 : 130, z = tight ? 80 : 92; floor = last;
      const B = Math.round(END - others - H - (first ? GAP : 2 * GAP) + (last ? GAP : 0)), D = fit(s, B, tight ? 64 : 78); D.road = n === 1 ? 26 : 0;
      o = dial(s, lead, D, B, first) + (first ? '' : ln(`M0 ${B - .5}H${W}`, T.line)); let y = B + PAD;
      all.forEach((a, i) => { if (a === 'you') { o += you(y, Y); y += Y; } else if (a === lead) { if (i) y += GAP; o += `<g data-alert>${rect(0, y, W, last ? 915 - y : H, T.signal)}${wide ? field(a, y) : a.coarse ? band(a, y) : plate(a, y, H, z)}</g>`; y += H + GAP; } else { o += row(a, y); y += ROW(a); } });
    }
    if (s.hidden?.muted) o += t(X2, TOP - 4.5, `+${s.hidden.muted} muted`, 19, { at: 'r', c: T.soft }).svg;
    el.closest('[data-frame]')?.style.setProperty('--kit-nav', floor ? T.ground : '#c9ced2');
    el.innerHTML = `<svg width="${W}" height="915" viewBox="0 0 ${W} 915" style="display:block;background:${T.ground};font-family:'${FONT}',sans-serif;font-variant-numeric:lining-nums">${o}${keys(lead, floor)}</svg>`;
  }
  return { draw, T };
})();
