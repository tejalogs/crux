package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerFinderTest {
    private val said = "Wolves came back to the valley because the farmers left it"

    private fun quote(
        text: String,
        author: String = "",
    ) = PostWriter.brief(PostTestArticles.valley(text).copy(author = author)).quote

    private fun speaker(text: String) = quote(text)?.speaker

    @Test
    fun theNameBesideTheWordsIsTheSpeaker() {
        assertEquals("Ana Ruiz", speaker("“$said,” said Ana Ruiz, who counts them."))
        assertEquals("Ana Ruiz", speaker("“$said,” Ana Ruiz told me."))
        assertEquals("Ana Ruiz", speaker("“$said.” Ana Ruiz said. She counts them."))
        assertEquals("Ana Ruiz", speaker("In a letter, Ana Ruiz wrote, “$said.” The county kept it."))
        assertEquals("Walter Holt", speaker("“$said,” said CNN’s Walter Holt in the evening."))
    }

    @Test
    fun aNewSentenceAfterTheQuotationIsAboutSomebodyElse() {
        assertEquals("Ana Ruiz", speaker("Ana Ruiz said, “$said.” Ben Holt said the opposite."))
        assertTrue(speaker("The letter went on. “$said.” Ben Holt said the opposite.").isNullOrEmpty())
    }

    @Test
    fun thePersonWhoseSecretarySpokeDidNotSpeak() {
        assertEquals("Ana Ruiz", speaker("“$said,” said President Hale’s press secretary, Ana Ruiz."))
        assertEquals("", speaker("“$said,” said President Hale’s press secretary."))
    }

    @Test
    fun theLastOneToSpeakBeforeTheQuotationCounts() {
        assertTrue(speaker("When Ana Ruiz wrote to the ministry about wolves, it replied, “$said.”").isNullOrEmpty())
    }

    @Test
    fun wordsOfAnUnnamedSpeakerAreNeverSignedByTheAuthor() {
        val text = "“$said,” said one of the visitors."
        val own = "I believe that the valley belongs to the wolves because they were here first."
        val brief = PostWriter.brief(PostTestArticles.valley("The county keeps a map of 40 wolves, because every farmer wants to know where they are.", own, text))
        assertEquals(PostQuote(own, "Jonas Feld"), brief.quote)
        val unnamed = brief.copy(quote = PostQuote(said))
        PostLength.entries.forEach { length ->
            val post = PostWriter.write(unnamed, PostKind.Quote, length)
            assertTrue(post, "Quoted in " in post && "River Notes" in post && unnamed.source.url in post)
            assertFalse(post, "Jonas Feld" in post)
        }
        // With no author there is nobody to confuse the speaker with.
        assertEquals(PostQuote(said), quote(text))
    }

    @Test
    fun aHandleIsANameOnASocialSiteOnly() {
        fun name(
            author: String,
            title: String,
            url: String,
            text: String = "",
        ) = personName(PostSource(title, text, author = author, url = url))
        assertEquals("u/quiet_spoke", name("u/quiet_spoke", "Fixing bicycles", "https://www.reddit.com/r/bikes/1"))
        assertEquals("Rosa @ Bike Lab", name("Rosa @ Bike Lab", "", "https://x.com/rosa/1"))
        assertEquals("@rosa@social.example", name("@rosa@social.example", "", "https://social.example/1"))
        assertEquals("", name("rosa@bikes.example", "", "https://x.com/rosa/1"))
        assertEquals("", name("craig", "Fixing bicycles", "https://bikes.example/1"))
        assertEquals("", name("Craig", "Fixing bicycles", "https://bikes.example/1", "Craig Holt fixes bicycles."))
        assertEquals("Rosa", name("Rosa", "Fixing bicycles", "https://rosa.example/1"))
        assertEquals("Rosa", name("Rosa", "Fixing bicycles", "https://bikes.example/1", "Hello, I’m Rosa. I fix bicycles."))
    }

    @Test
    fun aRedditPostIsQuotedWithItsWriter() {
        val text = "I learned that most of the bicycles only needed air in the tyres. The owners never checked them."
        val brief =
            PostWriter.brief(
                PostSource("Ten years of fixing bicycles for other people", text, author = "u/quiet_spoke", siteName = "Reddit", url = "https://www.reddit.com/r/bikes/1"),
            )
        val post = PostWriter.write(brief, PostKind.OneIdea, PostLength.Short)
        assertTrue(post, "“I learned that most" in post && "From u/quiet_spoke, Reddit" in post)
    }
}
