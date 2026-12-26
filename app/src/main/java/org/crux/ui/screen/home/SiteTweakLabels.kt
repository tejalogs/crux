package org.crux.ui.screen.home

import androidx.annotation.StringRes
import org.crux.R

/** How the switches of a site are grouped wherever they are shown, in this order. */
internal enum class TweakGroup(
    @StringRes val titleRes: Int,
) {
    Ads(R.string.web_tweak_group_ads),
    ShortVideo(R.string.web_tweak_group_short_video),
    Suggestions(R.string.web_tweak_group_suggestions),
    Prompts(R.string.web_tweak_group_prompts),
}

internal val SiteTweak.group: TweakGroup
    get() =
        when (this) {
            SiteTweak.InstagramAds,
            SiteTweak.InstagramStoryReelAdData,
            SiteTweak.InstagramFeedAdData,
            SiteTweak.XPromoted,
            SiteTweak.XFilterAdData,
            SiteTweak.XPaidPartnerships,
            SiteTweak.XPromoReplies,
            SiteTweak.LinkedInPromoted,
            SiteTweak.RedditPromoted,
            -> TweakGroup.Ads

            SiteTweak.InstagramReels,
            SiteTweak.InstagramHideVideos,
            SiteTweak.XVideoViewer,
            SiteTweak.XHideVideos,
            -> TweakGroup.ShortVideo

            SiteTweak.InstagramOpenOnFollowing,
            SiteTweak.InstagramSuggested,
            SiteTweak.InstagramExplore,
            SiteTweak.InstagramStories,
            SiteTweak.XOpenOnFollowing,
            SiteTweak.XHideForYou,
            SiteTweak.XWhoToFollow,
            SiteTweak.XTrends,
            SiteTweak.XDiscoverMore,
            SiteTweak.XSpaces,
            SiteTweak.LinkedInSuggested,
            SiteTweak.LinkedInNews,
            SiteTweak.RedditRecommended,
            SiteTweak.RedditTrending,
            SiteTweak.MastodonTrending,
            -> TweakGroup.Suggestions

            SiteTweak.InstagramAppPrompts,
            SiteTweak.InstagramAi,
            SiteTweak.XPremiumGrok,
            SiteTweak.XAppPrompts,
            SiteTweak.LinkedInPremium,
            SiteTweak.LinkedInAppPrompts,
            SiteTweak.LinkedInAi,
            SiteTweak.LinkedInJobsAndGames,
            SiteTweak.RedditNags,
            SiteTweak.RedditAi,
            SiteTweak.RedditUnblurNsfw,
            -> TweakGroup.Prompts
        }

