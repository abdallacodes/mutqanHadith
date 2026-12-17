package com.mutqan.hadith.data.library

import com.mutqan.hadith.data.entity.CatalogGroupEntity
import com.mutqan.hadith.data.entity.HadithEntity
import com.mutqan.hadith.data.entity.NarratorEntity
import com.mutqan.hadith.data.relation.HadithPlacement
import com.mutqan.hadith.data.relation.HadithWithFullSanad
import com.mutqan.hadith.data.relation.SanadLink
import com.mutqan.hadith.data.text.ArabicNormalizer
import com.mutqan.hadith.domain.narrator.NarratorNormalizer

/**
 * Turns the library's rows into the hadiths and narrators the app works with. Every read is bounded: by id, by book or
 * by a limit; nothing here reads the whole library.
 */
class LibraryReader(private val dao: LibraryDao) {
    @Volatile
    private var shelf: Map<String, LibraryCollectionEntity>? = null

    suspend fun hadith(id: Long): HadithWithFullSanad? = hadiths(listOf(id)).firstOrNull()

    /** The hadiths of [ids] that the library holds, in the order of [ids]. */
    suspend fun hadiths(ids: Collection<Long>): List<HadithWithFullSanad> {
        if (ids.isEmpty()) return emptyList()
        val wanted = ids.distinct()
        val rows = wanted.chunked(CHUNK).flatMap { dao.hadiths(it) }.associateBy { it.id }
        val found = wanted.mapNotNull(rows::get)
        if (found.isEmpty()) return emptyList()
        val foundIds = found.map { it.id }
        val sections = foundIds.chunked(CHUNK).flatMap { dao.sections(it) }.groupBy { it.hadithId }
        val grades = foundIds.chunked(CHUNK).flatMap { dao.grades(it) }.groupBy { it.hadithId }
        val links = foundIds.chunked(CHUNK).flatMap { dao.links(it) }.groupBy { it.hadithId }
        val chapters = found.map { it.chapterId }.distinct().chunked(CHUNK)
            .flatMap { dao.chaptersById(it) }.associateBy { it.id }
        val primary = found.associate { h ->
            h.id to links[h.id].orEmpty().filter { it.chainIndex == h.primaryChain && !it.coNarrator }
        }
        val people = primary.values.flatten().map { it.narratorId }.distinct().chunked(CHUNK)
            .flatMap { dao.narrators(it) }.associateBy { it.id }
        val shelf = collections()
        return found.map { h ->
            val chain = primary.getValue(h.id).mapNotNull { link ->
                val person = people[link.narratorId] ?: return@mapNotNull null
                SanadLink(link.orderIndex, link.term.orEmpty(), person.inChain(link))
            }
            HadithWithFullSanad(hadithOf(h, sections[h.id].orEmpty(), grades[h.id].orEmpty(), chapters[h.chapterId], chain, shelf[h.collectionId]), chain)
        }
    }

    /** The hadiths of a book, in its order. A book holds hundreds at most. */
    suspend fun hadithIdsInBook(bookId: Long): List<Long> = dao.hadithsInBook(bookId).map { it.id }

    suspend fun hadithsInBook(bookId: Long): List<HadithEntity> =
        hadiths(hadithIdsInBook(bookId)).map { it.hadith }

    /** Up to [limit] hadiths with the narrator in one of their chains, in the order of the shelf. */
    suspend fun hadithIdsThroughNarrator(narratorId: Long, limit: Int): List<Long> =
        dao.hadithIdsThroughNarrator(narratorId, limit)

    /** Ids of the hadiths whose words hold every word of [query], at most [limit] of them; none for a blank query. */
    suspend fun search(query: String, limit: Int): List<Long> {
        val words = ArabicNormalizer.searchTokens(query)
        if (words.isEmpty()) return emptyList()
        return dao.search(words.joinToString(" ") { "$it*" }, limit)
    }

    suspend fun narrator(id: Long): NarratorEntity? = dao.narrator(id)?.let {
        NarratorEntity(it.id, it.name, it.name, if (it.isCompanion) COMPANION_TIER else NARRATOR_TIER, hadithCount = it.hadithCount)
    }

