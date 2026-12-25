'use strict';
// Made-up pages in the shape of Instagram's phone site. Every name and word in them is invented.
const icon = (name) => `<svg aria-label="${name}"><title>${name}</title></svg>`;
const person = (name) => `<a href="/${name}/" role="link">${name}</a>`;

/** A post of the feed. label is the line under the name, follow the button in its header. */
const post = ({ id, by = 'ann', with: second = '', others = '', label = '', follow = '', ad = false, media = '', words = 'a caption', audio = false, h = 500 }) => `
<article><div>
  <div><div role="button"><img alt="${by}'s picture"></div>
    <div><div>${person(by)}${second && `<span>and</span>${person(second)}`}${others && `<span>and</span><button><span>${others}</span></button>`}
      ${ad ? '' : `<a href="/p/${id}/"><time>2 h</time></a>`}${follow && `<div role="button"><div>${follow}</div></div>`}</div>
      <div>${label && `<span dir="auto"><span>${label}</span></span>`}${audio ? `<a href="/reels/audio/1/">${by} · Original audio</a>` : ''}</div></div>
    <div role="button">${icon('More options')}</div></div>
  <div h="${h}">${ad ? '<a href="/ads/redirect/?x=1">shop now</a>' : media === 'reel' ? `<a href="/reels/${id}/"><video></video></a>` : media === 'video' ? '<video></video>' : '<img>'}</div>
  <div><section><span role="button">${icon('Like')}</span><span role="button">12</span></section>
    <div>${person(by)}<span dir="auto">${words}</span></div></div>
</div></article>`;
const suggested = (id, more = {}) => post({ id, by: `stranger_${String(id).toLowerCase()}`, label: 'Suggested for you', follow: 'Follow', ...more });
const caughtUp = '<div h="200"><img src="https://static.example/illo-confirm-refresh.png"><span>You\'re all caught up</span><a href="/?variant=past_posts">View older posts</a></div>';
const heading = '<div h="40"><span>Suggested posts</span></div>';
const feed = (...items) => `<div><section><main role="main"><div h="100" id="stories"><ul><li><div role="button">ben</div></li></ul></div>
<div><div id="list">${items.join('')}</div><div><div id="spinner" role="progressbar" data-visualcompletion="loading-state" h="48">${icon('Loading')}</div></div></div></main></section>
<div role="navigation"><a href="/">Home</a><a href="/reels/" id="reels">Reels</a></div></div>`;

/** The feed's list: it asks for the next page while its spinner is less than a screen below the screen. */
const pages = (page, items, per = 10) => {
  const list = page.$('#list');
  let next = 0;
  const state = {
    asked: 0,
    wait(ms) {
      for (let t = 0; t < ms; t += 200) {
        const spinner = page.$('#spinner');
        if (spinner && next < items.length && page.own(spinner, 'position') !== 'fixed' && page.boxOf(spinner).top < 1600) {
          state.asked++;
          page.add(list, items.slice(next, next += per).join(''));
        }
        page.wait(200);
      }
    },
  };
  return state;
};

const FULL = '0,0,412,800';
/** One Reel, as it fills the screen, with what lies over it. */
const reel = (id, { extra = '', at = FULL } = {}) => `<div class="item" at="${at}"><video at="${at}"></video>
<div role="button" class="surface" at="${at}"></div><div role="button" class="like" at="350,500,48,48">${icon('Like')}</div>
<div role="slider" class="seek" at="0,740,412,20"></div><a href="/user_${id}/" at="12,700,100,20">user</a>${extra}</div>`;
const SNAPS = 'overflow-y:auto;scroll-snap-type:y mandatory';
/** The player: a list that snaps from one Reel to the next. */
const player = (inside, style = SNAPS) => `<div id="player" style="${style}" at="${FULL}" long="4000">${inside}</div>`;
const reelPage = (inside) => `<main role="main">${inside}</main>`;
const chat = (over = '') => `<main role="main"><div id="log" style="overflow-y:auto" at="0,50,412,700" long="3000"><div at="20,100,200,300" id="bubble"><video at="20,100,200,300"></video></div></div>
<div contenteditable="true" role="textbox" id="write" at="0,750,412,50"></div></main>${over}`;
const layer = (inside, more = '') => `<div id="layer" ${more} style="position:fixed" at="${FULL}">${inside}</div>`;
const comments = '<div id="sheet" style="position:fixed;background-color:rgb(255, 255, 255)" at="0,320,412,480"><div id="comments" style="overflow-y:auto" at="0,360,412,390" long="2000"><div id="comment" at="0,400,412,40">hello</div></div><textarea at="0,750,412,50"></textarea></div>';
const caption = '<div id="caption" style="overflow-y:auto" at="12,520,300,180" long="900"><p at="12,520,300,180">many words</p></div>';
const pictures = '<div role="presentation" at="0,0,412,500"><ul at="0,0,412,500"><li at="0,0,412,500" id="picture"></li><li at="412,0,412,500"></li></ul></div>';

module.exports = { post, suggested, caughtUp, heading, feed, pages, reel, player, reelPage, chat, layer, comments, caption, pictures, SNAPS, FULL };
