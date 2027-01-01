package org.crux

import android.app.Application
import android.os.Build
import android.webkit.WebView
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import coil3.video.VideoFrameDecoder
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import org.crux.common.AnimatedPngDecoder
import org.crux.common.AnimatedWebPDecoder
import org.crux.data.network.PublicUrlValidator
import org.crux.data.network.ktorClient
import org.crux.data.privacy.PrivacySettingsRepository
import org.crux.di.AndroidKoinApplication
import org.crux.widget.DigestWidget
import org.crux.widget.SiteWidget
import org.koin.android.ext.koin.androidContext
import org.koin.core.component.get
import org.koin.plugin.module.dsl.startKoin
import java.io.IOException

/**
 * Refuses image requests to localhost, private, link-local or percent-encoded hosts. Feed items,
 * articles and icons name any image URL they like; without this the image loader would send GETs
 * into the user's home network or to services on the phone. Checked on every hop, redirects
 * included, from the URL text alone (no DNS lookup), so normal CDN images are unaffected.
 * Local `content://` and `file://` images never reach the network client, so they still load.
 */
private val RefuseNonPublicImageHosts =
    createClientPlugin("RefuseNonPublicImageHosts") {
        on(Send) { request ->
            if (PublicUrlValidator.isNonPublicHostLiteral(request.url.host)) {
                throw IOException("Refused image from a non-public address.")
            }
            proceed(request)
        }
    }

class App :
    Application(),
    SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.setDataDirectorySuffix("cruxbrowser")
        }
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        val koinApplication =
            startKoin<AndroidKoinApplication> {
                androidContext(this@App)
            }
        // Prime the privacy policy before any network client can issue a request. The HTTP
        // pipeline reads this synchronously, so leaving it at defaults would let a blocked host
        // through during the first moments after launch.
        koinApplication.koin.get<PrivacySettingsRepository>().let { repository ->
            CoroutineScope(Dispatchers.IO).launch {
                repository.loadOnce()
                repository.observe()
            }
        }
        // Site rule fixes published after this release: the saved file loads first; checks for
        // new ones run while "Get site fixes" is on (on by default; refresh skips otherwise).
        // The saved file is at most 64 KiB, so it loads before any page builds its scripts.
        // uBlock Origin's scriptlets, shipped in the app (about 260 KB): reading starts in the
        // background now; the rule loads below wait for it rather than read it twice.
        org.crux.ui.screen.home.ScriptletCatalogStore.init(this)
        // Read when the first link needs it.
        org.crux.ui.screen.home.LinkCleaningStore.init(this)
        CoroutineScope(Dispatchers.IO).launch { org.crux.ui.screen.home.ScriptletCatalogStore.load(this@App) }
        org.crux.ui.screen.home.SiteRulesStore.load(this)
        // The public block lists: only the saved lines for the five sites, a small read.
        org.crux.ui.screen.home.CommunityRulesStore.load(this)
        // No check from here: SiteFixesRefresher (started by MainActivity) looks for fixes, and only
        // once onboarding is done, so a fresh install contacts no fix or list host before that.
        // Keeps the placed widgets true while Crux runs. Without any this ends at once.
        CoroutineScope(Dispatchers.IO).launch {
            DigestWidget.get(this@App).watch()
            SiteWidget.get(this@App).watch()
        }
        // Old stories are not cleaned up from here: that opens the feeds, which then fetches them, and a widget starts
        // Crux without a screen. MainActivity does it.
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val offlineRepo =
            runCatching {
                org.koin.core.context.GlobalContext
                    .getOrNull()
                    ?.get<org.crux.data.cache.OfflineCacheRepository>()
            }.getOrNull()
        val maxMb = offlineRepo?.settings?.value?.maxMediaCacheSizeMb ?: 512
        return ImageLoader
            .Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(factory = AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(AnimatedPngDecoder.Factory())
                add(SvgDecoder.Factory())
                add(AnimatedWebPDecoder.Factory())
                add(VideoFrameDecoder.Factory())
                add(
                    KtorNetworkFetcherFactory(
                        httpClient =
                            ktorClient {
                                useDefaultTransformers = false
                                install(RefuseNonPublicImageHosts)
                            },
                    ),
                )
            }.diskCache {
                coil3.disk.DiskCache
                    .Builder()
                    .directory(cacheDir.resolve("crux_media_cache").toOkioPath())
                    .maxSizeBytes(maxMb.toLong() * 1024L * 1024L)
                    .build()
            }.memoryCache {
                coil3.memory.MemoryCache
                    .Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }.crossfade(true)
            .build()
    }
}
