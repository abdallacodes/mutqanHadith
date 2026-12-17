package com.mutqan.hadith.domain.drill

import com.mutqan.hadith.data.entity.NarratorEntity
import com.mutqan.hadith.data.relation.HadithWithFullSanad
import com.mutqan.hadith.data.relation.SanadLink
import com.mutqan.hadith.domain.narrator.NarratorNormalizer
import kotlin.random.Random

/** A person on an answer card, by the library's id and his full name, which says who he is. */
data class DrillChoice(val id: Long, val name: String, val fullName: String, val tier: String) {
    companion object {
        fun of(narrator: NarratorEntity) = DrillChoice(narrator.id, narrator.fullName, narrator.fullName, narrator.tier)
    }
}

/**
 * One question of the missing-narrator drill: [chain] with the node at [maskedIndex] hidden. The choices are people
 * rather than catalog rows, so the same man never stands in two of them nor in the chain and among the choices at once.
 */
data class MissingLinkRound(
    val hadithId: Long,
    val chain: List<SanadLink>,
    val maskedIndex: Int,
    /** The answer plus distractors, already shuffled. */
    val options: List<DrillChoice>,
    /** The man behind the hidden node, as the canonical person he is. */
    val answer: DrillChoice,
    /** Whom the hidden narrator received the hadith from, in this chain; null for the Companion at its end. */
    val narratedFrom: DrillChoice? = null,
    /** Who received it from him; null for the collector's teacher at its head, whose pupil is the collector. */
    val narratedTo: DrillChoice? = null,
) {
    /** The chain's own row for the hidden node: what the narrator ledger is kept under, whichever spelling it has. */
    val hiddenNarrator: NarratorEntity get() = chain[maskedIndex].narrator

    val isCollectorsTeacher: Boolean get() = maskedIndex == 0

    val isLast: Boolean get() = maskedIndex == chain.lastIndex
}

object MissingLinkRoundFactory {
    const val OPTION_COUNT = 4

    /**
     * Masks a random narrator (never [avoidIndex], so consecutive questions differ) and picks distractors from the
     * people outside the chain, preferring the answer's own tier because those are the plausible mix-ups; other tiers
     * only fill the gap.
     *
     * The pool is of people: one library id is one man, so a man of the chain is never a distractor, and no name that
     * reads as the beginning of a chain narrator's («سفيان» beside «سفيان الثوري») is offered either, as the two are
     * easily taken for one. The options never offer one man twice.
     *
     * @throws IllegalArgumentException if the chain has fewer than [SanadDrill.MISSING_NARRATOR]'s minimum of narrators.
     * @throws IllegalStateException if no narrator of the chain can be asked for, or there are none to use as distractors.
     */
    fun create(
        hadith: HadithWithFullSanad,
        narrators: List<NarratorEntity>,
        random: Random = Random.Default,
        avoidIndex: Int? = null,
        optionCount: Int = OPTION_COUNT,
    ): MissingLinkRound {
        val chain = hadith.sanad
        require(chain.size >= SanadDrill.MISSING_NARRATOR.minLinks) {
            "Hadith ${hadith.hadith.id} has ${chain.size} narrator(s); the drill needs ${SanadDrill.MISSING_NARRATOR.minLinks}"
        }
        val people = chain.map { it.narrator }

        val askable = SanadDrillPolicy.identifiedIndices(chain)
        val maskedIndex = askable.filter { it != avoidIndex }.ifEmpty { askable }.random(random)
        val answer = people[maskedIndex]

        val inChain = people.mapTo(mutableSetOf()) { it.id }
        val candidates = narrators.distinctBy { it.id }.filter { it.id !in inChain && people.none { p -> mayBeSame(p, it) } }
        val (sameTier, otherTier) = candidates.partition { it.tier == answer.tier }
        val distractors = mutableListOf<NarratorEntity>()
        for (candidate in sameTier.shuffled(random) + otherTier.shuffled(random)) {
            if (distractors.size == optionCount - 1) break
            if (distractors.none { mayBeSame(it, candidate) }) distractors += candidate
        }
        check(distractors.isNotEmpty()) { "No distractor narrators available" }

        return MissingLinkRound(
            hadithId = hadith.hadith.id,
            chain = chain,
            maskedIndex = maskedIndex,
            options = (distractors + answer).map(DrillChoice::of).shuffled(random),
            answer = DrillChoice.of(answer),
            narratedFrom = people.getOrNull(maskedIndex + 1)?.let(DrillChoice::of),
            narratedTo = people.getOrNull(maskedIndex - 1)?.let(DrillChoice::of),
        )
    }

    private fun mayBeSame(a: NarratorEntity, b: NarratorEntity): Boolean {
        val namesA = listOf(a.primaryName, a.fullName)
        val namesB = listOf(b.primaryName, b.fullName)
        return namesA.any { x -> namesB.any { y -> NarratorNormalizer.mayBeSamePerson(x, y) } }
    }
}
