package dev.counttr.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.counttr.domain.Curriculum
import dev.counttr.domain.Rating
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val tableNames = mapOf(
    "squares" to "Squares", "square-roots" to "Square roots",
    "cubes" to "Cubes", "cube-roots" to "Cube roots",
)

private val lessonNames by lazy { Curriculum.lessons.associate { it.id to it.title } }

@Composable
fun ProgressScreen(history: HistoryRepository, modifier: Modifier = Modifier) {
    val ratings by history.ratings.collectAsState(initial = RatingTotals(null, null))
    val recall by history.recallHistory.collectAsState(initial = emptyList())
    val sets by history.sets.collectAsState(initial = emptyList())
    val answers = remember(sets) { sets.sumOf { it.attempts } }
    val peak = maxOf(Rating.INITIAL, ratings.peak ?: Rating.INITIAL)
    val chartSets = remember(sets) { sets.groupBy { it.category() } }
    var selected by rememberSaveable { mutableStateOf("") }
    val groups = remember(chartSets) { chartSets.keys.sortedBy { it.title } }
    val active = groups.firstOrNull { it.key == selected } ?: groups.firstOrNull()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("Progress", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Personal rating", style = MaterialTheme.typography.labelLarge)
                Text((ratings.rating ?: Rating.INITIAL).toString(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.displayMedium)
                Text("Peak $peak  ·  $answers answers", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (sets.isEmpty()) {
            Text("Your first answer starts your rating history. Finish a full set to post a personal best.")
        } else {
            Plot("Rating history", sets, Metric.RATING)
            HorizontalDivider()
            Text("Drill history", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            if (active != null) {
                CategoryMenu(active, groups, onSelect = { selected = it.key })
                val selectedSets = chartSets.getValue(active)
                GroupCharts(selectedSets)
            }
        }
        HorizontalDivider()
        Text("Table recall", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("An entry counts as mastered after two consecutive correct answers within its target time.",
            style = MaterialTheme.typography.bodyMedium)
        tableNames.forEach { (id, title) ->
            val mastered = recall.count { it.lessonId == id && it.fastStreak >= 2 }
            val seen = recall.count { it.lessonId == id }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text("$mastered / 100  ·  $seen seen", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

internal data class Category(
    val mode: String,
    val lessonId: String,
    val from: Int?,
    val to: Int?,
    val durationSeconds: Int,
    val bonusSeconds: Int,
    val allTopics: Boolean,
) {
    val key: String get() = "$mode|$lessonId|$from|$to|$durationSeconds|$bonusSeconds|$allTopics"
    val title: String
        get() {
            val lesson = when {
                mode == "benchmark" -> "Mixed benchmark"
                allTopics -> "Full-course mix"
                else -> lessonNames[lessonId] ?: lessonId
            }
            val kind = when {
                durationSeconds == 0 -> "10 answers"
                durationSeconds % 60 == 0 -> "${durationSeconds / 60} min"
                else -> "$durationSeconds s"
            }
            val range = if (from != null && to != null) " · $from–$to" else ""
            val bonus = if (bonusSeconds > 0) " · +$bonusSeconds s/correct" else ""
            return "$lesson · $kind$range$bonus"
        }
}

internal fun SetSummary.category() = Category(mode, lessonId, rangeStart, rangeEnd, durationSeconds, bonusSeconds, allTopics)

@Composable
private fun CategoryMenu(selected: Category, categories: List<Category>, onSelect: (Category) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("${selected.title}  ▾") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categories.forEach {
                DropdownMenuItem(text = { Text(it.title) }, onClick = { onSelect(it); expanded = false })
            }
        }
    }
}

@Composable
private fun GroupCharts(sets: List<SetSummary>) {
    val stats = remember(sets) { GroupStats(sets) }
    val speed = stats.meanSeconds?.let { "${decimal(it)} s" } ?: "—"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        SummaryNumber("${stats.accuracy}%", "Accuracy", Modifier.weight(1f))
        SummaryNumber(speed, "Avg. correct answer", Modifier.weight(1f))
    }
    if (stats.personalBests.isEmpty()) {
        Text("Finish a full set in this mode to record a personal best.", style = MaterialTheme.typography.bodyMedium)
    } else {
        Plot("Personal best", stats.personalBests, Metric.BEST)
    }
    if (stats.speed.isNotEmpty()) Plot("Average time per correct answer", stats.speed, Metric.SPEED)
    Plot("Accuracy by set", sets, Metric.ACCURACY)
    if (stats.error.isNotEmpty()) Plot("Average estimation error", stats.error, Metric.ERROR)
}

private class GroupStats(sets: List<SetSummary>) {
    private val correct = sets.sumOf { it.correct }
    val accuracy = (correct * 100.0 / sets.sumOf { it.attempts }).roundToInt()
    val meanSeconds = if (correct > 0) sets.sumOf { (it.avgCorrectMs ?: 0.0) * it.correct } / (1000 * correct.toDouble()) else null
    val personalBests = sets.matching { it.finished }
    val speed = sets.matching { it.avgCorrectMs != null }
    val error = sets.matching { it.avgRelativeError != null }
}

private inline fun List<SetSummary>.matching(include: (SetSummary) -> Boolean): List<SetSummary> =
    if (all(include)) this else filter(include)

internal fun SetSummary.correctPerMinute(): Double {
    val minutes = if (durationSeconds > 0) {
        (durationSeconds + bonusSeconds.toLong() * correct) / 60.0
    } else elapsedMs.coerceAtLeast(1L) / 60_000.0
    return correct / minutes
}

@Composable
private fun SummaryNumber(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private enum class Metric {
    RATING, BEST, SPEED, ACCURACY, ERROR;

    fun value(set: SetSummary): Double = when (this) {
        RATING -> set.rating.toDouble()
        BEST -> set.correctPerMinute()
        SPEED -> requireNotNull(set.avgCorrectMs) / 1000
        ACCURACY -> set.correct * 100.0 / set.attempts
        ERROR -> requireNotNull(set.avgRelativeError) * 100.0
    }
}

private fun decimal(value: Double): String = String.format(Locale.ENGLISH, "%.1f", value)
private fun Metric.format(value: Double): String = when (this) {
    Metric.RATING -> value.roundToInt().toString()
    Metric.BEST -> "${decimal(value)} correct/min"
    Metric.SPEED -> "${decimal(value)} s"
    Metric.ACCURACY -> "${value.roundToInt()}%"
    Metric.ERROR -> if (value in 0.0..0.1) String.format(Locale.ENGLISH, "%.3f%%", value) else "${decimal(value)}%"
}

@Composable
private fun Plot(title: String, points: List<SetSummary>, metric: Metric) {
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val point = points[selected]
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.ENGLISH) }
    val value = metric.format(metric.value(point))
    val step = metric == Metric.BEST
    val primary = MaterialTheme.colorScheme.primary
    val stroke = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val bg = MaterialTheme.colorScheme.surface
    val min = remember(points, metric) { points.minOf { metric.value(it) } }
    val max = remember(points, metric) { points.maxOf { metric.value(it) } }
    val floor = when (metric) {
        Metric.ACCURACY, Metric.ERROR, Metric.SPEED, Metric.BEST -> 0.0
        Metric.RATING -> min - if (min == max) 1 else 0
    }
    val ceiling = when {
        metric == Metric.ACCURACY -> 100.0
        metric == Metric.RATING && min == max -> max + 1.0
        max <= floor -> floor + 1
        else -> max
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(if (step) "${metric.format(max)} best · Dots show completed sets" else value,
            style = MaterialTheme.typography.bodyMedium)
        Text(metric.format(ceiling), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(
            Modifier.fillMaxWidth().height(98.dp)
                .semantics { contentDescription = "$title, ${points.size} sets. Selected value $value. Range ${metric.format(min)} to ${metric.format(max)}." }
                .pointerInput(points) {
                    detectTapGestures { position ->
                        val inset = 5.dp.toPx()
                        val fraction = (position.x - inset) / (size.width - 2 * inset).coerceAtLeast(1f)
                        selected = (fraction.coerceIn(0f, 1f) * points.lastIndex).roundToInt()
                    }
                },
        ) {
            val inset = 5.dp.toPx()
            val width = size.width - inset * 2
            val height = size.height - inset * 2
            fun x(index: Int) = if (points.size == 1) size.width / 2 else inset + width * index / points.lastIndex
            fun y(number: Double) = inset + height * (1.0 - (number - floor) / (ceiling - floor)).toFloat()
            repeat(3) { mark ->
                val gridY = inset + height * mark / 2
                drawLine(grid, Offset(inset, gridY), Offset(size.width - inset, gridY), 1.dp.toPx())
            }
            val path = Path()
            var running = metric.value(points.first())
            path.moveTo(x(0), y(running))
            var index = 0
            while (index < points.size) {
                val posX = x(index)
                var low = metric.value(points[index])
                var high = low
                index++
                // Keep both extremes when several rounds share a screen pixel.
                while (index < points.size && x(index).toInt() == posX.toInt()) {
                    val sample = metric.value(points[index])
                    low = minOf(low, sample)
                    high = maxOf(high, sample)
                    index++
                }
                if (step) {
                    if (high > running) {
                        path.lineTo(posX, y(running))
                        running = high
                        path.lineTo(posX, y(running))
                    }
                } else {
                    path.lineTo(posX, y(low))
                    if (high != low) path.lineTo(posX, y(high))
                }
                if (step || points.size < 24) {
                    drawCircle(stroke, 2.dp.toPx(), Offset(posX, y(low)))
                    if (high != low) drawCircle(stroke, 2.dp.toPx(), Offset(posX, y(high)))
                }
            }
            if (step) path.lineTo(x(points.lastIndex), y(running))
            drawPath(path, primary, style = Stroke(2.dp.toPx()))
            val marker = Offset(x(selected), y(metric.value(point)))
            drawLine(stroke, Offset(marker.x, inset), Offset(marker.x, size.height - inset),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
            drawCircle(bg, 4.dp.toPx(), marker)
            drawCircle(stroke, 4.dp.toPx(), marker, style = Stroke(2.dp.toPx()))
        }
        Text(metric.format(floor), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val dateLabel = dates.format(Date(point.endedAt))
        val score = if (metric == Metric.RATING) {
            val sign = if (point.ratingChange > 0) "+" else ""
            "${point.category().title} · $value ($sign${point.ratingChange})"
        } else value
        Text("$dateLabel · $score · ${point.correct}/${point.attempts} correct",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (points.size > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { selected-- }, enabled = selected > 0) { Text("Earlier") }
                Text("Set ${selected + 1} of ${points.size}", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = { selected++ }, enabled = selected < points.lastIndex) { Text("Later") }
            }
        }
    }
}
