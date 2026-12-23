/* A minute of invented driving for live.html: SIM(t) gives a scene like those in scenes.js for second t (loops after 54 s).
 * Numbers change once a second, radio estimates jump the way real ones do. */
window.SIM = (() => {
  const noise = (k, s) => { const x = Math.sin(k * 127.1 + s * 311.7) * 43758.5453; return x - Math.floor(x); }; // 0..1, always the same for the same input
  const wob = (k, s) => { let v = 0; for (let i = 0; i < 4; i++) v += (noise(k - i, s) - .5) * [.4, .3, .2, .1][i]; return v; };
  const unc = (ft, m) => Math.round(Math.min(60, Math.max(5, Math.atan2(m, ft / 3.28084) * 180 / Math.PI)));
  const relOf = b => { const a = Math.abs(b); return a > 120 ? 'behind' : a > 60 ? 'beside' : a <= 20 ? 'ahead' : b < 0 ? 'ahead left' : 'ahead right'; };
  const sayExact = ft => ft >= 1320 ? (ft / 5280).toFixed(1) + ' mi' : Math.max(10, Math.floor(ft / 10) * 10) + ' ft';
  const fps = 58 * 1.46667;
  return t => {
    const T = Math.floor(((t % 54) + 54) % 54), A = [];
    const fixed = (o, at, x0, y, m, gone) => { if (T < at) return; const x = x0 - (T - at) * fps; if (x < -gone) return; const ft = Math.hypot(x, y), b = Math.atan2(y, x) * 180 / Math.PI, rel = relOf(b), ahead = x > 0;
      A.push({ fixed: true, exact: true, ...o, ft: Math.round(ft), rel, sideKnown: true, bearing: Math.round(b), bearingUnc: unc(ft, m), errFt: Math.round(m * 3.28084 / 10) * 10, trend: ahead ? 'closer' : 'away', passed: !ahead, say: sayExact(ft), ...(ahead ? { etaS: Math.max(1, Math.round(x / fps)) } : {}) }); };
    fixed({ id: 'flock', kind: 'camera', name: 'Flock camera', strength: Math.max(1, Math.min(8, Math.round(8 - Math.abs(1900 - (T - 4) * fps) / 300))), confidence: 'high' }, 4, 1900, 95, 25, 900);
    fixed({ id: 'report', kind: 'report', name: 'Police report', ageMin: 4, onMyRoad: true, strength: null, confidence: 'high' }, 12, 6600, 260, 100, 500);
    if (T >= 8 && T < 30) { const x = 1600 - (T - 8) * 144, d = Math.max(90, Math.abs(x)), e = d * Math.exp(wob(T, 3) * 1.1), ft = e < 100 ? Math.max(1, Math.floor(e / 25)) * 25 : Math.max(2, Math.floor(e / 50)) * 50;
      A.push({ id: 'radar', kind: 'patrol', name: 'Radar controller', rel: x > 220 ? 'ahead' : x > -220 ? 'beside' : 'behind', sideKnown: false, bearing: null, ft, minFt: Math.round(e * .5 / 25) * 25 || 25, maxFt: Math.round(e * 2 / 25) * 25, exact: false, trend: x > 220 ? 'closer' : x > -220 ? 'steady' : 'away', fastClosing: x > 220 && T < 18, passed: x <= -220, strength: Math.max(1, Math.min(8, Math.round(9 - d / 190))), confidence: 'high', say: '~' + ft + ' ft' }); }
    if (T >= 15 && T < 50) A.push({ id: 'air', kind: 'aircraft', name: 'Police aircraft', rel: 'ahead left', bearing: -40 - Math.round((T - 15) / 3), bearingUnc: 5, ft: 17400 - (T - 15) * 40, errFt: 160, exact: true, trend: 'steady', altFt: 2400, circling: true, strength: null, confidence: 'high', say: ((17400 - (T - 15) * 40) / 5280).toFixed(1) + ' mi' });
    if (T >= 28 && T < 50) { const s = T > 41 ? T - 41 : 0; A.push({ id: 'router', kind: 'router', name: 'Patrol router', rel: T < 36 ? 'beside' : 'behind', sideKnown: false, bearing: null, coarse: true, exact: false, band: T < 31 || T > 38 ? '100–300 ft' : 'NEAR', minFt: T < 31 || T > 38 ? 100 : 0, maxFt: T < 31 || T > 38 ? 300 : 100, trend: s >= 8 ? null : T < 32 ? 'closer' : T < 37 ? 'steady' : 'away', ...(s >= 8 ? { silentS: s } : {}), strength: Math.max(1, 7 - Math.abs(T - 34) / 2 | 0), confidence: 'medium', say: T < 31 || T > 38 ? '100–300 ft' : 'NEAR' }); }
    const rank = a => (a.passed || a.silentS ? 0 : 10) + ({ patrol: 6, camera: a.ft < 1500 ? 5 : 3, router: 4, report: 2, aircraft: 1 }[a.kind] || 0); // about what the engine does
    const lead = [...A].sort((a, b) => rank(b) - rank(a))[0];
    return { id: 'live', label: 'Live', mph: 58, alerts: A, ...(lead ? { leader: lead.id } : {}) };
  };
})();
