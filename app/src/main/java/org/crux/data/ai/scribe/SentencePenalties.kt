package org.crux.data.ai.scribe

/**
 * What makes a sentence a poor thing to pass on: it leans on the sentence before it, speaks as
 * "I", asks, or was cut badly. At [EXCLUDED] or more it is never offered.
 */
internal object SentencePenalties {
    const val EXCLUDED: Double = 0.30

    private const val LEANS_ON_CONTEXT = 0.30
    private const val STARTS_WITH_CONNECTIVE = 0.30
    private const val STARTS_BARELY = 0.20
    private const val SPEAKS_AS_SOMEBODY = 0.30
    private const val QUESTION = 0.30
    private const val BROKEN = 0.40
    private const val BAD_LENGTH = 0.50
    private const val SLIGHT = 0.10
    private const val CODE = 0.15

    private const val START = "^[\"“‘'(\\[]*"

    private val Pronoun =
        Regex(
            START + "(?:he|she|they|it|his|her|hers|their|its|him|them|this|that|these|those|such|one|ones|another|others|" +
                "both|either|neither|here|there|which|whose|whom|who|same|so do|as such|the (?:latter|former|same|result|" +
                "answer|problem|other|others|rest|second|third|two|three|reason|point|idea|following|above|" +
                "(?:first|last|next) (?:is|was|one)|\\p{L}+ itself))\\b",
            RegexOption.IGNORE_CASE,
        )
    private val Connective =
        Regex(
            START + "(?:but|and|or|nor|so|yet|however|therefore|thus|hence|moreover|furthermore|also|then|instead|still|" +
                "meanwhile|nevertheless|nonetheless|besides|likewise|similarly|consequently|otherwise|indeed|in fact|" +
                "for example|for instance|as a result|in addition|on the other hand|by contrast|in contrast|that said|" +
                "even so|even more|even worse|after that|first|firstly|second|secondly|third|finally|next|of course|again|" +
                "plus|like|rather|worse|better|more importantly|in other words|to be clear|to be sure|in short|in turn|" +
                "together|now|later|earlier|elsewhere|unlike|not only|namely|say|sure|yes|no|well|ok|okay|either way|" +
                "in both|in each|in all|because of this|as (?:noted|mentioned|discussed)|after all|very often|" +
                "equally|yeah|in particular|at the other extreme|" +
                "consider|imagine|suppose|recall|remember|note that|see|take (?:a|an|the|\\p{Lu}\\S*)|look at)\\b",
            RegexOption.IGNORE_CASE,
        )
    /** "Narrowly, that means": the pronoun waits behind a short introduction. */
    private val PronounAfterIntro =
        Regex("^(?:[^\\s,]+ ){0,2}[^\\s,]+, (?:it|this|that|they|he|she|these|those|there)\\b", RegexOption.IGNORE_CASE)

