/* ROAD, the skeleton. This file = how it looks. hud.js = where everything stands and what it says.
 *
 * A look replaces this file, or parts of it, and leaves hud.js alone:
 *   THEME   every color, tone, font, size, radius, weight and gap. hud.js reads fonts, sizes and gaps from here,
 *           so a text is measured exactly as it is drawn.
 *   FORMS   one function per form. Each takes C (the screen) and one item with finished places and words, and returns SVG text.
 *           Replace a single one (FORMS.slab = (C, m) => ...) or all. Stay inside the box you get: hud.js has kept the seats free of each other.
 *
 * C = { id, w, h, land, night, t: the tones in use, road: { cx, top, bot, car, near, far, hw(y), up(ft), down(ft) }, scene }
 *     road.car = the height of the car, near and far = the road's ends in front of and behind it, hw(y) = half the width of the road at height y.
 *
 * Order of painting: back, field, road, closing, marks, links, bars, car, carline or divider, rows, head line, keys, front.
 * `back` and `front` are empty here: they are for light. What changes with an alert: marks, links, rows, head line, Mute key. All else can be cached.
 */
window.THEME = {
  name: 'skeleton, grey',
  font: { family: "'Roboto Flex', Roboto, sans-serif", cap: .711 }, // cap = height of a digit as a share of the size
  // Role: wt weight, wd width axis, min = the narrowest cut a long text may take (hud.js narrows first, then makes it smaller, never under 19),
  //       op = smallest optical size: a higher one sets the text closer (fonts without that axis ignore it).
  type: {
    num:   { wt: 660, wd: 84, min: 36, op: 144 }, tilde: { wt: 600, wd: 76, min: 40, op: 144 }, unit: { wt: 600, wd: 84, min: 60, op: 40 }, mile: { wt: 760, wd: 92, min: 70, op: 40 },
    name:  { wt: 600, wd: 84, min: 52, op: 72 }, dir:   { wt: 600, wd: 82, min: 50, op: 48 },
    trend: { wt: 700, wd: 84, min: 52, op: 36 }, sure:  { wt: 600, wd: 84, min: 50, op: 36 }, chip: { wt: 700, wd: 72, min: 56, op: 36 },
    speed: { wt: 700, wd: 82, min: 36, op: 60 }, scale: { wt: 500, wd: 70, min: 46, op: 40 }, label: { wt: 600, wd: 86, min: 56, op: 30 },
    title: { wt: 700, wd: 92, min: 58, op: 30 }, body:  { wt: 500, wd: 88, min: 58, op: 30 },
    key:   { wt: 700, wd: 90, min: 56, op: 30 }, keySub: { wt: 500, wd: 84, min: 48, op: 72 },
  },
  // Sizes in dp, one line for each kind of row. lead / other / quiet = the number of the leader, of the others, of a passed or muted one.
  size: {
    hero:  { lead: 122, other: 122, quiet: 104, name: 27, dir: 23, trend: 38, sure: 24, ring: 114 }, // one alert, upright
    panel: { lead: 150, other: 150, quiet: 110, name: 29, dir: 24, trend: 38, sure: 24, ring: 136 }, // one alert, sideways
    tall:  { lead: 92,  other: 78,  quiet: 57,  name: 25, dir: 22, trend: 27, sure: 23, ring: 86 },  // two rows, or three round the car
    slot:  { lead: 78,  other: 57,  quiet: 52,  name: 21.5, dir: 20, trend: 21, sure: 21, ring: 82 }, // the normal row
    low:   { lead: 52,  other: 44,  quiet: 40,  name: 20, dir: 19, trend: 19, sure: 19, ring: 56 },  // small phone, five alerts
    wide:  { lead: 78,  other: 62,  quiet: 50,  name: 23, dir: 22, trend: 23, sure: 22, ring: 60 },  // sideways
    wideTall: { lead: 104, other: 88, quiet: 57, name: 27, dir: 24, trend: 28, sure: 24, ring: 84 },
    silent: { slot: [33, 30], tall: [36, 32], hero: [42, 40] }, // gone quiet: 'heard 12 s ago' and the old value after it
    unit: { ft: [.29, 21], mi: [.42, 28] }, // unit = this share of the number, at least so much
    scale: 19, head: 25, zone: 24,
  },
  gap: { row: 5, margin: 8, key: 7, keyFar: 12, keyStop: 20 },
  shape: {
    row: 16, key: 24, plate: 10, chip: 7, car: [24, 12],
    curb: 2, scale: 1.75, link: 2, linkLead: 4, halo: 2, edge: 5, bracket: 5, tab: 5,
    bar: [15, 7], barLead: [18, 9], slabEnd: 3.5, guess: 4, guessLead: 6, guessOut: 3, // exact mark: width, height. guessOut = how far the best guess sticks out of its slab
  },
  tone: {
    day: {
      bg: '#000',
      road: '#181818', roadBack: '#121212', curb: '#5c5c5c', scale: '#454545', tick: '#6f6f6f', label: '#b2b2b2', field: '#4a4a4a',
      car: '#333', carInk: '#fff', carUnit: '#dedede', carRim: '#8c8c8c', you: '#fff',
      // marks on the road: the mark itself, the body of a slab, the link; for the leader, the others, the quiet ones
      mark: ['#fff', '#dcdcdc', '#8a8a8a'], slab: ['#4e4e4e', '#353535', '#242424'], link: ['#fff', '#8c8c8c', '#5c5c5c'], close: '#e2e2e2', line: '#8c8c8c',
      // rows: plate, ink, soft ink, rim of the ring, unlit part of a strength sign, chip on the plate, tab at the left edge (null = none)
      lead:  { plate: '#f6f6f6', ink: '#000', soft: '#333', rim: '#8a8a8a', off: '#c2c2c2', chip: '#000', chipInk: '#fff', tab: null },
      row:   { plate: '#1b1b1b', ink: '#fff', soft: '#c4c4c4', rim: '#707070', off: '#565656', chip: '#525252', chipInk: '#fff', tab: null },
      quiet: { plate: '#101010', ink: '#b8b8b8', soft: '#b8b8b8', rim: '#5a5a5a', off: '#3c3c3c', chip: '#3a3a3a', chipInk: '#fff', tab: null },
      key: '#2b2b2b', keyMain: '#3a3a3a', keyInk: '#fff', keySub: '#e2e2e2', keyQuiet: '#161616', keyQuietInk: '#b8b8b8', stopRim: '#9a9a9a',
      on: '#f6f6f6', onInk: '#000', deaf: '#e4e4e4', deafInk: '#000', head: '#fff', headSoft: '#c4c4c4',
    },
    night: {
      bg: '#000',
      road: '#0e0e0e', roadBack: '#0a0a0a', curb: '#383838', scale: '#2c2c2c', tick: '#454545', label: '#a0a0a0', field: '#2a2a2a',
      car: '#1c1c1c', carInk: '#c4c4c4', carUnit: '#b0b0b0', carRim: '#4c4c4c', you: '#c4c4c4',
      mark: ['#e0e0e0', '#8c8c8c', '#5c5c5c'], slab: ['#363636', '#242424', '#181818'], link: ['#c8c8c8', '#565656', '#3c3c3c'], close: '#9a9a9a', line: '#565656',
      lead:  { plate: '#2a2a2a', ink: '#f0f0f0', soft: '#d0d0d0', rim: '#6a6a6a', off: '#555', chip: '#f0f0f0', chipInk: '#000', tab: '#e0e0e0' },
      row:   { plate: '#0f0f0f', ink: '#ababab', soft: '#a0a0a0', rim: '#484848', off: '#3a3a3a', chip: '#303030', chipInk: '#c8c8c8', tab: null },
      quiet: { plate: '#080808', ink: '#a0a0a0', soft: '#a0a0a0', rim: '#3a3a3a', off: '#2a2a2a', chip: '#262626', chipInk: '#c0c0c0', tab: null },
      key: '#161616', keyMain: '#202020', keyInk: '#b8b8b8', keySub: '#ababab', keyQuiet: '#0c0c0c', keyQuietInk: '#a0a0a0', stopRim: '#565656',
      on: '#8c8c8c', onInk: '#000', deaf: '#a8a8a8', deafInk: '#000', head: '#b8b8b8', headSoft: '#a0a0a0',
    },
  },
};

