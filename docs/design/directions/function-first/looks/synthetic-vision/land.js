/* SYNTHETIC VISION, the land. Everything here is STATIC: drawn once per screen size and light, kept as a picture, laid under the drawing.
 *   LAND.field(W, H, g, S)        the shape of the land, a mesh of even triangles seen towards the horizon. S = pixels per dp
 *   LAND.paint(field, palette)    the same land under one light -> canvas
 * One light for the whole screen: the last light over the horizon, ahead and a little left. Whatever faces it is lit. */
window.LAND = (() => {
  // smooth noise, always the same land
  const P = new Uint8Array(512), GX = new Float32Array(256), GY = new Float32Array(256);
  { let s = 20261; const rnd = () => (s = (s * 16807) % 2147483647) / 2147483647; const a = Array.from({ length: 256 }, (_, i) => i);
    for (let i = 255; i > 0; i--) { const j = Math.floor(rnd() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; }
    for (let i = 0; i < 512; i++) P[i] = a[i & 255]; for (let i = 0; i < 256; i++) { const t = i / 256 * Math.PI * 2; GX[i] = Math.cos(t); GY[i] = Math.sin(t); } }
  const noise = (x, y) => {
    const X = Math.floor(x), Y = Math.floor(y), u = x - X, v = y - Y, a = X & 255, b = Y & 255, s = u * u * u * (u * (u * 6 - 15) + 10), t = v * v * v * (v * (v * 6 - 15) + 10);
    const g = (i, j, p, q) => { const k = P[P[(a + i) & 255] + ((b + j) & 255)]; return GX[k] * p + GY[k] * q; };
    const n0 = g(0, 0, u, v), n1 = g(1, 0, u - 1, v), n2 = g(0, 1, u, v - 1), n3 = g(1, 1, u - 1, v - 1);
    return (n0 + s * (n1 - n0) + t * (n2 + s * (n3 - n2) - n0 - s * (n1 - n0))) * 1.5;                       // about -1..1
  };
  const ease = (a, b, v) => { v = Math.min(1, Math.max(0, (v - a) / (b - a))); return v * v * (3 - 2 * v); };
  const mix = (a, b, t) => a + (b - a) * t;

  // the horizon: it follows the 6 mi ring straight ahead and levels out to the sides
  // the plan is tilted away from you: a ring of radius r is an ellipse r wide and rise(r) high. The dial of the speed (r0) stays round
  const rise = g => r => r <= g.r0 ? r : g.r0 + (r - g.r0) * g.tilt, inv = g => (x, y) => { const X = x - g.cx, Y = g.cy - y, f = rise(g); let r = Math.hypot(X, Y) || 1e-6; for (let i = 0; i < 9; i++) r *= Math.hypot(X / r, Y / f(r)); return [r, Math.atan2(X / r, Y / f(r)) * 180 / Math.PI]; };
  const horizon = g => { const rx = g.r0 + g.k * 2.5, ry = rise(g)(rx), R = rx * rx / ry, D = g.land.drop; return x => { const u = (x - g.cx) / Math.sqrt(R * D * 2); return g.cy - ry - g.land.up + D * (1 - 1 / Math.sqrt(1 + 2 * u * u)); }; };
  /* The land is plainly made up: long swells that run with the road to one point on the horizon, never a hill that could be on a map.
   * t = dp below the horizon. Zt = how far that is, near land lies open and far land is pressed together. Kt = how wide one dp is there: all lines run to one point */
  const roadHalf = g => { const top = g.cy - rise(g)(g.r0 + g.k * 2.5), m = (g.r0 - g.land.road) / (g.cy - top); return y => y <= g.cy ? g.land.road + (y - top) * m : g.r0 + (y - g.cy) * m * g.land.open; };   // half the width of the road at height y: as wide as the dial at the car, then opening more slowly
  const Zt = t => t * .9 + 120 * (1 - Math.exp(-t / 30));

  function field(W, H, g, S) {
    const L = g.land, w = Math.round(W * S), h = Math.round(H * S), N = w * h, hz = horizon(g), half = roadHalf(g), at = inv(g);
    const z = new Float32Array(N), T = new Float32Array(N), Q = new Float32Array(N), far = g.r0 + g.k * 2.5;
    for (let i = 0; i < w; i++) {
      const x = (i + .5) / S, hx = hz(x), dx = x - g.cx;
      for (let j = 0; j < h; j++) {
        const y = (j + .5) / S, t = y - hx, k = j * w + i; T[k] = t; if (t < -2) continue;
        const r = half(y), F = L.flow, u = Math.max(0, t), a = dx * (1 + F.run * Math.exp(-u / F.near)) / F.wide + L.seed, b = Zt(u) / F.long + 2.1, wx = noise(a * .9 + 5, b * .9) * F.warp, wy = noise(a * .9, b * .9 + 9) * F.warp;
        let v = .66 * noise(a + wx, b + wy) + F.mid * noise((a + wx) * 2.1 + 4, (b + wy) * 2.1) + F.fine * noise(a * 4.4, b * 4.4 + 8);
        const out = (Math.abs(dx) - r) / (16 + r * 1.1), hub = ease(g.r0 * .9, g.r0 * 2.2, Math.hypot(dx, y - g.cy));
        z[k] = (v * F.high + .5) * ease(-.1, 1.1, out) * mix(.55, 1, hub) + .1 * Math.max(0, Math.min(2, out));
        // calm where a driver reads: within the rings and beside the car nearly bare, rich at the edges and on the horizon
        const q = at(x, y)[0]; Q[k] = Math.max(ease(g.r0 + g.k * 1.15, far * 1.06, q), (1 - ease(0, 46, t)) * ease(10, 60, Math.abs(dx)) * .9);
      }
    }
    const sx = new Float32Array(N), sy = new Float32Array(N);
    for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) { const k = j * w + i, i0 = i > 0 ? k - 1 : k, i1 = i < w - 1 ? k + 1 : k, j0 = j > 0 && T[k - w] > -2 ? k - w : k, j1 = j < h - 1 ? k + w : k; sx[k] = (z[i1] - z[i0]) * S / Math.max(1, i1 - i0); sy[k] = (z[j1] - z[j0]) * S / Math.max(1, (j1 - j0) / w); }
    return { W, H, S, w, h, z, T, Q, sx, sy, hz, half, g };
  }

  const hex = s => [1, 3, 5].map(i => parseInt(s.slice(i, i + 2), 16));
  const ramp = stops => { const c = stops.map(([p, s]) => [p, ...hex(s)]); return (v, o) => { let i = 1; while (i < c.length - 1 && v > c[i][0]) i++; const a = c[i - 1], b = c[i], t = Math.min(1, Math.max(0, (v - a[0]) / (b[0] - a[0]))); o[0] = mix(a[1], b[1], t); o[1] = mix(a[2], b[2], t); o[2] = mix(a[3], b[3], t); }; };

  function paint(f, p) {
    const { w, h, S, z, T, Q, sx, sy, g, hz, half } = f, cv = document.createElement('canvas'); cv.width = w; cv.height = h; const cx = cv.getContext('2d'), im = cx.createImageData(w, h), D = im.data;
    const land = ramp(p.land), o = [0, 0, 0], q = [0, 0, 0], line = hex(p.line), road = hex(p.road), shine = hex(p.shine), haze = hex(p.haze), sky = ramp(p.sky), glow = hex(p.glow), core = hex(p.core), beam = hex(p.beamC), LX = -.42, LY = -.91;
    const H0 = f.H / 915, shade = (x, y) => { let v = 1; for (const [a, b, u] of seats) { const e = ((x - a) / (u + 16)) ** 2 + ((y - b) / 20) ** 2; if (e < 4) v *= 1 - p.seats * (f.g.land?.shade ?? f.g.shade ?? 1) * Math.exp(-e * 1.2); } return v; };
    let seed = 7; const rnd = () => ((seed = (seed * 48271) % 2147483647) / 2147483647) - .5;
    // two more ridges far behind, each paler than the one before it
    const back = [0, 1].map(n => Float32Array.from({ length: w }, (_, i) => { const x = (i + .5) / S, d = Math.abs(x - g.cx); return hz(x) - ease(6, 70, d) * (p.ridge * (n ? 1.7 : .8) * (.55 + .45 * noise(x / 34 + n * 9, 3.3 + n) + .3 * noise(x / 11 + n * 5, 8.1) + .12 * noise(x / 4, n + 1.4))); }));
    const seats = p.sink ? g.labels.map(([ft, t, b]) => { const r = g.r0 + g.k * (Math.log10(ft) - 2), q = b * Math.PI / 180; return [g.cx + r * Math.sin(q), g.cy - rise(g)(r) * Math.cos(q), 9 + t.length * 5]; }) : [];
    for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
      const k = j * w + i, t = T[k], x = (i + .5) / S, y = (j + .5) / S, dx = x - g.cx;
      const d = Math.max(0, -t), side = 1 / (1 + (dx / p.wide) ** 2); sky(1 - Math.exp(-d / p.high), q); const a = p.glowAt * Math.exp(-d / p.thin) * mix(.35, 1, side), b = p.glowFar * Math.exp(-d / (p.high * 1.1)) * side;
      const warm = Math.exp(-((dx / p.coreW) ** 2) - d / 14) * p.coreA; let r = q[0] + mix(glow[0], core[0], warm) * (a + b), G = q[1] + mix(glow[1], core[1], warm) * (a + b), B = q[2] + mix(glow[2], core[2], warm) * (a + b);
      if (t <= 1) for (const n of [1, 0]) { const e = Math.min(1, Math.max(0, (y - back[n][i]) * S + .5)) * (n ? .45 : .7); r = mix(r, haze[0], e); G = mix(G, haze[1], e); B = mix(B, haze[2], e); }
      if (t > -1) {
        // terraces: every step of height is a sheet. Its rim towards the light shines, the far rim throws a shadow on the sheet below
        const far = Math.exp(-Math.max(0, t) / p.far), low = (1 - p.sink * (g.keys.side ? (1.5 * ease(g.rows[0] - 90, g.rows[0] + 60, x) + .8 * ease(g.keys.x + g.keys.w + 24, g.keys.x + 20, x)) : ease(p.sinkFrom * H0, p.sinkTo * H0, y))) * shade(x, y), m = Math.sqrt(sx[k] * sx[k] + sy[k] * sy[k]) || 1e-6, up = (sx[k] * LX + sy[k] * LY) / m;
        const c = z[k] * p.steps, n = Math.floor(c), fr = c - n, gc = m * p.steps, thin = 1 - ease(.25, .6, gc), rim = fr / gc, wall = (1 - fr) / gc, len = Math.sqrt(m * m * p.steep * p.steep + 1), sun = -up * m * p.steep / len;
        const rich = mix(p.calm, 1, Q[k]); land(mix(p.level, .18 + n / p.steps * .62 + sun * p.sun, .3 + .7 * rich), o); const sh = Math.exp(-wall / p.cast) * Math.max(0, up) * p.darkA * thin * rich; let R = o[0] * (1 - sh), V = o[1] * (1 - sh), U = o[2] * (1 - sh);
        const major = n % 5 === 0, wd = major ? 1 : .6, al = Math.min(1, Math.max(0, (wd - rim) * S + .5)) * ease(.004, .02, gc) * thin * (major ? 1 : .72) * p.lineA * (.16 + .84 * ease(-.1, .9, -up)) * mix(1, .55, far) * mix(p.calm, 1, Q[k]);
        R = mix(R, line[0], al); V = mix(V, line[1], al); U = mix(U, line[2], al);
        const e = far * p.hazy; R = mix(R, haze[0], e) * low * (.72 + .28 * low); V = mix(V, haze[1], e) * low; U = mix(U, haze[2], e) * low;
        // the road: smooth ground that carries the light of the horizon, a little worn in the wheel tracks
        const hw = half(y), on = Math.min(1, Math.max(0, (hw - Math.abs(dx)) * S + .5)), kerb = Math.exp(-Math.max(0, Math.abs(dx) - hw) / 5) * .4;
        if (on > 0) { const u = Math.abs(dx) / hw, Zr = Zt(t), wear = Math.exp(-(((u - .5) / .2) ** 2)) * .5 + noise(dx / hw * 9 + 3, Zr / 90) * .32 + noise(dx * 1.7, Zr / 7 + 4) * .3, sheen = Math.exp(-Math.max(0, t) / 58) * (.86 + .1 * wear), lo = 1 - (1 - low) * .8, v = 1 + wear * .3 - .22 * u * u;
          R = mix(R, mix(road[0] * v, shine[0], sheen) * lo, on); V = mix(V, mix(road[1] * v, shine[1], sheen) * lo, on); U = mix(U, mix(road[2] * v, shine[2], sheen) * lo, on); }
        else { R *= 1 - kerb; V *= 1 - kerb; U *= 1 - kerb; }
        // the light of the horizon spills over the edge onto the first land; the headlamps lie on the road ahead of the car
        { const e = p.spill * Math.exp(-Math.max(0, t) / 11) * mix(.3, 1, side); R += mix(glow[0], core[0], warm) * e; V += mix(glow[1], core[1], warm) * e; U += mix(glow[2], core[2], warm) * e; }
        const ahead = g.cy - g.r0 - y; if (ahead > -40 && p.beam) { const e = p.beam * ease(-40, 4, ahead) * Math.exp(-Math.max(0, ahead) / (g.k * .62)) * (.62 * Math.exp(-(((Math.abs(dx) - hw * .42) / (hw * .5)) ** 2)) + .38 * Math.exp(-((dx / (hw * 1.5)) ** 2))); R += beam[0] * e; V += beam[1] * e; U += beam[2] * e; }
        const cov = Math.min(1, Math.max(0, t * S + .5)); r = mix(r, R, cov); G = mix(G, V, cov); B = mix(B, U, cov);
      }
      const n = rnd() * p.grain; D[k * 4] = r + n; D[k * 4 + 1] = G + n; D[k * 4 + 2] = B + n; D[k * 4 + 3] = 255;
    }
    cx.putImageData(im, 0, 0); return cv;
  }
  // the light that runs from the place of the leader to its terrace: one soft sprite, a quarter as wide at the top as at the foot. It is stretched and leaned into place
  function shaft(tone) {
    const w = 160, h = 256, cv = document.createElement('canvas'); cv.width = w; cv.height = h; const cx = cv.getContext('2d'), im = cx.createImageData(w, h), D = im.data, c = hex(tone);
    let seed = 5; const rnd = () => ((seed = (seed * 48271) % 2147483647) / 2147483647) - .5;
    for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) { const k = (j * w + i) * 4, v = (j + .5) / h, u = Math.abs((i + .5 - w / 2) / (w / 2)), q = u / mix(.25, 1, v ** 1.1); for (let n = 0; n < 3; n++) D[k + n] = c[n]; D[k + 3] = 255 * Math.exp(-q * q * 2.6) * (1 - ease(.78, 1, u)) * ease(0, .1, v) + rnd() * 5; }
    cx.putImageData(im, 0, 0); return cv;
  }
  // every picture is made once and kept: url for the drawing, light(x, y, w, h) = the brightest and darkest colour in a box, for the checks
  const kept = new Map(), fields = new Map(), once = (map, k, f) => { if (!map.has(k)) map.set(k, f()); return map.get(k); };
  const store = (cv, S) => {
    const bin = atob(cv.toDataURL('image/png').split(',')[1]), u = Uint8Array.from(bin, c => c.charCodeAt(0)), w = cv.width, d = cv.getContext('2d').getImageData(0, 0, w, cv.height).data, L = [.2126, .7152, .0722], lin = Float32Array.from({ length: 256 }, (_, i) => i / 255 <= .04045 ? i / 255 / 12.92 : ((i / 255 + .055) / 1.055) ** 2.4);
    return { url: URL.createObjectURL(new Blob([u], { type: 'image/png' })), W: w / S, H: cv.height / S, light(x, y, bw, bh) {
      const all = []; for (let j = Math.max(0, y * S | 0); j < Math.min(cv.height, (y + bh) * S); j += 2) for (let i = Math.max(0, x * S | 0); i < Math.min(w, (x + bw) * S); i += 2) { const k = (j * w + i) * 4; all.push([L[0] * lin[d[k]] + L[1] * lin[d[k + 1]] + L[2] * lin[d[k + 2]], k]); }
      all.sort((a, b) => a[0] - b[0]); const at = q => { const k = all[Math.min(all.length - 1, all.length * q | 0)]?.[1] ?? 0; return '#' + [d[k], d[k + 1], d[k + 2]].map(v => v.toString(16).padStart(2, '0')).join(''); }; return { low: at(.03), high: at(.97) }; } };
  };
  const picture = (g, W, H, name, p, S = 2) => once(kept, `${W}x${H}/${name}`, () => store(paint(once(fields, `${W}x${H}`, () => field(W, H, g, S)), p), S)), beam = tone => once(kept, `beam/${tone}`, () => shaft(tone).toDataURL('image/png'));
  return { picture, beam, field, paint, horizon, rise, inv, roadHalf, noise, ease, mix, hex };
})();
