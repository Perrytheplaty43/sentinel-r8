/* THE RANGE TAPE. One labelled log scale stands in the screen: ahead is up, behind is down, the car with its speed sits on it.
 * Height = distance, for every alert, on the same scale. Tags stand beside their height, in road order, and never overlap.
 *
 *   exact         sharp triangle at its height, sideways by its bearing. Solid and amber = coming closer, hollow = leaving, block = steady
 *   estimate      spindle from min to max, both ends capped, thickest at the best guess; steps aside when an exact mark needs its place
 *   band          plain bar with two ends, no best guess (the app has none)
 *   beside        a lobe at the left and right of the car, the same picture as the ring in its tag; how far is said by the tag, because height cannot say it
 *   no distance   a soft beam from the car over the whole side it is on, no ends
 *   no direction  one closed ring round the car, from min to max ahead AND behind, with a ? at both ends
 *   neither       a dashed frame round the whole tape that ends in the edge of its tag
 *
 * Trend sign in every tag: the bar is the car. Solid arrow onto the bar = closer, block along the bar = steady, hollow arrow off the bar = away.
 * Amber means one thing only: it comes closer.
 * Each tag carries its own direction mark: arrow = known within 15 degrees, fan = as wide as the doubt, dashed ring = unknown.
 * Everything is drawn by the functions below from one scene object (fn/scenes.js).
 */
