package com.mutqan.hadith.data.relation

import com.mutqan.hadith.data.entity.HadithEntity
import com.mutqan.hadith.data.entity.NarratorEntity

/** A narrator in a reconstructed chain, with the term used to receive from him. */
data class SanadLink(
    val orderIndex: Int,
    val transmissionTerm: String,
    val narrator: NarratorEntity,
)

/**
 * A hadith with its primary chain: the first one that reaches the Companion, co-narrators left out (they are shown
 * beside their partner, never drilled). [sanad] is empty for a hadith whose chains reach no Companion: it is learned
 * by its first layer only.
 */
data class HadithWithFullSanad(
    val hadith: HadithEntity,
    /** The chain in order: the compiler's teacher first, the Companion last. */
    val sanad: List<SanadLink>,
)
