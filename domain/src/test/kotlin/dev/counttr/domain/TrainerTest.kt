package dev.counttr.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class TrainerTest {
    @Test fun allLessonsGenerateReproducibleSolvablePrompts() {
        val lessons = Curriculum.lessons
        assertEquals(lessons.size, lessons.distinctBy { it.id }.size)
        assertTrue(Curriculum.benchmarkLessons.all { it in lessons })
        for (lesson in lessons) {
            val random = Random(643)
            val replay = Random(643)
            repeat(200) {
                val exercise = Trainer.generate(lesson.id, random)
                assertEquals(exercise, Trainer.generate(lesson.id, replay))
                assertEquals(lesson.id, exercise.lessonId)
                assertTrue("${lesson.id} / ${exercise.answer}", exercise.accepts(exercise.answer))
                assertFalse(exercise.accepts(""))
                assertTrue(exercise.prompt.isNotBlank() && exercise.explanation.isNotBlank())
            }
        }
    }

    @Test fun arithmeticAnswersAreExactAndFractionsAreInterchangeable() {
        val exercise = Exercise("fractions", "", "0.375", "", 1000, 10)
        for (input in listOf("3/8", "6/16", ".375", "0.3750", " 3/8 ")) {
            assertTrue(input, exercise.accepts(input))
        }
        assertFalse(exercise.accepts(".375000000000000000001"))
        assertTrue(exercise.copy(answer = "-0.125").accepts("−1/8"))
        for (input in listOf("", "-", "/", "1/0", "1/0.0", ".", "3/8/1", "NaN", "3e9", "1 2", "2+1", "7".repeat(1000))) {
            assertFalse(input, NumericInput.isValid(input))
        }
    }

    @Test fun explicitTolerancesIncludeBothBoundariesAndEquivalentFractions() {
        val exercise = Exercise("estimate", "", "5.5", "", 1200, 15, tolerance = "0.1")
        for (input in listOf("5.4", "5.50", "28/5")) assertTrue(input, exercise.accepts(input))
        for (input in listOf("5.3999999", "5.600001")) assertFalse(input, exercise.accepts(input))
        val roundedDisplay = exercise.copy(referenceValue = 5.504, tolerance = "0.01")
        assertTrue(roundedDisplay.accepts("5.514"))
        assertFalse(roundedDisplay.accepts("5.492"))
    }

    @Test fun decimalConversionRequiresConvertingTheDisplayedFraction() {
        val exercise = Trainer.generate("fractions", Random(5))
        val displayed = Regex("[0-9]+/[0-9]+").find(exercise.prompt)!!.value
        assertFalse(exercise.accepts(displayed))
        assertTrue(exercise.accepts(exercise.answer))
    }

    @Test fun allFourTableDirectionsCoverAllHundredBases() {
        for (base in 1..100) {
            for ((id, expected) in mapOf(
                "squares" to base * base, "square-roots" to base,
                "cubes" to base * base * base, "cube-roots" to base
            )) {
                val exercise = Trainer.generate(id, Random(base), base..base)
                assertEquals(base, exercise.tableBase)
                assertEquals(expected.toString(), exercise.answer)
            }
        }
        for (range in listOf(0..1, 100..101, 9..8)) {
            assertFails { Trainer.generate("squares", tableRange = range) }
        }
    }

    @Test fun midpointProductsAndSquareRootRoundingHaveIndependentOracles() {
        val random = Random(10)
        repeat(400) {
            val product = Trainer.generate("midpoint-products", random)
            val (left, right) = product.prompt.split(" × ").map(String::toInt)
            assertEquals(left * right, product.answer.toInt())
            val root = Trainer.generate("approximate-roots", random)
            val radicand = Regex("√([0-9]+)").find(root.prompt)!!.groupValues[1].toDouble()
            assertTrue(abs(root.answer.toDouble() - sqrt(radicand)) <= 0.005)
        }
    }

    @Test fun basicOperationsMatchTheirDisplayedExpressions() {
        val random = Random(52)
        val operators = mapOf<String, (BigDecimal, BigDecimal) -> BigDecimal>(
            "compensation" to BigDecimal::add,
            "signed-gaps" to BigDecimal::subtract,
            "double-half" to BigDecimal::multiply,
            "division" to BigDecimal::divide,
            "decimals" to BigDecimal::multiply,
            "cross-products" to BigDecimal::multiply,
            "large-products" to BigDecimal::multiply,
            "block-products" to BigDecimal::multiply,
        )
        for ((id, operation) in operators) {
            repeat(200) {
                val exercise = Trainer.generate(id, random)
                val (left, right) = exercise.prompt.split(Regex(" [×÷+−] ")).map(String::toBigDecimal)
                assertTrue(exercise.accepts(operation(left, right).toPlainString()))
            }
        }
    }

    @Test fun approximationsRewardTheTaughtMethodAndRequireStatedPrecision() {
        val random = Random(84)
        repeat(200) {
            val cube = Trainer.generate("cube-estimates", random)
            val number = Regex("∛([0-9]+)").find(cube.prompt)!!.groupValues[1].toDouble()
            val base = Math.rint(Math.cbrt(number))
            val estimate = base + (number - base * base * base) / (3 * base * base)
            assertTrue(cube.accepts(estimate.toString()))
            assertFalse(cube.accepts((Math.cbrt(number) + 0.021).toString()))
            val growth = Trainer.generate("compound-growth", random)
            val numbers = Regex("[0-9]+").findAll(growth.prompt).map { it.value.toInt() }.toList()
            val rate = numbers[1] / 100.0
            val periods = numbers[2]
            val estimateGrowth = numbers[0] * (1 + periods * rate + periods * (periods - 1) * rate * rate / 2)
            assertTrue(growth.accepts(estimateGrowth.toString()))
        }
    }

    @Test fun modularPowersMatchIndependentBigIntegerArithmetic() {
        val random = Random(54)
        repeat(200) {
            val exercise = Trainer.generate("last-digits", random)
            val (base, exponent) = Regex("[0-9]+").findAll(exercise.prompt).map { it.value.toBigInteger() }.toList()
            val expected = base.modPow(exponent, BigInteger.valueOf(100)).toString()
            assertTrue(exercise.accepts(expected.padStart(2, '0')))
        }
    }

    @Test fun calendarMatchesGregorianDatesIncludingLeapDay() {
        val random = Random(71)
        repeat(1000) {
            val exercise = Trainer.generate("calendar", random)
            val date = LocalDate.parse(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").find(exercise.prompt)!!.value)
            assertEquals(date.dayOfWeek, DayOfWeek.of(exercise.answer.toInt()))
        }
    }

    @Test fun ratingRewardsDifficultyAndSpeedAndChargesMisses() {
        val exercise = Trainer.generate("squares", Random(2), 12..12)
        val easy = exercise.copy(difficulty = 850)
        val hard = exercise.copy(difficulty = 1500)
        val current = Rating.INITIAL
        assertTrue(Rating.next(current, easy, false, 1000) < current)
        assertTrue(Rating.next(current, easy, true, 1000) > current)
        assertTrue(Rating.next(current, hard, true, 1000) > Rating.next(current, easy, true, 1000))
        assertTrue(Rating.next(current, hard, true, 1000) > Rating.next(current, hard, true, 120000))
    }

    @Test fun slowCorrectAnswersCanLosePointsAgainstTheUsersOwnPace() {
        val item = Exercise("compensation", "", "1", "", 1000, 12)
        val current = Rating.INITIAL
        assertEquals(current + 10, Rating.next(current, item, true, 9000))
        assertEquals(current + 10, Rating.next(current, item, true, 9000, 10000))
        assertEquals(current + 1, Rating.next(current, item, true, 9000, 6000))
        assertEquals(current - 8, Rating.next(current, item, true, 12000, 6000))
        assertEquals(current - 30, Rating.next(current, item, false, 1, 6000))
        assertEquals(current - 30, Rating.next(current, item, false, 999999, 6000))
    }

    @Test fun paceBaselinesAreBoundedAndEveryGradedAnswerChangesRating() {
        val item = Exercise("compensation", "", "1", "", 1000, 12)
        val current = Rating.INITIAL
        for (elapsed in 0L..36000L step 100L) {
            assertEquals(Rating.next(current, item, true, elapsed, 4000), Rating.next(current, item, true, elapsed, 1))
            assertEquals(Rating.next(current, item, true, elapsed, 36000), Rating.next(current, item, true, elapsed, Long.MAX_VALUE))
            assertEquals(Rating.next(current, item, true, elapsed), Rating.next(current, item, true, elapsed, 0))
            assertNotEquals(current, Rating.next(current, item, true, elapsed))
            assertTrue(Rating.next(current, item, true, elapsed) > Rating.next(current, item, false, elapsed))
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            fail("Expected invalid input to be rejected")
        } catch (expected: IllegalArgumentException) {
            // Rejected by the domain boundary.
        }
    }
}
