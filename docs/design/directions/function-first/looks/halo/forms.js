/* HALO, the forms: how each part is drawn. Every form is one function that gets finished geometry from hud.js and returns svg.
 *
 * Two sources of light and nothing else: the lamp under the car (white) and the alert that acts on you now (amber, hot orange when it closes fast).
 * One material: dark smoked glass, lit from within. The block on the disc and the leader's band are the same glass with the same light: brightest where the thing most likely is, a fine edge, no gloss, no thickness.
 *   crystal.js paints the disc once: ground, steps, road, the ring of light around the speed, the edge that is the horizon. That bitmap stands still.
 *   F.light    what the leader does to it: a pool of its light on the ground, and the steps next to it take its colour
 *   F.slab     the piece of the disc where it can be: brightest at the best guess
 *   F.terrace  the rows are the next steps of the same disc behind the car: a lit edge, and light that spills over it. F.plate is the leader's step: light enters it from above, where the car is
 *   Only 'closing fast' fills block and band with light. So a full orange surface means one thing.
 *
 * What every form gets:  c tones  g seats of this screen  p geometry of the disc  id for gradients  a the alert  lead  dim (muted, passed, quiet)  rest (muted, passed)  silent  hot (closes fast)  hollow (known from memory)
 *                        p: P(r, bearing) -> [x, y], Q(across, ahead) -> [x, y], arc(r, b, q), sector(r, r2, b, q) -> path, circle(r, attributes), R(ft) -> r, k(r, b) dp per unit */
