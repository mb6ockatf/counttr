package dev.counttr.history

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.counttr.domain.Exercise
import dev.counttr.domain.Rating
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class HistoryRepositoryTest {
    private val databaseName = "history-test-${UUID.randomUUID()}.db"
    private lateinit var context: Context
    private lateinit var database: HistoryDatabase
    private lateinit var repository: HistoryRepository

    private val square = Exercise("squares", "37²", "1369", "37 × 37", 1000, 5, tableBase = 37)

    private fun openDatabase() {
        database = Room.databaseBuilder(context, HistoryDatabase::class.java, databaseName).build()
        repository = HistoryRepository(database)
    }

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        openDatabase()
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    private fun recall(ordinal: Int) = AttemptInput(
        sessionId = "practice-A", ordinal = ordinal, mode = "practice", exercise = square,
        input = "1369", correct = true, elapsedMs = 5000, rangeStart = 30, rangeEnd = 40,
    )

    @Test
    fun concurrentReplaysScoreOnceAndSurviveReopening() = runBlocking {
        withTimeout(20_000) {
            val input = recall(0)
            val start = CompletableDeferred<Unit>()
            val submissions = List(4) {
                async(Dispatchers.Default) {
                    start.await()
                    repository.record(input)
                }
            }
            start.complete(Unit)
            val expected = RecordedAttempt(Rating.INITIAL, Rating.next(Rating.INITIAL, square, true, 5000), true)
            assertEquals(listOf(expected), submissions.awaitAll().distinct())
            assertEquals(1, repository.progress.first().answers)
            assertFalse(repository.sets.first().single().finished)
            val next = repository.record(recall(1), completeSession = true)
            assertEquals(expected.ratingAfter, next.ratingBefore)
            database.close()
            openDatabase()

            assertEquals(expected, repository.record(input))
            assertEquals(next, repository.record(recall(1), completeSession = true))
            val progress = repository.progress.first()
            assertEquals(2, progress.answers)
            assertEquals(2, progress.totalCorrect)
            assertEquals(next.ratingAfter, progress.rating)
            assertEquals(setOf(37), progress.tableMastery["squares"])
            assertTrue(repository.sets.first().single().finished)
        }
    }

    @Test
    fun missedAndSlowRecallRequireTwoFreshFastAnswers() = runBlocking {
        withTimeout(20_000) {
            repository.record(recall(0))
            assertEquals(setOf(37), repository.progress.first().tableNeedsPractice["squares"])
            repository.record(recall(1))
            assertEquals(setOf(37), repository.progress.first().tableMastery["squares"])
            repository.record(recall(2).copy(elapsedMs = 5001))
            assertTrue(repository.progress.first().tableMastery["squares"].isNullOrEmpty())
            repository.record(recall(3))
            assertEquals(setOf(37), repository.progress.first().tableNeedsPractice["squares"])
            val timeout = repository.record(recall(4).copy(input = "", correct = false, elapsedMs = 7000))
            assertTrue(timeout.ratingAfter < timeout.ratingBefore)
            val afterTimeout = repository.progress.first()
            assertEquals(5, afterTimeout.answers)
            assertEquals(4, afterTimeout.totalCorrect)
            assertEquals(5000.25, afterTimeout.avgCorrectMsByLesson.getValue("squares"), 0.0)
            assertEquals(timeout.ratingBefore, afterTimeout.peakRating)
            assertEquals(timeout.ratingAfter, afterTimeout.rating)
            repository.record(recall(5))
            assertTrue(repository.progress.first().tableMastery["squares"].isNullOrEmpty())
            repository.record(recall(6))
            assertEquals(setOf(37), repository.progress.first().tableMastery["squares"])
        }
    }

    @Test
    fun mixedSetSummaryCombinesLessonsAndExcludesTimeoutsFromCorrectSpeed() = runBlocking {
        withTimeout(20_000) {
            val first = recall(0).copy(mode = "benchmark", rangeStart = null, rangeEnd = null)
            repository.record(first)
            val estimate = Exercise("square-estimate", "Square root of 145", "12.04", "", 1000, 15,
                referenceValue = kotlin.math.sqrt(145.0))
            val last = repository.record(first.copy(ordinal = 1, exercise = estimate, input = "12.04", elapsedMs = 3000))
            val end = repository.record(first.copy(ordinal = 2, input = "", correct = false, elapsedMs = 20_000),
                completeSession = true)
            repository.finish(first.sessionId)
            val set = repository.sets.first().single()
            assertTrue(set.finished)
            assertEquals("", set.lessonId)
            assertEquals(3, set.attempts)
            assertEquals(2, set.correct)
            assertEquals(28_000L, set.elapsedMs)
            assertEquals(4000.0, requireNotNull(set.avgCorrectMs), 0.0)
            val reference = kotlin.math.sqrt(145.0)
            assertEquals(kotlin.math.abs(12.04 - reference) / reference, requireNotNull(set.avgRelativeError), 1e-10)
            assertEquals(last.ratingAfter, end.ratingBefore)
            assertEquals(end.ratingAfter - Rating.INITIAL, set.ratingChange)
        }
    }
}
