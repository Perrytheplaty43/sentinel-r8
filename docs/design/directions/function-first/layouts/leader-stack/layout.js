/* Leader and Stack: the drawing engine. One scene in, one SVG out. Every part is one function; no frame is drawn by hand.
 *   LS.draw(section, scene, {prev, light, fresh, held})
 * RULES THE CODE KEEPS
 *   Scale   one logarithmic distance scale for every alert, fixed for ever: you (30 ft) .. 6 mi. Half-to-double is always the same length.
 *   Seats   the leader has the stage, up to four companions have numbered seats. When the leader changes, exactly two alerts trade
 *           places; the other three do not move by a pixel. New alerts take the first free seat, an ended one leaves its seat empty.
 *   Sizes   the stage never changes between two and five alerts; only the stack has densities (1, 2 or 3-4 companions).
 *   Plate   one lit plate on the screen: it is under the leader and carries the leader's own lane, also where that lane stands in the other column.
 *   Row     every companion stands in its own L (the line of You + its lane), with which way, how it moves, how far and what in the same places.
 * check.html measures all this in the browser: text against every shape, marks against the facts, one lane per alert.
 */
window.LS = (() => {
  // ---------- text ----------
  const FONT = `'Roboto Flex',Roboto,Arial,sans-serif`, CAP = .711;
  const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
  const css = (o) => `font:${o.wt ?? 600} ${o.size}px ${FONT};font-stretch:${o.st ?? 92}%;letter-spacing:${o.ls ?? 0}em`;
  let probe, cache = {};
  const W = (s, o) => {
    if (s === '' || s == null) return 0;
    const k = s + '|' + css(o); if (cache[k]) return cache[k];
    if (!probe) { document.body.insertAdjacentHTML('beforeend', '<svg width="0" height="0" style="position:absolute;left:-9999px"><text></text></svg>'); probe = document.body.lastElementChild.firstElementChild; }
    probe.style.cssText = css(o) + ';white-space:pre'; probe.textContent = s; return cache[k] = probe.getComputedTextLength();
  };
  const T = (x, y, s, o = {}) => s ? `<text x="${r1(x)}" y="${r1(y)}" text-anchor="${o.a ?? 'start'}"${o.live ? ' data-alert' : ''} style="${css(o)};fill:var(--${o.c ?? 'w'});white-space:pre">${esc(s)}</text>` : '';
  const r1 = n => Math.round(n * 10) / 10;
  /** Shrinks width first (to 74%), then size, until the text fits. */
  const fit = (s, o, max) => { const q = { ...o }; while (W(s, q) > max && (q.st ?? 92) > 74) q.st = (q.st ?? 92) - 3; while (W(s, q) > max && q.size > 19) q.size -= .5; return q; };
  const rect = (x, y, w, h, r, c, extra = '') => `<rect x="${r1(x)}" y="${r1(y)}" width="${r1(w)}" height="${r1(h)}" rx="${r}" style="fill:var(--${c})" ${extra}/>`;
  const icon = (k, x, y, s, c = 'w', mode = 'solid') => `<svg x="${r1(x)}" y="${r1(y)}" width="${s}" height="${s}" viewBox="0 0 48 48" style="color:var(--${c})">${HK.glyph(k, s < 40 ? mode + '24' : mode)}</svg>`;

  // ---------- facts to words ----------
  const thou = s => s.replace(/\d{4,}/g, n => (+n).toLocaleString('en-US'));
  const num = a => { // the distance as three parts: mark, figure, unit
    if (a.noDistance || !a.say) return a.kind === 'r8' ? { pre: '', main: a.name, unit: /^(X|K|Ka|Ku)$/.test(a.name) ? 'band' : '' } : null;
    const m = thou(a.say).match(/^(~?)([\d.,–]+)\s*(\S*)$/); return m ? { pre: m[1], main: m[2], unit: m[3] } : { pre: '', main: a.say, unit: '' };
  };
  const quiet = a => a.muted || a.passed || a.silentS, blind = a => a.noDistance || (!a.exact && a.minFt == null);
  /** Direction in words. A known bearing names its side from 20 degrees off the axis, in front and behind alike. tight = the short form for a small row. */
  const where = (a, tight) => {
    if (a.rel === 'unknown') return tight ? 'No direction' : 'Direction unknown';
    if (a.rel === 'beside' && a.sideKnown === false) return tight ? 'Left or right' : 'Beside, left or right';
    if (a.bearing != null && a.bearingUnc <= 15) { const m = Math.abs(a.bearing), side = a.bearing > 0 ? ' right' : ' left'; return m < 20 ? 'Ahead' : m <= 70 ? 'Ahead' + side : m < 110 ? 'Beside' + side : m <= 160 ? 'Behind' + side : 'Behind'; }
    return a.rel[0].toUpperCase() + a.rel.slice(1);
  };
  const trendOf = a => a.passed ? 'away' : a.trend;
  const trendWord = a => a.passed ? 'Passed' : a.silentS ? 'Silent' : { closer: 'Closer', steady: 'Steady', away: 'Away' }[a.trend] ?? '';
  const secs = s => s >= 120 ? Math.round(s / 60) + ' min' : s + ' s';
  const called = a => a.kind === 'r8' ? 'R8 detector' : (a.confidence === 'medium' ? 'Likely ' + a.name[0].toLowerCase() + a.name.slice(1) : a.confidence === 'low' ? 'Possible ' + a.name : a.name);
  const source = a => a.silentS ? `heard ${a.silentS} s ago` : a.ghz ? a.ghz + ' GHz' : a.memory ? 'from memory' : a.ageMin != null ? a.ageMin + ' min ago' : a.altFt ? (a.circling ? 'circling ' : '') + thou(String(a.altFt)) + ' ft up' : '';

  // ---------- the scale ----------
  const LO = 30, HI = 31680, MAJOR = [[100, '100 ft'], [300, '300'], [1000, '1,000'], [3168, '0.6'], [10560, '2 mi'], [31680, '6']], MINOR = [50, 200, 500, 1760, 5280, 18480];
  const X = (ax, ft) => ax.x0 + (ax.x1 - ax.x0) * Math.min(1, Math.max(0, Math.log(ft / LO) / Math.log(HI / LO)));

  /** One lane of the common scale with the mark of one alert. o.h = height, o.ends = write the two ends of the doubt beside it. */
  const lane = (ax, y, a, o) => a ? `<g data-lane="${a.id}|${ax.x0}|${ax.x1}">${laneOf(ax, y, a, o)}</g>` : laneOf(ax, y, a, o);
  const laneOf = (ax, y, a, o) => {
    const h = o.h, m = y + h / 2, t = o.t ?? 3; let s = '';
    const line = o.broken ? `stroke-dasharray="10 8"` : '';
    if (!(a && blind(a))) s += `<path d="M${ax.x0} ${r1(m)}H${ax.x1}" ${line} style="stroke:var(--${o.dim ? 'g4' : 'g3'});stroke-width:${t};fill:none"/>`;
    for (const [ft] of MAJOR) { const x = Math.min(X(ax, ft), ax.x1 - t / 2); s += `<path d="M${r1(x)} ${r1(y)}v${h}" style="stroke:var(--${o.dim ? 'g4' : 'g3'});stroke-width:${t}"/>`; }
    if (o.minor) for (const ft of MINOR) s += `<path d="M${r1(X(ax, ft))} ${r1(m - h * .24)}v${r1(h * .48)}" style="stroke:var(--g3);stroke-width:2.5"/>`;
    if (!a) return s;
    if (blind(a)) return s + `<rect x="${ax.x0}" y="${r1(m - h * .33)}" width="${ax.x1 - ax.x0}" height="${r1(h * .66)}" style="fill:url(#hatch-${o.uid})"/>` + (o.says && a.noDistance ? (f => { const w = W('No distance', f), x = (ax.x0 + ax.x1) / 2; return rect(x - w / 2 - 8, y - 3, w + 16, h + 6, 0, 'k') + T(x, m + f.size * CAP / 2, 'No distance', { ...f, a: 'middle' }); })({ size: o.says, wt: 600, st: 86, live: 1 }) : '');
    if (o.near) s += `<path d="M${ax.x0} ${r1(m)}H${r1(X(ax, a.exact ? a.ft : a.minFt))}" style="stroke:var(--g1);stroke-width:${t + 1.5}"/>`;
    const q = quiet(a), out = `style="fill:var(--k);stroke:var(--g1);stroke-width:2.5"`;
    if (a.exact) { const w = Math.max(9, h * .42), x = X(ax, a.ft); s += q ? `<rect x="${r1(x - w / 2)}" y="${r1(y - 1)}" width="${r1(w)}" height="${h + 2}" rx="2" ${out} data-m="ft"/>` : `<rect x="${r1(x - w / 2 - 2)}" y="${r1(y - 3)}" width="${r1(w + 4)}" height="${h + 6}" style="fill:var(--k)"/>` + rect(x - w / 2, y - 1, w, h + 2, 2, 'w', 'data-m="ft"'); }
    else { // the whole span to scale, two hard ends; the estimate is the dense part. A coarse band has no estimate
      const l = X(ax, a.minFt), r = X(ax, a.maxFt), bh = h * .72, by = m - bh / 2, e = X(ax, a.ft ?? 0), c = 3;
      s += q ? `<rect x="${r1(l)}" y="${r1(by)}" width="${r1(r - l)}" height="${r1(bh)}" rx="2" ${out}/>` : rect(l, by, r - l, bh, 0, 'g2') + rect(l, by, c, bh, 0, 'w', 'data-m="min"') + rect(r - c, by, c, bh, 0, 'w', 'data-m="max"');
      if (!a.coarse) s += rect(e - Math.max(3.5, h * .16), y - 1, Math.max(7, h * .32), h + 2, 1.5, q ? 'g1' : 'w', 'data-m="ft"');
    }
    if (o.ends) {
      const f = { size: o.ends, wt: 600, st: 84, live: 1, c: 'w' }, b = m + o.ends * CAP / 2, bg = (x, w) => rect(x - 4, y - 2, w + 8, h + 4, 0, 'k');
      if (a.exact) { const x = X(ax, a.ft) + Math.max(9, h * .42) / 2 + 10, long = `exact to ${a.errFt} ft`, s1 = o.endsLong && x + W(long, f) <= ax.x1 ? long : 'exact', w = W(s1, f); const left = x + w > ax.x1; const px = left ? X(ax, a.ft) - Math.max(9, h * .42) / 2 - 10 - w : x; s += bg(left ? px : px - 6, w + 6) + T(px, b, s1, f); }
      else { const l = X(ax, a.minFt), r = X(ax, a.maxFt), s1 = thou(String(a.minFt)), s2 = thou(String(a.maxFt)) + ' ft', w1 = W(s1, f), w2 = W(s2, f); const bl = l - 12 - w1 - ax.x0 < 16 ? ax.x0 + (o.minor ? -2 : 1.5) : l - 12 - w1; s += rect(bl, y - 2, l - 4 - bl, h + 4, 0, 'k') + T(l - 8 - w1, b, s1, f) + bg(r + 4, w2 + 4) + T(r + 8, b, s2, f); }
    }
    return s;
  };
  const scaleWords = (ax, y, size = 19) => T(ax.x0, y, 'You', { size, wt: 700, st: 84, a: 'middle', c: 'w' }) + MAJOR.map(([ft, w], i) => { const x = X(ax, ft), last = i === MAJOR.length - 1; return T(last ? ax.x1 : x, y, w, { size, wt: 500, st: ax.x1 - ax.x0 < 300 ? 76 : 84, a: last ? 'end' : 'middle', c: 'g1' }); }).join('');

  // ---------- the sign: kind in the middle, direction on the ring ----------
  const pt = (cx, cy, r, d) => { const t = (d - 90) * Math.PI / 180; return `${r1(cx + r * Math.cos(t))} ${r1(cy + r * Math.sin(t))}`; };
  const band = (cx, cy, a, b, r, R) => `M${pt(cx, cy, R, a)}A${r1(R)} ${r1(R)} 0 ${b - a > 180 ? 1 : 0} 1 ${pt(cx, cy, R, b)}L${pt(cx, cy, r, b)}A${r1(r)} ${r1(r)} 0 ${b - a > 180 ? 1 : 0} 0 ${pt(cx, cy, r, a)}Z`;
  /** Half the box is 1.3 R. Lit = where the alert may be. A beak = the app knows it within 15 degrees; it is broader in the small signs. */
  const sign = (cx, cy, R, a, o = {}) => {
    const ri = R * .8, q = a && quiet(a); let s = `<circle cx="${r1(cx)}" cy="${r1(cy)}" r="${r1(R * .85)}" style="fill:none;stroke:var(--${o.rest ?? 'g3'});stroke-width:${r1(R * .1)}"/>`;
    if (o.ticks) for (let d = 0; d < 360; d += 30) { const big = d % 90 === 0; s += `<path d="M${pt(cx, cy, R * (big ? 1.0 : .97), d)}L${pt(cx, cy, R * (big ? 1.12 : 1.05), d)}" style="stroke:var(--g3);stroke-width:${big ? 4 : 2.5}"/>`; }
    if (!a) return s;
    const lit = q ? `style="fill:var(--k);stroke:var(--g1);stroke-width:2.5;stroke-linejoin:round"` : `style="fill:var(--w)"`, gap = `style="fill:none;stroke:var(--k);stroke-width:5;stroke-linejoin:round"`;
    const put = d => (q ? '' : `<path d="${d}" ${gap}/>`) + `<path data-ink="pointer" d="${d}" ${lit}/>`, sec = (c, w) => put(band(cx, cy, c - w / 2, c + w / 2, ri, R * 1.1));
    if (a.bearing != null && a.bearingUnc <= 15) {
      const b = a.bearing, k = o.ticks ? 29 : 33, tip = o.tip ?? (o.ticks ? 1.42 : 1.46); s += put(`M${pt(cx, cy, R * .84, b - k)}L${pt(cx, cy, R * tip, b)}L${pt(cx, cy, R * .84, b + k)}Q${pt(cx, cy, R * .78, b)} ${pt(cx, cy, R * .84, b - k)}Z`);
    } else if (a.bearing != null) s += sec(a.bearing, 2 * a.bearingUnc);
    else if (a.rel === 'unknown') for (let i = 0; i < 12; i++) s += `<path d="${band(cx, cy, i * 30 + 6, i * 30 + 24, ri, R * 1.1)}" style="fill:var(--g1)"/>`;
    else if (a.rel === 'beside') s += sec(-90, 60) + sec(90, 60);
    else { const [c, w] = { ahead: [0, 110], 'ahead left': [-45, 75], 'ahead right': [45, 75], behind: [180, 110] }[a.rel]; s += sec(c, a.bearingUnc ? 2 * a.bearingUnc : w); }
    const g = Math.round(ri * 1.34 / 2) * 2, sure = a.confidence === 'high' && !q; // the picture fills the ring
    return s + icon(a.memory ? 'memory' : a.kind, cx - g / 2, cy - g / 2, g, q ? 'g1' : 'w', sure ? 'solid' : 'outline');
  };

  // ---------- small parts ----------
  /** Two wedges that meet = the gap closes; that part = it opens; two level bars = it stays. No single arrow: arrows mean direction here. */
  const trend = (x, cy, h, a) => `<g data-ink="trend">${trendOfA(x, cy, h, a)}</g>`;
  const trendOfA = (x, cy, h, a) => {
    const t = trendOf(a), w = h * 1.75, k = w * .4, c = quiet(a) ? 'g1' : 'w', y0 = cy - h / 2, y1 = cy + h / 2, R = x + w, p = d => `<path d="${d}" style="fill:var(--${c})"/>`;
    if (a.silentS) return [0, .39, .78].map(k => rect(x + w * k, cy - h * .14, w * .22, h * .28, 1, c)).join('');
    if (t === 'closer') return p(`M${r1(x)} ${r1(y0)}L${r1(x + k)} ${r1(cy)}L${r1(x)} ${r1(y1)}ZM${r1(R)} ${r1(y0)}L${r1(R - k)} ${r1(cy)}L${r1(R)} ${r1(y1)}Z`) + (a.fastClosing ? p(`M${r1(x - k)} ${r1(y0)}L${r1(x)} ${r1(cy)}L${r1(x - k)} ${r1(y1)}Z`) : '');
    if (t === 'away') return p(`M${r1(x)} ${r1(cy)}L${r1(x + k)} ${r1(y0)}V${r1(y1)}ZM${r1(R)} ${r1(cy)}L${r1(R - k)} ${r1(y0)}V${r1(y1)}Z`);
    return rect(x, cy - h * .36, w, h * .25, 1, c) + rect(x, cy + h * .11, w, h * .25, 1, c);
  };
  /** Eight bars: how loud the radio is. Never a distance. */
  const bars = (x, y, h, n, w = 5, g = 3) => `<g data-ink="bars">${barsOf(x, y, h, n, w, g)}</g>`;
  const barsOf = (x, y, h, n, w, g) => Array.from({ length: 8 }, (_, i) => { const bh = h * (.3 + .7 * i / 7); return rect(x + i * (w + g), y - bh, w, bh, 1, i < n ? 'w' : 'g3'); }).join('');
  const barsW = (w = 5, g = 3) => 8 * w + 7 * g;
  /** The distance figure: mark, figure, unit on one baseline, shrunk to fit. Returns [svg, size used, right edge]. */
  const figure = (x, y, size, a, max, o = {}) => {
    const n = num(a), c = quiet(a) ? 'g1' : 'w', wt = quiet(a) ? 500 : 700; let st = o.st ?? 84, sz = size;
    const parts = () => { const M = { size: sz, wt, st, ls: -.01 }, P = { size: sz * .84, wt, st, ls: 0 }, U = { size: Math.max(19, sz * (o.unit ?? .36)), wt: 600, st: 88 }; return [M, P, U, W(n.pre, P), W(n.main, M), n.unit ? W(n.unit, U) + sz * .07 : 0]; };
    let p = parts(); while (p[3] + p[4] + p[5] > max && st > (o.minSt ?? 68)) { st -= 2; p = parts(); } while (p[3] + p[4] + p[5] > max) { sz -= 1; p = parts(); }
    const [M, P, U, wp, wm, wu] = p, side = sz * ({ 4: .008, 1: .03 }[(n.pre || n.main)[0]] ?? .035); // optical: the figure's own side bearing
    return [T(x - side, y, n.pre, { ...P, c, live: 1 }) + T(x - side + wp, y, n.main, { ...M, c, live: 1 }) + T(x - side + wp + wm + sz * .07, y, n.unit, { ...U, c: quiet(a) ? 'g1' : 'w', live: 1 }), sz, x - side + wp + wm + wu];
  };
  const key = (x, y, w, h, r, c, name, inner) => `<g role="button" aria-label="${name}">${rect(x, y, w, h, r, c, `data-touch="${name}"`)}${inner}</g>`;

  // ---------- one companion ----------
  /** Every row stands in its own L: the line of "You" at the left, its lane as the floor. Between two rows the L is open, so a lane belongs to one row only.
   *  m: y, h, sx, R (sign), tx, xr, ax, fig, name, laneH, and either big (three text lines) or trendX (small: which way and how it moves stand beside the
   *  figure: one over the other, or in two columns when there is a dirX), frame (false: no L where the sign stands on the lane) */
  const row = (a, m, uid, o = {}) => {
    const c = quiet(a) ? 'g1' : 'w', n = num(a); let s = '';
    const capN = m.fig * CAP, y1 = m.y + capN, y2 = y1 + m.g1 + m.name * CAP, nameEnd = m.big ? y2 + m.g2 + m.sub * CAP : y2, laneY = nameEnd + m.g3, end = laneY + m.laneH;
    if (o.light) s += rect(m.sx - m.R * 1.46 - 3, m.y - 11, m.ax.x1 - m.sx + m.R * 1.46 + 12, end - m.y + 21, 20, 'p') + rect(m.sx - m.R * 1.46 - 3, m.y + 8, 5, end - m.y - 16, 2.5, 'w');
    if (o.was) s += `<rect x="${r1(m.sx - m.R * 1.46 - 1)}" y="${m.y + 4}" width="5" height="${r1(end - m.y - 8)}" rx="2.5" style="fill:none;stroke:var(--g1);stroke-width:2"/>`;
    if (m.frame !== false) s += MAJOR.map(([ft]) => `<path d="M${r1(Math.min(X(m.ax, ft), m.ax.x1 - 1))} ${r1(m.y - 4)}V${r1(end)}" style="stroke:var(--g5);stroke-width:2"/>`).join('') + `<path d="M${m.ax.x0} ${r1(m.y - 4)}V${r1(end)}" style="stroke:var(--g2);stroke-width:3"/>`;
    s += sign(m.sx, m.y + (m.big ? nameEnd - m.y : end - m.y) / 2, m.R, a, { tip: m.tip });
    const max = (m.big ? m.xr : (m.dirX ?? m.trendX) - (m.dirX ? 7 : 10)) - m.tx - (a.muted ? 90 : 0);
    if (n) s += figure(m.tx, y1, m.fig, a, max, { unit: m.big ? .36 : .5 })[0];
    else s += T(m.tx, y1, 'No distance', { ...fit('No distance', { size: m.fig * .7, wt: 700, live: 1 }, max), c });
    // name and where it comes from
    const extra = a.muted ? `muted ${a.muted}` : source(a);
    const nm = { size: m.name, wt: 600, st: 90, c, live: 1 }, ex = { size: m.big ? m.sub : m.name, wt: 400, st: 86, c: 'g1', live: 1 }, shorter = t => t.startsWith('from ') ? t.slice(5) : t.startsWith('heard ') ? t.slice(6) : t.startsWith('circling ') ? t.slice(9) : ''; let tail = extra;
    let nameS = called(a); const gap = m.name * .42; let nf = nm, xf = ex;
    const room = (m.split ? m.trendX - 10 : m.xr) - m.tx - (a.kind === 'r8' && !m.split ? barsW() + 10 : 0), wide = () => W(nameS, nf) + gap + W(tail, xf) > room;
    while (tail && wide() && nf.st > 74) { nf = { ...nf, st: nf.st - 2 }; xf = { ...xf, st: xf.st - 2 }; } while (tail && wide() && xf.size > 19) { nf = { ...nf, size: nf.size - .5 }; xf = { ...xf, size: xf.size - .5 }; } while (tail && wide()) tail = shorter(tail); if (!tail) { nf = fit(nameS, nm, room); if (W(nameS, nf) > room && a.confidence !== 'high') { nameS = a.name + '?'; nf = fit(nameS, nm, room); } } // no room for "Likely": the doubt stays as a question mark
    s += T(m.tx, y2, nameS, nf) + T(m.tx + W(nameS, nf) + gap, y2, tail, xf);
    // trend and time
    const tw = a.etaS != null && !a.passed ? secs(a.etaS) : trendWord(a), th = m.big ? m.sub * .72 : m.trendH;
    if (m.big) { const y3 = nameEnd, F = { size: m.sub, wt: 600, st: 92 }, w = W(where(a), F) + W(tw, F) + m.sub * 1.9 + th * 1.75 + 8 > (m.xr - m.tx) * 1.12 ? where(a, 1) : where(a), t2 = a.etaS != null ? 'in ' + tw : tw; let wf = { size: m.sub, wt: 600, st: 92, c, live: 1 }; while (W(w, wf) + W(t2, wf) + m.sub * .8 + th * 1.75 + 8 > m.xr - m.tx && wf.size > 19) wf = wf.st > 78 ? { ...wf, st: wf.st - 2 } : { ...wf, size: wf.size - .5 }; const wx = m.tx + W(w, wf) + m.sub * .8; s += T(m.tx, y3, w, wf) + trend(wx, y3 - m.sub * CAP / 2, th, a) + T(wx + th * 1.75 + 8, y3, t2, wf); }
    else { // which way, then how it moves: the same two answers in the same order as on the stage
      const wf = { size: m.trendT, wt: 600, st: 88, c, live: 1 }, d = where(a, 1), cap = m.trendT * CAP, t2 = a.etaS != null && !a.passed ? 'in ' + tw : tw;
      const [dx, dw, yd, yt] = m.dirX != null ? [m.dirX, m.trendX - 10 - m.dirX, y1 - (capN - cap) / 2, y1 - (capN - cap) / 2] : [m.trendX, m.xr - m.trendX, m.split ? y1 - (capN - cap) / 2 : m.y + cap - 4, m.split ? y2 : y1 + 1];
      s += T(dx, yd, d, fit(d, wf, dw)) + trend(m.trendX, yt - cap / 2, th, a) + T(m.trendX + th * 1.75 + 7, yt, t2, fit(t2, wf, m.xr - m.trendX - th * 1.75 - 7));
    }
    if (a.kind === 'r8' && a.strength && !m.split) s += bars(m.xr - barsW(), y2, m.name * CAP + 3, a.strength);
    if (a.muted) s += key(m.xr - 80, m.y - 8, 80, 60, 30, 'g4', 'Undo mute', T(m.xr - 40, m.y + 29, 'Undo', { size: 21, wt: 600, a: 'middle' }));
    return s + lane(m.ax, laneY, a, { h: m.laneH, uid, says: 19, broken: o.broken, near: o.near === a.id });
  };

  // ---------- the stage ----------
  /** The leader stands on a plate; nobody else does. Everything that belongs to it, its lane too, is on the plate. Inside it the greys are one step lighter. */
  const plate = (d, inner, off) => off ? inner : `<path d="${d}" style="fill:var(--p)"/><g class="plate">${inner}</g>`;
  const box = (x, y, X1, Y1, r) => `M${x + r} ${y}H${X1 - r}Q${X1} ${y} ${X1} ${y + r}V${Y1 - r}Q${X1} ${Y1} ${X1 - r} ${Y1}H${x + r}Q${x} ${Y1} ${x} ${Y1 - r}V${y + r}Q${x} ${y} ${x + r} ${y}Z`;
  /** The same with an arm to the right: x..xm is the body down to Y1, xm..X1 the arm down to ya. */
  const armBox = (x, y, xm, Y1, X1, ya, r) => `M${x + r} ${y}H${X1 - r}Q${X1} ${y} ${X1} ${y + r}V${ya - r}Q${X1} ${ya} ${X1 - r} ${ya}H${xm + 10}Q${xm} ${ya} ${xm} ${ya + 10}V${Y1 - r}Q${xm} ${Y1} ${xm - r} ${Y1}H${x + r}Q${x} ${Y1} ${x} ${Y1 - r}V${y + r}Q${x} ${y} ${x + r} ${y}Z`;
  /** m: x, xr, y (top of the name capitals), name, R, fig, tx, line, ax, laneY, laneH, words */
  const stage = (a, m, uid, o = {}) => {
    let s = '', y = m.y + m.name * CAP; const c = quiet(a) ? 'g1' : 'w', n = num(a);
    if (o.fresh) s += rect(m.x - 12, m.y, 6, m.laneY ? m.laneY + m.laneH - m.y : m.R * 2.66 + 40, 3, 'w');
    const src = a.kind === 'r8' ? '' : source(a), right = a.strength ? barsW() : src ? W(src, { size: 20, wt: 400, st: 86 }) : 0;
    const nf = fit(called(a), { size: m.name, wt: 700, st: 94, live: 1, c }, m.xr - m.x - (right ? right + 14 : 0)); s += T(m.x, y, called(a), nf);
    if (a.ghz) s += T(m.x + W(called(a), nf) + 12, y, a.ghz + ' GHz', { size: 21, wt: 500, st: 88, live: 1 });
    if (a.strength) s += bars(m.xr - right, y, m.name * CAP, a.strength); else s += T(m.xr, y, src, { size: 20, wt: 400, st: 86, a: 'end', c: 'g1', live: 1 });
    const top = y + m.gap, cy = top + m.R * 1.33, box = m.R * 2.66, cx = m.sx ?? m.x + m.R * 1.33 - (m.pull ?? 0);
    s += sign(cx, cy, m.R, a, { ticks: 1, tip: 1.34 });
    // figure, direction in words, trend: three lines, centred on the sign
    const band = n && n.main.length > 5, tx = band ? m.tx - 14 : m.tx, w = m.xr - tx, capF = m.fig * CAP * (band ? .74 : 1), capL = m.line * CAP, tot = capF + (m.lg + capL) * 2, y0 = cy - tot / 2, y1 = y0 + capF;
    if (n) s += figure(tx, y1, m.fig, a, w, { st: 80, minSt: band ? 54 : 68, unit: band ? .3 : .36 })[0]; else s += T(tx, y1 - capF * .54, 'No', { size: m.fig * .5, wt: 700, live: 1 }) + T(tx, y1, 'distance', { ...fit('distance', { size: m.fig * .5, wt: 700, live: 1 }, w) });
    let yy = y1; const L = { size: m.line, wt: 600, st: 92, live: 1, c };
    yy += m.lg + capL; s += T(tx, yy, where(a), fit(where(a), L, w));
    yy += m.lg + capL; const th = m.line * .74, tw = trendWord(a); s += trend(tx, yy - capL / 2, th, a) + T(tx + th * 1.75 + 9, yy, a.etaS != null && !a.passed ? 'in ' + secs(a.etaS) : tw, L);
    if (m.ax) s += lane(m.ax, m.laneY, a, { h: m.laneH, uid, ends: 21, says: 21, broken: o.broken, near: o.near === a.id }) + scaleWords(m.ax, m.laneY + m.laneH + 9 + 19 * CAP);
    return s;
  };

  /** One alert alone: the whole instrument for it. a = null: the same instrument at rest. */
  const solo = (a, m, uid, o = {}) => {
    let s = '', y = m.y + m.name * CAP;
    const title = a ? called(a) : o.title, c = a && quiet(a) ? 'g1' : 'w', src = a && a.kind !== 'r8' ? source(a) : '', right = a?.strength ? barsW(6, 3.5) : src ? W(src, { size: 22, wt: 400, st: 88 }) : 0;
    s += T(m.x, y, title, fit(title, { size: m.name, wt: 700, st: 94, live: !!a, c }, m.xr - m.x - (right ? right + 14 : 0)));
    if (a?.strength) s += bars(m.xr - right, y, m.name * CAP, a.strength, 6, 3.5); else s += T(m.xr, y, src, { size: 22, wt: 400, st: 88, a: 'end', c: 'g1', live: 1 });
    if (!a && o.sub) s += T(m.x, y + 14 + m.line * CAP * .84, o.sub, { size: m.line * .84, wt: 400, c: 'g1' });
    if (a) {
      const yf = y + m.gf + m.fig * CAP, n = num(a), w = (m.fxr ?? m.xr) - m.x;
      s += n ? figure(m.x, yf, m.fig, a, w, { st: 86, unit: .3 })[0] : T(m.x - 3, y + m.gf + m.fig * CAP / 2 + 20, 'No distance', fit('No distance', { size: 76, wt: 700, st: 92, live: 1 }, w));
    }
    s += sign(m.sx, m.sy, m.R, a, { ticks: 1, rest: 'g3' });
    if (a) {
      const L = { size: m.line, wt: 600, st: 92, live: 1, c }, capL = m.line * CAP, w = m.xr - m.wx, eta = a.etaS != null && !a.passed;
      let words = where(a); const lines = W(words, L) > w ? (words.includes(', ') ? words.split(/(?<=,) /) : words.split(/ (?=\S+$)/)) : [words]; // two lines at most
      const tot = lines.length * capL + (lines.length - 1) * 13 + m.lg + capL + (eta ? m.lg + m.eta * CAP : 0); let yy = m.sy - tot / 2;
      for (const [i, l] of lines.entries()) { yy += capL + (i ? 13 : 0); s += T(m.wx, yy, l, fit(l, L, w)); }
      yy += m.lg + capL; const th = m.line * .74; s += trend(m.wx, yy - capL / 2, th, a) + T(m.wx + th * 1.75 + 10, yy, trendWord(a), fit(trendWord(a), L, w - th * 1.75 - 10));
      if (eta) { yy += m.lg + m.eta * CAP; const f = { size: m.line, wt: 500, st: 92, live: 1, c: 'g1' }, wi = W('in ', f); s += T(m.wx, yy, 'in', f) + T(m.wx + wi + 4, yy, secs(a.etaS), fit(secs(a.etaS), { size: m.eta, wt: 700, st: 86, live: 1, c }, w - wi - 4)); }
      if (a.rangeHidden) s += T(m.x, y + m.gf + m.fig * CAP / 2 + 62, 'Distance comes back at 10 mph', { size: 22, wt: 400, c: 'g1', live: 1 });
    }
    return s + lane(m.ax, m.laneY, a, { h: m.laneH, uid, ends: a ? m.ends : 0, endsLong: 1, near: !!a, minor: !a?.noDistance, t: 3.5, broken: o.broken }) + scaleWords(m.ax, m.laneY + m.laneH + 10 + m.scale * CAP + 2, m.scale);
  };

  // ---------- header: speed, and what the app hears ----------
  const speed = (x, y, size, sc, stacked) => { const n = String(sc.mph), f = { size, wt: 600, st: 84 }; return T(x - 2, y, n, f) + (stacked ? T(x, y + stacked, 'mph', { size: 20, wt: 500, c: 'g1' }) : T(x + W(n, f) + 5, y, 'mph', { size: 21, wt: 500, st: 88, c: 'g1' })); };
  const tally = sc => { const f = s => sc.alerts.filter(a => (a.rel + ' ').startsWith(s)).length, b = f('beside'), u = f('unknown'), p = [[f('ahead'), 'ahead'], ...(b && u ? [[f('behind'), 'behind'], [b + u, 'unsure']] : [[b, 'beside'], [f('behind'), 'behind'], [u, 'unknown']])].filter(p => p[0]); return p.map(p => p.join(' ')).join(', '); };
  const hidden = sc => { const h = sc.hidden ?? {}, p = [h.muted && `${h.muted} muted`, h.offRoute && `${h.offRoute} on other roads`].filter(Boolean); return p.length ? ', +' + p.join(', +') : ''; };
  const count = sc => sc.alerts.length + (sc.alerts.length === 1 ? ' alert' : ' alerts') + hidden(sc);
  /** Two lines, always in the same seat. It says "cannot hear" as a white plate: no other text on the screen has one. */
  const state = (x, y, w, sc, end) => {
    if (sc.deaf) {
      const tx = x + 48, max = w - 58, t = (y0, str, o) => T(tx, y0, str, { ...fit(str, o, max), c: 'k' }); let f = { size: 19, wt: 500, st: 80 }; while (W(sc.deaf.text, f) > max) f.st -= 1;
      return rect(x, y - 6, w, 60, 14, 'w') + `<g data-bg="#ffffff">` + icon('bluetoothoff', x + 10, y + 9, 30, 'k') + t(y + 18, sc.deaf.title, { size: 24, wt: 700 }) + T(tx, y + 43, sc.deaf.text, { ...f, c: 'k' }) + '</g>';
    }
    const n = sc.alerts.length, sound = sc.soundOff ? 'Sound off' : 'Sound on', l1 = n > 1 ? count(sc) : n ? 'Listening' : sound, l2 = n > 1 ? tally(sc) : n ? sound : '';
    const X0 = end ? x + w : x, a = end ? 'end' : 'start', f2 = { size: 22, wt: 400, st: 90, c: 'g1' };
    if (!end && W(l2, { ...f2, size: 21, st: 80 }) > w) { const k = l2.lastIndexOf(', '), p = [l2.slice(0, k + 1), l2.slice(k + 2)]; return T(X0, y + 13, l1, fit(l1, { size: 23, wt: 600, st: 92 }, w)) + p.map((t, i) => T(X0, y + 38 + i * 24, t, fit(t, { ...f2, size: 21 }, w))).join(''); }
    return T(X0, y + 18, l1, { ...fit(l1, { size: 24, wt: 600, st: 92 }, w), a }) + T(X0, y + 45, l2, { ...fit(l2, { size: 22, wt: 400, st: 90 }, w), a, c: 'g1' });
  };

  // ---------- keys ----------
  const stopKey = (x, y, w, h) => key(x, y, w, h, 20, 'g4', 'Stop listening', T(x + w / 2, y + h / 2 + 21 * CAP / 2, 'Stop', { size: 21, wt: 600, a: 'middle' }));
  const muteKey = (x, y, w, h, lead) => { // the lead key: filled while something is live; shows whom it mutes
    const g = 34, t = { size: 21, wt: 600, st: 90 }, on = lead && !quiet(lead), tw = W('Mute this', t), tot = on ? g + 8 + tw : tw, l = x + (w - tot) / 2;
    return key(x, y, w, h, h / 2, on ? 'lead' : 'g5', 'Mute this alert', on ? icon(lead.memory ? 'memory' : lead.kind, l, y + (h - g) / 2, g) + T(l + g + 8, y + h / 2 + 21 * CAP / 2, 'Mute this', t) : T(l, y + h / 2 + 21 * CAP / 2, 'Mute this', { ...t, c: 'g1', wt: 500 }));
  };
  const soundKey = (x, y, w, h, off, r = h / 2) => key(x, y, w, h, r, off ? 'w' : 'g4', off ? 'Sound is off, turn on' : 'Mute all', icon(off ? 'soundoff' : 'sound', x + (w - 36) / 2, y + (h - 36) / 2, 36, off ? 'k' : 'w'));
  const menuKey = (x, y, w, h, r = h / 2) => key(x, y, w, h, r, 'g4', 'Map, Logs, Setup', icon('menu', x + (w - 34) / 2, y + (h - 34) / 2, 34));

  // ---------- seats ----------
  const leadOf = sc => sc.leader ?? (sc.alerts.find(a => !quiet(a)) ?? sc.alerts[0])?.id;
  /** prev = the seats of the last picture, [stage, seat 1 .. 4]. Pure function; the app keeps its result. */
  const seats = (prev, sc) => {
    const ids = sc.alerts.map(a => a.id), lead = leadOf(sc); if (!prev) return [lead, ...ids.filter(i => i !== lead)].slice(0, 5);
    const s = prev.map(i => ids.includes(i) ? i : null), put = i => { const k = s.indexOf(null, 1); k > 0 ? s[k] = i : s.push(i); };
    const k = s.indexOf(lead); if (k !== 0) { const old = s[0]; s[0] = lead; if (k > 0) s[k] = old; else if (old) put(old); }
    for (const i of ids) if (!s.includes(i)) put(i);
    return s.slice(0, 5);
  };

  // ---------- compositions ----------
  const vline = (ax, y0, y1) => `<path d="M${ax.x0} ${r1(y0)}V${r1(y1)}" style="stroke:var(--g2);stroke-width:3"/>`;
  const near = sc => sc.alerts.filter(a => !quiet(a) && !blind(a)).map(a => [a.ft ?? Math.sqrt(a.minFt * a.maxFt), a.id]).sort((p, q) => p[0] - q[0])[0]?.[1];
  const labTag = (xr, y) => `<rect x="${xr - 48}" y="${y - 19}" width="48" height="24" rx="7" style="fill:none;stroke:var(--g1);stroke-width:2.5"/>` + T(xr - 24, y - 0.5, 'LAB', { size: 19, wt: 700, st: 84, a: 'middle' });
  const M = {
    '412x915'(sc, S, by, o, uid) {
      const x = 16, xr = 396, lab = sc.edition === 'lab', L = by(S[0]), n = S.length - 1, nr = near(sc); let s = '';
      s += speed(x, 90, 62, sc) + (lab ? key(320, 40, 76, 60, 20, 'g4', 'Save signals', T(358, 66, 'Save', { size: 20, wt: 600, a: 'middle' }) + T(358, 87, 'signals', { size: 20, wt: 600, st: 84, a: 'middle' })) : '');
      const sx = Math.max(138, x + W(String(sc.mph), { size: 62, wt: 600, st: 84 }) + 60), xe = lab ? 308 : xr; s += state(sx, 46, xe - sx, sc, true); if (lab) s += labTag(xe - W(count(sc), { size: 24, wt: 600, st: 92 }) - 10, 63);
      if (n < 1) s += solo(L, { x, xr, y: 120, name: 40, gf: 28, fig: 172, sx: 132, sy: 440, R: 86, wx: 262, line: 30, lg: 22, eta: 60, ax: { x0: 33, x1: 395 }, laneY: 632, laneH: 56, ends: 27, scale: 22 }, uid, { title: sc.deaf ? 'Not hearing everything' : 'Listening', broken: sc.deaf });
      else {
        const ax = { x0: 112, x1: 395 }, tx = 124, laneY = 309, y0 = 380, tight = n > 2, pitch = tight ? 104 : 206;
        s += plate(box(5, 105, 407, 364, 22), stage(L, { x, xr, y: 116, name: 32, gap: 9, R: 56, pull: 3, tx: 176, fig: 104, line: 27, lg: 13, ax, laneY, laneH: 24 }, uid, { fresh: o.fresh?.includes(L.id), broken: sc.deaf, near: nr }) + vline(ax, laneY - 5, laneY + 29), o.light);
        const small = { sx: 58, R: 34, tx, xr, ax, fig: 48, name: 21, g1: 12, g3: 7, laneH: 14, trendX: 296, trendH: 14, trendT: 20 }, mid = { big: 1, sx: 58, R: 36, tip: 1.42, tx, xr, ax, fig: 82, name: 27, sub: 25, g1: 16, g2: 15, g3: 15, laneH: 22 }, one = { ...mid, fig: 88, name: 29, sub: 27, g1: 19, g2: 18, g3: 20, laneH: 25 };
        for (let i = 1; i <= n; i++) { const a = by(S[i]), y = y0 + (i - 1) * pitch; if (a) s += row(a, { y, h: pitch, ...(tight ? small : n === 1 ? one : mid) }, uid, { light: o.light === a.id, was: o.was === a.id, near: nr, broken: sc.deaf }); }
      }
      return s + stopKey(16, 806, 76, 76) + muteKey(104, 806, 154, 76, L) + rect(270, 806, 126, 76, 38, 'g4') + soundKey(270, 806, 63, 76, sc.soundOff) + menuKey(333, 806, 63, 76);
    },
    '360x640'(sc, S, by, o, uid) {
      const x = 14, xr = 346, L = by(S[0]), n = S.length - 1, nr = near(sc), ax = { x0: 31, x1: 345 }; let s = speed(x, 76, 50, sc) + state(130, 35, xr - 130, sc, true);
      const tight = n > 2, laneY = 242, y0 = 301, pitch = tight ? 62 : 125;
      s += plate(box(4, 86, 356, 290, 18), stage(L, { x, xr, y: 95, name: 26, gap: 9, R: 41, pull: 2, tx: 138, fig: 82, line: 22, lg: 10, ax, laneY, laneH: 18 }, uid, { near: nr }) + vline(ax, laneY - 3, laneY + 21));
      for (let i = 1; i <= n; i++) { const a = by(S[i]), y = y0 + (i - 1) * pitch; if (a) s += row(a, tight ? { y, h: pitch, frame: false, sx: 40, R: 20, tx: 76, xr, ax, fig: 34, name: 19, g1: 6, g3: 4, laneH: 8, split: 1, trendX: 247, trendH: 13, trendT: 19 } : { y, h: pitch, frame: false, big: 1, sx: 56, R: 32, tip: 1.42, tx: 112, xr, ax, fig: 56, name: 22, sub: 21, g1: 10, g2: 9, g3: 8, laneH: 14 }, uid, { near: nr }); }
      return s + stopKey(14, 552, 64, 64) + muteKey(86, 552, 140, 64, L) + rect(234, 552, 112, 64, 32, 'g4') + soundKey(234, 552, 56, 64, sc.soundOff) + menuKey(290, 552, 56, 64);
    },
    '915x412'(sc, S, by, o, uid) {
      const L = by(S[0]), n = S.length - 1, nr = near(sc); let s = speed(16, 84, 60, sc, 24);
      if (n < 1) s += solo(L, { x: 116, xr: 899, fxr: 520, y: 42, name: 40, gf: 26, fig: 172, sx: 616, sy: 170, R: 90, wx: 754, line: 32, lg: 20, eta: 58, ax: { x0: 500, x1: 898 }, laneY: 322, laneH: 38, ends: 26, scale: 21 }, uid, { title: 'Listening', sub: sc.road }) + state(286, 326, 164, sc, false);
      else {
        const ax = { x0: 544, x1: 898 }, tx = 556, tight = n > 2, y0 = tight ? 103 : 112, pitch = tight ? 76 : 148;
        s += plate(armBox(104, 28, 452, 304, 908, 90, 20), wide(L, { x: 116, xr: 438, y: 41, name: 33, gf: 17, fig: 118, R: 49, sy: 237, line: 31, lg: 17 }, uid) + lane(ax, 40, L, { h: 22, uid, ends: 21, says: 21, near: nr === L.id }) + vline(ax, 36, 66) + scaleWords(ax, 83, 20), o.light);
        s += state(286, 326, 164, sc, false);
        const small = { sx: 496, R: 25, tip: 1.44, tx, xr: 899, ax, fig: 40, name: 20, g1: 7, g3: 5, laneH: 11, dirX: 701, trendX: 807, trendH: 12.5, trendT: 21 }, mid = { big: 1, sx: 496, R: 32, tip: 1.42, tx, xr: 899, ax, fig: 72, name: 26, sub: 24, g1: 13, g2: 12, g3: 11, laneH: 17 }, one = { ...mid, R: 34, fig: 90, name: 30, sub: 28, g1: 20, g2: 18, g3: 20, laneH: 24 };
        for (let i = 1; i <= n; i++) { const a = by(S[i]), y = y0 + (i - 1) * pitch; if (a) s += row(a, { y, h: pitch, ...(tight ? small : n === 1 ? one : mid) }, uid, { light: o.light === a.id, near: nr }); }
      }
      return s + stopKey(16, 140, 76, 76) + soundKey(16, 228, 76, 76, sc.soundOff) + menuKey(16, 316, 76, 76) + muteKey(116, 316, 156, 76, L);
    },
    '640x360'(sc, S, by, o, uid) {
      const L = by(S[0]), n = S.length - 1, nr = near(sc), ax = { x0: 354, x1: 627 }; let s = speed(12, 66, 46, sc, 22);
      s += plate(armBox(84, 27, 326, 234, 636, 82, 16), wide(L, { x: 94, xr: 314, y: 37, name: 25, gf: 13, fig: 84, R: 33, sy: 180, line: 23, lg: 12, thin: 1 }, uid) + lane(ax, 34, L, { h: 18, uid, ends: 19, says: 19, near: nr === L.id }) + vline(ax, 31, 55) + scaleWords(ax, 75, 19)) + T(94, 256, (sc.soundOff ? 'Sound off, ' : '') + count(sc), { ...fit((sc.soundOff ? 'Sound off, ' : '') + count(sc), { size: 21, wt: 600, st: 90 }, 224) });
      const y0 = n > 2 ? 94 : 98, pitch = n > 2 ? 65 : 130;
      for (let i = 1; i <= n; i++) { const a = by(S[i]), y = y0 + (i - 1) * pitch; if (a) s += row(a, n > 2 ? { y, h: pitch, frame: false, sx: 364, R: 18, tx: 393, xr: 631, ax, fig: 34, name: 19, g1: 6, g3: 4, laneH: 8, split: 1, trendX: 532, trendH: 12, trendT: 19 } : { y, h: pitch, frame: false, big: 1, sx: 376, R: 29, tip: 1.42, tx: 428, xr: 628, ax, fig: 56, name: 22, sub: 21, g1: 10, g2: 9, g3: 8, laneH: 13 }, uid, { near: nr }); }
      return s + stopKey(12, 100, 64, 76) + soundKey(12, 184, 64, 76, sc.soundOff, 32) + menuKey(12, 268, 64, 76, 32) + muteKey(92, 268, 224, 76, L);
    },
  };
  /** The stage on a low screen: the figure has the whole width, sign and words under it. Its lane is drawn on the arm of the plate. */
  const wide = (a, m, uid) => {
    const c = quiet(a) ? 'g1' : 'w', n = num(a), w = m.xr - m.x, bw = m.thin ? 4 : 5, bg = m.thin ? 2.5 : 3, src = a.kind === 'r8' ? '' : source(a), sf = { size: m.thin ? 19 : 20, wt: 400, st: 86, c: 'g1', live: 1 }, right = a.strength ? barsW(bw, bg) : src ? W(src, sf) : 0;
    let y = m.y + m.name * CAP; const nf = fit(called(a), { size: m.name, wt: 700, st: 94, live: 1, c }, w - (right ? right + 12 : 0) - (a.ghz ? 100 : 0)); let s = T(m.x, y, called(a), nf);
    if (a.ghz) s += T(m.x + W(called(a), nf) + 10, y, a.ghz + ' GHz', fit(a.ghz + ' GHz', { size: 21, wt: 500, st: 88, live: 1 }, w - W(called(a), nf) - 22 - right));
    s += a.strength ? bars(m.xr - right, y, m.name * CAP, a.strength, bw, bg) : T(m.xr, y, src, { ...sf, a: 'end' });
    y += m.gf + m.fig * CAP; s += n ? figure(m.x, y, m.fig, a, w, { st: 90, minSt: 60, unit: .34 })[0] : T(m.x, y - m.fig * CAP * .14, 'No distance', fit('No distance', { size: m.fig * .7, wt: 700, st: 92, live: 1 }, w));
    const cx = m.x + m.R * 1.22, tx = cx + m.R * 1.3 + 16, L = { size: m.line, wt: 600, st: 92, live: 1, c }, cap = m.line * CAP, th = m.line * .74, top = m.sy - (cap * 2 + m.lg) / 2, d = where(a), t = a.etaS != null && !a.passed ? 'in ' + secs(a.etaS) : trendWord(a);
    return s + sign(cx, m.sy, m.R, a, { ticks: 1, tip: 1.36 }) + T(tx, top + cap, d, fit(d, L, m.xr - tx)) + trend(tx, top + cap * 1.5 + m.lg, th, a) + T(tx + th * 1.75 + 10, top + cap * 2 + m.lg, t, fit(t, L, m.xr - tx - th * 1.75 - 10));
  };
  const parked = (sc, uid) => {
    let s = T(16, 142, 'Not listening', { size: 40, wt: 700 }) + T(16, 178, sc.text, { size: 21, wt: 400, c: 'g1' }) + T(16, 84, 'Harkway', { size: 24, wt: 600, c: 'g1' });
    s += sign(206, 380, 104, null, { ticks: 1, rest: 'g4' }) + lane({ x0: 33, x1: 395 }, 560, null, { h: 40, dim: 1, t: 3.5 }) + scaleWords({ x0: 33, x1: 395 }, 628, 21);
    s += key(16, 676, 380, 96, 48, 'w', 'Start listening', `<g data-bg="#ffffff">${icon('start', 138, 706, 36, 'k')}${T(184, 735, 'Start', { size: 32, wt: 700, c: 'k' })}</g>`);
    const words = ['Map', 'Logs', 'Setup']; s += rect(16, 806, 380, 76, 38, 'g4') + words.map((w, i) => key(16 + i * 126.6, 806, 126.6, 76, 38, 'g4', w, T(16 + i * 126.6 + 63.3, 851, w, { size: 22, wt: 600, a: 'middle' }))).join('');
    return s;
  };

  let uidN = 0;
  const draw = (sec, sc, o = {}) => {
    const [w, h] = sc.size.split('x').map(Number), uid = sec._uid ??= ++uidN, S = sc.alerts.length ? seats(o.prev, sc) : [], by = id => sc.alerts.find(a => a.id === id);
    sec.classList.toggle('night', !!sc.night); if (sc.parked) sec.dataset.parked = '';
    let box = sec.querySelector('.ls'); if (!box) { box = document.createElement('div'); box.className = 'ls'; sec.prepend(box); }
    const defs = `<defs><pattern id="hatch-${uid}" width="9" height="9" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><path d="M0 0V9" style="stroke:var(--g2);stroke-width:5"/></pattern></defs>`;
    box.innerHTML = `<svg width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" style="display:block">${defs}${sc.parked ? parked(sc, uid) : M[sc.size](sc, S, by, o, uid)}</svg>`;
    return S;
  };
  const ready = fn => { fn(); document.fonts.load(`600 20px ${FONT}`).then(() => { cache = {}; fn(); }); };
  return { draw, seats, ready, X };
})();
