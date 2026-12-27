package org.crux.ui.presenter

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import org.crux.common.JSON
import org.crux.data.datastore.model.AppSettings
import org.crux.data.datastore.model.withoutApiKeys
import org.crux.data.model.appearance.AppearanceBag
import org.crux.data.model.tab.TabSettingsV2
import org.crux.data.privacy.PrivacySettingsRepository
import org.crux.data.readinglist.BookmarkFolder
import org.crux.data.readinglist.ReadingListItem
import org.crux.data.readinglist.ReadingListRepository
import org.crux.data.repository.SettingsRepository
import org.crux.di.koinInject
import org.crux.rss.RssPreferences
import org.crux.rss.RssRepository
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.calm.CalmSettings
import org.crux.ui.screen.home.calm.CalmSettingsStore

@Serializable
internal data class CruxBackupPayload(
    val version: Int = 3,
    val appSettings: AppSettings? = null,
    val appearanceBag: AppearanceBag? = null,
    val tabSettingsV2: TabSettingsV2? = null,
    val opmlXml: String? = null,
    val readingList: List<ReadingListItem> = emptyList(),
    val bookmarkFolders: List<BookmarkFolder> = emptyList(),
    val privacy: PrivacyBackup? = null,
    val webPrivacy: WebPrivacyBackup? = null,
    val calm: CalmSettings? = null,
    /** Null in older backups, so the local value is kept. */
    val hideSponsoredFeedPosts: Boolean? = null,
)

/** Largest backup, in bytes, that import accepts; export warns when it writes a bigger one. */
internal const val MAX_BACKUP_BYTES: Int = 32 * 1024 * 1024

/** Encoded backup plus whether the reading list had to be left out because it could not be loaded. */
public class ExportResult(
    public val json: String,
    public val readingListMissing: Boolean,
)

public class ExportDataPresenter : PresenterBase<ExportDataPresenter.State>() {
    private val context: Context by koinInject()
    private val settingsRepository: SettingsRepository by koinInject()
    private val readingListRepository: ReadingListRepository by koinInject()
    private val privacyRepository: PrivacySettingsRepository by koinInject()

    @Immutable
    public interface State {
        public suspend fun export(): ExportResult
    }

    @Composable
    override fun body(): State =
        object : State {
            override suspend fun export(): ExportResult {
                val appSettings = settingsRepository.appSettings.first()
                val appearance = settingsRepository.appearanceBag.first()
                val tabs = settingsRepository.tabSettingsV2.first()
                val opml = RssRepository.get(context).exportOpml()
                val payload =
                    CruxBackupPayload(
                        appSettings = appSettings.withoutApiKeys(),
                        appearanceBag = appearance,
                        tabSettingsV2 = tabs,
                        opmlXml = opml,
                        readingList = readingListRepository.items.value,
                        bookmarkFolders = readingListRepository.folders.value,
                        privacy = privacyRepository.loadOnceOrThrow().toBackup(),
                        webPrivacy = LiveWebPrivacyStore.get(context).settings.value.toBackup(),
                        calm = CalmSettingsStore.get(context).settings.value,
                        hideSponsoredFeedPosts = RssPreferences.get(context).hideSponsored.value,
                    )
                return ExportResult(
                    json = JSON.encodeToString(CruxBackupPayload.serializer(), payload),
                    readingListMissing = readingListRepository.itemsLoadProblem.value != null,
                )
            }
        }
}
