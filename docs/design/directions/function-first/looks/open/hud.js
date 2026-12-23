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
 *   side unknown           a soft band all round with one question mark in it: anywhere around
 *   no distance            nothing on the scale: the frame outside it lights on that side. Side unknown too: light round the hub that ends nowhere in particular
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
    const line = o.hollow ? ` stroke="${c}" stroke-width="${n1(Math.max(3.6, s * .062))}" stroke-linejoin="round"` : '';
    return `<text ${at} fill="${c}"${line}${o.alert ? ' data-alert' : ''}` + ` data-bg="${o.bg ?? C.bg}">${raise(t, s, role)}</text>`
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
  /* movement: signs and words. The bar in a sign is you:
   *   closer = a full arrow that lands on the bar, away = a thin arrow that leaves it, steady = two lines, fast = three heads in a row on a plate, bars = loudness of a band.
   *   The arrow moves on the screen as the thing does on the road: from above when it is ahead, from below when it is behind */
  const movement = a => {
    if (a.muted) return { t: `muted, ${a.muted} left`, brief: `${a.muted} left`, briefSign: 'mute' }; if (a.passed) return { signs: ['away'], t: 'passed' }; if (quiet(a)) return { t: `heard ${a.silentS} s ago` };
    if (a.rangeHidden || !a.trend) return null;                              // a hidden range hides this too: no word may tell how close it is
    if (a.kind === 'r8') return { signs: [a.trend], n: a.strength ?? 0, bars: 1, t: a.trend };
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
  const SHORT = { patrol: 'Controller', router: 'Router', report: 'Report', aircraft: 'Aircraft' };                         // where the full name has no room even in narrow letters; the sign beside it says the rest
  const nameOf = a => { const n = a.kind === 'r8' ? `${a.name} band` : a.name, w = { medium: 'Likely', low: 'Possible' }[a.confidence]; return w && a.kind !== 'r8' ? `${w} ${low(n)}` : n; };
  const twoLines = t => { const i = t.lastIndexOf(' '); return i < 0 ? [t] : [t.slice(0, i), t.slice(i + 1)]; };
  // name on the mute key, long and short. Two of the same kind: the side tells them apart, and if that is the same, the distance
  const target = (a, all) => {
    const full = a.kind === 'r8' ? `${a.name} band` : a.name, short = SHORT[a.kind] ?? full;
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
    const { cx, cy, r0, k } = g, R = ft => r0 + k * (Math.log10(Math.max(100, ft)) - 2);
    const P = (r, b) => [cx + r * Math.sin(rad(b)), cy - r * Math.cos(rad(b))], at = (r, b) => P(r, b).map(n2).join(' ');
    const arc = (r, b, q) => `M${at(r, b)}A${n2(r)} ${n2(r)} 0 ${q - b > 180 ? 1 : 0} 1 ${at(r, q)}`;                  // path along a ring from b to q
    const sector = (r, r2, b, q) => `${arc(r2, b, q)}L${at(r, q)}A${n2(r)} ${n2(r)} 0 ${q - b > 180 ? 1 : 0} 0 ${at(r, b)}Z`;
    const circle = (r, more = '') => `<circle cx="${cx}" cy="${cy}" r="${n2(r)}" fill="none" ${more}/>`;
    const top = cy - R(FAR), half = y => 7 + (y - top) * (g.road - 7) / (cy - top);   // half the width of the road at height y: one straight line from far ahead to your feet, narrower than the hub that lies on it
    return { cx, cy, r0, R, P, at, arc, sector, circle, top, half };
  };
  /* one outline round several bodies, with a round fillet of k dp where they meet: the slab and the tag that grows out of it are one shape.
   * bodies: ['sector', b, u, r, r2]  ['box', x, y, w, h, corner]  ['disc', x, y, r]. Distance fields joined, then the zero line traced on a grid of 1 dp. Cheap, and only run when a place changes */
  const blobs = new Map();
  function blob(g, bodies, k = 10) {
    const key = JSON.stringify([g.cx, g.cy, bodies.map(b => b.map(v => typeof v === 'number' ? n1(v) : v)), k]); if (blobs.has(key)) return blobs.get(key);
    let X0 = 1e9, Y0 = 1e9, X1 = -1e9, Y1 = -1e9; const grow = (x, y, q) => { X0 = Math.min(X0, x - q); Y0 = Math.min(Y0, y - q); X1 = Math.max(X1, x + q); Y1 = Math.max(Y1, y + q); };
    const field = bodies.map(([kind, ...v]) => {
      if (kind === 'box') { const [x, y, w, h, q] = v; grow(x, y, 2); grow(x + w, y + h, 2); return (X, Y) => { const a = Math.abs(X - x - w / 2) - w / 2 + q, b = Math.abs(Y - y - h / 2) - h / 2 + q; return Math.hypot(Math.max(a, 0), Math.max(b, 0)) + Math.min(Math.max(a, b), 0) - q; }; }
      if (kind === 'disc') { const [x, y, q] = v; grow(x, y, q + 2); return (X, Y) => Math.hypot(X - x, Y - y) - q; }
      const [b, u, r, r2] = v, soft = Math.min(3, (r2 - r) / 3), m = (r + r2) / 2, t = (r2 - r) / 2 - soft, a = rad(Math.min(u, 178)) - soft / m, s = Math.sin(a), c = Math.cos(a), S = Math.sin(rad(b)), Q = Math.cos(rad(b));
      for (let q = b - u; q <= b + u; q += 5) grow(g.cx + r2 * Math.sin(rad(q)), g.cy - r2 * Math.cos(rad(q)), 6); for (const q of [b - u, b + u]) for (const R of [r, r2]) grow(g.cx + R * Math.sin(rad(q)), g.cy - R * Math.cos(rad(q)), 4);
      return (X, Y) => { const x = X - g.cx, y = g.cy - Y, e = Math.abs(x * Q - y * S), f = x * S + y * Q, px = c * e - s * f, py = s * e + c * f; return Math.max(Math.abs(Math.hypot(px, py) - m) - t, Math.hypot(px, Math.max(0, Math.abs(m - py) - t)) * Math.sign(px)) - soft; };
    });
    const join = (a, b) => Math.max(k, Math.min(a, b)) - Math.hypot(Math.max(k - a, 0), Math.max(k - b, 0));
    X0 = Math.floor(X0) - k; Y0 = Math.floor(Y0) - k; const nx = Math.ceil(X1 + k - X0) + 1, ny = Math.ceil(Y1 + k - Y0) + 1, V = new Float32Array(nx * ny), next = new Map();
    for (let j = 0; j < ny; j++) for (let i = 0; i < nx; i++) V[j * nx + i] = field.reduce((v, f) => { const d = f(X0 + i, Y0 + j); return v == null ? d : join(v, d); }, null);
    const CELL = [[], ['LT'], ['TR'], ['LR'], ['RB'], ['LT', 'RB'], ['TB'], ['LB'], ['BL'], ['BT'], ['TR', 'BL'], ['BR'], ['RL'], ['RT'], ['TL'], []];
    for (let j = 0; j + 1 < ny; j++) for (let i = 0; i + 1 < nx; i++) {
      const o = j * nx + i, on = (V[o] < 0) + 2 * (V[o + 1] < 0) + 4 * (V[o + nx + 1] < 0) + 8 * (V[o + nx] < 0), id = { T: o * 2, L: o * 2 + 1, B: (o + nx) * 2, R: (o + 1) * 2 + 1 };
      for (const [a, b] of CELL[on]) next.set(id[a], id[b]);
    }
    const at = e => { const o = e >> 1, i = o % nx, j = (o - i) / nx, q = o + (e & 1 ? nx : 1), t = V[o] / (V[o] - V[q]); return e & 1 ? `${n1(X0 + i)} ${n1(Y0 + j + t)}` : `${n1(X0 + i + t)} ${n1(Y0 + j)}`; };
    let d = ''; while (next.size) { const [from] = next.keys(); let e = from; const pts = []; while (next.has(e)) { pts.push(at(e)); const n = next.get(e); next.delete(e); e = n; } if (pts.length > 8) d += 'M' + pts.join('L') + 'Z'; }
    if (blobs.size > 400) blobs.clear(); blobs.set(key, d); return d;
  }
  // where it can be: null = a point, else a list of [bearing, half width]
  const doubt = a => {
    if (a.bearing != null) return (a.bearingUnc ?? 5) <= 15 ? null : [[a.bearing, a.bearingUnc]];
    const u = a.bearingUnc, side = u ?? 37.5, wide = u ?? 55;
    return { ahead: [[0, wide]], 'ahead right': [[45, side]], 'ahead left': [[-45, side]], behind: [[180, wide]], 'behind right': [[135, side]], 'behind left': [[-135, side]],
      beside: [[-90, 30], [90, 30]], 'beside left': [[-90, 30]], 'beside right': [[90, 30]] }[a.rel] ?? [[0, 180]];
  };
  // the frame outside the scale from bearing b to q: d = path, from = where it starts
  const framePath = (g, b, q) => {
    const [x0, y0, x1, y1] = g.frame, meet = (v, lo, hi, at) => v > 1e-6 ? (hi - at) / v : v < -1e-6 ? (lo - at) / v : 1e9;
    const pt = d => { const s = Math.sin(rad(d)), c = -Math.cos(rad(d)), t = Math.min(meet(s, x0, x1, g.cx), meet(c, y0, y1, g.cy)); return [g.cx + s * t, g.cy + c * t]; };
    const corners = [[x1, y0], [x1, y1], [x0, y1], [x0, y0]].map(([x, y]) => ({ x, y, b: (Math.atan2(x - g.cx, g.cy - y) * 180 / Math.PI + 360) % 360 })), on = [];
    for (const c of corners) for (const round of [-360, 0, 360]) if (c.b + round > b && c.b + round < q) on.push({ ...c, b: c.b + round });
    return { from: pt(b), d: 'M' + [pt(b), ...on.sort((m, n) => m.b - n.b).map(c => [c.x, c.y]), pt(q)].map(v => v.map(n1).join(' ')).join('L') };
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
        + sum(discs, q => over0((d + q.d) / 2 + 6 - Math.hypot(x - q.x, y - q.y)))
        + sum(boxes, b => b.ft ? clamp(d / 2 - 2 - apart(x, y, b), 0, 2.5) : over0(d / 2 + 2 - apart(x, y, b))),
      box: (b, own) => over0(x0 + 2 - b.x) + over0(b.x + b.w - x1 + 2) + over0(y0 - b.y) + over0(b.y + b.h - y1) + over0(g.r0 + 3 - apart(g.cx, g.cy, b))
        + sum(discs, q => q.id === own ? 0 : over0(q.d / 2 + 3 - apart(q.x, q.y, b)))
        + sum(boxes, q => Math.min(q.ft ? 5 : 1e9, over0(cover(b, q) + 3))),
    };
  }
  // v = what a place costs by itself, cost = what stands in its way there
  const cheapest = (list, cost) => { let best = null; for (const c of list) { const s = (c.v ?? 0) + cost(c) * 8; if (!best || s < best.sum) best = { ...c, sum: s }; } return best; };

  // the seats of the scale's labels: each in a gap of its own ring. side 1 = right, -1 = the mirrored seat on the left; low = "300 ft" gives way to what stands beside you
  const scale = (g, p, side = 1, low = false) => g.labels.map(([ft, t, seat, out = 0]) => {
    const role = TH.type.label, wd = g.small && t.length > 6 ? role.min : role.wd, w = width(t, LEAST, 'label', wd), h = LEAST * CAP, b = side * (low && ft === 300 ? g.low : seat), [x, y] = p.P(p.R(ft) + (low ? 0 : out), b);
    return { ft, t, wd, b, low: low && ft === 300, x: x - w / 2 - 2, y: y - h / 2 - 3, w: w + 4, h: h + 6 };
  });
  // the scale keeps its side. It crosses over as a whole when a slab lies on it and the other side is free
  const scaleSide = (sc, g, p, st) => {
    const near = sc.alerts.filter(a => !blind(a) && doubt(a) && doubt(a)[0][1] < 180), beside = near.some(a => group(a) === BESIDE);
    const hit = side => scale(g, p, side, beside).filter(l => near.some(a => [0, .5, 1].some(i => [0, 1].some(j => { const x = l.x + l.w * i - g.cx, y = l.y + l.h * j - g.cy, r = Math.hypot(x, y), b = Math.atan2(x, -y) * 180 / Math.PI;
      return r > p.R(a.minFt ?? 0) - 2 && r < p.R(a.maxFt ?? BACK) + 2 && doubt(a).some(([h, u]) => turn(b, h) < u); })))).length;
    if (beside) st.lowAt = st.now; const low = beside || st.now - (st.lowAt ?? -99) < HOLD.seat;      // it comes back late: what passes on the side seldom passes alone
    st.side ??= 1; if (hit(st.side) > hit(-st.side)) st.side *= -1; return scale(g, p, st.side, low);
  };
  // the leader's tag: the distance, with the pictogram when that has no room in the slab
  const tagFor = (g, a, max = 999, icon = false) => {
    if (blind(a) || g.tagless) return null;
    const q = distance(a), k = g.small ? .86 : 1, make = (s, wd) => ({ q, s, wd, icon, h: TH.shape.tagH * k, w: numberW(q, s, wd, .66) + 18 + (icon ? s * .86 + 6 : 0) });
    let s = TH.shape.tagText * k, wd = 88, t = make(s, wd);
    while (t.w > max && (wd > 42 || s > 24.2)) { wd > 42 ? wd -= 2 : s -= 1; t = make(s, wd); }
    return t;
  };

  function layout(sc, g, p, st, lead) {
    const view = [...g.view]; if (sc.deaf && !g.keys.side) view[1] = g.head[1] + 28;
    const [x0, y0, x1, y1] = view, bd = board(g, view), [dLead, dOther, dMany, dCrowd, dRest] = g.disc, marks = [], plates = [], labels = scaleSide(sc, g, p, st), crowd = st.order.length > 5;
    // a sign beyond half a mile is a little smaller and dimmer: far looks far
    const far = a => a !== lead && !blind(a) && reach(a) > 2640, size = a => (dim(a) ? Math.min(dRest, crowd ? dCrowd : dRest) : a === lead ? dLead : crowd ? dCrowd : st.order.length > 3 ? dMany : dOther) * (far(a) ? .85 : 1);
    // how far the picture reaches on a bearing, m from its edge
    const edge = (b, m) => { const s = Math.sin(rad(b)), c = -Math.cos(rad(b)); return Math.min(Math.abs(s) > .01 ? (s > 0 ? x1 - m - g.cx : x0 + m - g.cx) / s : 1e9, Math.abs(c) > .01 ? (c > 0 ? y1 - m - g.cy : y0 + m - g.cy) / c : 1e9); };
    const setDisc = (m, x, y, d) => { m.discs.push({ x, y, d }); bd.add({ x, y, d, id: m.a.id }); };
    const setTag = (m, t, list) => { m.tag = cheapest(list.map(c => ({ ...t, ...c })), c => bd.box(c, m.a.id)); const { x, y, w, h } = m.tag; bd.add({ x, y, w, h }); };
    labels.forEach(bd.add);

    // side unknown: a band all round, and one question mark in it. Its seat is fixed, 10 o'clock; another corner only when something stands there
    const ask = (m, r, d) => { const { t } = cheapest([-60, 60, -120, 120, -40, 40, -140, 140].map((t, i) => ({ t, v: i * 3 })), c => bd.disc(...p.P(r, c.t), d)); setDisc(m, ...p.P(r, t), d); };

    // either side: a small sign in each slab, the leader's tag outside the left one. A second such alert sits further forward in the slab, at last farther out
    const sides = a => {
      const parts = doubt(a), r = Math.max(p.R(a.minFt ?? 0), g.r0 + 2), r2 = Math.max(p.R(a.maxFt ?? BACK), r + 20), d = Math.min(size(a), dMany), mid = (r + r2) / 2 + 1, spots = [];
      const m = { a, kind: 'area', parts, r, r2, best: a.ft ? p.R(a.ft) : null, strap: parts.length > 1, discs: [] }, both = c => parts.map(([b]) => p.P(c.q, b - Math.sign(b) * c.on)); marks.push(m);
      for (let q = mid; q < edge(90, d / 2 + 1); q += 3) for (const on of [0, 10, 20, 28]) spots.push({ q, on, v: (q - mid) * 1.5 + (on ? 14 + on * .4 : 0) });
      for (const [x, y] of both(cheapest(spots, c => sum(both(c), ([x, y]) => bd.disc(x, y, d))))) setDisc(m, x, y, d);
      const left = parts[0][0] < 0, t = a === lead && tagFor(g, a, left ? g.cx - r2 - 2 - x0 : x1 - 2 - g.cx - r2);
      if (t) { setTag(m, t, [0, -14, 14, -28, 28].map(dy => ({ x: left ? g.cx - r2 + 1 - t.w : g.cx + r2 - 1, y: g.cy - t.h / 2 + dy, v: Math.abs(dy) }))); m.joined = true; }
    };

    // an exact place: the sign on the spot. If that is taken it steps outward on its own ray, tied to its wings by a stem
    const point = a => {
      const full = size(a), b = a.bearing ?? (/left/.test(a.rel) ? -90 : 90), max = edge(b, full / 2 + 1), true_ = p.R(a.ft), r = Math.min(true_, max), un = clamp(a.bearingUnc ?? 5, 3, 50);
      const u = Math.max(un, Math.max(r * Math.sin(rad(un)), full / 2 + (st.order.length > 5 ? 6 : 9)) / r * 180 / Math.PI), spots = [];   // u: half width of the wings, never hidden by the sign
      const crosses = q => q - r > full / 2 && [.2, .4, .6, .8, 1].some(i => { const [x, y] = p.P(r + (q - r) * i, b); return labels.some(l => x > l.x && x < l.x + l.w && y > l.y && y < l.y + l.h); });
      const main = marks.find(m => m.a === lead && m.kind === 'area' && !m.round), slab = (q, h, d) => main && q > main.r - d / 2 && q < main.r2 + d / 2 + 1 && main.parts.some(([B, U]) => turn(h, B) < U) ? 9 : 0;   // the lit slab belongs to the leader: another sign stands at its outer edge, a stem leads to the true place
      const claims = sc.alerts.filter(o => o !== a && o !== lead && spot(o) && !dim(o) && o.bearing != null).map(o => p.P(p.R(o.ft), o.bearing)), claim = (q, h, d) => sum(claims, ([X, Y]) => { const [x, y] = p.P(q, h); return over0(d + 3 - Math.hypot(X - x, Y - y)); }) * .8;   // whoever steps aside does not step on the true place of another
      for (const d of [full, Math.min(full, dCrowd)]) {                      // a smaller sign near its spot is better than a large one far away
        const less = (full - d) * .8;
        for (let q = r; q <= max; q += 2) spots.push({ q, d, v: less + (q - r) * .2 + over0(q - r - 30) + (crosses(q) ? 20 : 0) });
        for (const t of [-6, 6, -11, 11, -17, 17, -24, 24, -32, 32, -40, 40]) for (let q = r - 8; q <= Math.min(max, r + 38); q += 4) if (q > g.r0 + d / 2 + 2) spots.push({ q, d, t, v: less + 1 + Math.abs(t) * .22 + Math.abs(q - r) * .25 + (Math.abs(t) > d / 2 ? 5 : 0) });   // to the side: a little and it still covers its place, more and a stem ties it there
        for (let q = r - 2; q > g.r0 + d / 2; q -= 2) spots.push({ q, d, v: less + 12 + (r - q) * .4 });   // inward only when there is no room outside
      }
      const on = c => b + (c.t ?? 0) / c.q * 180 / Math.PI, best = cheapest(spots.map(c => ({ ...c, v: c.v + slab(c.q, on(c), c.d) + claim(c.q, on(c), c.d) })), c => bd.disc(...p.P(c.q, on(c)), c.d)), { q, d } = best, [x, y] = p.P(q, on(best)), [X0, Y0] = p.P(r, b);
      const m = { a, kind: 'point', b, r, u, beyond: true_ > max + 3, discs: [], aside: !!best.t, stem: Math.hypot(x - X0, y - Y0) > d / 2 ? [[X0, Y0], [x, y]] : null }; marks.push(m); setDisc(m, x, y, d);
      const t = a === lead && tagFor(g, a), out = b >= 0 ? 1 : -1, tags = []; if (!t) return;
      for (const e of [out, -out]) for (const dy of [0, -10, 10, -20, 20, -25, 25, -30, 30, -35, 35, -42, 42]) {   // beside the sign, rather outside, not over the end of a wing
        const X = e > 0 ? x + d / 2 - 5 : x - d / 2 + 5 - t.w, Y = y - t.h / 2 + dy, [wx, wy] = p.P(r, b + e * u), covers = wx > X - 6 && wx < X + t.w + 6 && wy > Y - 7 && wy < Y + t.h + 7;
        tags.push({ x: X, y: Y, v: Math.abs(dy) * .3 + (e === out ? 0 : 6) + (covers ? 8 : 0)});
      }
      for (const e of [-1, 1]) for (let dx = -60; dx <= 60; dx += 6) for (const lift of [0, 12]) tags.push({ x: x - t.w / 2 + dx, y: e < 0 ? y - d / 2 + 3 - t.h - lift : y + d / 2 - 3 + lift, v: 14 + Math.abs(dx) * .1 });   // above or below
      for (const c of tags) c.v += over0(apart(x, y, { ...c, w: t.w, h: t.h }) - d / 2) * 1.5 + (y < g.cy && c.x < g.cx + 8 && c.x + t.w > g.cx - 8 ? 9 : 0);   // it stays at its sign and leaves the lane ahead open
      setTag(m, t, tags); m.joined = apart(x, y, m.tag) < d / 2 + 2;
    };

    // an estimate or a band: the sign keeps to the centre line of its slab
    const area = a => {
      const [[b, u]] = doubt(a), round = u >= 180, open = a.maxFt == null, r = Math.max(p.R(a.minFt ?? 0), g.r0 + 1), r2 = open ? Math.min(p.R(BACK), edge(b, 4)) : Math.max(p.R(a.maxFt), r + 14);
      const best = a.ft ? Math.max(p.R(a.ft), r + 4) : null, d = round ? Math.min(size(a), dMany) : crowd && a !== lead ? 20 : size(a), mid = best ?? (open ? r + d * .7 : (r + r2) / 2);
      const m = { a, kind: 'area', parts: [[b, u]], r, r2, best, open, round, discs: [] }; marks.push(m); if (round) return ask(m, mid, d);
      // no room there: the leader's sign goes into its tag, a resting one goes, any other sits beside the line, inside its own slab
      const stay = r2 - d * .3, inTag = a === lead && !g.tagless, end = Math.max(mid, inTag ? stay : Math.min(r2 + 42, edge(b, d / 2 + 1))), spots = [];
      for (let q = mid; q <= end; q += 2) spots.push({ q, on: 0, v: (q - mid) * .2 });
      if (!dim(a) && a !== lead) for (const on of [.3, -.3, .5, -.5, .7, -.7])   // the leader never leaves the middle of its slab: beside it would read as another direction
        for (let q = r + d / 2; q <= Math.max(mid, stay); q += 4) spots.push({ q, on: on * u, v: 16 + Math.abs(on) * 20 });
      const seat = cheapest(spots, c => bd.disc(...p.P(c.q, b + c.on), d)), seated = !(inTag || dim(a)) || seat.sum - seat.v < 26;
      if (seated) { setDisc(m, ...p.P(seat.q, b + seat.on), d); if (seat.q > stay) m.stem = [p.P(mid, b), p.P(seat.q, b)]; }
      // the tag: at an end of the best-guess line, which runs on into it; or on the far side of the slab
      const t = a === lead && tagFor(g, a, 170, !seated), back = Math.abs(b) > 90, tags = []; if (!t) return;
      for (const e of [-1, 1]) {
        const [ex, ey] = p.P(mid, b + (back ? -e : e) * u), x = e < 0 ? ex + 1 - t.w : ex - 1, wrong = Math.abs(b) > 20 && !back && Math.sign(b) !== e;
        for (const dy of [0, 8, -8, 16, -16, 26, -26, 38, -38, 50, -50, 62, -62, 76]) for (const at of [x, clamp(x, x0 + 3, x1 - 3 - t.w)])
          tags.push({ x: at, y: ey - t.h / 2 + dy, v: Math.abs(dy) * .4 + (e < 0 ? 0 : 5) + (wrong ? 25 : 0) + Math.abs(at - x), joined: at === x && Math.abs(dy) < 27, end: [ex, ey, e] });
      }
      const half = Math.abs(Math.sin(rad(b))) * t.w / 2 + Math.abs(Math.cos(rad(b))) * t.h / 2;
      for (const out of [0, 10, 24]) { const [x, y] = p.P(r2 + 6 + half + out, b); tags.push({ x: x - t.w / 2, y: y - t.h / 2, v: 14 + out * .4 }); }
      for (const c of tags) { let n = 0; for (let i = 0; i <= 6; i++) for (let j = 0; j <= 2; j++) { const X = c.x + t.w * i / 6 - g.cx, Y = c.y + t.h * j / 2 - g.cy, R = Math.hypot(X, Y); if (R > r - 3 && R < r2 + 3 && turn(Math.atan2(X, -Y) * 180 / Math.PI, b) < u + 2) n++; } c.v += over0(n - 5) * 7; }
      setTag(m, t, tags); m.joined = !!m.tag.joined;
    };

    // no distance: never a place on the scale. Known side: the frame outside it, with the band or the pictogram set in. Side unknown too: a band round the car
    const unplaced = a => {
      const parts = doubt(a), round = parts[0][1] >= 180, m = { a, kind: round ? 'around' : 'frame', discs: [] }; marks.push(m);
      if (round) return ask(m, g.r0 + (g.small ? 15 : 18), Math.min(size(a), dMany) - 2);
      m.paths = parts.map(([b, u]) => framePath(g, b - u, b + u).d);
      m.plates = parts.map(([b]) => {
        const [x, y] = framePath(g, b, b).from, h = g.small ? 22 : 26, w = a.kind === 'r8' ? width(a.name, 24, 'number') + 20 : h + 8, [, top, , foot] = g.frame;
        const o = { x: clamp(x, x0 + w / 2 + 2, x1 - w / 2 - 2) - w / 2, y: clamp(y - h / 2, top - 8, foot + 6 - h), w, h };
        while (plates.some(q => q.y === o.y && Math.abs(q.x - o.x) < (q.w + w) / 2 + 8)) o.x += 10;   // two on one side stand next to each other
        plates.push(o); return o;
      });
    };

    // the leader first, then the near ones; what rests takes what is left
    const spot = a => !blind(a) && (a.exact || !doubt(a)), near = (a, b) => (b === lead) - (a === lead) || reach(a) - reach(b), each = (f, form) => sc.alerts.filter(f).sort(near).forEach(form);
    const slab = a => !blind(a) && !spot(a), beside = a => group(a) === BESIDE;
    const all = a => group(a) === UNKNOWN;                                    // the leader's slab is laid first, then what has a place, last what could be anywhere
    each(a => blind(a) && !all(a), unplaced); each(a => slab(a) && beside(a), sides); each(a => a === lead && slab(a) && !beside(a), area); each(a => a === lead && blind(a) && all(a), unplaced); each(a => spot(a) && !dim(a), point);
    each(a => a !== lead && slab(a) && !beside(a) && !all(a) && !dim(a), area); each(a => slab(a) && !beside(a) && !all(a) && dim(a), area); each(a => spot(a) && dim(a), point);
    each(a => a !== lead && all(a) && slab(a), area); each(a => a !== lead && all(a) && blind(a), unplaced);
    // the outline of what is lit for the leader: its slab, or its sign, with the tag growing out of it
    const first = marks.find(m => m.a === lead); if (first?.kind === 'area' && !first.round || first?.kind === 'point') { const { x, y, w, h } = first.tag ?? {}, in_ = first.kind === 'area' && !first.strap ? 7 : 0, tag = first.joined ? [['box', x - (x > g.cx ? in_ : 0), y, w + in_, h, TH.shape.tag]] : [];   // it runs on a little under the end of the slab
      first.shape = blob(g, first.kind === 'area' ? [...first.parts.map(([b, u]) => ['sector', b, u, first.r, first.r2]), ...tag] : [['disc', first.discs[0].x, first.discs[0].y, first.discs[0].d / 2 + 3.5], ...tag], first.joined ? 10 : 1); }
    const wingEnds = [-1, -.75, -.5, .5, .75, 1], touches = (l, x, y, d) => apart(x, y, { x: l.x, y: l.y + 2, w: l.w, h: l.h - 4 }) < d / 2;
    const tagOn = (l, t) => t.x < l.x + l.w && t.x + t.w > l.x && t.y < l.y + l.h - 2 && t.y + t.h > l.y + 2;
    const under = (l, m) => [0, .5, 1].some(i => {                           // is there a ring, a slab or a stem under the label?
      const x = l.x + l.w * i - g.cx, y = l.y + l.h / 2 - g.cy, r = Math.hypot(x, y), b = Math.atan2(x, -y) * 180 / Math.PI;
      if (m.stem && r < Math.hypot(m.stem[1][0] - g.cx, m.stem[1][1] - g.cy) && turn(b, m.b ?? m.parts[0][0]) < 18) return true;
      if (m.kind === 'around') return r < p.R(300) + 6; if (m.kind === 'point') return Math.abs(r - m.r) < 14 && turn(b, m.b) < m.u + 6;
      return m.kind === 'area' && r > m.r - 2 && r < m.r2 + 2 && m.parts.some(([h, u]) => turn(b, h) < u + 1);
    });
    // the slab of the leader lies between two distances of the scale: these two labels light up
    const main = marks.find(m => m.a === lead && m.kind === 'area'), lo = main && [...MARKS].reverse().find(ft => ft <= Math.max(100, lead.minFt ?? 100)), hi = main && MARKS.find(ft => ft >= (lead.maxFt ?? BACK));
    for (const l of labels) {
      l.on = !!main && (l.ft === lo || l.ft === hi);
      l.off = marks.some(m => (m.kind === 'area' && !m.round || m.kind === 'around' && m.a === lead) && under(l, m)) || marks.some(m => m.discs.some(q => touches(l, q.x, q.y, q.d - 5)) || m.tag && tagOn(l, m.tag) || m.kind === 'point' && wingEnds.some(i => touches(l, ...p.P(m.r, m.b + m.u * i), 5)));   // what truly has its place on a label takes it
    }
    return { marks, labels };
  }

  function picture(sc, g, p, st, lead, id) {
    const { marks, labels } = layout(sc, g, p, st, lead), dead = !!sc.deaf || sc.listening === false, [x0, y0, x1, y1] = g.view;
    const main = marks.find(m => m.shape), shown = labels.filter(l => !l.off && !sc.parked), ground = [], slabs = [], rests = [], signs = [], tags = [], rank = m => (m.a === lead ? 4 : 0) + (m.kind === 'point' ? 2 : 0) + (m.round ? 0 : 1) - (dim(m.a) ? 8 : 0);
    for (const m of [...marks].sort((a, b) => rank(a) - rank(b))) {
      const { a } = m, t = { c: C, a, lead: a === lead, dim: dim(a), rest: resting(a), silent: quiet(a) }, stem = m.stem ? F.stem({ ...t, from: m.stem[0], to: m.stem[1] }) : '';
      if (m.kind === 'frame') ground.push(F.frame({ ...t, m }));
      if (m.kind === 'around') { slabs.push(`<g data-wake="${esc(a.id)}">${F.around({ ...t, g, p, id })}</g>`); }
      if (m.kind === 'area') { slabs.push(`<g data-wake="${esc(a.id)}"${m.round || m.parts.length > 1 ? '' : ` data-b="${m.parts[0][0]}"`}>${(m.round ? F.ring : F.slab)({ ...t, g, p, m, id, crowd: st.order.length > 5, cut: main?.a !== a && main?.shape, labels: shown })}</g>`); if (!dim(a) && !m.round && !m.strap) slabs.push(motion(a, m, g, p, marks)); signs.push(stem); }
      if (m.kind === 'point') (t.rest ? ground : signs).push(`<g data-wake="${esc(a.id)}">${stem + (m.shape && m.joined ? F.glow({ ...t, m, id }) : '') + F.wings({ ...t, p, m })}</g>`);
      if (!resting(a) && ['area', 'point'].includes(m.kind) && !m.round) rests.push(F.beam({ ...t, g, p, m }));
      if (m.tag) tags.push(F.tag({ c: C, a, m: m.tag, id, joined: m.joined }));
      m.discs.forEach((d, i) => (t.rest ? rests : tags).push(`<g data-move="${esc(a.id)}/${i}" data-x="${n1(d.x)}" data-y="${n1(d.y)}">${F.disc({ ...t, ...d, id, ask: !!(m.strap || m.round || m.kind === 'around'), far: a !== lead && !blind(a) && reach(a) > 2640, body: m.kind === 'point' && !m.stem })}</g>`));
      (m.plates ?? []).forEach(q => tags.push(F.bandPlate({ ...t, ...q })));
    }
    const rings = F.rings({ c: C, g, p, id, dead: dead && !sc.parked, marks: MARKS, back: BACK, labels: shown });
    const clip = `<defs><clipPath id="cv-${id}"><rect x="${x0 - 2}" y="${y0 - 6}" width="${x1 - x0 + 4}" height="${y1 - y0 + 8}"/></clipPath></defs>`;
    return { marks, labels, signs: signs.join('') + tags.join(''),
      svg: `${rings}${clip}<g clip-path="url(#cv-${id})">${[...ground, ...slabs, ...rests].join('')}</g>${shown.map(l => F.label({ c: C, ...l, dead })).join('')}` };
  }
  // the sign of movement between the slab and you, if there is room for it
  const motion = (a, m, g, p, marks) => {
    const [[b]] = m.parts, at = (r, k) => { const [x, y] = p.P(r, b); return marks.some(q => q.discs.some(d => Math.hypot(d.x - x, d.y - y) < d.d / 2 + 9)) ? '' : F.trendAt({ c: C, x, y, b, k }); };
    if (a.fastClosing) return F.rush({ c: C, g, p, b, r: m.r });
    if (a.trend === 'closer' && m.r - g.r0 > 20) return at((m.r + g.r0) / 2 + 1, 'closer');
    return a.trend === 'away' && m.r2 + 24 < g.view[3] - g.cy ? at(m.r2 + 14, 'away') : '';
  };

  /* ===== 6 rows. The engine finds a seat for every word, F.row draws them ===== */
  const unitSize = (s, share = TH.type.unit.share) => Math.min(Math.max(s * share, TH.type.unit.least), s * TH.type.unit.most);
  const unitRole = u => u === 'mi' ? 'mi' : u === 'GHz' ? 'GHz' : 'ft';
  const wave = s => Math.max(LEAST, s * .74);                                // the sign for "about" in front of a distance
  function numberW(q, s, wd, share) { const u = unitSize(s, share); return (q.pre ? width('~', wave(s), 'number') + 1 : 0) + width(q.num, s, 'number', wd) + (q.unit ? width(q.unit, u, unitRole(q.unit)) + s * .05 + 3 : 0); }
  // the second line in pieces: words, signs, or the plate of a fast one. brief 1 = short words, 2 = the sign alone where it says enough; full = room for "closing fast"
  const pieces = (a, brief = 0, full = false) => {
    const m = movement(a), out = [{ t: brief && a.rel === 'unknown' ? 'Side unknown' : direction(a), role: 'word' }]; if (!m) return out;
    if (m.signs?.[0] === 'fast') return [...out, { fast: full ? m.t : m.brief }];
    const signs = brief && m.briefSign ? [m.briefSign] : m.signs ?? [], word = brief > 1 && signs.length && !m.eta && !a.muted ? [] : [{ t: brief && m.brief || m.t, role: 'sure' }];
    const up = group(a) === BEHIND;
    return [...out, ...signs.map(k => ({ k, up })), ...word, ...(m.bars ? [{ k: 'bars', n: m.n }, ...(brief ? [] : [{ t: `${m.n}/8`, role: 'sure' }])] : [])];
  };
  const signW = (k, s) => s * ({ bars: 1.9, steady: .8, circle: .9, mute: 1 }[k] ?? .74), space = (r, s) => !r ? 0 : r.k ? s * .28 : s * .52;
  const pieceW = (q, s, wd) => q.fast ? s * 1.75 + width(q.fast, s, 'key', wd) + s * .45 : q.k ? signW(q.k, s) : width(q.t, s, q.role, wd);
  const lineW = (L, s, wd) => L.reduce((v, q, i) => v + space(L[i - 1], s) + pieceW(q, s, wd), 0);
  const lay = (L, x, y, s, wd) => L.map((q, i) => { x += space(L[i - 1], s); const w = pieceW(q, s, wd), o = { ...q, x, y, s, wd, w }; x += w; return o; });
  const toneOf = (a, isLead) => isLead ? C.act(a) : { ink: resting(a) ? C.quiet : C.ink, bg: C.bg, track: C.line };

  const band = a => dim(a) ? 2 : blind(a) ? 1 : reach(a) <= 2640 ? 0 : reach(a) <= 10560 ? 1 : 2;   // under half a mile, to 2 mi, beyond or at rest
  // where the yellow panel's light has fallen off, and where it is full again: the writing above is cream, the writing below dark
  const FALL = 26;
  const numberSpace = (q, a, s, wd) => numberW(q, s, wd) + (quiet(a) ? s * .05 * q.num.length + 4 : 0);

  // the one template: sign | name over direction and movement | distance over certainty. z = the row step
  function seats(a, z, w, h, isLead, most = Infinity) {
    const q = distance(a), T = TH.type, tx = 6 + z.sign + 10, xr = w - 12, room = xr - tx, short = () => nameOf({ ...a, name: SHORT[a.kind] ?? a.name }); let ns = z.name, lines = isLead ? nameOf(a).split(' ') : z.two ? twoLines(nameOf(a)) : [nameOf(a)];
    // a leader's name of three words stands in three lines when they fit with air between them: in its own size, then in the least size; else it is said in short
    const three = s => s * CAP + 3 * s * .95, most_ = h + 2 * z.over - (z.over ? 9 : 15); if (lines.length > 2 && three(ns) > most_) { ns = LEAST; if (three(ns) > most_) { ns = z.name; lines = short().split(' '); } }
    const n = lines.length, cap_ = ns * CAP, lead_ = ns * (ns < 20 ? 1.02 : 1.1);
    const size = q.words ? Math.max(26, z.num[1] * .62) : isLead ? z.lead : Math.min(z.num[band(a)], most), gap = (isLead && z.over ? Math.max(z.gap, 7.6) : z.gap) + (a.muted ? 5 : 0);
    // number and name narrow in turn until both have room; the figures never get condensed, then the number gets smaller
    let s = size, wd = q.words ? 84 : T.number.wd, nw = T.name.wd; const tight = () => numberSpace(q, a, s, wd) + (isLead ? 9 : 12) + Math.max(...lines.map(t => width(t, ns, 'name', nw))) > room;
    while (tight() && (wd > T.number.min || nw > 80)) { if (wd > T.number.min) wd -= 2; if (nw > 80 && wd < 86) nw -= 2; }
    while (tight() && s > size * .86) s -= .5; while (tight() && nw > T.name.min) nw -= 2; while (tight() && s > 28) s -= .5;
    if (tight() && n === 1 && SHORT[a.kind]) { lines = [short()]; nw = T.name.wd; while (tight() && nw > T.name.min) nw -= 2; }
    const tall = Math.max(s * CAP, Math.min(1, n - 1) * lead_ + cap_, n > 2 ? three(ns) - gap - z.word * CAP : 0), H = tall + gap + z.word * CAP, top = (h - H) / 2 - (isLead ? 0 : .6), base = top + (tall + s * CAP) / 2, foot = top + H;   // baselines of the number and of the second line
    const step = n > 2 ? (H - cap_) / 3 : lead_, first = n > 2 ? top + cap_ : base - s * CAP / 2 - ((n - 1) * step - cap_) / 2;
    // second line: all in words; if that is too long even in narrow letters, in brief; at last the sign without its word
    let sure, L, lw; const uw = width('Undo', z.word, 'key') + 22, long = () => lineW(L, z.word, lw) + (a.muted ? uw + 8 : sure ? 14 + width(sure, z.word, 'sure', lw) : 0) > room;
    for (const brief of [0, 1, 2]) { L = pieces(a, brief); sure = certainty(a, 0, brief); lw = 94; while (lw > (brief ? T.word.min : 60) && long()) lw -= 2; if (!long()) break; }
    const ph = Math.min(h + 2 * z.over - (z.over ? 0 : 6), Math.max(z.lead * CAP + gap + z.word * CAP, H, z.sign - 3) + (z.over ? 21 : 41));   // height of the leader's plate: ten dp above the figures, as much below the last line; the same for a short and a long distance
    return { a, h, ...toneOf(a, isLead), rest: resting(a), plate: isLead ? { x: 0, y: (h - ph) / 2, w, h: ph, r: Math.min(TH.shape.plate, ph * .26), glow: [xr - numberW(q, s, wd) * .5, base - s * CAP * .45, numberW(q, s, wd) * .72 + 30, s * 1.05] } : null, sign: { x: 6, y: (h - z.sign) / 2, d: z.sign },
      name: lines.map((t, i) => ({ t, x: tx, y: first + i * step, s: ns, role: 'name', wd: nw })), line: lay(L, tx, foot, z.word, lw), number: { q, xr, y: base, s, wd, hollow: quiet(a) },
      sure: sure && !a.muted ? { t: sure, x: xr, y: foot, s: z.word, role: 'sure', wd: lw, a: 'end' } : null,
      undo: a.muted ? { x: xr - uw + 2, y: foot - z.word * CAP - 6, w: uw, h: z.word * CAP + 12, s: z.word, base: foot } : null };
  }

  // two alerts: the same seats with room to breathe. Sign, name and movement above, below them the distance on the right and its certainty, spelled out, on the left
  function tall(a, z, w, h, isLead, most = Infinity) {
    const q = distance(a), x0 = z.x + 2, tx = x0 + z.sign + 15, xr = w - 18, room = xr - tx, H = z.sign + z.gap + z.lead * CAP, top = (h - H) / 2, base = top + H, mid = top + z.sign / 2;
    const nm = fit(nameOf(a), z.name, 'name', room, 92); let L, lw; for (const [brief, full] of [[0, true], [0, false], [1, false], [2, false]]) { L = pieces(a, brief, full); lw = 94; while (lw > 64 && lineW(L, z.word, lw) > room) lw -= 2; if (lineW(L, z.word, lw) <= room) break; }
    const uw = width('Undo', 24, 'key') + 36, full_ = q.words ? 58 : isLead ? z.lead : Math.min(z.num[band(a)], most); let sure, left, s, wd;
    // the certainty spelled out, or short when that costs the number more than a tenth of its size
    for (const say of [1, 0]) { sure = a.muted ? null : certainty(a, say); left = sure ? width(sure, z.word, 'sure', 80) + 16 : a.muted ? uw + 14 : 0; s = full_; wd = TH.type.number.wd;
      const wide = () => numberSpace(q, a, s, wd) > xr - x0 - left; while (wide() && wd > TH.type.number.min) wd -= 2; while (wide() && s > 46) s -= 1; if (s > full_ * .93) break; }
    const ph = Math.min(h - 10, H + 36), step = z.name * .5 + z.word * CAP, line = mid - (step - z.name * CAP) / 2 + step, y1 = base - s * CAP - 5;
    return { a, h, ...toneOf(a, isLead), rest: resting(a), plate: isLead ? { x: 0, y: (h - ph) / 2, w, h: ph, r: TH.shape.solo, fall: [Math.min(line + 7, y1 - 16), y1], glow: [xr - numberW(q, s, wd) * .5, base - s * CAP * .45, numberW(q, s, wd) * .72 + 40, s * 1.05] } : null, sign: { x: x0, y: top, d: z.sign }, name: [{ ...nm, x: tx, y: line - step }], line: lay(L, tx, line, z.word, lw),
      number: { q, xr, y: base, s, wd, hollow: quiet(a) }, sure: sure ? { t: sure, x: x0 + 2, y: base, s: z.word, role: 'sure', wd: 80 } : null, cut: isLead ? 0 : base - z.word * CAP - 12, undo: a.muted ? { x: x0, y: base - 40, w: uw, h: 40, s: 24, base: base - 20 + 24 * CAP / 2 } : null };
  }

  // one alert: the same window and the same seats, grown to a composition. Sign, name and direction in its upper third, where the light has fallen off; the number in the full light below
  function solo(a, w, h) {
    const k = Math.min(1, h / 346, w / 372), d = 108 * k, q = distance(a), m = movement(a), pad = 20 * k, tx = pad + d + 18 * k, room = w - tx - 14, big = 34 * k, mid = Math.max(20, 27 * k), none = !!q.words;
    const nm = nameOf(a), lines = width(nm, big, 'name', 88) > room ? twoLines(nm) : [nm], dir = direction(a);
    // no distance: the name takes the seat of the number, the direction stands beside its sign, and why there is no number is one plain sentence
    const words = none ? (width(dir, big, 'name', 88) > room ? twoLines(dir) : [dir]).map(t => ({ t, s: Math.max(22, 32 * k), role: 'name' })) : [...lines.map(t => ({ t, s: Math.max(22, big), role: 'name' })), { t: dir, s: mid, role: 'word' }];
    const why = a.rangeHidden ? 'No distance below 10 mph' : 'No distance', H = none ? pad + d + (26 + 48 * CAP + 20 + 24 * CAP + 24) * k : Math.min(h - 6 * k, 350 * k), Y = (h - H) / 2, y0 = Y + pad;
    const lead = (l, i) => !i ? 0 : l.role === 'name' ? l.s * .38 : l.s * .74;
    let y = y0 + (d - words.reduce((v, l, i) => v + l.s * CAP + lead(l, i), 0)) / 2; const name = words.map((l, i) => { y += lead(l, i) + l.s * CAP; return { ...fit(l.t, l.s, l.role, room), x: tx, y }; });
    const plate = { x: 0, y: Y, w, h: H, r: TH.shape.solo }, base = { a, h, w, solo: 1, ...C.act(a), rest: resting(a), plate, sign: { x: pad, y: y0, d }, name };
    if (dim(a)) Object.assign(base, toneOf(a, false), { plate: null });
    if (none) { const f = fit(nm, 48 * k, 'name', w - 2 * pad - 4), g2 = y0 + d + 26 * k + 48 * k * CAP, g3 = g2 + (20 + 24 * CAP) * k; plate.fall = [y0 + d - 10 * k, y0 + d + 18 * k]; plate.glow = [w / 2, g2 - 10, w * .6, 74 * k];
      return { ...base, name: [...name], line: [{ t: nm, x: pad + 2, y: g2, s: f.s, wd: f.wd, role: 'name' }], number: null, sure: { ...fit(why, Math.max(20, 24 * k), 'sure', w - 2 * pad), x: pad + 3, y: g3 } }; }
    // foot: movement or seconds on the left, certainty on the right
    const foot = Y + H - 20 * k, ms = Math.max(24, (m?.eta ? 44 : 31) * k), L = m ? pieces(a, 0, true).slice(1) : [], c = certainty(a, true);
    const sure = c && { ...fit(c, Math.max(20, 27 * k), 'sure', w - 2 * pad - 20 * k - lineW(L, ms, 92)), x: m ? w - pad - 2 : pad + 2, y: foot, a: m ? 'end' : 'start' };
    // the number takes the space between
    const y1 = y0 + d + 32 * k, y2 = foot - (m?.eta ? ms : 32 * k) * CAP - 15 * k; let s = Math.min(156 * k, (y2 - y1) / CAP), wd = TH.type.number.wd + 2;
    while (wd > TH.type.number.min && numberW(q, s, wd) > w - 2 * pad - 4) wd -= 2; while (s > 40 && numberW(q, s, wd) > w - 2 * pad - 4) s -= 2;
    const num = (y1 + y2) / 2 + s * CAP / 2, t1 = num - s * CAP - 5; plate.fall = [Math.min(y + 7, t1 - 18), t1]; plate.glow = [w / 2, num - s * CAP / 2, w * .66, s * .82];
    return { ...base, line: lay(L, pad + 2, foot, ms, 92), number: { q, xr: w - pad - 2, y: num, s, wd, hollow: quiet(a) }, sure: sure || null };
  }

  const el_id = (sc, id) => `${sc.id ?? 'live'}-${id}`;
  const LEASTROW = 50;                                                       // no row is lower; what does not fit is counted by direction
  const counts = list => [AHEAD, BESIDE, BEHIND, UNKNOWN].map(k => [k, list.filter(a => group(a) === k).length]).filter(v => v[1]);
  function rows(sc, g, st, lead) {
    const [x, y, w, h] = g.rows, G = TH.gap, by = new Map(sc.alerts.map(a => [a.id, a])), known = id => by.get(id) ?? st.last[id], all = st.order.map(known);
    const split = all.some(a => group(a) === UNKNOWN) && all.some(a => group(a) !== UNKNOWN), single = sc.alerts.length === 1 && st.order.length === 1, field = h - (single ? 0 : G.line) - (split ? G.unknown : 0); let ids = [...st.order], rest = [];
    if (field / ids.length < LEASTROW) {                                     // the leader stays, then what is live and near
      const first = [...sc.alerts].sort((a, b) => (b === lead) - (a === lead) || dim(a) - dim(b) || reach(a) - reach(b)), keep = new Set(first.slice(0, Math.floor((field - G.more) / LEASTROW)).map(a => a.id));
      rest = sc.alerts.filter(a => !keep.has(a.id)); ids = ids.filter(id => keep.has(id));
    }
    const n = ids.length, alone = n + rest.length === 1, z = TH.steps[g.by[clamp(n + (rest.length ? 2 : 0), 2, 6) - 2]], reserve = z.over ? z.over + 1.5 : 0;   // reserve: for the plate of a leader in the last row
    const room = field - (rest.length ? G.more : 0) - reserve, rh = alone ? field : Math.min(room / n, z.tall ? z.sign + z.gap + z.lead * CAP + 40 : z.lead * CAP + z.gap + z.word * CAP + G.air);
    const kind = ids.map(id => group(known(id))), car = kind.filter(k => k === AHEAD).length, un = split ? kind.indexOf(UNKNOWN) : -1;
    const left = g.keys.side ? x - (g.small ? 1 : 14) : 0, wide = C.W - left; let Y = y + (alone ? 0 : over0(room - n * rh) / 2), o = '', marks = '', glow = '', under = '', stair = '';   // few rows stay together, in the middle of their field
    const sx = alone ? 79 * Math.min(1, w / 372) : (z.x ?? 6) + z.sign / 2;                                   // axis of the signs: the road through the rows
    const put = (svg, H) => { marks += `<g transform="translate(${x} ${n1(Y)})">${svg}</g>`; Y += H; };
    const lane = (H, o) => { under += `<g transform="translate(${x} ${n1(Y)})">${F.lane({ c: C, h: H, sx, ...o })}</g>`; };   // the road between two rows
    const most = !alone && lead && !distance(lead).words ? Math.max(28, (z.tall ? tall : seats)(lead, z, w, rh, true).number.s * .88) : Infinity;   // the leader's number stays the largest, also when a long one had to shrink
    let open = true; const line = i => { if (alone) return; if (i === car && kind.some(k => k !== UNKNOWN)) { lane(G.line, { first: open, last: i === n || kind[i] === UNKNOWN }); open = false; } if (i === car && kind.some(k => k !== UNKNOWN)) put(F.carLine({ c: C, w, h: G.line, sx, dy: !z.over || !lead ? 0 : ids[i - 1] === lead.id ? 7 : ids[i] === lead.id ? -7 : 0 }), G.line); if (i === un) put(F.unknownLine({ c: C, w, h: G.unknown, sx }), G.unknown); };
    ids.forEach((id, i) => {
      line(i); const a = by.get(id), cut = z.tall && !alone && a && a !== lead ? tall(a, z, w, rh, false).cut : 0; if (kind[i] !== UNKNOWN && !alone) { lane(cut || rh, { first: open, cut: !!cut, dash: i > 0 && i !== car && i !== un && a !== lead && i !== n, end: i === kind.filter(k => k !== UNKNOWN).length - 1 && car <= i }); open = !!cut; }      // the road under the signs; who has no known side stands beside it
      if (a) {                                                               // an ended alert leaves its seat empty. A row is a target: tap mutes it, on a muted one it takes that back
        const s = alone ? solo(a, w, rh) : (z.tall ? tall : seats)(a, z, w, rh, a === lead, most), name = `${a.muted ? 'Undo mute' : 'Mute'} ${target(a, sc.alerts)[0]}`;
        if (s.plate) glow += F.spill({ c: C, a, ...s.plate, x: x + s.plate.x, y: Y + s.plate.y, fall: s.plate.fall?.map(v => v + Y) });
        o += `<g data-move="${esc(id)}" data-x="0" data-y="${n1(Y)}"><g transform="translate(${x} ${n1(Y)})" data-row="${esc(id)}" data-lead="${a === lead ? 1 : 0}" role="button" aria-label="${esc(name)}">`
          + `${rect(0, 0, w, rh, 0, 'transparent')}${F.row({ c: C, id: el_id(sc, id), at: [x, Y], w, ...s, lead: a === lead && !alone, dim: dim(a) })}</g></g>`;
      }
      if (!alone && !(z.tall && a && a === lead)) stair += F.step({ c: C, x: left, y: Y, w: wide, h: rh, band: band(known(id)) }); Y += rh;   // the seat of every row is a step of the dial
    });
    line(n); if (rest.length) o += F.more({ c: C, x: x + 8, y: Y + G.more / 2 + reserve + 8, n: rest.length, by: counts(rest) });
    if (g.keys.side && stair) stair = `<defs><linearGradient id="sf-${C.uid}" gradientUnits="userSpaceOnUse" x1="${left - 6}" x2="${left + 46}" y1="0" y2="0"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#fff"/></linearGradient><mask id="sm-${C.uid}" maskUnits="userSpaceOnUse" x="0" y="0" width="${C.W}" height="${C.H}">${rect(left - 6, 0, wide + 6, C.H, 0, `url(#sf-${C.uid})`)}</mask></defs><g mask="url(#sm-${C.uid})">${stair}</g>`;   // sideways the steps come out of the dial
    return stair + glow + under + o + marks;
  }

  /* ===== 7 head line and keys ===== */
  function head(sc, g) {
    const [x, y, w] = g.head, live = sc.alerts.filter(a => !a.muted), muted = (sc.hidden?.muted ?? 0) + sc.alerts.length - live.length;
    if (sc.deaf) return F.deaf({ c: C, x: x - 2, y: g.keys.side ? y - 20 : y - 18, w: w + 4, h: 46, ...sc.deaf });
    return F.head({ c: C, x, y, w, n: live.length, by: live.length > 1 ? counts(live) : [], muted, soundOff: !!sc.soundOff, lab: sc.edition === 'lab', link: sc.r8 });
  }
  // seats of the keys on their one plate: Mute first and widest, then Mute all, Stop, menu. pend: 0..1, how far the change of target has come
  function keys(sc, g, st) {
    const K = g.keys, side = !!K.side, small = g.small, lab = !!sc.extraKey, base = { c: C, side, small, rest: !sc.alerts.length };
    const a = sc.alerts.find(a => a.id === st.key) ?? st.last[st.key] ?? null, on = sc.alerts.includes(a) && !a.muted && !sc.soundOff, pend = st.keyAt == null ? 0 : clamp((st.now - st.keyAt + 1) / (HOLD.key + 1), 0, 1);
    const list = [[F.muteKey, { a, on, pend, lead: on && a.id === st.lead, muted: !!a?.muted, names: a ? target(a, sc.alerts) : ['no alert'] }], ...(lab ? [[F.saveKey, {}]] : []), [F.allKey, { off: !!sc.soundOff }], [F.stopKey, {}], [F.menuKey, {}]];
    // sideways Mute has two parts of the column, every other key one. Upright the first takes what the others leave
    const part = Math.max(57, K.h / (list.length + 1)), sizes = side ? list.slice(1).map(() => part) : lab ? [66, 58, 58, 56] : small ? [62, 60, 56] : [86, 78, 56]; sizes.unshift((side ? K.h : K.w) - sum(sizes, v => v));
    let at = side ? K.y : K.x; const cuts = [], svg = list.map(([f, m], i) => { const box = side ? { x: K.x, y: at, w: K.w, h: sizes[i] } : { x: at, y: K.y, w: sizes[i], h: K.h }; if (i > (on ? 1 : 0)) cuts.push(at); at += sizes[i]; return f({ ...base, ...m, ...box }); }).join('');
    return F.keyPlate({ c: C, ...K, side, cuts }) + svg;
  }

  /* ===== 8 draw ===== */
  /* What moves when something changes. Every word is there at full strength on the first frame, on a ground of at least 80 % light; only light and place settle, once, in 400 ms.
   *   0 to 160 ms    a bright arc runs from the boss out to where the alert is
   *   120 to 300     its slab lights from the middle to both ends
   *   160 to 400     the panel lights from its sign outward
   * A row or a sign that got another seat glides there in 280 ms. No loops. */
  function wake(el, old, st, g) {
    const was = el.shown ?? { ids: new Set(), lead: null }, ease = 'cubic-bezier(.2,.7,.2,1)', on = (q, f) => el.querySelectorAll(q).forEach(f), run = (e, frames, from, to, easing = ease) => e.animate(frames, { delay: from, duration: to - from, easing, fill: 'backwards' });
    const lit = st.lead && st.lead !== was.lead, fresh = id => !was.ids.has(id) || lit && id === st.lead;
    on('[data-move]', e => { const o = old[e.dataset.move]; if (!o) return; const dx = o[0] - e.dataset.x, dy = o[1] - e.dataset.y; if (Math.abs(dx) + Math.abs(dy) > .5) run(e, [{ transform: `translate(${dx}px,${dy}px)` }, { transform: 'none' }], 0, 280); });
    on('[data-beam]', e => { if (fresh(e.dataset.beam)) run(e, [{ opacity: 1, transform: 'scale(1)' }, { opacity: 1, transform: `scale(${e.dataset.k})`, offset: .8 }, { opacity: 0, transform: `scale(${e.dataset.k})` }], 0, 200, 'cubic-bezier(.3,.1,.5,1)'); });
    const fan = (b, q) => `polygon(${[[0, 0], ...[-1, -.66, -.33, 0, .33, .66, 1].map(k => [600, b + q * k])].map(([r, h]) => `${n1(g.cx + r * Math.sin(rad(h)))}px ${n1(g.cy - r * Math.cos(rad(h)))}px`).join(',')}) view-box`;
    on('[data-wake]', e => { const id = e.dataset.wake; if (!fresh(id)) return; if (id !== st.lead || e.dataset.b == null) return run(e, [{ opacity: 0 }, { opacity: 1 }], 100, 300); run(e, [{ clipPath: fan(+e.dataset.b, 2) }, { clipPath: fan(+e.dataset.b, 125) }], 120, 300, 'cubic-bezier(.35,.2,.4,1)'); });
    if (!lit) return;
    on('[data-under]', e => run(e, [{ opacity: 1 }, { opacity: 1, offset: .99 }, { opacity: 0 }], 0, 410, 'linear'));
    on('[data-open]', e => { const [x, y, r] = e.dataset.open.split(','); run(e, [{ clipPath: `circle(${r * .1}px at ${x}px ${y}px) view-box` }, { clipPath: `circle(${r}px at ${x}px ${y}px) view-box` }], 160, 400, 'cubic-bezier(.4,.1,.5,1)'); });
  }

  let uid = 0;
  function draw(el, sc, opt) {
    const { w: W, h: H, key = sc.id, now = 0, motion } = opt, g = { ...TH.geo[`${W}x${H}`], W, H }, p = polar(g), id = el.dataset.uid ??= 'h' + ++uid; const night = !!(opt.night ?? sc.night); C = { ...TH.tone[night ? 'night' : 'day'], uid: id, night, W, H };
    const st = step(sc, key, now), lead = sc.alerts.find(a => a.id === st.lead) ?? null, calm = !sc.alerts.length, side = !!g.keys.side, dead = !!sc.deaf || sc.listening === false;
    if (sc.deaf && side) g.rows = [g.rows[0], g.rows[1] + 24, g.rows[2], g.rows[3] - 24];
    const old = {}; if (motion) el.querySelectorAll('[data-move]').forEach(e => old[e.dataset.move] = [+e.dataset.x, +e.dataset.y]);
    const open = calm && !side && !sc.parked, y1 = open ? g.keys.y - 14 : g.view[3] - 2;   // open: nothing below the picture, the road runs on
    C.pic = ENAMEL.get({ g, p, night, dead: dead && !sc.parked, open, words: open ? [F.wordsAt(g) - 46, F.wordsAt(g) + 46] : null });
    const act = ['lead', 'hot'].map(k => ({ ink: C[k + 'Ink'] ?? C.leadInk, bg: C[k + 'Bg'], track: C[k + 'Track'], well: C[k + 'Well'], end: C[k + 'End'], face: C[k], deep: C[k + 'Deep'], mid: C[k + 'Mid'], deeper: C.deeper, glint: C[k + 'Glint'], ember: C[k + 'Ember'], pic: k === 'hot' ? 'hot' : 'lit' })); C.act = a => act[a?.fastClosing ? 1 : 0];
    const pic = picture(sc, g, p, st, lead, id);
    const body = sc.parked ? F.parked({ c: C, sc, g, p }) : F.hub({ c: C, g, mph: sc.mph ?? 0, dead }) + pic.signs + (calm ? F.calm({ c: C, sc, g }) : rows(sc, g, st, lead)) + keys(sc, g, st);
    const frame = el.closest('[data-frame],.live') ?? el; frame.style.setProperty('--kit-sb', C.night ? C.soft : C.ink); frame.style.setProperty('--kit-nav', C.night ? C.rim : C.soft);   // the system bars in the tone of the sign
    el.innerHTML = `<svg width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" style="display:block;background:${C.bg}" role="img" aria-label="${esc(sc.label ?? '')}">${F.ground({ c: C, g, p, id, dead, calm, parked: !!sc.parked, y1 })}${pic.svg}${head(sc, g)}${body}</svg>`;
    if (motion) wake(el, old, st, g);
    el.shown = { ids: new Set(sc.alerts.map(a => a.id)), lead: st.lead };
    return { lead: st.lead, target: st.key, order: [...st.order], marks: pic.marks, labels: pic.labels };
  }
  return {
    draw, step, forms: F, forget: k => { delete mem[k]; }, finger: (k, down) => { if (mem[k]) mem[k].finger = down; },
    ready: () => Promise.all(TH.loads.map(f => document.fonts.load(f))).then(() => memo.clear(), () => {}), settled: () => ENAMEL.settled(),
    tools: { text, width, fit, glyph, rect, n1, rad, clamp, esc, numberW, unitSize, unitRole, wave, doubt, blob, distance, direction, movement, certainty },
  };
})();
