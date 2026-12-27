package org.crux.ui.screen.home

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * One `+js(...)` rule from a filter list, or from Crux's own rules file: a uBlock Origin scriptlet
 * and its arguments. The list only chooses the scriptlet; the code that runs is uBlock Origin's own,
 * shipped inside the app (see [ScriptletCatalog]). [name] is the catalog's own name, never an alias.
 */
internal data class ScriptletCall(
    val name: String,
    val args: List<String>,
)

private const val MAX_ARGS = 12
private const val MAX_ARG_CHARS = 2_000
private const val MAX_CALLS_PER_SITE = 80

/**
 * Splits the text inside `+js(...)` the way uBlock Origin does: arguments are separated by commas,
 * trimmed, and may be quoted with ', " or ` so they can hold commas. Outside quotes a comma is kept
 * with a backslash before it. The first value is the scriptlet's name. Empty text gives no values.
 */
internal fun parseScriptletArgs(body: String): List<String> {
    val out = ArrayList<String>()
    var pos = 0
    val len = body.length
    if (body.isBlank()) return out
    // As in uBlock Origin, a comma at the very end starts no further value.
    while (pos < len) {
        var start = pos
        while (start < len && body[start].isWhitespace()) start++
        var parsed: Pair<String, Int>? = null
        if (start < len && body[start] in QUOTES) {
            val quote = body[start]
            val close = unescapedIndexOf(body, quote, start + 1)
            if (close < len) {
                var after = close + 1
                while (after < len && body[after].isWhitespace()) after++
                if (after == len || body[after] == ',') {
                    parsed = unescape(body.substring(start + 1, close), quote) to (after + 1)
                }
            }
        }
        if (parsed == null) {
            val end = unescapedIndexOf(body, ',', start)
            parsed = unescape(body.substring(start, end).trimEnd(), ',') to (end + 1)
        }
        out.add(parsed.first)
        pos = parsed.second
    }
    return out
}

private val QUOTES = setOf('"', '\'', '`')

/** The first [char] at or after [from] that has an even number of backslashes before it, or the length. */
private fun unescapedIndexOf(
    text: String,
    char: Char,
    from: Int,
): Int {
    var pos = text.indexOf(char, from)
    while (pos != -1) {
        var slashes = 0
        var i = pos - 1
        while (i >= 0 && text[i] == '\\') {
            slashes++
            i--
        }
        if (slashes % 2 == 0) return pos
        pos = text.indexOf(char, pos + 1)
    }
    return text.length
}

/** Drops the one backslash that escapes each [char], as uBlock Origin's normalizeArg does. */
private fun unescape(
    text: String,
    char: Char,
): String {
    if (!text.contains('\\')) return text
    val out = StringBuilder(text.length)
    for (ch in text) {
        if (ch == char) {
            var slashes = 0
            var i = out.length - 1
            while (i >= 0 && out[i] == '\\') {
                slashes++
                i--
            }
            if (slashes % 2 == 1) out.setLength(out.length - 1)
        }
        out.append(ch)
    }
    return out.toString()
}

/**
 * uBlock Origin's scriptlets, packaged by tools/ubo-scriptlets/build.mjs into
 * assets/ubo-scriptlets.json. [functions] holds every function's source by its uBlock name;
 * each scriptlet lists, in [Scriptlet.needs], the functions it needs, itself last.
 */
