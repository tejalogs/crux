package org.crux.ui.screen.home

import android.content.Context
import android.content.SharedPreferences
import org.crux.data.readinglist.DEFAULT_BOOKMARK_FOLDER_ID
import org.crux.data.readinglist.ReadingListItem
import org.crux.ui.presenter.WebPrivacyBackup
import org.crux.ui.presenter.mergedWith
import org.crux.ui.presenter.toBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class LiveWebNativeBookmarkTest {
    private lateinit var prefs: SharedPreferences

    @Before
    fun freshPrefs() {
        val context: Context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("native_bookmark_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    private val post =
        ExtractedSocialPost(
            id = "x-1",
            title = "t",
            authorName = "A",
            authorHandle = "@a",
            authorAvatarUrl = null,
            contentText = "hello",
            sourceUrl = "https://x.com/a/status/1",
            platformId = "x",
            mediaUrls = listOf("https://pbs.twimg.com/m.jpg"),
        )

    @Test
    fun defaultIsAskAndMapsToTheRightReaction() {
        assertEquals(NativeBookmarkMode.Ask, WebPrivacySettings.Default.nativeBookmarkMode)
        assertEquals(NativeBookmarkReaction.OfferSnackbar, NativeBookmarkMode.Ask.reaction())
        assertEquals(NativeBookmarkReaction.SaveSilently, NativeBookmarkMode.Always.reaction())
        assertEquals(NativeBookmarkReaction.Ignore, NativeBookmarkMode.Off.reaction())
    }

    @Test
    fun unknownOrMissingNameFallsBackToAsk() {
        assertEquals(NativeBookmarkMode.Ask, NativeBookmarkMode.fromName(null))
        assertEquals(NativeBookmarkMode.Ask, NativeBookmarkMode.fromName("Bogus"))
        assertEquals(NativeBookmarkMode.Off, NativeBookmarkMode.fromName("Off"))
    }

    @Test
    fun storePersistsModeAndMissingKeyMeansAsk() {
        assertEquals(NativeBookmarkMode.Ask, LiveWebPrivacyStore(prefs).settings.value.nativeBookmarkMode)
        LiveWebPrivacyStore(prefs).update { it.copy(nativeBookmarkMode = NativeBookmarkMode.Always) }
        assertEquals(NativeBookmarkMode.Always, LiveWebPrivacyStore(prefs).settings.value.nativeBookmarkMode)
    }

    @Test
    fun modeDoesNotChangeLiveWebConfigSoNoPageRebuild() {
        val base = WebPrivacySettings.Default
        val changed = base.copy(nativeBookmarkMode = NativeBookmarkMode.Off)
        assertEquals(base.configFor(LiveWebSite.X), changed.configFor(LiveWebSite.X))
    }

    @Test
    fun backupRoundTripsModeAndOldBackupKeepsLocalValue() {
        val local = WebPrivacySettings.Default.copy(nativeBookmarkMode = NativeBookmarkMode.Always)
        val restored =
            WebPrivacySettings.Default.mergedWith(
                WebPrivacySettings.Default.copy(nativeBookmarkMode = NativeBookmarkMode.Off).toBackup(),
            )
        assertEquals(NativeBookmarkMode.Off, restored.nativeBookmarkMode)
        assertNull(WebPrivacyBackup().nativeBookmarkMode)
        assertEquals(NativeBookmarkMode.Always, local.mergedWith(WebPrivacyBackup()).nativeBookmarkMode)
        assertEquals(
            NativeBookmarkMode.Always,
            local.mergedWith(WebPrivacyBackup(nativeBookmarkMode = "Bogus")).nativeBookmarkMode,
        )
    }

    @Test
    fun newItemGoesToDefaultFolder() {
        val item = nativeBookmarkItem(post, existing = null, nowMillis = 42L)
        assertEquals(DEFAULT_BOOKMARK_FOLDER_ID, item.folderId)
        assertEquals(42L, item.savedAtTimestamp)
        assertEquals("", item.note)
        assertEquals(post.mediaUrls, item.mediaUrls)
    }

    @Test
    fun existingItemKeepsFolderNoteAndSaveTime() {
        val existing =
            ReadingListItem(
                id = "x-1",
                title = "old",
                authorName = "A",
                contentText = "old",
                sourceUrl = "https://x.com/a/status/1",
                platformId = "x",
                savedAtTimestamp = 7L,
                folderId = "custom",
                note = "keep me",
                isRead = true,
                tags = listOf("t"),
            )
        val item = nativeBookmarkItem(post, existing, nowMillis = 42L)
        assertEquals("custom", item.folderId)
        assertEquals("keep me", item.note)
        assertEquals(7L, item.savedAtTimestamp)
        assertEquals(listOf("t"), item.tags)
        assertEquals("hello", item.contentText)
    }
}
