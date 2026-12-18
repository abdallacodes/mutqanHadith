package com.mutqan.hadith.ui.tour

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.mutqan.hadith.R
import com.mutqan.hadith.data.db.MutqanDatabase
import com.mutqan.hadith.data.library.LibraryFixture
import com.mutqan.hadith.data.relation.HadithWithFullSanad
import com.mutqan.hadith.di.AppContainer
import com.mutqan.hadith.domain.model.RecallBand
import com.mutqan.hadith.domain.model.StartingPoint
import com.mutqan.hadith.domain.usecase.PlacementUseCase
import com.mutqan.hadith.ui.common.LayerLockSheet
import com.mutqan.hadith.ui.common.PacingDialog
import com.mutqan.hadith.ui.navigation.MutqanNavHost
import com.mutqan.hadith.ui.navigation.Routes
import com.mutqan.hadith.ui.navigation.TopLevelTab
import com.mutqan.hadith.ui.navigation.navigateToTab
import com.mutqan.hadith.ui.review.ReviewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule

/**
 * The screenshot tour: the real app, over the library fixture (a few real hadiths of the sunnah.com library, see
 * [LibraryFixture]) and an in-memory database, driven to each screen and state a UI review needs, and saved as one PNG per step
 * in every mode (see [UiTourModes]). Skipped unless MUTQAN_TOUR_OUT names a folder, so an ordinary
 * `testDebugUnitTest` run does not draw anything.
 *
 * Two worlds: **fresh** (a new install: nothing memorized) and **progress** (a learner some weeks in:
 * hadiths mastered, some due, some fragile, some never seen, one collection). Step names start with a
 * number so the shots sort in the order a reviewer walks the app.
 *
 * To add a step: copy a neighbour, give it the next free number, and keep it to one screen or state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class UiTour(private val mode: TourMode) {

    private val compose = createComposeRule()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(TourErrors(mode)).around(compose)

    private val shooter = TourShooter(compose, mode)
    private lateinit var container: AppContainer
    private lateinit var nav: NavHostController

    private val day = 86_400_000L
    private val now = System.currentTimeMillis()

    companion object {
        /** An ordinary test run skips the whole tour here, before any activity starts. */
        @BeforeClass
        @JvmStatic
        fun onlyWhenAsked() = assumeTrue("set MUTQAN_TOUR_OUT to run the screenshot tour", tourOut != null)
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    // -- Worlds and driving ----------------------------------------------------------------

    private fun openApp(
        progress: Boolean = false,
        askStartingPoint: Boolean = false,
        overlay: @Composable () -> Unit = {},
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Account screens read the signed-in user; with no network the default app just reports nobody.
        if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
        container = AppContainer(
            context,
            openDatabase = { MutqanDatabase.builder(it, name = null).allowMainThreadQueries().setQueryExecutor { command -> command.run() }.build() },
            openLibrary = { LibraryFixture.open(it, onCallingThread = true) },
        )
        if (progress) runBlocking { seedProgress() }
        shooter.show {
            nav = rememberNavController()
            MutqanNavHost(container, navController = nav, askStartingPoint = askStartingPoint)
            overlay()
        }
    }

    private fun go(route: String) {
        compose.runOnIdle { nav.navigate(route) }
        shooter.settle()
    }

    private fun tab(tab: TopLevelTab) {
        compose.runOnIdle { nav.navigateToTab(tab) }
        shooter.settle()
    }

    private fun tap(vararg texts: String) {
        compose.onAllNodes(texts.map { hasText(it) }.reduce { a, b -> a or b }).onFirst().performClick()
        shooter.settle()
    }

    /** Taps the first node whose text contains the app's string [id], in the mode's language. */
    private fun tap(@StringRes id: Int) {
        val text = ApplicationProvider.getApplicationContext<Context>().getString(id)
        compose.onAllNodes(hasText(text, substring = true)).onFirst().performClick()
        shooter.settle()
    }

    private fun shot(name: String) = shooter.capture(name)

    private val hadiths: List<HadithWithFullSanad> by lazy {
        runBlocking { container.hadithRepository.getWithSanad(LibraryFixture.ALL_HADITHS) }
    }

    /** The hadiths that have a chain, in the order of the shelf: the ones the drills and the review can work on. */
    private val withChain get() = hadiths.filter { it.sanad.isNotEmpty() }

    /** Bukhari 1: the first hadith of the shelf, the one every learner meets first. */
    private val first get() = hadiths.first()

    /** The hadith with the longest chain: the hardest test of the chain layouts and the drills. */
    private val longChain get() = withChain.maxBy { it.sanad.size }

    private fun placer(daysAgo: Int) = PlacementUseCase(
        container.hadithRepository, container.reviewRepository, container.scheduler, container.studyPreferences,
    ) { now - daysAgo * day }

    /**
     * A learner some weeks in, over the fixture's hadiths that have a chain: two mastered, two due today, one fragile
     * and due, one learning and not due, the long-chain hadith held well; the rest never seen. One collection.
     */
    private suspend fun seedProgress() {
        container.studyPreferences.setStartingPoint(StartingPoint.INTERMEDIATE)
        val ids = withChain.map { it.hadith.id }.filter { it != longChain.hadith.id }
        ids.subList(0, 2).forEach { placer(daysAgo = 3).place(it, RecallBand.EXCELLENT) }
        ids.subList(2, 4).forEach { placer(daysAgo = 6).place(it, RecallBand.GOOD) }
        ids.subList(4, 5).forEach { placer(daysAgo = 2).place(it, RecallBand.WEAK) }
        ids.subList(5, 6).forEach { placer(daysAgo = 2).place(it, RecallBand.VERY_GOOD) }
        placer(daysAgo = 5).place(longChain.hadith.id, RecallBand.VERY_GOOD)
        val collection = container.collectionRepository.create("النية والإخلاص", accent = 1, createdAt = now, firstHadithId = ids[0])
        container.collectionRepository.add(collection, ids[1], now)
        container.collectionRepository.add(collection, ids[2], now)
    }

    private val collectionId: Long
        get() = runBlocking { container.collectionRepository.observeAll().first() }.first().id

    // -- A new install -----------------------------------------------------------------------

    @Test fun s01_firstLaunch() { openApp(askStartingPoint = true); shot("01_first_launch") }

    @Test fun s02_homeFresh() { openApp(); shot("02_home_fresh") }

    @Test fun s03_libraryShelf() { openApp(); tab(TopLevelTab.LIBRARY); shot("03_library_shelf") }

    @Test fun s04_libraryBook() {
        openApp(); tab(TopLevelTab.LIBRARY)
        tap("صحيح البخاري"); tap("كتاب بدء الوحى")
        shot("04_library_book")
    }

    @Test fun s05_studyFirst() { openApp(); go("hadith_study/${first.hadith.id}"); shot("05_study_first") }

    @Test fun s06_studyLongChain() { openApp(); go("hadith_study/${longChain.hadith.id}"); shot("06_study_long_chain") }

    @Test fun s06b_studyBorrowedChain() {
        openApp(); go("hadith_study/${LibraryFixture.FORTY_3_BORROWED}")
        tap(R.string.study_sanad_show)
        shot("06b_study_borrowed_chain")
    }

    @Test fun s13_studyChainOpen() {
        openApp(); go("hadith_study/${longChain.hadith.id}")
        tap(R.string.study_sanad_show)
        shot("13_study_chain_open")
    }

    @Test fun s07_insightsFresh() { openApp(); tab(TopLevelTab.INSIGHTS); shot("07_insights_fresh") }

    @Test fun s08_reviewNew() { openApp(); go(Routes.review(ReviewMode.NEW)); shot("08_review_new") }

    /** A new hadith is read whole, then its words are hidden a stage at a time (the first card has a long matn: three stages). */
    @Test fun s08b_reviewNewLearning() {
        openApp(); go(Routes.review(ReviewMode.NEW))
        tap(R.string.review_learn_hide_some)
        shot("08b_review_new_hidden_third")
    }

    @Test fun s08c_reviewNewOpenings() {
        openApp(); go(Routes.review(ReviewMode.NEW))
        tap(R.string.review_learn_hide_some)
        tap(R.string.review_learn_hide_more); tap(R.string.review_learn_hide_more)
        shot("08c_review_new_openings")
    }

    @Test fun s09_settings() { openApp(); go(Routes.SETTINGS); shot("09_settings") }

    @Test fun s10_narratorGraph() { openApp(); go(Routes.NARRATOR_GRAPH); shot("10_narrator_graph") }

    @Test fun s11_narratorCompanion() {
        openApp(); go("narrator/${longChain.sanad.last().narrator.id}"); shot("11_narrator_companion")
    }

    @Test fun s12_narratorInChain() {
        openApp(); go("narrator/${longChain.sanad[longChain.sanad.size / 2].narrator.id}"); shot("12_narrator_in_chain")
    }

    // -- A learner some weeks in -------------------------------------------------------------

    @Test fun s20_homeProgress() { openApp(progress = true); shot("20_home_progress") }

    @Test fun s21_reviewDue() { openApp(progress = true); go(Routes.review(ReviewMode.DUE)); shot("21_review_due") }

    @Test fun s21b_reviewDueRevealed() {
        openApp(progress = true); go(Routes.review(ReviewMode.DUE))
        // The card shows the matn's opening words and asks for the rest; a short matn gets the plain prompt.
        val context = ApplicationProvider.getApplicationContext<Context>()
        tap(context.getString(R.string.review_recall_rest), context.getString(R.string.review_recall_prompt))
        shot("21b_review_due_revealed")
    }

    @Test fun s22_libraryBookProgress() {
        openApp(progress = true); tab(TopLevelTab.LIBRARY)
        tap("صحيح البخاري"); tap("كتاب بدء الوحى")
        shot("22_library_book_progress")
    }

    @Test fun s23_studyProgress() { openApp(progress = true); go("hadith_study/${longChain.hadith.id}"); shot("23_study_progress") }

    @Test fun s24_details() { openApp(progress = true); go("hadith_details/${longChain.hadith.id}"); shot("24_details") }

    @Test fun s25_insightsProgress() { openApp(progress = true); tab(TopLevelTab.INSIGHTS); shot("25_insights_progress") }

    @Test fun s26_analytics() { openApp(progress = true); go(Routes.ANALYTICS); shot("26_analytics") }

    @Test fun s27_sanadBuilder() { openApp(progress = true); go(Routes.sanadBuilder(longChain.hadith.id)); shot("27_sanad_builder") }

    @Test fun s28_missingLink() { openApp(progress = true); go(Routes.missingLink(longChain.hadith.id)); shot("28_missing_link") }

    @Test fun s29_orderChain() { openApp(progress = true); go(Routes.orderChain(longChain.hadith.id)); shot("29_order_chain") }

    @Test fun s30_bookTest() { openApp(progress = true); go(Routes.BOOK_TEST); shot("30_book_test") }

    @Test fun s31_collection() { openApp(progress = true); go("collection/$collectionId"); shot("31_collection") }

    @Test fun s31b_collectionRemoved() {
        openApp(progress = true); go("collection/$collectionId")
        val remove = ApplicationProvider.getApplicationContext<Context>().getString(R.string.collection_remove_hadith)
        compose.onAllNodes(hasContentDescription(remove)).onFirst().performClick()
        shooter.settle()
        shot("31b_collection_removed")
    }

    @Test fun s32_collectionPractice() { openApp(progress = true); go("collection_practice/$collectionId"); shot("32_collection_practice") }

    @Test fun s33_libraryCollections() {
        openApp(progress = true); tab(TopLevelTab.LIBRARY)
        tap(R.string.library_section_collections)
        shot("33_library_collections")
    }

    @Test fun s34_placementFromSettings() { openApp(progress = true); go(Routes.placement(firstRun = false)); shot("34_placement_from_settings") }

    // -- Dialogs and sheets ------------------------------------------------------------------

    @Test fun s40_pacingDialog() { openApp(progress = true, overlay = { PacingDialog(onProceed = {}, onDefer = {}) }); shot("40_pacing_dialog") }

    @Test fun s41_layerLockSheet() { openApp(progress = true, overlay = { LayerLockSheet(onDismiss = {}) }); shot("41_layer_lock_sheet") }
}