internal class ScriptletCatalog(
    private val functions: Map<String, Function>,
    private val scriptlets: Map<String, Scriptlet>,
    private val aliases: Map<String, String>,
) {
    data class Function(
        val fn: String,
        val source: String,
    )

    data class Scriptlet(
        val name: String,
        /** Only lists that uBlock Origin itself trusts may use it, as in uBlock Origin. */
        val trusted: Boolean,
        val needs: List<String>,
    )

    /** The scriptlet a list names, by name or alias, with or without ".js"; null when unknown. */
    fun resolve(name: String): Scriptlet? {
        val key = name.trim().removeSuffix(".js")
        return scriptlets[key] ?: aliases[key]?.let { scriptlets[it] }
    }

    /**
     * One script that runs [calls] in order, each guarded so one failure stops nothing else.
     * Every needed function is written once, inside a private scope. Null when nothing is known.
     */
    fun script(calls: List<ScriptletCall>): String? {
        val known = calls.mapNotNull { call -> resolve(call.name)?.let { it to call.args } }
        if (known.isEmpty()) return null
        // Functions first, each once, then the calls in the order given: the first call's hook sits
        // nearest the browser, so it edits a response before the calls after it see the result.
        val needed = LinkedHashSet<String>()
        known.forEach { (scriptlet, _) -> needed.addAll(scriptlet.needs) }
        val adQueries = known.mapNotNull { (_, args) -> args.firstOrNull() }.filter { it in AD_ROW_QUERIES }.distinct()
        val counting = functions[JSON_PATH]?.source?.takeIf { adQueries.isNotEmpty() }?.let(::withAdCount)
        // Runs once per page: the fallback for old WebViews runs this again after every load. As in
        // the engine, the mark is a per-install random name, and a document-start run leaves none.
        val ranKey = JsonPrimitive(PageMarkers.prop("scriptlets")).toString()
        val code =
            StringBuilder("(function(){\n")
                .append("const ranKey=Symbol.for(").append(ranKey).append(");if(self[ranKey])return;")
                .append("if(document.readyState!=='loading'){try{Object.defineProperty(self,ranKey,{value:true});}catch(e){}}\n")
                .append("const scriptletGlobals={};\n")
        if (counting != null) code.append(adCounter(adQueries)).append('\n')
        needed.forEach { name ->
            val source = functions[name]?.source ?: return@forEach
            code.append(if (name == JSON_PATH && counting != null) counting else source).append('\n')
        }
        known.forEach { (scriptlet, args) ->
            val fn = functions[scriptlet.needs.last()]?.fn ?: return@forEach
            val argList = JsonArray(args.map(::JsonPrimitive)).toString()
            code.append(missingApiGuard(scriptlet.name, args))
            code.append("try{").append(fn).append("(...").append(argList).append(");}catch(e){}\n")
        }
        code.append("})();")
        return code.toString()
    }

    companion object {
        private val SET_CONSTANT = setOf("set-constant", "trusted-set-constant")
        private val API_NAME = Regex("^[A-Z][A-Za-z0-9]*$")

        /**
         * set-constant on a browser API the WebView lacks (Notification, say) would make the name exist
         * but hold undefined, so a page that checks `'Notification' in window` then breaks. Such a
         * call runs only when the API is there.
         */
        private fun missingApiGuard(
            name: String,
            args: List<String>,
        ): String {
            if (name !in SET_CONSTANT) return ""
            val root = args.firstOrNull()?.removePrefix("window.")?.substringBefore('.').orEmpty()
            if (!API_NAME.matches(root)) return ""
            return "if(typeof self[" + JsonPrimitive(root) + "]!=='undefined')"
        }

        fun parse(json: String): ScriptletCatalog {
            val root = Json.parseToJsonElement(json).jsonObject
            val functions =
                root.getValue("functions").jsonObject.mapValues { (_, value) ->
                    val entry = value.jsonObject
                    Function(entry.string("fn"), entry.string("source"))
                }
            val scriptlets = LinkedHashMap<String, Scriptlet>()
            val aliases = HashMap<String, String>()
            root.getValue("scriptlets").jsonArray.forEach { element ->
                val entry = element.jsonObject
                val name = entry.string("name")
                val needs = entry.getValue("needs").jsonArray.map { it.jsonPrimitive.content }
                require(needs.all { it in functions }) { "$name needs a missing function" }
                // A trusted- name stays trusted even if an older asset forgot to mark it.
                val trusted = entry.getValue("trusted").jsonPrimitive.boolean || name.startsWith("trusted-")
                scriptlets[name] = Scriptlet(name, trusted, needs)
                entry["aliases"]?.jsonArray?.forEach { aliases[it.jsonPrimitive.content] = name }
            }
            return ScriptletCatalog(functions, scriptlets, aliases)
        }

        private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content
    }
}

/** The function every json-edit scriptlet finds and removes things with. */
private const val JSON_PATH = "jsonpath.fn"

/** Stands where this page's count message starts until [withAdsRemovedBridge] fills it in; till then nothing is sent. */
private const val ADS_REMOVED_MESSAGE = "adMessage=null;"

/**
 * The built-in data rules that take one ad out at every place they find. Threads left empty by them are
 * no ads, and Instagram's story and Reels rule drops whole lists, so neither is counted.
 */
private val AD_ROW_QUERIES: Set<String> by lazy {
    X_AD_ROW_QUERIES + INSTAGRAM_FEED_AD_SCRIPTLETS.map { parseScriptletArgs(it)[1] }
}

/**
 * uBlock Origin's JSONPath with two short additions, so the removals it makes anyway can be counted
 * without looking a second time: a query remembers whether it is one of the ad rules, and every
 * row taken out of a list by such a query is one ad. Null when either place is not there exactly once
 * (a later uBlock Origin may write it differently): then nothing is counted and the filter is
 * uBlock Origin's own, unchanged.
 */
