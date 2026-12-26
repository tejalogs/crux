package org.crux.ui.screen.home

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Rules from public filter lists (uBlock Origin, EasyList, Brave, AdGuard), cut down to the sites
 * Crux opens. [css] are plain selectors the stylesheet can use; [procedural] need a script, because
 * they match on text or climb to a parent. Nothing here runs code from a list: [scriptlets] only name
 * one of uBlock Origin's scriptlets shipped in the app, and style rewrites are dropped.
 */
internal data class CommunityRules(
    val css: List<String> = emptyList(),
    val procedural: List<ProceduralRule> = emptyList(),
    /** uBlock Origin scriptlets the lists ask for on this site; the code is the app's own copy. */
    val scriptlets: List<ScriptletCall> = emptyList(),
    /**
     * Hide rules that do the same as one of the person's switches, kept apart so that nobody uses them
     * by accident: they count only after [forSwitches], and only for a switch that is on.
     */
    val bySwitch: Map<SiteTweak, CommunityRules> = emptyMap(),
) {
    val isEmpty: Boolean get() = css.isEmpty() && procedural.isEmpty() && scriptlets.isEmpty() && bySwitch.isEmpty()

    /** The rules for a page with the switches [on]: everything general, and what belongs to those switches. */
    fun forSwitches(on: Set<SiteTweak>): CommunityRules {
        if (bySwitch.isEmpty()) return this
        val added = bySwitch.filterKeys { it in on }.values
        // The general rules stand first, so the per-site cap can only push out the extra ones.
        return CommunityRules(
            css = (css + added.flatMap { it.css }).distinct().take(MAX_CSS_RULES),
            procedural = (procedural + added.flatMap { it.procedural }).distinct().take(MAX_PROCEDURAL_RULES),
            scriptlets = scriptlets,
        )
    }

    companion object {
        val Empty = CommunityRules()
    }
}

/** Elements matching [base], then narrowed or moved by each of [ops] in turn. */
internal data class ProceduralRule(
    val base: String,
    val ops: List<ProceduralOp>,
)

internal sealed interface ProceduralOp {
    /** Keeps elements whose own text matches; a literal has no flags and is escaped. */
    data class HasText(
        val pattern: String,
        val flags: String,
    ) : ProceduralOp

    /** Keeps elements holding something [inner] matches. */
    data class Has(
        val inner: ProceduralRule,
    ) : ProceduralOp

    data class Up(
        val levels: Int,
    ) : ProceduralOp

    data class UpTo(
        val selector: String,
    ) : ProceduralOp
}

private const val MAX_CSS_RULES = 200
private const val MAX_PROCEDURAL_RULES = 60
private const val MAX_COMMUNITY_SELECTOR = 600
private const val MAX_TEXT_PATTERN = 2_000
private const val MAX_UPWARD = 10

private val COMMUNITY_FORBIDDEN_CHARS = setOf('{', '}', '<', ';', '\\', '`')

/**
 * Inside a quoted attribute value a `;` is only text (uBlock Origin's Instagram and Reddit rules
 * match inline styles that hold one), and a backslash may escape the quote that is open. Braces,
 * `<`, backticks and every other backslash stay refused everywhere, so a rule can never close its
 * own CSS block or smuggle in a hex escape. Outside quotes only [ESCAPED_IN_NAMES] may be escaped, for
 * the class names X's new client uses (`one-col\:hidden`).
 */
private val ALLOWED_IN_QUOTES = setOf(';')
private val ESCAPED_IN_NAMES = setOf(':', '/')
private val COMMUNITY_FORBIDDEN_WORDS = listOf("url(", "expression(", "javascript:", "/*", "*/")

/** A bare tag or the page itself: far too broad to take from a list nobody here has read. */
private val TOO_BROAD = Regex("^(?:\\*|:root|[a-z]+|\\[role=\"?main\"?])$", RegexOption.IGNORE_CASE)

