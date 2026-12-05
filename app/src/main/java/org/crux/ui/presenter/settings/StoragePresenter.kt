package org.crux.ui.presenter.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import org.crux.di.koinGet
import org.crux.di.koinInject
import org.crux.rss.RssRepository
import org.crux.ui.presenter.PresenterBase

@Immutable
public interface StorageState {
    public val userCount: Long
    public val statusCount: Long

    public fun clearCache()
}

public class StoragePresenter : PresenterBase<StorageState>() {
    private val context: Context by koinInject()

    /** Bumped after every clear so the saved-text count is re-queried even if the articles list is unchanged. */
    private val refreshKey = mutableIntStateOf(0)

    @Composable
    override fun body(): StorageState {
        val repo = remember(context) { RssRepository.get(context) }
        val feeds by repo.feeds.collectAsState()
        val articles by repo.articles.collectAsState()
        val scope = rememberCoroutineScope()
        LaunchedEffect(repo) {
            repo.ensureLoaded()
        }
        var cachedCount by remember { mutableLongStateOf(0L) }
        val refresh = refreshKey.intValue
        LaunchedEffect(repo, articles, refresh) {
            cachedCount = repo.countCachedArticles()
        }
        return object : StorageState {
            override val userCount: Long = feeds.size.toLong()
            override val statusCount: Long = cachedCount

            override fun clearCache() {
                scope.launch {
                    repo.clearArticleCache()
                    refreshKey.intValue += 1
                }
            }
        }
    }

    /** Re-queries the saved-text count, e.g. after rows were pruned outside this presenter. */
    public fun refresh() {
        refreshKey.intValue += 1
    }

    public suspend fun clearCacheSuspend() {
        val context: Context = koinGet()
        RssRepository.get(context).clearArticleCache()
        refreshKey.intValue += 1
    }
}
