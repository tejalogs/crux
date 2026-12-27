package org.crux.ui.screen.status.action

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.crux.R
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.repository.DebugRepository

/** Something the sheet is doing for the person. */
internal enum class PostTask { Share, SavePictures, Pdf, OpenSites, OpenComposer }

/** One task at a time, however often a button is tapped. */
@Stable
internal class PostTasks(
    private val scope: CoroutineScope,
    private val onFailure: () -> Unit,
) {
    var running by mutableStateOf<PostTask?>(null)
        private set

    /** [task] ends with true when a site opens over the sheet: a second tap on the way would do it all twice. */
    fun start(
        name: PostTask,
        task: suspend () -> Boolean,
    ) {
        if (running != null) return
        running = name
        scope.launch {
            var isOpening = false
            try {
                isOpening = task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugRepository.error(e)
                onFailure()
            } finally {
                if (!isOpening) running = null
            }
        }
    }
}

/** Takes the post and its slides out of the sheet, and says plainly what came of it. */
internal class PostSender(
    private val context: Context,
    private val mayUseGallery: suspend () -> Boolean,
) {
    /** @return false when no share window opened. */
    suspend fun share(
        text: String,
        deck: SlideDeck?,
    ): Boolean {
        val isOpen = SlideExport.share(context, text, deck ?: SlideDeck(emptyList()), includeImages = deck != null)
        if (!isOpen) say(R.string.post_share_failed)
        return isOpen
    }

    suspend fun sharePdf(
        text: String,
        deck: SlideDeck,
    ): Boolean {
        val isOpen = SlideExport.sharePdf(context, text, deck)
        if (!isOpen) say(R.string.post_share_failed)
        return isOpen
    }

    /**
     * @param saysSuccess false when the next screen says it anyway. A failure is always said here.
     * @return true when every slide is in the gallery.
     */
    suspend fun savePictures(
        deck: SlideDeck,
        saysSuccess: Boolean = true,
    ): Boolean {
        if (!mayUseGallery()) {
            say(R.string.post_pictures_not_allowed)
            return false
        }
        val total = deck.slides.size
        val saved = SlideExport.saveToGallery(context, deck)
        if (saved < total || saysSuccess) say(savedMessage(saved, total))
        return saved == total
    }

    /** @param confirmation null when the next screen speaks for itself. */
    fun copy(
        text: String,
        @StringRes confirmation: Int?,
    ): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            say(R.string.post_task_failed)
            return false
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.post_text_label), text))
        // Newer Android shows what was copied by itself; a second note on top would only be noise.
        if (confirmation != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) say(confirmation)
        return true
    }

    fun say(
        @StringRes message: Int,
    ) = say(context.getString(message))

    private fun say(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    private fun savedMessage(
        saved: Int,
        total: Int,
    ): String =
        when (saved) {
            total -> context.resources.getQuantityString(R.plurals.post_pictures_saved, saved, saved)
            0 -> context.getString(R.string.post_pictures_not_saved)
            else -> context.getString(R.string.post_pictures_partly_saved, saved, total)
        }
}

/** Android 9 and older let an app add to the gallery only after asking. Newer ones need no permission for it. */
@Composable
internal fun rememberGalleryPermission(): suspend () -> Boolean {
    val context = LocalContext.current
    var answer by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { answer?.complete(it) }
    return remember(context, launcher) {
        {
            val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
            val needsAsking =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                    ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
            if (needsAsking) {
                val asked = CompletableDeferred<Boolean>()
                answer = asked
                launcher.launch(permission)
                asked.await()
            } else {
                true
            }
        }
    }
}
