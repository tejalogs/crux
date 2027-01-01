package org.crux.data.ai.scribe

/** Lines a page adds around an article: they are not what the article says, so no post repeats them. */
internal object Boilerplate {
    private const val SHORT_LINE = 200
    private const val HEADING_LENGTH = 60

    /** Before this block a heading such as "Notes" is a part of the article, not its end. */
    private const val FIRST_POSSIBLE_TAIL = 4

    private val TailHeading =
        Regex(
            "^(?:about (?:the )?(?:authors?|us|this)|more about|learn more|related|references|(?:end|foot)?notes?$|" +
                "appendix|acknowledge?ments?|further reading|media contact|written by|share|sources?$|see also|" +
                "bibliography|credits|read more|more from)\\b",
            RegexOption.IGNORE_CASE,
        )

    /** Never part of an article's argument, wherever it stands. */
    private val Always =
        Regex(
            "\\b(?:supporters|members|readers) like you\\b|\\bhas been your guide\\b|\\bget yours\\b|\\bconsider (?:supporting|donating|subscribing|" +
            "joining|becoming)\\b|" +
                "\\bthanks to (?:our|your) (?:supporters|members|readers|support|donations?)\\b|\\ball we need is you\\b|" +
                "appeared first on|first appeared on|^read (?:on|more|next|the full|also)\\b|continue reading|click here|" +
                "\\bsign up (?:for|to|here|now)\\b|" +
                "\\bsubscribe (?:to|now|here|for|today)\\b|all rights reserved|getty images|shutterstock|" +
                "\\b(?:image|photo|illustration|picture|cover art|photograph)s?(?: credits?)?(?: by|:| courtesy)|" +
                "\\boriginally (?:published|appeared|ran|posted)\\b|follow (?:us|me) on|creative commons|" +
                "receives? funding from|leave a comment|this transcript|" +
                "(?:considered|constitutes?|not) (?:medical|financial|legal|investment) advice|major podcast platforms|" +
                "wherever you (?:get|listen)|youtube channel|labou?r of love|when you join|\\bjoin us\\b|^join (?:the|our|now)\\b|" +
                "^(?:complement|couple|pair) (?:it |this )?with\\b|\\bthen revisit\\b|affiliate (?:link|commission)|^copyright\\b|©|" +
                "\\b(?:this|the) (?:article|post|essay|story|piece|episode|newsletter|interview) (?:is|was|has been) " +
                "(?:part of|published|adapted|produced|supported|sponsored|written|edited|brought|excerpted|made possible)|" +
                "^(?:related|more|see also|further reading|listen|watch|transcript|tags?|filed under|updated?|editor[’']s note)\\s*:",
            RegexOption.IGNORE_CASE,
        )

    /** Only in a short line: a long paragraph with one of these is likely about it. */
    private val InShortLine =
        Regex(
            "newsletter|\\bsubscrib|\\bpodcasts?\\b|\\bdonat(?:e|ion)|\\bsponsor|advertis|\\bdisclosure\\b|\\bcookies?\\b|" +
                "support (?:us|our work|this)|join us|public library|available (?:now|on|for)\\b|\\bpre-?order\\b|" +
                "share this|^listen (?:to|on|now)\\b|listen (?:on|to (?:this|our|the) (?:episode|article|story|podcast|interview|" +
                "conversation|full|audio))\\b|watch on|become a (?:member|patron|supporter)|\\[?email protected]?|" +
                "^this (?:is|was) (?:a|an|the) (?:guest post|\\w+ (?:post|issue|edition))",
            RegexOption.IGNORE_CASE,
        )

    /** Two of these in one modest paragraph make an appeal for money or readers. */
    private val Appeal =
        Regex(
            "\\bdonat|\\bpatron|\\bsubscri|\\bad-free|\\bnewsletter|\\bsupporters?\\b|tax-deductible|become a member|\\bmembership",
            RegexOption.IGNORE_CASE,
        )
    private const val APPEAL_LENGTH = 700
    private val Byline =
        Regex("^[-–—|\\s]*(?:(?:[Ww]ritten |[Ww]ords |[Ee]dited |[Pp]osted |[Pp]hotographs? )?[Bb]y|BY|[Pp]osted (?:on|in)) \\p{Lu}")

    /** "00:57", "(1:07:10) A better question": a chapter list or a time in a recording. */
    private val TimeMark = Regex("^[(\\[]?\\d{1,2}:\\d{2}(?::\\d{2})?[)\\]]?(?:\\s|$)")
    private val AnyTime = Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b")

    fun remove(blocks: List<ArticleBlock>): List<ArticleBlock> = withoutTail(blocks).filterNot { isNoise(it) }

    /** Everything from a late "About the author" or "References" on. */
    private fun withoutTail(blocks: List<ArticleBlock>): List<ArticleBlock> {
        val half = blocks.sumOf { it.text.length } / 2
        var seen = 0
        blocks.forEachIndexed { index, block ->
            if (index >= FIRST_POSSIBLE_TAIL && seen >= half && isTailHeading(block)) return blocks.take(index)
            seen += block.text.length
        }
        return blocks
    }

    private fun isTailHeading(block: ArticleBlock): Boolean =
        block.text.length <= HEADING_LENGTH &&
            (block.kind == BlockKind.Heading || block.text.last().isLetter() || block.text.last() == ':') &&
            TailHeading.containsMatchIn(block.text)

    private fun isNoise(block: ArticleBlock): Boolean {
        if (block.kind == BlockKind.Heading) return false
        val text = block.text
        val isShort = text.length <= SHORT_LINE
        return isShort && (isNoiseSentence(text) || InShortLine.containsMatchIn(text) || isByline(text)) ||
            text.length <= APPEAL_LENGTH && Appeal.findAll(text).take(2).count() == 2 ||
            TimeMark.containsMatchIn(text) ||
            AnyTime.findAll(text).take(3).count() == 3
    }

    private fun isByline(text: String): Boolean = Byline.containsMatchIn(text) && text.last() !in ".!?"

    /** For one sentence inside a real paragraph. */
    fun isNoiseSentence(text: String): Boolean = Always.containsMatchIn(text)
}
