package com.mutqan.hadith.ui.review

import androidx.compose.foundation.layout.height
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mutqan.hadith.R
import com.mutqan.hadith.data.text.ArabicNormalizer
import com.mutqan.hadith.data.relation.SanadLink
import com.mutqan.hadith.domain.drill.SanadDrillPolicy
import com.mutqan.hadith.domain.model.LayerStatus
import com.mutqan.hadith.domain.model.MemorizationLayer
import com.mutqan.hadith.domain.model.ReviewRating
import com.mutqan.hadith.domain.usecase.ChainHeatmap
import com.mutqan.hadith.ui.common.ChainNode
import com.mutqan.hadith.ui.common.ChainNodeState
import com.mutqan.hadith.ui.common.InfoChip
import com.mutqan.hadith.ui.common.LayerBadge
import com.mutqan.hadith.ui.common.LayerLockSheet
import com.mutqan.hadith.ui.common.LockedHint
import com.mutqan.hadith.ui.common.MarginNote
import com.mutqan.hadith.ui.common.MutqanTopBar
import com.mutqan.hadith.ui.common.PageSection
import com.mutqan.hadith.ui.common.SanadDrillButtons
import com.mutqan.hadith.ui.common.UiState
import com.mutqan.hadith.ui.common.UiStateHost
import com.mutqan.hadith.ui.common.contentWidth
import com.mutqan.hadith.ui.common.nameRes
import com.mutqan.hadith.ui.heatmap.ChainHeatmapView
import com.mutqan.hadith.ui.theme.MarginNoteStyle
import com.mutqan.hadith.ui.theme.MatnTextStyle
import com.mutqan.hadith.ui.theme.MutqanTheme

@Composable
fun ReviewRoute(
    viewModel: ReviewViewModel,
    mode: ReviewMode,
    onClose: () -> Unit,
    onSanadBuilder: (Long) -> Unit = {},
    onMissingLink: (Long) -> Unit = {},
    onOrderChain: (Long) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReviewScreen(state, mode, viewModel::onEvent, viewModel::load, onClose, onSanadBuilder, onMissingLink, onOrderChain)
}

