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
 * THE SEATS. The list is the road in coarse steps. The line with the little car stands level with the car on the road.
 * Three slots lie above it (ahead), two below it (beside, behind). The nearest alert ahead always sits right above the car.
 *   one alert                 a composition of its own, on its side of the car
 *   two or more               one composition. Rows are one slot high; a slot and a half while no more than two are ahead and one is not.
 *   more than fit             the rows fill the list from the top, and a plain line with a word takes the place of the car line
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
    if (zone(a) === 2) return known ? ['beside' + right] : ['beside', 'left or right'];
    return [a.rel + (zone(a) === 3 && known && 180 - Math.abs(a.bearing) > 15 ? right : '')];
  }

  const shortDir = a => zone(a) === 1 ? 'unknown' : direction(a)[0];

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

  // The trend: a sign and a word. The sign is read against the car (see FORMS.sign), so it means the same in every zone.
  function trend(a) {
    if (a.muted) return { way: 'mute', t: 'muted ' + a.muted };
    if (a.passed) return { way: 'out', hollow: true, t: 'passed' };
    if (a.fastClosing) return { fast: true, t: 'closing fast' };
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
    const m = GAP.margin, land = w > h, small = Math.min(w, h) < 380, lab = scene.edition === 'lab', g = { w, h, land, small };
    // keys next to each other; c = the four corners
    const strip = (x, y, h, list) => Object.fromEntries(list.map(([id, kw, gap, corners]) => { const k = { x, y, w: kw, h, corners }; x += kw + gap; return [id, k]; }));
    if (land) {
      const kw = small ? 122 : 146, bot = h - 15, x = m + kw + (small ? 6 : 8);
      g.mid = small ? 18 : 20; g.pin = 60; g.low = small ? 48 : 52;
      g.road = small ? { labL: x, cx: x + 66, hn: 29, hf: 3, plateW: 50, plateH: 56, zero: 9 }
        : { labL: x, cx: x + 74, hn: 32, hf: 3, plateW: 56, plateH: 62, zero: 12 };
      Object.assign(g.road, { top: 28, bot, pad: 9, hz: 25 });
      g.list = { x: g.road.cx + (small ? 47 : 51), y: 30, h: bot - 30 };
      g.head = { x: m, y: 30, w: kw, h: lab ? 98 : 80 };
      const y = g.head.y + g.head.h, stop = lab ? 58 : 60, row = lab ? 57 : small ? 58 : 62, save = lab ? 56 + GAP.key : 0;
      const mute = Math.min(100, h - m - y - stop - row - save - GAP.key - (lab ? 12 : 14)), all = Math.min(Math.round((kw - GAP.key) * .52), kw - GAP.key - 56),
        y2 = y + mute + GAP.key;
      g.deck = {
        mute: { x: m, y, w: kw, h: mute, corners: [26, 26, 14, 14] }, ...strip(m, y2, row, [['all', all, GAP.key, [10, 10, 10, 18]], ['menu', kw - all - GAP.key, 0, [10, 10, 18, 10]]]),
        save: { x: m, y: y2 + row + GAP.key, w: kw, h: 56, corners: [18, 18, 18, 18] }, stop: { x: m, y: h - m - stop, w: Math.round(kw * .72), h: stop, corners: [18, 18, 18, 18] },
        start: { x: m, y: h - m - 96, w: kw, h: 96, corners: [28, 28, 28, 28] },
      };
    } else {
      const kh = small ? 72 : 78, ky = h - 20 - kh, top = lab ? 100 : 80, bot = ky - 9, W = w - 2 * m;
      g.mid = small ? 24 : 28; g.pin = 110; g.low = small ? 76 : 105;
      g.road = small ? { labL: 9, cx: 75, hn: 28, hf: 3, plateW: 50, plateH: 66, zero: 15 } : { labL: 9, cx: 82, hn: 33, hf: 3, plateW: 56, plateH: 80, zero: 22 };
      Object.assign(g.road, { top, bot, pad: 12, hz: top - 3 });
      g.list = { x: g.road.cx + (small ? 45 : 50), y: top, h: bot - top };
      g.head = { x: m, y: 37, w: W, h: lab ? 58 : 38 };
      const stop = small ? 72 : 76, menu = small ? 56 : 58, all = small ? 56 : 62, far = small ? 9 : GAP.keyFar, last = small ? 13 : GAP.keyStop;
      g.deck = {
        ...strip(m, ky, kh, [
          ['mute', W - stop - menu - all - far - last - GAP.key, far, [30, 16, 16, 30]], ['all', all, GAP.key, [16, 10, 10, 16]],
          ['menu', menu, last, [10, 16, 16, 10]], ['stop', stop, 0, [20, 20, 20, 20]],
        ]),
        start: { x: m, y: ky, w: W, h: kh, corners: [30, 30, 30, 30] }, save: { x: w - m - 112, y: 38, w: 112, h: 56, corners: [20, 20, 20, 20] },
      };
    }
    g.list.w = w - m - g.list.x;
    g.road.chan = [g.road.cx + g.road.plateW / 2 + 10, g.list.x - 7]; // where links run up and down
    g.car = g.list.y + 3 * (g.list.h - g.mid - 3 * GAP.row) / 5 + 2 * GAP.row + g.mid / 2; // three slots above, two below
    if (scene.deaf) { // the plate takes room from the farthest end of the list; the car stays where it is
      const y = land ? 30 : lab ? 98 : 36, ph = land ? 40 : 52, end = land || lab ? y + ph + 6 : y + ph + 38;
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

  function track(scene, opt) {
    const now = opt.now ?? performance.now() / 1000, key = opt.key ?? scene.id, A = scene.alerts, here = Object.fromEntries(A.map(a => [a.id, a]));
    let m = MEM[key];
    if (!m || now < m.now || now - m.now > 5) m = MEM[key] = {
      order: [], at: {}, gone: {}, // who sits where, from the top, empty seats included; last known zone and distance; since when a seat is empty
      seen: {}, n: 0, turn: {}, off: new Set(), // who came first; since when two stand the wrong way round; passed ones without a seat
      lead: null, leadAt: -99, was: null, near: null, nearAt: -99, // the leader, since when, the one before; the nearest
      h: null, growAt: null, latch: null, done: null, // height of the rows; since when they could be higher; Mute: held target, last one muted
    };
    m.now = now;
    for (const a of A) { m.at[a.id] = { z: zone(a), d: place(a) }; m.seen[a.id] ??= m.n++; delete m.gone[a.id]; }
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
    for (const id of Object.keys(m.at)) if (!order.includes(id)) for (const list of [m.at, m.gone, m.seen]) delete list[id];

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
    const slot = (above - half - 2 * gap) / 3, tall = (above - half - gap) / 2, round = Math.min(tall, fit(above, na), fit(below, nb));
    if (!more && round >= g.pin) return { h: round, pinned: true, na, nu, nb };
    const line = na && nb && !nu ? g.mid - gap : 0;
    return { h: Math.min(slot >= g.pin ? slot : tall, (L.h - more - line - gap * (n - 1)) / n), pinned: false, line, na, nu, nb };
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
      const up = g.car - half - L.y, down = L.y + L.h - g.car - half, id = ids[0], h = Math.min(g.land ? 210 : 330, [up, 2 * Math.min(up, down), down, down][z(id)]);
      return { rows: [box(id, [g.car - half - h, g.car - h / 2, g.car + half, g.car + half][z(id)], h)], hero: true, pinned: true, line: z(id) === 1 ? null : { y: g.car }, more, passed };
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
      y1 = y0 + p.na * st; y2 = y1 + p.nu * st + p.line;
      if (p.line) line = { y: y2 - half, word: ZONES[z(ids[p.na])] };
    }
    const rows = ids.map((id, i) => box(id, i < p.na ? y0 + i * st : i < p.na + p.nu ? y1 + (i - p.na) * st : y2 + (i - p.na - p.nu) * st, h));
    return { rows: rows.filter(r => here[r.id]), pinned: p.pinned, line, more, passed };
  }

  // ================= 5. Measuring text =================
  let probe; const cache = new Map();
  function width(s, z, role, wd = TY[role].wd) {
    const k = `${s}|${z}|${role}|${wd}`; if (cache.has(k)) return cache.get(k);
    if (!probe) {
      const css = 'position:absolute;visibility:hidden;width:9px;height:9px;overflow:hidden';
      document.body.insertAdjacentHTML('beforeend', `<svg style="${css}" data-kit><text xml:space="preserve" class="road-t"></text></svg>`);
      probe = document.body.lastElementChild.firstElementChild;
    }
    Object.assign(probe.style, { fontSize: z + 'px', fontWeight: TY[role].wt, fontStretch: wd + '%', fontVariationSettings: `'opsz' ${Math.max(z, TY[role].op)}` });
    probe.textContent = s;
    const v = probe.getComputedTextLength(); cache.set(k, v); return v;
  }
  // Fits a text into max: first a narrower cut, then smaller, never under low. Returns { z, wd, w, ok }.
  function fit(s, z, role, max, low = 19) {
    const t = TY[role];
    for (let q = z; q >= low; q -= .5) for (let wd = t.wd; wd >= t.min; wd -= 2) { const w = width(s, q, role, wd); if (w <= max) return { z: q, wd, w, ok: true }; }
    return { z: low, wd: t.min, w: width(s, low, role, t.min), ok: false };
  }
  // Several texts on one line, [[role, text], ...]: narrower together, then smaller. sign = the room of a sign, as a share of the size. Returns { f: [{ z, wd, w }, ...], ok }.
  function share(list, z, max, sign = 0) {
    for (let q = z; ; q -= .5) for (const k of [0, .25, .5, .75, 1]) {
      const f = list.map(([role, s]) => { const t = TY[role], wd = t.wd - (t.wd - t.min) * k; return { z: q, wd, w: width(s, q, role, wd) }; }),
        ok = q * sign + sum(f, x => x.w) + 8 * (list.length - 1) <= max;
      if (ok || (q <= 19 && k === 1)) return { f, ok };
    }
  }
  const put = (role, s, x, y, f, a = 'start', more) => ({ role, s, x, y, z: f.z, wd: f.wd, a, ...more });
  const mid = (y, z) => y + z * CAP / 2; // the base line of a text whose middle is at y

  // The number with its unit, as large as wanted and possible. Returns { z, w, items(x, base) }.
  function numberFit(a, z, max, { unit = true, hollow = false } = {}) {
    const n = number(a), role = n.unit === 'mi' ? 'mile' : 'unit', [share, least] = SZ.unit[n.unit] ?? SZ.unit.ft, u = unit && n.unit;
    const uz = q => Math.max(least, Math.round(q * (n.r8 ? 0 : share))), gap = q => q * .045 + 3, uwd = wd => Math.min(TY[role].wd, wd + 24);
    const w = (q, wd) => (n.pre ? width(n.pre, q, 'tilde', wd) : 0) + width(n.n, q, 'num', wd) + (u ? gap(q) + width(u, uz(q), role, uwd(wd)) : 0);
    let q = z, wd = TY.num.min;
    search: for (; q >= 28; q--) for (wd = TY.num.wd; wd >= TY.num.min; wd -= 2) if (w(q, wd) <= max) break search;
    q = Math.max(q, 28); wd = Math.max(wd, TY.num.min);
    return { z: q, w: w(q, wd), items: (x, base) => {
      const out = []; let p = x;
      if (n.pre) { out.push(put('tilde', n.pre, p, base, { z: q, wd }, 'start', { hollow })); p += width(n.pre, q, 'tilde', wd); }
      out.push(put('num', n.n, p, base, { z: q, wd }, 'start', { hollow })); p += width(n.n, q, 'num', wd);
      if (u) out.push(put(role, u, p + gap(q), base, { z: uz(q), wd: uwd(wd) }));
      return out;
    } };
  }

  // ================= 6. The road and its marks =================
  const AHEAD = [[31680, '6 mi'], [10560, '2 mi'], [2640, '½ mi'], [1000, '1,000'], [300, '300'], [100, '100 ft']],
    BEHIND = [[100, '100 ft'], [300, '300'], [1000, '1,000'], [2640, '½ mi']];
  const TICKS = [21120, 5280, 500, 200], TICKS_BEHIND = [200, 500];
  /* One fixed logarithmic scale for everybody, alike in front and behind. It only depends on the size of the screen. The last 100 ft before the car are even steps. */
  function roadOf(g) {
    const r = g.road, car = g.car, near = car - r.plateH / 2 - 3, far = car + r.plateH / 2 + 3, z = r.zero, top = Math.max(g.cut ?? 0, r.top);
    const k = Math.min((near - z - r.pad - r.top) / Math.log10(316.8), (r.bot - r.pad - far - z) / Math.log10(26.4)),
      len = ft => ft <= 100 ? z * ft / 100 : z + k * Math.log10(ft / 100);
    const up = ft => clamp(near - len(ft), top + 6, near - 4), down = ft => clamp(far + len(ft), far + 4, r.bot - 6), seen = y => y > top + 9;
    const deep = near - r.hz, hw = y => y >= near ? r.hn : r.hn * 1.36 * Math.max(0, y - r.hz) / (Math.max(0, y - r.hz) + .36 * deep); // like a real road: it runs out at the horizon
    const label = (y, s) => { const x = r.cx - hw(y) - 6; return { y, label: put('scale', s, x, mid(y, SZ.scale), fit(s, SZ.scale, 'scale', x - r.labL), 'end') }; }; // the figures walk along the edge of the road
    const lines = [...AHEAD.map(([ft, s]) => [near - len(ft), s]).filter(([y]) => seen(y)), ...BEHIND.map(([ft, s]) => [far + len(ft), s])].map(([y, s]) => label(y, s));
    const ticks = [...TICKS.map(ft => near - len(ft)).filter(seen), ...TICKS_BEHIND.map(ft => far + len(ft))];
    return { ...r, top, car, near, far, up, down, hw, lines, ticks };
  }
  // The lines of the scale run on where no row stands: above the first row and below the last
  function fieldOf(C, S) {
    const R = C.road, L = C.g.list, a = S.rows[0], b = S.rows[S.rows.length - 1], free = y => !a || y < a.y - 9 || (y > b.y + b.h + 9 && !S.more.length);
    const lines = [...R.lines.map(l => ({ y: l.y, main: true })), ...R.ticks.map(y => ({ y, main: false }))].filter(l => free(l.y));
    for (const l of lines) l.far = Math.min(1, Math.abs(l.y - R.car) / (R.car - R.top));
    return { x0: R.cx, x1: L.x + L.w, lines };
  }

  // The bearing from straight ahead, or from straight behind. Right is positive.
  const offAxis = a => a.bearing == null ? null : zone(a) === 3 ? (a.bearing > 0 ? 180 - a.bearing : -180 - a.bearing) : a.bearing;
  // Where a bearing lies across the road: the middle up to 5 degrees, the curb at 45. Small angles move it more, or nobody would see them.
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
        return { ...k, form: 'bar', y: y(a.ft), w, h, x: R.cx + lane(b ?? 0) * (hw - w / 2) + (Math.abs(b) > 45 ? Math.sign(b) * 6 : 0) };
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
    // The hollow piece of unknown direction lies on top, and is narrower where a slab lies under it.
    for (const q of only('around')) for (const p of q.parts) p.f = slabs.some(s => s.half === p.half && s.y0 < p.y1 && s.y1 > p.y0) ? .5 : .93;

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
    // Round the car: brackets of what is beside share its height. What is unknown stands outside them.
    const bs = only('beside'), H = R.plateH - 4, bh = H / Math.max(1, bs.length), x = R.plateW / 2 + 3.5;
    bs.forEach((b, i) => {
      const q = bs.length > 1 ? 1.5 : bh * .1, y0 = R.car - H / 2 + i * bh + q, y1 = y0 + bh - 2 * q;
      Object.assign(b, { x, y0, y1, ax: R.cx + x + 4, ay: (y0 + y1) / 2 });
    });
    const ar = out.filter(q => q.half === 'both');
    ar.forEach((q, i) => { q.x = x + (bs.length ? 9 : 2) + i * 5; q.y0 = R.near - 4 - i * 5; q.y1 = R.far + 4 + i * 5; q.ax = R.cx + q.x + 2; q.ay = R.car + (i - (ar.length - 1) / 2) * 14; });
    return out;
  }

  // Closing fast: the stretch between the mark and the car, after the last slab that lies on it
  function closingOf(R, q, marks) {
    const up = q.half === 'behind', ends = marks.filter(p => p.form === 'slab' && p.half === q.half).map(p => up ? p.y0 : p.y1);
    return up ? { from: Math.min(q.y ?? q.y0, ...ends), to: R.far, up } : { from: Math.max(q.y ?? q.y1, ...ends), to: R.near, up };
  }

  // ================= 7. Links =================
  /* The rows stand in the order of the road, so links never have to cross. Straight where the row reaches the height of its mark, else with one
     vertical piece in its own channel: of those that go down the lower ones turn off first, of those that go up the upper ones. */
  function linksOf(C, marks, rows, crowded) {
    const R = C.road, [c0, c1] = R.chan, L = marks.map((m, i) => ({ m, r: rows[i] }));
    // A lit curb is a mark over its whole length: its link starts level with the row, but between its neighbors.
    L.forEach(({ m, r }, i) => {
      if (m.form !== 'edge' || m.half === 'both') return;
      const [a, b] = m.half === 'ahead' ? [R.top + 8, R.near - 6] : [R.far + 6, R.bot - 8], same = q => q.m.half === m.half;
      const lo = Math.max(a, ...L.slice(0, i).filter(q => same(q) && q.m.ay != null).map(q => q.m.ay + 10)),
        hi = Math.max(lo, Math.min(b, ...L.slice(i + 1).filter(q => same(q) && q.m.form !== 'edge').map(q => q.m.ay - 10)));
      m.ay = clamp(r.y + r.h / 2, lo, hi); m.ax = R.cx + R.hw(m.ay) - m.n * 8 + 2;
    });
    // So is a slab. While two rows wait to change seats, its link leaves it a little higher or lower, so that none has to cross.
    L.forEach(({ m }, i) => {
      const p = L[i - 1]?.m, n = L[i + 1]?.m; if (m.form !== 'slab') return;
      const y = p?.half === m.half && m.ay < p.ay + 10 ? p.ay + 10 : n?.half === m.half && n.form === 'bar' && m.ay > n.ay - 10 ? n.ay - 10 : m.ay;
      if (y !== m.ay) { m.ay = clamp(y, m.y0 + 3, m.y1 - 3); m.ax = R.cx + m.f1 * R.hw(m.ay) + 1; }
    });
    const out = L.map(({ m, r }) => {
      let y1 = clamp(m.ay, r.y + 9, r.y + r.h - 9); const dy = y1 - m.ay; // clear of the rounded corner
      if (Math.abs(dy) < 3) y1 = m.ay; else if (Math.abs(dy) < 12) y1 = m.ay + 12 * Math.sign(dy); // a smaller step would look like a mistake
      return { id: m.id, x0: m.ax, y0: m.ay, x1: r.x + 6, y1, lead: m.lead, quiet: m.quiet, dash: m.faint, level: 0 };
    });
    if (crowded) return out.map(l => l.lead ? { ...l, cx: c1 - 4 } : { ...l, stubs: [{ ...l, x1: Math.max(l.x0 + 5, R.cx + R.hn + 5), y: l.y0 }, { ...l, x0: C.g.list.x - 7, y: l.y1 }] });
    const dir = l => Math.sign(l.y1 - l.y0);
    for (let i = out.length - 1; i >= 0; i--) { const l = out[i], n = out[i + 1]; if (dir(l) > 0 && n && dir(n) > 0 && n.y0 - 6 < l.y1) l.level = n.level + 1; }
    out.forEach((l, i) => { const p = out[i - 1]; if (dir(l) < 0 && p && dir(p) < 0 && l.y1 < p.y0 + 6) l.level = p.level + 1; });
    const top = Math.max(1, ...out.map(l => l.level)), step = Math.min(8, (c1 - c0) / top);
    for (const l of out) l.cx = Math.max(c0, l.x0 + 6) + l.level * step;
    return out;
  }

  // ================= 8. Rows =================
  /* The seats of a row: ring with the direction, name with one small seat at its end (strength, or 'nearest'), number, trend, certainty.
     Upright: rowHero (one alert), rowSide (all others), rowLow (small phone, five alerts). Sideways: rowPanel (one alert), rowWide (all others).
     Each returns { x, y, w, h, id, lead, quiet, mode, texts: [], ring, sign, stair, strength, chip, undo, fast }: FORMS.* draw them. */
  const rowItem = (C, a, b, mode) => ({ ...b, id: a.id, mode, lead: a.id === C.lead && !quiet(a), quiet: quiet(a), near: a.id === C.near, texts: [] });
  const sizeOf = (i, S) => i.quiet ? S.quiet : i.lead ? S.lead : S.other;

  function ringOf(a, cx, cy, D) {
    const z = zone(a), side = /right/.test(a.rel) ? 45 : /left/.test(a.rel) ? -45 : null, known = a.bearing != null && (a.bearingUnc ?? 0) <= 15;
    const arcs = z === 1 ? [] : a.bearing != null ? [[a.bearing, a.bearingUnc]] : z === 2 ? [[90, 30], [-90, 30]] : [[z === 3 ? 180 : side ?? 0, a.bearingUnc ?? (side == null ? 55 : 37.5)]];
    const lean = known ? Math.sin(a.bearing * Math.PI / 180) * D * .05 : 0; // ring and pointer together stand in the middle
    return { cx: cx - lean, cy, D, kind: a.kind, solid: a.confidence === 'high' && !quiet(a) && !silent(a), dashed: z === 1, point: known ? a.bearing : null, arcs, faint: silent(a) };
  }
  // One text in a row: as large as z, not wider than max
  const write = (i, role, s, x, base, z, max, a) => i.texts.push(put(role, s, x, base, fit(s, z, role, max), a));
  const signAt = (t, x, base, z) => t.way ? { x, y: base - z * CAP / 2, z: z * .9, way: t.way, hollow: t.hollow } : null;
  // Trend as sign and word, alone on its line
  function trendLine(i, a, x, base, max, z) {
    const t = trend(a), sx = t.way ? z * 1.22 : 0, f = fit(t.t, z, 'trend', max - sx);
    if (!t.t) return; i.sign = signAt(t, x, base, f.z); i.texts.push(put('trend', t.t, x + f.z * (t.way ? 1.22 : 0), base, f));
  }
  // Trend at the left, a second text at the right end of the same line
  function twoOnLine(i, a, s, x, base, max, z) {
    const t = trend(a), word = t.fast ? 'fast' : t.t;
    if (!word) { write(i, 'sure', s, x, base, z, max); return; }
    const { f: [p, q] } = share([['trend', word], ['sure', s]], z, max, t.way ? 1.2 : 0);
    i.sign = signAt(t, x, base, p.z); i.texts.push(put('trend', word, x + (t.way ? p.z * 1.2 : 0), base, p), put('sure', s, x + max, base, q, 'end'));
  }
  // The certainty alone on its line; long = in more words, if they fit
  function sureLine(i, a, x, base, max, z, long) {
    const l = long && fit(certainty(a, true), z, 'sure', max, z * .92);
    if (l?.ok) i.texts.push(put('sure', certainty(a, true), x, base, l)); else write(i, 'sure', certainty(a), x, base, z, max);
  }
  // The small seat at the end of a line: 'nearest' when another one leads, else the strength. Returns the room it takes.
  function smallSeat(i, a, right, base, room, small) {
    if (i.near && !i.lead) {
      const w = width('nearest', 19, 'chip') + 12, h = 21;
      i.chip = { x: right - w, y: base - 19 * CAP / 2 - h / 2 - .5, w, h, label: put('chip', 'nearest', right - w / 2, base - .5, { z: 19, wd: TY.chip.wd }, 'middle') };
      return w + 7;
    }
    if (a.strength == null || silent(a) || a.muted || a.kind === 'r8' || room < 30) return 0;
    i.stair = { x: right - 28, y: base, w: 28, h: small ? 14 : 16, n: a.strength }; return 36;
  }
  function nameLine(i, a, x, base, max, z) {
    const s = rowName(a), free = max - fit(s, z, 'name', max).w - 8,
      seat = smallSeat(i, a, x + max, base, free < 30 && fit(s, z, 'name', max - 36, 20).ok ? 30 : free);
    write(i, 'name', s, x, base, z, max - seat);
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
  // Gone quiet: how long ago is the largest text, the old value comes second and hollow
  function silentLines(i, a, x, top, bot, max, [z1, z2]) {
    const f = fit(heard(a), z1, 'trend', max, 24), h = CAP * (f.z + z2) + 15, y2 = (top + bot + h) / 2; // the old value's line
    i.texts.push(put('trend', heard(a), x, y2 - CAP * z2 - 15, f));
    if (none(a)) return;
    const n = numberFit(a, z2, max * (a.coarse ? .5 : .62), { hollow: true }), room = max - n.w - 9, was = 'was ' + certainty(a),
      s = fit(was, 20, 'sure', room).ok ? was : certainty(a);
    i.texts.push(...n.items(x, y2), put('sure', s, x + max, y2, fit(s, 20, 'sure', room), 'end'));
  }
  // The number in its room between two heights
  function numberIn(i, a, x, top, bot, max, z, opt) {
    const n = number(a);
    if (n.word && n.n.includes(' ')) { const f = fit(n.n, Math.min(z, 58), 'num', max, 28); i.texts.push(put('num', n.n, x, mid((top + bot) / 2, f.z), f)); return; }
    const f = numberFit(a, Math.min(z, (bot - top) / CAP), max, opt); i.texts.push(...f.items(x - f.z * .02, mid((top + bot) / 2, f.z)));
    return f;
  }

  // One alert, upright: ring and name on top, the number under them over the whole width
  function rowHero(C, a, b) {
    const i = rowItem(C, a, b, 'hero'), S = SZ.hero, tight = b.h < 300, p = tight ? 12 : 16, D = tight ? 98 : S.ring, x = b.x + 15, t = trend(a);
    let right = b.x + b.w - 13;
    if (t.fast) { i.fast = { x: right - 25, y: b.y + 14, w: 26, h: b.h - 28 }; right -= 34; }
    const max = right - x, bot = b.y + b.h - p - 2, y2 = bot - CAP * S.sure - (tight ? 12 : 17), head = b.y + p + D;
    i.ring = ringOf(a, x + D / 2 - 5, b.y + p + D / 2, D);
    // name in one or two lines, then the direction
    const tx = x + D + 6, tw = right - tx, s = rowName(a), one = fit(s, S.name, 'name', tw, S.name), words = one.ok && one.wd >= 52 ? [s] : s.split(' '), dir = direction(a),
      ln = S.name * 1.1, ld = S.dir * 1.12;
    let y = b.y + p + D / 2 - ((words.length - 1) * ln + dir.length * ld) / 2 + CAP * S.name / 2;
    for (const w of words) { write(i, 'name', w, tx, y, S.name, tw); y += ln; }
    y += ld - ln; for (const d of dir) { write(i, 'dir', d, tx, y, S.dir, tw); y += ld; }
    if (silent(a)) { silentLines(i, a, x, head, b.y + b.h - p, max, SZ.silent.hero); return i; }
    sureLine(i, a, x, bot, max, S.sure, true);
    if (height(a)) write(i, 'sure', height(a), right, bot, S.sure, max * .5, 'end');
    const st = a.strength != null && !a.muted && a.kind !== 'r8' ? 62 : 0; trendLine(i, a, x, y2, max - st, S.trend);
    if (st) i.stair = { x: right - 52, y: y2, w: 52, h: 24, n: a.strength };
    let floor = y2 - CAP * S.trend - 12; if (a.kind === 'r8') { strengthBar(i, a, x, floor - 20, max, 18); floor -= 30; }
    const un = a.muted ? undoAt(i, right, (head + floor) / 2 + 4, 66, 60) : 0;
    numberIn(i, a, x, head + 8, floor, max - un, sizeOf(i, S));
    return i;
  }

  // Two or more, upright. In a tall row trend and certainty have a line each; in a slot they share one, if they fit.
  function rowSide(C, a, b) {
    const tall = b.h >= 180, narrow = b.w < 260, i = rowItem(C, a, b, tall ? 'tall' : 'slot'), S = SZ[i.mode], py = tall ? 17 : narrow ? 8 : b.h > 125 ? 12 : b.h < 116 ? 8 : 9,
      t = trend(a), n = number(a);
    const rc = narrow ? 62 : 74, tx = b.x + 9 + rc + 7, bot = b.y + b.h - py - 1; let right = b.x + b.w - 11;
    if (t.fast) { i.fast = { x: right - 14, y: b.y + 11, w: 17, h: b.h - 22 }; right -= 18; }
    // a band needs the whole width for its two numbers: its unit leads the certainty
    const bare = n.band, sure = (bare ? n.unit + ', ' : '') + certainty(a), up = height(a);
    // y2 = the trend's line
    const max = right - tx, two = tall || (b.h >= 118 && !share([['trend', t.fast ? 'fast' : t.t], ['sure', up ?? sure]], S.trend, max, t.way ? 1.2 : 0).ok),
      y1 = b.y + py + CAP * S.name, zf = two && !tall ? 20 : S.trend, lead = two ? CAP * S.sure + (tall ? 15 : 7) : 0, y2 = bot - lead;
    // ring and direction: the words stand level with the facts
    const dir = tall || zone(a) === 1 ? direction(a) : direction(a).slice(0, 1), dy = two ? (tall ? lead : S.dir) : S.dir * 1.02,
      last = tall && dir.length < 2 ? y2 : bot, base = last - (dir.length - 1) * dy, top = base - CAP * S.dir - 5, D = Math.min(S.ring, rc + 9, top - b.y - 4);
    dir.forEach((d, k) => write(i, 'dir', d, b.x + 9 + rc / 2, base + k * dy, S.dir, rc - 1, 'middle'));
    i.ring = ringOf(a, b.x + 9 + rc / 2, tall ? Math.max(b.y + D / 2 + 8, (y1 + y2 - CAP * S.trend) / 2) : (b.y + 5 + top) / 2 + 1, D);
    nameLine(i, a, tx, y1, max, S.name);
    if (silent(a)) { silentLines(i, a, tx, y1 + 4, bot + 4, max, SZ.silent[i.mode]); return i; }
    // the facts
    const fast2 = t.fast && !two && b.h > 125; let floor; // 'closing fast' takes a line of its own; in a low row the chevrons say the first half
    if (two || fast2) {
      const y = fast2 ? bot - CAP * 20 - 6 : y2, z = fast2 ? 20 : zf; trendLine(i, a, tx, y, up ? max * .52 : max, z);
      write(i, 'sure', sure, tx, bot, fast2 ? 20 : two && !tall ? 20 : S.sure, max);
      if (up) write(i, 'sure', up, tx + max, y, S.sure, max * .45, 'end'); floor = y - CAP * z;
    }
    else { twoOnLine(i, a, up ?? sure, tx, bot, max, S.trend); floor = bot - CAP * S.trend; }
    if (a.kind === 'r8') { const h = tall ? 18 : 13, g = tall ? 14 : 9; strengthBar(i, a, tx, floor - g - h, max, h); floor -= g + h; }
    const g = tall ? 12 : fast2 || two ? 4.5 : b.h > 125 ? 8 : 6, un = a.muted ? undoAt(i, right, (y1 + floor) / 2, 62, Math.min(58, floor - y1 - 6)) : 0,
      z = Math.min(sizeOf(i, S), n.r8 && !tall ? 56 : 999);
    const own = up && !two ? width(sure, S.sure, 'sure') + 9 : 0, f = numberIn(i, a, tx, y1 + g, floor - g, max - un - own, z, { unit: !bare });
    // an aircraft says its height below, so the certainty stands beside the number
    if (own) i.texts.push(put('sure', sure, tx + max, mid((y1 + floor) / 2, f.z), { z: S.sure, wd: TY.sure.wd }, 'end'));
    return i;
  }

  // Small phone with four or five alerts: name | number and trend | direction and certainty. The word of the trend goes first when there is no room, its sign stays.
  function rowLow(C, a, b) {
    const i = rowItem(C, a, b, 'low'), S = SZ.low, D = Math.min(b.h - 14, S.ring), tx = b.x + 6 + D + 7, right = b.x + b.w - 8, max = right - tx,
      bot = b.y + b.h - 9, y1 = b.y + 9 + CAP * S.name, t = trend(a), n = number(a);
    i.ring = ringOf(a, b.x + 6 + D / 2, b.y + b.h / 2, D);
    nameLine(i, a, tx, y1, max, S.name);
    const dir = shortDir(a), sure = silent(a) ? heard(a) : (n.band ? n.unit + ', ' : '') + certainty(a), z = 19,
      line = share([['dir', dir], ['sure', sure]], z, max);
    if (line.ok) i.texts.push(put('dir', dir, tx, bot, line.f[0]), put('sure', sure, right, bot, line.f[1], 'end'));
    else write(i, 'sure', sure, tx, bot, z, max);
    const floor = bot - CAP * z, room = (floor - y1 - 10) / CAP, cy = (y1 + floor) / 2, un = a.muted ? undoAt(i, right, cy + 2, 58, 56) : 0,
      sw = un || !t.way ? 0 : 22, zn = Math.min(sizeOf(i, S), room);
    // the longest word of the trend that leaves the number 31 dp, or its sign alone
    const tries = (un ? [''] : [t.fast ? 'fast' : t.t, t.short ?? '', '']).map(s => {
      const w = s ? fit(s, 19, 'trend', max * .45) : { w: 0 }, room = max - un - sw - (s ? w.w + 8 : 6);
      return { s, w, n: numberFit(a, zn, room, { hollow: silent(a), unit: !n.band }) };
    });
    const { s, w, n: f } = tries.find(q => q.n.z >= Math.min(zn, 31)) ?? tries[tries.length - 1], base = mid(cy, f.z);
    i.texts.push(...f.items(tx - 1, base)); if (s) i.texts.push(put('trend', s, right, base, w, 'end')); if (sw) i.sign = signAt(t, right - w.w - 20, base, 19);
    return i;
  }

  // One alert, sideways: ring with the direction | the number | name, trend, certainty. On a small phone the number stands between name and facts.
  function rowPanel(C, a, b) {
    const i = rowItem(C, a, b, 'panel'), S = SZ.panel, dir = direction(a), ld = S.dir * 1.1, wide = b.w > 480,
      D = Math.min(b.h - dir.length * ld - 22, wide ? S.ring : 100), x = b.x + 14, tx = x + D + (wide ? 18 : 14), t = trend(a), cy = b.y + b.h / 2,
      top = cy - (D + dir.length * ld) / 2;
    let right = b.x + b.w - 14;
    if (t.fast) { i.fast = { x: right - 25, y: b.y + 14, w: 26, h: b.h - 28 }; right -= 36; }
    i.ring = ringOf(a, x + D / 2, top + D / 2, D);
    dir.forEach((d, k) => write(i, 'dir', d, x + D / 2, top + D + 4 + CAP * S.dir + k * ld, S.dir, D + 16, 'middle'));
    if (!wide) {
      const max = right - tx, y1 = b.y + 16 + CAP * 23, bot = b.y + b.h - 17, r8 = a.kind === 'r8' ? 24 : 0, un = a.muted ? undoAt(i, right, cy, 64, 58) : 0;
      nameLine(i, a, tx, y1, max, 23);
      if (silent(a)) { silentLines(i, a, tx, y1, bot, max, SZ.silent.hero); return i; }
      twoOnLine(i, a, certainty(a), tx, bot, max, 25); if (r8) strengthBar(i, a, tx, bot - 46, max, 16);
      numberIn(i, a, tx, y1 + 12, bot - 30 - r8, max - un, i.quiet ? 80 : 110); return i;
    }
    const wc = 212, cx = right - wc, max = cx - tx - 16, zs = [S.name, silent(a) ? 27 : S.trend, S.sure], g = Math.min(28, (b.h - 36 - CAP * sum(zs, z => z)) / 2),
      y1 = cy - (CAP * sum(zs, z => z) + 2 * g) / 2 + CAP * zs[0], y2 = y1 + g + CAP * zs[1], y3 = y2 + g + CAP * zs[2];
    write(i, 'name', rowName(a), cx, y1, zs[0], wc);
    if (silent(a)) {
      const was = none(a) ? '' : 'was ' + certainty(a);
      i.texts.push(put('trend', heard(a), cx, y2, fit(heard(a), zs[1], 'trend', wc)), put('sure', was, cx, y3, fit(was, zs[2], 'sure', wc)));
      numberIn(i, a, tx, b.y + 20, b.y + b.h - 20, max, 72, { hollow: true }); return i;
    }
    trendLine(i, a, cx, y2, wc, zs[1]);
    const up = height(a), st = a.strength != null && a.kind !== 'r8' && !a.muted ? 56 : 0; if (st) i.stair = { x: right - 46, y: y3, w: 46, h: 19, n: a.strength };
    sureLine(i, a, cx, y3, up ? wc * .4 : wc - st, zs[2]); if (up) write(i, 'sure', up, right, y3, zs[2], wc * .55, 'end');
    const un = a.muted ? undoAt(i, tx + max, cy, 68, 60) : 0, n = number(a); let floor = b.y + b.h - 16;
    if (a.kind === 'r8') { strengthBar(i, a, tx, floor - 26, max, 20); floor -= 34; }
    if (n.word && n.n.includes(' ')) n.n.split(' ').forEach((s, k) => { const f = fit(s, 56, 'num', max); i.texts.push(put('num', s, tx, cy + (k ? 9 + CAP * f.z : -9), f)); });
    else numberIn(i, a, tx, b.y + 16, floor, max - un, sizeOf(i, S));
    return i;
  }

  // Two or more, sideways: ring | number | name over direction | trend over certainty. Every column has one fixed place on the screen.
  function rowWide(C, a, b) {
    const big = b.w >= 480, tall = b.h >= 72, i = rowItem(C, a, b, tall ? 'wideTall' : 'wide'), S = SZ[big ? i.mode : 'wide'], t = trend(a), cy = b.y + b.h / 2,
      rc = big ? 80 : 58, D = Math.min(b.h - 6, S.ring, rc + 4), nx = b.x + 8 + rc + 8, nw = big ? 200 : 124, ax = nx + nw + (big ? 14 : 9), n = number(a);
    let right = b.x + b.w - 11; i.ring = ringOf(a, b.x + 8 + rc / 2, cy, D);
    if (t.fast) { i.fast = { x: right - 17, y: b.y + 7, w: 18, h: b.h - 14 }; right -= 25; }
    const un = a.muted ? undoAt(i, big ? nx + nw : right, cy, 62, Math.min(58, b.h - 8)) : 0,
      sure = silent(a) ? 'was ' + certainty(a) : (n.band && !big ? n.unit + ', ' : '') + certainty(a);
    if (silent(a)) numberIn(i, a, nx, b.y + 6, b.y + b.h - 6, nw, 40, { hollow: true });
    else numberIn(i, a, nx, b.y + 4, b.y + b.h - 4, nw - (big ? un : 0), Math.min(sizeOf(i, S), (b.h - 14) / CAP), { unit: big || !n.band });
    const lines = big || !tall ? 2 : 3, z = big ? S.name : 20, h = CAP * z, g = Math.min(big ? 20 : 13, (b.h - lines * h) / (lines + 1)),
      y = k => cy - (lines * h + (lines - 1) * g) / 2 + h + k * (h + g);
    if (big) {
      const aw = 160, bx = ax + aw + 14, bw = right - bx, dir = direction(a), seat = a.kind === 'r8' ? 0 : smallSeat(i, a, ax + aw, y(1), 40);
      write(i, 'name', rowName(a), ax, y(0), z, aw);
      const all = fit(dir.join(' '), S.dir, 'dir', aw - seat), d = zone(a) === 1 || all.ok ? dir.join(' ') : dir[0], f = fit(d, S.dir, 'dir', aw - seat);
      i.texts.push(put('dir', d, ax, y(1), f));
      if (a.kind === 'r8') strengthBar(i, a, ax + f.w + 10, y(1) - h / 2 - 7, aw - f.w - 10, 14);
      if (silent(a)) write(i, 'trend', heard(a), bx, y(0), S.trend, bw); else trendLine(i, a, bx, y(0), bw, S.trend);
      const s = height(a) ? `${sure}, ${height(a)}` : sure; write(i, 'sure', s, bx, y(1), S.sure, bw);
      return i;
    }
    const max = right - un - ax, dir = shortDir(a);
    if (lines === 3) { // name | trend and direction | certainty and the small seat
      write(i, 'name', rowName(a), ax, y(0), z + 1, max);
      const seat = un ? 0 : smallSeat(i, a, right, y(2), 40, true); write(i, 'sure', sure, ax, y(2), z, max - seat);
      if (un || silent(a)) {
        if (un) trendLine(i, a, ax, y(1), max, z); else write(i, 'trend', heard(a), ax, y(1), z, max);
        return i;
      }
      const f = fit(dir, z, 'dir', max * .48); i.texts.push(put('dir', dir, right, y(1), f, 'end')); trendLine(i, a, ax, y(1), max - f.w - 8, z); return i;
    }
    // two lines: name and direction | trend and certainty
    if (un) write(i, 'name', rowName(a), ax, y(0), z, max);
    else {
      const { f: [p, q] } = share([['name', rowName(a)], ['dir', dir]], z, max);
      i.texts.push(put('name', rowName(a), ax, y(0), p), put('dir', dir, right, y(0), q, 'end'));
    }
    if (un) trendLine(i, a, ax, y(1), max, z); else if (silent(a)) write(i, 'trend', heard(a), ax, y(1), z, max);
    else twoOnLine(i, a, height(a) ? 'exact' : sure, ax, y(1), max, z);
    return i;
  }
  const rowOf = (C, a, b, hero) => (C.land ? (hero ? rowPanel : rowWide) : hero ? rowHero : b.h >= (b.w < 260 ? 116 : 96) ? rowSide : rowLow)(C, a, b);

  // ================= 9. Head line =================
  // How many are which way. Returns where it ends.
  function counts(C, o, list, x, cy, z, max) {
    const f = F(), kinds = [0, 1, 2, 3].map(k => [ZONES[k], list.filter(a => zone(a) === k).length]).filter(([, v]) => v),
      sw = k => z * (k === 'beside' ? .98 : .78), sp = kinds.length > 3 ? 9 : 13;
    while (z > 20 && sum(kinds, ([k, v]) => sw(k) + 5 + width(String(v), z, 'title') + sp) - sp > max) z--;
    for (const [k, v] of kinds) {
      o.push(f.count(C, { x, y: cy, z: z * .78, way: k }), f.headText(C, put('title', String(v), x + sw(k) + 5, mid(cy, z), { z, wd: TY.title.wd })));
      x += sw(k) + 5 + sp + width(String(v), z, 'title');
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
      o.push(f.plate(C, { x: H.x, y: cy - 15, w, h: 30, texts })); return w;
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
      const x = live.length ? counts(C, o, live, H.x, y, 24, H.w) : H.x; if (!live.length && !scene.deaf) listening(H.x, y, H.w);
      if (lab && rest) say(fit(rest, 20, 'label', right - x).ok ? rest : `+${nm + np}`, right, y, 20, right - x, 'end', 'label');
      else if (rest) say(rest, H.x, y + (sound ? 22 : 26), 20, H.w, 'start', 'label');
      if (sound) soundOff(H.x, H.y + H.h - 18, H.w, 26);
      return o.join('');
    }
    let cy = H.y + H.h / 2, end = right;
    if (lab) { // the first line: what this edition adds. Save signals has its fixed place at the right.
      const w = labPlate(H.y + 15) + 10, q = say(r8, H.x + w, H.y + 15, 20, 82, 'start', 'label'); end = right - 120; cy = H.y + 46;
      if (sound) soundOff(H.x + w + q + 10, H.y + 15, end - H.x - w - q - 10, 30);
    } else if (sound) { soundOff(right - 130, cy, 130, 32); end -= 140; }
    const x = live.length ? counts(C, o, live, H.x, cy, SZ.head, end - H.x - (rest ? 80 : 0)) : H.x + 160;
    if (!live.length && !scene.deaf) listening(H.x, cy, 160);
    if (rest) say(rest, end, cy, 21, end - x, 'end', 'label');
    return o.join('');
  }

  // ================= 10. Keys =================
  /* What Mute would mute: its name as the row says it, and what tells it apart from another of the same kind. */
  function target(scene, id) {
    const live = scene.alerts.filter(a => !quiet(a)), a = live.find(q => q.id === id) ?? live[0]; if (!a) return null;
    if (a.kind === 'r8') return { kind: a.kind, lines: [a.name + ' band'] };
    const same = live.filter(q => q !== a && q.name === a.name), d = q => direction(q).join(' '), near = same.filter(q => d(q) === d(a));
    return { kind: a.kind, lines: [a.name, ...(near.length ? [near.every(q => place(q) > place(a)) ? 'nearer one' : 'farther one'] : same.length ? [d(a)] : [])] };
  }
  /* The Mute key holds its target while a finger is on it, and for a while after a tap it is the way back. Same places in calm and in alert. */
  function deckOf(C, scene, m) {
    const K = C.g.deck, f = F(), o = [], undo = m.done && scene.alerts.find(a => a.id === m.done.id),
      t = undo ? { kind: undo.kind, lines: [nameOf(undo), 'is muted'] } : target(scene, m.latch?.mute ?? m.lead), z = 20;
    const key = (k, id, look, texts, icon) => o.push(f.key(C, { ...k, id, look, texts, icon }));
    const middle = (k, words, z) => words.map((s, i) => put('key', s, k.x + k.w / 2, mid(k.y + k.h / 2, z) + (i - (words.length - 1) / 2) * z * 1.12, fit(s, z, 'key', k.w - 10), 'middle'));
    const besideIcon = (k, words, z, kind, iz, gap = 9) => {
      const f = words.map(s => fit(s, z, 'key', k.w - iz - gap - 14)), w = Math.max(...f.map(q => q.w)), x = k.x + (k.w - iz - gap - w) / 2;
      const texts = words.map((s, i) => put('key', s, x + iz + gap, mid(k.y + k.h / 2, z) + (i - (words.length - 1) / 2) * z * 1.12, f[i]));
      return [texts, { kind, x, y: k.y + k.h / 2 - iz / 2, z: iz }];
    };
    if (scene.parked) {
      key(K.start, 'Start listening', 'on', ...besideIcon(K.start, C.land ? ['Start', 'listening'] : ['Start listening'], C.land ? 23 : 26, 'start', 30));
      return o.join('');
    }

    const k = K.mute, tiny = !C.land && C.g.small, pad = tiny ? 9 : 13, iz = tiny ? 25 : 30,
      sub = (s, x, y, max) => ({ ...put('keySub', s, x, y, fit(s, z, 'keySub', max)), sub: true }), word = undo ? 'Undo' : 'Mute';
    const lines = t?.lines ?? ['No alert'];
    if (C.land) {
      const max = k.w - 2 * pad, zh = 26, n = lines.length, h = Math.max(iz, CAP * zh), g = 9, y0 = k.y + (k.h - h - n * (CAP * z + g)) / 2,
        tx = k.x + pad + (t ? iz + 9 : 0);
      const texts = [put('key', word, tx, mid(y0 + h / 2, zh), fit(word, zh, 'key', k.x + k.w - 8 - tx)), ...lines.map((s, i) => sub(s, k.x + pad, y0 + h + (i + 1) * (CAP * z + g), max + 4))];
      key(k, 'Mute', t ? 'main' : 'dim', texts, t && { kind: t.kind, x: k.x + pad, y: y0 + h / 2 - iz / 2, z: iz });
    } else {
      const tx = k.x + (t ? pad + iz + (tiny ? 6 : 9) : 22), max = k.x + k.w - (tiny ? 6 : 9) - tx, zh = lines.length > 1 ? 24 : 27;
      const n = lines.length, zw = n > 1 ? 24 : zh, g = n > 1 ? 7 : 11, h = CAP * zw + n * (CAP * z + g), y0 = k.y + (k.h - h) / 2 + CAP * zw;
      const texts = [put('key', word, tx, y0, { z: zw, wd: TY.key.wd }), ...lines.map((s, i) => sub(s, tx, y0 + (i + 1) * (CAP * z + g), max))];
      key(k, 'Mute', t ? 'main' : 'dim', texts, t && { kind: t.kind, x: k.x + pad, y: k.y + k.h / 2 - iz / 2, z: iz });
    }
    key(K.all, 'Mute all', scene.soundOff ? 'on' : t ? 'plain' : 'dim', middle(K.all, ['Mute', 'all'], 21));
    key(K.menu, 'Menu', 'plain', [], { kind: 'menu', x: K.menu.x + K.menu.w / 2 - 15, y: K.menu.y + K.menu.h / 2 - 15, z: 30 });
    key(K.stop, 'Stop', 'stop', ...besideIcon(K.stop, ['Stop'], 20, 'stop', 20, C.land ? 8 : 3));
    if (scene.edition === 'lab' && scene.extraKey) key(K.save, scene.extraKey, 'plain', ...besideIcon(K.save, C.land ? [scene.extraKey] : scene.extraKey.split(' '), 20, 'save', 25));
    return o.join('');
  }

  // ================= 11. The screen =================
  function draw(el, scene, opt) {
    const { w, h } = opt, m = track(scene, opt), g = gridOf(w, h, scene), f = F(), S = m.seats, by = Object.fromEntries(scene.alerts.map(a => [a.id, a])),
      t = TH.tone[scene.night ? 'night' : 'day'], o = [];
    const C = { id: 'r' + String(opt.key ?? scene.id).replace(/\W/g, ''), w, h, land: g.land, night: !!scene.night, t, g, scene, road: roadOf(g), seats: S, lead: m.lead, near: m.near },
      R = C.road, L = g.list;
    R.off = !!scene.parked; C.on = !scene.parked && !scene.deaf; C.leadQuiet = quiet(by[m.lead] ?? { muted: 1 }); C.pics = SCENERY.of(C);
    const list = S.rows.map(b => by[b.id]), rows = S.rows.map((b, i) => rowOf(C, list[i], b, S.hero)), marks = marksOf(C, list, m),
      links = linksOf(C, marks, rows, !S.pinned && rows.length > 3);

    rows.forEach((i, k) => { i.zone = zone(list[k]); i.at = marks[k].ay ?? C.road.car; if (i.id === m.lead) { C.leadZone = i.zone; C.leadAt = i.at; } }); // which lamp reaches a sign is a matter of the road, not of its seat
    o.push(f.back(C)); if (!scene.parked) o.push(f.field(C, fieldOf(C, S))); o.push(f.road(C, R));
    for (const q of marks) if (q.a.fastClosing && !q.quiet && !q.faint && (q.form === 'slab' || q.form === 'bar')) o.push(f.closing(C, closingOf(R, q, marks)));
    const depth = { edge: 0, slab: 1, around: 2, beside: 3, bar: 4 },
      sorted = [...marks].sort((p, q) => depth[p.form] - depth[q.form] || (p.depth ?? 0) - (q.depth ?? 0) || p.lead - q.lead);
    // unknown without a distance: the bracket round the car alone
    for (const q of sorted) if (q.form !== 'bar') o.push(f[q.form](C, q), q.form === 'edge' && q.half === 'both' ? f.around(C, { ...q, parts: [] }) : '');
    o.push('<g data-links>', ...[...links].sort((p, q) => p.lead - q.lead).map(l => l.stubs ? l.stubs.map(s => f.stub(C, s)).join('') : f.link(C, l)), '</g>');
    for (const q of sorted) if (q.form === 'bar') o.push(f.bar(C, q));

    const px = R.cx - R.plateW / 2, py = R.car - R.plateH / 2, speed = String(scene.mph ?? '–'),
      sf = fit(speed, R.plateH < 60 ? 35 : R.plateH < 64 ? 39 : R.plateW < 54 ? 42 : 48, 'speed', R.plateW - 8), sg = R.plateH < 70 ? 5 : 6,
      sy = py + (R.plateH - CAP * sf.z - sg - 14) / 2 + CAP * sf.z + (R.plateH < 60 ? 1.5 : 0);
    const plate = scene.parked ? [put('label', 'Parked', R.cx, mid(R.car, 19), fit('Parked', 19, 'label', R.plateW - 6), 'middle')]
      : [put('speed', speed, R.cx, sy, sf, 'middle'), put('label', 'mph', R.cx, sy + sg + 13, { z: 19, wd: 80 }, 'middle')];
    o.push(f.car(C, { x: px, y: py, w: R.plateW, h: R.plateH, off: R.off, texts: plate }));

    if (scene.parked) o.push(parked(C, scene)); else if (S.line) {
      const word = S.line.word;
      if (word) {
        const q = fit(word, 20, 'label', 90);
        o.push(f.divider(C, { x0: L.x + 8 + q.w + 10, x1: L.x + L.w, y: S.line.y, text: put('label', word, L.x + 8, mid(S.line.y, 20), q) }));
      } else o.push(f.carline(C, { x0: L.x, x1: L.x + L.w, y: S.line.y, h: Math.min(22, g.mid - 3) }));
      if (!rows.length) o.push(calm(C, scene));
    }
    for (const i of rows) {
      const c = f.tones(C, i, t[i.quiet ? 'quiet' : i.lead ? 'lead' : 'row']), part = (name, form = name) => i[name] ? f[form](C, i[name], c) : '';
      o.push(`<g data-alert data-row="${i.id}" data-bg="${f.rowBg(C, i)}">`, f.row(C, i, c), part('ring'), part('fast'), ...i.texts.map(q => f.rowText(C, q, c)),
        part('sign'), part('stair'), part('strength'), part('chip'), part('undo', 'chip'), '</g>');
    }
    if (S.more.length) o.push(moreLine(C, S.more.map(id => by[id])));
    if (!scene.parked) o.push(headOf(C, scene));
    o.push(deckOf(C, scene, m), f.front(C));

    const old = opt.slide && el._hud?.C.w === w ? el._hud.rows : null;
    const css = `position:absolute;inset:0;display:block`;
    let stage = el.querySelector(':scope>[data-stage]'); if (!stage) { el.innerHTML = '<div data-stage style="position:absolute;inset:0;background-size:100% 100%"></div><div data-live></div>'; stage = el.firstChild; }
    if (stage._pic !== C.pics.key) { stage._pic = C.pics.key; stage.style.backgroundColor = t.bg; stage.style.backgroundImage = `url(${C.pics.base})`; }
    el.lastChild.innerHTML = `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" xml:space="preserve" class="road-t" style="${css}">${o.join('')}</svg>`;
    if (!opt.slide) C.pics.ground(el.lastChild); (el.parentElement ?? el).style.setProperty('--kit-sb', t.headSoft); // the clock and the battery of the phone take the tone of the screen
    if (old) { slide(el, old, rows); if (el._hud.lead !== m.lead && !C.leadQuiet) wake(el, C.night); }
    return el._hud = { C, rows, marks, links, seats: S, lead: m.lead, near: m.near, order: list.map(a => a.id) };
  }
  // Rows that got another seat slide there, once and short. The links come back when they have arrived. A new row is simply there.
  function slide(el, old, rows) {
    let moved = false; const how = { duration: 200, easing: 'cubic-bezier(.2,0,0,1)' };
    for (const r of rows) {
      const p = old.find(q => q.id === r.id), dy = p ? p.y - r.y : 0; if (Math.abs(dy) < .5) continue; moved = true;
      el.querySelector(`[data-row="${r.id}"]`).animate([{ transform: `translateY(${dy}px)` }, { transform: 'none' }], how);
    }
    if (moved) el.querySelector('[data-links]').animate([{ opacity: 0 }, { opacity: 0, offset: .7 }, { opacity: 1 }], how);
  }
  // A new leader. Its sign can be read in the first frame; then the glare goes and the light on the ground and on the road settles. Once, 400 ms.
  function wake(el, night) {
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const run = (what, frames, ms = 400) => el.querySelectorAll(`[data-wake="${what}"]`).forEach(e => e.animate(frames, { duration: ms, easing: 'cubic-bezier(.3,.45,.45,1)' }));
    run('flash', night ? [{ opacity: .10 }, { opacity: 0 }] : [{ opacity: .78 }, { opacity: .34, offset: .3 }, { opacity: 0 }]); // glare on the sign, under its letters; at night the letters are the light, so the sign only warms up
    run('run', [{ opacity: 0 }, { opacity: night ? .3 : .85, offset: .18 }, { opacity: 0 }]); // your light runs up the road to it
    run('ground', [{ opacity: 0 }, { opacity: .35, offset: .12 }, { opacity: 1 }]); run('mark', [{ opacity: .45 }, { opacity: 1 }], 240);
  }
  // Rows that did not fit, counted by direction
  function moreLine(C, rest) {
    const L = C.g.list, y = L.y + L.h - 11, s = `+${rest.length} more`, o = [F().headText(C, put('label', s, L.x + 8, mid(y, 21), { z: 21, wd: TY.label.wd }))];
    counts(C, o, rest, L.x + 26 + width(s, 21, 'label'), y, 21, 160); return o.join('');
  }
  // Calm: the same instrument at rest. The two halves say what they are; the name of the road if the app knows it.
  function calm(C, scene) {
    const L = C.g.list, f = F(), y = C.road.car, z = SZ.zone, d = C.g.mid / 2 - 2,
      word = (s, base) => f.fieldText(C, put('label', s, L.x + 4, base, { z, wd: TY.label.wd }, 'start', { soft: true }));
    const road = scene.road ? f.fieldText(C, put('title', scene.road, L.x + L.w, y - d - 7, fit(scene.road, 28, 'title', L.w * .6), 'end')) : '';
    return word('ahead', y - d - 7) + word('behind', y + d + 7 + CAP * z) + road;
  }
  // Parked, not listening: what is on, three ways to go on, and one bright key
  function parked(C, scene) {
    const L = C.g.list, f = F(), o = [], land = C.land, kh = land ? 62 : 76, gap = land ? 5 : 4, items = [['map', 'Map'], ['logs', 'Logs'], ['setup', 'Setup']], x = L.x,
      one = fit(scene.text ?? '', 21, 'body', L.w), lines = one.ok ? [scene.text ?? ''] : wrap(scene.text, 21, L.w), t1 = fit('Not listening', 34, 'title', L.w);
    let y = (land ? L.y + 14 : C.road.car - 180) + CAP * t1.z; o.push(f.fieldText(C, put('title', 'Not listening', x, y, t1))); y += 32;
    for (const s of lines) { o.push(f.fieldText(C, put('body', s, x, y, one.ok ? one : { z: 21, wd: TY.body.wd }, 'start', { soft: true }))); y += 26; }
    const kw = land ? (L.w - 2 * gap) / 3 : L.w;
    items.forEach(([kind, s], i) => {
      const I = 9, k = { x: x + (land ? i * (kw + gap) : 0), y: y + (land ? 0 : i * (kh + gap)), w: kw, h: kh, corners: (land ? [[22, I, I, 22], [I, I, I, I], [I, 22, 22, I]] : [[22, 22, I, I], [I, I, I, I], [I, I, 22, 22]])[i] }, cy = k.y + kh / 2;
      o.push(f.key(C, { ...k, id: s, look: 'plain', icon: { kind, x: k.x + 16, y: cy - 16, z: 32 }, texts: [put('key', s, k.x + 62, mid(cy, 25), fit(s, 25, 'key', kw - 70))] }));
    });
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
  document.head.insertAdjacentHTML('beforeend', `<style>.road-t,.road-t text{${css}}.road-t text,.road-t g[color]{pointer-events:none}</style>`);
  return { wake, draw, track, press, release, reset: key => { delete MEM[key]; }, forget: () => cache.clear() };
})();
