package com.mutqan.hadith.domain.usecase

import com.mutqan.hadith.domain.graph.NarratorNode
import com.mutqan.hadith.domain.repository.NarratorRepository
import com.mutqan.hadith.domain.repository.ReviewRepository

/** Everything the narrator's page shows: who he is ([node], with the user's tally) and the hadiths whose chain runs through him. */
data class NarratorPage(
    val node: NarratorNode,
    val hadiths: List<NarratorHadith>,
)

class GetNarratorPageUseCase(
    private val narrators: NarratorRepository,
    private val reviews: ReviewRepository,
    private val hadithsByNarrator: GetHadithsByNarratorUseCase,
) {
    /** The page of the narrator [narratorId]; null for an id that is not in the library. */
    suspend operator fun invoke(narratorId: Long): NarratorPage? {
        val person = narrators.get(narratorId) ?: return null
        val hadiths = hadithsByNarrator(person.id)
        val tally = reviews.getNarratorOutcomeTotals().filter { it.narratorId == person.id }
        return NarratorPage(
            node = NarratorNode(
                id = person.id,
                name = person.fullName,
                fullName = person.fullName,
                tier = person.tier,
                isPivot = person.isPivot,
                errorCount = tally.sumOf { it.errorCount },
                successCount = tally.sumOf { it.successCount },
                hadithCount = maxOf(person.hadithCount, hadiths.size),
            ),
            hadiths = hadiths,
        )
    }
}
