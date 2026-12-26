package org.crux.ui.screen.home

/** How many different rows of one page the over-match check looks back on. */
internal const val ROW_TALLY_MAX: Int = 30

/** What a [TweakRule.rowTest] answers when the whole row goes but keeps its height. */
internal const val ROW_BLANK: Int = 2

private const val GONE = "visibility:hidden!important;pointer-events:none!important"

private const val ONE_PIXEL_ROW =
    "height:1px!important;min-height:1px!important;max-height:1px!important;padding:0!important;" +
        "margin:0!important;border:0!important;overflow:hidden!important"

/**
 * The marks on a row that is re-used, or on something inside it, while a switch hides it (see
 * [SiteScriptProfile.rowSelector]). "1" folds it away; "2" only blanks it, for something that was on
 * the screen already: its height stays, so nothing under the finger moves. A row always keeps one
 * pixel, because X's list skips a row without any height when it measures and leaves its gap open.
 */
internal fun rowMarkCss(rowSelector: String): List<String> {
    val mark = EngineMarks.row
    return listOf(
        "$rowSelector{min-height:1px}",
        "$rowSelector[$mark]{$GONE}",
        "$rowSelector[$mark] *{$GONE}",
        "$rowSelector [$mark]{$GONE}",
        "$rowSelector [$mark] *{$GONE}",
        "$rowSelector[$mark=\"1\"]{$ONE_PIXEL_ROW}",
        "$rowSelector[$mark=\"1\"] > *{display:none!important}",
        "$rowSelector [$mark=\"1\"]{display:none!important}",
    )
}

/** Folds the rows [selector] itself finds from the first paint, the way a mark of "1" does. */
internal fun foldedRowCss(selector: String): List<String> =
    listOf("$selector{$ONE_PIXEL_ROW;$GONE}", "$selector > *{display:none!important}")

/** The engine on a site without a list that re-uses its rows: the same names, doing nothing. */
internal const val NO_ROW_MARKS_JS: String =
    "var rowMark='',markRows=function(){},markChanged=function(){},hideInRow=function(){return false};"

/**
 * The engine's part for a list that puts another post into the same element as the person scrolls.
 *
 * A switch's test sees one row and answers: nothing, true (the whole row goes), [ROW_BLANK] (it goes
 * but keeps its height), or a list of elements in it (only those go, such as one advert in a thread).
 * Every answer of a batch is read first; then the over-match check looks at them, and only then is
 * anything marked or counted, so a switch that no longer understands the site costs no picture and no
 * number. The marks are attributes, not styles, and come off as soon as the answer changes.
 *
 * Rows are looked at whenever they change, in the observer's callback, which runs before the change
 * is drawn. Content that is new folds away at once: it was never on the screen, so nothing moves.
 * Content that was there before folds only while the person has not touched the page or it is below
 * the screen, else it is blanked. An advert that was drawn keeps its height for good: a height that
 * drops from under it is the one thing X's code notices about an advert that went away. A site that
 * does not look at this says so in rowFolds, and then adverts and what a list hides fold like the rest.
 *
 * Runs inside the engine's closure and uses its state (paused, note, touchedPath and so on).
 */
