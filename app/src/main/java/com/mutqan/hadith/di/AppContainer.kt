package com.mutqan.hadith.di

import android.content.Context
import com.mutqan.hadith.data.auth.FirebaseAuthRepository
import com.mutqan.hadith.data.backup.ContentResolverBackupFileStore
import com.mutqan.hadith.data.db.MutqanDatabase
import com.mutqan.hadith.data.repository.RoomBackupRepository
import com.mutqan.hadith.data.repository.RoomCollectionRepository
import com.mutqan.hadith.data.library.LibraryDatabase
import com.mutqan.hadith.data.library.LibraryReader
import com.mutqan.hadith.data.library.LibraryUnpacking
import com.mutqan.hadith.data.repository.LibraryHadithRepository
import com.mutqan.hadith.data.repository.LibraryNarratorRepository
import com.mutqan.hadith.data.repository.RoomReviewRepository
import com.mutqan.hadith.data.settings.SharedPreferencesStudyPreferences
import com.mutqan.hadith.domain.account.AuthRepository
import com.mutqan.hadith.domain.backup.BackupFileStore
import com.mutqan.hadith.domain.backup.BackupRepository
import com.mutqan.hadith.domain.backup.ExportUserDataUseCase
import com.mutqan.hadith.domain.backup.ImportUserDataUseCase
import com.mutqan.hadith.domain.backup.ResetProgressUseCase
import com.mutqan.hadith.data.sync.FirestoreRemoteProgress
import com.mutqan.hadith.data.sync.SharedPreferencesSyncState
import com.mutqan.hadith.domain.pacing.DailyPacing
import com.mutqan.hadith.domain.sync.ProgressMerge
import com.mutqan.hadith.domain.sync.ProgressSyncer
import com.mutqan.hadith.domain.sync.SyncCoordinator
import com.mutqan.hadith.domain.sync.SyncProgressUseCase
import com.mutqan.hadith.domain.sync.SyncStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import com.mutqan.hadith.domain.repository.CollectionRepository
import com.mutqan.hadith.domain.repository.HadithRepository
import com.mutqan.hadith.domain.repository.NarratorRepository
import com.mutqan.hadith.domain.repository.ReviewRepository
import com.mutqan.hadith.domain.scheduler.DualDecayScheduler
import com.mutqan.hadith.domain.scheduler.SpacedRepetitionScheduler
import com.mutqan.hadith.domain.settings.StudyPreferences
import com.mutqan.hadith.domain.usecase.CreateCollectionUseCase
import com.mutqan.hadith.domain.usecase.DeleteCollectionUseCase
import com.mutqan.hadith.domain.usecase.GetDueHadithsUseCase
import com.mutqan.hadith.domain.usecase.GetHadithStudyUseCase
import com.mutqan.hadith.domain.usecase.GetHadithsByNarratorUseCase
import com.mutqan.hadith.domain.usecase.GetNarratorPageUseCase
import com.mutqan.hadith.domain.usecase.GetLibraryPageUseCase
import com.mutqan.hadith.domain.usecase.GetMasteryAnalyticsUseCase
import com.mutqan.hadith.domain.usecase.CheckSanadDrillAccessUseCase
import com.mutqan.hadith.domain.usecase.GetLayerStatusesUseCase
import com.mutqan.hadith.domain.usecase.GetNarratorChainHeatmapUseCase
import com.mutqan.hadith.domain.usecase.GetNarratorGraphUseCase
import com.mutqan.hadith.domain.usecase.GetUnseenHadithsUseCase
import com.mutqan.hadith.domain.usecase.ObserveCollectionDetailUseCase
import com.mutqan.hadith.domain.usecase.ObserveStudyDashboardUseCase
import com.mutqan.hadith.domain.usecase.RenameCollectionUseCase
import com.mutqan.hadith.domain.usecase.SetCollectionMembershipUseCase
import com.mutqan.hadith.domain.usecase.PlacementUseCase
import com.mutqan.hadith.domain.usecase.StartMemorizingUseCase
import com.mutqan.hadith.domain.usecase.SubmitLinkDrillUseCase
import com.mutqan.hadith.domain.usecase.SubmitReviewUseCase
import com.mutqan.hadith.ui.study.ReaderSettings
import com.mutqan.hadith.ui.study.SharedPreferencesReaderSettings

