package org.crux.data.ai.scribe

/** A figure as the sentence writes it: "more than" + "$2.5 billion" + "a year". Only [core] is drawn large. */
public data class SlideFigure(
    /** Words that limit the number, such as "about" or "up to". Leaving them out would change the claim. */
    val lead: String,
    /** The number with its sign, scale word and short unit. */
    val core: String,
    /** A longer unit or a rate, such as "people" or "per month". */
    val tail: String,
)

/**
 * Finds the one figure a sentence is about, whole: "$2.5 billion" never becomes "$2.5".
 *
 * A wrong large number is worse than none, so every doubt ends in null: two figures, a number whose
 * unit is not known here, an age, a ranking, a version. The slide then shows the plain sentence.
 */
public object SlideFigures {
    private const val MAX_WORDS_AROUND = 18
    private const val LETTERS_PER_WORD_WITHOUT_SPACES = 3
    private const val LONGEST_CORE_WITH_UNIT = 10

    private const val WORD_ENDS = """(?![\p{L}\p{M}])"""
    private const val GAP = """[ \u00A0\u202F]?"""

    private const val NUMBER = """\p{Nd}{1,3}(?:[.,'’\u00A0\u202F]\p{Nd}{3})+(?:[.,]\p{Nd}+)?|\p{Nd}+(?:[.,]\p{Nd}+)?"""

    private const val LEAD =
        """(?:no (?:more|less|fewer) than|(?:more|less|fewer|greater|higher|lower) than|as (?:many|much|little|few) as|""" +
            """(?:well |just |slightly )?(?:over|under|above|below)|at (?:least|most)|up to|close to|about|around|roughly|""" +
            """approximately|nearly|almost|an estimated|estimated|only|just|""" +
            """mehr als|weniger als|bis zu|mindestens|höchstens|rund|etwa|fast|knapp|über|unter|""" +
            """plus de|moins de|près de|environ|jusqu['’]à|más de|menos de|cerca de|casi|hasta|""" +
            """लगभग|करीब)[ \u00A0]|[~≈約]"""

    private const val CURRENCY = """(?:US|A|C|NZ|HK|S)?\$|[€£¥₹₩₽₺₫₪₦]|(?:USD|EUR|GBP|INR|CHF|Rs\.?)(?=[ \u00A0\p{Nd}])"""

    private const val SCALE =
        """(?:hundred|thousand|million|billion|trillion|lakh crore|lakh|crore|Tausend|Millionen|Million|Milliarden|Milliarde|""" +
            """Billionen|Mio\.?|Mrd\.?|mille|millions|milliards?|mil millones|millones|लाख करोड़|लाख|करोड़|करोड़|हज़ार|हज़ार|हजार)""" +
            WORD_ENDS + """|[千万億兆]+"""

    /** Only beside a currency sign: "5 m" alone may be five metres. */
    private const val SHORT_SCALE = """(?:k|mn|m|bn|b|tn|t)""" + WORD_ENDS

    private const val PERCENT =
        """[%％]|(?:percentage points?|percent|per cent|Prozentpunkte?|Prozent|pour cent|por ciento|por cento|""" +
            """प्रतिशत|फ़ीसदी|फीसदी)""" + WORD_ENDS + """|パーセント"""

    private const val TIME =
        """(?:hours?|minutes?|seconds?|days?|weeks?|months?|years?|Stunden|Minuten|Tagen?|Wochen|Monaten?|Jahren?|""" +
            """heures|jours|semaines|mois|horas|días|semanas|meses|años|घंटे|दिन|साल)""" + WORD_ENDS

    private const val THING =
        """(?:people|men|women|children|users|readers|euros?|dollars?|pounds?|rupees|yen|yuan|francs?|US-Dollar|""" +
            """kilometres?|kilometers?|km|metres?|meters?|miles?|kilograms?|kilos?|kg|tonnes?|tons?|litres?|liters?|""" +
            """degrees?|times|Menschen|Kilometer|Tonnen|personnes|personas|लोग|रुपये)""" + WORD_ENDS +
            """|°[CF]|[x×]""" + WORD_ENDS + """|人|円|ドル|ユーロ"""

    private const val TAIL =
        """ (?:or (?:more|less|fewer|higher|lower)|as (?:many|much|likely|high|large|long)|less|fewer|more|higher|lower|faster|slower|""" +
            """cheaper|(?:per|a|an|each|every|pro|par|por|al) """ +
            """(?:hour|day|week|month|year|person|user|household|""" +
            """Stunde|Tag|Woche|Monat|Jahr|Person|heure|jour|semaine|mois|an|mes|año|día))""" +
            WORD_ENDS

