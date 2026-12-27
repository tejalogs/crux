package org.crux.data.ai.scribe

/** Finds one passage worth quoting, word for word, and who said it when the text itself says so. */
internal object ArticleQuotes {
    private const val FEWEST_WORDS = 8
    private const val WORTH_SHOWING = 0.35

    /** Longer than this and a short post has no room for the name and the link. */
    private const val COMFORTABLE_LENGTH = 200

    /** How much of the text after a quotation is read for an answer to it. */
    private const val READ_AFTER = 500

    private const val SENTENCE_ENDS = ".!?。！？"

    private val Quotation = Regex("“([^“”]*)”|\"([^\"]*)\"|„([^„“”]*)[“”]|«([^«»]*)»|「([^「」]*)」")
    private val GoesOnAfter = Regex("^[^“\"]{0,80}[“\"]\\p{Ll}")
    private val TalksToGuest = Regex("^(?:You|Your|You[’'](?:ve|re|d))\\b")
    private val SpacesInside = Regex("\\s+")

    /** “…,” he went on, but “…” */
    private val GoesOnButting = Regex("\\b(?:but|yet|though|although)(?: [\\p{L}’']+){0,3},? [“\"]")
    private val SpeaksAsI = Regex("\\b(?:I|my|My|me)\\b")
    private val OpeningMark = Regex("[“\"„«「]")

    /** The words around it say that the page does not take it at its word. */
    private val NotMeant =
        Regex(
            "\\b(?:falsely|wrongly|mistakenly|incorrectly|absurdly|jok(?:es?|ed|ing|ingly)|quip(?:s|ped)?|sarcastically|ironically|" +
                "misquoted|parod(?:y|ied)|mocked|myth|lied)\\b",
            RegexOption.IGNORE_CASE,
        )

    private data class Found(
        val text: String,
        val speaker: String,
        val block: Int,
        /** Whether the words around it say that somebody said it. */
        val isSpoken: Boolean,
    )

    /**
     * The best quotation of a named person, else the best line of the author's own, else one that somebody
     * unnamed said. [points] are already in the post; null when nothing is good enough.
     */
    fun best(
        article: Article,
        ranked: List<RankedSentence>,
        points: Set<String>,
    ): PostQuote? {
        if (article.isSocialPost) return null
        val limit = minOf(PostLimits.QUOTE_WORDS, article.copiedWordLimit)
        val said =
            (spoken(article) + setApart(article))
                .filter { wordCount(it.text) in FEWEST_WORDS..limit && (it.speaker.isNotEmpty() || standsUnnamed(it)) }
                .map { it to score(article, ranked, it) }
                .filter { (_, score) -> score >= WORTH_SHOWING }
                .sortedByDescending { (_, score) -> score }
                .map { (found, _) -> PostQuote(found.text, found.speaker) }
        return said.firstOrNull { it.speaker.isNotEmpty() } ?: ownLine(article, ranked, points) ?: said.firstOrNull()
    }

    /** An "I" that nobody is named for would be taken for the writer, or for the one who posts it. */
    private fun standsUnnamed(found: Found): Boolean = found.isSpoken && !SpeaksAsI.containsMatchIn(found.text)

    private fun ownLine(
        article: Article,
        ranked: List<RankedSentence>,
        points: Set<String>,
    ): PostQuote? {
        val writer = personName(article.source).ifEmpty { return null }
        return KeySentences
            .ownVoice(article, ranked.filter { it.words >= FEWEST_WORDS }, without = points)
            ?.takeIf { it.worth >= WORTH_SHOWING && !Quotation.containsMatchIn(it.sentence.text) }
            ?.let { PostQuote(it.sentence.text, speaker = writer) }
    }

