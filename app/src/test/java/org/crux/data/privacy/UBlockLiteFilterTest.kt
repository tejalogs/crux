package org.crux.data.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UBlockLiteFilterTest {
    @Test
    fun parsesHostListIgnoringCommentsAndBlankLines() {
        val parsed =
            UBlockLiteFilter.parseHostList(
                sequenceOf(
                    "# Peter Lowe list",
                    "",
                    "  DoubleClick.net.  ",
                    "ads.example.com # inline comment",
                    "not a host",
                    "localhost",
                ),
            )
        assertEquals(setOf("doubleclick.net", "ads.example.com"), parsed)
    }

    @Test
    fun matchesExactAndSubdomainSuffixesWithoutFalsePositives() {
        val blocked = setOf("doubleclick.net", "taboola.com")
        assertTrue(UBlockLiteFilter.isHostBlocked("doubleclick.net", blocked))
        assertTrue(UBlockLiteFilter.isHostBlocked("ad.g.doubleclick.net", blocked))
        assertTrue(UBlockLiteFilter.isHostBlocked("CDN.TABOOLA.COM.", blocked))
        assertFalse(UBlockLiteFilter.isHostBlocked("notdoubleclick.net", blocked))
        assertFalse(UBlockLiteFilter.isHostBlocked("example.com", blocked))
        assertFalse(UBlockLiteFilter.isHostBlocked(null, blocked))
    }

    @Test
    fun bundledHostAssetContainsCoreAdNetworks() {
        val assetFile = File("src/main/assets/${UBlockLiteFilter.ASSET_NAME}")
        assertTrue("bundled host list must exist at ${assetFile.path}", assetFile.exists())
        val hosts = assetFile.useLines { UBlockLiteFilter.parseHostList(it) }
        assertTrue("expected > 2000 domains, got ${hosts.size}", hosts.size > 2000)
        assertTrue(UBlockLiteFilter.isHostBlocked("pagead2.googlesyndication.com", hosts))
        assertTrue(UBlockLiteFilter.isHostBlocked("ad.doubleclick.net", hosts))
        assertFalse(UBlockLiteFilter.isHostBlocked("github.com", hosts))
    }
}
