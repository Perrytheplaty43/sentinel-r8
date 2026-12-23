/* Every leading alert with every second alert, and what else can come on top. Proof, not design pages: pairs.html (412 x 915), pairs-small.html (360 x 640), pairs-wide.html (915 x 412), pairs-low.html (640 x 360).
 * The same four pages end in -big for font scale 2.0 */
window.PAIRS = (layout, H = 318, big = 0) => {
  const { cam, beside, unknown, passed, withYou, memory, air, S, deaf, put } = FACTS, n = { ahead: 'Ahead', beside: 'Beside', behind: 'Behind', with: 'With you', unknown: 'Unknown', passed: 'Passed', memory: 'From memory', air: 'Aircraft' }, id = s => `${layout}${big ? 'B' : ''}-${s}`;
  const L = { ahead: cam, beside, behind: { ...cam, b: 142, trend: undefined }, with: withYou, unknown, passed, memory, air }, router = { kind: 'router', name: 'Patrol router', where: 'ahead', whereText: 'Ahead', dist: 300, text: '~300 ft' };
  const st = (a, o) => ({ layout, big, speed: a === 'unknown' ? 6 : 47, heading: a === 'unknown' ? null : H, alert: L[a], ...(a !== 'passed' || !o.muted ? o : { ...o, muted: 0 }) }), more = s => ({ ...s, more: 3 });
  for (const a in L) for (const b in S) put(id(`${a}-${b}`), `${n[a]} leads, second ${b}`, st(a, { second: more(S[b]) }));
  for (const a in L) put(id(`all-${a}`), `${n[a]} leads, second, area, Bluetooth off, sound off, no GPS`, st(a, { second: more(S.behind), area: 1, deaf, soundOff: 1, noGps: 1 }));
  for (const a in L) put(id(`area2-${a}`), `${n[a]} leads, second, area`, st(a, { second: more(S.behind), area: 1 }));
  for (const a in L) put(id(`area-${a}`), `${n[a]} leads, area`, st(a, { area: 1 }));
  for (const a in L) put(id(`muted-${a}`), `${n[a]}, muted, Bluetooth off`, st(a, { muted: 4, deaf }));
  for (const a in L) put(id(`mutedall-${a}`), `${n[a]}, muted, second, area, sound off`, st(a, { muted: 4, area: 1, soundOff: 1, second: more(S.beside) }));
  for (const a in L) put(id(`lab-${a}`), `Sentinel R8, ${a}, second`, st(a, { lab: 1, second: more(S.ahead) }));
  for (const a in L) for (const b of ['ahead', 'behind', 'beside']) put(id(`labdeaf-${a}-${b}`), `Sentinel R8, ${a}, Bluetooth off, second ${b}`, st(a, { lab: 1, deaf, second: more(b === 'ahead' ? router : S[b]) }));
  for (const a in L) put(id(`laball-${a}`), `Sentinel R8, ${a}, Bluetooth, sound and GPS off`, st(a, { lab: 1, deaf, soundOff: 1, noGps: 1, second: more(router) }));
};
