'use strict';
// LinkedIn's phone feed as made-up markup: what a row's heading takes with it, and what it must not.
module.exports = ({ test, check, open }) => {
  const FEED = 'https://www.linkedin.com/feed/';
  const post = (id, name = 'Asha Example') =>
    `<div role="listitem" componentkey="update-card-${id}" id="${id}" h="300"><span>${name}</span><div data-testid="expandable-text-box">Post ${id}</div></div>`;
  const row = (id, title) => `<section id="${id}" h="200"><h2>${title}</h2><ul><li>One</li><li>Two</li></ul></section>`;
  const feed = (inner, list = 'data-testid="mainFeed"') => `<main><div><div ${list} id="feed">${inner}</div></div></main>`;
  const load = (inner, list) => open('linkedin', feed(inner, list), { url: FEED });
  /** The site adds a post to its list. */
  const add = (page, id) => {
    const holder = page.document.createElement('div');
    holder.innerHTML = post(id);
    page.change(() => { page.$('#feed').appendChild(holder.childNodes[0]); });
    page.wait(1600);
  };

  test('a row of strangers between two posts goes, the posts stay', () => {
    const page = load(post('a') + row('know', 'People you may know') + post('b') + row('videos', 'Videos for you') + post('c'));
    check(!page.sees('#know') && !page.sees('#videos'), 'both rows are gone');
    ['#a', '#b', '#c'].forEach((id) => check(page.sees(id), `${id} is still there`));
  });

  test('a row with other words in its heading stays', () => {
    const page = load(post('a') + row('own', 'Videos') + row('network', 'Your network') + post('b'));
    check(page.sees('#own') && page.sees('#network'), 'both rows are still there');
  });

  test('a post that only says the words stays', () => {
    const page = load(post('a', 'People you may know') + post('b'));
    check(page.sees('#a'), 'the post is still there');
  });

  test('a row that arrives before the first post does not take the feed with it', () => {
    const page = load(row('know', 'People you may know'));
    check(!page.sees('#know'), 'the row is gone');
    check(page.sees('#feed') || page.$('#feed').style.getPropertyValue('display') === '', 'the feed was not touched');
    add(page, 'late');
    check(page.sees('#late'), 'a post that arrives later shows');
    check(!page.sees('#know'), 'the row is still gone');
  });

  test('the page someone opened to find people or jobs is shown as it is', () => {
    ['/mynetwork/', '/mynetwork/grow/', '/jobs/', '/news/'].forEach((path) => {
      const page = open('linkedin', feed(row('know', 'People you may know') + row('jobs', 'Recommended jobs')), { url: `https://www.linkedin.com${path}` });
      check(page.sees('#know') && page.sees('#jobs'), `${path} still has its rows`);
    });
  });

  test('the same in a list Crux does not know by name', () => {
    const page = load(row('know', 'People you may know'), 'class="renamed"');
    add(page, 'late');
    check(page.sees('#late'), 'a post that arrives later shows');
    check(!page.sees('#know'), 'the row alone is gone');
    add(page, 'later');
    check(page.sees('#later'), 'and so does the next one');
  });
};
