package org.crux.ui.screen.home

/**
 * Reading one post in X's newer web client, for Save post and Smart Reply: a part of [POST_PARTS_JS],
 * so plain ES5 without `:has()`, and it only reads.
 *
 * A post there is a box that keeps its own address, with one `article` in it; a quoted post is such a
 * box again, inside the first. X draws no `time` element, and a post's status links may lead to its
 * views or quotes, so the address is taken from the box. The post opened on its page has none: its
 * number is in its reply link or the page's address, its author in the picture's description.
 *
 * xNextAddress: whose post an address is and its number, and whether X shows that post's video or
 * photo over the page the person came from.
 *
 * xNextPost: the whole post around an element, never only the one it quotes. Null in the older client
 * and on every other site, where all of this changes nothing.
 *
 * xNextPosts: a list of elements as whole posts, each once, without those that are out of sight (an
 * advert that was blanked keeps its place).
 *
 * xNextViewed: while a video or photo is open, the post it belongs to. The page is still there behind
 * it, so what stands in the middle of the screen would be somebody else's post. X hides that page, and
 * hidden text has no innerText: that is why xNextSay asks for textContent too.
 *
 * xNextParts: display name, @handle, picture, text and address. A quoted post's text is used only when
 * the post has none, marked with the quoted author's handle; a quote without an address is X saying that
 * the post is gone, which nobody wrote. A post without words has an empty text.
 */
internal const val X_NEXT_POST_READER_JS: String = """
  var xNextQuote='[data-slot="embedded-tweet-frame"],.embedded-tweet';
  var xNextAddress=function(href){
    var p=uCleanPath(href),m=/^\/i\/mediaviewer\/([A-Za-z0-9_]{1,15})\/(\d+)/.exec(p);
    if(m)return {by:m[1],id:m[2],viewer:true};
    m=/^\/([A-Za-z0-9_]{1,15})\/(?:web\/)?status\/(\d+)(\/(?:mediaviewer|photo|video)(?:\/|$))?/.exec(p);
    return m?{by:m[1]==='i'?'':m[1],id:m[2],viewer:!!m[3]}:{by:'',id:'',viewer:false};
  };
  var xNextPost=function(el){
    var box=null;
    for(var u=el;u&&u.nodeType===1;u=u.parentElement){
      if(u.getAttribute('data-navigation-stop')===null)continue;
      for(var c=u.firstElementChild;c;c=c.nextElementSibling)if(c.tagName==='ARTICLE'){box=u;break;}
    }
    return box;
  };
  var xNextPosts=function(list){
    var out=[];
    list.forEach(function(el){
      var p=xNextPost(el);
      if(p&&getComputedStyle(p).visibility==='hidden')return;
      if(out.indexOf(p||el)<0)out.push(p||el);
    });
    return out;
  };
  // What is the post's own: not a quoted post's, and not on a page of the viewer that is not shown.
  var xNextOwn=function(area,sel){
    return [].slice.call(area.querySelectorAll(sel)).filter(function(e){
      var a=e.closest('article'),around=[e.closest(xNextQuote),e.closest('[inert]'),a&&a.parentElement&&a.parentElement.closest('article')];
      return !around.some(function(x){return x&&x!==area&&area.contains(x)});
    });
  };
  var xNextSay=function(el){return ((el&&(el.innerText||el.textContent))||'').trim()};
  var xNextFace=function(area){
    var img=xNextOwn(area,'[data-post-avatar] img,.x-avatar img')[0],m=/^@([A-Za-z0-9_]{1,15})$/.exec(((img&&img.getAttribute('alt'))||'').trim());
    return {by:m?m[1]:'',src:(img&&/^https:/.test(img.src||'')&&img.src)||''};
  };
  var xNextLink=function(box){
    var at=xNextAddress(box.getAttribute('data-href'));
    if(at.id)return at;
    var reply=box.querySelector('[data-engagement-action="reply"] a[href]'),m=/[?&]in_reply_to=(\d+)/.exec((reply&&reply.getAttribute('href'))||'');
    return {by:xNextFace(box).by,id:m?m[1]:'',viewer:false};
  };
  var xNextViewed=function(list){
    var at=xNextAddress(location.pathname),opened=null;
    if(!at.viewer)return null;
    for(var i=0;i<list.length;i++){
      var p=xNextPost(list[i]),link=p&&xNextLink(p);
      if(link&&link.id===at.id)return p;
      if(link&&!link.id&&link.by.toLowerCase()===at.by.toLowerCase())opened=p;
    }
    return document.querySelector('[data-immersive-viewer]')||opened;
  };
  // A long post ends in the words of its button.
  var xNextWords=function(el){
    var t=xNextSay(el),bs=el?el.querySelectorAll('button'):[],more=bs.length?xNextSay(bs[bs.length-1]):'';
    return more&&t.slice(-more.length)===more?t.slice(0,-more.length).trim():t;
  };
  var xNextNames=function(area,by){
    var res={name:'',handle:''},home='/'+by.toLowerCase(),line=xNextOwn(area,'[id$="-author"] a[href],.x-middot-group a[href]');
    (line.length?line:xNextOwn(area,'a[href]')).forEach(function(l){
      var t=xNextSay(l).split('\n')[0].trim();
      if(!t||l.closest('[id$="-social"]')||uCleanPath(l.getAttribute('href')).replace(/\/$/,'').toLowerCase()!==home)return;
      if(t.toLowerCase()==='@'+by.toLowerCase())res.handle=res.handle||t;
      else res.name=res.name||t;
    });
    return res;
  };
  var xNextText=function(area){
    var words=xNextOwn(area,'[id$="-text"]');
    if(!words.length)words=xNextOwn(area,'[dir="auto"]').filter(function(e){
      return !e.closest('a,.x-middot-group,[data-post-avatar],[id$="-author"],[id$="-social"],[id$="-reply"],[id$="-attachments"]');
    });
    var text=xNextWords(words[0]),quote=text?null:area.querySelector(xNextQuote),whose=quote?xNextAddress(quote.getAttribute('data-href')).by:'';
    if(!whose)return text;
    var said=xNextWords(quote.querySelector('[id$="-text"],[dir="auto"]'));
    return said?'↪ @'+whose+': '+said:'';
  };
  var xNextParts=function(el){
    var box=xNextPost(el),area=box||(el&&el.closest&&el.closest('[data-immersive-viewer]'));
    if(!area)return null;
    var link=box?xNextLink(box):{by:'',id:''},at=xNextAddress(location.pathname),face=xNextFace(area);
    // In the viewer the only picture may be the person's own, beside the reply field.
    var by=link.by||(box?'':at.by)||face.by||at.by,id=link.id||at.id,names=xNextNames(area,by);
    return {
      name:names.name||by,handle:names.handle||(by?'@'+by:''),text:xNextText(area),
      avatar:face.by.toLowerCase()===by.toLowerCase()?face.src:'',
      url:id?location.origin+'/'+(by||'i')+'/status/'+id:location.href.split('?')[0]
    };
  };
"""
