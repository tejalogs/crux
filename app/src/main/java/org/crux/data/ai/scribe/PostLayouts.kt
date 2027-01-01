package org.crux.data.ai.scribe

private val EmailWithName = Regex("^\\S+@\\S+\\s*\\(([^)]+)\\)$")
private val HostOfUrl = Regex("^[a-z][a-z0-9+.-]*://(?:[^/@\\s]*@)?(?:www\\.)?([^/:?#\\s]+)", RegexOption.IGNORE_CASE)
private val EmailInside = Regex("\\S@\\S+\\.\\S")
private val SocialHost = Regex("(?:^|\\.)(?:reddit\\.com|redd\\.it|x\\.com|twitter\\.com|bsky\\.app|threads\\.(?:net|com)|" +
    "tumblr\\.com)$", RegexOption.IGNORE_CASE)
private val NobodysName = setOf("admin", "administrator", "editor", "editors", "staff", "webmaster", "unknown", "author", "guest")
private const val LONGEST_AUTHOR = 60

/** What to call the place it came from: its name, else its address. */
internal fun siteLabel(source: PostSource): String =
    ArticleBlocks.tidy(source.siteName).ifEmpty { HostOfUrl.find(source.url.trim())?.groupValues?.get(1).orEmpty() }

/** Who wrote it, when the source gives a person's name. */
internal fun personName(source: PostSource): String {
    val given = ArticleBlocks.tidy(source.author)
    val name = (EmailWithName.find(given)?.groupValues?.get(1) ?: given).removePrefix("By ").removePrefix("by ").trim()
    // "Rosa @ Bike Lab" and "@rosa@social.example" are names people go by; an address is not.
    val isAddress = !name.startsWith('@') && EmailInside.containsMatchIn(name)
    val isUsable =
        name.isNotEmpty() && name.length <= LONGEST_AUTHOR && !isAddress && "://" !in name &&
            name.lowercase() !in NobodysName && isWholeName(name, source)
    return if (isUsable) name else ""
}

/**
 * On a social site an account name is how the writer is known. An article's one-word author is nearly
 * always an account on its site ("craig"), unless the site or the writer uses it as a name.
 */
private fun isWholeName(
    name: String,
    source: PostSource,
): Boolean {
    val hasNoCapitals = name.any { it.isLetter() && !it.isLowerCase() && !it.isUpperCase() }
    if (isFromSocialSite(source) || ' ' in name || hasNoCapitals) return true
    if (name.firstOrNull()?.isUpperCase() != true) return false
    val signs = Regex("\\b(?:[Bb]y|I[’']m|I am|[Mm]y name is) ${Regex.escape(name)}(?![\\p{L}\\p{N}]| \\p{Lu})")
    return siteLabel(source).contains(name, ignoreCase = true) || signs.containsMatchIn(source.text)
}

/** Most posts have no title; a Reddit post has one, and is told by its address. */
private fun isFromSocialSite(source: PostSource): Boolean =
    source.title.isBlank() || SocialHost.containsMatchIn(HostOfUrl.find(source.url.trim())?.groupValues?.get(1).orEmpty())

/** The author to name beside the site; empty when the site's own name already says it. */
internal fun authorName(source: PostSource): String =
    personName(source).takeUnless { siteLabel(source).contains(it, ignoreCase = true) }.orEmpty()

/**
 * The shapes a post can take, the fullest first; the writer takes the first that fits. Each names
 * the source and ends in the link, and copied words are in quotation marks or under "Key lines".
 */
