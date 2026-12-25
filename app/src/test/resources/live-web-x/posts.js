'use strict';
// Save post and Smart Reply: which post they take, and what they read from it, on both of X's clients.
module.exports = ({ test, check, script, Page, app, rows, post, quoted, oldApp, oldPost, cell }) => {
  const save = (page) => JSON.parse(page.run(script('save')));
  const reply = (page) => { const out = page.run(script('read')); return out ? JSON.parse(out) : null; };
  const open = (html, options = {}) => new Page({ html, scripts: [script('defaults')], ...options });
  const face = (by) => `https://pbs.twimg.com/profile_images/1/${by}.jpg`;
  /** The faces get their pictures here, as they do on X; the shared markup leaves them out. */
  const drawn = (html) => html.replace(/<img alt="@(\w+)">/g, (_, by) => `<img alt="@${by}" src="${face(by)}">`);
  const page = (...posts) => drawn(app(rows(...posts), { me: 'zoe' }));
  const feed = (...more) => page(post({ id: '1', by: 'ann', h: 200 }), post({ id: '2', by: 'bo', name: 'Bo B', text: 'In the middle', h: 400 }), ...more, post({ id: '9', by: 'cy', h: 400 }));
  const url = (by, id) => `https://x.com/${by}/status/${id}`;

  for (const named of [true, false]) test(`the post in the middle of the feed: name, handle, words, address and picture${named ? '' : ' (a build that does not name the parts)'}`, () => {
    const p = open(named ? feed() : feed().replace(/ id="_r_\d+-text"/g, ''));
    check.is({ title: 'In the middle', authorName: 'Bo B', authorHandle: '@bo', avatar: face('bo'), text: 'In the middle', url: url('bo', 2), media: [] }, save(p), 'saved');
    check.is({ text: 'In the middle', author: 'Bo B', handle: '@bo' }, reply(p), 'to reply to');
  });
  test('words the person selected come first for a reply', () => {
    const p = open(feed());
    p.selected = 'just this part';
    check.is({ text: 'just this part', author: '', handle: '' }, reply(p), 'to reply to');
  });
  test('the post tapped last wins, and a tapped quote gives the post around it', () => {
    const p = open(feed(post({ id: '5', by: 'dee', text: 'Look at this', quote: quoted({ by: 'eli', id: '700' }), h: 300 })));
    p.fire('click', p.$('[data-href="/ann/status/1"] [dir="auto"]'));
    check.is(url('ann', 1), save(p).url, 'the tapped one');
    p.fire('click', p.$('.embedded-tweet [dir="auto"]'));
    check.is([url('dee', 5), 'Look at this'], [save(p).url, save(p).text], 'around the quote');
    check.is('Look at this', reply(p).text, 'to reply to');
    p.wait(7000);
    check.is(url('bo', 2), save(p).url, 'a tap long ago counts no more');
  });
  test('a post that only quotes says whose words they are', () => {
    const p = open(page(post({ id: '5', by: 'dee', text: '', quote: quoted({ by: 'eli', id: '700', text: 'Their words' }), h: 700 })));
    check.is(['↪ @eli: Their words', '@dee', url('dee', 5)], [save(p).text, save(p).authorHandle, save(p).url], 'saved');
    check.is('↪ @eli: Their words', reply(p).text, 'to reply to');
  });
  test('a picture without words is saved by its author, and there is nothing to reply to', () => {
    const photo = '<div><img alt="Image" w="600" src="https://pbs.twimg.com/media/a.jpg"></div>';
    const p = open(page(post({ id: '5', by: 'dee', name: 'Dee D', text: '', extra: photo, h: 700 })));
    const s = save(p);
    check.is(['Post by Dee D', 'Post by Dee D', url('dee', 5), ['https://pbs.twimg.com/media/a.jpg']], [s.title, s.text, s.url, s.media], 'saved');
    check.is('', reply(p).text, 'to reply to');
  });
  test('a long post is read without its button, a video by its picture', () => {
    const long = '<span>First line\nsecond line…</span><button type="button">Mehr anzeigen</button>';
    const video = '<div><img w="720" src="https://pbs.twimg.com/ext_tw_video_thumb/1/pu/img/a.jpg"></div>';
    const s = save(open(page(post({ id: '5', by: 'dee', text: long, extra: video, h: 700 }))));
    check.is(['First line', 'First line\nsecond line…', ['https://pbs.twimg.com/ext_tw_video_thumb/1/pu/img/a.jpg']], [s.title, s.text, s.media], 'saved');
  });

  test('on a post page it is the opened post, once scrolled past it the reply in view', () => {
    const p = open(page(post({ id: '1', by: 'ann', name: 'Ann A', text: 'The question', opened: true, h: 300 }), post({ id: '2', by: 'bo', text: 'An answer', h: 500 }), post({ id: '3', by: 'cy', h: 900 })), { url: url('ann', 1) });
    check.is([url('ann', 1), 'Ann A', '@ann', 'The question'], [save(p).url, save(p).authorName, save(p).authorHandle, save(p).text], 'opened');
    check.is('The question', reply(p).text, 'to reply to');
    p.scrollTo(420);
    check.is(url('bo', 2), save(p).url, 'after scrolling');
  });
  test('an opened post without a reply link takes its number from the address', () => {
    const bare = post({ id: '1', by: 'ann', text: 'The question', opened: true, h: 700 }).replace(/<a href="\/compose[^>]*>.*?<\/a>/, '<button></button>');
    const s = save(open(page(bare), { url: 'https://x.com/i/web/status/1?s=20' }));
    check.is([url('ann', 1), '@ann'], [s.url, s.authorHandle], 'saved');
    const faceless = bare.replace(/<div data-post-avatar.*?<\/div><\/a><\/div>/, '');
    const f = save(open(page(faceless), { url: 'https://x.com/i/web/status/1' }));
    check.is(['https://x.com/i/status/1', '@ann'], [f.url, f.authorHandle], 'without a picture');
  });

  const behind = (html, viewer) => drawn(html).replace('data-app-frame=""', 'data-app-frame="" style="visibility:hidden"') + viewer;
  const pages = (now, other) => `<div data-immersive-viewer="" class="fixed"><div class="list"><div inert="">${other}</div><div>${now}</div></div></div>`;
  for (const [what, path] of [['a video', '/ann/status/1/mediaviewer'], ['a profile video', '/i/mediaviewer/ann/1'], ['a photo', '/ann/status/1/photo/2'], ['a photo in the viewer', '/ann/status/1/mediaviewer?photo=2']]) {
    test(`while ${what} is open, its post is taken, not the one behind it in the middle`, () => {
      const p = open(behind(feed(), what === 'a photo' ? '' : pages('', '')), { url: `https://x.com${path}` });
      check.is(['Words', url('ann', 1), '@ann', face('ann')], [save(p).text, save(p).url, save(p).authorHandle, save(p).avatar], 'saved');
      check.is(['Words', '@ann'], [reply(p).text, reply(p).handle], 'to reply to');
    });
  }
  test('a video further on in the viewer is known by the address, and never by the person\'s own picture', () => {
    const own = '<div data-post-avatar=""><div class="x-avatar"><img alt="@zoe"></div></div>';
    const now = `<a href="/fay"><div>Fay F</div></a><a href="/fay">@fay</a><div dir="auto">The caption</div>${own}`;
    const other = '<a href="/gus">Gus</a><div dir="auto">Not this one</div>';
    const p = open(behind(feed(), pages(now, other)), { url: 'https://x.com/fay/status/77/mediaviewer' });
    const s = save(p);
    check.is(['The caption', 'Fay F', '@fay', url('fay', 77)], [s.text, s.authorName, s.authorHandle, s.url], 'saved');
    const bare = save(open(behind(feed(), pages(own, other)), { url: 'https://x.com/fay/status/77/mediaviewer' }));
    check.is(['fay', '@fay', url('fay', 77)], [bare.authorName, bare.authorHandle, bare.url], 'with nothing written there');
  });
  test('a photo of the opened post is that post, also when nothing on it says its number', () => {
    const bare = post({ id: '1', by: 'ann', text: 'The question', opened: true, h: 100 }).replace(/<a href="\/compose[^>]*>.*?<\/a>/, '<button></button>');
    const s = save(open(behind(page(bare, post({ id: '2', by: 'bo', h: 700 })), ''), { url: `${url('ann', 1)}/photo/1` }));
    check.is([url('ann', 1), 'The question'], [s.url, s.text], 'saved');
  });

  test('an advert that was blanked is never the post in view', () => {
    const p = open(page(post({ id: '1', by: 'ann', h: 60 }), post({ id: '5', by: 'shop', text: 'Buy', ad: 'link', h: 600 }), post({ id: '2', by: 'bo', h: 60 })));
    const s = save(p);
    check(s.authorHandle !== '@shop' && s.text !== 'Buy', `saved ${JSON.stringify(s)}`);
    check((reply(p) || {}).handle !== '@shop', 'to reply to');
  });
  test('an advert that was blanked where it stood is not the post in view either', () => {
    const late = post({ id: '5', by: 'shop', text: 'Buy', ad: 'link', h: 400 }).replace('<a class="x-link" href="/shop">Ad</a>', '');
    const p = open(page(post({ id: '1', by: 'ann', h: 100 }), late, post({ id: '2', by: 'bo', h: 400 })));
    p.touch();
    p.change(() => { p.$('[data-href="/shop/status/5"] .shrink-0').innerHTML = '<a class="x-link" href="/shop">Ad</a><button data-slot="xds-menu-trigger" aria-label="More"><svg><use href="#icon-more-dots-hor"></use></svg></button>'; });
    check(p.height('[data-href="/shop/status/5"]') > 300 && !p.sees('[data-href="/shop/status/5"] article'), 'it keeps its place, unseen');
    check.is(['@bo', '@bo'], [save(p).authorHandle, reply(p).handle], 'the nearest one that can be seen');
  });
  test('a quote of a post that is gone has no words of anybody', () => {
    const gone = '<div data-slot="embedded-tweet-frame"><div dir="auto">This post is unavailable.</div></div>';
    const p = open(page(post({ id: '5', by: 'dee', text: '', quote: gone, h: 700 })));
    check.is(['Post by dee', ''], [save(p).text, reply(p).text], 'read');
  });
  test('who reposted a post is not its author', () => {
    const social = '<div id="_r_5-social"><a href="/zed">Zed reposted</a></div><div id="_r_5-x"></div>';
    const own = '<div id="_r_5-social" class="x-middot-group"><a href="/dee">Dee reposted</a></div>';
    for (const line of [social, own]) {
      const html = page(post({ id: '5', by: 'dee', name: 'Dee D', h: 700 })).replace('<div data-post-avatar="true"><a class="x-link" href="/dee">', `${line}$&`);
      check.is(['Dee D', '@dee'], [save(open(html)).authorName, save(open(html)).authorHandle], line);
    }
  });

  test('the older client reads as before', () => {
    const quote = '<div role="link"><div data-testid="User-Name"><div>Eli</div><div>@eli</div></div><div data-testid="tweetText">Their words</div></div>';
    const p = open(oldApp(cell(oldPost({ id: '1', by: 'ann' }), 200) + cell(oldPost({ id: '2', by: 'bo', name: 'Bo B', text: 'In the middle', quote }), 400)));
    check.is(['In the middle', '@bo', url('bo', 2)], [save(p).text, save(p).authorHandle, save(p).url], 'saved');
    check.is({ text: 'In the middle', author: 'Bo B', handle: '@bo' }, reply(p), 'to reply to');
    const q = open(oldApp(cell(oldPost({ id: '2', by: 'bo', text: '', quote }), 700)));
    check.is('↪ @eli: Their words', reply(q).text, 'only a quote');
    const o = open(oldApp(cell(oldPost({ id: '1', by: 'ann', text: 'The question', opened: true }), 200) + cell(oldPost({ id: '2', by: 'bo' }), 600)), { url: url('ann', 1) });
    check.is(url('ann', 1), save(o).url, 'the opened post');
  });
  test('they only read', () => {
    const p = open(feed()), all = () => p.all('*').map((e) => [e.localName, e.textContent.length, [...e.attrs.entries()]]);
    const before = JSON.stringify(all()), saved = p.writes.length;
    save(p); reply(p);
    check(JSON.stringify(all()) === before, 'the page was changed');
    check.is(saved, p.writes.length, 'saved in the page');
  });
};
