package org.crux.ui.route

import kotlinx.collections.immutable.persistentMapOf
import org.crux.model.AccountType
import org.crux.model.MicroBlogKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeeplinkRouteTest {
    private val activeAccountType = AccountType.Specific(MicroBlogKey("active", "example.com"))

    @Test
    fun testLogin() {
        val route = DeeplinkRoute.Login
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        if (route != parsed) {
            println("FAILURE DEBUG: Expected=$route, Actual=$parsed, URI=$uri")
        }
        assertEquals(route, parsed)
    }

    @Test
    fun testRelogin() {
        val route =
            DeeplinkRoute.Relogin(
                accountKey = MicroBlogKey("expired", "example.com"),
                platformId = "Mastodon",
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        if (route != parsed) {
            println("FAILURE DEBUG: Expected=$route, Actual=$parsed, URI=$uri")
        }
        assertEquals(route, parsed)
    }

    @Test
    fun testStatusDetail() {
        val route =
            DeeplinkRoute.Status.Detail(
                statusKey = MicroBlogKey("status123", "example.com"),
                accountType = activeAccountType,
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testGalleryDetail() {
        val route =
            DeeplinkRoute.Gallery.Detail(
                statusKey = MicroBlogKey("status123", "example.com"),
                accountType = activeAccountType,
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testStatusAltText() {
        val route = DeeplinkRoute.Status.AltText(text = "Some alt text")
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testStatusDeleteConfirm() {
        val route =
            DeeplinkRoute.Status.DeleteConfirm(
                statusKey = MicroBlogKey("delStatus", "example.com"),
                accountType = activeAccountType,
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testRssDetail() {
        val route = DeeplinkRoute.Rss.Detail(url = "https://example.com/rss")
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testSearch() {
        val route =
            DeeplinkRoute.Search(
                accountType = activeAccountType,
                query = "kotlin",
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testComposeNew() {
        val route = DeeplinkRoute.Compose.New
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testComposeReply() {
        val route =
            DeeplinkRoute.Compose.Reply(
                accountKey = MicroBlogKey("acc1", "example.com"),
                statusKey = MicroBlogKey("statusR", "example.com"),
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testComposeQuote() {
        val route =
            DeeplinkRoute.Compose.Quote(
                accountKey = MicroBlogKey("acc1", "example.com"),
                statusKey = MicroBlogKey("statusQ", "example.com"),
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testMediaImage() {
        val route =
            DeeplinkRoute.Media.Image(
                uri = "https://image.com/1.jpg",
                previewUrl = "https://image.com/1_preview.jpg",
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testMediaStatusMedia() {
        val route =
            DeeplinkRoute.Media.StatusMedia(
                statusKey = MicroBlogKey("stMedia", "example.com"),
                accountType = activeAccountType,
                index = 2,
                preview = "preview_data",
                aspectRatio = 9f / 30f,
                previewIsImage = false,
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testMediaPodcast() {
        val route =
            DeeplinkRoute.Media.Podcast(
                accountType = activeAccountType,
                id = "podcast123",
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testProfileUser() {
        val route =
            DeeplinkRoute.Profile.User(
                accountType = activeAccountType,
                userKey = MicroBlogKey("userP", "example.com"),
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testProfileUserNameWithHost() {
        val route =
            DeeplinkRoute.Profile.UserNameWithHost(
                accountType = activeAccountType,
                userName = "user",
                host = "example.com",
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testDeepLinkAccountPicker() {
        val route =
            DeeplinkRoute.DeepLinkAccountPicker(
                originalUrl = "https://original.com",
                data =
                    persistentMapOf(
                        MicroBlogKey("acc1", "host1") to DeeplinkRoute.Login,
                    ),
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testBrowser() {
        val route = DeeplinkRoute.Browser(url = "https://example.com/story?id=1#part")
        assertEquals(route, DeeplinkRoute.parse(route.toUri()))
        assertEquals(Route.Browser(route.url), Route.parse(route.toUri()), "it opens Crux's own browser")
    }

    @Test
    fun testPostFromArticle() {
        val route = DeeplinkRoute.Status.PostFromArticle(key = "1f2e", title = "An essay", url = "https://example.com/essay")
        assertEquals(route, DeeplinkRoute.parse(route.toUri()))
        assertEquals(Route.Status.PostFromArticle(route.key, route.title, route.url), Route.parse(route.toUri()))
    }

    @Test
    fun testOpenLinkDirectly() {
        val route = DeeplinkRoute.OpenLinkDirectly(url = "https://direct.com")
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testEditUserList() {
        val route =
            DeeplinkRoute.EditUserList(
                accountKey = MicroBlogKey("acc1", "host1"),
                userKey = MicroBlogKey("user1", "host1"),
            )
        val uri = route.toUri()
        val parsed = DeeplinkRoute.parse(uri)
        assertEquals(route, parsed)
    }

    @Test
    fun testInvalidUri() {
        assertNull(DeeplinkRoute.parse("invalid://uri"))
        assertNull(DeeplinkRoute.parse("crux://invalid_hex"))
    }

    @Test
    fun testOnlyCruxSchemeIsAccepted() {
        val route = DeeplinkRoute.Login
        val cruxUri = route.toUri()
        assertEquals(true, cruxUri.startsWith("crux://"))
        val prismUri = cruxUri.replace("crux://", "prism://")
        val flareUri = cruxUri.replace("crux://", "flare://")
        assertEquals(route, DeeplinkRoute.parse(cruxUri))
        assertNull(DeeplinkRoute.parse(prismUri))
        assertNull(DeeplinkRoute.parse(flareUri))
        assertEquals(true, DeeplinkRoute.isDeeplink(cruxUri))
        assertEquals(false, DeeplinkRoute.isDeeplink(prismUri))
        assertEquals(false, DeeplinkRoute.isDeeplink(flareUri))
    }

    @Test
    fun testLoginJson() {
        val route = DeeplinkRoute.Login
        val json =
            kotlinx.serialization.json.Json
                .encodeToString(DeeplinkRoute.serializer(), route)
        val parsed =
            kotlinx.serialization.json.Json
                .decodeFromString(DeeplinkRoute.serializer(), json)
        assertEquals(route, parsed)
    }
}