(() => {
  const DAY = { bg: '#000000', w: '#FFFFFF', t2: '#D3D6D9', t3: '#A9AEB2', g4: '#62686D', g5: '#1B1E21', g6: '#33393E', am: '#FFC02E' };
  const NIGHT = { bg: '#000000', w: '#BBBEC0', t2: '#A9ACAE', t3: '#9B9EA0', g4: '#4C5054', g5: '#111315', g6: '#24282B', am: '#CE9A24' };
  let C = DAY, quiet = false; // quiet = all sound off
  const r1 = n => Math.round(n * 10) / 10, clamp = (v, a, b) => Math.max(a, Math.min(b, v)), esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');

  // ---------- text
  const NUM = 86, TXT = 92; // width axis for figures and for words
  const css = (s, w, d) => `font:${w} ${r1(s)}px 'Roboto Flex',Roboto,sans-serif;font-stretch:${d}%;font-variant-numeric:tabular-nums`;
  const T = (x, y, str, { s = 20, w = 500, d = TXT, f = C.w, a = 'start' } = {}) => `<text x="${r1(x)}" y="${r1(y)}" fill="${f}" text-anchor="${a}" style="${css(s, w, d)}">${esc(str)}</text>`;
  let probe; const cache = new Map();
  const mw = (str, { s = 20, w = 500, d = TXT } = {}) => {
    const k = `${str}|${s}|${w}|${d}`; if (cache.has(k)) return cache.get(k);
    if (!probe) { const v = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); v.setAttribute('width', 0); v.setAttribute('height', 0); v.style.cssText = 'position:absolute;visibility:hidden'; probe = v.appendChild(document.createElementNS('http://www.w3.org/2000/svg', 'text')); document.body.append(v); }
    probe.setAttribute('style', css(s, w, d)); probe.textContent = str; const n = probe.getComputedTextLength(); cache.set(k, n); return n;
  };
  const fit = (str, max, o) => { let s = o.s; while (s > 19 && mw(str, { ...o, s }) > max) s -= .5; return s; };
  const icon = (k, x, y, s, f, mode = 'solid') => `<svg x="${r1(x)}" y="${r1(y)}" width="${s}" height="${s}" viewBox="0 0 48 48" color="${f}">${HK.glyph(k, s < 40 ? mode + '24' : mode)}</svg>`;
  const rect = (x, y, w, h, f, r = 0, more = '') => `<rect x="${r1(x)}" y="${r1(y)}" width="${r1(w)}" height="${r1(h)}" rx="${r}" fill="${f}" ${more}/>`;

  // ---------- words, only from the fields
  const thou = n => String(Math.round(n)).replace(/\B(?=(\d{3})+$)/g, ',');
  const span = a => `${thou(a.minFt)} to ${thou(a.maxFt)} ft`;
  const parts = a => { const m = /^(~?)([\d.–]+) (ft|mi)$/.exec(a.say || ''); return m && { tilde: m[1], n: m[2].replace(/\d{4,}/g, thou), u: m[3] }; };
  const place = a => a.rel.startsWith('beside') ? 'beside' : a.rel === 'unknown' ? a.rel : a.rel.startsWith('behind') ? 'behind' : 'ahead';
  const sideOf = a => a.sideKnown === false ? 0 : /left/.test(a.rel) || a.bearing < 0 ? -1 : /right/.test(a.rel) || a.bearing > 0 ? 1 : 0; // beside: -1 left, 1 right, 0 not known
  const dirWord = a => ({ unknown: 'Direction unknown', beside: ['Beside left', 'Beside you', 'Beside right'][sideOf(a) + 1] })[place(a)]
    || (a.rel === 'behind' && a.bearing != null && Math.abs(a.bearing) < 165 ? (a.bearing > 0 ? 'Behind right' : 'Behind left') : a.rel[0].toUpperCase() + a.rel.slice(1));
  const trendWord = a => a.passed ? 'Passed' : { closer: 'Closer', steady: 'Steady', away: 'Away' }[a.trend];
  const trendWay = a => { const p = place(a); if (a.trend === 'steady' || p === 'beside' || p === 'unknown') return 0; return (a.trend === 'closer') === (p === 'ahead') ? 1 : -1; }; // 1 = down the tape
  const spanShort = a => `${thou(a.minFt)}–${thou(a.maxFt)} ft`;
  const fact = a => a.kind === 'r8' ? 'no distance' : a.muted ? `Muted ${a.muted}` : a.noDistance ? '' : a.altFt ? `${thou(a.altFt)} ft up` : a.etaS ? `in ${a.etaS} s` : a.coarse ? (place(a) === 'beside' && !sideOf(a) ? 'left or right' : '') : a.minFt ? span(a) : '';
  const title = a => a.kind === 'r8' ? `R8  ${a.ghz} GHz` : a.name;
  const extra = a => a.ageMin != null ? `${a.ageMin} min old` : a.memory ? 'From memory' : a.circling ? 'Circling' : ''; // one more fact, where there is room
  const kindIcon = a => a.kind;
  const say1 = a => `${a.name}, ${dirWord(a)}${place(a) === 'beside' && !sideOf(a) ? ', side unknown' : ''}, ${a.say || 'no distance'}, ${trendWord(a)}${a.muted ? `, muted ${a.muted}` : ''}`;

  // ---------- small marks
  const tri = (cx, cy, s, way, f) => way ? `<path d="M${r1(cx - s / 2)} ${r1(cy - way * s * .4)}h${r1(s)}l${r1(-s / 2)} ${r1(way * s * .8)}z" fill="${f}"/>` : `<rect x="${r1(cx - s / 2)}" y="${r1(cy - s * .17)}" width="${r1(s)}" height="${r1(s * .34)}" fill="${f}"/>`;
  const toneOf = a => a.muted || a.passed ? C.t3 : a.trend === 'closer' && !a.rangeHidden ? C.am : C.w;
  // The bar is the car. ahead: car below; behind: car above.
  function trendMark(x, cy, s, a, f) {
    const v = place(a) === 'behind' ? -1 : 1, w = s, t = s * .16, H = s * .92, bar = cy + v * (H / 2 - t / 2), top = cy - v * H / 2, th = s * .55, m = x + w / 2; let h = rect(x, bar - t / 2, w, t, f);
    if (a.trend === 'closer') h += `<path d="M${r1(x + w * .03)} ${r1(top)}h${r1(w * .94)}L${r1(m)} ${r1(top + v * th * 1.12)}z" fill="${f}"/>`;
    else if (a.trend === 'away') { const b = top + v * th * 1.05, q = s * .1; h += `<path d="M${r1(m)} ${r1(top + v * q)}L${r1(x + w - q * 1.6)} ${r1(b)}H${r1(x + q * 1.6)}z" fill="none" stroke="${f}" stroke-width="${r1(Math.max(2, s * .11))}" stroke-linejoin="round"/>`; }
    else h += rect(x, cy - v * s * .06 - s * .13, w, s * .26, f);
    return h;
  }
  const pol = (cx, cy, r, deg) => [r1(cx + r * Math.sin(deg * Math.PI / 180)), r1(cy - r * Math.cos(deg * Math.PI / 180))];
  const wedge = (cx, cy, r, a, b, f) => { const i = r * .34, p = pol(cx, cy, r, a), q = pol(cx, cy, r, b), s = pol(cx, cy, i, b), t = pol(cx, cy, i, a), g = b - a > 180 ? 1 : 0; return `<path d="M${t}L${p}A${r} ${r} 0 ${g} 1 ${q}L${s}A${r1(i)} ${r1(i)} 0 ${g} 0 ${t}z" fill="${f}"/>`; };
  function dirMark(cx, cy, r, a, f, ring) {
    if (a.rel === 'unknown') { const n = 12, c = 2 * Math.PI * (r - 3) / n; return `<circle cx="${cx}" cy="${cy}" r="${r - 3}" fill="none" stroke="${f}" stroke-width="6" stroke-dasharray="${r1(c * .55)} ${r1(c * .45)}"/>` + T(cx, cy + r * .33, '?', { s: r * .95, w: 700, f, a: 'middle' }); }
    let h = `<circle cx="${cx}" cy="${cy}" r="${r - 1.25}" fill="none" stroke="${ring}" stroke-width="2.5"/>`;
    if (a.bearing != null && a.bearingUnc <= 15) {
      const s = r * .25, hd = r * .66, len = r * .9;
      return h + `<path transform="translate(${cx} ${cy}) rotate(${a.bearing})" fill="${f}" d="M0 ${r1(-len)}L${r1(hd)} ${r1(-len + hd * 1.12)}H${r1(s / 1)}V${r1(len * .82)}H${r1(-s)}V${r1(-len + hd * 1.12)}H${r1(-hd)}z"/>`;
    }
    const W = a.bearing != null ? [[a.bearing - a.bearingUnc, a.bearing + a.bearingUnc]]
      : place(a) === 'beside' ? [[60, 120], [-120, -60]].filter((_, i) => sideOf(a) !== (i ? 1 : -1)) : a.rel === 'behind' ? [[180 - (a.bearingUnc || 55), 180 + (a.bearingUnc || 55)]]
      : a.rel === 'ahead right' ? [[7.5, 82.5]] : a.rel === 'ahead left' ? [[-82.5, -7.5]] : [[-(a.bearingUnc || 55), a.bearingUnc || 55]];
    return h + W.map(w => wedge(cx, cy, r, w[0], w[1], f)).join('') + `<circle cx="${cx}" cy="${cy}" r="${r1(r * .13)}" fill="${f}"/>`;
  }
  const bars = (x, yb, w, h, n, f, off) => { const g = 3, b = (w - 7 * g) / 8; return Array.from({ length: 8 }, (_, i) => { const hh = h * (.3 + .7 * i / 7); return rect(x + i * (b + g), yb - hh, b, hh, i < n ? f : off); }).join(''); };

  // The distance: figure, unit, tilde. x = left edge, cy = middle of the figures.
  function distance(x, cy, a, size, max, f, right) {
    if (a.kind === 'r8') { const s = size, w = mw(a.name, { s, w: 700, d: NUM }), y = cy + s * .355, bw = Math.min(80, max - w - 16); if (right) x += max - w - 14 - bw; return T(x, y, a.name, { s, w: 700, d: NUM, f }) + bars(x + w + 14, y - 21, bw, s * .711 - 21, a.strength, f, C.g4) + T(x + w + 14, y, 'signal', { s: 19, w: 500, f: C.t2 }); }
    const p = parts(a); if (!p) { const s = fit('No distance', max, { s: size * .5, w: 650 }); return T(x, cy + s * .355, 'No distance', { s, w: 650, f }); }
    let s = size, us, tw, nw; const meas = () => { us = Math.max(22, s * .34); tw = p.tilde ? mw('~', { s: s * .7, w: 600, d: 76 }) + 1 : 0; nw = mw(p.n, { s, w: 700, d: NUM }); return tw + nw + 4 + mw(p.u, { s: us, w: 600, d: NUM }); };
    while (meas() > max && s > 28) s -= 1; if (right) x += max - meas();
    const y = cy + s * .355;
    return (p.tilde ? T(x - 1, y - s * .06, '~', { s: s * .7, w: 600, d: 76, f }) : '') + T(x + tw, y, p.n, { s, w: 700, d: NUM, f }) + T(x + tw + nw + 4, y, p.u, { s: us, w: 600, d: NUM, f });
  }

  // ---------- the scale
  const MI = 5280, FAR = 6 * MI, REAR = .5 * MI, DA = Math.log10(FAR / 100), DB = Math.log10(REAR / 100);
  const LABELS = [[100, '100 ft'], [300, '300'], [1000, '1,000'], [REAR, '½ mi'], [2 * MI, '2 mi'], [FAR, '6 mi']], MINOR = [200, 500, 2000, MI, 4 * MI];
  function scaleOf(g) {
    const z = g.zero, k = (g.sBot - g.sTop - g.carH - 2 * z) / (DA + DB), carT = g.sTop + DA * k + z, carB = carT + g.carH;
    const d = ft => ft <= 100 ? z * ft / 100 : z + k * Math.log10(ft / 100);
    return { k, carT, carB, carC: (carT + carB) / 2, up: ft => carT - Math.min(d(ft), DA * k + z), down: ft => carB + Math.min(d(ft), DB * k + z) };
  }

  // Tags: road order from top to bottom, each as near to its mark as the others allow (pool adjacent violators).
  function seats(items, top, bottom, h, gap, sc) {
    const n = items.length, st = h + gap; if (!n) return [];
    const ahead = items.filter(i => i.p === 'ahead').length, behind = items.filter(i => i.p === 'behind').length;
    const want = items.map((it, i) => {
      let t = it.was != null && it.y > it.was + 8 && it.y < it.was + h - 8 ? it.was : it.y - h / 2;
      if (it.p === 'ahead') t = Math.min(t, sc.carC - h - (ahead - 1 - i) * st); // a tag of something ahead ends above the middle of the car
      if (it.p === 'behind') t = Math.max(t, sc.carC + (i - (n - behind)) * st);
      return clamp(t, top + i * st, bottom - h - (n - 1 - i) * st) - i * st;
    });
    const B = []; want.forEach(v => { B.push([v, 1]); while (B.length > 1 && B.at(-2)[0] > B.at(-1)[0]) { const [v2, n2] = B.pop(), [v1, n1] = B.pop(); B.push([(v1 * n1 + v2 * n2) / (n1 + n2), n1 + n2]); } });
    return B.flatMap(([v, m]) => Array(m).fill(v)).map((v, i) => Math.round(clamp(v, top, bottom - h - (n - 1) * st) + i * st));
  }

  // ---------- the tape with its marks
  function tape(g, sc, S, items) {
    const { tx, tw } = g, cx = tx + tw / 2, R = tx + tw, { carT, carB, carC } = sc, deaf = !!S.deaf, parked = !!S.parked, calm = !items.length && !parked;
    let h = '';
    const id = S.id, top = g.sTop - 6, bot = g.sBot + 6;
    h += `<defs><pattern id="hx-${id}" width="12" height="12" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect width="12" height="12" fill="${C.bg}"/><rect width="5" height="12" fill="${C.g5}"/><rect width="2.5" height="12" fill="${C.g4}"/></pattern></defs>`;
    h += rect(tx, top, tw, bot - top, deaf ? `url(#hx-${id})` : C.g5);
    // scale lines and labels
    const line = (y, major) => major ? rect(tx, y - 1.25, tw, 2.5, deaf ? C.g4 : C.g4) : rect(tx, y - 1, 10, 2, C.g4);
    for (const [side, max] of [['up', FAR], ['down', REAR]]) {
      for (const f of MINOR) if (f < max) h += line(sc[side](f), 0);
      for (const [f, t] of LABELS) if (f <= max) {
        const y = sc[side](f); h += line(y, 1); if (g.skip?.includes(f)) continue;
        h += T(tx - 5, y + 6.8, t, { s: 19, w: 600, d: 82, f: C.t2, a: 'end' });
        if (calm) h += rect(R, y - 1, g.W - R, 2, C.g5);
      }
    }
    const done = [], px0 = tx + 10; // px0 = left edge of the speed window
    // under everything: beams (which side, no distance), rings (how far, no direction), the frame (neither)
    const caps = (x, y1, y2, hw, f) => rect(x - hw, y1 - 1.5, 2 * hw, 3, f) + rect(x - hw, y2 - 1.5, 2 * hw, 3, f);
    const ask = (y, s) => T(cx, y + s * .355, '?', { s, w: 700, f: C.w, a: 'middle' }), rr = (x1, y1, x2, y2, r) => `M${r1(x1 + r)} ${r1(y1)}H${r1(x2 - r)}a${r} ${r} 0 0 1 ${r} ${r}V${r1(y2 - r)}a${r} ${r} 0 0 1 ${-r} ${r}H${r1(x1 + r)}a${r} ${r} 0 0 1 ${-r} ${-r}V${r1(y1 + r)}a${r} ${r} 0 0 1 ${r} ${-r}z`;
    let asked = 0;
    for (const it of items) {
      const a = it.a;
      if (it.p === 'unknown' && a.noDistance) {
        const solo = items.length === 1, x2 = solo ? g.gx + 2 : R - 2; it.open = solo; it.x = R; it.y = it.ly = carC;
        h += `<rect x="${tx + 2}" y="${top + 2}" width="${r1(x2 - tx - 2)}" height="${bot - top - 4}" fill="none" stroke="${C.w}" stroke-width="4" stroke-dasharray="14 9"/>` + ask((top + carT) / 2, Math.min(44, g.carH * .5)) + ask((carB + bot) / 2, Math.min(44, g.carH * .5));
      } else if (it.p === 'unknown') {
        const u2 = sc.up(a.maxFt), u1 = sc.up(a.minFt), d1 = sc.down(a.minFt), d2 = sc.down(a.maxFt), q = Math.min(30, (u1 - u2) * .62), f = a.muted ? C.g4 : C.t2;
        h += `<path fill-rule="evenodd" fill="${C.g6}" stroke="${f}" stroke-width="2.5" stroke-dasharray="7 4" d="${rr(tx + 1.5, u2, R - 1.5, d2, 7)}${rr(tx + 7.5, u1, R - 7.5, d1, 4)}"/>`; it.x = R - 2; it.y = it.ly = carC;
        if (!asked++) done.push(ask((u1 + u2) / 2, q) + ask((d1 + d2) / 2, q));
      } else if (a.noDistance) {
        const up = it.p === 'ahead', y0 = up ? carT - 3 : carB + 3, y1 = up ? top : bot, v = up ? -1 : 1, hw = tw / 2 - 1, gid = `bm-${id}-${a.id}`, o = it.lead ? .66 : a.muted ? .22 : .42;
        h += `<defs><linearGradient id="${gid}" gradientUnits="userSpaceOnUse" x1="0" x2="0" y1="${r1(y0)}" y2="${r1(y1)}"><stop offset="0" stop-color="${C.t2}" stop-opacity="${o}"/><stop offset="1" stop-color="${C.t2}" stop-opacity="${o * .22}"/></linearGradient></defs><path fill="url(#${gid})" d="M${r1(cx - 9)} ${r1(y0)}H${r1(cx + 9)}L${r1(cx + hw)} ${r1(y1)}H${r1(cx - hw)}z"/>`;
        it.beam = y => cx + 9 + (hw - 9) * clamp((y - y0) / (y1 - y0), 0, 1) - 1;
        it.free = [Math.min(y0 + v * 50, y1 - v * 10), Math.max(y0 + v * 50, y1 - v * 10)]; if (it.free[0] > it.free[1]) it.free.reverse();
      }
    }
    const pins = items.filter(it => it.a.exact && it.p !== 'beside').map(it => ({ x: cx + Math.sin(it.a.bearing * Math.PI / 180) * (tw / 2 - 14), y: it.y })), lanes = [], max = tw / 2 - 12;
    // A span keeps the middle while it can. If a sharp mark or another span is in the way it steps aside, as little as possible, and rather to the left, so that no line crosses it.
    const lane = (y1, y2, yg, base) => {
      const cost = x => { let c = Math.abs(x - base); for (const q of pins) if (q.y > y1 - 13 && q.y < y2 + 13) c += 6 * Math.max(0, 22.5 - Math.abs(q.x - x)) + (q.x < x && q.y > y1 - 2 && q.y < y2 + 2 ? 14 : 0); for (const l of lanes) if (l.y1 < y2 + 6 && l.y2 > y1 - 6) c += 6 * Math.max(0, 23 - Math.abs(l.x - x)) + (l.x < x && l.yg > y1 && l.yg < y2 ? 14 : 0); return c; };
      let best = base, bc = cost(base); for (let o = -max; o <= max; o += .5) { const c = cost(cx + o); if (c < bc - .01) { bc = c; best = cx + o; } } lanes.push({ x: best, y1, y2, yg }); return best;
    };
    const spindle = (x, y1, yg, y2, f) => { const w = 10, e = 3.5, d = `M${r1(x - e)} ${r1(y1)}H${r1(x + e)}L${r1(x + w)} ${r1(yg)}L${r1(x + e)} ${r1(y2)}H${r1(x - e)}L${r1(x - w)} ${r1(yg)}z`; return `<path d="${d}" fill="${f}" stroke="${C.bg}" stroke-width="5" paint-order="stroke"/>` + caps(x, y1, y2, 11, f); };
    for (const it of items) {
      const a = it.a, f = toneOf(a), way = trendWay(a), s = it.p === 'behind' ? 'down' : 'up'; if (it.p === 'unknown' || a.noDistance) continue;
      if (it.p === 'beside') {
        const eh = Math.min(g.carH - 8, 74) / 2, lobe = (x, v) => `<path d="M${r1(x)} ${r1(carC - eh)}Q${r1(x + v * 26)} ${r1(carC)} ${r1(x)} ${r1(carC + eh)}z" fill="${f}" stroke="${C.bg}" stroke-width="5" stroke-linejoin="round" paint-order="stroke"/>`;
        if (sideOf(a) < 1) done.push(lobe(px0 - 4, -1)); if (sideOf(a) > -1) done.push(lobe(px0 + tw - 20 + 4, 1));
        it.x = sideOf(a) < 0 ? R - 8 : R + 4; it.y = it.ly = carC; continue;
      }
      if (a.exact) {
        const x = cx + Math.sin(a.bearing * Math.PI / 180) * (tw / 2 - 14), y = it.y, out = a.trend === 'away'; it.x = x + 8; it.ly = y;
        done.push(`<g stroke="${C.bg}" stroke-width="7" stroke-linejoin="round">${tri(x, y, 22, way, C.bg)}</g>` + (out ? `<path d="M${r1(x - 9)} ${r1(y - way * 7.5)}h18l-9 ${way * 15}z" fill="${C.bg}" stroke="${f}" stroke-width="3" stroke-linejoin="round"/>` : tri(x, y, 22, way, f)));
        continue;
      }
      const ys = [sc[s](a.minFt), sc[s](a.maxFt)].sort((m, n) => m - n), base = cx + (/right/.test(a.rel) ? 18 : /left/.test(a.rel) ? -18 : 0), x = lane(ys[0], ys[1], it.y, base);
      it.ly = it.y; const block = pins.find(q => q.x > x && Math.abs(q.y - it.y) < 15); if (block) it.ly = clamp(block.y + (it.y <= block.y ? -16 : 16), ys[0] + 5, ys[1] - 5); // its line leaves the span where the way is free
      if (a.coarse) { h += rect(x - 6, ys[0], 12, ys[1] - ys[0], f, 0, `stroke="${C.bg}" stroke-width="5" paint-order="stroke"`) + caps(x, ys[0], ys[1], 11, f); it.x = x + 6; }
      else { h += spindle(x, ys[0], it.y, ys[1], f) + tri(x, it.y, 11, way, C.bg); it.x = x + 7; }
    }
    h += leaders(g, items) + done.join(''); window.TAPE?.probe?.(S, sc, items);
    // the car: the speed sits on the tape
    const pw = tw - 20, px = tx + 10, n = S.mph == null ? '' : String(S.mph), ns = n.length > 2 ? g.speed * .69 : g.speed;
    h += rect(px, carT, pw, g.carH, C.bg, 0, `stroke="${parked ? C.g4 : C.w}" stroke-width="3"`);
    if (parked) h += T(cx, carC + 7, 'Parked', { s: 19, w: 600, d: 84, f: C.t2, a: 'middle' });
    else { const off = g.carH > 80 ? -9 : -7.5; h += T(cx, carC + off + ns * .355, n, { s: ns, w: 700, d: NUM, f: C.w, a: 'middle' }) + T(cx, carB - (g.carH > 80 ? 11 : 6), 'mph', { s: 19, w: 500, f: C.t2, a: 'middle' }); }
    return h;
  }

  // Leader lines: straight when the mark lies beside its tag, else one step in the gutter. Same order as the tags, so they never cross.
  function leaders(g, items) {
    const R = g.tx + g.tw, G = g.gx - R; let h = '';
    items = items.filter(it => !it.open);
    for (const it of items) { if (it.free) { it.ly = clamp(it.top + it.h / 2, ...it.free); it.x = it.beam(it.ly); } it.at = clamp(it.ly, it.top + 8, it.top + it.h - 8); }
    const down = items.filter(i => i.at > i.ly + .5), up = items.filter(i => i.at < i.ly - .5), step = (a, n) => R + G * (a + 1) / (n + 1);
    [...down].reverse().forEach((it, i) => it.tr = step(i, down.length)); up.forEach((it, i) => it.tr = step(i, up.length));
    const one = it => { const f = it.lead ? C.w : it.a.muted ? C.g4 : C.t3, w = it.lead ? 4 : 2.5, d = it.tr ? `M${r1(it.x)} ${r1(it.ly)}H${r1(it.tr)}V${r1(it.at)}H${g.gx}` : `M${r1(it.x)} ${r1(it.ly)}H${g.gx}`; return `<path d="${d}" fill="none" stroke="${C.bg}" stroke-width="${w + 5}"/><path d="${d}" fill="none" stroke="${f}" stroke-width="${w}"/>`; };
    for (const it of [...items].sort((a, b) => (a.lead ? 1 : 0) - (b.lead ? 1 : 0))) h += one(it);
    return h;
  }

  // ---------- tags
  const tone = it => it.a.muted || it.a.passed ? { n: C.t3, s: C.t3, m: C.t3 } : { n: C.w, s: C.t2, m: C.w };
  const trendRow = (x, y, a, s, f = toneOf(a)) => { const g = s * .95; return trendMark(x, y - s * .355, g, a, f) + T(x + g + 7, y, trendWord(a), { s, w: 700, f }); };
  const trendW = (a, s) => s * .95 + 7 + mw(trendWord(a), { s, w: 700 });
  // "in 17 s": the figure is what counts, the word tells what it is.
  const isEta = a => !!a.etaS && !a.muted;
  const etaW = (a, s) => mw('in', { s: Math.max(19, s * .82), w: 500 }) + s * .24 + mw(`${a.etaS} s`, { s, w: 700 });
  const eta = (x, y, a, s, f = C.w, end) => { if (end) x -= etaW(a, s); const q = Math.max(19, s * .82); return T(x, y, 'in', { s: q, w: 500, f }) + T(x + mw('in', { s: q, w: 500 }) + s * .24, y, `${a.etaS} s`, { s, w: 700, f }); };
  function edge(it, g) { return rect(g.gx, it.top, it.lead ? 5 : 3, it.h, it.lead ? C.w : it.a.muted ? C.g4 : C.t3); }
  // The whole tag is the key; the seat only shows it. Speaker = this one sounds, crossed = it does not.
  const muteSeat = (x, y, w, h, a, L, word) => { const off = a.muted || quiet, f = off && !word ? C.t3 : C.w, tw = word ? mw(word, { s: 20, w: 600 }) + 6 : 0, x0 = x + (w - 24 - tw) / 2; return (w < 30 ? '' : rect(x, y, w, h, L ? C.bg : C.g5, h / 2)) + icon(off ? 'soundoff' : 'sound', x0, y + (h - 24) / 2, 24, w < 30 && L ? C.bg : f) + (word ? T(x0 + 30, y + h / 2 + 7.1, word, { s: 20, w: 600, f: C.w }) : ''); };
  // Title strip: lit for the one that leads. Nothing else changes place when the lead changes.
  function head(it, g, h, is, ns, seat = 1) {
    if (g.gw < 220 && seat) is = 24; const a = it.a, L = it.lead, f = L ? C.bg : tone(it).n, x = g.gx, w = g.gw, y = it.top, mh = Math.min(h - 6, 30), tx = x + 11 + is + 7;
    let mW = seat === 2 ? 98 : 38, max = x + w - tx - (seat ? mW + 8 : 8), s = fit(title(a), max, { s: ns, w: 650 }), d = TXT; if (!seat) while (d > 76 && mw(title(a), { s, w: 650, d }) > max) d -= 2;
    if (seat && (s < ns - 1.5 || mw(title(a), { s, w: 650 }) > max + .5)) { mW = 26; max = x + w - tx - 35; s = ns; while (s > 19 && mw(title(a), { s, w: 650, d }) > max) { if (d > 78) d -= 2; else s -= .5; } } // narrow: the speaker without its plate
    return (L ? rect(x, y, w, h, C.w) : '') + icon(kindIcon(a), x + 11, y + (h - is) / 2, is, f, a.confidence === 'high' && !a.passed ? 'solid' : 'outline')
      + T(tx, y + h / 2 + s * .355, title(a), { s, w: 650, d, f }) + (seat ? muteSeat(x + w - mW - (mW < 30 ? 3 : 4), y + (h - (seat === 2 ? 38 : mh)) / 2, mW, seat === 2 ? 38 : mh, a, L, seat === 2 ? (a.muted ? 'Undo' : 'Mute') : '') : '');
  }
  function compact(it, g) { // three to five
    const a = it.a, t = tone(it), x = g.gx, w = g.gw, y = it.top, H = it.h, low = H < 104, th = low ? 27 : g.th, fr = low ? 21 : 25, r = Math.min(g.dr, (H - th - fr) / 2 - 1), top = (H - th - fr - 5) / .711, L = x + 12, E = x + w - 2, cy = y + th + (H - th - fr) / 2 + 1, by = y + H - (low ? 3 : 5), nx = L + 2 * r + 9, size = Math.min(top, (it.lead ? g.big : g.num) - (a.memory && w < 220 ? 3 : 0)), ts = low || w < 220 ? 20 : 22;
    let h = edge(it, g) + head(it, g, th, low ? 24 : 28, low ? 20 : 22) + dirMark(L + r, cy, r, a, t.m, C.g4) + distance(nx, cy, a, size, w - 2 * r - 22, t.n) + trendRow(L, by, a, ts);
    const side = a.ageMin != null ? [`${a.ageMin} min`, 'old'] : a.memory ? ['memory'] : a.altFt ? [thou(a.altFt), 'ft up'] : null;
    if (isEta(a)) h += eta(E, by, a, low ? 22 : 24, t.n, 1);
    else { let f = a.circling && !a.muted ? 'circling' : fact(a), o = { s: 20, w: 500 }; const room = w - 14 - trendW(a, ts) - 9; if (f && a.minFt && !a.coarse && !a.muted && mw(f, o) > room) { f = spanShort(a); o.d = 84; while (mw(f, o) > room && o.d > 76) o.d -= 2; if (mw(f, o) > room) o.s = 19; } if (f) h += T(E, by, f, { ...o, f: t.s, a: 'end' }); }
    if (side) { const p = parts(a), o = { s: 20, w: 500, f: t.s, a: 'end', d: 84 }, dx = nx + mw(p.n, { s: size, w: 700, d: NUM }), ux = dx + 4 + mw(p.u, { s: Math.max(22, size * .34), w: 600, d: NUM }), base = cy + size * .355, last = side.at(-1);
      if (side.length > 1) h += T(E, base - 21, side[0], o) + (E - mw(last, o) > ux + 4 ? T(E, base, last, o) : ''); else { if (E - mw(last, o) < dx + 6) Object.assign(o, { s: 19, d: 76 }); h += T(E, base - size * .711 + 14.5, last, o); } }
    return h;
  }
  function tall(it, g, solo) { // one or two
    const a = it.a, t = tone(it), x = g.gx, w = g.gw, y = it.top, L = x + 12, E = x + w - 2, th = solo ? 50 : 38, none = !!a.noDistance && a.kind !== 'r8'; let h = edge(it, g) + head(it, g, th, solo ? 38 : 30, solo ? 27 : 24, 0);
    const size = solo ? g.solo : it.lead ? g.pair : g.pair * .84, top = y + th + (solo ? 20 : 12), cap = none ? 32 : size * .711; h += distance(L, top + cap / 2, a, none ? 88 : size, w - 14, t.n);
    const f = a.kind === 'r8' ? 'No distance' : fact(a), it_ = isEta(a), fs = it_ ? (solo ? 36 : 28) : solo ? 23 : 22, fy = top + cap + (solo ? 18 : 16) + fs * .72; 
    const mk = w < 220 ? [84, 34] : solo ? [94, 40] : [92, 34], room = w - 14 - mk[0] - 6, o = { s: fs, w: 500 }; h += muteSeat(E - mk[0], fy - fs * .36 - mk[1] / 2, mk[0], mk[1], a, 0, a.muted ? 'Undo' : 'Mute');
    if (it_) h += eta(L, fy, a, fs, t.n); else if (f) { const q = mw(f, o) > room && a.minFt && !a.muted ? spanShort(a) : f; h += T(L, fy, q, { ...o, s: fit(q, room, o), f: t.s }); }
    const nar = w < 220, r = solo ? (nar ? 41 : 50) : nar ? 28 : 31, cy = y + it.h - r - 2, wx = L + 2 * r + 12, ww = x + w - wx, words = dirWord(a), s0 = nar ? (solo ? 24 : 21) : solo ? 27 : 23;
    h += dirMark(L + r, cy, r, a, t.m, C.g4);
    const at = words.indexOf(' ', words.length > 14 ? 7 : 0), ls = mw(words, { s: s0, w: 650 }) > ww && at > 0 ? [words.slice(0, at), words.slice(at + 1)] : [words];
    let ts = s0; while (ts > 20 && trendW(a, ts) > ww) ts -= .5; const rows = [...ls, null]; if (extra(a) && !(a.muted && ls.length > 1)) rows.push(0); const lh = s0 * 1.2, y0 = cy - (rows.length - 1) * lh / 2 + s0 * .355;
    rows.forEach((q, i) => h += q === 0 ? T(wx, y0 + i * lh, extra(a), { s: fit(extra(a), ww, { s: s0 - 3 }), f: t.s }) : q ? T(wx, y0 + i * lh, q, { s: fit(q, ww, { s: s0, w: 650 }), w: 650, f: t.n }) : trendRow(wx, y0 + i * lh, a, ts));
    return h;
  }
  function row(it, g) { // sideways, four or five: direction, distance, then name over trend, all on one plate so that a row is read as one
    const a = it.a, t = tone(it), x = g.gx, w = g.gw, y = it.top, H = it.h, cy = y + H / 2, r = Math.min(g.dr, H / 2 - 4), nx = x + 12 + 2 * r + 8, tight = w < 450, bx = nx + g.numW + (tight ? 9 : 14), E = x + w - 10, hh = Math.round(H * .5), k = g.rowS;
    let h = rect(x, y, w, H, C.g5) + edge(it, g) + dirMark(x + 12 + r, cy, r, a, t.m, C.g4) + distance(nx, cy, a, it.lead ? g.big : g.num, g.numW, t.n, 1);
    h += head({ ...it, h: hh }, { gx: bx, gw: x + w - bx, plate: C.bg }, hh, tight ? 24 : 28, tight ? 19 : 23, tight ? 0 : 1);
    const L = bx + 11, by = y + hh + (H - hh) / 2 + k * .355 + 1, f = fact(a), room = E - L - trendW(a, k); h += trendRow(L, by, a, k);
    let right = 0; if (isEta(a)) { const es = tight ? k : k * 1.18; right = etaW(a, es); h += eta(E, by, a, es, t.n, 1); } else if (f && mw(f, { s: k }) < room - 8) { right = mw(f, { s: k }); h += T(E, by, f, { s: k, f: t.s, a: 'end' }); }
    const q = extra(a).toLowerCase(), o = { s: k, d: 88 }, qx = L + trendW(a, k); if (q && !a.muted && mw(q, o) < room - right - 22) h += T((qx + E - right) / 2, by, q, { ...o, f: t.s, a: 'middle' });
    return h;
  }
  function wide(it, g) { // sideways, two or three: title strip, then direction, distance, words
    const a = it.a, t = tone(it), x = g.gx, w = g.gw, y = it.top, H = it.h, th = g.wth, r = Math.min(g.wdr, (H - th) / 2 - 3), cy = y + th + (H - th) / 2 + 1, nx = x + 14 + 2 * r + 11, wx = nx + g.wnw + 10, ww = x + w - wx - 2, s = g.wws, q = extra(a);
    let h = edge(it, g) + head(it, g, th, 28, 22) + dirMark(x + 14 + r, cy, r, a, t.m, C.g4) + distance(nx, cy, a, it.lead ? g.wbig : g.wnum, g.wnw, t.n);
    if (q) h += T(x + w - 54, y + th / 2 + 7.1, q, { s: 20, f: it.lead ? C.bg : t.s, a: 'end' });
    const f = fact(a), lines = [['t']]; if (isEta(a)) lines.push(['e']); else if (f) { if (mw(f, { s }) > ww && a.minFt && mw(spanShort(a), { s, d: 84 }) <= ww) lines.push(['s', spanShort(a)]); else if (mw(f, { s }) > ww && f.includes(' to ')) lines.push(...f.replace(' to ', ' to|').split('|').map(q => ['f', q])); else lines.push(['f', f]); }
    const lh = Math.min(s * 1.35, (H - th) / lines.length), y0 = cy - (lines.length - 1) * lh / 2 + s * .355;
    lines.forEach(([k, q], i) => { const yy = y0 + i * lh; h += k === 't' ? trendRow(wx, yy, a, s) : k === 'e' ? eta(wx, yy, a, s * 1.2, t.n) : T(wx, yy, q, { s, w: 500, d: k === 's' ? 84 : TXT, f: t.s }); });
    return h;
  }
  function soloWide(it, g) { // sideways, one: arrow and figure as large as the room allows, the words in one line under them
    const a = it.a, t = tone(it), x = g.gx, w = g.gw, y = it.top, H = it.h, th = g.sth, ft = g.sft, r = (H - th - ft) / 2 - 8, cy = y + th + (H - th - ft) / 2 + 2, nx = x + 16 + 2 * r + 20, by = y + H - ft * .22, q = extra(a); let s = g.sws;
    const all = s => mw(dirWord(a), { s, w: 700 }) + trendW(a, s) + (isEta(a) ? etaW(a, s * 1.15) : mw(fact(a), { s })) + (q ? mw(q, { s }) + s : 0) + 2 * s; while (s > 19 && all(s) > w - 22) s -= .5;
    let h = edge(it, g) + head(it, g, th, g.sic, g.snm, 2) + dirMark(x + 16 + r, cy, r, a, t.m, C.g4) + distance(nx, cy, a, g.sbig, x + w - nx - 4, t.n), wx = x + 16;
    const put = (q, o) => { h += T(wx, by, q, o); wx += mw(q, o) + s; };
    put(dirWord(a), { s, w: 700, f: t.n }); h += trendRow(wx, by, a, s); wx += trendW(a, s) + s;
    if (isEta(a)) { h += eta(wx, by, a, s * 1.15, t.n); wx += etaW(a, s * 1.15) + s; } else if (fact(a)) put(fact(a), { s, w: 500, f: t.s }); if (q) put(q, { s, w: 500, f: t.s });
    return h;
  }

  // ---------- keys
  function key(k, x, y, w, h, word, ic, lit, r = h / 2) {
    const f = lit ? C.bg : C.w, is = ic ? 28 : 0, s = word ? fit(word, w - 14 - (ic ? 37 : 0), { s: 23, w: 600 }) : 23, tw = word ? mw(word, { s, w: 600 }) : 0, gap = word && ic ? 9 : 0, x0 = x + (w - is - gap - tw) / 2;
    return `<g data-touch="${k}" role="button" aria-label="${k}">` + rect(x, y, w, h, lit ? C.w : C.g5, r) + (ic ? icon(ic, x0, y + (h - is) / 2, is, f) : '') + (word ? T(x0 + is + gap, y + h / 2 + s * .355, word, { s, w: 600, f }) : '') + '</g>';
  }
  const counts = items => ({ ahead: items.filter(i => i.p === 'ahead').length, behind: items.filter(i => i.p === 'behind').length, live: items.filter(i => !i.a.muted).length });
  const muteKey = S => S.soundOff ? ['Sound off', 'soundoff', true] : ['Mute all', 'sound', false];

  // ---------- frames
  const seatsOf = new Map(); // scene id -> { alert id: top }, so that the next moment can start from the last one
  function make(S) {
    C = S.night ? NIGHT : DAY; quiet = !!S.soundOff; const [W, H] = S.size.split('x').map(Number), land = W > H, n = S.alerts.length, lead = S.leader || S.alerts.find(a => !a.muted)?.id;
    const small = land ? W < 700 : H < 700, g = land ? (small ? landS() : landL()) : small ? portS() : portL(); Object.assign(g, { W, H });
    const lab = S.edition === 'lab', reserve = S.deaf ? (n > 3 ? 64 : g.note) : lab ? g.lab : 0;
    const sc = scaleOf(g), items = S.alerts.map(a => { const p = place(a), s = p === 'behind' ? 'down' : 'up'; const was = seatsOf.get(S.after)?.[a.id]; const y = p === 'beside' || p === 'unknown' ? sc.carC : a.noDistance ? (p === 'ahead' ? (g.sTop + sc.carT) / 2 : (g.sBot + sc.carB) / 2) : sc[s](a.ft ?? Math.sqrt(a.minFt * a.maxFt)); return { a, p, y, was, lead: a.id === lead }; }).sort((a, b) => a.y - b.y);
    const bottom = g.bot - reserve, fm = g.format(n, bottom - g.top, S.alerts[0]), tops = seats(items, g.top, bottom, fm.h, fm.gap, sc); items.forEach((it, i) => { it.top = tops[i]; it.h = fm.h; }); seatsOf.set(S.id, Object.fromEntries(items.map(it => [it.a.id, it.top])));
    let h = rect(0, 0, W, H, C.bg) + tape(g, sc, S, items);
    for (const it of items) h += `<g data-touch="Mute ${it.a.name}" data-alert role="button" aria-label="${esc(say1(it.a))}. Tap to mute."><rect x="${g.gx}" y="${it.top}" width="${g.gw}" height="${it.h}" fill="transparent"/>${fm.draw(it, g, fm.solo)}</g>`;
    return h + g.chrome(S, g, sc, items, { land, small, lab, bottom });
  }

  // Upright: the tape at the left with Stop under it, the tags at the right with Mute all under them.
  const portL = () => ({ tx: 60, tw: 86, gx: 164, gw: 240, top: 68, bot: 803, sTop: 78, sBot: 768, carH: 98, zero: 14, speed: 52, th: 34, dr: 26, big: 74, num: 60, solo: 124, pair: 96, note: 116, lab: 76, head: 57, foot: 799, keyY: 815, keyH: 72, k: [[8, 138], [164, 152], [326, 78]],
    format: (n, room, a) => n <= 1 ? { h: a?.noDistance ? 284 : 330, gap: 0, draw: tall, solo: true } : n === 2 ? { h: 238, gap: 16, draw: tall } : { h: Math.min(136, Math.floor((room - 13 * (n - 1)) / n)), gap: 13, draw: compact }, chrome: portChrome });
  const portS = () => ({ ...portL(), tx: 58, tw: 72, gx: 146, gw: 208, top: 62, bot: 548, sTop: 72, sBot: 520, carH: 80, zero: 10, speed: 42, th: 30, dr: 21, big: 72, num: 56, solo: 108, pair: 84, note: 66, lab: 69, head: 54, foot: 546, keyY: 556, keyH: 62, k: [[6, 124], [146, 136], [290, 64]],
    format: (n, room, a) => n <= 1 ? { h: a?.noDistance ? 276 : 318, gap: 0, draw: tall, solo: true } : n === 2 ? { h: 226, gap: 12, draw: tall } : { h: Math.min(116, Math.floor((room - 10 * (n - 1)) / n)), gap: n > 4 ? 6 : 10, draw: compact } });
  function portChrome(S, g, sc, items, { lab, bottom, small }) {
    const c = counts(items), R = g.tx + g.tw, x = g.gx, e = x + g.gw; let h = '';
    if (S.parked) return parkedP(S, g, sc);
    // the ends of the tape are named, and count what lies there
    const end = (n, word, y) => T(R, y, n ? `${n} ${word}` : word[0].toUpperCase() + word.slice(1), { s: 20, w: n ? 700 : 500, f: n ? C.w : items.length ? C.t3 : C.t2, a: 'end' }); h += end(c.ahead, 'ahead', g.head) + end(c.behind, 'behind', g.foot);
    if (items.length) {
      h += T(x, g.head, `${items.length} alert${items.length === 1 ? '' : 's'}`, { s: 22, w: 700, f: C.w });
      const m = S.hidden?.muted || items.length - c.live, r = S.r8 ? 'R8 linked' : m ? `${S.hidden?.muted ? '+' : ''}${m} muted` : ''; if (r) h += T(e, g.head, r, { s: 20, w: 500, f: C.t2, a: 'end' });
    } else h += T(x, sc.carC - 6, 'Listening', { s: 40, w: 650, f: C.w }) + T(x, sc.carC + 26, 'No alerts', { s: 24, w: 500, f: C.t2 });
    if (S.deaf) h += note(S, x, bottom + 10, g.gw, g.bot - bottom - 10);
    if (lab) h += key('Save signals', x, bottom + 10, g.gw, g.lab - 12, 'Save signals', 'save');
    const [a, b, d] = g.k, [mw1, mi, ml] = muteKey(S);
    return h + key('Stop', a[0], g.keyY, a[1], g.keyH, 'Stop', 'stop') + key(S.soundOff ? 'Sound on' : 'Mute all', b[0], g.keyY, b[1], g.keyH, mw1, mi, ml) + key('Map, Logs, Setup', d[0], g.keyY, d[1], g.keyH, '', 'menu');
  }
  function note(S, x, y, w, h) { // deaf: broken frame, words first
    const s = fit(S.deaf.title, w - 74, { s: 26, w: 700 }); return `<rect x="${x + 1.5}" y="${y + 1.5}" width="${w - 3}" height="${h - 3}" fill="${C.bg}" stroke="${C.w}" stroke-width="3" stroke-dasharray="12 8"/>` + icon('bluetoothoff', x + 14, y + (h > 90 ? 16 : (h - 40) / 2), 40, C.w) + T(x + 62, h > 90 ? y + 34 : y + h / 2 + s * .355, S.deaf.title, { s, w: 700 }) + (h > 90 ? T(x + 62, y + 61, 'Most signals', { s: 20, f: C.t2 }) + T(x + 62, y + 84, 'are not heard', { s: 20, f: C.t2 }) : '');
  }
  function parkedP(S, g, sc) {
    const x = g.gx, w = g.gw; let h = T(x, g.head, S.edition === 'lab' ? 'Sentinel R8' : 'Harkway', { s: 22, w: 700 });
    h += T(x, 330, 'Not listening', { s: 38, w: 650 }) + T(x, 364, 'Bluetooth, Wi-Fi', { s: 22, f: C.t2 }) + T(x, 392, 'and GPS are on', { s: 22, f: C.t2 });
    h += `<g data-touch="Start">` + rect(x, sc.carC - 66, w, 132, C.w, 66) + T(x + w / 2, sc.carC + 46 * .355, 'Start', { s: 46, w: 700, f: C.bg, a: 'middle' }) + '</g>';
    const y = g.keyY, ws = [['Drive', 122, 'drive'], ['Map', 78], ['Logs', 86], ['Setup', 98]]; let kx = 14; h += rect(8, y, g.W - 16, g.keyH, C.g5, 36);
    ws.forEach(([t, kw, ic], i) => { h += `<g data-touch="${t}">` + (i ? rect(kx, y + 6, kw, g.keyH - 12, 'transparent') : rect(kx, y + 6, kw, g.keyH - 12, C.g4, 30)) + (ic ? icon(ic, kx + 16, y + 22, 28, C.w) + T(kx + 52, y + 44, t, { s: 22, w: 650 }) : T(kx + kw / 2, y + 44, t, { s: 22, w: 550, f: C.t2, a: 'middle' })) + '</g>'; kx += kw; });
    return h;
  }

  // Sideways: loose keys on the driver's side, the tape, one line per alert.
  const landL = () => ({ tx: 190, tw: 84, gx: 294, gw: 607, top: 34, bot: 388, sTop: 42, sBot: 380, carH: 68, zero: 9, speed: 46, dr: 28, big: 74, num: 60, numW: 194, ri: 42, rowS: 20, wth: 36, wdr: 34, wbig: 84, wnum: 72, wnw: 250, wws: 24, sth: 54, sft: 54, sbig: 190, sic: 40, snm: 32, sws: 32, note: 66, lab: 0, k: [14, 110], keyT: 100, keyH: 88, keyG: 12,
    format: (n, room) => n <= 1 ? { h: 312, gap: 0, draw: soloWide } : n <= 3 ? { h: Math.min(112, Math.floor((room - 10 * (n - 1)) / n)), gap: 10, draw: wide } : { h: Math.min(65, Math.floor((room - 7 * (n - 1)) / n)), gap: 7, draw: row }, chrome: landChrome });
  const landS = () => ({ ...landL(), tx: 156, tw: 70, gx: 242, gw: 390, top: 30, bot: 338, sTop: 38, sBot: 330, carH: 62, zero: 8, speed: 38, dr: 25, big: 50, num: 44, numW: 128, ri: 30, rowS: 19, wth: 32, wdr: 28, wbig: 72, wnum: 60, wnw: 186, wws: 20, sth: 44, sft: 40, sbig: 130, sic: 34, snm: 26, sws: 24, k: [8, 88], keyT: 80, keyH: 80, keyG: 8,
    format: (n, room) => n <= 1 ? { h: 214, gap: 0, draw: soloWide } : n <= 3 ? { h: Math.min(98, Math.floor((room - 8 * (n - 1)) / n)), gap: 8, draw: wide } : { h: Math.floor((room - 5 * (n - 1)) / n), gap: 5, draw: row } });
  function landChrome(S, g, sc, items, { small, bottom, lab }) {
    const c = counts(items), x = g.k[0], w = g.k[1]; let h = '';
    if (items.length) {
      const m = S.hidden?.muted || items.length - c.live; h += T(x + 2, small ? 48 : 54, `${items.length} alert${items.length === 1 ? '' : 's'}`, { s: 22, w: 700 });
      h += T(x + 2, small ? 70 : 80, m ? `${S.hidden?.muted ? '+' : ''}${m} muted` : c.ahead ? `${c.ahead} ahead` : c.behind ? `${c.behind} behind` : '', { s: 20, w: 500, f: C.t2 });
    } else h += T(g.gx + 14, sc.carC - 4, 'Listening', { s: 44, w: 650 }) + T(g.gx + 14, sc.carC + 32, S.road || 'No alerts', { s: 27, w: 500, f: C.t2 }) + T(g.gx + 14, g.sTop + 28, 'Ahead', { s: 22, w: 500, f: C.t2 }) + T(g.gx + 14, g.sBot - 13, 'Behind', { s: 22, w: 500, f: C.t2 });
    const [t, i, l] = muteKey(S), K = (j) => g.keyT + j * (g.keyH + g.keyG);
    return h + key('Stop', x, K(0), w, g.keyH, 'Stop', small ? '' : 'stop', 0, 28) + key(S.soundOff ? 'Sound on' : 'Mute all', x, K(1), w, g.keyH, t, '', l, 28) + key('Map, Logs, Setup', x, K(2), w, g.keyH, '', 'menu', 0, 28);
  }

  window.TAPE = { make, probe: null, draw(list = window.SCENES) {
    cache.clear();
    for (const S0 of list) { const S = S0.id === 'five2-p' ? { ...S0, after: 'five-p' } : S0; const f = document.querySelector(`[data-frame="${S.id}"]`); if (!f) continue; const [W, H] = S.size.split('x'); f.style.setProperty('--kit-sb', S.night ? '#9B9EA0' : '#D3D6D9'); f.style.setProperty('--kit-nav', S.night ? '#4C5054' : '#A9AEB2'); f.querySelector(':scope>svg')?.remove(); f.insertAdjacentHTML('afterbegin', `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" style="display:block">${make(S)}</svg>`); }
  } };
})();
