/* Building blocks of the music mockups, named after the app's components (core/designsystem). */
'use strict';
const ASSETS = window.FLOVE_ASSETS || '../assets/';
const HERO = ASSETS + 'img/home-hero-bg.jpg';

// Icons: lucide, as in the app.
function ic(name, size) {
  const key = name.split('-').map((w) => w[0].toUpperCase() + w.slice(1)).join('');
  const node = lucide.icons[key];
  if (!node) { console.error('icon ' + name); return ''; }
  const kids = (Array.isArray(node[0]) ? node : node[2]).map(([t, a]) => '<' + t + ' ' + Object.entries(a).map(([k, v]) => k + '="' + v + '"').join(' ') + '/>').join('');
  return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"' + (size ? ' style="width:' + size + 'px;height:' + size + 'px"' : '') + '>' + kids + '</svg>';
}

// Invented songs. The covers are drawn here, no real cover is used.
const SONGS = {
  ferry: ['Slow Ferry', 'Mira Sol', 'Spotify', '3:41', '#0EA5E9'],
  lanterns: ['Paper Lanterns', 'Lale and the Harbour', 'YouTube Music', '3:44', '#C026D3'],
  sunday: ['Second Sunday', 'Northlight', 'Spotify', '3:32', '#F97366'],
  kitchen: ['Blue Kitchen', 'Otis Varga', 'YouTube Music', '4:08', '#14B8A6'],
  bus: ['Night Bus Home', 'Northlight', 'Spotify', '3:19', '#7C3AED'],
  orange: ['Orange Season', 'Kaya Lind', 'Spotify', '2:57', '#F59E0B'],
  tides: ['Three Tides', 'Kaya Lind', 'Spotify', '3:26', '#22D3EE'],
  mute: ['Moon on Mute', 'Ada Fenn', 'YouTube Music', '4:15', '#6366F1'],
  harvest: ['Late Harvest', 'Otis Varga', 'Spotify', '3:50', '#B45309'],
  window: ['Window Seat', 'Tomas Reyl', 'Spotify', '3:05', '#EC4899'],
  hill: ['Hill Road', 'Tomas Reyl', 'YouTube Music', '4:31', '#22C55E'],
  hum: ['The lullaby one', 'hummed by Deniz', 'A recording', '0:09', '#E8457A'],
};
const ART = {
  ferry: ['#7DD3FC', '#1E3A8A', '<circle cx="70" cy="30" r="13" fill="#FFF7D6"/><path d="M0 62q12-7 25 0t25 0 25 0 25 0v38H0z" fill="#1D4ED8" opacity=".65"/><path d="M24 60h44l-7 11H31zM36 60V49h18v11" fill="#0B1537"/><path d="M0 76q12-7 25 0t25 0 25 0 25 0v24H0z" fill="#0B1F55" opacity=".85"/>'],
  lanterns: ['#4C1D95', '#160B2E', '<g fill="#FDBA74"><rect x="18" y="22" width="16" height="21" rx="5"/><rect x="45" y="42" width="19" height="25" rx="6" fill="#FB7185"/><rect x="70" y="16" width="14" height="18" rx="5" fill="#FDE68A"/><rect x="24" y="66" width="12" height="16" rx="4" fill="#F0ABFC"/><rect x="74" y="60" width="11" height="15" rx="4"/></g><g stroke="#fff" stroke-opacity=".35"><path d="M26 0v22M54 0v42M77 0v16"/></g>'],
  sunday: ['#FDBA9B', '#BE3455', '<circle cx="50" cy="52" r="27" fill="#FFF1E6"/><circle cx="59" cy="46" r="25" fill="#E8506B"/><path d="M12 88h76" stroke="#FFF1E6" stroke-width="3"/>'],
  kitchen: ['#0F766E', '#042F2E', '<rect x="20" y="18" width="60" height="42" fill="#5EEAD4"/><path d="M50 18v42M20 39h60" stroke="#042F2E" stroke-width="3"/><path d="M0 74h100v26H0z" fill="#134E4A"/><path d="M58 60h18v9q0 5-9 5t-9-5z" fill="#FBBF24"/>'],
  bus: ['#3B0764', '#0B0A10', '<g fill="#FDE68A"><rect x="12" y="52" width="13" height="12"/><rect x="30" y="52" width="13" height="12"/><rect x="48" y="52" width="13" height="12"/><rect x="66" y="52" width="13" height="12" fill="#F472B6"/></g><path d="M6 44h82v32H6z" fill="none" stroke="#A78BFA" stroke-width="3"/><circle cx="24" cy="78" r="6" fill="#A78BFA"/><circle cx="70" cy="78" r="6" fill="#A78BFA"/><circle cx="80" cy="18" r="6" fill="#fff"/>'],
  orange: ['#FCD34D', '#C2410C', '<circle cx="50" cy="50" r="30" fill="#FB923C"/><g stroke="#FFF7ED" stroke-width="3"><path d="M50 22v56M22 50h56M30 30l40 40M70 30 30 70"/></g><circle cx="50" cy="50" r="30" fill="none" stroke="#FFF7ED" stroke-width="4"/>'],
  tides: ['#A5F3FC', '#0E7490', '<g fill="none" stroke="#083344" stroke-width="7"><path d="M-5 32q14-15 28 0t28 0 28 0 28 0"/><path d="M-5 54q14-15 28 0t28 0 28 0 28 0" stroke="#fff"/><path d="M-5 76q14-15 28 0t28 0 28 0 28 0"/></g>'],
  mute: ['#312E81', '#0F0B2A', '<path d="M64 20a32 32 0 1 0 15 52A27 27 0 0 1 64 20z" fill="#C7D2FE"/><path d="M66 38l16 16M82 38 66 54" stroke="#F472B6" stroke-width="4" stroke-linecap="round"/>'],
  harvest: ['#92400E', '#1C0A00', '<path d="M0 60Q50 36 100 60v40H0z" fill="#F59E0B"/><path d="M0 72Q50 50 100 72v28H0z" fill="#78350F"/><circle cx="26" cy="28" r="10" fill="#FDE68A"/>'],
  window: ['#FBCFE8', '#9D174D', '<rect x="26" y="16" width="48" height="66" rx="24" fill="#831843"/><path d="M26 58q24-16 48 0v0q0 24-24 24T26 58z" fill="#FDF2F8"/><circle cx="60" cy="36" r="7" fill="#FDE68A"/>'],
  hill: ['#86EFAC', '#14532D', '<path d="M0 64 34 30l26 28 14-14 26 24v32H0z" fill="#166534"/><path d="M46 100q-4-22 10-36" stroke="#F0FDF4" stroke-width="4" fill="none"/>'],
  hum: ['#F9A8D4', '#4C1D95', '<g stroke="#fff" stroke-width="6" stroke-linecap="round"><path d="M20 42v16M32 30v40M44 38v24M56 22v56M68 34v32M80 44v12"/></g>'],
  none: ['#22D3EE', '#6D28D9', '<g fill="none" stroke="#fff" stroke-opacity=".6" stroke-width="5"><path d="M-5 30C25 10 45 60 105 26M-5 50C25 30 45 80 105 46M-5 70C25 50 45 100 105 66"/></g>'],
};
let uid = 0;
function cover(k, cls) {
  const [a, b, s] = ART[k], id = 'c' + (uid += 1);
  return '<span class="cover ' + (cls || '') + '" style="--glow:' + (SONGS[k] ? SONGS[k][4] : '#22D3EE') + 'aa"><svg viewBox="0 0 100 100" role="img" aria-label="Cover"><defs><linearGradient id="' + id + '" x1="0" y1="0" x2=".5" y2="1"><stop stop-color="' + a + '"/><stop offset="1" stop-color="' + b + '"/></linearGradient></defs><rect width="100" height="100" fill="url(#' + id + ')"/>' + s + '</svg></span>';
}
const av = (who, size) => '<span class="av ' + (size || '') + (who === 'D' ? ' partner' : '') + '">' + who + '</span>';
const go = (id) => (id ? ' data-go="' + id + '"' : '');
function song(k, o) {
  o = o || {};
  const s = SONGS[k];
  return '<div class="song ' + (o.cls || '') + '" role="button" tabindex="0"' + go(o.go === undefined ? 'song' : o.go) + '>' + cover(k, o.small ? 's' : '') + '<span class="grow">' +
    (o.by ? '<div class="by">' + av(o.by, 'xs') + (o.by === 'D' ? 'Deniz' : 'You') + (o.when ? ' · ' + o.when : '') + '</div>' : '') +
    '<div class="nm">' + (o.title || s[0]) + '</div><div class="ar">' + (o.artist || s[1]) + '</div>' + (o.src === '' ? '' : '<div class="src">' + (o.src || s[2]) + '</div>') + '</span>' + (o.end || '') + '</div>';
}
const playB = (id, icon, cls) => '<button class="play ' + (cls || '') + '" aria-label="' + (icon === 'pause' ? 'Pause' : 'Play') + '"' + (id ? go(id) : ' data-play') + '>' + ic(icon || 'play') + '</button>';
const openB = '<span class="play" aria-label="Open in the music app">' + ic('external-link').replace('fill="none"', 'style="fill:none"') + '</span>';
const lit = (html, color, cls, attr) => '<div class="lit ' + (color ? '' : 'plain ') + (cls || '') + '"' + (color ? ' style="--l:' + color + '"' : '') + (attr || '') + '>' + html + '</div>';
const btn = (label, v, o) => { o = o || {}; return '<button class="btn btn-' + v + (o.sm ? ' btn-sm' : o.md ? '' : ' btn-lg') + (o.inline ? '' : ' btn-block') + ' ' + (o.cls || '') + '"' + go(o.go) + (o.toast ? ' data-toast="' + o.toast + '"' : '') + (o.back ? ' data-back' : '') + '>' + (o.icon ? ic(o.icon) : '') + label + '</button>'; };
const top_ = (title, sub, o) => { o = o || {}; return '<div class="top ' + (o.cls || '') + '"><button class="icon-btn" aria-label="Back"' + (o.back ? go(o.back) : ' data-back') + '>' + ic(o.x ? 'x' : 'chevron-left', 24) + '</button><div class="tt">' + title + (sub ? '<small>' + sub + '</small>' : '') + '</div>' + (o.end || '') + '</div>'; };
const gameTop = '<div class="top clear" style="position:absolute;left:0;right:0"><button class="round-back" aria-label="Back" data-back style="margin-left:6px">' + ic('arrow-left', 22) + '</button></div>';
const head = (t, link, to) => '<div class="head"><div>' + t + '</div>' + (link ? (to ? '<a' + go(to) + '>' + link + '</a>' : '<span>' + link + '</span>') : '') + '</div>';
const field = (label, value, o) => { o = o || {}; return '<div class="field mt4"><label>' + label + '</label><div class="input ' + (o.focus ? 'focus' : '') + '">' + (o.icon ? ic(o.icon) : '') + '<input aria-label="' + label + '" ' + (value ? 'value="' + value + '"' : '') + ' placeholder="' + (o.hint || '') + '"></div></div>'; };
const li = (icon, title, sub, o) => { o = o || {}; return '<div class="li"' + go(o.go) + ' style="--c:' + (o.c || 'var(--m)') + (o.go ? ';cursor:pointer' : '') + '"><span class="ic">' + ic(icon) + '</span><span class="lbl">' + title + (sub ? '<small>' + sub + '</small>' : '') + '</span>' + (o.sw !== undefined ? '<button class="switch' + (o.sw ? ' on' : '') + '" role="switch" aria-label="' + title + '"' + (o.swgo ? go(o.swgo) : ' data-switch') + '></button>' : o.end || (o.go ? '<span class="chev">' + ic('chevron-right') + '</span>' : '')) + '</div>'; };
const list = (...rows) => '<div class="list">' + rows.join('') + '</div>';
const note = (icon, html) => '<div class="note">' + ic(icon) + '<span>' + html + '</span></div>';
const pill = (icon, t, c) => '<span class="pill ' + (c || '') + '">' + (icon ? ic(icon) : '') + t + '</span>';
const eye = (t) => '<div class="t-eyebrow">' + t + '</div>';
const wave = (n, on, cls) => { let o = ''; const h = cls ? 34 : 78; for (let i = 0; i < n; i++) o += '<i class="' + (i < on ? '' : 'off') + '" style="height:' + Math.round(h * (0.18 + 0.8 * Math.abs(Math.sin(i * 0.7) * Math.cos(i * 0.23 + 0.6)))) + 'px"></i>'; return '<div class="wave ' + (cls || '') + '">' + o + '</div>'; };
const eq = '<span class="eq" aria-hidden="true"><i></i><i></i><i></i><i></i></span>';
const prog = (p, a, b, going) => '<div class="prog' + (going === false ? '' : ' go') + '" style="--p:' + p + '%"><i></i></div>' + (a ? '<div class="times"><span>' + a + '</span><span>' + b + '</span></div>' : '');
const sheet = (html) => '<div class="sheet-bg"></div><div class="sheet"><div class="grab"></div>' + html + '</div>';
const chips = (items, on) => '<div class="chips" data-single style="margin:0 -20px">' + items.map((t, i) => '<button class="chip' + (i === (on || 0) ? ' on' : '') + '"' + (Array.isArray(t) ? go(t[1]) : '') + '>' + (Array.isArray(t) ? t[0] : t) + '</button>').join('') + '</div>';

