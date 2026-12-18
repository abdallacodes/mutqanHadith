package com.mutqan.hadith.domain.usecase

import com.mutqan.hadith.data.entity.MasteryRecordEntity
import com.mutqan.hadith.domain.analytics.StudyStreak
import com.mutqan.hadith.domain.analytics.StudyStreakCalculator
import com.mutqan.hadith.domain.drill.SanadDrill
import com.mutqan.hadith.domain.drill.SanadDrillPolicy
import com.mutqan.hadith.domain.model.CurriculumOrder
import com.mutqan.hadith.domain.model.LayerStatus
import com.mutqan.hadith.domain.model.StabilityMetrics
import com.mutqan.hadith.domain.repository.HadithRepository
import com.mutqan.hadith.domain.repository.ReviewRepository
import com.mutqan.hadith.domain.scheduler.SpacedRepetitionScheduler
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

/** [metrics] is null for a Hadith that was never reviewed (a "new" Hadith). */
data class DashboardItem(
    val hadithId: Long,
    val hadithNumber: String,
    val sourceBook: String,
    val sahabiName: String,
    val metrics: StabilityMetrics?,
    val isDue: Boolean,
    /** The memorization layer; [LayerStatus.Fresh] for a hadith not yet taken into study. */
    val layer: LayerStatus = LayerStatus.Fresh,
    /** The Sanad drills open on this hadith: its layer must have opened the chain, and the chain must have enough in it. */
    val drills: List<SanadDrill> = emptyList(),
) {
    val isNew: Boolean get() = metrics == null
}

/** The first Hadith still unseen in the order of the shelf: where the memorization carries on. */
data class NextToLearn(
    val hadithId: Long,
    val hadithNumber: String,
    val sourceBook: String,
    /** The book of [sourceBook] it is in: where new hadiths are being taken from. */
    val bookTitle: String,
    val sahabiName: String,
    /** The whole matn, with tashkeel; the screen decides how much of it to show. */
    val matn: String,
)

data class StudyDashboard(
    val dueCount: Int,
    val newCount: Int,
    /** Mean overall mastery over the studied Hadiths; 0 until something has been studied. */
    val overallMastery: Float,
    /** The studied Hadiths: due ones first, then the order of the shelf. */
    val items: List<DashboardItem>,
    /** The Hadith whose Sanad is shakiest among those with a drill open on them; null while none has. */
    val drillSuggestionId: Long?,
    /** Studied Hadiths not yet mastered; see [GetMasteryAnalyticsUseCase.MASTERED_AT]. */
    val learningCount: Int = 0,
    val masteredCount: Int = 0,
    /** Mean probability of recalling the studied Hadiths right now, 0..1; null until something has been studied. */
    val retention: Float? = null,
    val streak: StudyStreak = StudyStreak.None,
    /** Studied hadiths that are not due yet and could be reviewed ahead of time, if the learner wants to. */
    val aheadCount: Int = 0,
    /** Null once every Hadith in the library has been started. */
    val nextToLearn: NextToLearn? = null,
    /** The drills open on [drillSuggestionId]; all of them unless the use case says otherwise. */
    val drillSuggestionDrills: List<SanadDrill> = SanadDrill.entries.toList(),
) {
    val studiedCount: Int get() = learningCount + masteredCount
}

class ObserveStudyDashboardUseCase(
    private val hadiths: HadithRepository,
    private val reviews: ReviewRepository,
    private val scheduler: SpacedRepetitionScheduler,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val now: () -> Long = System::currentTimeMillis,
    /** The book new hadiths come from; a change of it changes the next hadith to learn. */
    private val newHadithsBook: Flow<Long?> = flowOf(null),
) {
    operator fun invoke(): Flow<StudyDashboard> =
        combine(reviews.observeAllMastery(), scheduler.layerRules, newHadithsBook) { mastery, _, _ ->
            val at = now()
            val library = hadiths.getWithSanad(mastery.map { it.hadithId })
            val groups = hadiths.observeGroups().first()
            val libraryTotal = groups.filter { it.parentId == null }.sumOf { it.hadithCount }
            val masteryById = mastery.associateBy { it.hadithId }
            val inCurriculumOrder = library.sortedWith(compareBy(CurriculumOrder) { it.hadith })
            val items = inCurriculumOrder.map { h ->
                val record = masteryById[h.hadith.id]
                val layer = scheduler.layerStatus(record, h.hadith.hasChain)
                DashboardItem(
                    hadithId = h.hadith.id,
                    hadithNumber = h.hadith.hadithNumber,
                    sourceBook = h.hadith.sourceBook,
                    sahabiName = h.hadith.sahabi,
                    metrics = record?.let { scheduler.metrics(it, h.hadith.hasChain) },
                    isDue = record != null && record.nextReviewDue <= at,
                    layer = layer,
                    drills = SanadDrillPolicy.openDrills(layer.takeIf { record != null }, h.sanad),
                )
            }.sortedBy { !it.isDue }

            val studied = items.filter { !it.isNew }
            val suggestion = studied.filter { it.drills.isNotEmpty() }.minByOrNull { it.metrics!!.sanadMastery }
            val mastered = studied.count { it.metrics!!.overallMastery >= GetMasteryAnalyticsUseCase.MASTERED_AT }
            val next = hadiths.getUnseen(limit = 1).firstOrNull()
            val recall = inCurriculumOrder.mapNotNull { h -> masteryById[h.hadith.id]?.let { recallNow(it, at) } }

            StudyDashboard(
                dueCount = items.count { it.isDue },
                aheadCount = studied.count { !it.isDue && it.metrics!!.matnStability > 0f },
                newCount = (libraryTotal - studied.size).coerceAtLeast(0),
                overallMastery = if (items.isEmpty()) 0f else items.map { it.metrics?.overallMastery ?: 0f }.average().toFloat(),
                items = items,
                drillSuggestionId = suggestion?.hadithId,
                drillSuggestionDrills = suggestion?.drills ?: emptyList(),
                learningCount = studied.size - mastered,
                masteredCount = mastered,
                retention = if (recall.isEmpty()) null else recall.average().toFloat(),
                streak = StudyStreakCalculator.compute(reviews.getReviewTimestamps(), at, zone()),
                nextToLearn = next?.let {
                    NextToLearn(
                        hadithId = it.hadith.id,
                        hadithNumber = it.hadith.hadithNumber,
                        sourceBook = it.hadith.sourceBook,
                        bookTitle = groups.firstOrNull { g -> g.id == it.hadith.groupId }?.title.orEmpty(),
                        sahabiName = it.hadith.sahabi,
                        matn = it.hadith.matnWithTashkeel,
                    )
                },
            )
        }

    /** The mean recall of the components that have been reviewed; a Hadith with neither has no figure. */
    private fun recallNow(record: MasteryRecordEntity, at: Long): Float? {
        val recall = scheduler.retrievability(record, at)
        val parts = listOfNotNull(
            recall.matn.takeIf { record.matnLastReviewedAt != null },
            recall.sanad.takeIf { record.sanadLastReviewedAt != null },
        )
        return if (parts.isEmpty()) null else parts.average().toFloat()
    }
}
