package com.mutqan.hadith.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mutqan.hadith.ui.theme.AmiriFamily
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import com.mutqan.hadith.ui.theme.MutqanTheme

// Redesign prototype: the page vocabulary. Content sits on the paper itself, sections are divided by hairline
// rules, headings are rubricated (red ink, or the emerald), and status is a line of margin text, never a pill.
// Only the matn is framed.

/** A rubricated section heading: Amiri in the accent, as a scribe would head a passage. */
val RubricHeadingStyle = TextStyle(fontFamily = AmiriFamily, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 34.sp)

@Composable
fun RubricHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = RubricHeadingStyle, color = MutqanTheme.colors.rubric, modifier = modifier.semantics { heading() })
}

/**
 * A section of the page: a hairline rule, a rubricated heading with an optional quiet action at its end, then
 * the content. No card, no fill: the paper is the surface.
 */
@Composable
fun PageSection(
    title: String?,
    modifier: Modifier = Modifier,
    rule: Boolean = true,
    action: @Composable (RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rule) HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        if (title != null || action != null) {
            Row(Modifier.fillMaxWidth().padding(top = if (rule) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                if (title != null) RubricHeading(title, Modifier.weight(1f)) else Row(Modifier.weight(1f)) {}
                action?.invoke(this)
            }
        }
        content()
    }
}

/** One line of margin text: short facts joined by a middle dot («حديث رقم ١ · صحيح»). Nothing is boxed. */
@Composable
fun MarginNote(
    parts: List<String>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    MarginLine(parts.filter { it.isNotBlank() }.map { MarginItem(it, color) }, modifier)
}

/** One fact of a margin line, in its own colour (red ink for "due"). */
data class MarginItem(val text: String, val color: Color, val emphasis: Boolean = false)

/**
 * The facts of a margin line as separate words joined by middle dots. A fact that does not fit moves whole to the next
 * line, never breaking inside a word, and each stays its own text for screen readers and tests.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarginLine(items: List<MarginItem>, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val dot = MaterialTheme.colorScheme.outline
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { i, item ->
            Text(
                item.text,
                style = MarginNoteStyle,
                color = item.color,
                fontWeight = if (item.emphasis) FontWeight.Medium else null,
            )
            if (i < items.lastIndex) Text("·", style = MarginNoteStyle, color = dot, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

const val MARGIN_SEPARATOR = "  ·  "

/**
 * The matn's frame: a thin rule and a finer one inside it, as a copyist rules the text block. The only frame
 * on any screen; use it for the hadith text and nothing else.
 */
fun Modifier.ruledFrame(color: Color): Modifier = this.drawBehind {
    val outer = 1.dp.toPx()
    val gap = 3.dp.toPx()
    val inner = 0.6.dp.toPx()
    drawRect(color, topLeft = Offset(outer / 2, outer / 2), size = Size(size.width - outer, size.height - outer), style = Stroke(outer))
    val inset = outer + gap
    drawRect(
        color.copy(alpha = color.alpha * 0.6f),
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        style = Stroke(inner),
    )
}

/** The matn inside its ruled frame. */
@Composable
fun MatnFrame(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .ruledFrame(MutqanTheme.colors.rubric.copy(alpha = 0.55f))
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}
