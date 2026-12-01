package dev.counttr.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

private fun decimalText(value: BigDecimal): String = value.stripTrailingZeros().toPlainString()

private fun rounded(value: Double, places: Int): String =
    BigDecimal.valueOf(value).setScale(places, RoundingMode.HALF_UP).toPlainString()

private fun compactFraction(numerator: Int, denominator: Int): String {
    var larger = abs(numerator)
    var smaller = denominator
    while (smaller != 0) {
        val remainder = larger % smaller
        larger = smaller
        smaller = remainder
    }
    val bottom = denominator / larger
    return if (bottom == 1) (numerator / larger).toString() else "${numerator / larger}/$bottom"
}

object Trainer {
    fun generate(
        lessonId: String,
        random: Random = Random.Default,
        tableRange: IntRange = 1..100,
    ): Exercise = Generator(Curriculum.byId(lessonId), random).make(tableRange)
}

private class Generator(private val lesson: Lesson, private val random: Random) {
    private fun pick(low: Int, high: Int) = random.nextInt(low, high + 1)
    private fun offset(max: Int) = pick(1, max) * if (random.nextBoolean()) 1 else -1

    private fun exercise(
        prompt: String,
        answer: Any,
        explanation: String,
        tableBase: Int? = null,
        tolerance: String? = null,
        reference: Double? = null,
        difficulty: Int = lesson.difficulty,
    ) = Exercise(lesson.id, prompt, answer.toString(), explanation, difficulty, lesson.targetSeconds,
        tableBase, tolerance, reference)

    fun make(tableRange: IntRange): Exercise = when (lesson.id) {
        "compensation" -> compensation()
        "signed-gaps" -> signedGap()
        "double-half" -> doubleHalf()
        "division" -> division()
        "decimals" -> decimals()
        "fractions" -> fractions()
        "percentages" -> percentages()
        "ratio" -> ratio()
        "successive-percent" -> successivePercent()
        "weighted-mean" -> weightedMean()
        "expected-value" -> expectedValue()
        "probability" -> probability()
        "squares", "square-roots", "cubes", "cube-roots" -> table(tableRange)
        "near-square" -> nearSquare()
        "midpoint-products" -> midpointProducts()
        "cross-products" -> crossProducts()
        "large-products" -> largeProducts()
        "approximate-roots" -> approximateRoot()
        "cube-estimates" -> cubeEstimate()
        "reciprocals" -> reciprocal()
        "compound-growth" -> compoundGrowth()
        "last-digits" -> lastDigits()
        "block-products" -> blockProducts()
        "calendar" -> calendar()
        "combinations" -> combination()
        else -> error("Missing generator for ${lesson.id}")
    }

    private fun compensation(): Exercise {
        val first = pick(115, 899)
        val anchor = pick(1, 8) * 100
        val shift = offset(12)
        val second = anchor + shift
        val answer = first + second
        val correction = if (shift < 0) "subtract ${-shift}" else "add $shift"
        return exercise("$first + $second", answer, "$first + $anchor = ${first + anchor}. Now $correction to get $answer.")
    }

    private fun signedGap(): Exercise {
        val anchor = pick(1, 9) * 100
        val short = pick(1, 39)
        val far = pick(1, 39)
        val low = anchor - short
        val high = anchor + far
        val (first, second) = if (random.nextBoolean()) low to high else high to low
        val answer = first - second
        return exercise("$first − $second", answer, "The gap via $anchor is $short + $far = ${short + far}. In this order the difference is $answer.")
    }

    private fun doubleHalf(): Exercise {
        val first = 4 * pick(6, 37)
        val second = listOf(15, 25, 35, 45, 75, 125).random(random)
        val answer = first * second
        return exercise("$first × $second", answer, "Halving and doubling twice gives ${first / 4} × ${second * 4} = $answer.")
    }

    private fun division(): Exercise {
        val first = pick(2, 5)
        val second = pick(3, 9)
        val divisor = first * second
        val answer = pick(11, 89)
        val dividend = divisor * answer
        return exercise("$dividend ÷ $divisor", answer, "$divisor = $first × $second. Divide $dividend by $first to get ${second * answer}, then by $second to get $answer.")
    }

    private fun decimals(): Exercise {
        val first = pick(11, 34)
        val second = listOf(12, 15, 16, 20, 25, 32, 35, 40, 45, 50, 75).random(random)
        val left = decimalText(BigDecimal.valueOf(first.toLong(), 1))
        val right = decimalText(BigDecimal.valueOf(second.toLong(), 2))
        val answer = decimalText(BigDecimal.valueOf((first * second).toLong(), 3))
        return exercise("$left × $right", answer, "Use $first tenths and $second hundredths. Their product is ${first * second} thousandths, or $answer.")
    }