    private fun score(
        article: Article,
        ranked: List<RankedSentence>,
        found: Found,
    ): Double {
        val near = ranked.filter { it.sentence.block == found.block && (found.text in it.sentence.text || it.sentence.text in found.text) }
        val title = contentWords(article.source.title, article.isEnglish).toSet()
        val shared = contentWords(found.text, article.isEnglish).toSet().intersect(title).size
        return 0.5 * (near.maxOfOrNull { it.centrality } ?: 0.0) +
            (if (found.isSpoken) 0.3 else 0.0) +
            0.2 * (shared / 3.0).coerceAtMost(1.0) +
            (if (found.speaker.isNotEmpty()) 0.1 else 0.0) +
            0.1 * KeySentences.substance(found.text, article.isEnglish) -
            (if (found.text.length > COMFORTABLE_LENGTH) 0.15 else 0.0)
    }

    /** Text in quotation marks inside a paragraph. */
    private fun spoken(article: Article): List<Found> =
        article.blocks.flatMapIndexed { index, block ->
            if (block.kind != BlockKind.Paragraph && block.kind != BlockKind.ListItem) return@flatMapIndexed emptyList()
            Quotation.findAll(block.text).toList().flatMap { quotationAt(article, index, it) }
        }

    private fun quotationAt(
        article: Article,
        index: Int,
        match: MatchResult,
    ): List<Found> {
        val text = article.blocks[index].text
        val inner = match.groupValues.drop(1).first { it.isNotEmpty() || match.value.length <= 2 }
        val before = text.substring(0, match.range.first)
        val after = text.substring(match.range.last + 1)
        if (!isWhole(inner, after)) return emptyList()
        val end = inner.trimEnd().last()
        val beside = SpeakerFinder.leadOf(before) + " " + after.take(80)
        val isSpoken = SpeakerFinder.hasSpeechVerb(beside)
        // Without "she said" beside it, a phrase in quotation marks may be a term or a title.
        if (!isSpoken && end !in SENTENCE_ENDS || NotMeant.containsMatchIn(beside)) return emptyList()
        val speaker = if (article.isEnglish) SpeakerFinder.find(article, before, after, isClosed = end == '.') else ""
        if (speaker.isEmpty() && end !in "$SENTENCE_ENDS,，") return emptyList()
        return pieces(inner, article.isEnglish, isLastAnswered = isAnsweredAfter(article, index, after))
            .map { Found(it, speaker, index, isSpoken) }
    }

    /** The speaker may go on after "she told me", or the page may answer; both can take the words back. */
    private fun isAnsweredAfter(
        article: Article,
        index: Int,
        after: String,
    ): Boolean {
        val rest = splitSentences(after.take(READ_AFTER), article.isEnglish)
        // “…,” she said. “But…”: her name ends the first sentence, and the next one is the answer.
        val goesOn = after.trimStart().firstOrNull()?.let { it.isLowerCase() || it == ',' } == true
        val hasTag = goesOn || SpeakerFinder.hasSpeechVerb(rest.firstOrNull().orEmpty())
        val isAnsweredHere =
            rest.take(if (hasTag) 2 else 1).any { sentence ->
                Turns.answers(sentence, article.isEnglish) || GoesOnButting.containsMatchIn(sentence) ||
                    saidIn(sentence)?.let { Turns.answers(it, article.isEnglish) } == true
            }
        if (isAnsweredHere || rest.size > 1) return isAnsweredHere
        // A page's "But" in the next paragraph turns to something new; only the speaker's own, or "That is wrong", counts.
        val next = article.sentences.firstOrNull { it.block > index }?.takeIf { it.kind != BlockKind.Quote }?.text ?: return false
        val isSpeakerAgain = OpeningMark.matchAt(next, 0) != null
        return Turns.denies(next, article.isEnglish) || isSpeakerAgain && Turns.answers(next, article.isEnglish)
    }

    private fun saidIn(sentence: String): String? = OpeningMark.find(sentence)?.let { sentence.substring(it.range.last + 1) }