window.FORMS = (() => {
  const TH = THEME, S = TH.shape, r = v => Math.round(v * 100) / 100;

  // ================= Small helpers, free to use in a look =================
  const rect = (x, y, w, h, rad, fill, more = '') => `<rect x="${r(x)}" y="${r(y)}" width="${r(w)}" height="${r(h)}" rx="${r(rad)}" fill="${fill}" ${more}/>`;
  const path = (d, fill, more = '') => `<path d="${d}" fill="${fill}" ${more}/>`;
  const stroke = (d, col, w, more = '') => path(d, 'none', `stroke="${col}" stroke-width="${r(w)}" ${more}`);
  const line = (x0, y0, x1, y1, col, w, more) => stroke(`M${r(x0)} ${r(y0)}L${r(x1)} ${r(y1)}`, col, w, more);
  const icon = (kind, x, y, s, col, mode = 'solid') => `<g transform="translate(${r(x)} ${r(y)}) scale(${r(s / 48)})" color="${col}">${HK.glyph(kind, s < 40 ? mode + '24' : mode)}</g>`;
  // One text. i = { role, s, x, y (base line), z (size), wd (width axis), a (start | middle | end) }
  const text = (i, col, more = '') => {
    const t = TH.type[i.role], style = `font-weight:${t.wt};font-stretch:${r(i.wd ?? t.wd)}%;font-variation-settings:'opsz' ${r(Math.max(i.z, t.op))}`;
    return `<text x="${r(i.x)}" y="${r(i.y)}" font-size="${r(i.z)}" text-anchor="${i.a ?? 'start'}" fill="${col}" style="${style}" ${more}>${i.s}</text>`;
  };
  // A piece of the road between two heights, and a line across it. f = across the road: -1 left curb, 0 middle, 1 right curb. It narrows with the road.
  const onRoad = (C, f, y) => `${r(C.road.cx + f * C.road.hw(y))} ${r(y)}`;
  const piece = (C, y0, y1, f0, f1) => `M${onRoad(C, f0, y0)}L${onRoad(C, f1, y0)}L${onRoad(C, f1, y1)}L${onRoad(C, f0, y1)}Z`;
  const cross = (C, y, f0, f1, col, w, out = 0) => line(C.road.cx + f0 * C.road.hw(y) - out, y, C.road.cx + f1 * C.road.hw(y) + out, y, col, w);
  // The tone of a mark, a slab or a link: leader, others, quiet
  const tone = (list, i) => list[i.lead ? 0 : i.quiet ? 2 : 1];
  // A chevron, w wide, pointing up or down
  const chevron = (x, y, w, up, thick) => {
    const k = up ? -1 : 1, h = w * .42;
    return `M${r(x - w / 2)} ${r(y - k * h / 2)}L${r(x)} ${r(y + k * h / 2)}L${r(x + w / 2)} ${r(y - k * h / 2)}v${r(k * thick)}L${r(x)} ${r(y + k * (h / 2 + thick))}L${r(x - w / 2)} ${r(y - k * h / 2 + k * thick)}Z`;
  };

  return { rect, path, stroke, line, icon, text, piece, cross, tone, chevron,

    // ================= Behind and in front of everything: for light =================
    back: C => '',
    front: C => '',

    // ================= The road =================
    // The lines of the scale, run on from the curb over the part of the list where no row stands. i = { x0, x1, lines: [{ y, main, far (0 near the car .. 1 far) }] }
    field: (C, i) => i.lines.map(l => line(i.x0, l.y, i.x1 - (i.x1 - i.x0) * .3 * l.far, l.y, C.t.field, S.scale * (l.main ? 1 : .5), `opacity="${r(1 - .7 * l.far)}"`)).join(''),
    // The road: ahead goes up, behind goes down. R.lines = labelled distances, R.ticks = small ones between, R.off = not listening.
    road(C, R) {
      const t = C.t;
      let o = path(piece(C, R.top, R.near, -1, 1), t.road) + path(piece(C, R.far, R.bot, -1, 1), t.roadBack);
      for (const l of R.lines) {
        o += cross(C, l.y, -1, 1, t.scale, S.scale);
        if (!R.off) o += line(R.cx - R.hw(l.y) - 3.5, l.y, R.cx - R.hw(l.y), l.y, t.tick, S.scale) + text(l.label, t.label);
      }
      for (const y of R.ticks) o += cross(C, y, -1, -.68, t.tick, S.scale) + cross(C, y, .68, 1, t.tick, S.scale);
      for (const f of [-1, 1]) for (const [a, b] of [[R.top, R.near], [R.far, R.bot]]) o += line(R.cx + f * R.hw(a), a, R.cx + f * R.hw(b), b, t.curb, S.curb);
      return R.off ? `<g opacity=".5">${o}</g>` : o;
    },
    // The car: the speed on the road. It never moves. i = { x, y, w, h, texts: [speed, unit] or ['Parked'], off }
    car(C, i) {
      const t = C.t, [a, b] = S.car, { x, y, w, h } = i, m = x + w / 2;
      const d = `M${x} ${y + a}Q${x} ${y + 5} ${m - 8} ${y + 1.5}Q${m} ${y - 1.5} ${m + 8} ${y + 1.5}Q${x + w} ${y + 5} ${x + w} ${y + a}V${y + h - b}a${b} ${b} 0 0 1 ${-b} ${b}H${x + b}a${b} ${b} 0 0 1 ${-b} ${-b}Z`;
      return path(d, t.car, `stroke="${t.bg}" stroke-width="7" paint-order="stroke"`) + stroke(d, t.carRim, 1.75) + i.texts.map((q, k) => text(q, k ? t.carUnit : t.carInk)).join('');
    },

    // ================= Marks on the road. m = { lead, quiet, faint (gone quiet), ... } =================
    // Exact: one hard bar, left or right by its bearing. m = { x, y (its middle), w, h }
    bar(C, m) {
      const x = m.x - m.w / 2, y = m.y - m.h / 2, q = S.halo;
      return rect(x - q, y - q, m.w + 2 * q, m.h + 2 * q, 1.5, C.t.bg) + rect(x, y, m.w, m.h, 1, tone(C.t.mark, m));
    },
    // Estimate or band: a slab from the least to the most distance, as wide as the direction is in doubt.
    // m = { y0 (upper end), y1 (lower end), yg (best guess, or null for a band), f0, f1, half: ahead | behind, open: how far it reaches is not known }
    slab(C, m) {
      const t = C.t, mk = tone(t.mark, m), ahead = m.half === 'ahead', near = ahead ? m.y1 : m.y0, far = ahead ? m.y0 : m.y1, k = ahead ? -1 : 1, R = C.road;
      const ends = m.open ? [near] : [near, far];
      let o = path(piece(C, m.y0, m.y1, m.f0, m.f1), m.faint ? t.bg : tone(t.slab, m), `stroke="${t.bg}" stroke-width="3" paint-order="stroke"`);
      if (m.faint) for (const f of [m.f0, m.f1]) o += stroke(`M${onRoad(C, f, near)}L${onRoad(C, f, far)}`, mk, 2, 'stroke-dasharray="4 4"');
      if (m.open) { // the far end stays open: nobody knows it. An arrow leads on.
        const x = R.cx + (m.f0 + m.f1) / 2 * R.hw(far), y = far - k * 7;
        o += path(chevron(x, y - k * 5, 15, ahead, 4) + chevron(x, y - k * 14, 15, ahead, 4), mk);
      }
      for (const y of ends) o += m.faint ? stroke(`M${onRoad(C, m.f0, y)}L${onRoad(C, m.f1, y)}`, mk, 2, 'stroke-dasharray="4 4"') : cross(C, y, m.f0, m.f1, mk, S.slabEnd);
      if (m.yg != null && !m.faint) { const w = m.lead ? S.guessLead : S.guess; o += cross(C, m.yg, m.f0, m.f1, t.bg, w + 3, S.guessOut) + cross(C, m.yg, m.f0, m.f1, mk, w, S.guessOut); }
      return o;
    },
    // Beside: a bracket on each side of the car that is possible. Two brackets are one alert. m = { y0, y1, sides: [-1, 1], x: distance from the middle }
    beside(C, m) {
      const w = S.bracket, c = 5, d = s => {
        const a = r(C.road.cx + s * (m.x - w * .5)), b = r(C.road.cx + s * (m.x + w * .55));
        return `M${a} ${r(m.y0)}Q${b} ${r(m.y0 + c)} ${b} ${r(m.y0 + c * 2.4)}V${r(m.y1 - c * 2.4)}Q${b} ${r(m.y1 - c)} ${a} ${r(m.y1)}`;
      };
      return m.sides.map(s => stroke(d(s), tone(C.t.mark, m), w, m.faint ? 'stroke-dasharray="5 4"' : '')).join('');
    },
    // Direction unknown: the same hollow piece ahead and behind, and a broken bracket round the car. It is one alert.
    // m = { parts: [{ y0, y1, yg, f (half its width) }], x: half the width of the bracket, y0, y1: its height }
    around(C, m) {
      const t = C.t, mk = tone(t.mark, m), x = m.x, c = 9, R = C.road;
      let o = '';
      for (const p of m.parts) {
        const d = piece(C, p.y0, p.y1, -p.f, p.f);
        o += stroke(d, t.bg, 6) + stroke(d, mk, 2.75, 'stroke-linejoin="round"');
        if (p.yg != null) for (const s of [-1, 1]) o += cross(C, p.yg, s * p.f, s * p.f * .5, mk, S.guess);
      }
      return o + rect(R.cx - x, m.y0, 2 * x, m.y1 - m.y0, c + 14, 'none', `stroke="${mk}" stroke-width="3.5" stroke-dasharray="9 6"`);
    },
    // No distance (R8): the curbs of that half are lit, nothing lies on the road. m = { half: ahead | behind | both, n: 0, 1, 2 (a second one stands inside the first) }
    edge(C, m) {
      const R = C.road, w = m.lead ? S.edge : S.edge - 1.5, runs = { ahead: [[R.top, R.near]], behind: [[R.far, R.bot]], both: [[R.top, R.near], [R.far, R.bot]] }[m.half];
      const x = (s, y) => r(R.cx + s * (R.hw(y) - m.n * 8));
      return runs.flatMap(([a, b]) => [-1, 1].map(s => {
        const d = `M${x(s, a)} ${a}L${x(s, b)} ${b}`;
        return stroke(d, C.t.bg, w + 4) + stroke(d, tone(C.t.mark, m), w, m.half === 'both' ? 'stroke-dasharray="11 7"' : '');
      })).join('');
    },
    // Closing fast: chevrons fill the road from the mark to the car. m = { from, to, up }
    closing(C, m) {
      const to = m.to + (m.up ? 5 : -5), n = Math.max(1, Math.floor(Math.abs(to - m.from) / 15)), st = (to - m.from) / n;
      let d = '';
      for (let i = 0; i < n; i++) { const y = m.from + st * (i + .5); d += chevron(C.road.cx, y + (m.up ? 2 : -2), C.road.hw(y) * 1.05, m.up, 4.5); }
      return path(d, C.t.close);
    },

    // ================= Between the road and the rows =================
    // From the mark to its row: straight if it can be, else with right angles. l = { x0, y0, cx (its own channel), y1, x1, lead, quiet, dash }
    link(C, l) {
      const w = l.lead ? S.linkLead : S.link, dy = l.y1 - l.y0, k = Math.sign(dy), q = Math.min(5, Math.abs(dy) / 2, l.cx - l.x0, l.x1 - l.cx);
      const d = dy ? `M${r(l.x0)} ${r(l.y0)}H${r(l.cx - q)}q${r(q)} 0 ${r(q)} ${r(k * q)}V${r(l.y1 - k * q)}q0 ${r(k * q)} ${r(q)} ${r(k * q)}H${r(l.x1)}` : `M${r(l.x0)} ${r(l.y0)}H${r(l.x1)}`;
      return stroke(d, C.t.bg, w + 3) + stroke(d, tone(C.t.link, l), w, l.dash ? 'stroke-dasharray="4 4"' : '');
    },
    // A crowded road: only the leader has a full link. The others get one short end at the mark and one at the row, in the same order. l = { x0, x1, y, quiet, dash }
    stub: (C, l) => line(l.x0, l.y, l.x1, l.y, tone(C.t.link, l), S.link + .5),
    // Between what is ahead and what is not, level with the car on the road: a thin line with the little car. i = { x0, x1, y, h }
    carline(C, i) {
      const t = C.t, h = i.h, w = h * .56, x = i.x0 + 4, y = i.y - h / 2, p = (a, b) => `${r(x + w * a)} ${r(y + h * b)}`;
      const body = `M${p(0, .34)}Q${p(0, 0)} ${p(.5, 0)}Q${p(1, 0)} ${p(1, .34)}L${p(1, .86)}Q${p(1, 1)} ${p(.8, 1)}L${p(.2, 1)}Q${p(0, 1)} ${p(0, .86)}Z`, pane = `M${p(.2, .46)}L${p(.8, .46)}L${p(.72, .28)}L${p(.28, .28)}Z`;
      return line(x + w + 7, i.y, i.x1, i.y, t.line, 1.75) + path(body + pane, t.you, 'fill-rule="evenodd"');
    },
    // The same line where it cannot stand level with the car: no little car, but the word of what comes below. i = { x0, x1, y, text }
    divider: (C, i) => text(i.text, C.t.head) + line(i.x0, i.y, i.x1, i.y, C.t.line, 1.75),

    // ================= A row. c = its tones (lead, row or quiet) =================
    // The plate. i = { x, y, w, h, lead, quiet, mode }
    row: (C, i, c) => rect(i.x, i.y, i.w, i.h, S.row, c.plate) + (c.tab ? rect(i.x, i.y + S.row, S.tab, i.h - 2 * S.row, S.tab / 2, c.tab) : ''),
    // Kind inside, direction on the rim. i = { cx, cy, D, kind, solid (sure of the kind), point: degrees | null, arcs: [[middle, half]], dashed (unknown), faint }
    ring(C, i, c) {
      const { cx, cy, D } = i, R = D * .34, th = D * .11, s = D * .4, at = (deg, q) => `${r(cx + q * Math.sin(deg * Math.PI / 180))} ${r(cy - q * Math.cos(deg * Math.PI / 180))}`;
      const arc = (b, u, w, col) => stroke(`M${at(b - u, R)}A${r(R)} ${r(R)} 0 ${u > 90 ? 1 : 0} 1 ${at(b + u, R)}`, col, w);
      let o = icon(i.kind, cx - s / 2, cy - s / 2, s, c.ink, i.solid ? 'solid' : 'outline');
      if (i.dashed) { for (let k = 0; k < 12; k++) o += arc(k * 30, 8.5, th, c.ink); return o; }
      if (i.point == null) {
        o += arc(0, 179.9, 2.25, c.rim);
        for (const [b, u] of i.arcs) o += i.faint ? arc(b, u, th, c.plate) + [-.66, 0, .66].map(k => arc(b + u * k, u * .22, th, c.ink)).join('') : arc(b, u, th, c.ink);
        return o;
      }
      const b = i.point, base = R + 4, tip = base + D * .165, half = D * .09, gap = Math.atan((half + 2) / R) * 180 / Math.PI, a = b * Math.PI / 180, side = k => `${r(cx + base * Math.sin(a) + k * half * Math.cos(a))} ${r(cy - base * Math.cos(a) + k * half * Math.sin(a))}`;
      return o + arc(b + 180, 180 - gap, 2.25, c.rim) + path(`M${side(-1)}L${at(b, tip)}L${side(1)}Z`, c.ink, `stroke="${c.ink}" stroke-width="2" stroke-linejoin="round"`);
    },
    // Closer, away, steady. Always read against the car, the short bar below: an arrow runs into it, or leaves it. The same in front, beside and behind.
    // i = { x, y (middle), z (size), way: in | out | eq | mute, hollow }
    sign(C, i, c) {
      const { x, y, z } = i, m = x + z / 2, h = z / 2;
      if (i.way === 'mute') return icon('muteone', x - 2, y - z * .62, z * 1.2, c.ink);
      if (i.way === 'eq') return rect(x, y - z * .32, z, z * .2, 1, c.ink) + rect(x, y + z * .12, z, z * .2, 1, c.ink);
      const bar = rect(x, y + h - z * .16, z, z * .16, .8, c.ink), top = y - h, low = y + h - z * .25, b = z * .15, a = z * .43, k = i.way === 'in';
      const [tail, tip] = k ? [top, low] : [low, top], neck = tip + (k ? -1 : 1) * a, q = i.hollow ? z * .055 : 0;
      const d = `M${r(m - b)} ${r(tail)}H${r(m + b)}V${r(neck)}H${r(m + a - q)}L${r(m)} ${r(tip + (k ? -q : q))}L${r(m - a + q)} ${r(neck)}H${r(m - b)}Z`;
      return bar + (i.hollow ? stroke(d, c.ink, z * .1, 'stroke-linejoin="round"') : path(d, c.ink));
    },
    // Closing fast, in the row: chevrons over its height, running into the bar. i = { x, y, w, h }
    fast(C, i, c) {
      const st = 17, n = Math.floor((i.h - 9) / st), y0 = i.y + (i.h - 9 - n * st) / 2;
      let d = '';
      for (let k = 0; k < n; k++) d += chevron(i.x + i.w / 2, y0 + st * (k + .5) - 3, i.w, false, 7);
      return path(d, c.ink) + rect(i.x, i.y + i.h - 5, i.w, 5, 1.5, c.ink);
    },
    // Signal strength 1 to 8, small: beside a distance. i = { x (left), y (base), w, h, n }
    stair(C, i, c) {
      const w = i.w / 8;
      return Array.from({ length: 8 }, (_, k) => { const h = i.h * (k + 1.7) / 8.7; return rect(i.x + k * w, i.y - h, w - 1.1, h, .6, k < i.n ? c.ink : c.off); }).join('');
    },
    // Signal strength 1 to 8, large: where there is no distance it is the only measure. i = { x, y (top), w, h, n }
    strength(C, i, c) {
      const w = (i.w + 3) / 8;
      return Array.from({ length: 8 }, (_, k) => k < i.n ? rect(i.x + k * w, i.y, w - 3, i.h, 2, c.ink) : rect(i.x + k * w + .75, i.y + .75, w - 4.5, i.h - 1.5, 1.5, 'none', `stroke="${c.rim}" stroke-width="1.5"`)).join('');
    },
    // A text of a row. soft = second rank. hollow = no longer live.
    rowText(C, i, c) {
      if (!i.hollow) return text(i, i.soft ? c.soft : c.ink);
      const id = `${C.id}-h${Math.round(i.x)}-${Math.round(i.y)}`, w = Math.max(1.4, i.z * .03); // the glyph minus the same glyph made thinner (in Compose: the text path as a stroke)
      const cut = `<filter id="${id}" x="-5%" y="-5%" width="110%" height="110%"><feMorphology in="SourceAlpha" operator="erode" radius="${r(w)}" result="in"/><feComposite in="SourceGraphic" in2="in" operator="out"/></filter>`;
      return cut + text(i, c.ink, `filter="url(#${id})"`);
    },
    // A small filled plate in a row: 'nearest', or the Undo of a muted one. i = { x, y, w, h, label }
    chip: (C, i, c) => rect(i.x, i.y, i.w, i.h, Math.min(S.chip + i.h * .1, i.h / 2), c.chip) + text(i.label, c.chipInk),

    // ================= Head line =================
    // Which way, for the counts. i = { x, y (middle), z, way: ahead | unknown | beside | behind }
    count(C, i) {
      const { x, y, z } = i, col = C.t.head, tri = (a, b, k) => `M${r(a)} ${r(y - z * .42)}V${r(y + z * .42)}L${r(b)} ${r(y)}Z`;
      if (i.way === 'beside') return path(tri(x + z * .52, x) + tri(x + z * .72, x + z * 1.24), col);
      if (i.way === 'unknown') {
        const R = z * .4, p = a => `${r(x + z / 2 + R * Math.sin(a))} ${r(y - R * Math.cos(a))}`, d = Array.from({ length: 6 }, (_, k) => `M${p(k * 1.047 - .3)}A${r(R)} ${r(R)} 0 0 1 ${p(k * 1.047 + .3)}`).join('');
        return stroke(d, col, 3.6);
      }
      const k = i.way === 'ahead' ? 1 : -1;
      return path(`M${r(x)} ${r(y + k * z * .4)}H${r(x + z)}L${r(x + z / 2)} ${r(y - k * z * .4)}Z`, col);
    },
    headText: (C, i) => text(i, i.soft ? C.t.headSoft : C.t.head),
    // The dot that says "I hear".
    dot: (C, i) => `<circle cx="${r(i.x)}" cy="${r(i.y)}" r="${i.z}" fill="${C.t.head}"/>`,
    // A filled plate: LAB, Sound off. i = { x, y, w, h, texts, icon: { kind, x, y, z } }
    plate: (C, i) => rect(i.x, i.y, i.w, i.h, S.plate, C.t.on) + (i.icon ? icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, C.t.onInk) : '') + i.texts.map(q => text(q, C.t.onInk)).join(''),
    // It cannot hear. From edge to edge, square, with a barred end: never to be taken for an alert. i = { x, y, w, h, bars (width of the barred end), texts, icon, chip: Sound off }
    deaf(C, i) {
      const t = C.t, id = C.id + '-deaf', n = Math.ceil((i.bars + i.h) / 14);
      let d = '';
      for (let k = 0; k < n; k++) d += `M${i.x + k * 14 - i.h} ${i.y + i.h}l${i.h} ${-i.h}h7l${-i.h} ${i.h}Z`;
      let o = rect(i.x, i.y, i.w, i.h, 0, t.deaf) + `<clipPath id="${id}"><rect x="${i.x}" y="${i.y}" width="${i.bars}" height="${i.h}"/></clipPath><g clip-path="url(#${id})">${path(d, t.deafInk)}</g>`;
      o += icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, t.deafInk) + i.texts.map(q => text(q, t.deafInk)).join('');
      if (i.chip) o += rect(i.chip.x, i.chip.y, i.chip.w, i.chip.h, S.plate, t.deafInk) + icon('soundoff', i.chip.x + 9, i.chip.y + i.chip.h / 2 - 11, 22, t.deaf) + text(i.chip.label, t.deaf);
      return o;
    },
    // Words on the empty screen (calm, parked).
    fieldText: (C, i) => text(i, i.soft ? C.t.headSoft : C.t.head),

    // ================= Keys =================
    // k = { id, x, y, w, h, corners: [tl, tr, br, bl], look: main | plain | on (switched on) | dim (nothing to do) | stop, texts: [{ ..., sub }], icon: { kind, x, y, z } }
    key(C, k) {
      const t = C.t, [a, b, c, d] = k.corners ?? Array(4).fill(S.key), stop = k.look === 'stop', q = stop ? 1 : 0;
      const [bg, ink, sub] = { main: [t.keyMain, t.keyInk, t.keySub], plain: [t.key, t.keyInk, t.keySub], on: [t.on, t.onInk, t.onInk], dim: [t.keyQuiet, t.keyQuietInk, t.keyQuietInk], stop: [t.bg, t.keyInk, t.keySub] }[k.look];
      const x = k.x + q, y = k.y + q, w = k.w - 2 * q, h = k.h - 2 * q;
      const shape = `M${r(x + a)} ${r(y)}H${r(x + w - b)}a${b} ${b} 0 0 1 ${b} ${b}V${r(y + h - c)}a${c} ${c} 0 0 1 ${-c} ${c}H${r(x + d)}a${d} ${d} 0 0 1 ${-d} ${-d}V${r(y + a)}a${a} ${a} 0 0 1 ${a} ${-a}Z`;
      return path(shape, bg, `data-touch="${k.id}"` + (stop ? ` stroke="${t.stopRim}" stroke-width="2"` : '')) + (k.icon ? icon(k.icon.kind, k.icon.x, k.icon.y, k.icon.z, ink) : '') + k.texts.map(i => text(i, i.sub ? sub : ink)).join('');
    },
  };
})();
