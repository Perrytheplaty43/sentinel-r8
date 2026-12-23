/* Plates, second version. PLATES.draw(element, scene) draws a whole 412 x 915 screen from the scene's data, nothing is placed by hand.
 * The road is a plate: straight from above, from the car up and out of the screen, with one logarithmic scale beside it.
 * Height is distance, left and right is the side. What is measured ends square, what can be touched has round corners.
 * One big seat holds the one number that counts: the speed while nothing is about, else the distance to the alert. */
window.PLATES = (() => {
  const T = { ground: '#000000', road: '#26272B', scale: '#8A8C92', dim: '#B6B8BD', ink: '#F5F5F7', signal: '#FF6A2B' }, ON = T.ground;
  const FONT = "'Hanken Grotesk'", W = 412, CX = 206, X1 = 24, X2 = 198, X2T = 230, X3 = 388, KEY = 76, KEYS = 818, CAP = .7;
  const TIGHT = -.02, SNUG = -.015, FILLET = 22, ROUND = 20;

  // ---------- words, aligned by their ink and not by their boxes
  const f = n => +n.toFixed(2), pen = Object.assign(document.createElement('canvas'), { width: 320, height: 300 }).getContext('2d', { willReadFrequently: true }), known = new Map();
  const glyph = (c, w) => {                                           // empty strip left and right of the ink and the full width, in em, read from the pixels
    const k = c + w; if (known.has(k)) return known.get(k); pen.font = `${w} 200px ${FONT}, Arial`; const adv = pen.measureText(c).width; pen.clearRect(0, 0, 320, 300); pen.fillText(c, 50, 210);
    const d = pen.getImageData(0, 0, 320, 300).data; let a = 1e9, b = 0; for (let i = 3, n = 0; i < d.length; i += 4, n++) if (d[i] > 100) { const x = n % 320; if (x < a) a = x; if (x > b) b = x; }
    const g = { l: (a - 50) / 200, r: (50 + adv - b - 1) / 200, adv: adv / 200 }; if (document.fonts.check(`${w} 20px ${FONT}`)) known.set(k, g); return g;
  };
  // the font has only figures of equal width, which leaves holes round every 1: close them
  const close = s => /^~?[\d.,–]+$/.test(s) ? [...s].map((c, i, l) => !i ? 0 : (l[i - 1] === '1' ? (/\d|–/.test(c) ? -.085 : -.05) : 0) + (c === '1' && l[i - 1] !== '~' ? -.035 : 0)) : null;
  const ink = (s, z, w = 500, ls = 0) => { pen.font = `${w} 200px ${FONT}, Arial`; pen.fontKerning = 'normal'; const n = [...s].length, k = close(s), adv = pen.measureText(s).width / 200 + ls * (n - 1) + (k ? k.reduce((a, b) => a + b, 0) : 0), l = glyph(s[0], w).l, r = glyph(s.at(-1), w).r; return { l: l * z, w: (adv - l - r) * z }; };
  const css = (z, w, ls) => `font:${w} ${f(z)}px ${FONT},Arial;letter-spacing:${f(ls * z)}px;font-kerning:normal;white-space:pre`;
  const text = (s, x, y, z, w, fill, at = 0, ls = 0) => { const i = ink(s, z, w, ls), k = close(s); return `<text x="${f(x - i.l - i.w * at)}" y="${f(y)}" fill="${fill}"${k?.some(Boolean) ? ` dx="${k.map(v => f(v * z)).join(' ')}"` : ''} style="${css(z, w, ls)}">${s}</text>`; };

  // ---------- shapes
  const Q = r => [r * 1.34, r * .39];                                 // a corner whose curve starts early: length of the curve, distance of its handles
  const plate = (x, y, w, h, r, fill, more = '') => {
    const [p, c] = Q(Math.min(r, w / 2.68, h / 2.68)), X = x + w, Y = y + h;
    return `<path d="M${f(x + p)} ${f(y)}H${f(X - p)}C${f(X - c)} ${f(y)} ${f(X)} ${f(y + c)} ${f(X)} ${f(y + p)}V${f(Y - p)}C${f(X)} ${f(Y - c)} ${f(X - c)} ${f(Y)} ${f(X - p)} ${f(Y)}H${f(x + p)}C${f(x + c)} ${f(Y)} ${f(x)} ${f(Y - c)} ${f(x)} ${f(Y - p)}V${f(y + p)}C${f(x)} ${f(y + c)} ${f(x + c)} ${f(y)} ${f(x + p)} ${f(y)}Z" fill="${fill}" ${more}/>`;
  };
  const tee = (y, Y, top, half, fill) => {                            // the leader's field and the road up to the exact place: one silhouette, soft at the root, square where it is measured
    const [q, d] = Q(FILLET), a = CX - half, b = CX + half;
    return `<path d="M0 ${f(y)}H${f(a - q)}C${f(a - d)} ${f(y)} ${f(a)} ${f(y - d)} ${f(a)} ${f(y - q)}V${f(top)}H${f(b)}V${f(y - q)}C${f(b)} ${f(y - d)} ${f(b + d)} ${f(y)} ${f(b + q)} ${f(y)}H${W}V${f(Y)}H0Z" fill="${fill}"/>`;
  };
  const box = (x, y, w, h, fill, more = '') => `<rect x="${f(x)}" y="${f(y)}" width="${f(w)}" height="${f(h)}" fill="${fill}" ${more}/>`;

  // ---------- signs: one family, solid, 24 grid
  const S = {
    camera: c => `<g fill="${c}"><path fill-rule="evenodd" d="M6.9 2.9 20.9 6.4a1.6 1.6 0 0 1 1.17 1.94l-.98 3.93a1.6 1.6 0 0 1-1.94 1.17l-1.5-.38 1.75-7-1.75-.43-1.75 7L5 9.9a1.6 1.6 0 0 1-1.17-1.94l.98-3.9A1.6 1.6 0 0 1 6.9 2.9z"/><path d="M7.7 12.1 10.6 12.8 9.9 15.9A3 3 0 0 1 7 18.2H4.6V20A1.3 1.3 0 0 1 2 20V13.8A1.3 1.3 0 0 1 4.6 13.8V15.6H6.3A.7.7 0 0 0 7 15.05z"/></g>`,
    patrol: c => `<g transform="scale(.5)" color="${c}">${HK.glyph('patrol', 'solid24')}</g>`,
    router: c => `<g fill="none" stroke="${c}" stroke-width="2.7" stroke-linecap="round"><path d="M2.7 9.5a13.2 13.2 0 0 1 18.6 0M7 13.9a7 7 0 0 1 10 0"/></g><circle cx="12" cy="18.6" r="2.2" fill="${c}"/>`,
    report: c => `<path fill="${c}" fill-rule="evenodd" d="M6 2.6H18A3.8 3.8 0 0 1 21.8 6.4V13.2A3.8 3.8 0 0 1 18 17H12.6L8.2 21.2A.9.9 0 0 1 6.7 20.55V17H6A3.8 3.8 0 0 1 2.2 13.2V6.4A3.8 3.8 0 0 1 6 2.6zM12 5.3A1.2 1.2 0 0 0 10.8 6.5V9.6A1.2 1.2 0 0 0 13.2 9.6V6.5A1.2 1.2 0 0 0 12 5.3zM12 11.9A1.35 1.35 0 1 0 12 14.6 1.35 1.35 0 1 0 12 11.9z"/>`,
    aircraft: c => `<path fill="${c}" fill-rule="evenodd" d="M4.6 2.6H20.4A1.1 1.1 0 0 1 20.4 4.8H13.6V7H15.2A6.8 6.8 0 0 1 22 13.8 2.6 2.6 0 0 1 19.4 16.4H18.6V18.8H20.2A1.1 1.1 0 0 1 20.2 21H9.4A1.1 1.1 0 0 1 9.4 18.8H10.8V16.2C9.6 15.9 8.8 15.2 8.2 14.1L7 12H4V13A1.1 1.1 0 0 1 1.8 13V7.4A1.1 1.1 0 0 1 4 7.4V9H8.2C9 7.8 10 7 11.4 7V4.8H4.6A1.1 1.1 0 0 1 4.6 2.6zM13 16.4V18.8H16.4V16.4zM15.4 9.4V12.9H19.4A4.6 4.6 0 0 0 15.4 9.4z"/>`,
    menu: c => `<path stroke="${c}" stroke-width="2.4" stroke-linecap="round" d="M1.2 6H22.8M1.2 12H22.8M1.2 18H22.8"/>`,
    arrow: c => `<path fill="none" stroke="${c}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" d="M12 21V3.6M4.8 10.6 12 3.4 19.2 10.6"/>`,
    both: c => `<path fill="none" stroke="${c}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" d="M2.4 12H21.6M7.4 6.6 2 12 7.4 17.4M16.6 6.6 22 12 16.6 17.4"/>`,
  };
  const sign = (k, cx, cy, z, c, turn = 0) => `<g transform="translate(${f(cx - z / 2)} ${f(cy - z / 2)}) scale(${f(z / 24)})${turn ? ` rotate(${turn} 12 12)` : ''}">${S[k] ? S[k](c) : `<g transform="scale(.5)" color="${c}">${HK.glyph(k, 'solid24')}</g>`}</g>`;
  const car = (cy, h, c, glass, CX = W / 2) => { const w = h * .54, k = h / 40;    // from above: body, windscreen, rear window
    return plate(CX - w / 2, cy - h / 2, w, h, 6.4 * k, c) + `<path d="M${f(CX - 7.6 * k)} ${f(cy - 5.6 * k)}Q${f(CX)} ${f(cy - 10.6 * k)} ${f(CX + 7.6 * k)} ${f(cy - 5.6 * k)}L${f(CX + 6 * k)} ${f(cy - .2 * k)}H${f(CX - 6 * k)}ZM${f(CX - 6 * k)} ${f(cy + 10 * k)}H${f(CX + 6 * k)}L${f(CX + 7.2 * k)} ${f(cy + 14.4 * k)}H${f(CX - 7.2 * k)}Z" fill="${glass}"/>`; };

  // ---------- what the data says, in words
  const num = n => n.toLocaleString('en-US'), up = s => s[0].toUpperCase() + s.slice(1);
  const say = a => { const m = a.say?.match(/^(~?)([\d.,–]+) (ft|mi)$/); return m ? { pre: m[1], n: /^\d{4}$/.test(m[2]) ? num(+m[2]) : m[2], u: m[3] } : { pre: '', n: a.say ? up(a.say.toLowerCase()) : 'Near', u: a.minFt && !a.maxFt ? `over ${num(a.minFt)} ft` : '' }; };
  const heard = a => a.silentS > 5, sure = a => heard(a) ? `heard ${a.silentS} s ago` : a.minFt && !a.maxFt ? `over ${num(a.minFt)} ft` : a.coarse ? 'rough' : a.ageMin ? a.ageMin + ' min old' : a.exact ? `±${a.errFt} ft` : a.minFt ? `${num(a.minFt)}–${num(a.maxFt)} ft` : 'no distance';
  const way = a => a.rel === 'unknown' ? 'Any side' : a.rel === 'beside' && !a.sideKnown ? 'Either side' : a.rel === 'behind' && a.bearing != null && Math.abs(a.bearing) < 157.5 ? 'Behind ' + (a.bearing > 0 ? 'right' : 'left') : up(a.rel);
  const eta = s => s <= 120 ? `in ${s} s` : `in ${Math.round(s / 60)} min`;
  const change = a => heard(a) ? '' : a.fastClosing ? 'closing fast' : a.etaS ? eta(a.etaS) : a.circling ? 'circling' : a.trend ?? 'steady';
  const name = a => a.name + (a.confidence === 'medium' ? '?' : '');
  const turn = a => a.bearing == null ? (a.rel === 'behind' ? 180 : 0) : Math.abs(a.bearing) < 12 ? 0 : Math.abs(a.bearing) > 168 ? 180 : a.bearing;
  const back = a => a.rel === 'behind', side = a => a.rel === 'beside';

  // ---------- the picture
  const SCALE = [[100, '100 ft'], [300, '300'], [1000, '1,000 ft'], [2640, '½ mi'], [10560, '2 mi'], [31680, '6 mi']], FAR = 31680;
  const dec = ft => Math.log10(Math.max(ft, 100) / 100), tenSeconds = mph => mph * 5280 / 360;

  function picture(scene, lead, o) {
    const { cy, half, d0, k, end, one } = o, A = scene.alerts, out = [], L = CX - half, y = (ft, b) => cy + (b ? 1 : -1) * (d0 + k * dec(ft));
    // sideways: on the road up to 12 degrees, beyond that beside it, the wider the farther out
    const xAt = b => { const s = Math.abs(b), g = Math.sign(b); return CX + g * (s < 12 || s > 168 ? (half - 10) * Math.min(s, 180 - s) / 12 : half + 13 + 88 * (Math.sin(s * Math.PI / 180) - .208) / .792); };
    const isLead = a => a === lead, reach = lead?.exact && !side(lead) ? y(lead.ft, back(lead)) : null;
    // road and scale
    out.push(`<path d="M${L} -2H${CX + half}V${f(end)}H${L}Z" fill="${T.road}"/>`);
    for (const [ft, s] of SCALE) out.push(text(s, X1, Math.round(y(ft)) + 19 * CAP / 2, 19, 500, T.scale));
    const orange = [], edges = [], tick = v => { if (v > end - 3 || edges.some(e => Math.abs(e - v) < 4) || dots.some(q => Math.abs(q.y - v) < 9 && q.x > L && q.x < L + 24)) return ''; const on = orange.some(([a, b]) => v > a && v < b); return box(L, v - 1.25, 12, 2.5, on ? ON : T.scale); }, ticks = () => SCALE.map(([ft]) => tick(Math.round(y(ft))) + tick(Math.round(y(ft, 1)))).join('');
    // the way of the next ten seconds
    const ahead_ = A.filter(a => !a.exact && a.minFt && !back(a) && !side(a)), ends = tenSeconds(scene.mph), stop = ahead_.find(a => ends > a.minFt && ends < a.maxFt), ten = y(stop && isLead(stop) || ahead_.some(a => isLead(a) && ends >= a.maxFt && y(a.maxFt) - y(ends) < 6) ? lead.minFt : ends), nose = cy - o.car / 2 - 8; if (scene.mph > 4 && ten < nose) out.push(box(CX - o.lane / 2, ten, o.lane, nose - ten, T.ink));
    if (!A.length && scene.mph > 4) out.push(text('in 10 s', CX + half + 14, ten + 19 * CAP, 19, 600, T.ink));
    // estimates: a stretch of road from the smallest to the largest distance. The leader's is solid, the others are only outlined
    const dots = A.filter(a => a.exact && !side(a)).map(a => ({ a, x: xAt(a.bearing), y: y(a.ft, back(a)) })), signs = [];
    for (const { a, b } of [...A].reverse().flatMap(a => a.rel === 'unknown' ? [{ a, b: false }, { a, b: true }] : [{ a, b: back(a) }])) {
      if (a.exact || !a.minFt) continue; const c = isLead(a) ? T.signal : T.dim, w = 2.5, how = isLead(a) ? `fill="${c}"` : `fill="none" stroke="${c}" stroke-width="${w}"`, i = isLead(a) ? 0 : w / 2;
      if (side(a)) {                                                  // one thing, side unknown: two places tied together under the car
        const r1 = d0, r2 = d0 + k * dec(a.maxFt), h = o.car * .5, ty = cy + o.car / 2 + 15, how2 = isLead(a) ? how : `fill="none" stroke="${c}" stroke-width="${w}"`, on = a.sideKnown ? [Math.sign(a.bearing) || 1] : [-1, 1]; edges.push(ty - 1);
        for (const m of on) out.push(`<path d="M${f(CX + m * (r1 + i))} ${f(cy - h)}H${f(CX + m * (r2 - i))}V${f(ty)}H${f(CX + m * (r1 + i))}Z" ${how2}/>`);
        if (on.length > 1) { out.push(`<path d="M${CX - r1} ${f(ty - 1.25)}H${CX - 17}M${CX + 17} ${f(ty - 1.25)}H${CX + r1}" stroke="${c}" stroke-width="${w}" fill="none"/>`); out.push(sign(a.kind, CX, ty - 1, 22, isLead(a) ? T.signal : T.ink)); }
        else out.push(sign(a.kind, CX + on[0] * (r1 + r2) / 2, cy, 20, isLead(a) ? ON : T.ink));
        continue;
      }
      const near = Math.min(y(a.minFt, b), end), open = !a.maxFt || y(a.maxFt, b) > end, far = open ? (b ? end : -2) : y(a.maxFt, b); if (near > end - 8) continue; const lo = Math.min(near, far), hi = Math.max(near, far), d = a.fastClosing ? Math.min(14, (hi - lo) / 3) * (b ? -1 : 1) : 0;
      if (isLead(a)) orange.push([lo + 2, hi - 2]); else edges.push(lo, hi);
      if (open) out.push(`<path d="M${L + i} ${f(far)}V${f(near + (b ? i : -i))}H${CX + half - i}V${f(far)}" fill="none" stroke="${c}" stroke-width="${w}"/>`);
      else if (d) out.push(`<path d="M${L} ${f(lo)}L${CX} ${f(lo + d)}L${CX + half} ${f(lo)}V${f(hi - d)}L${CX} ${f(hi)}L${L} ${f(hi - d)}Z" fill="${c}"/>`);
      else out.push(`<rect x="${L + i}" y="${f(lo + i)}" width="${2 * (half - i)}" height="${f(hi - lo - 2 * i)}" ${how}/>`);
      const my = !open ? (lo + hi) / 2 + d / 2 : near + 20, free = !dots.some(q => Math.abs(q.x - CX) < half && Math.abs(q.y - my) < (hi - lo) / 2 + 6);
      if (!isLead(a) && !b) signs.push({ m: -1, y: my, a, c: T.ink });
      else if (free && hi - lo > 20) out.push(sign(a.kind, CX, my, Math.min(isLead(a) ? 28 : 22, hi - lo - 6), isLead(a) ? ON : T.ink));
    }
    // an exact leader: the road itself up to the place. With one alert it grows out of the plate below
    if (reach != null && !(one && !back(lead))) { const from = cy + (back(lead) ? 1 : -1) * (o.car / 2 + 8); out.push(box(L, Math.min(from, reach), 2 * half, Math.abs(reach - from), T.signal)); }
    if (reach != null && one && !back(lead)) out.push(o.tee(reach));
    if (reach != null) orange.push([Math.min(cy, reach), Math.max(cy, reach)]);
    out.push(ticks());
    if (reach != null) { const x = xAt(lead.bearing), m = Math.sign(x - CX); if (Math.abs(x - CX) > half) out.push(box(m > 0 ? CX + half - 1 : x, reach + (back(lead) ? -4 : 0), Math.abs(x - CX) - half + 1, 4, T.signal)); }  // the edge reaches over to a place beside the road
    // exact places: one small dot each, its sign beside it
    for (const { a, x, y: v } of dots) {
      const on = Math.abs(x - CX) < half, hot = on && (A.some(q => isLead(q) && !q.exact && !side(q) && !back(q) === !back(a) && a.ft > q.minFt && a.ft < q.maxFt) || (reach != null && !isLead(a) && back(a) === back(lead) && a.ft < lead.ft));
      const c = hot ? ON : isLead(a) && !on ? T.signal : isLead(a) ? ON : T.ink; out.push(`<circle cx="${f(x)}" cy="${f(v + (isLead(a) && !on ? (back(a) ? -2 : 2) : 0))}" r="${o.dot / 2}" fill="${c}"/>`);
      const m = Math.sign(a.bearing) || 1; signs.push({ m, y: v, x: on ? null : x, a, c: isLead(a) ? T.signal : T.ink });
    }
    for (const m of [-1, 1]) {                                        // signs on one side never touch: they give way by the least that is needed
      const l = signs.filter(s => s.m === m && s.x == null).sort((a, b) => a.y - b.y); for (let n = 0; n < 40; n++) for (let i = 1; i < l.length; i++) { const g = (26 - (l[i].y - l[i - 1].y)) / 2; if (g > 0) { l[i].y += g; l[i - 1].y -= g; } }
    }
    for (const s of signs) { const z = o.sign, out_ = s.x == null ? CX + s.m * (half + 10 + z / 2) : s.m < 0 && s.x - o.dot / 2 - 8 - z < 98 && s.x + o.dot / 2 + 8 + z < L - 4 ? s.x + o.dot / 2 + 8 + z / 2 : s.x + s.m * (o.dot / 2 + 8 + z / 2); out.push(sign(s.a.kind, out_, s.y, z, s.c)); }
    // you
    const hotCar = reach != null && one && !back(lead); out.push(car(cy, o.car, hotCar ? ON : T.ink, hotCar ? T.signal : ON));
    if (A.length) { const z = o.speed, by = cy + z * CAP / 2, mw = ink('mph', 19, 600).w; out.push(text('mph', X3, by, 19, 600, T.dim, 1), text(String(scene.mph), X3 - mw - 6, by, z, 600, T.ink, 1, SNUG)); }
    return out.join('');
  }

  // ---------- rows: the leader is the only plate, the others stand on the ground
  function row(a, y) {
    const n = say(a), b1 = y + 27, b2 = y + 49, i = ink(n.pre + n.n, 38, 600, SNUG), c = heard(a) ? T.dim : T.ink, w1 = way(a) + (change(a) ? ', ' : ''), w2 = change(a);
    return `<g data-alert>` + text(n.pre + n.n, X1, b1, 38, 600, c, 0, SNUG) + (n.u ? text(n.u, X1 + i.w + (n.n.endsWith('1') ? 8 : 6), b1, 19, 600, c) : '')
      + sign(a.kind, X2 + 11, b1 - 19 * CAP / 2, 22, T.dim) + text(name(a), X2T, b1, 19, 600, T.dim)
      + text(w1 + w2, X1, b2, 19, 500, T.dim) + text(sure(a), X2T, b2, 19, 500, T.dim) + '</g>';
  }
  const seat = (n, room = X3 - X1, uz = 28) => { const uw = n.u ? ink(n.u, uz, 600).w + 8 : 0; return (room - uw) / ink(n.pre + n.n, 1000, 600, TIGHT).w * 1000; }; // the size at which number and unit reach from margin to margin
  function leader(a, y, h, z, big, shape) {                           // four corners round one number: what, change / which way, how sure
    const n = say(a), s = big ? 28 : 22, p = big ? 24 : 17, t = y + p + s * CAP, b = y + h - p, base = (t + b - s * CAP + z * CAP) / 2, uz = big ? 28 : 22, i = ink(n.pre + n.n, z, 600, TIGHT), q = big ? 32 : 26;
    return `<g data-alert>` + (shape ?? box(0, y, W, big ? 915 - y : h, T.signal))
      + sign(a.kind, X1 + q / 2 - 1, t - s * CAP / 2, q, ON) + text(name(a), X1 + q + 8, t, s, 600, ON) + text(change(a), X3, t, s, 600, ON, 1)
      + text(n.pre + n.n, X1, base, z, 600, ON, 0, TIGHT) + (n.u ? text(n.u, X1 + i.w + 8, base, uz, 600, ON) : '')
      + (a.rel === 'unknown' ? '' : sign(side(a) ? 'both' : 'arrow', X1 + s * .4, b - s * CAP / 2, s * .86, ON, side(a) ? 0 : turn(a))) + text(way(a), a.rel === 'unknown' ? X1 : X1 + s * .86 + 10, b, s, 600, ON) + text(sure(a), X3, b, s, 600, ON, 1) + '</g>';
  }

  // ---------- keys
  function keys(target, muted, alone) {                               // on the orange field the keys are black, else charcoal
    const key = (x, w, t) => plate(x, KEYS, w, KEY, ROUND, alone ? T.ground : T.road, `data-touch="${t}"`), mid = KEYS + KEY / 2, stop = [320, 84], all = [200, 104], mute = [8, 184];
    return `<rect data-touch="menu" x="336" y="38" width="76" height="76" fill="none"/>` + sign('menu', X3 - 12, 62, 24, T.ink)
      + key(...stop, 'stop') + text('Stop', stop[0] + stop[1] / 2, mid + 19 * CAP / 2, 19, 600, T.ink, .5)
      + (target ? key(...mute, 'mute') + text('Mute', X1, mid - 5, 22, 600, T.ink) + text(target.name, X1, mid + 19, 19, 500, T.dim)
        + key(...all, 'all') + (muted ? text('Mute all', all[0] + 52, mid - 5, 19, 600, T.ink, .5) + text(`+${muted} muted`, all[0] + 52, mid + 19, 19, 500, T.dim, .5) : text('Mute all', all[0] + 52, mid + 19 * CAP / 2, 19, 600, T.ink, .5)) : '');
  }

  function draw(el, scene) {
    const A = scene.alerts, lead = A.find(a => a.id === scene.leader) ?? A[0], n = A.length, out = [], one = n === 1;
    const mid = a => a.ft ?? (a.minFt ? Math.sqrt(a.minFt * (a.maxFt ?? a.minFt * 3)) : null), place = a => back(a) ? -(mid(a) ?? 1) : side(a) || a.rel === 'unknown' ? 0 : (mid(a) ?? 1), list = [...A].sort((a, b) => place(b) - place(a));
    const ahead = list.filter(a => place(a) > 0), rest = list.filter(a => place(a) <= 0), TOP = n > 3 ? 50 : 56; let o, body = '';
    if (!n) {                                                         // calm: the speed has the big seat, the road has the screen
      const v = String(scene.mph ?? 0), z = Math.min(220, 660 / Math.max(2, v.length) * .98), base = 752, i = ink(v, z, 500, TIGHT), cy = base - 220 * CAP - 62;
      o = { cy, half: 42, d0: 54, car: 48, lane: 10, dot: 14, sign: 26, end: cy + 24 + 10 }; o.k = (cy - TOP - o.d0) / dec(FAR);
      body = text(v, X1, base, z, 500, T.ink, 0, TIGHT) + text('mph', X1 + i.w + 8, base, 28, 600, T.dim) + text(scene.parked ? 'Not listening' : scene.soundOff ? 'Sound off' : 'Listening', X1, KEYS + KEY / 2 + 28 * CAP / 2, 28, 600, T.ink);
    } else {
      const ROW = 69, YOU = 44, AIR = 16, num_ = say(lead), fit = num_.n === 'Near' || num_.n === 'Far' ? 128 : seat(num_, X3 - X1, one ? 28 : 22), z = one ? Math.min(240, fit) : Math.min(n > 3 ? 128 : 150, fit), h = one ? 24 * 2 + 28 * CAP * 2 + 26 * 2 + z * CAP : 17 * 2 + 22 * CAP * 2 + 13 * 2 + z * CAP;
      const bottom = KEYS - 8; let y = bottom, shape = null; const at = new Map();
      if (rest.length && rest.at(-1) !== lead) y = KEYS - 1;
      for (const a of [...rest].reverse()) { if (a === lead && a !== rest.at(-1)) y -= AIR; y -= a === lead ? h : ROW; at.set(a, y); }
      if (rest.length && ahead.length) { y -= YOU; body += car(y + 22, 26, T.ink, ON, X2 + 11) + text('You', X2T, y + 22 + 19 * CAP / 2, 19, 600, T.ink); }
      if (!rest.length && ahead.at(-1) !== lead) y = KEYS - 1;
      for (const a of [...ahead].reverse()) { if (a === lead && a !== ahead.at(-1)) y -= AIR; y -= a === lead ? h : ROW; at.set(a, y); }
      const P = y - (one ? 0 : list[0] === lead ? 14 : 18), behind = Math.max(0, ...rest.filter(back).map(a => dec(a.maxFt ?? (a.minFt && !a.ft ? a.minFt * 3 : a.ft)))), low = rest.some(back);
      o = one ? { half: 42, d0: 54, car: 44, lane: 10, dot: 14, sign: 30, speed: 64 } : { half: n > 3 ? 34 : 38, d0: n > 3 ? 34 : 42, car: n > 3 ? 36 : 40, lane: 8, dot: 12, sign: 22, speed: n > 3 ? 38 : 64 };
      const tail = low ? o.d0 + 8 : rest.some(side) ? o.car / 2 + 30 : o.car / 2 + 10;
      o.k = (P - TOP - o.d0 - tail) / (dec(FAR) + (low ? behind : 0)); o.cy = TOP + o.d0 + o.k * dec(FAR); o.end = P; o.one = one;
      o.tee = reach => tee(at.get(lead), 915, reach, o.half, T.signal);
      const joined = one && lead.exact && ahead.length;
      for (const a of list) body += a === lead ? leader(a, at.get(a), h, z, one, joined ? '' : null) : row(a, at.get(a));
    }
    el.parentElement?.style.setProperty('--kit-nav', one ? T.ground : '#c9ced2');
    el.innerHTML = `<svg width="${W}" height="915" viewBox="0 0 ${W} 915" style="display:block;background:${T.ground}">${picture(scene, lead, o)}${body}${keys(lead, scene.hidden?.muted, one)}</svg>`;
  }
  return { draw, T };
})();
