package dev.counttr.domain

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.pow
import kotlin.math.roundToInt

data class Exercise(
    val lessonId: String,
    val prompt: String,
    val answer: String,
    val explanation: String,
    val difficulty: Int,
    val targetSeconds: Int,
    val tableBase: Int? = null,
    val tolerance: String? = null,
    val referenceValue: Double? = null,
    val requiresDecimal: Boolean = false,
) {
    fun accepts(input: String): Boolean {
        if (requiresDecimal && '/' in input) return false
        val submitted = NumericInput.parse(input) ?: return false
        val expected = if (tolerance != null && referenceValue != null) {
            Ratio(BigDecimal.valueOf(referenceValue), BigDecimal.ONE)
        } else {
            requireNotNull(NumericInput.parse(answer))
        }
        val errorNumerator = (submitted.numerator * expected.denominator -
            expected.numerator * submitted.denominator).abs()
        val allowance = tolerance?.let(::BigDecimal) ?: BigDecimal.ZERO
        return errorNumerator <= allowance * submitted.denominator * expected.denominator
    }
}

internal data class Ratio(val numerator: BigDecimal, val denominator: BigDecimal)

object NumericInput {
    private val decimal = Regex("""[+-]?(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)""")

    internal fun parse(input: String): Ratio? {
        if (input.length > 80) return null
        val parts = input.trim().replace('−', '-').split('/', limit = 3)
        if (parts.size > 2 || parts.any { !decimal.matches(it) }) return null
        val numerator = parts[0].toBigDecimal()
        val denominator = parts.getOrNull(1)?.toBigDecimal() ?: BigDecimal.ONE
        return when (denominator.signum()) {
            0 -> null
            -1 -> Ratio(-numerator, -denominator)
            else -> Ratio(numerator, denominator)
        }
    }

    fun isValid(input: String): Boolean = parse(input) != null

    fun value(input: String): Double? = parse(input)?.let {
        it.numerator.divide(it.denominator, MathContext.DECIMAL64).toDouble()
    }
}

object Rating {
    const val INITIAL = 1000

    fun next(
        current: Int,
        exercise: Exercise,
        correct: Boolean,
        elapsedMillis: Long,
        typicalMillis: Long? = null,
    ): Int {
        val expected = 1.0 / (1.0 + 10.0.pow((exercise.difficulty.toDouble() - current) / 400.0))
        if (!correct) return current - (20 + 20 * expected).roundToInt()

        val target = exercise.targetSeconds.coerceAtLeast(1) * 1000.0
        val baseline = typicalMillis?.takeIf { it > 0 }?.toDouble()?.coerceIn(target / 3, target * 3) ?: target
        val reward = (20 * (1 - expected)).roundToInt().coerceAtLeast(1)
        val overrun = (elapsedMillis / baseline - 1).coerceIn(0.0, 1.0)
        val change = (reward - (reward + 8) * overrun).roundToInt()
        return current + if (change == 0) -1 else change
    }
}
