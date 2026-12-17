package com.mutqan.hadith.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mutqan.hadith.R
import com.mutqan.hadith.domain.narrator.NarratorAliases
import com.mutqan.hadith.ui.theme.MatnCompactTextStyle

/**
 * One hadith wherever a screen lists hadiths: the library, a collection, a narrator's page and Home's next hadith. Its
 * number in a circle, a title and the Companion beside it, three lines of the matn, then a footer that moves whole items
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
    /** Pills and notes under the matn; they wrap as whole items. */
    footer: (@Composable FlowRowScope.() -> Unit)? = null,
    /** Anything below the footer, e.g. Home's start button. */
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val content: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                NumberCircle(number, describe = title == null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
                    if (!sahabi.isNullOrBlank()) {
                        NarratorNameText(
                            stringResource(R.string.sahabi_label, NarratorAliases.canonicalName(sahabi)),
                            MaterialTheme.typography.bodyMedium,
                            MaterialTheme.colorScheme.onSurfaceVariant,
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    content = footer,
                )
            }
            bottom?.invoke(this)
        }
    }
    val shape = RoundedCornerShape(18.dp)
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, colors = colors, border = border, content = content)
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = shape, colors = colors, border = border, content = content)
    }
}

/** The hadith's number in an emerald circle; read out as «hadith no. N» unless a title beside it already says so. */
@Composable
private fun NumberCircle(number: Int, describe: Boolean) {
    val description = stringResource(R.string.hadith_number, number)
    Surface(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clearAndSetSemantics { if (describe) contentDescription = description },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** The takhrij as a quiet note in a card's footer: a fact about the hadith, not a status. */
@Composable
fun TakhrijNote(takhrij: String) {
    Text(takhrij, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val MATN_LINES = 3
