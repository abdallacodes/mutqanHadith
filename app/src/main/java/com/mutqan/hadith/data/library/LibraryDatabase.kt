package com.mutqan.hadith.data.library

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * The bundled library, read-only. It is not built on the phone: tools/import_sunnah.py builds it from sunnah.com's
 * table and packs it against this schema (app/schemas/…LibraryDatabase/N.json), and Gradle puts the file in the APK,
 * gzipped, as [ASSET]. Room unzips it into place on first open (the app shows
 * how far it has got: [LibraryUnpacking]).
 *
 * Refreshing the library bumps [VERSION] together with the packed file. The old copy is then discarded and the new one
 * copied (destructive migration is the point here: nothing of the learner's lives in this database, see
 * [com.mutqan.hadith.data.db.MutqanDatabase]).
 *
 * Besides the Room tables the file holds `hadith_search`, a contentless FTS4 index (docid = hadith id) over each
 * hadith's words in [com.mutqan.hadith.data.text.ArabicNormalizer] form; Room does not know it, so it is queried raw.
 */
@Database(
    entities = [
        LibraryCollectionEntity::class,
        LibraryBookEntity::class,
        LibraryChapterEntity::class,
        LibraryHadithEntity::class,
        LibrarySectionEntity::class,
        LibraryGradeEntity::class,
        LibraryNarratorEntity::class,
        LibraryChainEntity::class,
        LibraryChainLinkEntity::class,
        LibraryMetaEntity::class,
    ],
    version = LibraryDatabase.VERSION,
    exportSchema = true,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        /** The library's version: bump it with every refresh of the packed file. */
        const val VERSION = 2
        const val ASSET = "library/library.db.gzip"
        private const val NAME = "library.db"

        @Volatile
        private var instance: LibraryDatabase? = null

        fun getInstance(context: Context): LibraryDatabase =
            instance ?: synchronized(this) {
                instance ?: fromAsset(context.applicationContext).also { instance = it }
            }

        fun fromAsset(context: Context): LibraryDatabase =
            Room.databaseBuilder(context, LibraryDatabase::class.java, NAME)
                .createFromInputStream { GZIPInputStream(LibraryUnpacking.track(context.assets.open(ASSET)), 1 shl 16) }
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()

        /** A library opened from a packed file, as tests do with the fixture the import tool builds. */
        fun fromFile(context: Context, file: File, name: String = NAME): LibraryDatabase =
            Room.databaseBuilder(context, LibraryDatabase::class.java, name)
                .createFromFile(file)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
