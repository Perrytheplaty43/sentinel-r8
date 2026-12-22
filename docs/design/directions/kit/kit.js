/* Shared by every direction. One page holds all frames:
 *   <section data-frame="alert-p" data-size="412x915" data-label="Alert"> ... </section>
 * Options on a frame: data-parked (parked rules), data-nobars (no status bar drawn).
 * Mark touch targets with data-touch, alert text with data-alert.
 * Text on something the checker cannot see (an image, a gradient): data-bg="#rrggbb" on the text element.
 */
(() => {
  const css = `
  *{box-sizing:border-box} html,body{margin:0}
  body{background:#6b7178;font-family:sans-serif}
  .kit-board{display:flex;flex-wrap:wrap;gap:34px 28px;padding:28px;align-items:flex-start}
  .kit-cell>h6{margin:0 0 8px;font:600 17px/1.2 Arial,sans-serif;color:#fff}
  [data-frame]{position:relative;overflow:hidden;background:#000}
  .kit-solo .kit-board{display:block;padding:0} .kit-solo .kit-cell{display:none}
  .kit-solo .kit-cell.on{display:block} .kit-solo .kit-cell>h6{display:none}
  .kit-sb{position:absolute;left:0;right:0;top:0;height:36px;padding:0 22px;display:flex;justify-content:space-between;
    align-items:center;font:500 14px/1 Roboto,Arial,sans-serif;color:var(--kit-sb,#dfe3e6);z-index:50;pointer-events:none}
  .kit-sb svg{height:13px;fill:currentColor}
  .kit-nav{position:absolute;left:50%;bottom:8px;width:112px;height:4px;margin-left:-56px;border-radius:2px;
    background:var(--kit-nav,#c9ced2);z-index:50;pointer-events:none}
  .kit-land .kit-sb{height:26px;font-size:12px} .kit-land .kit-sb svg{height:11px}
  .kit-noborder *{border-color:transparent!important;outline-color:transparent!important;box-shadow:none!important}`;
  document.head.insertAdjacentHTML('beforeend', `<style>${css}</style>`);
  const M = { // Machado 2009, full severity, applied in linear light
    protan: '0.152286 1.052583 -0.204868 0 0  0.114503 0.786281 0.099216 0 0  -0.003882 -0.048116 1.051998 0 0  0 0 0 1 0',
    deutan: '0.367322 0.860646 -0.227968 0 0  0.280085 0.672501 0.047413 0 0  -0.011820 0.042940 0.968881 0 0  0 0 0 1 0',
    tritan: '1.255528 -0.076749 -0.178779 0 0  -0.078411 0.930809 0.147602 0 0  0.004733 0.691367 0.303900 0 0  0 0 0 1 0' };
  const boot = () => {
    const wrap = document.createElement('div'); wrap.className = 'kit-board';
    const frames = [...document.querySelectorAll('[data-frame]')];
    frames[0].parentNode.insertBefore(wrap, frames[0]);
    for (const f of frames) {
      const [w, h] = f.dataset.size.split('x').map(Number);
      f.style.width = w + 'px'; f.style.height = h + 'px';
      if (!('nobars' in f.dataset)) {
        if (w > h) f.classList.add('kit-land');
        f.insertAdjacentHTML('beforeend', `<div class="kit-sb" data-kit><span>5:42</span><svg viewBox="0 0 46 14"><path d="M12 0v14H0z"/><path d="M20 2h18a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H20a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zM41 5h2v4h-2z"/></svg></div><div class="kit-nav" data-kit></div>`);
      }
      const cell = document.createElement('div'); cell.className = 'kit-cell'; cell.dataset.for = f.dataset.frame;
      cell.innerHTML = `<h6>${f.dataset.label || f.dataset.frame}</h6>`; cell.append(f); wrap.append(cell);
    }
    document.body.insertAdjacentHTML('beforeend', `<svg width="0" height="0" style="position:absolute">${Object.entries(M).map(([k, v]) =>
      `<filter id="kit-${k}" color-interpolation-filters="linearRGB"><feColorMatrix type="matrix" values="${v}"/></filter>`).join('')}
      <filter id="kit-sun" color-interpolation-filters="linearRGB"><feComponentTransfer>${['R', 'G', 'B'].map(c =>
        `<feFunc${c} type="linear" slope="0.65" intercept="0.35"/>`).join('')}</feComponentTransfer></filter></svg>`);
  };
  document.readyState === 'loading' ? addEventListener('DOMContentLoaded', boot) : boot();

  const lin = c => (c /= 255) <= .04045 ? c / 12.92 : ((c + .055) / 1.055) ** 2.4;
  const lum = c => .2126 * lin(c[0]) + .7152 * lin(c[1]) + .0722 * lin(c[2]);
  const cr = (a, b) => { const [x, y] = [lum(a), lum(b)].sort((m, n) => n - m); return (x + .05) / (y + .05); };
  const cv = document.createElement('canvas'); cv.width = cv.height = 1; const cx = cv.getContext('2d', { willReadFrequently: true });
  const rgba = s => { cx.clearRect(0, 0, 1, 1); cx.fillStyle = '#000'; cx.fillStyle = s; cx.fillRect(0, 0, 1, 1); const d = cx.getImageData(0, 0, 1, 1).data; return [d[0], d[1], d[2], d[3] / 255]; };
  const over = (f, b) => [0, 1, 2].map(i => f[i] * f[3] + b[i] * (1 - f[3]));
  const hex = c => '#' + c.slice(0, 3).map(v => Math.round(v).toString(16).padStart(2, '0')).join('');
  const opac = (e, stop) => { let o = 1; for (; e && e !== stop; e = e.parentElement) o *= +getComputedStyle(e).opacity; return o; };

  window.kit = {
    list: () => [...document.querySelectorAll('[data-frame]')].map(f => ({ id: f.dataset.frame, size: f.dataset.size })),
    solo(id) {
      document.documentElement.classList.toggle('kit-solo', !!id);
      document.querySelectorAll('.kit-cell').forEach(c => c.classList.toggle('on', c.dataset.for === id)); scrollTo(0, 0);
    },
    view(v) {
      const r = document.documentElement; r.classList.toggle('kit-noborder', v === 'noborder');
      const f = { grey: 'grayscale(1)', blur: 'blur(7px)', sun: 'url(#kit-sun)', protan: 'url(#kit-protan)', deutan: 'url(#kit-deutan)', tritan: 'url(#kit-tritan)' }[v] || '';
      document.querySelectorAll('[data-frame]').forEach(e => e.style.filter = f);
    },
    lint(id) {
      const F = document.querySelector(`[data-frame="${id}"]`), parked = 'parked' in F.dataset, out = [], box = F.getBoundingClientRect();
      const add = (level, rule, what, detail) => out.push({ level, rule, what: String(what).trim().slice(0, 50), detail });
      const texts = [], w = document.createTreeWalker(F, NodeFilter.SHOW_TEXT);
      while (w.nextNode()) {
        const n = w.currentNode, el = n.parentElement; if (!n.data.trim() || el.closest('[data-kit],style,script,title,desc')) continue;
        const cs = getComputedStyle(el); if (cs.visibility === 'hidden' || cs.display === 'none') continue;
        const rg = document.createRange(); rg.selectNodeContents(n); const r = rg.getBoundingClientRect(); if (r.width < 1) continue;
        const m = el.ownerSVGElement && el.getScreenCTM ? el.getScreenCTM().a : 1;
        texts.push({ n, el, r, cs, size: parseFloat(cs.fontSize) * m });
      }
      const min = parked ? 12 : 19;
      for (const t of texts) {
        const s = t.n.data.trim();
        if (t.size < min - .1 && !t.el.closest('[data-credit]')) add('fail', 'text-size', s, `${t.size.toFixed(1)} < ${min}`);
        if (t.r.left < box.left - 1 || t.r.right > box.right + 1 || t.r.top < box.top - 1 || t.r.bottom > box.bottom + 1)
          add('fail', 'outside-frame', s, `${Math.round(t.r.left - box.left)},${Math.round(t.r.top - box.top)} ${Math.round(t.r.width)}x${Math.round(t.r.height)}`);
        let bg = null; const layers = [], given = t.el.closest('[data-bg]');
        if (given) bg = rgba(given.dataset.bg).slice(0, 3);
        else {
          const px = Math.min(Math.max(t.r.left + t.r.width / 2, box.left + 1), box.right - 1), py = Math.min(Math.max(t.r.top + t.r.height / 2, box.top + 1), box.bottom - 1);
          for (const e of document.elementsFromPoint(px, py)) {
            if (e.closest('[data-kit]') || ['text', 'tspan'].includes(e.tagName)) continue;
            const c = getComputedStyle(e), svg = e instanceof SVGGeometryElement;
            const v = rgba(svg ? (c.fill === 'none' ? 'transparent' : c.fill) : c.backgroundColor); v[3] *= opac(e, F) * (svg ? +c.fillOpacity : 1);
            if (v[3] > 0) layers.push(v); if (v[3] > .99) break; if (e === F) break;
          }
          bg = layers.reverse().reduce((b, l) => over(l, b), [0, 0, 0]);
        }
        const fg = rgba(t.el.ownerSVGElement ? t.cs.fill : t.cs.color); fg[3] *= opac(t.el, F);
        const c = cr(over(fg, bg), bg), alert = t.el.closest('[data-alert]'), need = alert ? 7 : parked ? 4.5 : 7;
        t.c = c; if (c < need) add(c < 4.5 || alert ? 'fail' : 'warn', 'contrast', s, `${c.toFixed(2)} < ${need} (${hex(over(fg, bg))} on ${hex(bg)})`);
        for (let e = t.el; e && e !== F; e = e.parentElement) {
          const o = getComputedStyle(e); if (o.textOverflow === 'ellipsis' && e.scrollWidth > e.clientWidth + 1) { add('fail', 'truncated', s, '...'); break; }
          if (/hidden|clip/.test(o.overflow) && !e.dataset.scroll) { const q = e.getBoundingClientRect(); if (t.r.right > q.right + 2 || t.r.bottom > q.bottom + 2 || t.r.left < q.left - 2 || t.r.top < q.top - t.size * .3) { add('fail', 'clipped', s, 'by its container'); break; } }
        }
      }
      for (let i = 0; i < texts.length; i++) for (let j = i + 1; j < texts.length; j++) {
        const a = texts[i], b = texts[j]; if (a.el === b.el || a.el.closest('[data-scroll]')) continue;
        const ta = a.r.top + a.r.height * .2, ba = a.r.bottom - a.r.height * .2, tb = b.r.top + b.r.height * .2, bb = b.r.bottom - b.r.height * .2;
        if (Math.min(a.r.right, b.r.right) - Math.max(a.r.left, b.r.left) > 3 && Math.min(ba, bb) - Math.max(ta, tb) > 3) add('fail', 'overlap', a.n.data, b.n.data.trim().slice(0, 40));
      }
      const T = [...F.querySelectorAll('[data-touch]')].map(e => ({ e, r: e.getBoundingClientRect() })), mt = parked ? 48 : 56;
      for (const { e, r } of T) if (Math.min(r.width, r.height) < mt - .5) add('fail', 'touch', e.dataset.touch || e.textContent, `${Math.round(r.width)}x${Math.round(r.height)} < ${mt}`);
      if (!parked && T.length > 4) add('warn', 'controls', T.length + ' touch targets', 'brief: 3 at most, plus a way to the other screens');
      return { id, texts: texts.length, controls: T.length, sizes: [...new Set(texts.map(t => Math.round(t.size)))].sort((a, b) => b - a), minContrast: +Math.min(...texts.map(t => t.c), 21).toFixed(2), issues: out };
    }
  };
})();
