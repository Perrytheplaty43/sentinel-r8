/* THE DIAL. You are in the middle, ahead is up. Angle = direction, distance from the middle = distance (one fixed scale).
 *
 * One law of form: THE LIT AREA IS WHERE IT CAN BE.
 *   exact place          no area, one disc on the spot, its number beside it
 *   estimate             a band from the nearest to the farthest, bright line on the estimate, tag on its middle line
 *   left or right        both sides and a strap under the speed are ONE body, one tag hangs on it
 *   side unknown         a closed ring, its tag outside the dial in a small closed ring, so it stands on no side
 *   no distance          a wedge through every distance, thick rim = the direction, tag on the rim, outside the scale
 *   nothing known        the whole dial and rim lit, one tag with one question mark
 * Closer or away: a white arrow that touches its own tag, to you or from you. Steady: none.
 *
 * Driver's question          where he finds it
 * how many, which first      count in the corner; the one white tag and the panel
 * where, how far             place on the dial and the number in the tag; again in words and a big number below
 * how sure                   the lit area; "~" and "225 to 900 ft"; "Exact +-80 ft"
 * closer or away, how soon   arrow at the tag, word in the strip; "there in 4 s"
 * speed / hearing / sound    hub / broken rings + notice / speaker key + corner word
 *
 * Weakest point: on a straight road everything is "ahead" and piles up on one spoke. Answer: the bent scale gives 60 % of the
 * radius to the first 1,000 ft; a small solver slides sector tags only nearer or farther, never sideways, keeps near inside far,
 * and keeps its last choice; only when three exact marks share one spoke does a tag leave its spot, on a line.
 */
