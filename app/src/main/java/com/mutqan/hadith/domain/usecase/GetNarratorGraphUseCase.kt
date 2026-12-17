package com.mutqan.hadith.domain.usecase

import com.mutqan.hadith.domain.graph.GraphEdge
import com.mutqan.hadith.domain.graph.NarratorGraph
import com.mutqan.hadith.domain.graph.NarratorNode
import com.mutqan.hadith.domain.repository.HadithRepository
import com.mutqan.hadith.domain.repository.ReviewRepository

/**
 * Builds the narrator network from the primary chains of the hadiths the learner has taken into study (the whole
 * library is far too big to draw): each narrator becomes a node and each teacher-to-student step an edge, deduplicated
 * so a step shared by several Hadiths is one edge whose weight is the number of Hadiths that contain it. A node is a
 * person: one library id, whatever spelling each chain gives him.
 */
class GetNarratorGraphUseCase(
    private val hadiths: HadithRepository,
    private val reviews: ReviewRepository,
) {
    /** [studiedOnly] is kept for the screen's toggle and changes nothing: only studied hadiths ever take part. */
    @Suppress("UNUSED_PARAMETER")
    suspend operator fun invoke(studiedOnly: Boolean = false): NarratorGraph {
        val library = hadiths.getStudied()
        val totals = reviews.getNarratorOutcomeTotals().associateBy { it.narratorId }
        val people = library.flatMap { it.sanad }.associate { it.narrator.id to it.narrator }

        val hadithsOfNarrator = mutableMapOf<Long, MutableSet<Long>>()
        val hadithsOfEdge = mutableMapOf<Pair<Long, Long>, MutableSet<Long>>()

        for (hadith in library) {
            val chain = hadith.sanad.map { it.narrator.id }
            for (person in chain) {
                hadithsOfNarrator.getOrPut(person) { mutableSetOf() } += hadith.hadith.id
            }
            // The chain runs from the collector's teacher to the Sahabi: each narrator received from the next.
            for (i in 0 until chain.lastIndex) {
                val student = chain[i]
                val teacher = chain[i + 1]
                if (teacher == student) continue
                hadithsOfEdge.getOrPut(teacher to student) { mutableSetOf() } += hadith.hadith.id
            }
        }

        val nodes = hadithsOfNarrator.keys.sorted().mapNotNull(people::get).map { person ->
            NarratorNode(
                id = person.id,
                name = person.fullName,
                fullName = person.fullName,
                tier = person.tier,
                isPivot = person.isPivot,
                errorCount = totals[person.id]?.errorCount ?: 0,
                successCount = totals[person.id]?.successCount ?: 0,
                hadithCount = hadithsOfNarrator[person.id]?.size ?: 0,
            )
        }
        val edges = hadithsOfEdge
            .map { (pair, ids) -> GraphEdge(pair.first, pair.second, ids.size) }
            .sortedWith(compareBy({ it.fromNarratorId }, { it.toNarratorId }))
        return NarratorGraph(nodes, edges)
    }
}
