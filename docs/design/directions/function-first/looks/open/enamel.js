/* ENAMEL: the one material of this look, as finished pictures.
 *
 * A dial of deep green enamel over a brushed ground. The strokes leave your car, so they run along the bearings; the enamel lies in terraces,
 * one step at every distance of the scale (300 ft, 1,000 ft, 1/2, 2, 6 mi), each a tenth darker than the one inside it. Near is high and lit,
 * far is low and dark. One lamp stands at 11 o'clock: brushed ground answers it with one broad bow-tie of light, not with a ring all round.
 *
 * The same dial is painted four times, in the same place, with the same strokes and steps:
 *   rest    green: the whole screen, with the polished road and its paint
 *   step    green and evenly lit: the rows, the keys
 *   lit     sign yellow: what acts on you now is a WINDOW into this picture (the slab with its tag, the leader's panel)
 *   hot     the same turned to orange: something closes fast
 * So an alert puts nothing on top of the dial: the enamel itself turns yellow where the thing can be.
 *
 *   ENAMEL.get({ g, p, night, dead, open, words }) -> { rest(), step(), lit(), hot() }, each a blob url in the size of the screen
 *   open = calm: the road runs on to the keys. words = [y, y] of the calm text: the paint of the road gives way to it
 * Every picture is painted once per size, day or night, heard or not, calm or not, and then only shown (Compose: ImageBitmap, clipPath, drawImage). */