@Composable
fun ReviewScreen(
    state: UiState<ReviewSession>,
    mode: ReviewMode,
    onEvent: (ReviewEvent) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    /** Opens the Sanad builder for a Hadith; offered once its Sanad tree is open. */
    onSanadBuilder: (Long) -> Unit = {},
    onMissingLink: (Long) -> Unit = {},
    onOrderChain: (Long) -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    val errorText = stringResource(R.string.review_submit_error)
    val submitError = (state as? UiState.Success)?.data?.submitError
    LaunchedEffect(submitError) {
        if (submitError != null) {
            snackbar.showSnackbar(errorText)
            onEvent(ReviewEvent.DismissError)
        }
    }

    val title = stringResource(
        when (mode) {
            ReviewMode.DUE -> R.string.review_title_due
            ReviewMode.NEW -> R.string.review_title_new
            ReviewMode.SINGLE -> R.string.review_title_single
            ReviewMode.NARRATOR -> R.string.review_title_narrator
            ReviewMode.AHEAD -> R.string.review_title_ahead
        },
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MutqanTopBar(
                title = title,
                onBack = onClose,
                actions = {
                    val session = (state as? UiState.Success)?.data
                    if (session != null && !session.isFinished) {
                        // One counter for the card and, in a long backlog, the batch it belongs to (P1-5).
                        Text(
                            if (session.isBatched) {
                                stringResource(R.string.review_progress_batch, session.index + 1, session.queue.size, session.batchNumber, session.batchCount)
                            } else {
                                stringResource(R.string.review_progress, session.index + 1, session.queue.size)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            UiStateHost(state, onRetry, Modifier.contentWidth()) { session ->
                ReviewContent(session, onEvent, onClose, Modifier.contentWidth(), onSanadBuilder, onMissingLink, onOrderChain)
            }
        }
    }
}

@Composable
fun ReviewContent(
    session: ReviewSession,
    onEvent: (ReviewEvent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSanadBuilder: (Long) -> Unit = {},
    onMissingLink: (Long) -> Unit = {},
    onOrderChain: (Long) -> Unit = {},
) {
    val card = session.current
    if (card == null) {
        if (session.isBatchBreak) BatchBreakPanel(session, onEvent, onClose, modifier) else FinishedPanel(session, onClose, modifier)
        return
    }
    var explainingLock by rememberSaveable { mutableStateOf(false) }
    if (explainingLock) LayerLockSheet(onDismiss = { explainingLock = false })
    Column(modifier.fillMaxSize()) {
        LinearProgressIndicator(
            progress = { session.index.toFloat() / session.queue.size },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            trackColor = MaterialTheme.colorScheme.outlineVariant,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        session.unlock?.let { unlock ->
            val links = session.queue.firstOrNull { it.hadithId == unlock.hadithId }?.links.orEmpty()
            UnlockBanner(unlock, links, { onEvent(ReviewEvent.DismissUnlock) }, onSanadBuilder, onMissingLink, onOrderChain)
        }
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = CardFrame(
                    card, session.stage, session.missedNarratorIds, session.heatmaps[card.hadithId], session.hideTashkeel, session.termsRevealed,
                    session.shownHints, session.canHint, learnStep = session.learnStep,
                ),
                contentKey = { it.card.hadithId },
                transitionSpec = {
                    (slideIntoContainer(SlideDirection.Start, tween(380)) + fadeIn(tween(380))) togetherWith
                        (slideOutOfContainer(SlideDirection.Start, tween(380)) + fadeOut(tween(200)))
                },
                label = "review-card",
            ) { frame ->
                CardPane(
                    frame,
                    onReveal = { onEvent(ReviewEvent.Reveal) },
                    onToggleMissed = { onEvent(ReviewEvent.ToggleMissed(it)) },
                    onToggleTashkeel = { onEvent(ReviewEvent.ToggleTashkeel) },
                    onRevealTerms = { onEvent(ReviewEvent.RevealTerms) },
                    onHint = { onEvent(ReviewEvent.Hint) },
                    onExplainLock = { explainingLock = true },
                    onSanadBuilder = onSanadBuilder,
                    onMissingLink = onMissingLink,
                    onOrderChain = onOrderChain,
                )
            }
        }
        RatingPanel(
            session = session,
            isLast = session.index == session.queue.lastIndex,
            onMatn = { onEvent(ReviewEvent.RateMatn(it)) },
            onSanad = { onEvent(ReviewEvent.RateSanad(it)) },
            onSubmit = { onEvent(ReviewEvent.Submit) },
            onReveal = { onEvent(ReviewEvent.Reveal) },
            onSkipLearning = { onEvent(ReviewEvent.SkipLearning) },
        )
    }
}

/** "The Sanad tree is unlocked": a layer was just opened by the previous review. */
@Composable
private fun UnlockBanner(
    unlock: LayerUnlock,
    links: List<SanadLink>,
    onDismiss: () -> Unit,
    onSanadBuilder: (Long) -> Unit,
    onMissingLink: (Long) -> Unit,
    onOrderChain: (Long) -> Unit,
) {
    val last = unlock.layer == MemorizationLayer.LAYER_3_TRANSMISSION_TERMS
    // Redesign: a section of the page under a rule, not a green card; dismissing it is the quiet action at the heading's end.
    PageSection(
        title = stringResource(if (last) R.string.layer_unlock_title_3 else R.string.layer_unlock_title_2),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        action = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.layer_unlock_dismiss)) } },
    ) {
        Text(
            stringResource(if (last) R.string.layer_unlock_body_3 else R.string.layer_unlock_body_2, unlock.hadithNumber),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!last) {
            // The layer that was just opened is the Sanad tree, so only the chain decides which drills there are.
            val open = SanadDrillPolicy.openDrills(LayerStatus(unlock.layer, 0f), links)
            SanadDrillButtons(unlock.hadithId, open, onSanadBuilder, onMissingLink, onOrderChain)
        }
    }
}

