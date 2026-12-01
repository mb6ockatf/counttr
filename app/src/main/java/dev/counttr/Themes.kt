package dev.counttr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class Palette(
    val name: String, val dark: Boolean, val paper: Color, val ink: Color,
    val accent: Color, val onAccent: Color,
) {
    val colors: ColorScheme by lazy {
        val base = if (dark) darkColorScheme() else lightColorScheme()
        val panel = lerp(paper, accent, if (dark) .15f else .10f)
        val tinted = lerp(paper, accent, if (dark) .22f else .16f)
        val muted = lerp(ink, paper, .20f)
        base.copy(
            primary = accent, onPrimary = onAccent, primaryContainer = tinted, onPrimaryContainer = ink,
            secondary = accent, onSecondary = onAccent, secondaryContainer = panel, onSecondaryContainer = ink,
            tertiary = accent, onTertiary = onAccent, tertiaryContainer = tinted, onTertiaryContainer = ink,
            background = paper, onBackground = ink, surface = paper, onSurface = ink,
            surfaceVariant = panel, onSurfaceVariant = muted, surfaceTint = accent,
            surfaceContainerLowest = paper, surfaceContainerLow = lerp(paper, accent, .045f),
            surfaceContainer = panel, surfaceContainerHigh = tinted, surfaceContainerHighest = tinted,
            surfaceDim = panel, surfaceBright = paper, outline = lerp(ink, paper, .37f),
            outlineVariant = lerp(ink, paper, .72f), inverseSurface = ink, inverseOnSurface = paper,
        )
    }
}

private fun rgb(value: Int) = Color(0xff000000.toInt() or value)
private fun palette(name: String, dark: Boolean, paper: Int, ink: Int, accent: Int, onAccent: Int) =
    Palette(name, dark, rgb(paper), rgb(ink), rgb(accent), rgb(onAccent))

internal val palettes = listOf(
    palette("Paper", false, 0xF7F7F0, 0x202922, 0x2E6048, 0xFFFFFF),
    palette("Sunlight", false, 0xFFFFFF, 0x000000, 0x101010, 0xFFFFFF),
    palette("Night", true, 0x000000, 0xC5A68F, 0xC69A78, 0x150D08),
    palette("Graphite", true, 0x1D2125, 0xEBE9E4, 0xAFD4BE, 0x12281C),
    palette("Solarized Light", false, 0xFDF6E3, 0x384F52, 0x006C76, 0xFFFFFF),
    palette("Solarized Dark", true, 0x002B36, 0xCADCDA, 0x73C9CD, 0x002B36),
    palette("Nord", true, 0x2E3440, 0xECEFF4, 0x9ED8E4, 0x1C3037),
    palette("Gruvbox", true, 0x282828, 0xEBDBB2, 0xFABD2F, 0x282018),
    palette("Dracula", true, 0x282A36, 0xF8F8F2, 0xC9A7FF, 0x292032),
    palette("Monochrome", false, 0xEFEFEF, 0x222222, 0x444444, 0xFFFFFF),
)

@Composable
internal fun AppearanceScreen(selected: Palette, select: (Palette) -> Unit) {
    LazyVerticalGrid(columns = GridCells.Adaptive(142.dp), modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Appearance", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        }
        items(palettes, key = { it.name }) { sample ->
            val current = sample == selected
            val preview = if (selected.name == "Night" && !sample.dark) selected else sample
            Surface(shape = RoundedCornerShape(16.dp), color = preview.paper, contentColor = preview.ink,
                border = androidx.compose.foundation.BorderStroke(if (current) 2.dp else 1.dp,
                    if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.selectable(selected = current, role = Role.RadioButton, onClick = { select(sample) })
                    .padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("7 × 8", color = preview.accent, style = MaterialTheme.typography.titleLarge)
                        RadioButton(selected = current, onClick = null, colors = RadioButtonDefaults.colors(
                            selectedColor = preview.accent, unselectedColor = preview.colors.outline))
                    }
                    Text(sample.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
