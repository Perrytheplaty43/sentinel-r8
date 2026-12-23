/* RUNWAY: the driving screen. RW.drive(state, { t }) -> two SVG strings: the picture (one image, one sentence for the screen reader) and the keys. One function for every state, format, font size and the wake moment.
 *
 * ONE SENTENCE   Your speed lies on the road, the distance stands on the horizon, and light shows where.
 *
 * GRAMMAR (one rule for screen, map, mini HUD, icon). Everything is a row of lamps. The lamps that point to the source are lit:
 *   lamps at rest                       nothing heard
 *   lamps run to a SIGN                 an exact spot (bearing within 15 degrees). The sign stands at its true bearing and distance, comes down the road and grows as you come closer
 *   a BAR across the road               ahead, about so far: the bar lies at its measured level
 *   the ROAD AHEAD lit to the horizon   ahead, no distance known: no end, because nobody measured one
 *   your two EDGES lit                  beside you.  One edge if the side is known
 *   a BAR behind you                    behind you.  left / right = the lamps on that side
 *   the closed RING                     direction unknown: every lamp around you
 *   both bars                           moving with you, front or rear unknown
 *   small cool lamps, open sign         live, but only possible, or not the first alert
 *   its OPEN sign in the middle behind  passed. The sky is calm again, no number. No room for it (sideways, or words on a small phone): the row behind you, cool
 *   its last lamps, cool                last heard: where it was. Nobody knows where it is now, so no sign
 *   the same form in dull amber         this alert is muted: a filled dull sign, flat lamps, no glow
 *   an OPEN board, bright rim           an exact spot at night. So one plate only: the muted one
 *   lamps out, lit pair by pair         starting: a pair lights when a source answers
 *   speed as an OUTLINE, with its age   GPS lost: the number is old
 *   lamps out, white CROSS              not heard: a closed runway
 *   the whole road in even MIST         general area only: every lamp alike, no blue, no light on the horizon
 * PICTURE OF THE KIND: one seat, left of the name, in every alert. Solid = sure, outline = possible or passed.
 * SEATS: speed, words, number and keys never move within a format. The headline takes what it needs, then the number gets smaller, then the road.
 */
