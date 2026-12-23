/* THEME of the look RACING GREEN, on the skeleton PICTURE. One object holds everything a look changes without touching code: tones, type, lines,
 * shapes, holds in seconds, the row steps and the seat of every part on the four screen sizes. Units: dp = CSS px.
 *   theme.js   this object                             enamel.js  the painted dial: one picture at rest, one lit yellow, one hot
 *   hud.js     the engine: facts, memory, seats        forms.js   how the skeleton draws each part        look.js   how this look draws it */
window.THEME = {
  font: "'Google Sans Flex', 'Roboto Flex', Arial, sans-serif",   // open (OFL), tabular figures, width axis 25 to 151
  cap: .72,                                           // height of capitals and figures as a share of the size
  loads: ['500 20px "Google Sans Flex"', '700 20px "Google Sans Flex"'],

  /* ---- tones. Three colours that mean something: YELLOW acts on you now, ORANGE closes fast, CREAM is known. Green is the ground, mint is cream seen through it.
   * bg is the lightest ground that lies under free text, so contrast is reckoned on the worst place (tools/truecontrast.mjs reads the real pixels). */
  tone: {
    day: {
      bg: '#043526', lacquer: '#010f0a', lacquer2: '#03241a',         // under free text; the polished parts: hub, wells, road
      mark: '#d8f0e4', markOn: '#fff3d6', line: '#3f8f70', rim: '#4fa382',
      cream: '#fff3d6', ink: '#fff6df', soft: '#cfe9dc', quiet: '#bcdccc', ghost: '#032419',
      disc: '#fff3d6', discInk: '#01140d', frame: '#fff3d6', field: '#ffc21a',
      lead: '#ffc81a', leadBg: '#e9b20a', leadInk: '#0a1409', leadTrack: '#c98f00', leadEnd: '#ffd23a', leadWell: '#c89000',
      hot: '#ff9130', hotBg: '#ff8a24', hotTrack: '#c85f08', hotEnd: '#ffa54e', hotWell: '#d0680c',
      plate: '#e9dbb6', plateInk: '#01140d',                          // black on white states a rule: deaf, Sound off, LAB
      keyBg: '#05492f', mainBg: '#06522f', restBg: '#03261a', edge: '#8fdcb8', edgeA: .55, hair: .16, cutA: .26,
      shade: '#000503', shadeA: .5, spill: .3, slabA: .26, dimEnd: .45,
      lip: '#ffeec4', lipA: .5, far: '#c3c0a6', name: '#fff6df', num: '#fff6df',   // lip: the lit edge of a terrace; far: a sign beyond half a mile
      deeper: '#0a2214', leadMid: '#7a5b00', hotMid: '#8a3a06', leadDeep: '#4c3a00', leadGlint: '#fff0a8', leadEmber: '#8a6700', hotDeep: '#552403', hotGlint: '#ffe2bd', hotEmber: '#a84406',   // deep: the lit enamel where its light has fallen off, glint: its brightest line
      steps: [[0, .34], [.26, .58], [.5, .76]], stepLip: [.5, .34, .2],            // rows: how much of the light is gone at the top and at the foot of a step, near, middle, far
    },
    night: {
      bg: '#030906', lacquer: '#010302', lacquer2: '#030705',
      mark: '#ad996a', markOn: '#c0ad7e', line: '#3f3a22', rim: '#3a361f',
      cream: '#a48a58', ink: '#c4ae7e', soft: '#ad996a', quiet: '#ad996a', ghost: '#050a06',
      disc: '#b39a66', discInk: '#050703', frame: '#a48a58', field: '#7a5210',
      lead: '#f0a21e', leadBg: '#2c1e05', leadInk: '#ffb92e', leadTrack: '#5a3f0c', leadEnd: '#e59a1c', leadWell: '#120c03',
      hot: '#ff8a3a', hotBg: '#3c1a05', hotTrack: '#6a300c', hotEnd: '#f07a28', hotWell: '#180a02', hotInk: '#ffa05a',
      plate: '#a48a58', plateInk: '#080a06',
      keyBg: '#0a1a11', mainBg: '#0a170f', restBg: '#040a07', edge: '#a8905c', edgeA: .34, hair: .1, cutA: .22,
      shade: '#000000', shadeA: .6, spill: 0, slabA: .16, dimEnd: .5,
      lip: '#a8905c', lipA: .42, far: '#85744d', name: '#ad996a', num: '#c4ae7e',
      deeper: '#030705', leadMid: '#120b02', hotMid: '#160802', leadDeep: '#120b02', leadGlint: '#ffb92e', leadEmber: '#4a2e06', hotDeep: '#160802', hotGlint: '#ff9a50', hotEmber: '#5a2408',
      steps: [[.35, .85], [.55, .92], [.7, .96]], stepLip: [.26, .17, .1],
    },
  },

  // ---- type by role: weight, width, narrowest width the engine may squeeze to. One family, one voice: the narrow cut is gone
  type: {
    number: { w: 680, wd: 90, min: 78 },    // never condensed: a long range gets smaller before it gets narrow
    name: { w: 640, wd: 94, min: 70 },
    word: { w: 500, wd: 94, min: 46 },      // direction and movement
    sure: { w: 600, wd: 94, min: 46 },      // certainty: a step heavier than the other words, never grey
    label: { w: 540, wd: 64, min: 52 },     // scale
    calm: { w: 520, wd: 104, min: 80 },     // the one word of the calm screen: large and light
    speed: { w: 680, wd: 92, min: 56 },
    key: { w: 640, wd: 94, min: 44 },
    ft: { w: 540, wd: 88, min: 56 }, mi: { w: 760, wd: 90, min: 56 }, GHz: { w: 540, wd: 66, min: 56 },   // units: a mile looks heavier than a foot
    least: 19,                              // no text below this while driving
    unit: { share: .46, least: 23, most: .82 },   // a unit is about half its number, never as large as the number
  },

  line: { road: 2.5, arc: 2, gate: 3, end: 3, best: 6, near: 9, bar: 6, gap: 3.5, stem: 3, hub: 3, car: 2, ring: 2.5, frame: 6 },
  shape: { plate: 22, solo: 26, tag: 11, key: 26, tagH: 34, tagText: 29, border: 34, lane: 26 },   // lane: width of the road through the rows
  gap: { line: 23, unknown: 14, more: 26, air: 60 },   // air: how much higher than its content a row may be
  hold: { swap: 2, leader: 2, seat: 5, key: 4 },   // seconds: before two rows swap, before a new leader, an empty seat, before the mute key changes its target

  /* ---- row steps. Inside a step every size is fixed: a new alert or a new leader never changes a letter.
   * sign: ring; num: size of the distance under half a mile, to 2 mi, beyond: far is smaller; lead: of the leader's; gap: number to certainty; over: how far the leader's panel reaches past its seat
   * (the last seat keeps that much from the keys); two: every name on two lines (the leader's always is). */
  steps: {
    tall: { tall: 1, x: 13, sign: 74, name: 28, word: 22, num: [80, 76, 72], lead: 94, gap: 19, over: 0 },   // two alerts: name and movement beside the sign, the distance below in the full width
    mid: { sign: 66, name: 22, word: 21, num: [64, 60, 54], lead: 78, gap: 12, over: 0, two: 1 },
    tallWide: { tall: 1, x: 13, sign: 64, name: 26, word: 21, num: [64, 62, 58], lead: 76, gap: 14, over: 0 },
    dense: { sign: 48, name: 20, word: 19, num: [43, 39, 34], lead: 72, gap: 5.6, over: 8 },
    jam: { sign: 41, name: 19, word: 19, num: [33, 31, 29], lead: 54, gap: 4.4, over: 6.5 },
    jamSmall: { sign: 40, name: 19, word: 19, num: [31, 30, 28], lead: 46, gap: 4.4, over: 4 },
    denseWide: { sign: 46, name: 20, word: 19, num: [39, 36, 32], lead: 62, gap: 5.4, over: 6.2 },
    midSmall: { sign: 48, name: 19, word: 19, num: [46, 44, 40], lead: 60, gap: 9, over: 0, two: 1 },
    denseSmall: { sign: 46, name: 19, word: 19, num: [39, 36, 32], lead: 58, gap: 5, over: 4 },
    jamWide: { sign: 40, name: 19, word: 19, num: [31, 29, 28], lead: 50, gap: 4, over: 3.6 },
  },

  /* ---- seats. cx, cy: the car. r0: the hub = 100 ft. k: dp per tenfold distance. view: the picture. frame: its frame, outside the scale.
   * labels: distance, text, bearing on its ring, dp outside it where the boss leaves no room. The seats follow one line that bends a little, so that the lines of text keep one even step; the whole scale has a mirrored seat on the left.
   * low: where "300 ft" goes along its ring when something stands beside you. road: half the width of the road beside the boss. disc: leader, others, others from four alerts up, in a crowd, resting.
   * rows: x, y, w, h. head: x, baseline, w. keys: a row, or a column (side). by: the row step for 2, 3, 4, 5, 6 and more seats. */
  geo: {
    '412x915': {
      cx: 206, cy: 265, r0: 47, k: 58, speed: 48, view: [2, 62, 410, 397], frame: [6, 72, 406, 387], disc: [34, 30, 28, 22, 24], road: 37,
      labels: [[10560, '2 mi', 60], [2640, '½ mi', 65.5], [1000, '1,000 ft', 74.5], [300, '300 ft', 92]], low: 123,
      rows: [12, 397, 388, 418], head: [16, 56, 380], keys: { x: 12, y: 820, w: 388, h: 76 }, by: ['tall', 'mid', 'dense', 'dense', 'jam'],
    },
    '360x640': {
      cx: 180, cy: 206, r0: 37, k: 42, speed: 32, view: [2, 56, 358, 310], frame: [5, 61, 355, 306], disc: [30, 26, 24, 22, 22], small: 1, road: 28,
      labels: [[10560, '2 mi', 57], [2640, '½ mi', 66], [1000, '1,000 ft', 77.5], [300, '300 ft', 94, 6]], low: 131,
      rows: [10, 311, 340, 241], head: [12, 51, 336], keys: { x: 10, y: 558, w: 340, h: 66 }, by: ['denseSmall', 'denseSmall', 'jamSmall', 'jamSmall', 'jamSmall'],
    },
    '915x412': {
      cx: 312, cy: 247, r0: 47, k: 65, speed: 48, view: [110, 24, 514, 408], frame: [114, 28, 510, 402], disc: [34, 30, 28, 22, 24], road: 37,
      labels: [[10560, '2 mi', 62], [2640, '½ mi', 67], [1000, '1,000 ft', 75.5], [300, '300 ft', 91]], low: 124,
      rows: [524, 49, 379, 357], head: [530, 45, 371], keys: { x: 12, y: 32, w: 92, h: 366, side: 1 }, by: ['tallWide', 'mid', 'denseWide', 'denseWide', 'jamWide'],
    },
    '640x360': {
      cx: 196, cy: 214, r0: 38, k: 56, speed: 34, view: [80, 24, 312, 356], frame: [84, 28, 308, 350], disc: [30, 26, 24, 22, 22], small: 1, tagless: 1, road: 28,
      labels: [[10560, '2 mi', 41], [2640, '½ mi', 58], [1000, '1,000 ft', 72], [300, '300 ft', 91]], low: 131,
      rows: [318, 50, 316, 292], head: [322, 43, 306], keys: { x: 6, y: 30, w: 70, h: 320, side: 1 }, by: ['midSmall', 'midSmall', 'denseSmall', 'jamWide', 'jamWide'],
    },
  },
};
