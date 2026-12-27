'use strict';
// "Tap to play": what waits for a tap and what a person has already asked for.
module.exports = ({ test, check, open, script }) => {
  const at = (path) => ({ url: `https://www.instagram.com${path}` });
  const big = '<video id="v" at="0,0,412,800"></video>';
  const small = '<video id="v" at="20,100,200,300"></video>';
  const show = (page, html) => { page.change(() => { page.$('main').innerHTML = html; }); return page.$('#v'); };
  const opened = (from, to, html, wait) => {
    const page = open('tap', '<main><button id="b"></button></main>', at(from));
    page.wait(5000);
    page.tap(page.$('#b'));
    page.go(`https://www.instagram.com${to}`);
    page.wait(wait);
    return page.play(show(page, html));
  };

  test('a video in the feed waits for a tap, then plays', () => {
    const page = open('tap', `<main>${big}</main>`, at('/'));
    page.wait(5000);
    check(!page.play(page.$('#v')), 'it started by itself');
    page.tap(page.$('#v'));
    check(page.play(page.$('#v')), 'a tap does not start it');
  });
  test('no function of the browser is replaced on Instagram', () => {
    const own = (url) => { const page = open([], `<main>${big}</main>`, { url }); const before = page.window.HTMLMediaElement.prototype.play; page.run(script('tap')); return page.window.HTMLMediaElement.prototype.play === before; };
    check(own('https://www.instagram.com/'), 'play is another function now');
    check(!own('https://x.com/home'), 'nothing refuses a video elsewhere');
  });
  test('a page that starts a video again and again is let alone after a few times', () => {
    const page = open('tap', `<main>${big}</main>`, at('/'));
    page.wait(5000);
    const v = page.$('#v');
    check.is([false, false, false, true, true], [1, 2, 3, 4, 5].map(() => { page.wait(300); return page.play(v); }), 'which starts play');
    check.is(3, v.pauses, 'pauses');
    page.wait(5000);
    check(!page.play(v), 'it plays by itself when it comes back into view');
  });
  for (const wait of [200, 6000]) test(`a Reel opened by a tap plays when it is there after ${wait} ms`, () => check(opened('/', '/reels/AAA/', big, wait), 'it sits still'));
  test('so does a post, and one under a profile address', () => check(opened('/', '/p/AAA/', big, 6000) && opened('/', '/ann/reel/AAA/', big, 6000), 'it sits still'));
  test('a video in a chat plays when tapped, however slowly it opens', () => check(opened('/direct/t/1/', '/direct/t/1/', big, 6000), 'it sits still'));
  test('the small ones in a chat wait', () => {
    const page = open('tap', `<main>${small}</main>`, at('/direct/t/1/'));
    check(!page.play(page.$('#v')), 'it started by itself');
    check(!opened('/direct/t/1/', '/direct/t/1/', small, 6000), 'it started long after another tap');
  });
  test('a profile or the feed opened by a tap starts nothing late', () => check(!opened('/', '/ann/', big, 6000) && !opened('/ann/', '/', big, 6000), 'it started'));
  test('a Reel or post opened from a link plays without a tap, until the person swipes on', () => {
    const page = open('tap', `<main>${big}</main>`, at('/reels/AAA/'));
    check(page.play(page.$('#v')), 'it sits still');
    page.wait(5000);
    page.swipe(page.$('#v'), 0, -300);
    check(!page.play(show(page, big)), 'the next one started by itself');
  });
  test('it still plays when Instagram writes its address another way, and only that one does', () => {
    const page = open('tap', '<main></main>', at('/reel/AAA/'));
    page.go('https://www.instagram.com/reels/AAA/');
    page.wait(300);
    check(page.play(show(page, big)), 'it sits still');
    page.go('https://www.instagram.com/reels/BBB/');
    page.wait(30000);
    check(!page.play(show(page, big)), 'another one starts by itself');
    const chat = open('tap', `<main>${big}</main>`, at('/direct/t/1/'));
    chat.wait(30000);
    check(!chat.play(chat.$('#v')), 'a video in a chat starts by itself');
  });
  test('stories run by themselves', () => {
    const page = open('tap', `<main>${big}</main>`, at('/stories/ann/1/'));
    page.wait(60000);
    check(page.play(page.$('#v')) && page.play(show(page, big)), 'a story sits still');
  });
  test('the sounds page is a list, not one Reel', () => check(!open('tap', `<main>${big}</main>`, at('/reels/audio/1/')).played.length && !opened('/', '/reels/audio/1/', big, 6000), 'it started'));
  test('nothing of this reaches another site', () => {
    for (const url of ['https://x.com/stories/a/', 'https://www.reddit.com/reels/AAA/', 'https://notinstagram.com/reels/AAA/']) {
      const page = open('tap', `<main>${big}</main>`, { url });
      check(!page.play(page.$('#v')), `${url} started a video`);
    }
  });
};
