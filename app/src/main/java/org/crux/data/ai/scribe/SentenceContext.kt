package org.crux.data.ai.scribe

/**
 * What the text around a sentence does to it. A sentence can be sound on its own and still not be
 * what the writer says: they answer it in the next line, it is in the middle of somebody's
 * quotation, or it stands in a list under "Five myths".
 */
internal object SentenceContext {
    /** How far back "That is wrong" reaches inside its own paragraph. */
    private const val DENIED_BEFORE = 3

    /** Longer paragraphs after "Mistakes to avoid:" are no longer its list. */
    private const val LIST_LINE_WORDS = 30

    /** Under these a page tells what others say, or what is wrong. */
    private val NotTheWriters =
        Regex(
            "\\b(?:myths?|misconceptions?|fallac(?:y|ies)|objections?|counter-?arguments?|mistakes? (?:to avoid|people|you|we|that)|" +
                "(?:common|biggest|top|worst|\\d+|two|three|four|five|six|seven|eight|nine|ten) (?:\\p{L}+ )?(?:mistakes|errors|" +
                "excuses|lies)|" +
                "critics|skeptics|sceptics|opponents|naysayers|what not to|(?:things|what) to avoid|the case against|" +
                "arguments? (?:against|for)|" +
                "people (?:think|believe|say|get wrong|assume)|you (?:might|may) (?:say|think|object|ask|hear)|conventional wisdom|" +
                "excuses|" +
                "mythen|irrtümer|mythes|idées reçues|mitos|falsos|errores|miti)\\b",
            RegexOption.IGNORE_CASE,
        )

    /** Only over a list: a whole section called "What went wrong" is still the writer's. */
    private val RefusesItsItems =
        Regex(
            "\\b(?:mistakes?|wrong(?:ly)?|errors?|claim(?:s|ed)?|lies|excuses?|don[’']ts?|do not|never|avoid|stop|shouldn[’']t|" +
            "should not|" +
                "false(?:ly)?|bad|worst|untrue|against|rumou?rs?|critic\\p{L}*|if|would|could|promis\\p{L}+|propos\\p{L}+|demand\\p{L}*|" +
                "want(?:s|ed)?|think|believ\\p{L}+|allege\\p{L}*|accus\\p{L}+|according to)\\b",
            RegexOption.IGNORE_CASE,
        )
    private val TitleOfMyths = Regex("\\b(?:myths?|misconceptions?|mistakes|excuses|fallacies|lies|errors)\\b", RegexOption.IGNORE_CASE)

    /** "He replied:" and "From the prompt:": what comes next is not the page's own words. */
    private val Introduces =
        Regex(
            "\\b(?:asked|asks|replied|replies|answered|answers|responded|responds|reads?|puts? it|prompt|tweet|quote|message|" +
            "e-?mail|letter|" +
                "statement|response|instructions?|trace|transcript|caption|lyrics|motto|abstract|summary|description)\\b",
            RegexOption.IGNORE_CASE,
        )

    /** "This year our team: Asked the court to…": the lead has the subject, the item only the rest. */
    private val EndsTheLead =
        Regex("^(?:[•●▪–—*-]\\s*)?(?:\\p{Lu}\\p{Ll}+(?:ed|ing)|Won|Built|Led|Made|Got|Sent|Fought|Brought|Wrote|Kept|Held|To|That|" +
            "Whether|By|A lack of) ")
    private val Numbered = Regex("^(?:\\d{1,2}[.)]|[•●▪–—*-])\\s")

    fun answers(article: Article): Map<Int, Int> {
        val all = article.sentences
        return buildMap {
            for (next in 1 until all.size) {
                if (!canAnswer(article, all[next - 1], all[next])) continue
                if (Turns.answers(all[next].text, article.isEnglish)) put(next - 1, next)
                if (Turns.denies(all[next].text, article.isEnglish)) denied(all, next).forEach { putIfAbsent(it, next) }
            }
        }
    }

