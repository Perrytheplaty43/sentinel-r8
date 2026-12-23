/* CHRONOMETER, everything but the driving screen. Uses chrono.js for every dial, line, marker and color; adds no second system.
   One idea holds these pages together: the light. It lies around you, it goes to where something is, and on a page it lies on the part of the rim you are at. */
window.RS = (() => {
  const { at, pol, poly, circ, f, mix, ease, away, nid } = CH;
  const svg = (w, h, inner, st = '') => `<svg class="ch-svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" style="${st}">${inner}</svg>`;

  /* Type at font scale 2.0 on Android 14 and later: small type nearly doubles, large type grows little. */
  const F2 = [[12, 24], [14, 26], [16, 28], [18, 31], [20, 33], [24, 36], [28, 39], [36, 45], [40, 47]], big = n => { const i = F2.findIndex(q => q[0] >= n); if (i <= 0) return i ? n * 1.17 : 24; const [a, x] = F2[i - 1], [b, y] = F2[i]; return Math.round(mix(x, y, (n - a) / (b - a))); };

  /* A dial of any size without its number, at rest or with strength v(p) on its lines. */
  const face = ({ C, R, v = null, ang, k = 1 }) => {
    const g = at(...C, R), cp = nid('c'), gl = CH.glow(g), clip = x => `<g clip-path="url(#${cp})">${x}</g>`; let o = `<defs>${gl.def}<clipPath id="${cp}"><path d="${circ(g.C, R)}"/></clipPath></defs>` + CH.rim(g);
    if (!v) o += clip(CH.plate(g, { k, ang }) + CH.engraving(g, { ang }));
    else o += clip(CH.plate(g) + CH.engraving(g, { only: p => v(p) < .02 }) + CH.buckets(CH.steps.filter(p => v(p) >= .02).map(p => [mix(.62, 1, ease(v(p) * 1.6)), CH.line(g, p, v(p), { to: g.R + 4 })]), 20).map(([a, d]) => `<path d="${d}" fill="${gl.id}" opacity="${f(a)}"/>`).join(''));
    return o + `<circle cx="${g.H[0]}" cy="${f(g.H[1])}" r="${f(g.rs)}" style="fill:var(--ground)"/>` + CH.well(g.H, g.rs, 'var(--lume-out)', 2.4 * g.s, 0, .55);
  };

  /* The kind, small. The camera leaves its plate behind: at this size the letters are crumbs. */
  const kind = (k, w, color = 'currentColor', out = false) => { const cam = k === 'camera', h = cam ? w * 26 / 44 : w; return `<svg width="${f(w)}" height="${f(h)}" viewBox="${cam ? '2 2 44 26' : '1 1 46 46'}" style="display:block;overflow:hidden;color:${color}">${HK.glyph(k, out ? 'outline24' : 'solid24')}</svg>`; };

  /* The small dial of one source: its kind in the middle, its bearing on the rim, counted from the same low seat as on the big dial, so "beside" stands at the same height everywhere. Logs, map, mini display, widget.
   *   look: 'live' disc full of light, hot marker | 'faint' dark disc, outline of light, kind as an outline, marker in light, never hot | 'log' quiet ring, lume marker | 'muted' all outlines in text-2 */
  const small = (m, k, size, look = 'log') => {
    const C = [30, 30], live = look === 'live', out = look === 'muted', faint = look === 'faint', R = 22.6, ring = m && m.kind === 'ring', id = nid('s'), a2 = (r, a) => pol([0, 0], r, a);
    const mk = m ? CH.edge(m, C, R, { t: 7.4, L: 17, w: 4.9, over: 8.5, box: [-3, 63], free: 12 }) : '', ink = live ? 'var(--ink)' : out ? 'var(--text-2)' : faint ? 'var(--lume)' : 'var(--text)';
    const gap = mk ? `<mask id="${id}"><path d="M-6-6H66V66H-6z" fill="#fff"/>${ring ? '<circle cx="30" cy="30" r="24" fill="none" stroke="#000" stroke-width="13"/>' : `<path d="${mk}" fill="#000" stroke="#000" stroke-width="5.4"/>`}</mask>` : '';
    const body = live ? `<circle cx="30" cy="30" r="${ring ? 17.2 : R + .6}" style="fill:var(--lume)" ${mk && !ring ? `mask="url(#${id})"` : ''}/>` : ring ? '' : `<circle cx="30" cy="30" r="${R}" fill="none" style="stroke:var(--${out ? 'text-2' : faint ? 'lume' : 'well'})" stroke-width="${faint ? 2.6 : 2.2}" ${mk ? `mask="url(#${id})"` : ''}/>`;
    // the kind gives way to the marker: straight away from it, and up when the marker is low
    const w = k === 'camera' ? (ring ? 24 : 28) : ring ? 22 : 24, h = k === 'camera' ? w * 26 / 44 : w, sh = !m || ring || m.kind === 'with' ? [0, 0] : m.kind === 'both' ? [0, -2.6] : m.kind === 'point' ? a2(-4.2, CH.toRim(m.b)) : a2(-2.4, CH.toRim(m.b));
    return `<svg width="${size}" height="${size}" viewBox="0 0 60 60" style="flex:none;display:block;overflow:visible">${gap}${body}${mk ? `<path d="${mk}" ${out ? 'fill="none" style="stroke:var(--text-2)" stroke-width="2.2" stroke-linejoin="round"' : `style="fill:${live ? 'var(--hot)' : 'var(--lume)'}"`}/>` : ''}<svg x="${f(30 - w / 2 + sh[0])}" y="${f(30 - h / 2 + sh[1])}" width="${w}" height="${f(h)}" viewBox="${k === 'camera' ? '2 2 44 26' : '1 1 46 46'}" style="color:${ink};overflow:hidden">${HK.glyph(k, out || faint ? 'outline24' : 'solid24')}</svg></svg>`;
  };

  /* The rolled-out rim: a hairline that is lit where you are. Tabs, views. Never a triangle: a triangle is a bearing. */
  const views = (names, active, { x, y, w, fs = 18, gap = 28 }) => `<div style="position:absolute;left:0;top:${y}px;width:${w}px;height:1.5px;background:var(--edge)"></div><div class="v-bar" style="left:${x}px;top:${y - 46}px;gap:${gap}px;right:0" data-scroll>${names.map(n => `<div class="v-word ${n === active ? 'on' : ''}" role="tab" aria-selected="${n === active}" data-touch="${n}" style="font-size:${fs}px">${n}</div>`).join('')}</div>`;
  const tabs = (active, { w = 412, h = 915, state = 'off', fs2, ...o } = {}) => CH.tabs({ w, y: h - (h < 700 ? 112 : 130) }, { active, state, fs: fs2 ? 25 : 19, ...o });

  /* One drive as time. Its start stands over the left end, its end over the right end. One engraved line per minute; where something was heard the line is tall and lit, and its kind stands on it. */
  const minutes = (w, n, hits) => { const px = w / n; let rest = '', lit = '', k = ''; for (let i = 0; i <= n; i++) { const X = Math.max(1, Math.min(w - 1, i * px)), hit = hits.find(q => q[0] === i); hit ? (lit += `M${f(X - 2.5)} 20h5v21h-5z`, k += `<div style="position:absolute;left:${f(Math.min(w - 20, Math.max(0, X - 10)))}px;top:${hit[1] === 'camera' ? 3 : -2}px;color:var(--text)">${kind(hit[1], hit[1] === 'camera' ? 20 : 19)}</div>`) : rest += `M${f(X - .8)} ${i % 2 ? 32 : 27}h1.6V41h-1.6z`; } return `<div aria-hidden="true" style="position:relative;width:${w}px;height:43px"><svg width="${w}" height="43" style="position:absolute;left:0;top:0;overflow:visible"><path d="${rest}" style="fill:var(--line)" opacity=".62"/><path d="${lit}" style="fill:var(--lume)"/></svg>${k}</div>`; };

  /* Switch. On: the well is full of light. Off: an empty well, an empty ring on the left. And the word beside it. */
  const sw = on => `<svg width="58" height="32" viewBox="0 0 58 32" style="display:block;flex:none">${on ? '<rect width="58" height="32" rx="16" style="fill:var(--lume)"/><circle cx="42" cy="16" r="11.5" style="fill:var(--ink)"/><path d="M42 10.5v11" style="stroke:var(--lume)" stroke-width="2.6" stroke-linecap="round"/>' : '<rect x="1" y="1" width="56" height="30" rx="15" style="fill:var(--key);stroke:var(--text-2)" stroke-width="2"/><circle cx="16" cy="16" r="8" fill="none" style="stroke:var(--text-2)" stroke-width="2.6"/>'}</svg>`;
  const chev = open => `<svg width="22" height="22" viewBox="0 0 22 22" style="display:block;flex:none"><path d="${open ? 'M5 8 11 14 17 8' : 'M8 5 14 11 8 17'}" fill="none" style="stroke:var(--text-2)" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/></svg>`;

  /* The map is the dial with its face taken out: the same rim, on the outline of the figure 0, around the same black disc: you. Bearings are counted from you, as on the dial. The rim is a bare edge. Only the part toward the source is lit.
   * An exact source on the map carries the hot color itself, with a line from you to it. Everything else says its side on the rim, with the markers of the dial: dart (source outside the map), sector, both sides, front and rear, closed ring. Unknown direction never puts a sign on the map. */
  const WIN = { p: { C: [206, 388], a: 184, b: 231, n: 2.7, t: 12 }, q: { C: [180, 276], a: 158, b: 138, n: 2.7, t: 10 }, l: { C: [240, 208], a: 214, b: 166, n: 2.7, t: 12 }, s: { C: [172, 182], a: 150, b: 144, n: 2.7, t: 10 } };
  const rad = (W, b, grow = 0) => { const s = Math.abs(Math.sin(b * Math.PI / 180)), c = Math.abs(Math.cos(b * Math.PI / 180)); return (Math.pow(s / (W.a + grow), W.n) + Math.pow(c / (W.b + grow), W.n)) ** (-1 / W.n); };
  const winPath = (W, grow = 0) => poly(Array.from({ length: 180 }, (_, i) => pol(W.C, rad(W, i * 2, grow), i * 2)));
  const mapRim = (W, m, { inside = true, look = 'live', deaf = false } = {}) => {
    const { C, t } = W, id = nid('r'), g0 = 5, seg = (a, z, i, o) => { const n = Math.max(1, Math.ceil((z - a) / 1.5)); return poly([...Array.from({ length: n + 1 }, (_, j) => pol(C, rad(W, a + (z - a) * j / n, o), a + (z - a) * j / n)), ...Array.from({ length: n + 1 }, (_, j) => pol(C, rad(W, z - (z - a) * j / n, i), z - (z - a) * j / n))]); };
    if (deaf) return `<path d="${[[-172, -141], [-113, -78], [-40, -21], [13, 47], [78, 98], [124, 159]].map(([a, z]) => seg(a, z, g0 + 1, g0 + 4)).join('')}" style="fill:var(--hatch)"/>`;   // broken, as on the dial
    let k = `<path d="${winPath(W, g0 + 1)}" fill="none" style="stroke:var(--well)" stroke-width="1.6"/>`; if (!m) return k;
    const mid = m.kind === 'ring' ? [] : m.kind === 'both' ? [90, -90] : m.kind === 'with' ? [0, 180] : [m.b], w = m.kind === 'band' ? (m.half ? 30 : 50) : m.kind === 'point' ? 10 : 24, hot = look === 'live', out = look === 'muted';
    if (m.kind === 'point' && inside) return k + (out ? '' : `<path d="${seg(m.b - w, m.b + w, g0 - 1, g0 + t)}" style="fill:var(--lume)"/>`);
    let d; if (m.kind === 'point') { const u = pol([0, 0], 1, m.b), n = pol([0, 0], 1, m.b + 90), r = rad(W, m.b, g0), p = (d, q) => [C[0] + u[0] * d + n[0] * q, C[1] + u[1] * d + n[1] * q]; d = poly([p(r - 46, -17), p(r + 20, 0), p(r - 46, 17)]); }
    else d = m.kind === 'ring' ? Array.from({ length: 28 }, (_, i) => seg(i * 360 / 28 - 4.5, i * 360 / 28 + 4.5, g0 - 2, g0 + t)).join('') : mid.map(q => seg(q - w, q + w, g0 - 2, g0 + t)).join('');
    k += m.kind === 'ring' ? `<path fill-rule="evenodd" d="${winPath(W, g0 + t + 4)}${winPath(W, g0 - 8)}" style="fill:var(--ground)"/>` : `<path d="${d}" style="fill:var(--ground);stroke:var(--ground)" stroke-width="13" stroke-miterlimit="2.4"/>`;
    return k + `<path data-mark="first" d="${d}" ${out ? 'fill="none" style="stroke:var(--text-2)" stroke-width="3" stroke-linejoin="round"' : `style="fill:var(--${hot ? 'hot' : 'lume'})"`}/>`;
  };
  return { svg, big, face, kind, small, views, tabs, minutes, sw, chev, WIN, rad, winPath, mapRim };
})();

