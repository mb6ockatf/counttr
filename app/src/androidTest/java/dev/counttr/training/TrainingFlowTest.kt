package dev.counttr.training

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.counttr.MainActivity
import dev.counttr.history.HistoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrainingFlowTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    private fun awaitText(value: String, substring: Boolean = false) {
        app.waitUntil(20_000) {
            app.onAllNodesWithText(value, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun keypadRoundSurvivesRecreationAndProducesProgressPlots() {
        val history = HistoryRepository.open(app.activity)
        val before = runBlocking { withTimeout(20_000) { history.progress.first() } }
        app.onNodeWithText("Browse course").performScrollTo().performClick()
        app.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Square recall"))
        app.onNodeWithText("Square recall").performClick()
        app.onNodeWithText("Worked example").assertExists()
        app.onNodeWithText("More practice").performScrollTo().performClick()
        awaitText("Start drill")
        app.onNodeWithText("Square recall").assertExists()
        app.onNode(hasSetTextAction() and hasText("From")).performScrollTo().performTextReplacement("2")
        app.onNode(hasSetTextAction() and hasText("Through")).performScrollTo().performTextReplacement("2")
        app.onNodeWithText("Start drill").performScrollTo().performClick()

        repeat(10) { index ->
            awaitText("2²")
            app.onNodeWithText("Enter").assertIsNotEnabled()
            app.onNodeWithContentDescription("4").performScrollTo().performClick()
            if (index == 0) {
                app.activityRule.scenario.recreate()
                awaitText("2²")
            }
            app.onNodeWithText("Enter").assertIsEnabled().performScrollTo().performClick()
            awaitText("Correct")
            app.onNodeWithText(if (index == 9) "See results" else "Next problem")
                .performScrollTo().performClick()
        }
        awaitText("Round complete")
        app.onNodeWithText("10 / 10").assertExists()
        app.onNodeWithText("‹  Drills").performClick()
        app.onNodeWithText("Progress").performClick()

        val after = runBlocking { withTimeout(20_000) { history.progress.first() } }
        assertEquals(before.answers + 10, after.answers)
        assertEquals(before.totalCorrect + 10, after.totalCorrect)
        awaitText("Peak ${after.peakRating}  ·  ${after.answers} answers")
        app.onAllNodesWithText(after.rating.toString()).onFirst().assertExists()
        app.onNodeWithText("Rating history").assertExists()
        app.onNode(hasText("▾", substring = true) and hasClickAction()).performScrollTo().performClick()
        app.onNodeWithText("Square recall · 10 answers · 2–2").performClick()
        app.onNodeWithText("Personal best").performScrollTo().assertIsDisplayed()
        app.onNodeWithText("Average time per correct answer").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun timedAllTopicsRoundOffersOptionalClockBonusAndCanBeEnded() {
        app.onNodeWithText("Drills").performClick()
        app.onNodeWithText("All topics").assertExists()
        app.onNodeWithText("1 min").performClick()
        val bonus = app.onNodeWithText("Add 5 seconds per correct answer")
        bonus.assertIsOff().performClick().assertIsOn()
        app.onNodeWithText("Start drill").performScrollTo().performClick()
        awaitText("Timed course mix")
        app.onNodeWithContentDescription("Fraction bar").assertExists()
        app.onNodeWithContentDescription("Backspace").assertExists()
        app.onNodeWithText("End").performScrollTo().performClick()
        app.onNodeWithText("End round").performClick()
        awaitText("Start drill")
        app.onNodeWithText("Add 5 seconds per correct answer").assertIsOn()
    }

    @Test
    fun paletteSelectionSurvivesActivityRecreation() {
        val preferences = app.activity.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        val original = preferences.getString("palette", null)
        val target = if (original == "Night") "Sunlight" else "Night"
        try {
            app.onNodeWithText("Appearance").performClick()
            app.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(target))
            app.onNodeWithText(target).performClick().assertIsSelected()
            app.activityRule.scenario.recreate()
            awaitText(target)
            app.onNodeWithText(target).assertIsSelected()
            assertEquals(target, preferences.getString("palette", null))
        } finally {
            preferences.edit().putString("palette", original).commit()
        }
    }
}
