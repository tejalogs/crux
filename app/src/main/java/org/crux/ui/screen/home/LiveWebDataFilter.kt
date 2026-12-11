package org.crux.ui.screen.home

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Drops items from a site's own JSON data before the page draws them, the way uBlock Origin's
 * json-prune does. It reads only the answers the site sends back; no request is changed, added or
 * blocked. Because it keys on the data's field names, not on how the page looks, a redesign does
 * not break it.
 */
internal data class DataFilter(
    /** Regex source matched against the full request URL. */
    val url: String,
    /**
     * An item in any array of the answer is dropped when one of these holds: "a.b.c" (that field is
     * present and not null) or "a.b^=text" (that field is a string starting with text).
     */
    val dropItemsWith: List<String>,
)

/** X's own data marks every ad with promotedMetadata and gives ad rows a "promoted-" id. */
internal val X_PROMOTED_DATA_FILTER =
    DataFilter(
        url = "^https://(?:[a-z0-9-]+\\.)?(?:x|twitter)\\.com/i/api/graphql/",
        dropItemsWith =
            listOf(
                "entryId^=promoted-",
                "content.itemContent.promotedMetadata",
                "item.itemContent.promotedMetadata",
                "itemContent.promotedMetadata",
            ),
    )

private val FILTER_PATH = Regex("^[A-Za-z0-9_$]+(?:\\.[A-Za-z0-9_$]+)*$")

/** True when [condition] is a path, or a path and a non-empty prefix, as [DataFilter] describes. */
internal fun isValidDropCondition(condition: String): Boolean {
    val cut = condition.indexOf("^=")
    val path = if (cut < 0) condition else condition.substring(0, cut)
    val prefix = if (cut < 0) null else condition.substring(cut + 2)
    return FILTER_PATH.matches(path) && (prefix == null || prefix.isNotBlank()) && condition.length <= 200
}

/** The filters of the switches that are on, as a JS array literal; index is each switch's ordinal in the script. */
internal fun dataFiltersJson(rules: List<TweakRule>): String =
    JsonArray(
        rules.flatMapIndexed { i, rule ->
            rule.dataFilters
                .filter { f -> runCatching { Regex(f.url) }.isSuccess && f.dropItemsWith.all(::isValidDropCondition) }
                .filter { it.dropItemsWith.isNotEmpty() }
                .map { f ->
                    buildJsonObject {
                        put("url", f.url)
                        put("rule", i)
                        put("drop", JsonArray(f.dropItemsWith.map(::JsonPrimitive)))
                    }
                }
        },
    ).toString()

/**
 * Engine code that installs the filters in [dataFiltersJson] on XMLHttpRequest and fetch. Any error
 * hands the page its original answer. An array whose items would all be dropped (three or more) is
 * left whole, so a wrong rule can never empty a feed. A switch the engine paused stops filtering.
 */
