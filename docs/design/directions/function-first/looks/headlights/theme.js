/* HEADLIGHTS, the look on top of the engine in hud.js. This file = what is drawn anew when an alert changes: paths, gradients, text, and windows into ready pictures.
 * scene.js paints those pictures once (road, land, sky, car). The rule of the look: nothing has a colour of its own, everything answers a lamp.
 *   in front of the car    your headlight, warm white        behind it    your tail light, red
 *   the leader             stands in full beam: a reflective sign, amber, black letters, and it throws its light on the ground around it
 *   everybody else         a sign the beam does not reach: its edge towards the car catches light, its letters answer, its face stays dark
 *   not listening          lights off
 */
window.THEME = {
  name: 'Headlights',
  font: { family: "'Google Sans Flex', 'Roboto Flex', Roboto, sans-serif", cap: .718 },
  type: {
    num:   { wt: 600, wd: 82, min: 28, op: 144 }, tilde: { wt: 540, wd: 76, min: 32, op: 144 }, unit: { wt: 560, wd: 84, min: 60, op: 40 }, mile: { wt: 620, wd: 90, min: 66, op: 40 },
    name:  { wt: 560, wd: 88, min: 28, op: 48 }, dir:   { wt: 540, wd: 84, min: 46, op: 48 },
    trend: { wt: 640, wd: 86, min: 50, op: 36 }, sure:  { wt: 540, wd: 86, min: 46, op: 36 }, chip: { wt: 660, wd: 74, min: 56, op: 36 },
    speed: { wt: 620, wd: 84, min: 40, op: 96 }, scale: { wt: 500, wd: 74, min: 28, op: 40 }, label: { wt: 540, wd: 88, min: 56, op: 30 },
    title: { wt: 620, wd: 94, min: 58, op: 30 }, body:  { wt: 460, wd: 90, min: 58, op: 30 },
    key:   { wt: 640, wd: 92, min: 56, op: 30 }, keySub: { wt: 480, wd: 86, min: 28, op: 60 },
  },
  size: {
    hero:  { lead: 126, other: 126, quiet: 104, name: 27, dir: 23, trend: 38, sure: 24, ring: 114 },
    panel: { lead: 134, other: 134, quiet: 110, name: 29, dir: 24, trend: 38, sure: 24, ring: 136 },
    tall:  { lead: 92,  other: 78,  quiet: 57,  name: 25, dir: 22, trend: 27, sure: 23, ring: 86 },
    slot:  { lead: 78,  other: 57,  quiet: 52,  name: 21.5, dir: 20, trend: 21, sure: 21, ring: 82 },
    low:   { lead: 52,  other: 44,  quiet: 40,  name: 20, dir: 19, trend: 19, sure: 19, ring: 56 },
    wide:  { lead: 78,  other: 62,  quiet: 50,  name: 23, dir: 22, trend: 23, sure: 22, ring: 60 },
    wideTall: { lead: 104, other: 88, quiet: 57, name: 27, dir: 24, trend: 28, sure: 24, ring: 84 },
    silent: { slot: [33, 30], tall: [36, 32], hero: [42, 40] },
    unit: { ft: [.29, 21], mi: [.42, 28] },
    scale: 19, head: 25, zone: 24,
  },
  gap: { row: 5, margin: 8, key: 7, keyFar: 12, keyStop: 20 },
  shape: {
    row: 13, key: 24, plate: 8, chip: 4,
    link: 1.75, linkLead: 3.5, edge: 4.5, bracket: 4.5,
    bar: [14, 5.5], barLead: [18, 7], slabEnd: 2.5, guess: 3, guessLead: 4.5, guessOut: 3,
  },
  tone: {
    day: {
      bg: '#04080A', label: '#F4F4EA', field: '#E9E2D0', carInk: '#FFFBF2', carUnit: '#E6E7E0', line: '#A9AEA6', head: '#FFFBF2', headSoft: '#D3D8D2',
      amber: '#FFB22E', hot: '#FFE9BC', white: '#FFF6E4', tail: '#FF5A3C',
      mark: ['#FFC24D', '#FFF6E4', '#8E9690'], core: ['#FFF3D6', '#FFFFFF', '#A7AEA8'], link: ['#FFB22E', '#A9AEA6', '#5F6864'], glow: [.62, .34, 0], lit: [1, .62, .30],
      lead:  { plate: ['#FFEBBE', '#FCB02B', '#E0921A'], bg: '#D98B16', ink: '#0A0500', soft: '#160C00', rim: '#0A0500', off: 'rgba(18,10,0,.24)', chip: '#120A00', chipInk: '#FFD27A' },
      row:   { ink: '#F6F3EA', soft: '#D5D8D1', rim: '#7C8782', off: 'rgba(246,243,234,.24)', chip: '#EDE8DA', chipInk: '#0A0F11' },
      quiet: { ink: '#BAC1BA', soft: '#BAC1BA', rim: '#56605C', off: 'rgba(174,181,175,.22)', chip: '#3B4543', chipInk: '#FFFFFF' },
      on: '#EAE3D2', onInk: '#0A0F11',
    },
    night: {
      bg: '#020100', label: '#C4AC91', field: '#8A6A48', carInk: '#CDB497', carUnit: '#B8A086', line: '#5E4A36', head: '#C4AB8E', headSoft: '#B49C82',
      amber: '#E08A1E', hot: '#FFD08A', white: '#B99C7B', tail: '#A83420',
      mark: ['#F09A2A', '#A58A6C', '#66543F'], core: ['#FFD79A', '#C2A583', '#7A6650'], link: ['#C67C1E', '#6E5840', '#453627'], glow: [.40, .10, 0], lit: [.85, .34, .18],
      lead:  { plate: ['#3A2408', '#241604', '#140C02'], bg: '#3A2408', ink: '#FFC46B', soft: '#EBB873', rim: '#8A5E26', off: 'rgba(255,196,107,.24)', chip: '#FFC46B', chipInk: '#140C02' },
      row:   { ink: '#B8A087', soft: '#AE967C', rim: '#5B4A38', off: 'rgba(184,160,135,.24)', chip: '#B0987B', chipInk: '#0A0502' },
      quiet: { ink: '#A8927B', soft: '#A8927B', rim: '#403428', off: 'rgba(160,139,117,.2)', chip: '#2A2018', chipInk: '#C9B196' },
      on: '#A98E70', onInk: '#0A0502',
    },
  },
};

