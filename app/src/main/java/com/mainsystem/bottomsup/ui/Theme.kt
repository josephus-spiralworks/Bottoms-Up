package com.mainsystem.bottomsup.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mainsystem.bottomsup.game.PlayerPalette

object BU {
    val Night = Color(0xFF14122B)
    val Panel = Color(0xFF221F47)
    val PanelHi = Color(0xFF2E2A5C)
    val Stroke = Color(0x33FFFFFF)
    val Text = Color(0xFFF4F3FF)
    val Muted = Color(0xFFA9A6D1)
    val Accent = Color(0xFF22C8FF)
    val AccentDeep = Color(0xFF1A9BFF)
    val Pink = Color(0xFFFF5F8F)
    val Good = Color(0xFF2BD47D)
    val Bad = Color(0xFFFF5F6D)
    val Row = Color(0xFFF2F2F7)
    val RowText = Color(0xFF1B1838)

    fun player(colorIndex: Int) = Color(PlayerPalette[colorIndex % PlayerPalette.size])
    fun gradient(pair: Pair<Long, Long>) = Brush.linearGradient(listOf(Color(pair.first), Color(pair.second)))
}

private val Scheme = darkColorScheme(
    primary = BU.Accent,
    onPrimary = Color(0xFF04131F),
    secondary = BU.Pink,
    background = BU.Night,
    onBackground = BU.Text,
    surface = BU.Panel,
    onSurface = BU.Text,
    surfaceVariant = BU.PanelHi,
    onSurfaceVariant = BU.Muted,
    surfaceContainer = BU.Panel,
    surfaceContainerHigh = BU.PanelHi,
    surfaceContainerLow = BU.Panel,
    outline = BU.Stroke,
)

private val Type = Typography().let { t ->
    t.copy(
        displaySmall = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
    )
}

@Composable
fun BottomsUpTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
}

/** Dark navy backdrop with a blue glow on the left and a red glow on the right. */
@Composable
fun Backdrop(tint: Color? = null, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(BU.Night)
            .background(
                Brush.horizontalGradient(
                    0f to Color(0x552278FF), 0.22f to Color.Transparent,
                    0.78f to Color.Transparent, 1f to Color(0x55FF3C5A),
                )
            )
            .then(
                if (tint != null) Modifier.background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.22f), Color.Transparent)))
                else Modifier
            ),
        content = content,
    )
}
