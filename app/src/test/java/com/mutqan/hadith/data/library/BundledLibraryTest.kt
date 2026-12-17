package com.mutqan.hadith.data.library

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Opens the library the build bundled, the way the app does. Room refuses a file packed against another schema
 * ("cannot verify the data integrity"), so this is what stops an APK whose library was not packed again after the
 * library's tables changed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BundledLibraryTest {

    @Test
    fun bundledLibraryOpensAsTheAppOpensIt() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = LibraryDatabase.fromAsset(context)
        try {
            val dao = db.libraryDao()
            val shelf = dao.collections()
            assertEquals("bukhari", shelf.first().id)
            assertTrue(shelf.sumOf { it.hadithCount } > 40_000)
            assertEquals("sunnah.com", dao.meta("attribution"))
        } finally {
            db.close()
            context.deleteDatabase("library.db")
        }
    }
}
