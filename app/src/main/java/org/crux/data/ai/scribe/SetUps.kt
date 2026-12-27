package org.crux.data.ai.scribe

/**
 * English only: sentences a writer does not stand behind as they read. They tell what others hold,
 * try out a thought, or were true on the day they were written.
 */
internal object SetUps {
    private const val START = "^[\"“‘'(\\[]*"
    private const val HOLD = "(?:think|believe|say|assume|argue|claim|suppose|insist|suspect|imagine|contend|complain|maintain)"
    private const val OFTEN = "(?:often|widely|commonly|usually|generally|sometimes|frequently|long|typically|routinely|popularly|" +
        "traditionally)"

    /** "Many people think…", "is often seen as…", "critics say…", "you could argue…". */
    private val OthersView =
        Regex(
            START + "(?:many|most|some|lots of|a lot of|plenty of|countless|several|other|certain|" +
                "a few)(?: of)?(?: \\p{L}+){0,3}? (?:have )?(?:long )?" + HOLD + "\\b|" +
                "\\b(?:people|folks|everyone|everybody) (?:have |has )?(?:been |often |always |also |still |like to |tend to |will )*" +
                "(?:(?:claim|say|think|argu|assum|believ)ing|" + HOLD + "|thinks|believes|says|assumes|knows)\\b|" +
                "\\bit (?:is|was|has been) (?:" + OFTEN + " )?(?:been )?(?:said|believed|assumed|thought|claimed|argued|held|" +
                "supposed) (?:that|to)\\b|" +
                "\\b(?:is|are|was|were|been) " + OFTEN + " (?:attributed|seen|thought|believed|considered|assumed|regarded|" +
                "described|portrayed|" +
                "viewed|said|called|hailed|blamed|depicted|credited|touted|presented|treated|dismissed|framed)\\b|" +
                "\\b(?:is|are|was|were) (?:seen|regarded|viewed) as\\b|\\b(?:is|are|was|were) (?:supposed|thought|believed|said) to\\b|" +
                "\\b(?:critics|skeptics|sceptics|opponents|proponents|supporters|advocates|defenders|detractors|boosters|pundits|" +
                "naysayers|" +
                "enthusiasts|cynics|commentators)(?: [^.,]{1,30})? (?:have |will |would |might |often )?" +
                "(?:said|argued|claimed|say|argue|claim|contend|insist|complain|warn|warned|believe|think|counter|maintain|point to|" +
                "call)\\b|" +
                "\\b(?:conventional|received|popular) wisdom\\b|\\b(?:common|popular) (?:belief|assumption|misconception|myth)\\b|" +
                "\\bwe(?:[’']re| are|[’']ve been| have been) (?:often |always |constantly )?told\\b|" +
                "\\byou (?:could|might|may|would|[’']d) (?:be forgiven|(?:well |also |even |reasonably )?(?:say|argue|think|expect|" +
                "assume|object|suppose|conclude))\\b|" +
                "\\b(?:supposedly|purportedly|allegedly|ostensibly)\\b|\\bpurports?\\b|" +
                "\\bthe (?:myth|notion|misconception|fallacy|claim|pitch|fantasy|cliché) (?:that|goes)\\b|" +
                "\\b(?:theory|thinking|argument|logic|story|saying|adage|aphorism|proverb|joke|reasoning) goes\\b|\\blegend has it\\b",
            RegexOption.IGNORE_CASE,
        )

    /** A possibility, a scene or a "for example", not a claim. */
    private val Guess =
        Regex(
            START + "(?:maybe|perhaps|possibly|what if|let[’']s (?:say|suppose|imagine|assume|pretend)|say you|you (?:could|might)|" +
                "picture|imagine|suppose|assume|assuming|pretend|in theory|in principle|if you(?:[’'](?:re|d|ve)| are| were| had| could)|" +
                "if (?:i|we) (?:were|had))\\b",
            RegexOption.IGNORE_CASE,
        )

    private const val MONTH_NAME =
        "(?:January|February|March|April|May|June|July|August|September|October|November|December)"
    private const val DAY = "(?:mon|tues|wednes|thurs|fri|satur|sun)day"
    private const val NEWS =
        "(?:released|announced|launched|published|unveiled|signed|died|voted|ruled|passed|opened|closed|filed|said|revealed|" +
        "introduced|shipped|reported)"

    /** True only near the day of writing, and the post may be made weeks later. */
    private val DayOfWriting =
        Regex(
            "\\b(?:yesterday|tomorrow|tonight|right now|(?:this|last|next) (?:week|month|morning|night|evening|afternoon|weekend|$DAY)|" +
                "(?:has|have) (?:just|now)|just (?:announced|passed|released|published|launched|signed|shipped|won|dropped|came|got)|" +
                "earlier (?:this|today)|(?:hours?|days?|weeks?) ago|(?:last|past) (?:few |couple of |two |three |several |" +
                "\\d+ )?(?:hours|days|weeks)|" +
                "today[’']s (?:news|announcement|paper|episode|post|newsletter|ruling|decision|meeting|release|edition|issue)|" +
                "on $DAY)\\b|" +
                "\\b$NEWS\\b[^.]{0,80}\\btoday\\b|\\btoday,? $NEWS\\b|^today(?: is\\b|,? (?:$MONTH_NAME|\\d))",
            RegexOption.IGNORE_CASE,
        )
    private const val MONTH =
        "(?:$MONTH_NAME|(?:Jan|Feb|Aug|Sept?|Oct|Nov|Dec)\\.)"
    private val TodayWithDate = Regex("^today,? (?:is )?(?:the )?$MONTH_NAME \\d{1,2}(?:st|nd|rd|th)?,? \\d{4}", RegexOption.IGNORE_CASE)
    private val FullDate = Regex("\\b$MONTH \\d{1,2}(?:st|nd|rd|th)?,? \\d{4}\\b|\\b\\d{1,2} $MONTH \\d{4}\\b")

    /** "Socrates argues that…": true as a report, and only somebody's claim without it. */
    private val Reported =
        Regex(
            "^([^.;:“\"]{2,70}?),? (?:has |have |had |once |also )?(?:says?|said|claims?|claimed|argues?|argued|contends?|contended|" +
                "insists?|insisted|maintains?|maintained|alleges?|alleged|asserts?|asserted|boasts?|boasted|believes?|believed)(?: that)? (?!against|for|over)",
        )

    /** Refused outright, in the writer's own voice and in a quotation alike. */
    fun isSetUp(text: String): Boolean =
        OthersView.containsMatchIn(text) || Guess.containsMatchIn(text) ||
            DayOfWriting.containsMatchIn(text) && !FullDate.containsMatchIn(text.replaceFirst(TodayWithDate, ""))

    /** Who [text] says holds the view; null when it reports nobody. */
    fun reporter(text: String): String? = Reported.find(text)?.groupValues?.get(1)
}
