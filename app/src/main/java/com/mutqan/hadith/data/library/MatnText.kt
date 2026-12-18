package com.mutqan.hadith.data.library

import com.mutqan.hadith.data.text.ArabicNormalizer

/** Text rules for a matn as sunnah.com writes it (UI review P2-2, P1-4), kept apart from the reading so they can be tested alone. */
internal object MatnText {

    /**
     * [text] as the reader shows it: the dashes around a blessing on a Companion dropped («عمر ـ رضى الله عنه ـ على» ->
     * «عمر رضى الله عنه على»), «صلى الله عليه وسلم» vowelled in a vowelled matn, each quotation mark against the words it
     * quotes («" إنما … إليه "» -> «"إنما … إليه"», so a closing mark never wraps onto a line of its own), and no dash left
     * at its start. Expects marks that pair up (see LibraryReader.balanced).
     */
    fun tidy(text: String): String {
        var out = text.replace(DASHED_BLESSING) { " ${it.groupValues[1]} " }
        if (isVowelled(out)) out = out.replace(BARE_SALAWAT, VOWELLED_SALAWAT)
        out = tightQuotes(out)
        return out.replace(SPACES, " ").trim().trimStart('ـ', '-', '\u2013', ' ', '،').trim()
    }

    /**
     * Whether a matn only points back to the hadith before it: its last sentence is a word such as «نحوه», «بمثله» or
     * «بهذا» («… يوم بدر. نحوه»), or it says «ساق الحديث» / «بهذا الإسناد». A matn that ends «… أو نحوه» is whole.
     */
    fun pointsBack(matn: String): Boolean {
        val bare = ArabicNormalizer.stripDiacritics(matn).replace('إ', 'ا').replace('أ', 'ا')
        if ("ساق الحديث" in bare || "بهذا الاسناد" in bare) return true
        val last = bare.split('.', '\n').map { it.trim(*SENTENCE_JUNK) }.lastOrNull { it.isNotEmpty() } ?: return false
        return last in REPEAT_WORDS
    }

    /** Opening marks lose the space after them, closing marks the space before them; marks are taken in pairs. */
    private fun tightQuotes(text: String): String {
        val out = StringBuilder()
        var open = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '"') {
                out.append(c)
                i++
                continue
            }
            if (open) {
                while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
                out.append(c)
                i++
            } else {
                out.append(c)
                i++
                while (i < text.length && text[i] == ' ') i++
            }
            open = !open
        }
        return out.toString()
    }

    /** More than a handful of short vowels: the matn is written vowelled. */
    private fun isVowelled(text: String): Boolean = text.count { it in '\u064B'..'\u0652' } >= MIN_VOWELS

    /** «ـ رضى الله عنه ـ», with a hyphen or a tatweel on each side; group 1 is the blessing. */
    private val DASHED_BLESSING = Regex("[ـ\\-\u2013]\\s*(رض[ىي] الله(?: تعالى)? عن(?:ه|ها|هما|هم))\\s*[ـ\\-\u2013]")

    /** The blessing as sunnah.com writes it, unvowelled, standing as words of its own. */
    private val BARE_SALAWAT = Regex("(?<![\\p{L}\\p{M}])صلى الله عليه وسلم(?![\\p{L}\\p{M}])")
    private const val VOWELLED_SALAWAT = "صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ"
    private const val MIN_VOWELS = 10

    private val SPACES = Regex(" {2,}")
    private val SENTENCE_JUNK = charArrayOf(' ', '"', '،', ',', ':', 'ـ', '-', '\u2013')
    private val REPEAT_WORDS = setOf("نحوه", "بنحوه", "نحوها", "بنحوها", "مثله", "بمثله", "مثلها", "بمثلها", "بمعناه", "بهذا", "بذلك")
}
