package app.learnmate.ui.home

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.learnmate.data.api.TestRowDto
import app.learnmate.data.api.TodayDto
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class ParentHomeScreenTest {
    @get:Rule val compose = createComposeRule()

    private var starts = 0
    private var settings = 0
    private var allResults = 0
    private var retries = 0

    private fun show(state: ParentHomeUiState) {
        compose.setContent {
            LearnmateTheme {
                ParentHomeScreen(state, false, NOW, {}, { settings++ }, { starts++ }, { allResults++ }, { retries++ })
            }
        }
    }

    private fun loaded(
        today: TodayDto = TodayDto("none"),
        exam: Boolean = true,
    ) = ParentHomeUiState(loading = false, home = sampleHome(today).let { if (exam) it else it.copy(nextExam = null) })

    @Test
    fun startTodaysSessionCallsOnStart() {
        show(loaded())
        compose.onNodeWithText("Start today's session").performClick()
        assertEquals(1, starts)
    }

    @Test
    fun doneTodayShowsChipAndSecondaryButton() {
        show(loaded(TodayDto("done", 80, "B")))
        compose.onNodeWithText("Done, 80% B").assertIsDisplayed()
        compose.onNodeWithText("Start another session").assertIsDisplayed()
        compose.onNodeWithText("Start today's session").assertDoesNotExist()
    }

    private fun assertTodayNamesNoTopic() {
        val inToday = hasAnyAncestor(hasTestTag("today"))
        listOf("Fractions", "Science and Maths", "Photosynthesis").forEach {
            compose.onAllNodes(inToday and hasText(it, substring = true)).assertCountEquals(0)
        }
    }

    @Test
    fun todayCardNamesNoTopicWhenNone() {
        show(loaded())
        compose.onNodeWithTag("today").assertIsDisplayed()
        assertTodayNamesNoTopic()
    }

    @Test
    fun todayCardNamesNoTopicWhenDone() {
        show(loaded(TodayDto("done", 80, "B")))
        assertTodayNamesNoTopic()
    }

    @Test
    fun missedRowShowsMissedNotZero() {
        show(loaded())
        compose.onNodeWithText("Missed").performScrollTo().assertIsDisplayed()
        val zeroPct = Regex("(^|[^0-9])0%")
        compose
            .onAllNodes(
                SemanticsMatcher("shows 0%") { n ->
                    n.config
                        .getOrNull(SemanticsProperties.Text)
                        .orEmpty()
                        .any { zeroPct.containsMatchIn(it.text) }
                },
            ).assertCountEquals(0)
    }

    @Test
    fun examCardShownWithExamAndEditOpensSettings() {
        show(loaded())
        compose.onNodeWithText("Exam soon").assertIsDisplayed()
        compose.onNodeWithText("Edit").performClick()
        assertEquals(1, settings)
    }

    @Test
    fun examCardAbsentWithoutExam() {
        show(loaded(exam = false))
        compose.onNodeWithText("Exam soon").assertDoesNotExist()
    }

    @Test
    fun allResultsCallsCallback() {
        show(loaded())
        compose.onNodeWithText("All results").performClick()
        assertEquals(1, allResults)
    }

    @Test
    fun fullListShowsEveryRowAndHidesAllResults() {
        val rows = List(8) { TestRowDto(it + 1L, "daily", "Topic $it", "2026-11-15T18:40:00", "done", 90, "A") }
        show(loaded().copy(allResults = rows))
        compose.onNodeWithText("Daily test · Topic 7").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Daily test", substring = true).assertCountEquals(8)
        compose.onNodeWithText("All results").assertDoesNotExist()
    }

    @Test
    fun loadingShowsSkeletonNoSpinner() {
        show(ParentHomeUiState())
        compose.onNodeWithTag("homeSkeleton").assertIsDisplayed()
        compose.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertCountEquals(0)
    }

    @Test
    fun resultsErrorShowsTryAgain() {
        show(ParentHomeUiState(loading = false, loadFailed = true))
        compose.onNodeWithText(RESULTS_ERROR).assertIsDisplayed()
        compose.onNodeWithText("Start today's session").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
    }
}
