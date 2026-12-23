/* RACING GREEN, the look. It replaces forms of forms.js; everything not named here is drawn as in the skeleton.
 *
 * The idea: one dial of deep green enamel, lit by one lamp. What acts on you now turns the enamel itself yellow.
 * Three things carry it, everywhere on the screen:
 *   window   a hole through which the lit picture of the same dial shows: slab and tag of the leader in one outline, his panel (F.open below)
 *   terrace  a part that stands one step higher: a lip of light above, a shadow below. Steps of the scale, rows, the key that acts
 *   polish   what is not engraved: the road, the boss, the wells of the signs, the key plate
 *
 * STATIC: the pictures of enamel.js (ground, terraces, road, paint). LIVE: lips of the terraces, clip paths, gradients, text. */
(() => {
  const F = HUD.forms, { text, width, fit, glyph, rect, n1, rad, clamp, esc, numberW, doubt } = HUD.tools, TH = THEME, CAP = TH.cap, S = TH.shape;
  const stroke = (d, c, w, more = '') => `<path d="${d}" fill="none" stroke="${c}" stroke-width="${n1(w)}" ${more}/>`;
  const box = (x, y, w, h, r, more) => `<rect x="${n1(x)}" y="${n1(y)}" width="${n1(w)}" height="${n1(h)}" rx="${n1(r)}" ${more}/>`;
  const stop = (o, c, a = 1) => `<stop offset="${n1(o * 100)}%" stop-color="${c}" stop-opacity="${Math.round(a * 1000) / 1000}"/>`;
  let nr = 0; const uid = (k, c) => `${k}${nr = (nr + 1) % 1e6}-${c.uid}`;
  const down = (id, y0, y1, stops) => `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${n1(y0)}" y2="${n1(y1)}">${stops}</linearGradient>`;

  /* ---------------- material ---------------- */
  // a window into a picture of the dial. shape = svg of the hole, at = where the drawing's own zero lies on the screen
  const open = (c, pic, shape, at = [0, 0], more = '') => { const id = uid('w', c); return `<defs><clipPath id="${id}">${shape}</clipPath></defs><image href="${c.pic[pic]()}" x="${n1(-at[0])}" y="${n1(-at[1])}" width="${c.W}" height="${c.H}" preserveAspectRatio="none" clip-path="url(#${id})" ${more}/>`; };
  // the shadow of a terrace, without blur: plates that grow and fade; it falls towards the driver
  const lift = (c, x, y, w, h, r, k = 1) => [7, 4.5, 2.5, 1].map(e => box(x - e, y - e + 4.5, w + 2 * e, h + 2 * e, r + e, `fill="${c.shade}" fill-opacity="${n1(c.shadeA * 100 * k / 4) / 100}"`)).join('');
  // the rim: light from ahead lies on the upper edge and thins out down the sides
  const rim = (c, x, y, w, h, r, tone = c.edge, a = c.edgeA, low = c.hair) => { const id = uid('r', c); return `<defs><linearGradient id="${id}" x1="0" x2="0" y1="0" y2="1">${stop(0, tone, a)}${stop(.16, tone, a * .45)}${stop(.55, tone, low)}${stop(1, tone, low * .7)}</linearGradient></defs>${box(x + .5, y + .5, w - 1, h - 1, r - .5, `fill="none" stroke="url(#${id})" stroke-width="1.1"`)}`; };

  F.ground = ({ c, g, id, parked }) => `<defs>`
    + `<radialGradient id="hb-${id}" cx=".5" cy=".3" r=".75">${stop(0, c.lacquer2)}${stop(1, c.lacquer)}</radialGradient>`
    + `<linearGradient id="lip-${id}" x1=".25" y1=".067" x2=".75" y2=".933">${[[0, .66], [.07, .5], [.18, .2], [.34, .05], [.5, .015], [.7, .03], [.84, .13], [.93, .26], [1, .32]].map(([o, a]) => stop(o, c.lip, a * c.lipA)).join('')}</linearGradient>`
    + `</defs><image href="${c.pic.rest()}" width="${g.W}" height="${g.H}" preserveAspectRatio="none"/>${parked ? rect(0, 0, g.W, g.H, 0, c.lacquer, 'fill-opacity=".5"') : ''}`;   // parked: the lamp is off
  // the lip of every terrace: one dp, bright only where it faces the lamp, so it reads as a cut edge and not as a ring. It opens 4 dp round its label
  F.rings = ({ c, g, p, dead, marks, back, labels }) => marks.slice(1).map(ft => {
    const r = p.R(ft), dash = dead ? 'stroke-dasharray="2.5 7"' : '', gate = y => Math.asin(Math.min(1, p.half(y) / r)) * 180 / Math.PI, up = gate(g.cy - r) - .4, dn = ft <= back ? gate(g.cy + r) - .4 : 0;
    const free = b => { const [x, y] = p.P(r, b); return !labels.some(l => { const m = l.ft === ft ? 2 : -1; return x > l.x - m && x < l.x + l.w + m && y > l.y - m / 2 && y < l.y + l.h + m / 2; }); }; let d = '', from = null;
    for (let b = -90; b <= 270; b += .5) { if (free(b)) from ??= b; else if (from != null) { d += p.arc(r, from, b - .5); from = null; } } if (from === -90) d = p.arc(r, -90, 90) + p.arc(r, 90, 269.9); else if (from != null) d += p.arc(r, from, 270);
    return stroke(d, dead ? c.line : `url(#lip-${c.uid})`, 1.1, dash) + stroke(p.arc(r, -up, up) + (dn ? p.arc(r, 180 - dn, 180 + dn) : ''), c.cream, 1, `stroke-opacity="${c.night ? .2 : .26}"`);   // on the road the same step is a fine line of paint
  }).join('');
  F.label = ({ c, x, y, w, h, t, wd, on, low }) => { const word = text(x + w / 2, y + h - 3, t, TH.type.least, { role: 'label', wd, a: 'middle', c: on ? c.markOn : c.mark });
    return (low ? `<g data-kit aria-hidden="true">${word.replace('<text ', `<text stroke="${c.lacquer2}" stroke-width="5.4" stroke-opacity=".97" stroke-linejoin="round" `)}</g>` : '') + word; };   // low: close to the edge of the road, whose paint keeps two dp away from the letters

  /* ---------------- the picture ---------------- */
  // where it can be. Leader: a window into the lit dial, full light at the best guess, less than half at the two ends, so certainty is seen as light. The tag grows out of its end. Others: cream light on the green
  F.slab = ({ c, p, id, m, a, lead, rest, silent, crowd }) => {
    const { parts, r, r2, best, open: far, strap, shape, joined, tag } = m, act = c.act(a), all = f => parts.map(([b, u]) => f(b - u, b + u)).join(''), u = parts[0][1], key = `sl-${id}-${esc(a.id)}`, area = all((b, q) => p.sector(r, r2, b, q)), arc = R => all((b, q) => p.arc(R, b + 1.2, q - 1.2));
    if (silent) return stroke(all((b, q) => p.arc(r, b, q) + (far ? '' : p.arc(r2, b, q))), c.quiet, 2.4, 'stroke-dasharray="2.4 7" stroke-linecap="round"');
    const lo = r / r2, mid = (best ?? (r + r2) / 2) / r2, light = (tone, k) => `<radialGradient id="${key}" gradientUnits="userSpaceOnUse" cx="${p.cx}" cy="${p.cy}" r="${n1(r2)}">${stop(lo, tone, k[0])}${stop((lo + mid) / 2, tone, k[1])}${stop(mid, tone, k[2])}${stop((1 + mid) / 2, tone, k[1])}${stop(1, tone, far ? 0 : k[0])}</radialGradient>`;
    const belt = strap ? stroke(p.arc(p.r0 + 4.6, 90 + u - 2, 270 - u + 2), rest ? c.quiet : lead ? act.end : c.cream, 2.2) : '';
    if (!lead) { const k = (rest ? .5 : crowd ? .62 : 1) * c.slabA, tone = rest ? c.quiet : c.cream; return `<defs>${light(tone, best ? [k * .5, k * .85, k * 1.5] : [k, k * 1.05, k * 1.1])}</defs><path d="${area}" fill="url(#${key})"/>` + (far ? '' : stroke(arc(r2 - .5), tone, 1.2, 'stroke-opacity=".75"')) + (best ? stroke(arc(best), tone, rest ? 1.4 : 2.4) : '') + belt; }
    // the tag end of the slab goes over into the full light of the tag
    const e = tag && joined ? (tag.x + tag.w / 2 < p.cx ? 1 : -1) : 0, ex = e > 0 ? tag?.x + tag?.w : tag?.x, full = e ? `<linearGradient id="${key}t" gradientUnits="userSpaceOnUse" x1="${n1(ex - e * 4)}" x2="${n1(ex + e * 30)}" y1="0" y2="0">${stop(0, '#fff')}${stop(.4, '#fff', .6)}${stop(1, '#fff', 0)}</linearGradient>` : '';
    // the fine lines of the slab end before the letters of the tag
    const inTag = (R, h) => { const [x, y] = p.P(R, h); return e && x > tag.x - 6 && x < tag.x + tag.w + 10 && y > tag.y - 5 && y < tag.y + tag.h + 5; }, clear = R => parts.map(([b, u]) => { let s = b - u + 1.2, t = b + u - 1.2; while (s < t && inTag(R, s)) s++; while (t > s && inTag(R, t)) t--; return p.arc(R, s, t); }).join('');
    return `<defs>${light('#fff', best ? [c.dimEnd, .84, 1] : [.82, .86, .82])}${full}<mask id="${key}m" maskUnits="userSpaceOnUse" x="0" y="0" width="${c.W}" height="${c.H}"><path d="${shape}" fill="url(#${key})"/>${e ? `<path d="${shape}" fill="url(#${key}t)"/>` : ''}</mask></defs>`
      + `<path d="${shape}" fill="${act.deep}" fill-opacity="${c.night ? 1 : .55}"/><g mask="url(#${key}m)">${open(c, act.pic, `<path d="${shape}"/>`)}</g>`
      + `<g data-core="${esc(a.id)}">${far ? '' : stroke(clear(r2 - .5), act.glint, 1, `stroke-opacity="${c.night ? .7 : .85}"`)}${best ? stroke(clear(best), act.glint, c.night ? 2.6 : 2) : ''}</g>`
      + (c.night ? `<path d="${shape}" fill="none" stroke="${act.end}" stroke-width="1" stroke-opacity=".45"/>` : '') + belt;
  };
  // the light that runs out from the boss when an alert wakes up. At rest it is not there
  F.beam = ({ c, p, m, a, lead }) => { const parts = m.parts ?? [[m.b, 16]], R = m.best ?? (m.r2 ? (m.r + m.r2) / 2 : m.r); return `<path data-beam="${esc(a.id)}" data-k="${n1(R / p.r0 * 10) / 10}" opacity="0" style="transform-origin:${p.cx}px ${p.cy}px" d="${parts.map(([b, u]) => p.arc(p.r0 + 1, b - Math.min(u, 55) * .8, b + Math.min(u, 55) * .8)).join('')}" fill="none" stroke="${lead ? c.act(a).glint : c.cream}" stroke-width="3" stroke-linecap="round" vector-effect="non-scaling-stroke"/>`; };
  // an exact leader: its sign and its tag are one lit shape
  F.glow = ({ c, a, m }) => { const act = c.act(a); return `<path d="${m.shape}" fill="none" stroke="${c.shade}" stroke-width="5" stroke-opacity="${c.shadeA * .5}" transform="translate(0 2)"/>` + open(c, act.pic, `<path d="${m.shape}"/>`) + (c.night ? `<path d="${m.shape}" fill="${act.deep}" fill-opacity=".4" stroke="${act.end}" stroke-width="1" stroke-opacity=".5"/>` : ''); };
  // side unknown: one soft band all round, one dotted line at the best guess. It keeps 6 dp away from what is lit and from the scale
  F.ring = ({ c, p, id, m: { r, r2, best, open: far }, a, lead, dim, cut, labels }) => {
    const act = c.act(a), key = `rg-${id}-${esc(a.id)}`, k = lead ? .6 : dim ? .1 : .18, tone = lead ? act.face : dim ? c.quiet : c.cream, w = r2 - r, at = v => (r + w * v) / r2;
    return `<defs><radialGradient id="${key}" gradientUnits="userSpaceOnUse" cx="${p.cx}" cy="${p.cy}" r="${n1(r2)}">${stop(at(0), tone, 0)}${stop(at(.22), tone, k)}${stop(at(.78), tone, far ? k * .6 : k)}${stop(1, tone, 0)}</radialGradient><mask id="${key}m" maskUnits="userSpaceOnUse" x="0" y="0" width="${c.W}" height="${c.H}"><rect width="${c.W}" height="${c.H}" fill="#fff"/>${cut ? `<path d="${cut}" fill="#000" stroke="#000" stroke-width="2"/>` : ''}</mask><mask id="${key}d" maskUnits="userSpaceOnUse" x="0" y="0" width="${c.W}" height="${c.H}"><rect width="${c.W}" height="${c.H}" fill="#fff"/>${labels.map(l => box(l.x - 3, l.y, l.w + 6, l.h, 2, 'fill="#000"')).join('')}</mask></defs>`
      + `<g mask="url(#${key}m)"><circle cx="${p.cx}" cy="${p.cy}" r="${n1(r2)}" fill="url(#${key})"/>${best ? `<g mask="url(#${key}d)">${p.circle(best, `stroke="${dim ? c.quiet : lead ? act.glint : c.cream}" stroke-width="1.6" stroke-linecap="round" stroke-dasharray=".1 6"`)}</g>` : ''}</g>`;
  };
  F.rush = ({ c, g, p, b, r }) => {
    const from = Math.max(r - 5, g.r0 + 22), h = (from - g.r0 - 2) / 3, wide = g.small ? 17 : 24, [t, v] = [Math.cos(rad(b)), Math.sin(rad(b))]; let d = '';
    for (let i = 0; i < 3; i++) { const w = wide * (1 - i * .14), [x, y] = p.P(from - i * h, b), [X, Y] = p.P(from - i * h - h * .9, b); d += `M${n1(x - t * w)} ${n1(y - v * w)}L${n1(X)} ${n1(Y)}L${n1(x + t * w)} ${n1(y + v * w)}`; }
    return stroke(d, c.lacquer, 9) + stroke(d, c.hotEnd, 4.8);
  };
  // between a slab and you: one head that points where it moves
  F.trendAt = ({ c, x, y, b, k }) => `<g transform="translate(${n1(x)} ${n1(y)}) rotate(${n1(b + (k === 'closer' ? 180 : 0))})">${[1, 0].map(e => stroke('M-8.5 4.5L0 -4L8.5 4.5', e ? c.lacquer : c.ink, e ? 9 : 3.8, 'stroke-linejoin="miter"')).join('')}</g>`;
  F.frame = ({ c, m, a, lead, dim }) => stroke(m.paths.join(''), c.lacquer, lead ? 12 : 9, 'stroke-linejoin="round" stroke-linecap="round" stroke-opacity=".5"') + stroke(m.paths.join(''), dim ? c.quiet : lead ? c.act(a).end : c.frame, lead ? 7 : 4.5, 'stroke-linejoin="round" stroke-linecap="round"');
  // no distance and no side: the enamel round the boss is lit evenly and the light ends nowhere in particular, so it names no distance
  F.around = ({ c, g, p, id, a, lead, dim }) => { const act = c.act(a), R = p.R(300) + 26, key = `ar-${id}-${esc(a.id)}`, k = lead ? c.night ? 1 : .74 : dim ? .12 : .2, at = r => r / R, stops = t => stop(at(p.r0), t, k) + stop(at(p.r0 + (R - p.r0) * .34), t, k * .9) + stop(at(p.r0 + (R - p.r0) * .68), t, k * .34) + stop(1, t, 0), disc = `<circle cx="${p.cx}" cy="${p.cy}" r="${n1(R)}"`;
    if (!lead) return `<defs><radialGradient id="${key}" gradientUnits="userSpaceOnUse" cx="${p.cx}" cy="${p.cy}" r="${n1(R)}">${stops(dim ? c.quiet : c.cream)}</radialGradient></defs>${disc} fill="url(#${key})"/>`;
    return `<defs><radialGradient id="${key}" gradientUnits="userSpaceOnUse" cx="${p.cx}" cy="${p.cy}" r="${n1(R)}">${stops('#fff')}</radialGradient><mask id="${key}m" maskUnits="userSpaceOnUse" x="0" y="0" width="${c.W}" height="${c.H}">${disc} fill="url(#${key})"/></mask></defs><g mask="url(#${key}m)">${open(c, act.pic, `${disc}/>`)}</g>`; };
  F.bandPlate = ({ c, x, y, w, h, a, lead, dim }) => {
    const act = c.act(a), f = dim ? c.lacquer : lead ? act.face : c.disc, i = dim ? c.quiet : c.discInk, cx = x + w / 2, cy = y + h / 2;
    return lift(c, x, y, w, h, 8) + rect(x, y, w, h, 8, f) + (a.kind === 'r8' ? text(cx, cy + 24 * CAP / 2, a.name, 24, { role: 'number', a: 'middle', c: i, alert: 1, bg: f }) : glyph(a.kind, cx, cy, h * .8, i));
  };
  // an exact place: the wings lie on its ring, as wide as the doubt in bearing. A sign that had to step aside has a stem instead, whose dot is the true place
  F.wings = ({ c, p, m: { b, r, u, beyond, discs, stem: m_stem }, a, lead, rest, dim }) => {
    if (m_stem) return ''; const d = p.arc(r, b - u, b + u), w = lead ? 5 : discs[0].d < 24 ? 3.4 : 4.4, tone = dim ? c.quiet : lead ? c.act(a).face : c.disc; if (rest) return stroke(d, tone, 2.4, 'stroke-opacity=".7"');
    return stroke(d, c.lacquer, w + 3.6, 'stroke-linecap="round" stroke-opacity=".6"') + stroke(d, tone, w, 'stroke-linecap="round"') + (beyond ? stroke(p.arc(r + 9, b - u * .7, b + u * .7), tone, 2.4) : '');
  };
  F.stem = ({ c, from, to, dim }) => { const d = `M${from.map(n1).join(' ')}L${to.map(n1).join(' ')}`; return stroke(d, c.lacquer, 5.4, 'stroke-opacity=".7"') + stroke(d, dim ? c.quiet : c.cream, 2) + `<circle cx="${n1(from[0])}" cy="${n1(from[1])}" r="3" fill="${dim ? c.quiet : c.cream}"/>`; };
  // a sign on the dial. Known: a cream button, dimmer when it is far. Leader: yellow, larger, with a second ring, so that shape says it too. ask: nobody knows which side, so a question mark stands there and not a car
  F.disc = ({ c, x, y, d, a, lead, dim, rest, ask, far }) => {
    const r = d / 2, at = `cx="${n1(x)}" cy="${n1(y)}"`, act = c.act(a), sign = (s, ink, mode) => ask ? text(x, y + r * .98 * CAP * .5 + r * .22, '?', Math.max(19, r * 1.42), { role: 'number', a: 'middle', c: ink, bg: lead ? act.face : c.disc }) : glyph(a.kind, x, y, s, ink, mode);
    if (dim) return `<circle ${at} r="${n1(r)}" fill="${c.lacquer}" fill-opacity="${rest ? .8 : 1}"/><circle ${at} r="${n1(r - 1)}" fill="none" stroke="${c.quiet}" stroke-width="1.6" ${rest ? '' : 'stroke-dasharray="3 3.4"'}/>${sign(d * .7, c.quiet, 'outline')}`;
    const shade = [2.6, 1.3].map(e => `<circle cx="${n1(x)}" cy="${n1(y + 1.5)}" r="${n1(r + e)}" fill="${c.shade}" fill-opacity="${c.shadeA * .6}"/>`).join('');
    if (!lead) return `${shade}<circle ${at} r="${n1(r)}" fill="${far ? c.far : c.disc}"/>${sign(d * .76, c.discInk)}`;
    return `${shade}<circle ${at} r="${n1(r + 1)}" fill="${c.lacquer}"/><circle ${at} r="${n1(r)}" fill="none" stroke="${act.face}" stroke-width="2.2"/><circle ${at} r="${n1(r - 3.2)}" fill="${act.face}"/>${sign(d * .66, c.discInk)}`;
  };
  // the leader's distance in the picture. joined = the ground is already there, it is one shape with the slab or the sign
  F.tag = ({ c, m: { x, y, w, h, q, s, wd, icon }, a, joined }) => {
    const act = c.act(a), base = y + h / 2 + s * CAP / 2, tx = x + 9 + (icon ? s * .86 + 6 : 0);
    return (joined ? `<g data-under opacity="0">${open(c, act.pic, box(x, y, w, h, S.tag, ''))}${box(x, y, w, h, S.tag, 'fill="#000" fill-opacity=".2"')}</g>` : lift(c, x, y, w, h, S.tag) + open(c, act.pic, box(x, y, w, h, S.tag, '')) + (c.night ? box(x + .5, y + .5, w - 1, h - 1, S.tag, `fill="none" stroke="${act.end}" stroke-opacity=".6"`) : ''))
      + (icon ? glyph(a.kind, x + 8 + s * .43, y + h / 2, s * .9, act.ink) : '') + F.number({ q, xr: tx + numberW(q, s, wd, .66), y: base, s, wd, ink: act.ink, share: .66, bg: act.bg });
  };
  // the boss: your speed where your car is. Polished, the highest step of all; its rim is the 100 ft line
  F.hub = ({ c, g, mph, dead }) => {
    const v = String(mph), s = v.length > 2 ? g.speed * .82 : g.speed, least = TH.type.least, low = least * .54, gap = g.small ? 8 : 9.5, y = g.cy + (s * CAP - gap - low) / 2 + .5, at = `cx="${g.cx}" cy="${g.cy}"`, id = `hr-${c.uid}`, t = dead ? c.quiet : c.cream;
    return `<defs><linearGradient id="${id}" x1=".25" x2=".75" y1=".067" y2=".933">${stop(0, t)}${stop(.45, t, .74)}${stop(1, t, .46)}</linearGradient></defs>`
      + `<circle ${at} r="${g.r0}" fill="url(#hb-${c.uid})" stroke="url(#${id})" stroke-width="${c.night ? 2 : 2.8}" ${dead ? 'stroke-dasharray="4 7"' : ''}/>`
      + text(g.cx, y, v, s, { role: 'speed', a: 'middle', c: c.ink, bg: c.lacquer2 }) + text(g.cx, y + gap + low, 'mph', least, { role: 'label', a: 'middle', c: c.soft, bg: c.lacquer2 });
  };

  /* ---------------- rows: the dial goes on as a stair. Every row is one step of enamel, darker the farther its alert is ---------------- */
  // band: 0 under half a mile, 1 to 2 mi, 2 beyond or at rest
  F.step = ({ c, x, y, w, h, band }) => { const id = uid('st', c), [a, b] = c.steps[band];
    return open(c, 'step', box(x, y, w, h, 0, '')) + `<defs>${down(id, y, y + h, stop(0, c.lacquer, a) + stop(.5, c.lacquer, (a * 1.6 + b) / 2.6) + stop(1, c.lacquer, b))}<linearGradient id="${id}l">${stop(0, c.lip, c.stepLip[band])}${stop(.45, c.lip, c.stepLip[band] * .55)}${stop(1, c.lip, c.stepLip[band] * .22)}</linearGradient></defs>${box(x, y, w, h, 0, `fill="url(#${id})"`)}${box(x, y, w, 1, 0, `fill="url(#${id}l)"`)}`; };
  // the light that falls from the panel on the enamel round it: close to the edge and gone after 14 dp, so that it is light and not a painted frame
  F.spill = ({ c, a, x, y, w, h, r, fall }) => c.night ? '' : Array.from({ length: 12 }, (_, i) => { const e = 14 * Math.pow(1 - i / 12, 1.6), top = fall ? fall[1] : y; return box(x - e, top - e * (fall ? .2 : 1), w + 2 * e, y + h - top + e * (fall ? 1.2 : 2), r + e, `fill="${c.act(a).face}" fill-opacity="${Math.round(c.spill * (fall ? 600 : 1000) / 12) / 1000}"`); }).join('');
  /* the leader's panel: a window into the lit dial. fall = [y, y]: above it the light has fallen off to a dark tone of the same enamel, there the writing is cream; below it full light, there it is dark.
   * Night: no window and no edge, only an ember behind the number (glow = its middle) */
  F.panel = ({ c, a, at, x, y, w, h, r = S.plate, fall, glow, from = [x + 30, y + h / 2] }) => { const act = c.act(a), shape = box(x, y, w, h, r, ''), id = uid('g', c);
    if (c.night) { const [gx, gy, rx, ry] = glow; return `<g data-open="${from.map(n1)},${n1(w * 1.2)}"><defs><radialGradient id="${id}">${stop(0, act.ember, 1)}${stop(.4, act.ember, .62)}${stop(.72, act.ember, .2)}${stop(1, act.ember, 0)}</radialGradient></defs><ellipse cx="${n1(gx)}" cy="${n1(gy)}" rx="${n1(rx)}" ry="${n1(ry)}" fill="url(#${id})"/></g>`; }
    // from the top: the green of the dial, then the light comes up through dark gold to full yellow. The strokes of the enamel run through all of it
    const o = q => (fall[0] + (fall[1] - fall[0]) * q - y) / h, dark = fall ? `<defs>${down(id, y, y + h, stop(0, act.deeper, .97) + stop(o(0) * .55, act.deeper, .95) + [.93, .85, .74, .6, .45, .3, .16, .06, 0].map((a, i) => stop(o(i / 8), i < 3 ? act.deep : act.mid, a)).join(''))}${down(id + 's', y, fall[1], stop(0, '#fff', .55) + stop(.4, '#fff', .32) + stop(.8, '#fff', .08) + stop(1, '#fff', 0))}<mask id="${id}m" maskUnits="userSpaceOnUse" x="${n1(x)}" y="${n1(y)}" width="${n1(w)}" height="${n1(h)}">${box(x, y, w, fall[1] - y, 0, `fill="url(#${id}s)"`)}</mask></defs>${box(x, y, w, h, r, `fill="url(#${id})"`)}<g mask="url(#${id}m)">${open(c, 'step', shape, at)}</g>` : '';
    return lift(c, x, y, w, h, r) + `<g data-under opacity="0">${open(c, act.pic, shape, at)}${box(x, y, w, h, r, 'fill="#000" fill-opacity=".2"')}</g><g data-open="${from.map(n1)},${n1(Math.hypot(w, h))}">${open(c, act.pic, shape, at)}</g>` + dark + rim(c, x, y, w, h, r, '#fff8d8', fall ? .5 : .9, .1); };
  // the road through the rows: the same polished lacquer and painted edges as the big one. Every sign stands on it in the order of the drive
  const strip = (c, x, y0, y1, up, dn) => { const id = uid('l', c), H = y1 - y0, half = S.lane / 2, k = c.night ? .45 : .8, grad = (n, t, a) => down(n + id, y0, y1, stop(0, t, up ? 0 : a) + stop(.35, t, a) + stop(.65, t, a) + stop(1, t, dn ? 0 : a));
    return `<defs>${grad('e', c.cream, k)}${grad('b', c.lacquer, .92)}${grad('s', c.cream, c.night ? .03 : .075)}</defs>${box(x - half, y0, 2 * half, H + .4, 0, `fill="url(#b${id})"`)}${box(x - half * .46, y0, half * .92, H + .4, 0, `fill="url(#s${id})"`)}${[-half, half - 1.4].map(o => box(x + o, y0, 1.4, H + .4, 0, `fill="url(#e${id})"`)).join('')}`; };
  F.lane = ({ c, h, sx, last, first, end, cut, dash }) => strip(c, sx, 0, h, first, last || end || cut) + (dash ? box(sx - .9, -5.5, 1.8, 11, .9, `fill="${c.cream}" fill-opacity="${c.night ? .4 : .7}"`) : '');
  F.row = r => {
    const { c, a, at, ink, bg, track, plate } = r, act = c.act(a), fall = plate?.fall, top = fall && !c.night ? { ink: c.ink, bg: act.deep } : { ink, bg }, t = (o, f) => text(o.x, o.y, o.t, o.s, { ...o, c: o.role === 'word' && f.ink === c.ink && !fall ? c.soft : o.role === 'name' && !plate && !r.rest ? c.name : f.ink, bg: f.bg, alert: 1 });
    return (plate ? F.panel({ c, a, at, ...plate, from: [r.sign.x + r.sign.d / 2, r.sign.y + r.sign.d / 2] }) : '')
      + F.sign({ c, a, ...r.sign, ink: fall ? top.ink : ink, dim: r.dim, lead: r.lead && !fall, lit: !!plate }) + r.name.map(o => t(o, top)).join('')
      + r.line.map(q => { const f = r.solo ? { ink, bg } : top; return q.fast ? F.fast({ ...q, ...(fall && !r.solo && !c.night ? { ink: act.face, bg: c.discInk } : f) }) : q.k ? F.trend({ ...q, m: q.y - q.s * CAP / 2, ink: f.ink, off: plate ? track : c.line }) : t(q, f); }).join('')
      + (r.number ? F.number({ ...r.number, ink: plate ? ink : r.dim ? ink : c.num, bg, ghost: r.number.hollow ? c.ghost : null }) : '') + (r.sure ? t(r.sure, { ink, bg }) : '') + (r.undo ? F.undo({ c, ...r.undo }) : '');
  };
  // pictogram in a polished well, the direction on its rim: a pointer when known, an arc as wide as the doubt, two arcs for either side, a fine dotted ring for unknown
  F.sign = ({ c, a, x, y, d, ink, dim, lead, lit }) => {
    const m = d / 2, th = Math.max(5.2, d * .1), r = m - th / 2 - .5, act = c.act(a), pt = (b, q) => [m + q * Math.sin(rad(b)), m - q * Math.cos(rad(b))].map(n1).join(' '), arc = (b, q) => `M${pt(b, r)}A${n1(r)} ${n1(r)} 0 ${q - b > 180 ? 1 : 0} 1 ${pt(q, r)}`;
    const where = doubt(a), edge = lead ? ink : lit ? act.end : c.rim, well = `<circle cx="${m}" cy="${m}" r="${n1(m)}" fill="${lead ? act.well : `url(#hb-${c.uid})`}"/><circle cx="${m}" cy="${m}" r="${n1(m - .6)}" fill="none" stroke="${edge}" stroke-opacity="${lead ? .3 : lit ? .5 : .9}" stroke-width="1.2"/>`; let rimmed;
    if (!where) { const b = a.bearing, w = 27, q = r - th * .1; rimmed = `<path d="M${pt(b - w, q)}L${pt(b, m + d * .13)}L${pt(b + w, q)}A${n1(r)} ${n1(r)} 0 0 0 ${pt(b - w, q)}Z" fill="${ink}" stroke="${lead ? act.bg : c.lacquer}" stroke-width="4.5" paint-order="stroke" stroke-linejoin="round"/>`; }
    else if (a.rel === 'unknown') { const n = Math.round(d * .34), R = r - .5; rimmed = Array.from({ length: n }, (_, i) => { const q = rad(i * 360 / n); return `<circle cx="${n1(m + R * Math.sin(q))}" cy="${n1(m - R * Math.cos(q))}" r="${n1(Math.max(1.5, d * .02))}" fill="${ink}"/>`; }).join(''); }
    else rimmed = where.map(([b, u]) => stroke(arc(b - u, b + u), ink, th, a.silentS ? 'stroke-dasharray="3 4"' : '')).join('');
    return `<g transform="translate(${n1(x)} ${n1(y)})">${well}${rimmed}${glyph(a.kind, m, m, d * .57, ink, dim ? 'outline' : 'solid')}</g>`;
  };
  // the bar is you. closer: a full arrow that lands on it. away: a thin one that leaves it. up: the thing is behind, so the arrow runs the other way on the screen
  const old = F.trend; F.trend = o => { const { k, x, m, s, up, ink } = o; if (k !== 'closer' && k !== 'away') return old(o);
    const w = s * .74, c = x + w / 2, h = s * .4, e = up ? -1 : 1, Y = v => n1(m + e * v), bar = `M${n1(x + s * .04)} ${Y(h)}h${n1(w - s * .08)}`;
    if (k === 'closer') return stroke(bar, ink, s * .14) + `<path d="M${n1(c - s * .1)} ${Y(-h - s * .06)}h${n1(s * .2)}L${n1(c + s * .1)} ${Y(-s * .14)}H${n1(c + s * .33)}L${n1(c)} ${Y(h - s * .14)}L${n1(c - s * .33)} ${Y(-s * .14)}H${n1(c - s * .1)}z" fill="${ink}"/>`;
    return stroke(bar, ink, s * .1) + stroke(`M${n1(c)} ${Y(h - s * .17)}V${Y(-h + s * .02)}M${n1(c - s * .27)} ${Y(-h + s * .3)}L${n1(c)} ${Y(-h)}L${n1(c + s * .27)} ${Y(-h + s * .3)}`, ink, s * .11); };
  const CAR = '<path d="M-6-20H6a5 5 0 0 1 5 5V15a5 5 0 0 1-5 5H-6a5 5 0 0 1-5-5V-15a5 5 0 0 1 5-5zM-8-7l2 6H6l2-6q-8-4-16 0zM-6.5 11L-8 15H8L6.5 11z" fill="currentColor" fill-rule="evenodd"/>';
  F.carLine = ({ c, h, sx, dy }) => `<g transform="translate(${n1(sx)} ${h / 2 + dy}) scale(.44)" style="color:${c.ink}">${CAR}</g>`;   // your car on the road through the rows: ahead of it above, behind it below
  F.unknownLine = ({ c, w, h }) => stroke(`M8 ${h / 2}H${w - 8}`, c.line, 1.4, 'stroke-dasharray=".1 6" stroke-linecap="round"');
  F.undo = ({ c, x, y, w, h, s, base }) => rect(x, y, w, h, 9, c.keyBg) + rim(c, x, y, w, h, 9) + text(x + w / 2, base, 'Undo', s, { role: 'key', a: 'middle', c: c.ink, bg: c.keyBg });

  /* ---------------- calm: the dial at rest ---------------- */
  F.wordsAt = g => g.keys.side ? g.cy : g.cy + (g.keys.y - g.cy) * .56;      // the middle of the words on the road; the paint of the road gives way there
  F.calm = ({ c, sc, g }) => {
    const low = [sc.soundOff ? 'Sound off' : 'Sound on', ...(sc.road ? [sc.road] : [])];
    if (g.keys.side) { const x = g.rows[0] + 6, s = g.small ? 42 : 50; return text(x - 2, g.cy + 2, 'Listening', s, { role: 'calm', c: c.ink }) + low.reverse().map((t, i) => text(x, g.cy + 38 + i * 31, t, 24, { c: c.soft })).join(''); }
    const k = g.small ? .8 : 1, y = F.wordsAt(g), bg = c.lacquer2; return text(g.cx, y - 2 * k, 'Listening', 50 * k, { role: 'calm', a: 'middle', c: c.ink, bg }) + low.map((t, i) => text(g.cx, y + 34 * k + i * 30, t, 23, { a: 'middle', c: c.soft, bg })).join('');
  };

  /* ---------------- head line: black on white is the plate that states a rule ---------------- */
  F.flag = ({ c, x, y, w, t, s }) => rect(x, y - s * CAP - 6, w, s * CAP + 12, 8, c.plate) + text(x + w / 2, y, t, s, { role: 'name', a: 'middle', c: c.plateInk, bg: c.plate });
  F.deaf = ({ c, x, y, w, h, title, text: t }) => { const o = { c: c.plateInk, alert: 1, bg: c.plate };
    return lift(c, x, y, w, h, 16) + rect(x, y, w, h, 16, c.plate) + glyph('bluetoothoff', x + 29, y + h / 2, 30, c.plateInk) + text(x + 55, y + 21, title, 22, { ...o, role: 'name' }) + text(x + 55, y + 39.5, t, 19, { ...o, role: 'sure' }); };

  /* ---------------- keys: one plate of polished lacquer, cut by fine lines. Only the key that acts on an alert is raised, in lit enamel ---------------- */
  F.keyPlate = ({ c, x, y, w, h, side, cuts }) => { const id = uid('kp', c), r = S.key;
    return lift(c, x, y, w, h, r, .8) + box(x, y, w, h, r, `fill="${c.restBg}"`) + open(c, 'step', box(x, y, w, h, r, ''), [0, 0], 'opacity=".3"') + `<defs>${down(id, y, y + h, stop(0, c.lacquer, 0) + stop(1, c.lacquer, .42))}</defs>` + box(x, y, w, h, r, `fill="url(#${id})"`) + rim(c, x, y, w, h, r)
      + cuts.map(v => side ? box(x + 12, v - 1, w - 24, 1, 0, `fill="${c.shade}" fill-opacity=".8"`) + box(x + 12, v, w - 24, 1, 0, `fill="${c.edge}" fill-opacity="${c.cutA}"`) : box(v - 1, y + 14, 1, h - 28, 0, `fill="${c.shade}" fill-opacity=".8"`) + box(v, y + 14, 1, h - 28, 0, `fill="${c.edge}" fill-opacity="${c.cutA}"`)).join(''); };
  F.key = ({ c, x, y, w, h, r = S.key - 4, tone = 'key', name, fill = 0, edge, parts, own }) => {
    const up = tone === 'keyMain', bg = up ? c.mainBg : own ? c.keyBg : c.restBg, X = x + 4, Y = y + 4, W = w - 8, H = h - 8;
    const body = up ? lift(c, X, Y, W, H, r, .6) + box(X, Y, W, H, r, `fill="${bg}"`) + open(c, 'step', box(X, Y, W, H, r, '')) + rim(c, X, Y, W, H, r) + (edge ? box(X + 1.3, Y + 1.3, W - 2.6, H - 2.6, r - 1.3, `fill="none" stroke="${c.cream}" stroke-width="2.6"`) : '') : own ? open(c, 'step', box(x, y, w, h, 0, ''), [0, 0], 'opacity=".5"') : '';
    return `<g data-touch="${esc(name)}" role="button" aria-label="${esc(name)}">${box(x, y, w, h, 0, 'fill="transparent"')}${body}${fill ? rect(X + 16, Y + H - 7, (W - 32) * fill, 3, 1.5, c.cream) : ''}${parts.replace(/data-bg="[^"]*"/g, `data-bg="${bg}"`)}</g>`;
  };
  const lines = (cx, cy, list, s, c, max) => { const step = s * 1.1, y0 = cy - ((list.length - 1) * step - s * CAP) / 2; return list.map((t, i) => { const f = fit(t, s, 'key', max); return text(cx, y0 + i * step, t, f.s, { role: 'key', wd: f.wd, a: 'middle', c }); }).join(''); };
  F.keySign = ({ c, a, kind, x, y, s, ink, lead }) => glyph(kind, x, y, s * 1.08, lead ? c.act(a).face : ink);
  F.allKey = ({ c, x, y, w, h, off, rest }) => F.key({ c, x, y, w, h, tone: off ? 'keyMain' : 'key', edge: off, name: off ? 'All muted, bring sound back' : 'Mute all', parts: lines(x + w / 2, y + h / 2, off ? ['All', 'muted'] : w < 78 ? ['Mute', 'all'] : ['Mute all'], 20, rest ? c.quiet : c.ink, w - 20) });
  // Stop carries the square of every recorder beside its word: another kind of key than Mute, and not a menu
  F.stopKey = ({ c, x, y, w, h, rest }) => { const ink = rest ? c.quiet : c.ink, s = w < 68 ? 19 : 20, k = w < 68 ? 0 : 11, tw = width('Stop', s, 'key'), x0 = x + (w - tw - (k ? k + 6 : 0)) / 2; return F.key({ c, x, y, w, h, name: 'Stop', parts: (k ? rect(x0, y + h / 2 - k / 2, k, k, 2, ink) : '') + text(x0 + (k ? k + 6 : 0), y + h / 2 + s * CAP / 2, 'Stop', s, { role: 'key', c: ink }) }); };
  F.menuKey = ({ c, x, y, w, h, rest }) => F.key({ c, x, y, w, h, name: 'Menu', parts: stroke([-7.5, 0, 7.5].map(v => `M${n1(x + w / 2 - 11)} ${n1(y + h / 2 + v)}h22`).join(''), rest ? c.quiet : c.ink, 2.8, 'stroke-linecap="round"') });
  F.saveKey = ({ c, x, y, w, h }) => F.key({ c, x, y, w, h, name: 'Save signals', parts: lines(x + w / 2, y + h / 2, ['Save', 'signals'], 19, c.ink, w - 8) });

  /* ---------------- parked: the lamp is off, one large key where the car is, one plate with three keys below ---------------- */
  F.parked = ({ c, sc, g, p }) => {
    const { cx, cy, small } = g, side = !!g.keys.side, [x, Y, w, H] = g.rows, r = Math.min(p.R(300) + 14, 92), s = small ? 26 : 36, y = Y + (small ? 0 : 6), sub = fit(sc.text ?? '', 20, 'word', w - 12), id = `ps-${c.uid}`;
    const start = `<g data-touch="Start listening" role="button" aria-label="Start listening">${[14, 9, 5, 2].map(e => `<circle cx="${cx}" cy="${cy + 6}" r="${n1(r + e)}" fill="${c.shade}" fill-opacity="${c.shadeA * .34}"/>`).join('')}`
      + `<defs><linearGradient id="${id}" x1=".25" x2=".75" y1=".067" y2=".933">${stop(0, c.lip, .95)}${stop(.3, c.edge, .4)}${stop(1, c.edge, .2)}</linearGradient><radialGradient id="${id}b" cx=".38" cy=".14" r=".95">${stop(0, '#0f5f45')}${stop(1, '#043123')}</radialGradient></defs><circle cx="${cx}" cy="${cy}" r="${n1(r)}" fill="url(#${id}b)" stroke="url(#${id})" stroke-width="1.6"/>`
      + `${glyph('start', cx + 3, cy - r * .2, r * .74, c.cream)}${text(cx, cy + r * .56, 'Start', Math.round(r * .32), { role: 'key', a: 'middle', c: c.ink, bg: '#0c553d' })}</g>`;
    // upright: the words centred under the large key as in calm, the keys at the foot where Mute and Stop will be
    const foot = side ? Y + H : g.keys.y + g.keys.h, kh = side ? Math.min(86, (foot - y - s - (small ? 34 : 56)) / 3) : small ? 56 : 76, y0 = foot - 3 * kh, my = (Y + y0) / 2, u = small ? .74 : 1;
    const item = ([t, icon], i) => { const top = y0 + i * kh, m = top + kh / 2; return F.key({ c, x, y: top, w, h: kh, tone: 'key', name: t,
      parts: glyph(icon, x + 34, m, 30, c.cream) + text(x + 64, m + 25 * CAP / 2, t, 25, { role: 'key', c: c.ink }) + stroke(`M${x + w - 32} ${n1(m - 7)}l7 7l-7 7`, c.mark, 2.4, 'stroke-linecap="round" stroke-linejoin="round"') }); };
    const words = side ? text(x + 6, y + s, 'Not listening', s, { role: 'name', c: c.ink }) + text(x + 6, y + s + (small ? 22 : 30), sub.t, sub.s, { wd: sub.wd, c: c.soft })
      : text(cx, my + 8 * u, 'Not listening', 46 * u, { role: 'calm', a: 'middle', c: c.ink, bg: c.lacquer2 }) + text(cx, my + 42 * u, sub.t, sub.s, { wd: sub.wd, a: 'middle', c: c.soft, bg: c.lacquer2 });
    return start + words + F.keyPlate({ c, x, y: y0, w, h: 3 * kh, side: 1, cuts: [y0 + kh, y0 + 2 * kh] }) + [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']].map(item).join('');
  };
})();
