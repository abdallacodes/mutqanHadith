package com.mutqan.hadith.domain.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The one place the app says "now is a good time to sync" the learner's progress with their account. Nobody has to open
 * Settings for it; the Settings row and the pull-to-refresh on Home are only there for the learner who wants to be sure.
 * The library is not synced: it comes with the app.
 */
class SyncCoordinator(
    private val progress: AccountSync,
    scope: CoroutineScope,
) {
    /** True while a sync is running, for a pull-to-refresh indicator. */
    val refreshing: StateFlow<Boolean> = progress.status.map { it == SyncStatus.Syncing }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** The app came to the foreground: progress is synced. */
    fun onForeground() {
        progress.syncNow()
    }

    /** The app is being left: what was reviewed goes out now instead of waiting for the next time it opens. */
    fun onBackground() {
        progress.syncNow()
    }

    /** The learner asked for it. */
    fun refreshNow() {
        progress.syncNow()
    }
}
