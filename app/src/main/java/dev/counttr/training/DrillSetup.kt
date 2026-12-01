package dev.counttr.training

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.counttr.domain.Curriculum
import dev.counttr.history.TrainingProgress

@Composable
internal fun DrillSetup(
    topic: String?, progress: TrainingProgress, select: (String?) -> Unit,
    start: (mode: DrillMode, first: Int, last: Int, seconds: Int, bonus: Int) -> Unit,
) {
    var choosingTopic by rememberSaveable { mutableStateOf(false) }
    var duration by rememberSaveable { mutableIntStateOf(0) }
    var withBonus by rememberSaveable { mutableStateOf(false) }
    var lower by rememberSaveable(topic) { mutableStateOf("1") }
    var upper by rememberSaveable(topic) { mutableStateOf("100") }
    val lesson = topic?.let(Curriculum::byId)
    val table = topic in tableLessons
    val first = if (table) lower.toIntOrNull() ?: 0 else 1
    val last = if (table) upper.toIntOrNull() ?: 0 else 100
    val valid = first in 1..100 && last in first..100

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Drills", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text("Topic", style = MaterialTheme.typography.titleMedium)
        OutlinedButton({ choosingTopic = true }, Modifier.fillMaxWidth()) {
            Text(lesson?.title ?: "All topics", Modifier.weight(1f))
            Text("▾")
        }
        if (table) {
            Text("Bases to practice", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RangeField("From", lower, { lower = it }, Modifier.weight(1f))
                RangeField("Through", upper, { upper = it }, Modifier.weight(1f))
            }
            val mastered = progress.tableMastery[topic].orEmpty().count { it in first..last }
            Text(if (valid) "$mastered of ${last - first + 1} recalled reliably in this range"
                else "Choose an ascending range between 1 and 100.",
                color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium)
        }
        Text("Round length", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((seconds, label) in listOf(0 to "Untimed", 60 to "1 min", 180 to "3 min")) {
                FilterChip(selected = duration == seconds, onClick = { duration = seconds }, label = { Text(label) })
            }
        }
        if (duration > 0) {
            Row(Modifier.fillMaxWidth().toggleable(value = withBonus, role = Role.Switch, onValueChange = { withBonus = it })
                .heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Add 5 seconds per correct answer", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = withBonus, onCheckedChange = null)
            }
        } else {
            Text("10 answers with a worked solution after each one.", style = MaterialTheme.typography.bodyMedium)
        }
        Text("Every drill is rated. Taking twice your usual time on a topic costs 8 points even when correct. A miss costs 20–40.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = {
            val mode = when {
                duration == 0 && topic == null -> DrillMode.Mixed
                duration == 0 -> DrillMode.Practice
                topic == null -> DrillMode.AllTimed
                else -> DrillMode.Sprint
            }
            start(mode, first, last, duration, if (duration > 0 && withBonus) 5 else 0)
        }, enabled = valid, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Start drill") }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Text("Interview benchmark", style = MaterialTheme.typography.titleLarge)
        Text("A fixed mix of interview arithmetic with three minutes on the clock.", style = MaterialTheme.typography.bodyMedium)
        OutlinedButton({ start(DrillMode.Benchmark, 1, 100, 180, 0) }, Modifier.fillMaxWidth()) {
            Text("Start benchmark")
        }
    }
    if (choosingTopic) {
        AlertDialog(onDismissRequest = { choosingTopic = false }, title = { Text("Choose a topic") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    item {
                        TopicOption("All topics") { select(null); choosingTopic = false }
                    }
                    items(Curriculum.lessons, key = { it.id }) { entry ->
                        TopicOption(entry.title) { select(entry.id); choosingTopic = false }
                    }
                }
            },
            confirmButton = { TextButton({ choosingTopic = false }) { Text("Close") } })
    }
}

@Composable
private fun TopicOption(title: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart) { Text(title) }
}

@Composable
private fun RangeField(label: String, value: String, update: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(value, onValueChange = { if (it.length <= 3 && it.all { char -> char in '0'..'9' }) update(it) },
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier)
}