window.ENAMEL = (() => {
  const S = 2, TAU = Math.PI * 2, clamp = (v, a, b) => v < a ? a : v > b ? b : v, ease = t => t * t * (3 - 2 * t), step = (a, b, v) => ease(clamp((v - a) / (b - a), 0, 1));
  const SIZE = 1 << 16, dust = new Float32Array(SIZE); { let s = 9301; for (let i = 0; i < SIZE; i++) { s = (s * 48271) % 2147483647; dust[i] = s / 2147483647; } }
  // noise over (turn, radius): n strokes in a full turn, each about len dp long. Closed at the full turn
  const ray = (turn, r, n, len, seed) => {
    const u = turn * n, i = Math.floor(u), f = ease(u - i), v = r / len + dust[(i % n) * 7 + seed & SIZE - 1] * 3, j = Math.floor(v), e = ease(v - j), at = (a, b) => dust[(a % n) * 131 + b * 7919 + seed & SIZE - 1];
    return ((at(i, j) * (1 - f) + at(i + 1, j) * f) * (1 - e) + (at(i, j + 1) * (1 - f) + at(i + 1, j + 1) * f) * e) - .5;
  };
  const hex = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16)), LUT = 2048;
  const ramp = list => { const o = new Float32Array((LUT + 1) * 3); for (let i = 0; i <= LUT; i++) { const v = i / LUT; let k = 0; while (k < list.length - 2 && v > list[k + 1][0]) k++; const [a, A] = list[k], [b, B] = list[k + 1], t = clamp((v - a) / (b - a), 0, 1), P = hex(A), Q = hex(B); for (let q = 0; q < 3; q++) o[i * 3 + q] = P[q] + (Q[q] - P[q]) * t; } return o; };

  // from no light to a full ray. The rays end at #4fb883: the only lighter green on the dial is the lip of a terrace, and that is drawn live (F.rings)
  const TONE = {
    rest: ramp([[0, '#000302'], [.1, '#010c07'], [.24, '#021f14'], [.42, '#033a26'], [.6, '#075b3a'], [.8, '#178355'], [1, '#4fb883']]),
    restNight: ramp([[0, '#010201'], [.24, '#020604'], [.5, '#040c07'], [.8, '#0a1a10'], [1, '#13271a']]),
    deaf: ramp([[0, '#010302'], [.3, '#04100c'], [.6, '#0b1f18'], [1, '#2c463b']]),
    lit: ramp([[0, '#2e2200'], [.25, '#8a6700'], [.5, '#e2aa02'], [.72, '#fdc10c'], [.88, '#ffd63e'], [1, '#fff0a8']]),
    litNight: ramp([[0, '#080500'], [.3, '#140d02'], [.6, '#2a1c04'], [.8, '#46300a'], [1, '#8a6214']]),
    hot: ramp([[0, '#331000'], [.25, '#a84406'], [.5, '#fc8620'], [.72, '#ff9738'], [.88, '#ffac5a'], [1, '#ffdfb4']]),
    hotNight: ramp([[0, '#090300'], [.3, '#1b0b02'], [.6, '#3a1804'], [.8, '#5c280a'], [1, '#9a4818']]),
  };
  // the polished road: colour under the boss, colour at your feet
  const ROAD = { day: ['#052a1d', '#010f0a'], night: ['#030806', '#010302'], deaf: ['#08140f', '#010302'] };
  const LIGHT = -35, turnTo = (b, a) => Math.abs(((b - a + 540) % 360) - 180);   // the light stands at 11 o'clock; b in degrees, angle to it

  function paint(kind, { g, p, night, dead, open, words }) {
    const { W, H, cx, cy, r0 } = g, w = W * S, h = H * S, cv = document.createElement('canvas'); cv.width = w; cv.height = h;
    const ctx = cv.getContext('2d'), im = ctx.createImageData(w, h), D = im.data, up = kind === 'step', lit = !up && kind !== 'rest', T = TONE[lit ? kind + (night ? 'Night' : '') : night ? 'restNight' : dead ? 'deaf' : 'rest'];
    const wide = W > H, top = p.top, foot = wide ? H + 40 : g.keys.y - 6, far = p.R(31680);
    // terraces: one per distance of the scale, and three more without a name that carry the calm dial down to the keys
    const R = [300, 1000, 2640, 10560, 31680].map(p.R).concat([1.32, 1.80, 2.5].map(k => far * k)), last = R.length - 1;
    const level = i => 1.07 * Math.pow(.915, i), named = i => i < 5 ? 1 : .55;
    const [near, deep] = ROAD[night ? 'night' : dead ? 'deaf' : 'day'].map(hex), cream = hex(night ? '#a8905c' : '#fff3d6');
    let k = 0, q = 0;
    for (let Y = 0; Y < h; Y++) {
      const y = (Y + .5) / S, dy = y - cy, half = y > top ? p.half(y) : 0;
      const onRoad = lit || up || y < top ? 0 : step(top - 2, top + 30, y) * (open ? 1 - step(foot - 26, foot, y) : 1 - step(g.view[3] - 60, g.view[3] - 6, y));
      for (let X = 0; X < w; X++, k += 4) {
        const x = (X + .5) / S, dx = x - cx, r = Math.hypot(dx, dy) || .01, turn = (Math.atan2(dx, -dy) / TAU + 1) % 1, b = turn * 360;
        // brushing: a stroke is never finer than 1.5 dp at the 300 ft terrace; finer ones join only where the rays have spread
        const s = ray(turn, r, 300, 210, 11) * .62 + ray(turn, r, 110, 330, 5003) * .42 + ray(turn, r, 600, 240, 977) * .5 * step(110, 190, r) + ray(turn, r, 1200, 260, 3301) * .45 * step(230, 340, r);
        // light: one broad bow-tie through the dial, as brushed metal under a lamp has it. 11 o'clock, and weaker at 5 o'clock
        const a1 = turnTo(b, LIGHT), a2 = turnTo(b, LIGHT + 180), tie = Math.exp(-a1 * a1 / 1150) + .6 * Math.exp(-a2 * a2 / 1150), wash = .5 + .5 * Math.cos(a1 * Math.PI / 90);
        let v;
        if (lit) v = .60 - r * .00010 + .17 * tie + .05 * wash + s * .19 * Math.min(1, r / 60) + (kind === 'hot' ? .03 : 0);
        else if (up) v = (night ? .40 : .44) + .10 * tie * Math.exp(-r / 900) + .04 * wash + s * .19;
        else v = (.54 * Math.exp(-r / (wide ? 260 : 210)) + (open || wide ? .48 : .30) * Math.exp(-r / (open ? 1100 : 900))) * (.66 + .46 * tie + .07 * wash) * (1 + s * (.36 + .16 * tie)) + .015;
        if (kind === 'rest') { const q = (Math.min(b, 360 - b) - 80) / 24; v *= 1 - .2 * Math.exp(-q * q); }   // where the scale stands, on either side, the enamel is a little deeper: its letters keep 7:1
        if (kind === 'rest' && v > .46) v = .46 + (v - .46) * .55;           // a soft shoulder: the lamp never burns the enamel out
        const n = (dust[q = q + 1 & SIZE - 1] + dust[q * 3 + 77 & SIZE - 1] - 1) * (night ? 1.1 : 1.6);
        if (up) { const c = (clamp(v, 0, 1) * LUT | 0) * 3; D[k] = T[c] + n; D[k + 1] = T[c + 1] + n; D[k + 2] = T[c + 2] + n; D[k + 3] = 255; continue; }
        let i = 0; while (i <= last && r > R[i]) i++;
        if (!lit) { v *= level(i); const e = Math.abs(dx) / (wide ? W * .72 : cx); v *= 1 - .24 * e * e * e; }
        // a terrace: its edge catches a little light, its shadow lies 5 dp soft on the step below, longer on the side away from the lamp
        for (let j = Math.max(0, i - 1); j <= Math.min(last, i); j++) {
          if (lit && j > 4) continue; const d = r - R[j];
          if (d >= 0) v *= 1 - (lit ? .10 : .50 * named(j)) * Math.exp(-d / (3.6 + 2.6 * (a1 / 180)));
          else v *= 1 + (lit ? .05 : .13 * named(j)) * Math.exp(d / 5);
        }
        { const e = Math.hypot(dx, dy - 5) - r0; if (r > r0 - 2 && e > -8) v *= 1 - (lit ? .30 : .60) * Math.exp(-Math.max(0, e) / 7); }   // the shadow of the boss
        const c = (clamp(v, 0, 1) * LUT | 0) * 3; let P = T[c], Q = T[c + 1], Z = T[c + 2];
        // the road: polished, not engraved. Dark lacquer with a soft sheen of the lit dial in it, brushed along its length, a glow inside each edge
        const e = half - Math.abs(dx), road = onRoad * step(-.5, .5, e);
        if (road) {
          const t = Math.pow(clamp((y - cy) / ((open ? foot : g.view[3]) - cy), 0, 1), .7), u = dx / half, back = clamp((cy - y) / (cy - top), 0, 1), grain = ray((u + 1) * .5, y * .35, 46, 90, 1723) + .7 * ray((u + 1) * .5, y * .35, 17, 160, 407);
          const sheen = night ? .25 : 1, bossLight = Math.exp(-Math.max(0, y - cy - r0) / 85) * Math.exp(-u * u / .34) * (y > cy ? 1 : .55), ray_ = .10 * (T === TONE.deaf ? 0 : 1) * Math.exp(-Math.abs(dy) / 200) * (.6 + s) * (1 + u * u);
          const m = 1 - t * .35 + .22 * grain - .35 * back, glow = .15 * Math.exp(-(e * e) / 60) * edge(y, { top, cy, foot: open ? foot : g.view[3], open, words, night }) * (dead ? 0 : 1);
          for (let z = 0, A = [P, Q, Z]; z < 3; z++) { let o = (near[z] + (deep[z] - near[z]) * t) * m; o += (T[(.95 * LUT | 0) * 3 + z] * .20 * bossLight + cream[z] * .02 * bossLight + T[(.72 * LUT | 0) * 3 + z] * ray_ * 1.5) * sheen; o += cream[z] * glow * .62; A[z] += (o - A[z]) * road; if (z === 2) [P, Q, Z] = A; }
        }
        D[k] = P + n; D[k + 1] = Q + n; D[k + 2] = Z + n; D[k + 3] = 255;
      }
    }
    ctx.putImageData(im, 0, 0); ctx.scale(S, S);
    if (kind === 'rest' && !dead) lines(ctx, cream, { g, p, night, open, foot: open ? foot : g.view[3], words });
    return cv;
  }

  // how bright the painted edge of the road is at height y: faint far ahead, full beside you, gone before the keys. Where the one word of the calm screen stands it gives way
  const edge = (y, { top, cy, foot, open, words, night }) => {
    if (night && open) return step(foot - (foot - cy) * .42, foot - (foot - cy) * .22, y) * (1 - step(foot - 40, foot - 4, y));   // night at rest: only the near part of the road is lit
    const t = clamp((y - top) / (cy - top), 0, 1); return (.10 + .80 * t * t) * (1 - step(foot - (open ? 60 : 90), foot - 4, y)) * (words ? 1 - step(words[0] - 44, words[0], y) * (1 - step(words[1], words[1] + 44, y)) : 1);
  };
  // the paint: edges as wedges, half a dp far ahead and 2.5 dp at your feet; lane marks that widen and brighten towards you
  function lines(ctx, cream, o) {
    const { g, p, night, foot, words } = o, x = g.cx, y0 = p.top, rgb = cream.join(), all = { top: y0, cy: g.cy, ...o }, thick = y => .5 + 2 * Math.pow(clamp((y - y0) / (Math.max(foot, g.keys.y ?? 0) - y0), 0, 1), .8);
    for (let y = y0; y < foot; y += .5) { const k = edge(y, all) * (night ? .8 : 1), b = p.half(y), w = thick(y); if (k < .004) continue; ctx.fillStyle = `rgba(${rgb},${k})`; for (const s of [-1, 1]) ctx.fillRect(s < 0 ? x - b : x + b - w, y, w, .5); }
    if (night && o.open) return;
    for (let y = y0 + 6, len = 4; y + len < foot - 14; y += len * 2.5, len *= 1.17) {
      const e = y + len, near = Math.pow((e - y0) / (foot - y0), .75), w = v => (.35 + 2.3 * Math.pow((v - y0) / (foot - y0), .9)) * (o.open ? 1 : .7);
      if (e > g.cy - g.r0 - 5 && y < g.cy + g.r0 + 12 || words && e > words[0] - 14 && y < words[1] + 14) continue;
      ctx.fillStyle = `rgba(${rgb},${(.10 + .62 * near) * (o.open ? 1 : 1 - step(foot - 60, foot - 6, e))})`; ctx.beginPath(); ctx.moveTo(x - w(y), y); ctx.lineTo(x + w(y), y); ctx.lineTo(x + w(e), e); ctx.lineTo(x - w(e), e); ctx.fill();
    }
  }

  const cache = new Map(), wait = [];
  function get(o) {
    const key = [o.g.W, o.g.H, !!o.night, !!o.dead, !!o.open].join();
    const of = kind => { const k = `${key},${kind}`; if (!cache.has(k)) {
      const u = paint(kind, o).toDataURL('image/webp', .97), bin = atob(u.slice(u.indexOf(',') + 1)), a = new Uint8Array(bin.length); for (let i = 0; i < a.length; i++) a[i] = bin.charCodeAt(i);
      const url = URL.createObjectURL(new Blob([a], { type: 'image/webp' })), img = new Image(); img.src = url; wait.push(img.decode()); cache.set(k, url); img.keep = 1; (ENAMEL.keep ??= []).push(img); }
      return cache.get(k); };
    return { rest: () => of('rest'), step: () => of('step'), lit: () => of('lit'), hot: () => of('hot') };
  }
  return { get, paint, settled: () => Promise.all(wait) };
})();
