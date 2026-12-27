'use strict';
// X opens on Following, newest posts first: what the script for the first page saves, and when not.
module.exports = ({ test, check, script, Page, app, rows, post }) => {
  const opened = (options) => new Page({ scripts: [script('following')], html: app(rows(post())), cookie: 'lang=en; twid="u=42"; x=1', ...options });
  const chosen = [['home.selectedTimeline.42', 'following'], ['home.followingSort.42', 'recent']];
  test('X opens on Following, newest first, for the person signed in', () => {
    check.is(chosen, opened({}).writes, 'what is saved');
    check.is(chosen, opened({ cookie: 'twid=u%3D42' }).writes, 'with the cookie in its other form');
    check.is(chosen, opened({ storage: { 'home.selectedTimeline.42': 'for-you', 'home.followingSort.42': 'popular', 'home.selectedTimeline.7': 'for-you' } }).writes, 'over X\'s own choice, and nobody else\'s');
  });
  test('only what differs is saved, and only on X, signed in, in the page itself', () => {
    check.is([], opened({ storage: Object.fromEntries(chosen) }).writes, 'when both are right');
    check.is([chosen[1]], opened({ storage: { 'home.selectedTimeline.42': 'following', 'home.followingSort.42': 'popular' } }).writes, 'when one is');
    check.is([], opened({ cookie: 'lang=en' }).writes, 'signed out');
    check.is([], opened({ url: 'https://notx.com/home' }).writes, 'on another site');
    check.is([], opened({ framed: true }).writes, 'in a frame');
    check.is(chosen, opened({ url: 'https://mobile.x.com/home' }).writes, 'on an address of X\'s');
  });
};
