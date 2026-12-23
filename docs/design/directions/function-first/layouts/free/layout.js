/* PINNED. A distance ruler on which the driver is the zero.
 * Ahead = above the speed. Behind = below it. Beside, or direction unknown = on the driver's own row.
 * Every alert is a plate in a fixed slot, pinned to its true place on ONE logarithmic ruler. The lit part of the ruler = where it may be.
 */
(() => {
  const DAY = { bg: '#000', g1: '#191919', g2: '#303030', g3: '#737373', g4: '#b0b0b0', w: '#fff', on: '#000', on2: '#303030' };
  const NIGHT = { bg: '#000', g1: '#0c0c0c', g2: '#1c1c1c', g3: '#525252', g4: '#a0a0a0', w: '#b4b4b4', on: '#000', on2: '#0c0c0c' };
  const CAP = .711; // capital and digit height of Roboto Flex

  const NAR = '30%'; // the narrow cut

  // ---------- text helpers ----------
  const ms = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); ms.setAttribute('class', 'pin'); ms.style.cssText = 'visibility:hidden;width:10px;height:10px;overflow:hidden'; document.body.append(ms);
  const mt = document.createElementNS('http://www.w3.org/2000/svg', 'text'); ms.append(mt);
  const tw = (s, size, wt = 500, nar) => { mt.setAttribute('font-size', size); mt.setAttribute('font-weight', wt); mt.style.fontStretch = nar ? NAR : ''; mt.textContent = s; return mt.getComputedTextLength(); };
  const fit = (s, size, wt, max, min = 19) => { while (size > min && tw(s, size, wt) > max) size -= 1; return size; };
  const T = (x, y, s, size, wt, fill, anchor = 'start', nar) => `<text x="${r2(x)}" y="${r2(y)}" font-size="${size}" font-weight="${wt}" fill="${fill}" text-anchor="${anchor}"${nar ? ` style="font-stretch:${NAR}"` : ''}>${s}</text>`;
  const fitN = (s, size, wt, max, min = 19) => { for (const n of [false, true]) for (let z = size; z >= min; z -= .5) if (tw(s, z, wt, n) <= max) return { z, n }; return { z: min, n: true }; };
  // One line made of pieces {t, wt, col} or {draw, w}. Tries the wordings in order; each first in the normal, then in the narrow cut, never under 19.
  function line(wordings, x, base, size, max) {
    const gap = z => z * .42, W = (ps, z, n) => ps.reduce((w, p, i) => w + (i ? (p.tight ? 4 : gap(z)) : 0) + (p.draw ? p.w(z) : tw(p.t, z, p.wt, n)), 0);
    let hit; for (const ps of wordings) { for (const n of ps.wide ? [false] : [false, true]) { for (let z = size; z >= 19 && !hit; z -= .5) if (W(ps, z, n) <= max) hit = { ps, z, n }; if (hit) break; } if (hit) break; }
    hit ??= { ps: wordings[wordings.length - 1], z: 19, n: true };
    let q = x, o = ''; hit.ps.forEach((p, i) => { q += i ? (p.tight ? 4 : gap(hit.z)) : 0; if (p.draw) { o += p.draw(q, base, hit.z); q += p.w(hit.z); } else { o += T(q, base, p.t, hit.z, p.wt, p.col, 'start', hit.n); q += tw(p.t, hit.z, p.wt, hit.n); } });
    return { o, w: q - x, size: hit.z };
  }
  const r2 = v => Math.round(v * 100) / 100;
  const R = (x, y, w, h, r, fill, extra = '') => `<rect x="${r2(x)}" y="${r2(y)}" width="${r2(w)}" height="${r2(h)}" rx="${r}" fill="${fill}" ${extra}/>`;
  const icon = (k, x, y, s, c, mode = 'solid') => `<g transform="translate(${r2(x)} ${r2(y)}) scale(${s / 48})" color="${c}">${HK.glyph(k, s < 40 ? mode + '24' : mode)}</g>`;

  // ---------- facts into words ----------
  const nf = n => n >= 1000 ? n.toLocaleString('en-US') : String(n);
  const dist = a => {
    if (a.kind === 'r8') return { n: a.name, u: a.ghz + ' GHz' };
    if (a.coarse && !/\d/.test(a.band)) return { n: a.band, word: true };
    if (a.ft == null && !a.coarse) return { n: 'No distance', word: true };
    if (a.coarse) return { n: a.band.replace(' ft', ''), u: 'ft', coarse: true };
    const m = a.say.match(/^(~?)([\d.]+) (\w+)$/); return { est: !!m[1], n: m[3] === 'ft' ? nf(+m[2]) : m[2], u: m[3] };
  };
  const reach = a => a.ft == null && a.minFt == null; // no distance at all
  const kindName = a => a.kind === 'r8' ? 'R8 detector' : a.name;
  const spot = a => a.rel.startsWith('ahead') ? 'ahead' : a.rel === 'behind' ? 'behind' : 'around';
  const where = a => ({ 'ahead': 'Ahead', 'ahead right': 'Ahead, right', 'ahead left': 'Ahead, left', 'behind': 'Behind you', 'beside': 'Beside you', 'unknown': 'Direction unknown' })[a.rel];
  const side = a => ({ 'ahead right': 'ahead right', 'ahead left': 'ahead left' })[a.rel] ?? a.rel;
  const SHORT = { patrol: 'Radar', camera: 'Camera', router: 'Router', report: 'Report', aircraft: 'Aircraft', r8: 'R8' };
  const trend = (a, long) => a.passed ? 'passed' : a.fastClosing ? (long ? 'closing fast' : 'fast') : a.etaS != null ? (long ? 'closer, ' : '') + 'in ' + a.etaS + ' s' : a.trend;
  const sure = a => a.muted ? ['muted ' + a.muted] : a.silentS > 5 ? ['heard ' + a.silentS + ' s ago'] : a.kind === 'r8' ? ['no distance']
    : a.coarse ? (a.rel === 'beside' && !a.sideKnown ? ['left or right'] : [])
    : a.minFt ? [`${nf(a.minFt)}–${nf(a.maxFt)} ft`]
    : a.ageMin != null ? [a.ageMin + ' min old'] : a.altFt ? [(a.circling ? 'circling, ' : '') + nf(a.altFt) + ' ft up'] : a.memory ? ['from memory', 'memory'] : a.exact ? ['exact ±' + a.errFt + ' ft', 'exact'] : [];

  // ---------- one sign: kind inside, direction on its rim ----------
  function sign(a, cx, cy, D, c) { // c: {ink, rim, bg}
    const th = Math.max(7, D * .115), Rr = D / 2 - th / 2 - D * .045, p = (deg, r) => [cx + r * Math.sin(deg * Math.PI / 180), cy - r * Math.cos(deg * Math.PI / 180)].map(r2).join(' ');
    const arc = (b0, b1, w, col, x = '') => `<path d="M${p(b0, Rr)}A${r2(Rr)} ${r2(Rr)} 0 ${b1 - b0 > 180 ? 1 : 0} 1 ${p(b1, Rr)}" fill="none" stroke="${col}" stroke-width="${r2(w)}" ${x}/>`;
    let o = `<circle cx="${r2(cx)}" cy="${r2(cy)}" r="${r2(Rr)}" fill="none" stroke="${c.rim}" stroke-width="2.5"/>`;
    const s = D * .53, live = !a.passed && !a.muted && (a.confidence === 'high' || a.kind === 'router'); // a router is drawn hollow and broken anyway
    o += icon(a.kind, cx - s / 2, cy - s / 2, s, c.ink, live ? 'solid' : 'outline');
    if (a.bearing != null && a.bearingUnc <= 15) { // a point: a tooth that leaves the ring
      const b = a.bearing, h = 16, d = `M${p(b - h, Rr - th * .75)}L${p(b, D * .59)}L${p(b + h, Rr - th * .75)}Z`;
      o += arc(b - h - 5, b + h + 5, th + 5, c.bg) + `<path d="${d}" fill="${c.bg}" stroke="${c.bg}" stroke-width="7" stroke-linejoin="round"/><path d="${d}" fill="${c.ink}" stroke="${c.ink}" stroke-width="2" stroke-linejoin="round"/>`;
    } else if (a.rel === 'unknown') for (let i = 0; i < 12; i++) o += arc(i * 30 - 9, i * 30 + 9, th, c.ink);
    else {
      const w = a.bearing != null ? [[a.bearing, a.bearingUnc]] : a.rel === 'beside' ? [[90, 30], [-90, 30]] : [[{ ahead: 0, 'ahead right': 45, 'ahead left': -45, behind: 180 }[a.rel], a.bearingUnc ?? (/ (right|left)/.test(a.rel) ? 37.5 : 55)]];
      for (const [b, u] of w) o += arc(b - u, b + u, th, c.ink);
    }
    return o;
  }
  // trend: an arrow along the ruler. Toward the speed = closer.
  function arrow(a, x, base, size, col) {
    const s = size * .78, cy = base - size * CAP / 2, cx = x + s / 2, z = spot(a), t = a.passed ? 'away' : a.trend;
    if (a.circling && a.trend !== 'closer' && a.trend !== 'away' && a.trend !== 'steady') return { w: s + 7, o: `<path d="M${cx + s * .34} ${cy - s * .2}A${s * .4} ${s * .4} 0 1 0 ${cx + s * .38} ${cy + s * .14}" fill="none" stroke="${col}" stroke-width="3"/><path d="M${cx + s * .56} ${cy - s * .5}v${s * .46}h${-s * .46}z" fill="${col}"/>` };
    if (t === 'steady') return { w: s + 7, o: R(x, cy - s * .32, s, 3.4, 1, col) + R(x, cy + s * .14, s, 3.4, 1, col) };
    const deg = { ahead: 180, behind: 0, around: -90 }[z] + (t === 'away' ? 180 : 0);
    return { w: s + 7, o: `<path transform="rotate(${deg} ${r2(cx)} ${r2(cy)})" d="M${r2(cx)} ${r2(cy - s * .52)}L${r2(cx + s * .5)} ${r2(cy)}H${r2(cx + s * .17)}V${r2(cy + s * .5)}H${r2(cx - s * .17)}V${r2(cy)}H${r2(cx - s * .5)}Z" ${t === 'away' ? `fill="none" stroke="${col}" stroke-width="2.4" stroke-linejoin="round"` : `fill="${col}"`}/>` };
  }
  const SW = 27, SH = 16.5;
  const stair = (a, xr, yb, c, k = 1) => a.strength == null ? '' : `<g>${Array.from({ length: 8 }, (_, i) => { const w = SW * k / 8, h = SH * k * (i + 1.6) / 8.6; return R(xr - SW * k + i * w, yb - h, w - 1, h, .5, i < a.strength ? c.ink : c.off); }).join('')}</g>`;
  // the distance: number, unit, "~"
  function number(a, x, base, size, max, c) {
    const d = dist(a), us = Math.max(20, Math.round(size * .37)), wt = 700;
    if (d.word) { const s = fit(d.n, size, wt, max); return { o: T(x, base, d.n, s, wt, c.ink), size: s, w: tw(d.n, s, wt) }; }
    const width = s => (d.est ? tw('~', s, wt) : 0) + tw(d.n, s, wt) + 5 + tw(d.u, Math.max(20, Math.round(s * .37)), 600);
    let s = size; while (s > 28 && width(s) > max) s -= 1;
    let o = '', q = x; if (d.est) { o += T(q, base, '~', s, wt, c.ink); q += tw('~', s, wt); }
    o += T(q, base, d.n, s, wt, c.ink); q += tw(d.n, s, wt) + 5; o += T(q, base, d.u, Math.max(20, Math.round(s * .37)), 600, c.ink);
    return { o, size: s, w: q + tw(d.u, Math.max(20, Math.round(s * .37)), 600) - x };
  }
  const curl = c => ({ w: z => z * .95, draw: (x, y, z) => { const s = z * .8, cx = x + s / 2, cy = y - z * CAP / 2; return `<path d="M${r2(cx + s * .34)} ${r2(cy - s * .2)}A${r2(s * .4)} ${r2(s * .4)} 0 1 0 ${r2(cx + s * .38)} ${r2(cy + s * .14)}" fill="none" stroke="${c}" stroke-width="2.6"/><path d="M${r2(cx + s * .56)} ${r2(cy - s * .5)}v${r2(s * .46)}h${r2(-s * .46)}z" fill="${c}"/>`; } });
  const arr = (a, c) => { const two = a.fastClosing ? .66 : 0; return { w: z => arrow(a, 0, 0, z, '').w - 5 + two * z, draw: (x, y, z) => arrow(a, x, y, z, c).o + (two ? arrow(a, x + two * z, y, z, c).o : '') }; };
  function facts(a, x, base, size, max, c, long) { // arrow, trend, then how sure
    const head = [arr(a, c.ink), { t: trend(a, long), wt: 600, col: c.ink, tight: 1 }], sub = t => ({ t, wt: 500, col: c.sub });
    const w = a.muted ? [[...head, { w: z => z, draw: (q, y, z) => icon('muteone', q, y - z * .86, z, c.sub) }, { ...sub(sure(a)[0]), tight: 1 }], [head[0], { w: z => z, draw: (q, y, z) => icon('muteone', q, y - z * .86, z, c.sub) }, { ...sub(sure(a)[0]), tight: 1 }]] : sure(a).map(t => Object.assign([...head, sub(t)], { wide: t === 'from memory' }));
    if (a.circling && !a.muted) w.push([...head, curl(c.sub), { ...sub(nf(a.altFt) + ' ft up'), tight: 1 }], [...head, sub('circling')]);
    return line([...w, head], x, base, size, max).o;
  }
  const paint = (a, lead, P) => a.muted || a.passed ? { ink: P.g4, sub: P.g4, rim: P.g3, bg: P.bg, off: P.g2, plate: 'none', edge: P.g3 }
    : lead ? { ink: P.on, sub: P.on2, rim: P.g3, bg: P.w, off: P.g4, plate: P.w } : { ink: P.w, sub: P.g4, rim: P.g3, bg: P.g1, off: P.g3, plate: P.g1 };
  const plate = (b, c) => c.edge ? R(b.x + 1.25, b.y + 1.25, b.w - 2.5, b.h - 2.5, 13, 'none', `stroke="${c.edge}" stroke-width="2.5"`) : R(b.x, b.y, b.w, b.h, 14, c.plate);

  // ---------- a row, upright phone ----------
  function rowP(a, b, lead, P, G) {
    if (lead && b.h < 130) { const k = b.w < 280 ? 3 : 2; b = { ...b, y: b.y - k, h: b.h + 2 * k }; }
    const c = paint(a, lead, P), L = plate(b, c), right = b.x + b.w - 12;
    if (b.h >= 170 && !G.stack) { // alone in its zone: sign and name on top, the number over the full width
      const small = b.w < 280, pad = small ? 11 : 15, D = small ? 68 : 100, l3 = small ? 22 : 26, tx = b.x + pad + D + 14, tmax = right - tx, yb = b.y + b.h - pad, nm = kindName(a);
      const one = tw(nm, 27, 600) <= tmax, sz = fit(one ? nm : nm.split(' ').sort((p, q) => q.length - p.length)[0], small ? 25 : 31, 600, tmax), words = one ? [nm] : nm.split(' ');
      const lh = sz * 1.02, wsz = fit(where(a), 26, 500, tmax, 20), gw = 12, tot = CAP * (sz + wsz) + lh * (words.length - 1) + gw, top = b.y + pad + 4; let y = top + (D - tot) / 2 + CAP * sz, o = '';
      if (a.strength != null && tx + tw(words[0], sz, 600) + 10 > right - SW * 1.25) y = Math.max(y, b.y + 14 + SH * 1.25 + 7 + CAP * sz);
      for (const w of words) { o += T(tx, y, w, sz, 600, c.ink); y += lh; }
      o += T(tx, y - lh + gw + CAP * wsz, where(a), wsz, 500, c.sub);
      const hi = Math.max(top + D, y - lh + gw + CAP * wsz + 2), lo = yb - CAP * l3, N = number(a, 0, 0, (lo - hi - (small ? 18 : 22)) / CAP, b.w - pad - 12, c), nb = (hi + lo) / 2 + CAP * N.size / 2;
      return `<g data-alert>${L}${sign(a, b.x + pad + D / 2, top + D / 2, D, c)}${stair(a, right - 2, b.y + 14 + SH * 1.25, c, 1.25)}${o}${number(a, b.x + pad, nb, N.size, b.w - pad - 12, c).o}${facts(a, b.x + pad, yb, l3, b.w - 2 * pad, c, true)}</g>`;
    }
    if (b.h < 88) return rowS(a, b, lead, P, G, c, L);
    // sign with its word below it | name and strength, number, trend and certainty
    const big = b.w > 280, sw = G.sign, wd = fitN(side(a), G.stack ? 25 : big ? 21 : 19, 600, G.stack ? sw : big ? 76 : 66), wz = wd.z, down = a.bearing != null && Math.abs(a.bearing) > 100 ? D => D * .1 : () => 0, D = Math.min(sw, (b.h - 20 - CAP * wz) / (down(1) ? 1.1 : 1.06)), gp = 6 + down(D);
    const tx = b.x + 9 + sw + 9, tmax = b.x + b.w - 7 - tx, st = a.strength != null ? SW + 7 : 0, nw = fitN(kindName(a), G.stack ? 28 : b.h > 104 ? 23 : 21, 600, tmax - st - 5, 20), s1 = nw.z, nar = nw.n, l3 = G.stack ? 25 : b.h > 104 ? 21 : 20;
    const want = Math.min(G.stack ? 104 : 78, Math.max(lead ? 72 : 0, (b.h - CAP * (s1 + l3) - (G.stack ? 62 : big ? 38 : 28)) / CAP)), N = number(a, 0, 0, want, tmax, c), free = b.h - CAP * (s1 + l3 + N.size), g = Math.min(free / 3.5, G.stack ? 18 : 13), top = (free - 2 * g) / 2;
    let y = b.y + top + CAP * s1, o = T(tx, y, kindName(a), s1, 600, c.ink, 'start', nar) + stair(a, right, y, c);
    y += g + CAP * N.size; o += number(a, tx, y, N.size, tmax, c).o; y += g + CAP * l3; o += facts(a, tx, y, l3, tmax, c);
    const sx = b.x + 9 + sw / 2, y0 = b.y + (b.h - D - gp - CAP * wz) / 2 + (a.bearing != null && !down(D) ? D * .03 : 0);
    return `<g data-alert>${L}${sign(a, sx, y0 + D / 2, D, c)}${T(Math.min(sx, tx - (big ? 11 : 8) - tw(side(a), wz, 600, wd.n) / 2), y0 + D + gp + CAP * wz, side(a), wz, 600, c.ink, 'middle', wd.n)}${o}</g>`;
  }
  // crowded zone: number first, then arrow and name. Below 56 dp all on one line.
  function rowS(a, b, lead, P, G, c, L) {
    const one = b.h < 56, sw = one ? 38 : G.sign, D = Math.min(sw, (b.h - (one ? 5 : 8)) / 1.08), sx = b.x + (one ? 7 : 9) + sw / 2, cy = b.y + b.h / 2, tx = b.x + (one ? 14 + sw : 18 + sw), tmax = b.x + b.w - 7 - tx, nm = kindName(a);
    if (one) {
      const N = number(a, tx, cy + CAP * 16, 32, tmax * .62, c), q = tx + N.w + 9, n = t => ({ t, wt: 600, col: c.ink, tight: 1 });
      return `<g data-alert>${L}${sign(a, sx, cy, D, c)}${N.o}${line([[arr(a, c.ink), n(nm)], [arr(a, c.ink), n(SHORT[a.kind] ?? nm)]], q, cy + CAP * 10.5, 21, b.x + b.w - 7 - q).o}</g>`;
    }
    const z = 21, want = Math.min(lead ? 72 : 60, (b.h - CAP * z - 18) / CAP), N = number(a, 0, 0, want, tmax, c), g = Math.min(12, (b.h - CAP * (N.size + z)) / 3), y1 = b.y + (b.h - CAP * (N.size + z) - g) / 2 + CAP * N.size, y2 = y1 + g + CAP * z;
    const w = trend(a), room = N.w + 10 + tw(w, 20, 600) <= tmax - 4, n = { t: nm, wt: 600, col: c.ink, tight: 1 };
    return `<g data-alert>${L}${sign(a, sx, cy, D, c)}${number(a, tx, y1, N.size, tmax, c).o}${room ? T(b.x + b.w - 12, y1, w, 20, 600, c.ink, 'end') : ''}${line([[arr(a, c.ink), n, { t: side(a), wt: 500, col: c.sub }], [arr(a, c.ink), { ...n, t: SHORT[a.kind] ?? nm }, { t: side(a), wt: 500, col: c.sub }], [arr(a, c.ink), n]], tx, y2, z, tmax).o}</g>`;
  }
  // ---------- a row, phone sideways: everything on one line, number in a fixed column ----------
  function rowL(a, b, lead, P, G) {
    if (lead && b.h < 74) b = { ...b, y: b.y - 2, h: b.h + 4 };
    const c = paint(a, lead, P), L = plate(b, c), cy = b.y + b.h / 2, big = G.pw > 500, e = big ? 9 : 5, right = b.x + b.w - 14;
    if (b.h > 130 && !big) return rowP(a, b, lead, P, { ...G, sign: 104, stack: true });
    if (b.h > 130) {
      const D = Math.min(130, b.h - 44), sx = b.x + 20 + D / 2, nx = sx + D / 2 + 22, N = number(a, nx, 0, Math.min(140, (b.h - 60) / CAP), 244, c), tx = nx + N.w + 26, tm = right - tx, st = a.strength != null ? SW * 1.25 + 10 : 0;
      const f1 = fitN(kindName(a), 36, 600, tm, 25), f2 = fitN(where(a), 29, 500, tm, 22), L4 = [[kindName(a), f1.z, 600, c.ink, f1.n], [where(a), f2.z, 500, c.sub, f2.n]], z3 = 27, z4 = 25, d = sure(a)[0], g = 20;
      const tot = CAP * (L4[0][1] + L4[1][1] + z3 + (d ? z4 : 0)) + g * (d ? 3 : 2); let y = cy - tot / 2, o = '';
      for (const [s, z, w, col, n] of L4) { y += CAP * z; o += T(tx, y, s, z, w, col, 'start', n); y += g; }
      y += CAP * z3; o += line([[arr(a, c.ink), { t: trend(a, true), wt: 600, col: c.ink, tight: 1 }]], tx, y, z3, tm).o; if (d) o += line(sure(a).map(t => [{ t, wt: 500, col: c.sub }]), tx, y + g + CAP * z4, z4, tm - st).o; o += stair(a, right, y + (d ? g + CAP * z4 : 0), c, 1.25);
      return `<g data-alert>${L}${sign(a, sx, cy + (a.bearing != null ? 3 * Math.cos(a.bearing * Math.PI / 180) : 0), D, c)}${number(a, nx, cy + CAP * N.size / 2, N.size, 244, c).o}${o}</g>`;
    }
    const pt = a.bearing != null && a.bearingUnc <= 15, D = Math.min(G.sign, (b.h - 6) / (pt ? 1.09 : 1)), ry = cy + (pt ? D * .045 * Math.cos(a.bearing * Math.PI / 180) : 0), sx = b.x + e + G.sign / 2; // the whole ring, always
    const nx = b.x + e + G.sign + e, N = number(a, 0, 0, lead ? 72 : Math.min(66, (b.h - 12) / CAP), G.num, c), tx = nx + G.num + (big ? 18 : 6), st = big && a.strength != null ? SW + 12 : 0, tm = b.x + b.w - (big ? 14 : 5) - tx;
    const n1 = Math.min(big ? 27 : 21, b.h * .46), l2 = Math.min(big ? 24 : 20, Math.max(19, b.h * .4)), g = Math.min(14, (b.h - CAP * (n1 + l2)) / 3), y = cy - (CAP * (n1 + l2) + g) / 2 + CAP * n1, nm = { t: kindName(a), wt: 600, col: c.ink };
    return `<g data-alert>${L}${sign(a, sx, ry, D, c)}${number(a, nx, cy + CAP * N.size / 2, N.size, G.num, c).o}${line([[nm, { t: side(a), wt: 500, col: c.sub }], [{ ...nm, t: SHORT[a.kind] ?? nm.t }, { t: side(a), wt: 500, col: c.sub }], [nm]], tx, y, n1, tm - st).o}${facts(a, tx, y + CAP * l2 + g, l2, tm, c)}${st ? stair(a, right, y, c) : ''}</g>`;
  }

  // ---------- geometry of the four compositions ----------
  const GEO = {
    '412x915': { y0: 72, y1: 796, band: 112, dA: 2.28, dB: 1.40, lab: 51, rail: 66, px: 104, pw: 298, sp: 60, spx: 53, hero: 266, k: 'P', sign: 82, key: 76, ky: 808 },
    '360x640': { y0: 62, y1: 551, band: 78, dA: 2.27, dB: .72, lab: 42, rail: 56, px: 90, pw: 264, sp: 46, spx: 43, hero: 190, k: 'P', sign: 68, key: 60, ky: 560 },
    '915x412': { y0: 32, y1: 397, band: 80, dA: 2.27, dB: 1.08, lab: 223, rail: 238, px: 280, pw: 621, sp: 47, spx: 226, hero: 190, k: 'L', sign: 62, num: 200 },
    '640x360': { y0: 30, y1: 350, band: 71, dA: 2.27, dB: .82, lab: 174, rail: 188, px: 216, pw: 418, sp: 43, spx: 174, hero: 170, k: 'L', sign: 50, num: 172 },
  };
  const ruler = G => {
    const ppd = (G.y1 - G.y0 - G.band) / (G.dA + G.dB), you = G.y0 + G.dA * ppd + G.band / 2, half = G.band / 2;
    const Y = (ft, s) => { const v = ft <= 100 ? half * ft / 100 : half + ppd * Math.log10(ft / 100); return Math.min(Math.max(you - s * v, G.y0), G.y1); };
    return { ppd, you, half, Y };
  };
  const TICK = [[100, '100 ft'], [300, '300'], [1000, '1,000'], [2640, '½ mi'], [5280, '1 mi'], [15840, '3 mi']];
  const MINOR = [200, 400, 500, 600, 700, 800, 900, 1320, 3960, 10560];

  function drawRuler(G, r, P, s, busy) {
    let o = ''; const off = s.parked, broken = !!s.deaf, col = off ? P.g2 : P.g3;
    for (const d of [1, -1]) {
      const end = d > 0 ? G.y0 : G.y1, a = r.you - d * r.half;
      o += `<path d="M${G.rail} ${r2(a)}V${end}" stroke="${col}" stroke-width="3" ${broken ? 'stroke-dasharray="3 9"' : ''}/>`;
      const inside = f => d > 0 ? r.Y(f, d) > G.y0 + .5 : r.Y(f, d) < G.y1 - .5;
      if (!broken) for (const f of MINOR) if (inside(f) && r.ppd > 100) o += `<path d="M${G.rail - 6} ${r2(r.Y(f, d))}h6" stroke="${col}" stroke-width="2"/>`;
      for (const [f, t] of TICK) if (inside(f)) {
        const y = r.Y(f, d); o += `<path d="M${G.rail - 13} ${r2(y)}h13" stroke="${off ? P.g2 : P.g4}" stroke-width="3"/>`;
        if (!off) o += (f > 100 || G.band > 70 ? T(G.lab, y + 19 * CAP / 2, f === 100 && G.lab < 50 || G.pw === 418 && f === 100 ? '100' : t, 19, 500, P.g4, 'end', f === 1000 && (G.lab < 50 || G.pw === 418)) : '');
        if (!busy[d]) o += `<path d="M${G.rail + 6} ${r2(y)}H${G.px + G.pw}" stroke="${P.g2}" stroke-width="2" ${broken ? 'stroke-dasharray="3 9"' : ''}/>`;
      }
    }
    return o;
  }

  // ---------- slots ----------
  function place(s, G, r, top) { // -> [{a, b:{x,y,w,h}}]
    const z = { ahead: [], around: [], behind: [] }; for (const a of s.alerts) z[spot(a)].push(a);
    // No distance: next to the driver, never at the far end of the ruler.
    const d = a => reach(a) ? 0 : a.ft ?? Math.sqrt(a.minFt * a.maxFt), out = [], gap = 6, n = s.alerts.length, min = G.k === 'L' ? 62 : 90;
    for (const k in z) z[k].sort((a, b) => d(a) - d(b));
    const put = (a, y, h) => out.push({ a, b: { x: G.px, y: y + gap / 2, w: G.pw, h: h - gap } });
    let up = r.you - r.half, dn = r.you + r.half;
    if (z.around.length) { const alone = n === z.around.length, h = alone && n === 1 ? G.hero : z.around.length === 1 ? G.band : Math.max(G.band / z.around.length, G.k === 'L' ? 56 : 86), H = h * z.around.length; z.around.forEach((a, i) => put(a, r.you - H / 2 + i * h, h)); up = Math.min(up, r.you - H / 2); dn = Math.max(dn, r.you + H / 2); }
    else { if ((up - top) / z.ahead.length < min) up = r.you - 3; if ((G.y1 - dn) / z.behind.length < min) dn = r.you + 3; } // a crowded zone may use the driver's own row while nothing is beside him
    const zone = (list, from, to, dir, slots) => { // from = the driver's end. Fixed slots; each alert takes the free slot nearest to its true place, the order never breaks.
      const H = Math.abs(to - from), m = Math.max(slots, list.length), h = H / m, mid = i => from - dir * (i + .5) * h; let last = -1;
      list.forEach((a, i) => { const y = reach(a) ? from : r.Y(d(a), dir); let k = last + 1; for (let j = k; j <= m - (list.length - i); j++) if (Math.abs(mid(j) - y) < Math.abs(mid(k) - y)) k = j; last = k; put(a, mid(k) - h / 2, h); });
    };
    const A = z.ahead, H = up - top, B = z.behind, K = G.y1 - dn;
    if (A.length === 1) { const h = G.k === 'L' ? H : Math.min(G.hero, H), far = !reach(A[0]) && r.Y(d(A[0]), 1) < top + H / 2; put(A[0], far ? top : up - h, h); } // far half or near half
    else zone(A, up, top, 1, 3);
    if (B.length === 1) { const h = G.k === 'L' ? Math.min(K, 72) : K < 180 ? K : K / 2; put(B[0], !reach(B[0]) && r.Y(d(B[0]), -1) > dn + K / 2 ? G.y1 - h : dn, h); }
    else zone(B, dn, G.y1, -1, 2);
    return out;
  }
  // ---------- pins and the lit part of the ruler ----------
  // Exact: a needle on the ruler. Estimate: a filled bar on the ruler, as long as the doubt, with a needle at the best guess.
  // Not known on which side, or how far: a hollow bar with a question mark, in a lane of its own beside the plates.
  function pins(list, lead, G, r, P, digits) {
    let bars = '', maybe = '', q = ''; const pin = [], tips = [], used = [], QX = G.px - 13, cross = [], ends = { 1: 1e9, '-1': 1e9 };
    const lane = (y0, y1, l = 0) => { while (used.some(u => u.l === l && u.y0 < y1 + 4 && u.y1 > y0 - 4)) l++; used.push({ l, y0, y1 }); return G.rail + l * 11; };
    const halo = (d, w, col) => `<path d="${d}" fill="none" stroke="${P.bg}" stroke-width="${w + 5}"/><path d="${d}" fill="none" stroke="${col}" stroke-width="${w}"/>`;
    const rank = a => a === lead ? 0 : 1, sorted = [...list].sort((p, q) => rank(p.a) - rank(q.a)), hollow = []; // the leader's span lies on the ruler itself
    for (const { a, b } of sorted) {
      const z = spot(a), L = a === lead, quiet = a.muted || a.passed, col = quiet ? P.g3 : L ? P.w : P.g4, w = L ? 5 : 3.5, bx = b.x + 1;
      if (a.rel === 'beside') { // level with the driver: the pin points at him
        const y = Math.min(Math.max(r.you, b.y + 14), b.y + b.h - 14), x = digits + 4, s = 8; pin.push([3, halo(`M${x + s} ${r2(y)}H${bx}`, w, col) + `<path d="M${r2(x)} ${r2(y)}l${s * 1.4} ${-s}v${2 * s}Z" fill="${quiet ? P.bg : col}" stroke="${quiet ? col : P.bg}" stroke-width="${quiet ? 2.4 : 0}"/>`]); continue;
      }
      if (z === 'around' || reach(a)) { hollow.push({ a, b, L, col, w, dirs: z === 'around' ? [1, -1] : z === 'ahead' ? [1] : [-1] }); continue; }
      const d = z === 'ahead' ? 1 : -1, yt = r.Y(a.ft ?? Math.sqrt(a.minFt * a.maxFt), d); let x = G.rail;
      if (a.minFt) {
        const e = [r.Y(a.minFt, d), r.Y(a.maxFt, d)], y0 = Math.min(...e), y1 = Math.max(...e); x = lane(y0, y1);
        bars += R(x - 7, y0 - 2, 14, y1 - y0 + 4, 3, P.bg) + R(x - 5, y0, 10, y1 - y0, 2, col) + (a.coarse ? '' : `<path d="M${x - 5} ${r2(yt)}h10" stroke="${P.bg}" stroke-width="3"/>`);
      }
      const s = L ? 9 : 7; let x0 = x + (a.minFt ? 7 : 3); while (tips.some(t => Math.abs(t.y - yt) < t.s + s && t.x1 > x0 - 1 && t.x0 < x0 + s * 1.5)) x0 += 1; tips.push({ y: yt, s, x0, x1: x0 + s * 1.5 });
      const past = (a.ft ?? 0) > 100 * 10 ** (d > 0 ? G.dA : G.dB), tip = past ? `M${x0} ${r2(yt + d * 14)}h${2 * s}l${-s} ${-d * 14}Z` : `M${x0} ${r2(yt)}l${s * 1.5} ${-s}v${2 * s}Z`, ys = past ? yt + d * 11 : yt, yb = Math.min(Math.max(yt, b.y + 16), b.y + b.h - 16), xs = past ? x0 + s : x0 + s * 1.5 - 1;
      const ln = `M${xs} ${r2(ys)}L${bx} ${r2(yb)}`, k = `fill="${quiet ? P.bg : col}" stroke-linejoin="round"`; cross.push([ys, yb]);
      pin.push([L ? 2 : 1, `<path d="${ln}" fill="none" stroke="${P.bg}" stroke-width="${w + 5}"/><path d="${tip}" ${k} stroke="${P.bg}" stroke-width="4"/><path d="${ln}" fill="none" stroke="${col}" stroke-width="${w}"/><path d="${tip}" ${k} stroke="${quiet ? col : 'none'}" stroke-width="2.4"/>`]);
    }
    // All alerts of unknown side share one lane: from the least to the most any of them can be.
    const round = hollow.filter(h => h.dirs.length === 2), one = hollow.filter(h => h.dirs.length === 1), H = round.length && one.length ? 6 : 9;
    const bar = (x, d, lo, hi, col, w) => { // hi = Infinity: open at the far end
      const y0 = r.Y(lo, d), y1 = r.Y(hi, d), open = hi >= 100 * 10 ** (d > 0 ? G.dA : G.dB) * .99, a = Math.min(y0, y1), h = Math.abs(y1 - y0);
      if (h < 28) { maybe += `<path d="M${x - 9} ${r2(y1 + d * 13)}h18l-9 ${-d * 13}Z" fill="${col}" stroke="${P.bg}" stroke-width="3" paint-order="stroke"/>`; if (!cross.some(([p, t]) => y1 + d * 25 > Math.min(p, t) - 14 && y1 + d * 25 < Math.max(p, t) + 14)) q += R(x - 6, y1 + d * 25 - 11, 12, 22, 0, P.bg) + T(x, y1 + d * 25 + CAP * 11.5, '?', 23, 700, col, 'middle'); return; }
      maybe += R(x - H - 2.5, a - 2, 2 * H + 5, h + 4, 6, P.bg) + (open ? `<path d="M${x - H} ${r2(y1)}V${r2(y0 - d * 5)}q0 ${d * 5} 5 ${d * 5}h${2 * H - 10}q5 0 5 ${-d * 5}V${r2(y1)}" fill="none" stroke="${col}" stroke-width="${w}"/>` : R(x - H, a, 2 * H, h, 5, 'none', `stroke="${col}" stroke-width="${w}"`));
      let best = null; const m = hi === Infinity ? (y0 + y1) / 2 : Math.min(Math.max(r.Y(Math.sqrt(lo * hi), d), a + 16), a + h - 16); for (let k = 0; k < h / 2; k++) { for (const y of [m - k, m + k]) if (y > a + 14 && y < a + h - 14 && !cross.some(([p, q]) => y > Math.min(p, q) - 14 && y < Math.max(p, q) + 14)) { best = y; break; } if (best != null) break; }
      if (best != null) q += R(x - H + w / 2, best - 11, 2 * H - w, 22, 0, P.bg) + T(x, best + CAP * (H > 6 ? 11.5 : 10), '?', H > 6 ? 23 : 20, 700, col, 'middle');
    };
    if (round.length) {
      const L = round.find(h => h.L), col = L ? P.w : P.g4, w = L ? 3 : 2.6, none = round.some(h => reach(h.a)), lo = none ? 100 : Math.min(...round.map(h => h.a.minFt ?? h.a.ft)), hi = none ? Infinity : Math.max(...round.map(h => h.a.maxFt ?? h.a.ft)), ys = [r.Y(lo, 1), r.Y(lo, -1)];
      for (const h of round) { const y = h.b.y + h.b.h / 2; ys.push(y); if (y > ys[0] - 8 && y < ys[1] + 8) maybe += halo(`M${QX} ${r2(y)}H${h.b.x + 1}`, h.L ? 5 : 3.5, h.col); else maybe += halo(`M${QX + H} ${r2(y)}H${h.b.x + 1}`, h.L ? 5 : 3.5, h.col); }
      maybe += `<path d="M${QX} ${r2(ys[0])}V${r2(ys[1])}" stroke="${col}" stroke-width="${w}"/>`; for (const d of [1, -1]) bar(QX, d, lo, hi, col, w);
    }
    for (const h of one.sort((p, q) => p.L - q.L)) { const x = round.length ? G.rail + 13 : QX, y = h.b.y + h.b.h / 2; bar(x, h.dirs[0], 100, Infinity, h.col, h.L ? 3 : 2.6); maybe += (round.length ? halo(`M${x + H + 1} ${r2(y)}H${h.b.x + 1}`, h.w, h.col) : `<path d="M${x + H} ${r2(y)}H${h.b.x + 1}" stroke="${h.col}" stroke-width="12"/>`); }
    return { bars: bars + maybe, pin: pin.sort((p, q) => p[0] - q[0]).map(p => p[1]).join('') + q };
  }

  // ---------- controls ----------
  const live = s => s.alerts.some(a => !a.muted && !a.passed);
  function keys(s, G, P, W, H) {
    const on = live(s), sz = i => i, k = (name, x, y, w, h, r, body, fill = P.g2) => `<g data-touch="${name}" role="button" aria-label="${name}">${R(x, y, w, h, r, fill)}${body}</g>`;
    const round = (name, ic, x, y, d, q, inv) => k(name, x, y, d, d, q, icon(ic, x + d / 2 - d * .23, y + d / 2 - d * .23, d * .46, inv ? P.on : P.w), inv ? P.w : P.g2);
    const mute = (x, y, w, h) => { const is = w < 130 ? 28 : Math.min(36, h * .48), two = w < 160, ts = two ? (h < 66 ? 20 : 22) : 25, L = two ? ['Mute', 'this'] : ['Mute this'], tm = Math.max(...L.map(t => tw(t, ts, 600))), x0 = x + (w - is - 9 - tm) / 2, c = on ? P.w : P.g3;
      return k('Mute this', x, y, w, h, h / 2, icon('muteone', on ? x0 : x + (w - is) / 2, y + (h - is) / 2, is, c) + (on ? L.map((t, i) => T(x0 + is + 9, y + h / 2 + CAP * ts / 2 + (two ? (i - .5) * ts * 1.08 : 0), t, ts, 600, c)).join('') : ''), on ? P.g2 : P.g1); };
    const all = (x, y, d) => round(s.soundOff ? 'Sound is off' : 'Mute all', s.soundOff ? 'soundoff' : 'sound', x, y, d, d / 2, s.soundOff);
    if (G.k === 'P') {
      const h = G.key, y = G.ky, m = 12, lab = s.extraKey, stop = lab ? 64 : h, menu = lab ? 60 : Math.max(56, h - 14), g = 8, gg = lab ? 10 : W > 400 ? 20 : 12, a = lab ? 64 : h, sv = lab ? 64 : 0, w = W - 2 * m - stop - menu - a - sv - g * (lab ? 3 : 2) - gg; let x = m, o = mute(x, y, w, h); x += w + g;
      o += all(x, y + (h - a) / 2, a); x += a + g; if (lab) { o += round('Save signals', 'save', x, y + (h - 64) / 2, 64, 32); x += 64 + g; }
      o += round('Map, Logs, Setup', 'menu', x, y + (h - menu) / 2, menu, menu / 2); x += menu + gg; return o + round('Stop', 'stop', x, y + (h - stop) / 2, stop, 18);
    }
    const w = G.pw > 500 ? 152 : 118, x = G.pw > 500 ? 18 : 12, c = G.pw > 500 ? 72 : 56, lh = G.pw > 500 ? 80 : 60, y = G.pw > 500 ? 102 : 98;
    return mute(x, y, w, lh) + all(x, y + lh + 10, c) + round('Map, Logs, Setup', 'menu', x + w - c, y + lh + 10, c, c / 2) + round('Stop', 'stop', x, H - 12 - c, c, 18) + (s.extraKey ? round('Save signals', 'save', x + w - c, H - 12 - c, c, c / 2) : '');
  }
  // ---------- state of the app: one seat ----------
  function status(s, G, P) {
    const n = s.alerts.filter(a => !a.muted).length, mv = s.alerts.length - n, mu = s.hidden?.muted ?? 0, st = s.soundOff ? 'Sound off' : 'Listening', cnt = [n ? n + (n > 1 ? ' alerts' : ' alert') : '', mv ? mv + ' muted' : '', mu ? `+${mu} muted` : ''].filter(Boolean).join('   ');
    const mark = (x, y, z) => s.soundOff ? icon('soundoff', x, y - z * .84, z, P.w) : `<circle cx="${x + 6}" cy="${r2(y - z * CAP / 2)}" r="5.5" fill="${P.w}"/>`;
    const lab = s.edition === 'lab' ? R(143, G.y0 - 32, 48, 25, 6, P.w) + T(167, G.y0 - 12.5, 'LAB', 19, 700, P.on, 'middle') + T(200, G.y0 - 11, s.r8 === 'connected' ? 'R8 linked' : 'R8 not linked', 21, 500, P.w) : '';
    if (G.k === 'P') { const y = G.y0 - 11, z = G.pw > 270 ? 26 : 23; return lab + (s.deaf ? '' : mark(13, y, z) + T(13 + (s.soundOff ? z + 6 : 20), y, st, z, 600, P.w) + T(G.px + G.pw - 2, y, cnt, z - 2, 500, P.w, 'end')); }
    const big = G.pw > 500, x = big ? 20 : 13, z = big ? 27 : 21, y = big ? 58 : 47;
    if (s.edition === 'lab') return mark(x, y, 24) + T(x + (s.soundOff ? 30 : 18), y, st, big ? 24 : 21, 600, P.w) + (big ? R(142, y - 20, 42, 24, 6, P.w) + T(163, y - 1.3, 'LAB', 19, 700, P.on, 'middle') : R(86, y + 7, 42, 24, 6, P.w) + T(107, y + 25.7, 'LAB', 19, 700, P.on, 'middle')) + line([[{ t: cnt, wt: 500, col: P.w }, ...(big ? [{ t: s.r8 === 'connected' ? 'R8 linked' : 'R8 not linked', wt: 500, col: P.w }] : [])]], x, y + z + 2, 21, big ? 158 : 70).o;
    return mark(x, y, z) + T(x + (s.soundOff ? z + 6 : 20), y, st, z, 600, P.w) + (big ? [cnt] : cnt.split('   ')).map((l, i) => T(x, y + z + 2 + i * 21, l, fit(l, big ? 22 : 20, 500, big ? 152 : 118), 500, P.w)).join('');
  }
  function deafPlate(s, G, P) { // broken edge, crossed sign, at the head of the column
    const x = G.px, y = 42, w = G.pw, h = 78; return `<g data-alert>${R(x + 1.5, y + 1.5, w - 3, h - 3, 14, P.bg, `stroke="${P.w}" stroke-width="3" stroke-dasharray="12 8"`)}${icon('bluetoothoff', x + 14, y + 17, 44, P.w)}${T(x + 70, y + 34, s.deaf.title, 27, 600, P.w)}${T(x + 70, y + 61, s.deaf.text, fit(s.deaf.text, 21, 500, w - 80), 500, P.g4)}</g>`;
  }
  const mph = (s, G) => { const max = G.px - 19 - (G.k === 'P' ? 7 : G.lab - 56), z = fit(String(s.mph), G.sp, 700, max, 30), w = tw(String(s.mph), z, 700); return { z, x: Math.min(G.spx, G.px - 19 - w / 2), right: Math.min(G.spx, G.px - 19 - w / 2) + w / 2 }; };
  function speed(s, G, r, P) { const m = mph(s, G), gm = G.sp > 55 ? 8 : 5, y = r.you + (CAP * (G.sp - 19) - gm) / 2 - 1.5; return T(m.x, y - CAP * (G.sp - m.z) / 2, s.mph, m.z, 700, P.w, 'middle') + T(G.spx, y + gm + CAP * 19, 'mph', 19, 500, P.g4, 'middle'); }

  // ---------- parked ----------
  function parked(s, G, r, P, W, H) {
    const x = G.px, w = G.pw, y = r.you - 62; let o = T(x, 190, 'Harkway', 24, 600, P.g4) + T(x, 236, 'Not listening', 42, 700, P.w) + T(x, 270, s.text, 19, 500, P.g4);
    o += `<g data-touch="Start">${R(x, y, w, 124, 62, P.w)}${icon('start', x + 62, y + 40, 44, P.on)}${T(x + 122, y + 62 + CAP * 21, 'Start', 42, 700, P.on)}</g>`;
    const kw = (W - 24 - 16) / 3, ky = G.ky; ['Map', 'Logs', 'Setup'].forEach((t, i) => o += `<g data-touch="${t}">${R(12 + i * (kw + 8), ky, kw, 76, 38, P.g2)}${T(12 + i * (kw + 8) + kw / 2, ky + 38 + CAP * 12, t, 24, 600, P.w, 'middle')}</g>`);
    return o;
  }

  function draw(s) {
    const F = document.querySelector(`[data-frame="${s.id}"]`), [W, H] = s.size.split('x').map(Number), G = GEO[s.size], r = ruler(G), P = s.night ? NIGHT : DAY; F.style.background = P.bg;
    let o; if (s.parked) o = drawRuler(G, r, P, s, { 1: 1, '-1': 1 }) + parked(s, G, r, P, W, H);
    else {
      const lead = s.alerts.find(a => a.id === s.leader) ?? s.alerts.find(a => !a.muted && !a.passed), list = place(s, G, r, s.deaf ? 126 : G.y0), any = k => list.some(e => spot(e.a) === k), ar = any('around') && s.alerts.length === 1;
      const pn = pins(list, lead, G, r, P, mph(s, G).right);
      o = drawRuler(G, r, P, s, { 1: any('ahead') || ar, '-1': any('behind') || ar }) + pn.bars + pn.pin + list.map(e => (G.k === 'P' ? rowP : rowL)(e.a, e.b, e.a === lead, P, G)).join('') + speed(s, G, r, P) + status(s, G, P) + (s.deaf ? deafPlate(s, G, P) : '') + keys(s, G, P, W, H);
      if (s.road && !any('around')) o += T(G.px, r.you + CAP * 15, s.road, 30, 500, P.w);
    }
    F.querySelector('svg.pin')?.remove(); F.insertAdjacentHTML('afterbegin', `<svg class="pin" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}">${o}</svg>`);
  }
  window.PIN = { draw, all: () => SCENES.forEach(draw) }; PIN.all(); document.fonts.load("700 60px 'Roboto Flex'").then(() => document.fonts.ready).then(PIN.all);
})();
