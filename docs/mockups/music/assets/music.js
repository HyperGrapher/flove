/* Music mockups: chrome, drawn covers, waveforms and view jumps. Load before app.js. */
(function () {
  const PAGES = [['home.html', 'Today\u2019s song'], ['share.html', 'Share to Flove'], ['our-songs.html', 'Our songs'], ['song.html', 'One song'],
    ['search.html', 'Search'], ['moments.html', 'Songs on moments'], ['connect.html', 'Connect Spotify'], ['play.html', 'Play in Flove'],
    ['hum.html', 'Hum it'], ['guess.html', 'Guess the song'], ['account.html', 'Spotify account'], ['together.html', 'Listen together']];
  const G = [['#6D28D9', '#E8457A'], ['#0EA5E9', '#312E81'], ['#F59E0B', '#BE185D'], ['#34D399', '#1E3A8A'], ['#E879F9', '#4C1D95'], ['#FF9A76', '#7C2D92'], ['#22D3EE', '#6D28D9'], ['#F472B6', '#1B1430']];
  const S = [
    '<circle cx="50" cy="50" r="30" fill="none" stroke="#fff" stroke-opacity=".5" stroke-width="2"/><circle cx="50" cy="50" r="20" fill="none" stroke="#fff" stroke-opacity=".35" stroke-width="2"/><circle cx="50" cy="50" r="7" fill="#fff" fill-opacity=".9"/>',
    '<path d="M0 66q12-10 25 0t25 0 25 0 25 0V100H0z" fill="#fff" fill-opacity=".28"/><path d="M0 78q12-10 25 0t25 0 25 0 25 0V100H0z" fill="#fff" fill-opacity=".35"/><circle cx="68" cy="34" r="12" fill="#fff" fill-opacity=".85"/>',
    '<circle cx="50" cy="62" r="24" fill="#fff" fill-opacity=".85"/><path d="M0 62h100v38H0z" fill="#000" fill-opacity=".28"/><path d="M20 74h60M30 84h40" stroke="#fff" stroke-opacity=".6" stroke-width="3" stroke-linecap="round"/>',
    '<path d="M-5 92 30 44l20 26 18-22 40 44z" fill="#fff" fill-opacity=".4"/><circle cx="74" cy="26" r="8" fill="#fff" fill-opacity=".9"/>',
    '<path d="M62 22a30 30 0 1 0 14 50A26 26 0 0 1 62 22z" fill="#fff" fill-opacity=".88"/><circle cx="78" cy="30" r="2.5" fill="#fff"/><circle cx="86" cy="46" r="1.8" fill="#fff"/>',
    '<path d="M50 76C22 58 26 32 40 32c6 0 9 5 10 8 1-3 4-8 10-8 14 0 18 26-10 44z" fill="#fff" fill-opacity=".88"/>',
    '<path d="M-5 30C25 10 45 60 105 26M-5 50C25 30 45 80 105 46M-5 70C25 50 45 100 105 66" fill="none" stroke="#fff" stroke-opacity=".55" stroke-width="5"/>',
    '<g stroke="#fff" stroke-width="6" stroke-linecap="round" stroke-opacity=".85"><path d="M20 42v16M32 30v40M44 38v24M56 22v56M68 34v32M80 44v12"/></g>'];
  document.querySelectorAll('[data-cover]').forEach((el) => {
    const n = +el.dataset.cover % 8, id = 'g' + Math.random().toString(36).slice(2, 8);
    el.innerHTML = '<svg class="art" viewBox="0 0 100 100" aria-hidden="true"><defs><linearGradient id="' + id + '" x1="0" y1="0" x2="1" y2="1"><stop stop-color="' + G[n][0] + '"/><stop offset="1" stop-color="' + G[n][1] + '"/></linearGradient></defs><rect width="100" height="100" fill="url(#' + id + ')"/>' + S[n] + '</svg>';
  });
  document.querySelectorAll('[data-wave]').forEach((el) => {
    const n = +el.dataset.wave, on = +(el.dataset.on || n), h = el.classList.contains('sm') ? 38 : 80;
    let o = '';
    for (let i = 0; i < n; i++) o += '<i class="' + (i < on ? '' : 'off') + '" style="height:' + Math.round(h * (0.18 + 0.8 * Math.abs(Math.sin(i * 0.7) * Math.cos(i * 0.23 + 0.6)))) + 'px"></i>';
    el.innerHTML = o;
  });
  // Views: buttons beside the phone (data-go) and inside it; #name in the address opens one directly.
  function show(k) {
    const v = [...document.querySelectorAll('[data-view]')]; if (!v.some((x) => x.dataset.view === k)) return;
    v.forEach((x) => { x.hidden = x.dataset.view !== k; });
    document.querySelectorAll('.jump [data-go]').forEach((b) => b.classList.toggle('on', b.dataset.go === k));
    document.querySelectorAll('.screen').forEach((s) => { s.scrollTop = 0; });
  }
  document.addEventListener('click', (e) => { const b = e.target.closest('[data-go]'); if (b) { e.preventDefault(); show(b.dataset.go); } });
  const first = document.querySelector('[data-view]');
  if (first) show(location.hash.slice(1) || first.dataset.view);
  window.addEventListener('hashchange', () => show(location.hash.slice(1)));
  const here = location.pathname.split('/').pop(), i = PAGES.findIndex((p) => p[0] === here);
  if (i >= 0 && window.self === window.top) {
    const p = PAGES[i - 1], n = PAGES[i + 1], bar = document.createElement('div');
    bar.className = 'deck-top';
    bar.innerHTML = '<a class="brand" href="index.html"><img src="../assets/img/flove-icon.png" alt=""><span>Flove music</span></a><span class="count">' + (i + 1) + ' / ' + PAGES.length + '</span><span class="sp"></span>' +
      (p ? '<a class="nav" href="' + p[0] + '"><i data-lucide="arrow-left"></i>' + p[1] + '</a>' : '') + (n ? '<a class="nav" href="' + n[0] + '">' + n[1] + '<i data-lucide="arrow-right"></i></a>' : '');
    document.body.prepend(bar);
  }
  // app.js links the tab bar to files next to it; these pages are one folder deeper.
  document.addEventListener('flove:ready', () => document.querySelectorAll('nav.tabbar a').forEach((a) => a.setAttribute('href', '../' + a.getAttribute('href'))));
})();
