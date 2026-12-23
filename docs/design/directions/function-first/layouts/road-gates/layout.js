/* ROAD WITH GATES. One engine, one function per part. SCENES in, SVG out.
 *
 * What the driver asks, in order                     What answers it
 *  1 How many, and is anything behind me?            marks on the road: above the car = ahead, below = behind, at its sides = beside
 *  2 Which one matters?                              the one number of double size, and the one light row
 *  3 Where?                                          height = how far, sideways = which way. Exact: a sign on its own bright line. Rough: a piece of ground
 *  4 How far?                                        the number, standing at that spot; again in the row
 *  5 How sure?                                       ground lit from min to max, both ends numbered on the road; "~"
 *  6 Closer or away?                                 closer = full triangle, away = open hook, steady = two bars; it points where the alert moves on this picture.
 *                                                    The row shows the same mark beside its word, so the picture explains itself
 *  7 What exactly?                                   sign on the road, name in the row
 *  8 My speed / does it hear / will it sound         in the car / the corner under the road / the same corner and the key
 *
 * Not known is drawn as not known:  no direction = a closed band all round the car, one sign, "any direction".
 *                                   no distance  = never on the scale: at the car, on the line of the word "ahead" or "behind"; its marks run along the whole road
 * One scale for all: every doubling of the distance is the same step (d px), ahead, behind and beside, from 100 ft. It never changes.
 * Row order = nearest first; muted and passed ones last; without a distance first. The leader is a highlight, not a place.
 */
