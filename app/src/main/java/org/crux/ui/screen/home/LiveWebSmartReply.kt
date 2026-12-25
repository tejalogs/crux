package org.crux.ui.screen.home

import android.webkit.WebView
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.crux.R
import org.crux.model.AccountType
import org.crux.model.MicroBlogKey
import org.crux.ui.route.DeeplinkRoute
import org.crux.ui.lock.AppLock
import org.crux.ui.route.toUri

internal data class LiveWebPost(
    val text: String,
    val author: String,
    val handle: String = "",
)

/**
 * Shared, read-only helpers for the smart-reply and bookmark scripts (plain ES5, no :has()).
 *
 * focalPost: on a post's own page (X /status/<id>, Instagram /p/<id>/ or /reel/<id>/, LinkedIn
 * /feed/update/<urn>/) the post that was opened, while it is on screen. On X that is the article
 * whose own time link (outside any quoted post) points at the id in the URL, else X's focused
 * article; on Instagram the one carrying the post's own link (exactly /p|reel/<id>/, never a
 * comment, likers or comments link), an article before a list item; on LinkedIn the one linking to
 * (or carrying) that urn; else the first on screen, since the opened post comes before its
 * comments there. Each path is matched only on its own site's host, so a Reddit /r/tv/ or
 * /r/p/ page never takes this branch.
 *
 * xPostParts: an X post's display name, @handle and own text. A quoted post's text is used only
 * when the post has none, marked with the quoted author's handle. In X's newer client it is read by
 * [X_NEXT_POST_READER_JS], and then has the post's address and the author's picture too.
 *
 * igAuthor / igCaption: an Instagram post's username and caption, skipping the likes and
 * comment-count lines and the likers and comments links.
 */