    private fun fractions(): Exercise {
        val denominator = listOf(4, 5, 8, 16, 20, 25, 40).random(random)
        val numerator = pick(1, denominator - 1)
        val unit = BigDecimal.ONE.divide(denominator.toBigDecimal())
        val answer = decimalText(unit * numerator.toBigDecimal())
        return exercise("Write $numerator/$denominator as a decimal", answer,
            "One share is ${decimalText(unit)}. Multiply by $numerator to get $answer.").copy(requiresDecimal = true)
    }

    private fun percentages(): Exercise {
        val percent = pick(3, 13) * 4
        val base = pick(3, 19) * 25
        val answer = percent * base / 100
        return exercise("$percent% of $base", answer, "Read $base% of $percent as ${base / 25} quarters of $percent. One quarter is ${percent / 4}, so the answer is $answer.")
    }

    private fun ratio(): Exercise {
        val first = pick(2, 7)
        val second = pick(1, 6)
        val value = pick(8, 37)
        val total = (first + second) * value
        return exercise("Split $total in a $first:$second ratio. What is the first share?", first * value,
            "There are ${first + second} parts worth $value each. The first share is $first × $value = ${first * value}.")
    }

    private fun successivePercent(): Exercise {
        val percent = listOf(5, 10, 15, 20, 25, 30).random(random)
        val start = pick(1, 12) * 100
        val peak = start * (100 + percent) / 100
        val end = decimalText(BigDecimal.valueOf((peak * (100 - percent)).toLong(), 2))
        return exercise("$start rises $percent% and then falls $percent%. Final value?", end,
            "The rise takes $start to $peak. Keep ${100 - percent}% of $peak to finish at $end.")
    }

    private fun weightedMean(): Exercise {
        val countLow = pick(2, 6)
        val countHigh = pick(1, 5)
        val total = countLow + countHigh
        val low = pick(12, 90)
        val gap = total * pick(2, 6)
        val high = low + gap
        val answer = low + gap * countHigh / total
        return exercise("$countLow fills at $low and $countHigh at $high, all equal size. Average price?", answer,
            "Start at $low. Add $countHigh/$total of the $gap gap, which is ${answer - low}. The average is $answer.")
    }

    private fun expectedValue(): Exercise {
        val winningFaces = pick(1, 5)
        val losingFaces = 6 - winningFaces
        val win = pick(3, 23)
        val loss = pick(2, 13)
        val net = winningFaces * win - losingFaces * loss
        val answer = compactFraction(net, 6)
        return exercise("On a fair die, $winningFaces of 6 faces win $win and the rest lose $loss. Mean net gain?", answer,
            "Across six equally likely faces, net gain totals $winningFaces × $win − $losingFaces × $loss = $net. Divide by 6 to get $answer.")
    }

    private fun probability(): Exercise {
        val red = pick(2, 8)
        val blue = pick(2, 7)
        val total = red + blue
        val answer = compactFraction(red * (red - 1), total * (total - 1))
        return exercise("$red red and $blue blue balls. Chance of two reds without replacement?", answer,
            "The first red has chance $red/$total. Given that draw, the second has chance ${red - 1}/${total - 1}. Their product is $answer.")
    }

    private fun table(range: IntRange): Exercise {
        require(!range.isEmpty() && range.first >= 1 && range.last <= 100) { "Table bases must be in 1..100" }
        val base = range.random(random)
        val cube = lesson.id == "cubes" || lesson.id == "cube-roots"
        val inverse = lesson.id == "square-roots" || lesson.id == "cube-roots"
        val square = base * base
        val power = if (cube) square * base else square
        val superscript = if (cube) "³" else "²"
        val rootSign = if (cube) "∛" else "√"
        val prompt = if (inverse) "$rootSign$power" else "$base$superscript"
        val explanation = when {
            inverse && cube && base in 10..99 -> {
                val tens = base / 10
                val units = base % 10
                "Drop three digits to get ${power / 1000}. Its largest whole cube root is $tens. The final digit ${power % 10} comes from $units³, giving $base."
            }
            inverse && !cube && base in 10..99 -> {
                val decade = base / 10 * 10
                val candidates = (decade..decade + 9).filter { it * it % 10 == power % 10 }
                if (candidates.size == 1) {
                    "From $decade through ${decade + 9}, only $base has a square ending in ${power % 10}."
                } else {
                    val midpoint = decade + 5
                    val side = if (power < midpoint * midpoint) "below" else "above"
                    "Within the ${decade}s the last digit allows ${candidates.first()} or ${candidates.last()}. $power is $side $midpoint² = ${midpoint * midpoint}, so the root is $base."
                }
            }
            inverse -> "$base$superscript = $power, so $rootSign$power = $base."
            cube -> "$base² = $square. Multiply that by $base to get $power."
            else -> "From ${base - 1}² = ${(base - 1) * (base - 1)}, add ${2 * base - 1} to get $power."
        }
        return exercise(prompt, if (inverse) base else power, explanation, tableBase = base,
            difficulty = lesson.difficulty + (base / 10 - 4) * 25)
    }

