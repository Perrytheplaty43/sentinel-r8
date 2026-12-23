/* Every frame comes out of draw(answer, state). state: live muted all open lab parked land */
const CT = window.CT = {};
const px = o => Object.entries(o).map(([k, v]) => `${k}:${typeof v === 'number' ? v + 'px' : v}`).join(';');
const rad = r => r == null ? '18px' : (Array.isArray(r) ? r : [r, r, r, r]).map(v => v + 'px').join(' ');
/* key: a place to press. r = corner radii [top left, top right, bottom right, bottom left] */
const key = (x, y, w, h, r, cls, html, o = {}) => `<div class="k ${cls}" ${o.touch === false ? '' : `data-touch="${o.name || 'key'}" role="button"`} style="${px({ left: x, top: y, width: w, height: h })};border-radius:${rad(r)};${o.css || ''}">${html}</div>`;
const t = (s, size, cls = 'w7', css = '') => `<div class="${cls}" style="font-size:${size}px;${css}">${s}</div>`;
const ic = (k, size = 44, css = '') => `<i data-icon="${k}" data-size="${size}" style="${css}"></i>`;
const chev = (up, size = 44) => `<svg width="${size}" height="${size}" viewBox="0 0 44 44" fill="none" stroke="currentColor" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"><path d="${up ? 'M9 28 22 15 35 28' : 'M9 16 22 29 35 16'}"/></svg>`;
const bar = (h, w = 6, css = '') => `<div class="bar" style="width:${w}px;height:${h}px;${css}"></div>`;
const FIVE = SCENES.find(s => s.id === 'five-p').alerts;
const SHORT = { radar: 'Radar', router: 'Router', flock2: 'Camera', report: 'Report', air: 'Aircraft' };

/* the plain grey block: five equal places, name only. Everything else belongs to the layout studies. */
function block(x, y, w, h, s, o = {}) {
  const e = o.edge ?? 0, R = o.r ?? 0;
  if (s.parked) return '';
  if (!s.live) return `<div class="k c" style="${px({ left: x, top: y, width: w, height: h })};background:#1D2024;border-radius:${R}px">${t('No alert', 24, 'w6', 'color:#B9BEC6')}</div>`;
  const g = 3, rh = (h - 4 * g) / 5, small = rh < 72;
  return FIVE.map((a, i) => {
    const mu = s.muted && i === 0, lead = i === (s.muted ? 1 : 0);
    const right = mu ? `<div class="k c p3" data-touch="Undo" style="position:static;margin-left:auto;margin-right:8px;width:92px;height:${Math.min(64, Math.max(56, rh - 12))}px;border-radius:20px;flex:none">${t('Undo', 22)}</div>` : '';
    const nm = mu ? `<div class="col" style="gap:4px">${t(w < 330 && !o.wide ? SHORT[a.id] : a.name, small ? 21 : 23, 'w6')}${small ? '' : t('Muted, 4:52 left', 20, 'w5 sub')}</div>${small ? t('Muted 4:52', 20, 'w5 sub') : ''}` : t(a.name, small ? 21 : 23, 'w6', `color:${lead ? '#F6F3EC' : '#D3D7DD'}`);
    return `<div class="k ${mu ? 'hat' : ''}" data-row="${i}" style="${px({ left: x, top: y + i * (rh + g), width: w, height: rh })};${mu ? '' : `background:${lead ? '#363A41' : '#2A2D32'};`}gap:14px;padding-left:${lead ? 12 + e : 32 + e}px;border-radius:${R}px">${lead ? bar(Math.min(rh - 20, 56)) : ''}${nm}${right}</div>`;
  }).join('');
}
const speedTxt = (n, size, unit = 19, cls = '') => `<div class="col ${cls}" style="align-items:center;gap:0">${t(n, size, 'w7', 'letter-spacing:-.02em;font-variant-numeric:tabular-nums;line-height:.95')}${t('mph', unit, 'w6 sub')}</div>`;

/* small helper: a grid of word keys joined to one plate; outer corners 28, inner 8 */
function grid(x, y, w, hs, cols, items, R = 28, cls = 'p2', size = 24, g = 4, q = 8) {
  const rows = []; let n = 0;
  cols.forEach((c, ri) => { rows.push(items.slice(n, n + c.length)); n += c.length; });
  let yy = y, out = '';
  rows.forEach((row, ri) => {
    const sum = cols[ri].reduce((a, b) => a + b, 0), W = w - g * (row.length - 1); let xx = x;
    row.forEach((it, ci) => {
      const kw = W * cols[ri][ci] / sum, T = ri === 0, B = ri === rows.length - 1, L = ci === 0, Z = ci === row.length - 1;
      const [label, icon, c2] = Array.isArray(it) ? it : [it];
      out += key(xx, yy, kw, hs[ri], [T && L ? R : q, T && Z ? R : q, B && Z ? R : q, B && L ? R : q], (c2 || cls) + (icon ? '' : ' c'), icon ? `<div style="display:flex;align-items:center;gap:12px;padding-left:16px">${ic(icon, 32)}${t(label, size)}</div>` : t(label, size), { name: String(label).replace(/<[^>]+>/g, ' ') });
      xx += kw + g;
    });
    yy += hs[ri] + g;
  });
  return out;
}
const parkedHead = (x, y, w, c) => `<div class="a col" style="${px({ left: x, top: y, width: w })};gap:10px;${c ? 'align-items:center;text-align:center' : ''}">${t('Not listening', 38, 'w8', 'letter-spacing:-.01em')}${t('Bluetooth, Wi-Fi and GPS are on', 19, 'w5 sub')}</div>`;

