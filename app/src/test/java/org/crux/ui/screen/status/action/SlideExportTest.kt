package org.crux.ui.screen.status.action

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Environment
import kotlinx.coroutines.runBlocking
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.ai.scribe.SlideLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SlideExportTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val deck =
        SlideDeck((1..11).map { Slide(SlideLayout.Statement, "Slide words $it") }, siteName = "Coast Letters", byline = "@reader")

    @Test
    fun picturesAreFullSizeAndSortInOrder() =
        runBlocking {
            val files = SlideExport.pngFiles(context, deck)
            assertEquals(11, files.size)
            assertEquals(files, files.sortedBy { it.name })
            val picture = BitmapFactory.decodeFile(files.last().path)
            assertEquals(1080 to 1350, picture.width to picture.height)
        }

    @Test
    fun fileNamesTellNothingAboutTheReader() =
        runBlocking {
            SlideExport.pngFiles(context, deck).forEach { file ->
                assertTrue(file.name, Regex("""crux-slides-\d+-\d\d\.png""").matches(file.name))
            }
        }

    @Test
    fun oldExportsAreRemovedAndNewOnesKept() {
        val now = System.currentTimeMillis()
        val folder = File(context.cacheDir, "carousel").apply { mkdirs() }
        val old = fileFrom(folder, "old.png", now - TimeUnit.DAYS.toMillis(2))
        val fresh = fileFrom(folder, "fresh.png", now - TimeUnit.HOURS.toMillis(2))
        SlideExport.removeOldExports(folder, now)
        assertFalse(old.exists())
        assertTrue(fresh.exists())
        SlideExport.removeOldExports(File(folder, "nowhere"), now)
    }

    private fun fileFrom(
        folder: File,
        name: String,
        time: Long,
    ) = File(folder, name).apply {
        writeText("x")
        setLastModified(time)
    }

    @Test
    fun onOlderPhonesTheSlidesAreInTheirOwnFolderInOrder() {
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val names = (0..1).map { SlideExport.pictureName(5L, it) }
        names.forEach { name -> assertTrue(SlideExport.saveToPublicFolder(context, name) { it.write(1) }) }
        assertEquals(names, File(pictures, "Crux Carousels").list()!!.sorted())
        assertFalse(SlideExport.saveToPublicFolder(context, "full.png") { throw IOException("full") })
        assertFalse("half a picture does not stay", File(pictures, "Crux Carousels/full.png").exists())
    }

    @Test
    fun everySlideGoesToTheGallery() =
        runBlocking {
            assertEquals(deck.slides.size, SlideExport.saveToGallery(context, deck))
        }
}
