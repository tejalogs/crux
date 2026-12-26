package org.crux.ui.screen.home

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bars
import org.crux.R
import org.crux.data.model.tab.AllRssTimelineData
import org.crux.data.model.tab.LiveWebTimelineSpecs
import org.crux.data.model.tab.RssTimelineData
import org.crux.data.model.tab.UiTimelineTabItem
import org.crux.data.model.tab.toUiTimelineTabItem
import org.crux.rss.NativeRssTimelineSpecs
import org.crux.ui.component.FAIcon
import org.crux.ui.model.UiText
import org.crux.ui.picture.PICTURE_SMALL_PHONE
import org.crux.ui.picture.ScreenPictureTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private val storiesTab = NativeRssTimelineSpecs.allRss.candidate(data = AllRssTimelineData).toUiTimelineTabItem()

private fun feedTab(name: String): UiTimelineTabItem =
    NativeRssTimelineSpecs.rss.candidate(data = RssTimelineData("https://example.org/$name.xml"), title = UiText.Raw(name)).toUiTimelineTabItem()

/** All stories, the five sites and one feed: as many tabs as a busy dock has. */
internal val sevenDockTabs: List<UiTimelineTabItem> =
    listOf(
        storiesTab,
        LiveWebTimelineSpecs.xCandidate.toUiTimelineTabItem(),
        LiveWebTimelineSpecs.instagramCandidate.toUiTimelineTabItem(),
        LiveWebTimelineSpecs.linkedinCandidate.toUiTimelineTabItem(),
        LiveWebTimelineSpecs.redditCandidate.toUiTimelineTabItem(),
        LiveWebTimelineSpecs.mastodonCandidate.toUiTimelineTabItem(),
        feedTab("Field Notes"),
    )

/** The dock in the phone's bottom bar: the bar's height and margins, and the home screen's menu button. */
@Composable
internal fun DockInItsBar(
    tabs: List<UiTimelineTabItem>,
    selected: Int,
    modifier: Modifier = Modifier,
    onTabSelected: (Int) -> Unit = {},
    onEditTabs: () -> Unit = {},
    onOpenSiteSheet: (() -> Unit)? = {},
    siteAdCount: () -> Int = { 0 },
    onSmartReply: (() -> Unit)? = null,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Box(Modifier.height(56.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            ExpressiveHomeDockTabs(
                tabs = tabs,
                selectedTabIndex = selected,
                onTabSelected = onTabSelected,
                onReselect = {},
                onEditTabs = onEditTabs,
                drawerButton = {
                    IconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                        FAIcon(
                            FontAwesomeIcons.Solid.Bars,
                            contentDescription = LocalContext.current.getString(R.string.open_navigation_menu),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
                smartReplyAction = onSmartReply,
                onOpenBookmarks = {},
                onCollapseDock = {},
                onOpenSiteSheet = onOpenSiteSheet,
                siteAdCount = siteAdCount,
            )
        }
    }
}

/** The dock with few and many tabs, on a site and off it, with each state of the shield. */
class SiteSheetDockPicturesTest : ScreenPictureTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun freshSession() = ShowForNow.reset()

    @After
    fun leaveNothingBehind() = ShowForNow.reset()

    private fun docks(
        name: String,
        dark: Boolean = false,
    ) {
        LiveWebPrivacyStore.get(context).update { all -> all.updateSite(LiveWebSite.LinkedIn) { it.withHiding(false) } }
        ShowForNow.start(LiveWebSite.Reddit, SystemClock.elapsedRealtime())
        picture(name, dark) {
            Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Example("Stories: edit tabs stays") { DockInItsBar(sevenDockTabs, selected = 0) }
                Example("Instagram, nothing hidden yet") { DockInItsBar(sevenDockTabs, selected = 2) }
                Example("Instagram, 12 ads") { DockInItsBar(sevenDockTabs, selected = 2, siteAdCount = { 12 }) }
                Example("X with the wand, many ads") { DockInItsBar(sevenDockTabs, selected = 1, siteAdCount = { 240 }, onSmartReply = {}) }
                Example("LinkedIn, hiding is off") { DockInItsBar(sevenDockTabs, selected = 3, siteAdCount = { 5 }) }
                Example("Three tabs") { DockInItsBar(sevenDockTabs.take(3), selected = 2, siteAdCount = { 3 }) }
            }
        }
        assertSays(R.string.site_shield, "Instagram")
        assertSays(R.string.site_shield_off, "LinkedIn")
        assertSays(R.string.live_web_smart_reply)
    }

    @Composable
    private fun Example(
        what: String,
        dock: @Composable () -> Unit,
    ) {
        Column(Modifier.background(MaterialTheme.colorScheme.background)) {
            Text(what, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp, bottom = 2.dp))
            dock()
        }
    }

    @Test
    fun onAPhone() = docks("dock-phone")

    @Test
    fun onAPhoneInTheDark() = docks("dock-phone-dark", dark = true)

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun onASmallPhone() = docks("dock-small")

    @Test
    @Config(qualifiers = PICTURE_SMALL_PHONE)
    fun onASmallPhoneWithLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        docks("dock-small-large-text")
    }
}
