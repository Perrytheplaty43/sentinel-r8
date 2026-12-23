/* Loaded after kit/kit.js. Adds to the capture check what the kit cannot see on this dial:
 *   number-marker   what stands in the core (data-num) against the black gap of every dart (data-gap), corners included: at least 4 free, or the gap reads as part of a digit
 *   text-marker     a marker over a word beside the dial or over a key
 *   text-key        a word that stands on a key that is not its own */
(() => {
  const old = kit.lint; kit.lint = id => {
    const r = old(id), F = document.querySelector(`[data-frame="${id}"]`), fail = (rule, what, detail) => r.issues.push({ level: 'fail', rule, what: String(what).trim().slice(0, 50), detail }), mid = (a, b, t) => a + (b - a) * t;
    const trace = (p, step) => { const n = p.getTotalLength(), m = p.getScreenCTM(), o = []; for (let d = 0; d < n; d += step) { const q = p.getPointAtLength(d).matrixTransform(m); o.push([q.x, q.y]); } return o; };
    const edge = b => { const o = []; for (let i = 0; i < 24; i++) { const t = i / 24; o.push([mid(b.left, b.right, t), b.top], [mid(b.left, b.right, t), b.bottom], [b.left, mid(b.top, b.bottom, t)], [b.right, mid(b.top, b.bottom, t)]); } return o; }, inBox = ([x, y], b, g = 0) => x > b.left - g && x < b.right + g && y > b.top - g && y < b.bottom + g;
    const marks = [...F.querySelectorAll('[data-mark]')].map(e => ({ n: e.dataset.mark, w: e.style.stroke && getComputedStyle(e).stroke !== 'none' ? parseFloat(e.getAttribute('stroke-width')) / 2 : 0, p: trace(e, 1.5) }));
    for (const g of F.querySelectorAll('[data-num]')) { const pts = [...g.querySelectorAll('path,circle')].flatMap(p => trace(p, 1.5)); for (const t of g.querySelectorAll('text')) { const b = t.getBoundingClientRect(), h = b.height; pts.push(...edge({ left: b.left, right: b.right, top: b.top + h * .24, bottom: b.bottom - h * .22 })); }
      for (const e of F.querySelectorAll('[data-gap]')) { const w = +e.getAttribute('stroke-width'), inv = e.getScreenCTM().inverse(), q = pts.map(([x, y]) => new DOMPoint(x, y).matrixTransform(inv)); let free = 9; for (let d = 0; d <= 8; d++) { e.setAttribute('stroke-width', w + 2 * d); if (q.some(p => e.isPointInStroke(p) || e.isPointInFill(p))) { free = d - 1; break; } } e.setAttribute('stroke-width', w);
        (r.free ??= {})[e.dataset.gap] = free; if (free < (F.clientHeight < 400 || F.clientWidth < 400 ? 3 : 4)) fail('number-marker', e.dataset.gap + ' marker', `${free} between its gap and the number`); } }
    const keys = [...F.querySelectorAll('[data-touch]')], w = document.createTreeWalker(F, NodeFilter.SHOW_TEXT);
    while (w.nextNode()) { const e = w.currentNode.parentElement; if (!w.currentNode.data.trim() || e.closest('[data-kit],svg,style,script,[data-scroll]')) continue; const q = document.createRange(); q.selectNodeContents(w.currentNode);
      for (const b0 of q.getClientRects()) { const b = { left: b0.left, right: b0.right, top: b0.top + b0.height * .2, bottom: b0.bottom - b0.height * .2 };
        for (const m of marks) if (m.p.some(p => inBox(p, b, 2))) fail('text-marker', w.currentNode.data, m.n + ' marker runs over it');
        for (const k of keys) { if (k.contains(e)) continue; const v = k.closest('.ch-bar,.ch-un,.p-key'); if (!v) continue; const c = v.getBoundingClientRect(); if (Math.min(b.right, c.right) - Math.max(b.left, c.left) > 3 && Math.min(b.bottom, c.bottom) - Math.max(b.top, c.top) > 1) fail('text-key', w.currentNode.data, 'stands on ' + k.dataset.touch); } } }
    for (const k of F.querySelectorAll('.ch-bar,.ch-un')) { const c = k.getBoundingClientRect(); for (const m of marks) if (m.p.some(p => inBox(p, c, 2))) fail('key-marker', k.dataset.touch, m.n + ' marker runs over it'); }
    return r;
  };
})();
