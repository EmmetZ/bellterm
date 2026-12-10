package app.bellterm.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bellterm.core.AgentStatus
import app.bellterm.core.Connection

private val LightAppScheme = lightColorScheme(
    primary = Color(0xFF2F5B85),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC3DDF6),
    onPrimaryContainer = Color(0xFF153755),
    secondary = Color(0xFF455F79),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE8F3),
    onSecondaryContainer = Color(0xFF1E354C),
    tertiary = Color(0xFF5D4E7C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEAE1F6),
    onTertiaryContainer = Color(0xFF382A53),
    background = Color(0xFFEDF1F3),
    onBackground = Color(0xFF172234),
    surface = Color(0xFFEDF1F3),
    onSurface = Color(0xFF172234),
    onSurfaceVariant = Color(0xFF536375),
    surfaceVariant = Color(0xFFE1E7EF),
    surfaceTint = Color(0xFF2F5B85),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFFCFDFE),
    surfaceContainerHigh = Color(0xFFF8FAFC),
    surfaceContainerHighest = Color(0xFFDDE5ED),
    outline = Color(0xFF65778B),
    outlineVariant = Color(0xFFD7E0E6),
    inverseSurface = Color(0xFF253146),
    inverseOnSurface = Color(0xFFF1F4FA),
    inversePrimary = Color(0xFFA9CAF3),
)

private val DarkAppScheme = darkColorScheme(
    primary = Color(0xFFA9CAF3),
    onPrimary = Color(0xFF152B48),
    primaryContainer = Color(0xFF2D4B72),
    onPrimaryContainer = Color(0xFFEBF4FF),
    secondary = Color(0xFFB6C6DB),
    onSecondary = Color(0xFF273B53),
    secondaryContainer = Color(0xFF34465C),
    onSecondaryContainer = Color(0xFFDBE8F9),
    tertiary = Color(0xFFCEC0EC),
    onTertiary = Color(0xFF34294F),
    tertiaryContainer = Color(0xFF4B3C66),
    onTertiaryContainer = Color(0xFFEDE3FF),
    background = Color(0xFF111727),
    onBackground = Color(0xFFEDF1F8),
    surface = Color(0xFF111727),
    onSurface = Color(0xFFEDF1F8),
    onSurfaceVariant = Color(0xFFB4C1D2),
    surfaceVariant = Color(0xFF303C50),
    surfaceTint = Color(0xFFA9CAF3),
    surfaceContainerLowest = Color(0xFF0D1321),
    surfaceContainerLow = Color(0xFF1F293B),
    surfaceContainer = Color(0xFF232E42),
    surfaceContainerHigh = Color(0xFF273247),
    surfaceContainerHighest = Color(0xFF303C52),
    outline = Color(0xFF8999AE),
    outlineVariant = Color(0xFF39465C),
    inverseSurface = Color(0xFFE1E9F5),
    inverseOnSurface = Color(0xFF233147),
    inversePrimary = Color(0xFF2F5B85),
)

val BelltermShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

// COUI's type ramp: heavier, tighter titles over a quiet body.
private val BelltermTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = (-0.3).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, letterSpacing = (-0.1).sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
        bodyLarge = base.bodyLarge.copy(fontSize = 16.sp, letterSpacing = 0.sp),
        labelLarge = base.labelLarge.copy(fontSize = 14.sp, letterSpacing = 0.1.sp),
    )
}

private data class StatusColors(val success: Color, val warning: Color)

private val LightStatusColors = StatusColors(Color(0xFF28543B), Color(0xFF785419))
private val DarkStatusColors = StatusColors(Color(0xFFB1DBBF), Color(0xFFF1C475))
private val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }

@Composable
fun BelltermTheme(dark: Boolean, content: @Composable () -> Unit) {
    ThemedContent(dark, belltermColorScheme(dark), content)
}

fun belltermColorScheme(dark: Boolean) = if (dark) DarkAppScheme else LightAppScheme