@StringRes
internal fun SiteTweak.labelRes(): Int =
    when (this) {
        SiteTweak.InstagramAds -> R.string.web_tweak_instagram_ads
        SiteTweak.InstagramSuggested -> R.string.web_tweak_instagram_suggested
        SiteTweak.InstagramAppPrompts -> R.string.web_tweak_instagram_app_prompts
        SiteTweak.InstagramReels -> R.string.web_tweak_instagram_reels
        SiteTweak.InstagramExplore -> R.string.web_tweak_instagram_explore
        SiteTweak.InstagramAi -> R.string.web_tweak_instagram_ai
        SiteTweak.InstagramStories -> R.string.web_tweak_instagram_stories
        SiteTweak.XPromoted -> R.string.web_tweak_x_promoted
        SiteTweak.XWhoToFollow -> R.string.web_tweak_x_who_to_follow
        SiteTweak.XTrends -> R.string.web_tweak_x_trends
        SiteTweak.XPremiumGrok -> R.string.web_tweak_x_premium_grok
        SiteTweak.XSpaces -> R.string.web_tweak_x_spaces
        SiteTweak.XAppPrompts -> R.string.web_tweak_x_app_prompts
        SiteTweak.XHideForYou -> R.string.web_tweak_x_hide_for_you
        SiteTweak.LinkedInPromoted -> R.string.web_tweak_linkedin_promoted
        SiteTweak.LinkedInSuggested -> R.string.web_tweak_linkedin_suggested
        SiteTweak.LinkedInPremium -> R.string.web_tweak_linkedin_premium
        SiteTweak.LinkedInAppPrompts -> R.string.web_tweak_linkedin_app_prompts
        SiteTweak.LinkedInNews -> R.string.web_tweak_linkedin_news
        SiteTweak.LinkedInAi -> R.string.web_tweak_linkedin_ai
        SiteTweak.LinkedInJobsAndGames -> R.string.web_tweak_linkedin_games
        SiteTweak.RedditPromoted -> R.string.web_tweak_reddit_promoted
        SiteTweak.RedditNags -> R.string.web_tweak_reddit_nags
        SiteTweak.RedditRecommended -> R.string.web_tweak_reddit_recommended
        SiteTweak.RedditAi -> R.string.web_tweak_reddit_ai
        SiteTweak.RedditTrending -> R.string.web_tweak_reddit_trending
        SiteTweak.RedditUnblurNsfw -> R.string.web_tweak_reddit_unblur_nsfw
        SiteTweak.MastodonTrending -> R.string.web_tweak_mastodon_trending
        SiteTweak.XDiscoverMore -> R.string.web_tweak_x_discover_more
        SiteTweak.XHideVideos -> R.string.web_tweak_x_hide_videos
        SiteTweak.InstagramHideVideos -> R.string.web_tweak_instagram_hide_videos
        SiteTweak.XFilterAdData -> R.string.web_tweak_x_filter_ad_data
        SiteTweak.InstagramStoryReelAdData -> R.string.web_tweak_instagram_story_reel_ad_data
        SiteTweak.InstagramFeedAdData -> R.string.web_tweak_instagram_feed_ad_data
        SiteTweak.XPromoReplies -> R.string.web_tweak_x_promo_replies
        SiteTweak.XPaidPartnerships -> R.string.web_tweak_x_paid_partnerships
        SiteTweak.XVideoViewer -> R.string.web_tweak_x_video_viewer
        SiteTweak.XOpenOnFollowing -> R.string.web_tweak_x_open_on_following
        SiteTweak.InstagramOpenOnFollowing -> R.string.web_tweak_instagram_open_on_following
    }

@StringRes
internal fun SiteTweak.descriptionRes(): Int? =
    when (this) {
        SiteTweak.InstagramSuggested -> R.string.web_tweak_instagram_suggested_description
        SiteTweak.XHideForYou -> R.string.web_tweak_x_hide_for_you_description
        SiteTweak.XDiscoverMore -> R.string.web_tweak_x_discover_more_description
        SiteTweak.XHideVideos -> R.string.web_tweak_x_hide_videos_description
        SiteTweak.InstagramHideVideos -> R.string.web_tweak_instagram_hide_videos_description
        SiteTweak.XFilterAdData -> R.string.web_tweak_x_filter_ad_data_description
        SiteTweak.InstagramStoryReelAdData -> R.string.web_tweak_instagram_story_reel_ad_data_description
        SiteTweak.InstagramFeedAdData -> R.string.web_tweak_instagram_feed_ad_data_description
        SiteTweak.XPromoReplies -> R.string.web_tweak_x_promo_replies_description
        SiteTweak.RedditUnblurNsfw -> R.string.web_tweak_reddit_unblur_nsfw_description
        SiteTweak.InstagramReels -> R.string.web_tweak_instagram_reels_description
        SiteTweak.LinkedInSuggested -> R.string.web_tweak_linkedin_suggested_description
        SiteTweak.XPaidPartnerships -> R.string.web_tweak_x_paid_partnerships_description
        SiteTweak.XVideoViewer -> R.string.web_tweak_x_video_viewer_description
        SiteTweak.XOpenOnFollowing -> R.string.web_tweak_x_open_on_following_description
        SiteTweak.InstagramOpenOnFollowing -> R.string.web_tweak_instagram_open_on_following_description
        else -> null
    }
