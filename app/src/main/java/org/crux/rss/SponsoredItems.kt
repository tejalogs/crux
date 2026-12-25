package org.crux.rss

import java.net.URI
import java.util.Locale

/**
 * Feed posts that their own publisher marks as an advert: "[Sponsor]" in the title, a "Sponsored"
 * category, or an address under "/sponsored/". Crux only reads that label. It never judges from the
 * text, so an article about advertising stays, and so does an advert nobody marked.
 */
internal object SponsoredItems {
    /** Words that mean "this is an advert" wherever a label stands, in the languages that use them by law or habit. */
    private val LABELS =
        setOf(
            "sponsored",
            "sponsored post",
            "sponsored content",
            "sponsored article",
            "sponsored link",
            "sponsor post",
            "sponsor content",
            "advertorial",
            "paid post",
            "paid content",
            "paid program",
            "partner content",
            "partnered content",
            "branded content",
            "brand post",
            "brandpost",
            "brandvoice",
            "anzeige",
            "gesponsert",
            "gesponserter beitrag",
            "sponsorisé",
            "article sponsorisé",
            "contenu sponsorisé",
            "publirédactionnel",
            "patrocinado",
            "contenido patrocinado",
            "conteúdo patrocinado",
            "publirreportaje",
            "sponsorizzato",
            "contenuto sponsorizzato",
            "gesponsord",
        )

    /** Clear only between brackets: as "Sponsor: …" it could be somebody speaking. */
    private val BRACKET_LABELS = LABELS + "sponsor"

    /** Clear only between square brackets: "1984 (advertisement)" is an article about one. */
    private val SQUARE_LABELS = BRACKET_LABELS + setOf("advertisement", "werbung")

    private val CATEGORY_LABELS =
        BRACKET_LABELS + setOf("sponsored posts", "sponsored articles", "sponsor posts", "advertorials", "paid posts", "brand posts")

    private val ADDRESS_PARTS =
        CATEGORY_LABELS.map { it.replace(' ', '-') }.toSet() + setOf("brand-stories", "brandstories", "brandhub", "partnercontent", "paidcontent")

    private val BRACKETED_AT_START = Regex("""^\s*([\[(【])\s*([^\[\]()【】]{2,40}?)\s*[\])】]""")
    private val BRACKETED_AT_END = Regex("""([\[(【])\s*([^\[\]()【】]{2,40}?)\s*[\])】]\s*$""")
    private val BEFORE_SEPARATOR = Regex("""^\s*([^:|–—-]{2,40}?)(?:\s*[:|]|\s+[–—-])\s+\S""")

    fun isSponsored(
        title: String,
        link: String,
        categories: List<String> = emptyList(),
    ): Boolean = titleSaysSo(title) || categories.any { it.asLabel().replace('-', ' ') in CATEGORY_LABELS } || addressSaysSo(link)

    fun withoutSponsored(articles: List<ParsedArticle>): List<ParsedArticle> =
        articles.filterNot { isSponsored(it.title, it.link, it.categories) }

    private fun titleSaysSo(title: String): Boolean =
        bracketSaysSo(BRACKETED_AT_START.find(title)) ||
            bracketSaysSo(BRACKETED_AT_END.find(title)) ||
            BEFORE_SEPARATOR.find(title)?.let { it.groupValues[1].asLabel() in LABELS } == true

    private fun bracketSaysSo(match: MatchResult?): Boolean {
        val (bracket, words) = match?.destructured ?: return false
        val label = words.asLabel()
        return when (bracket) {
            "(" -> label in BRACKET_LABELS

            "[" -> label in SQUARE_LABELS

            // The Japanese form; "PR" between other brackets is a pull request.
            else -> label == "pr" || label in SQUARE_LABELS
        }
    }

    private fun addressSaysSo(link: String): Boolean {
        val path = runCatching { URI(link.trim()).path }.getOrNull() ?: return false
        return path.split('/').any { it.lowercase(Locale.ROOT) in ADDRESS_PARTS }
    }

    private fun String.asLabel(): String = trim().lowercase(Locale.ROOT)
}