internal const val POST_PARTS_JS = """
  var onScreen=function(el){var r=el.getBoundingClientRect();return r.height>=40&&r.bottom>40&&r.top<innerHeight-40};
  var xQuoteOf=function(el,root){for(var up=el.parentElement;up&&up!==root;up=up.parentElement){if(up.getAttribute&&up.getAttribute('role')==='link'&&up.querySelector('[data-testid="User-Name"]'))return up}return null};
  var uPermalinkRx=/\/status\/\d+(?:[\/?#]|$)|^\/(?:[A-Za-z0-9._]+\/)?(?:p|reels?|tv)\/(?!audio\/)[A-Za-z0-9_-]+\/?$|^\/feed\/update\/urn:li:[A-Za-z_]+:\d+|^\/posts\/[^\/?#]+|\/comments\/[a-z0-9]+|^\/@[A-Za-z0-9_.-]+(?:\/post)?\/[A-Za-z0-9]+\/?$|^\/users\/[^\/]+\/statuses\/\d+|^\/profile\/[^\/]+\/post\/[A-Za-z0-9]+/i;
  var uActionHrefRx=/\/(likes|liked_by|retweets|quotes|reblogs|favourites|analytics)(\/|$|[?#])|\/p\/[^\/]+\/(comments|c)\//i;
  var uReservedSegRx=/^(home|explore|search|notifications|messages|messaging|direct|settings|login|signin|signup|register|logout|i|p|reel|reels|tv|stories|feed|posts|r|u|user|users|company|in|groups|jobs|events|bookmarks|lists|communities|topics|about|privacy|terms|help|intent|share|compose|submit)$/i;
  var uNoiseTokenRx=/^(Promoted|Sponsored|Ad|Paid partnership|Follow|Following|Connect|Pending|Subscribe|Subscribed|Join|Joined|More|Reply|Repost|Retweet|Quote|Share|Send|Like|Liked|Save|Saved|Bookmark|Audio|Original| Original audio|Show more|Show less|See more|See less|Read more|Translate|Translate post|See translation|Edited|Pinned|Pinned post|ALT|GIF|\d{1,2}:\d{2}(:\d{2})?)$/i;
  var uTimeTokenRx=/^(Just now|now|\d+\s*(s|m|h|d|w|mo|yr|y|sec|secs|second|seconds|min|mins|minute|minutes|hr|hrs|hour|hours|day|days|wk|wks|week|weeks|month|months|year|years)(\s+ago)?)$/i;
  var uMetricLineRx=/^(Liked by\b|View all\b|View \d|\d[\d,.]*\s*[KMBkmb]?\s*(likes?|comments?|replies|reposts?|retweets?|quotes?|views?|plays?|bookmarks?|reactions?|upvotes?|votes?|shares?)\b)/i;
  var uSocialLineRx=/\b(likes|liked|loves|celebrates|supports|finds this|is curious about|commented on|reposted|replied to|follows)\b/i;
  var uCleanPath=function(href){
    if(!href)return '';
    return String(href).replace(/^https?:\/\/[^\/]+/i,'').replace(/[?#].*$/,'');
  };
  var uIsPermalinkAnchor=function(a){
    if(!a||!a.getAttribute)return false;
    var h=a.getAttribute('href')||'';
    if(!h||h.charAt(0)==='#')return false;
    var p=uCleanPath(h);
    if(!p||uActionHrefRx.test(p))return false;
    if(a.querySelector&&a.querySelector('time'))return true;
    return uPermalinkRx.test(p);
  };
  var uSubCardOf=function(el,root){
    var xq=xQuoteOf(el,root);
    if(xq)return xq;
    for(var up=el&&el.parentElement;up&&up!==root;up=up.parentElement){
      var tag=up.tagName||'';
      if(tag==='BLOCKQUOTE')return up;
      var role=up.getAttribute&&up.getAttribute('role');
      if((tag==='ARTICLE'||role==='article'||role==='link')&&up.querySelector){
        var innerTime=up.querySelector('time');
        if(innerTime){
          var allTimes=root.querySelectorAll?root.querySelectorAll('time'):[];
          for(var ti=0;ti<allTimes.length;ti++){if(!up.contains||!up.contains(allTimes[ti]))return up;}
        }
      }
    }
    return null;
  };
  var uCountPostAnchors=function(el){
    if(!el||!el.querySelectorAll)return 0;
    var times=el.querySelectorAll('time');
    if(times.length)return times.length;
    var as=el.querySelectorAll('a[href]'),seen={},n=0;
    for(var i=0;i<as.length&&n<4;i++){
      if(!uIsPermalinkAnchor(as[i]))continue;
      var p=uCleanPath(as[i].getAttribute('href'));
      if(p&&!seen[p]){seen[p]=1;n++;}
    }
    return n;
  };
  var uNotChrome=function(el){
    if(!el)return false;
    if(/^(NAV|HEADER|FOOTER|ASIDE|FORM)$/i.test(el.tagName||''))return false;
    var role=el.getAttribute&&el.getAttribute('role');
    if(role==='navigation'||role==='banner'||role==='contentinfo'||role==='search'||role==='tablist')return false;
    if(el.closest&&el.closest('nav,header,footer,form,[role="navigation"],[role="banner"],[role="search"],[role="tablist"]'))return false;
    return true;
  };
  var uHasPostContent=function(el){
    if(!el||!el.querySelector)return false;
    var txt=((el.innerText||el.textContent)||'').replace(/\s+/g,' ').trim();
    if(txt.length>=12)return true;
    return !!el.querySelector('img,video');
  };
  // Rows built alike that each carry their own post: the wrapper is a feed, not one post.
  var uIsFeedList=function(el){
    var kids=(el&&el.children)||[],seen={};
    for(var i=0;i<kids.length;i++){
      var ch=kids[i];
      if(!ch.querySelectorAll||!uCountPostAnchors(ch))continue;
      var key=ch.tagName+' '+((ch.getAttribute&&ch.getAttribute('class'))||'');
      if(seen[key])return true;
      seen[key]=1;
    }
    return false;
  };
  var isUniversalCard=function(el){
    try{
      if(!el||el.nodeType!==1||!uNotChrome(el))return false;
      var r=el.getBoundingClientRect();
      var vw=(typeof window!=='undefined'&&window.innerWidth)||360;
      var vh=(typeof window!=='undefined'&&window.innerHeight)||800;
      var w=r.width!=null?r.width:vw;
      if(r.height<44||r.height>Math.max(1600,vh*2.5)||w<Math.min(180,vw*0.5))return false;
      var anchors=uCountPostAnchors(el);
      if(anchors>2||uIsFeedList(el))return false;
      if(anchors>=1&&uHasPostContent(el))return true;
      var tag=el.tagName||'',role=el.getAttribute&&el.getAttribute('role');
      if((tag==='ARTICLE'||role==='article'||role==='listitem')&&uHasPostContent(el))return true;
      var par=el.parentElement;
      if(par&&par.children&&par.children.length>=2&&uHasPostContent(el)){
        var sibs=0;
        for(var i=0;i<par.children.length&&sibs<2;i++){
          var ch=par.children[i];
          if(ch!==el&&ch.tagName===tag){
            var cr=ch.getBoundingClientRect();
            var cw=cr.width!=null?cr.width:w;
            if(cr.height>=40&&Math.abs(cw-w)<=32)sibs++;
          }
        }
        if(sibs>=1)return true;
      }
      return false;
    }catch(e){return false}
  };
  var uClimbToCard=function(start){
    var pick=null;
    for(var u=start;u&&u.nodeType===1;u=u.parentElement){
      var tag=u.tagName||'';
      if(tag==='MAIN'||tag==='BODY'||tag==='HTML')break;
      var role=u.getAttribute&&u.getAttribute('role');
      if(role==='main'||role==='feed')break;
      if(uCountPostAnchors(u)>2||uIsFeedList(u))break;
      if(isUniversalCard(u))pick=u;
    }
    return pick;
  };
  var discoverUniversalPosts=function(){
    var out=[],seen=typeof Set!=='undefined'?new Set():null;
    var add=function(el){
      if(!el)return;
      if(seen){if(seen.has(el))return;seen.add(el);}
      else{for(var k=0;k<out.length;k++){if(out[k]===el)return;}}
      out.push(el);
    };
    try{
      if(typeof document!=='undefined'&&document.elementsFromPoint&&typeof window!=='undefined'){
        var vw=window.innerWidth||360,vh=window.innerHeight||800;
        var ys=[0.18,0.34,0.5,0.66,0.82];
        for(var y=0;y<ys.length;y++){
          var hits=document.elementsFromPoint(vw*0.5,vh*ys[y])||[];
          for(var h=0;h<hits.length&&h<6;h++){
            var card=uClimbToCard(hits[h]);
            if(card){add(card);break;}
          }
        }
      }
      if(!out.length&&typeof document!=='undefined'&&document.querySelectorAll){
        var roots=document.querySelectorAll('main,[role="main"],[role="feed"]');
        var scopeList=roots.length?roots:[document.body];
        for(var r=0;r<scopeList.length;r++){
          var sc=scopeList[r];
          if(!sc||!sc.querySelectorAll)continue;
          var nodes=sc.querySelectorAll('article,[role="article"],[role="listitem"],time,a[href]');
          for(var n=0;n<nodes.length&&out.length<24;n++){
            var nd=nodes[n];
            if(nd.tagName==='A'&&!uIsPermalinkAnchor(nd))continue;
            var c2=uClimbToCard(nd);
            if(c2)add(c2);
          }
        }
      }
    }catch(e){}
    return out;
  };
  var focalPost=function(list){
    try{
      var fh=(location.hostname||'').toLowerCase();
      var onHost=function(d){return fh===d||fh.slice(-(d.length+1))==='.'+d};
      var path=location.pathname||'';
      try{path=decodeURIComponent(path)}catch(e){}
      var xm=(onHost('x.com')||onHost('twitter.com'))?path.match(/\/status\/(\d+)/):null;
      var im=onHost('instagram.com')?path.match(/^\/(?:[A-Za-z0-9._]+\/)?(?:p|reels?|tv)\/([A-Za-z0-9_-]+)/):null;
      var lm=onHost('linkedin.com')?(path.match(/^\/feed\/update\/(urn:li:[A-Za-z_]+:\d+)/)||path.match(/^\/posts\/([^\/?#]+)/)):null;
      var mm=(!onHost('reddit.com')&&!xm&&!im&&!lm)?(path.match(/^\/@[A-Za-z0-9_.-]+\/(\d+)(?:\/|$)/)||path.match(/^\/users\/[^\/]+\/statuses\/(\d+)(?:\/|$)/)):null;
      if(!xm&&!im&&!lm&&!mm)return null;
      var owns=function(el){
        if(xm){
          var own=new RegExp('/status/'+xm[1]+'(?:[/?#]|$)');
          var as=el.querySelectorAll('a[href*="/status/'+xm[1]+'"]');
          for(var i=0;i<as.length;i++){if(own.test(as[i].getAttribute('href')||'')&&as[i].querySelector('time')&&!xQuoteOf(as[i],el)&&!uSubCardOf(as[i],el))return true}
          return false;
        }
        if(im){
          var ownIg=new RegExp('^(?:/[A-Za-z0-9._]+)?/(?:p|reels?|tv)/'+im[1]+'/?$');
          var ias=el.querySelectorAll('a[href*="/'+im[1]+'"]');
          for(var a=0;a<ias.length;a++){
            var h=(ias[a].getAttribute('href')||'').replace(/^https?:\/\/[^\/]+/i,'').replace(/[?#].*$/,'');
            if(ownIg.test(h))return true;
          }
          return false;
        }
        if(mm){
          var mas=el.querySelectorAll('a[href*="/'+mm[1]+'"]');
          for(var mi=0;mi<mas.length;mi++){
            var mp=uCleanPath(mas[mi].getAttribute('href'));
            if(mp.slice(-('/'+mm[1]).length)==='/'+mm[1]||mp.indexOf('/'+mm[1]+'/')!==-1)return true;
          }
          return false;
        }
        var u=el.getAttribute('data-urn')||el.getAttribute('data-id')||'';
        if(u===lm[1])return true;
        return !!el.querySelector('[data-urn="'+lm[1]+'"],a[href*="/feed/update/'+lm[1]+'"],a[href*="/feed/update/'+encodeURIComponent(lm[1])+'"],a[href*="/posts/'+lm[1]+'"]');
      };
      var first=null,ownedItem=null;
      for(var j=0;j<list.length;j++){
        var el=list[j];
        if(!onScreen(el))continue;
        if(owns(el)){
          if(!im||el.tagName==='ARTICLE')return el;
          if(!ownedItem)ownedItem=el;
        }
        if(!first)first=el;
      }
      if(ownedItem)return ownedItem;
      if(xm){
        for(var k=0;k<list.length;k++){if(list[k].getAttribute('tabindex')==='-1'&&onScreen(list[k]))return list[k]}
        return null;
      }
      return first;
    }catch(e){return null}
  };
$X_NEXT_POST_READER_JS
  var xHandleOf=function(un){var ps=((un&&un.innerText)||'').split('\n');for(var i=0;i<ps.length;i++){var t=ps[i].trim();if(t.charAt(0)==='@'&&t.length>1&&t.indexOf(' ')===-1)return t}return ''};
  var xPostParts=function(root){
    var next=xNextParts(root);
    if(next)return next;
    var names=root.querySelectorAll('[data-testid="User-Name"]');
    var un=null;
    for(var i=0;i<names.length&&!un;i++){if(!xQuoteOf(names[i],root))un=names[i]}
    if(!un&&names.length)un=names[0];
    var lines=((un&&un.innerText)||'').split('\n');
    var name='';
    for(var n=0;n<lines.length&&!name;n++)name=lines[n].trim();
    var texts=root.querySelectorAll('[data-testid="tweetText"]');
    var own='',quoted='',quotedBy='';
    for(var t=0;t<texts.length;t++){
      var q=xQuoteOf(texts[t],root);
      var tx=(texts[t].innerText||'').trim();
      if(!q){if(!own)own=tx}
      else if(!quoted){quoted=tx;quotedBy=xHandleOf(q.querySelector('[data-testid="User-Name"]'))}
    }
    var text=own||(quoted?('↪ '+(quotedBy?quotedBy+': ':'')+quoted):'');
    return {name:name,handle:xHandleOf(un),text:text};
  };
  var igAuthor=function(root){
    var links=root.querySelectorAll('header a, a[role="link"]');
    for(var i=0;i<links.length;i++){
      var t=(links[i].innerText||'').trim();
      if(t&&t.length<40&&t.indexOf(' ')===-1&&!/^(Follow|Following|Audio|Original)$/i.test(t))return t.replace(/^@/,'');
    }
    return '';
  };
  var igCaption=function(root,author){
    var spans=root.querySelectorAll('span[dir="auto"], h1');
    var longest='';
    for(var s=0;s<spans.length;s++){
      var sp=spans[s];
      if(sp.closest&&sp.closest('a[href*="/liked_by/"],a[href*="/comments/"]'))continue;
      var st=(sp.innerText||'').trim();
      if(!st||st===author||/^(Liked by|View all|View \d|\d[\d,.]*\s*[KkMm]?\s*(likes?|comments?|views?|plays?)\b)/i.test(st))continue;
      if(st.length>longest.length)longest=st;
    }
    return longest;
  };
  var uInSocialContext=function(el,txt,root){
    for(var up=el&&el.parentElement,n=0;up&&n<3;up=up.parentElement,n++){
      var ls=((up.innerText||up.textContent)||'').split('\n');
      for(var k=0;k<ls.length;k++){
        var ln=ls[k].replace(/\s+/g,' ').trim();
        if(ln!==txt&&ln.indexOf(txt)!==-1&&uSocialLineRx.test(ln))return true;
      }
      if(up===root)break;
    }
    return false;
  };
  var uHandleFromHref=function(href){
    var p=uCleanPath(href).replace(/^\/+|\/+$/g,'');
    if(!p)return '';
    if(p.charAt(0)==='@'&&p.indexOf('/')===-1&&p.length>1&&p.length<=64)return p;
    var um=p.match(/^(?:u|user)\/([A-Za-z0-9_-]{2,40})$/i);
    if(um)return 'u/'+um[1];
    if(p.indexOf('/')===-1&&/^[A-Za-z0-9._]{2,40}$/.test(p)&&!uReservedSegRx.test(p))return '@'+p;
    return '';
  };
  // A leading line made only of the author's name, handle and connection degree.
  var uIsByline=function(low,name,handle,bare){
    if(low.length>=90||!(name||handle))return false;
    var rest=low.replace(/^feed post\s*/,'');
    [handle,name,bare].forEach(function(t){if(t)rest=rest.split(t).join('')});
    return !rest.replace(/[•·]\s*(1st|2nd|3rd\+?|following|follow)\b/g,'').replace(/[\s•·|,-]/g,'');
  };
  var uCleanCloneText=function(node,authorName,authorHandle){
    if(!node||!node.cloneNode)return '';
    var copy=node.cloneNode(true);
    var drop=copy.querySelectorAll('header,footer,nav,aside,button,[role="button"],[role="group"],[role="toolbar"],[role="menubar"],svg,time,script,style,noscript,form,input,textarea,select,video,audio,blockquote,[role="link"]');
    for(var i=0;i<drop.length;i++){
      var d=drop[i];
      if(d===copy)continue;
      // Only strip role=link sub-cards that hold their own timestamp or heading (quoted posts), not plain inline hashtags/mentions.
      if(d.getAttribute&&d.getAttribute('role')==='link'&&!d.querySelector('time,h1,h2,h3,h4,[role="heading"]'))continue;
      if(d.parentNode)d.parentNode.removeChild(d);
    }
    var links=copy.querySelectorAll('a[href]');
    for(var l=0;l<links.length;l++){
      var lp=uCleanPath(links[l].getAttribute('href'));
      if(uActionHrefRx.test(lp)&&links[l].parentNode)links[l].parentNode.removeChild(links[l]);
    }
    if(typeof document!=='undefined'&&document.createTextNode){
      var brs=copy.querySelectorAll('br');
      for(var b=0;b<brs.length;b++){if(brs[b].parentNode)brs[b].parentNode.replaceChild(document.createTextNode('\n'),brs[b]);}
      var blocks=copy.querySelectorAll('p,div,li,h1,h2,h3,h4,h5,h6');
      for(var q=0;q<blocks.length;q++){blocks[q].appendChild(document.createTextNode('\n'));}
    }
    var raw=((copy.textContent||copy.innerText)||'').replace(/^\s*Feed post\b\s*/i,'');
    var lines=raw.split('\n'),kept=[];
    var normAuthor=(authorName||'').toLowerCase(),normHandle=(authorHandle||'').toLowerCase(),bareHandle=normHandle.replace(/^[@u]\/?|^@/,'');
    for(var li=0;li<lines.length;li++){
      var ln=lines[li].replace(/[ \t\u00a0]+/g,' ').trim();
      if(!ln||ln==='•'||ln==='·'||ln==='…'||ln==='...')continue;
      var low=ln.toLowerCase();
      if(kept.length===0&&uIsByline(low,normAuthor,normHandle,bareHandle))continue;
      if(uNoiseTokenRx.test(ln)||uTimeTokenRx.test(ln)||uMetricLineRx.test(ln))continue;
      if(/^(Promoted|Sponsored)\s+by\b/i.test(ln))continue;
      if(kept.length===0&&uSocialLineRx.test(ln)&&ln.length<90)continue;
      ln=ln.replace(/\s*(?:\.\.\.|…)?\s*(?:show more|see more|more)\s*$/i,'').trim();
      if(ln)kept.push(ln);
    }
    return kept.join('\n').trim();
  };
  var universalPostParts=function(root){
    var res={title:'',name:'',handle:'',avatar:'',text:'',url:''};
    if(!root||!root.querySelectorAll)return res;
    try{
      // 1. Permalink: attribute URN/permalink -> outer <a href> wrapping <time> -> outer <a href> matching post resource paths -> canonical/og:url on detail pages.
      var urn=(root.getAttribute&&(root.getAttribute('permalink')||root.getAttribute('data-permalink')||root.getAttribute('data-urn')||root.getAttribute('data-id')))||'';
      if(urn){
        if(urn.indexOf('urn:li:')===0)res.url='https://www.linkedin.com/feed/update/'+urn+'/';
        else if(urn.charAt(0)==='/'&&typeof location!=='undefined'&&location.origin)res.url=location.origin+urn;
        else if(/^https?:\/\//i.test(urn))res.url=urn;
      }
      var anchors=root.querySelectorAll('a[href]');
      var timeAnchor=null,pathAnchor=null;
      for(var ai=0;ai<anchors.length;ai++){
        var a=anchors[ai];
        if(uSubCardOf(a,root))continue;
        var href=a.getAttribute('href')||'';
        var cp=uCleanPath(href);
        if(!cp||uActionHrefRx.test(cp))continue;
        if(!timeAnchor&&a.querySelector&&a.querySelector('time')&&cp.length>1)timeAnchor=a;
        if(!pathAnchor&&uPermalinkRx.test(cp))pathAnchor=a;
      }
      var pickedAnchor=timeAnchor||pathAnchor;
      if(!res.url&&pickedAnchor){
        var rawHref=pickedAnchor.href||pickedAnchor.getAttribute('href')||'';
        if(rawHref.charAt(0)==='/'&&typeof location!=='undefined'&&location.origin)rawHref=location.origin+rawHref;
        if(/^https?:\/\//i.test(rawHref))res.url=rawHref.split('?')[0];
      }
      if(!res.url&&typeof document!=='undefined'&&typeof location!=='undefined'&&uPermalinkRx.test(location.pathname||'')){
        var ogUrl=document.querySelector('meta[property="og:url"][content],link[rel="canonical"][href]');
        var metaHref=ogUrl?(ogUrl.getAttribute('content')||ogUrl.getAttribute('href')||''):'';
        res.url=(metaHref&&/^https?:\/\//i.test(metaHref))?metaHref.split('?')[0]:location.href.split('?')[0];
      }

      // 2. Author Name, Handle & Avatar from header band (outside quoted sub-cards and body paragraphs).
      var rootRect=root.getBoundingClientRect();
      var headerBandBottom=rootRect.height>120?(rootRect.top+Math.min(180,rootRect.height*0.45)):(rootRect.bottom+10);
      var authorAnchor=null;
      var cands=root.querySelectorAll('header a[href],header h1,header h2,header h3,header h4,header [role="heading"],h1,h2,h3,h4,[role="heading"],a[href]');
      for(var ci=0;ci<cands.length;ci++){
        var c=cands[ci];
        if(uSubCardOf(c,root))continue;
        if(c.closest&&c.closest('p,footer,[role="group"],[role="toolbar"]'))continue;
        var cr=c.getBoundingClientRect();
        if(cr.height>0&&rootRect.height>120&&cr.top>headerBandBottom&&!c.closest('header'))continue;
        var chref=c.getAttribute&&c.getAttribute('href')||'';
        if(chref&&(uIsPermalinkAnchor(c)||uActionHrefRx.test(uCleanPath(chref))))continue;
        var rawTxt=((c.innerText||c.textContent)||'').replace(/^\s*Feed post\b\s*/i,'').trim();
        if(!rawTxt)continue;
        var parts=rawTxt.split('\n');
        for(var pi=0;pi<parts.length;pi++){
          var pt=parts[pi].replace(/\s+/g,' ').trim();
          if(!pt||pt.length>80||uNoiseTokenRx.test(pt)||uTimeTokenRx.test(pt)||uMetricLineRx.test(pt))continue;
          if(uSocialLineRx.test(pt)||uInSocialContext(c,pt,root))continue;
          if((pt.charAt(0)==='@'||/^u\/[A-Za-z0-9_-]+$/i.test(pt))&&pt.indexOf(' ')===-1){
            if(!res.handle)res.handle=pt;
            continue;
          }
          if(!res.name){
            res.name=pt.replace(/\s*[•·]\s*(?:1st|2nd|3rd\+?|Following|Follow).*$/i,'').trim()||pt;
            if(c.tagName==='A')authorAnchor=c;
          }
        }
        if(!res.handle&&chref){
          var derived=uHandleFromHref(chref);
          if(derived)res.handle=derived;
        }
        if(res.name&&res.handle)break;
      }
      if(!res.handle){
        var spans=root.querySelectorAll('header span,span,a[href]');
        for(var si=0;si<spans.length&&!res.handle;si++){
          var sp=spans[si];
          if(uSubCardOf(sp,root)||(sp.children&&sp.children.length>1))continue;
          if(sp.closest&&sp.closest('p,footer,[role="group"]'))continue;
          var st=((sp.innerText||sp.textContent)||'').trim();
          if(/^@[A-Za-z0-9_.-]{1,40}(?:@[A-Za-z0-9.-]+)?$/.test(st))res.handle=st;
        }
      }
      if(!res.name&&res.handle)res.name=res.handle.replace(/^@/,'');

      var avCand=(authorAnchor&&authorAnchor.querySelector&&authorAnchor.querySelector('img[src^="https://"]'))||
        (root.querySelector&&root.querySelector('header img[src^="https://"]'));
      if(!avCand&&root.querySelectorAll){
        var imgs=root.querySelectorAll('img[src^="https://"]');
        for(var imi=0;imi<imgs.length;imi++){
          var img=imgs[imi];
          if(uSubCardOf(img,root))continue;
          var src=img.src||img.getAttribute('src')||'';
          if(src.indexOf('emoji')!==-1)continue;
          var ir=img.getBoundingClientRect();
          var iw=img.naturalWidth||img.width||ir.width||0;
          var ih=img.naturalHeight||img.height||ir.height||0;
          if(iw>=18&&iw<=96&&ih>=18&&ih<=96&&Math.abs(iw-ih)<=20){avCand=img;break;}
        }
      }
      if(avCand)res.avatar=avCand.src||avCand.getAttribute('src')||'';

      // 3. Clean Prose Body: prefer explicit dir=auto / paragraph blocks outside header/footer/subcards, else structural clone-and-prune, plus quote fallback and JSON-LD / OpenGraph fallback on detail pages.
      res.text=uCleanCloneText(root,res.name,res.handle);
      if(!res.text&&root.querySelectorAll){
        var quotes=root.querySelectorAll('blockquote,div[role="link"],article');
        for(var qi=0;qi<quotes.length&&!res.text;qi++){
          var qn=quotes[qi];
          if(qn===root)continue;
          var qt=uCleanCloneText(qn,'','');
          if(qt){
            var qh='';
            var qSpans=qn.querySelectorAll('span,a[href]');
            for(var qsi=0;qsi<qSpans.length&&!qh;qsi++){
              var qst=((qSpans[qsi].innerText||qSpans[qsi].textContent)||'').trim();
              if(/^@[A-Za-z0-9_.-]{1,40}$/.test(qst))qh=qst;
            }
            res.text='↪ '+(qh?qh+': ':'')+qt;
          }
        }
      }
      if(!res.text&&typeof document!=='undefined'&&typeof location!=='undefined'&&uPermalinkRx.test(location.pathname||'')){
        var ld=document.querySelectorAll('script[type="application/ld+json"]');
        for(var ldi=0;ldi<ld.length&&!res.text;ldi++){
          try{
            var data=JSON.parse(ld[ldi].textContent||'');
            var item=Array.isArray(data)?data[0]:data;
            if(item){
              var ldBody=item.articleBody||item.text||item.description||item.headline||'';
              if(typeof ldBody==='string'&&ldBody.trim())res.text=ldBody.trim();
              if(!res.name&&item.author&&typeof item.author.name==='string')res.name=item.author.name.trim();
            }
          }catch(e){}
        }
        if(!res.text){
          var ogDesc=document.querySelector('meta[property="og:description"][content],meta[name="description"][content]');
          if(ogDesc)res.text=(ogDesc.getAttribute('content')||'').trim();
        }
      }
      if(res.text){
        var firstLn=res.text.split('\n')[0].trim();
        res.title=firstLn.length>90?firstLn.slice(0,90)+'…':firstLn;
      }
    }catch(e){}
    return res;
  };
"""