    private const val LEAD_AT = 1
    private const val CURRENCY_AT = 2
    private const val NUMBER_AT = 3
    private const val MONEY_SCALE_AT = 4
    private const val PLAIN_NUMBER_AT = 5
    private const val PLAIN_SCALE_AT = 6
    private const val PERCENT_AT = 7
    private const val TIME_AT = 8
    private const val THING_AT = 9
    private const val TAIL_AT = 10

    private val figure =
        Regex(
            "($LEAD)?" +
                "(?:($CURRENCY)$GAP($NUMBER)\\+?(?:$GAP($SCALE|$SHORT_SCALE))?" +
                "|($NUMBER)\\+?(?:$GAP($SCALE))?$GAP(?:($PERCENT)|($TIME)|($THING)))" +
                "($TAIL)?",
            RegexOption.IGNORE_CASE,
        )

    private const val MONTH =
        """(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec|Mär|Mai|Okt|Dez)\p{L}*\.?"""

    /** Years and dates say when, not how much. They may stand beside a figure without being one. */
    private val whenItWas =
        Regex(
            """$MONTH \p{Nd}{1,2}(?:st|nd|rd|th)?(?!\p{Nd})|(?<!\p{Nd})\p{Nd}{1,2}(?:st|nd|rd|th|\.)? $MONTH""" +
                """|(?<![\p{Nd}.,])(?:1[7-9]|20)\p{Nd}\p{Nd}(?:s$WORD_ENDS)?(?![\p{Nd}]|[.,]\p{Nd})""",
        )

    /** A number right after one of these is a place in a list, a name, an age, or half of a comparison. */
    private val spoilersBefore =
        setOf(
            "top", "no", "no.", "number", "rank", "ranked", "version", "chapter", "page", "step", "level", "aged", "age",
            "not", "never", "hardly", "without", "minus", "between", "from", "von", "nicht", "pas", "cada",
        )

    /** "In 10 years" and "the last 5 days" are moments, not amounts. */
    private val momentsBefore =
        setOf("in", "within", "after", "last", "past", "next", "every", "first", "final", "nach", "seit", "vor", "dans", "hace")
    private val momentsAfter =
        setOf("ago", "old", "later", "earlier", "before", "after", "since", "from", "alt", "später", "plus")

    private const val NUMBER_WORD =
        """(?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty|thirty|forty|fifty|sixty|seventy|""" +
            """eighty|ninety|hundred|thousand)"""

    /** "One in 10 people", "nine out of 10 people" and "five to 10 percent": the digits are only half of it. */
    private val halfOfAPairBefore =
        Regex(
            """(?<![\p{L}\p{M}])$NUMBER_WORD(?: \p{L}+)?,? (?:in|out of|of|to|or|and)""" +
                """(?: (?:every|each|the|its|their|those|these))? $""",
            RegexOption.IGNORE_CASE,
        )

    /** "Half of the 2,000 people": the sentence is about a part, and the digits give the whole. */
    private val shareBefore =
        Regex(
            """(?<![\p{L}\p{M}])(?:hal(?:f|ves)|thirds?|quarters?|fifths?|sixths?|sevenths?|eighths?|ninths?|tenths?|most|many|few|some|none|""" +
                """dozens|hundreds|majority|minority|percent|per cent) (?:of|to|or|and)(?: (?:the|its|their|those|these|all))? $""",
            RegexOption.IGNORE_CASE,
        )

    /** "10 percent to fifteen percent" */
    private val halfOfAPairAfter = Regex("""^,? (?:out of|to|or) $NUMBER_WORD$WORD_ENDS""", RegexOption.IGNORE_CASE)

    /** After a bare "$5" any other word may be a scale this list does not know, such as "mld". */
    private val safeAfterMoney =
        setOf(
            "to", "in", "for", "of", "on", "at", "by", "from", "and", "or", "but", "as", "with", "this", "that", "per", "each",
            "when", "while", "after", "before", "because", "if", "is", "was", "were", "are", "has", "have", "had", "will", "would",
            "last", "next", "every", "through", "during", "over", "since", "until", "than", "into", "and,", "which", "who",
        )

    /** The one figure of [sentence], exactly as written there, or null. */
    public fun find(sentence: String): String? {
        val match = figure.findAll(sentence).singleOrNull { it.value.any(Char::isDigit) } ?: return null
        val rest = sentence.replaceRange(match.range, " ").replace(whenItWas, " ")
        val isTheOnlyOne = rest.none(Char::isDigit)
        return match.value
            .trim()
            .takeIf { isTheOnlyOne && standsAlone(sentence, match) && isAnAmount(sentence, match) && isShortEnough(rest) }
    }

