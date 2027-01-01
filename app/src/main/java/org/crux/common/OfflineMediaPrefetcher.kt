package org.crux.common

import android.content.Context
import android.net.ConnectivityManager
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.crux.data.cache.OfflineCacheConfig
import org.crux.data.cache.OfflineCacheRepository
import org.crux.data.readinglist.ReadingListItem
import org.koin.core.context.GlobalContext

public data class PrefetchProgress(
    val isPrefetching: Boolean = false,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
) {
    val progress: Float
        get() = if (totalCount > 0) completedCount.toFloat() / totalCount else 0f
}

/** Downloads the pictures of bookmarks ahead, as far as the two switches in Storage settings allow. */
public class OfflineMediaPrefetcher(
    private val context: Context,
    private val config: () -> OfflineCacheConfig = ::savedOfflineConfig,
    private val isMetered: () -> Boolean = { isNetworkMetered(context) },
) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private val _status = MutableStateFlow(PrefetchProgress())
    public val status: StateFlow<PrefetchProgress> = _status.asStateFlow()

    /** What was just saved. Nothing happens when the person turned this off, or wants Wi-Fi for it. */
    public fun prefetchItem(item: ReadingListItem) {
        if (!downloadsOnSave) return
        val urls =
            buildList {
                item.authorAvatarUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
                addAll(item.mediaUrls.filter { it.isNotBlank() })
            }.filter { it.startsWith("http://") || it.startsWith("https://") }

        if (urls.isEmpty()) return
        prefetchUrls(urls)
    }

    /** All of them, on a tap. False when that has to wait for Wi-Fi, so the caller can say so. */
    public fun prefetchAll(items: List<ReadingListItem>): Boolean {
        if (waitsForWifi()) return false
        val allUrls =
            items
                .flatMap { item ->
                    buildList {
                        item.authorAvatarUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
                        addAll(item.mediaUrls.filter { it.isNotBlank() })
                    }
                }.distinct()
                .filter { it.startsWith("http://") || it.startsWith("https://") }

        prefetchUrls(allUrls)
        return true
    }

    internal val downloadsOnSave: Boolean get() = config().prefetchMediaForReadingList && !waitsForWifi()

    private fun waitsForWifi(): Boolean = config().wifiOnlyPrefetch && isMetered()

    public fun prefetchUrls(urls: List<String>) {
        if (urls.isEmpty()) return
        scope.launch {
            val total = urls.size
            _status.value = PrefetchProgress(isPrefetching = true, completedCount = 0, totalCount = total)
            val imageLoader = SingletonImageLoader.get(context)

            var completed = 0
            for (url in urls) {
                runCatching {
                    val request =
                        ImageRequest
                            .Builder(context)
                            .data(url)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    imageLoader.execute(request)
                }
                completed++
                _status.value =
                    PrefetchProgress(
                        isPrefetching = completed < total,
                        completedCount = completed,
                        totalCount = total,
                    )
            }
            _status.value = PrefetchProgress(isPrefetching = false, completedCount = total, totalCount = total)
        }
    }

    public fun isUrlCached(url: String): Boolean {
        val imageLoader = SingletonImageLoader.get(context)
        val diskCache = imageLoader.diskCache ?: return false
        return diskCache.openSnapshot(url)?.use { true } ?: false
    }
}

private fun savedOfflineConfig(): OfflineCacheConfig =
    GlobalContext.getOrNull()?.get<OfflineCacheRepository>()?.settings?.value ?: OfflineCacheConfig.Default

/** Mobile data, a hotspot, or not known, which counts as metered. */
private fun isNetworkMetered(context: Context): Boolean =
    runCatching { context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered }.getOrNull() ?: true
