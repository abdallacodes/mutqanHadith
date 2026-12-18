package com.mutqan.hadith.domain.scheduler

import com.mutqan.hadith.data.entity.MasteryRecordEntity
import com.mutqan.hadith.domain.model.LayerStatus
import com.mutqan.hadith.domain.model.RecallBand
import com.mutqan.hadith.domain.model.Retrievability
import com.mutqan.hadith.domain.model.ReviewRating
import com.mutqan.hadith.domain.model.ReviewTarget
import com.mutqan.hadith.domain.model.StabilityMetrics
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * @property previous the stored state, or null for a Hadith that was never reviewed.
 * @property matnRating null when the Matn was not tested in this review.
 * @property sanadRating null when the Sanad was not tested in this review.
 * @property brokenLinks narrators in the chain that were dropped or misplaced during this review.
 * @property chainLength number of narrators in the chain; scales the weakest-link penalty.
 * @property hasChain false for a hadith the library has no chain for: it stays on layer 1, so its Sanad never falls due.
 */
data class ScheduleRequest(
    val hadithId: Long,
    val previous: MasteryRecordEntity?,
    val matnRating: ReviewRating?,
    val sanadRating: ReviewRating?,
    val now: Long,
    val brokenLinks: Int = 0,
    val chainLength: Int = 0,
    val hasChain: Boolean = true,
) {
    init {
        require(matnRating != null || sanadRating != null) { "A review must test the Matn, the Sanad, or both" }
    }

    val target: ReviewTarget
        get() = when {
            matnRating != null && sanadRating != null -> ReviewTarget.DUAL
            matnRating != null -> ReviewTarget.MATN
            else -> ReviewTarget.SANAD
        }
}

/** [record] is the new state to persist; its `nextReviewDue` is the earlier of the two component dues. */
data class ScheduleResult(
    val record: MasteryRecordEntity,
    val matnInterval: Duration,
    val sanadInterval: Duration,
)

interface SpacedRepetitionScheduler {
    fun schedule(request: ScheduleRequest): ScheduleResult

    /**
     * The record of a hadith the learner says they hold at [band], as if its Matn had been reviewed at [now] and come
     * out with the band's stability, whatever it was before (a test can lower it as well as raise it). Without a
     * [previous] record the Sanad is left unlearned and opens by the usual rules; with one, its Sanad is kept as it is.
     * A hadith without a chain ([hasChain] false) stays on layer 1.
     */
    fun place(hadithId: Long, band: RecallBand, now: Long, previous: MasteryRecordEntity? = null, hasChain: Boolean = true): MasteryRecordEntity

    /** Recall probability of each component at [now], from the stored state. */
    fun retrievability(record: MasteryRecordEntity, now: Long): Retrievability

    /** For a hadith without a chain ([hasChain] false) the overall mastery is its Matn's: there is no Sanad to hold. */
    fun metrics(record: MasteryRecordEntity, hasChain: Boolean = true): StabilityMetrics

    /**
     * The memorization layer the stored state is in; [Fresh][LayerStatus.Fresh] for a hadith with no record.
     * Decided by the stabilities only, never by the current recall, which sinks as time passes and is close to
     * certain right after any review: the layer does not move with the clock. A hadith the library has no chain for
     * ([hasChain] false) is on layer 1 for good once in study ([LayerStatus.TextOnly]), whatever its stabilities.
     */
    fun layerStatus(record: MasteryRecordEntity?, hasChain: Boolean = true): LayerStatus

    /**
     * Emits whenever what decides the layers changes (the learner opting in or out of the gradual opening), so that
     * a screen showing layers can look again without waiting for a review. Never emits for the passing of time.
     */
    val layerRules: Flow<Boolean> get() = flowOf(false)
}
