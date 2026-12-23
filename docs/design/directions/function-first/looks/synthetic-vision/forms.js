/* SYNTHETIC VISION, the forms: how each part is drawn. Every form gets finished geometry and returns svg.
 * One idea: AN ALERT IS LIGHT ON THE LAND, FROM THE HORIZON TO YOUR FEET. In the picture the land is lit where the signal can be. Under it the same land comes towards you in terraces, one per alert;
 * the terrace of the leader is lit as well, and its light runs down the road from the place out there to that terrace.
 *   Under the drawing (static, land.js): sky, horizon, land, the same land lit warm and cool.
 *   In the drawing (cheap): paths, gradients, text, and those pictures through a path.
 * One light for everything: it comes from the horizon. Every terrace ends in a lip that catches it and throws a shadow on the next, lower one. Only land, dial and terraces have depth; keys, signs and tags are flat.
 * Amber stands on four things and no more: the area with its sign, the tag, the lit terrace, the light between them. */
(() => {
  const F = HUD.forms, { text, width, fit, glyph, rect, n1, rad, esc, numberW, unitSize, unitRole, tilde, doubt } = HUD.tools, TH = THEME, CAP = TH.cap, L = TH.line;
  const stroke = (d, c, w, more = '') => `<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" ${more}/>`;
  let uid = 0; const next = () => 'v' + ++uid, def = s => `<defs>${s}</defs>`;
  const stops = list => list.map(([o, c, a = 1]) => `<stop offset="${n1(o * 1000) / 1000}" stop-color="${c}" stop-opacity="${n1(a * 1000) / 1000}"/>`).join('');
  const radial = (id, cx, cy, r, list, more = '') => `<radialGradient id="${id}" gradientUnits="userSpaceOnUse" cx="${n1(cx)}" cy="${n1(cy)}" r="${n1(r)}" ${more}>${stops(list)}</radialGradient>`;
  const oval = (id, p, r, y, list) => radial(id, 0, 0, r, list, `gradientTransform="translate(${p.cx} ${p.cy}) scale(1 ${n1(y / r * 1000) / 1000})"`);      // a gradient as flat as the ring r
  const line = (id, x1, y1, x2, y2, list) => `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${n1(x1)}" x2="${n1(x2)}" y1="${n1(y1)}" y2="${n1(y2)}">${stops(list)}</linearGradient>`, down = (id, y1, y2, list) => line(id, 0, y1, 0, y2, list), across = (id, x1, x2, list) => line(id, x1, 0, x2, 0, list);
  const mix = (a, b, t) => '#' + [1, 3, 5].map(i => Math.round(parseInt(a.slice(i, i + 2), 16) * (1 - t) + parseInt(b.slice(i, i + 2), 16) * t).toString(16).padStart(2, '0')).join('');
  // text that stands on the land: a thin dark edge keeps it apart from the lines under it
  const onLand = (x, y, t, s, o, halo, w = 4, k = .7) => `<g data-kit aria-hidden="true" style="paint-order:stroke" stroke="${halo}" stroke-width="${w}" stroke-linejoin="round" stroke-opacity="${k}">${text(x, y, t, s, { ...o, c: halo })}</g>` + text(x, y, t, s, o);

  /* ---------------- the light ---------------- */
  const set = (light, night) => light === 'dead' && !night ? ['dead', 'warm', 'cool'] : night ? ['night', 'nwarm', 'ncool'] : ['dusk', 'warm', 'cool'], NAMES = ['land', 'warm', 'cool'];
  F.lights = ({ g, id, W, H, light, night }) => set(light, night).map((n, i) => { const p = LAND.picture(g, W, H, n, TH.light[n]); return `<image id="${id}-${NAMES[i]}" href="${p.url}" width="${p.W}" height="${p.H}" preserveAspectRatio="none"/>`; }).join('');
  // tells the checks what really lies behind a text on open land: the brightest colour there
  F.grounds = (root, g, W, H, light, night, calm) => {
    const p = LAND.picture(g, W, H, set(light, night)[0]), at = root.getBoundingClientRect(), k = W / (at.width || W);
    root.querySelectorAll('g > g text, g > text').forEach(t => { if (t.closest('[data-bg],[data-kit]') || !t.textContent.trim()) return; const b = t.getBoundingClientRect(), x = (b.left - at.left) * k, y = (b.top - at.top) * k, left = calm ? 1 : F.veil.left(g, x + b.width * k / 2, y + b.height * k * .3), q = p.light(x, y, b.width * k, b.height * k).high;
      t.dataset.bg = '#' + [1, 3, 5].map(i => Math.round(parseInt(q.slice(i, i + 2), 16) * left).toString(16).padStart(2, '0')).join(''); });
  };
  // the lit land in a round pool, brightest in the middle
  const pool = (id, layer, x, y, r, a, flat = 1) => { const m = next(); return def(radial(m + 'g', x, 0, r, [[0, '#fff', 1], [.35, '#fff', .72], [.7, '#fff', .2], [1, '#fff', 0]], `gradientTransform="translate(0 ${n1(y)}) scale(1 ${flat})"`) + `<mask id="${m}" maskUnits="userSpaceOnUse" x="${n1(x - r)}" y="${n1(y - r)}" width="${n1(2 * r)}" height="${n1(2 * r)}"><ellipse cx="${n1(x)}" cy="${n1(y)}" rx="${n1(r)}" ry="${n1(r * flat)}" fill="url(#${m}g)"/></mask>`) + `<g data-glow opacity="${n1(a * 7.2) / 10}" mask="url(#${m})"><use href="#${id}-${layer}"/></g>`; };
  F.pool = ({ id, g, lead, x, y }) => pool(id, lead ? 'warm' : 'cool', x, y, lead ? 66 : 40, lead ? 1 : .6, .5 + g.tilt / 2);
  // light that leaks out: one ready-made soft spot, set down several times along a line. Many small steps of a gradient, so it does not band
  const SOFT = [[0, 1], [.15, .93], [.3, .76], [.45, .53], [.6, .31], [.75, .13], [.88, .035], [1, 0]];
  const glow = (pts, r, tone, a, more = '') => { const n = next(); return def(`<radialGradient id="${n}">${stops(SOFT.map(([o, v]) => [o, tone, Math.min(1, v * a * 1.4)]))}</radialGradient>`) + `<g data-glow opacity=".714" ${more}>${pts.map(([x, y]) => `<circle cx="${n1(x)}" cy="${n1(y)}" r="${r}" fill="url(#${n})"/>`).join('')}</g>`; };
  const along = (p, r, b, q, step = 24) => { const n = Math.max(1, Math.round((q - b) * Math.PI / 180 * r / step)); return Array.from({ length: n + 1 }, (_, i) => p.P(r, b + (q - b) * i / n)); };

  /* ---------------- the picture ---------------- */
  // while something is there the evening land steps back by a third, so that only what is lit is bright. The horizon stays. at(x, y) = how much light is left, for the checks
  const DEEP = .5;
  F.veil = ({ c, g, W, H }) => { const n = next(), y = g.cy - LAND.rise(g)(g.r0 + g.k * 2.5); return def(down(n, y - 4, y + 60, [[0, c.veil, 0], [1, c.veil, c.veilA]])) + `<rect y="${n1(y - 4)}" width="${W}" height="${H}" fill="url(#${n})"/>` + (g.alone && g.keys.side ? def(across(n + 's', g.rows[0] - 60, g.rows[0] + 40, [[0, c.halo, 0], [1, c.halo, DEEP]])) + rect(g.rows[0] - 60, 0, W, H, 0, `url(#${n}s)`) : ''); };   // one alert in landscape: its words stand on the open land, so that land sleeps deeper
  F.veil.left = (g, x, y) => { const y0 = g.cy - LAND.rise(g)(g.r0 + g.k * 2.5) - 4; return (1 - .34 * Math.max(0, Math.min(1, (y - y0) / 64))) * (g.alone && g.keys.side ? 1 - DEEP * .9 * Math.max(0, Math.min(1, (x - g.rows[0] + 60) / 100)) : 1); };
  // the lines on the road. Its surface, with the light of your headlamps on it, is part of the land
  F.road = ({ c, g, p, id, y1, fade, dashTo, dead, calm, labels = [] }) => {
    const y0 = p.top - g.land.up, x = g.cx, marks = [], n = next(), ys = [y0, g.cy, y1], hw = ys.map(p.half);
    for (let y = y0 + 12, len = 3; y + len < dashTo; y += len * 2.5, len *= 1.17) marks.push(`M${n1(x - .5 - (y - y0) * .002)} ${n1(y)}h${n1(1 + (y - y0) * .004)}v${n1(len)}h${n1(-1 - (y - y0) * .004)}z`);
    const w = [1, 1.7, calm ? 3.4 : 2.4], edge = s => `M${ys.map((y, i) => `${n1(x + s * hw[i])} ${n1(y)}`).join('L')}L${[2, 1, 0].map(i => `${n1(x + s * (hw[i] - w[i]))} ${n1(ys[i])}`).join('L')}Z`, bare = s => `M${ys.map((y, i) => `${n1(x + s * hw[i])} ${n1(y)}`).join('L')}`;
    return def(down(n + 'f', y1 - fade, y1, [[0, '#fff'], [1, '#000']]) + `<mask id="${n}m" maskUnits="userSpaceOnUse" x="0" y="0" width="${g.W}" height="${g.H}"><rect width="${g.W}" height="${g.H}" fill="url(#${n}f)"/>${labels.filter(l => !l.off).map(l => rect(l.x - 1, l.y, l.w + 2, l.h, 6, '#000')).join('')}</mask>` + down(n + 'e', y0, y1, [[0, c.roadEdge, 1], [.3, c.roadEdge, .7], [1, c.roadEdge, .5]]))
      + `<g mask="url(#${n}m)"><path d="${marks.join('')}" fill="${c.dash}" fill-opacity=".7"/>${dead ? stroke(bare(1) + bare(-1), `url(#${n}e)`, L.road, 'stroke-dasharray="4 8"') : `<path d="${edge(1)}${edge(-1)}" fill="url(#${n}e)"/>`}</g>`;
  };
  // range rings: they lie on the same ground as the road, so they have its perspective: 2 dp and clear at your feet, thin and hazy towards the horizon. A ring is a filled band, cut where a label stands; a scrap shorter than 6 dp is left out. The two far ones fade away at the sides
  const bearings = (p, r, ok) => Array.from({ length: 36 }, (_, q) => q * 10).filter(b => ok(b)).map(b => `M${p.at(r, b)}L${p.at(r - (b % 30 ? 4 : 8), b)}`).join('');
  const runs = (p, r, b, q, hidden) => { const step = 100 / r, n = Math.ceil((q - b) / step), out = []; let from = null;
    for (let i = 0; i <= n; i++) { const t = b + (q - b) * i / n, off = hidden(...p.P(r, t)); if (!off && from == null) from = t; if ((off || i === n) && from != null) { if ((t - from) * Math.PI / 180 * r >= 6) out.push([from, t]); from = null; } }
    return out; };
  F.rings = ({ c, g, p, dead, calm, marks, back, labels }) => {
    const y0 = p.top, y1 = g.cy + p.Y(p.R(back)), near = y => Math.max(0, Math.min(1, (y - y0) / (y1 - y0))), K = g.keys, wall = K.side ? K.x + K.w + 2 : -99, n = next(), [lo, hi] = calm ? [.16, .5] : [.2, .62];
    const hidden = (x, y) => x < wall || x > g.W + 2 || labels.some(l => x > l.x - 2 && x < l.x + l.w + 2 && y > l.y - 1 && y < l.y + l.h + 1);
    return marks.slice(1).map((ft, i) => {
      const r = p.R(ft), Y = p.Y(r), full = ft <= back, parts = runs(p, r, full ? 0 : -105, full ? 360 : 105, hidden), id = `${n}_${i}`;
      if (dead) return stroke(parts.map(([b, q]) => p.arc(r, b, Math.min(q, b + 359.9))).join(''), c.ring, 1, 'stroke-opacity=".3" stroke-dasharray="2 8"');
      // far rings: gone 30 degrees further round
      const a = Y * Math.cos(rad(75)), top = g.cy - Y, foot = full ? g.cy + Y : g.cy + a, tone = Array.from({ length: 9 }, (_, j) => { const y = top + (foot - top) * j / 8, v = lo + (hi - lo) * near(y) ** 1.1, out = full ? 1 : Math.max(0, Math.min(1, (g.cy + a - y) / (2 * a))); return [j / 8, c.ring, v * out]; });
      const band = parts.map(([b, q]) => { const m = Math.max(2, Math.ceil((q - b) / 5)), at = e => Array.from({ length: m + 1 }, (_, j) => { const t = b + (q - b) * j / m, y = p.P(r, t)[1], w = (.7 + 1.3 * near(y)) / 2 * e; return `${n1((g.cx + (r + w) * Math.sin(rad(t))) * 10) / 10} ${n1((g.cy - (Y + w) * Math.cos(rad(t))) * 10) / 10}`; }); return `M${at(1).join('L')}L${at(-1).reverse().join('L')}Z`; }).join('');
      const gate = y => Math.asin(Math.min(1, p.half(y) / r)) * 180 / Math.PI, up = gate(g.cy - Y), low = gate(g.cy + Y);
      return def(down(id, top, foot, tone)) + `<path d="${band}" fill="url(#${id})"/>` + (ft === back ? stroke(bearings(p, r, b => !hidden(...p.P(r, b)) && Math.min(b, 360 - b) > up + 1 && Math.abs(b - 180) > low + 1), `url(#${id})`, 1.2) : '');
    }).join('');
  };
  // a label breaks its ring. 100 ft is the rim of the dial: a small notch points at it. on = the leader lies between this one and the next: only then it is bright. lit = a lit slab lies under it: a wider dark edge keeps it readable
  F.label = ({ c, x, y, w, h, t, wd, rim, lit, on }) => (rim ? `<path d="M${n1(x + w / 2)} ${n1(y - 4)}l4.5 5.5h-9z" fill="${on ? c.markOn : c.mark}"/>` : '') + (lit ? onLand(x + w / 2, y + h - 3, t, TH.type.least, { role: 'label', wd, a: 'middle', c: on ? c.markOn : c.ink, bg: c.halo }, c.halo, 7, .92) : onLand(x + w / 2, y + h - 3, t, TH.type.least, { role: 'label', wd, a: 'middle', c: on ? c.markOn : c.mark }, c.halo, 3.4));

  // where it can be: the lit land through a window from the nearest to the farthest place, brightest at the best guess
  F.slab = ({ c, id, p, g, night, marks, m: { parts, r, r2, best, open, strap }, a, lead, rest, silent }) => {
    const end = rest || silent ? c.quiet : lead ? c.slabLeadEnd : c.slabEnd, all = f => parts.map(([b, u]) => f(b - u, b + u)).join('');
    if (silent) return stroke(all((b, q) => p.arc(r, b, q) + (open ? '' : p.arc(r2, b, q))), end, 2.2, 'stroke-dasharray="2.5 6" stroke-linecap="round"');
    const hot = a.fastClosing && !rest, near = hot ? L.near : L.end, u = parts[0][1], n = next(), d = all((b, q) => p.sector(r, r2, b, q)), at = v => v / r2, dark = lead ? .4 : .5, k = best ?? (r + r2) / 2, o = (i, list) => oval(n + i, p, r2, p.Y(k) / k * r2, list);
    const fall = best ? [[at(r), c.shade, dark], [at(best) - .02, c.shade, 0], [at(best) + .02, c.shade, 0], [1, c.shade, dark + .1]] : open ? [[at(r), c.shade, .1], [1, c.shade, 1]] : [[at(r), c.shade, .28], [1, c.shade, .28]];
    const light = rest || night && !lead ? '' : parts.map(([b, u]) => glow(along(p, best ?? k, b - u + 6, b + u - 6), lead ? 58 : 36, lead ? c.glow : c.glowCool, lead ? .3 : .16)).join('');
    const lit = rest || !lead ? '' : stroke(marks.slice(1).map(ft => p.R(ft)).filter(v => v > r + 3 && v < r2 - 3).map(v => all((b, q) => p.arc(v, b + 1, q - 1))).join(''), c.bestLead, 1.2, 'stroke-opacity=".55"');      // a ring is lit only where the area itself covers it
    return def(`<clipPath id="${n}"><path d="${d}"/></clipPath>` + o('g', fall) + (best ? o('h', [[at(r), end, 0], [at(best), end, lead ? .5 : .3], [1, end, 0]]) : '')) + light + `<g ${rest ? 'opacity=".4"' : ''} clip-path="url(#${n})"><use href="#${id}-${lead ? 'warm' : 'cool'}"/>${hot ? `<path d="${d}" fill="${c.lead}" fill-opacity=".42"/>` : ''}<path d="${d}" fill="url(#${n}g)"/>${best && !rest ? `<path d="${d}" fill="url(#${n}h)"/>` : ''}</g>`
      + lit + stroke(all((b, q) => p.arc(r, b, q)), end, rest ? 1.4 : near) + (open ? '' : stroke(all((b, q) => p.arc(r2, b, q)), end, rest ? 1.4 : L.end))
      + (best ? stroke(all((b, q) => p.arc(best, b, q)), rest ? c.quiet : lead ? c.bestLead : c.best, rest ? 2.2 : lead ? L.best : L.best - 1.8) : '')
      // either side: one band of light runs round under the car and ties both halves together. One alert, not two
      + (strap ? stroke(p.arc(p.r0 + 6, 90 + u - 3, 270 - u + 3), c.halo, 7, 'stroke-opacity=".7"') + stroke(p.arc(p.r0 + 6, 90 + u - 3, 270 - u + 3), end, 3.4) : '');
  };
  // side unknown: closed broken rings, the land between them lit all round, no bearing brighter than another
  F.ring = ({ c, id, p, m: { r, r2, best, open }, lead, dim }) => {
    const n = next(), end = dim ? c.quiet : lead ? c.slabLeadEnd : c.slabEnd, ring = (r, w) => p.circle(r, `stroke="${end}" stroke-width="${w}" stroke-dasharray="11 8"`), d = p.sector(r, r2, 0, 179.99) + p.sector(r, r2, 180, 359.99);
    return def(`<clipPath id="${n}"><path d="${d}"/></clipPath>`) + (dim ? '' : `<g opacity="${lead ? .7 : .42}" clip-path="url(#${n})"><use href="#${id}-${lead ? 'warm' : 'cool'}"/></g>`) + ring(r, L.end) + (open ? '' : ring(r2, L.end)) + (best ? ring(best, L.best - 1.5) : '');
  };
  // the question mark on a closed ring: side unknown. The same disc as a sign, with no pictogram, so it never reads as an alert at that place
  F.query = ({ c, x, y, d, lead, dim, night }) => { const f = dim ? c.halo : lead ? c.slabLeadEnd : c.disc; return `<circle cx="${n1(x)}" cy="${n1(y)}" r="${n1(d / 2 + 2)}" fill="${c.halo}" fill-opacity=".75"/><circle cx="${n1(x)}" cy="${n1(y)}" r="${n1(d / 2)}" fill="${f}" ${night && !lead ? `stroke="${c.discLine}" stroke-width="1.3"` : ''}/>` + text(x, y + 22 * CAP / 2, '?', 22, { role: 'name', a: 'middle', c: dim ? c.quiet : night && !lead ? c.ink : c.discInk, bg: f }); };
  // one of a crowd: a dot on its true spot; and the sign that says how many they are
  F.dot = ({ c, x, y, d }) => `<circle cx="${n1(x)}" cy="${n1(y)}" r="${n1(d / 2 + 1.8)}" fill="${c.halo}" fill-opacity=".85"/><circle cx="${n1(x)}" cy="${n1(y)}" r="${n1(d / 2)}" fill="${c.dark ? c.ink : '#ffffff'}"/>`;
  F.many = ({ c, x, y, d, n }) => `<circle cx="${n1(x)}" cy="${n1(y)}" r="${n1(d / 2 + 2)}" fill="${c.halo}" fill-opacity=".7"/><circle cx="${n1(x)}" cy="${n1(y)}" r="${n1(d / 2)}" fill="${c.disc}" ${c.dark ? `stroke="${c.discLine}" stroke-width="1.3"` : ''}/>` + text(x, y + 21 * CAP / 2, n, 21, { role: 'number', a: 'middle', c: c.dark ? c.ink : c.discInk, bg: c.disc });
  // closing fast: three arrowheads run from the near end of the slab to you
  // closing fast: two chevrons in the free land between the sign and you, or one, as room allows. If there is none, they follow the sign like a wake
  F.rush = ({ c, g, b, near, far }) => {
    const free = near - g.r0 - 2.5, n = free >= 12 ? 2 : free >= 7 ? 1 : 0, N = n || 2, wide = 15, tall = 4.6, pitch = n === 2 ? Math.min(9, (free - 1) / 2) : 8.5, [t, v] = [Math.cos(rad(b)), Math.sin(rad(b))]; let d = '';
    for (let i = 0; i < N; i++) { const q = n ? near - (free - n * pitch) / 2 - i * pitch : far + 3 + tall + i * pitch, [x, y] = [g.cx + q * v, g.cy - q * t], w = wide * (1 - i * .16 * (n ? 1 : -1)); d += `M${n1(x - t * w)} ${n1(y - v * w)}L${n1(x - v * tall)} ${n1(y + t * tall)}L${n1(x + t * w)} ${n1(y + v * w)}`; }
    return stroke(d, c.halo, 7, 'stroke-opacity=".7"') + stroke(d, c.bestLead, 3.2, 'stroke-linejoin="round" stroke-linecap="round"');
  };
  // no distance: nothing on the land. The sky over the horizon lights up on that side; behind you the edge of the picture does
  F.frame = ({ c, g, p, m, lead, dim }) => m.sky.map(({ d, back, r, b, u }) => {
    const n = next(), tone = dim ? c.quiet : lead ? c.slabLeadEnd : c.slabEnd, pts = back ? along(p, r, b - u + 4, b + u - 4, 20) : d.slice(1).split('L').map(q => q.split(' ').map(Number)).filter((_, i) => i % 2 === 0);
    const clip = back ? '' : `<clipPath id="${n}"><path d="M0 0H${g.W}V${n1(p.hz(g.W))}L${Array.from({ length: 41 }, (_, i) => { const x = g.W * (1 - i / 40); return `${n1(x)} ${n1(p.hz(x))}`; }).join('L')}Z"/></clipPath>`;
    return clip + glow(pts, lead ? 34 : 24, lead && !dim ? c.glow : tone, dim ? .08 : lead ? .34 : .16, back ? '' : `clip-path="url(#${n})"`) + stroke(d, lead ? c.bestLead : tone, lead ? 4 : 2.6, 'stroke-linecap="round"');
  }).join('');
  const Pt = (g, r, b) => `${n1(g.cx + r * Math.sin(rad(b)))} ${n1(g.cy - r * Math.cos(rad(b)))}`, arcOf = (g, r, b, q) => `M${Pt(g, r, b)}A${n1(r)} ${n1(r)} 0 ${q - b > 180 ? 1 : 0} 1 ${Pt(g, r, q)}`;
  // no distance and no side: an even ring of light on the land round the dial, 14 dp wide, with no gap and no edge that could be read as a distance
  F.around = ({ c, p, lead, dim }) => {
    const n = next(), r = p.r0 + 34, at = v => (p.r0 + v) / r, t = dim ? c.quiet : lead ? c.slabLeadEnd : c.slabEnd, a = c.dark ? .6 : .92;
    return def(radial(n, p.cx, p.cy, r, [[at(1), t, 0], [at(4), t, a], [at(16), t, a], [at(18.5), t, a * .42], [at(25), t, a * .13], [1, t, 0]])) + `<circle data-glow opacity=".9" cx="${p.cx}" cy="${p.cy}" r="${r}" fill="url(#${n})"/>`;
  };
  // the face of a sign: flat, a little brighter towards the horizon
  const face = (x, y, r, high, low) => { const n = next(); return def(down(n, y - r, y + r, [[0, high], [1, low]])) + `<circle cx="${n1(x)}" cy="${n1(y)}" r="${n1(r)}" fill="url(#${n})"/>`; };
  F.bandPlate = ({ c, x, y, w, h, a, lead, dim }) => {
    const f = dim ? c.halo : lead ? c.slabLeadEnd : c.disc, i = dim ? c.quiet : c.dark && !lead ? c.ink : c.discInk, cx = x + w / 2, cy = y + h / 2;
    return rect(x - 2, y - 2, w + 4, h + 5, 9, c.halo, 'fill-opacity=".7"') + rect(x, y, w, h, 7, f)
      + (a.kind === 'r8' ? text(cx, cy + 22 * CAP / 2, a.name, 22, { role: 'number', a: 'middle', c: i, alert: 1, bg: f }) : glyph(a.kind, cx, cy, h * .8, i));
  };
  // an exact place: sign and wings are one body. The wings lie on its ring and are as wide as the doubt in bearing. beyond = farther than the picture reaches. A sign that stands aside leaves a small stud on the true spot
  F.wings = ({ c, p, m: { b, r, u, beyond, stem }, a, lead, rest, dim }) => {
    const v = stem ? u * .62 : u, d = p.arc(r, b - v, b + v), w = stem ? 3 : L.bar + (lead ? 1 : 0), tone = dim ? c.quiet : lead ? c.slabLeadEnd : c.discLine ?? c.disc, [x, y] = p.P(r, b); if (rest) return stroke(d, tone, 2.6, 'stroke-linecap="round"');
    return stroke(d, c.halo, w + 2 * L.gap, 'stroke-opacity=".55" stroke-linecap="round"') + stroke(d, tone, w, 'stroke-linecap="round"') + (stem ? `<circle cx="${n1(x)}" cy="${n1(y)}" r="4.2" fill="${tone}" stroke="${c.halo}" stroke-width="1.6"/>` : '') + (beyond ? stroke(p.arc(r + 10, b - u * .7, b + u * .7), tone, 2.4) : '');
  };
  F.stem = ({ c, lead, d, dim }) => { return stroke(d, c.halo, L.stem + 3.4, 'stroke-opacity=".8"') + stroke(d, dim ? c.quiet : lead ? c.slabLeadEnd : c.discLine ?? c.disc, L.stem); };
  // the pictogram in the picture. body = it grows out of its wings, without a gap. An aircraft hangs higher over its shadow
  F.disc = ({ c, x, y, d, a, lead, dim, body, night }) => {
    const r = d / 2, n = next(), at = `cx="${n1(x)}" cy="${n1(y)}"`, up = a.kind === 'aircraft' ? 7 : 3;
    if (dim) return `<circle ${at} r="${n1(r)}" fill="${c.halo}" fill-opacity=".85"/><circle ${at} r="${n1(r - 1)}" fill="none" stroke="${c.quiet}" stroke-width="1.6"/>` + glyph(a.kind, x, y, d * .72, c.quiet, 'outline');
    if (night && !lead) return `<circle ${at} r="${n1(r)}" fill="${c.disc}" stroke="${c.discLine}" stroke-width="1.3"/>` + glyph(a.kind, x, y, d * .72, c.ink);
    return def(radial(n, x + 1, y + up, r * 1.5, [[.55, '#000', .62], [1, '#000', 0]])) + `<circle cx="${n1(x + 1)}" cy="${n1(y + up)}" r="${n1(r * 1.5)}" fill="url(#${n})"/>` + (body ? '' : `<circle ${at} r="${n1(r + 2)}" fill="${c.halo}" fill-opacity=".7"/>`)
      + face(x, y, r, ...(lead ? [c.bestLead, c.slabLeadEnd] : [c.disc, c.discLow])) + glyph(a.kind, x, y, d * .72, c.discInk);
  };
  // the leader's distance in the picture: a small flat plate whose nose stands on the line of the best guess. The large number is the one on the terrace
  F.tag = ({ c, m: { x, y, w, h, q, s, wd, link } }) => {
    const base = y + h / 2 + s * CAP / 2, night = c.dark, f = night ? c.leadLow : c.slabLeadEnd, ink = night ? c.leadText : c.discInk, line_ = night ? `stroke="${c.slabLeadEnd}" stroke-width="1.4"` : '', e = link && (link[0][0] > x + w / 2 ? 1 : -1), X = e > 0 ? x + w : x, my = link && Math.max(y + 10, Math.min(y + h - 10, link[0][1]));
    const nose = link ? `<path d="M${n1(X - e)} ${n1(my - 7)}L${n1(link[0][0] + e * 1)} ${n1(link[0][1])}L${n1(X - e)} ${n1(my + 7)}Z" fill="${c.slabLeadEnd}"/>` : '';
    return rect(x - 2, y - 2, w + 4, h + 4, TH.shape.tag + 2, c.halo, 'fill-opacity=".5"') + nose + rect(x, y, w, h, TH.shape.tag, f, line_) + F.number({ q, xr: x + 8 + numberW(q, s, wd, .9), y: base, s, wd, ink, share: .9, bg: f });
  };

  /* the dial: your speed where your car is. A round window of dark glass set into the land, lit from inside: a bright rim that throws a little light on the ground, ticks, and a soft light at the foot of the glass.
   * Its rim is the 100 ft line and stays white. toward = the side the leader is on: one amber pointer stands there, on top it takes the place of the white nose */
  F.hub = ({ c, g, mph, dead, toward, both }) => {
    const v = String(mph), s = v.length > 2 ? g.speed * .84 : g.speed, least = TH.type.least, low = least * .53, gap = g.small ? 9.5 : 11, y = g.cy + (s * CAP - gap - low) / 2 + 3, t = g.cy - g.r0, n = next(), { cx, cy, r0: r } = g;
    const tick = Array.from({ length: 36 }, (_, i) => i * 10).filter(b => b > 12 && b < 348).map(b => `M${Pt(g, r - 4, b)}L${Pt(g, r - (b % 30 ? 6.5 : 9.5), b)}`).join('');
    const known = !dead && !both && toward != null, top = known && Math.abs(toward) < 40, bug = known && !top ? `<path d="M${Pt(g, r - 1.2, toward)}L${Pt(g, r - 12, toward - 10)}L${Pt(g, r - 12, toward + 10)}Z" fill="${c.lead}" stroke="${c.glass}" stroke-width="3" paint-order="stroke" stroke-linejoin="round"/>` : '';
    const rim = dead ? c.line : c.ink, nose = top || dead && toward != null && !both && Math.abs(toward) < 40 ? c.lead : rim;
    return def(radial(n, cx, cy - r * .15, r * 1.12, [[0, c.glassHigh], [.7, c.glass], [1, c.glassLow]]) + radial(n + 'o', cx, cy + 3, r + 17, [[(r - 1) / (r + 17), '#000', .75], [1, '#000', 0]]) + radial(n + 'b', cx, cy, r + 15, [[(r - 7) / (r + 15), c.rimGlow, 0], [r / (r + 15), c.rimGlow, dead ? 0 : c.rimA], [(r + 5) / (r + 15), c.rimGlow, dead ? 0 : c.rimA * .4], [1, c.rimGlow, 0]]) + down(n + 'r', cy - r, cy + r, [[0, rim, 1], [.55, rim, .82], [1, rim, .5]]) + down(n + 's', cy - r, cy - r * .1, [[0, '#fff', c.sheen], [1, '#fff', 0]]))
      + `<circle cx="${cx}" cy="${cy + 3}" r="${r + 17}" fill="url(#${n}o)"/><circle cx="${cx}" cy="${cy}" r="${r}" fill="url(#${n})"/><path d="M${cx - r + 5} ${cy - 6}A${r - 5} ${r - 5} 0 0 1 ${cx + r - 5} ${cy - 6}A${r * 1.7} ${r * 1.7} 0 0 0 ${cx - r + 5} ${cy - 6}Z" fill="url(#${n}s)"/><circle cx="${cx}" cy="${cy}" r="${r + 15}" fill="url(#${n}b)"/><circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="url(#${n}r)" stroke-width="${L.hub}" ${dead ? 'stroke-dasharray="4 7"' : ''}/>`
      + (dead ? '' : stroke(tick, c.ring, 1, 'stroke-opacity=".5"')) + `<path d="M${cx - 7.5} ${t + 11}L${cx} ${t + .5}L${cx + 7.5} ${t + 11}Z" fill="${nose}"/>` + bug
      + text(cx, y, v, s, { role: 'speed', a: 'middle', c: c.ink, bg: c.glassHigh }) + text(cx, y + gap + low, 'mph', least, { role: 'label', a: 'middle', c: c.soft, bg: c.glassHigh });
  };

  /* ---------------- the terraces: the same land comes on towards you, one step per alert. The farther an alert, the dimmer its terrace; the leader's is lit ---------------- */
  F.bed = (c, q) => q.lead ? c.lead : q.car || q.ground ? c.bedCar : q.dim ? c.bedFar : mix(c.bedFar, c.bedNear, q.near);
  const spline = pts => pts.map(([x, y], i) => { if (!i) return `${n1(x)} ${n1(y)}`; const a = pts[i - 1], z = pts[i - 2] ?? a, n = pts[i + 1] ?? [x, y]; return `C${n1(a[0] + (x - z[0]) / 6)} ${n1(a[1] + (y - z[1]) / 6)} ${n1(x - (n[0] - a[0]) / 6)} ${n1(y - (n[1] - a[1]) / 6)} ${n1(x)} ${n1(y)}`; }).join('');
  // the height of edge number i at x: a long swell of about 10 dp, never the same twice. Where words stand it bends less (bend), at the sides of the screen it is free
  const swell = (g, i, x, bend) => { const u = x / 412 * Math.PI, v = TH.shape.swell * (.72 * Math.sin(u * 1.3 + i * 2.17) + .42 * Math.sin(u * 2.7 + i * 4.1)), out = Math.max(0, Math.min(1, Math.max((26 - x) / 26, (x - g.W + 26) / 26))), lim = bend + (TH.shape.swell - bend) * out; return lim * Math.tanh(v / lim); };
  const sides = g => { const side = !!g.keys.side; return { side, x0: side ? g.rows[0] - 26 : -6, x1: g.W + 6 }; };
  /* One bed per alert, each a group with the key of its alert, so that bed and words slide together. From far to near every bed lies a step lower: the lip of the upper one catches the light and throws its shadow on the lower one.
   * Ground: hazier and darker the farther the alert. The land itself shows through at both sides of the screen, hardly at all behind the words. At night there is no ground, only the lips and the dark sheet of the leader */
  F.terraces = ({ c, g, p, uid, list, end, night }) => {
    const { side, x0, x1 } = sides(g), all = [...list, ...(side ? [] : [{ id: 'ground', y: end, h: g.H - end + 8, ground: true, bend: 3.5 }])], xs = Array.from({ length: 13 }, (_, i) => x0 + (x1 - x0) * i / 12), S = TH.shape.shadow, common = next(), k = list.length ? 1 : .8; let o = '';
    // masks and lights every bed shares
    o += def(across(common + 'e', 0, g.W, side ? [[(g.rows[0] - 30) / g.W, '#fff', 0], [(g.W - TH.shape.ghostW) / g.W, '#fff', TH.shape.ghostMid], [1, '#fff', TH.shape.ghost * .5]] : [[0, '#fff', TH.shape.ghost], [TH.shape.ghostW / g.W, '#fff', TH.shape.ghostMid], [1 - TH.shape.ghostW / g.W, '#fff', TH.shape.ghostMid], [1, '#fff', TH.shape.ghost]]) + `<mask id="${common}g" maskUnits="userSpaceOnUse" x="0" y="0" width="${g.W}" height="${g.H}"><rect width="${g.W}" height="${g.H}" fill="url(#${common}e)"/></mask>`
      + (side ? across(common + 'k', x0 - 8, x0 + 52, [[0, '#000'], [1, '#fff']]) + `<mask id="${common}v" maskUnits="userSpaceOnUse" x="0" y="-40" width="${g.W}" height="${g.H + 80}"><rect y="-40" width="${g.W}" height="${g.H + 80}" fill="url(#${common}k)"/></mask>` : ''));
    const kept = F.terraces.last = []; F.terraces.lead = null;
    all.forEach((q, i) => {
      const up = all[i - 1], down_ = (b, next) => !b?.lead ? 0 : next?.ground ? -3 : b.over ?? 0, y = q.y - (q.lead ? q.over ?? 0 : 0) + down_(up, q), h = q.y + q.h + down_(q, all[i + 1]) - y, n = next(), lead = q.lead, calm = lead || up?.lead ? .62 : 1, seed = q.car ? 7.4 : q.ground ? 3.1 : i, edge = (d = 0) => `M${spline(xs.map(x => [x, y + d + swell(g, seed, x, q.bend ?? 6) * calm]))}`, bed = F.bed(c, q);
      if (!lead) kept.push({ id: q.id, y, h, d: edge() });
      const tip = 22, pill = lead && side, shape = pill ? (() => { const e = xs.map(x => [x, y + swell(g, seed, x, q.bend ?? 6) * calm]), yb = y + h, x = x0 + 4; return `M${n1(x)} ${n1(y + h / 2)}C${n1(x)} ${n1(y + h * .16)} ${n1(x + tip * .7)} ${n1(e[1][1])} ${n1(xs[1])} ${n1(e[1][1])}L${spline(e.slice(1))}V${n1(yb)}L${n1(xs[1])} ${n1(yb)}C${n1(x + tip * .7)} ${n1(yb)} ${n1(x)} ${n1(y + h * .84)} ${n1(x)} ${n1(y + h / 2)}Z`; })() : `${edge()}V${n1(y + h + (lead ? 13 : 60))}H${x0}Z`;
      if (lead) F.terraces.lead = pill ? shape : `${edge()}V${n1(y + h - 3)}H${x0}Z`;
      const lipA = lead ? 1 : q.ground ? .3 * k : q.car ? .4 : q.dim ? .42 : .5 + .5 * q.near, fade = side ? [[0, 0], [.16, 1], [.8, 1], [1, .6]] : [[0, .6], [.24, 1], [.7, .85], [1, .5]], lipC = lead ? c.leadRim : c.lip;
      const body = lead ? (night ? [[0, c.leadTop], [.5, c.leadLow], [1, c.leadLow]] : [[0, c.leadTop], [.3, c.lead], [1, c.leadLow]]) : [[0, bed], [.5, mix(bed, c.bedDeep, .1)], [.86, mix(bed, c.bedDeep, .24)], [1, mix(bed, c.haze, .3)]];
      const wash = side && !lead ? `mask="url(#${common}v)"` : '';
      // the light of the lit terrace falls on the foot of the one above it
      if (lead) o += def(down(n + 'u', y - 24, y + 4, [[0, c.glow, 0], [.6, c.glow, c.spillA * .3], [1, c.glow, c.spillA]])) + `<rect data-glow opacity=".8" x="${x0}" y="${n1(y - 24)}" width="${x1 - x0}" height="30" fill="url(#${n}u)" ${side ? `mask="url(#${common}v)"` : ''}/>`;
      o += def(down(n, y - 4, y + h, body) + across(n + 'r', x0, x1, fade.map(([t, a]) => [t, lipC, a * lipA]))) + `<g data-move="bed/${esc(q.id)}" data-x="0" data-y="${n1(y)}" data-h="${n1(h)}"><g ${wash}><path d="${shape}" fill="${lead ? `url(#${n})` : night ? c.bg : `url(#${n})`}"/>`
        + (lead || night ? '' : `<clipPath id="${n}c"><path d="${shape}"/></clipPath><g clip-path="url(#${n}c)"><g mask="url(#${common}g)" opacity="${q.dim ? .5 : 1}" style="mix-blend-mode:screen"><use href="#${uid}-land"/></g></g>`)
        // the shadow of the terrace above: it follows the edge, deepest right under the lip
        + (!i || night || lead ? '' : `<g clip-path="url(#${n}c)">${[1, 2, 3, 4, 5, 6, 7].map(d => stroke(edge(), up.lead ? '#0a0500' : c.bedDeep, n1(2 * S * d / 7), 'stroke-opacity=".2"')).join('')}</g>`)
        + (pill ? stroke(shape.replace(/V[\d.-]+L.*$/, ''), `url(#${n}r)`, 2) : (lead ? '' : stroke(edge(-2.6), `url(#${n}r)`, 3.6, 'stroke-opacity=".16"')) + stroke(edge(), `url(#${n}r)`, lead ? 2.2 : night ? 1 : 1.7, q.first ? 'stroke-dasharray="7 6"' : ''))
        + (lead ? `<path data-run opacity="0" d="${pill ? shape.replace(/V[\d.-]+L.*$/, '') : edge(.6)}" pathLength="1" stroke-dasharray="1 1" fill="none" stroke="${night ? '#ffd890' : '#fffdf5'}" stroke-width="4.5" stroke-linecap="round"/>` : '') + '</g></g>';
      // and on the head of the one below, past the shadow
      if (up?.lead) o += def(down(n + 'd', y + 2, y + 26, [[0, c.glow, c.spillA * .5], [.5, c.glow, c.spillA * .18], [1, c.glow, 0]])) + `<path data-glow opacity=".8" d="${edge()}V${n1(y + 30)}H${x0}Z" fill="url(#${n}d)" ${side ? `mask="url(#${common}v)"` : ''}/>`;
    });
    return o;
  };
  /* the light between the place and the terrace: a soft shaft that runs down the road, a quarter as wide at the area as at the terrace. One sprite, stretched and leaned (LAND.beam). It lies on the open land;
   * over the terraces between, only their lips catch it, so no word loses contrast. under = below the picture, over = on the lips */
  F.spill = ({ c, g, p, m, seat, first }) => {
    const { side, x0 } = sides(g), k = g.small ? .85 : 1, foot = seat.y - (seat.over ?? 0), mid = m.best ?? (m.r + (m.r2 ?? m.r)) / 2, from = m.sky ? m.sky.map(q => q.mid) : m.kind === 'around' ? [p.P(p.r0 + 8, 180)] : m.kind === 'point' ? [p.P(m.r, m.b)] : m.round ? [p.P(mid, side ? 90 : 180)] : m.parts.map(([b]) => p.P(mid, b)), url = LAND.beam(c.glow), a = c.beamA / Math.sqrt(from.length);
    const shaft = ([x, y]) => side ? `matrix(0 ${n1(.5 * k * 100) / 100} ${(x0 + 6 - x) / 256} ${(seat.y + seat.h / 2 - y) / 256} ${n1(x)} ${n1(y - 40 * k)})` : `matrix(${k} 0 ${(g.cx - x) / 256} ${(foot - y) / 256} ${n1(x - 80 * k)} ${n1(y)})`;
    const under = from.map(q => `<image data-glow opacity="${n1(a * 1000) / 1000}" href="${url}" width="160" height="256" preserveAspectRatio="none" transform="${shaft(q)}"/>`).join(''); if (side || !first || first === seat) return { under, over: '' };
    const n = next(), x = from.reduce((v, q) => v + q[0], 0) / from.length, y0 = Math.min(...from.map(q => q[1])), at = y => { const t = Math.max(0, (y - y0) / (foot - y0)); return [x + (g.cx - x) * t, 80 * k * (.25 + .75 * t)]; };
    const lips = seat.edges = []; for (const q of F.terraces.last ?? []) if (q.y < foot - 6 && q.y > y0) { const [cx, w] = at(q.y); lips.push(def(radial(`${n}_${lips.length}`, cx, q.y, w, [[0, c.lead, .9], [.5, c.lead, .5], [1, c.lead, 0]])) + `<g data-move="bed/${esc(q.id)}" data-x="0" data-y="${n1(q.y)}" data-h="${n1(q.h)}"><g data-glow opacity=".8">${stroke(q.d, `url(#${n}_${lips.length})`, 2.2)}</g></g>`); }
    return { under, over: lips.join('') };
  };
  // alone: the number stands on the lit terrace, everything else on the dark land
  F.row = r => {
    const { c, bed, alone } = r, on = r.first, back = on && !alone ? c.leadLow : alone ? undefined : bed ?? undefined, ink = alone && on ? c.ink : r.ink, t = o => text(o.x, o.y, o.t, o.s, { ...o, c: ink, alert: 1, bg: back }), deck = on ? c.dark ? c.leadLow : c.leadLow : bed, nInk = on ? c.leadInk : ink;
    const item = o => o.bars != null ? F.bars({ ...o, c, ink, off: on ? c.leadTrack : c.track, bg: back }) : t(o);
    return F.sign({ c, a: r.a, ...r.sign, ink: alone && on ? c.leadText : ink, track: alone ? c.line : on ? c.leadTrack : c.track, bg: alone ? c.halo : on ? c.lead : bed ?? c.halo, dim: r.dim, lead: r.lead && !r.dim, on: on && !alone, night: c.dark }) + r.name.map(item).join('') + r.line.map(q => q.fast ? F.fast({ ...q, ink, bg: on ? c.lead : c.halo, solo: alone }) : q.k ? F.trend({ ...q, m: q.y - q.s * CAP / 2, ink }) : t(q)).join('')
      + F.number({ ...r.number, bg: alone ? deck : back, ink: alone ? nInk : ink, ghost: r.number.hollow ? c.ghost : null }) + (r.why ? text(r.why.x, r.why.y, r.why.t, r.why.s, { ...r.why, c: nInk, alert: 1, bg: deck }) : '') + (r.tag ? t(r.tag) : '') + (r.sure ? t(r.sure) : '') + (r.undo ? F.undo({ c, ...r.undo }) : '');
  };
  // how loud a band is: eight bars and the number
  F.bars = ({ c, x, y, bars, ink, off, bg }) => Array.from({ length: 8 }, (_, i) => { const h = 5 + 9.5 * i / 7; return rect(x + i * 4.6, y - h, 3.1, h, .8, i < bars ? ink : off); }).join('') + text(x + 42, y, `${bars}/8`, 19, { role: 'sure', wd: 88, c: ink, alert: 1, bg });
  F.undo = ({ c, x, y, w, h, s, base }) => rect(x, y, w, h, 9, c.keyMain) + text(x + w / 2, base, 'Undo', s, { role: 'key', a: 'middle', c: c.ink, bg: c.keyMain });
  /* the sign of a row: the same disc that stands on the land, in a small compass. The direction on its rim: pointer = known, arc = as wide as the doubt, two arcs = either side, broken ring = unknown */
  F.sign = ({ c, a, x, y, d, ink, track, bg, dim, lead, on, night }) => {
    const m = d / 2, th = Math.max(5, d * .085), r = m - th / 2 - 1, at = (b, q) => [m + q * Math.sin(rad(b)), m - q * Math.cos(rad(b))].map(n1).join(' '), arc = (b, q) => `M${at(b, r)}A${n1(r)} ${n1(r)} 0 ${q - b > 180 ? 1 : 0} 1 ${at(q, r)}`, big = d > 100, core = d * (big ? .335 : .36);
    const where = doubt(a), ring = `<circle cx="${m}" cy="${m}" r="${n1(r)}" fill="none" stroke="${track}" stroke-width="${L.ring}"/>` + stroke(Array.from({ length: big ? 36 : 12 }, (_, i) => { const b = i * (big ? 10 : 30); return `M${at(b, r)}L${at(b, r - d * (big && i % 3 ? .025 : .05))}`; }).join(''), track, L.ring); let rim;
    if (!where) { const b = a.bearing, w = big ? 13 : 20, q = r - th * .3; rim = `<path d="M${at(b - w, q)}L${at(b, m + d * (big ? .05 : .07))}L${at(b + w, q)}A${n1(r)} ${n1(r)} 0 0 0 ${at(b - w, q)}Z" fill="${ink}" stroke="${bg}" stroke-width="${big ? 5 : 3.4}" paint-order="stroke" stroke-linejoin="round"/>`; }
    else if (a.rel === 'unknown') rim = stroke(Array.from({ length: 10 }, (_, i) => arc(i * 36 - 10, i * 36 + 10)).join(''), ink, n1(th));
    else rim = where.map(([b, u]) => stroke(arc(b - u, b + u), bg, n1(th + 3)) + stroke(arc(b - u + 1, b + u - 1), ink, n1(th), a.silentS ? 'stroke-dasharray="3 4"' : '')).join('');
    const n = next(), high = lead ? (night && !big ? c.lead : c.bestLead) : night ? c.badge : c.disc, low = lead ? (on && !night ? c.badgeLead : c.slabLeadEnd) : night ? c.badge : c.discLow, gInk = lead ? c.discInk : night ? c.ink : c.discInk;
    const body = dim ? `<circle cx="${m}" cy="${m}" r="${n1(core)}" fill="none" stroke="${ink}" stroke-width="1.5"/>` + glyph(a.kind, m, m, core * 1.42, ink, 'outline') : def(down(n, m - core, m + core, [[0, high], [1, low]])) + (big ? `<circle cx="${m}" cy="${m + 3}" r="${n1(core + 4)}" fill="#000" fill-opacity=".28"/>` : '') + `<circle cx="${m}" cy="${m}" r="${n1(core)}" fill="url(#${n})"/>` + glyph(a.kind, m, m, core * 1.5, gInk);
    return `<g transform="translate(${n1(x)} ${n1(y)})">${ring}${body}${rim}</g>`;
  };
  // the distance, right-aligned at xr. ghost = gone quiet: outlined, no longer live
  F.number = ({ q, xr, y, s, wd, ink, ghost, share, bg }) => {
    if (ghost) s *= .94; const more = { role: 'number', c: ink, alert: 1, hollow: ghost, bg }, u = unitSize(s, share); let x = xr - numberW(q, s, wd, share) - (ghost ? s * .05 * q.num.length : 0), o = '';
    if (q.pre) { const z = tilde(s); o += text(x, y - s * .06, '~', z, more); x += width('~', z, 'number') + 1; }
    return o + text(x, y, q.num, s, { ...more, wd }) + (q.unit ? text(xr, y, q.unit, u, { role: unitRole(q.unit), a: 'end', c: ink, alert: 1, bg }) : '');
  };
  /* signs of movement. The bar is you. closer: a full arrow that stands on the bar. away: a hollow arrow that has left it. up = it is behind you, so the bar is on top. steady: two lines */
  F.trend = ({ k, x, m, s, up, ink }) => {
    if (k === 'circle') { const r = s * .36, cx = x + s * .45; return stroke(`M${n1(cx + r * .8)} ${n1(m - r * .6)}A${n1(r)} ${n1(r)} 0 1 0 ${n1(cx + r * .96)} ${n1(m + r * .28)}`, ink, n1(s * .12)) + `<path d="M${n1(cx + r * 1.4)} ${n1(m - r * 1.45)}v${n1(s * .42)}h${n1(-s * .42)}z" fill="${ink}"/>`; }
    if (k === 'mute') return glyph('soundoff', x + s * .5, m, s * 1.05, ink);
    if (k === 'steady') return stroke(`M${n1(x)} ${n1(m - s * .18)}h${n1(s * .82)}M${n1(x)} ${n1(m + s * .18)}h${n1(s * .82)}`, ink, n1(s * .145));
    const c = s * .37, h = s * .43, e = up ? -1 : 1, Y = v => n1(v * e), bar = `M${n1(-c)} ${Y(h - s * .06)}H${n1(c)}`;
    const body = k === 'closer' ? `<path d="M${n1(-s * .1)} ${Y(-h)}H${n1(s * .1)}V${Y(-s * .1)}H${n1(s * .31)}L0 ${Y(s * .27)}L${n1(-s * .31)} ${Y(-s * .1)}H${n1(-s * .1)}Z" fill="${ink}"/>`
      : `<path d="M${n1(-s * .1)} ${Y(s * .17)}V${Y(-s * .07)}H${n1(-s * .27)}L0 ${Y(-h + s * .02)}L${n1(s * .27)} ${Y(-s * .07)}H${n1(s * .1)}V${Y(s * .17)}Z" fill="none" stroke="${ink}" stroke-width="${n1(s * .095)}" stroke-linejoin="round"/>`;
    return `<g transform="translate(${n1(x + c)} ${n1(m)})">${stroke(bar, ink, n1(s * .13))}${body}</g>`;
  };
  // closing fast: three arrowheads that run at you, on a dark plate
  F.fast = ({ fast, x, y, s, w, wd, up, ink, bg, solo }) => {
    const m = y - s * CAP / 2, h = Math.max(s * 1.2, 24), e = up ? -1 : 1, d = [-1, 0, 1].map(i => `M${n1(x + s * .32)} ${n1(m + (i * s * .27 - s * .14) * e)}l${n1(s * .33)} ${n1(s * .25 * e)}l${n1(s * .33)} ${n1(-s * .25 * e)}`).join('');
    return rect(x, m - h / 2, w, h, 7, solo ? bg : ink) + stroke(d, solo ? '#140a00' : bg, n1(s * .13)) + text(x + s * 1.2, y, fast, s, { role: 'key', wd, c: solo ? '#140a00' : bg, alert: 1, bg: solo ? bg : ink });
  };
  // the line between ahead and behind, with the little car. A touch of its own light: pale ahead, red behind
  const CAR = '<path d="M-6-20H6a5 5 0 0 1 5 5V15a5 5 0 0 1-5 5H-6a5 5 0 0 1-5-5V-15a5 5 0 0 1 5-5zM-8-7l2 6H6l2-6q-8-4-16 0zM-6.5 11L-8 15H8L6.5 11z" fill="currentColor" fill-rule="evenodd"/>';
  F.carLine = ({ c, w, h }) => { const n = next(), m = h / 2 + 1, tw = width('You', 19, 'name'), X = w / 2 - (tw + 7) / 2, a = X - 14, b = X + 12 + tw + 9;
    return def(across(n, 0, w, [[0, c.line, 0], [.25, c.line, .8], [.75, c.line, .8], [1, c.line, 0]])) + `<rect x="0" y="${m - .5}" width="${n1(a)}" height="1" fill="url(#${n})"/><rect x="${n1(b)}" y="${m - .5}" width="${n1(w - b)}" height="1" fill="url(#${n})"/>`
      + `<g transform="translate(${n1(X)} ${m}) scale(.45)" style="color:${c.ink}">${CAR}<path d="M-9 18.5h6M3 18.5h6" stroke="${c.tail}" stroke-width="4.5"/></g>` + text(X + 12, m + 19 * CAP / 2, 'You', 19, { role: 'name', c: c.ink, bg: c.bedCar }); };
  F.more = ({ c, x, y, n, by }) => {
    const t = `${n} more`, s = 22; let X = x + width(t, s, 'name') + 18;
    return text(x, y, t, s, { role: 'name', c: c.ink, alert: 1, bg: c.bedCar }) + by.map(([k, v]) => { const o = F.count({ c, x: X, y, k, n: v, s }); X += o.w + 15; return o.svg; }).join('');
  };

  /* ---------------- head line: in the sky ---------------- */
  F.count = ({ c, x, y, k, n, s }) => {
    const m = y - s * CAP / 2, h = s * .56, half = n1(h * .58), wide = n1(h * .8), tri = (X, Y, d) => `<path d="M${n1(X)} ${n1(Y)}${d}z" fill="${c.soft}"/>`, w = h * [1.2, 1.9, 1.2, .8][k] + 5;
    const sign = [() => tri(x + h * .6, m - h * .55, `l${half} ${n1(h * 1.1)}h${n1(-h * 1.16)}`), () => tri(x, m, `l${wide} ${n1(-h * .55)}v${n1(h * 1.1)}`) + tri(x + h * 1.9, m, `l${n1(-h * .8)} ${n1(-h * .55)}v${n1(h * 1.1)}`),
      () => tri(x + h * .6, m + h * .55, `l${half} ${n1(-h * 1.1)}h${n1(-h * 1.16)}`), () => text(x, y, '?', s, { role: 'name', c: c.soft })][k]();
    return { w: w + width(String(n), s, 'name'), svg: sign + text(x + w, y, n, s, { role: 'name', c: c.ink }) };
  };
  F.flag = ({ c, x, y, w, t, s }) => rect(x, y - s * CAP - 6, w, s * CAP + 12, 7, c.keySet) + text(x + w / 2, y, t, s, { role: 'name', a: 'middle', c: c.keySetInk, bg: c.keySet });
  F.head = ({ c, x, y, w, n, by, muted, soundOff, lab, link }) => {
    let xr = x + w, X = x, o = '';
    const right = (t, flag) => { const W = width(t, 20, flag ? 'name' : 'word') + (flag ? 18 : 0); xr -= W; o += flag ? F.flag({ c, x: xr, y, w: W, t, s: 20 }) : text(xr, y, t, 20, { c: c.soft }); xr -= 12; };
    if (soundOff) right('Sound off', 1); if (lab) { right('LAB', 1); right(`R8 ${link ?? 'off'}`); } if (muted) right(`+${muted} muted`); if (!n) return o;
    const dirs = W => by.map(([k, v]) => { const d = F.count({ c, x: W, y, k, n: v, s: 22 }); W += d.w + 14; return { ...d, end: W - 14 }; }), long = by.length ? dirs(0).at(-1).end : 0, word = n > 1 ? 'alerts' : 'alert', ww = width(word, 20);
    o += text(X, y, n, 25, { role: 'name', c: c.ink }); X += width(String(n), 25, 'name') + 5;
    if (X + ww + (long ? 14 + long : 0) <= xr) { o += text(X, y, word, 20, { c: c.ink }); X += ww + 14; } else X += 8;
    return X + long <= xr + 4 ? o + dirs(X).map(d => d.svg).join('') : o;
  };
  // a source is lost: the warning stands in the sky, over the dead horizon. The key asks the phone to turn it on
  F.deaf = ({ c, g, side, x, y, w, h, title, text: t }) => { const small = w < 380, kw = small ? 74 : 82, ix = x + (side ? 22 : small ? 26 : 32), tx = ix + 22, xr = x + w - (side ? 14 : 12), room = xr - kw - 10 - tx, a = fit(title, 22, 'name', room), b = fit(t, 19, 'sure', room), top = y + (h - 22 * CAP - 6 - 19 * CAP) / 2, o = { alert: 1, bg: c.warn, c: c.ink }, n = next();
    return (side ? def(across(n, x - 30, x + 30, [[0, c.warn, 0], [1, c.warn, 1]]) + across(n + 'l', x - 30, x + 30, [[0, c.ink, 0], [1, c.ink, 1]])) : '') + rect(side ? x - 30 : x, y, side ? w + 30 : w, h, 0, side ? `url(#${n})` : c.warn) + rect(side ? x - 30 : x, y + h, side ? w + 30 : w, 2, 0, side ? `url(#${n}l)` : c.ink) + glyph('bluetoothoff', ix, y + h / 2, 30, c.ink)
      + text(tx, top + 22 * CAP, a.t, a.s, { ...o, role: 'name', wd: a.wd }) + text(tx, top + 22 * CAP + 6 + 19 * CAP, b.t, b.s, { ...o, role: 'sure', wd: b.wd })
      + `<g data-touch="Turn on Bluetooth" role="button" aria-label="Turn on Bluetooth">${rect(xr - kw, y + h / 2 - 28, kw, 56, 0, 'transparent')}${rect(xr - kw, y + 3, kw, h - 6, 14, c.keySet)}${text(xr - kw / 2, y + h / 2 + 20 * CAP / 2, 'Turn on', 20, { role: 'key', a: 'middle', c: c.keySetInk, bg: c.keySet, ...(small ? { wd: 84 } : {}) })}</g>`; };

  /* ---------------- keys: they stand on the last terrace. Mute has its own flat plate, the largest thing there; the others are plain words on the ground, all of one shape, parted by a hairline ---------------- */
  F.key = ({ c, name, plate, fill = 0, parts, x, y, w, h }) => `<g data-touch="${esc(name)}" role="button" aria-label="${esc(name)}">${rect(x, y, w, h, Math.min(TH.shape.key, w / 2, h / 2), plate ?? 'transparent')}<g ${plate ? `data-bg="${plate}"` : `data-bg="${c.strip}"`}>${fill ? rect(x + 24, y + h - 8, (w - 48) * fill, 3, 1.5, c.soft) : ''}${parts}</g></g>`;
  F.part = ({ c, side, x, y, len }) => rect(x - (side ? 0 : .5), y - (side ? .5 : 0), side ? len : 1, side ? 1 : len, 0, c.keyLine, `fill-opacity="${c.keyLineA}"`);
  // held sideways the keys stand in a quiet column of ground; the rings are gone before they reach it
  F.strip = ({ c, g, H }) => { const n = next(), x = g.keys.x + g.keys.w + 2; return def(across(n, 0, x + 26, [[0, c.strip, .94], [x / (x + 26), c.strip, .86], [1, c.strip, 0]])) + rect(0, 0, x + 26, H, 0, `url(#${n})`); };
  const lines = (cx, cy, list, s, c, role = 'key', max = 999) => {
    const step = s * 1.12, y0 = cy - ((list.length - 1) * step - s * CAP) / 2;
    return list.map((t, i) => { const f = fit(t, s, role, max); return text(cx, y0 + i * step, t, f.s, { role, wd: f.wd, a: 'middle', c }); }).join('');
  };
  // Mute with sign and name of its target. The sign is white: amber belongs to the place and its terrace. Grey = that alert is over. on = there is something to mute; muted = just done; pend = its target is about to change
  F.muteKey = ({ c, side, small, a, on, muted, gone, names, pend, ...box }) => {
    const { x, y, w, h } = box, ink = on ? c.ink : c.quiet, sign = on && !gone ? c.ink : c.quiet, word = muted ? 'Muted' : 'Mute', kind = muted ? 'soundoff' : a?.kind, cy = y + h / 2, cx = x + w / 2, plate = on ? c.keyMain : c.keyRest, NARROW = 86;
    const body = parts => F.key({ c, ...box, plate, name: `${word} ${names[0]}`, fill: pend, parts });
    const middle = (Y, t, s, role) => { const f = fit(t, s, role, w - 12); return text(cx, Y, t, f.s, { role, wd: f.wd, a: 'middle', c: ink }); };
    if (side) {
      const list = (small ? names.at(-1) : names[0]).split(/, | (?=\S+$)/).slice(0, 3), ic = a ? (small ? 28 : 36) : 0, s = small ? 21 : 24, up = ic ? ic + 10 : 0, y0 = y + (h - up - s * CAP - list.length * 20) / 2, base = y0 + up + s * CAP;
      return body((ic ? glyph(kind, cx, y0 + ic / 2, ic, sign) : '') + middle(base, word, s, 'key') + list.map((t, i) => middle(base + 20 * (i + 1), t, 19, 'word')).join(''));
    }
    // the first name that fits in letters no narrower than 86, with 14 dp of air to its right
    const tight = w < 170, ic = a ? (tight ? 28 : 38) : 0, pad = tight ? 13 : 18, tx = x + pad + (ic ? ic + (tight ? 9 : 12) : 6), room = x + w - 14 - tx, mark = ic ? glyph(kind, x + pad + ic / 2, cy, ic, sign) : '';
    const left = (Y, t, s, role) => { const f = fit(t, s, role, room); return text(tx, Y, t, f.s, { role, wd: f.wd, c: ink }); }, twin = names[0].split(', '), fits = names.find(v => width(v, 19, 'word', NARROW) <= room);
    if (twin.length > 1 && fits !== names[0]) return body(mark + left(cy - 14, word, 22, 'key') + left(cy + 6, twin[0], 19, 'word') + left(cy + 26, twin[1], 19, 'word'));
    return body(mark + left(cy - 4, word, 26, 'key') + left(cy + 19 * CAP + 8, fits ?? names.at(-1), 19, 'word'));
  };
  F.allKey = ({ c, off, rest, small, side, ...box }) => {
    const { x, y, w, h } = box, cx = x + w / 2, cy = y + h / 2, tall = h > 62;
    const parts = off ? (tall ? glyph('soundoff', cx, cy - 21, 20, c.ink) : '') + lines(cx, cy + (tall ? 8.5 : 0), ['All', 'muted'], small ? 19 : 20, c.ink, 'key', w - 6) : lines(cx, cy, ['Mute', 'all'], 20, rest ? c.quiet : c.ink);
    return F.key({ c, ...box, plate: off ? c.keyMain : null, name: off ? 'All muted, bring sound back' : 'Mute all', parts });
  };
  F.menuKey = ({ c, rest, side, small, ...box }) => {
    const { x, y, w, h } = box, d = [-8, 0, 8].map(v => `M${n1(x + w / 2 - 11.5)} ${n1(y + h / 2 + v)}h23`).join('');
    return F.key({ c, ...box, name: 'Menu', parts: stroke(d, rest ? c.quiet : c.ink, 2.6, 'stroke-linecap="round"') });
  };
  F.stopKey = ({ c, rest, side, small, ...box }) => F.key({ c, ...box, name: 'Stop', parts: lines(box.x + box.w / 2, box.y + box.h / 2, ['Stop'], 21, rest ? c.quiet : c.ink, 'key', box.w - 6) });
  F.saveKey = ({ c, side, small, ...box }) => F.key({ c, ...box, name: 'Save signals', parts: lines(box.x + box.w / 2, box.y + box.h / 2, ['Save', 'signals'], 19, c.ink, 'key', box.w - 6) });

  /* ---------------- whole screens ---------------- */
  F.calm = ({ c, sc, g }) => {
    const [x, y, , h] = g.rows, side = !!g.keys.side, s = side ? (g.small ? 48 : 60) : g.small ? 38 : 47, cx = side ? x + 6 : g.cx, a = side ? 'start' : 'middle', base = side ? g.cy : y + h * .66;
    return text(cx, base, 'Listening', s, { role: 'speed', a, c: c.ink }) + [sc.soundOff ? 'Sound off' : 'Sound on', ...(sc.road ? [sc.road] : [])].map((t, i) => text(cx + (side ? 2 : 0), base + 36 + i * 30, t, 23, { a, c: c.soft })).join('');
  };
  // at rest and not listening: the evening light is out. Start is the dial itself, larger and still dark, with its rim lit. The other screens stand on the last terrace, where the keys stand while driving
  F.parked = ({ c, sc, g }) => {
    const { cx, cy, small } = g, side = !!g.keys.side, [x, Y, w, H] = g.rows, r = small ? 60 : 75, button = `role="button" aria-label=`, s = small ? 28 : 40, n = next(), K = g.keys;
    const tick = Array.from({ length: 72 }, (_, i) => `M${Pt(g, r - 6, i * 5)}L${Pt(g, r - (i % 6 ? 9 : 13), i * 5)}`).join('');
    const start = def(radial(n, cx, cy - r * .15, r * 1.12, [[0, c.glassHigh], [.7, c.glass], [1, c.glassLow]]) + radial(n + 'o', cx, cy + 4, r + 30, [[(r - 1) / (r + 30), '#000', .8], [1, '#000', 0]]) + radial(n + 'b', cx, cy, r + 26, [[(r - 9) / (r + 26), c.rimGlow, 0], [r / (r + 26), c.rimGlow, .5], [(r + 8) / (r + 26), c.rimGlow, .16], [1, c.rimGlow, 0]]))
      + `<circle cx="${cx}" cy="${cy + 4}" r="${r + 30}" fill="url(#${n}o)"/><circle cx="${cx}" cy="${cy}" r="${r}" fill="url(#${n})"/><circle cx="${cx}" cy="${cy}" r="${r + 26}" fill="url(#${n}b)"/>${stroke(tick, c.ring, 1, 'stroke-opacity=".45"')}<circle cx="${cx}" cy="${cy}" r="${r}" fill="none" stroke="${c.ink}" stroke-width="3.4"/>`
      + `<path data-start opacity="0" d="${arcOf(g, r, 0, 359.9)}" pathLength="1" stroke-dasharray=".22 1" fill="none" stroke="#ffffff" stroke-width="8" stroke-linecap="round"/>` + text(cx, cy + 34 * CAP / 2, 'Start', small ? 30 : 34, { role: 'key', a: 'middle', c: c.ink, bg: c.glassHigh });
    // where the driving screen says "Listening", here stands that it does not
    const at = side ? { x: x + 6, a: 'start', y: cy } : { x: cx, a: 'middle', y: Y + H * .47 }, sub = fit(sc.text ?? '', 21, 'word', w - 16);
    const foot = side ? { x: x - 6, y: Y + H - 84, w: w + 6, h: 80 } : { x: K.x, y: K.y - 4, w: K.w, h: 82 }, items = [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']], cw = foot.w / 3;
    const item = ([t, icon], i) => { const X = foot.x + i * cw, tw = width(t, 21, 'key'), X0 = X + (cw - 26 - 10 - tw) / 2, m = foot.y + foot.h / 2; return (i ? F.part({ c, x: X, y: m - 18, len: 36 }) : '') + `<g data-touch="${t}" ${button}"${t}">${rect(X, foot.y, cw, foot.h, 0, 'transparent')}${glyph(icon, X0 + 13, m, 26, c.soft)}${text(X0 + 36, m + 21 * CAP / 2, t, 21, { role: 'key', c: c.ink, bg: c.strip })}</g>`; };
    return `<g data-touch="Start listening" ${button}"Start listening">${start}</g>` + text(at.x, at.y, 'Not listening', s, { role: 'speed', a: at.a, c: c.ink }) + text(at.x, at.y + (small ? 28 : 36), sub.t, sub.s, { wd: sub.wd, a: at.a, c: c.soft }) + items.map(item).join('');
  };
})();
