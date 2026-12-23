/* HK.streets({ w, h, theme, seed }) -> SVG string of an invented dark or light street map, north up. Looks like Stadia Alidade Smooth (Dark) at about zoom 15; Juniper Rd runs straight up through the centre (w/2, h/2). The road names are in <g data-kit>, so the frame checker skips them. */
window.HK = window.HK || {}; HK.streets = ({ w = 412, h = 915, theme = 'dark', seed = 1 } = {}) => {
  const C = theme === 'dark'
    ? { land: '#262627', built: '#2a2a2b', house: '#2f2f30', park: '#242a26', path: '#303833', water: '#191b1e', minor: '#363638', mid: '#414143', art: '#48484a', artCase: '#1f1f20', hwy: '#545457', hwyCase: '#19191a', text: '#8f8f92' }
    : { land: '#f0f0ee', built: '#ebebe8', house: '#e2e2df', park: '#dde6da', path: '#eef2ec', water: '#c7d1d6', minor: '#ffffff', mid: '#ffffff', art: '#ffffff', artCase: '#d8d8d4', hwy: '#ffffff', hwyCase: '#bfbfbb', text: '#77777a' };
  const rnd = (a, b = 0, c = 0) => { let x = Math.imul(seed * 374761 + a * 668265263 + b * 2147483647 + c * 1274126177 | 0, 0x2c1b3c6d); x = Math.imul(x ^ x >>> 15, 0x297a2d39); x ^= x >>> 16; return (x >>> 0) / 4294967296; };
  const n = v => Math.round(v * 10) / 10, X = w / 2, Y = h / 2, far = Math.max(1, (Math.max(w, h) / 2 + 60) / 520);

  /* Major lines, in dp from the centre. Ends are pushed out for very large pictures. */
  const line = (id, pts, keep) => {
    const p = pts.map(([x, y], i) => (i === 0 || i === pts.length - 1) ? [x * far, y * far] : i === keep ? [x, y] : [x + (rnd(id, i, 1) - .5) * 16, y + (rnd(id, i, 2) - .5) * 16]);
    let d = `M${n(p[0][0] + X)} ${n(p[0][1] + Y)}`; const s = [p[0]];
    for (let i = 0; i < p.length - 1; i++) {
      const a = p[i - 1] || p[i], b = p[i], c = p[i + 1], e = p[i + 2] || c;
      const c1 = [b[0] + (c[0] - a[0]) / 6, b[1] + (c[1] - a[1]) / 6], c2 = [c[0] - (e[0] - b[0]) / 6, c[1] - (e[1] - b[1]) / 6];
      d += `C${[c1, c2, c].map(q => n(q[0] + X) + ' ' + n(q[1] + Y)).join(' ')}`;
      for (let k = 1; k <= 24; k++) { const t = k / 24, u = 1 - t; s.push([0, 1].map(j => u * u * u * b[j] + 3 * u * u * t * c1[j] + 3 * u * t * t * c2[j] + t * t * t * c[j])); }
    }
    return { d, s };
  };
  const hwy = line(1, [[-640, 440], [-330, 268], [-150, 165], [20, 45], [140, -75], [235, -215], [300, -370], [380, -640]]);
  const juniper = line(2, [[14, -640], [8, -390], [-2, -190], [0, -90], [0, 0], [0, 100], [2, 210], [-14, 350], [-10, 640]], 4);
  const mill = line(3, [[-640, -118], [-330, -112], [-150, -92], [0, -90], [170, -88], [300, -60], [430, -52], [640, -58]], 3);
  const river = line(4, [[-640, -250], [-390, -215], [-285, -130], [-190, -52], [-112, 6], [-70, 82], [12, 134], [82, 205], [108, 300], [190, 378], [230, 640]]);
  const creek = line(5, [[-640, -292], [-385, -252], [-258, -160], [-160, -82], [-80, -30], [-36, 48], [40, 100], [116, 184], [142, 280], [222, 348], [300, 430], [420, 640]]);
  const south = line(6, [[-640, 290], [-300, 282], [-150, 262], [-14, 262], [120, 258], [290, 268], [640, 240]]);
  const north = line(7, [[-640, -330], [-300, -318], [-100, -300], [10, -296], [180, -300], [272, -284], [460, -250], [640, -255]]);
  const east = line(8, [[196, -640], [190, -300], [186, -90], [188, 90], [178, 262], [196, 430], [200, 640]]);

  const dist = (x, y, l) => { let m = 1e9; const s = l.s; for (let i = 1; i < s.length; i++) { const [ax, ay] = s[i - 1], dx = s[i][0] - ax, dy = s[i][1] - ay, t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy || 1))); m = Math.min(m, Math.hypot(x - ax - t * dx, y - ay - t * dy)); } return m; };
  /* Which side of a west-to-east (or south-to-north) line: true above or left of it. */
  const above = (x, y, l) => { const s = l.s; let i = 1; while (i < s.length - 1 && s[i][0] < x) i++; const [ax, ay] = s[i - 1], [bx, by] = s[i]; return y < ay + (by - ay) * (x - ax) / (bx - ax || 1); };
  const inPoly = (x, y, p) => p.reduce((c, a, i) => { const b = p[(i + p.length - 1) % p.length]; return (a[1] > y) !== (b[1] > y) && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0] ? !c : c; }, false);
  const park = [[-150, -2], [-118, 8], [-76, 82], [-8, 133], [-9, 196], [-60, 204], [-62, 236], [-128, 232], [-156, 150], [-176, 60]];
  const park2 = [[196, -286], [262, -284], [258, -218], [224, -196], [194, -200]];
  const pts = p => 'M' + p.map(q => n(q[0] + X) + ' ' + n(q[1] + Y)).join('L') + 'Z';

  /* Residential districts: each has its own grid angle, origin and block size. */
  const district = (x, y) => above(x, y, hwy) ? (above(x, y, river) ? (x < 0 ? 0 : 1) : (x < -40 && y > -20 ? 2 : 1)) : (above(x, y, river) ? 3 : x < 0 ? 2 : 4);
  const G = [[-3, 58, 40, -22, -14], [1, 46, 62, 4, -13], [31, 40, 66, 0, 5], [-40, 44, 58, 6, 12], [0, 66, 38, 24, 6]];
  const blocked = (x, y) => dist(x, y, hwy) < 21 || dist(x, y, river) < 17 || inPoly(x, y, park) || inPoly(x, y, park2);
  const majors = [juniper, mill, creek, south, north, east];
  let minor = '', mids = '', houses = '', built = '';
  G.forEach(([deg, gx, gy, ox, oy], g) => {
    const a = deg * Math.PI / 180, co = Math.cos(a), si = Math.sin(a), at = (u, v) => [u * co - v * si, u * si + v * co];
    const R = Math.hypot(X, Y) + 80, I = Math.ceil(R / gx), J = Math.ceil(R / gy);
    const U = i => ox + i * gx + (rnd(g, i, 3) - .5) * gx * .22, V = j => oy + j * gy + (rnd(g, j, 4) - .5) * gy * .2;
    const kept = [], id = q => Math.round(q[0]) + ',' + Math.round(q[1]), uses = {};
    const seen = q => Math.abs(q[0]) < X + 8 && Math.abs(q[1]) < Y + 8;
    const edge = (p, q, key, big) => {
      const m = [(p[0] + q[0]) / 2, (p[1] + q[1]) / 2];
      if (!(seen(p) || seen(q)) || district(...m) !== g) return;
      if ([0, .25, .5, .75, 1].some(t => blocked(p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t))) return;
      if (majors.some(l => [p, m, q].every(t => dist(...t, l) < 17))) return; /* would run alongside */
      if (!big && rnd(g, key, 5) < .13) return;
      kept.push([p, q, big]);
    };
    for (let i = -I; i <= I; i++) for (let j = -J; j <= J; j++) {
      const p = at(U(i), V(j)), key = (i + 99) * 397 + j;
      edge(p, at(U(i + 1), V(j)), key * 2, ((j % 6) + 6) % 6 === 3);
      edge(p, at(U(i), V(j + 1)), key * 2 + 1, ((i % 5) + 5) % 5 === 2);
      const uc = (U(i) + U(i + 1)) / 2, vc = (V(j) + V(j + 1)) / 2, c = at(uc, vc);
      if (!seen(c) || district(...c) !== g || blocked(...c) || dist(...c, hwy) < 46 || dist(...c, river) < 34 || [...majors].some(l => dist(...c, l) < 24)) continue;
      const r = rnd(g, key, 6), bw = U(i + 1) - U(i), bh = V(j + 1) - V(j);
      if (r < .05) built += pts([[-1, -1], [1, -1], [1, 1], [-1, 1]].map(([s, t]) => at(uc + s * (bw / 2 - 3), vc + t * (bh / 2 - 3))));
      else if (r < .6) {
        const wide = bw > bh, len = (wide ? bw : bh) - 12;
        for (let k = 0, o = 0; o < len - 6; k++) {
          const l = 5 + rnd(g, key, 10 + k) * 6;
          for (const side of [-1, 1]) if (rnd(g, key * side, 30 + k) < .7) {
            const u0 = wide ? o - len / 2 : side * bw / 4 - 3, v0 = wide ? side * bh / 4 - 3 : o - len / 2, du = wide ? l : 6, dv = wide ? 6 : l;
            const q = at(uc + u0, vc + v0), e = [at(du, 0), at(0, dv)];
            if (houses.length < 17000) houses += `M${Math.round(q[0] + X)} ${Math.round(q[1] + Y)}l${n(e[0][0])} ${n(e[0][1])} ${n(e[1][0])} ${n(e[1][1])} ${n(-e[0][0])} ${n(-e[0][1])}z`;
          }
          o += l + 3;
        }
      }
    }
    /* No orphan pieces: a street must meet another one or a larger road. */
    kept.forEach(([p, q]) => [p, q].forEach(t => uses[id(t)] = (uses[id(t)] || 0) + 1));
    for (const [p, q, big] of kept) {
      if (uses[id(p)] < 2 && uses[id(q)] < 2 && !majors.some(l => dist(...p, l) < 8 || dist(...q, l) < 8)) continue;
      const s = `M${Math.round(p[0] + X)} ${Math.round(p[1] + Y)}l${Math.round(q[0] - p[0])} ${Math.round(q[1] - p[1])}`;
      big ? mids += s : minor += s;
    }
  });
  /* A shopping block by the Juniper and Mill junction, and curving lanes off the collectors. */
  built += pts([[10, -80], [62, -79], [62, -36], [10, -38]]);
  houses += pts([[16, -73], [52, -72], [52, -58], [16, -59]]) + pts([[36, -52], [56, -52], [56, -42], [36, -42]]);
  const at2 = (x, y) => `${n(x + X)} ${n(y + Y)}`;
  minor += `M${at2(0, 62)}C${at2(34, 62)} ${at2(40, 80)} ${at2(62, 84)}S${at2(104, 66)} ${at2(128, 76)}M${at2(-62, 262)}C${at2(-60, 232)} ${at2(-40, 222)} ${at2(-34, 205)}a9 9 0 1 0 1-2`;

  const d = l => l.d, P = (dd, col, wd, extra = '') => `<path d="${dd}" stroke="${col}" stroke-width="${wd}"${extra}/>`;
  /* The divided highway: the same line twice, 5 dp to each side. */
  const side = o => 'M' + hwy.s.filter((_, i) => i % 4 === 0).map((p, i, s) => { const a = s[Math.max(0, i - 1)], b = s[Math.min(s.length - 1, i + 1)], L = Math.hypot(b[0] - a[0], b[1] - a[1]) || 1; return `${n(p[0] - (b[1] - a[1]) / L * o + X)} ${n(p[1] + (b[0] - a[0]) / L * o + Y)}`; }).join('L');
  const lanes = side(-4.6) + side(4.6);
  /* Slip roads of the interchange with Mill St. */
  const cross = mill.s.reduce((b, p) => dist(...p, hwy) < dist(...b, hwy) ? p : b);
  let k = 0; hwy.s.forEach((p, i) => { if (Math.hypot(p[0] - cross[0], p[1] - cross[1]) < Math.hypot(hwy.s[k][0] - cross[0], hwy.s[k][1] - cross[1])) k = i; });
  const [tx, ty] = (() => { const a = hwy.s[k - 2], b = hwy.s[k + 2], L = Math.hypot(b[0] - a[0], b[1] - a[1]); return [(b[0] - a[0]) / L, (b[1] - a[1]) / L]; })();
  const hp = (t, o) => [cross[0] + tx * t - ty * o, cross[1] + ty * t + tx * o];
  let ramps = '';
  const millAt = x => mill.s.reduce((b, p) => Math.abs(p[0] - x) < Math.abs(b[0] - x) ? p : b);
  for (const t of [-1, 1]) for (const o of [-1, 1]) ramps += `M${at2(...hp(t * 96, o * 6))}C${at2(...hp(t * 66, o * 8))} ${at2(...hp(t * 48, o * 24))} ${at2(...millAt(cross[0] + o * -ty * 34 + t * tx * 14))}`;

  const mainD = [juniper, mill].map(d).join(''), colD = [creek, south, north, east].map(d).join('');
  let out = `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" style="display:block"><rect width="${w}" height="${h}" fill="${C.land}"/>`
    + `<path d="${built}" fill="${C.built}"/><path d="${pts(park)}${pts(park2)}" fill="${C.park}"/>`
    + `<g fill="none" stroke-linecap="round" stroke-linejoin="round">`
    + P(`M${at2(-150, 30)}C${at2(-120, 60)} ${at2(-150, 120)} ${at2(-100, 140)}S${at2(-40, 170)} ${at2(-9, 168)}M${at2(-100, 140)}C${at2(-90, 180)} ${at2(-110, 200)} ${at2(-106, 233)}`, C.path, 1.2)
    + P(river.d, C.water, 15) + `<ellipse cx="${n(X - 130)}" cy="${n(Y + 176)}" rx="17" ry="11" fill="${C.water}"/>`
    + `<path d="${houses}" fill="${C.house}"/>`;
  if (theme !== 'dark') out += P(minor, C.artCase, 4.6) + P(mids + colD, C.artCase, 6.4);
  out += P(minor, C.minor, 2.8) + P(mids, C.mid, 4)
    + P(colD, C.artCase, 6.6) + P(mainD, C.artCase, 9.4) + P(colD, C.mid, 4.6) + P(mainD, C.art, 7)
    + P(ramps, C.hwyCase, 5.6) + P(ramps, C.hwy, 3.2)
    + P(lanes, C.hwyCase, 8.4, ' stroke-linecap="butt"') + P(lanes, C.hwy, 5.4) + '</g>';

  /* Names: along the road, at the first listed place where the whole name is inside the picture. */
  const placed = [];
  const name = (text, l, spots, off = 0, most = 1) => {
    let got = 0;
    for (const [px, py] of spots) {
      if (got >= most) break;
      let i = 1; l.s.forEach((p, j) => { if (j && j < l.s.length - 1 && Math.hypot(p[0] - px, p[1] - py) < Math.hypot(l.s[i][0] - px, l.s[i][1] - py)) i = j; });
      const a = l.s[Math.max(0, i - 6)], b = l.s[Math.min(l.s.length - 1, i + 6)];
      let ang = Math.atan2(b[1] - a[1], b[0] - a[0]); if (ang > Math.PI / 2 - .02) ang -= Math.PI; if (ang < -Math.PI / 2 - .02) ang += Math.PI;
      const x = l.s[i][0] + Math.sin(ang) * off, y = l.s[i][1] - Math.cos(ang) * off, half = text.length * 2.8;
      if (Math.abs(x) + Math.abs(Math.cos(ang)) * half + 8 > X || Math.abs(y) + Math.abs(Math.sin(ang)) * half + 8 > Y || placed.some(q => Math.hypot(q[0] - x, q[1] - y) < 70)) continue;
      placed.push([x, y]); got++;
      out += `<text transform="translate(${n(x + X)} ${n(y + Y)}) rotate(${n(ang * 180 / Math.PI)})" y="3.8">${text}</text>`;
    }
  };
  out += `<g data-kit="" font-family="Roboto,'Noto Sans',Arial,sans-serif" font-size="11" font-weight="400" letter-spacing=".2" text-anchor="middle" fill="${C.text}" stroke="${C.land}" stroke-width="2.6" stroke-linejoin="round" style="paint-order:stroke">`;
  name('Highway 9', hwy, [[-95, 128], [185, -135], [-290, 245], [280, -320]], 0, w * h > 5e5 ? 3 : 2);
  name('Juniper Rd', juniper, [[0, -165], [0, 185], [0, -250], [2, 340], [0, 70]], 0, h > 700 ? 2 : 1);
  name('Mill St', mill, [[-105, -92], [125, -88], [-330, -112], [340, -55], [-55, -90]], 0, w > 700 ? 2 : 1);
  name('Old Creek Rd', creek, [[-118, -55], [84, 143], [-215, -125], [138, 225], [-36, 48]], 0, 1);
  return out + '</g></svg>';
};
