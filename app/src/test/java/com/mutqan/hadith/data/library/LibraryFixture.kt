package com.mutqan.hadith.data.library

import android.content.Context
import androidx.room.Room
import java.io.File

/**
 * The small library the import tool packs from real rows of the pinned sunnah.com dump (library_fixture.db), opened the
 * way the app opens the bundled one. Its ids, for tests that need real hadiths and narrators:
 *
 *     bukhari (book 1)   100010 100020 100030 100040      book 2: 100080
 *     muslim (book 3)    301020 301030
 *     abudawud (book 4)  946100
 *     tirmidhi (book 5)  727010
 *     riyadussalihin (book 6)  1700010 1700020
 *     forty (shelf position 6; no. 3 and no. 30 of each book)
 *         book 7, an-Nawawi (chains borrowed)  1500030 1500300
 *         book 8, the Qudsi hadiths (no chains)  1510030 1510300
 *         book 9, ad-Dihlawi (no chains)  1530030 1530300
 *
 * 100040, 301030, 1700010, 1700020 and the five Forty hadiths other than 1500030 have no chain; the others do (1500030's is
 * a copy of 100080's). Narrators: 469, 488, 490 and 1807 among
 * others; 2069 is a Companion.
 */
object LibraryFixture {
    const val BUKHARI_1 = 100010L
    const val BUKHARI_2 = 100020L
    const val BUKHARI_3 = 100030L
    const val BUKHARI_4_NO_CHAIN = 100040L
    const val BUKHARI_8 = 100080L
    const val MUSLIM_8A = 301020L
    const val MUSLIM_8B_NO_CHAIN = 301030L
    const val ABU_DAWUD = 946100L
    const val TIRMIDHI = 727010L
    const val RIYAD_1_NO_CHAIN = 1700010L
    const val RIYAD_2_NO_CHAIN = 1700020L
    const val FORTY_3_BORROWED = 1500030L
    const val FORTY_30_NO_CHAIN = 1500300L
    const val QUDSI_3 = 1510030L
    const val QUDSI_30 = 1510300L
    const val DIHLAWI_3 = 1530030L
    const val DIHLAWI_30 = 1530300L

    /** Every hadith of the fixture, in the order of the shelf. */
    val ALL_HADITHS = listOf(
        BUKHARI_1, BUKHARI_2, BUKHARI_3, BUKHARI_4_NO_CHAIN, BUKHARI_8, MUSLIM_8A, MUSLIM_8B_NO_CHAIN, ABU_DAWUD, TIRMIDHI,
        RIYAD_1_NO_CHAIN, RIYAD_2_NO_CHAIN, FORTY_3_BORROWED, FORTY_30_NO_CHAIN, QUDSI_3, QUDSI_30, DIHLAWI_3, DIHLAWI_30,
    )

    /**
     * The fixture copied out of the test resources and opened; close it with [LibraryDatabase.close]. [onCallingThread]
     * runs every query on the thread that asks, as a UI test needs: there a query on Room's own threads finishes after
     * Compose reports idle, so the screen still shows the page before.
     */
    fun open(context: Context, name: String = "library-test.db", onCallingThread: Boolean = false): LibraryDatabase {
        val file = File(context.cacheDir, "library_fixture.db")
        LibraryFixture::class.java.classLoader!!.getResourceAsStream("library_fixture.db")!!.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        if (!onCallingThread) return LibraryDatabase.fromFile(context, file, name = name)
        return Room.databaseBuilder(context, LibraryDatabase::class.java, name)
            .createFromFile(file)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .allowMainThreadQueries()
            .setQueryExecutor { command -> command.run() }
            .build()
    }
}