internal val ROW_MARKS_JS: String =
    """
    var rowMark='${EngineMarks.row}';
    // What each row, and each post in it, held when it was last looked at.
    var rowHeld=new WeakMap();
    // The last rows of this page and the switch that took each one whole, for the over-match check.
    var rowTally={path:null,rows:new Map()};
    // What each switch added to the counts here, taken back when the switch turns out to be wrong.
    var rowCounted={};
    // What a scan or a public list hid in a row, and what the row held then.
    var rowOther=new WeakMap(),rowOthers=false;
    var rowKeyOf=function(e){
      var own=e.getAttribute('data-key')||'',first=e.getAttribute('data-href')||'';
      if(!first){
        var a=e.querySelector('[data-href],a[href]');
        if(a)first=a.getAttribute('data-href')||a.getAttribute('href')||'';
      }
      if(own||first)return own+'|'+first;
      var t=(e.textContent||'').replace(/\s+/g,' ').trim();
      return t?'t:'+t.slice(0,80):'';
    };
    // The post an element in a row belongs to, else the row.
    var rowUnitOf=function(e){return (rowUnitSel&&e.closest(rowUnitSel))||e.closest(rowSel);};
    // The row and the posts in it that hold something they did not hold at the last look.
    var rowNews=function(r){
      var out=new Set(),all=[r];
      if(rowUnitSel)[].push.apply(all,r.querySelectorAll(rowUnitSel));
      all.forEach(function(e){
        var k=rowKeyOf(e);
        if(rowHeld.get(e)===k)return;
        rowHeld.set(e,k);
        out.add(e);
      });
      return out;
    };
    var judgeRow=function(r,news){
      var j={row:r,news:news,by:-1,blank:false,parts:new Map()};
      for(var t=0;t<rowTests.length;t++){
        var ri=rowTests[t][0],v=null;
        if(paused[ri])continue;
        try{v=rowTests[t][1](r);}catch(e){ruleFail(ri);}
        if(!v)continue;
        if(!Array.isArray(v)){j.by=ri;j.blank=v===$ROW_BLANK;break;}
        for(var p=0;p<v.length;p++)if(!j.parts.has(v[p]))j.parts.set(v[p],ri);
      }
      return j;
    };
    var tallyRow=function(j){
      var path=location.pathname||'';
      if(rowTally.path!==path)rowTally={path:path,rows:new Map()};
      var k=rowKeyOf(j.row),rows=rowTally.rows;
      if(!k)return;
      if(!rows.has(k)&&rows.size>=$ROW_TALLY_MAX)rows.delete(rows.keys().next().value);
      rows.set(k,j.by);
    };
    // The switch that takes nearly every row, so no longer understands the site; -1 for none.
    var overTaken=function(){
      var n=rowTally.rows.size,taken={};
      if(n<$RULE_GUARD_MIN_POSTS)return -1;
      rowTally.rows.forEach(function(by){if(by>=0)taken[by]=(taken[by]||0)+1;});
      for(var i in taken)if(!paused[i]&&!ruleLenient[i]&&taken[i]*5>=n*4)return +i;
      return -1;
    };
    // Which kinds may fold when they were there before, and how much of the bottom of the screen counts
    // as below it. A site's own script (rowJs) may say otherwise.
    var rowFolds=function(kind){return kind==='x'},rowEdge=0;
    // Fold or blank: see the text above ROW_MARKS_JS.
    var markFor=function(e,now,news,kind){
      if(now==='1'||(news&&news.has(rowUnitOf(e))))return '1';
      if(!rowFolds(kind))return '2';
      if(touchedPath!==(location.pathname||''))return '1';
      var b=e.getBoundingClientRect(),vh=window.innerHeight||document.documentElement.clientHeight||0;
      return b.height>4&&b.top<vh-rowEdge?'2':'1';
    };
    var setMark=function(e,now,want){
      if(now===want)return;
      if(want!==null){e.setAttribute(rowMark,want);return;}
      e.removeAttribute(rowMark);
      // A scan skips what it hid before; here the same box may hold the next thing to hide.
      hiddenEls.delete(e);
    };
    var countHit=function(by,e){if(note(ruleKinds[by],e))rowCounted[by]=(rowCounted[by]||0)+1;};
    // Hides something in a row for a scan or a public list, for as long as the row holds the same.
    var hideInRow=function(e,allowPost){
      if(!canHide(e,allowPost))return false;
      if(e.closest('['+rowMark+']'))return true;
      rowOther.set(e,rowKeyOf(rowUnitOf(e)));
      rowOthers=true;
      setMark(e,null,markFor(e,null,null,curKind));
      return true;
    };
    var stillOther=function(e){return rowOther.has(e)&&rowOther.get(e)===rowKeyOf(rowUnitOf(e));};
    var placeWhole=function(j,now){
      setMark(j.row,now,j.blank?'2':markFor(j.row,now,j.news,ruleKinds[j.by]));
      var posts=postSel?j.row.querySelectorAll(postSel):[];
      if(posts.length>1)[].forEach.call(posts,function(p){countHit(j.by,p);});
      else countHit(j.by,j.row);
    };
    var placeRow=function(j){
      var r=j.row,now=r.getAttribute(rowMark),whole=j.by>=0||(now!==null&&stillOther(r));
      [].forEach.call(r.querySelectorAll('['+rowMark+']'),function(e){
        if(whole||!(j.parts.has(e)||stillOther(e)))setMark(e,'',null);
      });
      if(j.by>=0){placeWhole(j,now);return;}
      if(whole)return;
      setMark(r,now,null);
      j.parts.forEach(function(by,p){
        var was=p.getAttribute(rowMark);
        setMark(p,was,markFor(p,was||now,j.news,ruleKinds[by]));
        countHit(by,p);
      });
    };
    var allRows=function(){return [].slice.call(document.querySelectorAll(rowSel));};
    // news: for each row that just changed, what in it is new. Without it the rows were drawn before.
    var markThese=function(rows,news){
      var all=rows.map(function(r){var j=judgeRow(r,news&&news.get(r));tallyRow(j);return j;});
      var over=overTaken();
      if(over<0){all.forEach(placeRow);return;}
      pauseRule(over);
      counts[ruleKinds[over]]-=rowCounted[over]||0;
      rowCounted[over]=0;
      markThese(allRows(),news);
    };
    var markRows=function(){
      if(!rowTests.length&&!rowOthers)return;
      var rows=allRows();
      rows.forEach(rowNews);
      markThese(rows,null);
    };
    // The rows a batch of page changes touched, looked at before they are drawn.
    var markChanged=function(records){
      // A mark shows nothing without the stylesheet. The script can run before the page has any element
      // to put it in, and a page that builds itself anew drops it: both are changes that end up here.
      ensureStyle();
      if(!rowTests.length&&!rowOthers)return;
      var news=new Map();
      var add=function(r){if(!news.has(r))news.set(r,rowNews(r));};
      records.forEach(function(rec){
        var own=rec.target&&rec.target.closest?rec.target.closest(rowSel):null;
        if(own){add(own);return;}
        [].forEach.call(rec.addedNodes||[],function(n){
          if(!n||n.nodeType!==1)return;
          if(n.matches(rowSel))add(n);
          else if(n.firstElementChild)n.querySelectorAll(rowSel).forEach(add);
        });
      });
      if(news.size)markThese(Array.from(news.keys()),news);
    };
    """.trimIndent()
