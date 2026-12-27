'use strict';
// The unread dot in the app reads the counts X shows on its own bar, on both of X's clients.
module.exports = ({ test, check, script, Page, app, rows, post, oldApp, oldPost, cell }) => {
  const watch = (html, url) => new Page({ scripts: [script('unread')], html, ...(url ? { url } : {}) });
  const told = (page) => { page.wait(2500); return page.sent.splice(0).filter((m) => m.level === 'debug').map((m) => Number(m.text.split(':').pop())); };
  const badge = (n) => (n ? `<span class="b"><span aria-label="${n}">${n}</span></span>` : '');
  const link = (href, name, inner = '') => `<a href="${href}" aria-label="${name}"><svg></svg>${inner}</a>`;
  const bar = (bell, chat, tag = 'nav') =>
    `<${tag} class="bar">${link('/home', 'Home')}${link('/explore', 'Explore')}${link('/i/grok', 'Grok')}${link('/notifications', 'Notifications', badge(bell))}${link('/i/chat', 'Chat', badge(chat))}</${tag}>`;
  const feed = app(rows(post({ id: '1', text: '7' }), post({ id: '2' })));

  for (const tag of ['nav', 'div']) {
    test(`the newer client's notifications and chats are added up (in a ${tag})`, () => {
      const page = watch(feed + bar(3, 12, tag));
      check.is([15], told(page), 'both');
      page.change(() => { page.$('a[href="/notifications"] .b').remove(); });
      check.is([12], told(page), 'only chats');
      page.change(() => { page.$('a[href="/i/chat"] .b').remove(); });
      check.is([0], told(page), 'all read');
      page.change(() => { page.$('.bar').setAttribute('class', 'bar big'); });
      check.is([], told(page), 'nothing new to tell');
    });
  }
  test('a badge above 99 and a dot without a number', () => {
    check.is([99], told(watch(feed + bar('99+', ''))), 'the most X writes');
    const dot = feed + bar('', '').replace('aria-label="Chat"><svg></svg>', 'aria-label="Chat"><svg></svg><span class="dot"></span>');
    check.is([0], told(watch(dot)), 'a dot counts nothing');
  });
  test('the older client, and never one kind of message twice', () => {
    const nav = `<nav role="navigation">${link('/notifications', 'Notifications (5 unread notifications)')}${link('/messages', 'Direct Messages (2 unread)')}</nav>`;
    check.is([7], told(watch(oldApp(cell(oldPost({ id: '1' }))) + nav)), 'both');
    check.is([7], told(watch(oldApp(cell(oldPost({ id: '1' }))) + nav + link('/i/chat', 'Chat', badge(2)))), 'with the new chat link beside it');
  });
  test('it says nothing before the bar is there, while a post is written, or on another site', () => {
    check.is([], told(watch(feed)), 'no bar');
    check.is([], told(watch(feed + bar(3, 0), 'https://x.com/compose/post')), 'writing');
    check.is([], told(watch(feed + bar(3, 0), 'https://example.com/home')), 'elsewhere');
  });
  test('it only looks', () => {
    const plain = new Page({ html: feed + bar(3, 1) }), page = watch(feed + bar(3, 1));
    page.wait(5000);
    const all = (p) => p.all('*').map((e) => [e.localName, [...e.attrs.entries()]]);
    check.is(all(plain), all(page), 'the page');
    check.is([], page.writes, 'saved');
  });
};