/** Hand-rolled dependency graph: one instance per process, owned by the Application. */
class AppContainer(
    context: Context,
    /** Where the learner's data lives; a test hands in an in-memory database. */
    openDatabase: (Context) -> MutqanDatabase = MutqanDatabase::getInstance,
    /** The library; a test hands in the fixture the import tool builds. */
    private val openLibrary: (Context) -> LibraryDatabase = LibraryDatabase::getInstance,
) {
    private val appContext = context.applicationContext

    private val database: MutqanDatabase by lazy { openDatabase(appContext) }
    private val library: LibraryReader by lazy { LibraryReader(openLibrary(appContext).libraryDao()) }

    /** How far the bundled library has been unpacked (0..1), while it is; null the rest of the time. */
    val libraryUnpacking: StateFlow<Float?> = LibraryUnpacking.progress

    val hadithRepository: HadithRepository by lazy { LibraryHadithRepository(library, database) { studyPreferences.newHadithsBook.value } }
    val reviewRepository: ReviewRepository by lazy { RoomReviewRepository(database) }
    val narratorRepository: NarratorRepository by lazy { LibraryNarratorRepository(library) }
    val collectionRepository: CollectionRepository by lazy { RoomCollectionRepository(database, library) }
    val backupRepository: BackupRepository by lazy { RoomBackupRepository(database, library) }
    val backupFiles: BackupFileStore by lazy { ContentResolverBackupFileStore(appContext.contentResolver) }
    val authRepository: AuthRepository by lazy { FirebaseAuthRepository() }
    val studyPreferences: StudyPreferences by lazy { SharedPreferencesStudyPreferences(appContext) }
    /** Lives as long as the process: the syncs keep running when a screen is left. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Opens the library now, off the main thread, rather than at the first screen that reads it: on the first launch
     * the unpacking, and the screen that shows it, start at once.
     */
    fun prepareLibrary() {
        appScope.launch(Dispatchers.IO) { openLibrary(appContext).openHelper.readableDatabase }
    }

    private val syncState: SyncStateStore by lazy { SharedPreferencesSyncState(appContext) }
    private val syncProgress by lazy {
        SyncProgressUseCase(backupRepository, backupRepository as ProgressMerge, FirestoreRemoteProgress(), studyPreferences, syncState)
    }

    /** Keeps the progress of whoever is signed in together with their account; starts watching the sign-in when first used. */
    val progressSyncer: ProgressSyncer by lazy {
        ProgressSyncer(authRepository, syncProgress, syncState, appScope, reviewRepository.observeAllMastery())
    }

    /** Says when to sync the progress; the screens and the lifecycle go through it. */
    val syncCoordinator: SyncCoordinator by lazy { SyncCoordinator(progressSyncer, appScope) }
    val dailyPacing: DailyPacing by lazy { DailyPacing(studyPreferences) }
    val scheduler: SpacedRepetitionScheduler by lazy { DualDecayScheduler(unlockAllLayers = studyPreferences.unlockAllLayers) }
    val readerSettings: ReaderSettings by lazy { SharedPreferencesReaderSettings(appContext) }

    val observeStudyDashboard by lazy { ObserveStudyDashboardUseCase(hadithRepository, reviewRepository, scheduler, newHadithsBook = studyPreferences.newHadithsBook) }
    val getDueHadiths by lazy { GetDueHadithsUseCase(hadithRepository, reviewRepository, scheduler) }
    val getUnseenHadiths by lazy { GetUnseenHadithsUseCase(hadithRepository) }
    val getLibraryPage by lazy { GetLibraryPageUseCase(hadithRepository, reviewRepository, scheduler, newHadithsBook = studyPreferences.newHadithsBook) }
    val getHadithStudy by lazy { GetHadithStudyUseCase(hadithRepository, reviewRepository, scheduler) }
    val startMemorizing by lazy { StartMemorizingUseCase(hadithRepository, reviewRepository, dailyPacing) }
    val placement by lazy { PlacementUseCase(hadithRepository, reviewRepository, scheduler, studyPreferences) }
    val submitReview by lazy { SubmitReviewUseCase(hadithRepository, reviewRepository, scheduler) }
    val submitLinkDrill by lazy { SubmitLinkDrillUseCase(hadithRepository, reviewRepository, scheduler) }
    val checkSanadDrillAccess by lazy { CheckSanadDrillAccessUseCase(reviewRepository, scheduler) }
    val getNarratorChainHeatmap by lazy { GetNarratorChainHeatmapUseCase(hadithRepository, reviewRepository) }
    val getLayerStatuses by lazy { GetLayerStatusesUseCase(reviewRepository, scheduler, hadithRepository) }
    val getNarratorGraph by lazy { GetNarratorGraphUseCase(hadithRepository, reviewRepository) }
    val getHadithsByNarrator by lazy { GetHadithsByNarratorUseCase(hadithRepository, reviewRepository, scheduler) }
    val getNarratorPage by lazy { GetNarratorPageUseCase(narratorRepository, reviewRepository, getHadithsByNarrator) }
    val getMasteryAnalytics by lazy { GetMasteryAnalyticsUseCase(hadithRepository, narratorRepository, reviewRepository, scheduler) }
    val createCollection by lazy { CreateCollectionUseCase(collectionRepository) }
    val renameCollection by lazy { RenameCollectionUseCase(collectionRepository) }
    val deleteCollection by lazy { DeleteCollectionUseCase(collectionRepository) }
    val setCollectionMembership by lazy { SetCollectionMembershipUseCase(collectionRepository) }
    val observeCollectionDetail by lazy { ObserveCollectionDetailUseCase(collectionRepository, reviewRepository, scheduler) }
    val exportUserData by lazy { ExportUserDataUseCase(backupRepository) }
    val importUserData by lazy { ImportUserDataUseCase(backupRepository) }
    val resetProgress by lazy { ResetProgressUseCase(backupRepository) }
}
