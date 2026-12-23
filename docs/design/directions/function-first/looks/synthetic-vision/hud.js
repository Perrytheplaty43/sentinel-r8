/* PICTURE, the engine. A road seen from above on fixed range rings, your speed where your car is, every alert at its true bearing and
 * distance; under it (or beside it) one row per alert in the order of the road, then the keys.
 *
 *   HUD.draw(el, scene, { w, h, key, now, motion, night })   fills el with the whole screen. key = whose memory, now = seconds
 *   HUD.step(scene, key, now)    moves the memory on without drawing        HUD.forget(key)   empties it
 *   HUD.finger(key, down)        while a finger is down the mute key keeps its target
 *   HUD.forms                    how each part is drawn (forms.js). A look replaces one: HUD.forms.slab = m => svg
 *   HUD.tools                    text, glyph, rect ... for writing forms
 *
 * The law of the picture: THE LIT AREA IS WHERE IT CAN BE, AND A SIGN STANDS ONLY WHERE IT CAN BE.
 *   exact place            the pictogram sits on the spot; two wings on its ring are as wide as the doubt in bearing
 *   estimate               a slab from nearest to farthest, a bright line at the best guess, pictogram on the centre line
 *   band (100-300 ft)      the slab without the line. FAR: a slab without a far end
 *   either side            a slab and a small pictogram on each side, one strap: one alert
 *   side unknown           a closed broken ring all the way round with one question mark on it, never a pictogram
 *   no distance            nothing on the scale: the sky lights on that side. Side unknown too: an even ring of light on the land round the dial
 *   the leader's sign      always in the middle of its area. All others make room, sideways on their own ring, never past the next one
 *   a crowd                exact places closer than a sign is wide become dots on their true spots and one sign with their number
 *
 * What keeps the screen still
 *   rows     order of the road; two rows swap only when one has been past the other for 2 s
 *   leader   held 2 s unless the new one closes fast; it changes a fill and a number size, never a place
 *   seats    an alert that ends leaves its seat empty for 5 s; a new one takes it. So rows move once, not twice
 *   key      the mute key keeps its target 4 s after the leader changed, and as long as a finger is down
 *   scale    labels never move. Signs and tags step aside for them; only one that truly has its place on a label takes it
 *
 * Parts: 1 text  2 facts to words  3 memory  4 geometry  5 picture  6 rows  7 head and keys  8 draw */
