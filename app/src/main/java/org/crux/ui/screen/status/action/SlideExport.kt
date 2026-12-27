package org.crux.ui.screen.status.action

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.crux.R
import org.crux.data.ai.scribe.SlideDeck
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/**
 * Takes the slides out of the app: as pictures, to the gallery, to another app, or as a PDF.
 *
 * File names hold only the time and the slide's place. They travel with the file, so a title in them
 * would tell others what somebody reads.
 */
internal object SlideExport {
    private const val TAG = "SlideExport"
    private const val PICTURES_DIR = "carousel"
    private const val PDF_DIR = "carousel_pdf"
    private const val GALLERY_FOLDER = "Crux Carousels"
    private const val PNG = "image/png"
    private const val PDF = "application/pdf"

    /** A post being written may still point at its pictures, so the files of the last day stay. */
    private val KEEP_MILLIS = TimeUnit.DAYS.toMillis(1)

    /** One PNG for each slide, in the app's cache. Throws [IOException] when the phone has no room. */
    suspend fun pngFiles(
        context: Context,
        deck: SlideDeck,
    ): List<File> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val folder = exportFolder(context, PICTURES_DIR, now)
            val words = SlideWords.from(context)
            deck.slides.indices.map { index ->
                File(folder, pictureName(now, index)).filled { writePng(deck, index, words, it) }
            }
        }

    /**
     * Saves every slide to `Pictures/Crux Carousels`.
     *
     * @return how many were saved. Fewer than the deck has means that the rest could not be: tell the person.
     */
    suspend fun saveToGallery(
        context: Context,
        deck: SlideDeck,
    ): Int =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val words = SlideWords.from(context)
            deck.slides.indices.count { index ->
                val write = { out: OutputStream -> writePng(deck, index, words, out) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveOne(context.contentResolver, pictureName(now, index), write)
                } else {
                    saveToPublicFolder(context, pictureName(now, index), write)
                }
            }
        }

    /** Opens Android's share window with the post and, if wanted, the pictures. False when that was not possible. */
    suspend fun share(
        context: Context,
        postText: String,
        deck: SlideDeck,
        includeImages: Boolean = true,
    ): Boolean =
        opened {
            val files = if (includeImages) pngFiles(context, deck) else emptyList()
            if (files.isEmpty()) {
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, postText)
                openShareWindow(context, intent, R.string.slide_share_text)
            } else {
                val uris = files.map { contentUri(context, it) }
                val intent =
                    Intent(Intent.ACTION_SEND_MULTIPLE)
                        .setType(PNG)
                        .putExtra(Intent.EXTRA_TEXT, postText)
                        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                openShareWindow(context, intent.readableBy(context, uris), R.string.slide_share_with_pictures)
            }
        }

    /** One PDF with a page for each slide. The words stay real text, so they can be read aloud and searched. */
    suspend fun pdfFile(
        context: Context,
        deck: SlideDeck,
    ): File =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            File(exportFolder(context, PDF_DIR, now), "crux-slides-$now.pdf").filled { writePdf(deck, SlideWords.from(context), it) }
        }

    /** Opens Android's share window with the PDF. False when that was not possible. */
    suspend fun sharePdf(
        context: Context,
        postText: String,
        deck: SlideDeck,
    ): Boolean =
        opened {
            val uri = contentUri(context, pdfFile(context, deck))
            val intent =
                Intent(Intent.ACTION_SEND)
                    .setType(PDF)
                    .putExtra(Intent.EXTRA_TEXT, postText)
                    .putExtra(Intent.EXTRA_STREAM, uri)
            openShareWindow(context, intent.readableBy(context, listOf(uri)), R.string.slide_share_pdf)
        }

    internal fun writePdf(
        deck: SlideDeck,
        words: SlideWords,
        out: OutputStream,
    ) {
        val document = PdfDocument()
        try {
            deck.slides.indices.forEach { index ->
                val info = PdfDocument.PageInfo.Builder(SlideRenderer.WIDTH, SlideRenderer.HEIGHT, index + 1).create()
                val page = document.startPage(info)
                try {
                    SlideRenderer.draw(page.canvas, deck, index, words)
                } finally {
                    // With a page still open, close() below would throw and hide what went wrong here.
                    document.finishPage(page)
                }
            }
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    /** Two digits, so that slide 10 sorts after slide 9 in every gallery and file list. */
    internal fun pictureName(
        time: Long,
        index: Int,
    ): String = "crux-slides-$time-${slideNumber(index + 1)}.png"

    /** Removes exports that nobody can be using any more. */
    internal fun removeOldExports(
        folder: File,
        now: Long,
    ) {
        folder.listFiles().orEmpty().filter { it.isFile && now - it.lastModified() > KEEP_MILLIS }.forEach { file ->
            if (!file.delete()) Log.w(TAG, "An old slide file could not be removed")
        }
    }

    private fun exportFolder(
        context: Context,
        name: String,
        now: Long,
    ): File {
        val folder = File(context.cacheDir, name)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder for the slides")
        removeOldExports(folder, now)
        return folder
    }

    /** A file is there whole or not at all: half of one would only fill a phone that is full already. */
    internal fun File.filled(write: (OutputStream) -> Unit): File {
        var isWhole = false
        try {
            outputStream().use(write)
            isWhole = true
        } finally {
            if (!isWhole && exists() && !delete()) Log.w(TAG, "Half a slide file could not be removed")
        }
        return this
    }

    private fun writePng(
        deck: SlideDeck,
        index: Int,
        words: SlideWords,
        out: OutputStream,
    ) {
        val bitmap = SlideRenderer.bitmap(deck, index, words = words)
        try {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("The slide could not be written")
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Android 9 and older ignore a wish for a folder: the gallery would call the file by the time and
     * end it in .jpg. So Crux writes it in its place and then tells the gallery.
     */
    internal fun saveToPublicFolder(
        context: Context,
        name: String,
        write: (OutputStream) -> Unit,
    ): Boolean =
        try {
            @Suppress("DEPRECATION")
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val folder = File(pictures, GALLERY_FOLDER)
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder for the slides in the gallery")
            val file = File(folder, name).filled(write)
            MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(PNG), null)
            true
        } catch (e: IOException) {
            Log.w(TAG, "A slide could not be saved to the gallery", e)
            false
        }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveOne(
        resolver: ContentResolver,
        name: String,
        write: (OutputStream) -> Unit,
    ): Boolean {
        val values =
            ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, PNG)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$GALLERY_FOLDER")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        var isSaved = false
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("The gallery gave no file")).use(write)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            isSaved = true
        } catch (e: IOException) {
            Log.w(TAG, "A slide could not be saved to the gallery", e)
        } finally {
            // Otherwise an empty picture would stay behind.
            if (!isSaved) resolver.delete(uri, null, null)
        }
        return isSaved
    }

    private suspend fun opened(open: suspend () -> Unit): Boolean =
        try {
            open()
            true
        } catch (e: IOException) {
            Log.w(TAG, "The slides could not be written", e)
            false
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app can take the slides", e)
            false
        }

    private suspend fun openShareWindow(
        context: Context,
        intent: Intent,
        @StringRes title: Int,
    ) = withContext(Dispatchers.Main) { context.startActivity(Intent.createChooser(intent, context.getString(title))) }

    private fun contentUri(
        context: Context,
        file: File,
    ): Uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)

    /** The clip carries the permission to read; the extra alone does not on every Android version. */
    private fun Intent.readableBy(
        context: Context,
        uris: List<Uri>,
    ): Intent {
        val clip = ClipData.newUri(context.contentResolver, null, uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        clipData = clip
        return addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
