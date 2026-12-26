package org.crux.ui.screen.home

/** A post of Instagram's, as [SiteScriptProfile.rowSelector]: wherever it stands, so that a page built another way ends too. */
internal const val INSTAGRAM_POST: String = "article"

/**
 * How a hidden post leaves the feed: folded to one pixel, in its place in the list. Taken out with
 * `display:none` it upsets the list, which goes by where the posts stand: it kept fetching while only a
 * few posts showed. Set this to false if folding does the same on a phone; a hidden post then stays as
 * an empty space of its own size, which the list cannot tell from a post.
 */
internal const val INSTAGRAM_FOLDS_POSTS: Boolean = true

/** Less than this at the top or bottom edge, in pixels, is not yet a post on the screen. */
private const val SCREEN_EDGE = 60

/** How many suggested posts may fold between two touches; see igGo below. */
internal const val INSTAGRAM_FOLDED_AT_ONCE_MAX: Int = 16

/** Instagram's line under the name of a post it suggests, in the languages it is known in. */
internal val IG_SUGGESTED_LABELS: List<String> =
    listOf(
        "Suggested for you",
        "Suggested posts",
        "Suggested Reels",
        "Vorschläge für dich",
        "Suggestions pour vous",
        "Sugerencias para ti",
        "Sugestões para você",
        "Suggeriti per te",
        "Voorgesteld voor jou",
        "Рекомендации для вас",
        "회원님을 위한 추천",
        "为你推荐",
        "आपके लिए सुझाव",
    )

/** The Follow button, never the one that says the person already does. The whole text has to match. */
internal val IG_FOLLOW_LABELS: List<String> =
    listOf(
        "Follow",
        "Follow back",
        "Folgen",
        "Suivre",
        "Seguir",
        "Segui",
        "Volgen",
        "Obserwuj",
        "Takip Et",
        "Подписаться",
        "フォローする",
        "팔로우",
        "关注",
        "關注",
        "फ़ॉलो करें",
    )

/** Instagram's word for a post that somebody passed on, in Latin or Cyrillic letters and in others. */
private const val REPOSTED_WORDS =
    "reposted|repostet|reposté|republié|reposteó|reposteado|republicó|republicado|repostou|republicou|repostato|" +
        "ripostato|ripubblicato|gerepost|репост|repostował|repostowała|repostladı"

private const val REPOSTED_SIGNS = "リポスト|再投稿|리포스트|재게시|转发|轉發|转贴|轉貼|रीपोस्ट"

/** The CSS rules that hide whole posts of the feed that [selector] finds by itself, such as an advert by its link. */
internal fun instagramHiddenPostCss(selector: String): List<String> =
    if (INSTAGRAM_FOLDS_POSTS) {
        foldedRowCss(selector)
    } else {
        listOf("$selector,$selector *{visibility:hidden!important;pointer-events:none!important}")
    }

private val IN_BRACKETS = Regex("""\([^()]*\)|\[[^\[\]]*]""")

/** True when [selector] picks posts of the feed themselves, not something in or around them. */
internal fun picksInstagramPosts(selector: String): Boolean {
    var plain = selector.trim()
    while (true) {
        val shorter = IN_BRACKETS.replace(plain, "")
        if (shorter == plain) break
        plain = shorter
    }
    return Regex("^article(?![\\w-])").containsMatchIn(plain.split(Regex("[\\s>+~]+")).last())
}

/**
 * What the row tests of Instagram's switches share: reading a post, and what is known of the feed.
 *
 * The first rule is to show too much rather than hide a post by somebody the person follows. A post is
 * taken for a suggestion only by Instagram's own word for it, by its offer to follow the one account the
 * post names, or by its place after Instagram's "You're all caught up" and the heading that follows it.
 * A post that names two accounts always stays, and so does one that somebody passed on (its header says
 * so), and one that has been on the screen.
 *
 * The posts are looked at as they arrive, before they are drawn (see [ROW_MARKS_JS]), and only on the
 * home feed: on a profile, a hashtag, a search or one post's page the person asked to see them.
 *
 * No post is hidden anywhere else. The engine's own look for labels does not know when a feed has ended,
 * and a feed it empties would load page after page, so here its words are taken from it: should
 * Instagram build its posts in another way, they all show.
 */
