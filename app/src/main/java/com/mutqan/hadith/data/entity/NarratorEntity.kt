package com.mutqan.hadith.data.entity

/**
 * A narrator of the library: one sunnah.com id is one person. Not a table; see [HadithEntity].
 */
data class NarratorEntity(
    /** sunnah.com's narrator id. */
    val id: Long,
    /** The name as the chain at hand writes it, vowelled; sunnah.com's name when read outside a chain. */
    val primaryName: String,
    /** sunnah.com's canonical name for the person. */
    val fullName: String,
    /** Their place in the chain at hand: the Companion, the compiler's teacher, or a narrator; see `TierRank`. */
    val tier: String,
    val isPivot: Boolean = false,
)