    /** Another person's "But" is not the speaker's own. */
    private fun canAnswer(
        article: Article,
        last: ArticleSentence,
        next: ArticleSentence,
    ): Boolean {
        val isNewVoice = next.kind in setOf(BlockKind.Quote, BlockKind.Speech) && next.kind != last.kind
        val isOtherSpeaker = article.blocks[next.block].speaker != article.blocks[last.block].speaker
        return !isNewVoice && !isOtherSpeaker
    }

    /** At the start of a paragraph a denial is about the whole paragraph before it. */
    private fun denied(
        all: List<ArticleSentence>,
        next: Int,
    ): List<Int> {
        val before = (next - 1 downTo 0).takeWhile { all[it].block == all[next - 1].block }
        return if (all[next].placeInBlock == 0) before else before.take(DENIED_BEFORE)
    }

    fun disowned(article: Article): Set<Int> {
        val blocks = blocksOfOthers(article)
        return article.answers.keys +
            article.sentences.indices.filter { place ->
                val sentence = article.sentences[place]
                sentence.block in blocks || isInsideQuotation(article.blocks[sentence.block].text, sentence.start)
            }
    }

    /** Whether a quotation that began before [start] is still open there: those are the speaker's words. */
    private fun isInsideQuotation(
        text: String,
        start: Int,
    ): Boolean {
        if (start == 0) return false
        val before = text.substring(0, start)
        // An odd straight mark is a quotation running on, or an inch sign further in.
        val countsStraight = text.count { it == '"' } % 2 == 0 || text.startsWith('"')
        val low = before.count { it == '„' }
        val curlyOpen = before.count { it == '“' }
        val curlyClosed = before.count { it == '”' }
        // German closes „ with “.
        val isCurlyOpen = if (low > 0) low > curlyOpen + curlyClosed else curlyOpen > curlyClosed
        return isCurlyOpen || before.count { it == '「' } > before.count { it == '」' } ||
            before.count { it == '«' || it == '»' } % 2 == 1 || countsStraight && before.count { it == '"' } % 2 == 1
    }

    /** The blocks whose heading or lead-in says that they are not the writer's own view. */
    private fun blocksOfOthers(article: Article): Set<Int> {
        val refusesLists = TitleOfMyths.containsMatchIn(article.source.title)
        var heading = ""
        var lead = ""
        var isFirstAfterLead = false
        return buildSet {
            article.blocks.forEachIndexed { index, block ->
                if (block.kind == BlockKind.Heading) {
                    heading = block.text
                    lead = ""
                    return@forEachIndexed
                }
                val isItem = block.kind == BlockKind.ListItem || Numbered.containsMatchIn(block.text)
                val isOthers =
                    NotTheWriters.containsMatchIn(heading) || isItem && (refusesLists || RefusesItsItems.containsMatchIn(heading)) ||
                        lead.isNotEmpty() && belongsToOthers(article, lead, block, isItem, isFirstAfterLead)
                if (isOthers) add(index)
                isFirstAfterLead = block.text.last() in ":："
                // A list goes on until a real paragraph comes.
                val isListLine = isItem || wordCount(block.text) <= LIST_LINE_WORDS
                if (isFirstAfterLead) lead = block.text else if (!isListLine) lead = ""
            }
        }
    }

    private fun belongsToOthers(
        article: Article,
        lead: String,
        block: ArticleBlock,
        isItem: Boolean,
        isFirst: Boolean,
    ): Boolean {
        if (NotTheWriters.containsMatchIn(lead)) return true
        val isRefused = RefusesItsItems.containsMatchIn(lead) || SpeakerFinder.hasSpeechVerb(lead) || SetUps.isSetUp(lead)
        if (isItem) return isRefused || EndsTheLead.containsMatchIn(block.text)
        // A paragraph right after a colon may be somebody's words that the page did not mark.
        return isFirst && block.kind == BlockKind.Paragraph &&
            (isRefused || !article.isEnglish || Introduces.containsMatchIn(lead))
    }
}
