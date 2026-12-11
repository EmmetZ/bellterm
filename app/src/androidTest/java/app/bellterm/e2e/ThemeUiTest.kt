package app.bellterm.e2e

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.bellterm.BelltermApp
import app.bellterm.R
import app.bellterm.core.RenderFrame
import app.bellterm.data.Settings
import app.bellterm.data.SettingsStore
import app.bellterm.data.ThemeMode
import app.bellterm.ui.MainActivity
import app.bellterm.ui.terminal.TerminalView
import app.bellterm.ui.theme.TerminalSchemes
import app.bellterm.ui.theme.belltermColorScheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ThemeUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as BelltermApp
    private lateinit var before: Settings

    @Before
    fun saveSettings() {
        before = app.settings.settings.value
    }

    @After
    fun restoreSettings() {
        compose.mainClock.autoAdvance = true
        compose.runOnUiThread { app.settings.update { before } }
    }

    @Test
    fun navigationHasAnOpaqueThemedBackgroundThroughoutEveryFrame() {
        for (dark in listOf(true, false)) {
            val mode = if (dark) ThemeMode.Dark else ThemeMode.Light
            compose.runOnUiThread { app.settings.update { it.copy(themeMode = mode) } }
            compose.waitForIdle()
            val background = belltermColorScheme(dark).background
            val expected = background.toArgb()
            compose.runOnUiThread {
                assertEquals(expected, (compose.activity.window.decorView.background as ColorDrawable).color)
                // A contrasting window catches regressions in the Compose root
                // separately from the window-background fix.
                compose.activity.window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.MAGENTA))
            }
            compose.mainClock.autoAdvance = false
            for (tag in listOf("action:keys", "back")) {
                compose.onNodeWithTag(tag).performClick()
                repeat(20) { frame ->
                    compose.mainClock.advanceTimeByFrame()
                    compose.waitForIdle()
                    val image = compose.onRoot().captureToImage()
                    val pixels = image.toPixelMap()
                    val pixel = pixels[0, image.height / 2]
                    val message = "$mode $tag frame $frame"
                    // GPU alpha compositing can round each RGB channel by one
                    // byte. Opacity must remain exact; white or window-colour
                    // flashes are far outside this small RGB tolerance.
                    assertEquals("$message opacity", 1f, pixel.alpha, 0f)
                    val tolerance = 2f / 255f
                    assertEquals("$message red", background.red, pixel.red, tolerance)
                    assertEquals("$message green", background.green, pixel.green, tolerance)
                    assertEquals("$message blue", background.blue, pixel.blue, tolerance)
                    if (frame == 5) {
                        val folder = File(app.getExternalFilesDir(null), "theme-regressions").apply { mkdirs() }
                        File(folder, "$mode-${tag.replace(':', '-')}.png").outputStream().use {
                            image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                }
            }
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun independentPreferencesSurviveReloadAndActivityRecreation() {
        compose.runOnUiThread {
            app.settings.update { it.copy(themeMode = ThemeMode.Dark, terminalThemeMode = ThemeMode.Light, lightScheme = "github-light") }
            val reloaded = SettingsStore(app).settings.value
            assertEquals(ThemeMode.Dark, reloaded.themeMode)
            assertEquals(ThemeMode.Light, reloaded.terminalThemeMode)
            assertEquals("github-light", TerminalSchemes.forSettings(reloaded, true).id)
        }
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.runOnUiThread {
            assertEquals(belltermColorScheme(true).background.toArgb(), (compose.activity.window.decorView.background as ColorDrawable).color)
            assertEquals("github-light", TerminalSchemes.forSettings(app.settings.settings.value, false).id)
        }
    }

    @Test
    fun themeControlsChangeOnlyTheirOwnPreference() {
        compose.onNodeWithTag("action:more").performClick()
        compose.onNodeWithText(app.getString(R.string.settings)).performClick()
        compose.onNodeWithTag("settings").performScrollToNode(hasTestTag("app_theme"))
        compose.onNode(hasTestTag("segment:${app.getString(R.string.theme_dark)}") and hasAnyAncestor(hasTestTag("app_theme"))).performClick()
        compose.onNodeWithTag("settings").performScrollToNode(hasTestTag("terminal_theme"))
        compose.onNode(hasTestTag("segment:${app.getString(R.string.theme_light)}") and hasAnyAncestor(hasTestTag("terminal_theme"))).performClick()
        compose.runOnIdle {
            assertEquals(ThemeMode.Dark, app.settings.settings.value.themeMode)
            assertEquals(ThemeMode.Light, app.settings.settings.value.terminalThemeMode)
        }
        compose.onNodeWithTag("settings").performScrollToNode(hasTestTag("app_theme"))
        compose.onNode(hasTestTag("segment:${app.getString(R.string.theme_system)}") and hasAnyAncestor(hasTestTag("app_theme"))).performClick()
        compose.runOnIdle { assertEquals(ThemeMode.Light, app.settings.settings.value.terminalThemeMode) }
    }

    @Test
    fun terminalUsesTheSelectedBackgroundAndCursorColours() {
        compose.runOnUiThread {
            val terminal = TerminalView(compose.activity)
            terminal.layout(0, 0, 20, 20)
            for (dark in listOf(false, true)) {
                val scheme = TerminalSchemes.forSettings(
                    Settings(
                        themeMode = if (dark) ThemeMode.Light else ThemeMode.Dark,
                        terminalThemeMode = ThemeMode.System,
                        lightScheme = "github-light",
                        darkScheme = "nord",
                    ),
                    systemDark = dark,
                )
                val background = (0xff000000 or scheme.background).toInt()
                val expectedCursor = (if (dark) 0xffd8dee9 else 0xff0969da).toInt()
                terminal.frame = null
                terminal.emptyBackground = background
                val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
                terminal.draw(Canvas(bitmap))
                assertEquals(background, bitmap.getPixel(10, 10))
                terminal.frame = RenderFrame(
                    cols = 1,
                    rows = 1,
                    cursor = RenderFrame.Cursor(0, 0, visible = true, shape = RenderFrame.CURSOR_BLOCK),
                    foreground = (0xff000000 or scheme.foreground).toInt(),
                    background = background,
                    cursorColor = (0xff000000 or scheme.cursor).toInt(),
                    popup = null,
                    panes = emptyList(),
                    splits = emptyList(),
                    runs = emptyList(),
                )
                terminal.draw(Canvas(bitmap))
                assertEquals(expectedCursor, bitmap.getPixel(0, 0))
                bitmap.recycle()
            }
        }
    }
}
