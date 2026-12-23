/* The night. Paints the static pictures of a screen once: the road, the land, the sky and the car, under its own light.
 *
 *   SCENE.plate(o)   the picture behind everything          -> <canvas>, 2 px per dp
 *   SCENE.lit(o)     the same ground under one even lamp    -> <canvas>; a slab or the light round a sign is a window into this picture
 *   o = { w, h, R (the road of hud.js), hz (horizon), light: 'on' | 'off', night, tint: 'lead' | 'white' }
 *
 * One dp of the screen is a place on the ground: U = across, in dp of the road next to the car; V = along. The land narrows with the road, so everything
 * leads to its end. Light is added up linear and brought to the screen at the very end, with a grain of half a step against banding.
 */
window.SCENE = (() => {
  // ---------- noise ----------
  const N = 512, T = new Float32Array(N * N); { let s = 20261222; for (let i = 0; i < N * N; i++) { s = (s * 1664525 + 1013904223) >>> 0; T[i] = s / 4294967296; } }
  const n2 = (x, y) => {
    const a = Math.floor(x), b = Math.floor(y), i = a & 511, j = (b & 511) * N, i1 = (a + 1) & 511, j1 = ((b + 1) & 511) * N; let u = x - a, v = y - b; u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v);
    const p = T[j + i], q = T[j1 + i]; return (p + (T[j + i1] - p) * u) * (1 - v) + (q + (T[j1 + i1] - q) * u) * v;
  };
  const fbm = (x, y, o = 4) => { let a = .5, s = 0; for (let k = 0; k < o; k++) { s += a * n2(x + k * 37.7, y + k * 91.3); x *= 2.03; y *= 2.03; a *= .5; } return s / (1 - Math.pow(.5, o)); };
  const clamp = (v, a = 0, b = 1) => v < a ? a : v > b ? b : v, step = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); }, sq = v => v * v;

  // ---------- colors, linear ----------
  const DAY = {
    head: [1.0, .90, .74], tail: [.95, .045, .02], sky: [.30, .52, .55], glow: [.74, .74, .52], glow2: [.115, .27, .285], high: [.0025, .0062, .0078], amb: .020, beam: 1, back: 1, stars: 1, haze: [.020, .040, .042],
  }, NIGHT = {
    head: [1.0, .66, .36], tail: [.95, .040, .012], sky: [.55, .30, .18], glow: [.20, .075, .028], glow2: [.028, .010, .005], high: [.0016, .0010, .0007], amb: .0065, beam: .17, back: .30, stars: .25, haze: [.007, .0035, .002],
  };
  const ASPH = [.120, .116, .110], GRASS = [.230, .215, .115], SOIL = [.055, .050, .040], PAINT = [.86, .84, .76];
  const LUT = new Uint8ClampedArray(4097); // linear 0..1 in 4096 steps, to 8 bit
  const enc = v => { v = v <= .0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - .055; return v * 255; };

  function ground(o, lit) {
    const { w, h, R, hz } = o, W = w * 2, H = h * 2, cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const cx = cv.getContext('2d', { willReadFrequently: true }), im = cx.createImageData(W, H), D = im.data, P = o.night ? NIGHT : DAY, on = o.light !== 'off', hn = R.hn;
    const front = R.car - R.plateH / 2, rear = R.car + R.plateH / 2, land = w > h;
    // the road goes on past the last mark and narrows to nothing at the horizon
    const half = y => Math.max(.3, R.hw(y));
    // V: every row of pixels is a longer piece of ground the farther it is
    const VV = new Float32Array(H); { let v = 0; const j0 = Math.round(front * 2); for (let j = j0; j >= 0; j--) { v += .5 / Math.pow(Math.max(.05, half(j / 2) / hn), 1.25); VV[j] = v; } v = 0; for (let j = j0; j < H; j++) { v -= .5 / Math.pow(half(j / 2) / hn, 1.25); VV[j] = v; } }
    const marks = R.lines.map(l => [l.y, 1]).concat(R.ticks.map(y => [y, 0]));
    const ridge = x => 1.5 + 7.5 * sq(fbm(x * .011 + 3.1, .5, 3)) * 2 + 1.6 * n2(x * .22, 9.5) * step(.35, .7, n2(x * .03, 4.2)) + 1.1 * n2(x * .7, 2.5) * step(.4, .7, n2(x * .03, 4.2));
    const DU = o.dusk ?? 1; let seed = 7; const rnd = () => ((seed = (seed * 1664525 + 1013904223) >>> 0) / 4294967296);
    const tint = o.tint === 'white' ? [1, .95, .86] : o.night ? [1, .50, .12] : [1, .56, .11];

    for (let j = 0; j < H; j++) {
      const y = (j + .5) / 2, v = VV[j], up = y < R.car;
      const s = half(Math.max(y, hz + .5)) / hn, mark = marks.find(m => Math.abs(m[0] - y) < (m[1] ? .95 : .7)), below = step(R.bot + 34, R.bot - 40, y);
      const t = front - y; // dp in front of the bumper
      const b = y - rear;  // dp behind the tail lamp
      for (let i = 0; i < W; i++) {
        const x = (i + .5) / 2; let r = 0, g = 0, bl = 0;
        const top = hz - ridge(x);
        if (y < top && !lit) { // ---------- sky ----------
          // the last glow lies low behind the hills, to the right of the road, where no figure stands
          const e = top - y, off = (x - w * (land ? .60 : .60)) / (land ? 250 : 76), near = Math.exp(-off * off), k1 = Math.exp(-e / (land ? 4 : 6)) * (.10 + .90 * near), k2 = Math.exp(-e / (land ? 12 : 22)) * (.30 + .70 * near);
          const c = fbm(x * .012 + 11, y * .085 + e * .01, 4), cloud = step(.50, .68, c) * step(2, 14, e), thin = 1 - .78 * cloud;
          r = P.high[0] + (P.glow[0] * k1 * .52 * DU + P.glow2[0] * k2 * .38 * DU) * thin; g = P.high[1] + (P.glow[1] * k1 * .52 * DU + P.glow2[1] * k2 * .38 * DU) * thin; bl = P.high[2] + (P.glow[2] * k1 * .52 * DU + P.glow2[2] * k2 * .38 * DU) * thin;
          // clouds catch a little of it from below
          const rim = step(.44, .50, c) * (1 - step(.50, .57, c)) * step(4, 18, e) * near * Math.exp(-e / 40) * .035 * DU; r += rim * P.glow[0]; g += rim * P.glow[1]; bl += rim * P.glow[2];
        } else if (y < hz && !lit) { // ---------- the hills ----------
          const d = (y - top) / 8; r = P.haze[0] * .10 * (1 - d * .4); g = P.haze[1] * .10 * (1 - d * .4); bl = P.haze[2] * .10 * (1 - d * .4);
        } else if (y >= hz) { // ---------- the ground ----------
          const U = (x - R.cx) / s, a = Math.abs(U), road = a < hn, fine = clamp((s - .28) / .5), yy = y - hz;
          let A0, A1, A2, bump = 1, spec = 0;
          if (road) {
            // asphalt: stones, tar, two worn tracks
            const g1 = n2(U * 2.2 + 200, v * 2.2), g2 = n2(U * 1.05, v * 1.0 + 70), big = fbm(U * .05 + 5, v * .035, 3), track = Math.exp(-sq((a - 15) / 5.5));
            const grain = 1 + fine * ((g1 - .5) * 1.0 + (g2 - .5) * .55); let k = grain * (.78 + .5 * big) * (1 + .16 * track);
            const seam = Math.abs(U + 3.2 + 3 * n2(v * .06, 3.3) - 1.5) < .32 && n2(v * .02, 8.8) > .52 ? .45 : 1; k *= seam;
            A0 = ASPH[0] * k; A1 = ASPH[1] * k; A2 = ASPH[2] * k; if (g1 > .9 && fine > .3) spec = (g1 - .9) * 3.2;
            // paint: the lines at the edges, the measuring lines across, all of it worn
            const wear = fbm(U * .55 + 40, v * .42 + 9, 3), edge = Math.abs(a - (hn - 3.4)) < 1.15 + .35 * (n2(v * .35, U > 0 ? 1.5 : 6.5) - .5);
            let p = edge ? step(.24, .44, wear) * .95 : 0;
            if (mark) p = Math.max(p, mark[1] ? (a < hn - 6 ? step(.26, .46, wear) * .8 : 0) : (a < hn - 6 && a > hn - 14 ? step(.28, .46, wear) * .62 : 0));
            if (p) { const q = .82 + .3 * g2; A0 += (PAINT[0] * q - A0) * p; A1 += (PAINT[1] * q - A1) * p; A2 += (PAINT[2] * q - A2) * p; }
          } else {
            // gravel, a strip of tall grass, then a field in rows that all run to the end of the road. Light comes low from the car, so every row has a bright flank.
            const e = a - hn, sg = Math.sign(U), gx = U * .74, gy = v * .17, h1 = n2(gx, gy) * .55 + n2(gx * 2.1 + 9, gy * 2.4) * .45, h2 = n2(gx - .5 * sg, gy - .16) * .55 + n2(gx * 2.1 + 9 - sg, gy * 2.4 - .4) * .45;
            const soft = fbm(U * .020 + 60, v * .010 + 20, 3), gr = step(1, 9 + 6 * n2(v * .05, 2.2), e), stones = .6 + .8 * n2(U * 1.4 + 3, v * 1.4);
            // fields: long parcels, each with its own crop and its own light, a dark hedge between them
            const fld = step(24 + 10 * n2(v * .02, 7.7), 48, e), bend = 26 * (fbm(v * .0035 + 3, U * .0016, 2) - .5), pv = v * .0052 + .16 * n2(U * .006, 4.4) + (U > 0 ? .30 : .74), pu = (e + bend) / 230, pi = Math.floor(pv), pj = Math.floor(pu);
            const crops = n2(pi * 7.31 + .5 * sg, pj * 3.17 + 1.5), hedge = 1 - .42 * Math.exp(-sq(Math.min(pv - pi, 1 - pv + pi) / (.010 / Math.max(.35, s))));
            const ph = (e + bend) / (7.5 + 4 * crops), fr = ph - Math.floor(ph), rowk = .5 + .5 * Math.cos(6.2832 * (fr - .30)), keep = clamp((s - .30) / .45) * (.35 + .65 * step(.25, .75, crops));
            const tall = (.42 + .95 * h1) * (.72 + .62 * soft), crop = (.62 + .52 * (rowk - .5) * keep) * (.70 + .46 * h1) * (.42 + .80 * crops) * (.72 + .5 * soft) * hedge;
            bump = 1 + fine * clamp((h1 - h2) * 3.0, -.8, 1.4) * (1 - .55 * fld) + fld * keep * .42 * (rowk - .42); const k = tall + (crop - tall) * fld, m = .9 + .2 * soft;
            A0 = SOIL[0] * stones * (1 - gr) * 1.5 + GRASS[0] * k * gr * m; A1 = SOIL[1] * stones * (1 - gr) * 1.5 + GRASS[1] * k * gr; A2 = SOIL[2] * stones * (1 - gr) * 1.5 + GRASS[2] * k * gr;
          }
          if (lit) { const k = 2.0 * (.55 + .45 * bump) + spec; r = A0 * k * tint[0]; g = A1 * k * tint[1]; bl = A2 * k * tint[2]; }
          else {
            // last light of the sky: flat, cool, a little stronger towards the glow
            const am = P.amb * (.95 + 1.4 * Math.exp(-yy / 120)) * below; r = A0 * P.sky[0] * am * 4; g = A1 * P.sky[1] * am * 4; bl = A2 * P.sky[2] * am * 4;
            if (road) { const sh = .030 * Math.exp(-yy / 46) + .006 * Math.exp(-yy / 150); r += P.glow[0] * sh * .55; g += P.glow[1] * sh * .62; bl += P.glow[2] * sh * .74; } // far asphalt mirrors the sky
            if (on) {
              if (t > -3) { // headlight: two lamps, a bright field in front of them, a long finger down the road, a soft spill to the sides
                const q = Math.max(0, t), W1 = 8 + .40 * q, c = 20 + q * .02, rise = 1 - Math.exp(-(q + 1.2) / 10);
                const two = Math.exp(-sq((U - c - q * .05) / W1)) + .92 * Math.exp(-sq((U + c + q * .01) / W1));
                const field = two * rise * (.92 / (1 + sq(q / 72)) + .07 * Math.exp(-q / 170)), far = Math.exp(-sq(U / (22 + q * .10))) * .22 * Math.exp(-q / 150) * rise;
                const wide = Math.abs(U) - 20, cone = wide <= 0 ? 1 : step(2.9, .9, wide / (q + 7)), spill = rise * cone * .80 * Math.exp(-sq((U - 18) / (76 + q * .95))) / (1 + sq(q / 92));
                const shade = U < -hn ? .20 + .16 * Math.exp((U + hn) / 9) : 1; const I = (field * .95 + far + spill) * shade * P.beam * 1.02, k = I * bump; r += (A0 + spec) * k * P.head[0]; g += (A1 + spec) * k * P.head[1]; bl += (A2 + spec) * k * P.head[2];
                // the air itself, very thin
                const air = (field * .006 + spill * .004) * P.beam; r += air * P.head[0]; g += air * P.head[1]; bl += air * P.head[2];
              } else if (t < 0) { const k = .05 * Math.exp(-sq((U) / 60)) * Math.exp(t / 30) * P.beam * bump; r += A0 * k; g += A1 * k; bl += A2 * k; }
              if (b > -26) { // tail light
                const q = Math.max(0, b), W2 = 25 + .34 * q, I = Math.exp(-sq(U / W2)) * .60 * Math.exp(-q / 40) * (b < 0 ? Math.exp(b / 9) : 1) * P.back, k = I * (.5 + .5 * bump);
                r += (A0 + .02) * k * P.tail[0]; g += (A0 + .02) * k * P.tail[1]; bl += (A0 + .02) * k * P.tail[2];
              }
            }
            // evening mist over the far land
            const mist = Math.exp(-yy / 26) * (.45 + .9 * fbm(x * .013, y * .06 + 30, 3)) * .5 + Math.exp(-yy / 95) * step(.46, .72, fbm(x * .010 + 77, y * .045, 3)) * .20;
            const gl = Math.exp(-sq((x - w * .60) / (land ? 330 : 120))) * Math.exp(-yy / 20) * .022 * DU; r += P.glow[0] * gl; g += P.glow[1] * gl; bl += P.glow[2] * gl;
            r += P.haze[0] * mist; g += P.haze[1] * mist; bl += P.haze[2] * mist;
          }
        }
        const z = (j * W + i) * 4, d = rnd() - .5;
        D[z] = enc(r > 1 ? 1 : r) + d; D[z + 1] = enc(g > 1 ? 1 : g) + d; D[z + 2] = enc(bl > 1 ? 1 : bl) + d; D[z + 3] = 255;
      }
    }
    cx.putImageData(im, 0, 0); cx.scale(2, 2); if (!lit) { town(cx, o, P); posts(cx, o, P, on); car(cx, o, P, on); } return cv;
  }

  // ---------- drawn by hand on top of the ground ----------
  const rgb = (c, a = 1) => `rgba(${c.map(v => Math.round(clamp(enc(clamp(v)), 0, 255))).join(',')},${a})`;
  const spot = (cx, x, y, rx, ry, c, a) => { cx.save(); cx.translate(x, y); cx.scale(1, ry / rx); const g = cx.createRadialGradient(0, 0, 0, 0, 0, rx); for (const [p, k] of [[0, 1], [.18, .62], [.42, .24], [.7, .06], [1, 0]]) g.addColorStop(p, rgb(c, a * k)); cx.globalCompositeOperation = 'lighter'; cx.fillStyle = g; cx.fillRect(-rx, -rx, 2 * rx, 2 * rx); cx.restore(); };
  // A few windows of a far town, where the glow is
  function town(cx, o, P) {
    const { w, hz } = o; if (o.light === 'off' && 0) return;
    for (const [dx, dy, a] of [[118, .5, .9], [124, .2, .6], [127, .9, .8], [139, .3, .5], [146, .8, .35], [214, .6, .4], [219, .4, .55], [-37, .5, .5]]) { const x = o.R.cx + dx, y = hz - 1.2 - dy; if (x > w - 4 || x < 4) continue; spot(cx, x, y, 3.4, 2.4, [.9, .62, .34], .30 * a * (P.stars * .75 + .25)); cx.fillStyle = rgb([.95, .74, .46], .75 * a * (P.stars * .75 + .25)); cx.fillRect(x - .4, y - .4, .8, .8); }
  }
  // A post with a reflector at every measured line, on the right; the figure stands on the left: near ones stand in the beam, far ones are a string of points. Behind the car they answer the tail light.
  function posts(cx, o, P, on) {
    const { R } = o, front = R.car - R.plateH / 2;
    for (const l of R.lines) { const f = 1;
      const s = R.hw(l.y) / R.hn, x = R.cx + f * (R.hw(l.y) + 5.2 * s + 1), y = l.y, up = y < R.car, d = up ? front - y : y - R.car - R.plateH / 2, H = 14 * s, W = Math.max(1, 2.6 * s);
      const k = on ? (up ? (.16 + .84 / (1 + sq(d / 95))) * P.beam : .50 * Math.exp(-d / 70) * P.back) : 0, col = up ? P.head : P.tail;
      cx.fillStyle = 'rgba(0,0,0,.5)'; cx.fillRect(x + (f > 0 ? 0 : -W * 1.2), y - 1, W * 1.6, 1.8);
      const body = P.sky.map((v, i) => v * P.amb * 2.4 + col[i] * k * .40); cx.fillStyle = rgb(body); cx.fillRect(x - W / 2, y - H, W, H);
      cx.fillStyle = 'rgba(0,0,0,.55)'; cx.fillRect(x - W / 2, y - H * .80, W, H * .34);
      const c = up ? [1, .95, .86] : [1, .10, .05], g = on ? (up ? (.55 + .45 / (1 + sq(d / 120))) * Math.sqrt(P.beam) : (.30 + .45 * Math.exp(-d / 90)) * P.back) : .10; // a reflector sends light straight back: it stays bright far away
      spot(cx, x, y - H * .63, 9 * s + 2.5, 9 * s + 2.5, c, .55 * g); cx.fillStyle = rgb(c, g); cx.fillRect(x - W * .42, y - H * .78, W * .84, Math.max(1.2, H * .28));
    }
  }
  // Your car, from above and behind. The speed stands on its roof.
  function car(cx, o, P, on) {
    const { R } = o, w = R.plateW, h = R.plateH, x = R.cx - w / 2, y = R.car - h / 2, m = R.cx, n = P === NIGHT ? .42 : 1;
    const body = (q = 0) => { const p = new Path2D(), l = x + q, r = x + w - q, t = y + q, b = y + h - q; p.moveTo(m, t); p.bezierCurveTo(m + w * .27, t, r - 2, t + 3, r - .5, t + h * .17); p.bezierCurveTo(r + .6, t + h * .34, r, t + h * .62, r - .6, b - h * .13); p.bezierCurveTo(r - 1.2, b - 3, r - 6, b, r - 13, b); p.lineTo(l + 13, b); p.bezierCurveTo(l + 6, b, l + 1.2, b - 3, l + .6, b - h * .13); p.bezierCurveTo(l, t + h * .62, l - .6, t + h * .34, l + .5, t + h * .17); p.bezierCurveTo(l + 2, t + 3, m - w * .27, t, m, t); p.closePath(); return p; };
    // the ground under it is dark
    cx.save(); cx.shadowColor = 'rgba(0,0,0,.95)'; cx.shadowBlur = 14; cx.fillStyle = '#000'; cx.fill(body()); cx.restore();
    const g = cx.createLinearGradient(0, y, 0, y + h); for (const [p, v] of [[0, .050], [.10, .024], [.34, .010], [.72, .008], [1, .016]]) g.addColorStop(p, rgb([v * 1.0 * n, v * (P === NIGHT ? .72 : 1.12) * n, v * (P === NIGHT ? .5 : 1.16) * n])); cx.fillStyle = g; cx.fill(body());
    // a dark roof, calm enough to carry the speed
    const roof = new Path2D(), a = x + 5.5, b = x + w - 5.5, t = y + h * .10, u = y + h * .915; roof.moveTo(m, t - 1); roof.bezierCurveTo(m + w * .24, t - 1, b - 3, t + 1.5, b - .5, t + 8); roof.bezierCurveTo(b + .8, t + 20, b + .8, u - 16, b - 1, u - 6); roof.quadraticCurveTo(b - 2.5, u, b - 11, u); roof.lineTo(a + 11, u); roof.quadraticCurveTo(a + 2.5, u, a + 1, u - 6); roof.bezierCurveTo(a - .8, u - 16, a - .8, t + 20, a + .5, t + 8); roof.bezierCurveTo(a + 3, t + 1.5, m - w * .24, t - 1, m, t - 1); roof.closePath();
    const gg = cx.createLinearGradient(x, y, x + w * .5, y + h); for (const [p, v] of [[0, .0085], [.4, .0040], [1, .0026]]) gg.addColorStop(p, rgb([v * .8 * n, v * n, v * 1.05 * n])); cx.fillStyle = gg; cx.fill(roof);
    const rim = (path, lw, hi, lo) => { const e = cx.createLinearGradient(0, y, 0, y + h); e.addColorStop(0, rgb(P.head.map((v, i) => (v * .55 + P.sky[i] * .3) * hi * n))); e.addColorStop(.30, rgb(P.sky.map(v => v * lo * n))); e.addColorStop(1, rgb(P.sky.map(v => v * lo * .8 * n))); cx.strokeStyle = e; cx.lineWidth = lw; cx.stroke(path); };
    rim(body(.5), 1, on ? .42 : .20, .13); rim(roof, .7, on ? .10 : .06, .028);
    // lamps: two blades in front, one line behind
    const blade = f => { const p = new Path2D(), X = q => m + f * q; p.moveTo(X(w * .24), y + 2.0); p.bezierCurveTo(X(w * .36), y + 2.8, X(w * .455), y + 5, X(w * .478), y + h * .15); p.bezierCurveTo(X(w * .44), y + 7.6, X(w * .34), y + 5.2, X(w * .24), y + 4.0); p.closePath(); return p; };
    for (const f of [-1, 1]) {
      if (on) { spot(cx, m + f * w * .39, y + 3, 24, 17, P.head, .42 * Math.sqrt(P.beam)); spot(cx, m + f * w * .39, y + 3.4, 9, 7, [1, .97, .9], .8 * Math.sqrt(P.beam)); }
      cx.fillStyle = on ? rgb(P === NIGHT ? [.62, .38, .19] : [1, .98, .93]) : rgb([.05, .06, .06]); cx.fill(blade(f));
    }
    const ty = y + h - 4.6, bar = new Path2D(); bar.roundRect(x + 5.5, ty, w - 11, 2.4, 1.2);
    if (on) { spot(cx, m, ty + 2, 40, 16, P.tail, .50 * P.back + .08); cx.fillStyle = rgb(P === NIGHT ? [.42, .020, .008] : [1, .085, .045]); cx.fill(bar); cx.fillStyle = rgb(P === NIGHT ? [.5, .06, .03] : [1, .34, .22], .8); cx.fillRect(x + 8, ty + .8, w - 16, .8); }
    else { cx.fillStyle = rgb([.075, .008, .006]); cx.fill(bar); }
  }
  return { plate: o => ground(o, false), lit: o => ground(o, true), DAY, NIGHT };
})();

