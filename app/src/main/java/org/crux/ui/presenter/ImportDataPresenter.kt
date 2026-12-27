package org.crux.ui.presenter

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import org.crux.common.JSON
import org.crux.data.network.ai.withLocalAiOnly
import org.crux.data.privacy.PrivacySettingsRepository
import org.crux.data.readinglist.ReadingListRepository
import org.crux.data.repository.SettingsRepository
import org.crux.di.koinInject
import org.crux.rss.RssPreferences
import org.crux.rss.RssRepository
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.calm.CalmSettingsStore

public class ImportDataPresenter(
    private val json: String,
) : PresenterBase<ImportDataPresenter.State>() {
    private val context: Context by koinInject()
    private val settingsRepository: SettingsRepository by koinInject()
    private val readingListRepository: ReadingListRepository by koinInject()
    private val privacyRepository: PrivacySettingsRepository by koinInject()

    @Immutable
    public interface State {
        public suspend fun import()
    }

    @Composable
    override fun body(): State =
        object : State {
            override suspend fun import() {
                val payload = JSON.decodeFromString(CruxBackupPayload.serializer(), json)
                // Read the real local policy before changing anything: if it cannot be read, fail
                // the import instead of merging onto defaults and overwriting the stored policy.
                val localPrivacy = payload.privacy?.let { privacyRepository.loadOnceOrThrow() }
                payload.appSettings?.let { imported ->
                    settingsRepository.updateAppSettings {
                        imported.copy(aiConfig = imported.aiConfig.withLocalAiOnly())
                    }
                }
                payload.appearanceBag?.let { bag ->
                    settingsRepository.replaceAppearance(bag)
                }
                payload.tabSettingsV2?.let { tabs ->
                    settingsRepository.updateTabSettingsV2 { tabs }
                }
                payload.privacy?.let { backup ->
                    privacyRepository.update(requireNotNull(localPrivacy).mergedWith(backup))
                }
                payload.webPrivacy?.let { backup ->
                    LiveWebPrivacyStore.get(context).update { it.mergedWith(backup) }
                }
                payload.calm?.let { backup ->
                    // What this phone has already been told stays told, whatever the file says.
                    CalmSettingsStore.get(context).update { backup.copy(introSeen = it.introSeen) }
                }
                // Before the feeds, so the first look at them already follows the choice.
                payload.hideSponsoredFeedPosts?.let(::leaveOutSponsoredPosts)
                payload.opmlXml?.takeIf { it.isNotBlank() }?.let { opml ->
                    RssRepository.get(context).importOpml(opml)
                }
                if (payload.bookmarkFolders.isNotEmpty() || payload.readingList.isNotEmpty()) {
                    readingListRepository.restore(payload.bookmarkFolders, payload.readingList)
                }
            }
        }

    /** Through the repository, so that a list that is open follows at once. Only a real change reads the feeds again. */
    private fun leaveOutSponsoredPosts(hide: Boolean) {
        if (RssPreferences.get(context).hideSponsored.value != hide) RssRepository.get(context).setHideSponsored(hide)
    }
}
