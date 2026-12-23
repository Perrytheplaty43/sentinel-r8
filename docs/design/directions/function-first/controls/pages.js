const INFO = CT.INFO = {
  8: ['Best: the mix', 'The hub of answer 5 with the rows of answer 3. The upper left petal always mutes the leader; a tap on any row mutes that alert. The lamps around the speed say where something is: amber the leader, white the others.</p><p><b>Nothing moves under a finger:</b> a press counts for the alert that stood there when the finger came down. The name on the petal changes at most every 2 seconds, and after a press the petal rests for 1.5 seconds, so a double tap never mutes the next one. (Both times are my proposal.)'],
  1: ['Deck', 'One wide surface at the bottom names the alert it will mute. A handle beside it opens the rest.'],
  2: ['Island', 'A small floating toolbar and one round key. Pictures only; shape shows the state.'],
  3: ['In the row', 'No mute key at all: every alert is its own key, with its own speaker. Pages are rows too.'],
  4: ['Rail', 'One column on the driver\'s side, words only, with the speed at its head.'],
  5: ['Hub', 'Four large petals around the speed. When parked, Start sits where the speed will be.'],
  6: ['Words', 'No picture at all. The sound is a switch with two words, so it always says what is true.'],
  7: ['Touch anywhere', 'Nothing at rest. A touch anywhere opens large keys at the bottom.'] };
const ORDER = [8, 1, 2, 3, 4, 5, 6, 7];
const LAB = {
  all: { 1: 'All sound off: the big key turns bright, one tap brings sound back', 2: 'All sound off: the speaker seat fills, and is crossed', 3: 'All sound off: every speaker is crossed, the last row is bright', 4: 'All sound off: the key turns bright and round and says so', 5: 'All sound off: its petal turns bright, the mute petal is empty', 6: 'All sound off: the bright pill sits on Sound off', 7: 'All sound off: the line at the bottom turns bright and says so', 8: 'All sound off: its petal turns bright, the mute petal is empty' },
  calm: { 1: 'Nothing live: same seat, dark', 2: 'Nothing live: the round key is an empty ring', 3: 'Nothing live: only the last row is left', 4: 'Nothing live: same column, mute is dark', 5: 'Nothing live: the mute petal is empty', 6: 'Nothing live: the mute key is an empty outline', 7: 'Nothing live: one line of text', 8: 'Nothing live: the ring is evenly lit, the app hears' },
  muted: { 3: 'Radar controller muted: its speaker is crossed; the same row brings it back', 8: 'Radar controller muted: the same row brings it back; the petal goes on to the next' } };
CT.STATES = [
  ['p', '412x915', { live: 1 }, () => 'Five live'], ['open', '412x915', { live: 1, open: 1 }, n => n === 7 ? 'After one touch anywhere' : n === 1 ? 'Handle pressed: the mute key stays where it was' : 'Menu open: rows get lower, none is covered'],
  ['park', '412x915', { parked: 1 }, () => 'Parked'], ['l', '915x412', { live: 1, land: 1 }, n => 'Five live, sideways' + (n === 7 ? ', after one touch' : '')],
  ['muted', '412x915', { live: 1, muted: 1 }, n => LAB.muted[n] || 'Radar controller muted: it stays, with Undo in its row; the key goes on to the next'],
  ['alloff', '412x915', { live: 1, all: 1 }, n => LAB.all[n]], ['calm', '412x915', {}, n => LAB.calm[n]], ['lab', '412x915', { live: 1, lab: 1 }, n => n === 7 ? 'Sentinel R8: Save signals sits behind the touch' : 'Sentinel R8: Save signals'],
  ['stop', '412x915', { live: 1, stop: 1 }, () => 'Stop asks once, in its own petal', 8], ['map', '412x915', { live: 1, page: 'map' }, () => 'Map while driving: the hub stays, the leader too', 8],
  ['mapp', '412x915', { parked: 1, page: 'map' }, () => 'Map, parked: the middle always leads to the drive', 8], ['s', '360x640', { live: 1, W: 360, H: 640 }, () => 'Small phone, three rows', 8], ['sl', '640x360', { live: 1, land: 1, all: 1, W: 640, H: 360 }, () => 'Small phone sideways, all sound off', 8]];

