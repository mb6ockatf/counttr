package dev.counttr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.counttr.history.HistoryRepository
import dev.counttr.history.ProgressScreen
import dev.counttr.training.TrainingScreen

private enum class Tab(val label: String) { Train("Train"), Progress("Progress"), Appearance("Appearance") }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val preferences = getSharedPreferences("appearance", MODE_PRIVATE)
        val initial = palettes.firstOrNull { it.name == preferences.getString("palette", null) } ?: palettes.first()
        fun bars(palette: Palette) {
            val style = if (palette.dark) SystemBarStyle.dark(palette.paper.toArgb())
                else SystemBarStyle.light(palette.paper.toArgb(), palette.ink.toArgb())
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
        super.onCreate(savedInstanceState)
        bars(initial)
        val history = HistoryRepository.open(this)
        setContent {
            var palette by remember { mutableStateOf(initial) }
            var tab by rememberSaveable { mutableStateOf(Tab.Train) }
            var immersive by remember { mutableStateOf(false) }
            val state = rememberSaveableStateHolder()
            BackHandler(enabled = tab != Tab.Train) { tab = Tab.Train }
            MaterialTheme(colorScheme = palette.colors) {
                Scaffold(contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (!immersive) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            Tab.entries.forEach { destination ->
                                NavigationBarItem(tab == destination, { tab = destination },
                                    icon = { TabIcon(destination) }, label = { Text(destination.label) })
                            }
                        }
                    }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                        state.SaveableStateProvider(tab.name) {
                            when (tab) {
                                Tab.Train -> TrainingScreen(history) { immersive = it }
                                Tab.Progress -> ProgressScreen(history)
                                Tab.Appearance -> AppearanceScreen(palette) {
                                    palette = it
                                    preferences.edit().putString("palette", it.name).apply()
                                    bars(it)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: Tab) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(23.dp)) {
        fun line(x: Float, y: Float, endX: Float, endY: Float) =
            drawLine(ink, Offset(size.width * x, size.height * y), Offset(size.width * endX, size.height * endY),
                strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
        when (tab) {
            Tab.Train -> {
                for (x in listOf(.21f, .45f, .69f)) line(x, .19f, x, .82f)
                line(.09f, .68f, .91f, .32f)
            }
            Tab.Progress -> {
                line(.10f, .83f, .90f, .83f)
                line(.18f, .65f, .44f, .40f)
                line(.44f, .40f, .60f, .51f)
                line(.60f, .51f, .87f, .18f)
            }
            Tab.Appearance -> {
                for ((y, x) in listOf(.24f to .36f, .51f to .70f, .78f to .45f)) {
                    line(.12f, y, .88f, y)
                    drawCircle(ink, 2.8.dp.toPx(), Offset(size.width * x, size.height * y))
                }
            }
        }
    }
}
