/* SIGNS: what an alert is, drawn on a 32 grid with one line of 2.5. Used in the rings of the rows and on the Mute key.
 *
 *   SIGNS.draw(kind, { solid, ink, bg })   inner SVG on the 32 grid. solid = the kind is certain: the body is filled, its details are cut out in bg.
 *                                          not solid = the body is only an outline.
 *   SIGNS.of(alert)                        the sign of an alert. Flock and plate cameras are both kind 'camera' in the data, but two different things on the road:
 *                                          flock = a pole with a solar panel and one round lens      plate = a box camera over a number plate
 * Kinds: flock plate patrol router report aircraft r8, and bell (a crossed bell: all sound off). Everything else comes from kit/icons.js.
 */
window.SIGNS = (() => {
  const W = 2.5;
  // b = body (filled when certain), l = lines, f = always filled, c = cut out of the body (or drawn in ink when the body is hollow)
  const set = {
    flock: { l: ['M8.5 12.5V29.5', 'M8.5 21H13'], b: ['M3 9.6L16.6 3.2L19.4 8.2L5.8 14.6Z'], ring: [20.8, 21, 7.4], thin: ['M9.9 6.6L12.6 11.5'] },
    plate: { b: ['M7.4 3H24.6A1.8 1.8 0 0 1 26.4 4.8V13.2A1.8 1.8 0 0 1 24.6 15H7.4A1.8 1.8 0 0 1 5.6 13.2V4.8A1.8 1.8 0 0 1 7.4 3Z', 'M5 18.6H27A2 2 0 0 1 29 20.6V27.4A2 2 0 0 1 27 29.4H5A2 2 0 0 1 3 27.4V20.6A2 2 0 0 1 5 18.6Z'], eye: [16, 9, 3.9], c: ['M9.6 22.1V25.9', 'M16 22.1V25.9', 'M22.4 22.1V25.9'] },
    patrol: { l: ['M19.4 3.4A9.8 9.8 0 0 1 28.6 12.6', 'M19 8.6A4.8 4.8 0 0 1 23.4 13'], b: ['M6.9 17.6L8.7 13.2A2 2 0 0 1 10.5 12H16.1A2 2 0 0 1 17.9 13.2L19.7 17.6L21.6 18.6A2 2 0 0 1 22.6 20.3V26.6H4V20.3A2 2 0 0 1 5 18.6Z'], l2: ['M6.2 26.8V29', 'M20.4 26.8V29'], dots: [[8.3, 22.3, 1.5], [18.3, 22.3, 1.5]], cf: ['M9.4 17.3L10.6 14.3H16L17.2 17.3Z'] },
    router: { l: ['M8.4 10.2A6 6 0 0 1 16.6 10.2', 'M4.9 6.6A11 11 0 0 1 20.1 6.6'], b: ['M4.6 14.2H19.2L25.2 19.6L28 20.6A1.6 1.6 0 0 1 29 22.1V26.2H3V15.8A1.6 1.6 0 0 1 4.6 14.2Z'], wheels: [[9, 26.4, 2.5], [23, 26.4, 2.5]], cf: ['M17 16.8H18.4L21.6 19.8H17Z'] },
    report: { b: ['M6 3.6H26A3 3 0 0 1 29 6.6V20A3 3 0 0 1 26 23H16.4L10 28.8V23H6A3 3 0 0 1 3 20V6.6A3 3 0 0 1 6 3.6Z'], cf: ['M10.4 12L12 8.3A1.5 1.5 0 0 1 13.4 7.4H18.6A1.5 1.5 0 0 1 20 8.3L21.6 12A1.8 1.8 0 0 1 22.8 13.7V18.7H20.4V17.2H11.6V18.7H9.2V13.7A1.8 1.8 0 0 1 10.4 12ZM12.9 11.6H19.1L18.2 9.5H13.8Z'] },
    aircraft: { l: ['M6.5 4.6H28.5', 'M17.5 4.6V9', 'M3.6 10.4V17', 'M4 13.6H11', 'M14.6 22.4V26.6', 'M22.6 22.4V26.6', 'M10.4 27.6H26.8'], b: ['M12.6 9.4H19.6A8.6 8.6 0 0 1 28.2 18V19.4A3 3 0 0 1 25.2 22.4H16.2A5.4 5.4 0 0 1 11 18.6L10 14.8V12A2.6 2.6 0 0 1 12.6 9.4Z'], cf: ['M19.4 12.4A5.6 5.6 0 0 1 25 17.4H19.4Z'] },
    r8: { b: ['M5.4 8.6L20.4 23.6A10.6 10.6 0 0 1 5.4 8.6Z'], l: ['M13.4 15.6L18.6 10.4', 'M20.6 3.4A8.6 8.6 0 0 1 28.6 11.4', 'M11.6 24.4L9 28.8H18.4'], f: [[19.4, 9.6, 2.1]] },
    bell: { b: ['M16 4.4A8 8 0 0 1 24 12.4V18.6L26.6 22.6H5.4L8 18.6V12.4A8 8 0 0 1 16 4.4Z'], l: ['M13.2 27.4H18.8'], slash: 'M4.6 4.6L27.4 27.4' },
  };
  const p = (d, more) => `<path d="${d}" ${more}/>`, line = (d, col, w = W) => p(d, `fill="none" stroke="${col}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round"`), dot = ([x, y, r], col, more = '') => `<circle cx="${x}" cy="${y}" r="${r}" fill="${col}" ${more}/>`;
  function draw(kind, { solid = true, ink = 'currentColor', bg = '#000' } = {}) {
    const s = set[kind]; if (!s) return `<g transform="scale(${2 / 3})" color="${ink}">${HK.glyph(kind, solid ? 'solid' : 'outline')}</g>`;
    let o = [...s.l ?? [], ...s.l2 ?? []].map(d => line(d, ink)).join('');
    for (const d of s.b ?? []) o += p(d, `fill="${solid ? ink : bg}" stroke="${ink}" stroke-width="${solid ? 1 : W - .4}" stroke-linejoin="round"`);
    const cut = solid ? bg : ink;
    for (const d of s.c ?? []) o += line(d, cut); for (const d of s.cf ?? []) o += p(d, `fill="${cut}" fill-rule="evenodd"`); for (const q of s.dots ?? []) o += dot(q, cut);
    for (const d of s.thin ?? []) o += line(d, cut, 1.5);
    if (s.eye) { const [x, y, r] = s.eye; o += dot([x, y, r], cut) + dot([x, y, r * .42], solid ? ink : bg); }
    for (const [x, y, r] of s.wheels ?? []) o += dot([x, y, r + 1.4], bg) + dot([x, y, r], ink);
    if (s.ring) { const [x, y, r] = s.ring; o += dot([x, y, r], solid ? ink : bg, `stroke="${ink}" stroke-width="${solid ? 1 : W}"`) + dot([x, y, r * .56], solid ? bg : ink) + (solid ? dot([x, y, r * .24], ink) : ''); }
    if (s.slash) o += line(s.slash, bg, W * 2.7) + line(s.slash, ink);
    for (const q of s.f ?? []) o += dot(q, ink);
    return o;
  }
  return { draw, of: a => a.kind === 'camera' ? (/flock/i.test(a.name) ? 'flock' : 'plate') : a.kind };
})();