/**
 * Mastodon's post text: only `.status__content__text`, read from a clone with buttons removed (so
 * "Show more" / "Show less" and the like never leak in), with a content warning put first as
 * "Content warning: ...". The warning is read from Mastodon 4.3+'s `.content-warning` or the older
 * spoiler-link paragraph, without its button; with no text element the warning alone is returned
 * ('' when there is neither). Defines mastodonBody(root). The smart reply and bookmark scripts embed
 * this exact snippet.
 */
internal const val MASTODON_BODY_JS = """
  var mastodonBody=function(root){
    var textOf=function(el){
      var copy=el.cloneNode(true);
      var btns=copy.querySelectorAll('button,[role=button]');
      for(var b=0;b<btns.length;b++){if(btns[b].parentNode)btns[b].parentNode.removeChild(btns[b])}
      var brs=copy.querySelectorAll('br');
      for(var r=0;r<brs.length;r++){brs[r].parentNode.replaceChild(document.createTextNode('\n'),brs[r])}
      var ps=copy.querySelectorAll('p');
      for(var q=0;q<ps.length;q++){ps[q].appendChild(document.createTextNode('\n'))}
      return (copy.textContent||'').replace(/[ \t\u00a0]+/g,' ').replace(/ ?\n ?/g,'\n').replace(/\n{2,}/g,'\n').trim();
    };
    var el=root.querySelector('.status__content__text');
    var cw='';
    // Mastodon 4.3+ puts the warning in .content-warning (text plus its Show more button); before
    // that it was the paragraph holding .status__content__spoiler-link.
    var cwBox=root.querySelector('.content-warning');
    if(!cwBox){
      var toggle=root.querySelector('.status__content__spoiler-link');
      cwBox=toggle&&toggle.closest?toggle.closest('p'):null;
    }
    if(cwBox&&!(el&&el.contains(cwBox)))cw=textOf(cwBox);
    var body=el?textOf(el):'';
    return (cw?'Content warning: '+cw+(body?'\n':''):'')+body;
  };
"""