(() => {
  const { f1, f2, clamp, lerp, tw, step, far01, glyph } = RW, ease = x => 1 - (1 - clamp(x)) ** 3;
  const mix = (a, b, k) => Object.fromEntries(Object.keys(a).map(q => [q, lerp(a[q], b[q], k)]));

  /* ---------- seats ----------
   * Two drawn heights per orientation; everything between is a straight mix. gl, gx, tr = picture of the kind, its left edge, right margin. base = speed above the dash. z0, z1 = sign at 50 ft and at 1 mile. far = level of 1 mile under the horizon */
  const PORTRAIT = { // 360 x 640 .. 412 x 915
    a: { gl: 66, gx: 14, tr: 12, top: 45, nameS: 34, whereS: 26, helpS: 23, preS: 24, numH: 92, hy: 208, base: 126, spH: 58, mphS: 21, r0: 11.5, r1: 12.5, R: 24, half: 148, wt: 84, wb: 146, c0: 44, c1: 50, z0: 104, z1: 46, z2: 44, far: 54, post: 22, unit: 28, secS: 25, deep: 0 },
    b: { gl: 74, gx: 18, tr: 14, top: 51, nameS: 42, whereS: 29, helpS: 26, preS: 27, numH: 122, hy: 302, base: 152, spH: 82, mphS: 24, r0: 15, r1: 17.5, R: 31, half: 174, wt: 108, wb: 176, c0: 66, c1: 76, z0: 134, z1: 57, z2: 54, far: 68, post: 38, unit: 36, secS: 25, deep: 0 } };
  const LANDSCAPE = { // 640 x 360 .. 915 x 412
    a: { gl: 60, gx: 48, tr: 18, top: 30, nameS: 33, whereS: 26, helpS: 25, preS: 28, numH: 72, hy: 137, base: 45, spH: 42, mphS: 21, r0: 8.5, r1: 9.5, R: 18, half: 256, wt: 100, wb: 152, c0: 26, c1: 34, z0: 88, z1: 50, z2: 48, far: 11, post: 16, unit: 26, secS: 24, deep: 0 },
    b: { gl: 68, gx: 48, tr: 20, top: 32, nameS: 38, whereS: 29, helpS: 26, preS: 32, numH: 95, hy: 171, base: 47, spH: 54, mphS: 25, r0: 10.5, r1: 11.5, R: 25, half: 366, wt: 140, wb: 224, c0: 34, c1: 42, z0: 112, z1: 56, z2: 54, far: 13, post: 24, unit: 34, secS: 25, deep: 0 } };
  /* Android 14 font scale curve at 200 %: large type grows little */
  const BIG = [[12, 24], [14, 26], [18, 30], [19, 32], [20, 34], [24, 36], [29, 39], [42, 49], [100, 100]];
  const sc = (s, fs) => { if (fs <= 1 || !s) return s; let i = BIG.findIndex(q => q[0] >= s); if (i < 1) i = 1; const [a, b] = [BIG[i - 1], BIG[i]], y = a[1] + (b[1] - a[1]) * (s - a[0]) / (b[0] - a[0]); return lerp(s, y, fs - 1); };
  const mid = 'text-anchor="middle"', AL = 'data-alert';
  const text = (x, y, s, w, t, c = 'text', a = '') => `<text x="${f1(x)}" y="${f1(y)}" font-size="${f1(s)}" font-weight="${w}" style="fill:var(--rw-${c})" ${a}>${t}</text>`;
  const pic = (k, x, y, z, c = 'text', m = 'solid', a = '') => `<g transform="translate(${f1(x)} ${f1(y)}) scale(${f2(z / 48)})" style="color:var(--rw-${c})" ${a}>${glyph(k, m)}</g>`;
  /* measured words: a little smaller first (never below k), then a second line, then as small as it must be. Nothing is ever cut */
  const wrap = (t, s, w, max) => { if (tw(t, s, w) <= max) return [t]; const p = t.split(' '); let best = null; for (let i = 1; i < p.length; i++) { const l = [p.slice(0, i).join(' '), p.slice(i).join(' ')], m = Math.max(...l.map(x => tw(x, s, w))) * (/^[^,]*,$/.test(l[0]) && !l[1].includes(' and ') ? .7 : 1); if (!best || m < best.m) best = { l, m }; } return best ? best.l : [t]; }; // a line ends at the comma if there is one
  const set = (t, s, w, max, k = .9) => { const n = tw(t, s, w); if (n <= max) return { s, l: [t] }; if (n * k <= max) return { s: s * max / n * .998, l: [t] }; const l = wrap(t, s, w, max), m = Math.max(...l.map(x => tw(x, s, w))); return { s: m > max ? s * max / m * .998 : s, l }; };

  /* ---------- the dash: keys ----------
   * The word: an unlit key says what a tap does, a lit key says what is on. The icon always shows what is: plain bell and plain speaker = sound, crossed = silent now. */
  const K = { stop: { icon: 'stop', label: 'Stop', say: 'Stop listening' }, all: { icon: 'sound', label: 'Mute all', say: 'Mute all alerts' }, alloff: { icon: 'soundoff', label: 'All muted', on: true, say: 'All sound is muted. Tap to hear it again' },
    one: { icon: 'bell', label: 'Mute this', say: 'Mute this alert for 5 minutes' }, oneoff: { icon: 'belloff', label: 'Muted', on: true, say: 'This alert is muted. Tap to hear it again' }, menu: { icon: 'menu', label: 'Menu', say: 'Map, Logs and Setup' },
    save: { tag: 'LAB', label: 'Save signals', say: 'Save the last 45 seconds of signals' },
    drive: { mark: 'off', label: 'Drive', here: true }, map: { icon: 'map', label: 'Map' }, logs: { icon: 'logs', label: 'Logs' }, setup: { icon: 'setup', label: 'Setup' } };
  const LONG = [['Stop', 'Drive'], ['All muted', 'Mute all', 'Map'], ['Mute this', 'Muted', 'Logs'], ['Menu', 'Setup']];
  /* seats of the keys: equal gaps between the longest words they can carry, so no two words come closer than 12 px. One row, else two rows; sideways icon beside the word, else above it, else words alone */
  const plan = (w, land, fs, k, lab) => { let ks = sc(land ? 20 : 19, fs); const sets = land && lab ? [...LONG.slice(0, 3), ['Save signals'], LONG[3]] : LONG, n = sets.length, W = s => sets.map(l => Math.max(...l.map(t => tw(t, s, 700)))), sum = a => a.reduce((x, y) => x + y, 0), x0 = land ? 44 : 0, x1 = land ? w - 12 : w, room = x1 - x0;
    const seats = (ws, extra) => { const E = ws.map((_, i) => extra && land && lab && i === 3 ? tagW(29) + 9 : extra), g = (room - sum(ws) - sum(E)) / n; let x = x0 + g / 2; return ws.map((q, i) => { const c = x + (q + E[i]) / 2, s = { c, x: x - g / 2 + 2, w: q + E[i] + g - 4 }; x += q + E[i] + g; return s; }); };
    if (!land) { const ws = W(ks); if (sum(ws) + n * 12 <= room) return { mode: 'stack', ks, rows: 1, rowH: Math.round(60 + ks * 1.16), icon: 42, seats: seats(ws, 0) };
      const z = 38 + 8 + Math.max(...ws) + 20 <= w / 2 ? 38 : 0; return { mode: 'two', ks, rows: 2, rowH: Math.round(Math.max(56, ks * 1.8)), icon: z, seats: sets.map((_, i) => ({ c: w / 4 + (i % 2) * w / 2, x: (i % 2) * w / 2 + 4, w: w / 2 - 8, row: i >> 1 })) }; }
    const rowH = Math.round(lerp(58, 62, k)); let ws = W(ks), tag = lab ? 24 : 0; if (sum(ws) + n * (45 + 16) + tag <= room) return { mode: 'inline', ks, rows: 1, rowH, icon: 36, seats: seats(ws, 45) };
    if (fs <= 1.15 && sum(ws) + n * 13 <= room) return { mode: 'stack', ks, rows: 1, rowH, icon: 28, seats: seats(ws, 0) };
    if (sum(ws) + n * 14 > room) { ks *= (room - n * 14) / sum(ws); ws = W(ks); } return { mode: 'text', ks, rows: 1, rowH, icon: 0, seats: seats(ws, 0) }; };
  const rim = (v, x) => { const u = x / v.w; return v.edge + 2 * u * (1 - u) * 2 * (v.B - v.edge); };
  const tagW = h => tw('LAB', h * .68, 800) + h * .56, tagLAB = (x, y, h, c = 'text') => { const s = h * .68, w = tagW(h); return `<rect x="${f1(x)}" y="${f1(y)}" width="${f1(w)}" height="${f1(h)}" rx="${f1(h * .24)}" style="fill:none;stroke:var(--rw-${c});stroke-width:2.4"/>` + text(x + w / 2, y + h / 2 + s * .36, s, 800, 'LAB', c, `${mid} letter-spacing="1"`); };
  const dash = (L, id, list) => { const { v, D, land, lab } = L, bow = `Q${v.w / 2} ${2 * v.B - v.edge} ${v.w} ${v.edge}`, y0 = v.B + (land ? 6 : 10) + L.labH;
    const o = [`<path d="M0 ${v.edge}${bow}V${v.h}H0z" fill="url(#${id}c)"/><path d="M0 ${v.edge}${bow}" style="fill:none;stroke:url(#${id}l);stroke-width:1.6"/>`];
    if (land && lab) list = [...list.slice(0, 3), K.save, list[3]];
    const g = (k, x, y, z, c) => k.mark ? `<g transform="translate(${f1(x)} ${f1(y)})" style="color:var(--rw-${c})">${RW.mark({ size: z, tone: k.tone || 'mono', live: k.mark, sharp: k.sharp })}</g>` : k.tag ? tagLAB(x, y + z / 2 - 14.5, 29, c) : pic(k.icon, x, y, z, c);
    list.forEach((k, i) => { if (!k) return; const S = D.seats[i], c = k.on ? 'key-on-ink' : 'key', lw = tw(k.label, D.ks, 700), y = y0 + (S.row || 0) * (D.rowH + 6), plate = (w, h, dy) => k.on ? o.push(`<rect x="${f1(S.c - w / 2)}" y="${f1(y + dy)}" width="${f1(w)}" height="${f1(h)}" rx="14" style="fill:var(--rw-key-on)"/>`) : 0;
      if (D.mode === 'stack') { const z = D.icon, b = land ? D.rowH - 9 : D.rowH - 13; plate(Math.min(Math.max(lw + 22, z + 44), S.w + 2), D.rowH - (land ? 2 : 1), land ? 1 : -1); o.push(g(k, S.c - (k.tag ? tagW(29) : z) / 2, y + (land ? (k.tag ? 2 : 3) : 6), z, c), text(S.c, y + b, D.ks, 700, k.label, c, mid)); }
      else { const z = D.icon, zw = z && k.tag ? tagW(29) : z, gap = z ? 9 : 0, full = zw + gap + lw, x = S.c - full / 2; plate(Math.min(full + 32, S.w + 2), D.rowH - 4, 2); if (z) o.push(g(k, x, y + D.rowH / 2 - z / 2, z, c)); o.push(text(x + zw + gap, y + D.rowH / 2 + D.ks * .35, D.ks, 700, k.label, c)); }
      if (k.here) o.push(RW.circ(S.c, rim(v, S.c), 22, `url(#${id}h)`), RW.circ(S.c, rim(v, S.c), 5, 'var(--rw-paint)'));
      L.box('key ' + k.label, S.c - lw / 2, y, lw, D.rowH);
      o.push(`<rect data-touch="${k.label}" role="button" aria-label="${k.say || k.label}"${k.on ? ' aria-pressed="true"' : ''} x="${f1(S.x)}" y="${f1(y)}" width="${f1(S.w)}" height="${D.rowH}" style="fill:transparent"/>`); });
    if (lab && !land) { const s = L.saveS, h = L.labH - 8, y = v.B + 8, lw = tw('Save signals', s, 700), th = Math.min(s * 1.42, (v.w - 44 - 36 - 14 - lw) / tagW(1)), tl = tagW(th), x0 = v.w / 2 - (tl + 14 + lw) / 2; // lab only: one long key above the row, always there
      o.push(`<rect x="22" y="${y}" width="${v.w - 44}" height="${h}" rx="14" style="fill:var(--rw-dash-top);stroke:var(--rw-off);stroke-width:1.6"/>`, tagLAB(x0, y + h / 2 - th / 2, th), text(x0 + tl + 14, y + h / 2 + s * .35, s, 700, 'Save signals', 'key'), `<rect data-touch="Save signals" role="button" aria-label="${K.save.say}" x="22" y="${y}" width="${v.w - 44}" height="${h}" style="fill:transparent"/>`); }
    return o.join(''); };

  /* ---------- seats of one format. The horizon is set later, when the headline is measured ---------- */
  const lay = s => {
    const w = s.w || 412, h = s.h || 915, fs = s.fs || 1, nav = s.nav || 24, land = w > h, k = land ? clamp((h - 360) / 52) : clamp((h - 640) / 275), q = mix((land ? LANDSCAPE : PORTRAIT).a, (land ? LANDSCAPE : PORTRAIT).b, k), lab = !!s.lab;
    q.n0 = q.nameS; q.w0 = q.whereS; q.h0 = q.helpS; ['nameS', 'whereS', 'helpS', 'preS', 'unit', 'secS', 'mphS'].forEach(n => q[n] = sc(q[n], fs));
    const D = plan(w, land, fs, k, lab), saveS = sc(21, fs), labH = lab && !land ? Math.max(58, saveS * 1.9) + 8 : 0;
    const B = h - nav - D.rows * D.rowH - (D.rows - 1) * 6 - (land ? 8 : 11) - labH; // the rim of the dash; the road takes up what is left
    const tight = !land && fs > 1.15 && h < 760; if (tight) { q.secS = Math.min(q.secS, 27); q.mphS = Math.min(q.mphS, 21); } if (tight || (fs > 1.15 && w < 400)) q.gl = 54;
    const lineH = q.secS * 1.13, t2 = B - (land ? 9 : 14), t1 = tight ? t2 : t2 - lineH, secTop = (land ? t2 : t1) - q.secS * .76, mphDy = land || tight ? 0 : q.mphS * .72 + 9; // mph: its own capital height plus 9 px
    const base = land ? B - q.base : B - Math.max(tight ? 0 : q.base, mphDy + 8 + 2 * q.r1 + 7 + B - secTop), y1 = land ? B - q.r1 - 7 : (base + mphDy + 4 + secTop) / 2;
    const L = { q, land, D, lab, labH, saveS, fs, tight, w, h, m: land ? 48 : 20, t1, t2, secTop, lineH, mphDy, y1, base, B, spTop: base - q.spH, boxes: [], box(n, x, y, bw, bh) { this.boxes.push({ n, x, y, w: bw, h: bh }); } };
    L.scene = hy => { const C = (base - hy) * .955, yN = land ? L.spTop - q.r0 - 5 : L.spTop - q.r0 - 12, yF = Math.min(hy + q.far, yN - 14), v = L.v = RW.scene({ w, h, vx: w / 2, hy, C, half: q.half, R: q.R, B, base, edge: B + (land ? 5 : 14), d0: land ? 1.16 : C / (yN - hy), d1: land ? 3.9 : C / (yF - hy) });
      v.level = ft => land ? lerp(yN, yF, far01(ft) ** .85) : v.y(v.d(ft)); // where a bar for this distance lies. Upright it is the road itself; sideways the road is so flat that the bar has its own short scale
      v.bar = ft => { const t = far01(ft), d = v.d(ft); return land ? { y: v.level(ft), w: lerp(q.wt * 1.45, q.wt * .85, t), r: lerp(q.r0 + 1, q.r0 * .74, t) } : { y: v.level(ft), w: Math.max(q.half / d * 1.36, 88), r: clamp(q.r0 * Math.sqrt(v.d0 / d) * 1.02, 9.5, 17) }; };
      v.size = ft => q.z0 * (q.z1 / q.z0) ** far01(ft); return v; };
    L.scene(q.hy); return L; };
  const FARMAX = 12, LAMPS = (() => { const o = [1]; while (o[o.length - 1] < FARMAX) { const d = o[o.length - 1]; o.push(+(d + .272 * d ** .62).toFixed(3)); } return o; })(); // the gap grows slower than the distance: near lamps stand apart, far ones close up to a thread of light

  /* ---------- the hills on the horizon: one fixed crest, low where the road goes ---------- */
  const HILL = [[0, .5], [.07, .86], [.15, 1], [.24, .52], [.33, .22], [.42, .07], [.5, 0], [.6, .05], [.7, .1], [.79, .3], [.87, .72], [.94, .9], [1, .66]];
  const hills = (v, H) => { const p = HILL.map(([x, y]) => [x * v.w, v.hy - y * H]); let s = `M${p[0].map(f1).join(' ')}`; for (let i = 0; i < p.length - 1; i++) { const a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], e = p[Math.min(p.length - 1, i + 2)]; s += `C${f1(b[0] + (c[0] - a[0]) / 6)} ${f1(b[1] + (c[1] - a[1]) / 6)} ${f1(c[0] - (e[0] - b[0]) / 6)} ${f1(c[1] - (e[1] - b[1]) / 6)} ${f1(c[0])} ${f1(c[1])}`; } return s; };

  /* ---------- where: an answer is a filter on the ring. [middle, half width] in degrees. Straight ahead and straight behind are bars ---------- */
  const SECTOR = { 'ahead-left': [[-42, 42]], 'ahead-right': [[42, 42]], beside: [[90, 32], [-90, 32]], 'beside-left': [[-90, 32]], 'beside-right': [[90, 32]], 'behind-left': [[-140, 42]], 'behind-right': [[140, 42]], unknown: [[0, 181]] };
  const turn = (a, b) => Math.abs(((a - b + 540) % 360) - 180), within = (b, form) => (SECTOR[form] || []).some(([c, w]) => turn(b, c) <= w);
  const ringOf = (L, ft, form) => { const { v, q, land } = L, y0 = ft ? v.level(ft) : lerp(v.hy, L.spTop, land ? .6 : L.tight ? .55 : .7), wt = ft && !land ? Math.min(v.half / v.at(y0) * 1.12, q.wt * 1.3) : q.wt; return RW.ring({ vx: v.vx, y0, y1: L.y1, wt, wb: q.wb, c0: q.c0, c1: q.c1, r0: q.r0 * (form === 'unknown' ? (land ? .84 : .69) : .94), r1: q.r1 * (form === 'unknown' ? (land ? .84 : .69) : .94), mid: v.base - q.spH / 2, pitch: form === 'unknown' ? (land ? 3.5 : 3.15) : 2.42 }); };
  /* lamps for an answer without an exact spot */
  const lampsFor = (L, form, ft) => { const { v, q } = L, back = () => RW.bar(v.vx, L.y1, q.wb * .86, q.r1, { b0: 180 });
    if (/^ahead/.test(form) && !ft) return (form === 'ahead' ? [-1, 1] : [form === 'ahead-left' ? -1 : 1]).flatMap(X => rail(L, X)); // no distance: the whole road ahead
    if (form === 'ahead') { const b = v.bar(ft); return RW.bar(v.vx, b.y, b.w, b.r, { pitch: 2.5 }); }
    if (form === 'behind') return back(); if (form === 'with') { const b = v.bar(500); return [...RW.bar(v.vx, b.y, q.wt, q.r0), ...back()]; }
    const l = ringOf(L, ft, form).filter(p => within(p.b, form)), u = l.map(p => 180 - Math.abs(p.b)), lo = Math.min(...u), hi = Math.max(...u); l.forEach((p, i) => p.o = hi > lo ? (u[i] - lo) / (hi - lo) : 1); return l; };
  const rail = (L, X) => { const { v, land } = L, o = []; let d = v.at(L.spTop - (land ? -8 : 12)), i = 0; while (d < 9 && i++ < 60) { const r = Math.max(v.R * .56 / d, land ? 3.6 : 3.2), x = v.x(X, d), y = v.y(d); if (o.length && y > o[o.length - 1].y - .5) break; o.push({ x, y, r }); let e = d; while (Math.hypot(v.x(X, e) - x, v.y(e) - y) < r * 2.36) { e += .01; if (e > 20) break; } d = e; } o.forEach((p, n) => p.o = n / (o.length - 1)); return o; };
  /* the run of lamps to an exact spot: it follows the edge of the road, bends to the foot of the sign and ends there. The foot is its last lamp */
  const run = (L, S) => { const { v, land } = L, X1 = (S.fx - v.vx) / (v.half / S.dd), pts = [], d0 = Math.min(1, S.dd * .86), N = 120; for (let i = 0; i <= N; i++) { const t = i / N, k = t * t * (3 - 2 * t) * .4 + t * .6, y = lerp(v.y(d0), S.fy, t), d = v.at(y); pts.push([Math.abs(X1) > 1.45 ? lerp(v.x(S.jx, d0), S.fx, t) : v.vx + lerp(S.jx, X1, k) * v.half / d, y, Math.max(v.R * .54 / d, land ? 5.5 : 7)]); }
    const U = [0]; for (let i = N - 1; i >= 0; i--) U.push(U[U.length - 1] + Math.hypot(pts[i][0] - pts[i + 1][0], pts[i][1] - pts[i + 1][1]) / (pts[i][2] + pts[i + 1][2])); // lengths in lamp widths, from the foot down: a whole number of lamps always fits
    const n = Math.max(1, Math.round(U[N] / 1.2)), o = []; let j = 0; for (let i = 0; i <= n; i++) { while (j < N && U[j] < U[N] * i / n) j++; const p = pts[N - j]; o.push({ x: p[0], y: p[1], r: p[2] }); } o[0] = { x: S.fx, y: S.fy, r: pts[N][2] }; o.reverse(); o.forEach((p, i) => { p.o = o.length > 1 ? i / (o.length - 1) : 1; p.k = lerp(.84, 1, p.o); }); return o; };
  const hitBox = (a, b, g = 0) => a.x < b.x + b.w + g && b.x < a.x + a.w + g && a.y < b.y + b.h + g && b.y < a.y + a.h + g;

  /* ---------- an exact spot: where its sign stands. Used for the first alert and, smaller, for the second ---------- */
  const spot = (L, bearing, ft, { k = 1, num = null, head = 0 } = {}) => { const { v, q, land } = L, b = ((bearing + 540) % 360) - 180, A = Math.abs(b), jx = A <= 12 || A >= 168 ? 0 : Math.sign(b), road = A < 76, back = A > 108; ft = step(ft); let z = k < 1 ? clamp(v.size(ft) * k, 38, q.z2) : v.size(ft); const S = { b, A, jx, road, back, ft };
    const spW = L.spBox;
    if (road && jx) { const dd = v.d(step(Math.max(ft * Math.cos(b * Math.PI / 180), 50))), fy = v.y(dd), fx = clamp(v.x(jx * (land ? 1.2 : 1.36), dd), 26, v.w - 26), post = Math.max(8, q.post * k * v.d0 / dd); let by = fy - post - z;
      if (!land) { const ceil = v.hy + 6; if (by < ceil) { by = ceil; z = Math.max(36, Math.min(z, fy - 7 - by)); } } else by = Math.max(by, 34);
      let bx = clamp(fx - z / 2 + jx * z * .06, 12, v.w - 12 - z); const me = () => ({ x: bx, y: by, w: z, h: z });
      let foot = fy; if (num && hitBox(me(), num, 8)) { const out = jx > 0 ? num.x + num.w + 12 : num.x - 12 - z; if (out >= 12 && out + z <= v.w - 12) bx = out; else { by = num.y + num.h + 6; z = clamp(fy - 7 - by, 36, z); foot = Math.max(fy, by + z + 7); } } // beside the number, else under it
      if (spW && hitBox(me(), spW, 10)) { const out = jx > 0 ? spW.x + spW.w + 12 : spW.x - 12 - z; if (out >= 12 && out + z <= v.w - 12) bx = out; else by = spW.y - 10 - z; }
      Object.assign(S, { z, bx, by, fx: clamp(fx, bx + z * .2, bx + z * .8), fy: foot, dd: foot > fy ? v.at(foot) : dd }); }
    else if (road) { const B = v.bar(ft); let by = B.y - B.r - 5 - z; if (land) { if (num) { z = clamp(num.y + num.h - head - 4, 44, Math.min(z, 84)); S.bx = num.x + num.w + 16; by = num.y + num.h - z; } else { z = clamp(B.y - v.hy + 30, 40, 60); S.bx = v.vx - z / 2; by = B.y - B.r - 3 - z; } } else { const ceil = v.hy + 6; if (by < ceil) { z = Math.max(34, B.y - B.r - 5 - ceil); by = B.y - B.r - 5 - z; } S.bx = v.vx - z / 2; } Object.assign(S, { z, by, bar: B }); }
    else { const R = ringOf(L), G = R.reduce((m, l) => turn(l.b, b) < turn(m.b, b) ? l : m); S.ring = R;
      if (back) { z = k < 1 ? Math.min(z, q.z2) : land ? 62 : lerp(60, 82, clamp((v.h - 640) / 275)); S.by = Math.min(G.y - z / 2, land ? v.B - 5 - z : L.secTop - 9 - z); S.bx = k < 1 && !land ? (jx > 0 ? v.w - L.m - z : L.m) : clamp(G.x - z / 2, 12, v.w - 12 - z); if (spW && hitBox({ x: S.bx, y: S.by, w: z, h: z }, spW, 8)) S.bx = jx > 0 ? spW.x + spW.w + 9 : spW.x - 9 - z; }
      else { z = Math.min(z, land ? 86 : 104); S.by = v.base - q.spH / 2 - z / 2; S.bx = clamp(G.x - z / 2, 12, v.w - 12 - z); if (spW && hitBox({ x: S.bx, y: S.by, w: z, h: z }, spW, 10)) S.bx = b > 0 ? spW.x + spW.w + 10 : spW.x - 10 - z; }
      S.z = z; }
    S.box = { x: S.bx, y: S.by, w: S.z, h: S.z }; return S; };

  const OVER = f => f === 'passed' || f === 'last';
  /* ---------- the headline: picture of the kind, what, where, one helper. Measured ---------- */
  const headline = (L, s, a) => { const { q, land, w } = L, o = [], no = !(a.letters || a.num), big = no && !OVER(a.form), hush = a.muted ? 'belloff' : s.muteAll ? 'soundoff' : null, mode = a.cool || OVER(a.form) ? 'outline' : 'solid', kind = a.kind, pc = a.cool || OVER(a.form) ? 'open-line' : 'text';
    const put = (n, x, y, t) => { o.push(text(x, y, t.s, t.w, t.t, t.c, AL)); L.box(n, x, y - t.s * .74, tw(t.t, t.s, t.w), t.s * .74); }, icon = (x, y, z) => { o.push(pic(hush, x, y, z)); L.box('hush', x, y, z, z); };
    const face = (x, y, z) => { if (kind) { o.push(pic(kind, x, y, z, pc, mode)); L.box('kind', x, y, z, z); } };
    /* a column of lines from x, top y; k = scale; returns its lines, height and width */
    const column = (room, k = 1, up = 1, drop = false, h1 = a.help, floor = 0) => { const at = (z, z0) => floor && L.fs > 1 ? Math.max(z * k, z0) : z * k; const out = []; let y = 0, W = 0; const add = (t, sz, wt, c, gap, key) => { const r = set(t, sz, wt, room - (key ? key + 9 : 0), .88); r.l.forEach((l, i) => { y += out.length ? (i ? sz * 1.02 : gap) : sz * .72; out.push({ t: l, s: r.s, w: wt, c, y, key: i ? 0 : key, dx: key ? key + 9 : 0 }); W = Math.max(W, tw(l, r.s, wt) + (key ? key + 9 : 0)); }); };
      const nS = at(q.nameS, q.n0) * up; if (a.pre) add(a.pre, q.preS * k, 600, 'text-2', 0); add(a.name, nS, 700, 'text', nS * .95); const wS = at(q.whereS, q.w0); add(a.where, wS * (up > 1 ? 1.08 : 1), 600, 'text', wS * 1.24); const hz = at(q.helpS, q.h0); if (hush && !a.muted) { const l = out[out.length - 1], z = 30; if (tw(l.t, l.s, l.w) + z + 10 <= room) { l.tail = z; } else { y += z * .3; } }
      if (h1 && !drop) add(h1, hz, 600, a.muted || a.strong ? 'text' : 'text-2', hz * (a.muted ? 1.3 : 1.22), a.muted ? hz * 1.15 : 0);
      return { out, H: y, W, bottom: y + out[out.length - 1].s * .2 }; };
    const drawCol = (c, x, y) => c.out.forEach((l, i) => { if (l.key) icon(x, y + l.y - l.s * .36 - l.key / 2, l.key); put('word' + i, x + l.dx, y + l.y, l); if (l.tail) icon(x + tw(l.t, l.s, l.w) + 10, y + l.y - l.s * .36 - l.tail / 2, l.tail); });
    if (!land) { const gl = big ? Math.round(q.gl * (L.fs > 1.15 ? 1.1 : 1.45)) : q.gl, tx = q.gx + gl + (big ? 18 : 14), room = w - tx - q.tr, up = big ? 1.12 : 1; let c = column(room, 1, up); const spare = d => q.hy - 4 - 8 - (q.top + d.bottom);
      if (!no && a.help && !a.must && (L.fs > 1 ? spare(c) < q.numH * .66 : spare(c) < q.numH * .86)) c = column(room, 1, up, true); if (!no && L.tight && a.must && spare(c) < 24) c = column(room, .86, up);
      const y = big ? q.top + Math.max(0, (gl - c.H) / 2) + 6 : q.top; face(q.gx, big ? q.top + 6 : q.top - 3, gl); drawCol(c, tx, y); return { svg: o.join(''), bottom: Math.max(y + c.bottom, q.top + gl) }; }
    /* sideways: one line; if it does not fit, a column on the left and the number to its right; without a number a large pair in the middle */
    const roomY = q.hy - q.top - 8;
    if (big) { let k = 1.16, c, gl; do { gl = clamp(roomY * .86, 62, 104); c = column(w - 96 - gl - 18, k, 1); k -= .04; } while (c.bottom > roomY && k > .6); const W = gl + 18 + c.W, x = w / 2 - W / 2, y = q.top + (roomY - c.H) / 2; face(x, q.top + (roomY - gl) / 2, gl); drawCol(c, x + gl + 18, y); return { svg: o.join(''), bottom: q.hy - 8 }; }
    const parts = h => [a.pre && [a.pre, q.preS * .92, 600, 'text-2', 10], [a.name, q.nameS, 700, 'text', 17], [a.where, q.whereS, 600, 'text', 17], h && a.help && [a.help, q.helpS, 600, a.muted || a.strong ? 'text' : 'text-2', 17]].filter(Boolean), total = (p, k) => p.reduce((m, [t, z, wt, , g]) => m + tw(t, z * k, wt) + g, -17) + q.gl + 12 + (hush ? 34 + 9 : 0);
    for (const h of a.help ? (a.must ? [1] : [1, 0]) : [0]) { const p = parts(h), k = Math.min(1, (w - 72) / total(p, 1)); if (k < .93) continue; let x = w / 2 - total(p, k) / 2; const y = q.top + q.nameS * .74 + 3; face(x, q.top - 1, q.gl); x += q.gl + 12; const at = a.muted ? p.length - 1 : p.length - 1 - (h ? 1 : 0);
      p.forEach(([t, z, wt, c, g], i) => { if (hush && a.muted && i === at) { icon(x, y - z * .36 - 17, 34); x += 43; } put('word' + i, x, y, { t, s: z * k, w: wt, c }); x += tw(t, z * k, wt) + g; if (hush && !a.muted && i === at) { icon(x - g + 9, y - z * .36 - 17, 34); x += 43; } }); return { svg: o.join(''), bottom: y + q.nameS * .2, max: 2 * (w / 2 - (w / 2 - total(p, k) / 2 + q.gl + 9)) }; }
    let k = 1, c, colW; do { colW = w * .56 - 48 - q.gl - 12; const h1 = a.short || a.help; c = column(colW, k, 1, false, h1, 1); if (c.bottom > roomY) c = column(colW, k, 1, !a.must, h1, 1); k -= .03; } while (c.bottom > roomY && k > .55); const y = q.top + Math.max(0, (roomY - c.H) / 2 - 2); const b = ((a.bearing + 540) % 360) - 180, spotAhead = a.form === 'exact' && Math.abs(b) > 12 && Math.abs(b) < 76, keep = spotAhead ? Math.min(L.v.size(step(a.ft)), 84) + 14 : 0, left = spotAhead && b < 0, xi = left ? w - 18 - c.W - 12 - q.gl : 48; // an exact spot ahead keeps its place at its own edge of the road: words, number, sign, or mirrored
    face(xi, q.top + Math.max(0, (roomY - q.gl) / 2), q.gl); drawCol(c, xi + q.gl + 12, y); const x0 = left ? 48 + keep : xi + q.gl + 12 + c.W + 14, x1 = left ? xi - 16 : w - 18 - keep;
    return { svg: o.join(''), bottom: q.top + 4, x0, cx: (x0 + x1) / 2, max: x1 - x0 }; };

  RW.lay = lay; RW.ringOf = ringOf; RW.within = within; RW.SECTOR = SECTOR; RW.spot = spot; RW.LAMPS = LAMPS;

  RW.drive = (s, { t = Infinity } = {}) => {
    const L = lay(s), { q, land, m } = L, id = RW.uid(), o = [RW.defs(id)], still = t === Infinity || t >= 3400, P = x => o.push(x);
    const a = t > 0 ? s.alert : null, form = a?.form, passed = OVER(form), cool = !!a?.cool, mute = !!a?.muted, amber = a && !cool && !mute && !passed, tone = cool || passed ? 'cool' : mute ? 'quiet' : 'solid';
    /* WAKE: picture, name, place, number and the whole outline (sign, or every lamp of the answer at a third of its light) on the first frame. The light then runs away from you, lamp by lamp, in 240 ms however far it is;
     * the sign fills at 230 to 300, settled at 400. Then three swells of the glow only (nothing gets darker than its resting state), still from 3400. */
    const swell = still || t <= 400 || !amber ? 0 : (1 - Math.cos(2 * Math.PI * (t - 400) / 1000)) / 2, go = still ? 1 : ease(t / 300), at = (st, dur = 70) => still ? 1 : ease((t - st) / dur), flash = (st, up = 30, down = 150) => still ? 0 : t < st ? 0 : t < st + up ? (t - st) / up : clamp(1 - (t - st - up) / down);

    /* 1. words, 2. number, 3. horizon. Each takes what the one before leaves */
    const words = a ? headline(L, s, a) : null, nStr = a && (a.letters || a.num) ? (a.about ? '~' : '') + (a.letters || a.num) : null, exact = form === 'exact', b0 = exact ? Math.abs(((a.bearing + 540) % 360) - 180) : 0, straight = exact && (b0 >= 168 ? 'behind' : b0 <= 12 && words.x0 ? 'ahead' : null), // no side to show: lamps alone, the picture of the kind stands in the headline
       ahead = exact ? b0 < 76 : /^ahead/.test(form || ''), lift = ahead ? 4 : land ? 6 : 14;
    let N = null, hy = q.hy, numY = hy - lift; if (nStr) { let room = numY - words.bottom - (land ? 5 : 8); if (words.x0) room = numY - q.top; const floor = q.numH * .72; if (room < floor && !land) { const most = L.spTop - (L.h < 760 ? 58 : 96); hy = Math.min(most, hy + floor - room); numY = hy - lift; room = numY - words.bottom - 8; }
      N = RW.num(nStr, { x: words.cx || L.w / 2, y: numY, h: Math.min(q.numH, Math.max(room, 48)), s: cool ? 14.5 : 21, max: words.max || L.w - 2 * (land ? 48 : 14), unit: a.unit || '', unitS: q.unit, min: 44 }); N.box = { x: N.x0, y: numY - N.h, w: N.end - N.x0, h: N.h }; L.box('number', N.x0, numY - N.h, N.end - N.x0, N.h); }
    if (words && !N && words.bottom > hy - 10 && !land) hy = Math.min(L.spTop - 96, words.bottom + 12);
    const v = L.scene(hy); L.hy = hy;

    /* speed: one seat, one size */
    /* s.old = its age: the number is an outline until GPS is back */
    let sp = null; if (s.speed != null) { sp = RW.paint(String(s.speed), { x: v.vx, base: v.base, h: q.spH, taper: land ? .86 : .9 }); const beside = land || L.tight, age = s.old && beside ? s.old : null, unit = s.old && !beside ? 'mph, ' + s.old : 'mph', as = Math.max(19, Math.min(q.mphS * .9, q.spH * .42)), mw = Math.max(tw(unit, q.mphS, 700), age ? tw(age, as, 700) : 0), x0 = v.vx - sp.w / 2, mg = age ? 5 : L.tight ? 6 : 9; Object.assign(sp, { unit, age, as }); sp.mx = beside ? v.vx + sp.w / 2 + mg : v.vx - mw / 2; sp.my = v.base + L.mphDy + (s.old && !beside ? 4 : 0); L.spBox = { x: x0, y: L.spTop, w: beside ? sp.w + mg + mw : sp.w, h: q.spH }; L.box('speed', x0, L.spTop, sp.w, q.spH); L.box('mph', sp.mx, sp.my - (age ? q.mphS * 1.06 + as * .72 : q.mphS * .72), mw, age ? q.mphS * 1.08 + as * .72 : q.mphS * .74); }

    /* the first alert on the road */
    const S = exact && !straight ? spot(L, a.bearing, a.ft, { num: N?.box, head: words.x0 ? 0 : words.bottom }) : null, low = exact ? b0 > 108 : /^behind/.test(form || ''), lowForm = low || ['unknown', 'with', 'passed'].includes(form), clear = (l, k = 1, g = 6) => !S || l.x + l.r * k < S.bx - g || l.x - l.r * k > S.bx + S.z + g || l.y + l.r * k < S.by - g || l.y - l.r * k > S.by + S.z + g;
    /* passed: its sign, open, in the middle behind you, 12 px below mph and 8 px above any words */
    const goneY = v.base + L.mphDy + q.mphS * .2 + 12, goneZ = form !== 'passed' || land || L.tight ? 0 : Math.min((s.deaf || s.fog || a.second ? L.secTop - 8 : v.B - 16) - goneY, lerp(52, 60, clamp((v.h - 640) / 275))), gone = goneZ >= 38 ? { x: v.vx - goneZ / 2, y: goneY, z: goneZ } : null; if (gone) L.box('back', gone.x, gone.y, gone.z, gone.z);
    let lit = [];
    if (S?.road && S.jx) lit = run(L, S);
    else if (S?.road) lit = RW.bar(v.vx, S.bar.y, S.bar.w, S.bar.r, { pitch: 2.5 });
    else if (S) { lit = S.back ? (S.jx ? S.ring.filter(l => (Math.abs(l.b) > 179 || Math.sign(l.b) === S.jx) && Math.abs(l.b) > Math.min(S.A, 140) - 14) : []) : S.ring.filter(l => turn(l.b, S.b) < 50); lit = lit.filter(l => clear(l, 1, 3) && !(sp && hitBox({ x: l.x - l.r, y: l.y - l.r, w: 2 * l.r, h: 2 * l.r }, L.spBox))); const u = lit.map(l => 180 - Math.abs(l.b)), lo = Math.min(...u), hi = Math.max(...u); lit.forEach((l, i) => l.o ??= hi > lo ? (u[i] - lo) / (hi - lo) : 1); }
    else if (form && !gone) lit = lampsFor(L, form === 'last' ? a.was : form === 'passed' ? 'behind' : straight || form, form === 'last' ? a.ft && step(a.ft) : a.num ? step(a.ft || +a.num) : null);
    lit.forEach(l => { const st = 20 + 200 * l.o, on = at(st, 60); l.p = lerp(.26, 1, on) * (l.k ?? 1); l.heat = amber ? flash(st) : 0; l.on = on; });
    if (s.crop) lit = lit.filter(l => l.y + l.r * 1.3 < s.crop); // a sheet over the road: no lamp is cut in two
    if (S) L.box('sign', S.bx, S.by, S.z, S.z); lit.forEach((l, i) => L.box('lamp' + i, l.x - l.r, l.y - l.r * .82, 2 * l.r, 1.64 * l.r));

    /* the line below the speed: a lost sensor first, then the second alert, then area activity. What has no room there is counted */
    const second = a?.second, tail = !a ? null : s.deaf ? { loss: 1, what: 'Bluetooth is off', where: 'Most signals are not heard' } : second ? second : s.fog ? { what: 'Police activity nearby', where: 'General area only' } : null, more = a ? (a.more || 0) + (second && s.deaf ? 1 : 0) : 0;
    /* the second alert stands at its own bearing and its own distance, small, open and cool. No distance, no known direction, or its place is taken: words only */
    let S2 = null, lit2 = []; const lampBox = l => ({ x: l.x - l.r, y: l.y - l.r * .82, w: 2 * l.r, h: 1.64 * l.r }), busy = (b, g = 5) => L.boxes.some(k => hitBox(k, b, g)), offGlass = b => b.x < 8 || b.x + b.w > v.w - 8 || b.y + b.h > v.B - 3;
    const tailLow = !!tail && land && lowForm;
    /* sideways, and the road behind you is taken: a short column at the free side. Of all ways to break it, the one with the fewest lines and the largest type */
    const col = tailLow ? (() => { const right = !(S && S.jx > 0), edge = v.vx + q.wb + q.r1 + 14, room = v.w - 13 - edge, zz = q.secS; let best = null; for (let k = 1; k > .79; k -= .03) for (const o of [0, 1, 2, 3]) { const s2 = zz * k, W = (t, w) => tw(t, s2, w), one = [[tail.what, 700, o & 1], [tail.where, 600, o & 2]].flatMap(([t, w, two]) => two ? wrap(t, s2, w, 0).map(l => [l, w]) : [[t, w]]); if (Math.max(...one.map(([t, w]) => W(t, w))) > room) continue; const last = one[one.length - 1]; if (more) { if (W(last[0], last[1]) + 10 + W(`+${more}`, 700) <= room) last[2] = 1; else one.push([`+${more} more`, 700, 0, 1]); } const cost = one.length + (1 - k) * 7 + (one.length * s2 * 1.12 > v.B - v.hy - 6 ? 9 : 0); if (!best || cost < best.cost) best = { rows: one, s2, cost }; } best ??= { rows: [[tail.where, 600]], s2: zz * room / tw(tail.where, zz, 600) }; const H = best.rows.length * best.s2 * 1.12; return { ...best, x: right ? edge : m, box: { n: 'band', x: right ? edge - 4 : 0, y: v.B - 9 - H, w: room + 22, h: H + 9 } }; })() : null;
    const band = col ? col.box : tail && land ? (() => { const W = tw(tail.what + ', ' + tail.where, q.secS, 680) + (more ? tw(`+${more} more`, q.secS, 700) + 18 : 0); return { n: 'band', x: v.vx - W / 2 - 4, y: L.secTop, w: W + 8, h: v.B - L.secTop }; })() : tail && !land ? { n: 'band', x: 0, y: L.secTop, w: v.w, h: v.B - L.secTop } : null; if (band) L.boxes.push(band);
    /* one line of words right above the dash. pad = room kept free at its left and right end */
    const tailLine = (pad = [0, 0]) => { const zz = q.secS, m0 = land ? 48 : m, room = v.w - (land ? 72 : 2 * m) - pad[0] - pad[1] - (tail.loss ? zz + 4 : 0), cnt = l => !more ? null : l ? `+${more} more` : `+${more}`; let what = tail.what, where = ', ' + tail.where[0].toLowerCase() + tail.where.slice(1), k = 1, long = 1; const W = () => tw(what, zz * k, 700) + tw(where, zz * k, 600) + (more ? 18 + tw(cnt(long), zz * k, 700) : 0); if (W() > room) long = 0; if (L.tight && W() * .84 > room) { if (tail.loss) where = ''; else { what = ''; where = tail.where; } } if (W() > room) k = room / W() * .998;
      return { what, where, k, long, W: W(), x: land ? clamp(v.vx - (W() + pad[1] - pad[0]) / 2, m0 + pad[0], v.w - 24 - pad[1] - W()) : m }; };
    const back2 = second?.form === 'exact' && turn(second.bearing, 180), form2 = second?.form === 'exact' && back2 < 12 ? 'behind' : second?.form; let endLine = null; // straight behind: cool lamps, no side
    /* sideways, behind you on one side: the sign stands low, on the rim, at that end of the words. Level with the speed would say beside you */
    if (form2 === 'exact' && back2 < 72 && land && !tailLow && !tail.loss) { const T = spot(L, second.bearing, second.ft, { k: .72 }), z = Math.round(clamp(T.z, 44, 48)), e = tailLine(T.jx > 0 ? [0, z + 14] : [z + 14, 0]); if (e.k > .9) { endLine = e; S2 = { ...T, z, bx: T.jx > 0 ? e.x + e.W + 14 : e.x - 14 - z, by: v.B - 6 - z, kind: second.kind }; } }
    else if (second) { if (form2 === 'exact') { const T = spot(L, second.bearing, second.ft, { k: .72, num: N?.box }); for (const [dx, dy] of [[0, 0], [14, 0], [28, 0], [0, -14], [14, 14], ...(land ? [[60, 0], [100, 0], [140, 0], [190, 0], [240, 0], [30, -36], [60, -40], [90, -44], [120, -44], [150, -44]] : [])].map(([p, r]) => [p * T.jx, r])) { const b = { ...T.box, x: T.bx + dx, y: T.by + dy }; if (T.back && dy < 0 && land) continue; if (!busy(b, 4) && !offGlass(b) && (land || T.back || b.y > v.hy + 3 || !N)) { S2 = { ...T, bx: b.x, by: b.y, kind: second.kind }; break; } } }
      else if (form2 && form2 !== 'unknown' && !(/^ahead/.test(form2) && !second.ft)) { const l = lampsFor(L, form2, second.ft && step(second.ft)); let ok = l; if (second.form === 'ahead' && lit.length) { const y = l[0].y, inner = lit.filter(p => Math.abs(p.y - y) < p.r * 2.6 + 4), lim = Math.min(...inner.map(p => Math.abs(p.x - v.vx) - p.r), 1e3), W = l[l.length - 1].x - v.vx, r = l[0].r; if (lim < W + r + 4) ok = lim > 44 ? RW.bar(v.vx, y, lim - r * .86 - 7, r * .86) : []; } if (ok.length && !ok.some(p => busy(lampBox(p), 1))) lit2 = ok.map(p => ({ ...p, r: p.r * .86 })); } }
    if (S2) L.box('sign2', S2.bx, S2.by, S2.z, S2.z); lit2.forEach((l, i) => L.box('lamp2-' + i, l.x - l.r, l.y - l.r * .82, 2 * l.r, 1.64 * l.r));

    L.boxes = L.boxes.filter(b => b !== band);

    /* sky: the last light behind the hills. Blue at rest, amber where something is ahead, dark when it is not ahead */
    const H = land ? 15 : 21, rx = land ? v.w * .5 : v.w * .82, ry = land ? 100 : v.hy * .78, blue = s.deaf ? (a ? .12 : 0) : s.fog ? 0 : s.parked || s.answered != null ? .62 : !a ? 1 : passed ? .8 : cool || mute ? .16 : ahead ? 1 - go : 1 - .74 * go, dawn = amber && ahead ? go : 0, gx = S?.road && S.jx ? clamp(S.fx, v.w * .22, v.w * .78) : v.vx;
    if (blue > 0) P(`<g opacity="${f2(blue)}"><path d="${RW.half(v.vx, v.hy, rx, ry, 1)}" fill="url(#${id}g)"/><path d="${RW.half(v.vx, v.hy, rx * .52, ry * .25, 1)}" fill="url(#${id}e)"/></g>`);
    if (dawn > 0) P(`<g opacity="${f2(dawn * (.86 + .14 * swell))}"><path d="${RW.half(gx, v.hy, rx, ry * .8, 1)}" fill="url(#${id}G)"/><path d="${RW.half(gx, v.hy, rx * .5, ry * .26, 1)}" fill="url(#${id}E)"/></g>`);
    const crest = hills(v, H), gapU = N && a.unit && !land ? [N.x1 + 3, N.end + 7] : null; if (gapU) P(`<clipPath id="${id}k"><path d="M0 0H${f1(gapU[0])}V${v.h}H0zM${f1(gapU[1])} 0H${v.w}V${v.h}H${f1(gapU[1])}z"/></clipPath>`); // the crest stops where the unit stands
    if (s.fog) P(`<rect width="${v.w}" height="${f1(v.B + 14)}" fill="url(#${id}v)" opacity="${a ? .55 : 1}"/><path d="${crest}V${f1(v.hy + 1)}H0z" style="fill:var(--rw-ground)" opacity=".3"/>`); // general area only: even mist from the hills to your car, as thick near you as far away
    else P(`<path d="${crest}V${f1(v.hy + 1)}H0z" style="fill:var(--rw-ground)"/><path ${gapU ? `clip-path="url(#${id}k)"` : ''} d="${crest}" style="fill:none;stroke:url(#${id}${dawn > .5 ? 'L' : 'l'});stroke-width:1.5" opacity="${s.deaf ? .3 : s.parked || s.answered != null ? .75 : a && !ahead && !passed ? .4 : .8}"/>`);
    /* the wet road gives it back */
    if (blue > 0 && !s.fog) P(`<path d="${RW.half(v.vx, v.hy, rx * .8, ry * (land ? .8 : .9), 0)}" fill="url(#${id}f)" opacity="${f2(blue)}"/>`);
    if (dawn > 0) P(`<path d="${RW.half(gx, v.hy, rx * .8, ry * .8, 0)}" fill="url(#${id}F)" opacity="${f2(dawn)}"/>`);
    if (N?.mirror && ahead && amber && !s.night && !(land && v.h < 400) && !(S?.road && !S.jx)) P(`<path d="${N.mirror}" transform="translate(0 ${f1(v.hy + 3)})" fill="url(#${id}m)" opacity="${land ? .45 : .8}"/>`);

    /* the lamps at rest. One goes out where a lit one takes its place, or where words stand */
    const dim = s.rested ? .5 : s.fog && a ? .6 : s.deaf ? .8 : !a || passed ? 1 : mute ? .5 : cool ? .42 : lerp(1, .46, go), floor = tail ? L.secTop - 6 : v.B, xh0 = L.spTop - v.hy;
    let headB = 0; const rests = []; const taken = (x, y, r) => lit.find(l => Math.hypot(l.x - x, (l.y - y) * 1.1) < (l.r + r) * (a?.num ? 1.16 : 1.5)) || lit2.find(l => Math.hypot(l.x - x, l.y - y) < (l.r + r) * 1.16);
    const signs = [S, S2].filter(Boolean), nearSign = (x, y, r) => signs.some(g => x + r > g.bx - 4 && x - r < g.bx + g.z + 4 && y + r > g.by - 4 && y - r < g.by + g.z + 4);
    const thread = (X, d0, d1, w, op) => { const A = [v.x(X, d0), v.y(d0)], Z = [v.x(X, d1), v.y(d1)]; P(`<path d="M${f1(A[0] - w)} ${f1(A[1])}L${f1(Z[0] - .25)} ${f1(Z[1])}L${f1(Z[0] + .25)} ${f1(Z[1])}L${f1(A[0] + w)} ${f1(A[1])}Z" style="fill:var(--rw-lamp-core)" opacity="${f2(op)}"/>`); };
    if (!s.parked && !s.deaf && !s.fog && s.answered == null) [-1, 1].forEach(X => { if (!(form && /^ahead/.test(form) && !a.num)) thread(X, FARMAX * .82, 90, v.R * .3 / FARMAX, .6 * dim); });
    for (const d of LAMPS.slice().reverse()) for (const X of [-1, 1]) { const x = v.x(X, d), y = v.y(d), r = v.R * .5 / d; if ((s.deaf && !a && d > 5.2) || (s.crop && y + r * 2.4 > s.crop)) continue; const own = S?.road && S.jx === X && d < S.dd * 1.06, by = a ? taken(x, y, r) : null, out = own ? (by && lit.includes(by) ? by.on : at(20 + 200 * clamp((d - 1) / Math.max(.2, S.dd - 1)), 60)) : by ? 1 : 0; if (out >= 1 || nearSign(x, y, r * .8) || (sp?.age && hitBox(L.spBox, { x: x - r, y: y - r, w: 2 * r, h: 2 * r }, 5))) continue; if (s.deaf && !a && Math.abs(x - v.vx) < xh0 * (land ? .8 : .3) + r && y < L.spTop) continue; if (col ? hitBox(band, { x: x - r, y: y - r, w: 2 * r, h: 2 * r }, 4) : tail && y + r * 1.1 > L.secTop - 4) continue; P(RW.rest(v, id, X, d, { dim: dim * (1 - out), off: s.deaf ? 1 : 0, glass: s.parked || LAMPS.indexOf(d) >= (s.answered ?? 99) ? 1 : 0, fog: s.fog, floor })); }


    /* light from below, when the source is behind: the rim of the dash glows */
    if (low && amber) P(`<path d="${RW.half(v.vx + (S?.jx || 0) * v.w * .3, v.B + 6, v.w * .6, land ? 40 : 70, 1)}" fill="url(#${id}U)" opacity="${f2(.5 * go)}"/>`);
    if (lit2.length) P(RW.lamps(id, lit2, { tone: 'cool' }));
    P(`<g opacity="${passed ? .85 : 1}">${RW.lamps(id, lit, { tone, swell, len: lowForm && !land ? 3 : 4.6, glow: form === 'unknown' ? .22 : 1 })}</g>`);
    if (gone) P(`<g opacity=".85">${RW.sign(a.kind, gone.x, gone.y, gone.z, { tone: 'open' })}</g>`);
    if (S2) P(RW.sign(S2.kind, S2.bx, S2.by, S2.z, { tone: 'open', fx: S2.road && S2.jx ? S2.fx - (S2.fx < S2.bx ? 0 : 0) : null, fy: S2.fy }));
    if (S) { const fill = mute || cool ? 1 : s.night ? 0 : at(S.road ? 220 : 170, 80); P(RW.sign(a.kind, S.bx, S.by, S.z, { fx: S.road && S.jx ? S.fx : null, fy: S.fy, tone: cool ? 'open' : tone, id, lit: fill, heat: amber ? flash(232, 40, 130) : 0, swell })); }

    /* speed: paint on the road. By day it keeps most of its light in an alert; it steps back only where the alert itself is quiet, and at night */
    if (sp) { P(`<path data-speed d="${sp.path}" style="${s.old ? `stroke:var(--rw-paint);stroke-width:${land ? 5 : 6};stroke-linejoin:round;paint-order:stroke;fill:var(--rw-ground)` : 'fill:' + (s.fog ? 'var(--rw-paint-quiet)' : cool || mute || s.deaf ? 'var(--rw-paint-dim)' : a && !passed ? 'var(--rw-paint-quiet)' : `url(#${id}p)`)}"/>`); P(text(sp.mx, sp.my, q.mphS, 700, sp.unit, s.old && !sp.age ? 'text' : 'text-2')); if (sp.age) P(text(sp.mx, sp.my - q.mphS * 1.06, sp.as, 700, sp.age, 'text')); }

    /* words and number */
    if (a) { P(words.svg); if (N) { const c = cool || mute ? 'faint' : 'number'; if (N.word) P(text(N.x0, numY, N.z, 900, nStr, c, AL)); else P(`<path data-num d="${N.path}" style="fill:var(--rw-${c})"/>`); if (a.unit) P(text(N.x1 + 9, numY, q.unit, 700, a.unit, c, AL)); }
      if (tail) { const zz = q.secS, cnt = more ? (long => long ? `+${more} more` : `+${more}`) : null, cw = l => cnt ? tw(cnt(l), zz, 700) : 0;
        const line = (n, x, y, t, sz, wt, c, end) => { const ww = tw(t, sz, wt); P(text(end ? x - ww : x, y, sz, wt, t, c, AL)); L.box(n, end ? x - ww : x, y - sz * .74, ww, sz * .76); };
        const cross = (x, y, z) => { const h = z / 2; P(`<path d="M${f1(x)} ${f1(y - h)}l${z} ${z}M${f1(x + z)} ${f1(y - h)}l${-z} ${z}" style="stroke:var(--rw-loss);stroke-width:${f1(z * .24)};stroke-dasharray:${f1(z * .56)} ${f1(z * .3)}"/>`); L.box('cross', x, y - h, z, z); };
        if (tailLow) { const { x, rows, s2 } = col, y0 = v.B - 9 - (rows.length - 1) * s2 * 1.12; rows.forEach(([t, wt, plus, only], i) => { line('sec' + i, x, y0 + i * s2 * 1.12, t, s2, wt, only ? 'text-2' : 'text'); if (plus) line('count', x + tw(t, s2, wt) + 10, y0 + i * s2 * 1.12, cnt(0), s2, 700, 'text-2'); }); }
        else if (land || L.tight) { /* one line right above the dash */ const y = L.t2, { what, where, k, long, x: x0, W } = endLine || tailLine(), first = cnt && endLine && S2.jx > 0 ? tw(cnt(long), zz * k, 700) + 18 : 0; let x = x0 + first; if (tail.loss) { cross(x, y - zz * .35, zz * .72); x += zz + 4; } const s2 = zz * k; if (what) { line('sec0', x, y, what, s2, 700, 'text'); x += tw(what, s2, 700); } if (where) { line('sec1', x, y, where, s2, 600, 'text'); x += tw(where, s2, 600); } if (cnt) line('count', first ? x0 : land ? x + 18 : v.w - m, y, cnt(long), s2, 700, 'text-2', !land); }
        else { /* two lines on the side of the second alert: what, then where. How many more stands alone at the other edge */ const end = !tail.loss && (S2?.jx > 0 || /right$/.test(second?.form || '') || (second?.form === 'exact' && Math.sin(second.bearing * Math.PI / 180) > .2)), dx = tail.loss ? zz * 1.5 : 0, x = end ? v.w - m : m + dx, room = v.w - 2 * m - dx, long = tw(tail.what, zz, 700) + 18 + cw(1) <= room, wa = set(tail.what, zz, 700, room - (cnt ? cw(long) + 14 : 0), 0), wb = set(tail.where, zz, 600, room, 0); if (dx) cross(m + 1, (L.t1 + L.t2) / 2 - zz * .36, zz * 1.02); line('sec0', x, L.t1, tail.what, wa.s, 700, 'text', end); line('sec1', x, L.t2, tail.where, wb.s, 600, 'text', end); if (cnt) line('count', end ? m : v.w - m, L.t1, cnt(long), zz, 700, 'text-2', !end); } } }
    else if (s.quiet) { const y = v.hy - (land ? 18 : 30), z = sc(28, L.fs), r = set(s.road || '', sc(27, L.fs), 500, v.w - 2 * m, .7); if (s.road) { const h2 = r.l.length * r.s * 1.1; P(text(v.vx, y - h2 - (land ? 2 : 6), z, 600, s.quiet, 'calm', mid)); r.l.forEach((l, i) => P(text(v.vx, y - (r.l.length - 1 - i) * r.s * 1.1, r.s, 500, l, 'calm', mid))); } else P(text(v.vx, y, z, 600, s.quiet, 'calm', mid)); }
    if (s.head && !a) { const cs = q.nameS, max = v.w - 2 * (land ? 48 : 20), lines = s.head.flatMap(h => set(h, cs, 700, max, .9).l.map(l => ({ l, s: set(h, cs, 700, max, .9).s }))), ss = s.parked ? sc(20, L.fs) : q.whereS, sub = set(s.sub, ss, 600, max, .86), Hh = cs * .72 + (lines.length - 1) * cs * 1.03 + sub.l.length * ss * 1.14 + 4; const mb = v.h < 760 ? 86 : 108; let y = (s.parked ? land ? Math.max(30, v.hy - 24 - Hh) : Math.max(mb + 8, lerp(mb + 8, v.hy - 32 - Hh, .84)) : land ? 34 : q.top + 8) + cs * .72; L.headW = Math.max(...lines.map(n => tw(n.l, n.s, 700)), ...sub.l.map(n => tw(n, sub.s, 600))); lines.forEach((n, i) => { if (i) y += cs * 1.03; P(text(v.vx, y, n.s, 700, n.l, 'text', mid)); }); y += 4; sub.l.forEach(n => { y += ss * 1.14; P(text(v.vx, y, sub.s, 600, n, s.parked ? 'text-2' : 'text', mid)); }); headB = y + 8; }

    /* not heard: the cross of a closed runway. It stands on the road where the lights went out */
    if (s.deaf && !a) { const y1 = L.spTop - (land ? 6 : L.tight ? 12 : lerp(18, 42, clamp((v.h - 640) / 275))), h = Math.min(land ? 112 : (L.spTop - v.hy) * .62, y1 - headB - 8), hw = h * (land ? .62 : .47), wd = h * .165, yc = y1 - h / 2, p = (x, y, k) => `${f1(v.vx + x * hw * k)} ${f1(yc + y * h / 2 * k)}`;
      P(`<path d="${[[-1, -1], [1, -1], [-1, 1], [1, 1]].map(([x, y]) => [[.16, .54], [.66, 1]].map(([u, w]) => `M${p(x, y, u)}L${p(x, y, w)}`).join('')).join('')}" style="fill:none;stroke:var(--rw-loss);stroke-width:${f1(wd)}"/>`); }

    if (s.extra) P(s.extra(L, id, headB));
    RW.last = { id: s.label, boxes: L.boxes, w: v.w, h: v.h, B: v.B, lamps: lit.length };
    const open = (say) => `<svg xmlns="http://www.w3.org/2000/svg" width="${v.w}" height="${v.h}" viewBox="0 0 ${v.w} ${v.h}" ${say}>`;
    const picture = `${open(`role="img" aria-label="${s.say || ''}"`)}${o.join('')}</svg>`; // 1: one picture, one sentence. The keys are not inside it
    if (s.bare) return picture;
    const kid = RW.uid(); return picture + open('role="group" aria-label="Keys"') + RW.defs(kid) + (s.keyExtra ? s.keyExtra(L, kid) : '') + dash(L, kid, s.keys || [K.stop, s.muteAll ? K.alloff : K.all, a ? (mute ? K.oneoff : K.one) : null, K.menu]) + '</svg>'; };
  RW.K = K; RW.dash = dash; RW.hills = hills; RW.pic = pic; RW.tagLAB = tagLAB; RW.text = text; RW.set = set;

  /* ---------- the facts ---------- */
  const cam = { form: 'exact', kind: 'camera', bearing: 38, ft: 410, num: '410', unit: 'ft', name: 'Flock camera', where: 'Ahead, right', help: 'Getting closer' };
  const behindCam = { form: 'exact', kind: 'camera', bearing: 141, ft: 1056, what: 'Flock camera', where: 'Behind right, 0.2 mi' };
  const radar = { kind: 'patrol', name: 'Radar controller' };
  /* Start is a lamp. It lies in the seat of the speed: press it, the road lights up and your speed stands there */
  const startLamp = L => { const { v, q, land } = L, small = !land && v.h < 760; return { x: v.vx, y: v.base - q.spH / 2 + (land ? -4 : small ? 4 : 0), r: land ? q.spH * .5 + 14 : small ? 54 : 78, small }; };
  const start = (L, id) => { const { v, land } = L, G = startLamp(L), mk = land ? 34 : G.small ? 36 : 44, ws = land ? 24 : G.small ? 26 : 32, w = tw('Harkway', ws, 800), x0 = land ? 48 : v.vx - (mk + 10 + w) / 2, y0 = land ? 34 : G.small ? 46 : 58;
    return (land && x0 + mk + 10 + w > v.vx - L.headW / 2 - 16 ? '' : `<g transform="translate(${f1(x0)} ${y0})">${RW.mark({ size: mk })}</g>${text(x0 + mk + 10, y0 + mk / 2 + ws * .35, ws, 800, 'Harkway')}`) + (land ? '' : RW.drop(G.x, G.y + G.r * .5, G.r * .92, (v.B - G.y) * .98, `url(#${id}s)`, 'opacity=".9"')) + RW.circ(G.x, G.y, G.r * 1.9, `url(#${id}h)`, 'opacity=".95"'); };
  const startKey = (L, id) => { const G = startLamp(L), z = Math.min(sc(L.land ? 26 : G.small ? 32 : 42, L.fs), G.r * 1.62 / (tw('Start', 100, 800) / 100)); return `<radialGradient id="${id}Z"><stop offset="0" style="stop-color:var(--rw-paint)"/><stop offset=".7" style="stop-color:var(--rw-start)"/><stop offset=".9" style="stop-color:var(--rw-lamp)"/><stop offset="1" style="stop-color:var(--rw-lamp-soft)"/></radialGradient><circle cx="${f1(G.x)}" cy="${f1(G.y)}" r="${f1(G.r + 9)}" style="fill:none;stroke:var(--rw-hair);stroke-width:1.6" opacity=".55"/>${RW.circ(G.x, G.y, G.r, `url(#${id}Z)`)}${text(G.x, G.y + z * .35, z, 800, 'Start', 'key-on-ink', mid + ' data-bg="#dfe9f8"')}<circle data-touch="Start" role="button" aria-label="Start listening" cx="${f1(G.x)}" cy="${f1(G.y)}" r="${f1(G.r)}" style="fill:transparent"/>`; };
  const G = RW.STATES = {
    'calm-p': { label: 'Calm', speed: 63, quiet: 'Listening', say: 'Listening. 63 miles per hour' },
    'alert-p': { label: 'Alert: exact spot', speed: 63, alert: cam, say: 'Flock camera ahead, right, 410 feet, getting closer' },
    'nodist-p': { label: 'Direction unknown', speed: 6, alert: { ...radar, form: 'unknown', where: 'Direction unknown' }, say: 'Radar controller. Direction unknown' },
    'faint-p': { label: 'Faint, behind', speed: 58, alert: { form: 'behind', cool: true, kind: 'camera', pre: 'Possible', name: 'Flock battery', where: 'Behind', num: '800', about: 1, unit: 'ft' }, say: 'Possible Flock battery behind, about 800 feet' },
    'beside-p': { label: 'Beside, side unknown', speed: 35, alert: { ...radar, form: 'beside', where: 'Beside you, side unknown', num: '150', about: 1, unit: 'ft' }, say: 'Radar controller beside you, side unknown, about 150 feet' },
    'several-p': { label: 'Several', speed: 47, alert: { ...radar, form: 'ahead', where: 'Ahead', num: '450', about: 1, unit: 'ft', second: behindCam, more: 3 }, say: 'Radar controller ahead, about 450 feet. Also: Flock camera behind right, 0.2 miles, and 3 more' },
    'passed-p': { label: 'Passed', speed: 63, alert: { form: 'passed', kind: 'camera', name: 'Flock camera', where: 'Passed, 300 ft behind' }, say: 'Flock camera passed, 300 feet behind' },
    'last-p': { label: 'Last heard', speed: 47, alert: { ...radar, form: 'last', was: 'ahead', ft: 450, where: 'Last heard 12 s ago' }, say: 'Radar controller, last heard 12 seconds ago. 47 miles per hour' },
    'start-p': { label: 'Starting, no GPS yet', answered: 2, quiet: 'Starting', road: 'Waiting for GPS', say: 'Starting. Waiting for GPS' },
    'gpslost-p': { label: 'GPS lost', speed: 63, old: '12 s ago', head: ['GPS signal lost'], sub: 'Listening', say: 'GPS signal lost. Listening. 63 miles per hour, 12 seconds ago' },
    'deaf-p': { label: 'Bluetooth off', speed: 63, deaf: 1, head: ['Bluetooth is off'], sub: 'Most signals are not heard', say: 'Bluetooth is off. Most signals are not heard' },
    'muted-p': { label: 'This alert muted', speed: 63, alert: { ...cam, muted: 1, help: 'Muted for 5 minutes', short: '5 min', must: 1 }, say: 'Flock camera ahead, right, 410 feet. Muted for 5 minutes' },
    'area-p': { label: 'Area activity', speed: 41, fog: 1, head: ['Police activity', 'nearby'], sub: 'General area only', say: 'Police activity nearby, general area only' },
    'idle-p': { label: 'Parked, not listening', parked: 1, head: ['Not listening'], sub: 'Bluetooth, Wi-Fi and GPS are on', extra: start, keyExtra: startKey, keys: [K.drive, K.map, K.logs, K.setup], say: 'Not listening. Bluetooth, Wi-Fi and GPS are on' },
    'night-p': { label: 'Alert, night setting', night: 1, speed: 63, alert: cam },
    'nightcalm-p': { label: 'Calm, night setting', night: 1, speed: 63, quiet: 'Listening' },
    'lab-p': { label: 'Sentinel R8, LAB', speed: 55, lab: 1, alert: { form: 'ahead', kind: 'r8', name: 'R8 detector', where: 'Ahead', letters: 'Ka', help: '34.712 GHz', strong: 1, must: 1, second: { form: 'ahead', kind: 'patrol', ft: 300, what: 'Radar controller', where: 'Ahead, about 300 ft' } }, say: 'R8 detector, Ka, ahead, 34.712 gigahertz. Also: Radar controller ahead, about 300 feet' },
    'calm-l': { w: 915, h: 412, label: 'Calm, sideways', speed: 63, quiet: 'Listening', road: 'Highway 9 N' },
    'alert-l': { w: 915, h: 412, label: 'Alert, sideways', speed: 63, alert: cam },
    'several-l': { w: 640, h: 360, label: 'Several, all sound off, small phone', speed: 47, muteAll: 1, alert: { ...radar, form: 'ahead', where: 'Ahead', num: '450', about: 1, unit: 'ft', second: behindCam, more: 3 } }
  };
  G['several-l'].say = G['several-p'].say + '. All sound is muted'; G['night-p'].say = G['alert-l'].say = G['alert-p'].say; G['nightcalm-p'].say = G['calm-l'].say = G['calm-p'].say;
  /* fills every <section data-frame="id"> of a page. Drawn again once the font is there, because words are measured */
  RW.fill = () => document.querySelectorAll('[data-frame]').forEach(f => { const s = G[f.dataset.frame]; if (!s) return; f.classList.add('rw'); if (s.night) f.classList.add('night'); f.dataset.size ||= `${s.w || 412}x${s.h || 915}`; f.dataset.label ||= s.label; let e = f.querySelector('.rw-scene'); if (!e) { e = document.createElement('div'); e.className = 'rw-scene'; f.prepend(e); } e.innerHTML = RW.drive(s); RW.test?.(f.dataset.frame, RW.last); });
  RW.ready = Promise.all([500, 600, 700, 800, 900].map(w => document.fonts.load(`${w} 20px Overpass`))).then(() => document.fonts.ready);
  RW.ready.then(() => { window.RW.settled = 1; window.RW.redraw?.(); });
})();