const sec = (id, size, label, html, extra = '') => `<section data-frame="${id}" data-size="${size}" data-label="${label}" ${extra}>${html}</section>`;
/* ---- what the driver has to do: how often against how fast ---- */
const W0 = 2274;
CT.pre = (() => {
  const X = 150, Y = 150, W = 1250, H = 640, put = (x, y, name, sub, big, tone) => `<div class="k ${tone}" style="${px({ left: X + x, top: Y + y })};padding:${big ? '18px 28px' : '14px 24px'};border-radius:${big ? 34 : 24}px"><div class="col" style="gap:4px">${t(name, big ? 36 : 27, 'w8')}${t(sub, 21, 'w6', tone === 'lamp' ? '' : 'color:#D3D7DD')}</div></div>`;
  const zone = (x, y, w, h, c, label, css) => `<div class="a" style="${px({ left: X + x, top: Y + y, width: w, height: h })};background:${c};border-radius:36px"></div><div class="a w7" style="${px({ left: X + x + 28, top: Y + y + 22 })};font-size:22px;color:#D3D7DD;${css || ''}">${label}</div>`;
  const li = (n, a, b, on) => `<div style="display:flex;align-items:center;gap:22px;height:78px;border-radius:14px;padding:0 24px;background:${on ? '#FFF1DC' : '#1D2024'};color:${on ? '#17130B' : '#F6F3EC'}"><div class="w8" style="font-size:28px;width:150px;flex:none">${n}</div><div class="w6" style="font-size:21px;width:170px;flex:none">${a}</div><div class="w6" style="font-size:21px">${b}</div></div>`;
  return sec('actions', W0 + 'x900', 'Every action: how often, how fast (my estimate, not measured)', `
    ${`<div class="a w8" style="left:${X}px;top:56px;font-size:40px">Driving</div><div class="a w8" style="left:1480px;top:56px;font-size:40px">Parked</div>`}
    ${zone(620, 0, 630, 330, '#2A2D32', 'Deserves a permanent place')}${zone(0, 0, 612, 330, '#16181B', 'One tap, if it is your habit')}${zone(0, 338, 1250, 302, '#16181B', 'Can sit behind the menu')}
    ${put(860, 74, 'Mute this alert', 'several times a drive, at once', 1, 'lamp')}${put(650, 204, 'Mute all, and back', 'a call, a sleeping child', 1, 'p3')}
    ${put(40, 74, 'Save signals', 'Sentinel R8: within 45 s of passing', 0, 'p3')}${put(200, 190, 'What is it?', 'optional; speaks the first alert', 0, 'p2')}
    ${put(820, 400, 'Map', 'now and then, can wait', 0, 'p2')}${put(330, 420, 'Stop', 'seldom; the rules keep it in sight', 0, 'p2')}${put(560, 540, 'Reports on or off', 'almost never', 0, 'p2')}${put(30, 540, 'Logs, Setup, Test', 'never while moving', 0, 'p2')}
    <div class="a w7" style="left:${X}px;top:${Y + H + 24}px;font-size:23px">never</div><div class="a w7" style="left:${X + W - 260}px;width:260px;text-align:right;top:${Y + H + 24}px;font-size:23px">at every alert</div><div class="a w7 sub" style="left:${X + 440}px;width:380px;text-align:center;top:${Y + H + 24}px;font-size:23px">How often while driving</div>
    <div class="a w7" style="left:26px;width:110px;top:${Y + 8}px;font-size:23px;text-align:right">in 1 s</div><div class="a w7 sub" style="left:16px;width:120px;top:${Y + H / 2 - 40}px;font-size:23px;text-align:right">How fast it must work</div><div class="a w7" style="left:26px;width:110px;top:${Y + H - 34}px;font-size:23px;text-align:right">can wait</div>
    <div class="a" style="left:1480px;top:${Y}px;width:734px;display:flex;flex-direction:column;gap:6px">${li('Start', 'every drive', 'the biggest thing on the screen', 1)}${li('Map', 'often', 'one tap')}${li('Logs', 'after a drive', 'one tap')}${li('Setup', 'now and then', 'one tap')}${li('Test', 'now and then', 'one tap, or in Setup')}${li('Reports', 'rarely', 'in Setup, and in the menu')}${li('Sound', 'rarely', 'state is shown if it is off')}</div>
    <div class="a w6" style="left:1480px;top:${Y + H - 22}px;width:734px;font-size:21px;line-height:1.35;color:#D3D7DD">Stop is also in the notification and the widget, and the car&rsquo;s Bluetooth can stop the app if that is switched on. By this list alone, Map has earned the fourth place more than Stop.</div>`, 'data-parked data-nobars') +
  /* ---- the ranking, as pictures; numbers are measured in the drawings ---- */
  sec('ranking', W0 + 'x1050', 'Ranking. Sizes are measured in these drawings; the order is my judgement', `<div id="rk"></div>`, 'data-parked data-nobars');
})();
CT.rank = () => {
  const RK = [[8, 'Best', '1 tap, any row', 'One fixed place for the leader, and every other alert is a key too'], [5, '1', 'only the leader', 'Uses the room the speed needs anyway; strong sideways'], [1, '2', 'only the leader', 'Simplest and safest hit; dead weight when calm'], [3, '3', '1 tap, any row', 'Exact, but the leader is not always in the same place'], [6, '4', 'only the leader', 'Clearest words; takes most height, weak sideways'], [4, '5', 'only the leader', 'Best sideways, too costly upright'], [2, '6', 'only the leader', 'Prettiest small, but pictures alone do not say which alert'], [7, '7', 'only the leader', 'Most room, but every action needs two touches']];
  const box = document.getElementById('rk'); if (!box) return;
  const cw = 268, k = .62; box.innerHTML = RK.map(([n, place, other, why], i) => {
    const f = document.querySelector(`[data-frame="a${n}-p"]`), fr = f.getBoundingClientRect(), rows = [...f.querySelectorAll(n === 3 || n === 8 ? '[data-touch^="Mute "]' : '[data-row]')].filter(e => !/^Mute (this|all)$/.test(e.dataset.touch || '')).map(e => e.getBoundingClientRect());
    const rh = Math.round(rows[0].height), key = (n === 7 ? document.querySelector('[data-frame="a7-open"]') : f).querySelector('[data-touch="Mute this"]'), kr = key?.getBoundingClientRect();
    const size = kr ? `${Math.round(kr.width)} x ${Math.round(kr.height)}` : `${Math.round(rows[0].width)} x ${rh}`, inside = n === 8 || n === 5 || n === 4;
    const clone = f.innerHTML.replace(/data-(touch|row)="[^"]*"/g, '').replace(/role="button"/g, '');
    const line = (a, b) => `<div class="col" style="gap:3px;margin-top:13px">${t(a, 17, 'w6', 'color:#B9BEC6')}${t(b, 21, 'w7')}</div>`;
    return `<div class="a" style="left:${34 + i * (cw + 9)}px;top:26px;width:${cw}px"><div style="display:flex;align-items:baseline;gap:12px;height:60px">${t(place, 48, 'w8', n === 8 ? 'color:#FFB02E' : '')}${t(n === 8 ? '5 with 3' : INFO[n][0], 25, 'w7')}</div>
      <div data-kit style="width:${412 * k}px;height:${915 * k}px;overflow:hidden;border-radius:22px;background:#0B0C0E;position:relative;box-shadow:0 0 0 2px #363A41"><div style="position:absolute;left:0;top:0;width:412px;height:915px;transform:scale(${k});transform-origin:0 0">${clone}</div></div>
      <div class="w7" style="font-size:21px;margin-top:14px;color:#FFB02E">${n === 8 ? 'Drawn right below' : 'Answer ' + n}</div>${line('Mute the leader', `${n === 7 ? '2 taps' : '1 tap'}, ${size} dp`)}${line('Mute another one', other)}${line('Room for each of five', `${Math.round(rows[0].width)} x ${rh} dp${inside ? '' : ' *'}`)}<div class="w6" style="font-size:20px;line-height:1.3;margin-top:15px;padding-right:22px;color:#F6F3EC">${why}</div></div>`;
  }).join('') + `<div class="a w6" style="left:34px;top:1006px;font-size:20px;color:#D3D7DD">* The speed must still find a place in there: about 20 dp less for each. In the best, the hub and the rail it is already counted.</div>`;
  HK.fill();
};
const host = document.getElementById('frames');
CT.html = ORDER.filter(n => !window.ONLY || ONLY == n).map(n => CT.STATES.filter(q => CT.A[n] && (!q[4] || q[4] === n)).map(([id, size, s, l]) => sec(`a${n}-${id}`, size, l(+n), CT.A[n]({ live: 0, ...s }), s.parked ? 'data-parked' : '')).join('')).join('');
host.outerHTML = (window.ONLY ? '' : CT.pre || '') + CT.html;
CT.after = () => addEventListener('DOMContentLoaded', () => {
  CT.rank();
  for (const [n, [name, idea]] of Object.entries(INFO)) document.querySelector(`.kit-cell[data-for="a${n}-p"]`)?.insertAdjacentHTML('beforebegin', `<div class="hd"><h2>${n == 8 ? '' : 'Answer ' + n + '&ensp;'}${name}</h2><p>${idea}</p></div>`);
});