/**
 * Runs once per tap and only reads: the selected text if there is any, otherwise the post tapped
 * in the last few seconds, the opened post on a post's own page, or the post nearest the middle
 * of the screen. It never types into the page or presses anything.
 */
internal val READ_POST_SCRIPT: String = """
(function(){
  var clean=function(t){return (t||'').replace(/[ \t]+/g,' ').replace(/\n{2,}/g,'\n').trim().slice(0,1500)};
  var sel=clean(String(window.getSelection()));
  if(sel.length>3)return JSON.stringify({text:sel,author:'',handle:''});
$POST_PARTS_JS
$MASTODON_BODY_JS
  var host=(location.hostname||'').toLowerCase();
  var liCard='div[role=listitem][componentkey^="update-card"]';
  var postSel='article[data-testid=tweet],shreddit-post,'+liCard+',div.feed-shared-update-v2,div[data-id*="activity"],div[data-urn*="activity"],article,[role=listitem]';
  var posts=[].slice.call(document.querySelectorAll(postSel));
  if(!posts.length||!posts.some(onScreen)){
    var uPosts=discoverUniversalPosts();
    for(var ui=0;ui<uPosts.length;ui++){if(posts.indexOf(uPosts[ui])===-1)posts.push(uPosts[ui]);}
  }
  var viewed=xNextViewed(posts);
  posts=xNextPosts(posts);
  var best=null;
  var tapAsk={};
  try{document.dispatchEvent(new CustomEvent('${EngineMarks.tapEvent}',{detail:tapAsk}));}catch(e){}
  var tapped=tapAsk.el;
  try{if(tapped&&tapped.nodeType===1&&tapped.isConnected&&tapped.matches&&tapped.matches(postSel+',[role=article]'))best=tapped}catch(e){}
  best=viewed||xNextPost(best||tapped)||best;
  if(!best&&tapped&&tapped.nodeType===1&&tapped.isConnected)best=uClimbToCard(tapped)||(isUniversalCard(tapped)?tapped:null);
  if(!best)best=focalPost(posts);
  var mid=innerHeight/2,gap=1e9;
  if(!best)posts.forEach(function(p){
    var r=p.getBoundingClientRect();
    if(r.height<40||r.width<100||r.bottom<0||r.top>innerHeight)return;
    var d=(r.top<=mid&&r.bottom>=mid)?0:Math.min(Math.abs(r.top-mid),Math.abs(r.bottom-mid));
    if(d<gap){gap=d;best=p}
  });
  if(!best){
    var uFallbackRoot=document.querySelector('main,[role="main"]')||document.body;
    var uPage=uFallbackRoot&&uPermalinkRx.test(location.pathname||'')?universalPostParts(uFallbackRoot):null;
    if(uPage&&uPage.text)return JSON.stringify({text:clean(uPage.text),author:clean(uPage.name),handle:uPage.handle||''});
    return '';
  }
  // LinkedIn's signed-in mobile feed: hashed class names, so read its stable test ids first, then universal structural extraction.
  var card=(best.closest&&best.closest(liCard))||(best.querySelectorAll(liCard).length===1?best.querySelector(liCard):null);
  if(card){
    var strip=function(t){return clean(t).replace(/^Feed post\b\s*/i,'').split('\n')[0].trim()};
    var box=card.querySelector('[data-testid="expandable-text-box"]');
    var liText='';
    if(box){
      liText=clean(box.innerText);
      var more=box.querySelector('[data-testid="expandable-text-button"]');
      var moreText=more?clean(more.innerText):'';
      if(moreText&&liText.slice(-moreText.length)===moreText)liText=liText.slice(0,-moreText.length).trim();
    }
    var liAuthor='';
    // Skip social-context headers ("Jane Doe likes this", "X reposted this"): that link is not the author.
    var social=/\b(likes|liked|loves|celebrates|supports|finds this|is curious about|commented on|reposted|replied to|follows)\b/i;
    var inSocialLine=function(el,t){
      for(var up=el.parentElement,n=0;up&&n<3;up=up.parentElement,n++){
        var ls=(up.innerText||up.textContent||'').split('\n');
        for(var k=0;k<ls.length;k++){var ln=ls[k].replace(/\s+/g,' ').trim();if(ln!==t&&ln.indexOf(t)!==-1&&social.test(ln))return true}
        if(up===card)break;
      }
      return false;
    };
    var heads=card.querySelectorAll('h1,h2,h3,h4,h5,h6,[role=heading],a[href*="/in/"],a[href*="/company/"]');
    for(var i=0;i<heads.length&&!liAuthor;i++){
      var t=strip(heads[i].innerText||heads[i].textContent);
      if(t&&t.length<=80&&!/^(Promoted|Follow|Following)$/i.test(t)&&!social.test(t)&&!inSocialLine(heads[i],t))liAuthor=t;
    }
    if(!liAuthor||!liText){
      var liUni=universalPostParts(card);
      if(!liAuthor&&liUni.name)liAuthor=strip(liUni.name);
      if(!liText&&liUni.text)liText=clean(liUni.text);
    }
    if(!liAuthor)liAuthor=strip(card.innerText);
    if(!liText)liText=clean(card.innerText).replace(/^Feed post\b\s*/i,'');
    return JSON.stringify({text:liText,author:liAuthor,handle:''});
  }
  // X: the post's own author, @handle and text, not a quoted post's, with universal structural fallback if testids change.
  var tweet=(best.matches&&best.matches('article[data-testid=tweet]'))?best:best.querySelector('article[data-testid=tweet]');
  if(tweet||(host.indexOf('x.com')!==-1||host.indexOf('twitter.com')!==-1)){
    var xRoot=tweet||best;
    var xp=xPostParts(xRoot);
    // A post of the newer client is read in full or not at all, so one that is only a picture quotes nothing.
    if(!xp.url&&(!xp.text||!xp.name||!xp.handle)){
      var xUni=universalPostParts(xRoot);
      xp={name:xp.name||xUni.name,handle:xp.handle||xUni.handle,text:xp.text||xUni.text};
    }
    return JSON.stringify({text:clean(xp.url?xp.text:xp.text||xRoot.innerText),author:clean(xp.name),handle:xp.handle});
  }
  if(host.indexOf('instagram.com')!==-1){
    var igName=igAuthor(best);
    var igText=igCaption(best,igName);
    if(!igName||!igText){
      var igUni=universalPostParts(best);
      if(!igName&&igUni.name)igName=igUni.name.replace(/^@/,'');
      if(!igText&&igUni.text)igText=igUni.text;
    }
    return JSON.stringify({text:clean(igText||best.innerText),author:igName,handle:igName?'@'+igName:''});
  }
  // Reddit wraps each shreddit-post in an article; universalPostParts covers any site or redesigned markup cleanly before raw innerText.
  var post=best.querySelector('shreddit-post')||best;
  var body=post.querySelector('[slot="text-body"],shreddit-post-text-body,[data-testid=tweetText],[data-testid="expandable-text-box"],.update-components-text,.feed-shared-update-v2__description,.attributed-text-segment-list__content');
  var name=post.querySelector('[data-testid=User-Name],.update-components-actor__title span[aria-hidden="true"],.update-components-actor__name,.feed-shared-actor__name,.display-name__html');
  var title=post.getAttribute('post-title');
  var bodyText=body?clean(body.innerText):'';
  if(host.indexOf('mastodon')!==-1)bodyText=clean(mastodonBody(post));
  var headline=title?clean(title):'';
  var author=post.getAttribute('author')||(name?name.innerText:'');
  var acct=post.querySelector('.display-name__account');
  var handle=acct?clean(acct.innerText):'';
  var hasMastoChrome=host.indexOf('mastodon')!==-1&&!!post.querySelector('.display-name,.status__info,.status__action-bar');
  var uni=((!bodyText&&!headline&&!hasMastoChrome)||!author||!handle)?universalPostParts(post):null;
  if(!bodyText&&!headline&&!hasMastoChrome&&uni&&uni.text)bodyText=clean(uni.text);
  if(!author&&uni&&uni.name)author=uni.name;
  if(!handle&&uni&&uni.handle)handle=uni.handle;
  // Mastodon never falls back to the whole post's text: that is names, times and button labels.
  var combined=headline?(bodyText&&bodyText!==headline?headline+'\n'+bodyText:headline):(bodyText||(host.indexOf('mastodon')!==-1?'':clean(post.innerText)));
  return JSON.stringify({text:combined,author:clean(author).split('\n')[0],handle:handle});
})()
"""

