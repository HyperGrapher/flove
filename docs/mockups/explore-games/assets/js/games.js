/* Flove game engine for the mockups: one shell (intro, play, waiting, reveal, results) and a renderer per game type.
   Each play-*.html page sets window.GAME = { type, deck, ... prompts } before loading this file. */
(function () {
  'use strict';
  let F, G, T, R, dev, scr, st;
  const VIEWS = ['intro', 'play', 'wait', 'reveal', 'results'];
  const $ = (s, r) => (r || document).querySelector(s);
  const av = (k, c) => F.av(k, c);
  const ico = (n, st2) => '<i data-lucide="' + n + '"' + (st2 ? ' style="' + st2 + '"' : '') + '></i>';
  const N = () => G.prompts.length;

  document.addEventListener('flove:build', init);

  function init() {
    F = window.FLOVE; G = window.GAME; if (!G) return;
    T = F.TYPES[G.type]; R = RENDER[G.type];
    dev = $('.device'); scr = $('#g');
    st = { v: 'intro', i: 0, ph: 'self', a: {}, pass: {}, sub: {}, live: false, rv: 0, extra: {} };
    dev.insertAdjacentHTML('beforeend', sheets());
    dev.addEventListener('click', onClick);
    dev.addEventListener('input', onInput);
    document.querySelectorAll('.notes .jump [data-go]').forEach((b) => b.addEventListener('click', () => jump(b.dataset.go)));
    let h = location.hash.slice(1);
    if (h === 'intro-live') { st.live = true; h = 'intro'; }
    jump(VIEWS.indexOf(h) >= 0 ? h : 'intro', true);
  }

  function jump(v, first) {
    if (v === 'play') {
      st.ph = 'self';
      if (first) { st.i = G.startAt || 0; fillDefaults(st.i); }
      else { st.a = {}; st.pass = {}; st.sub = {}; st.extra = {}; st.i = 0; }
    }
    if (v === 'wait' || v === 'reveal' || v === 'results') { fillDefaults(N()); }
    if (v === 'reveal') st.rv = 0;
    go(v);
  }

  function fillDefaults(upto) {
    for (let i = 0; i < upto; i++) if (st.a[i] === undefined && !st.pass[i]) st.a[i] = R.def ? R.def(i) : G.prompts[i].def;
  }

  function go(v) {
    st.v = v; document.documentElement.dataset.view = v;
    const html = v === 'intro' ? intro() : v === 'play' ? play() : v === 'wait' ? (R.waitView ? R.waitView() : wait()) : v === 'reveal' ? (R.revealView ? R.revealView() : reveal()) : results();
    scr.innerHTML = html;
    scr.scrollTop = 0;
    F.icons(); F.animate(scr);
    if (R.after) R.after(v);
    if (v === 'reveal' && !R.revealView) sizeCard();
    if (v === 'results') setTimeout(() => { const r = $('.sring, .rhero', scr); if (r && (G.celebrate !== false)) F.burst(r, { kind: 'confetti', n: 34 }); }, 900);
    document.querySelectorAll('.notes .jump [data-go]').forEach((b) => b.classList.toggle('on', b.dataset.go === v));
    try { history.replaceState(null, '', '#' + v); } catch (e) { /* sandboxed viewers may refuse */ }
  }

  // ---------------------------------------------------------------------------
  // Shared pieces
  // ---------------------------------------------------------------------------
  const gbar = (sub, left) => '<div class="gbar"><button class="icon-btn" ' + (left || 'data-href="explore.html"') + ' aria-label="Close">' + ico('x') + '</button>' +
    '<div class="ti"><b>' + G.deck + '</b><small>' + sub + '</small></div><button class="icon-btn" data-sheet="g-depth" aria-label="How deep">' + ico('sliders-horizontal') + '</button></div>';
  const segs = (n, cur) => { let s = '<div class="segs" style="--c:' + T.c + '">'; for (let i = 0; i < n; i++) s += '<i class="' + (i < cur ? 'done' : i === cur ? 'cur' : '') + '"></i>'; return s + '</div>'; };
  const presence = () => st.live
    ? '<div class="ppill live">' + av('D', 'xs') + '<span class="live-dot"></span><div class="grow"><b>Deniz is here</b> · each card flips when you both pick</div></div>'
    : '<div class="ppill">' + av('D', 'xs') + '<div class="grow">' + (G.partner || '<b>Deniz finished</b> · answers stay sealed until you\u2019re done') + '</div>' + ico('lock', 'width:15px;height:15px;color:var(--violet-2)') + '</div>';
  const dots = (d) => '<span class="depthdots">' + [1, 2, 3].map((k) => '<i class="' + (k <= d ? 'on' : '') + '"></i>').join('') + '</span>';
  const areaTag = (p) => p.area ? '<span class="areatag">' + p.area + dots(p.depth || 1) + '</span>' : '';
  const foot = (ready, label, passOk) => '<div class="gfoot">' + (passOk === false ? '' : '<button class="btn btn-ghost" data-act="pass">Pass</button>') +
    '<button class="btn btn-primary btn-lg" data-act="next"' + (ready ? '' : ' disabled') + '>' + label + '</button></div>';
  const last = () => st.i >= N() - 1;

  function sheets() {
    return '<div class="sheet-bg"></div>' +
      '<div class="sheet" id="g-depth"><div class="grab"></div><div class="t-heading">How deep for this round?</div><p class="t-small mt1">Prompts never go deeper than the lower of your two choices. Changing it only affects prompts you haven\u2019t seen yet.</p>' +
      '<div class="lvl" data-single><button class="lvlb"><span class="dd"><i class="on"></i><i></i><i></i></span><div class="grow"><b>Light</b><span>Funny and everyday</span></div></button>' +
      '<button class="lvlb on"><span class="dd"><i class="on"></i><i class="on"></i><i></i></span><div class="grow"><b>Personal</b><span>Feelings, memories, what you notice</span></div></button>' +
      '<button class="lvlb"><span class="dd"><i class="on"></i><i class="on"></i><i class="on"></i></span><div class="grow"><b>Deep</b><span>Dreams, fears, hard things</span></div></button></div>' +
      '<div class="kind mt4">' + ico('users') + '<span>Together this round goes up to Personal. Neither of you sees the other\u2019s level.</span></div>' +
      '<button class="btn btn-primary btn-block mt5" data-sheet-close>Done</button></div>' +
      '<div class="sheet" id="g-discuss"><div class="grab"></div><div class="row gap2"><span class="tile" style="--c:var(--violet-2)">' + ico('message-circle-heart') + '</span><div><div class="t-heading">Tell me more</div><div class="t-cap">A thread for this one card, just you two</div></div></div>' +
      '<div class="quote mt4" id="dq" style="--c:' + T.c + '">' + (G.discussQuote || '') + '</div>' +
      '<div class="thread"><div class="bub her"><small>Deniz · 10:02</small>Okay I need the full story behind this one \ud83d\ude04</div><div class="bub me"><small>You · 10:05</small>Call later? It\u2019s a long one.</div></div>' +
      '<div class="input mt4"><input placeholder="Write to Deniz\u2026" aria-label="Message">' + ico('send', 'color:var(--rose)') + '</div>' +
      '<p class="t-cap mt2">Shows in Feed as \u201cDeniz replied about a card\u201d, never with the answer itself.</p></div>' +
      '<div class="sheet" id="g-leave"><div class="grab"></div><div class="t-heading">Leave for now?</div><p class="t-small mt2">Everything you answered is saved. Pick up where you left off from Explore, today or next week.</p><button class="btn btn-primary btn-block mt5" data-href="explore.html">Save and leave</button><button class="btn btn-ghost btn-block mt2" data-sheet-close>Keep playing</button></div>';
  }

  // ---------------------------------------------------------------------------
  // Intro
  // ---------------------------------------------------------------------------
  function intro() {
    const I = G.intro || {};
    const steps = T.steps.map((s, k) => '<div class="step"><div class="n">' + ico(s[0]) + '</div><div><b>' + (k + 1) + '. ' + s[1] + '</b><span>' + s[2] + '</span></div></div>').join('');
    const modes = T.live ? '<div class="modes mt3" data-single style="--c:' + T.c + '">' +
      '<button class="mode' + (st.live ? '' : ' on') + '" data-mode="async">' + ico('clock') + '<b>In your own time</b><span>Answer now. Deniz plays later, even days later.</span></button>' +
      '<button class="mode' + (st.live ? ' on' : '') + '" data-mode="live">' + ico('radio') + '<b>Live together</b><span>Deniz is here now. Each card flips as you both answer.</span></button></div>' : '';
    return '<div class="ihero" style="--c:' + T.c + '"><div class="orbit"></div><button class="icon-btn close" data-href="explore.html" aria-label="Close">' + ico('x') + '</button>' +
      '<div class="ty">' + T.name + (G.tier === 'prem' ? ' · Premium' : '') + '</div>' +
      '<div style="height:120px;display:grid;place-items:center">' + F.emblem(G.type, 'lg') + '</div>' +
      '<h1>' + G.deck + '</h1><p>' + (I.tagline || T.line) + '</p>' +
      '<div class="meta"><span class="pill">' + ico('clock') + T.min + ' min</span><span class="pill">' + ico('layers') + (G.drawn || T.n) + ' ' + (G.unit || 'prompts') + '</span><span class="pill">' + ico('gauge') + (G.depthLabel || 'Light') + '</span>' +
      (G.tier === 'prem' ? '<span class="pill premium">' + ico('crown') + 'Premium</span>' : '<span class="pill mint">Free</span>') + '</div></div>' +
      '<div class="pad"><div class="section-head" style="margin-top:12px"><div class="t-section">How it plays</div><span class="t-cap">' + (I.example || 'Quick example: ' + N() + ' of ' + (G.drawn || T.n)) + '</span></div>' +
      '<div class="steps" style="--c:' + T.c + '">' + steps + '</div>' +
      (I.preview ? '<div class="mt3">' + I.preview + '</div>' : '') +
      '<div class="kind mt4">' + ico(I.kindIcon || 'heart-handshake') + '<span>' + (I.kind || 'No winner and no scores per person. A different answer is just something new to learn.') + '</span></div>' +
      (T.live ? '<div class="section-head"><div class="t-section">How do you want to play?</div></div>' + modes : '') +
      '<button class="comfort mt3" data-sheet="g-depth"><span class="tile" style="--c:var(--rose)">' + ico('sliders-horizontal') + '</span><span class="lbl">Up to Personal<small>The lower of your two comfort levels</small></span>' + ico('chevron-right', 'color:var(--text-3)') + '</button>' +
      '<button class="btn btn-primary btn-lg btn-block mt5" data-go="play">' + ico('play') + (st.live ? 'Start together' : 'Start') + '</button>' +
      '<div class="saved">' + ico('bell') + (I.foot || 'Deniz gets one \u201cYour turn\u201d push when you finish.') + '</div>' +
      (G.introNote ? '<div class="row center mt3">' + G.introNote + '</div>' : '') + '<div style="height:20px"></div></div>';
  }

  // ---------------------------------------------------------------------------
  // Play
  // ---------------------------------------------------------------------------
  function play() {
    const i = st.i;
    const sub = R.sub ? R.sub(i) : T.name + ' · ' + (i + 1) + ' of ' + N();
    return gbar(sub, 'data-sheet="g-leave"') + segs(R.segs ? R.segs() : N(), R.segCur ? R.segCur() : i) + presence() + R.play(i) +
      (R.noFoot ? (R.passOnly ? '<div class="gfoot" style="justify-content:center"><button class="btn btn-ghost" data-act="pass">Pass this one</button></div>' : '') : foot(R.ready(i), R.label ? R.label(i) : last() ? 'Finish' : 'Next', R.passOk));
  }

  function setNextReady() { const b = $('[data-act="next"]', scr); if (b) b.disabled = !R.ready(st.i); }

  function advance() {
    if (R.next && R.next(st.i)) return;
    st.i++; st.ph = 'self';
    if (st.i >= N()) return finish();
    go('play');
  }
  function finish() {
    if (st.live && R.liveDone) return go(R.liveDone);
    if (st.live) { F.toast(dev, 'Deniz just finished too', 'sparkles'); return go('reveal'); }
    go('wait');
  }

  // ---------------------------------------------------------------------------
  // Waiting
  // ---------------------------------------------------------------------------
  function wait() {
    const W = G.wait || {};
    let cards = ''; for (let k = 0; k < Math.min(8, G.drawn || N()); k++) cards += '<i>' + ico('lock') + '</i>';
    return gbar('Waiting for Deniz') +
      '<div class="waitwrap" style="--c:' + T.c + '"><div class="orbit2"><div class="ring"></div><div class="ring r2"></div><div class="core">' + F.emblem(G.type) + '</div>' +
      '<div class="me">' + av('B', 'lg') + '</div><div class="her">' + av('D', 'lg') + '</div></div>' +
      '<div class="t-title mt4">' + (W.title || 'You\u2019re done!') + '</div><p class="t-body mt2">' + (W.text || 'Deniz has 5 to go. Your answers stay sealed until Deniz finishes, then you flip them together.') + '</p>' +
      '<div class="sealed-stack mt4">' + cards + '</div>' +
      '<div class="list mt5" style="width:100%;text-align:left"><div class="li"><span class="ic c-violet">' + ico('bell') + '</span><span class="lbl">We\u2019ll let you know<small>One push when Deniz finishes</small></span></div>' +
      '<button class="li" data-act="nudge" style="width:100%;text-align:left"><span class="ic c-rose">' + ico('hand-heart') + '</span><span class="lbl">Send Deniz a gentle nudge<small>Once a day per game, never automatic</small></span>' + ico('chevron-right', 'color:var(--text-3)') + '</button></div>' +
      '<a class="btn btn-tonal btn-block mt4" href="explore.html">Back to Explore</a>' +
      '<button class="demo-ctl" data-act="simulate">' + ico('fast-forward') + 'Mockup: Deniz finishes now</button></div>';
  }

  // ---------------------------------------------------------------------------
  // Reveal (card by card)
  // ---------------------------------------------------------------------------
  let CARDS = [];
  function reveal() {
    CARDS = R.cards();
    const k = st.rv, c = CARDS[k];
    let d = '<div class="rvdots" style="--c:' + T.c + '">'; CARDS.forEach((x, j) => { d += '<i class="' + (j === k ? 'on' : j < k && x.v === 'match' ? 'm' : '') + '"></i>'; }); d += '</div>';
    const back = '<span class="verdict ' + c.v + '">' + ico(c.v === 'match' ? 'heart' : c.v === 'close' ? 'sparkle' : c.v === 'fun' ? 'party-popper' : 'sparkles') + c.vt + '</span>' +
      '<div class="q">' + c.q + '</div>' + c.body +
      (c.hint ? '<div class="talk">' + ico('message-circle') + '<span>' + c.hint + '</span></div>' : '') +
      '<div class="react"><button aria-label="Love">' + ico('heart') + '</button><button aria-label="Haha">' + ico('laugh') + '</button><button aria-label="Aww">' + ico('smile') + '</button><button class="tell" data-tell="' + F.esc(c.q) + '">' + ico('message-circle-heart') + 'Tell me more</button></div>';
    return gbar('Reveal · ' + (k + 1) + ' of ' + CARDS.length) + d +
      (st.live ? '<div class="ppill live">' + av('D', 'xs') + '<span class="live-dot"></span><div class="grow"><b>Deniz is on this card too</b></div></div>' : '') +
      '<div class="rvwrap" style="--c:' + T.c + '"><div class="rv" id="rv"><div class="face front" data-flip><span class="av-pair">' + av('B') + av('D') + '</span><div class="q">' + (c.front || c.q) + '</div><div class="tap">' + ico('hand') + 'Tap to flip together</div></div>' +
      '<div class="face back">' + back + '</div></div></div>' +
      '<div class="gfoot"><button class="btn btn-ghost" data-act="results">Skip to results</button><button class="btn btn-primary btn-lg" data-act="rvnext">' + (k === CARDS.length - 1 ? 'See results' : 'Next card') + '</button></div>';
  }
  function sizeCard() {
    const rv = $('#rv', scr); if (!rv) return;
    const b = $('.back', rv);
    b.style.position = 'relative'; b.style.visibility = 'hidden';
    const h = b.scrollHeight; b.style.position = ''; b.style.visibility = '';
    rv.style.minHeight = Math.max(330, h) + 'px';
  }
  function flip() {
    const rv = $('#rv', scr); if (!rv || rv.classList.contains('flipped')) return;
    rv.classList.add('flipped');
    const c = CARDS[st.rv];
    setTimeout(() => {
      if (c.v === 'match') F.burst(rv, { kind: 'hearts', n: 26 });
      else if (c.v === 'fun') F.burst(rv, { kind: 'confetti', n: 30, colors: ['#F472B6', '#FBBF24', '#A78BFA', '#34D399', '#FFD0E6'] });
      else F.burst(rv, { kind: 'stars', n: 14, colors: ['#A78BFA', '#D6C8FF', '#FFFFFF'] });
      F.animate(rv);
    }, 380);
  }

  // ---------------------------------------------------------------------------
  // Results shell
  // ---------------------------------------------------------------------------
  function results() {
    const r = R.results();
    return '<div class="rhero" style="--c:' + T.c + '"><div class="row between" style="margin:-6px -10px 6px"><button class="icon-btn" data-href="explore.html" aria-label="Close">' + ico('x') + '</button>' +
      '<span class="pill">' + av('B', 'xs') + av('D', 'xs') + (st.live ? 'Played live' : 'Played across 2 days') + '</span><button class="icon-btn" data-toast="Shared to your Feed as a card. Answers stay inside the game." data-icon="share-2" aria-label="Share">' + ico('share-2') + '</button></div>' +
      '<div class="ey">' + T.name + ' · ' + G.deck + '</div><h1>' + r.title + '</h1><p>' + (r.sub || '') + '</p>' + (r.hero || '') + '</div>' +
      r.body +
      '<div class="rbtns"><button class="btn btn-primary btn-lg" ' + (G.againHref ? 'data-href="' + G.againHref + '"' : 'data-go="intro"') + '>' + ico('sparkles') + (G.again || 'Play again with fresh prompts') + '</button>' +
      '<div class="row2"><button class="btn btn-tonal" data-sheet="g-discuss">' + ico('message-circle') + 'Discuss</button><a class="btn btn-tonal" href="history.html">' + ico('history') + 'Our games</a></div></div>' +
      '<div class="saved">' + ico('circle-check') + 'Saved to Our games. You can open it any time.</div><div style="height:26px"></div>';
  }

  // ---------------------------------------------------------------------------
  // Events
  // ---------------------------------------------------------------------------
  function onClick(e) {
    const el = e.target.closest('[data-go],[data-act],[data-pick],[data-mode],[data-flip],[data-tell],[data-rank],[data-lv],[data-ap]');
    if (!el || !scr.contains(el) && !el.closest('.sheet')) return;
    if (el.dataset.go) return jump(el.dataset.go);
    if (el.dataset.mode) { st.live = el.dataset.mode === 'live'; const b = $('[data-go="play"]', scr); if (b) b.innerHTML = ico('play') + (st.live ? 'Start together' : 'Start'); F.icons(); return; }
    if (el.dataset.flip !== undefined) return flip();
    if (el.dataset.tell !== undefined) { $('#dq').textContent = el.dataset.tell; F.openSheet(dev, 'g-discuss'); return; }
    if (el.dataset.pick !== undefined) { R.pick(el); return; }
    if (R.click && R.click(el)) return;
    const a = el.dataset.act;
    if (a === 'next') return advance();
    if (a === 'pass') {
      st.pass[st.i] = true; delete st.a[st.i];
      F.toast(dev, 'Passed. Deniz only sees \u201cpassed\u201d on this card.', 'skip-forward');
      return setTimeout(() => { st.i++; st.ph = 'self'; if (st.i >= N()) finish(); else go('play'); }, 250);
    }
    if (a === 'nudge') { el.style.opacity = .5; el.disabled = true; return F.toast(dev, 'Nudge sent. Deniz gets a gentle push.', 'hand-heart'); }
    if (a === 'simulate') return R.simulate ? R.simulate() : go('reveal');
    if (a === 'rvnext') { if (st.rv < CARDS.length - 1) { st.rv++; go('reveal'); } else go('results'); return; }
    if (a === 'results') return go('results');
  }
  function onInput(e) { if (R.input) R.input(e.target); }

  // ---------------------------------------------------------------------------
  // Helpers for renderers
  // ---------------------------------------------------------------------------
  function pickOne(el, key) {
    [...el.parentElement.children].forEach((c) => c.classList.remove('on')); el.classList.add('on');
    return el.dataset.pick;
  }
  const label = (p, k) => { const o = (p.opts || []).find((x) => x[0] === k); return o ? o[1] : k; };
  const hearts = (n) => '<span style="color:var(--rose);letter-spacing:1px">' + '\u2665'.repeat(n) + '</span><span style="color:rgba(255,255,255,.18);letter-spacing:1px">' + '\u2665'.repeat(5 - n) + '</span>';
  const cmp = (p, a, b) => p.kind === 'scale' ? (a === b ? 'match' : Math.abs(a - b) <= 1 ? 'close' : 'new') : (a === b ? 'match' : 'new');
  const ansBox = (who, v, hit, extra) => '<div class="ans' + (hit ? ' hit' : '') + '"><div class="who2">' + who + '</div><div class="v">' + v + '</div>' + (extra || '') + '</div>';

  // ---------------------------------------------------------------------------
  // Renderers
  // ---------------------------------------------------------------------------
  const RENDER = {};

  // ---- Know Me -------------------------------------------------------------
  RENDER.know = {
    sub: (i) => 'Know Me · ' + (i + 1) + ' of ' + N() + ' · ' + (st.ph === 'self' ? 'your answer' : 'your guess'),
    play(i) {
      const p = G.prompts[i], a = st.a[i] || {}, ph = st.ph, v = a[ph], col = ph === 'self' ? T.c : '#FF9BBE';
      let opts;
      if (p.kind === 'scale') {
        opts = '<div class="hscale">' + [1, 2, 3, 4, 5].map((n) => '<button data-pick="' + n + '" class="' + (v && n <= v ? 'on' : '') + '" aria-label="' + n + ' of 5">' + ico('heart') + '</button>').join('') + '</div><div class="hends"><span>' + p.ends[0] + '</span><span>' + p.ends[1] + '</span></div>';
      } else {
        opts = '<div class="picks">' + p.opts.map((o) => '<button class="tp' + (v === o[0] ? ' on' : '') + '" style="--c:' + col + '" data-pick="' + o[0] + '"><span class="ic">' + ico(o[2]) + '</span>' + o[1] + '</button>').join('') + '</div>';
      }
      return '<div class="pcwrap"><div class="pcard' + (ph === 'guess' ? ' guess' : '') + '" style="--c:' + T.c + '"><div class="who">' + (ph === 'self' ? av('B', 'xs') + 'About you' : av('D', 'xs') + 'Guess Deniz') + areaTag(p) + '</div>' +
        '<div class="q">' + (ph === 'self' ? p.self : p.guess) + '</div>' + (ph === 'guess' ? '<div class="hint">What did Deniz pick? A miss is just something new.</div>' : '') + '</div></div>' + opts;
    },
    ready: (i) => !!(st.a[i] || {})[st.ph],
    label: (i) => st.ph === 'self' ? 'Now guess Deniz' : last() ? 'Finish' : 'Next',
    pick(el) {
      const i = st.i, a = st.a[i] = st.a[i] || {};
      let v = el.dataset.pick; if (G.prompts[i].kind === 'scale') v = +v;
      a[st.ph] = v;
      if (G.prompts[i].kind === 'scale') [...el.parentElement.children].forEach((b, k) => b.classList.toggle('on', k < v)); else pickOne(el);
      setNextReady();
    },
    next(i) { if (st.ph === 'self') { st.ph = 'guess'; go('play'); return true; } return false; },
    cards() {
      return G.prompts.map((p, i) => ({ p, i })).filter((x) => !st.pass[x.i]).map(({ p, i }) => {
        const a = st.a[i], f = (v) => p.kind === 'scale' ? hearts(v) : label(p, v);
        const v1 = cmp(p, p.d.self, a.guess), v2 = cmp(p, a.self, p.d.guess);
        const both = v1 === 'match' && v2 === 'match', any = [v1, v2].some((x) => x !== 'new');
        return { v: both || v1 === 'match' || v2 === 'match' ? 'match' : any ? 'close' : 'new',
          vt: both ? 'In sync both ways' : (v1 === 'match' || v2 === 'match') ? 'In sync' : any ? 'So close' : 'Now you know', q: p.short || p.self, front: p.self,
          body: '<div class="t-eyebrow mt3" style="color:#FFB3CC">Deniz</div><div class="pair" style="margin-top:6px">' + ansBox(av('D', 'xs') + 'DENIZ PICKED', f(p.d.self)) + ansBox(av('B', 'xs') + 'YOU GUESSED', f(a.guess), v1 !== 'new', v1 === 'close' ? '<div class="t-cap mt1">One step away</div>' : '') + '</div>' +
            '<div class="t-eyebrow mt3" style="color:#D6C8FF">You</div><div class="pair" style="margin-top:6px">' + ansBox(av('B', 'xs') + 'YOU PICKED', f(a.self)) + ansBox(av('D', 'xs') + 'DENIZ GUESSED', f(p.d.guess), v2 !== 'new') + '</div>',
          hint: p.hint };
      });
    },
    tally() {
      let sync = 0, tot = 0; const learned = [], areas = {};
      G.prompts.forEach((p, i) => {
        if (st.pass[i]) return; const a = st.a[i];
        const v1 = cmp(p, p.d.self, a.guess), v2 = cmp(p, a.self, p.d.guess);
        tot += 2; const s = (v1 !== 'new') + (v2 !== 'new'); sync += s;
        areas[p.area] = areas[p.area] || [0, 0]; areas[p.area][0] += s; areas[p.area][1] += 2;
        if (v1 === 'new') learned.push({ who: 'D', t: p.learn.replace('{v}', p.kind === 'scale' ? p.d.self + ' of 5' : label(p, p.d.self).toLowerCase()), q: p.self });
        if (v2 === 'new') learned.push({ who: 'B', t: p.learnMe.replace('{v}', p.kind === 'scale' ? a.self + ' of 5' : label(p, a.self).toLowerCase()), q: p.self });
      });
      return { sync, tot, learned, areas };
    },
    results() {
      const t = this.tally(), mine = t.learned.filter((x) => x.who === 'D'), hers = t.learned.filter((x) => x.who === 'B');
      const bars = Object.keys(t.areas).map((k) => '<div class="brow"><div class="lb">' + k + '<span>' + t.areas[k][0] + ' of ' + t.areas[k][1] + '</span></div><div class="btrack"><i data-w="' + Math.round(t.areas[k][0] / t.areas[k][1] * 100) + '" style="background:linear-gradient(90deg,#8B5CF6,#E8457A)"></i></div></div>').join('');
      return { title: 'In sync on ' + t.sync + ' of ' + t.tot + ' guesses', sub: t.learned.length ? 'And ' + t.learned.length + ' new thing' + (t.learned.length > 1 ? 's' : '') + ' learned. That\u2019s the point.' : 'You know each other well. Next round digs a little deeper.',
        hero: F.ring(t.sync / t.tot, '<span data-count="' + t.sync + '">0</span>', 'of ' + t.tot + ' guesses', true),
        body: (mine.length ? '<div class="rsec"><h3>' + ico('sparkles', 'color:var(--violet-2)') + 'New about Deniz<span class="ct">' + mine.length + '</span></h3><div class="sub">Saved to What we\u2019ve learned</div><div class="learn">' +
          mine.map((x) => '<div class="lc"><div class="a">' + ico('sparkles', 'width:13px;height:13px') + 'NOW YOU KNOW</div><div class="t">' + x.t + '</div><button class="btn btn-sm btn-violet" data-tell="' + F.esc(x.q) + '">' + ico('message-circle-heart') + 'Tell me more</button></div>').join('') + '</div></div>' : '') +
          (hers.length ? '<div class="rsec"><h3>' + ico('sparkles', 'color:#FF9BBE') + 'Deniz learned about you<span class="ct">' + hers.length + '</span></h3><div class="learn">' +
          hers.map((x) => '<div class="lc" style="background:linear-gradient(160deg,rgba(232,69,122,.18),var(--card) 70%);border-color:var(--rose-line)"><div class="a" style="color:#FF9BBE">' + ico('sparkles', 'width:13px;height:13px') + 'DENIZ NOW KNOWS</div><div class="t">' + x.t + '</div></div>').join('') + '</div></div>' : '') +
          '<div class="rsec"><h3>' + ico('chart-no-axes-column', 'color:var(--rose)') + 'In sync by area</h3><div class="sub">Builds up across rounds. Never shown per person.</div><div class="bars">' + bars + '</div></div>' };
    }
  };

  // ---- This or That --------------------------------------------------------
  RENDER.tot = {
    noFoot: true, passOnly: true,
    play(i) {
      const p = G.prompts[i], v = st.a[i];
      const side = (k) => { const o = p[k]; const cls = v ? (v === k ? ' on' : ' off') : ''; return '<button class="totb ' + k + cls + '" data-pick="' + k + '"><span class="ic">' + ico(o[1], 'width:24px;height:24px') + '</span>' + o[0] + '<span class="mark"></span></button>'; };
      return '<div class="pcwrap" style="margin-top:12px"><div class="row between"><div class="t-eyebrow" style="color:var(--g-tot)">Pick one</div>' + areaTag(p) + '</div></div>' +
        '<div class="tot" style="position:relative">' + side('a') + '<div class="or">or</div>' + side('b') +
        (st.live && !v ? '<svg class="timer" viewBox="0 0 34 34"><circle class="bg" cx="17" cy="17" r="15"/><circle class="fg" cx="17" cy="17" r="15"/></svg>' : '') + '</div>' +
        (st.live ? '<p class="t-cap" style="text-align:center;margin-top:10px">Live: a 5-second ring. No pick in time counts as a pass.</p>' : '<p class="t-cap" style="text-align:center;margin-top:10px">Tap fast. Your first instinct is the fun one.</p>');
    },
    ready: (i) => !!st.a[i],
    pick(el) {
      const i = st.i; if (st.a[i]) return;
      const k = st.a[i] = el.dataset.pick, p = G.prompts[i];
      scr.querySelectorAll('.totb').forEach((b) => { b.classList.toggle('on', b.dataset.pick === k); b.classList.toggle('off', b.dataset.pick !== k); });
      if (st.live) {
        setTimeout(() => {
          const mk = (b, k2) => { $('.mark', b).innerHTML += av(k2, 'xs'); };
          mk($('.totb.' + k, scr), 'B'); mk($('.totb.' + p.d, scr), 'D');
          $('.totb.' + p.d, scr).classList.remove('off');
          const same = p.d === k, box = $('.tot', scr);
          box.insertAdjacentHTML('beforeend', '<div class="flash"><span>' + (same ? 'Same pick!' : 'Tiny debate!') + '</span></div>');
          F.burst(box, same ? { kind: 'hearts', n: 18 } : { kind: 'confetti', n: 16 });
          setTimeout(advance, 1350);
        }, 450);
      } else setTimeout(advance, 380);
    },
    liveDone: 'results',
    cards() {
      return G.prompts.map((p, i) => ({ p, i })).filter((x) => !st.pass[x.i]).map(({ p, i }) => {
        const me = st.a[i], same = me === p.d;
        const box = (k) => { const w = []; if (me === k) w.push('B'); if (p.d === k) w.push('D'); return ansBox(w.length ? w.map((x) => av(x, 'xs')).join('') + (w.length === 2 ? 'BOTH' : w[0] === 'B' ? 'YOU' : 'DENIZ') : '<span style="opacity:.6">NOBODY</span>', p[k][0], w.length === 2); };
        return { v: same ? 'match' : 'fun', vt: same ? 'Same pick' : 'Tiny debate', q: p.a[0] + ' or ' + p.b[0] + '?', body: '<div class="pair">' + box('a') + box('b') + '</div>', hint: same ? null : p.hint };
      });
    },
    results() {
      const list = G.prompts.map((p, i) => ({ p, i, me: st.a[i] })).filter((x) => !st.pass[x.i] && x.me);
      const same = list.filter((x) => x.me === x.p.d), deb = list.filter((x) => x.me !== x.p.d);
      return { title: 'Same pick on ' + same.length + ' of ' + list.length, sub: deb.length + ' tiny debate' + (deb.length === 1 ? '' : 's') + ' to settle over dinner.',
        hero: F.ring(same.length / Math.max(1, list.length), '<span data-count="' + same.length + '">0</span>', 'of ' + list.length + ' the same', true),
        body: '<div class="rsec"><h3>' + ico('swords', 'color:var(--g-tot)') + 'Your tiny debates<span class="ct">' + deb.length + '</span></h3><div class="sub">What makes you two you</div><div class="bars">' +
          deb.map((x, j) => { const mine = x.p[x.me][0], hers = x.p[x.p.d][0]; return '<div><div class="split"><i data-w="50" data-delay="' + (200 + j * 150) + '" style="background:rgba(139,92,246,.35);color:#E9E2FF">' + av('B', 'xs') + '&nbsp;' + mine + '</i><i data-w="50" data-delay="' + (300 + j * 150) + '" style="background:rgba(232,69,122,.3);color:#FFD6E5;justify-content:flex-end">' + hers + '&nbsp;' + av('D', 'xs') + '</i></div></div>'; }).join('') + '</div></div>' +
          '<div class="rsec"><h3>' + ico('heart', 'color:var(--rose)') + 'You both picked</h3><div class="chipset">' + same.map((x, j) => '<span class="tchip" style="animation-delay:' + (j * 0.08) + 's">' + ico(x.p[x.me][1], 'width:16px;height:16px;color:var(--g-tot);margin-left:4px') + x.p[x.me][0] + '</span>').join('') + '</div></div>' };
    }
  };

  // ---- Who's More Likely ---------------------------------------------------
  RENDER.who = {
    noFoot: true, passOnly: true,
    play(i) {
      const p = G.prompts[i], v = st.a[i];
      const b = (k, inner, l) => '<button class="whob' + (v === k ? ' on' : '') + '" data-pick="' + k + '">' + inner + l + '</button>';
      return '<div class="pcwrap"><div class="pcard" style="--c:' + T.c + ';text-align:center"><div class="who" style="justify-content:center">Who\u2019s more likely' + '</div><div class="q" style="font-size:24px">' + p.q + '</div></div></div>' +
        '<div class="whos">' + b('B', av('B', 'lg'), 'Me') + b('D', av('D', 'lg'), 'Deniz') + b('both', '<span class="both-av">' + av('B') + av('D') + '</span>', 'Both of us') + '</div>' +
        '<p class="t-cap" style="text-align:center;margin-top:14px">Tap one. It\u2019s affectionate, promise.</p>';
    },
    ready: (i) => !!st.a[i],
    pick(el) { if (st.a[st.i]) return; st.a[st.i] = pickOne(el); F.burst(el, { kind: 'stars', n: 8, colors: ['#F472B6', '#FBCFE8'] }); setTimeout(advance, 520); },
    verdict(me, d) {
      if (me === d) return { v: 'match', vt: d === 'both' ? 'You agree: both of you!' : d === 'D' ? 'You agree: it\u2019s Deniz!' : 'You agree: it\u2019s you!' };
      if (me === 'B' && d === 'D') return { v: 'fun', vt: 'You both said ME!' };
      if (me === 'D' && d === 'B') return { v: 'fun', vt: 'You pointed at each other' };
      return { v: 'new', vt: 'Up for debate' };
    },
    cards() {
      const nm = (k) => k === 'B' ? av('B', 'xs') + 'You' : k === 'D' ? av('D', 'xs') + 'Deniz' : '<span class="av-pair">' + av('B', 'xs') + av('D', 'xs') + '</span>Both';
      return G.prompts.map((p, i) => ({ p, i })).filter((x) => !st.pass[x.i]).map(({ p, i }) => {
        const me = st.a[i], vd = this.verdict(me, p.d);
        return Object.assign(vd, { q: 'Who\u2019s more likely ' + p.q, front: 'Who\u2019s more likely<br>' + p.q, body: '<div class="pair">' + ansBox('YOU SAID', nm(me), vd.v === 'match') + ansBox('DENIZ SAID', nm(p.d), vd.v === 'match') + '</div>', hint: p.hint });
      });
    },
    results() {
      const L = G.prompts.map((p, i) => ({ p, i, me: st.a[i] })).filter((x) => !st.pass[x.i] && x.me);
      const ag = L.filter((x) => x.me === x.p.d), me = L.filter((x) => x.me === 'B' && x.p.d === 'D'), deb = L.filter((x) => x.me !== x.p.d && !(x.me === 'B' && x.p.d === 'D'));
      const grp = (k) => ag.filter((x) => x.p.d === k);
      const chips = (arr, k) => arr.map((x, j) => '<span class="tchip" style="animation-delay:' + (j * 0.1) + 's">' + (k ? av(k, 'xs') : '<span class="av-pair">' + av('B', 'xs') + av('D', 'xs') + '</span>') + x.p.q + '</span>').join('');
      return { title: 'You agree on ' + ag.length + ' of ' + L.length, sub: me.length ? 'And ' + me.length + ' \u201cyou both said ME\u201d moment' + (me.length > 1 ? 's' : '') + '.' : 'A fond little portrait of you two.',
        hero: F.ring(ag.length / Math.max(1, L.length), '<span data-count="' + ag.length + '">0</span>', 'of ' + L.length + ' agreed', true),
        body: '<div class="rsec"><h3>' + ico('heart', 'color:var(--g-who)') + 'Your fond portrait</h3><div class="sub">What you agree on</div>' +
          (grp('D').length ? '<div class="t-eyebrow mt4">Deniz is most likely\u2026</div><div class="chipset">' + chips(grp('D'), 'D') + '</div>' : '') +
          (grp('B').length ? '<div class="t-eyebrow mt4">You\u2019re most likely\u2026</div><div class="chipset">' + chips(grp('B'), 'B') + '</div>' : '') +
          (grp('both').length ? '<div class="t-eyebrow mt4">Both of you\u2026</div><div class="chipset">' + chips(grp('both')) + '</div>' : '') + '</div>' +
          (me.length ? '<div class="rsec"><h3>' + ico('party-popper', 'color:var(--amber)') + 'You both said ME</h3><div class="chipset">' + chips(me) + '</div></div>' : '') +
          (deb.length ? '<div class="rsec"><h3>' + ico('utensils', 'color:var(--text-2)') + 'Argue about it over dinner</h3><div class="chipset">' + deb.map((x, j) => '<span class="tchip" style="animation-delay:' + (j * 0.1) + 's">' + av(x.me === 'both' ? 'B' : x.me, 'xs') + 'vs' + av(x.p.d === 'both' ? 'D' : x.p.d, 'xs') + x.p.q + '</span>').join('') + '</div></div>' : '') };
    }
  };

  // ---- Deep Talk Ladder ----------------------------------------------------
  RENDER.deep = {
    segs: () => N(),
    sub: (i) => 'Rung ' + (i + 1) + ' of ' + N() + ' · ' + G.prompts[i].rung,
    play(i) {
      const p = G.prompts[i], sub = st.sub[i] || 'compose', dAns = p.d || (st.extra.unlocked ? p.dLater : null);
      const lad = '<div class="ladder">' + G.prompts.map((x, k) => '<div class="' + (k === i ? 'on' : k < i ? 'done' : '') + '">' + x.rung.toUpperCase() + '</div>').join('') + '</div>';
      const card = '<div class="pcwrap"><div class="pcard" style="--c:' + T.c + '"><div class="who">' + ico('footprints', 'width:14px;height:14px') + p.rung + areaTag(p) + '</div><div class="q">' + p.q + '</div>' +
        (sub === 'compose' ? '<div class="hint">' + (p.d ? '<span style="color:#FFB3CC">' + av('D', 'xs') + ' Deniz has answered.</span> You\u2019ll see it after you share yours.' : 'Deniz hasn\u2019t answered this one yet.') + '</div>' : '') + '</div></div>';
      if (sub === 'compose') {
        return lad + card + '<div class="compose"><textarea class="textarea" id="dt" maxlength="500" placeholder="Write as much or as little as you like\u2026">' + F.esc(st.a[i] || '') + '</textarea>' +
          '<div class="row between"><span class="pill" style="opacity:.6">' + ico('mic') + 'Voice note · later</span><span id="cnt">' + (st.a[i] || '').length + ' / 500</span></div></div>';
      }
      return lad + card + '<div class="bubbles"><div class="bub me"><small>You</small>' + F.esc(st.a[i]) + '</div>' +
        (dAns ? '<div class="bub her"><small>Deniz</small>' + dAns + '</div><div class="react" style="padding:0 0 0;margin-top:4px"><button aria-label="Love">' + ico('heart') + '</button><button aria-label="Aww">' + ico('smile') + '</button><button class="tell" data-tell="' + F.esc(p.q) + '">' + ico('message-circle-heart') + 'Tell me more</button></div>'
          : '<div class="bub her sealed">' + ico('lock') + 'Deniz hasn\u2019t answered yet. This opens the moment Deniz does.</div>') + '</div>';
    },
    ready(i) { return (st.sub[i] || 'compose') === 'compose' ? ((st.a[i] || '').trim().length > 0) : true; },
    label(i) {
      const s = st.sub[i] || 'compose';
      if (s === 'compose') return G.prompts[i].d ? 'Share and open' : 'Share';
      if (!G.prompts[i].d && !st.extra.unlocked) return 'Finish for now';
      return last() ? 'See your ladder' : 'Next rung';
    },
    passOk: true,
    input(t) { if (t.id === 'dt') { st.a[st.i] = t.value; const c = $('#cnt', scr); if (c) c.textContent = t.value.length + ' / 500'; setNextReady(); } },
    def: (i) => G.prompts[i].def,
    next(i) {
      if ((st.sub[i] || 'compose') === 'compose') { st.sub[i] = 'open'; go('play'); if (G.prompts[i].d) setTimeout(() => F.burst($('.bub.her', scr) || scr, { kind: 'hearts', n: 14 }), 700); return true; }
      if (!G.prompts[i].d && !st.extra.unlocked) { go('wait'); return true; }
      if (last()) { go('results'); return true; }
      return false;
    },
    after(v) { if (v === 'play') { const t = $('#dt', scr); if (t && !t.value) { t.value = ''; } } },
    simulate() { st.extra.unlocked = true; go('reveal'); },
    revealView() {
      const i = N() - 1, p = G.prompts[i];
      st.sub[i] = 'open'; if (!st.a[i]) st.a[i] = p.def;
      return gbar('Rung 3 just opened') + '<div class="segs" style="--c:' + T.c + '">' + G.prompts.map(() => '<i class="done"></i>').join('') + '</div>' +
        '<div class="ppill">' + av('D', 'xs') + '<div class="grow"><b>Deniz answered the deep one</b> · 2 minutes ago</div></div>' +
        '<div class="pcwrap"><div class="pcard" style="--c:' + T.c + '"><div class="who">' + ico('footprints', 'width:14px;height:14px') + 'Deep' + areaTag(p) + '</div><div class="q">' + p.q + '</div></div></div>' +
        '<div class="bubbles"><div class="bub me"><small>You</small>' + F.esc(st.a[i]) + '</div><div class="bub her"><small>Deniz</small>' + p.dLater + '</div>' +
        '<div class="react" style="margin-top:4px"><button aria-label="Love">' + ico('heart') + '</button><button aria-label="Aww">' + ico('smile') + '</button><button class="tell" data-tell="' + F.esc(p.q) + '">' + ico('message-circle-heart') + 'Tell me more</button></div></div>' +
        '<div class="talk" style="margin:14px 20px 0">' + ico('message-circle') + '<span>' + p.hint + '</span></div>' +
        '<div class="gfoot"><button class="btn btn-primary btn-lg" data-act="results">See your ladder</button></div>';
    },
    after2: null,
    results() {
      const ex = G.prompts.map((p, i) => '<div class="card mt3" style="padding:14px;border-color:' + (i === 2 ? 'var(--rose-line)' : 'var(--line)') + '"><div class="row gap2"><span class="pill rose" style="height:24px;font-size:11px">' + p.rung + '</span><span class="t-cap">' + p.area + '</span></div>' +
        '<div class="t-label mt2" style="font-size:14px;line-height:1.4">' + p.q + '</div><div class="bubbles" style="margin:10px 0 0"><div class="bub me" style="font-size:13px;padding:9px 12px">' + F.esc(String(st.a[i] || p.def).slice(0, 90)) + (String(st.a[i] || p.def).length > 90 ? '\u2026' : '') + '</div><div class="bub her" style="font-size:13px;padding:9px 12px;animation-delay:.1s">' + String(p.d || p.dLater).slice(0, 90) + '\u2026</div></div></div>').join('');
      return { title: 'You climbed all three rungs', sub: '6 answers, 3 reactions, 1 thread to keep talking.',
        hero: '<div style="display:flex;justify-content:center;margin-top:18px">' + F.emblem('deep', 'lg') + '</div><div style="height:40px"></div>',
        body: '<div class="rsec"><h3>' + ico('phone-call', 'color:var(--rose)') + 'Take one to a call</h3><div class="card rose mt3"><div class="t-label" style="line-height:1.4">\u201c' + G.prompts[2].q + '\u201d</div><div class="t-cap mt2">You both wrote a lot here. It might be good to talk it through out loud.</div>' +
          '<div class="row gap2 mt3"><button class="btn btn-soft btn-sm" data-toast="Added to your next call in Calendar" data-icon="calendar-heart">' + ico('calendar-heart') + 'Add to our next call</button></div></div></div>' +
          '<div class="rsec"><h3>' + ico('footprints', 'color:var(--rose)') + 'Your ladder</h3><div class="sub">Saved. Only you two can read it, and each of you can delete your own answers.</div>' + ex + '</div>' };
    }
  };

  // ---- Same Page -----------------------------------------------------------
  RENDER.same = {
    play(i) {
      const p = G.prompts[i], v = st.a[i];
      const card = '<div class="pcwrap"><div class="pcard" style="--c:' + T.c + '"><div class="who">' + ico(p.kind === 'rank' ? 'list-ordered' : 'sliders-horizontal', 'width:14px;height:14px') + (p.kind === 'rank' ? 'Pick your top 3' : 'Place yourself') + areaTag(p) + '</div><div class="q">' + p.q + '</div></div></div>';
      if (p.kind === 'rank') {
        const r = v || [];
        return card + '<div class="rank">' + p.opts.map((o) => { const n = r.indexOf(o[0]); return '<button class="rk' + (n >= 0 ? ' on' : '') + '" data-rank="' + o[0] + '"><span class="n">' + (n >= 0 ? n + 1 : '') + '</span>' + ico(o[2], 'color:var(--g-same)') + '<span class="grow">' + o[1] + '</span></button>'; }).join('') + '</div><p class="t-cap" style="text-align:center;margin-top:10px">Tap in order. Tap again to undo.</p>';
      }
      const val = v == null ? 50 : v;
      return card + '<div class="linepick"><div class="lends"><span>' + p.l + '</span><span>' + p.r + '</span></div><div class="ltrack"><input type="range" min="0" max="100" value="' + val + '" id="lr" aria-label="Where you are">' +
        '<span class="dot me" id="ldot" style="left:' + val + '%"></span></div><div class="ticks"><i></i><i></i><i></i><i></i><i></i></div>' +
        '<p class="t-cap mt3" style="text-align:center">' + (v == null ? 'Drag the dot to where you are' : 'Nice. You can still move it.') + '</p></div>';
    },
    ready(i) { const p = G.prompts[i], v = st.a[i]; return p.kind === 'rank' ? !!(v && v.length === 3) : v != null; },
    input(t) { if (t.id === 'lr') { st.a[st.i] = +t.value; $('#ldot', scr).style.transition = 'none'; $('#ldot', scr).style.left = t.value + '%'; setNextReady(); } },
    click(el) {
      if (el.dataset.rank === undefined) return false;
      const r = st.a[st.i] = st.a[st.i] || [], k = el.dataset.rank, n = r.indexOf(k);
      if (n >= 0) r.splice(n, 1); else if (r.length < 3) r.push(k);
      scr.querySelectorAll('.rk').forEach((b) => { const m = r.indexOf(b.dataset.rank); b.classList.toggle('on', m >= 0); $('.n', b).textContent = m >= 0 ? m + 1 : ''; });
      setNextReady(); return true;
    },
    pick() {},
    lineBox(p, me, d, anim) {
      const lo = Math.min(me, d), hi = Math.max(me, d);
      return '<div class="linepick" style="margin:14px 0 0;padding:16px 14px"><div class="lends" style="font-size:12px"><span>' + p.l + '</span><span>' + p.r + '</span></div><div class="ltrack">' +
        '<span class="gap" style="left:50%;width:0" ' + (anim ? 'data-left="' + lo + '" data-w="' + (hi - lo) + '"' : '') + '></span>' +
        '<span class="dot me" style="left:50%" data-left="' + me + '"></span><span class="dot d" style="left:50%" data-left="' + d + '" data-delay="300"></span></div>' +
        '<div class="row between mt2 t-cap"><span>' + av('B', 'xs') + ' You</span><span>Deniz ' + av('D', 'xs') + '</span></div></div>';
    },
    verdict(p, me) {
      if (p.kind === 'rank') { const s = me.filter((k) => p.d.indexOf(k) >= 0).length; return s >= 2 ? ['match', s + ' of 3 shared'] : s === 1 ? ['close', '1 shared pick'] : ['new', 'Different dreams']; }
      const g = Math.abs(me - p.d); return g <= 15 ? ['match', 'Close together'] : g <= 35 ? ['close', 'Near each other'] : ['new', 'Worth a chat'];
    },
    rankBox(p, me) {
      const li = (arr, k) => arr.map((x, n) => { const sh = (k === 'B' ? p.d : me).indexOf(x) >= 0; const o = p.opts.find((y) => y[0] === x); return '<div class="rk' + (sh ? ' on' : '') + '" style="min-height:44px;font-size:13px;padding:8px 10px"><span class="n">' + (n + 1) + '</span>' + o[1] + '</div>'; }).join('');
      return '<div class="pair"><div><div class="who2" style="font-size:11px;font-weight:800;color:var(--text-3);margin-bottom:6px">' + av('B', 'xs') + ' YOU</div><div class="rank" style="margin:0">' + li(me, 'B') + '</div></div>' +
        '<div><div class="who2" style="font-size:11px;font-weight:800;color:var(--text-3);margin-bottom:6px">' + av('D', 'xs') + ' DENIZ</div><div class="rank" style="margin:0">' + li(p.d, 'D') + '</div></div></div>';
    },
    cards() {
      return G.prompts.map((p, i) => ({ p, i })).filter((x) => !st.pass[x.i]).map(({ p, i }) => {
        const me = st.a[i], vd = this.verdict(p, me);
        return { v: vd[0], vt: vd[1], q: p.q, body: p.kind === 'rank' ? this.rankBox(p, me) : this.lineBox(p, me, p.d, true), hint: vd[0] === 'new' || vd[0] === 'close' ? p.hint : null };
      });
    },
    results() {
      const L = G.prompts.map((p, i) => ({ p, i, me: st.a[i] })).filter((x) => !st.pass[x.i] && x.me != null);
      const scored = L.map((x) => Object.assign(x, { vd: this.verdict(x.p, x.me), gap: x.p.kind === 'rank' ? 100 - 33 * x.me.filter((k) => x.p.d.indexOf(k) >= 0).length : Math.abs(x.me - x.p.d) }));
      const al = scored.filter((x) => x.vd[0] !== 'new'), big = scored.slice().sort((a, b) => b.gap - a.gap)[0];
      const map = '<div class="card" style="margin-top:16px;text-align:left;padding:14px">' + L.filter((x) => x.p.kind !== 'rank').map((x) => '<div class="t-cap" style="margin-top:6px">' + x.p.short + '</div>' +
        '<div class="ltrack" style="height:26px;margin-top:2px"><span class="dot me" style="left:50%;top:1px;width:20px;height:20px;margin-left:-10px" data-left="' + x.me + '"></span><span class="dot d" style="left:50%;top:1px;width:20px;height:20px;margin-left:-10px" data-left="' + x.p.d + '" data-delay="350"></span></div>').join('') + '</div>';
      return { title: 'Aligned on ' + al.length + ' of ' + L.length, sub: 'Where you meet first. Then the one gap worth a chat.', hero: map,
        body: '<div class="rsec"><h3>' + ico('git-merge', 'color:var(--g-same)') + 'Where you\u2019re aligned<span class="ct">' + al.length + '</span></h3><div class="chipset">' +
          al.map((x, j) => '<span class="tchip" style="animation-delay:' + j * 0.1 + 's">' + ico('check', 'width:15px;height:15px;color:var(--g-same);margin-left:4px') + x.p.short + '</span>').join('') + '</div></div>' +
          (big && big.vd[0] === 'new' ? '<div class="rsec"><h3>' + ico('message-circle', 'color:var(--amber)') + 'Worth a chat</h3><div class="card mt3" style="border-color:rgba(251,191,36,.35)"><div class="t-label">' + big.p.q + '</div>' +
            (big.p.kind === 'rank' ? '' : this.lineBox(big.p, big.me, big.p.d, true)) + '<div class="talk">' + ico('lightbulb') + '<span>' + big.p.hint + '</span></div><button class="btn btn-soft btn-sm mt3" data-tell="' + F.esc(big.p.q) + '">' + ico('message-circle-heart') + 'Talk about it</button></div></div>' : '') +
          '<div class="rsec"><div class="kind">' + ico('info') + '<span>No compatibility percentage, on purpose. Two dots apart are a conversation, not a score.</span></div></div>' };
    }
  };

  // ---- Wish List -----------------------------------------------------------
  RENDER.wish = {
    noFoot: true,
    sub: (i) => 'Wish ' + (Math.min(i, N() - 1) + 1) + ' of ' + N(),
    play(i) {
      let cards = '';
      for (let k = N() - 1; k >= i; k--) { const p = G.prompts[k]; cards += '<div class="sw" data-k="' + k + '"><span class="big">' + ico(p.i) + '</span><div class="w">' + p.w + '</div><div class="c2">' + p.area + '</div></div>'; }
      return '<div class="swipe" id="sw">' + cards + '</div><div class="cbtns"><button class="cb no" data-pick="no">' + ico('x') + 'Not for me</button><button class="cb maybe" data-pick="maybe">' + ico('circle-help') + 'Maybe</button><button class="cb yes" data-pick="yes">' + ico('heart') + 'Yes</button></div>' +
        '<div class="reassure">' + ico('shield-check') + 'Only wishes you both say yes to are ever shown</div>';
    },
    ready: () => true,
    pick(el) {
      const k = el.dataset.pick, top = $('#sw .sw:last-child', scr); if (!top || st.busy) return;
      st.busy = true; st.a[st.i] = k; top.classList.add('out-' + k);
      if (k === 'yes') F.burst(el, { kind: 'hearts', n: 10, colors: ['#34D399', '#A7F3D0', '#FFD0E6'] });
      setTimeout(() => { st.busy = false; st.i++; if (st.i >= N()) finish(); else { top.remove(); const s = $('.gbar small', scr); if (s) s.textContent = this.sub(st.i); scr.querySelectorAll('.segs i').forEach((x, j) => { x.className = j < st.i ? 'done' : j === st.i ? 'cur' : ''; }); } }, 420);
    },
    after(v) {
      if (v !== 'play') return;
      const box = $('#sw', scr); if (!box) return;
      let x0 = null, cur = null;
      box.addEventListener('pointerdown', (e) => { cur = $('.sw:last-child', box); if (!cur) return; x0 = e.clientX; cur.style.transition = 'none'; cur.setPointerCapture(e.pointerId); });
      box.addEventListener('pointermove', (e) => { if (x0 == null || !cur) return; const dx = e.clientX - x0; cur.style.transform = 'translateX(' + dx + 'px) rotate(' + dx / 14 + 'deg)'; });
      box.addEventListener('pointerup', (e) => { if (x0 == null || !cur) return; const dx = e.clientX - x0; cur.style.transition = ''; cur.style.transform = ''; x0 = null;
        if (Math.abs(dx) > 90) { const b = $('.cb.' + (dx > 0 ? 'yes' : 'no'), scr); this.pick(b); } });
    },
    def: (i) => G.prompts[i].def,
    revealView() {
      const mutual = G.prompts.filter((p, i) => st.a[i] === 'yes' && p.d === 'yes');
      return gbar('Reveal') + '<div class="waitwrap" style="--c:' + T.c + ';padding-top:16px"><div class="t-eyebrow" style="color:var(--g-wish)">Only shared yeses</div><div class="t-hero mt2" style="font-size:30px">You both want<br><span class="grad-text" data-count="' + mutual.length + '">0</span> of these</div>' +
        '<p class="t-small mt2">Everything else stays private, for both of you, always.</p></div>' +
        '<div class="pad mt4">' + mutual.map((p, j) => '<div class="card mt3" style="display:flex;gap:12px;align-items:center;border-color:rgba(52,211,153,.35);background:linear-gradient(160deg,rgba(52,211,153,.14),var(--card));animation:cardIn .6s var(--spring) ' + (0.4 + j * 0.25) + 's both"><span class="tile" style="--c:var(--g-wish)">' + ico(p.i) + '</span><div class="grow t-label" style="line-height:1.35">' + p.w + '</div><span class="av-pair">' + av('B', 'xs') + av('D', 'xs') + '</span></div>').join('') +
        (mutual.length ? '' : '<div class="kind mt4">' + ico('heart') + '<span>No shared yes this time. That\u2019s fine: the next round draws different wishes.</span></div>') +
        '<button class="btn btn-primary btn-lg btn-block mt5" data-act="results">Make them real</button></div>';
    },
    after2: null,
    results() {
      const mutual = G.prompts.filter((p, i) => st.a[i] === 'yes' && p.d === 'yes');
      return { title: mutual.length ? mutual.length + (mutual.length === 1 ? ' wish' : ' wishes') + ' you share' : 'No shared wish this time', sub: 'Pick a next step for each, or leave them here for later.', hero: '<div style="display:flex;justify-content:center;margin-top:16px">' + F.emblem('wish', 'lg') + '</div><div style="height:40px"></div>',
        body: '<div class="pad">' + mutual.map((p, j) => '<div class="card mt3" style="animation:cardIn .5s var(--spring) ' + j * 0.12 + 's both"><div class="row gap3"><span class="tile" style="--c:var(--g-wish)">' + ico(p.i) + '</span><div class="grow t-label" style="line-height:1.35">' + p.w + '</div></div>' +
          '<div class="row gap2 mt3 wrap"><button class="btn btn-sm btn-soft" data-toast="Opening the event editor with this wish" data-icon="calendar-heart">' + ico('calendar-heart') + 'Plan it</button><button class="btn btn-sm btn-tonal" data-toast="Added to your bucket list" data-icon="list-checks">' + ico('list-plus') + 'Bucket list</button><button class="btn btn-sm btn-tonal" data-toast="We\u2019ll remind you both in 2 weeks" data-icon="bell">' + ico('bell') + 'Remind us</button></div></div>').join('') + '</div>' +
          '<div class="rsec"><div class="kind">' + ico('shield-check') + '<span>Maybe and Not for me are never sent to Deniz\u2019s phone, not in results, history or data export of Deniz\u2019s account.</span></div></div>' };
    }
  };

  // ---- Grow Together -------------------------------------------------------
  const LV = ['Thriving', 'Good', 'Could grow', 'Wish we had more'];
  RENDER.grow = {
    segs: () => 3, segCur: () => st.i,
    sub: (i) => ['Step 1 of 3 · how it feels lately', 'Step 2 of 3 · one area to grow', 'Step 3 of 3 · your wish'][i],
    play(i) {
      const A = G.areas;
      if (i === 0) {
        const r = st.a[0] = st.a[0] || {};
        return '<div class="pcwrap"><div class="pcard" style="--c:' + T.c + '"><div class="who">' + ico('gauge', 'width:14px;height:14px') + 'Lately, this feels\u2026</div><div class="q" style="font-size:19px">How is each part of us going for you?</div></div></div>' +
          '<div class="private">' + ico('eye-off') + 'Private. Deniz never sees your ratings, only the strengths you share.</div>' +
          '<div class="areas">' + A.map((a) => '<div class="ar"><div class="t">' + ico(a[2]) + a[1] + '</div><div class="lv">' + LV.map((l, n) => '<button class="l' + n + (r[a[0]] === n ? ' on' : '') + '" data-lv="' + a[0] + ':' + n + '">' + l + '</button>').join('') + '</div></div>').join('') + '</div>';
      }
      if (i === 1) {
        return '<div class="pcwrap"><div class="pcard" style="--c:' + T.c + '"><div class="who">' + ico('target', 'width:14px;height:14px') + 'This month' + '</div><div class="q" style="font-size:20px">Which one would you most like to grow together?</div><div class="hint">Areas you rated lower come first. Any is fine.</div></div></div>' +
          '<div class="areapick">' + this.order().map((a) => '<button class="ap' + (st.a[1] === a[0] ? ' on' : '') + '" data-ap="' + a[0] + '">' + ico(a[2]) + a[1] + '</button>').join('') + '</div>';
      }
      const a = G.areas.find((x) => x[0] === st.a[1]) || G.areas[4];
      return '<div class="pcwrap"><div class="pcard" style="--c:' + T.c + '"><div class="who">' + ico(a[2], 'width:14px;height:14px') + a[1] + '</div><div class="stem mt2">I\u2019d love it if we\u2026</div></div></div>' +
        '<div class="compose"><textarea class="textarea" id="gw" maxlength="200" placeholder="had one evening a week with no plans except each other">' + F.esc(st.a[2] || '') + '</textarea><div class="row between"><span>Deniz will see this wish</span><span id="gc">' + (st.a[2] || '').length + ' / 200</span></div></div>' +
        '<div class="kind mt3" style="margin-left:20px;margin-right:20px">' + ico('lightbulb') + '<span>Ideas that work well are small and specific, like \u201cmorning voice notes on weekdays\u201d.</span></div>';
    },
    order() { const r = st.a[0] || {}; return G.areas.slice().sort((x, y) => (r[y[0]] || 0) - (r[x[0]] || 0)); },
    ready(i) { return i === 0 ? Object.keys(st.a[0] || {}).length >= G.areas.length : i === 1 ? !!st.a[1] : !!(st.a[2] && st.a[2].trim()); },
    passOk: false,
    label: (i) => i === 2 ? 'Share my wish' : 'Next',
    click(el) {
      if (el.dataset.lv) { const [k, n] = el.dataset.lv.split(':'); st.a[0][k] = +n; [...el.parentElement.children].forEach((b) => b.classList.remove('on')); el.classList.add('on'); setNextReady(); return true; }
      if (el.dataset.ap) { st.a[1] = el.dataset.ap; scr.querySelectorAll('.ap').forEach((b) => b.classList.toggle('on', b === el)); setNextReady(); return true; }
      return false;
    },
    input(t) { if (t.id === 'gw') { st.a[2] = t.value; $('#gc', scr).textContent = t.value.length + ' / 200'; setNextReady(); } },
    def(i) { return G.def[i]; },
    pick() {},
    strengths() { const r = st.a[0] || G.def[0]; return G.areas.filter((a) => r[a[0]] <= 1 && G.d.r[a[0]] <= 1); },
    revealView() {
      const S = this.strengths(), mine = G.areas.find((a) => a[0] === st.a[1]), hers = G.areas.find((a) => a[0] === G.d.pick), same = st.a[1] === G.d.pick;
      return gbar('Reveal') + '<div class="rhero" style="--c:var(--g-wish);margin-top:0;padding-top:10px"><div class="ey">Strengths first</div><h1>You both feel strong in<br><span data-count="' + S.length + '">0</span> areas</h1></div>' +
        '<div class="pad"><div class="areapick" style="margin:6px 0 0">' + S.map((a, j) => '<div class="ap on" style="--c:var(--g-wish);border-color:rgba(52,211,153,.45);background:linear-gradient(160deg,rgba(52,211,153,.18),var(--card));animation:cardIn .6s var(--spring) ' + (0.3 + j * 0.18) + 's both">' + ico(a[2], 'color:var(--g-wish)') + a[1] + '</div>').join('') + '</div>' +
        '<div class="section-head"><div class="t-section">Your wishes</div>' + (same ? '<span class="pill rose" style="height:26px">' + ico('heart') + 'You both chose this</span>' : '') + '</div>' +
        '<div class="card" style="border-color:rgba(255,154,118,.4)"><div class="row gap2 t-eyebrow" style="color:var(--peach)">' + ico(mine[2], 'width:14px;height:14px') + mine[1] + '</div>' +
        '<div class="bubbles" style="margin:10px 0 0"><div class="bub me"><small>You</small>I\u2019d love it if we ' + F.esc(st.a[2]) + '</div>' +
        (same ? '<div class="bub her"><small>Deniz</small>I\u2019d love it if we ' + G.d.wish + '</div>' : '') + '</div></div>' +
        (same ? '' : '<div class="card mt3"><div class="row gap2 t-eyebrow" style="color:#FF9BBE">' + ico(hers[2], 'width:14px;height:14px') + hers[1] + '</div><div class="bubbles" style="margin:10px 0 0"><div class="bub her"><small>Deniz</small>I\u2019d love it if we ' + G.d.wish + '</div></div></div>') +
        '<div class="private" style="margin:14px 0 0">' + ico('eye-off') + 'Your four-step ratings stay private. Only shared strengths and written wishes appear here.</div>' +
        '<button class="btn btn-primary btn-lg btn-block mt5" data-act="results">Turn it into a 1-week experiment</button><div style="height:24px"></div></div>';
    },
    after(v) { if (v === 'reveal') setTimeout(() => F.burst($('.rhero', scr), { kind: 'confetti', n: 26, colors: ['#34D399', '#A7F3D0', '#FF9A76', '#FFD0E6'] }), 700); },
    results() {
      const mine = G.areas.find((a) => a[0] === st.a[1]);
      return { title: 'This week\u2019s experiment', sub: 'Small, specific, and only for 7 days.', hero: '<div style="display:flex;justify-content:center;margin-top:16px">' + F.emblem('grow', 'lg') + '</div><div style="height:40px"></div>',
        body: '<div class="pad"><div class="exp"><div class="row gap2 t-eyebrow" style="color:var(--peach)">' + ico(mine[2], 'width:14px;height:14px') + mine[1] + '</div><div class="t-heading mt2">' + G.experiment + '</div>' +
          '<div class="t-cap mt2">Thursday 20:00 for you, 19:00 for Deniz</div><div class="days">' + ['M', 'T', 'W', 'T', 'F', 'S', 'S'].map((d, j) => '<i class="' + (j === 3 ? 'y t' : '') + '">' + d + '</i>').join('') + '</div>' +
          '<div class="row gap2 mt4 wrap"><button class="btn btn-sm btn-soft" data-toast="Added to your shared calendar" data-icon="calendar-heart">' + ico('calendar-heart') + 'Add to calendar</button><button class="btn btn-sm btn-tonal" data-toast="Here are 3 other small ideas" data-icon="shuffle">' + ico('shuffle') + 'Other idea</button></div></div>' +
          '<div class="kind mt3">' + ico('calendar-check') + '<span>Sunday\u2019s check-in will ask you both: \u201cDid we try it?\u201d. No grades, just a yes, not yet, or let\u2019s change it.</span></div>' +
          '<div class="kind mt3">' + ico('repeat') + '<span>Next Grow Together opens in January. Free couples get one round a month.</span></div></div>' };
    }
  };
})();
