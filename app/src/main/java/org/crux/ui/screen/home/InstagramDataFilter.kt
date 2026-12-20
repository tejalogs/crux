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

/** Every batch of home feed posts, whether the page reads it from its own HTML or from a later answer. */
private const val INSTAGRAM_FEED_EDGES = "$..xdt_api__v1__feed__timeline__connection.edges"

/**
 * More posts marked as ads than this in what the page reads at once means Instagram changed what the
 * mark means; that data is then left whole, and the feed's hide rules still apply.
 */
private const val INSTAGRAM_MAX_FEED_ADS = 5

/**
 * Takes sponsored posts out of the home feed data before Instagram draws them, so no gap is left
 * where a hidden ad sat in its scrolling list. Crux's own rule, in uBlock Origin's json-edit
 * (JSONPath v2), on the shape open-source Instagram cleaners use (debloat-instagram drops posts whose
 * node.ad is not null): people's posts carry "ad": null, ads carry an object. It runs only when
 * 1. at least one post with "ad": null is there, so a batch is never left empty (an empty batch makes
 *    Instagram say you follow nobody and stop loading more), and a post with no ad field at all is
 *    never taken for an ad;
 * 2. no more than [INSTAGRAM_MAX_FEED_ADS] posts are marked.
 * It reads only what the page parses with JSON.parse, and only text that names the feed.
 */
internal val INSTAGRAM_FEED_AD_SCRIPTLETS: List<String> =
    run {
        val people = "$INSTAGRAM_FEED_EDGES[?@.node.ad==null]"
        val ads = "$INSTAGRAM_FEED_EDGES[?@.node.ad!=null]"
        listOf("json-edit, 'v2:$people{1,};$ads{,$INSTAGRAM_MAX_FEED_ADS};$ads', matches, xdt_api__v1__feed__timeline__connection")
    }