/**
 * The @handle to address in a reply (X, Instagram, Mastodon's @user@server): trimmed, one word,
 * at most 64 characters. Results without a handle fall back to an author that already is one.
 */
internal fun smartReplyHandle(post: LiveWebPost): String {
    val candidate = post.handle.trim().ifEmpty { post.author.trim() }
    return candidate.takeIf { it.length in 2..64 && it.startsWith("@") && it.none(Char::isWhitespace) }.orEmpty()
}

/**
 * LinkedIn social-context headers name someone who reacted, commented or reposted, not the author.
 * Both page scripts (smart reply and bookmark) embed this exact pattern as a JS regex literal.
 */
internal const val LINKEDIN_SOCIAL_CONTEXT_PATTERN =
    """\b(likes|liked|loves|celebrates|supports|finds this|is curious about|commented on|reposted|replied to|follows)\b"""

/** LinkedIn's mobile feed labels each post "Feed post <Author>" for screen readers. */
private val LINKEDIN_FEED_POST_PREFIX = Regex("^\\s*Feed post\\b\\s*", RegexOption.IGNORE_CASE)

/** Drops LinkedIn's "Feed post " screen-reader label from the start of an author or post text. */
internal fun stripLinkedInFeedPostPrefix(text: String): String = text.replace(LINKEDIN_FEED_POST_PREFIX, "").trim()