/** Operators this engine does not run; a rule using any of them is dropped whole. */
private val UNSUPPORTED_OPS =
    listOf(
        ":style(", ":remove(", ":remove-attr(", ":remove-class(", ":xpath(", ":matches-css", ":matches-path(",
        ":matches-attr(", ":matches-media(", ":min-text-length(", ":watch-attr(", ":others(", ":-abp-properties(",
        ":nth-ancestor(", ":matches-prop(",
    )

private val TEXT_OPS = listOf(":has-text(", ":contains(", ":-abp-contains(")
private val HAS_OPS = listOf(":has(", ":-abp-has(")
private val PROCEDURAL_MARKERS = TEXT_OPS + ":upward(" + ":-abp-has("

private val X_LIST_ITEM = Regex("cellInnerDiv|\\barticle\\b|data-navigation-stop|\\bli\\[data-(index|key)|style[\\^*]?=\"transform|inlinePrompt")

/**
 * Two ways a list writes "hide this" that are no selector: uBlock Origin's `selector:remove()`, and a
 * style that says display:none. Both are hidden like any other rule here.
 */
private val HIDE_SUFFIX = Regex("(?::remove\\(\\)|:style\\(\\s*display\\s*:\\s*none\\s*(?:!\\s*important)?\\s*;?\\s*\\))$")

private fun asHideRule(selector: String): String = HIDE_SUFFIX.replace(selector, "")

private val LINE = Regex("^([^#\\s]*)(#@?\\??#)(.+)$")
private val REGEX_ARGUMENT = Regex("^/(.*)/([imu]*)$", RegexOption.DOT_MATCHES_ALL)

private val SITE_HOSTS: Map<LiveWebSite, List<String>> =
    mapOf(
        LiveWebSite.X to listOf("x.com", "twitter.com", "mobile.x.com", "mobile.twitter.com"),
        LiveWebSite.Instagram to listOf("instagram.com", "www.instagram.com"),
        LiveWebSite.Reddit to listOf("reddit.com", "www.reddit.com"),
        LiveWebSite.LinkedIn to listOf("linkedin.com", "www.linkedin.com"),
        LiveWebSite.Mastodon to listOf("mastodon.social"),
    )

/**
 * True when a list's domain entry covers [host]: that host, or a parent of it. An ending alone, such as
 * `com`, is a list's way of saying "many sites" and names none of these.
 */
private fun covers(
    domain: String,
    host: String,
): Boolean = host == domain || ('.' in domain && host.endsWith(".$domain"))

private fun domainCovers(
    domain: String,
    site: LiveWebSite,
): Boolean = SITE_HOSTS[site].orEmpty().any { covers(domain, it) }

/**
 * True when a rule's domain field applies to one of [site]'s hosts: an entry names that host or a
 * parent of it, and no `~` entry excludes that same host. So `x.com,~mobile.x.com` still applies on
 * x.com, and `~x.com` alone applies nowhere.
 */
internal fun namesSite(
    domains: String,
    site: LiveWebSite,
): Boolean {
    val entries = domains.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    val named = entries.filterNot { it.startsWith("~") }
    val excluded = entries.filter { it.startsWith("~") }.map { it.drop(1) }
    return SITE_HOSTS[site].orEmpty().any { host ->
        named.any { covers(it, host) } && excluded.none { covers(it, host) }
    }
}

/** True for a hide rule, or an exception, that names one of the sites Crux opens. */
internal fun isForOurSites(line: String): Boolean {
    val match = LINE.matchEntire(line.trim()) ?: return false
    val domains = match.groupValues[1].split(',').map { it.trim().lowercase() }
    return LiveWebSite.entries.any { site -> domains.any { !it.startsWith("~") && domainCovers(it, site) } }
}

/** The hide rules gathered so far, in the order the lists give them. */
private class RuleCollector {
    private val css = LinkedHashSet<String>()
    private val procedural = LinkedHashMap<String, ProceduralRule>()