/** Apply the selected terminal palette to the session's shared controls. */
@Composable
internal fun TerminalChromeTheme(scheme: TerminalScheme, content: @Composable () -> Unit) {
    val colors = remember(scheme) { terminalChromeColorScheme(scheme) }
    ThemedContent(scheme.dark, colors, content)
}

internal fun terminalChromeColorScheme(scheme: TerminalScheme): ColorScheme {
    val background = Color(0xff000000 or scheme.background)
    val foreground = Color(0xff000000 or scheme.foreground)
    val blue = Color(0xff000000 or scheme.ansi[4])
    val selection = lerp(background, blue, 0.20f)
    val raised = lerp(background, foreground, 0.12f)
    val accent = lerp(foreground, blue, 0.25f).readableOn(raised)
    val text = foreground.readableOn(raised)
    val base = if (scheme.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = background.readableOn(accent),
        primaryContainer = selection,
        onPrimaryContainer = foreground.readableOn(selection),
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = lerp(background, foreground, 0.08f),
        onSurfaceVariant = lerp(foreground, background, 0.15f).readableOn(raised),
        surfaceTint = accent,
        surfaceContainerLowest = background,
        surfaceContainerLow = lerp(background, foreground, 0.04f),
        surfaceContainer = lerp(background, foreground, 0.06f),
        surfaceContainerHigh = lerp(background, foreground, 0.08f),
        surfaceContainerHighest = raised,
        outline = lerp(background, foreground, 0.5f),
        outlineVariant = lerp(background, foreground, 0.23f),
        inverseSurface = foreground,
        inverseOnSurface = background.readableOn(foreground),
        inversePrimary = selection.readableOn(foreground),
    )
}

/** Low-contrast terminal palettes still need readable labels on Android controls. */
private fun Color.readableOn(background: Color): Color {
    val surface = background.luminance() + 0.05f
    fun contrast(color: Color): Float {
        val text = color.luminance() + 0.05f
        return maxOf(text, surface) / minOf(text, surface)
    }
    if (contrast(this) >= 4.5f) return this
    val target = if (contrast(Color.Black) >= contrast(Color.White)) Color.Black else Color.White
    var low = 0f
    var high = 1f
    repeat(8) {
        val midpoint = (low + high) / 2
        if (contrast(lerp(this, target, midpoint)) < 4.5f) low = midpoint else high = midpoint
    }
    return lerp(this, target, high)
}

@Composable
private fun ThemedContent(dark: Boolean, colors: ColorScheme, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = BelltermShapes, typography = BelltermTypography) {
        CompositionLocalProvider(
            LocalContentColor provides colors.onSurface,
            LocalStatusColors provides if (dark) DarkStatusColors else LightStatusColors,
            content = content,
        )
    }
}

@Composable
internal fun AgentStatus.color(): Color = when (this) {
    AgentStatus.Working -> MaterialTheme.colorScheme.primary
    AgentStatus.Blocked -> LocalStatusColors.current.warning
    AgentStatus.Done -> LocalStatusColors.current.success
    AgentStatus.Idle -> MaterialTheme.colorScheme.onSurfaceVariant
    AgentStatus.Unknown -> Color.Transparent
}

@Composable
internal fun Connection.State.color(): Color = when (this) {
    is Connection.State.Connected -> AgentStatus.Done.color()
    is Connection.State.Connecting, is Connection.State.SettingUp -> AgentStatus.Working.color()
    else -> MaterialTheme.colorScheme.error
}

/** Colour labels a node can wear, used for its avatar and terminal cursor. */
object NodeColors {
    val all = listOf(
        Color(0xFF2F9E9A), Color(0xFFE5674F), Color(0xFFD9467A), Color(0xFF8E5BD9),
        Color(0xFF4A6CF0), Color(0xFF2C98D6), Color(0xFFC98A1B), Color(0xFF5DA03A),
    )

    fun of(index: Int): Color = all[index.mod(all.size)]
}
