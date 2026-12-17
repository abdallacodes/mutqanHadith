package com.mutqan.hadith.data.library

import com.mutqan.hadith.data.text.ArabicNormalizer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The library's search index is written by tools/import_sunnah.py and queried through [ArabicNormalizer]: both must make
 * the same words of a text. tools/test_import_sunnah.py checks the Python side against the same vectors.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArabicSearchVectorsTest {

    @Test
    fun normalizerMakesTheSameWordsAsTheImportTool() {
        val json = javaClass.classLoader!!.getResourceAsStream("arabic_search_vectors.json")!!.bufferedReader().readText()
        val vectors = JSONObject(json).getJSONArray("vectors")
        for (i in 0 until vectors.length()) {
            val v = vectors.getJSONObject(i)
            val text = v.getString("text")
            val tokens = v.getJSONArray("tokens").let { a -> List(a.length()) { a.getString(it) } }
            assertEquals(text, v.getString("normalized"), ArabicNormalizer.normalize(text))
            assertEquals(text, tokens, ArabicNormalizer.searchTokens(text))
        }
    }
}