    /** "None of this", "Many were": the thing counted was named earlier. */
    private val UnnamedMany =
        Regex(
            "^(?:\\p{L}+ ){0,2}of (?:this|that|these|those|them|it)\\b|" +
                "\\b(?:all|both|each|some|any|none|most|many|one|two) of (?:these|those|them|this)\\b|" +
                "^(?:many|some|most|few|several|all|none|each) (?:are|were|have|had|has|is|was|will|would|can|could|may|" +
                "[a-z]+ed|[a-z]+ (?:into|out|up|down))\\b",
            RegexOption.IGNORE_CASE,
        )
    private val PointsElsewhere =
        Regex(
            "\\bthe (?:latter|former|same (?:thing|problem|way|reason|time|goes|is|applies))\\b|" +
                "\\b(?:do|does|did|doing|just|exactly) that\\b|\\bhere[.!]$|" +
                // "…, he said." and "I think that has…" lean on what came before.
                "\\b(?:he|she|they) (?:said|says|added|adds|wrote|writes|explained|explains|told \\p{L}+)[.]$|" +
                "^(?:I|we) \\p{L}+ (?:that|this|it|they|he|she) (?:is|was|has|had|will|would|can|could|makes|made)\\b|" +
                "\\b(?:and|but|because|so|that|if|when) (?:this|these|those) (?:is|are|was|were|may|might|can|will|has|have)\\b|" +
                // "He knows this - ..." and "In tech this is called..."
                "\\b(?:this|these|those)(?: [-–—]|[,.;:!?])|^(?:[^\\s,]+ ){1,4}this (?:is|was|has|means|makes)\\b|" +
                // "By reading old letters, their models...": whose?
                "^(?:By|Through|Using|With) [^.]{1,200}, (?:their|his|her|its) |" +
                // "A year later," and "A town over," count from somewhere else.
                "^[^,]{1,30} (?:later|earlier|over|away|before|afterwards?|ago),",
            RegexOption.IGNORE_CASE,
        )
    /** "A small thing, in a culture that..." goes on without ever getting a verb. */
    private val Fragment =
        Regex("^(?:A|An|The) (?:\\p{L}+ ){1,2}\\p{L}+, (?:in|of|with|for|at|on|by|like|as) (?:a|an|the) ")
    private val EarlyPronoun = Regex("\\b(?:it|they|he|she|them|him)\\b", RegexOption.IGNORE_CASE)
    private val HeOrShe = Regex("\\b(?:he|she|him|his|her|hers)\\b", RegexOption.IGNORE_CASE)
    private val NameInside = Regex("(?<=\\S\\s)[\"“(]?\\p{Lu}\\p{Ll}")
    private val PointsBack =
        Regex(
            "\\b(?:this|these|those|such|(?:in|on|of|for|at|by|with|from|after|before|during|to|than|like) that)\\s+" +
                "(?!(?:is|was|are|were|who|which|that|the|a|an|as|of|in|years?|seasons?|weeks?|months?|days?|times?|" +
                "summer|winter|spring|autumn|fall|decade|century)\\b)[a-z]+",
            RegexOption.IGNORE_CASE,
        )
    private val ThatThing = Regex("\\bthat (?!(?:is|was|has|had|can|will|way|much|far|said|matters?)\\b)[a-z]+[,.;:!?]")
    private val KnownFromBefore =
        Regex(
            "^(?:[^,]{1,30}, t|T)he (?:company|firm|team|study|paper|report|book|authors?|group|man|woman|men|women|pair|couple|project|" +
                "move|decision|deal|plan|bill|agency|researchers?|scientists?|article|essay|film|author|case|court|" +
                "claim|question|argument|difference|goal|aim|lesson|trick|catch|issue|post|site|tool|model|new|answer|result|problem)\\b",
        )
    private val TheThingDid =
        Regex("^The [a-z]+ (?:is|was|are|were|had|has|have|will|would|can|could|may|[a-z]+ed)\\b")
    private val SelfOrReader =
        Regex(
            "\\b(?:I|[Ww]e|[Mm]y|[Oo]ur|me|us|mine|ours|[Yy]ou|[Yy]ours?|yourself|yourselves|ourselves|myself|[Ll]et[’']s)\\b",
        )
    private val Self = Regex("\\b(?:I|[Ww]e|[Mm]y|me|us)\\b")
    private val WhenOrWhere =
        Regex(
            "\\b(?:at present|currently|today|yesterday|tomorrow|tonight|recently|last (?:week|month|year|winter|summer|" +
                "spring|fall|night)|this (?:week|month|year|morning|essay|article|post|piece|chapter|section)|above|" +
                "below|earlier|previous(?:ly)?|figure \\d+|next section|so far)\\b",
            RegexOption.IGNORE_CASE,
        )
    private val SomebodyElsesView =
        Regex(
            "\\b(?:critics|skeptics|sceptics|opponents|proponents|some (?:people |scholars |experts )?(?:say|argue|claim|believe)|" +
                "supposedly|the (?:idea|claim|notion|myth|belief) that|a claim like|many (?:people )?(?:think|believe|assume))\\b",
            RegexOption.IGNORE_CASE,
        )
    private val SpeakerLabel = Regex("^\\p{Lu}[\\p{L}.’'-]*(?: \\p{Lu}[\\p{L}.’'-]*){0,2}:\\s")
    /** A first word is a name when a surname or a verb follows: "Already a poet, he" names nobody. */
    private val NameThenVerb =
        Regex(
            "^[\"“(]?\\p{Lu}[\\p{L}’'-]+ (?:\\p{Lu}|(?:is|was|has|had|would|will|could|can|and|spent|came|went|took|made|found|" +
                "told|wrote|began|left|built|got|knew|saw|ran|won|lost|led|held|kept|thought|felt|became|gave|met|grew|" +
                "\\p{Ll}+(?:ed|s|n[’']t))\\b)|^[\"“(]?\\p{Lu}\\p{L}+[’']s ",
        )

    /** Commands, paths and tags read badly in a post, and lose their meaning without the code around. */
    private val Code = Regex("[<>\\{\\}=\\\\]|/\\p{Ll}+/|\\p{L}_\\p{L}|\\(\\)")
    private const val SHOUTED_SHARE = 0.3
    private val Quoted = Regex("“[^“”]*”|\"[^\"]*\"")
    /** Dots at the end mean the text was cut there. */
    private val EndsWell = Regex("(?<!\\.\\.)[.!?。！？।॥][\"'”’“»)\\]」』）]*$")

    /** Everything that counts against [text]; [lengths] says what is too short or too long for its script. */
    fun of(
        text: String,
        isEnglish: Boolean,
        lengths: SentenceLengths = SentenceLengths.of(text),
    ): Double = brokenness(text, lengths) + if (isEnglish) contextLoss(text) + voice(text) else 0.0

    /** Holds for any language. */
    fun brokenness(
        text: String,
        lengths: SentenceLengths = SentenceLengths.of(text),
    ): Double =
        sumOf(
            BROKEN to !EndsWell.containsMatchIn(text),
            BROKEN to !areMarksPaired(text),
            BROKEN to (ArticleBlocks.UNREADABLE in text || '\uFFFD' in text),
            BROKEN to ("[…]" in text || "[...]" in text || text.startsWith("(") || isShouted(text)),
            CODE to Code.containsMatchIn(text),
            QUESTION to (text.trimEnd('"', '”', '’', '»', ')').lastOrNull() in setOf('?', '？')),
            BAD_LENGTH to (text.length < lengths.shortest || text.length > lengths.longest),
            BROKEN to Boilerplate.isNoiseSentence(text),
        )

