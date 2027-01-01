package org.crux.ui.picture

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.crux.R
import org.crux.ui.screen.home.BookmarkFolderForm
import org.crux.ui.screen.home.CreateBookmarkFolderDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

private const val PINK = 0xFFEC4899L
private const val TEAL = 0xFF14B8A6L
private const val SETTLE_SECONDS = 5L
private const val USUAL_SETTLE_SECONDS = 60L

/** The dialog that names a folder and picks its colour and picture. */
class BookmarkFolderDialogTest : ScreenPictureTest() {
    private fun choice(
        @StringRes name: Int,
    ) = rule.onNode(hasContentDescription(rule.activity.getString(name)) and hasClickAction())

    /** They were unnamed dots and pictures to a screen reader. */
    @Test
    fun colorsAndIconsHaveNamesAndCanBePicked() {
        var name by mutableStateOf("Inspiration")
        var color by mutableLongStateOf(PINK)
        var icon by mutableStateOf("sparkles")
        picture("bookmarks-folder-form") {
            Box(Modifier.padding(24.dp)) {
                BookmarkFolderForm(name, { name = it }, color, { color = it }, icon, { icon = it })
            }
        }
        choice(R.string.bookmarks_color_pink).assertIsSelected()

        choice(R.string.bookmarks_color_teal).performClick().assertIsSelected()
        choice(R.string.bookmarks_icon_heart).performClick().assertIsSelected()
        rule.onNode(hasSetTextAction()).performTextReplacement("Ideas")
        rule.savePicture("bookmarks-folder-form-picked")

        assertEquals(listOf("Ideas", TEAL, "heart"), listOf(name, color, icon))
    }

    /**
     * On the JVM a dialog that opens with its text field in focus may never come to rest. So this one is held against
     * the plainest dialog there is: if that one rests and ours does not, ours keeps the phone busy.
     */
    @Test
    fun theDialogRestsIfAPlainOneDoes() {
        var shown by mutableStateOf<(@Composable () -> Unit)?>(null)
        rule.setContent { shown?.invoke() }

        fun settles(dialog: @Composable () -> Unit): Boolean {
            rule.runOnUiThread { shown = dialog }
            return runCatching { rule.waitForIdle() }.isSuccess
        }
        waitAtMost(SETTLE_SECONDS)
        try {
            val plain = settles { PlainDialog() }
            assertTrue("rests without a dialog", settles { })
            val ours = settles { FolderDialog() }
            rule.runOnUiThread { saveWindows("bookmarks-folder-edit") }
            rule.runOnUiThread { shown = null }
            println("Dialogs that rest: plain=$plain ours=$ours")
            assertTrue("a plain dialog rests, ours does not", ours || !plain)
        } finally {
            waitAtMost(USUAL_SETTLE_SECONDS)
        }
    }

    @Composable
    private fun PlainDialog() =
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            text = { OutlinedTextField(value = "Inspiration", onValueChange = {}) },
        )

    @Composable
    private fun FolderDialog() =
        CreateBookmarkFolderDialog(
            onDismiss = {},
            onCreate = { _, _, _ -> },
            initialName = "Inspiration",
            initialIcon = "sparkles",
            initialColor = PINK,
            isEditing = true,
        )

    /** By reflection: the library that holds it is there when the tests run, not when they are compiled. */
    private fun waitAtMost(seconds: Long) {
        Class
            .forName("androidx.test.espresso.IdlingPolicies")
            .getMethod("setMasterPolicyTimeout", Long::class.javaPrimitiveType, TimeUnit::class.java)
            .invoke(null, seconds, TimeUnit.SECONDS)
    }
}
