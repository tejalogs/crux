package org.crux.data.model.tab

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToHexString
import kotlinx.serialization.protobuf.ProtoBuf
import org.crux.ui.model.UiIcon
import org.crux.ui.model.UiStrings
import org.crux.ui.model.asText
import org.crux.ui.model.asType

/**
 * Crux: the home pill each platform owns. Platform names are the `CruxPlatform` enum names, in the
 * order the UI lists them. Instagram and LinkedIn used to get an account-based pill
 * (`common.home:<key>@instagram.com`) after sign-in; those legacy pills are recognised here so they
 * can be migrated to the static ones instead of duplicated.
 */
internal class PlatformTab(
    val platform: String,
    val tab: UiTimelineTabItem,
    private val legacyIdSuffix: String? = null,
) {
    fun owns(id: String): Boolean =
        id == tab.id ||
            (legacyIdSuffix != null && id.startsWith("${TimelineSpecIds.COMMON_HOME}:") && id.endsWith(legacyIdSuffix))
}

internal fun platformTabs(): List<PlatformTab> =
    listOf(
        PlatformTab("Rss", allRssTabItem()),
        PlatformTab("X", LiveWebTimelineSpecs.xCandidate.toUiTimelineTabItem()),
        PlatformTab("Instagram", LiveWebTimelineSpecs.instagramCandidate.toUiTimelineTabItem(), "@instagram.com"),
        PlatformTab("LinkedIn", LiveWebTimelineSpecs.linkedinCandidate.toUiTimelineTabItem(), "@linkedin.com"),
        PlatformTab("Reddit", LiveWebTimelineSpecs.redditCandidate.toUiTimelineTabItem()),
        PlatformTab("Mastodon", LiveWebTimelineSpecs.mastodonCandidate.toUiTimelineTabItem()),
    )

/** The "All RSS" pill, built without the subscription module that owns the spec. */
@OptIn(ExperimentalSerializationApi::class)
internal fun allRssTabItem(): UiSourceTimelineTabItem {
    val source =
        TimelineSourceRef(
            id = "${TimelineSpecIds.RSS_ALL}:all",
            specId = TimelineSpecIds.RSS_ALL,
            title = UiStrings.AllRssFeeds.asText(),
            icon = UiIcon.Rss.asType(),
            data = ProtoBuf.encodeToHexString(AllRssTimelineData.serializer(), AllRssTimelineData),
        )
    val presentation = TimelinePresentation()
    return UiSourceTimelineTabItem(
        id = source.id,
        source = source,
        presentation = presentation,
        title = source.title,
        icon = source.icon,
        appearancePatch = presentation.appearance,
        enabled = presentation.enabled,
    )
}

/**
 * Makes the home pills match [enabledPlatforms].
 *
 *  - A disabled platform's pill (static or legacy) is removed. When [platformsToRemove] is given,
 *    only the pills of those platforms are removed, so a pill the person added in tab settings for
 *    a platform that is not in the platform list survives an unrelated platform change.
 *  - A legacy Instagram/LinkedIn account pill is replaced in place by the static one.
 *  - An enabled platform with no pill gets one appended, in platform order.
 *  - Everything else keeps its place, so the person's order and removals survive.
 *
 * The system "Home" mixed group is dropped: with only live web tabs and RSS there is nothing for
 * it to merge, so it would always be empty.
 */
internal fun syncPlatformTabs(
    current: List<UiTimelineTabItem>,
    enabledPlatforms: Set<String>,
    platforms: List<PlatformTab> = platformTabs(),
    addMissing: Boolean = true,
    platformsToAdd: Set<String> = if (addMissing) enabledPlatforms else emptySet(),
    platformsToRemove: Set<String>? = null,
): List<UiTimelineTabItem> {
    val migrated = current.mapNotNull { it.syncPlatform(enabledPlatforms, platformsToRemove, platforms) }.distinctBy { it.id }
    if (!addMissing || platformsToAdd.isEmpty()) return migrated
    val present = migrated.flatMap { it.realIds() }.toSet()
    val missing =
        platforms
            .filter { it.platform in enabledPlatforms && it.platform in platformsToAdd && it.tab.id !in present }
            .map { it.tab }
    return migrated + missing
}

/** The platforms whose pill is present in [tabs], including inside groups. */
internal fun platformsOwningTabs(
    tabs: List<UiTimelineTabItem>,
    platforms: List<PlatformTab> = platformTabs(),
): Set<String> {
    val ids = tabs.flatMap { it.realIds() }
    return platforms.filter { p -> ids.any { p.owns(it) } }.map { it.platform }.toSet()
}

/**
 * [stored] platform names plus the platforms whose pill is in [tabs], in platform order. Platforms
 * already stored stay (including names no pill owns), so this only ever adds.
 */
internal fun withOwnedPlatforms(
    stored: List<String>,
    tabs: List<UiTimelineTabItem>,
    platforms: List<PlatformTab> = platformTabs(),
): List<String> {
    val owned = platformsOwningTabs(tabs, platforms)
    val known = platforms.map { it.platform }
    return known.filter { it in stored || it in owned } + stored.filter { it !in known }
}

/**
 * Replaces each manual (non-system) group by its tabs, deduplicated by id. Crux cannot render a
 * merged group, so existing groups are shown as their children instead.
 */
internal fun flattenManualGroups(tabs: List<UiTimelineTabItem>): List<UiTimelineTabItem> =
    tabs
        .flatMap { tab ->
            if (tab is UiGroupTimelineTabItem && !tab.isSystemHomeMixedTimeline) {
                flattenManualGroups(tab.children)
            } else {
                listOf(tab)
            }
        }.distinctBy { it.id }

private fun UiTimelineTabItem.syncPlatform(
    enabledPlatforms: Set<String>,
    platformsToRemove: Set<String>?,
    platforms: List<PlatformTab>,
): UiTimelineTabItem? =
    when (this) {
        is UiSourceTimelineTabItem -> {
            val owner = platforms.firstOrNull { it.owns(id) }
            when {
                owner == null -> this
                (if (platformsToRemove != null) owner.platform in platformsToRemove else owner.platform !in enabledPlatforms) -> null
                owner.tab.id == id -> this
                else -> owner.tab
            }
        }

        is UiGroupTimelineTabItem -> {
            if (isSystemHomeMixedTimeline) {
                // Crux has no API feeds left to merge, so the combined "Home" tab only ever shows
                // nothing. Each platform has its own pill instead.
                null
            } else {
                val children = children.mapNotNull { it.syncPlatform(enabledPlatforms, platformsToRemove, platforms) }.distinctBy { it.id }
                when {
                    children.isEmpty() -> {
                        null
                    }

                    children == this.children -> {
                        this
                    }

                    else -> {
                        UiGroupTimelineTabItem(
                            id = id,
                            children = children,
                            mergePolicy = mergePolicy,
                            source = source,
                            presentation = presentation,
                            title = title,
                            icon = icon,
                            appearancePatch = appearancePatch,
                            enabled = this.enabled,
                        )
                    }
                }
            }
        }
    }

private fun UiTimelineTabItem.realIds(): List<String> =
    when (this) {
        is UiSourceTimelineTabItem -> listOf(id)
        is UiGroupTimelineTabItem -> if (isSystemHomeMixedTimeline) emptyList() else children.flatMap { it.realIds() }
    }
