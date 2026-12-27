package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialPassagesTest {
    private fun brief(text: String) =
        PostWriter.brief(PostSource("", text, author = "Rosa Keller", siteName = "Mastodon", url = "https://social.example/@rosa/1"))

    @Test
    fun aShortPostIsQuotedWhole() {
        val text = "“Wolves should be shot on sight in every valley.” That is what the minister said today. He is wrong and he knows it."
        assertEquals(listOf(text), brief(text).points.map { it.sentence })
        val post = PostWriter.write(brief(text), PostKind.OneIdea, PostLength.Short)
        assertTrue(post, "‘Wolves should be shot on sight in every valley.’ That is what the minister said today. He is wrong and he knows it.”" in post)
    }

    @Test
    fun linesStayApartAndTagsAtTheEndAreLeftOut() {
        val points = brief("Check the simple thing first.\n\nIt is nearly always the tyres. #bikes #repair https://bikes.example/shop").points
        assertEquals("Check the simple thing first.\nIt is nearly always the tyres.", points.single().sentence)
    }

    @Test
    fun aLongPostGivesPassagesThatKeepTheirAnswer() {
        val claim = "Vaccines are the reason that so many of the children are ill this winter in our part of the town."
        val more = "Nurses in the town have kept a list since 1990, and it shows fewer sick children every year. The list hangs in the hall."
        val text = "$claim That is what my uncle believes, and he tells everybody at dinner. It is not true and I can show him the list. $more"
        val lines = brief(text).points.map { it.sentence }
        assertTrue(lines.toString(), lines.isNotEmpty() && lines.all { it in text })
        assertTrue(lines.toString(), lines.none { claim in it && "not true" !in it })
        assertTrue(lines.toString(), lines.none { it.startsWith("That ") || it.startsWith("It ") })
    }

    @Test
    fun somebodyElsesWordsAloneAreNotThePost() {
        assertTrue(brief("“Wolves should be shot on sight in every valley.”").points.isEmpty())
    }

    @Test
    fun scriptsWithoutSpacesStayUnbroken() {
        assertEquals(PostTestArticles.JAPANESE.substringBefore("川の水は"), brief(PostTestArticles.JAPANESE.substringBefore("川の水は")).points.single().sentence)
    }
}
