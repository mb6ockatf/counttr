package dev.counttr.training

import android.os.SystemClock
import dev.counttr.domain.Curriculum
import dev.counttr.domain.Exercise
import dev.counttr.domain.Trainer
import java.io.Serializable
import java.util.UUID
import kotlin.random.Random

internal val tableLessons = setOf("squares", "square-roots", "cubes", "cube-roots")
internal const val practiceLength = 10
internal const val lessonGoal = 5
private val partialAnswer = Regex("-?[0-9]*([.][0-9]*)?(/[0-9]*)?")

internal enum class DrillMode(val label: String, val storageName: String, val seconds: Int) {
    Practice("Topic drill", "practice", 0),
    Sprint("Timed sprint", "sprint", 60),
    Benchmark("Mixed benchmark", "benchmark", 180),
    Mixed("Full-course mix", "mixed", 0),
    AllTimed("Timed course mix", "all-timed", 60)
}

internal data class Submission(val input: String, val elapsedMs: Long, val timeout: Boolean) : Serializable

internal data class Miss(val prompt: String, val input: String, val answer: String, val explanation: String) : Serializable

internal data class Drill(
    val mode: DrillMode,
    val lessonId: String,
    val lower: Int,
    val upper: Int,
    val mastered: List<Int>,
    val needsPractice: List<Int>,
    val sessionId: String = UUID.randomUUID().toString(),
    val seed: Long = Random.nextLong(),
    val started: Long = SystemClock.elapsedRealtime(),
    val shown: Long = started,
    val answered: Int = 0,
    val correct: Int = 0,
    val ratingChange: Int = 0,
    val elapsedTotal: Long = 0,
    val input: String = "",
    val pending: Submission? = null,
    val showFeedback: Boolean = false,
    val previousCorrect: Boolean = false,
    val previousChange: Int = 0,
    val misses: List<Miss> = emptyList(),
    val finishing: Boolean = false,
    val complete: Boolean = false,
    val finished: Boolean = false,
    val durationSeconds: Int = mode.seconds,
    val bonusSeconds: Int = 0,
) : Serializable {
    private companion object {
        private const val serialVersionUID = -5150574711116736090L
    }

    private fun readResolve(): Any = if (durationSeconds == 0 && mode.seconds > 0)
        copy(durationSeconds = mode.seconds) else this

    val timed: Boolean get() = durationSeconds > 0
    val allTopics: Boolean get() = mode == DrillMode.Mixed || mode == DrillMode.AllTimed || mode == DrillMode.Benchmark
    val clockSeconds: Long get() = durationSeconds + correct.toLong() * bonusSeconds
    val deadline: Long get() = started + clockSeconds * 1000L

    fun key(symbol: String): Drill {
        if (pending != null || showFeedback || finishing || finished) return this
        val next = when (symbol) {
            "⌫" -> input.dropLast(1)
            "±" -> if (input.startsWith("-")) input.drop(1) else "-$input"
            else -> input + symbol
        }
        return if (next.length <= 20 && partialAnswer.matches(next)) copy(input = next) else this
    }

    fun expired(now: Long): Boolean = timed && (now >= deadline || now < started)

    fun exercise(): Exercise {
        val index = if (showFeedback) answered - 1 else answered
        val random = Random(seed + index * 101L)
        if (mode == DrillMode.Benchmark) {
            val topics = Curriculum.benchmarkLessons
            return Trainer.generate(topics[index % topics.size].id, random)
        }
        if (mode == DrillMode.Mixed || mode == DrillMode.AllTimed) {
            val topics = Curriculum.lessons
            val bands = (0 until practiceLength).shuffled(Random(seed))
            val band = bands[index % practiceLength]
            val first = band * topics.size / practiceLength
            val last = (band + 1) * topics.size / practiceLength
            return Trainer.generate(topics[random.nextInt(first, last)].id, random)
        }
        if (lessonId !in tableLessons) return Trainer.generate(lessonId, random)
        val size = upper - lower + 1
        val cycle = index / size
        val deck = (lower..upper).shuffled(Random(seed + cycle))
        val ordered = if (cycle == 0) {
            val review = deck.filter { it in needsPractice }.take(3)
            review + deck.filter { it !in review }.sortedBy { it in mastered }
        } else deck
        val base = ordered[index % size]
        return Trainer.generate(lessonId, random, base..base)
    }

    fun expire(now: Long, exercise: Exercise): Drill {
        if (pending != null || finishing || finished) return this
        val elapsed = (minOf(now, deadline) - shown).coerceAtLeast(0)
        if (answered == 0 || elapsed >= exercise.targetSeconds * 1000L) {
            return copy(pending = Submission("", elapsed, timeout = true))
        }
        return copy(finishing = true, complete = true)
    }

    fun recordResult(exercise: Exercise, right: Boolean, delta: Int, now: Long): Drill {
        val submission = requireNotNull(pending)
        val mistake = if (right) misses else
            (misses + Miss(exercise.prompt, submission.input, exercise.answer, exercise.explanation)).takeLast(8)
        val updated = copy(
            answered = answered + 1, correct = correct + if (right) 1 else 0,
            ratingChange = ratingChange + delta, elapsedTotal = elapsedTotal + submission.elapsedMs,
            input = if (timed) "" else submission.input, pending = null, shown = now,
            showFeedback = !timed, previousCorrect = right, previousChange = delta,
            misses = mistake,
        )
        val end = timed && (updated.expired(now) || submission.timeout)
        return updated.copy(finishing = end, complete = end)
    }

    fun advance(now: Long = SystemClock.elapsedRealtime()): Drill = if (answered >= practiceLength)
        copy(showFeedback = false, finishing = true, complete = true)
    else copy(input = "", showFeedback = false, shown = now)
}

internal fun formatTime(seconds: Int): String =
    "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

internal fun signed(number: Int): String = if (number > 0) "+$number" else number.toString()
