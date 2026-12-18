package com.mutqan.hadith.ui.review

import com.mutqan.hadith.data.text.ArabicNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How a new hadith's matn is hidden, a stage at a time, while it is learned. */
class LearnFadingTest {

    /** An-Nawawi 3: a chain-less opening, honorifics, a quoted body of five phrases and a takhrij in brackets. */
    private val a = "عَنْ أَبِي عَبْدِ الرَّحْمَنِ عَبْدِ اللَّهِ بْنِ عُمَرَ بْنِ الْخَطَّابِ رَضِيَ اللَّهُ عَنْهُمَا قَالَ: " +
        "سَمِعْت رَسُولَ اللَّهِ صلى الله عليه و سلم يَقُولُ: \" بُنِيَ الْإِسْلَامُ عَلَى خَمْسٍ: شَهَادَةِ أَنْ لَا إلَهَ إلَّا اللَّهُ " +
        "وَأَنَّ مُحَمَّدًا رَسُولُ اللَّهِ، وَإِقَامِ الصَّلَاةِ، وَإِيتَاءِ الزَّكَاةِ، وَحَجِّ الْبَيْتِ، وَصَوْمِ رَمَضَانَ\".\n" +
        "[رَوَاهُ الْبُخَارِيُّ]، [وَمُسْلِمٌ]."

    /** An-Nawawi 7: a quote mark is stuck to the word that opens a phrase. */
    private val b = "عَنْ أَبِي رُقَيَّةَ تَمِيمِ بْنِ أَوْسٍ الدَّارِيِّ رَضِيَ اللهُ عَنْهُ أَنَّ النَّبِيَّ صلى الله عليه وسلم قَالَ: " +
        "\"الدِّينُ النَّصِيحَةُ.\" قُلْنَا: لِمَنْ؟ قَالَ: \"لِلَّهِ، وَلِكِتَابِهِ، وَلِرَسُولِهِ، وَلِأَئِمَّةِ الْمُسْلِمِينَ وَعَامَّتِهِمْ.\""

    /** Plain words that are all content words, with no punctuation. */
    private val pool = listOf("كتاب", "مسجد", "بيت", "طريق", "ماء", "جبل", "بحر", "نهر", "شجر", "حجر", "سماء", "ارض", "ليل", "نهار")

    private fun words(count: Int) = pool.take(count).joinToString(" ")

    private fun hiddenPieces(matn: String, step: LearnStep): List<String> {
        val pieces = LearnFading.pieces(matn)
        return LearnFading.hidden(pieces, step).sorted().map { pieces[it] }
    }

    @Test
    fun theMatnIsCutIntoWordsAndWhitespaceThatJoinBackToIt() {
        assertEquals(a, LearnFading.pieces(a).joinToString(""))
        assertEquals(b, LearnFading.pieces(b).joinToString(""))
        val spaced = "كتاب  مسجد\n بيت "
        assertEquals(listOf("كتاب", "  ", "مسجد", "\n ", "بيت", " "), LearnFading.pieces(spaced))
    }

    @Test
    fun aLongMatnIsLearnedThroughAllThreeStages() {
        assertEquals(listOf(LearnStep.THIRD, LearnStep.TWO_THIRDS, LearnStep.OPENINGS), LearnFading.steps(a))
    }

    @Test
    fun theStagesAreNestedAndEachHidesMore() {
        val third = LearnFading.hidden(a, LearnStep.THIRD)
        val twoThirds = LearnFading.hidden(a, LearnStep.TWO_THIRDS)
        val openings = LearnFading.hidden(a, LearnStep.OPENINGS)

        assertTrue(third.isNotEmpty())
        assertTrue(twoThirds.containsAll(third) && twoThirds.size > third.size)
        assertTrue(openings.containsAll(twoThirds) && openings.size > twoThirds.size)
    }

    @Test
    fun whatHoldsTheSentenceTogetherIsNeverHidden() {
        val pieces = LearnFading.pieces(a)
        val hidden = LearnFading.hidden(pieces, LearnStep.OPENINGS)
        fun shown(piece: String) = assertFalse("$piece is hidden", pieces.indexOf(piece) in hidden)

        // The particles, the speech verbs and the short words.
        listOf("عَنْ", "قَالَ:", "يَقُولُ:", "لَا", "أَنْ").forEach(::shown)
        // The takhrij in brackets.
        listOf("[رَوَاهُ", "الْبُخَارِيُّ]،", "[وَمُسْلِمٌ].").forEach(::shown)
        // «رضي الله عنهما».
        val radiya = pieces.indexOf("رَضِيَ")
        (0..2).forEach { assertFalse(radiya + 2 * it in hidden) }
        // «صلى الله عليه و سلم» after «رسول الله»: five words, a space between each.
        val salla = pieces.indexOf("صلى")
        (0..4).forEach { assertFalse("honorific word $it is hidden", salla + 2 * it in hidden) }
        assertEquals("سلم", pieces[salla + 8])
    }

    @Test
    fun theFirstWordOfEachPhraseStaysToTheEnd() {
        val hidden = hiddenPieces(a, LearnStep.OPENINGS)

        listOf("بُنِيَ", "شَهَادَةِ", "وَإِقَامِ", "وَإِيتَاءِ", "وَحَجِّ", "وَصَوْمِ").forEach {
            assertFalse("$it is hidden", it in hidden)
        }
        assertTrue("الْإِسْلَامُ" in hidden)
        assertTrue("رَمَضَانَ\"." in hidden)
    }

    @Test
    fun aQuoteMarkStuckToAWordOpensAPhraseAtIt() {
        val hidden = hiddenPieces(b, LearnStep.OPENINGS)

        assertFalse("\"الدِّينُ" in hidden)
        assertTrue("النَّصِيحَةُ.\"" in hidden)
    }

    @Test
    fun theSameWordsAreHiddenWithOrWithoutTashkeel() {
        val bare = ArabicNormalizer.stripDiacritics(a)
        LearnStep.entries.forEach { step ->
            assertEquals("$step", LearnFading.hidden(a, step), LearnFading.hidden(bare, step))
        }
        assertEquals(LearnFading.steps(a), LearnFading.steps(bare))
    }

    @Test
    fun theStagesAMatnGetsFollowTheNumberOfItsContentWords() {
        assertEquals(emptyList<LearnStep>(), LearnFading.steps(words(5)))
        assertEquals(emptyList<LearnStep>(), LearnFading.steps(words(LearnFading.OPENINGS_FROM - 1)))
        assertEquals(listOf(LearnStep.OPENINGS), LearnFading.steps(words(LearnFading.OPENINGS_FROM)))
        assertEquals(listOf(LearnStep.OPENINGS), LearnFading.steps(words(9)))
        assertEquals(listOf(LearnStep.OPENINGS), LearnFading.steps(words(LearnFading.ALL_STEPS_FROM - 1)))
        assertEquals(LearnStep.entries, LearnFading.steps(words(LearnFading.ALL_STEPS_FROM)))
        assertEquals(LearnStep.entries, LearnFading.steps(words(14)))
    }

    @Test
    fun aMatnWithoutPunctuationKeepsOnlyItsFirstWordAtTheEnd() {
        val matn = words(9)

        // Words sit at the even places of the pieces, the spaces between them at the odd ones.
        assertEquals((1 until 9).map { it * 2 }.toSet(), LearnFading.hidden(matn, LearnStep.OPENINGS))
    }
}
