package com.mutqan.hadith.ui.review

import com.mutqan.hadith.data.text.ArabicNormalizer

/**
 * A stage of learning a new hadith, after it has been read whole: which of its words are hidden. The stages are nested,
 * so a word hidden at one stays hidden at the next.
 */
enum class LearnStep {
    /** About a third of the words. */
    THIRD,

    /** About two thirds. */
    TWO_THIRDS,

    /** Every word but the first of each phrase. */
    OPENINGS,
}

/**
 * How a new hadith's matn is hidden while it is learned, before the first real recall. The matn is cut at whitespace,
 * and a word is hidden whole, with its attached letters and its tashkeel, so no mark is left floating. What holds the
 * sentence together and gives no content away is never hidden: short particles, the speech verbs, the honorific
 * formulas and a bracketed takhrij («[رواه البخاري]»). The rest, the content words, are hidden by their place in the
 * matn; the first content word of each phrase (after «، ؛ : . ؟ !» or a quote mark) stays to the end. The rule reads
 * the letters without tashkeel, so the matn with or without it hides the same words.
 */
object LearnFading {
    /** The content words a matn needs for all three stages; with fewer, but at least [OPENINGS_FROM], it gets the last. */
    const val ALL_STEPS_FROM = 12
    const val OPENINGS_FROM = 7

    private val PIECES = Regex("\\s+|\\S+")
    private const val PHRASE_BREAKS = "،؛:.?!؟\"«»“”"

    /** Particles and speech verbs, in [ArabicNormalizer.normalize] form («على» is «علي»). */
    private val ALWAYS_SHOWN = setOf(
        "في", "من", "عن", "علي", "الي", "ان", "لا", "ما", "لم", "لن", "قد", "ثم", "او", "يا", "اذا", "اذ", "هو", "هي",
        "قال", "قالت", "فقال", "يقول",
    )

    /** The honorific formulas, word by word, in the same form; «و سلم» is sometimes written apart. */
    private val HONORIFICS = listOf(
        listOf("صلي", "الله", "عليه", "وسلم"),
        listOf("صلي", "الله", "عليه", "و", "سلم"),
        listOf("رضي", "الله", "عنه"),
        listOf("رضي", "الله", "عنها"),
        listOf("رضي", "الله", "عنهما"),
        listOf("رضي", "الله", "عنهم"),
    )

    /** A matn cut into its words and the whitespace between them, in order; joined they give the matn back. */
    fun pieces(matn: String): List<String> = PIECES.findAll(matn).map { it.value }.toList()

    /** The stages a matn is learned through: all three for a long one, the last alone for a short one, none for a few words. */
    fun steps(matn: String): List<LearnStep> {
        val count = analyse(pieces(matn)).content.size
        return when {
            count >= ALL_STEPS_FROM -> LearnStep.entries
            count >= OPENINGS_FROM -> listOf(LearnStep.OPENINGS)
            else -> emptyList()
        }
    }

    /** The indices, in [pieces] of [matn], of the words hidden at [step]. */
    fun hidden(matn: String, step: LearnStep): Set<Int> = hidden(pieces(matn), step)

    fun hidden(pieces: List<String>, step: LearnStep): Set<Int> {
        val words = analyse(pieces)
        return words.content.withIndex().filter { (k, i) ->
            i !in words.openings && when (step) {
                LearnStep.THIRD -> k % 3 == 2
                LearnStep.TWO_THIRDS -> k % 3 != 0
                LearnStep.OPENINGS -> true
            }
        }.mapTo(HashSet()) { it.value }
    }

    private class Words(val content: List<Int>, val openings: Set<Int>)

    private fun bare(piece: String): String = ArabicNormalizer.normalize(piece).filter { it in '\u0621'..'\u064A' }

    private fun analyse(pieces: List<String>): Words {
        val bare = pieces.map(::bare)
        val words = pieces.indices.filter { bare[it].isNotEmpty() }
        val fixed = HashSet<Int>()
        for (w in words.indices) {
            for (formula in HONORIFICS) {
                if (w + formula.size <= words.size && formula.indices.all { bare[words[w + it]] == formula[it] }) {
                    formula.indices.mapTo(fixed) { words[w + it] }
                }
            }
        }
        val content = mutableListOf<Int>()
        val openings = HashSet<Int>()
        var phraseStart = true
        var inBrackets = false
        for (i in pieces.indices) {
            val piece = pieces[i]
            if (piece.isBlank()) continue
            if ('[' in piece) inBrackets = true
            // A mark before the word («"الدين») opens a phrase at it; one after it («الله،») opens the next.
            val lead = piece.takeWhile { !it.isLetter() }
            if (lead.any { it in PHRASE_BREAKS }) phraseStart = true
            val word = bare[i]
            if (word.length > 2 && word !in ALWAYS_SHOWN && i !in fixed && !inBrackets) {
                if (phraseStart) openings += i
                content += i
                phraseStart = false
            }
            if (']' in piece) inBrackets = false
            if (piece.drop(lead.length).any { it in PHRASE_BREAKS }) phraseStart = true
        }
        return Words(content, openings)
    }
}
