package org.crux.data.ai.scribe

/** Finds one passage worth quoting, word for word, and who said it when the text itself says so. */
internal object ArticleQuotes {
    private const val FEWEST_WORDS = 8
    private const val WORTH_SHOWING = 0.35

    /** Longer than this and a short post has no room for the name and the link. */
    private const val COMFORTABLE_LENGTH = 200

    private const val SENTENCE_ENDS = ".!?。！？"

    private const val VERBS =
        "(?:said|says|told|wrote|writes|explained|explains|added|adds|noted|notes|argued|argues|observed|observes|" +
            "warned|warns|recalled|recalls|testified|concluded|concludes|remarked|admitted|insisted|insists|" +
            "tweeted|posted|declared|reflects|reflected)"
    private const val NAME =
        "((?:\\p{Lu}[\\p{L}’'.-]*\\s+){0,3}(?:(?:de|van|von|der|al|bin|da|la|le)\\s+){0,2}\\p{Lu}[\\p{L}’'-]+)"

    private val SpeechVerb = Regex("\\b(?:$VERBS|according to)\\b", RegexOption.IGNORE_CASE)
    private val VerbThenName =
        Regex("^[,\\s]*$VERBS\\s+(?:(?!(?:in|to|at|on|of|during|for|from|that|with|by|and)\\b)[\\p{Ll}-]+,?\\s+){0,5}$NAME")
    private val NameThenVerb = Regex("^[,\\s]*$NAME\\s+$VERBS\\b")
    private val NameBefore =
        Regex(
            "$NAME(?:,[^,“\"]{1,80},)?(?:\\s+(?:has|had|have|also|recently|later|once|then|famously))?\\s+$VERBS\\b[^“\".!?]{0,60}$",
        )
    private val AccordingTo = Regex("[Aa]ccording to $NAME,?\\s*$")
    private val PronounVerb = Regex("\\b(?:he|she)\\s+(?:\\p{Ll}+\\s+)?$VERBS\\b|\\b$VERBS\\s+(?:he|she)\\b")
    private val FullName = Regex("\\p{Lu}[\\p{L}’'-]+(?:\\s+\\p{Lu}\\.)?(?:\\s+\\p{Lu}[\\p{L}’'-]+){1,2}")
    private val Quotation = Regex("“([^“”]*)”|\"([^\"]*)\"|„([^„“”]*)[“”]|«([^«»]*)»|「([^「」]*)」")
    private val GoesOnAfter = Regex("^[^“\"]{0,80}[“\"]\\p{Ll}")
    private val TalksToGuest = Regex("^(?:You|Your|You[’'](?:ve|re|d))\\b")
    private val SpacesInside = Regex("\\s+")

    private data class Found(
        val text: String,
        val speaker: String,
        val block: Int,
        /** Whether the words around it say that somebody said it. */
        val isSpoken: Boolean,
    )

    fun hasSpeechVerb(text: String): Boolean = SpeechVerb.containsMatchIn(text)

    /** The best quotation, else the best line of the author's own; null when neither is good enough. */
    fun best(
        article: Article,
        ranked: List<RankedSentence>,
        main: String?,
    ): PostQuote? {
        if (article.isSocialPost) return null
        val limit = minOf(PostLimits.QUOTE_WORDS, article.copiedWordLimit)
        val said =
            (spoken(article) + setApart(article))
                .filter { wordCount(it.text) in FEWEST_WORDS..limit }
                .map { it to score(article, ranked, it) }
                .filter { (_, score) -> score >= WORTH_SHOWING }
                .maxByOrNull { (_, score) -> score }
                ?.first
        if (said != null) return PostQuote(said.text, said.speaker)
        val writer = personName(article.source)
        if (writer.isEmpty()) return null
        return KeySentences
            .ownVoice(article, ranked.filter { it.words >= FEWEST_WORDS }, without = setOfNotNull(main))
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
            (if (found.speaker.isNotEmpty()) 0.1 else 0.0) -
            (if (found.text.length > COMFORTABLE_LENGTH) 0.15 else 0.0)
    }

    /** Text in quotation marks inside a paragraph. */
    private fun spoken(article: Article): List<Found> =
        article.blocks.flatMapIndexed { index, block ->
            if (block.kind != BlockKind.Paragraph && block.kind != BlockKind.ListItem) return@flatMapIndexed emptyList()
            Quotation.findAll(block.text).toList().flatMap { match ->
                val inner = match.groupValues.drop(1).first { it.isNotEmpty() || match.value.length <= 2 }
                val before = block.text.substring(0, match.range.first)
                val after = block.text.substring(match.range.last + 1)
                val isSpoken = hasSpeechVerb(lastSentence(before) + " " + after.take(80))
                // Without "she said" beside it, a phrase in quotation marks may be a term or a title.
                if (!isWhole(inner, after) || !isSpoken && inner.trimEnd().last() !in SENTENCE_ENDS) return@flatMap emptyList()
                val speaker = if (article.isEnglish) speaker(article, before, after) else ""
                if (speaker.isEmpty() && inner.trimEnd().last() !in "$SENTENCE_ENDS,，") return@flatMap emptyList()
                pieces(inner, article.isEnglish).map { Found(it, speaker, index, isSpoken) }
            }
        }

