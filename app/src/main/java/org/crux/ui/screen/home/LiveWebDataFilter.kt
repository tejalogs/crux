package org.crux.ui.screen.home

/**
 * X marks every ad in its own data, because its app has to: it counts ad views and keeps ads apart
 * from each other. The signed-in mobile site calls the mark promotedMetadata (seen on a reply ad,
 * December 2026: item.itemContent.promotedMetadata), the newer signed-out app promoted_metadata, and
 * an ordinary post may carry it as null. A row whose mark has a value is an ad, wherever it sits.
 */
private const val X_AD_MARK = "[\"promoted_metadata\",\"promotedMetadata\"]!=null"

/**
 * More marked rows than this in one answer means X changed what the mark means; the answer is then
 * left whole rather than risk an empty page.
 */
private const val X_MAX_ADS_PER_ANSWER = 12

/** Where X lists rows: a timeline's entries, a thread's items, and items added to a thread later. */
private const val X_ROWS = "[\"items\",\"module_items\",\"moduleItems\"]"

/** Every answer of X's data API. */
private const val X_GRAPHQL = "graphql"

/** The answer that holds a post's replies, where reply ads sit alone in their own thread. */
private const val X_REPLIES = "/TweetDetail"

/** Header image prompts are ads with no mark at all; only their row id says so. */
private const val X_HEADER_AD_ID = "\"header-image-prompt-ad-\""

private fun capped(
    find: String,
    then: String = find,
): String = "$find{,$X_MAX_ADS_PER_ANSWER};\$$then"

/** One step of the filter: what goes, in which answers, and whether every place it finds is one ad. */
private data class XAdStep(
    val query: String,
    val matches: String,
    val url: String = X_GRAPHQL,
    val oneAdEach: Boolean = true,
)

private val X_AD_STEPS: List<XAdStep> =
    run {
        val emptyThread = "..entries[?.content.items.length==0]"
        val adRow = "..$X_ROWS[?..$X_AD_MARK]"
        val adEntry = "..entries[?..$X_AD_MARK]"
        val marked = "/\"promoted_?[mM]etadata\":\\{/"
        val header = "/\"entry_?[iI]d\":\"header-image-prompt-ad-/"
        val replies = "/\"entry_?[iI]d\":\"conversationthread-/"
        listOf(
            XAdStep(capped(adRow), marked),
            // Only a post's replies: elsewhere X can send an empty module of its own.
            XAdStep(capped(emptyThread), replies, X_REPLIES, oneAdEach = false),
            XAdStep(capped(adRow, capped(adEntry)), marked),
            XAdStep(capped("..entries[?.entryId^=$X_HEADER_AD_ID]"), header),
            XAdStep(capped("..entries[?.entry_id^=$X_HEADER_AD_ID]"), header),
        )
    }

/** The steps whose every removal is one ad, by their query: these are counted (see [withAdCount]). */
internal val X_AD_ROW_QUERIES: Set<String> = X_AD_STEPS.filter { it.oneAdEach }.map { it.query }.toSet()

/**
 * Takes X's ads out of its data before the page draws them, with uBlock Origin's own json-edit
 * scriptlets (see [ScriptletCatalog]), the way Brave and uBlock Origin do. In order:
 * 1. ad rows inside a thread or module (a reply ad), so a thread with one ad keeps its other replies;
 * 2. threads step 1 left empty: a reply ad usually sits alone in its own thread, which goes with it
 *    rather than stay as an empty thread X never sends (a thread that only starts with an ad keeps
 *    its real replies);
 * 3. whole ad rows, but only if step 1 was not skipped for having too many, so a thread is never
 *    dropped for the replies inside it;
 * 4. header image prompt ads, by row id, in both spellings.
 * Every step leaves an answer whole when more than [X_MAX_ADS_PER_ANSWER] rows match. It reads what X
 * sends back on fetch and XMLHttpRequest, and what the page reads from its own HTML with JSON.parse;
 * it never changes, adds or blocks a request.
 */
internal val X_AD_SCRIPTLETS: List<String> =
    X_AD_STEPS.flatMap { (query, matches, url) ->
        listOf(
            "json-edit-fetch-response, '$query', propsToMatch, $url",
            "json-edit-xhr-response, '$query', propsToMatch, $url",
            "json-edit, '$query', matches, $matches",
        )
    }
