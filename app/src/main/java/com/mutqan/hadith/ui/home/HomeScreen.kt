package com.mutqan.hadith.ui.home

import androidx.compose.material3.HorizontalDivider
import com.mutqan.hadith.ui.common.MarginNote
import com.mutqan.hadith.ui.common.PageSection
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mutqan.hadith.R
import com.mutqan.hadith.ui.Features
import com.mutqan.hadith.domain.analytics.StudyStreak
import com.mutqan.hadith.domain.model.ReviewBatching
import com.mutqan.hadith.domain.usecase.NextToLearn
import com.mutqan.hadith.domain.usecase.StudyDashboard
import com.mutqan.hadith.ui.common.HadithCard
import com.mutqan.hadith.ui.common.InfoChip
import com.mutqan.hadith.ui.common.LockedHint
import com.mutqan.hadith.ui.common.SanadDrillButtons
import com.mutqan.hadith.ui.common.MutqanTopBar
import com.mutqan.hadith.ui.common.StatTile
import com.mutqan.hadith.ui.common.UiState
import com.mutqan.hadith.ui.common.UiStateHost
import com.mutqan.hadith.ui.common.contentWidth
import com.mutqan.hadith.ui.common.masteryColor
import com.mutqan.hadith.ui.theme.MutqanTheme
import kotlin.math.roundToInt

/** Navigation requests the home screen can make. */
data class HomeActions(
    val onStartDueReview: () -> Unit,
    /** Opens the reader of a Hadith that has not been started, from which its memorization begins. */
    val onStudyHadith: (Long) -> Unit,
    val onSanadBuilder: (Long) -> Unit,
    val onMissingLink: (Long) -> Unit,
    val onOpenSettings: () -> Unit,
    val onOrderChain: (Long) -> Unit = {},
    /** Reviews the weakest hadiths that are not due yet, for the learner who does not want to wait. */
    val onStartAheadReview: () -> Unit = {},
    /** Opens the test on the whole book. */
    val onStartBookTest: () -> Unit = {},
    /** Opens the library, where the book new hadiths come from is chosen. */
    val onChooseBook: () -> Unit = {},
    /** Opens where the learner signs in, to bring back progress saved online. */
    val onSignIn: () -> Unit = {},
)

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    actions: HomeActions,
    /** True while the library or the progress is being synced; shows the pull-to-refresh indicator. */
    refreshing: Boolean = false,
    /** The learner pulled down: look for a newer library and sync the progress now. */
    onRefresh: () -> Unit = {},
    /** Whether an account is signed in; the first day offers signing in to a learner who is not. */
    signedIn: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Coming back from a review changes what is due; the data flow updates itself, due-ness needs a nudge.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    HomeScreen(state = state, actions = actions, onRetry = viewModel::refresh, refreshing = refreshing, onRefresh = onRefresh, signedIn = signedIn)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState<StudyDashboard>,
    actions: HomeActions,
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    signedIn: Boolean = true,
    onRetry: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val settingsLabel = stringResource(R.string.settings_open)
            MutqanTopBar(
                title = stringResource(R.string.home_title),
                onBack = null,
                actions = {
                    IconButton(onClick = actions.onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = settingsLabel)
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            UiStateHost(state, onRetry, Modifier.contentWidth()) { dashboard ->
                HomeContent(dashboard, actions, Modifier.contentWidth(), signedIn)
            }
        }
    }
}

/**
 * The day's study in the order it is done: keep the streak, review what is due, then go on to what is new. Before the
 * first hadith is started there is nothing to review or count, so the first day is only the first hadith (idea D).
 */
