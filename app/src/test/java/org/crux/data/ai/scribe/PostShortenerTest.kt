package org.crux.data.ai.scribe

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.crux.common.OnDeviceAI
import org.crux.common.StructuredFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PostShortenerTest {
    private val sentence =
        "Biologists at Alder College found that 40 percent of young salmon may die in the warm water behind the old Holt dam."
    private val second = "The county spent $30 million on the Holt dam and did not ask the farmers beside the river about it first."
    private val brief =
        KeyPoint(sentence).let { main ->
            PostBrief(PostSource("Why the river lost its salmon", "$sentence\n\n$second"), listOf(main, KeyPoint(second)), main)
        }
    private val good = "Biologists found 40 percent of young salmon may die behind the Holt dam."

    private class FakeModel(
        private val installed: Boolean = true,
        private val answer: () -> String?,
    ) : OnDeviceAI {
        var prompts = emptyList<String>()

        override suspend fun isAvailable() = true

        override suspend fun hasDownloadedModel() = installed

        override suspend fun tldr(
            source: String,
            targetLanguage: String,
            prompt: String,
        ): String? = null

        override suspend fun generateStructured(
            prompt: String,
            systemPrompt: String?,
            format: StructuredFormat,
            maxOutputTokens: Int,
        ): String? {
            prompts = prompts + prompt
            return answer()
        }
    }

    private fun faults(line: String) = PostChecks.faults(line, sentence, brief.source.title)

    @Test
    fun aFaithfulLineIsUsedAndAFailedOneKeepsTheOriginal() =
        runTest {
            val model = FakeModel { "1. $good\n2. The county spent $300 million on the dam and did not ask farmers." }
            val shorter = requireNotNull(PostShortener(model).shorten(brief))
            assertEquals(listOf(good, second), shorter.points.map { it.shown })
            assertEquals(good, shorter.mainPoint?.shown)
            assertEquals(sentence, shorter.mainPoint?.sentence)
            assertEquals(1, model.prompts.size)
        }

    @Test
    fun nothingUsableGivesNull() =
        runTest {
            val answers =
                listOf(null, "", "Sure! Here are the lines.", "1.", "9. $good", "1. A real game changer for salmon everywhere.\n2. Think about it.")
            answers.forEach { assertNull(it, PostShortener(FakeModel { it }).shorten(brief)) }
        }

    @Test
    fun withoutAModelItIsNotAsked() =
        runTest {
            val model = FakeModel(installed = false) { "1. $good" }
            assertNull(PostShortener(model).shorten(brief))
            assertTrue(model.prompts.isEmpty())
        }

    @Test
    fun aFailureGivesNullButCancellationPassesThrough() =
        runTest {
            assertNull(PostShortener(FakeModel { error("engine stopped") }).shorten(brief))
            try {
                PostShortener(FakeModel { throw CancellationException("left the screen") }).shorten(brief)
                fail("cancellation was swallowed")
            } catch (e: CancellationException) {
                assertEquals("left the screen", e.message)
            }
        }

    @Test
    fun onlyEnglishSentencesWithoutQuotationsAreSent() =
        runTest {
            val model = FakeModel { "1. $good" }
            val german = KeyPoint(PostTestArticles.GERMAN)
            assertNull(PostShortener(model).shorten(PostBrief(PostSource("Brücke", PostTestArticles.GERMAN), listOf(german), german)))
            val quoted = KeyPoint(sentence.replace("the warm water", "“the warm water”"))
            assertNull(PostShortener(model).shorten(brief.copy(points = listOf(quoted), mainPoint = quoted)))
            assertTrue(model.prompts.isEmpty())
        }

    @Test
    fun eachCheckCatchesItsFault() {
        assertEquals(emptySet<PostFault>(), faults(good))
        assertTrue(PostFault.Number in faults("Biologists found 47 percent of young salmon may die behind the dam."))
        assertTrue(PostFault.Number in faults("Biologists found 40 young salmon may die behind the Holt dam."))
        assertTrue(PostFault.Number in faults("Biologists found half of young salmon may die behind the dam."))
        assertTrue(PostFault.Name in faults("Biologists at Oslo College found young salmon may die behind the dam."))
        assertTrue(PostFault.Negation in faults("Biologists found young salmon may not die behind the Holt dam."))
        assertTrue(PostFault.Hedge in faults("Biologists found 40 percent of young salmon die behind the Holt dam."))
        assertTrue(PostFault.Words in faults("Salmon may struggle everywhere since modern engineering ignores nature."))
        assertTrue(PostFault.QuotationMark in faults("Biologists found young salmon may “die” behind the Holt dam."))
        assertTrue(PostFault.StockPhrase in faults("Biologists take a deep dive: young salmon may die behind the dam."))
        assertTrue(PostFault.Length in faults("Biologists at Alder College found that young salmon may die in the"))
        assertTrue(PostFault.LinkOrTag in faults("Biologists found young salmon may die behind the Holt dam #salmon."))
    }

    @Test
    fun conditionsAndDoubtsAreNotLost() {
        fun hedge(
            line: String,
            source: String,
        ) = PostFault.Hedge in PostChecks.faults(line, source)
        val condition = "If the Holt dam is removed next year, salmon would return to the upper river within four years, engineers calculated."
        assertTrue(hedge("Salmon will return to the upper river within four years.", condition))
        assertTrue(hedge("Salmon would return to the upper river within four years.", condition))
        assertFalse(hedge("If the Holt dam is removed, salmon would return, engineers calculated.", condition))
        assertTrue(hedge("The salmon will come back to the river.", "Maybe the salmon will still come back to the upper part of the river."))
        assertTrue(hedge("Salmon return to the river within four years.", "In some rivers where a dam was removed, salmon return within four years."))
        assertTrue(hedge("The dam fills with mud in spring.", "The dam often fills with mud from the hills in spring."))
        assertFalse(hedge("The report about salmon came out.", "The long report about salmon came out in the spring."))
    }

    @Test
    fun amountsKeepTheirSignAndScale() {
        fun ok(
            line: String,
            source: String,
        ) = PostFault.Number !in PostChecks.faults(line, source)
        assertTrue(ok("It cost $30 million.", "It cost the county $30 million in total."))
        assertTrue(ok("Growth was 5% over 3 years.", "Growth was 5 percent over three years."))
        assertFalse(ok("It cost $30.", "It cost the county $30 million in total."))
        assertFalse(ok("It cost 30 million.", "It cost the county $30 million in total."))
        assertTrue(ok("It sold 1200 tickets.", "It sold 1,200 tickets in a day."))
    }

    @Test
    fun theAskedShapeMatchesAnAnswerInThatShape() {
        val shape = Regex(PostShortener.pattern(2))
        assertTrue(shape.matches("1. $good\n2. $good"))
        assertFalse(shape.matches("1. $good"))
    }
}
