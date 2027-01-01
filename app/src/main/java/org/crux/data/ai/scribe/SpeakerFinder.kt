package org.crux.data.ai.scribe

/** Who said a quotation, when the words beside it name one person. In doubt it names nobody. */
internal object SpeakerFinder {
    private const val VERBS =
        "(?:said|says|told|wrote|writes|explained|explains|added|adds|noted|notes|argued|argues|observed|observes|" +
            "warned|warns|recalled|recalls|testified|concluded|concludes|remarked|admitted|insisted|insists|" +
            "tweeted|posted|declared|reflects|reflected)"
    private const val NAME =
        "((?:(?:(?:\\p{Lu}\\.){1,3}|(?:Dr|Mr|Mrs|Ms|Prof|Sen|Rep|Gov|Gen|St)\\.|\\p{Lu}[\\p{L}’'-]*)\\s+){0,3}(?:(?:de|van|von|der|" +
        "al|bin|da|la|le)\\s+){0,2}\\p{Lu}[\\p{L}’'-]+)"

    private val SpeechVerb = Regex("\\b(?:$VERBS|according to)\\b", RegexOption.IGNORE_CASE)
    private val VerbThenName =
        Regex("^[,\\s]*$VERBS\\s+(?:(?!(?:in|to|at|on|of|during|for|from|that|with|by|and)\\b)[\\p{Ll}-]+,?\\s+){0,5}$NAME")

    /** After "said President Hale’s" come the words for the one who spoke: "press secretary, Ana Ruiz". */
    private val AfterPossessive = Regex("^\\s[\\p{Ll}\\s-]{1,60},\\s$NAME")
    private val NameThenVerb = Regex("^[,\\s]*$NAME\\s+$VERBS\\b")

    /** A sentence of its own that only says who spoke: "“…” Ana Ruiz told me." */
    private val NameThenVerbAlone = Regex("^\\s*$NAME\\s+$VERBS(?:\\s(?:me|us|reporters))?[.]")
    private val NameBefore =
        Regex(
            "$NAME(?:,[^,“\"]{1,80},)?(?:\\s+(?:has|had|have|also|recently|later|once|then|famously))?\\s+$VERBS\\b([^“\".!?]{0,60})$",
        )

    /** Between the name and the quotation somebody else may have begun to speak. */
    private val AnotherSpeaks =
        Regex("\\b(?:$VERBS|replied|replies|answered|answers|responded|responds|countered|asked|asks|thinks?|believe[sd]?|claim(?:s|" +
            "ed)?|called)\\b")
    private val AccordingTo = Regex("[Aa]ccording to $NAME,?\\s*$")
    private val PronounVerb = Regex("\\b(?:he|she)\\s+(?:\\p{Ll}+\\s+)?$VERBS\\b|\\b$VERBS\\s+(?:he|she)\\b")
    private val FullName = Regex("\\p{Lu}[\\p{L}’'-]+(?:\\s+\\p{Lu}\\.)?(?:\\s+\\p{Lu}[\\p{L}’'-]+){1,2}")
    private val Possessive = Regex("[’']s$")
    private val Quotation = Regex("“[^“”]*”|\"[^\"]*\"")

    fun hasSpeechVerb(text: String): Boolean = SpeechVerb.containsMatchIn(text)

    /**
     * [before] and [after] are the rest of the paragraph around the quotation. When it [isClosed] by its
     * own full stop, what follows is a new sentence and may be about somebody else.
     */
    fun find(
        article: Article,
        before: String,
        after: String,
        isClosed: Boolean = false,
    ): String {
        val lead = leadOf(before)
        val tail = after.take(160)
        val inTail = if (isClosed) NameThenVerbAlone.find(tail)?.groupValues?.get(1) else nameAfter(tail)
        val named = if (isClosed && hasSpeechVerb(lead)) nameBefore(lead) else inTail ?: nameBefore(lead)
        if (named != null) return fullName(article, named)
        if (!PronounVerb.containsMatchIn(lead) && (isClosed || !PronounVerb.containsMatchIn(tail.take(60)))) return ""
        return onlyNameIn(Quotation.replace(before.takeLast(400), " "))
    }

    /** The unfinished sentence that leads into the quotation; a finished one is about something else. */
    fun leadOf(before: String): String =
        splitSentences(before.takeLast(300)).lastOrNull()?.takeIf { before.trimEnd().last() !in ".!?”\"" }.orEmpty()

    /** An empty name when the words are plainly somebody's whose name does not follow; null when they say nothing. */
    private fun nameAfter(tail: String): String? {
        val match = VerbThenName.find(tail) ?: return NameThenVerb.find(tail)?.groupValues?.get(1)
        val name = match.groupValues[1]
        val rest = tail.substring(match.range.last + 1)
        val isOwner = Possessive.containsMatchIn(name) && rest.trimStart().firstOrNull()?.isLowerCase() == true
        return if (isOwner) AfterPossessive.find(rest)?.groupValues?.get(1).orEmpty() else name
    }

    private fun nameBefore(lead: String): String? {
        val match = NameBefore.find(lead) ?: return AccordingTo.find(lead)?.groupValues?.get(1)
        return if (AnotherSpeaks.containsMatchIn(match.groupValues[2])) "" else match.groupValues[1]
    }

    /** "he writes" after a sentence that names one person, and no other, is that person. */
    private fun onlyNameIn(text: String): String {
        val near = splitSentences(text).takeLast(2).joinToString(" ")
        val names = FullName.findAll(near).map { it.value }.distinct().toList()
        // "The Velveteen Rabbit" is a book: a person's name has no article before it.
        if (names.any { isStopWord(it.substringBefore(' ')) } || ArticleBeforeName.containsMatchIn(near)) return ""
        return names.singleOrNull()?.takeIf(::isPerson)?.replace(Possessive, "").orEmpty()
    }

    private val ArticleBeforeName = Regex("\\b(?:[Tt]he|[Aa]n?) \\p{Lu}")
    private val OrganisationWord =
        Regex(
            "\\b(?:University|Institute|Act|House|Court|Foundation|Company|Street|Times|Post|News|Week|City|County|" +
                "States|Kingdom|Committee|Commission|Department|Union|Party|Bank|College|School|Center|Centre|Prize|Award|War)\\b",
        )

    fun isPerson(name: String): Boolean = !OrganisationWord.containsMatchIn(name)

    /** A surname alone may be any capital word; it counts only when the text gives the full name once. */
    fun fullName(
        article: Article,
        found: String,
    ): String {
        // "CNN’s Walter Isaacson" is Walter Isaacson.
        val words = withoutLeadingSmallWords(found.trim()).split(' ')
        val own = words.drop(words.dropLast(1).indexOfLast { Possessive.containsMatchIn(it) } + 1).joinToString(" ")
        val name = own.replace(Possessive, "").trim(',', '.', ' ')
        if (name.isEmpty() || ' ' in name) return name
        return article.fullNames[name].orEmpty().singleOrNull().orEmpty()
    }
}
