/* ROAD, the engine: where everything stands and what it says. How it looks is in theme.js.
 *
 *   HUD.draw(el, scene, { w, h, key, now, slide })   fills el with the whole screen
 *       key    one memory for each screen (order, leader, seats). Two frames on a page need two keys.
 *       now    seconds; left out: the clock.      slide   rows that change their seat slide there in 200 ms (live screens only)
 *   HUD.track(scene, opt)     only remembers, draws nothing      HUD.reset(key)   forgets a screen
 *   HUD.press(key, now)       a finger is on the Mute key: its target is held. Returns the id.
 *   HUD.release(key, now)     the finger is off: returns { mute: id } or { undo: id } for the app to do
 *
 * Parts: 1 words   2 fixed places   3 memory   4 seats   5 measuring text   6 the road and its marks   7 links   8 rows   9 head line   10 keys   11 the screen
 *
 * THE SEATS. The list is the road in coarse steps. The dial is the car, the only one. From its rim a line of light runs to the right edge: the car line.
 * Three slots lie above it (ahead), two below it (beside, behind). The nearest alert ahead always sits right above the line.
 * Where rows ahead stand lower than the car (six of them, or one large one sideways), the line goes round them: down the channel and under the last one.
 *   one alert                 a composition of its own, on its side of the car
 *   two or more               one composition. Rows are one slot high; a slot and a half while no more than two are ahead and one is not.
 *   more than fit             the rows fill the list from the top, and the car line steps down or up to where ahead ends
 *   direction unknown         a seat of its own, centered on the car: neither ahead nor behind
 *   passed                    gives up its seat when a live one needs it, is counted in the head line ("+1 passed") and does not come back
 * A new alert makes rows lower at once. When one goes, its seat stays empty for 3.5 s, then everything moves once.
 */