    fun add(
        rule: String,
        site: LiveWebSite,
    ) {
        if (PROCEDURAL_MARKERS.any { rule.contains(it) }) {
            parseProcedural(rule, depth = 0)?.let { procedural[rule] = it }
        } else if (isSafeCommunityCss(rule)) {
            // X draws its feed as a virtual list: display:none on a cell or a post makes it jump, so
            // those go through the engine's own hide, which collapses a cell and waits off screen.
            if (site == LiveWebSite.X && X_LIST_ITEM.containsMatchIn(rule)) {
                procedural[rule] = ProceduralRule(rule, emptyList())
            } else {
                css.add(rule)
            }
        }
    }

    fun rulesWithout(exceptions: Set<String>): CommunityRules =
        CommunityRules(
            css = css.filterNot { it in exceptions }.take(MAX_CSS_RULES),
            procedural = procedural.filterKeys { it !in exceptions }.values.take(MAX_PROCEDURAL_RULES),
        )
}

/**
 * Reads filter list lines and keeps the hide rules written for [site]. Rules that name no site are
 * skipped, as are scriptlets, style rewrites and anything else this engine cannot run safely, and
 * whatever [isRefusedListRule] refuses. An exception line (`#@#`) removes the rule with the same text;
 * one from a [SwitchedList] removes it from those lists only, so it can never undo EasyList's or uBlock
 * Origin's rule. Rules about suggestions, and all of the switched lists, land under their switch; one
 * about suggestions on a site without such a switch is left out.
 */
internal fun parseCommunityRules(
    lines: Sequence<String>,
    site: LiveWebSite,
): CommunityRules {
    val general = RuleCollector()
    val switched = LinkedHashMap<SiteTweak, RuleCollector>()
    val exceptions = HashSet<String>()
    val switchedExceptions = HashSet<String>()
    lines.forEach { raw ->
        val marked = readSwitchedLine(raw)
        val line = marked?.line ?: raw.trim()
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return@forEach
        val match = LINE.matchEntire(line) ?: return@forEach
        val (domains, separator, selector) = match.destructured
        if (!namesSite(domains, site)) return@forEach
        val rule = asHideRule(selector)
        if (separator.contains('@')) {
            (if (marked == null) exceptions else switchedExceptions).add(rule)
            return@forEach
        }
        if (!canBeUsed(rule, site)) return@forEach
        val switch =
            when {
                marked != null -> marked.list.switchFor(site, rule) ?: return@forEach
                isAboutSuggestions(rule) -> suggestionSwitch(site, rule) ?: return@forEach
                else -> null
            }
        val collector = if (switch == null) general else switched.getOrPut(switch) { RuleCollector() }
        collector.add(rule, site)
    }
    return general.rulesWithout(exceptions).copy(
        bySwitch = switched.mapValues { it.value.rulesWithout(exceptions + switchedExceptions) }.filterValues { !it.isEmpty },
    )
}

/** False for a script, an HTML filter, an operator Crux does not run, and every refused rule. */
private fun canBeUsed(
    rule: String,
    site: LiveWebSite,
): Boolean =
    !rule.startsWith("+js(") && !rule.startsWith("^") &&
        UNSUPPORTED_OPS.none { rule.contains(it) } && !isRefusedListRule(rule, site)

/** [rule] with every `:has-text(...)` emptied: what is left is what it looks for by name. */
internal fun withoutTextArguments(rule: String): String =
    TEXT_OPS.fold(rule) { text, op ->
        val out = StringBuilder()
        var from = 0
        while (true) {
            val start = text.indexOf(op, from).takeIf { it >= 0 }?.plus(op.length) ?: break
            val argument = argumentAt(text, start) ?: break
            out.append(text, from, start)
            from = start + argument.length
        }
        out.append(text, from, text.length).toString()
    }

internal fun isSafeCommunityCss(selector: String): Boolean =
    selector.isNotBlank() &&
        selector.length <= MAX_COMMUNITY_SELECTOR &&
        hasNoForbiddenChars(selector) &&
        COMMUNITY_FORBIDDEN_WORDS.none { selector.contains(it, ignoreCase = true) } &&
        isBalanced(selector) &&
        selector.split(',').none { TOO_BROAD.matches(it.trim()) }