/**
 * evaluateJavascript hands back the script's string as a JSON string literal. On LinkedIn the
 * "Feed post " label is dropped from the author too, in case the page script missed it.
 */
internal fun parseLiveWebPost(
    result: String?,
    site: LiveWebSite? = null,
): LiveWebPost? =
    runCatching {
        val inner = Json.parseToJsonElement(result.orEmpty()).jsonPrimitive.content
        val post = Json.parseToJsonElement(inner).jsonObject
        val author = post["author"]?.jsonPrimitive?.content.orEmpty()
        LiveWebPost(
            text = post.getValue("text").jsonPrimitive.content,
            author = if (site == LiveWebSite.LinkedIn) stripLinkedInFeedPostPrefix(author) else author,
            handle = post["handle"]?.jsonPrimitive?.content.orEmpty(),
        )
    }.getOrNull()?.takeIf { it.text.isNotBlank() }

/** Reads the post in view of a site's WebView; null when the page is not on the site's own hosts. */
internal fun readPostFromWebView(
    site: LiveWebSite,
    webView: WebView,
    onResult: (LiveWebPost?) -> Unit,
) {
    // Only read posts from the site itself, never from a page it navigated to.
    val host = webView.url?.let { runCatching { java.net.URI(it).host }.getOrNull() }
    if (!site.allows(host)) {
        onResult(null)
        return
    }
    webView.evaluateJavascript(READ_POST_SCRIPT) { result -> onResult(parseLiveWebPost(result, site)) }
}