window.DIAL = (() => {
  const DAY = { bg: '#000', g1: '#1b1e21', g2: '#3b4046', g3: '#686e74', g4: '#aeb3b8', g5: '#d3d7da', w1: '#24282c', w: '#ffffff' };
  const NIGHT = { bg: '#000', g1: '#111315', g2: '#272a2d', g3: '#4a4e52', g4: '#9a9ea2', g5: '#b3b6b9', w1: '#1a1c1e', w: '#c4c6c8' };
  let C = DAY;
  const FONT = "'Roboto Flex',Roboto,Arial,sans-serif", CAP = .711;
  const n1 = v => Math.round(v * 10) / 10, rad = d => d * Math.PI / 180, esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');

  /* ---------- text ---------- */
  let ruler; const memo = new Map();
  const style = (s, w, wd) => `font:${w} ${s}px ${FONT};font-variation-settings:'wdth' ${wd};font-variant-numeric:tabular-nums`;
  const width = (t, s, w = 600, wd = 100) => {
    const k = t + s + '|' + w + '|' + wd; if (memo.has(k)) return memo.get(k);
    if (!ruler) { document.body.insertAdjacentHTML('beforeend', '<svg width="10" height="10" style="position:absolute;left:-999px;top:0;visibility:hidden"><text xml:space="preserve"></text></svg>'); ruler = document.body.lastElementChild.firstChild; }
    ruler.setAttribute('style', style(s, w, wd)); ruler.textContent = t; const v = ruler.getComputedTextLength(); memo.set(k, v); return v;
  };
  // y = baseline
  const T = (x, y, t, s, { w = 600, wd = 100, c = C.w, a = 'start', alert = 0, bg = '' } = {}) =>
    `<text x="${n1(x)}" y="${n1(y)}" text-anchor="${a}" fill="${c}" xml:space="preserve" style="${style(s, w, wd)}"${alert ? ' data-alert' : ''}${bg ? ` data-bg="${bg}"` : ''}>${esc(t)}</text>`;
  const fit = (t, s, max, w = 600, wd = 100, minWd = 75) => { while (wd > minWd && width(t, s, w, wd) > max) wd -= 2.5; while (width(t, s, w, wd) > max && s > 19) s -= .5; return { s, wd }; };
  const icon = (k, x, y, s, c, mode = 'solid') => `<g transform="translate(${n1(x - s / 2)} ${n1(y - s / 2)}) scale(${s / 48})" style="color:${c}">${HK.glyph(k, s < 40 ? mode + '24' : mode)}</g>`;

  /* ---------- the one distance scale ---------- */
  const RINGS = [100, 300, 1000, 5280, 26400], RNAME = ['100 ft', '300 ft', '1,000 ft', '1 mi', '5 mi'], AT = [0, 42 / 144, 86 / 144, 118 / 144, 1]; // share of the radius
  const pos = d => { if (d <= RINGS[0]) return 0; for (let i = 0; i < 4; i++) if (d <= RINGS[i + 1]) return AT[i] + (AT[i + 1] - AT[i]) * Math.log(d / RINGS[i]) / Math.log(RINGS[i + 1] / RINGS[i]); return 1; };

  /* ---------- facts to words ---------- */
  const comma = v => String(v).replace(/\B(?=(\d{3})+$)/g, ',');
  const dist = a => { // number and unit, exactly as the app says it
    if (a.ft == null && !a.coarse) return null;
    const s = a.say, m = /^(.*?)\s*(ft|mi)$/.exec(s); return m ? { n: m[1].replace(/\d{4,}/, comma), u: m[2] } : { n: s, u: '' };
  };
  const side = a => {
    if (a.rel === 'unknown') return 'Direction unknown';
    if (a.rel === 'beside' && a.sideKnown === false) return 'Left or right';
    if (a.bearing != null) { const b = a.bearing, x = Math.abs(b), lr = b < 0 ? 'left' : 'right'; return x < 20 ? 'Ahead' : x <= 65 ? 'Ahead ' + lr : x < 115 ? 'Beside, ' + lr : x < 160 ? 'Behind ' + lr : 'Behind'; }
    return a.rel[0].toUpperCase() + a.rel.slice(1);
  };
  const HALF = { ahead: [0, 55], behind: [180, 55], 'ahead right': [45, 37.5], 'ahead left': [-45, 37.5] };
  const sector = a => a.bearing != null ? { mid: a.bearing, half: a.bearingUnc ?? 5, point: (a.bearingUnc ?? 5) <= 15 } : a.rel === 'unknown' ? { all: 1 } : a.rel === 'beside' ? { both: 1 } : { mid: HALF[a.rel][0], half: a.bearingUnc ?? HALF[a.rel][1] };
  const quiet = a => a.passed || a.muted;
  const trendWord = a => a.passed ? 'Passed' : a.circling ? 'Circling' : { closer: 'Closer', steady: 'Steady', away: 'Away' }[a.trend];
  const sure = a => a.coarse || a.noDistance ? '' : a.exact ? `Exact \u00b1${a.errFt} ft` : `${comma(a.minFt)} to ${comma(a.maxFt)} ft`;
  const extra = a => a.ghz ? a.ghz + ' GHz' : a.memory ? 'From memory' : a.ageMin ? `${a.ageMin} min old` : a.altFt ? `${comma(a.altFt)} ft up` : a.confidence === 'medium' ? 'likely' : '';
  const title = a => a.kind === 'r8' ? a.name + ' radar' : a.name;
  const low = t => t.replace(/^F/, 'f');

  /* ---------- small marks ---------- */
  const trendMark = (x, y, s, t, c) => { // dot = you
    const k = s / 24, L = `fill="none" stroke="${c}" stroke-width="3.6" stroke-linecap="round" stroke-linejoin="round"`;
    const g = t === 'closer' ? `<circle cx="4" cy="12" r="4" fill="${c}"/><path d="M24 12H13M18 6L12.5 12L18 18" ${L}/>` : t === 'away' ? `<circle cx="4" cy="12" r="4" fill="${c}"/><path d="M12 12H23M18 6L23.5 12L18 18" ${L}/>` : `<circle cx="4" cy="12" r="4" fill="${c}"/><path d="M13 8.5H24M13 15.5H24" ${L}/>`;
    return `<g transform="translate(${n1(x)} ${n1(y - s / 2)}) scale(${k})">${g}</g>`;
  };
  const bars = (x, y, v, h = 14, c = C.w) => Array.from({ length: 8 }, (_, i) => { const k = h * (.3 + .1 * i); return `<rect x="${n1(x + i * 7)}" y="${n1(y - k)}" width="5" height="${n1(k)}" rx="1" fill="${i < v ? c : C.g3}"/>`; }).join('');

  /* ---------- the dial ----------
   * One law: the lit area is where it can be. No area, only a disc: that exact place.
   * A tag never leaves its direction: it sits on the middle line of its doubt and slides only nearer or farther.
   * No distance: the wedge is lit through every distance and its tag rides on the rim, outside the scale.
   * No single direction: one tag, hung on you (the hub) or outside the ring, never on one side.
   */
  const hit = (a, b, m = 0) => Math.max(0, Math.min(a.x + a.w, b.x + b.w) - Math.max(a.x, b.x) + m) * Math.max(0, Math.min(a.y + a.h, b.y + b.h) - Math.max(a.y, b.y) + m);
  function dial(S, g, order, lead, seats, log) {
    const { cx, cy, R, hub } = g, rAt = i => hub + (R - hub) * AT[i], rOf = d => hub + (R - hub) * pos(d), tight = !!g.tight;
    const P = (r, d) => [cx + r * Math.sin(rad(d)), cy - r * Math.cos(rad(d))], pt = (r, d) => P(r, d).map(n1).join(' ');
    const circ = r => `M${n1(cx - r)} ${cy}a${n1(r)} ${n1(r)} 0 1 1 ${n1(2 * r)} 0a${n1(r)} ${n1(r)} 0 1 1 ${n1(-2 * r)} 0Z`;
    const ring = (r0, r1, a0, a1) => a1 - a0 >= 360 ? circ(r1) + circ(r0) : `M${pt(r1, a0)}A${n1(r1)} ${n1(r1)} 0 ${a1 - a0 > 180 ? 1 : 0} 1 ${pt(r1, a1)}L${pt(r0, a1)}A${n1(r0)} ${n1(r0)} 0 ${a1 - a0 > 180 ? 1 : 0} 0 ${pt(r0, a0)}Z`;
    const arc = (r, a0, a1) => a1 - a0 >= 360 ? circ(r) : `M${pt(r, a0)}A${n1(r)} ${n1(r)} 0 ${a1 - a0 > 180 ? 1 : 0} 1 ${pt(r, a1)}`;
    const calm = !S.alerts.length, deaf = !!S.deaf, off = S.listening === false, out = { under: '', bands: '', scale: '', lines: '', tags: '', top: '' };

    // scale: four rings, ticks every 15 degrees, one index for straight ahead
    const dash = deaf || off ? `stroke-dasharray="${n1(R * .1)} ${n1(R * .075)}"` : '';
    for (let i = calm || off ? 1 : 0; i <= 4; i++) out.scale += `<circle cx="${cx}" cy="${cy}" r="${n1(rAt(i))}" fill="none" stroke="${deaf || off ? C.g2 : C.g3}" stroke-width="${i === 4 ? 2.5 : 1.5}" ${dash}/>`;
    if (!deaf && !off) for (let d = 15; d < 360; d += 15) out.scale += `<path d="M${pt(R, d)}L${pt(R - (d % 45 ? 5 : 10), d)}" stroke="${C.g3}" stroke-width="2.5"/>`;

    // tags: size, and the places each one may take
    const n = order.length, N0 = g.num ?? (n <= 2 ? 40 : 32), HT = ns => ns + (n <= 2 ? 6 : 4), AL = tight ? 8 : n <= 2 ? 11 : 9, AW = tight ? 8 : 9, AG = 2;
    const tags = order.map(a => {
      const d = dist(a), s = sector(a), Q = quiet(a);
      return { a, s, Q, nm: d ? d.n : a.kind === 'r8' ? a.name : s.all ? '?' : '', un: d ? d.u : '', wd: a.coarse || s.all && d ? 82 : 92, sizes: [...new Set(Q ? [30, 28] : a.coarse || s.all ? [28, 26] : [N0, N0 - 4, N0 - 8, 28])].filter(v => v >= (tight ? 26 : 28) || a.coarse || s.all) };
    });
    const dims = (t, ns) => { const h = HT(ns), us = Math.max(19, Math.round(ns * .55)), nw = t.nm ? width(t.nm, ns, 700, t.wd) : 0, uw = t.un ? width(t.un, us, 600, 90) + 4 : 0; return { ns, us, nw, uw, h, w: h + (t.nm ? nw + uw + h * .4 : 0) }; };
    const inside = b => b.x >= g.x0 && b.x + b.w <= g.x1 && b.y >= g.y0 - (b.rim ? 3 : 0) && b.y + b.h <= g.y1;
    // an arrow always hugs its own tag: to you = closer, from you = away
    const arrow = (x, y, hw, hh, brg, closer, inner, body) => {
      const dir = closer ? brg + 180 : brg, side = inner ? brg + 180 : dir, s = Math.sin(rad(side)), c = -Math.cos(rad(side));
      const e = Math.min(hh / Math.max(.001, Math.abs(c)), hw / Math.max(.001, Math.abs(s))) + AG + AL / 2; let ax = x + e * s, ay = y + e * c;
      const box = (p, q) => ({ x: p - AW, y: q - AL / 2 - 1, w: 2 * AW, h: AL + 2, ax: p, ay: q, dir });
      if (body && hit(box(ax, ay), body, -4) > 0) { ax = x; ay = y + (Math.cos(rad(side)) > 0 ? -1 : 1) * (hh + AG + AL / 2); } return box(ax, ay);
    };
    const cands = t => {
      const { a, s, Q } = t, L = [], move = a.trend !== 'steady', cl = a.trend === 'closer';
      t.sizes.forEach((ns, si) => {
        const D = dims(t, ns), { w, h } = D, z = si * 7, add = (k, x, y, cost, o = {}) => L.push({ k, x, y, w, h, D, cost: cost + z, end: 'l', boxes: [{ x, y, w, h }], ...o });
        if (s.point) {
          const [x, y] = P(rOf(a.ft), s.mid); t.spot = [x, y]; const out = s.mid >= 0 ? 'right' : 'left', across = Math.abs(s.mid) < 20 ? 8 : 34;
          for (const e of ['right', 'left']) { const b = { x: e === 'right' ? x - h / 2 : x + h / 2 - w, y: y - h / 2, w, h }; add(e, b.x, b.y, e === out ? 0 : across, { end: e === 'right' ? 'l' : 'r', disc: 1, ar: move ? arrow(x, y, h / 2, h / 2, s.mid, cl, 0, b) : null });
            const up = Math.cos(rad(cl ? s.mid + 180 : s.mid)); if (move && Math.abs(up) > .5) { const px = x + (e === 'right' ? 1 : -1) * w * .42, py = y - Math.sign(up) * (h / 2 + AG + AL / 2); add(e + 'b', b.x, b.y, 5 + (e === out ? 0 : across), { end: e === 'right' ? 'l' : 'r', disc: 1, ar: { x: px - AW, y: py - AL / 2 - 1, w: 2 * AW, h: AL + 2, ax: px, ay: py, dir: cl ? s.mid + 180 : s.mid } }); } }
          if (si === t.sizes.length - 1) for (const dy of [0, -h * .6, h * .6, -h - 8, h + 8, -2 * h - 14, 2 * h + 14]) for (const dx of [-w * 1.1, -w * .8, -w * .4, 0, w * .4, w * .8, w * 1.1]) if (Math.abs(dy) > h || Math.abs(dx) > w * .6) add(`off${dx | 0},${dy | 0}`, x + dx - w / 2, y + dy - h / 2, 110 + .1 * Math.abs(dx) + 1.1 * Math.abs(dy), { tie: 1 });
        } else if (s.both || s.all) {
          add('hub', cx - w / 2, cy + hub + 6, s.all && a.ft != null ? 60 : 0, { hub: 1 });
          for (const sg of [1, -1]) { // outside the ring, in a corner: picture over number
            const ex = sg > 0 ? g.corner[1] : g.corner[0], num = { x: sg > 0 ? ex - D.nw - D.uw : ex, y: g.corner[3] - ns * CAP - 2, w: D.nw + D.uw, h: ns * CAP + 4 }, dh = h + 6, dk = { x: sg > 0 ? ex - dh : ex, y: num.y - 5 - dh, w: dh, h: dh };
            const far = (px, py) => Math.hypot(px - cx, py - cy) - R, ix = sg > 0 ? num.x : num.x + num.w, over = Math.max(0, 3 - far(ix, num.y)) + Math.max(0, dh / 2 + 3 - far(dk.x + dh / 2, dk.y + dh / 2));
            L.push({ k: 'corner' + sg, corner: sg, num, dk, D, x: Math.min(num.x, dk.x), y: dk.y, w: Math.max(num.w, h), h: num.y + num.h - dk.y, cost: (s.all && a.ft != null ? 0 : 30) + z + over * 5 + (sg < 0 ? 4 : 0), boxes: [num, dk] });
          }
          if (a.ft != null) for (const m of [-90, 90]) { const [x, y] = P(rOf(a.ft), m); add('side' + m, Math.min(Math.max(x - w / 2, g.x0), g.x1 - w), y - h / 2, 160); }
        } else if (a.noDistance) {
          for (const d of [0, 6, -6, 12, -12, 18, -18, 24, -24]) for (let r = R + 6; r > R - 60; r -= 3) { const [x, y] = P(r, s.mid + d); for (const k of move ? [0, -.27, .27] : [0]) { const ar = move ? arrow(x, y, w / 2, h / 2, s.mid + d, cl, 1) : null; if (ar) { ar.x += k * w; ar.ax += k * w; } add(`r${d},${R - r},${k}`, x - w / 2, y - h / 2, Math.abs(d) * 2.2 + (R + 6 - r) * .5 + (k ? 2 : 0), { ar, rim: 1 }); } }
        } else {
          const r0 = rOf(a.ft), top = rOf(a.maxFt) + h / 2 + 4, ds = [0, 14, -14, 26, -26, 38, -38].filter(d => Math.abs(d) <= s.half);
          for (const d of ds) for (let r = hub + h / 2 + 3; r <= top; r += 3) { const [x, y] = P(r, s.mid + d); add(`s${d},${Math.round((r - r0) / 6)}`, x - w / 2, y - h / 2, (d ? 55 + Math.abs(d) * 2 : 0) + (r - h / 2 > r0 ? 15 : 0) + Math.abs(r - r0) * .2 + Math.max(0, Math.abs(r - r0) - 14) * .8, { ar: move ? arrow(x, y, w / 2, h / 2, s.mid + d, cl) : null }); }
          const [x, y] = P(r0, s.mid); for (const e of ['right', 'left']) { const b = { x: e === 'right' ? x - h / 2 : x + h / 2 - w, y: y - h / 2, w, h }; add('d' + e, b.x, b.y, 30, { end: e === 'right' ? 'l' : 'r', disc: 1, ar: move ? arrow(x, y, h / 2, h / 2, s.mid, cl, 0, b) : null }); }
        }
      });
      if (s.both && move) t.wings = [-90, 90].map(b => { const [x, y] = P(rOf(a.maxFt), b); return arrow(x, y, 4, 4, cl ? b + 180 : b, false); }).map((o, i) => ({ ...o, dir: cl ? [90, -90][i] : [-90, 90][i] }));
      const known = a.ft != null && !s.all && !s.both; return L.filter(c => c.corner || inside(c)).map(c => ({ ...c, ft: a.ft, mid: s.mid, rr: !known ? null : c.disc || c.tie ? rOf(a.ft) : Math.hypot(c.x + c.w / 2 - cx, c.y + c.h / 2 - cy), cost: c.cost - (seats[a.id] === c.k ? 12 : 0) })).sort((p, q) => p.cost - q.cost).slice(0, 90);
    };
    tags.forEach(t => t.c = cands(t));
    const fixed = [...(g.keep ?? []), ...tags.filter(t => t.s.point).map(t => ({ x: t.spot[0] - 11, y: t.spot[1] - 11, w: 22, h: 22, of: t.a.id })), ...tags.flatMap(t => (t.wings ?? []).map(b => ({ ...b, of: t.a.id })))];
    const hubHit = (b, m) => { const x = Math.max(b.x, Math.min(cx, b.x + b.w)), y = Math.max(b.y, Math.min(cy, b.y + b.h)); return Math.max(0, hub + m - Math.hypot(x - cx, y - cy)) * 25; };
    const solo = (t, c) => { let v = c.cost; for (const b of c.boxes) { v += hubHit(b, 2); for (const f of fixed) if (f.of !== t.a.id) v += hit(b, f, 2) * 1.5; } if (c.ar) { v += hubHit(c.ar, 0); for (const f of fixed) if (f.of !== t.a.id) v += hit(c.ar, f, 0); } return v; };
    tags.forEach(t => { t.c.forEach(c => c.v = solo(t, c)); t.c.sort((p, q) => p.v - q.v); });
    const apart = (a, b) => { const ra = Math.min(a.w, a.h) / 2, rb = Math.min(b.w, b.h) / 2, dx = Math.max(0, a.x + ra - (b.x + b.w - rb), b.x + rb - (a.x + a.w - ra)); return Math.hypot(dx, Math.abs(a.y + a.h / 2 - b.y - b.h / 2)) - ra - rb; };
    const away = (a, b) => { const rb = Math.min(b.w, b.h) / 2, r = AW * .8, dx = Math.max(0, b.x + rb - a.ax, a.ax - (b.x + b.w - rb)); return Math.hypot(dx, Math.max(0, Math.abs(a.ay - b.y - b.h / 2) - (b.h / 2 - rb))) - rb - r; };
    const pair = (p, q) => { let v = 0; for (const b of p.boxes) for (const o of q.boxes) { const d = apart(b, o); v += Math.max(0, 3 - d) * 45 + Math.max(0, 9 - d) * 2; }
      if (p.rr != null && q.rr != null && Math.abs(p.mid - q.mid) < 60 && (p.rr - q.rr) * (p.ft - q.ft) < 0) v += 90; if (p.ar) for (const o of q.boxes) v += Math.max(0, 5 - away(p.ar, o)) * 14; if (q.ar) for (const b of p.boxes) v += Math.max(0, 5 - away(q.ar, b)) * 14; if (p.ar && q.ar) v += hit(p.ar, q.ar, 1); return v; };
    let best = null, steps = 0; const seq = [...tags].sort((p, q) => p.c.length - q.c.length);
    const go = (i, sum, got) => {
      if (best && sum >= best.sum || steps++ > 200000) return; if (i === seq.length) { best = { sum, got: [...got] }; return; }
      for (const c of seq[i].c) { if (best && sum + c.v >= best.sum) break; let v = c.v; for (const o of got) v += pair(c, o); if (!best || sum + v < best.sum) { got.push(c); go(i + 1, sum + v, got); got.pop(); } }
    }; go(0, 0, []); seq.forEach((t, i) => { t.at = best?.got[i] ?? t.c[0]; seats[t.a.id] = t.at?.k; });
    if (log) for (let i = 0; i < seq.length; i++) { for (let j = i + 1; j < seq.length; j++) { const v = pair({ ...seq[i].at, boxes: seq[i].at.boxes }, seq[j].at); if (v > 110) log.push(`${S.id}: ${seq[i].a.id} on ${seq[j].a.id} (${Math.round(v)})`); } log.push(`${S.id} ${seq[i].a.id}: ${seq[i].at.k} ${seq[i].at.D.ns}px`); }

    // the lit areas: widest doubt first, the leader last
    const rank = t => t.a.noDistance ? 0 : t.s.all ? 1 : t.a === lead ? 3 : 2, layer = { 0: '', 1: '' };
    for (const t of [...tags].sort((p, q) => rank(p) - rank(q))) {
      const { a, s, Q } = t, L = a === lead, edge = L ? C.w : C.g4, fill = L || a.coarse ? C.g2 : C.g1; if (s.point) continue;
      const span = s.all ? [[0, 360]] : s.both ? [[-120, -60], [60, 120]] : [[s.mid - s.half, s.mid + s.half]];
      for (const [p, q] of span) {
        if (a.noDistance) { // every distance: lit from you to the rim; the rim itself shows the direction
          out.under += `<path d="${ring(hub, R, p, q)}" fill="${s.all ? C.g2 : L ? C.w1 : C.g1}" fill-rule="evenodd"/>`;
          if (!s.all) out.lines = `<path d="M${pt(hub, p)}L${pt(R, p)}M${pt(hub, q)}L${pt(R, q)}" stroke="${L ? C.g4 : C.g3}" stroke-width="2"/>` + out.lines;
          out.lines += `<path d="${arc(R - 3, p, q)}" fill="none" stroke="${edge}" stroke-width="${L ? 11 : 9}"/>`; continue;
        }
        const r0 = rOf(a.minFt), r1 = rOf(a.maxFt);
        if (s.both) { if (p < 0) continue; const rs = hub + 9; out.bands += `<path d="M${pt(r1, 60)}A${n1(r1)} ${n1(r1)} 0 0 1 ${pt(r1, 120)}L${pt(rs, 120)}A${rs} ${rs} 0 0 1 ${pt(rs, 240)}L${pt(r1, 240)}A${n1(r1)} ${n1(r1)} 0 0 1 ${pt(r1, 300)}L${pt(r0, 300)}A${n1(r0)} ${n1(r0)} 0 1 0 ${pt(r0, 60)}Z" fill="${L ? C.g3 : C.g2}" stroke="${edge}" stroke-width="2.5" stroke-linejoin="round"/>`; continue; } // both sides and the strap are one body
        out.bands += `<path d="${ring(r0, r1, p, q)}" fill="${fill}" fill-rule="evenodd"/>`; if (!a.coarse) { const e = rOf(a.ft); out.bands += `<path d="${ring((r0 + e) / 2, (r1 + e) / 2, p, q)}" fill="${L ? C.g3 : C.g2}" fill-rule="evenodd"/>`; }
        out.bands += `<path d="${arc(r0, p, q)}M${arc(r1, p, q).slice(1)}" fill="none" stroke="${edge}" stroke-width="2.5"/>` + (a.coarse ? '' : `<path d="${arc(rOf(a.ft), p, q)}" fill="none" stroke="${edge}" stroke-width="5"/>`);
      }
      // the ends of the leader's span, as a measure: its edge lines run out to their numbers
      if (L && !s.all && !s.both && !a.noDistance && !tags.some(o => o.s.all)) { const sg = Math.cos(rad(s.mid)) > 0 ? 1 : -1, d = s.mid + sg * s.half, ends = [];
        for (const v of [a.minFt, a.maxFt]) { const str = comma(v) + ' ft', w = width(str, 19, 500, 88), r = rOf(v), d2 = d + sg * 11 * 57.3 / r, [x, y] = P(r, d2), bx = { x: x + 3, y: y + sg * 5 - 10, w: w + 4, h: 20 };
          if (tags.some(o => o.at && [...o.at.boxes, ...(o.at.ar ? [o.at.ar] : []), ...(o.wings ?? [])].some(b => hit(bx, b) > 0) || o.s.both) || fixed.some(o => hit(bx, o) > 0) || x + w + 6 > g.x1) break; ends.push({ ...bx, str, ln: sg > 0 ? arc(r, d, d2) : arc(r, d2, d) }); }
        if (ends.length === 2) t.ends = ends; }
      for (const e of t.ends ?? []) out.top += `<path d="${e.ln}" fill="none" stroke="${C.g4}" stroke-width="2.5"/><rect x="${n1(e.x)}" y="${n1(e.y)}" width="${n1(e.w)}" height="20" rx="4" fill="${C.bg}"/>` + T(e.x + 2, e.y + 10 + 19 * CAP / 2, e.str, 19, { w: 500, wd: 88, c: C.g5, alert: 1, bg: '#000' });
    }

    // the tags, the leader last
    const tri = (b, c) => `<g transform="translate(${n1(b.ax)} ${n1(b.ay)}) rotate(${n1(b.dir)})"><path d="M0 ${-AL / 2}L${AW} ${AL / 2}L0 ${AL / 2 - 2.5}L${-AW} ${AL / 2}Z" fill="${c}" stroke="${C.bg}" stroke-width="5" paint-order="stroke" stroke-linejoin="round"/></g>`;
    for (const t of [...tags].sort((p, q) => (p.a === lead) - (q.a === lead))) {
      const { a, s, at, Q } = t, L = a === lead, edge = L ? C.w : C.g4; if (!at) continue; const { ns, us, nw, h } = at.D, ic = Math.round(h * .78);
      const bf = Q ? C.bg : L ? C.w : C.g2, tf = Q ? C.g5 : L ? '#000' : C.w, mode = Q || a.confidence === 'medium' ? 'outline' : 'solid';
      if (at.corner) { const { num, dk } = at, h = dk.h; out.tags += `<circle cx="${n1(dk.x + h / 2)}" cy="${n1(dk.y + h / 2)}" r="${h / 2 - 1}" fill="none" stroke="${edge}" stroke-width="2.5"/><circle cx="${n1(dk.x + h / 2)}" cy="${n1(dk.y + h / 2)}" r="${h / 2 - 5}" fill="${edge}"/>` + icon(a.kind, dk.x + h / 2, dk.y + h / 2, ic * .74, '#000', mode) + T(num.x, g.corner[3], t.nm, ns, { w: 700, wd: t.wd, c: tf === '#000' ? C.w : tf, alert: 1, bg: '#000' }) + (t.un ? T(num.x + nw + 4, g.corner[3], t.un, us, { wd: 90, alert: 1, bg: '#000' }) : ''); continue; }
      const yb = at.y + h / 2, r = h / 2; let q = '';
      if (at.tie) { const [x, y] = t.spot, ex = Math.max(at.x + r, Math.min(x, at.x + at.w - r)), ey = y < at.y ? at.y : y > at.y + h ? at.y + h : yb; q += `<path d="M${n1(x)} ${n1(y)}L${n1(ex)} ${n1(ey)}" stroke="${C.bg}" stroke-width="9"/><path d="M${n1(x)} ${n1(y)}L${n1(ex)} ${n1(ey)}" stroke="${edge}" stroke-width="3"/><circle cx="${n1(x)}" cy="${n1(y)}" r="7" fill="${edge}" stroke="${C.bg}" stroke-width="3"/>`; }
      q += `<rect x="${n1(at.x)}" y="${n1(at.y)}" width="${n1(at.w)}" height="${h}" rx="${r}" fill="${bf}" stroke="${at.hub && s.both ? edge : C.bg}" stroke-width="${at.hub && s.both ? 5 : 6}" paint-order="stroke"/>`;
      if (Q) q += `<rect x="${n1(at.x + 1.5)}" y="${n1(at.y + 1.5)}" width="${n1(at.w - 3)}" height="${h - 3}" rx="${r - 1.5}" fill="none" stroke="${C.g4}" stroke-width="2.5" stroke-dasharray="${a.muted ? '7 6' : 'none'}"/>`;
      const ix = at.end === 'r' ? at.x + at.w - r : at.x + r, tx = at.end === 'r' ? at.x + h * .36 : at.x + h * 1.03, head = at.disc && !Q;
      if (head) q += `<circle cx="${n1(ix)}" cy="${n1(yb)}" r="${r - 2.5}" fill="${L ? '#000' : C.g4}"/>`;
      q += icon(a.kind, ix, yb, head ? ic * .86 : Q ? ic * .92 : ic, head ? (L ? C.w : '#000') : tf, mode) + T(tx, yb + ns * CAP / 2, t.nm, ns, { w: 700, wd: t.wd, c: tf, alert: 1, bg: bf }) + (t.un ? T(tx + nw + 4, yb + ns * CAP / 2, t.un, us, { w: 600, wd: 90, c: tf, alert: 1, bg: bf }) : '');
      if (at.ar) q += tri(at.ar, Q ? C.g4 : C.w); for (const b of t.wings ?? []) q += tri(b, C.w); out.tags += q;
    }

    const lit = tags.some(t => t.s.all && t.a.noDistance);
    // names of the rings on the freer lower side, on a dark patch
    const boxes = [...tags.filter(t => t.at).flatMap(t => [...t.at.boxes, ...(t.at.ar ? [t.at.ar] : []), ...(t.wings ?? []), ...(t.ends ?? [])]), ...fixed];
    const names = sg => { const got = []; for (const i of [4, 3, 2, 1]) { const w = width(RNAME[i], 19, 500, 88) + 6; for (const [k, o] of [0, -7, 7, -14, 14, -21].entries()) { if (i === 1 && o < 7 && tags.some(t => t.s.both)) continue; /* the lit sides end at that ring and say so */ const [x, y] = i < 4 ? P(rAt(i), sg * ([0, 117, 119, 127][i] + o)) : P(R + 25, sg * (131 + (o ? o / 7 : 0))), b = { i, x: x - w / 2, y: y - 10, w, h: 20, k }; if (b.x < 2 || boxes.some(c => hit({ ...b, x: b.x - 7, w: b.w + 14 }, c, 1) > 0) || got.some(c => hit(b, c, -1) > 0) || Math.hypot(Math.max(0, Math.abs(x - cx) - w / 2), y - cy) < hub + 2) continue; got.push(b); break; } } return got; };
    const worth = L => L.length * 10 - L.reduce((v, b) => v + b.k, 0), nl = names(-1), nr = names(1), keep = (seats['#side'] ?? -1) < 0, lab = worth(keep ? nl : nr) + 12 >= worth(keep ? nr : nl) ? (keep ? nl : nr) : (keep ? nr : nl); seats['#side'] = lab === nl ? -1 : 1;
    if (!off) for (const b of lab) out.top += `<rect x="${n1(b.x)}" y="${n1(b.y)}" width="${n1(b.w)}" height="${b.h}" rx="4" fill="${lit && b.i < 4 ? C.g2 : C.bg}"/>` + T(b.x + b.w / 2, b.y + b.h / 2 + 19 * CAP / 2, RNAME[b.i], 19, { w: 500, wd: 88, c: lit ? C.g5 : C.g4, a: 'middle', bg: lit && b.i < 4 ? C.g2 : '#000' });
    const idx = { x: cx - 10, y: cy - R - 8, w: 20, h: 16 }, tick = !boxes.some(o => hit(idx, o, 0) > 0); if (tick) out.top += `<path d="M${cx - 10} ${cy - R + 7}L${cx} ${cy - R - 7}L${cx + 10} ${cy - R + 7}Z" fill="${deaf || off ? C.g3 : C.w}" stroke="${C.bg}" stroke-width="5" paint-order="stroke"/>`; else out.scale += `<path d="M${pt(R, 0)}L${pt(R - 10, 0)}" stroke="${C.g3}" stroke-width="2.5"/>`;

    // the hub: speed
    if (!off) {
      const s = calm ? g.calm : g.speed, v = String(S.mph), f = fit(v, s, calm ? rAt(1) * 1.7 : hub * 1.86, 700, 95);
      const total = f.s * CAP + 6 + 19 * CAP, y0 = cy - total / 2 + f.s * CAP + 1;
      if (!calm) out.tags = `<circle cx="${cx}" cy="${cy}" r="${n1(hub - 1.5)}" fill="${C.bg}"/>` + out.tags;
      out.top += T(cx, y0, v, f.s, { w: 700, wd: f.wd, a: 'middle', bg: '#000' }) + T(cx, y0 + 6 + 19 * CAP + 1, 'mph', 19, { w: 500, wd: 92, c: C.g4, a: 'middle', bg: '#000' });
    }
    return out.under + out.scale + out.lines + out.bands + out.tags + out.top;
  }

  /* ---------- strips ---------- */
  // the leader: name, giant number, how sure, trend, seconds
  const badge = (a, x, y, s) => `<circle cx="${n1(x)}" cy="${n1(y)}" r="${s / 2}" fill="${C.w}"/>` + icon(a.kind, x, y, s * .7, '#000', a.confidence === 'medium' ? 'outline' : 'solid');
  function trendAt(a, xr, y, s, c = C.w, word = trendWord(a)) { const l = width(word, s, 600, 95), k = l + s + 7; return { w: k, q: trendMark(xr - k, y - s * CAP / 2, s, a.trend, c) + T(xr, y, word, s, { wd: 95, c, a: 'end', alert: 1 }) }; }
  const signal = (xr, y, v, h = 18) => T(xr - 63, y, 'Signal', 20, { w: 500, a: 'end', alert: 1 }) + bars(xr - 54, y, v, h);
  function leader(a, b) {
    const { x, y, w, h } = b, d = dist(a), tr = f => x + w - f, r8 = a.kind === 'r8', eta = a.etaS != null ? a.etaS + ' s' : '', ex = extra(a);
    const from = a.coarse ? '' : a.exact ? sure(a) : a.noDistance ? 'No distance' : sure(a), big = d ? d.n : r8 ? a.name : 'No distance', name = r8 ? 'R8 \u00b7 ' + ex : title(a);
    let q = `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="28" fill="${C.g1}"/>`;
    const number = (yb, max, room) => { // room = free width
      const u = d ? (max > 110 ? 40 : 28) : 0, uw = d ? width(d.u, u) + 6 : 0, f = fit(big, d || r8 ? max : Math.min(max, 60), room - uw, 700, 94, 78), nw = width(big, f.s, 700, f.wd);
      return { end: x + 14 + nw + uw, q: T(x + 14, yb, big, f.s, { w: 700, wd: f.wd, alert: 1 }) + (d ? T(x + 14 + nw + 6, yb, d.u, u, { alert: 1 }) : '') };
    };
    if (w < 300) { // small phone sideways: one narrow column
      const ic = 32, c1 = y + 9 + ic / 2; q += badge(a, x + 10 + ic / 2, c1, ic); const f = fit(name, 22, w - ic - 32, 600); q += T(x + 18 + ic, c1 + f.s * CAP / 2, name, f.s, { wd: f.wd, alert: 1 });
      q += number(c1 + ic / 2 + 3 + 73 * CAP, 73, w - 26).q; const y3 = y + h - 13, y2 = y3 - 25, l2 = [side(a), from].filter(Boolean).join(' \u00b7 ').replace(' to ', '\u2013'), f2 = fit(l2, 20, w - 28, 500); q += T(x + 14, y2, l2, f2.s, { w: 500, wd: f2.wd, alert: 1 });
      const t = trendAt(a, x + 14 + trendAt(a, 0, 0, 21).w, y3, 21); q += t.q; if (eta) q += T(tr(14), y3, 'in ' + eta, 24, { w: 700, a: 'end', alert: 1 }); else if (a.strength) q += bars(tr(68), y3, a.strength, 16);
      return q;
    }
    if (h < 176) { // four or five alerts, or a small phone
      const thin = h < 120, ic = thin ? 30 : 38, c1 = y + (thin ? 8 : 11) + ic / 2, t = trendAt(a, tr(16), c1 + 23 * CAP / 2, 23); q += badge(a, x + 12 + ic / 2, c1, ic) + t.q;
      const f = fit(name, 24, w - ic - 24 - t.w - 28, 600); q += T(x + 22 + ic, c1 + f.s * CAP / 2, name, f.s, { wd: f.wd, alert: 1 });
      const max = Math.min(98, (h - (thin ? 8 : 11) - ic - (thin ? 14 : 24)) / CAP), yb = y + h - (thin ? 11 : Math.max(16, Math.min(30, (h - 11 - ic - max * CAP) * .46))), split = a.coarse && side(a).includes(' '), l1 = split ? 'Left or' : from || ex.replace(/^l/, 'L'), n = number(yb, max, w - 34 - (split ? 66 : Math.min(width(l1, 22, 600, 88), 150))), rm = tr(16) - n.end - 12; q += n.q;
      const l2 = eta ? 'in ' + eta : split ? 'right' : side(a), f1 = fit(l1, 23, rm, split ? 500 : 600), f2 = fit(l2, 23, rm, 500);
      q += T(tr(16), yb, l2, eta ? 28 : f2.s, { w: eta ? 700 : 500, wd: eta ? 95 : f2.wd, a: 'end', alert: 1 }) + T(tr(16), yb - (split ? 27 : 31), l1, f1.s, { w: split ? 500 : 600, wd: f1.wd, a: 'end', alert: 1 });
      if (r8) q += bars(n.end + 14, yb, a.strength, 24); return q;
    }
    if (h < 290) { // two or three alerts: head, number, one line of proof
      const small = h < 200, ic = small ? 42 : 48, c1 = y + (small ? 11 : 14) + ic / 2, t = trendAt(a, tr(18), c1 + 26 * CAP / 2, 26); q += badge(a, x + 14 + ic / 2, c1, ic) + t.q;
      const f = fit(name, 28, w - ic - 30 - t.w - 30, 600); q += T(x + 26 + ic, c1 + f.s * CAP / 2, name, f.s, { wd: f.wd, alert: 1 });
      const yf = y + h - (small ? 18 : 20), top = c1 + ic / 2, lo = yf - 24 * CAP, max = Math.min(120, (lo - top - (small ? 34 : 40)) / CAP), yn = (top + lo) / 2 + max * CAP / 2, n = number(yn, max, w - (eta ? 120 : 30)); q += n.q;
      if (eta) q += T(tr(18), yn, eta, 44, { w: 700, a: 'end', alert: 1 }) + T(tr(18), yn - 44 * CAP - 11, 'there in', 24, { w: 500, a: 'end', alert: 1 });
      const words = [side(a), (from || ex).replace(/^E/, 'e'), a.exact && ex ? low(ex) : ''].filter(Boolean).join(' \u00b7 '), bw = a.strength && !eta ? 138 : 0, ff = fit(words, 24, w - 36 - bw, 500); q += T(x + 18, yf, words, ff.s, { w: 500, wd: ff.wd, alert: 1 }); if (bw) q += signal(tr(18), yf, a.strength, 20);
      return q;
    }
    // one alert: what and where, how far, how sure, which way it goes
    const ic = 72, c1 = y + 20 + ic / 2; q += badge(a, x + 18 + ic / 2, c1, ic); const f = fit(name, 36, w - ic - 52, 600); q += T(x + 34 + ic, c1 - 6, name, f.s, { wd: f.wd, alert: 1 }) + T(x + 34 + ic, c1 + 28, side(a), 28, { w: 500, alert: 1 });
    const yf = y + h - 24, yb = y + (d ? 224 : r8 ? 204 : 186), max = d ? 150 : r8 ? 130 : 60; q += number(yb, max, w - 34).q;
    if (!d && !r8) q += T(x + 18, yb + 38, 'On any side of you, near or far', 24, { w: 500, alert: 1 });
    if (d || r8) { const sub = [from || ex, a.exact && ex ? low(ex) : ''].filter(Boolean).join(' \u00b7 '), fs = fit(sub, 27, w - 36 - (a.strength ? 130 : 0), 600); q += T(x + 18, yb + 46, sub, fs.s, { wd: fs.wd, alert: 1 }); if (a.strength) q += signal(tr(18), yb + 46, a.strength, 22); }
    const t = trendAt(a, x + 18 + trendAt(a, 0, 0, 28).w, yf, 28); q += t.q;
    if (eta) q += T(tr(18), yf, eta, 40, { w: 700, a: 'end', alert: 1 }) + T(tr(18) - width(eta, 40, 700) - 9, yf, 'there in', 26, { w: 500, a: 'end', alert: 1 });
    return q;
  }
  // every other alert: one strip, always the same places
  function strip(a, b) {
    const { x, y, w, h } = b, big = h >= 70 && w > 300, thin = w < 300, is = big ? 46 : thin ? 30 : 34, ns = big ? 27 : 22, ds = big ? 20 : 19, Q = quiet(a), c = Q ? C.g5 : C.w, m = y + h / 2, tx = x + 14 + is + (thin ? 8 : 14), r8 = a.kind === 'r8';
    const d = dist(a), eta = a.etaS != null ? 'in ' + a.etaS + ' s' : '', sd = side(a), two = (...p) => p.filter(Boolean).join(' \u00b7 '); let tr = x + w - 16, q = '';
    if (b.undo) { // muted: the state and its way back stand together, the facts stay
      const uw = big ? 108 : 74, uh = big ? 58 : Math.min(58, h - 2), uy = big ? y + h - uh - 8 : m - uh / 2; q += `<g data-touch="Undo mute"><rect x="${tr - uw}" y="${uy}" width="${uw}" height="${uh}" rx="${uh / 2}" fill="${C.g2}"/>${T(tr - uw / 2, uy + uh / 2 + 22 * CAP / 2, 'Undo', 22, { a: 'middle', bg: C.g2 })}</g>`;
      if (big) { const st = 'Muted ' + a.muted, fs = fit(st, 20, uw + 8, 600); q += T(tr - uw / 2, uy - 9, st, fs.s, { wd: fs.wd, c, a: 'middle', alert: 1 }); } tr -= uw + 12;
    }
    if (b.undo && big) {
      const y1 = y + 14 + 24 * CAP, y2 = y1 + 12 + 30 * CAP, y3 = y2 + 12 + 21 * CAP, nw = d ? width(d.n, 30, 700, 90) : 0, uw = d ? width(d.u, 19, 600, 90) + 4 : 0, f = fit(title(a), 24, tr - tx, 600), t = trendAt(a, 0, 0, 22);
      q += icon(a.kind, x + 14 + is / 2, m, is, c, 'outline') + T(tx, y1, title(a), f.s, { wd: f.wd, c, alert: 1 }); if (d) q += T(tx, y2, d.n, 30, { w: 700, wd: 90, c, alert: 1 }) + T(tx + nw + 4, y2, d.u, 19, { wd: 90, c, alert: 1 }); q += trendAt(a, tx + nw + uw + (d ? 14 : 0) + t.w, y2, 22, c).q;
      return q + T(tx, y3, sd, 21, { w: 500, c, alert: 1 });
    }
    const gap = big ? 11 : 7, tot = ns * CAP + gap + ds * CAP + (thin ? 27 : 0), y1 = m - tot / 2 + ns * CAP, y2 = y1 + gap + ds * CAP, y3 = y2 + (thin ? 27 : gap + ds * CAP); q += icon(a.kind, x + 14 + is / 2, thin ? y1 + 6 : m, is, c, Q || a.confidence === 'medium' ? 'outline' : 'solid'); let r1 = 0, r2 = 0;
    if (d) { const yn = thin ? y3 : y1, uw = width(d.u, 19, 600, 90) + 4, ff = fit(d.n, big ? 36 : thin ? 30 : 28, 120, 700, 90, 78); q += T(tr, yn, d.u, 19, { wd: 90, c, a: 'end', alert: 1 }) + T(tr - uw, yn, d.n, ff.s, { w: 700, wd: ff.wd, c, a: 'end', alert: 1 }); r1 = thin ? 0 : width(d.n, ff.s, 700, ff.wd) + uw; }
    else { q += T(tr, y1, 'No distance', 21, { wd: 90, c, a: 'end', alert: 1 }); r1 = width('No distance', 21, 600, 90); }
    const tw = a.passed ? 'Passed' : eta || trendWord(a), t = trendAt(a, thin ? tx + trendAt(a, 0, 0, ds, c, tw).w : tr, thin ? y3 : y2, ds, c, tw); q += t.q; r2 = thin ? -10 : t.w;
    // the longest wording that still stands at a readable width
    const any = sd === 'Direction unknown' ? 'Any side' : sd, sp = a.muted ? 'muted ' + a.muted : extra(a) ? low(extra(a)) : a.exact || a.coarse || a.noDistance ? '' : sure(a).replace(' to ', '\u2013'), room = tr - r2 - 14 - tx;
    const tries = [two(sd, sp), two(any, sp), two(any, sp.replace(' ft', '')), two(any, sp.replace('from ', '').replace(/muted .*/, 'muted'))], det = tries.find(v => width(v, ds, 500, 78) <= room) ?? tries.at(-1), fd = fit(det, ds, room, 500);
    const f = fit(title(a), ns, tr - r1 - 14 - tx - (r8 ? 66 : 0), 600); if (r8) q += bars(tx + width(title(a), f.s, 600, f.wd) + 10, y1, a.strength, 18);
    return q + T(tx, y1, title(a), f.s, { wd: f.wd, c, alert: 1 }) + T(tx, y2, det, fd.s, { w: 500, wd: fd.wd, c: C.g5, alert: 1 });
  }
  function deafStrip(D, b) {
    const { x, y, w, h } = b, m = y + h / 2;
    return `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="22" fill="${C.w}"/>` + icon('bluetoothoff', x + 42, m, 46, '#000') + T(x + 78, m - 5, D.title, 28, { w: 700, c: '#000', bg: C.w }) + T(x + 78, m + 24, D.text, 21, { w: 500, c: '#000', bg: C.w });
  }

  /* ---------- keys ---------- */
  function keys(S, g) {
    const off = S.soundOff, live = !off && S.alerts.some(a => !quiet(a)); let q = ''; const { x, y, w, h } = g.keys;
    const key = (id, kx, ky, kw, kh, r, on, body) => `<g data-touch="${id}"><rect x="${n1(kx)}" y="${n1(ky)}" width="${n1(kw)}" height="${n1(kh)}" rx="${r}" fill="${on ? C.w : C.g1}"/>${body(kx + kw / 2, ky + kh / 2, on ? '#000' : C.w, on ? C.w : C.g1)}</g>`;
    const words = (ic, l1, l2, dim) => (mx, my, c, bg) => { const cc = dim ? C.g3 : c, ct = dim ? C.g4 : c, s = ic === 'muteone' && w > h ? 22 : 20, tw = Math.max(width(l1, s), width(l2, s)), i = w < 90 && w < h ? 0 : ic === 'muteone' && w > h ? 36 : 26, t0 = mx - (tw + (i ? i + 7 : 0)) / 2; return (i ? icon(ic, t0 + i / 2, my, i, cc) : '') + T(t0 + (i ? i + 7 : 0), my - 4, l1, s, { c: ct, bg }) + T(t0 + (i ? i + 7 : 0), my + 19, l2, s, { c: ct, bg }); };
    const mute = () => words('muteone', 'Mute', 'this', !live);
    const all = words(off ? 'soundoff' : 'sound', off ? 'All' : 'Mute', off ? 'muted' : 'all', 0);
    if (w > h) {
      const a = Math.min(h, 76), gp = w > 350 ? 10 : 8, n4 = w > 350 ? 58 : 56, m = w > 350 ? 92 : 86, b = w - a - n4 - m - 3 - gp * 2, x2 = x + a + gp, x3 = x2 + b + gp;
      q += key('Stop', x, y, a, h, h / 2, 0, (mx, my, cc) => icon('stop', mx, my, 34, cc)) + key('Mute this', x2, y, b, h, 26, live, mute(0));
      q += key('Mute all', x3, y, m, h, 14, off, all) + key('Menu: Map, Logs, Setup', x3 + m + 3, y, n4, h, 14, 0, (mx, my, cc) => icon('menu', mx, my, 32, cc));
    } else {
      const k = (h - 30) / 4, at = i => y + i * (k + 10);
      q += key('Stop', x, at(0), w, k, Math.min(w, k) / 2, 0, (mx, my, cc) => icon('stop', mx, my, 32, cc)) + key('Mute this', x, at(1), w, k, 24, live, mute(1)) + key('Mute all', x, at(2), w, k, 24, off, all) + key('Menu: Map, Logs, Setup', x, at(3), w, k, 24, 0, (mx, my, cc) => icon('menu', mx, my, 32, cc));
    }
    return q;
  }

  /* ---------- compositions ---------- */
  const GEO = {
    '412x915': { cx: 206, cy: 246, R: 194, hub: 50, speed: 54, calm: 88, x0: 6, x1: 405, y0: 40, y1: 444, area: { x: 16, y: 446, w: 380, h: 354 }, keys: { x: 16, y: 812, w: 380, h: 76 }, corner: [16, 396, 72, 438] },
    '360x640': { cx: 180, cy: 189, R: 147, hub: 40, speed: 43, calm: 72, x0: 5, x1: 355, y0: 38, y1: 338, area: { x: 12, y: 340, w: 336, h: 218 }, keys: { x: 12, y: 562, w: 336, h: 58 }, corner: [12, 348, 57, 332], tight: 1, num: 29 },
    '915x412': { cx: 306, cy: 218, R: 184, hub: 46, speed: 50, calm: 84, x0: 112, x1: 494, y0: 28, y1: 408, area: { x: 508, y: 32, w: 392, h: 366 }, keys: { x: 14, y: 34, w: 92, h: 366 }, corner: [120, 492, 50, 398] },
    '640x360': { cx: 234, cy: 192, R: 146, hub: 40, speed: 43, calm: 70, x0: 84, x1: 382, y0: 28, y1: 350, area: { x: 390, y: 28, w: 242, h: 322 }, keys: { x: 8, y: 30, w: 72, h: 320 }, corner: [86, 386, 46, 341], tight: 1, num: 29, narrow: 1 },
  };
  // the strip seats keep still: an alert keeps its seat; when the leader changes, the two alerts swap seats and nobody else moves
  function seating(S, prev) {
    const lead = S.alerts.find(a => a.id === S.leader) ?? S.alerts[0]; if (!lead) return { lead: null, order: [] };
    const by = Object.fromEntries(S.alerts.map(a => [a.id, a])), old = (prev ?? []).filter(id => by[id]);
    let ids = old.length ? [...old, ...S.alerts.map(a => a.id).filter(id => !old.includes(id))] : S.alerts.map(a => a.id);
    const i = ids.indexOf(lead.id); [ids[0], ids[i]] = [ids[i], ids[0]]; if (!prev) ids = [ids[0], ...ids.slice(1).sort((p, q) => !!quiet(by[p]) - !!quiet(by[q]))];
    return { lead, order: ids.map(id => by[id]) };
  }
  function draw(S, mem = {}) {
    C = S.night ? NIGHT : DAY; const g = GEO[S.size], [W, H] = S.size.split('x').map(Number), { lead, order } = seating(S, mem.ids), n = order.length, A = g.area, [lx, rx, ty, by] = g.corner;
    let q = `<rect width="${W}" height="${H}" fill="${C.bg}"/>`; g.keep = [];
    if (n) { // corners of the dial: how many, what the count hides
      q += T(lx, ty, String(n), 34, { w: 700, bg: '#000' }) + T(lx + width(String(n), 34, 700) + 6, ty, n === 1 ? 'alert' : 'alerts', 21, { w: 500, c: C.w, bg: '#000' }); g.keep.push({ x: lx, y: ty - 26, w: 90, h: 30 });
    }
    if (S.edition === 'lab') q += T(rx, by, 'LAB', 20, { w: 700, wd: 95, c: C.g4, a: 'end', bg: '#000' });
    const low = [S.r8 ? 'R8 linked' : '', S.hidden?.muted ? `+${S.hidden.muted} muted` : ''].filter(Boolean);
    low.forEach((t, i) => g.keep.push({ x: lx, y: by - i * 24 - 18, w: width(t, 20, 500, 95), h: 22 })); if (S.edition === 'lab') g.keep.push({ x: rx - 40, y: by - 18, w: 40, h: 22 }, { x: rx - 68, y: ty - 30, w: 72, h: 56 }); if (S.soundOff) g.keep.push({ x: rx - 92, y: by - 18, w: 92, h: 22 });
    low.forEach((t, i) => q += T(lx, by - i * 24, t, 20, { w: 500, wd: 95, c: C.g4, bg: '#000' }));
    if (S.soundOff) q += T(rx, by, 'Sound off', 21, { w: 700, a: 'end', bg: '#000' });
    q += dial(S, g, order, lead, mem.seats ??= {}, mem.log); mem.ids = order.map(a => a.id);
    if (S.edition === 'lab') { const x = rx - 66, y = ty - 30; q += `<g data-touch="Save signals"><rect x="${x}" y="${y}" width="70" height="56" rx="24" fill="${C.g1}"/>${T(x + 35, y + 25, 'Save', 19, { wd: 90, a: 'middle', bg: C.g1 })}${T(x + 35, y + 44, 'signals', 19, { wd: 85, a: 'middle', bg: C.g1 })}</g>`; }
    if (S.parked) return q + parked(S, g, W, H);
    if (!n) q += `<rect x="${A.x}" y="${A.y}" width="${A.w}" height="128" rx="28" fill="${C.g1}"/>` + T(A.x + 22, A.y + 62, 'Listening', 46, { bg: C.g1 }) + T(A.x + 23, A.y + 101, S.road ?? 'No alerts', 26, { w: 500, c: C.g4, bg: C.g1 });
    else {
      let bot = A.y + A.h; if (S.deaf) { q += deafStrip(S.deaf, { x: A.x, y: bot - 76, w: A.w, h: 76 }); bot -= 84; }
      const room = bot - A.y, rows = n - 1, thin = A.w < 300, small = A.h < 220, rh = !rows ? 0 : thin ? 78 : small ? 53 : Math.min(rows > 2 ? 66 : rows > 1 ? 82 : order[1].muted ? 104 : 92, Math.max(50, (room - 132) / rows)), lh = Math.min(room - rows * rh - (rows ? 6 : 0), rows ? 250 : 354);
      q += leader(lead, { x: A.x, y: A.y, w: A.w, h: lh }); order.slice(1).forEach((a, i) => q += strip(a, { x: A.x, y: A.y + lh + 6 + i * rh, w: A.w, h: rh, undo: a.muted && rh >= 56 }));
    }
    return q + keys(S, g);
  }
  function parked(S, g, W, H) {
    const { cx, cy, hub, R } = g, r = hub + (R - hub) / 4 - 4; let q = `<g data-touch="Start"><circle cx="${cx}" cy="${cy}" r="${r}" fill="${C.w}"/>${T(cx, cy + 36 * CAP / 2, 'Start', 36, { w: 700, c: '#000', a: 'middle', bg: C.w })}</g>`;
    q += T(cx, g.area.y + 52, 'Not listening', 42, { a: 'middle', bg: '#000' }) + T(cx, g.area.y + 90, S.text, 20, { w: 500, c: C.g4, a: 'middle', bg: '#000' });
    const { x, y, w } = g.keys, names = ['Drive', 'Map', 'Logs', 'Setup'], k = w / 4;
    return q + `<rect x="${x}" y="${y}" width="${w}" height="64" rx="32" fill="${C.g1}"/>` + names.map((t, i) => `<g data-touch="${t}"><rect x="${x + i * k + (i ? 0 : 6)}" y="${y + (i ? 0 : 6)}" width="${k - (i ? 0 : 6)}" height="${i ? 64 : 52}" rx="${i ? 32 : 26}" fill="${i ? 'transparent' : C.g2}"/>${T(x + i * k + k / 2 + (i ? 0 : 3), y + 32 + 21 * CAP / 2, t, 21, { a: 'middle', c: C.w, bg: i ? C.g1 : C.g2 })}</g>`).join('');
  }

  function mount(root, scenes) {
    root.outerHTML = scenes.map(S => `<section data-frame="${S.id}" data-size="${S.size}" data-label="${S.label}"${S.parked ? ' data-parked' : ''}><div class="scr"></div></section>`).join('');
    const paint = () => { const mem = {}; memo.clear(); for (const S of scenes) { const key = S.id.replace(/\d-/, '-'), m = S.id === 'five2-p' ? { ids: mem['five-p'].ids.slice(), seats: { ...mem['five-p'].seats } } : S.after ? { ids: mem[S.after].ids.slice(), seats: { ...mem[S.after].seats } } : {}; mem[S.id] = m; m.log = window.DIAL_LOG; const [w, h] = S.size.split('x'); document.querySelector(`[data-frame="${S.id}"] .scr`).innerHTML = `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" style="display:block">${draw(S, m)}</svg>`; } };
    paint(); Promise.all([400, 500, 600, 700].map(w => document.fonts.load(`${w} 40px 'Roboto Flex'`, 'Ag09~'))).then(paint);
  }
  return { mount, draw, GEO, pos, dist, side, sure, trendWord, seating };
})();
