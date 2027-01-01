package org.crux.data.ai.scribe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlideFiguresTest {
    private fun assertFigure(
        expected: String?,
        sentence: String,
    ) = assertEquals(sentence, expected, SlideFigures.find(sentence))

    @Test
    fun keepsTheScaleWordAndTheSign() {
        assertFigure("$2.5 billion", "The harbour repair cost $2.5 billion.")
        assertFigure("$5 million", "The town got $5 million, and spent it on trees.")
        assertFigure("€300m", "The bridge will need €300m by spring.")
        assertFigure("£1,200", "Each family received £1,200 in June.")
        assertFigure("₹500 crore", "The state set aside ₹500 crore for wells.")
        assertFigure("2.5 million euros", "The museum raised 2.5 million euros.")
    }

    @Test
    fun keepsTheWordsThatLimitTheNumber() {
        assertFigure("up to 40%", "Shade cools a street by up to 40%.")
        assertFigure("about 3 hours", "The ferry needs about 3 hours.")
        assertFigure("no more than 12 people", "The boat carries no more than 12 people.")
        assertFigure("Nearly 60 percent", "Nearly 60 percent of the wells ran dry.")
        assertFigure("40% or more", "Farms lost 40% or more of the harvest.")
    }

    @Test
    fun wordsThatOnlyLookLikeTheOtherHalfDoNoHarm() {
        assertFigure("40 percent", "The river lost 40 percent of its salmon.")
        assertFigure("10 percent", "The share fell to 10 percent.")
        assertFigure("2,000 people", "A crowd of 2,000 people came.")
        assertFigure("30%", "Someone and 30% of the staff left.")
    }

    @Test
    fun keepsTheUnitAndTheRate() {
        assertFigure("$20 per month", "The library card costs $20 per month.")
        assertFigure("30% less", "The new lamps use 30% less power.")
        assertFigure("5 percentage points", "Turnout rose by 5 percentage points.")
        assertFigure("3 times as many", "The pond now has 3 times as many frogs.")
        assertFigure("14 months", "The repair took 14 months.")
    }

    @Test
    fun aYearOrDateBesideTheFigureDoesNotMatter() {
        assertFigure("40%", "In 2023, 40% of the seeds failed.")
        assertFigure("$2 billion", "On 12 March the bank lost $2 billion.")
    }

    @Test
    fun yearsDatesVersionsAndRankingsAreNotFigures() {
        listOf(
            "The school opened in 1987.",
            "The vote is on March 12.",
            "Version 2.5 of the map came out quietly.",
            "The village ranks among the top 5% for rain.",
            "The team is No. 1 in the county.",
            "She was 40 years old at the time.",
            "The well was dug 10 years ago.",
            "In 10 years the glacier will be gone.",
            "The COVID-19 ward is empty.",
            "The shop is open 24/7.",
            "A 25-year-old baker won.",
            "Nobody is 100% sure.",
        ).forEach { assertNull(it, SlideFigures.find(it)) }
    }

    @Test
    fun anyDoubtMeansNoFigure() {
        listOf(
            // Two figures: one alone would hide the comparison.
            "Costs rose from $5 million to $9 million.",
            "Between 10% and 20% of birds return.",
            "About 10-20% of birds return.",
            // A scale word that is not known here.
            "De brug kostte €5 miljard.",
            "Il ponte costa €5 mld.",
            // A number without a unit.
            "The city planted 4,000 trees.",
            "The rule did not save 40% of the shops.",
            "One in 5 lamps is broken.",
            // The other half of the figure is written as a word.
            "One in 10 people has asthma.",
            "One person in every 10 people has asthma.",
            "Nine out of 10 people said yes.",
            "Growth of five to 10 percent is expected.",
            "Between five and 10 percent is expected.",
            "Nearly half of the 2,000 people surveyed said yes.",
            "Two thirds of about 500 users left.",
            "A quarter of its 300 readers wrote back.",
            "Forty percent of the 2,000 people said yes.",
            "Prices rose 10 percent to fifteen percent.",
            "Uno de cada 10 euros se pierde.",
            "",
        ).forEach { assertNull(it, SlideFigures.find(it)) }
    }

    @Test
    fun aLongSentenceKeepsItsPlainLayout() {
        val long =
            "The council said that the plan, which had been argued over " +
                "for a very long time in the old hall, would save 40% of the water."
        assertNull(SlideFigures.find(long))
    }

    @Test
    fun readsOtherLanguages() {
        assertFigure("2,5 Milliarden Euro", "Der Umbau kostet 2,5 Milliarden Euro.")
        assertFigure("Rund 40 Prozent", "Rund 40 Prozent der Bäume sind krank.")
        assertFigure("40 %", "La récolte a baissé de 40 % cette année.")
        assertFigure("लगभग 40 प्रतिशत", "लगभग 40 प्रतिशत कुएँ सूख गए।")
        assertFigure("約25億ドル", "修理には約25億ドルかかった。")
    }

    @Test
    fun partsKeepEveryWord() {
        assertEquals(SlideFigure("more than", "$2.5 billion", "a year"), SlideFigures.parts("more than $2.5 billion a year"))
        assertEquals(SlideFigure("", "40%", "less"), SlideFigures.parts("40% less"))
        assertEquals(SlideFigure("", "5", "percentage points"), SlideFigures.parts("5 percentage points"))
        assertEquals(SlideFigure("", "14 months", ""), SlideFigures.parts("14 months"))
        assertEquals(SlideFigure("", "2,5 Milliarden", "Euro"), SlideFigures.parts("2,5 Milliarden Euro"))
        assertEquals(SlideFigure("約", "25億ドル", ""), SlideFigures.parts("約25億ドル"))
    }

    @Test
    fun partsLeaveUnknownWordsTogether() {
        assertEquals(SlideFigure("", "4,000 trees", ""), SlideFigures.parts(" 4,000 trees "))
        assertEquals(SlideFigure("", "", ""), SlideFigures.parts(""))
    }
}
