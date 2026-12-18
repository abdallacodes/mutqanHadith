package com.mutqan.hadith.domain.usecase

import com.mutqan.hadith.domain.model.LayerStatus
import com.mutqan.hadith.domain.repository.HadithRepository
import com.mutqan.hadith.domain.repository.ReviewRepository
import com.mutqan.hadith.domain.scheduler.SpacedRepetitionScheduler

/**
 * The memorization layer each of the given hadiths is in; a hadith with no record is [LayerStatus.Fresh]. A hadith has a
 * record exactly when it was taken into the user's memorization, see [isInStudy].
 */
class GetLayerStatusesUseCase(
    private val reviews: ReviewRepository,
    private val scheduler: SpacedRepetitionScheduler,
    /** Says which hadiths have no chain (they stay on layer 1); without it every hadith is taken to have one. */
    private val hadiths: HadithRepository? = null,
) {
    suspend operator fun invoke(hadithIds: Collection<Long>): Map<Long, LayerStatus> {
        val textOnly = hadiths?.getTextOnlyIds(hadithIds).orEmpty()
        return hadithIds.associateWith { scheduler.layerStatus(reviews.getMastery(it), hasChain = it !in textOnly) }
    }

    /** Whether the hadith was taken into the user's memorization; only such a hadith is reviewed. */
    suspend fun isInStudy(hadithId: Long): Boolean = reviews.getMastery(hadithId) != null
}