    /** English only: the words that say the sentence began somewhere else. */
    fun contextLoss(text: String): Double {
        val unquoted = Quoted.replace(text, "“”")
        val words = text.split(' ')
        val opening = words.take(9).joinToString(" ")
        val leans =
            when {
                Pronoun.containsMatchIn(text) || PointsBack.containsMatchIn(opening) -> LEANS_ON_CONTEXT
                PronounAfterIntro.containsMatchIn(text) || UnnamedMany.containsMatchIn(text) -> LEANS_ON_CONTEXT
                KnownFromBefore.containsMatchIn(text) || PointsElsewhere.containsMatchIn(unquoted) -> LEANS_ON_CONTEXT
                EarlyPronoun.containsMatchIn(words.take(4).joinToString(" ")) -> LEANS_ON_CONTEXT
                HeOrShe.containsMatchIn(unquoted) && !namesSomebody(unquoted) -> LEANS_ON_CONTEXT
                ThatThing.containsMatchIn(unquoted) -> LEANS_ON_CONTEXT
                Fragment.containsMatchIn(text) -> LEANS_ON_CONTEXT
                TheThingDid.containsMatchIn(text) -> STARTS_BARELY
                else -> 0.0
            }
        return leans +
            sumOf(
                STARTS_WITH_CONNECTIVE to Connective.containsMatchIn(text),
                SLIGHT to (leans < LEANS_ON_CONTEXT && PointsBack.containsMatchIn(unquoted)),
                SLIGHT to WhenOrWhere.containsMatchIn(unquoted),
                SLIGHT to words.take(5).any { it.trim(',') in setOf("also", "too", "then", "again", "instead") },
                LEANS_ON_CONTEXT to SpeakerLabel.containsMatchIn(text),
            )
    }

    /** "I" and "we" need a name beside them; "our lakes" and "you can" do not. */
    fun needsItsWriter(text: String): Boolean = Self.containsMatchIn(Quoted.replace(text, "“”"))

    fun speaksAsSomebody(text: String): Boolean = SelfOrReader.containsMatchIn(text)

    /** English only: who is speaking, and whether they mean what they say. */
    fun voice(text: String): Double {
        val unquoted = Quoted.replace(text, "“”")
        return sumOf(
            SPEAKS_AS_SOMEBODY to SelfOrReader.containsMatchIn(unquoted),
            SLIGHT to SomebodyElsesView.containsMatchIn(unquoted),
            // Mostly somebody else's words, with nobody named beside them.
            SPEAKS_AS_SOMEBODY to (unquoted.length < text.length / 2 && !ArticleQuotes.hasSpeechVerb(unquoted)),
        )
    }

    /** "Musk said he would" names him first; a capital at the very start may be any word. */
    private fun namesSomebody(text: String): Boolean {
        val startsWithName = !isStopWord(text.substringBefore(' ').trim('"', '“', '(', ',')) && NameThenVerb.containsMatchIn(text)
        val name = NameInside.find(text)?.range?.first ?: if (startsWithName) 0 else return false
        val pronoun = HeOrShe.find(text)?.range?.first ?: return true
        return startsWithName || name < pronoun
    }

    private fun isShouted(text: String): Boolean = text.count(Char::isUpperCase) > text.count(Char::isLetter) * SHOUTED_SHARE

    private fun areMarksPaired(text: String): Boolean {
        val straight = text.count { it == '"' }
        val open = text.count { it == '“' }
        val close = text.count { it == '”' }
        val low = text.count { it == '„' }
        // German closes „ with “, and some type it with ”.
        val curly = if (low > 0) low == open + close else open == close
        return straight % 2 == 0 && curly && isPaired(text, '(', ')') && isPaired(text, '«', '»') && isPaired(text, '「', '」') &&
            isPaired(text, '[', ']') && text.count { it == '‘' } <= text.count { it == '’' }
    }

    private fun isPaired(
        text: String,
        open: Char,
        close: Char,
    ): Boolean = text.count { it == open } == text.count { it == close }

    private fun sumOf(vararg penalties: Pair<Double, Boolean>): Double = penalties.sumOf { (size, applies) -> if (applies) size else 0.0 }
}

/** What counts as a good length, in characters. Letters that carry a whole syllable or word need fewer. */
internal data class SentenceLengths(
    val shortest: Int,
    val goodFrom: Int,
    val goodTo: Int,
    val fairTo: Int,
    val longest: Int,
) {
    companion object {
        private val Spaced = SentenceLengths(40, 60, 180, 240, 300)
        private val Unspaced = SentenceLengths(12, 20, 80, 110, 140)

        fun of(text: String): SentenceLengths = if (text.count(::isUnspacedScript) * 3 > text.length) Unspaced else Spaced
    }
}
