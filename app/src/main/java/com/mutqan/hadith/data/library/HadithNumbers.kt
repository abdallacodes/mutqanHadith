package com.mutqan.hadith.data.library

/**
 * sunnah.com's hadith numbers, written for an Arabic page: «8 a» and «402b» become «8 أ» and «402 ب», «272, 273»
 * becomes «272، 273» and «Introduction 8» becomes «المقدمة 8». Left raw, a Latin letter beside the number is
 * turned round by the bidi order («a 8») and reads as foreign on the page (UI review P2-1).
 */
internal object HadithNumbers {
    /** Lettered narrations are counted in abjad order, as Arabic books letter their sub-items: a -> أ, b -> ب, c -> ج… */
    private const val ABJAD = "أبجدهوزحطيكلمنسعفصقرشتثخذضظغ"

    private val introduction = Regex("""\bIntroduction\b""", RegexOption.IGNORE_CASE)
    private val digitThenLetter = Regex("""(\d)([A-Za-z])(?![A-Za-z])""")
    private val loneLetter = Regex("""(?<![A-Za-z])([A-Za-z])(?![A-Za-z])""")

    fun display(raw: String): String = raw.trim()
        .replace(introduction, "المقدمة")
        .replace(digitThenLetter, "$1 $2")
        .replace(loneLetter) { m ->
            val index = m.value.lowercase()[0] - 'a'
            ABJAD.getOrNull(index)?.toString() ?: m.value
        }
        .replace(",", "،")
}
