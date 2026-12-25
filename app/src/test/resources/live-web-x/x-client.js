'use strict';
// Made-up pages in the shape X's two web clients draw, with invented people. No real post is here.

// ---- the newer client: one list, `li[data-index]`, one row for one entry ----
const icon = (name) => `<svg><use href="#icon-${name}"></use></svg>`;
const action = (name, count, inner = '') => `<div data-engagement-action="${name}">${inner || `<button aria-label="${name}" aria-pressed="false">${icon(name)}<span class="n">${count}</span></button>`}</div>`;

/**
 * A post. ad: '' none, 'link' the "Ad" link beside the menu, 'boxed' the same inside a box of its own,
 * 'id' the label's id, 'disclosure' X's marker, 'boosted' the rocket line, 'domain' no label but an
 * advert's click id. label: a paid partnership label. opened: the post its page belongs to.
 */
function post({ by = 'ann', id = '1001', text = 'Words', name = '', ad = '', opened = false, media = '', quote = '', label = '', beside = '', extra = '', h = 200, after = '', role = 'link' } = {}) {
  const path = `/${by}/status/${id}`;
  const adLink = `<a class="x-link" href="/${by}">Ad</a>`;
  const mark = { link: adLink, boxed: `<div class="w">${adLink}</div>`, disclosure: `<span data-ad-disclosure="">${adLink}</span>`, id: `<span id="_r_${id}-promoted">Anzeige</span>` }[ad] || '';
  const timed = ad === '' ? `<span class="t"><a href="${path}">2h</a></span>` : '';
  const more = `<button data-slot="xds-menu-trigger" aria-label="More">${icon('more-dots-hor')}</button>`;
  const box = opened ? `<div data-navigation-stop="" tabindex="-1">` : `<div role="${role}" tabindex="0" id="_r_${id}" data-href="${path}" data-navigation-stop="">`;
  const overlay = opened ? '' : `<a aria-hidden="true" tabindex="-1" href="${path}"></a>`;
  return `${box}${overlay}<article class="flex flex-col gap-1" h="${h}">`
    + (ad === 'boosted' ? `<div>${icon('rocket')}<span>Boosted by Bo</span></div>` : '')
    + `<div data-post-avatar="true"><a class="x-link" href="/${by}"><div class="x-avatar"><img alt="@${by}"></div></a></div>`
    + `<div><div class="x-middot-group"><a href="/${by}"><div>${name || by}</div></a><a href="/${by}"><span>@${by}</span></a>${timed}</div>`
    + `<div class="flex shrink-0">${mark}${more}</div></div>`
    + `${text ? `<div dir="auto" id="_r_${id}-text"><span>${text}</span></div>` : ''}${label ? `<div><a target="_blank" href="https://help.x.com/rules-and-policies/paid-partnerships-policy">${label}</a>${beside}</div>` : ''}`
    + (media === 'video' ? '<div><video poster="https://pbs.twimg.com/amplify_video_thumb/1/img/a.jpg"></video></div>' : '')
    + (media === 'poster' ? '<div><img alt="Video thumbnail" src="https://pbs.twimg.com/ext_tw_video_thumb/1/pu/img/a.jpg"></div>' : '')
    + (media === 'photo' ? '<div><img alt="Image" src="https://pbs.twimg.com/media/a.jpg"></div>' : '')
    + (ad === 'domain' ? '<a target="_blank" href="https://shop.example/a?twclid=2abc">Ad from shop.example</a>' : '')
    + `${quote}${extra}<div role="group" aria-label="7 replies, 3 likes">${action('reply', 7, `<a href="/compose/post?in_reply_to=${id}">${icon('reply')}<span>7</span></a>`)}${action('retweet', 2)}${action('like', 3)}`
    + `<div><a aria-label="View count" href="${path}/analytics">90</a></div>${action('bookmark', 1)}</div>`
    + `</article>${after}</div>`;
}
const quoted = ({ by = 'cal', id = '900', text = 'Quoted words', media = '', label = '' } = {}) =>
  `<div data-slot="embedded-tweet-frame" class="embedded-tweet" role="link" data-navigation-stop="" data-href="/${by}/status/${id}"><article><a href="/${by}">${by}</a><a href="/${by}/status/${id}">1d</a><div dir="auto">${text}</div>${label ? `<a target="_blank" href="https://help.x.com/rules-and-policies/paid-partnerships-policy">${label}</a>` : ''}${media === 'video' ? '<video></video>' : ''}</article></div>`;

