package com.mutqan.hadith.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class HadithNumbersTest {
    @Test
    fun aPlainNumberStaysAsItIs() {
        assertEquals("1", HadithNumbers.display("1"))
        assertEquals("5709-5712", HadithNumbers.display("5709-5712"))
    }

    @Test
    fun aLetteredNarrationIsCountedInAbjadOrder() {
        assertEquals("8 أ", HadithNumbers.display("8 a"))
        assertEquals("8 ب", HadithNumbers.display("8 b"))
        assertEquals("8 ج", HadithNumbers.display("8 c"))
        assertEquals("1211 ي", HadithNumbers.display("1211 j"))
    }

    @Test
    fun aLetterWrittenAgainstTheNumberGetsItsSpace() {
        assertEquals("402 ب", HadithNumbers.display("402b"))
    }

    @Test
    fun listsTakeTheArabicComma() {
        assertEquals("272، 273", HadithNumbers.display("272, 273"))
        assertEquals("904 أ، ب", HadithNumbers.display("904 a, b"))
        assertEquals("961 أ، 961 ب", HadithNumbers.display("961 a, 961 b"))
    }

    @Test
    fun theIntroductionIsNamedInArabic() {
        assertEquals("المقدمة 8", HadithNumbers.display("Introduction 8"))
    }
}
