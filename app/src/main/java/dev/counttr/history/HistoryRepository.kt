package dev.counttr.history

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import dev.counttr.domain.Exercise
import dev.counttr.domain.NumericInput
import dev.counttr.domain.Rating
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

data class TrainingProgress(
    val rating: Int = Rating.INITIAL,
    val peakRating: Int = Rating.INITIAL,
    val answers: Int = 0,
    val totalCorrect: Int = 0,
    val correctByLesson: Map<String, Int> = emptyMap(),
    val attemptedByLesson: Map<String, Int> = emptyMap(),
    val tableMastery: Map<String, Set<Int>> = emptyMap(),
    val tableNeedsPractice: Map<String, Set<Int>> = emptyMap(),
    val avgCorrectMsByLesson: Map<String, Double> = emptyMap(),
)

data class AttemptInput(
    val sessionId: String,
    val ordinal: Int,
    val mode: String,
    val exercise: Exercise,
    val input: String,
    val correct: Boolean,
    val elapsedMs: Long,
    val rangeStart: Int? = null,
    val rangeEnd: Int? = null,
)

data class RecordedAttempt(val ratingBefore: Int, val ratingAfter: Int, val correct: Boolean)

class HistoryRepository internal constructor(private val database: HistoryDatabase) {
    private val dao = database.historyDao()

    val progress: Flow<TrainingProgress> = combine(
        dao.ratingTotals(), dao.lessonTotals(), dao.recallHistory(),
    ) { rating, totals, recall ->
        val (mastered, learning) = recall.partition { it.fastStreak >= 2 }
        TrainingProgress(
            rating = rating.rating ?: Rating.INITIAL,
            peakRating = maxOf(rating.peak ?: Rating.INITIAL, Rating.INITIAL),
            answers = totals.sumOf { it.attempts },
            totalCorrect = totals.sumOf { it.correct },
            correctByLesson = totals.associate { it.lessonId to it.correct },
            attemptedByLesson = totals.associate { it.lessonId to it.attempts },
            avgCorrectMsByLesson = totals.mapNotNull { lesson ->
                lesson.avgCorrectMs?.let { lesson.lessonId to it }
            }.toMap(),
            tableMastery = mastered.basesByLesson(),
            tableNeedsPractice = learning.basesByLesson(),
        )
    }.distinctUntilChanged()

    internal val sets = dao.summaries().distinctUntilChanged()

    suspend fun record(attempt: AttemptInput, completeSession: Boolean = false): RecordedAttempt =
        database.withTransaction {
            val existing = dao.attempt(attempt.sessionId, attempt.ordinal)
            if (existing != null) {
                if (completeSession) dao.finish(attempt.sessionId)
                return@withTransaction existing.result()
            }

            val exercise = attempt.exercise
            val lesson = if (attempt.mode == "benchmark" || attempt.mode == "mixed") "" else exercise.lessonId
            val session = dao.session(attempt.sessionId)
            if (session == null) {
                dao.insertSession(SetRow(attempt.sessionId, attempt.mode, lesson, attempt.rangeStart, attempt.rangeEnd))
            } else {
                check(!session.finished && session.mode == attempt.mode && session.lessonId == lesson &&
                    session.rangeStart == attempt.rangeStart && session.rangeEnd == attempt.rangeEnd)
            }

            val elapsed = attempt.elapsedMs.coerceAtLeast(0L)
            val before = dao.currentRating() ?: Rating.INITIAL
            val after = Rating.next(before, exercise, attempt.correct, elapsed)
            val error = exercise.referenceValue?.takeIf { it != 0.0 }?.let { reference ->
                NumericInput.value(attempt.input)?.let { abs((it - reference) / reference) }
            }?.takeIf { it.isFinite() }
            val row = AttemptRow(
                sessionId = attempt.sessionId, ordinal = attempt.ordinal, lessonId = exercise.lessonId,
                prompt = exercise.prompt, expected = exercise.answer, input = attempt.input,
                correct = attempt.correct, elapsedMs = elapsed, relativeError = error,
                ratingBefore = before, ratingAfter = after, createdAt = System.currentTimeMillis(),
            )
            dao.insertAttempt(row)
            exercise.tableBase?.let { base ->
                val fast = attempt.correct && elapsed <= exercise.targetSeconds * 1000L
                val streak = if (fast) (dao.recall(exercise.lessonId, base)?.fastStreak ?: 0) + 1 else 0
                dao.saveRecall(RecallRow(exercise.lessonId, base, streak.coerceAtMost(2)))
            }
            if (completeSession) dao.finish(attempt.sessionId)
            row.result()
        }

    suspend fun finish(sessionId: String) = dao.finish(sessionId)

    companion object {
        @Volatile private var instance: HistoryRepository? = null

        fun open(context: Context): HistoryRepository = instance ?: synchronized(this) {
            instance ?: HistoryRepository(
                Room.databaseBuilder(context.applicationContext, HistoryDatabase::class.java, "counttr.db").build()
            ).also { instance = it }
        }
    }
}

private fun AttemptRow.result() = RecordedAttempt(ratingBefore, ratingAfter, correct)

private fun List<RecallRow>.basesByLesson(): Map<String, Set<Int>> =
    groupBy { it.lessonId }.mapValues { (_, entries) -> entries.mapTo(mutableSetOf()) { it.base } }
