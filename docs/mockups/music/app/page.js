/* The page around the phone: list of screens, one phone to click through, a wall of all screens. */
'use strict';
{
  const $ = (s, r) => (r || document).querySelector(s), $$ = (s, r) => [...(r || document).querySelectorAll(s)];
  const main = $('#main'), side = $('#list'), sel = $('#pick');
  const byId = (id) => SCREENS.find((s) => s.id === id);
  const trail = [];
  let at = 'home', all = false;
  side.innerHTML = Object.keys(MS).map((m) => { const seen = {}; return '<h3><b>' + m + '</b> ' + MS[m][0] + '</h3>' + SCREENS.filter((s) => s.ms === m && !seen[s.page] && (seen[s.page] = 1)).map((s) => '<a tabindex="0" role="button" data-open="' + s.id + '" data-page="' + m + s.page + '">' + s.page + '</a>').join(''); }).join('');
  sel.innerHTML = Object.keys(MS).map((m) => '<optgroup label="' + m + ' \u00b7 ' + MS[m][0] + '">' + SCREENS.filter((s) => s.ms === m).map((s) => '<option value="' + s.id + '">' + s.page + ': ' + s.state + '</option>').join('') + '</optgroup>').join('');
  const scrollTo = (r) => { const sc = $('.screen', r), t = sc && sc.dataset.scroll && $(sc.dataset.scroll, sc); if (t) { sc.scrollTop = 0; const k = sc.getBoundingClientRect(), z = k.height / sc.offsetHeight || 1; sc.scrollTop = (t.getBoundingClientRect().top - k.top) / z - 58; } };
  function fit() { const h = $('.holder'); if (!h) return; const w = Math.min(390, document.documentElement.clientWidth), z = innerWidth > 820 ? Math.min(1, Math.max(0.72, (innerHeight - 56) / 844)) : w / 390; $('.phone', h).style.transform = 'scale(' + z + ')'; h.style.width = 390 * z + 'px'; h.style.height = 844 * z + 'px'; }
  function show(id, keep) {
    const s = byId(id) || SCREENS[0];
    if (!keep && s.id !== at) trail.push(at);
    at = s.id; all = false;
    const st = SCREENS.filter((x) => x.ms === s.ms && x.page === s.page), i = SCREENS.indexOf(s), p = SCREENS[i - 1], n = SCREENS[i + 1];
    main.innerHTML = '<div class="view"><div class="holder">' + phone(s) + '</div><div class="about"><div class="ms">' + s.ms + ' \u00b7 ' + MS[s.ms][0] + '</div><h1>' + s.page + '</h1>' + (st.length > 1 ? '<div class="stateb">' + st.map((x) => '<button data-open="' + x.id + '" class="' + (x === s ? 'on' : '') + '">' + x.state + '</button>').join('') + '</div>' : '') + '<ul>' + s.notes.map((t) => '<li>' + t + '</li>').join('') + '</ul><div class="pn">' + (p ? '<button data-open="' + p.id + '">' + ic('arrow-left') + 'Back</button>' : '') + (n ? '<button data-open="' + n.id + '">Next screen' + ic('arrow-right') + '</button>' : '') + '</div></div></div>';
    fit(); scrollTo(main); mark(); scroll(0, 0);
    if (location.hash.slice(1) !== s.id) history.replaceState(null, '', '#' + s.id);
  }
  function wall() {
    all = true;
    main.innerHTML = '<div class="all">' + Object.keys(MS).map((m) => '<h2>' + m + ' \u00b7 ' + MS[m][0] + '</h2><p>' + MS[m][1] + '</p><div class="wall">' + SCREENS.filter((s) => s.ms === m).map((s) => '<button class="shot" data-open="' + s.id + '"><div class="fr" data-draw="' + s.id + '"></div><b>' + s.page + '</b><span class="t-small">' + s.state + '</span></button>').join('') + '</div>').join('') + '</div>';
    const io = new IntersectionObserver((es) => es.forEach((e) => { if (!e.isIntersecting) return; io.unobserve(e.target); e.target.innerHTML = '<div inert>' + phone(byId(e.target.dataset.draw)) + '</div>'; scrollTo(e.target); }), { rootMargin: '500px' });
    $$('[data-draw]').forEach((x) => io.observe(x));
    mark(); scroll(0, 0); history.replaceState(null, '', '#all');
  }
  function mark() { const s = byId(at); $$('[data-page]').forEach((a) => a.classList.toggle('on', !all && a.dataset.page === s.ms + s.page)); $$('[data-mode]').forEach((b) => b.classList.toggle('on', (b.dataset.mode === 'all') === all)); sel.value = at; }
  let tt; const toast = (t) => { const b = $('.holder .toast'); if (!b) return; b.innerHTML = ic('check') + t; b.classList.add('show'); clearTimeout(tt); tt = setTimeout(() => b.classList.remove('show'), 2200); };
  document.addEventListener('click', (e) => {
    const q = (x) => e.target.closest(x); let b;
    if ((b = q('[data-open]'))) return show(b.dataset.open);
    if ((b = q('[data-mode]'))) return b.dataset.mode === 'all' ? wall() : show(at, 1);
    if (!q('.holder')) return;
    if ((b = q('[data-hide]'))) { $(b.dataset.hide, main).remove(); return; }
    if ((b = q('[data-play]'))) { const on = b.dataset.on !== '0' && b.innerHTML === ic('play'); b.innerHTML = ic(on ? 'pause' : 'play'); $$('.prog.go i, .spin, .eq i', main).forEach((i) => { i.style.animationPlayState = on ? 'running' : 'paused'; }); return; }
    if (q('[data-heart]')) { const f = document.createElement('span'); f.className = 'fly'; f.style.cssText = 'left:' + (20 + Math.random() * 60) + '%;top:230px;width:34px;height:34px;animation-iteration-count:1'; f.innerHTML = ic('heart'); $('.cover.big', main).parentNode.append(f); setTimeout(() => f.remove(), 3500); return; }
    if ((b = q('[data-switch]'))) { b.classList.toggle('on'); return; }
    b = q('[data-single] > button'); if (b) { [...b.parentNode.children].forEach((x) => x.classList.toggle('on', x === b)); if (!b.dataset.go) return; }
    const d = q('.btn[data-go], button[data-go], .btn[data-toast], button[data-toast]') || q('[data-go], [data-back]');
    if (!d) return;
    if (d.dataset.go && byId(d.dataset.go)) show(d.dataset.go); else if (d.dataset.back !== undefined) { const p = trail.pop(); show(p || SCREENS[Math.max(0, SCREENS.indexOf(byId(at)) - 1)].id, 1); }
    if (d.dataset.toast) toast(d.dataset.toast);
  });
  document.addEventListener('keydown', (e) => { if (e.target.matches('input,select')) return; if ((e.key === 'Enter' || e.key === ' ') && e.target.matches('[role=button]')) { e.preventDefault(); e.target.click(); } const i = SCREENS.indexOf(byId(at)); if (!all && e.key === 'ArrowRight' && SCREENS[i + 1]) show(SCREENS[i + 1].id); if (!all && e.key === 'ArrowLeft' && SCREENS[i - 1]) show(SCREENS[i - 1].id); });
  sel.addEventListener('change', () => show(sel.value));
  addEventListener('resize', fit);
  addEventListener('hashchange', open_);
  function open_() { const h = location.hash.slice(1); if (h === 'all') wall(); else show(byId(h) ? h : 'home', 1); }
  open_();
}
