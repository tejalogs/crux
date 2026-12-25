package org.crux.ui.screen.browser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.crux.ui.screen.home.PageMarkers

/** What one look at a page brought back. */
internal data class PageLook(
    /** How many elements the page has. The next look reads names only when this has changed. */
    val elements: Int,
    /** A password field can be seen, so this is probably a sign-in. */
    val asksForPassword: Boolean,
    val classes: List<String>,
    val ids: List<String>,
)

/**
 * The few lines of script that hide what the lists name on a page in Crux's browser. A page could
 * see what they leave behind, so that is as little as possible: two properties on the document,
 * with random names and not listed among its others. Nothing here answers the page or calls the app.
 */
internal object PageStyleScripts {
    private val sheetsKey = PageMarkers.prop("browser|sheets")
    private val listsKey = PageMarkers.prop("browser|lists")

    /** Puts [css] on the page. Sent twice, it is still there only once. */
    fun addStyle(css: String): String = "(function(key,css){try{$ADD_STYLE}catch(e){}})(${quoted(sheetsKey)},${quoted(css)});"

    /**
     * Runs the lists' [script] once per page, however often it is sent. It goes to the page apart
     * from the style sheet, so a mistake in one of thousands of rules cannot take the sheet along.
     */
    fun runOnce(script: String): String =
        "(function(){var key=${quoted(listsKey)};if(document[key])return;" +
            "Object.defineProperty(document,key,{value:true});\n$script\n})();"

    /**
     * Looks at the page once: puts the style sheets back if the page threw them out, folds up the
     * frames and pictures whose request was [stopped], and reports the names in use. It changes
     * nothing else and touches nothing the page could notice as a tap.
     */
    fun look(
        lastElements: Int,
        stopped: Collection<String>,
    ): String {
        val addresses = JsonArray(stopped.map(::JsonPrimitive))
        return "(function(key,last,stopped,limit){try{$LOOK}catch(e){return null}})" +
            "(${quoted(sheetsKey)},$lastElements,$addresses,$MAX_NAMES);"
    }

    /** What [look] returned, as WebView hands it over; null when the page gave no usable answer. */
    fun parseLook(result: String?): PageLook? =
        runCatching {
            val (elements, password, classes, ids) = Json.parseToJsonElement(result.orEmpty()).jsonArray
            PageLook(elements.jsonPrimitive.int, password.jsonPrimitive.boolean, names(classes.jsonArray), names(ids.jsonArray))
        }.getOrNull()

    private fun names(array: JsonArray): List<String> = array.map { it.jsonPrimitive.content }

    private fun quoted(text: String): String = JsonPrimitive(text).toString()

    /** Names read in one look. Pages with more are rare, and the next look brings what is new. */
    private const val MAX_NAMES = 4000
}

/** Puts back whatever is missing. Pages that build their own sheets often replace the whole list. */
private const val KEEP_SHEETS =
    """
    var now=document.adoptedStyleSheets,all=[],lost=false;
    for(var i=0;i<now.length;i++)all.push(now[i]);
    sheets.forEach(function(sheet){if(all.indexOf(sheet)<0){all.push(sheet);lost=true}});
    if(lost)document.adoptedStyleSheets=all;
    """

private const val ADD_STYLE =
    """
    var sheets=document[key];
    if(!sheets){sheets=new Map();Object.defineProperty(document,key,{value:sheets})}
    if(!sheets.has(css)){var made=new CSSStyleSheet();made.replaceSync(css);sheets.set(css,made)}
    $KEEP_SHEETS
    """

private const val LOOK =
    """
    var sheets=document[key];
    if(sheets){$KEEP_SHEETS}
    if(stopped.length){
      var gone=new Set(stopped);
      document.querySelectorAll('iframe[src],img[src]').forEach(function(el){
        var from=String(el.currentSrc||el.src).split('#')[0];
        if(gone.has(from))el.style.setProperty('display','none','important');
      });
    }
    var secret=false;
    document.querySelectorAll('input[type="password"]').forEach(function(el){
      if(el.offsetWidth>1&&el.offsetHeight>1)secret=true;
    });
    var every=document.getElementsByTagName('*'),count=every.length;
    if(count===last)return [count,secret,[],[]];
    var classes=new Set(),ids=new Set();
    for(var n=0;n<count&&classes.size+ids.size<limit;n++){
      var id=every[n].getAttribute('id'),list=every[n].classList;
      if(id)ids.add(id);
      for(var c=0;c<list.length;c++)classes.add(list[c]);
    }
    return [count,secret,Array.from(classes),Array.from(ids)];
    """