window.FORMS = (() => {
  const TH = THEME, S = TH.shape, r = v => Math.round(v * 100) / 100;

  // ================= Small helpers =================
  const rect = (x, y, w, h, rad, fill, more = '') => `<rect x="${r(x)}" y="${r(y)}" width="${r(w)}" height="${r(h)}" rx="${r(rad)}" fill="${fill}" ${more}/>`;
  const path = (d, fill, more = '') => `<path d="${d}" fill="${fill}" ${more}/>`;
  const stroke = (d, col, w, more = '') => path(d, 'none', `stroke="${col}" stroke-width="${r(w)}" ${more}`);
  const line = (x0, y0, x1, y1, col, w, more) => stroke(`M${r(x0)} ${r(y0)}L${r(x1)} ${r(y1)}`, col, w, more);
  const icon = (kind, x, y, s, col, mode = 'solid') => `<g transform="translate(${r(x)} ${r(y)}) scale(${r(s / 48)})" color="${col}">${HK.glyph(kind, s < 40 ? mode + '24' : mode)}</g>`;
  const text = (i, col, more = '') => {
    const t = TH.type[i.role], style = `font-weight:${t.wt};font-stretch:${r(i.wd ?? t.wd)}%;font-variation-settings:'opsz' ${r(Math.max(i.z, t.op))}`;
    return `<text x="${r(i.x)}" y="${r(i.y)}" font-size="${r(i.z)}" text-anchor="${i.a ?? 'start'}" fill="${col}" style="${style}" ${more}>${i.s}</text>`;
  };
  const onRoad = (C, f, y) => `${r(C.road.cx + f * C.road.hw(y))} ${r(y)}`;
  // a piece of the road between two heights: its sides follow the road, which is a curve
  const piece = (C, y0, y1, f0, f1) => { const n = Math.max(1, Math.ceil(Math.abs(y1 - y0) / 14)), at = k => y0 + (y1 - y0) * k / n; let d = `M${onRoad(C, f0, y0)}`; for (let k = 0; k <= n; k++) d += `L${onRoad(C, f1, at(k))}`; for (let k = n; k > 0; k--) d += `L${onRoad(C, f0, at(k))}`; return d + 'Z'; };
  const side = (C, y0, y1, f, off = 0) => { const n = Math.max(1, Math.ceil(Math.abs(y1 - y0) / 14)); return Array.from({ length: n + 1 }, (_, k) => { const y = y0 + (y1 - y0) * k / n; return `${k ? 'L' : 'M'}${r(C.road.cx + f * C.road.hw(y) + off)} ${r(y)}`; }).join(''); };
  const cross = (C, y, f0, f1, col, w, out = 0) => line(C.road.cx + f0 * C.road.hw(y) - out, y, C.road.cx + f1 * C.road.hw(y) + out, y, col, w);
  const tone = (list, i) => list[i.lead ? 0 : i.quiet ? 2 : 1];
  const chevron = (x, y, w, up, thick) => {
    const k = up ? -1 : 1, h = w * .42;
    return `M${r(x - w / 2)} ${r(y - k * h / 2)}L${r(x)} ${r(y + k * h / 2)}L${r(x + w / 2)} ${r(y - k * h / 2)}v${r(k * thick)}L${r(x)} ${r(y + k * (h / 2 + thick))}L${r(x - w / 2)} ${r(y - k * h / 2 + k * thick)}Z`;
  };
  let uid = 0; const nid = C => `${C.id}-${uid = (uid + 1) % 1e6}`;
  const stops = list => list.map(([p, c, a = 1]) => `<stop offset="${p}" stop-color="${c}"${a === 1 ? '' : ` stop-opacity="${r(a)}"`}/>`).join('');
  const linear = (id, x0, y0, x1, y1, list) => `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${r(x0)}" y1="${r(y0)}" x2="${r(x1)}" y2="${r(y1)}">${stops(list)}</linearGradient>`;
  const radial = (id, x, y, R, list, more = '') => `<radialGradient id="${id}" gradientUnits="userSpaceOnUse" cx="${r(x)}" cy="${r(y)}" r="${r(R)}" ${more}>${stops(list)}</radialGradient>`;
  // A ready-made spot of light, moved to its place. The same falloff everywhere.
  const FALL = (c, a) => [[0, c, a], [.18, c, a * .60], [.42, c, a * .22], [.70, c, a * .055], [1, c, 0]];
  const spot = (C, x, y, rx, ry, col, a) => { if (a <= 0) return ''; const id = nid(C); return radial(id, 0, 0, rx, FALL(col, a)) + `<ellipse cx="0" cy="0" rx="${r(rx)}" ry="${r(rx)}" transform="translate(${r(x)} ${r(y)}) scale(1 ${r(ry / rx)})" fill="url(#${id})"/>`; };
  // Which lamp reaches a sign, and how much of it: [white from the headlight, red from the tail light], 0..1. Ahead only white, behind only red, beside and unknown a little of the white.
  const lampOn = (C, i) => { const R = C.road, d = Math.max(0, Math.abs(i.at - R.car) - R.plateH / 2); if (!C.on) return [.12, 0]; return i.zone === 0 ? [.18 + .82 / (1 + (d / 190) ** 2), 0] : i.zone === 3 ? [0, .30 + .70 * Math.exp(-d / 150)] : [.62, 0]; };
  const mix = (a, b, k) => '#' + [1, 3, 5].map(i => Math.round(parseInt(a.slice(i, i + 2), 16) * (1 - k) + parseInt(b.slice(i, i + 2), 16) * k).toString(16).padStart(2, '0')).join('');

  return { rect, path, stroke, line, icon, text, piece, cross, tone, chevron, spot, mix,

    // ================= Light under everything =================
    // The leader's sign throws its light on the land: a round window into the picture of the ground under an amber lamp.
    back(C) {
      const b = C.seats.rows.find(q => q.id === C.lead), t = C.t; if (!b || !C.pics || C.leadQuiet) return '';
      const id = nid(C), x = b.x + b.w * .40, y = b.y + b.h / 2, R = b.w * .5 + 120, k = (b.h / 2 + 105) / R, a = t.lit[0] * (C.land ? .8 : 1), Q = C.road, up = C.leadZone === 0, // a sign whose seat is on the other side of the car does not light the road there: that stretch is not where the alert is
        far = up && y > Q.car ? [Q.car, C.h] : C.leadZone === 3 && y < Q.car ? [0, Q.car] : null,
        run = up ? [C.leadAt, Q.near] : C.leadZone === 3 ? [Q.far, C.leadAt] : null;
      return `<g data-wake="ground">${radial(id + 'g', 0, 0, R, [[0, '#fff', a], [.35, '#fff', a * .72], [.62, '#fff', a * .26], [.84, '#fff', a * .06], [1, '#fff', 0]])}<mask id="${id}m" maskUnits="userSpaceOnUse" x="0" y="0" width="${C.w}" height="${C.h}"><circle r="${r(R)}" transform="translate(${r(x)} ${r(y)}) scale(1 ${r(k)})" fill="url(#${id}g)"/>${far ? rect(0, far[0], Q.cx + Q.hn + 1, far[1], 0, '#000') : ''}</mask>
        <image href="${C.pics.amber}" width="${C.w}" height="${C.h}" preserveAspectRatio="none" mask="url(#${id}m)" style="mix-blend-mode:screen"/></g>` + (run && run[1] - run[0] > 4 ? linear(id + 'r', 0, run[0], 0, run[1], up ? [[0, t.hot, .9], [.5, t.hot, .35], [1, t.hot, .1]] : [[0, t.hot, .1], [.5, t.hot, .35], [1, t.hot, .9]]) + `<g data-wake="run" opacity="0">${path(piece(C, run[0], run[1], -.9, .9), `url(#${id}r)`)}</g>` : '');
    },
    front: C => '',

    // ================= The road =================
    // The measured distances run on over the empty land, as far as the light carries.
    field(C, i) {
      const id = nid(C), t = C.t; let o = linear(id, i.x0, 0, i.x1, 0, [[0, t.field, .62], [.35, t.field, .26], [1, t.field, 0]]);
      for (const l of i.lines) if (l.main) o += rect(C.road.cx + C.road.hw(l.y) + 12, l.y - .5, i.x1 - (C.road.cx + C.road.hw(l.y) + 12), 1, 0, `url(#${id})`, `opacity="${r((C.night ? .5 : .75) * (1 - .55 * l.far))}"`);
      return o;
    },
    // The road itself is in the picture. Here are only the figures.
    road: (C, R) => R.off ? '' : R.lines.map(l => text(l.label, C.t.label)).join(''),
    // The car is in the picture too. On its roof stands the speed.
    car: (C, i) => i.texts.map((q, k) => text(q, k ? C.t.carUnit : C.t.carInk)).join(''),

    // ================= Marks on the road =================
    // Exact: a reflector that sends the light straight back.
    bar(C, m) {
      const x = m.x - m.w / 2, y = m.y - m.h / 2, col = tone(C.t.mark, m), g = tone(C.t.glow, m);
      return `<g ${m.lead ? 'data-wake="mark"' : ''}>` + spot(C, m.x, m.y, m.lead ? 40 : 24, m.lead ? 30 : 17, col, g) + rect(x - 1.5, y - 1.5, m.w + 3, m.h + 3, 3, '#000', 'opacity=".55"') + rect(x, y, m.w, m.h, 1.6, col) + rect(x + 2, m.y - m.h * .18, m.w - 4, m.h * .36, .8, tone(C.t.core, m)) + '</g>';
    },
    // Estimate or band: this stretch of the road is lit, from the least to the most distance. A window into the same road under one even lamp.
    slab(C, m) {
      const t = C.t, mk = tone(t.mark, m), ahead = m.half === 'ahead', near = ahead ? m.y1 : m.y0, far = ahead ? m.y0 : m.y1, k = ahead ? -1 : 1, R = C.road, id = nid(C), d = piece(C, m.y0, m.y1, m.f0, m.f1);
      const ends = m.open ? [near] : [near, far]; let o = '';
      if (m.faint) for (const f of [m.f0, m.f1]) o += stroke(side(C, near, far, f), mk, 1.75, 'stroke-dasharray="4 4"');
      else {
        const pic = C.pics && (m.lead ? C.pics.amber : C.pics.white), a = tone(t.lit, m), mid = m.yg == null ? .5 : (m.yg - m.y0) / (m.y1 - m.y0);
        o += path(d, C.night ? '#000' : '#0A0D0D', 'opacity=".62"') + `<clipPath id="${id}">${path(d, '#fff')}</clipPath>` + (pic ? `<image href="${pic}" width="${C.w}" height="${C.h}" preserveAspectRatio="none" clip-path="url(#${id})" opacity="${a}"/>` : '');
        // a little more light at the best guess, a little less towards the ends
        if (m.yg != null) o += linear(id + 'l', 0, m.y0, 0, m.y1, [[0, mk, .06], [Math.min(.9, Math.max(.1, mid)), mk, m.lead ? .42 : .22], [1, mk, .06]]) + path(d, `url(#${id}l)`); else o += path(d, mk, 'opacity=".12"');
      }
      if (m.open) { const x = R.cx + (m.f0 + m.f1) / 2 * R.hw(far), y = far - k * 7; o += path(chevron(x, y - k * 5, 15, ahead, 3) + chevron(x, y - k * 14, 15, ahead, 3), mk); }
      for (const y of ends) o += m.faint ? stroke(`M${onRoad(C, m.f0, y)}L${onRoad(C, m.f1, y)}`, mk, 1.75, 'stroke-dasharray="4 4"') : cross(C, y, m.f0, m.f1, mk, S.slabEnd);
      if (m.yg != null && !m.faint) {
        const w = m.lead ? S.guessLead : S.guess, hw = R.hw(m.yg), x = R.cx + (m.f0 + m.f1) / 2 * hw, l = (m.f1 - m.f0) / 2 * hw;
        o += spot(C, x, m.yg, l + (m.lead ? 26 : 12), m.lead ? 24 : 12, mk, tone(t.glow, m)) + cross(C, m.yg, m.f0, m.f1, mk, w, S.guessOut) + cross(C, m.yg, m.f0, m.f1, tone(t.core, m), w * .42, S.guessOut - 1.5);
      }
      return `<g ${m.lead ? 'data-wake="mark"' : ''}>${o}</g>`;
    },
    // Beside: the edge line next to the car burns, on each side that is possible.
    beside(C, m) {
      const w = S.bracket, c = 5, col = tone(C.t.mark, m), g = tone(C.t.glow, m), d = s => {
        const a = r(C.road.cx + s * (m.x - w * .4)), b = r(C.road.cx + s * (m.x + w * .55));
        return `M${a} ${r(m.y0)}Q${b} ${r(m.y0 + c)} ${b} ${r(m.y0 + c * 2.4)}V${r(m.y1 - c * 2.4)}Q${b} ${r(m.y1 - c)} ${a} ${r(m.y1)}`;
      };
      return m.sides.map(s => (m.faint ? '' : spot(C, C.road.cx + s * (m.x + 3), (m.y0 + m.y1) / 2, 26, (m.y1 - m.y0) * .62, col, g)) + stroke(d(s), col, w, `stroke-linecap="round" ${m.faint ? 'stroke-dasharray="1 8"' : ''}`) + (m.faint ? '' : stroke(d(s), tone(C.t.core, m), w * .36, 'stroke-linecap="round"'))).join('');
    },
    around(C, m) {
      const col = tone(C.t.mark, m), x = m.x, R = C.road; let o = '';
      for (const p of m.parts) {
        const d = piece(C, p.y0, p.y1, -p.f, p.f);
        o += stroke(d, col, 9, 'opacity=".13" stroke-linejoin="round"') + stroke(d, '#000', 5, 'opacity=".5"') + stroke(d, col, 2.25, 'stroke-linejoin="round"');
        if (p.yg != null) for (const s of [-1, 1]) o += cross(C, p.yg, s * p.f, s * p.f * .5, col, S.guess);
      }
      const box = more => rect(R.cx - x, m.y0, 2 * x, m.y1 - m.y0, 22, 'none', `stroke="${col}" ${more}`);
      return o + spot(C, R.cx, R.car, x + 40, (m.y1 - m.y0) / 2 + 36, col, tone(C.t.glow, m) * .26) + box('stroke-width="9" opacity=".14"') + box('stroke-width="3.5" stroke-dasharray="9 6"');
    },
    // No distance (R8): the painted lines at both edges of that half burn over their whole length.
    edge(C, m) {
      const R = C.road, w = m.lead ? S.edge : S.edge - 1.5, col = tone(C.t.mark, m), runs = { ahead: [[R.top + 8, R.near]], behind: [[R.far, R.bot]], both: [[R.top + 8, R.near], [R.far, R.bot]] }[m.half];
      return `<g ${m.lead ? 'data-wake="mark"' : ''}>` + runs.flatMap(([a, b]) => [-1, 1].map(s => {
        const d = side(C, a, b, s, -s * m.n * 8), dash = m.half === 'both' ? 'stroke-dasharray="11 7"' : '';
        return stroke(d, col, w + 11, 'opacity=".05"') + stroke(d, col, w + 6, 'opacity=".15"') + stroke(d, col, w, dash) + stroke(d, tone(C.t.core, m), w * .36, dash);
      })).join('') + '</g>';
    },
    // Closing fast: arrows painted on the road, from the mark to the car, brighter the nearer.
    closing(C, m) {
      const to = m.to + (m.up ? 5 : -5), n = Math.max(1, Math.floor(Math.abs(to - m.from) / 15)), st = (to - m.from) / n; let o = '';
      for (let i = 0; i < n; i++) { const y = m.from + st * (i + .5); o += path(chevron(C.road.cx, y + (m.up ? 2 : -2), C.road.hw(y) * 1.05, m.up, 4.5), C.t.mark[0], `opacity="${r(.72 + .28 * (i + 1) / n)}"`); }
      return o;
    },

    // ================= Between the road and the signs =================
    // The arm that holds the sign: it takes its light at the mark.
    link(C, l) {
      const w = l.lead ? S.linkLead : S.link, dy = l.y1 - l.y0, k = Math.sign(dy), q = Math.min(5, Math.abs(dy) / 2, l.cx - l.x0, l.x1 - l.cx), id = nid(C), col = tone(C.t.link, l);
      const d = dy ? `M${r(l.x0)} ${r(l.y0)}H${r(l.cx - q)}q${r(q)} 0 ${r(q)} ${r(k * q)}V${r(l.y1 - k * q)}q0 ${r(k * q)} ${r(q)} ${r(k * q)}H${r(l.x1)}` : `M${r(l.x0)} ${r(l.y0)}H${r(l.x1)}`;
      return stroke(d, '#000', w + 2.5, 'opacity=".55"') + (l.lead ? stroke(d, col, w + 9, 'opacity=".16"') : linear(id, l.x0, 0, l.x1, 0, [[0, tone(C.t.mark, l)], [1, col]])) + stroke(d, l.lead ? col : `url(#${id})`, w, l.dash ? 'stroke-dasharray="4 4"' : '');
    },
    stub: (C, l) => line(l.x0, l.y, l.x1, l.y, tone(C.t.link, l), S.link + .5),
    // Level with the car: a thin line with the little car, the same one as on the road.
    carline(C, i) {
      const t = C.t, h = i.h, w = h * .54, x = i.x0 + 5, y = i.y - h / 2, id = nid(C);
      return linear(id, x + w + 7, 0, i.x1, 0, [[0, t.line], [.5, t.line, .55], [1, t.line, .12]]) + rect(x + w + 7, i.y - .75, i.x1 - x - w - 7, 1.5, .75, `url(#${id})`)
        + (() => { const p = (a, b) => `${r(x + w * a)} ${r(y + h * b)}`, col = C.night ? '#A08768' : '#EDEAE0';
          return path(`M${p(.5, 0)}C${p(.80, 0)} ${p(.94, .05)} ${p(.95, .17)}L${p(.95, .30)}L${p(1.10, .35)}L${p(1.08, .41)}L${p(.95, .39)}L${p(.95, .86)}Q${p(.95, 1)} ${p(.72, 1)}L${p(.28, 1)}Q${p(.05, 1)} ${p(.05, .86)}L${p(.05, .39)}L${p(-.08, .41)}L${p(-.10, .35)}L${p(.05, .30)}L${p(.05, .17)}C${p(.06, .05)} ${p(.20, 0)} ${p(.5, 0)}ZM${p(.17, .36)}L${p(.27, .50)}L${p(.73, .50)}L${p(.83, .36)}Q${p(.5, .26)} ${p(.17, .36)}ZM${p(.27, .79)}L${p(.20, .88)}L${p(.80, .88)}L${p(.73, .79)}ZM${p(.15, .46)}L${p(.15, .80)}L${p(.21, .73)}L${p(.21, .55)}ZM${p(.85, .46)}L${p(.79, .55)}L${p(.79, .73)}L${p(.85, .80)}Z`, col, 'fill-rule="evenodd"'); })();
    },
    divider: (C, i) => text(i.text, C.t.head) + line(i.x0, i.y, i.x1, i.y, C.t.line, 1.5, 'opacity=".6"'),

    // ================= A sign =================
    // What a text of this sign really stands on, at the worst place (for the checks)
    rowBg: (C, i) => i.lead ? C.t.lead.bg : C.night ? '#1C140C' : i.quiet ? '#282C29' : '#3B3B34',
    // What is far answers cooler and a little dimmer, what is near warm and full.
    tones: (C, i, c) => { if (i.lead || i.quiet || C.night) return c; const [w, e] = lampOn(C, i), k = Math.min(1, .25 + Math.max(w, e)); return { ...c, ink: mix('#D3DBD9', '#FFFBF0', k), soft: mix('#C6CECC', '#E4E2D8', k) }; },
    row(C, i, c) {
      const id = nid(C), t = C.t, d = rect(i.x, i.y, i.w, i.h, S.row, `url(#${id})`), below = i.zone === 3 || (i.zone === 2 && i.y > C.road.car), cy = below ? i.y : i.y + i.h, [a, b] = c.plate ?? [];
      if (i.lead) {
        // full beam: hottest where the arm meets it, falling off to the far corner. The fine lattice is the reflecting sheet itself.
        const x = i.x + i.w * .06, y = below ? i.y + i.h * .22 : i.y + i.h * .78, R = Math.hypot(i.w * (i.w > 300 ? .70 : .95), i.h * .78);
        const mid = i.w * i.h > 95000 && !C.night ? c.plate[2] : i.w > 300 && !C.night ? mix(c.plate[1], c.plate[2], .6) : c.plate[1]; // a very large sign burns a little deeper, or it would light the whole car
        return radial(id, x, y, R, [[0, c.plate[0]], [.12, mix(c.plate[0], mid, .34)], [.26, mix(c.plate[0], mid, .72)], [.46, mid], [.95, c.plate[2]], [1, c.plate[2]]]) + (C.night ? '' : rect(i.x - 1, i.y - 1, i.w + 2, i.h + 2, S.row + 1, '#000', 'opacity=".5"')) + d
          + `<pattern id="${id}p" width="4" height="4" patternUnits="userSpaceOnUse"><path d="M0 0L2 2L0 4M4 0L2 2L4 4" fill="none" stroke="${C.night ? '#000' : '#6A3C00'}" stroke-opacity="${C.night ? .3 : .11}" stroke-width=".5"/><path d="M2 2L4 0H0Z" fill="#fff" fill-opacity="${C.night ? .02 : .10}"/></pattern>` + rect(i.x, i.y, i.w, i.h, S.row, `url(#${id}p)`)
          + (C.night ? rect(i.x + .75, i.y + .75, i.w - 1.5, i.h - 1.5, S.row - .75, 'none', `stroke="${t.amber}" stroke-width="1.5" opacity=".75"`) : rect(i.x + .5, i.y + .5, i.w - 1, i.h - 1, S.row - .5, 'none', 'stroke="#FFF1CC" stroke-width="1" opacity=".7"') + rect(i.x + 3.6, i.y + 3.6, i.w - 7.2, i.h - 7.2, S.row - 3.4, 'none', `stroke="${c.ink}" stroke-width="1.3" opacity=".85"`))
          + `<g data-wake="flash" opacity="0">${rect(i.x, i.y, i.w, i.h, S.row, C.night ? '#FFB24A' : '#FFFDF4')}</g>`;
      }
      const [w, e] = lampOn(C, i), q = i.quiet ? .4 : 1, dark = C.night ? '#080503' : '#090E0F', near = C.night ? mix(mix(dark, '#1E150C', w * q), '#200905', e * q) : mix(mix('#141C1D', '#45443B', w * q), '#3F1814', e * q);
      const rim = C.night ? (e > w ? '#8A2F1F' : '#8A6A48') : e > w ? '#FF6A4E' : '#FFF0D2', ra = q * (.14 + .80 * Math.max(w, e));
      // the edge that looks at the car: from the bottom (in front of the car) or the top (behind it) round the corner and up the side
      const R = S.row, k = below ? 1 : -1, y0 = below ? i.y + .6 : i.y + i.h - .6, y1 = below ? i.y + i.h - R : i.y + R, x0 = i.x + .6, edge = `M${r(i.x + i.w * .78)} ${r(y0)}H${r(x0 + R)}Q${r(x0)} ${r(y0)} ${r(x0)} ${r(y0 + k * R)}V${r(y1)}`;
      let o = linear(id, i.x, cy, i.x + i.w * .80, i.y + i.h * (below ? .8 : .2), [[0, near, .97], [.42, mix(near, dark, .52), .95], [.85, dark, .93], [1, dark, .88]]) + d
        + (i.quiet ? '' : `<pattern id="${id}p" width="4" height="4" patternUnits="userSpaceOnUse"><path d="M2 2L4 0H0Z" fill="#fff"/></pattern>` + radial(id + 'q', i.x, cy, i.w * .7, [[0, '#fff', C.night ? .04 : .075], [1, '#fff', 0]]) + `<mask id="${id}k">${rect(i.x, i.y, i.w, i.h, S.row, `url(#${id}q)`)}</mask>` + rect(i.x, i.y, i.w, i.h, S.row, `url(#${id}p)`, `mask="url(#${id}k)"`));
      // the leader's sign shines on its neighbours
      const L = C.leadQuiet ? null : C.seats.rows.find(z => z.id === C.lead), gap = L ? (L.y > i.y ? L.y - i.y - i.h : i.y - L.y - L.h) : 999;
      if (gap < 60) { const up = L.y < i.y, a = (C.night ? .10 : .24) * Math.exp(-(gap - 5) / 34) * q, ye = up ? i.y : i.y + i.h, s = up ? 1 : -1;
        o += linear(id + 'n', 0, ye, 0, ye + s * i.h * .42, [[0, t.amber, a], [.35, t.amber, a * .32], [1, t.amber, 0]]) + rect(i.x, i.y, i.w, i.h, S.row, `url(#${id}n)`) + linear(id + 'm', i.x, 0, i.x + i.w, 0, [[0, t.amber, .2], [.4, t.amber, Math.min(1, a * 4)], [.75, t.amber, a * 3], [1, t.amber, 0]]) + rect(i.x + R, ye - (up ? 0 : 1.2), i.w - 2 * R, 1.2, .6, `url(#${id}m)`); }
      return o + radial(id + 'e', i.x, cy, i.w * .80, [[0, rim, ra], [.3, rim, ra * .5], [1, rim, 0]]) + stroke(edge, `url(#${id}e)`, 1.4);
    },
    // Kind inside, direction on the rim: a glass scale of fine ticks, and a lamp where it is.
    ring(C, i, c) {
      const { cx, cy, D } = i, R = D * .34, th = D * .10, s = D * .4, at = (deg, q) => `${r(cx + q * Math.sin(deg * Math.PI / 180))} ${r(cy - q * Math.cos(deg * Math.PI / 180))}`, lead = c === C.t.lead, lamp = c.ink;
      const arc = (b, u, w, col, more = '') => stroke(`M${at(b - u, R)}A${r(R)} ${r(R)} 0 ${u > 90 ? 1 : 0} 1 ${at(b + u, R)}`, col, w, more), n = D < 60 ? 24 : 36;
      const lit = a => i.dashed || (i.point == null ? i.arcs.some(([b, u]) => Math.abs(((a - b + 540) % 360) - 180) < u + 4) : Math.abs(((a - i.point + 540) % 360) - 180) < 14);
      let ticks = ''; for (let k = 0; k < n; k++) { const a = k * 360 / n, q = k % (n / 4) ? 1.5 : 3; if (!lit(a)) ticks += `M${at(a, R - q)}L${at(a, R + 1.7)}`; }
      let o = icon(i.kind, cx - s / 2, cy - s / 2, s, c.ink, i.solid ? 'solid' : 'outline') + stroke(ticks, c.rim, lead ? 1.4 : 1.2, lead ? 'opacity=".62"' : '');
      if (i.dashed) { for (let k = 0; k < 12; k++) o += arc(k * 30, 8.5, th, lamp); return o; }
      if (i.point == null) {
        for (const [b, u] of i.arcs) o += i.faint ? [-.66, 0, .66].map(k => arc(b + u * k, u * .22, th, lamp)).join('') : arc(b, u, th, lamp);
        return o;
      }
      const b = i.point, base = R + 3, tip = base + D * .165, half = D * .092, a = b * Math.PI / 180, side = k => `${r(cx + base * Math.sin(a) + k * half * Math.cos(a))} ${r(cy - base * Math.cos(a) + k * half * Math.sin(a))}`, g = R + D * .09;
      return o + (lead ? '' : spot(C, cx + g * Math.sin(a), cy - g * Math.cos(a), D * .24, D * .24, lamp, .26)) + path(`M${side(-1)}L${at(b, tip)}L${side(1)}Z`, lamp, `stroke="${lamp}" stroke-width="2" stroke-linejoin="round"`);
    },
    sign(C, i, c) {
      const { x, y, z } = i, m = x + z / 2, h = z / 2;
      if (i.way === 'mute') return icon('muteone', x - 2, y - z * .62, z * 1.2, c.ink);
      if (i.way === 'eq') return rect(x, y - z * .32, z, z * .2, 1, c.ink) + rect(x, y + z * .12, z, z * .2, 1, c.ink);
      const bar = rect(x, y + h - z * .16, z, z * .16, .8, c.ink), top = y - h, low = y + h - z * .25, b = z * .15, a = z * .43, k = i.way === 'in';
      const [tail, tip] = k ? [top, low] : [low, top], neck = tip + (k ? -1 : 1) * a, q = i.hollow ? z * .055 : 0;
      const d = `M${r(m - b)} ${r(tail)}H${r(m + b)}V${r(neck)}H${r(m + a - q)}L${r(m)} ${r(tip + (k ? -q : q))}L${r(m - a + q)} ${r(neck)}H${r(m - b)}Z`;
      return bar + (i.hollow ? stroke(d, c.ink, z * .1, 'stroke-linejoin="round"') : path(d, c.ink));
    },
    fast(C, i, c) {
      const st = 17, n = Math.floor((i.h - 9) / st), y0 = i.y + (i.h - 9 - n * st) / 2; let o = '';
      for (let k = 0; k < n; k++) o += path(chevron(i.x + i.w / 2, y0 + st * (k + .5) - 3, i.w, false, 7), c.ink, `opacity="${r(.5 + .5 * (k + 1) / n)}"`);
      return o + rect(i.x, i.y + i.h - 5, i.w, 5, 1.5, c.ink);
    },
    stair(C, i, c) {
      const w = i.w / 8;
      return Array.from({ length: 8 }, (_, k) => { const h = i.h * (k + 1.7) / 8.7; return rect(i.x + k * w, i.y - h, w - 1.3, h, .6, k < i.n ? c.ink : c.off); }).join('');
    },
    strength(C, i, c) {
      const w = (i.w + 3) / 8;
      return Array.from({ length: 8 }, (_, k) => rect(i.x + k * w, i.y, w - 3, i.h, 1.5, k < i.n ? c.ink : c.off)).join('');
    },
    rowText(C, i, c) {
      if (!i.hollow) return text(i, i.soft ? c.soft : c.ink);
      const id = `${C.id}-h${Math.round(i.x)}-${Math.round(i.y)}`, w = Math.max(1.4, i.z * .03);
      const cut = `<filter id="${id}" x="-5%" y="-5%" width="110%" height="110%"><feMorphology in="SourceAlpha" operator="erode" radius="${r(w)}" result="in"/><feComposite in="SourceGraphic" in2="in" operator="out"/></filter>`;
      return cut + text(i, c.ink, `filter="url(#${id})"`);
    },
    chip: (C, i, c) => rect(i.x, i.y, i.w, i.h, Math.min(S.chip + i.h * .1, i.h / 2), c.chip) + text(i.label, c.chipInk, `data-bg="${c.chip}"`),

    // ================= Head line: on the sky =================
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
    // "I hear": your two headlights, on.
    dot: (C, i) => spot(C, i.x, i.y, 22, 15, C.t.white, C.night ? .3 : .55) + [-1, 1].map(f => rect(i.x + f * 4.6 - 3.1, i.y - 2.6, 6.2, 5.2, 2.6, C.t.head)).join(''),
    plate: (C, i) => rect(i.x, i.y, i.w, i.h, S.plate, C.t.on) + (i.icon ? icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, C.t.onInk) : '') + i.texts.map(q => text(q, C.t.onInk, `data-bg="${C.t.on}"`)).join(''),
    // It cannot hear: a barrier across the whole road. White reflecting board, black bars.
    deaf(C, i) {
      const t = C.t, id = C.id + '-deaf', n = Math.ceil((i.bars + i.h) / 14), bg = C.night ? '#A98E70' : '#DCD5C3'; let d = '';
      for (let k = 0; k < n; k++) d += `M${i.x + k * 14 - i.h} ${i.y + i.h}l${i.h} ${-i.h}h7l${-i.h} ${i.h}Z`;
      let o = rect(i.x, i.y, i.w, i.h, 0, bg) + `<clipPath id="${id}"><rect x="${i.x}" y="${i.y}" width="${i.bars}" height="${i.h}"/></clipPath><g clip-path="url(#${id})">${path(d, t.onInk)}</g>`;
      o += icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, t.onInk) + i.texts.map(q => text(q, t.onInk, `data-bg="${bg}"`)).join('');
      if (i.chip) o += rect(i.chip.x, i.chip.y, i.chip.w, i.chip.h, S.plate, t.onInk) + icon('soundoff', i.chip.x + 9, i.chip.y + i.chip.h / 2 - 11, 22, bg) + text(i.chip.label, bg, `data-bg="${t.onInk}"`);
      return o;
    },
    fieldText: (C, i) => text(i, i.soft ? C.t.headSoft : C.t.head),

    // ================= Keys: the dashboard under the picture =================
    // Dark soft keys whose letters are lit from behind. A key answers the lamp it belongs to: Mute the leader's amber, Stop the tail light.
    key(C, k) {
      const t = C.t, n = C.night, [a, b, c, d] = k.corners ?? Array(4).fill(S.key), id = nid(C), { x, y, w, h } = k;
      const bg = { main: n ? '#1C1205' : '#2E2410', plain: n ? '#100B07' : '#172022', dim: n ? '#090604' : '#0F1618', stop: n ? '#180604' : '#2C0E0B', on: t.on }[k.look];
      const ink = { on: t.onInk, dim: n ? '#B0987F' : '#B4BCB6' }[k.look] ?? (n ? '#C2A98C' : '#FFFBF2'), sub = { on: t.onInk, dim: ink }[k.look] ?? (n ? '#BAA287' : '#E3E1D6');
      const shape = `M${r(x + a)} ${r(y)}H${r(x + w - b)}a${b} ${b} 0 0 1 ${b} ${b}V${r(y + h - c)}a${c} ${c} 0 0 1 ${-c} ${c}H${r(x + d)}a${d} ${d} 0 0 1 ${-d} ${-d}V${r(y + a)}a${a} ${a} 0 0 1 ${a} ${-a}Z`;
      // light along the lower lip of the key, like the lamp of a switch and like the car's own tail lamp: on only while the key has something to act on
      const [lamp, a1, core] = { main: [t.amber, 1, t.hot], stop: [t.tail, 1, n ? '#C86A50' : '#FFC2B0'], plain: [t.white, n ? .26 : .34], dim: [t.white, n ? .10 : .13], on: [] }[k.look], l0 = x + d * .72, l1 = x + w - c * .72, ly = y + h - 2.2, m = (l0 + l1) / 2;
      const start = k.id === 'Start listening' ? spot(C, x + w / 2, y + 6, w * .62, 84, t.white, .34) : '';
      return start + path(shape, bg, `data-touch="${k.id}"`) + (lamp ? `<clipPath id="${id}">${path(shape, '#fff')}</clipPath><g clip-path="url(#${id})" pointer-events="none">${spot(C, m, y + h, Math.max(48, (l1 - l0) * .8), 24, lamp, (core ? n ? .24 : .42 : .22) * a1)}${linear(id + 'l', l0, 0, l1, 0, [[0, lamp, 0], [.14, lamp, a1], [.86, lamp, a1], [1, lamp, 0]])}${rect(l0, ly, l1 - l0, 6, 0, `url(#${id}l)`)}${core ? rect(l0 + (l1 - l0) * .12, ly + .6, (l1 - l0) * .76, .8, .4, core) : ''}</g>` : '')
        + `<g data-bg="${bg}">` + (k.icon ? icon(k.icon.kind, k.icon.x, k.icon.y, k.icon.z, k.look === 'main' ? t.amber : ink) : '') + k.texts.map(i => text(i, i.sub ? sub : ink)).join('') + '</g>';
    },
  };
})();
