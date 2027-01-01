package org.crux.rss

/**
 * What kind of piece a title announces, and how much of its score that leaves in the Digest. The list of all
 * stories shows everything, because a rule about words will sometimes be wrong.
 *
 * @param fillsShortDays the piece may still come when a day has hardly any articles and its whole text is there
 *   to read. For someone who follows only round-ups, those are the reading.
 */
internal enum class ArticleType(
    val factor: Double,
    val fillsShortDays: Boolean = false,
) {
    ARTICLE(1.0),
    LIST_OR_REVIEW(0.6, fillsShortDays = true),
    ROUND_UP_OR_AUDIO(0.4, fillsShortDays = true),

    /** Too little is left for a place in the Digest, on any day. */
    SHOPPING(0.15),

    /** Open threads, job posts, lists of security updates: nothing to read, so never in the Digest. */
    NOT_A_STORY(0.0),
}

/** The kind of piece, from its title and address. English titles only; anything unclear is an article. */
internal fun articleTypeOf(
    title: String,
    link: String,
): ArticleType {
    val plain = title.replace('\u2019', '\'').replace(SPACES, " ").trim().lowercase()
    val path = link.substringAfter("://").substringAfter('/', "").substringBefore('?').lowercase()
    return when {
        NOT_A_STORY.any { it.containsMatchIn(plain) } -> ArticleType.NOT_A_STORY
        SHOPPING.any { it.containsMatchIn(plain) } || SHOPPING_PATH.containsMatchIn("/$path") -> ArticleType.SHOPPING
        isBuyingGuide(plain) -> ArticleType.SHOPPING
        ROUND_UP.any { it.containsMatchIn(plain) } || AUDIO_PATH.containsMatchIn("/$path") -> ArticleType.ROUND_UP_OR_AUDIO
        LISTS.any { it.containsMatchIn(plain) } || isProductReview(plain) -> ArticleType.LIST_OR_REVIEW
        else -> ArticleType.ARTICLE
    }
}

private val SPACES = Regex("\\s+")

private val NOT_A_STORY =
    listOf(
        Regex("\\bopen thread\\b|\\b(daily|weekly|monthly|weekend) (discussion|chat|thread)\\b"),
        Regex("^what are you (working on|reading|doing|building|playing)\\b.*\\b(week|weekend|month|today)\\b"),
        Regex("^friday squid blogging\\b"),
        Regex("\\bwho is hiring\\b|\\bwho wants to be hired\\b|\\bseeking freelancer\\b"),
        Regex("^(we're|we are|now) hiring\\b|\\(yc \\w+\\) (is|are) hiring\\b"),
        Regex("^(we're|we are) looking for (an? )?(new )?(\\w+ )?(editors?|writers?|engineers?|interns?|developers?|contributors?)$"),
        Regex("^(\\w+ )?security updates (for|:)|^stable kernel updates?\\b"),
        Regex("^upcoming (speaking engagements|events|talks)\\b"),
    )

private val SHOPPING =
    listOf(
        Regex("\\bdeals? of the (day|week)\\b|\\b(best|top|early|today's) (\\S+ ){0,4}deals\\b|\\bdeals on\\b"),
        Regex("\\bcoupons?\\b|\\b(promo|discount|voucher) codes?\\b"),
        Regex("\\bgift guide\\b|\\b(best|great) gifts\\b|\\bgift ideas\\b|\\bgifts for (your|the|every|people|him|her|dads?|moms?)\\b"),
        Regex("\\b(black friday|cyber monday|prime day)\\b.*\\b(deals?|sales?|discounts?|off|savings)\\b"),
        Regex("\\b\\d{1,2}% off\\b|\\bsave (up to )?[$\u00a3\u20ac]\\d|[$\u00a3\u20ac]\\d+ off\\b|\\b(record[- ]low|lowest)[- ]price\\b"),
        Regex("^the best \\S+( \\S+){0,4} (you can buy|to buy)\\b|\\bbuying guide\\b"),
    )

private val SHOPPING_PATH = Regex("/(deals?|coupons?|gift-guides?|buying-guides?)/")

/** "Best standing desks (2026)" is a shop window; "The best essays of 2026" is a list of things to read. */
private val BEST_OF_YEAR = Regex("^(the )?(\\d+ )?(very )?best\\b.*\\b20\\d\\d\\b")
private val WORTH_READING_ABOUT =
    Regex("\\b(books?|essays?|stories|reads|reading|writing|journalism|articles?|films?|movies?|albums?|music|art|photos?|photography|science|papers?)\\b")

private fun isBuyingGuide(title: String): Boolean = BEST_OF_YEAR.containsMatchIn(title) && !WORTH_READING_ABOUT.containsMatchIn(title)

private val ROUND_UP =
    listOf(
        Regex("^podcast\\b|\\bpodcast(:| episode|\$)|[\\[(](podcast|audio|video|webinar)[\\])]"),
        Regex("\\bepisode #?\\d+|\\bep\\.? ?#?\\d+\\b|\\bsession #?\\d+\\b"),
        Regex("^transcript\\b|\\btranscript(:|\$)|\\(transcript\\)|\\bfull transcript\\b"),
        Regex("\\b(daily|weekly|monthly) (round-?up|links|digest|recap|newsletter|update|review)\\b|\\b(news|link) round-?up\\b|\\bround-?up:"),
        Regex("^\\W?(ainews|links for|links from|this week in|the week in|last week in)\\b|\\b(week|month) in review\\b|\\byear in review\$"),
        Regex("\\b(newsletter|issue) #?\\d+\$|^(monday|tuesday|wednesday|thursday|friday|saturday|sunday|weekend) (links|reads|reading)\\b"),
    )

private val AUDIO_PATH = Regex("/([a-z0-9-]*podcasts?|episodes?|webinars?)/")

private const val LISTED = "ways|things|tips|reasons|tricks|mistakes|lessons|facts|tools|apps|gadgets|products|signs|steps|habits|rules|hacks|quotes|questions"

private val LISTS =
    listOf(
        Regex("^(the )?(top |our )?\\d{1,3} (\\S+ ){0,3}($LISTED)\\b"),
        Regex("^(three|four|five|six|seven|eight|nine|ten|twelve) (\\S+ ){0,3}($LISTED)\\b"),
        Regex("\\btop \\d{1,3}\\b"),
        Regex("\\b(top|best|favou?rite)\\b.*\\bof (the year|20\\d\\d)\\b|\\bthe year's (top|best)\\b"),
        Regex("^new (\\w+ )?release:"),
    )

/** "Acme X200 review" and "Acme X200 review: loud". A review of a book, a film or an idea is an article. */
private val REVIEW = Regex("^.+\\breview(:|\$)")
private val REVIEW_OF_IDEAS = Regex("\\b(year in|books?|films?|movie|peer|literature|exhibition|album|theatre|theater|under|judicial|law|code|your) review\\b")

private fun isProductReview(title: String): Boolean = REVIEW.containsMatchIn(title) && !REVIEW_OF_IDEAS.containsMatchIn(title)