    /** Passages the page sets apart as quotations. A line lifted from the article itself is not one. */
    private fun setApart(article: Article): List<Found> =
        article.blocks.flatMapIndexed { index, block ->
            when (block.kind) {
                BlockKind.Speech -> speech(article, index)
                BlockKind.Quote -> quotedBlock(article, index)
                else -> emptyList()
            }
        }

    private fun speech(
        article: Article,
        index: Int,
    ): List<Found> {
        val block = article.blocks[index]
        // One word may be a role ("Host"), so only a full name is passed on.
        val name = block.speaker.takeIf { ' ' in it } ?: SpeakerFinder.fullName(article, block.speaker)
        return article.sentences.indices
            .filter { article.sentences[it].block == index && it !in article.answers }
            .map { article.sentences[it].text }
            .filter { stands(it, article.isEnglish) && !TalksToGuest.containsMatchIn(it) }
            .map { Found(it, name, index, isSpoken = true) }
    }

    private fun quotedBlock(
        article: Article,
        index: Int,
    ): List<Found> {
        val block = article.blocks[index]
        val isPulled = article.blocks.any { it.kind != BlockKind.Quote && block.text.trim('“', '”', '"') in it.text }
        val lead = article.blocks.getOrNull(index - 1)?.takeIf { it.kind == BlockKind.Paragraph && it.text.endsWith(":") }?.text.orEmpty()
        if (isPulled || NotMeant.containsMatchIn(lead)) return emptyList()
        val speaker = if (lead.isNotEmpty() && article.isEnglish) SpeakerFinder.find(article, lead.dropLast(1), "") else ""
        val last = article.sentences.indexOfLast { it.block == index }
        val words = block.text.removeSurrounding("“", "”").removeSurrounding("\"")
        return pieces(words, article.isEnglish, isLastAnswered = last in article.answers)
            .map { Found(it, speaker, index, isSpoken = SpeakerFinder.hasSpeechVerb(lead)) }
    }

    /** Whole quotation when it is short enough, else its sentences. Nothing is ever cut inside one. */
    private fun pieces(
        quoted: String,
        isEnglish: Boolean,
        isLastAnswered: Boolean,
    ): List<String> {
        val text = quoted.trim().trimEnd(',', '，')
        val sentences = splitSentences(text, isEnglish)
        val isWholeShort = wordCount(text) <= PostLimits.QUOTE_WORDS
        val whole = if (isWholeShort) listOf(text to null) else sentences.zip(sentences.drop(1) + null)
        return whole
            .filterNot { (_, next) -> if (next == null) isLastAnswered else Turns.answers(next, isEnglish) }
            .map { (piece, _) -> piece }
            .filter { stands(it, isEnglish) }
    }

    private fun stands(
        text: String,
        isEnglish: Boolean,
    ): Boolean {
        val first = text.firstOrNull() ?: return false
        if (!first.isLetterOrDigit() || first.isLowerCase()) return false
        if ("http" in text || '…' in text || "..." in text || text.last() in ":;—–-") return false
        if (SentencePenalties.brokenness(if (text.last().isLetterOrDigit()) "$text." else text) > 0.0) return false
        if (!isEnglish) return !Turns.answers(text, isEnglish = false)
        return !isNameOfWork(text) && SentencePenalties.contextLoss(text) < 0.2
    }

    /** "How to Build a House in a Day" is a title, not something somebody said. */
    private fun isNameOfWork(text: String): Boolean {
        val words = SpacesInside.split(text).filterNot(::isStopWord)
        return words.count { it.first().isUpperCase() } * 10 > words.size * 6
    }

    /** False for a phrase out of the middle of a sentence, or one that goes on after "she said". */
    private fun isWhole(
        inner: String,
        after: String,
    ): Boolean {
        val last = inner.trimEnd().lastOrNull() ?: return false
        if (last in SENTENCE_ENDS) return true
        val endsHere = last == ',' || after.isBlank() || after.first() in ".,"
        return endsHere && !GoesOnAfter.containsMatchIn(after.take(100))
    }
}
