/* Flove mockups: shared chrome + small interactions. No frameworks. */
(function () {
  const SCREENS = [
    { f: '01-welcome.html', t: 'Welcome & sign in', g: 'Start' },
    { f: '02-onboarding.html', t: 'Set up in 4 steps', g: 'Start' },
    { f: '03-pairing.html', t: 'Pair with your partner', g: 'Start' },
    { f: '04-home.html', t: 'Home', g: 'Daily loop' },
    { f: '05-questions.html', t: "Today's questions", g: 'Daily loop' },
    { f: '06-reveal.html', t: 'Answers revealed', g: 'Daily loop' },
    { f: '07-tonight.html', t: "Tonight's ritual", g: 'Daily loop' },
    { f: '08-feed.html', t: 'Partner feed', g: 'Daily loop' },
    { f: '09-explore.html', t: 'Explore', g: 'Together' },
    { f: '10-game.html', t: 'Game: Read My Mind', g: 'Together' },
    { f: '11-memories.html', t: 'Memories', g: 'Together' },
    { f: '12-memory.html', t: 'Memory detail', g: 'Together' },
    { f: '13-letters.html', t: 'Open When letters', g: 'Together' },
    { f: '14-us.html', t: 'Us', g: 'Us' },
    { f: '15-calendar.html', t: 'Shared calendar', g: 'Us' },
    { f: '16-location.html', t: 'Location: both say yes', g: 'Us' },
    { f: '17-map.html', t: 'Map & places', g: 'Us' },
    { f: '18-premium.html', t: 'Flove Premium', g: 'Account' },
    { f: '19-settings.html', t: 'Settings', g: 'Account' },
    { f: '20-widgets.html', t: 'Home-screen widgets', g: 'Account' },
  ];
  window.FLOVE_SCREENS = SCREENS;

  const embed = window.self !== window.top;
  if (embed) document.documentElement.classList.add('embed');
  const here = location.pathname.split('/').pop() || 'index.html';
  const idx = SCREENS.findIndex((s) => s.f === here);

  // Deck top bar (outside the phone)
  if (idx >= 0 && !embed) {
    const prev = SCREENS[idx - 1], next = SCREENS[idx + 1];
    const bar = document.createElement('div');
    bar.className = 'deck-top';
    bar.innerHTML =
      '<a class="brand" href="index.html"><img src="assets/img/flove-icon.png" alt=""><span>Flove mockups</span></a>' +
      '<span class="count">' + (idx + 1) + ' / ' + SCREENS.length + ' · ' + SCREENS[idx].t + '</span><span class="sp"></span>' +
      (prev ? '<a class="nav" href="' + prev.f + '"><i data-lucide="arrow-left"></i>' + prev.t + '</a>' : '') +
      '<a class="nav" href="index.html"><i data-lucide="layout-grid"></i>All</a>' +
      (next ? '<a class="nav" href="' + next.f + '">' + next.t + '<i data-lucide="arrow-right"></i></a>' : '');
    document.body.prepend(bar);
    document.title = SCREENS[idx].t + ' · Flove mockup';
    document.addEventListener('keydown', (e) => {
      if (e.key === 'ArrowRight' && next) location.href = next.f;
      if (e.key === 'ArrowLeft' && prev) location.href = prev.f;
    });
  }

  // Status bar + gesture bar inside every device
  document.querySelectorAll('.device').forEach((d) => {
    if (d.dataset.nochrome !== undefined) return;
    const sb = document.createElement('div');
    sb.className = 'statusbar';
    sb.innerHTML = '<span>9:41</span><span class="cam"></span><span class="icons"><i data-lucide="signal"></i><i data-lucide="wifi"></i><i data-lucide="battery-medium"></i></span>';
    d.prepend(sb);
    const g = document.createElement('div');
    g.className = 'gesture';
    d.append(g);
  });

  // Tab bar
  const TABS = [
    { k: 'home', l: 'Home', i: 'house', f: '04-home.html' },
    { k: 'explore', l: 'Explore', i: 'compass', f: '09-explore.html' },
    { k: 'feed', l: 'Feed', i: 'activity', f: '08-feed.html', badge: 3 },
    { k: 'memories', l: 'Memories', i: 'images', f: '11-memories.html' },
    { k: 'us', l: 'Us', i: 'heart-handshake', f: '14-us.html' },
  ];
  document.querySelectorAll('nav.tabbar').forEach((nav) => {
    const a = nav.dataset.active;
    nav.innerHTML = TABS.map((t) =>
      '<a class="tab' + (t.k === a ? ' on' : '') + '" href="' + t.f + '"><i data-lucide="' + t.i + '"></i>' + t.l +
      (t.badge && t.k !== a ? '<span class="badge">' + t.badge + '</span>' : '') + '</a>').join('');
  });

  // Simple interactions ------------------------------------------------------
  const on = (sel, ev, fn) => document.addEventListener(ev, (e) => { const el = e.target.closest(sel); if (el) fn(el, e); });

  // Single-select groups: any element with [data-single] makes its children with .chip/.mood/.opt/.seg button exclusive
  on('[data-single] > *', 'click', (el) => {
    const p = el.parentElement;
    if (p.dataset.single === 'multi') { el.classList.toggle('on'); return; }
    [...p.children].forEach((c) => c.classList.remove('on'));
    el.classList.add('on');
  });
  on('.switch', 'click', (el) => el.classList.toggle('on'));
  on('.hearts button', 'click', (el) => {
    const all = [...el.parentElement.children], n = all.indexOf(el);
    all.forEach((b, i) => b.classList.toggle('on', i <= n));
    const out = document.querySelector('[data-rating-label]');
    if (out) out.textContent = ['Rough day', 'Meh', 'Okay', 'Good day', 'A great day'][n];
  });

  // Sheets
  on('[data-sheet-open]', 'click', (el) => el.closest('.device').classList.add('sheet-open'));
  on('[data-sheet-close], .sheet-bg', 'click', (el) => el.closest('.device').classList.remove('sheet-open'));

  // Toasts
  let tt;
  on('[data-toast]', 'click', (el) => {
    const d = el.closest('.device'); let t = d.querySelector('.toast');
    if (!t) { t = document.createElement('div'); t.className = 'toast'; d.append(t); }
    t.innerHTML = '<i data-lucide="heart"></i>' + el.dataset.toast; window.lucide && lucide.createIcons();
    t.classList.add('show'); clearTimeout(tt); tt = setTimeout(() => t.classList.remove('show'), 2200);
  });

  // Swap views inside a screen (e.g. onboarding steps, reveal states)
  on('[data-show]', 'click', (el) => {
    const scope = el.closest('[data-views]') || document;
    scope.querySelectorAll('[data-view]').forEach((v) => (v.hidden = v.dataset.view !== el.dataset.show));
    const sc = el.closest('.screen'); if (sc) sc.scrollTop = 0;
  });

  if (window.lucide) lucide.createIcons();
  document.dispatchEvent(new Event('flove:ready'));
})();