// The record player: the scene of every music card, like the moon and the cups in the app.
function deck(size, still, mark) {
  const id = 'd' + (uid += 1);
  return '<span class="deck ' + (still ? 'still' : '') + '" style="width:' + size + 'px;height:' + size + 'px"><svg viewBox="0 0 120 120" aria-hidden="true"><defs><radialGradient id="' + id + 'g"><stop stop-color="#4ADE80" stop-opacity=".45"/><stop offset="1" stop-color="#4ADE80" stop-opacity="0"/></radialGradient><linearGradient id="' + id + 'l" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#E8457A"/><stop offset="1" stop-color="#8B5CF6"/></linearGradient></defs>' +
    '<circle cx="56" cy="62" r="62" fill="url(#' + id + 'g)"/><g class="spin" style="transform-origin:56px 62px"><circle cx="56" cy="62" r="44" fill="#14121C" stroke="#4ADE80" stroke-opacity=".5"/><g fill="none" stroke="#fff" stroke-opacity=".12"><circle cx="56" cy="62" r="38"/><circle cx="56" cy="62" r="33"/><circle cx="56" cy="62" r="28"/><circle cx="56" cy="62" r="23"/></g><path d="M56 24a38 38 0 0 1 27 11" stroke="#fff" stroke-opacity=".35" stroke-width="3" fill="none" stroke-linecap="round"/><circle cx="56" cy="62" r="17" fill="url(#' + id + 'l)"/>' +
    (mark === '?' ? '<text x="56" y="69" text-anchor="middle" font-size="20" font-weight="800" fill="#fff" font-family="inherit">?</text>' : '<path d="M56 71c-9-6-9.500-13-4.500-13 2.500 0 4 1.800 4.500 3 .5-1.200 2-3 4.500-3 5 0 4.500 7-4.500 13z" fill="#fff"/>') +
    '</g><path d="M101 20v26L82 70" fill="none" stroke="#FCFCF7" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/><circle cx="101" cy="20" r="7" fill="#BDBACB"/><path d="m86 65-9 11" stroke="#4ADE80" stroke-width="6" stroke-linecap="round"/></svg></span>';
}
const sceneHum = (c) => '<svg class="' + c + '" viewBox="0 0 120 120" aria-hidden="true"><circle cx="60" cy="60" r="54" fill="#E8457A" opacity=".16"/><path d="M20 38q0-14 14-14h52q14 0 14 14v30q0 14-14 14H60L42 98V82h-8q-14 0-14-14z" fill="#2B1A30" stroke="#FF7FA8" stroke-width="3" stroke-linejoin="round"/><g stroke-width="5" stroke-linecap="round" stroke="#FF9BBE"><path d="M36 48v10M46 42v22M56 46v14M66 37v32M76 44v18M86 49v8"/></g><path d="M98 24c-8-5-8-12-4-12 2 0 3.500 1.500 4 2.500.5-1 2-2.500 4-2.500 4 0 4 7-4 12z" fill="#A78BFA"/></svg>';
const sceneGuess = (c) => deck(c === 'mark' ? 124 : 82, true, '?').replace('class="deck still"', 'class="deck still ' + (c === 'mark' ? 'dm' : '') + '"').replace('style="', 'style="' + (c === 'mark' ? 'display:block;margin:4px auto;' : ''));
const sceneWho = (c) => '<svg class="' + c + '" viewBox="0 0 120 120" aria-hidden="true"><circle cx="60" cy="60" r="54" fill="#FBBF24" opacity=".13"/><g font-weight="800" font-size="22" text-anchor="middle" fill="#fff" font-family="inherit"><circle cx="38" cy="74" r="24" fill="#7C4DE0" stroke="#C4B5FD" stroke-width="2"/><text x="38" y="82">A</text><circle cx="82" cy="74" r="24" fill="#E8457A" stroke="#FFB3CC" stroke-width="2"/><text x="82" y="82">D</text></g><path d="M54 40V18l20-5v22" fill="none" stroke="#FBBF24" stroke-width="4" stroke-linejoin="round" stroke-linecap="round"/><circle cx="49" cy="40" r="6" fill="#FBBF24"/><circle cx="69" cy="35" r="6" fill="#FBBF24"/></svg>';
const moon = '<svg class="moon" viewBox="0 0 100 100" aria-hidden="true"><circle cx="50" cy="50" r="48" fill="#818CF8" opacity=".16"/><path d="M58 14a37 37 0 1 0 27 52A31 31 0 0 1 58 14z" fill="#A78BFA"/><path d="M68 52c-9-6-9-13-4.500-13 2.500 0 4 1.700 4.500 2.800.5-1.100 2-2.800 4.500-2.800 4.500 0 4.500 7-4.500 13z" fill="#E8457A"/></svg>';
const envelope = '<svg class="env" viewBox="0 0 200 180" aria-hidden="true"><defs><linearGradient id="ev" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#E8457A"/><stop offset="1" stop-color="#8B5CF6"/></linearGradient></defs><path d="M0 62 100 0l100 62z" fill="#FF9A76"/><rect x="24" y="18" width="152" height="110" rx="8" fill="#FCFCF7"/><path d="M0 60l100 62 100-62v106q0 12-12 12H12q-12 0-12-12z" fill="url(#ev)"/></svg>';
const hills = (h, rest) => '<svg viewBox="0 0 390 ' + h + '" preserveAspectRatio="xMidYMax slice" style="display:block;width:100%;height:' + h + 'px" aria-hidden="true"><defs><linearGradient id="hl" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#1E1B4B"/><stop offset=".45" stop-color="#8B3FA0"/><stop offset=".8" stop-color="#E8506B"/></linearGradient></defs><rect width="390" height="' + h + '" fill="url(#hl)"/><circle cx="268" cy="' + h * 0.44 + '" r="36" fill="#FFE0A8"/><path d="M0 ' + h * 0.72 + 'q120-46 250 26 80-20 140-14v200H0z" fill="#191231"/></svg>' + (rest || '');

