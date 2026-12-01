package dev.counttr.training

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.counttr.domain.Curriculum
import dev.counttr.domain.Lesson
import dev.counttr.history.TrainingProgress
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TrainHome(
    progress: TrainingProgress,
    openLesson: (Lesson) -> Unit,
    browse: () -> Unit,
    startBenchmark: () -> Unit,
) {
    val course = Curriculum.lessons
    val next = course.firstOrNull { (progress.correctByLesson[it.id] ?: 0) < lessonGoal }
    val weak = progress.revisitLesson(course)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("Train", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Personal rating", style = MaterialTheme.typography.labelLarge)
                Text(progress.rating.toString(), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = LocalContentColor.current.copy(alpha = 0.28f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    RatingStat("Peak", progress.peakRating.toString())
                    RatingStat("Answers", progress.answers.toString())
                    RatingStat("Accuracy", if (progress.answers == 0) "—" else
                        "${(100.0 * progress.totalCorrect / progress.answers).roundToInt()}%")
                }
            }
        }
        if (next != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Next technique", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(next.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(next.cue, style = MaterialTheme.typography.bodyLarge)
                if (weak == next) Text(progress.practiceDetail(next), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { openLesson(next) }, modifier = Modifier.padding(top = 4.dp)) {
                    Text(if ((progress.attemptedByLesson[next.id] ?: 0) == 0) "Learn technique" else "Continue practice")
                }
            }
        }
        HorizontalDivider()
        ActionRow("Mixed benchmark", "3 minutes · Interview arithmetic", startBenchmark)
        if (weak != null && weak != next) {
            ActionRow("Revisit ${weak.title}", progress.practiceDetail(weak), { openLesson(weak) })
        }
        val completed = course.count { (progress.correctByLesson[it.id] ?: 0) >= lessonGoal }
        ActionRow("Browse course", "$completed of ${course.size} techniques practiced", browse)
        Spacer(Modifier.height(4.dp))
    }
}

internal fun TrainingProgress.revisitLesson(course: List<Lesson>): Lesson? {
    var lowestScore = 1.0
    var selected: Lesson? = null
    for (lesson in course) {
        val attempts = attemptedByLesson[lesson.id] ?: 0
        if (attempts < 3) continue
        val accuracy = (correctByLesson[lesson.id] ?: 0).toDouble() / attempts
        val targetMs = lesson.targetSeconds * 1000.0
        val averageMs = avgCorrectMsByLesson[lesson.id] ?: targetMs
        val pace = targetMs / maxOf(averageMs, targetMs)
        val score = accuracy * pace
        if (score < lowestScore) {
            lowestScore = score
            selected = lesson
        }
    }
    return selected
}

private fun TrainingProgress.practiceDetail(lesson: Lesson): String {
    val correct = correctByLesson[lesson.id] ?: 0
    val accuracy = "$correct/${attemptedByLesson.getValue(lesson.id)} correct"
    val averageMs = avgCorrectMsByLesson[lesson.id] ?: return accuracy
    val seconds = String.format(Locale.ENGLISH, "%.1f", averageMs / 1000.0)
    return "$accuracy · $seconds s average · ${lesson.targetSeconds} s target"
}

@Composable
internal fun RatingStat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ActionRow(title: String, detail: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = action)
        .heightIn(min = 56.dp).padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun CourseScreen(progress: TrainingProgress, openLesson: (Lesson) -> Unit, mix: () -> Unit, back: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)) {
        item {
            ReturnButton("Train", back)
            Text("Course", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Five correct answers mark a technique as practiced. Open any technique to train.",
                Modifier.padding(top = 8.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(mix, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Text("Full-course mix · 10 answers")
            }
        }
        items(Curriculum.lessons, key = { it.id }) { lesson ->
            val count = progress.correctByLesson[lesson.id] ?: 0
            val detail = if (count >= lessonGoal) "Practiced · $count correct" else "${count.coerceAtMost(lessonGoal)} / $lessonGoal correct"
            ActionRow(lesson.title, detail) { openLesson(lesson) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
internal fun ReturnButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("‹  $label") }
}

@Composable
internal fun TechniqueScreen(
    lesson: Lesson, progress: TrainingProgress, back: () -> Unit, backLabel: String,
    start: (DrillMode, Int, Int) -> Unit,
) {
    val table = lesson.id in tableLessons
    var lower by rememberSaveable(lesson.id) { mutableStateOf("1") }
    var upper by rememberSaveable(lesson.id) { mutableStateOf("100") }
    val first = lower.toIntOrNull() ?: 0
    val last = upper.toIntOrNull() ?: 0
    val valid = first in 1..100 && last in first..100
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ReturnButton(backLabel, back)
        Text(lesson.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(lesson.cue, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(lesson.method, style = MaterialTheme.typography.bodyLarge)
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Worked example", style = MaterialTheme.typography.labelLarge)
                Text(lesson.example, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (table) {
            Text("Bases to practice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RangeField("From", lower, { lower = it }, Modifier.weight(1f))
                RangeField("Through", upper, { upper = it }, Modifier.weight(1f))
            }
            val recalled = progress.tableMastery[lesson.id].orEmpty().count { it in first..last }
            Text(if (valid) "$recalled of ${last - first + 1} recalled reliably in this range"
                else "Choose an ascending range between 1 and 100.", style = MaterialTheme.typography.bodyMedium,
                color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
        }
        Button(onClick = { start(DrillMode.Practice, first, last) }, enabled = valid,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Practice · $practiceLength answers") }
        OutlinedButton(onClick = { start(DrillMode.Sprint, first, last) }, enabled = valid,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Timed sprint · 60 seconds") }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RangeField(label: String, value: String, update: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(value, onValueChange = { if (it.length <= 3 && it.all { char -> char in '0'..'9' }) update(it) },
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier)
}
