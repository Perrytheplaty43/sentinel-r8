/* The facts of every frame, once, for all pages. FINAL.md names them. Heading: any value; the app has it while the car moves and holds the last one while it stands.
 * Words of a place come only from FD.place() or from the table W here, so that one place has one word on every surface */
window.FACTS = (() => {
  const W = { ahead: 'Ahead', beside: 'Beside you', behind: 'Behind', with: 'Moving with you', unknown: 'Direction unknown' };
  const cam = { kind: 'camera', name: 'Flock camera', b: 38, exact: true, trend: 'Getting closer', dist: 410, num: '410', level: 'alert' };
  const patrol = { kind: 'patrol', name: 'Radar controller', level: 'alert' };
  const at = (a, where, e) => ({ ...a, where, whereText: W[where], ...e });
  const bear = b => { const p = FD.place(b); return { where: p.where, side: p.side, whereText: p.whereText, exact: true }; };
  const second = { kind: 'camera', name: 'Flock camera', ...bear(142), dist: 1056, text: '0.2 mi', more: 3 };
  const ahead = at(patrol, 'ahead', { dist: 450, num: '450' });
  const several = { speed: 47, heading: 318, alert: ahead, second };
  const unknown = at(patrol, 'unknown');
  const beside = at(patrol, 'beside', { note: 'Side unknown', dist: 150, num: '150' });
  const behind = at(patrol, 'behind', { dist: 150, num: '150' });
  const withYou = at(patrol, 'with', { note: 'for 1:35', dist: 150, num: '150' });
  const memory = { kind: 'memory', name: 'Plate camera', b: 38, exact: true, dist: 410, num: '410', level: 'alert' }; // known from before, not heard: the engine adds "From memory"
  const air = { kind: 'aircraft', name: 'Police aircraft', b: -30, exact: true, dist: 16896, num: '3.2', unit: 'mi', level: 'alert' };
  const passed = { ...cam, b: 180, trend: undefined, note: 'Behind', dist: 300, num: '300', level: 'passed' };
  const weak = { kind: 'camera', name2: 'Possible', name: 'Flock battery', level: 'faint' };
  const faint = at(weak, 'behind', { dist: 800, num: '800' });
  const r8 = at({ kind: 'r8', name: 'R8 detector', level: 'alert' }, 'ahead', { band: 'Ka', freq: '34.712' });
  const S = { ahead: at({ kind: 'patrol', name: 'Radar controller' }, 'ahead', { dist: 300, text: '~300 ft' }), beside: at({ kind: 'patrol', name: 'Radar controller' }, 'beside', { dist: 150, text: '~150 ft' }), behind: second, with: at({ kind: 'patrol', name: 'Radar controller' }, 'with', { dist: 150, text: '~150 ft' }), unknown: at({ kind: 'patrol', name: 'Radar controller' }, 'unknown', { text: '' }), passed: at({ kind: 'camera', name: 'Flock camera' }, 'behind', { whereText: 'Passed', exact: false, text: '300 ft' }) };
  const deaf = { a: 'Bluetooth is off', b: 'Most signals are not heard' };
  const put = (id, label, st, size) => document.body.insertAdjacentHTML('beforeend', `<section class="fd${st.night ? ' night' : ''}" data-frame="${id}" data-size="${size ?? { q: '360x640', l: '915x412', s: '640x360' }[st.layout] ?? '412x915'}" data-label="${label}"${st.idle ? ' data-parked' : ''}>${FD.draw(st)}</section>`);
  return { withYou, memory, air, cam, patrol, at, second, S, ahead, several, unknown, beside, behind, passed, weak, faint, r8, deaf, put, H: 318 };
})();