/** One row. key: the entry's id, only in one of X's two lists. */
const row = (index, inner, key = '') => `<li data-index="${index}"${key ? ` data-key="${key}"` : ''} style="position:absolute;transform:translateY(0px)">${inner}</li>`;
const rows = (...inner) => inner.map((x, i) => (Array.isArray(x) ? row(i, x[0], x[1]) : row(i, x))).join('');
const heading = (text) => `<div h="40"><h2>${text}</h2></div>`;
const person = (by) => `<div role="link" data-navigation-stop="" data-href="/${by}" h="70"><div class="x-avatar"><img alt="@${by}"></div><span>${by}</span><button>Follow</button></div>`;
const whoToFollow = (title = 'Who to follow') => `<div>${heading(title)}${person('dee')}${person('eli')}<a href="/i/connect_people?user_id=5" h="40">Show more</a></div>`;
const trend = (n, more = '') => `<div role="link" data-navigation-stop="" data-href="/i/trending/${n}" h="60"><span>Topic ${n}</span>${more}</div>`;
const promotedTrend = `<div role="link" data-navigation-stop="" data-href="/search?q=soap" h="60"><span>#soap</span>${icon('promoted-square-fill')}<span>Promoted by Soap</span></div>`;

const tabs = (selected = 'following') => `<div role="tablist"><a role="tab" data-pinned-timeline="for-you" aria-selected="${selected === 'for-you'}" href="/home">Für dich</a><a role="tab" data-pinned-timeline="following" aria-selected="${selected === 'following'}" href="/home">Folge ich</a></div>`;
/** The whole page of the newer client around a list. */
const app = (list, { top = '', bar = tabs(), me = 'zoe' } = {}) =>
  `<div data-app-frame=""><header data-page-header="" data-top-chrome=""><div><button aria-label="Account menu"><img alt="@${me}"></button></div>${top}</header><main>${bar}<div><ul class="list">${list}</ul></div></main></div>`;

// ---- the older client: `cellInnerDiv` cells ----
const oldPost = ({ by = 'ann', id = '1001', text = 'Words', ad = false, opened = false, media = '', label = '', name = '', quote = '' } = {}) => {
  const inner = `<article data-testid="tweet" ${opened ? 'tabindex="-1"' : 'tabindex="0"'}><div data-testid="User-Name"><a href="/${by}"><div>${name || by}</div></a><a href="/${by}"><div>@${by}</div></a>${ad ? '' : `<a href="/${by}/status/${id}"><time datetime="2026-12-24T10:00:00.000Z">2h</time></a>`}</div>${ad ? '<div><span>Ad</span></div>' : ''}<button data-testid="caret"></button>`
    + `<div data-testid="tweetText">${text}</div>${label ? `<a href="https://help.x.com/rules-and-policies/paid-partnerships-policy">${label}</a>` : ''}${media === 'video' ? '<div data-testid="videoPlayer"><video></video></div>' : ''}${quote}<div role="group"><button data-testid="reply"></button><button data-testid="bookmark"></button></div></article>`;
  return ad ? `<div data-testid="placementTracking">${inner}</div>` : inner;
};
const cell = (inner, h = 200) => `<div data-testid="cellInnerDiv" style="position:absolute;transform:translateY(0px)"><div h="${h}">${inner}</div></div>`;
const oldApp = (cells, { me = 'zoe' } = {}) =>
  `<div id="react-root"><header role="banner"><nav role="navigation"><a data-testid="AppTabBar_Profile_Link" href="/${me}">Profile</a></nav></header><main role="main"><div data-testid="primaryColumn"><section role="region"><h1>Home</h1><div>${cells}</div></section></div></main></div>`;

module.exports = { icon, action, post, quoted, row, rows, heading, person, whoToFollow, trend, promotedTrend, tabs, app, oldPost, cell, oldApp };