    /** The shelf: each collection (negative id) and its books. A few hundred rows. */
    suspend fun groups(): List<CatalogGroupEntity> {
        val collections = dao.collections()
        val books = dao.allBooks()
        val collectionGroup = collections.associate { c -> c.id to -c.position.toLong() }
        return collections.map { c ->
            CatalogGroupEntity(-c.position.toLong(), null, c.title ?: c.id, "", c.position, c.hadithCount)
        } + books.mapNotNull { b ->
            val parent = collectionGroup[b.collectionId] ?: return@mapNotNull null
            CatalogGroupEntity(b.id, parent, b.title ?: b.bookNumber, "", b.position, b.hadithCount)
        }
    }

    /** The ones of [ids] that are hadiths of the library. */
    suspend fun knownHadithIds(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(CHUNK).flatMapTo(HashSet()) { dao.knownHadithIds(it) }

    /** The ones of [ids] that are narrators of the library. */
    suspend fun knownNarratorIds(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(CHUNK).flatMapTo(HashSet()) { dao.knownNarratorIds(it) }

    suspend fun placements(ids: Collection<Long>): List<HadithPlacement> =
        ids.distinct().chunked(CHUNK).flatMap { dao.placements(it) }

    private suspend fun collections(): Map<String, LibraryCollectionEntity> =
        shelf ?: dao.collections().associateBy { it.id }.also { shelf = it }

    private fun hadithOf(
        h: LibraryHadithEntity,
        sections: List<LibrarySectionEntity>,
        grades: List<LibraryGradeEntity>,
        chapter: LibraryChapterEntity?,
        chain: List<SanadLink>,
        collection: LibraryCollectionEntity?,
    ): HadithEntity {
        val matnParts = sections.filter { it.kind == "matn" }.ifEmpty { sections.filter { it.kind == "text" } }
        val matn = matnParts.joinToString(" ") { it.text.trim() }.trim(*EDGE_QUOTES).trim()
        val title = collection?.title ?: h.collectionId
        return HadithEntity(
            id = h.id,
            matnWithTashkeel = matn,
            matnClean = ArabicNormalizer.normalize(matn),
            sourceBook = title,
            hadithNumber = h.hadithNumber,
            chapter = chapter?.title?.let(::chapterName).orEmpty(),
            grade = grades.joinToString("، ") { g -> g.gradedBy?.let { "${g.grade} ($it)" } ?: g.grade },
            collector = title,
            takhrij = "$title ${h.hadithNumber}",
            sahabi = chain.lastOrNull()?.takeIf { it.narrator.tier == COMPANION_TIER }?.narrator?.fullName.orEmpty(),
            groupId = h.bookId,
            position = (collection?.position ?: 0) * SHELF_STRIDE + h.position,
        )
    }

    /** A chapter's title without its leading «باب», which the screens say themselves; blank for «باب» alone. */
    private fun chapterName(title: String): String {
        val words = title.trim().split(' ')
        val named = if (ArabicNormalizer.normalize(words.first()) == "باب") words.drop(1) else words
        return named.joinToString(" ").trim(' ', ':', '،', '-')
    }

    private fun LibraryNarratorEntity.inChain(link: LibraryChainLinkEntity) = NarratorEntity(
        id = id,
        // As the chain names him, put in the nominative («عن أبي هريرة» -> «أبو هريرة»), for a label or a card.
        primaryName = NarratorNormalizer.displayName(link.shownName).ifBlank { name },
        fullName = name,
        tier = when (link.role) {
            "sahabi" -> COMPANION_TIER
            "first" -> TEACHER_TIER
            else -> NARRATOR_TIER
        },
    )

    companion object {
        /** SQLite takes at most 999 arguments in one statement. */
        private const val CHUNK = 500

        /**
         * The quotation marks the matn sections often keep at their edges: the Prophet's words open in the chain's
         * section, so the matn ends on a lone closing mark.
         */
        private val EDGE_QUOTES = charArrayOf('"', '\u201c', '\u201d', '«', '»', ' ')

        /** More than any collection holds. */
        private const val SHELF_STRIDE = 1_000_000L
        const val COMPANION_TIER = "صحابي"
        const val TEACHER_TIER = "شيخ المصنف"
        const val NARRATOR_TIER = "راوٍ"
    }
}