/** Reads the post in view and opens the smart reply sheet for it. */
@Composable
internal fun rememberSmartReplyAction(
    site: LiveWebSite,
    page: LiveWebPage,
): () -> Unit = rememberSmartReplyAction(site, page::readPostInView)

/**
 * The same action for any screen that can read a post: [readPost] hands the post (or null) to its
 * callback. The sheet only drafts; the person copies the draft and sends it themselves.
 */
@Composable
internal fun rememberSmartReplyAction(
    site: LiveWebSite,
    readPost: ((LiveWebPost?) -> Unit) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val noPost = stringResource(R.string.live_web_no_post)
    val currentReadPost by rememberUpdatedState(readPost)
    return remember(site, uriHandler, noPost) {
        {
            currentReadPost { post ->
                if (!AppLock.isUnlocked) return@currentReadPost
                if (post == null) {
                    Toast.makeText(context, noPost, Toast.LENGTH_SHORT).show()
                } else {
                    uriHandler.openUri(
                        DeeplinkRoute.Status
                            .SmartReply(
                                statusKey = MicroBlogKey(post.text.hashCode().toString(), site.name.lowercase()),
                                accountType = AccountType.Guest,
                                initialText = post.text,
                                authorName = post.author,
                                authorHandle = smartReplyHandle(post),
                            ).toUri(),
                    )
                }
            }
        }
    }
}
