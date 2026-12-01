package dev.counttr.training

import dev.counttr.domain.Curriculum
import dev.counttr.history.TrainingProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecommendationTest {
    private val lessons = Curriculum.lessons.take(2)
    private val quick = lessons.first()
    private val harder = lessons.last()
    private val history = TrainingProgress(
        attemptedByLesson = mapOf(quick.id to 10, harder.id to 5),
        correctByLesson = mapOf(quick.id to 10, harder.id to 5),
        avgCorrectMsByLesson = lessons.associate { it.id to it.targetSeconds * 1000.0 },
    )

    @Test
    fun targetsAccurateButSlowWorkAndRemovesItWhenOnPace() {
        assertNull(history.revisitLesson(lessons))
        val slower = history.copy(avgCorrectMsByLesson = history.avgCorrectMsByLesson +
            (harder.id to harder.targetSeconds * 2000.0))
        assertEquals(harder, slower.revisitLesson(lessons))
        assertNull(slower.copy(attemptedByLesson = mapOf(harder.id to 2),
            correctByLesson = mapOf(harder.id to 2)).revisitLesson(lessons))
    }

    @Test
    fun repeatedMistakesOutrankASmallDelay() {
        val mixed = history.copy(
            correctByLesson = mapOf(quick.id to 4, harder.id to 5),
            avgCorrectMsByLesson = mapOf(quick.id to 1000.0, harder.id to harder.targetSeconds * 1100.0),
        )
        assertEquals(quick, mixed.revisitLesson(lessons))
    }
}