internal fun withAdCount(jsonPathSource: String): String? =
    listOf(
        "jsonp.compile(query);" to "jsonp.compile(query);\n        jsonp.countsAds = adQueries.has(query);",
        "obj.splice(key, 1);" to "obj.splice(key, 1);\n                if ( this.countsAds ) { adRemoved(); }",
    ).fold(jsonPathSource as String?) { source, (place, withCount) ->
        source?.takeIf { it.indexOf(place) >= 0 && it.indexOf(place) == it.lastIndexOf(place) }?.replace(place, withCount)
    }

/**
 * Adds up what is removed and tells the app a little later, with the browser's own console and timer
 * as they were before the page could change them: bound here, because a later `.call` is a function the
 * page can replace, and the message carries this page's secret. Only a number leaves, and nothing here can throw
 * into the page's own reading of its data.
 */
private fun adCounter(queries: List<String>): String =
    """
    const adQueries=new Set(${JsonArray(queries.map(::JsonPrimitive))});
    const adRemoved=(function(){
      const $ADS_REMOVED_MESSAGE
      const say=console.debug.bind(console),later=self.setTimeout.bind(self);
      let gone=0;
      const tell=function(){const n=gone;gone=0;try{say(adMessage+n);}catch(e){}};
      return function(){try{if(adMessage&&++gone===1)later(tell,900);}catch(e){}};
    })();
    """.trimIndent()

/** A site's scriptlets for one page: the script is built once, and each page has a token of its own. */
internal fun withAdsRemovedBridge(
    script: String,
    bridgeToken: String,
): String = script.replace(ADS_REMOVED_MESSAGE, "adMessage=${JsonPrimitive(bridgeAdsRemovedPrefix(bridgeToken) + ":")};")

/**
 * The catalog shipped with the app, read once (about 260 KB of JSON). [init] runs when the app
 * starts and [load] reads it on a background thread straight after; a page or the list store that
 * needs it sooner reads it on its own thread, once. Null before [init] (as in unit tests) or when
 * the asset is broken.
 */
internal object ScriptletCatalogStore {
    internal const val ASSET = "ubo-scriptlets.json"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var loaded: ScriptletCatalog? = null

    @Volatile
    private var failed = false

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val catalog: ScriptletCatalog?
        get() = loaded ?: appContext?.let(::load)

    fun load(context: Context): ScriptletCatalog? {
        loaded?.let { return it }
        if (failed) return null
        synchronized(this) {
            loaded?.let { return it }
            if (failed) return null
            val parsed =
                runCatching {
                    context.applicationContext.assets
                        .open(ASSET)
                        .bufferedReader()
                        .use { it.readText() }
                        .let { ScriptletCatalog.parse(it) }
                }.getOrNull()
            if (parsed == null) failed = true
            loaded = parsed
            return parsed
        }
    }

    /** For tests: a catalog read some other way. */
    internal fun set(catalog: ScriptletCatalog?) {
        loaded = catalog
        failed = false
    }
}

/**
 * The scriptlets to run on [site]: the built-in ones of the switches that are on (unless a published
 * fix turns that switch off), then the lists' own. One script, or null when there are none.
 */
internal fun scriptletScript(
    site: LiveWebSite,
    enabled: Set<SiteTweak>,
    overlay: SiteRulesOverlay,
    community: CommunityRules,
    catalog: ScriptletCatalog?,
    protection: ProtectionLevel = ProtectionLevel.Standard,
): String? {
    if (catalog == null) return null
    val on = SiteTweak.forSite(site).filter { it in enabled && !overlay.disables(it) }
    val builtIn = on.flatMap { it.rule.scriptlets }.mapNotNull { scriptletCallOf(it, catalog, trustedSource = false) }
    // "Remove ads from X's data" is the one switch that says it wraps X's network calls; with it off,
    // no list may do that on X either.
    val xDataOff = site == LiveWebSite.X && SiteTweak.XFilterAdData !in on
    val listed =
        when {
            site in HIDE_ONLY_SITES -> emptyList()
            else ->
                community.scriptlets.filterNot { call ->
                    neverRuns(call) || (xDataOff && touchesNetwork(call)) ||
                        ((protection == ProtectionLevel.Standard || site in REQUESTS_LEFT_ALONE) && blocksRequests(call))
                }
        }
    val calls = (builtIn + listed).distinct()
    if (calls.isEmpty()) return null
    return catalog.script(SITE_PRELUDE[site].orEmpty() + calls)
}

