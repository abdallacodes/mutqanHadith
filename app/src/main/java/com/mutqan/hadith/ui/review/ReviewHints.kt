package com.mutqan.hadith.ui.review

import com.mutqan.hadith.data.text.ArabicNormalizer

/** What a hint gives away about a layer 1 hadith, in the order the hints are given. */
enum class HintKind {
    /** The first letter of the Companion's name. */
    COMPANION,

    /** The takhrij: which collections hold the hadith. */
    TAKHRIJ,
}

/** The hints this card has, in order: the Companion if it names one, then the takhrij if it has one. */
val ReviewCard.hintKinds: List<HintKind>
    get() = buildList {
        if (sahabi.isNotBlank()) add(HintKind.COMPANION)
        if (takhrij.isNotBlank()) add(HintKind.TAKHRIJ)
    }

/** How many of the matn's first words a card shows before the reveal (المطلع). */
const val OPENING_WORDS = 4

/**
 * The opening words of a matn, the cue a card shows before it is turned over: its first [words] words and an ellipsis.
 * Blank for a matn so short that its opening would give most of it away.
 */
fun openingCue(matn: String, words: Int = OPENING_WORDS): String {
    // Words only: a lone quote mark or dash from the source text is not part of the cue.
    val all = matn.trim().split(Regex("\\s+")).filter { word -> word.any { it.isLetter() } }
    return if (all.size <= words * 2) "" else all.take(words).joinToString(" ") + ELLIPSIS
}

private const val NON_JOINING_LETTERS = "اأإآدذرزوؤةىء"
private const val TATWEEL = "ـ"
private const val ELLIPSIS = "…"

/**
 * The start of a Companion's name, enough to jog the memory and no more: its first letter, joined to the dots that
 * stand for the rest, as «عـ…» for «عمر بن الخطاب». A letter that does not join to the next is left bare.
 */
fun companionHint(name: String): String {
    val first = ArabicNormalizer.stripDiacritics(name).firstOrNull { it.isLetter() } ?: return ""
    val joins = first in '؀'..'ۿ' && first !in NON_JOINING_LETTERS
    return first + (if (joins) TATWEEL else "") + ELLIPSIS
}
