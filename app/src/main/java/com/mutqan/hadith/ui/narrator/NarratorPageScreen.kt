package com.mutqan.hadith.ui.narrator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mutqan.hadith.R
import com.mutqan.hadith.domain.usecase.ChainHealth
import com.mutqan.hadith.domain.usecase.NarratorHadith
import com.mutqan.hadith.domain.usecase.NarratorPage
import com.mutqan.hadith.ui.common.MutqanTopBar
import com.mutqan.hadith.ui.common.UiState
import com.mutqan.hadith.ui.common.UiStateHost
import com.mutqan.hadith.ui.common.HadithCard
import com.mutqan.hadith.ui.common.InfoChip
import com.mutqan.hadith.ui.common.StatTile
import com.mutqan.hadith.ui.common.tierLabel
import com.mutqan.hadith.ui.heatmap.color
import com.mutqan.hadith.ui.library.ProgressBadge
import kotlin.math.roundToInt

/** A narrator's own page, opened from any place his name is shown. */
@Composable
fun NarratorPageRoute(
    viewModel: NarratorPageViewModel,
    onClose: () -> Unit,
    onReviewNarrator: (Long) -> Unit,
    onOpenHadith: (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NarratorPageScreen(state, viewModel::load, onClose, onReviewNarrator, onOpenHadith)
}

/**
 * Who he is (name, other names, tier), what an admin wrote about him, how often the user fails to place him and every
 * hadith in the library whose chain runs through him, with a shortcut to review all of them.
 */
@Composable
fun NarratorPageScreen(
    state: UiState<NarratorPage>,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onReviewNarrator: (Long) -> Unit,
    onOpenHadith: (Long) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { MutqanTopBar(stringResource(R.string.narrator_page_title), onBack = onClose) },
    ) { padding ->
        UiStateHost(state, onRetry, Modifier.padding(padding).fillMaxSize()) { page ->
            NarratorPageBody(page, onReviewHadiths = { onReviewNarrator(page.node.id) }, onOpenHadith = onOpenHadith)
        }
    }
}

@Composable
internal fun NarratorPageBody(
    page: NarratorPage,
    onReviewHadiths: () -> Unit,
    onOpenHadith: (Long) -> Unit,
) {
    val node = page.node
    val scheme = MaterialTheme.colorScheme
    val health = ChainHealth.of(node.errorCount, node.successCount)

    run {
        Column(Modifier.fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(node.name, style = MaterialTheme.typography.headlineSmall)
                        if (node.fullName.isNotBlank() && node.fullName != node.name) {
                            Text(node.fullName, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                        if (node.aliases.isNotEmpty()) {
                            Text(
                                stringResource(R.string.narrator_also_known, node.aliases.joinToString(stringResource(R.string.list_separator))),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            InfoChip(tierLabel(node.tier), container = scheme.surfaceVariant, content = scheme.onSurfaceVariant)
                            if (node.isPivot) InfoChip(stringResource(R.string.narrator_pivot_badge))
                        }
                    }
                }
                if (page.bio.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.narrator_bio_title), style = MaterialTheme.typography.titleMedium)
                            page.bio.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(node.hadithCount.toString(), stringResource(R.string.narrator_stat_hadiths), Modifier.weight(1f))
                        StatTile(node.attempts.toString(), stringResource(R.string.narrator_stat_attempts), Modifier.weight(1f))
                        StatTile(node.errorCount.toString(), stringResource(R.string.narrator_stat_errors), Modifier.weight(1f))
                        StatTile(
                            if (node.attempts == 0) stringResource(R.string.mastery_none) else stringResource(R.string.mastery_percent, (node.errorRate * 100).roundToInt()),
                            stringResource(R.string.narrator_stat_error_rate),
                            Modifier.weight(1f),
                            valueColor = health.color(),
                        )
                    }
                }
                item {
                    Text(
                        stringResource(R.string.narrator_hadiths_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                when {
                    page.hadiths.isEmpty() -> item {
                        Text(stringResource(R.string.narrator_hadiths_empty), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    else -> items(page.hadiths, key = { it.hadithId }) { hadith ->
                        HadithRow(hadith, onClick = { onOpenHadith(hadith.hadithId) })
                    }
                }
            }
            Button(
                onClick = onReviewHadiths,
                enabled = page.hadiths.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(stringResource(if (node.isPivot) R.string.narrator_review_pivot else R.string.narrator_review_normal))
            }
        }
    }
}

/**
 * A hadith through this narrator, drawn like every hadith in a list: its status, then where he stands in its chain and how
 * often the user has missed him there. Its Companion is named unless he is the narrator of this page.
 */
@Composable
private fun HadithRow(hadith: NarratorHadith, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val health = ChainHealth.of(hadith.errorCount, hadith.successCount)
    HadithCard(
        number = hadith.hadithNumber,
        matn = hadith.matn,
        onClick = onClick,
        title = hadith.sourceBook.takeIf { it.isNotBlank() },
        sahabi = hadith.sahabi.takeUnless { hadith.isCompanion },
        hadithId = hadith.hadithId,
    ) {
        ProgressBadge(hadith.progress, hadith.metrics?.overallMastery)
        Text(
            stringResource(R.string.heatmap_node_position, hadith.position, hadith.chainLength),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Text(
            if (hadith.attempts == 0) {
                stringResource(R.string.narrator_not_tested)
            } else {
                stringResource(R.string.heatmap_record, hadith.errorCount, hadith.attempts)
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = if (health == ChainHealth.UNTESTED) scheme.onSurfaceVariant else scheme.onSurface,
        )
    }
}
