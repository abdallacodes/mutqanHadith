package com.mutqan.hadith.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.mutqan.hadith.R
import com.mutqan.hadith.data.entity.HadithEntity
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import com.mutqan.hadith.ui.theme.MutqanTheme

/** The six-book narration a hadith of an-Nawawi's Forty borrows its chain from (D-035). */
data class BorrowedChain(val hadithId: Long, val collectionId: String, val hadithNumber: String)

val HadithEntity.borrowedChain: BorrowedChain?
    get() = chainFromId?.let { BorrowedChain(it, chainFromCollection, chainFromNumber) }

/** Opens the page of a hadith; the app's navigation provides it, as [LocalOpenNarrator] for narrators. */
val LocalOpenHadith = staticCompositionLocalOf<((Long) -> Unit)?> { null }

/**
 * One red margin line over a borrowed chain, «السند من رواية البخاري (8)», so that the learner knows whose chain it is;
 * a tap on it opens that narration where the navigation allows.
 */
@Composable
fun ChainSourceNote(source: BorrowedChain, modifier: Modifier = Modifier) {
    val open = LocalOpenHadith.current
    Text(
        stringResource(R.string.sanad_borrowed, collectorName(source.collectionId), source.hadithNumber),
        style = MarginNoteStyle,
        color = MutqanTheme.colors.rubric,
        modifier = if (open == null) modifier else modifier.clickable(role = Role.Button) { open(source.hadithId) },
    )
}

/** The compiler of a six-book collection as «رواية …» names him; the collection's id for any other. */
@Composable
private fun collectorName(collectionId: String): String = when (collectionId) {
    "bukhari" -> stringResource(R.string.collector_bukhari)
    "muslim" -> stringResource(R.string.collector_muslim)
    "abudawud" -> stringResource(R.string.collector_abudawud)
    "tirmidhi" -> stringResource(R.string.collector_tirmidhi)
    "nasai" -> stringResource(R.string.collector_nasai)
    "ibnmajah" -> stringResource(R.string.collector_ibnmajah)
    else -> collectionId
}
