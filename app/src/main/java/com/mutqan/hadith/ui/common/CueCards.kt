package com.mutqan.hadith.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mutqan.hadith.R
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import com.mutqan.hadith.ui.theme.MatnCompactTextStyle

/**
 * The Companion who narrates the hadith, in large type: the first thing the reader and the review card say about it.
 * Redesign: a line on the paper (a faint label, then the name in Amiri), not a tinted card.
 */
@Composable
fun SahabiCard(name: String, onOpen: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(
            stringResource(R.string.study_sahabi_title),
            style = MarginNoteStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NarratorNameText(name, MaterialTheme.typography.headlineSmall, MaterialTheme.colorScheme.onSurface, onOpen = onOpen)
    }
}

/** The collectors who recorded the hadith, worded as the author gives them («رواه مسلم»): a short note under the matn. */
@Composable
fun MukhrijCard(takhrij: String) {
    Text(
        takhrij,
        modifier = Modifier.fillMaxWidth(),
        style = MatnCompactTextStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
