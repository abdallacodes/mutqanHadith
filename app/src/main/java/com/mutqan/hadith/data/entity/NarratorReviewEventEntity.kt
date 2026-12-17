package com.mutqan.hadith.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Whether one narrator of a Hadith's chain was recalled correctly in one review. Both ids are the library's
 * (sunnah.com's); no foreign key, the library lives in its own database.
 */
@Entity(
    tableName = "narrator_review_event",
    indices = [Index("hadithId", "narratorId"), Index("narratorId")],
)
data class NarratorReviewEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hadithId: Long,
    val narratorId: Long,
    val reviewedAt: Long,
    val succeeded: Boolean,
)
