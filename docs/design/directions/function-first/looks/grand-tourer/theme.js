/* GRAND TOURER: how it looks. hud.js = where everything stands and what it says. land.js = the static picture behind it. signs.js = the signs of the kinds.
 *
 * One satin body in night blue fills the screen, and it is also the land the car drives through: every step of the scale is a crease that leaves
 * the road and runs away as a ridge. An alert opens the body at its own spot: a SHEET grows out of the mark on the road and becomes the row.
 *   dark satin with a lit upper lip = live      lacquer = acts on you now      sunk = muted or passed      hollow = no longer heard
 * Distance is in the material: a near sheet is solid, lighter and warm along its lower edge, a far one is thin, cool and lets the land through.
 * The leader is lacquer with a body: a light upper lip, one oblique sheen that starts at the mark on the road, a darker lower side. When something
 * closes fast the whole sheet is lacquer.
 * Nothing has an outline. Between two sheets lies a seam of 1.5 dp, and a soft shadow falls downward. Two lights, always the same: the cool last light
 * behind the horizon (upper lips, far folds) and the warm headlights (near, ahead).
 */
window.THEME = {
  name: 'Grand tourer',
  font: { family: "Archivo, 'Roboto Flex', Roboto, sans-serif", cap: .686 },
  // wt weight, wd width axis, ls = letter spacing in em. ONE cut for all figures (100) and ONE for all words (84): a text that does not fit gets smaller or shorter, never narrower (min = wd). Two exceptions, in hud.js: a band such as 100–300 may go down to 84, NEAR and FAR to 90.
  // Three voices in a row: the name is quiet (500), the trend speaks up (700), the certainty states a fact (600).
  type: {
    num:   { wt: 620, wd: 100, min: 100, ls: -.022 }, dash: { wt: 700, wd: 84, min: 84 }, tilde: { wt: 600, wd: 84, min: 84, ls: -.02 }, unit: { wt: 600, wd: 84, min: 84 }, mile: { wt: 640, wd: 84, min: 84, ls: -.005 },
    name:  { wt: 500, wd: 84, min: 84 }, dir: { wt: 600, wd: 84, min: 84 }, trend: { wt: 700, wd: 84, min: 84 }, sure: { wt: 600, wd: 84, min: 84 }, aux: { wt: 540, wd: 84, min: 84 },
    speed: { wt: 640, wd: 100, min: 100, ls: -.03 }, scale: { wt: 530, wd: 71, min: 71 }, label: { wt: 600, wd: 84, min: 84 },
    title: { wt: 640, wd: 84, min: 84 }, body: { wt: 520, wd: 84, min: 84 }, hero: { wt: 560, wd: 100, min: 100, ls: -.025 },
    key:   { wt: 640, wd: 84, min: 84 }, keySub: { wt: 540, wd: 84, min: 84 },
  },
  // other, ring: three sizes for three distances, under 1,000 ft, up to a mile, farther. The leader is always at least 1.25 times the largest other number: hud.js caps the others.
  size: {
    hero:  { lead: 136, other: 136, quiet: 104, name: 28, dir: 24, trend: 44, sure: 28, ring: 96 },
    panel: { lead: 150, other: 150, quiet: 110, name: 30, dir: 25, trend: 44, sure: 30, ring: 128 },
    tall:  { lead: 78,  other: [62, 58, 48], quiet: 50, name: 23, dir: 21, trend: 25, sure: 23, ring: [74, 68, 58] },
    slot:  { lead: 78,  other: [58, 52, 44], quiet: 44, name: 20, dir: 20, trend: 22, sure: 21, ring: [68, 62, 52] },
    tight: { lead: 60,  other: [44, 44, 40], quiet: 40, name: 20, dir: 19, trend: 21, sure: 20, ring: [50, 48, 44] },
    low:   { lead: 52,  other: [40, 40, 36], quiet: 36, name: 20, dir: 19, trend: 19, sure: 19, ring: [48, 45, 41] },
    wide:  { lead: 74,  other: [58, 52, 44], quiet: 44, name: 21, dir: 21, trend: 22, sure: 21, ring: [56, 52, 45] },
    wideTall: { lead: 104, other: [80, 72, 58], quiet: 57, name: 25, dir: 23, trend: 27, sure: 23, ring: [84, 78, 66] },
    silent: { slot: 52, tight: 40, tall: 57, hero: 104, ago: 24 },
    unit: { ft: [.29, 20], mi: [.42, 26] },
    scale: 19, head: 25, zone: 21, calm: 52,
  },
  gap: { row: 2, margin: 8, seam: 3, key: 8, keyStop: 12 },
  shape: {
    key: 26, plate: 9, scale: 1, seam: 1.5, lip: .75,
    bar: [16, 6], barLead: [20, 8], slabEnd: 2.5, guess: 3.5, guessLead: 5, guessOut: 3, thread: 2, ribbon: 8, sheetCut: 18,
  },
  tone: {
    day: {
      bg: '#04060a', gap: '#04060a', wake: ['#fff3e2', .85],
      land: { paint: [.21, .38, .76], sky: [.42, .66, 1.10], dusk: [.016, .038, .105], lamp: [1.10, .88, .56], skyA: 1.0, skyB: .75, skyH: [8, 50], busy: .29, body: .080, edge: .66, back: .46, haze: .135, beam: .62, road: .016, beamRoad: .90, curb: .40, grain: .10, off: .45, contour: .085 },
      scale: '#7f8b99', tick: '#8793a1', label: '#cfd8e2', reach: '#fff0d8',
      face: ['#131a23', '#05080c'], bezel: '#0a0f15', bezelTick: '#56616e', rim: ['#fff6e8', '#5d6a79'], speed: '#ffffff', speedUnit: '#d3dbe4',
      mark: ['#ff8a45', '#f2f6fa', '#8f99a5'], hot: '#fff4e8', slab: ['#ff7a36', '#93a3b6', '#4f5863'], close: '#ff8a45', line: ['#f3f7fb', '#8b97a5'], halo: '#dfeaf6', zone: ['#a9c6e8', .075],
      // the leader: ember = the sheet from the road to the edge; hot = lip, body, lower side of the lacquer. at, hotAt = the place behind the words that is worst for them
      lead:  { ember: ['#6b2a12', '#28272f', '#1b222c'], edge: ['#ffc79a', '#ff8a4a'], hot: ['#ffb07c', '#ff7a36', '#d9510f'], hotInk: '#0d0300', hotAt: '#ff7a36', hotOff: '#c4530f', ink: '#ffffff', name: '#ffe4d2', disc: '#0e0a0a', track: '#3a2018', tick: '#a4592f', lit: '#ff9150', off: '#6d4a3c', at: '#4a2a22', spill: '#ff6a24' },
      // sheets, by distance: face, how solid, words, name, upper lip, light of the headlamps along the lower edge
      row:   { face: ['#2e3947', '#1f2936', '#121b27'], alpha: [1, .95, .8], ink: ['#ffffff', '#e2eaf3', '#c3d0e0'], name: ['#dee6ef', '#cdd8e3', '#c3d0de'], edge: ['#fff1dc', '#cfdcea', '#9fbbdc'], warm: [1, .4, 0], haze: '#6f95c8',
        disc: '#0a0f15', track: ['#2b3746', '#243040', '#1b2634'], tick: '#697686', off: '#5d6a7a', at: ['#36424f', '#26313e', '#1d2734'], lamp: '#ffe3b8', cool: '#a9c6e8' },
      quiet: { face: '#0a0f15', edge: '#4c5763', ink: '#b0bac6', name: '#a7b1bd', disc: '#070a0e', track: '#1a222b', tick: '#46505b', lit: '#a7b1bd', off: '#3d4651', chip: '#26303b', chipInk: '#ffffff', at: '#10161e' },
      key: '#18212c', keyInk: '#ffffff', keySub: '#dbe4ed', keyQuietInk: '#b2bdc9', accent: '#ff8a45', keyGlow: '#ff7a36',
      on: '#f3f6f9', onInk: '#0a0e13', lamp: ['#ffe3b8', '#f3c98a', '#1a1006'], onGlow: '#ffe3b8', deaf: '#f3f6f9', deafInk: '#0a0e13', head: '#ffffff', headSoft: '#e3eaf1', nav: '#b9c3ce',
    },
    // Night is its own light: the sky is out, the body is warm black, only edges and the light in front of the car are left. The brightest thing is the leader's number.
    night: {
      bg: '#000', gap: '#000', wake: ['#ff9c60', .4],
      land: { paint: [.50, .32, .20], sky: [.50, .31, .18], dusk: [.030, .018, .010], lamp: [1.0, .60, .32], skyA: .12, skyB: .24, skyH: [9, 50], busy: .5, body: .009, edge: .14, back: .5, haze: .014, beam: .060, road: .006, beamRoad: .11, curb: .13, grain: .10, off: .5, contour: .013 },
      scale: '#54453a', tick: '#6b5747', label: '#c9b29c', reach: '#ecc6a4',
      face: ['#100b08', '#030201'], bezel: '#060403', bezelTick: '#3d3026', rim: ['#a98563', '#33271e'], speed: '#c2ad98', speedUnit: '#b8a28d',
      mark: ['#f0702c', '#a8927d', '#5f5246'], hot: '#ffdcbd', slab: ['#a03c10', '#5f4f41', '#3a3028'], close: '#d85f22', line: ['#b8a28d', '#5f4e40'], halo: '#8f7862', zone: ['#b08a68', .05],
      lead:  { ember: ['#331204', '#1a0f09', '#100b07'], edge: ['#ff9c60', '#8a4218'], hot: ['#8a3a14', '#5a220a', '#371303'], hotInk: '#ffdcbd', hotAt: '#5e230a', hotOff: '#8a3a12', ink: '#ecc6a4', name: '#dcb594', disc: '#080302', track: '#35160a', tick: '#84431f', lit: '#ff9455', off: '#6e3012', at: '#2a130a', spill: '#a03a0c' },
      row:   { face: ['#17110c', '#0f0b08', '#090605'], alpha: [1, .95, .86], ink: ['#d2bda8', '#c5b09b', '#bfaa95'], name: ['#c3ae99', '#beaa95', '#bba691'], edge: ['#b08a68', '#8f7156', '#6b5747'], warm: [.7, .3, 0], haze: '#4d3626',
        disc: '#050302', track: ['#2b2119', '#241b14', '#1c1510'], tick: '#4d3f33', off: '#4a3d32', at: ['#1b140e', '#140e0a', '#0e0a07'], lamp: '#ffa869', cool: '#7d6450' },
      quiet: { face: '#050403', edge: '#33291f', ink: '#ae9883', name: '#ae9883', disc: '#000', track: '#1d1610', tick: '#3a3028', lit: '#ae9883', off: '#33291f', chip: '#2a211a', chipInk: '#c0ab96', at: '#0a0806' },
      key: '#0f0b08', keyInk: '#c0ab96', keySub: '#b8a28d', keyQuietInk: '#ae9883', accent: '#e86a28', keyGlow: '#c24a14',
      on: '#b8a28d', onInk: '#080503', lamp: ['#d9b48c', '#b98f63', '#140a03'], onGlow: '#8f5a30', deaf: '#ae9883', deafInk: '#080503', head: '#c4af9a', headSoft: '#b8a28d', nav: '#4d3f33',
    },
  },
};

