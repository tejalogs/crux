'use strict';
// What each switch hides and leaves on X's newer client, and that the older client is unchanged.
module.exports = ({ test, check, open, totals, app, rows, post, person, whoToFollow, heading, quoted, trend, promotedTrend, tabs, icon, oldApp, oldPost, cell }) => {
  const feed = (n, from = 1) => Array.from({ length: n }, (_, i) => post({ by: `p${from + i}`, id: String(1000 + from + i) }));
  const gone = (page, selector, what) => { check(page.$(selector), `${what}: not on the page`); check(!page.sees(selector), `${what} still shows`); };
  const stays = (page, selector, what) => { check(page.$(selector), `${what}: not on the page`); check(page.sees(selector), `${what} is hidden`); };

  // ---- adverts ----
  test('a post that only looks like an advert stays', () => {
    const page = open('XPromoted', app(rows(
      ...feed(4),
      post({ by: 'ann', id: '21', text: 'Ad', extra: '<a target="_blank" href="https://shop.example/?twclid=2abc">shop.example</a>' }),
      post({ by: 'bob', id: '22', quote: quoted({ by: 'shop', id: '23' }), extra: `<div>${icon('promoted-square-fill')}</div>` }),
      post({ by: 'own', id: '24', beside: '' }).replace('<button data-slot="xds-menu-trigger"', '<a href="/i/ads/quick_promote_web/targeting?post=24">Boost</a><button data-slot="xds-menu-trigger"'),
      post({ by: 'cat', id: '25' }).replace('<button data-slot="xds-menu-trigger"', '<button aria-label="Explain this post"></button><button data-slot="xds-menu-trigger"'),
    )));
    ['ann/status/21', 'bob/status/22', 'own/status/24', 'cat/status/25'].forEach((p) => stays(page, `[data-href="/${p}"]`, p));
  });
  for (const has of [true, false]) test(`another link before the menu, or no box around it, makes no advert of a post${has ? '' : ' (a WebView without :has())'}`, () => {
    const menu = '<button data-slot="xds-menu-trigger"', before = (by, id, link) => post({ by, id }).replace(menu, `${link}${menu}`);
    // One day X may put the name and the menu into one line, with nothing around the menu.
    const flat = (by, id) => post({ by, id }).replace(/<div class="x-middot-group">.*?<div class="flex shrink-0">(<button.*?<\/button>)<\/div>/, (_, b) => `<span><a href="/${by}/status/${id}">2h</a></span><a href="/${by}">${by}</a>${b}`);
    const page = open('XPromoted', app(rows(
      ...feed(4),
      before('sub', '41', '<a href="/sub/creator-subscriptions/subscribe">Subscribe</a>'),
      before('grk', '42', '<a href="/i/grok?text=1">Explain</a>'),
      before('web', '43', '<a href="https://example.org/">example.org</a>'),
      before('fan', '48', '<a href="/fan">Follow</a>'),
      flat('one', '44'),
      flat('two', '45').replace(/<span><a href="[^"]*">2h<\/a><\/span>/, ''),
      // The name and the handle, each a link to the author.
      flat('six', '46').replace('<a href="/six">six</a>', '<a href="/six">Six</a><a href="/six">@six</a>'),
      flat('ten', '47').replace(/<span><a href="[^"]*">2h<\/a><\/span><a href="\/ten">ten<\/a>/, '<a href="/ten">Ten</a><a href="/ten">@ten</a>'),
    )), { has });
    ['sub/status/41', 'grk/status/42', 'web/status/43', 'one/status/44', 'two/status/45', 'six/status/46', 'ten/status/47', 'fan/status/48'].forEach((p) => stays(page, `[data-href="/${p}"]`, p));
    check.is(0, totals(page)[0], 'adverts counted');
  });
  for (const has of [true, false]) test(`a post somebody else pays for is an advert, one that only names them is not${has ? '' : ' (a WebView without :has())'}`, () => {
    const paid = post({ by: 'ann', id: '51', ad: 'link' }).replace('<a class="x-link" href="/ann">Ad</a>', '<a class="x-link" href="/brand">Ad</a>');
    const named = post({ by: 'bob', id: '52' }).replace('<button data-slot="xds-menu-trigger"', '<a href="/brand">Brand</a><button data-slot="xds-menu-trigger"');
    const page = open('XPromoted', app(rows(...feed(4), paid, named)), { has });
    gone(page, '[data-href="/ann/status/51"]', 'the advert');
    check(!page.painted.has(page.$('[data-href="/ann/status/51"]')), 'the advert was painted');
    stays(page, '[data-href="/bob/status/52"]', 'the post');
  });
  test('a quoted advert does not take the post that quotes it', () => {
    const inner = quoted({ by: 'shop', id: '31' }).replace('<article>', '<article><span id="_q_-promoted">Ad</span>');
    const page = open('XPromoted', app(rows(...feed(3), post({ by: 'ann', id: '30', quote: inner }))), { has: false });
    stays(page, '[data-href="/ann/status/30"]', 'the post');
  });
  test('a promoted trend goes, the trends beside it stay', () => {
    const page = open('XPromoted', app(rows(`<div>${trend(1)}${promotedTrend}${trend(2)}</div>`, trend(3), promotedTrend), { bar: '' }), { url: 'https://x.com/explore/tabs/trending' });
    gone(page, 'li[data-index="0"] [data-href^="/search"]', 'the promoted trend in a box');
    gone(page, 'li[data-index="2"] [data-href^="/search"]', 'the promoted trend in a row of its own');
    [1, 2, 3].forEach((n) => stays(page, `[data-href="/i/trending/${n}"]`, `trend ${n}`));
  });
  test('the opened post is never hidden, whatever it is', () => {
    const page = open('all', app(rows(post({ by: 'shop', id: '5', ad: 'link', opened: true, media: 'video', label: 'Paid partnership', text: 'link in bio t.me/abc' }), ...feed(2, 10)), { bar: '' }), { url: 'https://x.com/shop/status/5' });
    stays(page, '[data-navigation-stop][tabindex="-1"]', 'the opened post');
    check(page.$('[data-navigation-stop][tabindex="-1"]').descendants().filter((e) => !e.closest('[data-engagement-action]')).every((e) => page.visible(e)), 'a part of it is hidden');
  });

  // ---- who to follow, trends ----
  test('accounts to follow go from the feed in any language, and stay on their own page', () => {
    const list = app(rows(...feed(2), whoToFollow('Wem folgen?'), `<div>${heading('Who to follow')}${person('fay')}</div>`));
    const page = open('XWhoToFollow', list);
    gone(page, '[data-href="/dee"]', 'an account with its link');
    gone(page, '[data-href="/fay"]', 'an account under the heading');
    check.is(1, page.height('li[data-index="2"]'), 'height of the row');
    stays(page, '[data-href="/p1/status/1001"]', 'a post');
    stays(open('XWhoToFollow', app(rows(whoToFollow())), { url: 'https://x.com/i/connect_people' }), '[data-href="/dee"]', 'the page of accounts');
    stays(open('XWhoToFollow', app(rows(person('dee'), person('eli'))), { url: 'https://x.com/ann/followers' }), '[data-href="/dee"]', 'a list of followers');
    stays(open('XWhoToFollow', app(rows(person('dee'), person('eli'))), { url: 'https://x.com/search?q=dee&f=user' }), '[data-href="/dee"]', 'people found by a search');
  });
  test('trends go from the feed and stay on Explore', () => {
    const box = `<div>${heading('Was gerade los ist')}${trend(1)}${trend(2)}</div>`;
    gone(open('XTrends', app(rows(...feed(2), box))), '[data-href="/i/trending/1"]', 'a trend in the feed');
    stays(open('XTrends', app(rows(box, trend(3)), { bar: '' }), { url: 'https://x.com/explore' }), '[data-href="/i/trending/1"]', 'a trend on Explore');
  });

  // ---- discover more ----
  const thread = (extra, options) => open('XDiscoverMore', app(rows(post({ by: 'ann', id: '100', opened: true }), post({ by: 'bob', id: '101' }), post({ by: 'cat', id: '102' }), ...extra), { bar: '' }), { url: 'https://x.com/ann/status/100', ...options });
  test('"Discover more" as one box goes and the replies stay', () => {
    const page = thread([[`<div>${heading('Mehr entdecken')}${post({ by: 'x1', id: '901' })}${post({ by: 'x2', id: '902' })}</div>`, 'tweetdetailrelatedtweets-100']]);
    gone(page, '[data-href="/x1/status/901"]', 'a stranger\'s post');
    check.is(1, page.height('li[data-index="3"]'), 'height of the row');
    stays(page, '[data-href="/bob/status/101"]', 'a reply');
    stays(page, '[data-href="/cat/status/102"]', 'the last reply');
  });
  test('"Discover more" as rows folds ten posts and leaves the rest their height', () => {
    const page = thread([heading('Discover more'), ...feed(16, 200)]);
    gone(page, 'h2', 'the heading');
    const heights = Array.from({ length: 16 }, (_, i) => page.height(`li[data-index="${4 + i}"]`));
    check(page.all('li').slice(3).every((l) => !l.descendants().some((e) => page.visible(e))), 'one of them shows');
    check.is(10, heights.filter((h) => h === 1).length, 'rows folded');
    check.is(6, heights.filter((h) => h === 200).length, 'rows that keep the end of the list away');
    stays(page, '[data-href="/cat/status/102"]', 'the last reply');
  });
  test('replies that load in above "Discover more" stay, also in rows it had before', () => {
    const page = thread([heading('Discover more'), ...feed(3, 200)]);
    const list = page.$('ul'), all = page.all('li');
    page.change(() => {
      // X puts two replies in and moves everything after them two rows down.
      const texts = [post({ by: 'new1', id: '103' }), post({ by: 'new2', id: '104' }), heading('Discover more'), ...feed(3, 200)];
      texts.forEach((html, i) => {
        const l = all[3 + i] || list.appendChild(page.document.createElement('li'));
        l.setAttribute('data-index', String(3 + i));
        l.innerHTML = html;
      });
    });
    stays(page, '[data-href="/new1/status/103"]', 'the first new reply');
    stays(page, '[data-href="/new2/status/104"]', 'the second new reply');
    gone(page, 'h2', 'the heading');
    gone(page, '[data-href="/p200/status/1200"]', 'a stranger\'s post');
  });
  test('"Discover more" stops at a row that is something else', () => {
    const page = thread([heading('Discover more'), post({ by: 'x1', id: '901' }), '<div h="60"><button>Show more replies</button></div>', post({ by: 'x2', id: '902' })]);
    gone(page, '[data-href="/x1/status/901"]', 'the stranger\'s post');
    stays(page, 'li[data-index="5"] button', 'the button');
    stays(page, '[data-href="/x2/status/902"]', 'what comes after it');
  });
  test('a row X names for a reply thread is never one of its rows', () => {
    const page = thread([heading('Discover more'), [post({ by: 'new1', id: '103' }), 'conversationthread-103']]);
    gone(page, 'h2', 'the heading');
    stays(page, '[data-href="/new1/status/103"]', 'the reply');
  });
  test('"Discover more" does nothing away from a post\'s page', () => {
    stays(open('XDiscoverMore', app(rows(heading('Discover more'), ...feed(2)))), '[data-href="/p1/status/1001"]', 'a post on Home');
  });

  // ---- Premium, Grok, app prompts, Spaces ----
  const sell = (text = 'Get more out of X') => `<div h="120"><h2>${text}</h2><p>Longer posts.</p><a href="/i/premium_sign_up?referring_page=home">Go</a><button aria-label="Close">${icon('close-md')}</button></div>`;
  test('a box that sells Premium goes from the feed, a notice about the account stays', () => {
    const page = open('XPremiumGrok', app(rows(...feed(2), sell(), sell('Your subscription ends soon'), sell('Your payment did not go through'), sell('You have reached your daily limit'))));
    gone(page, 'li[data-index="2"] a', 'the offer');
    [3, 4, 5].forEach((i) => stays(page, `li[data-index="${i}"] a`, `notice ${i}`));
    stays(open('XPremiumGrok', app(rows(sell()), { bar: '' }), { url: 'https://x.com/i/premium' }), 'li a', 'the offer on Premium\'s own page');
    stays(open('XPremiumGrok', app(rows(sell()), { bar: '' }), { url: 'https://x.com/settings/account' }), 'li a', 'a link in the settings');
  });
  test('Premium and Grok go from the bar, a callout, a post\'s corner and its menu', () => {
    const callout = (text) => `<div data-slot="xds-callout" role="status"><div>${text}</div><a href="/i/premium_sign_up">See</a></div>`;
    const menu = `<div role="menu"><div role="menuitem" data-slot="xds-menu-item" id="grok">${icon('logo-grok')}Ask</div><div role="menuitem" data-slot="xds-menu-item" id="mute">Mute</div></div>`;
    const grok = post({ by: 'ann', id: '1' }).replace('<button data-slot="xds-menu-trigger"', `<span class="flex"><button id="explain">${icon('logo-grok')}</button></span><button data-slot="xds-menu-trigger"`);
    const page = open('XPremiumGrok', app(rows(grok, ...feed(2)), { top: '<a id="sub" href="/i/premium_sign_up">Subscribe</a><a id="home" href="/home">Home</a>', bar: `<div id="one">${callout('Half price')}</div><div id="two">${callout('Your subscription is on hold')}</div>` }) + menu);
    gone(page, '#sub', 'Subscribe in the bar');
    gone(page, '#one [data-slot]', 'the offer');
    gone(page, '#explain', 'Explain this post');
    gone(page, '#grok', 'Grok in the menu');
    stays(page, '#two a', 'the notice about a subscription');
    stays(page, '#mute', 'the rest of the menu');
    stays(page, '#home', 'the rest of the bar');
    stays(page, '[data-href="/ann/status/1"] [data-slot="xds-menu-trigger"]', 'the post\'s menu button');
  });
  test('a creator\'s own Subscribe button stays', () => {
    const page = open('XPremiumGrok', app(rows(...feed(2)), { bar: '<div><button id="creator">Subscribe</button><a id="to" href="/ann/creator-subscriptions/subscribe">Subscribe</a></div>' }), { url: 'https://x.com/ann' });
    stays(page, '#creator', 'the button');
    stays(page, '#to', 'the link');
  });
  test('prompts for the app go, a post that links to a store stays', () => {
    const prompt = `<div h="120"><h2>X is better in the app</h2><a href="https://play.google.com/store/apps/details?id=com.twitter.android">Open</a></div>`;
    const advert = `<div role="dialog" id="menu"><nav><a href="/ann">Profile</a><a href="/logout">Log out</a></nav><div id="advert">${icon('logo-x')}<p>Get the app</p><button>${icon('close-md')}</button></div></div>`;
    const page = open('XAppPrompts', app(rows(post({ by: 'dev', id: '7', extra: '<a target="_blank" href="https://play.google.com/store/apps/details?id=a.b">My app</a>' }), prompt, '<div h="90"><button>Switch to the app</button></div>')) + advert);
    gone(page, 'li[data-index="1"] a', 'the prompt with a store link');
    gone(page, 'li[data-index="2"] button', 'the prompt by its words');
    gone(page, '#advert', 'the advert in the account menu');
    stays(page, '#menu a[href="/logout"]', 'the menu itself');
    stays(page, 'li[data-index="0"] a[target="_blank"]', 'the link in a post');
  });
  test('a message, a notice or a setting is never taken for a prompt', () => {
    const said = (inner) => `<div h="80"><div class="x-avatar"><img alt="@ann"></div><div dir="auto">Look at this</div>${inner}</div>`;
    const messages = rows(
      said('<a target="_blank" href="https://play.google.com/store/apps/details?id=com.twitter.android">store</a>'),
      said('<a target="_blank" href="https://apps.apple.com/app/x/id333903271">store</a>'),
      said('<button>Open in app</button>'),
      said('<a href="/i/connect_people">people</a>'),
      said('<a href="/i/premium_sign_up">Premium</a>'),
    );
    for (const path of ['/i/chat', '/i/chat/12-34', '/messages', '/messages/12-34', '/notifications', '/settings/account'])
      for (const tweak of ['XAppPrompts', 'XPremiumGrok', 'XWhoToFollow']) {
        if (tweak === 'XWhoToFollow' && !/chat|messages/.test(path)) continue;
        const page = open(tweak, app(messages, { bar: '' }), { url: `https://x.com${path}` });
        [0, 1, 2, 3, 4].forEach((i) => stays(page, `li[data-index="${i}"] [dir="auto"]`, `${tweak} on ${path}: message ${i}`));
      }
  });
  test('the bar of live Spaces goes, a live author\'s picture and a Space in a post stay', () => {
    const live = '<div role="list" h="90"><div role="listitem"><a href="/i/spaces/1abc/peek">Live</a></div><div role="listitem"><a href="/i/broadcasts/2abc">Live</a></div></div>';
    const author = post({ by: 'ann', id: '1' }).replace('<a class="x-link" href="/ann"><div class="x-avatar">', '<a class="x-link" id="pic" href="/i/spaces/1abc/peek"><div class="x-avatar">');
    const card = post({ by: 'bob', id: '2', extra: '<a class="x-link" id="card" href="/i/spaces/3abc">Listen</a>' });
    for (const has of [true, false]) {
      const page = open('XSpaces', app(rows(live, author, card)), { has });
      gone(page, 'li[data-index="0"] a', 'the bar in the list');
      stays(page, '#pic img', 'the author\'s picture');
      stays(page, '#card', 'the Space in a post');
    }
    gone(open('XSpaces', app(rows(author), { bar: live })), 'main [role="listitem"] a', 'the bar above the list');
  });

  // ---- tabs and counts ----
  test('"For you" goes in any language while another tab is open, and never while it is the open one', () => {
    gone(open('XHideForYou', app(rows(...feed(2)))), '[data-pinned-timeline="for-you"]', 'the other tab');
    stays(open('XHideForYou', app(rows(...feed(2)), { bar: tabs('for-you') })), '[data-pinned-timeline="for-you"]', 'the open tab');
    const page = open('XHideForYou', app(rows(...feed(2))));
    page.change(() => { page.$('[data-pinned-timeline="for-you"]').setAttribute('aria-selected', 'true'); });
    stays(page, '[data-pinned-timeline="for-you"]', 'the tab once X opens it');
    stays(page, '[data-pinned-timeline="following"]', 'Following');
  });
  test('counts go and the buttons stay', () => {
    const page = open('metrics', app(rows(...feed(2))));
    ['reply', 'retweet', 'like', 'bookmark'].forEach((a) => {
      gone(page, `[data-engagement-action="${a}"] span`, `the number of ${a}`);
      stays(page, `[data-engagement-action="${a}"] svg`, `the ${a} button`);
    });
    gone(page, 'a[href$="/analytics"]', 'views');
  });

  test('"For you" stays hidden behind a photo in the older client, and shows on Explore', () => {
    const bar = (second) => `<div role="tablist"><div role="presentation" h="40"><a role="tab" id="fy" aria-selected="false">For you</a></div><div role="presentation"><a role="tab" aria-selected="true">${second}</a></div></div>`;
    const page = open('XHideForYou', oldApp(cell(oldPost())) + bar('Following'));
    gone(page, '#fy', 'the tab on Home');
    page.go('https://x.com/ann/status/1001/photo/1');
    page.change(() => { page.$('main').appendChild(page.document.createElement('div')); });
    page.wait(4000);
    gone(page, '#fy', 'the tab behind the photo');
    page.go('https://x.com/explore');
    page.change(() => { page.all('[role="tab"]')[1].textContent = 'Trending'; });
    page.wait(4000);
    stays(page, '#fy', 'the tab of that name on Explore');
  });

  // ---- posts with something in them ----
  test('posts with a video go, also as a picture or inside a quote; the others stay', () => {
    for (const has of [true, false]) {
      const page = open('XHideVideos', app(rows(...feed(2), post({ by: 'v1', id: '1', media: 'video' }), post({ by: 'v2', id: '2', media: 'poster' }), post({ by: 'v3', id: '3', quote: quoted({ media: 'video' }) }), post({ by: 'pic', id: '4', media: 'photo' }))), { has });
      ['v1/status/1', 'v2/status/2', 'v3/status/3'].forEach((p) => { gone(page, `[data-href="/${p}"]`, p); check(!page.painted.has(page.$(`[data-href="/${p}"]`)), `${p} was painted`); });
      stays(page, '[data-href="/pic/status/4"]', 'the picture');
    }
  });
  test('a feed of nothing but videos is what that switch is for: it does not pause', () => {
    const page = open('XHideVideos', app(rows(...Array.from({ length: 9 }, (_, i) => post({ by: `v${i}`, id: String(i + 1), media: 'video' })))));
    page.wait(12000);
    check(page.all('[data-href*="/status/"]').every((p) => !page.visible(p)), 'a video shows');
  });
  const paid = (label, beside, by = 'ann') => post({ by, id: '40', label, beside });
  test('a paid partnership goes, one that waits for an answer stays', () => {
    const shows = (inner, options = {}) => open('XPaidPartnerships', app(rows(...feed(2), inner), options.app), options.page).sees('li[data-index="2"] [data-href]');
    check(!shows(paid('Paid partnership')), 'the plain label');
    check(!shows(paid('Bezahlte Partnerschaft', ' with <a href="/brand">@brand</a>')), 'with a brand, in another language');
    check(shows(paid('Paid partnership \u00b7 Waiting for Brand')), 'the author\'s own, not answered yet');
    check(shows(paid('Paid partnership', '<div class="h-16"><button>Accept</button><button>Decline</button></div>')), 'the brand is being asked');
    check(shows(post({ by: 'ann', id: '40', quote: quoted({ label: 'Paid partnership' }) })), 'only the quoted post has the label');
    check(shows(paid('Paid partnership'), { app: { me: 'Ann' } }), 'the person\'s own post');
    check(shows(post({ by: 'ann', id: '40', extra: `<div>${icon('promoted-square-fill')}Paid partnership</div>` })), 'words and icon alone');
  });
  const POLICY = 'https://help.x.com/rules-and-policies/paid-partnerships-policy';
  const typed = (href) => `<a class="x-link" target="_blank" rel="noopener noreferrer nofollow" title="${href}" href="${href}">${href.slice(8, 30)}</a>`;
  test('a post that only links to X\'s page about paid partnerships stays, in both clients', () => {
    const posts = [
      post({ by: 'news', id: '41', text: `The rules changed: ${typed(POLICY)}` }),
      post({ by: 'press', id: '42', text: 'Read this', extra: `<div id="_r_42-attachments"><a target="_blank" href="${POLICY}">help.x.com</a></div>` }),
      post({ by: 'plain', id: '43', text: `The rules changed: ${typed(POLICY)}` }).replace(' id="_r_43-text"', ''),
    ];
    for (const path of ['/home', '/news', '/i/lists/77']) {
      const page = open('XPaidPartnerships', app(rows(...feed(2), ...posts, paid('Paid partnership'))), { url: `https://x.com${path}` });
      ['news/status/41', 'press/status/42', 'plain/status/43'].forEach((p) => stays(page, `[data-href="/${p}"]`, `${p} on ${path}`));
      gone(page, '[data-href="/ann/status/40"]', 'a post with the label');
      check.is(1, totals(page)[0], 'counted');
    }
    const old = open('XPaidPartnerships', oldApp(cell(oldPost({ by: 'news', id: '41', text: `Rules: ${typed(POLICY)}` })) + cell(oldPost({ by: 'press', id: '42', quote: `<div data-testid="card.wrapper"><a href="${POLICY}">help.x.com</a></div>` }))));
    ['news/status/41', 'press/status/42'].forEach((p) => stays(old, `a[href$="/${p}"]`, `${p} in the older client`));
  });
  test('no paid partnership goes while it is not known who is signed in', () => {
    const back = '<button aria-label="Back"></button>', labelled = [post({ by: 'zoe', id: '40', label: 'Paid partnership' }), post({ by: 'infl', id: '41', label: 'Paid partnership' })];
    const page = open('XPaidPartnerships', app(rows(...labelled, ...feed(2))).replace(/<button aria-label="Account menu">.*?<\/button>/, back), { url: 'https://x.com/zoe' });
    stays(page, '[data-href="/zoe/status/40"]', 'the person\'s own');
    stays(page, '[data-href="/infl/status/41"]', 'somebody\'s');
    const old = (top) => open('XPaidPartnerships', oldApp(cell(oldPost({ by: 'zoe', id: '9', label: 'Paid partnership' })) + cell(oldPost({ by: 'infl', id: '8', label: 'Paid partnership' }))).replace(/<a data-testid="AppTabBar_Profile_Link".*?<\/a>/, top));
    stays(old(''), 'a[href$="/zoe/status/9"]', 'the person\'s own in the older client');
    const known = old('<button data-testid="DashButton_ProfileIcon_Link"><div data-testid="UserAvatar-Container-zoe"></div></button>');
    stays(known, 'a[href$="/zoe/status/9"]', 'the person\'s own, told by their picture');
    gone(known, 'a[href$="/infl/status/8"]', 'somebody\'s, once it is known');
  });
  test('a paid partnership goes from the older client too, by the same link', () => {
    const page = open('XPaidPartnerships', oldApp(cell(oldPost({ by: 'bob', id: '7' })) + cell(oldPost({ by: 'ann', id: '8', label: 'Paid partnership' })) + cell(oldPost({ by: 'zoe', id: '9', label: 'Paid partnership' }))));
    gone(page, 'a[href$="/ann/status/8"]', 'the labelled post');
    stays(page, 'a[href$="/bob/status/7"]', 'another post');
    stays(page, 'a[href$="/zoe/status/9"]', 'the person\'s own');
  });

  // ---- promo replies ----
  const replies = (list, options = {}) => open('XPromoReplies', app(rows(post({ by: 'ann', id: '100', opened: true }), ...list), { bar: '', ...options.app }), { url: options.url || 'https://x.com/ann/status/100' });
  test('promo replies go from a post\'s page, for the words, the card or the name', () => {
    const page = replies([
      post({ by: 'spam1', id: '201', text: 'More of me t.me/abc' }),
      post({ by: 'spam2', id: '202', extra: '<a target="_blank" href="https://t.co/x">onlyfans.com/me</a>' }),
      post({ by: 'spam3', id: '203', name: 'Lola 🔞' }),
      post({ by: 'spam4', id: '204', name: 'Lola <img alt="🔞" src="e.svg">' }),
      post({ by: 'spam5', id: '205', text: 'link in bio' }),
      post({ by: 'nice', id: '206', text: 'I liked this a lot' }),
      post({ by: 'nice2', id: '207', quote: quoted({ text: 'link in bio' }) }),
    ]);
    [1, 2, 3, 4, 5].forEach((i) => gone(page, `[data-href="/spam${i}/status/20${i}"]`, `spam ${i}`));
    stays(page, '[data-href="/nice/status/206"]', 'a reply');
    stays(page, '[data-href="/nice2/status/207"]', 'a reply that quotes one');
  });
  test('a promo reply is never the author\'s, the person\'s own or an older post', () => {
    const page = replies([
      post({ by: 'ann', id: '201', text: 'link in bio' }),
      post({ by: 'zoe', id: '202', text: 'link in bio' }),
      post({ by: 'old', id: '99', text: 'link in bio' }),
    ]);
    ['ann/status/201', 'zoe/status/202', 'old/status/99'].forEach((p) => stays(page, `[data-href="/${p}"]`, p));
    const web = replies([post({ by: 'ann', id: '201', text: 'link in bio' }), post({ by: 'spam', id: '202', text: 'link in bio' })], { url: 'https://x.com/i/web/status/100' });
    stays(web, '[data-href="/ann/status/201"]', 'the author\'s reply at an address without a name');
    gone(web, '[data-href="/spam/status/202"]', 'a stranger\'s there');
    stays(open('XPromoReplies', app(rows(post({ by: 'spam', id: '201', text: 'link in bio' })))), '[data-href="/spam/status/201"]', 'a post on Home');
  });

  test('a promo reply stays while somebody is signed in and it is not known who', () => {
    const list = [post({ by: 'ann', id: '100', opened: true }), post({ by: 'zoe', id: '201', text: 'link in bio' })];
    const shows = (cookie) => open('XPromoReplies', app(rows(...list), { bar: '' }).replace(/<button aria-label="Account menu">.*?<\/button>/, ''), { url: 'https://x.com/ann/status/100', cookie }).sees('[data-href="/zoe/status/201"]');
    check(shows('lang=en; twid=u%3D42'), 'it may be the person\'s own');
    check(!shows('lang=en'), 'nobody is signed in, so it is a stranger\'s');
    const cells = cell(oldPost({ by: 'ann', id: '100', opened: true })) + cell(oldPost({ by: 'zoe', id: '201', text: 'link in bio' }));
    const old = (cookie) => open('XPromoReplies', oldApp(cells).replace(/<a data-testid="AppTabBar_Profile_Link".*?<\/a>/, ''), { url: 'https://x.com/ann/status/100', cookie }).sees('a[href$="/zoe/status/201"]');
    check(old('lang=en; twid=u%3D42'), 'the same in the older client');
    check(!old('lang=en'), 'and there with nobody signed in');
  });

  // ---- what people link to ----
  const LINKS = ['https://x.com/i/grok/share/abc', '/i/grok/share/abc', 'https://x.com/i/grok', 'https://play.google.com/store/apps/details?id=a.b', 'https://apps.apple.com/app/x/id1', 'https://x.com/i/premium_sign_up'];
  test('a link to Grok, Premium or an app store stays in a post and in a message, in both clients', () => {
    const says = LINKS.map((h, i) => [h, `<div dir="auto">Look: ${typed(h).replace('<a ', `<a id="l${i}" `)} there</div>`]);
    const whole = (page, what) => says.forEach(([h], i) => stays(page, `#l${i}`, `${h} ${what}`));
    const chat = says.map(([, t]) => `<div role="row"><div class="bubble">${t}</div></div>`).join('');
    const layer = (inner) => `<div style="position:fixed">${inner}</div>`;
    whole(open('all', app(rows(...says.map(([, t], i) => post({ by: `p${i}`, id: String(i + 1), text: t })), ...feed(2, 50)))), 'in a post');
    whole(open('all', app('', { bar: '' }) + layer(`<div data-immersive-viewer="">${says.map(([, t]) => t).join('')}</div>`), { url: 'https://x.com/ann/status/1/mediaviewer' }), 'under a video');
    for (const path of ['/i/chat/1-2', '/messages/1-2'])
      for (const wrap of [(x) => x, layer]) whole(open('all', `<div data-app-frame=""><main>${wrap(chat)}</main></div>`, { url: `https://x.com${path}` }), `in a message on ${path}`);
    const cells = (list) => `<div role="dialog" id="layers">${list}</div>`;
    whole(open('all', oldApp(says.map(([, t], i) => cell(oldPost({ by: `p${i}`, id: String(i + 1), text: t }))).join(''))), 'in a post of the older client');
    whole(open('all', cells(says.map(([, t], i) => oldPost({ by: `p${i}`, id: String(i + 1), text: t.replace('dir="auto"', 'data-testid="card.wrapper"') })).join('')), { url: 'https://x.com/p1/status/1/photo/1' }), 'under a photo of the older client');
    whole(open('all', cells(chat.replace(/<div role="row">/g, '<div data-testid="messageEntry">')), { url: 'https://x.com/messages/1-2' }), 'in a message of the older client');
  });
  test('X\'s own links to Grok go, in its bars and menus', () => {
    const page = open('XPremiumGrok', app(rows(...feed(2)), { top: '<a id="grok" href="/i/grok">Grok</a>', bar: '<nav><a id="more" href="/i/grok?tab=1">Grok</a></nav>' }));
    gone(page, '#grok', 'the one in the bar');
    gone(page, '#more', 'the one in the menu');
  });

  // ---- pages that must stay whole ----
  test('a page of messages, a sign-in page and the settings lose nothing', () => {
    const chat = app(rows('<div h="60"><a href="/i/chat/1"><img alt="@dee">Dee: link in bio, limit</a></div>'), { bar: '<div><h1>Chat</h1></div>' });
    ['/i/chat', '/messages', '/settings/account', '/i/flow/login', '/notifications'].forEach((path) => {
      const page = open('all', chat, { url: `https://x.com${path}` });
      check(page.all('main *').filter((e) => e.localName !== 'style').every((e) => page.visible(e)), `something is hidden on ${path}`);
    });
  });

  // ---- the older client ----
  test('the older client\'s pages are treated as before', () => {
    const cells = cell(oldPost({ by: 'ann', id: '1' })) + cell(oldPost({ by: 'shop', id: '2', ad: true })) + cell(oldPost({ by: 'vid', id: '3', media: 'video' })) + cell(oldPost({ by: 'bob', id: '4' }));
    const page = open('defaults', oldApp(cells));
    stays(page, 'a[href="/ann/status/1"]', 'a post');
    stays(page, 'a[href="/vid/status/3"]', 'a video, whose switch is off');
    check(page.all('[data-testid="cellInnerDiv"]')[1].descendants().every((e) => !page.visible(e) || page.boxOf(e).height <= 1), 'the advert shows');
    page.wait(1000);
    check.is(1, totals(page)[0], 'one advert counted');
    const video = open('XHideVideos', oldApp(cells));
    check.is(1, video.boxOf(video.all('[data-testid="cellInnerDiv"]')[2]).height, 'the video\'s cell');
    stays(video, 'a[href="/bob/status/4"]', 'a post beside it');
  });
};
