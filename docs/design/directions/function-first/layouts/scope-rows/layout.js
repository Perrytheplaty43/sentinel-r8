/* PLAN VIEW + ROWS. One engine: scene in, frame out. Nothing is placed by hand per scene. */
(() => {
  const RAD = Math.PI / 180, lg = Math.log10;
  // ---------- text ----------
  const probe = document.createElement('span'); probe.style.cssText = 'position:absolute;visibility:hidden;white-space:pre;left:-9999px;font-family:"Roboto Flex";font-variant-numeric:tabular-nums lining-nums';
  const memo = {}, tw = (s, size, wght = 600, wdth = 100) => memo[[s, size, wght, wdth]] ??= (() => { probe.style.fontSize = size + 'px'; probe.style.fontWeight = wght; probe.style.fontStretch = wdth + '%'; probe.textContent = s; return probe.getBoundingClientRect().width; })();
  const fit = (s, size, wght, max, hi = 100, lo = 72) => { let w = hi; while (w > lo && tw(s, size, wght, w) > max) w -= 2; return w; };
  const f = (size, wght, wdth) => `font-size:${size}px;font-weight:${wght};font-stretch:${wdth}%;`;
  const CAP = .711; // capital and figure height of Roboto Flex
  // ---------- facts to words ----------
  const com = n => String(n).replace(/(\d)(?=(\d{3})+$)/g, '$1,');
  const split = a => { if (!a.say) return null; const m = a.say.match(/^(~?)([\d.–]+) (ft|mi)$/); return { pre: m[1], num: m[2].replace(/\d{4,}/g, com), unit: m[3] }; };
  const where = a => { if (a.rel === 'unknown') return 'Direction unknown'; if (a.rel === 'beside' && a.sideKnown === false) return 'Either side'; const base = a.rel.startsWith('ahead') ? 'Ahead' : a.rel === 'beside' ? 'Beside' : 'Behind';
    if (a.bearing != null) { const b = Math.abs(a.bearing), off = b > 90 ? 180 - b : b; return base + (off >= 20 ? (a.bearing > 0 ? ' right' : ' left') : ''); }
    return base + (a.rel.includes('left') ? ' left' : a.rel.includes('right') ? ' right' : ''); };
  const span = a => a.exact || a.minFt == null || a.coarse ? null : `${com(a.minFt)}–${com(a.maxFt)} ft`;
  // Second fact of a row, longest wording first; the row takes the first one that fits.
  const extras = (a, n = 1) => { if (a.muted) return [`muted ${a.muted}`]; if (a.kind === 'r8' || (a.ft == null && !a.coarse)) return ['No distance']; if (span(a)) return [span(a)];
    const w = a.ageMin != null ? `${a.ageMin} min old` : a.altFt ? `${com(a.altFt)} ft up` : a.memory ? 'Known spot' : a.confidence === 'medium' ? 'Likely match' : a.confidence === 'low' ? 'Possible match' : null;
    if (a.altFt) return [(a.circling ? 'circling, ' : '') + w, w]; if (!a.exact) return w ? [w] : []; if (!w) return a.errFt && n < 4 ? [`Exact to ${com(a.errFt)} ft`, 'Exact'] : ['Exact'];
    return n < 4 ? ['Exact, ' + w[0].toLowerCase() + w.slice(1), w] : [w]; };
  const extra = (a, n) => extras(a, n).at(-1) ?? null;
  const exMark = a => a.muted ? 'mute' : a.circling ? 'circle' : null;
  const exHtml = (a, t, size) => exMark(a) ? `<span class="ln" style="gap:5px">${a.muted ? HK.icon('muteone', { size: size + 2 }) : t.startsWith('circling') ? '' : glyph('circle', Math.round(size * .74))}${t}</span>` : t;
  const exW = (a, t, size, wdth) => tw(t, size, 550, wdth) + (a.muted ? size + 7 : a.circling && !t.startsWith('circling') ? size * .74 + 5 : 0);
  // Trend sign: two tips that meet = the gap closes, two tips that part = it opens. It never points up or down, so it reads the same ahead and behind.
  const trend = a => { if (a.passed) return { g: 'out', w: 'passed' }; if (a.silentS) return { g: 'flat', w: `heard ${a.silentS} s ago` };
    if (a.trend === 'steady') return { g: 'flat', w: a.ft == null && !a.coarse ? 'signal steady' : 'steady' };
    return { g: a.trend === 'closer' ? 'in' : 'out', w: a.trend === 'closer' && a.etaS ? `in ${a.etaS} s` : a.fastClosing ? 'closing fast' : a.trend, strong: a.trend === 'closer' }; };
  const GW = (g, size) => Math.round(size * .74 * (g === 'in' || g === 'out' ? 1.4 : 1)), glyph = (g, h) => { const w = g === 'in' || g === 'out' ? 22 : 16; return `<svg width="${Math.round(h * w / 16)}" height="${h}" viewBox="0 0 ${w} 16" style="display:block;flex:none">${{
    in: '<path d="M1 1.5L10 8L1 14.5zM21 1.5L12 8L21 14.5z" fill="currentColor"/>', out: '<path d="M9 2.6L2 8L9 13.4zM13 2.6L20 8L13 13.4z" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linejoin="round"/>', flat: '<path d="M1.5 4h13v3h-13zM1.5 9.5h13v3h-13z" fill="currentColor"/>',
    circle: '<path d="M13.6 8A5.6 5.6 0 1 1 10.4 2.9" fill="none" stroke="currentColor" stroke-width="2.6"/><path d="M9 -.6l6 3.6-5.6 4z" fill="currentColor"/>' }[g]}</svg>`; };
  const trendHtml = (a, size, wdth, word) => { const t = trend(a), w = word ?? t.w; return `<span class="ln" style="gap:6px;${f(size, t.strong ? 700 : 500, wdth)}">${glyph(t.g, Math.round(size * .74))}${w}</span>`; };
  const trendW = (a, size, wdth, word) => { const t = trend(a); return GW(t.g, size) + 6 + tw(word ?? t.w, size, t.strong ? 700 : 500, wdth); };
  // Longer wordings of the arrival time, for rows with room.
  const words = a => a.trend === 'closer' && a.etaS && !a.passed && !a.silentS ? [`closer, there in ${a.etaS} s`, `there in ${a.etaS} s`, `in ${a.etaS} s`] : [trend(a).w];
  const pick = (list, ok) => list.find(ok) ?? list.at(-1);

  // ---------- direction: one rule for the picture and for the row signs ----------
  const sectors = a => { if (a.bearing != null) return a.bearingUnc <= 15 ? null : [[a.bearing, a.bearingUnc]]; const u = a.bearingUnc;
    return { ahead: [[0, u ?? 55]], 'ahead right': [[45, u ?? 37.5]], 'ahead left': [[-45, u ?? 37.5]], beside: [[-90, u ?? 30], [90, u ?? 30]], behind: [[180, u ?? 55]], unknown: [[0, 180]] }[a.rel]; };
  const P = (cx, cy, r, b) => [cx + r * Math.sin(b * RAD), cy - r * Math.cos(b * RAD)], n1 = v => +v.toFixed(1);
  const arc = (cx, cy, r, a, b) => { const [x, y] = P(cx, cy, r, a), [X, Y] = P(cx, cy, r, b); return `M${n1(x)} ${n1(y)}A${n1(r)} ${n1(r)} 0 ${b - a > 180 ? 1 : 0} 1 ${n1(X)} ${n1(Y)}`; };
  const ring = (cx, cy, r, R, a, b) => { const [x, y] = P(cx, cy, R, b), [X, Y] = P(cx, cy, r, a), [x2, y2] = P(cx, cy, r, b); const L = b - a > 180 ? 1 : 0;
    return `${arc(cx, cy, R, a, b)}L${n1(x2)} ${n1(y2)}A${n1(r)} ${n1(r)} 0 ${L} 0 ${n1(X)} ${n1(Y)}Z`; };
  // Row sign: the pictogram with a collar that points where the alert is.
  const sign = (a, D, lead) => { const c = 28, r = 25, s = sectors(a), off = a.muted || a.passed; let m = '';
    if (!s) m = `<path d="${arc(c, c, r, a.bearing - 14, a.bearing + 14)}" stroke="currentColor" stroke-width="9" fill="none"/>`;
    else if (a.rel === 'unknown') m = `<circle cx="28" cy="28" r="25" fill="none" stroke="currentColor" stroke-width="5" stroke-dasharray="8.09 5"/>`;
    else m = s.map(([b, u]) => `<path d="${arc(c, c, r, b - u, b + u)}" stroke="currentColor" stroke-width="6.5" fill="none"/>`).join('');
    const i = 32; return `<svg class="d" overflow="visible" width="${D}" height="${D}" viewBox="0 0 56 56" style="left:0;top:0"><circle cx="28" cy="28" r="25" fill="none" stroke="var(--track)" stroke-width="2.5"/>${m}<svg x="${28 - i / 2}" y="${28 - i / 2}" width="${i}" height="${i}" viewBox="0 0 48 48">${HK.glyph(a.kind, (off ? 'outline' : 'solid') + (D * i / 56 < 40 ? '24' : ''))}</svg></svg>`; };

  // ---------- sizes ----------
  const GEO = {
    '412x915': { plan: [0, 36, 412, 476], cx: 206, cy: 311, r0: 34, k: 96, list: [16, 482, 380, 320], keys: { y: 812, h: 76, x: 16, w: 380 }, m: 16, top: 44, flag: 28, lflag: 34, speed: 60, spY: 472 },
    '360x640': { plan: [0, 36, 360, 292], cx: 180, cy: 209, r0: 26, k: 58, list: [12, 296, 336, 258], keys: { y: 560, h: 64, x: 12, w: 336 }, m: 12, top: 42, flag: 26, lflag: 30, speed: 48, spY: 288, lb: [76, 62, 50] },
    '915x412': { plan: [112, 28, 512, 404], cx: 312, cy: 262, r0: 30, k: 83, list: [524, 34, 375, 362], keys: { x: 16, y: 34, w: 88, h: 362, side: 1 }, m: 16, top: 36, flag: 28, lflag: 34, speed: 62, spY: 396, px: 120 },
    '640x360': { plan: [84, 28, 334, 354], cx: 209, cy: 222, r0: 26, k: 66, list: [338, 32, 290, 316], keys: { x: 12, y: 32, w: 68, h: 316, side: 1 }, m: 12, top: 34, flag: 24, lflag: 28, speed: 48, spY: 346, px: 90, lb: [76, 64, 52] },
  };
  const MARKS = [[100, null], [300, '300 ft'], [1000, '1,000 ft'], [5280, '1 mi'], [26400, '5 mi']];

  const CAR = '<path d="M-6 -20h12a5 5 0 0 1 5 5v30a5 5 0 0 1 -5 5h-12a5 5 0 0 1 -5 -5v-30a5 5 0 0 1 5 -5z" fill="currentColor" stroke="#000" stroke-width="3" paint-order="stroke"/><path d="M-8 -7q8 -4 16 0l-2 6h-12zM-6.5 11h13l1.5 4h-16z" fill="#000"/>';

  // ---------- the picture ----------
  function plan(sc, G) {
    const { cx, cy, r0, k } = G, mk = k < 80 ? .8 : 1, R = ft => Math.max(r0 * .55, r0 + k * (lg(ft) - 2)), Rmax = R(26400), [x0, y0, x1, y1] = G.plan, out = [], top = [], taken = [], W = x1, H = y1;
    const hit = (a, b, p = 2) => Math.max(0, Math.min(a[2], b[2]) - Math.max(a[0], b[0]) + p) * Math.max(0, Math.min(a[3], b[3]) - Math.max(a[1], b[1]) + p);
    const cost = (r, soft = []) => taken.reduce((s, t) => s + hit(r, t.r) * t.w, 0) + soft.reduce((s, t) => s + hit(r, t) * .2, 0) + (Math.max(0, x0 + 6 - r[0]) + Math.max(0, r[2] - x1 + 6) + Math.max(0, y0 + 4 - r[1]) + Math.max(0, r[3] - y1 - 1)) * 200;
    const best = (c) => c.reduce((m, o) => { const v = cost(o.r) + (o.pref ?? 0); return !m || v < m.v ? { ...o, v } : m; }, null);
    const deaf = !!sc.deaf, idle = sc.parked;
    // scale
    const line = `stroke="var(--line)" stroke-width="2" fill="none"${deaf || idle ? ' stroke-dasharray="3 9"' : ''}`, lost = sc.alerts.length === 1 && sc.alerts[0].rel === 'unknown' && sc.alerts[0].ft == null && !sc.alerts[0].coarse;
    // Nothing known at all: the scale would only mislead, so it steps back and the car stands in one even field.
    if (lost) { const r = Math.min(R(5280), cx - x0 - 10, x1 - cx - 10, y1 - cy - 8); out.push(`<circle cx="${cx}" cy="${cy}" r="${n1(r)}" fill="var(--g1)" stroke="var(--ink)" stroke-width="7" stroke-dasharray="${n1(r * RAD * 9)} ${n1(r * RAD * 6)}"/>`); }
    else for (const [ft] of MARKS) { const r = R(ft); out.push(ft < 5000 ? `<circle cx="${cx}" cy="${cy}" r="${r}" ${line}/>` : `<path d="${arc(cx, cy, r, ft > 9000 ? -76 : -98, ft > 9000 ? 76 : 98)}" ${line}/>`); }
    if (!lost) out.push(`<path d="M${cx} ${cy - r0}V${cy - Rmax}" ${line}/>`);
    // fixed things that marks must keep clear of
    const px = G.px ?? G.m; taken.push({ r: [px, G.spY - G.speed - 8, px + G.speed * 1.1, y1], w: 9 }, { r: [cx - 13, cy - 24, cx + 13, cy + 24], w: 6 });
    if (sc.alerts.length) taken.push({ r: [px, y0, px + (sc.hidden && G.W === 360 ? 176 : 86), G.top + (sc.hidden && G.W !== 360 ? 62 : 40)], w: 9 }, { r: [x1 - (sc.soundOff ? 112 : 92), y0, x1, G.top + (sc.edition === 'lab' ? 44 : sc.soundOff ? 28 : 22)], w: 9 });
    if (sc.extraKey) taken.push({ r: [x1 - 96, y1 - 74, x1, y1], w: 9 });
    const lead = leader(sc), al = [...sc.alerts].sort((a, b) => (b === lead) - (a === lead));
    const pts = al.filter(a => !sectors(a)).map(a => { const lim = 1e9; let r = R(a.ft); let [x, y] = P(cx, cy, r, a.bearing); const c = Math.min(1, ...[[x - cx, x > cx ? x1 - 14 - cx : x0 + 14 - cx], [y - cy, y > cy ? y1 - 12 - cy : y0 + 18 - cy]].map(([d, m]) => d === 0 ? 1 : Math.max(0, m / d) || 1).filter(v => v < 1)); return { a, x: cx + (x - cx) * c, y: cy + (y - cy) * c, r: r * c }; });
    pts.forEach(p => { const [ax, ay] = P(cx, cy, p.r + (p.a.trend === 'closer' ? -17 : p.a.trend === 'away' ? 17 : 0) * mk, p.a.bearing); const m = 9 * mk; taken.push({ r: [Math.min(p.x, ax) - m, Math.min(p.y, ay) - m, Math.max(p.x, ax) + m, Math.max(p.y, ay) + (p.y < cy ? m - 3 : m)], w: 8, id: p.a.id }); });
    // bands: distance span x direction doubt, to scale. Near edge, far edge, and the best guess between them.
    const bandOf = a => a.minFt == null ? null : [R(a.minFt), R(a.maxFt)], under = [];
    for (const a of [...al].reverse()) { const s = sectors(a); if (!s) continue; const L = a === lead, bd = bandOf(a), col = a.muted ? 'var(--g1)' : L ? 'var(--g3)' : 'var(--g2)', edge = a.muted ? 'var(--g3)' : L ? 'var(--ink)' : 'var(--soft)';
      if (bd) { for (const [b, u] of s) { if (u === 180) out.push(`<path d="M${cx - bd[1]} ${cy}a${bd[1]} ${bd[1]} 0 1 0 ${2 * bd[1]} 0a${bd[1]} ${bd[1]} 0 1 0 ${-2 * bd[1]} 0zM${cx - bd[0]} ${cy}a${bd[0]} ${bd[0]} 0 1 0 ${2 * bd[0]} 0a${bd[0]} ${bd[0]} 0 1 0 ${-2 * bd[0]} 0z" fill="${L ? 'var(--g2)' : 'var(--g1)'}" fill-rule="evenodd" stroke="${edge}" stroke-width="2.5"/>`);
          else out.push(`<path d="${ring(cx, cy, bd[0], bd[1], b - u, b + u)}" fill="${col}"/>`, `<path d="${arc(cx, cy, bd[0], b - u, b + u)}${arc(cx, cy, bd[1], b - u, b + u)}" stroke="${edge}" stroke-width="2.5" fill="none"/>`);
          if (a.ft) out.push(u === 180 ? `<circle cx="${cx}" cy="${cy}" r="${R(a.ft)}" stroke="${edge}" stroke-width="${L ? 6 : 4}" fill="none"/>` : `<path d="${arc(cx, cy, R(a.ft), b - u, b + u)}" stroke="${edge}" stroke-width="${L ? 6 : 4}" fill="none"/>`); } }
      else if (a.rel !== 'unknown') for (const [b, u] of s) { // direction only: an even field from the car to the rim. It has two sides and no ends, because no distance is known.
        const [x, y] = P(cx, cy, r0, b - u), [X, Y] = P(cx, cy, Rmax, b - u), [x2, y2] = P(cx, cy, r0, b + u), [X2, Y2] = P(cx, cy, Rmax, b + u);
        under.push(`<path d="${ring(cx, cy, r0, Rmax, b - u, b + u)}" fill="var(--g1)"/>`); out.push(`<path d="M${n1(x)} ${n1(y)}L${n1(X)} ${n1(Y)}M${n1(x2)} ${n1(y2)}L${n1(X2)} ${n1(Y2)}" stroke="${L ? 'var(--ink)' : 'var(--g4)'}" stroke-width="${L ? 3.5 : 2.5}"/>`); } }
    // scale labels: on the arcs, right side, just outside the ahead sector; they change side only if a mark needs the place
    const lab = MARKS.slice(1).map(([ft, t], i) => { const r = R(ft), w = tw(t, 19, 500, 84), b = ft > 9000 ? Math.min(46, Math.asin((x1 - cx - w / 2 - 6) / r) / RAD || 46) : G.lb?.[i] ?? 59; return { t, w, r, b }; });
    const zones = []; // bands and rays, so that a scale label does not sit on them
    const inZone = ([X0, Y0, X1, Y1]) => [[X0, Y0], [X1, Y0], [X0, Y1], [X1, Y1], [(X0 + X1) / 2, (Y0 + Y1) / 2]].reduce((v, [x, y]) => { const r = Math.hypot(x - cx, y - cy), q = Math.atan2(x - cx, cy - y) / RAD; return v + zones.filter(z => r > z.r && r < z.R && Math.abs(((q - z.b + 540) % 360) - 180) < z.u).length * 45; }, 0);
    const labels = () => { for (const l of lab) { const c = []; for (const sg of [1, -1]) for (const db of [0, 7, -7, 14, -14, 22, 30, 40, 54, 66]) { const q = l.b + db; if (q < 24) continue; let [x, y] = P(cx, cy, l.r, q * sg); x = sg > 0 ? Math.min(x + 4, x1 - l.w - 10) : Math.max(x - 4 - l.w, x0 + 10); const off = e => Math.abs(Math.hypot(e - cx, y - cy) - l.r); if (Math.min(off(x), off(x + l.w), off(x + l.w / 2)) > 13) continue; const R = [x - 3, y - 9, x + l.w + 3, y + 9]; c.push({ x, y, r: R, pref: (sg < 0 ? 520 : 0) + Math.abs(db) * 2 + inZone(R) }); }
        if (l === lab.at(-1)) for (const q of [0, -7, 7, -14, 14]) { const x = cx - l.w / 2 + q, y = Math.max(cy - l.r, y0 + 14); c.push({ x, y, r: [x - 3, y - 9, x + l.w + 3, y + 9], pref: 300 + Math.abs(q) }); }
        const o = best(c); taken.push({ r: o.r, w: 6 }); top.push(`<rect x="${n1(o.r[0])}" y="${n1(o.r[1])}" width="${n1(l.w + 6)}" height="18" fill="#000"/><text x="${n1(o.x)}" y="${n1(o.y + 6.8)}" fill="var(--quiet)" style="${f(19, 500, 84)}">${l.t}</text>`); } };
    // flags: pictogram and number at the place itself
    const flag = (a, L, cand, sub) => { const s = split(a), size = L && !(lost && y1 - cy < 150) && !(k < 80 && a.rel === 'beside') ? G.lflag : G.flag, wd = 86, ic = Math.round(size * .98), num = s ? s.pre + s.num : a.kind === 'r8' ? a.name : a.rel === 'unknown' ? 'No direction' : 'No distance', u = s ? s.unit : '', wn = tw(num, size, 750, wd), wu = u ? tw(u, 20, 650, wd) + 4 : 0, pad = L ? 8 : 4;
      const ws = sub ? tw(sub, 19, 600, 88) : 0, w = ic + 5 + Math.max(wn + wu, ws) + pad * 2, h1 = Math.round(size * CAP) + (L ? (size < 32 ? 12 : 15) : 12), h = h1 + (sub ? 17 : 0); const o = best(cand(w, h)), [x, y] = o.r;
      const fg = L ? '#000' : a.muted || a.passed ? 'var(--quiet)' : 'var(--ink)', bg = L ? 'var(--ink)' : '#000', base = y + h1 / 2 + size * CAP / 2;
      taken.push({ r: [x, y, x + w, y + h], w: 12 });
      top.push(`<g data-alert style="color:${fg}"><rect x="${n1(x)}" y="${n1(y)}" width="${n1(w)}" height="${h}" rx="7" fill="${bg}"/><svg x="${n1(x + pad)}" y="${n1(y + (sub ? h / 2 : h1 / 2) - ic / 2)}" width="${ic}" height="${ic}" viewBox="0 0 48 48">${HK.glyph(a.kind, a.muted || a.passed ? 'outline24' : 'solid24')}</svg><text x="${n1(x + pad + ic + 5)}" y="${n1(base)}" fill="${fg}" style="${f(size, 750, wd)}">${num}</text>${u ? `<text x="${n1(x + pad + ic + 5 + wn + 4)}" y="${n1(base)}" fill="${fg}" style="${f(20, 650, wd)}">${u}</text>` : ''}${sub ? `<text x="${n1(x + pad + ic + 5)}" y="${n1(base + 19)}" fill="${fg}" style="${f(19, 600, 88)}">${sub}</text>` : ''}</g>`); return o; };
    const chev = (x, y, b, inward, col, z = 1) => `<path d="M-8 -5L0 6L8 -5Z" fill="${col}" stroke="#000" stroke-width="3" paint-order="stroke" transform="translate(${n1(x)} ${n1(y)}) rotate(${inward ? b : b + 180}) scale(${z})"/>`;
    const box = (x, y, w, h) => [x, y, x + w, y + h];
    for (const a of al) for (const [b, u] of sectors(a) ?? []) { const bd = bandOf(a), L0 = a === lead; zones.push({ b, u, r: bd ? bd[0] : r0, R: bd ? bd[1] : Rmax }); if (bd && a === lead && a.trend !== 'steady' && u < 90) { const [x, y] = P(cx, cy, a.trend === 'closer' ? Math.max(k < 80 ? 29 : 31, bd[0] - (k < 80 ? 23 : L0 ? 18 : 11)) : bd[1] + 11, b); taken.push({ r: [x - 18 * mk, y - 6 * mk, x + 18 * mk, y + 6 * mk], w: 4 }); } }
    for (const a of al) { const L = a === lead, s = sectors(a), quiet = a.muted || a.passed, col = quiet ? 'var(--quiet)' : 'var(--ink)';
      if (!s) { const p = pts.find(q => q.a === a), own = taken.find(t => t.id === a.id); own.w = 0; const g = L ? 13 : 11, vy = Math.cos(a.bearing * RAD);
        flag(a, L, (w, h) => { const c = [], pr = a.bearing < -20 && a.bearing > -120 ? 0 : a.bearing < 0 ? 0 : 0; for (const dy of [0, -7, 7, -13, 13, -20, 20]) c.push({ r: box(p.x + g, p.y - h / 2 + dy, w, h), pref: Math.abs(dy) + (a.bearing < 0 ? 12 : 0) }, { r: box(p.x - g - w, p.y - h / 2 + dy, w, h), pref: Math.abs(dy) + (a.bearing < 0 ? 0 : 24) });
          for (const dx of [12, 24, 36]) for (const dy of [0, -8, -14, 8]) c.push({ r: box(p.x + g + dx, p.y - h / 2 + dy, w, h), pref: 30 + dx + Math.abs(dy) }, { r: box(p.x - g - w - dx, p.y - h / 2 + dy, w, h), pref: 40 + dx + Math.abs(dy) });
          return c.concat([{ r: box(p.x - w / 2, p.y - g - h, w, h), pref: 60 }, { r: box(p.x - w / 2, p.y + g + 8, w, h), pref: 90 }]); }); own.w = 8;
        top.push(`<circle cx="${n1(p.x)}" cy="${n1(p.y)}" r="${(L ? 9 : 7.5) * mk}" fill="${quiet ? '#000' : col}" stroke="${quiet ? col : '#000'}" stroke-width="${quiet ? 3 : 3}" ${quiet ? '' : 'paint-order="stroke"'}/>`);
        if (a.trend !== 'steady') { const inw = a.trend === 'closer', [x, y] = P(cx, cy, p.r + (inw ? -17 : 17) * mk, a.bearing); top.push(chev(x, y, a.bearing, inw, col, mk)); } }
      else { const bd = bandOf(a), [b, u] = s[0];
        if (!bd) { const cand = lost ? (w, h) => [{ r: box(cx - w / 2, cy + (y1 - cy < 150 ? 30 : r0 + 14), w, h) }] : u === 180 ? (w, h) => { const c = []; for (let y = y1 - h - 4; y > y1 - 150; y -= 8) c.push({ r: box(x1 - w - 10, y, w, h), pref: y1 - y }); return c; } : (w, h) => { const c = []; for (let rr = .92; rr > .3; rr -= .03) for (const q of [0, -.25, .25, -.5, .5, -.8, .8]) { const [x, y] = P(cx, cy, Rmax * rr, b + u * q); c.push({ r: box(x - w / 2, y - h / 2, w, h), pref: (1 - rr) * 60 + Math.abs(q) * 40 + Math.max(0, y + h / 2 - y1 + 8) * 60 }); } return c; };
          flag(a, L, cand, u === 180 ? null : 'no distance'); continue; }
        const mid = a.ft ? R(a.ft) : (bd[0] + bd[1]) / 2;
        flag(a, L, (w, h) => { const c = []; if (s.length === 2) { for (const dy of [0, 4, 8, 14, 20]) c.push({ r: box(cx - w / 2, cy + Math.max(23, mid - 17) + dy, w, h), pref: dy }); return c; }
          const dirs = u === 180 ? [90, -90, 120, -120, 60, -60, 150, -150, 180] : [0, .2, -.2, .35, -.35, .5, -.5, .65, -.65].map(q => b + u * q), ends = u === 180 ? [] : [1, -1];
          dirs.forEach((q, i) => { for (const dr of u === 180 ? [0] : [0, -4, 4, -8, -11, -14, -16, -18, -20, -22, 12]) { const [x, y] = P(cx, cy, mid + dr, q); c.push({ r: box(Math.max(x0 + 7, Math.min(x1 - 7 - w, x - w / 2)), y - h / 2, w, h), pref: i * 30 + Math.abs(dr) }); } }); if (u < 180) c.push({ r: box(cx - w / 2, b === 180 ? cy + bd[1] + 3 : cy - bd[1] - 3 - h, w, h), pref: Math.abs(b) < 1 || b === 180 ? 40 : 900 }); for (const e of ends) for (const dy of [0, 10, -10, 22, 34]) { const [x, y] = P(cx, cy, mid, b + u * e); c.push({ r: box(Math.max(x0 + 7, Math.min(x1 - 7 - w, x > cx ? x + 5 : x - 5 - w)), y - h / 2 + dy, w, h), pref: 420 + Math.abs(dy) }); } return c; }, u === 180 ? 'any direction' : s.length === 2 && !(k < 60 && al.length > 3) ? 'either side' : null);
        if (a.trend !== 'steady' && s.length === 1 && u < 180) { const L0 = L, inw = a.trend === 'closer', rr = inw ? Math.max(k < 80 ? 29 : 31, bd[0] - (k < 80 ? 23 : L0 ? 18 : 11)) : bd[1] + 11; for (const q of L ? [-9, 9] : [0]) { const [x, y] = P(cx, cy, rr, b + q * mk * 60 / rr); top.push(chev(x, y, b, inw, col, mk)); } }
        if (L && !a.coarse && u < 180) { // the span as ONE label under the side of the band, never as two loose numbers
          const t = span(a), sg0 = b === 180 ? 1 : -1, c = []; for (const wd of [86, 78, 72]) for (const sg of [-1, 1]) for (let d = bd[0] * .56; d < bd[1] * .62; d += 4) { const w = tw(t, 20, 650, wd) + 6, e = u * RAD; if (Math.abs(b) > 1 && b !== 180) continue;
            const off = Math.max(d * Math.tan(e) + 5, 18), yt = b === 180 ? cy + d - 18 : cy - d, x = sg < 0 ? cx - off - w : cx + off; c.push({ wd, w, r: box(x, yt, w, 18), pref: (86 - wd) * 3 + (sg < 0 ? 0 : 30) + Math.abs(d - (b === 180 ? (bd[0] + bd[1]) * .29 : bd[0] * .62)) * .5 }); }
          const o = c.length && best(c); if (o && (o.v < 160 || (!rowSpan(sc, G) && o.r[0] > x0 + 2 && o.r[2] < x1 - 2))) { taken.push({ r: o.r, w: 14 }); top.push(`<g data-alert><rect x="${n1(o.r[0])}" y="${n1(o.r[1])}" width="${n1(o.w)}" height="18" fill="#000"/><text x="${n1(o.r[0] + 3)}" y="${n1(o.r[1] + 16)}" fill="var(--ink)" style="${f(20, 650, o.wd)}">${t}</text></g>`); } } } }
    if (!lost) labels();
    // your car
    const car = `<g transform="translate(${cx} ${cy})" style="color:${idle ? 'var(--g3)' : 'var(--ink)'}">${CAR}</g>`;
    const hatch = deaf ? `<circle cx="${cx}" cy="${cy}" r="${R(1000)}" fill="url(#h-${sc.id})"/>` : '';
    return `<svg class="plan" width="${G.W}" height="${G.H}" viewBox="0 0 ${G.W} ${G.H}" aria-hidden="true"><defs><clipPath id="c-${sc.id}"><rect x="${x0}" y="${y0}" width="${x1 - x0}" height="${y1 - y0}"/></clipPath><pattern id="h-${sc.id}" width="16" height="16" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect width="4" height="16" fill="var(--g2)"/></pattern></defs><g clip-path="url(#c-${sc.id})">${under.join('')}${hatch}${out.join('')}${car}</g>${top.join('')}</svg>`;
  }

  // ---------- the rows ----------
  const rowSpan = (sc, G) => sc.alerts.length < (G.W === 360 ? 3 : 4); // the leader's row has room for the span in words
  const leader = sc => sc.alerts.find(a => a.id === sc.leader) ?? sc.alerts.find(a => !a.muted && !a.passed) ?? sc.alerts[0];
  // Order of the road: far ahead on top, then nearer, then YOU, then beside and behind; direction unknown last.
  const place = a => a.rel === 'unknown' ? -100 : a.rel === 'beside' ? 0 : (a.rel === 'behind' ? -1 : 1) * (a.ft || a.maxFt ? lg(a.ft ?? Math.sqrt(a.minFt * a.maxFt)) : 9);
  const tilde = size => Math.max(20, Math.round(size * .6));
  const number = (a, size, wdth, L) => { const s = split(a); if (!s) return null; const u = Math.max(20, Math.round(size * .32)); return `${s.pre ? `<span style="${f(tilde(size), 750, 90)}position:relative;top:${n1(-size * .1)}px;margin-right:1px">~</span>` : ''}<span style="${f(size, 750, wdth)}">${s.num}</span><span style="${f(u, 650, 90)}margin-left:${Math.round(size * .07) + 2}px">${s.unit}</span>`; };
  const numW = (a, size, wdth) => { const s = split(a); return s ? (s.pre ? tw('~', tilde(size), 750, 90) + 1 : 0) + tw(s.num, size, 750, wdth) + tw(s.unit, Math.max(20, Math.round(size * .32)), 650, 90) + size * .07 + 2 : 0; };
  const bars = (n, w, h) => { const g = 3, b = (w - 7 * g) / 8; return `<svg width="${w}" height="${h}" style="display:block">${Array.from({ length: 8 }, (_, i) => { const y = h * (.3 + .7 * (i + 1) / 8); return `<rect x="${n1(i * (b + g))}" y="${n1(h - y)}" width="${n1(b)}" height="${n1(y)}" fill="${i < n ? 'currentColor' : 'var(--track)'}"/>`; }).join('')}</svg>`; };
  // number text sits by its capital height, so rows align on the digits and not on the line box
  const numAt = (html, right, mid, size) => `<div class="n" data-alert style="right:${right}px;top:${n1(mid - size * CAP / 2 - size * .5 + size * CAP / 2 - size * .0)}px;height:${size}px;line-height:${size}px;display:flex;align-items:baseline">${html}</div>`;
  const T = (html, x, y, size, st, alert = 1) => `<div class="t"${alert ? ' data-alert' : ''} style="left:${n1(x)}px;top:${n1(y)}px;height:${size}px;line-height:${size}px;${st}">${html}</div>`;

  const X = (html, side, y, size, st = '') => `<div class="x" data-alert style="${side};top:${n1(y)}px;height:${size}px;line-height:${size}px;color:var(--soft);${st}">${html}</div>`;
  function row(sc, a, L, x, y, w, h, n) {
    const plate = L && n > 1, off = a.muted || a.passed, cls = `row${plate ? ' lead' : ''}${off ? ' off' : ''}`, p = w < 350 ? 5 : 6, ww = where(a), sp = split(a); let s = '';
    if (n === 1) { // one alert owns the whole lower part; every size follows the height it gets
      const q = Math.min(1, h / 312), D = Math.round(112 * q), tx = D + 14, ts = Math.max(26, Math.round(35 * q)), t2 = Math.max(22, Math.round(29 * q)), big = Math.round(150 * q), r8 = a.kind === 'r8', nm = r8 ? `${a.name} ${a.ghz} GHz` : a.name, wide = tw(nm, ts, 700, 80) > w - tx, H = 312 * q;
      s += sign(a, D); const ls = wide ? nm.split(' ') : [nm], tot = ls.length * ts * 1.1 + t2 * 1.15; let yy = (D - tot) / 2;
      ls.forEach(t => { s += T(t, tx, yy, ts, f(ts, 700, fit(t, ts, 700, w - tx))); yy += ts * 1.1; }); s += T(ww, tx, yy + 2, t2, f(t2, 550, fit(ww, t2, 550, w - tx)));
      const foot = H - t2 - 2;
      if (sp) { let wd = 96; while (wd > 50 && numW(a, big, wd) > w) wd -= 2; s += numAt(number(a, big, wd, L), 0, (D + foot) / 2, big);
        const ex = extras(a, n).map(t => t.replace('–', ' to ')), pairs = words(a).flatMap(t => ex.map(u => [t, u])), [t, u] = ex.length ? pick(pairs, ([t, u]) => trendW(a, t2, 90, t) + exW(a, u, t2, 88) + 18 <= w) : [words(a)[0]];
        s += T(trendHtml(a, t2, 90, t), 0, foot, t2, '') + (u ? X(exHtml(a, u, t2), 'right:0', foot, t2, f(t2, 550, 88)) : ''); }
      else { const ns = Math.round(68 * q), m = (D + foot) / 2, t = a.rangeHidden ? 'Hidden below 10 mph' : 'This signal carries none'; s += T('No distance', 0, m - ns * .72, ns, f(ns, 750, fit('No distance', ns, 750, w))) + T(t, 0, m + ns * .42, t2, f(t2, 550, fit(t, t2, 550, w)) + 'color:var(--soft)') + T(trendHtml(a, t2, 90), 0, foot, t2, ''); }
      return `<div class="${cls}" style="left:${x}px;top:${n1(y + (h - H) / 2)}px;width:${w}px;height:${n1(H)}px">${s}</div>`; }
    if (h >= 130) { // two alerts: sign and words above, number below
      const D = 66, ns = L ? (h >= 146 ? 84 : 76) : 60, sz = 25, s2 = 22, tx = p + D + 10, top = 9, nm2 = a.kind === 'r8' ? `${a.name} ${a.ghz} GHz` : a.name;
      s += `<div style="position:absolute;left:${p}px;top:${top}px">${sign(a, D)}</div>` + T(nm2, tx, top + 5, sz, f(sz, 700, fit(nm2, sz, 700, w - tx - 8, 96)));
      const wd = 90, t = pick(words(a), t => tw(ww, s2, 550, wd) + 12 + trendW(a, s2, wd, t) <= w - tx - 8);
      s += T(`<span class="ln" style="gap:12px"><span style="${f(s2, 550, wd)}">${ww}</span>${trendHtml(a, s2, wd, t)}</span>`, tx, top + 38, s2, '');
      const exs = sp ? extras(a, n) : [], short = exs.length ? exW(a, exs.at(-1), s2, 86) : 0; let nwd = L ? 84 : 88; while (sp && numW(a, ns, nwd) + short + 28 + p > w && nwd > 50) nwd -= 2;
      const mid = h - 12 - ns * CAP / 2, nw = sp ? numW(a, ns, nwd) : 140, ex = pick(exs, t => exW(a, t, s2, 88) <= w - 26 - nw - p); s += sp ? numAt(number(a, ns, nwd, L), 12, mid, ns) : numAt(`<span style="${f(44, 750, 90)}">No distance</span>`, 12, h - 12 - 44 * CAP / 2, 44);
      if (ex) s += X(exHtml(a, ex, s2), `left:${p + 4}px`, h - 12 - s2 * .86, s2, f(s2, 550, fit(ex, s2, 550, w - 26 - nw - p - (a.muted ? 29 : 0), 92)));
    } else { // three to five alerts. Three arrangements, first one that fits wins: side by side, figures lifted beside the name, words stacked with the figures below the name.
      const slim = w < 350, third = (h >= 78 && n < 4) || (a.kind === 'r8' && h >= 70), D = Math.min(slim ? 46 : h >= 78 && n < 4 ? 60 : 54, Math.floor(h) - 4), sz = slim ? 19 : 20, tx = p + D + (slim ? 6 : 8), right = slim ? 8 : 10, gp = slim ? 7 : 9, W = w - tx - right;
      const r8 = a.kind === 'r8', nm = r8 ? `R8 ${a.ghz} GHz` : a.name, tword = words(a).at(-1), exs = sp || r8 ? extras(a, n) : [], bs = r8 ? (L ? 50 : 36) : 24, seat = r8 ? 82 + tw(a.name, bs, 750, 84) : tw('No distance', 24, 700, 90);
      const nw = (ns, wd) => sp ? numW(a, ns, wd) : seat, l2 = (q, z = sz) => tw(ww, z, 550, q) + gp + trendW(a, z, q, tword), Lmax = Math.min(72, Math.floor((h - 7) / CAP)), top0 = L ? Lmax : w < 320 ? (third ? 42 : 34) : third ? 48 : 36;
      // m: {lines:[{k,y,w,x}], mid(ns), max, min}. The figures get narrower first, then smaller.
      const comma = sp && sp.num.includes(','), tail = ns => comma ? ns * .15 : 0, Q = 66; // a comma hangs below the figures; Q: narrowest wording a row may use
      const solve = m => { for (let ns = sp ? m.max : bs; ns >= (sp ? m.min : bs); ns -= 2) for (let wd = sp ? (L ? 84 : 86) : 84; wd >= (L ? (m.pile ? 42 : 50) : 66); wd -= 2) { const mid = m.mid(ns), t = mid - ns * CAP / 2 - 2, b = mid + ns * CAP / 2 + 2, nx = w - right - nw(ns, wd) - 7; if (t >= 1 && b - 2 + tail(ns) <= h - 1 && m.lines.every(l => l.y + m.z * .9 <= t || l.y + 3 >= b || l.x + l.w <= nx)) return { ...m, ns, wd, mid, nx, hits: l => !(l.y + m.z * .9 <= t || l.y + 3 >= b) }; if (!sp) break; } return null; };
      const flat = (withEx, under) => { const c = withEx ? 3 : 2, step = c === 3 ? (slim ? 23 : Math.min(26, (h - 4) / 3)) : Math.min(24, Math.max(20, h / 2 - 2)), y0 = h / 2 - c * step / 2 + (step - sz) / 2, uw = under ? (r8 ? tw(under, 19, 550, 88) : exW(a, under, 19, 88)) : 0;
        return { z: sz, step, under, uw, lines: [{ k: 'n', x: tx, y: y0, w: tw(nm, sz, 700, Q) }, { k: 'l2', x: tx, y: y0 + step, w: l2(Q) }, ...(withEx ? [{ k: 'x', x: tx, y: y0 + 2 * step, w: exW(a, exs.at(-1), sz, Q) }] : [])] }; };
      const M = [], wantEx = third && exs.length > 0;
      const under = r8 ? (third ? `signal ${a.strength}/8` : 'No distance') : !third && !L && h >= 56 && exs.length ? exs.find(t => exW(a, t, 19, 88) + l2(84) + 10 <= W) : null;
      { const m = flat(wantEx, under); M.push({ ...m, max: top0, min: L ? (comma ? Math.min(62, Lmax) : Lmax) : third ? 38 : 30, mid: ns => under ? h / 2 - 12 : h / 2 - (L ? tail(ns) / 2 : 0) }); }
      const lift = () => { const m = flat(false), y2 = m.lines[1].y; return { ...m, max: Math.min(top0, L ? 42 : 36, Math.floor((y2 - 1) / CAP)), min: 24, mid: ns => y2 + 1 - ns * CAP / 2 }; };
      const pile = () => { const z = h < 70 ? 19 : sz, y0 = h < 70 ? 2 : h < 94 ? 4 : 6, pad = h < 94 ? 5 : 9, low = h >= 94 && exs.length, step = h < 70 ? 19 : Math.min(slim ? 23 : 26, (h - (low ? 24 + y0 : 4)) / 3);
        return { z, step, pile: 1, low, max: top0, min: 28, mid: ns => h - Math.max(pad, tail(ns) + 2) - ns * CAP / 2, lines: [{ k: 'n', x: tx, y: y0, w: tw(nm, z, 700, Q) }, { k: 'w', x: tx, y: y0 + step, w: tw(ww, z, 550, Q) }, { k: 't', x: tx, y: y0 + 2 * step, w: trendW(a, z, Q, tword) }, ...(low ? [{ k: 'x', x: p + 3, y: h - 24, w: exW(a, exs.at(-1), 19, 84) }] : [])] }; };
      if (h >= 56 && (L || h >= 78)) M.push(pile()); M.push(lift()); if (h >= 56 && !L && h < 78) M.push(pile());
      const m = M.reduce((r, c) => r ?? solve(c), null) ?? { ...M.at(-1), ns: 28, wd: 66, mid: h / 2, nx: w - right - nw(28, 66) - 8, hits: () => true };
      s += `<div style="position:absolute;left:${p}px;top:${m.pile && h >= 70 ? 5 : n1((h - D) / 2)}px">${sign(a, D)}</div>`;
      for (const l of m.lines) { const z = l.k === 'x' && m.pile ? 19 : m.z, room = (m.hits(l) ? m.nx : w - right) - l.x - (l.k === 'l2' && m.under ? Math.max(0, m.uw + 10 - (m.hits(l) ? w - right - m.nx : 0)) : 0), sq = g => { let q = 92; while (q > 54 && g(q) > room) q -= 2; return q; };
        if (l.k === 'n') s += T(nm, l.x, l.y, z, f(z, 700, sq(q => tw(nm, z, 700, q))));
        if (l.k === 'l2') { const q = Math.min(90, sq(q => l2(q, z))); s += T(`<span class="ln" style="gap:${gp}px"><span style="${f(z, 550, q)}">${ww}</span>${trendHtml(a, z, q, tword)}</span>`, l.x, l.y, z, ''); }
        if (l.k === 'w') s += T(ww, l.x, l.y, z, f(z, 550, sq(q => tw(ww, z, 550, q))));
        if (l.k === 't') s += T(trendHtml(a, z, sq(q => trendW(a, z, q, tword)), tword), l.x, l.y, z, '');
        if (l.k === 'x') { const t = pick(exs, t => exW(a, t, z, 88) <= room); s += X(exHtml(a, t, z), `left:${l.x}px`, l.y, z, f(z, 550, sq(q => exW(a, t, z, q)))); } }
      s += sp ? numAt(number(a, m.ns, m.wd, L), right, m.mid, m.ns) : r8 ? numAt(`<span style="${f(bs, 750, 84)}">${a.name}</span>`, right, m.mid, bs) + `<div class="n" style="right:${right + tw(a.name, bs, 750, 84) + 10}px;top:${n1(m.mid - bs * CAP / 2)}px">${bars(a.strength, 72, bs * CAP)}</div>` : numAt(`<span style="${f(24, 700, 90)}">No distance</span>`, right, m.mid, 24);
      if (m.under) s += X(r8 ? m.under : exHtml(a, m.under, 19), `right:${right}px`, h / 2 + (L && r8 ? 11 : h >= 70 ? 6 : 7), 19, f(19, 550, 88));
    }
    return `<div class="${cls}" style="left:${x}px;top:${n1(y)}px;width:${w}px;height:${n1(h)}px">${plate ? '<div class="pl"></div>' : ''}${s}</div>`;
  }
  function rows(sc, G) {
    let [x, y, w, h] = G.list; const lead = leader(sc); let html = '';
    if (sc.deaf) { const dh = 74; html += `<div class="abs" data-alert style="left:${x}px;top:${y}px;width:${w}px;height:${dh}px;border:3px solid var(--ink);border-radius:14px;color:var(--ink)"><div class="abs" style="left:12px;top:12px">${HK.icon('bluetoothoff', { size: 44 })}</div><div class="abs" style="left:68px;top:9px;white-space:nowrap;line-height:26px;${f(26, 750, 92)}">${sc.deaf.title}</div><div class="abs" style="left:68px;top:39px;white-space:nowrap;line-height:20px;${f(20, 550, 92)}">${sc.deaf.text}</div></div>`; y += dh + 12; h -= dh + 12; }
    const al = [...sc.alerts].sort((a, b) => place(b) - place(a)), n = al.length; if (!n) return html;
    const gap = G.W === 360 ? 15 : 20, ahead = al.filter(a => place(a) > 0).length, unk = al.filter(a => a.rel === 'unknown').length, you = n > 1 && unk < n, gaps = (you ? 1 : 0) + (unk && unk < n ? 1 : 0), rh = Math.min(150, (h - gaps * gap) / n);
    if (n === 1) return html + row(sc, al[0], true, x, y, w, h, sc.deaf ? 1 : 1);
    const youLine = yy => `<svg class="abs" style="left:${x}px;top:${n1(yy)}px;overflow:visible" width="${w}" height="${gap}"><path d="M4 ${gap / 2}H${w / 2 - 14}M${w / 2 + 14} ${gap / 2}H${w - 4}" stroke="var(--g3)" stroke-width="2.5"/><g transform="translate(${w / 2} ${gap / 2}) scale(${gap < 20 ? .36 : .46})">${CAR}</g></svg>`;
    al.forEach((a, i) => { if (i === ahead && you) { html += youLine(y); y += gap; } if (a.rel === 'unknown' && i && al[i - 1].rel !== 'unknown') y += gap; html += row(sc, a, a === lead, x, y, w, rh, n); y += rh; });
    if (you && ahead === n) html += youLine(y);
    return html;
  }

  // ---------- fixed seats: count, state, speed, keys ----------
  function seats(sc, G) {
    const px = G.px ?? G.m, n = sc.alerts.length; let s = '';
    const small = (t, side, y, c = 'var(--soft)') => `<div class="abs" style="${side};top:${y}px;line-height:20px;white-space:nowrap;background:var(--k);color:${c};${f(19, 550, 90)}">${t}</div>`;
    if (sc.mph != null) s += `<div class="abs" style="left:${px}px;top:${G.spY - 20 - G.speed * .9}px;line-height:${G.speed}px;${f(G.speed, 650, 92)}color:var(--soft)">${sc.mph}</div><div class="abs" style="left:${px + 2}px;top:${G.spY - 19}px;line-height:20px;color:var(--soft);${f(20, 550, 92)}">mph</div>`;
    if (n) { s += `<div class="abs" style="left:${px}px;top:${G.top}px;line-height:40px;height:38px;background:var(--k);white-space:nowrap;display:flex;align-items:baseline;gap:6px"><span style="${f(46, 750, 90)}">${n}</span><span style="${f(20, 550, 92)}">${n > 1 ? 'alerts' : 'alert'}</span></div>`;
      if (sc.hidden?.muted) s += G.W === 360 ? small(`+${sc.hidden.muted} muted`, `left:${n1(px + tw(String(n), 46, 750, 90) + tw(n > 1 ? 'alerts' : 'alert', 20, 550, 92) + 18)}px`, G.top + 17) : small(`+${sc.hidden.muted} muted`, `left:${px}px`, G.top + 42); }
    const rx = `right:${G.W - G.plan[2] + (G.W === 640 ? 5 : G.m)}px`;
    if (n) s += sc.soundOff ? `<div class="abs" style="${rx};top:${G.top - 3}px;height:28px;line-height:28px;padding:0 8px;border-radius:8px;background:var(--ink);color:var(--k);white-space:nowrap;${f(19, 700, 90)}">Sound off</div>` : small('Sound on', rx, G.top) + (sc.edition === 'lab' ? small('LAB, R8 on', rx, G.top + 23) : '');
    if (!n && !sc.parked) { const [x, y, w, h] = G.list; s += `<div class="abs" style="left:${x}px;top:${y + h / 2 - 52}px;line-height:52px;${f(52, 700, 92)}">Listening</div><div class="abs" style="left:${x + 2}px;top:${y + h / 2 + 12}px;line-height:28px;color:var(--soft);${f(26, 550, 92)}">Sound on${sc.road ? '<br>' + sc.road : ''}</div>`; }
    return s;
  }
  function keys(sc, G) {
    const K = G.keys, live = sc.alerts.length > 0, R = 26; let s = '';
    const key = (n, x, y, w, h, html, c = '', r = `${R}px`, size = 21) => `<div class="key ${c}" data-touch="${n}" role="button" aria-label="${n}" style="left:${n1(x)}px;top:${n1(y)}px;width:${n1(w)}px;height:${n1(h)}px;border-radius:${r};${f(size, 650, 92)}">${html}</div>`;
    if (sc.parked) { const [x, y, w, h] = G.list; s += `<div class="abs" style="left:${x}px;top:${G.top + 2}px;line-height:24px;${f(22, 700, 94)}">Harkway</div>`; s += `<div class="abs" style="left:${x}px;top:${y + 34}px;line-height:44px;${f(44, 700, 92)}">Not listening</div><div class="abs" style="left:${x + 2}px;top:${y + 88}px;line-height:24px;color:var(--soft);${f(20, 500, 94)}">${sc.text}</div>`;
      s += key('Start', x, y + 146, w, 96, `${HK.icon('start', { size: 34 })}Start`, 'set', '32px', 34); const cw = w / 3; ['Map', 'Logs', 'Setup'].forEach((t, i) => s += key(t, x + i * (cw + 1), K.y, cw - 2, 64, t, '', i ? i === 2 ? '8px 26px 26px 8px' : '8px' : '26px 8px 8px 26px')); return s; }
    const mt = sc.soundOff ? 'set' : '', th = live ? 'on' : 'idle';
    if (K.side) { const g = 14, u = (K.h - 2 * g - 3) / 100, a = 23 * u, b = 33 * u, c = 22 * u, d = 22 * u, small = K.w < 80; let y = K.y; const fs = small ? 19 : 21;
      s += key('Stop', K.x, y, K.w, a, 'Stop', '', `${R}px`, fs); y += a + g;
      s += key('Mute this', K.x, y, K.w, b, `<span style="display:grid;justify-items:start;gap:7px;line-height:1">${HK.icon('muteone', { size: small ? 28 : 32 })}<span>Mute<br>this</span></span>`, th, `${R}px ${R}px 8px 8px`, fs); y += b + 3;
      s += key('Mute all', K.x, y, K.w, c, sc.soundOff ? 'All off' : 'All', mt, `8px 8px ${R}px ${R}px`, fs); y += c + g; s += key('Map, Logs and Setup', K.x, y, K.w, d, HK.icon('menu', { size: 32 })); return s; }
    const sm = K.w < 350, g = sm ? 10 : 12, a = sm ? 68 : 78, m = sm ? 60 : 68, all = sm ? 58 : 66, t = K.w - a - m - all - 2 * g - 3; let x = K.x;
    s += key('Stop', x, K.y, a, K.h, 'Stop', '', `${R}px`, sm ? 20 : 22); x += a + g; s += key('Mute this', x, K.y, t, K.h, HK.icon('muteone', { size: sm ? 26 : 30 }) + 'Mute this', th, `${R}px 8px 8px ${R}px`, sm ? 20 : 22); x += t + 3; s += key('Mute all', x, K.y, all, K.h, 'All', mt, `8px ${R}px ${R}px 8px`, sm ? 20 : 22); x += all + g; s += key('Map, Logs and Setup', x, K.y, m, K.h, HK.icon('menu', { size: 32 }));
    if (sc.extraKey) s += key(sc.extraKey, G.W - G.m - 78, G.plan[3] - 66, 78, 62, '<span style="line-height:22px">Save<br>signals</span>', '', '20px', 19);
    return s;
  }

  // ---------- frames ----------
  const secs = window.SCENES.map(sc => { const e = document.createElement('section'); e.dataset.frame = sc.id; e.dataset.size = sc.size; e.dataset.label = sc.label; if (sc.parked) e.dataset.parked = ''; if (sc.night) e.className = 'night'; document.body.append(e); return [sc, e]; });
  document.body.append(probe);
  const draw = () => secs.forEach(([sc, e]) => { const [W, H] = sc.size.split('x').map(Number), G = { ...GEO[sc.size], W, H }; e.insertAdjacentHTML('afterbegin', plan(sc, G) + rows(sc, G) + seats(sc, G) + keys(sc, G)); });
  Promise.all([500, 650, 750].map(w => document.fonts.load(`${w} 20px "Roboto Flex"`))).then(draw);
})();