// Letter spacing in em
THEME.spacing = role => THEME.type[role].ls ?? 0;

window.FORMS = (() => {
  const TH = THEME, S = TH.shape, r = v => Math.round(v * 100) / 100;

  // ================= Small helpers =================
  const rect = (x, y, w, h, rad, fill, more = '') => `<rect x="${r(x)}" y="${r(y)}" width="${r(w)}" height="${r(h)}" rx="${r(rad)}" fill="${fill}" ${more}/>`;
  const path = (d, fill, more = '') => `<path d="${d}" fill="${fill}" ${more}/>`;
  const stroke = (d, col, w, more = '') => path(d, 'none', `stroke="${col}" stroke-width="${r(w)}" ${more}`);
  const line = (x0, y0, x1, y1, col, w, more) => stroke(`M${r(x0)} ${r(y0)}L${r(x1)} ${r(y1)}`, col, w, more);
  const icon = (kind, x, y, s, col, mode = 'solid') => `<g transform="translate(${r(x)} ${r(y)}) scale(${r(s / 48)})" color="${col}">${HK.glyph(kind, s < 40 ? mode + '24' : mode)}</g>`;
  // A sign of signs.js. bg = the color it stands on, for what is cut out of it.
  const sign32 = (kind, x, y, s, ink, bg, solid = true) => `<g transform="translate(${r(x)} ${r(y)}) scale(${Math.round(s / 32 * 1000) / 1000})" color="${ink}">${SIGNS.draw(kind, { solid, ink, bg })}</g>`;
  // A gradient between two points of the screen. stops = [[place, color, opacity]]. Returns [definition, url].
  const stops = list => list.map(([p, c, o = 1]) => `<stop offset="${Math.round(p * 1e4) / 1e4}" stop-color="${c}"${o < 1 ? ` stop-opacity="${r(o)}"` : ''}/>`).join('');
  const grad = (C, id, x0, y0, x1, y1, list) => [`<linearGradient id="${C.id}-${id}" gradientUnits="userSpaceOnUse" x1="${r(x0)}" y1="${r(y0)}" x2="${r(x1)}" y2="${r(y1)}">${stops(list)}</linearGradient>`, `url(#${C.id}-${id})`];
  const glow = (C, id, x, y, rx, ry, list) => [`<radialGradient id="${C.id}-${id}" gradientUnits="userSpaceOnUse" cx="0" cy="0" r="1" gradientTransform="translate(${r(x)} ${r(y)}) scale(${r(rx)} ${r(ry)})">${stops(list)}</radialGradient>`, `url(#${C.id}-${id})`];
  // One text. at = the color that really lies behind it (for the checks; the worst place under the text)
  const text = (i, col, at, more = '') => {
    const t = TH.type[i.role];
    return `<text x="${r(i.x)}" y="${r(i.y)}" font-size="${r(i.z)}" text-anchor="${i.a ?? 'start'}" fill="${col}" style="font-weight:${t.wt};font-stretch:${i.wd ?? t.wd}%;letter-spacing:${r(TH.spacing(i.role) * i.z)}px" ${at ? `data-bg="${at}"` : ''} ${more}>${i.s}</text>`;
  };
  // The dark that sets a light mark off from what is under it: soft, about 3 dp, never a line round it
  const veil = (d, col, k = 1, more = '') => [[7, .12], [5, .18], [3, .26], [1.5, .3]].map(([w, a]) => stroke(d, col, w * k, `opacity="${a}" stroke-linejoin="round" ${more}`)).join('');
  // Soft light or shade along an edge: a few wide faint strokes, clipped to one side by the caller (in Compose: one stroke with a BlurMaskFilter)
  const soft = (d, col, list, k = '') => list.map(([w, a], q) => stroke(d, col, w, `opacity="${r(a)}" ${k ? `data-k="${k}${q}"` : ''}`)).join('');
  const onRoad = (C, f, y) => `${r(C.road.cx + f * C.road.hw(y))} ${r(y)}`;
  const piece = (C, y0, y1, f0, f1) => `M${onRoad(C, f0, y0)}L${onRoad(C, f1, y0)}L${onRoad(C, f1, y1)}L${onRoad(C, f0, y1)}Z`;
  const cross = (C, y, f0, f1, col, w, out = 0, more) => line(C.road.cx + f0 * C.road.hw(y) - out, y, C.road.cx + f1 * C.road.hw(y) + out, y, col, w, more);
  const tone = (list, i) => list[i.lead && !i.faint ? 0 : i.quiet ? 2 : 1];
  const chevron = (x, y, w, up, thick) => {
    const k = up ? -1 : 1, h = w * .42;
    return `M${r(x - w / 2)} ${r(y - k * h / 2)}L${r(x)} ${r(y + k * h / 2)}L${r(x + w / 2)} ${r(y - k * h / 2)}v${r(k * thick)}L${r(x)} ${r(y + k * (h / 2 + thick))}L${r(x - w / 2)} ${r(y - k * h / 2 + k * thick)}Z`;
  };

  // The tooth of satin: one small tile of noise, made once. It also keeps long dark gradients from showing steps on 8-bit screens.
  let tile; const grain = C => {
    if (!tile) {
      const cv = document.createElement('canvas'); cv.width = cv.height = 192; const cx = cv.getContext('2d'), im = cx.createImageData(192, 192);
      let s = 7; const rnd = () => (s = s * 16807 % 2147483647) / 2147483647;
      for (let k = 0; k < im.data.length; k += 4) { const v = rnd() + rnd() - 1; im.data[k] = im.data[k + 1] = im.data[k + 2] = v > 0 ? 255 : 0; im.data[k + 3] = Math.abs(v) * 11; }
      cx.putImageData(im, 0, 0); tile = cv.toDataURL();
    }
    return `<pattern id="${C.id}-grain" patternUnits="userSpaceOnUse" width="96" height="96"><image href="${tile}" width="96" height="96"/></pattern>`;
  };

  // ================= The tones of one row, by its distance: step 0 under 1,000 ft, 1 up to a mile, 2 farther =================
  const isHot = i => i.lead && !i.silent && !i.quiet;
  function tones(C, i) {
    const t = C.t; if (i.quiet) return t.quiet; if (isHot(i)) return t.lead;
    const c = t.row, s = i.step ?? 0; return { ...c, ...Object.fromEntries(['face', 'alpha', 'ink', 'name', 'edge', 'track', 'at'].map(k => [k, c[k][s]])), lit: c.ink[s], ...(i.silent ? { at: t.quiet.at, name: c.name[1] } : {}), warm: i.front === false ? 0 : c.warm[s] };
  }

  // ================= The form: from a height at the road to a height at the row =================
  // One edge: level out of the road, one soft curve through the channel, level into the row.
  const flow = (y0, xa, xb, y1) => `H${r(xa)}C${r(xa + (xb - xa) * .56)} ${r(y0)} ${r(xb - (xb - xa) * .56)} ${r(y1)} ${r(xb)} ${r(y1)}`;
  const curb = (C, y) => C.road.cx + C.road.hw(y);
  /* The outline of a sheet: { d, top, low } = the whole, its upper and its lower edge. n = its nose at the road; it ends at the edge of the screen. */
  function sheet(C, i) {
    const n = i.nose, xb = i.x + 7, y1 = i.y + i.h, end = C.w + 2;
    if (n.cut) { // crowded: the row stands alone, a thread or a ribbon leads to it
      const a = S.sheetCut, x = n.cut, top = `M${r(x)} ${r(i.y + a)}C${r(x)} ${r(i.y + a * .4)} ${r(x + a * .4)} ${r(i.y)} ${r(x + a)} ${r(i.y)}H${r(end)}`;
      const low = `M${r(x)} ${r(y1 - a)}C${r(x)} ${r(y1 - a * .4)} ${r(x + a * .4)} ${r(y1)} ${r(x + a)} ${r(y1)}H${r(end)}`;
      return { d: `${top}V${r(y1)}H${r(x + a)}C${r(x + a * .4)} ${r(y1)} ${r(x)} ${r(y1 - a * .4)} ${r(x)} ${r(y1 - a)}Z`, top, low };
    }
    const start = y => n.arc ? n.arc.x + Math.sqrt(Math.max(0, n.arc.r ** 2 - (y - n.arc.y) ** 2)) : n.x ?? C.road.cx + n.f1 * C.road.hw(y) - .5, bend = y => n.arc ? start(y) + 1 : Math.max(start(y), n.x > curb(C, y) ? n.x : curb(C, y) - 1);
    const top = `M${r(start(n.y0))} ${r(n.y0)}${flow(n.y0, bend(n.y0), xb, i.y)}H${r(end)}`, b = bend(n.y1);
    const back = `H${r(xb)}C${r(xb - (xb - b) * .56)} ${r(y1)} ${r(b + (xb - b) * .56)} ${r(n.y1)} ${r(b)} ${r(n.y1)}H${r(start(n.y1))}${n.arc ? `A${r(n.arc.r)} ${r(n.arc.r)} 0 0 0 ${r(start(n.y0))} ${r(n.y0)}` : ''}Z`;
    return { d: `${top}V${r(y1)}${back}`, top, low: `M${r(start(n.y1))} ${r(n.y1)}${flow(n.y1, b, xb, y1)}H${r(end)}` };
  }
  // What parts a sheet from what lies under it: a shadow that falls down only, and the seam. Painted before the sheet, which covers the upper half of both.
  const under = (C, p, k, n) => `<g transform="translate(0 1.5)">${soft(p.low, C.t.gap, [[21, .07], [15, .09], [10, .12], [5, .17]], k + 'gs')}</g>` + (n.cut ? stroke(p.d, C.t.gap, 2 * S.seam, `opacity=".9" data-k="${k}g0"`) : stroke(p.top, C.t.gap, 2 * S.seam, `opacity=".8" data-k="${k}g0"`) + stroke(p.low, C.t.gap, 2 * S.seam, `data-k="${k}g1"`));
  const inside = (C, id, d, k) => `<clipPath id="${C.id}-${id}"><path d="${d}" ${k ? `data-k="${k}c"` : ''}/></clipPath>`;
  const lip = [[22, .020], [13, .032], [6, .055], [2, .10]];

  // A path with one vertical piece in its own lane and round corners
  function lane(l) {
    const { x0, y0, cx, y1, x1 } = l, dy = y1 - y0, a = Math.min(l.a ?? 8, Math.abs(dy) / 2, Math.max(1, cx - x0), Math.max(1, x1 - cx)), s = Math.sign(dy) || 1;
    return Math.abs(dy) < 1 ? `M${r(x0)} ${r(y0)}H${r(x1)}` : `M${r(x0)} ${r(y0)}H${r(cx - a)}Q${r(cx)} ${r(y0)} ${r(cx)} ${r(y0 + s * a)}V${r(y1 - s * a)}Q${r(cx)} ${r(y1)} ${r(cx + a)} ${r(y1)}H${r(x1)}`;
  }

  /* Lacquer: the one hot surface. b = its outline, y0..y1 its height at the row, foot = how much of it lies under its lowest words: only there it may get dark.
     It has a body: a light upper lip, one oblique sheen that starts at the mark on the road, a darker lower side. fall = [x, width]: where it ends softly. */
  function lacquer(C, i, k, b, y0, y1, foot, fall, from) {
    const c = C.t.lead, h = y1 - y0, low = Math.min(h * .18, Math.max(3, foot)), id = k + 'L', night = C.night, a = Math.tan(24 * Math.PI / 180), xs = from + 8, ym = (y0 + y1) / 2;
    const sheen = grad(C, id + 'g', xs, ym, xs + 122, ym + 122 * a, [[0, '#ffffff', 0], [.38, '#ffffff', night ? .035 : .07], [.72, '#ffffff', night ? .07 : .17], [.86, '#ffffff', night ? .02 : .05], [1, '#ffffff', 0]]);
    const f = fall[2] ? [[0, '#fff'], [fall[0] / C.w, '#fff'], [(fall[0] + fall[1] * .3) / C.w, '#fff', .74], [(fall[0] + fall[1] * .6) / C.w, '#fff', .30], [(fall[0] + fall[1]) / C.w, '#fff', 0], [1, '#fff', 0]] : [[0, '#fff'], [fall[0] / C.w, '#fff'], [1, '#fff', .75]];
    const fade = grad(C, id + 'f', 0, 0, C.w, 0, f);
    return inside(C, id, b.d, k + 'h') + sheen[0] + fade[0] + `<mask id="${C.id}-${id}m" maskUnits="userSpaceOnUse" x="0" y="0" width="${C.w}" height="${C.h}"><rect width="${C.w}" height="${C.h}" fill="${fade[1]}"/></mask>` +
      `<g mask="url(#${C.id}-${id}m)">` + path(b.d, c.hot[1], `data-k="${k}h"`) + `<g clip-path="url(#${C.id}-${id})">` + soft(b.low, c.hot[2], Array.from({ length: 12 }, (_, q) => [low * 2 * (1 - q / 12.5), .07 + q * .009]), k + 'hs') +
      path(b.d, sheen[1], `data-k="${k}hw"`) + soft(b.top, c.hot[0], [[14, .10], [8, .16], [4, .30]], k + 'hu') + stroke(b.top, c.hot[0], 2, `data-k="${k}hl"`) + '</g>' + path(b.d, `url(#${C.id}-grain)`, `data-k="${k}ht"`) + '</g>';
  }

  return { rect, path, stroke, line, icon, text, piece, cross, tone, tones, chevron, sheet, lane, veil,

    // ================= Shared brushes, remembered once per screen =================
    back(C) {
      const t = C.t, R = C.road, land = C.w > C.h;
      return '<defs>' + [
        glow(C, 'lampOn', R.cx + 6, R.near + 16, land ? 300 : 250, land ? 150 : 215, [[0, t.row.lamp, .16], [.3, t.row.lamp, .09], [.6, t.row.lamp, .035], [1, t.row.lamp, 0]]),
        grad(C, 'fall', R.cx + 40, 0, C.w, 0, [[0, t.gap, 0], [.45, t.gap, 0], [1, t.gap, .34]]),
        grad(C, 'shoulder', R.cx + 12, 0, R.cx + 200, 0, [[0, t.row.cool, .15], [.22, t.row.cool, .10], [.42, t.row.cool, .035], [1, t.row.cool, 0]]),
      ].map(g => g[0]).join('') + grain(C) + '</defs>';
    },
    // The warm light of the leader on the land. A ready-made spot, moved to its place.
    spill(C, i) {
      const c = C.t.lead, g = glow(C, 'spill', C.road.cx + 60, i.y + i.h / 2, C.w * .62, i.h * .5 + 74, [[0, c.spill, .26], [.45, c.spill, .13], [.75, c.spill, .04], [1, c.spill, 0]]);
      return g[0] + `<rect width="${C.w}" height="${C.h}" fill="${g[1]}" data-ember/>`;
    },

    // ================= The scale on the road. The road itself is painted by land.js. Static. =================
    road(C, R) {
      const t = C.t; if (R.off) return '';
      let o = '';
      // fine ticks, as on a slide rule: every hundred feet, every thousand, every half mile
      const fine = [50, 150, 200, 250, 400, 500, 600, 700, 800, 900, 1500, 2000, 3960, 5280, 7920, 15840, 21120, 26400];
      const fineAt = [...fine.map(R.up).filter(y => y > R.top + 9 && y < R.near - 5), ...fine.filter(f => f < 2640).map(R.down).filter(y => y > R.far + 5)], mid = new Set([500, 5280, 21120].flatMap(f => [r(R.up(f)), r(R.down(f))]));
      for (const y of fineAt) { const L = mid.has(r(y)) ? 8 : 4.5, e = R.cx - R.hw(y); o += line(e, y, e + L, y, t.tick, 1, 'opacity=".75"'); }
      for (const l of R.lines) o += cross(C, l.y, -1, 1, t.scale, S.scale, 0, 'opacity=".55"') + line(Math.max(R.labR + 2.5, R.cx - R.hw(l.y) - 3.5), l.y, R.cx - R.hw(l.y) + 8, l.y, t.label, 1.75) + text(l.label, t.label, t.gap);
      return o;
    },
    // How far the light reaches: where the car is in ten seconds. Printed at rest only.
    reach(C, i) { const t = C.t; return stroke(`M${r(i.x0)} ${r(i.y)}H${r(i.x1)}`, t.reach, 1.5, 'opacity=".9"') + text(i.text, t.reach, t.gap); },

    /* ================= The car: the speed in a dial of dark glass, and round it every direction at once =================
       marks = [{ lead, quiet, faint, point, arcs, dashed }], the leader last. A point is a lit tooth, a doubt an arc as wide as it is, unknown a broken ring. */
    dial(C, i) {
      const t = C.t, { x, y, ra, rim } = i, R = (ra + rim) / 2 + .5, th = rim - ra - 1, at = (deg, q) => `${r(x + q * Math.sin(deg * Math.PI / 180))} ${r(y - q * Math.cos(deg * Math.PI / 180))}`;
      const arc = (b, u, q, w, col, more) => stroke(`M${at(b - u, q)}A${r(q)} ${r(q)} 0 ${u > 90 ? 1 : 0} 1 ${at(b + u, q)}`, col, w, more), circle = (q, fill, more = '') => `<circle cx="${r(x)}" cy="${r(y)}" r="${r(q)}" fill="${fill}" ${more}/>`;
      const face = glow(C, 'face', x, y - ra * .5, ra * 1.5, ra * 1.5, [[0, t.face[0]], [1, t.face[1]]]), rg = grad(C, 'rim', 0, y - ra, 0, y + ra, [[0, t.rim[0]], [.42, t.rim[0], .55], [1, t.rim[1], .9]]), halo = glow(C, 'dhalo', x, y, rim + 9, rim + 9, [[0, t.gap, .95], [.82, t.gap, .7], [1, t.gap, 0]]);
      let o = halo[0] + face[0] + rg[0] + circle(rim + 9, halo[1]) + circle(rim, t.bezel) + Array.from({ length: 24 }, (_, k) => line(...at(k * 15, R - th * (k % 6 ? .16 : .42)).split(' '), ...at(k * 15, R + th * (k % 6 ? .16 : .42)).split(' '), t.bezelTick, k % 6 ? 1 : 1.75)).join('');
      // the words of the row and this ring say the same
      for (const m of i.marks) {
        const col = tone(t.mark, m), w = m.lead ? th : th * .5, q = m.lead ? R : R + th * .22;
        if (m.dashed) { for (let k = 0; k < 12; k++) o += arc(k * 30, 9, q, w, col); continue; }
        if (m.point == null) { for (const [b, u] of m.arcs) o += m.faint ? [-.66, 0, .66].map(k => arc(b + u * k, u * .2, q, w, col)).join('') : arc(b, u, q, w, col); }
      }
      for (const m of i.marks) if (m.point != null) { const col = tone(t.mark, m), w = m.lead ? 7.5 : 6, a = `M${at(m.point - w, ra + 2)}L${at(m.point + w, ra + 2)}L${at(m.point + 1.2, rim + 4)}L${at(m.point - 1.2, rim + 4)}Z`; o += veil(a, t.gap) + path(a, col, `stroke="${col}" stroke-width="1" stroke-linejoin="round"`); }
      return o + circle(ra, face[1]) + `<circle cx="${r(x)}" cy="${r(y)}" r="${r(ra - .75)}" fill="none" stroke="${rg[1]}" stroke-width="1.75"/>` + i.texts.map((q, k) => text(q, k ? t.speedUnit : t.speed, t.face[0])).join('');
    },

    // ================= Marks on the road: light on asphalt =================
    // Exact: a lit bar, pushed aside by its bearing. Beyond 20 degrees it lies beside the road.
    bar(C, m) {
      const x = m.x - m.w / 2, y = m.y - m.h / 2, t = C.t, col = m.lead ? t.hot : tone(t.mark, m), g = glow(C, 'bg-' + m.id, m.x, m.y, 20, 15, [[0, m.lead ? t.slab[0] : t.halo, m.quiet ? 0 : m.lead ? .75 : .32], [1, m.lead ? t.slab[0] : t.halo, 0]]);
      const box = (x, y, w, h, q) => `M${r(x + q)} ${r(y)}H${r(x + w - q)}Q${r(x + w)} ${r(y)} ${r(x + w)} ${r(y + q)}V${r(y + h - q)}Q${r(x + w)} ${r(y + h)} ${r(x + w - q)} ${r(y + h)}H${r(x + q)}Q${r(x)} ${r(y + h)} ${r(x)} ${r(y + h - q)}V${r(y + q)}Q${r(x)} ${r(y)} ${r(x + q)} ${r(y)}Z`;
      return g[0] + `<ellipse cx="${r(m.x)}" cy="${r(m.y)}" rx="20" ry="15" fill="${g[1]}"/>` + (m.lead ? path(box(x - 1, y - 1, m.w + 2, m.h + 2, 3), t.gap, `data-k="mg-${m.id}"`) : veil(box(x, y, m.w, m.h, 2), t.gap, 1, `data-k="mv-${m.id}"`)) + path(box(x, y, m.w, m.h, 2), col, `data-k="m-${m.id}"`);
    },
    // Estimate or band: a sheet of light from the least to the most distance, two bright ends, a bright line at the best guess. The leader's is the same lacquer as its row.
    slab(C, m) {
      const t = C.t, mk = tone(t.mark, m), ahead = m.half === 'ahead', near = ahead ? m.y1 : m.y0, far = ahead ? m.y0 : m.y1, k = ahead ? -1 : 1, R = C.road, hot = m.lead && !m.faint, c = t.lead.hot;
      const ends = m.open ? [near] : [near, far], mid = m.yg ?? (m.y0 + m.y1) / 2, h = m.y1 - m.y0, qm = Math.min(.9, Math.max(.1, (mid - m.y0) / h)), body = piece(C, m.y0, m.y1, m.f0, m.f1), col = tone(t.slab, m);
      const g = grad(C, 's-' + m.id, 0, m.y0, 0, m.y1, hot ? [[0, c[0]], [Math.min(.3, 2 / h), c[1]], [.82, c[1]], [1, c[2]]] : [[0, col, .26], [qm, col, .55], [1, col, .26]]);
      let o = g[0] + (m.faint ? '' : path(body, t.gap, `opacity="${hot ? .9 : .5}" data-k="sg-${m.id}"`) + path(body, g[1], `data-k="s-${m.id}"`));
      if (m.faint) for (const f of [m.f0, m.f1]) o += stroke(`M${onRoad(C, f, near)}L${onRoad(C, f, far)}`, mk, 1.75, 'stroke-dasharray="4 4"');
      if (m.open) { const x = R.cx + (m.f0 + m.f1) / 2 * R.hw(far), y = far - k * 7; o += path(chevron(x, y - k * 5, 15, ahead, 4) + chevron(x, y - k * 14, 15, ahead, 4), mk); }
      ends.forEach((y, q) => { o += m.faint ? stroke(`M${onRoad(C, m.f0, y)}L${onRoad(C, m.f1, y)}`, mk, 1.75, 'stroke-dasharray="4 4"') : cross(C, y, m.f0, m.f1, hot ? t.lead.edge[0] : mk, hot ? 2 : S.slabEnd, 0, `data-k="se${q}-${m.id}"`); });
      if (m.yg != null && !m.faint) { const w = m.lead ? S.guessLead : S.guess; o += (hot ? cross(C, m.yg, m.f0, m.f1, t.gap, w + 2, S.guessOut + 1, `stroke-linecap="round" data-k="gg-${m.id}"`) : '') + cross(C, m.yg, m.f0, m.f1, m.lead ? t.hot : mk, w, hot ? S.guessOut : S.guessOut - 1, `stroke-linecap="round" data-k="g-${m.id}"`); }
      return o;
    },
    // Direction unknown: the same hollow span on both halves, held by two brackets. f0, f1 = the part of the road it takes: the left half, where a slab needs the other one.
    around(C, m) {
      const t = C.t, mk = tone(t.mark, m); let o = '';
      for (const p of m.parts) {
        const x = (f, y) => C.road.cx + f * C.road.hw(y), leg = Math.min(9, (p.y1 - p.y0) * .3), d = [[p.y0, 1], [p.y1, -1]].map(([y, s]) => `M${r(x(p.f0, y + s * leg))} ${r(y + s * leg)}L${r(x(p.f0, y))} ${r(y)}L${r(x(p.f1, y))} ${r(y)}L${r(x(p.f1, y + s * leg))} ${r(y + s * leg)}`).join('');
        o += path(piece(C, p.y0, p.y1, p.f0, p.f1), mk, 'opacity=".07"') + veil(d, t.gap, .9) + stroke(d, mk, 2, 'stroke-linejoin="round" stroke-linecap="round"');
        if (p.yg != null) { const w = x(p.f1, p.yg) - x(p.f0, p.yg); o += line(x(p.f0, p.yg) + w * .22, p.yg, x(p.f1, p.yg) - w * .22, p.yg, mk, 3, 'stroke-linecap="round"'); }
      }
      return o;
    },
    /* No distance. One half: a light along the inside of the lane, strongest at the car, gone at 1,000 ft, always under the other marks: it says which way, not how far.
       Neither distance nor direction: one even wash over both halves. */
    edge(C, m) {
      const R = C.road, col = tone(C.t.mark, m), side = (s, a, b, q = 0) => { const n = 6; return 'M' + Array.from({ length: n + 1 }, (_, k) => { const y = a + (b - a) * k / n; return `${r(R.cx + s * (R.hw(y) - q))} ${r(y)}`; }).join('L'); };
      const lane = (a, b) => side(-1, a, b) + 'L' + side(1, b, a).slice(1) + 'Z';
      if (m.half === 'both') { const g = grad(C, 'both-' + m.id, 0, R.top - 6, 0, R.bot + 8, [[0, col, 0], [.05, col, 1], [.93, col, 1], [1, col, 0]]); return g[0] + [[R.top - 6, R.near + 1], [R.far - 1, R.bot + 8]].map(([a, b]) => path(lane(a, b), g[1], 'opacity=".15"') + [-1, 1].map(s => stroke(side(s, a, b), g[1], 1.5, 'opacity=".9"')).join('')).join(''); }
      const up = m.half === 'ahead', a = up ? R.near - R.len(1000) : R.far + 1, b = up ? R.near - 1 : R.far + R.len(1000), id = 'ed-' + m.id, near = up ? b : a, far = up ? a : b, q = 2 + m.n * 7;
      const g = grad(C, id, 0, near, 0, far, [[0, col, 1], [.35, col, .72], [.7, col, .26], [1, col, 0]]);
      return g[0] + `<clipPath id="${C.id}-${id}c"><path d="${lane(a, b)}"/></clipPath><g clip-path="url(#${C.id}-${id}c)">` + [-1, 1].map(s => [[20, .10], [14, .13], [9, .17], [5, .24]].map(([w, o]) => stroke(side(s, a, b, q), g[1], w, `opacity="${o}"`)).join('') + stroke(side(s, a, b, q), g[1], 2)).join('') + '</g>';
    },
    // Closing fast: the stretch between the mark and the car runs with chevrons
    closing(C, m) {
      const to = m.to + (m.up ? 3 : -3), n = Math.max(1, Math.floor(Math.abs(to - m.from) / 13)), st = (to - m.from) / n, a = Math.min(m.from, m.to), b = Math.max(m.from, m.to); let o = path(piece(C, a, b, -.94, .94), C.t.gap, 'opacity=".62"');
      for (let i = 0; i < n; i++) { const y = m.from + st * (i + .5); o += path(chevron(C.road.cx, y + (m.up ? 2 : -2), C.road.hw(y) * 1.3, m.up, 5), C.t.close); }
      return o;
    },

    // ================= Crowded: a thread of light from the mark to its row; the leader's is a ribbon of one width, on top =================
    thread(C, l) {
      const t = C.t, d = lane(l), col = l.lead ? t.lead.hot[1] : tone(t.mark, l), w = l.lead ? S.ribbon : S.thread;
      return [[w + 7, .16], [w + 4, .24], [w + 2, .30]].map(([q, a]) => stroke(d, t.gap, q, `opacity="${a}"`)).join('') + stroke(d, col, w, `${l.dash ? 'stroke-dasharray="3 4"' : ''} ${l.lead ? '' : 'opacity=".85"'}`) + (l.lead ? stroke(d, t.lead.hot[0], 1.5, 'opacity=".55"') : '');
    },

    // ================= The sheet of one alert. The engine paints from the bottom up, so every shadow falls on the sheet below, and the leader last. =================
    body(C, i, rows) {
      const t = C.t, c = tones(C, i), p = sheet(C, i), k = `b-${i.id}`, id = 'c' + k, clip = `clip-path="url(#${C.id}-${id})"`, x0 = C.road.cx, front = i.front !== false, cut = inside(C, id, p.d, k);
      if (i.silent && !i.quiet) return cut + path(p.d, t.gap, `opacity=".62" data-k="${k}"`) + [p.top, p.low].map((d, q) => stroke(d, t.mark[1], 1.25, `data-k="${k}l${q}" stroke-dasharray="4 5" opacity=".8"`)).join('');
      if (i.quiet) return cut + under(C, p, k, i.nose) + path(p.d, c.face, `opacity=".88" data-k="${k}"`) + `<g ${clip}>${soft(p.top, t.gap, [[20, .12], [12, .16], [6, .2]], k + 's') + stroke(p.low, c.edge, 1.5, `data-k="${k}l" opacity=".8"`)}</g>`; // sunk: the shade lies inside, under its upper edge
      let o = cut + under(C, p, k, i.nose);
      if (!isHot(i)) {
        const hz = grad(C, k + 'z', 0, i.y, 0, i.y + 44, [[0, c.haze, .20], [.22, c.haze, .07], [.6, c.haze, .025], [1, c.haze, 0]]);
        o += path(p.d, c.face, `opacity="${c.alpha}" data-k="${k}"`) + (i.step === 2 ? hz[0] + path(p.d, hz[1], `data-k="${k}z"`) : '') + (c.warm ? path(p.d, `url(#${C.id}-lampOn)`, `opacity="${c.warm}" data-k="${k}w"`) : '') + path(p.d, `url(#${C.id}-shoulder)`, `data-k="${k}u"${front ? '' : ' opacity=".6"'}`) + path(p.d, `url(#${C.id}-fall)`, `data-k="${k}f"`);
        // the lacquer throws its color on the sheet next to it
        const L = rows.find(q => isHot(q));
        if (L) { const up = i.y < L.y, e = up ? L.y : L.y + L.h, far = Math.abs((up ? i.y + i.h : i.y) - e), s = up ? -1 : 1, g = grad(C, k + 'gl', 0, e, 0, e + s * Math.min(40, i.h * .3), [[0, t.lead.spill, .26], [.3, t.lead.spill, .09], [.6, t.lead.spill, .03], [1, t.lead.spill, 0]]); if (far < 40) o += g[0] + path(p.d, g[1], `data-ember data-k="${k}o"`); }
        o += path(p.d, `url(#${C.id}-grain)`, `data-k="${k}t"`) + `<g ${clip}>` + (c.warm ? `<g opacity="${c.warm}">${soft(p.low, c.lamp, [[24, .022], [14, .035], [7, .06], [2, .30]], k + 'v')}</g>` : '') + `<g opacity="${C.night ? .5 : [.95, .8, .75][i.step] * (front ? 1 : .8)}">${soft(p.top, c.edge, lip, k + 's') + stroke(p.top, c.edge, 2 * S.lip, `data-k="${k}e"`)}</g></g>`;
      } else {
        const h = i.hot, x1 = h.x1, from = i.mark?.ax ?? x0;
        if (h.all) return o + lacquer(C, i, k, p, i.y, i.y + i.h, h.foot, [Math.max(C.w - 60, h.right + 4), 0], from) + wakeLight(C, i, p, k, id);
        // ember all over, and the lacquer under the number, joined to the road
        const e = grad(C, k + 'e', x0, 0, C.w, 0, [[0, c.hot[1]], [.13, c.ember[0]], [.36, c.ember[1]], [1, c.ember[2]]]), whole = h.y0 == null, y0 = whole ? i.y : h.y0, y1 = whole ? i.y + i.h : h.y1, b = whole ? p : sheet(C, { ...i, y: y0, h: y1 - y0 });
        o += e[0] + path(p.d, e[1], `data-k="${k}"`) + `<g ${clip}>` + `<g opacity=".85">${soft(p.top, c.edge[1], lip, k + 's') + stroke(p.top, c.edge[1], 2 * S.lip, `data-k="${k}e"`)}</g>`;
        const fade = x1 ? grad(C, k + 'gx', 0, 0, C.w, 0, [[0, c.hot[1]], [(x1 - 30) / C.w, c.hot[1]], [Math.min(1, (x1 + (h.soft ?? 26)) / C.w), c.hot[1], 0]]) : null;
        if (!whole) o += (fade?.[0] ?? '') + `<g data-ember>${soft(b.d, fade?.[1] ?? c.hot[1], Array.from({ length: 12 }, (_, q) => [50 - q * 4, .020 + q * .0024]), k + 'hg')}</g>`;
        o += '</g>' + lacquer(C, i, k, b, y0, y1, h.foot, x1 ? [x1, h.soft ?? 26, 1] : [Math.max(C.w - 60, h.right + 4), 0], from);
      }
      return o + wakeLight(C, i, p, k, id);
    },
    // Between what is ahead and what is not: one lit line that starts at the car. d = the line, fill = the channel it closes off when it has to go round rows that stand lower than the car.
    carline(C, i) {
      const t = C.t, g = grad(C, 'cl', i.x0, 0, C.w, 0, [[0, t.line[0], .95], [.22, t.line[0], .6], [1, t.line[1], .35]]);
      return (i.fill ? path(i.fill, t.zone[0], `opacity="${t.zone[1]}"`) : '') + g[0] + [[7, .05], [4, .09]].map(([w, a]) => stroke(i.d, g[1], w, `opacity="${a}"`)).join('') + stroke(i.d, g[1], 1.5, 'stroke-linejoin="round"');
    },
    lineWord: (C, i) => text(i, C.t.head, C.t.gap),

    // ================= What stands on a sheet. c = its tones =================
    // The kind in a small dial of dark glass; its direction lit on the rim, as on the big one. A known direction is a wedge that stands on the rim and points outward: it never touches the sign.
    ring(C, i, c) {
      const { cx, cy, D } = i, Ro = D / 2, th = D * .105, R = Ro - th / 2, inn = Ro - th, s = inn * 2 * .62, at = (deg, q) => `${r(cx + q * Math.sin(deg * Math.PI / 180))} ${r(cy - q * Math.cos(deg * Math.PI / 180))}`;
      const arc = (b, u, w, col) => stroke(`M${at(b - u, R)}A${r(R)} ${r(R)} 0 ${u > 90 ? 1 : 0} 1 ${at(b + u, R)}`, col, w), circle = (q, fill, more = '') => `<circle cx="${r(cx)}" cy="${r(cy)}" r="${r(q)}" fill="${fill}" ${more}/>`, glyph = c.discInk ?? c.ink;
      let o = circle(Ro, c.disc) + circle(R, 'none', `stroke="${c.track}" stroke-width="${r(th)}"`) + circle(Ro - .4, 'none', `stroke="${c.tick}" stroke-width=".75" opacity=".5"`) + sign32(i.kind, cx - s / 2, cy - s / 2, s, glyph, c.disc, i.solid);
      if (i.dashed) { for (let k = 0; k < 12; k++) o += arc(k * 30, 9, th, c.lit); return o; }
      if (i.point == null) { for (const [b, u] of i.arcs) o += i.faint ? [-.66, 0, .66].map(k => arc(b + u * k, u * .22, th, c.lit)).join('') : arc(b, u, th, c.lit); return o; }
      const b = i.point, base = inn + 1.5, half = Math.max(6.5, D * .115), a = b * Math.PI / 180, side = k => `${r(cx + base * Math.sin(a) + k * half * Math.cos(a))} ${r(cy - base * Math.cos(a) + k * half * Math.sin(a))}`, d = `M${side(-1)}L${at(b, base + Math.max(10, D * .13))}L${side(1)}Z`;
      return o + veil(d, c.disc) + path(d, c.lit, `stroke="${c.lit}" stroke-width="1.5" stroke-linejoin="round"`);
    },
    // Closer or away, read against a bar that is the car. The arrow moves as the mark does on the road: what is behind has the bar on top.
    sign(C, i, c) {
      const { x, y, z } = i, m = x + z / 2, h = z / 2, ink = i.ink ?? c.ink;
      if (i.way === 'mute') return sign32('bell', x - 1, y - z * .56, z * 1.12, ink, c.face ?? c.at);
      if (i.way === 'eq') return rect(x, y - z * .32, z, z * .2, 1, ink) + rect(x, y + z * .12, z, z * .2, 1, ink);
      if (i.way === 'fast') return path([-.62, -.12, .38].map(k => chevron(m, y + (i.up ? -1 : 1) * z * k, z * 1.02, i.up, z * .2)).join(''), ink);
      const f = i.up ? -1 : 1, Y = v => r(y + f * v), bar = i.up ? rect(x, y - h, z, z * .16, .8, ink) : rect(x, y + h - z * .16, z, z * .16, .8, ink), top = -h, low = h - z * .25, b = z * .15, a = z * .43, k = i.way === 'in';
      const [tail, tip] = k ? [top, low] : [low, top], neck = tip + (k ? -1 : 1) * a, q = i.hollow ? z * .055 : 0;
      const d = `M${r(m - b)} ${Y(tail)}H${r(m + b)}V${Y(neck)}H${r(m + a - q)}L${r(m)} ${Y(tip + (k ? -q : q))}L${r(m - a + q)} ${Y(neck)}H${r(m - b)}Z`;
      return bar + (i.hollow ? stroke(d, ink, z * .1, 'stroke-linejoin="round"') : path(d, ink));
    },
    stair(C, i, c) {
      const w = i.w / 8;
      return Array.from({ length: 8 }, (_, k) => { const h = i.h * (k + 1.7) / 8.7; return rect(i.x + k * w, i.y - h, w - 1.2, h, .6, k < i.n ? i.ink ?? c.ink : i.off ?? c.off); }).join('');
    },
    strength(C, i, c) {
      const w = (i.w + 3) / 8;
      return Array.from({ length: 8 }, (_, k) => rect(i.x + k * w, i.y, w - 3, i.h, 2, k < i.n ? i.ink ?? c.ink : i.off ?? c.off, k < i.n ? '' : 'opacity=".55"')).join('');
    },
    // 'nearest', in the seat of the strength
    near: (C, i, c) => `<circle cx="${r(i.x)}" cy="${r(i.y)}" r="3.2" fill="${c.ink}"/>` + text(i.label, c.ink, c.at),
    rowText(C, i, c) {
      const ink = i.hot ? c.hotInk : i.role === 'name' || i.role === 'aux' ? c.name : c.ink, at = i.hot ? c.hotAt : c.at;
      if (!i.hollow) return text(i, ink, at);
      const id = `${C.id}-h${Math.round(i.x)}-${Math.round(i.y)}`, w = 1.5;
      const cut = `<filter id="${id}" x="-5%" y="-5%" width="110%" height="110%"><feMorphology in="SourceAlpha" operator="erode" radius="${r(w)}" result="in"/><feComposite in="SourceGraphic" in2="in" operator="out"/></filter>`;
      return cut + text(i, C.t.quiet.ink, at, `filter="url(#${id})"`);
    },
    chip: (C, i, c) => rect(i.x, i.y, i.w, i.h, Math.min(16, i.h / 2), c.chip) + text(i.label, c.chipInk, c.chip),

    // ================= Head line =================
    count(C, i) {
      const { x, y, z } = i, col = C.t.head, tri = (a, b, k) => `M${r(a)} ${r(y - z * .42)}V${r(y + z * .42)}L${r(b)} ${r(y)}Z`;
      if (i.way === 'beside') return path(tri(x + z * .52, x) + tri(x + z * .72, x + z * 1.24), col);
      if (i.way === 'unknown') {
        const R = z * .4, p = a => `${r(x + z / 2 + R * Math.sin(a))} ${r(y - R * Math.cos(a))}`, d = Array.from({ length: 6 }, (_, k) => `M${p(k * 1.047 - .3)}A${r(R)} ${r(R)} 0 0 1 ${p(k * 1.047 + .3)}`).join('');
        return stroke(d, col, 3.6);
      }
      const k = i.way === 'ahead' ? 1 : -1;
      return path(`M${r(x)} ${r(y + k * z * .4)}H${r(x + z)}L${r(x + z / 2)} ${r(y - k * z * .4)}Z`, col);
    },
    dot: (C, i) => `<circle cx="${r(i.x)}" cy="${r(i.y)}" r="${i.z}" fill="${C.t.head}"/>`,
    headText: (C, i) => text(i, i.soft ? C.t.headSoft : C.t.head, C.t.gap),
    plate: (C, i) => rect(i.x, i.y, i.w, i.h, S.plate, C.t.on) + (i.icon ? sign32('bell', i.icon.x, i.icon.y, i.icon.z, C.t.onInk, C.t.on) : '') + i.texts.map(q => text(q, C.t.onInk, C.t.on)).join(''),
    deaf(C, i) {
      const t = C.t, id = C.id + '-deaf', n = Math.ceil((i.bars + i.h) / 14); let d = '';
      for (let k = 0; k < n; k++) d += `M${i.x + k * 14 - i.h} ${i.y + i.h}l${i.h} ${-i.h}h7l${-i.h} ${i.h}Z`;
      const g = grad(C, 'under', 0, i.y + i.h, 0, i.y + i.h + 48, [[0, t.gap, .6], [.6, t.gap, .4], [1, t.gap, 0]]); let o = g[0] + rect(i.x, i.y + i.h, i.w, 48, 0, g[1]) + rect(i.x, i.y, i.w, i.h, 0, t.deaf) + `<clipPath id="${id}"><rect x="${i.x}" y="${i.y}" width="${i.bars}" height="${i.h}"/></clipPath><g clip-path="url(#${id})">${path(d, t.deafInk)}</g>`;
      o += icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, t.deafInk) + i.texts.map(q => text(q, t.deafInk, t.deaf)).join('');
      if (i.chip) o += rect(i.chip.x, i.chip.y, i.chip.w, i.chip.h, S.plate, t.deafInk) + sign32('bell', i.chip.x + 9, i.chip.y + i.chip.h / 2 - 11, 22, t.deaf, t.deafInk) + text(i.chip.label, t.deaf, t.deafInk);
      return o;
    },
    fieldText: (C, i) => text(i, i.soft ? C.t.headSoft : C.t.head, C.t.gap),

    /* ================= Keys: one plain deck, cut by straight seams =================
       look: main = Mute, with a trace of the leader's light from below left; plain; on = switched on; bare = no face, the words lie on the land; lamp = the start key, the car's own light */
    key(C, k) {
      const t = C.t, { x, y, w, h } = k, [a, b, c, d] = k.corners ?? Array(4).fill(S.key), id = 'k' + k.id.replace(/\W/g, '');
      const shape = `M${r(x)} ${r(y + a)}a${a} ${a} 0 0 1 ${a} ${-a}H${r(x + w - b)}a${b} ${b} 0 0 1 ${b} ${b}V${r(y + h - c)}a${c} ${c} 0 0 1 ${-c} ${c}H${r(x + d)}a${d} ${d} 0 0 1 ${-d} ${-d}Z`;
      const words = (ink, sub, bg) => (k.icon ? (['menu', 'stop', 'start', 'save', 'map', 'logs', 'setup'].includes(k.icon.kind) ? icon(k.icon.kind, k.icon.x, k.icon.y, k.icon.z, ink) : sign32(k.icon.kind, k.icon.x, k.icon.y, k.icon.z, k.look === 'main' ? t.accent : ink, bg)) : '') + k.texts.map(i => text(i, i.sub ? sub : ink, bg)).join('');
      if (k.look === 'bare') return path(shape, t.gap, `opacity="0" data-touch="${k.id}"`) + words(t.keyQuietInk, t.keyQuietInk, t.gap);
      if (k.look === 'lamp') { // the headlights, still off: a lit face in dark satin, and its light falls up the road
        const [c0, c1, ink] = t.lamp, up = glow(C, id + 'u', C.road.cx, y + 4, 150, C.w > C.h ? 150 : 250, [[0, t.onGlow, .34], [.3, t.onGlow, .15], [.65, t.onGlow, .04], [1, t.onGlow, 0]]), wide = glow(C, id + 'w', x + w / 2, y + h / 2, w * .72, h * 1.5, [[0, t.onGlow, .30], [.5, t.onGlow, .10], [1, t.onGlow, 0]]);
        const f = grad(C, id + 'f', 0, y, 0, y + h, [[0, c0], [1, c1]]), hot = glow(C, id + 'h', x + w * .3, y, w * .5, h * 1.1, [[0, '#ffffff', .55], [1, '#ffffff', 0]]), q = 7, inner = rect(x + q, y + q, w - 2 * q, h - 2 * q, a - q, f[1]);
        return up[0] + wide[0] + f[0] + hot[0] + `<rect width="${C.w}" height="${C.h}" fill="${up[1]}"/><rect width="${C.w}" height="${C.h}" fill="${wide[1]}"/>` + path(shape, t.key, `data-touch="${k.id}"`) + path(shape, `url(#${C.id}-grain)`, 'pointer-events="none"') + `<g pointer-events="none">${inner + rect(x + q, y + q, w - 2 * q, h - 2 * q, a - q, hot[1])}</g>` + words(ink, ink, c1);
      }
      const on = k.look === 'on', bg = on ? t.on : t.key, ink = on ? t.onInk : t.keyInk, g = k.look === 'main' ? glow(C, id + 'g', x, y + h, w * 1.05, h * 1.5, [[0, t.keyGlow, .20], [.45, t.keyGlow, .09], [1, t.keyGlow, 0]]) : null;
      return path(shape, bg, `data-touch="${k.id}"`) + `<g pointer-events="none">${(g ? g[0] + path(shape, g[1]) : '') + (on ? '' : path(shape, `url(#${C.id}-grain)`))}</g>` + words(ink, on ? t.onInk : t.keySub, bg);
    },
    // Parked: the ways on open from the car as the alerts do from the road
    menu(C, i) {
      const c = C.t.row, p = sheet(C, i), id = 'm' + i.id;
      return under(C, p, id, i.nose) + inside(C, id, p.d) + path(p.d, c.face[1], `data-touch="${i.id}"`) + `<g pointer-events="none">` + path(p.d, `url(#${C.id}-shoulder)`) + path(p.d, `url(#${C.id}-fall)`) + path(p.d, `url(#${C.id}-grain)`) + `<g clip-path="url(#${C.id}-${id})" opacity=".85">${soft(p.top, c.edge[2], lip) + stroke(p.top, c.edge[2], 2 * S.lip)}</g></g>` + icon(i.icon.kind, i.icon.x, i.icon.y, i.icon.z, c.ink[0]) + text(i.text, c.ink[0], c.face[1]);
    },
  };

  /* Waking up (hud.js starts it; a still picture never shows it). The sheet is there at once, at full size, but unlit; then the light comes from the road:
     data-flash = a spark at the mark      data-run = light that runs along the nose and stops before the first word. The dark sheet that is wiped away is unlitOf in hud.js. */
  function wakeLight(C, i, p, k, id) {
    if (!C.live) return '';
    const [col, a] = C.t.wake, x = i.mark?.ax ?? C.road.cx, y = i.mark?.ay ?? i.y + i.h / 2, f = glow(C, k + 'wf', x - 4, y, 46, 34, [[0, col, 1], [.25, col, .75], [1, col, 0]]), q = grad(C, k + 'wr', -46, 0, 26, 0, [[0, col, 0], [.72, col, a], [1, col, 0]]);
    return f[0] + q[0] + `<g clip-path="url(#${C.id}-${id})"><g data-run="${i.id}" opacity="0"><rect x="-46" y="${r(Math.min(i.y, y - 60))}" width="72" height="${r(i.h + Math.abs(y - i.y) + 120)}" fill="${q[1]}"/></g></g><rect data-flash="${i.id}" opacity="0" x="${r(x - 50)}" y="${r(y - 34)}" width="92" height="68" fill="${f[1]}"/>`;
  }
})();
