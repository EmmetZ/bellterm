package app.bellterm.ui.theme

import app.bellterm.data.Settings
import app.bellterm.data.ThemeMode
import org.junit.Assert.assertEquals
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
    fun nodeCursorColourKeepsTheRestOfTheSelectedPalette() {
        for (dark in listOf(false, true)) {
            val settings = Settings(lightScheme = "github-light", darkScheme = "nord")
            val palette = TerminalSchemes.forSettings(settings, systemDark = dark)
            val nodePalette = TerminalSchemes.forNode(settings, systemDark = dark, nodeColor = 1)
            assertEquals(palette.copy(cursor = 0xe5674f), nodePalette)
            assertEquals("e5674f", nodePalette.toJson().getString("cursor"))
        }
    }
}
