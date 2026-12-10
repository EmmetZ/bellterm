package app.bellterm.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bellterm.core.AgentStatus
import app.bellterm.ui.glass.GlassTheme

private val Brass = Color(0xFFC98A1B)
private val BrassLight = Color(0xFFF2B84B)
private val Slate = Color(0xFF1B2230)
private val Teal = Color(0xFF2F9E9A)
private val TealLight = Color(0xFF7FD6D2)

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

// Session controls keep their original palette around the selected terminal colours.
private val LightSessionScheme = lightColorScheme(
    primary = Color(0xFF00696A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9CF1F0),
    onPrimaryContainer = Color(0xFF002020),
    secondary = Color(0xFF3D5A80),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E3FF),
    onSecondaryContainer = Color(0xFF0E1D33),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDDA8),
    onTertiaryContainer = Color(0xFF2B1700),
    background = Color(0xFFF2F4F7),
    surface = Color(0xFFF2F4F7),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F2EB),
    surfaceContainer = Color(0xFFF0ECE4),
    surfaceContainerHigh = Color(0xFFEAE6DE),
    surfaceContainerHighest = Color(0xFFE4E0D8),
    outlineVariant = Color(0xFFD6CFC2),
)

private val DarkSessionScheme = darkColorScheme(
    primary = TealLight,
    onPrimary = Color(0xFF003737),
    primaryContainer = Color(0xFF004F50),
    onPrimaryContainer = Color(0xFF9CF1F0),
    secondary = Color(0xFFA9C7F2),
    onSecondary = Color(0xFF0F2F52),
    secondaryContainer = Color(0xFF29466A),
    onSecondaryContainer = Color(0xFFD5E3FF),
    tertiary = BrassLight,
    onTertiary = Color(0xFF452B00),
    tertiaryContainer = Color(0xFF633F00),
    onTertiaryContainer = Color(0xFFFFDDA8),
    background = Color(0xFF0C1017),
    surface = Color(0xFF0C1017),
    surfaceContainerLowest = Color(0xFF0D1118),
    surfaceContainerLow = Color(0xFF181D27),
    surfaceContainer = Slate,
    surfaceContainerHigh = Color(0xFF232A38),
    surfaceContainerHighest = Color(0xFF2C3443),
    outlineVariant = Color(0xFF3A4252),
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

@Composable
fun BelltermTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = belltermColorScheme(dark), shapes = BelltermShapes, typography = BelltermTypography) {
        GlassTheme(dark = dark, content = content)
    }
}

fun belltermColorScheme(dark: Boolean) = if (dark) DarkAppScheme else LightAppScheme

internal fun terminalSessionColorScheme(scheme: TerminalScheme): ColorScheme {
    val background = Color(0xff000000 or scheme.background)
    val foreground = Color(0xff000000 or scheme.foreground)
    val base = if (scheme.dark) DarkSessionScheme else LightSessionScheme
    return base.copy(
        background = background,
        onBackground = foreground,
        surface = background,
        onSurface = foreground,
        onSurfaceVariant = foreground.copy(alpha = 0.72f),
    )
}

/** Session chrome shares the terminal's palette, independently of the app. */
@Composable
fun TerminalSessionTheme(scheme: TerminalScheme, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = terminalSessionColorScheme(scheme)) {
        GlassTheme(dark = scheme.dark, terminal = true, content = content)
    }
}

/** The daemon's agent status as a colour, the same on every client. */
fun AgentStatus.color(): Color = when (this) {
    AgentStatus.Working -> Color(0xFF4C8DF6)
    AgentStatus.Blocked -> Color(0xFFF2A93B)
    AgentStatus.Done -> Color(0xFF3FB868)
    AgentStatus.Idle -> Color(0xFF8A8F98)
    AgentStatus.Unknown -> Color.Transparent
}

/** Colour labels a node can wear, shown on its avatar and session bar. */
object NodeColors {
    val all = listOf(
        Teal, Color(0xFFE5674F), Color(0xFFD9467A), Color(0xFF8E5BD9),
        Color(0xFF4A6CF0), Color(0xFF2C98D6), Brass, Color(0xFF5DA03A),
    )

    fun of(index: Int): Color = all[index.mod(all.size)]
}
