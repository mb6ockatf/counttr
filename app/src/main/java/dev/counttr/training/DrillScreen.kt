package dev.counttr.training

import android.os.SystemClock
import android.view.KeyEvent as AndroidKey
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.counttr.domain.Curriculum
import dev.counttr.domain.Exercise
import dev.counttr.domain.NumericInput
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun DrillScreen(
    drill: Drill, exercise: Exercise, onKey: (String) -> Unit, onSubmit: () -> Unit,
    onNext: () -> Unit, onExit: () -> Unit, onExpiry: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val secondsLeft = remember(drill.sessionId) { mutableIntStateOf(drill.mode.seconds) }
    val expire by rememberUpdatedState(onExpiry)
    LaunchedEffect(drill.sessionId) {
        if (drill.timed) {
            do {
                val now = SystemClock.elapsedRealtime()
                val remaining = if (now < drill.started) 0L else (drill.deadline - now).coerceAtLeast(0)
                secondsLeft.intValue = ((remaining + 999) / 1000).toInt()
                if (remaining == 0L) { expire(); break }
                delay(((remaining - 1) % 1000) + 1)
            } while (true)
        }
    }
    val editable = drill.pending == null && !drill.showFeedback
    val keyboard = Modifier.onPreviewKeyEvent { event ->
        val native = event.nativeKeyEvent
        val enter = native.keyCode == AndroidKey.KEYCODE_ENTER || native.keyCode == AndroidKey.KEYCODE_NUMPAD_ENTER
        val backspace = native.keyCode == AndroidKey.KEYCODE_DEL
        val char = native.unicodeChar.toChar()
        val recognized = enter || backspace || char in "0123456789/.,-"
        if (recognized && native.action == AndroidKey.ACTION_DOWN && native.repeatCount == 0) {
            when {
                enter && drill.showFeedback -> onNext()
                enter -> onSubmit()
                backspace -> onKey("⌫")
                char == '-' -> onKey("±")
                char == ',' -> onKey(".")
                else -> onKey(char.toString())
            }
        }
        recognized
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LaunchedEffect(drill.sessionId, drill.answered, drill.showFeedback) {
            focus.requestFocus()
            scroll.scrollTo(0)
        }
        Column(Modifier.fillMaxWidth().then(keyboard).focusRequester(focus).focusable()
            .verticalScroll(scroll).heightIn(min = maxHeight).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onExit, enabled = drill.pending == null) { Text("End") }
                Text(drill.mode.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center)
                Text(if (drill.timed) formatTime(secondsLeft.intValue) else
                    "${(if (drill.showFeedback) drill.answered else drill.answered + 1)} / $practiceLength",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(
                progress = { if (drill.timed) secondsLeft.intValue.toFloat() / drill.mode.seconds
                    else drill.answered.toFloat() / practiceLength }, modifier = Modifier.fillMaxWidth(),
            )
            val title = when (drill.mode) {
                DrillMode.Benchmark -> "Interview arithmetic"
                DrillMode.Mixed -> "Course challenge"
                else -> Curriculum.byId(exercise.lessonId).title
            }
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp))
            Text(exercise.prompt, style = when {
                exercise.prompt.length <= 18 -> MaterialTheme.typography.displaySmall
                exercise.prompt.length <= 58 -> MaterialTheme.typography.headlineMedium
                else -> MaterialTheme.typography.titleLarge
            }, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (drill.showFeedback) {
                val heading = if (drill.previousCorrect) "Correct" else "Correct answer: ${exercise.answer}"
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(heading, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Your answer: ${drill.input}   ·   Rating ${signed(drill.previousChange)}",
                            style = MaterialTheme.typography.labelLarge)
                        Text(exercise.explanation, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Button(onNext, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (drill.answered >= practiceLength) "See results" else "Next problem")
                }
            } else {
                Surface(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Answer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(drill.input.ifEmpty { "…" }, Modifier.weight(1f),
                            textAlign = TextAlign.End, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"),
                    listOf("±", "0", "."), listOf("/", "⌫", "Enter")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { label ->
                            val modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            if (label == "Enter") {
                                Button(onSubmit, modifier, enabled = editable && NumericInput.isValid(drill.input),
                                    shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(4.dp)) { Text("Enter") }
                            } else {
                                val description = when (label) {
                                    "±" -> "Change sign"
                                    "." -> "Decimal point"
                                    "/" -> "Fraction bar"
                                    "⌫" -> "Backspace"
                                    else -> label
                                }
                                FilledTonalButton({ onKey(label) }, modifier.semantics { contentDescription = description },
                                    enabled = editable, contentPadding = PaddingValues(4.dp), shape = RoundedCornerShape(12.dp)) {
                                    Text(label, fontSize = 21.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
                if (drill.timed) {
                    val previous = if (drill.previousCorrect) "Correct" else "Answer was ${drill.misses.lastOrNull()?.answer.orEmpty()}"
                    Text(if (drill.answered == 0) "Every submitted answer affects your rating."
                        else "Previous: $previous   ·   Rating ${signed(drill.previousChange)}",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
internal fun DrillSummary(drill: Drill, onAgain: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ReturnButton(when (drill.mode) {
            DrillMode.Benchmark -> "Train"
            DrillMode.Mixed -> "Course"
            else -> "Technique"
        }, onClose)
        Text(if (drill.complete) "Round complete" else "Round ended", style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold)
        Text(drill.mode.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Rating change", style = MaterialTheme.typography.labelLarge)
                Text(signed(drill.ratingChange), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    RatingStat("Correct", "${drill.correct} / ${drill.answered}")
                    RatingStat("Accuracy", if (drill.answered == 0) "—" else "${(100.0 * drill.correct / drill.answered).roundToInt()}%")
                    RatingStat("Avg. time", if (drill.answered == 0) "—" else String.format(Locale.US,
                        "%.1f s", drill.elapsedTotal / 1000.0 / drill.answered))
                }
            }
        }
        Button(onAgain, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Practice again") }
        if (drill.misses.isNotEmpty()) {
            Text("Recent mistakes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            drill.misses.forEach {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(it.prompt, style = MaterialTheme.typography.titleMedium)
                    Text("You: ${it.input.ifEmpty { "Time expired" }}   ·   Answer: ${it.answer}",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(it.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
