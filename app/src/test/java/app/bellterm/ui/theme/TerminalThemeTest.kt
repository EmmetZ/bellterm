package app.bellterm.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.bellterm.core.AgentStatus
import app.bellterm.data.Settings
import app.bellterm.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalThemeTest {
    @Test
    fun terminalThemeIsIndependentForEveryAppAndSystemMode() {
        for (appMode in ThemeMode.entries) {
            for (terminalMode in ThemeMode.entries) {
                for (systemDark in listOf(false, true)) {
                    val settings = Settings(
                        themeMode = appMode,
                        terminalThemeMode = terminalMode,
                        darkScheme = "nord",
                        lightScheme = "catppuccin-latte",
                    )
                    val expectedDark = terminalMode == ThemeMode.Dark ||
                        (terminalMode == ThemeMode.System && systemDark)
                    val scheme = TerminalSchemes.forSettings(settings, systemDark)
                    assertEquals("$appMode / $terminalMode / system dark=$systemDark", expectedDark, scheme.dark)
                    assertEquals(if (expectedDark) "nord" else "catppuccin-latte", scheme.id)
                    assertEquals(expectedDark, scheme.toJson().getBoolean("dark"))
                }
            }
        }
    }

    @Test
    fun unknownSchemesFallBackToTheTerminalMode() {
        val settings = Settings(themeMode = ThemeMode.Light, terminalThemeMode = ThemeMode.Dark, darkScheme = "removed")
        assertEquals("bellterm-dark", TerminalSchemes.forSettings(settings, false).id)
        assertEquals(
            "bellterm-light",
            TerminalSchemes.forSettings(settings.copy(themeMode = ThemeMode.Dark, terminalThemeMode = ThemeMode.Light, lightScheme = "removed"), true).id,
        )
    }

    @Test
    fun terminalCursorUsesTheSelectedScheme() {
        val settings = Settings(lightScheme = "github-light", darkScheme = "nord")
        assertEquals("0969da", TerminalSchemes.forSettings(settings, systemDark = false).toJson().getString("cursor"))
        assertEquals("d8dee9", TerminalSchemes.forSettings(settings, systemDark = true).toJson().getString("cursor"))
    }

    @Test
    fun herdrStatusColoursKeepTheirContrastAcrossTerminalSchemes() {
        val expected = mapOf(
            AgentStatus.Working to Color(0xFFEED49F),
            AgentStatus.Blocked to Color(0xFFED8796),
            AgentStatus.Done to Color(0xFF8BD5CA),
            AgentStatus.Idle to Color(0xFFA6DA95),
        )
        for ((status, color) in expected) {
            assertEquals(color, status.colorOn(Color(0xFF24273A)))
        }
        for (scheme in TerminalSchemes.all) {
            val colors = terminalChromeColorScheme(scheme)
            for (surface in listOf(colors.surface, colors.surfaceContainerHigh, colors.primaryContainer)) {
                for (status in expected.keys) {
                    val text = status.colorOn(surface).luminance() + 0.05f
                    val background = surface.luminance() + 0.05f
                    assertTrue("${scheme.id} $status on $surface", maxOf(text, background) / minOf(text, background) >= 4.49f)
                }
            }
        }
    }
}
