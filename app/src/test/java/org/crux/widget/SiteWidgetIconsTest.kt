package org.crux.widget

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bookmark
import compose.icons.fontawesomeicons.solid.Pen
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.screen.home.label
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** A widget cannot use the app's icons, so it has copies. They must stay the same picture. */
class SiteWidgetIconsTest {
    private fun check(
        name: String,
        icon: ImageVector,
    ) {
        val file = File("src/main/res/drawable/widget_icon_$name.xml").readText()
        val path = Regex("""pathData="([^"]+)"""").findAll(file).single().groupValues[1]
        assertEquals(name, (icon.root.single() as VectorPath).pathData, PathParser().parsePathString(path).toNodes())
        listOf("viewportWidth" to icon.viewportWidth, "viewportHeight" to icon.viewportHeight).forEach { (side, size) ->
            assertEquals("$name $side", size, Regex("""$side="([^"]+)"""").find(file)!!.groupValues[1].toFloat())
        }
    }

    @Test
    fun `each site has the icon and the name it has in the app`() =
        LiveWebSite.entries.forEach { site ->
            check(site.name.lowercase(), CruxPlatform.forSite(site).icon)
            assertEquals(CruxPlatform.forSite(site).displayName, site.label)
        }

    @Test
    fun `the reading list and writing have theirs`() {
        check("reading_list", FontAwesomeIcons.Solid.Bookmark)
        check("write", FontAwesomeIcons.Solid.Pen)
    }
}