/* Keeps the pictures: one set for each size, edition and light. In the app: three bitmaps, painted when the screen opens, off the main thread. */
window.SCENERY = (() => {
  const MEM = {}, lum = (a, z) => { const f = c => (c /= 255) <= .04045 ? c / 12.92 : ((c + .055) / 1.055) ** 2.4; return .2126 * f(a[z]) + .7152 * f(a[z + 1]) + .0722 * f(a[z + 2]); };
  function of(C) {
    const R = C.road, light = C.on ? 'on' : 'off', key = [C.w, C.h, R.top, R.car, R.bot, light, C.night, C.scene.edition].join('|'); if (MEM[key]) return MEM[key];
    const o = { w: C.w, h: C.h, R, hz: R.hz, light, night: C.night, dusk: C.scene.edition === 'lab' && !C.land ? .45 : 1 }, base = SCENE.plate(o), url = c => c.toDataURL('image/jpeg', .93), sig = [C.w, C.h, R.top, R.car, R.bot, C.night, 'lit'].join('|');
    const lit = MEM[sig] ??= { amber: url(SCENE.lit({ ...o, tint: 'lead' })), white: url(SCENE.lit({ ...o, tint: 'white' })) };
    const px = base.getContext('2d').getImageData(0, 0, C.w * 2, C.h * 2).data;
    // For the checks: every text that stands straight on the picture is told the brightest ground under it (the lightest 3 % left out).
    const ground = el => { const box = el.querySelector('svg').getBoundingClientRect(), k = C.w / (box.width || C.w);
      for (const t of el.querySelectorAll('text')) { if (t.closest('[data-bg]')) continue; const b = t.getBoundingClientRect(), L = [];
        for (let y = Math.max(0, (b.top - box.top) * k + b.height * k * .2); y < (b.bottom - box.top) * k - b.height * k * .2; y += 1) for (let x = Math.max(0, (b.left - box.left) * k); x < (b.right - box.left) * k; x += 1) { const z = (Math.floor(y * 2) * C.w * 2 + Math.floor(x * 2)) * 4; if (z < px.length) L.push([lum(px, z), z]); }
        if (!L.length) continue; L.sort((p, q) => p[0] - q[0]); const z = L[Math.floor(L.length * .97)][1]; t.dataset.bg = '#' + [0, 1, 2].map(i => px[z + i].toString(16).padStart(2, '0')).join(''); } };
    return MEM[key] = { key, base: url(base), ...lit, ground };
  }
  return { of, ready: () => Promise.all(Object.values(MEM).flatMap(m => [m.base, m.amber, m.white]).filter(Boolean).map(u => { const i = new Image(); i.src = u; return i.decode(); })) };
})();