    /** Passages the page sets apart as quotations. A line lifted from the article itself is not one. */
    private fun setApart(article: Article): List<Found> =
        article.blocks.flatMapIndexed { index, block ->
            if (block.kind == BlockKind.Speech) {
                // One word may be a role ("Host"), so only a full name is passed on.
                val name = block.speaker.takeIf { ' ' in it } ?: fullName(article, block.speaker)
                return@flatMapIndexed splitSentences(block.text, article.isEnglish)
                    .filter { stands(it, article.isEnglish) && !TalksToGuest.containsMatchIn(it) }
                    .map { Found(it, name, index, isSpoken = true) }
            }
            if (block.kind != BlockKind.Quote) return@flatMapIndexed emptyList()
            val isPulled = article.blocks.any { it.kind != BlockKind.Quote && block.text.trim('“', '”', '"') in it.text }
            if (isPulled) return@flatMapIndexed emptyList()
            val lead = article.blocks.getOrNull(index - 1)?.takeIf { it.kind == BlockKind.Paragraph && it.text.endsWith(":") }
            val speaker = if (lead != null && article.isEnglish) speaker(article, lead.text.dropLast(1), "") else ""
            pieces(block.text.removeSurrounding("“", "”").removeSurrounding("\""), article.isEnglish)
                .map { Found(it, speaker, index, isSpoken = lead != null && hasSpeechVerb(lead.text)) }
        }

    /** Whole quotation when it is short enough, else its sentences. Nothing is ever cut inside one. */
    private fun pieces(
        quoted: String,
        isEnglish: Boolean,
    ): List<String> {
        val text = quoted.trim().trimEnd(',', '，')
        val whole = if (wordCount(text) <= PostLimits.QUOTE_WORDS) listOf(text) else splitSentences(text, isEnglish)
        return whole.filter { stands(it, isEnglish) }
    }

    private fun stands(
        text: String,
        isEnglish: Boolean,
    ): Boolean {
        val first = text.firstOrNull() ?: return false
        if (!first.isLetterOrDigit() || first.isLowerCase()) return false
        if ("http" in text || '…' in text || "..." in text || text.last() in ":;—–-") return false
        if (SentencePenalties.brokenness(if (text.last().isLetterOrDigit()) "$text." else text) > 0.0) return false
        if (!isEnglish) return true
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

    private fun lastSentence(text: String): String = splitSentences(text.takeLast(300)).lastOrNull().orEmpty()

    private fun speaker(
        article: Article,
        before: String,
        after: String,
    ): String {
        val lead = lastSentence(before).takeIf { before.isNotEmpty() && before.trimEnd().last() !in ".!?”\"" }.orEmpty()
        val tail = after.take(160)
        val named =
            VerbThenName.find(tail) ?: NameThenVerb.find(tail) ?: NameBefore.find(lead) ?: AccordingTo.find(lead)
        if (named != null) return fullName(article, named.groupValues[1])
        if (!PronounVerb.containsMatchIn(lead) && !PronounVerb.containsMatchIn(tail.take(60))) return ""
        return onlyNameIn(Quotation.replace(before.takeLast(400), " "))
    }

    /** "he writes" after a sentence that names one person, and no other, is that person. */
    private fun onlyNameIn(text: String): String {
        val near = splitSentences(text).takeLast(2).joinToString(" ")
        val names = FullName.findAll(near).map { it.value }.distinct().toList()
        // "The Velveteen Rabbit" is a book: a person's name has no article before it.
        if (names.any { isStopWord(it.substringBefore(' ')) } || ArticleBeforeName.containsMatchIn(near)) return ""
        return names.singleOrNull()?.takeUnless { OrganisationWord.containsMatchIn(it) }.orEmpty()
    }

    private val ArticleBeforeName = Regex("\\b(?:[Tt]he|[Aa]n?) \\p{Lu}")
    private val OrganisationWord =
        Regex(
            "\\b(?:University|Institute|Act|House|Court|Foundation|Company|Street|Times|Post|News|Week|City|County|Street|" +
                "States|Kingdom|Committee|Commission|Department|Union|Party|Bank|College|School|Center|Centre|Prize|Award|War)\\b",
        )

    /** A surname alone may be any capital word; it counts only when the text gives the full name once. */
    private fun fullName(
        article: Article,
        found: String,
    ): String {
        val name = withoutLeadingSmallWords(found.trim()).removeSuffix("’s").removeSuffix("'s").trim(',', '.', ' ')
        if (name.isEmpty() || ' ' in name) return name
        return article.fullNames[name].orEmpty().singleOrNull().orEmpty()
    }
}
