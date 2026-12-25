package org.crux.ui.picture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import java.io.File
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
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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
abstract class ScreenPictureTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    init {
        allowScreenPictures()
        forgetLastApp()
    }

    @After
    fun stopApp() = stopKoin()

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
    )

private fun forgetLastApp() =
    STORES_KEPT_IN_A_FIELD.forEach { store ->
        store.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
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

/** Saves every window on screen, a sheet or a dialog drawn over the page under it. */
internal fun ComposeTestRule.savePicture(name: String): File {
    waitForIdle()
    val file = File("build/screens", "$name.png")
    runOnIdle {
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
    }
    return file
}

/** The root view of every window, the oldest first. */
private fun windowRoots(): List<View> {
    val type = Class.forName("android.view.WindowManagerGlobal")
    val global = type.getMethod("getInstance").invoke(null)
    val views = type.getDeclaredField("mViews").apply { isAccessible = true }.get(global)
    return (views as List<*>).filterIsInstance<View>().filter { it.width > 0 && it.height > 0 }
}