(() => {
const FONT = "'Barlow Semi Condensed'";
const DAY   = { bg: '#000', road: '#151515', lit: '#303030', line: '#5e5e5e', sub: '#b4b4b4', end: '#d2d2d2', txt: '#fff', plate: '#e4e4e4', on: '#000', onSub: '#1c1c1c', onOff: '#a8a8a8' };
const NIGHT = { bg: '#000', road: '#0c0c0c', lit: '#282828', line: '#474747', sub: '#9e9e9e', end: '#aeaeae', txt: '#c4c4c4', plate: '#282828', on: '#c4c4c4', onSub: '#c4c4c4', onOff: '#4c4c4c' };

// One grid per size. x0..x1 = the picture, cx = middle of the road, top = 4 mi, d = px per doubling, strip = height of the car
const G = {
  '412x915': { sx: 62, x0: 66, x1: 406, cx: 237, top: 62, d: 30.8, strip: 66, car: 122, near: 101, far: 38, big: 76, one: 104, oneR: 78, num: 36, ico: 36, speed: 54, near2: 27, end: 25,
    cap: { x: 22, r: 402, y: 500, top: 56 }, list: { x: 12, y: 511, w: 388, h: 297 }, keys: { x: 12, y: 816, w: 388, h: 76 } },
  '360x640': { sx: 60, x0: 64, x1: 354, cx: 210, top: 54, d: 22, strip: 46, car: 104, near: 88, far: 34, big: 72, one: 84, oneR: 72, num: 31, ico: 30, speed: 46, near2: 23, end: 21,
    cap: { x: 66, r: 350, y: 362, top: 50 }, list: { x: 12, y: 373, w: 336, h: 187 }, keys: { x: 12, y: 566, w: 336, h: 58 } },
  '915x412': { sx: 174, x0: 180, x1: 524, cx: 357, top: 44, d: 25, strip: 48, car: 112, near: 108, far: 40, big: 72, one: 104, oneR: 80, num: 34, ico: 32, speed: 48, near2: 27, end: 22,
    cap: { x: 543, r: 893, y: 48 }, list: { x: 533, y: 59, w: 370, h: 340 }, keys: { x: 14, y: 36, w: 92, h: 358, col: 1 } },
  '640x360': { sx: 132, x0: 136, x1: 395, cx: 272, top: 46, d: 20.8, strip: 46, car: 100, near: 74, far: 30, big: 72, one: 84, oneR: 72, num: 30, ico: 28, speed: 44, near2: 23, end: 20,
    cap: { x: 410, r: 630, y: 45 }, list: { x: 400, y: 56, w: 232, h: 290 }, keys: { x: 10, y: 32, w: 60, h: 314, col: 1 } },
};
const TOP = 21120, REAR = 2000, L2 = Math.log2;            // ahead to 4 mi, behind to 2,000 ft
for (const g of Object.values(G)) g.y100 = g.top + L2(TOP / 100) * g.d;
const GATES = [[250, '250 ft'], [500, '500 ft'], [1000, '1,000 ft'], [2640, '½ mi'], [5280, '1 mi'], [15840, '3 mi']];

// ---------- small tools
const meter = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); meter.setAttribute('width', 0); meter.setAttribute('height', 0); meter.style.position = 'absolute';
meter.innerHTML = `<text style="font-family:${FONT};font-variant-numeric:tabular-nums"></text>`; document.body.append(meter);
const mt = meter.firstChild, memo = {};
const W = (s, size, wt = 600) => { const k = s + size + '/' + wt; if (memo[k]) return memo[k]; mt.style.fontSize = size + 'px'; mt.style.fontWeight = wt; mt.textContent = s; return memo[k] = mt.getComputedTextLength(); };
const esc = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
const CAP = .7;                                             // height of capitals and figures
const r1 = v => Math.round(v * 10) / 10, clamp = (v, a, b) => Math.min(Math.max(v, a), b);
const T = (x, y, s, size, fill, o = {}) => `<text x="${r1(x)}" y="${r1(y)}" font-size="${size}" font-weight="${o.w || 600}" fill="${fill}"${o.a ? ` text-anchor="${o.a}"` : ''}${o.halo ? ` stroke="${o.halo}" stroke-width="${o.hw || 7}" stroke-linejoin="round" paint-order="stroke"` : ''}${o.alert ? ' data-alert' : ''}>${esc(s)}</text>`;
const icon = (k, x, y, s, fill, mode = 'solid', halo) => `<g data-i="${k}" transform="translate(${r1(x)} ${r1(y)}) scale(${s / 48})" color="${fill}">${halo ? `<g color="${halo}" stroke="${halo}" stroke-width="${8 * 48 / s}" stroke-linejoin="round">${HK.glyph(k, mode)}</g>` : ''}${HK.glyph(k, s < 40 ? mode + '24' : mode)}</g>`;

// The three marks of movement. dir: 1 down, -1 up, 0 = no direction on the picture (both sides point in or out)
const tri = (x, y, s, dir) => `M${r1(x - s / 2)} ${r1(y - dir * s * .4)}h${r1(s)}L${r1(x)} ${r1(y + dir * s * .4)}z`;
const triH = (x, y, s, dir) => `M${r1(x - dir * s * .24)} ${r1(y - s * .42)}v${r1(s * .84)}L${r1(x + dir * s * .24)} ${r1(y)}z`;
const mark = (a, x, y, s, fill, rear, halo) => {
  const t = a.trend, flat = rear == null, dir = (t === 'closer') !== !!rear ? 1 : -1, w = Math.max(2.8, s * .17); let d;
  if (t === 'steady') d = `M${r1(x - s / 2)} ${r1(y - s * .3)}h${r1(s)}v${r1(w)}h${r1(-s)}zM${r1(x - s / 2)} ${r1(y + s * .3 - w)}h${r1(s)}v${r1(w)}h${r1(-s)}z`;
  else if (t === 'closer') d = flat ? triH(x - s * .3, y, s, 1) + triH(x + s * .3, y, s, -1) : a.fastClosing ? tri(x, y - s * .28, s * .85, dir) + tri(x, y + s * .28, s * .85, dir) : tri(x, y, s, dir);
  else { d = flat ? `M${r1(x - s * .2)} ${r1(y - s * .36)}l${r1(-s * .3)} ${r1(s * .36)}l${r1(s * .3)} ${r1(s * .36)}M${r1(x + s * .2)} ${r1(y - s * .36)}l${r1(s * .3)} ${r1(s * .36)}l${r1(-s * .3)} ${r1(s * .36)}` : `M${r1(x - s * .46)} ${r1(y - dir * s * .24)}L${r1(x)} ${r1(y + dir * s * .24)}L${r1(x + s * .46)} ${r1(y - dir * s * .24)}`;
    return (halo ? `<path fill="none" stroke="${halo}" stroke-width="${r1(w + 7)}" d="${d}"/>` : '') + `<path data-m fill="none" stroke="${fill}" stroke-width="${r1(w)}" d="${d}"/>`; }
  return `<path data-m fill="${fill}"${halo ? ` stroke="${halo}" stroke-width="7" stroke-linejoin="round" paint-order="stroke"` : ''} d="${d}"/>`;
};
// Signal strength as every phone shows it: four rising bars, each two steps of the eight
const stairs = (x, y, w, h, n, on, off) => { const gap = Math.max(2, w * .09), b = (w - 3 * gap) / 4; let p = '', q = '';
  for (let k = 0; k < 4; k++) { const H = h * (.4 + .2 * k), X = r1(x + k * (b + gap)), f = clamp(n - 2 * k, 0, 2) / 2, bar = (t, u) => `M${X} ${r1(t)}h${r1(b)}V${r1(u)}h${r1(-b)}z`; if (f > 0) p += bar(y + h - H * f, y + h); if (f < 1) q += bar(y + h - H, y + h - H * f); }
  return (q ? `<path fill="${off}" d="${q}"/>` : '') + (p ? `<path fill="${on}" d="${p}"/>` : ''); };

// ---------- facts -> words
const kindIcon = a => a.memory ? 'memory' : a.kind, certain = a => a.confidence === 'high';
const say = a => { // -> { pre, n, u }
  if (a.noDistance || a.ft == null && !a.say) return null;
  const m = /^(~?)([\d.–]+) ?(ft|mi)$/.exec(a.say); return { pre: m[1], n: m[2].replace(/^\d{4,}$/, v => (+v).toLocaleString('en-US')), u: m[3] };
};
const ft = v => v.toLocaleString('en-US');
const sector = a => a.rel === 'unknown' ? 'unknown' : a.rel === 'beside' ? 'beside' : a.rel.startsWith('behind') ? 'behind' : 'ahead';
const point = a => a.bearing != null && a.bearingUnc <= 15;
const range = a => a.exact ? [a.ft, a.ft] : a.minFt ? [a.minFt, a.maxFt] : null;
const where = a => {
  if (a.rel === 'unknown') return 'Direction unknown';
  if (a.rel === 'beside') return a.sideKnown === false ? 'Left or right' : a.bearing < 0 ? 'On the left' : 'On the right';
  const s = sector(a), b = a.bearing == null ? 0 : s === 'behind' ? (180 - Math.abs(a.bearing)) * Math.sign(a.bearing) : a.bearing;
  const side = /left|right/.exec(a.rel)?.[0] || (Math.abs(b) > 20 ? (b < 0 ? 'left' : 'right') : '');
  return (s === 'ahead' ? 'Ahead' : 'Behind') + (side ? ' ' + side : '');
};
const rearOf = a => ({ ahead: false, behind: true })[sector(a)];   // undefined: no up or down on the picture
const placeTime = a => (a.rel === 'unknown' ? 'Any direction' : where(a)) + (a.etaS ? `, in ${a.etaS} s` : '');
const details = (a, long) => [a.muted && `muted ${a.muted}`, a.passed && 'passed', a.ghz && a.ghz + ' GHz', a.ageMin != null && `${a.ageMin} min ago`, a.onMyRoad && long && 'your road', a.altFt ? `${a.circling ? 'circling ' : ''}${ft(a.altFt)} ft up` : a.circling && 'circling',
  a.memory && 'from memory', a.minFt && !a.coarse && `${ft(a.minFt)}${long ? ' to ' : '–'}${ft(a.maxFt)} ft`].filter(Boolean);

// Row order: nearest first. Without a distance: on top. Muted and passed: at the end. (Live: two rows change places only when one is 20 % nearer for 2 s, and a number on the road keeps its side of the sign until that side is taken.)
const dist = a => a.ft ?? (a.minFt ? Math.sqrt(a.minFt * a.maxFt) : null);
const group = a => a.passed ? 3 : a.muted ? 2 : dist(a) == null ? 0 : 1;
const order = s => s.alerts.map((a, i) => [a, i]).sort(([a, i], [b, j]) => group(a) - group(b) || (dist(a) ?? 0) - (dist(b) ?? 0) || i - j).map(v => v[0]);
const leaderOf = s => s.alerts.find(a => a.id === s.leader) || s.alerts.find(a => !a.muted && !a.passed) || null;

// ---------- the scale
function scale(g) {
  const px = v => Math.max(0, L2(v / 100)) * g.d, far = px(TOP), yb = g.y100 + g.strip;
  const w = p => g.near - (g.near - g.far) * p / far;                                     // half the road at p px from the car
  const k = a => { const m = Math.abs(a), s = Math.sign(a); return s * (m <= 15 ? m / 15 : 1 + (m - 15) / 40 * .65); };  // degrees off the road's line -> road halves
  const y = (v, rear) => rear ? yb + px(Math.min(v, REAR)) : g.y100 - px(Math.min(v, TOP));
  const x = (deg, v, rear) => { const off = rear ? (180 - Math.abs(deg)) * Math.sign(deg || 1) : deg; return g.cx + k(off) * w(px(Math.min(v, rear ? REAR : TOP))); };
  return { px, w, k, x, y, yb, top: g.top, bottom: yb + px(REAR), side: 1.65 };
}

// ---------- parts of the picture
function road(g, c, S, s, bare) {   // bare: nothing has a distance, so there is nothing to measure
  const { cx } = g, pf = S.px(TOP), pr = S.px(REAR), wt = S.w(pf), wr = S.w(pr), n = g.near, o = [], labels = [];   // the labels are drawn last, so that no halo touches them
  const broken = !!s.deaf, off = !!s.parked, edge = off ? c.lit : c.line;
  const trap = `M${cx - n} ${g.y100}L${cx - wt} ${S.top}H${cx + wt}L${cx + n} ${g.y100}zM${cx - n} ${S.yb}L${cx - wr} ${S.bottom}H${cx + wr}L${cx + n} ${S.yb}z`;
  o.push(`<path d="${trap}" fill="${broken ? `url(#hatch-${s.id})` : off ? c.bg : c.road}"/>`);
  const gate = (v, t, rear) => { const y = S.y(v, rear), w = S.w(S.px(v));
    if (!off) o.push(`<path d="M${g.x0} ${r1(y)}H${r1(cx - w)}M${r1(cx + w)} ${r1(y)}H${g.x1}" stroke="${c.lit}" stroke-width="1.5"/>`);
    o.push(`<path d="M${r1(cx - w)} ${r1(y)}H${r1(cx + w)}" stroke="${edge}" stroke-width="2.5"${broken ? ' stroke-dasharray="9 9"' : ''}/>`);
    if (t && !off) labels.push(T(g.sx, y + 6.6, t, 19, c.sub, { a: 'end', w: 500 })); };
  const thin = g.d < 23;
  if (!bare) for (const [v, t] of GATES) { gate(v, thin && v === 250 ? '' : t); if (v <= 1000) gate(v, thin && v === 250 ? '' : t, true); }
  const e = (sg) => `M${cx + sg * n} ${g.y100}L${cx + sg * wt} ${S.top}M${cx + sg * n} ${S.yb}L${cx + sg * wr} ${S.bottom}`;
  o.push(`<path d="${e(-1)}${e(1)}" stroke="${edge}" stroke-width="3" fill="none"${broken ? ' stroke-dasharray="14 12"' : ''}/>`);
  if (!off && !bare) for (const rear of [false, true]) { const on = s.alerts.some(a => !range(a) && rearOf(a) === rear); labels.push(T(g.sx, g.y100 + g.strip * (rear ? .75 : .25) + 6.6, rear ? 'behind' : 'ahead', 19, on ? c.txt : c.sub, { a: 'end', w: on ? 600 : 500 })); }
  return { svg: o.join(''), labels: labels.join('') };
}

const spread = a => { // bearings the alert may lie in
  if (a.bearing != null) return [a.bearing - a.bearingUnc, a.bearing + a.bearingUnc];
  if (/ahead (left|right)/.test(a.rel)) return a.rel.endsWith('left') ? [-82, -7] : [7, 82];
  return [-55, 55]; };

// A rough alert: the ground it may stand on. Two clear ends, same thickness for all
const groundAt = (a, g, S) => { const rg = range(a), rear = sector(a) === 'behind', [b1, b2] = spread(a), k1 = S.k(b1), k2 = S.k(b2); return v => { const w = S.w(S.px(v)); return [g.cx + k1 * w, g.cx + k2 * w, S.y(v, rear)]; }; };
function ground(a, g, c, S, lead, gap) {
  const rg = range(a), col = a.muted || a.passed ? c.line : lead ? c.txt : c.sub, pt = groundAt(a, g, S), n = pt(rg[0]), f = pt(rg[1]);
  const d = `M${r1(n[0])} ${r1(n[2])}L${r1(f[0])} ${r1(f[2])}H${r1(f[1])}L${r1(n[1])} ${r1(n[2])}z`;
  return (gap ? `<path d="${d}" fill="${c.bg}" stroke="${c.bg}" stroke-width="13" stroke-linejoin="round"/>` : '') + `<path d="${d}" fill="${c.lit}"/>`
    + `<path d="M${r1(n[0])} ${r1(n[2])}H${r1(n[1])}M${r1(f[0])} ${r1(f[2])}H${r1(f[1])}" stroke="${col}" stroke-width="3"/>`;
}

// A number with its unit and its mark. Large ones carry the mark above the unit, small ones after it. Muted: a bell with a cross instead
const wtOf = size => size > 60 ? 700 : 600, usz = size => Math.max(19, Math.round(size * .42));
const nW = (q, size) => W(q.pre + q.n, size, wtOf(size)) + 4 + W(q.u, usz(size));
const number = (q, x, y, size, fill, o = {}) => T(x, y, q.pre + q.n, size, fill, { w: wtOf(size), alert: 1, ...o }) + T(x + W(q.pre + q.n, size, wtOf(size)) + 4, y, q.u, usz(size), fill, { alert: 1, ...o });
const mz = size => size > 60 ? Math.min(30, usz(size) * .74) : size < 32 ? 15 : 17, lW = (q, size) => nW(q, size) + (size > 60 ? 0 : 6 + mz(size));
const numberM = (a, q, x, y, size, fill, o, c) => { const s = mz(size), big = size > 60, w1 = W(q.pre + q.n, size, wtOf(size)), wu = W(q.u, usz(size)), dim = a.muted || a.passed, mf = a.trend === 'closer' && !dim ? fill : c.sub;
  const mx = big ? x + w1 + 4 + wu / 2 : x + w1 + 4 + wu + 6 + s / 2, my = big ? y - usz(size) * CAP - 7 - s * .4 : y - size * CAP / 2;
  return (a.muted ? icon('muteone', mx - s / 2 - 1, my - s / 2 - 1, s + 3, fill, 'solid', o.halo) : mark(a, mx, my, s, mf, rearOf(a), o.halo)) + number(q, x, y, size, fill, o); };

const hit = (r, q) => Math.max(0, Math.min(r[2], q[2]) - Math.max(r[0], q[0])) * Math.max(0, Math.min(r[3], q[3]) - Math.max(r[1], q[1]));

// Marks with their numbers. Plan A: every sign stands on its spot, its number next to it. If two would touch (a crowd at one distance),
// plan B: the leader keeps its spot, each other alert that finds no room becomes a dot on its spot, tied to its sign and number in the nearest free place.
// An exact alert inside the leader's lit stretch is always such a dot: nothing but the leader's own number may stand on the leader's ground.
function marks(g, c, S, s, lead, blocked) {
  const all = s.alerts, solo = all.length === 1, I = g.ico, dim = a => a.muted || a.passed, col = a => dim(a) ? c.sub : c.txt, mode = a => dim(a) || !certain(a) ? 'outline' : 'solid';
  const size = a => a === lead ? (solo ? (a.exact ? g.one : g.oneR) : g.big) : g.num;
  const front = all.filter(a => ['ahead', 'behind'].includes(sector(a))), exact = front.filter(a => a.exact && point(a)), rough = front.filter(a => !exact.includes(a) && range(a)), none = front.filter(a => !range(a));
  const floor = [], ring = all.some(a => sector(a) === 'unknown' && range(a));
  // no distance: the marks of its movement run along the whole road, on its side of the car, wherever nothing else stands
  const chain = busy => { const out = []; for (const rear of [false, true]) none.filter(a => rearOf(a) === rear).forEach((a, n) => { const L = S.px(rear ? REAR : TOP), z = a === lead ? 16 : 13;
    for (let p = 12; p < L - 4; p += a === lead ? 21 : 19) for (const sg of [-1, 1]) { const x = g.cx + sg * (S.w(p) + 12 + n * 17), y = rear ? S.yb + p : g.y100 - p; if (busy.some(r => hit([x - z / 2 - 3, y - z / 2 - 1, x + z / 2 + 3, y + z / 2 + 1], r))) continue; out.push(mark(a, x, y, z, a === lead ? c.txt : c.sub, rear)); } }); return out.join(''); };
  for (const a of rough.slice().sort((p, q) => (p === lead) - (q === lead))) floor.push(ground(a, g, c, S, a === lead, ring));
  const slices = v => { const pt = groundAt(v, g, S), [a, b] = range(v); return Array.from({ length: 6 }, (_, i) => { const p = pt(a * (b / a) ** (i / 6)), q = pt(a * (b / a) ** ((i + 1) / 6)); return [Math.min(p[0], q[0]), Math.min(p[2], q[2]), Math.max(p[1], q[1]), Math.max(p[2], q[2])]; }); };
  const lr = lead && rough.includes(lead) ? lead : null, gnd = lr ? slices(lr) : [];
  const spot = a => { const rear = sector(a) === 'behind', q = say(a), z = size(a), w = lW(q, z), h = z * CAP;
    if (exact.includes(a)) return { a, rear, q, z, w, h, x: S.x(a.bearing, a.ft, rear), y: S.y(a.ft, rear), half: S.w(S.px(a.ft)), i: a === lead ? I + (solo ? 16 : 8) : I };
    const rg = range(a), y1 = S.y(rg[0], rear), y2 = S.y(rg[1], rear); return { a, rear, q, z, w, h, rg, span: Math.abs(y1 - y2), lo: Math.max(y1, y2), hi: Math.min(y1, y2), x: g.cx, y: S.y(dist(a), rear), half: S.w(S.px(dist(a))), i: Math.min(a === lead && g.d > 30 ? I + 10 : I, Math.abs(y1 - y2) - 5) }; };
  const signBox = p => [p.x - p.i / 2 - 2, p.y - p.i - 3, p.x + p.i / 2 + 2, p.y + 1];
  const inside = new Set(exact.filter(a => a !== lead && gnd.reduce((t, r) => t + hit(signBox(spot(a)), r), 0) > 60));

  // outlines of the all-round band, so that no label is cut by one
  const rings = all.filter(a => sector(a) === 'unknown' && range(a)).flatMap(a => range(a).flatMap(v => { const p = ringPts(g, S, v), o = []; p.forEach((q, i) => { const n = p[(i + 1) % p.length], m = Math.ceil(Math.hypot(n[0] - q[0], n[1] - q[1]) / 6); for (let k = 0; k <= m; k++) { const x = q[0] + (n[0] - q[0]) * k / m, y = q[1] + (n[1] - q[1]) * k / m; o.push([x - 2, y - 2, x + 2, y + 2]); } }); return o; }));
  const ringCost = r => rings.reduce((t, q) => t + hit(r, q), 0);
  const plan = (B, ord) => {
    const taken = [...blocked], rails = [], signs = [], nums = [], top = [], late = [], told = [], under = []; let clash = 0, strain = 0, self = null; const near = r => told.reduce((t, q) => t + hit(r, q), 0);
    const dots = exact.filter(a => B || inside.has(a)).map(a => { const p = spot(a); return { a, r: [p.x - 9, p.y - 9, p.x + 9, p.y + 9] }; });
    const cost = rs => rs.reduce((t, r) => t + taken.reduce((u, q) => u + hit(r, q), 0) + dots.reduce((u, q) => u + (q.a === self ? 0 : hit(r, q.r)), 0) + (r[0] < (r[3] < S.y(15840) - 7 ? g.keys.col ? g.keys.x + g.keys.w + 8 : 12 : g.x0 - 1) || r[2] > g.x1 + 1 ? 1e4 : 0), 0), put = rs => taken.push(...rs);
    const signAt = p => { const f = col(p.a), l = B ? p.x - p.i / 2 : Math.min(g.cx - p.half, p.x - p.i / 2), r = B ? p.x + p.i / 2 : Math.max(g.cx + p.half, p.x + p.i / 2);
      rails.push([l, p.y - 2, r, p.y + 2]); signs.push([p.y, icon(kindIcon(p.a), p.x - p.i / 2, p.y - p.i - 3, p.i, f, mode(p.a), c.bg) + `<path d="M${r1(l)} ${r1(p.y)}H${r1(r)}" stroke="${f}" stroke-width="3"/>`]); };
    const railCost = r => rails.reduce((t, q) => t + hit(r, q) * 2, 0);
    const beside = p0 => { let best; for (const z of p0.a === lead ? [p0.z] : [p0.z, p0.z - 2, p0.z - 4].filter(v => v >= 27)) { const p = { ...p0, z, w: lW(p0.q, z), h: z * CAP }, [r, k, n] = besideAt(p), v = k * 100 + n * 40 + (p0.z - z) * 6; if (!best || v < best.v) best = { v, r, k, z }; } p0.z = best.z; return [best.r, best.k]; };
    const besideAt = p => { const { x, y, i, w, h } = p, out = x >= g.cx ? 1 : -1, by = y - 7, at = sd => sd > 0 ? [x + i / 2 + 7, by - h, x + i / 2 + 7 + w, by] : [x - i / 2 - 7 - w, by - h, x - i / 2 - 7, by], cl = clamp(x - w / 2, g.x0, g.x1 - w);
      return [[at(out), 0], [at(-out), 1], [[cl, y - i - 9 - h, cl + w, y - i - 9], 2], [[cl, y + 8, cl + w, y + 8 + h], 3]].map(([r, k]) => [r, cost([r]) + railCost(r), k]).sort((u, v) => u[1] - v[1] || u[2] - v[2])[0]; };
    const numAt = (p, r) => told.push(r) && nums.push(numberM(p.a, p.q, r[0], r[3], p.z, col(p.a), { halo: c.bg }, c));
    const roughAt = p => { const { a, q, z, h } = p, big = a === lead, pt = groundAt(a, g, S), wp = W(q.pre, z, wtOf(z)), wn = W(q.n, z, wtOf(z)), tight = h + 7 > p.span; let y = p.y;
      if (tight) y = p.rear ? Math.max(p.lo - 5 - h / 2, S.yb + 5 + h / 2) : Math.min(p.hi + 5 + h / 2, g.y100 - 9 - h / 2);   // too tall for its ground: it leans toward the car, the far end stays clear
      const e1 = pt(p.rg[0]), e2 = pt(p.rg[1]), bl = Math.max(e1[0], e2[0]) + 4, br = Math.min(e1[1], e2[1]) - 4; let best;
      for (const i of big ? [p.i, Math.min(p.i, I), 28].filter(v => !tight || v <= p.span - 7) : [p.i]) { const full = i + 8 + p.w, yi = tight ? clamp((p.lo + p.hi) / 2, p.hi + 4 + i / 2, p.lo - 4 - i / 2) : y, shape = l => { const t = l + i + 8; return [[l, yi - i / 2, l + i, yi + i / 2], [t, y - h * .16, t + wp, y + h * .16], [t + wp, y - h / 2, t + wp + wn, y + h / 2], [t + wp + wn + 4, y - h / 2 + 2, l + full, y + h / 2]]; };
        for (let dx = 0; dx <= 120; dx += 3) for (const sg of dx ? [-1, 1] : [1]) { const l = g.cx - full / 2 + sg * dx, k = cost(shape(l)), v = k * 100 + dx + (p.i - i) * 1.2 + (big ? 2 : .4) * (Math.max(0, bl - l) + Math.max(0, l + full - br)); if (!best || v < best.v) best = { l, i, k, v, shape, yi }; } }
      return { cost: best.k, put: () => { const { l, i, yi } = best, f = col(a); put(best.shape(l)); (big ? top : nums).push(icon(kindIcon(a), l, yi - i / 2, i, f, mode(a)), numberM(a, q, l + i + 8, y + h / 2, z, f, big ? { halo: c.lit, hw: 6 } : {}, c));
        if (big && tight) { const w = p.w, tl = l + i + 8, t = p.rear ? [p.hi - 2, y - h / 2 - 5] : [p.lo + 2, y + h / 2 + 5], y1 = Math.min(...t), y2 = Math.max(...t); if (p.rear ? y - h / 2 < p.hi + 3 : y + h / 2 > p.lo - 3) { top.unshift(`<rect x="${r1(tl - 5)}" y="${r1(y1 - (p.rear ? 0 : 4))}" width="${r1(w + 10)}" height="${r1(y2 - y1 + 4)}" rx="7" fill="${c.lit}"/>`); put([[tl - 5, y1, tl + w + 5, y2]]); } }
        if (big) late.push(() => ends(p, pt, tight ? [l + i + 3, l + i + 13 + p.w] : null)); } }; };
    // The two ends of the leader's stretch carry their own numbers: this is where it may be
    const ends = (p, pt, tab) => { const right = !dots.some(d => d.r[0] > g.cx) || dots.some(d => d.r[0] < g.cx); let keep = 0;
      p.rg.forEach((v, n) => { const e = pt(v), q = { pre: '', n: ft(v), u: 'ft' }, w = nW(q, g.end), h = g.end * CAP, below = (n === 0) !== p.rear, y1 = below ? e[2] + 7 : e[2] - 7 - h; let best;
        for (const sd of [1, -1]) for (const off of [0, 8, 16, 24, 32, 40, -10, -20, -32, -44]) { for (const dy of [0, 3, 6, 9, 12, 15, 18]) { const x = sd > 0 ? e[1] - w + off : e[0] - off, yy = y1 + (below ? dy : -dy), r = [x, yy, x + w, yy + h], fat = [r[0] - 4, r[1] - 1, r[2] + 4, r[3] + 1], k = cost([fat]) + railCost(fat), u = k * 50 + ringCost(fat) * 4 + near([r[0] - 26, r[1] + 1, r[2] + 26, r[3] - 1]) * .25 + Math.abs(off) + dy * 2 + (tab && n === 0 && (sd > 0) !== (e[1] - tab[1] > tab[0] - e[0]) ? 60 : 0) + ((sd > 0) === right ? 0 : 22) + (keep && keep !== sd ? 14 : 0); if (!best || u < best[1]) best = [r, u, sd, k]; } }
        if (best[3] > 60) { window.RG_LOG?.push(`${s.id}: no room for the end ${v}`); strain += 300; return; } keep = best[2]; put([best[0]]); top.push(number(q, best[0][0], best[0][3], g.end, c.end, { halo: ringCost(best[0]) || rings.length && best[0][1] > S.yb + 60 ? c.lit : c.bg })); }); };
    const tie = p => { // a dot on the spot, sign and number in the nearest free place of the picture
      const i = Math.min(p.i, 32), z = Math.min(p.z, 34), w = i + 7 + lW(p.q, z), h = 32, f = col(p.a), rgh = !!p.rg; let best;
      const px = rgh ? null : p.x, y1 = p.rear ? S.yb + 6 : S.top - 20, y2 = p.rear ? S.bottom : g.y100 - h - 2;
      const line = (r, sd) => { const sx = px ?? g.cx + sd * p.half * 1.45, ax = clamp(sx, r[0] + 6, r[2] - 6), ay = p.y > r[3] ? r[3] + 3 : p.y < r[1] ? r[1] - 3 : (r[1] + r[3]) / 2, bx = ay === (r[1] + r[3]) / 2 ? (sx > r[2] ? r[2] + 4 : r[0] - 4) : ax; return [bx, ay, sx, p.y]; };
      const steps = l => { const n = Math.max(2, Math.ceil(Math.hypot(l[2] - l[0], l[3] - l[1]) / 7)); return Array.from({ length: n }, (_, k) => { const t = k / n, x = l[0] + (l[2] - l[0]) * t, y = l[1] + (l[3] - l[1]) * t; return [x - 3, y - 3, x + 3, y + 3]; }); };
      for (let y = y1; y <= y2; y += 3) for (const sd of [-1, 1]) for (const off of [0, 14, 30, 46, 62]) { const x = sd < 0 ? g.x0 + 2 + off : g.x1 - w - 2 - off, r = [x - 3, y - 2, x + w + 3, y + h + 2]; if (cost([r]) || gnd.some(q => hit(r, q) > 0)) continue;
        const box = [x, y, x + w, y + h], l = line(box, sd), v = Math.abs(y + h / 2 - p.y) * .5 + Math.hypot(l[2] - l[0], l[3] - l[1]) + off * .2 + cost(steps(l)) * 2 + (px != null && Math.sign(px - g.cx) !== sd ? 24 : 0); if (!best || v < best[1]) best = [box, v, l]; }
      if (!best) { clash += 1; return; } const [r, v, l] = best, ym = (r[1] + r[3]) / 2, d = `M${r1(l[0])} ${r1(l[1])}L${r1(l[2])} ${r1(l[3])}`; strain += v + cost(steps(l)) * 10; put([[r[0] - 3, r[1] - 2, r[2] + 3, r[3] + 2], ...steps(l)]);
      under.push(`<path d="${d}" stroke="${c.bg}" stroke-width="7"/><path d="${d}" stroke="${f}" stroke-width="2.5"/>`); top.push(`<circle cx="${r1(l[2])}" cy="${r1(l[3])}" r="6" fill="${f}" stroke="${c.bg}" stroke-width="2.5"/>`);
      nums.push(icon(kindIcon(p.a), r[0], r[1] + (h - i) / 2, i, f, mode(p.a), c.bg), numberM(p.a, p.q, r[0] + i + 7, ym + z * CAP / 2, z, f, { halo: c.bg }, c)); };
    if (!B) {
      const ps = exact.filter(a => !inside.has(a)).map(spot); ps.forEach(p => { clash += cost([signBox(p)]) > 40; put([signBox(p)]); signAt(p); });
      for (const a of [...ps.map(p => p.a), ...rough].sort((p, q) => (q === lead) - (p === lead) || !!dim(p) - !!dim(q))) { const p = ps.find(v => v.a === a) || spot(a);
        if (p.rg) { const r = roughAt(p); clash += r.cost > 60; r.put(); } else { const [r, k] = beside(p); clash += k > 60; put([r]); numAt(p, r); } }
      late.splice(0).forEach(f => f()); for (const a of inside) { self = a; tie(spot(a)); }
    } else for (const a of ord) { const p = spot(a); self = a;
        if (p.rg) { const r = roughAt(p); if (a === lead || r.cost < 60) r.put(); else tie(p); continue; }
        const sb = [signBox(p)], free = a === lead || !inside.has(a) && cost(sb) < 40, k = free ? (put(sb), beside(p)) : null; if (k && (k[1] < 40 || a === lead)) { put([k[0]]); signAt(p); numAt(p, k[0]); } else { if (free) taken.pop(); tie(p); } }
    late.forEach(f => f());
    return { clash, strain, taken, svg: [...under, ...signs.sort((p, q) => p[0] - q[0]).map(v => v[1]), ...nums, ...top].join('') }; };
  let P = plan(false);
  if (P.clash) { // a crowd: take the order of placing in which no tie crosses a number (at most 24 tries, only when the set of alerts changes)
    const first = [lead].filter(v => exact.includes(v) || rough.includes(v)), rest = order(s).filter(v => v !== lead && (exact.includes(v) || rough.includes(v))), perms = l => l.length < 2 ? [l] : l.flatMap((v, i) => perms([...l.slice(0, i), ...l.slice(i + 1)]).map(t => [v, ...t]));
    P = perms(rest.slice(0, 4)).map(t => plan(true, [...first, ...t, ...rest.slice(4)])).reduce((a, b) => b.clash * 1e6 + b.strain < a.clash * 1e6 + a.strain ? b : a); }
  return { svg: floor.join('') + chain([...P.taken, ...rough.flatMap(slices)]) + P.svg, taken: P.taken, gnd };
}

// The car's own line. Beside: level with the car, the same steps sideways. Side unknown = both sides, one thing: sign on one, number on the other.
// No distance: on the line of the word "ahead" or "behind", never on the scale
function strip(g, c, S, s, lead) {
  const list = s.alerts.filter(a => sector(a) === 'beside'), none = s.alerts.filter(a => !range(a) && rearOf(a) != null), o = [], h = g.strip / Math.max(1, list.length), e = g.car / 2;
  const nh = (g.strip - (list.length ? 16 : 0)) / 2, x0 = g.x0 + 5, x1 = g.cx - e - 7;
  for (const rear of [false, true]) { let x = x0; const cy = g.y100 + nh * (rear ? 1.5 : .5); none.filter(a => rearOf(a) === rear).forEach(a => {
    const z = Math.min(a === lead ? 40 : 32, Math.floor((nh - 4) / CAP)), i = Math.min(z * .84, 32), f = a.muted ? c.sub : c.txt, w = W(a.name, z, 700); if (x + w > x1 + 2) return;
    if (x + i + 6 + w <= x1 + 2) { o.push(icon(kindIcon(a), x, cy - i / 2, i, f, certain(a) ? 'solid' : 'outline')); x += i + 6; }
    o.push(T(x, cy + z * CAP / 2, a.name, z, f, { w: 700, alert: 1 })); x += w + 10; }); }
  // sign and number in one cell at the side of the car: the number, below it unit and mark
  const cell = (a, xa, xb, y, H, sign, f) => { const q = say(a), sg = sign ? Math.min(g.ico, H - 2) : 0; let i = sg, z = H > 40 ? 34 : g.near2, room; do { room = xb - xa - (i ? i + 6 : 0); z = Math.min(z, H > 40 ? 34 : g.near2); while (z > 19 && W(q.n, z) > room) z--; if (W(q.n, z) <= room || i <= 24) break; i -= 2; } while (1);
    const x = xa + (i ? i + 6 : 0), gp = H > 40 ? 7 : 4, uw = W(q.u, 19), needs = v => W(q.pre + q.n, v) + 4 + uw + 22; if (z * CAP + gp + 13.3 > H + 6) while (z > 19 && x + needs(z) > xb) z--;
    const one = x + needs(z) <= xb + 1, t = one ? z * CAP : z * CAP + gp + 13.3, b = y + (H - t) / 2 + z * CAP, mf = a.trend === 'closer' ? f : c.sub;
    if (i) o.push(icon(kindIcon(a), xa, y + (H - i) / 2, i, f, certain(a) ? 'solid' : 'outline')); const wn = W(q.pre + q.n, z), ux = one ? x + wn + 4 : x, uy = one ? b : b + gp + 13.3;
    o.push(T(x, b, q.pre + q.n, z, f, { alert: 1 }), T(ux, uy, q.u, 19, f, { alert: 1 }), a.muted ? icon('muteone', ux + W(q.u, 19) + 7, uy - 17, 20, f) : mark(a, ux + W(q.u, 19) + 16, uy - 6.8, 16, mf, null)); };
  list.forEach((a, n) => { const y = g.y100 + n * h, f = a.muted ? c.sub : c.txt, rg = range(a), both = a.sideKnown === false, sides = both ? [-1, 1] : [a.bearing < 0 ? -1 : 1], bar = h > 60 ? 9 : 6, yb = y + h - bar - 3, H = yb - y - 4;
    for (const sd of sides) if (rg) { const at = v => clamp(g.cx + sd * (e + 4 + S.px(v)), g.x0, g.x1), x1 = at(rg[0]), x2 = at(rg[1]);
      if (rg[0] !== rg[1]) o.push(`<path d="M${r1(Math.min(x1, x2))} ${r1(yb)}H${r1(Math.max(x1, x2))}v${bar}H${r1(Math.min(x1, x2))}z" fill="${c.line}"/>`); o.push(`<path d="M${r1(x1)} ${r1(yb - 3)}v${bar + 6}M${r1(x2)} ${r1(yb - 3)}v${bar + 6}" stroke="${f}" stroke-width="3"/>`); }
    const L = [g.x0 + 2, g.cx - e - 8], R = [g.cx + e + 8, g.x1 + 3];
    if (both && !none.length) { const i = Math.min(g.ico, H); o.push(icon(kindIcon(a), L[1] - i, y + 2 + (H - i) / 2, i, f, certain(a) ? 'solid' : 'outline')); cell(a, ...R, y + 2, H, false, f); }
    else cell(a, ...(both || sides[0] > 0 ? R : L), y + 2, H, true, f); });
  return o.join('');
}

// Direction unknown: one closed band all round the car, never "ahead". With a distance: from min to max. Without: all there is, its line broken
const loopBox = (g, S) => [g.cx - g.near * 1.45, g.top + 4, g.cx + g.near * 1.45, S.bottom, 34];
const ringPts = (g, S, v) => { const pa = S.px(v), pb = S.px(Math.min(v, REAR)), wa = S.w(pa) * S.side, wb = S.w(pb) * S.side, e = Math.min(g.cx - g.x0 - 3, g.car / 2 + 4 + pa), x = g.cx; return [[x - wa, g.y100 - pa], [x + wa, g.y100 - pa], [x + e, g.y100], [x + e, S.yb], [x + wb, S.yb + pb], [x - wb, S.yb + pb], [x - e, S.yb], [x - e, g.y100]]; };
function unknown(g, c, S, s, lead) {
  const list = s.alerts.filter(a => sector(a) === 'unknown'), o = { under: '', over: '' };
  for (const a of list) { const rg = range(a), big = a === lead, f = big ? c.txt : c.sub;
    if (!rg) { const [x1, y1, x2, y2, r] = loopBox(g, S), p = `<rect x="${x1}" y="${r1(y1)}" width="${x2 - x1}" height="${r1(y2 - y1)}" rx="${r}"`; o.under += `${p} fill="${c.lit}"/>`; o.over += `${p} fill="none" stroke="${f}" stroke-width="5" stroke-dasharray="16 11"/>`; continue; }
    const ring = v => 'M' + ringPts(g, S, v).map(p => p.map(r1).join(' ')).join('L') + 'z';
    o.over += `<path d="${ring(rg[1])}${ring(rg[0])}" fill="${c.lit}" fill-rule="evenodd"/><path d="${ring(rg[1])}${ring(rg[0])}" fill="none" stroke="${f}" stroke-width="3" stroke-linejoin="round"/>`; }
  return o;
}
function unknownLabels(g, c, S, s, lead, taken, gnd) {
  return s.alerts.filter(a => sector(a) === 'unknown').map(a => { const rg = range(a), big = a === lead, f = a.muted ? c.sub : c.txt, q = say(a), md = certain(a) ? 'solid' : 'outline', words = 'any direction', cost = r => [...taken, ...gnd].reduce((t, v) => t + hit(r, v), 0);
    if (!rg) { const [x1, y1, x2, y2] = loopBox(g, S), z = s.alerts.length === 1 ? (g.d > 30 ? 31 : 27) : 25, i = z * 1.3, w = i + 9 + W(words, z), mx = (x1 + x2) / 2; let best; // the title of the frame, set into its line
      for (const [y, k] of [[y1, 0], [y2 - i / 2 - 1, 9]]) for (const dx of [0, -30, 30, -60, 60]) { const r = [mx - w / 2 + dx - 10, y - i / 2, mx + w / 2 + dx + 10, y + i / 2], v = cost(r) * 100 + k + Math.abs(dx) + (r[0] < x1 || r[2] > x2 ? 1e4 : 0); if (!best || v < best[1]) best = [r, v]; }
      const r = best[0], m = Math.max((r[1] + r[3]) / 2, i / 2 + 34 - (g.top < 50 ? 10 : 0)); taken.push(r); return `<rect x="${r1(r[0])}" y="${r1(m - i / 2)}" width="${r1(r[2] - r[0])}" height="${r1(i)}" rx="10" fill="${c.bg}"/>` + icon(kindIcon(a), r[0] + 10, m - i / 2, i, f, md) + T(r[0] + 19 + i, m + z * CAP / 2 - z * .06, words, z, f, { alert: 1 }); }
    const z = big ? g.big : g.d > 30 ? 34 : 30, z2 = big ? Math.max(21, g.end) : g.d > 30 ? 21 : 19, h = z * CAP, gp = z2 * .42, H = h + gp + z2 * .74, i = big ? g.ico + 6 : Math.min(H, g.ico + 4), tw = Math.max(lW(q, z), W(words, z2)), w = i + 9 + tw; let best;
    for (const rear of [false, true]) for (let dy = 0; dy < 110; dy += 3) for (const sg of [-1, 1]) for (const dx of [0, -24, 24, -48, 48]) { const m = S.y(a.ft, rear) + sg * dy, r = [g.cx - w / 2 + dx, m - H / 2, g.cx + w / 2 + dx, m + H / 2], v = cost([r[0] - 4, r[1] - 3, r[2] + 4, r[3] + 3]) * 100 + dy * 2 + Math.abs(dx) + (rear ? 12 : 0) + (r[0] < g.x0 || r[2] > g.x1 || r[1] < 36 || (rear ? r[1] < S.yb + 3 : r[3] > g.y100 - 9) ? 1e6 : 0); if (!best || v < best[1]) best = [r, v]; }
    const r = best[0], b = r[1] + h, x = r[0] + i + 9; taken.push(r); return icon(kindIcon(a), r[0], (r[1] + r[3]) / 2 - i / 2, i, f, md, c.lit) + numberM(a, q, x, b, z, f, { halo: c.lit }, c) + T(x, b + gp + z2 * CAP, words, z2, f, { alert: 1, halo: c.lit }); }).join('');
}

function car(g, c, s) { if (s.mph == null) return `<rect x="${g.cx - g.car / 2}" y="${g.y100}" width="${g.car}" height="${g.strip}" rx="14" fill="none" stroke="${c.lit}" stroke-width="2.5"/>`;
  const v = String(s.mph), a = W(v, g.speed, 700), b = W('mph', 19), x = g.cx - (a + 5 + b) / 2, y = g.y100 + g.strip / 2 + g.speed * CAP / 2;
  return `<path d="M${g.cx - 11} ${g.y100}l11 -8 11 8z" fill="${c.line}"/><rect x="${g.cx - g.car / 2}" y="${g.y100}" width="${g.car}" height="${g.strip}" rx="14" fill="${c.bg}" stroke="${c.line}" stroke-width="2.5"/>` + T(x, y, v, g.speed, c.txt, { w: 700 }) + T(x + a + 5, y, 'mph', 19, c.txt); }

// ---------- the rows
const form = h => h >= 92 ? { z: 30, zN: 56, z2: 24, i: 54, gap: 10, l: 3, st: [36, 20] } : h >= 78 ? { z: 27, zN: 50, z2: 21, i: 46, gap: 9, l: 3, st: [32, 18] } : h >= 57 ? { z: 25, zN: 35, z2: 21, i: 34, gap: 9, l: 2, st: [26, 13] } : { z: 22, zN: 29, z2: 19, i: 26, gap: 7, l: 2, st: [22, 10] };
const trendW = (a, z) => W(a.trend, z) + 8 + z * .8;
function row(a, x, y, w, h, lead, g, c, n, fit) {
  const o = [], L = a === lead && n > 1, dim = a.muted || a.passed, f = L ? c.on : dim ? c.sub : c.txt, f2 = L ? c.onSub : c.sub, q = say(a), P = w < 300 ? 8 : 10, R = x + w - P, A = { alert: 1 }, B = { w: 500, alert: 1 };
  if (L) o.push(`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="10" fill="${c.plate}"/>`);
  const mode = dim || !certain(a) ? 'outline' : 'solid', ic = kindIcon(a), tf = L ? c.on : dim || a.trend !== 'closer' ? c.sub : c.txt, off = L ? c.onOff : c.line, rear = rearOf(a);
  const name = (tx, ty, z) => T(tx, ty, a.name, z, f, A) + (a.muted ? icon('muteone', tx + W(a.name, z) + 8, ty - z * .82, z, f) : '');
  const trend = (rx, by, z) => { const s = z * .8; return mark(a, rx - s / 2, by - z * .33, s, tf, rear) + T(rx - s - 8, by, a.trend, z, tf, { a: 'end', ...A }); };   // word and mark, the same mark as on the road
  const sig = (cx, ty, [sw, sh]) => a.strength ? stairs(cx - sw / 2, ty, sw, sh, a.strength, f, off) : '';
  if (n === 1) { // one alert: words only, its number stands right above
    const nar = w < 300, i = nar ? 44 : 72, z0 = nar ? 28 : w < 380 ? 38 : 40, z2 = nar ? 21 : 28, st = z2 * 1.4, tx = x + P + i + (nar ? 12 : 16), d = details(a, 1), l = []; let z = z0; while (tx + W(a.name, z) + (a.muted ? z + 8 : 0) > x + w && z > 20) z--; const ty = y + 8 + z * CAP;
    o.push(icon(ic, x + P, y + 8, i, f, mode)); l.push([where(a) + (a.exact && !a.circling ? d.map(t => ', ' + t).join('') : '')]); if (!a.exact) l.push([a.noDistance && a.kind !== 'r8' ? 'No distance' : d.join(', ')]); if (a.circling) l.push([d.join(', ')]);
    l.push([a.trend === 'closer' ? 'Closer' + (a.etaS ? `, there in ${a.etaS} s` : '') : a.trend === 'away' ? 'Going away' : 'Steady', (u, v) => mark(a, u + 22, v - z2 * .34, z2 * .76, tf, rear)]);
    if (a.strength) l.push([`Signal ${a.strength} of 8`, (u, v) => stairs(u + 12, v - z2 * .74, z2 * 1.2, z2 * .74, a.strength, f, off)]);
    l.filter(v => v[0]).forEach(([t, m], k) => { const by = ty + st * (k + 1) + 4; o.push(T(tx, by, t, z2, f, B)); if (m) o.push(m(tx + W(t, z2, 500), by)); });
    if (q && rear == null) { const zb = nar ? 48 : 72, k = l.filter(v => v[0]).length; o.push(number(q, tx, ty + st * k + 28 + zb * CAP, zb, f)); }
    o.push(name(tx, ty, z)); return o.join(''); }
  const all = [placeTime(a), ...details(a)], sg = `${a.strength} of 8`;
  // line two: place and time in full light, the rest softer; sheds its last part before it touches anything
  const fit2 = (p, room, z) => { for (let zz = z; zz >= 19; zz--) if (W(p[0], zz, 600) + (p.length > 1 ? W(', ' + p.slice(1).join(', '), zz, 500) : 0) <= room) return zz; return 0; };
  const forms = [all]; { let p = all; const l = p[p.length - 1]; if (/^circling ./.test(l)) forms.push(p = [...p.slice(0, -1), 'circling']); while (p.length > 1) forms.push(p = p.slice(0, -1)); }
  const second = (tx, by, end, z, rx) => { // rx: the movement stands at the end of this line and may shrink a little, too
    for (const p of forms) for (const tz of rx ? [z, 20, 19] : [0]) { const zz = fit2(p, end - tx - (rx ? trendW(a, tz) + 9 : 0), z); if (!zz && p.length > 1) continue; const u = zz || 19;
      return T(tx, by, p[0], u, f, A) + (p.length > 1 ? T(tx + W(p[0], u, 600), by, ', ' + p.slice(1).join(', '), u, f2, B) : '') + (rx ? trend(rx, by, tz) : ''); } };
  if (h < 42) { // one line: sign, name, mark, number. The side stands on the road
    const i = 28, zN = 29, b = y + h / 2 + zN * CAP / 2, nx = R - 24 - (q ? nW(q, zN) : W(sg, 24)); o.push(icon(ic, x + 7, y + (h - i) / 2, i, f, mode), name(x + 7 + i + 8, b, 21), q ? number(q, nx, b, zN, f) : T(nx, b, sg, 24, f, A), mark(a, R - 8, y + h / 2, 17, tf, rear)); return o.join(''); }
  if (w < 300 && h < 76) { const i = 26, zN = 31, y1 = y + (h - zN * CAP - 9 - 15) / 2 + 15, y2 = y1 + 9 + zN * CAP; // narrow and many: two lines
    o.push(icon(ic, x + P, y1 - 20, i, f, mode), name(x + P + i + 9, y1, 21), q ? number(q, x + P, y2, zN, f) : T(x + P, y2, 'signal ' + sg, 24, f, A), trend(R, y2, 21)); return o.join(''); }
  const narrowSteps = (y1, y2, zN) => x + P + 37 + W(a.name, 23) + 12 <= R - 25 ? stairs(R - 25, y1 - 14, 25, 14, a.strength, f, off) : q && x + P + nW(q, zN) + 14 + 25 <= R - trendW(a, 21) - 10 ? stairs(x + P + nW(q, zN) + 14, y2 - 15, 25, 15, a.strength, f, off) : '';
  if (w < 300) { // narrow column: three short lines
    const i = 28, zN = 34, y1 = y + 24, y2 = y1 + 10 + zN * CAP, y3 = y2 + 23;
    o.push(icon(ic, x + P, y1 - 22, i, f, mode), name(x + P + i + 9, y1, 23), a.strength ? narrowSteps(y1, y2, zN) : '', q ? number(q, x + P, y2, zN, f) : T(x + P, y2, a.strength ? 'signal ' + sg : 'no distance', 24, f, A), trend(R, y2, 21), second(x + P, y3, R, 20)); return o.join(''); }
  const M = form(h), zN = Math.min(M.zN, fit), step = M.gap + M.z2 * CAP, big = M.l > 2, first = (big ? M.z : zN) * CAP, tot = first + step * (M.l - 1), b1 = y + (h - tot) / 2 + first - (big ? 0 : 1), bN = big ? b1 + step * 2 : b1, tx = x + P + M.i + (big ? 12 : 9), ig = big ? 5 : 4, ih = M.i + (a.strength ? M.st[1] + ig : 0), iy = y + (h - ih) / 2; let nz = M.z, tz = M.z - 3;
  if (big) while (tx + W(a.name, nz) + (a.muted ? nz + 8 : 0) + 10 + trendW(a, tz) > R && nz > 21) tz > 21 ? tz-- : nz--;
  o.push(icon(ic, x + P, iy, M.i, f, mode), sig(x + P + M.i / 2, iy + M.i + ig, M.st), name(tx, b1, nz));
  if (big) o.push(T(tx, b1 + step, placeTime(a), M.z2, f, A), T(tx, b1 + step * 2, details(a, 1).join(', '), M.z2, f2, B), trend(R, b1, tz));
  else o.push(second(tx, b1 + step, R, M.z2, R));
  if (q) o.push(number(q, R - nW(q, zN), bN, zN, f)); else o.push(T(R, bN, a.strength ? 'signal ' + sg : 'no distance', M.z, f, { a: 'end', ...A }));
  return o.join('');
}

// The one status place: how many, what is hidden, what is wrong. Upright: the free corners under the road, so it costs the rows nothing. Returns what it covers, too
function caption(g, c, S, s) {
  const L = g.list, C = g.cap, y = C.y, n = s.alerts.length, o = [], box = []; if (s.parked) return { svg: '', box };
  const col = !!g.keys.col, yr = col ? y : C.top; let x = C.x, rx = C.r; const add = (l, r, b) => col || box.push([l - 4, b - 21, r + 4, b + 6]);
  if (!n) o.push(T(L.x + 10, L.y + 40, 'Listening', 48, c.txt), T(L.x + 10, L.y + 78, 'No alerts', 28, c.sub, { w: 500 }), s.road ? T(L.x + 10, L.y + 114, s.road, 28, c.sub, { w: 500 }) : '');
  else { const t = `${n} alert${n > 1 ? 's' : ''}`; o.push(T(x, y, t, 23, c.txt, { halo: c.bg })); add(x, x + W(t, 23), y); x += W(t, 23) + 9; }
  const tag = (t, l) => { const w = W(t, 20) + 16, X = l ? x : rx - w, b = l ? y : yr; o.push(`<rect x="${r1(X)}" y="${b - 21}" width="${r1(w)}" height="27" rx="6" fill="${c.plate}"/>`, T(X + w / 2, b - .5, t, 20, c.on, { a: 'middle' })); add(X, X + w, b); if (l) x += w + 9; else rx -= w + 12; };
  // left, after the count: what the count leaves out. Right: the state of the instrument; upright it stands at the top edge
  if (s.hidden?.muted) { const t = `+${s.hidden.muted} muted`, w = W(t, 19, 500); if (col || x + w > g.cx - S.w(S.px(REAR)) + 1) { o.push(T(rx - w, yr, t, 19, c.sub, { w: 500 })); add(rx - w, rx, yr); rx -= w + 12; } else { o.push(T(x, y, t, 19, c.sub, { w: 500, halo: c.bg })); add(x, x + w, y); x += w + 9; } }
  if (s.edition === 'lab') { tag('LAB', true); const t = 'R8 ' + s.r8, w = W(t, 20, 500); o.push(T(rx - w, yr, t, 20, c.sub, { w: 500 })); add(rx - w, rx, yr); rx -= w + 12; }
  if (s.soundOff) tag('Sound off');
  return { svg: o.join(''), box };
}

function rows(g, c, s, lead) {
  const L = g.list, o = []; let { x, y, w, h } = L; if (s.parked) return '';
  if (s.deaf) { const H = 84; o.push(`<rect x="${x}" y="${y}" width="${w}" height="${H}" rx="10" fill="${c.plate}"/>`, icon('bluetoothoff', x + 12, y + 17, 50, c.on), T(x + 76, y + 40, s.deaf.title, 34, c.on, { alert: 1 }), T(x + 76, y + 68, s.deaf.text, 23, c.on, { alert: 1, w: 500 })); y += H + 10; h -= H + 10; }
  const a = order(s), n = a.length; if (!n) return o.join('');
  const H = Math.min(n === 1 ? 200 : w < 300 ? 96 : 104, h / n), M = form(H - 2);
  let fit = 99; for (const v of a) { const q = say(v), free = w - 20 - M.i - 12 - 14 - (M.l > 2 ? Math.max(W(placeTime(v), M.z2), W(details(v, 1).join(', '), M.z2, 500)) : W(v.name, M.z) + (v.muted ? M.z + 8 : 0)); if (q) while (fit > 28 && nW(q, fit) > free) fit--; }
  a.forEach((v, i) => { if (i && v !== lead && a[i - 1] !== lead) o.push(`<path d="M${x + 10} ${r1(y + i * H)}H${x + w - 10}" stroke="${c.lit}" stroke-width="1.5"/>`); o.push(row(v, x, r1(y + i * H + 1), w, r1(H - 2), lead, g, c, n, fit)); });
  return o.join('');
}

// ---------- the keys
function keys(g, c, s, lead) {
  const K = g.keys, o = [], live = !!lead, off = s.soundOff;
  const key = (x, y, w, h, id, body, fill, name) => o.push(`<g data-touch="${name}" aria-label="${name}"><rect x="${r1(x)}" y="${r1(y)}" width="${r1(w)}" height="${r1(h)}" rx="${Math.min(22, h / 3)}" fill="${fill}"/>${body}</g>`);
  const mid = (x, y, w, h, lines, f, z = 21) => lines.map((t, i) => T(x + w / 2, y + h / 2 + z * CAP / 2 + (i - (lines.length - 1) / 2) * z * 1.08, t, z, f, { a: 'middle' })).join('');
  if (s.parked) { const L = g.list; o.push(T(L.x + 10, L.y + 26, 'Not listening', 38, c.txt), T(L.x + 10, L.y + 58, s.text, 21, c.sub, { w: 500 }));
    key(L.x, L.y + 84, L.w, 112, 'start', mid(L.x, L.y + 84, L.w, 112, ['Start'], c.on, 44), c.plate, 'Start');
    const w = (K.w - 16) / 3; ['Map', 'Logs', 'Setup'].forEach((t, i) => key(K.x + i * (w + 8), K.y, w, K.h, t, mid(K.x + i * (w + 8), K.y, w, K.h, [t], c.txt, 24), c.road, t)); return o.join(''); }
  const lab = s.edition === 'lab', lf = live ? c.txt : c.sub, lk = live ? c.lit : c.road, muteAll = off ? ['All', 'muted'] : ['Mute', 'all'];
  // One capsule cut into parts: only its outer corners are round
  const part = (x, y, w, h, r, name, body, fill) => { const [a, b, d, e] = r; o.push(`<g data-touch="${name}" aria-label="${name}"><path d="M${x + a} ${y}h${r1(w - a - b)}a${b} ${b} 0 0 1 ${b} ${b}v${r1(h - b - d)}a${d} ${d} 0 0 1 ${-d} ${d}h${r1(-(w - d - e))}a${e} ${e} 0 0 1 ${-e} ${-e}v${r1(-(h - e - a))}a${a} ${a} 0 0 1 ${a} ${-a}z" fill="${fill}"/>${body}</g>`); };
  const burger = (x, y) => icon('menu', x - 17, y - 17, 34, c.txt), oa = off ? c.on : c.txt, fa = off ? c.plate : c.lit;
  if (K.col) { const h1 = Math.round(K.h * .32), h = r1((K.h - h1 - 12 - 4) / 3), q = 24, i = 38, x = K.x, w = K.w; let y = K.y;
    part(x, y, w, h1, [q, q, q, q], 'Mute this', live ? icon(kindIcon(lead), x + w / 2 - i / 2, y + (h1 - i - 24) / 2, i, lf) + T(x + w / 2, y + (h1 + i + 24) / 2 - 1, w < 80 ? 'Mute' : 'Mute this', 20, lf, { a: 'middle' }) : mid(x, y, w, h1, ['Mute', 'this'], lf), lk); y += h1 + 12;
    part(x, y, w, h, [q, q, 6, 6], 'Mute all', mid(x, y, w, h, muteAll, oa), fa); y += h + 2;
    part(x, y, w, h, [6, 6, 6, 6], 'Map, Logs, Setup', burger(x + w / 2, y + h / 2), c.lit); y += h + 2;
    part(x, y, w, h, [6, 6, q, q], 'Stop', mid(x, y, w, h, ['Stop'], c.txt, 23), c.lit); return o.join(''); }
  const h = K.h, y = K.y, q = Math.round(h * .42), wide = K.w > 350, wa = wide ? 74 : 66, wm = wide ? 62 : 56, ws = wide ? 72 : 64, wt = K.w - wa - wm - ws - 4 - 10; let x = K.x; const i = wide ? 40 : 32, zt = wide ? 24 : 21, ml = live && !(lab && live) ? i + 10 : 0;
  const w1 = lab ? Math.round(wt * .5) - 1 : wt, tx = x + (w1 - ml - W('Mute this', zt)) / 2;
  part(x, y, w1, h, lab ? [q, 6, 6, q] : [q, q, q, q], 'Mute this', lab ? mid(x, y, w1, h, ['Mute', 'this'], lf) : (ml ? icon(kindIcon(lead), tx, y + (h - i) / 2, i, lf) : '') + T(tx + ml, y + h / 2 + zt * CAP / 2, 'Mute this', zt, lf), lk);
  if (lab) part(x + w1 + 2, y, wt - w1 - 2, h, [6, q, q, 6], 'Save signals', mid(x + w1 + 2, y, wt - w1 - 2, h, ['Save', 'signals'], c.txt, 20), c.lit); x += wt + 10;
  part(x, y, wa, h, [q, 6, 6, q], 'Mute all', mid(x, y, wa, h, muteAll, oa), fa); x += wa + 2;
  part(x, y, wm, h, [6, 6, 6, 6], 'Map, Logs, Setup', burger(x + wm / 2, y + h / 2), c.lit); x += wm + 2;
  part(x, y, ws, h, [6, q, q, 6], 'Stop', mid(x, y, ws, h, ['Stop'], c.txt, 23), c.lit);
  return o.join('');
}

function draw(s, el) {
  const g = G[s.size], c = s.night ? NIGHT : DAY, S = scale(g), lead = leaderOf(s), [w, h] = s.size.split('x'), n = s.alerts.length;
  const bare = n > 0 && s.alerts.every(a => sector(a) === 'unknown' && !range(a)), cap = caption(g, c, S, s), u = unknown(g, c, S, s, lead);
  const full = s.alerts.some(a => sector(a) === 'beside' || !range(a) && rearOf(a) != null), blocked = [...cap.box, full ? [g.x0, g.y100 - 4, g.x1, S.yb + 2] : [g.cx - g.car / 2 - 4, g.y100 - 10, g.cx + g.car / 2 + 4, S.yb + 2]];
  const m = marks(g, c, S, s, lead, blocked), way = road(g, c, S, s, bare);
  const parts = [`<defs><pattern id="hatch-${s.id}" width="12" height="12" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect width="12" height="12" fill="${c.bg}"/><rect width="4" height="12" fill="${c.lit}"/></pattern></defs>`,
    u.under, way.svg, u.over, m.svg, way.labels, strip(g, c, S, s, lead), car(g, c, s), unknownLabels(g, c, S, s, lead, m.taken, m.gnd), cap.svg, rows(g, c, s, lead), keys(g, c, s, lead)];
  let e = el.querySelector('svg.rg'); if (!e) { el.insertAdjacentHTML('afterbegin', `<svg class="rg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}"></svg>`); e = el.querySelector('svg.rg'); }
  e.innerHTML = parts.join(''); el.style.setProperty('--kit-sb', c.sub); el.style.setProperty('--kit-nav', c.line);
}
const all = () => SCENES.forEach(s => draw(s, document.querySelector(`[data-frame="${s.id}"]`)));
window.RG = { G, draw, all, order, leaderOf, scale, say };
all(); Promise.all([500, 600, 700].map(w => document.fonts.load(`${w} 20px ${FONT}`))).then(() => { for (const k in memo) delete memo[k]; all(); });
})();
