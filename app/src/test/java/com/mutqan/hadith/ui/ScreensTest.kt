package com.mutqan.hadith.ui

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.mutqan.hadith.data.entity.MasteryRecordEntity
import com.mutqan.hadith.domain.FakeHadithRepository
import com.mutqan.hadith.domain.FakeNarratorRepository
import com.mutqan.hadith.domain.FakeReviewRepository
import com.mutqan.hadith.domain.hadith
import com.mutqan.hadith.domain.narrator
import com.mutqan.hadith.domain.scheduler.DualDecayScheduler
import com.mutqan.hadith.domain.usecase.CheckSanadDrillAccessUseCase
import com.mutqan.hadith.domain.usecase.GetDueHadithsUseCase
import com.mutqan.hadith.domain.usecase.GetLayerStatusesUseCase
import com.mutqan.hadith.domain.usecase.GetNarratorChainHeatmapUseCase
import com.mutqan.hadith.domain.usecase.GetUnseenHadithsUseCase
import com.mutqan.hadith.domain.usecase.SubmitLinkDrillUseCase
import com.mutqan.hadith.domain.usecase.SubmitReviewUseCase
import com.mutqan.hadith.ui.common.UiState
import com.mutqan.hadith.ui.missinglink.MissingLinkRoute
import com.mutqan.hadith.ui.missinglink.MissingLinkViewModel
import com.mutqan.hadith.ui.review.ReviewMode
import com.mutqan.hadith.ui.review.ReviewRoute
import com.mutqan.hadith.ui.review.ReviewViewModel
import com.mutqan.hadith.ui.sanadbuilder.SanadBuilderRoute
import com.mutqan.hadith.ui.sanadbuilder.SanadBuilderViewModel
import com.mutqan.hadith.ui.theme.MutqanHadithTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/**
 * Smoke tests of the real screens (Compose under Robolectric) wired to real ViewModels over fakes:
 * they prove each screen renders its state and that a tap reaches the ViewModel and back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
// A tall screen keeps every node on screen: lazy lists compose only visible rows and taps outside the window are dropped.
@Config(sdk = [34], qualifiers = "+w411dp-h1600dp-xxhdpi")
class ScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val chain = listOf(narrator(1, "الحميدي"), narrator(2, "سفيان"), narrator(3, "يحيى"))
    private val distractors = (4L..9L).map { narrator(it, "راوي $it") }
    private val library = listOf(hadith(1, chain))

    private val scheduler = DualDecayScheduler()
    private val hadiths = FakeHadithRepository(library)
    private val reviews = FakeReviewRepository().also { hadiths.seenIds = { it.mastery.keys } }

    /** The library as the missing-narrator drill reads it: its distractors are the narrators of other hadiths of the same Companion. */
    private val linkHadiths = FakeHadithRepository(library + hadith(101, distractors + chain.last()))
        .also { r -> r.seenIds = { reviews.mastery.keys } }
    private val submitReview = SubmitReviewUseCase(hadiths, reviews, scheduler)
    private val drillAccess = CheckSanadDrillAccessUseCase(reviews, scheduler)

    /** The Sanad drills are for a hadith whose chain is open: hadith 1 is in study, with its Sanad tree opened. */
    private fun openTreeOfHadith1() {
        val now = 1_700_000_000_000L
        reviews.mastery[1] = MasteryRecordEntity(1, 20f, 2f, now - 86_400_000L, now - 5 * 86_400_000L, now - 86_400_000L, 4)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun theme_is_right_to_left_in_arabic() {
        var direction: LayoutDirection? = null
        compose.setContent { MutqanHadithTheme { direction = LocalLayoutDirection.current } }
        compose.waitForIdle()
        assertEquals(LayoutDirection.Rtl, direction)
    }

    private fun reviewViewModel(mode: ReviewMode) = ReviewViewModel(
        mode, null,
        GetDueHadithsUseCase(hadiths, reviews, scheduler),
        GetUnseenHadithsUseCase(hadiths),
        hadiths,
        submitReview,
        GetNarratorChainHeatmapUseCase(hadiths, reviews),
        GetLayerStatusesUseCase(reviews, scheduler),
    )

    @Test
    fun new_hadith_starts_with_the_matn_shown_and_is_rated_on_the_matn_alone() {
        val viewModel = reviewViewModel(ReviewMode.NEW)
        var closed = false
        compose.setContent { MutqanHadithTheme { ReviewRoute(viewModel, ReviewMode.NEW, onClose = { closed = true }) } }

        // A hadith never seen is learned first: its text is shown straight away, and nothing is graded while it is.
        compose.onNodeWithText("متن 1").assertExists()
        compose.onNodeWithText("استحضر المتن من ذاكرتك، ثم اضغط لكشفه").assertDoesNotExist()
        compose.onAllNodesWithText("جيد").assertCountEquals(0)
        // Once learned it is hidden for a real attempt, and graded only after that.
        compose.onNodeWithText("حفظته، اختبرني").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("متن 1").assertDoesNotExist()
        compose.onNodeWithText("استحضر المتن من ذاكرتك، ثم اضغط لكشفه").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("متن 1").assertExists()
        // Layer 1: the matn alone is graded, and the chain stays behind its lock.
        compose.onAllNodesWithText("جيد").assertCountEquals(1)
        compose.onAllNodesWithText("جيد")[0].assertIsEnabled()
        compose.onNodeWithText("إنهاء").assertIsNotEnabled()
        compose.onNodeWithText("اضغط لكشف السند").assertDoesNotExist()
        compose.onNodeWithText("أتقن المتن لفتح السند").assertExists()
        compose.onAllNodesWithText("الحميدي").assertCountEquals(0)
        compose.onNodeWithText("صحة السند").assertDoesNotExist()

        compose.onAllNodesWithText("جيد")[0].performClick()
        compose.onNodeWithText("إنهاء").assertIsEnabled().performClick()
        compose.waitForIdle()

        assertTrue(1L in reviews.mastery)
        assertEquals(0f, reviews.mastery.getValue(1L).sanadStability, 0f)
        compose.onNodeWithText("أحسنت!").assertExists()
        compose.onNodeWithText("العودة إلى الرئيسية").performClick()
        assertTrue(closed)
    }

    @Test
    fun due_hadith_hides_the_matn_until_the_user_has_tried_to_recall_it() {
        reviews.mastery[1] = MasteryRecordEntity(
            hadithId = 1,
            matnStability = 2f,
            sanadStability = 2f,
            matnLastReviewedAt = 0L,
            sanadLastReviewedAt = 0L,
            nextReviewDue = 0L,
            repetitionCount = 1,
        )
        val viewModel = reviewViewModel(ReviewMode.DUE)
        compose.setContent { MutqanHadithTheme { ReviewRoute(viewModel, ReviewMode.DUE, onClose = {}) } }

        compose.onNodeWithText("استحضر المتن من ذاكرتك، ثم اضغط لكشفه").assertExists()
        compose.onNodeWithText("متن 1").assertDoesNotExist()
        // Nothing to rate before the reveal: one button, no rating row (P1-5).
        compose.onNodeWithText("جيد").assertDoesNotExist()
        compose.onNodeWithText("اكشف المتن").assertExists()

        compose.onNodeWithText("استحضر المتن من ذاكرتك، ثم اضغط لكشفه").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("متن 1").assertExists()
        compose.onAllNodesWithText("جيد")[0].assertIsEnabled()
    }

    @Test
    fun sanad_builder_accepts_the_chain_in_order_and_submits_it() {
        openTreeOfHadith1()
        val viewModel = SanadBuilderViewModel(1, hadiths, submitReview, drillAccess, Random(7))
        compose.setContent { MutqanHadithTheme { SanadBuilderRoute(viewModel, onClose = {}) } }

        compose.onNodeWithText("تسليم السند").assertIsNotEnabled()
        chain.forEach { compose.onNodeWithText(it.primaryName).performClick() }
        compose.waitForIdle()

        compose.onNodeWithText("تسليم السند").assertIsEnabled().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("سند متقن!").assertExists()
        assertTrue(1L in reviews.mastery)
    }

    @Test
    fun sanad_builder_lets_a_wrong_placement_be_taken_back() {
        openTreeOfHadith1()
        val viewModel = SanadBuilderViewModel(1, hadiths, submitReview, drillAccess, Random(7))
        compose.setContent { MutqanHadithTheme { SanadBuilderRoute(viewModel, onClose = {}) } }

        // The wrong narrator goes first on purpose: the second link (سفيان) into the first slot.
        compose.onNodeWithText("سفيان").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("موضع خاطئ — اضغط لإعادته").assertExists()

        compose.onNodeWithText("سفيان").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("موضع خاطئ — اضغط لإعادته").assertDoesNotExist()
    }

    @Test
    fun missing_link_marks_the_hidden_narrator_and_reports_the_answer() {
        openTreeOfHadith1()
        val viewModel = MissingLinkViewModel(1, linkHadiths, SubmitLinkDrillUseCase(linkHadiths, reviews, scheduler), drillAccess, Random(3))
        compose.setContent { MutqanHadithTheme { MissingLinkRoute(viewModel, onClose = {}) } }

        compose.onNodeWithText("[ ؟ ]").assertExists()
        compose.onNodeWithText("السؤال التالي").assertDoesNotExist()

        val answer = (viewModel.state.value as UiState.Success).data.round.answer.name
        compose.onNodeWithText(answer).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("إجابة صحيحة، أحسنت").assertExists()
        compose.onNodeWithText("[ ؟ ]").assertDoesNotExist()
        compose.onNodeWithText("السؤال التالي").assertIsEnabled().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("[ ؟ ]").assertExists()
    }
}