/**
 * Sites where the lists stay hide-only: lists may hide things there but never run a scriptlet, so no
 * list patches the page's own functions or blocks a request. Signed-in Instagram and LinkedIn
 * accounts notice such changes (Instagram flagged one for automation in October 2026). The
 * exceptions are Crux's own Instagram data switches, chosen by the owner in December 2026
 * (INSTAGRAM_STORY_REEL_AD_SCRIPTLETS and INSTAGRAM_FEED_AD_SCRIPTLETS); they run as built-ins.
 */
private val HIDE_ONLY_SITES = setOf(LiveWebSite.Instagram, LiveWebSite.LinkedIn)

/**
 * Sites where no list may stop or change a request, not even on Strict. X puts a notice about ad
 * blockers in the place of "For you" when its own usage requests to api.x.com (session/update.json,
 * viewer_context.json) do not get through.
 */
private val REQUESTS_LEFT_ALONE = setOf(LiveWebSite.X)

/** Scriptlets that refuse a page's own fetch or XMLHttpRequest calls; only Strict sites run them. */
private val REQUEST_BLOCKERS = setOf("prevent-fetch", "prevent-xhr", "trusted-prevent-fetch", "trusted-prevent-xhr")

/**
 * Scriptlets no list may run on these sites, whatever a list says, matched by name part: they click
 * or close things, navigate, write cookies or site storage, add HTML, or turn off calls. Every
 * action on a signed-in account stays the person's own tap.
 */
private val NEVER_RUN_PARTS =
    listOf("click", "cookie", "storage-item", "close-window", "prevent-navigation", "webrtc", "create-html")

internal fun neverRuns(call: ScriptletCall): Boolean = NEVER_RUN_PARTS.any { call.name.contains(it) }

/** Ways to name the page's global object in front of a scriptlet's target. */
private val GLOBAL_PREFIXES = listOf("window.", "self.", "globalThis.", "top.", "parent.", "frames.", "document.defaultView.")

/** The page's network functions, as the root of a scriptlet's target, in lower case. */
private val NETWORK_ROOTS = setOf("fetch", "xmlhttprequest", "response", "request", "websocket", "eventsource")

/** navigator itself is not the network; only its beacon is. */
private val BEACON_PATHS = listOf("navigator.sendbeacon", "navigator.prototype.sendbeacon")

/** A call's first argument with the global prefixes taken off, in lower case. */
private fun targetPath(call: ScriptletCall): String {
    var target = call.args.firstOrNull().orEmpty().trim()
    while (true) {
        val prefix = GLOBAL_PREFIXES.firstOrNull { target.startsWith(it) } ?: break
        target = target.removePrefix(prefix)
    }
    return target.lowercase()
}

/**
 * Whether a call aims at a network function, whatever the scriptlet: set-constant, abort-on-*,
 * call-nothrow, edit-this-object and others all take a function path as their first argument. The
 * data scriptlets take a path inside the site's data instead, which is checked by [isDataScriptlet].
 */
private fun aimsAtNetwork(call: ScriptletCall): Boolean {
    if (isDataScriptlet(call.name)) return false
    val path = targetPath(call)
    return path.substringBefore('.') in NETWORK_ROOTS || BEACON_PATHS.any { path == it || path.startsWith("$it.") }
}

/**
 * Whether a call blocks or changes the page's own requests: by name, by rewriting what a request
 * sends (json-edit-fetch-request and the like), or by aiming at a network function.
 */
internal fun blocksRequests(call: ScriptletCall): Boolean =
    call.name in REQUEST_BLOCKERS || call.name.endsWith("-request") || aimsAtNetwork(call)

/** Scriptlets that edit any object the page passes through a chosen function. */
private val OBJECT_EDIT_PARTS = listOf("edit-inbound-object", "edit-outbound-object", "prune-inbound-object", "prune-outbound-object")

/** Whether a call wraps, edits or blocks the page's network calls or what they return. */
internal fun touchesNetwork(call: ScriptletCall): Boolean =
    isDataScriptlet(call.name) || blocksRequests(call) || OBJECT_EDIT_PARTS.any { call.name.contains(it) }

/**
 * List lines Crux never runs, whatever a list says, kept against older or future lists and Crux's own
 * file. Annoyance lists have told Instagram's page that the visitor is a whitelisted crawl bot, to
 * lift the signed-out login wall; on a signed-in account that is a needless automation signal.
 */
internal val CRUX_EXCEPTIONS: List<String> =
    listOf("instagram.com#@#+js(set-constant, _sharedData.is_whitelisted_crawl_bot, true)")

