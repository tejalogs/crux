package org.crux.data.ai.scribe

/**
 * How a writer takes back what was just said: "But…", "That is wrong", "Aber…". The sentence before
 * such a turn was set up to be answered, and passed on alone it says the opposite of the article.
 */
internal object Turns {
    private const val OPENING = "^[\\s\"“”„«»‘'(\\[–—-]*"

    private val Turn =
        Regex(
            OPENING + "(?:" +
                "(?:(?:and )?(?:but|yet)|however|instead|except|nevertheless|nonetheless|unfortunately|sadly|alas|actually|then again|" +
                "that said|even so|on the contrary|far from it|if only|think again|still|only (?:it|they|he|she|that)|" +
                "in (?:reality|practice|truth)|not (?:so|quite|really|exactly|true|necessarily|any ?more|always|at all|everyone|" +
                "everybody)|" +
                "(?:that|this|it)(?:[’']s| is| was) not|(?:that|this|it) (?:is|was)n[’']t|" +
                "and (?:this|that|it) is (?:exactly |precisely |also )*(?:what|where|the problem|the trouble)|or so (?:i|we|they|he|" +
                "she|it|the)|so (?:said|says|goes)|" +
                "there(?:[’']s| is| are) (?:just |only )?(?:one|a|two) (?:big |small |obvious )?(?:problems?|catch|snag|exceptions?)|" +
                "(?:and |but )?(?:the|one|a) (?:(?:big|bigger|biggest|real|only|main|obvious|other) )?(?:trouble|problem|catch|snag|" +
                "reality|truth|" +
                "difficulty|downside|drawback|rub|exception|irony) (?:is|was|here|with|for|being))\\b|" +
                "(?:no|wrong|nonsense|hardly|well)[,.!])",
            RegexOption.IGNORE_CASE,
        )

    /** "The records, however, say…" */
    private val LaterTurn = Regex("^[^.!?]{1,60}, (?:however|though|alas|by contrast),", RegexOption.IGNORE_CASE)

    /** "But is that right?" and "Are they right?" */
    private val Doubts =
        Regex(
            "\\b(?:are they|is it|is that|is this|was it|was that|were they|does it|do they) (?:really |actually |even )?" +
                "(?:right|true|so|real|work|correct|accurate)\\b[^?]{0,60}\\?",
            RegexOption.IGNORE_CASE,
        )

    /** "That is what the minister said" tells whose words the last ones were. */
    private val NamesAnother =
        Regex(
            OPENING + "(?:that|this|such|so)(?:[’']s| is| was| are| were)?,? (?:at least,? )?(?:(?:what|how|the (?:view|claim|" +
                "argument|line|idea|story|theory|pitch) of)\\b" +
                "[^.!?]{0,60}?\\b(?:said|says?|told|believed?|believes|thinks?|thought|claim(?:s|ed)?|argue[sd]?|put it|goes|sees?|" +
                "saw)\\b|said\\b|says\\b)",
            RegexOption.IGNORE_CASE,
        )

    /** Not only the last sentence but all that led up to it is refused. */
    private val Denial =
        Regex(
            OPENING + "(?:" +
                "(?:that|this|it|all of (?:this|that)|none of (?:this|that|it|these))(?:[’']s| is| was| are)(?: \\p{L}+)? " +
                "(?:wrong|false|untrue|nonsense|not (?:true|so|the case|right)|a (?:myth|mistake|lie|misreading|misconception|fallacy)|" +
                "mistaken|misleading|impossible|absurd)|none of (?:this|that|it) is (?:true|right|so|real|the case)|" +
                "it (?:is|was)n[’']t (?:true|so|the case|right)|(?:this|that) (?:is|was)n[’']t (?:true|so|the case|right)|" +
                "i (?:do not|don[’']t|no longer) (?:think|believe|agree|buy)|i (?:disagree|doubt)|" +
                "i think (?:this|that|it|they)(?:[’']s| is| are| was)(?: \\p{L}+)? (?:wrong|false|not|im\\p{L}+|un\\p{L}+|mis\\p{L}+)|" +
                "(?:he|she|they)(?:[’'](?:s|re)| is| are| was| were)(?: \\p{L}+)? (?:wrong|mistaken|lying)|" +
                "the (?:records?|numbers?|data|facts?|figures|evidence|research|studies|science|results?)(?: \\p{L}+)? " +
                "(?:says?|tells?|shows?|suggests?|points?|proves?) (?:otherwise|a different|the opposite|something else|another)|" +
                "nothing could be further|(?:quite )?the opposite)\\b",
            RegexOption.IGNORE_CASE,
        )

    /** The commonest words for "but" in other languages. A space or comma follows; \b fails after some letters. */
    private val OtherTurn =
        Regex(
            OPENING + "(?:(?:aber|doch|jedoch|allerdings|dennoch|trotzdem|leider|nein|das stimmt nicht|das ist falsch|" +
                "mais|pourtant|cependant|toutefois|hélas|en réalité|non|c[’']est faux|" +
                "pero|sin embargo|no obstante|en realidad|es falso|mas|porém|contudo|no entanto|" +
                "ma|però|tuttavia|eppure|maar|echter|toch|men|ale|jednak|но|однако|але|ama|ancak|fakat|tetapi|namun|" +
                "लेकिन|मगर|परंतु|परन्तु|किंतु|किन्तु|हालाँकि|हालांकि|그러나|하지만|لكن|ولكن)(?=[\\s,.!:،]|$)|" +
                "しかし|だが|ところが|でも|けれど|とはいえ|ただし|但是|但|然而|可是|不过|不過|แต่)",
            RegexOption.IGNORE_CASE,
        )

    /** German puts it after the verb: "Das ist aber falsch". */
    private val OtherLaterTurn =
        Regex("^(?:\\S+ ){1,4}(?:aber|jedoch|allerdings|dennoch|pourtant|cependant|sin embargo|però|" +
            "echter)(?=[\\s,.])", RegexOption.IGNORE_CASE)

    /** Whether [next] answers the sentence before it. */
    fun answers(
        next: String,
        isEnglish: Boolean,
    ): Boolean =
        if (isEnglish) {
            Turn.containsMatchIn(next) || LaterTurn.containsMatchIn(next) || Doubts.containsMatchIn(next) ||
                NamesAnother.containsMatchIn(next) || Denial.containsMatchIn(next)
        } else {
            OtherTurn.containsMatchIn(next) || OtherLaterTurn.containsMatchIn(next)
        }

    fun denies(
        next: String,
        isEnglish: Boolean,
    ): Boolean = isEnglish && Denial.containsMatchIn(next)
}