@Composable
private fun RatingPanel(
    session: ReviewSession,
    isLast: Boolean,
    onMatn: (ReviewRating) -> Unit,
    onSanad: (ReviewRating) -> Unit,
    onSubmit: () -> Unit,
    /** Turns the card to its next stage: hides a new hadith for a first real recall, or shows the matn or the chain. */
    onReveal: () -> Unit,
    /** Leaves a new hadith's learning stages for the recall prompt. */
    onSkipLearning: () -> Unit,
) {
    val card = session.current
    // Redesign: a hairline over the paper colour, no raised panel.
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // A new hadith is not graded while it is on screen to be read: one button hides it, and the grade comes
            // after the attempt to recall it (P0-2).
            // A matn long enough is then hidden a stage at a time, one tap each, and the learner can go to the recall at
            // any stage (learning plan, 2026-12-18).
            if (session.stage == CardStage.LEARN) {
                val step = session.learnStep
                val left = session.learnStepsLeft
                val total = card?.learnSteps?.size ?: 0
                val hint = when {
                    step == null -> stringResource(if (left > 0) R.string.review_learn_read else R.string.review_learn_hint)
                    else -> stringResource(if (step == LearnStep.OPENINGS) R.string.review_learn_openings else R.string.review_learn_fill) +
                        " · " + stringResource(R.string.review_learn_step, session.learnStepsTaken, total)
                }
                Text(
                    hint,
                    style = MarginNoteStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = onReveal, modifier = Modifier.fillMaxWidth()) {
                    val action = when {
                        left == 0 -> R.string.review_learn_done
                        step == null -> R.string.review_learn_hide_some
                        else -> R.string.review_learn_hide_more
                    }
                    Text(stringResource(action))
                }
                if (left > 0) {
                    TextButton(onClick = onSkipLearning, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.review_learn_skip))
                    }
                }
                return@Column
            }
            // Before the reveal there is one thing to do, so one button and no rating that cannot be used yet (P1-5).
            if (session.stage == CardStage.RECALL) {
                Button(onClick = onReveal, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.review_reveal_matn))
                }
                return@Column
            }
            // A component is rated once it is on screen: the matn now, the chain (from its layer on) after its own reveal.
            RatingRow(stringResource(R.string.badge_matn), session.matnRating, onMatn)
            if (card != null && session.stage != card.finalStage) {
                OutlinedButton(onClick = onReveal, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.review_reveal_sanad_action))
                }
                return@Column
            }
            if (card?.activeLayer?.opensSanad == true) {
                RatingRow(stringResource(R.string.badge_sanad), session.sanadRating, onSanad)
            }
            Button(onClick = onSubmit, enabled = session.canSubmit, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (isLast) R.string.action_finish else R.string.action_next))
            }
        }
    }
}

@Composable
fun RatingRow(
    label: String,
    selected: ReviewRating?,
    onSelect: (ReviewRating) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(52.dp))
        ReviewRating.entries.forEach { rating ->
            RatingButton(rating, selected == rating, enabled, { onSelect(rating) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RatingButton(rating: ReviewRating, selected: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MutqanTheme.colors
    val accent = when (rating) {
        ReviewRating.AGAIN -> colors.wrong
        ReviewRating.HARD -> colors.masteryMid
        ReviewRating.GOOD -> colors.masteryHigh
        ReviewRating.EASY -> colors.correct
    }
    val label = stringResource(
        when (rating) {
            ReviewRating.AGAIN -> R.string.rating_again
            ReviewRating.HARD -> R.string.rating_hard
            ReviewRating.GOOD -> R.string.rating_good
            ReviewRating.EASY -> R.string.rating_easy
        },
    )
    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FinishedPanel(session: ReviewSession, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        if (session.queue.isEmpty()) {
            Text(
                stringResource(
                    when {
                        session.notStarted -> R.string.review_not_started
                        session.mode == ReviewMode.NEW -> R.string.review_empty_new
                        session.mode == ReviewMode.AHEAD -> R.string.review_empty_ahead
                        session.mode == ReviewMode.NARRATOR ->
                            if (session.lockedSkipped > 0) R.string.review_empty_narrator_locked else R.string.review_empty_narrator
                        else -> R.string.review_empty_due
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(stringResource(R.string.review_done_title), style = MaterialTheme.typography.headlineMedium, color = MutqanTheme.colors.rubric)
            Text(
                stringResource(R.string.review_done_body, session.totalReviewed),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            if (session.unlocks.isNotEmpty()) UnlockSummary(session.unlocks)
        }
        Button(onClick = onClose) { Text(stringResource(R.string.action_back_home)) }
    }
}

/** Between two batches: a small success, and the choice to go on or to stop for today. */
@Composable
private fun BatchBreakPanel(session: ReviewSession, onEvent: (ReviewEvent) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val next = session.laterBatches.first().size
    val left = session.laterBatches.sumOf { it.size }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(
            stringResource(R.string.review_batch_done_title, session.batchNumber, session.batchCount),
            style = MaterialTheme.typography.headlineMedium,
            color = MutqanTheme.colors.rubric,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.review_batch_done_body),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.review_batch_left, pluralStringResource(R.plurals.hadith_count, left, left)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (session.unlocks.isNotEmpty()) UnlockSummary(session.unlocks)
        Button(onClick = { onEvent(ReviewEvent.NextBatch) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.review_batch_next, pluralStringResource(R.plurals.hadith_count, next, next)))
        }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.review_batch_stop))
        }
    }
}

/** Every layer this session opened, so the last review's unlock is not lost when the session ends. */
@Composable
private fun UnlockSummary(unlocks: List<LayerUnlock>) {
    // Redesign: a section under a rule, not a green card.
    PageSection(title = stringResource(R.string.layer_unlock_summary_title)) {
        unlocks.forEach {
            Text(
                stringResource(R.string.layer_unlock_summary_item, it.hadithNumber, stringResource(it.layer.nameRes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
