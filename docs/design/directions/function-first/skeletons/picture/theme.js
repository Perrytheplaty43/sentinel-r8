/* THEME of the skeleton PICTURE. One object holds everything a look changes without touching code: tones, type, lines, shapes,
 * holds in seconds, the row steps and the seat of every part on the four screen sizes. Units: dp = CSS px.
 *   theme.js   this object                          a look edits it
 *   hud.js     the engine: facts, memory, seats     a look leaves it alone
 *   forms.js   how each part is drawn               a look replaces any of the functions */
window.THEME = {
  font: "'Roboto Flex', Roboto, Arial, sans-serif",   // open, tabular figures, width axis (the engine narrows letters before it makes them smaller)
  cap: .711,                                          // height of capitals and figures as a share of the size
  loads: ['500 20px "Roboto Flex"', '700 20px "Roboto Flex"'],

  // ---- tones. Day and night have the same names. ink, soft, quiet and mark have 7:1 or more on bg and on the keys.
  tone: {
    day: {
      bg: '#000000',
      road: '#121212', roadEdge: '#5e5e5e', dash: '#474747',         // the road: surface, edges, lane marks
      arc: '#303030', gate: '#6b6b6b',                               // range rings beside the road, and where they cross it
      mark: '#a6a6a6', markOn: '#ffffff',                            // labels of the scale; the two that bound the leader's slab
      slab: '#303030', slabEnd: '#bdbdbd',                           // where an alert can be: surface, ends and best-guess line
      slabLead: '#4b4b4b', slabLeadEnd: '#ffffff',                   // the same for the leader
      frame: '#a6a6a6', field: '#3a3a3a',                            // no distance: the frame outside the scale; the soft field of "anywhere around"
      disc: '#dedede', discInk: '#000000',                           // pictogram in the picture
      ink: '#ffffff', soft: '#cfcfcf', quiet: '#a6a6a6',             // text: full, second, resting (muted, passed)
      ghost: '#7d7d7d',                                              // inside of a hollow number (gone quiet)
      track: '#3d3d3d', line: '#6b6b6b',                             // ring of a row sign; the line with the little car
      lead: '#ffffff', leadInk: '#000000', leadTrack: '#bcbcbc',     // the leader's plate and tag
      key: '#1d1d1d', keyMain: '#343434', keyRest: '#141414', keyFill: '#565656', keyEdge: '#ffffff', keySet: '#ffffff', keySetInk: '#000000',
    },
    night: {
      bg: '#000000', road: '#0c0c0c', roadEdge: '#3e3e3e', dash: '#2c2c2c', arc: '#222222', gate: '#474747', mark: '#9c9c9c', markOn: '#c6c6c6',
      slab: '#202020', slabEnd: '#8d8d8d', slabLead: '#303030', slabLeadEnd: '#c6c6c6', frame: '#7d7d7d', field: '#232323', disc: '#a2a2a2', discInk: '#000000',
      ink: '#c6c6c6', soft: '#a8a8a8', quiet: '#9c9c9c', ghost: '#5c5c5c', track: '#2b2b2b', line: '#474747', lead: '#c6c6c6', leadInk: '#000000', leadTrack: '#8b8b8b',
      key: '#131313', keyMain: '#232323', keyRest: '#0e0e0e', keyFill: '#3a3a3a', keyEdge: '#c6c6c6', keySet: '#c6c6c6', keySetInk: '#000000',
    },
  },

  // ---- type by role: weight, width, narrowest width the engine may squeeze to
  type: {
    number: { w: 720, wd: 90, min: 42 },
    name: { w: 700, wd: 96, min: 52 },
    word: { w: 560, wd: 94, min: 54 },      // direction and movement
    sure: { w: 640, wd: 94, min: 54 },      // certainty: a step heavier than the other words, never grey
    label: { w: 520, wd: 84, min: 60 },     // scale
    speed: { w: 700, wd: 92, min: 60 },
    key: { w: 680, wd: 92, min: 50 },
    ft: { w: 560, wd: 88, min: 60 }, mi: { w: 820, wd: 96, min: 60 }, GHz: { w: 560, wd: 74, min: 60 },   // units: a mile looks heavier than a foot
    least: 19,                              // no text below this while driving
    unit: { share: .5, least: 26, most: .82 },   // a unit is half its number, 26 at least, never as large as the number
  },

  line: { road: 2.5, arc: 2, gate: 3, end: 3, best: 6, near: 9, bar: 6.5, gap: 3.5, stem: 3, hub: 3, car: 2.5, ring: 2.5, frame: 6 },
  shape: { plate: 16, tag: 9, key: 24, keyIn: 6, tagH: 36, tagText: 30 },
  gap: { line: 28, unknown: 16, keys: 8, more: 26, air: 46 },   // air: how much higher than its content a row may be
  hold: { swap: 2, leader: 2, seat: 5, key: 4 },   // seconds: before two rows swap, before a new leader, an empty seat, before the mute key changes its target

  /* ---- row steps. Inside a step every size is fixed: a new alert or a new leader never changes a letter.
   * sign: ring; num, lead: size of the distance, of the leader's; gap: number to certainty; over: how far the leader's plate reaches past its seat (the last seat keeps that much from the keys);
   * two: every name on two lines (the leader's always is). */
  steps: {
    mid: { sign: 62, name: 21, word: 21, num: 54, lead: 75, gap: 12, over: 0, two: 1 },
    dense: { sign: 48, name: 20, word: 19, num: 35, lead: 72, gap: 5.2, over: 5.8 },
    jam: { sign: 42, name: 19, word: 19, num: 28, lead: 56, gap: 4, over: 4.8 },
    denseWide: { sign: 48, name: 20, word: 19, num: 34, lead: 68, gap: 5.5, over: 5.8 },
    midSmall: { sign: 46, name: 19, word: 19, num: 42, lead: 58, gap: 10.5, over: 0, two: 1 },
    denseSmall: { sign: 44, name: 19, word: 19, num: 32, lead: 58, gap: 4.8, over: 3.8 },
  },

  /* ---- seats. cx, cy: the car. r0: the hub = 100 ft. k: dp per tenfold distance. view: the picture. frame: its frame, outside the scale.
   * labels: distance, text, bearing on its ring, tick (stands beside its ring, tied by a tick). disc: leader, others, others from four alerts up, resting.
   * rows: x, y, w, h. head: x, baseline, w. keys: a row, or a column (side). by: the row step for 2, 3, 4, 5, 6 and more seats. */
  geo: {
    '412x915': {
      cx: 206, cy: 289, r0: 46, k: 64, speed: 46, view: [2, 64, 410, 445], frame: [6, 71, 406, 434], disc: [34, 32, 28, 24],
      labels: [[31680, '6 mi', 61.5], [10560, '2 mi', 66], [2640, '½ mi', 70.5], [1000, '1,000 ft', 79], [300, '300', 94, 4], [100, '100', 150, 4]],
      rows: [12, 444, 388, 366], head: [14, 56, 384], keys: { x: 12, y: 816, w: 388, h: 76 }, by: ['mid', 'mid', 'dense', 'dense', 'jam'],
    },
    '360x640': {
      cx: 180, cy: 222, r0: 36, k: 46, speed: 30, view: [2, 58, 358, 332], frame: [5, 64, 355, 331], disc: [30, 26, 24, 22], small: 1,
      labels: [[31680, '6 mi', 52], [10560, '2 mi', 57], [2640, '½ mi', 63], [1000, '1,000 ft', 74], [300, '300', 97, 5], [100, '100', 160, 3]],
      rows: [10, 336, 340, 212], head: [12, 51, 336], keys: { x: 10, y: 556, w: 340, h: 66 }, by: ['denseSmall', 'denseSmall', 'jam', 'jam', 'jam'],
    },
    '915x412': {
      cx: 312, cy: 247, r0: 46, k: 66, speed: 44, view: [110, 24, 514, 408], frame: [114, 28, 510, 400], disc: [34, 32, 28, 24],
      labels: [[31680, '6 mi', 57], [10560, '2 mi', 64.5], [2640, '½ mi', 70], [1000, '1,000 ft', 79], [300, '300', 94, 4], [100, '100', 150, 4]],
      rows: [524, 56, 379, 348], head: [526, 48, 375], keys: { x: 12, y: 34, w: 92, h: 364, side: 1 }, by: ['mid', 'mid', 'denseWide', 'denseWide', 'jam'],
    },
    '640x360': {
      cx: 196, cy: 214, r0: 38, k: 56, speed: 34, view: [80, 24, 312, 356], frame: [84, 28, 308, 344], disc: [30, 26, 24, 22], small: 1, tagless: 1,
      labels: [[31680, '6 mi', 32], [10560, '2 mi', 39.5], [2640, '½ mi', 55], [1000, '1,000 ft', 66], [300, '300', 96, 3], [100, '100', 155, 3]],
      rows: [318, 54, 316, 300], head: [320, 47, 310], keys: { x: 6, y: 30, w: 70, h: 320, side: 1 }, by: ['midSmall', 'midSmall', 'denseSmall', 'jam', 'jam'],
    },
  },
};
