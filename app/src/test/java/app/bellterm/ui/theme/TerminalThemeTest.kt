package app.bellterm.ui.theme

import androidx.compose.ui.graphics.Color
import app.bellterm.data.Settings
import app.bellterm.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun sessionChromeKeepsItsOwnPalette() {
        val light = TerminalSchemes.byId("github-light", dark = false)
        val dark = TerminalSchemes.byId("nord", dark = true)
        for ((scheme, accent) in listOf(light to Color(0xFF00696A), dark to Color(0xFF7FD6D2))) {
            val chrome = terminalSessionColorScheme(scheme)
            assertEquals(Color(0xff000000 or scheme.background), chrome.background)
            assertEquals(Color(0xff000000 or scheme.foreground), chrome.onSurface)
            assertEquals(accent, chrome.primary)
            assertNotEquals(belltermColorScheme(scheme.dark).primary, chrome.primary)
        }
    }
}
