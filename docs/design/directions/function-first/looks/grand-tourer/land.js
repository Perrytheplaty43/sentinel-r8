/* THE LAND: the static picture behind everything, painted once per screen size, edition, day or night, and reach of the light.
 *
 * The body of the car and the land it drives through are one surface. Every step of the scale (6 mi, 2 mi, ½ mi, 1,000, 300, 100 ft) is a crease:
 * it leaves the road exactly at its height there and sweeps over the land as a ridge. No two ridges are alike: low swells, one long hill, one high ridge
 * far out at the right that hides two others. Two lights only:
 *   the last light of the day, behind the horizon: cool, it catches a crest where it turns to the light, never all of it, and turns to haze far away
 *   the headlights of the car: warm, two cones with a hot core. THEY REACH AS FAR AS THE CAR DRIVES IN 10 SECONDS and fade out there.
 * On the lit slopes, and only there, fine contour lines as on a chart.
 * As soon as an alert is on the screen the sky steps back (busy): the light belongs to the alert, and the counts stand on dark.
 * What lies behind the car gets no headlight, only a trace of the sky. So ahead and behind differ without a word.
 *
 * LAND.paint(canvas, C)     C = the frame of hud.js (road, size, night, scene). Returns at once when the picture is already right.
 * In the app: one bitmap for the land, one for the light (drawn with BlendMode.Plus, cut off by a gradient at the reach). Nothing here runs per frame.
 */