internal val DATA_FILTER_JS =
    """
    (function(){
      var filters=__DATAFILTERS__;
      if(!filters.length)return;
      var nParse=JSON.parse,nStr=JSON.stringify,own=Object.prototype.hasOwnProperty,isArr=Array.isArray;
      var tests=filters.map(function(f){
        return {rx:new RegExp(f.url),rule:f.rule,conds:f.drop.map(function(c){
          var k=c.indexOf('^=');
          return k<0?{path:c.split('.'),pre:null}:{path:c.slice(0,k).split('.'),pre:c.slice(k+2)};
        })};
      });
      var active=function(url){
        var out=[];
        for(var i=0;i<tests.length;i++)if(!paused[tests[i].rule]&&tests[i].rx.test(url))out.push(tests[i]);
        return out;
      };
      var at=function(o,path){
        for(var i=0;i<path.length;i++){if(o==null||typeof o!=='object')return undefined;o=o[path[i]];}
        return o;
      };
      var hit=function(o,fs){
        for(var i=0;i<fs.length;i++)for(var j=0;j<fs[i].conds.length;j++){
          var c=fs[i].conds[j],v=at(o,c.path);
          if(c.pre===null?v!=null:(typeof v==='string'&&v.indexOf(c.pre)===0))return true;
        }
        return false;
      };
      var walk=function(v,fs,depth){
        if(!v||typeof v!=='object'||depth>80)return v;
        if(isArr(v)){
          var items=[],hits=0,objs=0,changed=false;
          for(var i=0;i<v.length;i++){
            var w=walk(v[i],fs,depth+1);
            if(w!==v[i])changed=true;
            var isObj=!!w&&typeof w==='object'&&!isArr(w);
            var h=isObj&&hit(w,fs);
            // A cursor row is not a post: it must not count as the one thing that was left.
            if(isObj&&!(typeof w.entryId==='string'&&w.entryId.indexOf('cursor-')===0))objs++;
            if(h)hits++;
            items.push([w,h]);
          }
          var keepAll=hits>0&&hits===objs&&objs>=3;
          if(!changed&&(hits===0||keepAll))return v;
          var out=[];
          for(var j=0;j<items.length;j++)if(keepAll||!items[j][1])out.push(items[j][0]);
          return out;
        }
        var copy=null;
        for(var k in v){
          if(!own.call(v,k))continue;
          var nw=walk(v[k],fs,depth+1);
          if(nw!==v[k]){
            if(!copy){copy={};for(var q in v)if(own.call(v,q))copy[q]=v[q];}
            copy[k]=nw;
          }
        }
        return copy||v;
      };
      var mentions=function(text,fs){
        for(var i=0;i<fs.length;i++)for(var j=0;j<fs[i].conds.length;j++){
          var c=fs[i].conds[j];
          if(text.indexOf(c.pre!==null?c.pre:'"'+c.path[c.path.length-1]+'"')>=0)return true;
        }
        return false;
      };
      var pruneText=function(url,text){
        if(typeof text!=='string'||!text)return text;
        var fs=active(url);
        if(!fs.length||!mentions(text,fs))return text;
        try{var o=nParse(text),p=walk(o,fs,0);return p===o?text:nStr(p);}catch(e){return text;}
      };
      var pruneData=function(url,data){
        var fs=active(url);
        if(!fs.length)return data;
        try{return walk(data,fs,0);}catch(e){return data;}
      };
      var full=function(u){try{return new URL(String(u),location.href).href;}catch(e){return '';}};
      var X=window.XMLHttpRequest;
      if(X&&X.prototype){
        var P=X.prototype,urls=new WeakMap(),seen=new WeakMap(),nOpen=P.open;
        var rt=Object.getOwnPropertyDescriptor(P,'responseText'),rs=Object.getOwnPropertyDescriptor(P,'response');
        if(nOpen&&rt&&rt.get&&rs&&rs.get){
          P.open=function(m,u){try{urls.set(this,full(u));}catch(e){}return nOpen.apply(this,arguments);};
          var filtered=function(xhr,raw,isText){
            var u=urls.get(xhr);
            if(!u||xhr.readyState!==4)return raw;
            var s=seen.get(xhr);
            if(s&&s.raw===raw)return s.out;
            var out=isText?pruneText(u,raw):pruneData(u,raw);
            seen.set(xhr,{raw:raw,out:out});
            return out;
          };
          Object.defineProperty(P,'responseText',{configurable:true,enumerable:rt.enumerable,get:function(){
            var raw=rt.get.call(this);
            try{return filtered(this,raw,true);}catch(e){return raw;}
          }});
          Object.defineProperty(P,'response',{configurable:true,enumerable:rs.enumerable,get:function(){
            var raw=rs.get.call(this);
            try{
              var t=this.responseType;
              if(t===''||t==='text')return filtered(this,raw,true);
              if(t==='json')return filtered(this,raw,false);
            }catch(e){}
            return raw;
          }});
        }
      }
      var nFetch=window.fetch;
      if(nFetch){
        window.fetch=function(input){
          var p=nFetch.apply(this,arguments);
          var u=full(typeof input==='string'?input:(input&&input.url)||input);
          if(!u||!active(u).length)return p;
          return p.then(function(r){
            try{
              var nText=r.text,body=null;
              var read=function(){return body||(body=nText.call(r).then(function(t){return pruneText(u,t);}));};
              Object.defineProperty(r,'text',{configurable:true,value:function(){return read();}});
              Object.defineProperty(r,'json',{configurable:true,value:function(){return read().then(function(t){return nParse(t);});}});
            }catch(e){}
            return r;
          });
        };
      }
    })();
    """.trimIndent()