    private fun nearSquare(): Exercise {
        val anchor = pick(2, 15) * 10
        val gap = offset(4)
        val base = anchor + gap
        return exercise("$base²", base * base, "Move $base to the base $anchor on one side and ${base + gap} on the other. $anchor × ${base + gap} + ${gap * gap} = ${base * base}.")
    }

    private fun midpointProducts(): Exercise {
        val midpoint = pick(3, 22) * 5
        val gap = pick(2, 9)
        val answer = midpoint * midpoint - gap * gap
        return exercise("${midpoint - gap} × ${midpoint + gap}", answer, "The midpoint is $midpoint. Subtracting $gap² from $midpoint² gives ${midpoint * midpoint} − ${gap * gap} = $answer.")
    }

    private fun crossProducts(): Exercise {
        val first = pick(2, 9) * 10 + pick(2, 9)
        val second = pick(2, 9) * 10 + pick(2, 9)
        val units = (first % 10) * (second % 10)
        val middle = (first / 10) * (second % 10) + (first % 10) * (second / 10) + units / 10
        val leading = (first / 10) * (second / 10) + middle / 10
        return exercise("$first × $second", first * second,
            "Units give $units, so keep ${units % 10} and carry ${units / 10}. The cross-products plus that carry give $middle. Keep ${middle % 10} and carry ${middle / 10}. The leading part is $leading, giving ${first * second}.")
    }

    private fun largeProducts(): Exercise {
        val first = pick(101, 699)
        val anchor = pick(2, 8) * 100
        val gap = offset(8)
        val second = anchor + gap
        val operation = if (gap > 0) "+" else "−"
        return exercise("$first × $second", first * second,
            "Round $second to $anchor. Combine ${first * anchor} $operation ${first * abs(gap)} = ${first * second}.")
    }

    private fun approximateRoot(): Exercise {
        val base = pick(6, 30)
        val gap = offset(base - 2)
        val number = base * base + gap
        val trueRoot = sqrt(number.toDouble())
        val first = base + gap.toDouble() / (2 * base)
        val refined = (first + number / first) / 2
        val answer = rounded(trueRoot, 2)
        return exercise("√$number to the nearest hundredth", answer,
            "From $base, add $gap/${2 * base} to get ${rounded(first, 4)}. Average this with $number divided by it to get ${rounded(refined, 5)}. Round to $answer.",
            reference = trueRoot)
    }

    private fun cubeEstimate(): Exercise {
        val base = pick(4, 20)
        val gap = offset(base * base / 2)
        val number = base * base * base + gap
        val trueRoot = Math.cbrt(number.toDouble())
        val first = base + gap.toDouble() / (3 * base * base)
        val answer = rounded(trueRoot, 6)
        return exercise("Estimate ∛$number within 0.02", answer,
            "Start at $base. Divide the signed gap $gap by 3 × $base² = ${3 * base * base}. The estimate ${rounded(first, 4)} is within 0.02 of $answer.",
            tolerance = "0.02", reference = trueRoot)
    }

    private fun reciprocal(): Exercise {
        val gap = offset(8)
        val denominator = 100 - gap
        val exact = 1000.0 / denominator
        val answer = rounded(exact, 3)
        val ratio = gap / 100.0
        val series = 10 * (1 + ratio + ratio.pow(2) + ratio.pow(3) + ratio.pow(4))
        return exercise("1,000 ÷ $denominator to the nearest thousandth", answer,
            "Use h = $gap/100. Compute 10 × (1 + h + h² + h³ + h⁴) ≈ ${rounded(series, 5)}. The exact quotient starts ${rounded(exact, 6)}, giving $answer.",
            reference = exact)
    }

