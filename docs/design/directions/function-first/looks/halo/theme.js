/* THEME of HALO on the skeleton PICTURE. One object holds everything a look changes without touching code: tones, type, lines, shapes,
 * holds in seconds, the row steps and the seat of every part on the four screen sizes. Units: dp = CSS px.
 *   theme.js   this object                          a look edits it
 *   hud.js     the engine: facts, memory, seats     a look leaves it alone
 *   forms.js   how each part is drawn               a look replaces any of the functions */
window.THEME = {
  font: "'Google Sans Flex', 'Roboto Flex', Roboto, Arial, sans-serif",   // open (OFL), round figures like the rings, tabular, width axis 25 to 151
  cap: .72,                                           // height of capitals and figures as a share of the size
  loads: ['500 20px "Google Sans Flex"', '700 20px "Google Sans Flex"'],

  /* ---- light. Two sources, no more: the lamp under the car (white, cooler the farther it runs; it also stands behind the edge of the disc) and the alert
   * that acts on you now (amber). Both show in ONE material, dark smoked glass lit from within. Only 'closing fast' fills a surface: full orange means something. */
  tone: {
    day: {
      bg: '#03060a',
      line: '#5b6f7c', gate: '#7c92a0', track: '#3a4a55',            // engraving that is not lit by anything
      mark: '#c6d6df',                                               // labels of the scale
      slab: '#a9cbe0', slabEnd: '#d3e4ee', smoke: '#0a131a',         // white light in the glass; edges and best guess; the glass itself
      amber: '#f3ab36', edge: '#ffc968', hot: '#ffe3ae', ember: '#160c03',        // the leader's light; the edges of its glass; its core; its glass
      fast: '#ff7426', fastEdge: '#ff9d62', fastHot: '#fff0dc',      // closes fast: a full fill
      sun: '#d98412', fastSun: '#ea4d08',                            // what the leader's light does to the ground
      disc: ['#ffffff', '#c4d6e0'], discInk: '#05101a',              // lens with the pictogram
      ink: '#f3f9fc', soft: '#b7c8d2', quiet: '#96a9b4',             // text: full, second, resting (muted, passed)
      ghost: '#0a1319',                                              // inside of a hollow number (gone quiet)
      leadInk: '#f3f9fc', leadSoft: '#d9cdbb', num: '#ffc765', fastNum: '#ff9d62',                                // letters of the leader: name, direction, distance
      fastInk: '#150500', fastPlate: '#ff7a30',                      // letters on the full orange; the plate of 'closing fast' on the dark
      step: '#a9cbe0', cut: '#e6f3fa', glass: '#070d12',             // light on the terraces, on their edges; their body
      key: '#10181e', keyMain: '#1b2830', keyRest: '#0b1217', keyEdge: '#eaf6fc', keyFill: '#f3ab36',   // the bar of keys: flat
      flag: '#e8f3f8', flagInk: '#05101a',
    },
    night: {
      bg: '#020101',
      line: '#4c3420', gate: '#5a3f28', track: '#3a2716', mark: '#bc9b78',
      slab: '#a77e52', slabEnd: '#b08a5e', smoke: '#0c0704',
      amber: '#c97c1c', edge: '#e09a34', hot: '#ffd590', ember: '#120801', fast: '#c9560f', fastEdge: '#ee7f35', fastHot: '#ffc79a',
      sun: '#7a4408', fastSun: '#7e2c06',
      disc: ['#c9a178', '#8f6d49'], discInk: '#0a0502',
      ink: '#cfae88', soft: '#b89871', quiet: '#b59572', ghost: '#0b0603',
      leadInk: '#ffc061', leadSoft: '#e0a552', num: '#ffc061', fastNum: '#ee7f35', fastInk: '#0a0300', fastPlate: '#ee7f35',
      step: '#6b4524', cut: '#b07d48', glass: '#070402',
      key: '#110a05', keyMain: '#21150a', keyRest: '#0b0704', keyEdge: '#cfae88', keyFill: '#a35f0c',
      flag: '#c9a178', flagInk: '#0a0502', dark: 1,                  // dark: no full fill, not even for 'closing fast'
    },
  },

  // ---- type by role: weight, width, narrowest width the engine may squeeze to
  type: {
    number: { w: 640, wd: 92, min: 42, ls: -.035 },
    name: { w: 640, wd: 90, min: 52, ls: -.005 },
    word: { w: 500, wd: 90, min: 46 },      // direction and movement
    sure: { w: 620, wd: 90, min: 46 },      // certainty: a step heavier than the other words, never grey
    label: { w: 520, wd: 74, min: 60 },     // scale
    speed: { w: 640, wd: 96, min: 60, ls: -.03 },
    state: { w: 500, wd: 98, min: 60, ls: -.01 },   // Listening, Not listening
    key: { w: 640, wd: 94, min: 50 },
    unit: { w: 560, wd: 88, min: 60 },      // ft, mi, GHz: one voice
    least: 19,                              // no text below this while driving
    units: { share: .48, least: 23, most: .82 },   // a unit is about half its number, 23 at least
  },

  line: { best: 2.4, bar: 3.4, stem: 1.2, frame: 5 },
  shape: { bend: [4, 4, 3.2, 2.2, 2], bar: 24, barIn: 6, barGap: 2, block: 2, crowd: 24 },   // bend: how much a terrace edge hangs through, for up to 2, 3, 4, 5, 6 rows; bar: radii and gaps of the keys; block: height of a block; crowd: size of a sign in a crowd
  gap: { line: 24, unknown: 14, more: 26, air: 34 },   // air: how much higher than its content a row may be
  hold: { swap: 2, leader: 2, seat: 5, key: 4 },   // seconds: before two rows swap, before a new leader, an empty seat, before the mute key changes its target

  /* ---- row steps. Inside a step every size AND every width is fixed: a new alert or a new leader never changes a letter. Only a string that does not fit gives way, alone.
   * sign: ring with its pointer; num, lead: size and width of the distance, of the leader's; name: size and width; word, sure: second line, left and right;
   * gap: number to certainty; pad: free space in the leader's band above and below its text; over: how far the band may reach over its neighbours' free space; stack: high rows, name over number over the second line; two: every name on two lines (no step needs it now). */
  steps: {
    pair: { sign: 84, name: [26, 92], word: 21, sure: 24, num: [62, 88], lead: [92, 84], gap: 14, pad: 18, over: 3, stack: 1 },
    trio: { sign: 80, name: [23, 92], word: 20, sure: 22, num: [54, 88], lead: [80, 84], gap: 10.5, pad: 10, over: 9, stack: 1 },
    quad: { sign: 66, name: [21, 90], word: 20, sure: 22, num: [44, 86], lead: [76, 82], gap: 8, pad: 9, over: 9 },
    dense: { sign: 58, name: [20, 90], word: 19, sure: 20.5, num: [38, 84], lead: [72, 80], gap: 6.4, pad: 9, over: 8 },
    jam: { sign: 50, name: [19, 88], word: 19, sure: 19.5, num: [32, 84], lead: [52, 82], gap: 5.4, pad: 7.5, over: 5 },
    denseSide: { sign: 52, name: [19.5, 88], word: 19, sure: 19.5, num: [35, 82], lead: [52, 78], gap: 5, pad: 7, over: 4.5 },
    pairSmall: { sign: 60, name: [21, 90], word: 19, sure: 20, num: [42, 84], lead: [60, 82], gap: 9, pad: 9, over: 6, stack: 1 },
    trioSmall: { sign: 54, name: [19, 86], word: 19, sure: 19.5, num: [36, 80], lead: [54, 76], gap: 6, pad: 6, over: 6 },
    jamSmall: { sign: 44, name: [19, 84], word: 19, sure: 19, num: [30, 80], lead: [46, 76], gap: 4, pad: 4, over: 4 },
  },

  /* ---- seats. cx, cy: the car. D: how far the eye is, t: how steep it looks down (1 = straight from above). rings: radius of 100, 300, 1,000 ft, 1/2, 2, 6 mi on the disc.
   * road: half its width at the edge of the disc and at the car. view: where signs may stand. labels: the scale. xr: right edge of its column, col: height of 6 mi, 2 mi, 1/2 mi, 1,000 ft in it;
   * 100 and 300 ft hang under their rings on the road behind the car. disc: leader, others, others from four alerts up, resting. rows: x, y, w, h. head: x, baseline, w. keys: a row, or a column (side).
   * word: baseline of Listening. by: the row step for 2, 3, 4, 5, 6 and more seats. lab: what is different in Sentinel R8, whose bands need room outside the disc */
  geo: {
    '412x915': {
      cx: 206, cy: 248, D: 1300, t: .74, rings: [58, 96, 134, 186, 230, 274], road: [6, 37], speed: 47, view: [2, 64, 410, 402], disc: [34, 31, 28, 24],
      labels: { xr: 390, col: [100, 133, 166, 197] }, word: 478,
      rows: [12, 408, 388, 405], head: [14, 56, 384], keys: { x: 12, y: 821, w: 388, h: 72 }, by: ['pair', 'trio', 'quad', 'dense', 'jam'],
      lab: { cy: 241, rings: [58, 92, 126, 160, 200, 240], labels: { xr: 390, col: [113, 141, 169, 197] } },
    },
    '360x640': {
      cx: 180, cy: 194, D: 1050, t: .69, rings: [48, 80, 112, 148, 184, 220], road: [5, 30], speed: 32, view: [2, 56, 358, 308], disc: [29, 26, 24, 21], small: 1,
      labels: { xr: 342, col: [81, 106, 131, 156] }, word: 372,
      rows: [10, 312, 340, 238], head: [12, 51, 336], keys: { x: 10, y: 557, w: 340, h: 64 }, by: ['pairSmall', 'trioSmall', 'jamSmall', 'jamSmall', 'jamSmall'],
      lab: { cy: 190, rings: [48, 76, 104, 130, 160, 188], labels: { xr: 342, col: [94, 116, 138, 160] } },
    },
    '915x412': {
      cx: 312, cy: 220, D: 1350, t: .77, rings: [59, 100, 142, 186, 236, 282], road: [6, 38], speed: 47, view: [112, 28, 520, 388], disc: [34, 31, 28, 24],
      labels: { xr: 512, col: [68, 101, 134, 167] }, word: 344,
      rows: [536, 58, 367, 334], head: [540, 48, 361], keys: { x: 12, y: 34, w: 92, h: 354, side: 1 }, by: ['pair', 'quad', 'dense', 'denseSide', 'jamSmall'],
      lab: { cy: 222, rings: [59, 94, 128, 160, 200, 240], labels: { xr: 512, col: [92, 120, 148, 176] } },
    },
    '640x360': {
      cx: 192, cy: 188, D: 1000, t: .84, rings: [43, 70, 98, 128, 154, 182], road: [5, 26], speed: 33, view: [80, 26, 314, 336], disc: [29, 26, 24, 21], small: 1,
      labels: { xr: 304, col: [64, 83, 102, 121] }, word: 300,
      rows: [326, 54, 304, 288], head: [328, 45, 302], keys: { x: 6, y: 30, w: 70, h: 308, side: 1 }, by: ['pairSmall', 'trioSmall', 'trioSmall', 'jamSmall', 'jamSmall'],
      lab: { cy: 188, rings: [43, 68, 92, 116, 136, 158], labels: { xr: 304, col: [80, 99, 118, 137] } },
    },
  },
};
