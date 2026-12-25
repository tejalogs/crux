package org.crux.ui.screen.home

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What happens to a link next. Brave keeps two lists, and is far more careful with the first. */
internal enum class LinkUse {
    /** It opens by itself, so a parameter the page needs must never go missing. */
    Open,

    /** The person hands it to somebody else or copies it. */
    Share,
}

/**
 * An address pattern as browser extensions write it: `*://` followed by a host and a path. A `*` as the
 * scheme means http and https, `*.x.com` means x.com and everything below it, and in the path, which
 * takes in the part after the question mark, `*` stands for anything.
 */
internal class AddressPattern private constructor(
    private val scheme: String?,
    private val host: String?,
    private val below: Boolean,
    private val path: String,
) {
    /** Built when a link of this host first turns up: most of these patterns are never needed. */
    private val pathShape by lazy { Regex(path.split('*').joinToString(".*") { Regex.escape(it) }) }

    fun matches(address: LinkAddress): Boolean =
        (scheme == null || scheme == address.scheme) &&
            (host == null || address.host == host || (below && address.host.endsWith(".$host"))) &&
            (path == ANY_PATH || pathShape.matches(address.pathAndQuery))

    companion object {
        private const val ANY_PATH = "/*"
        private val SHAPE = Regex("^(\\*|https?)://(\\*|(?:\\*\\.)?[a-z0-9.-]+)(/\\S*)$")

        /** Null for a pattern of another shape, which then matches nothing. */
        fun parse(text: String): AddressPattern? {
            val (scheme, host, path) = SHAPE.matchEntire(text)?.destructured ?: return null
            return AddressPattern(
                scheme = scheme.takeIf { it != "*" },
                host = host.removePrefix("*.").takeIf { it != "*" },
                below = host.startsWith("*."),
                path = path,
            )
        }
    }
}

/** The parts of a web address a pattern looks at, with the host in small letters. */
internal data class LinkAddress(
    val scheme: String,
    val host: String,
    val pathAndQuery: String,
)

/** Parameters to remove, by exact name, on addresses that match [include] and none of [exclude]. */
internal class LinkRule(
    private val include: List<AddressPattern>,
    private val exclude: List<AddressPattern>,
    private val params: Set<String>,
) {
    fun appliesTo(address: LinkAddress): Boolean = include.any { it.matches(address) } && exclude.none { it.matches(address) }

    operator fun contains(param: String): Boolean = param in params
}

/** Brave's two lists of tracking parameters, as tools/link-cleaning/build.py packages them. */
internal class LinkCleaningRules(
    private val opened: List<LinkRule>,
    private val shared: List<LinkRule>,
) {
    /** The rules for one address. A link that is shared loses what an opened one loses, and more. */
    fun rulesFor(
        address: LinkAddress,
        use: LinkUse,
    ): List<LinkRule> =
        when (use) {
            LinkUse.Open -> opened
            LinkUse.Share -> opened + shared
        }.filter { it.appliesTo(address) }

    companion object {
        /** No list at all: only Crux's own names apply (see [cleanOutgoingLink]). */
        val None = LinkCleaningRules(emptyList(), emptyList())

        fun parse(json: String): LinkCleaningRules {
            val root = Json.parseToJsonElement(json).jsonObject
            return LinkCleaningRules(rules(root.getValue("opened").jsonArray), rules(root.getValue("shared").jsonArray))
        }

        private fun rules(entries: JsonArray): List<LinkRule> =
            entries.map { element ->
                val entry = element.jsonObject
                val exclude = entry.texts("exclude")
                val excluded = exclude.mapNotNull(AddressPattern::parse)
                // An exception that cannot be read must not turn into a rule without exceptions.
                require(excluded.size == exclude.size) { "unreadable exception in $exclude" }
                LinkRule(entry.texts("include").mapNotNull(AddressPattern::parse), excluded, entry.texts("params").toSet())
            }

        private fun JsonObject.texts(key: String): List<String> = getValue(key).jsonArray.map { it.jsonPrimitive.content }
    }
}

/**
 * The rules shipped in the app, read once, when the first link needs them. Before [init], as in plain
 * unit tests, and if the file is ever broken, [cleanOutgoingLink] goes on with Crux's own names.
 */
internal object LinkCleaningStore {
    internal const val ASSET = "link-cleaning.json"
    private const val TAG = "LinkCleaning"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var loaded: LinkCleaningRules? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val rules: LinkCleaningRules
        get() = loaded ?: appContext?.let(::load) ?: LinkCleaningRules.None

    private fun load(context: Context): LinkCleaningRules =
        synchronized(this) {
            loaded ?: runCatching {
                context.assets.open(ASSET).bufferedReader().use { LinkCleaningRules.parse(it.readText()) }
            }.onFailure { Log.w(TAG, "the shipped link rules could not be read", it) }
                .getOrDefault(LinkCleaningRules.None)
                .also { loaded = it }
        }

    /** For tests: rules read some other way, or null to forget them. */
    internal fun set(rules: LinkCleaningRules?) {
        loaded = rules
    }
}
