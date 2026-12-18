package com.mutqan.hadith.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mutqan.hadith.R
import com.mutqan.hadith.ui.theme.MatnCompactTextStyle

/** The hadith a Sanad drill is on, shown as the anchor of the question: three lines of its matn, all of it on a tap. */
@Composable
fun MatnAnchorCard(
    sourceBook: String,
    hadithNumber: String,
    matn: String,
    modifier: Modifier = Modifier,
    /** A chip ahead of the book and number, for a drill that wants to say the matn is shown, not asked for. */
    label: String? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Redesign: the facts are one line of margin text, the matn sits in its ruled frame; a tap anywhere opens it.
    Column(modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MarginNote(listOfNotNull(label, sourceBook, stringResource(R.string.hadith_number, hadithNumber)))
        MatnFrame {
            Text(
                matn,
                style = MatnCompactTextStyle,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
