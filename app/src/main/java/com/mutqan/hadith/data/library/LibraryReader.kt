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
    private var ownChains: Set<String>? = null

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
        // The hadiths a Forty hadith's chain is borrowed from, to name them under it.
        val sources = found.mapNotNull { it.chainFrom }.distinct().chunked(CHUNK).flatMap { dao.hadiths(it) }.associateBy { it.id }
        return found.map { h ->
            val chain = primary.getValue(h.id).mapNotNull { link ->
                val person = people[link.narratorId] ?: return@mapNotNull null
                SanadLink(link.orderIndex, link.term.orEmpty(), person.inChain(link))
            }
            val words = matnOf(sections[h.id].orEmpty(), links[h.id].orEmpty())
            val source = h.chainFrom?.let(sources::get)
            val hadith = hadithOf(h, words, grades[h.id].orEmpty(), chapters[h.chapterId], chain, shelf[h.collectionId])
            HadithWithFullSanad(if (source == null) hadith else hadith.borrowing(source, shelf[source.collectionId]), chain)
        }
    }

    /** The hadiths of a book, in its order. A book holds hundreds at most. */
    suspend fun hadithIdsInBook(bookId: Long): List<Long> = dao.hadithsInBook(bookId).map { it.id }

    /**
     * The hadiths of a book worth memorizing, in its order (UI review P1-4): without, in a collection that gives its own chains,
     * one sunnah.com does not split into chain and matn (a note, a chain quoted without its isnad, a repeat narration
     * «… بهذا»), or one whose matn only points back to the hadith before it ([MatnText.pointsBack]).
     */
    suspend fun hadithIdsToLearnInBook(bookId: Long): List<Long> {
        val rows = dao.hadithsInBook(bookId)
        val own = ownChains ?: dao.collectionsWithOwnChains().toSet().also { ownChains = it }
        val sections = rows.map { it.id }.chunked(CHUNK).flatMap { dao.sections(it) }.groupBy { it.hadithId }
        return rows.filter { h ->
            // A collection that carries no chains of its own (Riyad; the Forty, whose chains are borrowed) is never split.
            if (h.collectionId !in own) return@filter true
            val matn = sections[h.id].orEmpty().filter { it.kind == "matn" }
            matn.isNotEmpty() && !MatnText.pointsBack(matn.joinToString(" ") { it.text })
        }.map { it.id }
    }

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
        val chained = collections.associate { c -> c.id to c.hasChains }
        return collections.map { c ->
            CatalogGroupEntity(-c.position.toLong(), null, c.title ?: c.id, "", c.position, c.hadithCount, c.hasChains)
        } + books.mapNotNull { b ->
            val parent = collectionGroup[b.collectionId] ?: return@mapNotNull null
            val collectionChained = chained[b.collectionId] != false
            CatalogGroupEntity(
                b.id, parent, b.title ?: b.bookNumber, "", b.position, b.hadithCount, collectionChained && b.hasChains,
                showsTextOnly = collectionChained && !b.hasChains,
            )
        }
    }

    /** The ones of [ids] that are hadiths of the library. */
    suspend fun knownHadithIds(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(CHUNK).flatMapTo(HashSet()) { dao.knownHadithIds(it) }

    /** The ones of [ids] the library has no chain for; see [HadithEntity.hasChain]. */
    suspend fun textOnlyHadithIds(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(CHUNK).flatMapTo(HashSet()) { dao.textOnlyHadithIds(it) }

    /** The ones of [ids] that are narrators of the library. */
    suspend fun knownNarratorIds(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(CHUNK).flatMapTo(HashSet()) { dao.knownNarratorIds(it) }

    suspend fun placements(ids: Collection<Long>): List<HadithPlacement> =
        ids.distinct().chunked(CHUNK).flatMap { dao.placements(it) }

    private suspend fun collections(): Map<String, LibraryCollectionEntity> =
        shelf ?: dao.collections().associateBy { it.id }.also { shelf = it }

    private fun hadithOf(
        h: LibraryHadithEntity,
        matn: String,
        grades: List<LibraryGradeEntity>,
        chapter: LibraryChapterEntity?,
        chain: List<SanadLink>,
        collection: LibraryCollectionEntity?,
    ): HadithEntity {
        val title = collection?.title ?: h.collectionId
        val number = HadithNumbers.display(h.hadithNumber)
        return HadithEntity(
            id = h.id,
            matnWithTashkeel = matn,
            matnClean = ArabicNormalizer.normalize(matn),
            sourceBook = title,
            hadithNumber = number,
            chapter = chapter?.title?.let(::chapterName).orEmpty(),
            grade = grades.joinToString("، ") { g -> g.gradedBy?.let { "${g.grade} ($it)" } ?: g.grade },
            collector = title,
            takhrij = "$title $number",
            sahabi = chain.lastOrNull()?.takeIf { it.narrator.tier == COMPANION_TIER }?.narrator?.fullName.orEmpty(),
            groupId = h.bookId,
            position = (collection?.position ?: 0) * SHELF_STRIDE + h.position,
            // The same rule as textOnlyHadithIds.
            hasChain = collection?.hasChains != false && h.primaryChain != null,
        )
    }

    /** [this] with the chain of [source]: headed by its collector, and naming it. */
    private fun HadithEntity.borrowing(source: LibraryHadithEntity, collection: LibraryCollectionEntity?) = copy(
        collector = collection?.title ?: source.collectionId,
        chainFromId = source.id,
        chainFromCollection = source.collectionId,
        chainFromNumber = HadithNumbers.display(source.hadithNumber),
    )

    /**
     * The words of the hadith from its Companion on (sunnah.com leaves them in the chain's section: «عن ابن عمر أن رسول الله
     * ﷺ مر على رجل… فقال: دعه»; see [narrativeAfterChain]), then the matn sections. A
     * hadith with no marked matn is its unmarked text. A quotation mark left alone at an edge is dropped.
     */
    private fun matnOf(sections: List<LibrarySectionEntity>, links: List<LibraryChainLinkEntity>): String {
        val first = sections.indexOfFirst { it.kind == "matn" }
        if (first < 0) {
            // Unmarked text, or failing that the notes: a hadith sunnah.com gives only as a note on the one before it
            // («قال ابن شهاب وأخبرني أبو سلمة…») is all note.
            val whole = sections.filter { it.kind == "text" }.ifEmpty { sections.filter { it.kind == "note" } }
            return MatnText.tidy(balanced(whole.joinToString(" ") { it.text.trim() }))
        }
        val lead = sections.getOrNull(first - 1)?.takeIf { it.kind == "isnad" }?.let { narrativeAfterChain(it.text, links) }.orEmpty()
        val matn = sections.filter { it.kind == "matn" }.joinToString(" ") { it.text.trim() }
        return MatnText.tidy(balanced(listOf(lead, matn).filter { it.isNotBlank() }.joinToString(" ")))
    }

    /**
     * The end of [isnad] from its Companion on, as a hadith is quoted («عن عائشة زوج النبي ﷺ أن النبي ﷺ كان…»): the word
     * that leads to him, his name and what follows. A Companion the chain names only as a relative («عن أبيه», «عن جده»)
     * starts one narrator earlier, so that he is known. A chain whose Companion is not found keeps what is said after its
     * last narrator, without a blessing on him; blank when no narrator is found at all. When the words that lead to the
     * narrator it starts at are already the story («قال رقيت مع أبي هريرة على ظهر المسجد»), it starts with them.
     */
    private fun narrativeAfterChain(isnad: String, links: List<LibraryChainLinkEntity>): String {
        var end = -1
        var last: LibraryChainLinkEntity? = null
        var lastAt = -1
        val found = mutableListOf<Pair<LibraryChainLinkEntity, Int>>()
        for (link in links) {
            val at = isnad.indexOf(link.shownName, (end).coerceAtLeast(0))
            if (link.shownName.isNotBlank() && at >= 0) {
                end = at + link.shownName.length
                last = link
                lastAt = at
                found += link to at
            }
        }
        if (end < 0) return ""
        // The Companions at the end of the chain, with any co-narrator named beside them («عن المسور ومروان قالا»).
        var from = found.size
        while (from > 0 && found[from - 1].first.let { it.role == "sahabi" || it.coNarrator }) from--
        while (from < found.size && found[from].first.role != "sahabi") from++
        if (from < found.size) {
            while (from > 0 && isRelative(found[from].first.shownName)) from--
            val (link, nameAt) = found[from]
            var at = nameAt
            while (at > 0 && !isnad[at - 1].isWhitespace() && isnad[at - 1] !in LEADING_JUNK) at--
            if (isStory(link.gapText)) {
                val gapAt = isnad.lastIndexOf(link.gapText, at)
                if (gapAt >= 0) return isnad.substring(gapAt).trim(*LEADING_JUNK)
            }
            val before = isnad.substring(0, at).trimEnd(*LEADING_JUNK)
            if (link.role == "sahabi" && ArabicNormalizer.stripDiacritics(before.substringAfterLast(' ')) in HEARING_WORDS) {
                return companionsWords(isnad, nameAt + link.shownName.length)
            }
            return isnad.substring(before.lastIndexOf(' ') + 1).trim(*LEADING_JUNK)
        }
        if (last != null && isStory(last.gapText)) {
            val gapAt = isnad.lastIndexOf(last.gapText, lastAt)
            if (gapAt >= 0) return isnad.substring(gapAt).trim(*LEADING_JUNK)
        }
        // A name found inside a longer word ends at the end of that word.
        while (end < isnad.length && !isnad[end].isWhitespace() && isnad[end] !in LEADING_JUNK) end++
        var words = isnad.substring(end).trim(*LEADING_JUNK).split(' ').filter { it.isNotBlank() }
        val bare = words.take(3).map { ArabicNormalizer.stripDiacritics(it) }
        if (bare.size == 3 && bare[0] in setOf("رضى", "رضي") && bare[1] == "الله" && bare[2].trimEnd(*LEADING_JUNK).startsWith("عنه")) {
            words = words.drop(3)
        }
        return words.joinToString(" ").trim(*LEADING_JUNK)
    }

    /**
     * What the Companion says, when the narrator below him heard it («سمعت عمر بن الخطاب ـ رضى الله عنه ـ على المنبر قال
     * سمعت رسول الله ﷺ…» -> «سمعت رسول الله ﷺ…»): the words of [isnad] after his name ([nameEnd]), his blessing and,
     * when it comes within a few words, the verb that gives his words. Otherwise everything after his name and blessing
     * («سمعت أنسا عن النبي ﷺ قال» -> «عن النبي ﷺ قال»). UI review P1-4.
     */
    private fun companionsWords(isnad: String, nameEnd: Int): String {
        var end = nameEnd
        // A name found inside a longer word («أنسا») ends at the end of that word.
        while (end < isnad.length && !isnad[end].isWhitespace() && isnad[end] !in LEADING_JUNK) end++
        val words = isnad.substring(end).split(' ').filter { it.isNotBlank() }
        val bare = words.map { ArabicNormalizer.stripDiacritics(it).trim(*LEADING_JUNK) }
        val start = bare.indexOfFirst { it.isNotEmpty() && it !in BLESSING_WORDS }.takeIf { it >= 0 } ?: return ""
        var verb = -1
        for (i in start until minOf(bare.size, start + VERB_REACH)) {
            if (bare[i] in SPEECH_WORDS) {
                verb = i
                break
            }
            if (bare[i] == "عن") break
        }
        return words.drop(if (verb >= 0) verb + 1 else start).joinToString(" ").trim(*LEADING_JUNK)
    }

    /**
     * Whether the words before a narrator tell a story rather than how the hadith was passed on: three words or more,
     * the last of them no transmission word («قال رقيت مع», not «قال سمعت» or «مولى ابن عباس عن»).
     */
    private fun isStory(gap: String): Boolean {
        val words = ArabicNormalizer.stripDiacritics(gap).split(' ').map { it.trim(*LEADING_JUNK) }.filter { it.isNotEmpty() }
        if (words.size < 3) return false
        val lastWord = words.last().let { if (it.startsWith('و') && it.drop(1) in TRANSMISSION_WORDS) it.drop(1) else it }
        return lastWord !in TRANSMISSION_WORDS
    }

    /** Whether a chain names a narrator only as someone's relative: one word such as «أبيه», «جده» or «عمته». */
    private fun isRelative(shownName: String): Boolean {
        val word = ArabicNormalizer.stripDiacritics(shownName).replace('أ', 'ا').trim(*LEADING_JUNK)
        if (' ' in word) return false
        return listOf("ها", "ه").any { word.endsWith(it) && word.dropLast(it.length) in RELATIVES }
    }

    /**
     * [text] without the quotation mark left alone, when its marks do not pair up: the one at an edge, else the last
     * (a quote sunnah.com opens and never closes: «وقال يونس ومعمر " بوادره»).
     */
    private fun balanced(text: String): String {
        val out = text.trim()
        if (out.count { it == '"' } % 2 == 0) return out
        return when {
            out.endsWith('"') -> out.dropLast(1).trim()
            out.startsWith('"') -> out.drop(1).trim()
            else -> out.lastIndexOf('"').let { at -> (out.substring(0, at).trimEnd() + " " + out.substring(at + 1).trimStart()).trim() }
        }
    }

    /**
     * A chapter's title without its leading «باب», which the screens say themselves; blank for «باب» alone or with only
     * marks after it («باب ) )»).
     */
    private fun chapterName(title: String): String {
        val words = title.trimStart(' ', '-', '\u2013', ':', '.').split(' ').filter { it.isNotBlank() }
        val named = if (words.isNotEmpty() && ArabicNormalizer.normalize(words.first()) == "باب") words.drop(1) else words
        return named.joinToString(" ").trim(' ', ':', '،', '-').takeIf { name -> name.any { it.isLetter() } }.orEmpty()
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

        /** Words that end the lead-in to a narrator when it only says how the hadith reached the one after. */
        private val TRANSMISSION_WORDS = setOf(
            "عن", "أن", "أنه", "أنها", "سمع", "سمعت", "سمعنا", "سمعا", "حدثنا", "حدثني", "حدثه", "حدثهم", "حدثتني",
            "أخبرنا", "أخبرني", "أخبره", "أخبرهم", "أخبرتني", "أنبأنا", "أنبأني", "يحدث", "يقول", "يخبر", "يذكر", "ذكر",
            "قال", "قالت", "كلاهما", "كلهم", "جميعا", "رفعه", "يرفعه", "يبلغ", "به", "عنه", "جده", "أباه", "أبيه", "أمه",
        )

        /** The narrator below the Companion heard him: «سمعت عمر», «أنه سمع أبا هريرة». */
        private val HEARING_WORDS = setOf("سمعت", "سمع", "سمعنا", "سمعا")

        /** The verb that gives the Companion's words after his name («على المنبر قال»). */
        private val SPEECH_WORDS = setOf("قال", "قالت", "يقول", "تقول", "فقال", "فقالت")

        /** How far after the Companion's name his verb may come: «على المنبر قال» is three words. */
        private const val VERB_REACH = 4

        /** The blessing on a Companion as sunnah.com writes it after his name, without its dashes. */
        private val BLESSING_WORDS = setOf("رضى", "رضي", "الله", "تعالى", "عنه", "عنها", "عنهما", "عنهم")

        /** A relative's word without its «ه»/«ها», hamza dropped from the alif: «أبيه» -> «ابي». */
        private val RELATIVES = setOf("ابي", "ابا", "ابو", "جد", "ام", "عم", "عمت", "خال", "خالت", "اخي", "اخا", "اخو", "اخت", "جدت")

        /** What may stand between the last narrator and the story: punctuation and the dashes around a blessing. */
        private val LEADING_JUNK = charArrayOf(' ', '،', ',', '.', ':', 'ـ', '-', '\u2013')

        /** More than any collection holds. */
        private const val SHELF_STRIDE = 1_000_000L
        const val COMPANION_TIER = "صحابي"
        const val TEACHER_TIER = "شيخ المصنف"
        const val NARRATOR_TIER = "راوٍ"
    }
}