window.HUD = (() => {
  const TH = window.THEME, F = {}, CAP = TH.cap, LEAST = TH.type.least;
  let C = TH.tone.day;                                                       // tones of the frame being drawn
  const n1 = v => Math.round(v * 10) / 10, n2 = v => Math.round(v * 100) / 100;
  const rad = d => d * Math.PI / 180, clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;');

  /* ===== 1 text: always measured, so nothing can run into its neighbour ===== */
  let ruler; const memo = new Map();
  // small text hardly narrows on the width axis alone: the optical size goes up as the width goes down
  const css = (s, role, wd) => `font:${TH.type[role].w} ${n1(s)}px ${TH.font};font-variation-settings:'wdth' ${wd}${s < 40 && wd < 88 ? `,'opsz' ${n1(s + (88 - wd) * 1.3)}` : ''};font-variant-numeric:tabular-nums lining-nums`;
  // the comma of a large number is a little smaller and higher, so its tail does not touch the line below
  const raise = (t, s, role) => role === 'number' && s > 55 ? esc(t).replace(/,/g, `<tspan dy="${n1(-s * .045)}" style="font-size:.85em">,</tspan><tspan dy="${n1(s * .045)}">`) + (t.includes(',') ? '</tspan>' : '') : esc(t);
  const width = (t, s, role = 'word', wd = TH.type[role].wd) => {
    const k = `${t}|${n1(s)}|${role}|${wd}`; if (memo.has(k)) return memo.get(k);
    if (!ruler) { document.body.insertAdjacentHTML('beforeend', '<svg width="9" height="9" aria-hidden="true" style="position:absolute;left:-999px;top:0;visibility:hidden"><text xml:space="preserve"></text></svg>'); ruler = document.body.lastElementChild.firstChild; }
    ruler.setAttribute('style', css(s, role, wd)); ruler.innerHTML = raise(t, s, role);
    const v = ruler.getComputedTextLength(); memo.set(k, v); return v;
  };
  // x, y = baseline. o: role, wd width axis, c colour, a anchor, alert = alert text, bg = ground the checker cannot see, hollow = outlined, filled with this tone
  const text = (x, y, t, s, o = {}) => {
    const role = o.role ?? 'word', c = o.c ?? C.ink;
    const at = `x="${n1(x)}" y="${n1(y)}" text-anchor="${o.a ?? 'start'}" xml:space="preserve" style="${css(s, role, o.wd ?? TH.type[role].wd)}${o.hollow ? `;letter-spacing:${n1(s * .05)}px` : ''}"`;
    const line = o.hollow ? ` stroke="${c}" stroke-width="${n1(Math.max(4, s * .09))}" stroke-linejoin="round"` : '';
    return `<text ${at} fill="${c}"${line}${o.alert ? ' data-alert' : ''}${o.bg ? ` data-bg="${o.bg}"` : ''}>${raise(t, s, role)}</text>`
      + (o.hollow ? `<g data-kit aria-hidden="true"><text ${at} fill="${o.hollow}">${raise(t, s, role)}</text></g>` : '');
  };
  // narrower first, then smaller, never under the least size
  const fit = (t, s, role, max, from = TH.type[role].wd) => {
    let wd = from; while (wd > TH.type[role].min && width(t, s, role, wd) > max) wd -= 2;
    while (s > LEAST && width(t, s, role, wd) > max) s = Math.max(LEAST, s - .5);
    return { t, s, role, wd, len: width(t, s, role, wd) };
  };
  const glyph = (kind, x, y, s, c, mode = 'solid') => `<g transform="translate(${n1(x - s / 2)} ${n1(y - s / 2)}) scale(${n2(s / 48)})" style="color:${c}">${HK.glyph(kind, s < 40 ? mode + '24' : mode)}</g>`;
  const rect = (x, y, w, h, r, fill, more = '') => `<rect x="${n1(x)}" y="${n1(y)}" width="${n1(w)}" height="${n1(h)}" rx="${r}" fill="${fill}" ${more}/>`;

  /* ===== 2 facts to words. Nothing here invents a fact ===== */
  const comma = v => String(v).replace(/\B(?=(\d{3})+$)/g, ',');
  const cap = t => t[0].toUpperCase() + t.slice(1), low = t => t[0].toLowerCase() + t.slice(1);
  const AHEAD = 0, BESIDE = 1, BEHIND = 2, UNKNOWN = 3;
  const group = a => a.rel === 'unknown' ? UNKNOWN : a.rel.startsWith('beside') ? BESIDE : a.rel.startsWith('ahead') ? AHEAD : BEHIND;
  const resting = a => !!(a.muted || a.passed), quiet = a => !!a.silentS, dim = a => resting(a) || quiet(a);
  const blind = a => a.ft == null && !a.coarse;                              // no distance at all
  // the distance as the app says it. A detector band has its frequency in that seat
  const distance = a => {
    if (a.kind === 'r8') return { pre: '', num: a.ghz, unit: 'GHz' };
    if (blind(a)) return { pre: '', num: 'No distance', unit: '', words: 1 };
    const m = /^(~?)([\d.,–]+) (ft|mi)$/.exec(a.say ?? '');
    return m ? { pre: m[1], num: m[2].replace(/\d{4,}/g, comma), unit: m[3] } : { pre: '', num: a.say, unit: '' };
  };
  const direction = a => {
    if (a.rel === 'unknown') return 'Direction unknown'; if (a.rel === 'beside' && !a.sideKnown) return 'Either side';
    let side = / (left|right)$/.exec(a.rel)?.[1];
    if (!side && a.bearing != null) { const b = Math.abs(a.bearing); if (Math.min(b, 180 - b) >= 20) side = a.bearing < 0 ? 'left' : 'right'; }
    return ['Ahead', 'Beside', 'Behind'][group(a)] + (side ? ' ' + side : '');
  };
  const duration = s => { if (s < 60) return `${s} s`; const h = Math.round(s / 30); return `${Math.floor(h / 2)}${h % 2 ? '½' : ''} min`; };
  /* movement: signs and words. One sign per meaning, whatever the side:
   *   closer = a full arrow that has reached the bar (you), away = a hollow arrow leaving it, steady = two lines, fast = three arrowheads on a plate. The arrow points the way it moves on the screen: down ahead of you, up behind you */
  const movement = a => {
    if (a.muted) return { t: `muted, ${a.muted} left`, brief: `${a.muted} left`, briefSign: 'mute' }; if (a.passed) return { signs: ['away'], t: 'passed' }; if (quiet(a)) return { t: `heard ${a.silentS} s ago` };
    if (a.rangeHidden || !a.trend) return null;                              // a hidden range hides this too: no word may tell how close it is
    if (a.kind === 'r8') return { signs: [a.trend], t: { closer: 'stronger', away: 'weaker' }[a.trend] ?? 'steady' };
    if (a.fastClosing) return { signs: ['fast'], t: 'closing fast', brief: 'fast' };
    if (a.trend === 'closer') return { signs: ['closer'], t: a.fixed && a.etaS != null ? `in ${duration(a.etaS)}` : 'closer', eta: a.fixed && a.etaS != null };
    if (a.trend === 'steady') return a.circling ? { signs: ['steady', 'circle'], t: 'circling' } : { signs: ['steady'], t: 'steady' };
    return { signs: ['away'], t: 'away' };
  };
  // how sure the distance is, one grammar for all. wide = room to spell it out, brief = hardly any room
  const certainty = (a, wide, brief) => {
    if (a.rangeHidden) return 'hidden below 10 mph'; if (a.kind === 'r8') return brief ? 'no distance' : 'R8, no distance'; if (blind(a)) return ''; if (a.altFt) return `${comma(a.altFt)} ft up`;
    if (a.coarse) return !a.minFt ? `under ${comma(a.maxFt)} ft` : a.maxFt == null ? `over ${comma(a.minFt)} ft` : 'rough range';
    if (!a.exact) return `${comma(a.minFt)}${wide ? ' to ' : '–'}${comma(a.maxFt)} ft`;
    return a.ageMin != null ? `${a.ageMin} min old` : a.memory ? 'from memory' : `±${comma(a.errFt)} ft`;
  };
  // the doubt about what it is stands before the name
  const nameOf = a => { const n = a.kind === 'r8' ? `${a.name} band` : a.name, w = { medium: 'Likely', low: 'Possible' }[a.confidence]; return w && a.kind !== 'r8' ? `${w} ${low(n)}` : n; };
  const twoLines = t => { const i = t.lastIndexOf(' '); return i < 0 ? [t] : [t.slice(0, i), t.slice(i + 1)]; };
  // name on the mute key, long and short. Two of the same kind: the side tells them apart, and if that is the same, the distance
  const target = (a, all) => {
    const full = a.kind === 'r8' ? `${a.name} band` : a.name, short = { patrol: 'Controller', router: 'Router', report: 'Report', aircraft: 'Aircraft' }[a.kind] ?? full;
    const twins = all.filter(b => b !== a && b.name === a.name && !b.muted), same = twins.filter(b => direction(b) === direction(a)); if (!twins.length) return [full, short];
    const where = a.rel === 'unknown' ? 'side unknown' : same.length && !blind(a) && same.every(b => reach(a) <= reach(b)) ? 'nearest' : same.length && !blind(a) && same.every(b => reach(a) >= reach(b)) ? 'farthest' : low(direction(a));
    return [`${short}, ${where}`, cap(where)];
  };

  /* ===== 3 memory: rows, leader, target of the mute key ===== */
  const mem = {}, HOLD = TH.hold;
  // distance for the order. Nobody knows how far a band is: it gets the seat next to the car line, not the far end
  const reach = a => blind(a) ? 1 : a.ft ?? (a.maxFt == null ? a.minFt * 3 : Math.sqrt(Math.max(25, a.minFt) * a.maxFt));
  const place = a => [group(a), group(a) === AHEAD ? -reach(a) : reach(a)];
  const after = (a, b) => { const p = place(a), q = place(b); return p[0] - q[0] || p[1] - q[1]; };
  function step(sc, key, now = 0) {
    const st = mem[key] ??= { order: [], last: {}, gone: {}, wait: {}, lead: null, leadAt: -99, key: null, keyAt: null, finger: false };
    const by = new Map(sc.alerts.map(a => [a.id, a])), live = a => a && !dim(a);
    // rows: seats of ended alerts stay empty for a while, a new alert takes the oldest of them
    if (!by.size) { st.order = []; st.gone = {}; }
    for (const id of st.order) if (by.has(id)) delete st.gone[id]; else st.gone[id] ??= now;
    st.order = st.order.filter(id => by.has(id) ? group(st.last[id]) === group(by.get(id)) : now - st.gone[id] < HOLD.seat);   // who crossed the car line is placed anew
    const known = id => by.get(id) ?? st.last[id];
    for (const a of sc.alerts) {
      if (!st.order.includes(a.id)) {
        const free = !st.last[a.id] && st.order.filter(id => !by.has(id)).sort((x, y) => st.gone[x] - st.gone[y])[0];
        if (free) { st.order = st.order.filter(id => id !== free); delete st.gone[free]; }
        const i = st.order.findIndex(id => after(a, known(id)) < 0); st.order.splice(i < 0 ? st.order.length : i, 0, a.id);
      }
      st.last[a.id] = a;
    }
    for (const id in st.last) if (!st.order.includes(id)) delete st.last[id];
    // two rows swap when one has been past the other long enough
    const wait = {};
    for (let i = 0; i + 1 < st.order.length; i++) {
      const [p, q] = [st.order[i], st.order[i + 1]], k = `${p}>${q}`; if (after(known(p), known(q)) <= 0) continue;
      const since = st.wait[k] ?? now; if (now - since >= HOLD.swap) { st.order[i] = q; st.order[i + 1] = p; } else wait[k] = since;
    }
    st.wait = wait;
    // leader
    const want = live(by.get(sc.leader)) ? by.get(sc.leader) : sc.alerts.find(live) ?? null, cur = by.get(st.lead);
    if ((want?.id ?? null) !== st.lead && (!live(cur) || !want || want.fastClosing || now - st.leadAt >= HOLD.leader)) { st.lead = want?.id ?? null; st.leadAt = now; }
    // target of the mute key: follows the leader, late
    if (!st.key || !sc.alerts.length) { st.key = st.lead; st.keyAt = null; }
    else if (st.key === st.lead) st.keyAt = null;
    else { st.keyAt ??= now; if (now - st.keyAt >= HOLD.key && !st.finger) { st.key = st.lead; st.keyAt = null; } }
    st.now = now; return st;
  }

  /* ===== 4 geometry. One logarithmic scale for all, never rescaled. b = bearing: 0 ahead, right positive ===== */
  const MARKS = [100, 300, 1000, 2640, 10560, 31680], BACK = 2640, FAR = 31680;   // the picture reaches 6 mi ahead and half a mile back
  const polar = g => {
    const { cx, cy, r0, k } = g, R = ft => r0 + k * (Math.log10(Math.max(100, ft)) - 2), Y = LAND.rise(g);                 // a ring is an ellipse, R wide and Y(R) high: the plan leans away from you
    const P = (r, b) => [cx + r * Math.sin(rad(b)), cy - Y(r) * Math.cos(rad(b))], at = (r, b) => P(r, b).map(n2).join(' ');
    const arc = (r, b, q) => `M${at(r, b)}A${n2(r)} ${n2(Y(r))} 0 ${q - b > 180 ? 1 : 0} 1 ${at(r, q)}`;                  // path along a ring from b to q
    const sector = (r, r2, b, q) => `${arc(r2, b, q)}L${at(r, q)}A${n2(r)} ${n2(Y(r))} 0 ${q - b > 180 ? 1 : 0} 0 ${at(r, b)}Z`;
    const circle = (r, more = '') => `<ellipse cx="${cx}" cy="${cy}" rx="${n2(r)}" ry="${n2(Y(r))}" fill="none" ${more}/>`;
    return { cx, cy, r0, R, Y, P, at, arc, sector, circle, inv: LAND.inv(g), hz: LAND.horizon(g), top: cy - Y(R(FAR)), half: LAND.roadHalf(g) };
  };
  // where it can be: null = a point, else a list of [bearing, half width]
  const doubt = a => {
    if (a.bearing != null) return (a.bearingUnc ?? 5) <= 15 ? null : [[a.bearing, a.bearingUnc]];
    const u = a.bearingUnc, side = u ?? 37.5, wide = u ?? 55;
    return { ahead: [[0, wide]], 'ahead right': [[45, side]], 'ahead left': [[-45, side]], behind: [[180, wide]], 'behind right': [[135, side]], 'behind left': [[-135, side]],
      beside: [[-90, 30], [90, 30]], 'beside left': [[-90, 30]], 'beside right': [[90, 30]] }[a.rel] ?? [[0, 180]];
  };
  /* ===== 5 picture. First who sits where, then painting from the ground up ===== */
  const apart = (x, y, b) => Math.hypot(x - clamp(x, b.x, b.x + b.w), y - clamp(y, b.y, b.y + b.h));                       // from a point to a box
  const cover = (a, b) => Math.min(Math.min(a.x + a.w, b.x + b.w) - Math.max(a.x, b.x), Math.min(a.y + a.h, b.y + b.h) - Math.max(a.y, b.y));   // overlap of two boxes
  const turn = (a, b) => Math.abs(((a - b + 540) % 360) - 180);                                                            // angle between two bearings
  const over0 = v => Math.max(0, v), sum = (list, f) => list.reduce((v, q) => v + f(q), 0);

  // Keeps discs and boxes apart. Costs are dp of overlap, 0 = free. A label of the scale costs little: rather it gives way than a sign stands far from its place
  function board(g, view) {
    const discs = [], boxes = [], [x0, y0, x1, y1] = view;
    return {
      add: o => (o.d ? discs : boxes).push(o),
      disc: (x, y, d) => over0(Math.max(x0 + d / 2 - x, x - x1 + d / 2, y0 + d / 2 - y, y - y1 + d / 2)) + over0(g.r0 + 2 + d / 2 - Math.hypot(x - g.cx, y - g.cy))
        + sum(discs, q => over0((d + q.d) / 2 + 3 - Math.hypot(x - q.x, y - q.y)))
        + sum(boxes, b => b.ft ? clamp(d / 2 - 2 - apart(x, y, b), 0, 2.5) : over0(d / 2 + 2 - apart(x, y, b))),
      box: (b, own) => over0(x0 + 2 - b.x) + over0(b.x + b.w - x1 + 2) + over0(y0 - b.y) + over0(b.y + b.h - y1) + over0(g.r0 + 3 - apart(g.cx, g.cy, b))
        + sum(discs, q => q.id === own ? 0 : over0(q.d / 2 + 3 - apart(q.x, q.y, b)))
        + sum(boxes, q => Math.min(q.ft ? 5 : 1e9, over0(cover(b, q) + 3))),
    };
  }
  // v = what a place costs by itself, cost = what stands in its way there
  const cheapest = (list, cost) => { let best = null; for (const c of list) { const s = (c.v ?? 0) + cost(c) * 8; if (!best || s < best.sum) best = { ...c, sum: s }; } return best; };

  // the seats of the scale's labels: they stand on one straight line across the rings, each breaks its own ring. 100 ft is the rim of the dial, its label stands under the car
  const scale = (g, p) => g.labels.map(([ft, t, b, dx = 0]) => {
    const role = TH.type.label, wd = g.small && t.length > 5 ? 78 : role.wd, w = width(t, LEAST, 'label', wd), h = LEAST * CAP, r = p.R(ft), rim = ft === 100, [x, y] = p.P(rim ? r + 7 + h / 2 : r, b);
    return { ft, t, wd, b, r, rim, x: x + dx - w / 2 - 2, y: y - h / 2 - 3, w: w + 4, h: h + 6 };
  });
  // the leader's tag: its distance once more, small, at its place
  const tagFor = (g, a) => {
    if (blind(a) || g.tagless || g.alone) return null;
    const q = distance(a), k = g.small ? .92 : 1, s = TH.shape.tagText * k, wd = isRange(q) ? TH.type.narrow : TH.type.number.wd;
    return { q, s, wd, h: TH.shape.tagH * k, w: numberW(q, s, wd, .9) + 16 };
  };

  function layout(sc, g, p, st, lead) {
    const view = [...g.view]; if (sc.deaf && !g.keys.side) view[1] = g.head[1] + 28;
    const [x0, y0, x1, y1] = view, bd = board(g, view), [dLead, dOther, dMany, dRest] = g.disc, marks = [], plates = [], labels = scale(g, p);
    const size = a => dim(a) ? dRest : a === lead ? dLead : st.order.length > 3 ? dMany : dOther;
    // the nearest ring on which a sign of size d stands clear of the dial: ahead and behind the plan is squeezed, there it lies farther out
    const clear = (b, d) => { let r = g.r0; for (const u = rad(b); r < g.r0 * 3 && Math.hypot(r * Math.sin(u), p.Y(r) * Math.cos(u)) < g.r0 + 2 + d / 2; r++); return r; };
    // how far the picture reaches on a bearing, m from its edge
    const edge = (b, m) => { const s = Math.sin(rad(b)), c = -Math.cos(rad(b)), up = v => g.r0 + (v - g.r0) / g.tilt; return Math.min(Math.abs(s) > .01 ? (s > 0 ? x1 - m - g.cx : x0 + m - g.cx) / s : 1e9, Math.abs(c) > .01 ? up((c > 0 ? y1 - m - g.cy : y0 + m - g.cy) / c) : 1e9); };
    const setDisc = (m, x, y, d) => { m.discs.push({ x, y, d }); bd.add({ x, y, d, id: m.a.id }); };
    const setTag = (m, t, list) => { m.tag = cheapest(list.map(c => ({ ...t, ...c })), c => bd.box(c, m.a.id)); const { x, y, w, h } = m.tag; bd.add({ x, y, w, h }); };
    labels.forEach(bd.add);

    // side unknown: one question mark on the closed ring, never a pictogram. It stands on top; if something is there it moves along the ring
    const ask = (m, r, d) => {
      m.query = true; if (marks.some(q => q !== m && q.query)) return;       // a second one shares the mark: the rows say that there are two
      const others = labels.concat(marks.flatMap(q => q.a === m.a ? [] : q.tag ? [q.tag, ...q.discs] : q.discs)), hit = t => { const [x, y] = p.P(r, t); return sum(others, q => over0(q.d ? (d + q.d) / 2 + 3 - Math.hypot(x - q.x, y - q.y) : d / 2 + 2 - apart(x, y, q))); };
      const { t } = cheapest([0, -12, 12, -24, 24, -36, 36, -48, 48, -60, 60, -75, 75, -105, 105, -130, 130, 180].map(t => ({ t, v: Math.abs(t) * .1 })), c => hit(c.t));
      setDisc(m, ...p.P(r, t), d);
    };

    // either side: a small sign in each slab, the leader's tag outside the left one. A second such alert sits further forward in the slab, at last farther out
    const sides = a => {
      const parts = doubt(a), r = Math.max(p.R(a.minFt ?? 0), g.r0 + 2), r2 = Math.max(p.R(a.maxFt ?? BACK), r + 20), d = Math.min(size(a), dMany), mid = (r + r2) / 2 + 1, spots = [];
      const m = { a, kind: 'area', parts, r, r2, best: a.ft ? p.R(a.ft) : null, strap: parts.length > 1, discs: [] }, both = c => parts.map(([b]) => p.P(c.q, b - Math.sign(b) * c.on)); marks.push(m);
      for (let q = mid; q < edge(90, d / 2 + 1); q += 3) for (const on of [0, 10, 20, 28]) spots.push({ q, on, v: (q - mid) * 1.5 + (on ? 14 + on * .4 : 0) });
      for (const [x, y] of both(cheapest(spots, c => sum(both(c), ([x, y]) => bd.disc(x, y, d))))) setDisc(m, x, y, d);
      const left = parts[0][0] < 0, t = a === lead && tagFor(g, a);
      if (t) setTag(m, t, [0, -14, 14, -28, 28].map(dy => ({ x: left ? Math.max(x0 + 3, g.cx - r2 - 7 - t.w) : Math.min(x1 - 3 - t.w, g.cx + r2 + 7), y: g.cy - t.h / 2 + dy, v: Math.abs(dy) })));
    };

    // an exact place: the sign on the spot. If that is taken it slides along its own ring, never past the next one; its wings and a stud stay on the true spot and a line along the ring ties the two
    const spotOf = a => { const b = a.bearing ?? (/left/.test(a.rel) ? -90 : 90), max = edge(b, size(a) / 2 + 1), true_ = p.R(a.ft), r = Math.min(true_, max); return { b, max, true_, r, at: p.P(r, b) }; };
    const slides = []; for (let on = 0; on <= 84; on += 3) slides.push(...(on ? [on, -on] : [0]));
    const point = a => {
      const full = size(a), { b, max, true_, r, at } = spotOf(a), un = clamp(a.bearingUnc ?? 5, 3, 50), next = MARKS.map(p.R).find(v => v > true_ + 1) ?? 1e9;
      const u = Math.max(un, Math.max(r * Math.sin(rad(un)), full / 2 + 9) / r * 180 / Math.PI), spots = [];   // u: half width of the wings, never hidden by the sign
      const crosses = on => on && [.25, .5, .75].some(i => { const [x, y] = p.P(r, b + on * i); return labels.some(l => x > l.x && x < l.x + l.w && y > l.y && y < l.y + l.h) || marks.some(q => q.discs.some(o => Math.hypot(x - o.x, y - o.y) < o.d / 2 + 2)); });
      for (const d of [full, Math.min(full, dRest)]) {                       // a smaller sign near its spot is better than a large one far away
        const less = (full - d) * .8, from = Math.max(r, clear(b, d));
        for (const on of slides) for (const more of [0, 6, 12]) { const q = Math.min(from + more, edge(b + on, d / 2 + 1)); if (more && q > next - 5) continue; spots.push({ q, d, on, v: less + more * .6 + Math.abs(on) * Math.PI / 180 * q * .16 + (crosses(on) ? 14 : 0) }); }
      }
      // signs want air between them, and leave the leader's lit arc open: a stud on the true spot says enough there
      const zone = marks.find(q => q.a === lead && q.kind === 'area' && !q.round), crowd = (x, y, d) => sum(marks, q => q.a === a ? 0 : sum(q.discs, o => over0((d + o.d) / 2 + 12 - Math.hypot(x - o.x, y - o.y)))) * .1 + (zone && a !== lead ? (() => { const [R, B] = p.inv(x, y); return zone.parts.some(([h, u]) => turn(B, h) < u) ? over0(Math.min(p.Y(zone.r2) + d * .36 - p.Y(R), p.Y(R) - p.Y(zone.r) + d * .36)) * .04 : 0; })() : 0);
      const { q, d, on } = cheapest(spots, c => { const at = p.P(c.q, b + c.on); return bd.disc(...at, c.d) + (dim(a) ? 0 : crowd(...at, c.d)); }), [x, y] = p.P(q, b + on), [sx, sy] = at, off = Math.hypot(x - sx, y - sy) > d / 2;
      const m = { a, kind: 'point', b, r, u, next, at, beyond: true_ > max + 3, discs: [], stem: off ? (on ? p.arc(r, Math.min(b, b + on), Math.max(b, b + on)) : '') + (q - r > 1 || !on ? `M${p.at(r, b + on)}L${p.at(q, b + on)}` : '') : null }; marks.push(m); setDisc(m, x, y, d); if (off) bd.add({ x: sx, y: sy, d: 6, id: a.id });
      const t = a === lead && tagFor(g, a), out = b >= 0 ? 1 : -1, tags = []; if (!t) return;
      const lean = Math.abs(b) < 24 ? -1 : out;      // near the road the tag stands on the left, where no label of the scale is
      for (const e of [out, -out]) for (const dy of [0, -10, 10, -20, 20, -30, 30, -42, 42]) {   // beside the sign, rather outside, not over the end of a wing
        const X = e > 0 ? x + d / 2 + 3 : x - d / 2 - 3 - t.w, Y = y - t.h / 2 + dy, [wx, wy] = p.P(r, b + e * u), covers = wx > X - 6 && wx < X + t.w + 6 && wy > Y - 7 && wy < Y + t.h + 7;
        tags.push({ x: X, y: Y, v: Math.abs(dy) * .3 + (e === lean ? 0 : 6) + (covers ? 8 : 0) });
      }
      for (const e of [-1, 1]) for (let dx = -60; dx <= 60; dx += 6) for (const lift of [0, 12]) tags.push({ x: x - t.w / 2 + dx, y: e < 0 ? y - d / 2 - 3 - t.h - lift : y + d / 2 + 3 + lift, v: 14 + Math.abs(dx) * .1 });   // above or below
      for (const c of tags) c.v += over0(apart(x, y, { ...c, w: t.w, h: t.h }) - d / 2 - 4) * 1.5;   // it stays at its sign
      setTag(m, t, tags);
    };
    // exact places closer together than a sign is wide: a dot on each true spot and one sign that counts them. The rows name them
    const crowded = G => {
      const dots = G.map(a => {
        const { b, r, at } = spotOf(a), { on } = cheapest(slides.map(on => ({ on, v: Math.abs(on) * .4 })), c => bd.disc(...p.P(r, b + c.on), 9)), m = { a, kind: 'point', dot: true, b, r, u: 0, next: MARKS.map(p.R).find(v => v > r + 1) ?? 1e9, at, discs: [] }; marks.push(m); setDisc(m, ...p.P(r, b + on), 10); return m; });
      const mx = sum(dots, m => m.discs[0].x) / dots.length, my = sum(dots, m => m.discs[0].y) / dots.length, d = dMany, spots = [], rs = dots.map(m => m.r), B = p.inv(mx, my)[1];
      for (const r of [Math.max(...rs), Math.min(...rs), sum(rs, v => v) / rs.length]) for (const on of slides) { const q = Math.max(r, g.r0 + 3 + d / 2), [x, y] = p.P(q, B + on); spots.push({ x, y, v: Math.hypot(x - mx, y - my) * .3 + (Math.sign(on) === -1 ? 0 : 1) }); }
      const { x, y } = cheapest(spots, c => bd.disc(c.x, c.y, d)); dots[0].count = { x, y, d, n: G.length }; bd.add({ x, y, d });
    };

    // an estimate or a band: the sign keeps to the centre line of its slab, the leader's sign to its very middle
    const area = a => {
      const [[b, u]] = doubt(a), round = u >= 180, open = a.maxFt == null, r = Math.max(p.R(a.minFt ?? 0), g.r0 + 1), r2 = open ? Math.min(p.R(BACK), edge(b, 4)) : Math.max(p.R(a.maxFt), r + 14);
      const best = a.ft ? Math.max(p.R(a.ft), r + 4) : null, d = round ? 24 : size(a), mid = best ?? (open ? r + d * .7 : (r + r2) / 2);
      const m = { a, kind: 'area', parts: [[b, u]], r, r2, best, open, round, discs: [] }; marks.push(m); if (round) return ask(m, mid, d);
      // no room there: a resting one goes, any other sits beside the line, inside its own slab
      const stay = r2 - d * .3, spots = [];
      if (a === lead) spots.push({ q: Math.max(mid, clear(b, d)), on: 0 });
      else { const end = Math.max(mid, Math.min(r2 + 30, edge(b, d / 2 + 1))); for (let q = mid; q <= end; q += 2) spots.push({ q, on: 0, v: (q - mid) * .2 + (q > stay ? 12 : 0) });
        if (!dim(a)) for (const on of [.2, -.2, .3, -.3, .5, -.5, .7, -.7]) for (let q = Math.max(r, g.r0 + 3) + d / 2; q <= Math.max(mid, end); q += 4) spots.push({ q, on: on * u, v: (q > stay ? 22 : 6) + Math.abs(on) * 14 }); }
      const seat = cheapest(spots, c => bd.disc(...p.P(c.q, b + c.on), d)); if (a === lead || !dim(a) || seat.sum - (seat.v ?? 0) < 8) { setDisc(m, ...p.P(seat.q, b + seat.on), d); if (a !== lead && seat.q > stay) m.stem = `M${p.at(mid, b)}L${p.at(seat.q, b)}`; }
      // the tag: at an end of the best-guess line, which runs on into it; or on the far side of the slab
      const t = a === lead && tagFor(g, a), back = Math.abs(b) > 90, tags = []; if (!t) return;
      for (const e of [-1, 1]) {
        const [ex, ey] = p.P(mid, b + (back ? -e : e) * u), x = e < 0 ? ex - 9 - t.w : ex + 9, wrong = Math.abs(b) > 20 && !back && Math.sign(b) !== e;
        for (const dy of [0, 8, -8, 16, -16, 26, -26, 38, -38]) for (const at of [x, clamp(x, x0 + 3, x1 - 3 - t.w)])
          tags.push({ x: at, y: ey - t.h / 2 + dy, v: Math.abs(dy) * .4 + (e < 0 ? 0 : 5) + (wrong ? 25 : 0) + Math.abs(at - x), link: at === x && best ? [[ex, ey], [e < 0 ? at + t.w - 4 : at + 4, ey + dy]] : null });
      }
      const half = Math.abs(Math.sin(rad(b))) * t.w / 2 + Math.abs(Math.cos(rad(b))) * t.h / 2;
      for (const out of [0, 10, 24]) { const [x, y] = p.P(r2 + 6 + half + out, b); tags.push({ x: x - t.w / 2, y: y - t.h / 2, v: 14 + out * .4 }); }
      setTag(m, t, tags);
    };

    // no distance: never a place on the scale. Known side: the frame outside it, with the band or the pictogram set in. Side unknown too: a band round the car
    const unplaced = a => {
      const parts = doubt(a), round = parts[0][1] >= 180, m = { a, kind: round ? 'around' : 'frame', discs: [] }; marks.push(m);
      if (round) return ask(m, g.r0 + 9 + 15, 30);
      // ahead: in the sky, along the horizon and clear of it. Behind: past the last ring. Never on a ring, so it cannot read as a distance
      m.sky = parts.map(([b, u]) => { const back = Math.abs(b) > 90, r = back ? p.R(BACK) + 11 : p.R(FAR), lift = g.small ? 9 : 12; if (back) return { b, u, back, r, d: p.arc(r, b - u, b + u), from: p.P(r, b - u), mid: p.P(r, b) };
        const xs = [b - u, b + u].map(v => clamp(g.cx + r * Math.sin(rad(v)), x0 + 4, x1 - 4)), X = (xs[0] + xs[1]) / 2; return { b, u, r, d: 'M' + Array.from({ length: 25 }, (_, i) => { const x = xs[0] + (xs[1] - xs[0]) * i / 24; return `${n1(x)} ${n1(p.hz(x) - lift)}`; }).join('L'), from: [xs[0], p.hz(xs[0]) - lift], mid: [X, p.hz(X) - lift] }; });
      m.plates = m.sky.map(({ mid: [x, y] }) => {
        const h = g.small ? 22 : 26, w = a.kind === 'r8' ? width(a.name, 24, 'number') + 20 : h + 8, top = g.view[1] - 2, foot = g.view[3];
        const o = { x: clamp(x, x0 + w / 2 + 2, x1 - w / 2 - 2) - w / 2, y: clamp(y - h / 2, top, foot - h), w, h };
        while (plates.some(q => q.y === o.y && Math.abs(q.x - o.x) < (q.w + w) / 2 + 8)) o.x += 10;   // two on one side stand next to each other
        plates.push(o); return o;
      });
    };

    // the leader first, then the near ones; what rests takes what is left
    const spot = a => !blind(a) && (a.exact || !doubt(a)), near = (a, b) => (b === lead) - (a === lead) || reach(a) - reach(b), each = (f, form) => sc.alerts.filter(f).sort(near).forEach(form);
    const slab = a => !blind(a) && !spot(a), beside = a => group(a) === BESIDE, one = a => a === lead && slab(a) && !beside(a) && !dim(a);
    const lost = a => blind(a) && doubt(a)?.[0][1] >= 180; each(a => blind(a) && !lost(a), unplaced); each(one, area); each(a => slab(a) && beside(a), sides); each(a => a === lead && spot(a) && !dim(a), point);
    const free = sc.alerts.filter(a => a !== lead && spot(a) && !dim(a)), crowds = []; const close = TH.shape.together * (g.small ? .86 : 1);
    for (const a of free) { const [x, y] = spotOf(a).at, hit = crowds.filter(G => G.some(b => { const [X, Y] = spotOf(b).at; return Math.hypot(X - x, Y - y) < close; })); for (const G of hit) crowds.splice(crowds.indexOf(G), 1); crowds.push([a, ...hit.flat()]); }
    const many = crowds.filter(G => G.length > 1); each(a => slab(a) && !beside(a) && !dim(a) && !one(a) && doubt(a)[0][1] < 180, area); many.forEach(crowded);
    each(a => free.includes(a) && !many.some(G => G.includes(a)), point); each(a => slab(a) && !beside(a) && !dim(a) && !one(a) && doubt(a)[0][1] >= 180, area); each(a => slab(a) && !beside(a) && dim(a), area); each(a => spot(a) && dim(a), point); each(lost, unplaced);   // the question mark last: it can stand anywhere on its ring

    const wingEnds = [-1, -.75, -.5, .5, .75, 1], touches = (l, x, y, d) => apart(x, y, { x: l.x, y: l.y + 2, w: l.w, h: l.h - 4 }) < d / 2;
    const tagOn = (l, t) => t.x < l.x + l.w && t.x + t.w > l.x && t.y < l.y + l.h - 2 && t.y + t.h > l.y + 2;
    const under = (l, m) => [0, .5, 1].some(i => {                           // is there a slab under the label?
      const [r, b] = p.inv(l.x + l.w * i, l.y + l.h / 2); return m.kind === 'area' && r > m.r - 5 && r < m.r2 + 5 && m.parts.some(([h, u]) => turn(b, h) < u + 4);
    });
    // the leader lies between two distances of the scale: only these two labels light up
    const main = lead && !dim(lead) && !blind(lead), lo = main && [...MARKS].reverse().find(ft => ft <= Math.max(100, lead.exact ? lead.ft : lead.minFt ?? 100)), hi = main && MARKS.find(ft => ft >= (lead.exact ? lead.ft : lead.maxFt ?? BACK) && ft !== lo), around = marks.some(m => m.kind === 'around');
    for (const l of labels) {
      l.on = !!main && (l.ft === lo || l.ft === hi);
      l.off = around && l.ft <= 300 || marks.some(m => m.discs.some(q => touches(l, q.x, q.y, q.d - 5)) || m.count && touches(l, m.count.x, m.count.y, m.count.d - 5) || m.tag && tagOn(l, m.tag) || m.kind === 'point' && !m.dot && wingEnds.some(i => touches(l, ...p.P(m.r, m.b + m.u * i), 5)));   // what truly has its place on a label takes it. No distance and no side: nothing is said about the nearest rings
      l.lit = marks.some(m => !dim(m.a) && under(l, m));
    }
    return { marks, labels };
  }

  function picture(sc, g, p, st, lead, id) {
    const { marks, labels } = layout(sc, g, p, st, lead), dead = !!sc.deaf || sc.listening === false, [x0, y0, x1, y1] = g.view;
    const ground = [], late = [], slabs = [], rests = [], signs = [], tags = [], rank = m => (m.a === lead ? 4 : 0) + (m.kind === 'point' ? 2 : 0) + (m.round ? 0 : 1) - (dim(m.a) ? 8 : 0);
    for (const m of [...marks].sort((a, b) => rank(a) - rank(b))) {
      const { a } = m, t = { c: C, id, g, night: C.dark, a, lead: a === lead, dim: dim(a), rest: resting(a), silent: quiet(a) }, stem = m.stem ? F.stem({ ...t, id, d: m.stem }) : '';
      if (m.kind === 'frame') ground.push(F.frame({ ...t, p, m }));
      if (m.kind === 'around') slabs.push(F.around({ ...t, p }));
      if (m.kind === 'area') { slabs.push((m.round ? F.ring : F.slab)({ ...t, p, m, marks: MARKS })); if (!dim(a) && a.fastClosing && !m.round && !m.strap) late.push(rush(m, g, p)); signs.push(stem); }
      if (m.kind === 'point' && !t.dim && !m.dot) { const [x, y] = p.P(m.r, m.b); slabs.push(F.pool({ ...t, x, y })); }
      if (m.kind === 'point' && !m.dot) (t.rest ? ground : signs).push(stem + F.wings({ ...t, p, m }));
      if (m.tag) tags.push(F.tag({ c: C, a, id, m: m.tag }));
      m.discs.forEach((d, i) => (t.rest ? rests : tags).push(`<g data-move="${esc(a.id)}/${i}" data-x="${n1(d.x)}" data-y="${n1(d.y)}">${m.dot ? F.dot({ ...t, ...d }) : m.query ? F.query({ ...t, ...d }) : F.disc({ ...t, ...d, body: m.kind === 'point' && !m.stem })}</g>`));
      if (m.count) tags.push(F.many({ c: C, ...m.count }));
      (m.plates ?? []).forEach(q => tags.push(F.bandPlate({ ...t, ...q })));
    }
    const shown = sc.parked ? [] : labels.filter(l => !l.off), rings = F.rings({ c: C, g, p, id, dead, calm: !sc.alerts.length, marks: MARKS, back: BACK, labels: shown });
    const clip = `<defs><clipPath id="cv-${id}"><rect x="${x0 - 2}" y="${y0 - 34}" width="${x1 - x0 + 4}" height="${y1 - y0 + 74}"/></clipPath></defs>`;
    return { marks, labels: sc.parked ? [] : labels, signs: signs.join('') + tags.join('') + late.join(''),
      svg: `${clip}<g clip-path="url(#cv-${id})">${[rings, ...ground, ...slabs, ...rests].join('')}</g>`, scale: shown.map(l => F.label({ c: C, ...l, dead })).join('') };
  }
  // closing fast: arrowheads between the sign and you. Any other movement stands in the row, once
  const rush = (m, g, p) => { const [[b]] = m.parts, d = m.discs[0], D = d ? Math.hypot(d.x - g.cx, d.y - g.cy) : 0; return F.rush({ c: C, g, b, near: d ? D - d.d / 2 - 2 : p.Y(m.r) - 2, far: d ? D + d.d / 2 + 2 : p.Y(m.r2) + 2 }); };

  /* ===== 6 rows. The engine finds a seat for every word, F.row draws them ===== */
  const unitSize = (s, share = TH.type.unit.share) => Math.max(s * share, LEAST);
  const unitRole = u => u === 'mi' ? 'mi' : u === 'GHz' ? 'GHz' : 'ft';
  const tilde = s => Math.max(LEAST, s * .74);
  function numberW(q, s, wd, share) { const u = unitSize(s, share); return (q.pre ? width('~', tilde(s), 'number') + 1 : 0) + width(q.num, s, 'number', wd) + (q.unit ? width(q.unit, u, unitRole(q.unit)) + s * .05 + 3 : 0); }
  // letters come in two widths and no other: 92 for one value, 72 for two values with a dash and for the five figures of a frequency. A leader's four figures with a ~ take 72 too, or the name would have no room
  const isRange = q => /\d–\d/.test(q.num), letters = (q, s, max, more = () => 0) => { const range = isRange(q); if (range) s *= TH.type.range; for (const wd of range || q.unit === 'GHz' ? [TH.type.narrow] : [TH.type.number.wd, TH.type.narrow]) { let z = s; while (z > 28 && numberW(q, z, wd) + more(z) > max) z -= .5; if (z >= s * .92 || wd === TH.type.narrow) return { s: z, wd, w: numberW(q, z, wd) + more(z) }; } };
  // the longest value this kind of row can get. The room is kept for it, so the name never moves or changes its letters when a digit comes or goes
  const longest = (a, q) => a.coarse ? { pre: '', num: '100–300', unit: 'ft' } : q.unit === 'ft' ? { ...q, num: '0,000' } : q.unit === 'mi' ? { ...q, num: '0.0' } : q;
  // the second line in pieces: words, signs, or the plate of a fast one. brief 1 = short words, 2 = the sign alone where it says enough; full = room for "closing fast"
  const pieces = (a, brief = 0, full = false) => {
    const m = movement(a), out = [{ t: brief && a.rel === 'unknown' ? 'Side unknown' : direction(a), role: 'word' }]; if (!m) return out;
    if (m.signs?.[0] === 'fast') return [...out, { fast: full ? m.t : m.brief, up: group(a) === BEHIND }];
    const signs = brief && m.briefSign ? [m.briefSign] : m.signs ?? [], word = brief > 1 && signs.length && !m.eta && !a.muted ? [] : [{ t: brief && m.brief || m.t, role: 'sure' }];
    return [...out, ...signs.map(k => ({ k, up: group(a) === BEHIND })), ...word];
  };
  const signW = (k, s) => s * ({ steady: .82, circle: .9, closer: .74, away: .74 }[k] ?? 1), space = (r, s) => !r ? 0 : r.k ? s * .3 : s * .52;
  const pieceW = (q, s, wd) => q.fast ? s * 1.3 + width(q.fast, s, 'key', wd) + s * .45 : q.k ? signW(q.k, s) : width(q.t, s, q.role, wd);
  const lineW = (L, s, wd) => L.reduce((v, q, i) => v + space(L[i - 1], s) + pieceW(q, s, wd), 0);
  const lay = (L, x, y, s, wd) => L.map((q, i) => { x += space(L[i - 1], s); const w = pieceW(q, s, wd), o = { ...q, x, y, s, wd, w }; x += w; return o; });
  const MILE = 5280, isFar = (a, isLead) => !isLead && !blind(a) && reach(a) > MILE;      // what is over a mile away is smaller and paler
  const toneOf = (a, isLead) => isLead ? { ink: C.leadInk, bg: C.lead, track: C.leadTrack } : { ink: resting(a) ? C.quiet : isFar(a) ? C.inkFar : C.ink, bg: C.bg, track: C.track };

  // the one template. Side by side: sign | name over direction and movement | distance over certainty. z.stack (few alerts, much room): name, then the distance as large as it goes, then the second line.
  // near = it is the nearest of several and does not lead
  const itemW = (q, s, wd) => q.bars != null ? 42 + width(`${q.bars}/8`, LEAST, 'sure', 88) : width(q.t, s, q.role, wd), itemsW = (L, s, wd) => L.reduce((v, q, i) => v + (i ? 8 : 0) + itemW(q, s, wd), 0);
  function seats(a, z, w, h, isLead, near, cap = 1e9) {
    const T = TH.type, far = isFar(a, isLead), q = distance(a), d = far ? z.farSign : z.sign, tx = 6 + z.sign + z.air, xr = w - 8, room = xr - tx, s0 = z.name, cap_ = s0 * CAP, gap0 = 9, name = t => ({ t, role: 'name' }), bars = a.kind === 'r8' && a.strength ? [{ bars: a.strength }] : [];
    const full = nameOf(a), S = q.words ? Math.max(26, z.num * .62) : isLead ? z.lead * (a.kind === 'r8' ? .86 : 1) : far ? z.far : z.num, ghost = quiet(a) ? n => n * .05 * q.num.length + 4 : () => 0, left = (L, wd) => Math.max(...L.map(l => itemsW(l, s0, wd)));
    let lines, nw, n;
    if (z.stack) { lines = [[name(full), ...bars]]; nw = T.name.wd; while (nw > T.name.min && left(lines, nw) > room) nw -= 2; n = letters(q, Math.min(S, cap), room, ghost); }
    else {
      const ways = bars.length ? [[[name(full)], bars]] : [[[name(full)]], ...(full.includes(' ') && h > s0 * 1.12 + cap_ + z.gap + z.word * CAP + 7 ? [twoLines(full).map(t => [name(t)])] : [])], last = ways.at(-1);   // a low terrace has no room for a name on two lines
      const keep = q.words ? { w: width(q.num, S, 'number') } : letters(longest(a, q), S, room - gap0 - left(last, T.name.min), ghost), open = room - gap0 - Math.max(keep.w, 0);
      nw = 0; for (const L of ways) { for (let wd = T.name.wd; wd >= T.name.min && !nw; wd -= 2) if (left(L, wd) <= open + .5) { nw = wd; lines = L; } if (nw) break; }
      if (!nw) { lines = last; nw = T.name.min; while (nw > 66 && left(lines, nw) > open) nw -= 2; }   // only where a screen of 360 dp holds seven alerts or more
      n = letters(q, Math.min(S, cap), room - gap0 - left(lines, nw), ghost);
    }
    const { s, wd } = n, step = s0 * 1.12, block = (lines.length - 1) * step + cap_, gap = z.gap + (a.muted ? 4 : movement(a)?.signs?.[0] === 'fast' ? 3 : 0), num = s * CAP, tall = z.stack ? cap_ + gap + num : Math.max(num, block), H = tall + gap + z.word * CAP, top = (h - H) / 2 - (z.lift ?? 0), foot = top + H;   // lift: letters that hang below the line need air too
    const base = z.stack ? top + tall : top + (tall + num) / 2, first = z.stack ? top + cap_ : top + (tall - block) / 2 + cap_;
    // second line: all in words; if that is too long, in brief; at last the sign without its word. "nearest" stands before the certainty; a band that is printed as two numbers needs no further word, there it stands alone
    let sure, L, lw, word = z.word; const tag = near ? width('nearest', LEAST, 'badge') : 0, uw = width('Undo', z.word, 'key') + 22, long = () => lineW(L, word, lw) + (a.muted ? uw + 8 : (sure ? 12 + width(sure, word, 'sure', lw) : 6) + (tag ? tag + 9 : 0)) > room;
    for (const [brief, size, least] of [[0, z.word, 84], ...(z.word > 20 ? [[0, 20, 84], [0, 19, 80]] : []), [0, z.word > 20 ? 19 : z.word, 74], [1, z.word, 78], [1, 19, 72], [2, 19, 70]]) { word = size; L = pieces(a, brief, !!z.stack); sure = tag && a.coarse && a.minFt && a.maxFt ? '' : certainty(a, 0, brief); lw = 94; while (lw > least && long()) lw -= 2; if (!long()) break; }
    if (long()) { a.muted ? L = L.map(q => q.t ? { ...q, t: q.t.replace(/ left$/, '') } : q) : sure = ''; lw = 94; while (lw > 70 && long()) lw -= 2; if (long() && a.muted) L = L.filter((q, i) => i < 1 || q.k); }   // too narrow for all: the certainty goes, the direction and the movement stay. Muted: 'Undo' says enough
    const parts = lines.flatMap((L, i) => { let x = tx; const y = first + i * step; return L.map(q => { const o = { ...q, x, y, s: s0, wd: nw, w: itemW(q, s0, nw) }; x += o.w + 8; return o; }); });
    return { a, h, ...toneOf(a, isLead), sign: { x: 6 + (z.sign - d) / 2, y: (h - d) / 2, d }, name: parts, line: lay(L, tx, foot, word, lw), number: { q, xr, y: base, s, wd, hollow: quiet(a) },
      sure: sure && !a.muted ? { t: sure, x: xr, y: foot, s: word, role: 'sure', wd: lw, a: 'end' } : null,
      tag: tag && !a.muted ? { t: 'nearest', x: xr - tag - (sure ? width(sure, word, 'sure', lw) + 9 : 0), y: foot, s: LEAST, role: 'badge' } : null,
      undo: a.muted ? { x: xr - uw + 2, y: foot - z.word * CAP - 7, w: uw, h: z.word * CAP + 14, s: z.word, base: foot } : null };
  }

  // one alert: the same lit terrace, only taller, with nothing on it but the distance. Sign, name and direction stand on the dark slope above it, movement and certainty on the ground below
  function solo(a, w, h) {
    const k = Math.min(1.04, h / 422, w / 380), q = distance(a), m = movement(a), bare = !m, d = (bare ? 128 : 116) * k, y0 = (bare ? 24 : 13) * k, tx = 4 + d + 20 * k, room = w - tx - 4, big = 36 * k, mid = Math.max(20, 27 * k), deck = { y: (bare ? 204 : 166) * k, h: 148 * k };
    // name and direction beside the sign
    const nm = nameOf(a), lines = width(nm, big, 'name', 88) > room ? twoLines(nm) : [nm], words = [...lines.map(t => ({ t, s: Math.max(22, big), role: 'name' })), { t: direction(a), s: mid, role: 'word' }];
    let y = y0 + (d - words.reduce((v, l, i) => v + l.s * CAP + (i ? l.s * .54 : 0), 0)) / 2; const name = words.map((l, i) => { y += (i ? l.s * .54 : 0) + l.s * CAP; return { ...fit(l.t, l.s, l.role, room), x: tx, y }; });
    // below: movement or seconds on the left, certainty on the right
    const c = certainty(a, true), ms = Math.max(22, 34 * k), foot = deck.y + deck.h + (h - deck.y - deck.h) * .5 + ms * CAP * .42, L = m ? pieces(a, 0, true).slice(1).map(v => m.eta && v.t ? { ...v, t: `there ${v.t}` } : v) : [], lw = 92;
    const sure = m && c && { ...fit(c, Math.max(20, 28 * k), 'sure', w - 26 - lineW(L, ms, lw)), x: w - 4, y: foot, a: 'end' };
    // the number fills the terrace. No distance: the two words, and why there is none
    const n = q.words ? { s: 70 * k, wd: TH.type.number.wd, w: width(q.num, 70 * k, 'number') } : letters(q, 170 * k / (isRange(q) ? TH.type.range : 1), w - 10, quiet(a) ? n => n * .05 * q.num.length + 4 : undefined), why = q.words && c ? { ...fit(cap(c), Math.max(20, 26 * k), 'sure', w - 16), a: 'middle', x: w / 2 } : null, H = n.s * CAP + (why ? 16 * k + why.s * CAP : 0), base = deck.y + (deck.h - H) / 2 + n.s * CAP; if (why) why.y = base + 16 * k + why.s * CAP;
    return { a, h, deck, ...toneOf(a, false), sign: { x: 4, y: y0, d }, name, line: lay(L, 6, foot, ms, lw), number: { q, xr: Math.min(w - 5, (w + n.w) / 2), y: base, s: n.s, wd: n.wd, hollow: quiet(a) }, sure: sure || null, why };
  }

  const LEASTROW = 50;                                                       // no row is lower; what does not fit is counted by direction
  const counts = list => [AHEAD, BESIDE, BEHIND, UNKNOWN].map(k => [k, list.filter(a => group(a) === k).length]).filter(v => v[1]);
  /* The rows lie on terraces of the land: each seat is one terrace, F.terraces paints them from far to near. The terraces keep their place when alerts change seats, only their light changes */
  function rows(sc, g, p, st, lead, id_) {
    const [x, y, w, h] = g.rows, G = TH.gap, car_ = g.small ? G.lineSmall : G.line, by = new Map(sc.alerts.map(a => [a.id, a])), known = id => by.get(id) ?? st.last[id]; let ids = [...st.order], rest = [];
    const seatOf = (a, Y) => ({ c: C, g, uid: id_, ax: x, ay: Y, night: C.dark }), group_ = (a, Y, rh, s, more) => `<g data-move="${esc(a.id)}" data-x="0" data-y="${n1(more.bedY ?? Y)}"><g transform="translate(${x} ${n1(Y)})" data-row="${esc(a.id)}" data-lead="${a === lead ? 1 : 0}" role="button" aria-label="${esc(`${a.muted ? 'Undo mute' : 'Mute'} ${target(a, sc.alerts)[0]}`)}">${rect(0, 0, w, rh, 0, 'transparent')}${F.row({ c: C, ...s, uid: id_, w, night: C.dark, lead: a === lead, dim: dim(a), ...more })}</g></g>`;
    if (sc.alerts.length === 1) {                                            // one alert: one terrace. When a second one comes it only shrinks and moves
      const a = sc.alerts[0], on = a === lead && !dim(a), s = solo(a, w, h), seat = { id: a.id, y: y + s.deck.y, h: s.deck.h, a, lead: on, dim: !on, group: group(a), over: 0, near: .6, bend: 10 }, land = [seat, { id: 'below', y: seat.y + seat.h, h: y + h - seat.y - seat.h, plain: true, near: .1, bend: 10 }];
      return { leadAt: on ? seat : null, first: seat, svg: F.terraces({ c: C, g, p, uid: id_, list: land, end: y + h, night: C.dark }) + '<!--spill-->' + group_(a, y, h, s, { alone: true, first: on, bedY: seat.y, bed: F.bed(C, land[0]) }) };
    }
    const field = h - car_;
    if (field / ids.length < LEASTROW) {                                     // the leader stays, then what is live and near
      const first = [...sc.alerts].sort((a, b) => (b === lead) - (a === lead) || dim(a) - dim(b) || reach(a) - reach(b)), keep = new Set(first.slice(0, Math.floor((field - G.more) / LEASTROW)).map(a => a.id));
      rest = sc.alerts.filter(a => !keep.has(a.id)); ids = ids.filter(id => keep.has(id));
    }
    const n = ids.length, z = TH.steps[g.by[clamp(n + (rest.length ? 1 : 0), 2, 6) - 2]], room = field - (rest.length ? G.more : 0), led = lead && !dim(lead) ? ids.indexOf(lead.id) : -1;
    const kind = ids.map(id => group(known(id))), car = kind.filter(k => k === AHEAD).length, before = led > 0 && led !== car ? z.clear ?? 0 : 0, after = led >= 0 && led < n - 1 && led + 1 !== car ? z.clear ?? 0 : 0, rh = Math.min((room - before - after) / n, z.most ?? 1e9), un = kind.some(k => k !== UNKNOWN) ? kind.indexOf(UNKNOWN) : -1;
    // the nearest one, when it does not lead: only among distances that are really known
    const real = sc.alerts.filter(a => !dim(a) && !blind(a)), near = real.length > 1 ? real.reduce((p, a) => reach(a) < reach(p) ? a : p) : null, nearest = near && near !== lead && reach(near) < reach(lead ?? near) * .8 ? near : null;
    let Y = y + over0(room - before - after - n * rh), o = '', top_ = '', carY = null; const land = [], list = [], strip = () => { carY = Y; land.push({ id: 'car', y: Y, h: car_, car: true, bend: 4 }); Y += car_; };   // few rows stand low, so the land stays open above them
    ids.forEach((id, i) => {
      if (i === car && kind.some(k => k !== UNKNOWN)) strip();
      const a = by.get(id), low = i === led + 1 ? after : 0; if (i === led) Y += before; land.push({ id, y: Y, h: rh + low, a, lead: a === lead && !dim(a), dim: !a || dim(a), group: kind[i], first: i === un, over: z.over ?? TH.shape.over, bend: land.at(-1)?.car ? Math.min(z.bend, 4.5) : z.bend, near: a ? clamp(1 - Math.log10(Math.max(100, reach(a)) / 100) / 2, 0, 1) : 0 });
      if (a) list.push({ a, id, Y: Y + low }); Y += rh + low;
    });
    if (car === n) strip();
    const top = led >= 0 && !blind(lead) ? seats(lead, z, w, rh, true, false).number.s - 3 : 1e9;      // no other number is as large as the leader's
    for (const { a, Y } of list) { const on = a === lead && !dim(a), s = group_(a, Y, rh, seats(a, z, w, rh, a === lead, a === nearest, a === lead ? 1e9 : top), { first: on, bedY: land.find(q => q.a === a).y, bed: F.bed(C, land.find(q => q.a === a)) }); if (on) top_ += s; else o += s; }   // an ended alert leaves its seat empty. A row is a target: tap mutes it, on a muted one it takes that back
    if (rest.length) o += F.more({ c: C, x: x + 8, y: Y + G.more / 2 + 8, n: rest.length, by: counts(rest) });
    const seat = land.find(q => q.lead); if (seat) seat.i = land.indexOf(seat);
    // words that slide pass behind the lit terrace, never over it: they are cut along its edge
    const beds = F.terraces({ c: C, g, p, uid: id_, list: land, end: Y, night: C.dark }), cut = F.terraces.lead, behind = s => cut ? `<clipPath id="${id_}-behind"><path clip-rule="evenodd" d="M-20 -60H${g.W + 20}V${g.H + 60}H-20Z${cut}"/></clipPath><g clip-path="url(#${id_}-behind)">${s}</g>` : s;
    return { leadAt: seat ?? null, first: land[0], svg: beds + '<!--spill-->' + behind((carY == null ? '' : `<g data-move="car" data-x="0" data-y="${n1(carY)}"><g transform="translate(${x} ${n1(carY + (seat && land[seat.i - 1]?.car ? -(seat.over / 2 + 1) : seat && land[seat.i + 1]?.car ? seat.over / 2 - .5 : 0))})">${F.carLine({ c: C, w, h: car_ })}</g></g>`) + o) + top_ };
  }

  /* ===== 7 head line and keys ===== */
  function head(sc, g) {
    const [x, y, w] = g.head, live = sc.alerts.filter(a => !a.muted), muted = (sc.hidden?.muted ?? 0) + sc.alerts.length - live.length;
    if (sc.deaf) return F.deaf({ c: C, g, side: !!g.keys.side, x: g.keys.side ? x - 6 : 0, y: g.keys.side ? 26 : 36, w: g.keys.side ? g.W - x + 6 : g.W, h: 50, ...sc.deaf });
    return F.head({ c: C, x, y, w, n: live.length, by: live.length > 1 ? counts(live) : [], muted, soundOff: !!sc.soundOff, lab: sc.edition === 'lab', link: sc.r8 });
  }
  // seats of the keys: Mute first and largest on its own plate; the others stand plain beside it, parted by a hairline. pend: 0..1, how far the change of target has come
  function keys(sc, g, st) {
    const K = g.keys, side = !!K.side, small = g.small, lab = !!sc.extraKey, G = side ? TH.gap.side : TH.gap.keys, base = { c: C, side, small, rest: !sc.alerts.length };
    const a = sc.alerts.find(a => a.id === st.key) ?? st.last[st.key] ?? null, on = sc.alerts.includes(a) && !a.muted && !sc.soundOff, pend = st.keyAt == null ? 0 : clamp((st.now - st.keyAt + 1) / (HOLD.key + 1), 0, 1);
    const list = [[F.muteKey, { a, on, pend, muted: !!a?.muted, gone: !a || dim(a), names: a ? target(a, sc.alerts) : ['no alert'] }], ...(lab ? [[F.saveKey, {}]] : []), [F.allKey, { off: !!sc.soundOff }], [F.menuKey, {}], [F.stopKey, {}]];
    // sizes of all but the first, which takes the rest
    const sizes = side ? (lab ? [58, 56, 56, 58] : small ? [70, 56, 58] : [70, 62, 70]) : lab ? [70, 56, 56, 56] : small ? [58, 56, 56] : [58, 56, 58], gap = i => i === 0 ? G : side ? G : 0;
    sizes.unshift((side ? K.h : K.w) - sum(sizes, v => v) - G - (side ? G * (sizes.length - 1) : 0)); let at = side ? K.y : K.x, o = '';
    list.forEach(([f, m], i) => { const box = side ? { x: K.x, y: at, w: K.w, h: sizes[i] } : { x: at, y: K.y, w: sizes[i], h: K.h }; if (i > 1) o += F.part({ c: C, side, ...(side ? { x: K.x + 18, y: at - G / 2, len: K.w - 36 } : { x: at, y: K.y + K.h * .27, len: K.h * .46 }) }); o += f({ ...base, ...m, ...box }); at += sizes[i] + gap(i); });
    return o;
  }

  /* ===== 8 draw ===== */
  let uid = 0;
  function draw(el, sc, opt) {
    const { w: W, h: H, key = sc.id, now = 0, motion } = opt, g = { ...TH.geo[`${W}x${H}`], W, H }, p = polar(g), id = el.dataset.uid ??= 'h' + ++uid; C = TH.tone[opt.night ?? sc.night ? 'night' : 'day'];
    const st = step(sc, key, now), lead = sc.alerts.find(a => a.id === st.lead) ?? null, calm = !sc.alerts.length, side = !!g.keys.side, dead = !!sc.deaf || sc.listening === false, night = !!C.dark;
    if (lead?.fastClosing) C = { ...C, ...C.hot };                           // closing fast: every amber thing on the screen turns to hot orange at once
    g.alone = sc.alerts.length === 1; if (sc.deaf && side) g.rows = [g.rows[0], g.rows[1] + 28, g.rows[2], g.rows[3] - 28];
    const old = {}; if (motion) el.querySelectorAll('[data-move]').forEach(e => old[e.dataset.move] = [+e.dataset.x, +e.dataset.y, +(e.dataset.h ?? 0)]);
    const open = calm && !side && !sc.parked, ground = side ? H : g.rows[1] + g.rows[3], y1 = open ? ground + 4 : sc.parked && !side ? g.rows[1] + g.rows[3] * (g.small ? .24 : .33) : side ? g.view[3] - 2 : g.view[3] + 190;   // open: nothing below the picture, the road runs on to the last terrace
    const pic = picture(sc, g, p, st, lead, id), list = calm || sc.parked ? null : rows(sc, g, p, st, lead, id), main = lead && pic.marks.find(m => m.a === lead);
    const spill = main && list.leadAt ? F.spill({ c: C, g, p, id, m: main, seat: list.leadAt, first: list.first }) : { under: '', over: '' }, rowsSvg = list?.svg.replace('<!--spill-->', spill.over) ?? '';
    const road = (calm || sc.parked ? '' : F.veil({ c: C, g, W, H, alone: g.alone })) + F.road({ c: C, g, p, id, calm, y1, fade: open ? 60 : side ? 40 : sc.parked ? 110 : 180, dashTo: open ? g.rows[1] + g.rows[3] * .46 : side ? y1 : g.view[3] + 20, dead, labels: pic.labels }) + spill.under;
    const strip = side ? F.strip({ c: C, g, H }) : calm || sc.parked ? F.terraces({ c: C, g, p, uid: id, list: [], end: ground, night }) : '';      // the ground the keys stand on
    const body = sc.parked ? F.parked({ c: C, sc, g, p, uid: id }) : F.hub({ c: C, g, mph: sc.mph ?? 0, dead, toward: main ? main.b ?? main.parts?.[0]?.[0] ?? main.sky?.[0]?.b ?? null : null, both: main?.strap || main?.round || main?.kind === 'around' }) + (side ? '' : pic.scale) + pic.signs + (calm ? F.calm({ c: C, sc, g }) : rowsSvg) + (side ? pic.scale : '') + keys(sc, g, st);      // sideways the outermost labels stand over the fading edge of the terraces
    const light = dead ? 'dead' : 'dusk', sig = `${W}x${H}${light}${night}`; let root = el.firstElementChild;
    if (root?.dataset.sig !== sig) { el.innerHTML = `<svg data-sig="${sig}" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" style="display:block;background:${C.bg}" role="img"><defs>${F.lights({ g, id, W, H, light, night })}</defs><use href="#${id}-land"/><g></g></svg>`; root = el.firstElementChild; }
    root.setAttribute('aria-label', sc.label ?? ''); root.lastElementChild.innerHTML = `${road}${pic.svg}${strip}${head(sc, g)}${body}`;
    if (!motion) F.grounds(root, g, W, H, light, night, calm || sc.parked);
    else if (st.lead && st.shown !== st.lead) {                              // everything stands on the first frame in its final colour. Only light is added, once: an edge that runs along the terrace, a glow that settles
      root.querySelectorAll('[data-glow]').forEach(e => { const to = +e.getAttribute('opacity'); e.animate([{ opacity: Math.min(1, to * 1.4) }, { opacity: to }], { duration: 400, easing: 'cubic-bezier(.3,.5,.3,1)' }); });
      root.querySelectorAll('[data-run]').forEach(e => e.animate([{ strokeDashoffset: 1, opacity: 1 }, { strokeDashoffset: 0, opacity: 1, offset: .625 }, { strokeDashoffset: 0, opacity: 0 }], { duration: 400, easing: 'cubic-bezier(.35,.3,.3,1)' }));
    }
    st.shown = st.lead;
    if (motion) el.querySelectorAll('[data-move]').forEach(e => {            // a terrace and the words on it carry the same key, so they move as one piece
      const k = e.dataset.move, o = old[k], id = k.split('/').at(k.startsWith('bed/') ? -1 : 0); if (!o) return id === st.lead ? null : e.animate([{ opacity: k.includes('/') ? .6 : 0 }, { opacity: 1 }], { duration: k.includes('/') ? 160 : 200, easing: 'ease-in' });   // words wait until those that slide have made room
      const dx = o[0] - e.dataset.x, y = +e.dataset.y, h = +(e.dataset.h ?? 0), f = h && o[2] ? o[2] / h : 1, dy = o[1] - y * f;
      if (Math.abs(dx) + Math.abs(o[1] - y) + Math.abs(f - 1) * h > .5) e.animate([{ transform: `translate(${dx}px,${dy}px) scale(1,${f})` }, { transform: 'translate(0px,0px) scale(1,1)' }], { duration: 280, easing: 'cubic-bezier(.2,.7,.2,1)' });
    });
    return { lead: st.lead, target: st.key, order: [...st.order], marks: pic.marks, labels: pic.labels };
  }
  return {
    draw, step, forms: F, forget: k => { delete mem[k]; }, finger: (k, down) => { if (mem[k]) mem[k].finger = down; },
    ready: () => Promise.all(TH.loads.map(f => document.fonts.load(f))).then(() => memo.clear(), () => {}),
    tools: { text, width, fit, glyph, rect, n1, rad, clamp, esc, numberW, unitSize, unitRole, tilde, doubt, distance, direction, movement, certainty },
  };
})();
