package dev.counttr.training

import dev.counttr.domain.Curriculum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrillTest {
    private fun round(mode: DrillMode = DrillMode.Practice) = Drill(
        mode, "squares", lower = 1, upper = 10, mastered = listOf(4, 7),
        needsPractice = listOf(3), seed = 74L, started = 1_000L,
    )

    @Test fun tableDeckIncludesEveryBaseAndPrioritizesWeakRecall() {
        val drill = round()
        val bases = (0 until 10).map { drill.copy(answered = it).exercise().tableBase }
        assertEquals((1..10).toSet(), bases.toSet())
        assertEquals(3, bases.first())
        assertEquals(setOf(4, 7), bases.takeLast(2).toSet())
    }

    @Test fun mixedDrillsIncludeAdvancedTopicsAndKeepStableProblemOrdering() {
        val mixed = round(DrillMode.Mixed)
        val topics = (0 until practiceLength).map { mixed.copy(answered = it).exercise().lessonId }
        assertEquals(10, topics.distinct().size)
        assertTrue(topics.any { it in Curriculum.lessons.takeLast(4).map { lesson -> lesson.id } })
        val benchmark = round(DrillMode.Benchmark)
        assertEquals(Curriculum.benchmarkLessons.map { it.id }, Curriculum.benchmarkLessons.indices.map {
            benchmark.copy(answered = it).exercise().lessonId
        })
        assertEquals(mixed.copy(answered = 4).exercise(), mixed.copy(answered = 4).exercise())
    }

    @Test fun timeoutRecordsOneMissAndDoesNotChargeAnUnreasonablyShortFinalItem() {
        val sprint = round(DrillMode.Sprint)
        val expired = sprint.expire(sprint.deadline, sprint.exercise())
        assertTrue(expired.pending!!.timeout)
        assertEquals(expired, expired.expire(sprint.deadline, sprint.exercise()))
        val finished = expired.recordResult(sprint.exercise(), right = false, delta = -8, now = sprint.deadline)
        assertTrue(finished.complete && finished.finishing)
        assertEquals(1, finished.answered)
        assertEquals(-8, finished.ratingChange)
        val finalPrompt = sprint.copy(answered = 5, shown = sprint.deadline - 50)
        val end = finalPrompt.expire(sprint.deadline, finalPrompt.exercise())
        assertNull(end.pending)
        assertTrue(end.complete && end.finishing)
        assertEquals(5, end.answered)
    }

    @Test fun optionalClockBonusSurvivesALateDatabaseWriteAndOnlyRewardsCorrectAnswers() {
        val drill = round(DrillMode.AllTimed).copy(durationSeconds = 180, bonusSeconds = 5)
        val item = drill.exercise()
        val submitted = drill.copy(pending = Submission(item.answer, 8_000, false))
        val right = submitted.recordResult(item, true, 3, drill.deadline + 400)
        assertEquals(drill.deadline + 5_000, right.deadline)
        assertEquals(3, right.ratingChange)
        assertFalse(right.finishing)
        val wrong = submitted.recordResult(item, false, -10, drill.deadline + 400)
        assertEquals(drill.deadline, wrong.deadline)
        assertTrue(wrong.finishing)
        val disabled = submitted.copy(bonusSeconds = 0).recordResult(item, true, 3, drill.deadline + 400)
        assertEquals(drill.deadline, disabled.deadline)
        assertTrue(disabled.finishing)
    }

    @Test fun allTopicsTimedSamplesTheWholeCourseAcrossRepeatedBlocks() {
        val drill = round(DrillMode.AllTimed).copy(durationSeconds = 60)
        assertTrue(drill.allTopics && drill.timed)
        val study = Curriculum.lessons
        repeat(3) { block ->
            val levels = (0 until practiceLength).map { item ->
                study.indexOfFirst { it.id == drill.copy(answered = block * practiceLength + item).exercise().lessonId }
            }
            assertEquals(10, levels.toSet().size)
            assertTrue(levels.any { it in 0..2 })
            assertTrue(levels.any { it >= study.size - 3 })
        }
        assertFalse(round(DrillMode.Sprint).allTopics)
    }

    @Test fun practiceFeedbackKeepsTheAnsweredProblemAndItsTime() {
        val drill = round()
        val exercise = drill.exercise()
        val submitted = drill.copy(pending = Submission(exercise.answer, 1_200L, false))
        val feedback = submitted.recordResult(exercise, true, 9, 2_200L)
        assertEquals(exercise, feedback.exercise())
        assertEquals(exercise.answer, feedback.input)
        assertEquals(1_200L, feedback.elapsedTotal)
        assertEquals(feedback, feedback.key("9"))
        val next = feedback.advance(3_200L)
        assertFalse(next.showFeedback)
        assertEquals(3_200L, next.shown)
        assertEquals(1, next.correct)
        assertTrue(feedback.copy(answered = 10).advance(4_000L).complete)
    }

    @Test fun keypadSupportsDecimalsFractionsAndSignEdits() {
        val fraction = listOf("1", "/", "4", "±").fold(round()) { draft, key -> draft.key(key) }
        assertEquals("-1/4", fraction.input)
        assertEquals("-1/4", fraction.key("/").input)
        assertEquals("-1/", fraction.key("⌫").input)
        val decimal = listOf(".", "2", "5", "±", "±").fold(round()) { draft, key -> draft.key(key) }
        assertEquals(".25", decimal.input)
        assertEquals(".25", decimal.key(".").input)
    }
}