@Composable
fun HomeContent(dashboard: StudyDashboard, actions: HomeActions, modifier: Modifier = Modifier, signedIn: Boolean = true) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (dashboard.isFirstDay) {
            item { FirstDayWelcome() }
            item { NextStepSection(dashboard.nextToLearn, primary = true, onStudy = actions.onStudyHadith, onChooseBook = actions.onChooseBook) }
            if (!signedIn) item { FirstDaySignIn(actions.onSignIn) }
            item { Box(Modifier.size(8.dp)) }
            return@LazyColumn
        }
        // Only a running streak is worth a card; an invitation to start one is noise on a screen that already says what to do.
        if (dashboard.streak.current > 0) item { StreakHeader(dashboard.streak) }
        item { DailyReviewSection(dashboard, actions.onStartDueReview, actions.onStartAheadReview) }
        item { NextStepSection(dashboard.nextToLearn, primary = dashboard.dueCount == 0, onStudy = actions.onStudyHadith, onChooseBook = actions.onChooseBook) }
        // Three zeros and a dash say nothing yet: the stats wait for the first hadith in study (UI review P2-4).
        if (dashboard.learningCount + dashboard.masteredCount > 0) item { QuickStatsRow(dashboard) }
        if (Features.PLACEMENT && dashboard.newCount + dashboard.studiedCount > 0) item { BookTestSection(actions.onStartBookTest) }
        item { DrillActions(dashboard, actions) }
        item { Box(Modifier.size(8.dp)) }
    }
}

/** Nothing started, nothing due, no streak: the learner's first day. */
private val StudyDashboard.isFirstDay: Boolean
    get() = studiedCount == 0 && dueCount == 0 && aheadCount == 0 && streak.current == 0

/** What the app will do with the first hadith, in one line, before it is started. */
@Composable
private fun FirstDayWelcome() {
    Text(
        stringResource(R.string.home_first_day_welcome),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** A returning learner on a new phone: their progress is one sign-in away, before they start again from nothing. */
@Composable
private fun FirstDaySignIn(onSignIn: () -> Unit) {
    TextButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.home_first_day_sign_in))
    }
}

/** The test on the whole book: a self-graded pass over every hadith that leaves each one with the status it earned. */
@Composable
private fun BookTestSection(onStart: () -> Unit) {
    PageSection(title = stringResource(R.string.booktest_section_title)) {
        Text(
            stringResource(R.string.booktest_section_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.booktest_start)) }
    }
}

/** Redesign: a running streak is one line of margin text at the head of the page, not a gold card. */
@Composable
private fun StreakHeader(streak: StudyStreak) {
    MarginNote(
        listOf(
            pluralStringResource(R.plurals.home_streak_days, streak.current, streak.current),
            stringResource(if (streak.studiedToday) R.string.analytics_streak_today_done else R.string.analytics_streak_today_pending),
        ),
    )
}

