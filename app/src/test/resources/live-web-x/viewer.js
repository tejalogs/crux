'use strict';
// X's full-screen video viewer stays on the video that was opened, in both of X's clients. What a
// finger really does there was tried in a real Chromium; here is the rest.
module.exports = ({ test, check, open, totals, app, rows, post, oldApp, oldPost, cell }) => {
  const feed = () => app(rows(post({ by: 'ann', id: '1', media: 'video' }), post({ by: 'bob', id: '2' })));
  const pages = (inner = '') => ['0', '1'].map((n) => `<div class="h-full snap-start" data-n="${n}" h="800"><video></video>${n === '0' ? inner : ''}</div>`).join('');
  const parts = '<div class="caption" h="100">Words</div><div role="slider" class="bar" h="20"><span></span></div><textarea></textarea>';
  const next = (cls = 'snap-y snap-mandatory overflow-y-auto') => `<div data-immersive-viewer="" class="fixed"><div class="${cls}" id="list" h="800">${pages(parts)}</div><div class="replies" id="replies" h="300">Replies</div></div>`;
  const old = `<div aria-modal="true" role="dialog"><div data-testid="vss-scroll-view" id="list" h="800">${pages(parts)}</div></div>`;
  const viewer = (html, options = {}) => {
    const page = open(options.on || 'XVideoViewer', html, { cookie: 'lang=en; twid=u%3D42', url: 'https://x.com/ann/status/1/mediaviewer', ...options });
    const list = page.$('#list');
    // Two pages of 800, unless a case says otherwise.
    if (list) { list.scrollTop = 0; Object.defineProperty(list, 'scrollHeight', { value: options.long || 1600 }); }
    return page;
  };
  const both = [['newer', feed() + next()], ['older', oldApp(cell(oldPost({ by: 'ann', id: '1', media: 'video' }))) + old]];
  /** Whether something here may no longer be scrolled up and down. (The engine gives links and buttons a touch-action too.) */
  const isHeld = (page, e) => page.own(e, 'overflow-y') === 'hidden' || /pan-x/.test(page.own(e, 'touch-action'));
  /** One finger from a to b, [x, y], on what `selector` finds. */
  const swipe = (page, selector, a, b, fingers = 1) => {
    const at = ([x, y]) => ({ clientX: x, clientY: y }), target = page.$(selector);
    const down = page.fire('touchstart', target, { touches: Array(fingers).fill(at(a)) });
    const move = page.fire('touchmove', target, { touches: Array(fingers).fill(at(b)) });
    const up = page.fire('touchend', target, { changedTouches: [at(b)] });
    page.wait(1000);
    return [down, move, up].some((e) => e.defaultPrevented);
  };

  both.forEach(([client, html]) => {
    test(`the ${client} client's viewer stands still, and only that`, () => {
      const page = viewer(html), list = page.$('#list');
      check.is('hidden', page.computed(list, 'overflow-y'), 'its list');
      check.is('pan-x pinch-zoom', page.computed(list, 'touch-action'), 'what a finger may still do there');
      const others = page.all('body *').filter((e) => e !== list && isHeld(page, e));
      check.is(0, others.length, 'other things held');
      check(page.all('body *').filter((e) => e.localName !== 'style').every((e) => page.visible(e)), 'something is hidden');
    });
    test(`a swipe to the next video in the ${client} client is counted, nothing else is`, () => {
      const page = viewer(html), n = () => totals(page)[3];
      check(!swipe(page, '#list video', [200, 600], [205, 200]), 'a touch was taken from the page');
      check.is(1, n(), 'one swipe up');
      swipe(page, '#list video', [200, 400], [204, 390]);
      swipe(page, '#list video', [50, 400], [300, 340]);
      swipe(page, '#list .bar', [50, 700], [60, 500]);
      swipe(page, '#list video', [200, 600], [200, 200], 2);
      check.is(1, n(), 'a tap, a move aside, the bar of the player, two fingers');
      swipe(page, '#list video', [200, 200], [200, 600]);
      check.is(1, n(), 'pulling the first video down, which closes it');
      page.$('#list').scrollTop = 800;
      swipe(page, '#list video', [200, 200], [200, 600]);
      check.is(2, n(), 'back to the one before');
    });
  });
  test('a swipe up where no video comes after is not counted', () => {
    const one = viewer(feed() + next(), { long: 800 });
    swipe(one, '#list video', [200, 600], [200, 200]);
    check.is(0, totals(one)[3], 'with a single video');
    const last = viewer(feed() + next());
    last.$('#list').scrollTop = 800;
    swipe(last, '#list video', [200, 600], [200, 200]);
    check.is(0, totals(last)[3], 'on the last one');
    swipe(last, '#list video', [200, 200], [200, 600]);
    check.is(1, totals(last)[3], 'back from the last one');
  });
  test('a caption that scrolls by itself is not a swipe', () => {
    const page = viewer(feed() + next()), caption = page.$('.caption');
    Object.defineProperty(caption, 'scrollHeight', { value: 500 });
    caption.style.setProperty('overflow-y', 'auto');
    swipe(page, '.caption', [200, 600], [200, 200]);
    check.is(0, totals(page)[3], 'swipes');
  });
  test('a list that moved after all is not counted as held', () => {
    const page = viewer(feed() + next()), video = page.$('#list video');
    page.fire('touchstart', video, { touches: [{ clientX: 200, clientY: 600 }] });
    page.$('#list').scrollTop = 800;
    page.fire('touchend', video, { changedTouches: [{ clientX: 200, clientY: 200 }] });
    page.wait(1000);
    check.is(0, totals(page)[3], 'swipes');
  });
  test('keys that turn the page do nothing in the viewer and work everywhere else', () => {
    const page = viewer(feed() + next());
    const held = (key, selector, more = {}) => page.fire('keydown', page.$(selector), { key, ...more }).defaultPrevented;
    ['ArrowDown', 'ArrowUp', 'PageDown', 'PageUp', 'j', 'k'].forEach((key) => {
      check(held(key, '#list'), `${key} in the viewer`);
      check(!held(key, '[data-href="/bob/status/2"]'), `${key} in the feed`);
      check(!held(key, '.bar'), `${key} on the bar of the player`);
    });
    [' ', 'Enter', 'Escape', 'm', 'l', 'ArrowLeft', 'ArrowRight'].forEach((key) => check(!held(key, '#list'), `${key} was taken`));
    check(!held('j', '#list', { ctrlKey: true }), 'a shortcut was taken');
    page.document.activeElement = page.$('textarea');
    check(!held('j', 'textarea'), 'a letter was taken from a reply');
  });
  test('a viewer whose class names changed is found by how it scrolls', () => {
    const page = viewer(feed() + next('a1 b2').replace('id="list"', 'id="list" style="overflow-y:auto;scroll-snap-type:y mandatory"')), list = page.$('#list');
    check.is('hidden', page.computed(list, 'overflow-y'), 'its list');
    swipe(page, '#list video', [200, 600], [200, 200]);
    check.is(1, totals(page)[3], 'a swipe');
    check.is('', page.own(page.$('#replies'), 'overflow-y'), 'the replies beside it');
  });
  test('a viewer opened later is held too, and Home is free again after it', () => {
    const page = viewer(feed(), { url: 'https://x.com/home' });
    const box = page.document.createElement('div');
    box.innerHTML = next();
    page.change(() => { page.document.body.appendChild(box); });
    check.is('hidden', page.computed(page.$('#list'), 'overflow-y'), 'the list');
    page.change(() => { box.remove(); });
    page.wait(3000);
    check.is(0, page.all('body *').filter((e) => isHeld(page, e)).length, 'things still held');
    swipe(page, '[data-href="/ann/status/1"]', [200, 600], [200, 200]);
    check.is(0, totals(page)[3], 'scrolling Home counted');
  });
  test('without the switch the viewer is as X made it', () => {
    const page = viewer(feed() + next(), { on: 'XPromoted' });
    check.is('', page.own(page.$('#list'), 'overflow-y'), 'its list');
    check(!page.fire('keydown', page.$('#list'), { key: 'ArrowDown' }).defaultPrevented, 'a key was taken');
    swipe(page, '#list video', [200, 600], [200, 200]);
    check.is(0, totals(page)[3], 'swipes');
    check.is([], page.writes, 'saved');
  });
  test('X\'s own "go on with the next video" goes off for the person signed in, once', () => {
    const writes = (options) => viewer(feed(), { url: 'https://x.com/home', ...options }).writes;
    check.is([['immersive.auto_advance.42', 'false']], writes({}), 'the first time');
    check.is([], writes({ storage: { 'immersive.auto_advance.42': 'false' } }), 'once it is off');
    check.is([['immersive.auto_advance.42', 'false']], writes({ storage: { 'immersive.auto_advance.42': 'true', 'immersive.auto_advance.7': 'true' } }), 'when X has it on');
    check.is([['immersive.auto_advance.logged_out', 'false']], writes({ cookie: 'lang=en' }), 'signed out');
  });
};