(() => {
  const F = HUD.forms, { text, width, fit, glyph, rect, n1, rad, esc, numberW, unitSize, waveSize, doubt } = HUD.tools, TH = THEME, CAP = TH.cap, LEAST = TH.type.least, MARKS = [100, 300, 1000, 2640, 10560, 31680];
  const stroke = (d, c, w, more = '') => `<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" ${more}/>`, fill = (d, c, more = '') => `<path d="${d}" fill="${c}" ${more}/>`, ROUND = 'stroke-linecap="round" stroke-linejoin="round"';
  const stops = list => list.map(([o, col, op]) => `<stop offset="${Math.round(o * 1e4) / 1e4}" stop-color="${col}"${op == null ? '' : ` stop-opacity="${Math.round(op * 1e3) / 1e3}"`}/>`).join('');
  const down = (id, list) => `<linearGradient id="${id}" x1="0" x2="0" y1="0" y2="1">${stops(list)}</linearGradient>`, across = (id, x1, x2, list) => `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${n1(x1)}" x2="${n1(x2)}" y1="0" y2="0">${stops(list)}</linearGradient>`;
  const light = (c, hot) => hot ? c.fast : c.amber, edgeOf = (c, hot) => hot ? c.fastEdge : c.edge, hotOf = (c, hot) => hot ? c.fastHot : c.hot;
  const ease = v => { v = Math.max(0, Math.min(1, v)); return v * v * (3 - 2 * v); };
  // a bar with its own radius at every corner: tl tr br bl
  const bar = (x, y, w, h, [a, b, d, e]) => `M${n1(x + a)} ${n1(y)}H${n1(x + w - b)}A${b} ${b} 0 0 1 ${n1(x + w)} ${n1(y + b)}V${n1(y + h - d)}A${d} ${d} 0 0 1 ${n1(x + w - d)} ${n1(y + h)}H${n1(x + e)}A${e} ${e} 0 0 1 ${n1(x)} ${n1(y + h - e)}V${n1(y + a)}A${a} ${a} 0 0 1 ${n1(x + a)} ${n1(y)}Z`;

  /* ---------------- light that is shared by a whole frame ---------------- */
  // sideways the rows fade in from the left over 22 dp: no seam, the disc goes under them
  const START = g => g.keys.side ? g.rows[0] - (g.small ? 9 : 10) : 0, FADE = g => g.small ? 12 : 22;
  F.defs = ({ c, g, id }) => {
    const lens = (k, a, b) => `<radialGradient id="${k}-${id}" cx=".5" cy=".36" r=".68">${stops([[.25, a], [1, b]])}</radialGradient>`, side = g.keys.side, x = side ? .72 : g.cx / g.W, a = START(g), wide = (k, list) => across(`${k}-${id}`, a, g.W, list), f = side ? FADE(g) / (g.W - a) : 0, in_ = (k, tone, op = 1) => wide(k, side ? [[0, tone, 0], [f, tone, op], [1, tone, op]] : [[0, tone, op], [1, tone, op]]);
    return `<defs>${side ? wide('ed', [[0, c.cut, 0], [f * 1.6, c.cut, .30], [.5, c.cut, .85], [1, c.cut, .10]]) : wide('ed', [[0, c.cut, .06], [x - .22, c.cut, .42], [x, c.cut, 1], [x + .22, c.cut, .42], [1, c.cut, .06]])}${in_('gs', c.glass)}${in_('ge', c.ember)}${in_('gf', c.fast)}
      <radialGradient id="sf-${id}" cx="${n1(x * 10) / 10}" cy="0" r=".62">${stops([[0, c.step, c.dark ? .16 : .19], [.45, c.step, c.dark ? .07 : .08], [1, c.step, side ? 0 : c.dark ? .02 : .03]])}</radialGradient>${down(`sh-${id}`, [[0, c.bg, 0], [1, c.bg, .8]])}
      ${lens('di', c.disc[0], c.disc[1])}${lens('dl', c.hot, c.edge)}${lens('dh', c.fastHot, c.fastEdge)}</defs>`; };
  // sideways: under the rows the disc fades into the dark
  F.panel = ({ c, g, id }) => { const a = START(g), f = FADE(g); return `<defs>${across(`pn-${id}`, a - f * .3, a + f, [[0, c.bg, 0], [1, c.bg, 1]])}${across(`pm-${id}`, a, a + f * 1.8, [[0, '#fff', 0], [1, '#fff', 1]])}<mask id="pk-${id}" maskUnits="userSpaceOnUse" x="0" y="0" width="${g.W}" height="${g.H}">${rect(0, 0, g.W, g.H, 0, `url(#pm-${id})`)}</mask></defs>` + rect(a - f * .3, 0, g.W - a + f, g.H, 0, `url(#pn-${id})`); };

  /* ---------------- the picture ---------------- */
  // lane marks of the road, for the static layer: [from, to, width]. None where the car and the labels under it stand
  F.dashes = ({ p, from, to }) => { const list = []; for (let y = p.top + 7, len = 3; y + len < to; y += len * 2.3, len *= 1.2) if (y + len < p.hub[0] - 4 || y > from) list.push([y, Math.min(y + len, to), 1.2 + (y - p.top) * .0062]); return list; };
  // a round gradient that lies on the disc as its rings do: list = [r, colour, opacity], exact on the bearing b
  const onDisc = (id, p, b, list) => {
    const last = list.at(-1)[0], m = (list[0][0] + last) / 2, a = p.P(m, 0)[1], z = p.P(m, 180)[1], yc = (a + z) / 2, q = (z - a) / 2 / (m / Math.sqrt(1 - (m / p.D) ** 2)), rho = r => { const [x, y] = p.P(r, b); return Math.hypot(x - p.cx, (y - yc) / q); }, N = rho(last);
    return `<radialGradient id="${id}" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="${n1(N)}" gradientTransform="translate(${n1(p.cx)} ${n1(yc)}) scale(1 ${Math.round(q * 1e3) / 1e3})">${stops(list.map(([r, col, op]) => [rho(r) / N, col, op]))}</radialGradient>`;
  };
  // the bright edge of a step, from bearing b to e
  const ridge = (g, p, n, r, b, e) => { let d = ''; for (let t = b; ; t = Math.min(e, t + 2)) { const w = ((t + 540) % 360) - 180, [x, y] = p.P(r + CRYSTAL.crest(n, w, g.small) / p.k(r, t), t); d += `${d ? 'L' : 'M'}${n1(x)} ${n1(y)}`; if (t >= e) return d; } };
  // the light of the leader on what lies next to it: a pool on the ground, and the steps around it take its colour
  F.light = ({ c, g, p, id, a, m, hot, labels }) => {
    const L = light(c, hot), E = edgeOf(c, hot), sun = hot ? c.fastSun : c.sun, parts = m.parts ?? (m.b != null ? [[m.b, m.u]] : doubt(a) ?? [[a.bearing ?? 0, 10]]), T = p.t; let o = '', defs = '';
    parts.forEach(([b, u], i) => {
      const whole = u >= 180, frame = m.kind === 'frame', r = whole ? 0 : m.kind === 'area' ? (m.r + m.r2) / 2 : m.r ?? p.R(20000), [x, y] = p.P(r, b), k = `lt-${id}${i}`;
      const S = whole ? (m.r2 ?? p.r0 + 40) + 46 : m.kind === 'area' ? Math.max(96, Math.min(176, r * Math.sin(rad(Math.min(90, u))) + 56)) : m.kind === 'point' ? 92 : 150, f = c.dark ? .62 : frame ? .6 : .9, spot = (q, list) => `<radialGradient id="${q}" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="${n1(S)}" gradientTransform="translate(${n1(x)} ${n1(y)}) scale(1 ${T})">${stops(list)}</radialGradient>`;
      defs += spot(k, whole ? [[p.r0 / S, sun, 0], [p.r0 / S + .001, sun, .30 * f], [.6, sun, .11 * f], [1, sun, 0]] : [[0, sun, .46 * f], [.4, sun, .21 * f], [.72, sun, .06 * f], [1, sun, 0]]) + spot(k + 'e', [[0, E, 1], [.55, L, .8], [1, L, 0]]);
      // the steps near it, drawn once more with its light as paint. Ahead a step shows its face, so it is a band there
      const w = whole ? 180 : Math.min(180, u + S / Math.max(r, 40) * 44), clear = (q, t) => { const [X, Y] = p.P(q, t); return !labels.some(l => l.cut && Math.abs(p.R(l.ft) - q) < 1 && t > l.cut[0] && t < l.cut[1] || X > l.x - 4 && X < l.x + l.w + 4 && Y > l.y - 2 && Y < l.y + l.h + 2); }; let face = '', edge = '';
      if (!frame) MARKS.forEach((ft, n) => { const q = p.R(ft), max = [180, 180, 180, 78, 62, 54][n]; let from = null; for (let t = b - w; t <= b + w + .01; t += 3) { const at_ = ((t + 540) % 360) - 180, ok = Math.abs(at_) <= max && clear(q, t); if (ok && from == null) from = t; if (from != null && (!ok || t + 3 > b + w)) { if (t > from + 3) { const d = p.arc(q, from, t); edge += n && n < 5 ? ridge(g, p, n, q, from, t) : d; if (n && n < 5 && Math.abs(b) < 80) face += p.arc(q, Math.max(from, -72), Math.min(t, 72)); } from = null; } } });
      const road = frame ? '' : [[p.top, p.hub[0] + 4], [p.hub[1] - 4, g.view[3]]].flatMap(([Y, Z]) => [-1, 1].map(e => `M${n1(g.cx + e * p.half(Y))} ${n1(Y)}L${n1(g.cx + e * p.half(Z))} ${n1(Z)}`)).join('');
      o += `<g data-wake="light" style="transform-origin:${n1(x)}px ${n1(y)}px"><ellipse cx="${n1(x)}" cy="${n1(y)}" rx="${n1(S)}" ry="${n1(S * T)}" fill="url(#${k})"/></g>` + (face ? stroke(face, `url(#${k}e)`, 4, 'stroke-opacity=".26"') : '') + (edge + road ? stroke(edge + road, `url(#${k}e)`, 1.1, 'stroke-opacity=".8"') : '');
    });
    return `<defs>${defs}</defs>${o}`;
  };
  // a label of the scale: right-aligned in its column, a hairline to a dot on its own ring
  F.label = ({ c, x, y, w, h, t, ft, wd, line, dot, low, dead }) => stroke(`M${line.map(v => v.map(n1).join(' ')).join('L')}`, dead ? c.line : c.gate, 1) + `<circle cx="${n1(dot[0])}" cy="${n1(dot[1])}" r="${low ? 1.5 : 1.7}" fill="${dead ? c.gate : c.mark}"/>`
    + text(x + w / 2, y + h - 3, t, LEAST, { role: 'label', wd, a: 'middle', c: ft === 100 ? c.ink : c.mark, bg: c.bg });   // 100 ft lies in the light of the lamp: brighter, so it reads as the others do

  // an arc that stops before the labels of the scale
  const clear = (p, r, b, q, labels) => { let d = '', from = null; for (let t = b; ; t = Math.min(q, t + 1.5)) { const [x, y] = p.P(r, t), ok = !labels.some(l => x > l.x - 3 && x < l.x + l.w + 3 && y > l.y - 1 && y < l.y + l.h + 1); if (ok) from ??= t; if (from != null && (!ok || t >= q)) { const to = ok ? t : t - 1.5; if (to > from) d += p.arc(r, from, to); from = null; } if (t >= q) return d; } };
  // the light in the glass at radius q, one ramp: full at the best guess, 35 % at both ends. No best guess: the other way round, brighter towards both ends, because only they are known
  const glow = ({ r, r2, best, open }, top) => Array.from({ length: 17 }, (_, i) => r + (r2 - r) * i / 16).map(q => [q, top * (best ? .35 + .65 * ease(1 - Math.abs(q - best) / (q < best ? best - r : r2 - best)) ** 1.25 : .50 + .34 * Math.abs(2 * (q - r) / (r2 - r) - 1) ** 2.4) * (open ? 1 - .92 * (q - r) / (r2 - r) : 1)]);
  // where it can be. parts = [[bearing, half width]] (two: either side, held by a strap), r r2 = near and far end, best = line, open = no far end known
  F.slab = ({ c, g, id, p, m, a, lead, rest, silent, hot, labels }) => {
    const { parts, r, r2, best, open, strap } = m, L = lead ? light(c, hot) : c.slab, edge = rest || silent ? c.quiet : lead ? edgeOf(c, hot) : c.slabEnd, core = rest ? c.quiet : lead ? hotOf(c, hot) : c.disc[0], along = (q, b, e) => rest ? clear(p, q, b, e, labels) : p.arc(q, b, e), all = f => parts.map(([b, u]) => f(b - u, b + u, b)).join(''), key = `sl-${id}-${a.id}`, u = parts[0][1], full = hot && !c.dark;
    if (silent) return stroke(all((b, q) => clear(p, r, b, q, labels) + (open ? '' : clear(p, r2, b, q, labels))), edge, 2, 'stroke-dasharray="2 7" stroke-linecap="round"');
    const H = TH.shape.block, body = all((b, q) => p.sector(r, r2, b, q)), outline = open ? all((b, q) => `M${p.at(r2, b)}L${p.at(r, b)}`) + all((b, q) => p.arc(r, b, q) + `L${p.at(r2, q)}`) : rest ? all((b, q) => clear(p, r, b, q, labels) + clear(p, r2, b, q, labels) + [b, q].map(e => `M${p.at(r, e)}L${p.at(r2, e)}`).join('')) : body, cuts = MARKS.map(p.R).filter(v => v > r + 3 && v < r2 - 3), top = full ? 0 : lead ? c.dark ? .92 : .96 : rest ? .18 : best ? .50 : .46;
    const paint = parts.map(([b], i) => onDisc(key + i, p, b, full ? [[r, c.fast, 1], [best ?? (r + r2) / 2, c.fastEdge, 1], [r2, c.fast, 1]] : glow(m, top).map(([q, v]) => [q, L, v]))).join('');
    return (strap ? stroke(p.arc((r + r2) / 2, 90 + u, 270 - u), c.bg, 5) + stroke(p.arc((r + r2) / 2, 90 + u, 270 - u), edge, 2) : '')
      + fill(body, c.bg, `transform="translate(0 ${H})"`) + (open ? '' : fill(body, lead ? c.ember : c.smoke, `fill-opacity="${rest ? .5 : .94}"`)) + `<defs>${paint}</defs>` + parts.map(([b, q], i) => fill(p.sector(r, r2, b - q, b + q), `url(#${key}${i})`)).join('') + (lead ? fill(body, core, 'opacity="0" data-wake="heat" data-kit') : '')
      + (cuts.length ? stroke(cuts.map(v => all((b, q) => p.arc(v, b, q))).join(''), lead && !full ? c.ember : c.bg, 1, `stroke-opacity="${lead ? .55 : .45}"`) : '') + stroke(outline, edge, lead ? 1.2 : 1, 'stroke-linejoin="round"')
      + (best ? stroke(all((b, q) => along(best, b, q)), core, lead ? TH.line.best : 1.8) : '');
  };
  // side unknown: closed rings, thin, with four gaps. No bearing is brighter than another
  const four = (p, r, labels, half = 4) => [0, 1, 2, 3].map(i => clear(p, r, i * 90 + 45 + half, i * 90 + 135 - half, labels)).join('');
  F.ring = ({ c, id, p, a, m, lead, dim, hot, labels }) => {
    const { r, r2, best, open } = m, edge = dim ? c.quiet : lead ? edgeOf(c, hot) : c.slabEnd, key = `sr-${id}-${a.id}`;
    return `<defs>${onDisc(key, p, 0, glow(m, lead ? .5 : .26).map(([q, v]) => [q, lead ? light(c, hot) : c.slab, v]))}</defs>` + fill(p.arc(r2, -180, 180) + 'Z' + p.arc(r, 180, -180) + 'Z', `url(#${key})`, 'fill-rule="evenodd"') + stroke(four(p, r, labels) + (open ? '' : four(p, r2, labels, 2.6)), edge, 1.1) + (best ? stroke(four(p, best, labels, 3), lead ? hotOf(c, hot) : edge, 3) : '');
  };
  // closing fast: three thin chevrons inside the road, brightest at the block, fading towards the car
  const head_ = (p, b, r, w, l) => { const s = Math.sin(rad(b)), c = Math.cos(rad(b)), at = (q, x) => p.Q(q * s + x * c, q * c - x * s).map(n1).join(' '); return `M${at(r, -w)}L${at(r - l, 0)}L${at(r, w)}`; };
  F.rush = ({ c, g, p, b, r }) => {
    const K = p.k(p.r0, b), near = p.r0 + 7 / K, from = r - 3.4 / K, l = Math.min(7, (from - near) * .26), n = (from - near) * K < 13 ? 2 : 3, step = Math.min(9 / K, (from - near - l) / (n - 1)), w = g.small ? 11 : 15;   // two where there is no room for three
    return from - near < 8 ? '' : Array.from({ length: n }, (_, i) => stroke(head_(p, b, from - i * step, w * (1 - i * .12), l), c.fastEdge, 2.6, `${ROUND} stroke-opacity="${[1, .74, .48][i]}"`)).join('');
  };
  // no distance: an arc outside the disc, open at both ends
  F.frame = ({ c, m, lead, dim, hot }) => { const d = m.paths.join(''); if (!d) return ''; const e = dim ? c.quiet : lead ? edgeOf(c, hot) : c.slabEnd; return stroke(d, e, dim ? 3 : TH.line.frame); };
  // no distance and no side: a thin ring round the car with four gaps, in a soft light that has no edge at any distance
  F.field = ({ c, p, id, lead, hot }) => {
    const r = p.R(2640), t = lead ? (hot ? c.fastSun : c.sun) : c.slab;
    return `<defs>${onDisc(`fd-${id}`, p, 0, [[p.r0, t, .30], [p.r0 + (r - p.r0) * .5, t, .12], [r, t, 0]])}</defs>` + fill(p.arc(r, -180, 180) + 'Z' + p.arc(p.r0, 180, -180) + 'Z', `url(#fd-${id})`, 'fill-rule="evenodd"');
  };
  F.around = ({ c, g, id, p, lead, dim, hot, labels }) => { const r = p.r0 + (g.small ? 17 : 21), d = four(p, r, labels), tone = dim ? c.quiet : lead ? edgeOf(c, hot) : c.slabEnd; return (dim ? '' : `<defs>${onDisc(`ar-${id}`, p, 90, [[r - 14, tone, 0], [r - 7, tone, .05], [r - 1.5, tone, .30], [r + 1.5, tone, .30], [r + 9, tone, .06], [r + 20, tone, 0]])}</defs>` + fill(p.arc(r + 20, -180, 180) + 'Z' + p.arc(r - 14, 180, -180) + 'Z', `url(#ar-${id})`, 'fill-rule="evenodd"')) + stroke(d, tone, 3); };
  // the band (Ka, K) or the pictogram of an alert without distance, set into its arc, and the words that say so
  F.bandPlate = ({ c, id, x, y, w, h, pill, word, a, lead, dim, hot }) => {
    const bg = dim ? c.bg : lead ? edgeOf(c, hot) : c.disc[1], i = dim ? c.quiet : c.discInk, cx = x + pill / 2, cy = y + h / 2;
    return rect(x, y, pill, h, n1(h / 2), dim ? c.bg : lead ? edgeOf(c, hot) : `url(#di-${id})`, dim ? `stroke="${c.quiet}" stroke-width="1.6"` : '') + (a.kind === 'r8' ? text(cx, cy + 22 * CAP / 2, a.name, 22, { role: 'number', a: 'middle', c: i, alert: 1, bg }) : glyph(a.kind, cx, cy, h * .8, i))
      + (word ? text(x + pill + 7, cy + LEAST * CAP / 2, word, LEAST, { role: 'label', c: dim ? c.quiet : lead ? c.num : c.ink, bg: c.bg }) : '');
  };
  // an exact place: a bar on its ring, as wide as the doubt in bearing. beyond = farther than the picture reaches
  F.wings = ({ c, p, m: { b, r, u, beyond }, lead, rest, dim, hot }) => {
    const d = p.arc(r, b - u, b + u), w = TH.line.bar + (lead ? .6 : 0), tone = dim ? c.quiet : lead ? edgeOf(c, hot) : c.disc[0]; if (rest) return stroke(d, tone, 2.2);
    return stroke(p.arc(r, b - u - 90 / r, b + u + 90 / r), c.bg, w + 3) + stroke(d, tone, w) + (beyond ? stroke(p.arc(r + 9, b - u * .7, b + u * .7), tone, 2) : '');
  };
  // from the place to its sign: a dot, a hairline
  F.stem = ({ c, from, to, dim, bare }) => { const d = `M${from.map(n1).join(' ')}L${to.map(n1).join(' ')}`, t = dim ? c.quiet : c.disc[0]; return stroke(d, c.bg, TH.line.stem + 2.4, 'stroke-opacity=".85"') + stroke(d, t, TH.line.stem) + (bare ? '' : `<circle cx="${n1(from[0])}" cy="${n1(from[1])}" r="2.7" fill="${t}" stroke="${c.bg}" stroke-width="1.5" paint-order="stroke"/>`); };
  // the pictogram in the picture: a small lens. Known only from memory: hollow, the ring and the drawing are light, the ground is dark
  F.disc = ({ c, id, x, y, d, a, lead, dim, hot, hollow }) => {
    const r = d / 2, open = dim || hollow, ink = dim ? c.quiet : hollow ? lead ? edgeOf(c, hot) : c.disc[0] : c.discInk, at = `cx="${n1(x)}" cy="${n1(y)}"`;
    return `<circle ${at} r="${n1(r + (dim ? 0 : 1.8))}" fill="${c.bg}"/>` + (open ? `<circle ${at} r="${n1(r - 1)}" fill="none" stroke="${ink}" stroke-width="${dim ? 1.6 : 1.9}"/>` : `<circle ${at} r="${n1(r)}" fill="url(#${lead ? hot ? 'dh' : 'dl' : 'di'}-${id})"/>`) + glyph(a.kind, x, y, d * (open ? .64 : .70), ink, open ? 'outline' : 'solid');
  };
  // side unknown: the one sign of it, with a question mark
  F.ask = ({ c, id, x, y, w, h, a, lead, dim, hot }) => rect(x - 3, y - 3, w + 6, h + 6, n1(h / 2 + 3), c.bg) + rect(x, y, w, h, n1(h / 2), dim ? c.bg : `url(#${lead ? hot ? 'dh' : 'dl' : 'di'}-${id})`, dim ? `stroke="${c.quiet}" stroke-width="2"` : '')
    + glyph(a.kind, x + h * .54, y + h / 2, h * .72, dim ? c.quiet : c.discInk, dim ? 'outline' : 'solid') + text(x + w - h * .47, y + h / 2 + Math.max(LEAST, h * .74) * CAP / 2, '?', Math.max(LEAST, h * .74), { role: 'number', a: 'middle', c: dim ? c.quiet : c.discInk, bg: dim ? c.bg : lead ? c.edge : c.disc[1] });
  // the hub: your speed where your car is, a polished stone over the lamp. Its rim is the 100 ft line (static)
  F.hub = ({ c, g, p, mph }) => {
    const v = String(mph), s = v.length > 2 ? g.speed * .9 : g.speed, low = LEAST * .53, gap = g.small ? 8 : 10.5, mid = (p.hub[0] + p.hub[1]) / 2, y = mid + (s * CAP - gap - low) / 2 + 1;
    return text(g.cx, y, v, s, { role: 'speed', a: 'middle', c: c.ink, bg: c.bg }) + text(g.cx, y + gap + low, 'mph', LEAST, { role: 'label', wd: 84, a: 'middle', c: c.soft, bg: c.bg });
  };

  /* ---------------- rows: the next steps of the disc, behind the car ---------------- */
  // the edge of a step, as a path from left to right or back
  const bend = g => g.bend ?? (g.keys.side ? 2 : TH.shape.bend[0]);
  const edge = (g, y, back) => { const S = bend(g), a = START(g), m = (a + g.W) / 2; return back ? `L${g.W} ${n1(y - S)}Q${n1(m)} ${n1(y + 3 * S)} ${n1(a)} ${n1(y - S)}` : `M${n1(a)} ${n1(y - S)}Q${n1(m)} ${n1(y + 3 * S)} ${g.W} ${n1(y - S)}`; };
  const step_ = (g, y, h) => edge(g, y) + edge(g, y + h, 1) + 'Z';
  // the ground of a row: its edge catches the lamp, brightest behind the car, and light spills over it. The farther from the lamp, the dimmer
  F.terrace = ({ c, g, id, y, h, i = 0 }) => { const f = 1 / (1 + .26 * i), d = step_(g, y, h); return fill(d, `url(#gs-${id})`) + fill(d, `url(#sf-${id})`, `fill-opacity="${n1(f * 10) / 10}"`) + (g.keys.side ? '' : fill(step_(g, y + h - 13, 13), `url(#sh-${id})`)) + stroke(edge(g, y), `url(#ed-${id})`, 1.2, `stroke-opacity="${Math.round((.30 + .55 * f) * 100) / 100}"`); };
  // the leader's step: the same dark glass as its block, lit from within. The light enters through its upper edge, where the car is, and falls off; the letters are lit by it. Closing fast: all of it lit
  F.plate = ({ c, g, id, fast, full, y, h }) => {
    const L = light(c, fast), hot = hotOf(c, fast), side = g.keys.side, a = START(g), X = side ? a + (g.W - a) * .5 : g.cx, W = g.W - a, f = side ? FADE(g) / W : 0, at = (X - a) / W, d = step_(g, y, h), rx = W * (side ? .56 : .60), ry = h * .80, s = c.dark ? .34 : .20;
    const line = (k, tone, mid, low) => across(k, a, g.W, side ? [[0, tone, 0], [f * 1.4, tone, low], [at, tone, mid], [1, tone, low]] : [[0, tone, low], [at, tone, mid], [1, tone, low]]);
    return `<defs>${down(`pu-${id}`, [[0, L, 0], [.35, L, s * .1], [.7, L, s * .45], [1, L, s]])}${down(`pd-${id}`, [[0, L, s * .8], [.3, L, s * .36], [.65, L, s * .08], [1, L, 0]])}      <radialGradient id="pl-${id}" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="1" gradientTransform="translate(${n1(X)} ${n1(y + bend(g) * .8)}) scale(${n1(rx)} ${n1(ry)})">${stops([[0, L, .62], [.12, L, .46], [.28, L, .27], [.48, L, .13], [.72, L, .04], [1, L, 0]])}</radialGradient><radialGradient id="pf-${id}" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="1" gradientTransform="translate(${n1(X)} ${n1(y)}) scale(${n1(rx)} ${n1(h * 1.05)})">${stops([[0, c.fastEdge, 1], [.4, c.fastEdge, .5], [1, c.fastEdge, 0]])}</radialGradient>${line(`pt-${id}`, hot, 1, c.dark ? .30 : .42)}${line(`pb-${id}`, L, c.dark ? .55 : .62, .20)}</defs>`
      + `<g${side ? ` mask="url(#pk-${id})"` : ''}>${fill(step_(g, y - 20, 22), `url(#pu-${id})`)}${fill(step_(g, y + h - 2, 22), `url(#pd-${id})`)}</g>`
      + (full ? fill(d, `url(#gf-${id})`) + `<g opacity=".55"${side ? ` mask="url(#pk-${id})"` : ''}>${fill(d, `url(#pf-${id})`)}</g>` + fill(d, hot, 'opacity="0" data-wake="heat" data-kit') : fill(d, `url(#ge-${id})`) + fill(d, L, side ? `fill-opacity=".05" mask="url(#pk-${id})"` : 'fill-opacity=".06"') + `<g data-wake="light" style="transform-origin:${n1(X)}px ${n1(y)}px">${fill(d, `url(#pl-${id})`)}</g>`)
      + stroke(edge(g, y + h - .6), `url(#pb-${id})`, 1.1) + stroke(edge(g, y + .6), `url(#pt-${id})`, 2);
  };
  // one alert alone: the whole ground behind the car is its step, and its light falls on it from where it is
  F.stage = ({ c, g, id, y, h, fast, dim }) => { const sun = fast ? c.fastSun : c.sun, side = g.keys.side, H = side ? g.H - y : h + 14, a = START(g), W = g.W - a, d = step_(g, y, H), X = side ? a + W * .30 : g.cx, hot = hotOf(c, fast);
    return `<defs><radialGradient id="sg-${id}" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="1" gradientTransform="translate(${n1(X)} ${n1(y)}) scale(${n1(W * (side ? .70 : .72))} ${n1(H * .86)})">${stops([[0, sun, c.dark ? .24 : .50], [.16, sun, c.dark ? .17 : .34], [.4, sun, c.dark ? .07 : .15], [.7, sun, c.dark ? .02 : .04], [1, sun, 0]])}</radialGradient>${across(`st-${id}`, a, g.W, side ? [[0, hot, 0], [.06, hot, .3], [.4, hot, 1], [1, hot, .25]] : [[0, hot, .22], [.5, hot, 1], [1, hot, .22]])}</defs>`
      + fill(d, `url(#gs-${id})`) + (dim ? fill(d, `url(#sf-${id})`) : `<g${side ? ` mask="url(#pk-${id})"` : ''}><g data-wake="light" style="transform-origin:${n1(X)}px ${n1(y)}px">${fill(d, `url(#sg-${id})`)}</g></g>`) + stroke(edge(g, y), `url(#${dim ? 'ed' : 'st'}-${id})`, dim ? 1.2 : 2); };
  // one row out of its seats: sign, name, direction and movement, number, certainty (or Undo)
  F.row = r => { const { c, id, lead, fast, dim, rest, full, ink, soft, num, bg } = r, t = (o, k = ink) => text(o.x, o.y, o.t, o.s, { ...o, c: k, alert: 1, bg });
    return (r.sign ? F.sign({ a: r.a, id, c, ...r.sign, ink, bg, dim, rest, tone: lead && !dim ? full ? ink : edgeOf(c, fast) : rest ? c.quiet : c.ink, ring: full ? ink : lead && !dim ? edgeOf(c, fast) : dim ? c.line : c.gate }) : '') + r.name.map(o => t(o, o.hue ? num : o.role === 'word' && !o.full ? soft : ink)).join('')
      + r.line.map(q => q.fast ? F.fast({ ...q, ink: full ? ink : c.fastPlate, bg: full ? bg : c.fastInk }) : q.k ? F.trend({ ...q, m: q.y - q.s * CAP / 2, ink, off: c.track }) : t(q, q.role === 'word' ? soft : ink)).join('')
      + (r.number ? F.number({ ...r.number, ink: num, ghost: r.number.hollow ? c.ghost : null, bg }) : '') + (r.sure ? t(r.sure) : '') + (r.undo ? F.undo({ c, id, ...r.undo }) : ''); };
  // Undo in the seat of the certainty; the whole row is its target
  F.undo = ({ c, x, y, w, h, s, base }) => rect(x, y, w, h, n1(h / 2), c.keyMain) + text(x + w / 2, base, 'Undo', s, { role: 'key', a: 'middle', c: c.ink, bg: c.keyMain });
  // the sign of a row: the pictogram in a thin ring round your car; where the thing is stands wholly outside the ring. Known: a pointer. Not so well known: an arc as wide as the doubt. Either side: two. Unknown: the ring itself, with four gaps
  F.sign = ({ c, a, x, y, d, ink, tone, ring, bg, dim, rest }) => {
    const m = d / 2, k = Math.max(.82, Math.min(1.7, d / 60)), th = 4.4 * k, gap = 2.4 * k, r = m - 8 * k - gap, at = (b, q) => [m + q * Math.sin(rad(b)), m - q * Math.cos(rad(b))].map(n1).join(' '), arc = (b, q, R) => `M${at(b, R)}A${n1(R)} ${n1(R)} 0 ${q - b > 180 ? 1 : 0} 1 ${at(q, R)}`;
    const where = doubt(a), unknown = a.rel === 'unknown', hollow = dim && rest || a.memory;
    const rim = unknown ? stroke([0, 1, 2, 3].map(i => arc(i * 90 + 45 + 6, i * 90 + 135 - 6, r + gap)).join(''), tone, n1(3 * Math.min(k, 1.3)), a.silentS ? 'stroke-dasharray="3 4"' : '')
      : where ? stroke(where.map(([b, u]) => arc(b - u, b + u, r + gap + th / 2)).join(''), tone, n1(th), a.silentS ? 'stroke-dasharray="3 4"' : '')
      : (() => { const b = a.bearing, q = r + gap + .8 * k, h = 7.6 * k, w = Math.asin(Math.min(1, 3.9 * k / q)) * 180 / Math.PI; return `<path d="M${at(b - w, q)}L${at(b, q + h)}L${at(b + w, q)}Z" fill="${tone}" stroke="${tone}" stroke-width="${n1(1.5 * k)}" stroke-linejoin="round"/>`; })();
    return `<g transform="translate(${n1(x)} ${n1(y)})">${unknown ? '' : `<circle cx="${n1(m)}" cy="${n1(m)}" r="${n1(r)}" fill="none" stroke="${ring}" stroke-width="${n1(1.3 * Math.min(k, 1.4))}"/>`}${rim}${glyph(a.kind, m, m, 2 * r * .60, ink, hollow ? 'outline' : 'solid')}</g>`;
  };
  // the distance, right-aligned at xr, in one solid tone. ghost = gone quiet: a thin outline, no longer live
  F.number = ({ q, xr, y, s, wd, ink, ghost, bg }) => {
    const more = { role: 'number', c: ink, alert: 1, hollow: ghost, bg }, u = unitSize(s); let x = xr - numberW(q, s, wd) - (ghost ? s * .05 * q.num.length : 0), t = '';
    if (q.pre) { const e = waveSize(s); t += text(x, y - s * .06, '~', e, more); x += width('~', e, 'number') + 1; }
    return t + text(x, y, q.num, s, { ...more, wd }) + (q.unit ? text(xr, y, q.unit, u, { role: 'unit', a: 'end', c: ink, alert: 1, bg }) : '');
  };
  // signs of movement, one family on a 20 dp grid, 2.5 dp lines with round ends. x = left edge, m = middle line, s = size of the text beside it, rot = which way 'towards the car' is (0 = down the list)
  const chevrons = (n, gap, top = 10 - (n - 1) * gap / 2 - 2.6) => Array.from({ length: n }, (_, i) => `M4.2 ${n1(top + i * gap)}L10 ${n1(top + 5.2 + i * gap)}L15.8 ${n1(top + i * gap)}`).join('');
  F.trend = ({ k, x, m, s, w, n = 0, ink, off, rot = 0 }) => {
    if (k === 'bars') return Array.from({ length: 8 }, (_, i) => { const b = s * 1.9 / 8, t = s * CAP * (.3 + .7 * i / 7); return rect(x + i * b, m + s * CAP / 2 - t, b - 1.4, t, .8, i < n ? ink : off); }).join('');
    if (k === 'mute') return glyph('soundoff', x + s * .5, m, s * 1.05, ink);
    const z = s / 20, on = (d, turn, more = '') => `<g transform="translate(${n1(x + w / 2)} ${n1(m)}) scale(${Math.round(z * 1e3) / 1e3}) rotate(${turn}) translate(-10 -10)"${more}>${d}</g>`;
    if (k === 'circle') return on(stroke('M15.6 6.2A7 7 0 1 0 17 10.6M16.3 1.9L15.9 6.6L11.2 6.2', ink, 2.5, ROUND), 0);
    if (k === 'steady') return on(stroke('M2.4 10H11.2', ink, 3, ROUND) + `<circle cx="16.9" cy="10" r="2.3" fill="${ink}"/>`, 0);
    return on(stroke(chevrons(2, 6.4), ink, 2.6, ROUND), rot, k === 'away' ? ' opacity=".6"' : '');
  };
  // closing fast: a plate in the opposite tone, three chevrons of the same family
  F.fast = ({ fast, x, y, s, w, wd, ink, bg, rot = 0 }) => {
    const m = y - s * CAP / 2, h = s * 1.38, z = s / 20;
    return rect(x, m - h / 2, w, h, 7, ink) + `<g transform="translate(${n1(x + s * .80)} ${n1(m)}) scale(${Math.round(z * 1e3) / 1e3}) rotate(${rot}) translate(-10 -10)">${stroke(chevrons(3, 5.6), bg, 2.6, ROUND)}</g>` + text(x + s * 1.44, y, fast, s, { role: 'key', wd, c: bg, alert: 1, bg: ink });
  };
  // the line between ahead and behind, with the little car
  const CAR = '<path d="M-6-20H6a5 5 0 0 1 5 5V15a5 5 0 0 1-5 5H-6a5 5 0 0 1-5-5V-15a5 5 0 0 1 5-5zM-8-7l2 6H6l2-6q-8-4-16 0zM-6.5 11L-8 15H8L6.5 11z" fill="currentColor" fill-rule="evenodd"/>';
  F.carLine = ({ c, g, id, x, y, w, h, up, low }) => { const m = g.keys.side ? x + w / 2 : g.cx, S = bend(g), Y = y + h / 2 + S * .9 + (up - low) / 2, k = Math.min(.40, (h - up - low - 3.5) / 40), a = START(g), at = X => { const u = (X - (a + g.W) / 2) / ((g.W - a) / 2); return n1(Y + S - 2 * S * u * u - S * .9); };
    const half = (from, to) => { let d = ''; for (let i = 0; i <= 8; i++) d += (i ? 'L' : 'M') + `${n1(from + (to - from) * i / 8)} ${at(from + (to - from) * i / 8)}`; return d; };
    return stroke(half(a, m - 15) + half(m + 15, g.W), `url(#ed-${id})`, 1.8) + `<g transform="translate(${n1(m)} ${n1(+at(m))}) scale(${Math.round(k * 1e3) / 1e3})" style="color:${c.cut}">${CAR}</g>`; };
  F.unknownLine = ({ c, g, y, h }) => stroke(edge(g, y + h / 2), c.gate, 1.4, 'stroke-dasharray="4 7" stroke-linecap="round"');   // below it: alerts of unknown side
  // what has no row is counted by direction
  F.more = ({ c, x, y, n, by }) => {
    const t = `${n} more`, s = 22; let X = x + width(t, s, 'name') + 18;
    return text(x, y, t, s, { role: 'name', c: c.ink, alert: 1 }) + by.map(([k, v]) => { const o = F.count({ c, x: X, y, k, n: v, s }); X += o.w + 15; return o.svg; }).join('');
  };

  /* ---------------- head line ---------------- */
  // a direction and how many: triangle up, two sideways, down, question mark
  F.count = ({ c, x, y, k, n, s }) => {
    const m = y - s * CAP / 2, h = s * .62, half = n1(h * .6), wide = n1(h * .8), tri = (X, Y, d) => `<path d="M${n1(X)} ${n1(Y)}${d}z" fill="${c.soft}"/>`, w = h * [1.2, 1.9, 1.2, .8][k] + 5;
    const sign = [() => tri(x + h * .6, m - h * .55, `l${half} ${n1(h * 1.1)}h${n1(-h * 1.2)}`),
      () => tri(x, m, `l${wide} ${n1(-h * .55)}v${n1(h * 1.1)}`) + tri(x + h * 1.9, m, `l${n1(-h * .8)} ${n1(-h * .55)}v${n1(h * 1.1)}`),
      () => tri(x + h * .6, m + h * .55, `l${half} ${n1(-h * 1.1)}h${n1(-h * 1.2)}`),
      () => text(x, y, '?', s, { role: 'name', c: c.soft })][k]();
    return { w: w + width(String(n), s, 'name'), svg: sign + text(x + w, y, n, s, { role: 'name', c: c.ink }) };
  };
  F.flag = ({ c, x, y, w, t, s }) => rect(x, y - s * CAP - 6, w, s * CAP + 12, 9, c.flag) + text(x + w / 2, y, t, s, { role: 'name', a: 'middle', c: c.flagInk, bg: c.flag });
  // how many and where from the left; muted, R8 link, LAB, Sound off from the right. What has no room goes: first the word, then the directions
  F.head = ({ c, x, y, w, n, by, muted, soundOff, lab, link }) => {
    let xr = x + w, X = x, o = '';
    const right = (t, flag) => { const W = width(t, 20, flag ? 'name' : 'word') + (flag ? 18 : 0); xr -= W; o += flag ? F.flag({ c, x: xr, y, w: W, t, s: 20 }) : text(xr, y, t, 20, { c: c.soft }); xr -= 12; };
    if (soundOff) right('Sound off', 1); if (lab) { right('LAB', 1); right(`R8 ${link ?? 'off'}`); } if (muted) right(`+${muted} muted`); if (!n) return o;
    const dirs = W => by.map(([k, v]) => { const d = F.count({ c, x: W, y, k, n: v, s: 22 }); W += d.w + 14; return { ...d, end: W - 14 }; }), long = by.length ? dirs(0).at(-1).end : 0, word = n > 1 ? 'alerts' : 'alert', ww = width(word, 20);
    o += text(X, y, n, 24, { role: 'name', c: c.ink }); X += width(String(n), 24, 'name') + 5;
    if (X + ww + (long ? 14 + long : 0) <= xr) { o += text(X, y, word, 20, { c: c.ink }); X += ww + 14; } else X += 8;
    return X + long <= xr + 4 ? o + dirs(X).map(d => d.svg).join('') : o;
  };
  F.deaf = ({ c, x, y, w, h, title, text: t }) => { const o = { c: c.flagInk, alert: 1, bg: c.flag };
    return fill(bar(x, y, w, h, [h / 2, 14, 14, h / 2]), c.flag) + glyph('bluetoothoff', x + 28, y + h / 2, 32, c.flagInk) + text(x + 54, y + 20.5, title, 22, { ...o, role: 'name' }) + text(x + 54, y + 39.5, t, 19, { ...o, role: 'sure' }); };

  /* ---------------- keys: one straight bar, cut by thin gaps. Flat: no gradient, no light on the edge. The target of Mute carries the colour ---------------- */
  // the body of a key. r = four radii, fill 0..1 = the change that is on its way, edge = pressed
  F.key = ({ c, x, y, w, h, r, tone = 'key', name, fill: pend = 0, edge: down_, parts }) => `<g data-touch="${esc(name)}" role="button" aria-label="${esc(name)}">${fill(bar(x, y, w, h, r), c[tone])}${pend ? rect(x + 24, y + h - 9, (w - 48) * pend, 4, 2, c.keyFill) : ''}${down_ ? stroke(bar(x + 1.5, y + 1.5, w - 3, h - 3, r.map(v => Math.max(3, v - 1.5))), c.keyEdge, 3) : ''}${parts}</g>`;
  const lines = (cx, cy, list, s, c, role = 'key', max = 999) => {
    const step = s * 1.12, y0 = cy - ((list.length - 1) * step - s * CAP) / 2;
    return list.map((t, i) => { const f = fit(t, s, role, max); return text(cx, y0 + i * step, t, f.s, { role, wd: f.wd, a: 'middle', c }); }).join('');
  };
  // Mute with sign and name of its target. on = there is something to mute; muted = just done; pend = its target is about to change
  F.muteKey = ({ c, g, id, x, y, w, h, r, side, small, a, on, lead, fast, muted, names, pend }) => {
    const ink = on ? c.ink : c.quiet, lens = (X, Y, d) => on && !muted ? F.disc({ c: { ...c, bg: c.keyMain }, id, x: X, y: Y, d, a, lead, hot: fast, hollow: !!a.memory }) : glyph(kind, X, Y, d * .86, ink), word = muted ? 'Muted' : 'Mute', kind = muted ? 'soundoff' : a?.kind, cy = y + h / 2, cx = x + w / 2;
    const body = parts => F.key({ c, g, id, x, y, w, h, r, tone: on ? 'keyMain' : 'keyRest', name: `${word} ${names[0]}`, fill: pend, parts });
    const middle = (Y, t, s, role) => { const f = fit(t, s, role, w - 10); return text(cx, Y, t, f.s, { role, wd: f.wd, a: 'middle', c: ink }); };
    if (side) {                                                              // a column: sign, word, name below each other
      const list = (small ? names.at(-1) : names[0]).split(/, | (?=\S+$)/).slice(0, 3), ic = a ? (small ? 28 : 36) : 0, s = small ? 21 : 24, up = ic ? ic + 10 : 0, y0 = y + (h - up - s * CAP - list.length * 20) / 2, base = y0 + up + s * CAP;
      return body((ic ? lens(cx, y0 + ic / 2, ic * 1.05) : '') + middle(base, word, s, 'key') + list.map((t, i) => middle(base + 20 * (i + 1), t, 19, 'word')).join(''));
    }
    if (w < 100) return body(middle(cy - 4, word, 22, 'key') + middle(cy + 19 * CAP + 6, names.at(-1), 19, 'word'));
    const tight = w < 156, ic = a ? (tight ? 30 : 36) : 0, pad = tight ? 11 : 15, tx = x + pad + (ic ? ic + 9 : 8), room = x + w - 9 - tx, sign = ic ? lens(x + pad + ic / 2, cy, ic) : '';
    const left = (Y, t, s, role) => { const f = fit(t, s, role, room); return text(tx, Y, t, f.s, { role, wd: f.wd, c: ink }); };
    const fits = names.find(v => width(v, 19, 'word', 62) <= room), twin = names[0].split(', ');
    if (twin.length > 1 && fits !== names[0]) return body(sign + left(cy - 13, word, 22, 'key') + left(cy + 6, twin[0], 19, 'word') + left(cy + 26, twin[1], 19, 'word'));   // two of a kind: name and side
    return body(sign + left(cy - 4, word, 24, 'key') + left(cy + 19 * CAP + 6, fits ?? names.at(-1), 19, 'word'));
  };
  // everything silent: the key is pressed and says so; the loud plate stands in the head line, only once
  F.allKey = ({ c, g, id, x, y, w, h, r, off, rest, small }) => {
    const cx = x + w / 2, cy = y + h / 2, tall = h > 62;
    const parts = off ? (tall ? glyph('soundoff', cx, cy - 21, 20, c.ink) : '') + lines(cx, cy + (tall ? 8.5 : 0), ['All', 'muted'], small ? 19 : 20, c.ink, 'key', w - 8) : lines(cx, cy, ['Mute', 'all'], 20, rest ? c.quiet : c.ink);
    return F.key({ c, g, id, x, y, w, h, r, tone: off ? 'keyMain' : rest ? 'keyRest' : 'key', edge: off, name: off ? 'All muted, bring sound back' : 'Mute all', parts });
  };
  F.menuKey = ({ c, g, id, x, y, w, h, r, rest }) => {
    const d = [-8, 0, 8].map(v => `M${n1(x + w / 2 - 11)} ${n1(y + h / 2 + v)}h22`).join('');
    return F.key({ c, g, id, x, y, w, h, r, tone: rest ? 'keyRest' : 'key', name: 'Menu', parts: stroke(d, rest ? c.quiet : c.ink, 2.8, 'stroke-linecap="round"') });
  };
  F.stopKey = ({ c, g, id, x, y, w, h, r, rest }) => F.key({ c, g, id, x, y, w, h, r, tone: rest ? 'keyRest' : 'key', name: 'Stop', parts: lines(x + w / 2, y + h / 2, ['Stop'], 21, rest ? c.quiet : c.ink, 'key', w - 8) });
  F.saveKey = ({ c, g, id, x, y, w, h, r }) => F.key({ c, g, id, x, y, w, h, r, name: 'Save signals', parts: lines(x + w / 2, y + h / 2, ['Save', 'signals'], 19, c.ink, 'key', w - 8) });
  // parked: Map, Logs, Setup in the same bar. Sign and word side by side
  F.goKey = ({ c, g, id, x, y, w, h, r, t, icon, side }) => { const s = 22, ic = 26, ww = width(t, s, 'key'), X = x + (w - ic - 9 - ww) / 2, m = y + h / 2;
    return F.key({ c, g, id, x, y, w, h, r, name: t, parts: side || ic + 9 + ww > w - 12 ? glyph(icon, x + w / 2, m - 13, ic, c.soft) + lines(x + w / 2, m + 15, [t], 20, c.ink, 'key', w - 8) : glyph(icon, X + ic / 2, m, ic, c.soft) + text(X + ic + 9, m + s * CAP / 2, t, s, { role: 'key', c: c.ink }) }); };

  /* ---------------- whole screens ---------------- */
  // the state of the app has one seat, listening or parked: under the last ring, on the axis of the car. Sideways at the lower right
  const state = ({ c, g, last }, word, more, tail) => {
    const side = !!g.keys.side, s = g.small ? 30 : 36, e = g.small ? 20 : 22;
    if (side) { const xr = g.W - (g.small ? 16 : 22), y = g.labels ? g.word : 0; return text(xr, y, word, g.small ? 30 : 34, { role: 'state', a: 'end', c: c.ink }) + text(xr, y + (g.small ? 28 : 32), [more, tail].filter(Boolean).join('  ·  '), e, { a: 'end', c: c.soft }); }
    const y = g.word, w = width(word, s, 'state'), v = more ? width(more, e, 'word') : 0, x = g.cx - (w + (v ? 14 + v : 0)) / 2;
    return text(x, y, word, s, { role: 'state', c: c.ink }) + (more ? text(x + w + 14, y, more, e, { c: c.soft }) : '') + (tail ? (f => text(g.cx, y + (g.small ? 28 : 34), tail, f.s, { wd: f.wd, a: 'middle', c: c.soft }))(fit(tail, g.small ? 19 : 21, 'word', g.W - 40)) : '');
  };
  // at rest: the same instrument, and what it does
  F.calm = o => state(o, 'Listening', o.sc.soundOff ? 'Sound off' : 'Sound on', o.sc.road);
  // parked: Start is the stone the speed stands in, a little larger, its ring lit
  F.parked = ({ c, sc, g, p, id }) => {
    const { cx, small } = g, r = p.r0 + (small ? 6 : 8), d = p.arc(r, -180, 180) + 'Z', [, y1] = p.P(r, 0), [, y2] = p.P(r, 180), mid = (y1 + y2) / 2, high = (y2 - y1) / 2, f = small ? 24 : 30, ic = f * .92, ww = width('Start', f, 'key'), x = cx - (ic + 7 + ww) / 2;
    const glow_ = `<radialGradient id="gg-${id}">${stops([[0, c.cut, 0], [.7, c.cut, 0], [.701, c.cut, .34], [.74, c.cut, .15], [.80, c.cut, .06], [.88, c.cut, .02], [1, c.cut, 0]])}</radialGradient><ellipse cx="${cx}" cy="${n1(mid)}" rx="${n1(r / .7)}" ry="${n1(high / .7)}" fill="url(#gg-${id})"/>`;
    return `<g data-touch="Start listening" role="button" aria-label="Start listening">${glow_}${fill(d, '#0b1217')}${stroke(d, c.disc[0], 2.4)}${glyph('start', x + ic / 2, mid, ic, c.ink)}${text(x + ic + 7, mid + f * CAP / 2, 'Start', f, { role: 'key', c: c.ink, bg: '#0b1217' })}</g>` + state({ c, g }, 'Not listening', '', sc.text);
  };
})();
