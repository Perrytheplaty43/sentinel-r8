/* ZONES. The screen is the car's surroundings: ahead above the car, behind below it, beside to its left and right.
 * Place says the direction three times: the zone, the side a tile leans to, and the mark on its outer edge.
 *   edge mark  arrow = known within 15 degrees, arc = somewhere in there (as wide as the doubt)
 *   tail       to the one scale at the left: dot = measured, bar = from min to max
 * Every tile has the same order inside: kind, number over how sure it is, trend; below them the name.
 * Beside and unknown lie AROUND the car, never above it: beside = lit ends left and right, unknown = a broken ring with the car inside.
 * The car, the scale and every key have fixed seats. A zone lays out only itself: nothing behind can move anything ahead. */
(() => {
  const K = '#000000', W = '#ffffff', g1 = '#262626', g2 = '#4d4d4d', g3 = '#999999', g4 = '#c4c4c4'; // black, white, four greys
  const CAP = .7, rad = Math.PI / 180, r1 = v => Math.round(v * 10) / 10, clamp = (v, a, b) => Math.min(b, Math.max(a, v));

  /* ---------- seats, one set per screen size ---------- */
  const GEO = {
    '412x915': { W: 412, H: 915, x0: 76, x1: 404, ax: 60, A: [68, 492], car: [500, 604], half: 46, B: [612, 806], z: 18, steps: [170, 130, 95, 70], one: 300, speed: 64, state: [36, 64], wing: 8, lean: 32, band: 62, uRow: 100, uDn: 42 },
    '360x640': { W: 360, H: 640, x0: 72, x1: 352, ax: 57, A: [62, 364], car: [370, 446], half: 40, B: [452, 548], z: 14, steps: [116, 90, 66], one: 214, speed: 48, state: [34, 60], small: true, wing: 8, lean: 24, uRow: 72, uDn: 38 },
    '915x412': { W: 915, H: 412, x0: 222, x1: 892, ax: 206, A: [26, 226], car: [232, 308], half: 62, B: [314, 400], z: 12, steps: [104, 76, 53, 40], one: 150, speed: 56, land: true, col: [12, 136], lean: 96, uRow: 60, uDn: -1 },
    '640x360': { W: 640, H: 360, x0: 182, x1: 626, ax: 167, A: [24, 200], car: [206, 274], half: 50, B: [280, 350], z: 12, steps: [90, 66, 46, 36], one: 130, speed: 46, land: true, small: true, col: [8, 108], lean: 60, uRow: 52, uDn: -1 },
  };
  const TICKS = [[100, '100 ft'], [300, '300'], [1000, '1,000'], [2640, '0.5 mi'], [10560, '2 mi'], [31680, '6 mi']];

  /* ---------- drawing helpers ---------- */
  let out = [];
  const put = s => out.push(s);
  const probe = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); probe.setAttribute('class', 'z'); probe.style.cssText = 'visibility:hidden;width:0;height:0';
  const pt = document.createElementNS('http://www.w3.org/2000/svg', 'text'); probe.append(pt); document.body.append(probe);
  let cache = {};
  const tw = (s, size, w = 600) => { const k = w + s; if (cache[k] == null) { pt.setAttribute('style', `font-size:100px;font-weight:${w};white-space:pre`); pt.textContent = s; cache[k] = pt.getComputedTextLength() / 100; } return cache[k] * size; };
  const text = (s, x, y, size, o = {}) => put(`<text x="${r1(x)}" y="${r1(y)}" font-size="${r1(size)}" font-weight="${o.w ?? 600}" fill="${o.c ?? W}"${o.a ? ` text-anchor="${o.a}"` : ''}${o.alert ? ' data-alert' : ''}>${s}</text>`);
  const rect = (x, y, w, h, r, fill, extra = '') => put(`<rect x="${r1(x)}" y="${r1(y)}" width="${r1(w)}" height="${r1(h)}" rx="${r}" fill="${fill}" ${extra}/>`);
  const path = (d, fill, extra = '') => put(`<path d="${d}" fill="${fill}" ${extra}/>`);
  const icon = (k, x, y, size, c, mode = 'solid') => put(`<g transform="translate(${r1(x)} ${r1(y)}) scale(${size / 48})" style="color:${c}">${HK.glyph(k, size < 40 ? mode + '24' : mode)}</g>`);
  const fit = (s, size, w, max) => Math.min(size, size * max / tw(s, size, w));

  /* ---------- what the engine knows -> what is drawn ---------- */
  const zoneOf = a => a.rel === 'unknown' ? 'U' : a.rel.startsWith('ahead') ? 'A' : a.rel.startsWith('behind') ? 'B' : a.sideKnown === false || (a.bearing == null && a.rel === 'beside') ? 'LR' : (a.bearing < 0 || / left/.test(a.rel)) ? 'L' : 'R';
  const sector = a => {
    if (a.bearing != null) return { c: a.bearing, d: a.bearingUnc, point: a.bearingUnc <= 15 };
    const back = a.rel.startsWith('behind'), side = / left/.test(a.rel) ? -1 : / right/.test(a.rel) ? 1 : 0;
    return { c: back ? 180 - side * 45 : side * 45, d: a.bearingUnc ?? (side ? 37.5 : 55), point: false };
  };
  const lateral = a => { const s = sector(a); return Math.sin(s.c * rad); };
  const laneOf = a => / left/.test(a.rel) || lateral(a) < -.34 ? 'L' : / right/.test(a.rel) || lateral(a) > .34 ? 'R' : 'M';
  const dist = a => a.ft ?? (a.minFt != null ? Math.sqrt(a.minFt * a.maxFt) : Infinity);
  const comma = s => s.replace(/(\d)(\d{3})(?!\d)/g, '$1,$2');
  const span = a => a.minFt == null ? '' : a.maxFt >= 5280 ? `${(a.minFt / 5280).toFixed(1)}–${(a.maxFt / 5280).toFixed(1)} mi` : comma(`${a.minFt}–${a.maxFt} ft`);
  const num = a => { if (a.kind === 'r8') return { m: a.name, u: '' }; if (!a.say) return { m: 'No distance', u: '', words: true }; const s = comma(a.say), i = s.lastIndexOf(' '); return { m: s.slice(0, i), u: s.slice(i + 1) }; };
  const kindIcon = a => a.memory ? 'memory' : a.kind;
  const iconMode = a => a.confidence === 'high' && !a.muted && !a.passed ? 'solid' : 'outline';
  const title = a => a.kind === 'r8' ? `R8, ${a.ghz} GHz` : a.name;
  const sure = a => a.exact ? `± ${a.errFt} ft` : a.coarse ? '' : a.minFt != null ? span(a) : 'No distance'; // measured, or from - to
  const details = a => (a.muted ? [`Muted ${a.muted}`, a.muted] : a.silentS ? [`Heard ${a.silentS} s ago`, `${a.silentS} s ago`] : a.kind === 'aircraft' ? [`${a.circling ? 'Circling, ' : ''}${comma(String(a.altFt))} ft up`, `${comma(String(a.altFt))} ft up`] : a.kind === 'report' ? [`${a.ageMin} min old`] : a.memory ? ['From memory', 'memory'] : []);
  const trendWord = a => a.passed ? 'passed' : a.trend === 'closer' ? (a.etaS != null ? `${a.etaS} s` : a.fastClosing ? 'closing fast' : 'closer') : a.trend;

  const skin = (s, a, lead) => {
    const hi = s.night ? g4 : W;
    if (lead) return { fill: hi, text: K, sub: g1, mark: hi };
    if (a.muted || a.passed) return { fill: K, stroke: g3, text: g4, sub: g4, mark: g3, quiet: true };
    return { fill: g1, text: hi, sub: g4, mark: hi };
  };

  /* ---------- parts ---------- */
  // Trend: chevrons in the direction the thing moves on this picture. Two = closer, one = away, two level bars = steady.
  const chevrons = (cx, cy, g, a, zone, c) => {
    const sw = Math.max(3.5, g * .15), P = d => put(`<path d="${d}" fill="none" stroke="${c}" stroke-width="${r1(sw)}" stroke-linejoin="round" stroke-linecap="round"/>`);
    if (a.trend === 'steady') { for (const k of [-1, 1]) P(`M${r1(cx - g / 2)} ${r1(cy + k * g * .17)}h${g}`); return; }
    const closer = a.trend === 'closer', n = closer ? (a.fastClosing ? 3 : 2) : 1, step = g * .4, hh = g * .32;
    if (zone === 'A' || zone === 'B') { // up or down
      const dn = (zone === 'A') === closer ? 1 : -1;
      for (let i = 0; i < n; i++) { const y = cy + (i - (n - 1) / 2) * step; P(`M${r1(cx - g / 2)} ${r1(y - dn * hh / 2)}L${r1(cx)} ${r1(y + dn * hh / 2)}L${r1(cx + g / 2)} ${r1(y - dn * hh / 2)}`); }
    } else for (const k of [-1, 1]) { // from both sides, inward or outward
      const x = cx + k * g * .38, t = (closer ? -k : k) * hh / 2; P(`M${r1(x - t)} ${r1(cy - g * .36)}L${r1(x + t)} ${r1(cy)}L${r1(x - t)} ${r1(cy + g * .36)}`);
    }
  };
  const trendW = (a, g, f) => Math.max(g + 4, tw(trendWord(a), f, 700));
  const trend = (cx, top, a, zone, g, f, sk, gap = 7) => { const gh = g * .74; chevrons(cx, top + gh / 2, g, a, zone, sk.text); text(trendWord(a), cx, top + gh + gap + f * CAP, f, { a: 'middle', c: sk.text, w: 700, alert: 1 }); return gh + gap + f * CAP; };
  // Signal strength, 8 rising bars.
  const signal = (x, y, w, h, n, sk) => { const b = (w - 7 * 2.5) / 8; for (let i = 0; i < 8; i++) { const hh = h * (.4 + .6 * i / 7); rect(x + i * (b + 2.5), y + h - hh, b, hh, .8, i < n ? sk.text : sk.fill === g1 ? g2 : g3); } };

  const number = (a, n, x, base, anchor, sk) => { // returns width
    const v = num(a), u = Math.max(19, n * .4), wm = tw(v.m, n, 700), w = wm + (v.u ? n * .09 + tw(v.u, u, 600) : 0), l = anchor === 'M' ? x - w / 2 : anchor === 'R' ? x - w : x;
    text(v.m, l, base, n, { w: 700, c: sk.text, alert: 1 }); if (v.u) text(v.u, l + wm + n * .09, base, u, { w: 600, c: sk.text, alert: 1 }); return w;
  };
  const numW = (a, n) => { const v = num(a), u = Math.max(19, n * .4); return tw(v.m, n, 700) + (v.u ? n * .09 + tw(v.u, u, 600) : 0); };
  const fitNum = (a, n, max) => { let k = n; while (k > 30 && numW(a, k) > max) k -= 1; return k; };

  // The edge mark, in the dark strip outside the tile. Bearing known within 15 degrees: an arrow at its place, turned to its bearing.
  // Else an arc as wide as the doubt. x = sin(bearing), as if the things stood on a ring round the car.
  const edgeMark = (r, a, zone, half, cx, mz, c, rim, quiet) => {
    if (rim) { /* a dark edge */ const h0 = out.length; edgeMark(r, a, zone, half, cx, mz, K); out[h0] = out[h0].replace('/>', ` style="stroke:${K};stroke-width:${rim === 1 ? 7 : sector(a).point ? 14 : mz * .3 + 12};stroke-linejoin:round"/>`); return; }
    const s = sector(a), up = zone === 'A' ? -1 : 1, y = up < 0 ? r.y : r.y + r.h, X = b => cx + Math.sin(b * rad) * half;
    if (s.point) {
      const t = s.c * rad, co = Math.abs(Math.cos(t)), si = Math.abs(Math.sin(t)), low = .5 * co + .135 * si, L = Math.min((mz - 6) / (low + Math.max(.5 * co, .37 * si)), (mz - 6) * 1.08), hw = L * .37, sw = L * .135, hh = L * .5;
      const x = clamp(X(s.c), r.x + L * .55, r.x + r.w - L * .55), my = y + up * (L * low - 1.5); // it stands on its own tile
      if (c !== K && r.w > 1.9 * half && !quiet) { // nearly straight: a thin ring with straight ahead marked shows how little it leans
        const z0 = up < 0 ? 0 : 180, ry = Math.min(mz * .3, 14), yy = b => y + up * (6 + ry * Math.abs(Math.cos(b * rad))), seg = [[], []]; for (let b = z0 - 60; b <= z0 + 60; b += 2) { const q = X(b); if (Math.abs(q - x) > L * .52) seg[q < x ? 0 : 1].push(`${r1(q)} ${r1(yy(b))}`); }
        for (const g of seg) if (g.length > 1) path('M' + g.join('L'), 'none', `stroke="${g2}" stroke-width="3" stroke-linecap="round"`); if (Math.abs(cx - x) > L * .45) rect(cx - 1.5, yy(z0) - 5, 3, 10, 0, g3);
      }
      path(`M0 ${r1(-L / 2)}L${r1(hw)} ${r1(-L / 2 + hh)}H${r1(sw)}V${r1(L / 2)}H${r1(-sw)}V${r1(-L / 2 + hh)}H${r1(-hw)}Z`, c, `transform="translate(${r1(x)} ${r1(my)}) rotate(${s.c})"`);
    } else {
      const th = clamp(mz * .3, 7, 18), cs = [Math.abs(Math.cos((s.c - s.d) * rad)), Math.abs(Math.cos((s.c + s.d) * rad)), Math.abs(Math.cos(s.c * rad))], lo = Math.min(...cs), hi = Math.max(...cs, lo + .05), ry = Math.min((mz - 12 - th) / (hi - lo), half * .6), pts = [];
      for (let i = 0; i <= 24; i++) { const b = s.c - s.d + 2 * s.d * i / 24; pts.push(`${r1(clamp(X(b), r.x + 2, r.x + r.w - 2))} ${r1(y + up * (4 + th / 2 + ry * (Math.abs(Math.cos(b * rad)) - lo)))}`); }
      path('M' + pts.join('L'), 'none', `stroke="${c}" stroke-width="${r1(th)}" stroke-linejoin="round"`);
    }
  };
  // The tail: from the tile to its place on the scale. Point = exact, mouth = from min to max.
  const tail = (r, a, zone, G, off, sk) => {
    if (dist(a) === Infinity) return;
    const y0 = zone === 'A' ? G.car[0] : G.car[1], up = zone === 'A' ? -1 : 1, ax = G.ax, sg = 1, Y = f => y0 + up * off(f);
    const ya = a.exact ? Y(a.ft) : Y(a.maxFt), yb = a.exact ? Y(a.ft) : Y(a.minFt), lo = Math.min(ya, yb), hi = Math.max(ya, yb), edge = r.x;
    const k = Math.min(r.h / 2 - 8, a.exact ? 9 : Math.max(10, (hi - lo) / 2 * .8)), mid = clamp((lo + hi) / 2, r.y + k + 8, r.y + r.h - k - 8), X = ax + sg * 5;
    path(`M${X} ${r1(lo)}L${edge + sg} ${r1(mid - k)}V${r1(mid + k)}L${X} ${r1(hi)}Z`, sk.fill === K ? K : sk.fill === g1 ? g2 : sk.fill, sk.stroke ? `stroke="${sk.stroke}" stroke-width="2.5"` : '');
    if (a.exact) rect(ax - 6, lo - 4, 14, 8, 4, sk.quiet ? g4 : sk.mark, `stroke="${K}" stroke-width="2"`); else { rect(ax - 5, lo, 10, hi - lo, 3, sk.mark); const e = Y(a.ft ?? Math.sqrt(a.minFt * a.maxFt)); rect(ax - 5, e - 1.5, 10, 3, 0, K); }
  };

  // "Mute" is a key, so it looks like one and says so. Only the leader carries it; a tap on any tile does the same.
  const muteKey = (xr, cy, h, f, s) => { const w = tw('Mute', f, 700) + h * .72; rect(xr - w, cy - h / 2, w, h, h * .32, s.night ? g3 : g4); text('Mute', xr - w / 2, cy + f * CAP / 2, f, { a: 'middle', w: 700, c: K }); return w; };
  const muteW = (h, f) => tw('Mute', f, 700) + h * .72;

  // The inside of every tile. Upper part: kind | number over how sure | trend. Lower line: name, detail, signal, key.
  const body = (s, r, a, zone, lead, sk) => {
    const h = r.h, big = h > 126, slim = h < 86, pad = slim ? 10 : big ? 15 : 12, L = r.x + pad, R = r.x + r.w - pad, sr = sure(a);
    const f2 = slim ? 20 : big && !a.muted ? 25 : 22, f3 = big ? 27 : slim ? 20 : 23, I = slim ? Math.min(38, h * .54) : big ? 60 : 47, tg = big ? 42 : slim ? (h < 68 ? 22 : 26) : 34, tl = big ? 26 : slim ? (h < 68 ? 19 : 20) : 22, tgap = slim ? 5 : 7, word = trendWord(a), flat = slim && r.w > 285, x1 = L + I + (slim ? 8 : 12);
    const tcw = flat ? tg + 6 + tw(word, tl, 700) : Math.max(tg, tw(word, tl, 700)), xm = R - tcw - (slim ? 8 : 10), two = !slim && sr, gaps = slim ? 22 : big ? 48 : lead ? 25 : 33; // the leader's number is the largest, its place is the same
    const n = fitNum(a, Math.min(big ? 92 : lead ? 73 : 66, (h - f2 * CAP - (two ? f3 * CAP : 0) - gaps) / CAP), xm - x1);
    const g = (h - n * CAP - f2 * CAP - (two ? f3 * CAP : 0)) / (two ? 4 : 3), y1 = r.y + g + n * CAP, y2 = y1 + g + f3 * CAP, yb = r.y + h - g, up0 = r.y + Math.min(g, 9), up1 = yb - f2 * CAP - Math.min(g, 9), cy = (up0 + up1) / 2;
    icon(kindIcon(a), L, cy - I / 2, I, sk.text, iconMode(a));
    const nw = number(a, n, x1, y1, 'L', sk), inline = slim && sr && x1 + nw + 9 + tw(sr, f3, 700) <= xm;
    if (two) text(sr, x1 + 1, y2, f3, { w: 700, c: sk.text, alert: 1 }); else if (inline) text(sr, x1 + nw + 9, y1, f3, { w: 700, c: sk.text, alert: 1 });
    if (flat) { chevrons(R - tcw + tg / 2, cy, tg, a, zone, sk.text); text(word, R - tcw + tg + 6, cy + tl * CAP / 2, tl, { w: 700, c: sk.text, alert: 1 }); } else trend(R - tcw / 2, cy - (tg * .74 + tgap + tl * CAP) / 2, a, zone, tg, tl, sk, tgap);
    // the lower line: what does not fit goes, the least needed first
    const kh = slim ? 26 : big ? 36 : 27, kf = slim ? 19 : big ? 23 : 20, sw = big ? 58 : 46, sh = f2 * CAP, mid = sr && slim && !inline ? sr : '', nm = tw(title(a), f2, 600), room = R - L - nm - (mid ? 12 + tw(mid, f2, 700) : 0), D = details(a); let use = null;
    const both = [...D.map(d => [d, 1]), ...D.map(d => [d, 0]), ['', 1], ['', 0]], order = a.silentS ? D.map(d => [d, 0]) : a.muted ? [...D.flatMap(d => [[d, 1], [d, 0]])] : both;
    for (const k of lead && !a.muted ? [1, 0] : [0]) for (const [d, q] of order) { if (q && (!a.strength || (slim && !flat)) || use) continue; const w = (d ? 12 + tw(d, f2, a.muted ? 700 : 600) + (a.muted ? 28 : 0) : 0) + (q ? 14 + sw : 0) + (k ? 12 + muteW(kh, kf) : 0); if (w <= room + 1) use = [d, q, k]; }
    const [d, q, k] = use ?? ['', 0, 0]; let x = L; text(title(a), x, yb, f2, { c: sk.text, alert: 1 }); x += nm + 12;
    if (mid) { text(mid, x, yb, f2, { w: 700, c: sk.text, alert: 1 }); x += tw(mid, f2, 700) + 12; }
    let xr = R; if (k) xr -= muteKey(R, Math.min(yb - f2 * CAP / 2, r.y + h - kh / 2 - (slim ? 3 : 5)), kh, kf, s) + 12; if (q) { signal(xr - sw, yb - sh, sw, sh, a.strength, sk); xr -= sw + 14; }
    if (d) { if (a.muted) { x = R - tw(d, f2, 700); icon('soundoff', x - 28, yb - f2 * CAP / 2 - 12, 24, sk.text); } text(d, x, yb, f2, { w: a.muted ? 700 : 600, c: sk.sub, alert: 1 }); }
  };
  const where = a => { const w = a.rel.replace(' ', ' '); return w[0].toUpperCase() + w.slice(1); };
  // One alert alone in its zone: the same order, larger, and the direction also in words.
  const hero = (s, r, a, zone, lead) => { // signal at the end of the line that says how sure
    if (r.h < 236) { // number | kind, name over how sure | trend, signal, key
      const sk = skin(s, a, lead), pad = 16, L = r.x + pad, R = r.x + r.w - pad, k = r.h / 200, n = fitNum(a, 104 * k, R - L), I = 54 * k, tx = L + I + 14, kh = 42 * k, kf = 24 * k, f = Math.min(28 * k, fit(title(a), 30 * k, 700, R - tx)), g = (r.h - n * CAP - I - kh) / 4, y1 = r.y + g + n * CAP, y2 = y1 + g, ym = y2 + I + g + kh / 2, tg = 42 * k, tf = 30 * k, word = trendWord(a);
      number(a, n, L, y1, 'L', sk); icon(kindIcon(a), L, y2, I, sk.text, iconMode(a)); text(title(a), tx, y2 + 1 + f * CAP, f, { c: sk.text, alert: 1 }); text(sure(a), tx, y2 + I - 1, 29 * k, { w: 700, c: sk.text, alert: 1 });
      chevrons(L + I / 2, ym, tg, a, zone, sk.text); text(word, tx, ym + tf * CAP / 2, tf, { w: 700, c: sk.text, alert: 1 }); if (lead) muteKey(R, ym, kh, kf, s); if (a.strength) signal(R - 60, y2 + I - 1 - 20, 60, 20, a.strength, sk); return;
    }
    const sk = skin(s, a, lead), k = r.h / 300, pad = 18 * Math.max(.8, k), L = r.x + pad, R = r.x + r.w - pad, sr = sure(a), n = fitNum(a, 134 * Math.min(1, k * 1.05), r.w - 2 * pad), I = 62 * k, tx = L + I + 14, room = R - tx, sub = [where(a), ...details(a).slice(0, 1).map(t => t[0].toLowerCase() + t.slice(1))].join(', ');
    const f0 = 36 * k, f1 = fit(title(a), 36 * k, 700, room), f2 = Math.max(19, fit(sub, 27 * k, 600, room)), tg = 50 * k, tf = 38 * k, kh = 52 * k, kf = Math.max(19, 27 * k);
    const rows = [n * CAP, f0 * CAP, I, kh], g = (r.h - rows.reduce((p, q) => p + q, 0)) / 5, y1 = r.y + g * 1.05 + n * CAP, y2 = y1 + g * .95 + f0 * CAP, y3 = y2 + g * 1.05, ym = y3 + I + g + kh / 2;
    number(a, n, L, y1, 'L', sk); text(sr, L + 2, y2, f0, { w: 700, c: sk.text, alert: 1 }); icon(kindIcon(a), L, y3, I, sk.text, iconMode(a));
    text(title(a), tx, y3 + I * .06 + f1 * CAP, f1, { w: 700, c: sk.text, alert: 1 }); text(sub, tx, y3 + I * .95, f2, { w: 600, c: sk.sub, alert: 1 });
    chevrons(L + I / 2, ym, tg, a, zone, sk.text); const eta = a.etaS != null && a.trend === 'closer', word = eta ? `in ${a.etaS} s` : trendWord(a); text(word, tx, ym + tf * CAP / 2, tf, { w: 700, c: sk.text, alert: 1 });
    if (lead) muteKey(R, ym, kh, kf, s); if (a.strength) signal(R - 72 * k, y2 - 25 * k, 72 * k, 25 * k, a.strength, sk);
  };
  // Three in the small zone behind: one line, kind by its sign only.
  const thin = (r, a, zone, sk) => {
    const L = r.x + 10, R = r.x + r.w - 10, cy = r.y + r.h / 2, f = 21, w = a.fastClosing && a.trend === 'closer' ? 'fast' : trendWord(a), tc = 29 + tw(w, f, 700), n = fitNum(a, (r.h - 12) / CAP, R - L - 42 - tc - 12), sr = sure(a); icon(kindIcon(a), L, cy - 17, 34, sk.text, iconMode(a));
    const nw = number(a, n, L + 44, cy + n * CAP / 2, 'L', sk); if (sr && L + 44 + nw + 10 + tw(sr, 20, 700) + 12 <= R - tc) text(sr, L + 54 + nw, cy + n * CAP / 2, 20, { w: 700, c: sk.text, alert: 1 }); chevrons(R - tc + 11, cy, 22, a, zone, sk.text); text(w, R - tc + 29, cy + f * CAP / 2, f, { w: 700, c: sk.text, alert: 1 });
  };
  // A tile as wide as the road picture (landscape). Same order, one line: kind, number, name over how sure, trend, key.
  const wide = (s, r, a, zone, lead, sk = skin(s, a, lead), note = '') => {
    const h = r.h, small = r.w < 480, cy = r.y + h / 2, sr = sure(a);
    if (h > 110) { // alone in its zone
      const m = small ? .82 : 1, pad = 20 * m, L = r.x + pad, R = r.x + r.w - pad, tg = 48 * m, tl = 33 * m, word = a.etaS != null && a.trend === 'closer' ? `in ${a.etaS} s` : trendWord(a), kh = 46 * m, kf = Math.max(19, 25 * m), tcw = Math.max(tg, tw(word, tl, 700), lead ? muteW(kh, kf) : 0), sub = [where(a), ...details(a).slice(0, 1).map(t => t[0].toLowerCase() + t.slice(1))].join(', ');
      const I = 58 * m, f1 = 32 * m, f2 = Math.max(19, 24 * m), mw = I + 12 + Math.max(tw(title(a), f1, 700), tw(sub, f2, 600)), f0 = 32 * m, n = fitNum(a, 128 * m, R - L - tcw - mw - 48 * m), g = (h - n * CAP - f0 * CAP) / 3, y1 = r.y + g + n * CAP;
      number(a, n, L, y1, 'L', sk); text(sr, L + 2, y1 + g * .9 + f0 * CAP, f0, { w: 700, c: sk.text, alert: 1 });
      const xm = R - tcw - 24 * m - mw, th = I + (a.strength ? 14 + 20 : 0), yt = cy - th / 2; icon(kindIcon(a), xm, yt, I, sk.text, iconMode(a)); text(title(a), xm + I + 12, yt + 2 + f1 * CAP, f1, { w: 700, c: sk.text, alert: 1 }); text(sub, xm + I + 12, yt + I - 4, f2, { w: 600, c: sk.sub, alert: 1 }); if (a.strength) signal(xm + I + 12, yt + I + 14, 76 * m, 20, a.strength, sk);
      const gh = tg * .74, tt = gh + 10 + tl * CAP + (lead ? 14 + kh : 0), y0 = cy - tt / 2, xc = R - tcw / 2; chevrons(xc, y0 + gh / 2, tg, a, zone, sk.text); text(word, xc, y0 + gh + 10 + tl * CAP, tl, { a: 'middle', w: 700, c: sk.text, alert: 1 }); if (lead) muteKey(xc + muteW(kh, kf) / 2, y0 + tt - kh / 2, kh, kf, s); return;
    }
    const slim = h < 54, pad = small ? 10 : 14, L = r.x + pad, R = r.x + r.w - pad, I = Math.min(small ? 38 : 48, h - 10), f1 = small ? (slim ? 19 : 20) : slim ? 20 : 24, f3 = f1, tg = slim ? 24 : small ? 28 : 32, tl = slim ? 19 : small ? 20 : 22, tgap = slim ? 5 : 7, dy = slim ? 7 : 10, word = trendWord(a), tcw = Math.max(tg, tw(word, tl, 700)), kh = Math.min(small ? 32 : 38, h - 12), kf = small ? 19 : 22, gp = small ? 10 : 18, d = details(a)[0] ?? '';
    const low = [[sr, 700], [note, 700], [d, 600]].filter(q => q[0]), lw = low.reduce((p, q) => p + tw(q[0], f3, q[1]) + 12, -12), cw = Math.max(tw(title(a), f1, 600), lw), kw = lead && !a.muted ? muteW(kh, kf) + gp : 0, fix = I + gp * .7 + gp + cw + gp + tcw + kw, sw = small ? 46 : 60, hasSig = a.strength && r.w - 2 * pad - fix - sw - gp > (small ? 120 : 170);
    const n = fitNum(a, Math.min(76, (h - (lead && !/,/.test(a.say ?? '') ? 12 : 18)) / CAP), r.w - 2 * pad - fix - (hasSig ? sw + gp : 0)), x1 = L + I + gp * .7; icon(kindIcon(a), L, cy - I / 2, I, sk.text, iconMode(a)); const nw = number(a, n, x1, cy + n * CAP / 2, 'L', sk), x2 = x1 + nw + gp, t = f1 * CAP + (lw > 0 ? dy + f3 * CAP : 0), y0 = cy - t / 2;
    text(title(a), x2, y0 + f1 * CAP, f1, { c: sk.text, alert: 1 }); let x = x2; for (const [q, w] of low) { text(q, x, y0 + t, f3, { w, c: w === 700 ? sk.text : sk.sub, alert: 1 }); x += tw(q, f3, w) + 12; }
    if (kw) muteKey(R, cy, kh, kf, s); const xt = R - kw - tcw; trend(xt + tcw / 2, cy - (tg * .74 + tgap + tl * CAP) / 2, a, zone, tg, tl, sk, tgap); if (hasSig) signal(xt - gp - sw, cy - 11, sw, 22, a.strength, sk);
  };

  /* ---------- the frame ---------- */
  function draw(s) {
    out = []; const G = GEO[s.size], [A0, A1] = G.A, [c0, c1] = G.car, [B0, B1] = G.B, cx = (G.x0 + G.x1) / 2, half = (G.x1 - G.x0) / 2, hi = s.night ? g4 : W, deaf = !!s.deaf;
    const by = { A: [], B: [], U: [], L: [], R: [], LR: [] }; for (const a of s.alerts) by[zoneOf(a)].push(a);
    for (const k in by) by[k].sort((p, q) => dist(p) - dist(q));
    const leadId = s.leader ?? s.alerts[0]?.id, isLead = a => a.id === leadId;
    // one scale for all: the finest step on which every alert still fits its arm (an unknown one needs both arms)
    const reach = L => Math.max(0, ...L.map(a => Math.log10(Math.max(100, a.maxFt ?? a.ft ?? 100) / 100))), need = (L, len, P) => G.z + reach(L) * P <= len - 6;
    const P = G.steps.find(p => need([...by.A, ...by.U], A1 - A0, p) && need([...by.B, ...by.U], B1 - B0, p)) ?? G.steps.at(-1), off = f => f <= 100 ? G.z * f / 100 : G.z + P * Math.log10(f / 100);
    const more = by.B.length > 3 ? by.B.splice(3).length : 0;
    if (s.parked) return parked(s, G, cx, off);

    /* what lies round the car: beside and unknown. They push the zones above and below apart. */
    const sides = by.L.length + by.R.length + by.LR.length, only = s.alerts.length === 1, uAll = only && by.U.length && dist(by.U[0]) === Infinity, sideAll = only && sides, band = G.band && sides === 1 && !by.U.length && by.B.length < 2 && !sideAll;
    let top = A1, bottom = B0; const ring = by.U.length ? { t: uAll ? (G.land ? A0 + 14 : c0 - 262) : c0 - 20 - G.uRow * by.U.length - (G.land ? 4 : 0), b: uAll ? (G.land ? c1 + 12 : c1 + 112) : c1 + G.uDn + 10 } : null;
    if (ring) { top = ring.t - 9; bottom = ring.b + 9; } if (band) bottom = c1 + G.band + 8;

    /* rooms. A tile leans to its side: left ones leave the right free, right ones the left. */
    const rooms = [], usedA = { top }, room = (a, y, h) => { const n = laneOf(a), e = h > 190 ? G.lean * .8 : G.lean; return { x: G.x0 + (n === 'R' ? e : 0), y, w: G.x1 - G.x0 - (n === 'M' ? 0 : e), h }; };
    const mzOf = (slot, a) => slot > 300 ? (sector(a).point ? 92 : 64) : slot > 260 ? 56 : slot > 150 ? 50 : G.small ? 28 : slot > 120 ? 34 : slot > 70 ? (slot > 88 ? 30 : 24) : 20;
    if (!G.land) {
      for (const [z, y0, dir, len] of [['A', top, -1, top - (deaf ? A0 + 40 : A0)], ['B', bottom, 1, B1 - bottom]]) {
        const wt = a => a.muted ? .72 : 1, sum = by[z].reduce((p, a) => p + wt(a), 0); let at = y0;
        for (const a of by[z]) { const slot = len * wt(a) / sum, mz = mzOf(slot, a), h = Math.min(slot - mz, G.one), y = dir < 0 ? at - h : at; rooms.push({ a, z, mz, r: room(a, y, h) }); at += dir * slot; if (z === 'A') usedA.top = y - mz; }
      }
    } else { // landscape: at most two rows ahead; the nearest has the row by the car, the others share the far row, left one on the left
      const n = by.A.length, near = by.A.slice(0, n > 3 ? 2 : 1), far = by.A.slice(near.length), len = top - A0, farH = far.length ? len * .52 : 0, mzA = far.length ? (G.small ? 26 : 33) : 46;
      [[near, top, len - farH], [far, top - (len - farH), farH]].forEach(([g, y0, slot]) => { if (!g.length) return; g = [...g].sort((p, q) => lateral(p) - lateral(q)); const h = slot - mzA, w = (G.x1 - G.x0 - (g.length - 1) * 8) / g.length; g.forEach((a, j) => rooms.push({ a, z: 'A', mz: mzA, part: g.length > 1, j, r: g.length > 1 ? { x: G.x0 + j * (w + 8), y: y0 - h, w, h } : room(a, y0 - h, h) })); usedA.top = y0 - h - mzA; });
      const m = by.B.length, mz = (G.small ? 22 : 28) - (ring ? 4 : 0); if (m) { const w = (G.x1 - G.x0 - (m - 1) * 8) / m; [...by.B].sort((p, q) => lateral(p) - lateral(q)).forEach((a, j) => rooms.push({ a, z: 'B', mz, part: m > 1, j, r: m > 1 ? { x: G.x0 + j * (w + 8), y: bottom, w, h: B1 - bottom - mz } : room(a, bottom, B1 - bottom - mz) })); }
    }

    /* distance lines around the car, only where nothing lies */
    const id = 'c' + s.id.replace(/\W/g, ''), free = [[G.x0, A0 + (deaf && !G.land ? 42 : 0), G.x1, ring ? ring.t - 4 : by.A.length ? usedA.top - 4 : A1]];
    if (by.A.length && ring) free[0][3] = usedA.top - 4; if (!sides && !ring) free.push([G.x0, A1, G.x1, c1 + 8]); if (!by.B.length) free.push([G.x0, bottom, G.x1, B1]); if (deaf && by.A.length) free[0][3] = A1;
    put(`<defs><clipPath id="${id}">${free.filter(f => f[3] - f[1] > 6).map(f => `<rect x="${f[0]}" y="${r1(f[1])}" width="${f[2] - f[0]}" height="${r1(f[3] - f[1])}"/>`).join('')}</clipPath><pattern id="h${id}" width="14" height="14" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect width="4" height="14" fill="${g2}"/></pattern></defs><g clip-path="url(#${id})">`);
    if (deaf) for (const f of free) rect(f[0], f[1], f[2] - f[0], f[3] - f[1], 0, `url(#h${id})`);
    else for (const [f] of TICKS) { const o = off(f); put(`<rect x="${r1(cx - G.half - o)}" y="${r1(c0 - o)}" width="${r1(2 * (G.half + o))}" height="${r1(c1 - c0 + 2 * o)}" rx="${r1(22 + o * .55)}" fill="none" stroke="${g2}" stroke-width="2"/>`); }
    put('</g>');

    /* the scale */
    const cut = sideAll && !G.land ? [c0 - (G.small ? 84 : 112) - 10, c1 + (G.small ? 74 : 92) + 10] : null;
    if (!uAll) for (const [y0, up, end] of [[c0, -1, A0 + (deaf && !G.land ? 40 : 0)], [c1, 1, B1]]) {
      let last = -99; const ax = G.ax, far = up < 0 ? Math.max(end, y0 - off(31680)) : end; put(`<path d="M${ax} ${r1(cut ? (up < 0 ? cut[0] : cut[1]) : y0 + up * 4)}V${r1(far)}" stroke="${g3}" stroke-width="2" fill="none"${deaf ? ' stroke-dasharray="4 5"' : ''}/>`);
      for (const [f, l] of TICKS) { const y = y0 + up * off(f); if (up < 0 ? y < end + 4 : y > end - 6) continue; if (cut && y > cut[0] - 6 && y < cut[1] + 6) continue; rect(ax - 6, y - 1.25, 12, 2.5, 0, g3); if (Math.abs(y - last) < 18.5) continue; last = y; text(l, ax - 9, y + 6.5, 19, { a: 'end', w: 500, c: g4 }); }
    }

    /* tails first, then tiles */
    if (ring && !uAll) for (const a of by.U) for (const up of [-1, 1]) if (dist(a) < Infinity) { // no direction: its span lies on both arms, hollow
      const y0 = up < 0 ? c0 : c1, end = up < 0 ? A0 : B1, Y = f => up < 0 ? Math.max(end, y0 - off(f)) : Math.min(end, y0 + off(f)), p = Y(a.minFt ?? a.ft * .95), q = Y(a.maxFt ?? a.ft * 1.05), e = up < 0 ? ring.t + 34 : ring.b - 30, lo = Math.min(p, q), hh = Math.abs(q - p);
      path(`M${G.ax + 5} ${r1(lo)}L${G.x0 + 1} ${r1(e - 12)}V${r1(e + 12)}L${G.ax + 5} ${r1(lo + hh)}Z`, g1); rect(G.ax - 5, lo, 10, hh, 3, K, `stroke="${hi}" stroke-width="2.5"`);
    }
    for (const m of [...rooms].sort((p, q) => p.a.exact - q.a.exact)) if (!m.j) tail(m.r, m.a, m.z, G, off, skin(s, m.a, isLead(m.a)));
    for (const m of rooms) if (m.j && dist(m.a) < Infinity) { // a tile that does not touch the scale: a thin line along its row to its dot
      const { a, r, z } = m, up = z === 'A' ? -1 : 1, y0 = z === 'A' ? c0 : c1, Y = f => r1(y0 + up * off(f)), prev = rooms.find(q => q.z === z && q.j === m.j - 1 && q.r.y === r.y), over = (dist(a) > dist(prev.a)) === (z === 'A'), y = over ? r.y - 5 : r.y + r.h + 5, sk = skin(s, a, isLead(a));
      put(`<path d="M${r1(r.x + 9)} ${r1(over ? r.y + 5 : r.y + r.h - 5)}V${r1(y)}H${G.x0 - 2}L${G.ax + 5} ${Y(dist(a))}" fill="none" stroke="${g3}" stroke-width="3" stroke-linejoin="round"/>`);
      if (a.exact) rect(G.ax - 6, Y(a.ft) - 4, 14, 8, 4, sk.mark, `stroke="${K}" stroke-width="2"`); else rect(G.ax - 5, Math.min(Y(a.minFt), Y(a.maxFt)), 10, Math.abs(Y(a.minFt) - Y(a.maxFt)), 3, sk.mark);
    }
    for (const m of rooms) {
      const { a, r, z } = m, lead = isLead(a), sk = skin(s, a, lead);
      if (deaf || (m.part && sector(a).point)) edgeMark(r, a, z, half, cx, m.mz, K, deaf ? 2 : 1);
      rect(r.x, r.y, r.w, r.h, r.h > 150 ? 20 : 14, sk.fill, sk.stroke ? `stroke="${sk.stroke}" stroke-width="2.5"` : ''); const strip = Math.min(m.mz, 40); rect(r.x, z === 'A' ? r.y - strip : r.y, r.w, r.h + strip, 0, 'transparent', `data-touch="mute ${a.name}"`); // touch area: tile and strip
      edgeMark(r, a, z, half, cx, m.mz, sk.mark, 0, deaf || m.part);
      if (!G.land && r.h < 56) thin(r, a, z, sk); else if (G.land && !m.part) wide(s, r, a, z, lead); else if (r.h > 190) hero(s, r, a, z, lead); else body(s, r, a, z, lead, sk);
    }
    if (ring) unknown(s, G, cx, by.U, ring, uAll, isLead, hi, sides);
    beside(s, G, cx, by, off, isLead, band, sideAll);
    car(s, G, cx, hi, deaf);
    state(s, G, hi, more);
    keys(s, G, hi);
    return out.join('');
  }

  // Direction unknown: a broken ring with the car inside. It lies on no side, and the facts stand in it.
  function unknown(s, G, cx, U, ring, all, isLead, hi, sides) {
    const [c0, c1] = G.car, x = G.x0, w = G.x1 - G.x0, lead = U.some(isLead), sk = skin(s, lead ? U.find(isLead) : U[0], lead), m = 11, ix = x + m, iw = w - 2 * m, mx = x + w / 2, q = (cxx, cy, f) => text('?', cxx, cy + f * CAP / 2, f, { a: 'middle', w: 700, c: sk.text });
    put(`<g data-touch="mute ${U[0].name}">`); rect(ix, ring.t + m, iw, ring.b - ring.t - 2 * m, 16, sk.fill); put('</g>'); rect(x + 3, ring.t + 3, w - 6, ring.b - ring.t - 6, 24, 'none', `stroke="${hi}" stroke-width="6" stroke-dasharray="26 13"`);
    const cy = (c0 + c1) / 2, sideW = cx - G.half - 9 - ix, xl = ix + sideW / 2, xr = ix + iw - sideW / 2, dir = 'Direction unknown';
    if (!all) {
      U.forEach((a, i) => { const y = c0 - 6 - G.uRow * (i + 1), r = { x: ix, y, w: iw, h: G.uRow }; if (G.land) wide(s, r, a, 'U', isLead(a), sk, sides ? dir : ''); else body(s, r, a, 'U', isLead(a), sk); });
      if (sides) { if (!G.land) text(dir, mx, (c1 + ring.b - m) / 2 + 9, 26, { a: 'middle', w: 700, c: sk.text, alert: 1 }); return; }
      if (G.land) { const f = fit(dir, 30, 700, sideW - 24); text(dir, xl, cy + f * CAP / 2, f, { a: 'middle', w: 700, c: sk.text, alert: 1 }); q(xr, cy, G.small ? 48 : 60); }
      else { const f = G.small ? 24 : 30; q(xl, cy, G.small ? 54 : 70); q(xr, cy, G.small ? 54 : 70); text(dir, mx, (c1 + ring.b - m) / 2 + f * CAP / 2 + 1, f, { a: 'middle', w: 700, c: sk.text, alert: 1 }); }
      return;
    }
    // nothing known but strong
    const a = U[0], t = ring.t + m, h = c0 - t;
    if (!G.land) {
      const I = 84, f = fit(title(a), 42, 700, iw - 36), f2 = 30, g = (h - I - f * CAP - f2 * CAP - 24) / 5.1; let y = t + g * 1.05; icon(kindIcon(a), mx - I / 2, y, I, sk.text, iconMode(a)); y += I + g + f * CAP; text(title(a), mx, y, f, { a: 'middle', w: 700, c: sk.text, alert: 1 });
      y += g * 1.1 + f2 * CAP; text('Distance unknown', mx, y, f2, { a: 'middle', w: 700, c: sk.text, alert: 1 }); y += g * .95; const tw1 = 34 + 9 + tw(trendWord(a), 27, 700); chevrons(mx - tw1 / 2 + 17, y + 12, 34, a, 'U', sk.text); text(trendWord(a), mx - tw1 / 2 + 43, y + 12 + 27 * CAP / 2, 27, { w: 700, c: sk.text, alert: 1 });
      q(xl, cy, 76); q(xr, cy, 76); const b = ring.b - m; text(dir, mx, c1 + 40, 34, { a: 'middle', w: 700, c: sk.text, alert: 1 }); const note = a.rangeHidden ? 'Too slow to tell' : ''; if (note) text(note, ix + 18, b - 20, 24, { w: 600, c: sk.text, alert: 1 }); muteKey(ix + iw - 14, b - 29, 40, 24, s);
    } else {
      const k = G.small ? .84 : 1, I = 84 * k, L = ix + 26 * k, tx = L + I + 22 * k, c = t + h / 2 + 4, f = fit(title(a), 44 * k, 700, iw * .5), xt = ix + iw - 24, tcw = trendW(a, 44 * k, 27 * k); icon(kindIcon(a), L, c - I / 2, I, sk.text, iconMode(a)); text(title(a), tx, c - 9 * k, f, { w: 700, c: sk.text, alert: 1 }); text('Distance unknown', tx, c + 34 * k, 31 * k, { w: 700, c: sk.text, alert: 1 });
      const kw = muteKey(xt, c, 46 * k, 25 * k, s); trend(xt - kw - 26 - tcw / 2, c - (44 * .74 + 7 + 27 * CAP) * k / 2, a, 'U', 44 * k, 27 * k, sk); const f3 = fit(dir, 31, 700, sideW - 28); text(dir, xl, cy + f3 * CAP / 2, f3, { a: 'middle', w: 700, c: sk.text, alert: 1 }); q(xr, cy, 64 * k);
      if (a.rangeHidden && !G.small) { text('Too slow to tell', L, ring.t + m + 32, 22, { w: 600, c: sk.text, alert: 1 }); }
    }
  }

  // Beside: a plate the car stands in; its lit ends say the side. Side unknown = both ends lit, still one number, one name.
  // Its span lies on the same scale, running outward from the car.
  function besideArm(cx, G, off, a, k, y, lim, line, fill) { // k = side, lim = how far the arm may run
    const X = f => cx + k * Math.min(lim, G.half + off(f)), a0 = cx + k * (G.half + 9); rect(Math.min(a0, cx + k * lim), y - 1, Math.max(0, lim - G.half - 9), 2, 0, line);
    for (const [f] of TICKS) if (G.half + off(f) <= lim + .5 && f <= 1000) rect(X(f) - 1.25, y - 7, 2.5, 14, 0, line);
    const p = X(a.minFt ?? a.ft), q = X(a.maxFt ?? a.ft); if (a.exact) rect(p - 4, y - 7, 8, 14, 4, fill); else rect(Math.min(p, q), y - 5, Math.abs(q - p), 10, 2, fill);
  }
  const endMark = (x, dir, cy, h, a, c, th = 10) => { if (a.bearing != null && sector(a).point) path(`M${x} ${r1(cy)}l${-dir * th * 1.5} ${-r1(h * .22)}v${r1(h * .44)}z`, c); else rect(dir < 0 ? x : x - th, cy - h * .38, th, h * .76, 2, c); };
  const sideWord = z => z === 'LR' ? 'left or right' : z === 'L' ? 'left' : 'right';
  function beside(s, G, cx, by, off, isLead, band, alone) {
    const [c0, c1] = G.car, gap = 8, lx = G.land ? G.x0 : G.wing, h = c1 - c0, cy = (c0 + c1) / 2, tight = h < 100, inn = G.half + gap;
    for (const z of ['LR', 'L', 'R']) for (const a of by[z].slice(0, 1)) {
      if (alone) { besideAlone(s, G, cx, a, z, off); continue; }
      const lead = isLead(a), sk = skin(s, a, lead), xl = z === 'R' ? (band ? cx - inn - 34 : cx + inn) : lx + 15, xr = z === 'L' ? (band ? cx + inn + 34 : cx - inn) : G.x1 - 15, line = sk.fill === g1 ? g3 : g2;
      put(`<g data-touch="mute ${a.name}">`);
      if (band) { const yb = c1 + G.band, bx = Math.max(G.x0, xl), R = 14, sq = z !== 'R'; path(`M${xl + R} ${c0}H${xr - R}a${R} ${R} 0 0 1 ${R} ${R}V${yb - R}a${R} ${R} 0 0 1 ${-R} ${R}H${bx + R}a${R} ${R} 0 0 1 ${-R} ${-R}V${sq ? c1 + 8 : c0 + R}${sq ? `a8 8 0 0 0 -8 -8H${xl + R}a${R} ${R} 0 0 1 ${-R} ${-R}V${c0 + R}` : ''}a${R} ${R} 0 0 1 ${R} ${-R}Z`, sk.fill); } else rect(xl, c0, xr - xl, h, 14, sk.fill);
      put('</g>'); if (z !== 'R') endMark(lx, -1, cy, h, a, sk.mark); if (z !== 'L') endMark(G.x1, 1, cy, h, a, sk.mark);
      const L0 = xl + 12, L1 = cx - inn - 6, R0 = cx + inn + 6, R1 = xr - 12, arm = c1 - 13;
      for (const k of z === 'LR' ? [-1, 1] : z === 'L' ? [-1] : [1]) besideArm(cx, G, off, a, k, arm, Math.min(k < 0 ? cx - xl - 10 : xr - cx - 10, G.half + off(TICKS.map(t => t[0]).find(f => f >= (a.maxFt ?? a.ft)) ?? 1000)), line, sk.text);
      if (band) { // number and name below the car, kind and trend in its row
        const lit = z === 'R' ? [R0, R1] : [L0, L1], I = z === 'LR' ? 58 : 46, um = c0 + (h - 22) / 2, bx = Math.max(G.x0, xl) + 12, r = xr - 12, name = title(a), low = z === 'LR' ? sideWord(z) : sure(a);
        if (z === 'LR') { const q = a.strength ? 62 : 0, xi = (L0 + L1 - I - q) / 2; icon(kindIcon(a), xi, um - I / 2 + 1, I, sk.text, iconMode(a)); if (q) signal(xi + I + 14, um - 10, 48, 20, a.strength, sk); trend((R0 + R1) / 2, um - (36 * .74 + 7 + 23 * CAP) / 2, a, z, 36, 23, sk); }
        else { const tc = trendW(a, 30, 21), g = (lit[1] - lit[0] - I - tc) / 3; icon(kindIcon(a), lit[0] + g, um - I / 2, I, sk.text, iconMode(a)); trend(lit[1] - g - tc / 2, um - (30 * .74 + 7 + 21 * CAP) / 2, a, z, 30, 21, sk); }
        const f1 = 22, tb = Math.max(tw(name, f1, 600), tw(low, f1, 700)), n = fitNum(a, 62, r - bx - tb - 16), yb = c1 + G.band / 2 - 1, nw = number(a, n, bx, yb + n * CAP / 2, 'L', sk), tx = bx + nw + 16; text(name, tx, yb - 6, f1, { c: sk.text, alert: 1 }); text(low, tx, yb + 6 + f1 * CAP, f1, { w: 700, c: sk.text, alert: 1 }); continue;
      }
      const f1 = tight ? 20 : 22, H = h - 22;
      if (z === 'LR') {
        const wideRow = L1 - L0 > 220, n = fitNum(a, wideRow ? 54 : 46, L1 - L0 - (wideRow ? 62 : 0)), g = (H - n * CAP - f1 * CAP) / 3, y = c0 + g + 1 + n * CAP; let x = L0; if (wideRow) { const I = Math.min(50, H); icon(kindIcon(a), L0, c0 + (H - I) / 2 + 3, I, sk.text, iconMode(a)); x += 62; }
        number(a, n, x, y, 'L', sk); const w1 = tw(title(a), f1), y2 = y + g + f1 * CAP + 2; text(title(a), x, y2, f1, { c: sk.text, alert: 1 });
        if (wideRow) { const tc = trendW(a, 34, 22); trend(R0 + 24 + tc / 2, c0 + (H - 34 * .74 - 7 - 22 * CAP) / 2 + 3, a, z, 34, 22, sk); const f4 = fit(sideWord(z), 24, 700, R1 - R0 - tc - 48), x4 = R0 + 24 + tc + 24; text(sideWord(z), x4, c0 + 12 + f4 * CAP, f4, { w: 700, c: sk.text, alert: 1 }); if (a.strength) signal(x4, c0 + 12 + f4 * CAP + 12, 60, 18, a.strength, sk); }
        else { const xm = (R0 + R1) / 2, I = Math.min(36, H * .5); icon(kindIcon(a), xm - I - 3, c0 + 5, I, sk.text, iconMode(a)); chevrons(xm + 19, c0 + 5 + I / 2, 26, a, z, sk.text); text(trendWord(a), xm, c0 + 5 + I + 4 + 20 * CAP, 20, { a: 'middle', w: 700, c: sk.text, alert: 1 }); }
      } else {
        const X0 = z === 'L' ? L0 : R0, X1 = z === 'L' ? L1 : R1, wideRow = X1 - X0 > 200, I = wideRow ? 46 : 26;
        if (wideRow) { const sr = sure(a), tc = trendW(a, 30, 20), n = fitNum(a, 48, X1 - X0 - I - tc - 28), y = c0 + 8 + n * CAP; icon(kindIcon(a), X0, c0 + (H - I) / 2 + 3, I, sk.text, iconMode(a)); number(a, n, X0 + I + 12, y, 'L', sk); trend(X1 - tc / 2, c0 + 8, a, z, 30, 20, sk); text(title(a), X0 + I + 12, y + 8 + 20 * CAP, 20, { c: sk.text, alert: 1 }); if (tw(title(a), 20) + 10 + tw(sr, 20, 700) < X1 - X0 - I - 12) text(sr, X0 + I + 22 + tw(title(a), 20), y + 8 + 20 * CAP, 20, { w: 700, c: sk.text, alert: 1 }); continue; }
        const n = fitNum(a, tight ? 34 : 37, X1 - X0), short = { camera: 'Camera', report: 'Report', aircraft: 'Aircraft', patrol: 'Patrol', router: 'Router', r8: 'R8' }[a.kind], y1 = c0 + 6 + I + 5 + n * CAP, t = [title(a), short].find(q => tw(q, 19) <= X1 - X0) ?? '';
        icon(kindIcon(a), X0, c0 + 6, I, sk.text, iconMode(a)); chevrons(X0 + I + 18, c0 + 6 + I / 2, 20, a, z, sk.text); if (X0 + I + 33 + tw(trendWord(a), 19, 700) <= X1 + 5) text(trendWord(a), X0 + I + 33, c0 + 6 + I / 2 + 7, 19, { w: 700, c: sk.text, alert: 1 }); number(a, n, X0, y1, 'L', sk); if (!tight) text(t, X0, y1 + 17, 19, { c: sk.text, alert: 1 });
      }
    }
  }
  function besideAlone(s, G, cx, a, z, off) {
    const [c0, c1] = G.car, sk = skin(s, a, true), up = G.land || G.small ? 84 : 112, dn = G.land ? (G.small ? 46 : 54) : G.small ? 74 : 92, lx = G.land ? G.x0 : G.wing, e = G.land ? G.lean : 44, xl = lx + (z === 'R' ? e : 21), xr = G.x1 - (z === 'L' ? e : 21), y0 = c0 - up, y1 = c1 + dn, my = (c0 + c1) / 2, inn = G.half + 8, w = xr - xl;
    put(`<g data-touch="mute ${a.name}">`); rect(xl, y0, w, y1 - y0, 20, sk.fill); put('</g>'); if (z !== 'R') endMark(lx, -1, (y0 + y1) / 2, y1 - y0, a, sk.mark, 14); if (z !== 'L') endMark(G.x1, 1, (y0 + y1) / 2, y1 - y0, a, sk.mark, 14);
    const pad = 18, L = xl + pad, R = xr - pad, sr = sure(a), pm = (xl + xr) / 2, n = fitNum(a, G.land ? 84 : 96, w - 2 * pad - (G.land && sr ? tw(sr, 30, 700) + 16 : 0)), y = y0 + (up + n * CAP) / 2 + 2, nw = number(a, n, L, y, 'L', sk); if (sr && L + nw + 14 + tw(sr, 30, 700) <= R) text(sr, L + nw + 16, y, 30, { w: 700, c: sk.text, alert: 1 });
    const lw = cx - inn - xl, rw = xr - cx - inn, H = c1 - c0 - 22, I = Math.min(66, H), tg = Math.min(46, rw - 24), tl = G.small ? 20 : 26; icon(kindIcon(a), cx - inn - Math.min(lw / 2, 110) - I / 2, c0 + (H - I) / 2, I, sk.text, iconMode(a)); trend(cx + inn + Math.min(rw / 2, 110), c0 + (H - tg * .74 - 7 - tl * CAP) / 2, a, z, tg, tl, sk);
    for (const k of z === 'LR' ? [-1, 1] : z === 'L' ? [-1] : [1]) besideArm(cx, G, off, a, k, c1 - 9, Math.min(k < 0 ? cx - xl - 14 : xr - cx - 14, G.half + off(1000)), g2, sk.text);
    const kh = G.land ? 40 : 50, kf = G.land ? 22 : 26, yc = c1 + dn / 2 + 2, kw = muteKey(R, yc, kh, kf, s), side = sideWord(z);
    if (G.land) { const f = G.small ? 24 : 29; text(title(a), L, yc + f * CAP / 2, f, { w: 700, c: sk.text, alert: 1 }); text(side, L + tw(title(a), f, 700) + 18, yc + f * CAP / 2, f, { w: 700, c: sk.sub, alert: 1 }); }
    else { const f = fit(title(a), G.small ? 25 : 31, 700, R - L - kw - 12), f2 = G.small ? 22 : 28; text(title(a), L, yc - 7, f, { w: 700, c: sk.text, alert: 1 }); text(side[0].toUpperCase() + side.slice(1), L, yc + 8 + f2 * CAP, f2, { w: 700, c: sk.text, alert: 1 }); }
  }

  // You: a car seen from above, nose up, two mirrors, the speed in it. It never moves.
  function car(s, G, cx, hi, deaf) {
    const [y0, y1] = G.car, h = y1 - y0, w = G.half, m = y0 + h * .34, st = `stroke="${g3}" stroke-width="2.5"${deaf ? ' stroke-dasharray="6 6"' : ''}`;
    for (const k of [-1, 1]) path(`M${cx + k * (w - 2)} ${r1(m - 6)}l${k * 9} 3v8h${-k * 9}z`, g3);
    path(`M${cx - w} ${r1(y0 + h * .3)}C${cx - w} ${r1(y0 + h * .08)} ${r1(cx - w * .72)} ${y0} ${r1(cx - w * .36)} ${y0}H${r1(cx + w * .36)}C${r1(cx + w * .72)} ${y0} ${cx + w} ${r1(y0 + h * .08)} ${cx + w} ${r1(y0 + h * .3)}V${y1 - 16}A16 16 0 0 1 ${cx + w - 16} ${y1}H${cx - w + 16}A16 16 0 0 1 ${cx - w} ${y1 - 16}Z`, K, st);
    const n = G.speed, u = 20, tot = n * CAP + 9 + u * CAP, b = y0 + (h - tot) / 2 + 1 + n * CAP; text(s.mph, cx, b, n, { a: 'middle', w: 700, c: hi }); text('mph', cx, b + 9 + u * CAP, u, { a: 'middle', w: 500, c: g4 });
  }
  function state(s, G, hi, more) {
    const n = s.alerts.length, main = n ? `${n} alert${n > 1 ? 's' : ''}` : 'Listening', notes = [];
    if (s.hidden?.muted) notes.push([`+${s.hidden.muted} muted`, 1]); if (more) notes.push([`+${more} behind`]); if (s.r8) notes.push(['R8 linked']); if (s.road && !s.soundOff) notes.push([s.road]);
    if (!G.land) {
      const x = 12, b = G.state[1] - 5, f = G.small ? 23 : 25;
      if (s.deaf) { rect(8, 36, G.W - 16, 66, 14, 'none', `stroke="${hi}" stroke-width="3" stroke-dasharray="12 7"`); icon('bluetoothoff', 22, 48, 42, hi); text(s.deaf.title, 78, 65, 28, { w: 700, c: hi }); text(s.deaf.text, 78, 91, 22, { w: 600, c: hi }); return; }
      let lx = x; if (s.edition === 'lab') { rect(x, b - 23, 48, 27, 6, hi); text('LAB', x + 24, b - 3, 19, { a: 'middle', w: 700, c: K }); lx = x + 60; }
      text(main, lx, b, G.small ? 25 : 28, { w: 700, c: hi }); let rx = G.x1; if (s.soundOff) notes.push(['Sound off', 1]);
      for (const [t, off] of notes.reverse()) { text(t, rx, b, f, { a: 'end', w: 600, c: hi }); rx -= tw(t, f, 600); if (off) { icon('soundoff', rx - 32, b - f * CAP / 2 - 13, 26, hi); rx -= 32; } rx -= 16; }
    } else {
      const [x0, x1] = G.col, y = G.small ? 50 : 58; text(main, x0, y, fit(main, G.small ? 25 : 30, 700, x1 - x0), { w: 700, c: hi }); if (s.soundOff) notes.unshift(['Sound off', 1]);
      notes.forEach(([t, off], i) => { const q = off ? 27 : 0, yy = y + 30 + i * 26; if (off) icon('soundoff', x0, yy - 20, 24, hi); text(t, x0 + q, yy, fit(t, 22, 600, x1 - x0 - q), { w: 600, c: hi }); });
    }
  }
  // Keys: words beside their sign, each its own shape and width. Mute one alert = tap its tile.
  function keys(s, G, hi) {
    const key = (x, y, w, h, r, ic, lines, o = {}) => { const fill = o.on ? hi : o.lead && !s.night ? g2 : g1, c = o.on ? K : hi, I = o.i ?? 30, f = o.f ?? 23, tws = Math.max(0, ...lines.map(l => tw(l, f, 600))), tot = I + (lines.length ? 9 + tws : 0), x0 = x + (w - tot) / 2; put(`<g data-touch="${o.name ?? lines.join(' ')}">`); rect(x, y, w, h, r, fill); put('</g>'); icon(ic, x0, y + (h - I) / 2, I, c); lines.forEach((l, i) => text(l, x0 + I + 9, y + h / 2 + f * CAP / 2 + (i - (lines.length - 1) / 2) * (f + 2), f, { c, w: 600 })); };
    const live = s.alerts.length > 0, off = s.soundOff;
    if (!G.land) {
      const h = G.small ? 64 : 76, y = G.H - 24 - h, x0 = 8, x1 = G.W - 8, lab = !!s.extraKey, mw = lab ? 66 : 76, sw = lab ? 94 : 104, ic = off ? 'soundoff' : 'sound';
      key(x0, y, sw, h, 22, 'stop', ['Stop'], { i: lab ? 26 : 30 }); key(x1 - mw, y, mw, h, 22, 'menu', [], { name: 'Menu: Map, Logs, Setup', i: 34 });
      if (lab) { key(x0 + sw + 8, y, 98, h, h / 2, ic, off ? ['All', 'muted'] : ['Mute', 'all'], { lead: live, on: off }); key(x0 + sw + 114, y, x1 - mw - 8 - x0 - sw - 114, h, 22, 'save', ['Save', 'signals'], { f: 21, i: 26, name: 'Save signals' }); }
      else key(x0 + sw + 10, y, x1 - mw - 20 - x0 - sw, h, h / 2, ic, [off ? 'All muted' : 'Mute all'], { lead: live, on: off, f: 26, i: 36 });
    } else {
      const [a, b] = G.col, w = b - a, h = G.small ? 72 : 78, g = 10, bot = G.H - (G.small ? 14 : 16); key(a, bot - h, w, h, 22, 'menu', ['Menu'], { name: 'Menu: Map, Logs, Setup', i: G.small ? 26 : 30 }); key(a, bot - 2 * h - g, w, h, h / 2, off ? 'soundoff' : 'sound', off ? ['All', 'muted'] : ['Mute all'], { lead: live, on: off, i: G.small ? 24 : 28, f: G.small ? 19 : 21 }); key(a, bot - 3 * h - 2 * g, w, h, 22, 'stop', ['Stop'], { i: G.small ? 26 : 30 });
    }
  }
  function parked(s, G, cx, off) {
    text('Harkway', 12, 66, 28, { w: 700 }); text('Not listening', G.W / 2, 330, 48, { a: 'middle', w: 700 }); text(s.text, G.W / 2, 366, 22, { a: 'middle', w: 500, c: g4 });
    rect(8, 496, G.W - 16, 112, 34, W, 'data-touch="Start"'); const f = 48, w = 44 + 16 + tw('Start', f, 700); icon('start', G.W / 2 - w / 2, 530, 44, K); text('Start', G.W / 2 - w / 2 + 60, 552 + f * CAP / 2, f, { w: 700, c: K });
    const y = 815, h = 76, wk = (G.W - 16 - 20) / 3; ['map', 'logs', 'setup'].forEach((k, i) => { const l = ['Map', 'Logs', 'Setup'][i], x = 8 + i * (wk + 10), t = 30 + 10 + tw(l, 23, 600); rect(x, y, wk, h, 22, g1, `data-touch="${l}"`); icon(k, x + (wk - t) / 2, y + 23, 30, W); text(l, x + (wk - t) / 2 + 40, y + h / 2 + 8, 23, { w: 600 }); });
    return out.join('');
  }

  window.ZONES = { draw, GEO };
  const paint = () => { cache = {}; for (const s of SCENES) { const f = document.querySelector(`[data-frame="${s.id}"]`), G = GEO[s.size]; f.querySelector('.z')?.remove(); f.insertAdjacentHTML('afterbegin', `<svg class="z" width="${G.W}" height="${G.H}" viewBox="0 0 ${G.W} ${G.H}" role="img" aria-label="${s.label}">${draw(s)}</svg>`); } };
  if (window.ZTEST) window.SCENES = window.ZTEST;
  paint(); Promise.all([500, 600, 700].map(w => document.fonts.load(`${w} 40px "Barlow Semi Condensed"`))).then(paint); document.fonts.ready.then(paint);
})();
