package org.crux.ui.screen.home

/**
 * Reads a list's selector closely enough to say what it hides and by what sign it finds it. Only for
 * deciding whether a rule may be used (see [isRefusedListRule]); the browser does the matching.
 */

private const val COMBINATORS = ">+~"
private const val NEGATION = ":not("

/** The parts of a selector list, split at the commas that stand outside brackets and quotes. */
internal fun selectorParts(selector: String): List<String> {
    val parts = ArrayList<String>()
    var from = 0
    forEachTopLevelChar(selector) { i, ch ->
        if (ch == ',') {
            parts += selector.substring(from, i).trim()
            from = i + 1
        }
    }
    parts += selector.substring(from).trim()
    return parts
}

/** The element one selector really picks: what stands after its last space, `>`, `+` or `~`. */
internal fun selectorSubject(selector: String): String {
    val trimmed = selector.trim()
    var from = 0
    forEachTopLevelChar(trimmed) { i, ch -> if (ch.isWhitespace() || ch in COMBINATORS) from = i + 1 }
    return trimmed.substring(from)
}

/** Calls [visit] for each character outside brackets, parentheses and quotes; escaped ones are skipped. */
private inline fun forEachTopLevelChar(
    text: String,
    visit: (Int, Char) -> Unit,
) {
    var depth = 0
    var quote: Char? = null
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        when {
            ch == '\\' -> i++
            quote != null -> if (ch == quote) quote = null
            ch == '"' || ch == '\'' -> quote = ch
            ch == '(' || ch == '[' -> depth++
            ch == ')' || ch == ']' -> depth--
            depth == 0 -> visit(i, ch)
        }
        i++
    }
}

private val ATTRIBUTE =
    Regex("\\[\\s*([\\w-]+)\\s*(?:[~|^$*]?=\\s*(\"(?:[^\"\\\\]|\\\\.)*\"|'(?:[^'\\\\]|\\\\.)*'|[^\\]\\s]+)\\s*[iIsS]?)?\\s*]")
private val CLASS_OR_ID = Regex("[.#]((?:\\\\.|[^\\s.#:>+~,()\\[\\]\\\\])+)")
private val CUSTOM_ELEMENT = Regex("(?<![\\w.#:-])[a-z][a-z0-9]*-[a-z0-9-]*")

/** Attributes that say nothing about what an element is, whatever they hold. */
private val UNTELLING_ATTRIBUTES =
    setOf("style", "role", "tabindex", "dir", "type", "aria-live", "aria-labelledby", "aria-hidden", "aria-modal") +
        setOf("data-visualcompletion", "data-index", "data-display-contents")

/** Attributes that sit on nearly everything a site draws, so only their value says anything. */
private val UNTELLING_WITHOUT_VALUE = setOf("data-testid", "data-test-id", "data-view-name", "data-id", "data-urn")

/** Ids of the element a site draws its whole page into, or all its dialogs. */
private val PAGE_FRAME_IDS = setOf("react-root", "layers", "root", "app")

/** A class a build tool made up: `_aa41`, `css-1dbjc4n`, `r-97e31f`, `xjbqb8w`, `rpBJOHq2PR60`. */
private val GENERATED_NAME = Regex("^(?:_.*|(?:css|r)-[a-z0-9]*|(?=.*\\d)[A-Za-z0-9]+)$")

/** A plain word, perhaps numbered (`banner2`), although it holds a digit. */
private val PLAIN_WORD = Regex("^[A-Za-z]?[a-z]{3,}\\d*$")

/** Instagram's one-property classes: an x and a few letters, not always with a digit (`xeuugli`). */
private val INSTAGRAM_ATOM = Regex("^x[a-z0-9]{5,7}$")

private fun saysSomething(
    name: String,
    site: LiveWebSite,
): Boolean =
    name.any { it.isLetter() } &&
        (!GENERATED_NAME.matches(name) || PLAIN_WORD.matches(name)) &&
        !(site == LiveWebSite.Instagram && INSTAGRAM_ATOM.matches(name))

/** [selector] without its `:not(...)` groups, whatever they hold: they say what an element is not. */
private fun withoutNegations(selector: String): String {
    val start = selector.indexOf(NEGATION).takeIf { it >= 0 } ?: return selector
    val argument = argumentAt(selector, start + NEGATION.length) ?: return selector.substring(0, start)
    return withoutNegations(selector.removeRange(start, start + NEGATION.length + argument.length + 1))
}

/**
 * True when [selector] names what it is after: a class, id, tag of the site's own, address, label or
 * test id a person can read. Without one it only describes a shape ("the div in the second div, 100%
 * wide") or a class name the site's build makes up afresh, and both may be anything next week.
 */
internal fun namesWhatItHides(
    selector: String,
    site: LiveWebSite,
): Boolean {
    val plain = withoutNegations(selector)
    val byAttribute =
        ATTRIBUTE.findAll(plain).any { match ->
            val name = match.groupValues[1].lowercase()
            val value = match.groupValues[2].trim('"', '\'')
            when (name) {
                in UNTELLING_ATTRIBUTES -> false
                "class", "id" -> value.split(' ').any { saysSomething(it, site) }
                else -> value.isNotBlank() || (name.startsWith("data-") && name !in UNTELLING_WITHOUT_VALUE)
            }
        }
    if (byAttribute) return true
    val names = ATTRIBUTE.replace(plain, "")
    return CUSTOM_ELEMENT.containsMatchIn(names) ||
        CLASS_OR_ID.findAll(names).any { it.groupValues[1] !in PAGE_FRAME_IDS && saysSomething(it.groupValues[1], site) }
}
