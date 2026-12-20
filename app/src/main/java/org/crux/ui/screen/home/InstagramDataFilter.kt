package org.crux.ui.screen.home

/**
 * Instagram keeps the ads it slots between stories and between Reels in their own lists, apart from
 * people's posts: data.xdt_injected_story_units.ad_media_items and
 * data.xdt_injected_reels_units.ad_media_items. Its own Reels code reads the list as
 * `ad_media_items ?? []`, so a missing list means no ads and nothing else changes.
 */
private const val INSTAGRAM_INJECTED_AD_FIELDS =
    "data.xdt_injected_story_units.ad_media_items data.xdt_injected_reels_units.ad_media_items"

/**
 * Takes story and Reels ads out of what the page reads with JSON.parse, which is how Instagram reads
 * this data. The story path is uBlock Origin's own rule
 * (`instagram.com##+js(json-prune, data.xdt_injected_story_units.ad_media_items)` in uBlock filters,
 * as Brave runs it). The Reels path is the narrower form of AdGuard's
 * `json-prune, data.xdt_injected_reels_units` (AdGuard Base, November 2026), as the Stands ad
 * blocker writes it. Only those two lists go; the answer itself, every request and every other
 * field stay as they are.
 */
internal val INSTAGRAM_STORY_REEL_AD_SCRIPTLETS: List<String> = listOf("json-prune, $INSTAGRAM_INJECTED_AD_FIELDS")

/** The home feed's batch of posts, as Instagram names it in its data. */
private const val INSTAGRAM_FEED = "xdt_api__v1__feed__timeline__connection"

/**
 * Where the first batch sits in the data the page reads from its own HTML: a prefetched Relay
 * result inside Instagram's ScheduledServerJS envelope (the path open-source cleaners such as
 * hoangvanlinh/AdsBlock match). Later batches are a plain answer whose data holds the feed.
 */
private const val INSTAGRAM_PAGE_RESULTS = "\$.require[*][*][*].__bbox.require[*][*][*].__bbox.result"

/**
 * More posts marked as ads than this in what the page reads at once means Instagram changed what the
 * mark means; that data is then left whole, and the feed's hide rules still apply.
 */
private const val INSTAGRAM_MAX_FEED_ADS = 5

/**
 * The feed rule for batches held under [holders] (each one a data object holding the feed). Ads go
 * only from a batch that keeps at least one post with "ad": null, so no batch is ever left empty and a
 * post with no ad field at all is never taken for an ad.
 */
private fun instagramFeedQuery(holders: String): String {
    val ads = "$INSTAGRAM_FEED.edges[?@.node.ad!=null]"
    val withPeople = "[?@.$INSTAGRAM_FEED.edges[?@.node.ad==null]]"
    return "v2:$holders.data.$ads{,$INSTAGRAM_MAX_FEED_ADS};$holders$withPeople.$ads"
}

/**
 * Takes sponsored posts out of the home feed data before Instagram draws them, so no gap is left
 * where a hidden ad sat in its scrolling list. Crux's own rule, in uBlock Origin's json-edit
 * (JSONPath v2), on the shape open-source Instagram cleaners use (debloat-instagram drops posts whose
 * node.ad is not null): people's posts carry "ad": null, ads carry an object. Two calls, one for later
 * batches (an answer whose data holds the feed) and one for the first batch inside the page's own
 * HTML; both read only those fixed places, never the whole tree, and only text that names the feed.
 * In each batch, ads go only when
 * 1. the batch keeps at least one post with "ad": null (an empty batch makes Instagram say you follow
 *    nobody and stop loading more);
 * 2. no more than [INSTAGRAM_MAX_FEED_ADS] posts are marked in what the page reads at once.
 * Anywhere else, or in any other shape, the data is left as sent and the ads are left to the hide
 * rules.
 */
internal val INSTAGRAM_FEED_AD_SCRIPTLETS: List<String> =
    listOf("\$", INSTAGRAM_PAGE_RESULTS).map { holders ->
        "json-edit, '${instagramFeedQuery(holders)}', matches, $INSTAGRAM_FEED"
    }
