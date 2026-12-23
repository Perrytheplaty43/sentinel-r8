import { writeFileSync } from 'node:fs';
const unc = (ft, errM = 25) => Math.min(60, Math.max(5, Math.atan2(errM, ft / 3.28084) * 180 / Math.PI));
// kinds: camera (plate camera), patrol (radio of a patrol car), router (car Wi-Fi), report (driver report), aircraft, r8 (Uniden R8), body (worn device, Sentinel R8 only)
const A = {
  flockR: { id: 'flock', kind: 'camera', name: 'Flock camera', rel: 'ahead right', bearing: 22, ft: 410, exact: true, errFt: 80, trend: 'closer', strength: 7, confidence: 'high', fixed: true },
  flockBack: { id: 'flock2', kind: 'camera', name: 'Flock camera', rel: 'behind', bearing: 148, ft: 1050, exact: true, errFt: 80, trend: 'away', strength: 4, confidence: 'high', fixed: true },
  radar: { id: 'radar', kind: 'patrol', name: 'Radar controller', rel: 'ahead', bearing: null, ft: 450, minFt: 225, maxFt: 900, exact: false, trend: 'closer', strength: 6, confidence: 'high' },
  router: { id: 'router', kind: 'router', name: 'Patrol router', rel: 'beside', sideKnown: false, bearing: null, band: '100–300 ft', minFt: 100, maxFt: 300, coarse: true, exact: false, trend: 'steady', strength: 5, confidence: 'medium' },
  report: { id: 'report', kind: 'report', name: 'Police report', rel: 'ahead', bearing: 8, ft: 6860, exact: true, errFt: 330, trend: 'closer', ageMin: 4, strength: null, confidence: 'high', fixed: true, onMyRoad: true },
  air: { id: 'air', kind: 'aircraft', name: 'Police aircraft', rel: 'ahead left', bearing: -45, ft: 16900, exact: true, errFt: 160, trend: 'steady', altFt: 2400, circling: true, strength: null, confidence: 'high' },
  camMem: { id: 'cam', kind: 'camera', name: 'Plate camera', rel: 'ahead', bearing: -14, ft: 1580, exact: true, errFt: 80, trend: 'closer', memory: true, strength: null, confidence: 'high', fixed: true },
  battery: { id: 'batt', kind: 'camera', name: 'Possible Flock battery', rel: 'behind', bearing: null, ft: 800, minFt: 400, maxFt: 1600, exact: false, trend: 'steady', strength: 2, confidence: 'low' },
};
const at = (a, o) => ({ ...a, ...o });
const S = [
  { id: 'calm-p', size: '412x915', label: 'Listening', mph: 63, alerts: [] },
  { id: 'one-p', size: '412x915', label: 'One: exact', mph: 63, alerts: [A.flockR] },
  { id: 'oneest-p', size: '412x915', label: 'One: estimate, sector', mph: 63, alerts: [A.radar] },
  { id: 'nodir-p', size: '412x915', label: 'One: nothing known but strong', mph: 6, alerts: [at(A.radar, { rel: 'unknown', ft: null, minFt: null, maxFt: null, noDistance: true, trend: 'steady', strength: null, rangeHidden: true })] },
  { id: 'two-p', size: '412x915', label: 'Two', mph: 47, alerts: [A.radar, A.flockBack] },
  { id: 'three-p', size: '412x915', label: 'Three, all ahead', mph: 63, alerts: [at(A.radar, { ft: 650, minFt: 325, maxFt: 1300 }), A.camMem, A.report] },
  { id: 'five-p', size: '412x915', label: 'Five, all round', mph: 47, alerts: [A.radar, A.router, A.flockBack, A.report, A.air], hidden: { muted: 2 } },
  { id: 'five2-p', size: '412x915', label: 'Same five, 6 s later: another one leads', mph: 47, alerts: [at(A.router, { trend: 'closer', strength: 8, confidence: 'high' }), at(A.radar, { ft: 350, minFt: 175, maxFt: 700 }), at(A.flockBack, { ft: 1460 }), at(A.report, { ft: 6440 }), at(A.air, { bearing: -52, ft: 16400 })], leader: 'router', hidden: { muted: 2 } },
  { id: 'jam-p', size: '412x915', label: 'Six, all ahead, three close together', mph: 63, alerts: [at(A.radar, { ft: 800, minFt: 400, maxFt: 1600 }), at(A.camMem, { id: 'c1', ft: 900, bearing: 5 }), at(A.camMem, { id: 'c2', name: 'Flock camera', memory: false, strength: 5, ft: 1050, bearing: -9 }), at(A.router, { rel: 'ahead', trend: 'closer' }), at(A.report, { ft: 2640, bearing: 3 }), at(A.air, { rel: 'ahead right', bearing: 20, ft: 11100, circling: false })], hidden: { muted: 1 } },
  { id: 'fast-p', size: '412x915', label: 'One coming fast, one gone quiet', mph: 63, alerts: [at(A.radar, { ft: 600, minFt: 300, maxFt: 1200, fastClosing: true, strength: 7 }), at(A.router, { rel: 'behind', band: 'FAR', minFt: 300, maxFt: null, trend: null, silentS: 12, strength: 2 })] },
  { id: 'behind-p', size: '412x915', label: 'Behind you and closer, plus one of unknown direction', mph: 58, alerts: [at(A.radar, { id: 'r2', rel: 'behind', ft: 300, minFt: 150, maxFt: 600, strength: 7 }), at(A.radar, { id: 'r3', rel: 'unknown', ft: 1000, minFt: 500, maxFt: 2000, trend: 'steady', strength: 3 })] },
  { id: 'passed-p', size: '412x915', label: 'One passed, one ahead', mph: 63, alerts: [at(A.flockR, { rel: 'behind', bearing: 172, ft: 300, trend: 'away', passed: true }), at(A.camMem, { ft: 3700, bearing: 6 })], leader: 'cam' },
  { id: 'mutedone-p', size: '412x915', label: 'First alert muted 5 min, second live', mph: 47, alerts: [at(A.flockR, { muted: '5 min' }), A.radar], leader: 'radar' },
  { id: 'deaf-p', size: '412x915', label: 'Bluetooth is off, one camera', mph: 63, alerts: [at(A.camMem, { ft: 1580 })], deaf: { title: 'Bluetooth is off', text: 'Most signals are not heard' } },
  { id: 'parked-p', size: '412x915', label: 'Parked, not listening', parked: true, listening: false, alerts: [], text: 'Bluetooth, Wi-Fi and GPS are on' },
  { id: 'lab-p', size: '412x915', label: 'Sentinel R8, LAB', edition: 'lab', mph: 55, r8: 'connected', extraKey: 'Save signals', alerts: [{ id: 'ka', kind: 'r8', name: 'Ka', rel: 'ahead', bearing: null, bearingUnc: 35, ft: null, noDistance: true, ghz: '34.712', trend: 'closer', strength: 7, confidence: 'high' }, at(A.radar, { ft: 300, minFt: 195, maxFt: 465 }), { id: 'k', kind: 'r8', name: 'K', rel: 'behind', bearing: null, bearingUnc: 35, ft: null, noDistance: true, ghz: '24.150', trend: 'away', strength: 2, confidence: 'high' }, at(A.camMem, { ft: 2640, bearing: 9 })] },
  { id: 'night5-p', size: '412x915', label: 'Five, night setting', night: true, sameAs: 'five-p' },
  { id: 'nightcalm-p', size: '412x915', label: 'Listening, night setting', night: true, sameAs: 'calm-p' },
  { id: 'calm-l', size: '915x412', label: 'Listening, sideways', mph: 63, road: 'Highway 9 N', alerts: [] },
  { id: 'one-l', size: '915x412', label: 'One, sideways', mph: 63, sameAs: 'one-p' },
  { id: 'five-l', size: '915x412', label: 'Five, sideways', mph: 47, sameAs: 'five-p' },
  { id: 'three-s', size: '360x640', label: 'Three, small phone', mph: 63, sameAs: 'three-p' },
  { id: 'three-sl', size: '640x360', label: 'Three, small phone sideways, all sound off', mph: 63, sameAs: 'three-p', soundOff: true },
];
for (const s of S) if (s.sameAs) { const o = S.find(x => x.id === s.sameAs); s.alerts = o.alerts; s.mph ??= o.mph; if (o.hidden) s.hidden = o.hidden; if (o.leader) s.leader = o.leader; }
for (const s of S) s.alerts = s.alerts.map(a => {
  const r = { ...a }; if (r.bearing != null) { const m = r.kind === 'report' ? 100 : r.kind === 'aircraft' ? 50 : 25; r.bearingUnc = Math.round(unc(r.ft, m)); r.errFt = Math.round(m * 3.28084 / 10) * 10; }
  if (r.fixed && r.trend === 'closer' && s.mph) r.etaS = Math.round(r.ft / (s.mph * 1.46667));
  if (r.ft != null) r.say = (r.exact ? '' : '~') + (r.exact ? r.ft >= 1320 ? (r.ft / 5280).toFixed(1) + ' mi' : Math.floor(r.ft / 10) * 10 + ' ft' : r.ft >= 2640 ? (r.ft / 5280).toFixed(1) + ' mi' : r.ft + ' ft');
  else if (r.band) r.say = r.band; return r; });
writeFileSync('fn/scenes.json', JSON.stringify(S, null, 1)); writeFileSync('fn/scenes.js', 'window.SCENES=' + JSON.stringify(S) + ';\n');
for (const s of S) console.log(s.id, s.mph ?? '-', s.alerts.map(a => `${a.name}|${a.rel}|${a.bearing ?? '-'}±${a.bearingUnc ?? '-'}|${a.say ?? 'none'}|${a.etaS ?? ''}`).join('  '));
