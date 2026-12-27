package org.crux.data.ai.scribe

import org.junit.Assert.assertTrue
import org.junit.Test

class SentencePenaltiesTest {
    private fun penalty(text: String) = SentencePenalties.of(text, isEnglish = true)

    @Test
    fun sentencesThatStandAloneAreKept() {
        listOf(
            "Bakers in the old town now start work two hours later than their parents did.",
            "Lena Ortiz said that she would reopen the bakery before the winter.",
            "Bread that rests overnight needs only half as much yeast, because time does the work.",
            "Scientists warn that this season’s rain will not refill the lakes.",
        ).forEach { assertTrue(it, penalty(it) < SentencePenalties.EXCLUDED) }
    }

    @Test
    fun sentencesThatLeanOnOthersAreNotOffered() {
        listOf(
            "This made the bakers start their work two hours later than before.",
            "But the bakers in the old town still start their work at three.",
            "None of this kept the bakers from opening their shops in the morning.",
            "Narrowly, that means the bakers have to start their work much later.",
            "In baking this is called resting, and in brewing it has another name.",
            "A year later, the bakers in the old town started their work at five.",
            "Already a baker by trade, he opened the first shop on the harbour.",
            "The bakery on the corner was the first one in the town, she said.",
            "Few of the bakers who went through that ordeal, opened a shop again.",
            "Consider the bakers in the old town, who start their work at five.",
            "By asking around in the old town, their agents found forty closed shops.",
            "Better flour and slower ovens would solve all of those problems.",
        ).forEach { assertTrue("$it ${penalty(it)}", penalty(it) >= SentencePenalties.EXCLUDED) }
    }

    @Test
    fun voicesQuestionsAndBrokenLinesAreNotOffered() {
        listOf(
            "I think bakers in the old town should start their work a little later.",
            "Your bread will taste better when it has rested for a whole night.",
            "Should the bakers in the old town start their work a little later?",
            "Bakers in the old town now start their work two hours later than",
            "Bakers in the old town “now start their work two hours later.",
            "(Bakers in the old town now start their work two hours later.)",
            "Bakers in the old town now start their work two hours later and…",
            "JOIN THE BAKERS OF THE OLD TOWN FOR A MORNING OF BREAD AND TEA.",
            "Lena Ortiz: Bakers in the old town now start their work much later.",
            "“Bakers in the old town ought to start their work later than now.”",
        ).forEach { assertTrue("$it ${penalty(it)}", penalty(it) >= SentencePenalties.EXCLUDED) }
    }
}