const A = CT.A = {};
/* ============ 1 Deck: one wide surface that names the alert, and a handle ============ */
A[1] = s => {
  const lead = s.muted ? 1 : 0, name = FIVE[lead].name;
  const face = (big) => s.all
    ? `<div class="col" style="padding-left:24px">${t('Sound is off', 32, 'w8')}${t('Tap: sound on', 22, 'w6')}</div><div style="margin-left:auto;margin-right:20px">${ic('soundoff', 46)}</div>`
    : !s.live ? `<div class="col" style="padding-left:24px">${t('Mute', 36, 'w8')}${t('No alert', 22, 'w6')}</div>`
    : `<div style="padding-left:14px;display:flex;gap:15px;align-items:center">${bar(68)}<div class="col">${t('Mute', 38, 'w8')}${t(s.lab ? SHORT[FIVE[lead].id] : name, 22, 'w6 sub')}</div></div>${big ? `<div style="margin-left:auto;margin-right:20px">${ic('muteone', 46)}</div>` : ''}`;
  const cls = s.all ? 'lamp' : s.live ? 'p3' : 'off';
  if (s.parked) return parkedHead(28, 128, 360) +
    grid(16, 330, 380, [100, 100, 100], [[1], [1], [1]], [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']], 34, 'p1', 28) +
    key(16, 767, 380, 120, 40, 'lamp', `<div style="display:flex;align-items:center;gap:20px;padding-left:30px">${ic('start', 46)}${t('Start listening', 32, 'w8')}</div>`, { name: 'Start' });
  if (s.land) {
    return block(228, 30, 687, 382, s, { wide: 1 }) +
      key(16, 34, 200, 250, [40, 40, 10, 10], cls, s.live && !s.all ? `<div class="col" style="padding:22px 0 20px 22px;height:100%;gap:8px">${ic('muteone', 58)}<div style="flex:1"></div><div style="display:flex;gap:14px;align-items:center;margin-left:-8px">${bar(74)}<div class="col">${t('Mute', 42, 'w8')}${t('Radar<br>controller', 22, 'w6 sub')}</div></div></div>` : face(), { name: 'Mute this' }) +
      key(16, 288, 200, 92, [10, 10, 40, 40], 'p2 c', chev(1, 48), { name: 'More' });
  }
  const top = 783, moreX = 316;
  const saveW = 84, lw = s.lab ? 296 - saveW - 4 : 296;
  let o = '', bottom = top - 14;
  if (s.open) {
    const h = 3 * 84 + 8, y = top - 4 - h; bottom = y - 14;
    o += grid(16, y, 380, [84, 84, 84], [[1, 1], [1, 1], [1, 1]], [['Mute all', 'soundoff'], ['Stop', 'stop'], ['Map', 'map'], ['Reports on', 'report'], ['Logs', 'logs'], ['Setup', 'setup']], 34, 'p2', 22).replace(/border-radius:8px 8px 34px 8px/, 'border-radius:8px').replace(/border-radius:8px 8px 8px 34px/, 'border-radius:8px');
  }
  o += block(0, 42, 412, bottom - 42, s);
  o += key(16, top, lw, 104, [s.open ? 10 : 40, 10, 10, 40], cls, face(!s.lab), { name: 'Mute this' });
  if (s.lab) o += key(16 + lw + 4, top, saveW, 104, 10, 'p2 c', `<div class="col" style="align-items:center">${t('Save', 24)}${t('45 s', 20, 'w6 sub')}</div>`, { name: 'Save signals' });
  o += key(moreX, top, 80, 104, [10, s.open ? 10 : 40, 40, 10], 'p2 c', chev(!s.open, 46), { name: 'More' });
  return o;
};
/* ============ 2 Island: a compact floating toolbar and one round key, pictures only ============ */
A[2] = s => {
  const seat = (x, y, w, h, icon, on, n) => key(x, y, w, h, 26, on ? 'lamp c' : 'c', ic(icon, 42), { name: n });
  const muteK = (x, y, d) => s.live && !s.all ? key(x, y, d, d, d / 2, 'amb c', ic('muteone', 60), { name: 'Mute this' }) : key(x, y, d, d, d / 2, 'line c dim', ic('muteone', 60), { name: 'Mute this' });
  if (s.parked) return parkedHead(28, 128, 360) +
    key(96, 420, 220, 220, 74, 'lamp c', `<div class="col" style="align-items:center;gap:12px">${ic('start', 66)}${t('Start', 38, 'w8')}</div>`, { name: 'Start' }) +
    `<div class="a p2" style="${px({ left: 16, top: 807, width: 380, height: 80 })};border-radius:40px"></div>` +
    key(24, 815, 128, 64, 32, 'lamp c', `<div style="display:flex;gap:8px;align-items:center">${ic('drive', 30)}${t('Drive', 22, 'w8')}</div>`, { name: 'Drive' }) +
    ['Map', 'Logs', 'Setup'].map((n, i) => key(154 + i * 78, 815, 76, 64, 32, 'c', t(n, 21, 'w6'), { name: n })).join('');
  const seats = s.lab ? [['soundoff', 'Mute all'], ['save', 'Save signals'], ['menu', 'Menu']] : [['soundoff', 'Mute all'], ['stop', 'Stop'], ['menu', 'Menu']];
  if (s.land) return block(140, 30, 775, 382, s, { wide: 1 }) +
    `<div class="a p2" style="${px({ left: 16, top: 34, width: 88, height: 236 })};border-radius:34px"></div>` +
    seats.map((q, i) => seat(24, 42 + i * 74, 72, 72, q[0] === 'soundoff' ? (s.all ? 'soundoff' : 'sound') : q[0], s.all && i === 0, q[1])).join('') + muteK(16, 280, 104);
  let o = '', bottom = 769;
  if (s.open) {
    const pill = (x, y, w, n, i) => key(x, y, w, 68, 34, 'p2 c', `<div style="display:flex;gap:10px;align-items:center">${ic(i, 32)}${t(n, 23)}</div>`, { name: n });
    o += pill(16, 621, 112, 'Map', 'map') + pill(134, 621, 122, 'Logs', 'logs') + pill(262, 621, 134, 'Setup', 'setup') + pill(16, 695, 198, 'Reports on', 'report');
    bottom = 607;
  }
  o += block(0, 42, 412, bottom - 42, s);
  o += `<div class="a p2" style="${px({ left: 16, top: 797, width: 246, height: 88 })};border-radius:34px"></div>`;
  o += seats.map((q, i) => seat(24 + i * 79, 805, 72, 72, q[0] === 'soundoff' ? (s.all ? 'soundoff' : 'sound') : q[0], (s.all && i === 0) || (s.open && i === 2), q[1])).join('');
  return o + muteK(284, 777, 112);
};
/* ============ 3 In the row: every alert carries its own speaker ============ */
A[3] = s => {
  const rowsAt = (x, y, w, h, land) => {
    const g = 4, rh = (h - 4 * g) / 5, sw = land ? 84 : 84;
    return FIVE.map((a, i) => {
      const mm = s.muted && i === 0, mu = mm || s.all, lead = i === (s.muted ? 1 : 0), R = 14, T = i === 0, B = i === 4;
      const yy = y + i * (rh + g);
      const seat = `<div class="k c" style="position:static;flex:none;width:${sw}px;height:100%;${s.all ? `background:#0B0C0E;box-shadow:inset 0 0 0 2.5px ${lead ? '#FFB02E' : '#7D848D'};color:${lead ? '#FFB02E' : '#D3D7DD'}` : mu ? 'color:#A3A9B1' : lead ? 'background:var(--amber);color:var(--ink)' : 'background:#4A4F58;color:#FFF1DC'};border-radius:${rad([T ? 30 : 10, 10, 10, B ? 30 : 10])}"><div class="col" style="align-items:center;gap:8px">${ic(mu ? 'soundoff' : 'sound', 46)}${s.muted && i === 0 && !land ? t('4:52', 22, 'w7', 'color:#F6F3EC') : ''}</div></div>`;
      return key(x, yy, w, rh, [T ? 30 : 10, T ? 30 : 10, B ? 30 : 10, B ? 30 : 10], mm ? 'line' : '', `${seat}<div class="col" style="padding-left:18px">${t(a.name, land ? 22 : 24, 'w6', `color:${mm ? '#D3D7DD' : '#F6F3EC'}`)}${s.muted && i === 0 ? t(land ? 'Muted, 4:52 left' : 'Muted, tap for sound', 20, 'w5 sub') : ''}</div>`, { name: 'Mute ' + a.name, css: mm ? '' : `background:${lead ? '#363A41' : '#2A2D32'}` });
    }).join('');
  };
  const allRow = (x, y, w, h) => key(x, y, w, h, 24, s.all ? 'lamp' : 'p2', `<div class="k c" style="position:static;width:84px;height:100%;flex:none">${ic(s.all ? 'soundoff' : 'sound', 40)}</div>${t(s.all ? 'All sound off' : 'All sound on', s.lab ? 20 : 24, 'w7', s.lab ? 'margin-left:-8px' : '')}`, { name: 'Mute all' });
  if (s.parked) return parkedHead(28, 150, 360) + [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup']].map(([n, i], k) =>
    key(16, 340 + k * 118, 380, 114, [k ? 10 : 30, k ? 10 : 30, 10, 10], 'p1', `<div class="k c p2" style="position:static;width:84px;height:100%;border-radius:${rad([k ? 10 : 30, 10, 10, 10])}">${ic(i, 42)}</div>${t(n, 28, 'w7', 'padding-left:20px')}`, { name: n })).join('') +
    key(16, 694, 380, 193, [10, 10, 44, 44], 'lamp', `<div class="k c" style="position:static;width:84px;height:100%"></div><div class="a" style="left:26px;top:28px">${ic('start', 62)}</div><div class="a col" style="left:30px;bottom:28px">${t('Start listening', 38, 'w8')}</div>`, { name: 'Start' });
  if (s.land) return rowsAt(16, 32, 690, 352, 1) +
    key(722, 32, 177, 232, 30, 'p2', `<div class="col" style="padding:24px;height:100%;gap:0">${ic('sound', 54)}<div style="flex:1"></div>${t('All sound<br>on', 28)}</div>`, { name: 'Mute all' }) + key(722, 268, 177, 116, 30, 'p2 c', t('Menu', 26), { name: 'Menu' });
  let y1 = 803, o = '';
  if (s.open) { o += grid(16, 803 - 4 - 144, 380, [70, 70], [[1, 1, 1], [1.3, 1]], ['Map', 'Logs', 'Setup', 'Reports on', 'Stop'], 24, 'p2', 23); y1 = 655 - 6; }
  o += s.live ? rowsAt(16, 48, 380, y1 - 12 - 48) : block(16, 48, 380, y1 - 12 - 48, s, { r: 30 });
  if (s.lab) return o + allRow(16, 807, 214, 80) + key(234, 807, 78, 80, 14, 'p2 c', t('Save', 23), { name: 'Save signals' }) + key(316, 807, 80, 80, 24, 'p2 c', t('Menu', 23), { name: 'Menu' });
  return o + allRow(16, 807, 268, 80) + key(288, 807, 108, 80, 24, s.open ? 'lamp c' : 'p2 c', t(s.open ? 'Close' : 'Menu', 24), { name: 'Menu' });
};
/* ============ 4 Rail: one column on the driver's side, words only, the speed on top ============ */
A[4] = s => {
  const nm = SHORT[FIVE[s.muted ? 1 : 0].id];
  const mute = (x, y, w, h, r) => s.live && !s.all
    ? key(x, y, w, h, r, 'p3', `<div class="col" style="width:100%;height:100%;padding:16px 0 18px;align-items:center;gap:6px">${bar(6, 44)}<div style="flex:1"></div>${t('Mute', s.land ? 38 : 30, 'w8')}${t(nm, s.land ? 24 : 21, 'w6 sub')}<div style="flex:1"></div></div>`, { name: 'Mute this' })
    : key(x, y, w, h, r, 'off c', `<div class="col" style="align-items:center">${t('Mute', s.land ? 38 : 30, 'w8')}${t(s.all ? 'no sound' : 'no alert', 19, 'w6')}</div>`, { name: 'Mute this' });
  const all = (x, y, w, h, r) => s.all ? key(x, y, w, h, 34, 'lamp c', t(s.land ? 'All off' : 'All<br>off', 27, 'w8'), { name: 'Mute all' }) : key(x, y, w, h, r, 'p2 c', t(s.land ? 'Mute all' : 'Mute<br>all', 24), { name: 'Mute all' });
  if (s.parked) return `${parkedHead(28, 150, 370)}` +
    ['Drive', 'Map', 'Logs', 'Setup'].map((n, i) => key(12, 399 + i * 123, 96, 119, i === 0 ? [34, 34, 34, 34] : [8, 8, i === 3 ? 34 : 8, i === 3 ? 34 : 8], i === 0 ? 'p3 c' : 'p1 c', t(n, 25, i ? 'w6' : 'w8'), { name: n })).join('') +
    key(120, 645, 276, 242, 72, 'lamp c', `<div class="col" style="align-items:center;gap:18px">${ic('start', 80)}${t('Start', 44, 'w8')}</div>`, { name: 'Start' });
  if (s.land) return block(172, 30, 743, 382, s, { wide: 1 }) +
    `<div class="a k c" style="${px({ left: 16, top: 26, width: 144, height: 76 })}"><div style="display:flex;align-items:baseline;gap:6px">${t('47', 54, 'w7')}${t('mph', 20, 'w6 sub')}</div></div>` +
    mute(16, 102, 144, 148, [34, 34, 8, 8]) + all(16, 254, 144, 64, 8) + key(16, 322, 144, 62, [8, 8, 30, 30], 'p2 c', t('Menu', 24), { name: 'Menu' });
  const X = 12, W = 96; let o = '', h = 915 - 42;
  if (s.open) { h = 715 - 42; o += grid(X + W + 4, 887 - 164, 412 - X - W - 4 - 16, [80, 80], [[1, 1, 1.15], [1.5, 1]], ['Map', 'Logs', 'Setup', 'Reports on', 'Stop'], 28, 'p2', 22).replace('border-radius:28px 8px 8px 8px', 'border-radius:8px').replace('border-radius:8px 8px 8px 28px', 'border-radius:8px'); }
  o += block(120, 42, 292, h, s);
  o += `<div class="a k c" style="${px({ left: X, top: 52, width: W, height: 96 })}">${speedTxt(s.live ? 47 : 63, 60, 20)}</div>`;
  if (s.lab) o += mute(X, 383, W, 182, [34, 34, 8, 8]) + key(X, 569, W, 104, 8, 'p2 c', `<div class="col" style="align-items:center">${t('Save', 24)}${t('45 s', 20, 'w6 sub')}</div>`, { name: 'Save signals' }) + all(X, 677, W, 104, 8) + key(X, 785, W, 102, [8, 8, 34, 34], 'p2 c', t('Menu', 24), { name: 'Menu' });
  else o += mute(X, 383, W, 250, [34, 34, 8, 8]) + all(X, 637, W, 123, 8) + key(X, 764, W, 123, [8, 8, 34, 34], s.open ? 'lamp c' : 'p2 c', t(s.open ? 'Close' : 'Menu', 24), { name: 'Menu' });
  return o;
};
/* ============ 5 Hub: four large petals around the speed ============ */
const petal = (cx, cy, R, x0, y0, x1, y1, corner, ro, ri, attrs, g) => { // the corner nearest the hub is bitten out by the circle
  // drawn for the top left petal, then mirrored
  const sx = corner[1] === 'l' ? 1 : -1, sy = corner[0] === 't' ? 1 : -1, w = x1 - x0, h = y1 - y0, X = v => sx > 0 ? x0 + v : x1 - v, Y = v => sy > 0 ? y0 + v : y1 - v;
  const d = Math.sqrt(R * R - (g / 2) ** 2), xb = (sx > 0 ? cx - x0 : x1 - cx) - d, yb = (sy > 0 ? cy - y0 : y1 - cy) - d, sw = sx * sy > 0;
  const c = 9; // soft corners at the bite
  return `<path ${attrs} d="M${X(ro)} ${Y(0)}H${X(w - ri)}Q${X(w)} ${Y(0)} ${X(w)} ${Y(ri)}V${Y(yb - c)}Q${X(w)} ${Y(yb)} ${X(w - c * .8)} ${Y(yb + c * .12)}A${R} ${R} 0 0 ${sw ? 0 : 1} ${X(xb + c * .12)} ${Y(h - c * .8)}Q${X(xb)} ${Y(h)} ${X(xb - c)} ${Y(h)}H${X(ri)}Q${X(0)} ${Y(h)} ${X(0)} ${Y(h - ri)}V${Y(ro)}Q${X(0)} ${Y(0)} ${X(ro)} ${Y(0)}Z"/>`;
};
A[5] = s => {
  const L = s.land, x = 16, w = L ? 300 : 380, y = L ? 32 : 675, h1 = L ? 184 : 112, h2 = L ? 164 : 96, g = 4, r = L ? 74 : 72, R = r + 6;
  const cx = x + w / 2, cy = y + h1 + g / 2, H = L ? 412 : 915, W = L ? 915 : 412;
  const nm = SHORT[FIVE[s.muted ? 1 : 0].id];
  const live = s.live && !s.all, F = { tl: s.parked ? '#22252A' : live ? '#4A4F58' : 'none', tr: s.all ? '#FFF1DC' : '#22252A', bl: s.open ? '#FFF1DC' : '#22252A', br: '#22252A' };
  const P = { tl: [x, y, cx - g / 2, y + h1], tr: [cx + g / 2, y, x + w, y + h1], bl: [x, y + h1 + g, cx - g / 2, y + h1 + g + h2], br: [cx + g / 2, y + h1 + g, x + w, y + h1 + g + h2] };
  const svg = `<svg class="a" style="left:0;top:0" width="${W}" height="${H}">${Object.entries(P).map(([k, p]) => petal(cx, cy, R, ...p, k, 42, 10, F[k] === 'none' ? 'fill="#0B0C0E" stroke="#7D848D" stroke-width="2.5"' : `fill="${F[k]}"`, g)).join('')}<circle cx="${cx}" cy="${cy}" r="${r - (s.parked ? 0 : 2)}" fill="${s.parked ? '#FFF1DC' : '#0B0C0E'}" ${s.parked ? '' : 'stroke="#FFF1DC" stroke-width="4"'}/></svg>`;
  const lab = (k, html, n) => { const p = P[k], l = k[1] === 'l', tp = k[0] === 't'; return `<div class="a" data-touch="${n}" role="button" style="${px({ left: p[0], top: p[1], width: p[2] - p[0], height: p[3] - p[1] })}"><div class="a col" style="${l ? 'left:20px' : 'right:20px;text-align:right;align-items:flex-end'};${tp ? 'top:18px' : 'bottom:20px'};gap:5px">${html}</div></div>`; };
  const dark = (h, c) => `<div style="color:${c}">${h}</div>`;
  const labels = s.parked
    ? lab('tl', t('Map', 28), 'Map') + lab('tr', t('Logs', 28), 'Logs') + lab('bl', t('Setup', 28), 'Setup') + lab('br', t('Test', 28), 'Test')
    : lab('tl', live ? `<div style="display:flex;gap:12px;align-items:center;margin-left:-4px">${bar(56)}<div class="col" style="gap:3px">${t('Mute', 32, 'w8')}${t(nm, 23, 'w6', 'color:#F6F3EC')}</div></div>` : dark(t('Mute', 32, 'w8') + t(s.all ? 'no sound' : 'no alert', 20, 'w6', 'margin-top:5px'), '#A3A9B1'), 'Mute this') +
      lab('tr', s.all ? dark(t('Sound', 32, 'w8') + t('is off', 23, 'w7', 'margin-top:4px'), '#17130B') : `${t('Mute', 32, 'w7')}${t('all', 23, 'w6')}`, 'Mute all') +
      lab('bl', s.open ? dark(t('Close', 27), '#17130B') : t('Menu', 27), 'Menu') + (s.lab ? lab('br', `${t('Save', 27)}`, 'Save signals') : lab('br', t('Stop', 27), 'Stop'));
  const mid = `<div class="k c" style="${px({ left: cx - 60, top: cy - 54, width: 120, height: 108 })};background:${s.parked ? '#FFF1DC' : '#0B0C0E'};border-radius:54px;color:${s.parked ? '#17130B' : 'inherit'}" ${s.parked ? 'data-touch="Start"' : ''}>${s.parked ? t('Start', 38, 'w8') : speedTxt(s.live ? 47 : 63, 62, 20)}</div>`;
  let o = '';
  if (s.parked) o = parkedHead(16, 380, 380, 1);
  else if (L) o = block(330, 30, 585, 382, s, { wide: 1 });
  else { let b = y - 14; if (s.open) { o += grid(16, y - 8 - 148, 380, [72, 72], [[1, 1, 1], [1, 1]], ['Map', 'Logs', 'Setup', 'Reports on', 'What is it?'], 34, 'p2', 23); b = y - 8 - 148 - 12; } o += block(0, 42, 412, b - 42, s); }
  return o + svg + labels + mid;
};
/* ============ 6 Words: no picture at all; the sound is a switch with two words ============ */
A[6] = s => {
  const name = FIVE[s.muted ? 1 : 0].name, live = s.live && !s.all;
  const cap = (x, y, w, h, words, on, loud, ws) => { const sum = ws.reduce((a, b) => a + b, 0); let xx = x + 6; return `<div class="a p1" style="${px({ left: x, top: y, width: w, height: h })};border-radius:${h / 2}px"></div>` + words.map((n, i) => { const kw = (w - 12) * ws[i] / sum, r = key(xx, y + 6, kw, h - 12, (h - 12) / 2, i === on ? (loud ? 'lamp c' : 'p3 c') : 'c', t(n, 21.5, i === on ? 'w8' : 'w6', i === on ? '' : 'color:#D3D7DD'), { name: n }); xx += kw; return r; }).join(''); };
  const mk = (x, y, w, h) => live ? key(x, y, w, h, h / 2, 'p3 c', `<div style="display:flex;align-items:center;gap:14px">${bar(38)}<div style="font-size:27px;white-space:nowrap"><span class="w8">Mute</span> <span class="w6">${name}</span></div></div>`, { name: 'Mute this' }) : key(x, y, w, h, h / 2, 'line c', t(s.all ? 'No sound to mute' : 'No alert to mute', 24, 'w6 dim'), { name: 'Mute this' });
  if (s.parked) return parkedHead(16, 150, 380, 1) + key(16, 655, 380, 144, 72, 'lamp c', t('Start listening', 40, 'w8', 'letter-spacing:-.01em'), { name: 'Start' }) + cap(16, 811, 380, 76, ['Drive', 'Map', 'Logs', 'Setup'], 0, 0, [1.1, 1, 1, 1.1]);
  if (s.land) return block(0, 30, 915, 274, s, { wide: 1, edge: 16 }) + mk(16, 314, 400, 72) + cap(424, 314, 475, 72, ['Sound on', 'Sound off', 'Menu'], 0, 0, [1.25, 1.25, 1]);
  let b = 705, o = '';
  if (s.open) { o += grid(16, 715 - 8 - 148, 380, [72, 72], [[1, 1, 1], [1.4, 1]], ['Map', 'Logs', 'Setup', 'Reports on', 'Stop'], 36, 'p1', 24); b = 545; }
  o += block(0, 42, 412, b - 42, s);
  const lw = s.lab ? 288 : 380;
  if (s.lab) o += (live ? key(16, 715, 284, 84, 42, 'p3 c', `<div style="display:flex;align-items:center;gap:12px">${bar(38)}<div style="font-size:27px"><span class="w8">Mute</span> <span class="w6">radar</span></div></div>`, { name: 'Mute this' }) : '') + key(308, 715, 88, 84, 42, 'p1 c', t('Save', 24), { name: 'Save signals' });
  else o += mk(16, 715, 380, 84);
  return o + cap(16, 811, 380, 76, ['Sound on', 'Sound off', s.open ? 'Close' : 'Menu'], s.all ? 1 : 0, s.all, [1.25, 1.25, .9]);
};
/* ============ 7 Touch anywhere: no key at rest; the whole screen opens four large ones ============ */
A[7] = s => {
  const name = FIVE[s.muted ? 1 : 0].name, live = s.live && !s.all;
  const big = (x, y, w, h, r) => live ? key(x, y, w, h, r, 'p3', `<div style="padding-left:20px;display:flex;gap:16px;align-items:center">${bar(74)}<div class="col">${t('Mute', 42, 'w8')}${t(name, 24, 'w6 sub')}</div></div><div style="margin-left:auto;margin-right:26px">${ic('muteone', 58)}</div>`, { name: 'Mute this' }) : key(x, y, w, h, r, 'line c', t(s.all ? 'No sound to mute' : 'No alert', 26, 'w6 dim'), { name: 'Mute this' });
  if (s.parked) return parkedHead(28, 150, 360) + key(16, 491, 380, 188, [44, 44, 10, 10], 'lamp', `<div style="display:flex;align-items:center;gap:22px;padding-left:34px">${ic('start', 70)}${t('Start<br>listening', 40, 'w8')}</div>`, { name: 'Start' }) + grid(16, 683, 380, [100, 100], [[1, 1], [1, 1]], [['Map', 'map'], ['Logs', 'logs'], ['Setup', 'setup'], ['Test', 'sound']], 44, 'p2', 27).replace('border-radius:44px 8px 8px 8px', 'border-radius:8px').replace('border-radius:8px 44px 8px 8px', 'border-radius:8px');
  if (s.land) return `<div class="a p1" style="${px({ left: 0, top: 26, width: 400, height: 386 })};border-radius:0 40px 0 0"></div>` + block(412, 30, 503, 382, s, { wide: 1 }) + big(16, 38, 372, 128, [32, 32, 10, 10]) + grid(16, 170, 372, [106, 106], [[1, 1], [1, 1]], [['Mute all', 'soundoff'], ['Map', 'map'], ['Menu', 'menu'], ['Stop', 'stop']], 32, 'p2', 24).replace('border-radius:32px 8px 8px 8px', 'border-radius:8px').replace('border-radius:8px 32px 8px 8px', 'border-radius:8px');
  if (s.open) return block(0, 42, 412, 490, s) + `<div class="a p1" style="${px({ left: 0, top: 544, width: 412, height: 371 })};border-radius:40px 40px 0 0"></div>` + big(12, 556, 388, 128, [30, 30, 10, 10]) +
    grid(12, 688, 388, [98, 98], [[1, 1], [1, 1]], [['Mute all', 'soundoff'], ['Map', 'map'], [s.lab ? 'Save 45 s' : 'Menu', s.lab ? 'save' : 'menu'], ['Stop', 'stop']], 30, 'p2', 25).replace('border-radius:30px 8px 8px 8px', 'border-radius:8px').replace('border-radius:8px 30px 8px 8px', 'border-radius:8px');
  const strip = s.all ? `<div class="k lamp" style="${px({ left: 16, top: 823, width: 380, height: 64 })};border-radius:32px;padding-left:22px;gap:14px">${ic('soundoff', 36)}${t('All sound is off', 25, 'w8')}</div>` : `<div class="k" style="${px({ left: 16, top: 839, width: 380, height: 48 })};padding-left:12px;gap:12px">${ic('sound', 32)}${t('Sound on', 22, 'w6')}<div style="margin-left:auto;padding-right:12px">${t('Touch for keys', 22, 'w6 sub')}</div></div>`;
  return block(0, 42, 412, (s.all ? 809 : 829) - 42, s) + strip + `<div class="a" data-touch="Whole screen" style="inset:0"></div>`;
};

/* ============ 8 The mix: the hub of 5, every row is a key as in 3, words for the state as in 6 ============ */
const KIND = { radar: 'patrol', router: 'router', flock2: 'camera', report: 'report', air: 'aircraft' };
const rowKeys = (x, y, w, h, s, n = 5) => { // the row is the key; the kind sign says whether it sounds: solid, or hollow and struck
  const g = 4, rh = (h - (n - 1) * g) / n, small = rh < 76;
  return FIVE.slice(0, n).map((a, i) => {
    const mu = s.muted && i === 0, lead = i === (s.muted ? 1 : 0), T = i === 0, B = i === n - 1, R = 28;
    const sign = `<div style="position:relative;width:52px;height:52px;flex:none;color:${mu ? '#D3D7DD' : lead ? '#FFB02E' : '#E6E3DC'}">${ic(KIND[a.id], small ? 44 : 52).replace('data-size', `data-mode="${mu ? 'outline' : 'solid'}" data-size`)}${mu ? '<svg class="a" style="left:-4px;top:-4px" width="60" height="60" viewBox="0 0 60 60"><path d="M6 54 54 6" stroke="#1C1F23" stroke-width="12"/><path d="M7 53 53 7" stroke="#F6F3EC" stroke-width="5" stroke-linecap="round"/></svg>' : ''}</div>`;
    const undo = mu ? `<div style="margin-left:auto;padding-right:20px">${t('Undo', 23, 'w8')}</div>` : '';
    return key(x, y + i * (rh + g), w, rh, [T ? R : 8, T ? R : 8, B ? R : 8, B ? R : 8], mu ? 'hat' : '', `<div style="padding-left:${lead ? 9 : 24}px;display:flex;align-items:center;gap:${lead ? 9 : 0}px">${lead ? bar(Math.min(rh - 20, 60)) : ''}${sign}</div><div class="col" style="padding-left:16px;gap:4px">${t(a.name, small ? 21 : 23, 'w6')}${mu ? t('Muted, 4:52 left', 20, 'w6 sub') : ''}</div>${undo}`, { name: (mu ? 'Undo ' : 'Mute ') + a.name, css: mu ? '' : `background:${lead ? '#363A41' : '#24272C'}` });
  }).join('');
};
const DIRS = { radar: [[-55, 55]], router: [[60, 120], [-120, -60]], flock2: [[139, 157]], report: [[3, 13]], air: [[-50, -40]] };
const ring = (cx, cy, r, s) => { // 36 lamps around the speed: where something is. In calm all are on, evenly and low: it hears.
  let o = ''; const lead = s.muted ? 'router' : 'radar';
  for (let i = 0; i < 36; i++) {
    const m = i * 10 > 180 ? i * 10 - 360 : i * 10, on = k => DIRS[k].some(([a, b]) => m >= a - 4 && m <= b + 4);
    let c = '#7F868F';
    if (s.live) c = on(lead) ? '#FFB02E' : Object.keys(DIRS).some(k => (!s.muted || k !== 'radar') && on(k)) ? '#FFF1DC' : '#363A41';
    const p = (a, q) => { const t = a * Math.PI / 180; return `${(cx + q * Math.sin(t)).toFixed(1)} ${(cy - q * Math.cos(t)).toFixed(1)}`; };
    o += `<path d="M${p(i * 10 - 3.4, r)}A${r} ${r} 0 0 1 ${p(i * 10 + 3.4, r)}" fill="none" stroke="${c}" stroke-width="${c === '#363A41' ? 5 : 9}"/>`;
  }
  return o;
};
A[8] = s => {
  const L = s.land, W = s.W || (L ? 915 : 412), H = s.H || (L ? 412 : 915), sm = W < 400 || H < 400, x = 16, w = L ? (sm ? 264 : 300) : W - 32;
  const h1 = L ? (sm ? 152 : 184) : sm ? 100 : 112, h2 = L ? (sm ? 148 : 164) : sm ? 88 : 96, g = 4, y = L ? 32 : H - 28 - h1 - h2 - g, r = sm ? 62 : 74, R = r + 6, cx = x + w / 2, cy = y + h1 + g / 2;
  const nm = SHORT[FIVE[s.muted ? 1 : 0].id], live = s.live && !s.all, page = s.page;
  const P = { tl: [x, y, cx - g / 2, y + h1], tr: [cx + g / 2, y, x + w, y + h1], bl: [x, y + h1 + g, cx - g / 2, y + h1 + g + h2], br: [cx + g / 2, y + h1 + g, x + w, y + h1 + g + h2] };
  const F = { tl: s.parked ? '#22252A' : live ? '#4A4F58' : 'none', tr: s.all ? '#FFF1DC' : '#22252A', bl: s.open ? '#FFF1DC' : '#22252A', br: s.stop ? '#FFF1DC' : '#22252A' };
  if (s.parked && page === 'map') F.tl = '#FFF1DC';
  const svg = `<svg class="a" style="left:0;top:0" width="${W}" height="${H}">${Object.entries(P).map(([k, p]) => petal(cx, cy, R, ...p, k, 42, 10, F[k] === 'none' ? 'fill="#0B0C0E" stroke="#7D848D" stroke-width="2.5"' : `fill="${F[k]}"`, g)).join('')}<circle cx="${cx}" cy="${cy}" r="${r}" fill="${s.parked && !page ? '#FFF1DC' : '#0B0C0E'}"/>${s.parked ? (page ? `<circle cx="${cx}" cy="${cy}" r="${r - 2}" fill="#363A41"/>` : '') : ring(cx, cy, r - 7, s)}</svg>`;
  const lab = (k, html, n) => { const p = P[k], l = k[1] === 'l', tp = k[0] === 't'; return `<div class="a" data-touch="${n}" role="button" style="${px({ left: p[0], top: p[1], width: p[2] - p[0], height: p[3] - p[1] })}"><div class="a col" style="${l ? 'left:20px' : 'right:20px;text-align:right;align-items:flex-end'};${tp ? 'top:18px' : 'bottom:20px'};gap:4px">${html}</div></div>`; };
  const ink = (h, c = '#17130B') => `<div style="color:${c}">${h}</div>`;
  const labels = s.parked
    ? lab('tl', page === 'map' ? ink(t('Map', 28, 'w8')) : t('Map', 28), 'Map') + lab('tr', t('Logs', 28), 'Logs') + lab('bl', t('Setup', 28), 'Setup') + lab('br', t('Test', 28), 'Test')
    : lab('tl', live ? `<div style="display:flex;gap:12px;align-items:center;margin-left:-4px">${bar(56)}<div class="col" style="gap:3px">${t('Mute', 32, 'w8')}${t(nm, sm ? 21 : 23, 'w6', 'color:#F6F3EC')}</div></div>` : ink(t('Mute', 32, 'w8') + t(s.all ? 'no sound' : 'no alert', 20, 'w6', 'margin-top:4px'), '#A3A9B1'), 'Mute this') +
      lab('tr', s.all ? ink(t('Sound', 32, 'w8') + t('is off', 23, 'w7', 'margin-top:4px')) : `${t('Mute', 32, 'w8')}${t('all', 23, 'w6')}`, 'Mute all') +
      lab('bl', s.open ? ink(t('Close', 27)) : t(page ? 'Drive' : 'Menu', 27), page ? 'Drive' : 'Menu') +
      lab('br', s.stop ? ink(t('Stop?', 27, 'w8') + t('tap again', 21, 'w7')) : t(s.lab ? 'Save' : 'Stop', 27), s.lab ? 'Save signals' : 'Stop');
  const big = s.parked && !page;
  const mid = `<div class="k c" style="${px({ left: cx - (sm ? 46 : 54), top: cy - 46, width: sm ? 92 : 108, height: 92 })};background:${big ? '#FFF1DC' : s.parked ? '#363A41' : '#0B0C0E'};border-radius:50px;color:${big ? '#17130B' : 'inherit'}" ${s.parked ? `data-touch="${page ? 'Drive' : 'Start'}"` : ''}>${s.parked ? t(page ? 'Drive' : 'Start', page ? 32 : 37, 'w8') : speedTxt(s.live ? 47 : 63, sm ? 46 : 56, sm ? 19 : 20)}</div>`;
  let o = '', b = y - 14;
  if (s.parked && !page) o = `<div class="a col" style="${px({ left: 16, top: 300, width: w })};align-items:center;text-align:center;gap:12px">${t('Not listening', 42, 'w8', 'letter-spacing:-.015em')}${t('Bluetooth, Wi-Fi and GPS are on', 20, 'w5 sub')}</div>`;
  else if (page) { // map: the same hub, the leader stays in sight
    const top = s.parked ? b : b - 100; o = `<div class="k c" style="${px({ left: 0, top: 0, width: W, height: top })};background:#1D2024">${t('Map', 24, 'w6', 'color:#B9BEC6')}</div>` + (s.parked ? '' : rowKeys(16, b - 88, w, 88, s, 1));
  } else if (L) o = s.live ? rowKeys(x + w + 12, 32, W - x - w - 28, H - 28 - 32, s, sm ? 3 : 5) : block(x + w + 12, 32, W - x - w - 28, H - 60, s, { r: 28 });
  else {
    if (s.open) { const z = y - 10 - 140; o += grid(16, z, w, [68, 68], [[1, 1, 1, 1.05], [1, 1]], [['Drive', 0, 'p3'], 'Map', 'Logs', 'Setup', 'Reports on', 'What is it?'], 30, 'p2', 22); b = z - 12; }
    o += s.live ? rowKeys(16, 44, w, b - 44, s, sm ? 3 : 5) : block(16, 44, w, b - 44, s, { r: 28 });
  }
  return o + svg + labels + mid;
};
