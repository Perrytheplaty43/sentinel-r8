/* Flight Deck figures: digits 0 to 9 and "." on ONE construction, drawn, not a font.
 * Cap height is always 100 units. The rule: two circles stand on each other, r = 0.9 R, both touching cap line and
 * base line, so R = (100 - s) / 3.8 and the outer width is 2R + s (s = stroke). Everything else is a straight tangent
 * to those circles. 6 and 9 are one circle and one straight stem, so they stay wide open and never look like 8.
 *   FIG.num('410', { cap: 82, s: 19, gap: 9 }) -> { w, svg }   svg uses currentColor, origin = left end of the base line... top left is (0,0)
 * For Compose: FIG.path(digit, s) returns plain path data for a stroke of width s, clipped to 0..100 in height. */
window.FIG = (() => {
  const f = n => (Math.round(n * 100) / 100).toString();
  const geo = s => { const R = (100 - s) / 3.8, r = R * .9; return { s, R, r, w: 2 * R + s, x0: s / 2, x1: 2 * R + s / 2, cx: R + s / 2, y0: s / 2, y1: 100 - s / 2, cu: s / 2 + r, cl: 100 - s / 2 - R }; };
  const on = (cx, cy, R, deg) => [cx + R * Math.cos(deg * Math.PI / 180), cy + R * Math.sin(deg * Math.PI / 180)]; // 0 = right, 90 = down
  // point where a line from P touches circle (cx, cy, R); side = +1 or -1
  const tan = (P, cx, cy, R, side) => { const dx = P[0] - cx, dy = P[1] - cy, d = Math.hypot(dx, dy), a = Math.atan2(dy, dx), b = Math.acos(R / d) * side; return [cx + R * Math.cos(a + b), cy + R * Math.sin(a + b)]; };
  const P = p => p.map(f).join(' ');
  const path = (d, s) => {
    const g = geo(s), { R, r, w, x0, x1, cx, y0, y1, cu, cl } = g, A = (rr, large, sweep, p) => `A${f(rr)} ${f(rr)} 0 ${large} ${sweep} ${P(p)}`;
    switch (d) {
      case '0': return `M${P([x0, y0 + R])}${A(R, 0, 1, [x1, y0 + R])}V${f(y1 - R)}${A(R, 0, 1, [x0, y1 - R])}Z`;
      case '1': { const sx = w * .6; return `M${P([w * .1, 31])}L${P([sx, y0 - s * .1])}V101`; }
      case '2': { const c = [cx, y0 + R], T = [x0 + s * .12, y1], q = tan(T, ...c, R, -1); return `M${P(on(...c, R, 188))}${A(R, 1, 1, q)}L${P(T)}H${f(w)}`; }
      case '3': { const m = [cx - s * .12, y0 + 2 * r]; return `M${P(on(cx, cu, r, 197))}${A(r, 1, 1, [cx, m[1]])}H${f(cx - R * .34)}M${P([cx, m[1]])}${A(R, 1, 1, on(cx, cl, R, 166))}`; }
      case '4': { const sx = w * .72, by = 72; return `M${P([w * .6, -2])}L${P([x0 * .82, by])}H${f(w + s * .06)}M${P([sx, 42])}V101`; }
      case '5': { const c = [cx, cl], q = on(...c, R, 212); return `M${P([w - s * .28, y0])}H${f(q[0] + s * .18)}L${P([q[0] - s * .02, q[1] + s * .3])}M${P(q)}${A(R, 1, 1, on(...c, R, 160))}`; }
      case '6': { const c = [cx, cl], T = [cx + R * .5, -3], q = tan(T, ...c, R, -1); return `M${P(T)}L${P(q)}${A(R, 1, 0, on(...c, R, 0))}${A(R, 0, 0, q)}`; }
      case '7': return `M0 ${f(y0)}H${f(x1 - s * .02)}L${P([w * .33, 102])}`;
      case '8': return `M${P([cx - r, cu])}${A(r, 1, 1, [cx + r, cu])}${A(r, 1, 1, [cx - r, cu])}ZM${P([cx - R, cl])}${A(R, 1, 1, [cx + R, cl])}${A(R, 1, 1, [cx - R, cl])}Z`;
      case '9': return null; // 6 turned half round
      case '.': case '–': return '';
    }
  };
  let uid = 0;
  const glyph = (d, s) => { const g = geo(s);
    if (d === '.') return { w: s * 1.04, svg: `<rect x="0" y="${f(100 - s * 1.04)}" width="${f(s * 1.04)}" height="${f(s * 1.04)}" fill="currentColor"/>` };
    if (d === '–') return { w: g.w * .62, svg: `<rect x="0" y="${f(50 - s * .42)}" width="${f(g.w * .62)}" height="${f(s * .84)}" fill="currentColor"/>` };
    const p = path(d === '9' ? '6' : d, s), t = d === '9' ? ` transform="rotate(180 ${f(g.w / 2)} 50)"` : '';
    return { w: g.w, svg: `<path d="${p}"${t} fill="none" stroke="currentColor" stroke-width="${f(s)}" stroke-linejoin="miter" stroke-miterlimit="6"/>` }; };
  const num = (str, { cap = 82, s = 19, gap = 9, tab = true } = {}) => { let x = 0, out = ''; const k = cap / 100, id = 'fg' + ++uid;
    for (const c of str) { const g = glyph(c, s), one = c === '1' && !tab; out += `<g transform="translate(${f(x - (one ? g.w * .1 : 0))} 0)">${g.svg}</g>`; x += (one ? g.w * .74 : g.w) + gap; }
    const W = x - gap; return { w: W * k, h: cap, svg: `<clipPath id="${id}"><rect x="-4" y="0" width="${f(W + 8)}" height="100"/></clipPath><g transform="scale(${f(k * 1000) / 1000})"><g clip-path="url(#${id})">${out}</g></g>` }; };
  return { geo, path, glyph, num };
})();