/** Scriptlets that wrap fetch, XMLHttpRequest or JSON.parse to read or change a site's data. */
internal fun isDataScriptlet(name: String): Boolean = DATA_SCRIPTLET_PARTS.any { name.contains(it) }

/** Name parts of the scriptlets that wrap fetch, XMLHttpRequest or JSON.parse (checked against the catalog). */
private val DATA_SCRIPTLET_PARTS = listOf("json", "xhr", "fetch", "xml-prune", "m3u-prune", "mpegdash-prune")

/**
 * Settings uBlock Origin's default lists give a site before anything else runs. On X, uBlock Origin
 * leaves Function.prototype.toString alone (its Privacy list, which Crux does not fetch).
 */
private val SITE_PRELUDE: Map<LiveWebSite, List<ScriptletCall>> =
    mapOf(LiveWebSite.X to listOf(ScriptletCall("proxy-apply-config", listOf("{\"skipToString\":true}"))))

/**
 * Scriptlets Crux's own published file may name. It is not signed, so it gets the ones that hide
 * or edit what a page shows, never those that touch cookies, storage, links or navigation.
 */
private val OWN_FILE_SCRIPTLETS =
    setOf(
        "json-prune", "json-prune-fetch-response", "json-prune-xhr-response", "json-edit",
        "json-edit-fetch-response", "json-edit-xhr-response", "remove-class", "remove-attr", "remove-node-text",
        "set-constant", "abort-current-script", "abort-on-property-read", "abort-on-property-write",
        "prevent-addEventListener", "prevent-setTimeout", "prevent-setInterval", "proxy-apply-config",
    )

/**
 * Turns one `+js(...)` body into a call the catalog knows. Untrusted sources may not use the
 * scriptlets uBlock Origin keeps for trusted lists; overlong arguments are refused.
 */
internal fun scriptletCallOf(
    body: String,
    catalog: ScriptletCatalog,
    trustedSource: Boolean,
): ScriptletCall? {
    val values = parseScriptletArgs(body)
    if (values.isEmpty() || values.size > MAX_ARGS + 1) return null
    val args = values.drop(1)
    if (args.any { it.length > MAX_ARG_CHARS || it.any { ch -> ch.isISOControl() } }) return null
    val scriptlet = catalog.resolve(values.first()) ?: return null
    if (scriptlet.trusted && !trustedSource) return null
    return ScriptletCall(scriptlet.name, args)
}

/**
 * One filter list's lines for the five sites, and whether uBlock Origin would trust that list.
 * [ownFile] marks Crux's own published lines, which may only name [OWN_FILE_SCRIPTLETS].
 */
internal data class ListLines(
    val lines: List<String>,
    val trusted: Boolean,
    val ownFile: Boolean = false,
)

private val SCRIPTLET_LINE = Regex("^([^#\\s]*)#(@?)#\\+js\\((.*)\\)$")

/**
 * The scriptlet rules for [site] across [sources]. An exception (`#@#+js(...)`) removes the same
 * call from every list, and `#@#+js()` turns every scriptlet off for the site, as in uBlock Origin.
 * A rule must name the site; a rule for every site is not taken.
 */
internal fun parseListScriptlets(
    sources: List<ListLines>,
    site: LiveWebSite,
    catalog: ScriptletCatalog,
): List<ScriptletCall> {
    val calls = LinkedHashSet<ScriptletCall>()
    val exceptions = HashSet<ScriptletCall>()
    var allOff = false
    (listOf(ListLines(CRUX_EXCEPTIONS, trusted = false)) + sources).forEach { source ->
        source.lines.forEach { raw ->
            val match = SCRIPTLET_LINE.matchEntire(raw.trim()) ?: return@forEach
            val (domains, at, body) = match.destructured
            if (!namesSite(domains, site)) return@forEach
            if (at.isNotEmpty()) {
                // Only `#@#+js()` itself turns them all off; `#@#+js( )` does nothing, as in uBlock Origin.
                if (body.isEmpty()) {
                    allOff = true
                } else {
                    // An exception switches a call off, so any list may make one.
                    scriptletCallOf(body, catalog, trustedSource = true)?.let(exceptions::add)
                }
                return@forEach
            }
            scriptletCallOf(body, catalog, source.trusted)
                ?.takeIf { !source.ownFile || it.name in OWN_FILE_SCRIPTLETS }
                ?.let(calls::add)
        }
    }
    if (allOff) return emptyList()
    return calls.filterNot { it in exceptions }.take(MAX_CALLS_PER_SITE)
}