/**
 * True when [selector] holds none of [COMMUNITY_FORBIDDEN_CHARS] outside what [ALLOWED_IN_QUOTES]
 * lets a quoted value hold, and no control characters. Inside quotes a backslash may only escape
 * the open quote character; outside, only a colon or a slash, as in the class `one-col\:hidden`.
 */
internal fun hasNoForbiddenChars(selector: String): Boolean {
    var quote: Char? = null
    var i = 0
    while (i < selector.length) {
        val ch = selector[i]
        if (ch.isISOControl()) return false
        when {
            quote != null && ch == '\\' -> {
                if (selector.getOrNull(i + 1) != quote) return false
                i++
            }
            quote != null && ch == quote -> quote = null
            quote != null -> if (ch in COMMUNITY_FORBIDDEN_CHARS && ch !in ALLOWED_IN_QUOTES) return false
            ch == '\\' && selector.getOrNull(i + 1) in ESCAPED_IN_NAMES -> i++
            ch == '"' || ch == '\'' -> quote = ch
            ch in COMMUNITY_FORBIDDEN_CHARS -> return false
        }
        i++
    }
    return quote == null
}

/** Where the first operator needing a script starts, ignoring text inside brackets and quotes. */
private fun firstProceduralOp(selector: String): Pair<Int, String>? {
    var depth = 0
    var quote: Char? = null
    for (i in selector.indices) {
        val ch = selector[i]
        when {
            quote != null && ch == '\\' -> continue
            quote != null -> if (ch == quote && selector.getOrNull(i - 1) != '\\') quote = null
            ch == '"' || ch == '\'' -> quote = ch
            ch == '(' || ch == '[' -> depth++
            ch == ')' || ch == ']' -> depth--
            ch == ':' && depth == 0 && selector.getOrNull(i - 1) != '\\' -> {
                val op = (TEXT_OPS + HAS_OPS + ":upward(").firstOrNull { selector.startsWith(it, i) }
                if (op != null) {
                    // A plain :has() is the browser's own; only one holding a script operator is ours.
                    if (op != ":has(") return i to op
                    val argument = argumentAt(selector, i + op.length) ?: return null
                    if (PROCEDURAL_MARKERS.any { argument.contains(it) }) return i to op
                }
            }
        }
    }
    return null
}

/** The text between [start] and the parenthesis that closes it, or null when it never closes. */
internal fun argumentAt(
    selector: String,
    start: Int,
): String? {
    var depth = 1
    var quote: Char? = null
    var i = start
    while (i < selector.length) {
        val ch = selector[i]
        when {
            ch == '\\' -> i++
            quote != null -> if (ch == quote) quote = null
            ch == '"' || ch == '\'' -> quote = ch
            ch == '(' -> depth++
            ch == ')' -> if (--depth == 0) return selector.substring(start, i)
        }
        i++
    }
    return null
}

/** Reads `base:op(..):op(..)`; null for anything else, so an odd rule is dropped, not half run. */
internal fun parseProcedural(
    selector: String,
    depth: Int,
): ProceduralRule? {
    if (depth > 3) return null
    val (at, _) = firstProceduralOp(selector) ?: return null
    // "a :has-text(x)" means something inside a, not a itself; trimming would widen it to all of a.
    val prefix = selector.substring(0, at)
    if (prefix.isNotEmpty() && (prefix.last().isWhitespace() || prefix.last() in ">+~")) return null
    val base = prefix.trim()
    val inner = depth > 0
    if (!isSafeBase(base, inner)) return null
    val ops = mutableListOf<ProceduralOp>()
    var next = at
    while (next < selector.length) {
        val name = (TEXT_OPS + HAS_OPS + ":upward(").firstOrNull { selector.startsWith(it, next) } ?: return null
        val argument = argumentAt(selector, next + name.length) ?: return null
        ops += parseOp(name, argument, depth) ?: return null
        next += name.length + argument.length + 1
    }
    return ProceduralRule(base, ops)
}

