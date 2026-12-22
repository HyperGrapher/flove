/* Flove M14–M16 mockups: shared data, chrome, emblems and motion. No frameworks. */
(function () {
  'use strict';

  // ---------------------------------------------------------------------------
  // Data
  // ---------------------------------------------------------------------------
  const ME = { k: 'B', name: 'Burak' }, HER = { k: 'D', name: 'Deniz' };

  const TYPES = {
    know: { key: 'know', slug: 'know-me', file: 'play-know-me.html', name: 'Know Me', c: '#A78BFA', icon: 'brain', ms: 'M14',
      area: 'Love maps', line: 'Answer for yourself, then guess each other.', depth: [8, 60], moods: ['learn', 'laugh'], min: 5, n: 8, live: true,
      steps: [['pencil', 'Answer for you', 'Pick what is true for you. Deniz can\u2019t see it yet.'],
        ['sparkles', 'Guess Deniz', 'The card flips: now guess what Deniz picked.'],
        ['heart', 'Reveal together', 'Cards flip once you\u2019ve both finished. A miss just means something new.'],
        ['book-open', 'Keep what you learned', 'Each new thing becomes a small card in your history.']],
      decks: ['little-things', 'inner-weather'] },
    tot: { key: 'tot', slug: 'this-or-that', file: 'play-this-or-that.html', name: 'This or That', c: '#FBBF24', icon: 'split', ms: 'M14',
      area: 'Play and light preferences', line: 'Quick two-way picks. Laugh at your tiny debates.', depth: [2, 38], moods: ['laugh'], min: 3, n: 12, live: true,
      steps: [['zap', 'Pick fast', 'Two options, one tap. Live, a 5-second ring keeps it snappy.'],
        ['eye', 'Flip together', 'Each pair shows both picks: the same, or a tiny debate.'],
        ['smile', 'No right answer', 'Tiny debates are part of what makes you two you.']],
      decks: ['tiny-debates', 'wyr-us'] },
    who: { key: 'who', slug: 'most-likely', file: 'play-most-likely.html', name: 'Who\u2019s More Likely', c: '#F472B6', icon: 'users', ms: 'M14',
      area: 'Play and fondness', line: 'Point at each other, lovingly.', depth: [2, 30], moods: ['laugh'], min: 4, n: 10, live: true,
      steps: [['hand', 'Point', 'For each trait pick Me, Deniz or Both of us.'],
        ['party-popper', 'Reveal', 'See where you agree. The best moment: you both said ME.'],
        ['heart', 'Kind by design', 'Traits are silly or sweet. Nothing that shames.']],
      decks: ['most-likely', 'us-in-the-wild'] },
    deep: { key: 'deep', slug: 'deep-talk', file: 'play-deep-talk.html', name: 'Deep Talk Ladder', c: '#E8457A', icon: 'messages-square', ms: 'M14',
      area: 'Love maps, fondness, meaning', line: 'Climb from warm-up to real, one rung at a time.', depth: [22, 98], moods: ['deep', 'learn'], min: 10, n: 6, live: true,
      steps: [['footprints', 'Warm-up, closer, deep', 'Six prompts on three rungs, never deeper than your shared comfort.'],
        ['lock', 'Both answer first', 'A prompt opens only when you\u2019ve both written.'],
        ['message-circle-heart', 'Respond', 'React, or tap Tell me more to keep talking.']],
      decks: ['warm-up-to-real', 'after-midnight'] },
    same: { key: 'same', slug: 'same-page', file: 'play-same-page.html', name: 'Same Page', c: '#22D3EE', icon: 'compass', ms: 'M15',
      area: 'Values, future, everyday life', line: 'Place yourselves on the same map.', depth: [28, 72], moods: ['plan'], min: 6, n: 8, live: false,
      steps: [['sliders-horizontal', 'Place yourself', 'Slide between two ends, or pick your top 3.'],
        ['git-merge', 'See both dots', 'Your dots land on one line. Shared picks glow.'],
        ['message-circle', 'Aligned first', 'Results open with what you share, then the one gap worth a chat.']],
      decks: ['map-future', 'what-we-value'] },
    wish: { key: 'wish', slug: 'wish-list', file: 'play-wish-list.html', name: 'Wish List', c: '#34D399', icon: 'sparkles', ms: 'M15',
      area: 'Affection, novelty, closeness', line: 'Small wishes. Only shared yeses ever show.', depth: [30, 70], moods: ['closer', 'plan'], min: 4, n: 12, live: false,
      steps: [['hand-heart', 'Yes, maybe, not for me', 'Swipe or tap through small wishes.'],
        ['shield-check', 'Only shared yeses', 'Maybe and Not for me are never shown to Deniz, now or later.'],
        ['calendar-heart', 'Make it real', 'Plan a shared yes, add it to your bucket list, or get a reminder.']],
      decks: ['closer-with-care', 'little-adventures'] },
    grow: { key: 'grow', slug: 'grow-together', file: 'play-grow-together.html', name: 'Grow Together', c: '#FF9A76', icon: 'sprout', ms: 'M15',
      area: 'All areas, done kindly', line: 'Celebrate what works. Pick one thing to grow.', depth: [48, 96], moods: ['closer', 'deep'], min: 8, n: 10, live: false,
      steps: [['gauge', 'Rate privately', 'How each area feels to you lately. Ratings stay private.'],
        ['target', 'Pick one', 'Choose one area to grow this month.'],
        ['pen-line', 'Make a wish', 'Finish \u201cI\u2019d love it if we\u2026\u201d. Deniz will see this.'],
        ['flask-conical', 'Try it for a week', 'Strengths first, then both wishes, then a 1-week experiment.']],
      decks: ['how-are-we-doing', 'repair-kit'] }
  };
  const ORDER = ['know', 'tot', 'who', 'deep', 'same', 'wish', 'grow'];

  const D = (key, t, name, depth, tier, what, seen, samples, extra) => Object.assign({ key, t, name, depth, tier, what, total: 30, seen, samples }, extra || {});
  const DECKS = [
    D('little-things', 'know', 'Little Things', 'Light', 'free', 'Everyday habits, comfort and funny self-knowledge', 8,
      ['Your free Saturday, no plans. By noon you are\u2026', 'If you were a kitchen appliance you\u2019d be\u2026', 'Your go-to comfort food after a long week?', 'Which small thing makes your morning better?', 'How much do you secretly enjoy getting lost in a new city?', 'Your karaoke move?', 'What do you do first when you get home?', 'The emoji you overuse?', 'Window seat or aisle, honestly?', 'Your perfect rainy-day plan?'], { asset: 'card-asset-3.png' }),
    D('inner-weather', 'know', 'Inner Weather', 'Personal', 'prem', 'Stress signs, recharging, and how you like support and good news', 0,
      ['After a hard day, what do you want first?', 'When you share good news, what reaction feels best?', 'Your first sign that you need a break?', 'What recharges you fastest?', 'In a disagreement, what do you need most?', 'Which compliment would make your whole week?', 'When you\u2019re worried, you usually\u2026', 'Your favourite way to be cheered up?']),
    D('tiny-debates', 'tot', 'Tiny Debates', 'Light', 'free', 'Harmless preferences that make you laugh', 12,
      ['Talk it out now \u00b7 Sleep on it first', 'Voice notes \u00b7 Texts', 'A pillow fort \u00b7 A blanket burrito', 'Plan the holiday to the hour \u00b7 Book a flight and see', 'Sunrise \u00b7 Sunset', 'Cook together \u00b7 Order in', 'Mountains \u00b7 Sea', 'Early bird \u00b7 Night owl', 'Board games \u00b7 Video games', 'Surprise party \u00b7 Quiet dinner']),
    D('wyr-us', 'tot', 'Would You Rather: Us', 'Light to personal', 'prem', 'Dreamy and absurd choices about your life together', 0,
      ['Teleport to each other once a month \u00b7 Perfect video calls every night', 'A tiny house by the sea \u00b7 A loft in a big city', 'One year in the 1920s \u00b7 One year in 2080', 'Speak every language \u00b7 Play every instrument', 'A pet otter \u00b7 A pet owl', 'Always 10 minutes early \u00b7 Always exactly on time', 'Our song on repeat \u00b7 A new song every day', 'A road trip \u00b7 A train across a continent']),
    D('most-likely', 'who', 'Who\u2019s More Likely', 'Light', 'free', 'Silly and sweet traits', 10,
      ['\u2026to laugh at their own joke before finishing it', '\u2026to adopt a third plant \u201cby accident\u201d', '\u2026to keep a screenshot of a sweet message for years', '\u2026to get us lost while insisting it\u2019s a shortcut', '\u2026to start a dance party in the kitchen', '\u2026to cry at an advert', '\u2026to remember we\u2019re out of toilet paper', '\u2026to be the family group chat\u2019s favourite', '\u2026to name a pet after food', '\u2026to plan a surprise and spoil it']),
    D('us-in-the-wild', 'who', 'Us in the Wild', 'Light', 'prem', 'Travel, parties, family dinners and small emergencies', 0,
      ['\u2026to make friends with the waiter', '\u2026to pack three days early', '\u2026to win over the family dog first', '\u2026to stay calm when the flight is cancelled', '\u2026to leave the party last', '\u2026to take 200 photos of one sunset', '\u2026to try the strangest thing on the menu', '\u2026to talk to strangers on a train']),
    D('warm-up-to-real', 'deep', 'Warm-up to Real', 'Light to personal', 'free', 'Childhood, small joys, and what you notice in each other', 6,
      ['Which smell takes you straight back to childhood?', 'What\u2019s a small thing I did this month that you still think about?', 'What\u2019s something you\u2019ve changed your mind about since we met?', 'What are you quietly working on that I might not know about?', 'What\u2019s a dream you\u2019ve stopped talking about?', 'When did you feel most supported by me?', 'Which song feels like us?', 'What did you want to be at ten?'], { asset: 'card-asset-2.png' }),
    D('after-midnight', 'deep', 'After Midnight', 'Personal to deep', 'prem', 'Dreams, fears you outgrew, family patterns, being a team', 0,
      ['Which family pattern are you glad you grew out of?', 'What does being on the same team mean when life gets hard?', 'What fear have you outgrown?', 'Is there a topic that\u2019s hard to bring up with me?', 'Which tradition would you love us to keep?', 'What do you admire in me that you\u2019d like to learn?', 'When do you feel most like yourself?', 'What do you hope people say about us?']),
    D('map-future', 'same', 'Map of Our Future', 'Personal', 'free', 'Where, how and what next. Knows you live apart.', 4,
      ['Spend on memories now \u2194 Save for later', 'Our next adventure should be\u2026 (top 3)', 'Where could home be in five years?', 'City buzz \u2194 Quiet nature', 'While apart, how often should we visit?', 'An ordinary Tuesday, five years from now', 'Kids someday \u2194 Not for us \u2194 Not sure yet', 'Which country could we try living in?'], { isNew: true }),
    D('what-we-value', 'same', 'What We Value', 'Personal', 'prem', 'Home, money attitudes, time, friends and family', 0,
      ['Our home should feel\u2026 (top 3)', 'Time with friends: as a couple \u2194 on our own', 'Which jobs would you happily take forever? (top 3)', 'Day-to-day plans: surprise me \u2194 keep me posted', 'Alone time per week: none \u2194 lots', 'Family visits: often \u2194 now and then', 'Big purchases: decide fast \u2194 sleep on it', 'Holidays: same place we love \u2194 somewhere new']),
    D('closer-with-care', 'wish', 'Closer, With Care', 'Light to personal', 'free', 'Small wishes for affection and time', 0,
      ['A phones-down hour together every week', 'Learning ten words of each other\u2019s language', 'Watching the sunset at the same time from where we each are', 'Slow dancing in the kitchen, or on a video call', 'More hand-holding when we\u2019re out', 'Falling asleep on a call together', 'A handwritten letter each month', 'Breakfast together on a call, once a week'], { isNew: true, asset: 'card-asset-1.png' }),
    D('little-adventures', 'wish', 'Little Adventures', 'Light', 'prem', 'New things to try together, near or far', 0,
      ['Take a class together, even online', 'A trip with no plan, just a direction', 'Cook the same recipe on a call', 'Swap playlists for a week', 'A sunrise walk, together or on the phone', 'Try a food neither of us knows', 'Learn a dance from a video', 'Visit a town neither of us has seen']),
    D('how-are-we-doing', 'grow', 'How Are We Doing', 'Personal', 'free', 'Monthly strengths and one thing to grow. Free once a month.', 0,
      ['Laughing together', 'Feeling heard', 'Feeling appreciated', 'Affection', 'Time just for us', 'Handling disagreements', 'Supporting each other\u2019s goals', 'Feeling close across the distance', 'Sharing the load', 'Trying new things']),
    D('repair-kit', 'grow', 'Repair Kit', 'Personal to deep', 'prem', 'How each of you argues, pauses and makes up, plus a shared pause word', 0,
      ['What makes a repair feel real to you? (top 3)', 'Our pause word is\u2026', 'What helps you calm down?', 'How long do you need before talking again?', 'A gentle way to start a hard talk', 'What you need after we make up', 'The sign I\u2019m flooded', 'A tiny gesture that means \u201cwe\u2019re okay\u201d'])
  ];

  // Past rounds (newest first). res = short result line. p = the past-game page for the first one.
  const HISTORY = [
    { t: 'know', deck: 'Little Things', date: 'Dec 18', m: 'December', res: 'In sync on 11 of 16', sub: '5 new things learned', mini: [1, 1, 0, 1, 1, 0, 1, 1], href: 'past-game.html' },
    { t: 'who', deck: 'Who\u2019s More Likely', date: 'Dec 16', m: 'December', res: 'Agreed on 7 of 10', sub: 'You both said ME twice', mini: [1, 1, 1, 0, 1, 1, 0, 1, 1, 0] },
    { t: 'deep', deck: 'Warm-up to Real', date: 'Dec 14', m: 'December', res: '6 answers each', sub: '4 \u201cTell me more\u201d threads', mini: [1, 1, 1, 1, 1, 1] },
    { t: 'wish', deck: 'Closer, With Care', date: 'Dec 10', m: 'December', res: '4 shared wishes', sub: '1 planned for Dec 27', mini: [1, 1, 1, 1] },
    { t: 'same', deck: 'Map of Our Future', date: 'Dec 7', m: 'December', res: 'Aligned on 5 of 8', sub: '1 worth a chat', mini: [1, 1, 0, 1, 1, 1, 0, 0] },
    { t: 'grow', deck: 'How Are We Doing', date: 'Dec 1', m: 'December', res: '4 shared strengths', sub: 'Growing: time just for us', mini: [1, 1, 1, 1] },
    { t: 'tot', deck: 'Tiny Debates', date: 'Nov 27', m: 'November', res: 'Same pick on 8 of 12', sub: '4 tiny debates', mini: [1, 1, 0, 1, 1, 1, 0, 1, 0, 1, 1, 0] },
    { t: 'know', deck: 'Little Things', date: 'Nov 22', m: 'November', res: 'In sync on 9 of 16', sub: '6 new things learned', mini: [1, 0, 1, 1, 0, 1, 0, 1] },
    { t: 'who', deck: 'Who\u2019s More Likely', date: 'Nov 15', m: 'November', res: 'Agreed on 6 of 10', sub: 'You both said ME once', mini: [1, 0, 1, 1, 0, 1, 1, 0, 1, 0] },
    { t: 'grow', deck: 'How Are We Doing', date: 'Nov 3', m: 'November', res: '3 shared strengths', sub: 'Tried: phones-down dinners', mini: [1, 1, 1] },
    { t: 'deep', deck: 'Warm-up to Real', date: 'Oct 29', m: 'October', res: '6 answers each', sub: '2 \u201cTell me more\u201d threads', mini: [1, 1, 1, 1, 1, 1] },
    { t: 'know', deck: 'Little Things', date: 'Oct 20', m: 'October', res: 'In sync on 7 of 16', sub: 'Your first game together', mini: [1, 0, 0, 1, 0, 1, 0, 1] }
  ];

  const AREAS = ['Love map', 'Fondness', 'Support', 'Communication', 'Conflict and repair', 'Fun and play', 'Novelty', 'Affection', 'Trust', 'Shared dreams', 'Everyday life', 'Family and friends', 'Distance'];

  // ---------------------------------------------------------------------------
  // Small builders
  // ---------------------------------------------------------------------------
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const av = (k, cls) => '<span class="av ' + (cls || 'sm') + (k === 'D' ? ' partner' : '') + '">' + k + '</span>';
  const EM_INNER = {
    know: '<i class="a"></i><i class="b"></i><i class="h"></i>',
    tot: '<i class="v"></i><i class="a">A</i><i class="b">B</i>',
    who: '<i class="a">B</i><i class="b">D</i><i class="s"></i>',
    deep: '<i class="r"></i><i class="r"></i><i class="r"></i><i class="d"></i>',
    same: '<i class="l"></i><i class="p"></i><i class="a"></i><i class="b"></i>',
    wish: '<i class="k"></i><i class="k"></i><i class="k"></i>',
    grow: '<i class="g"></i><i class="g"></i><i class="g"></i><i class="base"></i><i class="lf"></i>'
  };
  const emblem = (t, size) => '<div class="em em-' + t + (size ? ' ' + size : '') + '" style="--c:' + TYPES[t].c + '" aria-hidden="true">' + EM_INNER[t] + '</div>';
  const depthBar = (t) => { const d = TYPES[t].depth; return '<div class="depthbar" style="--c:' + TYPES[t].c + '"><i style="left:' + d[0] + '%;width:' + (d[1] - d[0]) + '%"></i></div><div class="depthlbl"><span>LIGHT</span><span>DEEP</span></div>'; };
  let ringId = 0;
  const ring = (p, label, sub, avs) => {
    const id = 'g' + (++ringId);
    return '<div class="sring" data-p="' + p + '"><svg viewBox="0 0 170 170"><defs><linearGradient id="' + id + '" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#E8457A"/><stop offset="1" stop-color="#8B5CF6"/></linearGradient></defs>' +
      '<circle class="bg" cx="85" cy="85" r="70"/><circle class="fg" cx="85" cy="85" r="70" style="stroke:url(#' + id + ')"/></svg>' +
      '<div class="mid"><b>' + label + '</b><span>' + sub + '</span></div>' + (avs ? '<div class="avs">' + av('B', 'xs') + av('D', 'xs') + '</div>' : '') + '</div>';
  };
  const duo = (t, me, her) => {
    const C = 2 * Math.PI * 23, C2 = 2 * Math.PI * 17;
    return '<div class="duo"><svg viewBox="0 0 52 52"><circle cx="26" cy="26" r="23" stroke="rgba(255,255,255,.07)" stroke-width="4"/><circle cx="26" cy="26" r="23" stroke="#8B5CF6" stroke-width="4" stroke-dasharray="' + C + '" stroke-dashoffset="' + C + '" data-off="' + C * (1 - me) + '"/>' +
      '<circle cx="26" cy="26" r="17" stroke="rgba(255,255,255,.07)" stroke-width="4"/><circle cx="26" cy="26" r="17" stroke="#E8457A" stroke-width="4" stroke-dasharray="' + C2 + '" stroke-dashoffset="' + C2 + '" data-off="' + C2 * (1 - her) + '"/></svg>' + emblem(t) + '</div>';
  };

  // ---------------------------------------------------------------------------
  // Screens list and chrome
  // ---------------------------------------------------------------------------
  const SCREENS = [
    { f: 'explore.html', t: 'Explore tab', g: 'Explore' },
    { f: 'type.html', t: 'Game type and decks', g: 'Explore' },
    { f: 'play-know-me.html', t: 'Know Me', g: 'Games' },
    { f: 'play-this-or-that.html', t: 'This or That', g: 'Games' },
    { f: 'play-most-likely.html', t: 'Who\u2019s More Likely', g: 'Games' },
    { f: 'play-deep-talk.html', t: 'Deep Talk Ladder', g: 'Games' },
    { f: 'play-same-page.html', t: 'Same Page', g: 'Games' },
    { f: 'play-wish-list.html', t: 'Wish List', g: 'Games' },
    { f: 'play-grow-together.html', t: 'Grow Together', g: 'Games' },
    { f: 'history.html', t: 'Our games (history)', g: 'Revisit' },
    { f: 'past-game.html', t: 'A past game', g: 'Revisit' },
    { f: 'learned.html', t: 'What we\u2019ve learned', g: 'Revisit' },
    { f: 'm16-check-in.html', t: 'Weekly check-in', g: 'Beyond games' },
    { f: 'm16-cup.html', t: 'What fills your cup', g: 'Beyond games' },
    { f: 'm16-date-ideas.html', t: 'Date ideas', g: 'Beyond games' },
    { f: 'm16-bucket-list.html', t: 'Bucket list', g: 'Beyond games' },
    { f: 'm16-repair.html', t: 'Repair guide', g: 'Beyond games' }
  ];

  // The index page loads screens in iframes named "embed": they then show the phone only.
  const embed = window.self !== window.top && /^embed/.test(window.name || '');
  if (embed) document.documentElement.classList.add('embed');
  const here = location.pathname.split('/').pop() || 'index.html';
  const idx = SCREENS.findIndex((s) => s.f === here);

  function deckTop() {
    if (embed) return;
    const bar = document.createElement('div');
    bar.className = 'deck-top';
    if (idx >= 0) {
      const prev = SCREENS[idx - 1], next = SCREENS[idx + 1];
      bar.innerHTML = '<a class="brand" href="index.html"><img src="../assets/img/flove-icon.png" alt=""><span>Flove \u00b7 Explore and games</span></a>' +
        '<span class="count">' + (idx + 1) + ' / ' + SCREENS.length + ' \u00b7 ' + SCREENS[idx].t + '</span><span class="sp"></span>' +
        (prev ? '<a class="nav" href="' + prev.f + '"><i data-lucide="arrow-left"></i>' + prev.t + '</a>' : '') +
        '<a class="nav" href="index.html"><i data-lucide="layout-grid"></i>All</a>' +
        (next ? '<a class="nav" href="' + next.f + '">' + next.t + '<i data-lucide="arrow-right"></i></a>' : '');
      document.addEventListener('keydown', (e) => {
        if (e.target.closest('input,textarea')) return;
        if (e.key === 'ArrowRight' && next) location.href = next.f;
        if (e.key === 'ArrowLeft' && prev) location.href = prev.f;
      });
    } else {
      bar.innerHTML = '<a class="brand" href="index.html"><img src="../assets/img/flove-icon.png" alt=""><span>Flove \u00b7 Explore and games</span></a><span class="sp"></span>' +
        '<a class="nav" href="index.html"><i data-lucide="layout-grid"></i>All screens</a><a class="nav" href="principles.html"><i data-lucide="ruler"></i>Principles</a>' +
        '<a class="nav" href="decisions.html"><i data-lucide="list-checks"></i>Decisions</a><a class="nav" href="explore.html"><i data-lucide="smartphone"></i>Open the app</a>';
    }
    document.body.prepend(bar);
  }

  function deviceChrome() {
    document.querySelectorAll('.device').forEach((d) => {
      if (d.dataset.nochrome !== undefined || d.querySelector('.statusbar')) return;
      const sb = document.createElement('div');
      sb.className = 'statusbar';
      sb.innerHTML = '<span>9:41</span><span class="cam"></span><span class="icons"><i data-lucide="signal"></i><i data-lucide="wifi"></i><i data-lucide="battery-medium"></i></span>';
      d.prepend(sb);
      const g = document.createElement('div');
      g.className = 'gesture';
      d.append(g);
    });
    const TABS = [{ k: 'home', l: 'Home', i: 'house' }, { k: 'explore', l: 'Explore', i: 'compass', f: 'explore.html' }, { k: 'feed', l: 'Feed', i: 'activity', badge: 3 }, { k: 'memories', l: 'Memories', i: 'images' }, { k: 'us', l: 'Us', i: 'heart-handshake' }];
    document.querySelectorAll('nav.tabbar').forEach((nav) => {
      const a = nav.dataset.active;
      nav.innerHTML = TABS.map((t) => '<a class="tab' + (t.k === a ? ' on' : '') + '" href="' + (t.f || '#') + '"><i data-lucide="' + t.i + '"></i>' + t.l +
        (t.badge && t.k !== a ? '<span class="badge">' + t.badge + '</span>' : '') + '</a>').join('');
    });
  }

  // ---------------------------------------------------------------------------
  // Motion helpers
  // ---------------------------------------------------------------------------
  function countUp(el) {
    const to = parseFloat(el.dataset.count), dur = +(el.dataset.dur || 1200), suf = el.dataset.suf || '', t0 = performance.now();
    const step = (t) => { const k = Math.min(1, (t - t0) / dur), e = 1 - Math.pow(1 - k, 3); el.textContent = Math.round(to * e) + suf; if (k < 1) requestAnimationFrame(step); };
    requestAnimationFrame(step);
  }
  function fire(el) {
    if (el.dataset.done) return; el.dataset.done = 1;
    if (el.dataset.count !== undefined) countUp(el);
    if (el.dataset.w !== undefined) el.style.width = el.dataset.w + '%';
    if (el.classList.contains('sring')) { const fg = el.querySelector('.fg'); fg.style.strokeDashoffset = 440 * (1 - parseFloat(el.dataset.p)); }
    if (el.dataset.off !== undefined) el.style.strokeDashoffset = el.dataset.off;
    if (el.dataset.left !== undefined) el.style.left = el.dataset.left + '%';
    if (el.dataset.on !== undefined) el.classList.add(el.dataset.on || 'on');
    if (el.tagName === 'svg' && el.classList.contains('spark')) {
      el.querySelectorAll('path.draw').forEach((p) => { const L = p.getTotalLength ? p.getTotalLength() : 600; p.style.setProperty('--len', L); p.style.strokeDasharray = L; p.style.strokeDashoffset = L; requestAnimationFrame(() => requestAnimationFrame(() => { p.style.strokeDashoffset = 0; })); });
    }
  }
  const SEL = '[data-count],[data-w],.sring,[data-off],[data-left],[data-on],svg.spark';
  let io = null;
  function animate(root) {
    const els = (root || document).querySelectorAll(SEL);
    if (!('IntersectionObserver' in window)) { els.forEach((e) => setTimeout(() => fire(e), 120)); return; }
    if (!io) io = new IntersectionObserver((ents) => ents.forEach((en) => { if (en.isIntersecting) { const el = en.target; setTimeout(() => fire(el), +(el.dataset.delay || 120)); io.unobserve(el); } }), { threshold: 0.2 });
    els.forEach((e) => { if (!e.dataset.done) io.observe(e); });
  }

  // Particle burst. kind: hearts | stars | confetti
  function burst(anchor, opts) {
    if (!anchor || !anchor.isConnected) return;
    opts = opts || {};
    const dev = anchor.closest('.device') || document.body;
    const r = dev.getBoundingClientRect(), a = anchor.getBoundingClientRect();
    const x = (opts.x != null ? opts.x : a.left + a.width / 2 - r.left), y = (opts.y != null ? opts.y : a.top + a.height / 2 - r.top);
    const box = document.createElement('div'); box.className = 'burst';
    const cols = opts.colors || ['#E8457A', '#FF9BBE', '#A78BFA', '#FFD0E6', '#FBBF24'];
    const kind = opts.kind || 'hearts', n = opts.n || 22;
    let h = '';
    for (let i = 0; i < n; i++) {
      const ang = Math.random() * Math.PI * 2, dist = 70 + Math.random() * 120;
      const cls = kind === 'hearts' ? (i % 3 ? 'h' : 's') : kind === 'stars' ? (i % 2 ? 'st' : 's') : (i % 4 ? 's' : 'h');
      h += '<i class="' + cls + '" style="--x:' + x + 'px;--y:' + y + 'px;--s:' + (5 + Math.random() * 7) + 'px;--col:' + cols[i % cols.length] +
        ';--tx:' + Math.cos(ang) * dist + 'px;--ty:' + (Math.sin(ang) * dist - 40) + 'px;--sc:' + (0.8 + Math.random() * 0.8) + ';--r:' + (Math.random() * 540 - 270) + 'deg;--d:' + Math.random() * 0.12 + 's"></i>';
    }
    box.innerHTML = h; dev.append(box);
    setTimeout(() => box.remove(), 1700);
  }

  function toast(dev, msg, icon) {
    let t = dev.querySelector('.toast');
    if (!t) { t = document.createElement('div'); t.className = 'toast'; dev.append(t); }
    t.innerHTML = '<i data-lucide="' + (icon || 'heart') + '"></i>' + msg; icons();
    t.classList.add('show'); clearTimeout(t._t); t._t = setTimeout(() => t.classList.remove('show'), 2300);
  }

  function icons() { if (window.lucide) window.lucide.createIcons(); }

  // ---------------------------------------------------------------------------
  // Interactions
  // ---------------------------------------------------------------------------
  const on = (sel, ev, fn) => document.addEventListener(ev, (e) => { const el = e.target.closest(sel); if (el) fn(el, e); });
  function openSheet(dev, id) {
    dev.classList.add('sheet-open');
    dev.querySelectorAll('.sheet').forEach((s) => { s.hidden = id ? s.id !== id : false; });
    const s = id ? dev.querySelector('#' + id) : dev.querySelector('.sheet');
    if (s) animate(s);
  }
  function wire() {
    on('[data-single] > *', 'click', (el) => {
      const p = el.parentElement;
      if (p.dataset.single === 'multi') { el.classList.toggle('on'); return; }
      [...p.children].forEach((c) => c.classList.remove('on')); el.classList.add('on');
    });
    on('.switch', 'click', (el) => el.classList.toggle('on'));
    on('.hearts button', 'click', (el) => { const all = [...el.parentElement.children], n = all.indexOf(el); all.forEach((x, i) => x.classList.toggle('on', i <= n)); });
    on('.rate5 button', 'click', (el) => { const all = [...el.parentElement.children], n = all.indexOf(el); all.forEach((x, i) => x.classList.toggle('on', i <= n)); });
    on('[data-sheet]', 'click', (el, e) => { e.preventDefault(); openSheet(el.closest('.device'), el.dataset.sheet); });
    on('[data-sheet-close], .sheet-bg', 'click', (el) => el.closest('.device').classList.remove('sheet-open'));
    on('[data-toast]', 'click', (el) => toast(el.closest('.device') || document.body, el.dataset.toast, el.dataset.icon));
    on('[data-href]', 'click', (el) => { location.href = el.dataset.href; });
    on('[data-show]', 'click', (el) => {
      const scope = el.closest('[data-views]') || document;
      scope.querySelectorAll('[data-view]').forEach((v) => (v.hidden = v.dataset.view !== el.dataset.show));
      document.querySelectorAll('.notes .jump [data-show]').forEach((b) => b.classList.toggle('on', b.dataset.show === el.dataset.show));
      const sc = scope.querySelector('.screen') || el.closest('.screen'); if (sc) sc.scrollTop = 0;
      const v = scope.querySelector('[data-view="' + el.dataset.show + '"]'); if (v) { animate(v); }
    });
    on('.react button:not(.tell)', 'click', (el) => { el.classList.toggle('on'); if (el.classList.contains('on')) burst(el, { n: 10 }); });
    on('[data-burst]', 'click', (el) => burst(el, { kind: el.dataset.burst || 'hearts' }));
  }

  // ---------------------------------------------------------------------------
  // Export + boot
  // ---------------------------------------------------------------------------
  window.FLOVE = { ME, HER, TYPES, ORDER, DECKS, HISTORY, AREAS, SCREENS, esc, av, emblem, depthBar, ring, duo, animate, burst, toast, icons, openSheet,
    deck: (k) => DECKS.find((d) => d.key === k), embed: !!embed };

  function boot() {
    deckTop(); deviceChrome(); wire();
    document.dispatchEvent(new Event('flove:build'));
    icons(); animate(document);
    document.dispatchEvent(new Event('flove:ready'));
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot); else boot();
})();