window.HUD = (() => {
  const TH = THEME, TY = TH.type, SZ = TH.size, CAP = TH.font.cap, GAP = TH.gap, F = () => window.FORMS;
  const clamp = (v, a, b) => Math.min(b, Math.max(a, v)), sum = (a, f) => a.reduce((n, x) => n + f(x), 0);

  // ================= 1. From facts to words =================
  // Zones, from the top of the list to the bottom
  const ZONES = ['ahead', 'unknown', 'beside', 'behind'];
  const zone = a => a.rel.startsWith('ahead') ? 0 : a.rel === 'unknown' ? 1 : a.rel === 'beside' ? 2 : 3;
  const quiet = a => !!(a.muted || a.passed), silent = a => (a.silentS ?? 0) > 5, none = a => a.ft == null && a.minFt == null;
  const nf = n => Math.round(n).toLocaleString('en-US');
  const span = (a, b, to = '–') => b >= 5280 ? `${(a / 5280).toFixed(1)}${to}${(b / 5280).toFixed(1)} mi` : `${nf(a)}${to}${nf(b)} ft`;

  const nameOf = a => a.kind === 'r8' ? 'R8 detector' : a.name;
  // The doubt about the kind stands at the kind. The seat of the certainty speaks about the distance only.
  const rowName = a => nameOf(a) + (a.confidence === 'high' ? '' : '?');

  // The direction, in one or two lines
  function direction(a) {
    if (zone(a) === 1) return ['direction', 'unknown'];
    const known = a.bearing != null && a.sideKnown !== false, right = a.bearing > 0 ? ' right' : ' left';
    if (zone(a) === 2) return known ? ['beside' + right] : ['either side'];
    return [a.rel + (zone(a) === 3 && known && 180 - Math.abs(a.bearing) > 15 ? right : '')];
  }

  const SHORT = { 'Radar controller': 'Radar ctrl', 'Flock camera': 'Flock cam' }; // only where the name and what stands beside it do not fit on one line
  const shortDir = a => zone(a) === 1 ? 'unknown' : direction(a)[0];
  const stacked = a => zone(a) === 1 ? direction(a) : direction(a)[0].split(' '); // under the ring: one word on a line, so nothing has to be squeezed

  // The number: { pre, n, unit } or { n, word: true }
  function number(a) {
    if (a.kind === 'r8') return { n: a.name, unit: a.ghz ? a.ghz + ' GHz' : '', r8: true };
    if (none(a)) return { n: 'No distance', word: true };
    if (a.coarse) { const m = a.band.match(/^([\d–]+) (\w+)$/); return m ? { n: m[1], unit: m[2], band: true } : { n: a.band, word: true }; }
    const m = a.say.match(/^(~?)([\d.,]+) (\w+)$/);
    return { pre: m[1], n: m[3] === 'ft' ? nf(+m[2].replace(',', '')) : m[2], unit: m[3] };
  }

  // How long until he is there. Single seconds only when it is soon; far away the words stand still.
  function eta(s) {
    if (s < 20) return `in ${s} s`;
    if (s < 57.5) return `in ${5 * Math.round(s / 5)} s`;
    const half = Math.round(s / 30), min = Math.floor(half / 2);
    return `in ${min || ''}${half % 2 && min < 5 ? '½' : ''} min`;
  }

  // The trend: a sign and a word. The arrow runs to or from a bar that is the car, and moves as the mark does on the road: up = the car is above it.
  const trend = a => ({ ...trendOf(a), up: zone(a) === 3 });
  function trendOf(a) {
    if (a.muted) return { way: 'mute', t: 'muted ' + a.muted };
    if (a.passed) return { way: 'out', hollow: true, t: 'passed' };
    if (a.fastClosing) return { way: 'fast', fast: true, t: 'closing fast' };
    if (a.etaS != null) return { way: 'in', t: eta(a.etaS), short: eta(a.etaS).slice(3) }; // short: without 'in', for the lowest rows
    if (a.trend === 'steady') return { way: 'eq', t: a.circling ? 'circling' : 'steady' };
    return { closer: { way: 'in', t: 'closer' }, away: { way: 'out', hollow: true, t: 'away' } }[a.trend] ?? { t: '' };
  }

  // How sure the distance is: always said. long = where there is room for it.
  function certainty(a, long) {
    const err = a.errFt && / ft$/.test(a.say ?? '') ? `±${nf(a.errFt)} ft` : ''; // an error in feet is said only beside a distance in feet
    if (a.kind === 'r8') return 'no distance';
    if (none(a)) return 'heard now';
    if (a.coarse) return /\d/.test(a.band) ? 'rough band' : a.maxFt ? `under ${nf(a.maxFt)} ft` : `over ${nf(a.minFt)} ft`;
    if (!a.exact) return long ? `between ${span(a.minFt, a.maxFt, ' and ')}` : span(a.minFt, a.maxFt);
    const from = a.ageMin != null ? `${a.ageMin} min old` : a.memory ? 'from memory' : '';
    return from ? from + (long && err ? ', ' + err : '') : err || 'exact';
  }
  const heard = a => `heard ${a.silentS} s ago`;
  const height = a => a.altFt && !a.muted ? nf(a.altFt) + ' ft up' : null;

  // ================= 2. Fixed places =================
  /* Once for each size and edition. Nothing here depends on the alerts. mid = the room for the car line between two rows. */
  function gridOf(w, h, scene) {
    const m = GAP.margin, land = w > h, small = Math.min(w, h) < 380, lab = scene.edition === 'lab', g = { w, h, land, small }, R = TH.shape.key, q = 3, all4 = [R, R, R, R];
    // keys of one deck, side by side with straight seams; corners: only the ends of the deck are round
    const strip = (x, y, h, list) => Object.fromEntries(list.map(([id, kw], i) => { const a = i ? q : R, b = i < list.length - 1 ? q : R, k = { x, y, w: kw, h, corners: [a, b, b, a] }; x += kw + GAP.seam; return [id, k]; }));
    if (land) {
      const kw = small ? 122 : 146, bot = h - 15, x = m + kw + (small ? 6 : 8), top = 38;
      g.mid = small ? 13 : 16; g.pin = 60; g.low = small ? 48 : 52;
      g.road = small ? { labL: x, labR: x + 35, cx: x + 61, hn: 21, hf: 13, ra: 29, rim: 38, zero: 7 }
        : { labL: x, labR: x + 40, cx: x + 72, hn: 25, hf: 14, ra: 31, rim: 40, zero: 8 };
      Object.assign(g.road, { top: 41, bot, pad: 9 }); // the horizon lies at 34, under the clock
      g.list = { x: g.road.cx + (small ? 46 : 49), y: top, h: bot - top };
      g.head = { x: m, y: top, w: kw, h: lab ? 94 : 78 };
      // one column, all of one width: Stop at the bottom, the others stacked on it with equal gaps
      const stop = lab ? 58 : 60, row = lab ? 57 : small ? 58 : 62, ys = h - m - stop, yv = ys - GAP.key - 56, yr = (lab ? yv : ys) - GAP.key - row, mute = Math.min(118, yr - GAP.key - g.head.y - g.head.h), menu = small ? 56 : 60;
      g.deck = {
        mute: { x: m, y: yr - GAP.key - mute, w: kw, h: mute, corners: all4 }, ...strip(m, yr, row, [['all', kw - GAP.seam - menu], ['menu', menu]]),
        save: { x: m, y: yv, w: kw, h: 56, corners: all4 }, stop: { x: m, y: ys, w: kw, h: stop, corners: all4 },
        start: { x: m, y: h - m - 96, w: kw, h: 96, corners: [30, 30, 30, 30] },
      };
    } else {
      const kh = small ? 72 : 76, ky = h - 20 - kh, top = lab ? 100 : 80, bot = ky - 10, W = w - 2 * m;
      g.mid = small ? 14 : 16; g.pin = small ? 84 : 110; g.low = small ? 76 : 105;
      g.road = small ? { labL: m, labR: 44, cx: 71, hn: 22, hf: 11, ra: 31, rim: 40, zero: 9 } : { labL: m, labR: 47, cx: 76, hn: 25, hf: 11, ra: 37, rim: 47, zero: 12 };
      Object.assign(g.road, { top, bot, pad: 12 });
      g.list = { x: g.road.cx + (small ? 46 : 51), y: top, h: bot - top };
      g.head = { x: m, y: 37, w: W, h: lab ? 58 : 38 };
      const stop = small ? 72 : 76, menu = 56, all = small ? 58 : 72, last = small ? 9 : GAP.keyStop, start = small ? 72 : 78;
      g.deck = {
        ...strip(m, ky, kh, [['mute', W - stop - last - menu - all - 2 * GAP.seam], ['all', all], ['menu', menu]]), stop: { x: w - m - stop, y: ky, w: stop, h: kh, corners: all4 },
        start: { x: m, y: h - 20 - start, w: W, h: start, corners: [32, 32, 32, 32] }, save: { x: w - m - 120, y: 38, w: 120, h: 56, corners: [22, 22, 22, 22] },
      };
    }
    g.list.w = w - m - g.list.x;
    // three slots above the car, two below; on a small phone three rows of 98 above it, so that three alerts ahead stand ahead of it
    g.car = small && !land ? g.list.y + 3 * 98 + 2 * GAP.row + g.mid / 2 : g.list.y + 3 * (g.list.h - g.mid - 3 * GAP.row) / 5 + 2 * GAP.row + g.mid / 2;
    if (scene.deaf) { // the plate takes room from the farthest end of the list; the car stays where it is
      const y = land ? 34 : lab ? 98 : 36, ph = land ? 40 : 54, end = land || lab ? y + ph + 6 : y + ph + 38;
      g.deaf = { x: land ? g.list.x : 0, y, w: land ? w - g.list.x : w, h: ph };
      if (!land && !lab) g.head = { ...g.head, y: y + ph + 4, h: 32 };
      g.cut = end; g.list.h -= end - g.list.y; g.list.y = end;
    }
    return g;
  }

  // ================= 3. Memory: calm order, calm leader, calm seats =================
  const MEM = {}, HOLD = 2, SEAT = 3.5, GUARD = .7, UNDO = 4; // seconds
  // One distance for each alert, only to sort them. A band counts with its middle.
  const place = a => none(a) ? 0 : a.coarse ? Math.sqrt(Math.max(25, a.minFt) * (a.maxFt ?? a.minFt * 6)) : a.ft;

  // The step of its distance. At a limit it stays what it was until the distance is 6 % past it, so size and tone of a row never flicker.
  function stepOf(a, was) {
    const d = place(a), LIM = [1000, 5280], now = none(a) ? 0 : d < LIM[0] ? 0 : d <= LIM[1] ? 1 : 2; if (was == null || now === was || Math.abs(now - was) > 1) return now;
    const lim = LIM[Math.min(now, was)]; return d > lim * 1.06 || d < lim * .94 ? now : was;
  }

  function track(scene, opt) {
    const now = opt.now ?? performance.now() / 1000, key = opt.key ?? scene.id, A = scene.alerts, here = Object.fromEntries(A.map(a => [a.id, a]));
    let m = MEM[key];
    if (!m || now < m.now || now - m.now > 5) m = MEM[key] = {
      order: [], at: {}, gone: {}, // who sits where, from the top, empty seats included; last known zone and distance; since when a seat is empty
      seen: {}, n: 0, turn: {}, off: new Set(), // who came first; since when two stand the wrong way round; passed ones without a seat
      lead: null, leadAt: -99, was: null, near: null, nearAt: -99, // the leader, since when, the one before; the nearest
      step: {}, // how far each one is, in three steps: under 1,000 ft, up to a mile, farther
      h: null, growAt: null, latch: null, done: null, // height of the rows; since when they could be higher; Mute: held target, last one muted
    };
    m.now = now;
    for (const a of A) { m.at[a.id] = { z: zone(a), d: place(a) }; m.seen[a.id] ??= m.n++; delete m.gone[a.id]; m.step[a.id] = stepOf(a, m.step[a.id]); }
    for (const id of m.order) if (!here[id]) m.gone[id] ??= now;

    // Empty seats wait. A new alert takes one on its own side; if there is none, the rows have to move anyway and all empty seats go.
    const side = z => Math.min(z, 2), fresh = A.filter(a => !m.order.includes(a.id));
    let empty = A.length ? m.order.filter(id => !here[id] && now - m.gone[id] < SEAT) : [];
    for (const a of fresh) { const i = empty.findIndex(id => side(m.at[id].z) === side(zone(a))); if (i >= 0) empty.splice(i, 1); else empty = []; }
    const order = m.order.filter(id => here[id] || empty.includes(id));

    // The true order: zone first, then far to near ahead, near to far behind.
    const cmp = (p, q) => { const a = m.at[p], b = m.at[q]; return a.z - b.z || (a.z === 0 ? b.d - a.d : a.d - b.d) || m.seen[p] - m.seen[q]; };
    for (const a of fresh) { const i = order.findIndex(id => cmp(a.id, id) < 0); order.splice(i < 0 ? order.length : i, 0, a.id); }
    // Two neighbors change seats only when one has really been past the other for HOLD seconds, or when the car lies between them.
    const pair = (p, q) => p + '>' + q, turn = {};
    order.forEach((p, i) => order.slice(i + 1).forEach(q => { if (cmp(p, q) > 0) turn[pair(p, q)] = m.turn[pair(p, q)] ?? now; }));
    for (let i = 0; i + 1 < order.length; i++) {
      const [p, q] = [order[i], order[i + 1]];
      if (cmp(p, q) > 0 && (m.at[p].z !== m.at[q].z || now - (turn[pair(p, q)] ?? now) >= HOLD)) { order[i] = q; order[i + 1] = p; i = Math.max(-1, i - 2); }
    }
    m.order = order; m.turn = turn;
    for (const id of Object.keys(m.at)) if (!order.includes(id)) for (const list of [m.at, m.gone, m.seen, m.step]) delete list[id];

    // The leader stays for HOLD seconds, unless it is gone, muted, passed or silent, or the new one closes fast.
    const live = A.filter(a => !quiet(a)), want = scene.leader ?? live[0]?.id ?? A[0]?.id ?? null, cur = here[m.lead];
    if (want !== m.lead && (!cur || quiet(cur) || silent(cur) || here[want]?.fastClosing || now - m.leadAt >= HOLD)) {
      m.was = m.lead; m.lead = want; m.leadAt = now;
    }
    // The nearest live one, held in the same way
    const near = live.filter(a => !silent(a) && !none(a)).sort((a, b) => place(a) - place(b))[0]?.id ?? null, had = live.find(a => a.id === m.near);
    if (near !== m.near && (!had || silent(had) || now - m.nearAt >= HOLD)) { m.near = near; m.nearAt = now; }

    if (m.done && (now >= m.done.until || !here[m.done.id]?.muted)) m.done = null; // too late, gone, or taken back in its row
    m.seats = seats(gridOf(opt.w, opt.h, scene), m, here, now);
    return m;
  }

  /* The Mute key. The leader may change just when the thumb is on its way, so the key holds what the driver saw. */
  function press(key, now = performance.now() / 1000) {
    const m = MEM[key]; if (!m) return null;
    if (m.done) m.latch = { undo: m.done.id };
    else { const saw = now - m.leadAt < GUARD && m.was && m.at[m.was] ? m.was : m.lead; m.latch = saw && { mute: saw }; }
    return m.latch;
  }
  // For UNDO seconds the key then says what it muted and takes it back. The second tap of a double tap does nothing.
  function release(key, now = performance.now() / 1000) {
    const m = MEM[key], l = m?.latch; if (!l) return null;
    m.latch = null;
    if (l.undo) { if (now - (m.done?.at ?? 0) < .5) return null; m.done = null; } else m.done = { id: l.mute, at: now, until: now + UNDO };
    return l;
  }

  // ================= 4. Seats =================
  /* How high the rows can be. zs = the zones of all rows, more = room kept for "+2 more". pinned = the car line stands level with the car on the road. */
  function plan(g, zs, more = 0) {
    const L = g.list, gap = GAP.row, n = zs.length, na = zs.filter(z => z === 0).length, nu = zs.filter(z => z === 1).length, nb = n - na - nu, half = g.mid / 2;
    const above = g.car - L.y, below = L.y + L.h - g.car,
      fit = (room, k) => nu ? (room - gap * (k + (nu - 1) / 2)) / (k + nu / 2) : k ? (room - half - gap * (k - 1)) / k : Infinity;
    const slot = (above - half - 2 * gap) / 3, tall = Math.min(g.land ? 999 : g.small ? 124 : 162, (above - half - gap) / 2), round = Math.min(tall, fit(above, na), fit(below, nb));
    if (!more && round >= g.pin) return { h: round, pinned: true, na, nu, nb };
    const line = na && nb && !nu ? g.mid + 6 - gap : 0, end = more ? 0 : na === n ? 12 : 0, start = !more && nb === n ? 14 : 0; // where all rows are on one side, the line goes under the last or over the first
    return { h: Math.min(slot >= g.pin ? slot : tall, (L.h - more - line - end - start - gap * (n - 1)) / n), pinned: false, line, end, start, na, nu, nb };
  }
  /* Which alerts get a row, and where: { rows: [{ id, x, y, w, h }], hero, pinned, line: { y, word } | null, more: [ids], passed: [ids] }.
     more = no room for them, passed = they gave up their seat. Empty seats keep their place but give no row. */
  function seats(g, m, here, now) {
    const L = g.list, gap = GAP.row, half = g.mid / 2, box = (id, y, h) => ({ id, x: L.x, y, w: L.w, h }), z = id => m.at[id].z;
    let ids = m.order, more = [];
    // What is passed does not push live ones out of their place by the car: the first seen goes first.
    for (const id of m.off) if (here[id] ? !here[id].passed : !m.order.includes(id)) m.off.delete(id);
    ids = ids.filter(id => !m.off.has(id));
    const old = ids.filter(id => here[id]?.passed).sort((p, q) => m.seen[p] - m.seen[q]), without = k => ids.filter(id => !old.slice(0, k).includes(id)),
      pinned = k => plan(g, without(k).map(z)).pinned;
    let k = 0; while (k < old.length && !pinned(k)) k++;
    if (k && pinned(k)) { old.slice(0, k).forEach(id => m.off.add(id)); ids = without(k); }
    const passed = [...m.off].filter(id => here[id]);
    const fits = (n, rest) => (L.h - g.mid - (rest ? 26 : 0)) / n - gap >= g.low;
    if (!fits(ids.length, 0)) ids = ids.filter(id => here[id]);
    if (!fits(ids.length, 0)) { // the leader first, then the live ones in the order the app gives them
      let n = ids.length; while (n > 1 && !fits(n, 1)) n--;
      const all = Object.values(here), keep = new Set([m.lead, ...all.filter(a => !quiet(a)).map(a => a.id), ...all.map(a => a.id)].slice(0, n + 1)),
        pick = [...keep].slice(0, n);
      more = ids.filter(id => !pick.includes(id)); ids = ids.filter(id => pick.includes(id));
    }
    if (!ids.length) return { rows: [], pinned: true, line: { y: g.car }, more, passed };
    if (ids.length === 1) {
      m.h = null;
      const up = g.car - half - L.y, down = L.y + L.h - g.car - half, id = ids[0], k = z(id);
      if (g.land && k !== 1) { // sideways one alert takes the height of the screen, and the car line goes round it
        const h = Math.min(g.small ? 256 : 296, L.h - g.mid - 14), y = k ? L.y + L.h - h : L.y;
        return { rows: [box(id, y, h)], hero: true, pinned: true, line: { y: k ? Math.min(g.car, y - half) : Math.max(g.car, y + h + half) }, more, passed };
      }
      const h = Math.min(g.land ? 280 : 314, [up, 2 * Math.min(up, down), down, down][k]);
      return { rows: [box(id, [g.car - half - h, g.car - h / 2, g.car + half, g.car + half][k], h)], hero: true, pinned: true, line: k === 1 ? null : { y: g.car }, more, passed };
    }
    // Lower at once, higher only when the room has been there for SEAT seconds
    const p = plan(g, ids.map(z), more.length ? 26 : 0), need = plan(g, ids.filter(id => here[id]).map(z), more.length ? 26 : 0).h;
    if (m.h == null || need <= m.h || now - (m.growAt ?? now) >= SEAT) { m.h = need; m.growAt = null; } else m.growAt ??= now;
    const h = Math.min(m.h, p.h), st = h + gap, block = p.nu * st - gap;
    let y0 = L.y, y1, y2, line = null; // the first row ahead, the first of unknown direction, the first beside or behind
    if (p.pinned) {
      const top = p.nu ? g.car - block / 2 - gap : g.car - half;
      y0 = top - p.na * st + gap; y1 = top + gap; y2 = p.nu ? y1 + p.nu * st : g.car + half;
      if (!p.nu) line = { y: g.car };
    } else {
      y0 += p.start; y1 = y0 + p.na * st; y2 = y1 + p.nu * st + p.line;
      if (p.line) line = { y: y2 - (p.line + gap) / 2, word: ZONES[z(ids[p.na])], under: true }; else if (p.end) line = { y: y1 - gap + 7 }; else if (p.start) line = { y: y0 - 7 };
    }
    const rows = ids.map((id, i) => box(id, i < p.na ? y0 + i * st : i < p.na + p.nu ? y1 + (i - p.na) * st : y2 + (i - p.na - p.nu) * st, h));
    return { rows: rows.filter(r => here[r.id]), pinned: p.pinned, line, more, passed };
  }

  // ================= 5. Measuring text =================
  const spacing = (role, wd) => TH.spacing(role, wd);
  let probe; const cache = new Map();
  function width(s, z, role, wd = TY[role].wd) {
    const k = `${s}|${z}|${role}|${wd}`; if (cache.has(k)) return cache.get(k);
    const track = spacing(role, wd) * z;
    if (!probe) {
      const css = 'position:absolute;visibility:hidden;width:9px;height:9px;overflow:hidden';
      document.body.insertAdjacentHTML('beforeend', `<svg style="${css}" data-kit><text xml:space="preserve" class="road-t"></text></svg>`);
      probe = document.body.lastElementChild.firstElementChild;
    }
    Object.assign(probe.style, { fontFamily: TY[role].ff ?? TH.font.family, fontSize: z + 'px', fontWeight: TY[role].wt, fontStretch: wd + '%', letterSpacing: track + 'px' });
    probe.textContent = s;
    const v = probe.getComputedTextLength() - track; cache.set(k, v); return v;
  }
  // Fits a text into max: first a narrower cut, then smaller, never under low. Returns { z, wd, w, ok }.
  function fit(s, z, role, max, low = 19) {
    const t = TY[role];
    for (let q = z; q >= low; q -= .5) for (let wd = t.wd; wd >= t.min; wd -= 2) { const w = width(s, q, role, wd); if (w <= max) return { z: q, wd, w, ok: true }; }
    return { z: low, wd: t.min, w: width(s, low, role, t.min), ok: false };
  }
  // Several texts on one line, [[role, text], ...]: narrower together, then smaller. sign = the room of a sign, as a share of the size. Returns { f: [{ z, wd, w }, ...], ok }.
  function share(list, z, max, sign = 0, gap = 8) {
    for (let q = z; ; q -= .5) for (const k of [0, .25, .5, .75, 1]) {
      const f = list.map(([role, s]) => { const t = TY[role], wd = t.wd - (t.wd - t.min) * k; return { z: q, wd, w: width(s, q, role, wd) }; }),
        ok = q * sign + sum(f, x => x.w) + gap * (list.length - 1) <= max;
      if (ok || (q <= 19 && k === 1)) return { f, ok };
    }
  }
  const put = (role, s, x, y, f, a = 'start', more) => ({ role, s, x, y, z: f.z, wd: f.wd, a, ...more });
  const mid = (y, z) => y + z * CAP / 2; // the base line of a text whose middle is at y

  // The number with its unit, as large as wanted and possible. Returns { z, w, items(x, base) }.
  function numberFit(a, z, max, { unit = true, hollow = false } = {}) {
    const n = number(a), role = n.unit === 'mi' ? 'mile' : 'unit', [share, least] = SZ.unit[n.unit] ?? SZ.unit.ft, u = unit && n.unit;
    const uz = q => Math.max(least, Math.round(q * (n.r8 ? 0 : share))), gap = q => q * .045 + 3, uwd = wd => Math.min(TY[role].wd, wd + 24);
    // Figures at full size. The signs between them, 'about' and 'to', are smaller and stand at half height: [text, role, share of the size, lift, narrowest cut, room after it]
    const parts = [...(n.pre ? [[n.pre, 'tilde', .8, .07, 0, -.01]] : []), ...n.n.split(/(–)/).filter(Boolean).map(s => s === '–' ? [s, 'dash', .72, .072, 80, .034] : [s, 'num', 1, 0, 0, 0])];
    const cut = (r, least, wd) => Math.min(TY[r].wd, Math.max(wd, least)), pz = (p, q) => p[2] === 1 ? q : Math.max(19, q * p[2]), partW = (p, q, wd) => width(p[0], pz(p, q), p[1], cut(p[1], p[4], wd)) + q * p[5];
    const w = (q, wd) => sum(parts, p => partW(p, q, wd)) + (u ? gap(q) + width(u, uz(q), role, uwd(wd)) : 0);
    const small = n.n.includes('–') ? 84 : n.word ? 90 : TY.num.min; let q = z, wd = small;
    search: for (; q >= 28; q--) for (wd = TY.num.wd; wd >= small; wd -= 2) if (w(q, wd) <= max) break search;
    q = Math.max(q, 28); wd = Math.max(wd, small);
    return { z: q, w: w(q, wd), ok: w(q, wd) <= max && q >= Math.min(z, 34), items: (x, base) => {
      const out = []; let at = x;
      for (const p of parts) { out.push(put(p[1], p[0], at, base - q * p[3], { z: pz(p, q), wd: cut(p[1], p[4], wd) }, 'start', { hollow })); at += partW(p, q, wd); }
      if (u) out.push(put(role, u, at + gap(q), base, { z: uz(q), wd: uwd(wd) }));
      return out;
    } };
  }

  // ================= 6. The road and its marks =================
  const AHEAD = [[31680, '6 mi'], [10560, '2 mi'], [2640, '½ mi'], [1000, '1,000'], [300, '300'], [100, '100 ft']],
    BEHIND = [[100, '100 ft'], [300, '300'], [1000, '1,000'], [2640, '½ mi']];
  const TICKS = [21120, 5280, 500, 200], TICKS_BEHIND = [200, 500], REACH = 10;
  /* One fixed logarithmic scale for everybody, alike in front and behind. It only depends on the size of the screen. The last 100 ft before the car are even steps. */
  function roadOf(g, mph) {
    const r = g.road, car = g.car, near = car - r.rim - 3, far = car + r.rim + 3, z = r.zero, top = Math.max(g.cut ?? 0, r.top);
    const k = Math.min((near - z - r.pad - r.top) / Math.log10(316.8), (r.bot - r.pad - far - z) / Math.log10(26.4)),
      len = ft => ft <= 100 ? z * ft / 100 : z + k * Math.log10(ft / 100);
    const up = ft => clamp(near - len(ft), top + 6, near - 4), down = ft => clamp(far + len(ft), far + 4, r.bot - 6), seen = y => y > top + 9;
    const horizon = r.top - (g.land ? 7 : 9), hw = y => y < car ? Math.max(1, r.hn * clamp((y - horizon) / (near - horizon), 0, 1) ** .72) : r.hn + 2 * clamp((y - far) / (r.bot - far), 0, 1); // a road in perspective: it runs into the horizon
    const reachFt = Math.min(31680, (mph ?? 0) * 1.46667 * REACH), reach = near - len(reachFt); // how far the headlights lie on the land: where the car is in REACH seconds
    const label = (y, s) => ({ y, label: put('scale', s, r.labR, mid(y, SZ.scale), fit(s, SZ.scale, 'scale', r.labR - r.labL), 'end') });
    const lines = [...AHEAD.map(([ft, s]) => [near - len(ft), s]).filter(([y]) => seen(y)), ...BEHIND.map(([ft, s]) => [far + len(ft), s])].map(([y, s]) => label(y, s));
    const ticks = [...TICKS.map(ft => near - len(ft)).filter(seen), ...TICKS_BEHIND.map(ft => far + len(ft))];
    return { ...r, top, car, near, far, len, up, down, hw, lines, ticks, reach, reachFt, horizon };
  }
  // The bearing from straight ahead, or from straight behind. Right is positive.
  const offAxis = a => a.bearing == null ? null : zone(a) === 3 ? (a.bearing > 0 ? 180 - a.bearing : -180 - a.bearing) : a.bearing;
  // Where a bearing lies across the road: the middle up to 5 degrees, off the road at 45. Small angles move it more, or nobody would see them.
  const lane = b => Math.sign(b) * Math.sqrt(clamp((Math.abs(b) - 5) / 40, 0, 1));

  /* Where every alert lies on the road: one mark for one alert, in the order of the rows. ax, ay = where its link starts. */
  function marksOf(C, list, m) {
    const R = C.road, bySeen = (p, q) => m.seen[p.id] - m.seen[q.id];
    const out = list.map(a => {
      const z = zone(a), half = z === 0 ? 'ahead' : z === 1 ? 'both' : 'behind', y = half === 'behind' ? R.down : R.up, b = offAxis(a),
        k = { id: a.id, a, half, lead: a.id === m.lead && !quiet(a), quiet: quiet(a), faint: silent(a) };
      if (z === 2) return { ...k, form: 'beside', sides: b != null && a.sideKnown !== false ? [Math.sign(b) || 1] : [-1, 1] };
      if (none(a)) return { ...k, form: 'edge' };
      if (z === 1) {
        const lo = a.minFt ?? a.ft, hi = a.maxFt ?? a.ft;
        const parts = [{ half: 'ahead', y0: R.up(hi), y1: R.up(lo), yg: a.ft && R.up(a.ft) }, { half: 'behind', y0: R.down(lo), y1: R.down(hi), yg: a.ft && R.down(a.ft) }];
        return { ...k, form: 'around', parts };
      }
      if (a.exact) {
        const [w, h] = TH.shape[k.lead ? 'barLead' : 'bar'], hw = R.hw(y(a.ft));
        return { ...k, form: 'bar', y: y(a.ft), w, h, x: Math.max(R.labR + w / 2 + 3, R.cx + lane(b ?? 0) * (hw + w / 2 + 1)) };
      }
      // an estimate lies across the whole road when its side is not known, else over the part its doubt covers
      const e = [y(a.minFt), a.maxFt ? y(a.maxFt) : half === 'ahead' ? R.top + 22 : R.bot - 22],
        known = b ?? (/right/.test(a.rel) ? 45 : /left/.test(a.rel) ? -45 : null), u = known == null ? .82 : clamp((a.bearingUnc ?? 37) / 60, .4, .82),
        c = known == null ? 0 : lane(known) * (.82 - u);
      return { ...k, form: 'slab', y0: Math.min(...e), y1: Math.max(...e), yg: a.coarse || !a.ft ? null : y(a.ft), open: !a.maxFt, f0: c - u, f1: c + u };
    });
    const only = f => out.filter(q => q.form === f);

    // Slabs that share a stretch of road, or nearly touch, stand one inside the other, the first seen outside. So every end stays in sight.
    const slabs = only('slab').sort(bySeen);
    slabs.forEach((s, i) => {
      const used = slabs.slice(0, i).filter(q => q.half === s.half && q.y0 < s.y1 + 20 && q.y1 > s.y0 - 20).map(q => q.depth); s.depth = 0;
      while (used.includes(s.depth)) s.depth++;
      const c = (s.f0 + s.f1) / 2, k = [1, .6, .3][Math.min(2, s.depth)]; s.f0 = c + (s.f0 - c) * k; s.f1 = c + (s.f1 - c) * k;
    });
    only('edge').sort(bySeen).forEach((e, i, all) => { e.n = all.slice(0, i).filter(q => q.half === e.half || q.half === 'both').length; });
    // The hollow piece of unknown direction and a slab on the same stretch share the lane: the hollow one takes the left half, on both sides of the car, the slab the right half.
    for (const q of only('around')) {
      const meet = q.parts.flatMap(p => slabs.filter(s => s.half === p.half && s.y0 < p.y1 && s.y1 > p.y0)); for (const p of q.parts) Object.assign(p, meet.length ? { f0: -.84, f1: -.10 } : { f0: -.72, f1: .72 });
      for (const s of new Set(meet)) { const w = Math.min(.92, s.f1 - s.f0) / .92; s.f0 = .92 - .86 * w; s.f1 = .92; }
    }

    // Bars and best guesses that would touch step apart, half each, never more than the gap needs.
    for (const [half, lo, hi] of [['ahead', R.top + 6, R.near - 6], ['behind', R.far + 6, R.bot - 6]]) {
      const s = out.filter(q => q.half === half && (q.form === 'bar' || q.form === 'slab')).map(q => ({ q, y: q.form === 'bar' ? q.y : q.yg ?? (q.y0 + q.y1) / 2 })).sort((p, q) => p.y - q.y),
        gap = 10.5;
      for (let k = 0; k < 30; k++) for (let i = 0; i + 1 < s.length; i++) {
        const d = gap - (s[i + 1].y - s[i].y); if (d > .05) { s[i].y -= d / 2; s[i + 1].y += d / 2; }
      }
      s.forEach((e, i) => { e.y = Math.max(e.y, lo + i * gap); }); s.forEach((e, i) => { e.y = Math.min(e.y, hi - (s.length - 1 - i) * gap); });
      for (const { q, y } of s) {
        q.ay = y;
        if (q.form === 'bar') {
          q.y = y; q.ax = q.x + q.w / 2 + 1;
        } else { if (q.yg != null) q.yg = y; q.ax = R.cx + q.f1 * R.hw(y) + (q.yg == null || q.faint ? 1 : TH.shape.guessOut); }
      }
    }
    // Round the car: what is beside, and what may be anywhere, grows out of the dial itself.
    const bs = only('beside'), H = R.rim * 1.25, bh = H / Math.max(1, bs.length), x = R.rim - 5;
    bs.forEach((b, i) => {
      const q = bs.length > 1 ? 1.5 : bh * .1, y0 = R.car - H / 2 + i * bh + q, y1 = y0 + bh - 2 * q;
      Object.assign(b, { x, y0, y1, ax: R.cx + x, ay: (y0 + y1) / 2 });
    });
    const ar = out.filter(q => q.half === 'both');
    ar.forEach((q, i) => { q.x = x; q.y0 = R.near; q.y1 = R.far; q.ax = R.cx + x; q.ay = R.car + (i - (ar.length - 1) / 2) * 14; });
    return out;
  }

  // Closing fast: the stretch between the mark and the car, after the last slab that lies on it
  function closingOf(R, q, marks) {
    const up = q.half === 'behind', ends = marks.filter(p => p.form === 'slab' && p.half === q.half).map(p => up ? p.y0 : p.y1);
    return up ? { from: Math.min(q.y ?? q.y0, ...ends), to: R.far, up } : { from: Math.max(q.y ?? q.y1, ...ends), to: R.near, up };
  }

  // ================= 7. Links =================
  /* Heights at which the rows take hold of marks that are long: a lit curb, a slab. The rows stand in the order of the road, so nothing has to cross. */
  function holdsOf(C, marks, rows) {
    const R = C.road, L = marks.map((m, i) => ({ m, r: rows[i] }));
    L.forEach(({ m, r }, i) => {
      if (m.form !== 'edge' || m.half === 'both') return;
      const [a, b] = m.half === 'ahead' ? [R.top + 8, R.near - 6] : [R.far + 6, R.bot - 8], same = q => q.m.half === m.half;
      const lo = Math.max(a, ...L.slice(0, i).filter(q => same(q) && q.m.ay != null).map(q => q.m.ay + 10)),
        hi = Math.max(lo, Math.min(b, ...L.slice(i + 1).filter(q => same(q) && q.m.form !== 'edge').map(q => q.m.ay - 10)));
      m.ay = clamp(r.y + r.h / 2, lo, hi); m.ax = R.cx + R.hw(m.ay) - m.n * 7 + 2;
    });
    // While two rows wait to change seats, a slab is held a little higher or lower, so that none has to cross.
    L.forEach(({ m }, i) => {
      const p = L[i - 1]?.m, n = L[i + 1]?.m; if (m.form !== 'slab') return;
      const y = p?.half === m.half && m.ay < p.ay + 10 ? p.ay + 10 : n?.half === m.half && n.form === 'bar' && m.ay > n.ay - 10 ? n.ay - 10 : m.ay;
      if (y !== m.ay) { m.ay = clamp(y, m.y0 + 3, m.y1 - 3); m.ax = R.cx + m.f1 * R.hw(m.ay) + 1; }
    });
  }
  /* Crowded: a sheet that had to grow out of its mark over half the screen would be a strip among strips. So the rows stand alone, and a thread of light
     leads to each; the leader's is a ribbon of one width. Every one has a lane of its own: of those that go down the lower ones turn off first,
     of those that go up the upper ones. Lanes near the road run on behind the dial. */
  function threadsOf(C, marks, rows, line) {
    const xs = C.g.list.x + (C.g.small ? 4 : 6), S = TH.shape, out = marks.map((m, i) => {
      const r = rows[i], lead = m.lead && !m.faint, [a, b] = lead && r.hot?.y1 ? [r.hot.y0 + 9, r.hot.y1 - 9] : [r.y + 20, r.y + r.h - 20]; let y1 = clamp(m.ay, a, b); const dy = y1 - m.ay;
      if (dy && Math.abs(dy) < 17) y1 = clamp(m.ay + 17 * Math.sign(dy), r.y + 12, r.y + r.h - 12); // a smaller step would look like a mistake
      return { id: m.id, x0: m.ax, y0: m.ay, x1: xs + (lead ? 3 : 0), y1, lead, quiet: m.quiet, dash: m.faint, w: lead ? S.ribbon : S.thread };
    });
    const go = l => Math.sign(l.y1 - l.y0), run = (list) => { let x = xs - 2; for (const l of list) { x -= l.w / 2 + 3; l.cx = Math.max(x, C.road.cx + 14); x -= l.w / 2 + 1; } };
    // the car line has a lane as well: between the last row ahead and the first behind
    const all = [...out], first = rows.findIndex(r => r.front === false || r.beside), car = line && { line: true, y0: C.road.car, y1: line.y, w: 1.5 }; if (car) all.splice(first < 0 ? all.length : first, 0, car);
    run(all.filter(l => go(l) > 0)); run(all.filter(l => go(l) < 0).reverse());
    return { xs, list: out, lane: car?.cx };
  }

  /* The nose of a sheet: the piece of the road it grows from. A slab gives its whole height, a bar its own, always between those of its neighbors,
     so the shut lines between the panels can never cross. x = where it starts, y0, y1 = its height there. */
  function nosesOf(C, marks) {
    const R = C.road, N = marks.map(m => {
      const e = m.form === 'slab' ? [m.y0, m.y1] : m.form === 'bar' ? [m.y - m.h / 2, m.y + m.h / 2] : m.form === 'beside' ? [m.y0 + 7, m.y1 - 7] : m.form === 'around' ? [m.ay - 17, m.ay + 17] : [m.ay - 12, m.ay + 12];
      return { form: m.form, y0: e[0], y1: e[1], ay: m.ay, yg: m.yg ?? m.ay, x: m.form === 'slab' ? null : m.form === 'bar' ? m.x + m.w / 2 - 2 : m.form === 'edge' ? m.ax - 1 : m.ax + 1, f1: m.f1 };
    });
    N.forEach((n, i) => {
      if (n.form === 'bar') return;
      const gap = 3.5, cut = (a, b) => b.form === 'bar' ? null : (a.ay + b.ay) / 2;
      let lo = n.y0, hi = n.y1;
      N.slice(0, i).forEach(p => { lo = Math.max(lo, (cut(n, p) ?? p.y1) + (p.form === 'bar' ? gap : gap / 2)); });
      N.slice(i + 1).forEach(p => { hi = Math.min(hi, (cut(n, p) ?? p.y0) - (p.form === 'bar' ? gap : gap / 2)); });
      if (hi - lo < 7) { const c = Math.min(Math.max(n.ay, n.y0 + 3.5), n.y1 - 3.5); lo = c - 3.5; hi = c + 3.5; }
      n.y0 = lo; n.y1 = hi;
    });
    return N;
  }

  // ================= 8. Rows =================
  /* The seats of a row: ring with the direction, name with one small seat at its end (strength, 'nearest', or how high an aircraft flies), number, trend, and the
     certainty at the right end of the last line.
     Upright: rowHero (one alert), rowSide (all others), rowLow (small phone, five alerts). Sideways: rowPanel (one alert), rowWide (all others).
     Each returns { x, y, w, h, id, lead, quiet, mode, step, texts: [], ring, sign, stair, strength, tag, undo, nz }: FORMS.* draw them. nz = the size its number got. */
  /* step = how far it is, 0 near, 1 middle, 2 far, and front = not behind the car: the look gives far ones less light and smaller figures.
     hot (the leader only) = where the lacquer lies: { y0, y1 } under the number, { x1 } it ends there softly, { all } when it closes fast. */
  const rowItem = (C, a, b, mode) => ({ ...b, id: a.id, mode, lead: a.id === C.lead && !quiet(a), quiet: quiet(a), near: a.id === C.near, silent: silent(a), texts: [], front: zone(a) !== 3, beside: zone(a) === 2, step: C.step[a.id] ?? 0 });
  const isHot = i => i.lead && !i.silent;
  const endOf = q => q.a === 'end' ? q.x : q.x + width(q.s, q.z, q.role, q.wd) * (q.a === 'middle' ? .5 : 1);
  // Everything on the lacquer has dark ink. foot = the lacquer under its lowest words, right = where its words end.
  function light(i, a, zone) {
    if (!isHot(i)) return i;
    i.hot = a.fastClosing ? { all: true } : zone; const h = i.hot;
    for (const q of i.texts) { const m = q.y - q.z * CAP / 2; q.hot = h.all || ((h.x1 == null || q.x < h.x1 - 4) && (h.y0 == null || (m > h.y0 && m < h.y1))); }
    const dark = i.texts.filter(q => q.hot); h.foot = (h.y1 ?? i.y + i.h) - Math.max(...dark.map(q => q.y)) - .5; h.right = Math.max(...dark.map(endOf));
    return i;
  }
  /* The leader has the largest number on the screen, at least 1.25 times the next one. Its own figures set the limit of the others, in steps, so that they do not breathe with it. */
  const CAPS = [[100, 80], [90, 72], [77.5, 62], [72.5, 58], [65, 52], [55, 44], [50, 40], [45, 36]];
  const capOf = (i, crowd) => { const c = !i || i.silent ? 99 : i.r8 ? (i.nz >= 90 ? 58 : Math.min(40, Math.floor(i.nz / 1.25))) : !i.nz ? 44 : CAPS.find(([z]) => i.nz >= z)?.[1] ?? Math.max(28, Math.floor(i.nz / 1.25)); return crowd ? Math.min(44, c) : c; };
  const pick = (v, i) => Array.isArray(v) ? v[i.step] : v;
  const sizeOf = (C, i, S) => i.quiet ? Math.min(S.quiet, C.cap) : i.lead ? S.lead : Math.min(pick(S.other, i), C.cap - (C.cap <= 44 && i.step === 2 ? 4 : 0));

  function ringOf(a, cx, cy, D) {
    const z = zone(a), side = /right/.test(a.rel) ? 45 : /left/.test(a.rel) ? -45 : null, known = a.bearing != null && (a.bearingUnc ?? 0) <= 15;
    const arcs = z === 1 ? [] : a.bearing != null ? [[a.bearing, a.bearingUnc]] : z === 2 ? [[90, 30], [-90, 30]] : [[z === 3 ? 180 : side ?? 0, a.bearingUnc ?? (side == null ? 55 : 37.5)]];
    return { cx, cy, D, kind: SIGNS.of(a), solid: a.confidence === 'high' && !silent(a), dashed: z === 1, point: known ? a.bearing : null, arcs, faint: silent(a) };
  }
  // One text in a row: as large as z, not wider than max
  const write = (i, role, s, x, base, z, max, a) => i.texts.push(put(role, s, x, base, fit(s, z, role, max), a));
  const signAt = (t, x, base, z) => t.way ? { x, y: base - z * CAP / 2, z: z * .9, way: t.way, hollow: t.hollow, up: t.up } : null, SW = 1.18; // SW = the room of the sign, as a share of the size
  // Trend as sign and word, alone on its line
  function trendLine(i, a, x, base, max, z) {
    const t = trend(a), sx = t.way ? z * SW : 0, f = fit(t.t, z, 'trend', max - sx);
    if (!t.t) return; i.sign = signAt(t, x, base, f.z); i.texts.push(put('trend', t.t, x + f.z * (t.way ? SW : 0), base, f));
  }
  /* Trend at the left and certainty at the right end of one line, both as large as they fit together, never under 19. words = the ways to say the trend, the best one first.
     Returns false, and writes nothing, when none of them fits. */
  function factsLine(i, a, sure, x, base, max, [zt, zs], words) {
    const t = trend(a);
    for (const w of words ?? [t.t]) for (let k = 1; k > .7; k -= .02) {
      const p = Math.max(19, zt * k), q = Math.max(19, zs * k), sw = w && t.way ? p * SW : 0, wt = w ? width(w, p, 'trend') : 0, ws = width(sure, q, 'sure');
      if (sw + wt + ws + (w ? 8 : 0) > max) { if (p === 19 && q === 19) break; continue; }
      if (w) { i.sign = signAt(t, x, base, p); i.texts.push(put('trend', w, x + sw, base, { z: p, wd: TY.trend.wd })); }
      i.texts.push(put('sure', sure, x + max, base, { z: q, wd: TY.sure.wd }, 'end')); return true;
    }
    return false;
  }
  // The small seat at the end of the name line: how high an aircraft flies, 'nearest' when another one leads, else the strength. Returns the room it takes.
  function smallSeat(i, a, right, base, room, small) {
    const up = height(a);
    if (up && room !== 0) { const f = fit(up, 19, 'aux', 200); i.texts.push(put('aux', up, right, base, f, 'end')); return f.w + 8; }
    if (i.near && !i.lead) { const f = fit('nearest', 19, 'aux', 80); i.tag = { x: right - f.w - 7, y: base - 19 * CAP / 2 + .5, label: put('aux', 'nearest', right, base, f, 'end') }; return f.w + 20; }
    if (a.strength == null || silent(a) || a.muted || a.kind === 'r8') return 0;
    i.stair = { x: right - 27, y: base, w: 27, h: small ? 14 : 15, n: a.strength }; return 37;
  }
  function nameLine(i, a, x, base, max, z) {
    let s = rowName(a); const seat = smallSeat(i, a, x + max, base, 1), room = max - seat;
    if (!fit(s, z, 'name', room).ok && SHORT[nameOf(a)]) s = s.replace(nameOf(a), SHORT[nameOf(a)]);
    if (!fit(s, z, 'name', room).ok && i.stair) { i.stair = null; write(i, 'name', s, x, base, z, max); return; } // the strength is the first thing to go
    write(i, 'name', s, x, base, z, room);
  }
  // Undo of a muted one. Returns the room it takes.
  function undoAt(i, right, cy, w, h) {
    i.undo = { x: right - w, y: cy - h / 2, w, h, label: put('key', 'Undo', right - w / 2, mid(cy, 20), fit('Undo', 20, 'key', w - 10), 'middle') };
    return w + 8;
  }
  // Strength in full width, with its figure: the only measure an R8 gives
  function strengthBar(i, a, x, y, max, h) {
    const s = a.strength + '/8', w = width(s, 21, 'num'); i.strength = { x, y, w: max - w - 8, h, n: a.strength };
    i.texts.push(put('num', s, x + max, mid(y + h / 2, 21), { z: 21, wd: TY.num.wd }, 'end'));
  }
  // Gone quiet: the old value stays in its place, hollow; how long ago stands where the trend was; what it was, beside the value or at the end of the line below
  function silentLines(i, a, x, top, bot, max, z, zh = SZ.silent.ago) {
    const ago = fit(heard(a), zh, 'trend', max), was = 'was ' + certainty(a), two = bot - top > 100, y1 = two ? bot - CAP * 21 - 11 : bot;
    i.texts.push(put('trend', heard(a), x, y1, ago)); const floor = y1 - CAP * ago.z;
    if (none(a)) return;
    if (two) write(i, 'sure', was, x, bot, 21, max);
    let q = z, n; const says = two ? '' : [was, certainty(a)].find(t => numberFit(a, 34, max - width(t, 19, 'sure') - 10).ok) ?? certainty(a), sw = says ? width(says, 19, 'sure') + 10 : 0;
    q = Math.min(z, (floor - top - 10) / CAP); n = numberFit(a, q, max - sw, { hollow: true }); const base = mid((top + floor) / 2, n.z);
    i.texts.push(...n.items(x, base)); if (says) i.texts.push(put('sure', says, x + max, base, { z: 19, wd: TY.sure.wd }, 'end'));
  }
  // The number in its room between two heights
  function numberIn(i, a, x, top, bot, max, z, opt) {
    const n = number(a); i.r8 = !!n.r8;
    if (n.word && n.n.includes(' ')) { const f = fit(n.n, Math.min(z, 64), 'num', max, 28); i.texts.push(put('num', n.n, x, mid((top + bot) / 2, f.z), f)); return; }
    const f = numberFit(a, Math.min(z, (bot - top) / CAP), max, opt); i.texts.push(...f.items(x - f.z * .02, mid((top + bot) / 2, f.z))); i.nz = f.z;
    return f;
  }

  // One alert, upright: the ring with name and direction as one group, the number under it over the whole width, then trend and certainty on one line
  function rowHero(C, a, b) {
    const S = SZ.hero, tiny = b.w < 260, i = rowItem(C, a, b, 'hero'), x = b.x + 16, right = b.x + b.w - (tiny ? 4 : 8), max = right - x, D = tiny ? 82 : S.ring, pad = 15, cy = b.y + pad + D / 2, tx = x + D + (tiny ? 9 : 11), tw = right + (tiny ? 2 : 5) - tx, t = trend(a);
    const s = rowName(a), up = height(a), bars = a.strength != null && !a.muted && a.kind !== 'r8' && !silent(a), fn = fit(s, S.name, 'name', tw, 20), whole = direction(a).join(' '), fd = fit(whole, S.dir, 'dir', tw - (bars ? 34 : 0), 20), dir = fd.ok ? [whole] : direction(a), zd = fd.ok ? fd.z : Math.min(S.dir, 22);
    const lines = [['name', s, fn.z], ...dir.map(d => ['dir', d, zd]), ...(up ? [['aux', up, 21]] : [])], g = lines.length > 2 ? 9 : 13; let y = cy - (sum(lines, l => CAP * l[2]) + g * (lines.length - 1)) / 2;
    i.ring = ringOf(a, x + D / 2, cy, D);
    for (const [role, q, z] of lines) { y += CAP * z; write(i, role, q, tx, y, z, tw); if (role === 'dir' && bars && !i.stair) i.stair = { x: right + (tiny ? 2 : 5) - 30, y, w: 30, h: 17, n: a.strength }; y += g; }
    const top = b.y + pad + D, bot = b.y + b.h - 19;
    if (silent(a)) { silentLines(i, a, x, top + 4, bot, max, S.quiet, 34); return i; }
    // the last line: trend large, certainty beside it; on two lines when it has more to say
    const sure = certainty(a), r8 = a.kind === 'r8' ? 28 : 0; let y1;
    if (t.t.length < 10 && factsLine(i, a, sure, x, bot, max, [S.trend, S.sure])) y1 = bot - CAP * i.texts.find(q => q.role === 'trend').z;
    else { trendLine(i, a, x, bot - CAP * 25 - 14, max, 34); write(i, 'sure', sure, x, bot, 25, max); y1 = bot - CAP * 59 - 14; }
    if (r8) strengthBar(i, a, x, y1 - 29, max, 17);
    const h0 = top + 11, h1 = y1 - r8 - (r8 ? 10 : 15), un = a.muted ? undoAt(i, right, (h0 + h1) / 2, 66, 60) : 0;
    numberIn(i, a, x, h0 + 11, h1 - (h1 - h0) * .18, max - un, sizeOf(C, i, S));
    return light(i, a, { y0: h0, y1: h1 });
  }

  // Two or more, upright: ring with the direction right under it | name, number, then trend and certainty on one line
  function rowSide(C, a, b) {
    const tall = b.h >= 150, low = b.h < 125, narrow = b.w < 260, i = rowItem(C, a, b, tall ? 'tall' : narrow ? 'tight' : 'slot'), S = SZ[i.mode], py = tall ? 15 : narrow ? 7 : low ? 8 : 11, t = trend(a), n = number(a), hot = isHot(i);
    const rc = narrow ? 52 : tall ? 76 : 71, rx = b.x + (narrow ? 5 : 8) + rc / 2, tx = b.x + (narrow ? 5 : 8) + rc + (narrow ? 3 : 5), bot = b.y + b.h - py, right = b.x + b.w, max = right - tx, y1 = b.y + py + CAP * S.name;
    // the direction stands on the last line, the ring 22 above it: one group
    const dir = stacked(a), dy = S.dir, d0 = bot - (dir.length - 1) * dy, top = b.y + (narrow ? 14 : 8), big = S.ring[0], D = Math.min(pick(S.ring, i), d0 - (narrow ? 19 : 21) - top), rb = d0 - (narrow ? 19 : 21) - (big - D) * (dir.length > 1 ? 0 : .4);
    dir.forEach((d, k) => write(i, 'dir', d, rx, d0 + k * dy, S.dir, rc - (tall ? 3 : 0), 'middle'));
    i.ring = ringOf(a, rx, rb - D / 2, D);
    nameLine(i, a, tx, y1, max, S.name);
    if (silent(a)) { silentLines(i, a, tx, y1 + 4, bot, max, tall ? SZ.silent.tall : Math.min(C.cap, SZ.silent[i.mode])); return i; }
    // the facts. A leader with a band says its unit there, so the figures get the whole width
    const bare = hot && n.band && !a.fastClosing, sure = (bare ? 'ft, ' : '') + certainty(a), words = t.fast && !tall ? ['fast'] : [t.t, ...(t.short ? [t.short] : [])];
    let floor;
    if (factsLine(i, a, sure, tx, bot, max, [S.trend, S.sure], t.fast ? words : [words[0]]) || (!tall && factsLine(i, a, sure, tx, bot, max, [S.trend, S.sure], words))) floor = bot - CAP * Math.max(...i.texts.filter(q => q.role === 'trend' || q.role === 'sure').map(q => q.z));
    else { const z2 = tall ? S.trend - (t.fast ? 2 : 0) : 20; trendLine(i, a, tx, bot - CAP * 21 - (tall ? 11 : 6), max, z2); write(i, 'sure', sure, right, bot, 21, max, 'end'); floor = bot - CAP * (21 + z2) - (tall ? 11 : 6); }
    if (a.kind === 'r8') { const h = tall ? 17 : 11; strengthBar(i, a, tx, floor - 8 - h, max, h); floor -= 7 + h; }
    const g = tall ? (t.fast && hot ? 9 : 11) : narrow ? 4 : low || (hot && n.r8) ? 5 : 7.5, step = hot && dir.length > 1 && !t.fast, h0 = y1 + g, h1 = Math.min(floor - g - (tall && t.fast ? 4 : 0), step ? d0 - CAP * S.dir - 4 : 999), un = a.muted ? undoAt(i, right, (h0 + h1) / 2, 60, Math.min(56, h1 - h0)) : 0;
    // the lacquer round the figures: a little more under them than over them, less where it has to end above a direction on two lines or a bar
    const pt = !hot || a.fastClosing ? 0 : step ? (tall ? 5 : 4) : tall ? 11 : narrow ? 3 : low ? 4 : n.r8 ? 6 : 7, pb = pt ? pt + (tall && !step ? 5 : narrow ? 1.5 : 2.5) : 0;
    numberIn(i, a, tx, h0 + pt, h1 - pb, max - un, n.r8 && !tall ? (hot ? 64 : C.cap) : Math.min(hot && t.fast && tall ? 73 : 999, sizeOf(C, i, S)), { unit: !bare });
    return light(i, a, { y0: h0, y1: h1 });
  }

  // Small phone with four or five alerts: name | number and trend | direction and certainty. The word of the trend goes first when there is no room, its sign stays.
  function rowLow(C, a, b) {
    const i = rowItem(C, a, b, 'low'), S = SZ.low, D = Math.min(b.h - 14, pick(S.ring, i)), rc = Math.min(b.h - 14, S.ring[0]), tx = b.x + 7 + rc + 5, right = b.x + b.w + 1.5, max = right - tx,
      bot = b.y + b.h - 9, y1 = b.y + 9 + CAP * S.name, t = trend(a);
    i.ring = ringOf(a, b.x + 7 + rc / 2, b.y + b.h / 2, D);
    const upRoom = height(a) && !fit(rowName(a), S.name, 'name', max - width(height(a), 19, 'aux') - 8).ok; // no room for the height: the certainty line says it
    if (upRoom) write(i, 'name', rowName(a), tx, y1, S.name, max); else nameLine(i, a, tx, y1, max, S.name);
    const dir = shortDir(a), sure = silent(a) ? heard(a) : certainty(a), z = 19, line = share([['dir', dir], ['sure', sure]], z, max);
    if (line.ok) i.texts.push(put('dir', dir, tx, bot, line.f[0]), put('sure', sure, right, bot, line.f[1], 'end'));
    else write(i, 'sure', sure, tx, bot, z, max);
    const floor = bot - CAP * z, room = (floor - y1 - (isHot(i) ? 12 : 10)) / CAP, cy = (y1 + floor) / 2, un = a.muted ? undoAt(i, right, cy + 2, 58, 56) : 0,
      sw = un || !t.way ? 0 : 22, zn = Math.min(sizeOf(C, i, S), room);
    // the longest word of the trend that leaves the number 31 dp, or its sign alone
    const tries = (un ? [''] : [t.fast ? 'fast' : t.t, t.short ?? '', '']).map(s => {
      const w = s ? fit(s, 19, 'trend', max * .45) : { w: 0 }, room = max - un - sw - (s ? w.w + 8 : 6);
      return { s, w, n: numberFit(a, zn, room, { hollow: silent(a) }) };
    });
    const { s, w, n: f } = tries.find(q => q.n.z >= Math.min(zn, i.lead ? 38 : 31)) ?? tries[tries.length - 1], base = mid(cy, f.z); i.nz = f.z; i.r8 = a.kind === 'r8';
    i.texts.push(...f.items(tx - 1, base)); if (s) i.texts.push(put('trend', s, right, base, w, 'end')); if (sw) i.sign = signAt(t, right - w.w - 20, base, 19);
    light(i, a, { y0: y1 + 3.5, y1: floor - 3.5 }); if (i.hot && i.sign) i.sign.hot = true; return i;
  }

  /* One alert, sideways. The sheet takes the height of the screen: name and direction | ring and number on the lacquer, which runs in from the road and ends softly behind the unit | trend and certainty. */
  function rowPanel(C, a, b) {
    const i = rowItem(C, a, b, 'panel'), wide = b.w > 480, S = SZ.panel, zn = wide ? S.name : 23, zd = wide ? S.dir : 21, D = wide ? S.ring : 88, x = b.x + (wide ? 20 : 14), tx = x + D + (wide ? 24 : 13), right = b.x + b.w - (wide ? 10 : 4), max = Math.min(right - tx, wide ? 440 : 400), pad = wide ? 21 : 15, bot = b.y + b.h - (wide ? 23 : 17), y1 = b.y + pad + CAP * zn;
    const s = rowName(a), up = height(a), dir = direction(a).join(' ') + (up ? ', ' + up : ''), gap = wide ? 18 : 12, { f: [p, q] } = share([['name', s], ['dir', dir]], zn, right - tx - 50), fd = fit(dir, Math.min(zd, p.z), 'dir', right - tx - p.w - gap - 46);
    i.texts.push(put('name', s, tx, y1, p), put('dir', dir, tx + p.w + gap, y1, fd));
    if (a.strength != null && !a.muted && a.kind !== 'r8' && !silent(a)) i.stair = { x: tx + p.w + gap + fd.w + gap, y: y1, w: wide ? 40 : 30, h: wide ? 20 : 16, n: a.strength };
    i.ring = ringOf(a, x + D / 2, 0, D);
    if (silent(a)) { silentLines(i, a, tx, y1 + 10, bot, max, wide ? 130 : 84, wide ? 34 : 26); i.ring.cy = b.y + b.h / 2; return i; }
    const sure = certainty(a), h0 = y1 + (wide ? 17 : 12), zt = wide ? S.trend : 32, floor = bot - CAP * zt, h1 = floor - (wide ? 19 : 13), un = a.muted ? undoAt(i, right, (h0 + h1) / 2, 72, 62) : 0;
    i.ring.cy = (h0 + h1) / 2 - (isHot(i) ? 3 : 0);
    const f = numberIn(i, a, tx, h0 + 12, h1 - (h1 - h0) * .18, max - un, i.quiet ? (wide ? 110 : 72) : wide ? 168 : 118);
    // the last line stands under the figures: the certainty ends where the unit ends
    const end = Math.max(f ? tx + f.w : 0, tx + (wide ? 300 : 205)), w = Math.min(max, end - tx);
    if (!factsLine(i, a, sure, tx, bot, w, [zt, wide ? S.sure : 23])) factsLine(i, a, sure, tx, bot, right - tx, [zt, wide ? S.sure : 23]);
    if (a.kind === 'r8') { const sx = tx + p.w + gap + fd.w + 24; strengthBar(i, a, sx, y1 - 18, right - sx, 16); }
    light(i, a, { y0: h0, y1: h1, x1: right }); if (i.hot && !i.hot.all) { i.hot.x1 = i.hot.right + 16; i.hot.soft = Math.min(110, Math.max(40, b.x + b.w - i.hot.x1 - 8)); }
    return i;
  }

  // Two or more, sideways: ring | number | name over direction | trend over certainty. Every column has one fixed place on the screen.
  function rowWide(C, a, b) {
    const big = b.w >= 480, tall = b.h >= 72, i = rowItem(C, a, b, tall ? 'wideTall' : 'wide'), S = SZ[big ? i.mode : 'wide'], t = trend(a), cy = b.y + b.h / 2,
      rc = big ? 80 : tall ? 58 : 42, D = Math.min(b.h - 12, pick(S.ring, i), rc), px = big ? 8 : 5, nx = b.x + px + rc + px, nw = big ? 192 : 138, ax = nx + nw + (big ? 26 : tall ? 14 : 10), right = b.x + b.w - (big ? 9 : -2.5);
    i.ring = ringOf(a, b.x + px + rc / 2 + 2, cy, D);
    const un = a.muted ? undoAt(i, big ? nx + nw : right, cy, 62, Math.min(58, b.h - 8)) : 0, sure = silent(a) ? 'was ' + certainty(a) : certainty(a);
    if (silent(a)) numberIn(i, a, nx, b.y + 6, b.y + b.h - 6, nw, Math.min(C.cap, 44), { hollow: true });
    else numberIn(i, a, nx, b.y + 4, b.y + b.h - (isHot(i) ? 8 : 4), nw - (big ? un : 0), Math.min(sizeOf(C, i, S), (b.h - 14) / CAP));
    const lines = big || !tall ? 2 : 3, z = big ? S.name : 20, h = CAP * z, g = Math.min(big ? 20 : 13, (b.h - lines * h) / (lines + 1)),
      y = k => cy - (lines * h + (lines - 1) * g) / 2 + h + k * (h + g), done = () => { light(i, a, { x1: ax - 8 }); if (i.hot && !i.hot.all) { i.hot.x1 = i.hot.right + (big ? 7 : 3); i.hot.soft = Math.max(10, Math.min(80, ax - (big ? 8 : 3) - i.hot.x1)); } if (i.hot && i.strength?.x < ax - 20) i.strength.hot = true; return i; };
    if (big) {
      const aw = 154, bx = ax + aw + 12, bw = right - bx, dir = direction(a), up = height(a), seat = a.kind === 'r8' || up ? 0 : smallSeat(i, a, ax + aw, y(1), 40);
      write(i, 'name', rowName(a), ax, y(0), z, aw);
      const all = fit(dir.join(' '), S.dir, 'dir', aw - seat); if (!all.ok && i.stair) i.stair = null; // the direction goes before the strength
      const d = zone(a) === 1 || all.ok ? dir.join(' ') : dir[0], f = fit(d, S.dir, 'dir', aw - (i.stair || i.tag ? seat : 0));
      i.texts.push(put('dir', d, ax, y(1), f));
      if (a.kind === 'r8') strengthBar(i, a, ax + f.w + 10, y(1) - h / 2 - 7, aw - f.w - 10, 14);
      if (silent(a)) write(i, 'trend', heard(a), bx, y(0), S.trend, bw); else trendLine(i, a, bx, y(0), bw, S.trend);
      write(i, 'sure', up ? `${sure}, ${up}` : sure, bx, y(1), S.sure, bw);
      return done();
    }
    const max = right - un - ax, dir = shortDir(a);
    if (lines === 3) { // name | trend and direction | certainty and the small seat
      write(i, 'name', rowName(a), ax, y(0), z + 1, max);
      const seat = un || height(a) ? 0 : smallSeat(i, a, right, y(2), 40, true); write(i, 'sure', height(a) ? `${sure}, ${height(a)}` : sure, ax, y(2), z, max - seat);
      if (un || silent(a)) {
        if (un) trendLine(i, a, ax, y(1), max, z); else write(i, 'trend', heard(a), ax, y(1), z, max);
        return done();
      }
      const f = fit(dir, z, 'dir', max * .5); i.texts.push(put('dir', dir, right, y(1), f, 'end')); trendLine(i, a, ax, y(1), max - f.w - 8, z); return done();
    }
    // two lines: name and direction | trend and certainty
    if (un) write(i, 'name', rowName(a), ax, y(0), z, max);
    else {
      let s = rowName(a), l = share([['name', s], ['dir', dir]], z, max, 0, 6); if (!l.ok && SHORT[nameOf(a)]) { s = s.replace(nameOf(a), SHORT[nameOf(a)]); l = share([['name', s], ['dir', dir]], z, max, 0, 6); }
      const [p, q] = l.f; i.texts.push(put('name', s, ax, y(0), p), put('dir', dir, right, y(0), q, 'end'));
    }
    if (un) trendLine(i, a, ax, y(1), max, z); else if (silent(a)) write(i, 'trend', heard(a), ax, y(1), z, max);
    else if (!factsLine(i, a, height(a) ? 'exact' : sure, ax, y(1), max, [z, z], [t.fast ? 'fast' : t.t, t.short ?? ''])) write(i, 'sure', sure, ax, y(1), z, max);
    return done();
  }
  const rowOf = (C, a, b, hero) => (C.land ? (hero ? rowPanel : rowWide) : hero ? rowHero : b.h >= (b.w < 260 ? 90 : 96) ? rowSide : rowLow)(C, a, b);

  // ================= 9. Head line =================
  // How many are which way. Returns where it ends.
  function counts(C, o, list, x, cy, z, max) {
    const f = F(), kinds = [0, 1, 2, 3].map(k => [ZONES[k], list.filter(a => zone(a) === k).length]).filter(([, v]) => v),
      sw = k => z * (k === 'beside' ? .98 : .78);
    while (z > 20 && sum(kinds, ([k, v]) => sw(k) + 5 + width(String(v), z, 'title') + 13) - 13 > max) z--;
    for (const [k, v] of kinds) {
      o.push(f.count(C, { x, y: cy, z: z * .78, way: k }), f.headText(C, put('title', String(v), x + sw(k) + 5, mid(cy, z), { z, wd: TY.title.wd })));
      x += sw(k) + 18 + width(String(v), z, 'title');
    }
    return x;
  }
  function headOf(C, scene) {
    const g = C.g, H = g.head, f = F(), o = [], A = scene.alerts, lab = scene.edition === 'lab', off = C.seats.passed,
      live = A.filter(a => !a.muted && !off.includes(a.id)), nm = (scene.hidden?.muted ?? 0) + A.filter(a => a.muted).length, np = off.length,
      rest = nm || np ? '+' + [nm && nm + ' muted', np && np + ' passed'].filter(Boolean).join(', ') : '', right = H.x + H.w;
    const say = (s, x, cy, z, max, a, role = 'title') => { const q = fit(s, z, role, max); o.push(f.headText(C, put(role, s, x, mid(cy, q.z), q, a))); return q.w; };
    const soundOff = (x, cy, w, h) => {
      const texts = [put('title', 'Sound off', x + 37, mid(cy, 20), fit('Sound off', 20, 'title', w - 44))];
      o.push(f.plate(C, { x, y: cy - h / 2, w, h, icon: { kind: 'soundoff', x: x + 9, y: cy - 12, z: 24 }, texts }));
    };
    const listening = (x, cy, max) => { o.push(f.dot(C, { x: x + 7, y: cy, z: 6.5 })); say('Listening', x + 23, cy, SZ.head, max - 23); };
    const labPlate = cy => {
      const w = width('LAB', 21, 'title') + 16, texts = [put('title', 'LAB', H.x + w / 2, mid(cy, 21), { z: 21, wd: TY.title.wd }, 'middle')];
      o.push(f.plate(C, { x: H.x, y: cy - 14, w, h: 27, texts })); return w;
    };
    const r8 = scene.r8 === 'connected' ? 'R8 linked' : 'R8 lost';

    if (scene.deaf) { // the loudest thing on the screen, and not an alert. The counts stay.
      const P = g.deaf, cy = P.y + P.h / 2, bars = 20, iz = C.land ? 28 : 34, x = P.x + bars + 8 + iz + 8, cw = scene.soundOff ? 118 : 0,
        max = P.x + P.w - GAP.margin - x - (cw ? cw + 8 : 0), T = scene.deaf, one = C.land && fit(T.title, 23, 'title', max * .45);
      const texts = one
        ? [put('title', T.title, x, mid(cy, one.z), one), put('body', T.text, x + one.w + 14, mid(cy, 20), fit(T.text, 20, 'body', max - one.w - 14))]
        : [put('title', T.title, x, cy - 5, fit(T.title, 24, 'title', max)), put('body', T.text, x, cy + 6 + 20 * CAP, fit(T.text, 20, 'body', max))];
      const cx = P.x + P.w - GAP.margin - cw;
      const chip = cw && { x: cx, y: cy - 16, w: cw, h: 32, label: put('title', 'Sound off', cx + 36, mid(cy, 20), fit('Sound off', 20, 'title', cw - 44)) };
      o.push(f.deaf(C, { ...P, bars, icon: { kind: 'bluetoothoff', x: P.x + bars + 8, y: cy - iz / 2, z: iz }, texts, chip }));
    }
    const sound = scene.soundOff && !scene.deaf;
    if (C.land) { // over the keys: counts, what is muted, sound; each on its own line
      let y = H.y + 14; if (lab) { const w = labPlate(y); say(r8, right, y, 20, H.w - w - 8, 'end', 'label'); y += 32; }
      const x = live.length ? counts(C, o, live, H.x, y, 24, H.w) : H.x; if (!live.length && !scene.deaf && C.seats.rows.length) listening(H.x, y, H.w);
      if (lab && rest) say(fit(rest, 20, 'label', right - x).ok ? rest : `+${nm + np}`, right, y, 20, right - x, 'end', 'label');
      else if (rest) say(rest, H.x, y + (sound ? 22 : 26), 20, H.w, 'start', 'label');
      if (sound) soundOff(H.x, H.y + H.h - 18, H.w, 26);
      return o.join('');
    }
    let cy = H.y + H.h / 2, end = right;
    if (lab) { // the first line: what this edition adds. Save signals has its fixed place at the right.
      const w = labPlate(H.y + 13) + 10, q = say(r8, H.x + w, H.y + 13, 20, 82, 'start', 'label'); end = right - 128; cy = H.y + 45;
      if (sound) soundOff(H.x + w + q + 10, H.y + 13, end - H.x - w - q - 10, 28);
    } else if (sound) { soundOff(right - 130, cy, 130, 32); end -= 140; }
    const x = live.length ? counts(C, o, live, H.x, cy, SZ.head, end - H.x - (rest ? 80 : 0)) : H.x + 160;
    if (!live.length && !scene.deaf && C.seats.rows.length) listening(H.x, cy, 160);
    if (rest) say(rest, end, cy, 20, end - x, 'end', 'label');
    return o.join('');
  }

  // ================= 10. Keys =================
  /* What Mute would mute: its name as the row says it, and what tells it apart from another of the same kind. */
  function target(scene, id) {
    const live = scene.alerts.filter(a => !quiet(a)), a = live.find(q => q.id === id) ?? live[0]; if (!a) return null;
    if (a.kind === 'r8') return { kind: 'r8', lines: [a.name + ' band'] };
    const same = live.filter(q => q !== a && q.name === a.name), d = q => direction(q).join(' '), near = same.filter(q => d(q) === d(a));
    return { kind: SIGNS.of(a), lines: [a.name, ...(near.length ? [near.every(q => place(q) > place(a)) ? 'nearer one' : 'farther one'] : same.length ? [d(a)] : [])] };
  }
  /* The Mute key holds its target while a finger is on it, and for a while after a tap it is the way back. Same places in calm and in alert. */
  function deckOf(C, scene, m) {
    const K = C.g.deck, f = F(), o = [], undo = m.done && scene.alerts.find(a => a.id === m.done.id), kindOf = id => { const a = scene.alerts.find(a => a.id === id); return a && SIGNS.of(a); },
      t = undo ? { kind: SIGNS.of(undo), lines: [nameOf(undo), 'is muted'] } : target(scene, m.latch?.mute ?? m.lead), z = 20;
    const key = (k, id, look, texts, icon) => o.push(f.key(C, { ...k, id, look, texts, icon }));
    const besideIcon = (k, words, z, kind, iz, gap = 9) => {
      const f = words.map(s => fit(s, z, 'key', k.w - iz - gap - 14)), w = Math.max(...f.map(q => q.w)), x = k.x + (k.w - iz - gap - w) / 2;
      const texts = words.map((s, i) => put('key', s, x + iz + gap, mid(k.y + k.h / 2, z) + (i - (words.length - 1) / 2) * z * 1.12, f[i]));
      return [texts, { kind, x, y: k.y + k.h / 2 - iz / 2, z: iz }];
    };
    if (scene.parked) {
      key(K.start, 'Start listening', 'lamp', ...besideIcon(K.start, C.land ? ['Start', 'listening'] : ['Start listening'], C.land ? 23 : 26, 'start', 28));
      return o.join('');
    }

    const k = K.mute, tiny = !C.land && C.g.small, pad = tiny ? 9 : 12, iz = tiny ? 23 : 30, word = undo ? 'Undo' : 'Mute',
      sub = (s, x, y, max) => ({ ...put('keySub', s, x, y, fit(s, z, 'keySub', max)), sub: true });
    const lines = t?.lines ?? [], bare = !t && !scene.soundOff, at = K.all, two = at.w < 70, first = k.y + k.h * (C.land ? .5 : .43); // the base line both mute keys share
    if (bare) { // at rest there is nothing to mute: both keys are one quiet line on the bare land. Their touch areas stay.
      const s = ['Mute', 'no alert']; key(k, 'Mute', 'bare', C.land ? s.map((q, n) => put('keySub', q, k.x + 14, mid(k.y + k.h / 2, z) + (n - .5) * 24, { z, wd: TY.keySub.wd })) : [put('keySub', s.join(', '), k.x + 14, mid(k.y + k.h / 2, z), { z, wd: TY.keySub.wd })]);
      key(at, 'Mute all', 'bare', []);
    } else {
      if (C.land) {
        const max = k.w - 2 * pad, zh = 26, ls = [...lines.length ? lines : ['No alert']]; for (let i = ls.length; i--;) if (ls.length < 3 && !fit(ls[i], z, 'keySub', max + 4).ok) ls.splice(i, 1, ...ls[i].split(/ (?=\S+$)/));
        const n = ls.length, h = Math.max(iz, CAP * zh), room = CAP * z, g = Math.min(n > 1 ? 7 : 10, (k.h - 14 - h - n * room) / n), y0 = k.y + (k.h - h - n * (room + g)) / 2, tx = k.x + pad + 2 + (t ? iz + 9 : 0);
        key(k, 'Mute', t ? 'main' : 'plain', [put('key', word, tx, mid(y0 + h / 2, zh), fit(word, zh, 'key', k.x + k.w - 8 - tx)), ...ls.map((s, i) => sub(s, k.x + pad + 2, y0 + h + (i + 1) * (room + g), max + 2))], t && { kind: t.kind, x: k.x + pad + 1, y: y0 + h / 2 - iz / 2, z: iz });
      } else {
        const ls = lines.length ? lines : ['No alert'], n = ls.length, ix = k.x + (tiny ? 12 : 11), tx = t ? (tiny ? ix : ix + iz + 8) : k.x + 18, max = k.x + k.w - (tiny ? 4 : 5) - tx, wx = t && tiny ? ix + iz + 6 : tx;
        const zw = n > 1 ? 23 : 26, g = n > 1 ? 6 : 10, h = CAP * zw + n * (CAP * z + g), y0 = k.y + (k.h - h) / 2 + CAP * zw;
        key(k, 'Mute', t ? 'main' : 'plain', [put('key', word, wx, y0, { z: zw, wd: TY.key.wd }), ...ls.map((s, i) => sub(s, tx, y0 + (i + 1) * (CAP * z + g), max))], t && { kind: t.kind, x: ix, y: tiny ? y0 - CAP * zw / 2 - iz / 2 : k.y + k.h / 2 - iz / 2, z: iz });
      }
      // Mute all: its words on one line, and the crossed bell under them, where the other key names its target
      const s = two ? ['Mute', 'all'] : ['Mute all'], bz = two ? 0 : 25, g = 7, cx = at.x + at.w / 2, h = two ? CAP * z + z * 1.12 : CAP * z + g + bz, y0 = at.y + (at.h - h) / 2 + CAP * z;
      key(at, 'Mute all', scene.soundOff ? 'on' : 'plain', s.map((q, n) => put('key', q, cx, y0 + n * z * 1.12, fit(q, z, 'key', at.w - 5), 'middle')), bz ? { kind: 'bell', x: cx - bz / 2, y: y0 + g, z: bz } : null);
    }
    key(bare ? { ...K.menu, corners: K.stop.corners } : K.menu, 'Menu', 'plain', [], { kind: 'menu', x: K.menu.x + K.menu.w / 2 - 14, y: K.menu.y + K.menu.h / 2 - 14, z: 28 });
    key(K.stop, 'Stop', 'plain', ...besideIcon(K.stop, ['Stop'], 20, 'stop', 19, C.land ? 9 : 4));
    if (scene.edition === 'lab' && scene.extraKey) key(K.save, scene.extraKey, 'plain', ...besideIcon(K.save, C.land ? [scene.extraKey] : scene.extraKey.split(' '), 20, 'save', 24));
    return o.join('');
  }

  // ================= 11. The screen =================
  function draw(el, scene, opt) {
    const { w, h } = opt, m = track(scene, opt), g = gridOf(w, h, scene), f = F(), S = m.seats, by = Object.fromEntries(scene.alerts.map(a => [a.id, a])),
      t = TH.tone[scene.night ? 'night' : 'day'], o = [];
    const C = { id: 'r' + String(opt.key ?? scene.id).replace(/\W/g, ''), w, h, land: g.land, night: !!scene.night, live: !!opt.slide, t, g, scene, road: roadOf(g, scene.mph), seats: S, lead: m.lead, near: m.near, step: m.step, cap: 999 },
      R = C.road, L = g.list, was = opt.slide && el._hud?.C.w === w ? el._hud : null, calmly = matchMedia('(prefers-reduced-motion: reduce)').matches; // whoever has turned animations off gets the new picture at once
    R.off = !!scene.parked; C.busy = scene.alerts.length > 0;
    const list = S.rows.map(b => by[b.id]), crowd = !S.pinned && S.rows.length > 5 - (g.small ? 1 : 0), first = S.rows.findIndex(b => b.id === m.lead), lead = first < 0 ? null : rowOf(C, list[first], S.rows[first], S.hero);
    C.cap = capOf(lead && !lead.quiet ? lead : null, crowd); // the leader's figures first, then the others under their limit
    const rows = S.rows.map((b, i) => i === first ? lead : rowOf(C, list[i], b, S.hero)), marks = marksOf(C, list, m); holdsOf(C, marks, rows);
    const stepped = S.line && Math.abs(S.line.y - R.car) > 1, threads = crowd ? threadsOf(C, marks, rows, stepped ? S.line : null) : null, noses = nosesOf(C, marks), links = threads?.list ?? [];
    rows.forEach((i, k) => { i.nose = crowd ? { cut: threads.xs, ay: marks[k].ay } : noses[k]; i.mark = marks[k]; });

    o.push(f.back(C)); const top = rows.find(isHot); if (top) o.push(f.spill(C, top)); o.push(f.road(C, R));
    if (S.line && !scene.parked) o.push(carLine(C, S.line, threads?.lane, rows));
    // no distance: a light under all other marks
    for (const q of marks) if (q.form === 'edge') o.push(f.edge(C, q));
    for (const q of marks) if (q.a.fastClosing && !q.quiet && !q.faint && (q.form === 'slab' || q.form === 'bar')) o.push(f.closing(C, closingOf(R, q, marks)));
    const depth = { edge: 0, slab: 1, around: 2, beside: 3, bar: 4 },
      sorted = [...marks].sort((p, q) => depth[p.form] - depth[q.form] || (p.depth ?? 0) - (q.depth ?? 0) || p.lead - q.lead);
    // unknown without a distance: the bracket round the car alone
    for (const q of sorted) if (!['bar', 'beside', 'edge'].includes(q.form)) o.push(f[q.form](C, q));
    for (const l of links) if (!l.lead) o.push(f.thread(C, l));
    const dress = (i, unlit) => { // the words and signs of a row. unlit = as they stand before the light has come: all light on dark
      const own = f.tones(C, i), dark = { ink: own.hotInk, name: own.hotInk, at: own.hotAt, off: own.hotOff, track: own.hotOff, face: own.hotAt }, c = i.hot?.all && !unlit ? { ...own, ...dark, discInk: own.ink } : own,
        part = (name, form = name) => i[name] ? f[form](C, i[name], i[name].hot && !unlit ? { ...c, ...dark } : c) : '';
      return part('ring') + i.texts.map(q => f.rowText(C, unlit ? { ...q, hot: false } : q, c)).join('') + part('sign') + part('stair') + part('strength') + part('tag', 'near') + part('undo', 'chip');
    };
    // Live: the words are cut off by their own sheet, so a row that moves never writes over another one.
    const words = i => o.push(C.live ? `<g clip-path="url(#${C.id}-cb-${i.id})">` : '', `<g data-alert data-row="${i.id}">`, dress(i), '</g>', C.live ? '</g>' : '');
    // an alert that is new, or has just taken the lead, wakes up once
    const waking = new Set(was && !calmly ? rows.filter(r => { const p = was.rows.find(q => q.id === r.id); return !r.quiet && !r.silent && (!p || (r.lead && !p.lead)); }).map(r => r.id) : []);
    // from the bottom up, so that each sheet throws its shadow on the one below; the leader last
    const stack = [...rows].sort((a, b) => a.lead - b.lead || b.y - a.y);
    for (const i of stack) {
      o.push(f.body(C, i, rows)); if (i.lead) for (const l of links) if (l.lead) o.push(f.thread(C, l)); words(i);
      if (waking.has(i.id)) o.push(unlitOf(C, i, dress(i, true)));
    }
    // the bars lie on top of the sheets, so nothing cuts them
    for (const q of sorted) if (q.form === 'bar') o.push(f.bar(C, q));

    if (scene.parked) o.push(parked(C, scene));
    // the dial: the speed, and all directions at once
    const speed = String(scene.mph ?? '–'), wee = R.ra < 34, sz = R.ra * (speed.length > 2 ? .98 : wee ? 1.12 : 1.24), lift = R.ra * (wee ? .22 : .13), dialOf = scene.parked ? [put('label', 'Parked', R.cx, mid(R.car, 19), { z: 19 }, 'middle')]
      : [put('speed', speed, R.cx - sz * .015, R.car - lift + CAP * sz / 2, { z: sz }, 'middle'), put('label', 'mph', R.cx, R.car - lift + CAP * sz / 2 + (wee ? 4 : 5) + 19 * CAP, { z: 19 }, 'middle')];
    const seen = scene.alerts.filter(a => !a.passed).map(a => ({ ...ringOf(a, 0, 0, 0), id: a.id, lead: a.id === m.lead && !quiet(a), quiet: quiet(a), faint: silent(a) })).sort((p, q) => p.lead - q.lead || q.quiet - p.quiet);
    o.push(f.dial(C, { x: R.cx, y: R.car, ra: R.ra, rim: R.rim, off: R.off, texts: dialOf, marks: seen })); // over the sheets

    if (!scene.parked && S.line?.word) { const L0 = L.x + 12, q = fit(S.line.word, 20, 'label', 90); o.push(f.lineWord(C, put('label', S.line.word, L0, mid(S.line.y, 20), q))); }
    if (!scene.parked && !rows.length) o.push(calm(C, scene));
    if (S.more.length) o.push(moreLine(C, S.more.map(id => by[id])));
    if (!scene.parked) o.push(headOf(C, scene));
    o.push(deckOf(C, scene, m));

    const old = was?.rows, before = was && new Map([...el.querySelectorAll('path[data-k]')].map(p => [p.dataset.k, p.getAttribute('d')]));
    // the land lies in a picture of its own and is painted again only when its light changes
    if (!el._land) { el.innerHTML = `<canvas style="position:absolute;inset:0;width:${w}px;height:${h}px;background:${t.bg}"></canvas><div></div>`; el._land = el.firstElementChild; }
    LAND.paint(el._land, C);
    el.lastElementChild.innerHTML = `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" xml:space="preserve" class="road-t" style="position:absolute;inset:0;display:block">${o.join('')}</svg>`;
    const frame = (el.parentElement ?? el).style; frame.setProperty('--kit-sb', t.headSoft); frame.setProperty('--kit-nav', t.nav); // clock, battery and home bar take the tone of the screen
    if (old && !calmly) {
      const fresh = rows.filter(r => { const p = old.find(q => q.id === r.id); return !p || !!p.hot?.all !== !!r.hot?.all; }); // new, or lit in another way: it stands in its seat at once
      // how far the words of a row slide: from the middle of its old sheet, so that a sheet that grows or shrinks on the way never cuts them. But never through a sheet that has just opened. There it gives way at once.
      const way = r => { const p = old.find(q => q.id === r.id), d = p ? p.y + p.h / 2 - r.y - r.h / 2 : 0; return fresh.includes(r) || fresh.some(f => d < 0 ? f.y < r.y : f.y > r.y) ? 0 : d; };
      for (const r of rows) if (old.some(q => q.id === r.id && (Math.abs(q.y - r.y) > .5 || fresh.includes(r))) && !way(r)) for (const k of [...before.keys()]) if (k.startsWith('b-' + r.id)) before.delete(k);
      slide(el, rows, way); morph(el, before); for (const r of rows) if (waking.has(r.id)) wake(el, r, C);
    }
    return el._hud = { C, rows, marks, links, seats: S, lead: m.lead, near: m.near, order: list.map(a => a.id) };
  }
  /* The car line. It starts at the rim of the dial and runs to the right edge. When rows on one side stand on the other side of the car, it goes round them:
     off the rim near the road, down (or up) the channel in a lane of its own, one bend of 10 dp, and out under the last row ahead. */
  function carLine(C, line, lane, rows) {
    const R = C.road, L = C.g.list, y = line.y, r = v => Math.round(v * 100) / 100, gap = line.word ? `H${r(L.x + 6)}M${r(L.x + 12 + fit(line.word, 20, 'label', 90).w + 8)} ${r(y)}` : '', x0 = R.cx + R.rim + 2;
    if (Math.abs(y - R.car) <= 1) return F().carline(C, { d: `M${r(x0)} ${r(y)}${gap}H${C.w}`, x0 });
    const s = Math.sign(y - R.car), x = Math.min(lane ?? 999, R.cx + R.rim - 6, lane ? 999 : R.cx + R.hw(R.car) + 6), a = 10;
    const dx = x - R.cx, ys = R.car + s * (Math.sqrt(R.rim ** 2 - dx ** 2) + 1), bend = `V${r(y - s * a)}Q${r(x)} ${r(y)} ${r(x + a)} ${r(y)}`, d = `M${r(x)} ${r(ys)}${bend}${gap}H${C.w}`;
    return F().carline(C, { d, x0: x, fill: s > 0 ? `M${r(x)} ${r(ys)}${bend}H${C.w}V${r(R.car)}H${r(x)}Z` : '' });
  }
  // Rows that got another seat slide there, once and short, their words cut off by their own sheet.
  function slide(el, rows, way) {
    for (const r of rows) { const dy = way(r); if (Math.abs(dy) > .5) el.querySelector(`[data-row="${r.id}"]`).animate([{ transform: `translateY(${dy}px)` }, { transform: 'none' }], { duration: 200, easing: 'cubic-bezier(.2,0,0,1)' }); }
  }
  // Sheets and marks run from their old outline to the new one, in the same time as the words. Same commands in both, only the figures differ (in Compose: lerp).
  function morph(el, before) {
    const kind = d => d.replace(/[^A-Za-z]/g, '');
    for (const p of el.querySelectorAll('path[data-k]')) {
      const a = before.get(p.dataset.k), b = p.getAttribute('d'); if (!a || a === b || kind(a) !== kind(b)) continue;
      p.animate([{ d: `path("${a}")` }, { d: `path("${b}")` }], { duration: 200, easing: 'cubic-bezier(.2,0,0,1)' });
    }
  }
  /* WAKING UP, 400 ms, once. The sheet has its full size on the first frame and does not move; every word stands and can be read, light on a sheet that is still 85 % dark.
     Then only light: 0 to 60 ms a flash at the mark on the road; 60 to 230 it runs along the nose and lights the sheet from left to right, words turn dark where the lacquer has come;
     220 to 400 the glow reaches the neighbors and the land. unlitOf = the sheet and its words before the light, over the finished ones, wiped away by a soft front. */
  function unlitOf(C, i, words) {
    const id = `${C.id}-un-${i.id}`, W = C.w + 90, q = 64;
    return `<linearGradient id="${id}g" x1="0" x2="1" y1="0" y2="0"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#fff"/></linearGradient>` +
      `<mask id="${id}" maskUnits="userSpaceOnUse" x="0" y="0" width="${C.w}" height="${C.h}"><g data-front="${i.id}"><rect x="0" y="0" width="${q}" height="${C.h}" fill="url(#${id}g)"/><rect x="${q - .5}" y="0" width="${W}" height="${C.h}" fill="#fff"/></g></mask>` +
      `<g data-unlit="${i.id}" clip-path="url(#${C.id}-cb-${i.id})"><g mask="url(#${id})" data-kit><path d="${F().sheet(C, i).d}" fill="${C.t.gap}" opacity="${i.lead ? .86 : .62}"/>${words}</g></g>`;
  }
  function wake(el, r, C) {
    const get = s => el.querySelector(`[data-${s}="${r.id}"]`), run = (e, frames, o) => e?.animate(frames, { easing: 'linear', fill: 'both', ...o }), x = r.mark?.ax ?? C.road.cx, first = Math.min(...r.texts.filter(q => q.a === 'start').map(q => q.x), r.sign?.x ?? 999, r.ring.cx - r.ring.D / 2); // where its first word or sign begins: the running light stops before it
    run(get('flash'), [{ opacity: .75 }, { opacity: 1, offset: .2 }, { opacity: 0 }], { duration: 230 });
    run(get('run'), [{ opacity: 0, transform: `translateX(${x - 30}px)` }, { opacity: 1, offset: .3 }, { opacity: 0, transform: `translateX(${Math.max(x, first - 28)}px)` }], { duration: 150, delay: 50 });
    run(get('front'), [{ transform: `translateX(${x - 60}px)` }, { transform: `translateX(${C.w + 4}px)` }], { duration: 175, delay: 60, easing: 'cubic-bezier(.35,0,.7,1)' });
    if (r.lead) for (const e of el.querySelectorAll('[data-ember]')) run(e, [{ opacity: 0 }, { opacity: 1 }], { duration: 180, delay: 220, easing: 'ease-out' });
  }
  // Rows that did not fit, counted by direction
  function moreLine(C, rest) {
    const L = C.g.list, y = L.y + L.h - 11, s = `+${rest.length} more`, o = [F().headText(C, put('label', s, L.x + 8, mid(y, 21), { z: 21, wd: TY.label.wd }))];
    counts(C, o, rest, L.x + 26 + width(s, 21, 'label'), y, 21, 160); return o.join('');
  }
  // Calm: the same instrument at rest. The word that counts is large; the light on the road says how far ten seconds reach.
  function calm(C, scene) {
    const L = C.g.list, R = C.road, f = F(), land = C.land, x = land ? L.x + 9 : L.x + 9, o = [], right = C.w - GAP.margin - 6, soft = { soft: true }, sound = scene.soundOff ? 'Sound off' : 'Sound on';
    if (land) { // the road he is on stands right of the car, on its line; what the app does, large, under it
      if (scene.road) o.push(f.fieldText(C, put('title', scene.road, x, R.car - 10, fit(scene.road, 28, 'title', L.w * .6))));
      const y = scene.road ? R.car + (R.bot - R.car) * .52 : R.car - 12, z = C.g.small ? 40 : 50; if (scene.deaf) return o.join('');
      o.push(f.fieldText(C, put('hero', 'Listening', x - 2, y, fit('Listening', z, 'hero', L.w - 20))), f.fieldText(C, put('label', sound, x, scene.road ? y + 32 : R.car + 31, { z: 22 }, 'start', soft)));
    } else {
      if (!scene.deaf) o.push(f.fieldText(C, put('hero', 'Listening', x - 2, R.car - 14, fit('Listening', SZ.calm, 'hero', L.w - 20))), f.fieldText(C, put('label', sound, x, R.car + 31, { z: 22 }, 'start', soft)));
      if (scene.road) o.push(f.fieldText(C, put('title', scene.road, right, R.car + 31, fit(scene.road, 22, 'title', L.w * .55), 'end')));
    }
    if (R.reachFt > 180) { const x1 = R.cx + R.hw(R.reach); o.push(f.reach(C, { x0: R.cx - R.hw(R.reach), x1: x1 + 9, y: R.reach, text: put('scale', '10 s ahead', x1 + 14, mid(R.reach, SZ.scale), { z: SZ.scale, wd: 84 }) })); }
    return o.join('');
  }
  // Parked, not listening: what is on, three ways to go on, and one bright key
  function parked(C, scene) {
    const L = C.g.list, R = C.road, f = F(), o = [], land = C.land, kh = land ? 62 : 74, gap = GAP.key, items = [['map', 'Map'], ['logs', 'Logs'], ['setup', 'Setup']], x = land ? L.x : L.x + 9,
      room = C.w - C.g.deck.mute.x - 6 - x, one = fit(scene.text ?? '', 21, 'body', room), lines = one.ok ? [scene.text ?? ''] : wrap(scene.text, 21, room), t1 = fit('Not listening', land ? 38 : 46, 'hero', room);
    let y = (land ? L.y + 14 : L.y + 96) + CAP * t1.z; o.push(f.fieldText(C, put('hero', 'Not listening', x - 2, y, t1))); y += 32;
    for (const s of lines) { o.push(f.fieldText(C, put('body', s, x, y, one.ok ? one : { z: 21, wd: TY.body.wd }, 'start', { soft: true }))); y += 26; }
    if (land) {
      const kw = (L.w - 2 * gap) / 3;
      items.forEach(([kind, s], i) => { const k = { x: L.x + i * (kw + gap), y: y + 6, w: kw, h: kh }, cy = k.y + kh / 2; o.push(f.key(C, { ...k, id: s, look: 'plain', icon: { kind, x: k.x + 16, y: cy - 16, z: 32, plain: true }, texts: [put('key', s, k.x + 62, mid(cy, 25), fit(s, 25, 'key', kw - 70))] })); });
      return o.join('');
    }
    // three sheets that open from the car as an alert opens from the road: they start on an arc 6 dp outside its rim
    const seam = GAP.row, y0 = R.car - kh * 1.5 - seam;
    items.forEach(([kind, s], i) => { const b = { id: s, k: i, x: L.x, y: y0 + i * (kh + seam), w: L.w, h: kh }, cy = b.y + kh / 2, ay = R.car + (i - 1) * 31;
      o.unshift(f.menu(C, { ...b, nose: { arc: { x: R.cx, y: R.car, r: R.rim + 6 }, y0: ay - 14.5, y1: ay + 14.5 }, icon: { kind, x: L.x + 20, y: cy - 16, z: 32 }, text: put('key', s, L.x + 66, mid(cy, 26), { z: 26 }) })); });
    return o.join('');
  }
  function wrap(s, z, max) {
    const l = [];
    for (const w of s.split(' ')) {
      const q = l.length ? l[l.length - 1] + ' ' + w : null; if (q && width(q, z, 'body') <= max) l[l.length - 1] = q; else l.push(w);
    }
    return l;
  }

  // words and signs let a touch through to the key or row below them
  const css = `font-family:${TH.font.family};font-variant-numeric:tabular-nums lining-nums;font-optical-sizing:auto;white-space:pre`;
  document.head.insertAdjacentHTML('beforeend', `<style>.road-t{${css}}.road-t text,.road-t g[color]{pointer-events:none}</style>`);
  return { draw, track, press, release, reset: key => { delete MEM[key]; }, forget: () => cache.clear() };
})();