internal class PostLayouts(
    private val brief: PostBrief,
) {
    private val main: KeyPoint? = brief.mainPoint ?: brief.points.firstOrNull()
    private val title = ArticleBlocks.tidy(brief.source.title)
    private val site = siteLabel(brief.source)
    private val author = authorName(brief.source)
    private val isSocialPost = title.isEmpty() && author.isNotEmpty()
    private val link = brief.source.url.trim()
    private val authorAndSite = listOf(author, site).filter { it.isNotEmpty() }.joinToString(", ")

    /** With the author, and without for when there is no room. The site is never left out. */
    private val credits = listOf(authorAndSite, site.ifEmpty { author }).distinct()

    /** The other points, those about the title and the main point first. */
    private val others: List<KeyPoint> =
        contentWords(title + " " + main?.sentence.orEmpty()).toSet().let { subject ->
            (brief.points - setOfNotNull(main)).sortedByDescending { contentWords(it.sentence).toSet().intersect(subject).size }
        }

    private val titleAndSite = listOf(if (title.isEmpty()) "" else "“${nested(title)}”", site).filter { it.isNotEmpty() }.joinToString(", ")

    /** "“Title” by Author, Site", as much of it as is known. */
    private val fullCredit =
        when {
            title.isEmpty() -> authorAndSite
            author.isEmpty() -> titleAndSite
            else -> "“${nested(title)}” by $authorAndSite"
        }

    fun shapes(
        kind: PostKind,
        length: PostLength,
    ): Sequence<String> {
        val chosen =
            when {
                kind == PostKind.KeyPoints && brief.points.size >= 2 -> if (length == PostLength.Short) shortPoints() else longPoints()
                // With no line of the page's own, somebody's words still say more than a bare title.
                brief.quote != null && (kind == PostKind.Quote || main == null) ->
                    if (length == PostLength.Short) shortQuote(brief.quote) else longQuote(brief.quote)
                else -> emptySequence()
            }
        val idea = if (length == PostLength.Short) shortIdea() else longIdea()
        return chosen + idea + sourceOnly()
    }

    // --- Key points ---

    private fun shortPoints(): Sequence<String> =
        sequence {
            val main = main ?: return@sequence
            val all = brief.points
            // Reworded lines are short enough for three; the article's own rarely leave room for more than two.
            val threes = if (all.none { it.isVerbatim }) others.flatMap { a -> others.map { b -> listOf(main, a, b) } } else emptyList()
            val twos = others.map { listOf(main, it) }
            val withoutMain = others.flatMapIndexed { at, one -> others.drop(at + 1).map { listOf(one, it) } }
            for (lines in threes.filter { it.toSet().size == 3 } + twos + withoutMain) {
                val inOrder = all.filter { it in lines }
                for (credit in credits) yield(parts(heading(inOrder, credit), body(inOrder), link))
            }
        }

    private fun longPoints(): Sequence<String> =
        generateSequence(brief.points) { points -> (points - others.last { it in points }).takeIf { it.size >= 2 } }
            .map { points ->
                parts(title, heading(points, credits.first()), body(points), if (link.isEmpty()) "" else "Full article: $link")
            }

    /** "Key points" only for reworded lines: the article's own words are called lines. */
    private fun heading(
        points: List<KeyPoint>,
        credit: String,
    ): String {
        if (isSocialPost) return "From $credit:"
        val what = if (points.all { it.isVerbatim }) "Key lines" else "Key points"
        return if (credit.isEmpty()) "$what:" else "$what from $credit:"
    }

    /** What a person posted reads as speech, so it is quoted line by line instead of listed. */
    private fun body(points: List<KeyPoint>): String =
        if (isSocialPost) points.joinToString("\n\n", transform = ::idea) else bullets(points)

    private fun bullets(points: List<KeyPoint>): String {
        val areAllVerbatim = points.all { it.isVerbatim }
        return points.joinToString("\n") { "- " + if (it.isVerbatim && !areAllVerbatim) quoted(it.sentence) else it.shown }
    }

    // --- One idea ---

    private fun shortIdea(): Sequence<String> =
        sequence {
            val main = main ?: return@sequence
            for (point in listOf(main) + others) {
                for (credit in credits) {
                    // One line out of a small text says little without its title.
                    if (brief.points.size == 1 && title.isNotEmpty()) yield(parts(title, idea(point), fromSource(credit)))
                    yield(parts(idea(point), fromSource(credit)))
                }
            }
        }

    private fun longIdea(): Sequence<String> =
        sequence {
            val main = main ?: return@sequence
            val support = others.firstOrNull { Support.containsMatchIn(it.sentence) } ?: others.firstOrNull()
            val caveat = (others - setOfNotNull(support)).firstOrNull { Caveat.containsMatchIn(it.sentence) }
            val ideas = listOfNotNull(main, support, caveat).map(::idea)
            yield(parts(*ideas.toTypedArray(), "From $fullCredit", link))
        }

    private fun idea(point: KeyPoint): String = if (point.isVerbatim) quoted(point.sentence) else point.shown

    private fun fromSource(credit: String): String = lines(if (credit.isEmpty()) "" else "From $credit", link)

    // --- Quote ---

    private fun shortQuote(quote: PostQuote): Sequence<String> =
        sequence {
            for (name in listOf(speakerLine(quote), if (site.isEmpty()) "" else "Quoted in $site").distinct()) {
                yield(parts(quoted(quote.text), lines(name, link)))
            }
        }

    private fun longQuote(quote: PostQuote): Sequence<String> =
        sequence {
            if (quote.speaker.isEmpty()) {
                // With the author's name below it, the quotation would read as the author's.
                yield(parts(quoted(quote.text), "Quoted in " + titleAndSite.ifEmpty { author }, link))
                return@sequence
            }
            val context = main?.takeIf { fitsBeside(quote, it) }
            val writer = author.ifEmpty { site }
            // The credit below already names the author.
            val speaker = if (quote.speaker == personName(brief.source)) "" else quote.speaker
            if (context != null && writer.isNotEmpty()) {
                val said = if (context.isVerbatim) "$writer writes: ${quoted(context.sentence)}" else context.shown
                yield(parts(quoted(quote.text), speaker, said, "From $fullCredit", link))
            }
            yield(parts(quoted(quote.text), speaker, "From $fullCredit", link))
        }

    /** The article's own line helps only when somebody else is quoted, and only within the copy limit. */
    private fun fitsBeside(
        quote: PostQuote,
        point: KeyPoint,
    ): Boolean =
        quote.speaker != personName(brief.source) && quote.text !in point.sentence && point.sentence !in quote.text &&
            wordCount(quote.text) + wordCount(point.sentence) <= brief.copiedWordLimit

    private fun speakerLine(quote: PostQuote): String =
        when {
            quote.speaker.isEmpty() -> if (site.isEmpty()) "" else "Quoted in $site"
            site.isEmpty() -> quote.speaker
            quote.speaker == personName(brief.source) -> credits.first()
            else -> "${quote.speaker}, in $site"
        }

    // --- Shared ---

    /** Always possible and always honest: what it is, where it is from, where to read it. */
    private fun sourceOnly(): Sequence<String> =
        (credits.map { parts(title, lines(it, link)) } + lines(credits.last(), link)).asSequence()

    private fun parts(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString("\n\n")

    private fun lines(vararg lines: String): String = lines.filter { it.isNotBlank() }.joinToString("\n")

    private companion object {
        val Support = Regex("\\p{Nd}|\\b(?:because|since|due to|led to|caused?|so that|means)\\b", RegexOption.IGNORE_CASE)
        val Caveat =
            Regex(
                "\\b(?:but|however|although|though|yet|may|might|not|unclear|unless|limited|despite|only|except)\\b",
                RegexOption.IGNORE_CASE,
            )
    }
}

/** [text] in quotation marks; marks already inside become single ones, as print does. */
internal fun quoted(text: String): String {
    val inner = text.removeSurrounding("“", "”").takeIf { it.length < text.length && '“' !in it && '”' !in it } ?: text
    return "“${nested(inner)}”"
}

private fun nested(text: String): String {
    // German closes „ with “, and some languages open with » what others close with it.
    val german = GermanQuotation.replace(text) { "‘${it.groupValues[1]}’" }
    val curly = german.replace('“', '‘').replace('”', '’')
    var isOpen = false
    return curly
        .map { char ->
            if (char != '"' && char != '«' && char != '»') return@map char
            isOpen = !isOpen
            if (isOpen) '‘' else '’'
        }.joinToString("")
}

private val GermanQuotation = Regex("„([^„“”]*)[“”]")
