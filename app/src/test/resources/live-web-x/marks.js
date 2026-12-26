'use strict';
// How the engine treats a list that re-uses its rows, tried with X's switches on X's newer client.
module.exports = ({ test, check, open, totals, app, rows, row, post, person, whoToFollow, quoted, trend }) => {
  const feed = (n, from = 1) => Array.from({ length: n }, (_, i) => post({ by: `p${from + i}`, id: String(1000 + from + i) }));
  const li = (page, i) => page.$(`li[data-index="${i}"]`);
  // Our marks: every data attribute the made-up client does not write itself.
  const own = /^data-(index|key|href|slot|testid|icon|navigation-stop|post-avatar|engagement-action|pinned-timeline|ad-disclosure)$/;
  const marks = (page) => page.all('li').flatMap((l) => [l, ...l.descendants()]).filter((e) => [...e.attrs.keys()].some((k) => k.startsWith('data-') && !own.test(k)));

  for (const has of [true, false]) {
    const where = has ? '' : ' without :has()';
    for (const [ad, early] of ['link', 'boxed', 'id', 'disclosure', 'boosted', 'domain'].flatMap((ad) => [[ad, false], [ad, true]])) {
      test(`an advert (${ad}) that is there from the start is never painted${where}${early ? ', though the script came before any element' : ''}`, () => {
        const page = open('XPromoted', app(rows(...feed(3), post({ by: 'shop', id: '5', ad }), ...feed(3, 10))), { has, early });
        const box = page.$('[data-href="/shop/status/5"]');
        check(box && !page.painted.has(box) && box.descendants().every((e) => !page.painted.has(e)), 'the advert was painted');
        check.is(1, page.height('li[data-index="3"]'), 'height of its row');
        check(page.sees('[data-href="/p1/status/1001"]') && page.sees('[data-href="/p10/status/1010"]'), 'the posts around it show');
      });
    }
    test(`a page that drops the stylesheet while it builds itself anew shows no advert${where}`, () => {
      const page = open('XPromoted', app(rows(...feed(2), post({ by: 'shop', id: '5', ad: 'link' }), ...feed(2, 10))), { has });
      page.painted.clear();
      page.change(() => { page.all('style').forEach((e) => e.remove()); });
      check(!page.painted.has(page.$('[data-href="/shop/status/5"]')), 'the advert was painted');
      check(page.painted.has(page.$('[data-href="/p1/status/1001"]')), 'the posts show');
    });
    test(`a row that held an advert shows the next post put into it${where}`, () => {
      const page = open('XPromoted', app(rows(...feed(3), post({ by: 'shop', id: '5', ad: 'link' }))), { has });
      const r = li(page, 3);
      check.is(1, page.boxOf(r).height, 'the advert is folded');
      page.change(() => { r.innerHTML = post({ by: 'bea', id: '77' }); });
      check(page.sees('[data-href="/bea/status/77"]'), 'the new post shows');
      check.is(200, page.boxOf(r).height, 'at its full height');
      check.is(0, marks(page).length, 'marks left behind');
    });
    test(`an advert put into a row that held a post is folded before it is painted${where}`, () => {
      const page = open('XPromoted', app(rows(...feed(4))), { has });
      const r = li(page, 1);
      page.touch();
      page.change(() => { r.innerHTML = post({ by: 'shop', id: '5', ad: 'link' }); });
      check(!page.painted.has(page.$('[data-href="/shop/status/5"]')), 'it was painted');
      check.is(1, page.boxOf(r).height, 'height of the row');
    });
  }

  test('new content is told by its key and address alone, when the elements stay', () => {
    const page = open('XPromoted', app(rows([post({ by: 'shop', id: '5', ad: 'link' }), 'promoted-tweet-5'], ...feed(2))));
    const r = li(page, 0);
    check.is(1, page.boxOf(r).height, 'folded');
    page.change(() => {
      r.setAttribute('data-key', 'tweet-9');
      const box = r.firstElementChild;
      box.setAttribute('data-href', '/bea/status/9');
      box.querySelectorAll('a.x-link').forEach((a) => { if (a.textContent === 'Ad') a.remove(); });
    });
    check(page.visible(r.firstElementChild), 'the next post shows');
  });

  for (const touched of [true, false]) {
    test(`a label that comes late to an advert on the screen blanks it and moves nothing (${touched ? 'while being read' : 'before any touch'})`, () => {
      const page = open('XPromoted', app(rows(...feed(2), post({ by: 'shop', id: '5' }), ...feed(3, 10))));
      if (touched) page.touch();
      const box = page.$('[data-href="/shop/status/5"]'), below = page.top('[data-href="/p10/status/1010"]');
      check(page.visible(box), 'it shows as a post at first');
      // X draws the author line anew: the label comes and the age goes.
      page.change(() => { const s = box.querySelector('[data-slot="xds-menu-trigger"]'); box.querySelector('.x-middot-group a[href*="/status/"]').remove(); s.parentElement.insertBefore(parseOne(page, '<a class="x-link" href="/shop">Ad</a>'), s); });
      check(!page.visible(box), 'the advert is gone from view');
      check.is(200, page.boxOf(box).height, 'and keeps its height');
      check.is(below, page.top('[data-href="/p10/status/1010"]'), 'so the post below stays where it is');
      page.wait(5000);
      check.is(below, page.top('[data-href="/p10/status/1010"]'), 'also later');
      check.is(1, totals(page)[0], 'counted once');
    });
  }

  test('something else that comes late folds before a touch, and is only blanked under the eyes', () => {
    const fill = (page) => page.change(() => { li(page, 1).innerHTML = `${whoToFollow()}`; });
    const calm = open('XWhoToFollow', app(rows(...feed(5))));
    const late = (page) => {
      li(page, 1).innerHTML = `<div><div h="40"><h2>For you</h2></div>${person('dee')}</div>`;
      page.settle(); page.paint();
      page.change(() => { li(page, 1).firstElementChild.appendChild(parseOne(page, '<a href="/i/connect_people">Show more</a>')); });
    };
    late(calm);
    check.is(1, calm.height('li[data-index="1"]'), 'folded, nobody has touched the page');
    const read = open('XWhoToFollow', app(rows(...feed(5))));
    read.touch();
    late(read);
    check(read.height('li[data-index="1"]') > 100, 'blanked at full height');
    check(!read.visible(li(read, 1).firstElementChild), 'but out of view');
    const fresh = open('XWhoToFollow', app(rows(...feed(5))));
    fresh.touch();
    fill(fresh);
    check.is(1, fresh.height('li[data-index="1"]'), 'a box that was never on the screen folds at once');
  });

  test('a switch that would take nearly every row pauses itself and gives everything back', () => {
    const ads = Array.from({ length: 8 }, (_, i) => post({ by: `q${i}`, id: String(500 + i), ad: 'link' }));
    const page = open(['XPromoted'], app(rows(...ads, post({ by: 'ann', id: '900' }))));
    check(page.sees('[data-href="/q0/status/500"]') && page.sees('[data-href="/q7/status/507"]'), 'everything shows again');
    check.is(0, marks(page).length, 'marks left behind');
    page.wait(3000);
    check.is(0, totals(page)[0], 'and nothing stays counted');
    check.is(1, page.sent.filter((m) => /:\d+$/.test(m.text) && !/,/.test(m.text)).length, 'the app is told once');
  });

  test('the other switches go on when one is paused', () => {
    const ads = Array.from({ length: 8 }, (_, i) => post({ by: `q${i}`, id: String(500 + i), ad: 'link' }));
    const page = open('defaults', app(rows(...ads, whoToFollow())));
    check(page.sees('[data-href="/q0/status/500"]'), 'the adverts show again');
    check(!page.sees('a[href^="/i/connect_people"]'), 'accounts to follow stay hidden');
  });

  test('a few adverts among few rows pause nothing', () => {
    const page = open('XPromoted', app(rows(post({ by: 'a', id: '1', ad: 'link' }), post({ by: 'b', id: '2', ad: 'link' }), post({ by: 'c', id: '3' }))));
    check(!page.sees('[data-href="/a/status/1"]') && !page.sees('[data-href="/b/status/2"]'), 'both are hidden');
  });

  test('only the advert goes from a row that holds a whole thread', () => {
    const page = open('XPromoted', app(rows(`<div>${post({ by: 'ann', id: '1' })}${post({ by: 'shop', id: '2', ad: 'link' })}${post({ by: 'bob', id: '3' })}</div>`, ...feed(2, 10))));
    check(page.sees('[data-href="/ann/status/1"]') && page.sees('[data-href="/bob/status/3"]'), 'the replies stay');
    check(!page.sees('[data-href="/shop/status/2"]'), 'the advert goes');
    check.is(400, page.height('li[data-index="0"]'), 'and leaves no gap');
    page.wait(1000);
    check.is(1, totals(page)[0], 'one advert counted');
  });

  test('a page with nothing to hide is left exactly as it is', () => {
    const page = open('all', app(rows(...feed(6), post({ by: 'dan', id: '88', media: 'photo', quote: quoted() })), { bar: '' }));
    check.is(0, marks(page).length, 'marks');
    check(page.all('main *').filter((e) => e.localName !== 'style').every((e) => page.visible(e)), 'something is hidden');
    page.wait(3000);
    check.is([0, 0], totals(page).slice(0, 2), 'nothing counted');
  });

  test('the same advert coming back is counted once, another one again', () => {
    const page = open('XPromoted', app(rows(...feed(3), post({ by: 'shop', id: '5', ad: 'link' }))));
    const r = li(page, 3);
    const put = (html) => { page.change(() => { r.innerHTML = html; }); page.wait(1000); };
    check.is(1, totals(page)[0], 'the first');
    put(post({ by: 'bea', id: '77' }));
    put(post({ by: 'shop', id: '5', ad: 'link' }));
    check.is(1, totals(page)[0], 'the same again');
    put(post({ by: 'deli', id: '6', ad: 'link' }));
    check.is(2, totals(page)[0], 'a different one');
  });

  test('posts seen are counted in re-used rows, never a hidden one', () => {
    const page = open('XPromoted', app(rows(post({ by: 'ann', id: '1', h: 300 }), post({ by: 'shop', id: '5', ad: 'link' }), post({ by: 'bob', id: '2', h: 300 }))));
    page.look(); page.wait(1000);
    check.is(2, totals(page)[2], 'the two posts in the middle');
    page.change(() => { li(page, 0).innerHTML = post({ by: 'cat', id: '3', h: 300 }); });
    page.wait(3000); page.look(); page.wait(1000);
    check.is(3, totals(page)[2], 'and the one put into the first row');
  });

  test('posts are counted while somebody scrolls on and on, before any scan can run', () => {
    const page = open('XPromoted', app(rows(...Array.from({ length: 4 }, (_, i) => post({ by: `p${i}`, id: String(1 + i), h: 300 })))));
    page.look();
    const list = page.$('ul');
    for (let n = 0; n < 6; n++) {
      // The finger is on the screen all the time, and each post is there for a moment only.
      page.fire('touchmove', page.document.body, { touches: [{ clientX: 200, clientY: 400 }] });
      page.fire('scroll', page.document);
      page.change(() => { list.innerHTML = rows(post({ by: 'shop', id: String(80 + n), ad: 'link' }), post({ by: 'x', id: String(100 + n), h: 700 })); });
      page.look();
      page.wait(200);
    }
    page.wait(3000);
    check.is([6, 8], [totals(page)[0], totals(page)[2]], 'adverts, and posts: two at first and then six');
  });

  // ---- a photo, the composer and other layers over the page ----
  const LAYERS = ['/p1/status/1001/photo/1', '/p1/status/1001/video/1', '/p1/status/1001/mediaviewer', '/compose/post', '/p1/status/1001/analytics', '/i/spaces/1abc/peek', '/a/new/one'];
  /** Opens a layer at an address of its own, does something under it, and closes it again. */
  const layer = (page, path, under = () => {}) => {
    const home = page.window.location.href, box = page.document.createElement('div');
    page.touch();
    page.go(`https://x.com${path}`);
    page.change(() => { page.document.body.appendChild(box); });
    page.wait(4000);
    under();
    page.touch();
    page.go(home);
    page.change(() => { box.remove(); });
    page.wait(4000);
  };
  const discover = () => rows(post({ by: 'ann', id: '100', opened: true }), post({ by: 'bob', id: '101' }), '<div h="40"><h2>Discover more</h2></div>', ...feed(12, 200));
  for (const [where, url, html] of [
    ['Home', 'https://x.com/home', () => app(rows(...feed(3), whoToFollow(), `<div>${trend(1)}${trend(2)}</div>`, post({ by: 'shop', id: '5', ad: 'link' }), ...feed(3, 10)))],
    ['a post\'s page', 'https://x.com/ann/status/100', () => app(discover(), { bar: '' })],
  ]) test(`what is hidden on ${where} stays so behind a layer, nothing moves, and nothing is counted again`, () => {
    const page = open('all', html(), { url });
    // The look that counts what the stylesheet hides by itself comes a little later.
    page.wait(20000);
    const state = () => page.all('li').map((l) => [page.top(`li[data-index="${l.getAttribute('data-index')}"]`), page.boxOf(l).height, l.descendants().filter((e) => page.visible(e)).length]);
    const before = state(), counted = totals(page);
    check(counted[1] > 0, 'something is hidden to begin with');
    LAYERS.forEach((path) => {
      layer(page, path, () => check.is(before, state(), `behind ${path}`));
      check.is(before, state(), `after ${path}`);
      check.is(counted, totals(page), `the counts after ${path}`);
    });
  });
  test('an advert put into a row while a layer is open is hidden and counts', () => {
    const page = open('XPromoted', app(rows(...feed(3), post({ by: 'shop', id: '5', ad: 'link' }))));
    layer(page, '/compose/post', () => page.change(() => { li(page, 3).innerHTML = post({ by: 'deli', id: '6', ad: 'link' }); }));
    check(!page.sees('[data-href="/deli/status/6"]'), 'it shows');
    check.is(2, totals(page)[0], 'adverts');
  });
  test('another page in the same list is judged by its own address', () => {
    const page = open(['all'], app(rows(...feed(3), `<div>${trend(1)}${trend(2)}</div>`)));
    check(!page.sees('[data-href="/i/trending/1"]'), 'hidden on Home');
    page.go('https://x.com/explore');
    page.change(() => { page.$('ul').innerHTML = rows(`<div>${trend(1)}${trend(2)}</div>`, trend(3), trend(4)); });
    page.wait(3000);
    [1, 2, 3, 4].forEach((n) => check(page.sees(`[data-href="/i/trending/${n}"]`), `trend ${n} is hidden on Explore`));
    page.go('https://x.com/i/connect_people');
    page.change(() => { page.$('ul').innerHTML = rows(whoToFollow()); });
    page.wait(3000);
    check(page.sees('[data-href="/dee"]'), 'an account is hidden on the page of accounts');
  });
  test('the same advert on another page counts once, another heading there again', () => {
    const page = open('all', app(rows(...feed(3), post({ by: 'shop', id: '5', ad: 'link' }), whoToFollow())));
    page.wait(20000);
    const first = totals(page);
    page.go('https://x.com/ann/status/100');
    page.change(() => { page.$('ul').innerHTML = rows(post({ by: 'ann', id: '100', opened: true }), post({ by: 'shop', id: '5', ad: 'link' }), whoToFollow()); });
    page.wait(4000);
    check.is([1, first[1] + 1], totals(page).slice(0, 2), 'adverts, other things');
  });

  test('a public list hides its row in the same way, and lets go of it', () => {
    const page = open('lists', app(rows(...feed(4), post({ by: 'shop', id: '5', ad: 'id', role: 'article' }))));
    const r = li(page, 4), box = r.firstElementChild;
    check(!page.visible(box), 'hidden by the list');
    page.change(() => { box.setAttribute('data-href', '/bea/status/9'); box.querySelector('[id$="-promoted"]').remove(); });
    page.wait(3000);
    check(page.visible(box), 'another post in the same box shows');
    check.is('', box.getAttribute('style') || '', 'no style was left on it');
    page.change(() => { box.setAttribute('data-href', '/deli/status/12'); box.querySelector('article').appendChild(parseOne(page, '<span id="_r_12-promoted">Ad</span>')); });
    page.wait(3000);
    check(!page.visible(box), 'the next advert in that box goes too');
  });

  test('a list rule that hides whole rows keeps one pixel of each', () => {
    const page = open('lists', app(rows(...feed(4), post({ by: 'shop', id: '5', ad: 'domain' }))).replace('<ul class="list">', '<div id="urt:home"><ul class="list">').replace('</ul>', '</ul></div>'));
    page.all('a[target="_blank"]').forEach((a) => a.setAttribute('href', 'https://shop.example/?twclid=1'));
    page.settle();
    check.is(1, page.height('li[data-index="4"]'), 'height of the row');
    check(!page.sees('[data-href="/shop/status/5"]'), 'the advert is gone');
  });

  test('nothing is written on a row but one attribute with a random name', () => {
    const page = open('all', app(rows(...feed(3), post({ by: 'shop', id: '5', ad: 'link' }))));
    const r = li(page, 3), names = [...r.attrs.keys()].filter((k) => !['data-index', 'style'].includes(k));
    check.is(1, names.length, 'attributes added');
    check(!/crux|cx/i.test(names[0]) && !/crux|cx/i.test(r.getAttribute(names[0])), 'a name that gives Crux away');
    check.is('position:absolute;transform:translateY(0px)', r.getAttribute('style'), 'X\'s own style');
    check(!page.document.descendants().some((e) => e.style.map.size && e.localName !== 'li'), 'a style was set');
  });

  function parseOne(page, html) { const box = page.document.createElement('div'); box.innerHTML = html; const e = box.firstElementChild; e.remove(); return e; }
};