    /** Takes [written] apart for drawing. Words this does not know, such as the person's own, stay together in the core. */
    public fun parts(written: String): SlideFigure {
        val whole = written.trim()
        val match = figure.matchEntire(whole) ?: return SlideFigure("", whole, "")
        val lead = match.groupValues[LEAD_AT]
        val tail = match.groupValues[TAIL_AT]
        val middle = whole.substring(lead.length, whole.length - tail.length).trim()
        val unit = longUnit(match, middle)
        return SlideFigure(
            lead = lead.trim(),
            core = middle.dropLast(unit.length).trim(),
            tail = "$unit$tail".trim(),
        )
    }

    /** A long unit goes under the number so that the number itself can stay large. */
    private fun longUnit(
        match: MatchResult,
        middle: String,
    ): String {
        val unit = listOf(PERCENT_AT, TIME_AT, THING_AT).map { match.groupValues[it] }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val isApart = middle.dropLast(unit.length).lastOrNull()?.isWhitespace() == true
        return unit.takeIf { isApart && middle.length > LONGEST_CORE_WITH_UNIT }.orEmpty()
    }

    /** False for a piece of something longer: "COVID-19", "2.5.1", "25-year-old", "24/7". */
    private fun standsAlone(
        sentence: String,
        match: MatchResult,
    ): Boolean {
        val before = sentence.getOrNull(match.range.first - 1)
        val after = sentence.drop(match.range.last + 1)
        val startsClean = before == null || before.isWrittenWithoutSpaces() || !(before.isLetterOrDigit() || before in "#/-–−.,:'’$")
        val endsClean =
            after.isEmpty() ||
                after[0].isWrittenWithoutSpaces() ||
                !(after[0].isLetterOrDigit() || after[0] in "/-–−$" || (after.length > 1 && after[0] in ".,:" && after[1].isDigit()))
        return startsClean && endsClean
    }

    private fun isAnAmount(
        sentence: String,
        match: MatchResult,
    ): Boolean {
        val before = sentence.take(match.range.first).words().takeLast(2)
        val next = sentence.drop(match.range.last + 1).nextWord()
        val groups = match.groupValues
        val isTime = groups[TIME_AT].isNotEmpty()
        val isBareMoney = groups[CURRENCY_AT].isNotEmpty() && groups[MONEY_SCALE_AT].isEmpty() && groups[TAIL_AT].isEmpty()
        val isAllOfIt = groups[PERCENT_AT].isNotEmpty() && groups[PLAIN_NUMBER_AT] == "100"
        return when {
            isPartOfAPair(sentence, match) -> false
            before.any { it in spoilersBefore || it.endsWith("n't") || it.endsWith("n’t") } -> false
            isTime && (before.lastOrNull() in momentsBefore || next in momentsAfter) -> false
            isBareMoney && next.isNotEmpty() && next !in safeAfterMoney -> false
            // "100% sure" is a way of speaking.
            isAllOfIt -> false
            else -> true
        }
    }

    /** The other half is written as a word, so looking for a second number in digits does not find it. */
    private fun isPartOfAPair(
        sentence: String,
        match: MatchResult,
    ): Boolean {
        val before = sentence.take(match.range.first).replace('\u00A0', ' ').trimEnd() + " "
        return halfOfAPairBefore.containsMatchIn(before) ||
            shareBefore.containsMatchIn(before) ||
            halfOfAPairAfter.containsMatchIn(sentence.drop(match.range.last + 1))
    }

    private fun isShortEnough(rest: String): Boolean {
        val withoutSpaces = rest.count { it.isWrittenWithoutSpaces() }
        return rest.words().size + withoutSpaces / LETTERS_PER_WORD_WITHOUT_SPACES <= MAX_WORDS_AROUND
    }

    private fun String.words(): List<String> = lowercase().split(Regex("""\s+""")).filter { word -> word.any(Char::isLetterOrDigit) }

    /** The word straight after a figure; empty when a comma, a full stop or the end comes first. */
    private fun String.nextWord(): String =
        if (firstOrNull()?.isWhitespace() == true) trimStart().takeWhile { it.isLetter() }.lowercase() else ""
}

/** Japanese and Chinese letters: words there follow each other without a space. */
internal fun Char.isWrittenWithoutSpaces(): Boolean = this in '\u3040'..'\u30FF' || this in '\u3400'..'\u9FFF'
