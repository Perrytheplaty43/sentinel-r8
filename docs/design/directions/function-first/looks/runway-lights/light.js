/* The light. Wet asphalt and concrete, lit by lamps, drawn into one canvas behind the SVG.
 *
 *   LIGHT.paint(canvas, C, amount)   C.lights = what the forms have asked for: { type, id, ... }. amount(light) 0..1.2 = how far it is on (waking up).
 *
 * Everything is added light (Compose: BlendMode.Plus), in linear light, with a fine dither so that dark falloffs never show steps.
 *   ground   STATIC   asphalt, paint, haze, edge lamps on the wet ground. One picture for each size, setting and state.
 *   slab     READY    the ground of one row, lit from the point where its link comes in. One picture for each height and tone.
 *   stretch  READY    the ground between the least and the most distance, lit by its own lamps
 *   pool     READY    the light round one gate, with its streak on the wet ground
 *   aura     READY    the light of a plate that shines itself, on the ground around it
 */
window.LIGHT = (() => {
  const S = 2, clamp = (v, a = 0, b = 1) => v < a ? a : v > b ? b : v, mix = (a, b, t) => a + (b - a) * t;
  let seed = 7; const rnd = () => { seed = (seed * 1664525 + 1013904223) >>> 0; return seed / 4294967296; };

  // ---- textures, 512 px, they repeat
  const N = 512, M = N - 1, tex = () => new Float32Array(N * N);
  const blur = (a, rx, ry) => { // box blur on a torus, twice
    let s = a; for (let k = 0; k < 2; k++) for (const [r, step] of [[rx, 1], [ry, N]]) {
      if (!r) continue; const d = tex();
      for (let j = 0; j < N; j++) { const at = i => step === 1 ? j * N + (i & M) : (i & M) * N + j; let v = 0; for (let i = -r; i <= r; i++) v += s[at(i)]; for (let i = 0; i < N; i++) { d[at(i)] = v / (2 * r + 1); v += s[at(i + r + 1)] - s[at(i - r)]; } } s = d;
    } return s;
  };
  const norm = a => { let m = 0, q = 0; for (const v of a) m += v; m /= a.length; for (const v of a) q += (v - m) ** 2; q = Math.sqrt(q / a.length); return a.map(v => (v - m) / q); };
  const noise = () => tex().map(() => rnd());
  const g1 = norm(blur(noise(), 1, 1)), g2 = norm(blur(noise(), 3, 3)), wet = norm(blur(noise(), 38, 26)), rip = norm(blur(noise(), 6, 0)), rip2 = norm(blur(noise(), 3, 1));
  const brush = norm(blur(noise(), 26, 0)), brush2 = norm(blur(noise(), 7, 0));
  const grain = tex().map((_, i) => clamp(1 + .11 * g1[i] + .05 * brush[i] + .05 * brush2[i], .4, 1.8)); // fine stones, and the broom marks of the concrete
  const glint = tex().map(() => { const v = rnd(); return v > .992 ? (v - .992) / .008 : 0; }); // wet edges of single stones
  const shine = tex().map((_, i) => clamp(.75 + .22 * wet[i], .3, 1.3)); // where the water stands
  const ripple = tex().map((_, i) => clamp(.55 + .55 * rip[i] + .3 * rip2[i], 0, 2.2)); // a streak on rough water: broken across

  // ---- linear light -> pixels
  const LUT = new Uint8ClampedArray(4096 * 4); const lut = new Float32Array(4097);
  for (let i = 0; i <= 4096; i++) { const v = (i / 4096) ** 2; lut[i] = 255 * (v <= .0031308 ? 12.92 * v : 1.055 * v ** (1 / 2.4) - .055); }
  const out = v => lut[(Math.sqrt(v < 0 ? 0 : v > 1 ? 1 : v) * 4096) | 0];
  const lin = hex => [1, 3, 5].map(i => { const c = parseInt(hex.slice(i, i + 2), 16) / 255; return c <= .04045 ? c / 12.92 : ((c + .055) / 1.055) ** 2.4; });
  const board = (w, h) => { const c = document.createElement('canvas'); c.width = Math.ceil(w * S); c.height = Math.ceil(h * S); return c; };
  const develop = (w, h, f) => { // f(x, y, i of the texture, rgb) in dp
    const c = board(w, h), g = c.getContext('2d', { willReadFrequently: true }), W = c.width, H = c.height, im = g.createImageData(W, H), d = im.data, q = [0, 0, 0];
    for (let y = 0, p = 0; y < H; y++) for (let x = 0; x < W; x++, p += 4) {
      q[0] = q[1] = q[2] = 0; f((x + .5) / S, (y + .5) / S, (y & M) * N + (x & M), q, y * W + x); const n = rnd() - .5;
      d[p] = out(q[0]) + n; d[p + 1] = out(q[1]) + n; d[p + 2] = out(q[2]) + n; d[p + 3] = 255;
    }
    g.putImageData(im, 0, 0); return c;
  };
  const mask = (w, h, draw) => { const c = board(w, h), g = c.getContext('2d', { willReadFrequently: true }); g.scale(S, S); g.fillStyle = g.strokeStyle = '#fff'; draw(g); const d = g.getImageData(0, 0, c.width, c.height).data, a = new Float32Array(c.width * c.height); for (let i = 0; i < a.length; i++) a[i] = d[i * 4 + 3] / 255; return a; };

  // ---- the ground
  function ground(C) {
    const { w, h, road: R } = C, L = C.t.light, W = Math.ceil(w * S), H = Math.ceil(h * S), D = new Float32Array(W * H * 3), P = new Float32Array(W * H * 3);
    const splat = (x, y, col, p, r0, len, sw, q) => {
      const rx = r0 * 6, x0 = Math.max(0, (x - rx) * S | 0), x1 = Math.min(W, (x + rx) * S | 0), y0 = Math.max(0, (y - rx) * S | 0), y1 = Math.min(H, (y + Math.max(rx, len * 5)) * S | 0);
      for (let j = y0; j < y1; j++) for (let i = x0; i < x1; i++) {
        const dx = (i + .5) / S - x, dy = (j + .5) / S - y, k = (j * W + i) * 3, d2 = (dx * dx + dy * dy * 2) / (r0 * r0);
        const e = clamp(1 - d2 / 36), v = p * e * e / (1 + d2) ** 1.35; let s = 0;
        if (dy > 0 && len) { const u = sw * (1 + dy / len * .5); s = q * Math.exp(-dy / len) * clamp((len * 5 - dy) / len / 2) * clamp(dy / 1.5) * Math.exp(-dx * dx / (2 * u * u)); }
        for (let c = 0; c < 3; c++) { D[k + c] += v * col[c]; P[k + c] += s * col[c]; }
      }
    };
    if (!R.dead) for (const l of R.lamps) splat(l.x, l.y, l.rgb, (l.pool ?? L.edge) * l.p, 4.6 * l.k + 1, (l.len ?? 17) * l.k + 1, 1.35 * l.k + .15, (l.streak ?? L.streak) * l.p);
    const strip = mask(w, h, g => { g.beginPath(); for (const f of [-1, 1]) for (const y of f < 0 ? [R.top - 30, R.car, R.bot] : [R.bot, R.car, R.top - 30]) g.lineTo(R.cx + f * (R.hw(y) - 1.5), y); g.fill(); });
    const paint = mask(w, h, g => R.paint.forEach(p => { g.globalAlpha = p.a; g.fillRect(p.x, p.y, p.w, p.h); }));
    const hz = L.haze, hx = R.cx + 6, hy = R.top + 4;
    return develop(w, h, (x, y, t, q, i) => {
      const s = strip[i], pt = paint[i] * clamp(.9 + .1 * g2[t] + .12 * g1[t], .4, 1.15), groove = s ? 1 + s * .34 * Math.cos(y * 2.0944) : 1, far = clamp((R.car - y) / (R.car - R.top)), back = clamp((y - R.car) / (R.bot - R.car));
      const g = grain[t] * groove, sh = shine[t], fade = smooth(R.top - 26, R.top + 26, y);
      // headlights of the car on the first stretch
      const up = R.near + 6 - y, hl = up > 0 && !R.dead ? L.head * Math.exp(-up / 46) * Math.exp(-((x - R.cx) ** 2) / (2 * (13 + up * .1) ** 2)) * clamp(up / 9) : 0;
      const dx = (x - hx) / (w * (C.land ? .13 : .34)), dy = (y - hy) / 96, air = R.dead ? 0 : Math.exp(-(dx * dx + dy * dy) * 1.1) + (C.land ? .25 : .5) * Math.exp(-(((y - hy) / (y < hy ? 60 : 120)) ** 2)) * (.8 + .2 * shine[t]);
      const k = i * 3, body = (1 + s * 1.7) * fade;
      for (let c = 0; c < 3; c++) {
        const d = D[k + c] * fade, amb = L.base[c] * (.55 + .45 * sh) * (1 - .35 * back);
        q[c] = amb * g * body + (d + hl * L.lamp[c]) * g * (.55 + .75 * s) + d * glint[t] * 5 + P[k + c] * ripple[t] * sh * fade + pt * (L.paint[c] * (1 - .35 * far) + (d * 5 + hl * L.lamp[c] * 5)) * fade + air * hz[c];
      }
    });
  }
  const smooth = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); };

  // How far a point lies inside a box with four round corners (negative = inside)
  const inside = (x, y, w, h, [a, b, c, d]) => {
    const r = x < w / 2 ? (y < h / 2 ? a : d) : (y < h / 2 ? b : c), qx = Math.abs(x - w / 2) - w / 2 + r, qy = Math.abs(y - h / 2) - h / 2 + r;
    return Math.min(Math.max(qx, qy), 0) + Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) - r;
  };
  const OUT = 44; // how far the light of a slab reaches over its joints
  /* A slab of ground, lit from its edge at (0, sy). l = { w, h, r: corners, sy, tone: { base, hot, deep, p, spot, ax, ay, lip, over, smooth } }
     over = the share of the light that gets across the joint, on to the ground around it. */
  function slab(l) {
    const { w, h, r, sy } = l, T = { sx: -5, rx: 17, ry: 13, k: 1.2, ...l.tone }, base = lin(T.base), hot = lin(T.hot), deep = lin(T.deep), o = T.over ? OUT : 0;
    return develop(w + o, h + 2 * o, (X, Y, t, q) => {
      const x = X - o, y = Y - o, e = inside(x, y, w, h, r), a = clamp(.5 - e * S); if (!a && !o) return;
      const dx = (x - T.sx) / T.ax, dy = (y - sy) / (T.ay * (1 + Math.max(0, x) / w * .8)), d2 = dx * dx + dy * dy, hx = (x + 2) / T.rx, hy = (y - sy) / T.ry;
      let v = T.p / (1 + d2) ** T.k + T.spot / (1 + hx * hx + hy * hy) ** 1.5; const m = clamp(Math.sqrt(d2) / 2.4);
      let run = 0; if (T.run && y > sy - 1) { const u = 2.2 + (y - sy) * .02; run = T.run * Math.exp(-(y - sy) / 26) * Math.exp(-((x - 2.5) ** 2) / (2 * u * u)) * ripple[t] * clamp((y - sy + 1) / 3); } // its reflection on the wet edge
      if (!a) v *= T.over * clamp((e - 1.2) / 2.5) * clamp(1 - e / OUT) ** 2 * (x < 0 ? .5 * clamp(1 + x / 24) : 1);
      const g = T.smooth ? 1 + .02 * g1[t] : grain[t], lip = a * Math.exp(-(((e + .9) / .75) ** 2)), top = lip * clamp(1 - y / h * 1.6), sp = T.smooth ? 0 : glint[t] * 3;
      for (let c = 0; c < 3; c++) q[c] = a * base[c] * (.8 + .2 * g + (T.smooth ? .35 * (1 - y / h) : 0)) + mix(hot[c], deep[c], m) * (v * (g + sp + lip * T.lip) + a * run) + top * base[c] * T.edge;
    });
  }
  /* The ground between two heights. l = { x0, x1, y0, y1, yg, rgb, p } on the strip */
  function stretch(C, l) {
    const R = C.road, pad = 26, w = 2 * R.hn + 2 * pad, h = l.y1 - l.y0 + 2 * pad, ox = R.cx - R.hn - pad, oy = l.y0 - pad, col = lin(l.rgb), c = develop(w, h, (x, y, t, q) => {
      const X = x + ox, Y = y + oy, hw = R.hw(Y), a = R.cx + l.f0 * hw, b = R.cx + l.f1 * hw, s = clamp((hw - Math.abs(X - R.cx)) * 1.2 + .5);
      const ox2 = X < a ? a - X : X > b ? X - b : 0, oy2 = Y < l.y0 ? l.y0 - Y : Y > l.y1 ? Y - l.y1 : 0, edge = Math.min(Math.abs(Y - l.y0), Math.abs(Y - l.y1)), gd = l.yg == null ? 99 : Y - l.yg;
      const cut = smooth(R.top - 14, R.top + 10, Y) * (1 - smooth(R.bot - 6, R.bot + 8, Y)); const v = cut * (.42 + .55 * Math.exp(-edge / 9) + 1.5 * Math.exp(-Math.abs(gd) / (gd > 0 ? 17 : 10))) * Math.exp(-(ox2 * ox2 + oy2 * oy2 * .7) / 46) * l.p, groove = 1 + s * .4 * Math.cos(Y * 2.0944), g = grain[t] * groove;
      for (let k = 0; k < 3; k++) q[k] = col[k] * v * (g * (.4 + .6 * s) + glint[t] * 2);
    });
    return { c, x: ox, y: oy, w, h };
  }
  /* The light round one gate. l = { x, y, w (length of the bar), rgb, p, r } */
  function pool(l) {
    const w = 120, h = 130, col = lin(l.rgb), c = develop(w, h, (x, y, t, q) => {
      const dx = Math.max(0, Math.abs(x - 60) - l.w / 2 + 2), dy = y - 48, d2 = (dx * dx + dy * dy * 1.7) / (l.r * l.r), e = clamp(1 - d2 / 22), v = l.p * e * e / (1 + d2) ** 1.4;
      const s = dy > 0 ? l.q * Math.exp(-dy / l.len) * Math.exp(-((Math.abs(x - 60) / (l.w * .36 + dy * .03)) ** 2)) * (.2 + .8 * ripple[t]) * shine[t] * clamp((130 - y) / 30) : 0;
      for (let k = 0; k < 3; k++) q[k] = col[k] * (v * (grain[t] * (1 + .3 * Math.cos(y * 2.0944)) + glint[t] * 3) + s);
    });
    return { c, x: l.x - 60, y: l.y - 48, w, h };
  }

  /* What a lit plate throws on the ground around it. l = { w, h, r, rgb, p, reach } */
  function aura(l) {
    const o = l.reach, col = lin(l.rgb);
    return develop(l.w + 2 * o, l.h + 2 * o, (x, y, t, q) => { const e = Math.max(0, inside(x - o, y - o, l.w, l.h, l.r)); if (!e) return; const f = clamp(1 - e / o), v = l.p * f * f / (1 + (e / 9) ** 1.4); for (let k = 0; k < 3; k++) q[k] = col[k] * v * (grain[t] + glint[t] * 3) * (.6 + .4 * shine[t]); });
  }

  const cache = new Map(), keep = (k, f) => { if (!cache.has(k)) { if (cache.size > 400) cache.clear(); cache.set(k, f()); } return cache.get(k); };
  function paint(canvas, C, amount = () => 1) {
    const g = canvas.getContext('2d', { willReadFrequently: true }), R = C.road, bg = `${C.w}x${C.h}${C.night}${R.dead}${R.top}|` + R.lamps.map(l => [l.kind[0], l.x, l.y, l.p * 100].map(v => typeof v === 'number' ? Math.round(v) : v)).join(); g.setTransform(1, 0, 0, 1, 0, 0);
    g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.drawImage(keep(bg, () => ground(C)), 0, 0); g.globalCompositeOperation = 'lighter';
    const at = (s, x, y, a) => { g.globalAlpha = clamp(a); g.drawImage(s, Math.round(x * S), Math.round(y * S)); if (a > 1) { g.globalAlpha = clamp(a - 1); g.drawImage(s, Math.round(x * S), Math.round(y * S)); } };
    for (const l of C.lights) {
      const a = amount(l); if (l.type === 'slab') {
        if (l.tone.smooth) { // a key lies on the ground: nothing shines through it
          const [p, q, r, s] = l.r; g.globalCompositeOperation = 'source-over'; g.globalAlpha = 1; g.fillStyle = '#000'; g.beginPath(); g.roundRect(l.x * S, l.y * S, l.w * S, l.h * S, [p * S, q * S, r * S, s * S]); g.fill(); g.globalCompositeOperation = 'lighter';
        }
        // the plate is always there, only its light wakes up
        const key = JSON.stringify([l.w, l.h, l.r, Math.round(l.sy), l.tone]), s = keep(key, () => slab({ ...l, sy: Math.round(l.sy) }));
        if (a < 1) at(keep(key + 'off', () => slab({ ...l, tone: { ...l.tone, p: 0, spot: 0, run: 0 } })), l.x - (l.tone.over ? OUT : 0), l.y - (l.tone.over ? OUT : 0), 1 - a); at(s, l.x - (l.tone.over ? OUT : 0), l.y - (l.tone.over ? OUT : 0), a);
      } else if (l.type === 'stretch') { const s = keep(JSON.stringify([C.w, C.h, l.y0, l.y1, l.yg, l.f0, l.f1, l.rgb, l.p].map(v => typeof v === 'number' ? Math.round(v * 20) : v)), () => stretch(C, l)); at(s.c, s.x, s.y, a); }
      else if (l.type === 'aura') at(keep(JSON.stringify(['a', l.w, l.h, l.r, l.rgb, l.p, l.reach]), () => aura(l)), l.x - l.reach, l.y - l.reach, a);
      else if (l.type === 'pool') { const s = keep(JSON.stringify(['p', l.w, l.rgb, l.p, l.r, l.q, l.len]), () => pool({ ...l, x: 0, y: 0 })); at(s.c, l.x - 60, l.y - 48, a); }
    }
    g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
  }
  return { paint, lin, S, clear: () => cache.clear() };
})();
