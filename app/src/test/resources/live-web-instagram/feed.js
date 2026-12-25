'use strict';
// Suggested posts, adverts and the end of the feed.
module.exports = ({ test, check, open, script, totals, post, suggested, caughtUp, heading, feed, pages }) => {
  const HOME = 'https://www.instagram.com/';
  const FOLLOWING = 'https://www.instagram.com/?variant=following';
  const many = (n, make, from = 1) => Array.from({ length: n }, (_, i) => make(from + i));
  const friend = (i, more = {}) => post({ id: `F${i}`, by: `friend_${i % 4}`, ...more });
  const row = (page, id) => { const link = page.$(`a[href="/p/${id}/"]`); return link && link.closest('article'); };
  const shows = (page, id) => page.visible(row(page, id)) && page.boxOf(row(page, id)).height > 100;
  const spinnerIsAway = (page) => page.own(page.$('[role="progressbar"]'), 'position') === 'fixed' || page.own(page.$('[role="progressbar"]').parentElement, 'position') === 'fixed';

  test('a suggested post and an advert fold before they are drawn, and the posts around them stay', () => {
    const page = open('defaults', feed(friend(1), suggested('S1'), friend(2), post({ id: 'A1', by: 'brand', ad: true }), friend(3)));
    const hidden = [row(page, 'S1'), page.$('a[href^="/ads/"]').closest('article')];
    hidden.forEach((r) => { check(!page.painted.has(r), 'it was drawn'); check.is(1, page.boxOf(r).height, 'its height'); });
    ['F1', 'F2', 'F3'].forEach((id) => check(shows(page, id), `${id} is gone`));
    page.wait(1500);
    check.is([1, 1], totals(page).slice(0, 2), 'one advert and one suggestion counted');
  });

  test('a post that arrives later is judged before it is drawn', () => {
    const page = open('defaults', feed(...many(4, friend)));
    page.touch();
    page.add(page.$('#list'), suggested('S1') + friend(9));
    check(!page.painted.has(row(page, 'S1')), 'it was drawn');
    check(shows(page, 'F9'), 'the post after it shows');
  });

  const marks = {
    'the line under the name': { follow: '' },
    'the Follow button alone': { label: '' },
    'Follow back': { label: '', follow: 'Follow back' },
    'another language': { label: 'Vorschläge für dich', follow: 'Folgen' },
    'a Reel with its sound named': { media: 'reel', audio: true },
  };
  for (const [name, more] of Object.entries(marks)) {
    test(`known by ${name}`, () => check(!shows(open('suggested', feed(friend(1), suggested('S1', more))), 'S1'), 'it shows'));
  }

  const kept = {
    'a post by two accounts, one of them new': { with: 'stranger_7', follow: 'Follow' },
    'a post by two accounts that Instagram calls suggested': { with: 'stranger_7', label: 'Suggested for you' },
    'a post by several accounts': { others: '2 others', follow: 'Follow' },
    'somebody followed': { follow: 'Following' },
    'words like the label in a caption': { words: 'Suggested for you' },
    'the word Follow in a caption': { words: 'Follow' },
  };
  for (const [name, more] of Object.entries(kept)) {
    test(`never hidden: ${name}`, () => check(shows(open('defaults', feed(friend(1, more), suggested('S1'), friend(2))), 'F1'), 'it is hidden'));
  }

  test('a post that was on the screen stays, whatever is learnt about it later', () => {
    const page = open('defaults', feed(friend(1), friend(2), friend(3)));
    page.touch();
    page.wait(1500);
    page.add(row(page, 'F1').querySelector('div div div div'), '<div role="button"><div>Follow</div></div>');
    page.wait(3000);
    check(shows(page, 'F1'), 'the post went away under the eyes');
  });

  for (const path of ['stranger_s1/', 'explore/tags/cats/', 'p/S1/', 'stranger_s1/p/S1/', 'explore/', 'reels/audio/12/', 'explore/search/keyword/']) {
    test(`everything shows on /${path}`, () => {
      const page = open('suggested', feed(friend(1), suggested('S1'), suggested('S2'), ...many(9, (i) => suggested(`T${i}`))), { url: HOME + path });
      page.wait(9000);
      ['F1', 'S1', 'S2'].forEach((id) => check(shows(page, id), `${id} is hidden`));
      check.is(0, totals(page)[4], 'the end is not claimed');
    });
  }

  test('switched off, nothing in the feed is touched', () => {
    const page = open('others', feed(friend(1), ...many(12, (i) => suggested(`S${i}`))));
    page.wait(9000);
    check(shows(page, 'S1') && shows(page, 'S12') && !spinnerIsAway(page), 'something is hidden');
    check.is(0, totals(page)[4], 'the end is not claimed');
  });

  test('nobody followed: the end is said and Instagram is not asked for more and more', () => {
    const page = open('defaults', feed());
    const list = pages(page, many(300, (i) => suggested(`S${i}`)));
    list.wait(8000);
    check(!page.all('article').some((a) => page.painted.has(a)), 'a suggestion was drawn');
    check(list.asked <= 4, `${list.asked} pages were fetched`);
    check(spinnerIsAway(page), 'the spinner is left standing');
    check.is(1, totals(page)[4], 'caught up');
  });

  test('the end is said when it comes into view, and pages stop there', () => {
    const page = open('defaults', feed());
    const list = pages(page, [...many(5, friend), ...many(200, (i) => suggested(`S${i}`))]);
    list.wait(3000);
    check.is(0, totals(page)[4], 'not at the top');
    [500, 1000, 1500, 1900].forEach((y) => { page.scrollTo(y); list.wait(1500); });
    many(5, (i) => check(shows(page, `F${i}`), `F${i} is gone`));
    check.is(1, totals(page)[4], 'caught up');
    const asked = list.asked;
    list.wait(20000);
    check(asked <= 5 && list.asked === asked, `${asked} pages, then ${list.asked}`);
  });

  // Whatever Instagram changes about its page, Crux may never empty a feed that then goes on loading.
  const role = (html) => html.replaceAll('<article>', '<div role="article">').replaceAll('</article>', '</div>');
  const plain = (html) => html.replaceAll('<article>', '<div class="post">').replaceAll('</article>', '</div>');
  const shapes = {
    'without a main element': [(html) => html.replace('<main role="main">', '<div>').replace('</main>', '</div>'), true],
    'with main as a role only': [(html) => html.replace('<main role="main">', '<div role="main">').replace('</main>', '</div>'), true],
    'with every post in boxes of its own': [(html) => html.replaceAll('<article>', '<div><div><article>').replaceAll('</article>', '</article></div></div>'), true],
    'with another kind of spinner': [(html) => html.replace('role="progressbar" data-visualcompletion="loading-state"', ''), true],
    'with posts that are articles by role only': [role, false],
    'with posts that are no articles at all': [plain, false],
  };
  for (const [name, [shape, hides]] of Object.entries(shapes)) {
    test(`a feed ${name}: ${hides ? 'it ends all the same' : 'everything shows'}, and it does not go on loading`, () => {
      const page = open('defaults', shape(feed()));
      const list = pages(page, [friend(1), ...many(300, (i) => suggested(`S${i}`))].map(shape));
      list.wait(12000);
      const first = page.$('a[href="/p/S1/"]').closest('article,[role="article"],.post');
      check.is(hides, !page.visible(first), 'the first suggestion is hidden');
      check(list.asked <= 4, `${list.asked} pages were fetched`);
      check.is(hides ? 1 : 0, totals(page)[4], 'caught up');
    });
  }

  test('one followed post in seven: a finger brings the next pages, time alone does not', () => {
    const page = open('defaults', feed());
    const list = pages(page, many(400, (i) => (i % 7 === 1 ? friend(i) : suggested(`S${i}`))));
    list.wait(10000);
    const before = list.asked;
    check(before <= 6, `${before} pages without a touch`);
    [400, 900, 1500, 2100, 2700, 3300].forEach((y) => { page.scrollTo(y); list.wait(1500); });
    check(list.asked > before, 'scrolling brings more');
    check(shows(page, 'F1') && shows(page, 'F8') && shows(page, 'F15'), 'the followed posts show');
    check(!many(6, (i) => row(page, `S${i + 1}`)).some((r) => page.painted.has(r)), 'a suggestion was drawn');
  });

  test('Following: after the notice and the heading also posts without a mark go, but not a friend\'s', () => {
    const unmarked = (i) => post({ id: `N${i}`, by: `stranger_n${i}` });
    const page = open('defaults', feed(...many(4, friend), caughtUp, heading, suggested('S1'), ...many(9, unmarked), post({ id: 'F9', by: 'friend_1' })), { url: FOLLOWING });
    many(4, (i) => check(shows(page, `F${i}`), `F${i} is gone`));
    many(9, (i) => check(!shows(page, `N${i}`), `N${i} shows`));
    check(shows(page, 'F9'), 'a post by somebody seen before the notice stays');
    check(page.visible(page.$('a[href*="past_posts"]')), 'the notice and its link stay');
  });

  test('posts without a mark stay where there is no notice before them', () => {
    const page = open('defaults', feed(...many(3, friend), suggested('S1'), ...many(5, (i) => post({ id: `N${i}`, by: `stranger_n${i}` }))));
    many(5, (i) => check(shows(page, `N${i}`), `N${i} is hidden`));
  });

  test('new posts by people followed take the end back', () => {
    const page = open('defaults', feed(friend(1), ...many(12, (i) => suggested(`S${i}`))));
    page.scrollTo(200);
    page.wait(4000);
    check.is(1, totals(page)[4], 'caught up');
    page.add(page.$('#list'), many(3, friend, 20).join(''));
    page.wait(2500);
    check(shows(page, 'F20') && !spinnerIsAway(page), 'the new posts show and Instagram may fetch more');
    check.is(0, totals(page)[4], 'no longer');
  });

  test('a page over the feed ends the message and leaves the feed as it is', () => {
    const page = open('defaults', feed(friend(1), ...many(12, (i) => suggested(`S${i}`))));
    page.wait(4000);
    check.is(1, totals(page)[4], 'caught up');
    page.go(`${HOME}p/F1/`);
    page.add(page.$('main'), '<i></i>');
    page.wait(2500);
    check.is(0, totals(page)[4], 'not on another page');
    check.is(1, page.boxOf(row(page, 'S1')).height, 'a hidden post stays folded');
    page.go(HOME);
    page.add(page.$('main'), '<i></i>');
    page.wait(2500);
    check.is(1, totals(page)[4], 'again when back');
  });

  test('asked for at the end, the suggestions show from there on, and nothing above them moves', () => {
    const page = open('defaults', feed());
    const list = pages(page, [friend(1), suggested('M1'), friend(2), post({ id: 'A1', by: 'brand', ad: true }), friend(3), ...many(60, (i) => (i === 3 ? post({ id: 'A2', by: 'brand', ad: true }) : suggested(`S${i}`)))]);
    list.wait(2000);
    [500, 900].forEach((y) => { page.scrollTo(y); list.wait(1500); });
    check.is(1, totals(page)[4], 'caught up');
    const asked = list.asked, place = page.boxOf(row(page, 'F3')).top;
    check.is(false, page.run(script('ask')), 'the page took the word');
    page.paint();
    check(['S1', 'S2', 'S6', 'S9'].every((id) => shows(page, id)), 'the suggestions after the end show');
    check.is(1, page.boxOf(row(page, 'M1')).height, 'one between the posts read stays folded');
    check.is(place, page.boxOf(row(page, 'F3')).top, 'where the last post stands');
    page.all('a[href^="/ads/"]').forEach((a) => check.is(1, page.boxOf(a.closest('article')).height, 'an advert stays folded'));
    check(!spinnerIsAway(page), 'the spinner is back');
    page.wait(1500);
    check.is(0, totals(page)[4], 'the end is no longer claimed');
    for (let i = 0; i < 3; i++) { page.scrollTo(page.scroll + page.boxOf(page.$('#spinner')).top - 900); list.wait(1500); }
    check(list.asked > asked && shows(page, 'S48'), `more come as the person goes on: ${asked} pages, then ${list.asked}`);
    page.scrollTo(0);
    page.wait(3000);
    check.is(1, page.boxOf(row(page, 'M1')).height, 'and it still is folded afterwards');
    check.is(0, totals(page)[4], 'the end is not claimed again');
  });

  test('asked for with nobody followed, the suggestions show', () => {
    const page = open('defaults', feed());
    const list = pages(page, many(60, (i) => suggested(`S${i}`)));
    list.wait(8000);
    check.is(false, page.run(script('ask')), 'the page took the word');
    list.wait(1500);
    check(many(20, (i) => i).every((i) => shows(page, `S${i}`)) && !spinnerIsAway(page), 'they are still hidden');
    check(list.asked <= 4, `${list.asked} pages without a touch`);
    check.is(0, totals(page)[4], 'the end is not claimed');
  });

  test('asked for with videos off, the suggestions show and videos stay away', () => {
    const page = open(['calm'], feed(friend(1), ...many(12, (i) => suggested(`S${i}`, { media: i % 2 ? 'video' : '' }))));
    page.wait(4000);
    page.run(script('ask'));
    page.wait(1500);
    check.is([false, true, false, true], [1, 2, 3, 4].map((i) => shows(page, `S${i}`)), 'what shows');
  });

  test('a page over the feed leaves the asked for suggestions open', () => {
    const page = open('defaults', feed(friend(1), ...many(12, (i) => suggested(`S${i}`))));
    page.wait(4000);
    page.run(script('ask'));
    for (const url of [`${HOME}stranger_s1/`, HOME]) { page.go(url); page.add(page.$('main'), '<i></i>'); page.wait(2500); }
    check(shows(page, 'S1') && shows(page, 'S11'), 'hidden again');
    check.is(0, totals(page)[4], 'the end is not claimed');
  });

  test('nobody listens where there is no feed or the switch is off, and the app can tell', () => {
    check.is(true, open('others', feed(friend(1))).run(script('ask')), 'the switch is off');
    check.is(true, open('defaults', feed(friend(1)), { url: `${HOME}friend_1/` }).run(script('ask')), 'a profile');
  });

  test('a site that fetches on and on all the same: the suggestions show again', () => {
    const page = open('defaults', feed(friend(1)));
    for (let i = 0; i < 8; i++) { page.add(page.$('#list'), many(10, (n) => suggested(`S${i}x${n}`)).join('')); page.wait(400); }
    page.wait(2500);
    check(shows(page, 'S7x5'), 'still hidden');
    check.is(0, totals(page)[4], 'and nothing is claimed');
  });

  test('videos off: posts with a video or a Reel go on the home feed only', () => {
    const items = feed(friend(1), friend(2, { media: 'video' }), friend(3, { media: 'reel' }), friend(4));
    const page = open('videos', items);
    check.is([true, false, false, true], [1, 2, 3, 4].map((i) => shows(page, `F${i}`)), 'what shows');
    const profile = open('videos', items, { url: `${HOME}friend_1/` });
    check.is([true, true, true, true], [1, 2, 3, 4].map((i) => shows(profile, `F${i}`)), 'what shows on a profile');
    page.wait(9000);
    check.is(0, totals(page)[4], 'hidden videos are not the end of the feed');
  });
};
