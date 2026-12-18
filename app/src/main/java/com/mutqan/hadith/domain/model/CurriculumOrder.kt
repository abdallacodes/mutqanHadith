package com.mutqan.hadith.domain.model

import com.mutqan.hadith.data.entity.HadithEntity

/** The order of the shelf: collection by collection, each in its own order (see [HadithEntity.position]). */
val CurriculumOrder: Comparator<HadithEntity> = compareBy<HadithEntity> { it.position }.thenBy { it.id }
