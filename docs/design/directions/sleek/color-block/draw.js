/* COLOR BLOCK. White is you, orange is the alert, and both stand on one scale.
 * The white bars are your next ten seconds, two seconds each; the scale makes the far ones thin, as a road does. The orange field begins where the thing is, so the bars below it are the time you have.
 * One function, BLOCK.draw(scene) -> SVG string. All places come from the data. Height alone is distance, sideways alone is bearing. */
window.BLOCK = (() => {
  const C = { black: '#000000', white: '#ffffff', grey: '#a3a3a3', key: '#1f1f1f', hot: '#ff6420' };
  const FONT = 'Geist', M = 20, W = 412, H = 915, R = W - M, CX = 206, CY = 396, CAP = .71, B = 600, N = 400, MI = 5280;
  const Z = { rest: 204, speed: 76, num: 40, row: 36, span: 32, text: 20 }, TOP = CY - Z.speed * CAP / 2; // the upper edge of the speed never moves

  // ---- the scale: logarithmic, never changed. 100 ft = U from the middle of the car, every tenfold is K more
  const U = 46, K = 54, S = 160, r = ft => U + K * Math.log10(Math.max(ft, 60) / 100), up = ft => CY - r(ft), down = ft => CY + r(ft), FAR = up(31680);
  const f1 = n => +n.toFixed(2), sin = d => S * Math.sin(d * Math.PI / 180), reach = s => up(s.mph * MI / 360);
  const road = (s, x0, x1) => [2, 4, 6, 8, 10].map(t => up(s.mph * MI / 3600 * t)).map((y, i, l) => [x0, y, x1, i ? Math.min(l[i - 1], TOP - 10) - 3 : TOP - 10]).filter(b => b[3] - b[1] >= 2);

  // ---- type. x is always the edge of the ink, not of the box, so that columns are true to the eye
  const cv = Object.assign(document.createElement('canvas'), { width: 700, height: 640 }).getContext('2d', { willReadFrequently: true }), seen = new Map();
  const meas = document.body.appendChild(Object.assign(document.createElement('span'), { style: `position:absolute;left:0;top:-999px;white-space:pre;font-family:${FONT}` }));
  const side1 = (ch, size, w) => { // free space left and right of the ink of one character, read from its pixels (measureText rounds)
    const id = ch + w; if (!seen.has(id)) { const Q = 400; cv.clearRect(0, 0, 700, 640); cv.font = `${w} ${Q}px ${FONT}`; cv.fillText(ch, 100, 440);
      const d = cv.getImageData(0, 0, 700, 640).data; let l = 700, e = 0; for (let i = 3; i < d.length; i += 4) if (d[i] > 127) { const x = (i >> 2) % 700; if (x < l) l = x; if (x > e) e = x; }
      seen.set(id, { l: (l - 100) / Q, r: (cv.measureText(ch).width + 100 - e - 1) / Q }); }
    const g = seen.get(id); return { l: g.l * size, r: g.r * size }; };
  const adv = (s, size, w, ls) => { meas.style.fontSize = size + 'px'; meas.style.fontWeight = w; meas.style.letterSpacing = ls * size + 'px'; meas.textContent = s; return meas.getBoundingClientRect().width - ls * size; };
  const ink = (s, size = Z.text, w = N, ls = 0) => { s = String(s); const l = side1(s[0], size, w).l, e = side1(s.at(-1), size, w).r, a = adv(s, size, w, ls); return { l, w: a - l - e }; };
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
  const T = (s, x, y, o = {}) => { const { size = Z.text, w = N, c = C.white, a = 'start', ls = 0, alert = 1, dx = 0 } = o, i = ink(s, size, w, ls), x0 = (a === 'start' ? x : a === 'end' ? x - i.w : x - i.w / 2) - i.l;
    return `<text x="${f1(x0)}" y="${f1(y)}" font-size="${size}" font-weight="${w}" fill="${c}"${ls ? ` letter-spacing="${f1(ls * size)}"` : ''}${dx ? ` dx="${dx}"` : ''}${alert ? ' data-alert' : ''}>${esc(s)}</text>`; };
  const box = (x0, y0, x1, y1, c) => x1 > x0 && y1 > y0 ? `<path fill="${c}" d="M${f1(x0)} ${f1(y0)}H${f1(x1)}V${f1(y1)}H${f1(x0)}Z"/>` : '';

  const OWN = { // simpler than the kit, same weight
    camera: '<path fill="currentColor" d="M3 26.5h2.6a2 2 0 0 1 2 2v3.7h7.2l3-7.6 5 2-3.6 9a2 2 0 0 1-1.9 1.3H7.6v5.6a2 2 0 0 1-2 2H3z"/><g transform="rotate(17 26 16)" fill="currentColor"><path d="M8.6 7.2h23.2a2.6 2.6 0 0 1 2.6 2.6v12.4a2.6 2.6 0 0 1-2.6 2.6H8.6A2.6 2.6 0 0 1 6 22.200V9.800a2.600 2.600 0 0 1 2.600-2.600zM37.400 9.600h5.600a2 2 0 0 1 2 2v8.800a2 2 0 0 1-2 2h-5.600z"/></g>',
    router: '<g fill="none" stroke="currentColor" stroke-width="5.6"><path d="M14.1 27.6a14 14 0 0 1 19.8 0"/><path d="M5.6 19.1a26 26 0 0 1 36.8 0"/></g><circle cx="24" cy="37.4" r="4.8" fill="currentColor"/>' };
  const glyph = (kind, x, y, s, c) => `<g color="${c}" transform="translate(${f1(x - s / 2)} ${f1(y - s / 2)}) scale(${+(s / 48).toFixed(4)})">${OWN[kind] ?? HK.glyph(kind, 'solid24')}</g>`;

  // ---- words
  const fmt = n => n.toLocaleString('en-US'), back = a => /^behind/.test(a.rel), here = a => a.rel === 'beside', none = a => a.ft == null && a.minFt == null;
  const say = a => none(a) ? { n: 'No range', u: '' } : a.band === 'FAR' ? { n: 'Far', u: '' } : a.band ? { n: `${a.minFt}–${a.maxFt}`, u: 'ft' } : a.exact && a.ft >= 1500 ? { n: (a.ft / MI).toFixed(1), u: 'mi' } : { n: (a.exact ? '' : '~') + fmt(a.ft), u: 'ft' };
  const sure = a => none(a) ? '' : a.ageMin ? `${a.ageMin} min old` : a.band === 'FAR' ? `over ${a.minFt} ft` : a.coarse ? 'rough' : a.exact ? `±${a.errFt} ft` : `${fmt(a.minFt)}–${fmt(a.maxFt)} ft`;
  const side = a => / (left|right)$/.exec(a.rel)?.[0] ?? (back(a) && a.bearing != null && Math.abs(a.bearing) < 165 ? (a.bearing > 0 ? ' right' : ' left') : '');
  const way = a => a.rel === 'unknown' ? 'No direction' : here(a) ? 'Either side' : (back(a) ? 'Behind' : 'Ahead') + side(a);
  const mins = t => { const h = Math.round(t / 30); return h % 2 ? `${(h - 1) / 2 || ''}½` : h / 2; };
  const move = a => a.muted ? `muted ${a.muted}` : a.silentS ? `quiet for ${a.silentS} s` : a.etaS >= 60 ? `in ${mins(a.etaS)} min` : a.etaS ? `in ${a.etaS} s` : a.fastClosing ? 'closing fast' : a.circling ? 'circling' : a.trend;
  const line = a => [way(a), move(a)].filter(Boolean).join(', ');
  const place = a => back(a) ? -(a.ft ?? a.minFt) : here(a) ? 0 : a.ft ?? (a.minFt + a.maxFt) / 2;
  const order = l => [...l].sort((p, q) => place(q) - place(p));

  // ---- the picture. Every mark takes its color from the ground it stands on. 'Ahead' or 'behind' without a bearing is as wide as the picture
  const span = a => a.exact ? [a.ft, a.ft] : [a.minFt, a.maxFt ?? a.minFt];
  const wide = a => { const u = Math.max(a.bearingUnc ?? 5, 5); return a.bearing == null ? [100, W - 100] : [CX + sin(a.bearing) - sin(u), CX + sin(a.bearing) + sin(u)]; };
  function picture(s, a, rest) {
    const half = ink(s.mph, Z.speed, B, -.04).w / 2, side = half + 18, slab = [CX - half, Math.min(reach(s), TOP - 16), CX + half, TOP - 10], hot = [], [lo, hi] = none(a) ? [100, 100] : span(a);
    if (none(a) || here(a)) { const y1 = none(a) ? down(300) : CY + 40; hot.push([0, 0, W, none(a) ? up(300) : FAR], [0, 0, CX - side, y1], [CX + side, 0, W, y1]); if (none(a)) hot.push([0, down(100) + 10, W, y1]); }
    else hot.push(back(a) ? [0, down(lo), W, H] : [0, 0, W, up(lo)]);
    const within = (l, x, y) => l.some(([x0, y0, x1, y1]) => x > x0 && x < x1 && y > y0 && y < y1), ground = (x, y) => within(hot, x, y) ? C.hot : C.black;
    const G = 6, room = [slab[0] - G, slab[1] - G, slab[2] + G, slab[3]], cells = (x0, y0, x1, y1, tone) => { // cut at every edge of color, joined again where the tone is the same
      const at = (l, p, q) => [p, ...[...new Set(l)].filter(v => v > p + .5 && v < q - .5).sort((m, n) => m - n), q], X = at([slab[0], slab[2], room[0], room[2], ...hot.flatMap(b => [b[0], b[2]])], x0, x1), Y = at([slab[1], room[1], slab[3], ...hot.flatMap(b => [b[1], b[3]])], y0, y1), all = new Set(X.slice(1).flatMap((x, i) => Y.slice(1).map((y, j) => tone((x + X[i]) / 2, (y + Y[j]) / 2)))); let o = '';
      if (all.size === 1) return [...all][0] ? box(x0, y0, x1, y1, [...all][0]) : ''; // one piece, no seam
      for (let j = 1; j < Y.length; j++) for (let i = 1, x = X[0], c; i < X.length; i++) { const t = k => tone((X[k - 1] + X[k]) / 2, (Y[j - 1] + Y[j]) / 2); c = t(i); if (i + 1 < X.length && t(i + 1) === c) continue; if (c) o += box(x, Y[j - 1], X[i], Y[j], c); x = X[i]; }
      return o; };
    const put = (x0, y0, x1, y1, onBlack = C.white) => cells(x0, y0, x1, y1, (x, y) => within([room], x, y) ? '' : ground(x, y) === C.hot ? C.black : onBlack); // behind the slab, 6 px clear of it
    const over = (x0, y0, x1, y1, onBlack = C.white) => cells(x0, y0, x1, y1, (x, y) => ground(x, y) === C.hot ? C.black : onBlack); // on top of it, after wipe()
    const wipe = (x0, y0, x1, y1) => cells(x0, y0, x1, y1, ground);
    let art = hot.map(b => box(...b, C.hot)).join('') + road(s, slab[0], slab[2]).map(b => box(...b, C.white)).join(''); const P = { ground, put, over, wipe, slab, room, side, taken: [room], edges: hot.flatMap(b => [b[1], b[3]]).filter(y => y > 0 && y < H && ground(6, y - 1) !== ground(6, y + 1)) };
    if (none(a)) return { ...P, art };
    if (here(a)) { const w = K * Math.log10(hi / lo); art += box(CX - side - w - 1.25, CY - 40, CX - side - w + 1.25, CY + 40, C.black) + box(CX + side + w - 1.25, CY - 40, CX + side + w + 1.25, CY + 40, C.black); }
    else if (a.exact) { const [x0, x1] = wide(a), y = back(a) ? down(a.ft) : up(a.ft), l = x0 < slab[0] - G ? box(x0, y - 6, Math.min(x1, slab[0] - G), y + 6, C.white) : '', q = x1 > slab[2] + G ? box(Math.max(x0, slab[2] + G), y - 6, x1, y + 6, C.white) : ''; art += back(a) ? box(x0, y - 6, x1, y + 6, C.white) : slab[1] - G > y + 6 ? box(x0, y - 6, x1, y + 6, C.white) : l + q; }
    else { const y = back(a) ? down(hi) : up(hi), m = back(a) ? (y + down(lo)) / 2 : (y + up(lo)) / 2, tw = ink(sure(a), Z.text, B).w, hit = rest.some(b => b.exact && b.rel !== 'unknown' && wide(b)[1] > R - tw - 8 && Math.abs(CY + (back(b) ? 1 : -1) * r(b.ft) - m) < 12), ty = hit ? y - 17 : m;
      art += (slab[1] - y > 4 || y > slab[3] ? box(104, y - 1.25, W, y + 1.25, C.black) : put(104, y - 1.25, W, y + 1.25)) + T(sure(a), R, ty + 7, { w: B, c: C.black, a: 'end' }); P.taken.push([R - tw - 6, ty - 9, W, ty + 9]); }
    return { ...P, art }; }
  function ruler(P, ahead, behind) { // short ticks on the edge of the glass, labels in one column. A label keeps off the edge of the field, its tick does not move; on the edge itself the field has its own number
    const t = (ft, s, sg) => { const y = CY + sg * r(ft), e = P.edges.find(v => Math.abs(v - y) < 9.5), ty = e == null ? y : e + (y < e + 2 ? -9.5 : 9.5), ink2 = v => P.ground(6, v) === C.hot ? C.black : C.grey;
      return box(0, y - 1.25, 12, y + 1.25, ink2(y - 1)) + (e != null && Math.abs(e - y) < 3 ? '' : T(s, M, ty + 7, { c: ink2(ty), alert: 0 })); }, near = [[100, '100'], [300, '300'], [1000, '1,000 ft']];
    return (ahead ? [[31680, '6 mi'], [2 * MI, '2 mi'], [MI / 2, '½ mi'], ...near].map(([f, s]) => t(f, s, -1)).join('') : '') + (behind ? near.map(([f, s]) => t(f, s, 1)).join('') : ''); }
  function marks(P, list) { // an exact place is one bar, as wide as the doubt in its bearing. A rough one is an area, grey
    let under = '', o = ''; const free = b => !P.taken.some(t => b[0] < t[2] && b[2] > t[0] && b[1] < t[3] && b[3] > t[1]), seat = list.filter(a => !none(a) && a.rel !== 'unknown').map(a => { const [lo, hi] = span(a), [x0, x1] = wide(a), sg = back(a) ? 1 : -1;
      if (here(a)) { const w = K * Math.log10(hi / lo); return { a, bars: [[CX - P.side - w, CY - 40, CX - P.side, CY + 40], [CX + P.side, CY - 40, CX + P.side + w, CY + 40]] }; }
      const ya = CY + sg * r(lo), yb = a.exact ? ya : lo === hi ? ya + sg * 3 : CY + sg * r(hi); return { a, bars: [a.exact ? [x0, ya - 3, x1, ya + 3] : [x0, Math.min(ya, yb), x1, Math.max(ya, yb)]] }; }); // no far limit known: only a line where it begins
    P.taken.push(...seat.flatMap(m => m.bars));
    for (const { a, bars } of seat) { const c = a.muted || !a.exact ? C.grey : C.white, l = bars[0], q = bars.at(-1), y = (q[1] + q[3]) / 2;
      for (const b of bars) if (!a.exact) o += P.put(...b, c); else { // on the road it takes the whole road at its height; at the edge of it, it stands behind
        const [r0, , r1, base] = P.slab, on = Math.min(b[2], r1) - Math.max(b[0], r0), deep = on > 0 && b[1] < base && b[3] > P.slab[1] - 4, full = deep && on > 24;
        if (full || !deep) under += P.wipe(full ? Math.min(r0, b[0] - 5) : b[0] - 5, b[1] - 4, full ? Math.max(r1, b[2] + 5) : b[2] + 5, b[3] + 4); o += deep && !full ? P.put(...b, c) : P.over(...b, c); }
      const x = [q[2] + 20, l[0] - 20].find(x => x > 100 && x < W - 14 && P.ground(x - 13, y) === P.ground(x + 13, y) && free([x - 13, y - 12, x + 13, y + 12])); // its sign stands level with it, or not at all
      if (x) { P.taken.push([x - 13, y - 12, x + 13, y + 12]); under += P.wipe(x - 17, y - 13, x + 17, y + 13); o += glyph(a.kind, x, y, 24, P.ground(x, y) === C.hot ? C.black : a.silentS || a.muted ? C.grey : C.white); } }
    return under + o; }

  // ---- words of the leader and rows
  const big = (a, top, base) => { // the size depends on how many figures there are, not on which: it does not flicker while the number runs
    const { n, u } = say(a), ls = -.055, uw = u ? ink(u, Z.num, B).w + 10 : 0, about = n[0] === '~', o = { w: B, c: C.black }, s0 = (base - top) / CAP;
    const gap = about ? .035 - side1('~', 1, B).r - side1(n[1], 1, B).l - ls : 0; // the ~ stands a hair apart from the first figure
    const long = (t, z) => ink(t, z, B, ls).w + gap * z, size = Math.floor(Math.min(s0, s0 * (R - M - uw) / long(n.replace(/\d/g, '0'), s0))), x = M + long(n, size) + 10;
    return { o: T(n, M, base, { ...o, size, ls, dx: gap && `0 ${f1(gap * size)}` }) + (u ? T(u, x, base, { ...o, size: Z.num }) : ''), x, top: base - size * CAP }; };
  const tight = a => a.exact ? 1 : 0; // the doubt of an exact place stands at its unit, that of an estimate in the field
  function leader(a) { const o = { w: B, c: C.black }, y = back(a) ? 494 : 0, g = big(a, 82 + y, 182 + y); return T(a.name, M, 63 + y, o) + T(line(a), R, 63 + y, { ...o, a: 'end' }) + g.o + (tight(a) && !back(a) ? T(sure(a), g.x, g.top + Z.text * CAP, o) : ''); }
  function alone(a) { const b = back(a), g = b ? big(a, 540, 664) : big(a, 57, 181), o = { size: Z.num, c: b ? C.black : C.white };
    return g.o + (tight(a) ? T(sure(a), g.x, g.top + Z.text * CAP, { w: B, c: C.black }) : '') + T(a.name, M, 722, { ...o, w: B }) + T(line(a), M, 773, o); }
  const row = (a, y) => { const { n, u } = say(a), UX = R - ink('mi').w, q = a.silentS || a.muted, z = /–/.test(n) ? Z.span : Z.row, c = q ? C.grey : C.white;
    return glyph(a.kind, M + 12.3, y - 7, 28, c) + T(a.name, 62, y, { w: B, c }) + T(line(a), 62, y + 22, { c: C.grey })
      + (u ? T(u, UX, y, { c: C.grey }) : '') + T(n, u ? UX - 6 : R, y, { size: z, w: B, a: 'end', ls: -.03, c }) + T(sure(a), R, y + 22, { c: C.grey, a: 'end' }); };
  const P0 = 56;
  function rows(rest, muted) { // stands on the keys, so it never jumps. 'You' is your place in the order of the road
    const n = rest.filter(a => !back(a) && !here(a)).length, m = rest.length - n; let o = '', y = 764;
    for (let i = rest.length - 1; i >= n; i--, y -= P0) o += row(rest[i], y);
    const yl = m ? y + P0 - 26 - 21 : 778, t = muted ? `+${muted} muted` : ''; y = yl - 44;
    for (let i = n - 1; i >= 0; i--, y -= P0) o += row(rest[i], y);
    return o + [[-9, -7], [-5, -1], [1, 9]].map(([p, q]) => box(M, yl + p, M + 28, yl + q, C.white)).join('') + T('You', 62, yl + 7, { c: C.grey }) + (t ? T(t, R, yl + 7, { c: C.grey, a: 'end' }) : ''); }
  const above = (rest, muted) => rest.map((a, i) => row(a, 72 + i * P0)).join(''); // the leader is behind: the others stand over the picture

  function keys(a) { const y = 812, h = 76, q = 38, mid = y + 45, x1 = M + 124, x2 = x1 + 2, x3 = x2 + 100, x4 = x3 + 2, x5 = M + 284, lab = { w: B, alert: 0 }; let o = '';
    const key = (n, d, c = C.key) => `<path data-touch="${n}" fill="${c}" d="${d}"/>`;
    if (a) o += key('Mute', `M${x1} ${y}V${y + h}H${M + q}a${q} ${q} 0 0 1 0 ${-h}Z`, C.white) + T('Mute', (M + x1) / 2 + 4, mid, { ...lab, c: C.black, a: 'mid' });
    else o += T('Listening', M, mid, { alert: 0, c: C.grey });
    o += key('Mute all', a ? `M${x2} ${y}H${x3}V${y + h}H${x2}Z` : `M${x3} ${y}V${y + h}H${x2 + q - 12}a${q} ${q} 0 0 1 0 ${-h}Z`) + T('Mute all', (x2 + x3) / 2, mid, { ...lab, a: 'mid' });
    o += key('Menu', `M${x4} ${y}H${x5 - q}a${q} ${q} 0 0 1 0 ${h}H${x4}Z`) + `<path fill="${C.white}" d="${[-8.2, -1.2, 5.8].map(d => `M${x4 + 15} ${y + q + d}h24v2.4h-24z`).join('')}"/>`;
    return o + `<circle data-touch="Stop" cx="${R - q}" cy="${y + q}" r="${q}" fill="${C.key}"/>` + T('Stop', R - q, mid, { ...lab, a: 'mid' }); }

  function calm(s) { // the same picture at rest: how fast, and how far that takes you in ten seconds
    const w = ink(s.mph, Z.rest, B, -.055).w / 2, base = TOP + Z.rest * CAP;
    return road(s, CX - w, CX + w).map(b => box(...b, C.white)).join('') + T(s.mph, CX, base, { size: Z.rest, w: B, a: 'mid', ls: -.055, alert: 0 }) + T('mph', CX, base + 34, { c: C.grey, a: 'mid', alert: 0 }); }

  function draw(s) { const a = s.alerts.find(x => x.id === s.leader) ?? s.alerts[0], rest = order(s.alerts.filter(x => x !== a)); let o = '';
    if (!a) o = calm(s); else { const P = picture(s, a, rest), low = back(a), all = [a, ...rest].filter(b => !none(b) && b.rel !== 'unknown');
      o += P.art + ruler(P, !low || all.some(b => !back(b) && !here(b)), all.some(b => back(b) || here(b))) + marks(P, rest);
      o += T(s.mph, CX, CY + Z.speed * CAP / 2, { size: Z.speed, w: B, a: 'mid', ls: -.04, alert: 0 }) + T('mph', CX, CY + 50, { c: C.grey, a: 'mid', alert: 0 });
      o += rest.length ? leader(a) + (low ? above(rest) : rows(rest, s.hidden?.muted)) : alone(a); }
    return `<svg width="412" height="915" viewBox="0 0 412 915" font-family="${FONT}" style="display:block">${o + keys(a)}</svg>`; }
  return { draw, forget: () => seen.clear() };
})();
