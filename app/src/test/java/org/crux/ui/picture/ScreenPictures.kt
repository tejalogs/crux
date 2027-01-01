package org.crux.ui.picture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.View
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.job
import org.crux.App
import org.crux.data.model.appearance.GlobalAppearance
import org.crux.rss.RssPreferences
import org.crux.rss.RssRepository
import org.crux.ui.component.LocalGlobalAppearance
import org.crux.ui.screen.home.InstagramCareStore
import org.crux.ui.screen.home.LiveWebPrivacyCounters
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.calm.CalmSession
import org.crux.ui.screen.home.calm.CalmSettingsStore
import org.crux.ui.screen.home.calm.DayLog
import org.crux.ui.theme.CruxTheme
import org.crux.widget.DigestWidget
import org.crux.widget.SiteWidget
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.reflect.KClass

/** A common phone, 412 by 915 dp, drawn at 2x. */
internal const val PICTURE_PHONE = "w412dp-h915dp-xhdpi"

/** The narrowest phone Crux is checked on. */
internal const val PICTURE_SMALL_PHONE = "w360dp-h640dp-xhdpi"

/** A phone tall enough to show a whole settings page in one picture. */
internal const val PICTURE_TALL_PHONE = "w412dp-h2600dp-xhdpi"

/**
 * Draws real Crux screens on the JVM and saves them as `app/build/screens/<name>.png`, so a change
 * can be looked at without a phone. A screen that cannot be drawn fails its test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = App::class, qualifiers = PICTURE_PHONE)
abstract class ScreenPictureTest(
    /** [NO_MOTION] for a test that goes from one screen to another. */
    motion: CoroutineContext = EmptyCoroutineContext,
) {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>(motion)

    init {
        allowScreenPictures()
        forgetLastApp()
        useAFreshMainDispatcher()
    }

    @After
    fun stopApp() {
        stopLoadingFeeds()
        stopKoin()
    }

    /** Shows [content] in Crux's own theme and saves the picture. */
    internal fun picture(
        name: String,
        dark: Boolean = false,
        appearance: GlobalAppearance = GlobalAppearance(),
        content: @Composable () -> Unit,
    ): File {
        rule.setContent { PictureTheme(dark, appearance, content) }
        return rule.savePicture(name)
    }

    /**
     * Some window shows [words], as text or for a screen reader. A picture proves only that a screen
     * can be drawn, and an empty one can be too, so each picture test also names what must be on it.
     */
    internal fun assertSays(words: String) {
        val shown = hasText(words, substring = true) or hasContentDescription(words, substring = true)
        val found = rule.onAllNodes(shown, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("Nothing on the screen says: $words", found.isNotEmpty())
    }

    internal fun assertSays(
        @StringRes text: Int,
        vararg values: Any,
    ) = assertSays(rule.activity.getString(text, *values))
}

/** Screens change at once. The curve they move along needs a library that is there only on a phone. */
internal val NO_MOTION: CoroutineContext =
    object : MotionDurationScale {
        override val scaleFactor = 0f
    }

/** Stores kept in a static field outlive one test's app; the next test must read its own. */
private val STORES_KEPT_IN_A_FIELD =
    listOf(
        RssRepository::class,
        RssPreferences::class,
        LiveWebPrivacyStore::class,
        LiveWebPrivacyCounters::class,
        DayLog::class,
        CalmSettingsStore::class,
        CalmSession::class,
        InstagramCareStore::class,
        DigestWidget::class,
        SiteWidget::class,
    )

private fun forgetLastApp() =
    STORES_KEPT_IN_A_FIELD.forEach { store ->
        store.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

/**
 * The feed reads its stories in the background as soon as it is made. The database is closed when a test ends, and a
 * read that is cut off by that fails some later test, one that has nothing to do with it.
 */
private fun stopLoadingFeeds() {
    fun field(name: String) = RssRepository::class.java.getDeclaredField(name).apply { isAccessible = true }
    val feeds = field("instance").get(null) ?: return
    val work = (field("scope").get(feeds) as CoroutineScope).coroutineContext.job
    work.cancel()
    val giveUpAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(FEED_STOP_SECONDS)
    while (!work.isCompleted && !field("initialized").getBoolean(feeds) && System.nanoTime() < giveUpAt) Thread.sleep(FEED_LOOK_MS)
}

private const val FEED_STOP_SECONDS = 2L
private const val FEED_LOOK_MS = 5L

/**
 * Every presenter runs on Compose's one main dispatcher, which outlives a test. A test that ends while
 * work waits there leaves it believing that a run is still due, and from then on nothing runs any more:
 * the screens of every later test stay empty. So each test starts with a new one.
 */
private fun useAFreshMainDispatcher() {
    checkNotNull(AndroidUiDispatcher.Main)
    val type = AndroidUiDispatcher::class.java
    val newOne =
        type.declaredConstructors
            .first { it.parameterTypes.contentEquals(arrayOf(Choreographer::class.java, Handler::class.java)) }
            .apply { isAccessible = true }
            .newInstance(Choreographer.getInstance(), Handler.createAsync(Looper.getMainLooper())) as AndroidUiDispatcher
    val kept = type.declaredFields.first { Lazy::class.java.isAssignableFrom(it.type) }.apply { isAccessible = true }.get(null)
    kept.javaClass.getDeclaredField("_value").apply { isAccessible = true }.set(kept, newOne + newOne.frameClock)
    check((AndroidUiDispatcher.Main[ContinuationInterceptor] as Any) === newOne) { "Compose keeps its main dispatcher somewhere else now" }
}

/** MainActivity turns this on before it draws; a test that draws a screen by itself must too. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun allowScreenPictures() {
    ComposeUiFlags.isMediaQueryIntegrationEnabled = true
}

@Composable
private fun PictureTheme(
    dark: Boolean,
    appearance: GlobalAppearance,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalGlobalAppearance provides appearance) {
        CruxTheme(darkTheme = dark, dynamicColor = false) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
        }
    }
}

/**
 * Waits for something that is not on the screen, such as a setting that a presenter writes down. The rule's own wait
 * only sleeps between two looks, and on the JVM the app's main thread stands still meanwhile: work that was not done
 * when the wait began would never be done. So the app is let go on before each look.
 */
internal fun ComposeTestRule.waitWhileTheAppWorks(
    timeoutMillis: Long,
    condition: () -> Boolean,
) = waitUntil(timeoutMillis) {
    waitForIdle()
    condition()
}

/**
 * One of the running app's own services. By reflection: Koin's build-time check does not know the app's modules from
 * the test sources.
 */
internal fun <T : Any> fromApp(type: KClass<T>): T {
    val koin = GlobalContext.get()
    val get = koin.javaClass.methods.first { it.name == "get" && it.parameterCount == 3 && it.parameterTypes[0] == KClass::class.java }
    return type.java.cast(get.invoke(koin, type, null, null))!!
}

/** Saves every window on screen, a sheet or a dialog drawn over the page under it. */
internal fun ComposeTestRule.savePicture(name: String): File {
    waitForIdle()
    return runOnIdle { saveWindows(name) }
}

/** [savePicture] without the wait, on the main thread, for what never comes to rest in a test. */
internal fun saveWindows(name: String): File {
    val file = File("build/screens", "$name.png")
    val roots = windowRoots()
    val bitmap = Bitmap.createBitmap(roots.first().width, roots.first().height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    roots.forEach { root ->
        val at = IntArray(2).also(root::getLocationOnScreen)
        canvas.save()
        canvas.translate(at[0].toFloat(), at[1].toFloat())
        root.draw(canvas)
        canvas.restore()
    }
    file.parentFile?.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return file
}

/** The root view of every window, the oldest first. */
private fun windowRoots(): List<View> {
    val type = Class.forName("android.view.WindowManagerGlobal")
    val global = type.getMethod("getInstance").invoke(null)
    val views = type.getDeclaredField("mViews").apply { isAccessible = true }.get(global)
    return (views as List<*>).filterIsInstance<View>().filter { it.width > 0 && it.height > 0 }
}