    private fun compoundGrowth(): Exercise {
        val percent = pick(1, 3)
        val periods = pick(3, 6)
        val start = pick(1, 5) * 100
        val rate = percent / 100.0
        val multiplier = BigDecimal.ONE + BigDecimal.valueOf(percent.toLong(), 2)
        val amount = multiplier.pow(periods) * start.toBigDecimal()
        val short = start * (1 + periods * rate + periods * (periods - 1) / 2 * rate.pow(2))
        val allowance = decimalText(BigDecimal.valueOf(start.toLong(), 3))
        return exercise("$start grows $percent% each period for $periods periods. Estimate the final value within $allowance.",
            decimalText(amount), "The first three terms give $start × (1 + $periods × $rate + ${periods * (periods - 1) / 2} × $rate²) ≈ ${rounded(short, 3)}. The full power gives ${decimalText(amount)}.",
            tolerance = allowance, reference = amount.toDouble())
    }

    private fun lastDigits(): Exercise {
        val base = pick(1, 9) * 10 + 1
        val exponent = pick(13, 97)
        val expanded = 1 + (base - 1) * exponent
        val answer = expanded % 100
        return exercise("Last two digits of $base raised to power $exponent?", answer,
            "Every term after the linear term contains 100 as a factor. Keep 1 + ${base - 1} × $exponent = $expanded. Its last two digits are ${answer.toString().padStart(2, '0')}.")
    }

    private fun blockProducts(): Exercise {
        val highLeft = pick(1, 9)
        val highRight = pick(1, 9)
        val lowLeft = pick(11, 89)
        val lowRight = pick(11, 89)
        val left = highLeft * 100 + lowLeft
        val right = highRight * 100 + lowRight
        val low = lowLeft * lowRight
        val middle = highLeft * lowRight + highRight * lowLeft + low / 100
        val high = highLeft * highRight + middle / 100
        val lowDigits = (low % 100).toString().padStart(2, '0')
        val midDigits = (middle % 100).toString().padStart(2, '0')
        return exercise("$left × $right", left * right, "$lowLeft × $lowRight = $low, so keep $lowDigits. Cross sum $highLeft × $lowRight + $highRight × $lowLeft + ${low / 100} = $middle. Keep $midDigits. The high block is $highLeft × $highRight + ${middle / 100} = $high. Join $high | $midDigits | $lowDigits.")
    }

    private fun combination(): Exercise {
        if (random.nextBoolean()) {
            val midpoint = pick(4, 18) * 10
            val gap = pick(2, 9)
            val numerator = listOf(1, 3, 5, 7).random(random)
            val percent = numerator * 12.5
            val product = midpoint * midpoint - gap * gap
            val answer = decimalText((product * numerator).toBigDecimal().divide(8.toBigDecimal()))
            return exercise("$percent% of (${midpoint - gap} × ${midpoint + gap})", answer,
                "The product is $midpoint² − $gap² = $product. Now take $numerator/8 of $product to get $answer.")
        }
        val base = 20 * pick(4, 20)
        val extra = 5 * pick(1, 5)
        val oldCount = pick(1, 4)
        val newCount = pick(1, 5)
        val change = base * extra / 100
        val totalCount = oldCount + newCount
        val answer = compactFraction(base * totalCount + change * newCount, totalCount)
        return exercise("Buy $oldCount at $base, then $newCount after a $extra% rise. Average price per unit?", answer,
            "Each later unit costs $change extra. Spread $newCount × $change across $totalCount units, then add $base. The average is $answer.")
    }

    private fun calendar(): Exercise {
        val year = pick(0, 99)
        val month = pick(1, 12)
        val leap = year % 4 == 0
        val monthLengths = intArrayOf(31, if (leap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        val day = pick(1, monthLengths[month - 1])
        val date = String.format(Locale.ROOT, "%04d-%02d-%02d", 2000 + year, month, day)
        val remainder = year % 12
        val shift = year / 12 + remainder + remainder / 4
        val anchors = intArrayOf(if (leap) 4 else 3, if (leap) 29 else 28, 14, 4, 9, 6, 11, 8, 5, 10, 7, 12)
        val anchor = anchors[month - 1]
        val anchorWeekday = 1 + (1 + shift) % 7
        val answer = 1 + Math.floorMod(anchorWeekday - 1 + day - anchor, 7)
        return exercise("Weekday of $date? Enter Monday = 1 through Sunday = 7.", answer,
            "From Tuesday advance ${year / 12} + $remainder + ${remainder / 4} = $shift days. Day $anchor of this month is weekday $anchorWeekday. Shift by ${day - anchor} days to reach weekday $answer.")
    }
}
