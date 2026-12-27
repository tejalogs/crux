package org.crux.ui.screen.browser

import org.crux.ui.screen.home.WebPrivacySettings
import org.crux.ui.screen.settings.LinkChoice
import org.crux.ui.screen.settings.linkChoice
import org.crux.ui.screen.settings.withLinkChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings shows one choice for links; two switches are stored, one of them for years. */
class LinkChoiceTest {
    private val fresh = WebPrivacySettings.Default

    @Test
    fun linksOpenInCruxUnlessThePersonChoseOtherwise() {
        assertEquals(LinkChoice.Crux, fresh.linkChoice(cruxPossible = true))
        assertEquals("not on a phone that can't", LinkChoice.PhoneBrowser, fresh.linkChoice(cruxPossible = false))
    }

    @Test
    fun theReaderSwitchPeopleTurnedOnBeforeStaysOn() {
        assertEquals(LinkChoice.Reader, fresh.copy(openLinksInReader = true).linkChoice(cruxPossible = true))
        assertEquals(LinkChoice.Reader, fresh.copy(openLinksInReader = true, openLinksInCrux = false).linkChoice(cruxPossible = false))
    }

    @Test
    fun everyChoiceIsReadBackAsItself() {
        LinkChoice.entries.forEach { before ->
            LinkChoice.entries.forEach { choice ->
                assertEquals("$before, then $choice", choice, fresh.withLinkChoice(before).withLinkChoice(choice).linkChoice(cruxPossible = true))
            }
        }
    }

    @Test
    fun whatIsNoArticleGoesWhereLinksWentBefore() {
        val fromCrux = fresh.withLinkChoice(LinkChoice.Crux).withLinkChoice(LinkChoice.Reader)
        assertTrue(fromCrux.openLinksInCrux)
        val fromPhone = fresh.withLinkChoice(LinkChoice.PhoneBrowser).withLinkChoice(LinkChoice.Reader)
        assertFalse(fromPhone.openLinksInCrux)
    }

    @Test
    fun choosingTouchesNothingElse() {
        val own = fresh.copy(allowPinchZoom = !fresh.allowPinchZoom, rememberTabPosition = !fresh.rememberTabPosition)
        LinkChoice.entries.forEach { choice ->
            val chosen = own.withLinkChoice(choice)
            assertEquals(own, chosen.copy(openLinksInCrux = own.openLinksInCrux, openLinksInReader = own.openLinksInReader))
        }
    }
}
