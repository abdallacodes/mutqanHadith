package com.mutqan.hadith.ui

import com.mutqan.hadith.ui.review.openingCue
import org.junit.Assert.assertEquals
import org.junit.Test

/** The opening words a review card shows before it is turned over, so that there is something to recall from. */
class ReviewCueTest {

    @Test
    fun aLongMatnGivesItsFirstFourWordsAndAnEllipsis() {
        val matn = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى فَمَنْ كَانَتْ هِجْرَتُهُ"
        assertEquals("إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا…", openingCue(matn))
    }

    @Test
    fun aShortMatnGivesNoCueSinceItWouldGiveMostOfItAway() {
        assertEquals("", openingCue("الدِّينُ النَّصِيحَةُ"))
        assertEquals("", openingCue("لَا تَغْضَبْ قَالَ فَرَدَّدَ مِرَارًا قَالَ لَا تَغْضَبْ"))
    }

    @Test
    fun aStrayQuoteMarkFromTheSourceIsNotCountedAsAWord() {
        val matn = "\" إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى فَمَنْ"
        assertEquals("إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا…", openingCue(matn))
    }
}
