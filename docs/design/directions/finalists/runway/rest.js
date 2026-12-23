/* RUNWAY: every page that is not the driving screen. Built only from the engine (runway.js) and the tokens (runway.css).
 *   PG.vista   the night outside: sky, hills, wet road, two rows of lamps to the horizon
 *   PG.row     the edge of the road: from the vanishing point down one margin. Logs: the left edge, one lamp per drive and per alert. Setup: the right edge, one lamp per group that is on
 *   PG.dock    the dash with four tabs; one lit lamp stands on its rim over the open tab; the Drive tab shows the live state
 */
window.PG = (() => {
  const { f1, f2, clamp, lerp, tw, circ, drop } = RW, W = 412, HT = 915;
  const svg = (w, h, s, a = 'class="full"') => `<svg ${a} xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}">${s}</svg>`;
  const glyph = (k, x, y, z, c = 'text', mode = 'solid') => `<g transform="translate(${f1(x)} ${f1(y)}) scale(${f2(z / 48)})" style="color:var(--rw-${c})">${RW.glyph(k, mode)}</g>`;

  /* small lamps of the thread */
  const calm = (id, x, y, r, o = 1) => `<g opacity="${o}">${circ(x, y, r * 3, `url(#${id}h)`)}${circ(x, y, r * 1.12, `url(#${id}n)`)}${circ(x, y, r * .8, 'var(--rw-lamp-core)')}</g>`;
  const out = (x, y, r) => `<circle cx="${f1(x)}" cy="${f1(y)}" r="${f1(r * .9)}" style="fill:var(--rw-ground);stroke:var(--rw-off);stroke-width:2.2"/>`;
  const warm = (id, x, y, r) => RW.lamps(id, [{ x, y, r }], { len: .01 });

  /* the night outside. hy = horizon, light 0..1 */
  const vista = (id, { w = W, h = 200, hy = 150, H = 18, light = 1, vx = w / 2, ry = hy * .95, road = 1 } = {}) => { const v = { w, hy }, c = RW.hills(v, H);
    return `<g opacity="${light}"><path d="${RW.half(vx, hy, w * .8, ry, 1)}" fill="url(#${id}g)"/><path d="${RW.half(vx, hy, w * .46, ry * .32, 1)}" fill="url(#${id}e)"/></g><path d="${c}V${hy + 1}H0z" style="fill:var(--rw-ground)"/>${road ? `<path d="${RW.half(vx, hy, w * .56, ry * .8, 0)}" fill="url(#${id}f)" opacity="${f2(light * road)}"/>` : ''}<path d="${c}" style="fill:none;stroke:url(#${id}l);stroke-width:1.5" opacity="${f2(lerp(.4, .85, light))}"/>`; };

  /* the edge of the road: from the vanishing point in a curve to the margin (left in Logs, right in Setup), then straight down. Small lamps stand at equal gaps between the large ones; toward the horizon they close up.
   * stops = [{ y, s }] s = calm (on) | out (off) | warm | sure | open. lit = [[y0, y1], ...] the stretches that burn: a drive, an open group. The curve always burns */
  const row = (id, { vx = W / 2, hy = 118, x = 30, y1 = 200, y2 = 780, stops = [], r = 5.2, dots = 14, bend = .93, lit = [], on = 1 } = {}) => { const o = [], P0 = [vx + Math.sign(x - vx) * 3, hy + 3], P1 = [lerp(vx, x, bend), hy + (y1 - hy) * .16], P2 = [x, hy + (y1 - hy) * .34], P3 = [x, y1], path = [];
    for (let i = 0; i <= 240; i++) { const t = i / 240, u = 1 - t; path.push([0, 1].map(j => u ** 3 * P0[j] + 3 * u * u * t * P1[j] + 3 * u * t * t * P2[j] + t ** 3 * P3[j])); }
    const small = (px, py, k) => { const q = lerp(.5, 2.3, k); o.push(py <= y1 || lit.some(([a, b]) => py > a && py < b) ? (on ? calm(id, px, py, q, f2(lerp(.6, .9, k))) : circ(px, py, q * .8, 'var(--rw-off)')) : circ(px, py, 1.7, 'var(--rw-off)')); };
    /* down the straight part: a whole number of equal gaps between two stops */
    const S = stops.map(s => s.y).sort((a, b) => a - b), first = S[0] ?? y1 + dots; for (let i = 0; i < S.length; i++) { const a = S[i], b = S[i + 1] ?? y2, last = S[i + 1] == null, n = last ? Math.floor((b - a) / dots) : Math.max(1, Math.round((b - a) / dots)), g = last ? dots : (b - a) / n; for (let j = 1; j < n + (last ? 1 : 0); j++) small(x, a + j * g, 1); }
    /* up from the first stop, over the bend, to the horizon */
    let y = first - dots; for (; y > y1; y -= dots) small(x, y, 1); let left = y1 - y, acc = 0; for (let i = 240, k = 1; i > 0; i--) { acc += Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]); if (acc >= left) { k = (i - 1) / 240; small(path[i - 1][0], path[i - 1][1], k); acc = 0; left = Math.max(2.1, dots * k ** .9); } }
    stops.forEach(s => { const R = s.r || r * 1.18; o.push(s.s === 'warm' ? warm(id, x, s.y, R) : s.s === 'out' ? out(x, s.y, R) : s.s === 'sure' ? circ(x, s.y, R * .92, 'var(--rw-open-line)') : s.s === 'open' ? `<circle cx="${f1(x)}" cy="${f1(s.y)}" r="${f1(R * .8)}" style="fill:var(--rw-ground);stroke:var(--rw-open-line);stroke-width:2.2"/>` : calm(id, x, s.y, R)); }); return o.join(''); };

  const dock = (open, { live = 'off', tone, sharp } = {}) => { const L = RW.lay({}), id = RW.uid(), K = RW.K, k = n => ({ ...K[n], here: n === open, ...(n === 'drive' ? { mark: live, tone, sharp } : {}) }); return svg(W, HT, RW.defs(id) + RW.dash(L, id, ['drive', 'map', 'logs', 'setup'].map(k))); };
  const sw = (on, label) => { const id = RW.uid(); return `<span class="sw${on ? ' on' : ''}"><span>${on ? 'On' : 'Off'}</span><svg width="62" height="34" viewBox="0 0 62 34">${RW.defs(id)}${on ? `<rect x="1" y="1" width="60" height="32" rx="16" style="fill:var(--rw-sky);stroke:var(--rw-lamp-soft);stroke-width:2"/>${circ(44, 17, 24, `url(#${id}h)`)}${circ(44, 17, 11.5, 'var(--rw-paint)')}` : `<rect x="1" y="1" width="60" height="32" rx="16" style="fill:var(--rw-ground);stroke:var(--rw-off);stroke-width:2"/><circle cx="17" cy="17" r="9" style="fill:none;stroke:var(--rw-key);stroke-width:3"/>`}</svg></span>`; };
  const at = (x, y, cls, t, a = '', st = '') => `<div class="${cls}" style="left:${x}px;top:${y}px;${st}" ${a}>${t}</div>`;
  const hit = (y, h, label, x = 0, w = W) => `<div class="hit" data-touch="${label}" role="button" aria-label="${label}" style="left:${x}px;top:${y}px;width:${w}px;height:${h}px"></div>`;
  return { W, HT, svg, glyph, calm, out, warm, vista, row, dock, sw, at, hit };
})();
