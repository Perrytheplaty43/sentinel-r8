/* THEME of SYNTHETIC VISION. One object holds everything the engine and the forms read: lights, tones, type, lines, shapes, holds and seats. Units: dp = CSS px.
 *   theme.js   this object          land.js   the land under each light (static pictures)
 *   hud.js     the engine           forms.js  how each part is drawn */
window.THEME = {
  font: "Saira, 'Roboto Flex', Roboto, sans-serif",   // OFL, squared like the figures of an instrument, tabular figures, width axis 50 to 125
  cap: .69,
  loads: ['500 20px "Saira"', '700 20px "Saira"'],

  tone: {
    day: {
      bg: '#051a1f', halo: '#03141a',
      roadEdge: '#d5efeb', dash: '#a9cfcb', veil: '#010708',
      ring: '#c4ebe6', mark: '#84a9a7', markOn: '#ffffff',
      slabEnd: '#dcefeb', slabLeadEnd: '#ffb338', best: '#f4fffc', bestLead: '#ffe2a4', shade: '#03141a',
      disc: '#e3f3f0', discLow: '#cbe2de', discInk: '#051a1f', glow: '#ff9c26', glowCool: '#57bdb8',
      ink: '#f5fcfa', inkFar: '#c6dedb', soft: '#c6dedb', quiet: '#a9c6c3', ghost: '#0a2a30', track: '#5b8686', line: '#6f9a99',
      lead: '#ffb338', leadLow: '#e89a24', leadInk: '#140a00', leadTrack: '#8a5a12', leadText: '#ffc65c',
      keyMain: '#24525b', keyRest: '#0f2c33', keyLine: '#ffffff', keyLineA: .2, keySet: '#f5fcfa', keySetInk: '#051a1f', strip: '#04161b', warn: '#0b1518',
      glass: '#062026', glassHigh: '#0b2e36', glassLow: '#03141a', rimGlow: '#9fe6df', rimA: .42, sheen: .1, veilA: .34,      // the dial and the keys
      tail: '#ff5a3c', bedNear: '#164b55', bedFar: '#0a2830', bedCar: '#04161b', bedDeep: '#020d11', lip: '#c9f2ec', haze: '#1a4650', leadTop: '#ffc764', leadRim: '#fff4d8', spillA: .42, beamA: .18, badge: '#e3f3f0', badgeLead: '#ffd890',      // the terraces
      hot: { lead: '#ff8a34', leadLow: '#f67d28', leadTop: '#ffa35a', leadRim: '#ffe9d2', leadTrack: '#7c3206', leadText: '#ff9a4e', slabLeadEnd: '#ff8a34', bestLead: '#ffdcba', glow: '#ff5f12', badgeLead: '#ffc69a' },
    },
    night: {
      bg: '#070402', halo: '#050301',
      roadEdge: '#7a5a3a', dash: '#5d4329', veil: '#030201',
      ring: '#7d5f3e', mark: '#957751', markOn: '#b89a74',
      slabEnd: '#b3946f', slabLeadEnd: '#f0a02c', best: '#c9a87c', bestLead: '#ffc05a', shade: '#050301',
      disc: '#24170b', discLow: '#24170b', discInk: '#0a0502', discLine: '#b89a74',
      ink: '#b89a74', inkFar: '#b89a74', soft: '#b89a74', quiet: '#b89a74', ghost: '#1a0f06', track: '#5d4329', line: '#5d4329',
      lead: '#ffb43c', leadLow: '#1c0f03', leadInk: '#ffb43c', leadTrack: '#7a4c10', leadText: '#ffb43c',
      glow: '#f08a14', glowCool: '#5d4329', keyMain: '#1b1107', keyRest: '#120b05', keyLine: '#b89a74', keyLineA: .3, keySet: '#b89a74', keySetInk: '#0a0502', strip: '#050301', warn: '#0b0704',
      dark: true, glass: '#0a0603', glassHigh: '#120a05', glassLow: '#050301', rimGlow: '#8a5a22', rimA: .16, sheen: .02, veilA: .2,
      tail: '#8a2c12', bedNear: '#070402', bedFar: '#070402', bedCar: '#070402', bedDeep: '#030201', lip: '#8a6236', haze: '#070402', leadTop: '#3a2006', leadRim: '#ffb43c', spillA: .2, beamA: .14, badge: '#24170b', badgeLead: '#ffb43c',
      hot: { lead: '#f07a24', leadLow: '#200c02', leadTop: '#431a04', leadRim: '#f07a24', leadInk: '#ff8f3c', leadTrack: '#7a340c', leadText: '#ff8f3c', slabLeadEnd: '#f07a24', bestLead: '#ff9a4e', glow: '#e85a10', badgeLead: '#f07a24' },
    },
  },

  // ---- the static pictures. dusk: the land as it lies. warm: the same land lit by the alert that leads. cool: lit by any other alert. dead: the app cannot hear, the evening light is gone
  light: (() => {
    const base = { seats: .52, calm: .32, level: .3, ridge: 8, steps: 19, steep: 26, sun: .34, cast: 3.2, far: 40, hazy: .75, sink: .3, sinkFrom: 440, sinkTo: 880, road: '#0b2027', shine: '#8cc4c2', wide: 165, high: 30, thin: 6, grain: 2.2, lineA: .8, darkA: .68, glowAt: .78, glowFar: .3, line: '#8fd0cc', haze: '#3d7880', glow: '#bfeee6', core: '#fff0d6', coreW: 88, coreA: .9, spill: .3, beam: .26, beamC: '#f4ead4', 
      sky: [[0, '#1f4c58'], [.3, '#15343f'], [.62, '#111f33'], [1, '#0a0f1e']], land: [[0, '#031319'], [.22, '#072129'], [.48, '#0e363f'], [.78, '#29626a'], [1, '#62a8a7']] };
    const night = { ...base, road: '#0a0603', shine: '#2b1a0c', haze: '#1c1108', line: '#8a6236', lineA: .62, darkA: .34, glow: '#ff8a30', core: '#ffc888', coreA: .8, coreW: 70, glowAt: .95, glowFar: .085, thin: 2.2, wide: 200, high: 16, spill: .12, beam: .05, beamC: '#c98a48', sun: .2, sky: [[0, '#0e0804'], [1, '#050301']], land: [[0, '#070402'], [.5, '#0d0704'], [1, '#170d06']] };
    return {
      dusk: base, dead: { ...base, seats: 0, beam: 0, spill: .03, road: '#0d1719', shine: '#233437', line: '#67868a', lineA: .55, haze: '#203134', glowAt: .02, glowFar: 0, sky: [[0, '#121d20'], [1, '#05090a']], land: [[0, '#081012'], [.5, '#122124'], [1, '#294044']] },
      warm: { ...base, sink: 0, beam: 0, road: '#a8640f', shine: '#ffcf7a', haze: '#b06f16', line: '#ffe3a6', lineA: .95, land: [[0, '#8a4c0c'], [.25, '#a05c0f'], [.5, '#c27816'], [.8, '#eaa02c'], [1, '#ffd070']] },
      cool: { ...base, sink: 0, beam: 0, road: '#336d73', shine: '#a9d8d4', haze: '#5f9a9c', line: '#e9fffb', lineA: .9, land: [[0, '#2f6a70'], [.25, '#3d7a7e'], [.5, '#528f92'], [.8, '#7db5b4'], [1, '#aadad5']] },
      night, nwarm: { ...night, sink: 0, beam: 0, road: '#4a2806', shine: '#c47c1c', haze: '#4a2b08', line: '#ffb548', lineA: .85, land: [[0, '#2a1503'], [.5, '#4a2806'], [1, '#8a540f']] }, ncool: { ...night, sink: 0, beam: 0, road: '#22160c', shine: '#5d4329', haze: '#2a1b0e', line: '#b89266', lineA: .7, land: [[0, '#1a100a'], [.5, '#2c1d11'], [1, '#4b3520']] },
    };
  })(),

  // ---- type by role: weight, width, narrowest width the engine may use
  type: {
    number: { w: 640, wd: 92, min: 72 }, name: { w: 640, wd: 96, min: 84 }, word: { w: 500, wd: 92, min: 58 }, sure: { w: 600, wd: 92, min: 58 },
    label: { w: 500, wd: 86, min: 60 }, speed: { w: 600, wd: 96, min: 60 }, key: { w: 620, wd: 94, min: 54 },
    ft: { w: 600, wd: 92, min: 92 }, mi: { w: 600, wd: 92, min: 92 }, GHz: { w: 600, wd: 72, min: 72 }, badge: { w: 700, wd: 92, min: 84 },
    least: 19, unit: { share: .5 }, narrow: 72, range: .94,      // narrow, range: a number stands in one of two letter widths, 92 or 72; two numbers with a dash are set 6 % smaller
  },

  line: { road: 1.6, arc: 1, gate: 1.8, end: 2.2, best: 5, near: 7, bar: 4.5, gap: 2.5, stem: 2, hub: 2.2, car: 1.2, ring: 1.3 },
  shape: { tag: 8, key: 24, tagH: 30, tagText: 22, swell: 10, shadow: 13, over: 4, ghost: .9, ghostMid: .12, ghostW: 60, together: 30 },      // swell: how much the edge of a terrace moves. shadow: what a terrace throws on the next one. ghost: how much of the land shows in the outer ghostW dp of a terrace, ghostMid between them. clear, lift (steps): air on both sides of the lit terrace, and how far words stand above the middle. over: how far the lit terrace stands over its neighbours. together: signs closer than this become dots and one count
  gap: { line: 34, lineSmall: 30, keys: 10, side: 6, more: 28 },
  hold: { swap: 2, leader: 2, seat: 5, key: 4 },

  // ---- the rows by how many there are. stack: name over the number, the number as large as it goes. far, farSign: number and sign of what is over a mile away. bend: how far the edge may move where words stand. most: a terrace is never higher
  steps: {
    two: { stack: 1, sign: 92, farSign: 78, air: 14, name: 25, word: 22, num: 80, far: 66, lead: 94, gap: 12.5, most: 141, clear: 10, lift: 1, bend: 10 },
    three: { stack: 1, sign: 76, farSign: 64, air: 13, name: 22, word: 20, num: 66, far: 54, lead: 84, gap: 10.5, most: 128, clear: 6, lift: 1, bend: 9 },
    dense: { sign: 58, farSign: 48, air: 9, name: 20, word: 19, num: 53, far: 42, lead: 72, gap: 8, most: 92, lift: 0, clear: 5, over: 6, bend: 6.5 },
    jam: { sign: 48, farSign: 40, air: 8, name: 19, word: 19, num: 42, far: 34, lead: 52, gap: 6, over: 2, lift: .7, clear: 6, bend: 2.6 },
    denseWide: { sign: 48, farSign: 40, air: 8, name: 19, word: 19, num: 42, far: 34, lead: 52, gap: 6.2, over: 2, lift: .5, clear: 5, bend: 2.8 },
    twoSmall: { stack: 1, sign: 72, farSign: 60, air: 12, name: 21, word: 19, num: 60, far: 50, lead: 74, gap: 10, most: 120, bend: 8 },
    denseSmall: { sign: 50, farSign: 42, air: 9, name: 19, word: 19, num: 45, far: 37, lead: 58, gap: 7, over: 2, lift: 0, clear: 4, most: 75, bend: 5 },
    jamSmall: { sign: 42, farSign: 36, air: 8, name: 19, word: 19, num: 34, far: 29, lead: 43, gap: 5.2, over: 3, lift: .5, clear: 3, bend: 2 },
  },

  /* ---- seats, as in the skeleton. land: drop = how far the horizon falls to the sides, up = above the 6 mi ring, road = half its width at the horizon, size and seed of the mountains */
  geo: {
    '412x915': {
      cx: 206, cy: 259, r0: 46, k: 64, tilt: .74, speed: 46, view: [2, 66, 410, 390], disc: [34, 32, 28, 24], land: { drop: 74, up: 3, road: 4, open: .7, seed: 21.4, flow: { near: 48, run: 2.4, wide: 112, long: 190, warp: .42, mid: .23, fine: .012, high: .95 } },
      labels: [[31680, '6 mi', 63], [10560, '2 mi', 69], [2640, '½ mi', 77.8], [1000, '1,000 ft', 88.6, 7], [300, '300', 128.7], [100, '100', 180]],
      rows: [12, 390, 388, 422], head: [14, 56, 384], keys: { x: 12, y: 820, w: 388, h: 76 }, by: ['two', 'three', 'dense', 'dense', 'jam'],
    },
    '360x640': {
      cx: 180, cy: 203, r0: 36, k: 46, tilt: .74, speed: 30, view: [2, 56, 358, 296], disc: [30, 26, 24, 22], small: 1, land: { drop: 64, up: 3, road: 3.5, shade: 1.25, open: .7, seed: 21.4, flow: { near: 42, run: 2.4, wide: 96, long: 160, warp: .42, mid: .23, fine: .012, high: .95 } },
      labels: [[10560, '2 mi', 70], [2640, '½ mi', 85], [1000, '1,000 ft', 108, 9], [300, '300', 142], [100, '100', 180]],
      rows: [8, 294, 344, 260], head: [12, 51, 336], keys: { x: 10, y: 561, w: 340, h: 66 }, by: ['twoSmall', 'denseSmall', 'jamSmall', 'jamSmall', 'jamSmall'],
    },
    '915x412': {
      cx: 312, cy: 233, r0: 46, k: 66, tilt: .8, speed: 44, view: [110, 24, 520, 408], disc: [34, 32, 28, 24], land: { drop: 74, up: 3, road: 4, open: .7, seed: 21.4, flow: { near: 48, run: 2.4, wide: 112, long: 190, warp: .42, mid: .23, fine: .012, high: .8 } },
      labels: [[31680, '6 mi', 57], [10560, '2 mi', 63.4], [2640, '½ mi', 74], [1000, '1,000 ft', 85.5], [300, '300', 121], [100, '100', 180]],
      rows: [530, 56, 379, 352], head: [532, 46, 371], keys: { x: 12, y: 34, w: 92, h: 360, side: 1 }, by: ['two', 'dense', 'denseWide', 'denseWide', 'jamSmall'],
    },
    '640x360': {
      cx: 190, cy: 199, r0: 38, k: 54, tilt: .8, speed: 34, view: [80, 24, 306, 356], disc: [30, 26, 24, 22], small: 1, tagless: 1, land: { drop: 64, up: 3, road: 3.5, open: .7, seed: 21.4, flow: { near: 42, run: 2.4, wide: 96, long: 160, warp: .42, mid: .23, fine: .012, high: .95 } },
      labels: [[2640, '½ mi', 88], [1000, '1,000 ft', 111], [300, '300', 150]],
      rows: [334, 56, 300, 298], head: [336, 46, 294], keys: { x: 6, y: 30, w: 70, h: 320, side: 1 }, by: ['twoSmall', 'denseSmall', 'jamSmall', 'jamSmall', 'jamSmall'],
    },
  },
};