/* The parked pages, for any width, height and font scale. fs2 = font scale 2.0. A page scrolls; the tab bar and the last key do not. */
RS.page = {};
RS.scroll = (top, bottom, m, html, style = '') => `<div data-scroll style="position:absolute;left:${m - 12}px;right:${m - 12}px;padding:0 12px;top:${top}px;height:${bottom - top}px;overflow:hidden;${style}">${html}</div>`;
RS.page.logs = ({ w = 412, h = 915, fs2 = false, drives, most = 99 }) => {
  const { views, tabs, minutes, small, svg, big } = RS, z = n => fs2 ? big(n) : n, m = w < 400 ? 20 : 28, t = tabs('Logs', { w, h, fs2 }), W = w - 2 * m, top = fs2 ? 60 : 54, vy = top + (fs2 ? 116 : 102);
  const share = `<svg width="24" height="24" viewBox="0 0 48 48" style="flex:none"><path fill="none" stroke="currentColor" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" d="M24 30V6M14 15 24 5.500 34 15M8 27V38a4 4 0 0 0 4 4H36a4 4 0 0 0 4-4V27"/></svg>`; let n = 0, b = '';
  for (const [when, sum, len, rows] of drives) { if (n >= most) break;
    b += `<div class="d-head" style="gap:0 12px"><b style="font-size:${z(20)}px;line-height:1.2">${when[0]}</b>${fs2 ? '' : `<span style="font-size:${z(17)}px;line-height:1.25">${sum}</span>`}<b style="font-size:${z(20)}px;line-height:1.2">${when[1]}</b>${fs2 ? `<span style="font-size:${z(17)}px;line-height:1.25;flex:1 0 100%">${sum}</span>` : ''}</div>${minutes(W, len, rows.map(r => [r[6], r[1]]))}`;
    for (const [mk, k, name, side, dist, time, , look] of rows) if (n++ < most) b += `<div class="l-row ${fs2 ? 'is-tall' : ''}" role="button" aria-label="${[name, side.toLowerCase(), dist.replace(' ft', ' feet').replace(' mi', ' miles'), time].filter(Boolean).join(', ')}" data-touch="${name}">${small(mk, k, fs2 ? (w < 400 ? 50 : 58) : w < 400 ? 44 : 50, look || 'log')}<div class="l-a"><div style="font-weight:600;font-size:${z(18)}px;line-height:1.22">${name}</div><div style="font-size:${z(16)}px;line-height:1.25;color:var(--text-2)">${side}</div></div><div class="l-b"${fs2 ? ` style="padding-left:${w < 400 ? 60 : 68}px"` : ''}>${fs2 && !dist ? '' : `<div style="font-weight:600;font-size:${z(18)}px;line-height:1.22">${dist || '&nbsp;'}</div>`}<div style="font-size:${z(16)}px;line-height:1.25;color:var(--text-2)">${time}</div></div></div>`;
    b += `<div style="height:${h < 700 ? 8 : 13}px"></div>`; }
  return svg(w, h, t.svg) + `<div class="p-title" style="left:${m}px;top:${top}px;font-size:${z(36)}px">Today</div><div class="p-key" role="button" data-touch="Export" style="right:${m}px;top:${top - 4}px;padding:0 ${fs2 ? 18 : 20}px;height:${fs2 ? 58 : 48}px;font-size:${z(18)}px">${share}Export</div>` + views(['Sightings', 'Trips', 'Muted places'], 'Sightings', { x: m, y: vy, w, fs: z(18), gap: fs2 ? 26 : 28 }) + RS.scroll(vy + 16, h - (h < 700 ? 112 : 130) - 4, m, b) + t.html;
};
RS.page.setup = ({ w = 412, h = 915, fs2 = false, lab = false, groups, H = 60, O = 54, top = 54, first = 108 }) => {
  const { tabs, svg, big, sw, chev } = RS, z = n => fs2 ? big(n) : n, m = w < 400 ? 20 : 28, t = tabs('Setup', { w, h, fs2 }), end = h - (h < 700 ? 112 : 130), R = m; let y = first, b = '', s = ''; H = fs2 ? 88 : H; O = fs2 ? 66 : O;
  const H0 = H; for (const [n, sum, opt] of groups) { H = H0 + (fs2 && !opt && sum.length * 11 > w - m - R - 36 ? 33 : 0);
    b += `<div class="s-row" role="button" aria-expanded="${!!opt}" data-touch="${n}" style="top:${y}px;left:${m}px;right:${R}px;height:${H}px"><div style="flex:1;min-width:0"><div style="font-weight:600;font-size:${z(opt ? 24 : 20)}px;line-height:1.2">${n}</div>${opt ? '' : `<div style="font-size:${z(16)}px;line-height:1.2;white-space:normal;color:var(--text-2)">${sum}</div>`}</div>${chev(!!opt)}</div>`; y += H;
    if (opt) { for (const [o, on] of opt) { b += `<div class="s-row" role="switch" aria-checked="${!!on}" data-touch="${o}" style="top:${y}px;left:${m}px;right:${R}px;height:${O}px"><div style="flex:1;font-weight:500;font-size:${z(18)}px;line-height:1.2">${o}</div><div style="font-size:${z(16)}px;${on ? 'color:var(--text);font-weight:600' : 'color:var(--text-2)'}">${on ? 'On' : 'Off'}</div>${sw(on)}</div>`; y += O; } y += 6; }
    if (y < end - 8 && n !== 'About & Privacy') s += `<path d="M${m} ${y}H${w - R}" style="stroke:var(--edge)" stroke-width="1.2"/>`; if (y > end) break; }
  return svg(w, h, s) + `<div data-scroll style="position:absolute;left:0;top:0;width:${w}px;height:${end - 3}px;overflow:hidden">${b}</div>` + svg(w, h, t.svg) + `<div class="p-title" style="left:${m}px;top:${top}px;font-size:${z(36)}px">Setup</div>${lab ? `<div class="ch-lab" style="left:${m + (fs2 ? 128 : 102)}px;top:${top + 9}px">LAB</div>` : ''}` + t.html;
};
RS.page.first = ({ w = 412, h = 915, fs2 = false }) => {
  const { svg, big } = RS, z = n => fs2 ? big(n) : n, m = w < 400 ? 20 : 28, small = h < 700, cut = small ? (fs2 ? 150 : 200) : fs2 ? 238 : 332, keyH = fs2 ? 66 : 58, bot = h - (small ? 22 : 33) - keyH;
  /* the dial itself, whole: the second in which it wakes. The light has just started to go out to one side, toward a dart. All 72 lines, the seat with your speed: this is what the app looks like when it tells you something */
  const top = small ? 40 : 46, R = (cut - top - 14) / 2 - 1, dial = CH.awake([w / 2, top + R + 4], R);
  return svg(w, h, dial)
    + RS.scroll(cut + (h < 700 ? 6 : 12), bot - 8, m, `<div style="font-weight:600;font-size:${z(h < 700 ? 30 : 36)}px;line-height:1.12;letter-spacing:-.1px">Welcome to Harkway</div><div class="p-body" style="margin-top:${h < 700 ? 6 : 10}px;font-size:${z(17)}px;line-height:1.35">Harkway helps you stay aware of traffic enforcement while you drive. It listens for radio signals given off by patrol-car equipment and license-plate cameras, and can add police aircraft and crowd reports.</div>`
      + [['Drive first', 'Set it up while parked. Let it speak, and keep your eyes on the road.'], ['Obey the law', 'Follow every traffic law and speed limit. Rules about driving aids differ from place to place, so check yours. Never use this app to find, follow or get in the way of police officers.'], ['It will be wrong sometimes', 'It misses vehicles that give off no signal, and it can mistake a bus, tow truck or business for a patrol car. No alert does not mean no police.']].map(([a, b]) => `<div style="margin-top:12px"><div class="f-h" style="font-size:${z(19)}px;line-height:1.26">${a}</div><div class="f-p" style="font-size:${z(16)}px;line-height:1.34">${b}</div></div>`).join(''))
    + `<div class="p-key is-lit" role="button" data-bg="#d2c398" data-touch="I UNDERSTAND" style="left:${m}px;top:${bot}px;width:${w - 2 * m}px;height:${keyH}px;font-size:${z(20)}px">I UNDERSTAND</div>`;
};
