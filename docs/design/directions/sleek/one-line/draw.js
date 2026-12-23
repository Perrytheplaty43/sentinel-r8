/* ONE LINE. LINE.draw(el, scene) fills el with the whole 412 x 915 screen. Everything is placed from the data.
 * The road is one flat lane, wide at the car and narrow at six miles. Every white bar on it is one second of driving, ten in all.
 * An alert leaves the road at its true place: as thick as it is unsure, and opens into its row. Order: road -> scale -> ribbons -> bars -> car -> words -> keys. */
window.LINE = (() => {
  const C = { ground: '#000000', road: '#2a2c30', line: '#7f8286', quiet: '#b9bcc0', word: '#f4f4f2', signal: '#ff6b1c' };
  const FONT = 'Google Sans Flex', W = 412, H = 915, CAR = 520, X = 102, HW = 23, TIP = 4;        // car, middle of the road, half its width at the car and at 6 mi
  const T = 180, TR = 400, EDGE = 160, XS = 19, S = 24, M = 36, L = 52, SC = 142, TOP = 46, END = 796, CAP = .72;
  let R = 26;                                                                                    // the one radius of a picture
  const off = ft => ft >= 100 ? 60 + SC * Math.log10(ft / 100) : 28 + 32 * ft / 100, r1 = v => Math.round(v * 100) / 100, FARY = CAR - off(31680), NEARY = CAR + off(2640);
  const hw = y => y >= CAR ? HW : TIP + (HW - TIP) * Math.max(0, (y - FARY) / (CAR - FARY));

  // ---- words. Figures from M up are set narrow (75), so they stand taller in the same width
  const memo = new Map(), cx = document.createElement('canvas').getContext('2d', { willReadFrequently: true }), wd = s => s >= 112 ? 62.5 : s >= M ? 75 : 82, key = s => ({ 62.5: 'extra-condensed', 75: 'condensed', 82: 'semi-condensed' })[wd(s)], track = s => s >= 90 ? -.035 : s >= L ? -.025 : s >= M ? -.025 : -.01;
  let probe; const width = (t, s, w) => { const k = t + '|' + s + w; if (memo.has(k)) return memo.get(k);
    if (!probe) { document.body.insertAdjacentHTML('beforeend', `<svg width="0" height="0" style="position:absolute;font-family:'${FONT}';font-variant-numeric:tabular-nums"><text></text></svg>`); probe = document.body.lastElementChild.firstElementChild; }
    probe.style.cssText = `font-size:${s}px;font-weight:${w};font-stretch:${wd(s)}%;letter-spacing:${track(s) * s}px`; probe.textContent = t; const v = probe.getComputedTextLength() - track(s) * s; memo.set(k, v); return v; };
  const ink = (t, s, w) => { const c = String(t)[0], k = 'i' + c + s + w; if (memo.has(k)) return memo.get(k);                                 // empty part left of the first letter, read from its pixels
    const z = 8, cw = cx.canvas.width = Math.ceil(s * z * 1.3), ch = cx.canvas.height = Math.ceil(s * z * 1.3); cx.scale(z, z); cx.font = `${w} ${key(s)} ${s}px "${FONT}"`; cx.fillText(c, 4, s);
    const d = cx.getImageData(0, 0, cw, ch).data; let x = 0; for (; x < cw; x++) { let on = false; for (let y = 0; y < ch; y += 2) if (d[(y * cw + x) * 4 + 3] > 127) { on = true; break; } if (on) break; }
    const v = (x === cw ? 0 : x / z - 4) + (/\d/.test(c) ? (width(c, s, w) - cx.measureText(c).width) / 2 : 0) - (c === '1' ? s * .035 : 0); memo.set(k, v); return v; };
  const text = (t, x, y, s, w, fill, { end, mid } = {}) => { t = String(t); return `<text x="${r1(end ? x - width(t, s, w) : mid ? x - width(t, s, w) / 2 : x - ink(t, s, w))}" y="${r1(y)}" font-size="${s}" font-weight="${w}" fill="${fill}" style="font-stretch:${wd(s)}%;letter-spacing:${r1(track(s) * s)}px">${t}</text>`; };
  const group = n => String(n).replace(/\B(?=(\d{3})+$)/g, ',');
  const miles = a => a.exact && a.ft >= 1320, silent = a => (a.silentS ?? 0) > 5;
  const far = a => a.band === 'FAR' ? ['Far', ''] : a.band ? [a.band.replace(/ ft$/, ''), 'ft'] : miles(a) ? [(a.ft / 5280).toFixed(1), 'mi'] : [(a.exact ? '' : '~') + group(a.ft), 'ft'];
  const side = a => { const b = a.bearing; if (a.rel === 'beside') return a.sideKnown === false ? 'Either side' : b < 0 ? 'Left' : 'Right'; if (a.rel === 'unknown') return 'Side unknown';
    const bk = /^behind/.test(a.rel), s = b == null ? 0 : bk ? (180 - Math.abs(b) > 15) * Math.sign(b) : (Math.abs(b) > 15) * Math.sign(b); return (bk ? 'Behind' : 'Ahead') + (s < 0 ? ' left' : s > 0 ? ' right' : ''); };
  const eta = s => s < 120 ? `in ${s} s` : `in ${Math.round(s / 60)} min`;
  const move = a => a.fastClosing ? ['fast', 'closing fast'] : a.etaS != null && a.trend === 'closer' ? ['closer', eta(a.etaS)] : a.circling ? ['circling', 'circling'] : a.trend ? [a.trend, a.trend] : null;
  const sure = a => silent(a) ? `heard ${a.silentS} s ago` : a.coarse ? 'rough' : a.ageMin != null ? `${a.ageMin} min old` : a.exact ? `±${a.errFt} ft` : `${group(a.minFt)}–${group(a.maxFt)} ft`;

  // ---- signs, 18 px box. The dot is you: the arrow runs onto it or away from it, along the road. Two level lines = steady
  const sign = (k, bk, x, y, col, z = 1) => { const st = `fill="none" stroke="${col}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"`, at = `translate(${r1(x)} ${r1(y)}) scale(${z})`, dot = `<circle cx="9" cy="15.4" r="2.6" fill="${col}"/>`, turn = bk ? ' translate(0 18) scale(1 -1)' : '';
    if (k === 'steady') return `<path d="M3 6H15M3 12H15" transform="${at}" ${st}/>`; if (k === 'circling') return `<path d="M15.6 9A6.6 6.6 0 1 1 13.4 4.1M13.8 .8V4.6H10" transform="${at}" ${st}/>`;
    if (k === 'fast') return `<path d="M3 1.5L9 7L15 1.5M3 9.5L9 15L15 9.5" transform="${at}${turn}" ${st}/>`;
    return `<g transform="${at}${turn}"><path d="${k === 'closer' ? 'M9 .8V9M4.6 5L9 9.4L13.4 5' : 'M9 9.6V1.4M4.6 5.6L9 1.2L13.4 5.6'}" ${st}/>${dot}</g>`; };
  // ---- pictograms, 32 grid, one line of 2.5, round ends, no fills
  const P = {
    camera: 'M8.6 3.9L27.9 9.4L25.4 18.1L6.1 12.6ZM23.6 8.2L21.1 16.9M13.8 14.8L12 21.4H4.4M4.4 17V26',
    patrol: 'M6.4 15.4L9 8.6A2.6 2.6 0 0 1 11.4 7H20.6A2.6 2.6 0 0 1 23 8.6L25.6 15.4M6.8 15.4H25.2A2.8 2.8 0 0 1 28 18.2V24H4V18.2A2.8 2.8 0 0 1 6.8 15.4ZM7 24V27M25 24V27M8.6 19.7H10.4M21.6 19.7H23.4',
    router: 'M16 24.6V24.7M10.6 19A7.8 7.8 0 0 1 21.4 19M6 13.8A14.4 14.4 0 0 1 26 13.8',
    report: 'M7 28V5M7 6H25L20.6 12L25 18H7',
    aircraft: 'M7 6H27M17 6V10.4M13.4 10.4H18.6A8 8 0 0 1 26.6 18.4A3 3 0 0 1 23.6 21.4H16.4A6 6 0 0 1 11 18L9.6 14.6H3.6V11.4M13 26.6H25.4M16.4 21.4V26.6M22 21.4V26.6',
  };
  const icon = (a, x, y, s, col) => P[a.kind] ? `<path transform="translate(${r1(x)} ${r1(y)}) scale(${r1(s / 32)})" d="${P[a.kind]}" fill="none" stroke="${col}" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"/>` : '';

  // ---- where an alert stands on the road: from a to b as far as it is unsure, best = its likeliest place
  function start(a) {
    const bk = /^behind/.test(a.rel), y = ft => CAR + (bk ? 1 : -1) * Math.min(off(ft), bk ? off(2640) + 12 : off(31680)), s = side(a), lr = / left/.test(s) ? -1 : / right/.test(s) ? 1 : 0;
    if (a.rel === 'beside') return { both: true, bk, a: CAR - 20, b: CAR + 20, lr: 0 };
    const p = (a.exact ? [Math.max(20, a.ft - a.errFt), a.ft + a.errFt] : [a.minFt, a.maxFt ?? 1e6]).map(y).sort((m, n) => m - n);
    return { a: p[0], b: p[1], area: !a.exact, best: a.ft && !a.coarse ? y(a.ft) : null, mid: (p[0] + p[1]) / 2, bk, lr };
  }

  // ---- rows as near to their place as they fit, in the order of the road
  function place(list) {
    const N = END - TOP, n = list.length, best = [], from = [];
    for (let i = 0; i < n; i++) {
      const { at: m, h, thin } = list[i], mid = (m.a + m.b) / 2, gap = i ? list[i].gap : 0; best[i] = new Float64Array(N + 1).fill(1e15); from[i] = new Int16Array(N + 1);
      let run = i ? 1e15 : 0, arg = 0;
      for (let t = 0; t + h <= N; t++) {
        if (i) { const q = t - gap - list[i - 1].h; if (q >= 0 && best[i - 1][q] < run) { run = best[i - 1][q]; arg = q; } }
        const y = t + TOP, d = m.both ? y + h / 2 - CAR : thin ? y + h - (m.best ?? m.mid) : y + h / 2 - mid, out = m.both || thin ? 0 : Math.max(0, y - m.a, m.b - y - h);
        best[i][t] = m.both && Math.abs(d) > .5 ? 1e15 : run + d * d * (thin ? 1 : .4) + out * out * 4; from[i][t] = arg;
      }
    }
    const low = Math.min(...best[n - 1]); if (low > 1e14) return null;
    let t = best[n - 1].indexOf(low); for (let i = n - 1; i >= 0; i--) { list[i].top = t + TOP; t = from[i][t]; }
    return low;
  }

  // ---- one edge of a ribbon: level at y0, level at y1, two arcs of R and, if it is far, a straight between them
  const reach = d => d < .3 ? 0 : d < 2 * R ? 2 * R * Math.sin(Math.acos(1 - d / (2 * R))) : 2 * R;
  const edge = (y0, y1, xe) => { const d = Math.abs(y1 - y0), s = y1 > y0 ? 1 : 0, g = s ? 1 : -1, dx = reach(d); if (d < .3) return [[xe, y0, 'L']];
    return d < 2 * R ? [[xe - dx, y0, 'L'], [xe - dx / 2, (y0 + y1) / 2, s], [xe, y1, 1 - s]] : [[xe - dx, y0, 'L'], [xe - R, y0 + g * R, s], [xe - R, y1 - g * R, 'L'], [xe, y1, 1 - s]]; };
  const run = p => p.map(([x, y, k]) => k === 'L' ? `L${r1(x)} ${r1(y)}` : `A${R} ${R} 0 0 ${k} ${r1(x)} ${r1(y)}`).join('');
  const back = p => p.map((q, i) => { const n = p[i + 1]; return [q[0], q[1], n && n[2] !== 'L' ? 1 - n[2] : 'L']; }).reverse();
  const lane = (a, b, f = 1) => `M${r1(X - hw(a) * f)} ${r1(a)}H${r1(X + hw(a) * f)}L${r1(X + hw(b) * f)} ${r1(b)}H${r1(X - hw(b) * f)}Z`;   // a piece of the road

  // ---- ribbons side by side: none crosses another
  function nest(rows) {
    const A = rows.map(a => a.at), n = rows.length;
    for (const r of rows) if (!r.at.area && !r.at.both) { const m = r.at, k = r.thin ? 1 : Math.min(15, Math.max(r.lead ? 9 : 4, (m.b - m.a) / 2)); m.a = m.best - k; m.b = m.best + k; }
    for (let i = 1; i < n; i++) if (!A[i].area && !A[i - 1].area && !A[i].both && !A[i - 1].both) { const d = 12 - (A[i].best - A[i - 1].best); if (d > 0) for (const [m, q] of [[A[i - 1], -d / 2], [A[i], d / 2]]) { m.best += q; m.a = m.best - 4; m.b = m.best + 4; } }   // two on one spot step aside
    A.forEach((m, i) => { m.na = m.a; m.nb = m.b; if (m.area) { const lo = Math.max(...A.slice(0, i).map(q => q.b + 4), m.a), hi = Math.min(...A.slice(i + 1).map(q => q.a - 4), m.b); if (hi - lo >= 8) { m.na = lo; m.nb = hi; } } });   // a wide start leaves the road only where no other stands
    const e = rows.flatMap(r => r.at.both ? [] : r.thin ? [{ m: r.at, k: 'up', y0: r.at.best ?? r.at.mid, y1: r.top + r.h, thin: 1 }] : [{ m: r.at, k: 'up', y0: r.at.na, y1: r.top }, { m: r.at, k: 'dn', y0: r.at.nb, y1: r.top + r.h }]); e.forEach(q => q.m[q.k] = 0);
    for (let i = 1; i < e.length; i++) { const p = e[i - 1], q = e[i]; if (p.y1 > p.y0 + 2 && q.y1 > q.y0 + 2 && q.y0 < p.y1) q.m[q.k] = p.m[p.k] + (q.k === 'up' ? 3 : 7); }
    for (let i = e.length - 2; i >= 0; i--) { const p = e[i + 1], q = e[i]; if (p.y1 < p.y0 - 2 && q.y1 < q.y0 - 2 && q.y0 > p.y1) q.m[q.k] = p.m[p.k] + (q.k === 'dn' ? 3 : 7); }
    for (R of [26, 22, 18, 14, 10, 8]) if (e.every(q => EDGE + R - q.m[q.k] - reach(Math.abs(q.y1 - q.y0)) >= X + hw(q.y0) - .5)) break;
  }
  function shape(r) {
    const m = r.at, XF = EDGE + R, x0 = y => X + hw(y) - 2;
    if (r.thin) { const y1 = r.top + r.h, y0 = m.best ?? m.mid; return { line: `M${r1(m.lr < 0 ? X - hw(y0) - 14 : m.best && !m.lr ? X : X + hw(y0))} ${r1(y0)}${run(edge(y0, y1, XF - m.up))}L${W} ${r1(y1)}` }; }
    return { fill: `M${r1(x0(m.na))} ${r1(m.na)}${run(edge(m.na, r.top, XF - m.up))}L${W} ${r1(r.top)}V${r1(r.top + r.h)}${run(back(edge(m.nb, r.top + r.h, XF - m.dn)))}L${r1(x0(m.nb))} ${r1(m.nb)}Z` };
  }

  // ---- the words of a row: how far (and closer or away), what, which way and how sure
  function small(r) {
    const a = r, y = r.top + (r.thin ? 0 : r.at.both ? 12 : 15), soft = silent(a) ? C.quiet : C.word, [n, u] = far(a), mv = move(a), b1 = y + 26, b2 = b1 + 25, b3 = b2 + 23, nx = T + width(n, M, 500) - ink(n, M, 500) + 5;
    return text(n, T, b1, M, 500, soft) + (u ? text(u, nx, b1, XS, 500, C.quiet) : a.band === 'FAR' ? text(`over ${a.minFt} ft`, nx + 3, b1, XS, 500, C.quiet) : '') + (mv ? sign(mv[0], a.at.bk, TR - width(mv[1], XS, 500) - 23, b2 - 16, C.word) + text(mv[1], TR, b2, XS, 500, C.word, { end: 1 }) : '')
      + text(a.name, T, b2, XS, 600, soft) + text([`${side(a)}, ${sure(a)}`].map(t => width(t, XS, 500) > TR - T ? t.replace(/ ft$/, '') : t)[0], T, b3, XS, 500, C.quiet);
  }
  const heroOf = r => r.h >= 300;
  function big(r) {
    const a = r, k = C.ground, [n, u] = far(a), mv = move(a), hero = heroOf(r), ts = hero ? [L, M].find(s => width(mv?.[1] ?? '', s, 500) + s * .82 + 4 <= TR - T) ?? M : S, us = M, tl = n[0] === '~' ? 1 : 0, num = tl ? n.slice(1) : n, tw = tl ? width('~', L, 500) + 1 : 0, uw = tw + (u ? width(u, us, 500) + 5 : 0);
    const ns = (hero ? [176, 168, 160, 152, 144, 136, 128, 120, 104, 88, 72, 56] : [104, 96, 88, 72, 64, 56]).find(s => width(num, s, 500) - ink(num, s, 500) + uw <= TR - T + 1) ?? 52, caps = [mv ? ts * CAP : 0, ns * CAP, S * CAP, XS * CAP], g = hero ? [34, 34, 14] : [17, 17, 11], sum = caps.reduce((p, q) => p + q) + g.reduce((p, q) => p + q);
    const extra = hero ? Math.min(1.5, (r.h - 60 - sum) / 60 / 2 + 1) : 1, gs = g.map((v, i) => i < 2 ? v * extra : v), all = caps.reduce((p, q) => p + q) + gs.reduce((p, q) => p + q); let y = r.top + (r.h - all) / 2 - 1; const o = [];
    y += caps[0]; if (mv) o.push(sign(mv[0], a.at.bk, T - 3 * ts / 24, y - ts * CAP / 2 - 9 * ts / 21, k, ts / 21), text(mv[1], T + ts * .82 + 3, y, ts, 500, k)); 
    y += gs[0] + caps[1]; o.push(text(num, T + tw, y, ns, 500, k)); if (tl) o.push(text('~', T, y - ns * CAP / 2 + L * .3, L, 500, k)); if (u) o.push(text(u, T + tw + width(num, ns, 500) - ink(num, ns, 500) + 5, y - (ns - us) * CAP, us, 500, k));
    y += gs[1] + caps[2]; o.push(text(a.name, T, y, S, 600, k)); y += gs[2] + caps[3]; o.push(icon(a, TR - 39, y - 43, 40, k)); o.push(text(`${side(a)}, ${sure(a)}`, T, y, XS, 500, k));
    return o.join('');
  }

  // ---- the car from above, 28 x 56
  const car = y => `<path transform="translate(${X} ${y})" d="M-8.5 -27.6C-4 -28.8 4 -28.8 8.5 -27.6C11.6 -26.6 13 -23.6 13 -19V19.5C13 24.4 11.6 27 8.5 27.6C4 28.4 -4 28.4 -8.5 27.6C-11.6 27 -13 24.4 -13 19.5V-19C-13 -23.6 -11.6 -26.6 -8.5 -27.6Z" fill="${C.word}"/><path transform="translate(${X} ${y})" d="M-10 -7.6C-4 -11 4 -11 10 -7.6L8 -.8C3 -2 -3 -2 -8 -.8ZM-8 15.4C-3 14.6 3 14.6 8 15.4L9.4 20.4C3 22 -3 22 -9.4 20.4Z" fill="${C.ground}"/>`;
  const pill = (x, w, name, inner) => `<rect data-touch="${name}" x="${x}" y="812" width="${w}" height="76" rx="26" fill="${C.road}"/>${inner}`;

  function draw(el, sc) {
    const rows = sc.alerts.map(a => ({ ...a, at: start(a) })), pos = a => a.rel === 'beside' ? 0 : (a.at.bk ? -1 : 1) * (a.ft ?? (a.minFt + (a.maxFt ?? 9e3)) / 2); rows.sort((a, b) => pos(b) - pos(a));
    const n = rows.length, lead = n ? rows.find(a => a.id === (sc.leader ?? sc.alerts[0].id)) : null, o = [], put = s => o.push(s), bk = rows.some(a => a.at.bk);
    if (n) {
      for (const r of rows) { r.lead = r === lead; r.thin = r !== lead && (miles(r) || silent(r)); r.h = r.thin ? 84 : r.at.both ? 94 : 100; } rows.forEach((r, i) => r.gap = rows[i - 1]?.thin ? 20 : r === lead || rows[i - 1] === lead ? 16 : 14);
      const near = lead.ft ?? lead.minFt; for (lead.h = Math.round(Math.min(lead.at.both ? 200 : 720, Math.max(200, 200 + 258 * Math.log(1000 / near)))); !place(rows) && lead.h > 150; lead.h -= 2); nest(rows);
    }
    // the road
    put(`<path d="${lane(FARY, CAR)}${lane(CAR, CAR + 36)}${rows.some(r => r.at.bk && !(r.thin && r.at.area)) ? lane(Math.max(CAR + 110, Math.min(CAR + 118, ...rows.filter(r => r.at.bk).map(r => r.at.a))), NEARY + 12) : ''}" fill="${C.road}"/>`);
    // ribbons
    for (const r of rows) { const m = r.at, c = r === lead ? C.signal : C.road;
      if (m.both) { for (const q of [-1, 1]) { if (r.h > 110) { put(`<rect x="${q < 0 ? -40 : X + 60}" y="${r1(r.top)}" width="${q < 0 ? X - 20 : W}" height="${r.h}" rx="${R}" fill="${c}"/>`); continue; } const z = 65, a = r.top + 5, b = r.top + r.h - 5, xa = X + q * Math.sqrt(z * z - (CAR - a) ** 2), xb = X + q * Math.sqrt(z * z - (b - CAR) ** 2), e = q < 0 ? -20 : W + 20; put(`<path d="M${e} ${r1(a)}H${r1(xa)}A${z} ${z} 0 0 ${q > 0 ? 1 : 0} ${r1(xb)} ${r1(b)}H${e}Z" fill="${c}" stroke="${c}" stroke-width="10" stroke-linejoin="round"/>`); } continue; }
      const s = shape(r); if (m.area && silent(r) && r !== lead) { const [p, q] = m.bk ? [m.b, m.a] : [m.a, m.b], w = hw(p) - 1, z = hw(q) - 1; put(`<path d="M${r1(X - w)} ${r1(p)}L${r1(X - z)} ${r1(q)}H${r1(X + z)}L${r1(X + w)} ${r1(p)}${r.maxFt ? 'Z' : ''}" fill="none" stroke="${C.line}" stroke-width="2"/>`); } else if (m.area) put(`<path d="${lane(m.a, m.b)}" fill="${r === lead ? C.signal : C.line}"/>`); else if (r === lead && m.lr <= 0) put(`<path d="${lane(m.a, m.b)}" fill="${c}"/>`);
      if (m.lr < 0 && !r.thin) put(`<path d="M${r1(X - hw(m.best))} ${r1(m.best)}H${r1(X - hw(m.best) - 14)}" stroke="${c}" stroke-width="16" stroke-linecap="round" fill="none"/>`);
      put(s.line ? `<path d="${s.line}" fill="none" stroke="${C.line}" stroke-width="2"/>` : `<path d="${s.fill}" fill="${c}"/>`); }
    // one bar for every second you drive, ten in all; black where the alert covers the road
    const sec = i => CAR - off(i * sc.mph * 1.46667), y10 = sec(10), covers = rows.filter(r => !r.at.both && !r.at.bk && (r.at.area || r === lead && r.at.lr <= 0)), hit = y => covers.find(r => y > r.at.a && y < r.at.b);
    for (let i = 1; i <= 10; i++) { const y = sec(i), p = Math.abs(sec(i - 1 || .4) - y), t = Math.max(2.4, Math.min(7, p * .36)); if (covers.some(r => y < r.at.b)) continue; let a = y - t / 2; const b = y + t / 2; for (const { at: m } of covers) a = Math.max(a, m.b + 4); if (b - a > 2.3) put(`<path d="${lane(a, b, .64)}" fill="${C.word}"/>`); }
    if (lead?.fastClosing) { const m = lead.at, d = m.bk ? -1 : 1, e = m.bk ? m.a : m.b, h = 11; for (const q of [0, 1]) { const y = m.best + d * (12 + q * h), x = hw(y) * .6; put(`<path d="M${r1(X - x)} ${r1(y - 0)}L${X} ${r1(y + 7 * d)}L${r1(X + x)} ${r1(y)}" fill="none" stroke="${C.ground}" stroke-width="4"/>`); } }
    // the scale. The lower half only when something is behind
    const spots = rows.map(r => r.at.best).filter(Boolean), labels = []; for (const [f, t] of [[31680, '6 mi'], [10560, '2 mi'], [2640, '½ mi'], [1000, '1,000 ft'], [300, '300 ft'], [100, '100 ft']]) for (const d of bk && f <= 2640 ? [-1, 1] : [-1]) { const y = CAR + d * off(f); if (!rows.some(a => a.at.lr < 0 && Math.abs(a.at.best - y) < 18)) labels.push([t, y]); }
    for (const [t, y] of labels) { const [f, u] = t.split(' '), k = lead?.at.both && y > lead.top && y < lead.top + lead.h ? C.ground : C.line; if (k === C.ground) continue; put(text(f, 12, y + 6.8, XS, 500, k) + text(u, 12 + width(f, XS, 500) - ink(f, XS, 500) + 4, y + 6.8, XS, 500, k)); }
    // places: one dot, on the road, left or right of it
    for (const r of rows) if (r.at.best && !(r.at.area && rows.some(q => q !== r && q.at.best && Math.abs(q.at.best - r.at.best) < 14))) put(`<circle cx="${r1(X + r.at.lr * (hw(r.at.best) + 14))}" cy="${r1(r.at.best)}" r="${r === lead ? 6 : 5}" fill="${r === lead || r.at.area ? C.ground : C.word}"/>`);
    // where ten seconds end
    { const x = X + hw(y10) + 7, on = hit(y10), w = 28, free = on ? y10 - 9 > on.at.na && y10 + 9 < on.at.nb && !spots.some(y => Math.abs(y - y10) < 14) : rows.every(r => r.top > y10 + 9 || r.top + r.h < y10 - 9 || EDGE > x + w + 3 && (r.at.b < y10 - 12 || r.at.a > y10 + 12));
      if (on && free) put(`<path d="${lane(y10 - 1.2, y10 + 1.2, .64)}" fill="${C.ground}"/>`); if (free) put(text('10', x, y10 + 6.8, XS, 500, on === lead && on ? C.ground : C.quiet) + text('s', x + width('10', XS, 500) - ink('10', XS, 500) + 3, y10 + 6.8, XS, 500, on === lead && on ? C.ground : C.quiet)); }
    put(car(CAR));
    // the speed: alone it has the whole place; an alert takes it and the speed goes to the car
    if (!n) { const t = String(sc.mph), s = [264, 248, 232, 216, 200, 184, 168, 152].find(s => width(t, s, 500) - ink(t, s, 500) * 2 <= TR - T), y = CAR + 36; put(text(t, T, y, s, 500, C.word) + text('mph', T, y + 38, S, 500, C.word) + text('Listening', T + width(t, s, 500) - 2 * ink(t, s, 500), y + 38, S, 500, C.quiet, { end: 1 })); }
    else if (rows.some(r => r.at.bk && r.at.a < CAR + 108) && !rows.some(r => r.at.both)) put(text(sc.mph, X - HW - 9, CAR + 14, sc.mph > 99 ? M : L, 500, C.word, { end: 1 }) + text('mph', X - HW - 9, CAR + 35, XS, 500, C.word, { end: 1 }));
    else put(text(sc.mph, X, CAR + 48 + L * CAP, sc.mph > 99 ? M : L, 500, C.word, { mid: 1 }) + text('mph', X, CAR + 48 + L * CAP + 21, XS, 500, C.word, { mid: 1 }));
    rows.forEach(r => put(`<g data-alert>${r === lead ? big(r) : small(r)}</g>`));
    // keys
    const c = (t, x, y, w = 600, f = C.word) => text(t, x, y, XS, w, f, { mid: 1 }), dots = x => [-10, 0, 10].map(d => `<circle cx="${x + d}" cy="850" r="2.8" fill="${C.word}"/>`).join(''), mt = sc.hidden?.muted, mute = x => `<circle cx="${r1(x - width('Mute', XS, 600) / 2 - 8)}" cy="850.2" r="5" fill="${C.signal}"/>` + c('Mute', x + 8, 856.8);
    put(n > 1 ? pill(12, 98, 'Mute', mute(61)) + pill(118, 114, 'Mute all', mt ? c('Mute all', 175, 845.5) + c(`+${mt} muted`, 175, 868, 500, C.quiet) : c('Mute all', 175, 856.8)) : pill(12, 220, n ? 'Mute' : 'Mute all', n ? mute(122) : c('Mute all', 122, 856.8)));
    put(pill(240, 76, 'Menu', dots(278)) + pill(324, 76, 'Stop', c('Stop', 362, 856.8)));
    el.innerHTML = `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" style="display:block;background:${C.ground};font-family:'${FONT}',sans-serif;font-variant-numeric:tabular-nums">${o.join('')}</svg>`;
  }
  return { draw, C, forget: () => memo.clear() };
})();