/** The start of a rule: ordinary safe CSS, or, inside `:has()`, a `>` child selector. */
private fun isSafeBase(
    base: String,
    inner: Boolean,
): Boolean {
    if (base.isEmpty()) return false
    val checked = if (inner && base.startsWith(">")) base.removePrefix(">").trim() else base
    if (checked.isEmpty() || base.startsWith("+") || base.startsWith("~")) return false
    // A tag alone is fine here, since the operators that follow narrow it.
    return checked.length <= MAX_COMMUNITY_SELECTOR &&
        hasNoForbiddenChars(checked) &&
        COMMUNITY_FORBIDDEN_WORDS.none { checked.contains(it, ignoreCase = true) } &&
        isBalanced(checked) &&
        checked != "*"
}

private fun parseOp(
    name: String,
    argument: String,
    depth: Int,
): ProceduralOp? =
    when (name) {
        in TEXT_OPS -> parseText(argument)
        ":upward(" -> {
            val levels = argument.trim().toIntOrNull()
            when {
                levels != null -> if (levels in 1..MAX_UPWARD) ProceduralOp.Up(levels) else null
                isSafeCommunityCss(argument.trim()) -> ProceduralOp.UpTo(argument.trim())
                else -> null
            }
        }
        else -> {
            val trimmed = argument.trim()
            if (PROCEDURAL_MARKERS.any { trimmed.contains(it) }) {
                parseProcedural(trimmed, depth + 1)?.let { ProceduralOp.Has(it) }
            } else if (isSafeBase(trimmed, inner = true)) {
                ProceduralOp.Has(ProceduralRule(trimmed, emptyList()))
            } else {
                null
            }
        }
    }

private fun parseText(argument: String): ProceduralOp.HasText? {
    val text = argument.trim().let { if (it.length > 1 && it.first() == '"' && it.last() == '"') it.drop(1).dropLast(1) else it }
    if (text.isEmpty() || text.length > MAX_TEXT_PATTERN) return null
    val regex = REGEX_ARGUMENT.matchEntire(text)
    if (regex != null) {
        val (pattern, flags) = regex.destructured
        return if (pattern.isEmpty()) null else ProceduralOp.HasText(pattern, flags)
    }
    val escaped = text.replace(Regex("[.*+?^\${}()|\\[\\]\\\\]")) { "\\" + it.value }
    return ProceduralOp.HasText(escaped, "")
}

/** The procedural rules as the JS literal [PROCEDURAL_JS] reads. */
internal fun proceduralJson(rules: List<ProceduralRule>): String = JsonArray(rules.map(::ruleJson)).toString()

private fun ruleJson(rule: ProceduralRule): JsonObject =
    buildJsonObject {
        put("b", rule.base)
        put(
            "o",
            JsonArray(
                rule.ops.map { op ->
                    buildJsonObject {
                        when (op) {
                            is ProceduralOp.HasText -> {
                                put("t", "x")
                                put("r", op.pattern)
                                put("f", op.flags)
                            }
                            is ProceduralOp.Has -> {
                                put("t", "h")
                                put("p", ruleJson(op.inner))
                            }
                            is ProceduralOp.Up -> {
                                put("t", "u")
                                put("n", op.levels)
                            }
                            is ProceduralOp.UpTo -> {
                                put("t", "s")
                                put("s", op.selector)
                            }
                        }
                    }
                },
            ),
        )
    }

/**
 * Runs the community procedural rules inside the engine's scan, with the same care as the built-in
 * "Ad" label scan. A text step reads short labels only, never post text, names, titles or comments;
 * on a post the whole label must match, so a caption that merely starts with "Sponsored" stays.
 * Nothing is taken from a page with fewer than three posts, from the opened post, or by a rule that
 * would take most of the feed or the page itself.
 */
