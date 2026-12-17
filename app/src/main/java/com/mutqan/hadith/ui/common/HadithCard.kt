package com.mutqan.hadith.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import com.mutqan.hadith.ui.theme.MutqanTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mutqan.hadith.R
import com.mutqan.hadith.domain.narrator.NarratorAliases
import com.mutqan.hadith.ui.theme.MatnCompactTextStyle

/**
 * One hadith wherever a screen lists hadiths: the library, a collection, a narrator's page and Home's next hadith. Its
 * number in red ink, a title and the Companion beside it, three lines of the matn, then a footer that moves whole items
 * to a new line instead of squeezing them. Every list draws a hadith the same way, so a status looks the same everywhere.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HadithCard(
    number: Int,
    matn: String,
    modifier: Modifier = Modifier,
    /** Opens the hadith; null for a card that is not a link as a whole (Home's, which has its own button). */
    onClick: (() -> Unit)? = null,
    /** The line beside the number: the book where a list can mix books, or Home's «the hadith no. N». */
    title: String? = null,
    /** The Companion's name as the catalog writes it; blank or null for none. */
    sahabi: String? = null,
    /** The hadith whose Companion's page a tap on [sahabi] opens. */
    hadithId: Long? = null,
    /** A control at the end of the header, e.g. the bookmark that files the hadith into a collection. */
    trailing: (@Composable () -> Unit)? = null,
    /** Anything below the footer, e.g. Home's start button. */
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    /** Notes under the matn; they wrap as whole items. Last, so a trailing lambda is the footer (it was [bottom], which stacked them). */
    footer: (@Composable FlowRowScope.() -> Unit)? = null,
) {
    // Redesign: an entry on the page, not a card. The number in red ink, the matn in Amiri, the footer as margin text;
    // a list entry ends with a hairline, and the whole entry is the link.
    val linked = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Column(modifier.fillMaxWidth().then(linked)) {
        Column(Modifier.padding(vertical = if (onClick != null) 14.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                HadithNumber(number, describe = title == null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    if (title != null) Text(title, style = MaterialTheme.typography.titleSmall)
                    if (!sahabi.isNullOrBlank()) {
                        NarratorNameText(
                            stringResource(R.string.sahabi_label, NarratorAliases.canonicalName(sahabi)),
                            MaterialTheme.typography.bodyMedium,
                            if (title == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            onOpen = hadithId?.let { companionOpener(it) },
                        )
                    }
                }
                trailing?.invoke()
            }
            Text(
                matn,
                style = MatnCompactTextStyle,
                maxLines = MATN_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            if (footer != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    content = footer,
                )
            }
            bottom?.invoke(this)
        }
        if (onClick != null) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The hadith's number in red ink; read out as «hadith no. N» unless a title beside it already says so. */
@Composable
private fun HadithNumber(number: Int, describe: Boolean) {
    val description = stringResource(R.string.hadith_number, number)
    Text(
        number.toString(),
        style = RubricHeadingStyle,
        color = MutqanTheme.colors.rubric,
        modifier = Modifier.widthIn(min = 28.dp).clearAndSetSemantics { if (describe) contentDescription = description },
    )
}

/** The takhrij as a quiet note in a card's footer: a fact about the hadith, not a status. */
@Composable
fun TakhrijNote(takhrij: String) {
    Text(takhrij, style = MarginNoteStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val MATN_LINES = 3
