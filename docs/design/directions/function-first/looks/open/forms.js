/* PICTURE, the forms: how each part is drawn. Every form is one function that gets finished geometry and returns svg. A look replaces
 * any of them, HUD.forms.slab = m => '...', and may paint more, but not elsewhere: what a form gets has been checked against its neighbours.
 *
 * What every form gets:  c   the tones of this frame (THEME.tone.day or .night)
 *                        a   the alert, where there is one         lead   it is the leader       dim   muted, passed or gone quiet
 *                        rest   muted or passed      silent   gone quiet
 *                        p   geometry: P(r, bearing) -> [x, y], arc(r, b, q), sector(r, r2, b, q) -> path, circle(r, attributes), R(ft) -> r
 * Picture: road rings label slab ring rush trendAt frame bandPlate field around wings stem disc tag hub
 * Rows:    row (sign number line plate undo)  carLine unknownLine more        Head: head deaf flag count
 * Keys:    key muteKey allKey menuKey stopKey saveKey                         Whole screens: calm parked */
(() => {
  const F = HUD.forms, { text, width, fit, glyph, rect, n1, rad, esc, numberW, unitSize, unitRole, wave, doubt } = HUD.tools, TH = THEME, CAP = TH.cap, L = TH.line;
  const stroke = (d, c, w, more = '') => `<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" ${more}/>`;

  /* ---------------- the picture ---------------- */
  // the road under everything. y1 = where it ends, fade = it dissolves there, dashTo = end of the lane marks
  F.road = ({ c, g, p, id, y1, fade, dashTo, dead }) => {
    const y0 = p.top, a = p.half(y0), b = p.half(y1), x = g.cx, marks = [];
    for (let y = y0 + 6, len = 3.2; y + len < dashTo; y += len * 2.35, len *= 1.17) marks.push(`M${n1(x)} ${n1(y)}V${n1(y + len)}`);
    return `<defs><linearGradient id="rf-${id}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${n1(y1 - fade)}" y2="${n1(y1)}"><stop offset="0" stop-color="#fff"/><stop offset="1" stop-color="#000"/></linearGradient>
      <mask id="rm-${id}" maskUnits="userSpaceOnUse" x="0" y="0" width="${g.W}" height="${g.H}"><rect width="${g.W}" height="${g.H}" fill="url(#rf-${id})"/></mask></defs>
      <g mask="url(#rm-${id})"><path d="M${n1(x - a)} ${n1(y0)}H${n1(x + a)}L${n1(x + b)} ${n1(y1)}H${n1(x - b)}Z" fill="${c.road}"/>${stroke(marks.join(''), c.dash, 2.5)}
      ${stroke(`M${n1(x - a)} ${n1(y0)}L${n1(x - b)} ${n1(y1)}M${n1(x + a)} ${n1(y0)}L${n1(x + b)} ${n1(y1)}`, c.roadEdge, L.road, dead ? 'stroke-dasharray="4 8"' : '')}</g>`;
  };
  // range rings: quiet beside the road, a brighter gate where they cross it. Those that only reach ahead fade out at the sides. dead = the app does not hear
  F.rings = ({ c, g, p, id, dead, marks, back }) => marks.slice(1).map((ft, i) => {
    const r = p.R(ft), dash = dead ? 'stroke-dasharray="3 9"' : '', gate = y => Math.asin(Math.min(1, p.half(y) / r)) * 180 / Math.PI, up = gate(g.cy - r), down = gate(g.cy + r);
    if (ft <= back) return p.circle(r, `stroke="${c.arc}" stroke-width="${L.arc}" ${dash}`) + stroke(p.arc(r, -up, up) + p.arc(r, 180 - down, 180 + down), c.gate, L.gate, dash);
    const room = Math.min(g.cx - g.view[0], g.view[2] - g.cx) - 1, end = Math.min(88, Math.asin(Math.min(1, room / r)) * 180 / Math.PI), y = q => n1(g.cy - r * Math.cos(rad(q)));
    return `<defs><linearGradient id="ra${i}-${id}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${y(end - 22)}" y2="${y(end)}"><stop offset="0" stop-color="${c.arc}"/><stop offset="1" stop-color="${c.arc}" stop-opacity="0"/></linearGradient></defs>`
      + stroke(p.arc(r, -end, end), `url(#ra${i}-${id})`, L.arc, dash) + stroke(p.arc(r, -up, up), c.gate, L.gate, dash);
  }).join('');
  // a label breaks its ring, or stands beside it with a tick. ground = something lies under it, on = it bounds the leader's slab
  F.label = ({ c, x, y, w, h, t, wd, tick, ground, on, dead }) => (ground ? rect(x, y, w, h, 4, c.bg) : '') + (tick ? stroke(`M${tick.map(v => v.map(n1).join(' ')).join('L')}`, dead ? c.gate : c.mark, 2.5) : '')
    + text(x + w / 2, y + h - 3, t, TH.type.least, { role: 'label', wd, a: 'middle', c: on ? c.markOn : c.mark });

  // an estimate or a band. parts = [[bearing, half width]] (two: either side, held by a strap), r r2 = near and far end, best = line, open = no far end known
  F.slab = ({ c, p, m: { parts, r, r2, best, open, strap }, a, lead, rest, silent }) => {
    const end = rest || silent ? c.quiet : lead ? c.slabLeadEnd : c.slabEnd, all = f => parts.map(([b, u]) => f(b - u, b + u)).join('');
    if (silent) return stroke(all((b, q) => p.arc(r, b, q) + (open ? '' : p.arc(r2, b, q))), end, 3, 'stroke-dasharray="3 7" stroke-linecap="round"');
    const near = a.fastClosing && !rest ? L.near : L.end, u = parts[0][1];
    return `<path d="${all((b, q) => p.sector(r, r2, b, q))}" fill="${lead ? c.slabLead : c.slab}" fill-opacity=".9"/>` + stroke(all((b, q) => p.arc(r, b, q)), end, near) + (open ? '' : stroke(all((b, q) => p.arc(r2, b, q)), end, L.end))
      + (best ? stroke(all((b, q) => p.arc(best, b, q)), end, lead ? L.best : L.best - 1.5) : '') + (strap ? stroke(p.arc(p.r0 + 5, 90 + u - 2, 270 - u + 2), end, L.end) : '');
  };
  // side unknown: closed broken rings. No bearing is brighter than another
  F.ring = ({ c, p, m: { r, r2, best, open }, lead, dim }) => {
    const end = dim ? c.quiet : lead ? c.slabLeadEnd : c.slabEnd, line = (r, w) => p.circle(r, `stroke="${end}" stroke-width="${w}" stroke-dasharray="11 8"`);
    return p.circle((r + r2) / 2, `stroke="${lead ? c.slabLead : c.slab}" stroke-width="${n1(r2 - r)}" stroke-opacity=".45"`) + line(r, L.end) + (open ? '' : line(r2, L.end)) + (best ? line(best, L.best - 1) : '');
  };
  // closing fast: three arrowheads run from the near end of the slab to you. b = bearing, r = near end
  F.rush = ({ c, g, p, b, r }) => {
    const from = Math.max(r - 5, g.r0 + 22), h = (from - g.r0 - 2) / 3, wide = g.small ? 17 : 24, [t, v] = [Math.cos(rad(b)), Math.sin(rad(b))]; let d = '';
    for (let i = 0; i < 3; i++) { const w = wide * (1 - i * .14), [x, y] = p.P(from - i * h, b), [X, Y] = p.P(from - i * h - h * .9, b); d += `M${n1(x - t * w)} ${n1(y - v * w)}L${n1(X)} ${n1(Y)}L${n1(x + t * w)} ${n1(y + v * w)}`; }
    return stroke(d, c.bg, 9) + stroke(d, c.slabLeadEnd, 4.6);
  };
  // the sign of movement in the picture, turned along the line between it and you
  F.trendAt = ({ c, x, y, b, k }) => `<g transform="translate(${n1(x)} ${n1(y)}) rotate(${n1(b + 90)})">${F.trend({ k, x: -8, m: 0, s: 16, ink: c.ink, halo: c.bg })}</g>`;
  // no distance: the frame outside the scale lights up on that side
  F.frame = ({ c, m, lead, dim }) => stroke(m.paths.join(''), dim ? c.quiet : lead ? c.slabLeadEnd : c.frame, L.frame + (lead ? 2 : 0), 'stroke-linejoin="round"');
  // no distance and no side: a broken band round the car, as on the rim of its row sign, in a soft field that has no edge at any distance
  F.field = ({ c, g, id }) => {
    const r = g.view[3] - g.cy;
    return `<defs><radialGradient id="fd-${id}" gradientUnits="userSpaceOnUse" cx="${g.cx}" cy="${g.cy}" r="${r}"><stop offset=".2" stop-color="${c.field}"/><stop offset="1" stop-color="${c.field}" stop-opacity="0"/></radialGradient></defs>`
      + `<circle cx="${g.cx}" cy="${g.cy}" r="${r}" fill="url(#fd-${id})"/>`;
  };
  F.around = ({ c, p, lead, dim }) => {
    const r = p.r0 + 9, part = 2 * Math.PI * r / 12, tone = dim ? c.quiet : lead ? c.slabLeadEnd : c.slabEnd;
    return p.circle(r, `stroke="${c.bg}" stroke-width="16"`) + p.circle(r, `stroke="${tone}" stroke-width="9" stroke-dasharray="${n1(part * .6)} ${n1(part * .4)}" stroke-dashoffset="${n1(part * .3)}"`);
  };
  // the band (Ka, K) or the pictogram of an alert without distance, set into the frame
  F.bandPlate = ({ c, x, y, w, h, a, lead, dim }) => {
    const f = dim ? c.bg : lead ? c.lead : c.disc, i = dim ? c.quiet : lead ? c.leadInk : c.discInk, cx = x + w / 2, cy = y + h / 2;
    return rect(x - 4, y - 4, w + 8, h + 8, 11, c.bg) + rect(x, y, w, h, 8, f)
      + (a.kind === 'r8' ? text(cx, cy + 24 * CAP / 2, a.name, 24, { role: 'number', a: 'middle', c: i, alert: 1, bg: f }) : glyph(a.kind, cx, cy, h * .8, i));
  };
  // an exact place: sign and wings are one body. The wings lie on its ring and are as wide as the doubt in bearing. beyond = farther than the picture reaches
  F.wings = ({ c, p, m: { b, r, u, beyond }, lead, rest, dim }) => {
    const d = p.arc(r, b - u, b + u), w = L.bar + (lead ? 1 : 0), tone = dim ? c.quiet : lead ? c.lead : c.disc; if (rest) return stroke(d, tone, 3.5);
    return stroke(p.arc(r, b - u - 150 / r, b + u + 150 / r), c.bg, w + 2 * L.gap) + stroke(d, tone, w) + (beyond ? stroke(p.arc(r + 10, b - u * .7, b + u * .7), tone, 3) : '');
  };
  F.stem = ({ c, from, to, dim }) => { const d = `M${from.map(n1).join(' ')}L${to.map(n1).join(' ')}`; return stroke(d, c.bg, L.stem + 5) + stroke(d, dim ? c.quiet : c.ink, L.stem); };
  // the pictogram in the picture. body = it grows out of its wings, without a gap
  F.disc = ({ c, x, y, d, a, lead, dim, rest, body }) => {
    const r = d / 2, ink = dim ? c.quiet : lead ? c.leadInk : c.discInk, at = `cx="${n1(x)}" cy="${n1(y)}"`;
    return `<circle ${at} r="${n1(r + (dim || body ? 0 : 3))}" fill="${rest ? c.slab : c.bg}"/>`
      + (dim ? `<circle ${at} r="${n1(r - 1.2)}" fill="none" stroke="${c.quiet}" stroke-width="2.2"/>` : `<circle ${at} r="${n1(r)}" fill="${lead ? c.lead : c.disc}"/>`) + glyph(a.kind, x, y, d * .72, ink, dim ? 'outline' : 'solid');
  };
  // the leader's distance in the picture. link = the best-guess line runs on into it, icon = the pictogram had no room in the slab
  F.tag = ({ c, m: { x, y, w, h, q, s, wd, icon, link }, a }) => {
    const line = link && `M${link.map(v => v.map(n1).join(' ')).join('L')}`, base = y + h / 2 + s * CAP / 2, tx = x + 9 + (icon ? s * .86 + 6 : 0);
    return rect(x - 3, y - 3, w + 6, h + 6, TH.shape.tag + 3, c.bg) + (link ? stroke(line, c.bg, L.best + 6) + stroke(line, c.lead, L.best) : '') + rect(x, y, w, h, TH.shape.tag, c.lead)
      + (icon ? glyph(a.kind, x + 8 + s * .43, y + h / 2, s * .9, c.leadInk) : '') + F.number({ q, xr: tx + numberW(q, s, wd, .66), y: base, s, wd, ink: c.leadInk, share: .66, bg: c.lead });
  };
  // the hub: your speed where your car is; its rim is the 100 ft line, the nose shows where ahead is
  F.hub = ({ c, g, mph, dead }) => {
    const v = String(mph), s = v.length > 2 ? g.speed * .84 : g.speed, least = TH.type.least, low = least * .53, gap = g.small ? 9.5 : 11, y = g.cy + (s * CAP - gap - low) / 2 + 3, rim = dead ? c.line : c.soft, n = g.cy - g.r0;
    return `<circle cx="${g.cx}" cy="${g.cy}" r="${g.r0}" fill="${c.bg}" stroke="${rim}" stroke-width="${L.hub}" ${dead ? 'stroke-dasharray="4 7"' : ''}/><path d="M${g.cx - 7} ${n + 10}L${g.cx} ${n + 1}L${g.cx + 7} ${n + 10}Z" fill="${rim}"/>`
      + text(g.cx, y, v, s, { role: 'speed', a: 'middle', c: c.ink, bg: c.bg }) + text(g.cx, y + gap + low, 'mph', least, { role: 'label', a: 'middle', c: c.soft, bg: c.bg });
  };

  /* ---------------- rows ---------------- */
  // one row out of its seats: plate, sign, name, direction and movement, number, certainty (or Undo)
  F.row = r => { const { ink, bg, track } = r, t = o => text(o.x, o.y, o.t, o.s, { ...o, c: ink, alert: 1 });
    return (r.plate ? F.plate({ c: r.c, ...r.plate }) : '') + F.sign({ a: r.a, ...r.sign, ink, bg, track, dim: r.dim }) + r.name.map(t).join('') + r.line.map(q => q.fast ? F.fast({ ...q, ink, bg }) : q.k ? F.trend({ ...q, m: q.y - q.s * CAP / 2, ink, off: track }) : t(q)).join('')
      + F.number({ ...r.number, ink, ghost: r.number.hollow ? r.c.ghost : null }) + (r.sure ? t(r.sure) : '') + (r.undo ? F.undo({ c: r.c, ...r.undo }) : ''); };
  F.plate = ({ c, x, y, w, h }) => rect(x, y, w, h, TH.shape.plate, c.lead);
  // Undo in the seat of the certainty; the whole row is its target
  F.undo = ({ c, x, y, w, h, s, base }) => rect(x, y, w, h, 8, c.keyMain) + text(x + w / 2, base, 'Undo', s, { role: 'key', a: 'middle', c: c.ink, bg: c.keyMain });
  // pictogram in a ring, the direction on its rim: pointer = known, arc = as wide as the doubt, two arcs = either side, broken ring = unknown
  F.sign = ({ a, x, y, d, ink, track, bg, dim }) => {
    const m = d / 2, th = Math.max(5.5, d * .105), r = m - th / 2 - 1, at = (b, q) => [m + q * Math.sin(rad(b)), m - q * Math.cos(rad(b))].map(n1).join(' '), arc = (b, q) => `M${at(b, r)}A${n1(r)} ${n1(r)} 0 ${q - b > 180 ? 1 : 0} 1 ${at(q, r)}`;
    const where = doubt(a), ring = `<circle cx="${m}" cy="${m}" r="${n1(r)}" fill="none" stroke="${track}" stroke-width="${L.ring}"/>`; let rim;
    if (!where) { const b = a.bearing, w = 21, q = r - th * .2; rim = `<path d="M${at(b - w, q)}L${at(b, m + d * .085)}L${at(b + w, q)}A${n1(r)} ${n1(r)} 0 0 0 ${at(b - w, q)}Z" fill="${ink}" stroke="${bg}" stroke-width="6" paint-order="stroke" stroke-linejoin="round"/>`; }
    else if (a.rel === 'unknown') rim = stroke(Array.from({ length: 10 }, (_, i) => arc(i * 36 - 10, i * 36 + 10)).join(''), ink, n1(th));
    else rim = where.map(([b, u]) => stroke(arc(b - u, b + u), bg, n1(th + 4)) + stroke(arc(b - u + 1, b + u - 1), ink, n1(th), a.silentS ? 'stroke-dasharray="3 4"' : '')).join('');
    return `<g transform="translate(${n1(x)} ${n1(y)})">${ring}${rim}${glyph(a.kind, m, m, d * (where ? .56 : .52), ink, dim ? 'outline' : 'solid')}</g>`;
  };
  // the distance, right-aligned at xr. ghost = gone quiet: outlined, no longer live
  F.number = ({ q, xr, y, s, wd, ink, ghost, share, bg }) => {
    if (ghost) s *= .94; const more = { role: 'number', c: ink, alert: 1, hollow: ghost, bg }, u = unitSize(s, share); let x = xr - numberW(q, s, wd, share) - (ghost ? s * .05 * q.num.length : 0), o = '';
    if (q.pre) { o += text(x, y - s * .06, '~', wave(s), more); x += width('~', wave(s), 'number') + 1; }
    return o + text(x, y, q.num, s, { ...more, wd }) + (q.unit ? text(xr, y, q.unit, u, { role: unitRole(q.unit), a: 'end', c: ink, alert: 1, bg }) : '');
  };
  // signs of movement. x = left edge, m = middle line, s = size of the text beside it. closer: chevrons that meet, away: that part
  F.trend = ({ k, x, m, s, n = 0, ink, off, halo }) => {
    const h = s * .4, v = s * .34, g = s * .13, c = x + s * .5, w = n1(s * .17);
    if (k === 'bars') return Array.from({ length: 8 }, (_, i) => { const b = s * 1.9 / 8, t = s * CAP * (.3 + .7 * i / 7); return rect(x + i * b, m + s * CAP / 2 - t, b - 1.4, t, .8, i < n ? ink : off); }).join('');
    if (k === 'circle') { const r = s * .36, cx = x + s * .45; return stroke(`M${n1(cx + r * .8)} ${n1(m - r * .6)}A${n1(r)} ${n1(r)} 0 1 0 ${n1(cx + r * .96)} ${n1(m + r * .28)}`, ink, n1(s * .13)) + `<path d="M${n1(cx + r * 1.4)} ${n1(m - r * 1.45)}v${n1(s * .42)}h${n1(-s * .42)}z" fill="${ink}"/>`; }
    if (k === 'mute') return glyph('soundoff', x + s * .5, m, s * 1.05, ink);
    if (k === 'steady') return stroke(`M${n1(x)} ${n1(m - s * .19)}h${n1(s * .82)}M${n1(x)} ${n1(m + s * .19)}h${n1(s * .82)}`, ink, w);
    const e = k === 'closer' ? 1 : -1, near = e > 0 ? g : g + v, far = e > 0 ? g + v : g, d = [-1, 1].map(q => `M${n1(c + q * far)} ${n1(m - h)}L${n1(c + q * near)} ${n1(m)}L${n1(c + q * far)} ${n1(m + h)}`).join('');
    return (halo ? stroke(d, halo, n1(s * .17 + 5)) : '') + stroke(d, ink, w, 'stroke-linejoin="miter"');
  };
  // closing fast: a plate in the opposite tone, three chevrons in a row
  F.fast = ({ fast, x, y, s, w, wd, ink, bg }) => {
    const m = y - s * CAP / 2, h = s * (s > 24 ? 1.36 : 1.12), d = [0, 1, 2].map(i => `M${n1(x + s * (.42 + i * .38))} ${n1(m - s * .36)}l${n1(s * .32)} ${n1(s * .36)}l${n1(-s * .32)} ${n1(s * .36)}`).join('');
    return rect(x, m - h / 2, w, h, 6, ink) + stroke(d, bg, n1(s * .16)) + text(x + s * 1.72, y, fast, s, { role: 'key', wd, c: bg, alert: 1, bg: ink });
  };
  // the line between ahead and behind, with the little car
  const CAR = '<path d="M-6-20H6a5 5 0 0 1 5 5V15a5 5 0 0 1-5 5H-6a5 5 0 0 1-5-5V-15a5 5 0 0 1 5-5zM-8-7l2 6H6l2-6q-8-4-16 0zM-6.5 11L-8 15H8L6.5 11z" fill="currentColor" fill-rule="evenodd"/>';
  F.carLine = ({ c, w, h }) => stroke(`M4 ${h / 2}H${n1(w / 2 - 13)}M${n1(w / 2 + 13)} ${h / 2}H${n1(w - 4)}`, c.line, L.car) + `<g transform="translate(${n1(w / 2)} ${h / 2}) scale(.34)" style="color:${c.soft}">${CAR}</g>`;
  F.unknownLine = ({ c, w, h }) => stroke(`M4 ${h / 2}H${w - 4}`, c.line, L.car, 'stroke-dasharray="5 6"');   // below it: alerts of unknown side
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
  F.flag = ({ c, x, y, w, t, s }) => rect(x, y - s * CAP - 6, w, s * CAP + 12, 7, c.lead) + text(x + w / 2, y, t, s, { role: 'name', a: 'middle', c: c.leadInk, bg: c.lead });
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
  F.deaf = ({ c, x, y, w, h, title, text: t }) => { const o = { c: c.leadInk, alert: 1, bg: c.lead };
    return rect(x, y, w, h, 13, c.lead) + glyph('bluetoothoff', x + 28, y + h / 2, 32, c.leadInk) + text(x + 54, y + 20.5, title, 22, { ...o, role: 'name' }) + text(x + 54, y + 39.5, t, 19, { ...o, role: 'sure' }); };

  /* ---------------- keys ---------------- */
  // the body of a key: one flat shape. r = radius or four radii, fill 0..1 = the change that is on its way, edge = pressed
  F.key = ({ c, x, y, w, h, r, tone = 'key', name, fill = 0, edge, parts }) => {
    const [a, b, d, e] = Array.isArray(r) ? r : [r, r, r, r];
    const body = (i, A = a - i, B = b - i, D = d - i, E = e - i, X = x + i, Y = y + i, R = x + w - i, U = y + h - i) =>
      `M${n1(X + A)} ${n1(Y)}H${n1(R - B)}q${B} 0 ${B} ${B}V${n1(U - D)}q0 ${D} ${-D} ${D}H${n1(X + E)}q${-E} 0 ${-E} ${-E}V${n1(Y + A)}q0 ${-A} ${A} ${-A}Z`;
    return `<g data-touch="${esc(name)}" role="button" aria-label="${esc(name)}"><path d="${body(0)}" fill="${c[tone]}"/>`
      + `${fill ? rect(x + 20, y + h - 9, (w - 40) * fill, 4, 2, c.keyFill) : ''}${edge ? stroke(body(1.5), c.keyEdge, 3) : ''}${parts}</g>`;
  };
  const lines = (cx, cy, list, s, c, role = 'key', max = 999) => {
    const step = s * 1.12, y0 = cy - ((list.length - 1) * step - s * CAP) / 2;
    return list.map((t, i) => { const f = fit(t, s, role, max); return text(cx, y0 + i * step, t, f.s, { role, wd: f.wd, a: 'middle', c }); }).join('');
  };
  // Mute with sign and name of its target. on = there is something to mute; muted = just done; pend = its target is about to change
  F.keySign = ({ kind, x, y, s, ink }) => glyph(kind, x, y, s, ink);
  F.muteKey = ({ c, x, y, w, h, r, side, small, a, on, muted, names, pend, lead }) => {
    const ink = on ? c.ink : c.quiet, word = muted ? 'Muted' : 'Mute', kind = muted ? 'soundoff' : a?.kind, cy = y + h / 2, cx = x + w / 2;
    const body = parts => F.key({ c, x, y, w, h, r, tone: on ? 'keyMain' : 'keyRest', name: `${word} ${names[0]}`, fill: pend, parts });
    const middle = (Y, t, s, role) => { const f = fit(t, s, role, w - (side ? 20 : 10)); return text(cx, Y, t, f.s, { role, wd: f.wd, a: 'middle', c: ink }); };
    if (side) {                                                              // a column: sign, word, name below each other
      const list = (small ? names.at(-1) : names[0]).split(/, | (?=\S+$)/).slice(0, 3), ic = a ? (small ? 28 : 36) : 0, s = small ? 21 : 24, up = ic ? ic + 10 : 0, y0 = y + (h - up - s * CAP - list.length * 20) / 2, base = y0 + up + s * CAP;
      return body((ic ? F.keySign({ c, a, kind, x: cx, y: y0 + ic / 2, s: ic, ink, lead }) : '') + middle(base, word, s, 'key') + list.map((t, i) => middle(base + 20 * (i + 1), t, 19, 'word')).join(''));
    }
    if (w < 100) return body(middle(cy - 4, word, 22, 'key') + middle(cy + 19 * CAP + 6, names.at(-1), 19, 'word'));
    const tight = w < 150, ic = a ? (tight ? 26 : 31) : 0, pad = tight ? 11 : 13, tx = x + pad + (ic ? ic + 8 : 7), room = x + w - 11 - tx, sign = ic ? F.keySign({ c, a, kind, x: x + pad + ic / 2, y: cy, s: ic, ink, lead }) : '';
    const left = (Y, t, s, role) => { const f = fit(t, s, role, room); return text(tx, Y, t, f.s, { role, wd: f.wd, c: ink }); };
    const fits = names.find(v => width(v, 19, 'word', 66) <= room), twin = names[0].split(', ');
    if (twin.length > 1 && fits !== names[0]) return body(sign + left(cy - 13, word, 22, 'key') + left(cy + 6, twin[0], 19, 'word') + left(cy + 26, twin[1], 19, 'word'));   // two of a kind: name and side
    return body(sign + left(cy - 4, word, 24, 'key') + left(cy + 19 * CAP + 6, fits ?? names.at(-1), 19, 'word'));
  };
  // everything silent: the key is pressed and says so; the loud plate stands in the head line, only once
  F.allKey = ({ c, x, y, w, h, r, off, rest, small }) => {
    const cx = x + w / 2, cy = y + h / 2, tall = h > 62;
    const parts = off ? (tall ? glyph('soundoff', cx, cy - 21, 20, c.ink) : '') + lines(cx, cy + (tall ? 8.5 : 0), ['All', 'muted'], small ? 19 : 20, c.ink, 'key', w - 8) : lines(cx, cy, ['Mute', 'all'], 20, rest ? c.quiet : c.ink);
    return F.key({ c, x, y, w, h, r, tone: off ? 'keyMain' : rest ? 'keyRest' : 'key', edge: off, name: off ? 'All muted, bring sound back' : 'Mute all', parts });
  };
  F.menuKey = ({ c, x, y, w, h, r, rest }) => {
    const d = [-9, 0, 9].map(v => `M${n1(x + w / 2 - 13)} ${n1(y + h / 2 + v)}h26`).join('');
    return F.key({ c, x, y, w, h, r, tone: rest ? 'keyRest' : 'key', name: 'Menu', parts: stroke(d, rest ? c.quiet : c.ink, 3.4, 'stroke-linecap="round"') });
  };
  F.stopKey = ({ c, x, y, w, h, r, rest }) => F.key({ c, x, y, w, h, r, tone: rest ? 'keyRest' : 'key', name: 'Stop', parts: lines(x + w / 2, y + h / 2, ['Stop'], 21, rest ? c.quiet : c.ink, 'key', w - 8) });
  F.saveKey = ({ c, x, y, w, h, r }) => F.key({ c, x, y, w, h, r, name: 'Save signals', parts: lines(x + w / 2, y + h / 2, ['Save', 'signals'], 19, c.ink, 'key', w - 8) });

  /* ---------------- whole screens ---------------- */
  // at rest: the same instrument, one large word on the road that runs on to you
  F.calm = ({ c, sc, g }) => {
    const [x, y, , h] = g.rows, side = !!g.keys.side, s = side ? (g.small ? 48 : 60) : g.small ? 40 : 46, cx = side ? x + 6 : g.cx, a = side ? 'start' : 'middle', base = side ? g.cy : y + h * .62;
    return text(cx, base, 'Listening', s, { role: 'name', a, c: c.ink }) + [sc.soundOff ? 'Sound off' : 'Sound on', ...(sc.road ? [sc.road] : [])].map((t, i) => text(cx + (side ? 2 : 0), base + 36 + i * 30, t, 23, { a, c: c.soft })).join('');
  };
  // parked: Start where the car is, a plain list below. The seats of the driving keys stay empty, so a second tap on Stop hits nothing
  F.parked = ({ c, sc, g, p }) => {
    const { cx, cy, small } = g, side = !!g.keys.side, [x, Y, w, H] = g.rows, up = small && !side ? 16 : 0, y = Y - up, left = x + (side ? 6 : 14), r = Math.min(p.R(300) + 6, 86), button = `role="button" aria-label=`;
    const s = small ? 26 : 34, sub = fit(sc.text ?? '', 20, 'word', w - 28), y0 = y + s + (small ? 32 : 50), rh = Math.min(66, (Y + H - y0) / 3);
    const start = `<circle cx="${cx}" cy="${cy}" r="${n1(r)}" fill="${c.keySet}" stroke="${c.bg}" stroke-width="8" paint-order="stroke"/>${glyph('start', cx + 3, cy - r * .26, r * .58, c.keySetInk)}`
      + text(cx, cy + r * .5, 'Start', Math.round(r * .36), { role: 'key', a: 'middle', c: c.keySetInk, bg: c.keySet });
    const item = ([t, icon], i) => { const top = y0 + i * rh, m = top + rh / 2;
      return `<g data-touch="${t}" ${button}"${t}">${rect(x, top, w, rh, 0, 'transparent')}${stroke(`M${left} ${n1(top)}H${x + w - 14}`, c.rim, 1.2)}${glyph(icon, left + 15, m, 28, c.soft)}${text(left + 46, m + 24 * CAP / 2, t, 24, { role: 'key', c: c.ink })}</g>`; };
    return `<g data-touch="Start listening" ${button}"Start listening">${start}</g>` + text(left, y + s, 'Not listening', s, { role: 'name', c: c.ink }) + text(left, y + s + (small ? 22 : 28), sub.t, sub.s, { wd: sub.wd, c: c.soft })
      + [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']].map(item).join('');
  };
})();