@Composable
private fun DailyReviewSection(dashboard: StudyDashboard, onStart: () -> Unit, onStartAhead: () -> Unit) {
    // Redesign: the day's review is the first section of the page, on the paper; its button is the one red action.
    PageSection(title = stringResource(R.string.home_review_title), rule = false) {
        when {
            dashboard.dueCount > 0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (ReviewBatching.isBacklog(dashboard.dueCount)) {
                    val batch = ReviewBatching.nextBatchSize(dashboard.dueCount)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            pluralStringResource(R.plurals.home_review_batch, batch, batch, dashboard.dueCount),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            stringResource(R.string.home_review_backlog_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        pluralStringResource(R.plurals.home_review_due, dashboard.dueCount, dashboard.dueCount),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(stringResource(R.string.home_review_start), style = MaterialTheme.typography.titleMedium)
                }
                SessionEstimate(dashboard.dueCount)
            }
            dashboard.studiedCount > 0 -> ReviewDoneBadge()
            else -> Text(
                stringResource(R.string.home_review_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (dashboard.aheadCount > 0) ReviewAheadOption(onStartAhead)
    }
}

/** The way to review now and not tomorrow: small sittings, weakest first, with the gentle nudge to come back later still in place. */
@Composable
private fun ReviewAheadOption(onStart: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_review_ahead))
        }
        Text(
            stringResource(R.string.home_review_ahead_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** How long the next sitting takes, so that five free minutes can be matched to it: "3 hadiths · ~4 mins". */
@Composable
private fun SessionEstimate(dueCount: Int) {
    val hadiths = ReviewBatching.nextBatchSize(dueCount)
    val minutes = ReviewBatching.estimatedMinutes(dueCount)
    Text(
        stringResource(
            R.string.home_review_estimate,
            pluralStringResource(R.plurals.hadith_count, hadiths, hadiths),
            pluralStringResource(R.plurals.home_review_minutes, minutes, minutes),
        ),
        style = MarginNoteStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

/** Calm, not celebratory: today's reviews are done, and nothing more is asked of the user. */
@Composable
private fun ReviewDoneBadge() {
    val colors = MutqanTheme.colors
    // Redesign: a quiet line with a check, no tinted box.
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.correct, modifier = Modifier.size(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(stringResource(R.string.home_review_done), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.home_review_done_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The first Hadith not yet started, in curriculum order; the button is the primary one once no review is waiting. */
@Composable
private fun NextStepSection(next: NextToLearn?, primary: Boolean, onStudy: (Long) -> Unit, onChooseBook: () -> Unit) {
    // Redesign: the next hadith is a passage on the page (its number in red ink, the Companion, three lines of
    // matn), not a card with a coloured number disc.
    PageSection(title = stringResource(R.string.home_next_title)) {
        if (next == null) {
            Text(
                stringResource(R.string.home_nothing_new),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@PageSection
        }
        // Drawn like every hadith in a list; the button, not the card, starts it.
        HadithCard(
            number = next.hadithNumber,
            matn = next.matn,
            title = listOf(next.sourceBook, next.bookTitle).filter { it.isNotBlank() }.joinToString(" · "),
            sahabi = next.sahabiName,
            hadithId = next.hadithId,
            bottom = {
                if (primary) {
                    Button(onClick = { onStudy(next.hadithId) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text(stringResource(R.string.home_next_start), style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    OutlinedButton(onClick = { onStudy(next.hadithId) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.home_next_start))
                    }
                }
                TextButton(onClick = onChooseBook, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.home_next_choose_book))
                }
            },
        )
    }
}


@Composable
private fun QuickStatsRow(dashboard: StudyDashboard) {
    val retention = dashboard.retention
    PageSection(title = null) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(
            dashboard.learningCount.toString(),
            stringResource(R.string.home_stats_learning),
            Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            dashboard.masteredCount.toString(),
            stringResource(R.string.home_stats_mastered),
            Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            if (retention == null) stringResource(R.string.mastery_none) else stringResource(R.string.mastery_percent, (retention * 100).roundToInt()),
            stringResource(R.string.home_stats_retention),
            Modifier.weight(1f).fillMaxHeight(),
            valueColor = if (retention == null) MaterialTheme.colorScheme.onSurface else masteryColor(retention),
        )
    }
    }
}

@Composable
private fun DrillActions(dashboard: StudyDashboard, actions: HomeActions) {
    val target = dashboard.drillSuggestionId
    // The drills are on the chain, which opens hadith by hadith; with nothing studied there is nothing to wait for yet.
    if (target == null) {
        // Hadiths without a chain never open one, so with only those in study there is no drill to wait for (P0-3).
        val studied = dashboard.items.filter { !it.isNew }
        val onlyTextOnly = studied.isNotEmpty() && studied.all { it.layer.textOnly }
        if (dashboard.studiedCount > 0 && !onlyTextOnly) {
            // A chain opened but too short for any drill is another thing to wait for than a chain not yet opened.
            val chainOpened = dashboard.items.any { !it.isNew && it.layer.layer.opensSanad }
            PageSection(title = stringResource(R.string.home_drills)) {
                LockedHint(stringResource(if (chainOpened) R.string.home_drills_short else R.string.home_drills_locked))
            }
        }
        return
    }
    PageSection(title = stringResource(R.string.home_drills)) {
        SanadDrillButtons(target, dashboard.drillSuggestionDrills, actions.onSanadBuilder, actions.onMissingLink, actions.onOrderChain)
    }
}
