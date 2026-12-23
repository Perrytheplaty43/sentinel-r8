/* A stricter checker for the driving frames. Every group of the drawing is a <g data-part>, and what it covers is its <rect data-body>. Two rules on top of kit.js:
 *   covered   no word may lie under or over the body of another part (speed window, both scales, status row, keys, the sign, the strip)
 *   crowded   no word may leave its own key
 *   small     the drawn key itself measures 56 dp or more each way
 *   lost      while a source is lost, its two sentences must both be there, whole (the menu may cover the second)
 *   edge      in large type no word comes nearer to the glass than 6 dp
 * It only adds to the list that kit.js returns, so frames.mjs prints it. Load it after kit.js */
(() => {
  const base = kit.lint;
  kit.lint = id => {
    const r = base(id), F = document.querySelector(`[data-frame="${id}"]`), add = (rule, what, detail) => r.issues.push({ level: 'fail', rule, what, detail }), box = e => e.getBoundingClientRect(), hit = (a, b, m = 1.5) => Math.min(a.right, b.right) - Math.max(a.left, b.left) > m && Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top) > m;
    const tight = t => { const q = box(t), z = parseFloat(getComputedStyle(t).fontSize) * (t.getScreenCTM?.().a ?? 1), mid = q.top + q.height * .5; return { left: q.left, right: q.right, top: mid - z * .36, bottom: mid + z * .4 }; }; // the letters, without the air of the line
    const bodies = [...F.querySelectorAll('[data-body]')].map(e => ({ e, p: e.closest('[data-part]'), r: box(e) }));
    const words = [...F.querySelectorAll('svg text')].filter(t => t.textContent.trim() && !t.closest('[data-kit]')), num = [...F.querySelectorAll('[data-part="sign"] g[color]')];
    for (const t of words) { const p = t.closest('[data-part]'), q = tight(t); for (const b of bodies) if (b.p !== p && !(['unit', 'menu', 'save'].includes(p?.dataset.part) && b.p.dataset.part === 'tape') && hit(q, b.r)) add('covered', t.textContent, `by ${b.p.dataset.part}`); }
    const signs = bodies.filter(b => b.p.dataset.part === 'sign'); for (const a of signs) for (const b of bodies) if (b.p !== a.p && !['tape'].includes(b.p.dataset.part) && hit(a.r, b.r, 1)) { if (a.e.tagName === 'circle') { const c = [(a.r.left + a.r.right) / 2, (a.r.top + a.r.bottom) / 2], R = a.r.width / 2, dx = c[0] - Math.max(b.r.left, Math.min(c[0], b.r.right)), dy = c[1] - Math.max(b.r.top, Math.min(c[1], b.r.bottom)); if (Math.hypot(dx, dy) > R) continue; } add('covered', 'the sign', `by ${b.p.dataset.part}`); }
    for (const k of F.querySelectorAll('svg [data-touch]')) { const q = box(k.querySelector('rect')); if (q.height < 55.9 || q.width < 55.9) add('small', k.dataset.touch, `the key itself is ${Math.round(q.width)}x${Math.round(q.height)}`); for (const t of k.querySelectorAll('text')) { const w = tight(t); if (w.left < q.left + 2 || w.right > q.right - 2 || w.bottom > q.bottom - 2 || w.top < q.top + 2) add('crowded', t.textContent, `${Math.round(w.left - q.left)} left, ${Math.round(q.right - w.right)} right, ${Math.round(q.bottom - w.bottom)} below`); } }
    const ks = [...F.querySelectorAll('[data-part="keys"] [data-touch]')].map(k => box(k.querySelector('rect'))); for (let i = 1; i < ks.length; i++) { const g = Math.max(ks[i].left - ks[i - 1].right, ks[i].top - ks[i - 1].bottom); if (g < 14) add('gap', 'keys', `${Math.round(g)} between keys ${i} and ${i + 1}`); }
    const all = [...F.querySelectorAll('svg text')].map(t => t.textContent).join(' '), label = F.querySelector('svg[aria-label]')?.getAttribute('aria-label') ?? ''; if (/Bluetooth is off/.test(label)) { if (!/Bluetooth is off/.test(all)) add('lost', 'Bluetooth is off', 'not written'); if (!/Most signals( are|\s)/.test(all) || !/not heard/.test(all)) add('lost', 'Most signals are not heard', 'not written'); }
    const fb = box(F); for (const t of words) { const q = box(t); if (q.left < fb.left + 5.9 || q.right > fb.right - 5.9) add('edge', t.textContent, `${Math.round(q.left - fb.left)} left, ${Math.round(fb.right - q.right)} right`); }
    return r; };
})();
