package com.mutqan.hadith.data.text

/** Produces the diacritic-free, orthographically unified form used for Arabic search. */
object ArabicNormalizer {

    private val DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val WHITESPACE = Regex("\\s+")

    /** [text] without its tashkeel and tatweel, every letter as written. */
    fun stripDiacritics(text: String): String = text.replace(DIACRITICS, "")

    fun normalize(text: String): String =
        text
            .replace(DIACRITICS, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace(WHITESPACE, " ")
            .trim()

    private val SEARCH_TOKEN = Regex("[\\u0621-\\u064A\\u0660-\\u06690-9]+")

    /**
     * The words of [text] as the library's search index holds them: [normalize]d, punctuation dropped. The index is
     * written with the same rule by tools/import_sunnah.py (`search_tokens`); arabic_search_vectors.json keeps the two
     * in step.
     */
    fun searchTokens(text: String): List<String> = SEARCH_TOKEN.findAll(normalize(text)).map { it.value }.toList()
}