internal val PROCEDURAL_JS =
    """
    var procRules=__PROCEDURAL__,procOff={},procSeen=new WeakMap();
    var procChrome='aside,[role="complementary"],[role="dialog"],[data-testid="trend"]';
    var procLabel=function(n,re){
      var post=(postSel&&n.closest(postSel))||n,chrome=!!n.closest(procChrome);
      var els=[n].concat(Array.from(n.querySelectorAll('span,div,a,p,h1,h2,h3,h4,button,li,strong')));
      for(var i=0;i<els.length;i++){
        var el=els[i],raw=uBadgeText(el);
        if(!raw||raw.length>60)continue;
        var txt=clean(raw),m=txt?re.exec(txt):null;
        if(!m||m.index!==0||(!chrome&&m[0].length!==txt.length))continue;
        if(el.closest(userTextSel)||(excludeSel&&el.closest(excludeSel)))continue;
        if(el!==post&&uInBodyOrMedia(el,post))continue;
        return true;
      }
      return false;
    };
    var procTextHit=function(n,re){
      var all=n.textContent||'';
      // An unanchored pattern that is nowhere in the element cannot be in one of its labels.
      if(re.source.indexOf('^')<0&&re.source.indexOf('${'$'}')<0&&!re.test(all))return false;
      var seen=procSeen.get(n);
      if(!seen){seen={};procSeen.set(n,seen);}
      var key=re.flags+re.source,known=seen[key];
      if(known&&known.len===all.length)return known.hit;
      var hit=procLabel(n,re);
      seen[key]={len:all.length,hit:hit};
      return hit;
    };
    var procRun=function(r,root){
      var base=r.b,list;
      try{list=root.querySelectorAll(root!==document&&base.charAt(0)==='>'?':scope '+base:base)}catch(e){return []}
      var nodes=Array.from(list);
      for(var i=0;i<r.o.length&&nodes.length;i++){
        var op=r.o[i];
        if(op.t==='x'){
          var re=null;
          try{re=new RegExp(op.r,op.f)}catch(e){return []}
          nodes=nodes.filter(function(n){return procTextHit(n,re)});
        }else if(op.t==='h'){
          nodes=nodes.filter(function(n){return procRun(op.p,n).length>0});
        }else if(op.t==='u'){
          nodes=nodes.map(function(n){for(var k=0;k<op.n&&n;k++)n=n.parentElement;return n}).filter(Boolean);
        }else{
          nodes=nodes.map(function(n){var p=n.parentElement;try{return p&&p.closest(op.s)}catch(e){return null}}).filter(Boolean);
        }
      }
      return nodes;
    };
    var procPost=function(n){return postSel?(n.closest(postSel)||n.querySelector(postSel)):null};
    var scanProc=function(){
      var detail=postDetailId(),total=postSel?document.querySelectorAll(postSel).length:0;
      for(var i=0;i<procRules.length;i++){
        if(procOff[i])continue;
        try{
          // Hidden elements are counted too, so a feed that loads a few posts at a time cannot slip under.
          var found=procRun(procRules[i],document);
          if(!found.length)continue;
          var posts=new Set(),root=false;
          found.forEach(function(n){var p=procPost(n);if(p)posts.add(p);if(isPageRoot(n))root=true;});
          if(root||(total>=3&&posts.size===total)||(total>=$RULE_GUARD_MIN_POSTS&&posts.size*5>=total*4)){
            procOff[i]=1;nPost(nSay.paused+':-1');continue;
          }
          found.forEach(function(n){
            if(hiddenEls.has(n)||n.closest(userTextSel)||holdsMostOfMain(n))return;
            var p=procPost(n);
            if(p&&(total<3||detail===''||(detail&&isOpenedPost(p,detail))))return;
            // A post, or a wrapper of one, goes with its whole list cell, as the label scan does.
            var target=(p&&cellSel&&(n===p||n.contains(p))&&n.closest(cellSel))||n;
            if(hide(target,true)){hiddenEls.add(target);hiddenEls.add(n);}
          });
        }catch(e){}
      }
    };
    """.trimIndent()
