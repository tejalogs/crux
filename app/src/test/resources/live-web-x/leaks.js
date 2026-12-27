'use strict';
// The watcher that tells the app when an advert got past the data filter, on both of X's clients.
module.exports = ({ test, check, script, Page, app, rows, post, person, trend, promotedTrend, oldApp, oldPost, cell }) => {
  const watch = (html, options = {}) => new Page({ scripts: [script('leaks')], html, ...options });
  const told = (page) => { page.wait(2500); return page.sent.splice(0).map((m) => (m.level === 'log' ? Number(m.text.split(':').pop()) : m.text)); };
  const ad = (id, by = 'shop') => post({ by, id: String(id), ad: 'link' });
  const li = (page, i) => page.$(`li[data-index="${i}"]`);

  for (const has of [true, false]) {
    test(`an advert in the newer client counts once, by its address${has ? '' : ' (a WebView without :has())'}`, () => {
      const page = watch(app(rows(post({ id: '1' }), ad(5), post({ id: '2' }))), { has });
      check.is([1], told(page), 'the one there from the start');
      page.change(() => { li(page, 1).innerHTML = post({ id: '3' }); });
      page.change(() => { li(page, 1).innerHTML = ad(5); });
      check.is([], told(page), 'the same one back in its row');
      page.change(() => { li(page, 0).innerHTML = ad(6, 'deli'); li(page, 2).innerHTML = post({ id: '7', ad: 'boosted' }); });
      check.is([2], told(page), 'two new ones together');
    });
  }
  test('an advert X takes off its list at once is still counted', () => {
    const page = watch(app(rows(post({ id: '1' }), post({ id: '2' }))));
    page.change(() => { li(page, 1).innerHTML = ad(5); });
    page.wait(50);
    page.change(() => { li(page, 1).innerHTML = post({ id: '3' }); });
    check.is([1], told(page), 'adverts');
  });
  test('a promoted trend and a row X calls promoted count, an organic page does not', () => {
    check.is([2], told(watch(app(rows(`<div>${trend(1)}${promotedTrend}</div>`, [post({ id: '4' }), 'promoted-tweet-4'])))), 'adverts');
    const calm = rows(post({ id: '1', label: 'Paid partnership' }), post({ id: '2', extra: '<a target="_blank" href="https://shop.example/?twclid=2abc">shop.example</a>' }), person('dee'), trend(2));
    check.is([], told(watch(app(calm))), 'none');
  });
  test('the older client counts each new advert cell', () => {
    const page = watch(oldApp(cell(oldPost({ id: '1' })) + cell(oldPost({ id: '2', ad: true }))));
    check.is([1], told(page), 'the first');
    const box = page.document.createElement('div');
    box.innerHTML = cell(oldPost({ id: '3', ad: true })) + cell(oldPost({ id: '4' }));
    page.change(() => { page.$('section div').appendChild(box); });
    check.is([1], told(page), 'the next');
  });
  test('it only looks', () => {
    const html = app(rows(post({ id: '1' }), ad(5)));
    const plain = new Page({ html }), page = watch(html);
    page.touch(); page.wait(5000);
    const all = (p) => p.all('*').map((e) => [e.localName, [...e.attrs.entries()]]);
    check.is(all(plain), all(page), 'the page');
    check.is([], page.writes, 'saved');
  });
};
