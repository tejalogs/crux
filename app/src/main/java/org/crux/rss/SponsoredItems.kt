package org.crux.rss

import java.net.URI
import java.util.Locale

/**
 * Feed posts that their own publisher marks as an advert: "[Sponsor]" in the title, a "Sponsored"
 * category, or an address under "/sponsored/". Crux only reads that label. It never judges from the
 * text, so an article about advertising stays, and so does an advert nobody marked. Where a label could
 * just as well be the subject of an article, the article stays.
 */
internal object SponsoredItems {
    /** Whole phrases that name an advert. Clear even before a colon, where one word may start a headline ("Anzeige: Mann nach Streit ..."). */
    private val PHRASES =
        setOf(
            "sponsored post",
            "sponsored content",
            "sponsored article",
            "sponsored link",
            "sponsor post",
            "sponsor content",
            "partner content",
            "partnered content",
            "brandpost",
            "brandvoice",
            "gesponserter beitrag",
            "article sponsorisé",
            "contenu sponsorisé",
            "contenido patrocinado",
            "conteúdo patrocinado",
            "contenuto sponsorizzato",
        )

    /** Said of one post, never of a subject. What an article can be about ("sponsor", "Anzeige", "advertorial") is not here. */
    private val MARKS = PHRASES + setOf("sponsored", "gesponsert", "sponsorisé", "patrocinado", "sponsorizzato", "gesponsord")

    /** Clear between brackets in front of the title. Behind it, "(Sponsor)" may say what the article is about. */
    private val BRACKET_LABELS =
        MARKS +
            setOf(
                "sponsor", "advertorial", "paid post", "paid content", "paid program", "branded content", "brand post",
                "anzeige", "publirédactionnel", "publirreportaje",
            )

    /** Clear only between square brackets: "1984 (advertisement)" is an article about one. */
    private val SQUARE_LABELS =
        BRACKET_LABELS + setOf("advertisement", "werbung", "реклама", "広告", "广告", "廣告", "赞助", "贊助", "광고")

    private val CATEGORY_LABELS = MARKS + setOf("sponsored posts", "sponsored articles", "sponsor posts")

    private val ADDRESS_PARTS =
        CATEGORY_LABELS.map { it.replace(' ', '-') }.toSet() + setOf("brand-stories", "brandstories", "brandhub", "partnercontent")

    /** A small letter (or a Japanese or Korean "of") behind the bracket goes on with a sentence: "[Werbung] im Radio". */
    private val BRACKETED_AT_START = Regex("""^\s*([\[(【])\s*([^\[\]()【】]{2,40}?)\s*[\])】](?!\s*[\p{Ll}の의])""")
    private val BRACKETED_AT_END = Regex("""([\[(【])\s*([^\[\]()【】]{2,40}?)\s*[\])】]\s*$""")
    private val BEFORE_SEPARATOR = Regex("""^\s*([^:|–—-]{2,40}?)(?:\s*[:|]|\s+[–—-])\s+\S""")

    fun isSponsored(
        title: String,
        link: String,
        categories: List<String> = emptyList(),
    ): Boolean = titleSaysSo(title) || categories.any { it.asLabel().replace('-', ' ') in CATEGORY_LABELS } || addressSaysSo(link)

    fun isSponsored(article: ParsedArticle): Boolean = isSponsored(article.title, article.link, article.categories)

    private fun titleSaysSo(title: String): Boolean =
        bracketSaysSo(BRACKETED_AT_START.find(title), inRoundOnes = BRACKET_LABELS) ||
            bracketSaysSo(BRACKETED_AT_END.find(title), inRoundOnes = MARKS) ||
            BEFORE_SEPARATOR.find(title)?.let { it.groupValues[1].asLabel() in PHRASES } == true

    private fun bracketSaysSo(
        match: MatchResult?,
        inRoundOnes: Set<String>,
    ): Boolean {
        val (bracket, words) = match?.destructured ?: return false
        val label = words.asLabel()
        return when (bracket) {
            "(" -> label in inRoundOnes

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
