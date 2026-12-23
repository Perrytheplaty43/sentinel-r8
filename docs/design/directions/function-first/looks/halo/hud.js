/* HALO on the skeleton PICTURE, the engine (changes against the skeleton: static layer from crystal.js under the svg, waking light, rows know their place on the screen, no distance in the picture: the row says it).
 *  A road seen from above on fixed range rings, your speed where your car is, every alert at its true bearing and
 * distance; under it (or beside it) one row per alert in the order of the road, then the keys.
 *
 *   HUD.draw(el, scene, { w, h, key, now, motion, night })   fills el with the whole screen. key = whose memory, now = seconds
 *   HUD.step(scene, key, now)    moves the memory on without drawing        HUD.forget(key)   empties it
 *   motion = true: rows and signs slide, a new leader wakes up (400 ms, once, no loops)
 *   HUD.finger(key, down)        while a finger is down the mute key keeps its target
 *   HUD.forms                    how each part is drawn (forms.js). A look replaces one: HUD.forms.slab = m => svg
 *   HUD.tools                    text, glyph, rect ... for writing forms
 *
 * The law of the picture: THE LIT AREA IS WHERE IT CAN BE, AND A SIGN STANDS ONLY WHERE IT CAN BE.
 *   exact place            a bar on the spot, as wide as the doubt in bearing, the pictogram stands on it. In a crowd, or on the leader's block: a dot, and the signs stand on one arc outside, in the order of their bearings
 *   estimate               a slab from nearest to farthest, a bright line at the best guess, pictogram on the centre line
 *   band (100-300 ft)      the slab without the line. FAR: a slab without a far end
 *   either side            a slab on each side, one strap, one pictogram: one alert
 *   side unknown           closed rings with four gaps and one sign with a question mark: anywhere around
 *   no distance            nothing on the scale: an arc outside the disc, as wide as the doubt, that says so. Side unknown too: a ring round the hub with four gaps, in a soft field
 *
 * What keeps the screen still
 *   rows     order of the road; two rows swap only when one has been past the other for 2 s
 *   leader   held 2 s unless the new one closes fast; it changes a fill and a number size, never a place
 *   seats    an alert that ends leaves its seat empty for 5 s; a new one takes it. So rows move once, not twice
 *   key      the mute key keeps its target 4 s after the leader changed, and as long as a finger is down
 *   scale    labels never move. Signs step aside for them; only one that truly has its place on a label takes it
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
  const css = (s, role, wd) => `font:${TH.type[role].w} ${n1(s)}px ${TH.font};font-variation-settings:'wdth' ${wd}${s < 40 && wd < 88 ? `,'opsz' ${n1(Math.min(144, s + (88 - wd) * 1.3))}` : ''};font-variant-numeric:tabular-nums lining-nums${TH.type[role].ls ? `;letter-spacing:${n2(TH.type[role].ls * s)}px` : ''}`;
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
    const at = `x="${n1(x)}" y="${n1(y)}" text-anchor="${o.a ?? 'start'}" xml:space="preserve" style="${css(s, role, o.wd ?? TH.type[role].wd)}${o.hollow ? `;letter-spacing:${n1(s * (.05 + (TH.type[role].ls ?? 0)))}px` : ''}"`;
    const line = o.hollow ? ` stroke="${c}" stroke-width="${n1(Math.max(3.2, s * .066))}" stroke-linejoin="round"` : '';
    return `<text ${at} fill="${c}"${line}${o.alert ? ' data-alert' : ''}${o.bg ? ` data-bg="${o.bg}"` : ''}${o.halo ? ` stroke="${o.halo}" stroke-width="${o.haloW ?? 6}" stroke-linejoin="round" paint-order="stroke"` : ''}>${raise(t, s, role)}</text>`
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
  /* movement: signs and words. One family of signs, turned by the side the thing is on:
   *   closer = two chevrons towards the car, fast = three on a plate, away = two chevrons outward, paler, steady = a short line and a dot, bars = loudness of a band */
  const movement = a => {
    if (a.muted) return { t: `muted, ${a.muted} left`, brief: `${a.muted} left`, briefSign: 'mute' }; if (a.passed) return { signs: ['away'], t: 'passed' }; if (quiet(a)) return { t: `heard ${a.silentS} s ago` };
    if (a.rangeHidden || !a.trend) return null;                              // a hidden range hides this too (brief, privacy): no word may change with closeness
    if (a.kind === 'r8') return { signs: ['bars'], n: a.strength ?? 0, t: { closer: 'stronger', away: 'weaker' }[a.trend] ?? 'steady' };
    if (a.fastClosing) return { signs: ['fast'], t: 'closing fast', brief: 'fast' };
    if (a.trend === 'closer') return { signs: ['closer'], t: a.fixed && a.etaS != null ? `in ${duration(a.etaS)}` : 'closer', eta: a.fixed && a.etaS != null };
    if (a.trend === 'steady') return a.circling ? { signs: ['circle'], t: 'circling' } : { signs: ['steady'], t: 'steady' };
    return { signs: ['away'], t: 'away' };
  };
  // how sure the distance is, one grammar for all. wide = room to spell it out, brief = hardly any room
  const certainty = (a, wide, brief) => {
    if (a.rangeHidden) return brief > 1 ? 'under 10 mph' : 'hidden below 10 mph'; if (a.kind === 'r8') return brief ? 'no distance' : 'R8, no distance'; if (blind(a)) return ''; if (a.altFt) return `${comma(a.altFt)} ft up`;
    if (a.coarse) return !a.minFt ? `under ${comma(a.maxFt)} ft` : a.maxFt == null ? `over ${comma(a.minFt)} ft` : 'rough range';
    if (!a.exact) return `${comma(a.minFt)}${wide ? ' to ' : '–'}${comma(a.maxFt)} ft`;
    return a.ageMin != null ? `${a.ageMin} min old` : a.memory ? brief > 2 ? 'memory' : 'from memory' : `±${comma(a.errFt)} ft`;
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
  // distance for the order. Nobody knows how far a band is: it gets the seat at the outer end of its half, as in the picture, never the one next to the car
  const reach = a => blind(a) ? 1 : a.ft ?? (a.maxFt == null ? a.minFt * 3 : Math.sqrt(Math.max(25, a.minFt) * a.maxFt));
  const place = a => { const v = blind(a) ? 1e9 : reach(a); return [group(a), group(a) === AHEAD ? -v : v]; };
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

  /* ===== 4 geometry. The disc lies on the ground and is seen from above and behind the car. One scale for all, never rescaled: the rings of the theme, logarithmic between them.
   * b = bearing: 0 ahead, right positive. r = distance on the disc. Q puts a point of the disc on the screen, raw and inv bring it back */
  const MARKS = [100, 300, 1000, 2640, 10560, 31680], BACK = 2640, FAR = 31680;   // the picture reaches 6 mi ahead and half a mile back
  const polar = g => {
    const { cx, cy, D, t, rings, road } = g, LOG = MARKS.map(Math.log10), r0 = rings[0];
    const R = ft => { const v = Math.log10(Math.max(100, ft)); let i = 0; while (i < 4 && v > LOG[i + 1]) i++; return rings[i] + (rings[i + 1] - rings[i]) * (v - LOG[i]) / (LOG[i + 1] - LOG[i]); };
    const Q = (X, Z) => { const s = D / (D + Z); return [cx + X * s, cy - t * Z * s]; }, P = (r, b) => Q(r * Math.sin(rad(b)), r * Math.cos(rad(b))), at = (r, b) => P(r, b).map(n2).join(' ');
    const raw = (x, y) => { const u = (cy - y) / t, Z = u * D / (D - u), X = (x - cx) * (D + Z) / D, r = Math.hypot(X, Z) || 1e-6; return [r, X / r, Z / r]; }, inv = (x, y) => { const [r, s, c] = raw(x, y); return [r, Math.atan2(s, c) * 180 / Math.PI]; };
    const k = (r, b) => { const [x, y] = P(r, b), [X, Y] = P(r + 1, b); return Math.hypot(X - x, Y - y); };                                     // dp on the screen per unit of the disc, along the ray
    const slope = (r, b) => { const [x, y] = P(r, b - .05), [X, Y] = P(r, b + .05); return [(X - x) * 10, (Y - y) * 10]; };
    const curve = (r, b, q) => { const n = Math.max(1, Math.ceil(Math.abs(q - b) / 30)), d = (q - b) / n; let o = ''; for (let i = 0; i < n; i++) { const m = b + i * d, [x, y] = P(r, m), [u, v] = slope(r, m), [X, Y] = P(r, m + d), [U, V] = slope(r, m + d); o += `C${[x + u * d / 3, y + v * d / 3, X - U * d / 3, Y - V * d / 3, X, Y].map(n2).join(' ')}`; } return o; };
    const arc = (r, b, q) => `M${at(r, b)}${curve(r, b, q)}`;                   // path along a ring from b to q
    const sector = (r, r2, b, q) => `${arc(r2, b, q)}L${at(r, q)}${curve(r, q, b)}Z`;
    const circle = (r, more = '') => `<path d="${arc(r, -180, 180)}Z" fill="none" ${more}/>`;
    const top = P(R(FAR), 0)[1], hub = [P(r0, 0)[1], P(r0, 180)[1]], half = y => road[0] + (y - top) * (road[1] - road[0]) / (cy - top);   // half the width of the road at height y; hub: its upper and lower end
    const gap = (x, y) => { const [r, b] = inv(x, y); return (r - r0) * k(r0, b); };                                                              // dp from the hub, negative inside
    return { cx, cy, D, t, r0, R, Q, P, at, raw, inv, k, arc, sector, circle, top, hub, half, gap };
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
  function board(g, p, view) {
    const discs = [], boxes = [], [x0, y0, x1, y1] = view;
    return { discs, drop: f => { for (let i = boxes.length; i--;) if (boxes[i].ft && f(boxes[i])) boxes.splice(i, 1); },
      add: o => (o.d ? discs : boxes).push(o),
      disc: (x, y, d) => over0(Math.max(x0 + d / 2 - x, x - x1 + d / 2, y0 + d / 2 - y, y - y1 + d / 2)) + over0(d / 2 + 1 - p.gap(x, y))
        + sum(discs, q => over0((d + q.d) / 2 + 4.5 - Math.hypot(x - q.x, y - q.y)))
        + sum(boxes, b => b.ft ? clamp(d / 2 + 1 - apart(x, y, b), 0, 3) : over0(d / 2 + 2 - apart(x, y, b))),
      box: (b, own) => over0(x0 + 2 - b.x) + over0(b.x + b.w - x1 + 2) + over0(y0 - b.y) + over0(b.y + b.h - y1) + over0(5 - Math.min(...[0, .25, .5, .75, 1].flatMap(i => [0, .5, 1].map(j => p.gap(b.x + b.w * i, b.y + b.h * j)))))
        + sum(discs, q => q.id === own ? 0 : over0(q.d / 2 + 3 - apart(q.x, q.y, b)))
        + sum(boxes, q => Math.min(q.ft ? 5 : 1e9, over0(cover(b, q) + 3))),
    };
  }
  // v = what a place costs by itself, cost = what stands in its way there
  const cheapest = (list, cost) => { let best = null; for (const c of list) { const s = (c.v ?? 0) + cost(c) * 8; if (!best || s < best.sum) best = { ...c, sum: s }; } return best; };

  // the seats of the scale's labels. The four far ones stand in one column at the right, each tied by a hairline to a dot on its own ring; 100 and 300 ft hang under their rings on the road behind the car
  const scale = (g, p) => {
    // cut: from its dot on, a ring stops, as long as a label stands near its way. The two outermost do not come back
    const L = g.labels, W = TH.type.label.wd, h = LEAST * CAP, box = (ft, t, x, y, w, more) => ({ ft, t, wd: W, x: x - 2, y: y - h / 2 - 3, w: w + 4, h: h + 6, ...more });
    const list = [...[[31680, '6 mi'], [10560, '2 mi'], [2640, '½ mi'], [1000, '1,000 ft']].map(([ft, t], i) => {
      const y = L.col[i], w = width(t, LEAST, 'label', W), r = p.R(ft); let b = 0; while (b < 90 && p.P(r, b)[1] < y) b += .1; const X = p.P(r, b)[0]; return box(ft, t, L.xr - w, y, w, { b, dot: [X, y], line: [[X, y], [L.xr - w - 4, y]] });
    }), ...[[300, '300 ft'], [100, '100 ft']].map(([ft, t]) => { const y = p.P(p.R(ft), 180)[1], w = width(t, LEAST, 'label', W), m = y + (g.small ? 6 : 9) + h / 2; return box(ft, t, g.cx - w / 2, m, w, { low: 1, dot: [g.cx, y], line: [[g.cx, y], [g.cx, m - h / 2 - 2.5]] }); })];
    for (const l of list) if (l.b != null) { let last = l.b; for (let b = l.b; b < 130; b += .5) { const [x, y] = p.P(p.R(l.ft), b); if (list.some(q => q.b != null && apart(x, y, q) < 3.5)) last = b; } l.cut = l.ft > 2640 ? [l.b, 110] : last > l.b ? [l.b, last] : null; }
    return list;
  };

  function layout(sc, g, p, st, lead) {
    const view = [...g.view]; if (sc.deaf && !g.keys.side) view[1] = g.head[1] + 22;
    const [x0, y0, x1, y1] = view, bd = board(g, p, view), [dLead, dOther, dMany, dRest] = g.disc, marks = [], plates = [], stems = [], spotsTaken = [], labels = scale(g, p);
    const size = a => dim(a) ? dRest : a === lead ? dLead : st.order.length > 3 ? dMany : dOther;
    // how far the picture reaches on a bearing, m from its edge
    const edge = (b, m) => { let r = p.r0; for (const far = p.R(FAR) + 1; r < far; r += 2) { const [x, y] = p.P(r + 2, b); if (x < x0 + m || x > x1 - m || y < y0 + m || y > y1 - m) break; } return r; };
    const setDisc = (m, x, y, d) => { m.discs.push({ x, y, d }); bd.add({ x, y, d, id: m.a.id }); };
    const truths = sc.alerts.filter(a => a.exact && a.ft && a !== lead).map(a => [...p.P(Math.min(p.R(a.ft), p.R(FAR)), a.bearing ?? 0), a.id]);
    const hides = (x, y, d, id, k) => sum(truths, ([X, Y, q]) => q === id ? 0 : over0(d / 2 + 5 - Math.hypot(x - X, y - Y)) * k);   // a sign does not lie on the place of another alert
    labels.forEach(bd.add);
    const under = (l, m) => [0, .15, .35, .5, .75, 1].some(i => [.15, .5, .85].some(j => {                           // is there a ring, a block or a bar under the label?
      const [r, b] = p.inv(l.x + l.w * i, l.y + l.h * j);
      if (m.kind === 'around') return r < p.r0 + 24; if (m.kind === 'point') return Math.abs(r - m.r) < 14 && turn(b, m.b) < m.u + 6;
      return m.kind === 'area' && r > m.r - 4 && r < m.r2 + 1 && m.parts.some(([h, u]) => turn(b, h) < u + 2);
    }));

    // side unknown: ONE sign, and it carries a question mark, so that its place on the closed ring says nothing. In the middle behind you if that is free: ahead is what a driver reads first
    const ask = (m, r) => {
      const s = m.a === lead ? (g.small ? 26 : 32) : g.small ? 24 : 28, w = s * 1.62, h = s;
      m.ask = cheapest([180, 232, 128, 215, 145, 250, 110, 200, 160, 270, 90, 288, 72, 304, 56].flatMap((b, i) => (i ? [0, 8, 16] : [0, 3, 6]).map(o => { const [x, y] = i ? p.P(r + o, b) : p.P(r, b); return { x: x - w / 2, y: y - h / 2 + (i ? 0 : o), w, h, v: i ? 60 + i * 2 + o : o }; })), c => bd.box(c, m.a.id) + sum(truths, ([X, Y]) => over0(9 - apart(X, Y, c)))); bd.add({ ...m.ask });
    };

    // either side: a block of light on each side and ONE sign, on the strap that ties them together behind the car
    const sides = a => {
      const parts = doubt(a), r = Math.max(p.R(a.minFt ?? 0), p.r0 + 1), r2 = Math.max(p.R(a.maxFt ?? BACK), r + 24), d = Math.min(size(a), dMany + 2), mid = (r + r2) / 2, two = parts.length > 1;
      const m = { a, kind: 'area', parts, r, r2, best: a.ft ? p.R(a.ft) : null, strap: two, discs: [] }; marks.push(m); const spots = [];
      if (two) for (const b of [180, 195, 165, 210, 150]) for (const o of [0, 4, 8, 16]) spots.push({ b, q: Math.max(mid, p.r0 + 3 + d / 2 / p.k(p.r0, b)) + o, v: (b === 180 ? -34 : Math.abs(b - 180) * .3) + o });
      else for (let q = mid; q < edge(parts[0][0], d / 2 + 1); q += 3) for (const on of [0, 10, 20, 28]) spots.push({ b: parts[0][0] - Math.sign(parts[0][0]) * on, q, v: (q - mid) * 1.5 + (on ? 14 + on * .4 : 0) });
      const c = cheapest(spots, c => bd.disc(...p.P(c.q, c.b), d)); setDisc(m, ...p.P(c.q, c.b), d); if (two) m.seat = c.b;
    };

    // an exact place: a bar on the spot, the sign on it. If that is taken the sign steps aside and a hairline ties it to its bar
    const hits = (x, y, X, Y) => { let v = 0; for (const q of bd.discs) { const t = clamp(((q.x - x) * (X - x) + (q.y - y) * (Y - y)) / ((X - x) ** 2 + (Y - y) ** 2 || 1), 0, 1); v += over0(q.d / 2 + 2 - Math.hypot(x + t * (X - x) - q.x, y + t * (Y - y) - q.y)) * (t > .999 ? 0 : .5); }
      const side = (a, b, c, d, e, f) => Math.sign((c - a) * (f - b) - (d - b) * (e - a)); for (const [a, b, c, d] of stems) if (side(x, y, X, Y, a, b) !== side(x, y, X, Y, c, d) && side(a, b, c, d, x, y) !== side(a, b, c, d, X, Y)) v += 3; return v; };
    const spotOf = a => { const b = a.bearing ?? (/left/.test(a.rel) ? -90 : 90), true_ = p.R(a.ft), max = Math.min(p.R(FAR), edge(b, 14)); return { b, r: Math.min(true_, max), beyond: true_ > max + 3 }; };
    const point = a => {
      const full = size(a), { b, r, beyond } = spotOf(a), un = clamp(a.bearingUnc ?? 5, 3, 50);
      const u = Math.max(un, Math.max(r * Math.sin(rad(un)), full / 2 + 6) / r * 180 / Math.PI), [tx, ty] = p.P(r, b), up = full / 2 + 3.5 + (a.altFt ? 9 : 0), spots = [];   // u: half width of the bar, never hidden by the sign
      for (const d of [full, Math.min(full, dRest)]) for (const off of [0, 6, 12, 19, 27, 36, 46, 58].map(v => up + v)) for (const turn of [0, 25, -25, 50, -50, 75, -75, 100, -100, 130, -130, 160, -160]) {
        const f = rad(turn - 90); spots.push({ x: tx + off * Math.cos(f), y: ty + off * Math.sin(f), d, off, v: (full - d) * .8 + (off - up) * .3 + Math.abs(turn) * .05 });   // it stands on its bar, upright on the ground; an aircraft hovers over it
      }
      const c = cheapest(spots, c => bd.disc(c.x, c.y, c.d) + hits(tx, ty, c.x, c.y) + sum(spotsTaken, ([X, Y]) => over0(c.d / 2 + 3 - Math.hypot(c.x - X, c.y - Y)) * .5) + hides(c.x, c.y, c.d, a.id, .28)), { x, y, d } = c;
      const m = { a, kind: 'point', b, r, u, beyond, discs: [], stem: c.off > d / 2 + 6 || Math.abs(x - tx) > 4 ? [[tx, ty], [x, y]] : null }; marks.push(m); setDisc(m, x, y, d); spotsTaken.push([tx, ty]); stems.push([tx, ty, x, y]);
    };

    // a crowd: three or more places within 40 dp of each other, or a place on the leader's block. The places are dots; the signs stand on one arc 22 dp outside, in the order of their bearings, never on the evidence
    const crowd = list => {
      const at = new Map(list.map(a => { const s = spotOf(a); return [a, { ...s, a, xy: p.P(s.r, s.b) }]; })), block = marks.find(m => m.a === lead && m.kind === 'area' && !m.round && !m.strap);
      const on = q => block && q.r > block.r - 4 && q.r < block.r2 + 3 && turn(q.b, block.parts[0][0]) < block.parts[0][1] + 3, all = [...at.values()], close = (q, o) => o !== q && Math.hypot(o.xy[0] - q.xy[0], o.xy[1] - q.xy[1]) < 42; let team = all.filter(q => on(q) || all.filter(o => close(q, o)).length > 1); if (team.length) team = all.filter(q => team.includes(q) || team.some(o => close(q, o)));
      for (const half of [team.filter(q => Math.abs(q.b) <= 90), team.filter(q => Math.abs(q.b) > 90)]) {
        if (!half.length) continue; const small = g.small ? .88 : 1, d = half.length > 2 ? TH.shape.crowd * small : Math.min(...half.map(q => size(q.a))), front = Math.abs(half[0].b) <= 90, b0 = front ? 0 : 180, far = Math.max(half.some(on) ? block.r2 : 0, ...half.map(q => q.r));
        let R = far + (d / 2 + 10) / p.k(far, b0), seats_ = half.map(q => ({ q, x: 0 })); const y = v => p.P(v, b0)[1]; while (R > far && (y(R) - d / 2 < y0 || y(R) + d / 2 > y1)) R -= 1;
        for (const s of seats_) s.x = p.P(R, s.q.b)[0]; seats_.sort((u, v) => u.x - v.x);
        for (let i = 0; i < 60; i++) for (let k = 1; k < seats_.length; k++) { const need = d + 5 - (seats_[k].x - seats_[k - 1].x); if (need > 0) { seats_[k].x += need / 2; seats_[k - 1].x -= need / 2; } }
        seats_.forEach((s, i) => { s.x = Math.max(s.x, x0 + d / 2 + 2 + i * (d + 5)); }); seats_.forEach((s, i) => { s.x = Math.min(s.x, x1 - d / 2 - 2 - (seats_.length - 1 - i) * (d + 5)); });   // never over the edge of the picture
        for (const { q, x } of seats_) { let best = null; for (let t = -84; t <= 84; t += .5) { const w = p.P(R, b0 + t), e = Math.abs(w[0] - x); if (!best || e < best[0]) best = [e, w]; }
          const m = { a: q.a, kind: 'point', b: q.b, r: q.r, u: clamp(q.a.bearingUnc ?? 5, 3, 50), beyond: q.beyond, dot: 1, discs: [], stem: [q.xy, best[1]] }; marks.push(m); setDisc(m, ...best[1], d); spotsTaken.push(q.xy); stems.push([...q.xy, ...best[1]]); }
      }
      return new Set(team.map(q => q.a));
    };

    // an estimate or a band: the sign keeps to the best guess, or to the centre line of its block
    const area = a => {
      const [[b, u]] = doubt(a), round = u >= 180, open = a.maxFt == null, K = p.k(p.R(500), b), r = Math.max(p.R(a.minFt ?? 0), p.r0 + 1), r2 = open ? Math.min(p.R(BACK), edge(b, 4)) : Math.max(p.R(a.maxFt), r + 14 / K);
      const best = a.ft ? Math.max(p.R(a.ft), r + 4) : null, d = round ? Math.min(size(a), dMany) - 2 : size(a), at_ = best ?? (open ? r + d * .7 / K : (r + r2) / 2), mid = a.fastClosing && !dim(a) && !round ? Math.max(at_, r + (d / 2 + 2) / K) : at_;   // closing fast: the sign leaves the road free for its chevrons
      const m = { a, kind: 'area', parts: [[b, u]], r, r2, best, open, round, discs: [] }; marks.push(m); if (round) return ask(m, mid); if (!dim(a)) bd.drop(l => under(l, m));   // labels it covers are not in its way
      const stay = Math.max(mid, r2 - d * .3 / K), end = Math.max(mid, a === lead ? stay : Math.min(r2 + 30 / K, edge(b, d / 2 + 1))), spots = [];
      for (let q = mid; q <= end; q += 2) spots.push({ q, on: 0, v: (q - mid) * (a === lead ? 1.2 : .2) });
      if (resting(a)) for (const on of [.25, -.25, .4, -.4, .55, -.55]) spots.push({ q: mid, on: on * u, v: 3 + Math.abs(on) * 8 });   // what is over steps aside on its own line, before it touches a label
      if (!dim(a)) for (const on of [.22, -.22, .3, -.3, .4, -.4, .5, -.5, .7, -.7]) for (let q = a === lead ? mid : r + d / 2 / K; q <= (a === lead ? mid : Math.max(mid, stay)); q += 4) spots.push({ q, on: on * u, v: 16 + Math.abs(on) * 20 });   // along its line
      if (!dim(a) && a !== lead) for (const e of [1, -1]) for (const k of [5, 14, 26, 40]) spots.push({ q: mid, on: e * (u + (d / 2 + k) / mid * 57), out: e, v: 34 + k * .3 });   // or beside it, tied to the end of its line
      const seat = cheapest(spots, c => { const [x, y] = p.P(c.q, b + c.on); return bd.disc(x, y, d) + hides(x, y, d, a.id, .5); }); if (dim(a) && seat.sum - seat.v >= 8) return;
      setDisc(m, ...p.P(seat.q, b + seat.on), d); if (seat.out) m.stem = [p.P(mid, b + seat.out * u), p.P(seat.q, b + seat.on)]; else if (seat.q > stay) m.stem = [p.P(mid, b), p.P(seat.q, b)];
    };

    // no distance: never a place on the scale. Known side: an arc outside the disc, with a dark gap to its edge, that says what it is and that no distance is known. Side unknown too: a ring round the car
    const rimAt = b => { const q = clamp((Math.abs(((b + 540) % 360) - 180) - 62) / 60, 0, 1), out = r => r + (g.small ? 9 : 11) / p.k(r, b), want = out(p.R(FAR)) * (1 - q) + out(p.R(BACK)) * q; let r = want; for (; r > p.r0; r -= .5) { const [x] = p.P(r, b); if (x >= x0 + 5 && x <= x1 - 5) break; } return r; };
    const unplaced = a => {
      const parts = doubt(a), round = parts[0][1] >= 180, m = { a, kind: round ? 'around' : 'frame', discs: [] }; marks.push(m);
      if (round) return ask(m, p.r0 + (g.small ? 17 : 21));
      const word = 'no distance', ww = width(word, LEAST, 'label') + 8, h = g.small ? 22 : 26, pill = a.kind === 'r8' ? width(a.name, 23, 'number') + 18 : h + 8;
      m.plates = parts.map(([b]) => {
        const [x, y] = p.P(rimAt(b), b), side = plates.some(q => Math.abs(q.y - clamp(y - h / 2, g.head[1] + 9, y1 - 6 - h)) < h), w = side ? pill : pill + ww;   // two on one side stand next to each other, and only the first says it
        const o = { x: clamp(x, x0 + w / 2 + 2, x1 - w / 2 - 2) - w / 2, y: clamp(y - h / 2, g.head[1] + 9, y1 - 6 - h), w, h, pill, word: side ? '' : word };
        while (plates.some(q => q.y === o.y && Math.abs(q.x + q.w / 2 - o.x - w / 2) < (q.w + w) / 2 + 10)) o.x += 10;
        plates.push(o); bd.add({ ...o }); return o;
      });
      m.paths = parts.map(([b, u]) => { let d = '', pen = 'M'; for (let q = b - u; q <= b + u + .01; q += 1) { const [x, y] = p.P(rimAt(q), q); if (m.plates.some(l => apart(x, y, l) < 8)) { pen = 'M'; continue; } d += `${pen}${n2(x)} ${n2(y)}`; pen = 'L'; } return d; });
    };

    // the leader first, then the near ones; what rests takes what is left
    const spot = a => !blind(a) && (a.exact || !doubt(a)), near = (a, b) => (b === lead) - (a === lead) || reach(a) - reach(b), each = (f, form) => sc.alerts.filter(f).sort(near).forEach(form);
    const slab = a => !blind(a) && !spot(a), beside = a => group(a) === BESIDE;
    each(blind, unplaced); each(a => slab(a) && beside(a), sides); each(a => spot(a) && !dim(a) && a === lead, point); each(a => slab(a) && !beside(a) && a === lead, area);
    const team = crowd(sc.alerts.filter(a => spot(a) && a !== lead).sort(near));
    each(a => slab(a) && !beside(a) && !dim(a) && a !== lead, area); each(a => spot(a) && !dim(a) && a !== lead && !team.has(a), point); each(a => slab(a) && !beside(a) && dim(a), area); each(a => spot(a) && dim(a) && !team.has(a), point);

    const wingEnds = [-1, -.75, -.5, .5, .75, 1], touches = (l, x, y, d) => apart(x, y, { x: l.x, y: l.y + 2, w: l.w, h: l.h - 4 }) < d / 2;
    const boxOn = (l, t) => t.x < l.x + l.w && t.x + t.w > l.x && t.y < l.y + l.h - 2 && t.y + t.h > l.y + 2;
    for (const l of labels) {
      l.off = marks.some(m => m.discs.some(q => touches(l, q.x, q.y, q.d - 5)) || m.ask && boxOn(l, m.ask) || m.plates?.some(q => boxOn(l, q)) || m.strap && l.ft === 100 || m.kind === 'around' && l.ft < 1000 || m.kind === 'point' && (m.dot ? touches(l, ...p.P(m.r, m.b), 7) : wingEnds.some(i => touches(l, ...p.P(m.r, m.b + m.u * i), 5))));   // what truly has its place on a label takes it. And no number stands next to a question mark
      l.off ||= marks.some(m => !dim(m.a) && (m.kind === 'area' && !m.round || m.kind === 'around') && under(l, m));   // and so does a block of light
    }
    return { marks, labels };
  }

  function picture(sc, g, p, st, lead, id) {
    const { marks, labels } = layout(sc, g, p, st, lead), seen = labels.filter(l => !l.off), dead = !!sc.deaf || sc.listening === false, y1 = g.view[3];
    const field = [], ground = [], slabs = [], rests = [], bars = [], signs = [], tops = [], rank = m => (m.a === lead ? 4 : 0) + (m.kind === 'point' ? 2 : 0) + (m.round ? 0 : 1) - (dim(m.a) ? 8 : 0);
    for (const m of [...marks].sort((a, b) => rank(a) - rank(b))) {
      const { a } = m, t = { c: C, a, g, p, id, lead: a === lead, dim: dim(a), rest: resting(a), silent: quiet(a), hot: a === lead && !!a.fastClosing, hollow: !!a.memory }, stem = m.stem ? F.stem({ ...t, from: m.stem[0], to: m.stem[1], bare: t.rest && m.kind === 'point' && !m.dot }) : '', low = t.rest && !m.dot;
      if (a === lead) field.push(F.light({ ...t, m, labels }));
      if (m.kind === 'frame') ground.push(F.frame({ ...t, m }));
      if (m.kind === 'around') { field.push(F.field({ ...t })); slabs.push(F.around({ ...t, labels: seen })); }
      if (m.kind === 'area') { slabs.push((m.round ? F.ring : F.slab)({ ...t, m, labels: seen })); if (a.fastClosing && !dim(a) && !m.round && !m.strap) slabs.push(F.rush({ ...t, b: m.parts[0][0], r: m.r })); signs.push(stem); }
      if (m.kind === 'point') { (low ? ground : bars).push(m.dot ? '' : F.wings({ ...t, m })); (low ? ground : signs).push(stem); }
      if (m.ask) tops.push(F.ask({ ...t, ...m.ask }));
      m.discs.forEach((d, i) => (low ? rests : tops).push(`<g data-move="${esc(a.id)}/${i}" data-x="${n1(d.x)}" data-y="${n1(d.y)}">${F.disc({ ...t, ...d })}</g>`));
      (m.plates ?? []).forEach(q => tops.push(F.bandPlate({ ...t, ...q })));
    }
    const shown = labels.filter(l => !l.off && !sc.parked), clip = `<defs><clipPath id="cv-${id}"><rect x="0" y="0" width="${g.W}" height="${y1 + 6}"/></clipPath></defs>`;
    return { marks, labels, signs: bars.join('') + signs.join('') + tops.join(''),
      svg: `${clip}<g clip-path="url(#cv-${id})">${[...field, ...ground, ...slabs, ...rests].join('')}</g>${shown.map(l => F.label({ c: C, id, ...l, dead })).join('')}` };
  }

  /* ===== 6 rows. The engine finds a seat for every word, F.row draws them ===== */
  const U = TH.type.units, unitSize = s => Math.min(Math.max(s * U.share, U.least), s * U.most), unitGap = s => s * .05 + 3;
  const waveSize = s => Math.max(LEAST, s * .74);                            // the sign for "about"
  function numberW(q, s, wd) { return (q.pre ? width('~', waveSize(s), 'number') + 1 : 0) + width(q.num, s, 'number', wd) + (q.unit ? width(q.unit, unitSize(s), 'unit') + unitGap(s) : 0); }
  // which way a sign of movement points: 0 = down the list, towards the car from ahead. A thing beside you comes sideways; no side known: towards the ring at the left of the row, which is your car
  const towards = a => ({ [AHEAD]: 0, [BEHIND]: 180 })[group(a)] ?? (/left/.test(a.rel) || a.bearing < 0 ? -90 : 90);
  // the second line in pieces: words, signs, or the plate of a fast one. brief 1 = short words, 2 = the sign alone where it says enough; full = room for "closing fast"; near = surely nearer than all others
  const pieces = (a, brief = 0, full = false, near = false) => {
    const m = movement(a), out = [{ t: brief && a.rel === 'unknown' ? 'Side unknown' : direction(a), role: 'word' }], rot = towards(a); if (!m) return near ? [...out, { t: 'nearest', role: 'sure' }] : out;
    if (m.signs?.[0] === 'fast') return [...out, { fast: full ? m.t : m.brief, rot }];
    const signs = brief && m.briefSign ? [m.briefSign] : m.signs ?? [], word = brief > 1 && signs.length && !m.eta && !a.muted ? [] : [{ t: (brief && m.brief || m.t) + (near ? ', nearest' : ''), role: 'sure' }];
    return [...out, ...signs.map(k => ({ k, n: m.n, rot: k === 'away' ? rot + 180 : rot })), ...word];
  };
  const signW = (k, s) => s * ({ bars: 1.9, steady: .86, circle: .9, mute: 1 }[k] ?? .80), space = (r, s) => !r ? 0 : r.k ? s * .36 : s * .52;
  const PLATE = { h: 1.38, out: (1.38 - CAP) / 2 };                          // the plate of 'closing fast': its height, and how far it stands out over its letters, in letter sizes
  const pieceW = (q, s, wd) => q.fast ? s * 1.42 + width(q.fast, s, 'key', wd) + s * .5 : q.k ? signW(q.k, s) : width(q.t, s, q.role, wd);
  const lineW = (L, s, wd) => L.reduce((v, q, i) => v + space(L[i - 1], s) + pieceW(q, s, wd), 0);
  const lay = (L, x, y, s, wd) => L.map((q, i) => { x += space(L[i - 1], s); const w = pieceW(q, s, wd), o = { ...q, x, y, s, wd, w }; x += w; return o; });
  // full: only 'closing fast' fills its band with light, and then the letters are dark on it
  const toneOf = (a, isLead) => { const full = isLead && !!a.fastClosing && !C.dark; return isLead ? full ? { ink: C.fastInk, soft: C.fastInk, num: C.fastInk, bg: C.fast, full } : { ink: C.leadInk, soft: C.leadSoft, num: a.fastClosing ? C.fastNum : C.num, bg: C.ember } : resting(a) || quiet(a) ? { ink: resting(a) ? C.quiet : C.ink, soft: resting(a) ? C.quiet : C.ink, num: resting(a) ? C.quiet : C.ink, bg: C.glass } : { ink: C.ink, soft: C.soft, num: C.ink, bg: C.glass }; };

  // the one template: sign | name over direction and movement | distance over certainty. z = the row step. Sizes and widths come from the step; what does not fit gives way alone, no other row changes with it
  function seats(a, z, w, h, isLead, near = false) {
    const q = distance(a), tx = z.sign + 4, xr = w - 10, room = xr - tx, [ns, nW] = z.name, [S0, W0] = isLead ? z.lead : z.num, nm = nameOf(a), up = ns * CAP, tone = toneOf(a, isLead), step_ = ns * 1.12;
    const S = q.words ? Math.max(24, z.num[0] * .62) : quiet(a) && !/\d/.test(q.num) ? S0 * .80 : a.kind === 'r8' ? S0 * (isLead ? .70 : .80) : S0;   // a frequency is no distance: it never gets the size of one
    let s = S, wd = q.words ? 84 : W0, nw = nW, lines = [nm], stack = !!z.stack;
    const numW = () => numberW(q, s, wd) + (quiet(a) ? s * .05 * q.num.length + 4 : 0), nameW = () => Math.max(...lines.map(t => width(t, ns, 'name', nw))), over = () => numW() + (stack ? 0 : 14 + nameW()) - room;
    if (stack) while (nameW() > room && nw > TH.type.name.min) nw -= 2; else if (nm.includes(' ') && (z.two || isLead && over() > (a.kind === 'r8' ? 40 : 0))) lines = twoLines(nm);
    const give = (n, m, k) => { while (over() > 0 && nw > n && !stack) nw -= 2; while (over() > 0 && wd > m) wd -= 2; while (over() > 0 && s > S * k) s -= .5; };
    give(nW, 66, 1); give(76, 66, 1); give(68, 58, 1); give(60, 58, .92); give(TH.type.name.min, 50, .84); give(TH.type.name.min, TH.type.number.min, .5);

    // second line: all in words; if that is too long even in narrow letters, in brief; at last the sign without its word. Closing fast and gone quiet have a line of their own where the row is high enough
    let cN = s * CAP, tH = stack ? cN : Math.max(cN, up + (lines.length - 1) * step_); const high = h + (isLead ? 2 * z.over - 14 : -10), base0 = (stack ? up + z.gap * .8 : 0) + tH + z.gap + z.sure * CAP, own_ = base0 + z.word * 1.5 + 8 < high; let extra = (a.fastClosing && !dim(a) || quiet(a)) && own_;
    const fastIn = a.fastClosing && !dim(a) && !extra, gap = fastIn ? Math.max(z.gap, z.word * PLATE.out + (z.gap < 5 ? 2 : q.num.includes(',') ? 6.5 : 3.5)) : z.gap, far = z.over + (fastIn && z.gap > 5 ? 2 : 0), under = fastIn ? z.word * PLATE.out - 1 : 0, lack = fastIn ? base0 - z.gap + gap + under + Math.min(12, z.pad * 1.3) - (h + 2 * far) : 0; if (lack > 0) { s = Math.max(s - lack / CAP, Math.min(s, z.num[0] * 1.2)); cN = s * CAP; tH = stack ? cN : Math.max(cN, up + (lines.length - 1) * step_); }
    let sure, L, lw, ws; const uw = width('Undo', z.word, 'key') + 24, sW = () => sure ? 14 + width(sure, ss, 'sure', lw) : 0; let ss; const long = () => lineW(L, ws, lw) + (a.muted ? uw + 8 : sW()) > room, sizes = [[z.word, z.sure], [z.word, z.word], [LEAST, LEAST]];
    find: for (const [brief, fast, tag] of [[0, true, near], [0, true, false], [1, true, false], [1, false, false], [2, false, false], [3, false, false]]) for ([ws, ss] of sizes) { L = pieces(a, brief, fast, tag); if (extra) L = L.slice(0, 1); sure = certainty(a, 0, brief); lw = 90; while (lw > (brief > 2 ? 46 : brief > 1 ? 52 : brief ? 58 : own_ && stack && !extra && !a.muted && L.length > 1 ? 74 : 70) && long()) lw -= 2; if (long() && own_ && stack && !extra && !a.muted && L.length > 1) { extra = 1; L = L.slice(0, 1); lw = 90; } if (!long()) break find; }   // in high rows the movement takes a line of its own before the letters get narrow
    const cW = Math.max(ws, ss) * CAP, more = extra ? (a.fastClosing ? z.word * 1.55 : z.word * CAP) + z.gap * .9 : 0, Hn = (stack ? up + z.gap * .8 : 0) + tH + gap + cW + under + more, top = (h - Hn) / 2, foot = top + Hn - more - under, base = foot - cW - gap - (tH - cN) / 2;
    // the name: on the axis of the number; one line of a small number a little lower, so that the two lines of the left stay together
    const first = stack ? top + up : lines.length > 1 ? base - cN / 2 - (up + step_) / 2 + up : base - (cN - up) * (isLead ? .5 : .30);
    const own = !extra ? [] : a.fastClosing ? lay([{ fast: movement(a).t, rot: towards(a) }], tx, foot + z.gap * .9 + z.word * 1.13, z.word, 92) : lay(quiet(a) ? [{ t: movement(a).t, role: 'sure' }] : pieces(a, 0, true, near).slice(1), tx, foot + z.gap * .9 + z.word * CAP, z.word, 90);
    return { a, h, ...tone, plate: isLead ? { h: clamp(Hn + z.pad * 2, h, h + far * 2) } : null, sign: { x: -4, y: (h - z.sign) / 2, d: z.sign },
      name: lines.map((t, i) => ({ t, x: tx, y: first + i * step_, s: ns, role: 'name', wd: nw })), line: [...lay(L, tx, foot, ws, lw), ...own], number: { q, xr, y: base, s, wd, hollow: quiet(a) },
      sure: sure && !a.muted ? { t: sure, x: xr, y: foot, s: ss, role: 'sure', wd: lw, a: 'end' } : null,
      undo: a.muted ? { x: xr - uw + 2, y: foot - z.word * CAP - 6, w: uw, h: z.word * CAP + 12, s: z.word, base: foot } : null };
  }

  // one alert: the same parts, grown to a composition. What the app knows only from memory stands with the direction, a measured doubt stands large at the foot
  function solo(a, w, h) {
    const k = Math.min(1, h / 344, w / 366), d = 124 * k, q = distance(a), m = movement(a), tx = 2 + d + 6 * k, room = w - tx - 4, H = Math.min(h, 356 * k), y0 = (h - H) / 2 + 8 * k, big = 34 * k, mid = Math.max(20, 26 * k);
    if (q.words) return unsaid(a, w, h, k);
    const word = a.memory ? certainty(a, true) : '', c = word ? '' : certainty(a, true), nm = nameOf(a), lines = width(nm, big, 'name', 88) > room ? twoLines(nm) : [nm], two = word && width(`${direction(a)}, ${word}`, mid, 'word', 74) > room;
    const words = [...lines.map(t => ({ t, s: Math.max(22, big), role: 'name' })), { t: direction(a) + (word && !two ? `, ${word}` : ''), s: mid, role: 'word' }, ...(two ? [{ t: word, s: mid, role: 'word' }] : [])];
    const air = l => l.role === 'name' ? .40 : .58; let y = y0 + (d - words.reduce((v, l, i) => v + l.s * CAP + (i ? l.s * air(l) : 0), 0)) / 2; const name = words.map((l, i) => { y += (i ? l.s * air(l) : 0) + l.s * CAP; return { ...fit(l.t, l.s, l.role, room), x: tx, y }; });
    // foot: movement or seconds on the left, the doubt on the right, on one line
    const foot = y0 + H - 26 * k, L = m ? pieces(a, 0, true).slice(1) : []; let ms = Math.max(23, (m?.eta ? 40 : 34) * k), wd = 90; const cs = Math.max(20, 32 * k), free = () => w - 16 - 24 - lineW(L, ms, wd);
    while (c && width(c, cs, 'sure', 78) > free() && (wd > 74 || ms > 24)) wd > 74 ? wd -= 2 : ms -= 1;
    const sure = c && { ...fit(c, cs, 'sure', free()), x: m ? w - 8 : 8, y: foot, a: m ? 'end' : 'start' };
    // the number takes the space between
    const y1 = y0 + d + 8 * k, y2 = foot - (m?.eta ? ms : 32 * k) * CAP - 20 * k; let s = Math.min(168 * k, (y2 - y1) / CAP) * (a.kind === 'r8' ? .7 : 1), nw = TH.type.number.wd + 4;
    while (nw > 50 && numberW(q, s, nw) > w - 16) nw -= 2; while (s > 40 && numberW(q, s, nw) > w - 16) s -= 2;
    return { a, h, ...toneOf(a, true), full: 0, ink: C.ink, soft: C.soft, num: dim(a) ? C.ink : a.fastClosing ? C.fastNum : C.num, bg: C.glass, sign: { x: 0, y: y0, d }, name, line: lay(L, 8, foot, ms, wd), number: { q, xr: w - 8, y: (y1 + y2) / 2 + s * CAP / 2, s, wd: nw, hollow: quiet(a) }, sure: sure || null };
  }
  // one alert without a distance: the headline is what is there, then what is known of it, all on one left edge. The ring with its sign stands in the picture
  function unsaid(a, w, h, k) {
    const x = 12, room = w - 2 * x, L = [[nameOf(a), 48 * k, 'name', 1], [direction(a), 30 * k, 'word'], [a.rangeHidden ? 'Distance is hidden below 10 mph' : 'No distance', 24 * k, 'sure']], m = !a.rangeHidden && movement(a), gap = [26, 34].map(v => v * k);
    const fits = L.map(([t, s, role]) => fit(t, Math.max(LEAST, s), role, role === 'name' ? Math.min(room, w - 24) : room)), H = fits.reduce((v, f, i) => v + f.s * CAP + (i ? gap[i - 1] : 0), 0) + (m ? 28 * k * CAP + gap[0] : 0); let y = (h - H) / 2;
    const out = fits.map((f, i) => { y += (i ? gap[i - 1] : 0) + f.s * CAP; const o = { ...f, x, y, ...(i ? { full: 1 } : { hue: 1 }) }; if (i === 1 && m) { o.after = lay(pieces(a, 0, true).slice(1), x, y += gap[0] + 28 * k * CAP, 28 * k, 90); } return o; });
    return { a, h, ...toneOf(a, true), full: 0, ink: C.ink, soft: C.ink, num: dim(a) ? C.ink : C.num, bg: C.glass, sign: null, name: out, line: out.flatMap(o => o.after ?? []), number: null, sure: null };
  }

  const LEASTROW = 50;                                                       // no row is lower; what does not fit is counted by direction
  const counts = list => [AHEAD, BESIDE, BEHIND, UNKNOWN].map(k => [k, list.filter(a => group(a) === k).length]).filter(v => v[1]);
  // is it nearer than all others, whatever the true distances are? Only then it may be called nearest
  const nearest = list => list.length < 3 ? null : list.find(a => !blind(a) && !dim(a) && a.maxFt !== null && list.every(b => b === a || dim(b) || !blind(b) && (a.maxFt ?? a.ft + (a.errFt ?? 0)) <= (b.minFt ?? b.ft - (b.errFt ?? 0)))) ?? null;
  function rows(sc, g, st, lead) {
    const [x, y, w, h] = g.rows, G = TH.gap, by = new Map(sc.alerts.map(a => [a.id, a])), known = id => by.get(id) ?? st.last[id], all = st.order.map(known);
    const split = all.some(a => group(a) === UNKNOWN) && all.some(a => group(a) !== UNKNOWN), field = h - G.line - (split ? G.unknown : 0); let ids = [...st.order], rest = [];
    if (field / ids.length < LEASTROW) {                                     // the leader stays, then what is live and near
      const first = [...sc.alerts].sort((a, b) => (b === lead) - (a === lead) || dim(a) - dim(b) || reach(a) - reach(b)), keep = new Set(first.slice(0, Math.floor((field - G.more) / LEASTROW)).map(a => a.id));
      rest = sc.alerts.filter(a => !keep.has(a.id)); ids = ids.filter(id => keep.has(id));
    }
    const n = ids.length, alone = n + rest.length === 1; if (!g.keys.side) g.bend = TH.shape.bend[clamp(n, 2, 6) - 2] * (g.small ? .8 : 1);
    const z = TH.steps[g.by[clamp(n + (rest.length ? 1 : 0), 2, 6) - 2]], room = field - (rest.length ? G.more : 0), rh = alone ? field : Math.min(room / n, (z.stack ? z.name[0] * CAP + z.gap * .8 : 0) + z.lead[0] * CAP + z.gap + z.sure * CAP + z.pad * 2 + G.air);
    const kind = ids.map(id => group(known(id))), car = kind.filter(k => k === AHEAD).length, un = split ? kind.indexOf(UNKNOWN) : -1, close = nearest(sc.alerts);
    let Y = y + (alone ? 0 : over0(room - n * rh) / 2), o = '', marks = '', steps = '', plates = '';   // few rows stay together, in the middle of their field
    const set = ids.map(id => { const a = by.get(id); return a ? alone ? solo(a, w, rh) : seats(a, z, w, rh, a === lead, a === close && a !== lead) : null; }), reach_ = i => set[i]?.plate ? (set[i].plate.h - rh) / 2 : 0;   // how far the leader's band reaches over the edge of its row
    const put = (svg, H) => { marks += svg; Y += H; };
    const line = i => { if (i === car && kind.some(k => k !== UNKNOWN)) put(F.carLine({ c: C, g, id: uidNow, x, y: Y, w, h: G.line, up: reach_(i - 1), low: reach_(i) }), G.line); if (i === un) put(F.unknownLine({ c: C, g, id: uidNow, x, y: Y, w, h: G.unknown }), G.unknown); };
    ids.forEach((id, i) => {
      line(i); const a = by.get(id);
      if (!alone) steps += F.terrace({ c: C, g, id: uidNow, x, y: Y, w, h: rh, i, n });
      if (a) {                                                               // an ended alert leaves its seat empty. A row is a target: tap mutes it, on a muted one it takes that back
        const s = set[i], name = `${a.muted ? 'Undo mute' : 'Mute'} ${target(a, sc.alerts)[0]}`;
        if (s.plate) plates += F.plate({ c: C, g, id: uidNow, fast: !!a.fastClosing, full: s.full, x, y: Y + (rh - s.plate.h) / 2, w, h: s.plate.h, i });
        if (alone) steps += F.stage({ c: C, g, id: uidNow, x, y: Y, w, h: rh, fast: !!a.fastClosing, dim: dim(a) });
        o += `<g data-move="${esc(id)}" data-x="0" data-y="${n1(Y)}"><g transform="translate(${x} ${n1(Y)})" data-row="${esc(id)}" data-lead="${a === lead ? 1 : 0}" role="button" aria-label="${esc(name)}">`
          + `${rect(0, 0, w, rh, 0, 'transparent')}${F.row({ c: C, g, id: uidNow, ox: x, oy: Y, ...s, lead: a === lead, alone, fast: !!a.fastClosing, dim: dim(a), rest: resting(a) })}</g></g>`;
      }
      Y += rh;
    });
    line(n); if (rest.length) o += F.more({ c: C, x: x + 8, y: Y + G.more / 2 + 8, n: rest.length, by: counts(rest) });
    return steps + marks + plates + o;
  }

  /* ===== 7 head line and keys ===== */
  function head(sc, g) {
    const [x, y, w] = g.head, live = sc.alerts.filter(a => !a.muted), muted = (sc.hidden?.muted ?? 0) + sc.alerts.length - live.length;
    if (sc.deaf) return F.deaf({ c: C, x: x - 2, y: g.keys.side ? y - 20 : y - 18, w: w + 4, h: 46, ...sc.deaf });
    return F.head({ c: C, x, y, w, n: live.length, by: live.length > 1 ? counts(live) : [], muted, soundOff: !!sc.soundOff, lab: sc.edition === 'lab', link: sc.r8 });
  }
  // the bar of keys: one straight piece, cut by thin gaps. list = [form, options, size]; size null takes the rest
  function bar(sc, g, list) {
    const K = g.keys, G = TH.shape.barGap, R = TH.shape.bar * (g.small ? .85 : 1), I = TH.shape.barIn, side = !!K.side, len = side ? K.h : K.w, sizes = list.map(v => v[2]), free = (len - G * (list.length - 1) - sum(sizes, v => v ?? 0)) / sizes.filter(v => v == null).length; let at = side ? K.y : K.x;
    return list.map(([f, m], i) => { const s = sizes[i] ?? free, first = !i, last = i === list.length - 1, r = side ? [first ? R : I, first ? R : I, last ? R : I, last ? R : I] : [first ? R : I, last ? R : I, last ? R : I, first ? R : I], box = side ? { x: K.x, y: at, w: K.w, h: s } : { x: at, y: K.y, w: s, h: K.h }; at += s + G; return f({ c: C, g, id: uidNow, side, small: g.small, rest: !sc.alerts.length, r, ...m, ...box }); }).join('');
  }
  // Mute first and largest, then Mute all, Menu, Stop at the far end. pend: 0..1, how far the change of target has come
  function keys(sc, g, st) {
    const side = !!g.keys.side, small = g.small, lab = !!sc.extraKey;
    const a = sc.alerts.find(a => a.id === st.key) ?? st.last[st.key] ?? null, on = sc.alerts.includes(a) && !a.muted && !sc.soundOff, pend = st.keyAt == null ? 0 : clamp((st.now - st.keyAt + 1) / (HOLD.key + 1), 0, 1);
    const size = side ? (lab ? [58, 56, 56, 58] : small ? [70, 56, 58] : [68, 60, 70]) : lab ? [66, 60, 56, 56] : small ? [62, 56, 58] : [72, 56, 70];
    return bar(sc, g, [[F.muteKey, { a, on, lead: !!a && a.id === st.lead, fast: !!a?.fastClosing, pend, muted: !!a?.muted, names: a ? target(a, sc.alerts) : ['no alert'] }, null], ...(lab ? [[F.saveKey, {}, size[0]]] : []), ...[[F.allKey, { off: !!sc.soundOff }], [F.menuKey, {}], [F.stopKey, {}]].map((v, i) => [...v, size[size.length - 3 + i]])]);
  }

  /* ===== 8 draw ===== */
  let uid = 0, uidNow = ''; const WAKE = 400;
  function draw(el, sc, opt) {
    const { w: W, h: H, key = sc.id, now = 0, motion } = opt, geo = TH.geo[`${W}x${H}`], g = { ...geo, ...(sc.edition === 'lab' ? geo.lab : {}), W, H }, p = polar(g), id = uidNow = el.dataset.uid ??= 'h' + ++uid, night = !!(opt.night ?? sc.night); C = TH.tone[night ? 'night' : 'day'];
    const st = step(sc, key, now), lead = sc.alerts.find(a => a.id === st.lead) ?? null, calm = !sc.alerts.length, side = !!g.keys.side, dead = !!sc.deaf || sc.listening === false;
    if (sc.deaf && side) g.rows = [g.rows[0], g.rows[1] + 24, g.rows[2], g.rows[3] - 24];
    const old = {}; if (motion) el.querySelectorAll('[data-move]').forEach(e => old[e.dataset.move] = [+e.dataset.x, +e.dataset.y]);
    const open = calm, last = p.P(p.R(BACK), 180)[1], y1 = side ? H - 24 : open ? last + (g.small ? 30 : 50) : g.rows[1] + 6;   // open: nothing below the picture, the light runs on
    const mode = sc.parked || sc.listening === false ? 'off' : sc.deaf ? 'dead' : (night ? 'night' : '') + (calm ? 'calm' : night ? '' : 'alert'), scaleNow = sc.parked ? [] : scale(g, p), low = scaleNow.at(-2);
    const still = CRYSTAL.paint(g, p, mode, { y1, fade: side ? 60 : open ? 90 : 46, dash: F.dashes({ g, p, from: low ? low.y + low.h + 4 : p.hub[1] + 60, to: Math.min(last, y1) - 6 }), labels: scaleNow, open: open ? 1 : 0, tick: C.line });
    const pic = picture(sc, g, p, st, lead, id);
    const body = sc.parked ? F.parked({ c: C, sc, g, p, id }) + bar(sc, g, [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']].map(([t, icon]) => [F.goKey, { t, icon }, null]))
      : F.hub({ c: C, g, p, id, mph: sc.mph ?? 0, dead }) + pic.signs + (calm ? F.calm({ c: C, sc, g, p, id, last }) : (side ? F.panel({ c: C, g, id }) : '') + rows(sc, g, st, lead)) + keys(sc, g, st);
    let cv = el.querySelector('canvas'); if (!cv || cv.from !== still) { const before = cv;     // the static layer changes only with size, night or hearing
      el.innerHTML = '<canvas data-kit style="position:absolute;left:0;top:0"></canvas><div></div>'; cv = el.firstChild; cv.width = still.width; cv.height = still.height; cv.style.width = W + 'px'; cv.style.height = H + 'px'; cv.getContext('2d').drawImage(still, 0, 0); cv.from = still; el.style.position = 'relative'; if (motion && before) { el.insertBefore(before, el.lastChild); before.animate([{ opacity: 1 }, { opacity: 0 }], { duration: WAKE, easing: 'ease-out', fill: 'forwards' }).onfinish = () => before.remove(); } }
    el.lastChild.innerHTML = `<svg width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" style="display:block;position:relative" role="img" aria-label="${esc(sc.label ?? '')}">${F.defs({ c: C, g, p, id })}${pic.svg}${side ? body + head(sc, g) : head(sc, g) + body}</svg>`;
    // an alert that begins to lead: everything can be read on the first frame. Then its light settles: the heat cools, the light runs out into the crystal, the lamp gives way
    const woke = motion && lead && (el.lead !== lead.id || !!lead.fastClosing && !el.hot); el.lead = lead?.id; el.hot = !!lead?.fastClosing;
    if (woke) { el.querySelectorAll('[data-wake=heat]').forEach(e => e.animate([{ opacity: .9 }, { opacity: 0 }], { duration: WAKE, easing: 'cubic-bezier(.2,.6,.3,1)' }));
      el.querySelectorAll('[data-wake=light]').forEach(e => e.animate([{ opacity: .15, transform: 'scale(.35)' }, { opacity: 1, transform: 'none' }], { duration: WAKE, easing: 'cubic-bezier(.1,.8,.2,1)' })); }
    if (motion) el.querySelectorAll('[data-move]').forEach(e => {            // what is new stands there at once, what was there slides to its new place
      const o = old[e.dataset.move]; if (!o) return; const dx = o[0] - e.dataset.x, dy = o[1] - e.dataset.y;
      if (Math.abs(dx) + Math.abs(dy) > .5) e.animate([{ transform: `translate(${dx}px,${dy}px)` }, { transform: 'none' }], { duration: 280, easing: 'cubic-bezier(.2,.7,.2,1)' });
    });
    return { lead: st.lead, target: st.key, order: [...st.order], marks: pic.marks, labels: pic.labels };
  }
  return {
    draw, step, forms: F, forget: k => { delete mem[k]; }, finger: (k, down) => { if (mem[k]) mem[k].finger = down; },
    ready: () => Promise.all(TH.loads.map(f => document.fonts.load(f))).then(() => memo.clear(), () => {}),
    tools: { text, width, fit, glyph, rect, n1, rad, clamp, esc, numberW, unitSize, waveSize, polar, scale, doubt, distance, direction, movement, certainty },
  };
})();
