/* HALO, the static layer: a wide disc of smoked crystal, seen from above and behind the car, with one lamp under the car. Drawn once per screen size
 * and mode into a bitmap (in the app: once into an ImageBitmap at device pixels, kept until size, night or hearing changes). Nothing here knows about alerts.
 *
 * The law of light, the same for every pixel, in linear light:
 *   lamp      sits under the speed; it escapes as a thin ring of light around it and runs outward over the polished ground
 *   step      every range ring is a step up. Ahead of you its face looks at you: one smooth polished face, 5 dp high, with a fine edge light, mirrored in the ground before it.
 *             It turns away to the sides: face and edge run out to nothing. Behind you only the lit edge is seen, and light that spills over it. So ahead and behind differ without a word
 *   road      the one polished strip: it mirrors the lamp near you and the light beyond the edge far away
 *   edge      the last ring (6 mi) is the edge of the disc, the horizon. Light stands behind it where the road goes. The only fine line work: a tick every 10 degrees, longer at 0, 45 and 90 */
window.CRYSTAL = (() => {
  const S = 2, memo = new Map(), MARKS = [100, 300, 1000, 2640, 10560, 31680];
  const step = (a, b, v) => { v = Math.max(0, Math.min(1, (v - a) / (b - a))); return v * v * (3 - 2 * v); }, G = v => Math.exp(-v * v);
  const toS = v => v <= .0031308 ? v * 12.92 : 1.055 * v ** (1 / 2.4) - .055;
  // modes: lamp = power of the light under the car, cut = the steps, pool = light on the ground, road, sky = light beyond the edge
  const MODE = {
    calm: { lamp: 1, cut: 1.22, pool: 1, road: 1, sky: 1.25 }, alert: { lamp: .72, cut: .70, pool: .55, road: .62, sky: .5 },
    dead: { lamp: 0, cut: .30, pool: .04, road: .16, sky: .05, dash: 1 }, off: { lamp: 0, cut: .30, pool: .10, road: .16, sky: .30 },
    nightcalm: { lamp: .22, cut: .17, pool: .15, road: .17, sky: .16, warm: 1 }, night: { lamp: .10, cut: .11, pool: .07, road: .09, sky: .07, warm: 1 },
  };
  const TURN = [0, [60, 98], [56, 92], [46, 76], [36, 62], [28, 54]], RISE = [0, 5.4, 5.2, 5, 4.4, 0];   // from which bearing to which a step turns away; height of its face straight ahead, dp
  // how far outside its ring the bright edge of a step lies, dp: forms.js lays the light of an alert exactly on it
  const crest = (c, b, small) => c < 1 || c > 4 ? 0 : RISE[c] * (small ? .8 : 1) * (.10 + .90 * (1 - step(...TURN[c], Math.abs(b)))) / 2;
  function paint(g, p, mode, o) {                                            // o: y1, fade = end of the road; dash = lane marks [y, y2, width]; labels = boxes the rings are cut for; open = at rest: the light runs on behind the last ring; tick = tone of the bearing ticks
    const key = [g.W, g.H, mode, o.y1, o.open, g.cy, g.rings[3]].join(); if (memo.has(key)) return memo.get(key);
    const { W, H, cx } = g, M = MODE[mode], w = W * S, h = H * S, cv = document.createElement('canvas'); cv.width = w; cv.height = h;
    const cc = cv.getContext('2d'), im = cc.createImageData(w, h), D = im.data, R = MARKS.map(p.R), n = R.length, deg = 180 / Math.PI, r0 = p.r0;
    const near = M.warm ? [1, .50, .19] : [.93, .99, 1], far = M.warm ? [1, .36, .09] : [.30, .62, .94], bg = M.warm ? [.0009, .0005, .0002] : [.0009, .0014, .0020];
    let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647, bright = R.map(r => 1 / (1 + ((r - r0) / (r0 * 1.35)) ** 1.7));
    const cuts = R.map((_, c) => o.labels.find(l => l.ft === MARKS[c])?.cut ?? null);
    for (let j = 0; j < h; j++) { const y = (j + .5) / S; for (let i = 0; i < w; i++) {
      const x = (i + .5) / S, k = (j * w + i) * 4, [r, sb, cb] = p.raw(x, y), rx = p.raw(x + .5, y)[0] - r, ry = p.raw(x, y + .5)[0] - r, px = Math.max(1e-4, Math.hypot(rx, ry) * 2);   // px: units of the disc in one dp here
      const out = (r - r0) / px, front = step(-.08, .30, cb), back = 1 - front, axis = .30 + .70 * Math.abs(cb) ** 2.2, b = Math.atan2(sb, cb) * deg, B = Math.abs(b);
      let v = 0, hot = 0, sky = 0;
      const along = (c, w = .6) => { const q = cuts[c]; if (!q) return 1; const s = r / deg / px; return 1 - step(-w, w, (b - q[0]) * s) * step(w, -w, (b - q[1]) * s); };   // a ring stops clean at the dot of its label, straight across. Nothing next to it gets darker
      if (out > -1) {
        const edge = (r - R[n - 1]) / px, rear = step(.10, -.62, cb), on = r <= R[3] ? 1 : edge < 0 ? Math.max(1 - step(58, 94, B), o.open ? rear : 0) : o.open ? rear : front * Math.exp(-edge / 5);   // outside the last ring behind you the disc has no edge at the sides
        if (edge < 0 || back > .5) {
          // the ground: light of the lamp that runs out over it, and the haze that lies over what is far
          v += M.pool * on * (.085 / (1 + (Math.max(0, out) / 24) ** 1.9) * (.55 + .45 * axis) + .0042 * axis * on * (r < R[3] ? 1 : .6));
          if (edge < 0) sky += on * M.sky * .010 * front * Math.exp(Math.min(0, edge) / 26) * (.4 + .6 * G(b / 46));
          for (let c = 1; c < n - 1; c++) {
            const d = (r - R[c]) / px; if (d < -34 || d > 34) continue; const free = along(c), soft = free === 1 && !cuts[c] ? 1 : along(c, 16);
            const fr = 1 - step(...TURN[c], B), bk = c <= 3 ? step(88, 132, B) : 0, lo = c <= 3 ? .20 * (1 - fr) * (1 - bk) : 0, A = M.cut * (.07 + .93 * bright[c]), a = A * (.55 + .45 * cb) * fr, F = RISE[c] * (g.small ? .8 : 1) * (.10 + .90 * fr);
            const gap = M.dash && Math.cos(b / deg * Math.round(R[c] / 5)) < .1 ? .12 : 1;
            // ahead: the face, its fine bright upper edge, its mirror image in the ground before it
            v += a * free * gap * ((M.dash ? 0 : .21) * step(-F / 2 - .5, -F / 2 + .5, d) * step(F / 2 + .5, F / 2 - .5, d) * (.45 + .55 * (d + F / 2) / F) + .62 * G((d - F / 2) / .52) + .07 * G((d + F / 2) / .6));
            if (d < -F / 2) v += a * soft * (M.dash ? .35 : 1) * .066 * Math.exp((d + F / 2) / 8.5);
            // the ground behind a step lies in its shadow
            if (d > F / 2) v *= 1 - .72 * fr * soft * Math.exp(-(d - F / 2) / 5);
            // behind: only the lit edge, and light that spills over it. At the sides hardly anything
            v += A * (free * (bk * axis + lo) * gap * .42 * G(d / .68) + (d > 0 ? soft * bk * axis * (M.dash ? .02 : .050) * Math.exp(-d / 8) : 0)); if (d < 0) v *= 1 - .55 * bk * soft * Math.exp(d / 4);
          }
          // at rest the ground goes on behind the last ring: light that falls off, without another edge
          const d = (r - R[3]) / px; if (o.open && d > 0 && rear > 0) { const wide = p.half(y); v += M.cut * rear * step(0, 3, d) * (.036 * Math.exp(-d / 30) + .020 * Math.exp(-d / 150)) * (.30 + .70 * G((x - cx) / (wide * 2.6))); }
        } else sky += M.sky * front * (.10 * Math.exp(-edge / 5) + .034 * Math.exp(-edge / 17)) * (.16 * (1 - step(52, 88, B)) + .84 * G(b / 40));    // light beyond the edge of the disc
        hot += M.sky * front * G(edge / .7) * (.10 + .75 * G(b / 32)) * (1 - step(...TURN[5], B)) * along(5);
        // the road
        const half = p.half(y), e = half - Math.abs(x - cx);
        if (y > p.top - .5 && y < o.y1 && e > -2.5) {
          const end = step(o.y1, o.y1 - o.fade, y), inside = step(-.4, .6, e), a = Math.max(0, out), Lr = 1 / (1 + (a / (cb > 0 ? 40 : 78)) ** 1.5), up = cb > 0 ? Math.exp(-(y - p.top) / 20) : 0, cross = .55 + .45 * (1 - ((x - cx) / half) ** 2);
          v = v * (1 - inside * end * .30) + M.road * inside * end * ((.0045 + (cb > 0 ? .085 : .062) * Lr) * cross + .075 * up * M.sky);
          v += M.road * G(e / .75) * end * (.030 + .26 * Lr + .34 * up * M.sky) * (M.dash && Math.sin(y * .5) < 0 ? .15 : 1);
          for (const [q, z, wd] of o.dash) if (y > q - 1 && y < z + 1) hot += M.road * step(wd / 2 + .4, wd / 2 - .4, Math.abs(x - cx)) * step(q - .4, q + .4, y) * step(z + .4, z - .4, y) * (.035 + .50 * Lr + .25 * up) * end;
        }
      }
      // the lamp: a thin ring of light around the speed. Inside, a dark polished stone that catches it at its edge
      const rim = M.lamp * (.70 + .30 * axis), th = 1.15 + .35 * back; let bloom = 0;
      hot += rim * G(out / th) * 1.0; bloom = rim * (out > 0 ? .20 * Math.exp(-out / 3.6) + .055 * Math.exp(-out / 13) : .10 * Math.exp(out / 2.6) + .018 * Math.exp(out / 9) * step(-.2, 1, -cb));
      if (M.dash) hot += .30 * G(out / 1) * (Math.cos(b / deg * 22) < 0 ? 0 : 1);
      const f = Math.min(1, 1 / (1 + (Math.max(0, out) / 46) ** 2)), noise = 1 + .06 * (rnd() - .5), dith = (rnd() + rnd() - 1) * .9;
      for (let c = 0; c < 3; c++) D[k + c] = Math.max(0, Math.min(255, 255 * toS(bg[c] + bloom * (M.warm ? near[c] : [.86, .97, 1][c]) + (v * (near[c] * f + far[c] * (1 - f)) * noise) + sky * (M.warm ? far[c] : [.40, .74, 1][c]) + hot * (M.warm ? near[c] : [.97, 1, 1][c])) + dith));
      D[k + 3] = 255;
    } }
    cc.putImageData(im, 0, 0);
    // bearing ticks on the 6 mi ring, into the disc
    cc.scale(S, S); cc.lineWidth = 1; cc.strokeStyle = o.tick; const r = R[n - 1];
    for (const b of [0, ...[10, 20, 30, 40, 45, 50, 60, 70, 80, 90].flatMap(v => [v, -v])]) {
      if (o.labels.some(q => q.cut && q.ft === 31680 && b > q.cut[0] - 3)) continue;
      const K = p.k(r, b), l = (b % 45 ? 4 : 8) * (g.small ? .8 : 1), [x, y] = p.P(r - 1.6 / K, b), [X, Y] = p.P(r - (1.6 + l) / K, b); if (x > W || x < 0 || o.labels.some(q => x > q.x - 6 && x < q.x + q.w + 6 && y > q.y - 6 && y < q.y + q.h + 6)) continue;
      cc.globalAlpha = (M.dash ? .5 : M.lamp ? 1 : .7) * (b ? 1 - .75 * step(34, 90, Math.abs(b)) : 1); cc.beginPath(); cc.moveTo(x, y); cc.lineTo(X, Y); cc.stroke();
    }
    memo.set(key, cv); return cv;
  }
  return { paint, crest, S };
})();