internal val INSTAGRAM_ROW_JS: String =
    """
    var igLabels=postLabels;
    postLabels=null;
    var igAll=function(e,sel){return [].slice.call(e.querySelectorAll(sel))};
    var igPathOf=function(a){return (a.getAttribute('href')||'').replace(/^https?:\/\/[^\/]+/i,'').replace(/[?#].*$/,'')};
    // The account a link leads to, or ''.
    var igWhoOf=function(a){
      var m=/^\/([A-Za-z0-9._]+)\/?$/.exec(igPathOf(a));
      return m&&!/^(?:explore|reels?|p|tv|stories|direct|accounts|about|legal|ads|web|developer|privacy|terms|archive|your_activity|notifications|create)$/i.test(m[1])?m[1].toLowerCase():'';
    };
    // The post's own code, the same in every address Instagram has for it. An advert has none.
    var igCodeOf=function(r){
      var links=r.querySelectorAll('a[href]');
      for(var i=0;i<links.length;i++){
        var m=/^\/(?:[A-Za-z0-9._]+\/)?(?:p|reels?|tv)\/(?!audio\/)([A-Za-z0-9_-]+)\/?$/.exec(igPathOf(links[i]));
        if(m)return m[1];
      }
      return '';
    };
    // What an element says, without the names of its icons.
    var igWords=function(e){
      var t=e.textContent||'';
      igAll(e,'svg').forEach(function(s){t=t.replace(s.textContent||'','')});
      return clean(t);
    };
    var igIsSuggestLabel=function(t){return !!(igLabels&&t&&t.length<=60&&igLabels.test(t)&&!(adLabels&&adLabels.test(t)))};
    var igIsAdLabel=function(t){return !!(adLabels&&t&&t.length<=60&&adLabels.test(t))};
    var igFollowRx=/${labelPattern(IG_FOLLOW_LABELS)}/i;
    // The part of a post above its picture: who posted it, the line under the name, the Follow button.
    var igHeadOf=function(r){
      var e=igAll(r,'a[href]').filter(igWhoOf)[0]||null;
      while(e&&e.parentElement&&e.parentElement!==r&&!e.parentElement.querySelector('section,video,ul'))e=e.parentElement;
      return e;
    };
    // "ann reposted": the post came from somebody the person follows, whoever wrote it. Somebody's name
    // is a word of its own, so an account called repost_daily does not count.
    var igRepostRx=/(?:^|\s)(?:$REPOSTED_WORDS)(?=\s|$)|$REPOSTED_SIGNS/i;
    var igIsReposted=function(head){
      return igAll(head,'span,div,a,p').some(function(n){return (n.textContent||'').length<=80&&igRepostRx.test(igWords(n))});
    };
    // Instagram's own mark on a post it suggests: the line under the name, or the offer to follow the one
    // account the post names. A post that names two may be by somebody the person follows together with
    // somebody else, and then the offer is about the other one, so such a post always stays.
    var igIsMarked=function(head,names){
      if(names.length!==1)return false;
      if(igAll(head,'span,div,a,p').some(function(n){return igIsSuggestLabel(clean(uBadgeText(n)))}))return true;
      var says=igAll(head,'button,[role="button"]').filter(function(b){return !b.querySelector('button,[role="button"]')}).map(igWords).filter(Boolean);
      return says.length===1&&igFollowRx.test(says[0]);
    };
    // An advert by its link or its label. What people wrote under a post never counts.
    var igIsAdvert=function(r){
      if(r.querySelector('a[href*="/ads/"]'))return true;
      var bar=r.querySelector('section');
      return !!adLabels&&igAll(r,'span,div,a,p').some(function(n){
        if(bar&&(bar.compareDocumentPosition(n)&4))return false;
        return igIsAdLabel(clean(uBadgeText(n)))&&!(excludeSel&&n.closest(excludeSel))&&!uInBodyOrMedia(n,r);
      });
    };
    // Read once, and again when the post says something else.
    var igKnown=new WeakMap();
    var igRead=function(r){
      var code=igCodeOf(r),size=(r.textContent||'').length+'|'+code,k=igKnown.get(r);
      if(k&&k.size===size)return k;
      var head=igHeadOf(r),names=[];
      if(head)igAll(head.parentElement,'a[href]').forEach(function(a){var w=head.contains(a)&&igWhoOf(a);if(w&&names.indexOf(w)<0)names.push(w)});
      var passedOn=!!head&&names.length===1&&igIsReposted(head);
      k={size:size,code:code,names:names,passedOn:passedOn,marked:!!head&&!passedOn&&igIsMarked(head,names),ad:igIsAdvert(r)};
      igKnown.set(r,k);
      return k;
    };
    var igFeed=null,igBatch=null,igDue=false,igEnd=null,igVideos=new Set();
    // What is known of the feed at this address, by post, because Instagram takes a post that is far away
    // out of the page and builds it anew later. up: posts left visible. read: those that were on the
    // screen. gone: hidden ones. big: hidden ones that keep their size. past: posts after Instagram's own
    // "all caught up" and its heading over the suggestions. people: who posted before that. tail: hidden
    // ones with no visible post after them. said: the app knows of the end. open: from the end on,
    // suggestions show. tall: the list's height since the page stops at the end. loose: it grew after
    // that, so the page may not stop there.
    var igFeedHere=function(){
      if((location.pathname||'')!=='/')return null;
      var v=/[?&]variant=([a-z_]+)/i.exec(location.search||''),at=v?v[1]:'';
      if(!igFeed||igFeed.at!==at){
        igFeed={at:at,up:new Set(),read:new Set(),gone:new Set(),big:new Set(),past:new Set(),people:new Set(),tail:new Set(),caught:false,ended:false,said:false,open:false,tall:0,loose:false,extra:0,input:0,run:0,news:Date.now()};
      }
      return igFeed;
    };
    var igRows=function(){
      if(!igBatch)igBatch=igAll(document,rowSel).filter(function(r){return !r.closest('[role="dialog"]')});
      return igBatch;
    };
    var igNewInput=function(f){if(f.input!==lastInput){f.input=lastInput;f.run=0;if(!f.ended)f.big.clear();}};
    // Nothing in Instagram's page looks at the height of an advert, so on the home feed adverts and what
    // a public list hides fold too, but no more of them at once than suggestions do. The last strip of
    // the screen, which Instagram's own bar covers, counts as below it: what little shows there moves.
    rowEdge=$SCREEN_EDGE;
    rowFolds=function(kind){
      if(kind==='x')return true;
      var f=igFeedHere();
      if(!f)return false;
      igNewInput(f);
      return ++f.run<=$INSTAGRAM_FOLDED_AT_ONCE_MAX;
    };
    // Folds a post away. When many went since the person last moved, or the feed has ended, a post keeps
    // its size and is only blank: the end of the list stays far below the screen and Instagram stops
    // fetching more of what nobody will see.
    var igGo=function(f,code){
      igNewInput(f);
      if(!f.gone.has(code)){
        f.gone.add(code);
        f.tail.add(code);
        f.news=Date.now();
        f.run++;
        if(f.ended)f.extra++;
        if(f.ended||f.run>$INSTAGRAM_FOLDED_AT_ONCE_MAX)f.big.add(code);
      }
      return f.big.has(code)||!$INSTAGRAM_FOLDS_POSTS?$ROW_BLANK:true;
    };
    // The feed this post is in and its code, or null where posts always stay.
    var igInFeed=function(r){
      var f=igFeedHere();
      if(!f||(f.open&&f.extra>$INSTAGRAM_PAST_END_MAX)||r.closest('[role="dialog"]'))return null;
      igLookSoon();
      var k=igRead(r);
      return k.code&&!f.read.has(k.code)?{feed:f,post:k}:null;
    };
    var igOnScreen=function(r){
      var b=r.getBoundingClientRect(),vh=window.innerHeight||document.documentElement.clientHeight||0;
      return b.height>40&&b.bottom>$SCREEN_EDGE&&b.top<vh-$SCREEN_EDGE;
    };
    // A post that was left visible and is on the screen stays, although a word that would hide it comes
    // now, while the finger moves: it would leave a hole of its own size under the eyes.
    var igIsSeen=function(f,r,code){
      if(f.gone.has(code)||!f.up.has(code)||!igOnScreen(r))return false;
      f.read.add(code);
      return true;
    };
    // What a post that is hidden already is now, for a page over the feed: while the feed waits under it,
    // nothing in it may change its size.
    var igAsIs=function(r){var m=r.getAttribute(rowMark);return m==='2'?$ROW_BLANK:m==='1'};
    var igAsLeft=function(r){return !igFeedHere()&&!!igFeed&&igFeed.gone.has(igRead(r).code)&&igAsIs(r)};
    // Rows of the feed that the switches hide (see TweakRule.rowTest).
    var igAd=function(r){
      igLookSoon();
      if(!igRead(r).ad)return false;
      return isImmersive()||isAuthPage()||postDetailId()!==null?igAsIs(r):true;
    };
    var igSuggested=function(r){
      var at=igInFeed(r);
      if(!at)return igAsLeft(r);
      var past=igIsPast(at.feed,r,at.post);
      if(at.feed.open&&!at.feed.gone.has(at.post.code))return false;
      if(!(at.post.marked||past)||igIsSeen(at.feed,r,at.post.code))return false;
      return igGo(at.feed,at.post.code);
    };
    var igVideoPost=function(r){
      var at=igInFeed(r);
      if(!at)return igAsLeft(r);
      var has=!!r.querySelector('video')||igAll(r,'a[href]').some(function(a){return /^\/(?:[^\/]+\/)?reels?\/(?!audio\/)[A-Za-z0-9_-]+\/?$/i.test(igPathOf(a))});
      if(has)igVideos.add(at.post.code);
      return has&&!igIsSeen(at.feed,r,at.post.code)?igGo(at.feed,at.post.code):false;
    };
    // The list the posts stand in. One post alone may stand in boxes of its own there.
    var igListOf=function(rows){
      var list=rows[0].parentElement;
      while(list&&!list.contains(rows[rows.length-1]))list=list.parentElement;
      while(list&&list.children.length===1&&list.parentElement&&!list.parentElement.matches('main,[role="main"],body'))list=list.parentElement;
      return list;
    };
    // Instagram's own notes between the posts: "You're all caught up" and the heading over suggestions.
    var igNotes=function(){
      var rows=igRows(),out={caught:null,heading:null};
      if(!rows.length)return out;
      var list=igListOf(rows);
      [].forEach.call(list?list.children:[],function(c){
        if(c.matches(rowSel)||c.querySelector('article,'+rowSel))return;
        var t=igWords(c);
        if(!out.caught&&(c.querySelector('a[href*="variant=past_posts"],img[src*="illo-confirm"]')||/^you.re all caught up/i.test(t)))out.caught=c;
        else if(igIsSuggestLabel(t))out.heading=c;
      });
      return out;
    };
    var igIsBefore=function(a,b){return !!(a.compareDocumentPosition(b)&4)};
    // After both notes Instagram no longer marks every post it suggests.
    var igIsPast=function(f,r,post){
      var isStranger=post.names.length===1&&!post.passedOn&&!f.people.has(post.names[0]);
      if(f.past.has(post.code))return isStranger;
      var rows=igRows(),b=rows[rows.indexOf(r)-1],n=igNotes();
      if(n.caught)f.caught=true;
      var past=(b&&f.past.has(igRead(b).code))||(f.caught&&!!n.heading&&igIsBefore(n.heading,r)&&(!n.caught||igIsBefore(n.caught,n.heading)));
      if(!past){if(!post.marked)post.names.forEach(function(w){f.people.add(w)});return false;}
      f.past.add(post.code);
      return isStranger;
    };
    // Looks at the feed as a whole once this batch of posts is marked, still before it is drawn.
    var igLookSoon=function(){
      if(igDue)return;
      igDue=true;
      Promise.resolve().then(function(){
        igDue=false;
        igBatch=null;
        try{igSee();if(igEnd)igEnd();}catch(e){}
        igBatch=null;
      });
    };
    // A post that was on the screen stays there for good. Looked at only while nothing moves.
    var igSee=function(){
      var f=igFeedHere();
      if(!f||holdFor(Date.now())>0)return;
      igRows().forEach(function(r){
        var c=r.hasAttribute(rowMark)?'':igRead(r).code;
        if(c&&!f.read.has(c)&&igOnScreen(r))f.read.add(c);
      });
    };
    """.trimIndent()