const TABS = [['home', 'Home', 'house', 'home'], ['explore', 'Explore', 'compass', 'explore'], ['feed', 'Feed', 'activity', 'feed'], ['memories', 'Memories', 'images', 'memory'], ['us', 'Us', 'heart-handshake', 'us']];
const tabbar = (a) => '<nav class="tabbar">' + TABS.map(([k, l, i, to]) => '<a class="tab' + (k === a ? ' on' : '') + '" tabindex="0" role="button"' + go(to) + '>' + ic(i) + l + (k === 'feed' && a !== 'feed' ? '<span class="badge">2</span>' : '') + '</a>').join('') + '</nav>';
const mini = (k, sub) => '<div class="mini" role="button" tabindex="0"' + go('play') + '>' + cover(k) + '<span class="grow"><div class="nm">' + SONGS[k][0] + '</div><div class="t-cap">' + (sub || SONGS[k][1]) + '</div></span><button class="p" aria-label="Pause" data-play>' + ic('pause') + '</button><button class="p x" aria-label="Close" data-hide=".mini">' + ic('x') + '</button>' + prog(38, '', '') + '</div>';

const SCREENS = [];
// add('home', 'M21A', 'Today\'s song', 'Both picked', {body, sheet, cta, tab, mini, scroll, notes})
function add(id, ms, page, state, o) { SCREENS.push(Object.assign({ id, ms, page, state }, o)); }
function phone(s) {
  const f = (x) => (typeof x === 'function' ? x() : x || '');
  return '<div class="phone"><div class="device' + (s.full ? ' full' : '') + '"><div class="statusbar' + (s.scroll ? ' over' : '') + '"><span>' + (s.time || '9:41') + '</span><span class="cam"></span><span class="icons">' + ic('signal') + ic('wifi') + ic('battery-medium') + '</span></div>' +
    '<div class="screen ' + (s.tab ? 'tabs ' : '') + (s.cta ? 'cta' : '') + '"' + (s.scroll ? ' data-scroll="' + s.scroll + '"' : '') + '>' + f(s.body) + '</div>' +
    (s.cta ? '<div class="fade"></div><div class="stick">' + f(s.cta) + '</div>' : '') + (s.mini ? f(s.mini) : '') + (s.tab ? tabbar(s.tab) : '') + f(s.sheet) + '<div class="toast" role="status"></div><div class="gesture"></div></div></div>';
}
