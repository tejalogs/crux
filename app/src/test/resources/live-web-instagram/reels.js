'use strict';
// The opened Reel: it plays, it can be tapped, and no swipe leads to another one.
module.exports = ({ test, check, open, totals, reel, player, reelPage, chat, layer, comments, caption, pictures, feed, post, FULL }) => {
  const at = (path) => ({ url: `https://www.instagram.com${path}` });
  const REEL = at('/reels/AAA/');
  const three = (more) => reel('AAA', more) + reel('BBB', { at: '0,800,412,800' }) + reel('CCC', { at: '0,1600,412,800' });
  const UP = [0, -300];
  const SIDE = [-250, 10];
  const held = (page) => page.all('div').filter((e) => page.computed(e, 'overflow-y') === 'hidden' && e.id === 'player').length === 1;
  const swiped = (page) => { page.wait(1500); return totals(page)[3]; };
  const surface = (page) => page.$('.surface');
  // A finger as the browser sends it: moved sideways, up or down, and for a tap.
  const ALL = ['pointerdown', 'touchstart', 'pointermove', 'touchmove', 'pointerup', 'touchend'];
  const SCROLL = ['pointerdown', 'touchstart', 'pointermove', 'touchmove', 'pointercancel', 'touchend'];
  // What a player that needs touches hears of a swipe up: one move, so that it is no long press, and no end far away.
  const CUT = ['pointerdown', 'touchstart', 'pointermove', 'touchmove', 'pointercancel'];
  const TAP = ['pointerdown', 'touchstart', 'pointerup', 'touchend', 'click'];

  const isHeld = (page, target = surface(page)) => {
    const s = page.swipe(target, ...UP);
    check.is(SCROLL, s.seen, 'what the site sees of a swipe up');
    check(!s.scrolls, 'the browser may scroll');
    check.is(TAP, page.tap(target), 'what the site sees of a tap');
  };
  /** A player that a script moves gets no touches: no browser ends those when a finger moves up. */
  const isHeldFromScript = (page, target = surface(page)) => {
    check.is(['pointerdown', 'pointermove', 'pointercancel'], page.swipe(target, ...UP).seen, 'what the site sees of a swipe up');
    check.is(['pointerdown', 'pointerup', 'click'], page.tap(target), 'what the site sees of a tap');
  };
  const isFree = (page, target) => {
    const s = page.swipe(target, ...UP);
    check.is(SCROLL, s.seen, 'what the site sees of a swipe up');
    check(s.scrolls, 'the browser may not scroll');
  };

  test('a player that snaps from Reel to Reel is held, and each held swipe counts once', () => {
    const page = open('reels', reelPage(player(three())), REEL);
    check(held(page), 'the list still scrolls');
    isHeld(page);
    check.is(1, swiped(page), 'swipes stopped');
    page.swipe(surface(page), 0, 300);
    check.is(2, swiped(page), 'one down as well');
  });
  test('a player that a script moves is held', () => {
    const page = open('reels', reelPage(`<div style="overflow:hidden" at="${FULL}">${three()}</div>`), REEL);
    isHeldFromScript(page);
    check.is(1, swiped(page), 'swipes stopped');
  });
  test('a script that wants the finger to itself hears of its end all the same', () => {
    const page = open('reels', reelPage(`<div id="moved" style="overflow:hidden;touch-action:none" at="${FULL}">${three()}</div>`), REEL);
    isHeldFromScript(page);
    page.go('https://www.instagram.com/');
    page.change(() => {});
    page.add(page.$('main'), '<i></i>');
    page.wait(400);
    check.is('none', page.computed(page.$('#moved'), 'touch-action'), 'what a finger may do there afterwards');
  });
  test('a list that a script moves is no list that the browser scrolls', () => {
    const page = open('reels', reelPage(player(three(), 'overflow:hidden;scroll-snap-type:y mandatory')), REEL);
    isHeldFromScript(page);
  });
  test('the first Reel alone, before more are loaded, is held', () => isHeld(open('reels', reelPage(player(reel('AAA'))), REEL)));
  for (const path of ['/reel/AAA/', '/reels/AAA/?x=1', '/ann/reel/AAA/', '/reel/AAA/comments/']) {
    test(`held under ${path}`, () => isHeld(open('reels', reelPage(player(three())), at(path))));
  }

  const overChat = {
    'a list that snaps': player(three()),
    'one that a script moves': three(),
    'one Reel alone': reel('AAA') + '<a href="/reels/AAA/">open</a>',
    'a dialog': `<div role="dialog" at="${FULL}">${player(three())}</div>`,
  };
  for (const [name, inside] of Object.entries(overChat)) {
    test(`a player over a chat is held: ${name}`, () => {
      const page = open('reels', chat(layer(inside)), at('/direct/t/123/'));
      (/script|alone/.test(name) ? isHeldFromScript : isHeld)(page);
      check(!page.swipe(surface(page), ...UP).scrolls, 'something behind it scrolls');
      page.change(() => page.$('#layer').remove());
      page.wait(300);
      isFree(page, page.$('#bubble'));
      check(!page.all('div').some((e) => e.id === 'log' && page.computed(e, 'overflow-y') === 'hidden'), 'the chat is held');
    });
  }

  test('one video sent in a chat keeps its sideways swipe, and does not move up or down', () => {
    const page = open('reels', chat(layer(`<div class="surface" at="${FULL}"><video at="${FULL}"></video></div>`)), at('/direct/t/123/'));
    const side = page.swipe(surface(page), ...SIDE);
    check(side.scrolls && side.seen.includes('touchmove'), 'the site does not get the sideways swipe');
    const up = page.swipe(surface(page), ...UP);
    check(!up.scrolls, 'it can be swiped up');
    check.is(CUT, up.seen, 'what the site sees of a swipe up');
  });
  test('a chat without a player is left alone', () => {
    const page = open('reels', chat(), at('/direct/t/123/'));
    isFree(page, page.$('#bubble'));
    isFree(page, page.$('#log'));
  });

  test('Home scrolls, also after a Reel was held', () => {
    const items = feed(post({ id: 'F1' }), post({ id: 'F2', media: 'reel' }));
    const page = open('defaults', items);
    isFree(page, page.$('article'));
    page.go('https://www.instagram.com/reels/AAA/');
    page.change(() => { page.document.body.innerHTML = reelPage(player(three())); });
    page.wait(400);
    isHeld(page);
    check(held(page), 'the player is not held');
    page.go('https://www.instagram.com/');
    page.change(() => { page.document.body.innerHTML = items; });
    page.wait(400);
    isFree(page, page.$('article'));
    isFree(page, page.$('video'));
    ['html', 'body', 'main'].forEach((e) => check(page.computed(page.$(e), 'overflow-y') !== 'hidden', `${e} is held`));
    check.is(1, swiped(page), 'only the swipe on the Reel counts');
  });
  test('the page itself is never marked, whatever snaps', () => {
    const page = open('reels', `<main role="main" style="overflow-y:auto;scroll-snap-type:y mandatory" at="${FULL}" long="4000">${three()}</main>`, REEL);
    ['html', 'body', 'main'].forEach((e) => check(page.computed(page.$(e), 'overflow-y') !== 'hidden', `${e} is held`));
    const s = page.swipe(surface(page), ...UP);
    check(!s.scrolls, 'it can be swiped up');
    check.is(ALL, s.seen, 'what the site sees of a swipe up');
  });

  for (const [where, build] of Object.entries({ 'over the player': () => reelPage(player(three())) + comments, 'inside the player': () => reelPage(player(three({ extra: comments }))) })) {
    test(`comments ${where} scroll, and take a text`, () => {
      const page = open('reels', build(), REEL);
      isFree(page, page.$('#comment'));
      isFree(page, page.$('#sheet'));
      isFree(page, page.$('textarea'));
      isHeld(page);
    });
  }
  test('a field that has the keyboard does not let go of the Reel, and is not touched itself', () => {
    for (const [html, url, field] of [[reelPage(three()) + comments, REEL, 'textarea'], [chat(layer(three())), at('/direct/t/123/'), '#write']]) {
      const page = open('reels', html, url);
      page.document.activeElement = page.$(field);
      isHeldFromScript(page);
      isFree(page, page.$(field));
      check.is(1, swiped(page), 'swipes stopped');
      if (field === 'textarea') isFree(page, page.$('#comment'));
    }
  });

  test('pictures side by side move sideways, not up', () => {
    const page = open('reels', reelPage(player(reel('AAA', { extra: pictures }))), REEL);
    const side = page.swipe(page.$('#picture'), ...SIDE);
    check(side.scrolls && side.seen.includes('touchmove'), 'the site does not get the sideways swipe');
    check(!page.swipe(page.$('#picture'), ...UP).scrolls, 'it can be swiped up');
  });
  const beside = pictures.replace('<ul ', '<ul style="overflow-x:auto" ').replace('role="presentation"', 'role="presentation" wide="824"');
  test('pictures in a player that a script moves: the browser scrolls them, or the script gets the finger until it turns', () => {
    const turned = (page) => {
      const target = page.$('#picture'), seen = [], add = (s) => seen.push(...s.seen);
      add(page.step('start', target, 250, 450)); add(page.step('move', target, 225, 446)); add(page.step('move', target, 222, 380)); add(page.step('move', target, 215, 100)); add(page.step('end', target, 215, 40));
      return seen;
    };
    const own = open('reels', reelPage(reel('AAA', { extra: pictures }) + reel('BBB', { at: '0,800,412,800' })), REEL);
    check.is(ALL, own.swipe(own.$('#picture'), ...SIDE).seen, 'what the site sees of a swipe to the side');
    check.is(CUT, own.swipe(own.$('#picture'), ...UP).seen, 'what the site sees of a swipe up');
    check.is(['pointerdown', 'touchstart', 'pointermove', 'touchmove', 'pointermove', 'pointermove', 'pointerup'], turned(own), 'what it sees of a finger that turns');
    const native = open('reels', reelPage(reel('AAA', { extra: beside }) + reel('BBB', { at: '0,800,412,800' })), REEL);
    check.is(['pointerdown', 'pointermove', 'pointercancel'], native.swipe(native.$('#picture'), ...UP).seen, 'what the site sees where the browser scrolls the pictures');
    check(!turned(native).some((t) => /touch/.test(t)), 'it gets touches');
  });
  test('the seek bar of a player that a script moves goes sideways, and never to the next Reel', () => {
    const page = open('reels', reelPage(three()), REEL);
    check.is(ALL, page.swipe(page.$('.seek'), 250, 2).seen, 'what the site sees of a drag');
    check.is(CUT, page.swipe(page.$('.seek'), ...UP).seen, 'what the site sees of a swipe up');
    check.is(1, swiped(page), 'swipes stopped');
    check.is(TAP, page.tap(page.$('.seek')), 'a tap on it');
  });
  test('a long caption scrolls and is not counted', () => {
    const page = open('reels', reelPage(player(three({ extra: caption }))), REEL);
    const s = page.swipe(page.$('#caption').firstElementChild, ...UP);
    check(s.scrolls, 'the caption does not scroll');
    check.is(SCROLL, s.seen, 'what the site sees of it');
    check.is(0, swiped(page), 'swipes stopped');
  });
  test('the seek bar can be dragged, and the buttons tapped', () => {
    const page = open('reels', reelPage(player(three())), REEL);
    check.is(ALL, page.swipe(page.$('.seek'), 250, 2).seen, 'what the site sees of a drag');
    check.is(TAP, page.tap(page.$('.like')), 'a tap on the heart');
  });
  test('a player that listens to touches gets them after two taps without an answer, and is still held', () => {
    const page = open('reels', reelPage(three()), REEL);
    page.$('video').paused = true;
    check(!page.tap(surface(page)).includes('touchstart'), 'it gets touches from the start'); page.wait(1000);
    page.tap(surface(page)); page.wait(1000);
    check(page.tap(surface(page)).includes('touchend'), 'it still gets no touches');
    check.is(CUT, page.swipe(surface(page), ...UP).seen, 'what the site sees of a swipe up');
  });

  for (const path of ['/', '/explore/']) {
    test(`a player in a fixed layer that does not call itself a dialog is held on ${path}`, () => {
      const page = open('defaults', feed(post({ id: 'F1' })) + layer(player(three())), at(path));
      page.wait(400);
      check(held(page), 'the list still scrolls');
      isHeld(page);
      page.change(() => page.$('#layer').remove());
      page.wait(400);
      isFree(page, page.$('article'));
    });
  }
  test('a swipe in the first moments after a Reel opens is held already', () => {
    const page = open('defaults', feed(post({ id: 'F1' })));
    page.go('https://www.instagram.com/reels/AAA/');
    page.change(() => { page.document.body.innerHTML = reelPage(player(three())); });
    page.step('start', surface(page), 200, 600);
    check(held(page), 'the list can still scroll');
  });

  test('keys that scroll do not lead on; in a field, on a slider and in the comments they work', () => {
    const press = (page, key, target) => { const seen = [], l = { type: 'keydown', capture: true, fn: () => seen.push(key) }; page.document.listeners.push(l); const ev = page.fire('keydown', target, { key }); page.document.listeners = page.document.listeners.filter((o) => o !== l); return [ev.defaultPrevented, seen.length]; };
    const keys = ['ArrowDown', 'ArrowUp', 'PageDown', 'PageUp', 'Home', 'End'], STOPPED = [true, 0], LEFT = [false, 1];
    const page = open('reels', reelPage(player(three())), REEL);
    keys.forEach((k) => { check.is(STOPPED, press(page, k, surface(page)), k); check.is(STOPPED, press(page, k, page.document.body), `${k} with nothing chosen`); });
    check.is([true, 1], press(page, ' ', page.document.body), 'the space key with nothing chosen');
    ['Enter', ' ', 'Tab', 'ArrowLeft', 'm'].forEach((k) => check.is(LEFT, press(page, k, surface(page)), k));
    check.is(LEFT, press(page, 'ArrowUp', page.$('.seek')), 'on the seek bar');
    const over = open('reels', reelPage(player(three())) + comments, REEL);
    check.is(LEFT, press(over, 'PageDown', over.$('#comment')), 'in the comments');
    check.is(LEFT, press(over, 'PageDown', over.document.body), 'with the comments over the middle of the screen');
    over.document.activeElement = over.$('textarea');
    check.is(LEFT, press(over, 'ArrowDown', over.$('textarea')), 'in the field');
    const home = open('defaults', feed(post({ id: 'F1' }), post({ id: 'F2', media: 'reel' })));
    check.is(LEFT, press(home, 'PageDown', home.document.body), 'on Home');
    const off = open('noreels', reelPage(player(three())), REEL);
    check.is(LEFT, press(off, 'PageDown', surface(off)), 'switched off');
  });

  for (const path of ['/stories/ann/1/', '/create/style/', '/accounts/edit/', '/challenge/action/A/', '/accounts/suspended/', '/consent/']) {
    test(`never held on ${path}`, () => {
      const page = open('reels', reelPage(player(three())), at(path));
      isFree(page, surface(page));
      check(!held(page), 'the list is held');
    });
  }
  for (const path of ['/', '/explore/', '/explore/tags/cats/', '/p/AAA/', '/ann/', '/ann/reels/', '/reels/audio/1/']) {
    test(`a list of posts scrolls on ${path}`, () => {
      const page = open('reels', feed(post({ id: 'F1', media: 'video' }), post({ id: 'F2', media: 'reel' })), at(path));
      isFree(page, page.$('video'));
    });
  }
  test('switched off, the player swipes', () => {
    const page = open('noreels', reelPage(player(three())), REEL);
    isFree(page, surface(page));
    check(!held(page), 'the list is held');
  });

  test('the Reels tab goes; links to one Reel, to a sound page and to a profile\'s Reels stay as they are', () => {
    const links = ['/reels/', '/reels', '/reels/?a=1', '/reels/audio/1/', '/reels/AAA/', '/ann/reels/', '/reel/AAA/'];
    const page = open('reels', `<main>${links.map((l) => `<a href="${l}">x</a>`).join('')}</main>`);
    check.is([false, false, false, false, true, true, true], links.map((l) => page.sees(`a[href="${l}"]`)), 'which links show');
  });
  test('a page that wants an answer shows all of itself', () => {
    const page = open('defaults', `<main><a href="/reels/">Reels</a><p>Suggested for you</p><button>Dismiss</button></main>`, at('/accounts/scraping_warning/'));
    check(page.document.querySelectorAll('style').every((s) => s.disabled === true), 'the stylesheet still counts');
    check.is(['pointerdown', 'touchstart', 'pointerup', 'touchend', 'click'], page.tap(page.$('button')), 'a tap on its button');
    page.go('https://www.instagram.com/');
    page.add(page.$('main'), '<i></i>');
    page.wait(1500);
    check(page.document.querySelectorAll('style').every((s) => s.disabled === false), 'and comes back on the next page');
  });
};
