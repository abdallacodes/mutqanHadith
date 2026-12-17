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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mutqan.hadith.R
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import com.mutqan.hadith.ui.theme.MatnCompactTextStyle
import androidx.compose.material3.TextButton
import com.mutqan.hadith.domain.usecase.CompanionBio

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

/**
 * What an admin wrote about the Companion, folded away until the reader asks for it so that it does not push the matn down
 * the screen of someone who is memorizing.
 */
@Composable
fun CompanionBioCard(bio: CompanionBio) {
    var open by rememberSaveable(bio.name) { mutableStateOf(false) }
    PageSection(
        title = stringResource(R.string.study_bio_title),
        action = {
            TextButton(onClick = { open = !open }) {
                Text(stringResource(if (open) R.string.study_bio_hide else R.string.study_bio_show))
            }
        },
    ) {
        if (open) bio.paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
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
