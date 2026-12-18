package com.mutqan.hadith.domain

import com.mutqan.hadith.domain.narrator.NarratorNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who a narrator's name names: the normalizer that reads a spelling. */
class NarratorIdentityTest {

    // -- Reading a name ---------------------------------------------------------------------

    @Test
    fun theNarrationsWordsAroundAName_areSetAside() {
        val parsed = NarratorNormalizer.parse("عن أبي هريرة رضي الله عنه")

        assertEquals("أبو هريرة", parsed.core)
        assertEquals("رضي الله عنه", parsed.blessing)
        assertTrue(parsed.titles.isEmpty())
        assertEquals("أبو هريرة", NarratorNormalizer.displayName("وعن أبي هريرة"))
    }

    @Test
    fun theBlessingInAnyOfItsFormsIsNotPartOfTheName() {
        listOf(
            "ابن عمر رضي الله عنهما" to "ابن عمر",
            "عائشة رضي الله تعالى عنها" to "عائشة",
            "أنس بن مالك رضي الله عنه" to "أنس بن مالك",
            "الزهري رحمه الله" to "الزهري",
            "مالك رحمه الله تعالى" to "مالك",
            "(عمر بن الخطاب) - رضي الله عنه -" to "عمر بن الخطاب",
        ).forEach { (raw, name) -> assertEquals(raw, name, NarratorNormalizer.displayName(raw)) }
    }

    @Test
    fun theTashkeelOfAFullyVowelledNameIsDropped() {
        assertEquals("ابن عمر", NarratorNormalizer.displayName("عَنِ ابْنِ عُمَرَ رَضِيَ اللَّهُ عَنْهُمَا"))
    }

    @Test
    fun aTitleIsKeptAsMetadataAndLeftOutOfTheName() {
        val parsed = NarratorNormalizer.parse("أمير المؤمنين أبي حفص عمر بن الخطاب")

        assertEquals("أبو حفص عمر بن الخطاب", parsed.core)
        assertEquals(listOf("أمير المؤمنين"), parsed.titles)
        assertEquals(listOf("أم المؤمنين"), NarratorNormalizer.parse("أم المؤمنين أم عبد الله عائشة").titles)
        assertEquals("أم عبد الله عائشة", NarratorNormalizer.displayName("أم المؤمنين أم عبد الله عائشة"))
    }

    @Test
    fun theHeadNounOfAKunyaIsPutInTheNominative() {
        assertEquals("أبو هريرة", NarratorNormalizer.displayName("أبي هريرة"))
        assertEquals("أبو بكرة", NarratorNormalizer.displayName("أبا بكرة"))
        assertEquals("أخو بني فلان", NarratorNormalizer.displayName("أخي بني فلان"))
    }

    @Test
    fun aNounInTheMiddleOfANameAndTheCompanionUbayyAreLeftAlone() {
        assertEquals("علي بن أبي طالب", NarratorNormalizer.displayName("علي بن أبي طالب"))
        // «أبي بن كعب»: there «أبي» is the Companion's own name, not the noun.
        assertEquals("أبي بن كعب", NarratorNormalizer.displayName("أبي بن كعب"))
        assertNotEquals(NarratorNormalizer.key("أبي بن كعب"), NarratorNormalizer.key("أبو كعب"))
    }

    @Test
    fun aNameIsNeverReducedToItsBlessing() {
        assertEquals("رضي الله عنه", NarratorNormalizer.displayName("رضي الله عنه"))
        assertEquals("", NarratorNormalizer.displayName("   "))
        assertEquals("", NarratorNormalizer.key(""))
    }

    @Test
    fun spellingsOfOneNameShareAKey() {
        val abuHurayra = listOf("أبو هريرة", "أبي هريرة", "أبا هريرة", "ابو هريرة", "عن أبي هريرة رضي الله عنه", "أَبُو هُرَيْرَةَ")
        assertEquals(1, abuHurayra.map(NarratorNormalizer::key).distinct().size)

        assertEquals(NarratorNormalizer.key("ابن عباس"), NarratorNormalizer.key("إبن عباس"))
        assertEquals(NarratorNormalizer.key("سلمة بن الأكوع"), NarratorNormalizer.key("سلمة ابن الأكوع"))
        assertEquals(NarratorNormalizer.key("عبد الله بن عمر"), NarratorNormalizer.key("عبدالله بن عمر"))
        assertEquals(NarratorNormalizer.key("عبد الله بن عمر"), NarratorNormalizer.key("عبد الله ابن عمر"))
        assertEquals(NarratorNormalizer.key("عبد الرحمن بن سمرة"), NarratorNormalizer.key("عبدالرحمن بن سمرة"))
        assertEquals(NarratorNormalizer.key("عائشة"), NarratorNormalizer.key("عائشه"))
        assertEquals(NarratorNormalizer.key("علي بن أبي طالب"), NarratorNormalizer.key("علي بن أبو طالب"))
        assertEquals(NarratorNormalizer.key("إسحاق بن إبراهيم"), NarratorNormalizer.key("اسحاق بن ابراهيم"))
    }

    @Test
    fun namesThatAreNotTheSameStayApart() {
        assertNotEquals(NarratorNormalizer.key("عبد الله بن عمر"), NarratorNormalizer.key("عبد الله بن عمرو"))
        assertNotEquals(NarratorNormalizer.key("همام بن منبه"), NarratorNormalizer.key("همام بن الحارث"))
        assertNotEquals(NarratorNormalizer.key("عقبة بن عامر"), NarratorNormalizer.key("عقبة بن الحارث"))
        assertNotEquals(NarratorNormalizer.key("سفيان"), NarratorNormalizer.key("أبو عمرو سفيان بن عبد الله"))
    }
}