window.LAND = (() => {
  const clamp = (v, a, b) => v < a ? a : v > b ? b : v, st = (a, b, x) => { x = clamp((x - a) / (b - a), 0, 1); return x * x * (3 - 2 * x); };
  const enc = new Uint8ClampedArray(4096); for (let i = 0; i < 4096; i++) { const v = i / 4095; enc[i] = 255 * (v <= .0031308 ? 12.92 * v : 1.055 * v ** (1 / 2.4) - .055) + .5; }
  const pics = new Map();

  /* The creases: from the farthest to the nearest, then those behind the car. y = height at the road; z = 1 far, 0 near.
     hills = [[where 0..1 across the land, how high as a share of the way from the car to the horizon, width to the left, width to the right], ...]
     sun = where on it the light of the sky falls, and how wide */
  const AHEAD = [
    { ft: 50688, z: 1.05, hills: [], sun: [.42, .5] },
    { ft: 31680, z: 1, hills: [[.30, .018, .16, .20], [.66, -.012, .2, .2]], sun: [.36, .30] },
    { ft: 10560, z: .82, hills: [[.44, .112, .25, .36], [.18, .020, .10, .16]], sun: [.34, .24] },
    { ft: 2640, z: .58, hills: [[1.0, .372, .37, .5], [.38, .040, .16, .2]], sun: [.72, .22] },
    { ft: 1000, z: .40, hills: [[.24, .050, .13, .30], [.95, .030, .25, .3]], sun: [.22, .20] },
    { ft: 300, z: .20, hills: [[.74, .185, .33, .42], [.40, .040, .14, .2]], sun: [.50, .22] },
    { ft: 100, z: .06, hills: [[.30, .050, .16, .30], [1.0, -.045, .4, .3]], sun: [.24, .20] },
  ], BEHIND = [
    { ft: 100, z: .10, hills: [[.8, -.060, .5, .5]], sun: [.16, .26] }, { ft: 300, z: .23, hills: [[.42, .022, .2, .24], [1.0, -.06, .3, .3]], sun: [.36, .22] },
    { ft: 1000, z: .36, hills: [[.75, -.05, .4, .5]], sun: [.12, .22] }, { ft: 2640, z: .49, hills: [[.6, .028, .3, .3]], sun: [.5, .3] },
  ];
  function creases(C) {
    const R = C.road, hz = R.horizon;
    return [...AHEAD.map((c, k) => ({ ...c, k, ahead: true, y: k ? R.near - R.len(c.ft) : hz })), ...BEHIND.map((c, k) => ({ ...c, k: 7 + k, ahead: false, y: R.far + R.len(c.ft) }))];
  }

  // Where a crease stands at x
  function lineAt(C, c, x) {
    const R = C.road, hw = R.hw(clamp(c.y, R.top, R.bot)), H = R.car - R.horizon;
    if (x >= R.cx) {
      const p = clamp((x - R.cx - hw - 1) / (C.w - R.cx - hw), 0, 1), q = clamp(p / .25, 0, 1), on = q * q * q * (q * (6 * q - 15) + 10); let y = c.y; // no bend where the hill begins: it would show as an upright edge in the light
      for (const [at, h, wl, wr] of c.hills) y -= H * h * Math.exp(-(((p - at) / (p < at ? wl : wr)) ** 2)) * on;
      return y;
    }
    const p = clamp((R.cx - hw - 1 - x) / Math.max(40, R.cx - hw), 0, 1);
    return c.y - (c.ahead ? 1 : -1) * (c.k === 0 ? 0 : [0, 6, 17, 30, 15, 34, 20, 18, 30, 14, 26][c.k]) * st(0, 1.15, p);
  }

  function render(C) {
    const S = 2, W = C.w * S, H = C.h * S, R = C.road, T = C.t.land, cs = creases(C), n = cs.length, cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const cx = cv.getContext('2d'), im = cx.createImageData(W, H), px = im.data, off = R.off, land = C.w > C.h;
    let seed = 11; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647;
    const dim = C.busy ? T.busy * (C.scene.edition === 'lab' ? .5 : 1) : 1, skyA = T.skyA * dim, skyB = T.skyB * (dim + 1) / 2;
    const hz = R.horizon, near = R.near, reach = Math.max(26, near - R.reach), sun = land ? C.w * .44 : C.w * .46, L = new Float64Array(n), G = new Float64Array(n), V = new Float64Array(n), HI = new Float64Array(n), full = R.car - hz;
    for (let X = 0; X < W; X++) {
      const x = (X + .5) / S, gut = 1 - .5 * (1 - st(R.labR - 4, R.labR + 12, x)), onR = Math.abs(x - R.cx), pr = clamp((x - R.cx) / (C.w - R.cx), 0, 1), left = x < R.cx, side = left ? .42 + .4 * (land ? st(-60, 190, x) : st(20, 60, x)) : 1;
      for (let k = 0; k < n; k++) {
        const c = cs[k], a = lineAt(C, c, x), b = lineAt(C, c, x + .5); L[k] = a; G[k] = 1 / Math.sqrt(1 + 4 * (b - a) * (b - a));
        V[k] = left ? .34 : .13 + .87 * Math.exp(-(((pr - c.sun[0]) / c.sun[1]) ** 2)); // how much light of the sky this piece of the crest gets
        HI[k] = clamp((c.y - a) / (full * .2), 0, 1.6); // how high it stands here
      }
      const glowX = Math.exp(-(((x - sun) / (C.w * .46)) ** 2));
      for (let Y = 0; Y < H; Y++) {
        const y = (Y + .5) / S; let r, g, b;
        // which fold: the nearest whose crease lies above this point
        let k = n - 1; while (k >= 0 && y < L[k]) k--;
        const fwd = near - y; let B = 0, core = 0;
        if (fwd > -16 && !off) { // two cones that overlap; each is hot near the car and runs out softly
          const f = Math.max(0, fwd), u = f / reach, along = Math.exp(-1.7 * u * u) * (1 - st(.5, 1.12, u)) * st(-16, 0, fwd), w = 9 + f * .27;
          for (const s of [-1, 1]) { const d = (x - R.cx - s * (10 + f * .10) - f * .07) / w; B += Math.exp(-d * d * 1.2) * along; core += Math.exp(-d * d * 2.0) * Math.exp(-f / (reach * .22 + 7)) * st(-16, 0, fwd); }
          B *= .50 / (1 + f / (reach * 1.1)); core *= .46;
        }
        const quiet = (a, b, y) => st(a - 20, a, y) * (1 - st(b, b + 18, y)); // the crests keep quiet behind the headline when parked, behind 'Listening' and behind 'ahead' in calm
        const hush = left ? 1 : off ? 1 - .74 * quiet(168, 254, y) : C.busy ? 1 : 1 - .66 * Math.max(quiet(R.car - 50, R.car + 34, y) * (1 - .5 * st(.6, 1, pr)), quiet(R.reach - 8, R.reach + 8, y) * (1 - st(R.cx + 130, R.cx + 190, x)));
        if (k < 0) { // sky
          const d = L[0] - y, e = Math.exp(-d / T.skyH[0]) * (.30 + .70 * glowX) * skyA, f = Math.exp(-d / T.skyH[1]) * skyB * (.5 + .5 * glowX);
          r = T.sky[0] * e + T.dusk[0] * f; g = T.sky[1] * e + T.dusk[1] * f; b = T.sky[2] * e + T.dusk[2] * f;
        } else {
          const c = cs[k], d = (y - L[k]) * G[k], nx = k + 1 < n ? L[k + 1] : C.h + 60, t = clamp((y - L[k]) / Math.max(1, nx - L[k]), 0, 1), z = c.z, ah = c.ahead, v = V[k];
          // the satin body: a broad highlight where the light falls, darker into the next crease
          const turn = 1 - .66 * st(.03, .95, t), soft = 5 + 11 * (1 - z);
          const edge = (Math.exp(-d / .7) * T.edge * (left ? .24 + .3 * st(R.cx - 34, R.cx - 14, x) : 1) + Math.exp(-d / soft) * .22 + Math.exp(-d / (soft * 4.2)) * .17) * hush;
          const amt = (land ? .85 : 1) * (ah ? 1 : T.back * (1 - .16 * (k - 7)) * (1 - (land ? .85 : .5) * st(land ? .02 : .3, land ? .6 : 1, pr))) * side * (off ? T.off : 1), low = y > R.bot - 40 ? 1 - .72 * st(R.bot - 40, C.h - 60, y) : 1;
          let cool = (T.body * turn * (.22 + .92 * v) * (ah ? 1 - .74 * z : 1) + edge * (.16 + .84 * v) * (ah ? .62 + .38 * z * (.4 + .6 * dim) : .55)) * amt * low;
          // contour lines: they follow the crest and spread where the hill is high
          if (!left && ah && z < .95 && d > 2.5) { const s = (4.6 + 4.4 * (1 - z)) * (1 + .55 * HI[k]), q = d / s + .22 * d / s * st(0, 60, d), f = Math.abs(q - Math.round(q)) * s, lit = v * (1 - st(16, 84, d)) * st(2.5, 7, d) * hush; if (f < .5) cool += (.5 - f) * 2 * T.contour * lit * (1 - .5 * z) * (C.busy ? .6 : 1); }
          // haze: far folds lose their dark and take the color of the horizon; it lies in the hollows, so every crest stands dark before the light behind it
          let hazeQ = ah ? T.haze * z ** 2.1 * (.30 + .70 * glowX) * (.10 + .90 * t ** 1.2) * (left ? .55 : 1) * (off ? .4 : 1) * (land ? .8 : 1) * hush : 0;
          // the headlight falls on the faces turned to the car: the lower part of each fold, and it catches the crest itself
          const face = .34 + .66 * st(.0, .9, t) + 1.1 * Math.exp(-d / 1.2) + .4 * Math.exp(-d / 9); let warm = B * face * T.beam * side * (left ? .42 : 1) * (.45 + .55 * hush);
          if (y > hz + 4) { const q = 1 - (1 - gut) * st(hz + 4, hz + 26, y); cool *= q; hazeQ *= q; warm *= q; } // darker behind the figures of the scale
          r = T.paint[0] * cool + T.sky[0] * hazeQ + T.lamp[0] * warm; g = T.paint[1] * cool + T.sky[1] * hazeQ + T.lamp[1] * warm; b = T.paint[2] * cool + T.sky[2] * hazeQ + T.lamp[2] * warm;
        }
        // the road: dark, dry, its two edges catch what light there is
        const hw = R.hw(y);
        if (y > hz && y < R.bot + 40 && onR < hw + 1.6) {
          const z = y < near ? clamp((near - y) / (near - R.top), 0, 1) : 0, inn = st(hw + .4, hw - .6, onR), dist = Math.abs(onR - hw), fade = y > R.bot - 30 ? 1 - st(R.bot - 30, R.bot + 30, y) : 1;
          const hq = T.haze * z ** 3 * .5 * (off ? .4 : 1), base = T.road * (y < near ? 1 : .7) * (off ? T.off : 1), hot = (B * .78 + core) * T.beamRoad;
          const rr = T.paint[0] * base + T.sky[0] * hq + T.lamp[0] * hot, gg = T.paint[1] * base + T.sky[1] * hq + T.lamp[1] * hot * (1 + .05 * core), bb = T.paint[2] * base + T.sky[2] * hq + T.lamp[2] * hot * (1 + .25 * core);
          r += (rr - r) * inn * fade; g += (gg - g) * inn * fade; b += (bb - b) * inn * fade;
          const lit = st(1.0, .2, dist) * fade * (off ? T.off : 1), cw = B * 2.4 * T.beam, cc = T.curb * (y < near ? .55 + .45 * z : .42);
          r += (T.sky[0] * cc + T.lamp[0] * cw) * lit; g += (T.sky[1] * cc + T.lamp[1] * cw) * lit; b += (T.sky[2] * cc + T.lamp[2] * cw) * lit;
        }
        // satin tooth, and no steps in the long dark gradients
        const gr = 1 + (rnd() + rnd() - 1) * T.grain, dn = (rnd() + rnd() - 1) * .00045, i = (Y * W + X) * 4;
        px[i] = enc[clamp((1 - Math.exp(-(r * gr))) + dn, 0, 1) * 4095 | 0]; px[i + 1] = enc[clamp((1 - Math.exp(-(g * gr))) + dn, 0, 1) * 4095 | 0]; px[i + 2] = enc[clamp((1 - Math.exp(-(b * gr))) + dn, 0, 1) * 4095 | 0]; px[i + 3] = 255;
      }
    }
    cx.putImageData(im, 0, 0); return cv;
  }

  function paint(canvas, C) {
    const R = C.road, step = Math.round(R.reach / 4), key = [C.w, C.h, C.night, C.scene.parked, R.top, Math.round(R.car), R.off ? 0 : step, !!C.busy].join();
    if (canvas._key === key) return; canvas._key = key;
    if (!pics.has(key)) pics.set(key, render(C));
    const p = pics.get(key); canvas.width = p.width; canvas.height = p.height; canvas.getContext('2d').drawImage(p, 0, 0);
  }
  return { paint, creases, lineAt };
})();
